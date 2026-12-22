package online.hegner.mwapigen.apigen.rest;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fizzed.rocker.runtime.StringBuilderOutput;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.Generator;
import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.model.APIInfo;
import online.hegner.mwapigen.apigen.project.ProjectWriter;
import online.hegner.mwapigen.apigen.templates.GenInterwiki;
import online.hegner.mwapigen.apigen.templates.GenNS;
import online.hegner.mwapigen.apigen.templates.GenRestModel;
import online.hegner.mwapigen.apigen.templates.GenRestOperation;
import online.hegner.mwapigen.apigen.templates.GenSite;
import online.hegner.mwapigen.apigen.templates.GenUserGroup;

class RestTemplateTest {

	private static final String PACKAGE = "testrest";

	@Test
	void generatedRestClientExecutesGetPostTextEncodingAndErrors(@TempDir Path tmp) throws Exception {
		var requests = new ArrayList<RecordedRequest>();
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/w/rest.php", exchange -> handle(exchange, requests));
		server.start();
		try {
			var port = server.getAddress().getPort();
			var cfg = new Config("testrest", "testrest-api", "example.test", PACKAGE, "test-api",
				List.of(new Config.WikiEntry("EN", "http://127.0.0.1:"+port)),
				new Config.RestConfig(List.of("default")));
			var source = new RestModelBuilderTest.RestSource();
			var model = new RestModelBuilder(cfg, source).build();
			var loader = compile(cfg, model, tmp);

			var siteClass = loader.loadClass(PACKAGE + ".Site");
			var site = Enum.valueOf((Class) siteClass, "EN");
			var retryClass = loader.loadClass(PACKAGE + ".common.Retry");
			var retry = retryClass.getField("DEFAULT").get(null);
			var transportClass = loader.loadClass(PACKAGE + ".common.HttpTransport");
			var retryStrategyClass = loader.loadClass(PACKAGE + ".common.RetryStrategy");
			var http = HttpClients.createDefault();
			var transport = transportClass.getConstructor(siteClass, String.class, CloseableHttpClient.class,
				boolean.class, retryStrategyClass).newInstance(site, "token", http, true, retry);
			var executorClass = loader.loadClass(PACKAGE + ".rest.RestExecutor");
			var executor = executorClass.getConstructor(transportClass).newInstance(transport);
			var clientClass = loader.loadClass(PACKAGE + ".rest.RestClient");
			var client = clientClass.getConstructor(executorClass).newInstance(executor);
			var restActionClass = loader.loadClass(PACKAGE + ".rest.RestAction");
			var execute = clientClass.getMethod("execute", restActionClass);

			var getClass = loader.loadClass(PACKAGE + ".rest.endpoints.core.GetPageByTitle");
			var sharedTitleClass = loader.loadClass(PACKAGE + ".common.pageref.MWRef");
			var mwTitleClass = loader.loadClass(PACKAGE + ".common.pageref.MWTitle");
			var mwEarth = mwTitleClass.getMethod("of", String.class).invoke(null, "Earth");
			var get = getClass.getMethod("create", String.class).invoke(null, "Earth");
			assertNotNull(getClass.getMethod("create", sharedTitleClass));
			assertNotNull(getClass.getMethod("create", sharedTitleClass).invoke(null, mwEarth));
			getClass.getMethod("redirect", Boolean.class).invoke(get, true);
			getClass.getMethod("acceptLanguage", String.class).invoke(get, "en");
			var page = execute.invoke(client, get);
			assertEquals("Earth",
				getClassOf(getClassOf(page).getMethod("getTitle").invoke(page)).getMethod("toFullTitle").invoke(
					getClassOf(page).getMethod("getTitle").invoke(page)));
			var pageId = getClassOf(page).getMethod("getId").invoke(page);
			assertEquals(42, ((Number) getClassOf(pageId).getMethod("getId").invoke(pageId)).intValue());
			assertEquals("hello", getClassOf(page).getMethod("getSource").invoke(page));
			var getReq = requests.getLast();
			assertEquals("GET", getReq.method());
			assertEquals("/w/rest.php/v1/page/Earth", getReq.rawPath());
			assertTrue(getReq.rawQuery().contains("redirect=true"));
			assertEquals("Bearer token", getReq.authorization());
			assertEquals("en", getReq.header("Accept-Language"));

			// Path-segment encoding: / and space must be encoded in the path segment.
			var encoded = getClass.getMethod("create", String.class).invoke(null, "A/B C");
			execute.invoke(client, encoded);
			assertEquals("/w/rest.php/v1/page/A%2FB%20C", requests.getLast().rawPath());

			var htmlClass = loader.loadClass(PACKAGE + ".rest.endpoints.core.GetPageByTitleHtml");
			var html = execute.invoke(client,
				htmlClass.getMethod("create", String.class).invoke(null, "Earth"));
			assertEquals("<h1>Earth</h1>", html);

			var postClass = loader.loadClass(PACKAGE + ".rest.endpoints.core.PostPage");
			var post = postClass.getMethod("create").invoke(null);
			var reqClass = loader.loadClass(PACKAGE + ".rest.models.core.PostPageRequest");
			var req = reqClass.getConstructor().newInstance();
			var newTitle = mwTitleClass.getMethod("of", String.class).invoke(null, "New Page");
			reqClass.getMethod("setSource", String.class).invoke(req, "new source");
			reqClass.getMethod("setTitle", sharedTitleClass).invoke(req, newTitle);
			reqClass.getMethod("setComment", String.class).invoke(req, "create");
			postClass.getMethod("body", reqClass).invoke(post, req);
			var created = execute.invoke(client, post);
			var createdTitle = getClassOf(created).getMethod("getTitle").invoke(created);
			assertEquals("New Page",
				getClassOf(createdTitle).getMethod("toFullTitle").invoke(createdTitle));
			var postReq = requests.getLast();
			assertEquals("POST", postReq.method());
			assertEquals("/w/rest.php/v1/page", postReq.rawPath());
			assertTrue(postReq.body().contains("\"source\":\"new source\""));
			assertTrue(postReq.body().contains("\"title\":\"New Page\""));
			assertTrue(postReq.contentType().startsWith("application/json"));

			var missing = getClass.getMethod("create", String.class).invoke(null, "Missing");
			var ex = assertThrows(java.lang.reflect.InvocationTargetException.class,
				() -> execute.invoke(client, missing));
			assertEquals(PACKAGE + ".rest.RestException", ex.getCause().getClass().getName());
			var restExClass = ex.getCause().getClass();
			assertEquals(404, restExClass.getMethod("getStatus").invoke(ex.getCause()));
			assertEquals("rest-nonexistent-title", restExClass.getMethod("getErrorKey").invoke(ex.getCause()));

			transportClass.getMethod("close").invoke(transport);
		} finally {
			server.stop(0);
		}
	}

