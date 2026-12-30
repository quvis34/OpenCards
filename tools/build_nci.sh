#!/bin/sh
# SPDX-License-Identifier: AGPL-3.0-or-later
# Builds the standalone NFC helper dex from source.
# Gradle sets ANDROID_JAR, D8, OUT and WORK. The local build script may set
# R8_JAR instead of D8 and uses its own OUT/WORK paths.
set -e
cd "$(dirname "$0")/.."

ANDROID_JAR="${ANDROID_JAR:?ANDROID_JAR is required}"
OUT="${OUT:-build/nci-assets}"
WORK="${WORK:-build/nci-work}"
JAVAC="${JAVAC:-javac}"

rm -rf "$WORK"
mkdir -p "$WORK/stubs" "$WORK/classes" "$WORK/dex" "$OUT"

# Compile tiny stubs for hidden framework classes. They are used only for
# javac; they must not end up in the final dex.
"$JAVAC" --release 11 -d "$WORK/stubs" $(find tools/nci/stubs -name '*.java')
"$JAVAC" --release 11 -cp "$WORK/stubs" -d "$WORK/classes" tools/nci/Nci.java

if [ -n "$D8" ]; then
    "$D8" --lib "$ANDROID_JAR" --min-api 26 \
        --output "$WORK/dex" $(find "$WORK/classes" -name '*.class')
else
    R8_JAR="${R8_JAR:?D8 or R8_JAR is required}"
    java -cp "$R8_JAR" com.android.tools.r8.D8 \
        --lib "$ANDROID_JAR" --min-api 26 \
        --output "$WORK/dex" $(find "$WORK/classes" -name '*.class')
fi

cp "$WORK/dex/classes.dex" "$OUT/nci.dex"
ls -lh "$OUT/nci.dex"
