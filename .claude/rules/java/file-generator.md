---
paths:
  - "agr_file_generator/**"
---

# File Generator

Rules for `agr_file_generator`, which writes the public download files from Elasticsearch.

## The files are a public format

Other groups read these files with their own scripts. Don't rename, remove or reorder columns, and don't change a file name or header, unless the ticket asks for it. Put new columns at the end. Point out every format change in the pull request.

## Adding a file type

1. Add an entry to `FileGeneratorConfig`: index, categories, formats, species (`mods`), field map, readme, page size and number of threads.
2. Extend `FileGenerator` and call `scrollAndWrite()` from `generate()`.
3. Add the description shown in the file header to `resources/readmes`, and keep it up to date when columns change.

Use the existing methods instead of changing `FileGenerator` for one file type:

| Override | To |
|---|---|
| `shouldEmit` | Leave out documents |
| `customizeRow` | Add or change values before writing |
| `customizeRows` | Turn one document into several rows |
| `taxonPath`, `rowTaxonPath` | Say where the species is, in the document or in each row |
| `additionalTaxonCuries` | Write a row to the files of more than one species |
| `additionalSourceIncludes` | Fetch fields that aren't in the field map |
| `headerSubstitutions`, `extraHeaderLines` | Add to the header |

`customizeRows` only applies to TSV, TXT and mapped JSON. Raw JSON and VCF always write the whole document.

## Species

- **Rows go to species files by taxon, never by data provider.** A provider can submit data for a species that isn't its own.
- A species only gets a file if it is in the `mods` list of that entry. Rows of other species are left out of the species files without an error. Combined files contain every row.
- Get species names from `SpeciesLookup`, which reads them from the curation API.

## Fields

- The field map links each column to a path in the document. A wrong path gives an empty column, not an error, so check the output for columns that are empty in every row.
- If `customizeRow` reads a field that isn't in the field map, add it to `additionalSourceIncludes`. Otherwise it is never fetched, unless the type also writes raw JSON or VCF.

## Memory

The page sizes in `FileGeneratorConfig` differ on purpose, so that a page stays near 4 MB. All generators run together in one program. Don't make them the same, and lower the size if the documents grow.

## Errors

- A failed row stops the whole run. Keep it that way, because a partial file must never be uploaded.
- Open files through the existing writers, which close and compress them properly.

## Testing

- Set `SKIP_S3_UPLOAD=true`, and pass the entry's name, such as `Gene`, to run one generator.
- Compare row counts and a few rows per species with the current public file, and explain any difference. A difference often comes from the data, so check that before changing the generator.
- Check VCF output with `VcfValidator` in `tools`.
