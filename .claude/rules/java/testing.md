---
paths:
  - "agr_*/src/test/**"
---

# Testing

Only `agr_api` has tests. They are JUnit 4 unit tests without Quarkus, Elasticsearch or Mockito.

## Running tests

- `mvn test -pl agr_api -am` runs them from the repo root. Add `-Dtest=AlleleESServiceTest -Dsurefire.failIfNoSpecifiedTests=false` to run one class.
- The pull request build skips tests, so a green pull request says nothing about them. Run them yourself and report the result.
- Never change an assertion or remove a test just to make it pass.

## Writing tests

- Name the class `<Class>Test` and put it in the same package as the class it tests. Classes ending in `IT` aren't run by any build.
- Name each test after the behavior it checks, such as `rejectsAlleleViewerPagesAboveEndpointLimit`.
- Never connect to a real server. To test a service, extend it in the test and override the method that runs the query, so the test can check the query and return its own response. `AlleleESServiceTest` does this with `CapturingAlleleESService`.
- Check the query a service builds as well as what it returns: the category, the filters, the field paths and the sort.
- Use a mapper with the application's settings when a test depends on how JSON is read or written.
- Use `assertThrows` for errors, and check the message.
- Don't add `main` methods for trying things out.

## What needs a test

- Add tests for new or changed logic that can run without a server: parameter checks, query building, sorting, converters and translators.
- A bug fix gets a test that fails without the fix, where that is possible.
- Other modules have no test setup. If logic there needs a test, ask the user before adding one.

## Indexers and the file generator

These have no tests, so check them by running them against a local or development cluster, never `stage` or `production`. Run only the indexer you changed, then compare document counts and look at a few documents. Say in the pull request what was run. If nothing was, say that.