	@Test
	void duplicateModelsAreMergedIntoCommonPackageAndCompile(@TempDir Path tmp) throws Exception {
		var spec = """
			{
			  "openapi": "3.0.0",
			  "paths": {
			    "/first": {
			      "get": {
			        "operationId": "getFirst",
			        "responses": {
			          "200": {
			            "description": "OK",
			            "content": {
			              "application/json": {
			                "schema": {
			                  "type": "object",
			                  "properties": {
			                    "first": {"type": "string"},
			                    "license": {
			                      "type": "object",
			                      "properties": {
			                        "title": {"type": "string"},
			                        "url": {"type": "string"}
			                      }
			                    }
			                  }
			                }
			              }
			            }
			          }
			        }
			      }
			    },
			    "/second": {
			      "get": {
			        "operationId": "getSecond",
			        "responses": {
			          "200": {
			            "description": "OK",
			            "content": {
			              "application/json": {
			                "schema": {
			                  "type": "object",
			                  "properties": {
			                    "second": {"type": "string"},
			                    "license": {
			                      "type": "object",
			                      "properties": {
			                        "title": {"type": "string"},
			                        "url": {"type": "string"}
			                      }
			                    }
			                  }
			                }
			              }
			            }
			          }
			        }
			      }
			    }
			  }
			}
			""";
		Generator.JsonSource source = url -> {
			try {
				if(url.endsWith("/discovery"))
					return Files.readString(Path.of("src/test/resources/rest/discovery.json"));
				if(url.endsWith("/core"))
					return spec;
			} catch(Exception e) {
				throw new RuntimeException(e);
			}
			throw new IllegalArgumentException("No REST fixture for " + url);
		};
		var cfg = new Config("testrest", "testrest-api", "example.test", PACKAGE, "test-api",
			List.of(new Config.WikiEntry("EN", "https://example.test")),
			new Config.RestConfig(List.of("default")));
		var model = new RestModelBuilder(cfg, source).build();
		var core = model.getModules().stream().filter(m -> m.getModuleId().equals("")).findFirst().orElseThrow();
		var names = core.getModels().stream().map(RestModelClass::getName).toList();
		assertTrue(names.contains("License"), names.toString());
		assertFalse(names.contains("GetFirstResponseLicense"), names.toString());
		var loader = compile(cfg, model, tmp);
		assertNotNull(loader.loadClass(PACKAGE + ".rest.models.common." + "License"));
	}

