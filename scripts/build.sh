#!/usr/bin/env sh
set -eu

ROOT_DIR=$(CDPATH= cd -- "$(dirname "$0")/.." && pwd)
BUILD_DIR="$ROOT_DIR/build/app"
DIST_DIR="$ROOT_DIR/dist"
CLASSES_DIR="$BUILD_DIR/classes"
APP_JAR="$DIST_DIR/lib/sybaseconnect-app.jar"

rm -rf "$BUILD_DIR" "$DIST_DIR"
mkdir -p "$CLASSES_DIR" "$DIST_DIR/lib" "$DIST_DIR/bin" "$DIST_DIR/conf" "$DIST_DIR/windows" "$DIST_DIR/drivers"

javac -d "$CLASSES_DIR" $(find "$ROOT_DIR/src/main/java" -name "*.java" | sort)
jar cfe "$APP_JAR" com.sybaseconnect.mcp.McpServerMain -C "$CLASSES_DIR" .

cp "$ROOT_DIR/bin/sybase.sh" "$DIST_DIR/bin/sybase.sh"
chmod +x "$DIST_DIR/bin/sybase.sh"
cp "$ROOT_DIR/windows/run-mcp.bat" "$DIST_DIR/windows/run-mcp.bat"
cp "$ROOT_DIR/windows/run-mcp.ps1" "$DIST_DIR/windows/run-mcp.ps1"
cp "$ROOT_DIR/conf/app.properties" "$DIST_DIR/conf/app.properties"
cp "$ROOT_DIR/conf/app.properties.example" "$DIST_DIR/conf/app.properties.example"
cp "$ROOT_DIR/conf/secrets.properties.example" "$DIST_DIR/conf/secrets.properties.example"
cp "$ROOT_DIR/README.md" "$DIST_DIR/README.md"
if [ -d "$ROOT_DIR/drivers" ]; then
  cp "$ROOT_DIR/drivers"/*.jar "$DIST_DIR/drivers/" 2>/dev/null || true
fi

echo "Build complete: $DIST_DIR"
