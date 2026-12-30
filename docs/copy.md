---
layout: default
title: Copying Data
nav_order: 6
---

Flux supports copying documents and their associated metadata from one database to another.

## Table of contents
{: .no_toc .text-delta }

- TOC
{:toc}

## Usage

Similar to the commands for [exporting documents](export/export-documents.md), the `copy` command requires that you 
specify the documents you wish to copy, along with connection information for the MarkLogic database you wish to read
from.

The following options control which documents are read from MarkLogic:

| Option | Description | 
| --- |--- |
| `--collections` | Comma-delimited sequence of collection names. |
| `--directory` | A database directory for constraining on URIs. |
| `--options` | Name of a REST API search options document; typically used with a string query. |
| `--query` | A structured, serialized CTS, or combined query expressed as JSON or XML. |
| `--string-query` | A string query utilizing MarkLogic's search grammar. |
| `--uris` | Newline-delimited sequence of document URIs to retrieve. |

You must specify at least one of `--collections`, `--directory`, `--query`, `--string-query`, or `--uris`. You may specify any
combination of those options as well, with the exception that `--query` will be ignored if `--uris` is specified.

If you use `--query` to select documents, please see [the guide on exporting documents](export/export-documents.md) for
more information and examples of the types of values you can provide to `--query`.

The `copy` command then requires that you specify connection information for the output database that the documents
will be copied into. Each of the [connection options](common-options.md) can be used for this output database, but with
`output` as a prefix so that they are distinguished from the connections used for the source database. For example, 
`--output-connection-string` is used to specify a connection string for the output database. If you are copying the documents
to the same database that they were read from, you can omit output connection options.

The following shows an example of copying documents from a collection to a different database in the same MarkLogic 
cluster:

{% tabs log %}
{% tab log Unix %}
```
./bin/flux copy \
  --connection-string "flux-example-user:password@localhost:8004" \
  --collections "example" \
  --output-connection-string "flux-example-user:password@localhost:8004" \
  --output-database "target-database"
```
{% endtab %}
{% tab log Windows %}
```
bin\flux copy ^
  --connection-string "flux-example-user:password@localhost:8004" ^
  --collections "example" ^
  --output-connection-string "flux-example-user:password@localhost:8004" ^
  --output-database "target-database"
```
{% endtab %}
{% endtabs %}

## Including additional URIs

In some scenarios, it may not be possible to express all the URIs you wish to copy via a single query. Please see
the [guide for exporting documents](export/export-documents.md) and the section titled "Including additional URIs" for
information on the options that allow you to copy additional URIs via a secondary query.

## Controlling what metadata is read

The `--categories` option controls what metadata is read from the source database. The option defaults to a value of 
`content,metadata`, resulting in the document content and all metadata being read for each matching URI. 
In addition to `content` and `metadata`, valid choices include `collections`, `permissions`, `quality`, `properties`, 
and `metadatavalues`. Choices should be concatenated together into a comma-delimited string. For example, the 
following will only read documents and their collections and permissions:

    --categories content,collections,permissions

## Controlling how documents are written

The `copy` command supports many of the same options as the [import commands](import/common-import-features.md) for 
writing documents. Similar to the output connection options, each option for controlling how documents are written
is prefixed with `output`. For example, to specify collections for the documents, `--output-collections` is used instead
of `--collections`.

Similarly, to construct document URIs via a template, use `--output-uri-template`. As of Flux 2.2.0, you can use 
`--output-uri-template-hash-values` to hash each resolved expression value in the template using SHA-256 (lowercase hex) 
before constructing the document URI. You can also use `--output-uri-template-warn-on-missing-field` to log a warning and 
replace missing expressions with "UNRESOLVED-" followed by a random UUID instead of failing.

Starting in Flux 2.2.0, the `copy` command also supports [incremental write](import/incremental-write.md), which skips
writing a document when its content has not changed since it was last written. Unlike the options above, the
incremental write options are not prefixed with `output`; for example, use `--incremental-write` to enable the feature.

## Building a RAG data pipeline

[Retrieval-augmented generation](https://www.progress.com/marklogic/solutions/generative-ai), or RAG, with MarkLogic depends on preparing data so that the most relevant
chunks of text for a user's question can be sent to a Large Language Model, or LLM. Starting with release 1.2.0, Flux
supports the construction of a data pipeline by splitting the text in a document into chunks and adding a vector
embedding to each chunk while copying data. Please see [the guide on splitting text](import/splitting.md) and
[the guide on adding embeddings](import/embedder/embedder.md) for more information. All options pertaining to splitting
text and adding embeddings are available in the `copy` operation.

