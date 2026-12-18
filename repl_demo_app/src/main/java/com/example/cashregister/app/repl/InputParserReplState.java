package com.example.cashregister.app.repl;

import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.input.InputParserBase;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * Turns the values entered in the REPL, the {@link ReplState}, into the {@link CalculateChangeArgs} that the calculate
 * change workflow takes: the REPL's {@link InputParserBase}, as {@code JsonInputParser} is the one for JSON input.
 */
@Component(InputParserReplState.QUALIFIER)
class InputParserReplState extends InputParserBase<ReplState> {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.repl.InputParserReplState";

    /**
     * Creates the one instance; only Spring calls it.
     */
    InputParserReplState() {
    }

    /**
     * Parses the {@link ReplState} object into a {@link CalculateChangeArgs}.
     *
     * @param replState The REPL state.
     *
     * @return One calculate change args, of the owed and tendered values.
     */
    @Override
    protected List<CalculateChangeArgs> parseImpl(final ReplState replState) {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(replState.getOwed())
                .tendered(replState.getTendered())
                .build()
                ;
        return Collections.singletonList(args);
    }
}
