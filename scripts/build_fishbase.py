#!/usr/bin/env python3
"""
Builds app/src/main/assets/fishbase_freshwater.json from the official FishBase
Parquet snapshots hosted on Source Cooperative / rOpenSci S3 mirror.
"""

from __future__ import annotations

import re
import shutil
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

import duckdb

S3_LIST_URL = (
    "https://s3.us-west-2.amazonaws.com/us-west-2.opendata.source.coop"
    "?list-type=2&prefix=cboettig/fishbase/fb/&delimiter=/"
)
DEFAULT_RELEASE = "v26.06"
BASE_URL_TEMPLATE = "https://data.source.coop/cboettig/fishbase/fb/{release}/parquet"
REQUIRED_TABLES = ("species", "comnames", "synonyms")


def resolve_latest_release() -> str:
    try:
        with urllib.request.urlopen(S3_LIST_URL, timeout=15) as resp:
            xml_bytes = resp.read()
        root = ET.fromstring(xml_bytes)
        versions: list[tuple[tuple[int, ...], str]] = []
        for elem in root.iter():
            if elem.tag.endswith("Prefix") and elem.text:
                match = re.search(r"/v(\d+\.\d+)/?$", elem.text.strip())
                if match:
                    ver_str = match.group(1)
                    ver_tuple = tuple(int(part) for part in ver_str.split("."))
                    versions.append((ver_tuple, f"v{ver_str}"))
        if versions:
            versions.sort(key=lambda item: item[0])
            return versions[-1][1]
    except Exception as exc:
        print(f"Warning: could not query latest FishBase release ({exc}); falling back to {DEFAULT_RELEASE}.")
    return DEFAULT_RELEASE


def build_export_query(species_src: str, comnames_src: str, synonyms_src: str) -> str:
    return f"""
    WITH fresh_species AS (
        SELECT
            CAST(s.SpecCode AS INTEGER) AS specCode,
            TRIM(s.Genus) || ' ' || TRIM(s.Species) AS scientificName,
            COALESCE(NULLIF(TRIM(s.FBname), ''), '') AS commonName,
            COALESCE(
                ROUND(
                    CAST(
                        COALESCE(
                            CASE WHEN s.Length IS NOT NULL AND isfinite(s.Length) AND s.Length > 0 THEN s.Length END,
                            CASE WHEN s.LengthFemale IS NOT NULL AND isfinite(s.LengthFemale) AND s.LengthFemale > 0 THEN s.LengthFemale END,
                            0.0
                        ) AS DOUBLE
                    ),
                    1
                ),
                0.0
            ) AS maxLengthCm,
            COALESCE(CAST(s.Brack AS INTEGER), 0) AS isBrackish
        FROM read_parquet('{species_src}') s
        WHERE s.Fresh = 1
          AND NULLIF(TRIM(s.Genus), '') IS NOT NULL
          AND NULLIF(TRIM(s.Species), '') IS NOT NULL
    ),
    english_names_dedup AS (
        SELECT
            c.SpecCode,
            LOWER(TRIM(c.ComName)) AS name_key,
            FIRST(
                TRIM(c.ComName)
                ORDER BY COALESCE(c.PreferredName, 0) DESC,
                         COALESCE(c.Rank, 9999) ASC,
                         TRIM(c.ComName) ASC
            ) AS display_name
        FROM read_parquet('{comnames_src}') c
        INNER JOIN fresh_species fs ON fs.specCode = c.SpecCode
        WHERE c.Language = 'English'
          AND NULLIF(TRIM(c.ComName), '') IS NOT NULL
          AND LOWER(TRIM(c.ComName)) != LOWER(fs.commonName)
        GROUP BY c.SpecCode, LOWER(TRIM(c.ComName))
    ),
    english_names_agg AS (
        SELECT
            SpecCode,
            STRING_AGG(display_name, ', ' ORDER BY LOWER(display_name), display_name) AS altNames
        FROM english_names_dedup
        GROUP BY SpecCode
    ),
    synonyms_dedup AS (
        SELECT
            y.SpecCode,
            LOWER(TRIM(y.SynGenus) || ' ' || TRIM(y.SynSpecies)) AS syn_key,
            FIRST(
                TRIM(y.SynGenus) || ' ' || TRIM(y.SynSpecies)
                ORDER BY COALESCE(y.Year, 9999) ASC,
                         TRIM(y.SynGenus) ASC,
                         TRIM(y.SynSpecies) ASC
            ) AS syn_name
        FROM read_parquet('{synonyms_src}') y
        INNER JOIN fresh_species fs ON fs.specCode = y.SpecCode
        WHERE NULLIF(TRIM(y.SynGenus), '') IS NOT NULL
          AND NULLIF(TRIM(y.SynSpecies), '') IS NOT NULL
          AND COALESCE(LOWER(TRIM(y.Status)), '') != 'accepted name'
          AND LOWER(TRIM(y.SynGenus) || ' ' || TRIM(y.SynSpecies)) != LOWER(fs.scientificName)
        GROUP BY y.SpecCode, LOWER(TRIM(y.SynGenus) || ' ' || TRIM(y.SynSpecies))
    ),
    synonyms_agg AS (
        SELECT
            SpecCode,
            STRING_AGG(syn_name, ', ' ORDER BY LOWER(syn_name), syn_name) AS synonyms
        FROM synonyms_dedup
        GROUP BY SpecCode
    )
    SELECT
        fs.specCode,
        fs.scientificName,
        fs.commonName,
        COALESCE(en.altNames, '') AS altNames,
        COALESCE(sy.synonyms, '') AS synonyms,
        fs.maxLengthCm,
        fs.isBrackish
    FROM fresh_species fs
    LEFT JOIN english_names_agg en ON en.SpecCode = fs.specCode
    LEFT JOIN synonyms_agg sy ON sy.SpecCode = fs.specCode
    ORDER BY fs.specCode
    """


