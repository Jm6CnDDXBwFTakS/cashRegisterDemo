package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.resources.SpringResourceUtils;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.apache.commons.io.FileUtils;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.PropertySource;

import java.awt.FileDialog;
import java.io.File;
import java.nio.file.Path;

/**
 * Test configuration that puts a Mockito mock, returning a copy of a good input file, in front of the real file dialog,
 * and turns off the application's runner, so starting a test context opens no window.
 * <p>
 * Neither needs a production bean name, so nothing here breaks quietly when one is renamed: the mock is
 * {@link Primary}, so it is the one injected wherever a {@link FileDialog} is asked for (the real one is lazy, so it
 * is never created), and the runner is turned off by its property, set in {@code mock_test_config.properties}.
 * <p>
 * Why turn the runner off: {@code @SpringBootTest} runs every {@link ApplicationRunner} when it starts a context, so
 * each test context would run the demo on the mock dialog's file and open a real, maximized output frame with
 * {@code EXIT_ON_CLOSE}, which nothing would close, and closing it by hand would end the test JVM. The tests call
 * {@code DesktopWorkflow} themselves instead, and dispose of what they open (see {@link OpenedFrames}); the real
 * runner is run by {@code DesktopApplicationTests}, through {@code main}, which does not read that file.
 * <p>
 * The input file is copied into a new temp directory of its own when this bean is created, and the directory is
 * deleted when it is destroyed.
 */
/* not a @Configuration: the applications and TestConfig scan the whole project root, test classes included, so a
    @Configuration here would put the mock and the disabled runner into every context, DesktopApplication's own
    included; it is registered only where a test names it, e.g. @SpringBootTest(classes = MockTestConfig.class) */
@Import(TestConfig.class)
/* read before TestConfig's scan, which checks DesktopRunner's condition against it */
@PropertySource("classpath:/com/example/cashregister/app/desktop/mock_test_config.properties")
public class MockTestConfig {
    /**
     * Application arguments with no arguments, for tests that call a runner directly.
     */
    public static final ApplicationArguments EMPTY_APPLICATION_ARGUMENTS = new DefaultApplicationArguments();

    /**
     * The file dialog mock, from {@link #mockFileDialog()}; {@link #resetMocks()} sets what it returns.
     */
    @Autowired
    private FileDialog fileDialog;

    /**
     * Copies the good input file out of the resources, so the dialog can return a real file.
     */
    @Autowired
    private SpringResourceUtils springResourceUtils;

    /**
     * The copy of {@code good_input.txt} the dialog mock returns; deleted with its directory when the context closes.
     */
    private Path inputFile;

    /**
     * Puts a Mockito mock in front of the real {@link FileDialog}, so no window opens and the "selected" file is
     * controlled by {@link #resetMocks()}.
     *
     * <p>Why a factory method, not {@code @MockitoBean}: that is only supported on test classes, not on
     * {@code @Configuration} classes, and this mock is shared by the tests of every context built from this
     * configuration.
     * {@code static} keeps the mock independent of this configuration instance's lifecycle.
     *
     * @return A mock file dialog.
     */
    @Bean
    @Primary
    static FileDialog mockFileDialog() {
        return Mockito.mock(FileDialog.class);
    }

    /**
     * Copies the good input file and sets the dialog mock to return it, once the fields are injected.
     */
    @PostConstruct
    private void postConstruct() {
        final Path inputDir =
                this.springResourceUtils.copyLocationPatternArrayToTempDir("/com/example/cashregister/app/desktop/input/good_input.txt");
        this.inputFile = inputDir.resolve("good_input.txt");
        this.resetMocks();
    }

    /**
     * Resets the file dialog mock, so that it returns the good input file again; call it after a test changes what the
     * dialog returns.
     */
    public void resetMocks() {
        Mockito.reset(this.fileDialog);
        Mockito.doReturn(new File[]{this.inputFile.toFile()})
                .when(this.fileDialog)
                .getFiles()
                ;
    }

    /**
     * Deletes the copy of the good input file, with its directory, when the context closes.
     */
    @PreDestroy
    private void preDestroy() {
        /* the copy's own temp directory, see SpringResourceUtils.copyLocationPatternArrayToTempDir */
        FileUtils.deleteQuietly(this.inputFile.getParent().toFile());
    }
}
