#!/usr/bin/env python3
"""공개(저작권 만료) 성경 원문을 받아 앱 assets 의 번역본 DB 로 만든다.

    python3 tools/bibles/build.py            # 모두
    python3 tools/bibles/build.py ja ru      # 고른 것만

앱의 번역본 DB 는 모두 KJV 장절(66권 31,102절, 절 id 0~31101)이 같아야 한다.
즐겨찾기·형광펜·대역(두 번역 나란히)이 절 id 로 이어지기 때문이다. 그래서 KJV DB 를 틀로 복사하고
글(word)과 책 이름만 바꾼다. 원문 장절이 KJV 와 다른 책은 이렇게 맞춘다.
- 시노달(러시아어): 시편 번호를 KJV 로 옮기고 표제를 1절에 붙이며, 로마서 송영(14:24-26)을 16:25-27 로 옮긴다.
- 그 밖은 원문 절과 KJV 칸을 글 길이로 짝짓는다(Gale-Church 정렬, 장 경계가 다른 곳·합친 절·나눈 절을 함께 푼다).
- 원문에서 여러 절을 한 절로 합친 곳: 합친 글은 첫 칸에 두고 나머지 칸은 비운다(나눌 근거가 없다).
- KJV 에 칸이 없는 절은 앞 칸에 붙인다(글을 버리지 않는다).
끝에 어떻게 맞췄는지와 KJV 와 절 길이 비율이 크게 다른 절을 보고한다(report-<언어>.txt).

권리: 모두 저작권이 끝난 판본이다(근거는 README.md).
"""
import json, math, os, re, shutil, sqlite3, statistics, sys, urllib.request, zipfile
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
ASSETS = os.path.join(ROOT, "app", "assets")
SRC = os.path.join(HERE, "src")  # 받은 원문(저장소에 넣지 않음)
TEMPLATE = os.path.join(ASSETS, "KingJamesVersion.db")

OPEN_BIBLES = "https://raw.githubusercontent.com/seven1m/open-bibles/master/"
# 1919 판 和合本. 위키문헌 1919 전사본과 한 절씩 대조해 고친 판(Apache-2.0 저장소, 본문은 공개).
CUV_REPO = "New-York-Chinese-Seventh-day-Adventist/sda-church-app"
CUV_PATH = "assets/bible/cuv1919/hant"

USFM = "GEN EXO LEV NUM DEU JOS JDG RUT 1SA 2SA 1KI 2KI 1CH 2CH EZR NEH EST JOB PSA PRO ECC SNG ISA JER LAM EZK DAN HOS JOL AMO OBA JON MIC NAM HAB ZEP HAG ZEC MAL MAT MRK LUK JHN ACT ROM 1CO 2CO GAL EPH PHP COL 1TH 2TH 1TI 2TI TIT PHM HEB JAS 1PE 2PE 1JN 2JN 3JN JUD REV".split()
OSIS = "Gen Exod Lev Num Deut Josh Judg Ruth 1Sam 2Sam 1Kgs 2Kgs 1Chr 2Chr Ezra Neh Esth Job Ps Prov Eccl Song Isa Jer Lam Ezek Dan Hos Joel Amos Obad Jonah Mic Nah Hab Zeph Hag Zech Mal Matt Mark Luke John Acts Rom 1Cor 2Cor Gal Eph Phil Col 1Thess 2Thess 1Tim 2Tim Titus Phlm Heb Jas 1Pet 2Pet 1John 2John 3John Jude Rev".split()
PSALMS, ROMANS = 19, 45

# 시노달 시편 번호 → KJV 시편 번호. (시노달 장, 시작 절, KJV 장): 시작 절부터 그 KJV 장이다.
SYNODAL_PSALMS = [(9, 1, 9), (9, 22, 10), (113, 1, 114), (113, 9, 115), (114, 1, 116), (115, 1, 116),
                  (146, 1, 147), (147, 1, 147)]


def synodal_psalm(chapter, verse):
    """시노달 시편 (장, 절) → KJV 장."""
    if chapter < 9 or chapter > 147:
        return chapter
    for syn, start, kjv in reversed(SYNODAL_PSALMS):
        if chapter == syn and verse >= start:
            return kjv
    return chapter + 1  # 10-112 → 11-113, 116-145 → 117-146

