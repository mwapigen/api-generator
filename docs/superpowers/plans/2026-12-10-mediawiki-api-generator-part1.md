# MediaWiki API Generator Implementation Plan — Part 1 (Generator core)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build `online.hegner.mwapigen:api-generator` — a Java 21 CLI tool that reads a YAML config naming any set of MediaWiki wikis and emits a complete, compilable Maven client-library project for them.

**Architecture:** Single Maven module. The generator fetches `siteinfo` + `paraminfo` from every configured wiki, merges them into an in-memory model with per-wiki support sets, renders module/enum classes via Rocker templates + google-java-format, and writes a full Maven project whose runtime (executor, model, responses) is copied from tokenized static templates. Spec: `docs/superpowers/specs/2026-12-10-mediawiki-api-generator-design.md`.

**Tech Stack:** Java 21 (release flag; the local JDK 25 works), Maven, Rocker 2.4.0, google-java-format, Jackson 3 (`tools.jackson.*`), Apache HttpClient 5, Lombok, picocli, JUnit 5.

## Global Constraints

- Generator coordinates: `online.hegner.mwapigen:api-generator`, Java 21 (`maven.compiler.release=21`).
- Generated client: groupId default `online.hegner.mwapigen`, artifactId from config, version `<generatorVersion>.<yyyyMMdd>`.
- Class prefix default `AAPI` applies to module classes (`AAPIQuery`) and parameter enums (`AAPIQueryProp`). Runtime classes keep fixed names (`MWApi`, `Wiki`, `NS`, `Interwiki`, `UserGroup`, `PageRef`, `PageTitle`); the executor class is named exactly the prefix (default `AAPI`). This matches bots-parent's shape and the approved spec.
- Inspiration sources at `../bots-parent/bots/src/main/java/io/github/pfwikis/bots/` (readable from this repo; port from these).
- Determinism: no timestamps in output, all ordering sorted; only the version string varies.
- This repo is NOT a git repo yet — Task 1 initializes it. Every task ends with a commit.
- Tests: `mvn test` per task. Acceptance (final task of Part 2): generate both configs and compile the outputs.
- The `anti-protection` header from bots-parent is NOT ported. No `SimpleCache`/`WikiAPI`/SMW-specific code. `Retry` is ported as a simplified static-template class.
- Package layout: generator code in `online.hegner.mwapigen.apigen`, generated client code in `online.hegner.mwapigen.<name>` (config `package`).

---

### Task 1: Repo init + Maven skeleton + CI + dependabot

**Files:**
- Create: `pom.xml`, `.gitignore`, `.github/workflows/ci.yml`, `.github/dependabot.yml`, `README.md`

**Interfaces:**
- Produces: empty compiling Maven project others build on.

- [ ] **Step 1: Init git + create .gitignore**

```bash
cd /mnt/c/Users/manuel.hegner/workspace-priv/mediawiki-api-generator
git init
```

`.gitignore`:
```
target/
output/
.idea/
*.iml
.classpath
.project
.settings/
```

- [ ] **Step 2: Create pom.xml**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
	xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
	xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
	<modelVersion>4.0.0</modelVersion>
	<groupId>online.hegner.mwapigen</groupId>
	<artifactId>api-generator</artifactId>
	<version>1.0.0</version>
	<packaging>jar</packaging>

	<properties>
		<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
		<maven.compiler.release>21</maven.compiler.release>
		<!-- versions referenced by the generated-pom template via resource filtering -->
		<jackson.version>3.0.3</jackson.version>
		<httpclient.version>5.5</httpclient.version>
		<lombok.version>1.18.42</lombok.version>
		<commons-lang3.version>3.19.0</commons-lang3.version>
		<slf4j.version>2.1.0-alpha1</slf4j.version>
		<generator.version>${project.version}</generator.version>
	</properties>

	<dependencies>
		<dependency>
			<groupId>tools.jackson.core</groupId>
			<artifactId>jackson-databind</artifactId>
			<version>${jackson.version}</version>
		</dependency>
		<dependency>
			<groupId>tools.jackson.dataformat</groupId>
			<artifactId>jackson-dataformat-yaml</artifactId>
			<version>${jackson.version}</version>
		</dependency>
		<dependency>
			<groupId>org.apache.httpcomponents.client5</groupId>
			<artifactId>httpclient5</artifactId>
			<version>${httpclient.version}</version>
		</dependency>
		<dependency>
			<groupId>org.projectlombok</groupId>
			<artifactId>lombok</artifactId>
			<version>${lombok.version}</version>
			<scope>provided</scope>
		</dependency>
		<dependency>
			<groupId>info.picocli</groupId>
			<artifactId>picocli</artifactId>
			<version>4.7.7</version>
		</dependency>
		<dependency>
			<groupId>com.fizzed</groupId>
			<artifactId>rocker-runtime</artifactId>
			<version>2.4.0</version>
		</dependency>
		<dependency>
			<groupId>com.google.googlejavaformat</groupId>
			<artifactId>google-java-format</artifactId>
			<version>1.28.0</version>
		</dependency>
		<dependency>
			<groupId>com.google.guava</groupId>
			<artifactId>guava</artifactId>
			<version>33.5.0-jre</version>
		</dependency>
		<dependency>
			<groupId>org.slf4j</groupId>
			<artifactId>slf4j-simple</artifactId>
			<version>${slf4j.version}</version>
		</dependency>
		<dependency>
			<groupId>commons-io</groupId>
			<artifactId>commons-io</artifactId>
			<version>2.20.0</version>
		</dependency>
		<dependency>
			<groupId>org.junit.jupiter</groupId>
			<artifactId>junit-jupiter</artifactId>
			<version>5.13.4</version>
			<scope>test</scope>
		</dependency>
	</dependencies>

	<build>
		<resources>
			<resource>
				<directory>src/main/resources</directory>
				<filtering>true</filtering>
			</resource>
		</resources>
		<plugins>
			<plugin>
				<groupId>com.fizzed</groupId>
				<artifactId>rocker-maven-plugin</artifactId>
				<version>2.4.0</version>
				<executions>
					<execution>
						<id>generate-rocker-templates</id>
						<phase>generate-sources</phase>
						<goals><goal>generate</goal></goals>
						<configuration>
							<outputDirectory>${project.build.directory}/generated-sources/rocker</outputDirectory>
							<markAsGenerated>true</markAsGenerated>
							<javaVersion>${maven.compiler.release}</javaVersion>
						</configuration>
					</execution>
				</executions>
			</plugin>
			<plugin>
				<groupId>org.apache.maven.plugins</groupId>
				<artifactId>maven-compiler-plugin</artifactId>
				<version>3.14.0</version>
				<configuration>
					<parameters>true</parameters>
					<annotationProcessorPaths>
						<path>
							<groupId>org.projectlombok</groupId>
							<artifactId>lombok</artifactId>
							<version>${lombok.version}</version>
						</path>
					</annotationProcessorPaths>
				</configuration>
			</plugin>
			<plugin>
				<artifactId>maven-surefire-plugin</artifactId>
				<version>3.5.3</version>
			</plugin>
			<plugin>
				<groupId>org.apache.maven.plugins</groupId>
				<artifactId>maven-shade-plugin</artifactId>
				<version>3.6.1</version>
				<executions>
					<execution>
						<phase>package</phase>
						<goals><goal>shade</goal></goals>
						<configuration>
							<transformers>
								<transformer implementation="org.apache.maven.plugins.shade.resource.ManifestResourceTransformer">
									<mainClass>online.hegner.mwapigen.apigen.Main</mainClass>
								</transformer>
							</transformers>
						</configuration>
					</execution>
				</executions>
			</plugin>
		</plugins>
	</build>
</project>
```

Note: if a version above does not resolve, run `mvn dependency:resolve` and pick the newest release below it; record the change in the commit message.

- [ ] **Step 3: Create `.github/workflows/ci.yml`**

```yaml
name: CI
on:
  push:
    branches: [main]
  pull_request:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 21
          cache: maven
      - run: mvn -B verify
```

- [ ] **Step 4: Create `.github/dependabot.yml`**

```yaml
version: 2
updates:
  - package-ecosystem: maven
    directory: /
    schedule:
      interval: daily
```

- [ ] **Step 5: Create stub `README.md`**

```markdown
# api-generator

