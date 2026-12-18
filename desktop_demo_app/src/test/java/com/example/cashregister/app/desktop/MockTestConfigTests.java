package com.example.cashregister.app.desktop;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.awt.FileDialog;

import static org.hamcrest.collection.IsArrayWithSize.emptyArray;
import static org.hamcrest.core.Is.is;

/**
 * Tests of {@link MockTestConfig} itself: that its replacements are the beans the tests get.
 */
@SpringBootTest(classes = MockTestConfig.class)
public class MockTestConfigTests {
    /**
     * The test context, asked for its runners.
     */
    @Autowired
    private ApplicationContext applicationContext;

    /**
     * The file dialog the tests get.
     */
    @Autowired
    private FileDialog fileDialog;

    /**
     * The context has no {@link ApplicationRunner}: the application's {@code DesktopRunner} is turned off by its
     * property, so starting a test context runs no demo and opens no window. A renamed property would quietly leave the
     * runner on; this catches it.
     */
    @Test
    public void desktopRunner_turnedOff_test() {
        final String[] runnerNames = this.applicationContext.getBeanNamesForType(ApplicationRunner.class);
        MatcherAssert.assertThat(runnerNames, emptyArray());
    }

    /**
     * The {@link FileDialog} the tests get is the mock, not the real dialog, which would open a window.
     */
    @Test
    public void fileDialog_isMock_test() {
        final boolean isMock = Mockito.mockingDetails(this.fileDialog).isMock();
        MatcherAssert.assertThat(isMock, is(true));
    }
}
