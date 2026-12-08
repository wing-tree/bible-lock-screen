#!/usr/bin/env python3
"""찍은 화면(capture.py)에 문구를 얹어 Play 스크린샷(1080x1920)을 만든다.

    swiftc -O tools/screenshots/caption.swift -o /tmp/caption
    python3 tools/screenshots/compose.py <raw 폴더> <caption 실행 파일>

결과는 fastlane/metadata/android/<언어>/images/phoneScreenshots/<n>_<언어>.png (예전 것은 지운다).
"""
import glob
import os
import subprocess
import sys
import tempfile

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
META = os.path.join(ROOT, "fastlane", "metadata", "android")
W, H = 1080, 1920
TOP, BOTTOM = (12, 22, 54), (31, 58, 115)

# 스토어 언어 → 찍은 화면 묶음
SOURCE = {"en-US": "en", "ko-KR": "ko", "de-DE": "de", "fr-FR": "fr", "ja-JP": "ja", "zh-TW": "zh", "zh-CN": "zh",
          "es-ES": "es", "es-419": "es", "pt-BR": "pt", "pt-PT": "pt", "ru-RU": "ru", "it-IT": "it", "nl-NL": "nl",
          "vi": "vi", "ar": "ar"}

# 컷: 1 잠금화면, 2 내 사진 배경, 3 대역·형광펜, 4 이미지 공유, 5 책 목록, 6 즐겨찾기, 7 다크 모드
CAPTIONS = {
    "en-US": [
        ("God's Word, every time you turn on your phone", "A verse greets you on the lock screen"),
        ("Your photo, your verse", "Pick any photo for the lock screen"),
        ("Read two translations side by side", "16 translations in 13 languages, with highlights"),
        ("Share the Word as an image", "Turn any verse into a beautiful card"),
        ("Find any book in seconds", "Search books, pick chapters fast"),
        ("Keep the verses you love", "Your favorites, always one tap away"),
        ("Easy on the eyes at night", "Dark mode for quiet evening reading"),
    ],
    "ko-KR": [
        ("휴대폰을 켤 때마다 하나님의 말씀", "잠금화면에서 만나는 오늘의 한 구절"),
        ("내 사진 위에 말씀 한 구절", "좋아하는 사진을 잠금화면 배경으로"),
        ("두 번역본을 나란히", "13개 언어 16가지 번역본, 6색 형광펜"),
        ("말씀을 이미지로 나누세요", "구절을 예쁜 말씀 카드로"),
        ("원하는 책을 바로", "초성·약어로 책 이름 검색"),
        ("마음에 남은 말씀을 간직하세요", "즐겨찾기로 언제든 다시"),
        ("밤에도 눈이 편안하게", "조용한 저녁을 위한 다크 모드"),
    ],
    "de-DE": [
        ("Gottes Wort bei jedem Blick aufs Handy", "Ein Vers begrüßt dich auf dem Sperrbildschirm"),
        ("Dein Foto, dein Vers", "Wähle ein eigenes Foto als Hintergrund"),
        ("Zwei Übersetzungen nebeneinander", "16 Übersetzungen in 13 Sprachen, mit Markierungen"),
        ("Teile Gottes Wort als Bild", "Mach aus einem Vers eine schöne Karte"),
        ("Jedes Buch in Sekunden", "Bücher suchen, Kapitel schnell wählen"),
        ("Bewahre deine Lieblingsverse", "Deine Favoriten, immer griffbereit"),
        ("Angenehm lesen bei Nacht", "Dunkelmodus für ruhige Abende"),
    ],
    "fr-FR": [
        ("La Parole de Dieu à chaque regard sur votre téléphone", "Un verset vous accueille sur l'écran de verrouillage"),
        ("Votre photo, votre verset", "Choisissez une photo pour l'écran de verrouillage"),
        ("Deux traductions côte à côte", "16 traductions en 13 langues, avec surlignage"),
        ("Partagez la Parole en image", "Faites d'un verset une belle carte"),
        ("Trouvez un livre en quelques secondes", "Recherchez un livre, choisissez le chapitre"),
        ("Gardez les versets que vous aimez", "Vos favoris, toujours à portée de main"),
        ("Doux pour les yeux la nuit", "Mode sombre pour les soirées calmes"),
    ],
    "ja-JP": [
        ("スマホをつけるたびに、みことばを", "ロック画面で聖書の一節に出会う"),
        ("好きな写真に、みことばを", "ロック画面の背景を自分の写真に"),
        ("口語訳と英語を並べて", "13言語・16の訳、6色のマーカー"),
        ("みことばを画像で分かち合う", "一節を美しいカードに"),
        ("読みたい書をすぐに", "書名を検索して章をすばやく選ぶ"),
        ("心に残ったみことばを保存", "お気に入りでいつでも読み返せる"),
        ("夜も目にやさしく", "静かな夜のためのダークモード"),
    ],
    "zh-TW": [
        ("每次打開手機，都遇見神的話", "在鎖定畫面讀一節經文"),
        ("在你的照片上讀經", "選擇喜歡的照片作為鎖定畫面背景"),
        ("和合本與英文並排對照", "13 種語言、16 個譯本，六色螢光筆"),
        ("把經文做成圖片分享", "將經文變成精美的卡片"),
        ("快速找到書卷", "搜尋書卷，快速選章"),
        ("收藏感動你的經文", "隨時打開我的收藏"),
        ("夜晚閱讀不傷眼", "安靜夜晚的深色模式"),
    ],
    "zh-CN": [
        ("每次打开手机，都遇见神的话", "在锁屏上读一节经文"),
        ("在你的照片上读经", "选择喜欢的照片作为锁屏背景"),
        ("和合本与英文并排对照", "13 种语言、16 个译本，六色荧光笔"),
        ("把经文做成图片分享", "将经文变成精美的卡片"),
        ("快速找到书卷", "搜索书卷，快速选章"),
        ("收藏感动你的经文", "随时打开我的收藏"),
        ("夜晚阅读不伤眼", "安静夜晚的深色模式"),
    ],
    "es-ES": [
        ("La Palabra de Dios cada vez que enciendes tu teléfono", "Un versículo te recibe en la pantalla de bloqueo"),
        ("Tu foto, tu versículo", "Elige una foto para la pantalla de bloqueo"),
        ("Reina-Valera e inglés lado a lado", "16 traducciones en 13 idiomas, con resaltado"),
        ("Comparte la Palabra como imagen", "Convierte un versículo en una bonita tarjeta"),
        ("Encuentra cualquier libro al instante", "Busca libros y elige capítulos rápido"),
        ("Guarda los versículos que amas", "Tus favoritos, siempre a mano"),
        ("Descansa la vista de noche", "Modo oscuro para leer con calma"),
    ],
    "pt-BR": [
        ("A Palavra de Deus toda vez que você liga o celular", "Um versículo te recebe na tela de bloqueio"),
        ("Sua foto, seu versículo", "Escolha uma foto para a tela de bloqueio"),
        ("Almeida e inglês lado a lado", "16 traduções em 13 idiomas, com destaques"),
        ("Compartilhe a Palavra como imagem", "Transforme um versículo em um lindo cartão"),
        ("Encontre qualquer livro na hora", "Busque livros e escolha capítulos rápido"),
        ("Guarde os versículos que você ama", "Seus favoritos sempre à mão"),
        ("Leitura confortável à noite", "Modo escuro para noites tranquilas"),
    ],
    "pt-PT": [
        ("A Palavra de Deus sempre que liga o telemóvel", "Um versículo recebe-o no ecrã de bloqueio"),
        ("A sua foto, o seu versículo", "Escolha uma foto para o ecrã de bloqueio"),
        ("Almeida e inglês lado a lado", "16 traduções em 13 línguas, com destaques"),
        ("Partilhe a Palavra como imagem", "Transforme um versículo num belo cartão"),
        ("Encontre qualquer livro num instante", "Pesquise livros e escolha capítulos depressa"),
        ("Guarde os versículos que ama", "Os seus favoritos sempre à mão"),
        ("Leitura confortável à noite", "Modo escuro para noites tranquilas"),
    ],
    "ru-RU": [
        ("Слово Божье каждый раз, когда вы берёте телефон", "Стих встречает вас на экране блокировки"),
        ("Ваше фото, ваш стих", "Выберите фото для экрана блокировки"),
        ("Синодальный и английский рядом", "16 переводов на 13 языках, выделение цветом"),
        ("Делитесь Словом в виде картинки", "Превратите стих в красивую открытку"),
        ("Любая книга за секунды", "Поиск книг и быстрый выбор главы"),
        ("Сохраняйте любимые стихи", "Избранное всегда под рукой"),
        ("Бережно для глаз ночью", "Тёмная тема для спокойного вечера"),
    ],
    "it-IT": [
        ("La Parola di Dio ogni volta che accendi il telefono", "Un versetto ti accoglie sulla schermata di blocco"),
        ("La tua foto, il tuo versetto", "Scegli una foto per la schermata di blocco"),
        ("Riveduta e inglese affiancati", "16 traduzioni in 13 lingue, con evidenziatore"),
        ("Condividi la Parola come immagine", "Trasforma un versetto in una bella card"),
        ("Trova qualsiasi libro in un attimo", "Cerca i libri e scegli il capitolo"),
        ("Conserva i versetti che ami", "I tuoi preferiti, sempre a portata di mano"),
        ("Riposante per gli occhi di sera", "Modalità scura per serate tranquille"),
    ],
    "nl-NL": [
        ("Gods Woord, elke keer dat je je telefoon pakt", "Een tekst begroet je op het vergrendelscherm"),
        ("Jouw foto, jouw tekst", "Kies een foto voor je vergrendelscherm"),
        ("Statenvertaling en Engels naast elkaar", "16 vertalingen in 13 talen, met markeringen"),
        ("Deel Gods Woord als afbeelding", "Maak van een tekst een mooie kaart"),
        ("Elk boek in een paar seconden", "Zoek boeken en kies snel een hoofdstuk"),
        ("Bewaar de teksten die je liefhebt", "Je favorieten altijd bij de hand"),
        ("Rustig voor je ogen in de avond", "Donkere modus voor stille avonden"),
    ],
    "vi": [
        ("Lời Chúa mỗi lần bạn mở điện thoại", "Một câu Kinh Thánh chào bạn trên màn hình khóa"),
        ("Ảnh của bạn, câu Kinh Thánh của bạn", "Chọn ảnh làm nền màn hình khóa"),
        ("Kinh Thánh Việt - Anh song song", "16 bản dịch, 13 ngôn ngữ, tô sáng 6 màu"),
        ("Chia sẻ Lời Chúa bằng hình ảnh", "Biến câu Kinh Thánh thành tấm thiệp đẹp"),
        ("Tìm sách thật nhanh", "Tìm tên sách và chọn chương nhanh chóng"),
        ("Lưu những câu bạn yêu thích", "Mục yêu thích luôn trong tầm tay"),
        ("Dịu mắt khi đọc ban đêm", "Chế độ tối cho buổi tối yên tĩnh"),
    ],
    "ar": [
        ("كلمة الله في كل مرة تفتح فيها هاتفك", "آية ترحب بك على شاشة القفل"),
        ("صورتك وآيتك", "اختر صورة لخلفية شاشة القفل"),
        ("فاندايك والإنجليزية جنبًا إلى جنب", "16 ترجمة بـ 13 لغة مع التظليل"),
        ("شارك الكلمة كصورة", "حوّل الآية إلى بطاقة جميلة"),
        ("اعثر على أي سفر في ثوانٍ", "ابحث عن الأسفار واختر الأصحاح بسرعة"),
        ("احتفظ بالآيات التي تحبها", "مفضلتك دائمًا في متناول يدك"),
        ("مريح للعين ليلًا", "الوضع الداكن لأمسيات هادئة"),
    ],
}

