# DocuView (문서뷰어)

Android용 PDF / HWP / HWPX 통합 문서 뷰어입니다. 특히 스마트폰 폴더 구조나 파일명을 익히지 못한 60대 이상 사용자도 문서가 어디에 있는지 몰라도 자동으로 찾아 목록으로 보여 주는 것을 핵심 가치로 합니다. 최근 문서 목록, 파일 탐색, 외부 파일 열기, 독자 모드, 북마크, 주석(자유 그리기·형광펜), 페이지 공유, 전체화면 보기 기능을 제공합니다.

## 최신 버전

**1.7.0** (`versionCode = 9`)

---

## 주요 기능

### 문서 열람
- **PDF**: Android `PdfRenderer` 기반 페이지 렌더링, 세로 스크롤, 핀치 줌, 더블탭 확대
- **HWP/HWPX**: `@rhwp/core` WebAssembly 렌더러를 Android WebView에 내장
- 페이지 동기화: 스크롤 시 현재 페이지 자동 추적 및 표시
- 마지막 읽은 페이지 자동 복원

### 화면 모드
- **전체화면 보기** 설정(ON): 상단 제목 헤더, 페이지 표시 줄, 앱 내비게이션 바, 시스템 상태/내비게이션 바를 모두 숨기고 문서만 화면 전체에 표시
- 전체 화면에서는 **화면을 터치해도 UI가 나타나지 않습니다**. 좌측 중앙의 전용 버튼(눈 아이콘)으로만 UI 보기/숨기기를 전환
- 주석 편집 후 UI 숨기기 버튼을 누르면 주석 모드가 자동 종료되어 확대·이동이 자유롭게 가능
- 가로모드/세로모드와 스마트폰·폴더블·태블릿에 관계없이 동일하게 동작

### 주석 (Annotation)
- **도구**: 자유 그리기(PEN), 형광펜(HIGHLIGHT)
- **5가지 색상**: 빨강, 주황, 노랑, 초록, 파랑
- **저장**: Room DB에 자동 저장되어 앱 재실행 후에도 유지
- **되돌리기**: 현재 페이지의 마지막 주석을 삭제
- **초기화**: 문서 전체의 모든 주석을 한 번에 삭제
- **공유**: 주석이 포함된 페이지를 PNG 이미지로 생성하여 Android 공유 시트(카카오톡, 메일, 메시지 등)로 전송
  - 주석이 있는 **모든 페이지**를 각각 PNG로 만들어 한 번에 공유 (`ACTION_SEND_MULTIPLE`)

### 문서 관리
- Android 시스템 파일 선택기(`ACTION_OPEN_DOCUMENT`)로 가져오기
- 원본 파일 사본을 앱 내부 저장소(`filesDir/documents/`)에 보관
- SHA-256 해시 기반 중복 제거
- 파일 크기 제한:
  - PDF: 최대 256 MiB
  - HWP/HWPX: 최대 64 MiB
- 최근 문서 목록 및 자동 문서 찾기 (폴더·파일명을 몰라도 전체 스캔 목록 표시, 캐싱)
- 문서별 북마크 (페이지 추가/삭제/이동)
- 외부 앱에서 PDF/HWP/HWPX 파일을 열 때 DocuView로 연결

### 보안 및 프라이버시
- **인터넷 권한 없음**: 외부 서버와 통신하지 않으며, 문서는 기기 안에서만 처리됩니다
- **전체 파일 접근 권한은 문서 자동 찾기용**: 폴더·파일명을 모르는 사용자를 위해 PDF/HWP/HWPX 이름과 위치만 확인하며, 문서 내용을 외부로 전송하지 않습니다. 권한 거부 시에도 시스템 파일 선택기로 문서를 열 수 있습니다
- WebView는 로컬 문서와 앱 내부 리소스만 로드
- WebView 새로고침·외부 링크 차단으로 보안 강화
- 앱 내부 개인정보처리방침 화면 제공

### UI/UX
- Jetpack Compose 기반 Material 3 디자인
- 라이트/다크 테마 지원
- 반응형 내비게이션: 화면 폭 600dp 이상에서는 좌측 Navigation Rail, 미만에서는 하단 NavigationBar 사용
- 회전·폴드 전환 시 액티비티를 재생성하지 않고 배치와 화면 모드를 유지
- 가로모드 주석 툴바: 기능 버튼 4개(그리기·형광펜·되돌리기·초기화)와 색상 5개를 각각 세로 1열로 우측에 배치하고, 터치 영역 확대
- 좁은 화면에서 주석 툴바가 아이콘 모드로 전환
- 삭제 확인 다이얼로그에 경고 색상 및 명확한 안내
- 시스템 하단 네비게이션바는 전체화면 보기 상태에서만 숨겨지고, UI를 다시 표시하면 복원

---

## 기술 스택