# file: assets 에 둘 DB 이름(앱 Translation.FileName 과 같아야 한다).
TRANSLATIONS = {
    "ja": {"file": "JapaneseKougo", "format": "osis", "url": OPEN_BIBLES + "jpn-kougo.osis.xml"},
    "zh": {"file": "ChineseUnionVersion1919", "format": "cuv"},
    "es": {"file": "ReinaValera1909", "format": "usfx", "url": "https://ebible.org/Scriptures/spaRV1909_usfx.zip"},
    "pt": {"file": "AlmeidaRevistaCorrigida1911", "format": "usfx", "url": OPEN_BIBLES + "por-arc1911.usfx.xml"},
    # open-bibles 의 시노달판은 롬 15-16장 번호가 어긋나고 송영(14:24-26)이 빠져 있어 eBible 판을 쓴다.
    "ru": {"file": "RussianSynodal", "format": "usfx", "url": "https://ebible.org/Scriptures/russyn_usfx.zip",
           "synodal": True},
    # open-bibles 의 리베두타는 아포스트로피가 빠져 있어 eBible 판을 쓴다.
    "it": {"file": "Riveduta", "format": "usfx", "url": "https://ebible.org/Scriptures/ita1927_usfx.zip",
           "names": "https://ebible.org/Scriptures/ita1927_usfx.zip", "name_field": "short"},
    # 1934 판 글은 open-bibles 쪽이 원래 철자(nhứt 등)다. eBible 판은 고쳐 쓴 데다 글자가 깨져 있어 책 이름만 쓴다.
    "vi": {"file": "VietnameseCadman", "format": "osis", "url": OPEN_BIBLES + "vie-cadman.osis.xml",
           "names": "https://ebible.org/Scriptures/vie1934_usfx.zip", "name_field": "long", "vietnamese_caps": True},
    "nl": {"file": "Statenvertaling", "format": "zefania", "url": OPEN_BIBLES + "dut-statenvertaling.zefania.xml"},
    "ar": {"file": "ArabicVanDyck", "format": "usfx", "url": "https://ebible.org/Scriptures/arb-vd_usfx.zip"},
}


def clean(text):
    return re.sub(r"\s+", " ", text).strip()


def local(tag):
    return tag.rsplit("}", 1)[-1]


def fetch(url):
    os.makedirs(SRC, exist_ok=True)
    path = os.path.join(SRC, url.rsplit("/", 1)[-1])
    if not os.path.exists(path):
        # eBible 은 파이썬 요청을 막으므로 그때는 `curl -L -o tools/bibles/src/<파일> <url>` 로 받아 둔다.
        print("받기", url)
        urllib.request.urlretrieve(url, path + ".tmp")
        os.replace(path + ".tmp", path)
    if path.endswith(".zip"):
        folder = path[:-4]
        if not os.path.isdir(folder):
            with zipfile.ZipFile(path) as z:
                z.extractall(folder)
        return folder
    return path


def find(folder, suffix):
    return next(os.path.join(folder, f) for f in sorted(os.listdir(folder)) if f.endswith(suffix))


# ── 원문 읽기: {(책, 장, 절): 글}, {책: 이름} ──────────────────────────────

def read_usfx(path):
    out, names = {}, {}
    state = {"book": None, "chapter": None, "verse": None}
    buf = []

    def flush():
        key = (state["book"], state["chapter"], state["verse"])
        if state["book"] and state["verse"] is not None:
            out[key] = clean(out.get(key, "") + " " + "".join(buf))
        buf.clear()

    def walk(el):
        tag = local(el.tag)
        if tag in ("f", "x", "s", "h", "toc", "id", "rem", "ide", "fig", "languageCode", "d"):
            if tag == "h" and state["book"]:
                names[state["book"]] = clean("".join(el.itertext()))
            return
        if tag == "book":
            flush(); state["verse"] = None
            code = el.get("id")
            state["book"] = USFM.index(code) + 1 if code in USFM else None
        elif tag == "c":
            flush(); state["verse"] = None; state["chapter"] = int(el.get("id"))
        elif tag == "v":
            flush(); state["verse"] = int(re.match(r"\d+", el.get("id")).group())
        elif tag == "ve":
            flush(); state["verse"] = None
        elif el.text and state["verse"] is not None:
            buf.append(el.text)
        for child in el:
            walk(child)
            if child.tail and state["verse"] is not None:
                buf.append(child.tail)

    walk(ET.parse(path).getroot())
    flush()
    return out, names


