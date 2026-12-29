---
paths:
  - "agr_variant_indexer/**"
  - "agr_java_core/src/main/java/**/converter/variant/**"
  - "agr_java_core/src/main/java/**/VariantConfigHelper.java"
---

# Variant Indexer

Rules for `agr_variant_indexer`, which turns VCF files into documents for `variant_summary`, `sequence_summary` and `search_result`.

## How it works

Each species runs its own steps at the same time, and they all share one pool of threads that write to Elasticsearch:

```
VCF files → VCFReader → vcQueue → DocumentTransformer → objectQueue → JSONProducer → jsonQueue → RoutedBulkIndexer
                                                                                                 └ failures → RetryWorker
```

The species and their files are listed in `VariantFileSet.yaml`. Set `active: false` to leave one out locally, but never commit that.

## Queues and threads

- **Keep every queue bounded, and add to it with `put()`, so a fast step waits for a slow one.** An unbounded queue fills the memory.
- Each step ends when it reads an end marker, with one marker per thread. Only send them after the step before has finished. Never stop a thread by interrupting it, because the documents it still holds can be lost.
- When adding a step, send what is left in the current batch before the thread ends.
- The sizes of the queues, batches and thread pools multiply: per species, and all species run together. Estimate the memory before raising one, and set it in `VariantConfigHelper` or for a single species in `VariantFileSet.yaml`.

## Documents

- The transform and JSON code runs for every variant, more than a hundred million times in a full run. Don't log, call an API, compile a regex or create a mapper in it. Load lookups once before starting and pass them in.
- One variant becomes several documents, and one `sequence_summary` document per consequence. Every field added there is repeated many times, so check the effect on index size and memory.
- Pick the document's `CurationView` writer in `JSONProducer`. A new document type needs a writer, an `IndexName` and a branch there. A type without a branch is logged and dropped.
- Variants that the curation database already has are skipped, because `agr_indexer` writes those from its own data. Keep the two in step, so a variant appears once and looks the same either way.

## Errors

Documents that Elasticsearch rejects are retried and split into smaller batches by `RetryWorker`. When it gives up, it logs the error and the run goes on without those documents. Check the log for `cannot be retried further` and `MAX_SPLIT_DEPTH` after a change to documents or mappings.

## Testing

Don't run all species to test a change. Use one small species, and check the document counts of the three indexes against the previous run.
