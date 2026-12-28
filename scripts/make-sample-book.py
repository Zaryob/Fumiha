#!/usr/bin/env python3
"""Makes the sample book the guided tour leaves in the library, one small EPUB for each language.

Its text is the tour's own, from the reader's tour_strings.xml, so run this again after changing that:
    python3 scripts/make-sample-book.py
Covers are drawn by Google Chrome and turned into JPEG by sips, so it runs on a Mac. With --text the
covers in the books already made are kept, and neither is needed.
"""
import base64
import subprocess
import sys
import tempfile
import zipfile
from html import escape
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parent.parent
RESOURCES = ROOT / "reader/src/commonMain/composeResources"
OUT = RESOURCES / "files/sample"
FONT = ROOT / "core-ui/src/commonMain/composeResources/font/schibsted_grotesk.ttf"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
# The folder of each language's texts, and its title as it is broken into lines on the cover.
LANGUAGES = {
    "en": ("values", ["The Way of", "the Birds"]),
    "tr": ("values-tr", ["Göçmen", "Kuşların Yolu"]),
    "ja": ("values-ja", None),
}
# Every file in a book has this date, so the same text makes the same book.
DATE = (2026, 1, 1, 0, 0, 0)

BIRDS = [
    ("M43 82.85Q48.85 81.05 52 86Q55.15 81.05 61 82.85", 2.2), ("M61 73.55Q65.55 72.15 68 76Q70.45 72.15 75 73.55", 2),
    ("M30 94.55Q34.55 93.15 37 97Q39.45 93.15 44 94.55", 2), ("M79 66.25Q82.25 65.25 84 68Q85.75 65.25 89 66.25", 1.7),
    ("M19 105.25Q22.25 104.25 24 107Q25.75 104.25 29 105.25", 1.7),
]


def texts(folder):
    tree = ElementTree.parse(RESOURCES / folder / "tour_strings.xml").getroot()
    words = {e.get("name"): e.text for e in tree.iter("string")}
    pages = {e.get("name"): [i.text.replace("|", "") for i in e.iter("item")] for e in tree.iter("string-array")}
    return words, pages


def cover(title, author):
    lines = "".join(f'<text x="10" y="{24 + 16 * i}" font-size="15.5" font-weight="800">{escape(t)}</text>' for i, t in enumerate(title))
    birds = "".join(f'<path d="{d}" fill="none" stroke="#fff" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>' for d, w in BIRDS)
    font = base64.b64encode(FONT.read_bytes()).decode()
    page = f"""<!doctype html><meta charset="utf-8"><style>@font-face{{font-family:G;src:url(data:font/ttf;base64,{font});font-weight:400 900}}
body{{margin:0}}svg{{display:block}}text{{font-family:G,"Hiragino Sans",sans-serif;fill:#fff}}</style>
<svg width="480" height="672" viewBox="0 0 120 168"><rect width="120" height="168" fill="#0B6B75"/>
<circle cx="78" cy="104" r="33" fill="#F4B928"/><path d="M0 128Q30 116 60 128T120 126V168H0Z" fill="#084F57"/>
<path d="M0 143Q30 133 60 143T120 141V168H0Z" fill="#063D44"/>{birds}{lines}
<text x="10" y="158" font-size="7.5" font-weight="600">{escape(author)}</text></svg>"""
    with tempfile.TemporaryDirectory() as folder:
        html, png, jpg = (Path(folder) / n for n in ("cover.html", "cover.png", "cover.jpg"))
        html.write_text(page, encoding="utf-8")
        subprocess.run([CHROME, "--headless", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={folder}/profile",
                        "--window-size=480,672", f"--screenshot={png}", html.as_uri()], check=True, capture_output=True)
        subprocess.run(["sips", "-s", "format", "jpeg", "-s", "formatOptions", "75", png, "--out", jpg], check=True, capture_output=True)
        return jpg.read_bytes()


def chapter(language, title, paragraphs):
    body = "\n".join(f"<p>{escape(p, quote=False)}</p>" for p in paragraphs)
    return (f'<?xml version="1.0" encoding="utf-8"?>\n<!DOCTYPE html>\n<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="{language}" lang="{language}">\n'
            f'<head><title>{escape(title)}</title></head>\n<body>\n<h2>{escape(title)}</h2>\n{body}\n</body>\n</html>\n')


def book(language, folder, title_lines):
    words, pages = texts(folder)
    title, author = words["tour_book_title"], words["tour_book_author"]
    out = OUT / f"{language}.epub"
    if "--text" in sys.argv:
        with zipfile.ZipFile(out) as old:
            picture = old.read("OEBPS/cover.jpg")
    else:
        picture = cover(title_lines or [title], author)
    chapters = [(words["tour_chapter"], pages["tour_page_one"]), (words["tour_chapter_two"], pages["tour_page_two"])]
    names = [f"chapter-{i + 1}.xhtml" for i in range(len(chapters))]
    manifest = "".join(f'<item id="c{i}" href="{n}" media-type="application/xhtml+xml"/>' for i, n in enumerate(names))
    spine = "".join(f'<itemref idref="c{i}"/>' for i in range(len(names)))
    contents = "".join(f'<li><a href="{n}">{escape(t)}</a></li>' for n, (t, _) in zip(names, chapters))
    files = {
        "META-INF/container.xml": '<?xml version="1.0"?>\n<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">'
            '<rootfiles><rootfile full-path="OEBPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>\n',
        "OEBPS/book.opf": '<?xml version="1.0" encoding="utf-8"?>\n<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">\n'
            f'<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">fumiha-sample-{language}</dc:identifier>'
            f'<dc:title>{escape(title)}</dc:title><dc:creator>{escape(author)}</dc:creator><dc:language>{language}</dc:language>'
            '<meta property="dcterms:modified">2026-01-01T00:00:00Z</meta><meta name="cover" content="cover"/></metadata>\n'
            '<manifest><item id="cover" href="cover.jpg" media-type="image/jpeg" properties="cover-image"/>'
            f'<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>{manifest}</manifest>\n<spine>{spine}</spine>\n</package>\n',
        "OEBPS/nav.xhtml": '<?xml version="1.0" encoding="utf-8"?>\n<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">'
            f'<head><title>{escape(title)}</title></head><body><nav epub:type="toc"><ol>{contents}</ol></nav></body></html>\n',
        **{f"OEBPS/{n}": chapter(language, t, p) for n, (t, p) in zip(names, chapters)},
        "OEBPS/cover.jpg": picture,
    }
    OUT.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(out, "w") as made:
        made.writestr(zipfile.ZipInfo("mimetype", DATE), "application/epub+zip")
        for name, content in files.items():
            info = zipfile.ZipInfo(name, DATE)
            info.compress_type = zipfile.ZIP_DEFLATED
            made.writestr(info, content)
    print(f"{out.relative_to(ROOT)}: {out.stat().st_size} bytes")


for language, (folder, lines) in LANGUAGES.items():
    book(language, folder, lines)
