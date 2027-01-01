package online.hegner.mwapigen.apigen.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIParameter;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIParameter.GenAPIParameterType;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIParameter.GenAPITokenType;
import lombok.Getter;
import lombok.Setter;

/**
 * One API parameter of a module, merged across all wikis that have the module.
 *
 * <p>Ported from bots-parent {@code APIParam}. Differences:
 * <ul>
 * <li>the module prefix used for {@link #getJavaType()} comes from the merged
 * module's java name (class prefix + camel-cased path) instead of a hardcoded
 * {@code AAPI} prefix;</li>
 * <li>submodule resolution moved out of create into
 * {@link APIModule#resolveSubmodules} because the module graph is built
 * across wikis first;</li>
 * <li>{@link #getSupportedWikis()} tracks on which wikis the parameter (and
 * each of its enum values, via {@link APIEnumValue#getSupportedWikis()}) is
 * live.</li>
 * </ul>
 */
@Getter
public class APIParam {

	private APIModule module;
	private String name;
	private GenAPIParameterType type;
	private boolean required;
	private boolean multi;
	private GenAPITokenType tokentype;
	private Long highmax;
	private String submoduleparamprefix;
	@Setter
	private String description;
	/** merged submodules map: enum value → module path (union across wikis) */
	private Map<String, String> submodules;
	private List<APIEnumValue> enumValues;
	private String javaType;
	private String javaValueType;
	private String javaParamValueType;
	/** wikis on which this parameter is live; never null after create */
	private Set<WikiName> supportedWikis;

	static APIParam create(APIModule m, String name, Map<Config.WikiEntry, GenAPIParameter> sources) {
		var r = new APIParam();
		r.module = m;
		r.name = name;
		r.supportedWikis = new LinkedHashSet<>();
		r.submodules = new LinkedHashMap<>();

		// merge scalar attributes
		boolean multi = false;
		boolean required = false;
		var types = new LinkedHashSet<GenAPIParameterType>();
		var enumValues = new LinkedHashSet<String>();
		for (var e : sources.entrySet()) {
			var source = e.getValue();
			r.supportedWikis.add(new WikiName(e.getKey().name()));
			if (r.description == null)
				r.description = StringUtils.trimToNull(source.getDescription());
			multi |= source.isMulti();
			required |= source.isRequired();
			if (source.getType() != null)
				types.add(source.getType());
			if (r.tokentype == null)
				r.tokentype = source.getTokentype();
			if (r.highmax == null)
				r.highmax = source.getHighmax();
			if (r.submoduleparamprefix == null)
				r.submoduleparamprefix = source.getSubmoduleparamprefix();
			if (source.getEnumValues() != null)
				enumValues.addAll(source.getEnumValues());
			if (source.getSubmodules() != null) {
				for (var sub : source.getSubmodules().entrySet())
					r.submodules.putIfAbsent(sub.getKey(), sub.getValue());
			}
		}
		r.required = required;
		r.multi = multi;

		// type conflict rule: ENUM+ENUM stays ENUM; ENUM vs scalar → STRING
		r.type = mergeTypes(types);
		if (r.type == GenAPIParameterType.ENUM && enumValues.isEmpty())
			r.type = GenAPIParameterType.STRING;

		// define java types
		if (r.type == GenAPIParameterType.ENUM) {
			String cap = safeName(name);
			cap = cap.substring(0, 1).toUpperCase() + cap.substring(1);
			r.javaType = m.getJavaName() + cap;
		} else {
			// the shared siteinfo enums are generated classes like everything
			// else, so their type names carry the class prefix too
			r.javaType = switch (r.type) {
				case NAMESPACE -> "NS";
				case GROUP -> "UserGroup";
				default -> r.type.getJavaType();
			};
		}

		r.javaValueType = r.javaType;
		if (r.isSubmodule())
			r.javaValueType = r.getJavaSubmoduleType();
		if (r.multi)
			r.javaValueType = "List<" + r.javaValueType + ">";

		r.javaParamValueType = r.javaType;
		if (r.isSubmodule())
			r.javaParamValueType = r.getJavaModuleType() + "<?>";

		if (r.type == GenAPIParameterType.ENUM) {
			r.enumValues = new ArrayList<>();
			// sorted by raw value so rendering does not depend on the
			// paraminfo JSON order; the first colliding safe name (now the
			// alphabetically first value) keeps the plain constant
			for (var value : enumValues.stream().sorted().toList()) {
				var supported = new LinkedHashSet<WikiName>();
				for (var e : sources.entrySet()) {
					var source = e.getValue();
					if (source.getEnumValues() == null
						|| !source.getEnumValues().contains(value))
						continue;
					if (source.getDeprecatedvalues() != null
						&& source.getDeprecatedvalues().contains(value))
						continue;
					supported.add(new WikiName(e.getKey().name()));
				}
				// values supported by no wiki are dropped
				if (!supported.isEmpty())
					r.enumValues.add(APIEnumValue.create(value, supported));
			}

			// create safe names (with _ALT dedup across the merged list)
			List<String> safeEnumValues = new ArrayList<>();
			r.enumValues.forEach(v -> {
				String safe = APIEnumValue.safeName(v.getValue());
				while (safeEnumValues.contains(safe))
					safe += "_ALT";
				safeEnumValues.add(safe);
				v.setSafeName(safe);
			});

			// improve enum value descriptions from the parameter description
			r.extractEnumValueDescriptions();
		}

		return r;
	}

