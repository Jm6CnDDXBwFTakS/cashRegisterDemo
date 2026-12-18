package com.example.cashregister.core.shared.io;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link IOUtilsWrapper}, which wraps the commons-io {@code IOUtils} stream copy.
 */
@SpringBootTest(classes = TestConfig.class)
public class IOUtilsWrapperTests {
    @Autowired
    private IOUtilsWrapper ioUtilsWrapper;

    /**
     * Copying a stream holding a random UUID writes the same bytes to the output stream.
     */
    @Test
    public void copy_withInputStreamAndOutputStream_test() {
        final UUID uuid = UUID.randomUUID();
        final String expected = uuid.toString();
        final InputStream inputStream = new ByteArrayInputStream(expected.getBytes(StandardCharsets.UTF_8));
        final ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        this.ioUtilsWrapper.copy(inputStream, outputStream);

        final String actual = new String(outputStream.toByteArray(), StandardCharsets.UTF_8);

        MatcherAssert.assertThat(actual, equalTo(expected));
    }

    /**
     * Null streams are rejected with an {@link IOUtilsWrapper.CopyException}.
     */
    @Test
    public void copy_withInputStreamAndOutputStream_CopyException_test() {
        assertThrows(IOUtilsWrapper.CopyException.class, () -> {
            this.ioUtilsWrapper.copy(null, null);
        });
    }
}
