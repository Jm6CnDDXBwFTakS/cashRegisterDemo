package com.example.cashregister.core.shared.resources;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.shared.TestUtils;
import com.example.cashregister.core.shared.io.FilesWrapper;
import com.example.cashregister.core.shared.io.IOUtilsWrapper;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.comparator.NameFileComparator;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNull.notNullValue;
import static org.hamcrest.core.StringContains.containsString;
import static org.hamcrest.core.StringStartsWith.startsWith;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

/**
 * Tests of {@link SpringResourceUtils}: finding Spring resources and copying them into temporary directories.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}. The failure cases for the private {@code copyResourceToDir}
 * are reached by reflection, with mocked {@link Resource}s.
 */
@SpringBootTest(classes = TestConfig.class)
public class SpringResourceUtilsTests {
    @Autowired
    private SpringResourceUtils springResourceUtils;

    @Autowired
    private FilesWrapper filesWrapper;

    @Autowired
    private IOUtilsWrapper ioUtilsWrapper;

    @Autowired
    private ResourceStringValidator resourceStringValidator;

    @Autowired
    private TestUtils testUtils;

    /**
     * A resolver that throws while resolving a pattern gives a {@code GetSpringResourcesException}, whose root cause
     * is the resolver's own exception, so the original failure is not lost.
     *
     * @throws IOException Not expected; it only appears in the signature of the mocked resolver method.
     */
    @Test
    public void getSpringResources_GetSpringResourcesException_test() throws IOException {
        assertThrows(SpringResourceUtils.GetSpringResourcesException.class, () -> {
            final PathMatchingResourcePatternResolver mock = mock(PathMatchingResourcePatternResolver.class);
            doThrow(new MockGetSpringResourcesException())
                    .when(mock)
                    .getResources(anyString())
                    ;
            try {
                this.springResourceUtils.getSpringResources("anything", mock);
            }
            catch (final SpringResourceUtils.GetSpringResourcesException exception) {
                final Throwable rootCause = ExceptionUtils.getRootCause(exception);
                MatcherAssert.assertThat(rootCause, instanceOf(MockGetSpringResourcesException.class));
                throw exception;
            }
        });
    }

    /**
     * A location that is not a pattern copies that one resource into a new temp directory of its own, not into the
     * system temp directory itself: the copy exists, under its own name, and its parent is a new
     * {@link FilesWrapper#TEMP_PREFIX} directory. The directory is then deleted.
     */
    @Test
    public void copyLocationPatternArrayToTempDir_singleLocation_test() {
        final Path tempDir = this.springResourceUtils.copyLocationPatternArrayToTempDir("/cash_register.properties");
        try {
            final Path file = tempDir.resolve("cash_register.properties");
            MatcherAssert.assertThat(Files.exists(file), equalTo(true));
            final Path systemTempDirectory = FileUtils.getTempDirectory().toPath();
            MatcherAssert.assertThat(tempDir.equals(systemTempDirectory), equalTo(false));
            MatcherAssert.assertThat(tempDir.getFileName().toString(), startsWith(FilesWrapper.TEMP_PREFIX));
        }
        finally {
            FileUtils.deleteQuietly(tempDir.toFile());
        }
    }

