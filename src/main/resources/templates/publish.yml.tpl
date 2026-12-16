name: Publish

on:
  push:
    branches: [main]
  workflow_dispatch:

concurrency:
  group: publish-main
  cancel-in-progress: false

permissions:
  contents: read

jobs:
  publish:
    if: github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    timeout-minutes: 60
    steps:
      - uses: actions/checkout@v5
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 21
          cache: maven

      - name: Configure Sonatype credentials
        env:
          SONARTYPE_DEPLOY_SECRET: ${{ secrets.SONARTYPE_DEPLOY_SECRET }}
        run: |
          python3 <<'PY'
          import os
          import xml.etree.ElementTree as ET
          from pathlib import Path

          secret = os.environ.get("SONARTYPE_DEPLOY_SECRET", "").strip()
          if not secret:
              raise SystemExit("Missing SONARTYPE_DEPLOY_SECRET secret")
          server = ET.fromstring(secret)
          if server.tag != "server":
              raise SystemExit(f"Expected a <server> element, got <{server.tag}>")
          id_element = server.find("id")
          if id_element is None:
              id_element = ET.SubElement(server, "id")
          id_element.text = "central"
          settings = ET.Element("settings")
          servers = ET.SubElement(settings, "servers")
          servers.append(server)
          path = Path.home() / ".m2" / "settings.xml"
          path.parent.mkdir(parents=True, exist_ok=True)
          ET.ElementTree(settings).write(path, encoding="utf-8", xml_declaration=True)
          PY

      - name: Import GPG signing key
        env:
          GPG_PRIVATE_KEY: ${{ secrets.GPG_PRIVATE_KEY }}
        run: |
          if [ -z "$GPG_PRIVATE_KEY" ]; then
            echo "Missing GPG_PRIVATE_KEY secret" >&2
            exit 1
          fi
          printf '%s\n' "$GPG_PRIVATE_KEY" | gpg --batch --import

      - name: Compile, test and deploy
        env:
          MAVEN_GPG_PASSPHRASE: ${{ secrets.GPG_PASSPHRASE }}
        run: |
          if [ -z "$MAVEN_GPG_PASSPHRASE" ]; then
            echo "Missing GPG_PASSPHRASE secret" >&2
            exit 1
          fi
          mvn -B -Pnullness,release clean deploy
