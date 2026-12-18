package com.example.cashregister.app.repl;

import com.example.cashregister.core.calc.ChangeCalculatorBase;
import com.example.cashregister.core.calc.ChangeCalculatorRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Lists the change calculators and asks for one by name, e.g. {@code MOST}; a blank line keeps the current one, which
 * is {@code FEWEST} at first. The list comes from {@link ChangeCalculatorRegistry}, so a calculator of another library,
 * e.g. {@code TANGO}, is offered without a change here.
 */
@Component(CalculatorPrompt.QUALIFIER)
final class CalculatorPrompt extends PromptBase {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.repl.CalculatorPrompt";
    /**
     * Gives the names of the calculators to list.
     */
    private final ChangeCalculatorRegistry changeCalculatorRegistry;
    /**
     * Where the chosen calculator is stored.
     */
    private final ReplState replState;

    /**
     * Autowired constructor.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param changeCalculatorRegistry See {@link ChangeCalculatorRegistry}.
     * @param replState See {@link ReplState}.
     */
    @Autowired
    private CalculatorPrompt(
            final ReplInputOutput replInputOutput,
            final ChangeCalculatorRegistry changeCalculatorRegistry,
            final ReplState replState) {
        super(replInputOutput);
        this.changeCalculatorRegistry = changeCalculatorRegistry;
        this.replState = replState;
    }

    /**
     * Lists the calculators, asks for one, and sets it in the {@link ReplState}.
     *
     * @throws ChangeCalculatorRegistry.GetUnknownNameException When no calculator has the name entered.
     */
    @Override
    void ask() {
        final List<String> calculatorNames = this.changeCalculatorRegistry.getNames();
        this.write("Available calculators: ");
        this.writeLine(calculatorNames.toString());

        final ChangeCalculatorBase currentCalculator = this.replState.getChangeCalculator();
        final String currentName = currentCalculator.getName();
        final String promptText = String.format("Change calculator [current: %s] -> ", currentName);
        final Optional<String> input = this.prompt(promptText);
        if (input.isEmpty()) {
            return;
        }
        /* the calculators' names are upper case; e.g. " most " is taken as MOST */
        final String typed = input.get();
        final String calculatorName = typed.strip().toUpperCase(Locale.ROOT);
        this.replState.setChangeCalculator(calculatorName);
    }
}