	private static GenAPIParameterType mergeTypes(Set<GenAPIParameterType> types) {
		if (types.isEmpty())
			return GenAPIParameterType.STRING;
		if (types.size() == 1)
			return types.iterator().next();
		if (types.stream().allMatch(t -> t == GenAPIParameterType.ENUM))
			return GenAPIParameterType.ENUM;
		// ENUM vs scalar (or two different scalars) → STRING
		return GenAPIParameterType.STRING;
	}

	/**
	 * Extracts per-value javadoc text from the parameter description: the
	 * apihelp messages document enum values as {@code <dt>/<dd>} blocks.
	 * Matched segments are removed from the description itself. Called after
	 * creation and again after descriptions are injected from
	 * {@code meta=allmessages} (idempotent: extracted segments no longer
	 * match).
	 */
	public void extractEnumValueDescriptions() {
		if (enumValues == null)
			return;
		for (var v : enumValues) {
			var descr = getDescription();
			if (descr == null)
				continue;
			var mat = Pattern
				.compile("<dt><span[^>]*>(<a [^>]*>)?" + Pattern.quote(v.getValue())
					+ "(</a>)?</span></dt>\n<dd>(?<cnt>.*?)</dd>\n?")
				.matcher(descr);
			if (!mat.find())
				continue;
			v.setDescription(StringUtils.trimToNull(mat.group("cnt")));
			description = StringUtils.trimToNull(descr.substring(0, mat.start()) + descr.substring(mat.end()));
		}
	}

	/** the description collapsed to a single line, for use inside an @param tag */
	public String getFlatDescription() {
		return description == null ? null : description.replaceAll("\\s*\\n\\s*", " ");
	}

	// static pure helpers --------------------------------------------------

	/** sanitize a raw parameter name so it is usable as a Java identifier */
	public static String safeName(String name) {
		String n = toIdentifier(name);
		return switch (n) {
			case "abstract", "continue", "for", "new", "switch",
				"assert", "default", "goto", "package", "synchronized",
				"boolean", "do", "if", "private", "this",
				"break", "double", "implements", "protected", "throw",
				"byte", "else", "import", "public", "throws",
				"case", "enum", "instanceof", "return", "transient",
				"catch", "extends", "int", "short", "try",
				"char", "final", "interface", "static", "void",
				"class", "finally", "long", "strictfp", "volatile",
				"const", "float", "native", "super", "while", "_", "true", "false", "null" -> "_" + n;
			default -> n;
		};
	}

