package com.example.cashregister.app.desktop;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import java.awt.FileDialog;
import java.awt.Frame;

/**
 * Spring beans for the file dialog {@link FileChooser} shows.
 */
@Configuration
class FileDialogConfig {
    /**
     * Spring qualifier.
     */
    static final String FILE_DIALOG_QUALIFIER = "com.example.cashregister.app.desktop.FileDialogConfig.fileDialog";
    /**
     * The file dialog's title, which tells the user what to pick.
     */
    private static final String DIALOG_TITLE = "Choose an input file";

    /**
     * Creates the one instance; only Spring calls it.
     */
    FileDialogConfig() {
    }

    /**
     * The bean for {@link FileDialog}; lazy, so it is only created when {@link FileChooser} first asks for it.
     * <p>
     * Why lazy: an AWT dialog must be created on the Swing event dispatch thread (see {@link SwingThread}), and it
     * cannot be created at all in a JVM without a display, where it throws {@link java.awt.HeadlessException}. Created
     * at startup, it would be made on Spring's main thread, and even when {@code --inputFile} means no dialog is
     * shown.
     *
     * @return The bean for {@link FileDialog}.
     */
    @Bean(FILE_DIALOG_QUALIFIER)
    @Lazy
    FileDialog fileDialog() {
        return new FileDialog((Frame) null, DIALOG_TITLE, FileDialog.LOAD);
    }
}
