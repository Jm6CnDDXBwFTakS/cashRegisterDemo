package com.example.cashregister.core.calc;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.input.CalculateChangeArgsValidator;
import com.example.cashregister.core.input.InputParserBase;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.physical.PhysicalConverterBase;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.CompoundExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The base of the change calculators: each takes validated calculate change args and gives the change as coins and
 * notes. Example: owed 4.35 USD, tendered 5.00 USD gives 0.65 USD; {@link ChangeCalculatorFewest} gives it as two
 * quarters, a dime and a nickel.
 * <p>
 * The base does the shared work: it validates each args, reports a failing row in its result instead of throwing,
 * and calculates a batch in parallel. A subclass only picks a {@link PhysicalConverterBase} in
 * {@link #calculateImpl(CalculateChangeArgs)} and names itself in {@link #getName()}; the
 * {@link ChangeCalculatorRegistry} finds every subclass that is a Spring bean, including ones in other modules, e.g.
 * the Tango calculator.
 */
public abstract class ChangeCalculatorBase {
    /**
     * Validates each args before it is calculated; see {@link CalculateChangeArgsValidator}. A field set by Spring
     * rather than a constructor parameter, so subclasses, in this module and others, need not take it and pass it on;
     * the same reason as {@link InputParserBase}'s validator.
     */
    @Autowired
    private CalculateChangeArgsValidator validator;

    /**
     * Creates the base part of a subclass; only subclasses call it.
     */
    protected ChangeCalculatorBase() {
    }

    /**
     * Calculates the change for each args, in parallel, keeping the input's order in the results.
     * <p>
     * Why parallel here only: this is the one stream in the application worth running in parallel, since it may be long
     * (up to {@link CashRegisterProperties#getMaxInputRows()} rows) and its elements are independent and costly. Other
     * streams stay sequential: most run over a handful of elements, e.g. a currency's coins and notes, and the long
     * ones, e.g. parsing the input rows or mapping the results for output, do cheap work per element, so splitting
     * them across threads would cost more than it saves.
     *
     * @param argsList The args to calculate change for.
     *
     * @return One result per args, in the same order.
     *
     * @see #calculate(CalculateChangeArgs)
     */
    public final List<CalculateChangeResult> calculate(final Collection<CalculateChangeArgs> argsList) {
        final List<CalculateChangeResult> resultList = argsList
                .parallelStream()
                .map(this::calculate)
                .collect(Collectors.toUnmodifiableList())
                ;
        return resultList;
    }

    /**
     * Calculates the change for one args, reporting a failure in the result rather than throwing it, so one bad row
     * of a batch does not stop the others. Example: a batch of 3 args where the second fails gives 3 results:
     * successful, unsuccessful, successful.
     * <ul>
     *   <li>Invalid args give an unsuccessful result holding an {@link InvalidCalculateChangeArgsException}, or an
     *   {@link InvalidCalculateChangeArgsFailureException} when none of the reasons is invalid input.</li>
     *   <li>A {@link RuntimeException} from {@link #calculateImpl(CalculateChangeArgs)} gives an unsuccessful result
     *   holding a {@link CalculateImplException}. An {@link Error} is not caught: the application cannot reasonably
     *   continue after, e.g., an {@link OutOfMemoryError}.</li>
     * </ul>
     * <p>
     * Two failures are thrown instead, since neither is a bad row (see
     * {@link CalculateChangeArgsValidator#validate(CalculateChangeArgs)}):
     * <ul>
     *   <li>A {@code null} args, a programming error: there is no row to record the reason on.</li>
     *   <li>A setting the validator cannot read, e.g. a max tendered units setting that is not a whole number, or an
     *   output locale that is not a language tag when a tendered value is above the limit. That is a broken
     *   configuration, so it stops the whole batch. In a workflow it is met earlier, while the parser validates the
     *   args. The same bad setting met by a representation check is recorded on the row instead, as a
     *   {@code CheckRepresentationOwedFailureException} or {@code CheckRepresentationTenderedFailureException}. The
     *   result then wraps the row's reasons in an {@link InvalidCalculateChangeArgsFailureException}, unless another
     *   reason is invalid input (e.g. tendered below owed), which makes it an
     *   {@link InvalidCalculateChangeArgsException}.</li>
     * </ul>
     *
     * @param args The args for the calculation.
     *
     * @return The result of the calculation.
     */
    public final CalculateChangeResult calculate(final CalculateChangeArgs args) {
        this.validator.validate(args);
        if (! args.isValid()) {
            return this.invalidArgsResult(args);
        }
        try {
            return this.calculateImpl(args);
        }
        catch (final RuntimeException runtimeException) {
            final CalculateImplException exception = new CalculateImplException(runtimeException);
            final Collection<Throwable> causeList = ExceptionUtils.getThrowableList(exception);
            return CalculateChangeResult.unsuccessful(args, this.getName(), causeList);
        }
    }

    /**
     * Gives the unsuccessful result for args that failed validation: every reason, in a
     * {@link CalculateCompoundException}, as the cause of an {@link InvalidCalculateChangeArgsException} when any
     * reason is invalid input, otherwise of an {@link InvalidCalculateChangeArgsFailureException}.
     *
     * @param args The validated args, which are not valid.
     *
     * @return The unsuccessful result.
     */
    private CalculateChangeResult invalidArgsResult(final CalculateChangeArgs args) {
        final List<Throwable> inputArgsExceptionList = args.getInputArgsExceptionList();
        final CalculateCompoundException cause = new CalculateCompoundException(inputArgsExceptionList);
        /*
         * Any invalid input among the reasons makes the group invalid input; see InvalidInputExceptionBase. The
         * list also holds the causes of the representation errors (the validator adds each with its cause
         * chain); a cause is invalid input only when its wrapper already is, so they do not change the answer.
         */
        final boolean anyInvalidInput = inputArgsExceptionList
                .stream()
                .anyMatch(InvalidInputExceptionBase.class::isInstance)
                ;
        final CashRegisterExceptionBase exception = anyInvalidInput
                ? new InvalidCalculateChangeArgsException(cause)
                : new InvalidCalculateChangeArgsFailureException(cause);
        final Collection<Throwable> causeList = ExceptionUtils.getThrowableList(exception);
        return CalculateChangeResult.unsuccessful(args, this.getName(), causeList);
    }

    /**
     * Gives the change owed back: tendered minus owed, e.g. 5.00 USD - 4.35 USD = 0.65 USD.
     *
     * @param args The validated calculate change args.
     *
     * @return The difference.
     */
    protected final CurrencyValue calculateDifference(final CalculateChangeArgs args) {
        final CurrencyValue owed = args.getOwed();
        final CurrencyValue tendered = args.getTendered();
        final CurrencyValue difference = tendered.subtract(owed);
        return difference;
    }

    /**
     * Gives the change for {@code args} in the pieces {@code converter} chooses: the difference, tendered minus owed,
     * as coins and notes. Each subclass's {@link #calculateImpl(CalculateChangeArgs)} picks its converter and calls
     * this, e.g. {@code return this.calculateWith(this.physicalConverterFewest, args);}, so the calculators differ only
     * in that choice.
     *
     * @param converter Chooses the pieces, e.g. the fewest, the most or a random mix.
     * @param args The validated calculate change args.
     *
     * @return A successful result with the difference and the chosen pieces.
     */
    protected final CalculateChangeResult calculateWith(
            final PhysicalConverterBase converter,
            final CalculateChangeArgs args) {
        final CurrencyValue difference = this.calculateDifference(args);
        final SortedMultiSet<PhysicalCurrency> changeMultiSet = converter.convertToPhysicalCurrency(difference);
        final CalculateChangeResult result =
                CalculateChangeResult.successful(args, difference, this.getName(), changeMultiSet);
        return result;
    }

    /**
     * Calculates the change for valid args; usually one call to
     * {@link #calculateWith(PhysicalConverterBase, CalculateChangeArgs)}. Only called for args that passed
     * validation.
     *
     * @param args The valid calculate change args.
     *
     * @return The result of the calculation.
     */
    protected abstract CalculateChangeResult calculateImpl(final CalculateChangeArgs args);

    /**
     * The name users choose this calculator by, e.g. {@code FEWEST}: in the REPL, and in anything else that looks
     * calculators up in the {@link ChangeCalculatorRegistry}. Each calculator's name must differ from every other's;
     * the registry checks this when it is created.
     *
     * @return The name; by convention a single upper-case word.
     */
    public abstract String getName();

    /**
     * Recorded in the result by {@link #calculate(CalculateChangeArgs)} when the args are invalid and at least one
     * reason is invalid input, e.g. tendered less than owed. Its cause, a {@link CalculateCompoundException}, holds
     * every reason; for why one invalid input makes the group invalid input, see {@link InvalidInputExceptionBase}.
     */
    public static final class InvalidCalculateChangeArgsException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        InvalidCalculateChangeArgsException(final Throwable cause) {
            super("calculate change args are invalid", cause);
        }
    }

    /**
     * Recorded in the result by {@link #calculate(CalculateChangeArgs)} when the args are invalid but no reason is
     * invalid input, e.g. an output locale setting, needed for a representation error's message, that is not a language
     * tag. Not invalid input; the counterpart of {@link InvalidCalculateChangeArgsException}.
     */
    public static final class InvalidCalculateChangeArgsFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        InvalidCalculateChangeArgsFailureException(final Throwable cause) {
            super("calculate change args are invalid, for reasons that are not invalid input", cause);
        }
    }

    /**
     * Created by {@link #calculate(CalculateChangeArgs)} as the cause of an {@link InvalidCalculateChangeArgsException}
     * or an {@link InvalidCalculateChangeArgsFailureException}: every reason the args are invalid.
     */
    static final class CalculateCompoundException extends CompoundExceptionBase {
        private static final long serialVersionUID = 1L;

        CalculateCompoundException(final Collection<Throwable> throwableCollection) {
            super(throwableCollection);
        }
    }

    /**
     * Recorded in the result by {@link #calculate(CalculateChangeArgs)} when
     * {@link #calculateImpl(CalculateChangeArgs)} throws a {@link RuntimeException}, its cause. Not invalid input.
     */
    public static final class CalculateImplException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CalculateImplException(final Throwable cause) {
            super("could not calculate change for valid args", cause);
        }
    }
}
