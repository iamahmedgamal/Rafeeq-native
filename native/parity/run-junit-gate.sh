#!/bin/sh
# Compiles and runs the parity JUnit tests with plain kotlinc (the same classes Gradle compiles).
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
  app/src/main/java/eg/rafeeq/app/expenses/BudgetTotals.kt app/src/main/java/eg/rafeeq/app/expenses/ExpensesLog.kt \
  app/src/main/java/eg/rafeeq/app/expenses/ExpensesCsv.kt app/src/main/java/eg/rafeeq/app/expenses/ExpensesReport.kt \
  app/src/main/java/eg/rafeeq/app/expenses/Json.kt app/src/main/java/eg/rafeeq/app/expenses/SmartExpense.kt \
  app/src/main/java/eg/rafeeq/app/expenses/CustomCategories.kt app/src/main/java/eg/rafeeq/app/goals/GoalsStore.kt \
  app/src/main/java/eg/rafeeq/app/schools/SchoolsLogic.kt app/src/main/java/eg/rafeeq/app/schools/SchoolsJson.kt \
  app/src/main/java/eg/rafeeq/app/schools/SchoolsCache.kt app/src/main/java/eg/rafeeq/app/schools/SchoolsSource.kt \
  app/src/main/java/eg/rafeeq/app/schools/ui/SchoolsCopy.kt app/src/main/java/eg/rafeeq/app/schools/ui/SchoolsFlows.kt \
  app/src/main/java/eg/rafeeq/app/schools/ui/SchoolsUi.kt app/src/main/java/eg/rafeeq/app/schools/ui/SchoolsLocation.kt app/src/main/java/eg/rafeeq/app/schools/ui/SchoolsStates.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyModel.kt app/src/main/java/eg/rafeeq/app/family/FamilyText.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyDates.kt app/src/main/java/eg/rafeeq/app/family/FamilyPolicy.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyLogic.kt app/src/main/java/eg/rafeeq/app/family/FamilyReminders.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyPro.kt app/src/main/java/eg/rafeeq/app/family/FamilyVaccines.kt \
  app/src/main/java/eg/rafeeq/app/family/ui/FamilyUi.kt \
  app/src/main/java/eg/rafeeq/app/vault/VaultCrypto.kt app/src/main/java/eg/rafeeq/app/vault/VaultRestore.kt \
  $(find app/src/test/java/parity -name "*.kt")
CLASSES="parity.worship.WorshipParityTest parity.worship.WorshipDataTest parity.expenses.ExpensesParityTest parity.vault.VaultParityTest parity.goals.GoalsParityTest parity.expenses.SmartExpenseParityTest parity.expenses.CustomCategoriesParityTest parity.schools.SchoolsLogicParityTest parity.schools.SchoolsMergeParityTest parity.schools.SchoolsStatesTest parity.family.FamilyLogicParityTest parity.family.FamilyUiRulesTest"

# The count the tree says it has: one @Test method each. If a test file is missing from the tree, this drops with it.
EXPECTED=$(grep -rho "@Test" app/src/test/java/parity | wc -l | tr -d ' ')

OUT=$(TZ=Africa/Cairo java -cp "/tmp/parity-gate.jar:app/src/test/resources:$CP:$STDLIB" org.junit.runner.JUnitCore $CLASSES 2>&1) || { echo "$OUT"; echo "gate: FAILED (see the failure above)"; exit 1; }
echo "$OUT" | tail -2
RAN=$(echo "$OUT" | sed -n 's/^OK (\([0-9][0-9]*\) tests*)$/\1/p')
RAN=${RAN:-0}
echo "gate: ran $RAN tests, expected $EXPECTED"
if [ "$RAN" != "$EXPECTED" ]; then
  echo "gate: TEST COUNT MISMATCH - the gate ran $RAN of $EXPECTED @Test methods. A test file is missing or a class was dropped from CLASSES."
  exit 1
fi
echo "gate: PASS ($RAN tests)"
