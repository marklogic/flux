/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.api;

/**
 * Defines a strategy for sanitizing the column names in a Dataset read from a structured data source - such as a
 * CSV file or a JDBC table - before the column values are used to construct JSON or XML documents. Sanitizing
 * column names can avoid problems with characters that are not supported by certain MarkLogic features, such as TDE
 * column names and SQL queries.
 *
 * @since 2.2.0
 */
public enum ColumnNameStrategy {

    /**
     * Column names are left as-is. This is the default, for backwards compatibility.
     */
    NONE,

    /**
     * Changes unquoted column names for use as MarkLogic TDE column names, default XPath expressions, and XML
     * element names. Each character is classified by its Unicode 8.0 general category and is never removed:
     * <ul>
     *     <li>A letter or {@code _} is kept.</li>
     *     <li>A decimal digit is kept; if it is the first character, {@code _} is added in front of it.</li>
     *     <li>Any other number, such as {@code Ⅻ}, is kept, unless it is the first character, in which case it is
     *     replaced with {@code _}.</li>
     *     <li>Any other character - including whitespace, punctuation, symbols such as {@code $}, {@code #}, and
     *     {@code @}, combining marks, characters outside the Basic Multilingual Plane, and characters added to
     *     Unicode after version 8.0 - is replaced with {@code _}.</li>
     *     <li>Letters and numbers rejected by MarkLogic 12.2 TDE name or XPath/XML-name validation are also replaced
     *     with {@code _}, regardless of category. These include {@code ª}, {@code µ}, {@code º}, {@code ²},
     *     {@code ½}, {@code ①}, and certain Indic, Tibetan, CJK compatibility, and Hebrew presentation letters.</li>
     * </ul>
     * Each replaced character becomes one {@code _}: runs are not collapsed, nothing is trimmed, letters are not
     * converted to ASCII, and no Unicode normalization is applied. A name of at least three characters that starts
     * and ends with {@code "} and contains no other {@code "} is left unchanged. For example,
     * {@code First/Last Name} becomes {@code First_Last_Name}, {@code 1stPlace} becomes {@code _1stPlace},
     * {@code Amount (Net. Sales)} becomes {@code Amount__Net__Sales_}, {@code email@domain} becomes
     * {@code email_domain}, {@code area²} becomes {@code area_}, and {@code prénom} is unchanged. A
     * {@link FluxException} is thrown if an unquoted column name is empty, exceeds 128 characters after sanitization,
     * or conflicts with another unquoted column name in a case-insensitive comparison. Names are not truncated or
     * automatically suffixed to resolve collisions. Quoted names retain their existing behavior and are not subject
     * to these new checks.
     * <p>
     * A generated TDE template uses the sanitized name as its default {@code val}. Deliberate overrides supplied via
     * {@link TdeOptions#columnVals(java.util.Map)} must be keyed by that name. Quoted names remain unsuitable for XML
     * element names; their default {@code val} is a string literal instead of a path to the data.
     */
    SIMPLE
}