def read_osis(path):
    out, names = {}, {}
    current, buf = [], []

    def flush():
        if current:
            text = clean("".join(buf))
            for i, ref in enumerate(current):
                book, chapter, verse = ref.split(".")[:3]
                if book in OSIS:
                    # 'Exod.22.3!b' 처럼 한 절을 나눈 조각은 그 절에 이어 붙인다.
                    key = (OSIS.index(book) + 1, int(chapter), int(re.match(r"\d+", verse).group()))
                    # 여러 절을 묶은 절(osisID="Ps.49.8 Ps.49.9")은 첫 절에 글을 두고 나머지는 빈 절로 둔다.
                    out[key] = clean(out.get(key, "") + " " + (text if i == 0 else ""))
        buf.clear()

    def walk(el):
        tag = local(el.tag)
        if tag in ("note", "title", "header"):
            return
        if tag == "div" and el.get("type") == "book":
            for t in el.iter():
                if local(t.tag) == "title" and t.get("type") == "main":
                    names[OSIS.index(el.get("osisID")) + 1] = clean("".join(t.itertext()))
                    break
        if tag == "verse":
            flush(); current.clear()
            if el.get("eID"):
                return
            current.extend(el.get("osisID").split())
            if not el.get("sID"):  # 글을 품은 절
                if el.text: buf.append(el.text)
                for child in el:
                    walk(child)
                    if child.tail: buf.append(child.tail)
                flush(); current.clear()
            return
        if el.text and current:
            buf.append(el.text)
        for child in el:
            walk(child)
            if child.tail and current:
                buf.append(child.tail)

    walk(ET.parse(path).getroot())
    flush()
    return out, names


def read_zefania(path):
    out, names = {}, {}
    for book in ET.parse(path).getroot().iter("BIBLEBOOK"):
        number = int(book.get("bnumber"))
        if book.get("bname"):
            names[number] = book.get("bname")
        for chapter in book.iter("CHAPTER"):
            for verse in chapter.iter("VERS"):
                parts = [verse.text or ""]
                for child in verse:
                    if child.tag.upper() not in ("NOTE", "DIV"):
                        parts.append("".join(child.itertext()))
                    parts.append(child.tail or "")
                out[(number, int(chapter.get("cnumber")), int(verse.get("vnumber")))] = clean("".join(parts))
    return out, names


def read_cuv():
    folder = os.path.join(SRC, "cuv1919")
    os.makedirs(folder, exist_ok=True)
    if not os.path.exists(os.path.join(folder, "books.biblejson")):
        api = f"https://api.github.com/repos/{CUV_REPO}/contents/{CUV_PATH}"
        for f in json.load(urllib.request.urlopen(api)):
            urllib.request.urlretrieve(f["download_url"], os.path.join(folder, f["name"]))
    out, names = {}, {}
    books = json.load(open(os.path.join(folder, "books.biblejson"), encoding="utf-8"))
    for number, meta in enumerate(books, 1):
        names[number] = meta["name"]
        data = json.load(open(os.path.join(folder, meta["id"].lower() + ".biblejson"), encoding="utf-8"))
        for chapter, verses in enumerate(data["contents"]):
            for verse, parts in enumerate(verses):
                if parts:
                    # 1919 판은 주(或作·原文作 등)를 본문 안 〔〕에 찍었다. 그 자리에 되돌린다.
                    out[(number, chapter, verse)] = "".join(
                        p if isinstance(p, str) else p["contents"] if p["contents"].startswith("〔") else "〔" + p["contents"] + "〕"
                        for p in parts)
    return out, names


def read_names(url, field):
    root = ET.parse(os.path.join(fetch(url), "BookNames.xml")).getroot()
    return {USFM.index(b.get("code")) + 1: b.get(field) for b in root.iter("book") if b.get("code") in USFM}


# ── KJV 장절에 맞추기 ──────────────────────────────────────────────

def kjv_grid():
    con = sqlite3.connect(f"file:{TEMPLATE}?mode=ro", uri=True)
    rows = con.execute("select book, chapter, verse, word from bible_verse order by id").fetchall()
    con.close()
    return rows


