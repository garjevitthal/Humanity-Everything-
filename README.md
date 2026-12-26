
# LifeGuard AI

Bilingual Hindi and English safety-information and knowledge retrieval prototype.

## Knowledge Modules

- emergency.json
- cyber_safety.json
- government_services.json
- health_info.json
- government_services.json

## AI Engine

- build_index.py
- rag_engine.py
- retrieve.py
- api_server.py

## Validation and Tests

- validate_data.py
- run_safety_tests.py
- test_rag.py

## Requirements

Python 3.10 or newer.

No third-party Python packages are required.

## Setup

Run all commands from the repository root.

```bash
python validate_data.py
python build_index.py
python run_safety_tests.py
python -m unittest -v test_rag.py
```

## Ask a Question

```bash
python retrieve.py "भारत में आपातकाल में क्या करें?"
```

## Run API

```bash
python api_server.py
```

Health endpoint:

`GET /health`

Question endpoint:

`POST /api/ask`

Example JSON:

```json
{
  "question": "भारत में साइबर अपराध की शिकायत कहाँ करें?"
}
```

## Safety

LifeGuard AI is not a trained foundation model.

It does not replace emergency services, doctors, or government authorities.

Emergency assistance in India: 112.

Financial cyber fraud: contact 1930 and the official cybercrime portal.

All knowledge records require human review before public release.
