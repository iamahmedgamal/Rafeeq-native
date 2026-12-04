#!/bin/sh
# Lane A pure-logic parity: legacy JS vs the Kotlin port.
# Needs node, a JDK and the Kotlin compiler (KOTLINC=path if not ~/tools-bin/kotlinc/bin/kotlinc).
set -eu
cd "$(dirname "$0")/../.."
KOTLINC=${KOTLINC:-$HOME/tools-bin/kotlinc/bin/kotlinc}
RAFEEQ_LEGACY_ROOT=native/parity/legacy TZ=Africa/Cairo node native/parity/worship/gen-fixtures.mjs
$KOTLINC -nowarn -d /tmp/worship-parity.jar \
  $(find app/src/main/java/eg/rafeeq/app/worship native/parity/worship/generated -name "*.kt") app/src/main/java/eg/rafeeq/app/expenses/Json.kt \
  native/parity/worship/ParityMain.kt
STDLIB=$(dirname "$KOTLINC")/../lib/kotlin-stdlib.jar
TZ=Africa/Cairo java -cp "/tmp/worship-parity.jar:$STDLIB" parity.worship.ParityMainKt native/parity/worship/out
node native/parity/compare.mjs native/parity/worship
