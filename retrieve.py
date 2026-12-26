
"""LifeGuard AI retrieval command-line tool."""
import re
import sys
from rag_engine import load_records


def tokens(text):
    return re.findall(r"[\w]+", text.casefold(), flags=re.UNICODE)


def search(query, limit=3):
    records = load_records()
    query_tokens = set(tokens(query))
    ranked = []

    for row in records:
        corpus = " ".join([
            row.get("question", ""),
            " ".join(row.get("keywords", [])),
            row.get("answer", "")
        ])

        words = set(tokens(corpus))
        score = len(query_tokens & words) / max(1, len(query_tokens))

        if score:
            ranked.append((score, row))

    ranked.sort(key=lambda item: item[0], reverse=True)

    return [
        row for _, row in ranked[:max(1, limit)]
    ]


if __name__ == "__main__":
    query = " ".join(sys.argv[1:]) or input(
        "Ask LifeGuard AI: "
    )

    results = search(query)

    if not results:
        print("Reliable answer not found in the Knowledge Base.")

    for row in results:
        print(f"\n[{row['language']}] {row['answer']}")
        print("Source:", row.get("source") or "Not supplied")
        print("Review:", row.get("review_status", "needs_human_review"))
