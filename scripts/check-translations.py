#!/usr/bin/env python3
"""Lists every string, plural and string array that one of the app's three languages lacks.

The English text in `values` is the source; Turkish (`values-tr`) and Japanese (`values-ja`) must
carry every name it has, and nothing it does not. Both Android resources (res/) and the shared
Compose resources (composeResources/) are checked. Exits with 1 when anything is missing.
"""
import re
import subprocess
import sys
from collections import defaultdict
from pathlib import Path

LANGUAGES = ("tr", "ja")
NAME = re.compile(r'<(string|plurals|string-array)\s+name="([^"]+)"([^>]*)>')


def names(path):
    found = set()
    for kind, name, rest in NAME.findall(path.read_text(encoding="utf-8")):
        if 'translatable="false"' in rest:
            continue
        found.add(f"{kind}:{name}")
    return found


def main():
    root = Path(subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True).stdout.strip())
    tracked = subprocess.run(["git", "ls-files", "*.xml"], cwd=root, capture_output=True, text=True).stdout.split()
    groups = defaultdict(dict)
    for item in tracked:
        path = Path(item)
        folder = path.parent.name
        if not (folder == "values" or folder in {f"values-{l}" for l in LANGUAGES}):
            continue
        language = "en" if folder == "values" else folder[len("values-"):]
        groups[(str(path.parent.parent), path.name)][language] = root / path
    missing = 0
    for (place, file), languages in sorted(groups.items()):
        source = languages.get("en")
        if source is None or not names(source):
            continue
        english = names(source)
        for language in LANGUAGES:
            have = names(languages[language]) if language in languages else set()
            for name in sorted(english - have):
                print(f"{language}  {place}/values-{language}/{file}  lacks  {name}")
                missing += 1
            for name in sorted(have - english):
                print(f"{language}  {place}/values-{language}/{file}  has, English lacks  {name}")
                missing += 1
    # A Turkish label handed to tr() shows in Turkish in English and Japanese unless the label table
    # in Strings.kt names a resource for it.
    labels = root / "core-ui/src/commonMain/kotlin/io/github/zaryob/fumiha/prototype/ui/Strings.kt"
    keys = set(re.findall(r'^\s*"((?:[^"\\]|\\.)*)" to Res\.string\.', labels.read_text(encoding="utf-8"), re.M))
    sources = subprocess.run(["git", "ls-files", "*.kt"], cwd=root, capture_output=True, text=True).stdout.split()
    for item in sources:
        if "/test/" in item or "Test" in Path(item).name:
            continue
        for label in re.findall(r'\btr\("((?:[^"\\$]|\\.)*)"\)', (root / item).read_text(encoding="utf-8")):
            if label and label not in keys:
                print(f"en/ja  {item}  tr(\"{label}\") has no entry in Strings.kt")
                missing += 1
    print(f"{missing} missing" if missing else "0 missing")
    return 1 if missing else 0


if __name__ == "__main__":
    sys.exit(main())
