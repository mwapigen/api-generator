package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.io.StringWriter;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fizzed.rocker.runtime.StringBuilderOutput;

import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.model.APIInfo;
import online.hegner.mwapigen.apigen.project.ProjectWriter;
import online.hegner.mwapigen.apigen.templates.GenInterwiki;
import online.hegner.mwapigen.apigen.templates.GenModule;
import online.hegner.mwapigen.apigen.templates.GenNS;
import online.hegner.mwapigen.apigen.templates.GenParam;
import online.hegner.mwapigen.apigen.templates.GenSite;
import online.hegner.mwapigen.apigen.templates.GenUserGroup;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.InjectableValues;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Compiles the response/runtime templates exactly as they are written (without
 * {@code -parameters}) and deserializes fixtures captured from the MediaWiki
 * API. This is the safety net for Jackson shapes: the normal acceptance check
 * only proves that generated code compiles.
 */
class ResponseTemplateTest {

	private static final String PACKAGE = "testclient";
	private static final Path FIXTURES = Path.of("src/test/resources/responses");

	private static ClassLoader loader;
	private static Object sitePF;
	private static Object siteSF;
	private static Object resolver;
	private static Object resolverSF;
	private static ObjectMapper JSON;

	@BeforeAll
	static void compileTemplates(@TempDir Path tmp) throws Exception {
		var srcRoot = tmp.resolve("src");
		var pkgRoot = srcRoot.resolve(PACKAGE.replace('.', '/'));
		Files.createDirectories(pkgRoot);

		var cfg = config();
		var info = info(cfg);
		write(pkgRoot.resolve("Site.java"),
			GenSite.template(cfg, info, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + "NS.java"),
			GenNS.template(info, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + "Interwiki.java"),
			GenInterwiki.template(info, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + "UserGroup.java"),
			GenUserGroup.template(info, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/pageref/TestPageIdResolver.java"), """
			package testclient.common.pageref;

			import testclient.Site;

			public class TestPageIdResolver implements PageIdResolver {
				public Site site;
				public int calls;
				public int id = 4242;
				public int titleCalls;
				public PageTitle title;
				public PageCache pageCache = new PageCache();

				@Override
				public Site getSite() {
					return site;
				}

				@Override
				public synchronized PageId resolvePageId(PageTitle title) {
					var cached = pageCache.getPageId(title);
					if(cached != null)
						return cached;
					calls++;
					var pageId = PageRef.of(site, id);
					cache(title, pageId);
					return pageId;
				}

				@Override
				public synchronized PageTitle resolveTitle(PageId pageid) {
					var cached = pageCache.getTitle(pageid);
					if(cached != null)
						return cached;
					titleCalls++;
					if(title != null)
						cache(title, pageid);
					return title;
				}

				@Override
				public void cache(PageTitle title, PageId id) {
					pageCache.put(title, id);
				}
			}
			""");

		// Runtime classes that do not depend on generated modules. ActionExecutor,
		// ActionClient, MediaWikiClient, Module and TokenModule need the generated
		// module graph and are covered by the acceptance compile instead.
		for (var template : ProjectWriter.runtimeTemplates()) {
			if (template.endsWith("ActionExecutor.java.tpl")
				|| template.endsWith("ActionClient.java.tpl")
				|| template.endsWith("MediaWikiClient.java.tpl")
				|| template.endsWith("Module.java.tpl")
				|| template.endsWith("Submodule.java.tpl")
				|| template.endsWith("TokenModule.java.tpl"))
				continue;
			var rel = template.substring("runtime/".length()).replace(".tpl", "");
			var slash = rel.lastIndexOf('/');
			var fileName = rel.substring(0, slash + 1) + rel.substring(slash + 1);
			write(pkgRoot.resolve(fileName),
				ProjectWriter.substitute(readResource("/" + template), PACKAGE));
		}

		var classes = tmp.resolve("classes");
		Files.createDirectories(classes);
		var compiler = ToolProvider.getSystemJavaCompiler();
		assertNotNull(compiler, "a JDK (not a JRE) is required");
		var diagnostics = new DiagnosticCollector<JavaFileObject>();
		try (StandardJavaFileManager fm = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
			List<Path> sources;
			try (var walk = Files.walk(srcRoot)) {
				sources = walk.filter(p -> p.toString().endsWith(".java")).toList();
			}
			var units = fm.getJavaFileObjectsFromPaths(sources);
			var options = List.of(
				"-classpath", System.getProperty("java.class.path"),
				"-d", classes.toString(),
				"-proc:full",
				"-Xlint:-options");
			var out = new StringWriter();
			boolean ok = compiler.getTask(out, fm, diagnostics, options, null, units).call();
			var messages = new StringBuilder();
			diagnostics.getDiagnostics().forEach(d -> messages.append(d).append('\n'));
			assertTrue(ok, "template compilation failed:\n" + messages + out);
		}
		loader = new URLClassLoader(new URL[] {classes.toUri().toURL()},
			ResponseTemplateTest.class.getClassLoader());

		var siteClass = loader.loadClass(PACKAGE + "." + "Site");
		sitePF = siteClass.getField("PF").get(null);
		siteSF = siteClass.getField("SF").get(null);
		var resolverType = loader.loadClass(PACKAGE + ".common.pageref.TestPageIdResolver");
		resolver = resolverType.getConstructor().newInstance();
		setField(resolver, "site", sitePF);
		resolverSF = resolverType.getConstructor().newInstance();
		setField(resolverSF, "site", siteSF);
		JSON = JsonMapper.builder()
			.injectableValues(new InjectableValues.Std()
				.addValue(siteClass, sitePF))
			.build();
	}

	@Test
	void queryPageInfoAndGenericViews() throws Exception {
		var response = read("query-info.json", "QueryResponse");
		var pages = list(response, "getPages");
		assertEquals(1, pages.size());
		var page = pages.getFirst();
		assertEquals(736, ((Number) call(call(page, "getPage"), "getId")).intValue());
		assertEquals("Albert Einstein", call(call(call(page, "getPage"), "getTitle"), "getName"));
		assertEquals("wikitext", call(page, "getContentmodel"));
		assertEquals(243405, ((Number) call(page, "getLength")).intValue());
		var protection = list(page, "getProtection");
		assertEquals(2, protection.size());
		assertEquals("infinity", call(protection.getFirst(), "getExpiry"));

		// unknown fields are retained and can be read as JsonNode or a type
		assertNotNull(call(page, new Class<?>[] {String.class}, "get", "customdata"));
		@SuppressWarnings("unchecked")
		var custom = (Map<String, String>) call(page,
			new Class<?>[] {String.class, TypeReference.class},
			"get", "customdata", new TypeReference<Map<String, String>>() {});
		assertEquals(Map.of("a", "b"), custom);

		// view() converts the whole object, including unknown fields
		@SuppressWarnings("unchecked")
		var view = (Map<String, Object>) call(page, new Class<?>[] {Class.class}, "view", Map.class);
		assertEquals("wikitext", view.get("contentmodel"));
		assertEquals(Map.of("a", "b"), view.get("customdata"));
	}

	@Test
	void queryPagePropsAndCategories() throws Exception {
		var page = list(read("query-pageprops.json", "QueryResponse"), "getPages").getFirst();
		@SuppressWarnings("unchecked")
		var props = (Map<String, String>) call(page, "getPageprops");
		assertEquals("Q937", props.get("wikibase_item"));

		var categoryPage = list(read("query-categories.json", "QueryResponse"), "getPages").getFirst();
		var categories = list(categoryPage, "getCategories");
		assertEquals(2, categories.size());
		assertEquals("Einstein, Albert", call(categories.getFirst(), "getSortkeyprefix"));
		assertEquals(Boolean.FALSE, call(categories.getFirst(), "getHidden"));
		assertEquals(Boolean.TRUE, call(categories.get(1), "getHidden"));
		assertNotNull(call(categories.getFirst(), "getTimestamp"));
	}

	@Test
	void queryNormalizationRedirectsAndBadRevIds() throws Exception {
		var response = read("query-normalized-redirects.json", "QueryResponse");
		assertEquals("Main page",
			call(call(list(response, "getNormalized").getFirst(), "getTo"), "getName"));
		assertEquals("United States",
			call(call(list(response, "getRedirects").getFirst(), "getTo"), "getName"));
		assertEquals("en", call(list(response, "getInterwiki").getFirst(), "getIw"));
		assertEquals("en:Main Page",
			call(call(list(response, "getInterwiki").getFirst(), "getTitle"), "toFullTitle"));
		assertEquals(Boolean.TRUE, call(list(response, "getBadrevids").getFirst(), "getMissing"));
		var pageids = list(response, "getPageids");
		assertEquals(2, pageids.size());
		assertEquals(3434750, ((Number) call(pageids.get(0), "getId")).intValue());
		assertEquals(15580374, ((Number) call(pageids.get(1), "getId")).intValue());
	}

	@Test
	void recentChangesAndLogEvents() throws Exception {
		var response = read("query-recentchanges.json", "QueryResponse");
		var changes = list(response, "getRecentchanges");
		assertEquals(1293207381L, ((Number) call(changes.getFirst(), "getOldRevid")).longValue());
		assertEquals(Boolean.FALSE, call(changes.getFirst(), "getIsNew"));
		var logparams = call(changes.get(1), "getLogparams");
		assertEquals(57281649L, ((Number) call(logparams, "getUserid")).longValue());

		var events = list(read("query-logevents.json", "QueryResponse"), "getLogevents");
		var params = call(events.getFirst(), "getParams");
		assertEquals(57281649L, ((Number) call(params, "getUserid")).longValue());
		var moveClass = loader.loadClass(PACKAGE + ".action.responses.LogEvent");
		var moveEvent = JSON.readValue("""
			{"type":"move","action":"move","params":{
				"target_ns":0,"target_title":"New_Page","suppressredirect":true,
				"oldgroups":["user"],"newgroups":["user","autoconfirmed"]}}
			""", moveClass);
		var moveParams = call(moveEvent, "getParams");
		assertEquals(0, ((Number) call(moveParams, "getTargetNs")).intValue());
		assertEquals("New Page", call(call(moveParams, "getTargetTitle"), "getName"));
		assertEquals(Boolean.TRUE, call(moveParams, "getSuppressredirect"));
		assertEquals(List.of("user"), call(moveParams, "getOldgroups"));
		assertEquals(List.of("user", "autoconfirmed"), call(moveParams, "getNewgroups"));
		// pageid 0 means "no page"; it must not be mistaken for an id
		var pageIdClass = loader.loadClass(PACKAGE + ".common.pageref.PageId");
		assertFalse(pageIdClass.isInstance(call(events.getFirst(), "getPage")));
		assertTrue(pageIdClass.isInstance(call(events.get(1), "getPage")));
	}

	@Test
	void typicalLogEventsAreDeserialized() throws Exception {
		var response = read("query-logevents-typical.json", "QueryResponse");
		var events = list(response, "getLogevents");
		assertEquals(2, events.size());
		var pageIdClass = loader.loadClass(PACKAGE + ".common.pageref.PageId");

		var first = events.getFirst();
		assertEquals(100L, ((Number) call(first, "getLogid")).longValue());
		assertNull(call(first, "getLogpage"));
		assertEquals(4, ((Number) call(first, "getNs")).intValue());
		assertEquals("test", call(first, "getType"));
		assertEquals("test", call(first, "getAction"));
		var firstPage = call(first, "getPage");
		assertFalse(pageIdClass.isInstance(firstPage));
		assertEquals("Project:ATIOT", call(firstPage, "toFullTitle"));
		var firstParams = call(first, "getParams");
		assertEquals(-1, ((JsonNode) call(firstParams,
			new Class<?>[] {String.class}, "get", "other_ns")).intValue());
		assertEquals("Special:Badtitle/ATIOT|invalid", ((JsonNode) call(firstParams,
			new Class<?>[] {String.class}, "get", "other_title")).stringValue());
		assertEquals(0, ((JsonNode) call(firstParams,
			new Class<?>[] {String.class}, "get", "elsewhere_ns")).intValue());
		assertEquals("acme:ATIOT", ((JsonNode) call(firstParams,
			new Class<?>[] {String.class}, "get", "elsewhere_title")).stringValue());

		var second = events.get(1);
		assertEquals(101L, ((Number) call(second, "getLogid")).longValue());
		assertNull(call(second, "getLogpage"));
		assertEquals(0, ((Number) call(second, "getNs")).intValue());
		assertEquals("move", call(second, "getType"));
		assertEquals("move", call(second, "getAction"));
		var secondPage = call(second, "getPage");
		assertFalse(pageIdClass.isInstance(secondPage));
		assertEquals("ATIOT Moved", call(secondPage, "toFullTitle"));
		var secondParams = call(second, "getParams");
		assertEquals(1, ((Number) call(secondParams, "getTargetNs")).intValue());
		var targetTitle = call(secondParams, "getTargetTitle");
		assertEquals("Talk:ATIOT Target", call(targetTitle, "toFullTitle"));
		assertEquals(1, ((Number) call(call(targetTitle, "getNs"), "getId")).intValue());
		assertEquals(Boolean.TRUE, call(secondParams, "getSuppressredirect"));
	}

	@Test
	void queryPageResults() throws Exception {
		var queryPage = call(read("query-querypage.json", "QueryResponse"), "getQuerypage");
		assertEquals("Ancientpages", call(queryPage, "getName"));
		assertEquals(Boolean.TRUE, call(queryPage, "getCached"));
		var results = list(queryPage, "getResults");
		assertEquals("1426564071", call(results.getFirst(), "getValue"));
		assertNotNull(call(results.getFirst(), "getTimestamp"));
		var database = call(results.get(1), "getDatabaseResult");
		assertEquals("redirect", call(database, "getQcType"));
		assertEquals(1, ((JsonNode) call(database,
			new Class<?>[] {String.class}, "get", "custom_column")).intValue());
	}

	@Test
	void revisionsAndImageInfo() throws Exception {
		var revisions = list(list(read("query-revisions.json", "QueryResponse"), "getPages").getFirst(), "getRevisions");
		assertEquals(1383522990L, ((Number) call(revisions.getFirst(), "getRevid")).longValue());
		@SuppressWarnings("unchecked")
		var slots = (Map<String, Object>) call(revisions.getFirst(), "getSlots");
		assertEquals("Hello", call(slots.get("main"), "getContent"));

		var imageinfo = list(list(read("query-imageinfo.json", "QueryResponse"), "getPages").getFirst(), "getImageinfo");
		assertEquals(300, ((Number) call(imageinfo.getFirst(), "getWidth")).intValue());
		assertEquals("image/jpeg", call(imageinfo.getFirst(), "getMime"));
		var metadata = list(imageinfo.getFirst(), "getMetadata");
		assertEquals("ImageDescription", call(metadata.getFirst(), "getName"));
		var extended = call(imageinfo.getFirst(), "getExtmetadata");
		var license = call(extended, "getLicenseShortName");
		assertEquals("CC0", call(call(license, "getValue"), "stringValue"));
		assertEquals("commons", call(license, "getSource"));
		@SuppressWarnings("unchecked")
		var thumburls = (Map<Integer, Object>) call(imageinfo.getFirst(), "getThumburls");
		var thumb = thumburls.get(320);
		assertNotNull(thumb);
		assertEquals("https://upload.wikimedia.org/wikipedia/en/thumb/a/a9/Example.jpg/320px-Example.jpg",
			call(thumb, "getUrl"));
		assertEquals(320, ((Number) call(thumb, "getWidth")).intValue());
	}

	@Test
	void parseResponseFields() throws Exception {
		var response = read("parse.json", "ParseResponse");
		assertEquals(1391248899L, ((Number) call(response, "getRevid")).longValue());
		assertEquals("Albert Einstein", call(call(response, "getPage"), "getTitle") == null ? null
			: call(call(call(response, "getPage"), "getTitle"), "getName"));
		@SuppressWarnings("unchecked")
		var properties = (Map<String, String>) call(response, "getProperties");
		assertEquals("Q937", properties.get("wikibase_item"));
		var categories = list(response, "getCategories");
		assertEquals("Good articles", call(call(categories.get(1), "getCategory"), "getName"));
		assertEquals(Boolean.TRUE, call(categories.get(1), "getHidden"));
		assertEquals(Boolean.FALSE, call(list(response, "getLinks").get(1), "getExists"));
		assertEquals("Life", call(list(response, "getSections").getFirst(), "getLine"));
		assertEquals("Albert Einstein", call(response, "getDisplaytitle"));
		assertEquals("de", call(list(response, "getLanglinks").getFirst(), "getLang"));
		assertEquals("Albert Einstein",
			call(call(list(response, "getLanglinks").getFirst(), "getTitle"), "getName"));
		assertEquals("wikt:Einstein",
			call(call(list(response, "getIwlinks").getFirst(), "getTitle"), "toFullTitle"));
		var jsconfigvars = call(response, "getJsconfigvars");
		assertEquals("Albert_Einstein", call(jsconfigvars, "getWgPageName"));
		assertEquals("Albert Einstein", call(jsconfigvars, "getWgTitle"));
		assertEquals(736L, ((Number) call(jsconfigvars, "getWgArticleId")).longValue());
		assertEquals(Boolean.TRUE, call(jsconfigvars, "getWgIsArticle"));
		assertEquals(List.of("1879 births"), call(jsconfigvars, "getWgCategories"));
	}

	@Test
	void editResponses() throws Exception {
		var edited = read("edit-success.json", "EditResponse");
		assertEquals("Success", call(call(edited, "getResult"), "name"));
		assertEquals(2L, ((Number) call(edited, "getNewrevid")).longValue());
		assertEquals(Boolean.FALSE, call(edited, "getIsNew"));
		call(edited, "validate");

		var unchanged = read("edit-nochange.json", "EditResponse");
		assertNull(call(unchanged, "getOldrevid"));
		assertNull(call(unchanged, "getNewrevid"));
		assertEquals(Boolean.TRUE, call(unchanged, "getNochange"));
		call(unchanged, "validate");
	}

	@Test
	void deleteUploadAndUserrightsResponses() throws Exception {
		var deleted = read("delete.json", "DeleteResponse");
		assertEquals("Test page", call(call(deleted, "getPage"), "getName"));
		assertEquals(12345L, ((Number) call(deleted, "getLogid")).longValue());

		var uploaded = read("upload-success.json", "UploadResponse");
		assertEquals("Success", call(call(uploaded, "getResult"), "name"));
		assertEquals("abc123", call(uploaded, "getFilekey"));
		assertEquals("Example.jpg", call(call(uploaded, "getFilename"), "getName"));
		assertEquals(300, ((Number) call(call(uploaded, "getImageinfo"), "getWidth")).intValue());
		assertEquals("File:Example.jpg",
			call(call(call(uploaded, "getImageinfo"), "getCanonicaltitle"), "toFullTitle"));

		var warning = read("upload-warning.json", "UploadResponse");
		assertEquals("Warning", call(call(warning, "getResult"), "name"));
		var warnings = call(warning, "getWarnings");
		assertEquals("Example.jpg", call(call(warnings, "getExists"), "getName"));
		var duplicates = list(warnings, "getDuplicate");
		assertEquals(2, duplicates.size());
		assertEquals("A.jpg", call(duplicates.get(0), "getName"));
		assertEquals("B.jpg", call(duplicates.get(1), "getName"));

		var rights = read("userrights.json", "UserrightsResponse");
		assertEquals(List.of("sysop"), call(rights, "getAdded"));
		assertEquals(List.of("bot"), call(rights, "getRemoved"));
	}

	@Test
	void smwbrowseSubjectResponseResolvesSubobjectsAndParsesTypes() throws Exception {
		var response = read("smwbrowse-subject.json", "SmwbrowseResponse");
		var subject = call(response, "getSubject");
		assertEquals("Absalom", call(subject, "getName"));
		assertEquals(0, ((Number) call(call(subject, "getNs"), "getId")).intValue());
		assertEquals("SMW\\Serializers\\SemanticDataSerializer", call(response, "getSerializer"));
		assertEquals(2, ((Number) call(response, "getVersion")).intValue());

		var data = list(response, "getData");
		var properties = new LinkedHashMap<String, Object>();
		for (var property : data)
			properties.put((String) call(property, "getProperty"), property);

		var traits = list(properties.get("Has_2e_trait"), "getDataItems");
		assertEquals(2, traits.size());
		assertEquals("TEXT", call(call(traits.getFirst(), "getType"), "name"));
		assertEquals("N", call(traits.getFirst(), "getItem"));

		var population = list(properties.get("Has_population"), "getDataItems");
		assertInstanceOf(Long.class, call(population.get(0), "getItem"));
		assertEquals(12345678901L, ((Number) call(population.get(0), "getItem")).longValue());
		assertInstanceOf(Integer.class, call(population.get(1), "getItem"));
		assertEquals(42, ((Number) call(population.get(1), "getItem")).intValue());
		assertEquals(new java.math.BigDecimal("1.5"), call(population.get(2), "getItem"));

		var capital = list(properties.get("Is_capital"), "getDataItems").getFirst();
		assertEquals("BOOLEAN", call(call(capital, "getType"), "name"));
		assertEquals(Boolean.TRUE, call(capital, "getItem"));

		var coordinates = list(properties.get("Has_coordinates"), "getDataItems").getFirst();
		assertEquals("GEOGRAPHIC_COORDINATES", call(call(coordinates, "getType"), "name"));
		var coord = call(coordinates, "getItem");
		assertEquals(30.888626, ((Number) call(coord, "getLatitude")).doubleValue(), 1e-9);
		assertEquals(-0.2343082, ((Number) call(coord, "getLongitude")).doubleValue(), 1e-9);
		assertNull(call(coord, "getAltitude"));

		var founded = list(properties.get("Has_founded"), "getDataItems").getFirst();
		assertEquals("DATE", call(call(founded, "getType"), "name"));
		var date = call(founded, "getItem");
		assertInstanceOf(java.time.temporal.Temporal.class, date);
		assertEquals("2026-03-29T18:15:22", date.toString());

		assertEquals("https://example.org/a",
			call(list(properties.get("Has_website"), "getDataItems").getFirst(), "getItem"));

		var related = list(properties.get("Has_related_page"), "getDataItems").getFirst();
		assertEquals("PAGE", call(call(related, "getType"), "name"));
		assertEquals("Absalom, City of Lost Omens", call(call(related, "getItem"), "getName"));
		var relatedNs = call(call(related, "getItem"), "getNs");
		assertEquals(128, ((Number) call(relatedNs, "getId")).intValue());

		assertEquals("INVERSE",
			call(call(properties.get("_INST"), "getDirection"), "name"));
		assertEquals("Nations", call(call(list(properties.get("_INST"), "getDataItems")
			.getFirst(), "getItem"), "getName"));

		// sobj entries replace data items that reference their subject id
		var ask = list(properties.get("_ASK"), "getDataItems").getFirst();
		var askSubject = call(ask, "getItem");
		assertEquals("SMWSubject", askSubject.getClass().getSimpleName());
		assertEquals("Absalom", call(call(askSubject, "getSubject"), "getName"));
		var askData = list(askSubject, "getData");
		assertEquals("_ASKDE", call(askData.getFirst(), "getProperty"));
		assertEquals(0, ((Number) call(list(askData.getFirst(), "getDataItems")
			.getFirst(), "getItem")).intValue());

		var sobj = list(properties.get("_SOBJ"), "getDataItems").getFirst();
		var subobject = call(sobj, "getItem");
		assertEquals("SMWSubject", subobject.getClass().getSimpleName());
		var subData = list(subobject, "getData");
		var nestedProperty = subData.stream()
			.filter(p -> "_SOBJ".equals(callUnchecked(p, "getProperty")) || "Has_nested".equals(callUnchecked(p, "getProperty")))
			.findFirst().orElseThrow();
		assertEquals("Has_nested", call(nestedProperty, "getProperty"));
		var nested = call(list(nestedProperty, "getDataItems").getFirst(), "getItem");
		assertEquals("SMWSubject", nested.getClass().getSimpleName());
		var nestedData = list(nested, "getData");
		assertEquals("Nested_prop", call(nestedData.getFirst(), "getProperty"));
		assertEquals("nested", call(list(nestedData.getFirst(), "getDataItems").getFirst(), "getItem"));

		// non-subject browse modes keep the query value as-is
		var responseClass = loader.loadClass(PACKAGE + ".action.responses.SmwbrowseResponse");
		var listResponse = JSON.treeToValue(JSON.readTree("[\"A\",\"B\"]"), responseClass);
		assertEquals(2, ((JsonNode) call(listResponse, "getValue")).size());
	}

	private static Object callUnchecked(Object target, String method) {
		try {
			return call(target, method);
		} catch(Exception e) {
			throw new RuntimeException(e);
		}
	}

	@Test
	void smwPropertyTypeLookupAndNumberConversions() throws Exception {
		var typeClass = loader.loadClass(PACKAGE + ".action.responses.SMWPropertyType");
		var ofInt = typeClass.getMethod("of", int.class);
		var ofString = typeClass.getMethod("of", String.class);
		assertEquals("NUMBER", ((Enum<?>) ofInt.invoke(null, 1)).name());
		assertEquals("GEOGRAPHIC_COORDINATES", ((Enum<?>) ofInt.invoke(null, 7)).name());
		assertEquals("PAGE", ((Enum<?>) ofInt.invoke(null, 9)).name());
		assertEquals("PAGE", ((Enum<?>) ofString.invoke(null,
			"http://semantic-mediawiki.org/swivt/1.0#_wpg")).name());
		assertEquals("TEXT", ((Enum<?>) ofString.invoke(null, "_txt")).name());
		assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> ofInt.invoke(null, 999));
	}

	@Test
	void anyJsonAllocatesUnknownFieldsLazilyAndExposesUnmodifiableMap() throws Exception {
		var editClass = loader.loadClass(PACKAGE + ".action.responses.EditResponse");
		var clean = JSON.treeToValue(JSON.readTree(Files.readString(FIXTURES.resolve("edit-success.json"))), editClass);
		assertTrue(((Map<?, ?>) call(clean, "getJsonFields")).isEmpty());
		var anyJsonClass = loader.loadClass(PACKAGE + ".common.AnyJson");
		var jsonFields = anyJsonClass.getDeclaredField("jsonFields");
		jsonFields.setAccessible(true);
		assertNull(jsonFields.get(clean), "no map should be allocated without unknown fields");
		Map<String, Object> cleanFields = map(clean, "getJsonFields");
		assertThrows(UnsupportedOperationException.class, () -> cleanFields.put("x", null));

		var node = JSON.readTree(Files.readString(FIXTURES.resolve("edit-success.json")));
		((tools.jackson.databind.node.ObjectNode) node).putObject("extra").put("value", 1);
		var withUnknown = JSON.treeToValue(node, editClass);
		assertNotNull(jsonFields.get(withUnknown));
		Map<String, JsonNode> fields = map(withUnknown, "getJsonFields");
		assertEquals(1, fields.get("extra").get("value").intValue());
		assertThrows(UnsupportedOperationException.class, () -> fields.put("other", null));
		@SuppressWarnings("unchecked")
		var extra = (Map<String, Integer>) call(withUnknown,
			new Class<?>[] {String.class, TypeReference.class}, "get", "extra",
			new TypeReference<Map<String, Integer>>() {});
		assertEquals(1, extra.get("value").intValue());

		// removing the last unknown field returns to the lazy null state
		var setter = anyJsonClass.getDeclaredMethod("setJsonField", String.class, JsonNode.class);
		setter.setAccessible(true);
		setter.invoke(withUnknown, "extra", null);
		assertNull(jsonFields.get(withUnknown));
		assertTrue(((Map<?, ?>) call(withUnknown, "getJsonFields")).isEmpty());
	}

	@Test
	void wrappedEnvelope() throws Exception {
		var wrapped = read("wrapped.json", "WrappedResponse");
		assertEquals(Boolean.TRUE, call(wrapped, "getBatchcomplete"));
		@SuppressWarnings("unchecked")
		var continued = (Map<String, String>) call(wrapped, "getContinueMap");
		assertEquals("||", continued.get("continue"));
		@SuppressWarnings("unchecked")
		var limits = (Map<String, Integer>) call(wrapped, "getLimits");
		assertEquals(500, limits.get("revisions"));

		var error = list(wrapped, "getErrors").getFirst();
		assertEquals("badtoken", call(error, "getCode"));
		@SuppressWarnings("unchecked")
		var data = (Map<String, JsonNode>) call(error, "getData");
		assertEquals("x", data.get("token").stringValue());
		assertNotNull(call(wrapped, new Class<?>[] {String.class}, "get", "query"));
	}

	@Test
	void jsonMergeCombinesBatchesWithoutDuplicatingPages() throws Exception {
		var merge = loader.loadClass(PACKAGE + ".action.common." + "JsonMerge");
		var first = JSON.readTree(Files.readString(FIXTURES.resolve("merge-batch1.json")));
		var second = JSON.readTree(Files.readString(FIXTURES.resolve("merge-batch2.json")));
		var merged = (JsonNode) merge.getMethod("merge", JsonNode.class, JsonNode.class)
			.invoke(null, first, second);
		assertEquals(2, merged.path("pages").size());
		assertEquals(2, merged.path("pages").get(0).path("revisions").size());
		assertEquals(2, merged.path("normalized").size());
		assertEquals("B", merged.path("pages").get(1).path("title").stringValue());
	}

	@Test
	void generatedModuleCarriesTypedResponseAndDocumentationLinks() throws Exception {
		var cfg = new Config("testwiki", "testwiki-api", "online.hegner.mwapigen",
			PACKAGE, "testwiki-api",
			List.of(new Config.WikiEntry("PF", "https://pathfinderwiki.com"),
				new Config.WikiEntry("SF", "https://starfinderwiki.com")));
		var modules = new Generator(new GeneratorTest.FixtureSource()).fetchModules(cfg);

		var query = modules.get("query");
		assertEquals("QueryResponse", query.getResponseClass());
		var querySource = ProjectWriter.formatJava(
			GenModule.template(cfg, query, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		assertTrue(querySource.contains("Module<QueryResponse>"),
			querySource);
		assertTrue(querySource.contains("MainActionModule<QueryResponse>"),
			querySource);
		assertTrue(querySource.contains("public Class<QueryResponse> responseType()"),
			querySource);
		assertFalse(querySource.contains("ResponseAction"), querySource);
		assertTrue(querySource.contains("API documentation"), "help URL in generator docs");
		assertTrue(querySource.contains("includes/Api/ApiQuery.php"), "PHP source link");
		assertTrue(querySource.contains("MWRef"), "requests accept MWRef");
		assertFalse(querySource.contains("import " + PACKAGE + ".common.pageref.PageRef;"),
			"requests must not be limited to PageRef");

		var action = modules.get("main").getParameters().stream()
			.filter(p -> p.getRawName().equals("action"))
			.findFirst().orElseThrow();
		var actionSource = ProjectWriter.formatJava(
			GenParam.template(cfg, action, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		assertTrue(actionSource.contains("package " + PACKAGE + ".action.parameters;"),
			actionSource);
		assertTrue(actionSource.contains(
			"public static sealed interface MainActionModule<RESPONSE extends ApiResponse>"),
			actionSource);
		assertTrue(actionSource.contains("extends Module<RESPONSE>"), actionSource);
		assertTrue(actionSource.contains("permits "), actionSource);
		assertFalse(actionSource.contains("ResponseAction"), actionSource);
	}

	@Test
	void httpClientIsPerInstanceInjectableAndCloseable() throws Exception {
		var transport = readResource("/runtime/common/HttpTransport.java.tpl");
		assertTrue(transport.contains("implements Closeable"));
		assertTrue(transport.contains("private final CloseableHttpClient client;"));
		assertFalse(transport.contains("static CloseableHttpClient client"),
			"the HTTP client must not be static");
		assertTrue(transport.contains("CloseableHttpClient client, boolean closeClient"));
		assertTrue(transport.contains("if(closeClient)"), "close only owned clients");
		assertTrue(transport.contains("defaultClient()"));
		var executor = readResource("/runtime/action/ActionExecutor.java.tpl");

		var client = readResource("/runtime/MediaWikiClient.java.tpl");
		assertTrue(client.contains("implements Closeable"));
		assertTrue(client.contains("CloseableHttpClient client, boolean closeClient)"));
		assertTrue(client.contains("public void close()"));

		var pageRef = readResource("/runtime/common/pageref/PageRef.java.tpl");
		assertTrue(pageRef.contains("public sealed interface PageRef"));
		assertTrue(pageRef.contains("extends MWRef"));
		assertTrue(pageRef.contains("permits PageId, PageTitle"));
		assertTrue(pageRef.contains("Site getSite()"));
		var mwTitle = readResource("/runtime/common/pageref/MWTitle.java.tpl");
		assertTrue(mwTitle.contains("public final class MWTitle implements MWTitleLike"));
		assertTrue(mwTitle.contains("public MWTitle withNS(NS ns)"));
		var mwTitleLike = readResource("/runtime/common/pageref/MWTitleLike.java.tpl");
		assertTrue(mwTitleLike.contains(
			"public sealed interface MWTitleLike extends MWRef, Comparable<MWTitleLike>"));
		assertTrue(mwTitleLike.contains("permits MWTitle, PageTitle"));
		var pageTitle = readResource("/runtime/common/pageref/PageTitle.java.tpl");
		assertTrue(pageTitle.contains("public sealed interface PageTitle extends PageRef, MWTitleLike"));
		var shared = readResource("/runtime/common/pageref/MWRef.java.tpl");
		assertTrue(shared.contains("MWTitle toMWTitle(PageIdResolver client)"));
		assertTrue(executor.contains("public synchronized @Nullable PageId resolvePageId("));
		assertTrue(executor.contains("public synchronized @Nullable PageTitle resolveTitle("));

		var resolver = readResource("/runtime/common/pageref/PageIdResolver.java.tpl");
		for (var signature : List.of(
			"public @Nullable PageId resolvePageId(@Nullable PageTitle title)",
			"public @Nullable PageTitle resolveTitle(@Nullable PageId pageid)",
			"public void cache(PageTitle title, PageId id)"))
			assertTrue(resolver.contains(signature), "missing " + signature);
	}

	@Test
	void pageRefStatesSerializationAndIdentity() throws Exception {
		var pageRefClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageRef");
		var pageIdClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageId");
		var pageTitleClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageTitle");
		var pageRefFullClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageRefFull");
		var mwTitleClass = loader.loadClass(PACKAGE + ".common.pageref." + "MWTitle");
		var mwTitleLikeClass = loader.loadClass(PACKAGE + ".common.pageref." + "MWTitleLike");
		assertTrue(mwTitleLikeClass.isAssignableFrom(mwTitleClass), "MWTitle is title-like");
		assertTrue(mwTitleLikeClass.isAssignableFrom(pageTitleClass), "PageTitle is title-like");
		assertFalse(mwTitleClass.isAssignableFrom(pageTitleClass), "PageTitle is not an MWTitle");
		var siteClass = loader.loadClass(PACKAGE + "." + "Site");
		var resolverClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageIdResolver");
		var ofBoth = pageRefClass.getMethod("of", siteClass, int.class, String.class);
		var ofId = pageRefClass.getMethod("of", siteClass, int.class);
		var ofTitle = pageRefClass.getMethod("of", siteClass, String.class);
		var create = pageRefClass.getMethod("create", siteClass, Integer.class, mwTitleClass);
		var createTitle = pageRefClass.getMethod("create", siteClass, Integer.class, pageTitleClass);

		setField(resolver, "id", 123);
		var both = ofBoth.invoke(null, sitePF, 123, "Foo");
		var idOnly = ofId.invoke(null, sitePF, 123);
		var titleOnly = ofTitle.invoke(null, sitePF, "Bar");
		assertTrue(pageRefFullClass.isInstance(both));
		assertTrue(pageIdClass.isInstance(idOnly));
		assertTrue(pageTitleClass.isInstance(titleOnly));
		assertEquals(sitePF, call(titleOnly, "getSite"));
		assertTrue(mwTitleClass.isInstance(call(titleOnly, "getTitle")));
		assertNull(create.invoke(null, sitePF, null, null));

		var invalid = assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> ofBoth.invoke(null, sitePF, 0, ""));
		assertInstanceOf(IllegalArgumentException.class, invalid.getCause());
		invalid = assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> ofId.invoke(null, sitePF, -1));
		assertInstanceOf(IllegalArgumentException.class, invalid.getCause());
		invalid = assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> ofTitle.invoke(null, sitePF, "   "));
		assertInstanceOf(IllegalArgumentException.class, invalid.getCause());
		assertNull(create.invoke(null, sitePF, 0, null));

		assertEquals(123, ((Number) call(both, "getId")).intValue());
		assertEquals(sitePF, call(both, "getSite"));
		assertEquals("Foo", call(both, "toFullTitle"));
		assertTrue(mwTitleClass.isInstance(call(both, "getTitle")));
		assertFalse(pageTitleClass.isInstance(idOnly));
		assertEquals(123, ((Number) call(idOnly, "getId")).intValue());
		assertEquals(sitePF, call(idOnly, "getSite"));
		assertFalse(pageIdClass.isInstance(titleOnly));
		assertEquals("Bar", call(titleOnly, "toFullTitle"));

		// the shared super interface exposes toMWTitle on both sides
		var sharedClass = loader.loadClass(PACKAGE + ".common.pageref." + "MWRef");
		assertTrue(sharedClass.isAssignableFrom(pageRefClass));
		assertTrue(sharedClass.isAssignableFrom(mwTitleClass));
		var titleMW = call(titleOnly, new Class<?>[] {resolverClass}, "toMWTitle", resolver);
		assertEquals("Bar", call(titleMW, "toFullTitle"));
		var bothMW = call(both, new Class<?>[] {resolverClass}, "toMWTitle", resolver);
		assertEquals("Foo", call(bothMW, "toFullTitle"));

		// serialization emits only the fields that are actually present
		var bothNode = JSON.readTree(JSON.writeValueAsString(both));
		assertEquals(123, bothNode.get("pageid").intValue());
		assertEquals("Foo", bothNode.get("title").stringValue());
		assertFalse(bothNode.has("id"));
		assertFalse(bothNode.has("site"));
		var idNode = JSON.readTree(JSON.writeValueAsString(idOnly));
		assertEquals(123, idNode.get("pageid").intValue());
		assertFalse(idNode.has("title"));
		var titleOnlyForSerialization = create.invoke(null, sitePF, null, call(titleOnly, "getTitle"));
		assertEquals("Bar", JSON.treeToValue(JSON.readTree(JSON.writeValueAsString(titleOnlyForSerialization)), String.class));

		// deserialization gets site/resolver injected
		var deserializedBoth = JSON.readValue("{\"pageid\":123,\"title\":\"Foo\"}", pageRefClass);
		assertEquals(123, ((Number) call(deserializedBoth, "getId")).intValue());
		assertEquals(sitePF, call(deserializedBoth, "getSite"));
		assertEquals("Foo", call(deserializedBoth, "toFullTitle"));
		var deserializedIdOnly = JSON.readValue("{\"pageid\":123}", pageRefClass);
		assertFalse(pageTitleClass.isInstance(deserializedIdOnly));
		assertEquals(sitePF, call(deserializedIdOnly, "getSite"));
		var deserializedTitleOnly = JSON.readValue("{\"title\":\"Foo\"}", pageRefClass);
		assertFalse(pageIdClass.isInstance(deserializedTitleOnly));
		assertEquals(sitePF, call(deserializedTitleOnly, "getSite"));
		assertEquals("Foo", call(deserializedTitleOnly, "toFullTitle"));
		assertNull(JSON.readValue("{}", pageRefClass));
		var deserializedFull = JSON.readValue("{\"pageid\":123,\"title\":\"Foo\"}", pageRefFullClass);
		assertEquals(123, ((Number) call(deserializedFull, "getId")).intValue());
		assertEquals("Foo", call(deserializedFull, "toFullTitle"));
		var deserializedPageId = JSON.readValue("{\"pageid\":123}", pageIdClass);
		assertEquals(123, ((Number) call(deserializedPageId, "getId")).intValue());
		assertEquals(sitePF, call(deserializedPageId, "getSite"));
		var deserializedTitle = JSON.readValue("\"Category:Foo\"", pageTitleClass);
		assertEquals(sitePF, call(deserializedTitle, "getSite"));
		assertEquals("Foo", call(deserializedTitle, "getName"));
		assertEquals(14, ((Number) call(call(deserializedTitle, "getNs"), "getId")).intValue());

		// identity is site + id; a title-only reference resolves and caches on the site
		var resolvedTitleOnly = ofTitle.invoke(null, sitePF, "Resolve Me");
		setField(resolver, "id", 123);
		setField(resolver, "calls", 0);
		var fullFromTitle = call(resolvedTitleOnly, new Class<?>[] {resolverClass}, "toFull", resolver);
		assertNotNull(fullFromTitle);
		assertEquals(123, ((Number) call(fullFromTitle, "getId")).intValue());
		assertEquals(1, ((Number) getField(resolver, "calls")).intValue());
		var cachedTitleOnly = ofTitle.invoke(null, sitePF, "Resolve Me");
		var cachedFull = call(cachedTitleOnly, new Class<?>[] {resolverClass}, "toFull", resolver);
		assertEquals(123, ((Number) call(cachedFull, "getId")).intValue());
		assertEquals(1, ((Number) getField(resolver, "calls")).intValue());

		assertEquals(both, fullFromTitle);
		assertEquals(both.hashCode(), fullFromTitle.hashCode());
		assertEquals(both, idOnly);
		var otherId = ofBoth.invoke(null, sitePF, 124, "Foo");
		assertNotEquals(both, otherId);
		var otherSite = ofBoth.invoke(null, siteSF, 123, "Foo");
		assertNotEquals(both, otherSite);
		assertFalse(Comparable.class.isAssignableFrom(pageRefClass));
		assertNotEquals(titleOnly, ofTitle.invoke(null, siteSF, "Bar"));

		// title resolution from an id, cached on the site
		var titleOf = pageRefClass.getMethod("of", siteClass, String.class);
		var resolvedTitle = titleOf.invoke(null, sitePF, "Resolved From Id");
		setField(resolver, "title", resolvedTitle);
		setField(resolver, "titleCalls", 0);
		var idOnlyForTitle = ofId.invoke(null, sitePF, 777);
		assertFalse(pageTitleClass.isInstance(idOnlyForTitle));
		var fullFromId = call(idOnlyForTitle, new Class<?>[] {resolverClass}, "toFull", resolver);
		assertNotNull(fullFromId);
		assertEquals("Resolved From Id", call(fullFromId, "toFullTitle"));
		assertEquals(1, ((Number) getField(resolver, "titleCalls")).intValue());
		var cachedIdForTitle = ofId.invoke(null, sitePF, 777);
		var cachedFullFromId = call(cachedIdForTitle, new Class<?>[] {resolverClass}, "toFull", resolver);
		assertEquals("Resolved From Id", call(cachedFullFromId, "toFullTitle"));
		assertEquals(1, ((Number) getField(resolver, "titleCalls")).intValue());
		var idMW = call(idOnlyForTitle, new Class<?>[] {resolverClass}, "toMWTitle", resolver);
		assertEquals("Resolved From Id", call(idMW, "toFullTitle"));

		// serialization only includes a title once the reference is full
		var idOnlyForSerialization = ofId.invoke(null, sitePF, 888);
		var beforeResolve = JSON.readTree(JSON.writeValueAsString(idOnlyForSerialization));
		assertFalse(beforeResolve.has("title"));
		assertEquals(888, beforeResolve.get("pageid").intValue());
		var fullForSerialization = call(idOnlyForSerialization,
			new Class<?>[] {resolverClass}, "toFull", resolver);
		var afterResolve = JSON.readTree(JSON.writeValueAsString(fullForSerialization));
		assertEquals("Resolved From Id", afterResolve.get("title").stringValue());
	}

	@Test
	void pageRefResolutionIsThreadSafe() throws Exception {
		var pageRefClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageRef");
		var siteClass = loader.loadClass(PACKAGE + "." + "Site");
		var resolverClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageIdResolver");
		var ofTitle = pageRefClass.getMethod("of", siteClass, String.class);
		var ofId = pageRefClass.getMethod("of", siteClass, int.class);

		setField(resolver, "id", 555);
		setField(resolver, "calls", 0);
		var titleOnly = ofTitle.invoke(null, sitePF, "Concurrent Title");
		var pool = Executors.newFixedThreadPool(8);
		try {
			var start = new CountDownLatch(1);
			var futures = new ArrayList<Future<Object>>();
			for (int i = 0; i < 8; i++)
				futures.add(pool.submit(() -> {
					start.await();
					return call(titleOnly, new Class<?>[] {resolverClass}, "toFull", resolver);
				}));
			start.countDown();
			for (var future : futures)
				assertEquals(555, ((Number) call(future.get(), "getId")).intValue());
		} finally {
			pool.shutdownNow();
		}
		assertEquals(1, ((Number) getField(resolver, "calls")).intValue());

		var resolvedTitle = ofTitle.invoke(null, sitePF, "Concurrent Resolved Title");
		setField(resolver, "title", resolvedTitle);
		setField(resolver, "titleCalls", 0);
		var idOnly = ofId.invoke(null, sitePF, 992);
		var titlePool = Executors.newFixedThreadPool(8);
		try {
			var start = new CountDownLatch(1);
			var futures = new ArrayList<Future<Object>>();
			for (int i = 0; i < 8; i++)
				futures.add(titlePool.submit(() -> {
					start.await();
					return call(idOnly, new Class<?>[] {resolverClass}, "toFull", resolver);
				}));
			start.countDown();
			for (var future : futures)
				assertEquals("Concurrent Resolved Title", call(future.get(), "toFullTitle"));
		} finally {
			titlePool.shutdownNow();
		}
		assertEquals(1, ((Number) getField(resolver, "titleCalls")).intValue());
	}

	@Test
	void mwTitleNormalizesNamespacesInterwikiEqualityAndOrdering() throws Exception {
		var mwTitleClass = loader.loadClass(PACKAGE + ".common.pageref." + "MWTitle");
		var nsClass = loader.loadClass(PACKAGE + ".common." + "NS");
		var of = mwTitleClass.getMethod("of", String.class);
		var ofNs = mwTitleClass.getMethod("of", nsClass, String.class);

		var title = of.invoke(null, "  CATEGORY:Foo_Bar  ");
		assertEquals("Foo Bar", call(title, "getName"));
		assertEquals(14, ((Number) call(call(title, "getNs"), "getId")).intValue());
		assertEquals("Category:Foo Bar", call(title, "toFullTitle"));
		var siteClass = loader.loadClass(PACKAGE + ".Site");
		assertEquals("https://pathfinderwiki.com/wiki/Category:Foo_Bar",
			call(title, new Class<?>[] {siteClass}, "toLink", sitePF));
		assertEquals("Foo Bar", call(of.invoke(null, "Foo Bar (disambiguation)"), "toDisplayName"));
		assertEquals("Foo Bar", call(of.invoke(null, "Foo Bar"), "toDisplayName"));

		var interwiki = of.invoke(null, "PFW:Foo_Bar#Baz_Qux");
		assertEquals("Foo Bar", call(interwiki, "getName"));
		assertEquals("Baz_Qux", call(interwiki, "getHash"));
		assertEquals("pfw:Foo Bar#Baz_Qux", call(interwiki, "toFullTitle"));

		var ns = nsClass.getField("CATEGORY").get(null);
		var explicitTitle = ofNs.invoke(null, ns, "Foo_Bar#Baz_Qux");
		assertEquals("Foo Bar", call(explicitTitle, "getName"));
		assertEquals("Baz_Qux", call(explicitTitle, "getHash"));

		var interwikiClass = loader.loadClass(PACKAGE + ".common.Interwiki");
		var ofParts = mwTitleClass.getMethod("of", interwikiClass, nsClass, String.class, String.class);
		var fromSemanticId = mwTitleClass.getMethod("fromSemanticId", String.class);
		var pfw = interwikiClass.getField("PFW").get(null);
		var parts = ofParts.invoke(null, pfw, ns, "Foo_Bar", "Baz");
		assertEquals("pfw:Category:Foo Bar#Baz", call(parts, "toFullTitle"));
		assertEquals("Foo Bar", call(parts, "getName"));
		assertEquals("Baz", call(parts, "getHash"));

		var semantic = fromSemanticId.invoke(null,
			"The_Fabric_of_Reality#128##_99377c17e2b2547af24ddf44786e1f73");
		assertEquals("The Fabric of Reality", call(semantic, "getName"));
		assertEquals(128, ((Number) call(call(semantic, "getNs"), "getId")).intValue());
		assertNull(call(semantic, "getInterwiki"));
		assertEquals("_99377c17e2b2547af24ddf44786e1f73", call(semantic, "getHash"));
		assertEquals("Facts:The Fabric of Reality#_99377c17e2b2547af24ddf44786e1f73",
			call(semantic, "toFullTitle"));
		var semanticWithInterwiki = fromSemanticId.invoke(null, "Some_Page#14#PFW#Frag");
		assertEquals("pfw:Category:Some Page#Frag", call(semanticWithInterwiki, "toFullTitle"));
		var semanticWithoutHash = fromSemanticId.invoke(null, "Some_Page#0##");
		assertEquals("Some Page", call(semanticWithoutHash, "toFullTitle"));
		assertNull(call(semanticWithoutHash, "getHash"));
		// of(String) detects semantic IDs by exactly three '#' characters
		assertEquals(semantic, of.invoke(null,
			"The_Fabric_of_Reality#128##_99377c17e2b2547af24ddf44786e1f73"));
		assertEquals(semanticWithInterwiki, of.invoke(null, "Some_Page#14#PFW#Frag"));
		assertEquals(semanticWithoutHash, of.invoke(null, "Some_Page#0##"));
		assertEquals("Foo#Bar", call(of.invoke(null, "Foo#Bar"), "toFullTitle"));
		assertEquals("Foo#Bar#Baz#Qux#Quux",
			call(of.invoke(null, "Foo#Bar#Baz#Qux#Quux"), "toFullTitle"));
		var invalidSemantic = assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> fromSemanticId.invoke(null, "Some_Page#999999##"));
		assertInstanceOf(IllegalArgumentException.class, invalidSemantic.getCause());
		invalidSemantic = assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> fromSemanticId.invoke(null, "Some_Page"));
		assertInstanceOf(IllegalArgumentException.class, invalidSemantic.getCause());

		// equal titles share a hash code; interwiki is part of identity and ordering
		assertEquals(title, of.invoke(null, "Category:Foo Bar"));
		assertEquals(title.hashCode(), of.invoke(null, "Category:Foo Bar").hashCode());
		assertNotEquals(title, interwiki);
		assertTrue(compare(title, interwiki) != 0);
		assertTrue(compare(of.invoke(null, "PFW:Bar"), of.invoke(null, "Bar")) != 0);
		assertNotEquals(of.invoke(null, "Bar"), of.invoke(null, "Bar#hash"));

		// ordering: namespace id, then title ignoring first-character case
		var foo = of.invoke(null, "Foo");
		var fooLower = of.invoke(null, "foo");
		var fooUpper = of.invoke(null, "FOO");
		var categoryFoo = ofNs.invoke(null, ns, "Foo");
		assertEquals(0, compare(foo, fooLower));
		assertTrue(compare(foo, fooUpper) > 0);
		assertTrue(compare(categoryFoo, foo) > 0);
		assertTrue(compare(foo, categoryFoo) < 0);

		var mainNs = nsClass.getField("MAIN").get(null);
		var renamed = call(title, new Class<?>[] {nsClass}, "withNS", mainNs);
		assertEquals("Foo Bar", call(renamed, "toFullTitle"));

		// PageTitle delegates to the wrapped site-independent title
		var pageRefClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageRef");
		var pageTitleOf = pageRefClass.getMethod("of",
			loader.loadClass(PACKAGE + "." + "Site"), String.class);
		var pageTitle = pageTitleOf.invoke(null, sitePF, "  CATEGORY:Foo_Bar  ");
		assertEquals(sitePF, call(pageTitle, "getSite"));
		assertEquals(title, call(pageTitle, "getTitle"));
		assertEquals("Foo Bar", call(pageTitle, "getName"));
		assertEquals(14, ((Number) call(call(pageTitle, "getNs"), "getId")).intValue());
		assertEquals("Category:Foo Bar", call(pageTitle, "toFullTitle"));
		assertEquals("https://pathfinderwiki.com/wiki/Category:Foo_Bar", call(pageTitle, "toLink"));
	}

	@Test
	void pageTitleJsonSupportsCombinedAndSeparateNamespaceFields() throws Exception {
		var titleClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageTitle");
		var mwTitleClass = loader.loadClass(PACKAGE + ".common.pageref." + "MWTitle");

		// namespace and title in one string field
		var combined = JSON.readValue("\"Category:Foo Bar\"", titleClass);
		assertEquals(sitePF, call(combined, "getSite"));
		assertEquals("Category:Foo Bar", call(combined, "toFullTitle"));
		assertEquals(14, ((Number) call(call(combined, "getNs"), "getId")).intValue());
		assertEquals("Foo Bar", call(combined, "getName"));
		assertEquals("Category:Foo Bar",
			call(JSON.readValue("\"Category:Foo Bar\"", mwTitleClass), "toFullTitle"));
		var mwSplit = JSON.readValue("{\"ns\":14,\"title\":\"Foo Bar\"}", mwTitleClass);
		assertEquals(call(combined, "getTitle"), mwSplit);
		assertEquals("\"Category:Foo Bar\"", JSON.writeValueAsString(mwSplit));

		// namespace split into a separate field (numeric id)
		var split = JSON.readValue("{\"ns\":14,\"title\":\"Foo Bar\"}", titleClass);
		assertEquals(combined, split);
		assertEquals("Category:Foo Bar", call(split, "toFullTitle"));
		assertEquals(14, ((Number) call(call(split, "getNs"), "getId")).intValue());

		// namespace split into a separate field (name)
		var splitByName = JSON.readValue("{\"ns\":\"Category\",\"title\":\"Foo Bar\"}", titleClass);
		assertEquals(combined, splitByName);

		// a prefixed title next to a namespace field must not be prefixed twice
		var splitWithPrefix = JSON.readValue(
			"{\"ns\":14,\"title\":\"Category:Foo Bar\"}", titleClass);
		assertEquals(combined, splitWithPrefix);

		// object with only a title field behaves like the combined string form
		var titleOnly = JSON.readValue("{\"title\":\"Category:Foo Bar\"}", titleClass);
		assertEquals(combined, titleOnly);

		// serialization round-trips through the combined string representation
		var serialized = JSON.writeValueAsString(split);
		assertEquals("\"Category:Foo Bar\"", serialized);
		assertEquals(combined, JSON.readValue(serialized, titleClass));
		assertEquals(split, JSON.readValue(JSON.writeValueAsString(combined), titleClass));
	}

	@Test
	void pageCacheHonoursSizeAndLifetime() throws Exception {
		var cacheClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageCache");
		var titleClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageTitle");
		var idClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageId");
		var pageRefClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageRef");
		var siteClass = loader.loadClass(PACKAGE + "." + "Site");
		var titleOf = pageRefClass.getMethod("of", siteClass, String.class);
		var idOf = pageRefClass.getMethod("of", siteClass, int.class);
		var cache = cacheClass.getConstructor().newInstance();
		var a = titleOf.invoke(null, sitePF, "A");
		var b = titleOf.invoke(null, sitePF, "B");
		var id1 = idOf.invoke(null, sitePF, 1);
		var id2 = idOf.invoke(null, sitePF, 2);

		cacheClass.getMethod("put", titleClass, idClass).invoke(cache, a, id1);
		assertEquals(id1, cacheClass.getMethod("getPageId", titleClass).invoke(cache, a));
		assertEquals(a, cacheClass.getMethod("getTitle", idClass).invoke(cache, id1));

		var bounded = cacheClass.getConstructor(java.time.Duration.class, int.class)
			.newInstance(java.time.Duration.ofHours(1), 1);
		cacheClass.getMethod("put", titleClass, idClass).invoke(bounded, a, id1);
		cacheClass.getMethod("put", titleClass, idClass).invoke(bounded, b, id2);
		assertEquals(1, ((Number) cacheClass.getMethod("size").invoke(bounded)).intValue());
		assertTrue(cacheClass.getMethod("getPageId", titleClass).invoke(bounded, a) == null
			|| cacheClass.getMethod("getPageId", titleClass).invoke(bounded, b) == null);

		var expiring = cacheClass.getConstructor(java.time.Duration.class, int.class)
			.newInstance(java.time.Duration.ofMillis(1), 10);
		cacheClass.getMethod("put", titleClass, idClass).invoke(expiring, a, id1);
		Thread.sleep(10);
		assertNull(cacheClass.getMethod("getPageId", titleClass).invoke(expiring, a));

		// overwriting one direction must remove the stale reverse mapping
		var consistent = cacheClass.getConstructor(java.time.Duration.class, int.class)
			.newInstance(java.time.Duration.ofHours(1), 2);
		var put = cacheClass.getMethod("put", titleClass, idClass);
		var getPageId = cacheClass.getMethod("getPageId", titleClass);
		var getTitle = cacheClass.getMethod("getTitle", idClass);
		put.invoke(consistent, a, id1);
		put.invoke(consistent, a, id2);
		assertEquals(id2, getPageId.invoke(consistent, a));
		assertNull(getTitle.invoke(consistent, id1));
		assertEquals(a, getTitle.invoke(consistent, id2));
		put.invoke(consistent, b, id2);
		assertNull(getPageId.invoke(consistent, a));
		assertEquals(id2, getPageId.invoke(consistent, b));
		assertEquals(b, getTitle.invoke(consistent, id2));
		assertEquals(1, ((Number) cacheClass.getMethod("size").invoke(consistent)).intValue());
	}

	@Test
	void pageCacheIsThreadSafe() throws Exception {
		var cacheClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageCache");
		var titleClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageTitle");
		var idClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageId");
		var pageRefClass = loader.loadClass(PACKAGE + ".common.pageref." + "PageRef");
		var siteClass = loader.loadClass(PACKAGE + "." + "Site");
		var titleOf = pageRefClass.getMethod("of", siteClass, String.class);
		var idOf = pageRefClass.getMethod("of", siteClass, int.class);
		var put = cacheClass.getMethod("put", titleClass, idClass);
		var getPageId = cacheClass.getMethod("getPageId", titleClass);
		var getTitle = cacheClass.getMethod("getTitle", idClass);
		var size = cacheClass.getMethod("size");
		var cache = cacheClass.getConstructor(java.time.Duration.class, int.class)
			.newInstance(java.time.Duration.ofHours(1), 2000);

		var pool = Executors.newFixedThreadPool(8);
		try {
			var start = new CountDownLatch(1);
			var futures = new ArrayList<Future<?>>();
			for (int t = 0; t < 8; t++) {
				var threadId = t;
				futures.add(pool.submit(() -> {
					start.await();
					for (int i = 0; i < 200; i++) {
						int id = threadId * 1000 + i + 1;
						var title = titleOf.invoke(null, sitePF, "T" + threadId + "_" + i);
						var pageId = idOf.invoke(null, sitePF, id);
						put.invoke(cache, title, pageId);
						assertEquals(pageId, getPageId.invoke(cache, title));
						assertEquals(title, getTitle.invoke(cache, pageId));
						size.invoke(cache);
					}
					return null;
				}));
			}
			start.countDown();
			for (var future : futures)
				future.get();
		} finally {
			pool.shutdownNow();
		}
		for (int t = 0; t < 8; t++) {
			for (int i = 0; i < 200; i++) {
				int id = t * 1000 + i + 1;
				var title = titleOf.invoke(null, sitePF, "T" + t + "_" + i);
				var pageId = idOf.invoke(null, sitePF, id);
				assertEquals(pageId, getPageId.invoke(cache, title));
				assertEquals(title, getTitle.invoke(cache, pageId));
			}
		}
		assertTrue(((Number) size.invoke(cache)).intValue() <= 2000);
	}

	@Test
	void pageCacheStoresDisplayTitlesByTitleIncludingNull() throws Exception {
		var cacheClass = loader.loadClass(PACKAGE + ".common.pageref.PageCache");
		var titleClass = loader.loadClass(PACKAGE + ".common.pageref.PageTitle");
		var titleImplClass = loader.loadClass(PACKAGE + ".common.pageref.PageTitleImpl");
		var siteClass = loader.loadClass(PACKAGE + "." + "Site");
		var cache = cacheClass.getConstructor().newInstance();
		var title = titleImplClass.getMethod("of", siteClass, String.class)
			.invoke(null, sitePF, "Main Page#fragment");

		cacheClass.getMethod("putDisplayTitle", titleClass, String.class)
			.invoke(cache, title, "Main Page");
		assertEquals(true, cacheClass.getMethod("hasDisplayTitle", titleClass).invoke(cache, title));
		assertEquals("Main Page",
			cacheClass.getMethod("getDisplayTitle", titleClass).invoke(cache, title));
		// hash fragments do not create separate cache entries
		var samePage = titleImplClass.getMethod("of", siteClass, String.class)
			.invoke(null, sitePF, "Main Page");
		assertEquals("Main Page",
			cacheClass.getMethod("getDisplayTitle", titleClass).invoke(cache, samePage));

		var missing = titleImplClass.getMethod("of", siteClass, String.class)
			.invoke(null, sitePF, "Missing Page");
		cacheClass.getMethod("putDisplayTitle", titleClass, String.class)
			.invoke(cache, missing, null);
		assertEquals(true, cacheClass.getMethod("hasDisplayTitle", titleClass).invoke(cache, missing));
		assertNull(cacheClass.getMethod("getDisplayTitle", titleClass).invoke(cache, missing));

		cacheClass.getMethod("clear").invoke(cache);
		assertEquals(false, cacheClass.getMethod("hasDisplayTitle", titleClass).invoke(cache, title));
		assertEquals(false, cacheClass.getMethod("hasDisplayTitle", titleClass).invoke(cache, missing));
	}

	@Test
	void pageIdZeroIsTreatedAsAbsent() throws Exception {
		var pageClass = loader.loadClass(PACKAGE + ".action.responses." + "Page");
		var page = JSON.readValue("{\"pageid\":0,\"ns\":2,\"title\":\"User:Foo\"}", pageClass);
		var pageIdClass = loader.loadClass(PACKAGE + ".common.pageref.PageId");
		assertFalse(pageIdClass.isInstance(call(page, "getPage")));
	}

	// ---- harness ---------------------------------------------------------

	private static Object read(String fixture, String simpleName) throws Exception {
		var type = loader.loadClass(PACKAGE + ".action.responses." + simpleName);
		var node = JSON.readTree(Files.readString(FIXTURES.resolve(fixture)));
		return JSON.treeToValue(node, type);
	}

	private static Object call(Object target, String method) throws Exception {
		var m = target.getClass().getMethod(method);
		m.setAccessible(true);
		return m.invoke(target);
	}

	private static Object call(Object target, Class<?>[] types, String method, Object... args) throws Exception {
		var m = target.getClass().getMethod(method, types);
		m.setAccessible(true);
		return m.invoke(target, args);
	}

	@SuppressWarnings("unchecked")
	private static List<Object> list(Object target, String method) throws Exception {
		return (List<Object>) call(target, method);
	}

	@SuppressWarnings("unchecked")
	private static <V> Map<String, V> map(Object target, String method) throws Exception {
		return (Map<String, V>) call(target, method);
	}

	@SuppressWarnings("unchecked")
	private static int compare(Object left, Object right) {
		return ((Comparable<Object>) left).compareTo(right);
	}

	private static Object getField(Object target, String name) throws Exception {
		var field = target.getClass().getField(name);
		field.setAccessible(true);
		return field.get(target);
	}

	private static void setField(Object target, String name, Object value) throws Exception {
		var field = target.getClass().getField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	private static void write(Path target, String content) throws Exception {
		Files.createDirectories(target.getParent());
		Files.writeString(target, content);
	}

	private static String readResource(String path) throws Exception {
		try (var in = ResponseTemplateTest.class.getResourceAsStream(path)) {
			assertNotNull(in, "missing resource " + path);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static Config config() {
		return new Config("testwiki", "testwiki-api", "online.hegner.mwapigen",
			PACKAGE, "testwiki-api",
			List.of(new Config.WikiEntry("PF", "https://pathfinderwiki.com"),
				new Config.WikiEntry("SF", "https://starfinderwiki.com")));
	}

	private static APIInfo info(Config cfg) {
		return APIInfo.create(cfg.wikis(), List.of(siteinfoResult(), siteinfoResult()));
	}

	private static DTOs.GenAPIResult siteinfoResult() {
		var query = new DTOs.GenAPIQuery();
		var namespaces = new LinkedHashMap<Integer, DTOs.GenAPINamespace>();
		for (var e : Map.of(0, "Main", 1, "Talk", 2, "User", 4, "Project",
			6, "File", 10, "Template", 14, "Category", 128, "Facts").entrySet()) {
			var ns = new DTOs.GenAPINamespace();
			ns.setId(e.getKey());
			ns.setName(e.getValue());
			namespaces.put(e.getKey(), ns);
		}
		query.setNamespaces(namespaces);
		var interwiki = new DTOs.GenAPIInterwiki();
		interwiki.setPrefix("pfw");
		interwiki.setUrl("https://pathfinderwiki.com/wiki/$1");
		query.setInterwikimap(new ArrayList<>(List.of(interwiki)));
		query.setUsergroups(new ArrayList<>());
		var result = new DTOs.GenAPIResult();
		result.setQuery(query);
		return result;
	}
}
