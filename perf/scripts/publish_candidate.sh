#!/usr/bin/env bash
# Publishes an UNRELEASED SDK build into the kit's own folder, so the gate can measure it.
#
# Usage (build machine):
#   perf/scripts/publish_candidate.sh <SDK checkout> [<repo dir, default perf/out/candidate-repo>]
#   MODULES="clevertap-core clevertap-pushtemplates" perf/scripts/publish_candidate.sh ...
#
# What it does:
#   1. Reads the core version from <checkout>/gradle/libs.versions.toml (e.g. 9.0.2).
#   2. STOPS if that version is already on Maven Central: the kit always prefers Central, so it
#      would silently measure the released file instead of this build. Compare released versions
#      directly instead (no publishing needed).
#   3. Publishes with `-Dmaven.repo.local=<repo dir>`, so the shared ~/.m2 is never touched.
#      Signing (the SDK build requires it) uses a throwaway local key in ~/.ctperf-gnupg, created
#      on first use. These signatures never leave the machine and are not the release key.
#   4. Prints the version and the folder: pass them to farm.sh / size_checks.py as CAND / --cand
#      and CAND_REPO / --cand-repo.
set -euo pipefail

CHECKOUT=$(cd "${1:?usage: publish_candidate.sh <SDK checkout> [<repo dir>]}" && pwd)
KIT="$(cd "$(dirname "$0")/.." && pwd)"
REPO=$(mkdir -p "${2:-$KIT/out/candidate-repo}" && cd "${2:-$KIT/out/candidate-repo}" && pwd)
MODULES=${MODULES:-clevertap-core}

VERSION=$(grep -E '^clevertap_android_sdk *=' "$CHECKOUT/gradle/libs.versions.toml" | grep -oE '"[^"]+"' | tr -d '"')
[ -n "$VERSION" ] || { echo "Could not read clevertap_android_sdk from libs.versions.toml" >&2; exit 1; }
CODE=$(curl -s -o /dev/null -w "%{http_code}" "https://repo1.maven.org/maven2/com/clevertap/android/clevertap-android-sdk/$VERSION/clevertap-android-sdk-$VERSION.pom")
if [ "$CODE" = 200 ]; then
  echo "SDK $VERSION is already on Maven Central. The kit would measure Central's file, not this build." >&2
  echo "Compare released versions directly (no publishing needed), or bump the version in the checkout." >&2
  exit 1
fi

export GNUPGHOME="$HOME/.ctperf-gnupg"
mkdir -p "$GNUPGHOME" && chmod 700 "$GNUPGHOME"
if ! gpg --list-secret-keys ctperf-throwaway >/dev/null 2>&1; then
  gpg --batch --quiet --pinentry-mode loopback --passphrase "" --quick-gen-key "ctperf-throwaway <ctperf@localhost>" rsa3072 sign never
fi
ORG_GRADLE_PROJECT_signingInMemoryKey="$(gpg --armor --pinentry-mode loopback --passphrase "" --export-secret-keys ctperf-throwaway)"
export ORG_GRADLE_PROJECT_signingInMemoryKey ORG_GRADLE_PROJECT_signingInMemoryKeyPassword=""

TASKS=()
for m in $MODULES; do TASKS+=(":$m:publishToMavenLocal"); done
echo "Publishing ${MODULES} ($VERSION) from $CHECKOUT into $REPO"
(cd "$CHECKOUT" && ./gradlew -q --console=plain -Dmaven.repo.local="$REPO" "${TASKS[@]}")
ls "$REPO/com/clevertap/android/clevertap-android-sdk/$VERSION/" >/dev/null
echo "CAND=$VERSION"
echo "CAND_REPO=$REPO"
