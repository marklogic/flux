---
layout: default
title: Sanitizing column names
parent: Structured data sources
grand_parent: Importing Data
nav_order: 4
---

Structured data sources - CSV files, databases accessed via JDBC, and so on - often contain column names with
spaces, punctuation, or other characters that are perfectly valid for the source system but can cause problems once
those column names become JSON field names, XML element names, or [TDE](tde-generation.md) column names in
MarkLogic. Use the `--column-name-strategy` option to automatically sanitize column names before documents are
constructed.

The option is available starting in Flux 2.2.0. When using the [Flux API](../../api.md), call `columnNameStrategy`
on the importer for any of the commands listed below.

## Table of contents
{: .no_toc .text-delta }

- TOC
{:toc}

## Supported commands

The `--column-name-strategy` option is available for the following commands:

- [`import-avro-files`](../import-files/avro.md)
- [`import-delimited-files`](../import-files/delimited-text.md)
- [`import-jdbc`](../import-jdbc.md)
- [`import-orc-files`](../import-files/orc.md)
- [`import-parquet-files`](../import-files/parquet.md)

## Usage

`--column-name-strategy` accepts the following values:

- `none` (the default) - column names are left unchanged, preserving existing behavior.
- `simple` - column names are sanitized for use as [TDE](tde-generation.md) column names, default XPath
  expressions, and XML element names.
  Each character of the name is checked individually - see [Character rules](#character-rules) below. For
  example, `First/Last Name` becomes `First_Last_Name`, `1stPlace` becomes `_1stPlace`, `Amount (Net. Sales)`
  becomes `Amount__Net__Sales_`, `email@domain` becomes `email_domain`, `area²` becomes `area_`, and `prénom` is unchanged.
  If a name is enclosed in literal double quotes, those enclosing quotes are removed before sanitization:
  `"Mixed Name"` becomes `Mixed_Name`.

For example, to sanitize column names when importing a CSV file:

{% tabs log %}
{% tab log Unix %}
```
./bin/flux import-delimited-files \
    --path customers.csv \
    --column-name-strategy simple \
    --connection-string "flux-example-user:password@localhost:8004" \
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% tab log Windows %}
```
bin\flux import-delimited-files ^
    --path customers.csv ^
    --column-name-strategy simple ^
    --connection-string "flux-example-user:password@localhost:8004" ^
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% endtabs %}

A column named `single'quote` becomes `single_quote`, and a column named `has/slash` becomes `has_slash`, in the
resulting documents.

## Character rules

The `simple` strategy checks each character of a column name in turn and never removes a character. Characters
are classified by their Unicode 8.0 general category:

| Character | First character of the name | Any other position |
|---|---|---|
| Letter, in any script - e.g. `a`, `é`, `ß`, `名` | Kept | Kept |
| Underscore (`_`) | Kept | Kept |
| Decimal digit - e.g. `1`, `١` | Kept, with `_` added in front | Kept |
| Other compatible number - e.g. `Ⅻ`, `₂`, `⁴` | Replaced with `_` | Kept |
| A letter or number rejected by MarkLogic TDE name or XPath/XML-name validation - e.g. `µ`, `²`, `½`, `①`, or U+0958 | Replaced with `_` | Replaced with `_` |
| Any other character - e.g. a space, punctuation, a symbol such as `$`, `#`, or `@`, or a combining accent | Replaced with `_` | Replaced with `_` |
| A character outside the Basic Multilingual Plane, such as an emoji, or a character added to Unicode after version 8.0 | Replaced with `_` | Replaced with `_` |

Four characters whose category changed after Unicode 8.0 - U+1885, U+1886, U+1CF2, and U+1CF3 - are classified as
they were in Unicode 8.0.

The compatibility exceptions take precedence over the general letter/number rules. They cover 186 BMP characters
identified against MarkLogic 12.2: 121 characters rejected in default XPath/XML names, and 65 letters rejected as TDE
column names. Valid international names are preserved rather than converted to ASCII.

| Source name | Sanitized field and TDE column name | Default `val` for JSON documents | Default `val` for namespaced XML documents |
|---|---|---|---|
| `area²` | `area_` | `area_` | `ns1:area_` |
| `x½` | `x_` | `x_` | `ns1:x_` |
| `a①` | `a_` | `a_` | `ns1:a_` |
| `µg` (micro sign) | `_g` | `_g` | `ns1:_g` |
| `aक़b` (U+0958) | `a_b` | `a_b` | `ns1:a_b` |
| `prénom` | `prénom` | `prénom` | `ns1:prénom` |
| `名前` | `名前` | `名前` | `ns1:名前` |
| `H₂O` | `H₂O` | `H₂O` | `ns1:H₂O` |
| `"Mixed Name"` (literal enclosing quotes) | `Mixed_Name` | `Mixed_Name` | `ns1:Mixed_Name` |

These expressions apply to either JSON-format or XML-format TDE templates. For XML documents without a namespace,
the default `val` has no `ns1:` prefix. A deliberate `--tde-column-val` override is still supported and must reference
the sanitized name; for example, `--tde-column-val "area_=node('area_')"` for JSON documents.

