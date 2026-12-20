#!/usr/bin/env bash
# Test APKs for the /feature workflow (ported from KashyapRayas/pulse-mobile): build the working tree, share it as a
# GitHub pre-release on this repo, and remove a branch's test builds once it merges.
#
#   scripts/test-apk.sh build                 Builds the release APK and prints its path.
#   scripts/test-apk.sh publish <apk> [notes] Uploads it as a pre-release and prints the download link.
#   scripts/test-apk.sh clean [branch]        Deletes the branch's test pre-releases and their tags.
#
# The APK is signed with the debug key, so each test build installs over the last one and keeps its settings and sounds.
# Pre-releases are never "latest": the stable channel is scripts/release.sh.
#
# Needs the Android SDK and JDK 17+ (defaults below; override with ANDROID_HOME and JAVA_HOME), and gh signed in to an
# account that can write to the repo (GH_TOKEN works too). Gradle and gh reach the network, so run it outside Claude
# Code's sandbox.
set -euo pipefail

REPO=${UPI_SOUND_REPO:-KashyapRayas/faahboard}
ROOT=$(git rev-parse --show-toplevel)
OUT=${UPI_SOUND_TEST_APK_DIR:-$ROOT/.claude/test-apks}
branch=$(git -C "$ROOT" rev-parse --abbrev-ref HEAD)
slug=$(printf '%s' "$branch" | tr -c 'A-Za-z0-9._-' '-' | sed 's/-*$//')
short=$(git -C "$ROOT" rev-parse --short=7 HEAD)

die() { echo "test-apk: $*" >&2; exit 1; }

pick_dir() { for d in "$@"; do [ -d "$d" ] && { echo "$d"; return; }; done; }

build() {
  export ANDROID_HOME=${ANDROID_HOME:-$(pick_dir /opt/homebrew/share/android-commandlinetools "$HOME/Library/Android/sdk")}
  export JAVA_HOME=${JAVA_HOME:-$(pick_dir /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home)}
  [ -n "$ANDROID_HOME" ] || die "no Android SDK found: set ANDROID_HOME"
  [ -n "$JAVA_HOME" ] || die "no JDK found: set JAVA_HOME"
  [ -z "$(git -C "$ROOT" status --porcelain --untracked-files=no)" ] || echo "test-apk: building uncommitted changes as well" >&2

  # Sign with the standard ~/.android/debug.keystore so every build installs over the last. An ANDROID_USER_HOME left
  # over from emulator work would silently switch to a different debug key.
  (cd "$ROOT/android" && env -u ANDROID_USER_HOME ./gradlew assembleRelease testReleaseUnitTest -PappVersionName="test-$short" --console=plain >&2)

  mkdir -p "$OUT"
  local apk="$OUT/faahboard-$slug-$short.apk"
  cp "$ROOT/android/app/build/outputs/apk/release/app-release.apk" "$apk"
  local signer
  signer=$(ls -d "$ANDROID_HOME"/build-tools/*/ 2>/dev/null | sort -V | tail -1)apksigner
  if [ -x "$signer" ]; then "$signer" verify --print-certs "$apk" 2>/dev/null | grep -m1 'SHA-256' >&2 || true; fi
  echo "$apk"
}

publish() {
  local apk=${1:?usage: scripts/test-apk.sh publish <apk> [notes-file]}
  local notes=${2:-}
  [ -f "$apk" ] || die "no such APK: $apk"
  local sha tag body url link
  sha=$(git -C "$ROOT" rev-parse HEAD)
  tag="test-$slug-$short"
  body=$(mktemp)
  {
    echo "Test build of \`$branch\` at \`$sha\`. Not a release: install it to try the change, then reply in the Claude Code session."
    echo
    echo "It installs over earlier test builds and keeps your settings and sounds."
    if [ -n "$notes" ] && [ -f "$notes" ]; then echo; cat "$notes"; fi
  } > "$body"
  # The tag points at the default branch: the commit under test is not pushed until the build is approved, and a
  # release cannot tag a commit GitHub does not have. The notes name the real commit.
  gh release create "$tag" "$apk#Faahboard-test-$short.apk" --repo "$REPO" --prerelease --latest=false \
    --title "Test build: $branch ($short)" --notes-file "$body" >/dev/null
  rm -f "$body"
  url=$(gh release view "$tag" --repo "$REPO" --json url --jq '.url')
  # Check the release resolves before the link goes out (works for private repos too, through gh's own login).
  gh release view "$tag" --repo "$REPO" --json assets --jq '.assets[0].name' >/dev/null || die "the release does not resolve: $url"
  link="$OUT/test-apk-$slug-$short-link.txt"
  printf '%s\n' "$url" > "$link"
  echo "$url"
}

clean() {
  local b=${1:-$branch}
  local s
  s=$(printf '%s' "$b" | tr -c 'A-Za-z0-9._-' '-' | sed 's/-*$//')
  gh release list --repo "$REPO" --limit 200 --json tagName,isPrerelease \
    --jq ".[] | select(.isPrerelease and (.tagName | startswith(\"test-$s-\"))) | .tagName" |
    while read -r tag; do
      gh release delete "$tag" --repo "$REPO" --yes --cleanup-tag && echo "deleted $tag"
    done
  rm -f "$OUT"/faahboard-"$s"-*.apk "$OUT"/upi-sound-"$s"-*.apk "$OUT"/test-apk-"$s"-*-link.txt
}

case ${1:-} in
  build) build ;;
  publish) shift; publish "$@" ;;
  clean) shift; clean "$@" ;;
  *) sed -n '2,7p' "$0" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
