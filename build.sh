#!/bin/bash
set -e
cd "$(dirname "$0")"

# ---- toolchain / dependency paths (override with environment variables) ----
KOTLINC="${KOTLINC:-kotlinc}"
JAVA="${JAVA:-java}"
ANDROID_JAR="${ANDROID_JAR:-${ANDROID_HOME:-/usr/lib/android-sdk}/platforms/android-36/android.jar}"
ANDROID_JAR_LINK="${ANDROID_JAR_LINK:-${ANDROID_HOME:-/usr/lib/android-sdk}/platforms/android-34/android.jar}"
AAPT2="${AAPT2:-aapt2}"
ZIPALIGN="${ZIPALIGN:-zipalign}"
APKSIGNER="${APKSIGNER:-apksigner}"
R8_JAR="${R8_JAR:-r8.jar}"
LIBXPOSED_API="${LIBXPOSED_API:-libxposed-api-102.jar}"
LIBXPOSED_SERVICE="${LIBXPOSED_SERVICE:-libxposed-service-102.jar}"
LIBXPOSED_INTERFACE="${LIBXPOSED_INTERFACE:-libxposed-interface-102.jar}"
KOTLIN_STDLIB="${KOTLIN_STDLIB:-$(dirname "$(command -v "$KOTLINC")")/../lib/kotlin-stdlib.jar}"
KEYSTORE="${KEYSTORE:-installerx.keystore}"
KS_PASS="${KS_PASS:-android}"
KEY_ALIAS="${KEY_ALIAS:-installerx}"
KEY_PASS="${KEY_PASS:-android}"

# Resolve the keystore path before the script changes into build/.
if [[ "$KEYSTORE" != /* ]]; then
  KEYSTORE="$(pwd)/$KEYSTORE"
fi

rm -rf build/classes build/classes.jar build/d8out build/apk build/unsigned.apk build/aligned.apk build/InstallerX.apk
mkdir -p build/classes build/d8out

"$KOTLINC" -jvm-target 1.8 -Xlambdas=class -Xsam-conversions=class \
  -classpath "$ANDROID_JAR:$LIBXPOSED_API:$LIBXPOSED_SERVICE" \
  -d build/classes $(find src/main/kotlin -name '*.kt')

python3 - <<'PY'
import zipfile, os
with zipfile.ZipFile('build/classes.jar', 'w', zipfile.ZIP_DEFLATED) as z:
    for root, dirs, files in os.walk('build/classes'):
        for f in files:
            if f.endswith('.class'):
                p = os.path.join(root, f)
                z.write(p, os.path.relpath(p, 'build/classes'))
PY

"$JAVA" -cp "$R8_JAR" com.android.tools.r8.D8 --min-api 28 \
  --lib "$ANDROID_JAR" \
  --output build/d8out build/classes.jar "$LIBXPOSED_SERVICE" "$LIBXPOSED_INTERFACE" "$KOTLIN_STDLIB"

"$AAPT2" link -o build/base.apk -I "$ANDROID_JAR_LINK" \
  --manifest AndroidManifest.xml --min-sdk-version 28 --target-sdk-version 34

mkdir -p build/apk
cd build/apk
unzip -o -q ../base.apk
cp ../d8out/classes.dex classes.dex
mkdir -p META-INF/xposed
cp ../../src/main/resources/META-INF/xposed/* META-INF/xposed/
zip -q -r ../unsigned.apk .
cd ..
"$ZIPALIGN" -f 4 unsigned.apk aligned.apk

if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KEY_PASS" \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=InstallerX"
fi
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
  --out InstallerX.apk aligned.apk
ls -la InstallerX.apk
