package online.hegner.mwapigen.apigen.model;

import java.util.Set;

import com.google.common.base.CaseFormat;

import lombok.Getter;
import lombok.Setter;

/**
 * One value of an enum-typed API parameter, merged across all configured
 * wikis. {@link #getSupportedWikis()} records on which wikis the value is
 * live (listed in the paraminfo enum values and not marked deprecated
 * there); values supported by no wiki are dropped during the merge.
 */
@Getter
public class APIEnumValue {

	private String value;
	@Setter
	private String safeName;
	@Setter
	private String description;
	@Setter
	private APIModule referencedModule;
	/** wikis on which this enum value is live; never null after create */
	private Set<WikiName> supportedWikis;

	public static APIEnumValue create(String value, Set<WikiName> supportedWikis) {
		var r = new APIEnumValue();
		r.value = value;
		r.supportedWikis = supportedWikis;
		return r;
	}

	/**
	 * Pure safe-name derivation for a single enum value. The de-duplication
	 * with an {@code _ALT} suffix happens in {@link APIParam}, where the full
	 * value list (and therefore the set of already-taken names) is known.
	 */
	public static String safeName(String value) {
		if (value.isEmpty()) {
			return "EMPTY";
		}
		String name = CaseFormat.LOWER_HYPHEN
			.converterTo(CaseFormat.UPPER_UNDERSCORE)
			.convert(value.replace('.', '-').replace(' ', '-'));
		name = name.replace("!", "NOT_").replace("+", "_PLUS_");
		name = name.replaceAll("[^A-Z_0-9]+", "_");
		name = name.replaceAll("_+", "_");
		// drop trailing separator noise so "SBHandler+" reads SBHANDLER_PLUS
		name = name.replaceAll("_+$", "");
		if (name.isEmpty()) {
			// keep a stable, readable fallback for symbol-only values
			name = "V_" + Math.abs(value.hashCode());
		}
		if (Character.isDigit(name.charAt(0))) {
			name = "V_" + name;
		}
		if ("NULL".equals(name) || "TRUE".equals(name) || "FALSE".equals(name))
			name = "_" + name;
		return name;
	}
}
