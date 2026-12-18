package com.example.cashregister.core.shared.io;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.util.UUID;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@link WriterWrapper}: it writes and flushes as the wrapped writer would, and turns an
 * {@link java.io.IOException} or a bad argument into its own exceptions. Runs in a Spring context from
 * {@link TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class WriterWrapperTests {
    @Autowired
    private WriterWrapper writerWrapper;

    /**
     * A written string, once flushed, reaches the underlying writer unchanged.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void write_test() throws IOException {
        final String uuid = UUID.randomUUID().toString();
        final StringWriter stringWriter = new StringWriter();
        final BufferedWriter bufferedWriter = new BufferedWriter(stringWriter);

        try (bufferedWriter) {
            this.writerWrapper.write(bufferedWriter, uuid);
            this.writerWrapper.flush(bufferedWriter);

            final String expected = uuid;
            final String actual = stringWriter.toString();
            MatcherAssert.assertThat(actual, equalTo(expected));
        }
    }

    /**
     * Writing a null string fails with {@link WriterWrapper.WriteException}.
     */
    @Test
    public void write_WriteException_test() {
        assertThrows(WriterWrapper.WriteException.class, () -> {
            final BufferedWriter bufferedWriter = new BufferedWriter(new StringWriter());
            this.writerWrapper.write(bufferedWriter, null);
        });
    }

    /**
     * A line written is the text followed by the system line separator.
     */
    @Test
    public void writeLine_test() {
        final String uuid = UUID.randomUUID().toString();
        final StringWriter stringWriter = new StringWriter();
        final BufferedWriter bufferedWriter = new BufferedWriter(stringWriter);

        this.writerWrapper.writeLine(bufferedWriter, uuid);
        this.writerWrapper.flush(bufferedWriter);

        final String expected = uuid.concat(System.lineSeparator());
        final String actual = stringWriter.toString();
        MatcherAssert.assertThat(actual, equalTo(expected));
    }

    /**
     * Writing a line to a null writer fails with {@link WriterWrapper.WriteException}, the failure of its first call,
     * not wrapped again.
     */
    @Test
    public void writeLine_WriteException_test() {
        assertThrows(WriterWrapper.WriteException.class, () -> {
            this.writerWrapper.writeLine(null, null);
        });
    }

    /**
     * Writing a new line to a null writer fails with {@link WriterWrapper.NewLineException}.
     */
    @Test
    public void newLine_NewLineException_test() {
        assertThrows(WriterWrapper.NewLineException.class, () -> {
            this.writerWrapper.newLine(null);
        });
    }

    /**
     * Flushing a null writer fails with {@link WriterWrapper.FlushException}.
     */
    @Test
    public void flush_FlushException_test() {
        assertThrows(WriterWrapper.FlushException.class, () -> {
            this.writerWrapper.flush(null);
        });
    }
}
