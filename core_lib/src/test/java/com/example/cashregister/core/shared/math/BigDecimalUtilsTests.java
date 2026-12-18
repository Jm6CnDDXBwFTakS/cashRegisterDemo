package com.example.cashregister.core.shared.math;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests the strict parsing rules of {@link BigDecimalUtils#valueOf(String, Locale)}: the whole (trimmed) string must be
 * a finite number in the given locale, with no exponent, and with only well-placed digit group separators.
 */
@SpringBootTest(classes = TestConfig.class)
public class BigDecimalUtilsTests {
    private static final Locale DE_DE = Locale.forLanguageTag("de-DE");
    private static final Locale DE_CH = Locale.forLanguageTag("de-CH");
    private static final Locale FR_FR = Locale.forLanguageTag("fr-FR");
    private static final Locale SV_SE = Locale.forLanguageTag("sv-SE");
    private static final Locale AR_EG = Locale.forLanguageTag("ar-EG");
    private static final Locale EN_IN = Locale.forLanguageTag("en-IN");
    private static final Locale FA_IR = Locale.forLanguageTag("fa-IR");
    private static final Locale AR_KW = Locale.forLanguageTag("ar-KW");
    private static final Locale UR_IN = Locale.forLanguageTag("ur-IN");

    /**
     * A plain number parses with the en-US decimal point: {@code "12.34"} is 12.34.
     */
    @Test
    public void valueOf_enUs_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("12.34", Locale.US), equalTo(new BigDecimal("12.34")));
    }

    /**
     * de-DE uses a comma as the decimal separator: {@code "12,34"} parses as 12.34.
     */
    @Test
    public void valueOf_deDe_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("12,34", DE_DE), equalTo(new BigDecimal("12.34")));
    }

    /**
     * Whitespace around the number, here a leading space and tab and a trailing space and newline, is ignored.
     */
    @Test
    public void valueOf_surroundingWhitespaceIsTrimmed_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf(" \t12.34 \n", Locale.US), equalTo(new BigDecimal("12.34")));
    }

    /**
     * Negative values parse; rejecting them is the job of the callers' validation.
     */
    @Test
    public void valueOf_negative_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("-5", Locale.US), equalTo(new BigDecimal("-5")));
    }

    /**
     * A null string is rejected with a {@link BigDecimalUtils.ValueOfNullStringException} rather than a {@link
     * NullPointerException}.
     */
    @Test
    public void valueOf_ValueOfNullStringException_test() {
        assertThrows(BigDecimalUtils.ValueOfNullStringException.class, () -> {
            BigDecimalUtils.valueOf(null, Locale.US);
        });
    }

    /**
     * A null locale is rejected with a {@link BigDecimalUtils.ValueOfNullLocaleException}.
     */
    @Test
    public void valueOf_ValueOfNullLocaleException_test() {
        assertThrows(BigDecimalUtils.ValueOfNullLocaleException.class, () -> {
            BigDecimalUtils.valueOf("12.34", null);
        });
    }

    /**
     * A string of exactly {@link BigDecimalUtils#MAX_STRING_LENGTH} characters is still parsed: 97 zeros then "1.5".
     */
    @Test
    public void valueOf_maxLength_test() {
        final String longest = "0".repeat(BigDecimalUtils.MAX_STRING_LENGTH - 3) + "1.5";
        final BigDecimal value = BigDecimalUtils.valueOf(longest, Locale.US);
        MatcherAssert.assertThat(value.compareTo(new BigDecimal("1.5")), equalTo(0));
    }

    /**
     * A string far over the length limit, here 1,000,000 digits, is rejected before parsing, and the message quotes
     * only the first {@link BigDecimalUtils#TOO_LONG_PREFIX_LENGTH} characters, however long the string is.
     */
    @Test
    public void valueOf_ValueOfTooLongException_test() {
        final String tooLong = "9".repeat(1_000_000);
        final BigDecimalUtils.ValueOfTooLongException exception = assertThrows(
                BigDecimalUtils.ValueOfTooLongException.class, () -> {
                    BigDecimalUtils.valueOf(tooLong, Locale.US);
                });
        MatcherAssert.assertThat(exception.getMessage().length() < 200, equalTo(true));
        MatcherAssert.assertThat(exception.getMessage().contains(" length => 1000000"), equalTo(true));
    }

    /**
     * Exponent notation is rejected: {@code "1E5"} is not read as 100000.
     */
    @Test
    public void valueOf_ValueOfExponentNotAllowedException_test() {
        assertThrows(BigDecimalUtils.ValueOfExponentNotAllowedException.class, () -> {
            BigDecimalUtils.valueOf("1E5", Locale.US);
        });
    }

    /**
     * The exponent marker is recognized in lower case too: {@code "1e5"} is rejected.
     */
    @Test
    public void valueOf_ValueOfExponentNotAllowedException_lowerCase_test() {
        assertThrows(BigDecimalUtils.ValueOfExponentNotAllowedException.class, () -> {
            BigDecimalUtils.valueOf("1e5", Locale.US);
        });
    }

    /**
     * A signed exponent is rejected as well: {@code "1E-5"}.
     */
    @Test
    public void valueOf_ValueOfExponentNotAllowedException_signedExponent_test() {
        assertThrows(BigDecimalUtils.ValueOfExponentNotAllowedException.class, () -> {
            BigDecimalUtils.valueOf("1E-5", Locale.US);
        });
    }

    /**
     * Text that only contains the letter "e" is not exponent notation; it is simply not a number.
     */
    @Test
    public void valueOf_ValueOfNotParseableException_textWithE_test() {
        assertThrows(BigDecimalUtils.ValueOfNotParseableException.class, () -> {
            BigDecimalUtils.valueOf("the value", Locale.US);
        });
    }

    /**
     * Text with no number in it, {@code "abc"}, is not parseable.
     */
    @Test
    public void valueOf_ValueOfNotParseableException_test() {
        assertThrows(BigDecimalUtils.ValueOfNotParseableException.class, () -> {
            BigDecimalUtils.valueOf("abc", Locale.US);
        });
    }

    /**
     * A blank string, here three spaces, is empty once trimmed and so is not parseable.
     */
    @Test
    public void valueOf_ValueOfNotParseableException_blank_test() {
        assertThrows(BigDecimalUtils.ValueOfNotParseableException.class, () -> {
            BigDecimalUtils.valueOf("   ", Locale.US);
        });
    }

    /**
     * Trailing text is rejected; {@code DecimalFormat} alone parses it as 12, silently dropping {@code "abc"}.
     */
    @Test
    public void valueOf_ValueOfTrailingCharactersException_test() {
        assertThrows(BigDecimalUtils.ValueOfTrailingCharactersException.class, () -> {
            BigDecimalUtils.valueOf("12abc", Locale.US);
        });
    }

    /**
     * A second decimal separator is rejected; {@code DecimalFormat} alone parses it as 12.34, silently dropping
     * {@code ".56"}.
     */
    @Test
    public void valueOf_ValueOfTrailingCharactersException_secondDecimalSeparator_test() {
        assertThrows(BigDecimalUtils.ValueOfTrailingCharactersException.class, () -> {
            BigDecimalUtils.valueOf("12.34.56", Locale.US);
        });
    }

    /**
     * NaN is rejected as not a number; {@code DecimalFormat} returns a {@link Double} for it, not a
     * {@link java.math.BigDecimal}.
     */
    @Test
    public void valueOf_ValueOfNotFiniteException_nan_test() {
        assertThrows(BigDecimalUtils.ValueOfNotFiniteException.class, () -> {
            BigDecimalUtils.valueOf("NaN", Locale.US);
        });
    }

    /**
     * The infinity symbol (U+221E) is rejected as not finite.
     */
    @Test
    public void valueOf_ValueOfNotFiniteException_infinity_test() {
        assertThrows(BigDecimalUtils.ValueOfNotFiniteException.class, () -> {
            BigDecimalUtils.valueOf("∞", Locale.US);
        });
    }

    /**
     * en-US groups digits with commas, and a leading minus sign is allowed: {@code "-1,234,567.89"} parses as
     * -1234567.89.
     */
    @Test
    public void valueOf_localeGrouping_enUs_test() {
        MatcherAssert.assertThat(
                BigDecimalUtils.valueOf("-1,234,567.89", Locale.US),
                equalTo(new BigDecimal("-1234567.89")));
    }

    /**
     * de-DE groups digits with periods and uses a decimal comma: {@code "1.000,50"} parses as 1000.50.
     */
    @Test
    public void valueOf_localeGrouping_deDe_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("1.000,50", DE_DE), equalTo(new BigDecimal("1000.50")));
    }

    /**
     * de-CH groups digits with a RIGHT SINGLE QUOTATION MARK (U+2019): 1’000.50 parses as 1000.50.
     */
    @Test
    public void valueOf_localeGrouping_deCh_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("1\u2019000.50", DE_CH), equalTo(new BigDecimal("1000.50")));
    }

    /**
     * fr-FR's own separator is NARROW NO-BREAK SPACE, so its formatted output parses.
     */
    @Test
    public void valueOf_localeGrouping_frFr_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("1\u202F000,50", FR_FR), equalTo(new BigDecimal("1000.50")));
    }

    /**
     * sv-SE groups digits with a NO-BREAK SPACE (U+00A0) and uses a decimal comma: 1000,50 written with that space
     * parses as 1000.50.
     */
    @Test
    public void valueOf_localeGrouping_svSe_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("1\u00A0000,50", SV_SE), equalTo(new BigDecimal("1000.50")));
    }

    /**
     * ar-EG has its own digits (Arabic-Indic), grouping separator (U+066C), and decimal separator (U+066B).
     */
    @Test
    public void valueOf_localeGrouping_arEg_test() {
        MatcherAssert.assertThat(
                BigDecimalUtils.valueOf("\u0661\u066C\u0662\u0663\u0664\u066B\u0665", AR_EG),
                equalTo(new BigDecimal("1234.5")));
    }

    /**
     * sv-SE writes negatives with MINUS SIGN (U+2212), as its own formatted output shows.
     */
    @Test
    public void valueOf_localeGrouping_svSeNegative_test() {
        MatcherAssert.assertThat(
                BigDecimalUtils.valueOf("\u22121\u00A0000,5", SV_SE),
                equalTo(new BigDecimal("-1000.5")));
    }

    /**
     * fa-IR formats negatives with a LEFT-TO-RIGHT MARK (U+200E) and MINUS SIGN (U+2212) before the digits.
     */
    @Test
    public void valueOf_localeGrouping_faIrNegative_test() {
        final DecimalFormat decimalFormat = (DecimalFormat) NumberFormat.getInstance(FA_IR);
        final String formatted = decimalFormat.format(-1000.5);
        MatcherAssert.assertThat(BigDecimalUtils.valueOf(formatted, FA_IR), equalTo(new BigDecimal("-1000.5")));
    }

    /**
     * A space groups digits in any locale, not only those that use one; e.g. {@code "1 234 567.89"} parses as
     * 1234567.89 for en-US.
     */
    @Test
    public void valueOf_spaceGrouping_enUs_test() {
        MatcherAssert.assertThat(
                BigDecimalUtils.valueOf("1 234 567.89", Locale.US),
                equalTo(new BigDecimal("1234567.89")));
    }

    /**
     * A space groups digits for de-DE too, though its own separator is a period: {@code "1 000,50"} parses as 1000.50.
     */
    @Test
    public void valueOf_spaceGrouping_deDe_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("1 000,50", DE_DE), equalTo(new BigDecimal("1000.50")));
    }

    /**
     * fr-FR text typed with a plain space parses too ({@code DecimalFormat} alone stops at the space and gives 1).
     */
    @Test
    public void valueOf_spaceGrouping_frFrPlainSpace_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("1 000,50", FR_FR), equalTo(new BigDecimal("1000.50")));
    }

    /**
     * A NO-BREAK SPACE (U+00A0) groups digits like a plain space: 1000.50 written with that space parses as 1000.50
     * for en-US.
     */
    @Test
    public void valueOf_spaceGrouping_noBreakSpace_test() {
        MatcherAssert.assertThat(
                BigDecimalUtils.valueOf("1\u00A0000.50", Locale.US),
                equalTo(new BigDecimal("1000.50")));
    }

    /**
     * The locale's own group separator and a space must not be mixed in one number: {@code "1,000 000"} is rejected
     * for en-US.
     */
    @Test
    public void valueOf_ValueOfMixedGroupSeparatorException_localeAndSpace_test() {
        assertThrows(BigDecimalUtils.ValueOfMixedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("1,000 000", Locale.US);
        });
    }

    /**
     * A plain space and a NO-BREAK SPACE (U+00A0) must not be mixed in one number: a group after each, as in 1 000
     * 000, is rejected.
     */
    @Test
    public void valueOf_ValueOfMixedGroupSeparatorException_twoKindsOfSpace_test() {
        assertThrows(BigDecimalUtils.ValueOfMixedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("1 000\u00A0000", Locale.US);
        });
    }

    /**
     * de-DE {@code "2.12"} is rejected: the dot is de-DE's grouping separator, and a group of 2 is badly placed;
     * {@code DecimalFormat} alone parses it as 212.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_deDe_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("2.12", DE_DE);
        });
    }

    /**
     * en-US {@code "1,2,3"} is rejected: groups of one digit are badly placed; {@code DecimalFormat} alone parses it as
     * 123.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_shortGroups_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("1,2,3", Locale.US);
        });
    }

    /**
     * A group separator after a first group of four digits is misplaced: {@code "1000,000"} is rejected.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_firstGroupTooLong_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("1000,000", Locale.US);
        });
    }

    /**
     * Two spaces in a row are a misplaced group separator, not one: {@code "1  000"} is rejected.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_doubleSpace_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("1  000", Locale.US);
        });
    }

    /**
     * A group separator before the first digit is misplaced: {@code ",100"} is rejected.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_leadingSeparator_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf(",100", Locale.US);
        });
    }

    /**
     * A group separator after the last digit is misplaced: {@code "100,"} is rejected.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_trailingSeparator_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("100,", Locale.US);
        });
    }

    /**
     * A space between the minus sign and the digits is misplaced: {@code "- 100"} is rejected.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_afterSign_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("- 100", Locale.US);
        });
    }

    /**
     * A group separator is only allowed in the integer part, not after the decimal point: {@code "1 000.5 0"} is
     * rejected.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_inFraction_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("1 000.5 0", Locale.US);
        });
    }

    /**
     * Not shaped like a grouped number, so the parse reports it, not the separator check.
     */
    @Test
    public void valueOf_ValueOfTrailingCharactersException_separatorAndLetters_test() {
        assertThrows(BigDecimalUtils.ValueOfTrailingCharactersException.class, () -> {
            BigDecimalUtils.valueOf("1,0a0", Locale.US);
        });
    }

    /**
     * Indian lakh/crore grouping is not supported; see {@link BigDecimalUtils#valueOf(String, Locale)}.
     */
    @Test
    public void valueOf_ValueOfMisplacedGroupSeparatorException_lakhGrouping_test() {
        assertThrows(BigDecimalUtils.ValueOfMisplacedGroupSeparatorException.class, () -> {
            BigDecimalUtils.valueOf("1,00,000", EN_IN);
        });
    }

    /**
     * ar-KW currency output starts the number with an invisible RIGHT-TO-LEFT MARK (U+200F); the number copied from it
     * parses to the value that was written, rather than being rejected for a character the user cannot see.
     */
    @Test
    public void valueOf_directionMarks_copiedFromRtlOutput_test() {
        final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(AR_KW);
        currencyFormat.setCurrency(Currency.getInstance("KWD"));
        final String formatted = currencyFormat.format(new BigDecimal("1234.5"));
        final String copiedNumber = formatted.split("[\\s\u00A0]", 2)[0];
        MatcherAssert.assertThat(copiedNumber.charAt(0), equalTo('\u200F'));
        MatcherAssert.assertThat(BigDecimalUtils.valueOf(copiedNumber, AR_KW), equalTo(new BigDecimal("1234.500")));
    }

    /**
     * Direction marks at either end, and whitespace outside them, are removed.
     */
    @Test
    public void valueOf_directionMarks_bothEnds_test() {
        MatcherAssert.assertThat(
                BigDecimalUtils.valueOf(" \u200F\u0661\u066B\u0662\u200F ", AR_KW),
                equalTo(new BigDecimal("1.2")));
        MatcherAssert.assertThat(
                BigDecimalUtils.valueOf("\u200E12.5\u061C", Locale.US),
                equalTo(new BigDecimal("12.5")));
    }

    /**
     * A leading mark that belongs to the locale's negative sign stays: ar-KW's sign is ARABIC LETTER MARK (U+061C) and
     * HYPHEN-MINUS.
     */
    @Test
    public void valueOf_directionMarks_partOfSign_arKw_test() {
        MatcherAssert.assertThat(BigDecimalUtils.valueOf("\u061C-\u0661", AR_KW), equalTo(new BigDecimal("-1")));
    }

    /**
     * ur-IN puts a LEFT-TO-RIGHT MARK (U+200E) on both sides of its minus sign; its own formatted negatives still
     * parse.
     */
    @Test
    public void valueOf_directionMarks_partOfSign_urIn_test() {
        final String formatted = NumberFormat.getInstance(UR_IN).format(-1000.5);
        MatcherAssert.assertThat(BigDecimalUtils.valueOf(formatted, UR_IN), equalTo(new BigDecimal("-1000.5")));
    }

    /**
     * A string of nothing but direction marks is not a number.
     */
    @Test
    public void valueOf_directionMarks_only_ValueOfNotParseableException_test() {
        assertThrows(BigDecimalUtils.ValueOfNotParseableException.class, () -> {
            BigDecimalUtils.valueOf("\u200F\u200E", AR_KW);
        });
    }

    /**
     * An Arabic-Indic one followed by an ASCII two is rejected; {@code DecimalFormat} alone parses it as 12.3.
     */
    @Test
    public void valueOf_ValueOfMixedDigitsException_test() {
        final BigDecimalUtils.ValueOfMixedDigitsException exception = assertThrows(
                BigDecimalUtils.ValueOfMixedDigitsException.class, () -> {
                    BigDecimalUtils.valueOf("\u06612\u066B\u0663", AR_KW);
                });
        MatcherAssert.assertThat(exception.getMessage(), containsString("['0' (U+0030), '\u0660' (U+0660)]"));
    }

    /**
     * One digit set other than the locale's own is accepted, as {@link DecimalFormat} accepts it: Arabic-Indic
     * digits with en-US separators.
     */
    @Test
    public void valueOf_otherDigitSet_enUs_test() {
        MatcherAssert.assertThat(
                BigDecimalUtils.valueOf("\u0661,\u0662\u0663\u0664.\u0665", Locale.US),
                equalTo(new BigDecimal("1234.5")));
    }

    /**
     * ar-KW writes {@code "١٫٥"}, so {@code "1.5"} is rejected; the message names the decimal separator it expects.
     */
    @Test
    public void valueOf_ValueOfTrailingCharactersException_namesLocaleSymbols_test() {
        final BigDecimalUtils.ValueOfTrailingCharactersException exception = assertThrows(
                BigDecimalUtils.ValueOfTrailingCharactersException.class, () -> {
                    BigDecimalUtils.valueOf("1.5", AR_KW);
                });
        MatcherAssert.assertThat(exception.getMessage(), containsString(
                "decimal separator of the locale => '\u066B' (U+066B)"));
        MatcherAssert.assertThat(exception.getMessage(), containsString(
                "digit group separator of the locale => '\u066C' (U+066C)"));
        MatcherAssert.assertThat(exception.getMessage(), containsString(
                "zero digit of the locale => '\u0660' (U+0660)"));
    }

    /**
     * The not-parseable message names the locale's symbols too, here en-US's.
     */
    @Test
    public void valueOf_ValueOfNotParseableException_namesLocaleSymbols_test() {
        final BigDecimalUtils.ValueOfNotParseableException exception = assertThrows(
                BigDecimalUtils.ValueOfNotParseableException.class, () -> {
                    BigDecimalUtils.valueOf("abc", Locale.US);
                });
        MatcherAssert.assertThat(
                exception.getMessage(),
                containsString("decimal separator of the locale => '.' (U+002E)"));
    }
}
