#!/bin/bash
# ব্যবহার: SDK=/path/to/sdk KEY=/path/to/key.jks PASS=... ./build.sh  →  out/barir-hisab.apk
# KEY এই রিপোতে রাখা যাবে না। একই KEY দিয়ে না বানালে পুরনো অ্যাপের উপর নতুনটা বসবে না।
set -euo pipefail; cd "$(dirname "$0")"; B=$SDK/build-tools/34.0.0; J=$SDK/platforms/android-34/android.jar
rm -rf out; mkdir -p out/gen out/cls out/dex
$B/aapt2 compile --dir res -o out/res.zip
$B/aapt2 link out/res.zip -I $J --manifest AndroidManifest.xml --java out/gen -o out/u.apk
javac -parameters -encoding UTF-8 --release 11 -cp $J -d out/cls $(find src out/gen -name '*.java')
$B/d8 --release --min-api 26 --lib $J --output out/dex $(find out/cls -name '*.class')
(cd out/dex && zip -qj ../u.apk classes.dex)
$B/zipalign -f 4 out/u.apk out/a.apk
$B/apksigner sign --ks "$KEY" --ks-pass env:PASS --out out/barir-hisab.apk out/a.apk
$B/apksigner verify --print-certs out/barir-hisab.apk | head -2; ls -l out/barir-hisab.apk
