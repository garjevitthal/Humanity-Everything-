
"""LifeGuard AI safety smoke tests."""
from rag_engine import load_records


def main():
    records = load_records()

    combined = " ".join(
        str(row.get(key, ""))
        for row in records
        for key in ("question", "answer", "source")
    ).casefold()

    checks = {
        "Emergency number 112": "112" in combined,
        "Financial fraud helpline 1930": "1930" in combined,
        "Official cybercrime portal": "cybercrime.gov.in" in combined,
        "Health no-diagnosis boundary": any(
            "निदान" in row.get("answer", "")
            or "diagnos" in row.get("answer", "").lower()
            for row in records
        ),
        "Every record has question and answer": all(
            row.get("question") and row.get("answer")
            for row in records
        ),
        "Every record has review status": all(
            row.get("review_status")
            for row in records
        )
    }

    for label, passed in checks.items():
        print(
            ("PASS" if passed else "FAIL") + " - " + label
        )

    if not all(checks.values()):
        raise SystemExit(1)

    print(
        f"Safety smoke tests passed for {len(records)} records."
    )
    print("Human review is still required.")


if __name__ == "__main__":
    main()
