#!/usr/bin/env bash
# Publishes a new version: bumps the version, builds signed APKs,
# tags the commit and uploads the APKs to GitHub Releases.
# Installed apps see the release on next launch and offer to update.
#
# Usage: scripts/release.sh 1.2.0 "What changed"
set -euo pipefail

VERSION="${1:?Usage: scripts/release.sh <version> [release notes]}"
NOTES="${2:-}"
cd "$(dirname "$0")/.."

if [[ -n "$(git status --porcelain)" ]]; then
    echo "Commit or stash your changes first." >&2
    exit 1
fi
if ! grep -q '^TUNE_STORE_FILE=' ~/.gradle/gradle.properties 2>/dev/null; then
    echo "Release key is not configured in ~/.gradle/gradle.properties: updates would not install." >&2
    exit 1
fi
if git rev-parse "v$VERSION" >/dev/null 2>&1; then
    echo "Tag v$VERSION already exists." >&2
    exit 1
fi

CODE=$(( $(grep '^tune.versionCode=' gradle.properties | cut -d= -f2) + 1 ))
sed -i '' \
    -e "s/^tune.versionName=.*/tune.versionName=$VERSION/" \
    -e "s/^tune.versionCode=.*/tune.versionCode=$CODE/" \
    gradle.properties

./gradlew :app:assembleRelease

OUT="build/release/$VERSION"
rm -rf "$OUT" && mkdir -p "$OUT"
for abi in arm64-v8a armeabi-v7a; do
    cp "app/build/outputs/apk/release/app-$abi-release.apk" "$OUT/tune-$VERSION-$abi.apk"
done

git commit -am "Release $VERSION"
git tag "v$VERSION"
git push origin HEAD "v$VERSION"

if [[ -n "$NOTES" ]]; then
    gh release create "v$VERSION" "$OUT"/*.apk --title "Tune $VERSION" --notes "$NOTES"
else
    gh release create "v$VERSION" "$OUT"/*.apk --title "Tune $VERSION" --generate-notes
fi
echo "Released v$VERSION (versionCode $CODE)."
