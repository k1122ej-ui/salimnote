#!/usr/bin/env python3
"""저장소 루트의 index.html(PWA)을 안드로이드 앱 assets/index.html 로 만든다.

웹 앱은 그대로 두고, 안드로이드 앱에만 필요한 부분(알림 자동 수집 카드, 알림 큐 가져오기,
파일 저장 브리지)을 덧붙인다. index.html 이 바뀌면 이 스크립트를 다시 실행해서
assets/index.html 을 새로 만든다. (GitHub Actions 빌드에서도 자동 실행)

사용법:  python3 android-app/tools/build-assets.py
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
APP_ROOT = os.path.dirname(HERE)                 # android-app
REPO_ROOT = os.path.dirname(APP_ROOT)            # 저장소 루트
SRC = os.path.join(REPO_ROOT, "index.html")
BRIDGE = os.path.join(HERE, "android-bridge.js")
OUT = os.path.join(APP_ROOT, "app", "src", "main", "assets", "index.html")


def fail(msg):
    sys.stderr.write("build-assets: " + msg + "\n")
    sys.exit(1)


def main():
    if not os.path.exists(SRC):
        fail("index.html 을 찾지 못했습니다: " + SRC)
    with open(SRC, encoding="utf-8") as f:
        html = f.read()
    with open(BRIDGE, encoding="utf-8") as f:
        bridge = f.read().strip("\n")

    patches = []

    # 1) 더보기 화면에 '카드·은행 알림 자동 수집' 카드 추가
    patches.append((
        '    <div class="card">\n'
        '      <div class="card-head"><h3>백업 · 내려받기</h3></div>',
        '    ${androidNotifCardHTML()}\n\n'
        '    <div class="card">\n'
        '      <div class="card-head"><h3>백업 · 내려받기</h3></div>',
    ))

    # 2) 홈 화면 빠른 버튼에 '알림 수집' 칩 추가
    patches.append((
        '<button class="chip" data-act="openSms">${icon(\'clipboard\')} 문자 붙여넣기</button>',
        '<button class="chip" data-act="openSms">${icon(\'clipboard\')} 문자 붙여넣기</button>\n'
        '      ${androidNotifChipHTML()}',
    ))

    # 3) 클릭 처리기에 알림 관련 동작 추가
    patches.append((
        "    case 'openSms': openSms(); break;",
        "    case 'openSms': openSms(); break;\n"
        "    case 'notifToggle': nativeCall('openSettings', null); break;\n"
        "    case 'notifNow': notifPull(); break;\n"
        "    case 'notifTest': nativeCall('simulate', null); setTimeout(notifPull, 120); break;",
    ))

    # 4) 내보내기는 안드로이드 '다운로드' 폴더에 저장 (blob 다운로드는 WebView 에서 안 됨)
    patches.append((
        "function download(filename, content, mime) {\n"
        "  const blob = new Blob([content], { type: mime || 'text/plain;charset=utf-8' });",
        "function download(filename, content, mime) {\n"
        "  if (NATIVE && typeof NATIVE.saveFile === 'function') {\n"
        "    try {\n"
        "      if (NATIVE.saveFile(filename, String(content), mime || 'text/plain;charset=utf-8')) {\n"
        "        toast(`${filename} 파일을 폰의 다운로드 폴더에 저장했어요`);\n"
        "        return;\n"
        "      }\n"
        "    } catch (e) { console.warn('파일 저장 실패', e); }\n"
        "  }\n"
        "  const blob = new Blob([content], { type: mime || 'text/plain;charset=utf-8' });",
    ))

    # 5) '이 앱에 대해' 안내 문구를 앱에 맞게
    patches.append((
        "• 주소를 연 뒤 Chrome 오른쪽 위 ⋮ → <b>앱 설치</b>(또는 홈 화면에 추가)를 누르면 앱처럼 전체 화면으로 열려요.<br>",
        "${NATIVE ? '• 카드·은행 앱 알림을 읽어 결제 내역을 자동으로 채워 넣어요. 알림 내용은 기기 밖으로 나가지 않아요.' : "
        "'• 주소를 연 뒤 Chrome 오른쪽 위 ⋮ → <b>앱 설치</b>(또는 홈 화면에 추가)를 누르면 앱처럼 전체 화면으로 열려요.'}<br>",
    ))

    # 6) 버전 표기
    patches.append((
        "살림노트 가계부 v1.2 · 단일 파일 오프라인 웹앱",
        "${NATIVE ? '살림노트 가계부 v1.2 · 안드로이드 앱' : '살림노트 가계부 v1.2 · 단일 파일 오프라인 웹앱'}",
    ))

    # 7) 알림 브리지 코드 삽입 (init() 이전, 같은 IIFE 안)
    patches.append((
        "/* ---------------- 13. 시작 ---------------- */",
        bridge + "\n\n/* ---------------- 13. 시작 ---------------- */",
    ))

    # 8) 앱을 열 때 밀린 알림을 한 번 가져온다
    patches.append((
        "function init() {\n"
        "  const loaded = loadState();\n"
        "  if (loaded) { S = loaded; }\n"
        "  else { S = seedSample(); save(); }\n"
        "  applyTheme();\n"
        "  render();\n"
        "}\n"
        "init();",
        "function init() {\n"
        "  const loaded = loadState();\n"
        "  if (loaded) { S = loaded; }\n"
        "  else { S = seedSample(); save(); }\n"
        "  applyTheme();\n"
        "  render();\n"
        "}\n"
        "init();\n"
        "if (NATIVE) setTimeout(notifPull, 350);",
    ))

    for old, new in patches:
        n = html.count(old)
        if n != 1:
            fail("치환 지점을 찾지 못했습니다(발견 %d회): %r" % (n, old[:60]))
        html = html.replace(old, new)

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        f.write(html)
    print("assets/index.html 생성 완료 (%d bytes)" % len(html.encode("utf-8")))


if __name__ == "__main__":
    main()