	private static Class<?> getClassOf(Object value) {
		return value.getClass();
	}

	private static void handle(HttpExchange exchange, List<RecordedRequest> requests) throws IOException {
		var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		var headers = new LinkedHashMap<String, String>();
		exchange.getRequestHeaders().forEach((k, v) -> headers.put(k, v.isEmpty() ? "" : v.getFirst()));
		requests.add(new RecordedRequest(exchange.getRequestMethod(),
			exchange.getRequestURI().getRawPath(), exchange.getRequestURI().getRawQuery(),
			headers, body));

		var path = exchange.getRequestURI().getRawPath();
		if(path.startsWith("/w/rest.php/v1/page/") && path.endsWith("/html")) {
			send(exchange, 200, "text/html", "<h1>Earth</h1>");
			return;
		}
		if(path.startsWith("/w/rest.php/v1/page/A%2FB%20C")) {
			send(exchange, 200, "application/json", "{\"id\":7,\"title\":\"A/B C\",\"source\":\"encoded\"}");
			return;
		}
		if(path.startsWith("/w/rest.php/v1/page/Missing")) {
			send(exchange, 404, "application/json",
				"{\"errorKey\":\"rest-nonexistent-title\",\"message\":\"The page does not exist\",\"httpCode\":404}");
			return;
		}
		if(path.equals("/w/rest.php/v1/page") && "POST".equals(exchange.getRequestMethod())) {
			send(exchange, 201, "application/json", "{\"id\":43,\"title\":\"New Page\",\"source\":\"new source\"}");
			return;
		}
		if(path.startsWith("/w/rest.php/v1/page/")) {
			send(exchange, 200, "application/json", "{\"id\":42,\"title\":\"Earth\",\"source\":\"hello\"}");
			return;
		}
		send(exchange, 404, "application/json", "{\"errorKey\":\"rest-no-match\",\"message\":\"no match\"}");
	}

