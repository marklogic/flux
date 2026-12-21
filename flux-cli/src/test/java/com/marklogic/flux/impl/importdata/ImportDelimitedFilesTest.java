/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.impl.importdata;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeType;
import com.marklogic.client.io.JacksonHandle;
import com.marklogic.client.query.QueryManager;
import com.marklogic.client.query.StructuredQueryDefinition;
import com.marklogic.flux.AbstractTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImportDelimitedFilesTest extends AbstractTest {

    @Test
    void columnNameSanitization() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/funky-column-names.csv",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "column-sanitization-test",
            "--uri-template", "/sanitized/{id}.json",
            "--column-name-strategy", "simple"
        );

        assertCollectionSize("column-sanitization-test", 2);
        JsonNode doc = readJsonDocument("/sanitized/1.json");
        assertTrue(doc.has("id"), "A column name that's already valid should be unaffected.");
        assertTrue(doc.has("single_quote"), "single'quote should become single_quote.");
        assertTrue(doc.has("has_slash"), "has/slash should become has_slash.");
        assertFalse(doc.has("single'quote"), "The original punctuation-laden name should not remain.");
        assertFalse(doc.has("has/slash"), "The original punctuation-laden name should not remain.");
    }

    @Test
    void dropColumns() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/three-rows.csv",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "delimited-test",
            "--uri-template", "/delimited/{number}.json",
            "--drop", "flag"
        );

        assertCollectionSize("delimited-test", 3);
        JsonNode doc = readJsonDocument("/delimited/1.json");
        assertFalse(doc.has("flag"), "The 'flag' column should have been dropped");
        assertTrue(doc.has("number"), "Other columns should still be present");
        assertTrue(doc.has("color"), "Other columns should still be present");
    }

    @Test
    void defaultSettings() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/three-rows.csv",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "delimited-test",
            "--uri-template", "/delimited/{number}.json",

            // Including these for manual verification of progress logging.
            "--batch-size", "1",
            "--log-progress", "2"
        );

        assertCollectionSize("delimited-test", 3);
        verifyDoc("/delimited/1.json", 1, "blue", true);
        verifyDoc("/delimited/2.json", 2, "red", false);
        verifyDoc("/delimited/3.json", 3, "green", true);
    }

    @Test
    void multiLine() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/multi-line.txt",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "multi-test",
            "--spark-prop", "multiLine=true",
            "--ignore-null-fields",
            "--uri-template", "/multi/{MonitoringLocationIdentifier}.json"
        );

        assertCollectionSize(
            "Using --spark-prop multiLine will tell Spark CSV to include those ^M symbols in the test file as part of the value " +
                "for the MonitoringLocationDescriptionText column.",
            "multi-test", 6);

        JsonNode doc = readJsonDocument("/multi/ARS-MDCR-MDCR_3001LTC.json");
        String text = doc.get("MonitoringLocationDescriptionText").asText();
        String message = "Unexpected text: " + text;
        assertTrue(text.contains("Choptank river mouth"), message);
        assertTrue(text.contains("below the water surface (0.1 m)^M\nalong the navigable"), message);
    }

    @Test
    void useFilePathInUri() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/three-rows.csv",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "delimited-test",
            "--uri-include-file-path",
            "--uri-replace", ".*resources,''"
        );

        getUrisInCollection("delimited-test", 3).forEach(uri -> {
            assertTrue(uri.startsWith("/delimited-files/three-rows.csv/"),
                "--uri-include-file-path should tell Flux to add a column named 'marklogic_spark_file_path' that " +
                    "contains the Spark-determined file path from which a row originates. It should then be " +
                    "prepended onto the initial URI for a row, followed by a UUID to guarantee uniqueness. " +
                    "Actual URI: " + uri);
            assertTrue(uri.endsWith(".json"), "Actual URI: " + uri);
        });
    }

    @Test
    void jsonRootName() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/three-rows.csv",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--json-root-name", "myData",
            "--uri-template", "/delimited/{/myData/number}.json"
        );

        JsonNode doc = readJsonDocument("/delimited/1.json");
        assertEquals("blue", doc.get("myData").get("color").asText());
    }

    @Test
    void gzip() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/three-rows.csv.gz",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "delimited-test",
            "--uri-template", "/delimited/{number}.json"
        );

        assertCollectionSize("delimited-test", 3);
        verifyDoc("/delimited/1.json", 1, "blue", true);
        verifyDoc("/delimited/2.json", 2, "red", false);
        verifyDoc("/delimited/3.json", 3, "green", true);
    }

    @Test
    void customDelimiter() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/semicolon-delimiter.csv",
            "--delimiter", ";",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "delimited-test",
            "--uri-template", "/delimited/{number}.json"
        );

        assertCollectionSize("delimited-test", 3);
        verifyDoc("/delimited/1.json", 1, "blue", true);
        verifyDoc("/delimited/2.json", 2, "red", false);
        verifyDoc("/delimited/3.json", 3, "green", true);
    }

    @Test
    void customDelimiterViaSparkOption() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/semicolon-delimiter.csv",
            "--spark-prop", "sep=;",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "delimited-test",
            "--uri-template", "/delimited/{number}.json"
        );

        assertCollectionSize("delimited-test", 3);
        verifyDoc("/delimited/1.json", 1, "blue", true);
        verifyDoc("/delimited/2.json", 2, "red", false);
        verifyDoc("/delimited/3.json", 3, "green", true);
    }

    @Test
    void noHeader() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/no-header.csv",
            "--spark-prop", "header=false",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "no-header",
            "--uri-template", "/no-header/{_c0}.json"
        );

        assertCollectionSize("no-header", 2);
        JsonNode doc = readJsonDocument("/no-header/1.json");
        assertEquals(1, doc.get("_c0").asInt(), "If no header row is present, Spark will name columns starting " +
            "with '_c0'.");
        assertEquals("blue", doc.get("_c1").asText());
        doc = readJsonDocument("/no-header/2.json");
        assertEquals(2, doc.get("_c0").asInt());
        assertEquals("red", doc.get("_c1").asText());
    }

    @Test
    void dontInferSchema() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/three-rows.csv",
            "--spark-prop", "inferSchema=false",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "no-schema-inference",
            "--uri-template", "/delimited/{number}.json"
        );

        assertCollectionSize("no-schema-inference", 3);

        // Each field should be of type string since a schema was not inferred nor provided.
        JsonNode doc = readJsonDocument("/delimited/1.json");
        assertEquals(JsonNodeType.STRING, doc.get("number").getNodeType());
        assertEquals(JsonNodeType.STRING, doc.get("color").getNodeType());
        assertEquals(JsonNodeType.STRING, doc.get("flag").getNodeType());
    }

    @Test
    void dontAbortOnReadFailure() {
        String stderr = runAndReturnStderr(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/three-rows.csv",
            "--path", "src/test/resources/xml-file/single-xml.zip",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "delimited-test"
        );

        // Must use this technique to get URIs, as the helper method in marklogic-junit fetches documents and the
        // documents have some encoding issues in them.
        QueryManager queryManager = getDatabaseClient().newQueryManager();
        StructuredQueryDefinition query = queryManager.newStructuredQueryBuilder().collection("delimited-test");
        queryManager.setView(QueryManager.QueryView.METADATA);
        JsonNode results = queryManager.search(query, new JacksonHandle()).get();
        int uriCount = results.get("total").asInt();
        assertTrue(
            uriCount > 0,
            "Spark CSV is very liberal in terms of what it allows. It will extract lines from " +
                "binary files like single-xml.zip. What's not clear is how Spark chooses a schema when it gets a " +
                "non-delimited file like single-xml.zip. In this test, it consistently chooses single-xml.zip to use " +
                "as the source of a schema, which results in a gibberish column name and only one row being created. " +
                "It's not clear if this process is indeterminate and thus Spark CSV may choose three-rows.csv sometimes " +
                "too. So we expect at least one URI to be written, as the command should default to not failing. " +
                "Actual URI count: " + uriCount
        );

        assertFalse(stderr.contains("Command failed"), "The command should not have failed because it defaults to " +
            "mode=DROPMALFORMED (mode=PERMISSIVE would also result in the command not failing); stderr: " + stderr);
    }

    @Test
    void abortOnReadFailure() {
        String stderr = runAndReturnStderr(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/three-rows.csv",
            "--path", "src/test/resources/xml-file/single-xml.zip",
            "--abort-on-read-failure",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "delimited-test"
        );

        assertCollectionSize("delimited-test", 0);
        assertTrue(stderr.contains("Error: [MALFORMED_CSV_RECORD"), "The command should " +
            "have failed due to --abort-on-read-failure being included. This should result in the 'mode' option being " +
            "set to FAILFAST. Actual stderr: " + stderr);
    }

    @Test
    void aggregate() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/join-rows.csv",
            "--group-by", "number",
            "--aggregate", "objects=color,flag",
            "--permissions", "rest-reader,read,rest-writer,update",
            "--connection-string", makeConnectionString(),
            "--collections", "my-csv",
            "--uri-template", "/my-csv/{number}.json"
        );

        JsonNode doc = readJsonDocument("/my-csv/1.json");
        assertEquals(1, doc.get("number").asInt());
        ArrayNode objects = (ArrayNode) doc.get("objects");
        assertEquals(2, objects.size());
        assertEquals("blue", objects.get(0).get("color").asText());
        assertEquals(true, objects.get(0).get("flag").asBoolean());
        assertEquals("yellow", objects.get(1).get("color").asText());
        assertEquals(true, objects.get(1).get("flag").asBoolean());
    }

    @Test
    void aggregateColumnsWithSpecialCharacters() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/special-column-names.csv",
            "--group-by", "Transaction Number",
            "--aggregate", "items=Item Name,Contribution Amount (Net Alt. Sales)",
            "--aggregate-order-by", "items=Item Name:asc",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "special-columns",
            "--uri-template", "/special/{Transaction Number}.json"
        );

        assertCollectionSize("special-columns", 2);
        JsonNode doc = readJsonDocument("/special/1001.json");
        assertEquals(1001, doc.get("Transaction Number").asInt());
        assertEquals("Jane", doc.get("Customer Name").asText());
        assertTrue(doc.has("Contribution %"), "A column that is not aggregated should be kept, even though the " +
            "source has a column with a period in its name; doc: " + doc);

        ArrayNode items = (ArrayNode) doc.get("items");
        assertEquals(2, items.size());
        assertEquals("Gadget", items.get(0).get("Item Name").asText());
        assertEquals(18.75, items.get(0).get("Contribution Amount (Net Alt. Sales)").asDouble());
        assertEquals("Widget", items.get(1).get("Item Name").asText());
        assertEquals(12.5, items.get(1).get("Contribution Amount (Net Alt. Sales)").asDouble());
    }

    @Test
    void aggregateWithSanitizedColumnNames() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/special-column-names.csv",
            "--column-name-strategy", "simple",
            "--where", "Customer_Name = 'Jane'",
            "--group-by", "Transaction_Number",
            "--aggregate", "items=Item_Name,Contribution_Amount__Net_Alt__Sales_",
            "--aggregate-order-by", "items=Item_Name:desc",
            "--drop", "Contribution__",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "sanitized-columns",
            "--uri-template", "/sanitized/{Transaction_Number}.json"
        );

        assertCollectionSize("Only the transaction for Jane should have been imported.", "sanitized-columns", 1);
        JsonNode doc = readJsonDocument("/sanitized/1001.json");
        assertEquals(3, doc.size(), "Expecting Transaction_Number, Customer_Name, and items; doc: " + doc);
        assertEquals("Jane", doc.get("Customer_Name").asText());

        ArrayNode items = (ArrayNode) doc.get("items");
        assertEquals(2, items.size());
        assertEquals("Widget", items.get(0).get("Item_Name").asText(), "Column names are sanitized first, so " +
            "the fields in an aggregation should have sanitized names as well; doc: " + doc);
        assertEquals(12.5, items.get(0).get("Contribution_Amount__Net_Alt__Sales_").asDouble());
        assertEquals("Gadget", items.get(1).get("Item_Name").asText());
    }

    @Test
    void emptyValuesIncluded() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/empty-values.csv",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--uri-template", "/delimited/{number}.json"
        );

        JsonNode doc = readJsonDocument("/delimited/1.json");
        assertEquals(3, doc.size(), "With null fields included, 'flag' should be present.");
        assertEquals(JsonNodeType.NULL, doc.get("flag").getNodeType());
    }

    @Test
    void emptyValuesIgnored() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/empty-values.csv",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--uri-template", "/delimited/{number}.json",
            "--ignore-null-fields"
        );

        JsonNode doc = readJsonDocument("/delimited/1.json");
        assertEquals(2, doc.size(), "The doc should only have 'number' and 'color' since 'flag' is null.");
        assertEquals(1, doc.get("number").asInt());
        assertEquals("blue", doc.get("color").asText());
    }


    private void verifyDoc(String uri, int expectedNumber, String expectedColor, boolean expectedFlag) {
        JsonNode doc = readJsonDocument(uri);

        assertEquals(expectedNumber, doc.get("number").asInt());
        assertEquals(JsonNodeType.NUMBER, doc.get("number").getNodeType());

        assertEquals(expectedColor, doc.get("color").asText());
        assertEquals(JsonNodeType.STRING, doc.get("color").getNodeType());

        assertEquals(expectedFlag, doc.get("flag").asBoolean());
        assertEquals(JsonNodeType.BOOLEAN, doc.get("flag").getNodeType());
    }
}
