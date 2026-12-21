# Changes that need a build: Flux 2.2.0

This branch (`feature/2.2.0-docs`) was prepared on a machine that cannot build Flux, because it has no access to the
internal Artifactory. The items below need a machine that can build.

**Remove this file and `release_notes.md` before the branch is merged.** They are in a commit of their own so that the
commit can be dropped.

## What is on this branch

Commit "Update docs for 2.2.0: version references and changes since 2.1.2":

- Version references set to 2.2.0 in `docs/getting-started.md`, `docs/import/embedder/embedder.md`,
  `docs/import/embedder/embedding-query.md`, `docs/spark-integration.md`, `docs/api.md` and
  `examples/client-project/build.gradle`.
- `docs/spark-integration.md`: Spark 4.2.1, with 4.2.0 as the minimum; Hadoop packages 3.5.0. The Hadoop packages
  are also updated in `CONTRIBUTING.md`.
- `docs/api.md`: Tika libraries 3.3.3.
- New sections in `docs/export/export-documents.md`, `docs/export/export-archives.md` and
  `docs/import/handling-errors.md` for URIs with a `..` path segment and for failures when finishing a file.
- `docs/export/specifying-path.md` and `docs/import/import-files/selecting-files.md`: SAS authentication for Azure Data
  Lake Storage is marked as added in 2.2.0.

`release_notes.md` holds the draft 2.2.0 release notes.

Nothing on this branch was rendered or built.

## 1. Regenerate the API javadoc (needs a build)

The published javadoc under `docs/assets/javadoc` predates the API changes made since 2.1.2. It has no page for
`ColumnNameStrategy` or `IncrementalWriteOptions`, and does not mention `skipDocument` or `uriTemplateHashValues`.

    ./gradlew updateJavadoc

This is the task described under "Updating the published Javadoc" in `CONTRIBUTING.md`. Commit the changed files under
`docs/assets/javadoc`. Then check that these appear:

- `com/marklogic/flux/api/ColumnNameStrategy.html`
- `com/marklogic/flux/api/IncrementalWriteOptions.html`
- `ClassifierOptions`: the method for `--classifier-skip-document`
- `SplitterOptions`: the methods for inheriting sidecar collections and permissions
- `WriteDocumentsOptions`: the method for `--uri-template-hash-values`
- `StructuredDataImporter`: `columnNameStrategy`

## 2. Render the docs site and check the new sections (needs Ruby and Jekyll)

    cd docs
    bundle exec jekyll serve

See "Testing the documentation locally" in `CONTRIBUTING.md`. Check at http://localhost:4000 :

- Exporting documents: the sections "URIs with parent directory segments" and "Failures when writing files", and the
  link from the first one to "Specifying a query".
- Exporting archives: the two new subsections, and that both links open the matching sections of the page for
  exporting documents (`#uris-with-parent-directory-segments` and `#failures-when-writing-files`).
- Handling errors: the list under "Retrying failed documents" renders as two bullets.

## 3. Release steps that this branch does not do

There is no `release/2.2.0` branch yet. These were part of earlier release preparation and are not docs edits.

- `gradle.properties`: `version=2.2-SNAPSHOT` and `connectorVersion=3.2-SNAPSHOT` have to become the released
  versions. The connector is being released from its `release/3.2.0` branch.
- `flux-cli/build.gradle`: `compileOnly "com.marklogic:marklogic-client-api:8.3-SNAPSHOT"`. The connector release uses
  Java Client 8.2.1, so this has to match.
- `NOTICE.txt` and `sbom.spdx.json` were regenerated for earlier releases. Dependencies that changed since 2.1.2:
  Spark 4.2.1, Tika 3.3.3, Jackson 2.21.8, Netty 4.2.20.Final, Log4j 2.26.1, Guava 33.8.0-jre, Bouncy Castle 1.87,
  snappy-java 1.1.10.12, lz4-java 1.12.1, Thrift 0.25.0, LangChain4j 1.21.0.
- The docs now name `marklogic-flux-2.2.0.zip`, `marklogic-flux-2.2.0-all.jar` and the
  `flux-embedding-model-*-2.2.0.jar` files. These exist once the release is built and published.

## 4. Check after the release is published

- `examples/client-project/build.gradle` now depends on `com.marklogic:flux-api:2.2.0` and
  `com.marklogic:flux-embedding-model-minilm:2.2.0`. It only resolves once those are published; build the example then.
- `docs/api.md` names the same `flux-api:2.2.0` dependency.

## Open pull requests that would change the release notes

None of these is merged, so none is in `release_notes.md`.

- #729 (MLE-27356, replaces #718): makes the names produced by `--column-name-strategy simple` safe for TDE and XPath.
  If it merges, extend the "Column name sanitization" line. Its docs are complete apart from one sentence in
  `aggregating-rows.md`, "names that follow SQL naming rules": a name such as `prénom` still needs backticks in
  `--where`, and reserved words are not changed. The version and Flux API note for the option is on this branch, in
  the opening of `sanitizing-column-names.md`, which that pull request does not change.
- #727 (MLE-35260): passes the session token of temporary credentials with `--s3-add-credentials`. It brings its own
  docs change. If it merges, add this line under "Configuration":
  `S3 temporary credentials: --s3-add-credentials now includes the session token of temporary AWS credentials, so
  --s3-session-token is no longer needed with it.`

Merged since this branch was created, and now in `release_notes.md`:

- #724 (MLE-35145): has Hadoop redact the Azure and S3 credentials that Flux sets. It is on `develop` but not on this
  branch, which is one commit behind; it changes no docs page.

## Left out on purpose

- The rejection of a DOCTYPE in MLCP archive metadata is not documented. The maintainer asked for that note to be
  removed from the connector change, so it was not added here either.
