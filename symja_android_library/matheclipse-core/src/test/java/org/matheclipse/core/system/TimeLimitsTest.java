package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeConstrainedExecutor;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.TimeoutException;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The time limits of {@link TimeLimits}: <code>TimeConstrained</code> and the budgets of the
 * internal stages, nested in each other. The limits are short, so that the tests stay in the fast
 * tier.
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
public class TimeLimitsTest extends ExprEvaluatorTestCase {

  /**
   * A loop which runs much longer than every limit below, but ends after a few seconds: if a limit
   * doesn't stop it, the test fails instead of holding up the tier.
   */
  private static final String LONG_LOOP = "Do(i^2, {i, 10^7})";

  @Test
  public void testDefaultValue() {
    check("TimeConstrained(" + LONG_LOOP + ", 0.05, -1)", //
        "-1");
    check("TimeConstrained(" + LONG_LOOP + ", 0.05)", //
        "$Aborted");
    check("TimeConstrained(1+1, 0.05, -1)", //
        "2");
    // a loop which evaluates nothing passes the checkpoint of the loop built-ins
    check("TimeConstrained(While(True), 0.05, -1)", //
        "-1");
  }

  @Test
  public void testNested() {
    // the inner limit stops the inner evaluation, the outer one goes on
    check("TimeConstrained({TimeConstrained(" + LONG_LOOP + ", 0.05, -1), 2}, 5)", //
        "{-1,2}");
    // the outer limit runs out first: the outer default, not the inner one
    check("TimeConstrained({TimeConstrained(" + LONG_LOOP + ", 5, -1), 2}, 0.05, -2)", //
        "-2");
  }

  @Test
  public void testSequential() {
    // every limit belongs to its own call, and nothing is left behind for the next evaluation
    check("{TimeConstrained(" + LONG_LOOP + ", 0.05, -1), TimeConstrained(" + LONG_LOOP
        + ", 0.05, -2), 1+1}", //
        "{-1,-2,2}");
  }

  @Test
  public void testPauseIsInterrupted() {
    // a pause doesn't pass the evaluation loop: the watchdog's interrupt ends it
    long start = System.nanoTime();
    check("TimeConstrained({TimeConstrained(Pause(3), 0.05, -1), 2}, 5)", //
        "{-1,2}");
    assertTrue(System.nanoTime() - start < 2_000_000_000L);
  }

  @Test
  public void testSwallowedInterrupt() {
    // the interrupted wait clears the flag of the thread, and the work returns a wrong value
    String result = TimeLimits.call(EvalEngine.get(), () -> {
      try {
        new CountDownLatch(1).await(10, TimeUnit.SECONDS);
      } catch (InterruptedException iex) {
        return "cut short";
      }
      return "not stopped";
    }, 50L, () -> "timeout");
    assertEquals("timeout", result);
    assertFalse(Thread.currentThread().isInterrupted());
  }

  /** A class whose static initializer fails if the thread is interrupted. */
  private static class SlowInitializer {
    static final int VALUE = value();

    private static int value() {
      try {
        Thread.sleep(200);
      } catch (InterruptedException iex) {
        throw new IllegalStateException(iex);
      }
      return 42;
    }
  }

  @Test
  public void testClassInitializationIsNotInterrupted() {
    String result = TimeLimits.call(EvalEngine.get(), () -> {
      int value = SlowInitializer.VALUE;
      try {
        new CountDownLatch(1).await(10, TimeUnit.SECONDS);
      } catch (InterruptedException iex) {
        return "cut short " + value;
      }
      return "not stopped " + value;
    }, 50L, () -> "timeout");
    // the limit stops the work after the initialization, and the class can be used
    assertEquals("timeout", result);
    assertEquals(42, SlowInitializer.VALUE);
  }

  @Test
  public void testTimeRemaining() {
    check("TimeConstrained(TimeConstrained(TimeRemaining(), 0.5), 5) <= 0.5", //
        "True");
    check("TimeConstrained(TimeConstrained(TimeRemaining(), 5), 0.5) <= 0.5", //
        "True");
    check("TimeRemaining()", //
        "Infinity");
  }

  @Test
  public void testJavaLoopIsInterrupted() {
    // a loop in Java code which only tests the interrupt flag, as JAS does
    String result = TimeLimits.call(() -> {
      while (true) {
        if (Thread.currentThread().isInterrupted()) {
          throw TimeoutException.TIMED_OUT;
        }
        Thread.onSpinWait();
      }
    }, 50, () -> "timeout");
    assertEquals("timeout", result);
    assertFalse(Thread.currentThread().isInterrupted());
  }

  @Test
  public void testSleepIsInterrupted() {
    long start = System.nanoTime();
    String result = TimeLimits.call(() -> {
      try {
        Thread.sleep(5000);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw TimeoutException.TIMED_OUT;
      }
      return "done";
    }, 50, () -> "timeout");
    assertEquals("timeout", result);
    assertFalse(Thread.currentThread().isInterrupted());
    assertTrue(System.nanoTime() - start < 2_000_000_000L);
  }

  @Test
  public void testInterruptFromOutsidePropagates() {
    // an abort is no timeout of the limit: it is passed on, and the flag stays set
    try {
      assertThrows(TimeoutException.class, () -> TimeLimits.call(() -> {
        Thread.currentThread().interrupt();
        TimeLimits.check();
        return "done";
      }, 5000, () -> "timeout"));
      assertTrue(Thread.currentThread().isInterrupted());
    } finally {
      Thread.interrupted();
    }
  }