Generates standalone Maven client libraries for MediaWiki APIs. See
`docs/superpowers/specs/2026-12-10-mediawiki-api-generator-design.md`.
```

- [ ] **Step 6: Verify build**

Run: `mvn -B verify`
Expected: `BUILD SUCCESS` (no sources yet, tests skipped).

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "chore: maven skeleton, CI, dependabot"
```

---

### Task 2: Config model + YAML loading + validation (TDD)

**Files:**
- Create: `src/main/java/online/hegner/mwapigen/apigen/Config.java`
- Test: `src/test/java/online/hegner/mwapigen/apigen/ConfigTest.java`
- Create: `src/test/resources/config-valid.yaml`, `src/test/resources/config-invalid.yaml`

**Interfaces:**
- Produces: `Config.load(Path)` → `Config`; record `Config(String name, String artifactId, String groupId, String pkg, String classPrefix, String repo, List<WikiEntry> wikis)`; record `WikiEntry(String name, String url)`; `Config.fullVersion(String datePart)` → `groupId:artifactId:version` string; throws `ConfigException` (nested RuntimeException) with message on invalid input.
- Version injection: `Config.GENERATOR_VERSION` is a constant read from the filtered resource `generator.properties` (created in this task) so the shade jar and unit tests both see the real pom version.

- [ ] **Step 1: Write failing test**

`src/test/resources/config-valid.yaml`:
```yaml
name: testwiki
artifactId: testwiki-api
wikis:
  - name: PF
    url: https://pathfinderwiki.com/w/api.php
  - name: SF
    url: https://starfinderwiki.com/w/api.php
```

`src/test/resources/config-invalid.yaml`:
```yaml
name: testwiki
wikis: []
```

`ConfigTest.java`:
```java
package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ConfigTest {

	@Test
	void loadsValidConfig() {
		var c = Config.load(Path.of("src/test/resources/config-valid.yaml"));
		assertEquals("testwiki", c.name());
		assertEquals("testwiki-api", c.artifactId());
		assertEquals("online.hegner.mwapigen", c.groupId());
		assertEquals("online.hegner.mwapigen.testwiki", c.pkg());
		assertEquals("AAPI", c.classPrefix());
		assertEquals("testwiki-api", c.repo());
		assertEquals(2, c.wikis().size());
		assertEquals("PF", c.wikis().get(0).name());
		assertEquals("https://pathfinderwiki.com/w/api.php", c.wikis().get(0).url());
	}

	@Test
	void rejectsMissingArtifactId() {
		var ex = assertThrows(Config.ConfigException.class,
			() -> Config.load(Path.of("src/test/resources/config-invalid.yaml")));
		assertTrue(ex.getMessage().contains("artifactId"));
	}

	@Test
	void rejectsUnknownFile() {
		assertThrows(Config.ConfigException.class,
			() -> Config.load(Path.of("src/test/resources/does-not-exist.yaml")));
	}
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -B test`
Expected: compilation failure — `Config` does not exist.

- [ ] **Step 3: Implement Config**

`src/main/java/online/hegner/mwapigen/apigen/Config.java`:
```java
package online.hegner.mwapigen.apigen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import tools.jackson.dataformat.yaml.YAMLMapper;

public record Config(
	String name,
	String artifactId,
	String groupId,
	String pkg,
	String classPrefix,
	String repo,
	List<WikiEntry> wikis
) {

	public static final String GENERATOR_VERSION = readGeneratorVersion();

	/** one wiki in the config */
	public record WikiEntry(String name, String url) {}

	public static class ConfigException extends RuntimeException {
		public ConfigException(String message) {
			super(message);
		}
	}

	public static Config load(Path file) {
		record Raw(
			String name,
			String artifactId,
			String groupId,
			String pkg,
			String package_,  // "package" is a YAML key; see alias below
			String classPrefix,
			String repo,
			List<WikiEntry> wikis
		) {}
		// YAML keys: name, artifactId, groupId, package, classPrefix, repo, wikis[{name,url}]
		record YWiki(String name, String url) {}
		Raw raw;
		try {
			if(!Files.exists(file))
				throw new ConfigException("Config file does not exist: "+file);
			var tree = YAMLMapper.builder().build()
				.readTree(Files.readString(file));
			var w = tree.get("wikis");
			List<WikiEntry> wikis = new java.util.ArrayList<>();
			if(w != null && w.isArray()) {
				for(var n : w) {
					wikis.add(new WikiEntry(n.get("name").stringValue(), n.get("url").stringValue()));
				}
			}
			raw = new Raw(
				tree.get("name") == null ? null : tree.get("name").stringValue(),
				tree.get("artifactId") == null ? null : tree.get("artifactId").stringValue(),
				tree.get("groupId") == null ? null : tree.get("groupId").stringValue(),
				tree.get("package") == null ? null : tree.get("package").stringValue(),
				null,
				tree.get("classPrefix") == null ? null : tree.get("classPrefix").stringValue(),
				tree.get("repo") == null ? null : tree.get("repo").stringValue(),
				wikis
			);
		} catch(IOException e) {
			throw new ConfigException("Failed to read config "+file+": "+e.getMessage());
		}
		validate(raw);
		return new Config(
			raw.name(),
			raw.artifactId(),
			raw.groupId() == null ? "online.hegner.mwapigen" : raw.groupId(),
			raw.pkg() == null ? "online.hegner.mwapigen."+raw.name() : raw.pkg(),
			raw.classPrefix() == null ? "AAPI" : raw.classPrefix(),
			raw.repo() == null ? raw.name()+"-api" : raw.repo(),
			List.copyOf(raw.wikis())
		);
	}

	private static void validate(Raw raw) {
		if(raw.name() == null || raw.name().isBlank())
			throw new ConfigException("config is missing 'name'");
		if(raw.artifactId() == null || raw.artifactId().isBlank())
			throw new ConfigException("config is missing 'artifactId'");
		if(raw.wikis() == null || raw.wikis().isEmpty())
			throw new ConfigException("config needs at least one wiki under 'wikis'");
		Set<String> names = new HashSet<>();
		for(var w : raw.wikis()) {
			if(w.name() == null || w.url() == null)
				throw new ConfigException("every wiki needs 'name' and 'url'");
			if(!w.url().startsWith("https://") && !w.url().startsWith("http://"))
				throw new ConfigException("wiki url must start with https:// : "+w.url());
			if(!names.add(w.name()))
				throw new ConfigException("duplicate wiki name: "+w.name());
		}
	}

	/** client version = generatorVersion + "." + yyyyMMdd */
	public String version(String datePart) {
		return GENERATOR_VERSION+"."+datePart;
	}

	private static String readGeneratorVersion() {
		var props = new Properties();
		try(var in = Config.class.getResourceAsStream("/generator.properties")) {
			if(in == null)
				return "0.0.0";
			props.load(in);
		} catch(IOException e) {
			throw new UncheckedIOException(e);
		}
		return props.getProperty("generator.version", "0.0.0");
	}
}
```

`src/main/resources/generator.properties` (filtered by Maven, see pom `<resources>`):
```
generator.version=${generator.version}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -B test`
Expected: 3 tests pass.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: yaml config model with validation"
```

---

### Task 3: CLI entry point (picocli)

**Files:**
- Create: `src/main/java/online/hegner/mwapigen/apigen/Main.java`

**Interfaces:**
- Consumes: `Config.load(Path)`.
- Produces: `Main.main(String... args)`; options `--config <file>` (required), `--out <dir>` (optional; default `output/<config-name>`), `--date <yyyyMMdd>` (optional; default today; used for versioning and change detection), `--skip-compile-check` (optional flag). Exit code 0 on success, 1 on error with message printed. For now `Main` only loads the config, prints a summary, and exits — generation is wired in Task 12.

- [ ] **Step 1: Implement Main**

```java
package online.hegner.mwapigen.apigen;

import java.nio.file.Path;
import java.time.LocalDate;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

@Command(
	name = "api-generator",
	mixinStandardHelpOptions = true,
	description = "Generates a Maven MediaWiki API client library from a YAML config."
)
public class Main implements Runnable {

	@Option(names = "--config", required = true, description = "Path to the YAML config file.")
	Path config;

	@Option(names = "--out", description = "Output directory. Default: output/<config-name>.")
	Path out;

	@Option(names = "--date", description = "yyyyMMdd date part for the version (default: today).")
	String date;

