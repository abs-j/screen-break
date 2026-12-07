#!/bin/bash
# Builds and runs the simulated-clock self-tests.
set -euo pipefail
cd "$(dirname "$0")"
swift build -c release 2>&1 | grep -E "error|Build complete" || true
.build/release/ScreenBreak --selftest
