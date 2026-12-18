package com.example.cashregister.app.desktop;

import org.apache.commons.lang3.ArrayUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.awt.FileDialog;
import java.io.File;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Asks the user for the input file with the platform's native file dialog, opened on the copies of the sample inputs.
 */
@Component(FileChooser.QUALIFIER)
final class FileChooser {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.desktop.FileChooser";
    /**
     * Gives the file dialog UI element, created on first use; see {@link FileDialogConfig#fileDialog()} for why it is
     * not created at startup. It is asked for on the Swing event dispatch thread, so the dialog is created there.
     */
    private final ObjectProvider<FileDialog> fileDialogProvider;

    /**
     * Autowired constructor.
     *
     * @param fileDialogProvider Gives the file dialog; see {@link #fileDialogProvider}.
     */
    @Autowired
    private FileChooser(final ObjectProvider<FileDialog> fileDialogProvider) {
        this.fileDialogProvider = fileDialogProvider;
    }

    /**
     * Chooses a file: shows the file dialog on the Swing event dispatch thread, waits for the user, then disposes the
     * dialog.
     * <p>
     * Why dispose: hiding a dialog keeps its native window, and while any window has one, AWT keeps its non-daemon
     * event threads running, so the JVM cannot exit. Without this, cancelling the dialog would leave the application
     * running with no window and no way to close it. {@link java.awt.Window#dispose()} releases the native window; the
     * dialog can still be shown again later.
     *
     * @param startingPath The directory to start in with the file chooser.
     *
     * @return The chosen file; empty if the user cancelled the dialog.
     */
    Optional<Path> chooseFile(final Path startingPath) {
        return SwingThread.callAndWait(() -> {
            final FileDialog fileDialog = this.fileDialogProvider.getObject();
            try {
                final String startingDirectory = startingPath.toAbsolutePath().toString();
                fileDialog.setDirectory(startingDirectory);
                fileDialog.setVisible(true);
                final File[] fileArray = fileDialog.getFiles();
                if (ArrayUtils.isEmpty(fileArray)) {
                    return Optional.empty();
                }
                final Path chosenFile = fileArray[0].toPath();
                return Optional.of(chosenFile);
            }
            finally {
                fileDialog.dispose();
            }
        });
    }
}