	@Option(names = "--skip-compile-check", description = "Do not compile the generated project after generation.")
	boolean skipCompileCheck;

	@Override
	public void run() {
		var cfg = Config.load(config);
		var datePart = date == null
			? LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
			: date;
		var target = out == null ? Path.of("output", cfg.name()) : out;
		System.out.println("Generating "+cfg.artifactId()+" "+cfg.version(datePart)
			+" for "+cfg.wikis().size()+" wiki(s) into "+target);
		// generation is wired in a later task
		System.out.println("Nothing generated yet (pipeline not wired).");
	}

	public static void main(String... args) {
		int code = new CommandLine(new Main()).execute(args);
		System.exit(code);
	}
}
```

- [ ] **Step 2: Verify CLI manually**

Run: `mvn -B -q package -DskipTests && java -jar target/api-generator-1.0.0.jar --config src/test/resources/config-valid.yaml`
Expected: prints `Generating testwiki-api ... for 2 wiki(s)`; exit 0.

Run: `java -jar target/api-generator-1.0.0.jar --config missing.yaml`
Expected: exit 1, error mentions the file.

- [ ] **Step 3: Commit**

```bash
git add -A && git commit -m "feat: picocli cli entry point"
```

---

### Task 4: Fetch layer — siteinfo + paraminfo DTOs and HTTP fetcher

**Files:**
- Create: `src/main/java/online/hegner/mwapigen/apigen/fetch/Fetcher.java`
- Create: `src/main/java/online/hegner/mwapigen/apigen/fetch/DTOs.java` (all paraminfo/siteinfo DTOs in one file, ported from bots-parent `generator/api/`)
- Test: `src/test/java/online/hegner/mwapigen/apigen/fetch/DTOTest.java`

**Interfaces:**
- Produces:
  - `Fetcher.getJson(String url)` → `String`; `Fetcher.parseJson(String json, Class<T>)` → `T` (Jackson 3 ObjectMapper, static singleton).
  - `DTOs.GenAPIResult` (`getParaminfo()`, `getQuery()`, `getBatchcomplete()`), `DTOs.GenAPIParamInfo` (`getModules()`), `DTOs.GenAPIModule` (fields: name, classname, group, path, prefix, description, parameters, mustbeposted, deprecated, internal, generator, readrights, writerights, helpurls), `DTOs.GenAPIParameter` (fields: name, description, type, required, deprecated, multi, enumValues, submodules, tokentype, submoduleparamprefix, highmax, defaultValue), `DTOs.GenAPIParameter.GenAPIParameterType` (ENUM/INTEGER/STRING/TEXT/USERT/BOOLEAN/TITLE/NAMESPACE/TIMESTAMP/UPLOAD/PASSWORD/LIMIT/RAW/GROUP with `getJavaType()` and `codeToGetJsonValue(String)`), `DTOs.GenAPIParameter.GenAPITokenType` (CSRF/LOGIN/CREATEACCOUNT/PATROL/ROLLBACK/USERRIGHTS/WATCH), `DTOs.GenAPIQuery` (namespaces map, interwikimap list, usergroups list), `DTOs.GenAPINamespace`, `DTOs.GenAPIInterwiki`.
- Port source: `../bots-parent/bots/src/main/java/io/github/pfwikis/bots/common/api/generator/api/*.java` — copy, change package to `online.hegner.mwapigen.apigen.fetch`, nest classes into `DTOs` (or keep as separate classes in the `fetch` package — implementer's choice; keep names identical).

- [ ] **Step 1: Write failing test**

```java
package online.hegner.mwapigen.apigen.fetch;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class DTOTest {

	@Test
	void parsesEnumArrayType() {
		// paraminfo "type" can be a JSON array of allowed values → ENUM
		var json = """
			{"name":"useskin","type":["vector-2022","monobook"],"required":false}
			""";
		var p = Fetcher.parseJson(json, DTOs.GenAPIParameter.class);
		assertEquals(DTOs.GenAPIParameter.GenAPIParameterType.ENUM, p.getType());
		assertEquals(List.of("vector-2022", "monobook"), p.getEnumValues());
	}

	@Test
	void parsesScalarType() {
		var json = """
			{"name":"pageid","type":"integer","required":false}
			""";
		var p = Fetcher.parseJson(json, DTOs.GenAPIParameter.class);
		assertEquals(DTOs.GenAPIParameter.GenAPIParameterType.INTEGER, p.getType());
	}

	@Test
	void parsesSubmodules() {
		var json = """
			{"name":"prop","type":["info","revisions"],"submodules":{"info":"query+info","revisions":"query+revisions"},"submoduleparamprefix":null}
			""";
		var p = Fetcher.parseJson(json, DTOs.GenAPIParameter.class);
		assertEquals("query+info", p.getSubmodules().get("info"));
		assertEquals(2, p.getEnumValues().size());
	}
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -B test`
Expected: compilation failure.

- [ ] **Step 3: Port DTOs + Fetcher**

Port each file from `../bots-parent/bots/src/main/java/io/github/pfwikis/bots/common/api/generator/api/`:
- `GenAPIResult.java`, `GenAPIParamInfo.java`, `GenAPIModule.java`, `GenAPIParameter.java`, `GenAPIQuery.java`, `GenAPINamespace.java`, `GenAPIInterwiki.java`.
Changes for every file:
1. package `online.hegner.mwapigen.apigen.fetch`;
2. remove `@JsonManagedReference`/`@JsonBackReference` on module/parameter (keep the fields; Jackson 3 handles the cycle via `@JsonIdentityInfo` not needed — instead just drop the annotations and accept duplicated parameter JSON inside module JSON; paraminfo JSON never nests parameters, so simply delete the annotations and the imports);
3. remove imports of `io.github.pfwikis.bots.utils.Jackson` — replace `Jackson.JSON` with `Fetcher.JSON`;
4. remove `RockerContent`/`CaseFormat` imports if unused;
5. in `GenAPIParameter`, keep `setType(JsonNode)` behavior (array → ENUM with enumValues; empty array → STRING; scalar → enum type) and keep `GenAPIParameterType` with `getJavaType()`/`codeToGetJsonValue(String)` exactly as in bots-parent (ENUM→`getJsonValue()`, INTEGER→`Long`+`toString()`, STRING/TEXT/USERT/TITLE/PASSWORD/RAW→`String`, BOOLEAN→`Boolean`+`toString()`, NAMESPACE→`NS`+`Integer.toString(getId())`, TIMESTAMP→`java.time.Instant`+truncatedTo SECONDS, UPLOAD→`byte[]`, LIMIT→`Integer`+`toString()`, GROUP→`UserGroup`+`getName()`).

`Fetcher.java`:
```java
package online.hegner.mwapigen.apigen.fetch;

import java.io.IOException;

import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

public class Fetcher {

	public static final ObjectMapper JSON = JsonMapper.builder().build();

	public static String getJson(String url) {
		try (var client = HttpClients.createDefault()) {
			ClassicHttpRequest get = ClassicRequestBuilder.get(url).build();
			return client.execute(get, resp -> EntityUtils.toString(resp.getEntity()));
		} catch(IOException e) {
			throw new RuntimeException("Failed to fetch "+url, e);
		}
	}

	public static <T> T parseJson(String json, Class<T> type) {
		return JSON.readValue(json, type);
	}

	public static <T> T fetch(String url, Class<T> type) {
		return parseJson(getJson(url), type);
	}
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -B test`
Expected: all tests pass (3 new + previous).

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: paraminfo/siteinfo dtos and http fetcher"
```

---

### Task 5: Generator model — APIModule/APIParam/APIEnumValue/APIInfo with per-wiki support sets (TDD)

**Files:**
- Create: `src/main/java/online/hegner/mwapigen/apigen/model/APIModule.java`
- Create: `src/main/java/online/hegner/mwapigen/apigen/model/APIParam.java`
- Create: `src/main/java/online/hegner/mwapigen/apigen/model/APIEnumValue.java`
- Create: `src/main/java/online/hegner/mwapigen/apigen/model/APIInfo.java`
- Create: `src/main/java/online/hegner/mwapigen/apigen/model/WikiName.java` (a lightweight stand-in for the generated Wiki enum: `record WikiName(String name)` used during generation; templates render `Wiki.PF` from it)
- Test: `src/test/java/online/hegner/mwapigen/apigen/model/ModelTest.java`

**Interfaces:**
- Consumes: `DTOs.*` (Task 4), `Config.WikiEntry`.
- Produces (used by templates and Generator):
  - `WikiName.name()` → String (e.g. `"PF"`).
  - `APIInfo.create(List<Config.WikiEntry> wikis, List<DTOs.GenAPIResult> siteinfos)` → merged namespaces/interwikis/usergroups; getters `getNamespaces()` (List<APINamespace>, sorted by id), `getInterwikis()` (List<APIInterwiki>, sorted by prefix), `getUsergroups()` (List<APIUserGroup>, sorted by name), `getWikis()` (List<Config.WikiEntry>).
  - `APIInfo.APINamespace`: `getJavaName()`, `getId()`, `getPrefix()`, `getLabel()`, `isTalk()`, `getAlternativeLabels()` (Map<WikiName,String> or null), `getAlternativePrefixes()`.
  - `APIInfo.APIInterwiki`: `getJavaName()`, `getPrefix()`, `getUrl()`, `getWiki()` (WikiName or null — derived by host-matching interwiki url against configured wiki urls).
  - `APIInfo.APIUserGroup`: `getJavaName()` (`*` → `STAR`), `getWikiName()`.
  - `APIModule.create(...)` (see below), `getJavaName()` (prefix + camel-cased path), `getParameters()`, `getRequiredParameters()`, `getOptionalParameters()`, `getReferencedBy()`, `getResultContinueParam()`, `getResultLimitParam()`, `getPageSetter()`, `getDescription()`, `requiresPost()`, `getSupportedWikis()` (Set<WikiName>), `getPath()`.
  - `APIParam`: `getRawName()`, `getPrefixedRawName()`, `getSafeName()` (Java-keyword-sanitized), `getJavaType()`, `getJavaValueType()`, `getJavaParamValueType()`, `getJavaModuleType()`, `getJavaSubmoduleType()`, `isSubmodule()`, `isMulti()`, `isRequired()`, `isToken()`, `getTokenType()`, `getMaxValue()`, `getSubmoduleParamPrefix()`, `getEnumValues()` (List<APIEnumValue>), `getJsonValue(String name)` (code fragment), `requiresEnum()`, `getDescription()`, `getSupportedWikis()` (Set<WikiName>).
  - `APIEnumValue`: `getValue()`, `getSafeName()`, `setSafeName()`, `getDescription()`, `setSafeName`, `getReferencedModule()`, `setReferencedModule()`.

- [ ] **Step 1: Write failing tests**

`ModelTest.java`:
```java
package online.hegner.mwapigen.apigen.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.fetch.DTOs;

class ModelTest {

	private Config.WikiEntry pf = new Config.WikiEntry("PF", "https://pathfinderwiki.com/w/api.php");
	private Config.WikiEntry sf = new Config.WikiEntry("SF", "https://starfinderwiki.com/w/api.php");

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

	private DTOs.GenAPIResult siteinfo(DTOs.GenAPIInterwiki iw) {
		var res = new DTOs.GenAPIResult();
		var q = new DTOs.GenAPIQuery();
		if(iw != null) q.setInterwikimap(List.of(iw));
		q.setUsergroups(List.of());
		q.setNamespaces(new java.util.LinkedHashMap<>());
		res.setQuery(q);
		return res;
	}

	@Test
	void javaNameDerivation() {
		var m = new DTOs.GenAPIModule();
		m.setPath("query+categorymembers");
		// prefix AAPI → AAPIQueryCategorymembers
		assertEquals("AAPIQueryCategorymembers", APIModule.javaName("AAPI", m));
		m.setPath("main");
		assertEquals("AAPIMain", APIModule.javaName("AAPI", m));
	}

	@Test
	void safeNames() {
		assertEquals("_continue", APIParam.safeName("continue"));
		assertEquals("pageid", APIParam.safeName("pageid"));
		assertEquals("_class", APIParam.safeName("class"));
	}

	@Test
	void enumValueSafeNames() {
		assertEquals("EMPTY", APIEnumValue.safeName(""));
		assertEquals("NOT_1", APIEnumValue.safeName("!1"));
		assertEquals("V_2", APIEnumValue.safeName("2"));
		assertEquals("WITH_DASH", APIEnumValue.safeName("with-dash"));
	}

	@Test
	void userGroupStar() {
		var g = new DTOs.GenAPIQuery.UserGroup();
		g.setName("*");
		var info = APIInfo.create(List.of(pf), List.of(siteinfo(null)));
		var ug = new APIInfo.APIUserGroup(g);
		assertEquals("STAR", ug.getJavaName());
	}
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -B test`
Expected: compilation failure.

- [ ] **Step 3: Implement model classes**

Port from `../bots-parent/bots/src/main/java/io/github/pfwikis/bots/common/api/generator/model/` (`APIModule.java`, `APIParam.java`, `APIEnumValue.java`, `APIInfo.java`) with these changes:

1. Package `online.hegner.mwapigen.apigen.model`; DTO imports from `online.hegner.mwapigen.apigen.fetch.DTOs`.
2. Replace `Wiki` enum with `WikiName` record:
```java
public record WikiName(String name) {
	@Override
	public String toString() {
		return name;
	}
}
```
3. `APIModule.javaName(String classPrefix, DTOs.GenAPIModule module)` — static, pure (used by tests): `"AAPI"+CaseFormat.LOWER_HYPHEN.converterTo(CaseFormat.UPPER_CAMEL).convert(module.getPath().replace('+','-').replace('.','-'))` with the prefix parameter prepended instead of the hardcoded `"AAPI"`. The instance `getJavaName()` delegates to it using the prefix stored on the instance.
4. `APIParam.safeName(String)` — static, pure: same keyword switch as bots-parent (prefix `_` for all 50 Java keywords).
5. `APIEnumValue.safeName(String)` — static, pure, same algorithm as bots-parent: `""` → `EMPTY`; `CaseFormat.LOWER_HYPHEN → UPPER_UNDERSCORE` convert, `!` → `NOT_`, strip non `[A-Z_0-9]` to `_`, leading digit → `V_` prefix. (bots-parent's dedup-`_ALT` loop stays in `APIParam.create` where the full value list is known.)
6. `APIModule.create` gains wiki-support tracking. Signature:
```java
public static APIModule create(
	String classPrefix,
	Map<Config.WikiEntry, DTOs.GenAPIModule> perWiki, // wiki → module definition (only wikis that have it, non-deprecated)
	APIInfo global
)
```
   - `supportedWikis = perWiki.keySet()` mapped to `WikiName`.
   - Parameters merged by name across wikis: a parameter present on ≥1 wiki is kept; its `supportedWikis` is the set of wikis whose module JSON contains it (and where it is not deprecated).
   - Enum values: union across wikis; each `APIEnumValue` gets `supportedWikis` (wikis whose parameter JSON lists it and not in `deprecatedvalues`); values supported by no wiki are dropped.
   - Type conflict rule: if two wikis disagree on a parameter's `type` (e.g. one ENUM with values A,B and other ENUM with values A,C), merge the enum value lists (union) and keep type ENUM; if one is ENUM and the other a scalar, fall back to the scalar type STRING. If `multi` differs, take `multi=true`.
   - Keep bots-parent's `extractContinues` (continue → else from → else offset; limit param) and `extractPageTitle` (pageSetter switch on javaName for `AAPIParse`, `AAPIQuery`, `AAPIEdit`, `AAPIProtect`, `AAPIDelete`, `AAPIQueryCategorymembers`, `AAPIQueryImageusage` — with the prefix applied, e.g. prefix `MW` → `MWParse`).
   - `getSubmodules()` resolution: when a parameter has `submodules`, each entry's module path is resolved recursively via a callback `Function<String, APIModule>` provided by the Generator (see Task 6); `APIModule.create` takes it as a parameter `Resolver resolver` where `interface Resolver { APIModule resolve(String path); }`.
7. `APIInfo.create(List<Config.WikiEntry>, List<DTOs.GenAPIResult>)` — port of bots-parent's `APIInfo.create(GenAPIResult...)` with:
   - namespaces merged by id (union across wikis), `alt` maps keyed by `WikiName` (only when a wiki's `name` differs from `canonical`; first wiki provides canonical);
   - interwikis: union, deduplicated by prefix, sorted by prefix; `wiki` linkage = interwiki's `url` host equals a configured wiki url host (parse both with `java.net.URI`);
   - usergroups: union by name, sorted; `*` → `STAR` javaName.
   - `APINamespace` javaName: `canonical.toUpperCase().replaceAll("[^A-Z]+", "_")`, id 0 → `MAIN` with prefix `""` label `Main`.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -B test`
Expected: all tests pass.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: generator model with per-wiki support sets"
```

---

### Task 6: Generator orchestration (multi-wiki paraminfo walk)

**Files:**
- Create: `src/main/java/online/hegner/mwapigen/apigen/Generator.java`
- Test: `src/test/java/online/hegner/mwapigen/apigen/GeneratorTest.java`

**Interfaces:**
- Consumes: `Config`, `Fetcher`, `DTOs`, model classes (Task 5).
- Produces: `Generator.generate(Config cfg, Path outDir, String datePart)` → void; walks paraminfo recursively, builds `Map<String, APIModule>` (path → module), fetches siteinfo for all wikis, exposes `getInfo(String path)` recursion internally. Special cases: pageprops enum from `list=pagepropnames`, user-group enum unification. Sub-module resolution uses the `APIModule.Resolver` callback.
- For testability, `Fetcher` calls are wrapped: `Generator` takes a `Fetcher`-like interface `JsonSource { String getJson(String url); }` with a production impl delegating to `Fetcher` and a test impl serving fixtures from `src/test/resources/`.

- [ ] **Step 1: Write failing test**

Test fixtures under `src/test/resources/generator/`:
- `siteinfo-PF.json`, `siteinfo-SF.json` — minimal siteinfo responses (copy the shape from a real wiki response; see Step 3 URLs, or hand-write minimal: `{"query":{"namespaces":{"0":{"id":0,"case":"first-letter","name":"","canonical":"","content":true}},"interwikimap":[],"usergroups":[]}}`).
- `paraminfo-main-PF.json`, `paraminfo-main-SF.json` — minimal paraminfo for `main` with an `action` parameter that has submodules `{"query":"query","parse":"parse"}`.
- `paraminfo-query-PF.json`, `paraminfo-query-SF.json`, `paraminfo-parse-*.json` — minimal module definitions.

`GeneratorTest.java`:
```java
package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GeneratorTest {

	static class FixtureSource implements Generator.JsonSource {
		private final Map<String, String> fixtures = new HashMap<>();
		FixtureSource() {
			load("siteinfo-PF", "generator/siteinfo-PF.json");
			// ... one entry per fixture file, keyed by substring of the URL
		}
		private void load(String key, String file) {
			try {
				fixtures.put(key, Files.readString(Path.of("src/test/resources/"+file)));
			} catch(Exception e) {
				throw new RuntimeException(e);
			}
		}
		@Override
		public String getJson(String url) {
			for(var e : fixtures.entrySet())
				if(url.contains(e.getKey()))
					return e.getValue();
			throw new IllegalArgumentException("No fixture for "+url);
		}
	}

	@Test
	void buildsModuleGraph(@TempDir Path tmp) {
		var cfg = Config.load(Path.of("src/test/resources/config-valid.yaml"));
		var gen = new Generator(new FixtureSource());
		var modules = gen.fetchModules(cfg);
		// main must exist and reference query+parse submodules
		assertNotNull(modules.get("main"));
		assertNotNull(modules.get("query"));
		assertNotNull(modules.get("query+parse"));
		// module present on PF only → supportedWikis contains only PF
		// (add a fixture where SF lacks query+parse to assert this)
	}
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -B test`
Expected: compilation failure.

- [ ] **Step 3: Implement Generator**

```java
package online.hegner.mwapigen.apigen;

import java.nio.file.Path;
import java.util.*;

import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.fetch.Fetcher;
import online.hegner.mwapigen.apigen.model.*;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class Generator {

	public interface JsonSource {
		String getJson(String url);
	}

	private final JsonSource src;
	public Generator(JsonSource src) {
		this.src = src;
	}

	public <T> T parseJson(String url, Class<T> type) {
		return Fetcher.parseJson(src.getJson(url), type);
	}

	/** fetch siteinfo from all wikis and merge */
	public APIInfo fetchSiteinfo(Config cfg) {
		List<DTOs.GenAPIResult> results = new ArrayList<>();
		for(var w : cfg.wikis()) {
			String url = w.url()
				+ "?action=query&meta=siteinfo&siprop=namespaces%7Cinterwikimap%7Cusergroups"
				+ "&format=json&formatversion=2&utf8=1";
			log.info("Fetching siteinfo from {}", w.name());
			results.add(parseJson(url, DTOs.GenAPIResult.class));
		}
		return APIInfo.create(cfg.wikis(), results);
	}

	/** walk paraminfo from "main" across all wikis */
	public Map<String, APIModule> fetchModules(Config cfg) {
		var modules = new LinkedHashMap<String, APIModule>();
		var inProgress = new HashSet<String>();

		APIModule.Resolver resolver = path -> getOrFetch(cfg, path, modules, inProgress);
		getOrFetch(cfg, "main", modules, inProgress);
		// second pass: resolve submodule references now that all modules exist
		for(var m : modules.values())
			m.resolveSubmodules(resolver);
		return modules;
	}

	private APIModule getOrFetch(Config cfg, String path,
			Map<String, APIModule> modules, Set<String> inProgress) {
		var existing = modules.get(path);
		if(existing != null) return existing;
		if(!inProgress.add(path))
			throw new IllegalStateException("Cycle in module graph at "+path);

		Map<Config.WikiEntry, DTOs.GenAPIModule> perWiki = new LinkedHashMap<>();
		for(var w : cfg.wikis()) {
			String url = w.url()
				+ "?action=paraminfo&format=json&modules=" + path
				+ "&formatversion=2&utf8=1";
			var info = parseJson(url, DTOs.GenAPIResult.class).getParaminfo();
			if(info == null || info.getModules() == null || info.getModules().isEmpty())
				continue;
			var m = info.getModules().getFirst();
			if(m.isDeprecated() || m.isInternal())
				continue;
			perWiki.put(w, m);
		}
		if(perWiki.isEmpty()) {
			inProgress.remove(path);
			return null;
		}
		var mod = APIModule.create(cfg.classPrefix(), perWiki, fetchSiteinfo(cfg));
		modules.put(path, mod);
		inProgress.remove(path);
		return mod;
	}
}
```

Note: `fetchSiteinfo` is called once per `getOrFetch` in the sketch above — cache it (`private APIInfo global;` initialized on first call) so it fetches once per run. `APIModule.resolveSubmodules(APIModule.Resolver)` is a method added in Task 5's implementation: it iterates parameters with submodules, calls `resolver.resolve(submodulePath)` for each enum value, sets `APIEnumValue.referencedModule`, drops values with null referenced modules, and records `referencedBy` on the target.

Special cases (port from bots-parent `handleSpecialCases`):
- For path `query+pageprops`: for each wiki, fetch `...?action=query&list=pagepropnames&ppnlimit=max&format=json&formatversion=2`, collect `query.pagepropnames[].propname`, union across wikis, and set the `prop` parameter's type to ENUM with those values (per-value wiki support = wikis listing it).
- User-group unification: any parameter whose enum values all match global usergroup names gets type `GROUP` (javaType `UserGroup`) and its enumValues cleared.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -B test`
Expected: all tests pass.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: multi-wiki paraminfo orchestration"
```

---

### Task 7: Rocker templates for generated code

**Files:**
- Create: `src/main/rocker/GenModule.rocker.raw`
- Create: `src/main/rocker/GenParam.rocker.raw`
- Create: `src/main/rocker/GenNS.rocker.raw`
- Create: `src/main/rocker/GenInterwiki.rocker.raw`
- Create: `src/main/rocker/GenUserGroup.rocker.raw`
- Create: `src/main/rocker/GenWiki.rocker.raw`
- Modify: `pom.xml` (rocker-maven-plugin `<templateDirectory>` → `src/main/rocker`)

**Interfaces:**
- Consumes: model classes (Task 5).
- Produces: Rocker template classes `GenModule.template(APIModule m, String pkg)`, `GenParam.template(APIParam p, String pkg)`, `GenNS.template(APIInfo i, String pkg)`, `GenInterwiki.template(APIInfo i, String pkg)`, `GenUserGroup.template(APIInfo i, String pkg)`, `GenWiki.template(Config cfg, String pkg)` — each renders a complete Java file as a String.
- IMPORTANT — the pom's rocker-maven-plugin config in Task 1 must be extended with `<templateDirectory>${basedir}/src/main/rocker</templateDirectory>`. Rocker requires the post-processor trick from bots-parent to avoid whitespace blowup; instead of porting the separate post-processor module, add the class inline below and reference it in the plugin config.

- [ ] **Step 1: Write the templates**

Port each template from `../bots-parent/bots/src/main/java/io/github/pfwikis/bots/common/api/generator/*.rocker.raw` with these systematic changes:
1. `@args(...)` gains a second parameter `String pkg`; the `package` line becomes `package @(pkg);` / `package @(pkg).params;`.
2. All `io.github.pfwikis.bots.common.api.*` references in emitted code become `@(pkg).api.*` (the generated client's own packages: `api.model`, `api.responses`, `api.generated`, `api.generated.params`).
3. `import io.github.pfwikis.bots.common.Wiki;` → `import @(pkg).Wiki;`.
4. Hardcoded `AAPI` prefixes become the module's own `@m.getJavaName()` (already dynamic in bots-parent).
5. `GenModule` gains rendering of the support set:
```
	@@Override
	public java.util.Set<Wiki> supportedWikis() {
		return java.util.Set.of(@for((it,w):m.getSupportedWikis()) {@if(!it.first()){, }Wiki.@w.name()});
	}
```
   and inside `buildRequest` no change (support is checked by the executor).
6. `GenParam` enum values gain per-value support javadoc comment `/** supported by: PF, SF */` when partial.
7. New `GenWiki.rocker.raw`:
```
@import online.hegner.mwapigen.apigen.Config

