package com.example.cashregister.tango;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.UnitValue;
import com.example.cashregister.core.shared.exceptions.CompoundExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.io.ByteLimitInputStream;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.Every.everyItem;
import static org.hamcrest.core.IsIterableContaining.hasItem;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests of {@link TangoInputParser#parseImpl}: reading lines from an input stream, closing it, the row limit, and
 * splitting each line into exactly two values; and of the byte limit, which {@code parse} applies before
 * {@code parseImpl} reads. The byte limit and line splitting tests go through {@link CalculateChangeWorkflowRunner},
 * as the applications do.
 * <p>
 * Each exception test also checks whether the exception is an {@link InvalidInputExceptionBase}, because that base
 * class, not the concrete class, is what says whose fault the failure is; the check fails if someone moves an
 * exception to the other base class.
 * <p>
 * Uses {@link com.example.cashregister.tango.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class TangoInputParserTests {
    @Autowired
    private TangoInputParser tangoInputParser;
    @Autowired
    private CashRegisterProperties cashRegisterProperties;
    @Autowired
    private CalculateChangeWorkflowRunner workflowRunner;
    @Autowired
    private TangoChangeCalculator tangoChangeCalculator;

    /**
     * Removes the limit overrides the tests set.
     */
    @AfterEach
    public void after() {
        this.cashRegisterProperties.removeSystemPropertiesOverrides();
    }

    /**
     * A {@code null} stream is a programming error, not invalid input, so a
     * {@code ReadLinesFromInputStreamFailureException} is thrown. Its cause is the {@link NullPointerException} from
     * {@code inputStream::close} on the null stream, before the body that reads runs; see
     * {@link com.example.cashregister.core.shared.io.Closing}.
     */
    @Test
    public void parseImpl_nullStream_ReadLinesFromInputStreamFailureException_test() {
        final TangoInputParser.ReadLinesFromInputStreamFailureException exception = assertThrows(
                TangoInputParser.ReadLinesFromInputStreamFailureException.class, () -> {
                    this.tangoInputParser.parseImpl(null);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
        /*
         * The NPE comes from the null check of inputStream::close, in parseImpl itself, not from the body. That check
         * is Objects.requireNonNull with javac, and a getClass() call with Eclipse's compiler, so the first frame
         * outside Objects is parseImpl either way. If the body ran first, that frame would be in the body's lambda or
         * in java.io instead.
         */
        final Throwable cause = exception.getCause();
        MatcherAssert.assertThat(cause, instanceOf(NullPointerException.class));
        final String objectsClassName = Objects.class.getName();
        final StackTraceElement[] stackTrace = cause.getStackTrace();
        final StackTraceElement firstFrameOutsideObjects = Arrays
                .stream(stackTrace)
                .filter((final StackTraceElement frame) -> {
                    final String className = frame.getClassName();
                    return ! className.equals(objectsClassName);
                })
                .findFirst()
                .orElseThrow()
                ;
        MatcherAssert.assertThat(firstFrameOutsideObjects.getClassName(), equalTo(TangoInputParser.class.getName()));
        MatcherAssert.assertThat(firstFrameOutsideObjects.getMethodName(), equalTo("parseImpl"));
    }

    /**
     * A UTF-8 byte order mark at the start of the file, as e.g. Windows Notepad writes it, is not part of the first
     * line: {@code 2.12} is read as 212 cents, the same as without the mark, instead of failing to parse.
     */
    @Test
    public void parseImpl_byteOrderMark_ignored_test() {
        final List<CalculateChangeArgs> argsList = this.parseImpl("\uFEFF2.12,3.00\n1.00,2.00\n");
        MatcherAssert.assertThat(argsList, hasSize(2));
        final CalculateChangeArgs firstArgs = argsList.getFirst();
        MatcherAssert.assertThat(firstArgs.getOwed().getUnitValue(), equalTo(UnitValue.valueOf(212)));
        MatcherAssert.assertThat(firstArgs.getTendered().getUnitValue(), equalTo(UnitValue.valueOf(300)));
    }

    /**
     * Bytes that are not valid UTF-8 fail the read as invalid input, rather than being replaced with U+FFFD: here
     * {@code 0xE9}, an {@code é} in ISO 8859-1, which UTF-8 never has on its own. The cause chain ends in the decoder's
     * {@link MalformedInputException}, wrapped in the {@link java.io.UncheckedIOException} of the line reader.
     */
    @Test
    public void parseImpl_invalidUtf8_ReadLinesFromInputStreamException_test() {
        final byte[] bytes = { '1', '.', '0', '0', ',', '2', '.', '0', '0', ' ', (byte) 0xE9, '\n' };
        final TangoInputParser.ReadLinesFromInputStreamException exception = assertThrows(
                TangoInputParser.ReadLinesFromInputStreamException.class, () -> {
                    this.tangoInputParser.parseImpl(new ByteArrayInputStream(bytes));
                });
        MatcherAssert.assertThat(ExceptionUtils.getRootCause(exception), instanceOf(MalformedInputException.class));
    }

    /**
     * The input stream is closed after it is parsed, so each input file's handle is released.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void parseImpl_closesStream_test() throws IOException {
        final byte[] bytes = "1.00,2.00\n".getBytes(StandardCharsets.UTF_8);
        final InputStream inputStream = spy(new ByteArrayInputStream(bytes));
        final List<CalculateChangeArgs> argsList = this.tangoInputParser.parseImpl(inputStream);
        MatcherAssert.assertThat(argsList, hasSize(1));
        verify(inputStream).close();
    }

    /**
     * An exception from closing the stream, after the input was read, is not about the input: it is reported with
     * its own exception, which is not invalid input.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void parseImpl_closeFails_ReadLinesFromInputStreamCloseException_test() throws IOException {
        final InputStream inputStream = spy(new ByteArrayInputStream(new byte[0]));
        doThrow(new IOException("close failed")).when(inputStream).close();
        final TangoInputParser.ReadLinesFromInputStreamCloseException exception = assertThrows(
                TangoInputParser.ReadLinesFromInputStreamCloseException.class, () -> {
                    this.tangoInputParser.parseImpl(inputStream);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * An I/O failure while reading, e.g. input over the byte limit, is about the input: it is reported as invalid
     * input.
     */
    @Test
    public void parseImpl_readFails_ReadLinesFromInputStreamException_test() {
        final InputStream inputStream = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("read failed");
            }
        };
        final TangoInputParser.ReadLinesFromInputStreamException exception = assertThrows(
                TangoInputParser.ReadLinesFromInputStreamException.class, () -> {
                    this.tangoInputParser.parseImpl(inputStream);
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
    }

    /**
     * Input over the byte limit, read through the workflow, whose parse step wraps the stream in a
     * {@link ByteLimitInputStream}, is invalid input. This goes through the real path: commons-io's
     * {@code IOUtils.readLines} reads through the JDK's {@code BufferedReader.lines()}, which wraps the limit's
     * {@link ByteLimitInputStream.ByteLimitExceededException} in an {@link java.io.UncheckedIOException}, which the
     * parser reports as a {@code ReadLinesFromInputStreamException}. If a commons-io or JDK upgrade stopped wrapping it
     * that way, oversize input would become a failure that is not the user's fault, and this test would catch it.
     * <p>
     * Example: with a 50 byte limit, 5 lines of 10 bytes each (exactly 50 bytes) pass, and 6 such lines (60 bytes) do
     * not; so the test pins the limit's boundary, not just that small input passes.
     */
    @Test
    public void parse_overByteLimit_ReadLinesFromInputStreamException_test() {
        System.setProperty(CashRegisterProperties.MAX_INPUT_BYTES_PROPERTY_NAME, "50");
        this.cashRegisterProperties.reload();
        final String fiveLines = "1.00,2.00\n".repeat(5);
        final List<CalculateChangeResult> resultList = this.runWorkflow(fiveLines);
        MatcherAssert.assertThat(resultList, hasSize(5));

        final String sixLines = "1.00,2.00\n".repeat(6);
        final TangoInputParser.ReadLinesFromInputStreamException exception = assertThrows(
                TangoInputParser.ReadLinesFromInputStreamException.class, () -> {
                    this.runWorkflow(sixLines);
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
        final Throwable rootCause = ExceptionUtils.getRootCause(exception);
        MatcherAssert.assertThat(rootCause, instanceOf(ByteLimitInputStream.ByteLimitExceededException.class));
    }

    /**
     * A line must hold exactly two values. Each of these lines is rejected with a
     * {@code TokenizeOwedAndTenderedLineException} that gives its value count, instead of being read from its first two
     * values, or with its empty values skipped: e.g. {@code 1,234.00,2,000.00} (en-US grouping) would be read as owed
     * 1.00 and tendered 234.00, giving 233.00 change without any error, and {@code 1.00,,2.00} as 1.00 and 2.00.
     * <p>
     * The columns are split on {@code |}, not on the default comma, because the lines themselves hold commas.
     *
     * @param line The input line.
     * @param valueCount How many values the line holds, as the exception message gives it.
     */
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                    "1,234.00,2,000.00 | 4",
                    "1.00,,2.00        | 3",
                    ",1.00,2.00        | 3",
                    "1.00,2.00,        | 3",
                    "2.13              | 1",
            })
    public void processLine_notExactlyTwoValues_TokenizeOwedAndTenderedLineException_test(
            final String line,
            final int valueCount) {
        final List<CalculateChangeResult> resultList = this.runWorkflow(line);
        MatcherAssert.assertThat(resultList, hasSize(1));
        final CalculateChangeResult result = resultList.getFirst();
        MatcherAssert.assertThat(line, result.isNotSuccessful(), equalTo(true));
        final TangoInputParser.TokenizeOwedAndTenderedLineException exception =
                assertFailedWith(result, TangoInputParser.TokenizeOwedAndTenderedLineException.class);
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
        MatcherAssert.assertThat(exception.getMessage(), containsString("holds " + valueCount));
    }

    /**
     * Two values, the second one empty, pass the split and then fail as a tendered value that cannot be built; i.e.
     * the line is still rejected, by the check of the value itself.
     */
    @Test
    public void processLine_emptyTendered_TenderedCurrencyValueBuildException_test() {
        final List<CalculateChangeResult> resultList = this.runWorkflow("1.00,\n");
        MatcherAssert.assertThat(resultList, hasSize(1));
        final CalculateChangeResult result = resultList.getFirst();
        final TangoInputParser.TenderedCurrencyValueBuildException exception =
                assertFailedWith(result, TangoInputParser.TenderedCurrencyValueBuildException.class);
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
        MatcherAssert.assertThat(
                exceptionsOf(result),
                everyItem(not(instanceOf(TangoInputParser.TokenizeOwedAndTenderedLineException.class))));
    }

    /**
     * Exactly the row limit is parsed; one line more rejects the whole input before any line is parsed.
     */
    @Test
    public void parseImpl_rowLimit_test() {
        System.setProperty(CashRegisterProperties.MAX_INPUT_ROWS_PROPERTY_NAME, "2");
        this.cashRegisterProperties.reload();
        final List<CalculateChangeArgs> argsList = this.parseImpl("1.00,2.00\n3.00,4.00\n");
        MatcherAssert.assertThat(argsList, hasSize(2));

        final String threeLines = "1.00,2.00\n3.00,4.00\n5.00,6.00\n";
        final TangoInputParser.ParseImplTooManyLinesException exception = assertThrows(
                TangoInputParser.ParseImplTooManyLinesException.class, () -> {
                    this.parseImpl(threeLines);
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
    }

    /**
     * Parses {@code input}, as UTF-8, with the parser alone.
     *
     * @param input The input text, e.g. {@code "1.00,2.00\n"}.
     *
     * @return One args per line.
     */
    private List<CalculateChangeArgs> parseImpl(final String input) {
        final byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        final InputStream inputStream = new ByteArrayInputStream(bytes);
        final List<CalculateChangeArgs> argsList = this.tangoInputParser.parseImpl(inputStream);
        return argsList;
    }

    /**
     * Runs {@code input}, as UTF-8, through the whole workflow: the byte limit, the parser and the Tango calculator.
     *
     * @param input The input text, e.g. {@code "1.00,2.00\n"}.
     *
     * @return One result per line.
     */
    private List<CalculateChangeResult> runWorkflow(final String input) {
        final byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        final InputStream inputStream = new ByteArrayInputStream(bytes);
        final List<CalculateChangeResult> resultList = this.workflowRunner.runWorkflow(
                inputStream,
                this.tangoInputParser,
                this.tangoChangeCalculator);
        return resultList;
    }

    /**
     * Asserts that a failed result holds an exception of {@code type}, and returns it, so a test can check its message.
     *
     * @param result The failed result.
     * @param type The exception class the parser added, e.g. {@code TokenizeOwedAndTenderedLineException.class}.
     * @param <T> The exception type.
     *
     * @return The first exception of {@code type}.
     *
     * @see #exceptionsOf(CalculateChangeResult)
     */
    private static <T extends Throwable> T assertFailedWith(final CalculateChangeResult result, final Class<T> type) {
        final List<Throwable> exceptions = exceptionsOf(result);
        MatcherAssert.assertThat(exceptions, hasItem(instanceOf(type)));
        final Throwable found = exceptions
                .stream()
                .filter(type::isInstance)
                .findFirst()
                .orElseThrow()
                ;
        return type.cast(found);
    }

    /**
     * The exceptions of a failed result, with the contents of any compound exception among them.
     * <p>
     * Why look inside: for invalid args the result holds the calculator's exception and a compound exception whose
     * list holds the args' own exceptions, the ones the parser added, e.g. a
     * {@code TokenizeOwedAndTenderedLineException}. This helper reads them from that compound exception, which is how
     * the result's own exception list carries them.
     *
     * @param result The result.
     *
     * @return The result's exceptions, then each compound exception's contents after it.
     */
    private static List<Throwable> exceptionsOf(final CalculateChangeResult result) {
        final List<Throwable> exceptions = new ArrayList<>();
        for (final Throwable exception : result.getOutputResultExceptionList()) {
            exceptions.add(exception);
            if (exception instanceof final CompoundExceptionBase compound) {
                exceptions.addAll(compound.getExceptionList());
            }
        }
        return exceptions;
    }
}
