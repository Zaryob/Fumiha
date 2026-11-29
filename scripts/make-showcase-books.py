#!/usr/bin/env python3
"""Build the public-domain books used for Fumiha's store screenshots.

Takes a folder of downloaded sources and writes ready books with new covers:

    scripts/make-showcase-books.py SOURCES OUTPUT

SOURCES holds:
  pg11.epub                                  Alice's Adventures in Wonderland (Project Gutenberg)
  se_jane-austen_pride-and-prejudice.epub    Standard Ebooks (CC0)
  se_mary-shelley_frankenstein.epub          Standard Ebooks (CC0)
  se_sun-tzu_the-art-of-war_lionel-giles.epub
  aoz/kokoro.txt, aoz/gingatetsudono_yoru.txt   Aozora Bunko, Shift_JIS
  ts_*.json                                  Ömer Seyfettin stories from Turkish Wikisource

Needs Pillow and macOS fonts (Georgia, New York, Hiragino Mincho).
"""
import io
import json
import re
import sys
import zipfile
from html import escape
from pathlib import Path
from xml.etree import ElementTree as ET

from PIL import Image, ImageDraw, ImageFilter, ImageFont

FONTS = Path("/System/Library/Fonts")
SERIF = str(FONTS / "NewYork.ttf")
SERIF_ITALIC = str(FONTS / "NewYorkItalic.ttf")
GEORGIA = str(FONTS / "Supplemental/Georgia.ttf")
MINCHO = str(FONTS / "ヒラギノ明朝 ProN.ttc")
W, H = 1200, 1800


def font(path, size, index=0, weight=None):
    face = ImageFont.truetype(path, size, index=index)
    if weight:
        try:
            face.set_variation_by_axes([weight])
        except (OSError, ValueError):
            pass
    return face


def wrap(draw, text, face, width):
    lines, line = [], ""
    for word in text.split():
        trial = f"{line} {word}".strip()
        if line and draw.textlength(trial, font=face) > width:
            lines.append(line)
            line = word
        else:
            line = trial
    return lines + [line] if line else lines


def emblem(draw, kind, cx, cy, ink, accent):
    """A simple drawn figure for each cover."""
    if kind == "rabbit-hole":
        for i in range(9):
            r = 300 - i * 32
            draw.ellipse((cx - r, cy - r * .55, cx + r, cy + r * .55), outline=ink if i % 2 else accent, width=6)
    elif kind == "letters":
        for i in range(5):
            x, y = cx - 260 + i * 34, cy - 170 + i * 26
            draw.rectangle((x, y, x + 380, y + 240), fill=(250, 246, 238), outline=ink, width=5)
            draw.line((x, y, x + 190, y + 130, x + 380, y), fill=ink, width=5)
        draw.ellipse((cx + 60, cy + 70, cx + 150, cy + 160), fill=accent)
    elif kind == "lightning":
        draw.ellipse((cx - 250, cy - 250, cx + 250, cy + 250), outline=ink, width=6)
        draw.polygon([(cx + 30, cy - 260), (cx - 90, cy + 20), (cx + 10, cy + 20), (cx - 40, cy + 260),
                      (cx + 110, cy - 40), (cx + 10, cy - 40)], fill=accent)
    elif kind == "seal":
        draw.rectangle((cx - 210, cy - 210, cx + 210, cy + 210), fill=accent)
        draw.rectangle((cx - 170, cy - 170, cx + 170, cy + 170), outline=(250, 246, 238), width=8)
        face = font(MINCHO, 210, 1)
        draw.text((cx, cy), "兵", font=face, fill=(250, 246, 238), anchor="mm")
    elif kind == "stars":
        import random
        rnd = random.Random(7)
        for _ in range(140):
            x, y = cx + rnd.uniform(-300, 300), cy + rnd.uniform(-260, 260)
            r = rnd.choice([3, 4, 6, 9])
            draw.ellipse((x - r, y - r, x + r, y + r), fill=accent if r > 6 else ink)
        draw.line((cx - 310, cy + 240, cx + 310, cy - 240), fill=accent, width=10)
    elif kind == "heart":
        draw.ellipse((cx - 230, cy - 200, cx + 10, cy + 40), fill=accent)
        draw.ellipse((cx - 10, cy - 200, cx + 230, cy + 40), fill=accent)
        draw.polygon([(cx - 222, cy - 50), (cx + 222, cy - 50), (cx, cy + 260)], fill=accent)
    elif kind == "comb":
        draw.rounded_rectangle((cx - 260, cy - 120, cx + 260, cy - 20), radius=30, fill=accent)
        for i in range(13):
            x = cx - 240 + i * 40
            draw.rectangle((x, cy - 20, x + 16, cy + 170), fill=ink)


