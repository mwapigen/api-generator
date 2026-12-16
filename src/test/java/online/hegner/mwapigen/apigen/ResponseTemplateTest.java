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
	private static final String PREFIX = "MW";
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
		write(pkgRoot.resolve(PREFIX + "Site.java"),
			GenSite.template(cfg, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + PREFIX + "NS.java"),
			GenNS.template(info, PACKAGE, PREFIX).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + PREFIX + "Interwiki.java"),
			GenInterwiki.template(info, PACKAGE, PREFIX).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + PREFIX + "UserGroup.java"),
			GenUserGroup.template(info, PACKAGE, PREFIX).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/TestPageIdResolver.java"), """
			package testclient.common;

			import testclient.MWSite;

			public class TestPageIdResolver implements MWPageIdResolver {
				public MWSite site;
				public int calls;
				public Integer id = 4242;
				public int titleCalls;
				public MWPageTitle title;
				public MWPageCache pageCache = new MWPageCache();

				@Override
				public MWSite getSite() {
					return site;
				}

				@Override
				public Integer resolvePageId(MWPageTitle title) {
					var cached = pageCache.getPageId(title);
					if(cached != null)
						return cached;
					calls++;
					cache(title, id);
					return id;
				}

				@Override
				public MWPageTitle resolveTitle(int pageid) {
					var cached = pageCache.getTitle(pageid);
					if(cached != null)
						return cached;
					titleCalls++;
					if(title != null)
						cache(title, pageid);
					return title;
				}

				@Override
				public void cache(MWPageTitle title, int id) {
					pageCache.put(title, id);
				}
			}
			""");

		// Runtime classes that do not depend on generated modules. ActionExecutor,
		// ActionClient, MediaWikiClient, Module and TokenModule need the generated
		// module graph and are covered by the acceptance compile instead.
		for (var template : ProjectWriter.RUNTIME_TEMPLATES) {
			if (template.endsWith("ActionExecutor.java.tpl")
				|| template.endsWith("ActionClient.java.tpl")
				|| template.endsWith("MediaWikiClient.java.tpl")
				|| template.endsWith("Module.java.tpl")
				|| template.endsWith("Submodule.java.tpl")
				|| template.endsWith("TokenModule.java.tpl"))
				continue;
			var rel = template.substring("runtime/".length()).replace(".tpl", "");
			var slash = rel.lastIndexOf('/');
			var fileName = rel.substring(0, slash + 1) + PREFIX + rel.substring(slash + 1);
			write(pkgRoot.resolve(fileName),
				ProjectWriter.substitute(readResource("/" + template), PACKAGE, PREFIX));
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

		var siteClass = loader.loadClass(PACKAGE + "." + PREFIX + "Site");
		sitePF = Enum.valueOf((Class) siteClass, "PF");
		siteSF = Enum.valueOf((Class) siteClass, "SF");
		var resolverClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageIdResolver");
		var resolverType = loader.loadClass(PACKAGE + ".common.TestPageIdResolver");
		resolver = resolverType.getConstructor().newInstance();
		setField(resolver, "site", sitePF);
		resolverSF = resolverType.getConstructor().newInstance();
		setField(resolverSF, "site", siteSF);
		JSON = JsonMapper.builder()
			.injectableValues(new InjectableValues.Std()
				.addValue(resolverClass, resolver))
			.build();
	}

	@Test
	void queryPageInfoAndGenericViews() throws Exception {
		var response = read("query-info.json", "MWQueryResponse");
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
		var page = list(read("query-pageprops.json", "MWQueryResponse"), "getPages").getFirst();
		@SuppressWarnings("unchecked")
		var props = (Map<String, String>) call(page, "getPageprops");
		assertEquals("Q937", props.get("wikibase_item"));

		var categoryPage = list(read("query-categories.json", "MWQueryResponse"), "getPages").getFirst();
		var categories = list(categoryPage, "getCategories");
		assertEquals(2, categories.size());
		assertEquals("Einstein, Albert", call(categories.getFirst(), "getSortkeyprefix"));
		assertEquals(Boolean.FALSE, call(categories.getFirst(), "getHidden"));
		assertEquals(Boolean.TRUE, call(categories.get(1), "getHidden"));
		assertNotNull(call(categories.getFirst(), "getTimestamp"));
	}

	@Test
	void queryNormalizationRedirectsAndBadRevIds() throws Exception {
		var response = read("query-normalized-redirects.json", "MWQueryResponse");
		assertEquals("Main page", call(list(response, "getNormalized").getFirst(), "getTo"));
		assertEquals("United States", call(list(response, "getRedirects").getFirst(), "getTo"));
		assertEquals("en", call(list(response, "getInterwiki").getFirst(), "getIw"));
		assertEquals(Boolean.TRUE, call(list(response, "getBadrevids").getFirst(), "getMissing"));
		assertEquals(List.of("3434750", "15580374"), call(response, "getPageids"));
	}

	@Test
	void recentChangesAndLogEvents() throws Exception {
		var response = read("query-recentchanges.json", "MWQueryResponse");
		var changes = list(response, "getRecentchanges");
		assertEquals(1293207381L, ((Number) call(changes.getFirst(), "getOldRevid")).longValue());
		assertEquals(Boolean.FALSE, call(changes.getFirst(), "getIsNew"));
		@SuppressWarnings("unchecked")
		var logparams = (Map<String, JsonNode>) call(changes.get(1), "getLogparams");
		assertEquals(57281649, logparams.get("userid").intValue());

		var events = list(read("query-logevents.json", "MWQueryResponse"), "getLogevents");
		@SuppressWarnings("unchecked")
		var params = (Map<String, JsonNode>) call(events.getFirst(), "getParams");
		assertEquals(57281649, params.get("userid").intValue());
		// pageid 0 means "no page"; it must not be mistaken for an id
		assertEquals(Boolean.FALSE, call(call(events.getFirst(), "getPage"), "hasId"));
		assertEquals(Boolean.TRUE, call(call(events.get(1), "getPage"), "hasId"));
	}

	@Test
	void queryPageResults() throws Exception {
		var queryPage = call(read("query-querypage.json", "MWQueryResponse"), "getQuerypage");
		assertEquals("Ancientpages", call(queryPage, "getName"));
		assertEquals(Boolean.TRUE, call(queryPage, "getCached"));
		var results = list(queryPage, "getResults");
		assertEquals("1426564071", call(results.getFirst(), "getValue"));
		assertNotNull(call(results.getFirst(), "getTimestamp"));
		@SuppressWarnings("unchecked")
		var database = (Map<String, JsonNode>) call(results.get(1), "getDatabaseResult");
		assertEquals("redirect", database.get("qc_type").stringValue());
	}

	@Test
	void revisionsAndImageInfo() throws Exception {
		var revisions = list(list(read("query-revisions.json", "MWQueryResponse"), "getPages").getFirst(), "getRevisions");
		assertEquals(1383522990L, ((Number) call(revisions.getFirst(), "getRevid")).longValue());
		@SuppressWarnings("unchecked")
		var slots = (Map<String, Object>) call(revisions.getFirst(), "getSlots");
		assertEquals("Hello", call(slots.get("main"), "getContent"));

		var imageinfo = list(list(read("query-imageinfo.json", "MWQueryResponse"), "getPages").getFirst(), "getImageinfo");
		assertEquals(300, ((Number) call(imageinfo.getFirst(), "getWidth")).intValue());
		assertEquals("image/jpeg", call(imageinfo.getFirst(), "getMime"));
		var metadata = list(imageinfo.getFirst(), "getMetadata");
		assertEquals("ImageDescription", call(metadata.getFirst(), "getName"));
		@SuppressWarnings("unchecked")
		var extended = (Map<String, JsonNode>) call(imageinfo.getFirst(), "getExtmetadata");
		assertEquals("CC0", extended.get("LicenseShortName").path("value").stringValue());
	}

	@Test
	void parseResponseFields() throws Exception {
		var response = read("parse.json", "MWParseResponse");
		assertEquals(1391248899L, ((Number) call(response, "getRevid")).longValue());
		assertEquals("Albert Einstein", call(call(response, "getPage"), "getTitle") == null ? null
			: call(call(call(response, "getPage"), "getTitle"), "getName"));
		@SuppressWarnings("unchecked")
		var properties = (Map<String, String>) call(response, "getProperties");
		assertEquals("Q937", properties.get("wikibase_item"));
		var categories = list(response, "getCategories");
		assertEquals("Good articles", call(categories.get(1), "getCategory"));
		assertEquals(Boolean.TRUE, call(categories.get(1), "getHidden"));
		assertEquals(Boolean.FALSE, call(list(response, "getLinks").get(1), "getExists"));
		assertEquals("Life", call(list(response, "getSections").getFirst(), "getLine"));
		assertEquals("Albert Einstein", call(response, "getDisplaytitle"));
		assertEquals("de", call(list(response, "getLanglinks").getFirst(), "getLang"));
	}

	@Test
	void editResponses() throws Exception {
		var edited = read("edit-success.json", "MWEditResponse");
		assertEquals("Success", call(call(edited, "getResult"), "name"));
		assertEquals(2L, ((Number) call(edited, "getNewrevid")).longValue());
		assertEquals(Boolean.FALSE, call(edited, "getIsNew"));
		call(edited, "validate");

		var unchanged = read("edit-nochange.json", "MWEditResponse");
		assertNull(call(unchanged, "getOldrevid"));
		assertNull(call(unchanged, "getNewrevid"));
		assertEquals(Boolean.TRUE, call(unchanged, "getNochange"));
		call(unchanged, "validate");
	}

	@Test
	void deleteUploadAndUserrightsResponses() throws Exception {
		var deleted = read("delete.json", "MWDeleteResponse");
		assertEquals("Test page", call(call(call(deleted, "getPage"), "getTitle"), "getName"));
		assertEquals(12345L, ((Number) call(deleted, "getLogid")).longValue());

		var uploaded = read("upload-success.json", "MWUploadResponse");
		assertEquals("Success", call(call(uploaded, "getResult"), "name"));
		assertEquals("abc123", call(uploaded, "getFilekey"));
		assertEquals(300, ((Number) call(call(uploaded, "getImageinfo"), "getWidth")).intValue());

		var warning = read("upload-warning.json", "MWUploadResponse");
		assertEquals("Warning", call(call(warning, "getResult"), "name"));
		@SuppressWarnings("unchecked")
		var warnings = (Map<String, JsonNode>) call(warning, "getWarnings");
		assertEquals("Example.jpg", warnings.get("exists").stringValue());

		var rights = read("userrights.json", "MWUserrightsResponse");
		assertEquals(List.of("sysop"), call(rights, "getAdded"));
		assertEquals(List.of("bot"), call(rights, "getRemoved"));
	}

	@Test
	void wrappedEnvelope() throws Exception {
		var wrapped = read("wrapped.json", "MWWrappedResponse");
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
		var merge = loader.loadClass(PACKAGE + ".action.common." + PREFIX + "JsonMerge");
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
			PACKAGE, PREFIX, "testwiki-api",
			List.of(new Config.WikiEntry("PF", "https://pathfinderwiki.com"),
				new Config.WikiEntry("SF", "https://starfinderwiki.com")));
		var modules = new Generator(new GeneratorTest.FixtureSource()).fetchModules(cfg);

		var query = modules.get("query");
		assertEquals(PREFIX + "QueryResponse", query.getResponseClass());
		var querySource = ProjectWriter.formatJava(
			GenModule.template(cfg, query, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		assertTrue(querySource.contains(PREFIX + "ResponseAction<" + PREFIX + "QueryResponse>"),
			querySource);
		assertTrue(querySource.contains("import " + PACKAGE + ".action.parameters." + PREFIX
			+ "MainAction." + PREFIX + "ResponseAction;"), querySource);
		assertTrue(querySource.contains("API documentation"), "help URL in generator docs");
		assertTrue(querySource.contains("includes/Api/ApiQuery.php"), "PHP source link");

		var action = modules.get("main").getParameters().stream()
			.filter(p -> p.getRawName().equals("action"))
			.findFirst().orElseThrow();
		var actionSource = ProjectWriter.formatJava(
			GenParam.template(cfg, action, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		assertTrue(actionSource.contains(PREFIX + "ResponseAction<T extends " + PREFIX + "ApiResponse>"),
			actionSource);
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

		var pageRef = readResource("/runtime/common/PageRef.java.tpl");
		assertTrue(pageRef.contains("public int getId()"));
		assertTrue(pageRef.contains("public @Nullable {{PREFIX}}PageTitle getTitle()"));
		assertFalse(pageRef.contains("public synchronized int getId()"));
		assertFalse(pageRef.contains("public synchronized {{PREFIX}}PageTitle getTitle()"));
		assertTrue(pageRef.contains("synchronized(resolveLock)"));
		assertTrue(executor.contains("public synchronized @Nullable Integer resolvePageId("));
		assertTrue(executor.contains("public synchronized @Nullable {{PREFIX}}PageTitle resolveTitle("));

		var resolver = readResource("/runtime/common/PageIdResolver.java.tpl");
		for (var signature : List.of(
			"public default @Nullable {{PREFIX}}PageRef createPageRef(@Nullable Integer pageid, @Nullable String title)",
			"public default @Nullable {{PREFIX}}PageRef createPageRef(@Nullable Integer pageid, @Nullable {{PREFIX}}PageTitle title)",
			"public default @Nullable {{PREFIX}}PageRef createPageRef(@Nullable String title)",
			"public default @Nullable {{PREFIX}}PageRef createPageRef(int pageid)",
			"public default @Nullable {{PREFIX}}PageRef createPageRef(@Nullable {{PREFIX}}PageTitle title)",
			"public default @Nullable {{PREFIX}}PageRef createPageRef({{PREFIX}}NS ns, @Nullable String name)"))
			assertTrue(resolver.contains(signature), "missing " + signature);
	}

	@Test
	void pageRefStatesSerializationAndIdentity() throws Exception {
		var pageRefClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageRef");
		var siteClass = loader.loadClass(PACKAGE + "." + PREFIX + "Site");
		var resolverClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageIdResolver");
		var of = pageRefClass.getMethod("of", resolverClass, int.class, String.class);
		var ofId = pageRefClass.getMethod("of", resolverClass, int.class);
		var ofTitle = pageRefClass.getMethod("of", resolverClass, String.class);
		var create = resolverClass.getMethod("createPageRef", Integer.class, String.class);

		setField(resolver, "id", 123);
		var both = of.invoke(null, resolver, 123, "Foo");
		var idOnly = create.invoke(resolver, 123, null);
		var titleOnly = ofTitle.invoke(null, resolver, "Bar");

		var invalid = assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> of.invoke(null, resolver, 0, ""));
		assertInstanceOf(IllegalArgumentException.class, invalid.getCause());
		invalid = assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> ofId.invoke(null, resolver, -1));
		assertInstanceOf(IllegalArgumentException.class, invalid.getCause());
		invalid = assertThrows(java.lang.reflect.InvocationTargetException.class,
			() -> ofTitle.invoke(null, resolver, "   "));
		assertInstanceOf(IllegalArgumentException.class, invalid.getCause());

		assertEquals(123, ((Number) call(both, "getPageid")).intValue());
		assertEquals("Foo", call(call(both, "getTitle"), "toFullTitle"));
		assertNull(call(idOnly, "getKnownTitle"));
		assertEquals("Foo", call(call(idOnly, "getTitle"), "toFullTitle"));
		assertEquals(123, ((Number) call(idOnly, "getPageid")).intValue());
		assertNull(call(titleOnly, "getPageid"));
		assertEquals("Bar", call(call(titleOnly, "getTitle"), "toFullTitle"));

		// resolver.createPageRef(...) still accepts nullable parts
		assertEquals(both, create.invoke(resolver, 123, "Foo"));
		assertEquals(idOnly, create.invoke(resolver, 123, null));
		assertEquals(titleOnly, create.invoke(resolver, null, "Bar"));

		// serialization emits only the fields that are actually present
		var bothNode = JSON.readTree(JSON.writeValueAsString(both));
		assertEquals(123, bothNode.get("pageid").intValue());
		assertEquals("Foo", bothNode.get("title").stringValue());
		assertFalse(bothNode.has("id"));
		assertFalse(bothNode.has("site"));
		var titleOnlyForSerialization = create.invoke(resolver, null, "Serialization Title");
		var titleNode = JSON.readTree(JSON.writeValueAsString(titleOnlyForSerialization));
		assertFalse(titleNode.has("pageid"));
		assertEquals("Serialization Title", titleNode.get("title").stringValue());

		// deserialization gets site/resolver injected
		var deserializedBoth = JSON.readValue("{\"pageid\":123,\"title\":\"Foo\"}", pageRefClass);
		assertEquals(123, ((Number) call(deserializedBoth, "getPageid")).intValue());
		assertEquals(sitePF, call(deserializedBoth, "getSite"));
		assertEquals("Foo", call(call(deserializedBoth, "getTitle"), "toFullTitle"));
		var deserializedIdOnly = JSON.readValue("{\"pageid\":123}", pageRefClass);
		assertNull(call(deserializedIdOnly, "getKnownTitle"));
		assertEquals("Foo", call(call(deserializedIdOnly, "getTitle"), "toFullTitle"));
		var deserializedTitleOnly = JSON.readValue("{\"title\":\"Foo\"}", pageRefClass);
		assertNull(call(deserializedTitleOnly, "getPageid"));
		assertNull(JSON.readValue("{}", pageRefClass));

		// identity is site + id; a title-only reference resolves and caches
		var resolvedTitleOnly = ofTitle.invoke(null, resolver, "Resolve Me");
		setField(resolver, "id", 123);
		setField(resolver, "calls", 0);
		assertEquals(123, ((Number) call(resolvedTitleOnly, "getId")).intValue());
		assertEquals(1, ((Number) getField(resolver, "calls")).intValue());
		var cachedTitleOnly = ofTitle.invoke(null, resolver, "Resolve Me");
		assertEquals(123, ((Number) call(cachedTitleOnly, "getId")).intValue());
		assertEquals(1, ((Number) getField(resolver, "calls")).intValue());

		assertEquals(both, resolvedTitleOnly);
		assertEquals(both.hashCode(), resolvedTitleOnly.hashCode());
		assertEquals(0, ((Comparable) both).compareTo(resolvedTitleOnly));
		assertEquals(both, idOnly);
		var otherId = of.invoke(null, resolver, 124, "Foo");
		assertNotEquals(both, otherId);
		assertTrue(((Comparable) both).compareTo(otherId) < 0);
		var otherSite = of.invoke(null, resolverSF, 123, "Foo");
		assertNotEquals(both, otherSite);
		assertTrue(((Comparable) both).compareTo(otherSite) < 0);
		assertTrue(((Comparable) otherSite).compareTo(both) > 0);

		// title resolution from an id, cached on the site
		var titleClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageTitle");
		var titleOf = titleClass.getMethod("of", String.class);
		var resolvedTitle = titleOf.invoke(null, "Resolved From Id");
		setField(resolver, "title", resolvedTitle);
		setField(resolver, "titleCalls", 0);
		var idOnlyForTitle = ofId.invoke(null, resolver, 777);
		assertNull(call(idOnlyForTitle, "getKnownTitle"));
		assertEquals("Resolved From Id", call(call(idOnlyForTitle, "getTitle"), "toFullTitle"));
		assertEquals(1, ((Number) getField(resolver, "titleCalls")).intValue());
		assertEquals("Resolved From Id", call(call(idOnlyForTitle, "getKnownTitle"), "toFullTitle"));
		var cachedIdForTitle = ofId.invoke(null, resolver, 777);
		assertEquals("Resolved From Id", call(call(cachedIdForTitle, "getTitle"), "toFullTitle"));
		assertEquals(1, ((Number) getField(resolver, "titleCalls")).intValue());

		// serialization only includes a title once it is actually known
		var idOnlyForSerialization = ofId.invoke(null, resolver, 888);
		var beforeResolve = JSON.readTree(JSON.writeValueAsString(idOnlyForSerialization));
		assertFalse(beforeResolve.has("title"));
		assertEquals(888, beforeResolve.get("pageid").intValue());
		call(idOnlyForSerialization, "getTitle");
		var afterResolve = JSON.readTree(JSON.writeValueAsString(idOnlyForSerialization));
		assertEquals("Resolved From Id", afterResolve.get("title").stringValue());
	}

	@Test
	void pageRefResolutionIsThreadSafe() throws Exception {
		var pageRefClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageRef");
		var resolverClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageIdResolver");
		var ofTitle = pageRefClass.getMethod("of", resolverClass, String.class);
		var ofId = pageRefClass.getMethod("of", resolverClass, int.class);

		setField(resolver, "id", 555);
		setField(resolver, "calls", 0);
		var titleOnly = ofTitle.invoke(null, resolver, "Concurrent Title");
		var pool = Executors.newFixedThreadPool(8);
		try {
			var start = new CountDownLatch(1);
			var futures = new ArrayList<Future<Integer>>();
			for (int i = 0; i < 8; i++)
				futures.add(pool.submit(() -> {
					start.await();
					return (Integer) call(titleOnly, "getId");
				}));
			start.countDown();
			for (var future : futures)
				assertEquals(555, future.get().intValue());
		} finally {
			pool.shutdownNow();
		}
		assertEquals(1, ((Number) getField(resolver, "calls")).intValue());

		var titleClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageTitle");
		var resolvedTitle = titleClass.getMethod("of", String.class)
			.invoke(null, "Concurrent Resolved Title");
		setField(resolver, "title", resolvedTitle);
		setField(resolver, "titleCalls", 0);
		var idOnly = ofId.invoke(null, resolver, 992);
		var titlePool = Executors.newFixedThreadPool(8);
		try {
			var start = new CountDownLatch(1);
			var futures = new ArrayList<Future<String>>();
			for (int i = 0; i < 8; i++)
				futures.add(titlePool.submit(() -> {
					start.await();
					return (String) call(call(idOnly, "getTitle"), "toFullTitle");
				}));
			start.countDown();
			for (var future : futures)
				assertEquals("Concurrent Resolved Title", future.get());
		} finally {
			titlePool.shutdownNow();
		}
		assertEquals(1, ((Number) getField(resolver, "titleCalls")).intValue());
	}

	@Test
	void pageTitleNormalizesNamespacesAndInterwikiCaseInsensitively() throws Exception {
		var titleClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageTitle");
		var of = titleClass.getMethod("of", String.class);

		var title = of.invoke(null, "  CATEGORY:Foo_Bar  ");
		assertEquals("Foo Bar", call(title, "getName"));
		assertEquals(14, ((Number) call(call(title, "getNs"), "getId")).intValue());
		assertEquals("Category:Foo Bar", call(title, "toFullTitle"));

		var interwiki = of.invoke(null, "PFW:Foo_Bar#Baz_Qux");
		assertEquals("Foo Bar", call(interwiki, "getName"));
		assertEquals("Baz_Qux", call(interwiki, "getHash"));
		assertEquals("pfw:Foo Bar#Baz_Qux", call(interwiki, "toFullTitle"));

		var explicit = titleClass.getMethod("of",
			loader.loadClass(PACKAGE + ".common." + PREFIX + "NS"), String.class);
		var nsClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "NS");
		var ns = Enum.valueOf((Class) nsClass, "CATEGORY");
		var explicitTitle = explicit.invoke(null, ns, "Foo_Bar#Baz_Qux");
		assertEquals("Foo Bar", call(explicitTitle, "getName"));
		assertEquals("Baz_Qux", call(explicitTitle, "getHash"));

		// interwiki is part of identity and ordering
		assertNotEquals(title, interwiki);
		assertTrue(((Comparable) title).compareTo(interwiki) != 0);
	}

	@Test
	void pageCacheHonoursSizeAndLifetime() throws Exception {
		var cacheClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageCache");
		var titleClass = loader.loadClass(PACKAGE + ".common." + PREFIX + "PageTitle");
		var titleOf = titleClass.getMethod("of", String.class);
		var cache = cacheClass.getConstructor().newInstance();
		var a = titleOf.invoke(null, "A");
		var b = titleOf.invoke(null, "B");

		cacheClass.getMethod("put", titleClass, int.class).invoke(cache, a, 1);
		assertEquals(1, ((Number) cacheClass.getMethod("getPageId", titleClass).invoke(cache, a)).intValue());
		assertEquals(a, cacheClass.getMethod("getTitle", int.class).invoke(cache, 1));

		var bounded = cacheClass.getConstructor(java.time.Duration.class, int.class)
			.newInstance(java.time.Duration.ofHours(1), 1);
		cacheClass.getMethod("put", titleClass, int.class).invoke(bounded, a, 1);
		cacheClass.getMethod("put", titleClass, int.class).invoke(bounded, b, 2);
		assertEquals(1, ((Number) cacheClass.getMethod("size").invoke(bounded)).intValue());
		assertTrue(cacheClass.getMethod("getPageId", titleClass).invoke(bounded, a) == null
			|| cacheClass.getMethod("getPageId", titleClass).invoke(bounded, b) == null);

		var expiring = cacheClass.getConstructor(java.time.Duration.class, int.class)
			.newInstance(java.time.Duration.ofMillis(1), 10);
		cacheClass.getMethod("put", titleClass, int.class).invoke(expiring, a, 1);
		Thread.sleep(10);
		assertNull(cacheClass.getMethod("getPageId", titleClass).invoke(expiring, a));
	}

	@Test
	void pageIdZeroIsTreatedAsAbsent() throws Exception {
		var pageClass = loader.loadClass(PACKAGE + ".action.responses." + PREFIX + "Page");
		var page = JSON.readValue("{\"pageid\":0,\"ns\":2,\"title\":\"User:Foo\"}", pageClass);
		assertEquals(Boolean.FALSE, call(call(page, "getPage"), "hasId"));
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
			PACKAGE, PREFIX, "testwiki-api",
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
			6, "File", 10, "Template", 14, "Category").entrySet()) {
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
