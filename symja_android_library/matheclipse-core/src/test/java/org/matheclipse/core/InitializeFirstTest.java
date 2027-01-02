package org.matheclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;

/** What the test classes find on their thread, which ran other test classes before. */
public class InitializeFirstTest {

  @Test
  public void testValuesOfAnotherClassAreGone() {
    EvalEngine other = new EvalEngine(true);
    EvalEngine.set(other);
    new ExprEvaluator(other, true, (short) 0).eval("x=7");
    assertEquals("7", EvalEngine.get().evaluate("x").toString());

    new InitializeFirst().beforeAll(null);

    assertNotSame(other, EvalEngine.get());
    assertEquals("x", EvalEngine.get().evaluate("x").toString());
    assertEquals("-x+y", F.Plus(F.Negate(EvalEngine.get().parse("x")), EvalEngine.get().parse("y"))
        .eval(EvalEngine.get()).toString());
  }
}
