package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>Break(value)</code> leaves the innermost loop with <code>value</code>,
 * <code>Break(value, head)</code> the innermost loop with that head, and the iterators of one
 * <code>Do</code> are one loop.
 */
public class BreakWithValueTest extends ExprEvaluatorTestCase {

  @Test
  public void testBreakValue() {
    check("m = 1; While(True, m = 3*m; If(m > 50, Break(m - 1)))", //
        "80");
    check("For(k = 1, k < 10, k++, If(PrimeQ(k + 20), Break({k, k + 20})))", //
        "{3,23}");
    check("Do(If(i*j == 6, Break(i - j)), {i, 4}, {j, 4})", //
        "-1");
    check("Do(Null, {3})", //
        "");
    // Break() still leaves the loop with Null
    check("While(True, Break())", //
        "");
  }

  @Test
  public void testBreakOfAnOuterLoop() {
    check("Do(While(True, Break(q, Do)); Print(unreached), {5})", //
        "q");
    check("Do(While(True, Break(q)); r = 7, {2}); r", //
        "7");
  }

  @Test
  public void testBreakOfAnOuterWhileOrFor() {
    // the inner Do or While doesn't take a Break which names the loop around it
    check("n = 0; r = While(n < 3, n++; Do(Break(n, While), {5})); {r, n}", //
        "{1,1}");
    check("r = For(k = 0, k < 3, k++, While(True, Break(k, For))); {r, k}", //
        "{0,0}");
  }

  @Test
  public void testBreakOfALoopWhichIsNotAround() {
    // Break: Function While not found enclosing Break(7,While).
    check("Do(Break(7, While), {4})", //
        "Hold(Break(7,While))");
    check("Break(7, For)", //
        "Hold(Break(7,For))");
  }

  @Test
  public void testReturnLeavesAllIteratorsOfDo() {
    check("Do(If(i*j == 6, Return({i, j})), {i, 4}, {j, 4})", //
        "{2,3}");
    check("Do(If(i*j == 6, Return({i, j}, Do)), {i, 4}, {j, 4})", //
        "{2,3}");
  }

  @Test
  public void testBreakLeavesAllIteratorsOfDo() {
    check("cnt = 0; Do(cnt++; Break(), {i, 3}, {j, 3}); cnt", //
        "1");
    // Continue goes on with the next value of the innermost iterator
    check("cnt = 0; Do(If(j == 1, Continue()); cnt++, {i, 3}, {j, 3}); cnt", //
        "6");
  }

  @Test
  public void testBreakArguments() {
    // Break: Break called with 3 arguments; between 0 and 2 arguments are expected.
    check("Break(a, b, c)", //
        "Break(a,b,c)");
  }
}
