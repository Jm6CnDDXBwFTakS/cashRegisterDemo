package com.example.cashregister.app.desktop;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.output.CalculateChangeResultsWriter;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.FilesWrapper;
import com.example.cashregister.tango.TangoResultsWriter;
import org.apache.commons.io.FileUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import javax.swing.JFrame;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.IsNull.nullValue;
import static org.hamcrest.core.StringContains.containsString;
import static org.hamcrest.core.StringStartsWith.startsWith;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Tests of what {@link TangoInputFileProcessor} and {@link JsonInputFileProcessor} write, and which files they hand to
 * the output frame.
 * <p>
 * Why: the workflow tests ({@link DesktopWorkflowTests}) only check that a processor was called. These check the
 * processors' own wiring: that each
 * output goes to its own file, that the values are written in the output locale, not the input locale, and that the
 * frame is given the input file and the files that were written, each in its place.
 * <p>
 * How: the output locale is set to de-DE, while the input is written in en-US, so a value written in the wrong locale
 * shows up as {@code 1.00} instead of {@code 1,00}. The frame creators are spied on, and return a mock frame, so no
 * window opens; the arguments they get are captured.
 * <p>
 * Two more tests configure an ill-formed output locale, and check that each processor fails before it opens its
 * output files, so that none is left open.
 */
@SpringBootTest(classes = MockTestConfig.class)
public class InputFileProcessorOutputTests {
    /**
     * The message of the exception {@link CashRegisterProperties#getOutputLocale()} throws for an ill-formed tag;
     * checked so that the bad-locale tests fail if something else fails first, before the locale is read.
     */
    private static final String OUTPUT_LOCALE_FAILURE_MESSAGE =
            "the output locale language tag is not well-formed, e.g. en-US";
    /**
     * A JSON input of one row, 1.00 owed and 2.00 tendered, written in en-US, so a value written in the de-DE output
     * locale reads {@code 1,00}.
     */
    private static final String JSON_INPUT = "{\"currency\":\"USD\",\"inputLocale\":\"en-US\","
            + "\"owedAndTenderedList\":[{\"owed\":\"1.00\",\"tendered\":\"2.00\"}]}";

    /**
     * The Tango processor under test.
     */
    @Autowired
    private TangoInputFileProcessor tangoInputFileProcessor;
    /**
     * The JSON processor under test.
     */
    @Autowired
    private JsonInputFileProcessor jsonInputFileProcessor;
    /**
     * The settings; the tests set the output locale, and the overrides are removed after each test.
     */
    @Autowired
    private CashRegisterProperties cashRegisterProperties;
    /**
     * Creates {@link #inputTempDir}.
     */
    @Autowired
    private FilesWrapper filesWrapper;
    /**
     * Holds the directory the processors write their output files to.
     */
    @Autowired
    private TempDirComponent tempDirComponent;
    /**
     * Spied on, to capture the frame arguments of the Tango processor, and to return a mock frame.
     */
    @MockitoSpyBean
    private TangoOutputFrameCreator tangoOutputFrameCreator;
    /**
     * Spied on, to capture the frame arguments of the JSON processor, and to return a mock frame.
     */
    @MockitoSpyBean
    private JsonOutputFrameCreator jsonOutputFrameCreator;
    /**
     * A directory, made for each test, for the test's input file.
     */
    private Path inputTempDir;

    /**
     * Creates {@link #inputTempDir}, sets the output locale to de-DE, and makes both frame creators return a mock
     * frame.
     */
    @BeforeEach
    public void before() {
        this.inputTempDir = this.filesWrapper.createTempDir();
        this.cashRegisterProperties.setOutputLocaleLanguageTag("de-DE");
        final JFrame frame = mock(JFrame.class);
        doReturn(frame)
                .when(this.tangoOutputFrameCreator)
                .createFrame(any())
                ;
        doReturn(frame)
                .when(this.jsonOutputFrameCreator)
                .createFrame(any())
                ;
    }

