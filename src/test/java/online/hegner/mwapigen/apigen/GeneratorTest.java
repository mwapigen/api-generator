package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.fetch.Fetcher;
import online.hegner.mwapigen.apigen.model.APIEnumValue;
import online.hegner.mwapigen.apigen.model.APIParam;
import online.hegner.mwapigen.apigen.model.APIModule;
import online.hegner.mwapigen.apigen.model.WikiName;
import tools.jackson.databind.node.JsonNodeFactory;

class GeneratorTest {

	/** serves fixtures from src/test/resources/generator, keyed by wiki + request */
	static class FixtureSource implements Generator.JsonSource {

		int siteinfoRequests = 0;
		int paraminfoRequests = 0;
		int maxParaminfoBatch = 0;

		@Override
		public String getJson(String url) {
			String wiki = url.contains("pathfinderwiki") ? "PF" : "SF";
			if (url.contains("action=paraminfo")) {
				paraminfoRequests++;
				var modules = queryParam(url, "modules").split("\\|");
				maxParaminfoBatch = Math.max(maxParaminfoBatch, modules.length);
				var array = JsonNodeFactory.instance.arrayNode();
				for (var module : modules) {
					var file = "generator/paraminfo-" + module + "-" + wiki + ".json";
					if (!Files.exists(Path.of("src/test/resources/" + file)))
						continue;
					var node = Fetcher.JSON.readTree(read(file));
					for (var m : node.path("paraminfo").path("modules"))
						array.add(m);
				}
				var paraminfo = JsonNodeFactory.instance.objectNode();
				paraminfo.set("modules", array);
				var result = JsonNodeFactory.instance.objectNode();
				result.set("paraminfo", paraminfo);
				return result.toString();
			}
			if (url.contains("meta=siteinfo")) {
				siteinfoRequests++;
				return read("generator/siteinfo-" + wiki + ".json");
			}
			if (url.contains("meta=allmessages"))
				return read("generator/allmessages-" + wiki + ".json");
			if (url.contains("list=pagepropnames"))
				return read("generator/pagepropnames-" + wiki + ".json");
			throw new IllegalArgumentException("No fixture for " + url);
		}

		static String queryParam(String url, String name) {
			for (var part : url.substring(url.indexOf('?') + 1).split("&")) {
				int eq = part.indexOf('=');
				if (eq > 0 && part.substring(0, eq).equals(name))
					return java.net.URLDecoder.decode(part.substring(eq + 1),
						java.nio.charset.StandardCharsets.UTF_8);
			}
			throw new IllegalArgumentException("No parameter " + name + " in " + url);
		}

		private static String read(String file) {
			try {
				return Files.readString(Path.of("src/test/resources/" + file));
			} catch (Exception e) {
				throw new IllegalArgumentException("Missing fixture file " + file, e);
			}
		}
	}

	private Config cfg() {
		return Config.load(Path.of("src/test/resources/config-valid.yaml"));
	}

	private Map<String, APIModule> fetch() {
		return new Generator(new FixtureSource()).fetchModules(cfg());
	}

	@Test
	void descriptionsInjectedFromAllmessages() {
		var modules = fetch();
		var parse = modules.get("parse");
		assertEquals("Parses content and returns parser output.", parse.getDescription());
		assertEquals("Text to parse.", param(parse, "text").getDescription());
		// query+info is supported by both wikis: the first (PF) wins
		var info = modules.get("query+info");
		assertEquals("Get basic page information.", info.getDescription());
		// messages that the wiki does not have stay null -> no javadoc
		assertNull(param(modules.get("main"), "action").getDescription());
		// the synthetic page parameter's message feeds the create() javadoc
		assertEquals("Parse the content of this page.", parse.getPageSetterDescription());
	}

	private static APIParam param(APIModule module, String name) {
		return module.getParameters().stream()
			.filter(p -> p.getRawName().equals(name))
			.findFirst().orElseThrow();
	}

	private static Map<String, APIEnumValue> values(APIModule module, String name) {
		return param(module, name).getEnumValues().stream()
			.collect(Collectors.toMap(APIEnumValue::getValue, Function.identity()));
	}

	// ---- module graph walk ----------------------------------------------

	@Test
	void walksModuleGraphFromMain() {
		var modules = fetch();
		// main → query, parse; query → query+info (both wikis),
		// query+parse and query+pageprops (PF only);
		// query+deprecatedthing is deprecated on PF and missing on SF → absent
		assertEquals(
			Set.of("main", "query", "parse", "query+info", "query+parse", "query+pageprops"),
			modules.keySet());
		assertEquals("main", modules.get("main").getPath());
	}

	@Test
	void mainActionLinksSubmodules() {
		var modules = fetch();
		var main = modules.get("main");
		var action = param(main, "action");
		assertTrue(action.isSubmodule());
		assertTrue(main.getRequiredParameters().stream()
			.anyMatch(p -> p.getRawName().equals("action")));

		var byValue = values(main, "action");
		assertEquals(modules.get("query"), byValue.get("query").getReferencedModule());
		assertEquals(modules.get("parse"), byValue.get("parse").getReferencedModule());
		// targets record the referencing parameter
		assertEquals(List.of(action), modules.get("query").getReferencedBy());
		assertEquals(List.of(action), modules.get("parse").getReferencedBy());
	}

	// ---- per-wiki support -------------------------------------------------

