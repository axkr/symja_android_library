#!/usr/bin/env python3
"""Build the country and city tables of matheclipse-dataset from their original sources.

Usage:
  python3 -I build_geo_data.py fetch <data dir>
      download the source files into <data dir> (an empty directory outside the repository)
  python3 -I build_geo_data.py build <data dir> <resource dir> [--names <tsv>] [--eu <file>]
      write countries.tsv.gz and cities.tsv.gz into <resource dir>

Sources (all CC BY 4.0, see NOTICE-geodata.txt next to the generated files):
  GeoNames  https://download.geonames.org/export/dump/
            countryInfo.txt, shapes_simplified_low.json.zip, cities15000.zip, admin1CodesASCII.txt
  World Bank World Development Indicators  https://api.worldbank.org/v2/
            SP.POP.TOTL, NY.GDP.MKTP.CD, AG.SRF.TOTL.K2, AG.LND.TOTL.K2, yearly from 1960

--names <tsv>: a table of the entity names to use, one country per line with the columns
  entity name, country code (ISO 3166-1 alpha-2), UN code (alpha-3), continent, name, full name.
  The continent may be quoted, e.g. "NorthAmerica", and is empty for anything which is no single
  word; a code may be a missing value like Missing[NotAvailable], which is written as it is. When
  the table is given, exactly its countries are written, joined to GeoNames by the alpha-2 code
  (or SOURCE_OVERRIDE) and to the World Bank by the alpha-3 code; without it the provisional
  names below are derived from the GeoNames country names.
--eu <file>: the entity names of the members of the European Union, separated by commas, white
  space or quotes and braces; without it the provisional list below is used.

The output is deterministic (sorted rows, gzip without a time stamp), so regenerating from the
same downloads gives the same bytes.

Python standard library only.
"""

import gzip
import io
import json
import os
import re
import sys
import unicodedata
import urllib.request
import zipfile

FIRST_YEAR = 1960

# the smallest ring of a country shape which is kept, relative to the largest ring of the country
RELATIVE_RING_AREA = 1.0e-3

GEONAMES = "https://download.geonames.org/export/dump/"
GEONAMES_FILES = ["countryInfo.txt", "shapes_simplified_low.json.zip", "cities15000.zip",
                  "admin1CodesASCII.txt"]
WORLD_BANK = "https://api.worldbank.org/v2/country/all/indicator/%s?format=json&per_page=30000&date=%d:%d"
INDICATORS = ["SP.POP.TOTL", "NY.GDP.MKTP.CD", "AG.SRF.TOTL.K2", "AG.LND.TOTL.K2"]
SERIES_NAMES = ["Population", "GDP", "Area", "LandArea"]

# GeoNames continent codes and the entity class names of the continents
CONTINENTS = {"AF": "Africa", "AN": "Antarctica", "AS": "Asia", "EU": "Europe",
              "NA": "NorthAmerica", "OC": "Oceania", "SA": "SouthAmerica"}

# Codes in countryInfo.txt which are no current ISO 3166-1 country: dissolved states and the
# user-assigned code of Kosovo. Used only for the provisional table.
PROVISIONAL_EXCLUDED = {"AN", "CS", "XK"}

# Provisional entity names where the GeoNames name does not give the conventional one.
PROVISIONAL_ENTITY = {
    "BA": "BosniaHerzegovina", "BQ": "Bonaire", "CC": "CocosKeelingIslands",
    "CD": "DemocraticRepublicCongo", "CG": "RepublicCongo", "CV": "CapeVerde",
    "CZ": "CzechRepublic", "FK": "FalklandIslands", "GS": "SouthGeorgia",
    "HM": "HeardIslandMcDonaldIslands", "KN": "SaintKittsNevis", "MK": "Macedonia",
    "MO": "Macau", "NL": "Netherlands", "PN": "PitcairnIslands", "PS": "Palestine",
    "SJ": "SvalbardJanMayen", "ST": "SaoTomePrincipe", "SZ": "Swaziland", "TL": "EastTimor",
    "TT": "TrinidadTobago", "UM": "UnitedStatesMinorOutlyingIslands",
    "VA": "VaticanCity", "VC": "SaintVincentGrenadines", "VG": "BritishVirginIslands",
    "VI": "UnitedStatesVirginIslands", "WF": "WallisFutuna", "AG": "AntiguaBarbuda",
    "PM": "SaintPierreMiquelon", "TC": "TurksCaicosIslands", "IM": "IsleOfMan",
}
PROVISIONAL_NAME = {"NL": "Netherlands", "PS": "Palestine"}

# Entities which are no country of countryInfo.txt under their own code: the GeoNames country they
# are, or are a part of, and for a part the side of SPLIT_LONGITUDE it lies on
SOURCE_OVERRIDE = {"Kosovo": ("XK", None), "GazaStrip": ("PS", "west"), "WestBank": ("PS", "east")}
SPLIT_LONGITUDE = 34.7