    /**
     * A location that does not exist gives a {@code CopyLocationPatternArrayToTempDirException}, and the new temp
     * directory is deleted again. The utils under test get a spy of {@link FilesWrapper} that records the directory it
     * creates, so the test knows which one to look for; they are created through their private constructor, as Spring
     * does, since spying on the context's own bean would need a context of its own.
     *
     * @throws ReflectiveOperationException Not expected; the test fails if it is thrown.
     */
    @Test
    public void copyLocationPatternArrayToTempDir_failure_tempDirDeleted_test() throws ReflectiveOperationException {
        final List<Path> createdDirectories = new ArrayList<>();
        final FilesWrapper filesWrapperSpy = spy(this.filesWrapper);
        doAnswer((final InvocationOnMock invocation) -> {
            final Path created = (Path) invocation.callRealMethod();
            createdDirectories.add(created);
            return created;
        })
                .when(filesWrapperSpy)
                .createTempDir()
                ;
        final Constructor<SpringResourceUtils> constructor = SpringResourceUtils.class.getDeclaredConstructor(
                FilesWrapper.class,
                IOUtilsWrapper.class,
                ResourceStringValidator.class);
        final SpringResourceUtils utils = BeanUtils.instantiateClass(
                constructor,
                filesWrapperSpy,
                this.ioUtilsWrapper,
                this.resourceStringValidator);

        assertThrows(SpringResourceUtils.CopyLocationPatternArrayToTempDirException.class, () -> {
            utils.copyLocationPatternArrayToTempDir("/does_not_exist.properties");
        });

        MatcherAssert.assertThat(createdDirectories.size(), equalTo(1));
        MatcherAssert.assertThat(Files.exists(createdDirectories.getFirst()), equalTo(false));
    }

    /**
     * A file of the same name already in the target directory is not overwritten, and not deleted when the copy
     * fails: the copy gives a {@code CopyResourceToDirIOUtilsCopyException} caused by a
     * {@link FileAlreadyExistsException}, and the file keeps its content.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void copyResourceToDir_existingFile_notOverwritten_test() throws IOException {
        final Path tempDir = this.filesWrapper.createTempDir();
        try {
            final Path existing = tempDir.resolve("cash_register.properties");
            Files.writeString(existing, "keep me");
            final Resource resource = new ClassPathResource("cash_register.properties");

            final SpringResourceUtils.CopyResourceToDirIOUtilsCopyException exception = assertThrows(
                    SpringResourceUtils.CopyResourceToDirIOUtilsCopyException.class, () -> {
                        this.invokeCopyResourceToDir(tempDir, resource);
                    });

            MatcherAssert.assertThat(exception.getCause(), instanceOf(FileAlreadyExistsException.class));
            MatcherAssert.assertThat(Files.readString(existing), equalTo("keep me"));
        }
        finally {
            FileUtils.deleteQuietly(tempDir.toFile());
        }
    }

    /**
     * Three patterns, two single files and one <code>**&#47;*.txt</code> glob, are copied together into one new temp
     * directory. The four files, in name order, each hold the UUID of its source file, so the right files arrived. The
     * directory is deleted afterwards.
     */
    @Test
    public void copyLocationPatternArrayToTempDir_test() {
        final Path tempDir = this.springResourceUtils.copyLocationPatternArrayToTempDir(
                "/com/example/cashregister/core/shared/resources/copy_sources/spring_resource_utils_1/file1.txt",
                "/com/example/cashregister/core/shared/resources/copy_sources/spring_resource_utils_1/file2.txt",
                "/com/example/cashregister/core/shared/resources/copy_sources/spring_resource_utils_2/**/*.txt");

        try {
            final Collection<File> fileCollection = FileUtils.listFiles(tempDir.toFile(), null, false);
            final List<File> fileList = fileCollection
                    .stream()
                    .sorted(NameFileComparator.NAME_COMPARATOR)
                    .collect(Collectors.toUnmodifiableList())
                    ;
            MatcherAssert.assertThat(fileList, notNullValue());
            MatcherAssert.assertThat(fileList, hasSize(4));

            final List<Path> pathList = fileList
                    .stream()
                    .map(File::toPath)
                    .collect(Collectors.toUnmodifiableList())
                    ;
            MatcherAssert.assertThat(Files.exists(pathList.get(0)), equalTo(true));
            MatcherAssert.assertThat(Files.exists(pathList.get(1)), equalTo(true));
            MatcherAssert.assertThat(Files.exists(pathList.get(2)), equalTo(true));
            MatcherAssert.assertThat(Files.exists(pathList.get(3)), equalTo(true));

            final List<String> uuidList = pathList
                    .stream()
                    .map(this.filesWrapper::readString)
                    .collect(Collectors.toUnmodifiableList())
                    ;
            MatcherAssert.assertThat(uuidList.get(0), containsString("7c14f0bd-9d1f-48b5-93cf-53da6026deba"));
            MatcherAssert.assertThat(uuidList.get(1), containsString("345556f5-4201-4e56-82e1-31accfb749f0"));
            MatcherAssert.assertThat(uuidList.get(2), containsString("680921db-8c0b-4905-a04b-576f2dc1e608"));
            MatcherAssert.assertThat(uuidList.get(3), containsString("8f222219-87fc-4443-b5ab-d56009738ab6"));
        }
        finally {
            FileUtils.deleteQuietly(tempDir.toFile());
        }
    }

