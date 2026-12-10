# MediaWiki API Generator — Design

Date: 2026-12-10

## Goal

A Java 21 Maven project (`online.hegner.mwapigen:api-generator`) that generates a
complete Maven client library for the MediaWiki API of an arbitrary set of
wikis. The generator is controlled via a simple CLI reading a YAML config. The
output is a full Maven project (groupId `online.hegner.mwapigen`, artifactId from
config) containing a generated, typed API client plus a portable runtime.

Inspiration: `../bots-parent/bots/src/main/java/io/github/pfwikis/bots/common/api/generator`
(target output similar to `.../api/generated`).

## Decisions (from brainstorming)

- **Config**: YAML file (path passed on CLI). Lists wikis (name + api.php URL),
  artifactId, optional groupId, base package, class prefix.
- **Architecture**: single generator project; the client runtime (executor,
  model, responses) ships as *static templates* copied into each generated
  project (Approach A). Generated clients are standalone.
- **Multi-wiki**: one `Wiki` enum per config; shared `NS`/`Interwiki`/
  `UserGroup` enums merged (union) across all configured wikis' siteinfo.
- **Endpoint enforcement**: generated modules carry their supported-wiki set;
  the runtime executor rejects requests to wikis that don't support the
  module/parameter (runtime check, single class hierarchy — no per-wiki
  variants).
- **Auth**: OAuth bearer token (as in bots-parent). No bot-login flows.
- **Responses**: ported typed response classes (QueryResponse, EditResponse,
  ParseResponse, IResponse with continuation merging, wrapped response,
  exceptions).
- **Templating**: Rocker (`.rocker.raw`) + google-java-format, as bots-parent.
- **Testing**: generator unit tests for pure logic; acceptance check = run
  generator on both configs, then compile the generated projects
  (`mvn compile`). No live-network tests.
- **Output location**: `output/<config-name>/` inside this repo, git-ignored.

## Project structure (generator)

```
mediawiki-api-generator/
├── pom.xml                       # online.hegner.mwapigen:api-generator, Java 21
├── configs/
│   ├── wikipedia.yaml
│   └── ttrpghistory.yaml
├── .gitignore                    # output/
├── src/main/java/online/hegner/mwapigen/apigen/
│   ├── Main.java                 # picocli CLI: --config <file> [--out <dir>]
│   ├── Config.java               # YAML model (name, artifactId, groupId, package, classPrefix, wikis)
│   ├── Generator.java            # orchestration (port of APIGenerator)
│   ├── fetch/                    # siteinfo/paraminfo fetching + JSON DTOs
│   ├── model/                    # APIModule, APIParam, APIEnumValue, APIInfo (ported)
│   └── project/                  # ProjectWriter: pom.xml + runtime template copy
├── src/main/resources/runtime/   # static runtime templates (package name substituted)
│   ├── AAPI.java, MWApi.java, Wiki.rocker.raw (generated), model/, responses/
└── src/main/resources/templates/ # GenModule.rocker.raw, GenParam.rocker.raw, GenNS.rocker.raw,
                                  # GenInterwiki.rocker.raw, GenUserGroup.rocker.raw, GenWiki.rocker.raw
```

## Config format

```yaml
name: wikipedia                  # also default output dir name
artifactId: wikipedia-api        # required
groupId: online.hegner.mwapigen     # optional, default online.hegner.mwapigen
package: online.hegner.mwapigen.wikipedia   # optional, default online.hegner.mwapigen.<name>
classPrefix: AAPI                # optional, default "AAPI"
repo: mwapigen/wikipedia-api     # optional, target GitHub repo for the daily
                                 # pipeline; default <name>-api
wikis:
  - name: EN                     # Java enum constant name
    url: https://en.wikipedia.org/w/api.php
  - name: DE
    url: https://de.wikipedia.org/w/api.php
```

`configs/wikipedia.yaml` covers the major MediaWiki sites: en/de/fr
Wikipedia, commons.wikimedia.org, www.wikidata.org, meta.wikimedia.org,
www.mediawiki.org.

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

## Generation pipeline

1. **Load config**, validate (≥1 wiki, unique names, valid URLs).
2. **Fetch siteinfo** from every wiki
   (`action=query&meta=siteinfo&siprop=namespaces|interwikimap|usergroups&format=json&formatversion=2`).
   Merge across wikis into shared enums:
   - `NS`: union by namespace id; canonical name from first wiki, per-wiki
     alias names kept as `Map<Wiki,String>` when they differ.
   - `Interwiki`: union of prefixes, sorted, deduplicated.
   - `UserGroup`: union, sorted, deduplicated.