	@Test
	void partialWikiSupport() {
		var modules = fetch();
		// query+parse exists only in PF's paraminfo
		assertEquals(Set.of(new WikiName("PF")), modules.get("query+parse").getSupportedWikis());
		assertEquals(Set.of(new WikiName("PF"), new WikiName("SF")),
			modules.get("query+info").getSupportedWikis());

		// per-value support inside query.prop
		var byValue = values(modules.get("query"), "prop");
		assertEquals(Set.of(new WikiName("PF"), new WikiName("SF")),
			byValue.get("info").getSupportedWikis());
		assertEquals(Set.of(new WikiName("PF")), byValue.get("parse").getSupportedWikis());
		// enum value whose module is deprecated everywhere is dropped
		assertFalse(byValue.containsKey("deprecatedthing"));
	}

	@Test
	void deprecatedParameterDroppedFromWikiCopy() {
		var modules = fetch();
		// SF's parse has a deprecated "oldparam"; PF does not have it at all
		assertTrue(modules.get("parse").getParameters().stream()
			.noneMatch(p -> p.getRawName().equals("oldparam")));
	}

	// ---- submodule degradation guard (Task 5 review carry-forward) --------

	@Test
	void degradedSubmoduleParameterDropped() {
		var modules = fetch();
		var query = modules.get("query");
		// "list" is a submodule param on PF but a plain string on SF: the
		// merged type degrades to STRING while submodules remain → dropped
		assertTrue(query.getParameters().stream().noneMatch(p -> p.getRawName().equals("list")));
		// ... and its submodule target is never fetched
		assertFalse(modules.containsKey("query+allcategories"));
	}

	// ---- special cases ----------------------------------------------------

	@Test
	void pagepropsEnumFromPagepropnames() {
		var modules = fetch();
		var prop = param(modules.get("query+pageprops"), "prop");
		assertTrue(prop.requiresEnum());
		assertEquals(List.of("displaytitle", "hiddencat"),
			prop.getEnumValues().stream().map(APIEnumValue::getValue).toList());
		assertEquals(Set.of(new WikiName("PF")),
			prop.getEnumValues().getFirst().getSupportedWikis());
	}

	@Test
	void userGroupParametersUnified() {
		var modules = fetch();
		var group = param(modules.get("parse"), "group");
		assertEquals(DTOs.GenAPIParameter.GenAPIParameterType.GROUP, group.getType());
		assertEquals("UserGroup", group.getJavaType());
		assertFalse(group.requiresEnum());
	}

	// ---- siteinfo caching --------------------------------------------------

	@Test
	void siteinfoFetchedOncePerRun() {
		var src = new FixtureSource();
		new Generator(src).fetchModules(cfg());
		// one siteinfo request per wiki, although many modules are created
		assertEquals(2, src.siteinfoRequests);
	}

	@Test
	void paraminfoRequestsAreBatched() {
		var src = new FixtureSource();
		var modules = new Generator(src).fetchModules(cfg());
		assertFalse(modules.isEmpty());
		assertTrue(src.maxParaminfoBatch > 1,
			"expected multiple modules per request, max batch " + src.maxParaminfoBatch);
		assertTrue(src.maxParaminfoBatch <= Generator.PARAMINFO_BATCH_SIZE);
		// six fixture modules across two wikis previously took twelve requests
		assertTrue(src.paraminfoRequests < 12,
			"expected batched paraminfo requests, got " + src.paraminfoRequests);
	}

	@Test
	void paraminfoBatchesAreCappedAtFifty() {
		var base = new FixtureSource();
		var batches = new java.util.ArrayList<Integer>();
		var values = new StringBuilder();
		var submodules = new StringBuilder();
		for (int i = 0; i < 60; i++) {
			if (i > 0) {
				values.append(',');
				submodules.append(',');
			}
			values.append("\"m").append(i).append('"');
			submodules.append("\"m").append(i).append("\":\"query+m").append(i).append('"');
		}
		String mainJson = "{\"paraminfo\":{\"modules\":[{\"name\":\"main\",\"path\":\"main\","
			+ "\"prefix\":\"\",\"parameters\":[{\"name\":\"action\",\"type\":[" + values
			+ "],\"submodules\":{" + submodules + "},\"required\":true}]}]}}";

		Generator.JsonSource src = url -> {
			if (!url.contains("action=paraminfo"))
				return base.getJson(url);
			var paths = FixtureSource.queryParam(url, "modules").split("\\|");
			batches.add(paths.length);
			if (paths.length == 1 && "main".equals(paths[0]))
				return mainJson;
			var modules = new StringBuilder();
			for (var path : paths) {
				if (!modules.isEmpty())
					modules.append(',');
				modules.append("{\"name\":\"").append(path).append("\",\"path\":\"")
					.append(path).append("\",\"prefix\":\"\",\"parameters\":[]}");
			}
			return "{\"paraminfo\":{\"modules\":[" + modules + "]}}";
		};

		var modules = new Generator(src).fetchModules(cfg());
		assertEquals(61, modules.size());
		assertTrue(batches.stream().allMatch(n -> n <= Generator.PARAMINFO_BATCH_SIZE),
			"batch exceeded the 50-module cap: " + batches);
		assertEquals(50, batches.stream().mapToInt(Integer::intValue).max().orElse(0));
	}
}
