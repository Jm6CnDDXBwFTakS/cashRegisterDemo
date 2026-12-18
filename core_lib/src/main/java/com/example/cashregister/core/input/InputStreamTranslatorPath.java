package com.example.cashregister.core.input;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;

/**
 * Translates a Java {@link Path} object to an input stream.
 * <p>
 * Only regular files are opened. Why: opening a named pipe (FIFO) for reading blocks until another process opens it
 * for writing, so a pipe given as the input file would hang the application with no window and no error; a device
 * such as {@code /dev/zero} or {@code /dev/urandom} never ends (the input byte limit stops it, but only after
 * reading); and a directory cannot be read at all. Any of these is refused before it is opened, with a message naming
 * the path. Example: {@code --inputFile=/dev/zero} fails with "not a regular file: /dev/zero".
 * <p>
 * A missing file is passed to {@link Files#newInputStream(Path, OpenOption...)} all the same, so its
 * {@link java.nio.file.NoSuchFileException}, which names the file, is the cause. Symbolic links are followed, so a link
 * to a regular file is allowed.
 * <p>
 * This does not limit which directories may be read: the applications read files that their local user names on the
 * command line or picks in a file dialog, which that user can read anyway. A network service must not pass request
 * text to this class.
 */
@Component(InputStreamTranslatorPath.QUALIFIER)
public final class InputStreamTranslatorPath extends InputStreamTranslatorBase<Path> {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.input.InputStreamTranslatorPath";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private InputStreamTranslatorPath() {
    }

    /**
     * Translates the path to an input stream.
     *
     * @param path The path.
     *
     * @return The input stream.
     *
     * @throws TranslateImplPathNullException When the path is null.
     * @throws TranslateImplNotRegularFileException When the path exists but is not a regular file, e.g. a directory, a
     * named pipe, or a device.
     * @throws TranslateImplNewInputStreamException When the file cannot be opened, e.g. it does not exist or cannot be
     * read; the cause is the {@link IOException} thrown by {@link Files#newInputStream(Path, OpenOption...)}.
     * @see Files#newInputStream(Path, OpenOption...)
     */
    @Override
    protected InputStream translateImpl(final Path path) {
        if (path == null) {
            throw new TranslateImplPathNullException();
        }
        /*
         * Checked before opening, because opening a named pipe is what blocks. Files.exists first, so that a missing
         * file keeps its NoSuchFileException from Files.newInputStream below.
         */
        if (Files.exists(path) && ! Files.isRegularFile(path)) {
            throw new TranslateImplNotRegularFileException(path);
        }
        try {
            return Files.newInputStream(path);
        }
        /*
         * Only I/O exceptions, e.g. a missing or unreadable file: those are about the path the user gave. Anything
         * else, e.g. a SecurityException, is not the user's fault and passes unwrapped.
         */
        catch (final IOException exception) {
            throw new TranslateImplNewInputStreamException(exception);
        }
    }

    /**
     * Thrown by {@link #translateImpl(Path)} when the path is {@code null}.
     */
    public static final class TranslateImplPathNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        TranslateImplPathNullException() {
            super("path must not be null");
        }
    }

    /**
     * Thrown by {@link #translateImpl(Path)} when the path exists but is not a regular file, e.g. a directory, a named
     * pipe, or a device.
     */
    public static final class TranslateImplNotRegularFileException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        TranslateImplNotRegularFileException(final Path path) {
            super("not a regular file: " + path.toAbsolutePath());
        }
    }

    /**
     * Thrown by {@link #translateImpl(Path)} when the file cannot be opened, e.g. it does not exist or cannot be read.
     * <p>
     * Accepted imprecision: every {@link IOException} counts as invalid input, including the rare ones that are not
     * about the path the user gave, e.g. too many open files; they cannot be told apart reliably.
     */
    public static final class TranslateImplNewInputStreamException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        TranslateImplNewInputStreamException(final Throwable cause) {
            super("could not create file input stream", cause);
        }
    }
}
