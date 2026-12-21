/*
 * Copyright (c) 2024-2026 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.impl;

import org.apache.hadoop.conf.ConfigRedactor;
import org.apache.hadoop.conf.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static org.apache.hadoop.fs.CommonConfigurationKeysPublic.HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS;
import static org.junit.jupiter.api.Assertions.*;

class HadoopCredentialsTest {

    private static final String SECRET = "the-secret";

    private final Configuration conf = new Configuration();

    /**
     * If this fails after a Hadoop upgrade, Hadoop no longer redacts one of these keys by default. That is not a
     * problem, as a pattern is then added for it, but the documentation of {@link HadoopCredentials} should be updated.
     */
    @ParameterizedTest
    @ValueSource(strings = {
        "fs.azure.account.key.acct.blob.core.windows.net",
        "fs.azure.account.key.acct.dfs.core.windows.net",
        "fs.s3a.secret.key",
        "fs.s3a.session.token",
        "fs.s3a.bucket.my-bucket.secret.key",
        "fs.s3a.bucket.my-bucket.session.token"
    })
    void keyRedactedByHadoopDefaults(String key) {
        final String originalPatterns = conf.get(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS);

        HadoopCredentials.set(conf, key, SECRET);

        assertEquals(SECRET, conf.get(key));
        assertRedacted(key);
        assertEquals(originalPatterns, conf.get(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS),
            "Hadoop redacts this key by default, so the list of patterns should not have been modified.");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "fs.azure.sas.my-container.acct.blob.core.windows.net",
        "fs.azure.sas.fixed.token.acct.dfs.core.windows.net"
    })
    void keyNotRedactedByHadoopDefaults(String key) {
        assertNotRedacted(key);

        HadoopCredentials.set(conf, key, SECRET);

        assertEquals(SECRET, conf.get(key));
        assertRedacted(key);
        assertRedacted("fs.azure.account.key.acct.blob.core.windows.net");
        assertRedacted("some.password");
        assertNotRedacted("fs.azure.account.auth.type.acct.dfs.core.windows.net");
        assertNotRedacted("fs.azure.account.hns.enabled.acct.blob.core.windows.net");
        assertNotRedacted("fs.s3a.endpoint");
    }

    @Test
    void patternIsOnlyAddedOnce() {
        HadoopCredentials.set(conf, "fs.azure.sas.container1.acct.blob.core.windows.net", SECRET);
        final String patterns = conf.get(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS);

        HadoopCredentials.set(conf, "fs.azure.sas.container2.acct.blob.core.windows.net", SECRET);
        HadoopCredentials.set(conf, "fs.azure.sas.fixed.token.acct.dfs.core.windows.net", SECRET);

        assertEquals(patterns, conf.get(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS),
            "The first Azure SAS key added a pattern that covers every Azure SAS key.");
        assertEquals(1, getPatterns().stream().filter(pattern -> pattern.contains("sas")).count());
    }

    @Test
    void patternsAreNotSetInConfiguration() {
        Configuration confWithoutDefaults = new Configuration(false);
        assertNull(confWithoutDefaults.get(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS));

        HadoopCredentials.set(confWithoutDefaults, "fs.azure.sas.fixed.token.acct.dfs.core.windows.net", SECRET);

        ConfigRedactor redactor = new ConfigRedactor(confWithoutDefaults);
        assertNotEquals(SECRET, redactor.redact("fs.azure.sas.fixed.token.acct.dfs.core.windows.net", SECRET));
        assertNotEquals(SECRET, redactor.redact("some.password", SECRET), "When the list of patterns is not set, " +
            "Hadoop uses default patterns. Those must still apply after a pattern is added.");
        assertNotEquals(SECRET, redactor.redact("fs.s3a.secret.key", SECRET));
    }

    @Test
    void userHasReplacedDefaultPatterns() {
        conf.set(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS, "my.custom.key$");
        List<String> keys = List.of(
            "fs.azure.account.key.acct.blob.core.windows.net",
            "fs.azure.sas.my-container.acct.blob.core.windows.net",
            "fs.azure.sas.fixed.token.acct.dfs.core.windows.net",
            "fs.s3a.secret.key",
            "fs.s3a.bucket.my-bucket.secret.key",
            "fs.s3a.session.token",
            "fs.s3a.bucket.my-bucket.session.token"
        );
        keys.forEach(this::assertNotRedacted);

        keys.forEach(key -> HadoopCredentials.set(conf, key, SECRET));

        keys.forEach(this::assertRedacted);
        assertRedacted("this.is.my.custom.key");
        assertNotRedacted("fs.s3a.access.key");
        assertNotRedacted("fs.s3a.endpoint");
        assertEquals(5, getPatterns().size(), "Expecting the user's pattern and one pattern for each of the 4 kinds " +
            "of credentials; actual patterns: " + getPatterns());
    }

    @Test
    void existingPatternIsInvalid() {
        conf.set(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS, "[");
        final String key = "fs.azure.sas.fixed.token.acct.dfs.core.windows.net";

        assertDoesNotThrow(() -> HadoopCredentials.set(conf, key, SECRET), "An invalid pattern that the user has " +
            "configured is not a reason to fail, as Hadoop only uses the patterns when a configuration is dumped.");

        assertEquals(SECRET, conf.get(key));
        assertEquals(List.of("[", "fs\\.azure\\.sas\\..*"), getPatterns());
    }

    @Test
    void emptyListOfPatterns() {
        conf.set(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS, " ");

        HadoopCredentials.set(conf, "fs.s3a.secret.key", SECRET);

        assertRedacted("fs.s3a.secret.key");
        assertEquals(1, getPatterns().size());
    }

    @Test
    void keyWithoutKnownPattern() {
        HadoopCredentials.set(conf, "some.other.key", SECRET);

        assertRedacted("some.other.key");
        assertNotRedacted("some.other.key2", "The pattern should only match the exact key.");
        assertNotRedacted("some_other_key");
    }

    private List<String> getPatterns() {
        return Arrays.asList(conf.getTrimmedStrings(HADOOP_SECURITY_SENSITIVE_CONFIG_KEYS));
    }

    private void assertRedacted(String key) {
        assertNotEquals(SECRET, new ConfigRedactor(conf).redact(key, SECRET), "Expected to be redacted: " + key);
    }

    private void assertNotRedacted(String key) {
        assertNotRedacted(key, "Expected to not be redacted: " + key);
    }

    private void assertNotRedacted(String key, String message) {
        assertEquals(SECRET, new ConfigRedactor(conf).redact(key, SECRET), message);
    }
}
