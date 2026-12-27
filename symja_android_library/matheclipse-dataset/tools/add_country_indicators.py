#!/usr/bin/env python3
"""Add demographic and economic indicators and flag descriptions to countries.tsv.gz.

The table written by build_geo_data.py keeps its columns and rows unchanged; this script appends
one yearly series column per indicator of INDICATORS (World Bank World Development Indicators,
CC BY 4.0) and a FlagDescription text column (CIA World Factbook, public domain). Run it again
after build_geo_data.py has regenerated the table: columns added by an earlier run are replaced.

Usage:
  python3 -I add_country_indicators.py fetch <data dir>
      downloads the indicators to <data dir>/wb/<code>.json; the Factbook is a shallow clone of
      https://github.com/factbook/factbook.json into <data dir>/factbook (done by hand:
      git clone --depth 1 https://github.com/factbook/factbook.json.git <data dir>/factbook)
  python3 -I add_country_indicators.py build <data dir> <countries.tsv.gz>
      rewrites the table in place

A series column is written '<first year>:v1,v2,...' with an empty field for a missing year, the
same format as the Population and GDP columns. The values are on the scale CountryData returns:
rates per person and year, fractions instead of percentages, people counts and US dollars.
"""

import glob
import gzip
import html
import io
import json
import os
import re
import sys
import urllib.request

WORLD_BANK = ("https://api.worldbank.org/v2/country/all/indicator/%s"
              "?format=json&per_page=20000&date=1960:2025")

# (column name, World Bank indicator, factor to the stored scale, significant digits; 0 for the
# people counts, which are written as integers)
INDICATORS = [
    ("BirthRateFraction", "SP.DYN.CBRT.IN", 1.0e-3, 4),
    ("DeathRateFraction", "SP.DYN.CDRT.IN", 1.0e-3, 4),
    ("LifeExpectancy", "SP.DYN.LE00.IN", 1.0, 4),
    ("FemalePopulation", "SP.POP.TOTL.FE.IN", 1.0, 0),
    ("FemaleChildPopulation", "SP.POP.0014.FE.IN", 1.0, 0),
    ("FemaleAdultPopulation", "SP.POP.1564.FE.IN", 1.0, 0),
    ("FemaleElderlyPopulation", "SP.POP.65UP.FE.IN", 1.0, 0),
    ("GDPAtParity", "NY.GDP.MKTP.PP.CD", 1.0, 6),
    ("PovertyFraction", "SI.POV.NAHC", 1.0e-2, 4),
    ("UnemploymentFraction", "SL.UEM.TOTL.ZS", 1.0e-2, 4),
    ("InfantMortalityFraction", "SP.DYN.IMRT.IN", 1.0e-3, 4),
    ("GiniIndex", "SI.POV.GINI", 1.0e-2, 4),
    ("LiteracyFraction", "SE.ADT.LITR.ZS", 1.0e-2, 4),
]

FLAG_COLUMN = "FlagDescription"

# the columns written by build_geo_data.py, which are kept as they are
BASE_COLUMNS = 14

# World Bank codes which are no ISO 3166-1 alpha-3 code of the table, by entity name
WORLD_BANK_ALIASES = {"XKX": "Kosovo"}

# Internet country codes of the Factbook which differ from the ISO 3166-1 alpha-2 code
TLD_ALIASES = {"uk": "GB"}
# Factbook files without an Internet country code of their own, by entity name or ISO code
FACTBOOK_FILES = {"um": "UM", "kv": "Kosovo", "sx": "GS"}
# Factbook files which are no country of the table
FACTBOOK_SKIPPED = {"ee", "xx"}


def fetch(data_dir):
    out = os.path.join(data_dir, "wb")
    os.makedirs(out, exist_ok=True)
    for _, code, _, _ in INDICATORS:
        url = WORLD_BANK % code
        path = os.path.join(out, code + ".json")
        print("fetching", url, file=sys.stderr)
        request = urllib.request.Request(url, headers={"User-Agent": "geodata-table-builder"})
        with urllib.request.urlopen(request) as response, open(path, "wb") as f:
            f.write(response.read())
        print("  ", os.path.getsize(path), "bytes", file=sys.stderr)


def read_world_bank(data_dir, code):
    """alpha-3 code -> {year: value}"""
    with open(os.path.join(data_dir, "wb", code + ".json"), encoding="utf-8") as f:
        data = json.load(f)
    result = {}
    for r in data[1]:
        if r["value"] is None or not r["countryiso3code"]:
            continue
        result.setdefault(r["countryiso3code"], {})[int(r["date"])] = float(r["value"])
    return result


def number(value, digits):
    """value rounded to some significant digits, or to an integer if digits is 0"""
    if digits == 0:
        return str(int(round(value)))
    text = "%.*g" % (digits, value)
    if "e" in text:
        mantissa, exponent = text.split("e")
        text = mantissa + "e" + str(int(exponent))
    return text


def series(values, factor, digits):
    """'<first year>:v1,v2,...' with empty fields for the missing years, '' if there is none."""
    if not values:
        return ""
    first, last = min(values), max(values)
    return "%d:%s" % (first, ",".join(number(values[y] * factor, digits) if y in values else ""
                                      for y in range(first, last + 1)))


