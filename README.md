# LifeGuard AI — Bilingual Knowledge + Hybrid RAG Prototype

Hindi + English safety-information prototype. **Not production-ready and not a trained foundation model.**

## Project folders
- `knowledge/` — emergency, cyber safety, government services and general health boundaries
- `dataset/` — bilingual starter Q&A seed data
- `evaluation/` — initial safety checks
- `training/` — validation, index building, hybrid retrieval, API server and tests
- `model/retrieval_index.json` — generated searchable index, not model weights

## Quick start (Python 3.10+, no third-party packages)
```bash
python training/validate_data.py
python training/build_index.py
python training/run_safety_tests.py
python -m unittest discover -s training -p 'test_*.py' -v
python training/retrieve.py "भारत में आपातकाल में क्या करें?"
```

## Run API locally
```bash
python training/api_server.py
```
Health: `GET /health`; question endpoint: `POST /api/ask` with `{"question":"..."}`.

Read `training/README.md` before adding data. Keep sources with factual answers and require human review before public release. This retrieval prototype does not train a language model or replace emergency, medical, cybercrime or government services.