@args(Config cfg, String pkg)

package @(pkg);

import lombok.RequiredArgsConstructor;
import lombok.Getter;

@@Getter
@@RequiredArgsConstructor
public enum Wiki {
	@for((it,w):cfg.wikis()) {
		@w.name()("@w.url()")@if(!it.last()){,}else{;}
	}

	private final String apiURL;
}
```
8. `GenNS`/`GenInterwiki`/`GenUserGroup`: port from bots-parent, replacing `Wiki.PF`/`Wiki.SF` alt-map entries with `Wiki.@en.getKey().name()` (already dynamic) and the `interwiki.getWiki()` linkage with the computed `WikiName`.

- [ ] **Step 2: Add post-processor + templateDirectory config**

Create `src/main/java/online/hegner/mwapigen/apigen/rocker/RockerWhitespacePostProcessor.java` — copy of `../bots-parent/rocker-post-processor/src/main/java/io/github/pfwikis/bots/utils/RockerPostProcessor.java`, package changed, and the `endsWith(".api.generator")` guard changed to `endsWith(".apigen.rocker")`... wait, the guard must SKIP generator-internal templates — our templates live in package `online.hegner.mwapigen.apigen.rocker`? No: set the rocker template package to `online.hegner.mwapigen.apigen.templates` (in the plugin config `<package>online.hegner.mwapigen.apigen.templates</package>`) and the guard skips nothing — the post-processor's whitespace collapsing is desired for all our templates. Delete the guard entirely.

In `pom.xml` rocker-maven-plugin `<configuration>` add:
```xml
<templateDirectory>${basedir}/src/main/rocker</templateDirectory>
<package>online.hegner.mwapigen.apigen.templates</package>
<postProcessing>
	<param>online.hegner.mwapigen.apigen.rocker.RockerWhitespacePostProcessor</param>
