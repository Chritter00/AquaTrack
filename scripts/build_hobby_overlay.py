import csv
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
NAMES_PATH = Path(__file__).resolve().parent / "names.json"
SEED_CSV = Path(__file__).resolve().parent / "variants_seed.csv"
OUTPUT_JSON = ROOT / "app" / "src" / "main" / "assets" / "hobby_variants.json"

def slugify(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")

def main():
    with NAMES_PATH.open("r", encoding="utf-8") as f:
        rows = json.load(f).get("names", [])

    # 1. Build lookup maps from names.json
    lookup = {}
    by_slug = {}
    for row in rows:
        if not isinstance(row, dict) or row.get("k") == "genus":
            continue
        name = str(row.get("n") or "").strip()
        path = str(row.get("h") or "").strip()
        if not name or not path:
            continue
        slug = path.rstrip("/").split("/")[-1]
        lookup[name.lower()] = slug
        by_slug.setdefault(slug, []).append(row)

    variants = []
    seen_ids = set()
    warnings = []

    # 2. Load curated manual/color-morph rows from variants_seed.csv
    if SEED_CSV.exists():
        with SEED_CSV.open("r", encoding="utf-8-sig") as f:
            reader = csv.DictReader(f)
            for i, row in enumerate(reader, start=2):
                sci = row["parent_scientific_name"].strip()
                display = row["display_name"].strip()
                code = row.get("trade_code", "").strip() or None

                slug = lookup.get(sci.lower()) or (lookup.get(code.lower()) if code else None)
                if not slug:
                    warnings.append(f"Row {i}: Could not resolve '{sci}' (code={code}) in names.json")
                    continue

                vid = slugify(f"{slug}-{display}")
                if vid in seen_ids:
                    continue
                seen_ids.add(vid)

                aliases = [a.strip() for a in row.get("search_aliases", "").split("|") if a.strip()]
                variants.append({
                    "id": vid,
                    "parentSlug": slug,
                    "parentScientificName": sci,
                    "displayName": display,
                    "variantType": row.get("variant_type", "regional_morph").strip(),
                    "tradeCode": code,
                    "searchAliases": aliases,
                    "notes": row.get("notes", "").strip() or None,
                    "parameterOverrides": None,
                })

    # 3. Auto-harvest all k == 'code' entries (L/LDA/C/CW codes) from names.json
    auto_count = 0
    for row in rows:
        if not isinstance(row, dict) or row.get("k") != "code":
            continue
        code = str(row.get("n") or "").strip()
        parent_sci = str(row.get("c") or "").strip()
        path = str(row.get("h") or "").strip()
        if not code or not path:
            continue
        slug = path.rstrip("/").split("/")[-1]

        # Pull any common names or aliases attached to this same slug
        aliases = set()
        display_name = None
        for sibling in by_slug.get(slug, []):
            sk = sibling.get("k")
            sn = str(sibling.get("n") or "").strip()
            sc = str(sibling.get("c") or "").strip()
            if sk == "common" and sn and not display_name:
                display_name = sn
            if sk in ("common", "alias") and sn:
                aliases.add(sn)
            if sk == "scientific" and sc and not display_name:
                display_name = sc

        if not display_name:
            display_name = f"{parent_sci} ({code})" if parent_sci else code

        vid = slugify(f"{slug}-{code}")
        if vid in seen_ids:
            continue
        seen_ids.add(vid)
        aliases.add(code)

        variants.append({
            "id": vid,
            "parentSlug": slug,
            "parentScientificName": parent_sci or display_name,
            "displayName": display_name,
            "variantType": "trade_code",
            "tradeCode": code,
            "searchAliases": sorted(aliases),
            "notes": f"Auto-imported from Aquarist Atlas ({row.get('s', 'Fish')}).",
            "parameterOverrides": None,
        })
        auto_count += 1

    OUTPUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    with OUTPUT_JSON.open("w", encoding="utf-8") as f:
        json.dump(variants, f, indent=2)

    print(f"Wrote {len(variants)} total variants ({auto_count} auto-imported trade codes) to {OUTPUT_JSON}")
    for w in warnings:
        print("WARNING:", w)

if __name__ == "__main__":
    main()