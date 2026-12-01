#!/usr/bin/env bash
# Downloads the build tools (no Android SDK/Gradle needed) into ./tools. Requires: java (17+), curl, unzip, zip.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p tools && cd tools
[ -f apktool.jar ] || curl -sSLf -o apktool.jar https://github.com/iBotPeaches/Apktool/releases/download/v2.12.1/apktool_2.12.1.jar
[ -f aapt2_64 ]    || { unzip -oq -j apktool.jar prebuilt/linux/aapt2_64 -d . && chmod +x aapt2_64; }
[ -f android.jar ] || curl -sSLf -o android.jar https://raw.githubusercontent.com/Reginer/aosp-android-jar/main/android-34/android.jar
[ -d d2j ]         || { curl -sSLf -o d2j.zip https://github.com/pxb1988/dex2jar/releases/download/v2.4/dex-tools-v2.4.zip && unzip -oq d2j.zip -d d2j && rm d2j.zip; }
[ -f signer.jar ]  || curl -sSLf -o signer.jar https://github.com/patrickfav/uber-apk-signer/releases/download/v1.3.0/uber-apk-signer-1.3.0.jar
echo "Tools ready. Build with: TOOLS=$(pwd) ../build.sh"
