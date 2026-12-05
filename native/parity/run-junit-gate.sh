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
  app/src/main/java/eg/rafeeq/app/schools/ui/SchoolsLoader.kt app/src/main/java/eg/rafeeq/app/storage/KeyValueStore.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyModel.kt app/src/main/java/eg/rafeeq/app/family/FamilyText.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyDates.kt app/src/main/java/eg/rafeeq/app/family/FamilyPolicy.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyLogic.kt app/src/main/java/eg/rafeeq/app/family/FamilyReminders.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyPro.kt app/src/main/java/eg/rafeeq/app/family/FamilyVaccines.kt app/src/main/java/eg/rafeeq/app/family/FamilyVaccineEvidence.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyFever.kt app/src/main/java/eg/rafeeq/app/family/FamilyRecords.kt \
  app/src/main/java/eg/rafeeq/app/family/FamilyWho.kt app/src/main/java/eg/rafeeq/app/family/FamilyGuides.kt app/src/main/java/eg/rafeeq/app/family/FamilyGuidesEdit.kt app/src/main/java/eg/rafeeq/app/family/FamilyGuidesFilter.kt app/src/main/java/eg/rafeeq/app/family/FamilyReport.kt app/src/main/java/eg/rafeeq/app/family/FamilySafety.kt app/src/main/java/eg/rafeeq/app/family/FamilyDoseLog.kt app/src/main/java/eg/rafeeq/app/family/Vitals.kt app/src/main/java/eg/rafeeq/app/family/MedicalCard.kt app/src/main/java/eg/rafeeq/app/family/InfantLog.kt \
  app/src/main/java/eg/rafeeq/app/family/ui/FamilyUi.kt app/src/main/java/eg/rafeeq/app/family/FamilyJson.kt \
  app/src/main/java/eg/rafeeq/app/export/Xlsx.kt app/src/main/java/eg/rafeeq/app/export/FamilyWorkbooks.kt \
  app/src/main/java/eg/rafeeq/app/vault/VaultCrypto.kt app/src/main/java/eg/rafeeq/app/vault/VaultRestore.kt \
  $(find app/src/test/java/parity -name "*.kt")
CLASSES="parity.worship.WorshipParityTest parity.worship.WorshipDataTest parity.expenses.ExpensesParityTest parity.vault.VaultParityTest parity.goals.GoalsParityTest parity.expenses.SmartExpenseParityTest parity.expenses.CustomCategoriesParityTest parity.schools.SchoolsLogicParityTest parity.schools.SchoolsMergeParityTest parity.schools.SchoolsStatesTest parity.family.FamilyLogicParityTest parity.family.FamilyUiRulesTest parity.family.FamilyJsonTest parity.family.FamilyFeverTest parity.family.FamilyRecordsTest parity.family.FamilyGuidesTest parity.family.FamilyReportTest parity.family.FamilySafetyTest parity.family.FamilyDoseLogTest parity.family.VitalsParityTest parity.family.MedicalCardTest parity.family.InfantLogTest parity.schools.SchoolsLoaderTest parity.family.FamilyMembersTest parity.family.FamilyVaccinesUiTest parity.export.XlsxTest parity.export.FamilyWorkbooksTest"

# The count the tree says it has: one @Test method each. If a test file is missing from the tree, this drops with it.
EXPECTED=$(grep -rho "@Test" app/src/test/java/parity | wc -l | tr -d ' ')

# Duplicate-class check. A declaration can collide with a file outside the compile list above, which is how
# WhoRow was declared twice and only a full Gradle build would have noticed. This scans every source file in
# the lanes this tree owns, keys each top-level type by its package, and fails on any repeat. File-private
# declarations are skipped: two files may each have their own private helper.
DUP=$(for f in $(find app/src/main/java/eg/rafeeq/app/schools app/src/main/java/eg/rafeeq/app/family app/src/main/java/eg/rafeeq/app/lanes -name '*.kt'); do
  pkg=$(sed -n 's/^package[[:space:]]\{1,\}\([A-Za-z0-9_.]*\).*/\1/p' "$f" | head -1)
  grep -hoE '^(private[[:space:]]+)?(data[[:space:]]+)?(sealed[[:space:]]+)?(abstract[[:space:]]+)?(enum[[:space:]]+)?(annotation[[:space:]]+)?(class|object|interface)[[:space:]]+[A-Za-z_][A-Za-z0-9_]*' "$f" \
    | grep -v '^private' | awk -v p="$pkg" '{print p"."$NF}'
done | sort | uniq -d)
if [ -n "$DUP" ]; then
  echo "gate: DUPLICATE CLASS DECLARATIONS"
  echo "$DUP"
  exit 1
fi
echo "gate: no duplicate class declarations"

# Working-directory guard. Gradle runs unit tests from the module directory with the resources on the classpath;
# this gate runs from the repo root. A test that reads app/src/test/resources by path passes here and fails
# there, which is how a green round stopped meaning anything. Resources must come through parity.resourceText.
PATHY=$(grep -rlE '^[[:space:]]*[^/[:space:]].*(Paths\.get\(|Files\.(read|write|exists))' app/src/test/java/parity || true)
if [ -n "$PATHY" ]; then
  echo "gate: TEST READS THE FILESYSTEM - use parity.resourceText so the classpath agrees with Gradle"
  echo "$PATHY"
  exit 1
fi
echo "gate: no test reads the filesystem"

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
