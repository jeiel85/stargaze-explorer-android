# 별자리 탐험

휴대전화를 하늘로 들면 그 방향의 별과 별자리를 제자리에 그려 주는 Android 앱입니다. 지금 있는 곳과 시각으로 별의 방위와 고도를 계산하고, 오늘 밤 안내, 여든여덟 별자리 도감, 관측 일기, 관측 명소를 같은 하늘 위에 얹었습니다. 계정이나 서버 없이 기록은 기기에만 저장합니다. 화면 글은 한국어만 있습니다.

[소개 페이지](https://jeiel85.github.io/stargaze-explorer-android/) · [개인정보 처리방침](https://jeiel85.github.io/stargaze-explorer-android/privacy.html)

## 화면

| 탭 | 하는 일 |
| --- | --- |
| 하늘 | 방향 센서나 손으로 둘러보는 실제 하늘. 가운데 온 별자리의 선을 긋고 이름을 보여 줍니다. 시각 눈금을 끌면 하늘이 돕니다. |
| 오늘 밤 | 별이 보이는 시각, 달, 시간별 구름, 보이는 행성과 별자리, 유성우, 알림과 화면 설정 |
| 도감 | 여든여덟 별자리를 실제 별 배치로. 기록한 별자리는 금빛 |
| 일기 | 사진과 메모. 기록에서 그날 그 시각의 하늘을 다시 엽니다. |
| 명소 | 국내 여덟 곳을 오늘 밤 구름이 적은 순서로 |

### 하지 않는 것

- 카메라 화면 위에 겹쳐 그리지 않습니다. 밤하늘은 카메라에 거의 잡히지 않아 하늘을 직접 그립니다.
- 인공위성, 혜성, 소행성, 일식·월식은 보여 주지 않습니다.
- 계정, 동기화, 커뮤니티, AI 모델이 없습니다.

## 구조

MVVM입니다. 계산(`astro`, `sky`)은 Android 화면과 떼어 놓아 단위 시험으로 알려진 값과 대조합니다.

| 패키지 | 책임 |
| --- | --- |
| `astro` | 시각·좌표 변환, 해·달·행성의 자리, 하룻밤의 경계. Android에 기대지 않습니다. |
| `sky` | 별 목록(`SkyCatalog`), 카메라와 투영(`SkyCamera`), 방향 센서(`SkyPose`), 시계와 시선(`SkyController`), OpenGL 그리기(`SkyRenderer`) |
| `ui` | 화면(`App`, `ui/sky`, `ui/pages`)과 상태(`SkyModel`), 오늘 밤 계획(`Tonight`) |
| `data` | Room 일기·명소·후기, 설정(DataStore), 사진 파일, 구름 예보(Open-Meteo), 위치, 유성우 달력 |
| `notify` | 알림과 WorkManager 예약 |

하늘은 `app/src/main/assets/sky`의 GLSL ES 3.00 셰이더로 그립니다. 같은 셰이더를 PC에서도 그려 볼 수 있습니다.

```powershell
python tools/sky/preview.py sky.png 560x1000 t:2027-08-06T22:30,az:190,alt:24,fov:75
```

### 지킬 것

- Room 이름 `star_guide_database`, DataStore `user_prefs`, SharedPreferences `stargaze_prefs`, 알림 채널과 WorkManager 작업 이름은 이미 설치한 사람들의 기록과 설정이 걸려 있으므로 바꾸지 않습니다.
- 스키마를 바꿀 때는 마이그레이션을 쓰고 `CarryOverTest`에 더합니다. 기록을 지우는 대비책(`fallbackToDestructiveMigration`)은 넣지 않습니다.
- 위치는 대략적인 위치(`ACCESS_COARSE_LOCATION`)만 씁니다.

## 별 자료

`tools/sky`가 앱이 읽는 `stars.bin`과 `figures.txt`를 만듭니다. 출처와 라이선스는 [NOTICE.md](NOTICE.md)에 있습니다.

| 파일 | 내용 |
| --- | --- |
| `fetch.py` | 위키데이터에서 6.5등급까지의 별을 받음 |
| `extra.txt` | 위키데이터에 V등급이 없어 빠진 밝은 별 |
| `constellations.txt`, `names.txt`, `deepsky.txt` | 직접 쓴 별자리 선과 설명, 우리말 별 이름, 성운·성단 |
| `build.py` | 위를 이어 앱 자료를 만듦 |
| `milkyway.py`, `moon.py` | 은하수와 달 그림을 그림 |

## 빌드와 시험

JDK 21과 Android SDK 36이 필요합니다. API 키는 없습니다.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

시험판은 패키지 이름에 `.debug`가 붙어 배포판과 나란히 깔립니다.

Play Console용 AAB와 릴리스 노트는 다음으로 만들어 바탕화면에 복사합니다.

```powershell
.\gradlew.bat bundleRelease
powershell -ExecutionPolicy Bypass -File scripts\export-play-store-release.ps1
```
