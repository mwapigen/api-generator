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

`.github/workflows/regenerate.yml` builds only the Paizo wiki client
(`ttrpghistory`) on every push to `main`; manual dispatch builds both
clients. Pull requests build both through `.github/workflows/ci.yml`. Those
runs compile the generated clients but do not touch the client repositories.

A GitHub release publishes the clients. The release tag (without a leading
`v`) becomes the project version before the generator is built, and the
pipeline pushes to the GitHub repo named by each config's `repo:` field
(default `<name>-api`) only when the generated content changed. Change
detection regenerates with the committed client version first and diffs; a
clean diff means nothing is pushed.

Nothing is pushed unless the regenerated client passes a clean
`mvn compile`; a failed compile check fails the job (the other configs
still run) and leaves the client repo at its last good version.

Clients are versioned `<releaseVersion>.<yyyyMMdd>`. Dependency updates
flow in via Dependabot: the generated pom's dependency versions come from
this repo's pom properties, so a Dependabot bump here propagates to the
next published client.

Required secret: `CLIENT_REPO_TOKEN` — a PAT (or GitHub App token) with
write access to the client repos.
