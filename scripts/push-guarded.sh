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

URL="https://x-access-token:${GH_TOKEN:?GH_TOKEN مش موجود}@github.com/iamahmedgamal/Rafeeq-native.git"

# wait_green <sha> — polls the build-check run for that sha and exits the script on red. Prints nothing on green.
wait_green() {
  local sha=$1 run="" st conc
  for _ in $(seq 1 60); do
    sleep 15
    run=$(gh run list -R iamahmedgamal/Rafeeq-native --workflow build-check.yml --limit 8 \
          --json databaseId,headSha -q ".[] | select(.headSha[0:8]==\"$sha\") | .databaseId" | head -1)
    [ -n "$run" ] || continue
    st=$(gh run view "$run" -R iamahmedgamal/Rafeeq-native --json status -q .status)
    [ "$st" = "completed" ] && break
  done
  if [ -z "$run" ]; then echo "BLOCKED: build-check على $sha ما ظهرش خلال ١٥ دقيقة"; exit 1; fi
  gh run view "$run" --log > /tmp/bc-guard.log 2>/dev/null
  conc=$(gh run view "$run" -R iamahmedgamal/Rafeeq-native --json conclusion -q .conclusion)
  echo "build-check $run على $sha: $conc"
  if [ "$conc" != "success" ]; then
    echo "RED: أول الأخطاء"
    grep -o 'e: file://[^ ]* .*' /tmp/bc-guard.log | sed 's|.*/app/src|app/src|' | sort -u | head -10
    grep -E 'FAILED|expected:|but was:' /tmp/bc-guard.log | sed 's/^[^ ]* //' | head -10
    echo "BLOCKED: الهيد ده مش أخضر — متبنيش عليه ولا تقول عنه أخضر"
    exit 1
  fi
  echo "GREEN: $sha بيكومبايل وتستاته عدّت (run $run)"
}

# البناء قبل الدفع (١٩ ديسمبر): كوميت لمس app/src وصل الفرع و`Unresolved reference: heightIn` فيه،
# والبناء اللي بعده هو اللي مسكه. القاعدة: أي حاجة في app/src أو build.gradle أو *.xml مش متبنية = مش
# موجودة. فبنبنيها على فرع build-check/** الأول، وبندفع بعد الأخضر. كوميت في docs/scripts/تستات بس
# ما بيأثرش على assembleDebug، فبيدفع مباشرة — قاعدة بتتلفّ عليها أسوأ من قاعدة مش موجودة.
# المرجع لازم يكون محدَّث: `origin/<branch>` المحلي ممكن يكون قديم فيحسب كوميتات مدفوعة كإنها جديدة.
git fetch --quiet "$REMOTE" "$BRANCH" >/dev/null 2>&1 || true
touches_build=$(git diff --name-only "origin/$BRANCH..HEAD" 2>/dev/null \
  | grep -E '^(app/src/|build\.gradle|.*\.xml$)' | head -5)
if [ -n "$touches_build" ]; then
  echo "== build before push (app/src أو build.gradle أو xml اتلمس) =="
  echo "$touches_build" | sed 's/^/  /'
  PRE="build-check/pre-$(git rev-parse --short=8 HEAD)"
  git push "$URL" "HEAD:refs/heads/$PRE" >/dev/null 2>&1 || { echo "BLOCKED: مقدرتش أدفع فرع البناء المسبق"; exit 1; }
  gh workflow run build-check.yml -R iamahmedgamal/Rafeeq-native --ref "$PRE" >/dev/null 2>&1 || true
  sleep 8
  wait_green "$(git rev-parse --short=8 HEAD)"
fi

echo "== push =="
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
