package com.example.cashregister.core.input;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * Opens a file name as an input stream, e.g. {@code "input.json"}, for callers that hold the name as text. Checks the
 * text (not null, not blank, a valid path), then opens it with {@link InputStreamTranslatorPath}, whose checks also
 * apply.
 */
@Component(InputStreamTranslatorFilename.QUALIFIER)
public final class InputStreamTranslatorFilename extends InputStreamTranslatorBase<String> {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.input.InputStreamTranslatorFilename";
    /**
     * See {@link InputStreamTranslatorPath}.
     */
    private final InputStreamTranslatorPath inputStreamTranslatorPath;

    /**
     * Autowired constructor.
     *
     * @param inputStreamTranslatorPath See {@link InputStreamTranslatorPath}.
     */
    @Autowired
    private InputStreamTranslatorFilename(final InputStreamTranslatorPath inputStreamTranslatorPath) {
        this.inputStreamTranslatorPath = inputStreamTranslatorPath;
    }

    /**
     * Takes the filename, and translates the file to an input stream.
     *
     * @param filename The filename.
     *
     * @return The input stream.
     *
     * @throws TranslateImplFilenameNullException When filename is null; a programming error, not invalid input.
     * @throws TranslateImplFilenameIsBlankException When filename is empty or whitespace.
     * @throws TranslateImplFilenameInvalidPathException When filename is not a valid path, e.g. it contains a NUL
     * character.
     * @see InputStreamTranslatorPath#translate(Object)
     */
    @Override
    protected InputStream translateImpl(final String filename) {
        if (filename == null) {
            throw new TranslateImplFilenameNullException();
        }
        if (StringUtils.isBlank(filename)) {
            throw new TranslateImplFilenameIsBlankException();
        }
        final Path path;
        try {
            path = Path.of(filename);
        }
        catch (final InvalidPathException exception) {
            throw new TranslateImplFilenameInvalidPathException(exception);
        }
        return this.inputStreamTranslatorPath.translate(path);
    }

    /**
     * Thrown by {@link #translateImpl(String)} when the filename is {@code null}. Not invalid input, unlike an empty
     * name, which a user can type; see {@link InvalidInputExceptionBase}.
     */
    public static final class TranslateImplFilenameNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        TranslateImplFilenameNullException() {
            super("filename must not be null");
        }
    }

    /**
     * Thrown by {@link #translateImpl(String)} when the filename is empty or whitespace, e.g. a user pressed Enter
     * without typing a name.
     */
    public static final class TranslateImplFilenameIsBlankException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        TranslateImplFilenameIsBlankException() {
            super("filename must not be empty or whitespace");
        }
    }

    /**
     * Thrown by {@link #translateImpl(String)} when the filename is not a valid path, e.g. it contains a NUL character.
     */
    public static final class TranslateImplFilenameInvalidPathException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        TranslateImplFilenameInvalidPathException(final InvalidPathException cause) {
            super("filename is not a valid path", cause);
        }
    }
}
