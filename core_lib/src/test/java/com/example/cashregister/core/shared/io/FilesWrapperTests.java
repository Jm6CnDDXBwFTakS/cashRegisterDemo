package com.example.cashregister.core.shared.io;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringStartsWith.startsWith;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link FilesWrapper}: temp files and directories, reading strings and the wrapper exceptions.
 * Runs in the context of {@code TestConfig}, the {@code @SpringBootConfiguration} that Spring Boot finds by searching
 * up the packages from this one; temp files and directories created are deleted by the test.
 */
@SpringBootTest
public class FilesWrapperTests {
    @Autowired
    private FilesWrapper filesWrapper;

    /**
     * A temp directory is created with the {@link FilesWrapper#TEMP_PREFIX} name prefix, then deleted.
     */
    @Test
    public void createTempDir_test() {
        final Path tempDirectory = this.filesWrapper.createTempDir();
        MatcherAssert.assertThat(tempDirectory.getFileName().toString(), startsWith(FilesWrapper.TEMP_PREFIX));
        FileUtils.deleteQuietly(tempDirectory.toFile());
    }

    /**
     * A failure creating a temp directory, here from the null file attribute (the null prefix alone is accepted), is
     * wrapped in {@link FilesWrapper.CreateTempDirException}.
     */
    @Test
    public void createTempDir_CreateTempDirException_test() {
        assertThrows(FilesWrapper.CreateTempDirException.class, () -> {
            this.filesWrapper.createTempDir(null, (FileAttribute<?>) null);
        });
    }

    /**
     * A file is read whole, as a string with the same text as the file; here a temp file holding the text of
     * {@code /cash_register.properties}, which is deleted afterwards. The expected text is read from the class path
     * resource itself, and the file written with {@link Files}, not through {@link FilesWrapper}.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void readString_test() throws IOException {
        final Path tempFile = Files.createTempFile(FilesWrapper.TEMP_PREFIX, null);
        try (final InputStream resourceStream = FilesWrapperTests.class.getResourceAsStream("/cash_register.properties")) {
            final String expected = IOUtils.toString(resourceStream, StandardCharsets.UTF_8);
            Files.writeString(tempFile, expected, StandardCharsets.UTF_8);
            final String actual = this.filesWrapper.readString(tempFile);
            MatcherAssert.assertThat(actual, equalTo(expected));
        }
        finally {
            FileUtils.deleteQuietly(tempFile.toFile());
        }
    }

    /**
     * Bytes that are not valid UTF-8 are read as the replacement character U+FFFD, rather than failing; e.g. the
     * ISO-8859-1 pound sign, byte 0xA3, in {@code 1.00,£2.00}. The desktop demo shows its files with this method, which
     * must not end the application with a {@link java.nio.charset.MalformedInputException} on a bad byte, e.g. in a
     * file changed after it was parsed.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void readString_malformedUtf8_replaced_test() throws IOException {
        final Path tempFile = Files.createTempFile(FilesWrapper.TEMP_PREFIX, null);
        try {
            final byte[] bytes = {'1', '.', '0', '0', ',', (byte) 0xA3, '2', '.', '0', '0'};
            Files.write(tempFile, bytes);
            final String actual = this.filesWrapper.readString(tempFile);
            MatcherAssert.assertThat(actual, equalTo("1.00,\uFFFD2.00"));
        }
        finally {
            FileUtils.deleteQuietly(tempFile.toFile());
        }
    }

    /**
     * A failure reading a string, here from a null path, is wrapped in {@link FilesWrapper.ReadStringException}.
     */
    @Test
    public void readString_ReadStringException_test() {
        assertThrows(FilesWrapper.ReadStringException.class, () -> {
            this.filesWrapper.readString(null);
        });
    }

    /**
     * A failure opening a buffered writer, here for a null path, is wrapped in
     * {@link FilesWrapper.NewBufferedWriterException}.
     */
    @Test
    public void newBufferedWriter_NewBufferedWriterException_test() {
        assertThrows(FilesWrapper.NewBufferedWriterException.class, () -> {
            this.filesWrapper.newBufferedWriter(null);
        });
    }
}
