package com.example.cashregister.app.desktop;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.hamcrest.core.Is.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Tests of {@link InputFileProcessorBase#showOutputFrame(OutputFrameCreatorBase, CreateOutputFrameArgs)}, with a
 * mock frame creator and a mock frame, so no real window opens. The method is static, so no Spring context is needed.
 */
public class InputFileProcessorBaseTests {
    /**
     * The frame is created on the Swing event dispatch thread, and shown.
     */
    @Test
    public void showOutputFrame_onSwingThread_test() {
        final CreateOutputFrameArgs args = CreateOutputFrameArgs
                .builder()
                .build()
                ;
        final JFrame frame = mock(JFrame.class);
        final OutputFrameCreatorBase creator = mock(OutputFrameCreatorBase.class);
        final AtomicBoolean createdOnSwingThread = new AtomicBoolean(false);
        final Answer<JFrame> recordThread = (final InvocationOnMock _) -> {
            createdOnSwingThread.set(SwingUtilities.isEventDispatchThread());
            return frame;
        };
        doAnswer(recordThread)
                .when(creator)
                .createFrame(args)
                ;

        final JFrame shown = InputFileProcessorBase.showOutputFrame(creator, args);
        MatcherAssert.assertThat(shown, is(frame));
        MatcherAssert.assertThat(createdOnSwingThread.get(), is(true));
        verify(frame).setVisible(true);
    }

    /**
     * An exception from creating the frame reaches the caller unchanged, not wrapped by the Swing thread hand-off.
     */
    @Test
    public void showOutputFrame_exceptionPassesThrough_test() {
        final CreateOutputFrameArgs args = CreateOutputFrameArgs
                .builder()
                .build()
                ;
        final OutputFrameCreatorBase creator = mock(OutputFrameCreatorBase.class);
        doThrow(new MockCreateException()).when(creator).createFrame(args);

        assertThrows(MockCreateException.class, () -> {
            InputFileProcessorBase.showOutputFrame(creator, args);
        });
    }

    /**
     * Thrown by the mock creator in place of a real failure.
     */
    private static final class MockCreateException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
