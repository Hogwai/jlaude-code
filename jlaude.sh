#!/usr/bin/env bash
# Wrapper script to run Gradle with Java 25
export JAVA_HOME="$HOME/.sdkman/candidates/java/25.0.2-graalce"
exec ./gradlew --console=plain "$@"
