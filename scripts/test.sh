#!/usr/bin/env sh
set -eu

ROOT_DIR=$(CDPATH= cd -- "$(dirname "$0")/.." && pwd)
BUILD_DIR="$ROOT_DIR/build/test"
MAIN_CLASSES="$BUILD_DIR/main"
TEST_CLASSES="$BUILD_DIR/test"

rm -rf "$BUILD_DIR"
mkdir -p "$MAIN_CLASSES" "$TEST_CLASSES"

javac -d "$MAIN_CLASSES" $(find "$ROOT_DIR/src/main/java" -name "*.java" | sort)
javac -cp "$MAIN_CLASSES" -d "$TEST_CLASSES" $(find "$ROOT_DIR/src/test/java" -name "*.java" | sort)

java -cp "$MAIN_CLASSES:$TEST_CLASSES" com.sybaseconnect.SelfTestMain

