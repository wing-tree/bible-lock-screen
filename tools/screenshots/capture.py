#!/usr/bin/env python3
"""스토어 스크린샷용 화면을 언어마다 찍는다(전용 에뮬레이터, 디버그 빌드가 깔려 있어야 함).

    python3 tools/screenshots/capture.py out/raw [ko en ...]

찍는 동안 에뮬레이터 네트워크를 끈다(광고가 찍히지 않게, 느린 에뮬레이터에서 광고가 그래픽을 붙잡지 않게).
에뮬레이터가 느려 '응답 없음' 창이 뜨면 '기다리기'를 누르고 다시 한다.
"""
import math
import os
import re
import subprocess
import sys
import time

from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import device as D  # noqa: E402

# 언어: (앱 화면 언어, 본문 번역본, 대역 번역본)
LOCALES = {
    "en": ("en-US", "KingJamesVersion", "ReinaValera1909"),
    "ko": ("ko-KR", "KoreanRevisedVersion", "KingJamesVersion"),
    "de": ("de-DE", "LutherBible", "KingJamesVersion"),
    "fr": ("fr-FR", "LouisSegond", "KingJamesVersion"),
    "ja": ("en-US", "JapaneseKougo", "KingJamesVersion"),
    "zh": ("en-US", "ChineseUnionVersion1919", "KingJamesVersion"),
    "es": ("en-US", "ReinaValera1909", "KingJamesVersion"),
    "pt": ("en-US", "AlmeidaRevistaCorrigida1911", "KingJamesVersion"),
    "ru": ("en-US", "RussianSynodal", "KingJamesVersion"),
    "it": ("en-US", "Riveduta", "KingJamesVersion"),
    "nl": ("en-US", "Statenvertaling", "KingJamesVersion"),
    "vi": ("en-US", "VietnameseCadman", "KingJamesVersion"),
    "ar": ("en-US", "ArabicVanDyck", "KingJamesVersion"),
}
SHARE = {"ko-KR": "이미지로 공유", "de-DE": "Als Bild teilen", "fr-FR": "Partager en image", "en-US": "Share as image"}


def argb(hex_rgb):
    return int("FF" + hex_rgb, 16) - (1 << 32)


MARKS = [(19, 23, 1, 1, argb("FFF59D")), (19, 23, 4, 0, argb("A5D6A7")), (43, 3, 16, 1, 0),
         (40, 11, 28, 1, argb("F48FB1")), (45, 8, 28, 1, 0)]

# 화면 위치(1080x2400)
VERSE_1 = (600, 480)
VERSE_MENU = (962, 768)
TOOLBAR_BOOK = (440, 345)
FAVORITES = (178, 2263)


def dump():
    D.shell("rm -f /data/local/tmp/d.xml; uiautomator dump /data/local/tmp/d.xml >/dev/null 2>&1")
    return D.adb("exec-out", "cat", "/data/local/tmp/d.xml", check=False).decode("utf-8", "replace")


def find(text):
    xml = dump()
    for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        if m.group(1) == text:
            a, b, c, d = map(int, m.groups()[1:])
            return (a + c) // 2, (b + d) // 2
    return None