3. **Fetch paraminfo from every wiki**, recursively from `main`:
   - For each module path, collect definitions from all wikis that have it.
   - Filter deprecated/internal modules and parameters **per wiki** (a module
     deprecated on one wiki but live on another stays, minus its deprecated
     parameters there).
   - Model union: parameters merged by name; type conflicts resolved by
     preferring the "widest" (e.g. enum value superset, or fall back to
     String if incompatible).
4. **Compute per-wiki support sets**: each `APIModule` and `APIParam` records
   the `EnumSet<Wiki>` of wikis whose paraminfo contains it (non-deprecated).
   Enum values likewise record the wikis that offer them; enum values offered
   by no wiki are dropped.
5. **Render**:
   - `<prefix><Module>` classes (Rocker `GenModule` template) implementing
     the runtime's module interface; each exposes
     `public Set<Wiki> supportedWikis()`.
   - Enum classes per parameter (`GenParam`), `NS`, `Interwiki`, `UserGroup`,
     and the `Wiki` enum (`GenWiki`).
   - Static runtime files copied from `src/main/resources/runtime/` with the
     configured package name and class prefix substituted.
   - `pom.xml` for the generated project (Jackson 3 `tools.jackson.*`,
     Apache HttpClient 5, Lombok, commons-lang3; Java 21).
   - Format all generated Java with google-java-format (AOSP style, tabs),
     falling back to unformatted output with a warning on failure.
6. **Write project** to `output/<name>/` (or `--out` path).

### Special cases (ported from bots-parent)

- All paraminfo-provided enums (useskin, contentmodel, errorformat, …) are
  merged across wikis by the general rule: union of values, each value
  carrying the set of wikis that offer it.
- Parameters that are effectively enums but whose values paraminfo does not
  provide get their values from other endpoints and become shared enums:
  namespace params ← `siprop=namespaces` (`NS`), group params ←
  `siprop=usergroups` (`UserGroup`), interwiki params ← `siprop=interwikimap`
  (`Interwiki`), `query+pageprops` prop ← `list=pagepropnames` (`PageProp`).
- Deliberately left as plain strings: language codes (`uselang`, `variant` —
  ~400 values, server-validated) and tags (user-creatable at runtime, a
  generated enum would go stale).
- `query+pageprops` prop parameter → enum built from the wiki's
  `list=pagepropnames` (union across wikis).
- Parameters whose enum values are exactly the user-group set → use shared
  `UserGroup` enum.
- Page-setter extraction: `parse`, `query` (titles, multi), `edit`,
  `protect`, `delete`, `query+categorymembers`, `query+imageusage` take
  `ContainsPageRef` instead of raw title/pageid params.
- Continue/limit extraction for pagination-aware modules.
- Java keyword sanitizing for parameter names and enum constant names
  (`continue` → `_continue`, digits prefixed, non-identifier chars mapped).

## Per-wiki endpoint enforcement

- Each generated module class has
  `public Set<Wiki> supportedWikis()` returning the generation-time computed
  set.
- The runtime executor (`AAPI.run`, `AAPI.complexRun`) validates before
  building the request: every module in the request (including submodules)
  must be supported by the target wiki; otherwise throw
  `UnsupportedEndpointException(module, wiki)` with a message naming both.
- Submodule enum values unsupported on the target wiki produce the same
  exception when the request is built.
- Rationale: single fluent class hierarchy (usable across wikis) with
  fail-fast validation; compile-time per-wiki types were rejected as they
  explode the API surface.

## Generated client project

```
output/<name>/
├── pom.xml                       # online.hegner.mwapigen:<artifactId>, Java 21
└── src/main/java/<package>/
    ├── Wiki.java                 # enum: one constant per configured wiki + api URL
    ├── MWApi.java                # convenience: getWikitext, exists, getPageProperties, edit, run
    ├── AAPI.java                 # executor: HTTP (HttpClient 5), OAuth bearer header,
    │                             #   pagination (continue), token cache, retry, support check
    ├── api/model/                 # PageRef, PageTitle, ContainsPageRef, AAPIModule,
    │                             #   AAPISubmodule, AAPITokenModule, AAPIExceptions
    ├── api/responses/            # AAPIWrappedResponse, IResponse, QueryResponse,
    │                             #   EditResponse, ParseResponse, DeleteResponse, ...
    └── api/generated/            # <prefix>Query, <prefix>Edit, ... and params/ enums
```