    /**
     * Deletes {@link #inputTempDir} and removes the settings overrides; Spring resets the frame creator spies after
     * each test itself.
     */
    @AfterEach
    public void after() {
        FileUtils.deleteQuietly(this.inputTempDir.toFile());
        this.cashRegisterProperties.removeSystemPropertiesOverrides();
    }

    /**
     * A Tango file of one good row, 1.00 owed and 2.00 tendered (100 cents, not divisible by 3, so the fewest pieces),
     * and one bad row, less tendered than owed: the summary file has the good row's change, in de-DE, and a pointer to
     * the error details for the bad row; the error details file has that row's error, under the same id. The frame
     * gets the input file, the summary as its output file, and the error details as its error file.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void processInputFile_tango_writesSummaryAndErrorDetails_test() throws IOException {
        final Path inputFile = this.inputTempDir.resolve("input.txt");
        Files.writeString(inputFile, "1.00,2.00\n2.00,1.00\n", StandardCharsets.UTF_8);

        this.tangoInputFileProcessor.processInputFile(inputFile);

        final ArgumentCaptor<CreateOutputFrameArgs> argsCaptor = ArgumentCaptor.forClass(CreateOutputFrameArgs.class);
        verify(this.tangoOutputFrameCreator).createFrame(argsCaptor.capture());
        final CreateOutputFrameArgs args = argsCaptor.getValue();
        MatcherAssert.assertThat(args.getInputFile(), equalTo(inputFile));
        final Path summaryFileName = args
                .getOutputFile()
                .getFileName();
        MatcherAssert.assertThat(
                summaryFileName.toString(),
                equalTo(TangoResultsWriter.DEFAULT_CHANGE_OUTPUT_AND_ERROR_SUMMARY_FILENAME));
        final Path errorFileName = args
                .getErrorFile()
                .getFileName();
        MatcherAssert.assertThat(errorFileName.toString(), equalTo(TangoResultsWriter.DEFAULT_ERROR_DETAILS_FILENAME));

        final List<String> summaryLines = Files.readAllLines(args.getOutputFile(), StandardCharsets.UTF_8);
        MatcherAssert.assertThat(summaryLines, hasSize(2));
        final String goodRowLine = summaryLines.get(0);
        MatcherAssert.assertThat(goodRowLine, containsString("1,00"));
        MatcherAssert.assertThat(goodRowLine, not(containsString("1.00")));
        final String badRowLine = summaryLines.get(1);
        final String errorPointerPrefix = " E: see the error details for id: ";
        MatcherAssert.assertThat(badRowLine, startsWith(errorPointerPrefix));
        final String id = badRowLine.substring(errorPointerPrefix.length());
        final String errorDetails = Files.readString(args.getErrorFile(), StandardCharsets.UTF_8);
        MatcherAssert.assertThat(errorDetails, containsString("\"id\" : \"" + id + "\""));
        final String badRowError = "the tendered value must not be less than the owed value";
        MatcherAssert.assertThat(errorDetails, containsString(badRowError));
    }

    /**
     * A JSON file of one row, 1.00 owed and 2.00 tendered, written in en-US: the output file has the change, in de-DE.
     * The frame gets the input file and the output file, and no error file, as the JSON output has none.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void processInputFile_json_writesOutput_test() throws IOException {
        final Path inputFile = this.inputTempDir.resolve("input.json");
        Files.writeString(inputFile, JSON_INPUT, StandardCharsets.UTF_8);

        this.jsonInputFileProcessor.processInputFile(inputFile);

        final ArgumentCaptor<CreateOutputFrameArgs> argsCaptor = ArgumentCaptor.forClass(CreateOutputFrameArgs.class);
        verify(this.jsonOutputFrameCreator).createFrame(argsCaptor.capture());
        final CreateOutputFrameArgs args = argsCaptor.getValue();
        MatcherAssert.assertThat(args.getInputFile(), equalTo(inputFile));
        final Path outputFileName = args
                .getOutputFile()
                .getFileName();
        MatcherAssert.assertThat(
                outputFileName.toString(),
                equalTo(CalculateChangeResultsWriter.DEFAULT_OUTPUT_FILENAME));
        MatcherAssert.assertThat(args.getErrorFile(), nullValue());

        final String output = Files.readString(args.getOutputFile(), StandardCharsets.UTF_8);
        MatcherAssert.assertThat(output, containsString("1,00"));
        MatcherAssert.assertThat(output, not(containsString("1.00")));
    }

    /**
     * An ill-formed configured output locale, e.g. {@code "not a tag!"}, fails the Tango processor before it opens its
     * output files: neither the summary nor the error details file is created, so none is left open.
     * <p>
     * Why: the processor closes its writer in {@code Closing.runThenClose}, which is set up after the writer is
     * created; a failure between the two would leave the writer's files open. Reading the locale first keeps that gap
     * free of anything that can fail.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void processInputFile_tango_badOutputLocale_noFileOpened_test() throws IOException {
        final Path inputFile = this.inputTempDir.resolve("input.txt");
        Files.writeString(inputFile, "1.00,2.00\n", StandardCharsets.UTF_8);
        final Path outputDir = this.tempDirComponent.getTempDir();
        final Path summaryFile = outputDir.resolve(TangoResultsWriter.DEFAULT_CHANGE_OUTPUT_AND_ERROR_SUMMARY_FILENAME);
        final Path errorDetailsFile = outputDir.resolve(TangoResultsWriter.DEFAULT_ERROR_DETAILS_FILENAME);
        /* the other tests share this directory: remove their files, so only this test's can be found */
        Files.deleteIfExists(summaryFile);
        Files.deleteIfExists(errorDetailsFile);
        this.configureIllFormedOutputLocale();

