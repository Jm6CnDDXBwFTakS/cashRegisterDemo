package com.example.cashregister.core.input;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.hamcrest.core.IsSame.sameInstance;

/**
 * Tests of {@link InputTranslatorPassThroughSingle}.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class InputTranslatorPassThroughSingleTests {
    @Autowired
    private InputTranslatorPassThroughSingle inputTranslator;

    /**
     * The args given are returned as the very same instance, not a copy; even intentionally invalid args are not
     * checked.
     */
    @Test
    public void translate_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.createIntentionallyInvalidArgs();
        final CalculateChangeArgs actual = this.inputTranslator.translate(args);
        MatcherAssert.assertThat(actual, sameInstance(args));
    }
}
