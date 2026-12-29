# AGR Java Software

## Overview

Indexers, REST API and file generator behind the public website of the Alliance of Genome Resources (AGR), https://www.alliancegenome.org. The indexers read data from the curation API and from variant files, and write it to Elasticsearch. The API serves it from there to the website, and the file generator turns it into download files.

Nothing here is the source of truth. If the data itself is wrong, the fix usually belongs in `agr_curation` or in the submitted data.

Environments are `stage` (testing) and `production`.

## Tech Stack

- **All modules:** Java, Maven, Lombok, Jackson
- **API:** Quarkus, RESTEasy
- **Indexers, file generator and command-line tools:** plain Java programs, without Quarkus or dependency injection. Their `pom.xml` files exclude `io.quarkus` from `agr_java_core`, so keep that exclusion, and add it to any new module like these
- **Data store:** Elasticsearch, through the High Level REST Client. There is no SQL database
- **Curation API client:** Rescu, which builds a client from a Java interface
- **Variant files:** HTSJDK

Versions are in the root `pom.xml`.

## Modules

| Module | Purpose |
|---|---|
| `agr_java_core` | Shared code: configuration, Elasticsearch clients, index names, mappings and settings, document classes |
| `agr_indexer` | Builds the site indexes from the curation API. Each indexer is registered in `IndexerConfig` |
| `agr_variant_indexer` | Downloads variant (VCF) files and builds the variant indexes from them |
| `agr_api` | REST API for the website. It only reads from Elasticsearch |
| `agr_file_generator` | Writes the download files from Elasticsearch and uploads them to S3. Each file type is registered in `FileGeneratorConfig` |
| `agr_elasticsearch_util` | Command-line tool for managing indexes, aliases and snapshots |
| `agr_schema_validation` | Checks that JSON schema files are valid |

Every module except `agr_schema_validation` depends on `agr_java_core`, so a change there can affect all of them.

In `agr_api`, endpoints are defined in the `*RESTInterface` classes, controllers implement them and call services, and services query Elasticsearch directly or through a DAO.

## Architecture

```
curation API ──────────► agr_indexer ──────────┐
literature index ──────►                       ├──► Elasticsearch ──┬──► agr_api ──► website (agr_ui)
VCF files ─────────────► agr_variant_indexer ──┘                    └──► agr_file_generator ──► S3 downloads
```

### Indexes

The indexes are defined in the `IndexName` enum:

| Index | Written by | Contents |
|---|---|---|
| `site_index` | `agr_indexer` | Summaries, annotations and everything else behind the website's pages and tables |
| `search_result` | both indexers | Documents for site search and autocomplete |
| `variant_summary` | both indexers | Variant details |
| `sequence_summary` | both indexers | Alleles and variants with their sequence consequences |

- Each document has a `category` field that says what type it is.
- Where both indexers write to an index, their documents have to match. A change to one usually needs the same change in the other.
- Documents are never updated in place. Every run builds new indexes, so a changed document or mapping only shows up after the indexer has run again.

### Related repositories

| Repository | Relationship |
|---|---|
| `agr_curation` | Source of the data. Its `agr_curation_api` Maven artifact provides the entity, document and view classes used here. The version is `curation.version` in the root `pom.xml` |
| `agr_ui` | The website, and the main user of the API |

Many of the classes used here come from `agr_curation_api`, not from this repository. To change one of those, change it in `agr_curation`, and raise `curation.version` once it is released. To try an unreleased version, install it locally, but never commit a `curation.version` that isn't on Maven Central, because the build fails for everyone else.

## Build, Run and Test

Run these from the repo root:

| Command | Does |
|---|---|
| `make all` | Builds every module, without running tests |
| `make api`, `make indexer`, `make variant_indexer`, ... | Builds one module and what it depends on. The name is the module without `agr_` |
| `NET=stage make apirun` | Runs the API in dev mode on port 8080. It doesn't start without `NET`, the name of the environment |
| `mvn test -pl agr_api -am` | Unit tests |
| `make checkstyle` | Java style check |

- Build with Java 21. Newer versions can skip Lombok, and the build then fails with many `cannot find symbol` errors for `log`, getters and setters in files you didn't change.
- Before the first build, copy `agr_api/src/main/resources/application.properties.defaults` to `application.properties` in the same folder. The copy isn't committed, so add new API settings to the `.defaults` file.
- There is no `make test`. Make would treat `test` as a module name and fail.
- Only `agr_api` has tests. The `*IT` classes there aren't run by any build.
- To run only some of the indexers, pass their names from `IndexerConfig`, such as `java -jar agr_indexer/target/agr_indexer-jar-with-dependencies.jar geneSummary`.

### Configuration

Settings shared by all modules, such as `ES_HOST` and `CURATION_API_URL`, are defined in `ConfigHelper` with their defaults. They can be overridden with a `-D` system property, in `application.properties`, or with an environment variable, in that order.

- Check `ES_HOST` before running an indexer. It writes to whatever cluster that points to.
- The file generator uploads to S3 when it finishes. Set `SKIP_S3_UPLOAD=true` for local runs.

## Workflow

- Don't commit, push, create branches or open pull requests unless the user asks.
- Branch from `stage` and name the branch after the ticket only, such as `SCRUM-1234`. Pull requests go back into `stage`. Releases are pull requests from `stage` to `production`.
- Start commit messages and pull request titles with the ticket number, such as `SCRUM-1234 Fix allele search`.
- Keep each change to what the ticket asks for. Don't mix in unrelated fixes, refactoring or dependency upgrades. Raising `curation.version` is fine when the change needs it.
- Never commit passwords, tokens, personal email addresses, build output, IDE files or other generated files. This repository is public.
- Don't leave debug or temporary changes behind, such as a disabled indexer, an indexer limited to one gene, a lower memory setting or a SNAPSHOT version.
- **Before creating a pull request on GitHub, check the whole change against these rules with the `agr-code-review` skill.** Do it every time, even if the rules were already loaded while writing the code. Fix what it finds, and ask the user about anything you would leave as it is, before opening the pull request.
- In the pull request description, link the ticket, say what changed, and give a test plan that was actually run.
- Before calling work finished, run the tests and style checks for the code you changed, and report anything that failed or wasn't run.
- Merging into `stage` deploys the API and starts both indexers, whatever the change was.
- The API is deployed before the new indexes are finished. If it needs a new field, category or index, say so in the pull request, and make sure it still works with the old indexes until then.
