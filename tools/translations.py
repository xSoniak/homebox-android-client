# SPDX-FileCopyrightText: 2027 HomeBox Android Client contributors
# SPDX-License-Identifier: AGPL-3.0-or-later

"""Validate HomeBox translations using only the Python standard library."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
ARG = re.compile(r"%(?:%|[1-9]\d*\$[ds])")
QUANTITIES = {"zero", "one", "two", "few", "many", "other"}


def read(path):
    root = ET.parse(path).getroot()
    if root.tag != "resources":
        raise ValueError(f"{path}: expected resources")
    result = {}
    for entry in root:
        key = entry.attrib["name"]
        if entry.get("translatable") == "false" and path.parent.name == "values":
            continue
        if key in result or entry.tag not in ("string", "plurals"):
            raise ValueError(f"{path}: invalid or duplicate {key}")
        forms = {}
        for node in ([entry] if entry.tag == "string" else entry):
            form = node.get("quantity") if entry.tag == "plurals" else "other"
            text = "".join(node.itertext()).strip()
            if (not text or form not in QUANTITIES or form in forms or
                    "%" in ARG.sub("", text) or
                    (entry.tag == "plurals" and node.tag != "item")):
                raise ValueError(f"{path}: invalid {key} ({form})")
            forms[form] = sorted(ARG.findall(text))
        if "other" not in forms:
            raise ValueError(f"{path}: {key} needs other")
        result[key] = (entry.tag, forms)
    return result


def check(res):
    base = read(res / "values/strings.xml")
    if not base:
        raise ValueError("Missing English text")
    print(f"en: {len(base)}/{len(base)}")
    if not (res / "values-pl/strings.xml").exists():
        raise ValueError("Missing Polish file")
    for path in sorted(res.glob("values-*/strings.xml")):
        tag = path.parent.name[7:]
        if not re.fullmatch(r"[a-z]{2,3}(-r[A-Z]{2})?", tag) or tag == "en":
            raise ValueError(f"Unsupported translation folder: {path}")
        data = read(path)
        keys = base.keys() & data.keys()
        if not keys:
            raise ValueError(f"{tag}: no matching keys")
        print(f"{tag}: {len(keys)}/{len(base)} ({len(keys)/len(base):.1%})")
        for key in sorted(keys):
            kind, expected = base[key]
            actual, forms = data[key]
            if kind != actual or any(args != expected.get(q, expected["other"])
                                     for q, args in forms.items()):
                raise ValueError(f"{tag}: incompatible format for {key}")
        if tag == "pl" and data.keys() - base.keys():
            raise ValueError(f"Missing English keys: {sorted(data.keys() - base.keys())}")
        for key in sorted(data.keys() - base.keys()):
            print(f"::warning::{tag}: unknown key {key}")
        missing = sorted(base.keys() - data.keys())
        if missing:
            message = f"{tag}: missing " + ", ".join(missing)
            if tag == "pl":
                raise ValueError(message)
            print("::warning::" + message)


if __name__ == "__main__":
    try:
        check(RES)
    except (ValueError, KeyError, ET.ParseError, OSError) as exc:
        sys.exit(str(exc))
