#!/usr/bin/env python3
"""Builds the nuclide table behind IsotopeData from NUBASE2020.

Source: F.G. Kondev, M. Wang, W.J. Huang, S. Naimi and G. Audi, "The NUBASE2020
evaluation of nuclear physics properties", Chinese Physics C 45 (2021) 030001,
distributed by the IAEA Atomic Mass Data Center as
https://www-nds.iaea.org/amdc/ame2020/nubase_4.mas20.txt

Usage:
  python3 -I gen_isotope_data.py CACHE_DIR OUT.tsv.gz

The table is downloaded into CACHE_DIR once and read from there afterwards. Only
the Python standard library is used.

One ground state per line (isomers, levels and resonances are left out), tab
separated, ordered by atomic number and then mass number. The diproton, helium-2,
is added as particle unstable with no mass excess, since the chart leaves it out:
  Z        atomic number (0 for the free neutron)
  A        mass number
  excess   mass excess in keV; a trailing "#" marks a value from systematics
  T        half-life as the table prints it, "#" removed: a number, possibly
           preceded by "<", ">" or "~"; "stbl" for a stable nuclide;
           "p-unst" for one that is particle unstable; empty when unknown
  unit     unit of the half-life (ys zs as fs ps ns us ms s m h d y ky My Gy
           Ty Py Ey Zy Yy), empty when there is no number
  dT       uncertainty of the half-life in the same unit, when the table gives
           it as a plain number; empty otherwise
  decays   the decay modes and their intensities in percent, ";" separated
           and in the table's order, the isotopic abundance entry removed:
           "A=100;SF=5.44e-5 7;2B-=2.2e-10 3"
"""

import gzip
import io
import os
import sys
import urllib.request

URL = "https://www-nds.iaea.org/amdc/ame2020/nubase_4.mas20.txt"
USER_AGENT = "symja-chem-table-generator (python urllib)"


def source(cache):
    path = os.path.join(cache, "nubase_4.mas20.txt")
    if not os.path.exists(path):
        request = urllib.request.Request(URL, headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(request, timeout=120) as response:
            data = response.read()
        with open(path, "wb") as f:
            f.write(data)
    with open(path, "rb") as f:
        return f.read().decode("latin-1")


def nuclide(line):
    """The output fields of one line of the table."""
    mass_number = int(line[0:3])
    atomic_number = int(line[4:7])
    excess = line[18:31].strip()
    half_life = line[69:78].strip().replace("#", "")
    unit = line[78:80].strip() if half_life not in ("", "stbl", "p-unst") else ""
    uncertainty = line[81:88].strip() if unit else ""
    if not all(c.isdigit() or c == "." for c in uncertainty):
        # a limit or an asymmetric error: no single uncertainty
        uncertainty = ""
    decays = [d.strip() for d in line[119:].split(";")]
    decays = [d for d in decays if d and not d.startswith("IS=")]
    return (atomic_number, mass_number, excess, half_life, unit, uncertainty, ";".join(decays))


def parse(text):
    rows = []
    for line in text.splitlines():
        if line.startswith("#") or len(line) < 40:
            continue
        # any other digit marks isomers, excited levels, resonances and analogue states
        if line[7] == "0":
            rows.append(nuclide(line))
    # The diproton is not in the chart: it is unbound, and has neither a measured mass nor a
    # half-life. It is listed as an isotope of helium all the same, particle unstable.
    if not any(r[0] == 2 and r[1] == 2 for r in rows):
        rows.append((2, 2, "", "p-unst", "", "", ""))
    rows.sort(key=lambda r: (r[0], r[1]))
    return rows


def main(argv):
    if len(argv) != 3:
        sys.stderr.write(__doc__)
        return 2
    os.makedirs(argv[1], exist_ok=True)
    rows = parse(source(argv[1]))
    lines = ["Z\tA\texcess\tT\tunit\tdT\tdecays"]
    for row in rows:
        fields = [str(row[0]), str(row[1])] + list(row[2:])
        if any("\t" in f for f in fields):
            raise ValueError("tab in the row of Z=%d A=%d" % (row[0], row[1]))
        lines.append("\t".join(fields))
    text = ("\n".join(lines) + "\n").encode("utf-8")
    buffer = io.BytesIO()
    # mtime 0 and no file name: the same input gives the same bytes
    with gzip.GzipFile(filename="", mode="wb", fileobj=buffer, mtime=0, compresslevel=9) as gz:
        gz.write(text)
    with open(argv[2], "wb") as f:
        f.write(buffer.getvalue())
    sys.stderr.write("%d nuclides, %d bytes\n" % (len(rows), len(buffer.getvalue())))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