# Entities which are known by name but are no member of the list of all countries, with the values
# of their columns; a yearly series may be a missing value with its reason
UNLISTED = {"Antarctica": {"entity": "Antarctica", "code": "AQ", "iso3": "ATA",
                           "continent": "Antarctica", "name": "Antarctica",
                           "fullName": "Antarctica",
                           "series": {"Population": "Missing[NoResidentPopulation]"}}}

# Provisional members of the European Union (alpha-2 codes)
PROVISIONAL_EU = ["AT", "BE", "BG", "CY", "CZ", "DE", "DK", "EE", "ES", "FI", "FR", "GR", "HR",
                  "HU", "IE", "IT", "LT", "LU", "LV", "MT", "NL", "PL", "PT", "RO", "SE", "SI",
                  "SK"]


def fetch(data_dir):
    os.makedirs(data_dir, exist_ok=True)
    for name in GEONAMES_FILES:
        download(GEONAMES + name, os.path.join(data_dir, name))
    for indicator in INDICATORS:
        download(WORLD_BANK % (indicator, FIRST_YEAR, 2100),
                 world_bank_file(data_dir, indicator))


def world_bank_file(data_dir, indicator):
    return os.path.join(data_dir, indicator + ".json")


def download(url, path):
    print("fetching", url, file=sys.stderr)
    request = urllib.request.Request(url, headers={"User-Agent": "geodata-table-builder"})
    with urllib.request.urlopen(request) as response, open(path, "wb") as out:
        out.write(response.read())


def ascii_fold(text):
    return unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode("ascii")


def camel(text):
    """The entity form of a name: its words capitalized and joined, ASCII letters and digits only."""
    words = re.split(r"[^A-Za-z0-9]+", ascii_fold(text))
    return "".join(w[:1].upper() + w[1:] for w in words if w)


def provisional_entity(code, name):
    if code in PROVISIONAL_ENTITY:
        return PROVISIONAL_ENTITY[code]
    name = re.sub(r"^The ", "", name)
    name = re.sub(r"\band\b", " ", name)
    return camel(name)


