package online.hegner.mwapigen.apigen.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIModule;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIParameter;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIParameter.GenAPIParameterType;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIQuery.UserGroup;

class ModelTest {

	private Config.WikiEntry pf = new Config.WikiEntry("PF", "https://pathfinderwiki.com");
	private Config.WikiEntry sf = new Config.WikiEntry("SF", "https://starfinderwiki.com");

	// ---- helpers -------------------------------------------------------

	private DTOs.GenAPIResult siteinfo(DTOs.GenAPIInterwiki iw) {
		var res = new DTOs.GenAPIResult();
		var q = new DTOs.GenAPIQuery();
		if (iw != null)
			q.setInterwikimap(List.of(iw));
		q.setUsergroups(List.of());
		q.setNamespaces(new LinkedHashMap<>());
		res.setQuery(q);
		return res;
	}

	private GenAPIParameter param(String name, GenAPIParameterType type, List<String> enumValues) {
		var p = new GenAPIParameter();
		p.setName(name);
		p.setEnumValues(enumValues);
		switch (type) {
			case ENUM -> p.setType(tools.jackson.databind.node.JsonNodeFactory.instance.arrayNode()
				.addAll(enumValues.stream().map(v -> tools.jackson.databind.node.JsonNodeFactory.instance.stringNode(v))
					.collect(java.util.stream.Collectors.toList())));
			case STRING -> p.setType(tools.jackson.databind.node.JsonNodeFactory.instance.stringNode("string"));
			default -> p.setType(tools.jackson.databind.node.JsonNodeFactory.instance.stringNode(type.getJsonValue()));
		}
		return p;
	}

	private GenAPIModule module(String path, GenAPIParameter... params) {
		var m = new GenAPIModule();
		m.setPath(path);
		m.setPrefix("");
		m.setParameters(new ArrayList<>(List.of(params)));
		return m;
	}

	// ---- APIInfo -------------------------------------------------------

	@Test
	void interwikiLinkedByHost() {
		var iw = new DTOs.GenAPIInterwiki();
		iw.setPrefix("pfw");
		iw.setUrl("https://pathfinderwiki.com/wiki/$1");
		var info = APIInfo.create(
			List.of(pf, sf),
			List.of(siteinfo(iw), siteinfo(null)));
		assertEquals("PFW", info.getInterwikis().getFirst().getJavaName());
		assertEquals(new WikiName("PF"), info.getInterwikis().getFirst().getWiki());
	}

	@Test
	void interwikisUnionDedupSorted() {
		var a = new DTOs.GenAPIInterwiki();
		a.setPrefix("zz");
		a.setUrl("https://example.org/wiki/$1");
		var b = new DTOs.GenAPIInterwiki();
		b.setPrefix("aa");
		b.setUrl("https://example.org/wiki/$1");
		var pfRes = siteinfo(null);
		pfRes.getQuery().setInterwikimap(List.of(a, b));
		var bDup = new DTOs.GenAPIInterwiki();
		bDup.setPrefix("aa");
		bDup.setUrl("https://other.example.org/wiki/$1");
		var sfRes = siteinfo(null);
		sfRes.getQuery().setInterwikimap(List.of(bDup));

		// bDup (same prefix "aa") from the second wiki is deduplicated
		var info = APIInfo.create(List.of(pf, sf), List.of(pfRes, sfRes));
		assertEquals(List.of("aa", "zz"),
			info.getInterwikis().stream().map(APIInfo.APIInterwiki::getPrefix).toList());
		// first occurrence wins: url from the first wiki, no wiki linkage
		assertEquals("https://example.org/wiki/$1", info.getInterwikis().getFirst().getUrl());
		assertNull(info.getInterwikis().getFirst().getWiki());
	}