	/** convert an arbitrary string to a valid Java identifier (best-effort, stable) */
	static String toIdentifier(String name) {
		if (name == null || name.isEmpty()) return "_empty";
		StringBuilder sb = new StringBuilder();
		boolean upperNext = false;
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			if (c == '-' || c == '.' || c == ' ' ) {
				upperNext = sb.length() > 0;
				continue;
			}
			if (Character.isJavaIdentifierPart(c)) {
				if (sb.length() == 0 && !Character.isJavaIdentifierStart(c))
					sb.append('_');
				sb.append(upperNext ? Character.toUpperCase(c) : c);
				upperNext = false;
			} else {
				// drop chars that cannot appear in an identifier; a following
				// letter is upper-cased so "a-b" and "a.b" read as "aB"
				upperNext = sb.length() > 0;
			}
		}
		if (sb.length() == 0) {
			// fallback: keep only ASCII letters/digits as underscore
			for (int i = 0; i < name.length(); i++) {
				char c = name.charAt(i);
				if (c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_') {
					if (sb.length() == 0 && Character.isDigit(c)) sb.append('_');
					sb.append(c);
				} else if (sb.length() > 0) {
					sb.append('_');
				}
			}
		}
		if (sb.length() == 0) return "_empty";
		if (!Character.isJavaIdentifierStart(sb.charAt(0))) sb.insert(0, '_');
		return sb.toString();
	}

	// instance accessors ---------------------------------------------------

	public String getRawName() {
		return name;
	}

	public String getSafeName() {
		return safeName(name);
	}

	/** a local variable name that cannot collide with another parameter */
	public String getLocalName() {
		return "__value_" + getSafeName();
	}

	public String getPrefixedRawName() {
		return module.getPrefix() + name;
	}

	/** the Java type with a correct JSpecify @Nullable placement (array-aware) */
	public String getNullableJavaValueType() {
		return nullableType(getJavaValueType());
	}

	private static String nullableType(String type) {
		if(type.endsWith("[]"))
			return type.substring(0, type.length()-2) + " @Nullable []";
		return "@Nullable " + type;
	}

	public boolean isSubmodule() {
		return submodules != null && !submodules.isEmpty();
	}

	public boolean isRequired() {
		return required && !isToken();
	}

	public boolean isToken() {
		return tokentype != null;
	}

	public GenAPITokenType getTokenType() {
		return tokentype;
	}

	public boolean isMulti() {
		return multi;
	}

	/** true for binary upload parameters that must be sent as multipart data */
	public boolean isUpload() {
		return type == GenAPIParameterType.UPLOAD;
	}

	public Long getMaxValue() {
		return highmax;
	}

	/** true for parameters declared as the API's {@code limit} type (accepts "max") */
	public boolean isLimitType() {
		return type == GenAPIParameterType.LIMIT;
	}

	public String getSubmoduleParamPrefix() {
		return submoduleparamprefix;
	}

	public String getJavaModuleType() {
		if (!isSubmodule())
			throw new IllegalStateException();
		return getJavaType() + "Module";
	}

	public String getJavaSubmoduleType() {
		if (!isSubmodule())
			throw new IllegalStateException();
		return getJavaType() + "Submodule";
	}

	/**
	 * Distinct Java class names of the modules referenced by this submodule
	 * parameter's enum values, for a sealed interface {@code permits} clause.
	 */
	public String getReferencedModuleNames() {
		if (!isSubmodule())
			throw new IllegalStateException();
		return enumValues == null ? "" : enumValues.stream()
			.map(APIEnumValue::getReferencedModule)
			.filter(Objects::nonNull)
			.map(APIModule::getJavaName)
			.distinct()
			.sorted()
			.collect(Collectors.joining(", "));
	}

	public String getJsonValue(String value) {
		String submod = isSubmodule() ? ".getKey()" : "";
		if (isMulti())
			return value + ".stream().map(v->"
				+ type.codeToGetJsonValue("v" + submod)
				+ ").collect(Collectors.joining(\"|\"))";
		return type.codeToGetJsonValue(value + submod);
	}

	public boolean requiresEnum() {
		return enumValues != null;
	}

	/** true when this parameter exists on every site that has the module */
	public boolean hasFullSiteSupport() {
		if(module == null || module.getSupportedWikis() == null || supportedWikis == null)
			return false;
		return !module.getSupportedWikis().isEmpty()
			&& supportedWikis.containsAll(module.getSupportedWikis());
	}

	/** true when every enum value is valid on every site that has the module */
	public boolean enumValuesHaveFullSiteSupport() {
		if(!hasFullSiteSupport())
			return false;
		if(!requiresEnum())
			return true;
		for(var value : enumValues) {
			if(value.getSupportedWikis() == null
					|| !value.getSupportedWikis().containsAll(module.getSupportedWikis()))
				return false;
		}
		return true;
	}
}