def plain_text(fragment):
    text = re.sub(r"<[^>]*>", " ", fragment)
    text = html.unescape(text)
    return re.sub(r"\s+", " ", text).strip()


def flag_description(flag):
    """The description part of a Factbook flag field, without the history and notes."""
    text = flag.get("text", "") if isinstance(flag, dict) else str(flag)
    parts = re.split(r"(?:<br\s*/?>\s*)+", text)
    labelled = False
    for part in parts:
        m = re.match(r"\s*<strong>([^<:]*):\s*</strong>(.*)", part, re.S)
        if m:
            labelled = True
            if m.group(1).strip().lower() == "description":
                return plain_text(m.group(2))
    if labelled:
        return ""
    return plain_text(text)


def escape(text):
    return text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")


def read_factbook(data_dir):
    """Factbook file code -> (Internet country code or None, flag description)"""
    result = {}
    root = os.path.join(data_dir, "factbook")
    for path in sorted(glob.glob(os.path.join(root, "*", "*.json"))):
        region = os.path.basename(os.path.dirname(path))
        if region in ("meta", "oceans"):
            continue
        code = os.path.splitext(os.path.basename(path))[0]
        if code in FACTBOOK_SKIPPED:
            continue
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
        government = data.get("Government", {})
        flag = government.get("Flag") or government.get("Flag description")
        if not flag:
            continue
        description = flag_description(flag)
        if not description:
            continue
        tld = data.get("Communications", {}).get("Internet country code", {}).get("text", "")
        m = re.search(r"\.([a-z]{2})\b", tld)
        result[code] = (m.group(1) if m else None, description)
    return result


def indicator_columns(data_dir, by_alpha3, by_entity, size):
    """One column of yearly series per indicator of INDICATORS, for a table of size rows."""
    columns = []
    for name, code, factor, digits in INDICATORS:
        column = [""] * size
        for alpha3, values in read_world_bank(data_dir, code).items():
            if alpha3 in WORLD_BANK_ALIASES:
                i = by_entity.get(WORLD_BANK_ALIASES[alpha3])
            else:
                i = by_alpha3.get(alpha3)
            if i is not None:
                column[i] = series(values, factor, digits)
        print(name, sum(1 for v in column if v), "countries", file=sys.stderr)
        columns.append(column)
    return columns


def flag_column(data_dir, by_alpha2, by_entity, size):
    """The column of the flag descriptions, for a table of size rows."""
    flags = [""] * size
    unmapped = []
    for code, (tld, description) in read_factbook(data_dir).items():
        i = None
        if code in FACTBOOK_FILES:
            key = FACTBOOK_FILES[code]
            i = by_entity.get(key, by_alpha2.get(key))
        elif tld is not None:
            i = by_alpha2.get(TLD_ALIASES.get(tld, tld.upper()))
        if i is None:
            unmapped.append(code)
        elif not flags[i]:
            flags[i] = escape(description)
    print(FLAG_COLUMN, sum(1 for v in flags if v), "countries; Factbook files without a row:",
          " ".join(sorted(unmapped)), file=sys.stderr)
    return flags


def build(data_dir, table_path):
    with gzip.open(table_path, "rt", encoding="utf-8", newline="\n") as f:
        lines = f.read().split("\n")
    if lines and lines[-1] == "":
        lines.pop()
    header = lines[0][1:].split("\t")[:BASE_COLUMNS]
    rows = [line.split("\t") for line in lines[1:]]
    base = [r[:BASE_COLUMNS] for r in rows]
    by_alpha3 = {r[4]: i for i, r in enumerate(base)}
    by_alpha2 = {r[3]: i for i, r in enumerate(base)}
    by_entity = {r[0]: i for i, r in enumerate(base)}

    columns = indicator_columns(data_dir, by_alpha3, by_entity, len(base))
    flags = flag_column(data_dir, by_alpha2, by_entity, len(base))
    print("rows without a flag description:",
          " ".join(base[i][0] for i in range(len(base)) if not flags[i]), file=sys.stderr)
    print("rows without a birth rate:",
          " ".join(base[i][0] for i in range(len(base)) if not columns[0][i]), file=sys.stderr)

    out_header = header + [name for name, _, _, _ in INDICATORS] + [FLAG_COLUMN]
    buffer = io.BytesIO()
    with gzip.GzipFile(filename="", mode="wb", fileobj=buffer, mtime=0, compresslevel=9) as g:
        g.write(("#" + "\t".join(out_header) + "\n").encode("utf-8"))
        for i, r in enumerate(base):
            row = r + [c[i] for c in columns] + [flags[i]]
            g.write(("\t".join(row) + "\n").encode("utf-8"))
    with open(table_path, "wb") as f:
        f.write(buffer.getvalue())
    print("wrote", table_path, os.path.getsize(table_path), "bytes,", len(base), "rows",
          file=sys.stderr)


def main(argv):
    if len(argv) == 3 and argv[1] == "fetch":
        fetch(argv[2])
    elif len(argv) == 4 and argv[1] == "build":
        build(argv[2], argv[3])
    else:
        print(__doc__, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
