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

```bash
java -jar target/api-generator-*.jar \
  --config configs/ttrpghistory.yaml \
  --out output/ttrpghistory \
  --cache-dir .cache/api
```

- Plain `java -jar` works: the shade manifest supplies the `--add-opens`/`--add-exports` flags needed by google-java-format.
- Generation runs `mvn clean compile` in the output unless `--skip-compile-check` is passed. The Wikipedia build can take 20–30+ minutes; use `--skip-compile-check` while iterating, then compile once.
- Quick generated-client compile without Checker overhead: `mvn -f output/<name>/pom.xml -P '!nullness' clean compile`. Omit the profile for the full nullness-checked build.
- `--date yyyyMMdd` overrides the client version; `--cache-dir` caches raw MediaWiki responses by URL hash.
- `output/` and `.cache/` are gitignored. Never hand-edit generated output; change templates and regenerate.
- `ProjectWriter.write` deletes `--out` before writing. Do not point it at a directory you want to preserve.
- Keep `EN_WIKTIONARY` in `configs/wikipedia.yaml`; do not revert it.

## Architecture

- Entry point: `Main` (picocli) → `Config` → `Generator` → `ProjectWriter`.
- `Generator` fetches siteinfo/paraminfo (paraminfo batched up to 50 modules per request), walks the module graph, injects documentation from `meta=allmessages`, and applies special cases.
- `model/`: `APIInfo` merges NS/Interwiki/UserGroup; `APIModule` merges modules and extracts page/continue/limit parameters; `APIParam` merges parameters and derives Java names.
- `src/main/resources/runtime/**`: static runtime classes copied with `{{PACKAGE}}`/`{{PREFIX}}` substitution only; not formatter-processed.
- `src/main/rocker/**/*.rocker.raw`: generated modules/enums/README; rendered then formatted with google-java-format AOSP.
- `ProjectWriter.RUNTIME_TEMPLATES` is a hardcoded manifest. Adding/removing a runtime template requires updating it and `ProjectWriterTest` (currently expects 44 generated Java files in the test project).

## Generated-code invariants

- Per-parameter/value site support is enforced: `GenParam` emits `supportedSites`, `GenModule.buildRequest` calls `ctx.checkSupported`, and `UnsupportedParameterException` is non-retryable.
- `PageCache` is per executor, bounded/expiring, and configurable through `ApiExecutor`/`MediaWikiClient` constructors. `Site` has no caches; do not reintroduce global page caches.
- Retry is pluggable through `RetryStrategy` (`Retry.DEFAULT`, `Retry.of`). Do not hardcode `Retry.times` in the executor.
- Binary parameters (`UPLOAD` type) use `RequestContext.addFileParameter` multipart uploads. Never serialize `byte[]` with `toString()`.
- `GenNS` must use `Map.ofEntries`; `Map.of` is limited to 10 pairs.
- `GenModule.mapReduce` guards empty multi-submodule lists before reducing.
- `PageTitle` normalizes underscores/fragments and includes interwiki in `compareTo`; NS/Interwiki lookups are case-insensitive.
- Generated poms enable Checker Framework nullness by default and currently compile with zero warnings. Only two necessary suppressions remain (`unchecked` response cast, bound `this::addSuppressed`); avoid adding new ones.
- Required generated module fields are initialized by the private constructor; `create(...)` delegates to it.

## Template-editing quirks

- In Rocker `.raw` files, escape literal `@` as `@@`.
- When a Rocker expression is followed by more Java syntax, delimit it: `@(param.getLocalName()).stream()`, not `@param.getLocalName().stream()`.
- Runtime `.tpl` files are plain text with only `{{PACKAGE}}` and `{{PREFIX}}` substitution.

## Tests and CI

- `ResponseTemplateTest` compiles runtime/response templates in a temp tree and deserializes fixtures from `src/test/resources/responses`. It excludes `ApiExecutor`, `MediaWikiClient`, `Module`, `Submodule`, and `TokenModule`; those are covered by generated-client compilation.
- `ProjectWriterTest` asserts generated layout, file count, support checks, upload handling, and README details.
- `DeterminismTest` and network cases in `EnforcementTest` require `GEN_INTEGRATION=1`; they are skipped by default.
- CI `build` runs `mvn verify` on push/PR; `generated-clients` runs on PRs. The `Clients` workflow builds both configs on pushes to `main` and only pushes to the client repos on a published GitHub release. Do not assume `mvn verify` validates generated clients.
- `docs/superpowers/` contains design/plan background, not authoritative commands.
