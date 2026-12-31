package org.matheclipse.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.junit.jupiter.api.Test;

/** The log4j configuration of the notebook kernel, see {@link BrowserLogging}. */
class BrowserLoggingTest {

  /**
   * The quiet configuration applies to every logger, whichever class loader log4j looks it up with:
   * in the shrunk jars log4j cannot find the calling class, and so asks for the loggers of a class
   * and for the configured context in two different ways.
   */
  @Test
  void oneConfigurationForEveryClassLoader() {
    BrowserLogging.configure();

    LoggerContext own =
        (LoggerContext) LogManager.getContext(BrowserLoggingTest.class.getClassLoader(), false);
    LoggerContext other =
        (LoggerContext) LogManager.getContext(ClassLoader.getPlatformClassLoader(), false);

    assertSame(own, other);
    assertEquals("SymjaBrowserKernel", own.getConfiguration().getName());
    assertEquals(Level.ERROR, LogManager.getLogger(BrowserLoggingTest.class).getLevel());
  }
}