Enclosing literal double quotes are removed before applying the character rules. Other quotes are treated as
punctuation. Each replaced character becomes one underscore: runs of replaced characters are not collapsed, and
leading and trailing characters are replaced rather than removed. For example, ` padded ` becomes `_padded_`,
`Contribution %` becomes `Contribution__`, `(1) Total` becomes `_1__Total`, and `$price` becomes `_price`.

Letters are not converted to ASCII and letter case is not changed, so `prénom`, `straße`, and `名前` are unchanged.
Unicode normalization is not applied: an accented letter stored as a single character, such as `é`, is kept, but
the same letter stored as `e` followed by a combining accent becomes `e_`. Two column names that look the same can
therefore produce different names.

Flux sanitizes the name Spark supplies. If the name starts and ends with literal double quotes, that enclosing pair
is removed before sanitization: `"Mixed Name"` becomes `Mixed_Name`. By contrast, ordinary CSV quotes delimit a
header field and are removed by Spark before the strategy runs.

Applying the `simple` strategy to a name that it has already produced leaves that name unchanged.

## Validation before import

Flux rejects the schema if a sanitized name is empty, exceeds 128 characters, or duplicates
another sanitized name in a case-insensitive comparison. These checks also apply when TDE generation is not enabled,
and do not depend on Spark's case-sensitivity setting. As a result, if you include
`--spark-conf spark.sql.caseSensitive=true` so that a source can keep columns named `Name` and `name`, the `none`
strategy imports both columns when TDE generation is disabled. If TDE generation is enabled, Flux generates both
TDE columns, but MarkLogic rejects the template as a duplicate (`TDE-REPEATEDCOLUMN`) before Flux writes any
documents. The `simple` strategy rejects these names before import, with or without TDE generation. Names are not
truncated or automatically suffixed.

| Source names | Result |
|---|---|
| `area²` and `area³` | Rejected: both become `area_`. |
| `Name` and `name` | Rejected by `simple` when Spark preserves both names: the final names differ only by case. |
| `"Mixed Name"` (literal enclosing quotes) and `Mixed_Name` | Rejected: both become `Mixed_Name`. |
| Two identical names | Rejected: the final names are duplicates. |
| `""` (empty name enclosed in quotes) | Rejected: removing the enclosing quotes leaves an empty name. |
| 128 letters | Accepted, provided the resulting name is otherwise valid and unique. |
| 129 letters | Rejected: the final name exceeds 128 characters. |
| A digit followed by 127 letters | Rejected: adding the leading `_` makes the result 129 characters. |

The length is measured after replacement, in characters rather than bytes. Because sanitization happens before
`--drop`, dropping an offending column does not avoid these errors. Rename it in the source instead, for example
using SQL `AS` with `import-jdbc`.

## Combining with other features

Column name sanitization is applied first, before [`--where`](filtering-data.md), [`--drop`](filtering-data.md#dropping-columns),
and [`--group-by` / `--aggregate` / `--aggregate-order-by`](aggregating-rows.md). Every other option therefore sees
the sanitized column names:

- A `--where` expression should reference the sanitized column names. A sanitized name that contains only ASCII
  letters, digits, and underscores - such as `Item_Name` or `_1stPlace` - can be used as-is. Any other sanitized
  name - such as `prénom` - must be wrapped in backticks; see
  [column names with special characters](filtering-data.md#column-names-with-special-characters).
- `--group-by`, `--aggregate`, `--aggregate-order-by`, and `--drop` can reference a column by either its sanitized
  name or its original name, including in a path to a field in a struct column. The sanitized name is useful when the
  original name contains a character that is part of the syntax of these options, such as a comma or an equals sign.
- The fields within a column produced by `--aggregate` are named after the sanitized columns they are built from.
- The name of an aggregation that you define via `--aggregate` is used as given and is not sanitized.
- Features that operate on the final set of documents - such as `--uri-template` and
  [TDE template generation](tde-generation.md), including its options for customizing a column - must reference the
  sanitized column names.

For example, given a source with columns named `Transaction Number`, `Item Name`, and `Amount (Net. Sales)`:

{% tabs log %}
{% tab log Unix %}
```
./bin/flux import-delimited-files \
    --path transactions.csv \
    --column-name-strategy simple \
    --where "Item_Name = 'Widget'" \
    --group-by Transaction_Number \
    --aggregate "items=Item_Name,Amount__Net__Sales_" \
    --uri-template "/transaction/{Transaction_Number}.json" \
    --connection-string "flux-example-user:password@localhost:8004" \
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% tab log Windows %}
```
bin\flux import-delimited-files ^
    --path transactions.csv ^
    --column-name-strategy simple ^
    --where "Item_Name = 'Widget'" ^
    --group-by Transaction_Number ^
    --aggregate "items=Item_Name,Amount__Net__Sales_" ^
    --uri-template "/transaction/{Transaction_Number}.json" ^
    --connection-string "flux-example-user:password@localhost:8004" ^
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% endtabs %}

## Limitations

- Only the top-level column names in the data source are sanitized. Field names nested inside a struct or array
  column in the data source - which can occur with Avro, ORC, and Parquet files - are not modified. Using
  `--group-by` on such a field therefore produces a column with the name of that field as-is.
- Sanitization does not validate custom XPath expressions, TDE schema/view names, synthetic incremental-write
  columns, or other TDE settings. The server still validates the generated template when it is loaded.
- SQL reserved words, such as `select`, are not changed.
