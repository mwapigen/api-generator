# AGENTS.md

## Build and verify

- Java 21 + Maven. There is no Maven wrapper: use `mvn`.
- Root `pom.xml` version is `0.0.0-SNAPSHOT`; the release workflow overrides it from the release tag (leading `v` stripped) before building.
- `mvn -B verify` runs generator/template tests only. It does **not** generate or compile the client projects.
- Rebuild the CLI after touching `src/main/resources/runtime/**` or `src/main/rocker/**`:
  `mvn -q -DskipTests clean package`
  The shaded jar is `target/api-generator-*.jar`; generation reads templates from it.
- Run one test:
  `mvn -B -Dtest=ResponseTemplateTest#pageTitleNormalizesNamespacesAndInterwikiCaseInsensitively test`

## Generate clients

Client repositories own their config as `config.yaml` and the generated
`.github/workflows/regenerate.yml` pipeline; this repository does not keep
per-client configs or start client pipelines. For local generation, point
`--config` at a client checkout's `config.yaml`, or use the test fixture:

```bash
java -jar target/api-generator-*.jar \
  --config src/test/resources/config-valid.yaml \
  --out output/testwiki \
  --cache-dir .cache/api
```

- **After each change you must regenerate output/ttrpghistory and output/wikipedia and compile+test them.** Rebuild the CLI first, then regenerate and test both clients:
  ```bash
  mvn -q -DskipTests clean package
  java -jar target/api-generator-*.jar --config output/ttrpghistory/config.yaml --out output/ttrpghistory --cache-dir .cache/api --skip-compile-check
  mvn -f output/ttrpghistory/pom.xml clean test
  java -jar target/api-generator-*.jar --config output/wikipedia/config.yaml --out output/wikipedia --cache-dir .cache/api --skip-compile-check
  mvn -f output/wikipedia/pom.xml clean test
  ```
- Local test client quick generation (`output/testwiki` from `src/test/resources/config-valid.yaml`):
  ```bash
  java -jar target/api-generator-*.jar --config src/test/resources/config-valid.yaml --out output/testwiki --cache-dir .cache/api --skip-compile-check
  mvn -q -f output/testwiki/pom.xml -P '!nullness' clean compile
  ```
- Plain `java -jar` works: the shade manifest supplies the `--add-opens`/`--add-exports` flags needed by google-java-format.
- Generation runs `mvn clean compile` in the output unless `--skip-compile-check` is passed. Large clients like Wikipedia can take 20–30+ minutes; use `--skip-compile-check` while iterating, then compile once.
- Quick generated-client compile without Checker overhead: `mvn -f output/<name>/pom.xml -P '!nullness' clean compile`. Omit the profile for the full nullness-checked build.
- `--date yyyyMMdd` overrides the client version; `--cache-dir` caches raw MediaWiki responses by URL hash.
- `output/` and `.cache/` are gitignored. Never hand-edit generated output; change templates and regenerate.
- In git repositories, `ProjectWriter` removes tracked and untracked non-ignored files (via `git ls-files --cached --others --exclude-standard`) before regenerating, preserving `.git`, `config.yaml`, and all git-ignored files (e.g. `target/`, Eclipse metadata). In non-git directories, it cleans everything except `config.yaml`.

## Architecture

- Entry point: `Main` (picocli) → `Config` → `Generator` → `ProjectWriter`.
- `Generator` fetches siteinfo/paraminfo (paraminfo batched up to 50 modules per request), walks the module graph, injects documentation from `meta=allmessages`, applies special cases, and builds the REST OpenAPI model when the config has a `rest:` section (`groups`); each wiki has a base `url` plus optional `actionPath` (default `/w/api.php`) and `restDiscoveryPath` (default `/w/rest.php`, discovery at `<path>/specs/v0/discovery`).
- `model/`: `APIInfo` merges NS/Interwiki/UserGroup; `APIModule` merges modules and extracts page/continue/limit parameters; `APIParam` merges parameters and derives Java names. `rest/`: discovery/OpenAPI ingestion and REST model builder.
- `src/main/resources/runtime/**`: static runtime classes copied with `{{PACKAGE}}` substitution only; not formatter-processed.
- `src/main/rocker/**/*.rocker.raw`: generated modules/enums/README; rendered then formatted with google-java-format AOSP.
- `ProjectWriter.RUNTIME_TEMPLATES` is a hardcoded manifest. Adding/removing a runtime template requires updating it and `ProjectWriterTest` (currently expects 58 generated Java files in the test project).

## Changelog

- Keep `CHANGELOG.md` up to date based on the root `pom.xml` version: add changes under the section matching the current `<version>`, and add or bump that section when the pom version changes.
- `CHANGELOG.md` is copied verbatim into every generated client project by `ProjectWriter`; do not add a separate template copy.

## Generated-code invariants

