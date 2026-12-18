package com.example.cashregister.core.shared.io;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;

/**
 * Wraps the {@link Files} methods the project calls through it, so each failure becomes a project exception that
 * names the call, and a test can make a call fail with a mock or spy.
 * <p>
 * A Spring component, so a test can replace the one instance with a spy, e.g. {@code @MockitoSpyBean}, and make a
 * call fail; final, like the other wrappers, since nothing subclasses it (Mockito's inline mock maker mocks final
 * classes).
 */
@Component(FilesWrapper.QUALIFIER)
public final class FilesWrapper {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.shared.io.FilesWrapper";
    /**
     * The name prefix of every temp directory created by {@link #createTempDir()}, so the application's temp entries
     * are easy to identify (and clean up) in the system temp directory. Public so that tests which create temp entries
     * directly use the same prefix.
     * <p>
     * The prefix does not need to be random. {@link Files#createTempDirectory(String, FileAttribute[])} appends its
     * own unpredictable number to it (generated with {@link java.security.SecureRandom}), creates the entry
     * atomically, and, on POSIX file systems, restricts it to the owner ({@code rwx------}).
     * <p>
     * Example: {@code /tmp/cash-register-13870737468725954718}.
     */
    public static final String TEMP_PREFIX = "cash-register-";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private FilesWrapper() {
    }

    /**
     * Creates a temp directory in the system temp directory, named {@link #TEMP_PREFIX} followed by a random number.
     *
     * @return The temp directory.
     *
     * @throws CreateTempDirException When the directory cannot be created.
     */
    public Path createTempDir() {
        return this.createTempDir(TEMP_PREFIX);
    }

    /**
     * Direct wrapper around {@link Files#createTempDirectory(String, FileAttribute[])}.
     *
     * @param prefix Per {@link Files#createTempDirectory(String, FileAttribute[])}.
     * @param attrs Per {@link Files#createTempDirectory(String, FileAttribute[])}.
     *
     * @return Per {@link Files#createTempDirectory(String, FileAttribute[])}.
     *
     * @throws CreateTempDirException When {@link Files#createTempDirectory(String, FileAttribute[])} fails; that
     * exception is the cause.
     */
    public Path createTempDir(final String prefix, final FileAttribute<?>... attrs) {
        try {
            return Files.createTempDirectory(prefix, attrs);
        }
        catch (final Exception exception) {
            throw new CreateTempDirException(exception);
        }
    }

    /**
     * Direct wrapper around {@link Files#newBufferedWriter(Path, Charset, OpenOption...)}.
     *
     * @param path Per {@link Files#newBufferedWriter(Path, Charset, OpenOption...)}.
     * @param options Per {@link Files#newBufferedWriter(Path, Charset, OpenOption...)}.
     *
     * @return A buffered writer.
     *
     * @throws NewBufferedWriterException When {@link Files#newBufferedWriter(Path, Charset, OpenOption...)}
     * throws an exception; that exception is the cause.
     * @see Files#newBufferedWriter(Path, Charset, OpenOption...)
     */
    public BufferedWriter newBufferedWriter(final Path path, final OpenOption... options) {
        try {
            return Files.newBufferedWriter(path, StandardCharsets.UTF_8, options);
        }
        catch (final Exception exception) {
            throw new NewBufferedWriterException(exception);
        }
    }

    /**
     * Reads a whole file as UTF-8, the encoding every file of the application uses (see also
     * {@link #newBufferedWriter(Path, OpenOption...)}), replacing bytes that are not valid UTF-8 with the replacement
     * character U+FFFD ({@code �}).
     * <p>
     * Why replace, rather than fail as {@link Files#readString(Path, Charset)} does: this only shows files, e.g. the
     * input and output files in the desktop demo's output frame. The input has already been read as strict UTF-8 by its
     * parser (see {@link StrictUtf8Reader}), and the output files are written as UTF-8, so a bad byte should not occur;
     * if one does, e.g. because the file was changed in between, it is shown as {@code �} instead of ending the
     * application with a {@link java.nio.charset.MalformedInputException}.
     * <p>
     * The whole file is read into memory, with no size limit of its own: it is meant for files the application has
     * already read within its limits or written itself, e.g. the desktop demo shows an input file only after the
     * workflow accepted it, which fails for a file larger than the configured {@code cashregister.max-input-bytes}.
     *
     * @param path The file to read.
     *
     * @return The text of the file.
     *
     * @throws ReadStringException When {@link Files#readAllBytes(Path)} throws an exception, e.g. for a {@code null}
     * path or a file that does not exist; that exception is the cause.
     * @see Files#readAllBytes(Path)
     * @see String#String(byte[], Charset)
     */
    public String readString(final Path path) {
        try {
            final byte[] bytes = Files.readAllBytes(path);
            /* this String constructor always replaces malformed input; it never throws for it */
            return new String(bytes, StandardCharsets.UTF_8);
        }
        catch (final Exception exception) {
            throw new ReadStringException(exception);
        }
    }

    /**
     * Thrown by {@link #createTempDir(String, FileAttribute[])}, so by {@link #createTempDir()}, when the directory
     * cannot be created.
     */
    public static final class CreateTempDirException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CreateTempDirException(final Throwable cause) {
            super("could not create temp directory", cause);
        }
    }

    /**
     * Thrown by {@link #newBufferedWriter(Path, OpenOption...)} when the file cannot be opened for writing.
     */
    public static final class NewBufferedWriterException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        NewBufferedWriterException(final Throwable cause) {
            super("could not create buffered writer", cause);
        }
    }

    /**
     * Thrown by {@link #readString(Path)} when the file cannot be read.
     */
    public static final class ReadStringException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ReadStringException(final Throwable cause) {
            super("could not read string from file", cause);
        }
    }
}
