#!/usr/bin/env python3
"""Generate original, synthetic EPUB and PDF files for the Android UI tests."""
import io
import sys
from html import escape
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile

from PIL import Image, ImageDraw, ImageFont

PALETTES = [
    ("#e9b871", "#263b34"), ("#d5ddcc", "#254c41"), ("#dfcec2", "#6a3533"),
    ("#a5b6bf", "#162f3c"), ("#ded1a9", "#453b29"), ("#e4e0d5", "#344f5a"),
]


def rgb(color):
    return " ".join(f"{int(color[i:i + 2], 16) / 255:.3f}" for i in (1, 3, 5))


def wrap(title, width=18):
    words = title.split()
    lines = [""]
    for word in words:
        if lines[-1] and len(lines[-1]) + len(word) >= width:
            lines.append(word)
        else:
            lines[-1] = " ".join(filter(None, (lines[-1], word)))
    return lines


def make_pdf(path, title, author, index):
    paper, ink = map(rgb, PALETTES[index % len(PALETTES)])
    commands = [
        f"{paper} rg 0 0 300 420 re f",
        f"{ink} RG 1.5 w 20 20 260 380 re S 32 325 m 268 325 l S",
    ]
    for j in range(5):
        x, y = 35 + j * 26, 56 + j * 14
        commands.append(f"{x} {y} 125 85 re S")

    def label(text, x, y, size, face="F1"):
        safe = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
        commands.append(f"BT /{face} {size} Tf {ink} rg {x} {y} Td ({safe}) Tj ET")

    label("FUMIHA PRESS", 35, 347, 12, "F2")
    for row, line in enumerate(wrap(title)[:5]):
        label(line, 35, 290 - row * 32, 29)
    label(author, 35, 32, 11, "F2")
    stream = "\n".join(commands).encode()
    objects = [
        b"<< /Type /Catalog /Pages 2 0 R >>",
        b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 420] /Contents 4 0 R "
        b"/Resources << /Font << /F1 5 0 R /F2 6 0 R >> >> >>",
        b"<< /Length %d >>\nstream\n" % len(stream) + stream + b"\nendstream",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Times-Roman >>",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    ]
    pdf = bytearray(b"%PDF-1.4\n")
    offsets = [0]
    for index, obj in enumerate(objects, start=1):
        offsets.append(len(pdf))
        pdf.extend(b"%d 0 obj\n" % index + obj + b"\nendobj\n")
    xref = len(pdf)
    pdf.extend(b"xref\n0 %d\n0000000000 65535 f \n" % len(offsets))
    for offset in offsets[1:]:
        pdf.extend(b"%010d 00000 n \n" % offset)
    pdf.extend(b"trailer << /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(offsets), xref))
    path.write_bytes(pdf)


def make_epub(path, title, author, index, cover_mode="raster"):
    paper, ink = PALETTES[index % len(PALETTES)]
    image = Image.new("RGB", (300, 420), paper)
    art = ImageDraw.Draw(image)
    font = ImageFont.load_default(size=36)
    small = ImageFont.load_default(size=14)
    art.rectangle((19, 19, 280, 400), outline=ink, width=2)
    art.text((35, 37), "FUMIHA PRESS", font=small, fill=ink)
    art.line((33, 64, 267, 64), fill=ink, width=2)
    for n, line in enumerate(wrap(title, 15)):
        art.text((33, 80 + n * 37), line, font=font, fill=ink)
    for n in range(8):
        x, y = 30 + 14 * n, 226 + n * 6
        art.arc((x, y, x + 140, y + 90), 20, 340, fill=ink, width=2)
    art.text((33, 370), author, font=small, fill=ink)
    cover = io.BytesIO()
    image.save(cover, "PNG")
    title, author = escape(title), escape(author)
    version = "2.0" if cover_mode in {"legacy", "guide"} else "3.0"
    legacy_meta = '<meta name="cover" content="cover"/>' if cover_mode == "legacy" else ""
    cover_attribute = ' properties="cover-image"' if cover_mode == "raster" else ""
    additional_item = ""
    guide = ""
    markup = ""
    markup_path = ""
    if cover_mode == "guide":
        markup_path = "text/cover.xhtml"
        additional_item = f'<item id="cover-page" href="{markup_path}" media-type="application/xhtml+xml"/>'
        guide = f'<guide><reference type="cover" href="{markup_path}#art"/></guide>'
        markup = ('<html xmlns="http://www.w3.org/1999/xhtml"><head><title>Cover</title></head>'
                  '<body id="art"><img src="missing.png" alt=""/>'
                  '<img src="../art/cover%20image.png" alt="Cover"/></body></html>')
    elif cover_mode == "svg":
        markup_path = "text/jacket.svg"
        additional_item = f'<item id="jacket" href="{markup_path}" media-type="image/svg+xml" properties="cover-image"/>'
        markup = ('<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" '
                  'viewBox="0 0 300 420"><image width="300" height="420" '
                  'xlink:href="../art/cover%20image.png"/></svg>')
    container = ('<?xml version="1.0"?><container version="1.0" '
                 'xmlns="urn:oasis:names:tc:opendocument:xmlns:container">'
                 '<rootfiles><rootfile full-path="OPS/book.opf" '
                 'media-type="application/oebps-package+xml"/></rootfiles></container>')
    opf = f"""<?xml version="1.0"?>
    <package xmlns="http://www.idpf.org/2007/opf" version="{version}" unique-identifier="id">
      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>{title}</dc:title>
        <dc:creator>{author}</dc:creator><dc:language>en</dc:language><dc:identifier id="id">urn:fumiha:{index}</dc:identifier>
        {legacy_meta}<meta property="dcterms:modified">2026-01-01T00:00:00Z</meta>
      </metadata><manifest><item id="cover" href="art/cover%20image.png" media-type="image/png"{cover_attribute}/>
        <item id="nav" href="nav.xhtml" properties="nav" media-type="application/xhtml+xml"/>
        <item id="chapter" href="page.xhtml" media-type="application/xhtml+xml"/>
        {additional_item}
      </manifest><spine><itemref idref="chapter"/></spine>{guide}
    </package>"""
    with ZipFile(path, "w", ZIP_DEFLATED) as zipfile:
        zipfile.writestr("mimetype", "application/epub+zip", compress_type=ZIP_STORED)
        zipfile.writestr("META-INF/container.xml", container)
        zipfile.writestr("OPS/book.opf", opf)
        zipfile.writestr("OPS/art/cover image.png", cover.getvalue())
        if markup:
            zipfile.writestr(f"OPS/{markup_path}", markup)
        zipfile.writestr("OPS/page.xhtml", f'<html xmlns="http://www.w3.org/1999/xhtml"><head><title>{title}</title></head><body><h1>{title}</h1><p>A synthetic Fumiha test document.</p></body></html>')
        zipfile.writestr("OPS/nav.xhtml", f'<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>Contents</title></head><body><nav epub:type="toc"><ol><li><a href="page.xhtml">{title}</a></li></ol></nav></body></html>')


def main(destination):
    small = destination / "FumihaFixtures"
    nested = small / "Field notes"
    large = destination / "FumihaLarge"
    nested.mkdir(parents=True, exist_ok=True)
    large.mkdir(parents=True, exist_ok=True)
    make_pdf(small / "A Field Guide to Rain.pdf", "A Field Guide to Rain", "Nora Vale", 0)
    make_epub(small / "evening-atlas.epub", "An Evening Atlas", "Lina Stone", 3)
    make_pdf(small / "Botany of Quiet Places.pdf", "Botany of Quiet Places", "Mira Chen", 1)
    make_epub(nested / "coastal-notes.epub", "Coastal Notes", "Iris Calder", 2, cover_mode="guide")
    make_pdf(nested / "Edges of the Tidal Basin.pdf", "Edges of the Tidal Basin", "Mira Chen", 5)
    make_epub(small / "garland.epub", "Garland of Moss", "Lina Stone", 1, cover_mode="legacy")
    make_pdf(small / "Maps for Small Journeys.pdf", "Maps for Small Journeys", "Iris Calder", 4)
    make_epub(nested / "under-a-low-sky.epub", "Under a Low Sky", "Nora Vale", 4, cover_mode="svg")
    long_title = "Wide Margins and a Very Long Filename for Testing How Titles Wrap and Truncate in a Crowded Book Catalog"
    make_pdf(small / (long_title + ".pdf"), long_title, "Mira Chen", 2)
    (small / "ignore.txt").write_text("Unsupported test document", encoding="utf-8")
    for index in range(1, 57):
        title = f"Working Papers {index:02d}"
        make_pdf(large / (title + ".pdf"), title, "Fumiha Press", index)


if __name__ == "__main__":
    main(Path(sys.argv[1]))
