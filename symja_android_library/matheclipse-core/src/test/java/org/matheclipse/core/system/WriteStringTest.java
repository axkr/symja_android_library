package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;

/** WriteString to the standard output. */
public class WriteStringTest extends ExprEvaluatorTestCase {

  private void checkOutput(String input, String expected) {
    final EvalEngine engine = EvalEngine.get();
    final PrintStream out = engine.getOutPrintStream();
    final ByteArrayOutputStream written = new ByteArrayOutputStream();
    try {
      engine.setOutPrintStream(new PrintStream(written, true, StandardCharsets.UTF_8));
      check(input, "");
    } finally {
      engine.setOutPrintStream(out);
    }
    assertEquals(expected, written.toString(StandardCharsets.UTF_8));
  }

  @Test
  public void testSeveralExpressions() {
    checkOutput("WriteString(\"stdout\",\"total: \",3+4,\" of \",x/2,\"!\")", "total: 7 of x/2!");
  }

  @Test
  public void testOneExpression() {
    checkOutput("WriteString(\"stdout\",\"abc\")", "abc");
    checkOutput("WriteString(\"stdout\",{1,\"b\"})", "{1,b}");
  }
}