| 구분 | 기술 |
|------|------|
| **언어** | Kotlin |
| **UI** | Jetpack Compose, Material 3 |
| **최소 SDK** | 28 (Android 9) |
| **타겟 SDK** | 36 |
| **컴파일 SDK** | 37.1 (minor API level 1) |
| **DB** | Room 2.8.5 |
| **PDF** | Android `PdfRenderer` |
| **HWP/HWPX** | `@rhwp/core` 0.8.7 (MIT) + WebAssembly + WebView |
| **빌드 도구** | JDK 17, Android Gradle Plugin 9.5.3, Gradle 9.6.0 |
| **웹 빌드** | Node.js 20.19+ 또는 22.12+, npm, Vite 7 |
| **Compose BOM** | 2026.12.00 |
| **릴리즈 빌드** | R8 난독화(minify) 및 리소스 축소(shrinkResources) 활성화 |

---

## 시작하기

### 1. HWP/HWPX 웹 리소스 빌드 (필수)

HWP 뷰어를 사용하려면 먼저 WebView용 JavaScript/WASM 번들을 빌드해야 합니다.

```bash
cd web
npm install
npm run build
```

빌드 결과가 자동으로 `app/src/main/assets/hwpviewer/`에 생성됩니다.

> **주의**: 이 단계를 건너뛰면 HWP/HWPX 뷰어가 동작하지 않습니다. PDF 뷰어와 문서 관리 기능은 별도로 사용 가능합니다.

### 2. Android 앱 빌드

#### Android Studio 사용
1. Android Studio 최신 버전 설치 (JDK 17, Android SDK 37 포함)
2. 프로젝트 루트 폴더를 엽니다
3. Gradle 동기화 완료 후 `app` 모듈 선택
4. Android 9(API 28) 이상 기기 또는 에뮬레이터에서 실행

#### 커맨드라인 사용
```bash
./gradlew.bat assembleDebug
```

APK 생성 위치: `app/build/outputs/apk/debug/app-debug.apk`

---

## 프로젝트 구조

```
pdf_hwp_viewer/
├── app/                          # Android 앱 모듈
│   ├── src/main/java/kr/docuview/app/
│   │   ├── MainActivity.kt       # 앱 진입점, 탐색
│   │   ├── data/                 # Room DB, 설정, 데이터 모델
│   │   ├── importer/             # 파일 가져오기, 스캔, 캐싱
│   │   ├── reader/               # PDF/HWP 뷰어, 주석 렌더링
│   │   └── ui/                   # Compose 화면, 테마, 툴바
│   ├── src/main/assets/
│   │   └── hwpviewer/            # WebView용 HWP 렌더러 (빌드 생성물)
│   └── build.gradle.kts          # Android 모듈 설정
├── web/                          # HWP WebView 렌더러 소스
│   ├── src/main.js               # HWP 뷰어 JavaScript
│   ├── package.json              # @rhwp/core, Vite 의존성
│   └── vite.config.js
├── build.gradle.kts              # 루트 Gradle 설정
├── settings.gradle.kts
├── AGENTS.md                     # AI 에이전트용 프로젝트 가이드
└── README.md

```

---

## 데이터 저장

| 데이터 | 위치 | 비고 |
|--------|------|------|
| 문서 사본 | `filesDir/documents/` | 원본 파일의 SHA-256 해시 기반 중복 제거 |
| Room DB | `filesDir/docuview.db` | 문서 메타데이터, 북마크, 주석 |
| 설정 | `SharedPreferences` | 테마, 뷰어 설정 |

앱 삭제 시 내부 문서 사본과 DB가 함께 삭제됩니다. 원본 파일은 변경되지 않습니다.

---

## 파일 형식 제한 및 지원 범위

### PDF
- Android `PdfRenderer`로 렌더링
- 암호 입력 UI는 현재 미구현

### HWP/HWPX
- **지원**: HWP 5.0 바이너리, HWPX (rhwp가 처리 가능한 범위)
- **제한**: 64 MiB (WASM 메모리 보호)
- **참고**: 구형 HWP 3.x, 암호화된 문서, 복잡한 개체/글꼴은 별도 호환성 검증 필요
- **출력 차이**: 한컴오피스와 픽셀 단위로 동일한 출력을 보장하지 않습니다

---

## 테스트

### 단위 테스트 (JVM, 기기 불필요)

```bash
./gradlew.bat app:testDebugUnitTest
```

순수 로직을 검증합니다: 주석 좌표 파싱, 주석 직렬화/역직렬화, 문서 타입 감지(SHA-256 헥스 인코딩 포함), 임포터 파일 한도·헤더 읽기, 페이지 클램프, 외부 URI 요청 트래커. 현재 **40개**.

### instrumented 테스트 (기기/에뮬레이터 필요)

```bash
./gradlew.bat app:connectedDebugAndroidTest
```

순수 JVM 테스트로 커버할 수 없는 영역을 검증합니다. 현재 **11개**:

| 대상 | 검증 내용 |
|---|---|
| `MigrationTest` | Room v1 → v2 마이그레이션. `page_annotations` 테이블·인덱스·기존 데이터 보존 |
| `HwpJavascriptBridgeTest` | 콜백이 메인 스레드로 마샬링되는지, 음수 인자 보정, 에러 500자 잘림 |
| `LauncherIconRegressionTest` | 화면용 로고가 래스터 PNG인지, 런처 아이콘이 적응형/비트맵인지, 두 리소스가 분리돼 있는지 |