    /**
     * No patterns at all is rejected with a {@code CopyLocationPatternArrayToTempDirEmptyException}.
     */
    @Test
    public void copyLocationPatternArrayToTempDir_CopyLocationPatternArrayToTempDirEmptyException_test() {
        assertThrows(SpringResourceUtils.CopyLocationPatternArrayToTempDirEmptyException.class, () -> {
            this.springResourceUtils.copyLocationPatternArrayToTempDir();
        });
    }

    /**
     * A {@code null} pattern array is rejected with a {@code CopyLocationPatternArrayToTempDirNullException}.
     */
    @Test
    public void copyLocationPatternArrayToTempDir_CopyLocationPatternArrayToTempDirNullException_test() {
        assertThrows(SpringResourceUtils.CopyLocationPatternArrayToTempDirNullException.class, () -> {
            this.springResourceUtils.copyLocationPatternArrayToTempDir((String[]) null);
        });
    }

    /**
     * A location without wildcards that names no resource, a generated non-existent name, gives a
     * {@code CopyLocationPatternArrayToTempDirException}.
     */
    @Test
    public void copyLocationPatternArrayToTempDir_CopyLocationPatternArrayToTempDirException_test() {
        assertThrows(SpringResourceUtils.CopyLocationPatternArrayToTempDirException.class, () -> {
            final String locationPattern = this.testUtils.generateNonExistentResourceName();
            this.springResourceUtils.copyLocationPatternArrayToTempDir(locationPattern);
        });
    }

    /**
     * A {@code null} resource is rejected with a {@code CopyResourceToDirNullResourceException}.
     */
    @Test
    public void copyResourceToDir_CopyResourceToDirNullResourceException_test() {
        assertThrows(SpringResourceUtils.CopyResourceToDirNullResourceException.class, () -> {
            final Path tempDir = this.filesWrapper.createTempDir();
            try {
                this.invokeCopyResourceToDir(tempDir, null);
            }
            finally {
                FileUtils.deleteQuietly(tempDir.toFile());
            }
        });
    }

    /**
     * A resource at a non-existent location is rejected with a {@code CopyResourceToDirResourceDoesNotExistException}.
     */
    @Test
    public void copyResourceToDir_CopyResourceToDirResourceDoesNotExistException_test() {
        assertThrows(SpringResourceUtils.CopyResourceToDirResourceDoesNotExistException.class, () -> {
            final String location = this.testUtils.generateNonExistentResourceName();
            final Path tempDir = this.filesWrapper.createTempDir();
            try {
                final Resource resource = new ClassPathResource(location);
                this.invokeCopyResourceToDir(tempDir, resource);
            }
            finally {
                FileUtils.deleteQuietly(tempDir.toFile());
            }
        });
    }

    /**
     * A {@code null} target directory is rejected with a {@code CopyResourceToDirNullTargetException}.
     */
    @Test
    public void copyResourceToDir_CopyResourceToDirNullTargetException_test() {
        assertThrows(SpringResourceUtils.CopyResourceToDirNullTargetException.class, () -> {
            final Resource resource = mock(Resource.class);
            this.invokeCopyResourceToDir(null, resource);
        });
    }

