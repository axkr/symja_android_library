package org.matheclipse.core.system.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.parser.ExprParser;
import org.matheclipse.core.system.ExprEvaluatorTestCase;


@Execution(ExecutionMode.SAME_THREAD)
@Isolated("changes the parser settings of the JVM")
public class ExprParserStepsTestCase extends ExprEvaluatorTestCase {
  EvalEngine engine;
  ExprParser parser;


  private void checkParserFullForm(String expression, String expected) {
    IExpr expr = parser.parse(expression);
    assertEquals(expected, expr.fullFormString());
  }

  @Override
  @BeforeEach
  public void setUp() {
    super.setUp();
    Config.USER_STEPS_PARSER = true;
    this.engine = new EvalEngine("", 256, 256, System.out, System.err, true);
    this.parser = new ExprParser(engine, true);
  }

  @AfterAll
  public static void afterAll() {
    Config.USER_STEPS_PARSER = false;
  }


  @Test
  public void testDivideSymbols() {
    checkParserFullForm("a / b", //
        "Divide(a, b)");
  }

  @Test
  public void testDivideRational() {
    checkParserFullForm("3/4", //
        "Rational(3, 4)");
  }

  @Test
  public void testSubtract() {
    checkParserFullForm("a - b", //
        "Subtract(a, b)");
  }

  @Test
  public void testDivide() {
    checkParserFullForm("6÷4", //
        "Rational(6, 4)");
  }

  @Test
  public void testParser002() {
    checkParserFullForm("2/4", //
        "Rational(2, 4)");
  }
}
