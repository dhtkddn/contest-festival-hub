#!/usr/bin/env bash
# Android 업로드 서명 키를 만든다(USER_TODO U13). 한 번만 한다.
# 비밀번호는 keytool이 직접 묻는다. 이 스크립트와 저장소 어디에도 적지 않는다.
# 만든 파일(.jks)과 비밀번호를 잃으면 같은 키로 다시 서명할 수 없다. 저장소 밖 안전한 곳에 두 군데 이상 보관한다.
set -euo pipefail

out="${1:-$HOME/yeollimpyo-upload.jks}"
if [ -e "$out" ]; then
  echo "이미 있습니다: $out (덮어쓰지 않습니다)" >&2
  exit 1
fi
case "$out" in
  "$(cd "$(dirname "$0")/../.." && pwd)"/*) echo "저장소 안에는 만들지 않습니다. 다른 경로를 주세요." >&2; exit 1 ;;
esac

keytool -genkeypair -v \
  -keystore "$out" \
  -alias yeollimpyo-upload \
  -keyalg RSA -keysize 2048 -validity 10000

echo
echo "만들었습니다: $out"
echo "이 파일과 방금 정한 비밀번호를 안전한 곳에 보관하세요. 다음 순서는 docs/app-release.md를 보세요."
