package online.hegner.mwapigen.apigen.rest;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.hc.core5.http.Method;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.Generator;
import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.model.APIInfo;
import online.hegner.mwapigen.apigen.project.ProjectWriter;

class RestModelBuilderTest {

	static class RestSource implements Generator.JsonSource {
		@Override
		public String getJson(String url) {
			try {
				if(url.endsWith("/discovery"))
					return Files.readString(Path.of("src/test/resources/rest/discovery.json"));
				if(url.endsWith("/core"))
					return Files.readString(Path.of("src/test/resources/rest/core-spec.json"));
				if(url.endsWith("/extension"))
					return Files.readString(Path.of("src/test/resources/rest/extension-spec.json"));
				if(url.endsWith("/beta"))
					return "{\"openapi\":\"3.0.0\",\"paths\":{}}";
			} catch(Exception e) {
				throw new RuntimeException(e);
			}
			throw new IllegalArgumentException("No REST fixture for " + url);
		}
	}

	private static Config cfg(List<String> groups) {
		return new Config("test", "test-api", "example.test", "test.client", "test-api",
			List.of(new Config.WikiEntry("EN", "https://example.test")),
			new Config.RestConfig(groups));
	}

	private static RestModule module(RestApiModel model, String moduleId) {
		return model.getModules().stream()
			.filter(m -> m.getModuleId().equals(moduleId))
			.findFirst().orElseThrow();
	}

	@Test
	void discoveryGroupsAndCoreOperationsAreMapped() {
		var model = new RestModelBuilder(cfg(List.of("default")), new RestSource()).build();
		assertEquals(1, model.getModules().size());
		var core = module(model, "");
		assertEquals("core", core.getPackageSuffix());
		assertEquals("", core.getBase());
		var ops = core.getOperations().stream().collect(Collectors.toMap(RestOperation::getOperationId, o -> o));
		assertEquals(8, ops.size());

		var get = ops.get("getV1PageByTitle");
		assertEquals("GetPageByTitle", get.getClassName());
		assertEquals("/v1/page/{title}", get.getPath());
		assertEquals(Method.GET, get.getMethod());
		assertEquals("String", get.getPathParams().getFirst().getJavaType());
		assertEquals("redirect", get.getQueryParams().getFirst().getRawName());
		assertEquals("acceptLanguage", get.getHeaderParams().getFirst().getJavaName());
		assertEquals(RestResponse.Kind.JSON_OBJECT, get.getResponse().getKind());
		assertEquals("Page", get.getResponse().getJavaType());

		var put = ops.get("putV1PageByTitle");
		assertEquals(RestBody.Kind.JSON, put.getBody().getKind());
		assertTrue(put.getBody().isRequired());
		assertEquals("PutPageByTitleRequest", put.getBody().getJavaType());
		assertTrue(put.getHeaderParams().isEmpty(), "Content-Type header is derived from the body");

		var search = ops.get("getV1SearchPage");
		assertEquals(RestResponse.Kind.JSON_OBJECT, search.getResponse().getKind());
		assertEquals("GetSearchPageResponse", search.getResponse().getJavaType());
		var q = search.getQueryParams().stream().filter(p -> p.getRawName().equals("q")).findFirst().orElseThrow();
		assertTrue(q.isRequired());

		var lint = ops.get("getV1PageByTitleLint");
		assertEquals(RestResponse.Kind.JSON_ARRAY, lint.getResponse().getKind());
		assertTrue(lint.getResponse().getJavaType().startsWith("List<"));

		var transform = ops.get("postV1TransformWikitextToHtml");
		assertEquals("JsonNode", transform.getBody().getJavaType());
		assertEquals(RestResponse.Kind.TEXT, transform.getResponse().getKind());

		var oauth = ops.get("postOauth2AccessToken");
		assertEquals(RestBody.Kind.FORM, oauth.getBody().getKind());
		assertTrue(oauth.getBody().getFields().stream().anyMatch(f -> f.getRawName().equals("grant_type")));
	}

