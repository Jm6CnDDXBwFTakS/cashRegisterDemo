package com.example.cashregister.app.desktop;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.FilesWrapper;
import com.example.cashregister.tango.TangoProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.swing.JFrame;
import javax.swing.JScrollPane;
import java.math.BigInteger;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

/**
 * Creates the window for a Tango input file: the configuration, the input file, the change output and error summary,
 * and the error details, one pane each, so a summary line's id can be looked up in the error details below it.
 */
@Component(TangoOutputFrameCreator.QUALIFIER)
final class TangoOutputFrameCreator extends OutputFrameCreatorBase {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.desktop.TangoOutputFrameCreator";

    /**
     * The settings of this Spring context: the currency and locales the configuration pane shows.
     */
    private final CashRegisterProperties cashRegisterProperties;

    /**
     * The Tango settings: the random change divisor the configuration pane shows.
     */
    private final TangoProperties tangoProperties;

    /**
     * Autowired constructor.
     *
     * @param filesWrapper See {@link FilesWrapper}.
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     * @param tangoProperties See {@link TangoProperties}.
     */
    @Autowired
    private TangoOutputFrameCreator(
            final FilesWrapper filesWrapper,
            final CashRegisterProperties cashRegisterProperties,
            final TangoProperties tangoProperties) {
        super(filesWrapper);
        this.cashRegisterProperties = cashRegisterProperties;
        this.tangoProperties = tangoProperties;
    }

    /**
     * Creates the configuration, input, output and error panes, then the frame that holds them.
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
            final java.awt.Component outputPane = this.createOutputPane(" CHANGE OUTPUT AND ERROR SUMMARY: ", args);
            final java.awt.Component errorPane = this.createErrorPane(args);
            return this.createOutputFrame(configurationPane, inputPane, outputPane, errorPane);
        }
        catch (final Exception exception) {
            throw new CreateFrameException(exception);
        }
    }

    /**
     * The configuration lines for a Tango input file, which is read with the configured settings: the currency, the
     * input locale, the output locale, and the random change divisor. Every row uses the TANGO calculator; the divisor
     * picks, inside it, fewest or random change for each row.
     *
     * @return The lines, e.g. {@code " Configured Currency: USD"}, for
     * {@link #createConfigurationInformationPane(List)}.
     */
    List<String> configurationLines() {
        final Currency currency = this.cashRegisterProperties.getCurrency();
        final Locale inputLocale = this.cashRegisterProperties.getInputLocale();
        final Locale outputLocale = this.cashRegisterProperties.getOutputLocale();
        final BigInteger randomChangeDivisor = this.tangoProperties.getRandomChangeDivisor();
        return List.of(
                " Configured Currency: " + currency,
                " Configured Input Locale: " + inputLocale.toLanguageTag(),
                " Configured Output Locale: " + outputLocale.toLanguageTag(),
                " Configured Random Change Divisor: " + randomChangeDivisor);
    }

    /**
     * Creates the error pane: the error details file's content, under its path. Only Tango input has one; each JSON
     * result holds its own exceptions.
     *
     * @param args Create frame args.
     *
     * @return The error pane.
     */
    private JScrollPane createErrorPane(final CreateOutputFrameArgs args) {
        return this.createFileContentPane(" ERROR DETAILS: ", args.getErrorFile());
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
            super("could not create the Tango output frame", throwable);
        }
    }
}