def align(source, grid, options):
    """KJV 칸마다 글. 반환: {(책, 장, 절): 글}, 바로잡은 기록."""
    notes = []
    kjv = {}
    for book, chapter, verse, _ in grid:
        kjv.setdefault(book, {}).setdefault(chapter, []).append(verse)

    by_book = {}
    for (book, chapter, verse), text in source.items():
        if book in kjv and verse > 0:
            by_book.setdefault(book, {}).setdefault(chapter, {})[verse] = text

    # KJV 글 길이와, 번호가 같은 절로 잰 이 언어의 길이 비율(정렬할 때 KJV 길이에 곱한다).
    lengths = {(b, c, v): len(w) for b, c, v, w in grid}
    ratio = statistics.median(len(t) / lengths[k] for k, t in source.items() if k in lengths and t and lengths[k])

    result = {}
    for book, chapters in kjv.items():
        src = by_book.get(book, {})
        # 시노달 시편: KJV 번호로 옮기고, 표제를 1절로 센 시는 표제를 1절에 붙인다.
        if options.get("synodal") and book == PSALMS:
            moved = {}
            for chapter in sorted(src):
                for v in sorted(src[chapter]):
                    target = moved.setdefault(synodal_psalm(chapter, v), {})
                    target[len(target) + 1] = src[chapter][v]
            src = moved
            for chapter, verses in src.items():
                extra = len(verses) - len(chapters.get(chapter, []))
                if extra > 0:
                    ordered = [verses[v] for v in sorted(verses)]
                    src[chapter] = {1: " ".join(ordered[: extra + 1]), **{i: t for i, t in enumerate(ordered[extra + 1:], 2)}}
                    notes.append(f"PSA {chapter}: 표제 {extra}절을 1절에 붙임")
        # 시노달 로마서: 송영을 14:24-26 에 두었다. KJV 처럼 16:25-27 로 옮긴다.
        if options.get("synodal") and book == ROMANS and 24 in src.get(14, {}):
            doxology = [src[14].pop(v) for v in sorted(v for v in src[14] if v > 23)]
            last = max(src[16])
            src[16].update({last + i: t for i, t in enumerate(doxology, 1)})
            notes.append("ROM 14:24-26 송영을 16:25-27 로 옮김")

        slots = [(book, c, v) for c in sorted(chapters) for v in chapters[c]]
        verses = [((book, c, v), src[c][v]) for c in sorted(src) for v in sorted(src[c])]
        # 장마다 절 수가 모두 같으면 번호 그대로.
        if all(len(src.get(c, {})) == len(chapters[c]) for c in chapters) and len(src) == len(chapters) \
                and all(t for _, t in verses):
            result.update({k: t for k, t in verses})
            continue
        # 빈 원문 절은 짝지을 근거가 없으니 빼고 정렬한다(빈 칸은 0-1 로 남는다).
        for kind, keys, slot_keys in gale_church([x for x in verses if x[1]], slots, lengths, ratio):
            texts = [dict(verses)[k] for k in keys]
            if kind == "1-0":  # KJV 에 칸이 없는 절: 앞 칸에 붙인다(글을 버리지 않는다).
                previous = slot_keys[0]
                result[previous] = clean(result.get(previous, "") + " " + texts[0])
            else:
                result[slot_keys[0]] = clean(" ".join(texts))
                for k in slot_keys[1:]:
                    result[k] = ""
            if kind != "1-1":
                src_ref = ",".join(f"{c}:{v}" for _, c, v in keys) or "-"
                kjv_ref = ",".join(f"{c}:{v}" for _, c, v in slot_keys)
                notes.append(f"{USFM[book - 1]} 원문 {src_ref} → KJV {kjv_ref} ({kind})")
    return result, notes


