package com.example.cashregister.app.desktop;

import javax.swing.JLabel;
import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads what a frame shows, for tests: the texts of its labels and of its text areas, in the order the frame holds
 * them, depth first. Example: for an output frame, {@code labelTexts(frame)} starts with the configuration lines, e.g.
 * {@code " Configured Output Locale: en-US"}, and {@code textTexts(frame)} is the content of the input file, then of
 * the output file (and, for Tango, of the error details file).
 * <p>
 * Call it on the Swing event dispatch thread, as any reading of Swing components, e.g. inside
 * {@link SwingThread#callAndWait(java.util.function.Supplier)}.
 */
final class FrameContents {
    /**
     * Not instantiated; static methods only.
     */
    private FrameContents() {
    }

    /**
     * The texts of the labels in a container and the containers inside it.
     *
     * @param container The container, e.g. a frame.
     *
     * @return The texts, in order.
     */
    static List<String> labelTexts(final Container container) {
        final List<String> texts = new ArrayList<>();
        for (final Component component : allComponents(container)) {
            if (component instanceof final JLabel label) {
                texts.add(label.getText());
            }
        }
        return texts;
    }

    /**
     * The texts of the text components, e.g. text areas, in a container and the containers inside it.
     *
     * @param container The container, e.g. a frame.
     *
     * @return The texts, in order.
     */
    static List<String> textTexts(final Container container) {
        final List<String> texts = new ArrayList<>();
        for (final Component component : allComponents(container)) {
            if (component instanceof final JTextComponent textComponent) {
                texts.add(textComponent.getText());
            }
        }
        return texts;
    }

    /**
     * Every component inside a container, depth first, not including the container itself.
     *
     * @param container The container.
     *
     * @return The components, in order.
     */
    private static List<Component> allComponents(final Container container) {
        final List<Component> components = new ArrayList<>();
        for (final Component component : container.getComponents()) {
            components.add(component);
            if (component instanceof final Container innerContainer) {
                components.addAll(allComponents(innerContainer));
            }
        }
        return components;
    }
}
