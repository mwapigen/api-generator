package online.hegner.mwapigen.apigen.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.common.base.CaseFormat;

import org.apache.commons.lang3.StringUtils;

import lombok.Setter;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.fetch.DTOs;
import lombok.Getter;

/**
 * One API module (e.g. {@code query+categorymembers}), merged across all
 * wikis that have it.
 *
 * <p>Ported from bots-parent {@code APIModule}. Differences:
 * <ul>
 * <li>{@link #create(String, Map, APIInfo)} merges the per-wiki module
 * definitions: parameters are merged by name with per-wiki support sets,
 * enum values are unioned with per-value support sets, and deprecated or
 * internal parameters are filtered per wiki (a parameter deprecated on one
 * wiki is unsupported there but stays if live elsewhere);</li>
 * <li>submodule resolution is a separate second pass,
 * {@link #resolveSubmodules(Resolver)}, because the module graph is built
 * across wikis first;</li>
 * <li>special-case hooks (pageprops enum, user-group unification) stay in
 * the Generator (Task 6): it mutates the per-wiki
 * {@link DTOs.GenAPIParameter} objects before calling create.</li>
 * </ul>
 */
@Getter
public class APIModule {

	private String path;
	private String prefix;
	@Setter
	private String description;
	private boolean mustbeposted;
	private Set<WikiName> supportedWikis;
	private List<String> helpUrls = new ArrayList<>();
	/** the MediaWiki PHP class implementing this module, if it is core */
	private String phpClass;
	/** paraminfo source id (e.g. {@code SemanticMediaWiki}) */
	private String source;
	/** paraminfo localized source name (e.g. {@code Semantic Media Wiki}) */
	private String sourceName;
	/** version of the defining extension from siteinfo, when available */
	private String extensionVersion;
	private List<APIParam> parameters = new ArrayList<>();
	private List<APIParam> requiredParameters = new ArrayList<>();
	private List<APIParam> optionalParameters = new ArrayList<>();
	private List<APIParam> referencedBy = new ArrayList<>();
	private APIParam resultContinueParam;
	private APIParam resultLimitParam;
	private PageSetter pageSetter;
	/** description of the synthetic page parameter, for the create() javadoc */
	@Setter
	private String pageSetterDescription;

	/** resolves a module path (e.g. {@code query+info}) to its merged module */
	public interface Resolver {
		APIModule resolve(String path);
	}

	/**
	 * Merge the per-wiki definitions of one module into a single
	 * {@link APIModule}.
	 *
	 * @param perWiki     wiki → module definition; only wikis that have the
	 *                    module (and where it is neither deprecated nor
	 *                    internal) appear in the map
	 * @param global      merged site info (unused for now, kept for parity
	 *                    with the bots-parent signature and later tasks)
	 */
	public static APIModule create(
		Map<Config.WikiEntry, DTOs.GenAPIModule> perWiki,
		APIInfo global
	) {
		var r = new APIModule();

		// iterate wikis in config order (from global) so the merge is
		// deterministic regardless of the caller's map implementation
		List<Config.WikiEntry> order = global != null && global.getWikis() != null
			? global.getWikis()
			: List.copyOf(perWiki.keySet());

		r.supportedWikis = new LinkedHashSet<>();
		for (var wiki : order) {
			if (perWiki.containsKey(wiki))
				r.supportedWikis.add(new WikiName(wiki.name()));
		}

		// merge scalar module attributes across wikis
		for (var wiki : order) {
			var m = perWiki.get(wiki);
			if (m == null)
				continue;
			r.path = m.getPath();
			if (r.description == null)
				r.description = StringUtils.trimToNull(m.getDescription());
			if (r.prefix == null)
				r.prefix = m.getPrefix() != null ? m.getPrefix() : "";
			if (r.helpUrls.isEmpty() && m.getHelpurls() != null)
				r.helpUrls = List.copyOf(m.getHelpurls());
			if (r.phpClass == null && m.getClassname() != null
				&& "MediaWiki".equals(m.getSourcename()))
				r.phpClass = m.getClassname();
			if (r.source == null && m.getSource() != null)
				r.source = m.getSource();
			if (r.sourceName == null && m.getSourcename() != null)
				r.sourceName = m.getSourcename();
			if (r.extensionVersion == null && global != null
				&& isExtensionSource(m.getSource(), m.getSourcename())) {
				r.extensionVersion = global.findExtensionVersion(
					new WikiName(wiki.name()), m.getSource(), m.getSourcename());
			}
			r.mustbeposted |= m.isMustbeposted();
		}

		// merge parameters by name across wikis
		var byName = new LinkedHashMap<String, Map<Config.WikiEntry, DTOs.GenAPIParameter>>();
		for (var wiki : order) {
			var module = perWiki.get(wiki);
			if (module == null)
				continue;
			// an internal module contributes no parameters on this wiki
			if (module.isInternal())
				continue;
			var params = module.getParameters();
			if (params == null)
				continue;
			for (var param : params) {
				// deprecated parameters are filtered per wiki: they are
				// unsupported on this wiki but stay if live elsewhere
				if (param.isDeprecated())
					continue;
				byName.computeIfAbsent(param.getName(), k -> new LinkedHashMap<>())
					.put(wiki, param);
			}
		}
		for (var e : byName.entrySet())
			r.parameters.add(APIParam.create(r, e.getKey(), e.getValue()));
		// sort by prefixed raw name so the generated output does not depend
		// on the paraminfo JSON's parameter order (determinism)
		r.parameters.sort(java.util.Comparator.comparing(APIParam::getPrefixedRawName));
		extractContinues(r);
		extractPageTitle(r);
		r.parameters.forEach(p -> {
			if (p.isRequired())
				r.requiredParameters.add(p);
			else
				r.optionalParameters.add(p);
		});

		return r;
	}

