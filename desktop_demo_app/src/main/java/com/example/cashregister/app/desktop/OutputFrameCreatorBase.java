package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.FilesWrapper;

import javax.swing.BoxLayout;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.WindowConstants;
import java.awt.Container;
import java.awt.Frame;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.List;

/**
 * The base of the output frame creators, one per input format: {@link TangoOutputFrameCreator} and
 * {@link JsonOutputFrameCreator}. Holds the panes they share: the configuration, and one pane per file showing its
 * content under its path, e.g. {@code  INPUT: /tmp/.../good_input.txt}. What differs, e.g. the configuration lines and
 * the Tango-only error pane, lives in the subclass. Panes are created only, never shown; the caller shows the frame on
 * the Swing event dispatch thread (see
 * {@link InputFileProcessorBase#showOutputFrame(OutputFrameCreatorBase, CreateOutputFrameArgs)}).
 */
abstract class OutputFrameCreatorBase {
    /**
     * Reads the files the panes show.
     */
    private final FilesWrapper filesWrapper;

    /**
     * Creates the base part of a subclass; only subclasses call it.
     *
     * @param filesWrapper See {@link FilesWrapper}.
     */
    protected OutputFrameCreatorBase(final FilesWrapper filesWrapper) {
        this.filesWrapper = filesWrapper;
    }

    /**
     * Creates the output frame for one processed input, with a pane per file in {@code args}.
     *
     * @param args The files to show.
     *
     * @return The frame, not yet shown.
     */
    abstract JFrame createFrame(final CreateOutputFrameArgs args);

    /**
     * Creates the input pane: the input file's content, under its path.
     *
     * @param args Create frame args.
     *
     * @return The input pane.
     */
    JScrollPane createInputPane(final CreateOutputFrameArgs args) {
        return this.createFileContentPane(" INPUT: ", args.getInputFile());
    }

    /**
     * Creates the output pane from the provided args: the output file's content, under a title.
     * <p>
     * Named for the pane it returns, unlike {@link #createOutputFrame(java.awt.Component...)}, which creates the whole
     * frame.
     *
     * @param title Title of the output pane, e.g. {@code " OUTPUT: "}.
     * @param args Create output frame args.
     *
     * @return The output pane.
     */
    JScrollPane createOutputPane(final String title, final CreateOutputFrameArgs args) {
        return this.createFileContentPane(title, args.getOutputFile());
    }

    /**
     * Creates the output frame, the window that holds the given panes one above the other, one grid row each, e.g. the
     * configuration, input, output and error panes.
     *
     * @param components The panes for the frame, top to bottom, per {@link JFrame#add(java.awt.Component)}.
     *
     * @return The output frame, not yet shown.
     *
     * @throws CreateOutputFrameComponentsArrayNullException When {@code components} is {@code null}.
     */
    JFrame createOutputFrame(final java.awt.Component... components) {
        if (components == null) {
            throw new CreateOutputFrameComponentsArrayNullException();
        }
        final JFrame frame = new JFrame();
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setTitle("Cash Register Desktop Demo");
        final GridLayout gridLayout = new GridLayout(components.length, 1);
        frame.setLayout(gridLayout);
        frame.setExtendedState(Frame.MAXIMIZED_BOTH);
        for (final java.awt.Component component : components) {
            frame.add(component);
        }
        return frame;
    }

    /**
     * Creates a scroll pane with a file's content, under the title and the file's path; the input and output panes
     * are such panes, and so is a subclass's own, e.g. the Tango error pane.
     *
     * @param title Title of the scroll pane, e.g. {@code " INPUT: "}.
     * @param path The file with which to populate the scroll pane.
     *
     * @return The scroll pane.
     */
    final JScrollPane createFileContentPane(final String title, final Path path) {
        final String text = this.filesWrapper.readString(path);
        final String labelText = title + path.toString();
        final JLabel label = this.createLabel(labelText);

        final JTextArea textArea = this.createTextArea(text);

        final JPanel panel = this.createPanel();
        panel.add(label);
        panel.add(textArea);

        final BoxLayout layout = this.createBoxLayout(panel);
        panel.setLayout(layout);

        final JScrollPane scrollPane = this.createScrollPane(panel);
        return scrollPane;
    }

    /**
     * Creates the configuration information pane: one label for each line, then a warning that the files shown are
     * temporary, except an input file of the user's own, given with {@code --inputFile} or picked outside the samples
     * in the file dialog, which is kept; only the sample copies and the output files are deleted.
     *
     * @param lines The configuration lines, e.g. from {@link TangoOutputFrameCreator#configurationLines()}.
     *
     * @return The configuration information pane.
     */
    JScrollPane createConfigurationInformationPane(final List<String> lines) {
        final JPanel panel = this.createPanel();
        for (final String line : lines) {
            final JLabel label = this.createLabel(line);
            panel.add(label);
        }
        final JLabel temporaryFileDeletionWarningLabel = this.createLabel(
                " The files displayed below will be deleted when this application is closed, except an INPUT file"
                        + " of your own (not one of the samples).");
        panel.add(temporaryFileDeletionWarningLabel);

        final BoxLayout layout = this.createBoxLayout(panel);
        panel.setLayout(layout);

        final JScrollPane scrollPane = this.createScrollPane(panel);
        return scrollPane;
    }

    /**
     * Creates a label with its text on the left, so the lines of a pane line up.
     *
     * @param text The text of the label, per {@link JLabel#JLabel(String)}.
     *
     * @return The label.
     */
    private JLabel createLabel(final String text) {
        final JLabel label = new JLabel(text);
        label.setHorizontalAlignment(SwingConstants.LEFT);
        return label;
    }

    /**
     * Creates a panel aligned to the left, to hold the lines of one pane.
     *
     * @return The panel.
     */
    private JPanel createPanel() {
        final JPanel panel = new JPanel();
        panel.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
        return panel;
    }

    /**
     * Creates a box layout that stacks the target's components from top to bottom, one per line.
     *
     * @param target The target for the box layout, per {@link BoxLayout#BoxLayout(Container, int)}.
     *
     * @return The box layout.
     */
    private BoxLayout createBoxLayout(final Container target) {
        final BoxLayout layout = new BoxLayout(target, BoxLayout.PAGE_AXIS);
        return layout;
    }

    /**
     * Creates a scroll pane aligned to the left, so a pane longer than its space in the frame can be scrolled.
     *
     * @param view The view for the scroll pane, per {@link JScrollPane#JScrollPane(java.awt.Component)}.
     *
     * @return The scroll pane.
     */
    private JScrollPane createScrollPane(final Container view) {
        final JScrollPane scrollPane = new JScrollPane(view);
        scrollPane.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
        return scrollPane;
    }

    /**
     * Creates a read-only text area aligned to the left, for a file's content: the frame only shows the file.
     *
     * @param text The text for the text area, per {@link JTextArea#JTextArea(String)}.
     *
     * @return The text area.
     */
    private JTextArea createTextArea(final String text) {
        final JTextArea textArea = new JTextArea(text);
        textArea.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
        textArea.setEditable(false);
        return textArea;
    }

    /**
     * Thrown by {@link #createOutputFrame(java.awt.Component...)} when the components array is {@code null}.
     */
    static final class CreateOutputFrameComponentsArrayNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         */
        CreateOutputFrameComponentsArrayNullException() {
            super("components array must not be null");
        }
    }
}
