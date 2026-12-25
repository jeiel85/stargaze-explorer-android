# 별자리 탐험

별자리 그림 지도, 구름량 기반 관측 안내, 별자리 도감, 사진 관측 일기를 묶은 Android 별자리 앱입니다. 계정이나 서버 없이 기록을 기기에만 저장하고, 날씨는 Open-Meteo에서 받아 옵니다. 화면 문구는 한국어만 제공합니다.

[공개 페이지](https://jeiel85.github.io/stargaze-explorer-android/) · [개인정보 처리방침](https://jeiel85.github.io/stargaze-explorer-android/privacy.html)

## 무엇을 하는 앱인가요?

별 보기를 막 시작한 사용자가 "오늘 밤 볼 만한지, 무엇을 볼지"를 빠르게 정하고 본 것을 기록하도록 돕습니다. 현재 위치나 앱에 담긴 관측 명소의 구름량·기온을 받아 정해진 규칙으로 관측 등급과 옷차림을 안내하고, 관측 기록과 사진은 Room DB와 앱 저장 공간에 보관합니다.

## 주요 기능

- 별자리 그림 지도: 대표 별자리 9개의 약식 그림을 손으로 끌어 살펴보고, 누르면 계절·밝은 별·신화를 봅니다. 카메라 화면(CameraX)을 배경으로 깔 수 있습니다.
- 별자리 도감: 별자리 카드를 누르면 계절, 가장 밝은 별, 설명, 신화를 보여 주고, 기록을 남긴 별자리는 표시됩니다.
- 관측 일기장: 별자리, 장소, 하늘 상태, 별점, 메모, 사진을 기록하고 고치거나 지울 수 있습니다. 사진은 시스템 사진 선택 도구로 고르거나 카메라로 찍어 앱 저장 공간(`files/journal_photos`)에 복사해 둡니다.
- 관측 명소: 강릉 안반데기, 화악산 쌈지공원, 양평 벗고개 터널, 태백 함백산 만항재의 정보와 내 별점·후기(기기에만 저장).
- 구름량 기반 관측 안내: Open-Meteo의 현재 구름량·기온으로 만든 규칙 기반 문구입니다. 날씨를 받지 못하면 실패 상태와 '다시 시도'를 보여 줍니다.
- 맑은 밤 알림: 켜 두면 WorkManager가 매일 정한 시각 무렵 마지막으로 본 위치의 구름량을 확인하고, 30% 이하일 때만 알림을 보냅니다.
- 유성우 알림: 주요 유성우 7개의 다음 극대 시각을 기기에서 계산해 보여 주고, 전날 저녁 19시 알림을 예약할 수 있습니다.

### 하지 않는 것

- AR이 아닙니다. 별자리 그림은 기기 방향 센서(자이로·나침반)를 쓰지 않으며 실제 하늘 위치와 맞춰지지 않습니다. 카메라 화면은 배경일 뿐입니다.
- AI 모델을 쓰지 않습니다. 관측 안내는 `StargazingAdvisor`의 고정 규칙으로 만듭니다.
- 커뮤니티·동기화·로그인이 없습니다. 예전 버전의 커뮤니티 탭과 '동기화' 버튼은 실제로는 기기 밖으로 아무것도 보내지 않는 흉내였기 때문에 1.3에서 없앴습니다.
- 일식·월식·행성 현상 일정은 제공하지 않습니다.

## 앱 화면 구성

| 탭 | 역할 |
| --- | --- |
| 별자리 지도 | 별자리 그림, 현재 날씨, 오늘 밤 관측 안내 |
| 나의 도감 | 별자리 도감, 관측 일기 작성·수정·삭제 |
| 관측 명소 | 국내 관측 명소 정보와 내 후기 |
| 프로필·알림 | 닉네임·아이콘, 맑은 밤 알림, 유성우 알림 |

## 구조

| 패키지 | 책임 |
| --- | --- |
| `ui/screens`, `ui/viewmodel` | Compose 화면과 화면 상태(`MainViewModel`) |
| `data/local`, `data/model`, `data/repository` | Room DB(일기·명소·후기)와 저장소 |
| `data/remote` | Open-Meteo 호출(`WeatherApiClient`), 규칙 기반 안내(`StargazingAdvisor`) |
| `data/astro` | 유성우 극대 시각 계산(`MeteorShowerCalendar`) |
| `data/photo` | 일기 사진 파일 보관(`JournalPhotoStore`) |
| `data/prefs` | 프로필·알림 설정(DataStore, `UserPrefs`) |
| `data/location` | 현재 위치와 지명(`LocationProvider`) |
| `notify` | 알림 표시와 WorkManager 예약(`StargazeNotifier`, `AlertScheduler`, `AlertWorkers`) |

유성우 극대 시각은 국제유성기구(IMO) 유성우 달력(2026·2027년판) 표 5의 태양황경 값과 Meeus의 저정밀 태양 위치식으로 계산합니다. 단위 테스트가 두 해의 IMO 발표 시각과 대조합니다.

Room DB는 스키마 버전 1에 `fallbackToDestructiveMigration()`을 쓰고 있어, 스키마를 바꾸면 사용자 기록이 지워집니다. 그래서 쓰지 않는 `isSynced` 열과 `community_posts` 테이블을 그대로 두었습니다. 스키마를 바꿀 때는 먼저 마이그레이션을 추가해야 합니다.

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| 언어/UI | Kotlin, Jetpack Compose, Material 3 |
| 아키텍처 | ViewModel, StateFlow, Coroutines |
| 로컬 저장소 | Room, KSP, DataStore Preferences |
| 백그라운드 | WorkManager |
| 카메라 | CameraX(배경 화면), 시스템 카메라 앱(일기 사진) |
| 네트워크 | Retrofit, OkHttp, Moshi |
| 이미지 | Coil |
| 날씨·위치 | Open-Meteo API, Google Play services Location |
| 테스트 | JUnit, Robolectric, Roborazzi, Compose UI Test |

## 로컬 실행

### 요구 사항

- Android Studio Ladybug 이상 권장
- JDK 21
- Android SDK 36

### 실행 절차

```powershell
git clone https://github.com/jeiel85/stargaze-explorer-android.git
cd stargaze-explorer-android
.\gradlew.bat assembleDebug
```

Android Studio에서 열어 Gradle Sync를 마친 뒤 `app` 구성을 실행하면 됩니다.

API 키나 `.env` 파일은 필요 없습니다.

### 테스트

```powershell
.\gradlew.bat testDebugUnitTest
```

## 릴리즈 산출물 만들기

Play Console 업로드용 AAB와 릴리즈 노트는 다음 명령으로 만들고 바탕화면에 복사할 수 있습니다.

```powershell
.\gradlew.bat bundleRelease
powershell -ExecutionPolicy Bypass -File scripts\export-play-store-release.ps1
```

스크립트는 `app/build.gradle.kts`의 `versionName`과 `versionCode`를 읽어 다음 형식으로 내보냅니다.

- `StargazeExplorer-v<version>-vc<code>.aab`
- `StargazeExplorer-v<version>-vc<code>-release-notes.txt`

## 개인정보

관측 일기, 사진, 후기, 설정은 기기의 앱 저장 공간에만 있으며(별도 암호화 없음, 클라우드 백업 제외), 외부로 나가는 것은 날씨 조회를 위해 Open-Meteo로 보내는 반올림한 좌표뿐입니다. 자세한 내용은 [개인정보 처리방침](https://jeiel85.github.io/stargaze-explorer-android/privacy.html)을 따릅니다.

## 남은 제품 결정

- 실제 AR(방향 센서로 하늘과 맞추기)을 만들지, 지금처럼 그림 지도로 둘지
- 서버가 있는 커뮤니티를 만들지
- 생성형 AI 안내를 넣는다면 키를 앱에 넣지 않도록 서버를 거치는 방식
- 영어 화면 제공 여부(지금은 한국어만 있음)
- 일식·월식 등 다른 천문 현상 일정
