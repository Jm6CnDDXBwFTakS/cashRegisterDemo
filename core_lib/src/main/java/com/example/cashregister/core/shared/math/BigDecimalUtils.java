package com.example.cashregister.core.shared.math;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.TextStringBuilder;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.ParsePosition;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Strict, locale-aware parsing of amounts as users type them, e.g. {@code "1.234,56"} in de-DE is 1234.56, while
 * {@code "12abc"} is rejected rather than read as 12; see {@link #valueOf(String, Locale)}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BigDecimalUtils {
    /**
     * The space characters accepted as digit group separators in every locale, following the SI / ISO 80000 convention
     * of grouping digits with a space: SPACE (U+0020), NO-BREAK SPACE (U+00A0), and NARROW NO-BREAK SPACE (U+202F). No
     * locale uses a space as its decimal separator, so a space is never ambiguous; e.g. {@code "1 000.50"} for en-US
     * and {@code "1 000,50"} for de-DE. The no-break spaces are included because the JDK formats numbers with them,
     * e.g. sv-SE groups with U+00A0 and fr-FR with U+202F, so text copied from formatted output parses.
     */
    static final String SPACE_GROUP_SEPARATORS = "\u0020\u00A0\u202F";
    /**
     * The number of digits in each group (after the first) when grouping with {@link #SPACE_GROUP_SEPARATORS}.
     */
    static final int SPACE_GROUP_SIZE = 3;
    /**
     * The longest string {@link #valueOf(String, Locale)} will try to parse, surrounding whitespace included.
     * <p>
     * Why: parsing time and the size of the error messages, which quote the input, grow with the length of the string.
     * One 1,000,000-digit number would take the desktop demo about 13 seconds to parse, only for it to be rejected
     * later as too large. No useful amount needs anywhere near 100 characters: even
     * {@code "999,999,999,999,999,999,999,999,999,999.99"} is 42.
     */
    public static final int MAX_STRING_LENGTH = 100;
    /**
     * How many characters of a too-long string {@link #valueOf(String, Locale)} quotes in its error message, so the
     * message stays short however long the input is.
     */
    static final int TOO_LONG_PREFIX_LENGTH = 20;
    /**
     * The invisible bidirectional formatting marks removed from the ends of a number: LEFT-TO-RIGHT MARK (U+200E),
     * RIGHT-TO-LEFT MARK (U+200F), and ARABIC LETTER MARK (U+061C).
     * <p>
     * Why: the JDK writes them around numbers in right-to-left locales, e.g. an ar-KW currency value starts with
     * U+200F ({@code "\u200F١٫٢٣٤ د.ك.\u200F"}), so a number copied from the output carries one that cannot be
     * seen; without this, it would look the same as typed input but be rejected. See
     * {@link #stripDirectionMarks(String)} for which marks are kept because they belong to a sign.
     */
    static final String DIRECTION_MARKS = "\u200E\u200F\u061C";

    /**
     * Strictly parses the provided {@link String} into a {@link BigDecimal}, using the provided {@link Locale}.
     * <p>
     * {@link DecimalFormat#parse(String)} on its own is lenient: it stops at the first character it cannot read and
     * returns whatever it parsed so far, so {@code "12abc"} would silently become 12. It also returns a {@link Double}
     * for NaN and infinity, not a {@link BigDecimal}. This method only accepts input that is entirely a
     * finite number:
     * <ul>
     *   <li>The string must be at most {@link #MAX_STRING_LENGTH} characters long, checked before anything else.</li>
     *   <li>Surrounding whitespace is trimmed ({@link String#strip()}), and so are the invisible
     *   {@link #DIRECTION_MARKS} that right-to-left output puts around numbers, e.g. ar-KW {@code "\u200F١٫٢"}; marks
     *   that are part of the locale's sign stay, see {@link #stripDirectionMarks(String)}.</li>
     *   <li>All digits must be from one digit set, e.g. {@code "١٢"} (Arabic-Indic) or {@code "12"}, but not
     *   {@code "١2"}. Like {@link DecimalFormat}, any one decimal digit set is accepted in any locale, e.g.
     *   {@code "١.٥"} for en-US is 1.5.</li>
     *   <li>The locale's decimal separator is used, e.g. {@code "12.34"} for en-US and {@code "12,34"} for de-DE.</li>
     *   <li>Digit group (thousands) separators are optional. A number may use either the locale's own grouping
     *   separator, with the locale's group size (e.g. {@code ","} in groups of 3 for en-US, {@code "."} for de-DE,
     *   {@code "’"} for de-CH), or one of the {@link #SPACE_GROUP_SEPARATORS} in groups of {@link #SPACE_GROUP_SIZE};
     *   but only one separator character per number. Separators must be well placed: a first group of 1 to group-size
     *   digits, then groups of exactly group-size digits, one separator between groups, and none in the sign or after
     *   the decimal separator. E.g. for en-US {@code "1,234,567.89"} and {@code "1 234 567.89"} are accepted, while
     *   {@code "1,2,3"}, {@code "12,34"}, {@code "1  000"}, and {@code "1,000 000"} are rejected; for de-DE
     *   {@code "2.12"} is rejected (DecimalFormat alone reads it as 212). Indian lakh grouping, e.g.
     *   {@code "1,00,000"}, is not supported, since {@link DecimalFormat} has a single group size (3, for the Indian
     *   locales too).</li>
     *   <li>Exponent notation is not accepted, e.g. {@code "1E5"}.</li>
     *   <li>The whole trimmed string must be consumed by the parse, e.g. {@code "12abc"} and {@code "12.34.56"} are
     *   rejected.</li>
     *   <li>The result must be finite, e.g. {@code "NaN"} and {@code "∞"} are rejected.</li>
     * </ul>
     * A sign is parsed as the locale defines it, so {@code "-5"} gives -5; whether a negative value is acceptable is
     * left to the caller.
     *
     * @param bigDecimalString The amount as typed, e.g. {@code "1,234.56"}.
     * @param locale The locale to read it in, e.g. en-US.
     *
     * @return The parsed {@link BigDecimal} value.
     *
     * @throws ValueOfNullStringException When {@code bigDecimalString} is null.
     * @throws ValueOfNullLocaleException When {@code locale} is null.
     * @throws ValueOfTooLongException When the string is longer than {@link #MAX_STRING_LENGTH} characters.
     * @throws ValueOfExponentNotAllowedException When the string contains exponent notation: a digit, the locale's
     * exponent separator, an optional sign, and a digit, e.g. {@code 1E5}.
     * @throws ValueOfMixedDigitsException When the digits are from more than one digit set.
     * @throws ValueOfMixedGroupSeparatorException When more than one kind of group separator is used.
     * @throws ValueOfMisplacedGroupSeparatorException When a group separator is not well placed.
     * @throws ValueOfNotParseableException When no number can be parsed at the start of the string; the message names
     * the locale's decimal separator, group separator and zero digit.
     * @throws ValueOfTrailingCharactersException When characters remain after the parsed number; the message names the
     * locale's decimal separator, group separator and zero digit, e.g. for {@code "1.5"} in ar-KW, which writes
     * {@code "١٫٥"}.
     * @throws ValueOfNotFiniteException When the parsed value is NaN or infinite.
     */
    public static BigDecimal valueOf(final String bigDecimalString, final Locale locale) {
        if (bigDecimalString == null) {
            throw new ValueOfNullStringException();
        }
        if (locale == null) {
            throw new ValueOfNullLocaleException();
        }
        checkLength(bigDecimalString);

        final ParseInput input = new ParseInput(bigDecimalString, locale);
        final String trimmed = stripDirectionMarks(bigDecimalString.strip());
        final DecimalFormat decimalFormat = (DecimalFormat) DecimalFormat.getInstance(locale);
        decimalFormat.setParseBigDecimal(true);
        decimalFormat.setGroupingUsed(false);
        final DecimalFormatSymbols symbols = decimalFormat.getDecimalFormatSymbols();

        checkNoExponent(trimmed, symbols, input);
        checkOneDigitSet(trimmed, input);
        final String ungrouped = removeGroupSeparators(trimmed, input, decimalFormat);
        final Number number = parseWhole(ungrouped, decimalFormat, input);
        return checkFinite(number, input);
    }

    /**
     * Checks the length first, before any other work, so a huge string costs no parsing time; see
     * {@link #MAX_STRING_LENGTH}.
     *
     * @param bigDecimalString The string as given.
     *
     * @throws ValueOfTooLongException When the string is longer than {@link #MAX_STRING_LENGTH} characters; the message
     * quotes only its first {@link #TOO_LONG_PREFIX_LENGTH} characters.
     */
    private static void checkLength(final String bigDecimalString) {
        if (bigDecimalString.length() > MAX_STRING_LENGTH) {
            /* quote only the start: the whole string may be megabytes long */
            final String prefix = bigDecimalString.substring(0, TOO_LONG_PREFIX_LENGTH);
            final String message = new TextStringBuilder()
                    .appendln("the string is too long to be a number")
                    .append(" length => ").appendln(bigDecimalString.length())
                    .append(" maximum length => ").appendln(MAX_STRING_LENGTH)
                    .append(" starts with => ").appendln(prefix)
                    .get();
            throw new ValueOfTooLongException(message);
        }
    }

    /**
     * Checks that the string does not use exponent notation, which {@link DecimalFormat} would otherwise read, e.g.
     * {@code "1E5"} as 100000; see {@link #containsExponent(String, DecimalFormatSymbols)} for what counts.
     *
     * @param trimmed The trimmed string.
     * @param symbols The locale's symbols.
     * @param input The original string and locale, for messages.
     *
     * @throws ValueOfExponentNotAllowedException When the string contains exponent notation.
     */
    private static void checkNoExponent(
            final String trimmed,
            final DecimalFormatSymbols symbols,
            final ParseInput input) {
        if (containsExponent(trimmed, symbols)) {
            final String message = input
                    .message("exponent notation is not allowed")
                    .get();
            throw new ValueOfExponentNotAllowedException(message);
        }
    }

    /**
     * Parses the ungrouped string, and checks the parse used all of it, since {@link DecimalFormat#parse(String,
     * ParsePosition)} stops at the first character it cannot read; e.g. {@code "12abc"} would otherwise give 12.
     *
     * @param ungrouped The trimmed string without group separators.
     * @param decimalFormat The locale's format, set to parse a {@link BigDecimal} without grouping.
     * @param input The original string and locale, for messages.
     *
     * @return The parsed number: a {@link BigDecimal}, or a {@link Double} for NaN and infinity.
     *
     * @throws ValueOfNotParseableException When no number can be parsed at the start of the string.
     * @throws ValueOfTrailingCharactersException When characters remain after the parsed number.
     */
    private static Number parseWhole(
            final String ungrouped,
            final DecimalFormat decimalFormat,
            final ParseInput input) {
        final DecimalFormatSymbols symbols = decimalFormat.getDecimalFormatSymbols();
        final ParsePosition parsePosition = new ParsePosition(0);
        final Number number = decimalFormat.parse(ungrouped, parsePosition);
        if (number == null) {
            final String message = input
                    .message("could not parse a number from the start of the string")
                    .append(describeSymbols(symbols))
                    .get();
            throw new ValueOfNotParseableException(message);
        }
        if (parsePosition.getIndex() != ungrouped.length()) {
            final String message = input
                    .message("unexpected characters after the number")
                    .append(" unexpected characters => ").appendln(ungrouped.substring(parsePosition.getIndex()))
                    .append(describeSymbols(symbols))
                    .get();
            throw new ValueOfTrailingCharactersException(message);
        }
        return number;
    }

    /**
     * Checks that the parsed number is finite: {@link DecimalFormat} gives a {@link Double}, not a {@link BigDecimal},
     * for NaN and infinity, e.g. {@code "∞"}.
     *
     * @param number The parsed number.
     * @param input The original string and locale, for messages.
     *
     * @return The number, as a {@link BigDecimal}.
     *
     * @throws ValueOfNotFiniteException When the number is NaN or infinite.
     */
    private static BigDecimal checkFinite(final Number number, final ParseInput input) {
        if (number instanceof final BigDecimal bigDecimal) {
            return bigDecimal;
        }
        final String message = input
                .message("the value must be finite (not NaN or infinity)")
                .get();
        throw new ValueOfNotFiniteException(message);
    }

    /**
     * Removes the {@link #DIRECTION_MARKS} from the ends of a trimmed string, then trims it again.
     * <p>
     * Trailing marks are always removed. Leading marks are removed only when a digit follows them: many locales start
     * their negative sign with a mark, e.g. fa-IR {@code "\u200E\u2212"}, ar-KW {@code "\u061C-"}, ur-IN
     * {@code "\u200E-\u200E"}, and the parse needs it to read the sign; no JDK locale puts a mark in a suffix.
     * <p>
     * Example: {@code "\u200F١٫٢\u200F"} becomes {@code "١٫٢"}, while {@code "\u061C-١"} stays as it is.
     *
     * @param string The trimmed string.
     *
     * @return The string without the marks at its ends that are not part of a sign.
     */
    private static String stripDirectionMarks(final String string) {
        int start = 0;
        while (start < string.length() && DIRECTION_MARKS.indexOf(string.charAt(start)) >= 0) {
            start++;
        }
        final boolean digitFollows = start < string.length() && Character.isDigit(string.charAt(start));
        final int from = digitFollows
                ? start
                : 0;
        int end = string.length();
        while (end > from && DIRECTION_MARKS.indexOf(string.charAt(end - 1)) >= 0) {
            end--;
        }
        return string.substring(from, end).strip();
    }

    /**
     * Checks that all digits of a string are from one decimal digit set, i.e. share the same zero digit.
     * <p>
     * Why: {@link DecimalFormat} reads each digit on its own, so {@code "١2"} (an Arabic-Indic one, then an ASCII two)
     * would parse as 12, although no locale writes numbers that way; it is more likely a typing mistake.
     *
     * @param text The trimmed string.
     * @param input The original string and locale, for messages.
     *
     * @throws ValueOfMixedDigitsException When the digits are from more than one digit set.
     */
    private static void checkOneDigitSet(final String text, final ParseInput input) {
        final Set<Integer> zeroDigits = new TreeSet<>();
        for (final int codePoint : text.codePoints().toArray()) {
            if (Character.isDigit(codePoint)) {
                /* e.g. '٣' (U+0663) has the value 3, so its set's zero is U+0660 */
                zeroDigits.add(codePoint - Character.digit(codePoint, 10));
            }
        }
        if (zeroDigits.size() > 1) {
            final List<String> zeroDigitNames = zeroDigits
                    .stream()
                    .map(BigDecimalUtils::describe)
                    .toList()
                    ;
            final String message = input
                    .message("all digits of a number must be from the same digit set")
                    .append(" zero digits of the sets used => ").appendln(zeroDigitNames)
                    .get();
            throw new ValueOfMixedDigitsException(message);
        }
    }

    /**
     * Describes the locale's number symbols for error messages, so that a rejected number shows what the locale
     * expects; e.g. for ar-KW:
     * <pre>
     *  decimal separator of the locale => '٫' (U+066B)
     *  digit group separator of the locale => '٬' (U+066C)
     *  zero digit of the locale => '٠' (U+0660)
     * </pre>
     * The code points are given because several of these characters look alike or cannot be seen.
     *
     * @param symbols The locale's symbols.
     *
     * @return The lines, each ending with a line separator.
     */
    private static String describeSymbols(final DecimalFormatSymbols symbols) {
        return new TextStringBuilder()
                .append(" decimal separator of the locale => ").appendln(describe(symbols.getDecimalSeparator()))
                .append(" digit group separator of the locale => ").appendln(describe(symbols.getGroupingSeparator()))
                .append(" zero digit of the locale => ").appendln(describe(symbols.getZeroDigit()))
                .get();
    }

    /**
     * Describes a character with its code point, e.g. {@code "'٫' (U+066B)"}.
     *
     * @param codePoint The character.
     *
     * @return The description.
     */
    private static String describe(final int codePoint) {
        return String.format("'%s' (U+%04X)", Character.toString(codePoint), codePoint);
    }

    /**
     * Validates and removes digit group separators, so that the number can be parsed with grouping turned off.
     * <p>
     * The separator check only looks at where separators are, not at the digits themselves, so locales with their own
     * digits work too (e.g. ar-EG {@code "١٬٢٣٤"}); anything that is not a valid digit is rejected by the parse that
     * follows.
     * <p>
     * Example (en-US): {@code "-1,234,567.89"} becomes {@code "-1234567.89"}.
     *
     * @param text The trimmed string.
     * @param input The original string and locale, for messages.
     * @param decimalFormat The locale's format, for its symbols and group size.
     *
     * @return The string without group separators; unchanged if it has none.
     *
     * @throws ValueOfMixedGroupSeparatorException When more than one kind of group separator is used.
     * @throws ValueOfMisplacedGroupSeparatorException When a group separator is not well placed.
     */
    private static String removeGroupSeparators(
            final String text,
            final ParseInput input,
            final DecimalFormat decimalFormat) {
        final DecimalFormatSymbols symbols = decimalFormat.getDecimalFormatSymbols();
        final char localeSeparator = symbols.getGroupingSeparator();
        final Optional<Character> usedSeparator = findGroupSeparator(text, input, localeSeparator);
        if (usedSeparator.isEmpty()) {
            return text;
        }
        final char separator = usedSeparator.get();
        final int groupSize = separator == localeSeparator
                ? decimalFormat.getGroupingSize()
                : SPACE_GROUP_SIZE;

        final NumberParts parts = splitNumber(text, symbols.getDecimalSeparator());
        if (! looksLikeGroupedNumber(parts.sign(), parts.digits(), separator)) {
            /* not a number with misplaced separators, but not a number at all; let the parse report it */
            return text;
        }
        checkGroupPlacement(parts, separator, groupSize, input);
        final String ungroupedDigits = StringUtils.remove(parts.digits(), separator);
        return parts.sign() + ungroupedDigits + parts.fraction();
    }

    /**
     * Finds the one kind of digit group separator a string uses: the locale's own, or one of the
     * {@link #SPACE_GROUP_SEPARATORS}. Mixing two kinds is rejected, as no locale writes numbers that way; e.g. for
     * en-US {@code "1,234 567"} uses both a comma and a space.
     *
     * @param text The trimmed string.
     * @param input The original string and locale, for messages.
     * @param localeSeparator The locale's own group separator.
     *
     * @return The separator used; empty if the string has none.
     *
     * @throws ValueOfMixedGroupSeparatorException When more than one kind of group separator is used.
     */
    private static Optional<Character> findGroupSeparator(
            final String text,
            final ParseInput input,
            final char localeSeparator) {
        final String allSeparators = SPACE_GROUP_SEPARATORS + localeSeparator;
        final Set<Character> usedSeparators = new TreeSet<>();
        for (final char character : text.toCharArray()) {
            if (allSeparators.indexOf(character) >= 0) {
                usedSeparators.add(character);
            }
        }
        if (usedSeparators.size() > 1) {
            final String message = input
                    .message("only one kind of digit group separator may be used in a number")
                    .get();
            throw new ValueOfMixedGroupSeparatorException(message);
        }
        return usedSeparators
                .stream()
                .findFirst()
                ;
    }

    /**
     * Splits a trimmed number into its sign, integer digits and fraction, so the group separators can be checked
     * where they belong; e.g. en-US {@code "-1,234.5"} gives sign {@code "-"}, digits {@code "1,234"} and fraction
     * {@code ".5"}.
     *
     * @param text The trimmed string.
     * @param decimalSeparator The locale's decimal separator.
     *
     * @return The parts; joined again, they give {@code text} back.
     */
    private static NumberParts splitNumber(final String text, final char decimalSeparator) {
        final int decimalIndex = text.indexOf(decimalSeparator);
        final String integerPart = decimalIndex < 0
                ? text
                : text.substring(0, decimalIndex);
        final String fraction = decimalIndex < 0
                ? StringUtils.EMPTY
                : text.substring(decimalIndex);

        int firstDigitIndex = 0;
        while (firstDigitIndex < integerPart.length() && ! Character.isDigit(integerPart.charAt(firstDigitIndex))) {
            firstDigitIndex++;
        }
        final String sign = integerPart.substring(0, firstDigitIndex);
        final String digits = integerPart.substring(firstDigitIndex);
        return new NumberParts(sign, digits, fraction);
    }

    /**
     * Checks that the group separators are well placed: none in the sign or the fraction, at most {@code groupSize}
     * digits before the first separator, and exactly {@code groupSize} digits after each; e.g. for en-US
     * {@code "1,234"} is well placed, but {@code "12,34"} and {@code "1,234.5,6"} are not.
     *
     * @param parts The number, split by {@link #splitNumber(String, char)}.
     * @param separator The separator in use.
     * @param groupSize The number of digits in each group after the first.
     * @param input The original string and locale, for messages.
     *
     * @throws ValueOfMisplacedGroupSeparatorException When a group separator is not well placed.
     */
    private static void checkGroupPlacement(
            final NumberParts parts,
            final char separator,
            final int groupSize,
            final ParseInput input) {
        final List<String> groups = Arrays.asList(StringUtils.splitPreserveAllTokens(parts.digits(), separator));
        boolean wellPlaced = parts.sign().indexOf(separator) < 0 && parts.fraction().indexOf(separator) < 0;
        for (int i = 0; wellPlaced && i < groups.size(); i++) {
            final int length = groups.get(i).length();
            /* the first group starts at the first digit, so it is never empty */
            wellPlaced = i == 0
                    ? length <= groupSize
                    : length == groupSize;
        }
        if (! wellPlaced) {
            final String message = input
                    .message("digit group separator is not well placed")
                    .append(" separator => ").appendln(String.format("U+%04X", (int) separator))
                    .append(" group size => ").appendln(groupSize)
                    .get();
            throw new ValueOfMisplacedGroupSeparatorException(message);
        }
    }

    /**
     * Checks that the integer part of a string is shaped like a grouped number, so that a misplaced separator can be
     * reported as such: the part before the first digit (the sign) has no letters, and the rest contains only digits
     * and separators. E.g. {@code "-1,000"} and {@code "1,0,0"} are shaped like grouped numbers, but
     * {@code "the value"} and {@code "1,0a0"} are not.
     * <p>
     * The sign is not checked further, because locales write it differently: e.g. sv-SE uses MINUS SIGN (U+2212), and
     * fa-IR and he-IL put a LEFT-TO-RIGHT MARK (U+200E) before it. The parse that follows accepts only the locale's
     * own sign.
     *
     * @param signPart The characters before the first digit.
     * @param digitsPart The rest of the integer part, from the first digit.
     * @param separator The separator in use.
     *
     * @return {@code true}, if the integer part is shaped like a grouped number; otherwise, {@code false}.
     */
    private static boolean looksLikeGroupedNumber(
            final String signPart,
            final String digitsPart,
            final char separator) {
        for (final char character : signPart.toCharArray()) {
            if (Character.isLetter(character)) {
                return false;
            }
        }
        for (final char character : digitsPart.toCharArray()) {
            if (character != separator && ! Character.isDigit(character)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Checks for exponent notation: a digit, the locale's exponent separator (in either case), an optional sign, and a
     * digit. Requiring digits on both sides keeps ordinary text from matching; e.g. {@code "1E5"}, {@code "1e-5"} and
     * {@code "2E+3"} match for en-US, but the "e" in {@code "abc def"} does not.
     *
     * @param string The string to check.
     * @param symbols The locale's symbols, for the exponent separator and minus sign.
     *
     * @return {@code true}, if the string contains exponent notation; otherwise, {@code false}.
     */
    private static boolean containsExponent(final String string, final DecimalFormatSymbols symbols) {
        final String localeMinusSign = String.valueOf(symbols.getMinusSign());
        final String optionalSign = "(?:"
                + Pattern.quote("+") + "|"
                + Pattern.quote("-") + "|"
                + Pattern.quote(localeMinusSign)
                + ")?";
        final String regex = "\\p{Nd}" + Pattern.quote(symbols.getExponentSeparator()) + optionalSign + "\\p{Nd}";
        final Pattern exponentPattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        final Matcher matcher = exponentPattern.matcher(string);
        return matcher.find();
    }

    /**
     * A trimmed number split by {@link #splitNumber(String, char)}.
     *
     * @param sign The characters before the first digit of the integer part, e.g. a minus sign; may be empty.
     * @param digits The rest of the integer part, from its first digit, group separators included.
     * @param fraction The decimal separator and everything after it; empty if there is none.
     */
    private record NumberParts(String sign, String digits, String fraction) {
    }

    /**
     * The string and locale {@link #valueOf(String, Locale)} was given, which every parse failure message quotes; one
     * value, so each check takes one parameter for them, not two.
     *
     * @param originalText The string as given, before trimming, e.g. {@code " 12abc"}.
     * @param locale The locale it is read in.
     */
    private record ParseInput(String originalText, Locale locale) {
        /**
         * Starts a failure message: the headline, then the string and the locale, one per line; the caller may append
         * more lines, then calls {@link TextStringBuilder#get()}. Example:
         * <pre>
         * unexpected characters after the number
         *  bigDecimalString =&gt; 12abc
         *  locale =&gt; en_US
         * </pre>
         *
         * @param headline What is wrong.
         *
         * @return The message so far.
         */
        TextStringBuilder message(final String headline) {
            return new TextStringBuilder()
                    .appendln(headline)
                    .append(" bigDecimalString => ").appendln(this.originalText)
                    .append(" locale => ").appendln(this.locale)
                    ;
        }
    }

    /**
     * The base of the parse failures of {@link #valueOf(String, Locale)}: a string that is not a valid number. Catch it
     * to handle any of them; each subclass names the rule the input broke. Invalid input, unlike the {@code null}
     * checks, which extend {@link CashRegisterExceptionBase} directly.
     */
    public abstract static class ValueOfException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ValueOfException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when the string is {@code null}.
     */
    public static final class ValueOfNullStringException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private ValueOfNullStringException() {
            super("bigDecimalString must not be null");
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when the locale is {@code null}.
     */
    public static final class ValueOfNullLocaleException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private ValueOfNullLocaleException() {
            super("locale must not be null");
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when the string is longer than {@link #MAX_STRING_LENGTH} characters.
     */
    public static final class ValueOfTooLongException extends ValueOfException {
        private static final long serialVersionUID = 1L;

        private ValueOfTooLongException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when the string uses exponent notation, e.g. {@code "1E5"}.
     */
    public static final class ValueOfExponentNotAllowedException extends ValueOfException {
        private static final long serialVersionUID = 1L;

        private ValueOfExponentNotAllowedException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when the digits are from more than one digit set, e.g. {@code "١2"}.
     */
    public static final class ValueOfMixedDigitsException extends ValueOfException {
        private static final long serialVersionUID = 1L;

        private ValueOfMixedDigitsException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when more than one kind of group separator is used, e.g.
     * {@code "1,234 567"} for en-US.
     */
    public static final class ValueOfMixedGroupSeparatorException extends ValueOfException {
        private static final long serialVersionUID = 1L;

        private ValueOfMixedGroupSeparatorException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when a group separator is not well placed, e.g. {@code "12,34"} for
     * en-US.
     */
    public static final class ValueOfMisplacedGroupSeparatorException extends ValueOfException {
        private static final long serialVersionUID = 1L;

        private ValueOfMisplacedGroupSeparatorException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when no number can be read at the start of the string, e.g.
     * {@code "abc"}.
     */
    public static final class ValueOfNotParseableException extends ValueOfException {
        private static final long serialVersionUID = 1L;

        private ValueOfNotParseableException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when characters remain after the number, e.g. {@code "12abc"}.
     */
    public static final class ValueOfTrailingCharactersException extends ValueOfException {
        private static final long serialVersionUID = 1L;

        private ValueOfTrailingCharactersException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #valueOf(String, Locale)} when the value is NaN or infinite, e.g. {@code "∞"}.
     */
    public static final class ValueOfNotFiniteException extends ValueOfException {
        private static final long serialVersionUID = 1L;

        private ValueOfNotFiniteException(final String message) {
            super(message);
        }
    }
}
