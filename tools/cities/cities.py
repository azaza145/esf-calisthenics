#!/usr/bin/env python3
"""Makes app/src/main/assets/cities.bin: the world's cities, so that the map in the app finds them without internet.

  pip download --no-deps --dest /tmp/geo geonamescache==3.0.2
  python3 tools/cities/cities.py /tmp/geo/geonamescache-3.0.2-py3-none-any.whl

Cities of 5,000 people or more from GeoNames (https://www.geonames.org), CC BY 4.0, as packed by geonamescache (MIT).

One city per line, the biggest first, gzipped: names to look for (its own first), name to show, country, names of the
country or state to look for, latitude and longitude times 1,000, people; separated by tabs, and lists by "|".
"""
import gzip
import json
import re
import sys
import unicodedata
import zipfile
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "app/src/main/assets/cities.bin"
FEWEST = 50_000
# How people here also write a country. GeoNames' list only has the English name and the codes.
ALSO = {
    "MA": ["Maroc", "المغرب", "Marruecos"], "DZ": ["Algérie", "الجزائر"], "TN": ["Tunisie", "تونس"], "EG": ["Égypte", "مصر"],
    "ES": ["Espagne", "España"], "DE": ["Allemagne", "Deutschland"], "IT": ["Italie", "Italia"], "BE": ["Belgique", "België"],
    "NL": ["Pays-Bas", "Holland", "Netherlands"], "CH": ["Suisse", "Schweiz"], "GB": ["UK", "England", "Scotland", "Wales", "Angleterre", "Royaume-Uni"],
    "US": ["USA", "America", "États-Unis"], "SN": ["Sénégal"], "BR": ["Brésil", "Brasil"], "TR": ["Turkey", "Turquie"], "SA": ["السعودية"],
    "AE": ["UAE", "Emirates"], "CZ": ["Czech Republic"], "RU": ["Russie"],
}

ARABIC = "MA DZ TN LY EG SD MR SA AE QA BH KW OM YE JO LB SY IQ PS".split()


def key(text):
    """The same as WorldMap.cityKey in the app: letters and digits only, small, without accents."""
    plain = unicodedata.normalize("NFKD", text)
    return "".join(c.lower() for c in plain if unicodedata.category(c)[0] == "L" or unicodedata.category(c) == "Nd")


def keys(names):
    return list(dict.fromkeys(k for k in map(key, names) if len(k) > 1))


def useful(name, city):
    """Every other name would make the file four times as big: only big cities keep all of them."""
    if re.fullmatch("[A-Z]{3}", name):  # an airport
        return False
    if city["population"] >= 300_000:
        return True
    script = {unicodedata.name(c, "").split()[0] for c in name if unicodedata.category(c)[0] == "L"}
    if script <= {"ARABIC"}:
        return city["countrycode"] in ARABIC
    return city["population"] >= 30_000 and script <= {"LATIN"} or city["countrycode"] in ("MA", "DZ", "TN") and script <= {"LATIN"}


def main(wheel):
    with zipfile.ZipFile(wheel) as z:
        cities, countries, states = (json.loads(z.read(f"geonamescache/data/{n}.json")) for n in ("cities5000", "countries", "us_states"))
    cities = list(cities.values()) if isinstance(cities, dict) else cities
    if len(cities) < FEWEST:
        sys.exit(f"only {len(cities)} cities")
    lines = []
    for c in sorted(cities, key=lambda c: (-c["population"], c["geonameid"])):
        code = c["countrycode"]
        country = countries.get(code, {"name": code, "iso3": code})
        state = states.get(c["admin1code"]) if code == "US" else None
        shown = f"{state['name']}, USA" if state else country["name"]
        where = keys([country["name"], code, country["iso3"], *ALSO.get(code, []), *((state["name"], state["code"]) if state else ())])
        names = keys([c["name"], *(n for n in c["alternatenames"] if useful(n, c))])
        if names:
            lines.append("\t".join(["|".join(names), c["name"].replace("\t", " "), shown, "|".join(where), str(round(c["latitude"] * 1000)), str(round(c["longitude"] * 1000)), str(c["population"])]))
    OUT.write_bytes(gzip.compress("\n".join(lines).encode(), 9, mtime=0))
    print(f"{len(lines)} cities, {OUT.stat().st_size / 1e6:.2f} MB")


if __name__ == "__main__":
    main(sys.argv[1])
