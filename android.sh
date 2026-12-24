set -eu
cd "$(dirname "$0")"
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}
sdk=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
export PATH="$JAVA_HOME/bin:$sdk/build-tools/35.0.0:$PATH"
jar="$sdk/platforms/android-35/android.jar"
mkdir -p build/classes build/dex
javac --release 8 -cp "$jar" -d build/classes Android/*.java
d8 --lib "$jar" --min-api 31 --output build/dex build/classes/local/screenbreak/fresh/*.class
# build/owner/name.txt, if present, prefills the name used in roasts. It stays out of git.
mkdir -p build/owner
aapt2 link -I "$jar" -A build/owner --manifest Android/AndroidManifest.xml -o build/base.apk
(cd build/dex; zip -q ../base.apk classes.dex)
zipalign -f 4 build/base.apk build/aligned.apk
if [ ! -f build/local.jks ]; then
keytool -genkeypair -keystore build/local.jks -storepass changeit -keypass changeit -alias local -keyalg RSA -validity 9000 -dname "CN=ScreenBreak Local"
fi
apksigner sign --ks build/local.jks --ks-pass pass:changeit --out build/ScreenBreak.apk build/aligned.apk
apksigner verify --verbose build/ScreenBreak.apk
aapt dump permissions build/ScreenBreak.apk