# 중남미 스페인어는 스페인 문구를 같이 쓴다(지역 낱말 없음).
CAPTIONS["es-419"] = CAPTIONS["es-ES"]


def background():
    img = Image.new("RGB", (W, H))
    px = img.load()
    for y in range(H):
        t = y / H
        c = tuple(int(TOP[i] + (BOTTOM[i] - TOP[i]) * t) for i in range(3))
        for x in range(W):
            px[x, y] = c
    return img


def rounded(img, radius):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, img.width - 1, img.height - 1), radius, fill=255)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def shadow(canvas, box, radius, blur=36, alpha=150):
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).rounded_rectangle(box, radius, fill=(0, 0, 0, alpha))
    canvas.alpha_composite(layer.filter(ImageFilter.GaussianBlur(blur)))


def caption(renderer, title, subtitle):
    return caption_with(renderer, title, subtitle, 960)


def caption_with(renderer, title, subtitle, width, align="center", title_size=66, subtitle_size=38):
    with tempfile.NamedTemporaryFile(suffix=".png", delete=False) as f:
        path = f.name
    subprocess.run([renderer, path, str(width), title, subtitle, align, str(title_size), str(subtitle_size)], check=True)
    img = Image.open(path).convert("RGBA")
    os.unlink(path)
    return img


