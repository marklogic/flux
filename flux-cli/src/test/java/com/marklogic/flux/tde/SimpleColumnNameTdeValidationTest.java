/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.tde;

import com.marklogic.flux.api.FluxException;
import com.marklogic.flux.impl.importdata.SparkColumnIterator;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Uses literal names - not the sanitizer - to check MarkLogic's naming restrictions, including characters now
 * replaced by the "simple" strategy. Each name is tried in a JSON template with the default val, a JSON template
 * with an explicit val of node('NAME'), and an XML template.
 * <p>
 * The outcomes were observed with MarkLogic 12.2. A name that MarkLogic rejects is asserted as such, so that a change
 * in the server's behavior is noticed and the documentation of the "simple" strategy is revisited.
 */
class SimpleColumnNameTdeValidationTest extends AbstractTdeTest {

    private static final boolean LOADS = true;
    private static final boolean REJECTED = false;

    @ParameterizedTest
    @ValueSource(strings = {
        "_1stPlace", "_2nd_Place", "Last_Name", "single_quote", "has_slash", "first__name", "__spaced__",
        "Contribution__", "Contribution_Amount__Net_Alt__Sales_"
    })
    void asciiNamesProducedBySimpleStrategy(String columnName) {
        verifyOutcomes(columnName, LOADS, LOADS, LOADS);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("otherNamesProducedBySimpleStrategy")
    void otherNames(String columnName, boolean defaultValLoads, boolean explicitValLoads, boolean xmlLoads) {
        verifyOutcomes(columnName, defaultValLoads, explicitValLoads, xmlLoads);
    }

    static Stream<Arguments> otherNamesProducedBySimpleStrategy() {
        return Stream.of(
            // These representative letters and decimal digits are valid everywhere.
            arguments("prénom", LOADS, LOADS, LOADS),
            arguments("名前", LOADS, LOADS, LOADS),
            arguments("é١", LOADS, LOADS, LOADS),
            arguments("pre_nom", LOADS, LOADS, LOADS),
            arguments("_١٢٣abc", LOADS, LOADS, LOADS),
            // U+1885 is a letter in Unicode 8.0, which is the version that the strategy uses.
            arguments("\u1885", LOADS, LOADS, LOADS),

            // These numbers are allowed in an XML name, so they are valid everywhere.
            arguments("H\u2082O", LOADS, LOADS, LOADS),
            arguments("a\u2074", LOADS, LOADS, LOADS),
            arguments("a\u216B", LOADS, LOADS, LOADS),

            // These characters are accepted as part of a column name, but not in an XML name. The default val - the
            // name used as a path - is therefore not accepted, and neither is the XML template, which uses the name
            // as an element name. The micro sign U+00B5 is not the Greek letter mu U+03BC, which is valid everywhere.
            arguments("a\u00B2", REJECTED, LOADS, REJECTED),
            arguments("x\u00BD", REJECTED, LOADS, REJECTED),
            arguments("a\u00B3", REJECTED, LOADS, REJECTED),
            arguments("a\u2460", REJECTED, LOADS, REJECTED),
            arguments("a\u2776", REJECTED, LOADS, REJECTED),
            arguments("\u00B5g", REJECTED, LOADS, REJECTED),
            arguments("a\u00BA", REJECTED, LOADS, REJECTED),
            arguments("\u03BCg", LOADS, LOADS, LOADS),

            // Quoted names. The default val is then a string literal, and the XML template's val is not a valid path.
            arguments("\"Mixed Name\"", LOADS, LOADS, REJECTED),
            arguments("\"a,b\"", LOADS, LOADS, REJECTED),

            // Names made only of underscores.
            arguments("_", LOADS, LOADS, LOADS),
            arguments("__", LOADS, LOADS, LOADS),
            arguments("___", LOADS, LOADS, LOADS)
        );
    }

    private void verifyOutcomes(String columnName, boolean defaultValLoads, boolean explicitValLoads, boolean xmlLoads) {
        StructType schema = new StructType()
            .add("id", DataTypes.IntegerType)
            .add(columnName, DataTypes.StringType);

        TdeInputs jsonInputs = new TdeInputs("junit", "simple_names").withCollections("simple-names");
        verifyOutcome("JSON template with the default val", defaultValLoads,
            new JsonTdeBuilder().buildTde(jsonInputs, new SparkColumnIterator(schema, jsonInputs)));

        TdeInputs explicitValInputs = new TdeInputs("junit", "simple_names")
            .withCollections("simple-names")
            .withColumnVals(Map.of(columnName, "node('" + columnName + "')"));
        verifyOutcome("JSON template with a node() val", explicitValLoads,
            new JsonTdeBuilder().buildTde(explicitValInputs, new SparkColumnIterator(schema, explicitValInputs)));

        TdeInputs xmlInputs = new TdeInputs("junit", "simple_names")
            .withCollections("simple-names")
            .withXmlRootName("row", "org:example");
        verifyOutcome("XML template", xmlLoads,
            new XmlTdeBuilder().buildTde(xmlInputs, new SparkColumnIterator(schema, xmlInputs)));
    }

    private void verifyOutcome(String variant, boolean expectedToLoad, TdeTemplate template) {
        if (expectedToLoad) {
            verifyTdeCanBeLoaded(template);
        } else {
            FluxException ex = assertThrows(FluxException.class, () -> verifyTdeCanBeLoaded(template),
                variant + " was expected to be rejected");
            assertTrue(ex.getMessage().contains("TDE-INVALIDTEMPLATE"),
                "Unexpected error for the " + variant + ": " + ex.getMessage());
        }
    }
}
