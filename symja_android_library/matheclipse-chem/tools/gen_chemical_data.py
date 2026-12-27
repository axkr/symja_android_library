#!/usr/bin/env python3
"""Builds the compound table behind ChemicalData from PubChem (public domain).

Usage:
  python3 -I gen_chemical_data.py COMPOUNDS.tsv CACHE_DIR OUT.tsv.gz

COMPOUNDS.tsv has one compound per line, tab separated:
  entity name, PubChem CID [, name [, SMILES]]
Lines whose second column is not a positive integer are skipped, so a list that
records unknown names next to known ones can be passed unchanged. An empty name
falls back to the PubChem title in lower case - or, for a record without a title, to
the words of the entity name ("PotassiumHydroxide" -> "potassium hydroxide") - and an
empty SMILES to PubChem's.

Every download is kept in CACHE_DIR, so a second run sends no request at all.
Requests are spaced at least 0.25 s apart, below PubChem's limit of five per
second. Only the Python standard library is used.

Columns of the output, one compound per line (the first line is a header):
  entity    entity name
  cid       PubChem compound ID
  name      common name
  iupac     IUPAC name
  formula   molecular formula as PubChem writes it (Hill order)
  smiles    SMILES
  charge    total formal charge
  mass      molecular weight in daltons, as PubChem states it
  atoms     element symbols in PubChem atom order, comma separated
  charges   nonzero formal charges per atom as "index:charge", comma separated
  xy        2D depiction coordinates "x y" per atom, ";" separated
  bonds     "a b order" per bond (a < b, 1-based atom indices); the order is
            1, 2 or 3, followed by "a" when PubChem marks the bond aromatic
  xyz       3D conformer coordinates "x y z" per atom, ";" separated, or empty
  cas       CAS registry number, the one most of PubChem's sources give, or empty
"""

import collections
import gzip
import hashlib
import io
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request

BASE = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/cid/"
VIEW = "https://pubchem.ncbi.nlm.nih.gov/rest/pug_view/data/compound/"
PROPERTIES = "Title,IUPACName,MolecularFormula,MolecularWeight,Charge,SMILES"
USER_AGENT = "symja-chem-table-generator (python urllib)"
MIN_INTERVAL = 0.25

SYMBOLS = (
    "H He Li Be B C N O F Ne Na Mg Al Si P S Cl Ar K Ca Sc Ti V Cr Mn Fe Co Ni Cu Zn "
    "Ga Ge As Se Br Kr Rb Sr Y Zr Nb Mo Tc Ru Rh Pd Ag Cd In Sn Sb Te I Xe Cs Ba La "
    "Ce Pr Nd Pm Sm Eu Gd Tb Dy Ho Er Tm Yb Lu Hf Ta W Re Os Ir Pt Au Hg Tl Pb Bi Po "
    "At Rn Fr Ra Ac Th Pa U Np Pu Am Cm Bk Cf Es Fm Md No Lr Rf Db Sg Bh Hs Mt Ds Rg "
    "Cn Nh Fl Mc Lv Ts Og").split()

_last_request = [0.0]


def fetch(url, cache_file):
    """The body of url, from the cache when it is there; None for a 404."""
    if os.path.exists(cache_file):
        with open(cache_file, "rb") as f:
            data = f.read()
        return None if data == b"NONE" else data
    wait = _last_request[0] + MIN_INTERVAL - time.time()
    if wait > 0:
        time.sleep(wait)
    _last_request[0] = time.time()
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            data = response.read()
    except urllib.error.HTTPError as e:
        if e.code == 404:
            data = b"NONE"
        else:
            raise
    with open(cache_file, "wb") as f:
        f.write(data)
    return None if data == b"NONE" else data


def read_compounds(path):
    result = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            cols = line.rstrip("\n").split("\t")
            if len(cols) < 2:
                continue
            cid = cols[1].strip().strip('"')
            if not cid.isdigit() or int(cid) <= 0:
                continue
            name = cols[2].strip().strip('"') if len(cols) > 2 else ""
            smiles = cols[3].strip().strip('"') if len(cols) > 3 else ""
            result.append((cols[0].strip().strip('"'), int(cid), name, smiles))
    return result


def properties(cids, cache):
    table = {}
    for start in range(0, len(cids), 100):
        chunk = cids[start:start + 100]
        # named after every CID of the chunk: two lists may share their ends and their length
        digest = hashlib.sha1(",".join(str(c) for c in chunk).encode("ascii"),
                              usedforsecurity=False).hexdigest()
        key = "props_%s.json" % digest[:16]
        data = fetch(BASE + ",".join(str(c) for c in chunk) + "/property/" + PROPERTIES + "/JSON",
                     os.path.join(cache, key))
        for entry in json.loads(data)["PropertyTable"]["Properties"]:
            table[entry["CID"]] = entry
    return table


def record(cid, kind, cache):
    data = fetch(BASE + "%d/record/JSON?record_type=%s" % (cid, kind),
                 os.path.join(cache, "%d_%s.json" % (cid, kind)))
    return None if data is None else json.loads(data)["PC_Compounds"][0]


