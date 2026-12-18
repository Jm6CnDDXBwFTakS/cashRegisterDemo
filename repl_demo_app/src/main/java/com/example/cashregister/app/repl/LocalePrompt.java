package com.example.cashregister.app.repl;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Asks for a locale, as a BCP 47 language tag, e.g. {@code de-DE}; one class for the two locales of the REPL, as two
 * beans made by {@link ReplPromptConfig}, which differ only in which locale they show and set:
 * <ul>
 *     <li>the input locale ({@link ReplPromptConfig#INPUT_LOCALE_PROMPT_QUALIFIER}): the locale the owed and tendered
 *     values are then typed in, so with {@code de-DE}, {@code 4,35} is four point three five;</li>
 *     <li>the output locale ({@link ReplPromptConfig#OUTPUT_LOCALE_PROMPT_QUALIFIER}): the locale the values and the
 *     change are written in, so with {@code de-DE}, five euros is {@code 5,00 € (EUR)}. Separate from the input locale,
 *     so values can be typed one way and shown another.</li>
 * </ul>
 * A blank line keeps the current locale; an ill-formed tag is rejected by the setter, e.g.
 * {@link ReplState#setInputLocaleLanguageTag(String)}, and asked for again.
 */
final class LocalePrompt extends PromptBase {
    /**
     * Which locale this is, as the prompt names it: {@code input} or {@code output}.
     */
    private final String localeName;
    /**
     * Gives the current locale, e.g. {@link ReplState#getInputLocale()}.
     */
    private final Supplier<Locale> currentLocale;
    /**
     * Stores the language tag entered, e.g. {@link ReplState#setInputLocaleLanguageTag(String)}.
     */
    private final Consumer<String> languageTagSetter;

    /**
     * Creates the prompt; {@link ReplPromptConfig} calls it, once per locale.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param localeName See {@link #localeName}.
     * @param currentLocale See {@link #currentLocale}.
     * @param languageTagSetter See {@link #languageTagSetter}.
     */
    LocalePrompt(
            final ReplInputOutput replInputOutput,
            final String localeName,
            final Supplier<Locale> currentLocale,
            final Consumer<String> languageTagSetter) {
        super(replInputOutput);
        this.localeName = localeName;
        this.currentLocale = currentLocale;
        this.languageTagSetter = languageTagSetter;
    }

    /**
     * Asks for the locale's language tag, e.g. {@code Enter input locale language tag [current: en-US] -> }, and
     * stores it, unless the line is blank.
     */
    @Override
    void ask() {
        final Locale current = this.currentLocale.get();
        final String currentLanguageTag = current.toLanguageTag();
        final String promptText = String.format(
                "Enter %s locale language tag [current: %s] -> ",
                this.localeName,
                currentLanguageTag);
        final Optional<String> input = this.prompt(promptText);
        if (input.isEmpty()) {
            return;
        }
        final String languageTag = input.get();
        this.languageTagSetter.accept(languageTag);
    }
}
