# mediawiki-api-generator

Generates standalone Maven client libraries for MediaWiki APIs from a YAML
config listing the wikis to cover (`configs/*.yaml`). One run fetches
paraminfo/siteinfo from every configured wiki, merges them into a single
typed client, and writes a complete Maven project — per-site module
support is enforced at runtime via `supportedSites()`. Design doc:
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

## Client builds and releases

`.github/workflows/regenerate.yml` builds both clients on every push to
`main`, on pull requests through `.github/workflows/ci.yml`, and on manual
dispatch. Those runs compile the generated clients but do not touch the
client repositories.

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
