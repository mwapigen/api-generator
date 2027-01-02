package online.hegner.mwapigen.apigen.model;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.fetch.DTOs;
import lombok.Getter;

/**
 * Global, wiki-merged site info: namespaces, interwikis and user groups.
 *
 * <p>Ported from bots-parent {@code APIInfo}, replacing the hardcoded
 * two-wiki merge with a merge over the configured wikis. Special-case hooks
 * (e.g. unifying user groups with the group enum) stay in the Generator
 * (Task 6); the Generator mutates the per-wiki {@link DTOs.GenAPIResult}
 * objects before calling {@link #create}.
 */
@Getter
public class APIInfo {

	private List<Config.WikiEntry> wikis;
	private List<APIWikiInfo> wikiInfos;
	private List<APINamespace> namespaces;
	private List<APIInterwiki> interwikis;
	private List<APIUserGroup> usergroups;

	public static APIInfo create(List<Config.WikiEntry> wikis, List<DTOs.GenAPIResult> siteinfos) {
		if (wikis.size() != siteinfos.size())
			throw new IllegalArgumentException(
				"expected one siteinfo result per wiki, got " + wikis.size() + " wikis and " + siteinfos.size() + " results");
		var res = new APIInfo();
		res.wikis = List.copyOf(wikis);

		var perWiki = new LinkedHashMap<Config.WikiEntry, DTOs.GenAPIResult>();
		for (int i = 0; i < wikis.size(); i++)
			perWiki.put(wikis.get(i), siteinfos.get(i));

		res.wikiInfos = createWikiInfos(perWiki);
		res.namespaces = mergeNamespaces(perWiki);
		res.interwikis = mergeInterwikis(perWiki);
		res.usergroups = mergeUsergroups(perWiki);
		return res;
	}

	private static List<APIWikiInfo> createWikiInfos(
			Map<Config.WikiEntry, DTOs.GenAPIResult> perWiki) {
		var infos = new ArrayList<APIWikiInfo>();
		for (var e : perWiki.entrySet()) {
			var query = e.getValue().getQuery();
			var generator = query == null || query.getGeneral() == null
				? null
				: StringUtils.trimToNull(query.getGeneral().getGenerator());
			var mediaWikiVersion = generator == null
				? null
				: Strings.CI.removeStart(generator, "MediaWiki ");
			var extensions = new ArrayList<APIExtension>();
			var seen = new HashSet<String>();
			if(query != null && query.getExtensions() != null) {
				for (var ext : query.getExtensions()) {
					if(ext == null)
						continue;
					var name = StringUtils.trimToNull(ext.getName());
					if(name == null || !seen.add(normalizeExtensionName(name)))
						continue;
					var version = StringUtils.trimToNull(ext.getVersion());
					if(version == null)
						version = StringUtils.trimToNull(ext.getVcsVersion());
					extensions.add(new APIExtension(name, version, ext.getType()));
				}
			}
			extensions.sort(Comparator.comparing(APIExtension::getName,
					String.CASE_INSENSITIVE_ORDER)
				.thenComparing(APIExtension::getName));
			infos.add(new APIWikiInfo(new WikiName(e.getKey().name()),
				mediaWikiVersion, List.copyOf(extensions)));
		}
		return List.copyOf(infos);
	}

	/** Returns the version info for one configured wiki, or null when absent. */
	public @Nullable APIWikiInfo getWikiInfo(String wikiName) {
		return getWikiInfo(new WikiName(wikiName));
	}

	/** Returns the version info for one configured wiki, or null when absent. */
	public @Nullable APIWikiInfo getWikiInfo(WikiName wiki) {
		if(wikiInfos == null)
			return null;
		for(var info : wikiInfos)
			if(info.getWiki().equals(wiki))
				return info;
		return null;
	}

	/** Returns the MediaWiki version reported by a wiki, or null when unavailable. */
	public @Nullable String getMediaWikiVersion(String wikiName) {
		var info = getWikiInfo(wikiName);
		return info == null ? null : info.getMediaWikiVersion();
	}

	/** True when at least one configured wiki reported extensions. */
	public boolean hasExtensions() {
		return wikiInfos != null && wikiInfos.stream()
			.anyMatch(info -> !info.getExtensions().isEmpty());
	}

