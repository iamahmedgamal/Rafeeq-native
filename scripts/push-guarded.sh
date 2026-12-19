#!/usr/bin/env bash
# الدفع المضمون: البوابتين بيتنفّذوا ونتيجتهم هي اللي بتقرر، مش grep.
# الدرس (١٩ ديسمبر): `guard | grep تسريب && git push` دفع والفرع فيه ٢٠ تسريب، لأن exit code
# الحارس اتدفن في الأنبوب. هنا كل بوابة بتوقف السكربت بنفسها.
set -uo pipefail
BRANCH=${1:?usage: push-guarded.sh <branch>}
REMOTE=${2:-origin}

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
exec git push "$URL" "HEAD:$BRANCH"
