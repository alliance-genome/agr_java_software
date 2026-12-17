---
paths:
  - "agr_api/src/main/**"
---

# REST API

Rules for `agr_api`. Queries are covered in `elasticsearch.md`.

## Layers

| Layer | Does |
|---|---|
| `rest/interfaces/*RESTInterface` | Defines the paths, parameters and API documentation |
| `controller/*Controller` | Reads the parameters, checks them, calls a service, builds the response |
| `service/*ESService`, `es/dao/*ESDAO` | Build and run the Elasticsearch queries |
| `translators/tdf` | Turn results into the rows of a download |

- Put annotations such as `@GET`, `@Path` and `@Parameter` on the interface only.
- Keep queries out of controllers.
- Inject services and the `ObjectMapper` with `@Inject`.
- Classes with `@Provider`, such as `RestErrorExceptionMapper`, are found by the framework. They look unused, but don't delete them.

## Endpoints

- **The API is public and used by more than `agr_ui`.** Don't rename or remove an endpoint, parameter or response field without asking the user. Adding one is safe.
- Copy the parameter names of similar endpoints: `limit`, `page`, `sortBy`, and `filter.<name>` for filters.
- Describe every endpoint and parameter with `@Operation` and `@Parameter`.
- Return tables as a `JsonResultResponse`, with the total and the request duration set.
- Many tables have a matching `/download` endpoint. When you add or change a filter, sort option or column, do the same in both.

## Tables

- Build the `Pagination` from the parameters, then check `pagination.hasErrors()` and throw a `RestErrorException`. Pages start at 1.
- Use `addFilterOption` with the field's path in the document. How the path is written decides how it matches:

| Path | Match |
|---|---|
| Ends in `.keyword` | Exact, including upper and lower case |
| A yes/no field listed in `isBooleanField` in `ESService` | True or false |
| Anything else | Contains each word |

- A value with `|` in it matches any of the parts exactly, so that filter needs a `.keyword` path.
- Add new yes/no fields to `isBooleanField` when their name doesn't already match.
- Give every table a default sort, and end it with a unique field such as an id, so rows don't move between pages.
- For tables with rows from several species, sort the page's own species first with `speciesOrder`.
- Elasticsearch refuses to return rows past `max_result_window`: 250,000 for `site_index` and `search_result`, 150,000 for `variant_summary` and `sequence_summary`. Download endpoints that ask for all rows in one request have to keep their limit within that number.

## Site search

`SearchService` builds the query for site search, and `SearchHelper` lists the fields it searches and returns.

- The boosts that decide the ranking are in `SearchService.buildBoostFunctions`. Autocomplete uses them too, so a change there affects both.
- Site search applies them twice: in the query, and again when the top results are re-ranked.
- A search without any text is ranked separately: by popularity first, then with its own list of boosts in `buildRescorer`.
- To add a facet, add the field to `categoryFilters` in `SearchHelper`, under each category that needs it. That covers the counts and the filter. The field needs a `.keyword` version in the mapping. Add it to `responseFields` only if the search results have to show it.
- After changing a boost or a search field, compare the top results of a few known searches before and after, such as a gene symbol, an id and a disease name. Put the comparison in the pull request.

## Errors

- Throw a `RestErrorException` for invalid input or a missing record. It returns status 400 and a message as JSON.
- Don't return `null` or an empty list when a query fails. The page then looks as if there is no data. Log the error and throw.
- Write messages for the person using the website. Don't include a stack trace or internal names.

## Caching

Some reference data, such as the species list, is kept in static fields until the API restarts. It doesn't notice when new indexes go live, so only cache data that rarely changes, and never cache an empty or failed result.

## Depending on new data

The API is deployed before the new indexes are ready. When a change needs a new field, category or index, the API must still work without it: no errors, and the rest of the page still loads. Name the dependency in the pull request.
