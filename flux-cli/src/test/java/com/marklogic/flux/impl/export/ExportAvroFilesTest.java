/*
 * Copyright (c) 2024-2025 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.impl.export;

import com.marklogic.flux.AbstractTest;
import com.marklogic.flux.junit5.TestDataReloader;
import org.apache.avro.file.DataFileReader;
import org.apache.avro.generic.GenericDatumReader;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(TestDataReloader.class)
class ExportAvroFilesTest extends AbstractTest {

    @Test
    void test(@TempDir Path tempDir) {
        run(
            "export-avro-files",
            "--connection-string", makeConnectionString(),
            "--query", READ_AUTHORS_OPTIC_QUERY,
            "--partitions", "4",
            "--path", tempDir.toFile().getAbsolutePath()
        );

        File[] files = tempDir.toFile().listFiles(file -> file.getName().endsWith(".avro"));
        assertTrue(files.length <= 4, "Expecting at most 1 file per partition. We may get less than 4 if the Optic " +
            "rows are randomly assigned to only 3 partitions instead of 4. Actual count: " + files.length);

        // Read the files back in to ensure we get 15 rows
        run(
            "import-avro-files",
            "--path", tempDir.toFile().getAbsolutePath(),
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "avro-test"
        );

        assertCollectionSize("avro-test", 15);
    }

    /**
     * Unlike Parquet and ORC files, setting a different compression doesn't result in a different filename that can
     * be asserted on when using Avro. So to verify that dynamic params are recognized, this intentionally causes an
     * error with a dynamic param.
     */
    @Test
    void dynamicParameter(@TempDir Path tempDir) {
        String stderr = runAndReturnStderr(
            "export-avro-files",
            "--connection-string", makeConnectionString(),
            "--query", READ_AUTHORS_OPTIC_QUERY,
            "--partitions", "2",
            "--path", tempDir.toFile().getAbsolutePath(),
            "--spark-prop", "avroSchema=intentionally-invalid"
        );

        assertTrue(stderr.contains("Error: SchemaParseException: com.fasterxml.jackson.core.JsonParseException"),
            "This test is verifying that --spark-prop params are passed to the Avro data source. Since an invalid " +
                "Avro schema is being set, this test expects an error. Unexpected stderr: " + stderr);
        assertTrue(tempDir.toFile().exists(), "Making Sonar happy, which complains otherwise that the temp dir is not used.");
    }

    /**
     * Spark uses zstd-jni to compress and decompress zstd Avro files. The codec isn't part of the filename, so this
     * verifies it via the "avro.codec" metadata in the file header.
     */
    @Test
    void zstdCompression(@TempDir Path tempDir) throws IOException {
        run(
            "export-avro-files",
            "--connection-string", makeConnectionString(),
            "--query", READ_AUTHORS_OPTIC_QUERY,
            "--partitions", "1",
            "--path", tempDir.toFile().getAbsolutePath(),
            "--spark-prop", "compression=zstandard"
        );

        File[] files = tempDir.toFile().listFiles(file -> file.getName().endsWith(".avro"));
        assertEquals(1, files.length, "Expecting 1 Avro file, as there is a single partition.");
        try (DataFileReader<GenericRecord> reader = new DataFileReader<>(files[0], new GenericDatumReader<>())) {
            assertEquals("zstandard", reader.getMetaString("avro.codec"));
        }

        run(
            "import-avro-files",
            "--path", tempDir.toFile().getAbsolutePath(),
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "avro-test"
        );

        assertCollectionSize("avro-test", 15);
    }
}
