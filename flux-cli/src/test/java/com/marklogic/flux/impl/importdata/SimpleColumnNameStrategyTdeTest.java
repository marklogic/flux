/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.impl.importdata;

import com.fasterxml.jackson.databind.JsonNode;
import com.marklogic.client.DatabaseClient;
import com.marklogic.client.expression.PlanBuilder;
import com.marklogic.client.io.JacksonHandle;
import com.marklogic.client.row.RowManager;
import com.marklogic.client.row.RowRecord;
import com.marklogic.client.row.RowSet;
import com.marklogic.flux.AbstractTest;
import com.marklogic.flux.api.ColumnNameStrategy;
import com.marklogic.flux.api.Flux;
import com.marklogic.junit5.XmlNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies that the sanitized column names are used consistently in the documents, the TDE template, and the options
 * for customizing TDE columns.
 */
class SimpleColumnNameStrategyTdeTest extends AbstractTest {

    private static final String NAMING_RULES_CSV = "src/test/resources/delimited-files/tde-naming-rules.csv";
    private static final String UNICODE_CSV = "src/test/resources/delimited-files/tde-naming-unicode.csv";
    private static final String SPECIAL_CHARACTERS_CSV = "src/test/resources/delimited-files/tde-naming-special-characters.csv";
    private static final String QUOTED_CSV = "src/test/resources/delimited-files/tde-naming-quoted.csv";
    private static final String SUPERSCRIPT_CSV = "src/test/resources/delimited-files/tde-naming-superscript.csv";
    private static final String TDE_PERMISSIONS = "flux-test-role,read,flux-test-role,update";

    @AfterEach
    void deleteTemplates() {
        try (DatabaseClient client = newDatabaseClient("flux-test-schemas")) {
            client.newDocumentManager().delete(
                "/tde/junit/funky.json", "/tde/junit/naming_rules.json", "/tde/junit/naming_rules.xml",
                "/tde/junit/naming_rules_api.json", "/tde/junit/unicode_names.json", "/tde/junit/unicode_names.xml",
                "/tde/junit/special_names.json",
                "/tde/junit/special_names.xml", "/tde/junit/quoted_names.json", "/tde/junit/quoted_names.xml",
                "/tde/junit/superscript_names.json", "/tde/junit/superscript_names.xml");
        }
    }

    @Test
    void funkyColumnNames() {
        run(
            "import-delimited-files",
            "--path", "src/test/resources/delimited-files/funky-column-names.csv",
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "funky",
            "--uri-template", "/funky/{id}.json",
            "--tde-schema", "junit",
            "--tde-view", "funky",
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "funky"
        );

        assertCollectionSize("funky", 2);
        List<RowRecord> rows = queryView("funky");
        assertEquals(2, rows.size());
        assertEquals("a", rows.get(0).getString("single_quote"));
        assertEquals("b", rows.get(0).getString("has_slash"));
    }

    @Test
    void jsonTemplateUsesSanitizedNames() {
        run(
            "import-delimited-files",
            "--path", NAMING_RULES_CSV,
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "naming-rules",
            "--uri-template", "/tde-naming/{id}.json",
            "--tde-schema", "junit",
            "--tde-view", "naming_rules",
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "naming-rules",
            "--tde-column-type", "_1stPlace=string",
            "--tde-column-nullable", "_2nd_Place"
        );

        assertCollectionSize("naming-rules", 2);
        JsonNode doc = readJsonDocument("/tde-naming/1.json");
        List<String> fieldNames = new ArrayList<>();
        doc.fieldNames().forEachRemaining(fieldNames::add);
        assertEquals(List.of("id", "_1stPlace", "_2nd_Place", "Last_Name", "single_quote", "has_slash"), fieldNames);

        JsonNode columns = readTemplate("/tde/junit/naming_rules.json").get("template").get("rows").get(0).get("columns");
        assertEquals(fieldNames.size(), columns.size());
        for (int i = 0; i < columns.size(); i++) {
            JsonNode column = columns.get(i);
            assertEquals(fieldNames.get(i), column.get("name").asText());
            assertEquals(column.get("name").asText(), column.get("val").asText());
        }
        assertEquals("string", columns.get(1).get("scalarType").asText());
        assertTrue(columns.get(2).get("nullable").asBoolean());

        List<RowRecord> rows = queryView("naming_rules");
        assertEquals(2, rows.size());
        assertEquals("Gold", rows.get(0).getString("_1stPlace"));
        assertEquals("Smith", rows.get(0).getString("Last_Name"));

        List<RowRecord> sqlRows = querySql("SELECT _1stPlace, Last_Name FROM junit.naming_rules ORDER BY id");
        assertEquals(2, sqlRows.size());
        assertEquals("Gold", sqlRows.get(0).getString("_1stPlace"));
        assertEquals("Smith", sqlRows.get(0).getString("Last_Name"));
        assertEquals("Bronze", sqlRows.get(1).getString("_1stPlace"));
        assertEquals("Jones", sqlRows.get(1).getString("Last_Name"));
    }

