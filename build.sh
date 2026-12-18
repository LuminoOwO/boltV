#!/usr/bin/env bash
# Builds boltV without Gradle or the Android SDK: aapt2 + javac + dx + uber-apk-signer.
#
#   TOOLS=$PWD/tools ./build.sh             debug build (WebView inspectable, blocked hosts logged),
#                                            signed with the stable embedded debug key
#   RELEASE=1 KEYSTORE=/path/release.jks KEY_ALIAS=boltv \
#   KEYSTORE_PASS=... [KEY_PASS=...] TOOLS=$PWD/tools ./build.sh
#                                            release build; the keystore must live outside the repo
#   INSPECT=1 (with RELEASE=1)              local test build: release-signed (installs over a release)
#                                            but with WebView debugging; never publish one
#
# Versions: VERSION holds the version being worked on. versionCode = 20000 + number of commits, so
# every build of a later commit installs as an update. Only a build of the commit tagged v<VERSION>
# is called <VERSION>; any other build is <VERSION>-dev.<commits>.
set -euo pipefail
cd "$(dirname "$0")"
T=${TOOLS:-$PWD/tools}
AAPT2=$T/aapt2_64
ANDROID_JAR=$T/android.jar
DX=$(ls "$T"/d2j/*/lib/dx-*.jar)
SIGNER=$T/signer.jar

VERSION_NAME=$(tr -d ' \r\n' < VERSION)
COMMITS=${COMMITS:-$(git rev-list --count HEAD 2>/dev/null || echo 0)}
# 1.1.0 and older used MAJ*10000+MIN*100+PAT (1.1.0 = 10100); 20000+ keeps every new build above them.
VERSION_CODE=$((20000 + COMMITS))
if [ "$(git describe --tags --exact-match 2>/dev/null)" != "v$VERSION_NAME" ] || [ -n "$(git status --porcelain 2>/dev/null)" ]; then
  VERSION_NAME="$VERSION_NAME-dev.$COMMITS"
fi
RELEASE=${RELEASE:-0}
DEBUG=true; [ "$RELEASE" = 1 ] && [ "${INSPECT:-0}" != 1 ] && DEBUG=false

rm -rf build && mkdir -p build/{flat,gen/io/github/luminoowo/boltv,classes,apk}

cat > build/gen/io/github/luminoowo/boltv/BuildConfig.java <<EOF
package io.github.luminoowo.boltv;
public final class BuildConfig {
    public static final boolean DEBUG = $DEBUG;
    public static final String VERSION_NAME = "$VERSION_NAME";
    public static final int VERSION_CODE = $VERSION_CODE;
}
EOF

"$AAPT2" compile --dir res -o build/flat/res.zip
"$AAPT2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
  --min-sdk-version 29 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  -0 ttf -A assets --java build/gen -o build/apk/unsigned.apk build/flat/res.zip

javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$ANDROID_JAR" -d build/classes \
  $(find src build/gen -name '*.java')

java -cp "$DX" com.android.dx.command.Main --dex --min-sdk-version=26 \
  --output=build/apk/classes.dex build/classes

(cd build/apk && zip -q -9 unsigned.apk classes.dex)

if [ "$RELEASE" = 1 ]; then
  : "${KEYSTORE:?set KEYSTORE}" "${KEY_ALIAS:?set KEY_ALIAS}" "${KEYSTORE_PASS:?set KEYSTORE_PASS}"
  java -jar "$SIGNER" -a build/apk/unsigned.apk -o build/out --ks "$KEYSTORE" --ksAlias "$KEY_ALIAS" \
    --ksPass "$KEYSTORE_PASS" --ksKeyPass "${KEY_PASS:-$KEYSTORE_PASS}" >/dev/null
  OUT=build/boltv-$VERSION_NAME.apk
  [ "${INSPECT:-0}" = 1 ] && OUT=build/boltv-$VERSION_NAME-inspect.apk
else
  java -jar "$SIGNER" -a build/apk/unsigned.apk -o build/out >/dev/null
  OUT=build/boltv.apk
fi
cp build/out/*.apk "$OUT"
SIZE=$(stat -c %s "$OUT")
echo "$OUT  $VERSION_NAME ($VERSION_CODE)  $SIZE bytes"
# No hard budget any more, but stay lean: this flags accidental bloat (e.g. an image asset).
# the Inter font (assets/fonts, ~230 KB) is most of it
[ "$SIZE" -lt 614400 ] || { echo "APK is over 600 KB: something got bloated" >&2; exit 1; }
