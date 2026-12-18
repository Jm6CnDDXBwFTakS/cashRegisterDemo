package com.example.cashregister.core.shared.resources;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.Closing;
import com.example.cashregister.core.shared.io.FilesWrapper;
import com.example.cashregister.core.shared.io.IOUtilsWrapper;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.text.TextStringBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Finds class path resources by pattern, e.g. every {@code .json} file under a directory, and copies them to a new
 * temp directory, e.g. the desktop demo's sample files, which a file dialog can only open as files.
 */
@Component(SpringResourceUtils.QUALIFIER)
public final class SpringResourceUtils {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.shared.resources.SpringResourceUtils";
    /**
     * Resolves locations and patterns against the class path; thread-safe, so one is shared.
     */
    private static final ResourcePatternResolver RESOURCE_PATTERN_RESOLVER = new PathMatchingResourcePatternResolver();

    /**
     * See {@link FilesWrapper}.
     */
    private final FilesWrapper filesWrapper;
    /**
     * See {@link IOUtilsWrapper}.
     */
    private final IOUtilsWrapper ioUtilsWrapper;
    /**
     * See {@link ResourceStringValidator}.
     */
    private final ResourceStringValidator resourceStringValidator;

    /**
     * Autowired constructor.
     *
     * @param filesWrapper See {@link FilesWrapper}.
     * @param ioUtilsWrapper See {@link IOUtilsWrapper}.
     * @param resourceStringValidator See {@link ResourceStringValidator}.
     */
    @Autowired
    private SpringResourceUtils(
            final FilesWrapper filesWrapper,
            final IOUtilsWrapper ioUtilsWrapper,
            final ResourceStringValidator resourceStringValidator) {
        this.filesWrapper = filesWrapper;
        this.ioUtilsWrapper = ioUtilsWrapper;
        this.resourceStringValidator = resourceStringValidator;
    }

    /**
     * Finds the resources that match a location pattern, e.g. every {@code .json} file of a class path directory; the
     * pattern is checked first, so a blank one fails with a message that says so, not as a missing resource.
     *
     * @param locationPattern Per {@link ResourcePatternResolver#getResources(String)}, e.g.
     * {@code /com/example/cashregister/core/physical/physical_sets/*.json}.
     * @param resourcePatternResolver The resolver to ask; a parameter so a test can pass one that fails.
     *
     * @return Per {@link ResourcePatternResolver#getResources(String)}.
     *
     * @throws GetSpringResourcesException When {@link ResourcePatternResolver#getResources(String)} fails; that
     * exception is the cause.
     * @see ResourceStringValidator#checkResourceString(String)
     * @see ResourcePatternResolver
     */
    public Resource[] getSpringResources(
            final String locationPattern,
            final ResourcePatternResolver resourcePatternResolver) {
        this.resourceStringValidator.checkResourceString(locationPattern);
        try {
            final Resource[] resources = resourcePatternResolver.getResources(locationPattern);
            return resources;
        }
        catch (final Exception exception) {
            final String message = String.format(
                    "could not get Spring resources via location pattern:  %s",
                    locationPattern);
            throw new GetSpringResourcesException(message, exception);
        }
    }

    /**
     * Per {@link #getSpringResources(String, ResourcePatternResolver)}, with the shared class path resolver,
     * {@link #RESOURCE_PATTERN_RESOLVER}.
     *
     * @param locationPattern Per {@link #getSpringResources(String, ResourcePatternResolver)}.
     *
     * @return Per {@link #getSpringResources(String, ResourcePatternResolver)}.
     *
     * @see #getSpringResources(String, ResourcePatternResolver)
     */
    public Resource[] getSpringResources(final String locationPattern) {
        return this.getSpringResources(locationPattern, RESOURCE_PATTERN_RESOLVER);
    }

