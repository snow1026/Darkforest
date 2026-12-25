#!/usr/bin/env bash
# 사용법: server.sh prepare|check <paper|folia|spigot> <Minecraft 버전>
# server/plugins에 Darkforest JAR을 넣어 둔 상태에서 실행함
set -euo pipefail

action=$1 platform=$2 minecraft=$3
root=$(cd "$(dirname "$0")/../.." && pwd)
server=$root/server

prepare() {
  mkdir -p "$server/plugins"
  local snowlib
  snowlib=$(sed -n 's/^snowlibVersion=//p' "$root/gradle.properties" | tr -d '\r')
  curl -fsSL --retry 3 -o "$server/plugins/SnowLibrary.jar" \
    "https://github.com/snow1026/SnowLib/releases/download/v$snowlib/SnowLibrary-$snowlib.jar"

  if [ "$platform" = spigot ]; then
    [ -s "$server/server.jar" ] && return
    local work
    work=$(mktemp -d)
    curl -fsSL --retry 3 -o "$work/BuildTools.jar" \
      https://hub.spigotmc.org/jenkins/job/BuildTools/lastSuccessfulBuild/artifact/target/BuildTools.jar
    (cd "$work" && java -jar BuildTools.jar --rev "$minecraft" --final-name server.jar --output-dir "$server" > build.log 2>&1) \
      || { tail -n 80 "$work/build.log"; exit 1; }
  else
    # 최신 빌드의 다운로드 주소. 새 버전은 stable 채널이 없을 수 있어 채널을 가리지 않음
    local url
    url=$(curl -fsSL --retry 3 -A "Darkforest-CI (https://github.com/snow1026/Darkforest)" \
      "https://fill.papermc.io/v3/projects/$platform/versions/$minecraft/builds/latest" | jq -r '.downloads["server:default"].url')
    curl -fsSL --retry 3 -A "Darkforest-CI (https://github.com/snow1026/Darkforest)" -o "$server/server.jar" "$url"
  fi
}

# 서버가 켜지거나 중간에 멈출 때까지 최대 7분 기다림
wait_ready() {
  local waited=0
  until grep -qE 'Done \(|crash report|Failed to start' run.log || [ "$waited" -ge 420 ]; do
    sleep 3
    waited=$((waited + 3))
  done
}

check() {
  cd "$server"
  echo "eula=true" > eula.txt
  printf 'server-ip=127.0.0.1\nonline-mode=false\nview-distance=2\nsimulation-distance=2\n' > server.properties
  : > run.log
  { wait_ready; sleep 15; echo "darkforest reload"; sleep 5; echo stop; } \
    | java -Xmx3G -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar server.jar --nogui > run.log 2>&1 || true

  if ! grep -q 'Done (' run.log; then
    cat run.log
    echo "::error::서버가 시작되지 않았습니다."
    exit 1
  fi
  grep 'Darkforest' run.log

  grep -q "\[정상\] 플랫폼: $platform, Minecraft $minecraft," run.log || { echo "::error::플랫폼을 올바르게 감지하지 못했습니다."; exit 1; }
  grep -q '설정을 다시 불러왔습니다' run.log || { echo "::error::설정을 다시 읽지 못했습니다."; exit 1; }
  if grep -q '\[Darkforest\].*\[실패\]' run.log || grep -E 'Exception|Error' run.log | grep -q 'darkforest'; then
    echo "::error::시작하지 못한 모듈이나 예외가 있습니다."
    exit 1
  fi
}

"$action"
