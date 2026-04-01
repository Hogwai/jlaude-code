#!/usr/bin/env bash
# Build and/or run the GraalVM native binary.
#   ./jlaude-native.sh             Run the native binary (build first if missing)
#   ./jlaude-native.sh build       Build the native binary only
#   ./jlaude-native.sh [args...]   Run the native binary with arguments

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
BINARY="$SCRIPT_DIR/app/build/native/nativeCompile/jlaude"
GRAALVM_HOME="$HOME/.sdkman/candidates/java/25.0.2-graalce"

build() {
    if [ ! -d "$GRAALVM_HOME" ]; then
        echo "GraalVM CE 25 not found. Install it with:"
        echo "  sdk install java 25.0.2-graalce"
        exit 1
    fi
    echo "Building native binary..."
    JAVA_HOME="$GRAALVM_HOME" "$SCRIPT_DIR/gradlew" nativeCompile --no-configuration-cache
    echo "Binary ready at: $BINARY"
}

if [ "${1:-}" = "build" ]; then
    build
    exit 0
fi

if [ ! -f "$BINARY" ]; then
    build
fi

exec "$BINARY" "$@"
