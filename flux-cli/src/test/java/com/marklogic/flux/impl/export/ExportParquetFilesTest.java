/*
 * Copyright (c) 2024-2025 Progress Software Corporation and/or its subsidiaries or affiliates. All Rights Reserved.
 */
package com.marklogic.flux.impl.export;

import com.marklogic.flux.AbstractTest;
import com.marklogic.flux.api.SaveMode;
import com.marklogic.flux.junit5.TestDataReloader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(TestDataReloader.class)
class ExportParquetFilesTest extends AbstractTest {

    private static final byte[] ZSTD_FRAME_MAGIC = {(byte) 0x28, (byte) 0xB5, (byte) 0x2F, (byte) 0xFD};

    @Test
    void test(@TempDir Path tempDir) {
        run(
            "export-parquet-files",
            "--connection-string", makeConnectionString(),
            "--query", READ_AUTHORS_OPTIC_QUERY,
            "--path", tempDir.toFile().getAbsolutePath()
        );

        File[] files = tempDir.toFile().listFiles(file -> file.getName().endsWith(".snappy.parquet"));
        assertEquals(1, files.length, "Expecting 1 file as the default, with Spark defaulting to snappy for compression.");

        assertEquals(1, tempDir.toFile().listFiles().length, "Flux should not include Spark SUCCESS " +
            "files, nor checksum (.crc) files. Should just have the one .snappy.parquet file. We may later expose " +
            "configuration options for allowing these files to be created, if we get feedback asking for that.");

        // Read the files back in to ensure we get 15 rows
        run(
            "import-parquet-files",
            "--path", tempDir.toFile().getAbsolutePath(),
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "parquet-test"
        );

        assertCollectionSize("parquet-test", 15);
    }

    @Test
    void saveMode(@TempDir Path tempDir) {
        String stderr = runAndReturnStderr(
            "export-parquet-files",
            "--connection-string", makeConnectionString(),
            "--query", READ_AUTHORS_OPTIC_QUERY,
            "--path", tempDir.toFile().getAbsolutePath(),
            "--mode", SaveMode.ERRORIFEXISTS.name()
        );

        assertTrue(stderr.contains("already exists"), "This test is just verifying that --mode is interpreted " +
            "correctly; unexpected stderr: " + stderr);
        assertTrue(tempDir.toFile().exists(), "Verifying the temp dir exists, which also prevents Sonar from " +
            "complaining that the tempDir isn't used (even though it is above).");
    }

    @Test
    void dynamicParameter(@TempDir Path tempDir) {
        run(
            "export-parquet-files",
            "--connection-string", makeConnectionString(),
            "--query", READ_AUTHORS_OPTIC_QUERY,
            "--partitions", "2",
            "--file-count", "2",
            "--path", tempDir.toFile().getAbsolutePath(),
            "--spark-prop", "compression=gzip"
        );

        File[] files = tempDir.toFile().listFiles(file -> file.getName().endsWith(".gz.parquet"));
        assertEquals(2, files.length, "Expecting 2 gzipped Parquet files since --file-count is 2, and the " +
            "compression option should tell Spark Parquet to use gzip instead of snappy.");
    }

    /**
     * Spark uses zstd-jni to compress and decompress zstd Parquet files.
     */
    @Test
    void zstdCompression(@TempDir Path tempDir) {
        exportZstdParquetFile(tempDir);

        run(
            "import-parquet-files",
            "--path", tempDir.toFile().getAbsolutePath(),
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "parquet-test"
        );

        assertCollectionSize("parquet-test", 15);
    }

    /**
     * A corrupted zstd Parquet file should be handled like any other file that cannot be read.
     */
    @Test
    void corruptedZstdPayload(@TempDir Path tempDir) throws IOException {
        File file = exportZstdParquetFile(tempDir);
        byte[] content = Files.readAllBytes(file.toPath());
        int frameStart = indexOf(content, ZSTD_FRAME_MAGIC);
        assertTrue(frameStart > 0, "Expected the Parquet file to contain a zstd frame");
        Arrays.fill(content, frameStart + ZSTD_FRAME_MAGIC.length, frameStart + ZSTD_FRAME_MAGIC.length + 16, (byte) 0xFF);
        Files.write(file.toPath(), content);

        run(
            "import-parquet-files",
            "--path", file.getAbsolutePath(),
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "parquet-test"
        );
        assertCollectionSize("By default, Flux should skip a file it cannot read", "parquet-test", 0);

        String stderr = runAndReturnStderr(1,
            "import-parquet-files",
            "--path", file.getAbsolutePath(),
            "--connection-string", makeConnectionString(),
            "--permissions", DEFAULT_PERMISSIONS,
            "--collections", "parquet-test",
            "--abort-on-read-failure"
        );
        assertTrue(stderr.contains("Error:"), "Unexpected stderr: " + stderr);
        assertCollectionSize("parquet-test", 0);
    }

    private File exportZstdParquetFile(Path tempDir) {
        run(
            "export-parquet-files",
            "--connection-string", makeConnectionString(),
            "--query", READ_AUTHORS_OPTIC_QUERY,
            "--file-count", "1",
            "--path", tempDir.toFile().getAbsolutePath(),
            "--spark-prop", "compression=zstd"
        );

        File[] files = tempDir.toFile().listFiles(file -> file.getName().endsWith(".zstd.parquet"));
        assertEquals(1, files.length, "Expecting 1 zstd Parquet file since --file-count is 1.");
        return files[0];
    }

    private static int indexOf(byte[] content, byte[] target) {
        for (int i = 0; i <= content.length - target.length; i++) {
            if (Arrays.equals(content, i, i + target.length, target, 0, target.length)) {
                return i;
            }
        }
        return -1;
    }
}
