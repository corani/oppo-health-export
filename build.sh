#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
sdk="${OPPO_ANDROID_SDK:-$HOME/.local/share/oppo-android-toolchain/sdk}"
jdk="${JAVA_HOME:-$(mise where java)}"
bt="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
export JAVA_HOME="$jdk"
export PATH="$jdk/bin:$PATH"
mkdir -p build/generated build/classes build/dex build/test-classes build/compiler-stubs
"$bt/aapt2" compile --dir res -o build/resources.zip
"$bt/aapt2" link -o build/resources.apk --manifest AndroidManifest.xml -I "$platform" -R build/resources.zip --auto-add-overlay --java build/generated -A assets
find src build/generated -name '*.java' -print > build/sources.txt
javac --release 8 -Xlint:-options -d build/compiler-stubs tools/compiler/java/lang/invoke/LambdaMetafactory.java
javac -source 8 -target 8 -Xlint:-options -encoding UTF-8 -bootclasspath "build/compiler-stubs:$platform" -d build/classes @build/sources.txt
jar cf build/classes.jar -C build/classes .
"$bt/d8" --lib "$platform" --min-api 30 --output build/dex build/classes.jar
python3 - <<'PY'
from pathlib import Path
from zipfile import ZipFile
with ZipFile('build/resources.apk') as src, ZipFile('build/unsigned.apk', 'w') as dst:
    for entry in src.infolist():
        dst.writestr(entry, src.read(entry.filename))
    for dex in Path('build/dex').glob('*.dex'):
        dst.write(dex, dex.name)
PY
"$bt/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [[ ! -f signing.keystore ]]; then
    keytool -genkeypair -keystore signing.keystore -storepass android -keypass android -alias health-export -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Personal Health Export'
    chmod 600 signing.keystore
fi
"$bt/apksigner" sign --ks signing.keystore --ks-pass pass:android --out build/health-export.apk build/aligned.apk
"$bt/apksigner" verify build/health-export.apk
javac --release 11 -encoding UTF-8 -d build/test-classes src/dev/daniel/healthexport/HealthData.java tests/HealthDataTest.java
java -ea -cp build/test-classes HealthDataTest
printf '%s\n' "Built $PWD/build/health-export.apk"
