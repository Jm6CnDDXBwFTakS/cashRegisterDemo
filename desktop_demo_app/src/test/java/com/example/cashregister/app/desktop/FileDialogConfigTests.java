package com.example.cashregister.app.desktop;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.awt.FileDialog;

import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsNull.nullValue;

/**
 * Tests of {@link FileDialogConfig}.
 * <p>
 * Why the bean method is called directly, without Spring: the bean is lazy, and the Spring tests are given a mock in
 * its place (see {@code MockTestConfig}), while {@link DesktopApplicationTests} passes {@code --inputFile}, so no
 * test context ever creates the real dialog.
 */
public class FileDialogConfigTests {
    /**
     * The bean is a file dialog for opening a file (mode {@link FileDialog#LOAD}), with no owner frame, as
     * {@link FileChooser} needs. It is created on the Swing event dispatch thread, as the bean's description requires,
     * and disposed of there, so it does not keep the AWT threads running.
     */
    @Test
    public void fileDialog_test() {
        final FileDialogConfig fileDialogConfig = new FileDialogConfig();
        final FileDialog fileDialog = SwingThread.callAndWait(() -> {
            return fileDialogConfig.fileDialog();
        });
        try {
            MatcherAssert.assertThat(fileDialog.getMode(), is(FileDialog.LOAD));
            MatcherAssert.assertThat(fileDialog.getTitle(), is("Choose an input file"));
            MatcherAssert.assertThat(fileDialog.getOwner(), nullValue());
            MatcherAssert.assertThat(fileDialog.isVisible(), is(false));
        }
        finally {
            SwingThread.callAndWait(() -> {
                fileDialog.dispose();
                return null;
            });
        }
    }
}
