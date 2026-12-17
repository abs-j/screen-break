set -e
cd "$(dirname "$0")"
export CLANG_MODULE_CACHE_PATH=$PWD/build/cache
a=build/ScreenBreak.app
mkdir -p "$a/Contents/MacOS"
cp Mac/Info.plist "$a/Contents/"
swiftc -target arm64-apple-macos14 -O Mac/*.swift -o "$a/Contents/MacOS/ScreenBreak"
codesign -fs - "$a"
codesign --verify --strict "$a"
ditto -ck --keepParent "$a" build/ScreenBreak-Mac.zip