def find_id(name):
    xml = dump()
    m = re.search(r'resource-id="[^"]*:id/' + name + r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if m:
        a, b, c, d = map(int, m.groups())
        return (a + c) // 2, (b + d) // 2
    return None


def focus():
    return D.shell("dumpsys window | grep -m1 mCurrentFocus")


def settle(want, timeout=60):
    """want 이 포함된 창이 앞에 올 때까지 기다린다. 응답 없음 창은 '기다리기'로 닫는다."""
    end = time.time() + timeout
    while time.time() < end:
        f = focus()
        if "Not Responding" in f:
            p = find("Wait")
            if p:
                D.shell(f"input tap {p[0]} {p[1]}")
            time.sleep(4)
            continue
        if want in f:
            time.sleep(3)  # 그리기가 끝나도록
            return True
        time.sleep(2)
    return False


def clear_dialogs():
    """화면에 '응답 없음' 창이 없을 때까지 '기다리기'를 누른다(두 번 연속 없으면 끝)."""
    quiet = 0
    for _ in range(20):
        xml = dump()
        if "responding" in xml:
            quiet = 0
            p = find("Wait")
            if p:
                D.shell(f"input tap {p[0]} {p[1]}")
            time.sleep(4)
        else:
            quiet += 1
            if quiet >= 2:
                return
            time.sleep(2)


def tap(xy):
    D.shell(f"input tap {xy[0]} {xy[1]}")


def back():
    D.shell("input keyevent KEYCODE_BACK")


def photo(path):
    """잠금화면 배경용 사진(직접 그린 새벽 하늘과 산)."""
    w, h = 1080, 2400
    img = Image.new("RGB", (w, h))
    px = img.load()
    top, mid, low = (38, 52, 104), (233, 140, 118), (253, 214, 160)
    for y in range(h):
        t = y / h
        if t < 0.55:
            k = t / 0.55
            c = tuple(int(top[i] + (mid[i] - top[i]) * k) for i in range(3))
        else:
            k = (t - 0.55) / 0.45
            c = tuple(int(mid[i] + (low[i] - mid[i]) * k) for i in range(3))
        for x in range(w):
            px[x, y] = c
    glow = Image.new("L", (w, h), 0)
    ImageDraw.Draw(glow).ellipse((340, 1250, 740, 1650), fill=255)
    glow = glow.filter(ImageFilter.GaussianBlur(120))
    img = Image.composite(Image.new("RGB", (w, h), (255, 236, 200)), img, glow)
    draw = ImageDraw.Draw(img)
    for color, base, amp, freq, phase in [((92, 70, 110), 1560, 120, 2.2, 0.3), ((60, 44, 82), 1700, 150, 1.6, 1.4),
                                          ((34, 26, 52), 1880, 110, 2.9, 2.1)]:
        points = [(x, base - amp * (0.6 * math.sin(x / w * freq * math.pi + phase) + 0.4 * math.sin(x / w * freq * 2.7 * math.pi)))
                  for x in range(0, w + 1, 12)]
        draw.polygon(points + [(w, h), (0, h)], fill=color)
    img.save(path, quality=92)


def to_top():
    """읽던 자리(장마다 기억)에서 열리므로 장 맨 위로 올린다."""
    for _ in range(3):
        D.shell("input swipe 540 700 540 2100 250")
        time.sleep(1)


def back_to_app():
    """뒤로 가기로 앱 읽기 화면에 돌아온다. 다른 앱으로 나가 버렸으면 다시 띄운다."""
    for _ in range(3):
        if "FragmentContainerActivity" in focus():
            return
        back()
        time.sleep(2)
    if "FragmentContainerActivity" not in focus():
        D.launch()
        settle("FragmentContainerActivity")


def capture_locale(key, out, only=None):
    locale, main, sub = LOCALES[key]
    os.makedirs(out, exist_ok=True)
    want = lambda n: not only or n in only
    def shot(n):
        for _ in range(3):
            clear_dialogs()
            path = os.path.join(out, f"{key}_{n}.png")
            D.capture(path)
            if "responding" not in dump():
                return
        print(key, n, "응답 없음 창을 끝내 못 치움", flush=True)

    D.stop()
    D.set_locale(locale)
    D.set_translations(main, "")
    D.set_position(19, 23)
    D.set_marks(MARKS)
    D.set_ints({"Display.nightMode": 1})
    D.night(False)
    D.demo_status_bar()

    # 1. 잠금화면
    if want(1) or want(2):
        capture_lock(key, out, shot, want)

    if any(want(n) for n in (3, 4, 5, 6)):
        capture_reader(key, out, locale, main, sub, shot, want)

    if want(7):
        capture_dark(main, shot)


def capture_lock(key, out, shot, want):
    D.launch()
    settle("FragmentContainerActivity")
    D.lock_screen()
    settle("MainActivity")
    if want(1):
        shot(1)
    if not want(2):
        D.stop()
        return

    # 2. 잠금화면 + 내 사진
    D.stop()
    photo_path = os.path.join(out, "lock_background.jpg")
    if not os.path.exists(photo_path):
        photo(photo_path)
    D.write_app_file("files/lock_background.jpg", open(photo_path, "rb").read())
    D.launch()
    settle("FragmentContainerActivity")
    D.lock_screen()
    settle("MainActivity")
    shot(2)
    D.stop()
    D.shell(f"run-as {D.PACKAGE} rm -f files/lock_background.jpg")


def capture_reader(key, out, locale, main, sub, shot, want):
    # 3. 대역 + 형광펜(구절 메뉴를 연 화면)
    D.stop()
    D.set_translations(main, sub)
    D.launch()
    settle("FragmentContainerActivity")
    to_top()
    tap(VERSE_1)
    time.sleep(4)
    settle("FragmentContainerActivity")
    if want(3):
        shot(3)

    # 4. 이미지로 공유(앱이 만든 카드 그대로)
    tap(find_id("image_view_more") or VERSE_MENU)
    time.sleep(3)
    p = None
    for _ in range(5):
        p = find(SHARE[locale])
        if p:
            break
        time.sleep(3)
    if p and want(4):
        D.shell(f"run-as {D.PACKAGE} rm -f cache/shared/verse.png")
        tap(p)
        for _ in range(10):
            time.sleep(3)
            card = D.adb("exec-out", "run-as", D.PACKAGE, "cat", "cache/shared/verse.png", check=False)
            if card[:4] == b"\x89PNG":
                open(os.path.join(out, f"{key}_4.png"), "wb").write(card)
                break
        else:
            print(key, "4 공유 카드를 못 받음", flush=True)
    elif want(4):
        print(key, "4 공유 메뉴를 못 찾음", flush=True)
    back()
    time.sleep(2)
    back_to_app()

    # 5. 책 목록
    tap(TOOLBAR_BOOK)
    time.sleep(4)
    settle("FragmentContainerActivity")
    if want(5):
        shot(5)
    back()
    time.sleep(2)
    back_to_app()

    # 6. 즐겨찾기
    tap(FAVORITES)
    time.sleep(5)
    settle("FragmentContainerActivity")
    if want(6):
        shot(6)
    back()


def capture_dark(main, shot):
    # 7. 다크 모드(한 번역본)
    D.stop()
    D.set_translations(main, "")
    D.set_ints({"Display.nightMode": 2})
    D.launch()
    settle("FragmentContainerActivity")
    shot(7)
    D.stop()
    D.set_ints({"Display.nightMode": 1})


if __name__ == "__main__":
    out = sys.argv[1]
    keys = sys.argv[2:] or list(LOCALES)
    # ONLY=3,4,5,6 처럼 일부 컷만 다시 찍는다.
    only = {int(n) for n in os.environ.get("ONLY", "").split(",") if n}
    # 비행기 모드(광고 없이), 애니메이션 끔(느린 에뮬레이터 그래픽 부담을 줄임)
    D.adb("shell", "cmd connectivity airplane-mode enable", check=False)
    for name in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        D.adb("shell", f"settings put global {name} 0", check=False)
    try:
        for k in keys:
            t = time.time()
            capture_locale(k, out, only)
            print(f"{k} 끝 ({time.time() - t:.0f}초)", flush=True)
    finally:
        D.adb("shell", "cmd connectivity airplane-mode disable; svc wifi enable", check=False)
        for name in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
            D.adb("shell", f"settings put global {name} 1", check=False)