	/**
	 * Finds the version of an extension on a wiki, matching either the
	 * paraminfo {@code source} or its localized {@code sourcename}.
	 */
	public @Nullable String findExtensionVersion(WikiName wiki,
			@Nullable String source, @Nullable String sourceName) {
		var info = getWikiInfo(wiki);
		if(info == null)
			return null;
		var extension = info.findExtension(source, sourceName);
		return extension == null ? null : extension.getVersion();
	}

	static String normalizeExtensionName(String name) {
		return name.replace("\u00AD", "")
			.replace(" ", "")
			.replace("_", "")
			.toLowerCase(Locale.ROOT);
	}

	private static List<APINamespace> mergeNamespaces(Map<Config.WikiEntry, DTOs.GenAPIResult> perWiki) {
		var byId = new LinkedHashMap<Integer, List<WikiSource>>();
		for (var e : perWiki.entrySet()) {
			var namespaces = e.getValue().getQuery().getNamespaces();
			if (namespaces == null)
				continue;
			for (var ns : namespaces.values())
				byId.computeIfAbsent(ns.getId(), k -> new ArrayList<>())
					.add(new WikiSource(new WikiName(e.getKey().name()), ns));
		}
		var namespaces = byId.entrySet().stream()
			.map(e -> new APINamespace(e.getKey(), e.getValue()))
			.sorted(Comparator.comparing(APINamespace::getId))
			.toList();
		claimSwitchNames(namespaces);
		dedupeJavaNames(namespaces, APINamespace::getJavaName, (ns, n) -> ns.javaName = n);
		return namespaces;
	}

	/**
	 * The fromName-switch labels must be unique across all namespaces or the
	 * generated switch does not compile: the same localized name can occur
	 * on several wikis (e.g. "Wikipedia" for the project namespace on EN and
	 * DE). Canonical labels are claimed first (they always win), then the
	 * localized ones in namespace order; already-claimed names are skipped.
	 */
	private static void claimSwitchNames(List<APINamespace> namespaces) {
		var claimed = new java.util.HashSet<String>();
		for (var ns : namespaces)
			ns.claimName(ns.getLabel(), claimed);
		for (var ns : namespaces)
			for (var v : ns.getAlternativeLabels() == null ? List.<String>of() : List.copyOf(ns.getAlternativeLabels().values()))
				ns.claimName(v, claimed);
	}

	private static List<APIInterwiki> mergeInterwikis(Map<Config.WikiEntry, DTOs.GenAPIResult> perWiki) {
		var byPrefix = new LinkedHashMap<String, APIInterwiki>();
		for (var e : perWiki.entrySet()) {
			var interwikimap = e.getValue().getQuery().getInterwikimap();
			if (interwikimap == null)
				continue;
			for (var iw : interwikimap)
				byPrefix.putIfAbsent(iw.getPrefix(), new APIInterwiki(iw, perWiki.keySet()));
		}
		var interwikis = byPrefix.values().stream().sorted().toList();
		dedupeJavaNames(interwikis, APIInterwiki::getJavaName, (iw, n) -> iw.javaName = n);
		return interwikis;
	}

	private static List<APIUserGroup> mergeUsergroups(Map<Config.WikiEntry, DTOs.GenAPIResult> perWiki) {
		var byName = new LinkedHashMap<String, DTOs.GenAPIQuery.UserGroup>();
		for (var result : perWiki.values()) {
			var groups = result.getQuery().getUsergroups();
			if (groups == null)
				continue;
			for (var g : groups)
				byName.putIfAbsent(g.getName(), g);
		}
		var usergroups = byName.values().stream()
			.map(APIUserGroup::new)
			.sorted()
			.toList();
		dedupeJavaNames(usergroups, APIUserGroup::getJavaName, (g, n) -> g.javaName = n);
		return usergroups;
	}