    /**
     * Copies the Spring resource to the specified target directory, under the resource's own file name.
     * <p>
     * The copy must be a new file: one that already exists is left as it is, and the copy fails with
     * {@link java.nio.file.FileAlreadyExistsException} as the cause, rather than overwriting it, so a failed copy never
     * deletes a file it did not create. E.g. two location patterns that both match a {@code USD.json} fail, instead of
     * the second silently replacing the first.
     *
     * @param target The target directory.
     * @param resource The resource to copy.
     *
     * @return The path to the copy of the resource.
     *
     * @throws CopyResourceToDirIOUtilsCopyException When opening, creating, or copying fails, e.g. in
     * {@link IOUtilsWrapper#copy(InputStream, OutputStream)}, or the file already exists; that exception is the cause.
     * @throws CopyResourceToDirNullTargetException When {@code target} is null.
     * @throws CopyResourceToDirTargetDoesNotExistException When {@code target} does not exist.
     * @throws CopyResourceToDirNullResourceException When {@code resource} is null.
     * @throws CopyResourceToDirResourceDoesNotExistException When {@code resource} does not exist.
     * @throws CopyResourceToDirResourceNullFilenameException When {@code resource.getFilename()} is null.
     * @see IOUtilsWrapper#copy(InputStream, OutputStream)
     */
    private Path copyResourceToDir(final Path target, final Resource resource) {
        if (target == null) {
            throw new CopyResourceToDirNullTargetException();
        }
        if (Files.notExists(target)) {
            throw new CopyResourceToDirTargetDoesNotExistException();
        }
        if (resource == null) {
            throw new CopyResourceToDirNullResourceException();
        }
        if (! resource.exists()) {
            throw new CopyResourceToDirResourceDoesNotExistException();
        }
        final String filename = resource.getFilename();
        if (filename == null) {
            throw new CopyResourceToDirResourceNullFilenameException();
        }

        final Path outputFile = target.resolve(filename);
        /* set once this call has created the file, so only a file this call created is deleted on failure */
        final AtomicBoolean outputFileCreated = new AtomicBoolean(false);
        /* Closing, not try-with-resources, which can let a self-suppression error replace a failure; see Closing */
        try {
            final InputStream inputStream = resource.getInputStream();
            /* the output stream is opened inside, so the input stream is closed if opening the output stream fails;
                the output stream is closed first, then the input stream, as try-with-resources would */
            return Closing.callThenClose(
                    () -> {
                        final OutputStream outputStream = Files.newOutputStream(
                                outputFile,
                                StandardOpenOption.CREATE_NEW,
                                StandardOpenOption.WRITE);
                        outputFileCreated.set(true);
                        return Closing.callThenClose(
                                () -> {
                                    this.ioUtilsWrapper.copy(inputStream, outputStream);
                                    return outputFile;
                                },
                                outputStream::close);
                    },
                    inputStream::close);
        }
        /* an Error is not caught: it passes through as it is and leaves any partial file, since the JVM may be in no
            state to clean up */
        catch (final Exception exception) {
            if (outputFileCreated.get()) {
                FileUtils.deleteQuietly(outputFile.toFile());
            }
            throw new CopyResourceToDirIOUtilsCopyException(exception);
        }
    }

    /**
     * Copies the resources the given location patterns match into one new temp directory of its own, each under its
     * own file name. Example: {@code copyLocationPatternArrayToTempDir("/samples/*.txt")} gives
     * {@code /tmp/cash-register-<random>}, holding every {@code .txt} file of {@code /samples}. A location that is not
     * a pattern copies that one resource: {@code copyLocationPatternArrayToTempDir("/input.txt").resolve("input.txt")}
     * is the copy.
     * <p>
     * Why a new directory, and not the system temp directory itself: a fixed name there, e.g.
     * {@code /tmp/input.txt}, may already be another file, which the copy would overwrite, or a link another user
     * planted, which the copy would follow. {@link FilesWrapper#createTempDir()} makes a directory with a random name
     * that only this user can open. The caller deletes the directory when done.
     *
     * @param locationPatternArray The array of location patterns.
     *
     * @return The path to the newly created temporary directory.
     *
     * @throws CopyLocationPatternArrayToTempDirNullException When {@code locationPatternArray} is null.
     * @throws CopyLocationPatternArrayToTempDirEmptyException When {@code locationPatternArray} is empty.
     * @throws CopyLocationPatternArrayToTempDirException When a resource cannot be listed or copied, e.g. a location
     * without wildcards names a resource that does not exist, or a wildcard pattern's directory does not exist (one
     * whose directory exists but holds no match copies nothing and is not an error); the new directory is then
     * deleted, and the exception that failed is the cause.
     * @see #copyResourceToDir(Path, Resource)
     * @see #getSpringResources(String)
     */
    public Path copyLocationPatternArrayToTempDir(final String... locationPatternArray) {
        if (locationPatternArray == null) {
            throw new CopyLocationPatternArrayToTempDirNullException();
        }
        if (ArrayUtils.isEmpty(locationPatternArray)) {
            throw new CopyLocationPatternArrayToTempDirEmptyException();
        }

        final Path newTempDir = this.filesWrapper.createTempDir();
        try {
            for (final String locationPattern : locationPatternArray) {
                final Resource[] resourceArray = this.getSpringResources(locationPattern);
                for (final Resource resource : resourceArray) {
                    this.copyResourceToDir(newTempDir, resource);
                }
            }
        }
        catch (final Exception exception) {
            FileUtils.deleteQuietly(newTempDir.toFile());
            final String message = new TextStringBuilder()
                    .appendln("could not copy resources from location pattern array to temp directory")
                    .append("  location pattern array => ").appendln(Arrays.toString(locationPatternArray))
                    .get();
            throw new CopyLocationPatternArrayToTempDirException(message, exception);
        }
        return newTempDir;
    }

