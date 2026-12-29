---
name: elasticsearch
description: Query the Elasticsearch clusters behind the public website, read-only. Use to look at an index's mapping or documents, find out why a page, table or site search shows the wrong data, compare local, stage and production, check document counts after an indexer run, or check cluster health. Not for the curation system's search, which uses separate OpenSearch clusters.
argument-hint: "[question or query]"
allowed-tools: Read, Grep, Glob, Bash(curl -s *), Bash(jq *)
---

# Elasticsearch

Answer the question by querying the clusters with `curl`. If there are no arguments, ask what to look for.

## Clusters

| Environment | Variable |
|---|---|
| Local | `ES_LOCAL_URL` |
| Stage | `ES_STAGE_URL` |
| Production | `ES_PRODUCTION_URL` |

- The variables come from `.claude/settings.local.json` (see `.claude/settings.local.json.example`). If one is empty, ask the user to set it up.
- Use the environment the question is about. If it doesn't say, use stage, and say so in the answer.
- Never write a real hostname into a committed file.

## Read only

- Only send `GET` requests, and `POST` to `_search`, `_count`, `_analyze`, `_validate/query` or `_explain`. Never create, change or delete anything, even if you are asked to. Indexes are only changed by the indexers and `agr_elasticsearch_util`.
- These are live clusters, and production serves the public website. Set a `size` on every search, 10 unless more is needed, and list only the fields you need in `_source`. Documents can be very large.
- `sequence_summary` has hundreds of millions of documents. Filter before counting or grouping anything in it.

## Indexes

- Search by the names in `IndexName`: `site_index`, `search_result`, `variant_summary` and `sequence_summary`. These are aliases. The real indexes have the time they were built at the end, and change with every run.
- All of them except `site_index` cover two indexes, one from each indexer. To see which is which, look at the `site_snapshot` and `variant_snapshot` aliases: `curl -s "$ES_STAGE_URL/_cat/aliases?v&s=alias"`.
- Every document has a `category`. Filter on `category.keyword`, which works in all four indexes. Plain `category` can't be searched in `sequence_summary`.
- The `release_info` document in `site_index` says which release the data is for.
- Fields that aren't mapped are still in the document, but can't be searched. If a filter finds nothing, check the mapping before deciding that the data is missing.
- The data comes from the curation API and the VCF files. If a document is wrong, check the source before the indexer.

## Examples

```bash
# How many documents of each category
curl -s -H 'Content-Type: application/json' "$ES_STAGE_URL/site_index/_search" -d '{
	"size": 0,
	"aggs": { "categories": { "terms": { "field": "category.keyword", "size": 50 } } }
}' | jq -c '.aggregations.categories.buckets[] | [.key, .doc_count]'

# Mapping of one field
curl -s "$ES_STAGE_URL/site_index/_mapping/field/allele.primaryExternalId*" | jq

# One record by its id
curl -s -H 'Content-Type: application/json' "$ES_STAGE_URL/site_index/_search" -d '{
	"size": 1,
	"_source": ["category", "allele.primaryExternalId", "allele.alleleSymbol.displayText"],
	"query": { "bool": { "filter": [
		{ "term": { "category.keyword": "allele_summary" } },
		{ "term": { "allele.primaryExternalId.keyword": "MGI:1856425" } }
	] } }
}' | jq '.hits'
```

For an unexpected ranking, add `"explain": true` to the search. The boosts are described under "Site search" in `.claude/rules/java/api.md`.

## Report

- Start with the answer, and name the environment for every number.
- Show the query that proves it, with the variable and not the hostname.
- When comparing stage and production, give the release of each. Different releases have different data.
- Say what you couldn't check. Don't present a guess as a fact.
