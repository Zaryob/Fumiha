#!/usr/bin/env python3
"""Write the open-source notices shown under Settings → About.

Reads the app's release runtime classpath from Gradle, takes each library's licence from its
Maven POM (following parent POMs), copies any NOTICE file the library ships, and appends the
full licence texts. Run it after changing dependencies:

    scripts/generate-licenses.py
"""
import os, re, subprocess, sys, zipfile, io
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE = Path.home() / ".gradle/caches/modules-2/files-2.1"
OUT = ROOT / "app/src/main/assets/licenses"

# Libraries whose POM names no licence, checked against each project's own repository.
OVERRIDES = {
    "com.tencent:mmkv": "BSD-3-Clause",
    "com.squareup.okhttp3:okhttp": "Apache-2.0",
    "com.squareup.okhttp3:logging-interceptor": "Apache-2.0",
    "com.squareup.okio:okio": "Apache-2.0",
    "com.squareup.okio:okio-jvm": "Apache-2.0",
    "com.squareup.retrofit2:retrofit": "Apache-2.0",
    "com.jakewharton.hugo.fix:hugo-annotations": "Apache-2.0",
    "com.mcxiaoke.koi:core": "Apache-2.0",
    "org.lsposed.hiddenapibypass:hiddenapibypass": "Apache-2.0",
    "org.javassist:javassist": "Apache-2.0",
    "de.ruedigermoeller:fst": "Apache-2.0",
    # Onyx's repackaging of Apache Commons IO 2.5.
    "com.onyx.android.sdk:onyxsdk-commons-io": "Apache-2.0",
    # The pen SDK's native part; its POM names no licence, the rest of the Onyx SDK is BSD-3.
    "com.onyx.android.sdk:onyxsdk-pennative": "BSD-3-Clause",
}

# Copyright holders for BSD libraries whose POM names no organisation.
HOLDERS = {
    "com.onyx.android.sdk": "Onyx International Inc.",
    "com.tencent": "THL A29 Limited, a Tencent company",
    "org.readium.kotlin-toolkit": "Readium Foundation",
}

CANON = [
    (r"apache", "Apache-2.0"),
    (r"0bsd|zero.clause", "0BSD"),
    (r"bsd.?3|bsd 3|new bsd|bsd-3", "BSD-3-Clause"),
    (r"bsd", "BSD-3-Clause"),
    (r"\bmit\b", "MIT"),
    (r"ml kit terms", "ML Kit Terms of Service"),
    (r"android software development kit|android sdk", "Android Software Development Kit License"),
    (r"eclipse public", "EPL-1.0"),
    (r"public domain|0bsd|cc0", "Public domain"),
]


def canon(name):
    low = name.lower()
    for pattern, value in CANON:
        if re.search(pattern, low):
            return value
    return name.strip()


def resolved():
    out = subprocess.run(
        ["./gradlew", "-q", ":app:dependencies", "--configuration", "releaseRuntimeClasspath"],
        cwd=ROOT, capture_output=True, text=True, check=True).stdout
    coords = set()
    for line in out.splitlines():
        m = re.search(r"--- ([\w.\-]+):([\w.\-]+):(\S+)(?: -> (\S+))?", line)
        if not m or line.strip().endswith("(c)") or "project :" in line:
            continue
        version = m.group(4) or m.group(3)
        if ":" in version:  # relocated module: group:artifact:version
            g, a, version = version.split(":")
            coords.add((g, a, version))
        else:
            coords.add((m.group(1), m.group(2), version))
    return sorted(coords)


def find(group, artifact, version, suffix):
    base = CACHE / group / artifact / version
    hits = sorted(base.glob(f"*/{artifact}-{version}{suffix}")) if base.exists() else []
    return hits[0] if hits else None


def strip_ns(tree):
    for el in tree.iter():
        el.tag = el.tag.split("}")[-1]
    return tree


def pom_info(group, artifact, version, depth=0):
    pom = find(group, artifact, version, ".pom")
    if not pom or depth > 5:
        return None, [], None
    root = strip_ns(ET.parse(pom).getroot())
    name = root.findtext("name") or None
    licences = [l.findtext("name") or l.findtext("url") or "" for l in root.findall("licenses/license")]
    org = root.findtext("organization/name")
    if not licences or not org:
        parent = root.find("parent")
        if parent is not None:
            _, plic, porg = pom_info(parent.findtext("groupId"), parent.findtext("artifactId"),
                                     parent.findtext("version"), depth + 1)
            licences = licences or plic
            org = org or porg
    return name, licences, org


def notice(group, artifact, version):
    jar = find(group, artifact, version, ".jar")
    aar = find(group, artifact, version, ".aar")
    try:
        if aar:
            with zipfile.ZipFile(aar) as z:
                if "classes.jar" not in z.namelist():
                    return None
                jar_bytes = z.read("classes.jar")
            z = zipfile.ZipFile(io.BytesIO(jar_bytes))
        elif jar:
            z = zipfile.ZipFile(jar)
        else:
            return None
        names = [n for n in z.namelist() if re.match(r"META-INF/NOTICE(\.txt|\.md)?$", n, re.I)]
        return z.read(names[0]).decode("utf-8", "replace").strip() if names else None
    except zipfile.BadZipFile:
        return None


