package com.example.cashregister.core.output;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.shared.io.FilesWrapper;
import org.apache.commons.io.FileUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.core.Is.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests the file factory of {@link CalculateChangeResultsWriter}: it creates the output file, and reports a file it
 * cannot open. Runs in a Spring context from {@link TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CalculateChangeResultsWriterCreateTests {
    /**
     * Creates the results writers; see {@link CalculateChangeResultsWriter.Factory}.
     */
    @Autowired
    private CalculateChangeResultsWriter.Factory resultsWriterFactory;

    /**
     * A writer created for a file that does not exist yet creates it, and is closed so the file is not left open.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void create_createsFile_test() throws IOException {
        final Path tempDir = Files.createTempDirectory(FilesWrapper.TEMP_PREFIX);
        try {
            final Path outputFile = tempDir.resolve(CalculateChangeResultsWriter.DEFAULT_OUTPUT_FILENAME);
            try (final CalculateChangeResultsWriter _ = this.resultsWriterFactory.create(outputFile)) {
                MatcherAssert.assertThat(Files.exists(outputFile), is(true));
            }
        }
        finally {
            FileUtils.deleteQuietly(tempDir.toFile());
        }
    }

    /**
     * A file in a directory that does not exist cannot be opened, so creating its writer fails with
     * {@link FilesWrapper.NewBufferedWriterException}, before any writer exists that would need closing.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void create_missingDirectory_NewBufferedWriterException_test() throws IOException {
        final Path tempDir = Files.createTempDirectory(FilesWrapper.TEMP_PREFIX);
        try {
            final Path outputFile = tempDir
                    .resolve("missing")
                    .resolve(CalculateChangeResultsWriter.DEFAULT_OUTPUT_FILENAME)
                    ;
            assertThrows(FilesWrapper.NewBufferedWriterException.class, () -> {
                this.resultsWriterFactory.create(outputFile);
            });
        }
        finally {
            FileUtils.deleteQuietly(tempDir.toFile());
        }
    }
}
