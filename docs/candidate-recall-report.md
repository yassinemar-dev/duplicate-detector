# Phase 6.3 — Candidate Generation Recall Evaluation

Phase: 6.3  
Status: COMPLETE  
Evaluation type: candidate-generation recall only

## Evaluation setup

| Check | Value |
| --- | ---: |
| Configured embedding model | nomic-embed-text |
| Expected dimensions | 768 |
| Total customers | 950 |
| Customers with active production embedding | 950 |
| Customers missing active production embedding | 0 |
| Total embedding rows | 950 |
| Known duplicate relationships | 150 |
| duplicate_pairs | 0 |
| duplicate_reviews | 0 |
| Flyway version | V6 |

- Ground truth: all 150 customers with a non-null `original_id`, joined to an existing original customer.
- For each duplicate customer, the expected candidate is its known original customer.
- Candidate generation uses the existing pgvector `CandidateEmbeddingRepository.findSimilarCustomers(...)` query with the configured model, active-only filter, `minSimilarity` and `topK`.
- Real stored embeddings were used. No Ollama call was made, no embedding was generated or changed, and no database table was written.
- topK=100 was passed directly to the existing repository in evaluation-only code because the public endpoint intentionally caps topK at 50.
- The endpoint/hybrid rank table below is context only; it does not define candidate-generation recall.

## Candidate recall @K (minSimilarity=0.50)

| topK | Positives | Retrieved | Missed | Recall |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 150 | 150 | 0 | 1.0000 (100.00%) |
| 5 | 150 | 150 | 0 | 1.0000 (100.00%) |
| 10 | 150 | 150 | 0 | 1.0000 (100.00%) |
| 20 | 150 | 150 | 0 | 1.0000 (100.00%) |
| 50 | 150 | 150 | 0 | 1.0000 (100.00%) |
| 100 | 150 | 150 | 0 | 1.0000 (100.00%) |

## Recall by minSimilarity

| minSimilarity | recall@10 | recall@50 |
| ---: | ---: | ---: |
| 0.50 | 150/150 = 1.0000 (100.00%) | 150/150 = 1.0000 (100.00%) |
| 0.60 | 150/150 = 1.0000 (100.00%) | 150/150 = 1.0000 (100.00%) |
| 0.70 | 150/150 = 1.0000 (100.00%) | 150/150 = 1.0000 (100.00%) |

A higher `minSimilarity` can only remove candidates from the producing set, so recall is not expected to increase when this filter is raised.

## Raw pgvector rank distribution

At topK=100 and minSimilarity=0.50, rank is the 1-based position of the known original in the pgvector embedding-similarity ordering, before hybrid scoring.

| pgvector rank | Known originals | Share |
| --- | ---: | ---: |
| 1 | 150 | 1.0000 (100.00%) |
| 2-5 | 0 | 0.0000 (0.00%) |
| 6-10 | 0 | 0.0000 (0.00%) |
| 11-20 | 0 | 0.0000 (0.00%) |
| 21-50 | 0 | 0.0000 (0.00%) |
| 51-100 | 0 | 0.0000 (0.00%) |
| Not retrieved at topK=100 | 0 | 0.0000 (0.00%) |

## Endpoint/hybrid rank distribution (context only)

At minSimilarity=0.50, the existing `CandidateRetrievalService` was called with its maximum topK of 50. This shows how hybrid scoring reorders the same candidate set; it is not a hybrid-scoring recall or full-system recall result.

| endpoint rank | Known originals | Share |
| --- | ---: | ---: |
| 1 | 148 | 0.9867 (98.67%) |
| 2-5 | 2 | 0.0133 (1.33%) |
| 6-10 | 0 | 0.0000 (0.00%) |
| 11-20 | 0 | 0.0000 (0.00%) |
| 21-50 | 0 | 0.0000 (0.00%) |
| Not in endpoint topK=50 | 0 | 0.0000 (0.00%) |

## Positives missed at topK=100

Count: 0

None. Every known original was present in the pgvector topK=100 candidate set at minSimilarity=0.50.

## Recall type boundaries

- **Candidate-generation recall (evaluated here):** fraction of the 150 known originals returned by the pgvector candidate query for their duplicate customer at a given `minSimilarity` and `topK`.
- **Hybrid scoring recall (not evaluated as recall):** the endpoint reorders the candidate set by hybrid score, but this phase applies no duplicate classification threshold and persists no pairs. Endpoint ranks above are positional context only.
- **Full-system recall (not evaluated):** would require candidate generation, hybrid classification, duplicate-pair persistence, review outcome and merge behavior together. Pair-level candidate availability does not imply full-system recall.

## Interpretation

- At topK=10 / minSimilarity=0.50, candidate generation retrieved 150/150 known originals (1.0000 (100.00%)).
- At topK=50 / minSimilarity=0.50, candidate generation retrieved 150/150 known originals (1.0000 (100.00%)).
- At topK=100 / minSimilarity=0.50, candidate generation retrieved 150/150 known originals (1.0000 (100.00%)), leaving 0 missed positives.
- Raising minSimilarity from 0.50 to 0.70 changed recall@10 from 150/150 = 1.0000 (100.00%) to 150/150 = 1.0000 (100.00%) and recall@50 from 150/150 = 1.0000 (100.00%) to 150/150 = 1.0000 (100.00%).
- Candidate generation is sufficient for a pair only when the known original is present in the selected topK. This result establishes candidate-set availability, not final duplicate detection.
- No positive was missed at topK=100 at minSimilarity=0.50.

## Identified limitations and bottleneck

- The pgvector stage ranks by embedding similarity only. Strong name, email, phone or address signals cannot rescue a known original that is absent from the candidate set.
- The public endpoint caps topK at 50. topK=100 was evaluated only by calling the existing repository directly; the cap and defaults were not changed.
- This evaluation uses the known `original_id` relationships and assumes they are the ground truth for candidate availability.
- No duplicate classification threshold, persistence decision, review workflow or merge outcome was exercised here.

## Recommendation for the next phase

- Do not optimize candidate retrieval, change weights, thresholds, topK defaults, the model, dimensions or embeddings from this report alone.
- Use these candidate-generation recall numbers as an input to Phase 6.4 planning only.
- If any future phase needs positives beyond the current candidate set, treat that as a separately approved retrieval investigation rather than an incidental change here.

## Phase 6.3 sign-off

Phase: 6.3  
Status: COMPLETE  
Real embeddings used: YES  
Candidate-generation recall evaluated: YES  
Production code behavior changed: NO  
Production configuration changed: NO  
Embeddings modified: NO  
duplicate_pairs persisted: NO  
duplicate_reviews persisted: NO  
Flyway changed: NO  
Phase 6.4 started: NO
