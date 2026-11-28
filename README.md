# 살림노트 가계부 — 웹(PWA) 배포본

`index.html` 은 `../gagebu.html` 을 복사해 만든 파일입니다. **여기서 직접 고치지 말고** `gagebu.html` 을 고친 뒤 다시 빌드하세요.

```sh
sh tools/build-pwa.sh        # gagebu.html → salimnote/index.html (아이콘 포함)
python3 tools/validate_pwa.py salimnote   # 설치 조건 점검
```

## 들어 있는 파일

| 파일 | 역할 |
| --- | --- |
| `index.html` | 앱 본체 (단일 파일, 외부 의존 없음) |
| `manifest.json` | 앱 이름·아이콘·`display: standalone` 등 홈 화면 설치 정보 |
| `sw.js` | 서비스 워커 — 설치 조건 충족 + 오프라인에서도 화면이 열리도록 앱 셸 캐시 |
| `icon-192.png`, `icon-512.png` | 안드로이드 홈 화면 아이콘 (`purpose: any`) |
| `icon-maskable-192.png`, `icon-maskable-512.png` | 안드로이드 적응형 아이콘 (`purpose: maskable`) |
| `apple-touch-icon.png` | iOS 홈 화면 아이콘 |
| `favicon-32.png`, `icon.svg` | 브라우저 탭 아이콘 |

이 폴더 **전체**를 웹 서버 루트(또는 하위 폴더)에 올리면 됩니다. 폴더 이름·경로가 달라도 되도록
manifest 의 `start_url`/`scope` 와 모든 링크를 상대 경로(`./`)로 두었습니다.

## 주소를 정할 때 꼭 알아둘 것

- **기록은 주소(origin)에 묶입니다.** localStorage 라서 주소가 바뀌면 이전 주소의 기록은 따라오지 않습니다.
  옮길 때는 앱의 `더보기 → JSON 백업 파일 만들기` / `JSON 백업 복원` 을 씁니다.
- 그래서 **며칠 뒤 만료되는 임시 주소에 올리면 안 됩니다.** (익명 드래그앤드롭 호스팅은 대부분 1시간~7일 만료,
  배지·광고가 붙고, 같은 주소로 수정이 안 됩니다.)
- 설치 확인: Chrome 안드로이드에서 주소를 연 뒤 `⋮ → 앱 설치`(또는 홈 화면에 추가).
  https + manifest + `display: standalone` + 아이콘 192/512 이 모두 갖춰져 있어 설치할 수 있습니다.

## 게시 방법

1) **GitHub Pages (권장)** — 무료, 만료 없음, 광고·배지 없음, 같은 주소로 계속 수정 가능.
   은지 님 GitHub 연결 후 한 번에:

   ```sh
   sh tools/publish_github_pages.sh          # 저장소 salimnote 생성·푸시·Pages 켜기·주소 확인
   ```

2) **Netlify / Vercel 무료 계정** — 저장소 공개 없이 폴더만 올리는 방식.
   로그인 후 Drop 화면에 이 폴더를 끌어다 놓으면 `https://<이름>.netlify.app` 주소가 생깁니다.
   (계정 로그인만 하면 같은 주소로 다시 올려 수정할 수 있고 배지도 없습니다.)
