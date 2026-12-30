/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.impl.importdata;

import com.marklogic.flux.api.ColumnNameStrategy;
import com.marklogic.flux.api.FluxException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SimpleColumnNameSanitizerTest {

    private final ColumnNameSanitizer sanitizer = new SimpleColumnNameSanitizer();

    private static final Pattern VALID_NAME = Pattern.compile(
        "^[\\p{L}\\u1885\\u1886_][\\p{L}\\p{N}\\u1885\\u1886_]*$");

    private void verify(String[] expected, String... columnNames) {
        assertArrayEquals(expected, sanitizer.sanitize(columnNames));
    }

    @Test
    void forStrategy() {
        assertInstanceOf(SimpleColumnNameSanitizer.class, ColumnNameSanitizer.forStrategy(ColumnNameStrategy.SIMPLE));
        assertNull(ColumnNameSanitizer.forStrategy(ColumnNameStrategy.NONE));
        assertNull(ColumnNameSanitizer.forStrategy(null));
    }

    @Test
    void replacesEachUnsupportedCharacterWithOneUnderscore() {
        verify(new String[]{"first__name", "c___d", "e___f"}, "first. name", "c...d", "e - f");
    }

    @Test
    void preservesOriginalUnderscores() {
        verify(new String[]{"_id_", "a__b", "___", "x__y", "__z"}, "_id_", "a__b", "___", "x_.y", "._z");
    }

    @Test
    void replacesLeadingAndTrailingUnsupportedCharacters() {
        verify(new String[]{"__spaced__", "_name_"}, "  spaced  ", "(name)");
    }

    @Test
    void leavesAlreadyValidNamesUnchanged() {
        verify(new String[]{"validName1", "valid_name_2"}, "validName1", "valid_name_2");
    }

    @Test
    void keepsPrecomposedLetters() {
        verify(new String[]{"prénom", "Müller", "niño"}, "prénom", "Müller", "niño");
    }

    @Test
    void replacesCombiningMarksWithoutNormalizing() {
        // "e" followed by the combining acute accent U+0301, i.e. the NFD form of "é".
        verify(new String[]{"pre_nom"}, "pr\u0065\u0301nom");
    }

    @Test
    void keepsLatinLettersWithoutFolding() {
        verify(new String[]{"straße", "Æther", "cœur", "Øst", "Ðord", "Þor"},
            "straße", "Æther", "cœur", "Øst", "Ðord", "Þor");
    }

    @Test
    void keepsPrecomposedLettersAndReplacesSeparateMarks() {
        verify(new String[]{"\u01FFre", "\u00F8_re2", "\u01FD", "\u00E6_x", "\u01E3y", "\u00E6_z", "\u01FE", "\u01FCb", "\u01E2c"},
            "\u01FFre", "\u00F8\u0301re2",
            "\u01FD", "\u00E6\u0301x",
            "\u01E3y", "\u00E6\u0304z",
            "\u01FE", "\u01FCb", "\u01E2c");
    }

    @Test
    void keepsLettersAndUnderscores() {
        verify(new String[]{"_prénom_", "straße__nr", "Æ_ø", "_Müller_name"},
            "_prénom_", "straße__nr", "Æ_ø", "_Müller.name");
    }

    @Test
    void keepsLettersFromAnyScript() {
        verify(new String[]{"na\u4e2d\u6587me", "name2"}, "na\u4e2d\u6587me", "name2");
    }

    @ParameterizedTest
    @MethodSource("specificationCases")
    void specificationCases(String input, String expected) {
        verify(new String[]{expected}, input);
    }

    static Stream<Arguments> specificationCases() {
        return Stream.of(
            Arguments.of("First/Last Name", "First_Last_Name"),
            Arguments.of("it's-valid", "it_s_valid"),
            Arguments.of("1stPlace", "_1stPlace"),
            Arguments.of("$foo", "_foo"),
            Arguments.of("#foo", "_foo"),
            Arguments.of("@foo", "_foo"),
            Arguments.of("a$#@9", "a___9"),
            Arguments.of("\"Mixed Name\"", "Mixed_Name"),
            Arguments.of("\"a\"b\"", "a_b"),
            Arguments.of("a\uD83D\uDE00b", "a_b"),
            Arguments.of("\u00E9\u0661", "\u00E9\u0661"),
            Arguments.of("\u1885", "\u1885"),
            Arguments.of("a\u1CF2", "a_"),
            Arguments.of("\u1C90", "_"),
            Arguments.of("a\u0301", "a_"),
            Arguments.of("a".repeat(128), "a".repeat(128)),
            Arguments.of("1" + "a".repeat(126), "_1" + "a".repeat(126)),
            Arguments.of("a/b", "a_b"),
            Arguments.of("a-b", "a_b")
        );
    }

    @Test
    void leadingNumbers() {
        verify(new String[]{"_2024", "_\u0661\u0662\u0663abc", "_\uFF11st", "_nd", "_", "_1__Total", "_2nd", "a_", "x_"},
            "2024", "\u0661\u0662\u0663abc", "\uFF11st", "\u00B2nd", "\u216B", "(1) Total", "\u03012nd", "a\u00B2", "x\u00BD");
    }

    @ParameterizedTest
    @CsvSource({
        "0x00AA,0x00AA", "0x00B2,0x00B3", "0x00B5,0x00B5", "0x00B9,0x00BA", "0x00BC,0x00BE",
        "0x2460,0x249B", "0x24EA,0x24FF", "0x2776,0x2793",
        "0x0958,0x095F", "0x09DC,0x09DD", "0x09DF,0x09DF", "0x0A33,0x0A33", "0x0A36,0x0A36",
        "0x0A59,0x0A5B", "0x0A5E,0x0A5E", "0x0B5C,0x0B5D",
        "0x0F43,0x0F43", "0x0F4D,0x0F4D", "0x0F52,0x0F52", "0x0F57,0x0F57", "0x0F5C,0x0F5C", "0x0F69,0x0F69",
        "0xFACF,0xFAD1", "0xFAD5,0xFAD7", "0xFB1D,0xFB1D", "0xFB1F,0xFB1F",
        "0xFB2A,0xFB36", "0xFB38,0xFB3C", "0xFB3E,0xFB3E", "0xFB40,0xFB41", "0xFB43,0xFB44", "0xFB46,0xFB4E"
    })
    void replacesAllCharactersRejectedByLiveTdeAndXPathProbes(int start, int end) {
        for (int cp = start; cp <= end; cp++) {
            String character = Character.toString(cp);
            verify(new String[]{"_b", "a_b", "a_", "__"},
                character + "b", "a" + character + "b", "a" + character, character + character);
        }
    }

    @Test
    void preservesCompatibleUnicodeIncludingOtherNumbersAndNfcUnstableLetters() {
        verify(new String[]{"H\u2082O", "a\u2074", "a\u216B", "\u03BCg", "\uFA6Cb", "\uFAD4b", "\u1F71b"},
            "H\u2082O", "a\u2074", "a\u216B", "\u03BCg", "\uFA6Cb", "\uFAD4b", "\u1F71b");
    }

    @Test
    void incompatibleCharactersCanCollideAfterReplacement() {
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{"area\u00B2", "area\u00B3"}));
        assertEquals("Unable to apply the 'SIMPLE' column name strategy; columns 'area\u00B2' and 'area\u00B3' " +
            "both sanitize to 'area_'.", ex.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"Name,name,Name,name", "Item Name,item_name,Item_Name,item_name", "\u00C9tage,\u00E9tage,\u00C9tage,\u00E9tage",
        "\"Name\",\"name\",Name,name"})
    void caseInsensitiveCollisions(String first, String second, String firstResult, String secondResult) {
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{first, second}));
        assertEquals(("Unable to apply the 'SIMPLE' column name strategy; columns '%s' and '%s' sanitize to '%s' " +
            "and '%s', which differ only by case.").formatted(first, second, firstResult, secondResult),
            ex.getMessage());
    }

    @Test
    void lengthLimitAppliesToResultInsteadOfInputOrByteCount() {
        for (String character : new String[]{"a", "\u00E9", "\u30A2", "\u4E2D"}) {
            String accepted = character.repeat(128);
            verify(new String[]{accepted}, accepted);
            FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{character.repeat(129)}));
            assertTrue(ex.getMessage().contains("129 characters, exceeding the maximum of 128."));
        }
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{"1" + "a".repeat(127)}));
        assertTrue(ex.getMessage().contains("129 characters, exceeding the maximum of 128."),
            "A leading digit adds an underscore, so a 128-character input can be too long.");
        verify(new String[]{"_".repeat(128)}, "\uD83D\uDE00".repeat(128));
    }

    @Test
    void specialCharacters() {
        verify(new String[]{"_price", "email_domain", "zip_code", "a___9", "__x_", "_"},
            "$price", "email@domain", "zip#code", "a$#@9", "$#x@", "@");
    }

    @Test
    void specialCharactersCanCollideWithEachOther() {
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{"$foo", "#foo"}));
        assertEquals("Unable to apply the 'SIMPLE' column name strategy; columns '$foo' and '#foo' " +
            "both sanitize to '_foo'.", ex.getMessage());
    }

    @Test
    void quotedNames() {
        verify(new String[]{"x", "a_b", "area_"}, "\"x\"", "\"a,b\"", "\"area\u00B2\"");
        verify(new String[]{"__", "a_b", "_abc", "abc_"}, "\"\"\"\"", "\"a\"b\"", "\"abc", "abc\"");
    }

    @Test
    void enclosingQuotesDoNotCountTowardsTheLengthLimit() {
        verify(new String[]{"a".repeat(128)}, "\"" + "a".repeat(128) + "\"");
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{"\"" + "a".repeat(129) + "\""}));
        assertTrue(ex.getMessage().contains("129 characters, exceeding the maximum of 128."));
    }

    @Test
    void collidingSanitizedNames() {
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{"first.name", "first-name"}));
        assertEquals("Unable to apply the 'SIMPLE' column name strategy; columns 'first.name' and 'first-name' " +
            "both sanitize to 'first_name'.", ex.getMessage());
    }

    @Test
    void newCollisionFromLeadingDigit() {
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{"1st", "_1st"}));
        assertEquals("Unable to apply the 'SIMPLE' column name strategy; columns '1st' and '_1st' " +
            "both sanitize to '_1st'.", ex.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"a b,a b,a_b", "\"x\",\"x\",x", "\"Mixed Name\",Mixed_Name,Mixed_Name"})
    void duplicateFinalNamesAreACollision(String first, String second, String result) {
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{first, second}));
        assertEquals(("Unable to apply the 'SIMPLE' column name strategy; columns '%s' and '%s' " +
            "both sanitize to '%s'.").formatted(first, second, result), ex.getMessage());
    }

    @Test
    void emptyColumnName() {
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{"", "id"}));
        assertEquals("Unable to apply the 'SIMPLE' column name strategy to column ''; the resulting column " +
            "name is empty.", ex.getMessage());
    }

    @Test
    void emptyQuotedColumnName() {
        FluxException ex = assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{"\"\""}));
        assertEquals("Unable to apply the 'SIMPLE' column name strategy to column '\"\"'; the resulting column " +
            "name is empty.", ex.getMessage());
    }

    @Test
    void everyBmpCodePointProducesAValidIdempotentName() {
        for (int cp = 0; cp <= 0xFFFF; cp++) {
            String s = String.valueOf((char) cp);
            for (String name : new String[]{s, "a" + s, s + "a", s + s, "\"" + s + "\"", "1" + s}) {
                verifyValidAndIdempotent(name);
            }
        }
        for (String supplementary : new String[]{"\uD83D\uDE00", "\uD801\uDC00", "\uD840\uDC00"}) {
            verifyValidAndIdempotent(supplementary);
            verifyValidAndIdempotent("a" + supplementary + "b");
        }
    }

    private void verifyValidAndIdempotent(String name) {
        if ("\"\"".equals(name)) {
            assertThrows(FluxException.class, () -> sanitizer.sanitize(new String[]{name}));
            return;
        }
        String result = sanitizer.sanitize(new String[]{name})[0];
        assertTrue(VALID_NAME.matcher(result).matches(), "Unexpected result for input: " + name.codePoints().boxed().toList() + "; result: " + result);
        assertEquals(result, sanitizer.sanitize(new String[]{result})[0]);
    }
}
