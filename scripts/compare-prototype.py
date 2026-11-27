#!/usr/bin/env python3
"""Build the Phase 0 visual comparison from the HTML and Android PNG sets."""
from html import escape
from pathlib import Path
import json
import sys

from PIL import Image, ImageChops, ImageDraw

repo = Path(__file__).resolve().parents[1]
output = Path(sys.argv[1]) if len(sys.argv) > 1 else repo / "app/build/reports/phase0"
fixture = repo / "data/src/main/res/raw/prototype_fixture.json"
tours = json.loads(fixture.read_text())["tours"]
sections = []
contact = Image.new("RGB", (1200, 5 * 278), "white")
entries_per_sheet = 20

for n, tour in enumerate(tours, 1):
    number = f"{n:02d}"
    ref = Image.open(output / "html" / f"{number}.png").convert("RGB")
    app = Image.open(output / "android" / f"{number}.png").convert("RGB")
    if ref.size != (1860, 2480) or app.size != ref.size:
        raise ValueError(f"Tour {number} has unexpected dimensions: {ref.size}, {app.size}")
    diff = ImageChops.difference(ref, app)
    pixels = diff.convert("L").histogram()
    pct = sum(pixels[24:]) / (ref.width * ref.height) * 100
    sections.append(f'''<section id="tour-{number}">
      <h2>{number} · {escape(tour["title"])}</h2>
      <p>Piksel farkı % {pct:.1f}</p>
      <div class="pair">
        <figure><figcaption>HTML</figcaption><a href="html/{number}.png"><img loading="lazy" src="html/{number}.png" alt="HTML {number}"></a></figure>
        <figure><figcaption>Android</figcaption><a href="android/{number}.png"><img loading="lazy" src="android/{number}.png" alt="Android {number}"></a></figure>
      </div>
    </section>''')
    slot = (n - 1) % entries_per_sheet
    x, y = (slot % 4) * 300, (slot // 4) * 278
    draw = ImageDraw.Draw(contact)
    draw.text((x + 6, y + 6), f"{number}  HTML | Android  ({pct:.1f}%)", fill="black")
    for index, original in enumerate((ref, app)):
        small = original.copy()
        small.thumbnail((142, 240))
        contact.paste(small, (x + 6 + index * 147, y + 32))
    if slot == entries_per_sheet - 1 or n == len(tours):
        contact.save(output / f"contact-{(n - 1) // entries_per_sheet + 1}.png")
        contact = Image.new("RGB", (1200, 5 * 278), "white")

left_sections = []
for n in (1, 12, 14, 15, 24, 31, 36):
    number = f"{n:02d}"
    if not all((output / f"left-{side}" / f"{number}.png").exists() for side in ("html", "android")):
        continue
    left_sections.append(f'''<section>
      <h2>Sol el · {number} · {escape(tours[n - 1]["title"])}</h2>
      <div class="pair">
        <figure><figcaption>HTML</figcaption><a href="left-html/{number}.png"><img loading="lazy" src="left-html/{number}.png" alt="Sol el HTML {number}"></a></figure>
        <figure><figcaption>Android</figcaption><a href="left-android/{number}.png"><img loading="lazy" src="left-android/{number}.png" alt="Sol el Android {number}"></a></figure>
      </div>
    </section>''')
navigation = " ".join(f'<a href="#tour-{n:02d}">{n:02d}</a>' for n in range(1, len(tours) + 1))
(output / "index.html").write_text(f'''<!doctype html>
<html lang="tr"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Fumiha · Aşama 0</title>
<style>
*{{box-sizing:border-box}}body{{font:16px system-ui;margin:24px}}nav{{display:flex;flex-wrap:wrap;gap:10px}}
section{{border-top:2px solid;padding:16px 0}}.pair{{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}}
figure{{margin:0}}figcaption{{font-weight:700;margin:0 0 8px}}img{{width:100%;height:auto;border:1px solid}}
</style>
<h1>Fumiha · Aşama 0</h1>
<p>930 × 1240 dp · API 36 · 2× PNG. Piksel farkı, parlaklığı en az 24 birim değişen alanın oranıdır.</p>
<nav>{navigation}<a href="#left-hand">Sol el</a></nav>
{"".join(sections)}
<h2 id="left-hand">Sol el modu</h2>
{"".join(left_sections)}
</html>''')