</postProcessing>
```

- [ ] **Step 3: Verify templates compile**

Run: `mvn -B generate-sources`
Expected: BUILD SUCCESS; `target/generated-sources/rocker/online/hegner/mwapigen/apigen/templates/` contains `GenModule.java`, `GenParam.java`, etc.

- [ ] **Step 4: Commit**

```bash
git add -A && git commit -m "feat: rocker templates for client code generation"
```

---

### Task 8: Runtime static templates (executor, model, responses)

**Files:**
- Create: `src/main/resources/runtime/AAPI.java.tpl`
- Create: `src/main/resources/runtime/MWApi.java.tpl`
- Create: `src/main/resources/runtime/model/PageRef.java.tpl`
- Create: `src/main/resources/runtime/model/PageTitle.java.tpl`
- Create: `src/main/resources/runtime/model/ContainsPageRef.java.tpl`
- Create: `src/main/resources/runtime/model/AnyJson.java.tpl`
- Create: `src/main/resources/runtime/model/AAPIExceptions.java.tpl`
- Create: `src/main/resources/runtime/model/AAPIModule.java.tpl`
- Create: `src/main/resources/runtime/model/AAPISubmodule.java.tpl`
- Create: `src/main/resources/runtime/model/AAPITokenModule.java.tpl`
- Create: `src/main/resources/runtime/model/Retry.java.tpl`
- Create: `src/main/resources/runtime/responses/AAPIWrappedResponse.java.tpl`
- Create: `src/main/resources/runtime/responses/IResponse.java.tpl`
- Create: `src/main/resources/runtime/responses/QueryResponse.java.tpl`
- Create: `src/main/resources/runtime/responses/EditResponse.java.tpl`
- Create: `src/main/resources/runtime/responses/ParseResponse.java.tpl`
- Create: `src/main/resources/runtime/responses/DeleteResponse.java.tpl`
- Create: `src/main/resources/runtime/responses/UploadResponse.java.tpl`
- Create: `src/main/resources/runtime/responses/UserrightsResponse.java.tpl`

**Interfaces:**
- Consumes: nothing from earlier tasks (pure static files).
- Produces: `.tpl` files that are verbatim Java sources with two token substitutions applied by the ProjectWriter (Task 9): `{{PACKAGE}}` → configured package, `{{PREFIX}}` → configured class prefix. Each file's `package` line is `package {{PACKAGE}};` (or `{{PACKAGE}}.api.model` etc.) and every reference to `AAPI*` generated-class names uses `{{PREFIX}}*`.
- IMPORTANT: Maven resource filtering (enabled in Task 1) processes `src/main/resources` — the `.tpl` files contain `${...}`-free content, but `{{...}}` tokens are safe. However `@` in `@Override` is safe too. Keep `.tpl` extension so filtering does not mangle them; if filtering ever breaks them, add `<includes>`/`<excludes>` around the filtering resource block and load the templates from a non-filtered directory `src/main/templates-runtime/` instead — implementer decides based on the actual build behavior; the test in Task 9 verifies the tokens survive.

- [ ] **Step 1: Port runtime files**

Port each from bots-parent with systematic changes (sources: `common/api/AAPI.java`, `common/api/MWApi.java`, `common/api/model/*.java`, `common/api/responses/*.java`, `utils/Retry.java`):

`AAPI.java.tpl` (from `common/api/AAPI.java`):
1. `package {{PACKAGE}};`
2. Remove `Wiki wiki` constructor field — replace with `String apiURL` (the executor no longer knows the Wiki enum; the caller passes the URL). Constructor: `public AAPI(String apiURL, String oauthToken, String oauthSecret)`. Header `anti-protection` removed; keep `Authorization: Bearer <token>`.
3. Add endpoint enforcement at the top of `jsonRequest`:
```java
for(var module : action.builder().listModules()) {
	if(!module.supportedWikis().contains(wiki))
		throw new UnsupportedEndpointException(module.getClass().getSimpleName(), wiki);
}
```
   — wait, the executor no longer knows the wiki. Restructure: `AAPI` is constructed per-wiki: `new AAPI(Wiki wiki, String token, String secret)` where `Wiki` is the generated enum (imported as `{{PACKAGE}}.Wiki`). Keep `wiki.getApiURL()`. The support check uses `this.wiki`. This matches the spec's "runtime executor validates before building the request".
4. `Retry` import from `{{PACKAGE}}.api.model.Retry`; `Jackson` replaced by a private static `ObjectMapper` (Jackson 3 `JsonMapper.builder().build()`).
5. All `AAPIQueryTokensType`/`AAPIMain*`/`AAPIQuery*` generated references become `{{PREFIX}}QueryTokensType` etc.
6. Add nested `public static class UnsupportedEndpointException extends AAPIRuntimeException` with fields `String module; Wiki wiki;` and message `"Module X is not supported by wiki Y"`.

`MWApi.java.tpl` (from `common/api/MWApi.java`):
1. `package {{PACKAGE}};`; constructor `MWApi(Wiki wiki, String botname, String oauthToken, String oauthSecret)`.
2. `{{PREFIX}}Parse`, `{{PREFIX}}Query`, `{{PREFIX}}Edit` references; `{{PREFIX}}EditContentmodel`, `{{PREFIX}}ParseProp`, `{{PREFIX}}QueryProp.{{PREFIX}}QueryPropModule`, `{{PREFIX}}MainAction.{{PREFIX}}MainActionModule`.
3. Remove SMW-specific methods if any; keep `getWikitext`, `exists`, `getPageProperties`, `edit`, `run`, `complexRun`.

`model/PageRef.java.tpl`, `model/PageTitle.java.tpl`, `model/ContainsPageRef.java.tpl`, `model/AnyJson.java.tpl`, `model/AAPIExceptions.java.tpl`, `model/AAPISubmodule.java.tpl`, `model/AAPITokenModule.java.tpl`: port verbatim from bots-parent, changing package tokens and removing `WikiAPI`/`SimpleCache`/SMW references (`PageTitle.toWikiLink(WikiAPI)` is DROPPED — delete the method and its import; `toDisplayTitleWikitext`/`toDisplayName` DROPPED as SMW-specific; keep `of`/`toFullTitle`/`compareTo`/`withoutHash`/`toWikitextLink`).

`model/AAPIModule.java.tpl` (from `common/api/model/AAPIModule.java`): port; add to the `Builder` abstract class:
```java
	public abstract void forEachModule(Consumer<AAPIModule> c); // existing
	public java.util.List<AAPIModule> listModules() {
		var list = new java.util.ArrayList<AAPIModule>();
		forEachModule(list::add);
		return list;
	}
```
`RequestContext.requestToken` stays (tokens typed `{{PREFIX}}QueryTokensType`).

`model/Retry.java.tpl` (from `utils/Retry.java`): port only `times(Callable, int n, int delaySeconds, Consumer<RetryContext>)` + `RetryContext` + `RetryException`; replace `Uninterruptibles.sleepUninterruptibly` with `Thread.sleep` in a try/catch; replace `@StandardException` with hand-written constructors (lombok `@StandardException` is fine — keep it, lombok is on the generated classpath).

`responses/*.tpl`: port `AAPIWrappedResponse`, `IResponse`, `QueryResponse`, `EditResponse`, `ParseResponse`, `DeleteResponse`, `UploadResponse`, `UserrightsResponse` verbatim (package tokens; `NS`/`PageRef`/`PageTitle`/`AnyJson` imports → `{{PACKAGE}}.api.model` / `{{PACKAGE}}.api.generated.params.NS`; drop `org.jfree` import in QueryResponse — replace `List<JSONObject> protection` with `List<Map<String, Object>> protection`... simpler: use `tools.jackson.databind.JsonNode`: `private List<JsonNode> protection;`; drop `SemanticAsk`/`SemanticObject`/`SemanticSubject`/`UserByMail` — not ported).

- [ ] **Step 2: Verify templates exist and contain tokens**

Run: `grep -l "{{PACKAGE}}" src/main/resources/runtime/**/*.tpl | wc -l`
Expected: 19.

- [ ] **Step 3: Commit**

```bash
git add -A && git commit -m "feat: runtime static templates"
```

---

### Task 9: ProjectWriter — pom template, README template, file emission, token substitution, formatting

**Files:**
- Create: `src/main/java/online/hegner/mwapigen/apigen/project/ProjectWriter.java`
- Create: `src/main/resources/templates/pom.xml.tpl`
- Create: `src/main/rocker/GenReadme.rocker.raw`
- Test: `src/test/java/online/hegner/mwapigen/apigen/project/ProjectWriterTest.java`

**Interfaces:**
- Consumes: `Config`, model classes, Rocker templates (Task 7), runtime templates (Task 8).
- Produces:
  - `ProjectWriter.write(Config cfg, Path outDir, String datePart, APIInfo info, Map<String, APIModule> modules)` → void; writes the complete project.
  - `ProjectWriter.substitute(String content, Config cfg)` → String (replaces `{{PACKAGE}}`, `{{PREFIX}}`).
  - `ProjectWriter.formatJava(String source)` → String (google-java-format AOSP + tab replacement; on FormatterException logs a warning and returns input unchanged).

`pom.xml.tpl` (the generated client's pom; `@`-free Maven filtering placeholders — this file is a generator RESOURCE so the generator's own filtering substitutes `${...}` at generator build time):
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
	xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
	xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
	<modelVersion>4.0.0</modelVersion>
	<groupId>${client.groupId}</groupId>
	<artifactId>${client.artifactId}</artifactId>
	<version>${client.version}</version>
	<packaging>jar</packaging>

	<properties>
		<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
		<maven.compiler.release>21</maven.compiler.release>
	</properties>

	<dependencies>
		<dependency>
			<groupId>tools.jackson.core</groupId>
			<artifactId>jackson-databind</artifactId>
			<version>${jackson.version}</version>
		</dependency>
		<dependency>
			<groupId>org.apache.httpcomponents.client5</groupId>
			<artifactId>httpclient5</artifactId>
			<version>${httpclient.version}</version>
		</dependency>
		<dependency>
			<groupId>org.projectlombok</groupId>
			<artifactId>lombok</artifactId>
			<version>${lombok.version}</version>
			<scope>provided</scope>
		</dependency>
		<dependency>
			<groupId>org.apache.commons</groupId>
			<artifactId>commons-lang3</artifactId>
			<version>${commons-lang3.version}</version>
		</dependency>
		<dependency>
			<groupId>org.slf4j</groupId>
			<artifactId>slf4j-api</artifactId>
			<version>${slf4j.version}</version>
		</dependency>
	</dependencies>
</project>
```
The generator pom's `<properties>` (Task 1) already defines `client.groupId` etc.? No — those depend on the config, not the generator pom. Instead `pom.xml.tpl` uses generator-build-time filtering for the VERSION PROPERTIES ONLY (`${jackson.version}` etc. — defined in the generator pom properties), and the ProjectWriter performs runtime substitution for `{{ARTIFACT_ID}}`, `{{GROUP_ID}}`, `{{VERSION}}`:
```xml
	<groupId>{{GROUP_ID}}</groupId>
	<artifactId>{{ARTIFACT_ID}}</artifactId>
	<version>{{VERSION}}</version>
```
with dependency versions left to Maven resource filtering (`${jackson.version}` → resolved from generator pom properties at generator build time — this is the Dependabot loop from the spec).

