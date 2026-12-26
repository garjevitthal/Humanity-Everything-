
"""Build LifeGuard AI retrieval index from root-level knowledge files."""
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
OUTPUT_FILE = ROOT / "retrieval_index.json"


def main():
    records = []

    if not STARTER_FILE.exists():
        raise FileNotFoundError("starter_qa.jsonl is missing")

    for line_no, line in enumerate(
        STARTER_FILE.read_text(encoding="utf-8").splitlines(), 1
    ):
        if not line.strip():
            continue

        row = json.loads(line)
        records.append({
            "id": row["id"],
            "language": row["language"],
            "question": row["question"],
            "answer": row["answer"],
            "source": row["source"],
            "kind": "qa",
            "review_status": row.get(
                "review_status", "needs_human_review"
            ),
            "keywords": row.get("keywords", []),
        })

    for filename in KNOWLEDGE_FILES:
        path = ROOT / filename

        if not path.exists():
            raise FileNotFoundError(
                f"Required knowledge file missing: {filename}"
            )

        data = json.loads(path.read_text(encoding="utf-8"))

        for entry in data.get("entries", []):
            for lang in ("hi", "en"):
                part = entry.get(lang, {})

                if part.get("question") and part.get("answer"):
                    records.append({
                        "id": f'{entry.get("id", path.stem)}_{lang}',
                        "language": lang,
                        "question": part["question"],
                        "answer": part["answer"],
                        "source": (
                            entry.get("source_urls") or [""]
                        )[0],
                        "kind": "knowledge",
                        "review_status": "needs_human_review",
                        "keywords": entry.get("keywords", []),
                    })

    payload = {
        "notice": "LifeGuard AI bilingual retrieval index. Not model weights.",
        "record_count": len(records),
        "records": records,
    }

    OUTPUT_FILE.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    print(f"SUCCESS: Built {len(records)} records.")
    print(f"Index: {OUTPUT_FILE}")


if __name__ == "__main__":
    main()
