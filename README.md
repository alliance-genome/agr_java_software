# agr_java_software

Indexers, REST API and file generator behind the public website of the Alliance of Genome Resources, https://www.alliancegenome.org.

The indexers read data from the curation API ([agr_curation](https://github.com/alliance-genome/agr_curation)) and from variant files, and write it to Elasticsearch. The API and the file generator read it from there.

## Modules

- **agr_java_core** - Shared library (configuration, Elasticsearch utilities, mappings, document classes)
- **agr_indexer** - Builds the site indexes from the curation API
- **agr_variant_indexer** - Builds the variant indexes from VCF files
- **agr_api** - REST API server for the website
- **agr_file_generator** - Writes the download files from Elasticsearch and uploads them to S3
- **agr_elasticsearch_util** - Command-line tool for indexes, aliases and snapshots
- **agr_schema_validation** - JSON schema validation

## Setup

1. Install Java 21, Maven and Docker.
2. Copy the API's default settings:
   `cp agr_api/src/main/resources/application.properties.defaults agr_api/src/main/resources/application.properties`
3. Build everything with `make all`, or one module with its name without `agr_`, such as `make api` or `make variant_indexer`.

## Elasticsearch

Everything except `agr_schema_validation` needs an Elasticsearch server. To start an empty one on port 9200:

```
docker network create curation
docker/run_elasticsearch
```

## Configuration

Settings are defined with their defaults in `ConfigHelper` in `agr_java_core`. Override them with a `-D` system property, in `application.properties`, or with an environment variable, in that order. The ones needed most often:

| Setting | Default | Purpose |
|---|---|---|
| `ES_HOST`, `ES_PORT` | `localhost`, `9200` | Elasticsearch server |
| `CURATION_API_URL` | `http://localhost:8080/api` | Curation API that the indexers read from |
| `CURATION_API_TOKEN` | empty | Token for the curation API |
| `SKIP_S3_UPLOAD` | `false` | Set to `true` to keep the generated files local |

## Running the API

1. Run `NET=stage make apirun`. The API doesn't start without `NET`.
2. Call an endpoint, such as `http://localhost:8080/api/gene/MGI:109583`. It only returns data if the indexes have been built or restored.

More details are in [agr_api/README.md](agr_api/README.md).

## Running the indexers

See [agr_indexer/README.md](agr_indexer/README.md).

## Tests and style

- `mvn test -pl agr_api -am` runs the unit tests.
- `make checkstyle` runs the style check that pull requests have to pass.

## Deploying

- Pull requests go into `stage`. GoCD watches that branch. After every merge it builds the Docker image, deploys the API to stage and starts both indexers.
- Production releases are pull requests from `stage` to `production`.
