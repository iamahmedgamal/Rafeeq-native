#!/usr/bin/env bash
# الدفع المضمون: البوابتين بيتنفّذوا ونتيجتهم هي اللي بتقرر، مش grep.
# الدرس (١٩ ديسمبر): `guard | grep تسريب && git push` دفع والفرع فيه ٢٠ تسريب، لأن exit code
# الحارس اتدفن في الأنبوب. هنا كل بوابة بتوقف السكربت بنفسها.
#
# والدرس التاني (١٩ ديسمبر، ٢:٤٩): هيد اتقال عليه «أخضر» وهو مش بيكومبايل — لأن مفيش حاجة
# في البوابتين بتكومبايل. مفيش Gradle ولا Android SDK على الصندوق ده، فالكومبايل الحقيقي
# بيحصل على الرنر. فبعد الدفع السكربت بيطلق build-check ويستنى نتيجته: الرن الأخضر بقى جزء
# من الدفع، مش كلام بعده. `--no-verify` بيتخطى الخطوة دي لما يكون فيه رن شغّال بالفعل.
set -uo pipefail
BRANCH=${1:?usage: push-guarded.sh <branch> [--no-verify]}
VERIFY=1
for a in "$@"; do [ "$a" = "--no-verify" ] && VERIFY=0; done
REMOTE=origin

echo "== pre-push-check =="
if ! python3 scripts/pre-push-check.py; then
  echo "BLOCKED: pre-push-check فشل — مفيش دفع"
  exit 1
fi

echo "== muse-merge-guard =="
if ! python3 scripts/muse-merge-guard.py; then
  echo "BLOCKED: muse-merge-guard لقى تسريب — مفيش دفع"
  exit 1
fi

echo "== push =="
URL="https://x-access-token:${GH_TOKEN:?GH_TOKEN مش موجود}@github.com/iamahmedgamal/Rafeeq-native.git"
if ! git push "$URL" "HEAD:$BRANCH"; then
  echo "BLOCKED: الدفع نفسه فشل"
  exit 1
fi
SHA=$(git rev-parse --short=8 HEAD)
echo "pushed $SHA to $BRANCH"

if [ "$VERIFY" = "0" ]; then
  echo "== build-check: متخطّى (--no-verify) — الهيد ده مالوش رن أخضر =="
  exit 0
fi

echo "== build-check (الرنر هو اللي بيكومبايل) =="
gh workflow run build-check.yml -R iamahmedgamal/Rafeeq-native --ref "$BRANCH" >/dev/null 2>&1 || {
  echo "BLOCKED: مقدرتش أطلق build-check — الهيد مالوش رن أخضر"; exit 1; }
RUN=""
for _ in $(seq 1 40); do
  sleep 15
  RUN=$(gh run list -R iamahmedgamal/Rafeeq-native --workflow build-check.yml --limit 5 \
        --json databaseId,headSha,status -q ".[] | select(.headSha[0:8]==\"$SHA\") | .databaseId" | head -1)
  [ -n "$RUN" ] || continue
  ST=$(gh run view "$RUN" -R iamahmedgamal/Rafeeq-native --json status -q .status)
  [ "$ST" = "completed" ] && break
done
if [ -z "$RUN" ]; then
  echo "BLOCKED: build-check على $SHA ما ظهرش خلال ١٠ دقايق"; exit 1
fi
gh run view "$RUN" --log > /tmp/bc-guard.log 2>/dev/null
CONC=$(gh run view "$RUN" -R iamahmedgamal/Rafeeq-native --json conclusion -q .conclusion)
echo "build-check $RUN على $SHA: $CONC"
if [ "$CONC" != "success" ]; then
  echo "RED: أول الأخطاء"
  grep -o 'e: file://[^ ]* .*' /tmp/bc-guard.log | sed 's|.*/app/src|app/src|' | sort -u | head -10
  grep -E 'FAILED|expected:|but was:' /tmp/bc-guard.log | sed 's/^[^ ]* //' | head -10
  echo "BLOCKED: الهيد ده مش أخضر — متبنيش عليه ولا تقول عنه أخضر"
  exit 1
fi
echo "GREEN: $SHA بيكومبايل وتستاته عدّت (run $RUN)"
