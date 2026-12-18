package com.example.cashregister.app.desktop;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.swing.JFrame;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@link TangoOutputFrameCreator}. Runs in a Spring context from {@link MockTestConfig}. Frames are created on
 * the Swing event dispatch thread, through {@link SwingThread#callAndWait(java.util.function.Supplier)}, as the
 * application creates them, and are never shown.
 */
@SpringBootTest(classes = MockTestConfig.class)
public class TangoOutputFrameCreatorTests {
    /**
     * The creator under test.
     */
    @Autowired
    private TangoOutputFrameCreator tangoOutputFrameCreator;

    /**
     * A frame for Tango input shows the configured settings, including the random change divisor, then the input file,
     * the change output and error summary file, and the error details file, each under its title.
     *
     * @param directory A new directory for the three files; JUnit deletes it.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void createFrame_contents_test(@TempDir final Path directory) throws IOException {
        final Path inputFile = directory.resolve("input.txt");
        final Path outputFile = directory.resolve("output.txt");
        final Path errorFile = directory.resolve("errors.json");
        Files.writeString(inputFile, "the input", StandardCharsets.UTF_8);
        Files.writeString(outputFile, "the output", StandardCharsets.UTF_8);
        Files.writeString(errorFile, "the errors", StandardCharsets.UTF_8);
        final CreateOutputFrameArgs args = CreateOutputFrameArgs
                .builder()
                .inputFile(inputFile)
                .outputFile(outputFile)
                .errorFile(errorFile)
                .build()
                ;

        final List<List<String>> contents = SwingThread.callAndWait(() -> {
            final JFrame frame = this.tangoOutputFrameCreator.createFrame(args);
            try {
                return List.of(FrameContents.labelTexts(frame), FrameContents.textTexts(frame));
            }
            finally {
                frame.dispose();
            }
        });
        final List<String> labelTexts = contents.get(0);
        final List<String> textTexts = contents.get(1);

        MatcherAssert.assertThat(labelTexts, hasItem(startsWith(" Configured Currency: ")));
        MatcherAssert.assertThat(labelTexts, hasItem(startsWith(" Configured Random Change Divisor: ")));
        MatcherAssert.assertThat(labelTexts, hasItem(" INPUT: " + inputFile));
        MatcherAssert.assertThat(labelTexts, hasItem(" CHANGE OUTPUT AND ERROR SUMMARY: " + outputFile));
        MatcherAssert.assertThat(labelTexts, hasItem(" ERROR DETAILS: " + errorFile));
        MatcherAssert.assertThat(textTexts, contains("the input", "the output", "the errors"));
    }

    /**
     * Creating a frame from null fails with {@link TangoOutputFrameCreator.CreateFrameException}.
     */
    @Test
    public void createFrame_CreateFrameException_test() {
        assertThrows(TangoOutputFrameCreator.CreateFrameException.class, () -> {
            SwingThread.callAndWait(() -> {
                return this.tangoOutputFrameCreator.createFrame(null);
            });
        });
    }
}
