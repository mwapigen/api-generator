# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2027-01-02

### Added

- Added `MWTitle.of(Interwiki, NS, String, String)` and
  `MWTitle.fromSemanticId(String)` for parsing Semantic MediaWiki object IDs
  (`TITLE#NAMESPACE_ID#INTERWIKI#HASH`). `MWTitle.of(String)` parses strings
  containing exactly three `#` characters via `fromSemanticId`.
- Added typed `SmwbrowseResponse` deserialization for Semantic MediaWiki's
  `action=smwbrowse` results, including `SMWPropertyType`, `SMWDataItem`,
  `SMWPropertyData`, `SMWSubject`, `SMWGeoCoord` and `WikiDate`. Subobject
  (`sobj`) entries replace data items referencing their subject ids, and data
  item values are converted according to their type. These runtime classes are
  only emitted into generated clients that support the `smwbrowse` module.
- Generated READMEs now include each site's MediaWiki version and its installed
  extension versions. Action endpoint classes provided by an extension include
  the extension name and resolved version in their class javadoc.
- Generated repositories now include a `.gitignore` ignoring `/target/`,
  `/.settings`, `.classpath`, and `.project`.
- Added the sealed `MWTitleLike` interface with the shared non-static title
  operations of `MWTitle`; both `MWTitle` and `PageTitle` implement
  `MWTitleLike`, and `PageTitle` no longer extends `MWTitle`. `MWTitle` is now
  a final class (merging `MWTitleImpl`) and its `withNS` returns `MWTitle`.

### Changed

- Added `ActionClient.getDisplayTitle` and `ActionClient.getDisplayTitles`
  for `MWTitleLike` values (using `prop=info&inprop=displaytitle`) with
  per-page caching in `PageCache`.
- Removed the Action API convenience delegates from `MediaWikiClient` and the
  `PageRef` creation helpers from `ActionClient`/`ActionExecutor`; use
  `client.action()` for Action API helpers and the static `PageRef.of`/`PageRef.create`
  functions for page references.
- Generated clients are now delomboked during generation: the emitted sources,
  `pom.xml`, and `module-info.java` contain no Lombok dependency, imports, or
  annotations. Templates and runtime sources still use Lombok internally.
- Removed raw-type and unchecked warnings from generated runtime APIs and
  test reflection helpers.
- Generated `package-info.java` and `module-info.java` files now include
  package and module Javadoc comments and are rendered from Rocker templates
  instead of inline string builders.
- Generated modules now return `Module.Builder` from `builder()` instead of
  exposing a private nested implementation type, and `module-info.java`
  requires `httpclient5` and `httpcore5` transitively so generated clients can
  access types appearing in public API signatures.
- Replaced deprecated Commons Lang, Jackson and HttpClient API calls in the
  generator and generated runtime with their current equivalents, keeping
  generated clients free of deprecation warnings.
- Generated sources are now post-processed with google-java-format's
  `RemoveUnusedImports` before formatting, removing imports that are no longer
  needed.
- Generated runtime no longer uses Lombok `@SneakyThrows`; checked API failures
  are declared and propagated explicitly (`ApiException` for the Action API,
  `IOException` for REST).
- Generated clients are now named JPMS modules (`module-info.java` exporting
  all generated packages and opening them to Jackson). This allows submodule
  `*Module` interfaces in `action.parameters` to be sealed over the final
  generated module classes in `action.modules`.
- When regenerating in a git repository, `ProjectWriter` now removes tracked and
  untracked non-ignored files (via `git ls-files`), preserving `.git`,
  `config.yaml`, and any files ignored by git (such as `/target/` and Eclipse
  project metadata).
- Removed MediaWiki response caching from `.github/workflows/regenerate.yml`
  so that client regeneration workflows always fetch fresh API schemas and
  detect upstream MediaWiki changes.

## [0.2.0] - 2026-12-22

### Changed

- Refined the generated client API around a sealed, site-bound `PageRef` hierarchy
  (`PageId`, `PageTitle`, `PageRefFull`) and `MWTitle` under `common.pageref`.
- Split generated runtime code into shared `common`, Action-only `action`, and
  REST-only `rest` packages.
- Improved REST model naming and common-model merging.
- Updated generator dependencies and build configuration.
- Moved client configuration and regeneration triggers into the client
  repositories. Generated clients now include a weekly/manual
  `.github/workflows/regenerate.yml` that pulls the latest generator,
  preserves the client-owned `config.yaml`, pushes using `GITHUB_TOKEN`, and
  dispatches publishing explicitly; the generator no longer owns client
  configs or starts client pipelines.

## [0.1.0] - 2026-12-16

### Added

- Initial MediaWiki API client generator with typed Action API modules,
  parameters, response models, site support checks, retries, and per-executor
  page caching.
- REST API client generation from per-site OpenAPI discovery documents, sharing
  the Action API HTTP transport, authentication, retry strategy, and JSON mapper.
- Generated Maven projects including README, Apache 2.0 license, nullness-checked
  build profile, and Sonatype Central publishing workflow.
- Deterministic generation and weekly client regeneration pipeline.
