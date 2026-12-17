# Running the indexer locally

1. Start Elasticsearch, as described in the [main README](../README.md).
2. Set `CURATION_API_URL`, and `CURATION_API_TOKEN` if it is needed, for the curation API to read from.
3. Build the indexer from the top level with `make indexer`.
4. Run it:

```
java -Xmn6g -Xms6g -jar agr_indexer/target/agr_indexer-jar-with-dependencies.jar
```

Each run creates new indexes with a timestamp in their names, and adds aliases such as `site_index` to them.

## Running only some indexers

Pass the names of the indexers to run:

```
java -Xmn6g -Xms6g -jar agr_indexer/target/agr_indexer-jar-with-dependencies.jar geneSummary alleleSummary
```

The names are in [IndexerConfig.java](src/main/java/org/alliancegenome/indexer/config/IndexerConfig.java).
