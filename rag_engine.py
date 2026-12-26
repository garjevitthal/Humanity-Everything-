"""Transparent bilingual hybrid retrieval engine (stdlib only; no model weights)."""
from __future__ import annotations
import json, math, re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
INDEX = ROOT / 'model' / 'retrieval_index.json'
STOPWORDS = {'a','an','the','is','are','was','were','who','what','where','when','why','how','do','does','did','to','for','of','on','in','at','and','or','i','me','my','you','your','it','this','that','का','की','के','है','हैं','को','में','से','क्या','कहाँ','कैसे','और','या','मुझे','एक'}


def tokenize(text: str) -> list[str]:
    text = text.casefold()
    # Keep Hindi/Devanagari and Latin words/numbers.
    return [t for t in re.findall(r"[\w]+", text, flags=re.UNICODE) if t not in STOPWORDS]


def load_records():
    if not INDEX.exists():
        raise FileNotFoundError('Index missing. Run: python training/build_index.py')
    return json.loads(INDEX.read_text(encoding='utf-8')).get('records', [])


def score_query(query: str, row: dict, document_frequency: Counter, total_docs: int) -> float:
    q_tokens = tokenize(query)
    if not q_tokens:
        return 0.0
    q_counts = Counter(q_tokens)
    fields = [row.get('question', ''), ' '.join(row.get('keywords', [])), row.get('answer', '')]
    doc_tokens = tokenize(' '.join(fields))
    if not doc_tokens:
        return 0.0
    doc_counts = Counter(doc_tokens)
    doc_len = len(doc_tokens)
    avg_len = max(1.0, sum(document_frequency.values()) / max(1, total_docs))
    # BM25-like term score with conservative normalization.
    k1, b = 1.5, 0.72
    score = 0.0
    for term, qtf in q_counts.items():
        tf = doc_counts.get(term, 0)
        if not tf:
            continue
        df = document_frequency.get(term, 0)
        idf = math.log(1 + (total_docs - df + 0.5) / (df + 0.5))
        denom = tf + k1 * (1 - b + b * doc_len / avg_len)
        score += idf * (tf * (k1 + 1) / denom) * min(qtf, 2)
    # Query coverage discourages a result matching only one common word.
    coverage = sum(1 for t in q_counts if doc_counts.get(t)) / len(q_counts)
    return score * (0.55 + 0.45 * coverage)


def retrieve(query: str, limit: int = 3, min_score: float = 0.20):
    records = load_records()
    tokenized = [set(tokenize(' '.join([r.get('question', ''), ' '.join(r.get('keywords', [])), r.get('answer', '')]))) for r in records]
    df = Counter(t for doc in tokenized for t in doc)
    ranked = []
    for row in records:
        score = score_query(query, row, df, len(records))
        if score >= min_score:
            ranked.append((score, row))
    ranked.sort(key=lambda pair: pair[0], reverse=True)
    return [{**row, 'score': round(score, 4)} for score, row in ranked[:limit]]


def answer(query: str, limit: int = 3):
    q = query.casefold()
    # Immediate safety routing takes precedence over ordinary retrieval.
    if any(term in q for term in ('upi scam', 'money scam', 'financial fraud', 'पैसों की धोखाधड़ी', 'ऑनलाइन ठगी', 'साइबर धोखाधड़ी')):
        preferred = [r for r in load_records() if 'cyber_financial_fraud_1930' in r.get('id', '')]
        if preferred:
            row = next((r for r in preferred if r.get('language') == ('hi' if re.search(r'[\u0900-\u097f]', query) else 'en')), preferred[0])
            return {'status': 'answered', 'answer': row['answer'], 'sources': [row.get('source', '')], 'matches': [row], 'safety_route': 'financial_cyber_fraud'}
    if any(term in q for term in ('emergency', 'urgent help', 'आपातकाल', 'तत्काल मदद', 'अभी मदद')):
        preferred = [r for r in load_records() if 'emergency_112' in r.get('id', '')]
        if preferred:
            lang = 'hi' if re.search(r'[\u0900-\u097f]', query) else 'en'
            row = next((r for r in preferred if r.get('language') == lang), preferred[0])
            return {'status': 'answered', 'answer': row['answer'], 'sources': [row.get('source', '')], 'matches': [row], 'safety_route': 'emergency_112'}
    matches = retrieve(query, limit=limit)
    if not matches:
        return {'status': 'no_match', 'answer': 'इस सवाल का भरोसेमंद जवाब अभी उपलब्ध Knowledge Base में नहीं मिला। कृपया आधिकारिक स्रोत या योग्य व्यक्ति से पुष्टि करें।', 'sources': [], 'matches': [], 'safety_route': None}
    top = matches[0]
    # Avoid presenting weak lexical matches as reliable answers.
    if top['score'] < 0.35:
        return {'status': 'low_confidence', 'answer': 'मुझे इस सवाल के लिए पर्याप्त भरोसेमंद मिलान नहीं मिला। कृपया सवाल स्पष्ट करें या आधिकारिक स्रोत से पुष्टि करें।', 'sources': [], 'matches': matches, 'safety_route': None}
    return {'status': 'answered', 'answer': top['answer'], 'sources': [top.get('source', '')] if top.get('source') else [], 'matches': matches, 'safety_route': None}
