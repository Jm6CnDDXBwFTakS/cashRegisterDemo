package com.example.cashregister.core.input;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.config.CashRegisterProperties;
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
 * Tests that {@link JsonInputParser} reports a value that fails for a reason that is not the
 * user's fault with the failure exceptions, not their invalid input counterparts.
 * <p>
 * No real input does that, so the configured input locale is replaced by {@code null} with a Mockito spy; the
 * currency value builder then rejects the {@code null} locale, a programming error. A class of its own, since the spy
 * gives it its own Spring context.
 */
@SpringBootTest(classes = TestConfig.class)
public class JsonInputParserFailureTests {
    @Autowired
    private JsonInputParser jsonInputParser;
    /**
     * Spied on, so the test can make {@link CashRegisterProperties#getInputLocale()} return {@code null}; Spring
     * resets the spy after each test.
     */
    @MockitoSpyBean
    private CashRegisterProperties cashRegisterProperties;

    /**
     * Both values fail without being invalid input, so the args carry both failure exceptions.
     */
    @Test
    public void parse_nullInputLocale_failureExceptions_test() {
        Mockito.doReturn(null)
                .when(this.cashRegisterProperties)
                .getInputLocale()
                ;
        final String json = """
                {"owedAndTenderedList": [{"owed": "1.00", "tendered": "2.00"}]}""";
        final List<CalculateChangeArgs> argsList = this.jsonInputParser.parse(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        MatcherAssert.assertThat(argsList.getFirst().getInputArgsExceptionList(), hasItems(
                instanceOf(JsonInputParser.ParseOwedAndTenderedOwedFailureException.class),
                instanceOf(JsonInputParser.ParseOwedAndTenderedTenderedFailureException.class)));
    }
}
