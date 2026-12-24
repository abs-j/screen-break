set -eu
cd "$(dirname "$0")"
mkdir -p build/test
export PATH="/opt/homebrew/opt/openjdk@17/bin:$PATH"
swiftc -module-cache-path "$PWD/build/cache" Mac/Clock.swift Tests/main.swift -o build/test/check
build/test/check
javac -d build/test Android/Cycle.java Android/Gate.java Android/Puzzle.java Android/Tally.java Android/Facts.java Android/Oauth.java Tests/Check.java Tests/Shield.java
java -ea -cp build/test local.screenbreak.fresh.Check
java -ea -cp build/test local.screenbreak.fresh.Shield
