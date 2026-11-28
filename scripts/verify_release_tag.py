#!/usr/bin/env python3
"""Validasi tag, versi, changelog, dan README sebelum build rilis TubeFlow."""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_GRADLE = ROOT / "app/build.gradle.kts"
DEFAULT_CHANGELOG = ROOT / "app/src/main/assets/changelog.json"
DEFAULT_README = ROOT / "README.md"


def parse_version(gradle_text: str) -> tuple[int, str]:
    code_match = re.search(r"\bversionCode\s*=\s*(\d+)", gradle_text)
    name_match = re.search(r'\bversionName\s*=\s*"([^"]+)"', gradle_text)
    if code_match is None or name_match is None:
        raise ValueError("versionCode/versionName tidak ditemukan di app/build.gradle.kts")
    return int(code_match.group(1)), name_match.group(1)


def verify(
    tag: str | None,
    version_code: int,
    version_name: str,
    changelog: object,
    readme: str | None = None,
) -> list[str]:
    errors: list[str] = []

    if tag is not None:
        expected = f"v{version_name}"
        if tag != expected:
            errors.append(f"Tag '{tag}' harus '{expected}'.")

    if not isinstance(changelog, list) or not changelog:
        errors.append("changelog.json harus berisi minimal satu entri.")
        return errors

    entries = [entry for entry in changelog if isinstance(entry, dict)]
    if len(entries) != len(changelog):
        errors.append("Setiap entri changelog.json harus berupa objek.")
        return errors

    codes = [entry.get("versionCode") for entry in entries]
    if any(not isinstance(code, int) for code in codes):
        errors.append("Setiap entri changelog.json harus punya versionCode bilangan bulat.")
        return errors
    if codes != sorted(codes, reverse=True):
        errors.append("Entri changelog.json harus urut menurun berdasarkan versionCode.")
    if len(codes) != len(set(codes)):
        errors.append("versionCode di changelog.json tidak boleh duplikat.")

    matches = [entry for entry in entries if entry.get("versionCode") == version_code]
    if len(matches) != 1:
        errors.append(
            f"changelog.json harus punya tepat satu entri versionCode {version_code}; "
            f"ditemukan {len(matches)}."
        )

    top = entries[0]
    if top.get("versionCode") != version_code:
        errors.append(
            f"Entri changelog teratas harus versionCode {version_code}, "
            f"bukan {top.get('versionCode')}."
        )
    if top.get("versionName") != version_name:
        errors.append(
            f"Entri changelog teratas harus versionName '{version_name}', "
            f"bukan '{top.get('versionName')}'."
        )

    highlights = top.get("highlights")
    if not isinstance(highlights, list) or not highlights:
        errors.append("Entri changelog teratas harus punya minimal satu highlight.")
    else:
        for index, line in enumerate(highlights, start=1):
            if not isinstance(line, str):
                errors.append(f"Highlight {index} harus berupa teks.")
                continue
            if not 20 <= len(line) <= 220:
                errors.append(
                    f"Highlight {index} harus 20-220 karakter (saat ini {len(line)})."
                )
            if line.endswith(" "):
                errors.append(f"Highlight {index} tidak boleh diakhiri spasi.")

    if readme is not None:
        pattern = re.compile(
            rf"Rilis \*\*[^\n]*— {re.escape(version_name)} \({version_code}\)\*\*:"
        )
        if pattern.search(readme) is None:
            errors.append(
                f"README.md harus memuat paragraf 'Rilis **... — {version_name} "
                f"({version_code})**:'."
            )

    return errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tag", nargs="?", help="Tag rilis, mis. v1.1.86")
    parser.add_argument(
        "--version-only",
        action="store_true",
        help="Lewati pemeriksaan tag (dipakai dispatch manual dan CI main)",
    )
    parser.add_argument("--gradle", type=Path, default=DEFAULT_GRADLE)
    parser.add_argument("--changelog", type=Path, default=DEFAULT_CHANGELOG)
    parser.add_argument("--readme", type=Path, default=DEFAULT_README)
    args = parser.parse_args(argv)

    if not args.version_only and not args.tag:
        parser.error("tag wajib diisi kecuali memakai --version-only")

    try:
        version_code, version_name = parse_version(args.gradle.read_text(encoding="utf-8"))
        changelog = json.loads(args.changelog.read_text(encoding="utf-8"))
        readme = args.readme.read_text(encoding="utf-8")
    except (OSError, ValueError, json.JSONDecodeError) as error:
        print(f"::error::Gagal membaca berkas rilis: {error}")
        return 1

    errors = verify(
        None if args.version_only else args.tag,
        version_code,
        version_name,
        changelog,
        readme,
    )
    if errors:
        for error in errors:
            if os.environ.get("GITHUB_ACTIONS") == "true":
                print(f"::error::{error}")
            else:
                print(f"ERROR: {error}", file=sys.stderr)
        return 1

    target = "versi" if args.version_only else f"tag {args.tag}"
    print(
        f"OK: {target} cocok dengan versionName {version_name}, "
        f"versionCode {version_code}, changelog, dan README."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