        final CashRegisterExceptionBase exception = assertThrows(CashRegisterExceptionBase.class, () -> {
            this.tangoInputFileProcessor.processInputFile(inputFile);
        });
        MatcherAssert.assertThat(exception.getMessage(), equalTo(OUTPUT_LOCALE_FAILURE_MESSAGE));

        MatcherAssert.assertThat(Files.exists(summaryFile), is(false));
        MatcherAssert.assertThat(Files.exists(errorDetailsFile), is(false));
    }

    /**
     * Per {@link #processInputFile_tango_badOutputLocale_noFileOpened_test()}, for the JSON processor and its one
     * output file.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void processInputFile_json_badOutputLocale_noFileOpened_test() throws IOException {
        final Path inputFile = this.inputTempDir.resolve("input.json");
        Files.writeString(inputFile, JSON_INPUT, StandardCharsets.UTF_8);
        final Path outputDir = this.tempDirComponent.getTempDir();
        final Path outputFile = outputDir.resolve(CalculateChangeResultsWriter.DEFAULT_OUTPUT_FILENAME);
        /* the other tests share this directory: remove their file, so only this test's can be found */
        Files.deleteIfExists(outputFile);
        this.configureIllFormedOutputLocale();

        final CashRegisterExceptionBase exception = assertThrows(CashRegisterExceptionBase.class, () -> {
            this.jsonInputFileProcessor.processInputFile(inputFile);
        });
        MatcherAssert.assertThat(exception.getMessage(), equalTo(OUTPUT_LOCALE_FAILURE_MESSAGE));

        MatcherAssert.assertThat(Files.exists(outputFile), is(false));
    }

    /**
     * Configures an ill-formed output locale tag, as a System property override that {@link #after()} removes. A
     * setter cannot do this, as {@link CashRegisterProperties#setOutputLocaleLanguageTag(String)} refuses an
     * ill-formed tag; an override is read as it is, and {@link CashRegisterProperties#getOutputLocale()} then throws.
     */
    private void configureIllFormedOutputLocale() {
        System.setProperty(CashRegisterProperties.OUTPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME, "not a tag!");
        this.cashRegisterProperties.reload();
    }
}
