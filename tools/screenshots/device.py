"""스크린샷용으로 전용 에뮬레이터(BibleInYou_Test, emulator-5556)의 앱 상태를 바꾼다.

앱 설정(DataStore)·읽던 자리·표시(즐겨찾기·형광펜)를 파일로 직접 써서, 언어마다 화면을 빨리 맞춘다.
앱을 멈춘 뒤에만 쓴다(열려 있으면 앱이 덮어쓴다).
"""
import os
import sqlite3
import subprocess
import tempfile
import time

SERIAL = os.environ.get("SERIAL", "emulator-5556")
PACKAGE = "com.duke.orca.android.kotlin.biblelockscreen"
ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")
PREFS = "files/datastore/com.duke.orca.android.kotlin.biblelockscreen.settings.preferences_pb"
RECENT = "files/datastore/recently_read.pb"
RECORD = "databases/com.duke.orca.android.kotlin.biblelockscreen.persistence.database.RecordDatabase"
KEY = "com.duke.orca.android.kotlin.biblelockscreen.datastore."


def adb(*args, input=None, check=True):
    return subprocess.run([ADB, "-s", SERIAL, *args], input=input, capture_output=True, check=check).stdout


def shell(cmd):
    return adb("shell", cmd).decode(errors="replace")


def read_app_file(path):
    return adb("exec-out", "run-as", PACKAGE, "cat", path, check=False)


def write_app_file(path, data):
    tmp = f"/data/local/tmp/shot_{os.path.basename(path)}"
    with tempfile.NamedTemporaryFile(delete=False) as f:
        f.write(data)
    adb("push", f.name, tmp)
    os.unlink(f.name)
    shell(f"chmod 666 '{tmp}'; run-as {PACKAGE} cp '{tmp}' '{path}'; rm '{tmp}'")


def stop():
    shell(f"am force-stop {PACKAGE}")
    time.sleep(1)


# ── DataStore Preferences(protobuf) ──

def _varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        out.append(b | (0x80 if n else 0))
        if not n:
            return bytes(out)


def _read_varint(b, i):
    r = s = 0
    while True:
        c = b[i]
        i += 1
        r |= (c & 0x7F) << s
        s += 7
        if c < 0x80:
            return r, i


def _entries(data):
    i, out = 0, []
    while i < len(data):
        _, i = _read_varint(data, i)
        n, i = _read_varint(data, i)
        entry = data[i:i + n]
        i += n
        j, key, value = 0, None, b""
        while j < len(entry):
            tag, j = _read_varint(entry, j)
            m, j = _read_varint(entry, j)
            if tag >> 3 == 1:
                key = entry[j:j + m].decode()
            else:
                value = entry[j:j + m]
            j += m
        out.append((key, value))
    return out


def _encode(entries):
    out = bytearray()
    for key, value in entries:
        k = key.encode()
        entry = b"\x0a" + _varint(len(k)) + k + b"\x12" + _varint(len(value)) + value
        out += b"\x0a" + _varint(len(entry)) + entry
    return bytes(out)


def set_strings(values):
    """values: {'Translation.fileName': 'JapaneseKougo', ...} (앞의 패키지 이름은 붙여 준다)."""
    entries = dict(_entries(read_app_file(PREFS)))
    for short, text in values.items():
        s = text.encode()
        entries[KEY + short] = b"\x2a" + _varint(len(s)) + s  # Value.string = 5
    write_app_file(PREFS, _encode(list(entries.items())))


def set_ints(values):
    """values: {'Display.nightMode': 1} (AppCompat: 1 밝게, 2 어둡게)."""
    entries = dict(_entries(read_app_file(PREFS)))
    for short, number in values.items():
        entries[KEY + short] = b"\x18" + _varint(number)  # Value.integer = 3
    write_app_file(PREFS, _encode(list(entries.items())))


def set_translations(main, sub=""):
    set_strings({"Translation.fileName": main, "Translation.subFileName": sub})


def set_position(book, chapter):
    write_app_file(RECENT, b"\x08" + _varint(book) + b"\x10" + _varint(chapter))


def set_marks(marks):
    """marks: [(book, chapter, verse, favorite, highlight_color)] 로 표시를 모두 바꾼다."""
    with tempfile.TemporaryDirectory() as d:
        local = os.path.join(d, "record.db")
        for suffix in ("", "-wal", "-shm"):
            data = read_app_file(RECORD + suffix)
            if data:
                open(local + suffix, "wb").write(data)
        con = sqlite3.connect(local)
        con.execute("delete from mark")
        con.executemany("insert into mark (book, chapter, verse, bookmark, favorite, highlight_color) values (?, ?, ?, 0, ?, ?)", marks)
        con.commit()
        con.execute("pragma wal_checkpoint(truncate)")
        con.execute("pragma journal_mode=delete")
        con.close()
        write_app_file(RECORD, open(local, "rb").read())
    shell(f"run-as {PACKAGE} rm -f {RECORD}-wal {RECORD}-shm")


def set_locale(tag):
    shell(f"cmd locale set-app-locales {PACKAGE} --locales {tag}")


def night(on):
    shell(f"cmd uimode night {'yes' if on else 'no'}")


def demo_status_bar():
    shell("settings put global sysui_demo_allowed 1")
    for cmd in ["-e command enter", "-e command clock -e hhmm 0941", "-e command battery -e level 100 -e plugged false",
                "-e command network -e fully true -e wifi show -e level 4 -e mobile hide",
                "-e command notifications -e visible false"]:
        shell(f"am broadcast -a com.android.systemui.demo {cmd}")


def wake():
    shell("svc power stayon true; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard")


def launch():
    wake()
    shell(f"am start -W -n {PACKAGE}/.splash.view.SplashActivity")


def lock_screen():
    """화면을 껐다 켜서 앱 잠금화면을 띄운다(켜 둔 채로 두면 끄기가 먹지 않는다)."""
    shell("svc power stayon false; input keyevent KEYCODE_SLEEP")
    time.sleep(2)
    shell("input keyevent KEYCODE_WAKEUP; svc power stayon true")


def capture(path):
    open(path, "wb").write(adb("exec-out", "screencap", "-p"))