	@Test
	void namespacesMergedWithAlternatives() {
		var res1 = siteinfo(null);
		var ns1 = new DTOs.GenAPINamespace();
		ns1.setId(14);
		ns1.setCanonical("Category");
		ns1.setName("Kategorie");
		res1.getQuery().getNamespaces().put(14, ns1);

		var res2 = siteinfo(null);
		var ns2 = new DTOs.GenAPINamespace();
		ns2.setId(14);
		ns2.setCanonical("Category");
		ns2.setName("Category");
		res2.getQuery().getNamespaces().put(14, ns2);

		var info = APIInfo.create(List.of(pf, sf), List.of(res1, res2));
		var ns = info.getNamespaces().getFirst();
		assertEquals(14, ns.getId());
		assertEquals("CATEGORY", ns.getJavaName());
		assertEquals("Category:", ns.getPrefix());
		assertEquals("Category", ns.getLabel());
		assertEquals(Map.of(new WikiName("PF"), "Kategorie"), ns.getAlternativeLabels());
		assertEquals(Map.of(new WikiName("PF"), "Kategorie:"), ns.getAlternativePrefixes());
	}

	@Test
	void namespaceMainSpecialCased() {
		var res = siteinfo(null);
		var ns = new DTOs.GenAPINamespace();
		ns.setId(0);
		ns.setCanonical("");
		ns.setName("(Main)");
		res.getQuery().getNamespaces().put(0, ns);
		var info = APIInfo.create(List.of(pf), List.of(res));
		var main = info.getNamespaces().getFirst();
		assertEquals("MAIN", main.getJavaName());
		assertEquals("", main.getPrefix());
		assertEquals("Main", main.getLabel());
		assertNull(main.getAlternativeLabels());
		assertTrue(main.isTalk() == false);
	}

	@Test
	void userGroupStar() {
		var res = siteinfo(null);
		res.getQuery().setUsergroups(List.of(userGroup("*"), userGroup("sysop")));
		var info = APIInfo.create(List.of(pf), List.of(res));
		assertEquals(List.of("STAR", "SYSOP"),
			info.getUsergroups().stream().map(APIInfo.APIUserGroup::getJavaName).toList());
		assertEquals("*", info.getUsergroups().getFirst().getWikiName());
	}

	@Test
	void userGroupsUnionSorted() {
		var res1 = siteinfo(null);
		res1.getQuery().setUsergroups(List.of(userGroup("b"), userGroup("a")));
		var res2 = siteinfo(null);
		res2.getQuery().setUsergroups(List.of(userGroup("a")));
		var info = APIInfo.create(List.of(pf, sf), List.of(res1, res2));
		assertEquals(List.of("a", "b"),
			info.getUsergroups().stream().map(APIInfo.APIUserGroup::getWikiName).toList());
	}

	@Test
	void mediaWikiAndExtensionVersionsFromSiteinfo() {
		var res = siteinfo(null);
		var general = new DTOs.GenAPIQuery.GenAPIGeneral();
		general.setGenerator("MediaWiki 1.43.13");
		res.getQuery().setGeneral(general);
		var smw = new DTOs.GenAPIQuery.GenAPIExtension();
		smw.setName("SemanticMediaWiki");
		smw.setVersion("7.4.1");
		smw.setType("semantic");
		var vcsOnly = new DTOs.GenAPIQuery.GenAPIExtension();
		vcsOnly.setName("UniversalLanguageSelector");
		vcsOnly.setVcsVersion("abc123");
		var noVersion = new DTOs.GenAPIQuery.GenAPIExtension();
		noVersion.setName("NoVersionExtension");
		var unnamed = new DTOs.GenAPIQuery.GenAPIExtension();
		unnamed.setVersion("1.0");
		res.getQuery().setExtensions(List.of(unnamed, vcsOnly, smw, noVersion));

		var info = APIInfo.create(List.of(pf), List.of(res));
		assertEquals("1.43.13", info.getMediaWikiVersion("PF"));
		assertNull(info.getMediaWikiVersion("SF"));
		assertTrue(info.hasExtensions());
		var wikiInfo = info.getWikiInfo("PF");
		assertEquals(List.of("NoVersionExtension", "SemanticMediaWiki",
				"UniversalLanguageSelector"),
			wikiInfo.getExtensions().stream().map(APIInfo.APIExtension::getName).toList());
		assertEquals("7.4.1", info.findExtensionVersion(new WikiName("PF"),
			"SemanticMediaWiki", "Semantic Media Wiki"));
		assertEquals("abc123", info.findExtensionVersion(new WikiName("PF"),
			"UniversalLanguageSelector", "Universal\u00ADLanguage\u00ADSelector"));
		assertNull(info.findExtensionVersion(new WikiName("SF"),
			"SemanticMediaWiki", null));
		assertEquals("unknown", wikiInfo.getExtensions().getFirst().getDisplayVersion());
	}