`GenReadme.rocker.raw` renders (port structure, write content):
- title, wiki table (name/URL), coordinates + version;
- **Bot user setup section**: create account, add to bot group, register an owner-only OAuth consumer at `Special:OAuthConsumerRegistration` on the wiki, note consumer token/secret + access token/secret, map to `new MWApi(Wiki.PF, "BotName", accessToken, accessSecret)`;
- usage examples (getWikitext, exists, edit, fluent module building, pagination note, typed exceptions, endpoint restriction example with `UnsupportedEndpointException`);
- notes: `PageRef`/`PageTitle`, response classes, `Wiki` enum.

- [ ] **Step 1: Write failing test**

```java
package online.hegner.mwapigen.apigen.project;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ProjectWriterTest {

	@Test
	void substitutesTokens() {
		var out = ProjectWriter.substitute("package {{PACKAGE}}; class {{PREFIX}}Query {}",
			"com.example.client", "MW");
		assertEquals("package com.example.client; class MWQuery {}", out);
	}

	@Test
	void formatsJava() {
		var out = ProjectWriter.formatJava("class A {    int x; }");
		assertTrue(out.contains("\t") || !out.contains("    "), "formatted: "+out);
	}
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -B test`
Expected: compilation failure.

- [ ] **Step 3: Implement ProjectWriter**

