#!/usr/bin/env python3
"""성경을 구글 Cloud TTS(Chirp 3 HD)로 장마다 음성 파일로 만든다.

- 구절마다 따로 합성해(Chirp 3 HD 는 SSML mark 가 없다) 장 하나로 잇고, 구절별 시작 시각(ms)을 JSON 으로 남긴다.
- 무료 한도(Chirp 3 HD 월 100만 자) 안에서만 쓴다. 이번 달 쓴 글자 수를 ledger.json 에 적고,
  다음 장을 합치면 MONTHLY_LIMIT 를 넘으면 멈춘다. 다음 달에 다시 돌리면 이어서 만든다.
- 만든 장은 done.json 에 남는다. 결과물(out/)은 크기가 커서 저장소에 넣지 않는다(R2 에 올린다).

예) python3 tools/tts/synthesize.py ko
"""
import base64
import datetime
import json
import os
import sqlite3
import ssl
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
import wave

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
PROJECT = "bible-lock-screen-72ff6"
MONTHLY_LIMIT = 950_000  # 무료 100만 자에서 여유를 둔다.
SAMPLE_RATE = 24_000
VERSE_GAP_MS = 450  # 구절 사이 쉼.

LANGUAGES = {
    "ko": {
        "db": "KoreanRevisedVersion.db",
        "language_code": "ko-KR",
        "voice": "ko-KR-Chirp3-HD-Kore",
    },
}

# 먼저 만들 책(많이 듣는 순). 나머지는 신약 → 구약 순서.
PRIORITY = [43, 40, 41, 42, 19, 20, 1, 44, 45]
ORDER = PRIORITY + [b for b in range(40, 67) if b not in PRIORITY] + [b for b in range(1, 40) if b not in PRIORITY]

LEDGER = os.path.join(HERE, "ledger.json")

# python.org 파이썬은 시스템 인증서를 쓰지 않으니 certifi 가 있으면 그것을 쓴다.
try:
    import certifi
    SSL = ssl.create_default_context(cafile=certifi.where())
except ImportError:
    SSL = ssl.create_default_context()


def load(path, default):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except FileNotFoundError:
        return default


def save(path, value):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(value, f, ensure_ascii=False, indent=1, sort_keys=True)
    os.replace(tmp, path)


class Token:
    def __init__(self):
        self.value, self.at = None, 0

    def get(self):
        if self.value is None or time.time() - self.at > 30 * 60:
            self.value = subprocess.check_output(["gcloud", "auth", "print-access-token"], text=True).strip()
            self.at = time.time()
        return self.value


def synthesize(token, language, text):
    body = json.dumps({
        "input": {"text": text},
        "voice": {"languageCode": language["language_code"], "name": language["voice"]},
        "audioConfig": {"audioEncoding": "LINEAR16", "sampleRateHertz": SAMPLE_RATE},
    }).encode()

    for attempt in range(6):
        request = urllib.request.Request(
            "https://texttospeech.googleapis.com/v1/text:synthesize",
            data=body,
            headers={
                "Authorization": f"Bearer {token.get()}",
                "x-goog-user-project": PROJECT,
                "Content-Type": "application/json",
            },
        )
        try:
            with urllib.request.urlopen(request, timeout=60, context=SSL) as response:
                audio = base64.b64decode(json.load(response)["audioContent"])
            # LINEAR16 응답은 WAV 머리(44바이트)가 붙어 온다.
            return audio[44:] if audio[:4] == b"RIFF" else audio
        except urllib.error.HTTPError as e:
            if e.code == 401:
                token.value = None
            elif e.code not in (429, 500, 503):
                raise SystemExit(f"TTS error {e.code}: {e.read().decode()[:300]}")
        except (urllib.error.URLError, TimeoutError) as e:
            print(f"retry: {e}", file=sys.stderr)
        time.sleep(2 ** attempt)

    raise SystemExit("TTS 요청이 계속 실패해 멈춥니다.")


def build_chapter(token, language, verses, out_base):
    gap = b"\x00\x00" * (SAMPLE_RATE * VERSE_GAP_MS // 1000)
    pcm = bytearray()
    timings = []

    for verse, text in verses:
        timings.append({"verse": verse, "start": len(pcm) * 1000 // (SAMPLE_RATE * 2)})
        pcm += synthesize(token, language, text)
        pcm += gap
        time.sleep(0.3)  # Chirp 3 HD 분당 200회 제한 아래로.

    os.makedirs(os.path.dirname(out_base), exist_ok=True)

    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav_path = tmp.name
    with wave.open(wav_path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SAMPLE_RATE)
        w.writeframes(bytes(pcm))

    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-i", wav_path, "-c:a", "libopus", "-b:a", "24k", "-ac", "1", out_base + ".ogg"],
        check=True,
    )
    os.remove(wav_path)

    duration = len(pcm) * 1000 // (SAMPLE_RATE * 2)
    save(out_base + ".json", {"duration": duration, "verses": timings})


def main():
    key = sys.argv[1] if len(sys.argv) > 1 else "ko"
    language = LANGUAGES[key]
    month = datetime.date.today().strftime("%Y-%m")
    ledger = load(LEDGER, {})
    done_path = os.path.join(HERE, f"done-{key}.json")
    done = set(load(done_path, []))

    db = sqlite3.connect(f"file:{os.path.join(ROOT, 'app/assets', language['db'])}?mode=ro", uri=True)
    token = Token()

    for book in ORDER:
        chapters = [c for (c,) in db.execute("select distinct chapter from bible_verse where book=? order by chapter", (book,))]

        for chapter in chapters:
            name = f"{book}/{chapter}"
            if name in done:
                continue

            verses = db.execute(
                "select verse, word from bible_verse where book=? and chapter=? order by verse", (book, chapter)
            ).fetchall()
            size = sum(len(text) for _, text in verses)
            used = ledger.get(month, 0)

            if used + size > MONTHLY_LIMIT:
                print(f"이번 달 한도에 닿아 멈춥니다: {used:,}자 사용, 다음 장 {name} {size:,}자. 만든 장 {len(done)}개.")
                return

            # 합성 전에 먼저 적어 둔다(중간에 멈춰도 쓴 양을 놓치지 않게).
            ledger[month] = used + size
            save(LEDGER, ledger)

            build_chapter(token, language, verses, os.path.join(HERE, "out", key, str(book), str(chapter)))

            done.add(name)
            save(done_path, sorted(done, key=lambda n: (ORDER.index(int(n.split("/")[0])), int(n.split("/")[1]))))
            print(f"{name} {size:,}자 (이번 달 {ledger[month]:,}자)", flush=True)

    print(f"모두 만들었습니다. 이번 달 {ledger.get(month, 0):,}자.")


if __name__ == "__main__":
    main()
