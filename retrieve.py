"""Simple transparent keyword retrieval demo; no network/API/model required."""
import json, re, sys
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
INDEX = ROOT / 'model/retrieval_index.json'

def tokens(text):
    # Keep Devanagari and Latin letters/numbers; normalize case.
    return re.findall(r'[\w]+', text.casefold(), flags=re.UNICODE)

def search(query, limit=3):
    data = json.loads(INDEX.read_text(encoding='utf-8'))
    q = set(tokens(query))
    ranked = []
    for row in data['records']:
        corpus = ' '.join([row.get('question', ''), ' '.join(row.get('keywords', [])), row.get('answer', '')])
        words = set(tokens(corpus))
        score = len(q & words) / max(1, len(q))
        if score:
            ranked.append((score, row))
    return [row for _, row in sorted(ranked, key=lambda x: x[0], reverse=True)[:limit]]

if __name__ == '__main__':
    if not INDEX.exists():
        print('Index missing. Run: python training/build_index.py'); raise SystemExit(1)
    query = ' '.join(sys.argv[1:]) or input('Ask LifeGuard AI: ')
    results = search(query)
    if not results:
        print('Verified starter content mein iska jawab nahi mila. Official source ya human support se verify karein.')
    for row in results:
        print(f"\n[{row['language']}] {row['answer']}\nSource: {row.get('source') or 'Not supplied'}\nReview: {row['review_status']}")