    /**
     * A target path that does not exist is rejected with a {@code CopyResourceToDirTargetDoesNotExistException}.
     */
    @Test
    public void copyResourceToDir_CopyResourceToDirTargetDoesNotExistException_test() {
        assertThrows(SpringResourceUtils.CopyResourceToDirTargetDoesNotExistException.class, () -> {
            final Resource resource = mock(Resource.class);
            final Path tempDir = this.filesWrapper.createTempDir();
            final Path nonExistentPath = tempDir.resolve("anything");
            try {
                this.invokeCopyResourceToDir(nonExistentPath, resource);
            }
            finally {
                FileUtils.deleteQuietly(tempDir.toFile());
            }
        });
    }

    /**
     * A resource that exists but has no filename (the mock returns {@code null}) is rejected with a
     * {@code CopyResourceToDirResourceNullFilenameException}.
     */
    @Test
    public void copyResourceToDir_CopyResourceToDirResourceNullFilenameException_test() {
        assertThrows(SpringResourceUtils.CopyResourceToDirResourceNullFilenameException.class, () -> {
            final Resource resource = mock(Resource.class);
            doReturn(true)
                    .when(resource)
                    .exists()
                    ;
            final Path tempDir = this.filesWrapper.createTempDir();
            try {
                this.invokeCopyResourceToDir(tempDir, resource);
            }
            finally {
                FileUtils.deleteQuietly(tempDir.toFile());
            }
        });
    }

    /**
     * A resource that exists and has a filename, but whose {@code getInputStream()} returns {@code null} (an unstubbed
     * mock), gives a {@code CopyResourceToDirIOUtilsCopyException}: the {@code null} stream fails with a
     * {@link NullPointerException} before any output file is created, and every exception of the copy is wrapped in
     * that type.
     */
    @Test
    public void copyResourceToDir_CopyResourceToDirIOUtilsCopyException_test() {
        assertThrows(SpringResourceUtils.CopyResourceToDirIOUtilsCopyException.class, () -> {
            final Path tempDir = this.filesWrapper.createTempDir();
            final Resource resource = mock(Resource.class);
            doReturn(true).when(resource).exists();
            doReturn("filename").when(resource).getFilename();
            try {
                this.invokeCopyResourceToDir(tempDir, resource);
            }
            finally {
                FileUtils.deleteQuietly(tempDir.toFile());
            }
        });
    }

    /**
     * A copy that fails after its file was created, here because reading the resource throws, deletes that partial
     * file: the copy gives a {@code CopyResourceToDirIOUtilsCopyException}, and the target directory is left empty.
     *
     * @throws IOException Not expected; it only appears in the signature of the mocked methods.
     */
    @Test
    public void copyResourceToDir_readFails_partialFileDeleted_test() throws IOException {
        final Path tempDir = this.filesWrapper.createTempDir();
        try {
            final InputStream failingStream = new InputStream() {
                @Override
                public int read() throws IOException {
                    throw new IOException("mock read failure");
                }
            };
            final Resource resource = mock(Resource.class);
            doReturn(true).when(resource).exists();
            doReturn("partial.txt").when(resource).getFilename();
            doReturn(failingStream).when(resource).getInputStream();

            assertThrows(SpringResourceUtils.CopyResourceToDirIOUtilsCopyException.class, () -> {
                this.invokeCopyResourceToDir(tempDir, resource);
            });

            MatcherAssert.assertThat(Files.exists(tempDir.resolve("partial.txt")), equalTo(false));
        }
        finally {
            FileUtils.deleteQuietly(tempDir.toFile());
        }
    }

    private void invokeCopyResourceToDir(final Path target, final Resource resource) {
        ReflectionTestUtils.invokeMethod(
                this.springResourceUtils,
                "copyResourceToDir",
                target,
                resource);
    }

    private static final class MockGetSpringResourcesException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