	private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
		var bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", contentType);
		exchange.sendResponseHeaders(status, bytes.length);
		try(OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private static ClassLoader compile(Config cfg, RestApiModel model, Path tmp) throws Exception {
		var src = tmp.resolve("src");
		var pkgRoot = src.resolve(PACKAGE.replace('.', '/'));
		Files.createDirectories(pkgRoot);
		var info = info(cfg);
		write(pkgRoot.resolve("Site.java"),
			GenSite.template(cfg, info, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + "NS.java"),
			GenNS.template(info, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + "Interwiki.java"),
			GenInterwiki.template(info, PACKAGE).render(StringBuilderOutput.FACTORY).toString());
		write(pkgRoot.resolve("common/" + "UserGroup.java"),
			GenUserGroup.template(info, PACKAGE).render(StringBuilderOutput.FACTORY).toString());

		for(var template : ProjectWriter.runtimeTemplates()) {
			if(!template.startsWith("runtime/common/") && !template.startsWith("runtime/rest/"))
				continue;
			var rel = template.substring("runtime/".length()).replace(".tpl", "");
			var slash = rel.lastIndexOf('/');
			var fileName = rel.substring(0, slash+1) + rel.substring(slash+1);
			write(pkgRoot.resolve(fileName),
				ProjectWriter.substitute(readResource("/" + template), PACKAGE));
		}
		for(var module : model.getModules()) {
			var endpointDir = pkgRoot.resolve("rest/endpoints/" + module.getPackageSuffix().replace('.', '/'));
			for(var m : module.getModels()) {
				var modelSuffix = m.getPackageSuffix() == null || m.getPackageSuffix().isBlank()
					? module.getPackageSuffix() : m.getPackageSuffix();
				var modelDir = pkgRoot.resolve("rest/models/" + modelSuffix.replace('.', '/'));
				write(modelDir.resolve(m.getName() + ".java"), ProjectWriter.formatJava(
					GenRestModel.template(m, PACKAGE).render(StringBuilderOutput.FACTORY).toString()));
			}
			for(var op : module.getOperations())
				write(endpointDir.resolve(op.getClassName() + ".java"), ProjectWriter.formatJava(
					GenRestOperation.template(cfg, op, PACKAGE).render(StringBuilderOutput.FACTORY).toString()));
		}

		var classes = tmp.resolve("classes");
		Files.createDirectories(classes);
		var compiler = ToolProvider.getSystemJavaCompiler();
		assertNotNull(compiler);
		var diagnostics = new DiagnosticCollector<JavaFileObject>();
		try(var fm = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
			List<Path> sources;
			try(var walk = Files.walk(src)) {
				sources = walk.filter(p -> p.toString().endsWith(".java")).toList();
			}
			var units = fm.getJavaFileObjectsFromPaths(sources);
			var options = List.of("-classpath", System.getProperty("java.class.path"),
				"-d", classes.toString(), "-proc:full", "-Xlint:-options");
			var out = new StringWriter();
			var ok = compiler.getTask(out, fm, diagnostics, options, null, units).call();
			var messages = new StringBuilder();
			diagnostics.getDiagnostics().forEach(d -> messages.append(d).append('\n'));
			assertTrue(ok, "REST template compilation failed:\n" + messages + out);
		}
		return new URLClassLoader(new URL[] {classes.toUri().toURL()},
			RestTemplateTest.class.getClassLoader());
	}

	private static APIInfo info(Config cfg) {
		var query = new DTOs.GenAPIQuery();
		var namespaces = new LinkedHashMap<Integer, DTOs.GenAPINamespace>();
		var main = new DTOs.GenAPINamespace();
		main.setId(0);
		main.setName("Main");
		namespaces.put(0, main);
		var category = new DTOs.GenAPINamespace();
		category.setId(14);
		category.setName("Category");
		category.setCanonical("Category");
		namespaces.put(14, category);
		query.setNamespaces(namespaces);
		query.setInterwikimap(new ArrayList<>());
		query.setUsergroups(new ArrayList<>());
		var result = new DTOs.GenAPIResult();
		result.setQuery(query);
		return APIInfo.create(cfg.wikis(), List.of(result));
	}

	private static void write(Path target, String content) throws Exception {
		Files.createDirectories(target.getParent());
		Files.writeString(target, content);
	}

	private static String readResource(String path) throws Exception {
		try(var in = RestTemplateTest.class.getResourceAsStream(path)) {
			assertNotNull(in, "missing resource " + path);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private record RecordedRequest(String method, String rawPath, String rawQuery,
			Map<String, String> headers, String body) {
		String authorization() { return headers.get("Authorization"); }
		String header(String name) {
			for(var e : headers.entrySet())
				if(e.getKey().equalsIgnoreCase(name))
					return e.getValue();
			return null;
		}
		String contentType() {
			var ct = header("Content-Type");
			return ct == null ? "" : ct;
		}
	}
}
