# mediawiki-api-generator

Generates standalone Maven client libraries for MediaWiki APIs from a YAML
config listing the wikis to cover (`configs/*.yaml`). One run fetches
paraminfo/siteinfo from every configured wiki, merges them into a single
typed client, and writes a complete Maven project — per-wiki endpoint
support is enforced at runtime via `supportedWikis()`.

```
mvn -B package -DskipTests
java --add-exports jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED \
     --add-exports jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED \
     --add-exports jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED \
     --add-exports jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED \
     --add-exports jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED \
     --add-opens jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED \
     --add-opens jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED \
     -jar api-generator/target/api-generator-1.0.0.jar \
     --config configs/ttrpghistory.yaml --cache-dir .cache/api
```

The `--add-exports/--add-opens` flags are required by google-java-format
(it reaches into javac internals; without them formatting silently falls
back to passthrough). `--cache-dir` caches API responses by URL hash to
speed up repeated runs during development; `--skip-compile-check` skips
the post-generation `mvn clean compile` of the generated client.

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
