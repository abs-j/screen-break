set -eu
cd "$(dirname "$0")"
mkdir -p build/test
export PATH="/opt/homebrew/opt/openjdk@17/bin:$PATH"
swiftc -module-cache-path "$PWD/build/cache" Mac/Clock.swift Tests/main.swift -o build/test/check
build/test/check
javac -d build/test Android/Cycle.java Tests/Check.java
java -ea -cp build/test local.screenbreak.fresh.Check
