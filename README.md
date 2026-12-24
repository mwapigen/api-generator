# mediawiki-api-generator

Generates standalone Maven client libraries for MediaWiki APIs from a YAML
config listing the wikis to cover (`configs/*.yaml`). One run fetches
paraminfo/siteinfo from every configured wiki, merges them into a single
typed Action API client, optionally generates typed REST API endpoints from
OpenAPI specs discovered through a discovery endpoint, and writes a complete
Maven project — per-site module support is enforced at runtime via
`supportedSites()`. Design doc:
`docs/superpowers/specs/2026-12-10-mediawiki-api-generator-design.md`.

```
mvn -B clean package -DskipTests
java -jar target/api-generator-*.jar \
     --config configs/ttrpghistory.yaml --cache-dir .cache/api
```

The shaded jar's manifest supplies the `--add-opens/--add-exports` flags
required by google-java-format. `--cache-dir` caches API responses by URL
hash to speed up repeated runs during development; `--skip-compile-check`
skips the post-generation `mvn clean compile` of the generated client.

## Available clients

Generated client repositories:

- [ttrpghistory-api](https://github.com/mwapigen/ttrpghistory-api) — PathfinderWiki and StarfinderWiki
- [wikipedia-api](https://github.com/mwapigen/wikipedia-api) — English Wikipedia, English Wiktionary, German Wikipedia, French Wikipedia, Wikimedia Commons, Wikidata, Meta-Wiki, and MediaWiki.org

If you need a client for a specific wiki that is not covered yet, please
[create an issue](https://github.com/mwapigen/api-generator/issues) describing
the wiki and the APIs you need.

## REST API generation

Each wiki entry has a base `url` and optional paths; defaults are
`/w/api.php` for the Action API and `/w/rest.php` for the REST discovery
base:

```yaml
name: wikipedia
artifactId: wikipedia-api
wikis:
  - name: EN
    url: https://en.wikipedia.org
    actionPath: /w/api.php            # optional; default
    restDiscoveryPath: /w/rest.php    # optional; default
rest:
  groups: [default]                   # optional; default is [default]
```

The REST discovery URL for a wiki is
`<url><restDiscoveryPath>/specs/v0/discovery` (for example
`https://www.mediawiki.org/w/rest.php/specs/v0/discovery`). REST generation
is enabled by the `rest` section. The generator fetches each configured
site's discovery document, keeps modules whose `info.groups` match the
configured groups, fetches each module's OpenAPI spec, and generates. Modules
from discovery 1.0 documents without `info.groups` metadata are included
regardless of the configured group filter.

- typed endpoint classes under `rest.endpoints.<module>` (operation static
  `create(...)` factories, fluent optional parameters, `body(...)` for JSON
  requests, typed response decoding);
- request/response models under `rest.models.<module>`; structurally identical
  models shared across operations/modules are merged into `rest.models.common`
  (for example the repeated license response objects become `License`).

REST operations share the Action API's `common.HttpTransport`, HTTP client,
OAuth bearer token, retry strategy, Jackson mapper, and JSpecify nullness
annotations. Generated code is split by usage: shared runtime classes live in
the root/`common` packages, Action-only classes live under `action/`, and
REST-only classes live under `rest/`. When `rest` is omitted, generation is
Action-only.

## Client builds and releases

`.github/workflows/test.yml` runs on every push. It compiles and tests the
generator (`mvn verify`), generates `ttrpghistory`, and compiles and tests
that generated client. It does not touch the client repositories.

`.github/workflows/regenerate.yml` runs weekly and on manual dispatch. It
generates every `configs/*.yaml` client, compares the generated tree with
the client repository's `main` branch ignoring the Maven version, and
pushes a new commit and version tag only when the generated content
changed. Client repositories are always `mwapigen/<artifactId>`.

Nothing is pushed unless the regenerated client passes a clean
`mvn test`; a failed compile or test check fails the job (the other configs
still run) and leaves the client repo at its last good version.

Clients are versioned `<generatorVersion>.<yyyyMMdd>`. Dependency updates
flow in via Dependabot: the generated pom's dependency versions come from
this repo's pom properties, so a Dependabot bump here propagates to the
next regenerated client.

Required secret: `CLIENT_REPO_TOKEN` — a PAT (or GitHub App token) with
write access to the client repos.
