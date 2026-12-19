package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** TimeConstrained honours fractions of a second. */
public class TimeConstrainedTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testFractionalSecondsWMA() {
    // WMA: {0.300372, "x"} - it used to be rounded up to a whole second
    check("t = AbsoluteTiming(TimeConstrained(While(True, 1), 0.3, \"x\")); "
        + "{t[[1]] < 0.95, t[[2]]}", //
        "{True,x}");
    check("TimeConstrained(1+1, 0.001)", //
        "2");
  }

  @Test
  public void testLimitInsideLoopTest() {
    // the limit passes while NextPrime in the loop test runs: the loop must not end as if the
    // test had answered False
    check("TimeConstrained(Module({q = 7}, While(Mod(q, 10^9 + 7) != 1, q = NextPrime(q)); q), 0.2)", //
        "$Aborted");
    // the same for the condition of a definition
    check("walk(n_) := Module({q = n}, While(NextPrime(q) < 10^15, q = NextPrime(q)); q);"
        + "big(x_ /; walk(x) > 1) := x; TimeConstrained(big(3), 0.2)", //
        "$Aborted");
    // a short loop still ends normally
    check("TimeConstrained(Module({q = 7}, While(NextPrime(q) < 60, q = NextPrime(q)); q), 5)", //
        "59");
  }

  @Test
  public void testMessage() {
    // a limit which is not a time
    check("Check(TimeConstrained(1+1, c + c), failed, TimeConstrained::timspc)", //
        "failed");
    check("TimeConstrained(1+1, c + c)", //
        "TimeConstrained(1+1,c+c)");
    check("TimeConstrained(1+1, {1})", //
        "TimeConstrained(1+1,{1})");
  }

  @Test
  public void testNoTimeLeft() {
    // the time is up before the evaluation begins: the expression is not evaluated
    check("ctr = 0; {TimeConstrained(ctr = 1; 2, 0), ctr}", //
        "{$Aborted,0}");
    check("TimeConstrained(1+1, 0, fb)", //
        "fb");
    check("TimeConstrained(1+1, -3/2, fb)", //
        "fb");
    // a limit beyond any deadline
    check("TimeConstrained(1+1, 1.0*10^25)", //
        "2");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testCheckAbortSpendsTheLimit() {
    // the end of the limit is caught and not passed on: the limit is spent, the evaluation goes on
    check(
        "TimeConstrained(r = CheckAbort(While(True), stopped, PropagateAborts -> False); {r, 5}, 0.1)", //
        "{stopped,5}");
    // an interrupted Pause returns, the end of the limit is caught as well
    check(
        "TimeConstrained(r = CheckAbort(Pause(2), stopped, PropagateAborts -> False); {r, 6}, 0.1)", //
        "{stopped,6}");
    // without the option the abort goes on
    check("TimeConstrained(CheckAbort(While(True), stopped); 5, 0.1)", //
        "$Aborted");
    // an enclosing limit whose time is not up yet is not spent
    check("TimeConstrained(TimeConstrained(CheckAbort(While(True), stopped, "
        + "PropagateAborts -> False); While(True), 0.05, inner), 0.25, enclosing)", //
        "enclosing");
  }
}
