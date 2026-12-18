package com.example.cashregister.app.desktop;

import javax.swing.SwingUtilities;
import java.awt.Frame;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Finds and disposes of the windows a test opened, and only those.
 * <p>
 * Why: the demo opens a real, maximized output frame whose close operation is {@code EXIT_ON_CLOSE}. Left open, the
 * frames of every test stay on the screen until the test JVM ends, and closing one by hand calls the real
 * {@code System.exit} inside the test JVM. {@link Frame#dispose()} releases a frame without that close operation.
 * <p>
 * Example: {@code final OpenedFrames openedFrames = OpenedFrames.recordExisting();} before the test opens anything,
 * then {@code openedFrames.disposeNewFrames();} in an {@code @AfterEach}.
 */
public final class OpenedFrames {
    /**
     * The frames that were open when this was created; never disposed of here, since another test may own them.
     */
    private final Set<Frame> framesBefore;

    /**
     * Creates this with the frames open now.
     *
     * @param framesBefore The frames open now.
     */
    private OpenedFrames(final Set<Frame> framesBefore) {
        this.framesBefore = framesBefore;
    }

    /**
     * Records the frames that are open now, so the ones opened later can be told apart.
     *
     * @return The record.
     */
    public static OpenedFrames recordExisting() {
        final Set<Frame> framesNow = Set.copyOf(Arrays.asList(Frame.getFrames()));
        return new OpenedFrames(framesNow);
    }

    /**
     * The frames opened since {@link #recordExisting()}, disposed of or not.
     *
     * @return The new frames.
     */
    public List<Frame> newFrames() {
        final Frame[] frames = Frame.getFrames();
        return Arrays
                .stream(frames)
                .filter((final Frame frame) -> {
                    return ! this.framesBefore.contains(frame);
                })
                .toList()
                ;
    }

    /**
     * Disposes of the frames opened since {@link #recordExisting()}, on the Swing event dispatch thread, where AWT
     * windows must be changed; waits until that is done.
     *
     * @throws InterruptedException When interrupted while waiting for the event dispatch thread.
     * @throws InvocationTargetException When disposing of a frame fails.
     */
    public void disposeNewFrames() throws InterruptedException, InvocationTargetException {
        SwingUtilities.invokeAndWait(() -> {
            for (final Frame frame : this.newFrames()) {
                frame.dispose();
            }
        });
    }
}
