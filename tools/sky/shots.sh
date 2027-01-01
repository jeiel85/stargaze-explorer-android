#!/bin/bash
# 앱 화면을 셰이더가 그린 하늘 위에 얹어 찍는다.  tools/sky/shots.sh <둘 폴더> [data=별 자료 폴더]
# 빌드 명령은 BUILD로 바꿀 수 있다(기본 ./gradlew).
set -e
cd "$(dirname "$0")/../.."; mkdir -p "$1"; export SHOTS="$(cd "$1" && (pwd -W 2>/dev/null || pwd))"; export PYTHONUTF8=1
python tools/sky/preview.py "$SHOTS/bg1.png" ${2:+"$2"} 1078x2340 t:2027-01-10T19:30,az:215,alt:17,fov:72
python tools/sky/preview.py "$SHOTS/bg2.png" ${2:+"$2"} 1078x2340 t:2027-01-10T22:40,az:176,alt:46,fov:92,focus:Ori
python tools/sky/preview.py "$SHOTS/bg3.png" ${2:+"$2"} 1078x2340 t:2027-01-10T22:40,az:176,alt:43.5,fov:70.4,focus:Ori
python tools/sky/preview.py "$SHOTS/bg4.png" ${2:+"$2"} 1078x2340 t:2027-08-06T22:30,az:190,alt:21,fov:84,focus:Sgr
python tools/sky/preview.py "$SHOTS/bg5.png" ${2:+"$2"} 1078x2340 t:2027-01-05T18:26,az:290,alt:24,fov:84,focus:Cyg
python tools/sky/preview.py "$SHOTS/bg6.png" ${2:+"$2"} 1078x2340 t:2027-08-06T22:30,az:190,alt:21,fov:84,focus:Sgr,red:1
${BUILD:-./gradlew} :app:testDebugUnitTest --tests '*PagesShot*' -Proborazzi.test.record=true