```java
package online.hegner.mwapigen.apigen.project;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

import org.apache.commons.io.FileUtils;

import com.google.googlejavaformat.java.Formatter;
import com.google.googlejavaformat.java.FormatterException;
import com.google.googlejavaformat.java.JavaFormatterOptions;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.model.APIModule;
import online.hegner.mwapigen.apigen.model.APIInfo;
import online.hegner.mwapigen.apigen.apigen.templates.*;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ProjectWriter {

	public static String substitute(String content, String pkg, String prefix) {
		return content.replace("{{PACKAGE}}", pkg).replace("{{PREFIX}}", prefix);
	}

	public static String formatJava(String source) {
		try {
			return new Formatter(
				new JavaFormatterOptions(false, true, JavaFormatterOptions.Style.AOSP)
			).formatSource(source).replace("    ", "\t");
		} catch(FormatterException e) {
			log.warn("Failed formatting, emitting unformatted");
			return source;
		}
	}

	public void write(Config cfg, Path outDir, String datePart,
			APIInfo info, Map<String, APIModule> modules) throws IOException {
		var pkg = cfg.pkg();
		var version = cfg.version(datePart);
		FileUtils.deleteQuietly(outDir.toFile());
		Files.createDirectories(outDir);

		// pom
		var pom = Files.readString(Path.of("src/main/resources/templates/pom.xml.tpl"));
		Files.writeString(outDir.resolve("pom.xml"),
			pom.replace("{{GROUP_ID}}", cfg.groupId())
				.replace("{{ARTIFACT_ID}}", cfg.artifactId())
				.replace("{{VERSION}}", version));

		var srcRoot = outDir.resolve("src/main/java");
		var pkgDir = srcRoot.resolve(pkg.replace('.', '/') + "/");

		// runtime templates
		try(var walker = Files.walk(Path.of("src/main/resources/runtime"))) {
			walker.filter(Files::isRegularFile)
				.filter(p -> p.toString().endsWith(".tpl"))
				.forEach(p -> emit(p, pkgDir, pkg, cfg.classPrefix()));
		}

		// generated enums + modules
		Files.writeString(pkgDir.resolve("api/generated/params/NS.java"),
			formatJava(GenNS.template(info, pkg+".api.generated").renderPlain()));
		// ... Interwiki, UserGroup, Wiki likewise (Wiki via GenWiki.template(cfg, pkg))

		for(var m : modules.values()) {
			Files.writeString(pkgDir.resolve("api/generated/"+m.getJavaName()+".java"),
				formatJava(GenModule.template(m, pkg+".api.generated").renderPlain()));
			for(var p : m.getParameters()) {
				if(p.requiresEnum()) {
					Files.writeString(pkgDir.resolve("api/generated/params/"+p.getJavaType()+".java"),
						formatJava(GenParam.template(p, pkg+".api.generated").renderPlain()));
				}
			}
		}

		// README
		Files.writeString(outDir.resolve("README.md"),
			GenReadme.template(cfg, pkg, version).renderPlain());
	}

	private void emit(Path tpl, Path pkgDir, String pkg, String prefix) throws IOException {
		var rel = tpl.toString()
			.substring(tpl.toString().indexOf("runtime/")+"runtime/".length())
			.replace(".tpl", "");
		var target = pkgDir.resolve(rel);
		Files.createDirectories(target.getParent());
		Files.writeString(target,
			substitute(Files.readString(tpl), pkg, prefix));
	}
}
```

