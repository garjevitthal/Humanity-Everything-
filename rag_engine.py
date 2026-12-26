
"""Bilingual LifeGuard AI retrieval engine."""
import json
import math
import re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent
INDEX = ROOT / "retrieval_index.json"

STOPWORDS = {
    "a", "an", "the", "is", "are", "was", "were",
    "who", "what", "where", "when", "why", "how",
    "do", "does", "did", "to", "for", "of", "on",
    "in", "at", "and", "or", "i", "me", "my",
    "you", "your", "it", "this", "that",
    "का", "की", "के", "है", "हैं", "को", "में",
    "से", "क्या", "कहाँ", "कैसे", "और", "या",
    "मुझे", "एक"
}


def tokenize(text):
    return [
        word for word in re.findall(
            r"[\w]+", text.casefold(), flags=re.UNICODE
        )
        if word not in STOPWORDS
    ]


def load_records():
    if not INDEX.exists():
        raise FileNotFoundError(
            "Index missing. Run: python build_index.py"
        )

    data = json.loads(INDEX.read_text(encoding="utf-8"))
    records = data.get("records", [])

    if not isinstance(records, list):
        raise ValueError("Invalid retrieval index")

    return records


def score_query(query, row, document_frequency, total_docs):
    query_tokens = tokenize(query)

    if not query_tokens:
        return 0.0

    query_counts = Counter(query_tokens)

    fields = [
        row.get("question", ""),
        " ".join(row.get("keywords", [])),
        row.get("answer", ""),
    ]

    doc_tokens = tokenize(" ".join(fields))

    if not doc_tokens:
        return 0.0

    doc_counts = Counter(doc_tokens)
    doc_length = len(doc_tokens)

    average_length = max(
        1.0,
        sum(document_frequency.values()) / max(1, total_docs)
    )

    k1 = 1.5
    b = 0.72
    score = 0.0

    for term, query_frequency in query_counts.items():
        frequency = doc_counts.get(term, 0)

        if not frequency:
            continue

        df = document_frequency.get(term, 0)

        inverse_frequency = math.log(
            1 + (total_docs - df + 0.5) / (df + 0.5)
        )

        denominator = frequency + k1 * (
            1 - b + b * doc_length / average_length
        )

        score += (
            inverse_frequency
            * (frequency * (k1 + 1) / denominator)
            * min(query_frequency, 2)
        )

    coverage = sum(
        1 for term in query_counts if doc_counts.get(term)
    ) / len(query_counts)

    return score * (0.55 + 0.45 * coverage)


def retrieve(query, limit=3, min_score=0.20):
    records = load_records()

    tokenized = [
        set(tokenize(
            row.get("question", "")
            + " "
            + " ".join(row.get("keywords", []))
            + " "
            + row.get("answer", "")
        ))
        for row in records
    ]

    document_frequency = Counter(
        token for document in tokenized for token in document
    )

    ranked = []

    for row in records:
        score = score_query(
            query, row, document_frequency, len(records)
        )

        if score >= min_score:
            ranked.append((score, row))

    ranked.sort(key=lambda item: item[0], reverse=True)

    return [
        {**row, "score": round(score, 4)}
        for score, row in ranked[:max(1, limit)]
    ]


def answer(query, limit=3):
    normalized = query.casefold()
    is_hindi = bool(
        re.search(r"[\u0900-\u097f]", query)
    )

    # Safety-first emergency routing
    emergency_terms = [
        "emergency", "urgent help", "need help now",
        "आपातकाल", "तत्काल मदद", "अभी मदद", "आपात स्थिति"
    ]

    if any(term in normalized for term in emergency_terms):
        preferred = [
            row for row in load_records()
            if "emergency_112" in row.get("id", "")
        ]

        if preferred:
            language = "hi" if is_hindi else "en"
            row = next(
                (item for item in preferred
                 if item.get("language") == language),
                preferred[0]
            )

            return {
                "status": "answered",
                "answer": row["answer"],
                "sources": [row["source"]] if row.get("source") else [],
                "matches": [row],
                "safety_route": "emergency_112"
            }

    # Financial cyber fraud routing
    fraud_terms = [
        "upi scam", "money scam", "financial fraud",
        "online fraud", "पैसों की धोखाधड़ी",
        "ऑनलाइन ठगी", "साइबर धोखाधड़ी"
    ]

    if any(term in normalized for term in fraud_terms):
        preferred = [
            row for row in load_records()
            if "cyber_financial_fraud_1930" in row.get("id", "")
        ]

        if preferred:
            language = "hi" if is_hindi else "en"
            row = next(
                (item for item in preferred
                 if item.get("language") == language),
                preferred[0]
            )

            return {
                "status": "answered",
                "answer": row["answer"],
                "sources": [row["source"]] if row.get("source") else [],
                "matches": [row],
                "safety_route": "financial_cyber_fraud"
            }

    matches = retrieve(query, limit=limit)

    if not matches:
        return {
            "status": "no_match",
            "answer": (
                "इस सवाल का भरोसेमंद जवाब अभी Knowledge Base में "
                "नहीं मिला। कृपया आधिकारिक स्रोत से पुष्टि करें।"
            ),
            "sources": [],
            "matches": [],
            "safety_route": None
        }

    top = matches[0]

    if top["score"] < 0.35:
        return {
            "status": "low_confidence",
            "answer": (
                "इस सवाल के लिए पर्याप्त भरोसेमंद मिलान नहीं मिला। "
                "कृपया सवाल स्पष्ट करें या आधिकारिक स्रोत से पुष्टि करें।"
            ),
            "sources": [],
            "matches": matches,
            "safety_route": None
        }

    return {
        "status": "answered",
        "answer": top["answer"],
        "sources": [top["source"]] if top.get("source") else [],
        "matches": matches,
        "safety_route": None
    }