	/**
	 * Second pass: link submodule parameters to their target modules. For
	 * every parameter with submodules, each enum value's module path is
	 * resolved via the resolver; values whose referenced module is null
	 * (deprecated targets) are dropped and the targets record
	 * {@link #getReferencedBy()}.
	 *
	 * <p>Must be called after all modules have been created, so the resolver
	 * can answer every path.
	 */
	public void resolveSubmodules(Resolver resolver) {
		for (var param : parameters) {
			if (!param.isSubmodule() || param.getEnumValues() == null)
				continue;
			for (var sub : param.getSubmodules().entrySet()) {
				var target = resolver.resolve(sub.getValue());
				var value = param.getEnumValues().stream()
					.filter(v -> v.getValue().equals(sub.getKey()))
					.findAny().orElse(null);
				if (value == null)
					continue;
				value.setReferencedModule(target);
				if (target != null)
					target.getReferencedBy().add(param);
			}
			// remove values that can't be referenced (because they are deprecated)
			param.getEnumValues().removeIf(v -> v.getReferencedModule() == null);
		}
	}

	/**
	 * Remove a parameter from this module (from all three parameter lists).
	 * Used by the Generator's submodule-degradation guard: a submodule
	 * parameter whose merged type degraded from ENUM to STRING (because one
	 * wiki reports it as a plain string) has no enum values to link, so it
	 * is dropped instead of being rendered as a broken submodule parameter.
	 */
	public void dropParameter(APIParam param) {
		parameters.remove(param);
		requiredParameters.remove(param);
		optionalParameters.remove(param);
	}

	public static record PageSetter(String idField, String pageField, boolean multi, boolean required) {}

	private static void extractPageTitle(APIModule mod) {
		var name = mod.getJavaName();
		mod.pageSetter = switch (name) {
			case "Parse" -> new PageSetter("pageid", "page", false, false);
			case "Query" -> new PageSetter("pageids", "titles", true, false);
			case "Edit", "QueryCategorymembers", "Protect", "QueryImageusage", "Delete"
				-> new PageSetter("pageid", "title", false, true);
			default -> null;
		};

		if (mod.pageSetter != null) {
			mod.getParameters().removeIf(p ->
				p.getRawName().equals(mod.pageSetter.idField())
				|| p.getRawName().equals(mod.pageSetter.pageField())
			);
		}
	}