  @Test
  public void testHostLimit() {
    // the limit of the host is the outermost frame: visible, and nested limits nest in it
    IExpr remaining = evaluator.evaluateWithTimeout("TimeRemaining() > 9", 10, TimeUnit.SECONDS,
        true, null);
    assertEquals("True", remaining.toString());
    IExpr nested = evaluator.evaluateWithTimeout(
        "{TimeConstrained(" + LONG_LOOP + ", 0.05, -1), TimeRemaining() > 2}", 3,
        TimeUnit.SECONDS, true, null);
    assertEquals("{-1,True}", nested.toString());
    // a longer nested limit is cut by the host's
    IExpr cut = evaluator.evaluateWithTimeout("TimeConstrained(" + LONG_LOOP + ", 30, -1)", 200,
        TimeUnit.MILLISECONDS, true, null);
    assertEquals("$Aborted", cut.toString());
    assertFalse(Thread.currentThread().isInterrupted());
  }

  /** Evaluate under a limit of the host, as the consoles do. */
  private void checkHostLimit(String input, String expected) {
    IExpr result = evaluator.evaluateWithTimeout(input, 20, TimeUnit.SECONDS, true, null);
    assertEquals(expected, result.toString());
  }

  @Test
  public void testFlowControlAtTopLevel() {
    // a Return which reaches the top level gives the same result with and without a limit
    checkHostLimit("Return(5)", "Return(5)");
    check("Return(5)", "Return(5)");
    checkHostLimit("Return()", "Return(Null)");
    checkHostLimit("Block({k=4}, k=k^2; Return(k))", "Return(16)");
    checkHostLimit("{1, Return(2), 3}", "Return(2)");
    // the loop and the function take the value
    checkHostLimit("Do(If(k>2, Return(k)), {k, 5})", "3");
    checkHostLimit("twice(x_):=(Return(2*x); 7); twice(4)", "8");
    // nothing in the input catches these
    checkHostLimit("Throw(4)", "Hold(Throw(4))");
    checkHostLimit("Break()", "Hold(Break())");
    checkHostLimit("Continue()", "Hold(Continue())");
    checkHostLimit("Goto(start)", "Hold(Goto(start))");
    checkHostLimit("Abort()", "$Aborted");
  }

  @Test
  public void testModesAreRestored() {
    // the work switches a mode and is cut short before it switches it back
    EvalEngine engine = EvalEngine.get();
    assertFalse(engine.isQuietMode());
    String result = TimeLimits.call(() -> {
      engine.setQuietMode(true);
      while (true) {
        TimeLimits.check();
        Thread.onSpinWait();
      }
    }, 50, () -> "timeout");
    assertEquals("timeout", result);
    assertFalse(engine.isQuietMode());
  }

  @Test
  public void testOtherThreadInTheSameEngine() throws InterruptedException {
    // a worker which a host gave up on still evaluates in the engine: its frame is not the
    // enclosing limit of the next evaluation, and its end doesn't touch that evaluation's limit
    EvalEngine engine = EvalEngine.get();
    CountDownLatch started = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    Thread zombie = new Thread(() -> TimeLimits.call(engine, () -> {
      started.countDown();
      try {
        release.await();
      } catch (InterruptedException e) {
        // its own watchdog
        Thread.currentThread().interrupt();
        throw TimeoutException.TIMED_OUT;
      }
      return "done";
    }, 50, () -> "timeout"));
    zombie.start();
    started.await();
    double remaining = TimeLimits.call(engine, engine::getRemainingSeconds, 5000, () -> -1.0);
    assertTrue(remaining > 4.0, "remaining " + remaining);
    release.countDown();
    zombie.join();
    assertTrue(engine.getRemainingSeconds() < 0.0);
  }

  @Test
  public void testMillis() {
    assertEquals(3000L, TimeLimits.millis(3));
    // a huge number of seconds is no limit, not a negative one
    assertTrue(TimeLimits.millis(Long.MAX_VALUE / 10) > 0L);
  }

  @Test
  public void testWorkWhichEndsInTime() {
    assertEquals("done", TimeLimits.call(() -> "done", 5000, () -> "timeout"));
    // outside of every limit, the check never throws
    TimeLimits.check();
  }

  /** Its initializer takes longer than the time limit of the test and fails if it is interrupted. */
  private static final class InterruptedInitializer {
    static final int VALUE = initialize();

    private static int initialize() {
      try {
        Thread.sleep(300);
      } catch (InterruptedException e) {
        throw new IllegalStateException(e);
      }
      return 42;
    }
  }

  @Test
  public void testNoInterruptDuringClassInitialization() throws Exception {
    final TimeConstrainedExecutor executor = TimeConstrainedExecutor.create();
    try {
      assertThrows(java.util.concurrent.TimeoutException.class,
          () -> executor.call(() -> InterruptedInitializer.VALUE, 50, TimeUnit.MILLISECONDS, true));
    } finally {
      executor.dispose();
    }
    // after an interrupted initializer this is a NoClassDefFoundError
    assertEquals(42, InterruptedInitializer.VALUE);
  }
}
