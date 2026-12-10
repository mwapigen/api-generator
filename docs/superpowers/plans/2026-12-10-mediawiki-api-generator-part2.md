# MediaWiki API Generator Implementation Plan — Part 2 (Distribution: determinism, enforcement, pipeline)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Harden the generator for unattended daily regeneration: deterministic output, verified per-wiki endpoint enforcement, and a GitHub Actions pipeline that regenerates clients daily and pushes them to per-client repos only when content changed.

**Architecture:** Builds on Part 1's generator (`online.hegner.mwapigen:api-generator`). Determinism is enforced by a repeat-run byte-comparison test and sorted iteration; enforcement is verified by a unit test over generated source; the pipeline is a GitHub Actions workflow doing two-pass generation (fixed version → diff → real version → push).

**Tech Stack:** same as Part 1 (Java 21, Maven, Rocker, GitHub Actions, `gh` CLI).

## Global Constraints

- Same as Part 1. Client version: `<generatorVersion>.<yyyyMMdd>`.
- Pipeline change detection requires byte-identical output for identical inputs — the ONLY input that may differ between the detection pass and the real pass is the version string.
- Pipeline pushes to repos named per config (`repo:` field, default `<name>-api`) under a GitHub account/org; credentials via the `CLIENT_REPO_TOKEN` repository secret.
- Every task ends with a commit. Tests: `mvn test` per task.

---

### Task 11: Determinism hardening

**Files:**
- Modify: `src/main/java/online/hegner/mwapigen/apigen/project/ProjectWriter.java` (sorted iteration if not already)
- Modify: `src/main/java/online/hegner/mwapigen/apigen/Generator.java` (sorted module map)
- Test: `src/test/java/online/hegner/mwapigen/apigen/DeterminismTest.java`

**Interfaces:**
- Consumes: Part 1 generator.
- Produces: guarantee that two runs with the same config + same `--date` produce byte-identical trees.

- [ ] **Step 1: Audit and fix ordering**

Check every place that iterates and emits:
1. `Generator.fetchModules` returns `LinkedHashMap` keyed by discovery order — change to sort keys before writing (`new TreeMap<>(modules)` passed to ProjectWriter).
2. `APIModule.parameters` order comes from paraminfo JSON (per-wiki, merged) — ensure merge iterates wikis in config order (stable) and parameters in first-wiki order with later-wiki-only params appended, then sorted by `getPrefixedRawName()` for determinism.
3. `APIInfo` interwikis/usergroups/namespaces already sorted (Part 1 Task 5).
4. Enum values: sorted by value string before rendering.
5. `supportedWikis()` sets: render in config-wiki order (not HashSet order) — use `EnumSet`-like ordered emission: iterate `cfg.wikis()` and filter by membership.
6. No file may contain a timestamp, random UUID, or absolute path.

- [ ] **Step 2: Write repeat-run test**

```java
package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIf;

class DeterminismTest {

	/** network test — enabled when env var GEN_INTEGRATION=1 */
	@Test
	@EnabledIf("networkEnabled")
	void twoRunsAreByteIdentical(@TempDir Path a, @TempDir Path b) throws Exception {
		var cfg = Path.of("configs/ttrpghistory.yaml");
		runGenerator(cfg, a, "20260101");
		runGenerator(cfg, b, "20260101");
		try(var sa = Files.walk(a); var sb = Files.walk(b)) {
			var la = sa.map(p -> a.relativize(p)).sorted().toList();
			var lb = sb.map(p -> b.relativize(p)).sorted().toList();
			assertEquals(la, lb, "file lists differ");
			for(var rel : la) {
				if(Files.isRegularFile(a.resolve(rel)))
					assertEquals(
						Files.readString(a.resolve(rel)),
						Files.readString(b.resolve(rel)),
						"content differs: "+rel);
			}
		}
	}

	static boolean networkEnabled() {
		return "1".equals(System.getenv("GEN_INTEGRATION"));
	}

	private void runGenerator(Path cfg, Path out, String date) throws Exception {
		new online.hegner.mwapigen.apigen.Main(); // ensure class loads
		int code = new ProcessBuilder("java", "-jar",
				System.getProperty("generator.jar", "target/api-generator-1.0.0.jar"),
				"--config", cfg.toString(), "--out", out.toString(),
				"--date", date, "--skip-compile-check")
			.inheritIO().start().waitFor();
		assertEquals(0, code);
	}
}
```

- [ ] **Step 3: Run determinism test (network)**

