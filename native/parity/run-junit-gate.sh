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

# Tests that cannot compile off-device. The Android SDK is not here, so a parity test that needs a class which
# itself imports android.* (android.icu in DateText, for one) only runs under Gradle. Such tests are named out
# loud below, never dropped silently, and the compile error is still the backstop: a new test that needs one of
# these classes fails here and tells you to extend the list.
ANDROID_MAIN=$(grep -rlE '^import android\.' app/src/main/java/eg/rafeeq/app || true)
ANDROID_TYPES=$(for f in $ANDROID_MAIN; do
  pkg=$(sed -n 's/^package[[:space:]]\{1,\}\([A-Za-z0-9_.]*\).*/\1/p' "$f" | head -1)
  grep -hoE '^(private[[:space:]]+)?(data[[:space:]]+)?(sealed[[:space:]]+)?(abstract[[:space:]]+)?(enum[[:space:]]+)?(annotation[[:space:]]+)?(class|object|interface)[[:space:]]+[A-Za-z_][A-Za-z0-9_]*' "$f" \
    | grep -v '^private' | awk -v p="$pkg" '{print p"."$NF}'
done | sort -u)
SKIP_FILES=""
for f in $(find app/src/test/java/parity -name "*.kt"); do
  if grep -qE '^import android\.' "$f"; then SKIP_FILES="$SKIP_FILES $f"; continue; fi
  for t in $ANDROID_TYPES; do
    if grep -qE "^import $t\$" "$f"; then SKIP_FILES="$SKIP_FILES $f"; break; fi
  done
done
SKIP_FILTER=""
for f in $SKIP_FILES; do SKIP_FILTER="$SKIP_FILTER ! -path $f"; done
TEST_FILES=$(find app/src/test/java/parity -name "*.kt" $SKIP_FILTER)

# Main sources that cannot compile off-device, because they import android.* or need a class that does. They are
# excluded by name and printed, and the count is asserted for the same reason as the test skips: an exclusion
# that nobody wrote down is a gate that covers less than it says.
MAIN_SKIP="app/src/main/java/eg/rafeeq/app/worship/PermissionPanels.kt app/src/main/java/eg/rafeeq/app/worship/DeviceCity.kt"
EXPECTED_MAIN_SKIPS=2
MAIN_SKIP_COUNT=$(echo $MAIN_SKIP | wc -w | tr -d ' ')
if [ "$MAIN_SKIP_COUNT" != "$EXPECTED_MAIN_SKIPS" ]; then
  echo "gate: MAIN SKIP COUNT CHANGED - $MAIN_SKIP_COUNT main sources excluded, EXPECTED_MAIN_SKIPS says $EXPECTED_MAIN_SKIPS."
  exit 1
fi
for f in $MAIN_SKIP; do echo "gate: SKIPPED main source, needs the Android SDK: $f"; done
WORSHIP_FILES=$(find app/src/main/java/eg/rafeeq/app/worship -maxdepth 1 -name "*.kt")
for f in $MAIN_SKIP; do WORSHIP_FILES=$(echo "$WORSHIP_FILES" | grep -v "^$f$" || true); done
for f in $SKIP_FILES; do echo "gate: SKIPPED, needs the Android SDK and runs under Gradle: $f"; done

# A skip is counted, not just printed. A gate that can quietly skip a growing list of tests turns green over
# less and less work, so the number is asserted: add a skip without raising EXPECTED_SKIPS and this fails.
EXPECTED_SKIPS=1   # parity/home/HomeDateParityTest.kt: DateText imports android.icu
SKIP_COUNT=$(echo $SKIP_FILES | wc -w | tr -d ' ')
if [ "$SKIP_COUNT" != "$EXPECTED_SKIPS" ]; then
  echo "gate: FAIL, skipped $SKIP_COUNT test files but EXPECTED_SKIPS is $EXPECTED_SKIPS. If the new skip is right, raise the number in this script; if not, the test needs to stay compilable off-device."
  exit 1
fi
echo "gate: skipped $SKIP_COUNT of the parity test files, as expected"
$KOTLINC -nowarn -cp "$CP" -d /tmp/parity-gate.jar \
  $WORSHIP_FILES \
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
  app/src/main/java/eg/rafeeq/app/family/FamilyWho.kt app/src/main/java/eg/rafeeq/app/family/FamilyGuides.kt app/src/main/java/eg/rafeeq/app/family/FamilyGuidesEdit.kt app/src/main/java/eg/rafeeq/app/family/FamilyGuidesFilter.kt app/src/main/java/eg/rafeeq/app/family/FamilyReport.kt app/src/main/java/eg/rafeeq/app/family/FamilyWorkbookRows.kt app/src/main/java/eg/rafeeq/app/family/FamilySafety.kt app/src/main/java/eg/rafeeq/app/family/FamilyDoseLog.kt app/src/main/java/eg/rafeeq/app/family/Vitals.kt app/src/main/java/eg/rafeeq/app/family/MedicalCard.kt app/src/main/java/eg/rafeeq/app/family/InfantLog.kt \
  app/src/main/java/eg/rafeeq/app/family/ui/FamilyUi.kt app/src/main/java/eg/rafeeq/app/family/FamilyJson.kt \
  app/src/main/java/eg/rafeeq/app/export/Xlsx.kt app/src/main/java/eg/rafeeq/app/export/FamilyWorkbooks.kt \
  app/src/main/java/eg/rafeeq/app/vault/VaultCrypto.kt app/src/main/java/eg/rafeeq/app/vault/VaultRestore.kt \
  $TEST_FILES
CLASSES="parity.worship.WorshipParityTest parity.worship.WorshipDataTest parity.expenses.ExpensesParityTest parity.vault.VaultParityTest parity.goals.GoalsParityTest parity.expenses.SmartExpenseParityTest parity.expenses.CustomCategoriesParityTest parity.schools.SchoolsLogicParityTest parity.schools.SchoolsMergeParityTest parity.schools.SchoolsStatesTest parity.family.FamilyLogicParityTest parity.family.FamilyUiRulesTest parity.family.FamilyJsonTest parity.family.FamilyFeverTest parity.family.FamilyRecordsTest parity.family.FamilyGuidesTest parity.family.FamilyReportTest parity.family.FamilySafetyTest parity.family.FamilyDoseLogTest parity.family.VitalsParityTest parity.family.MedicalCardTest parity.family.InfantLogTest parity.schools.SchoolsLoaderTest parity.family.FamilyMembersTest parity.family.FamilyVaccinesUiTest parity.family.WeightChartGeometryTest parity.export.XlsxTest parity.export.FamilyWorkbooksTest parity.family.FamilyWorkbookRowsTest"

# The count the tree says it has: one @Test method each. If a test file is missing from the tree, this drops with it.
EXPECTED=$(grep -rho "@Test" $TEST_FILES | wc -l | tr -d ' ')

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
