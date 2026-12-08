#!/usr/bin/env python3
"""찍은 화면(capture.py)으로 Play 대표 그래픽(1024x500)을 언어마다 만든다.

    python3 tools/screenshots/feature.py <raw 폴더> <caption 실행 파일> [언어 ...]

왼쪽에 아이콘·앱 이름·한 줄 소개, 오른쪽에 잠금화면과 읽기 화면을 기울여 겹친다(아랍어는 좌우를 뒤집는다).
결과는 fastlane/metadata/android/<언어>/images/featureGraphic.png
"""
import os
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from compose import META, SOURCE, caption_with, rounded, shadow  # noqa: E402

W, H = 1024, 500
TOP, BOTTOM = (12, 22, 54), (31, 58, 115)
ICON = os.path.join(META, "en-US", "images", "icon.png")

# 언어: (앱 이름, 한 줄 소개)
TEXT = {
    "en-US": ("The Bible in You", "God's Word on your lock screen"),
    "ko-KR": ("그대 안의 성경", "잠금화면에서 만나는 하나님의 말씀"),
    "de-DE": ("The Bible in You", "Gottes Wort auf dem Sperrbildschirm"),
    "fr-FR": ("The Bible in You", "La Parole de Dieu sur votre écran de verrouillage"),
    "ja-JP": ("The Bible in You", "ロック画面で出会う神のみことば"),
    "zh-TW": ("The Bible in You", "在鎖定畫面遇見神的話語"),
    "zh-CN": ("The Bible in You", "在锁屏遇见神的话语"),
    "es-ES": ("The Bible in You", "La Palabra de Dios en tu pantalla de bloqueo"),
    "es-419": ("The Bible in You", "La Palabra de Dios en tu pantalla de bloqueo"),
    "pt-BR": ("The Bible in You", "A Palavra de Deus na sua tela de bloqueio"),
    "pt-PT": ("The Bible in You", "A Palavra de Deus no seu ecrã de bloqueio"),
    "ru-RU": ("The Bible in You", "Слово Божие на экране блокировки"),
    "it-IT": ("The Bible in You", "La Parola di Dio sulla schermata di blocco"),
    "nl-NL": ("The Bible in You", "Gods Woord op je vergrendelscherm"),
    "vi": ("The Bible in You", "Lời Chúa trên màn hình khóa"),
    "ar": ("The Bible in You", "كلمة الله على شاشة القفل"),
}


def background():
    img = Image.new("RGB", (W, H))
    draw = ImageDraw.Draw(img)
    for x in range(W):
        t = x / W
        draw.line([(x, 0), (x, H)], fill=tuple(int(TOP[i] + (BOTTOM[i] - TOP[i]) * t) for i in range(3)))
    return img.convert("RGBA")


def phone(raw, width, angle):
    """테두리를 두른 폰 화면을 기울여 돌려준다."""
    src = Image.open(raw).convert("RGB")
    screen = src.resize((width, round(src.height * width / src.width)), Image.LANCZOS)
    bezel = 8
    frame = Image.new("RGBA", (width + bezel * 2, screen.height + bezel * 2), (0, 0, 0, 0))
    ImageDraw.Draw(frame).rounded_rectangle((0, 0, frame.width - 1, frame.height - 1), 34, fill=(14, 16, 22, 255))
    frame.alpha_composite(rounded(screen, 28), (bezel, bezel))
    return frame.rotate(angle, resample=Image.BICUBIC, expand=True)


def feature(raw_dir, renderer, locale):
    name, line = TEXT[locale]
    rtl = locale == "ar"
    canvas = background()
    source = SOURCE[locale]

    # 폰 두 대: 뒤에 읽기 화면, 앞에 잠금화면
    back = phone(os.path.join(raw_dir, f"{source}_3.png"), 230, -8 if not rtl else 8)
    front = phone(os.path.join(raw_dir, f"{source}_1.png"), 230, 6 if not rtl else -6)
    bx, fx = (705, 515) if not rtl else (W - 705 - back.width, W - 515 - front.width)
    for img, (x, y) in ((back, (bx, 64)), (front, (fx, 40))):
        shadow(canvas, (x + 20, y + 30, x + img.width - 20, y + img.height), 40, blur=24, alpha=140)
        canvas.alpha_composite(img, (x, y))

    # 글: 아이콘 + 이름 + 소개
    text_x, text_w = (64, 500) if not rtl else (W - 64 - 500, 500)
    icon = Image.open(ICON).convert("RGBA").resize((104, 104), Image.LANCZOS)
    icon = rounded(icon, 24)
    cap = caption_with(renderer, name, line, 500, "right" if rtl else "left", 58, 28)
    total = icon.height + 28 + cap.height
    y = (H - total) // 2
    canvas.alpha_composite(icon, (text_x if not rtl else text_x + text_w - icon.width, y))
    canvas.alpha_composite(cap, (text_x, y + icon.height + 28))
    return canvas.convert("RGB")


if __name__ == "__main__":
    raw_dir, renderer = sys.argv[1], sys.argv[2]
    only = sys.argv[3:]
    for locale in TEXT:
        if only and locale not in only:
            continue
        source = SOURCE[locale]
        if not all(os.path.exists(os.path.join(raw_dir, f"{source}_{n}.png")) for n in (1, 3)):
            print(locale, "찍은 화면이 없음")
            continue
        folder = os.path.join(META, locale, "images")
        os.makedirs(folder, exist_ok=True)
        feature(raw_dir, renderer, locale).save(os.path.join(folder, "featureGraphic.png"), optimize=True)
        print(locale, "대표 그래픽")