	@Test
	void extensionModuleResolvesVersionFromSiteinfo() {
		var res = siteinfo(null);
		var smw = new DTOs.GenAPIQuery.GenAPIExtension();
		smw.setName("SemanticMediaWiki");
		smw.setVersion("7.4.1");
		res.getQuery().setExtensions(List.of(smw));
		var info = APIInfo.create(List.of(pf), List.of(res));

		var mod = module("smwbrowse");
		mod.setSource("SemanticMediaWiki");
		mod.setSourcename("Semantic Media Wiki");
		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod)), info);

		assertTrue(api.isExtension());
		assertEquals("Semantic Media Wiki", api.getExtensionName());
		assertEquals("7.4.1", api.getExtensionVersion());

		var core = module("query");
		core.setSource("MediaWiki");
		core.setSourcename("MediaWiki");
		var coreApi = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, core)), info);
		assertFalse(coreApi.isExtension());
		assertNull(coreApi.getExtensionVersion());
	}

	@Test
	void toConstNameTransliteratesAndSanitizes() {
		assertEquals("POKEWIKI", APIInfo.toConstName("pokéwiki"));
		assertEquals("ZH_CLASSICAL", APIInfo.toConstName("zh-classical"));
		assertEquals("X_4CHAN", APIInfo.toConstName("4chan"));
		// symbol-only names fall back to a stable hash-derived constant
		assertTrue(APIInfo.toConstName("*").matches("X_\\d+"));
	}

	@Test
	void interwikiConstNamesDedupedAfterTransliteration() {
		// "pokewiki" and "pokéwiki" both map to POKEWIKI; the second must
		// get an _ALT suffix instead of a duplicate enum constant
		var a = new DTOs.GenAPIInterwiki();
		a.setPrefix("pokewiki");
		a.setUrl("https://pokewiki.de/$1");
		var b = new DTOs.GenAPIInterwiki();
		b.setPrefix("pokéwiki");
		b.setUrl("https://pokewiki.de/$1");
		var pfRes = siteinfo(null);
		pfRes.getQuery().setInterwikimap(List.of(a));
		var sfRes = siteinfo(null);
		sfRes.getQuery().setInterwikimap(List.of(b));

		var info = APIInfo.create(List.of(pf, sf), List.of(pfRes, sfRes));
		assertEquals(List.of("POKEWIKI", "POKEWIKI_ALT"),
			info.getInterwikis().stream().map(APIInfo.APIInterwiki::getJavaName).toList());
	}

	@Test
	void namespaceSwitchLabelsClaimedCanonicallyFirst() {
		// ns 14 "Category" (localized "Wikipedia" on PF) and ns 100
		// canonically named "Wikipedia": the canonical label wins the
		// fromName-switch, the colliding localized alias is skipped
		var res1 = siteinfo(null);
		var cat = new DTOs.GenAPINamespace();
		cat.setId(14);
		cat.setCanonical("Category");
		cat.setName("Wikipedia");
		res1.getQuery().getNamespaces().put(14, cat);
		var res2 = siteinfo(null);
		var wiki = new DTOs.GenAPINamespace();
		wiki.setId(100);
		wiki.setCanonical("Wikipedia");
		wiki.setName("Wikipedia");
		res2.getQuery().getNamespaces().put(100, wiki);

		var info = APIInfo.create(List.of(pf, sf), List.of(res1, res2));
		var catNs = info.getNamespaces().getFirst();
		var wikiNs = info.getNamespaces().getLast();
		assertEquals("CATEGORY", catNs.getJavaName());
		assertEquals("WIKIPEDIA", wikiNs.getJavaName());
		// canonical pass claims "Wikipedia" for ns 100; PF's alias is skipped
		assertEquals(List.of("Category"), catNs.getSwitchNames());
		assertEquals(List.of("Wikipedia"), wikiNs.getSwitchNames());
	}

	private UserGroup userGroup(String name) {
		var g = new UserGroup();
		g.setName(name);
		return g;
	}

	// ---- APIModule.javaName / APIEnumValue.safeName / APIParam.safeName --

	@Test
	void javaNameDerivation() {
		var m = new GenAPIModule();
		m.setPath("query+categorymembers");
		// prefix  → QueryCategorymembers
		assertEquals("QueryCategorymembers", APIModule.javaName(m));
		m.setPath("main");
		assertEquals("Main", APIModule.javaName(m));
	}

	@Test
	void javaNameUsesPrefix() {
		var m = new GenAPIModule();
		m.setPath("parse");
		assertEquals("Parse", APIModule.javaName(m));
	}

	@Test
	void safeNames() {
		assertEquals("_continue", APIParam.safeName("continue"));
		assertEquals("pageid", APIParam.safeName("pageid"));
		assertEquals("_class", APIParam.safeName("class"));
		// separator characters camel-case, leading digits get an underscore
		assertEquals("actionQuery", APIParam.safeName("action-query"));
		assertEquals("aB", APIParam.safeName("a.b"));
		assertEquals("_2page", APIParam.safeName("2page"));
	}

	@Test
	void enumValueSafeNames() {
		assertEquals("EMPTY", APIEnumValue.safeName(""));
		assertEquals("NOT_1", APIEnumValue.safeName("!1"));
		assertEquals("V_2", APIEnumValue.safeName("2"));
		assertEquals("WITH_DASH", APIEnumValue.safeName("with-dash"));
		// dots and spaces act as separators, "+" becomes _PLUS_
		assertEquals("SR_EC_NORMALIZED", APIEnumValue.safeName("sr-ec(normalized)"));
		assertEquals("WITH_DOT", APIEnumValue.safeName("with.dot"));
		assertEquals("WITH_SPACE", APIEnumValue.safeName("with space"));
		assertEquals("C_PLUS", APIEnumValue.safeName("c+"));
	}

	// ---- APIModule.create: merging across wikis ------------------------

	@Test
	void moduleSupportAndParameterMerge() {
		var pfMod = module("parse",
			param("title", GenAPIParameterType.TITLE, null),
			param("prop", GenAPIParameterType.ENUM, List.of("text", "wikitext")));
		var sfMod = module("parse",
			param("title", GenAPIParameterType.TITLE, null),
			param("prop", GenAPIParameterType.ENUM, List.of("text", "langlinks")),
			param("onlypst", GenAPIParameterType.BOOLEAN, null));

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod, sf, sfMod)),
			APIInfo.create(List.of(pf, sf), List.of(siteinfo(null), siteinfo(null))));

		assertEquals(new LinkedHashSet<>(List.of(new WikiName("PF"), new WikiName("SF"))),
			api.getSupportedWikis());
		assertEquals("Parse", api.getJavaName());
		assertEquals("parse", api.getPath());

		var prop = api.getParameters().stream()
			.filter(p -> p.getRawName().equals("prop")).findFirst().orElseThrow();
		assertEquals("ParseProp", prop.getJavaType());
		assertEquals(Set.of(new WikiName("PF"), new WikiName("SF")), prop.getSupportedWikis());
		// enum values unioned, sorted by raw value (determinism)
		assertEquals(List.of("langlinks", "text", "wikitext"),
			prop.getEnumValues().stream().map(APIEnumValue::getValue).toList());

		var onlypst = api.getParameters().stream()
			.filter(p -> p.getRawName().equals("onlypst")).findFirst().orElseThrow();
		assertEquals(Set.of(new WikiName("SF")), onlypst.getSupportedWikis());
	}

	@Test
	void typeConflictEnumVsScalarFallsBackToString() {
		var pfMod = module("query+xyz",
			param("dir", GenAPIParameterType.ENUM, List.of("asc", "desc")));
		var sfMod = module("query+xyz",
			param("dir", GenAPIParameterType.STRING, null));

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod, sf, sfMod)),
			APIInfo.create(List.of(pf, sf), List.of(siteinfo(null), siteinfo(null))));

		var dir = api.getParameters().getFirst();
		assertEquals("String", dir.getJavaType());
		assertFalse(dir.requiresEnum());
	}

	@Test
	void multiConflictTakesTrue() {
		var pfMod = module("query+abc",
			param("plimit", GenAPIParameterType.INTEGER, null));
		var sfMod = module("query+abc",
			param("plimit", GenAPIParameterType.INTEGER, null));
		sfMod.getParameters().getFirst().setMulti(true);

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod, sf, sfMod)),
			APIInfo.create(List.of(pf, sf), List.of(siteinfo(null), siteinfo(null))));

		assertTrue(api.getParameters().getFirst().isMulti());
		assertEquals("List<Long>", api.getParameters().getFirst().getJavaValueType());
	}

	@Test
	void deprecatedParamFilteredPerWikiButKeptIfLiveElsewhere() {
		var pfMod = module("query+live",
			param("fresh", GenAPIParameterType.BOOLEAN, null));
		var sfMod = module("query+live",
			param("fresh", GenAPIParameterType.BOOLEAN, null),
			param("legacy", GenAPIParameterType.BOOLEAN, null));
		sfMod.getParameters().stream()
			.filter(p -> p.getName().equals("legacy")).findFirst().orElseThrow()
			.setDeprecated(true);

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod, sf, sfMod)),
			APIInfo.create(List.of(pf, sf), List.of(siteinfo(null), siteinfo(null))));

		// "legacy" exists only on SF and is deprecated there → dropped entirely
		assertTrue(api.getParameters().stream().noneMatch(p -> p.getRawName().equals("legacy")));

		// now deprecate "fresh" on PF only: it must survive, supported on SF only
		pfMod.getParameters().getFirst().setDeprecated(true);
		var api2 = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod, sf, sfMod)),
			APIInfo.create(List.of(pf, sf), List.of(siteinfo(null), siteinfo(null))));
		var fresh = api2.getParameters().stream()
			.filter(p -> p.getRawName().equals("fresh")).findFirst().orElseThrow();
		assertEquals(Set.of(new WikiName("SF")), fresh.getSupportedWikis());
	}

	@Test
	void deprecatedEnumValuesDroppedWhereDeprecatedKeptElsewhere() {
		var pfMod = module("query+enum",
			param("show", GenAPIParameterType.ENUM, List.of("a", "b", "c")));
		var sfMod = module("query+enum",
			param("show", GenAPIParameterType.ENUM, List.of("a", "b", "c")));
		sfMod.getParameters().getFirst().setDeprecatedvalues(List.of("b"));

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod, sf, sfMod)),
			APIInfo.create(List.of(pf, sf), List.of(siteinfo(null), siteinfo(null))));

		var show = api.getParameters().getFirst();
		var byValue = new LinkedHashMap<String, APIEnumValue>();
		show.getEnumValues().forEach(v -> byValue.put(v.getValue(), v));
		assertEquals(3, byValue.size());
		assertEquals(Set.of(new WikiName("PF")), byValue.get("b").getSupportedWikis());
	}

	@Test
	void enumValuesSupportedNowhereAreDropped() {
		var pfMod = module("query+enum",
			param("show", GenAPIParameterType.ENUM, List.of("a", "b")));
		var sfMod = module("query+enum",
			param("show", GenAPIParameterType.ENUM, List.of("a", "c")));
		pfMod.getParameters().getFirst().setDeprecatedvalues(List.of("b"));
		sfMod.getParameters().getFirst().setDeprecatedvalues(List.of("c"));

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod, sf, sfMod)),
			APIInfo.create(List.of(pf, sf), List.of(siteinfo(null), siteinfo(null))));

		var show = api.getParameters().getFirst();
		assertEquals(List.of("a"), show.getEnumValues().stream().map(APIEnumValue::getValue).toList());
	}

	@Test
	void enumValueSafeNameDedupWithAltSuffix() {
		var pfMod = module("query+d",
			param("v", GenAPIParameterType.ENUM, List.of("a", "A")));

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));

		var v = api.getParameters().getFirst();
		var names = v.getEnumValues().stream().map(APIEnumValue::getSafeName).toList();
		// "a" → A, "A" → A (collision) → deduped to A_ALT
		assertEquals(List.of("A", "A_ALT"), names);
	}

	@Test
	void requiredOptionalSplitAndTokenNotRequired() {
		// NB: use a path that is not a pageSetter module, so "title" survives
		var pfMod = module("query+watchlistraw",
			param("title", GenAPIParameterType.TITLE, null),
			param("token", GenAPIParameterType.STRING, null));
		pfMod.getParameters().get(0).setRequired(true);
		pfMod.getParameters().get(1).setRequired(true);
		pfMod.getParameters().get(1).setTokentype(
			DTOs.GenAPIParameter.GenAPITokenType.CSRF);

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));

		assertEquals(1, api.getRequiredParameters().size());
		assertEquals("title", api.getRequiredParameters().getFirst().getRawName());
		assertEquals(1, api.getOptionalParameters().size());
		assertTrue(api.getOptionalParameters().getFirst().isToken());
	}

	@Test
	void continueAndLimitExtraction() {
		var pfMod = module("query+allcategories",
			param("aclimit", GenAPIParameterType.LIMIT, null),
			param("accontinue", GenAPIParameterType.STRING, null),
			param("acfrom", GenAPIParameterType.STRING, null));
		// prefixed names don't match the literal "continue"/"limit" → no extraction
		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		assertNull(api.getResultContinueParam());
		assertNull(api.getResultLimitParam());

		var mod2 = module("query+allcategories",
			param("limit", GenAPIParameterType.LIMIT, null),
			param("continue", GenAPIParameterType.STRING, null));
		var api2 = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod2)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		assertEquals("continue", api2.getResultContinueParam().getRawName());
		assertEquals("limit", api2.getResultLimitParam().getRawName());
		// the continue param is extracted out of the parameter list; the limit
		// param stays (bots-parent keeps it and only records the reference)
		assertTrue(api2.getParameters().stream().noneMatch(p -> p.getRawName().equals("continue")));
		assertTrue(api2.getParameters().stream().anyMatch(p -> p.getRawName().equals("limit")));
	}

	@Test
	void continueFallsBackToFromThenOffset() {
		var mod = module("query+allimages",
			param("limit", GenAPIParameterType.LIMIT, null),
			param("from", GenAPIParameterType.TIMESTAMP, null));
		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		assertEquals("from", api.getResultContinueParam().getRawName());

		var mod2 = module("query+allimages",
			param("limit", GenAPIParameterType.LIMIT, null),
			param("offset", GenAPIParameterType.STRING, null));
		var api2 = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod2)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		assertEquals("offset", api2.getResultContinueParam().getRawName());
	}

	@Test
	void pageSetterUsesClassPrefix() {
		var mod = module("parse",
			param("page", GenAPIParameterType.TITLE, null),
			param("pageid", GenAPIParameterType.INTEGER, null),
			param("text", GenAPIParameterType.TEXT, null));

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));

		assertNotNull(api.getPageSetter());
		assertEquals("Parse", api.getJavaName());
		assertEquals(new APIModule.PageSetter("pageid", "page", false, false), api.getPageSetter());
		// page/pageid params removed from the list
		assertTrue(api.getParameters().stream().noneMatch(p -> p.getRawName().equals("page")));
		assertTrue(api.getParameters().stream().noneMatch(p -> p.getRawName().equals("pageid")));
		assertTrue(api.getParameters().stream().anyMatch(p -> p.getRawName().equals("text")));
	}

	@Test
	void requiresPostAndDescriptionMerged() {
		var pfMod = module("purge");
		pfMod.setDescription("Purge the cache");
		var sfMod = module("purge");
		sfMod.setDescription(null);
		sfMod.setMustbeposted(true);

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, pfMod, sf, sfMod)),
			APIInfo.create(List.of(pf, sf), List.of(siteinfo(null), siteinfo(null))));

		assertEquals("Purge the cache", api.getDescription());
		assertTrue(api.requiresPost());
	}

	// ---- resolveSubmodules ---------------------------------------------

	@Test
	void resolveSubmodulesLinksReferencedModules() {
		var listMod = module("query+categorymembers",
			param("cmtitle", GenAPIParameterType.TITLE, null));

		var queryMod = module("query",
			param("prop", GenAPIParameterType.ENUM, List.of("info", "revisions")));
		var submodules = new LinkedHashMap<String, String>();
		submodules.put("info", "query+info");
		submodules.put("revisions", "query+revisions");
		queryMod.getParameters().getFirst().setSubmodules(submodules);
		queryMod.getParameters().getFirst().setSubmoduleparamprefix("rv");
		queryMod.setPrefix("");

		var infoMod = module("query+info");
		infoMod.setPrefix("in");
		var revisionsMod = module("query+revisions");
		revisionsMod.setPrefix("rv");

		var query = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, queryMod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		var info = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, infoMod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		var revisions = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, revisionsMod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));

		var modules = Map.of(
			"query", query,
			"query+info", info,
			"query+revisions", revisions);
		query.resolveSubmodules(path -> modules.get(path));

		var prop = query.getParameters().getFirst();
		assertTrue(prop.isSubmodule());
		assertEquals("QueryPropModule", prop.getJavaModuleType());
		assertEquals("QueryPropSubmodule", prop.getJavaSubmoduleType());
		assertEquals("QueryProp", prop.getJavaType());
		assertEquals("QueryInfo, QueryRevisions", prop.getReferencedModuleNames());

		var values = new LinkedHashMap<String, APIEnumValue>();
		prop.getEnumValues().forEach(v -> values.put(v.getValue(), v));
		assertEquals(info, values.get("info").getReferencedModule());
		assertEquals(revisions, values.get("revisions").getReferencedModule());
		assertEquals(List.of(prop), info.getReferencedBy());
		assertEquals("rv", prop.getSubmoduleParamPrefix());
	}

	@Test
	void resolveSubmodulesDropsValuesWithoutModule() {
		var queryMod = module("query",
			param("prop", GenAPIParameterType.ENUM, List.of("info", "deprecatedthing")));
		var submodules = new LinkedHashMap<String, String>();
		submodules.put("info", "query+info");
		submodules.put("deprecatedthing", "query+deprecatedthing");
		queryMod.getParameters().getFirst().setSubmodules(submodules);

		var query = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, queryMod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		var info = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, module("query+info"))),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));

		query.resolveSubmodules(path -> "query+info".equals(path) ? info : null);

		var prop = query.getParameters().getFirst();
		assertEquals(List.of("info"),
			prop.getEnumValues().stream().map(APIEnumValue::getValue).toList());
	}

	// ---- APIParam details ----------------------------------------------

	@Test
	void paramDetails() {
		var mod = module("query+revisions",
			param("rvlimit", GenAPIParameterType.LIMIT, null));
		mod.setPrefix("rv");
		mod.getParameters().getFirst().setMulti(true);
		mod.getParameters().getFirst().setHighmax(500L);

		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		var p = api.getParameters().getFirst();

		assertEquals("rvrvlimit", p.getPrefixedRawName());
		assertEquals("rvlimit", p.getSafeName());
		assertEquals("Integer", p.getJavaType());
		assertEquals("List<Integer>", p.getJavaValueType());
		assertEquals(500, p.getMaxValue());
		assertEquals("p.stream().map(v->v.toString()).collect(Collectors.joining(\"|\"))",
			p.getJsonValue("p"));
		assertFalse(p.isToken());
		assertNull(p.getTokenType());
		assertFalse(p.requiresEnum());
	}

	@Test
	void getJsonValueSingle() {
		var mod = module("query+xyz", param("pageid", GenAPIParameterType.INTEGER, null));
		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		assertEquals("p.toString()", api.getParameters().getFirst().getJsonValue("p"));
	}

	@Test
	void enumJavaTypeUsesModuleJavaNamePlusCapitalizedParam() {
		var mod = module("query+xyz",
			param("show", GenAPIParameterType.ENUM, List.of("minor", "!minor")));
		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		var p = api.getParameters().getFirst();
		assertEquals("QueryXyzShow", p.getJavaType());
		assertEquals("QueryXyzShow", p.getJavaValueType());
		assertTrue(p.requiresEnum());
		// values are sorted by raw string: "!minor" sorts before "minor"
		assertEquals("NOT_MINOR", p.getEnumValues().get(0).getSafeName());
		assertEquals("MINOR", p.getEnumValues().get(1).getSafeName());
	}

	@Test
	void namespaceAndGroupJavaTypes() {
		var mod = module("query+xyz",
			param("namespace", GenAPIParameterType.NAMESPACE, null),
			param("group", GenAPIParameterType.GROUP, null));
		var api = APIModule.create(
			new LinkedHashMap<>(Map.of(pf, mod)),
			APIInfo.create(List.of(pf), List.of(siteinfo(null))));
		// parameters are sorted by raw name: "group" < "namespace"; the shared
		// siteinfo enums are prefixed like every generated class
		assertEquals("UserGroup", api.getParameters().get(0).getJavaType());
		assertEquals("NS", api.getParameters().get(1).getJavaType());
	}
}
