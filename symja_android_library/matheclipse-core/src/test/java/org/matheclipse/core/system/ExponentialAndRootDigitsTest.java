package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.external.apfloat.ApfloatFastHelper;

/** Digits and precision of <code>Exp, Log</code> and of roots with an arbitrary precision. */
public class ExponentialAndRootDigitsTest extends ExprEvaluatorTestCase {

  @Test
  public void testEngineUsesFastFunctions() {
    final EvalEngine engine = EvalEngine.get();
    assertInstanceOf(ApfloatFastHelper.class, EvalEngine.getApfloat());
    assertInstanceOf(ApfloatFastHelper.class, EvalEngine.getApfloat(40));
    assertInstanceOf(ApfloatFastHelper.class, EvalEngine.getApfloat(400));
    final long oldPrecision = engine.getNumericPrecision();
    try {
      assertInstanceOf(ApfloatFastHelper.class, engine.setNumericPrecision(50));
    } finally {
      engine.setNumericPrecision(oldPrecision);
    }
  }

  /** The digits of a value with 30 digits are those of the value with 60 digits. */
  @Test
  public void testDigitsAgree() {
    for (String expr : new String[] {"Exp(17/3)", "Exp(-4000/7)", "Exp(1/10^12)", "(22/7)^(2/9)",
        "(-22/7)^(2/9)", "(-1)^(2/9)", "Log(-1)", "(1+1/10^20)^(5/3)", "(10^200/7)^(-31/3)", "Log(1-1/10^15)",
        "Exp(2/3+50*I)", "Log(-5+I/10^9)", "(2-3*I)^(7/3+I)"}) {
      check("Abs(N(" + expr + ",30)/N(" + expr + ",60)-1)<10^(-28)", "True");
      check("Precision(N(" + expr + ",30))", "30");
    }
  }

  @Test
  public void testSumOfLogarithmsOfRoots() {
    check("N(Sum(Log((1-1/(n+1)^2)^(-1/n)),{n,1,40}),50)" //
        + "-N(Sum(-Log(1-1/(n+1)^2)/n,{n,1,40}),50)//Abs//#<10^(-45)&", //
        "True");
  }
}
