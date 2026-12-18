package com.example.cashregister.core.input;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsSame.sameInstance;

/**
 * Tests of {@link InputParserPassThroughSingle}. Runs in the Spring context from {@link TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class InputParserPassThroughSingleTests {
    @Autowired
    private InputParserPassThroughSingle inputParserPassThroughSingle;

    /**
     * The parser returns a list of exactly one element, the same instance that was passed in.
     */
    @Test
    public void parse_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(USD_PENNY_VALUE)
                .tendered(USD_NICKEL_VALUE)
                .build()
                ;
        final List<CalculateChangeArgs> argsList = this.inputParserPassThroughSingle.parse(args);
        MatcherAssert.assertThat(argsList, hasSize(1));
        MatcherAssert.assertThat(argsList.get(0), sameInstance(args));
    }
}
