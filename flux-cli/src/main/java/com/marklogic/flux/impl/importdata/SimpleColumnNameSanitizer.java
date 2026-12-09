/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.impl.importdata;

import com.ibm.icu.lang.UCharacter;
import com.ibm.icu.lang.UCharacterCategory;
import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.util.VersionInfo;
import com.marklogic.flux.api.ColumnNameStrategy;
import com.marklogic.flux.api.FluxException;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Implements {@link ColumnNameStrategy#SIMPLE}; see that constant for the rules. Characters are classified with ICU4J
 * rather than {@link Character} so that the result reflects Unicode 8.0 regardless of the Unicode version of the JVM.
 */
class SimpleColumnNameSanitizer implements ColumnNameSanitizer {

    private static final VersionInfo UNICODE_8 = VersionInfo.getInstance(8, 0);
    private static final int MAX_COLUMN_NAME_LENGTH = 128;

    // Unicode categories alone are insufficient: these characters fail MarkLogic 12.2 TDE name or XPath/XML-name
    // validation. Keep the exceptions explicit rather than normalizing other, valid Unicode names.
    private static final UnicodeSet INCOMPATIBLE_NAME_CHARACTERS = new UnicodeSet(
        "[\\u00AA\\u00B2-\\u00B3\\u00B5\\u00B9-\\u00BA\\u00BC-\\u00BE"
            + "\\u2460-\\u249B\\u24EA-\\u24FF\\u2776-\\u2793"
            + "\\u0958-\\u095F\\u09DC-\\u09DD\\u09DF\\u0A33\\u0A36\\u0A59-\\u0A5B\\u0A5E"
            + "\\u0B5C-\\u0B5D\\u0F43\\u0F4D\\u0F52\\u0F57\\u0F5C\\u0F69"
            + "\\uFACF-\\uFAD1\\uFAD5-\\uFAD7\\uFB1D\\uFB1F\\uFB2A-\\uFB36\\uFB38-\\uFB3C"
            + "\\uFB3E\\uFB40-\\uFB41\\uFB43-\\uFB44\\uFB46-\\uFB4E]").freeze();

    @Override
    public String[] sanitize(String[] columnNames) {
        String[] newNames = new String[columnNames.length];
        Map<String, Integer> columnIndexByName = new HashMap<>();

        for (int i = 0; i < columnNames.length; i++) {
            String originalName = columnNames[i];
            if (isQuotedName(originalName)) {
                newNames[i] = originalName;
                continue;
            }
            String newName = sanitizeColumnName(originalName);
            if (newName.isEmpty()) {
                throw new FluxException(String.format(
                    "Unable to apply the '%s' column name strategy to column '%s'; the resulting column name is empty.",
                    ColumnNameStrategy.SIMPLE, originalName));
            }
            if (newName.length() > MAX_COLUMN_NAME_LENGTH) {
                throw new FluxException(String.format(
                    "Unable to apply the '%s' column name strategy to column '%s'; the resulting column name has " +
                        "%d characters, exceeding the maximum of %d.",
                    ColumnNameStrategy.SIMPLE, originalName, newName.length(), MAX_COLUMN_NAME_LENGTH));
            }
            Integer conflictingIndex = columnIndexByName.putIfAbsent(newName.toLowerCase(Locale.ROOT), i);
            if (conflictingIndex != null) {
                if (!newName.equals(newNames[conflictingIndex])) {
                    throw new FluxException(String.format(
                        "Unable to apply the '%s' column name strategy; columns '%s' and '%s' sanitize to '%s' " +
                            "and '%s', which differ only by case.",
                        ColumnNameStrategy.SIMPLE, columnNames[conflictingIndex], originalName,
                        newNames[conflictingIndex], newName));
                }
                throw new FluxException(String.format(
                    "Unable to apply the '%s' column name strategy; columns '%s' and '%s' both sanitize to '%s'.",
                    ColumnNameStrategy.SIMPLE, columnNames[conflictingIndex], originalName, newName));
            }
            newNames[i] = newName;
        }
        return newNames;
    }

    private static String sanitizeColumnName(String name) {
        StringBuilder result = new StringBuilder(name.length() + 1);
        for (int offset = 0; offset < name.length(); ) {
            final int codePoint = name.codePointAt(offset);
            final boolean first = offset == 0;
            final int category = unicode8Category(codePoint);
            if (INCOMPATIBLE_NAME_CHARACTERS.contains(codePoint)) {
                result.append('_');
            } else if (isLetter(category) || codePoint == '_') {
                result.appendCodePoint(codePoint);
            } else if (category == UCharacterCategory.DECIMAL_DIGIT_NUMBER) {
                if (first) {
                    result.append('_');
                }
                result.appendCodePoint(codePoint);
            } else if (!first && isNumber(category)) {
                result.appendCodePoint(codePoint);
            } else {
                result.append('_');
            }
            offset += Character.charCount(codePoint);
        }
        return result.toString();
    }

    private static boolean isQuotedName(String name) {
        return name.length() >= 3 && name.charAt(0) == '"' && name.charAt(name.length() - 1) == '"'
            && name.indexOf('"', 1) == name.length() - 1;
    }

    private static int unicode8Category(int codePoint) {
        if (codePoint > Character.MAX_VALUE) {
            return UCharacterCategory.UNASSIGNED;
        }
        VersionInfo age = UCharacter.getAge(codePoint);
        if (age.getMajor() == 0 || age.compareTo(UNICODE_8) > 0) {
            return UCharacterCategory.UNASSIGNED;
        }
        // These characters changed between letter and mark after Unicode 8.0.
        if (codePoint == 0x1885 || codePoint == 0x1886) {
            return UCharacterCategory.OTHER_LETTER;
        }
        if (codePoint == 0x1CF2 || codePoint == 0x1CF3) {
            return UCharacterCategory.COMBINING_SPACING_MARK;
        }
        return UCharacter.getType(codePoint);
    }

    private static boolean isLetter(int category) {
        return category >= UCharacterCategory.UPPERCASE_LETTER && category <= UCharacterCategory.OTHER_LETTER;
    }

    private static boolean isNumber(int category) {
        return category >= UCharacterCategory.DECIMAL_DIGIT_NUMBER && category <= UCharacterCategory.OTHER_NUMBER;
    }
}