Run: `GEN_INTEGRATION=1 mvn -B test -Dtest=DeterminismTest`
Expected: PASS. If it fails, the diff output names the offending file — fix the ordering source and re-run until green.

- [ ] **Step 4: Commit**

```bash
git add -A && git commit -m "feat: deterministic generation"
```

---

### Task 12: Endpoint enforcement verification

**Files:**
- Test: `src/test/java/online/hegner/mwapigen/apigen/EnforcementTest.java`

**Interfaces:**
- Consumes: generated output from Part 1 Task 10 (runs generator against fixtures or live wikis).
- Produces: proof that (a) every generated module class contains a `supportedWikis()` method returning `Set<Wiki>`, (b) the runtime `AAPI.java.tpl` contains the pre-request check that throws `UnsupportedEndpointException`, (c) a module supported by only one wiki renders a one-element set.

- [ ] **Step 1: Write the test**

```java
package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

class EnforcementTest {

	@Test
	void runtimeTemplateContainsCheck() throws Exception {
		var aapi = Files.readString(Path.of("src/main/resources/runtime/AAPI.java.tpl"));
		assertTrue(aapi.contains("supportedWikis"), "executor must check supportedWikis");
		assertTrue(aapi.contains("UnsupportedEndpointException"), "executor must throw typed exception");
	}

	@Test
	void moduleTemplateRendersSupportSet() throws Exception {
		var tpl = Files.readString(Path.of("src/main/rocker/GenModule.rocker.raw"));
		assertTrue(tpl.contains("supportedWikis"), "module template must render supportedWikis()");
	}

	@Test
	@EnabledIf("networkEnabled")
	void generatedModuleHasSupportSet() throws Exception {
		// uses output/ from an acceptance run
		var query = Path.of("output/ttrpghistory/src/main/java/online/hegner/mwapigen/ttrpghistory/api/generated/AAPIQuery.java");
		assertTrue(Files.exists(query), "run the generator first (Part 1 Task 10)");
		var src = Files.readString(query);
		var matcher = Pattern.compile("supportedWikis\\(\\)\\s*\\{[^}]*\\}").matcher(src);
		assertTrue(matcher.find());
		var body = matcher.group();
		assertTrue(body.contains("Wiki.PF") || body.contains("Wiki.SF"),
			"AAPIQuery must list configured wikis: "+body);
	}

	static boolean networkEnabled() {
		return "1".equals(System.getenv("GEN_INTEGRATION"));
	}
}
```

- [ ] **Step 2: Run tests**

Run: `mvn -B test`
Expected: the two template tests pass (network test passes with `GEN_INTEGRATION=1` after a generation run).

- [ ] **Step 3: Commit**

```bash
git add -A && git commit -m "test: endpoint enforcement verification"
```

---

### Task 13: README polish + version stamping verification

**Files:**
- Modify: `src/main/rocker/GenReadme.rocker.raw`
- Test: `src/test/java/online/hegner/mwapigen/apigen/ReadmeTest.java`

**Interfaces:**
- Consumes: `GenReadme` template, generated output.
- Produces: README with all four required sections (coverage table, bot user + owner-only OAuth setup, usage examples, endpoint restriction note); version appears in coordinates.

- [ ] **Step 1: Write failing test**

```java
package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ReadmeTest {

	@Test
	void readmeTemplateCoversRequiredSections() throws Exception {
		var readme = online.hegner.mwapigen.apigen.templates.GenReadme
			.template(
				Config.load(Path.of("src/test/resources/config-valid.yaml")),
				"online.hegner.mwapigen.testwiki",
				"1.0.0.20261210")
			.render(com.fizzed.rocker.runtime.StringBuilderOutput.FACTORY).toString();
		assertTrue(readme.contains("OAuthConsumerRegistration"), "bot setup section");
		assertTrue(readme.contains("MWApi("), "usage example");
		assertTrue(readme.contains("online.hegner.mwapigen:testwiki-api:1.0.0.20261210"), "coordinates with version");
		assertTrue(readme.contains("UnsupportedEndpointException"), "endpoint restriction note");
		assertTrue(readme.contains("pathfinderwiki.com"), "wiki coverage");
	}
}
```

- [ ] **Step 2: Run to verify it fails**

Run: `mvn -B test -Dtest=ReadmeTest`
Expected: FAIL (missing sections or signature mismatch).

- [ ] **Step 3: Complete the README template**

