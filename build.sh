#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
JAVA8_HOME="${JAVA8_HOME:-/usr/lib/jvm/java-8-openjdk-amd64}"
JAVAC="$JAVA8_HOME/bin/javac"
JAR="$JAVA8_HOME/bin/jar"
JAVA="$JAVA8_HOME/bin/java"
BUILD="$ROOT/build"
DIST="$ROOT/dist"

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/stubs" "$BUILD/test" "$BUILD/forge1710" "$BUILD/forge" "$BUILD/fabric" "$BUILD/stdio" "$DIST"
find "$DIST" -maxdepth 1 -type f \( -name 'replaymod-mcp-*.jar' -o -name 'index.json' \) -delete

echo "== compile shared core + bridge + detection (Java 8) =="
find "$ROOT/core/src/main/java" "$ROOT/bridge/src/main/java" -name '*.java' > "$BUILD/shared.sources"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -d "$BUILD/classes" @"$BUILD/shared.sources"

echo "== compile loader stubs =="
find "$ROOT/platform/stubs" -name '*.java' > "$BUILD/stub.sources"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -d "$BUILD/stubs" @"$BUILD/stub.sources"

echo "== compile entrypoints =="
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -cp "$BUILD/classes:$BUILD/stubs" -d "$BUILD/forge1710" \
  "$ROOT/platform/forge1710/src/main/java/com/replaymodmcp/forge/ReplayModMcpForge1710.java"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -cp "$BUILD/classes:$BUILD/stubs" -d "$BUILD/forge" \
  "$ROOT/platform/forge/src/main/java/com/replaymodmcp/forge/ForgeEntrypoint.java" \
  "$ROOT/platform/forge/src/main/java/com/replaymodmcp/forge/TickRegistration.java" \
  "$ROOT/platform/forge/src/main/java/com/replaymodmcp/forge/LegacyTickHandler.java" \
  "$ROOT/platform/forge/src/main/java/com/replaymodmcp/forge/ModernTickHandler.java"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -cp "$BUILD/classes:$BUILD/stubs" -d "$BUILD/fabric" \
  "$ROOT/platform/fabric/src/main/java/com/replaymodmcp/fabric/ReplayModMcpFabric.java"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -d "$BUILD/stdio" \
  "$ROOT/stdio/src/main/java/com/replaymodmcp/stdio/StdioBridge.java"

echo "== compile and run tests =="
find "$ROOT/core/src/test/java" -name '*.java' > "$BUILD/test.sources"
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -cp "$BUILD/classes" -d "$BUILD/test" @"$BUILD/test.sources"
"$JAVA" -Djava.awt.headless=true -cp "$BUILD/classes:$BUILD/test" com.replaymodmcp.AddonTests

echo "== package stdio bridge =="
printf 'Manifest-Version: 1.0\nMain-Class: com.replaymodmcp.stdio.StdioBridge\n' > "$BUILD/stdio.mf"
"$JAR" cfm "$DIST/replaymod-mcp-stdio.jar" "$BUILD/stdio.mf" -C "$BUILD/stdio" .

echo "== package universal addon jar =="
python3 "$ROOT/tools/package_universal.py" "$ROOT" "$BUILD" "$DIST"

echo "== verify packaged jars =="
python3 "$ROOT/tools/verify_artifacts.py" "$DIST"

echo "== inspect universal jar entries =="
"$JAVA" -cp "$BUILD/classes:$BUILD/test:$BUILD/stubs" com.replaymodmcp.UniversalJarTests "$DIST/replaymod-mcp.jar"

echo "== verify ReplayMod camera API on downloaded jars when present =="
python3 "$ROOT/tools/verify_replaymod_api.py" /tmp/rmjars || true

echo "Build complete. Universal jar: $DIST/replaymod-mcp.jar"
ls -1 "$DIST"
