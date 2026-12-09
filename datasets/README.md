# Datasets

## `customers.csv`

Synthetic seed dataset used to develop and evaluate duplicate detection.
It contains **950 rows**:

- **800 distinct customers**
- **150 duplicates** of randomly selected customers (`is_seed_duplicate=true`)

No real personal data is used. Names are produced by Faker (`fr_FR`) with a
Moroccan name pool, and all contact details are fictional.

### Columns

| Column | Type | Description |
| --- | --- | --- |
| `id` | integer | Stable row id (1–950) |
| `full_name` | text | First and last name |
| `email` | text | Email address |
| `phone` | text | Phone number in French or Moroccan/international format |
| `address` | text | Street address |
| `city` | text | City |
| `is_seed_duplicate` | boolean | `true` for the 150 generated duplicates |
| `original_id` | integer / empty | Source customer id for duplicates; empty for originals |

`embedding` is intentionally absent: embeddings are generated later by
Ollama and stored in the `record_embeddings` table (not in the CSV). The
current local model is `nomic-embed-text` (768 dimensions); `bge-m3`
(1024 dimensions) is the long-term target.

### Duplicate noise

Each duplicate differs from its source in realistic ways:

- typos in the name (`Alexandrie Renault` → `Alexandrie Renaubt`,
  `Gabriel Poirier` → `Gabriml Poirier`),
- swapped first/last name (`Zakaria Haddadi` → `Haddadi Zakaria`),
- missing accents (`Amélie Merle` → `Amelie Merle`, `Éric Lesage` → `Eric Lesage`),
- phone reformatting (`06 06 49 56 93` → `+212 6 06 49 56 93`),
- abbreviated address (`avenue Claire Seguin` → `Av. Claire Seguin`),
- small email variations (`georges.dupuis@…` → `georges.dupuis+1@…`,
  domain changes, removed dots).

Some duplicates also have a missing accent in the city.

### Reproducibility

The generator uses fixed seeds (`SEED = 42`, Faker seed 42):

```bash
python3 scripts/generate_data.py
```

Expected file checksum for the checked-in dataset:

```text
sha256 01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52
```

### Loading

```bash
./scripts/load_data.sh
```

Expected result: `950` rows in `customers`, with `800` originals and `150`
seed duplicates. The loader applies migrations first and inserts only missing
ids; it never truncates or overwrites existing customer rows. See the root
`README.md` for verification queries.

### Validation ideas for later phases

- 150 known `(duplicate, original)` pairs provide ground truth for recall.
- The 800 originals can be used to measure false-positive candidates.
- Precision/recall should be reported per noise type once matching exists.
