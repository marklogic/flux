---
layout: default
title: Aggregating rows
parent: Structured data sources
grand_parent: Importing Data
nav_order: 2
redirect_from:
  - /import/aggregating-rows.html
---

When importing from tabular data sources, Flux provides support for aggregating rows together to produce hierarchical
JSON or XML documents that often better resemble the logical entities associated with the documents. Flux supports
this capability for the following commands:

- [`import-avro-files`](../import-files/avro.md)
- [`import-delimited-files`](../import-files/delimited-text.md)
- [`import-jdbc`](../import-jdbc.md)
- [`import-orc-files`](../import-files/orc.md)
- [`import-parquet-files`](../import-files/parquet.md)

As an example, consider a scenario where you are importing customer data from a relational database via JDBC. Each 
customer record can have one or more related address records, which are stored in a separate table. You could simply
import all customer rows and all address rows as separate documents in MarkLogic. But for a variety of use cases - including
searching and security - you may want each customer document to contain all of its related addresses. Flux allows you
to achieve that goal by aggregating related data such that hierarchical documents are written to MarkLogic containing 
one or more arrays of related records. 

## Usage

To aggregate rows together when using `import-avro-files`, `import-delimited-files`, `import-jdbc`, `import-orc-files`, 
or `import-parquet-files`, use the following options:

- `--group-by` specifies a column name to group rows by; this is typically the column used in a join.
- `--aggregate` specifies a string of the form `new_column_name=column1,column2,column3`. The `new_column_name` column
  will contain an array of objects, with each object having columns of `column1`, `column2`, and `column3`.

For example, consider the [Postgres tutorial database](https://www.postgresqltutorial.com/postgresql-getting-started/postgresql-sample-database/)
that features 15 tables with multiple relationships. One such relationship is between customers and payments. The
following options would be used to write customer documents with each customer document containing an array of 
its related payments:

{% tabs log %}
{% tab log Unix %}
```
./bin/flux import-jdbc \
    --query "select c.*, p.payment_id, p.amount, p.payment_date from customer c inner join payment p on c.customer_id = p.customer_id" \
    --group-by customer_id \
    --aggregate "payments=payment_id,amount,payment_date" \
    --connection-string "flux-example-user:password@localhost:8004" \
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% tab log Windows %}
```
bin\flux import-jdbc ^
    --query "select c.*, p.payment_id, p.amount, p.payment_date from customer c inner join payment p on c.customer_id = p.customer_id" ^
    --group-by customer_id ^
    --aggregate "payments=payment_id,amount,payment_date" ^
    --connection-string "flux-example-user:password@localhost:8004" ^
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% endtabs %}


The options above result in the following aggregation being performed:

1. Rows retrieved from the Postgres database are grouped together based on values in the `customer_id` column.
2. For each payment for a given customer, the values in a payment row - `payment_id`, `amount`, and `payment_date` - 
are added to a struct that is then added to an array in a new column named `payments`.
3. The `payment_id`, `amount`, and `payment_date` columns are removed.

Each customer JSON document will as a result have a top-level `payments` array containing one object for each related
payment, as shown in the example below:

```
{
  "customer_id": 1, 
  "first_name": "Mary", 
  "payments": [
    {
      "payment_id": 18495, 
      "amount": 5.99, 
      "payment_date": "2007-02-15T04:22:38.996Z"
    }, 
    {
      "payment_id": 18496, 
      "amount": 0.99, 
      "payment_date": "2007-02-15T21:31:19.996Z"
    }
  ]
}
```

The approach can be used for many joins as well, thus producing multiple top-level array fields containing
related objects. You are restricted to a single `--group-by`, but you can include many `--aggregate` options, one for
each join that you wish to aggregate rows from. 

## Ordering aggregates

When aggregating rows, the order of elements in the resulting arrays is not guaranteed, even if your SQL query includes an `ORDER BY` clause. To ensure a specific order for elements in an aggregated array, use the `--aggregate-order-by` option:

- `--aggregate-order-by` specifies which aggregated array to sort and which column to sort by, in the form
  `aggregationName=columnName:asc` or `aggregationName=columnName:desc`. The column name must be one of the columns
  included in the corresponding aggregation. If the direction (`:asc` or `:desc`) is omitted, ascending order is used
  by default. This option can be specified multiple times to order multiple aggregated arrays.

For example, to ensure that the `payments` array in each customer document is ordered by payment amount in ascending
order:

{% tabs log %}
{% tab log Unix %}
```
./bin/flux import-jdbc \
    --query "select c.*, p.payment_id, p.amount, p.payment_date from customer c inner join payment p on c.customer_id = p.customer_id" \
    --group-by customer_id \
    --aggregate "payments=payment_id,amount,payment_date" \
    --aggregate-order-by "payments=amount:asc" \
    --connection-string "flux-example-user:password@localhost:8004" \
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% tab log Windows %}
```
bin\flux import-jdbc ^
    --query "select c.*, p.payment_id, p.amount, p.payment_date from customer c inner join payment p on c.customer_id = p.customer_id" ^
    --group-by customer_id ^
    --aggregate "payments=payment_id,amount,payment_date" ^
    --aggregate-order-by "payments=amount:asc" ^
    --connection-string "flux-example-user:password@localhost:8004" ^
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% endtabs %}

