package online.hegner.mwapigen.apigen.project;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.model.APIModule;
import online.hegner.mwapigen.apigen.model.APIInfo;
import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIModule;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIParameter;
import online.hegner.mwapigen.apigen.fetch.DTOs.GenAPIParameter.GenAPIParameterType;

class ProjectWriterTest {

	private Config.WikiEntry pf = new Config.WikiEntry("PF", "https://pathfinderwiki.com/w/api.php");
	private Config.WikiEntry sf = new Config.WikiEntry("SF", "https://starfinderwiki.com/w/api.php");

	private Config cfg = new Config("testwiki", "testwiki-api",
		"online.hegner.mwapigen", "online.hegner.mwapigen.testwiki", "MW", "testwiki-api",
		List.of(pf, sf));

	// ---- pure static helpers --------------------------------------------

	@Test
	void substitutesTokens() {
		var out = ProjectWriter.substitute("package {{PACKAGE}}; class {{PREFIX}}Query {}",
			"com.example.client", "MW");
		assertEquals("package com.example.client; class MWQuery {}", out);
	}

	@Test
	void formatsJava() {
		var out = ProjectWriter.formatJava("class A {    int x; }");
		assertTrue(out.contains("\t") || !out.contains("    "), "formatted: " + out);
	}

	@Test
	void formatJavaPassthroughOnInvalidSource() {
		var broken = "class { this is not java";
		assertEquals(broken, ProjectWriter.formatJava(broken));
	}

	// ---- pom template on the classpath ----------------------------------

	@Test
	void pomTemplateIsFilteredAndTokenized() throws IOException {
		// in unit tests target/classes IS the classpath, so this reads the
		// Maven-filtered resource: ${...} versions resolved, {{...}} intact
		String pom;
		try (var in = ProjectWriter.class.getResourceAsStream("/templates/pom.xml.tpl")) {
			assertNotNull(in, "pom.xml.tpl must be on the classpath");
			pom = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		}
		// runtime tokens survive filtering
		assertTrue(pom.contains("{{GROUP_ID}}"), "GROUP_ID token must survive filtering");
		assertTrue(pom.contains("{{ARTIFACT_ID}}"));
		assertTrue(pom.contains("{{VERSION}}"));
		// build-time filtering resolved the dependency versions
		assertFalse(pom.contains("${jackson.version}"),
			"jackson version must be resolved by generator-build-time filtering");
		assertFalse(pom.contains("${httpclient.version}"));
		assertFalse(pom.contains("${lombok.version}"));
		assertFalse(pom.contains("${commons-lang3.version}"));
		assertFalse(pom.contains("${slf4j.version}"));
		assertTrue(pom.contains("<maven.compiler.release>21</maven.compiler.release>"));
		assertTrue(pom.contains("<maven.compiler.proc>full</maven.compiler.proc>"));
	}

	// ---- full project write ----------------------------------------------

