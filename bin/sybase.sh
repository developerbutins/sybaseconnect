#!/usr/bin/env sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname "$0")" && pwd)
APP_HOME=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)
CONFIG_FILE=${SYBASECONNECT_CONFIG:-"$APP_HOME/conf/app.properties"}
SECRETS_FILE=${SYBASECONNECT_SECRETS:-"$APP_HOME/conf/secrets.properties"}
APP_JAR=${SYBASECONNECT_APP_JAR:-"$APP_HOME/lib/sybaseconnect-app.jar"}

read_property() {
  key=$1
  file=$2
  if [ ! -f "$file" ]; then
    return 0
  fi
  awk -F= -v key="$key" '$1 == key {print substr($0, index($0, "=") + 1)}' "$file" | tail -n 1 | tr -d '\r'
}

JAVA_HOME_FROM_CONFIG=$(read_property "runtime.javaHome" "$CONFIG_FILE")
JAVA_BIN=""

if [ -n "$JAVA_HOME_FROM_CONFIG" ] && [ -x "$JAVA_HOME_FROM_CONFIG/bin/java" ]; then
  JAVA_BIN="$JAVA_HOME_FROM_CONFIG/bin/java"
elif [ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/java" ]; then
  JAVA_BIN="${JAVA_HOME}/bin/java"
else
  JAVA_BIN=$(command -v java || true)
fi

if [ -z "$JAVA_BIN" ]; then
  echo "No usable java binary found. Configure runtime.javaHome or JAVA_HOME." >&2
  exit 1
fi

if [ ! -f "$APP_JAR" ]; then
  echo "Application jar not found: $APP_JAR" >&2
  exit 1
fi

exec "$JAVA_BIN" -cp "$APP_JAR" com.sybaseconnect.Main --config "$CONFIG_FILE" --secrets "$SECRETS_FILE" "$@"