- Per-parameter/value site support is enforced: `GenParam` emits `supportedSites`, `GenModule.buildRequest` calls `ctx.checkSupported`, and `UnsupportedParameterException` is non-retryable.
- One shared `common.HttpTransport` owns HTTP/client/retry/JSON/auth for both Action and REST. Do not add another HTTP client stack or have REST create its own client.
- Package layout: shared classes live in root/`common`; Action-only classes live under `action` (`action.modules`, `action.parameters`, `action.responses`, `action.common`); REST-only classes live under `rest` (`rest.endpoints.<module>`, `rest.models.<module>`, `rest.models.common`), preserving the relative structure. `RestModelBuilder` merges structurally identical REST models into `rest.models.common` and rewrites references/imports. Generated clients are named JPMS modules (`module-info.java` exporting all generated packages), so submodule selector enums in `action.parameters` can have nested sealed `*Module` interfaces permitting the final module classes in `action.modules`; module-info is generated by `ProjectWriter` and must be updated when module requirements change.
- `PageCache` is per executor, bounded/expiring, and configurable through `ActionExecutor`/`MediaWikiClient` constructors. `Site` has no caches; do not reintroduce global page caches.
- Retry is pluggable through `RetryStrategy` (`Retry.DEFAULT`, `Retry.of`). Do not hardcode `Retry.times` in the executor.
- Binary parameters (`UPLOAD` type) use `RequestContext.addFileParameter` multipart uploads. Never serialize `byte[]` with `toString()`.
- `GenNS` must use `Map.ofEntries`; `Map.of` is limited to 10 pairs.
- `GenModule.mapReduce` guards empty multi-submodule lists before reducing.
- `PageTitle` normalizes underscores/fragments and includes interwiki in `compareTo`; NS/Interwiki lookups are case-insensitive.
- Generated sources are rendered with Lombok in templates/runtime, then `ProjectWriter` runs Lombok's delombok and strips the remaining Lombok helpers/imports before writing. The final client sources, `pom.xml`, and `module-info.java` must not reference Lombok or ship `lombok.config`; `Exceptions.sneakyThrow` replaces `lombok.Lombok.sneakyThrow` for `@SneakyThrows`, and `@NonNull` annotations are removed after delombok emits its null checks.
- Generated poms enable Checker Framework nullness by default. Existing suppressions are limited to the `unchecked` response cast, the bound `this::addSuppressed`, and `Exceptions.sneakyThrow`; avoid adding new ones. Generated `action.parameters` value enums are skipped with `-AskipDefs` because large constant tables (e.g. Wikipedia) make Checker flow analysis take tens of minutes; keep the rest checked.
- Required generated module fields are initialized by the private constructor; `create(...)` delegates to it.
- REST generation is enabled by top-level `rest.groups` and discovers specs per site from `url + restDiscoveryPath + /specs/v0/discovery`; do not add explicit spec URL lists or a duplicate REST runtime.
- Generated clients include `.github/workflows/publish.yml`, which runs only on `main`, compiles/tests, and deploys to Sonatype Central using `SONARTYPE_DEPLOY_SECRET`, importing a permanent signing key from `GPG_PRIVATE_KEY` and passing its passphrase via `GPG_PASSPHRASE` / `MAVEN_GPG_PASSPHRASE`; the generated pom's `release` profile supplies sources, javadoc, GPG signing, and `central-publishing-maven-plugin`.
- Generated clients also include `.github/workflows/regenerate.yml`, a weekly/manual workflow on `main` that checks out the latest `mwapigen/api-generator` from `main`, builds it, regenerates from the client repository's `config.yaml`, compares content ignoring the Maven version, compiles/tests, and pushes a new version only when content changed. It preserves `config.yaml`, pushes with `GITHUB_TOKEN` (`contents: write`), commits with message `Version <yyyyMMdd>` to `main`, and explicitly dispatches `publish.yml` (`actions: write`) because `GITHUB_TOKEN` pushes do not trigger push workflows.

## Template-editing quirks

- In Rocker `.raw` files, escape literal `@` as `@@`.
- When a Rocker expression is followed by more Java syntax, delimit it: `@(param.getLocalName()).stream()`, not `@param.getLocalName().stream()`.
- Runtime `.tpl` files are plain text with only `{{PACKAGE}}` substitution.

## Tests and CI

- `ResponseTemplateTest` compiles runtime/response templates in a temp tree and deserializes fixtures from `src/test/resources/responses`. It excludes `ActionExecutor`, `ActionClient`, `MediaWikiClient`, `Module`, `Submodule`, and `TokenModule`; those are covered by generated-client compilation.
- `RestModelBuilderTest` covers discovery/group filtering and OpenAPI model mapping; `RestTemplateTest` compiles generated REST endpoint/model code and runs it against a local mock HTTP server.
- `ProjectWriterTest` asserts generated layout, file count, support checks, upload handling, and README details.
- `DeterminismTest` and network cases in `EnforcementTest` require `GEN_INTEGRATION=1`; they are skipped by default.
- The `Test` workflow runs on every push: `mvn verify`, generate the test client from `src/test/resources/config-valid.yaml`, then compile and test it (`mvn test`). Client repositories run their own `Regenerate` workflow to pull the latest generator and push new client versions only when content differs from `main` (ignoring the Maven version). Do not assume `mvn verify` validates generated clients.
- `docs/superpowers/` contains design/plan background, not authoritative commands.
