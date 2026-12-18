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
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link JsonOutputFrameCreator}, using {@link MockTestConfig}. Frames are created on the Swing event
 * dispatch thread, through {@link SwingThread#callAndWait(java.util.function.Supplier)}, as the application creates
 * them, and are never shown.
 */
@SpringBootTest(classes = MockTestConfig.class)
public class JsonOutputFrameCreatorTests {
    /**
     * The creator under test.
     */
    @Autowired
    private JsonOutputFrameCreator jsonOutputFrameCreator;

    /**
     * A frame for JSON input shows the JSON configuration lines (the currency and input locale come from the input
     * file when it names them, else from the configuration), then the input file and the output file, each under its
     * title, and no error pane: a JSON output holds each result's exceptions.
     *
     * @param directory A new directory for the input and output files; JUnit deletes it.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void createFrame_contents_test(@TempDir final Path directory) throws IOException {
        final Path inputFile = directory.resolve("input.json");
        final Path outputFile = directory.resolve("output.json");
        Files.writeString(inputFile, "the input", StandardCharsets.UTF_8);
        Files.writeString(outputFile, "the output", StandardCharsets.UTF_8);
        final CreateOutputFrameArgs args = CreateOutputFrameArgs
                .builder()
                .inputFile(inputFile)
                .outputFile(outputFile)
                .build()
                ;

        final List<List<String>> contents = SwingThread.callAndWait(() -> {
            final JFrame frame = this.jsonOutputFrameCreator.createFrame(args);
            try {
                return List.of(FrameContents.labelTexts(frame), FrameContents.textTexts(frame));
            }
            finally {
                frame.dispose();
            }
        });
        final List<String> labelTexts = contents.get(0);
        final List<String> textTexts = contents.get(1);

        final String currencyAndInputLocaleLine = " Currency and Input Locale: from the input file, else USD and en-US";
        MatcherAssert.assertThat(labelTexts, hasItem(currencyAndInputLocaleLine));
        MatcherAssert.assertThat(labelTexts, hasItem(" Change Calculator: FEWEST"));
        MatcherAssert.assertThat(labelTexts, hasItem(" INPUT: " + inputFile));
        MatcherAssert.assertThat(labelTexts, hasItem(" OUTPUT: " + outputFile));
        MatcherAssert.assertThat(labelTexts, not(hasItem(startsWith(" Configured Currency: "))));
        MatcherAssert.assertThat(labelTexts, not(hasItem(startsWith(" ERROR DETAILS: "))));
        MatcherAssert.assertThat(textTexts, contains("the input", "the output"));
    }

    /**
     * A failure creating the frame, here from a null argument, is wrapped in
     * {@link JsonOutputFrameCreator.CreateFrameException}.
     */
    @Test
    public void createFrame_CreateFrameException_test() {
        assertThrows(JsonOutputFrameCreator.CreateFrameException.class, () -> {
            SwingThread.callAndWait(() -> {
                return this.jsonOutputFrameCreator.createFrame(null);
            });
        });
    }

    /**
     * A null components array is rejected with
     * {@link OutputFrameCreatorBase.CreateOutputFrameComponentsArrayNullException}.
     */
    @Test
    public void createOutputFrame_CreateOutputFrameComponentsArrayNullException_test() {
        assertThrows(OutputFrameCreatorBase.CreateOutputFrameComponentsArrayNullException.class, () -> {
            SwingThread.callAndWait(() -> {
                return this.jsonOutputFrameCreator.createOutputFrame((java.awt.Component[]) null);
            });
        });
    }
}