def compose(raw, renderer, locale, n, title, subtitle):
    canvas = background().convert("RGBA")
    cap = caption(renderer, title, subtitle)
    canvas.alpha_composite(cap, ((W - cap.width) // 2, 96))
    top = 96 + cap.height + 56
    src = Image.open(raw).convert("RGB")

    if n == 4:  # 공유 카드는 카드 그대로 보여 준다
        width = 880
        card = src.resize((width, round(src.height * width / src.width)), Image.LANCZOS)
        y = top + max(0, (H - top - card.height) // 2 - 40)
        x = (W - width) // 2
        shadow(canvas, (x, y + 12, x + width, y + card.height + 12), 36)
        canvas.alpha_composite(rounded(card, 36), (x, y))
    else:  # 폰 화면: 테두리를 두르고 아래로는 잘리게 둔다
        width = 780
        screen = src.resize((width, round(src.height * width / src.width)), Image.LANCZOS)
        bezel = 16
        x = (W - width) // 2
        frame_box = (x - bezel, top - bezel, x + width + bezel, top + screen.height + bezel)
        shadow(canvas, (frame_box[0], frame_box[1] + 14, frame_box[2], frame_box[3] + 14), 70)
        frame = Image.new("RGBA", (frame_box[2] - frame_box[0], frame_box[3] - frame_box[1]), (0, 0, 0, 0))
        ImageDraw.Draw(frame).rounded_rectangle((0, 0, frame.width - 1, frame.height - 1), 70, fill=(14, 16, 22, 255))
        canvas.alpha_composite(frame, frame_box[:2])
        canvas.alpha_composite(rounded(screen, 56), (x, top))

    return canvas.convert("RGB")


if __name__ == "__main__":
    raw_dir, renderer = sys.argv[1], sys.argv[2]
    only = sys.argv[3:]
    for locale, source in SOURCE.items():
        if only and locale not in only:
            continue
        raws = [os.path.join(raw_dir, f"{source}_{n}.png") for n in range(1, 8)]
        missing = [r for r in raws if not os.path.exists(r)]
        if missing:
            print(locale, "찍은 화면이 없음:", ", ".join(os.path.basename(m) for m in missing))
            continue
        folder = os.path.join(META, locale, "images", "phoneScreenshots")
        os.makedirs(folder, exist_ok=True)
        for old in glob.glob(os.path.join(folder, "*.png")):
            os.remove(old)
        for n, (raw, (title, subtitle)) in enumerate(zip(raws, CAPTIONS[locale]), 1):
            compose(raw, renderer, locale, n, title, subtitle).save(os.path.join(folder, f"{n}_{locale}.png"), optimize=True)
        print(locale, "7장")
