#!/bin/sh
# Lane E pure-logic parity: legacy expenses/budget JS vs the Kotlin port.
set -eu
cd "$(dirname "$0")/../.."
KOTLINC=${KOTLINC:-$HOME/tools-bin/kotlinc/bin/kotlinc}
STDLIB=$(dirname "$KOTLINC")/../lib/kotlin-stdlib.jar
RAFEEQ_LEGACY_ROOT=native/parity/legacy TZ=Africa/Cairo node native/parity/expenses/gen-fixtures.mjs
$KOTLINC -nowarn -d /tmp/expenses-parity.jar \
  app/src/main/java/eg/rafeeq/app/expenses/BudgetTotals.kt app/src/main/java/eg/rafeeq/app/expenses/ExpensesLog.kt \
  app/src/main/java/eg/rafeeq/app/expenses/ExpensesCsv.kt app/src/main/java/eg/rafeeq/app/expenses/ExpensesReport.kt \
  app/src/main/java/eg/rafeeq/app/expenses/Json.kt \
  app/src/test/java/parity/expenses/ExpensesCases.kt \
  app/src/test/java/parity/expenses/ExpensesParityMain.kt
TZ=Africa/Cairo java -cp "/tmp/expenses-parity.jar:$STDLIB" parity.expenses.ExpensesParityMainKt native/parity/expenses/out
node native/parity/compare.mjs native/parity/expenses
