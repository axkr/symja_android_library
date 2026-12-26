package org.matheclipse.semantic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;

/** Each test has its own session. */
abstract class AbstractSemanticTest {

  static {
    F.initSymja();
    SemanticInit.init();
  }

  protected final ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);

  protected AbstractSemanticTest() {
    evaluator.eval("Needs(\"GraphStore`\"); Needs(\"Semantic`\")");
  }

  /** Compares the output without its line breaks. */
  protected void check(String input, String expected) {
    assertEquals(expected, evaluator.eval(input).toString().replace("\n", ""));
  }

  /** The text of a string without the line breaks and spaces between its parts. */
  protected String text(String input) {
    return evaluator.eval(input).toString().replaceAll("\\s+", " ").trim();
  }
}