	@Test
	void modelsContainReferencedAndInlineSchemas() {
		var model = new RestModelBuilder(cfg(List.of("default")), new RestSource()).build();
		var core = module(model, "");
		var modelNames = core.getModels().stream().map(RestModelClass::getName).collect(Collectors.toSet());
		assertTrue(modelNames.containsAll(Set.of(
			"Page", "PageLatest", "PageLicense",
			"PutPageByTitleRequest", "PutPageByTitleRequestLatest",
			"PostPageRequest", "GetSearchPageResponse",
			"GetSearchPageResponsePagesItem", "GetPageByTitleLintResponseItem")), modelNames.toString());
		var page = core.getModels().stream().filter(m -> m.getName().equals("Page")).findFirst().orElseThrow();
		var latest = page.getFields().stream().filter(f -> f.getRawName().equals("latest")).findFirst().orElseThrow();
		assertEquals("PageLatest", latest.getJavaType());
		var pageId = page.getFields().stream().filter(f -> f.getRawName().equals("id")).findFirst().orElseThrow();
		assertEquals("PageId", pageId.getJavaType());
		var pageTitle = page.getFields().stream().filter(f -> f.getRawName().equals("title")).findFirst().orElseThrow();
		assertEquals("PageTitle", pageTitle.getJavaType());
		var postRequest = core.getModels().stream().filter(m -> m.getName().equals("PostPageRequest")).findFirst().orElseThrow();
		var requestTitle = postRequest.getFields().stream().filter(f -> f.getRawName().equals("title")).findFirst().orElseThrow();
		assertEquals("MWRef", requestTitle.getJavaType());
		var timestamp = core.getModels().stream().filter(m -> m.getName().equals("PageLatest")).findFirst().orElseThrow()
			.getFields().stream().filter(f -> f.getRawName().equals("timestamp")).findFirst().orElseThrow();
		assertEquals("Instant", timestamp.getJavaType());
		var license = core.getModels().stream().filter(m -> m.getName().equals("PageLicense")).findFirst().orElseThrow();
		var licenseTitle = license.getFields().stream().filter(f -> f.getRawName().equals("title")).findFirst().orElseThrow();
		assertEquals("String", licenseTitle.getJavaType(), "license title is not a page title");
	}

	@Test
	void grouplessDiscoveryModulesAreIncluded() {
		var discovery = """
			{
			  "mw-discovery": "1.0",
			  "servers": [{"url": "https://example.test/w/rest.php"}],
			  "modules": {
			    "": {
			      "moduleId": "",
			      "info": {"title": "Extra Routes", "version": "undefined"},
			      "base": "https://example.test/w/rest.php/",
			      "spec": "https://example.test/specs/core"
			    }
			  }
			}
			""";
		Generator.JsonSource source = url -> {
			if(url.endsWith("/discovery"))
				return discovery;
			try {
				if(url.endsWith("/core"))
					return Files.readString(Path.of("src/test/resources/rest/core-spec.json"));
			} catch(Exception e) {
				throw new RuntimeException(e);
			}
			throw new IllegalArgumentException("No REST fixture for " + url);
		};
		var model = new RestModelBuilder(cfg(List.of("default")), source).build();
		assertEquals(1, model.getModules().size());
		var core = module(model, "");
		assertEquals("core", core.getPackageSuffix());
		assertEquals(8, core.getOperations().size());
	}

	@Test
	void preferredGroupIncludesExtensionModuleBasePath() {
		var model = new RestModelBuilder(cfg(List.of("default", "preferred")), new RestSource()).build();
		assertEquals(2, model.getModules().size());
		var ext = module(model, "extension/v0");
		assertEquals("extension.v0", ext.getPackageSuffix());
		assertEquals("/extension/v0", ext.getBase());
		var op = ext.getOperations().getFirst();
		assertEquals("GetEventRegistration", op.getClassName());
		assertEquals("/extension/v0", op.getBase());
		assertEquals("/event_registration/{id}", op.getPath());
	}

