
"""Validate LifeGuard AI bilingual knowledge files."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent

STARTER_FILE = ROOT / "starter_qa.jsonl"

KNOWLEDGE_FILES = [
    "emergency.json",
    "cyber_safety.json",
    "government_services.json",
    "health_info.json",
]


def main():
    errors = []
    count = 0

    if not STARTER_FILE.exists():
        raise SystemExit("Missing starter_qa.jsonl")

    for line_no, line in enumerate(
        STARTER_FILE.read_text(encoding="utf-8").splitlines(), 1
    ):
        if not line.strip():
            continue

        try:
            row = json.loads(line)
        except json.JSONDecodeError as exc:
            errors.append(f"starter_qa.jsonl line {line_no}: {exc}")
            continue

        count += 1

        for key in (
            "id", "language", "question",
            "answer", "source", "review_status"
        ):
            if not row.get(key):
                errors.append(f"Line {line_no}: missing {key}")

        if row.get("language") not in ("hi", "en"):
            errors.append(f"Line {line_no}: invalid language")

        if not str(row.get("source", "")).startswith("https://"):
            errors.append(f"Line {line_no}: HTTPS source required")

    for filename in KNOWLEDGE_FILES:
        path = ROOT / filename

        if not path.exists():
            errors.append(f"{filename}: file missing")
            continue

        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError) as exc:
            errors.append(f"{filename}: invalid JSON: {exc}")
            continue

        if not isinstance(data.get("entries"), list):
            errors.append(f"{filename}: entries must be a list")
            continue

        for number, entry in enumerate(data["entries"], 1):
            if not entry.get("id"):
                errors.append(f"{filename}: entry {number} missing id")

            sources = entry.get("source_urls", [])

            if not sources or not all(
                isinstance(url, str) and url.startswith("https://")
                for url in sources
            ):
                errors.append(
                    f"{filename}: entry {number} needs HTTPS sources"
                )

            for lang in ("hi", "en"):
                part = entry.get(lang, {})

                if not part.get("question") or not part.get("answer"):
                    errors.append(
                        f"{filename}: entry {number} missing {lang} content"
                    )

    print(f"Starter Q&A checked: {count}")

    if errors:
        print("VALIDATION FAILED:")
        for error in errors:
            print("-", error)
        raise SystemExit(1)

    print("VALIDATION PASSED")
    print("Human review is still required before public release.")


if __name__ == "__main__":
    main()
