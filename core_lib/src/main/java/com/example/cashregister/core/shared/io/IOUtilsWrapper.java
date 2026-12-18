package com.example.cashregister.core.shared.io;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import org.apache.commons.io.IOUtils;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Wraps the {@link IOUtils} methods the project calls through it, so each failure becomes a project exception that
 * names the call, and a test can make a call fail with a mock or spy.
 * <p>
 * A Spring component and final, for the reasons given on {@link FilesWrapper}.
 */
@Component(IOUtilsWrapper.QUALIFIER)
public final class IOUtilsWrapper {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.shared.io.IOUtilsWrapper";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private IOUtilsWrapper() {
    }

    /**
     * Direct wrapper around {@link IOUtils#copy(InputStream, OutputStream)}.
     *
     * @param inputStream Per {@link IOUtils#copy(InputStream, OutputStream)}.
     * @param outputStream Per {@link IOUtils#copy(InputStream, OutputStream)}.
     *
     * @throws CopyException When {@link IOUtils#copy(InputStream, OutputStream)} fails; that exception is the cause.
     */
    public void copy(final InputStream inputStream, final OutputStream outputStream) {
        try {
            IOUtils.copy(inputStream, outputStream);
        }
        catch (final Exception exception) {
            throw new CopyException(exception);
        }
    }

    /**
     * Thrown by {@link #copy(InputStream, OutputStream)} when the copy fails.
     */
    public static final class CopyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CopyException(final Throwable cause) {
            super("could not copy inputStream to outputStream", cause);
        }
    }
}
