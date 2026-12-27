#!/usr/bin/env python3
"""Writes src/main/resources/org/matheclipse/semantic/quantitykinds.ttl.

The physical quantities are those of matheclipse-core (units/physical-quantities.json). The
dimension vectors, the labels and the links to Wikidata come from the QUDT vocabulary of quantity
kinds, https://github.com/qudt/qudt-public-repo, file VOCAB_QUDT-QUANTITY-KINDS-ALL.ttl.

usage: generate_quantitykinds.py QUDT_QUANTITY_KINDS.ttl      (in the folder matheclipse-semantic)
"""
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent.parent
QUANTITIES = HERE.parent / "matheclipse-core/src/main/resources/units/physical-quantities.json"
TARGET = HERE / "src/main/resources/org/matheclipse/semantic/quantitykinds.ttl"

# the same quantity under another name
EXACT = {
    "CurrentDensity": "ElectricCurrentDensity",
    "ElectricConductance": "Conductance",
    "ElectricResistance": "Resistance",
    "Money": "Currency",
    "Unitless": "Dimensionless",
    "VolumetricFlowRate": "VolumeFlowRate",
}

# a more general quantity
BROADER = {
    "Duration": "Time",
    "Intensity": "PowerPerArea",
    "RadiantFluxDensity": "PowerPerArea",
    "SpringConstant": "ForcePerLength",
}

# QUDT has no such quantity
UNKNOWN = {"Information", "Jerk"}

LANGUAGES = ("en", "de", "fr", "es", "it")

HEADER = """# The physical quantities of Symja, their dimensions, and the same quantities in QUDT and Wikidata.
#
# Written by tools/generate_quantitykinds.py - don't edit.
#
# Labels, dimension vectors and links are taken from the QUDT quantity kind vocabulary,
# (c) QUDT.org, licensed under CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/).
# Changes: reduced to the quantities and languages below, without the descriptions.
#
# A dimension vector lists the exponents of amount of substance (A), electric current (E), length
# (L), luminous intensity (I), mass (M), temperature (H) and time (T); D1 marks no dimension.

@prefix pq: <https://matheclipse.org/ontology/quantity/> .
@prefix qkdv: <http://qudt.org/vocab/dimensionvector/> .
@prefix quantitykind: <http://qudt.org/vocab/quantitykind/> .
@prefix qudt: <http://qudt.org/schema/qudt/> .
@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .
@prefix skos: <http://www.w3.org/2004/02/skos/core#> .
@prefix smo: <https://matheclipse.org/ontology#> .
@prefix wd: <http://www.wikidata.org/entity/> .
"""


def qudt_lines(name, kinds):
    """The statements taken from the QUDT quantity kind of a quantity."""
    kind = EXACT.get(name) or BROADER.get(name) or name
    text = kinds[kind]
    lines = []
    match = [f"quantitykind:{kind}"]
    is_exact = name not in BROADER
    if is_exact:
        for language in LANGUAGES:
            label = re.search(rf'rdfs:label ("(?:[^"\\]|\\.)*"@{language}) ', text)
            if label:
                lines.append(f"rdfs:label {label.group(1)}")
        items = re.findall(r"qudt:wikidataMatch <http\S+/(Q\d+)>", text)
        match += [f"wd:{item}" for item in sorted(set(items))]
    lines.append(f"skos:{'exact' if is_exact else 'broad'}Match " + " , ".join(match))
    vector = re.search(r"qudt:hasDimensionVector (qkdv:\S+)", text).group(1)
    lines.append(f"qudt:hasDimensionVector {vector}")
    return lines


def main(source):
    parts = re.split(r"^quantitykind:(\S+)\s*$", Path(source).read_text("utf8"), flags=re.M)
    kinds = dict(zip(parts[1::2], parts[2::2]))
    out = [HEADER]
    for name, unit in json.loads(QUANTITIES.read_text("utf8"))["quantities"].items():
        lines = [f"pq:{name} a smo:PhysicalQuantity"]
        if name not in UNKNOWN:
            lines += qudt_lines(name, kinds)
        lines.append(f"smo:canonicalUnit {json.dumps(unit)}")
        out.append("\n" + " ;\n  ".join(lines) + " .\n")
    TARGET.write_text("".join(out), "utf8")


if __name__ == "__main__":
    main(sys.argv[1])
