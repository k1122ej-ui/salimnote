# 살림노트 안드로이드 앱 (APK)

`index.html` 웹 앱(살림노트 가계부)을 그대로 담은 안드로이드 앱입니다.
카드·은행 앱의 **결제/입금 알림을 자동으로 읽어 가계부에 기록**하는 기능이 들어 있습니다.

- 앱 이름: 살림노트 / 패키지: `com.salimnote.app`
- minSdk 26 (Android 8.0) / targetSdk 34
- 인터넷 권한 없음. 기록은 폰 안(WebView localStorage)에만 저장됩니다.

## 폰에 설치하기

1. 폰 브라우저에서 아래 주소를 엽니다.
   https://github.com/k1122ej-ui/salimnote/releases/latest/download/salimnote.apk
2. 내려받은 파일을 눌러 설치합니다. (처음 한 번 "출처를 알 수 없는 앱 설치 허용"을 물을 수 있어요)
3. 앱 → 더보기 → **카드·은행 알림 자동 수집** → 스위치를 눌러 알림 접근을 허용합니다.

## 알림 자동 수집 동작 방식

1. `NotificationCaptureService` (NotificationListenerService) 가 알림을 받습니다.
2. 카드사·은행·페이 앱 패키지이거나, 본문에 `원` + `승인·결제·출금·입금·취소·이체` 가 있으면 후보로 봅니다.
3. 금액 / 가맹점 / 승인·취소·입금 여부 / 보낸 앱 이름을 뽑아 큐(`SharedPreferences`)에 쌓습니다.
   같은 알림이 10분 안에 다시 오면 버립니다.
4. 앱이 화면에 떠 있으면 바로, 아니면 앱을 다시 열 때 `window.SalimNative.takePending()` 으로 받아
   기존 분류·결제수단 추정 로직(`detectCategory`, `detectAccount`)으로 가계부에 등록합니다.
   중복은 알림 키(`key`)로 한 번 더 막습니다.
5. 등록되면 "알림에서 ○○ 자동 기록했어요" 토스트가 뜨고, **실행취소**로 되돌릴 수 있습니다.

알림 원문은 기기 밖으로 나가지 않습니다(앱에 인터넷 권한 자체가 없음).

### 지원 앱(패키지) 예시

신한카드/SOL, 삼성카드·삼성월렛, 현대카드, KB국민카드·KB국민은행, 롯데카드, 하나카드·하나은행,
우리카드·우리은행, NH카드·NH농협, BC카드·페이북, 카카오뱅크, 카카오페이, 토스, 네이버페이,
케이뱅크, IBK기업은행, 우체국, SC제일은행, 페이코 등.
목록에 없어도 `원` + 결제 키워드가 있으면 잡습니다. 목록은 `NotifParser.kt` 의 `PACKAGES` 에서 늘릴 수 있습니다.

## 빌드

웹 앱(`index.html`)이 바뀌면 앱 assets 를 다시 만들어야 합니다.

```bash
python3 android-app/tools/build-assets.py      # index.html → app/src/main/assets/index.html
cd android-app && ./gradlew assembleRelease    # 또는 gradle assembleRelease
```

결과물: `android-app/app/build/outputs/apk/release/app-release.apk`

`tools/build-assets.py` 는 웹 앱 원본을 건드리지 않고, 알림 카드·브리지·파일 저장 훅만 덧붙입니다.
치환 지점을 찾지 못하면 바로 실패하므로, 웹 앱 구조가 크게 바뀌면 이 스크립트도 함께 손봐 주세요.

### GitHub Actions 로 자동 빌드

`.github/workflows/build-apk.yml` 이 있으면 `main` 에 푸시할 때마다 APK 를 빌드해
Release `apk-latest` 에 `salimnote.apk` 로 올립니다(폰에서 바로 받는 주소가 늘 최신).
이 파일은 저장소에 아직 올리지 못했습니다 — Pickle 의 GitHub 토큰에 `workflows` 권한이 없어
`.github/workflows/` 쓰기가 403 으로 거절되기 때문입니다. 준비된 파일은 `android-app/ci/build-apk.yml`
에 있으니, GitHub 웹 화면에서 `.github/workflows/build-apk.yml` 로 복사해 넣으면 그때부터 자동 빌드됩니다.

### 서명 키

`android-app/keystore/salimnote.jks` (별칭 `salimnote`) 로 서명합니다. 앱을 업데이트 설치하려면
같은 키가 필요해서 저장소에 함께 두었습니다. (저장소가 공개이므로 이 키는 공개된 키입니다.
나중에 키를 비공개로 옮기려면 keystore 를 저장소에서 빼고 Actions 시크릿/로컬 빌드로 서명하세요.
그때는 기존 앱을 지우고 다시 설치해야 합니다.)
