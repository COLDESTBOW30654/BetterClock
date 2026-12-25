#!/usr/bin/env python3
"""Validate Android translation resources against the base resource files.

This repository keeps Simplified Chinese in ``app/src/main/res/values/`` as
the default fallback, mirrors it in ``values-zh/`` so bilingual system locale
lists like ``[zh-CN, en-US]`` never fall through to ``values-en/``, and ships
English in ``values-en/``.

Checks both ``strings.xml`` and ``floret_strings.xml`` (if present):

  * every translation file must be well-formed XML;
  * a translation must not define keys absent from the base — those are stale
    keys left behind after a rename/removal;
  * a translation must not translate strings marked ``translatable="false"`` in
    the base (URLs, IDs and the like);
  * ``values-zh/`` should match ``values/`` for every translatable key so the
    default fallback and explicit Chinese resources stay in sync;
  * printf-style format placeholders (``%1$s``, ``%d``, etc.) must match.

Missing keys are *allowed* and only reported as coverage: a missing string
falls back to the base resource at runtime (mirroring the lint config, which
downgrades ``MissingTranslation``).

Exits non-zero if any error is found. Errors are emitted as GitHub Actions
``::error`` annotations so they surface inline on PRs.
"""
from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

RES_DIR = Path("app/src/main/res")
RESOURCE_FILES = ("strings.xml", "floret_strings.xml")
RESOURCE_TAGS = ("string", "plurals", "string-array")
PLACEHOLDER_RE = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]")


def entries(path: Path) -> dict[str, tuple[bool, ET.Element]]:
    """Map resource name -> (is_translatable, element) for every entry."""
    root = ET.parse(path).getroot()
    return {
        el.attrib["name"]: (el.attrib.get("translatable", "true") != "false", el)
        for el in root
        if el.tag in RESOURCE_TAGS and "name" in el.attrib
    }


def placeholders(el: ET.Element) -> list[str]:
    """Extract sorted non-literal format placeholders for comparison."""
    texts: list[str] = []
    if el.tag == "plurals":
        # Compare placeholders against the 'other' item when present.
        other = next((c for c in el if c.tag == "item" and c.attrib.get("quantity") == "other"), None)
        if other is not None:
            texts.append("".join(other.itertext()))
        else:
            texts.extend("".join(c.itertext()) for c in el if c.tag == "item")
    else:
        texts.append("".join(el.itertext()))
    found: set[str] = set()
    for t in texts:
        for m in PLACEHOLDER_RE.findall(t):
            if m != "%%":
                found.add(m)
    return sorted(found)


def raw_value(el: ET.Element) -> str:
    if el.tag == "plurals":
        return "|".join(
            f"{c.attrib.get('quantity', '')}={''.join(c.itertext())}"
            for c in el
            if c.tag == "item"
        )
    return "".join(el.itertext())


def check_file(filename: str) -> int:
    base_path = RES_DIR / "values" / filename
    if not base_path.exists():
        if filename == "strings.xml":
            print(f"::error::base resource file {base_path} not found", file=sys.stderr)
            return 1
        return 0

    try:
        base = entries(base_path)
    except ET.ParseError as exc:
        print(f"::error file={base_path}::base: malformed XML: {exc}")
        return 1

    base_keys = set(base)
    nontranslatable = {name for name, (ok, _) in base.items() if not ok}
    translatable_keys = base_keys - nontranslatable
    translatable_total = len(translatable_keys)

    files = sorted(RES_DIR.glob(f"values-*/{filename}"))
    if not files:
        print(f"{filename}: no translation files found (values-*/{filename}).")
        return 0

    errors = 0
    for path in files:
        locale = path.parent.name[len("values-"):]
        try:
            translated = entries(path)
        except ET.ParseError as exc:
            print(f"::error file={path}::{locale}: malformed XML: {exc}")
            errors += 1
            continue

        keys = set(translated)
        stale = sorted(keys - base_keys)
        translated_fixed = sorted(keys & nontranslatable)
        missing = translatable_keys - keys

        for name in stale:
            print(f"::error file={path}::{locale}: stale key '{name}' is not in the base {filename}")
            errors += 1
        for name in translated_fixed:
            print(
                f"::error file={path}::{locale}: key '{name}' is translatable=\"false\" "
                f"in the base {filename} and must not be translated"
            )
            errors += 1

        for name in sorted(keys & translatable_keys):
            base_el = base[name][1]
            tr_el = translated[name][1]
            bp = placeholders(base_el)
            tp = placeholders(tr_el)
            if bp != tp:
                print(
                    f"::error file={path}::{locale}: placeholder mismatch in '{name}': "
                    f"base={bp} translated={tp}"
                )
                errors += 1
            if locale == "zh" and raw_value(base_el) != raw_value(tr_el):
                print(
                    f"::error file={path}::{locale}: '{name}' differs from base values/{filename}"
                )
                errors += 1

        covered = translatable_total - len(missing)
        pct = covered * 100 // translatable_total if translatable_total else 100
        verdict = "OK" if errors == 0 and not (stale or translated_fixed) else "FAIL"
        print(f"{filename} [{locale:<6}] {covered}/{translatable_total} keys ({pct}%) — {verdict}")

    return errors


def main() -> int:
    total_errors = 0
    for filename in RESOURCE_FILES:
        total_errors += check_file(filename)

    if total_errors:
        print(f"\n{total_errors} translation error(s) found.", file=sys.stderr)
        return 1
    print("\nAll translation files are consistent with the base.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
