#!/usr/bin/env python3
"""Moves inline tr("text") calls into strings.xml, so every label can be translated.

Write tr("Text", args) in a composable or ctx.tr("Text", args) elsewhere, then run this script
from the project root. Calls become stringResource(...) or ctx.getString(...)."""
import html, pathlib, re

root = pathlib.Path(__file__).resolve().parent.parent
strings = root / "app/src/main/res/values/strings.xml"
known = {}
if strings.exists():
    for key, raw in re.findall(r'<string name="(\w+)">(.*?)</string>', strings.read_text(), re.S):
        known[html.unescape(raw).replace("\\'", "'").replace('\\"', '"')] = key
used = set(known.values())

def key_for(text):
    if text in known:
        return known[text]
    words = re.findall(r"[a-z0-9]+", re.sub(r"%\d\$[sd]", " x ", text.lower()))
    base = "_".join(words[:6]) or "text"
    if base[0].isdigit():
        base = "n" + base
    if len(words) == 1:
        base += "_label"  # Never a reserved word such as "continue".
    key, n = base, 2
    while key in used:
        key, n = f"{base}_{n}", n + 1
    used.add(key)
    known[text] = key
    return key

call = re.compile(r'(\bctx\.)?\btr\("((?:[^"\\]|\\.)*)"')
for path in sorted((root / "app/src/main/java").rglob("*.kt")):
    source = path.read_text()
    def swap(m):
        text = m.group(2).replace("\\$", "$").replace('\\"', '"')
        return f'{"ctx.getString" if m.group(1) else "stringResource"}(R.string.{key_for(text)}'
    result = call.sub(swap, source)
    if result == source:
        continue
    needed = ["com.infinitygroup.discipline.R"] if "R.string." in result and "package com.infinitygroup.discipline\n" not in result else []
    if "stringResource(" in result:
        needed.append("androidx.compose.ui.res.stringResource")
    for name in needed:
        if f"import {name}\n" not in result:
            result = re.sub(r"(\nimport )", f"\nimport {name}\\1", result, count=1)
    path.write_text(result)

def escape(text):
    return html.escape(text, quote=False).replace("'", "\\'").replace('"', '\\"')
rows = "\n".join(f'    <string name="{k}">{escape(t)}</string>' for t, k in sorted(known.items(), key=lambda i: i[1]))
strings.write_text(f"<resources>\n{rows}\n</resources>\n")
print(len(known), "strings")
