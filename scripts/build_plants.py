#!/usr/bin/env python3
"""
Builds a compact app/src/main/assets/aquarium_plants.json from an AquariumPlantDB
JSON export (default: 2026-12-06.json at the repository root).
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

DEFAULT_INPUT_NAME = "2026-12-06.json"
DEFAULT_OUTPUT_REL = Path("app") / "src" / "main" / "assets" / "aquarium_plants.json"

MACRO_KEYS = ("no3", "po4", "k")
MICRO_KEYS = ("fe", "mg", "ca", "b", "cu", "mn", "mo", "zn", "micro", "micros", "trace", "traces")
FERTILIZATION_KEYS = ("fertilization", "fertilizer", "dosing", "fert", "nutrients")


def format_number(value: Any) -> str:
    if isinstance(value, bool):
        return str(value)
    if isinstance(value, int):
        return str(value)
    if isinstance(value, float):
        if value.is_integer():
            return str(int(value))
        return f"{value:g}"
    return str(value).strip()


def format_range_value(trait: dict[str, Any] | None, include_unit: bool = False) -> str | None:
    if not isinstance(trait, dict):
        return None
    low = trait.get("min")
    high = trait.get("max")
    if low is None and high is None:
        return None
    if low is not None and high is not None:
        low_s = format_number(low)
        high_s = format_number(high)
        core = low_s if low_s == high_s else f"{low_s}–{high_s}"
    else:
        core = format_number(low if low is not None else high)

    if include_unit:
        unit = (trait.get("unit") or "").strip()
        if unit:
            return f"{core} {unit}"
    return core


def format_ordinal_label(trait: dict[str, Any] | None) -> str | None:
    if not isinstance(trait, dict):
        return None
    low_obj = trait.get("min")
    high_obj = trait.get("max")
    low_label = low_obj.get("label") if isinstance(low_obj, dict) else None
    high_label = high_obj.get("label") if isinstance(high_obj, dict) else None
    if low_label and high_label:
        return low_label if low_label == high_label else f"{low_label}–{high_label}"
    return low_label or high_label or None


def format_enum_label(trait: dict[str, Any] | None) -> str | None:
    if not isinstance(trait, dict):
        return None
    val = trait.get("value")
    if isinstance(val, dict):
        label = val.get("label")
        return label.strip() if isinstance(label, str) and label.strip() else None
    if isinstance(val, str) and val.strip():
        return val.strip()
    return None


def format_multi_labels(trait: dict[str, Any] | None) -> list[str] | None:
    if not isinstance(trait, dict):
        return None
    values = trait.get("values")
    if not isinstance(values, list):
        return None
    labels: list[str] = []
    seen: set[str] = set()
    for item in values:
        label = item.get("label") if isinstance(item, dict) else item
        if isinstance(label, str):
            cleaned = label.strip()
            key = cleaned.lower()
            if cleaned and key not in seen:
                seen.add(key)
                labels.append(cleaned)
    return labels or None


def format_text_trait(trait: dict[str, Any] | None) -> str | None:
    if not isinstance(trait, dict):
        return None
    val = trait.get("value")
    if isinstance(val, str):
        cleaned = val.strip()
        return cleaned or None
    return None


def format_tristate_bool(trait: dict[str, Any] | None) -> bool | None:
    if not isinstance(trait, dict):
        return None
    val = trait.get("value")
    if isinstance(val, bool):
        return val
    if isinstance(val, str):
        lowered = val.strip().lower()
        if lowered == "yes":
            return True
        if lowered == "no":
            return False
    return None


def format_any_trait(trait: dict[str, Any] | None, include_unit: bool = True) -> str | None:
    if not isinstance(trait, dict):
        return None
    trait_type = trait.get("type")
    if trait_type == "range":
        return format_range_value(trait, include_unit=include_unit)
    if trait_type == "ordinal":
        return format_ordinal_label(trait)
    if trait_type == "enum":
        return format_enum_label(trait)
    if trait_type == "text":
        return format_text_trait(trait)
    if trait_type == "multi":
        labels = format_multi_labels(trait)
        return ", ".join(labels) if labels else None
    if trait_type == "tristate":
        val = trait.get("value")
        return val.strip() if isinstance(val, str) and val.strip() else None
    return None


def extract_common_names(raw_names: Any) -> list[str]:
    if not isinstance(raw_names, list):
        return []
    preferred: list[tuple[bool, str]] = []
    for item in raw_names:
        if isinstance(item, dict):
            name = item.get("name")
            is_pref = bool(item.get("preferred"))
        elif isinstance(item, str):
            name = item
            is_pref = False
        else:
            continue
        if isinstance(name, str):
            cleaned = name.strip()
            if cleaned:
                preferred.append((is_pref, cleaned))

    preferred.sort(key=lambda pair: (0 if pair[0] else 1))
    result: list[str] = []
    seen: set[str] = set()
    for _, name in preferred:
        key = name.lower()
        if key not in seen:
            seen.add(key)
            result.append(name)
    return result


def extract_synonyms(raw_synonyms: Any) -> list[str]:
    if not isinstance(raw_synonyms, list):
        return []
    result: list[str] = []
    seen: set[str] = set()
    for item in raw_synonyms:
        if isinstance(item, str):
            cleaned = item.strip()
            key = cleaned.lower()
            if cleaned and key not in seen:
                seen.add(key)
                result.append(cleaned)
    return result


def extract_nutrients(traits: dict[str, Any]) -> dict[str, Any] | None:
    macros: dict[str, str] = {}
    for key in MACRO_KEYS:
        if key in traits:
            formatted = format_any_trait(traits[key], include_unit=True)
            if formatted:
                macros[key] = formatted

    micros: dict[str, str] = {}
    for key, trait in traits.items():
        key_lower = key.lower()
        if key_lower in MACRO_KEYS or key_lower in FERTILIZATION_KEYS:
            continue
        if key_lower in MICRO_KEYS or "micro" in key_lower or "trace" in key_lower:
            formatted = format_any_trait(trait, include_unit=True)
            if formatted:
                micros[key] = formatted

    fert_parts: list[str] = []
    for key in FERTILIZATION_KEYS:
        if key in traits:
            formatted = format_any_trait(traits[key], include_unit=True)
            if formatted:
                fert_parts.append(formatted)
    fertilization = "; ".join(fert_parts) if fert_parts else None

    if not macros and not micros and not fertilization:
        return None

    nutrients: dict[str, Any] = {}
    if macros:
        nutrients["macros"] = macros
    if micros:
        nutrients["micros"] = micros
    if fertilization:
        nutrients["fertilization"] = fertilization
    return nutrients


def clean_str(value: Any) -> str | None:
    if isinstance(value, str):
        cleaned = value.strip()
        return cleaned or None
    return None


def transform_entry(entry: dict[str, Any]) -> dict[str, Any]:
    traits = entry.get("traits") or {}
    slug = clean_str(entry.get("slug")) or ""
    scientific_name = clean_str(entry.get("scientific")) or clean_str(entry.get("name")) or slug
    common_names = extract_common_names(entry.get("names"))
    synonyms = extract_synonyms(entry.get("synonyms"))

    record: dict[str, Any] = {
        "slug": slug,
        "scientificName": scientific_name,
    }
    if common_names:
        record["commonNames"] = common_names
    if synonyms:
        record["synonyms"] = synonyms

    optional_core = {
        "rank": clean_str(entry.get("rank")),
        "cultivar": clean_str(entry.get("cultivar")),
        "description": clean_str(entry.get("description")),
        "aquariumSuitable": format_tristate_bool(traits.get("aquarium_suitable")),
        "url": clean_str(entry.get("url")),
    }
    for k, v in optional_core.items():
        if v is not None:
            record[k] = v

    temp_trait = traits.get("temp_optimum") or traits.get("temp_tolerance")
    care_params = {
        "difficulty": format_ordinal_label(traits.get("difficulty")),
        "growthRate": format_ordinal_label(traits.get("growth_rate")),
        "habit": format_enum_label(traits.get("habit")),
        "light": format_ordinal_label(traits.get("light")),
        "co2Added": format_ordinal_label(traits.get("co2_added")),
        "heightCm": format_range_value(traits.get("height"), include_unit=False),
        "widthCm": format_range_value(traits.get("width"), include_unit=False),
        "tempC": format_range_value(temp_trait, include_unit=False),
        "ph": format_range_value(traits.get("ph"), include_unit=False),
        "kh": format_range_value(traits.get("kh"), include_unit=False),
        "gh": format_range_value(traits.get("gh"), include_unit=False),
        "usage": format_multi_labels(traits.get("usage")),
    }
    for k, v in care_params.items():
        if v is not None:
            record[k] = v

    nutrients = extract_nutrients(traits)
    if nutrients is not None:
        record["nutrients"] = nutrients

    tips = {
        "tipTrimming": format_text_trait(traits.get("tip_trimming")),
        "tipPropagation": format_text_trait(traits.get("tip_propagation")),
        "tipProblems": format_text_trait(traits.get("tip_problems")),
    }
    for k, v in tips.items():
        if v is not None:
            record[k] = v

    return record


def build_plants(input_path: Path, output_path: Path) -> tuple[int, dict[str, int]]:
    with input_path.open("r", encoding="utf-8") as f:
        data = json.load(f)

    taxa = data.get("taxa", data) if isinstance(data, dict) else data
    if not isinstance(taxa, list):
        raise ValueError(f"Expected a list of taxa in {input_path}, got {type(taxa).__name__}")

    records: list[dict[str, Any]] = []
    macro_keys_seen: dict[str, int] = {}
    micro_keys_seen: dict[str, int] = {}
    fert_count = 0

    for entry in taxa:
        if not isinstance(entry, dict):
            continue
        if entry.get("category") != "plants":
            continue
        traits = entry.get("traits")
        if not isinstance(traits, dict) or not traits:
            continue

        record = transform_entry(entry)
        records.append(record)

        nutrients = record.get("nutrients")
        if isinstance(nutrients, dict):
            for k in nutrients.get("macros", {}):
                macro_keys_seen[k] = macro_keys_seen.get(k, 0) + 1
            for k in nutrients.get("micros", {}):
                micro_keys_seen[k] = micro_keys_seen.get(k, 0) + 1
            if "fertilization" in nutrients:
                fert_count += 1

    records.sort(
        key=lambda r: (
            r["scientificName"].lower(),
            (r.get("cultivar") or "").lower(),
            r["slug"].lower(),
        )
    )

    output_path.parent.mkdir(parents=True, exist_ok=True)
    with output_path.open("w", encoding="utf-8") as f:
        json.dump(records, f, ensure_ascii=False, separators=(",", ":"))

    stats = {
        **{f"macro:{k}": v for k, v in sorted(macro_keys_seen.items())},
        **{f"micro:{k}": v for k, v in sorted(micro_keys_seen.items())},
        "fertilization": fert_count,
    }
    return len(records), stats


def main() -> None:
    repo_root = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(description="Build compact aquarium_plants.json asset.")
    parser.add_argument(
        "--input",
        type=Path,
        default=repo_root / DEFAULT_INPUT_NAME,
        help=f"Path to AquariumPlantDB JSON export (default: {DEFAULT_INPUT_NAME})",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=repo_root / DEFAULT_OUTPUT_REL,
        help=f"Output asset path (default: {DEFAULT_OUTPUT_REL.as_posix()})",
    )
    args = parser.parse_args()

    count, stats = build_plants(args.input, args.output)
    size_kb = args.output.stat().st_size / 1024
    print(f"Exported {count} plant entries to {args.output} ({size_kb:.1f} KB).")
    print(f"Nutrient coverage: {stats}")


if __name__ == "__main__":
    main()
