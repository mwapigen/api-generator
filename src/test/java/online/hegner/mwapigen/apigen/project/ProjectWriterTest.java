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

	private Config.WikiEntry pf = new Config.WikiEntry("PF", "https://pathfinderwiki.com");
	private Config.WikiEntry sf = new Config.WikiEntry("SF", "https://starfinderwiki.com");

	private Config cfg = new Config("testwiki", "testwiki-api",
		"online.hegner.mwapigen", "online.hegner.mwapigen.testwiki", "testwiki-api",
		List.of(pf, sf));

	// ---- pure static helpers --------------------------------------------

	@Test
	void substitutesTokens() {
		var out = ProjectWriter.substitute("package {{PACKAGE}}; class Query {}",
			"com.example.client");
		assertEquals("package com.example.client; class Query {}", out);
	}

	@Test
	void formatsJava() {
		var out = ProjectWriter.formatJava("class A {    int x; }");
		assertTrue(out.contains("\t") || !out.contains("    "), "formatted: " + out);
	}

	@Test
	void removesUnusedImports() {
		var out = ProjectWriter.formatJava("""
			package test;
			import java.util.List;
			import java.util.Set;
			class A { List<String> values; }
			""");
		assertTrue(out.contains("import java.util.List;"), out);
		assertFalse(out.contains("import java.util.Set;"), out);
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
		assertFalse(pom.contains("${jspecify.version}"));
		assertTrue(pom.contains("<artifactId>jspecify</artifactId>"),
			"generated code uses JSpecify nullness annotations");
		assertTrue(pom.contains("<maven.compiler.release>21</maven.compiler.release>"));
		assertTrue(pom.contains("<maven.compiler.proc>full</maven.compiler.proc>"));
		assertTrue(pom.contains("<maven.compiler.parameters>true</maven.compiler.parameters>"),
			"Jackson creator parameter names must be enabled");
		assertTrue(pom.contains("<arg>-AskipDefs=.*\\.action\\.parameters\\..*</arg>"),
			"large generated parameter value enums must be skipped by the nullness checker");
		assertTrue(pom.contains("<name>{{GROUP_ID}}:{{ARTIFACT_ID}}</name>"));
		assertTrue(pom.contains("<artifactId>central-publishing-maven-plugin</artifactId>"),
			"release profile must publish to the Sonatype Central Portal");
		assertTrue(pom.contains("<publishingServerId>central</publishingServerId>"));
		assertTrue(pom.contains("<artifactId>maven-gpg-plugin</artifactId>"),
			"Maven Central artifacts must be signed");
		assertTrue(pom.contains("<artifactId>maven-source-plugin</artifactId>"));
		assertTrue(pom.contains("<artifactId>maven-javadoc-plugin</artifactId>"));
	}

	// ---- full project write ----------------------------------------------

	@Test
	void writesApacheLicense(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		var info = APIInfo.create(cfg.wikis(), List.of(siteinfo("pfwiki.com"), siteinfo("sfwiki.com")));
		new ProjectWriter(false).write(cfg, outDir, "20261210", info, new LinkedHashMap<>());

		var generated = Files.readString(outDir.resolve("LICENSE"));
		assertTrue(generated.contains("Apache License\n                           Version 2.0, January 2004"),
			"generated LICENSE must use the Apache 2.0 text");
		assertTrue(generated.contains("http://www.apache.org/licenses/"));
		assertEquals(Files.readString(Path.of("LICENSE")), generated,
			"generated LICENSE must match the repository LICENSE");
	}

	@Test
	void writesGitignore(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		var info = APIInfo.create(cfg.wikis(), List.of(siteinfo("pfwiki.com"), siteinfo("sfwiki.com")));
		new ProjectWriter(false).write(cfg, outDir, "20261210", info, new LinkedHashMap<>());

		var gitignore = Files.readString(outDir.resolve(".gitignore"));
		assertEquals("""
			/target/
			/.settings
			.classpath
			.project
			""", gitignore);
	}

	@Test
	void delombokRemovesLombokFromGeneratedSources(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		var srcRoot = outDir.resolve("src/main/java");
		var pkgDir = srcRoot.resolve("test/sample");
		Files.createDirectories(pkgDir);
		Files.writeString(pkgDir.resolve("package-info.java"), """
			@NullMarked
			package test.sample;

			import org.jspecify.annotations.NullMarked;
			""");
		Files.writeString(pkgDir.resolve("Sample.java"), """
			package test.sample;

			import lombok.Getter;

			public class Sample {
				@Getter private int value;
			}
			""");
		new ProjectWriter().delombok("test.sample", outDir, srcRoot, java.util.Map.of());

		var sample = Files.readString(pkgDir.resolve("Sample.java"));
		assertFalse(sample.contains("lombok"), sample);
		assertTrue(sample.contains("getValue()"), sample);
		assertTrue(Files.exists(srcRoot.resolve("module-info.java")));
	}

	@Test
	void writesChangelog(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		var info = APIInfo.create(cfg.wikis(), List.of(siteinfo("pfwiki.com"), siteinfo("sfwiki.com")));
		new ProjectWriter(false).write(cfg, outDir, "20261210", info, new LinkedHashMap<>());

		var generated = Files.readString(outDir.resolve("CHANGELOG.md"));
		assertTrue(generated.startsWith("# Changelog"),
			"generated CHANGELOG must start with the heading");
		assertTrue(generated.contains("## [" + Config.GENERATOR_VERSION + "]"),
			"CHANGELOG must have a section for the current pom version");
		assertEquals(Files.readString(Path.of("CHANGELOG.md")), generated,
			"generated CHANGELOG must match the repository CHANGELOG");
	}

	@Test
	void writesCompleteProject(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		var info = APIInfo.create(cfg.wikis(), List.of(siteinfo("pfwiki.com"), siteinfo("sfwiki.com")));
		var modules = new LinkedHashMap<String, APIModule>();
		var queryInfo = module("query+info",
			param("prop", GenAPIParameterType.ENUM, List.of("url", "pageid")),
			param("file", GenAPIParameterType.UPLOAD, List.of()));
		var queryInfoPerWiki = new LinkedHashMap<Config.WikiEntry, GenAPIModule>();
		queryInfoPerWiki.put(pf, queryInfo);
		queryInfoPerWiki.put(sf, module("query+info"));
		modules.put("query+info", APIModule.create(queryInfoPerWiki, info));
		var allSites = module("query+all", param("foo", GenAPIParameterType.STRING, List.of()));
		modules.put("query+all", APIModule.create(perWikiBoth(allSites), info));

		new ProjectWriter(false).write(cfg, outDir, "20261210", info, modules);

		var pkgDir = outDir.resolve("src/main/java/online/hegner/mwapigen/testwiki");
		// pom
		var pom = Files.readString(outDir.resolve("pom.xml"));
		assertTrue(pom.contains("<groupId>online.hegner.mwapigen</groupId>"));
		assertTrue(pom.contains("<artifactId>testwiki-api</artifactId>"));
		assertTrue(pom.contains("<version>" + Config.GENERATOR_VERSION + ".20261210</version>"));
		assertTrue(pom.contains("<name>online.hegner.mwapigen:testwiki-api</name>"));
		assertTrue(pom.contains("<deploymentName>testwiki-api-"
			+ Config.GENERATOR_VERSION + ".20261210</deploymentName>"));
		assertFalse(pom.contains("{{"));
		var workflow = Files.readString(outDir.resolve(".github/workflows/publish.yml"));
		assertTrue(workflow.contains("branches: [main]"), "publish workflow must run on main");
		assertTrue(workflow.contains("if: github.ref == 'refs/heads/main'"),
			"manual publish runs must be restricted to main");
		assertTrue(workflow.contains("secrets.SONARTYPE_DEPLOY_SECRET"),
			"publish workflow must read Sonatype credentials from the repo secret");
		assertTrue(workflow.contains("secrets.GPG_PRIVATE_KEY")
			&& workflow.contains("secrets.GPG_PASSPHRASE"),
			"publish workflow must use the permanent GPG signing key secrets");
		assertTrue(workflow.contains("MAVEN_GPG_PASSPHRASE"),
			"publish workflow must pass the GPG passphrase to Maven");
		assertTrue(workflow.contains("mvn -B -Pnullness,release clean deploy"),
			"publish workflow must compile, test and deploy with nullness checks");
		assertFalse(workflow.contains("--quick-generate-key"),
			"publish workflow must not generate an ephemeral signing key");
		assertFalse(workflow.contains("pull_request"));
		var regenerate = Files.readString(outDir.resolve(".github/workflows/regenerate.yml"));
		assertTrue(regenerate.contains("cron:"), "regenerate workflow must run on a schedule");
		assertTrue(regenerate.contains("workflow_dispatch:"),
			"regenerate workflow must be manually triggerable");
		assertTrue(regenerate.contains("repository: mwapigen/api-generator"),
			"regenerate workflow must pull the latest generator");
		assertTrue(regenerate.contains("--config config.yaml"),
			"regenerate workflow must use the client repository's own config");
		assertTrue(regenerate.contains("contents: write"),
			"regenerate workflow must be allowed to push with GITHUB_TOKEN");
		assertTrue(regenerate.contains("actions: write"),
			"regenerate workflow must be allowed to dispatch publish");
		assertFalse(regenerate.contains("DEPLOY_KEY"),
			"regenerate workflow must not require a deploy key");
		assertFalse(regenerate.contains("--cache-dir"),
			"regenerate workflow must not cache API responses so upstream changes are detected");
		assertTrue(regenerate.contains("gh workflow run publish.yml --ref main"),
			"regenerate workflow must trigger publish since GITHUB_TOKEN pushes do not");
		assertTrue(regenerate.contains("--exclude=config.yaml"),
			"regeneration must preserve the client-owned config file");
		assertTrue(regenerate.contains("mvn -B -f \"$RUNNER_TEMP/generated/pom.xml\" clean test"),
			"regenerate workflow must compile and test before pushing");
		assertTrue(regenerate.contains("git push --follow-tags origin HEAD:main"),
			"regenerate workflow must push new client versions to main");
		// runtime classes: substituted, not formatted
		var client = Files.readString(pkgDir.resolve("MediaWikiClient.java"));
		assertTrue(client.startsWith("package online.hegner.mwapigen.testwiki;"));
		assertFalse(client.contains("{{"));
		var executor = Files.readString(pkgDir.resolve("action/ActionExecutor.java"));
		assertTrue(executor.contains("transport.execute"),
			"executors must delegate retries to the pluggable strategy");
		assertTrue(executor.contains("PageCache pageCache"),
			"executors must accept a configurable page cache");
		// the non-smwbrowse runtime templates at their expected locations
		for (var rel : List.of("MediaWikiClient.java",
			"action/ActionClient.java", "action/ActionExecutor.java",
			"action/common/ActionExceptions.java", "action/common/JsonMerge.java",
			"action/common/Module.java", "action/common/Submodule.java",
			"action/common/TokenModule.java",
			"action/responses/Category.java", "action/responses/ContinuableResponse.java",
			"action/responses/DeleteResponse.java", "action/responses/EditResponse.java",
			"action/responses/ImageInfo.java", "action/responses/LogEvent.java",
			"action/responses/Page.java", "action/responses/ParseResponse.java",
			"action/responses/Protection.java", "action/responses/QueryResponse.java",
			"action/responses/RecentChange.java", "action/responses/Revision.java",
			"action/responses/UploadResponse.java", "action/responses/User.java",
			"action/responses/UserrightsResponse.java", "action/responses/WrappedResponse.java",
			"common/AnyJson.java", "common/ApiMessage.java", "common/ApiResponse.java",
			"common/Exceptions.java", "common/HttpTransport.java",
			"common/Retry.java", "common/RetryStrategy.java",
			"common/pageref/MWTitle.java",
			"common/pageref/MWTitleLike.java",
			"common/pageref/PageCache.java",
			"common/pageref/PageId.java", "common/pageref/PageIdImpl.java",
			"common/pageref/PageIdResolver.java", "common/pageref/PageRef.java",
			"common/pageref/PageRefFull.java",
			"common/pageref/PageRefFullImpl.java", "common/pageref/MWRef.java",
			"common/pageref/PageTitle.java",
			"common/pageref/PageTitleImpl.java",
			"rest/RestAction.java", "rest/RestClient.java",
			"rest/RestException.java", "rest/RestExecutor.java",
			"rest/RestRequestContext.java", "rest/RestResponseContext.java",
			"rest/RestUnsupportedOperationException.java", "rest/RestUri.java"))
			assertTrue(Files.exists(pkgDir.resolve(rel)), "missing runtime file " + rel);
		var pageRef = Files.readString(pkgDir.resolve("common/pageref/PageRef.java"));
		assertTrue(pageRef.startsWith("package online.hegner.mwapigen.testwiki.common.pageref;"));
		assertFalse(pageRef.contains("{{"));
		// generated enums and modules
		assertEquals("package online.hegner.mwapigen.testwiki;",
			Files.readString(pkgDir.resolve("Site.java")).lines().findFirst().orElse(""));
		assertTrue(Files.readString(pkgDir.resolve("common/NS.java"))
			.startsWith("package online.hegner.mwapigen.testwiki.common;"));
		assertTrue(Files.exists(pkgDir.resolve("common/Interwiki.java")));
		assertTrue(Files.exists(pkgDir.resolve("common/UserGroup.java")));
		var module = Files.readString(pkgDir.resolve("action/modules/QueryInfo.java"));
		assertTrue(module.startsWith("package online.hegner.mwapigen.testwiki.action.modules;"));
		assertFalse(module.contains("{{"));
		assertTrue(module.contains("public Module.Builder builder()"),
			"builder() must not expose the private Builder implementation type:\n" + module);
		assertTrue(module.contains("ctx.checkSupported(\"file\", Site.PF)"),
			"selected parameters must be validated against the site:\n" + module);
		assertTrue(module.contains("var __supported = __value_prop.getSupportedSites();")
			&& module.contains("ctx.checkSupported(\"prop\", __supported)"),
			"selected enum values must be validated against the site:\n" + module);
		assertTrue(module.contains("ctx.addFileParameter(\"file\""),
			"binary upload parameters must use multipart form data");
		var allSitesModule = Files.readString(pkgDir.resolve("action/modules/QueryAll.java"));
		assertFalse(allSitesModule.contains("checkSupported"),
			"parameters supported on every module site must not emit checkSupported calls");
		// enum parameter of the module
		var enumSrc = Files.readString(pkgDir.resolve("action/parameters/QueryInfoProp.java"));
		assertTrue(enumSrc.startsWith("package online.hegner.mwapigen.testwiki.action.parameters;"));
		// README
		var readme = Files.readString(outDir.resolve("README.md"));
		assertTrue(readme.startsWith("# testwiki MediaWiki API Client"),
			"README must start with the heading (leading newline stripped)");
		assertTrue(readme.contains("online.hegner.mwapigen:testwiki-api:"));
		assertTrue(readme.contains("| PF | https://pathfinderwiki.com |"));
		assertTrue(readme.contains("new MediaWikiClient(Site.PF, accessToken)"));
		assertFalse(readme.contains("new MediaWikiClient(Site.PF, \"MyBot\""));
		assertTrue(readme.contains("UnsupportedModuleException"));
		assertTrue(Files.exists(outDir.resolve("lombok.config")));
		assertTrue(Files.exists(outDir.resolve(".gitignore")));
		var moduleInfo = Files.readString(outDir.resolve("src/main/java/module-info.java"));
		assertTrue(moduleInfo.startsWith("/**"),
			"generated module descriptor must have javadoc:\n" + moduleInfo);
		assertTrue(moduleInfo.contains("module online.hegner.mwapigen.testwiki {"),
			"generated project must declare a named module:\n" + moduleInfo);
		assertTrue(moduleInfo.contains("exports online.hegner.mwapigen.testwiki;"), moduleInfo);
		assertTrue(moduleInfo.contains("exports online.hegner.mwapigen.testwiki.common;"), moduleInfo);
		assertTrue(moduleInfo.contains("exports online.hegner.mwapigen.testwiki.action.parameters;"),
			moduleInfo);
		var compactModuleInfo = moduleInfo.replaceAll("\\s+", " ");
		assertTrue(compactModuleInfo.contains(
			"opens online.hegner.mwapigen.testwiki.common.pageref to tools.jackson.databind;"),
			moduleInfo);
		assertTrue(compactModuleInfo.contains(
			"opens online.hegner.mwapigen.testwiki.action.parameters to tools.jackson.databind;"),
			moduleInfo);
		assertTrue(moduleInfo.contains(
			"requires transitive org.apache.httpcomponents.client5.httpclient5;"), moduleInfo);
		assertTrue(moduleInfo.contains(
			"requires transitive org.apache.httpcomponents.core5.httpcore5;"), moduleInfo);
		assertTrue(Files.exists(pkgDir.resolve("package-info.java")));
		var pkgInfo = Files.readString(pkgDir.resolve("package-info.java"));
		assertTrue(pkgInfo.startsWith("/**"),
			"generated package descriptor must have javadoc:\n" + pkgInfo);
		assertTrue(Files.exists(pkgDir.resolve("common/package-info.java")));
		assertTrue(Files.exists(pkgDir.resolve("common/pageref/package-info.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/package-info.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/common/package-info.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/responses/package-info.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/modules/package-info.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/parameters/package-info.java")));
		assertTrue(Files.exists(pkgDir.resolve("rest/package-info.java")));
		// smwbrowse is not available, so its runtime classes are omitted
		assertFalse(Files.exists(pkgDir.resolve("action/responses/SmwbrowseResponse.java")));
		assertFalse(Files.exists(pkgDir.resolve("action/responses/SMWPropertyType.java")));
		assertFalse(Files.exists(pkgDir.resolve("common/WikiDate.java")));
		// total file count: 51 runtime + module-info + Site + 3 siteinfo enums
		// + 2 modules + its param enum + 9 package-info files
		assertEquals(68, countFiles(outDir, "src/main/java"));
	}

	@Test
	void writesSmwbrowseRuntimeOnlyWhenModuleExists(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		var info = APIInfo.create(cfg.wikis(), List.of(siteinfo("pfwiki.com"), siteinfo("sfwiki.com")));
		var modules = new LinkedHashMap<String, APIModule>();
		var smwbrowse = module("smwbrowse",
			param("browse", GenAPIParameterType.ENUM, List.of("subject")),
			param("params", GenAPIParameterType.STRING, List.of()));
		smwbrowse.setSource("SemanticMediaWiki");
		smwbrowse.setSourcename("Semantic Media Wiki");
		modules.put("smwbrowse", APIModule.create(perWikiBoth(smwbrowse), info));

		new ProjectWriter(false).write(cfg, outDir, "20261210", info, modules);

		var pkgDir = outDir.resolve("src/main/java/online/hegner/mwapigen/testwiki");
		assertTrue(Files.exists(pkgDir.resolve("action/responses/SmwbrowseResponse.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/responses/SMWDataItem.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/responses/SMWGeoCoord.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/responses/SMWPropertyData.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/responses/SMWPropertyType.java")));
		assertTrue(Files.exists(pkgDir.resolve("action/responses/SMWSubject.java")));
		assertTrue(Files.exists(pkgDir.resolve("common/WikiDate.java")));
		var generated = Files.readString(pkgDir.resolve("action/modules/Smwbrowse.java"));
		assertTrue(generated.contains("implements Module<SmwbrowseResponse>"), generated);
		assertTrue(generated.contains("public String responseKey()"), generated);
		assertTrue(generated.contains("Extension: Semantic Media Wiki 7.4.1"), generated);
		var readme = Files.readString(outDir.resolve("README.md"));
		assertTrue(readme.contains("| MediaWiki version |"), readme);
		assertTrue(readme.contains("| PF | https://pathfinderwiki.com | 1.43.13 |"), readme);
		assertTrue(readme.contains("## Extensions"), readme);
		assertTrue(readme.contains("| SemanticMediaWiki | 7.4.1 |"), readme);
	}

	@Test
	void preservesConfigInNonGitDirectory(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		Files.createDirectories(outDir);
		Files.writeString(outDir.resolve("config.yaml"), "name: testwiki\n");
		Files.writeString(outDir.resolve("stale.txt"), "remove me");
		var info = APIInfo.create(cfg.wikis(),
			List.of(siteinfo("pfwiki.com"), siteinfo("sfwiki.com")));
		new ProjectWriter(false).write(cfg, outDir, "20261210", info, new LinkedHashMap<>());
		assertEquals("name: testwiki\n", Files.readString(outDir.resolve("config.yaml")));
		assertFalse(Files.exists(outDir.resolve("stale.txt")), "other stale files are still removed");
		assertTrue(Files.exists(outDir.resolve("pom.xml")));
	}

	@Test
	void removesTrackedFilesPreservingGitAndIgnored(@TempDir Path tmp) throws Exception {
		var outDir = tmp.resolve("client");
		Files.createDirectories(outDir);
		new ProcessBuilder("git", "init", "-b", "main", outDir.toString())
			.redirectOutput(ProcessBuilder.Redirect.DISCARD)
			.redirectError(ProcessBuilder.Redirect.DISCARD)
			.start().waitFor();
		new ProcessBuilder("git", "-C", outDir.toString(), "config", "user.name", "Test")
			.redirectOutput(ProcessBuilder.Redirect.DISCARD)
			.redirectError(ProcessBuilder.Redirect.DISCARD)
			.start().waitFor();
		new ProcessBuilder("git", "-C", outDir.toString(), "config", "user.email", "test@example.com")
			.redirectOutput(ProcessBuilder.Redirect.DISCARD)
			.redirectError(ProcessBuilder.Redirect.DISCARD)
			.start().waitFor();

		Files.writeString(outDir.resolve(".gitignore"), "/target/\n/.settings\n.classpath\n.project\n*.ignored\n");
		Files.writeString(outDir.resolve("config.yaml"), "name: testwiki\n");
		Files.writeString(outDir.resolve("old-tracked.txt"), "delete me\n");
		new ProcessBuilder("git", "-C", outDir.toString(), "add", ".gitignore", "config.yaml", "old-tracked.txt")
			.redirectOutput(ProcessBuilder.Redirect.DISCARD)
			.redirectError(ProcessBuilder.Redirect.DISCARD)
			.start().waitFor();
		new ProcessBuilder("git", "-C", outDir.toString(), "commit", "-m", "init")
			.redirectOutput(ProcessBuilder.Redirect.DISCARD)
			.redirectError(ProcessBuilder.Redirect.DISCARD)
			.start().waitFor();

		var settings = outDir.resolve(".settings");
		Files.createDirectories(settings);
		Files.writeString(settings.resolve("prefs"), "keep\n");
		Files.writeString(outDir.resolve(".classpath"), "keep\n");
		Files.writeString(outDir.resolve(".project"), "keep\n");
		Files.writeString(outDir.resolve("custom.ignored"), "keep\n");
		var targetDir = outDir.resolve("target");
		Files.createDirectories(targetDir);
		Files.writeString(targetDir.resolve("build.artifact"), "keep\n");

		var info = APIInfo.create(cfg.wikis(), List.of(siteinfo("pfwiki.com"), siteinfo("sfwiki.com")));
		new ProjectWriter(false).write(cfg, outDir, "20261210", info, new LinkedHashMap<>());

		assertTrue(Files.isDirectory(outDir.resolve(".git")), ".git must be preserved");
		assertEquals("name: testwiki\n", Files.readString(outDir.resolve("config.yaml")));
		assertFalse(Files.exists(outDir.resolve("old-tracked.txt")), "tracked file should be deleted");
		assertTrue(Files.exists(settings.resolve("prefs")), ".settings must be preserved");
		assertTrue(Files.exists(outDir.resolve(".classpath")), ".classpath must be preserved");
		assertTrue(Files.exists(outDir.resolve(".project")), ".project must be preserved");
		assertTrue(Files.exists(outDir.resolve("custom.ignored")), "git-ignored file must be preserved");
		assertTrue(Files.exists(targetDir.resolve("build.artifact")), "target/ must be preserved");
		assertTrue(Files.exists(outDir.resolve("pom.xml")));
	}

	@Test
	void namespaceAliasesUseFunctions(@TempDir Path tmp) throws IOException {
		var outDir = tmp.resolve("client");
		var info = APIInfo.create(cfg.wikis(),
			List.of(siteinfo("pfwiki.com", "Project"), siteinfo("sfwiki.com", "Wikipedia")));
		new ProjectWriter(false).write(cfg, outDir, "20261210", info, new LinkedHashMap<>());

		var ns = Files.readString(outDir.resolve(
			"src/main/java/online/hegner/mwapigen/testwiki/common/NS.java"));
		assertTrue(ns.contains("Function<Site, String>"),
			"namespace aliases should use Function<Site, String>");
		assertTrue(ns.contains("Site::getProjectNamespace"),
			"project namespace alias should use a method reference");
		var site = Files.readString(outDir.resolve(
			"src/main/java/online/hegner/mwapigen/testwiki/Site.java"));
		assertTrue(site.contains("\"Project\""), site);
		assertTrue(site.contains("\"Project talk\""), site);
	}

	// ---- helpers ---------------------------------------------------------

	private long countFiles(Path root, String subdir) throws IOException {
		try (var walk = Files.walk(root.resolve(subdir))) {
			return walk.filter(Files::isRegularFile).count();
		}
	}

	private DTOs.GenAPIResult siteinfo(String host) {
		return siteinfo(host, "Project");
	}

	private DTOs.GenAPIResult siteinfo(String host, String projectName) {
		var res = new DTOs.GenAPIResult();
		var q = new DTOs.GenAPIQuery();
		var namespaces = new LinkedHashMap<Integer, DTOs.GenAPINamespace>();
		var main = new DTOs.GenAPINamespace();
		main.setId(0);
		main.setName("Main");
		namespaces.put(0, main);
		var project = new DTOs.GenAPINamespace();
		project.setId(4);
		project.setName(projectName);
		project.setCanonical("Project");
		namespaces.put(4, project);
		q.setNamespaces(namespaces);
		var iw = new DTOs.GenAPIInterwiki();
		iw.setPrefix("pfw");
		iw.setUrl("https://" + host + "/wiki/$1");
		q.setInterwikimap(List.of(iw));
		q.setUsergroups(List.of());
		var general = new DTOs.GenAPIQuery.GenAPIGeneral();
		general.setGenerator("MediaWiki 1.43.13");
		q.setGeneral(general);
		var smw = new DTOs.GenAPIQuery.GenAPIExtension();
		smw.setName("SemanticMediaWiki");
		smw.setVersion("7.4.1");
		smw.setType("semantic");
		q.setExtensions(List.of(smw));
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

	private java.util.Map<Config.WikiEntry, GenAPIModule> perWiki(GenAPIModule m) {
		var map = new LinkedHashMap<Config.WikiEntry, GenAPIModule>();
		map.put(pf, m);
		return map;
	}

	private java.util.Map<Config.WikiEntry, GenAPIModule> perWikiBoth(GenAPIModule m) {
		var map = new LinkedHashMap<Config.WikiEntry, GenAPIModule>();
		map.put(pf, m);
		map.put(sf, m);
		return map;
	}
}