def gale_church(verses, slots, lengths, ratio):
    """원문 절 목록과 KJV 칸 목록을 글 길이로 짝짓는다.
    짝: 1-1, 2-1(원문 두 절 → 한 칸), 1-2(원문 한 절이 두 칸을 덮음, 둘째 칸은 비움), 0-1(빈 칸), 1-0(앞 칸에 붙임)."""
    n, m = len(verses), len(slots)
    src_len = [len(t) for _, t in verses]
    kjv_len = [lengths[k] * ratio for k in slots]
    band = abs(n - m) + 40

    def cost(a, b):
        return abs(math.log((a + 20) / (b + 20))) * 4

    best = [dict() for _ in range(n + 1)]
    best[0][0] = (0.0, None)
    for i in range(n + 1):
        lo, hi = max(0, i - band), min(m, i + band)
        for j in range(lo, hi + 1):
            here = best[i].get(j)
            if here is None:
                continue
            base = here[0]

            def relax(ni, nj, c, kind):
                if ni <= n and nj <= m and abs(ni - nj) <= band:
                    old = best[ni].get(nj)
                    if old is None or base + c < old[0]:
                        best[ni][nj] = (base + c, (i, j, kind))

            # 번호가 같으면 더 쳐 주고, 장이 같으면 조금 더 쳐 준다. 원문의 다른 장 절끼리는 합치지 않는다.
            if i < n and j < m:
                bonus = 0.6 if verses[i][0][1:] == slots[j][1:] else 0.2 if verses[i][0][1] == slots[j][1] else 0.0
                relax(i + 1, j + 1, cost(src_len[i], kjv_len[j]) - bonus, "1-1")
            if i + 1 < n and j < m and verses[i][0][1] == verses[i + 1][0][1]:
                relax(i + 2, j + 1, cost(src_len[i] + src_len[i + 1], kjv_len[j]) + 1.5, "2-1")
            # 원문 한 절이 KJV 여러 칸을 덮음(넘친 절을 마지막 절에 합쳐 둔 원문). 첫 칸에 두고 나머지는 비운다.
            for k in range(2, 11):
                if i >= n or j + k > m:
                    break
                covered = sum(kjv_len[j: j + k])
                cross = 1.0 if slots[j][1] != slots[j + k - 1][1] else 0.0
                relax(i + 1, j + k, cost(src_len[i], covered) + 1.5 + 0.5 * (k - 2) + cross, f"1-{k}")
            if j < m:
                relax(i, j + 1, 4.0, "0-1")
            if i < n and j > 0:
                relax(i + 1, j, 4.0, "1-0")

    pairs = []
    i, j = n, m
    while (i, j) != (0, 0):
        _, (pi, pj, kind) = best[i][j]
        keys = [verses[x][0] for x in range(pi, i)]
        slot_keys = [slots[x] for x in range(pj, j)] if kind != "1-0" else [slots[pj - 1]]
        pairs.append((kind, keys, slot_keys))
        i, j = pi, pj
    return list(reversed(pairs))


def suspicious(result, grid):
    """KJV 와 절 길이 비율이 크게 어긋난 절(어긋난 정렬은 이런 절이 줄지어 나온다)."""
    ratios = [len(result[(b, c, v)]) / len(w) for b, c, v, w in grid if result.get((b, c, v)) and w]
    median = statistics.median(ratios)
    odd = []
    for b, c, v, w in grid:
        text = result.get((b, c, v), "")
        if text and w and not (median / 4 < len(text) / len(w) < median * 4):
            odd.append((b, c, v))
    return median, odd


# 베트남어: 1934 판 원문(open-bibles)은 옛 인코딩에서 대문자 모음의 부호가 빠졌다(Ấy → Ay, Áp-ra-ham → Ap-ra-ham).
# eBible 판은 같은 낱말을 VNI 글꼴 코드로 남겼다(Aùp-ra-ham). 같은 절의 eBible 낱말을 풀어 부호를 되살린다.
VNI_CAPS = {
    "A": {"ù": "Á", "ø": "À", "û": "Ả", "õ": "Ã", "ï": "Ạ", "â": "Â", "á": "Ấ", "à": "Ầ", "å": "Ẩ", "ã": "Ẫ", "ä": "Ậ",
          "ê": "Ă", "é": "Ắ", "è": "Ằ", "ú": "Ẳ", "ü": "Ẵ", "ë": "Ặ"},
    "E": {"ù": "É", "ø": "È", "û": "Ẻ", "õ": "Ẽ", "ï": "Ẹ", "â": "Ê", "á": "Ế", "à": "Ề", "å": "Ể", "ã": "Ễ", "ä": "Ệ"},
    "O": {"ù": "Ó", "ø": "Ò", "û": "Ỏ", "õ": "Õ", "ï": "Ọ", "â": "Ô", "á": "Ố", "à": "Ồ", "å": "Ổ", "ã": "Ỗ", "ä": "Ộ"},
    "U": {"ù": "Ú", "ø": "Ù", "û": "Ủ", "õ": "Ũ", "ï": "Ụ"},
    "Y": {"ù": "Ý", "ø": "Ỳ", "û": "Ỷ", "õ": "Ỹ", "ï": "Ỵ"},
}


