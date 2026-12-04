#!/bin/sh
# Compiles and runs the two parity JUnit tests with plain kotlinc (the same classes Gradle compiles).
# On the build box, `./gradlew test --tests 'parity.*'` runs them through Gradle instead.
set -eu
cd "$(dirname "$0")/../.."
KOTLINC=${KOTLINC:-$HOME/tools-bin/kotlinc/bin/kotlinc}
LIB=$(dirname "$KOTLINC")/../lib
JARS=${JARS:-$HOME/tools-bin}
CP="$JARS/junit-4.13.2.jar:$JARS/hamcrest-core-1.3.jar:$JARS/json-20240303.jar"
STDLIB="$LIB/kotlin-stdlib.jar"
$KOTLINC -nowarn -cp "$CP" -d /tmp/parity-gate.jar \
  $(find app/src/main/java/eg/rafeeq/app/worship -maxdepth 1 -name "*.kt") \
  native/parity/tables/PrayerCityTables.kt native/parity/tables/MushafTables.kt \
  app/src/main/java/eg/rafeeq/app/expenses/BudgetTotals.kt app/src/main/java/eg/rafeeq/app/expenses/ExpensesLog.kt \
  app/src/main/java/eg/rafeeq/app/expenses/ExpensesCsv.kt app/src/main/java/eg/rafeeq/app/expenses/ExpensesReport.kt \
  app/src/main/java/eg/rafeeq/app/expenses/Json.kt app/src/main/java/eg/rafeeq/app/vault/VaultCrypto.kt app/src/main/java/eg/rafeeq/app/vault/VaultRestore.kt \
  $(find app/src/test/java/parity -name "*.kt")
TZ=Africa/Cairo java -cp "/tmp/parity-gate.jar:app/src/test/resources:$CP:$STDLIB" org.junit.runner.JUnitCore \
  parity.worship.WorshipParityTest parity.worship.WorshipDataTest parity.expenses.ExpensesParityTest parity.vault.VaultParityTest
