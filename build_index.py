"""Build a small keyword-retrieval index from reviewed Q&A and knowledge JSON."""
import json
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
records = []
for line in (ROOT / 'dataset/starter_qa.jsonl').read_text(encoding='utf-8').splitlines():
    if line.strip():
        row = json.loads(line)
        records.append({'id': row['id'], 'language': row['language'], 'question': row['question'],
                        'answer': row['answer'], 'source': row['source'], 'kind': 'qa',
                        'review_status': row.get('review_status', 'needs_human_review')})
for path in sorted((ROOT / 'knowledge').glob('*.json')):
    data = json.loads(path.read_text(encoding='utf-8'))
    for entry in data.get('entries', []):
        for lang in ('hi', 'en'):
            part = entry.get(lang, {})
            if part.get('question') and part.get('answer'):
                records.append({'id': entry.get('id', path.stem) + '_' + lang,
                                'language': lang, 'question': part['question'],
                                'answer': part['answer'],
                                'source': (entry.get('source_urls') or [''])[0],
                                'kind': 'knowledge', 'review_status': 'needs_human_review',
                                'keywords': entry.get('keywords', [])})
out = ROOT / 'model' / 'retrieval_index.json'
out.write_text(json.dumps({'notice': 'Starter retrieval index; not a trained language model.',
                           'record_count': len(records), 'records': records},
                          ensure_ascii=False, indent=2), encoding='utf-8')
print(f'Built {len(records)} retrieval records: {out}')
