package com.example.cashregister.app.repl;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring beans for the prompts that come in pairs: one {@link LocalePrompt} per locale and one {@link ValuePrompt} per
 * amount. Each pair is one class, given what differs as arguments, so the two cannot drift apart; the beans have names
 * of their own, e.g. {@link #INPUT_LOCALE_PROMPT_QUALIFIER}, by which {@link CompleteRepl} asks for them.
 */
@Configuration
class ReplPromptConfig {
    /**
     * Name of the {@link #inputLocalePrompt(ReplInputOutput, ReplState)} bean.
     */
    static final String INPUT_LOCALE_PROMPT_QUALIFIER =
            "com.example.cashregister.app.repl.ReplPromptConfig.inputLocalePrompt";
    /**
     * Name of the {@link #outputLocalePrompt(ReplInputOutput, ReplState)} bean.
     */
    static final String OUTPUT_LOCALE_PROMPT_QUALIFIER =
            "com.example.cashregister.app.repl.ReplPromptConfig.outputLocalePrompt";
    /**
     * Name of the {@link #owedPrompt(ReplInputOutput, ReplState)} bean.
     */
    static final String OWED_PROMPT_QUALIFIER = "com.example.cashregister.app.repl.ReplPromptConfig.owedPrompt";
    /**
     * Name of the {@link #tenderedPrompt(ReplInputOutput, ReplState)} bean.
     */
    static final String TENDERED_PROMPT_QUALIFIER = "com.example.cashregister.app.repl.ReplPromptConfig.tenderedPrompt";

    /**
     * Creates the one instance; only Spring calls it.
     */
    ReplPromptConfig() {
    }

    /**
     * The prompt for the input locale, the locale the amounts are typed in.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param replState Gives and stores the input locale.
     *
     * @return The prompt.
     */
    @Bean(INPUT_LOCALE_PROMPT_QUALIFIER)
    LocalePrompt inputLocalePrompt(final ReplInputOutput replInputOutput, final ReplState replState) {
        return new LocalePrompt(
                replInputOutput,
                "input",
                replState::getInputLocale,
                replState::setInputLocaleLanguageTag);
    }

    /**
     * The prompt for the output locale, the locale the amounts and the change are written in.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param replState Gives and stores the output locale.
     *
     * @return The prompt.
     */
    @Bean(OUTPUT_LOCALE_PROMPT_QUALIFIER)
    LocalePrompt outputLocalePrompt(final ReplInputOutput replInputOutput, final ReplState replState) {
        return new LocalePrompt(
                replInputOutput,
                "output",
                replState::getOutputLocale,
                replState::setOutputLocaleLanguageTag);
    }

    /**
     * The prompt for the owed amount.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param replState Gives the input locale and currency, and stores the owed amount.
     *
     * @return The prompt.
     */
    @Bean(OWED_PROMPT_QUALIFIER)
    ValuePrompt owedPrompt(final ReplInputOutput replInputOutput, final ReplState replState) {
        return new ValuePrompt(replInputOutput, replState, "owed", replState::setOwed);
    }

    /**
     * The prompt for the tendered amount.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param replState Gives the input locale and currency, and stores the tendered amount.
     *
     * @return The prompt.
     */
    @Bean(TENDERED_PROMPT_QUALIFIER)
    ValuePrompt tenderedPrompt(final ReplInputOutput replInputOutput, final ReplState replState) {
        return new ValuePrompt(replInputOutput, replState, "tendered", replState::setTendered);
    }
}
