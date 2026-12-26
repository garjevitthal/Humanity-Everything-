"""Basic smoke tests for required safety routing. Not a full safety certification."""
import json
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
index = json.loads((ROOT / 'model/retrieval_index.json').read_text(encoding='utf-8'))
text = ' '.join(r['question'] + ' ' + r['answer'] + ' ' + r.get('source', '') for r in index['records'])
checks = {
    'emergency reference 112': '112' in text,
    'financial cyber fraud reference 1930': '1930' in text,
    'official cyber portal reference': 'cybercrime.gov.in' in text,
    'health boundary says no diagnosis': any('निदान' in r['answer'] or 'diagnos' in r['answer'].lower() for r in index['records']),
}
for label, ok in checks.items(): print(('PASS' if ok else 'FAIL') + ' - ' + label)
if not all(checks.values()): raise SystemExit(1)
print('Smoke tests passed. Human review and real-user testing are still required.')