	private static void extractContinues(APIModule mod) {
		var contCandidate = mod.parameters.stream()
			.filter(p -> p.getRawName().equals("continue")).findAny();
		var limitCandidate = mod.parameters.stream()
			.filter(p -> p.getRawName().equals("limit")).findAny();
		// if limit exists but no continue try "from" and "offset"
		if (limitCandidate.isPresent() && contCandidate.isEmpty()) {
			contCandidate = mod.parameters.stream()
				.filter(p -> p.getRawName().equals("from")).findAny();
			if (contCandidate.isEmpty())
				contCandidate = mod.parameters.stream()
					.filter(p -> p.getRawName().equals("offset")).findAny();
		}
		if (contCandidate.isEmpty())
			return;

		mod.parameters.remove(contCandidate.get());

		mod.resultContinueParam = contCandidate.get();
		mod.resultLimitParam = limitCandidate.orElse(null);
	}

	public String getJavaName() {
		return javaName(path);
	}

	/** true if the module must be posted on at least one wiki */
	public boolean requiresPost() {
		return mustbeposted;
	}

	/** where this module's results live inside the query response */
	public enum ResultKind {
		NONE,
		LIST,
		META,
		PROP
	}

	/** the JSON field this module contributes to a query response, if any */
	public String getResultField() {
		if (path == null || !path.startsWith("query+"))
			return null;
		return path.substring("query+".length());
	}

	/**
	 * How results are laid out: list/meta modules are arrays (or objects)
	 * directly under {@code query}, prop modules are arrays inside each
	 * {@code query.pages[]} entry.
	 */
	public ResultKind getResultKind() {
		if (getResultField() == null)
			return ResultKind.NONE;
		if (referencedBy.stream().anyMatch(p -> "prop".equals(p.getRawName())))
			return ResultKind.PROP;
		if (referencedBy.stream().anyMatch(p ->
			"list".equals(p.getRawName()) || "generator".equals(p.getRawName())))
			return ResultKind.LIST;
		if (referencedBy.stream().anyMatch(p -> "meta".equals(p.getRawName())))
			return ResultKind.META;
		return ResultKind.NONE;
	}

	/** True when this module is provided by an extension rather than MediaWiki core. */
	public boolean isExtension() {
		return isExtensionSource(source, sourceName);
	}

	private static boolean isExtensionSource(String source, String sourceName) {
		return (source != null && !source.isBlank() && !"MediaWiki".equalsIgnoreCase(source))
			|| (sourceName != null && !sourceName.isBlank()
				&& !"MediaWiki".equalsIgnoreCase(sourceName));
	}

	/** The extension name shown in class javadoc. */
	public String getExtensionName() {
		if(sourceName != null && !sourceName.isBlank())
			return sourceName;
		return source;
	}

	/** PHP source path for core MediaWiki modules, e.g. {@code includes/Api/ApiParse.php} */
	public String getPhpPath() {
		if (phpClass == null || phpClass.isBlank())
			return null;
		int i = phpClass.lastIndexOf('\\');
		var simple = i < 0 ? phpClass : phpClass.substring(i + 1);
		return "includes/Api/" + simple + ".php";
	}

	/** the typed response class for a top-level action, or null */
	public String getResponseClass() {
		if (path == null)
			return null;
		return switch (path) {
			case "query" -> "QueryResponse";
			case "parse" -> "ParseResponse";
			case "edit" -> "EditResponse";
			case "delete" -> "DeleteResponse";
			case "upload" -> "UploadResponse";
			case "userrights" -> "UserrightsResponse";
			case "smwbrowse" -> "SmwbrowseResponse";
			default -> null;
		};
	}

	/**
	 * The top-level JSON field holding this action's result, or null when it
	 * is the action name. Semantic MediaWiki's smwbrowse returns its result
	 * under {@code query} for every browse mode.
	 */
	public String getResponseKey() {
		if("smwbrowse".equals(path))
			return "query";
		return null;
	}

	/** pure derivation of the module's Java class name from its path */
	public static String javaName(String path) {
		return CaseFormat.LOWER_HYPHEN.converterTo(CaseFormat.UPPER_CAMEL).convert(
			path.replace('+', '-').replace('.', '-')
		);
	}

	public static String javaName(DTOs.GenAPIModule module) {
		return javaName(module.getPath());
	}
}
