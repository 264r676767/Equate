#!/usr/bin/env python3
"""Extract yearly local currency units per USD from the official WDI CSV ZIP.

Source: https://api.worldbank.org/v2/en/indicator/PA.NUS.FCRF?downloadformat=csv
See THIRD_PARTY_LICENSES.md. Never interpolate, synthesize pre-euro observations
or label an older national denomination as the modern one.
"""
import argparse
import csv
import io
import zipfile
from decimal import Decimal
from pathlib import Path

# Use the first full calendar year for a new currency or redenomination.
MARKETS = {
    "USD": ("USA", 1960), "HKD": ("HKG", 1960), "CAD": ("CAN", 1960),
    "GBP": ("GBR", 1960), "EUR": ("EMU", 1999), "JPY": ("JPN", 1960),
    "CNY": ("CHN", 1960), "AUD": ("AUS", 1967), "CHF": ("CHE", 1960),
    "BRL": ("BRA", 1995), "CZK": ("CZE", 1994), "DKK": ("DNK", 1960),
    "HUF": ("HUN", 1960), "IDR": ("IDN", 1966), "ILS": ("ISR", 1986),
    "INR": ("IND", 1960), "ISK": ("ISL", 1981), "KRW": ("KOR", 1963),
    "MXN": ("MEX", 1993), "MYR": ("MYS", 1968), "NOK": ("NOR", 1960),
    "NZD": ("NZL", 1968), "PHP": ("PHL", 1960), "PLN": ("POL", 1995),
    "RON": ("ROU", 2006), "SEK": ("SWE", 1960), "SGD": ("SGP", 1968),
    "THB": ("THA", 1960), "TRY": ("TUR", 2005), "ZAR": ("ZAF", 1962),
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--out", type=Path, default=Path(__file__).resolve().parents[1] /
                        "app/src/main/assets/wdi-usd.csv")
    args = parser.parse_args()
    with zipfile.ZipFile(args.archive) as source:
        name, = [n for n in source.namelist() if n.startswith("API_PA.NUS.FCRF_") and n.endswith(".csv")]
        rows = list(csv.reader(io.StringIO(source.read(name).decode("utf-8-sig"))))
    print("WDI release", rows[2][1])
    countries = {r[1]: r for r in rows[5:] if len(r) > 4 and r[3] == "PA.NUS.FCRF"}
    data = []
    for i, label in enumerate(rows[4]):
        if not label.isdigit():
            continue
        year = int(label)
        if not 1960 <= year <= 2025:
            continue
        rates = [countries[market][i] if year >= since else "" for market, since in MARKETS.values()]
        if not rates[0]:
            continue
        if Decimal(rates[0]) != 1 or any(Decimal(r) <= 0 for r in rates if r):
            raise ValueError(f"Invalid WDI row in {year}")
        data.append([year, *rates])
    if [r[0] for r in data] != list(range(1960, 2026)):
        raise ValueError("Incomplete annual series for the bundled release")
    if not any(r[0] == 1975 and r[2] and r[3] for r in data):
        raise ValueError("Missing HKD or CAD in 1975")
    with args.out.open("w", newline="", encoding="utf-8") as output:
        writer = csv.writer(output, lineterminator="\n")
        writer.writerow(["year", *MARKETS])
        writer.writerows(data)
    print(len(data), "years,", sum(bool(r) for row in data for r in row[1:]), "quotes")


if __name__ == "__main__":
    main()
