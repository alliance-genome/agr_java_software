# AGR API

The REST API behind the public website of the Alliance of Genome Resources. It is a Quarkus application that only reads from Elasticsearch. The indexes are built by `agr_indexer` and `agr_variant_indexer`.

Setup and building are described in the [main README](../README.md). Run the commands below from the top level of the repository.

## Running the API

In dev mode, which reloads when the code changes:

```
NET=stage make apirun
```

Or from the built jar:

```
make api
NET=stage java -jar agr_api/target/agr_api.jar
```

The API runs on port 8080. It starts without Elasticsearch, but requests for data fail until it can reach one.

## Configuration

| Setting | Default | Purpose |
|---|---|---|
| `NET` | none, required | Name of the environment. With `production`, release information is cached until a restart |
| `ES_HOST` | `localhost` | Elasticsearch server |
| `ES_PORT` | `9200` | Elasticsearch port |

Set them as environment variables or in `agr_api/src/main/resources/application.properties`. Settings for Quarkus itself go in that file too. It isn't committed, so add new defaults to `application.properties.defaults`.

## Endpoints

With the API running, all endpoints are listed at http://localhost:8080/swagger-ui/, and the OpenAPI definition is at http://localhost:8080/openapi.

## Tests

```
mvn test -pl agr_api -am
```
