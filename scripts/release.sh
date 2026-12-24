#!/usr/bin/env bash
# Signs the release APK, checks it, and writes the text of the release. For .github/workflows/release.yml.
#   release.sh version                      the version in app/build.gradle.kts
#   release.sh sign <in> <out> <key> <old>  <in> holds the APK as built, <old> the APKs of the latest release, if there is one
set -euo pipefail
cd "$(dirname "$0")/.."
# Certificates of keys that must not sign releases. app/debug.keystore is public, so anyone could sign an update with it: it is for test builds only.
RETIRED="4914d14e72f1a99c91477857235b3fa448ba1a8e63ca66b33ec52d6230f35908"
die() { echo "::error::$*" >&2; exit 1; }
field() { sed -nE "s/^ *$1 = \"?([^\"]+)\"?$/\1/p" app/build.gradle.kts; }

VERSION=$(field versionName)
CODE=$(field versionCode)
[[ $VERSION =~ ^[0-9]+(\.[0-9]+)+$ && $CODE =~ ^[0-9]+$ ]] || die "no version can be read from app/build.gradle.kts"
NEWS=fastlane/metadata/android/en-US/changelogs/$CODE.txt
[ -s "$NEWS" ] || die "$NEWS is missing: it says what is new"

case ${1:-} in
  version) echo "$VERSION" ;;
  sign)
    IN=$2 OUT=$3 KEY=$4 OLD=$5
    TOOLS=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -n 1)
    cert() { "$TOOLS/apksigner" verify --print-certs "$1" | sed -nE 's/.*certificate SHA-256 digest: ([0-9a-f]{64})$/\1/p' | sort -u; }
    mkdir -p "$OUT"
    shopt -s nullglob
    built=("$IN"/*.apk)
    [ ${#built[@]} = 1 ] || die "expected 1 APK in $IN, found ${#built[@]}"
    for apk in "${built[@]}"; do
      name=anduino-$VERSION.apk
      # This replaces the signature of the build. The password is the one of every debug key. What must stay secret is the file.
      "$TOOLS/apksigner" sign --ks "$KEY" --ks-pass pass:android --v4-signing-enabled false --out "$OUT/$name" "$apk" ||
        die "signing failed: is the secret RELEASE_KEY the whole text of the key?"
      new=$(cert "$OUT/$name")
      [[ $new =~ ^[0-9a-f]{64}$ ]] || die "$name does not have exactly one signature"
      [[ " $RETIRED " != *" $new "* ]] || die "RELEASE_KEY is a key that must not sign releases (see RETIRED in scripts/release.sh)"
      # Android only installs an update whose certificate is the same.
      for old in "$OLD"/*.apk; do
        was=$(cert "$old")
        [[ $was = "$new" || " $RETIRED " == *" $was "* ]] || die "$name is signed with another key than the latest release, so it could not be installed over it"
      done
      badge=$("$TOOLS/aapt2" dump badging "$OUT/$name" | sed -n 1p)
      [[ $badge == *"versionCode='$CODE' versionName='$VERSION'"* ]] || die "$name is not version $VERSION: $badge"
    done
    cat "$NEWS" - >"$OUT/notes.md" <<END

**To install** (Android 10 or later): download \`anduino-$VERSION.apk\` below, open it, and allow the browser to install apps if Android asks. It installs over earlier releases with the same signature and keeps your data. If Android refuses because an older copy has another signature, that copy has to be uninstalled first, which deletes its data.
END
    echo "$VERSION ($CODE) is signed, certificate $new"
    ;;
  *) die "release.sh version | sign <in> <out> <key> <old>" ;;
esac
