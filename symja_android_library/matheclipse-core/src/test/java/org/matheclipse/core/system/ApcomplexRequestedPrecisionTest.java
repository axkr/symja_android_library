package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.interfaces.IExpr;

/**
 * A complex number with a tracked precision is lowered to the precision N(expr, p) asks for once,
 * not again on every pass of the evaluation loop.
 */
public class ApcomplexRequestedPrecisionTest extends ExprEvaluatorTestCase {

  @Test
  public void testLoweredOnce() {
    EvalEngine engine = EvalEngine.get();
    boolean numericMode = engine.isNumericMode();
    long requested = engine.getRequestedPrecision();
    try {
      engine.setNumericMode(true, 30, -1);
      engine.setRequestedPrecision(30);
      // the precision of the lowered value, (30 - Log10(Abs(z))) + Log10(Abs(z)) in doubles, came
      // out a little more than 30, which lowered it again on every pass
      Apcomplex z = new Apcomplex(new Apfloat("0.0009710308860547698321234567891234567", 45),
          new Apfloat("-0.0006280801429873041607654321987654321", 45));
      IExpr current = ApcomplexNum.valueOf(z, 43.0);
      int passes = 0;
      while (passes < 10) {
        IExpr next = current.evaluate(engine);
        if (next.isNIL()) {
          break;
        }
        current = next;
        passes++;
      }
      assertTrue(passes <= 1, "lowered on " + passes + " passes");
    } finally {
      engine.setRequestedPrecision(requested);
      engine.setNumericMode(numericMode);
    }
  }
}