    /**
     * Thrown by {@link #getSpringResources(String, ResourcePatternResolver)} when the resources cannot be listed, e.g.
     * a malformed pattern.
     */
    public static final class GetSpringResourcesException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private GetSpringResourcesException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Thrown by {@code copyResourceToDir} when the target directory is {@code null}; the copy method reports it as the
     * cause of its own exception.
     */
    public static final class CopyResourceToDirNullTargetException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyResourceToDirNullTargetException() {
            super("target directory must not be null");
        }
    }

    /**
     * Thrown by {@code copyResourceToDir} when the target directory does not exist; the copy method reports it as the
     * cause of its own exception.
     */
    public static final class CopyResourceToDirTargetDoesNotExistException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyResourceToDirTargetDoesNotExistException() {
            super("target directory does not exist");
        }
    }

    /**
     * Thrown by {@code copyResourceToDir} when the resource is {@code null}; the copy method reports it as the cause of
     * its own exception.
     */
    public static final class CopyResourceToDirNullResourceException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyResourceToDirNullResourceException() {
            super("resource must not be null");
        }
    }

    /**
     * Thrown by {@code copyResourceToDir} when the resource does not exist; the copy method reports it as the cause of
     * its own exception.
     */
    public static final class CopyResourceToDirResourceDoesNotExistException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyResourceToDirResourceDoesNotExistException() {
            super("resource does not exist");
        }
    }

    /**
     * Thrown by {@code copyResourceToDir} when the resource has no file name; the copy method reports it as the cause
     * of its own exception.
     */
    public static final class CopyResourceToDirResourceNullFilenameException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyResourceToDirResourceNullFilenameException() {
            super("resource filename must not be null");
        }
    }

    /**
     * Thrown by {@code copyResourceToDir} when opening, creating or copying fails, e.g. the file already exists; the
     * copy method reports it as the cause of its own exception.
     */
    public static final class CopyResourceToDirIOUtilsCopyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyResourceToDirIOUtilsCopyException(final Throwable cause) {
            super("could not copy resource to target file", cause);
        }
    }

    /**
     * Thrown by {@link #copyLocationPatternArrayToTempDir(String...)} when the array is {@code null}.
     */
    public static final class CopyLocationPatternArrayToTempDirNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyLocationPatternArrayToTempDirNullException() {
            super("location pattern array must not be null");
        }
    }

    /**
     * Thrown by {@link #copyLocationPatternArrayToTempDir(String...)} when the array is empty.
     */
    public static final class CopyLocationPatternArrayToTempDirEmptyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyLocationPatternArrayToTempDirEmptyException() {
            super("location pattern array must not be empty");
        }
    }

    /**
     * Thrown by {@link #copyLocationPatternArrayToTempDir(String...)} when a resource cannot be listed or copied; the
     * message names the patterns.
     */
    public static final class CopyLocationPatternArrayToTempDirException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CopyLocationPatternArrayToTempDirException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }
}
