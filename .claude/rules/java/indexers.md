---
paths:
  - "agr_indexer/src/**/*.java"
---

# Site Indexers

Rules for `agr_indexer`. Documents and mappings are covered in `elasticsearch.md`.

## Adding an indexer

1. Extend `Indexer` and implement `index` and `startSingleThread`. Copy the closest existing indexer. `GeneSummaryIndexer` is a good start.
2. Register it in `IndexerConfig`. The type name there is what's passed on the command line to run only that indexer.
3. Set `runInParallel` to `false` only if it needs a lot of memory or combines all its data in memory. Those run one at a time, before the rest.
4. Override `customizeObjectMapper` to return the curation mapper, as almost every indexer does:

```java
@Override
protected ObjectMapper customizeObjectMapper(ObjectMapper objectMapper) {
	return RestConfig.config.getJacksonObjectMapperFactory().createObjectMapper();
}
```

## Fetching

- Prefer fetching all ids first and then the documents in batches of ids, as `GeneSummaryIndexer` does. Fetching by page number gets slower with every page.
- If you do fetch by page, include the last, partly filled page. The last page number is `total / pageSize`, so loop with `page <= maxPage`. Using `<` has silently dropped annotations before.
- Take the batch size from `indexerConfig.getBufferSize()`.
- Build documents in the curation API where possible. An indexer should fetch, clean and index, not assemble data from many calls.

## Index names and aliases

`IndexManager` handles these for both indexers:

- Each run creates new indexes with a timestamp in their names, such as `site_index_1797486317392`.
- **The normal alias, such as `site_index`, is added when the run starts, not when it finishes.** It isn't removed from older indexes, so on a cluster that still has one, queries return documents from both.
- When the run finishes, the new indexes are saved as a snapshot in S3, but only if `ES_INDEX_SUFFIX` is set. It names the snapshot repository, not the indexes. Leave it empty for local runs.
- A deployed run writes to a temporary Elasticsearch, not to the website's cluster. Afterwards `restoreSnapShot` loads the snapshot into that cluster, moves the aliases and deletes the old indexes in one step. If the restore fails, the website stays on the old indexes.

## Literature

The literature index has its own `category` field, which is the type of publication, such as `Research_Article`. It isn't our `category`, the document type. `LiteratureConverter` copies it to `referenceType`.

## Worker threads

- Take work with `pollFirst()` and stop when it returns `null`. Don't call `isEmpty()` and then `takeFirst()`: another thread can take the last item in between, and the indexer then hangs. Many existing indexers still do this, so don't copy that part.
- Worker threads share the indexer object. Don't keep per-batch data in its fields, and use thread-safe collections for anything shared.
- On an error, log it, call `ExceptionCatcher.report(e)` and exit with `System.exit(-1)`. An indexer that only logs the error finishes as if it had worked, with documents missing.

## Before indexing

- **Run `stripInternalOrObsoleteNotes` on the `relatedNotes` of every entity in the document, including nested ones such as the gene inside an annotation.** The curation API doesn't remove private notes here, and whatever is indexed becomes public.
- Leave out internal and obsolete records. Ask the curation API for public ones, and check the linked entities too.
- For documents sorted by species, call `setSpeciesOrder(buildSpeciesOrder(taxonCurie))`. The API relies on it to list the page's own species first.
- Clear fields that were only needed to build other documents, and do it after those documents are built. `AlleleSummaryIndexer` shows the order.
- `indexDocument` skips a document over 19 million characters and only logs it. If a change makes documents much larger, check for that message.

## Views

Not every document has a `@JsonView`, but when one does, it decides what is written:

- If the document has a view, pass it: `indexDocuments(index, documents, CurationView.VariantSummaryDocument.class)`. Without a view, every field is written.
- With a view, fields that don't have it are left out without an error.
- Data passes through JSON twice: when the curation API sends it, and when the indexer writes it. If both use a view, the field needs both. When a field is missing from the index, check both.