def cover(path, title, author, kind, paper, ink, accent, vertical=False, subtitle=None):
    image = Image.new("RGB", (W, H), paper)
    draw = ImageDraw.Draw(image)
    draw.rectangle((60, 60, W - 60, H - 60), outline=ink, width=4)
    if vertical:
        face = font(MINCHO, 150, 1)
        x = W - 220
        for i, ch in enumerate(title):
            draw.text((x, 220 + i * 160), ch, font=face, fill=ink, anchor="mm")
        small = font(MINCHO, 70)
        for i, ch in enumerate(author):
            draw.text((220, 300 + i * 84), ch, font=small, fill=ink, anchor="mm")
        emblem(draw, kind, W // 2 - 90, 1380, ink, accent)
    else:
        face = font(SERIF, 112, weight=560)
        y = 230
        for line in wrap(draw, title, face, W - 260):
            draw.text((W // 2, y), line, font=face, fill=ink, anchor="mm")
            y += 132
        if subtitle:
            draw.text((W // 2, y + 10), subtitle, font=font(SERIF_ITALIC, 56), fill=ink, anchor="mm")
            y += 70
        draw.line((W // 2 - 90, y + 40, W // 2 + 90, y + 40), fill=accent, width=6)
        emblem(draw, kind, W // 2, (y + 40 + H - 260) // 2 + 20, ink, accent)
        draw.text((W // 2, H - 190), author.upper(), font=font(GEORGIA, 52), fill=ink, anchor="mm")
    buf = io.BytesIO()
    image.save(buf, "PNG", optimize=True)
    path.write_bytes(buf.getvalue())
    return buf.getvalue()


def recover(source, dest, png):
    """Copies an EPUB, pointing its cover at [png]."""
    with zipfile.ZipFile(source) as zin:
        container = ET.fromstring(zin.read("META-INF/container.xml"))
        opf_path = next(e.get("full-path") for e in container.iter() if e.tag.endswith("rootfile"))
        opf = zin.read(opf_path).decode("utf-8")
        base = opf_path.rsplit("/", 1)[0] + "/" if "/" in opf_path else ""
        # Drop the old cover-image item and point a new one at our PNG.
        opf = re.sub(r'\s*<item\b[^>]*properties="[^"]*cover-image[^"]*"[^>]*/>', "", opf)
        opf = re.sub(r'<meta name="cover"[^>]*/>', "", opf)
        opf = opf.replace("</manifest>", '<item id="fumiha-cover" href="fumiha-cover.png" media-type="image/png" properties="cover-image"/></manifest>')
        opf = opf.replace("</metadata>", '<meta name="cover" content="fumiha-cover"/></metadata>')
        with zipfile.ZipFile(dest, "w") as zout:
            zout.writestr(zipfile.ZipInfo("mimetype"), "application/epub+zip", compress_type=zipfile.ZIP_STORED)
            for item in zin.infolist():
                if item.filename == "mimetype":
                    continue
                data = opf.encode("utf-8") if item.filename == opf_path else zin.read(item.filename)
                zout.writestr(item, data, compress_type=zipfile.ZIP_DEFLATED)
            zout.writestr(base + "fumiha-cover.png", png, compress_type=zipfile.ZIP_STORED)


def make_epub(dest, title, author, lang, chapters, png, vertical=False):
    """A small EPUB 3 from [chapters], a list of (heading, [paragraph html])."""
    rtl = ' page-progression-direction="rtl"' if vertical else ""
    css = ("html{writing-mode:vertical-rl;-epub-writing-mode:vertical-rl;}" if vertical else "") + \
        "body{font-family:serif;line-height:1.75;} h1,h2{font-weight:bold;margin:1.5em 0 1em;} p{margin:0;text-indent:1em;}"
    items, spine, nav = [], [], []
    with zipfile.ZipFile(dest, "w") as z:
        z.writestr(zipfile.ZipInfo("mimetype"), "application/epub+zip", compress_type=zipfile.ZIP_STORED)
        z.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        z.writestr("OPS/style.css", css)
        z.writestr("OPS/cover.png", png)
        for i, (heading, paragraphs) in enumerate(chapters, 1):
            name = f"c{i:02d}.xhtml"
            body = f"<h2>{escape(heading)}</h2>" + "".join(f"<p>{p}</p>" for p in paragraphs)
            z.writestr("OPS/" + name, f'<?xml version="1.0" encoding="utf-8"?><html xmlns="http://www.w3.org/1999/xhtml" xml:lang="{lang}" lang="{lang}"><head><title>{escape(heading)}</title><link rel="stylesheet" href="style.css"/></head><body>{body}</body></html>')
            items.append(f'<item id="c{i}" href="{name}" media-type="application/xhtml+xml"/>')
            spine.append(f'<itemref idref="c{i}"/>')
            nav.append(f'<li><a href="{name}">{escape(heading)}</a></li>')
        z.writestr("OPS/nav.xhtml", f'<?xml version="1.0" encoding="utf-8"?><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" lang="{lang}"><head><title>{escape(title)}</title></head><body><nav epub:type="toc"><ol>{"".join(nav)}</ol></nav></body></html>')
        z.writestr("OPS/book.opf", f'''<?xml version="1.0" encoding="utf-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id" xml:lang="{lang}">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">fumiha-showcase-{dest.stem}</dc:identifier>
<dc:title>{escape(title)}</dc:title><dc:creator>{escape(author)}</dc:creator><dc:language>{lang}</dc:language>
<meta property="dcterms:modified">2026-11-29T00:00:00Z</meta><meta name="cover" content="cover"/></metadata>
<manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
<item id="css" href="style.css" media-type="text/css"/><item id="cover" href="cover.png" media-type="image/png" properties="cover-image"/>
{"".join(items)}</manifest><spine{rtl}>{"".join(spine)}</spine></package>''')


def aozora(path):
    """Chapters from an Aozora Bunko text, with its ruby kept as <ruby>."""
    text = path.read_bytes().decode("cp932", errors="replace")
    body = text.split("-------------------------------------------------------")[-1]
    body = body.split("底本：")[0]
    chapters, heading, paragraphs = [], None, []
    for raw in body.splitlines():
        line = raw.strip()
        if not line:
            continue
        mark = re.search(r"［＃「(.+?)」は(?:大|中)見出し］", line)
        line = re.sub(r"［＃.+?］", "", line).strip()
        if mark:
            if heading or paragraphs:
                chapters.append((heading or "", paragraphs))
            heading, paragraphs = mark.group(1), []
            continue
        line = escape(line)
        line = re.sub(r"｜(.+?)《(.+?)》", r"<ruby>\1<rt>\2</rt></ruby>", line)
        line = re.sub(r"([一-鿿々〆ヶ]+)《(.+?)》", r"<ruby>\1<rt>\2</rt></ruby>", line)
        paragraphs.append(line.lstrip("　"))
    chapters.append((heading or "", paragraphs))
    return [c for c in chapters if c[1]]


def wikisource(path):
    """Heading and paragraphs of a story from Turkish Wikisource wikitext."""
    text = json.loads(path.read_text())["parse"]["wikitext"]
    text = re.sub(r"\{\{[^{}]*\}\}", "", text)
    text = re.sub(r"\[\[(?:[^|\]]*\|)?([^\]]*)\]\]", r"\1", text)
    text = re.sub(r"<[^>]+>", "", text).replace("'''", "").replace("''", "")
    heading, paragraphs = None, []
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith(("[[", "{|", "|", "!", "__", "Kategori:")):
            continue
        if line.startswith("=="):
            heading = heading or line.strip("= ")
            continue
        paragraphs.append(escape(line))
    return heading or path.stem, paragraphs


def scanned_pdf(dest, title, paragraphs):
    """A PDF of page images, as a scanner would make, for the text recognition and pen shots."""
    pages, face, head = [], font(GEORGIA, 30), font(GEORGIA, 44)
    width, height, margin = 1240, 1754, 130
    words = " ".join(paragraphs).split()
    page_no = 0
    while words and page_no < 6:
        page = Image.new("L", (width, height), 246)
        draw = ImageDraw.Draw(page)
        y = margin
        if page_no == 0:
            draw.text((width // 2, y), title, font=head, fill=30, anchor="mm")
            y += 110
        while words and y < height - margin - 60:
            line = ""
            while words and draw.textlength((line + " " + words[0]).strip(), font=face) < width - 2 * margin:
                line = (line + " " + words.pop(0)).strip()
            draw.text((margin, y), line, font=face, fill=35)
            y += 50
        draw.text((width // 2, height - 80), str(page_no + 1), font=face, fill=60, anchor="mm")
        page = page.rotate(0.35, resample=Image.BICUBIC, fillcolor=246).filter(ImageFilter.GaussianBlur(0.6))
        pages.append(page.convert("RGB"))
        page_no += 1
    pages[0].save(dest, "PDF", resolution=150, save_all=True, append_images=pages[1:])


def epub_paragraphs(path, limit=60):
    """Plain paragraphs from the first chapters of an EPUB."""
    out = []
    with zipfile.ZipFile(path) as z:
        for name in sorted(n for n in z.namelist() if n.endswith(".xhtml") and "chapter" in n):
            html = z.read(name).decode("utf-8")
            for p in re.findall(r"<p[^>]*>(.*?)</p>", html, re.S):
                text = re.sub(r"<[^>]+>", "", p).strip()
                if len(text) > 40:
                    out.append(re.sub(r"\s+", " ", text))
            if len(out) >= limit:
                break
    return out[:limit]


def main(sources, output):
    sources, output = Path(sources), Path(output)
    covers = output / "covers"
    covers.mkdir(parents=True, exist_ok=True)
    paper = (246, 242, 233)
    books = [
        ("pg11.epub", "Alice's Adventures in Wonderland", "Lewis Carroll", "rabbit-hole", (31, 43, 64), (198, 92, 62)),
        ("se_jane-austen_pride-and-prejudice.epub", "Pride and Prejudice", "Jane Austen", "letters", (52, 35, 44), (176, 64, 86)),
        ("se_mary-shelley_frankenstein.epub", "Frankenstein", "Mary Shelley", "lightning", (24, 33, 30), (92, 140, 104)),
        ("se_sun-tzu_the-art-of-war_lionel-giles.epub", "The Art of War", "Sun Tzu", "seal", (30, 29, 27), (170, 46, 40)),
    ]
    for name, title, author, kind, ink, accent in books:
        png = cover(covers / f"{Path(name).stem}.png", title, author, kind, paper, ink, accent)
        recover(sources / name, output / f"{title}.epub", png)

    for file, title, author, kind, accent in [
        ("kokoro.txt", "こころ", "夏目漱石", "heart", (166, 52, 58)),
        ("gingatetsudono_yoru.txt", "銀河鉄道の夜", "宮沢賢治", "stars", (58, 92, 150)),
    ]:
        png = cover(covers / f"{Path(file).stem}.png", title, author, kind, paper, (28, 28, 34), accent, vertical=True)
        make_epub(output / f"{title}.epub", title, author, "ja", aozora(sources / "aoz" / file), png, vertical=True)

    stories = [wikisource(p) for p in sorted(sources.glob("ts_*.json")) + [sources / "kasagi.json"] if p.exists()]
    stories.sort(key=lambda s: s[0] != "Kaşağı")
    title = "Kaşağı ve Başka Hikâyeler"
    png = cover(covers / "kasagi.png", "Kaşağı", "Ömer Seyfettin", "comb", paper, (40, 34, 28), (150, 98, 42),
                subtitle="ve başka hikâyeler")
    make_epub(output / f"{title}.epub", title, "Ömer Seyfettin", "tr", stories, png)

    scanned_pdf(output / "The Art of War (scan).pdf", "THE ART OF WAR",
                epub_paragraphs(sources / "se_sun-tzu_the-art-of-war_lionel-giles.epub"))
    for book in sorted(output.glob("*.*")):
        print(f"{book.stat().st_size // 1024:6d} KB  {book.name}")


if __name__ == "__main__":
    main(*sys.argv[1:3])
