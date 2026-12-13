package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.integrate.AntiderivativeCheck;
import org.matheclipse.core.interfaces.IExpr;

/** The numeric differentiate-back check of an antiderivative. */
public class AntiderivativeCheckTest extends ExprEvaluatorTestCase {

  /**
   * A power which underflows at a sample point, 0.37^900 is below the smallest normalized double,
   * belongs to the check: no message reaches the output.
   */
  @Test
  public void testUnderflowAtSamplePointIsQuiet() {
    EvalEngine engine = EvalEngine.get();
    PrintStream oldOut = engine.getOutPrintStream();
    PrintStream oldErr = engine.getErrorPrintStream();
    ByteArrayOutputStream messages = new ByteArrayOutputStream();
    PrintStream stream = new PrintStream(messages, true, StandardCharsets.UTF_8);
    try {
      engine.setOutPrintStream(stream);
      engine.setErrorPrintStream(stream);
      IExpr integrand = F.Plus(F.Power(F.x, F.ZZ(900)), F.C1);
      IExpr antiderivative = F.Plus(F.Times(F.QQ(1, 901), F.Power(F.x, F.ZZ(901))), F.x);
      assertFalse(AntiderivativeCheck.contradicts(antiderivative, integrand, F.x, engine));
    } finally {
      engine.setOutPrintStream(oldOut);
      engine.setErrorPrintStream(oldErr);
    }
    assertEquals("", messages.toString(StandardCharsets.UTF_8));
  }
}
