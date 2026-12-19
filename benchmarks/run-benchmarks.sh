#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

VERSION="4.5.0"
JAR="${JAUDIO_ALL_JAR:-target/jaudio-${VERSION}-all.jar}"
SOURCES="benchmarks/src/main/java/io/github/maxid/jaudio/benchmarks/JaudioBenchmarks.java"
CLASSES="benchmarks/target/classes"

if [ ! -f "$JAR" ]; then
  echo "Missing $JAR. Build it first with: mvn -DskipTests package" >&2
  exit 1
fi

mkdir -p "$CLASSES"
# The benchmark harness uses JDK 17 management APIs. The library itself targets Java 11.
javac --release 17 -Xlint:-deprecation -d "$CLASSES" -cp "$JAR" "$SOURCES"

java ${JAVA_OPTS:-} -cp "$JAR:$CLASSES" \
  io.github.maxid.jaudio.benchmarks.JaudioBenchmarks "$@"
