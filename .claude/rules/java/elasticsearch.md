---
paths:
  - "agr_java_core/src/**/*.java"
  - "agr_indexer/src/**/*.java"
  - "agr_variant_indexer/src/**/*.java"
  - "agr_api/src/main/java/**/es/**/*.java"
  - "agr_api/src/main/java/**/service/**/*.java"
---

# Elasticsearch Documents and Mappings

## One change, several places

Adding or changing a field usually touches more than one of these. Check each:

1. The document class, here in `core/document` or in `agr_curation_api`
2. Its `@JsonView`, if the document uses one
3. The mapping, if the field is searched, filtered, sorted or counted
4. Both indexers, if both write to that index
5. The API queries and the file generator's field maps, which refer to fields by their path as a string. The compiler doesn't catch a wrong path, so search for the old name when renaming

A mapping or document change only takes effect after the indexers run again. Say so in the pull request.

## Documents

- Extend `ESDocument` and set `category` in the constructor. Use a new, unique name in `snake_case`, such as `gene_summary`.
- Site search documents also set `searchable = true`, and go in `search_result`.
- Where both indexers write the same kind of document, build it with the shared converters in `core/converter` so the results match.

## Mappings

Each index has its mapping in `IndexName`: `Mapping` for `site_index` and `search_result`, `VariantMapping` and `SequenceSummaryMapping` for the other two.

Use `FieldBuilder`. It adds extra versions of a field, each for one purpose:

| Need | Add | Use in queries |
|---|---|---|
| Exact match, filter or facet | `.keyword()` | `name.keyword` |
| Sort names that contain numbers | `.sortSmartAlpha()` | `name.sort` |
| Sort plain text, ignoring case | `.sortLowercase()` | `name.sort` |
| Autocomplete | `.autocomplete()` | `name.autocomplete` |

- Use only one of the two sort options on a field. Both create `.sort`.
- A facet or filter field must be `text` with `.keyword()`. A field of type `keyword` has no `.keyword` version, so the facet comes back empty without an error.
- Set `dynamic` to `false` on large nested objects, such as whole curation entities, and map only the fields that are queried. Otherwise every field in them is indexed. Fields that aren't mapped are still returned in results.
- Don't remove a mapped field without checking the API, the file generator and `agr_ui` for uses of it.

## Queries

- Look up ids with a `TermQueryBuilder` on the `.keyword` field, inside `filter`. A match on the plain text field splits the id into parts and can return other records. Some older services still do this.
- Put yes/no conditions in `filter`, and use `must` only when the condition should affect the ranking.
- Always filter on `category`, because `site_index` holds many document types.
- Use `IndexName` for the index, never its name as a string.
- Fetch only the fields you need when documents are large.

## Checking a real index

To see what an index actually contains, read it with `curl`, such as `curl -s "$ES_STAGE_URL/site_index/_mapping"`. An environment's index only shows what has been deployed and indexed there. The `elasticsearch` skill has more on querying these clusters.

- `ES_LOCAL_URL`, `ES_STAGE_URL` and `ES_PRODUCTION_URL` come from the developer's `.claude/settings.local.json` (see `.claude/settings.local.json.example`). If the variable is empty, ask the user to set it up.
- Only read from these clusters: `GET` requests, and `POST` to `_search` or `_count`.
- Never write a real hostname into a committed file.
- These variables are only for `curl`. The indexers and the API use `ES_HOST`.

## Clients

- Get clients from `EsClientFactory`, and don't create one per request or per batch.
- Whoever calls `getMustCloseSearchClient()` has to close it.