def fix_vietnamese(source, reference):
    """source 의 부호 빠진 대문자 낱말을 reference(eBible) 의 같은 절에서 찾아 고친다. '₫' 는 깨진 마침표다."""
    def decode(word):
        marks = VNI_CAPS.get(word[:1], {})
        return marks[word[1]] + word[2:] if len(word) > 1 and word[1] in marks else None

    fixed = {}
    for key, text in source.items():
        candidates = {}
        plain = set(re.findall(r"[\w-]+", reference.get(key, "")))
        for w in plain:
            d = decode(w)
            if d:
                candidates[w[0] + w[2:]] = d  # 부호를 뺀 꼴 → 되살린 꼴

        def fix(match):
            word = match.group()
            # eBible 같은 절에 부호 없는 같은 낱말도 있으면(Anh '형'과 Ánh '빛') 그대로 둔다.
            return word if word in plain else candidates.get(word, word)

        fixed[key] = re.sub(r"[\w-]+", fix, text.replace("₫", "."))
    return fixed


def build(key):
    spec = TRANSLATIONS[key]
    if spec["format"] == "cuv":
        source, names = read_cuv()
    else:
        path = fetch(spec["url"])
        if os.path.isdir(path):
            path = find(path, "_usfx.xml")
        source, names = {"usfx": read_usfx, "osis": read_osis, "zefania": read_zefania}[spec["format"]](path)
    # 원래 장절을 적은 표시('(H40-25)', '(G12-18)', '(040-20)')를 뗀다.
    source = {k: clean(re.sub(r"\([HG]?\d+[-:]\d+\)", "", t)) for k, t in source.items()}
    if spec.get("vietnamese_caps"):
        source = fix_vietnamese(source, read_usfx(find(fetch(spec["names"]), "_usfx.xml"))[0])
    if "names" in spec:
        names = read_names(spec["names"], spec["name_field"])

    grid = kjv_grid()
    result, notes = align(source, grid, spec)
    median, odd = suspicious(result, grid)
    empty = [k for k in ((b, c, v) for b, c, v, _ in grid) if not result.get(k)]

    assert len(names) == 66 and all(names.get(i) for i in range(1, 67)), f"{key}: 책 이름이 66개가 아님"

    out = os.path.join(ASSETS, spec["file"] + ".db")
    tmp = out + ".tmp"
    shutil.copyfile(TEMPLATE, tmp)
    con = sqlite3.connect(tmp)
    con.executemany("update bible_verse set word = ?, bookmark = 0, favorites = 0 where book = ? and chapter = ? and verse = ?",
                    [(result.get((b, c, v), ""), b, c, v) for b, c, v, _ in grid])
    con.execute("update bible_chapter set bookmark = 0, position = 0")
    con.execute("delete from bible_book")
    con.execute("insert into bible_book (names) values (?)",
                (json.dumps([names[i] for i in range(1, 67)], ensure_ascii=False, separators=(",", ":")),))
    con.commit()
    con.execute("vacuum")
    con.close()
    os.replace(tmp, out)

    with open(os.path.join(HERE, f"report-{key}.txt"), "w", encoding="utf-8") as f:
        f.write(f"{spec['file']}: 빈 절 {len(empty)}개, 길이 비율이 어긋난 절 {len(odd)}개 (중간 비율 {median:.2f})\n\n")
        f.write("\n".join(notes) + "\n\n빈 절: " + " ".join(f"{USFM[b - 1]}.{c}.{v}" for b, c, v in empty) + "\n")
        f.write("어긋난 절: " + " ".join(f"{USFM[b - 1]}.{c}.{v}" for b, c, v in odd) + "\n")
    print(f"{key} → {spec['file']}.db  빈 절 {len(empty)}, 어긋난 절 {len(odd)}, 바로잡음 {len(notes)}")


if __name__ == "__main__":
    for key in sys.argv[1:] or TRANSLATIONS:
        build(key)