def read_country_info(data_dir):
    rows = {}
    with open(os.path.join(data_dir, "countryInfo.txt"), encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            c = line.rstrip("\n").split("\t")
            rows[c[0]] = {"iso2": c[0], "iso3": c[1], "numeric": c[2], "name": c[4].strip(),
                          "continent": CONTINENTS.get(c[8], ""), "geonameid": c[16],
                          "neighbours": [n for n in c[17].split(",") if n]}
    return rows


def read_names(path):
    """The table of --names: entity -> its codes, continent and names, in the order of the file."""
    result = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            c = [x.strip() for x in line.rstrip("\n").split("\t")]
            if len(c) < 6 or not c[0] or c[0].startswith("#"):
                continue
            continent = c[3].strip('"')
            if not re.fullmatch(r"[A-Za-z]+", continent):
                # no continent, e.g. the canonical name of a missing value
                continent = ""
            result[c[0]] = {"entity": c[0], "code": c[1].strip('"'), "iso3": c[2].strip('"'),
                            "continent": continent, "name": c[4].strip('"'),
                            "fullName": c[5].strip('"')}
    return result


def read_world_bank(data_dir, indicator):
    """alpha-3 code -> {year: value}"""
    with open(world_bank_file(data_dir, indicator), encoding="utf-8") as f:
        data = json.load(f)
    result = {}
    for r in data[1]:
        if r["value"] is None or not r["countryiso3code"]:
            continue
        result.setdefault(r["countryiso3code"], {})[int(r["date"])] = r["value"]
    return result


def number(value):
    if float(value).is_integer():
        return str(int(value))
    return repr(float(value))


def series(values):
    """'<first year>:v1,v2,...' with empty fields for the missing years, '' if there is none."""
    if not values:
        return ""
    first, last = min(values), max(values)
    return "%d:%s" % (first, ",".join(number(values[y]) if y in values else ""
                                      for y in range(first, last + 1)))


def read_shapes(data_dir):
    """geonameid -> the outer rings of the country, each as a list of [lon, lat]"""
    with zipfile.ZipFile(os.path.join(data_dir, "shapes_simplified_low.json.zip")) as z:
        name = [n for n in z.namelist() if n.endswith(".json")][0]
        data = json.loads(z.read(name).decode("utf-8"))
    result = {}
    for feature in data["features"]:
        geometry = feature["geometry"]
        polygons = geometry["coordinates"]
        if geometry["type"] == "Polygon":
            polygons = [polygons]
        rings = []
        for polygon in polygons:
            ring = polygon[0]
            if len(ring) > 1 and ring[0] == ring[-1]:
                ring = ring[:-1]
            rings.append(ring)
        # the simplified shapes carry many slivers of a few points along coasts and borders: keep
        # the rings of at least RELATIVE_RING_AREA of the largest ring of the country
        largest = max(ring_area(r) for r in rings)
        rings = [r for r in rings
                 if ring_area(r) > 0 and ring_area(r) >= RELATIVE_RING_AREA * largest]
        result[str(feature["properties"]["geoNameId"])] = rings
    return result


def ring_area(ring):
    """The area of a ring in square degrees (shoelace formula)."""
    total = 0.0
    for i in range(len(ring)):
        x0, y0 = ring[i][0], ring[i][1]
        x1, y1 = ring[(i + 1) % len(ring)][0], ring[(i + 1) % len(ring)][1]
        total += x0 * y1 - x1 * y0
    return abs(total) / 2


def shape(rings):
    """The rings separated by ';', each as the first point and then the differences to the
    previous point, in thousandths of a degree: 'lon,lat dlon,dlat ...'. GeoNames gives the
    coordinates to three decimals, so this is exact and compresses far better than the points."""
    result = []
    for ring in rings:
        points = []
        x0 = y0 = 0
        for p in ring:
            x = int(round(p[0] * 1000))
            y = int(round(p[1] * 1000))
            points.append("%d,%d" % (x - x0, y - y0))
            x0, y0 = x, y
        result.append(" ".join(points))
    return ";".join(result)


def write_gzip(path, header, rows):
    buffer = io.BytesIO()
    with gzip.GzipFile(filename="", mode="wb", fileobj=buffer, mtime=0, compresslevel=9) as g:
        g.write(("#" + "\t".join(header) + "\n").encode("utf-8"))
        for row in rows:
            g.write(("\t".join(row) + "\n").encode("utf-8"))
    with open(path, "wb") as f:
        f.write(buffer.getvalue())
    print("wrote", path, os.path.getsize(path), "bytes,", len(rows), "rows", file=sys.stderr)


def read_list(path):
    with open(path, encoding="utf-8") as f:
        return [x for x in re.split(r"[\s,{}\"]+", f.read()) if x]


def is_code(text, length):
    return re.fullmatch("[A-Z]{%d}" % length, text) is not None


def provisional_names(info):
    """The entity names derived from the GeoNames country names, in the form of read_names."""
    result = {}
    for code, c in info.items():
        if code in PROVISIONAL_EXCLUDED:
            continue
        entity = provisional_entity(code, c["name"])
        name = PROVISIONAL_NAME.get(code, c["name"])
        result[entity] = {"entity": entity, "code": code, "iso3": c["iso3"],
                          "continent": c["continent"], "name": name, "fullName": name}
    return result


class Geography:
    """The GeoNames countries and shapes which the entities of the table stand for."""

    def __init__(self, names, info, shapes):
        self.info = info
        self.shapes = shapes
        # the GeoNames country of each entity, and the side of SPLIT_LONGITUDE of a part of one
        self.source = {}
        self.side = {}
        for entity, n in names.items():
            if entity in SOURCE_OVERRIDE:
                self.source[entity], self.side[entity] = SOURCE_OVERRIDE[entity]
            elif n["code"] in info:
                self.source[entity] = n["code"]
        # GeoNames code -> the entities it stands for
        self.entities_of = {}
        for entity in sorted(self.source):
            self.entities_of.setdefault(self.source[entity], []).append(entity)

    def is_part(self, entity):
        """Whether the entity is only a part of its GeoNames country."""
        return self.side.get(entity) is not None

    def on_side(self, entity, longitude):
        """Whether a longitude is on the side of SPLIT_LONGITUDE which a part lies on."""
        return (longitude < SPLIT_LONGITUDE) == (self.side[entity] == "west")

    def country_code(self, entity, key):
        """A code of the GeoNames country of the entity, '' for a part of a country."""
        if entity not in self.source or self.is_part(entity):
            return ""
        return self.info[self.source[entity]][key]

    def rings_of(self, entity):
        if entity not in self.source:
            return []
        rings = self.shapes.get(self.info[self.source[entity]]["geonameid"], [])
        if self.is_part(entity):
            rings = [r for r in rings if self.on_side(entity, mean_longitude(r))]
        return rings

    def are_neighbours(self, entity, other):
        """Whether two entities whose GeoNames countries are neighbours border each other: a part
        of a country borders only the countries next to it."""
        if self.is_part(entity) or self.is_part(other):
            return touching(self.rings_of(entity), self.rings_of(other))
        return True

    def neighbours_of(self, entity):
        if entity not in self.source:
            return []
        candidates = {other for code in self.info[self.source[entity]]["neighbours"]
                      for other in self.entities_of.get(code, [])}
        return sorted(other for other in candidates if self.are_neighbours(entity, other))

    def country_of(self, code, longitude):
        """The entity a place in a GeoNames country belongs to, None if there is none."""
        for entity in self.entities_of.get(code, []):
            if not self.is_part(entity) or self.on_side(entity, longitude):
                return entity
        return None


def country_row(n, geography, stats, eu_entities):
    """The fields of one country; n is its entry in the table of the names."""
    entity = n["entity"]
    iso3 = n["iso3"]
    # the statistics of a part of a GeoNames country are those of no table
    stats_code = iso3 if is_code(iso3, 3) else geography.country_code(entity, "iso3")
    classes = ["EU"] if entity in eu_entities else []
    if entity in UNLISTED:
        classes.append("Unlisted")
    numeric = geography.country_code(entity, "numeric")
    if not numeric.strip("0"):
        numeric = ""
    row = [entity, n["name"], n["fullName"], n["code"], iso3, numeric, n["continent"],
           ",".join(classes), ",".join(geography.neighbours_of(entity))]
    fixed = n.get("series", {})
    for name, values in zip(SERIES_NAMES, stats):
        row.append(fixed[name] if name in fixed else series(values.get(stats_code, {})))
    row.append(shape(geography.rings_of(entity)))
    return row


def build(data_dir, out_dir, names_path=None, eu_path=None):
    info = read_country_info(data_dir)
    if names_path:
        names = {**UNLISTED, **read_names(names_path)}
    else:
        names = provisional_names(info)
    if eu_path:
        eu_entities = set(read_list(eu_path))
    else:
        eu_entities = {e for e, n in names.items() if n["code"] in PROVISIONAL_EU}
    stats = [read_world_bank(data_dir, i) for i in INDICATORS]
    geography = Geography(names, info, read_shapes(data_dir))
    rows = [country_row(n, geography, stats, eu_entities) for n in names.values()]
    rows.sort(key=lambda r: r[0])
    write_gzip(os.path.join(out_dir, "countries.tsv.gz"),
               ["Entity", "Name", "FullName", "CountryCode", "UNCode", "ISONumeric", "Continent",
                "Classes", "BorderingCountries", "Population", "GDP", "Area", "LandArea",
                "Shape"], rows)
    build_cities(data_dir, out_dir, geography.country_of)


def mean_longitude(ring):
    return sum(p[0] for p in ring) / len(ring)


def touching(rings, other_rings, distance=0.1):
    """Whether two shapes come closer than a distance in degrees at one of their points."""
    return any(abs(p[0] - q[0]) < distance and abs(p[1] - q[1]) < distance
               for ring in rings for p in ring for other in other_rings for q in other)


def build_cities(data_dir, out_dir, country_of):
    regions = {}
    with open(os.path.join(data_dir, "admin1CodesASCII.txt"), encoding="utf-8") as f:
        for line in f:
            c = line.rstrip("\n").split("\t")
            if len(c) >= 3:
                regions[c[0]] = camel(c[2])
    rows = []
    with zipfile.ZipFile(os.path.join(data_dir, "cities15000.zip")) as z, \
            z.open("cities15000.txt") as f:
        for line in io.TextIOWrapper(f, encoding="utf-8"):
            c = line.rstrip("\n").split("\t")
            country = country_of(c[8], float(c[5]))
            if country is None:
                continue
            name = ascii_fold(c[2]).strip() or c[2]
            # a city of a country without first-level divisions has the country as its region
            region = regions.get(c[8] + "." + c[10], "") or country
            population = int(c[14] or "0")
            rows.append((population, name, region, country, "%.2f" % float(c[4]),
                         "%.2f" % float(c[5]), int(c[0])))
    # the most populous first, the GeoNames id breaks ties
    rows.sort(key=lambda r: (-r[0], r[6]))
    write_gzip(os.path.join(out_dir, "cities.tsv.gz"),
               ["Name", "Region", "Country", "Latitude", "Longitude", "Population"],
               [[r[1], r[2], r[3], coordinate_text(r[4]), coordinate_text(r[5]), str(r[0])]
                for r in rows])


def coordinate_text(text):
    text = text.rstrip("0").rstrip(".")
    return "0" if text in ("-0", "") else text


def main(argv):
    if len(argv) >= 2 and argv[0] == "fetch":
        fetch(argv[1])
        return 0
    if len(argv) >= 3 and argv[0] == "build":
        names = eu = None
        rest = argv[3:]
        while rest:
            if rest[0] == "--names" and len(rest) > 1:
                names = rest[1]
            elif rest[0] == "--eu" and len(rest) > 1:
                eu = rest[1]
            else:
                print(__doc__, file=sys.stderr)
                return 2
            rest = rest[2:]
        build(argv[1], argv[2], names, eu)
        return 0
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
