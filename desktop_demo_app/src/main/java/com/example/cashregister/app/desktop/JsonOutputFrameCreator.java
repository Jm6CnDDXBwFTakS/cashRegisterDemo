package com.example.cashregister.app.desktop;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.FilesWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.swing.JFrame;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

/**
 * Creates the window for a JSON input file: the configuration, the input file, and the JSON output file, one pane each.
 * No error pane, since each JSON result holds its own errors.
 */
@Component(JsonOutputFrameCreator.QUALIFIER)
final class JsonOutputFrameCreator extends OutputFrameCreatorBase {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.desktop.JsonOutputFrameCreator";

    /**
     * The settings of this Spring context: the currency and input locale the configuration pane shows as fallbacks
     * for a file that does not name its own, and the output locale.
     */
    private final CashRegisterProperties cashRegisterProperties;

    /**
     * Autowired constructor.
     *
     * @param filesWrapper See {@link FilesWrapper}.
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     */
    @Autowired
    private JsonOutputFrameCreator(
            final FilesWrapper filesWrapper,
            final CashRegisterProperties cashRegisterProperties) {
        super(filesWrapper);
        this.cashRegisterProperties = cashRegisterProperties;
    }

    /**
     * Creates the configuration, input and output panes, then the frame that holds them.
     *
     * @param args Create frame args.
     *
     * @return The created frame.
     *
     * @throws CreateFrameException When creating a pane or the frame fails; that failure is the cause.
     */
    @Override
    JFrame createFrame(final CreateOutputFrameArgs args) {
        try {
            final List<String> configurationLines = this.configurationLines();
            final java.awt.Component configurationPane = this.createConfigurationInformationPane(configurationLines);
            final java.awt.Component inputPane = this.createInputPane(args);
            final java.awt.Component outputPane = this.createOutputPane(" OUTPUT: ", args);
            return this.createOutputFrame(configurationPane, inputPane, outputPane);
        }
        catch (final Exception exception) {
            throw new CreateFrameException(exception);
        }
    }

    /**
     * The configuration lines for a JSON input file. Why not the Tango lines
     * ({@link TangoOutputFrameCreator#configurationLines()}): a JSON file may name its own currency and input locale,
     * which the parser then uses instead of the configured ones, and its rows always use the FEWEST calculator, so the
     * random change divisor does not apply.
     *
     * @return The lines, e.g. {@code " Currency and Input Locale: from the input file, else USD and en-US"}, for
     * {@link #createConfigurationInformationPane(List)}.
     */
    List<String> configurationLines() {
        final Currency currency = this.cashRegisterProperties.getCurrency();
        final Locale inputLocale = this.cashRegisterProperties.getInputLocale();
        final Locale outputLocale = this.cashRegisterProperties.getOutputLocale();
        return List.of(
                " Currency and Input Locale: from the input file, else " + currency + " and "
                        + inputLocale.toLanguageTag(),
                " Configured Output Locale: " + outputLocale.toLanguageTag(),
                " Change Calculator: FEWEST");
    }

    /**
     * Thrown by {@link #createFrame(CreateOutputFrameArgs)} when creating a pane or the frame fails, e.g. when an input
     * file cannot be read; the cause is that failure.
     */
    static final class CreateFrameException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param throwable The failure creating a pane or the frame.
         */
        CreateFrameException(final Throwable throwable) {
            super("could not create the JSON output frame", throwable);
        }
    }
}
