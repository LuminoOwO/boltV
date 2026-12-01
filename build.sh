#!/usr/bin/env bash
# Builds Vinted Lite without Gradle or the Android SDK: aapt2 + javac + dx + uber-apk-signer
set -euo pipefail
cd "$(dirname "$0")"
T=${TOOLS:-/home/claude/tools}
AAPT2=$T/aapt2_64
ANDROID_JAR=$T/android.jar
DX=$(ls $T/d2j/*/lib/dx-*.jar)
SIGNER=$T/signer.jar

rm -rf build && mkdir -p build/{flat,gen,classes,apk}

$AAPT2 compile --dir res -o build/flat/res.zip
$AAPT2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
  --min-sdk-version 29 --target-sdk-version 34 \
  --version-code 1 --version-name 1.0 \
  -A assets --java build/gen -o build/apk/unsigned.apk build/flat/res.zip

javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$ANDROID_JAR" -d build/classes \
  $(find src build/gen -name '*.java')

java -cp "$DX" com.android.dx.command.Main --dex --min-sdk-version=26 \
  --output=build/apk/classes.dex build/classes

(cd build/apk && zip -q -9 unsigned.apk classes.dex)
java -jar "$SIGNER" -a build/apk/unsigned.apk -o build/out >/dev/null
cp build/out/*.apk build/vinted-lite.apk
ls -la build/vinted-lite.apk