To sort in descending order (highest amount first), use `:desc`:

{% tabs log %}
{% tab log Unix %}
```
./bin/flux import-jdbc \
    --query "select c.*, p.payment_id, p.amount, p.payment_date from customer c inner join payment p on c.customer_id = p.customer_id" \
    --group-by customer_id \
    --aggregate "payments=payment_id,amount,payment_date" \
    --aggregate-order-by "payments=amount:desc" \
    --connection-string "flux-example-user:password@localhost:8004" \
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% tab log Windows %}
```
bin\flux import-jdbc ^
    --query "select c.*, p.payment_id, p.amount, p.payment_date from customer c inner join payment p on c.customer_id = p.customer_id" ^
    --group-by customer_id ^
    --aggregate "payments=payment_id,amount,payment_date" ^
    --aggregate-order-by "payments=amount:desc" ^
    --connection-string "flux-example-user:password@localhost:8004" ^
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% endtabs %}

You can also order multiple aggregated arrays by specifying `--aggregate-order-by` multiple times. For example, to
order payments by amount descending and rentals by rental_id ascending:

{% tabs log %}
{% tab log Unix %}
```
./bin/flux import-jdbc \
    --query "select c.*, p.payment_id, p.amount, r.rental_id from customer c inner join payment p on c.customer_id = p.customer_id inner join rental r on c.customer_id = r.customer_id" \
    --group-by customer_id \
    --aggregate "payments=payment_id,amount" \
    --aggregate "rentals=rental_id" \
    --aggregate-order-by "payments=amount:desc" \
    --aggregate-order-by "rentals=rental_id:asc" \
    --connection-string "flux-example-user:password@localhost:8004" \
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% tab log Windows %}
```
bin\flux import-jdbc ^
    --query "select c.*, p.payment_id, p.amount, r.rental_id from customer c inner join payment p on c.customer_id = p.customer_id inner join rental r on c.customer_id = r.customer_id" ^
    --group-by customer_id ^
    --aggregate "payments=payment_id,amount" ^
    --aggregate "rentals=rental_id" ^
    --aggregate-order-by "payments=amount:desc" ^
    --aggregate-order-by "rentals=rental_id:asc" ^
    --connection-string "flux-example-user:password@localhost:8004" ^
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% endtabs %}

**Important notes:**

- Each `--aggregate-order-by` option orders a single aggregated array independently.
- The ordering is applied after the aggregation is complete, ensuring consistent results across all documents.
- For single-column aggregations (arrays of simple values rather than objects), the array will be sorted by those
  values directly.

## Column names with special characters

Column names often contain spaces, periods, parentheses, and other special characters - e.g. `Item Name` or
`Amount (Net. Sales)`. Such names can be used as-is with `--group-by`, `--aggregate`, and `--aggregate-order-by`; you
only need to quote the option value so that your shell treats it as a single value:

{% tabs log %}
{% tab log Unix %}
```
./bin/flux import-delimited-files \
    --path transactions.csv \
    --group-by "Transaction Number" \
    --aggregate "items=Item Name,Amount (Net. Sales)" \
    --aggregate-order-by "items=Item Name:asc" \
    --connection-string "flux-example-user:password@localhost:8004" \
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% tab log Windows %}
```
bin\flux import-delimited-files ^
    --path transactions.csv ^
    --group-by "Transaction Number" ^
    --aggregate "items=Item Name,Amount (Net. Sales)" ^
    --aggregate-order-by "items=Item Name:asc" ^
    --connection-string "flux-example-user:password@localhost:8004" ^
    --permissions flux-example-role,read,flux-example-role,update
```
{% endtab %}
{% endtabs %}

The fields in each document, including those in an aggregated array, keep the names of the columns they were built
from. To instead produce names that are safe for TDE columns and XML elements, see [Sanitizing column names](sanitizing-column-names.md).

A column name is matched regardless of letter case, unless Spark has been configured to be case-sensitive. The column
is always written under its name in the data source, so an option such as `--uri-template` must use that name.

A few characters cannot be used because they are part of the syntax of these options:

- A column name in `--aggregate` cannot contain a comma or an equals sign.
- A column name in `--aggregate-order-by` cannot contain an equals sign and cannot end with `:asc` or `:desc`.

For a JDBC source, you can use the SQL `AS` keyword in your query to alias such a column to a different name. For any
source, you can use `--column-name-strategy simple` and then reference the column by its
[sanitized name](sanitizing-column-names.md). A sanitized name never contains a comma, an equals sign, or a colon.
For example, a column named `"a,b"` (including the quotes) can be referenced as `a_b`. These restrictions do not
apply when using the Flux API, as column names are passed as separate arguments.
