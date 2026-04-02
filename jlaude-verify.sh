#!/usr/bin/env bash
# Verify jlaude builds and starts on the current platform.
# Run from WSL for Linux, or from Git Bash / WSL-invoked cmd for Windows.
set -euo pipefail

echo "=== Building distribution ==="
./gradlew :app:installDist --quiet

LAUNCHER="app/build/install/jlaude/bin/jlaude"

echo ""
echo "=== Linux (WSL) smoke test ==="
OUTPUT=$("$LAUNCHER" --version 2>&1) || true
echo "$OUTPUT"
if echo "$OUTPUT" | grep -q "^jlaude "; then
    echo "  -> OK"
else
    echo "  -> FAIL"
fi

echo ""
echo "=== Windows smoke test ==="
WIN_LAUNCHER="$(wslpath -w app/build/install/jlaude/bin/jlaude.bat)"
OUTPUT=$(cmd.exe /C "$WIN_LAUNCHER" --version 2>&1 | tr -d '\r') || true
echo "$OUTPUT"
if echo "$OUTPUT" | grep -q "^jlaude "; then
    echo "  -> OK"
else
    echo "  -> FAIL (is Java 25 on your Windows PATH?)"
fi
