name: Regenerate

on:
  schedule:
    # Weekly, Monday 06:00 UTC.
    - cron: '0 6 * * 1'
  workflow_dispatch:

concurrency:
  group: regenerate
  cancel-in-progress: false

permissions:
  contents: write
  actions: write

jobs:
  regenerate:
    if: github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    timeout-minutes: 120
    steps:
      - uses: actions/checkout@v5
        with:
          ref: main

      - name: Checkout generator
        uses: actions/checkout@v5
        with:
          repository: mwapigen/api-generator
          ref: main
          path: generator

      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 21
          cache: maven

      - name: Cache MediaWiki responses
        uses: actions/cache@v4
        with:
          path: ${{ runner.temp }}/mwapi-cache
          key: mwapi-${{ hashFiles('config.yaml', 'generator/pom.xml') }}
          restore-keys: |
            mwapi-

      - name: Build generator
        run: mvn -B -q -f generator/pom.xml clean package -DskipTests

      - name: Set version date
        id: version
        run: echo "date=$(date -u +%Y%m%d)" >> "$GITHUB_OUTPUT"

      - name: Generate
        env:
          VERSION_DATE: ${{ steps.version.outputs.date }}
        run: |
          java -jar generator/target/api-generator-*.jar \
            --config config.yaml \
            --out "$RUNNER_TEMP/generated" \
            --date "$VERSION_DATE" \
            --cache-dir "$RUNNER_TEMP/mwapi-cache" \
            --skip-compile-check

      - name: Check for changes against main
        id: detect
        run: |
          # The generator checkout is an embedded repository; remove it before
          # comparing the generated tree with the client repository.
          rm -rf generator
          OLD_VERSION=""
          if [ -f pom.xml ]; then
            OLD_VERSION=$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' pom.xml | head -n 1)
          fi
          NEW_VERSION=$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' "$RUNNER_TEMP/generated/pom.xml" | head -n 1)
          echo "old_version=$OLD_VERSION" >> "$GITHUB_OUTPUT"
          echo "new_version=$NEW_VERSION" >> "$GITHUB_OUTPUT"
          if [ ! -f pom.xml ]; then
            echo "changed=true" >> "$GITHUB_OUTPUT"
            exit 0
          fi

          # Compare generated content with the Maven version normalized to the
          # committed one, so version-only differences never trigger a push.
          rm -rf "$RUNNER_TEMP/compare"
          cp -a "$RUNNER_TEMP/generated" "$RUNNER_TEMP/compare"
          if [ -n "$OLD_VERSION" ] && [ -n "$NEW_VERSION" ] && [ "$OLD_VERSION" != "$NEW_VERSION" ]; then
            OLD_VERSION="$OLD_VERSION" NEW_VERSION="$NEW_VERSION" python3 - <<'PY'
          import os
          from pathlib import Path

          old = os.environ["OLD_VERSION"]
          new = os.environ["NEW_VERSION"]
          root = Path(os.environ["RUNNER_TEMP"]) / "compare"
          for name in ("pom.xml", "README.md"):
              path = root / name
              if path.exists():
                  path.write_text(path.read_text().replace(new, old))
          PY
          fi
          if diff -rq --exclude=.git --exclude=target --exclude=config.yaml \
              "$RUNNER_TEMP/compare" .; then
            echo "changed=false" >> "$GITHUB_OUTPUT"
          else
            echo "changed=true" >> "$GITHUB_OUTPUT"
          fi

      - name: Compile and test
        if: steps.detect.outputs.changed == 'true'
        run: mvn -B -f "$RUNNER_TEMP/generated/pom.xml" clean test

      - name: Push new version
        if: steps.detect.outputs.changed == 'true'
        env:
          VERSION_DATE: ${{ steps.version.outputs.date }}
          GH_TOKEN: ${{ github.token }}
        run: |
          git checkout -B main
          rsync -a --delete --exclude=.git --exclude=target --exclude=config.yaml \
            "$RUNNER_TEMP/generated/" ./
          git add -A
          if git diff --cached --quiet; then
            echo "No client changes to commit"
            exit 0
          fi
          git config user.name "mwapi-generator-bot"
          git config user.email "bot@users.noreply.github.com"
          git commit -m "Version $VERSION_DATE"
          git push --follow-tags origin HEAD:main
          # Pushes made with GITHUB_TOKEN do not trigger push workflows, so
          # dispatch the publish workflow explicitly.
          gh workflow run publish.yml --ref main --repo "$GITHUB_REPOSITORY"
