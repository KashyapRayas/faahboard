#!/usr/bin/env bash
# Stable releases: the product channel. Builds main, tags it vX.Y.Z and publishes a GitHub Release marked "Latest" with
# the APK attached twice: Faahboard-X.Y.Z.apk, and Faahboard.apk for a download link that never changes:
#
#   https://github.com/KashyapRayas/faahboard/releases/latest/download/Faahboard.apk
#
#   scripts/release.sh 1.0.0            Releases main as v1.0.0.
#   scripts/release.sh 1.0.0 --dry-run  Builds and checks everything, publishes nothing.
#
# Test builds for a branch are pre-releases from scripts/test-apk.sh; they are never "Latest". Both are signed with
# the same key, so either installs over the other and keeps settings and sounds.
#
# Needs what test-apk.sh needs: the Android SDK, JDK 17+, and gh signed in to an account that can write to the repo
# (GH_TOKEN works too). Run it outside Claude Code's sandbox.
set -euo pipefail

REPO=${FAAHBOARD_REPO:-KashyapRayas/faahboard}
ROOT=$(git rev-parse --show-toplevel)
OUT=${FAAHBOARD_RELEASE_DIR:-$ROOT/.claude/releases}

die() { echo "release: $*" >&2; exit 1; }
pick_dir() { for d in "$@"; do [ -d "$d" ] && { echo "$d"; return; }; done; }

version=${1:-}
dry=${2:-}
[[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die "usage: scripts/release.sh X.Y.Z [--dry-run]"
tag="v$version"

# Only what is on main, exactly as pushed, becomes a release.
[ "$(git -C "$ROOT" rev-parse --abbrev-ref HEAD)" = main ] || die "check out main first"
[ -z "$(git -C "$ROOT" status --porcelain --untracked-files=no)" ] || die "commit or stash your changes first"
# Fetch with gh's login (GH_TOKEN or the signed-in account), like every other step here, not git's own credentials,
# which may belong to another GitHub account.
git -C "$ROOT" -c credential.helper= -c credential.helper='!gh auth git-credential' fetch -q origin main
[ "$(git -C "$ROOT" rev-parse HEAD)" = "$(git -C "$ROOT" rev-parse origin/main)" ] || die "main is not the same as origin/main"
sha=$(git -C "$ROOT" rev-parse HEAD)

# Versions only go up.
if gh release view "$tag" --repo "$REPO" >/dev/null 2>&1; then die "$tag already exists"; fi
latest=$(gh release list --repo "$REPO" --exclude-pre-releases --limit 100 --json tagName --jq '.[].tagName' |
  grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | sed 's/^v//' | sort -V | tail -1 || true)
if [ -n "$latest" ] && [ "$(printf '%s\n%s\n' "$latest" "$version" | sort -V | tail -1)" != "$version" ]; then
  die "$version is not newer than the latest release, $latest"
fi

export ANDROID_HOME=${ANDROID_HOME:-$(pick_dir /opt/homebrew/share/android-commandlinetools "$HOME/Library/Android/sdk")}
export JAVA_HOME=${JAVA_HOME:-$(pick_dir /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home)}
[ -n "$ANDROID_HOME" ] || die "no Android SDK found: set ANDROID_HOME"
[ -n "$JAVA_HOME" ] || die "no JDK found: set JAVA_HOME"

# Same debug key as the test builds (see test-apk.sh), so a release installs over them.
(cd "$ROOT/android" && env -u ANDROID_USER_HOME ./gradlew clean assembleRelease testReleaseUnitTest lintRelease \
  -PappVersionName="$version" --console=plain >&2)

mkdir -p "$OUT"
apk="$OUT/Faahboard-$version.apk"
cp "$ROOT/android/app/build/outputs/apk/release/app-release.apk" "$apk"
cp "$apk" "$OUT/Faahboard.apk"
checksum=$(shasum -a 256 "$apk" | cut -d' ' -f1)
signer_tool=$(ls -d "$ANDROID_HOME"/build-tools/*/ 2>/dev/null | sort -V | tail -1)apksigner
signer=""
if [ -x "$signer_tool" ]; then
  signer=$("$signer_tool" verify --print-certs "$apk" 2>/dev/null | grep -m1 'SHA-256' | sed 's/.*: //' || true)
fi

notes=$(mktemp)
{
  echo "**Faahboard $version.** Download **Faahboard.apk** below and open it on your phone; it installs over any earlier"
  echo "build (stable or test) and keeps your sounds and settings."
  echo
  echo "Blocked by Play Protect? See [Install](https://github.com/$REPO#install) in the README."
  echo
  echo "- Commit: \`$sha\`"
  echo "- APK SHA-256: \`$checksum\`"
  [ -n "$signer" ] && echo "- Signing certificate SHA-256: \`$signer\`"
  echo
} > "$notes"

if [ "$dry" = "--dry-run" ]; then
  cat "$notes"; rm -f "$notes"
  echo "release: dry run, nothing published. APK: $apk" >&2
  exit 0
fi

gh release create "$tag" "$apk" "$OUT/Faahboard.apk" --repo "$REPO" --target "$sha" --latest \
  --title "Faahboard $version" --notes-file "$notes" --generate-notes >/dev/null
rm -f "$notes"
gh release view "$tag" --repo "$REPO" --json url --jq '.url'