	/**
	 * Maps an arbitrary siteinfo name (interwiki prefix, user group, namespace)
	 * to a valid Java enum-constant identifier: common Latin accents are
	 * transliterated, everything else that is not A-Z/0-9 becomes an
	 * underscore, runs collapse, and a leading digit gets a prefix.
	 */
	static String toConstName(String name) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			String mapped = switch (Character.toLowerCase(c)) {
				case '\u00e0', '\u00e1', '\u00e2', '\u00e3', '\u00e4', '\u00e5', '\u00e6' -> "A";
				case '\u00e8', '\u00e9', '\u00ea', '\u00eb' -> "E";
				case '\u00ec', '\u00ed', '\u00ee', '\u00ef' -> "I";
				case '\u00f2', '\u00f3', '\u00f4', '\u00f5', '\u00f6', '\u00f8' -> "O";
				case '\u00f9', '\u00fa', '\u00fb', '\u00fc' -> "U";
				case '\u00fd', '\u00ff' -> "Y";
				case '\u00e7' -> "C";
				case '\u00f1' -> "N";
				case '\u00df' -> "SS";
				default -> null;
			};
			if (mapped != null) {
				sb.append(mapped);
				continue;
			}
			if (c >= 'a' && c <= 'z') sb.append((char) (c - 32));
			else if (c >= 'A' && c <= 'Z' || c >= '0' && c <= '9') sb.append(c);
			else sb.append('_');
		}
		String n = sb.toString().replaceAll("_+", "_");
		// drop trailing separator noise (leading underscores may carry meaning)
		n = n.replaceAll("_+$", "");
		if (n.isEmpty()) n = "X_" + Math.abs(name.hashCode());
		if (Character.isDigit(n.charAt(0))) n = "X_" + n;
		return n;
	}

	/**
	 * Deduplicates the generated enum-constant names across a merged list:
	 * the first item keeps the plain name, later collisions get an _ALT
	 * suffix (repeatedly, if needed). Without this, two raw names that map
	 * to the same constant (e.g. "pokewiki" and "pokéwiki") would produce
	 * a duplicate enum constant, which javac treats as an enter-phase
	 * error and then skips annotation processing altogether - breaking
	 * every lombok class in the generated project.
	 */
	private static <T> void dedupeJavaNames(List<T> items,
			java.util.function.Function<T, String> get,
			java.util.function.BiConsumer<T, String> set) {
		var used = new HashSet<String>();
		for (var item : items) {
			String name = get.apply(item);
			String unique = name;
			while (!used.add(unique))
				unique += "_ALT";
			if (!unique.equals(name))
				set.accept(item, unique);
		}
	}

	/** localized name of a namespace on one configured wiki */
	public String getNamespaceLabel(int id, String wikiName) {
		var wiki = new WikiName(wikiName);
		for (var ns : namespaces) {
			if(ns.getId() == id)
				return ns.getLabel(wiki);
		}
		return switch(id) {
			case 4 -> "Project";
			case 5 -> "Project talk";
			default -> "";
		};
	}

	@Getter
	public static class APIInterwiki implements Comparable<APIInterwiki> {

		private String javaName;
		private String url;
		private String prefix;
		/** the configured wiki this interwiki points at, or null if none match */
		private WikiName wiki;

		public APIInterwiki(DTOs.GenAPIInterwiki iw, Iterable<Config.WikiEntry> wikis) {
			javaName = toConstName(iw.getPrefix());
			url = iw.getUrl();
			prefix = iw.getPrefix();
			this.wiki = linkWiki(iw, wikis);
		}

		/**
		 * Link the interwiki to one of the configured wikis by comparing the
		 * interwiki url's host with each configured wiki url's host.
		 */
		private static WikiName linkWiki(DTOs.GenAPIInterwiki iw, Iterable<Config.WikiEntry> wikis) {
			var iwHost = host(iw.getUrl());
			if (iwHost == null)
				return null;
			for (var wiki : wikis) {
				if (iwHost.equals(host(wiki.url())))
					return new WikiName(wiki.name());
			}
			return null;
		}

		private static String host(String url) {
			try {
				return URI.create(url).getHost();
			} catch (RuntimeException e) {
				return null;
			}
		}

		@Override
		public int compareTo(APIInterwiki o) {
			return prefix.compareTo(o.prefix);
		}
	}

	@Getter
	public static class APIUserGroup implements Comparable<APIUserGroup> {

		private String javaName;
		private String wikiName;

		public APIUserGroup(DTOs.GenAPIQuery.UserGroup group) {
			javaName = toConstName(group.getName());
			if ("*".equals(group.getName()))
				javaName = "STAR";
			wikiName = group.getName();
		}

		@Override
		public int compareTo(APIUserGroup o) {
			return wikiName.compareTo(o.wikiName);
		}
	}

	@Getter
	public static class APINamespace {

		private String javaName;
		private int id;
		private String prefix;
		private String label;
		/** wiki name → alternative localized name; null when none differ from the canonical one */
		private Map<WikiName, String> alternativeLabels;
		/** wiki name → alternative localized prefix (label + ':'); null when none differ */
		private Map<WikiName, String> alternativePrefixes;
		/** unique names for the generated fromName-switch (canonical first) */
		private final java.util.LinkedHashSet<String> switchNames = new java.util.LinkedHashSet<>();

		public APINamespace(int id, List<WikiSource> sources) {
			this.id = id;
			if (id == 0) {
				javaName = "MAIN";
				prefix = "";
				label = "Main";
				return;
			}
			var first = sources.getFirst().ns();
			javaName = toConstName(canonical(first));
			prefix = canonical(first) + ":";
			label = canonical(first);

			var altLabels = new LinkedHashMap<WikiName, String>();
			for (var source : sources) {
				if (!source.ns().getName().equals(canonical(source.ns())))
					altLabels.put(source.wiki(), source.ns().getName());
			}
			if (!altLabels.isEmpty()) {
				this.alternativeLabels = altLabels;
				var altPrefixes = new LinkedHashMap<WikiName, String>();
				altLabels.forEach((wiki, name) -> altPrefixes.put(wiki, name + ":"));
				this.alternativePrefixes = altPrefixes;
			}
		}

		/** localized label on one wiki, falling back to the canonical label */
		public String getLabel(WikiName wiki) {
			if(alternativeLabels != null && alternativeLabels.containsKey(wiki))
				return alternativeLabels.get(wiki);
			return label;
		}

		/** claims a switch label if nobody else took it yet */
		void claimName(String name, java.util.Set<String> claimed) {
			if (claimed.add(name))
				switchNames.add(name);
		}

		public List<String> getSwitchNames() {
			return List.copyOf(switchNames);
		}

		private static String canonical(DTOs.GenAPINamespace ns) {
			return StringUtils.defaultIfBlank(ns.getCanonical(), ns.getName());
		}

		public boolean isTalk() {
			return id > 0 && id % 2 == 1;
		}
	}

	@Getter
	public static class APIWikiInfo {
		private final WikiName wiki;
		private final @Nullable String mediaWikiVersion;
		private final List<APIExtension> extensions;

		public APIWikiInfo(WikiName wiki, @Nullable String mediaWikiVersion,
				List<APIExtension> extensions) {
			this.wiki = wiki;
			this.mediaWikiVersion = mediaWikiVersion;
			this.extensions = extensions;
		}

		/** Finds an extension by source or localized source name. */
		public @Nullable APIExtension findExtension(@Nullable String source,
				@Nullable String sourceName) {
			String sourceKey = source == null ? null : normalizeExtensionName(source);
			String nameKey = sourceName == null ? null : normalizeExtensionName(sourceName);
			for(var extension : extensions) {
				var key = normalizeExtensionName(extension.getName());
				if(key.equals(sourceKey) || key.equals(nameKey))
					return extension;
			}
			return null;
		}
	}

	@Getter
	public static class APIExtension implements Comparable<APIExtension> {
		private final String name;
		private final @Nullable String version;
		private final @Nullable String type;

		public APIExtension(String name, @Nullable String version, @Nullable String type) {
			this.name = name;
			this.version = version;
			this.type = type;
		}

		/** The version for display, using {@code unknown} when unavailable. */
		public String getDisplayVersion() {
			return version == null || version.isBlank() ? "unknown" : version;
		}

		@Override
		public int compareTo(APIExtension o) {
			return name.compareToIgnoreCase(o.name);
		}
	}

	/** a namespace definition as seen on one wiki */
	public record WikiSource(WikiName wiki, DTOs.GenAPINamespace ns) {}
}
