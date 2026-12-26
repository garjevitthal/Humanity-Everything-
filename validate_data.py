"""Validate LifeGuard AI bilingual starter data. Uses only Python standard library."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
errors = []
count = 0
for line_no, line in enumerate((ROOT / 'dataset/starter_qa.jsonl').read_text(encoding='utf-8').splitlines(), 1):
    if not line.strip():
        continue
    try:
        row = json.loads(line)
    except json.JSONDecodeError as exc:
        errors.append(f'starter_qa.jsonl:{line_no}: invalid JSON: {exc}')
        continue
    count += 1
    for key in ('id', 'language', 'question', 'answer', 'source', 'review_status'):
        if not row.get(key):
            errors.append(f'starter_qa.jsonl:{line_no}: missing {key}')
    if row.get('language') not in ('hi', 'en'):
        errors.append(f'starter_qa.jsonl:{line_no}: language must be hi or en')
    if row.get('source', '').startswith('http') is False:
        errors.append(f'starter_qa.jsonl:{line_no}: source must be a URL')

for path in sorted((ROOT / 'knowledge').glob('*.json')):
    try:
        data = json.loads(path.read_text(encoding='utf-8'))
    except Exception as exc:
        errors.append(f'{path.name}: invalid JSON: {exc}')
        continue
    if not isinstance(data.get('entries'), list):
        errors.append(f'{path.name}: entries must be a list')

print(f'Q&A rows checked: {count}')
if errors:
    print('VALIDATION FAILED:')
    print('\n'.join('- ' + e for e in errors))
    raise SystemExit(1)
print('Validation passed. Human review is STILL required before publishing.')