	@Test
	void projectWriterEmitsRestPackageLayout(@TempDir Path tmp) throws Exception {
		var cfg = cfg(List.of("default"));
		var model = new RestModelBuilder(cfg, new RestSource()).build();
		var query = new DTOs.GenAPIQuery();
		var namespaces = new LinkedHashMap<Integer, DTOs.GenAPINamespace>();
		var main = new DTOs.GenAPINamespace();
		main.setId(0);
		main.setName("Main");
		namespaces.put(0, main);
		query.setNamespaces(namespaces);
		query.setInterwikimap(new ArrayList<>());
		query.setUsergroups(new ArrayList<>());
		var result = new DTOs.GenAPIResult();
		result.setQuery(query);
		var info = APIInfo.create(cfg.wikis(), List.of(result));
		new ProjectWriter(false).write(cfg, tmp.resolve("client"), "20261210", info, Map.of(), model);
		var pkgDir = tmp.resolve("client/src/main/java/test/client");
		assertTrue(Files.exists(pkgDir.resolve("rest/endpoints/core/GetPageByTitle.java")));
		assertTrue(Files.exists(pkgDir.resolve("rest/models/core/Page.java")));
		assertTrue(Files.exists(pkgDir.resolve("rest/endpoints/core/package-info.java")));
		assertTrue(Files.exists(pkgDir.resolve("rest/models/core/package-info.java")));
		var endpoint = Files.readString(pkgDir.resolve("rest/endpoints/core/GetPageByTitle.java"));
		assertTrue(endpoint.startsWith("package test.client.rest.endpoints.core;"));
	}