def apache_text():
    for jar in CACHE.glob("commons-io/commons-io/*/*/commons-io-*.jar"):
        with zipfile.ZipFile(jar) as z:
            if "META-INF/LICENSE.txt" in z.namelist():
                return z.read("META-INF/LICENSE.txt").decode().strip()
    sys.exit("Apache License text not found in the Gradle cache")


BSD3 = """Redistribution and use in source and binary forms, with or without modification, are permitted
provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this list of conditions
   and the following disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice, this list of
   conditions and the following disclaimer in the documentation and/or other materials provided
   with the distribution.
3. Neither the name of the copyright holder nor the names of its contributors may be used to
   endorse or promote products derived from this software without specific prior written
   permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR
IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND
FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR
CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER
IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT
OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE."""

MIT = """Permission is hereby granted, free of charge, to any person obtaining a copy of this software
and associated documentation files (the "Software"), to deal in the Software without restriction,
including without limitation the rights to use, copy, modify, merge, publish, distribute,
sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or
substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT
NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT
OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE."""

LINKED = {
    "ML Kit Terms of Service": "https://developers.google.com/ml-kit/terms",
    "Android Software Development Kit License": "https://developer.android.com/studio/terms",
}


def main():
    rows, notices, unknown = [], [], []
    for g, a, v in resolved():
        key = f"{g}:{a}"
        name, licences, org = pom_info(g, a, v)
        found = [canon(l) for l in licences if l]
        lic = OVERRIDES.get(key) or (found[0] if found else None)
        if not lic:
            unknown.append(f"{key}:{v}")
            continue
        rows.append((lic, f"{key}:{v}", org or HOLDERS.get(g)))
        text = notice(g, a, v)
        if text and text not in [n for _, n in notices]:
            notices.append((f"{key}:{v}", text))
    if unknown:
        sys.exit("No licence found for:\n  " + "\n  ".join(unknown) + "\nAdd them to OVERRIDES.")

    out = ["Fumiha bundles the following libraries. Each is listed with the licence it is used under.", ""]
    for lic in sorted({r[0] for r in rows}):
        out += ["=" * 72, lic, "=" * 72]
        for _, coord, org in sorted(r for r in rows if r[0] == lic):
            out.append(f"{coord}" + (f"  ({org})" if org else ""))
        out.append("")
    readium = ROOT / "scripts/licenses/readium.txt"
    if notices:
        out += ["=" * 72, "NOTICE files", "=" * 72, ""]
        for coord, text in notices:
            out += [f"--- {coord}", text, ""]
    out += ["=" * 72, "Licence texts", "=" * 72, ""]
    out += ["--- Apache License 2.0", apache_text(), ""]
    out += ["--- BSD 3-Clause License (Readium)", readium.read_text().strip() if readium.exists() else BSD3, ""]
    out += ["--- BSD 3-Clause License (other libraries, with the copyright holders named above)", BSD3, ""]
    out += ["--- MIT License (with the copyright holders named above)", MIT, ""]
    for lic, url in LINKED.items():
        if any(r[0] == lic for r in rows):
            out += [f"--- {lic}", url, ""]
    if any("pdfiumandroid" in str(r) for r in rows):
        # Packed inside io.legere:pdfiumandroid, whose own licence does not speak for it.
        out += ["--- PDFium (within io.legere:pdfiumandroid)", "Copyright 2014 PDFium Authors. BSD 3-Clause License, as above.", ""]
    # Not a library of the build: the app fetches it when the reader asks for it.
    out += ["--- Supertonic 3 (natural voices, downloaded only when the reader asks for them)",
            "Copyright (c) Supertone Inc. Model: OpenRAIL-M licence, with its use restrictions. Reference code: MIT License.",
            "https://huggingface.co/Supertone/supertonic-3", ""]
    # Not a library either: the words of a dictionary, turned by scripts/TurkishWords.java into dictionaries/tr.dawg.
    out += ["--- hunspell-tr (Turkish words, used to read scanned Turkish pages)",
            "Copyright (c) Turkish Data Depository (Ali Safaya, Arda Göktoğan, Deniz Yuret, Emirhan Kurtuluş, Taner Sezer).",
            "Mozilla Public License 2.0, as follows. Source: https://github.com/tdd-ai/hunspell-tr, commit 7302eca5f3652fe7ae3d3ec06c44697c97342b4e",
            "",
            (ROOT / "scripts/licenses/mpl-2.0.txt").read_text().strip(), ""]
    # Not a library either: the typeface the interface is set in on phones and colour tablets.
    out += ["--- Schibsted Grotesk (the typeface of the interface)",
            (ROOT / "scripts/licenses/ofl-schibsted-grotesk.txt").read_text().strip(), ""]
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "third_party.txt").write_text("\n".join(out).rstrip() + "\n")
    (OUT / "fumiha.txt").write_text((ROOT / "LICENSE").read_text())
    print(f"{len(rows)} libraries, {len(notices)} NOTICE files")
    for lic in sorted({r[0] for r in rows}):
        print(f"  {lic}: {sum(1 for r in rows if r[0] == lic)}")


if __name__ == "__main__":
    main()