Ensure `GenReadme.rocker.raw` contains, rendered per config:
1. `# <name> MediaWiki API Client` + one-line description.
2. A table: `| Wiki | API URL |` row per configured wiki.
3. `## Installation` — Maven coordinates `online.hegner.mwapigen:<artifactId>:<version>` (version = the `version` arg).
4. `## Bot user setup` — numbered steps: create account; request bot flag (link `Special:BotPasswords` alternative mention); go to `Special:OAuthConsumerRegistration` on the wiki; propose a consumer, check "Owner-only"; grant rights (edit, move, delete as needed); copy consumer key/secret and access token/secret; note that the client takes the access token/secret pair.
5. `## Usage` — code blocks: import + `var api = new MWApi(Wiki.PF, "MyBot", token, secret);` then `api.getWikitext(PageRef.of("Main Page"))`, `api.edit(...)`, a fluent `{{PREFIX}}Query` example, note on automatic pagination, typed exceptions (`AAPIMissingPageException`).
6. `## Wiki restrictions` — explanation of `supportedWikis()` + `UnsupportedEndpointException` with an example catching it.
7. `## Model` — short section on `PageRef`, `PageTitle`, `NS`, `Interwiki`, `UserGroup`.

- [ ] **Step 4: Run to verify it passes**

Run: `mvn -B test -Dtest=ReadmeTest`
Expected: PASS.

- [ ] **Step 5: Regenerate both clients and eyeball READMEs**

Run: `java -jar target/api-generator-1.0.0.jar --config configs/ttrpghistory.yaml --skip-compile-check && head -50 output/ttrpghistory/README.md`
Expected: README reads well; commit any copy fixes.

- [ ] **Step 6: Commit**

```bash
git add -A && git commit -m "feat: complete generated readme"
```

---

### Task 14: Daily regeneration pipeline

**Files:**
- Create: `.github/workflows/regenerate.yml`
- Modify: `README.md` (document the pipeline + `repo:` config field)

**Interfaces:**
- Consumes: generator jar (built in the workflow), configs in `configs/`, `CLIENT_REPO_TOKEN` secret.
- Produces: daily workflow that, per config, regenerates with the committed version (detection pass), diffs, and if changed regenerates with the new version and pushes to the config's GitHub repo (creating the repo if missing).

- [ ] **Step 1: Write the workflow**

`.github/workflows/regenerate.yml`:
```yaml
name: Regenerate clients
on:
  schedule:
    - cron: "23 4 * * *"   # daily 04:23 UTC (off the :00 mark)
  workflow_dispatch:

permissions:
  contents: write

jobs:
  regenerate:
    runs-on: ubuntu-latest
    strategy:
      fail-fast: false
      matrix:
        config: [wikipedia, ttrpghistory]
    steps:
      - uses: actions/checkout@v5
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 21
          cache: maven
      - run: mvn -B -q package -DskipTests

      - name: Configure git
        run: |
          git config --global user.name "mwapi-generator-bot"
          git config --global user.email "bot@users.noreply.github.com"

      - name: Detect changes for ${{ matrix.config }}
        id: detect
        env:
          GH_TOKEN: ${{ secrets.CLIENT_REPO_TOKEN }}
        run: |
          REPO=$(grep -E '^repo:' configs/${{ matrix.config }}.yaml | awk '{print $2}')
          if [ -z "$REPO" ]; then REPO="${{ matrix.config }}-api"; fi
          echo "repo=$REPO" >> "$GITHUB_OUTPUT"
          gh repo view "$REPO" || gh repo create "$REPO" --public
          rm -rf client-clone
          git clone "https://x-access-token:${GH_TOKEN}@github.com/$REPO.git" client-clone
          if [ ! -f client-clone/pom.xml ]; then
            echo "changed=true" >> "$GITHUB_OUTPUT"
            exit 0
          fi
          COMMITTED_VERSION=$(cd client-clone && mvn -B -q help:evaluate -Dexpression=project.version -DforceStdout)
          mv client-clone/pom.xml /tmp/saved-pom.xml
          java -jar target/api-generator-*.jar \
            --config configs/${{ matrix.config }}.yaml \
            --out client-clone --date "${COMMITTED_VERSION##*.}" --skip-compile-check
          if [ -n "$(git -C client-clone status --porcelain)" ]; then
            echo "changed=true" >> "$GITHUB_OUTPUT"
          else
            echo "changed=false" >> "$GITHUB_OUTPUT"
          fi
          mv /tmp/saved-pom.xml client-clone/pom.xml

      - name: Regenerate and push ${{ matrix.config }}
        if: steps.detect.outputs.changed == 'true'
        env:
          GH_TOKEN: ${{ secrets.CLIENT_REPO_TOKEN }}
        run: |
          REPO=${{ steps.detect.outputs.repo }}
          TODAY=$(date +%Y%m%d)
          java -jar target/api-generator-*.jar \
            --config configs/${{ matrix.config }}.yaml \
            --out client-clone --date "$TODAY" --skip-compile-check
          (cd client-clone \
            && git add -A \
            && git commit -m "Regenerated for $(date +%F)" \
            && git tag "v$(mvn -B -q help:evaluate -Dexpression=project.version -DforceStdout)" \
            && git push --follow-tags origin main)
```