> 특정 기기만 지정하려면 `ANDROID_SERIAL=<serial> gradlew.bat app:connectedDebugAndroidTest`를 사용하세요.

### 빌드 검증

```bash
./gradlew.bat assembleDebug
./gradlew.bat assembleRelease
```

### 검증 이력

- `cd web && npm install && npm run build`
- `./gradlew.bat test assembleDebug`
- `./gradlew.bat app:connectedDebugAndroidTest` — Galaxy S24+, Galaxy Z 폴드3 실기기 통과
- `./gradlew.bat assembleDebug assembleRelease`
- **릴리스 빌드 실기기 검증 (Galaxy S24+)**: R8 난독화 + 리소스 축소가 적용된
  `app-release.apk`(11.11 MB) 설치 후 직접 사용 확인 — HWP/HWPX 렌더링·페이지 동기화·
  주석·공유, PDF 열람·줌·주석·마지막 페이지 복원, 전체화면·가로모드 툴바·북마크·
  다크모드 모두 정상. `HwpJavascriptBridge`의 ProGuard keep 규칙이 실제로 유효함을 확인.

---

## 라이선스

앱 소스 코드 및 제3자 구성요소 라이선스는 [LICENSES.md](LICENSES.md)를 참고하세요.

주요 오픈소스:
- `@rhwp/core` (MIT) - HWP/HWPX 파싱 및 렌더링
- AndroidX, Jetpack Compose (Apache 2.0)

---

## 변경 이력

### v1.7.0 (versionCode 9)
- **런처 아이콘 전면 교체 및 적응형 아이콘(Adaptive Icon) 적용** — 시스템 마스크(원/둥근사각형/티클)에 대응하며, 접힘·일반·태블릿 어떤 기기에서도 아이콘이 잘리지 않음
- mipmap 5개 밀도를 개별 리사이즈(기존에는 전 밀도에 동일 파일이 복사돼 있었음). 아이콘 리소스 총용량 **7.5MB → 0.13MB**
- 화면용 로고를 `drawable/ic_app_logo`로 분리해 시작 크래시 수정(적응형 아이콘 XML을 Compose `painterResource`가 거부하던 문제)
- Room 스키마 JSON 내보내기 설정 추가 및 v1/v2 스키마 커밋 — 이후 DB 버전 상승 시 마이그레이션 자동 검증 가능
- 테스트 보강: 단위 테스트 40개, instrumented 테스트 11개(마이그레이션, JS 브리지, 아이콘 회귀) — S24+·폴드3 실기기 검증

### v1.6.1 (versionCode 8)
- 내부 패치: 아이콘 관련 수정(1.7.0에 통합되어 릴리즈되지 않음)

### v1.6.0 (versionCode 7)
- 북마크 추가/목록/이동/삭제 UI 연결
- 주석 되돌리기, HWP 공유 페이지 전달, 같은 URI 재열기 등 버그 수정
- HWP 스크롤 페이지 고정 현상 수정 및 렌더링 안정화
- 단위 테스트 15개 추가
- 릴리즈 R8 난독화 및 리소스 축소 활성화
- Compose BOM 2026.12.00 및 compileSdk 37.1 업데이트
- 화면 상태 보존(rememberSaveable), 버튼 터치 영역 48dp 확대
- 폴더·파일명을 몰라도 문서를 자동 검색하는 핵심 가치를 README와 개인정보처리방침에 명시

### v1.5.0 (versionCode 6)
- "전체화면 보기" 설정 추가: 켜면 문서만 화면 전체에 표시
- 화면 터치 대신 좌측 중앙 전용 버튼으로 UI 보기/숨기기 전환
- 주석 편집 후 UI 숨기기 시 주석 모드 자동 종료
- 가로/세로 및 폴더블·태블릿 대응 반응형 내비게이션(Navigation Rail) 적용
- 가로모드 주석 툴바를 우측 2열(기능 버튼 / 색상) 세로 배치로 개선하고 터치 영역 확대
- 회전·폴드 전환 시 화면 모드 유지

### v1.4.0 (versionCode 5)
- README 전면 재작성 및 HWP 웹 렌더러 빌드 생성물 갱신

---

## 개발 참고사항

### AI 에이전트 협업
이 프로젝트는 AI 에이전트와의 협업을 고려한 구조를 가지고 있습니다:
- [AGENTS.md](AGENTS.md)에 프로젝트 아키텍처, 규칙, 금지 사항 상세 기술
- 변경 사항이 HWP 렌더링에 영향을 주면 `HwpReaderView.kt`와 `web/src/main.js`를 함께 확인
- `DocumentImporter.kt`를 우회하지 않고 모든 파일 가져오기 처리

### 빌드 검증 이력
- `cd web && npm install && npm run build` ✅
- `./gradlew.bat assembleDebug` ✅ (`BUILD SUCCESSFUL`)
- `./gradlew.bat test assembleDebug` ✅ (v1.5.0, 실제 기기 가로/세로 화면 확인 포함)

---

## 문의 및 피드백

프로젝트 이슈는 GitHub Issues에 등록해 주세요.

---

**마지막 업데이트**: 2026년 12월