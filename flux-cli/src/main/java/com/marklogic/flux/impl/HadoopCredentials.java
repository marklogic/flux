/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.impl;

import org.apache.hadoop.conf.ConfigRedactor;
import org.apache.hadoop.conf.Configuration;

import java.util.List;
import java.util.regex.Pattern;

import static org.apache.hadoop.fs.CommonConfigurationKeysPublic.HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS;
import static org.apache.hadoop.fs.CommonConfigurationKeysPublic.HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS_DEFAULT;

/**
 * Adds a credential to a Hadoop configuration and ensures that Hadoop will redact its value - e.g. when the
 * configuration is dumped or logged.
 * <p>
 * Hadoop redacts the value of any key that matches a pattern in {@code hadoop.security.sensitive-config-keys}. As of
 * Hadoop 3.5.0, the default patterns cover an Azure account key, an S3 secret key, and an S3 session token, but not an
 * Azure SAS token. The default patterns can also be replaced by a user or by the environment that Flux runs in. So
 * rather than depend on the default patterns, each credential is checked after it is set, and a pattern is only
 * added when the credential would not otherwise be redacted.
 */
final class HadoopCredentials {

    /**
     * One pattern for each kind of credential key that Flux sets. A key includes a dynamic value - a storage account,
     * a container, or a bucket - so each pattern matches every key of its kind. As with the default patterns, Hadoop
     * looks for a pattern anywhere within a key. A pattern must not contain a comma, as that is the delimiter in the
     * list of patterns.
     */
    private static final List<String> KEY_PATTERNS = List.of(
        "fs\\.azure\\.account\\.key\\..*",
        "fs\\.azure\\.sas\\..*",
        "fs\\.s3a\\.(.*\\.)?secret\\.key",
        "fs\\.s3a\\.(.*\\.)?session\\.token"
    );

    private HadoopCredentials() {
    }

    /**
     * Sets the given key and ensures that Hadoop will redact its value.
     */
    static void set(Configuration conf, String key, String value) {
        conf.set(key, value);
        if (!isRedacted(conf, key)) {
            addKeyPattern(conf, findKeyPattern(key));
        }
    }

    private static boolean isRedacted(Configuration conf, String key) {
        final String value = "value";
        try {
            return !value.equals(new ConfigRedactor(conf).redact(key, value));
        } catch (RuntimeException e) {
            // The existing list has an invalid pattern, which this class is not responsible for. The list is still
            // added to, so that it is correct for this key once the invalid pattern is fixed.
            return false;
        }
    }

    private static String findKeyPattern(String key) {
        return KEY_PATTERNS.stream()
            .filter(pattern -> Pattern.compile(pattern).matcher(key).find())
            .findFirst()
            // Not expected to happen, as a pattern should exist for each key passed to this class.
            .orElseGet(() -> "^" + Pattern.quote(key) + "$");
    }

    private static void addKeyPattern(Configuration conf, String keyPattern) {
        // When the key is not set, Hadoop uses its default patterns; those must be kept.
        String keyPatterns = conf.get(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS, HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS_DEFAULT);
        conf.set(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS,
            OptionsUtil.hasText(keyPatterns) ? keyPatterns.trim() + "," + keyPattern : keyPattern);
    }
}
