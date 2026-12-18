package com.example.cashregister.core.calc;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Looks change calculators up by name, e.g. {@code FEWEST}, for anything that lets a user choose one: the REPL, or a
 * REST endpoint with a {@code calculator} parameter.
 * <p>
 * Why a registry: the calculators are spread over modules ({@code FEWEST}, {@code MOST} and {@code RANDOM} in
 * {@code core_lib}, {@code TANGO} in {@code tango_lib}), and {@code core_lib} cannot refer to {@code tango_lib}. So
 * instead of a fixed list, the registry takes every {@link ChangeCalculatorBase} bean Spring has created, and each
 * calculator reports its own {@link ChangeCalculatorBase#getName() name}. An application that also scans
 * {@code tango_lib} gets {@code TANGO} with no change here.
 * <p>
 * Example:
 * <pre>{@code
 * registry.getNames();      // [FEWEST, MOST, RANDOM, TANGO] in an application that includes tango_lib
 * registry.get("MOST");     // the ChangeCalculatorMost bean
 * registry.get("BOGUS");    // throws GetUnknownNameException
 * }</pre>
 * Names are matched exactly, case included.
 */
@Component(ChangeCalculatorRegistry.QUALIFIER)
public final class ChangeCalculatorRegistry {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.calc.ChangeCalculatorRegistry";

    /**
     * The calculators by name, sorted by name so {@link #getNames()} lists them in a stable order.
     */
    private final SortedMap<String, ChangeCalculatorBase> calculatorsByName;

    /**
     * Autowired constructor. Spring passes every {@link ChangeCalculatorBase} bean of the application context, so a
     * new calculator component is found without changing this class. Package-private so that tests can build a
     * registry from calculators of their own.
     *
     * @param calculators Every calculator, e.g. those named {@code FEWEST}, {@code MOST} and {@code RANDOM}.
     *
     * @throws ConstructorNullNameException When a calculator's {@link ChangeCalculatorBase#getName()} returns
     * {@code null}; a programming error, reported at startup with the calculator's class.
     * @throws ConstructorDuplicateNameException When two calculators have the same name, which would make one of them
     * impossible to choose; this stops the application at startup, rather than when a user picks that name.
     */
    @Autowired
    ChangeCalculatorRegistry(final Collection<ChangeCalculatorBase> calculators) {
        final SortedMap<String, ChangeCalculatorBase> byName = new TreeMap<>();
        for (final ChangeCalculatorBase calculator : calculators) {
            final String name = calculator.getName();
            if (name == null) {
                throw new ConstructorNullNameException(calculator);
            }
            final ChangeCalculatorBase previous = byName.put(name, calculator);
            if (previous != null) {
                throw new ConstructorDuplicateNameException(name, previous, calculator);
            }
        }
        this.calculatorsByName = Collections.unmodifiableSortedMap(byName);
    }

    /**
     * Returns the names of all the calculators, sorted.
     *
     * @return The names, unmodifiable; e.g. {@code [FEWEST, MOST, RANDOM, TANGO]}.
     */
    public List<String> getNames() {
        return List.copyOf(this.calculatorsByName.keySet());
    }

    /**
     * Returns the calculator with the given name.
     *
     * @param name The name, e.g. {@code FEWEST}; matched exactly, case included.
     *
     * @return The calculator.
     *
     * @throws GetNullNameException When the name is {@code null}; a programming error, not invalid input. A front end
     * that lets the user leave the name out handles that itself before it calls this, e.g. the REST demo uses FEWEST
     * when the {@code calculator} parameter is missing.
     * @throws GetUnknownNameException When no calculator has that name; its message lists the names there are.
     */
    public ChangeCalculatorBase get(final String name) {
        if (name == null) {
            throw new GetNullNameException(this.getNames());
        }
        final ChangeCalculatorBase calculator = this.calculatorsByName.get(name);
        if (calculator == null) {
            throw new GetUnknownNameException(name, this.getNames());
        }
        return calculator;
    }

    /**
     * Thrown by {@link ChangeCalculatorRegistry#ChangeCalculatorRegistry(Collection)} when a calculator's name is
     * {@code null}.
     */
    public static final class ConstructorNullNameException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ConstructorNullNameException(final ChangeCalculatorBase calculator) {
            super(String.format("a change calculator has no name: %s", calculator.getClass().getName()));
        }
    }

    /**
     * Thrown by {@link ChangeCalculatorRegistry#ChangeCalculatorRegistry(Collection)} when two calculators have the
     * same name.
     */
    public static final class ConstructorDuplicateNameException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ConstructorDuplicateNameException(
                final String name,
                final ChangeCalculatorBase first,
                final ChangeCalculatorBase second) {
            super(String.format(
                    "two change calculators have the name %s: %s and %s",
                    name,
                    first.getClass().getName(),
                    second.getClass().getName()));
        }
    }

    /**
     * Thrown by {@link #get(String)} when the name is {@code null}; checked explicitly, because the sorted map would
     * throw a bare {@link NullPointerException}. Not invalid input; its message still lists the names, e.g.
     * {@code no change calculator name given; available: [FEWEST, MOST, RANDOM]}.
     */
    public static final class GetNullNameException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        GetNullNameException(final List<String> names) {
            super(String.format("no change calculator name given; available: %s", names));
        }
    }

    /**
     * Thrown by {@link #get(String)} when no calculator has the name. Its message is meant for the user who typed the
     * name, e.g. {@code unknown change calculator: BOGUS; available: [FEWEST, MOST, RANDOM, TANGO]}.
     */
    public static final class GetUnknownNameException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        GetUnknownNameException(final String name, final List<String> names) {
            super(String.format("unknown change calculator: %s; available: %s", name, names));
        }
    }
}