Notes:
- `renderPlain()` — Rocker's `StringBuilderOutput.FACTORY` render: use `template.render(StringBuilderOutput.FACTORY).toString()` as bots-parent does; adjust the code above accordingly (`renderPlain` is shorthand — write the real call).
- `GenModule.template(m, pkg)` — the Rocker-generated static template method from Task 7; the second arg is the package string added in Task 7's `@args`.
- The `import ... apigen.templates.*` above is wrong — Rocker generates `online.hegner.mwapigen.apigen.templates.GenModule` etc. (package set in the plugin config, Task 7). Fix the import to `online.hegner.mwapigen.apigen.templates.*`.
- `emit` writes runtime templates WITHOUT formatting (they are pre-formatted) but WITH substitution.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -B test`
Expected: all tests pass.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: project writer with pom/readme templates and formatting"
```

---

### Task 10: Wire generation into Main + smoke test both configs

**Files:**
- Modify: `src/main/java/online/hegner/mwapigen/apigen/Main.java`
- Create: `configs/wikipedia.yaml`, `configs/ttrpghistory.yaml`

**Interfaces:**
- Consumes: `Generator` (Task 6), `ProjectWriter` (Task 9).
- Produces: end-to-end CLI: `java -jar api-generator.jar --config configs/ttrpghistory.yaml` writes `output/ttrpghistory/` and (unless `--skip-compile-check`) runs `mvn -f output/ttrpghistory/pom.xml compile` (via `ProcessBuilder`, fail the run on nonzero exit).

- [ ] **Step 1: Write configs**

`configs/wikipedia.yaml`:
```yaml
name: wikipedia
artifactId: wikipedia-api
wikis:
  - name: EN
    url: https://en.wikipedia.org/w/api.php
  - name: DE
    url: https://de.wikipedia.org/w/api.php
  - name: FR
    url: https://fr.wikipedia.org/w/api.php
  - name: COMMONS
    url: https://commons.wikimedia.org/w/api.php
  - name: WIKIDATA
    url: https://www.wikidata.org/w/api.php
  - name: META
    url: https://meta.wikimedia.org/w/api.php
  - name: MWORG
    url: https://www.mediawiki.org/w/api.php
```

`configs/ttrpghistory.yaml`:
```yaml
name: ttrpghistory
artifactId: ttrpghistory-api
wikis:
  - name: PF
    url: https://pathfinderwiki.com/w/api.php
  - name: SF
    url: https://starfinderwiki.com/w/api.php
```

- [ ] **Step 2: Wire Main**

Replace Main's `run()` body after loading config:
```java
	var gen = new Generator(url -> {
		try (var client = org.apache.hc.client5.http.impl.classic.HttpClients.createDefault()) {
			var req = org.apache.hc.core5.http.io.support.ClassicRequestBuilder.get(url).build();
			return client.execute(req, resp -> org.apache.hc.core5.http.io.entity.EntityUtils.toString(resp.getEntity()));
		} catch(Exception e) {
			throw new RuntimeException(e);
		}
	});
	var info = gen.fetchSiteinfo(cfg);
	var modules = gen.fetchModules(cfg);
	var writer = new ProjectWriter();
	writer.write(cfg, target, datePart, info, modules);
	System.out.println("Generated "+cfg.artifactId()+" "+cfg.version(datePart)+" at "+target);

	if(!skipCompileCheck) {
		System.out.println("Compile check...");
		int code = new ProcessBuilder("mvn", "-B", "-f",
				target.resolve("pom.xml").toString(), "compile")
			.inheritIO().start().waitFor();
		if(code != 0) {
			System.err.println("Generated project failed to compile");
			System.exit(1);
		}
		System.out.println("Compile check passed");
	}
```

- [ ] **Step 3: Run against ttrpghistory (network)**

Run: `mvn -B -q package -DskipTests && java -jar target/api-generator-1.0.0.jar --config configs/ttrpghistory.yaml`
Expected: generation completes; compile check passes (`BUILD SUCCESS` for the generated project). This is the acceptance test from the spec — expect several iterations fixing template/render bugs; the generated sources are in `output/ttrpghistory/src/main/java/`. If the compile fails, read the javac output, fix templates/model, re-run.

- [ ] **Step 4: Run against wikipedia (network)**

Run: `java -jar target/api-generator-1.0.0.jar --config configs/wikipedia.yaml`
Expected: generation + compile check pass. This run is much larger (7 wikis); runtime may be several minutes. If a single wiki's paraminfo has an odd module the merge logic chokes on, fix the merge (never drop the whole run for one module — log and skip the module).

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat: end-to-end generation for both test configs"
```

---

## Part 2 preview

Part 2 (separate plan file, `2026-12-10-mediawiki-api-generator-part2.md`) covers:
- Task 11: determinism hardening (sorted iteration everywhere, repeat-run byte-identical check test).
- Task 12: per-wiki endpoint enforcement runtime test (generated `supportedWikis()` + executor exception).
- Task 13: README polish + version stamping verification.
- Task 14: daily regeneration workflow (`.github/workflows/regenerate.yml`) with two-pass change detection, repo creation via `gh`, push on change.
- Task 15: final acceptance — both configs regenerate byte-identical, compile, `mvn verify` green.

Part 1 is complete when Task 10's two config runs both produce compiling client projects.
