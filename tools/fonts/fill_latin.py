#!/usr/bin/env python3
"""나눔명조(app/src/main/res/font/nanum_myeongjo_*.otf)에 스페인어·포르투갈어 글자를 채운다.

    python3 tools/fonts/fill_latin.py

- Ñ ñ Ã ã Õ õ: 바탕 글자 위에 물결표(˜, U+02DC)를 줄여 얹는다.
- ¡ ¿: ! ? 를 180도 돌려 엑스 높이에 맞춘다.
이미 있는 글자는 건너뛴다(두 번 돌려도 같다). CID 글꼴이라 새 글리프를 끝에 덧붙인다.
"""
import os

from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.t2CharStringPen import T2CharStringPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
FONTS = [os.path.join(ROOT, "app/src/main/res/font", f"nanum_myeongjo_{w}.otf") for w in ("regular", "bold")]

TILDE = {"Ñ": "N", "ñ": "n", "Ã": "A", "ã": "a", "Õ": "O", "õ": "o"}
INVERTED = {"¡": "!", "¿": "?"}


def bounds(glyph_set, name):
    pen = BoundsPen(glyph_set)
    glyph_set[name].draw(pen)
    return pen.bounds


def fill(path):
    font = TTFont(path)
    cmap = font.getBestCmap()
    glyph_set = font.getGlyphSet()
    hmtx = font["hmtx"].metrics
    top = font["CFF "].cff.topDictIndex[0]
    char_strings = top.CharStrings
    order = font.getGlyphOrder()

    # 악센트 높이는 이미 채운 á·Á 에서 잰다(바탕 글자 꼭대기 위 간격).
    gap_lower = bounds(glyph_set, cmap[ord("á")])[3] - bounds(glyph_set, cmap[ord("a")])[3]
    gap_upper = bounds(glyph_set, cmap[ord("Á")])[3] - bounds(glyph_set, cmap[ord("A")])[3]
    tilde = cmap[0x02DC]
    tx0, ty0, tx1, ty1 = bounds(glyph_set, tilde)

    added = []
    for char in list(TILDE) + list(INVERTED):
        if ord(char) in cmap:
            continue
        base = cmap[ord(TILDE.get(char) or INVERTED[char])]
        width = hmtx[base][0]
        bx0, by0, bx1, by1 = bounds(glyph_set, base)
        fd = char_strings.charStringsIndex[char_strings.charStrings[base]]
        pen = T2CharStringPen(width, glyph_set)

        if char in TILDE:
            glyph_set[base].draw(pen)
            # 물결표는 바탕 글자 폭의 70% 안쪽으로 줄이고, 악센트 자리(꼭대기 위 간격의 가운데)에 얹는다.
            scale = min(1.0, (bx1 - bx0) * 0.7 / (tx1 - tx0))
            gap = gap_upper if char.isupper() else gap_lower
            center_x = (bx0 + bx1) / 2
            bottom = by1 + gap * 0.3
            matrix = (scale, 0, 0, scale,
                      center_x - (tx0 + tx1) / 2 * scale,
                      bottom - ty0 * scale)
            glyph_set[tilde].draw(TransformPen(pen, matrix))
        else:
            # 180도 돌려 꼭대기를 소문자 높이(x 높이)에 맞춘다.
            x_height = bounds(glyph_set, cmap[ord("x")])[3]
            matrix = (-1, 0, 0, -1, bx0 + bx1, x_height + by0)
            glyph_set[base].draw(TransformPen(pen, matrix))

        charstring = pen.getCharString(private=fd.private, globalSubrs=fd.globalSubrs)
        name = f"cid{len(order):05d}"
        order.append(name)
        char_strings.charStringsIndex.append(charstring)
        char_strings.charStrings[name] = len(char_strings.charStringsIndex) - 1
        if top.charset is not order:  # fontTools 는 CFF charset 을 글리프 순서 목록으로 함께 쓴다
            top.charset.append(name)
        top.FDSelect.gidArray.append(top.FDSelect.gidArray[order.index(base)])
        hmtx[name] = (width, 0)
        if "vmtx" in font:  # 세로쓰기 폭 표도 글리프마다 있어야 한다
            font["vmtx"].metrics[name] = font["vmtx"].metrics[base]
        for table in font["cmap"].tables:
            if table.isUnicode():
                table.cmap[ord(char)] = name
        added.append(char)

    if added:
        font.setGlyphOrder(order)
        font["maxp"].numGlyphs = len(order)
        font.save(path + ".tmp")
        os.replace(path + ".tmp", path)
    print(os.path.basename(path), "채움:", "".join(added) or "없음")


if __name__ == "__main__":
    for path in FONTS:
        fill(path)
