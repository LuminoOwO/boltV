#!/usr/bin/env bash
# Builds Vinted Lite without Gradle or the Android SDK: aapt2 + javac + dx + uber-apk-signer.
#
#   TOOLS=$PWD/tools ./build.sh             debug build (WebView inspectable, blocked hosts logged),
#                                            signed with the stable embedded debug key
#   RELEASE=1 KEYSTORE=/path/release.jks KEY_ALIAS=vintedlite \
#   KEYSTORE_PASS=... [KEY_PASS=...] TOOLS=$PWD/tools ./build.sh
#                                            release build; the keystore must live outside the repo
set -euo pipefail
cd "$(dirname "$0")"
T=${TOOLS:-$PWD/tools}
AAPT2=$T/aapt2_64
ANDROID_JAR=$T/android.jar
DX=$(ls "$T"/d2j/*/lib/dx-*.jar)
SIGNER=$T/signer.jar

VERSION_NAME=$(tr -d ' \n' < VERSION)
IFS=. read -r MAJ MIN PAT <<< "$VERSION_NAME"
VERSION_CODE=$((MAJ * 10000 + MIN * 100 + PAT))
RELEASE=${RELEASE:-0}
DEBUG=true; [ "$RELEASE" = 1 ] && DEBUG=false

rm -rf build && mkdir -p build/{flat,gen/io/github/luminoowo/vintedlite,classes,apk}

cat > build/gen/io/github/luminoowo/vintedlite/BuildConfig.java <<EOF
package io.github.luminoowo.vintedlite;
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
  -A assets --java build/gen -o build/apk/unsigned.apk build/flat/res.zip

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
  OUT=build/vinted-lite-$VERSION_NAME.apk
else
  java -jar "$SIGNER" -a build/apk/unsigned.apk -o build/out >/dev/null
  OUT=build/vinted-lite.apk
fi
cp build/out/*.apk "$OUT"
SIZE=$(stat -c %s "$OUT")
echo "$OUT  $VERSION_NAME ($VERSION_CODE)  $SIZE bytes"
[ "$SIZE" -lt 102400 ] || { echo "APK exceeds the 100 KB budget" >&2; exit 1; }