Runtime behavior (ported from bots-parent's `AAPI`): JSON formatversion 2,
errorformat plaintext; warnings logged; errors mapped to typed exceptions
(`AAPIException`, `AAPIMissingPageException`, multi-error variant); automatic
continuation pagination when the module supports it; token cache per token
type with re-fetch on `badtoken`; retry with backoff on transient errors.
The `anti-protection` header and bots-parent's `Wiki` hardcoding are
**not** ported. Interwiki→wiki linkage is derived from the fetched
interwikimap itself: each interwiki entry carries its target URL
(e.g. `https://pathfinderwiki.com/wiki/$1`); the generator matches that
host against the configured wikis' API URL hosts, so `pfw` automatically
points to `Wiki.PF`. Interwikis matching no configured wiki (Wikipedia,
Google, …) stay plain entries. No config field needed.

## Error handling (generator)

- Config errors (missing artifactId, no wikis, duplicate names): fail fast
  with message pointing at the config file.
- Network/parse failure for any wiki: fail the run with wiki name + URL.
- A wiki lacking a module is not an error (partial support is expected).
- google-java-format failure: warn, write unformatted source.

## Testing

1. **Generator unit tests** (no network): YAML config parsing + validation;
   module name derivation (`query+categorymembers` → `QueryCategorymembers`
   with prefix); enum constant sanitizing (keywords, digits, collisions);
   wiki-support set computation; parameter merge logic.
2. **Acceptance check** (manual/CI step, network required for generation
   only): run generator on both configs, then
   `mvn -f output/<name>/pom.xml compile` — both projects must compile.
   This also validates the static runtime templates.

## Distribution: README, versioning, pipeline, dependabot

The generator is assumed to live as a GitHub project that publishes each
generated client to its own GitHub repo.

### Generated README.md

Each client project gets a detailed README rendered from a Rocker template
(per-config), containing:
- Coverage: wiki names + API URLs, Maven coordinates and version.
- Bot user setup: creating a bot account, and — for the OAuth-bearer auth
  this client uses — creating an *owner-only OAuth consumer* on the wiki
  (Special:OAuthConsumerRegistration), mapping the resulting tokens to the
  `AAPI`/`MWApi` constructor parameters.
- Usage: instantiating `MWApi`, fluent request building with generated
  modules, automatic pagination, typed error handling, per-wiki endpoint
  restrictions, `PageRef`/`PageTitle` model, response classes.

### Determinism

Generated output must be byte-identical across runs given the same inputs
(same day, same generator build): no timestamps, all module/enum ordering
sorted deterministically. The only varying input is the version string.
This is the basis of change detection.

### Version scheme

Client version = `<generatorVersion>.<yyyyMMdd>` (e.g. `1.0.0.20261210`).
`generatorVersion` is the generator's own pom version, injected at generator
build time via a filtered resource property, and stamped into the generated
pom and README.

### Daily regeneration pipeline

`.github/workflows/regenerate.yml` (GitHub Actions):
- Runs daily via cron, plus `workflow_dispatch` for manual triggers.
- For each config in `configs/`:
  1. Clone the client repo (name configurable in the YAML, default
     `<config-name>-api`; created empty via `gh` on first run).
  2. **Change detection**: regenerate into the clone using the currently
     committed client version, then `git status --porcelain`. Because output
     is deterministic and the version is held fixed, any diff means real
     content changed (wiki API drift, generator change, or dependency bump).
  3. If changed: regenerate with the new version
     `<generatorVersion>.<today>`, commit, tag, push.
- Push credentials: repository secret (PAT or GitHub App token with write
  access to the client repos).
- A standard CI workflow (`.github/workflows/ci.yml`) builds the generator,
  runs unit tests, and compiles both generated clients on PRs.

### Dependabot

`.github/dependabot.yml` with `package-ecosystem: maven` on the generator
pom. The generated pom's dependency versions are *not hardcoded in the
template*: they are version properties of the generator's own pom (e.g.
`jackson.version`), substituted into the pom template via Maven resource
filtering. Loop: Dependabot bumps a generator pom property → PR merges →
next daily run emits clients with the new versions → change detection fires
→ updated clients are pushed automatically.

## Out of scope

- Publishing the generated clients to Maven Central.
- Bot-password/clientlogin auth flows.
- Live integration tests against real wikis.
- Response classes for every module (only the ported set: query, edit,
  parse, delete, upload, userrights, userbymail, semantic* where present).