Note: `mvn help:evaluate` inside the clone requires maven on the runner (preinstalled on ubuntu-latest). The detection pass reuses the committed version's date part so the pom is byte-identical unless content changed.

- [ ] **Step 2: Document in README.md**

Append to `README.md`:
```markdown
## Daily regeneration

`.github/workflows/regenerate.yml` regenerates every client in `configs/`
daily and pushes to the GitHub repo named by the config's `repo:` field
(default `<name>-api`) if — and only if — the generated content changed.
Change detection regenerates with the committed client version first and
diffs; a clean diff means nothing changed and nothing is pushed.

Clients are versioned `<generatorVersion>.<yyyyMMdd>`. Dependency updates
flow in via Dependabot: the generated pom's dependency versions come from
this repo's pom properties, so a Dependabot bump here propagates to every
client on the next daily run.

Required secret: `CLIENT_REPO_TOKEN` — a PAT (or GitHub App token) with
write access to the client repos.
```

- [ ] **Step 3: Validate workflow syntax**

Run: `python3 -c "import yaml,sys; yaml.safe_load(open('.github/workflows/regenerate.yml'))" && echo OK`
Expected: `OK`.

- [ ] **Step 4: Commit**

```bash
git add -A && git commit -m "ci: daily client regeneration pipeline"
```

---

### Task 15: Final acceptance

**Files:**
- Modify: `README.md` (final polish if needed)

**Interfaces:**
- Consumes: everything.
- Produces: green `mvn verify`, byte-identical repeat runs, compiling clients for both configs.

- [ ] **Step 1: Full verify**

Run: `mvn -B verify`
Expected: BUILD SUCCESS, all unit tests pass.

- [ ] **Step 2: Regenerate both configs and compile**

Run:
```bash
java -jar target/api-generator-1.0.0.jar --config configs/ttrpghistory.yaml
java -jar target/api-generator-1.0.0.jar --config configs/wikipedia.yaml
```
Expected: both compile checks pass. (If wikipedia takes very long, that's fine — it fetches 7 wikis' full paraminfo.)

- [ ] **Step 3: Determinism check**

Run: `GEN_INTEGRATION=1 mvn -B test -Dtest=DeterminismTest`
Expected: PASS.

- [ ] **Step 4: Sanity-check a generated client's API surface**

Run: `ls output/ttrpghistory/src/main/java/online/hegner/mwapigen/ttrpghistory/api/generated/ | head -20 && grep -c "supportedWikis" output/ttrpghistory/src/main/java/online/hegner/mwapigen/ttrpghistory/api/generated/AAPIQuery.java`
Expected: module classes like `AAPIQuery`, `AAPIEdit`, `AAPIParse`, params dir with `NS.java`, `Interwiki.java`, `UserGroup.java`; `supportedWikis` count ≥ 1.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "docs: final acceptance complete"
```

---

## Self-review notes

- Spec coverage: config/CLI (P1 T2/T3), fetch (P1 T4), model + support sets (P1 T5), orchestration + special cases (P1 T6), templates (P1 T7), runtime (P1 T8), writer + pom/readme (P1 T9), both test configs (P1 T10), determinism (P2 T11), enforcement (P2 T12), README (P2 T13), pipeline + dependabot loop (P2 T14; dependabot.yml in P1 T1), final acceptance (P2 T15).
- Known risk: Part 1 Task 10's live generation against 7 wikis will surface merge/template bugs — that task is intentionally the debugging crucible; budget iterations there.
- Type consistency: `Config.load`/`version(datePart)`, `Generator(JsonSource)`, `APIModule.javaName(prefix, module)`, `APIParam.safeName`, `APIEnumValue.safeName`, `ProjectWriter.substitute(content, pkg, prefix)`, `ProjectWriter.formatJava` — used consistently across tasks.
