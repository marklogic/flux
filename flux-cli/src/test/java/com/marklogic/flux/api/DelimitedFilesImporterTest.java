/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.marklogic.flux.AbstractTest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DelimitedFilesImporterTest extends AbstractTest {

    @Test
    void test() {
        Flux.importDelimitedFiles()
            .connectionString(makeConnectionString())
            .from(options -> options
                .paths("src/test/resources/delimited-files/no-header.csv")
                .additionalOptions(Map.of("header", "false")))
            .to(options -> options
                .permissionsString(DEFAULT_PERMISSIONS)
                .collections("no-header")
                .uriTemplate("/no-header/{_c0}.json"))
            .execute();

        assertCollectionSize("no-header", 2);
        JsonNode doc = readJsonDocument("/no-header/1.json");
        assertEquals(1, doc.get("_c0").asInt(), "If no header row is present, Spark will name columns starting " +
            "with '_c0'.");
    }

    @Test
    void missingPath() {
        DelimitedFilesImporter importer = Flux.importDelimitedFiles()
            .connectionString(makeConnectionString());

        FluxException ex = assertThrowsFluxException(importer::execute);
        assertEquals("Must specify one or more file paths", ex.getMessage());
    }

    @Test
    void columnNameStrategySimple() {
        Flux.importDelimitedFiles()
            .connectionString(makeConnectionString())
            .columnNameStrategy(ColumnNameStrategy.SIMPLE)
            .from("src/test/resources/delimited-files/funky-column-names.csv")
            .to(options -> options
                .permissionsString(DEFAULT_PERMISSIONS)
                .collections("column-sanitization-api-test")
                .uriTemplate("/sanitized-api/{id}.json"))
            .execute();

        assertCollectionSize("column-sanitization-api-test", 2);
        JsonNode doc = readJsonDocument("/sanitized-api/1.json");
        assertTrue(doc.has("single_quote"), "single'quote should become single_quote.");
        assertTrue(doc.has("has_slash"), "has/slash should become has_slash.");
    }

    @Test
    void aggregateWithColumnNameStrategy() {
        Flux.importDelimitedFiles()
            .connectionString(makeConnectionString())
            .columnNameStrategy(ColumnNameStrategy.SIMPLE)
            .from("src/test/resources/delimited-files/special-column-names.csv")
            .groupBy("Transaction Number", options -> options
                .aggregateColumns("items", "Item Name", "Contribution Amount (Net Alt. Sales)")
                .orderAggregation("items", "Item Name", true)
            )
            .to(options -> options
                .permissionsString(DEFAULT_PERMISSIONS)
                .collections("sanitized-api-aggregate")
                .uriTemplate("/sanitized-api/{Transaction_Number}.json")
            )
            .execute();

        assertCollectionSize("sanitized-api-aggregate", 2);
        JsonNode doc = readJsonDocument("/sanitized-api/1001.json");
        ArrayNode items = (ArrayNode) doc.get("items");
        assertEquals(2, items.size());
        assertEquals("Gadget", items.get(0).get("Item_Name").asText(), "A column can be referenced by its original " +
            "name, but the names in the document should be sanitized; doc: " + doc);
        assertEquals(18.75, items.get(0).get("Contribution_Amount__Net_Alt__Sales_").asDouble());
    }

    @Test
    void aggregate() {
        Flux.importDelimitedFiles()
            .connectionString(makeConnectionString())
            .from("src/test/resources/delimited-files/join-rows.csv")
            .groupBy("number", options -> options
                .aggregateColumns("objects", "color", "flag")
                .orderAggregation("objects", "color", true)
            )
            .to(options -> options
                .permissionsString(DEFAULT_PERMISSIONS)
                .collections("my-csv")
                .uriTemplate("/my-csv/{number}.json")
            )
            .execute();

        JsonNode doc = readJsonDocument("/my-csv/1.json");
        assertEquals(1, doc.get("number").asInt());
        ArrayNode objects = (ArrayNode) doc.get("objects");
        assertEquals(2, objects.size());
        assertEquals("blue", objects.get(0).get("color").asText());
        assertEquals(true, objects.get(0).get("flag").asBoolean());
        assertEquals("yellow", objects.get(1).get("color").asText());
        assertEquals(true, objects.get(1).get("flag").asBoolean());
    }
}