def export_json(con: duckdb.DuckDBPyConnection, query: str, output_path: Path) -> None:
    posix_output = output_path.as_posix()
    con.execute(f"COPY ({query}) TO '{posix_output}' (FORMAT JSON, ARRAY true);")


def download_parquet_files(base_url: str, temp_dir: Path) -> dict[str, Path]:
    temp_dir.mkdir(parents=True, exist_ok=True)
    paths: dict[str, Path] = {}
    for table in REQUIRED_TABLES:
        url = f"{base_url}/{table}.parquet"
        dest = temp_dir / f"{table}.parquet"
        print(f"Downloading {url} -> {dest}...")
        urllib.request.urlretrieve(url, dest)
        paths[table] = dest
    return paths


def main() -> None:
    repo_root = Path(__file__).resolve().parent.parent
    output_path = repo_root / "app" / "src" / "main" / "assets" / "fishbase_freshwater.json"
    output_path.parent.mkdir(parents=True, exist_ok=True)

    release = resolve_latest_release()
    base_url = BASE_URL_TEMPLATE.format(release=release)
    print(f"Using FishBase release {release}: {base_url}")

    temp_dir = Path(__file__).resolve().parent / "temp"
    con = duckdb.connect()
    try:
        try:
            con.execute("INSTALL httpfs; LOAD httpfs;")
            query = build_export_query(
                species_src=f"{base_url}/species.parquet",
                comnames_src=f"{base_url}/comnames.parquet",
                synonyms_src=f"{base_url}/synonyms.parquet",
            )
            print("Streaming remote Parquet tables via DuckDB httpfs...")
            export_json(con, query, output_path)
        except Exception as stream_exc:
            print(f"Direct HTTPS streaming failed ({stream_exc}); downloading to {temp_dir}...")
            local_files = download_parquet_files(base_url, temp_dir)
            query = build_export_query(
                species_src=local_files["species"].as_posix(),
                comnames_src=local_files["comnames"].as_posix(),
                synonyms_src=local_files["synonyms"].as_posix(),
            )
            export_json(con, query, output_path)
    finally:
        con.close()
        if temp_dir.exists():
            shutil.rmtree(temp_dir, ignore_errors=True)

    row_count = duckdb.execute(
        "SELECT COUNT(*) FROM read_json_auto(?)",
        [output_path.as_posix()],
    ).fetchone()[0]
    size_mb = output_path.stat().st_size / (1024 * 1024)
    print(f"Exported {row_count} freshwater species to {output_path} ({size_mb:.2f} MB).")


if __name__ == "__main__":
    main()