	@Test
	void duplicateResponseModelsMergeIntoCommonPackage(@TempDir Path tmp) throws Exception {
		var spec = """
			{
			  "openapi": "3.0.0",
			  "servers": [{"url": "https://example.test/w/rest.php"}],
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
			                  "required": ["title", "license"],
			                  "properties": {
			                    "title": {"type": "string"},
			                    "source": {"type": "string"},
			                    "license": {
			                      "type": "object",
			                      "required": ["url", "title"],
			                      "description": "Information about the wiki's license",
			                      "properties": {
			                        "title": {"type": "string", "description": "License name based on settings"},
			                        "url": {"type": "string", "description": "License URL based on settings"}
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
			                  "required": ["title"],
			                  "properties": {
			                    "title": {"type": "string"},
			                    "license": {
			                      "type": "object",
			                      "description": "Information about the wiki's license",
			                      "properties": {
			                        "title": {"type": "string", "description": "License name"},
			                        "url": {"type": "string", "description": "License URL"}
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
		var cfg = new Config("test", "test-api", "example.test", "test.client", "test-api",
			List.of(new Config.WikiEntry("EN", "https://example.test")),
			new Config.RestConfig(List.of("default")));
		var model = new RestModelBuilder(cfg, source).build();
		var core = module(model, "");
		var names = core.getModels().stream().map(RestModelClass::getName).collect(Collectors.toSet());
		assertTrue(names.contains("License"), names.toString());
		assertFalse(names.contains("GetFirstResponseLicense"), names.toString());
		assertFalse(names.contains("GetSecondResponseLicense"), names.toString());
		var license = core.getModels().stream()
			.filter(m -> m.getName().equals("License")).findFirst().orElseThrow();
		assertEquals("common", license.getPackageSuffix());
		for(var responseName : List.of("GetFirstResponse", "GetSecondResponse")) {
			var response = core.getModels().stream()
				.filter(m -> m.getName().equals(responseName)).findFirst().orElseThrow();
			var licenseField = response.getFields().stream()
				.filter(f -> f.getRawName().equals("license")).findFirst().orElseThrow();
			assertEquals("License", licenseField.getJavaType());
		}

		var query = new DTOs.GenAPIQuery();
		var namespaces = new LinkedHashMap<Integer, DTOs.GenAPINamespace>();
		var main = new DTOs.GenAPINamespace();
		main.setId(0);
		main.setName("Main");
		namespaces.put(0, main);
		query.setNamespaces(namespaces);
		query.setInterwikimap(new ArrayList<>());
		query.setUsergroups(new ArrayList<>());
		var result = new DTOs.GenAPIResult();
		result.setQuery(query);
		var info = APIInfo.create(cfg.wikis(), List.of(result));
		new ProjectWriter(false).write(cfg, tmp.resolve("client"), "20261210", info, Map.of(), model);
		var pkgDir = tmp.resolve("client/src/main/java/test/client");
		assertTrue(Files.exists(pkgDir.resolve("rest/models/common/License.java")));
		assertFalse(Files.exists(pkgDir.resolve("rest/models/core/GetFirstResponseLicense.java")));
		assertFalse(Files.exists(pkgDir.resolve("rest/models/core/GetSecondResponseLicense.java")));
		var licenseSource = Files.readString(pkgDir.resolve("rest/models/common/License.java"));
		assertTrue(licenseSource.startsWith("package test.client.rest.models.common;"));
		var responseSource = Files.readString(pkgDir.resolve("rest/models/core/GetFirstResponse.java"));
		assertTrue(responseSource.contains("import test.client.rest.models.common.*;"), responseSource);
		assertTrue(responseSource.contains("private License license;"), responseSource);
	}

	@Test
	void collidingDuplicateResponseNamesAreDescriptiveAndReproducible() {
		var spec = """
			{
			  "openapi": "3.0.0",
			  "servers": [{"url": "https://example.test/w/rest.php"}],
			  "paths": {
			    "/alpha": {
			      "get": {
			        "operationId": "getAlpha",
			        "responses": {"200": {"description": "OK", "content": {"application/json": {
			          "schema": {"type": "object", "properties": {"foo": {"type": "string"}}}
			        }}}}
			      }
			    },
			    "/alpha-bare": {
			      "get": {
			        "operationId": "getAlphaBare",
			        "responses": {"200": {"description": "OK", "content": {"application/json": {
			          "schema": {"type": "object", "properties": {"foo": {"type": "string"}}}
			        }}}}
			      }
			    },
			    "/alpha-other": {
			      "get": {
			        "operationId": "getAlphaOther",
			        "responses": {"200": {"description": "OK", "content": {"application/json": {
			          "schema": {"type": "object", "properties": {"bar": {"type": "string"}}}
			        }}}}
			      }
			    },
			    "/alpha-second": {
			      "get": {
			        "operationId": "getAlphaSecond",
			        "responses": {"200": {"description": "OK", "content": {"application/json": {
			          "schema": {"type": "object", "properties": {"bar": {"type": "string"}}}
			        }}}}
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
		var cfg = new Config("test", "test-api", "example.test", "test.client", "test-api",
			List.of(new Config.WikiEntry("EN", "https://example.test")),
			new Config.RestConfig(List.of("default")));
		var names = new RestModelBuilder(cfg, source).build().getModules().getFirst().getModels()
			.stream().map(RestModelClass::getName).collect(Collectors.toSet());
		assertTrue(names.containsAll(Set.of("AlphaResponse", "AlphaOtherResponse")), names.toString());
		assertFalse(names.stream().anyMatch(n -> n.matches(".*\\d+$")), names.toString());
	}

	@Test
	void emptyModelWhenRestDisabled() {
		var cfg = new Config("test", "test-api", "example.test", "test.client", "test-api",
			List.of(new Config.WikiEntry("EN", "https://example.test")));
		assertTrue(new RestModelBuilder(cfg, new RestSource()).build().getModules().isEmpty());
	}
}