	@Test
	void writesCompleteProject(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		var info = APIInfo.create(cfg.wikis(), List.of(siteinfo("pfwiki.com"), siteinfo("sfwiki.com")));
		var modules = new LinkedHashMap<String, APIModule>();
		modules.put("query+info", APIModule.create("MW",
			perWiki(module("query+info", param("prop", GenAPIParameterType.ENUM, List.of("url", "pageid")))),
			info));

		new ProjectWriter().write(cfg, outDir, "20261210", info, modules);

		var pkgDir = outDir.resolve("src/main/java/online/hegner/mwapigen/testwiki");
		// pom
		var pom = Files.readString(outDir.resolve("pom.xml"));
		assertTrue(pom.contains("<groupId>online.hegner.mwapigen</groupId>"));
		assertTrue(pom.contains("<artifactId>testwiki-api</artifactId>"));
		assertTrue(pom.contains("<version>" + Config.GENERATOR_VERSION + ".20261210</version>"));
		assertFalse(pom.contains("{{"));
		// runtime classes: substituted, not formatted
		var client = Files.readString(pkgDir.resolve("MWMediaWikiClient.java"));
		assertTrue(client.startsWith("package online.hegner.mwapigen.testwiki;"));
		assertFalse(client.contains("{{"));
		// all 19 runtime templates at their expected locations
		for (var rel : List.of("MWApiExecutor.java", "MWMediaWikiClient.java",
			"common/MWExceptions.java", "common/MWModule.java",
			"common/MWSubmodule.java", "common/MWTokenModule.java",
			"common/MWAnyJson.java", "common/MWContainsPageRef.java",
			"common/MWPageRef.java", "common/MWPageTitle.java", "common/MWRetry.java",
			"responses/MWWrappedResponse.java", "responses/MWDeleteResponse.java",
			"responses/MWEditResponse.java", "responses/MWIResponse.java",
			"responses/MWParseResponse.java", "responses/MWQueryResponse.java",
			"responses/MWUploadResponse.java", "responses/MWUserrightsResponse.java"))
			assertTrue(Files.exists(pkgDir.resolve(rel)), "missing runtime file " + rel);
		var pageRef = Files.readString(pkgDir.resolve("common/MWPageRef.java"));
		assertTrue(pageRef.startsWith("package online.hegner.mwapigen.testwiki.common;"));
		assertFalse(pageRef.contains("{{"));
		// generated enums and modules
		assertEquals("package online.hegner.mwapigen.testwiki;",
			Files.readString(pkgDir.resolve("MWSite.java")).lines().findFirst().orElse(""));
		assertTrue(Files.readString(pkgDir.resolve("common/MWNS.java"))
			.startsWith("package online.hegner.mwapigen.testwiki.common;"));
		assertTrue(Files.exists(pkgDir.resolve("common/MWInterwiki.java")));
		assertTrue(Files.exists(pkgDir.resolve("common/MWUserGroup.java")));
		var module = Files.readString(pkgDir.resolve("modules/MWQueryInfo.java"));
		assertTrue(module.startsWith("package online.hegner.mwapigen.testwiki.modules;"));
		assertFalse(module.contains("{{"));
		// enum parameter of the module
		var enumSrc = Files.readString(pkgDir.resolve("parameters/MWQueryInfoProp.java"));
		assertTrue(enumSrc.startsWith("package online.hegner.mwapigen.testwiki.parameters;"));
		// README
		var readme = Files.readString(outDir.resolve("README.md"));
		assertTrue(readme.startsWith("# testwiki MediaWiki API Client"),
			"README must start with the heading (leading newline stripped)");
		assertTrue(readme.contains("online.hegner.mwapigen:testwiki-api:"));
		assertTrue(readme.contains("| PF | https://pathfinderwiki.com/w/api.php |"));
		assertTrue(readme.contains("new MWMediaWikiClient(MWSite.PF, \"MyBot\", accessToken)"));
		assertTrue(readme.contains("UnsupportedModuleException"));
		// total file count: 19 runtime + Site + 3 siteinfo enums + module + its param enum
		assertEquals(25, countFiles(outDir, "src/main/java"));
	}

	// ---- helpers ---------------------------------------------------------

	private long countFiles(Path root, String subdir) throws IOException {
		try (var walk = Files.walk(root.resolve(subdir))) {
			return walk.filter(Files::isRegularFile).count();
		}
	}

	private DTOs.GenAPIResult siteinfo(String host) {
		var res = new DTOs.GenAPIResult();
		var q = new DTOs.GenAPIQuery();
		var ns = new DTOs.GenAPINamespace();
		ns.setId(0);
		ns.setName("Main");
		q.setNamespaces(new LinkedHashMap<>(java.util.Map.of(0, ns)));
		var iw = new DTOs.GenAPIInterwiki();
		iw.setPrefix("pfw");
		iw.setUrl("https://" + host + "/wiki/$1");
		q.setInterwikimap(List.of(iw));
		q.setUsergroups(List.of());
		res.setQuery(q);
		return res;
	}

	private GenAPIParameter param(String name, GenAPIParameterType type, List<String> enumValues) {
		var p = new GenAPIParameter();
		p.setName(name);
		p.setEnumValues(enumValues);
		switch (type) {
			case ENUM -> p.setType(tools.jackson.databind.node.JsonNodeFactory.instance.arrayNode()
				.addAll(enumValues.stream().map(v -> tools.jackson.databind.node.JsonNodeFactory.instance.textNode(v))
					.collect(java.util.stream.Collectors.toList())));
			case STRING -> p.setType(tools.jackson.databind.node.JsonNodeFactory.instance.textNode("string"));
			default -> p.setType(tools.jackson.databind.node.JsonNodeFactory.instance.textNode(type.getJsonValue()));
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

	private java.util.Map<Config.WikiEntry, GenAPIModule> perWiki(GenAPIModule m) {
		var map = new LinkedHashMap<Config.WikiEntry, GenAPIModule>();
		map.put(pf, m);
		return map;
	}
}
