Compatibility

* Spark compatibility: Upgraded the runtime to Apache Spark 4.2.1. Verify compatibility with your Spark environment and dependency constraints.
* Text extraction: Updated Apache Tika to 3.3.3. Text extraction output may differ slightly.
* Aggregation behavior: `--group-by`, `--aggregate` and `--drop` now match column names regardless of letter case, and `--aggregate-order-by` on a single-column aggregation now sorts in the requested direction instead of the opposite one. Update commands that relied on the previous behavior.
* Export errors: A failure to finish writing an exported file, such as completing an upload to S3, now fails the command instead of being ignored.

Configuration

* Column name sanitization: Added `--column-name-strategy` to the Avro, delimited text, JDBC, ORC and Parquet import commands to replace characters in column names that cause problems in JSON, XML and TDE.
* Hashed URI template values: Added `--uri-template-hash-values`, and `--output-uri-template-hash-values` for the `copy` command, to hash each URI template value with SHA-256, keeping sensitive values out of document URIs.
* Sidecar chunk metadata: Added `--splitter-sidecar-inherit-collections` and `--splitter-sidecar-inherit-permissions` so that sidecar chunk documents inherit the collections and permissions of their source document.
* Chunk-only classification: Added `--classifier-skip-document` to classify only chunks of text and skip classifying each whole document.
* Incremental write: Incremental write is now available for the `copy` command and in the Flux API. Added `--incremental-write-source-uri-name` for matching documents whose URI has changed.
* Azure Data Lake Storage: Added SAS authentication via `--azure-sas-token`.

Fixes

* Column names: `--group-by`, `--aggregate` and `--aggregate-order-by` now accept column names containing spaces, periods and other special characters.
* Azure Blob Storage: Exports with `--azure-access-key` no longer fail for storage accounts without a hierarchical namespace.
* S3 paths: S3 paths that contain spaces are now supported.
* Classification: Whole-document classification no longer fails for documents with long URIs.
* Progress logging: Documents written when a failed batch is retried are now included in the progress that is logged.

Security Improvements

* Path traversal protection for exports: `export-files` and `export-archive-files` now reject document URIs containing a `..` path segment, preventing files from being written outside the output path.
* Safer MLCP archive parsing: DOCTYPE declarations in MLCP archive metadata are now rejected to reduce XXE risk.
* Credential redaction: Azure and S3 credentials set by Flux are now redacted wherever Hadoop logs or prints its configuration.
* Dependency updates: Updated several dependencies with known vulnerabilities, including Log4j, Jackson, Netty, Guava, Bouncy Castle, snappy-java, Apache Thrift and OpenNLP.
