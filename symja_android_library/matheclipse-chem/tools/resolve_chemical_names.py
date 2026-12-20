#!/usr/bin/env python3
"""Looks up PubChem compound IDs for entity names, as input for gen_chemical_data.py.

Usage:
  python3 -I resolve_chemical_names.py NAMES.txt CACHE_DIR OUT.tsv

NAMES.txt has one entity name per line, written in CamelCase ("HydrogenPeroxide"). Each name is
split into words and looked up with PUG-REST /compound/name/<name>/cids, first with the words
separated by spaces ("hydrogen peroxide"), then by hyphens ("o-xylene"), then run together. The
first CID PubChem answers with is taken. A name nothing resolves is reported and left out.

OUT.tsv gets "entity<TAB>cid" per resolved name, in the order of NAMES.txt. Responses are kept
in CACHE_DIR, and requests are spaced at least 0.25 s apart. Only the standard library is used.
"""

import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/name/"
USER_AGENT = "symja-chem-table-generator (python urllib)"
MIN_INTERVAL = 0.25

_last_request = [0.0]


def words(entity):
    """"HydrogenPeroxide" -> ["Hydrogen", "Peroxide"]; "OXylene" -> ["O", "Xylene"]."""
    return re.findall(r"[A-Z]+(?=[A-Z][a-z])|[A-Z]?[a-z]+|[A-Z]+|\d+", entity)


def lookup(name, cache):
    key = re.sub(r"[^A-Za-z0-9-]", "_", name)
    path = os.path.join(cache, "name_%s.json" % key)
    if os.path.exists(path):
        with open(path, "rb") as f:
            data = f.read()
    else:
        wait = _last_request[0] + MIN_INTERVAL - time.time()
        if wait > 0:
            time.sleep(wait)
        _last_request[0] = time.time()
        url = BASE + urllib.parse.quote(name) + "/cids/JSON"
        request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                data = response.read()
        except urllib.error.HTTPError as e:
            if e.code in (400, 404):
                data = b"NONE"
            else:
                raise
        with open(path, "wb") as f:
            f.write(data)
    if data == b"NONE":
        return None
    cids = json.loads(data).get("IdentifierList", {}).get("CID", [])
    return cids[0] if cids and cids[0] > 0 else None


def main(argv):
    if len(argv) != 4:
        sys.stderr.write(__doc__)
        return 2
    os.makedirs(argv[2], exist_ok=True)
    lines = []
    with open(argv[1], encoding="utf-8") as f:
        entities = [line.strip() for line in f if line.strip()]
    for entity in entities:
        parts = [w.lower() for w in words(entity)]
        cid = None
        for candidate in (" ".join(parts), "-".join(parts), "".join(parts)):
            cid = lookup(candidate, argv[2])
            if cid is not None:
                break
        if cid is None:
            sys.stderr.write("unresolved: %s\n" % entity)
            continue
        lines.append("%s\t%d" % (entity, cid))
    with open(argv[3], "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    sys.stderr.write("%d of %d names resolved\n" % (len(lines), len(entities)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
