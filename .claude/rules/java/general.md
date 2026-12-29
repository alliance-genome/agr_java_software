---
paths:
  - "agr_*/src/**/*.java"
---

# General Java Rules

These apply to every module. Formatting is covered in `style.md`.

## Reuse before writing

- Look for existing code first, especially in `agr_java_core`, in the base class, and in similar classes next to the one you are changing. Don't override a method just to repeat what the base class does.
- Don't copy logic from one class to another. Move it somewhere both can use it, which is `agr_java_core` when two modules need it.
- Use the entity, document and view classes from `agr_curation_api`. Don't recreate them here. If one is missing something, tell the user it needs a change in `agr_curation`.
- Don't invent annotations or marker interfaces to switch behavior on or off.

## JSON

Never create an `ObjectMapper`, `JsonMapper` or `YAMLMapper` of your own. Differently configured mappers write the same object differently. Use:

| Where | Mapper |
|---|---|
| `agr_api` | `@Inject ObjectMapper` |
| Everywhere else | `RestConfig.createObjectMapper()` |
| Smile, the binary format | `RestConfig.createSmileObjectMapper()` |

- To change what gets written, use a `@JsonView` or a serializer on the field, not another mapper.
- When every field of a class has the same `@JsonView`, put it on the class instead. Never put it on a setter.

## Symbols and names

Curation names and symbols come in two forms:

| Field | Example | Use for |
|---|---|---|
| `formatText` | `Prrc2b<Gt(E174G09)Wrst>` | Matching, comparing and building keys |
| `displayText` | `Prrc2b<sup>Gt(E174G09)Wrst</sup>` | Showing on a page |

A `<sup>` tag in `formatText` is a mistake in the submitted data. Report it, and don't correct the value here.

## Naming

- Names say what the code does. Don't use abbreviations or single-letter variables.
- Follow the pattern of similar classes: `...Indexer`, `...Service`, `...ESDAO`, `...Document`, `...FileGenerator`, and `...Helper` for helpers.
- Name booleans positively: `isRunning`, not `isNotRunning`.
- When a method's parameter or behavior changes, rename the method to match.
- Avoid several boolean parameters in a row, such as `load(id, true, false, true)`. Use separate methods or an enum.

## Imports and class layout

- Always import a class and use its simple name. Never write the full package name in the code, including in tests, casts, generics and method signatures. The only exception is two classes with the same simple name in one file.
- Put fields and constants at the top of the class.
- Give each class one responsibility. A new converter or translator gets its own class.
- Use `Map`, `List` and `Set` in method signatures, not `HashMap` or `ArrayList`, and `java.time` types for dates.
- Use Lombok's `@Data`, `@Getter` and `@ToString` instead of writing those methods by hand.

## Constants and configuration

- Use an existing constant or enum, such as `IndexName` or `Category`, instead of a literal. If a literal is used in more than one class, add a constant and replace the other uses.
- Get species, data providers and other reference data from the curation API or the indexes. Don't hardcode them or create an enum for them.
- Add new settings to `ConfigHelper`, or `VariantConfigHelper` for the variant indexer: the name in `Constants`, a default, and a getter. Don't read environment variables anywhere else.
- Defaults must be safe on a developer's machine: local servers and development buckets, never production.
- Keep related settings the same across similar classes, such as timeouts and batch sizes, unless there is a reason not to.

## Errors

- Never swallow an exception, and never log one and then carry on with `null` or an empty result. Handle it, or let it reach the caller.
- The indexers and file generator must fail loudly. A run that stops is better than one that finishes with data missing.
- In those programs, report errors with `ExceptionCatcher.report(e)`.
- When logging an error, pass the exception itself, `log.error("Failed to load genes", e)`, not just `e.getMessage()`.

## Logging

- Use Lombok's `@Slf4j`, or the logger the class already has.
- **Never commit `System.out.println`, `System.err.println` or `printStackTrace`**, including in tests. Checkstyle doesn't catch these here. The one exception is `agr_elasticsearch_util`, which prints its results to the terminal.
- **Never put `log.info()` in a loop that can run thousands of times**, or in a method called from one. The indexes hold millions of documents. Use `log.debug()` there, or log one summary after the loop.
- To change a log level for one run, set the environment variable named in the module's `log4j2.xml`, such as `DEFAULT_LOG_LEVEL=DEBUG`. Don't commit a changed default.
- To show the progress of a long loop, use `ProcessDisplayHelper`. It logs at most once every 30 seconds by default.

## Performance

- Fetch in batches, never one record at a time in a loop.
- Use a `Set` or `Map` for repeated lookups, not a search through a list.
- Don't fetch the same data or read the same file twice.
- Don't load everything into memory when it can be handled in batches.

## Making changes

- Fix the cause of a problem, not just the symptom. If the cause is in the curation data or API, say so instead of working around it here.
- Don't add features nobody asked for.
- Don't mix a refactor with a change in behavior, unless the user asked for both.
- Remove code you make unused. Don't leave commented-out code or empty stub methods, including commented-out entries in `IndexerConfig`.
- If a rule or fix applies to several similar classes, such as a group of indexers, apply it to all of them or tell the user which ones you left out.
- Before changing a base class or anything in `agr_java_core`, check every module that uses it. Tell the user about anything that could break.
- Existing code breaks some of these rules. Follow the rules in new and changed code. In a method you are changing, also fix full package names and missing braces that are already there. Leave the rest of the file alone.