    @Test
    void xmlTemplateUsesSanitizedNames() {
        run(
            "import-delimited-files",
            "--path", NAMING_RULES_CSV,
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "naming-rules-xml",
            "--uri-template", "/tde-naming/{id}.xml",
            "--xml-root-name", "row",
            "--xml-namespace", "org:example",
            "--abort-on-write-failure",
            "--tde-schema", "junit",
            "--tde-view", "naming_rules",
            "--tde-document-type", "xml",
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "naming-rules-xml"
        );

        assertCollectionSize("naming-rules-xml", 2);
        assertEquals(2, queryView("naming_rules").size());
    }

    @Test
    void unicodeNames() {
        run(
            "import-delimited-files",
            "--path", UNICODE_CSV,
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "unicode-names",
            "--uri-template", "/tde-naming/unicode/{id}.json",
            "--tde-schema", "junit",
            "--tde-view", "unicode_names",
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "unicode-names"
        );

        assertCollectionSize("unicode-names", 2);
        JsonNode doc = readJsonDocument("/tde-naming/unicode/1.json");
        assertEquals("Jane", doc.get("prénom").asText());
        assertEquals("Tanaka", doc.get("名前").asText());
        assertEquals("x", doc.get("é١").asText());

        List<RowRecord> rows = queryView("unicode_names");
        assertEquals(2, rows.size());
        assertEquals("Jane", rows.get(0).getString("prénom"));
        assertEquals("Raj", rows.get(1).getString("prénom"));
        assertEquals("Tanaka", rows.get(0).getString("名前"));
        assertEquals("y", rows.get(1).getString("é١"));

        List<RowRecord> sqlRows = querySql("SELECT prénom, 名前 FROM junit.unicode_names ORDER BY id");
        assertEquals(2, sqlRows.size());
        assertEquals("Jane", sqlRows.get(0).getString("prénom"));
        assertEquals("Suzuki", sqlRows.get(1).getString("名前"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"json", "xml"})
    void unicodeNamesInXmlDocuments(String templateType) {
        run(
            "import-delimited-files",
            "--path", UNICODE_CSV,
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "unicode-names-xml",
            "--uri-template", "/tde-naming/unicode/{id}.xml",
            "--xml-root-name", "row",
            "--xml-namespace", "org:example",
            "--abort-on-write-failure",
            "--tde-schema", "junit",
            "--tde-view", "unicode_names",
            "--tde-document-type", templateType,
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "unicode-names-xml"
        );

        assertCollectionSize("unicode-names-xml", 2);
        XmlNode doc = readXmlDocument("/tde-naming/unicode/1.xml");
        doc.assertElementValue("/ex:row/ex:prénom", "Jane");
        doc.assertElementValue("/ex:row/ex:名前", "Tanaka");
        doc.assertElementValue("/ex:row/ex:é١", "x");

        List<RowRecord> rows = queryView("unicode_names");
        assertEquals(2, rows.size());
        assertEquals("Jane", rows.get(0).getString("prénom"));
        assertEquals("Raj", rows.get(1).getString("prénom"));
        assertEquals("Tanaka", rows.get(0).getString("名前"));
        assertEquals("y", rows.get(1).getString("é١"));

        List<RowRecord> sqlRows = querySql("SELECT prénom, 名前 FROM junit.unicode_names ORDER BY id");
        assertEquals(2, sqlRows.size());
        assertEquals("Jane", sqlRows.get(0).getString("prénom"));
        assertEquals("Suzuki", sqlRows.get(1).getString("名前"));
    }

    @Test
    void specialCharactersAreReplaced() {
        run(
            "import-delimited-files",
            "--path", SPECIAL_CHARACTERS_CSV,
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "special-names",
            "--uri-template", "/tde-naming/special/{id}.json",
            "--tde-schema", "junit",
            "--tde-view", "special_names",
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "special-names"
        );

        assertCollectionSize("A $, #, or @ in a column name is replaced with an underscore, so the default val of " +
            "each column is valid and MarkLogic accepts the template.", "special-names", 2);
        JsonNode doc = readJsonDocument("/tde-naming/special/1.json");
        List<String> fieldNames = new ArrayList<>();
        doc.fieldNames().forEachRemaining(fieldNames::add);
        assertEquals(List.of("id", "_price", "email_domain", "zip_code"), fieldNames);
        assertEquals(9.99, doc.get("_price").asDouble());
        assertEquals("jane@example.org", doc.get("email_domain").asText());

        JsonNode columns = readTemplate("/tde/junit/special_names.json").get("template").get("rows").get(0).get("columns");
        assertEquals(fieldNames.size(), columns.size());
        for (int i = 0; i < columns.size(); i++) {
            assertEquals(fieldNames.get(i), columns.get(i).get("name").asText());
            assertEquals(fieldNames.get(i), columns.get(i).get("val").asText());
        }

        List<RowRecord> rows = queryView("special_names");
        assertEquals(2, rows.size());
        assertEquals(9.99, rows.get(0).getDouble("_price"));
        assertEquals("jane@example.org", rows.get(0).getString("email_domain"));
        assertEquals(12345, rows.get(0).getInt("zip_code"));
        assertEquals("raj@example.org", rows.get(1).getString("email_domain"));

        List<RowRecord> sqlRows = querySql("SELECT _price, email_domain, zip_code FROM junit.special_names ORDER BY id");
        assertEquals(2, sqlRows.size());
        assertEquals(19.99, sqlRows.get(1).getDouble("_price"));
        assertEquals("raj@example.org", sqlRows.get(1).getString("email_domain"));
        assertEquals(67890, sqlRows.get(1).getInt("zip_code"));
    }

    @Test
    void specialCharactersInXmlDocuments() {
        run(
            "import-delimited-files",
            "--path", SPECIAL_CHARACTERS_CSV,
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "special-names-xml",
            "--uri-template", "/tde-naming/special/{id}.xml",
            "--xml-root-name", "row",
            "--xml-namespace", "org:example",
            "--abort-on-write-failure",
            "--tde-schema", "junit",
            "--tde-view", "special_names",
            "--tde-document-type", "xml",
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "special-names-xml"
        );

        assertCollectionSize("A $, #, or @ in a column name is replaced with an underscore, so the name is a valid " +
            "XML element name.", "special-names-xml", 2);
        XmlNode doc = readXmlDocument("/tde-naming/special/1.xml");
        doc.assertElementValue("/ex:row/ex:_price", "9.99");
        doc.assertElementValue("/ex:row/ex:email_domain", "jane@example.org");
        doc.assertElementValue("/ex:row/ex:zip_code", "12345");

        List<RowRecord> rows = queryView("special_names");
        assertEquals(2, rows.size());
        assertEquals(9.99, rows.get(0).getDouble("_price"));
        assertEquals("jane@example.org", rows.get(0).getString("email_domain"));
        assertEquals(67890, rows.get(1).getInt("zip_code"));
    }

    @ParameterizedTest
    @CsvSource({"json,json", "json,xml", "xml,json", "xml,xml"})
    void superscriptNameUsesSafeDefaultVal(String documentType, String templateType) {
        List<String> args = new ArrayList<>(List.of(
            "import-delimited-files",
            "--path", SUPERSCRIPT_CSV,
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "superscript-names",
            "--uri-template", "/tde-naming/superscript/{id}." + documentType,
            "--abort-on-write-failure",
            "--tde-schema", "junit",
            "--tde-view", "superscript_names",
            "--tde-document-type", templateType,
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "superscript-names"
        ));
        if ("xml".equals(documentType)) {
            args.addAll(List.of("--xml-root-name", "row", "--xml-namespace", "org:example"));
        }
        run(args.toArray(new String[0]));

        assertCollectionSize("superscript-names", 2);
        if ("xml".equals(documentType)) {
            readXmlDocument("/tde-naming/superscript/1.xml").assertElementValue("/ex:row/ex:area_", "12.5");
        } else {
            assertEquals(12.5, readJsonDocument("/tde-naming/superscript/1.json").path("area_").asDouble());
        }
        List<RowRecord> rows = queryView("superscript_names");
        assertEquals(2, rows.size());
        assertEquals(12.5, rows.get(0).getDouble("area_"));
        assertEquals(30.25, rows.get(1).getDouble("area_"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"json", "xml"})
    void quotedNameWithDefaultVal(String documentType) {
        importQuotedName(documentType);

        if ("xml".equals(documentType)) {
            readXmlDocument("/tde-naming/quoted/1.xml").assertElementValue("/ex:row/ex:Mixed_Name", "Alpha");
        } else {
            assertEquals("Alpha", readJsonDocument("/tde-naming/quoted/1.json").path("Mixed_Name").asText());
        }
        List<RowRecord> rows = queryView("quoted_names");
        assertEquals(2, rows.size());
        assertEquals("Alpha", rows.get(0).getString("Mixed_Name"));
        assertEquals("Beta", rows.get(1).getString("Mixed_Name"));
    }

    @Test
    void quotedNameWithExplicitVal() {
        importQuotedName("json", "--tde-column-val", "Mixed_Name=node('Mixed_Name')");

        JsonNode column = readTemplate("/tde/junit/quoted_names.json").path("template").path("rows").get(0)
            .path("columns").get(1);
        assertEquals("Mixed_Name", column.path("name").asText());
        assertEquals("node('Mixed_Name')", column.path("val").asText());
        List<RowRecord> rows = queryView("quoted_names");
        assertEquals(2, rows.size());
        assertEquals("Alpha", rows.get(0).getString("Mixed_Name"));
        assertEquals("Beta", rows.get(1).getString("Mixed_Name"));
    }

    private void importQuotedName(String documentType, String... additionalArgs) {
        List<String> args = new ArrayList<>(List.of(
            "import-delimited-files",
            "--path", QUOTED_CSV,
            "--spark-prop", "escape=\"",
            "--column-name-strategy", "simple",
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "quoted-names",
            "--uri-template", "/tde-naming/quoted/{id}." + documentType,
            "--abort-on-write-failure",
            "--tde-schema", "junit",
            "--tde-view", "quoted_names",
            "--tde-document-type", documentType,
            "--tde-permissions", TDE_PERMISSIONS,
            "--tde-collections", "quoted-names"
        ));
        if ("xml".equals(documentType)) {
            args.addAll(List.of("--xml-root-name", "row", "--xml-namespace", "org:example"));
        }
        args.addAll(List.of(additionalArgs));
        run(args.toArray(new String[0]));
        assertCollectionSize("quoted-names", 2);
    }

    @Test
    void javaApi() {
        Flux.importDelimitedFiles()
            .connectionString(makeConnectionString())
            .columnNameStrategy(ColumnNameStrategy.SIMPLE)
            .from(NAMING_RULES_CSV)
            .to(options -> options
                .permissionsString(DEFAULT_PERMISSIONS)
                .uriTemplate("/tde-naming-api/{_1stPlace}.json")
                .tdeOptions(tde -> tde
                    .schemaName("junit")
                    .viewName("naming_rules_api")
                    .permissions(TDE_PERMISSIONS)
                    .collections("naming-rules-api")
                    .columnTypes(Map.of("_1stPlace", "string"))
                    .nullableColumns(List.of("_2nd_Place"))))
            .execute();

        assertNotNull(getDatabaseClient().newJSONDocumentManager().exists("/tde-naming-api/Gold.json"));
        assertNotNull(getDatabaseClient().newJSONDocumentManager().exists("/tde-naming-api/Bronze.json"));

        JsonNode columns = readTemplate("/tde/junit/naming_rules_api.json").get("template").get("rows").get(0).get("columns");
        assertEquals("_1stPlace", columns.get(1).get("name").asText());
        assertEquals("string", columns.get(1).get("scalarType").asText());
        assertTrue(columns.get(2).get("nullable").asBoolean());
    }

    private JsonNode readTemplate(String uri) {
        try (DatabaseClient client = newDatabaseClient("flux-test-schemas")) {
            return client.newJSONDocumentManager().read(uri, new JacksonHandle()).get();
        }
    }

    private List<RowRecord> querySql(String sql) {
        RowManager rm = getDatabaseClient().newRowManager();
        PlanBuilder op = rm.newPlanBuilder();
        List<RowRecord> rows = new ArrayList<>();
        rm.resultRows(op.fromSql(sql)).forEach(rows::add);
        return rows;
    }

    private List<RowRecord> queryView(String viewName) {
        RowManager rm = getDatabaseClient().newRowManager();
        PlanBuilder op = rm.newPlanBuilder();
        RowSet<RowRecord> rowSet = rm.resultRows(op.fromView("junit", viewName, "")
            .orderBy(op.col("id")));
        List<RowRecord> rows = new ArrayList<>();
        rowSet.forEach(rows::add);
        return rows;
    }
}