def cas_values(section):
    """Every CAS number stated in a section and in its subsections, in document order."""
    for info in section.get("Information", []):
        for markup in info.get("Value", {}).get("StringWithMarkup", []):
            value = markup.get("String", "").strip()
            if value:
                yield value
    for child in section.get("Section", []):
        yield from cas_values(child)


def cas_number(cid, cache):
    """The CAS number most of the record's sources agree on; the first one seen wins a tie."""
    data = fetch(VIEW + "%d/JSON?heading=CAS" % cid, os.path.join(cache, "%d_cas.json" % cid))
    if data is None:
        return ""
    counts = collections.Counter(cas_values(json.loads(data)["Record"]))
    return max(counts, key=counts.get, default="")


def number(value):
    """A coordinate as PubChem wrote it, without a float round trip adding digits."""
    text = repr(value) if isinstance(value, float) else str(value)
    if text.endswith(".0"):
        text = text[:-2]
    return "0" if text == "-0" else text


def coordinates(compound, axes):
    conformer = compound["coords"][0]["conformers"][0]
    aids = compound["coords"][0]["aid"]
    if aids != compound["atoms"]["aid"]:
        raise ValueError("conformer atoms out of order in CID %s" % compound["id"])
    columns = [conformer.get(axis) for axis in axes]
    if any(c is None for c in columns):
        return None
    return ";".join(" ".join(number(c[i]) for c in columns) for i in range(len(aids)))


def default_name(entity, props):
    if props.get("Title"):
        return props["Title"].lower()
    words = re.findall(r"[A-Z]+(?![a-z])|[A-Z]?[a-z]+|\d+", entity)
    return " ".join(w.lower() for w in words)


def aromatic_bonds(compound):
    """The atom pairs (a, b), a < b, of the bonds PubChem marks as aromatic."""
    style = compound["coords"][0]["conformers"][0].get("style")
    if not style:
        return set()
    return {(min(a, b), max(a, b))
            for annotation, a, b in zip(style["annotation"], style["aid1"], style["aid2"])
            if annotation == 8}


def bond_list(compound):
    """The bonds as "a b order", ";" separated."""
    if "bonds" not in compound:
        return ""
    aromatic = aromatic_bonds(compound)
    bonds = compound["bonds"]
    result = []
    for a, b, order in zip(bonds["aid1"], bonds["aid2"], bonds["order"]):
        pair = (min(a, b), max(a, b))
        result.append("%d %d %d%s" % (*pair, order, "a" if pair in aromatic else ""))
    return ";".join(result)


def row(entity, cid, name, smiles, props, two_d, three_d, cas):
    atoms = two_d["atoms"]
    if atoms["aid"] != list(range(1, len(atoms["aid"]) + 1)):
        raise ValueError("atom ids of CID %d are not 1..n" % cid)
    elements = ",".join(SYMBOLS[z - 1] for z in atoms["element"])
    charges = ",".join("%d:%d" % (c["aid"], c["value"]) for c in atoms.get("charge", [])
                       if c["value"] != 0)
    xyz = ""
    if three_d is not None:
        if three_d["atoms"]["element"] != atoms["element"]:
            raise ValueError("3D atoms of CID %d differ from the 2D ones" % cid)
        xyz = coordinates(three_d, ("x", "y", "z")) or ""
    return [
        entity, str(cid), name or default_name(entity, props), props.get("IUPACName", ""),
        props["MolecularFormula"], smiles or props["SMILES"], str(props.get("Charge", 0)),
        str(props["MolecularWeight"]), elements, charges, coordinates(two_d, ("x", "y")),
        bond_list(two_d), xyz, cas
    ]


HEADER = ["entity", "cid", "name", "iupac", "formula", "smiles", "charge", "mass", "atoms",
          "charges", "xy", "bonds", "xyz", "cas"]


def main(argv):
    if len(argv) != 4:
        sys.stderr.write(__doc__)
        return 2
    compounds = read_compounds(argv[1])
    cache = argv[2]
    os.makedirs(cache, exist_ok=True)
    props = properties(sorted({c[1] for c in compounds}), cache)
    lines = ["\t".join(HEADER)]
    for entity, cid, name, smiles in compounds:
        two_d = record(cid, "2d", cache)
        if two_d is None or cid not in props:
            sys.stderr.write("skipped %s (CID %d): no record\n" % (entity, cid))
            continue
        three_d = record(cid, "3d", cache)
        fields = row(entity, cid, name, smiles, props[cid], two_d, three_d,
                     cas_number(cid, cache))
        if any("\t" in f or "\n" in f for f in fields):
            raise ValueError("tab or newline in the fields of " + entity)
        lines.append("\t".join(fields))
    text = ("\n".join(lines) + "\n").encode("utf-8")
    buffer = io.BytesIO()
    # mtime 0 and no file name: the same input gives the same bytes
    with gzip.GzipFile(filename="", mode="wb", fileobj=buffer, mtime=0, compresslevel=9) as gz:
        gz.write(text)
    with open(argv[3], "wb") as f:
        f.write(buffer.getvalue())
    sys.stderr.write("%d compounds, %d bytes\n" % (len(lines) - 1, len(buffer.getvalue())))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
