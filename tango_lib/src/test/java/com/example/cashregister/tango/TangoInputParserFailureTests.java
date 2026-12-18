package com.example.cashregister.tango;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.calc.ChangeCalculatorBase;
import com.example.cashregister.core.calc.ChangeCalculatorFewest;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.shared.exceptions.CompoundExceptionBase;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.core.IsInstanceOf.instanceOf;

/**
 * Tests that {@link TangoInputParser} reports a value that fails for a reason that is not the user's fault with the
 * failure exceptions, not their invalid input counterparts.
 * <p>
 * No real input does that, so the configured input locale is replaced by {@code null} with a Mockito spy; the
 * currency value builder then rejects the {@code null} locale, a programming error. A class of its own, since the spy
 * gives it its own Spring context. Uses {@link com.example.cashregister.tango.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class TangoInputParserFailureTests {
    @Autowired
    private TangoInputParser tangoInputParser;
    @Autowired
    private CalculateChangeWorkflowRunner calculateChangeWorkflowRunner;
    @Autowired
    private ChangeCalculatorFewest changeCalculator;
    /**
     * Spied on, so the test can make {@link CashRegisterProperties#getInputLocale()} return {@code null}; Spring
     * resets the spy after each test.
     */
    @MockitoSpyBean
    private CashRegisterProperties cashRegisterProperties;

    /**
     * Both values fail without being invalid input, so the args carry both failure exceptions, and their result is a
     * failure, not invalid input. The result is checked, rather than the args, because the result is what callers
     * see: its first exception says which, its second holds the args' exceptions.
     */
    @Test
    public void parseImpl_nullInputLocale_failureExceptions_test() {
        Mockito.doReturn(null)
                .when(this.cashRegisterProperties)
                .getInputLocale()
                ;
        final List<CalculateChangeArgs> argsList = this.tangoInputParser.parseImpl(
                new ByteArrayInputStream("1.00,2.00".getBytes(StandardCharsets.UTF_8)));
        final CalculateChangeResult result = this.calculateChangeWorkflowRunner
                .runWorkflowOnArgs(argsList, this.changeCalculator)
                .getFirst();
        final List<Throwable> resultExceptions = result.getOutputResultExceptionList();
        MatcherAssert.assertThat(
                resultExceptions.getFirst(),
                instanceOf(ChangeCalculatorBase.InvalidCalculateChangeArgsFailureException.class));
        final CompoundExceptionBase argsExceptions = (CompoundExceptionBase) resultExceptions.get(1);
        MatcherAssert.assertThat(argsExceptions.getExceptionList(), hasItems(
                instanceOf(TangoInputParser.OwedCurrencyValueBuildFailureException.class),
                instanceOf(TangoInputParser.TenderedCurrencyValueBuildFailureException.class)));
    }
}
