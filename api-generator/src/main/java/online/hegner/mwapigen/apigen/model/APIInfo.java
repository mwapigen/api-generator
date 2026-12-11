package online.hegner.mwapigen.apigen.model;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;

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

		res.namespaces = mergeNamespaces(perWiki);
		res.interwikis = mergeInterwikis(perWiki);
		res.usergroups = mergeUsergroups(perWiki);
		return res;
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
		return byId.entrySet().stream()
			.map(e -> new APINamespace(e.getKey(), e.getValue()))
			.sorted(Comparator.comparing(APINamespace::getId))
			.toList();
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
		return byPrefix.values().stream().sorted().toList();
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
		return byName.values().stream()
			.map(APIUserGroup::new)
			.sorted()
			.toList();
	}

	@Getter
	public static class APIInterwiki implements Comparable<APIInterwiki> {

		private String javaName;
		private String url;
		private String prefix;
		/** the configured wiki this interwiki points at, or null if none match */
		private WikiName wiki;

		public APIInterwiki(DTOs.GenAPIInterwiki iw, Iterable<Config.WikiEntry> wikis) {
			javaName = iw.getPrefix().toUpperCase();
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
			javaName = group.getName().toUpperCase();
			if ("*".equals(javaName))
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

		public APINamespace(int id, List<WikiSource> sources) {
			this.id = id;
			if (id == 0) {
				javaName = "MAIN";
				prefix = "";
				label = "Main";
				return;
			}
			var first = sources.getFirst().ns();
			javaName = canonical(first).toUpperCase().replaceAll("[^A-Z]+", "_");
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

		private static String canonical(DTOs.GenAPINamespace ns) {
			return StringUtils.defaultIfBlank(ns.getCanonical(), ns.getName());
		}

		public boolean isTalk() {
			return id > 0 && id % 2 == 1;
		}
	}

	/** a namespace definition as seen on one wiki */
	public record WikiSource(WikiName wiki, DTOs.GenAPINamespace ns) {}
}
