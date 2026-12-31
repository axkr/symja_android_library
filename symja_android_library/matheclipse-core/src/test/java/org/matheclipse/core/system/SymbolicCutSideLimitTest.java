package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** One-sided limits next to a branch cut at a point with parameters. */
public class SymbolicCutSideLimitTest extends ExprEvaluatorTestCase {

  @Test
  public void testLogarithmAndPowers() {
    check("Limit(Log(c-I*t),t->0,Direction->\"FromAbove\",Assumptions->c<-2)", //
        "-I*Pi+Log(-c)");
    check("Limit(Log(c-I*t),t->0,Direction->\"FromBelow\",Assumptions->c<-2)", //
        "I*Pi+Log(-c)");
    check("Limit(Log(c-I*t),t->0,Assumptions->c>2)", //
        "Log(c)");
    check("Limit((c+I*t)^(2/3),t->0,Direction->\"FromBelow\",Assumptions->c<0)", //
        "(-1/2-I*1/2*Sqrt(3))*(-c)^(2/3)");
    check("Limit(ExpIntegralEi(c-I*t),t->0,Direction->\"FromAbove\",Assumptions->c<0)", //
        "-I*Pi-ExpIntegralE(1,-c)");
  }

  @Test
  public void testInverseFunctions() {
    check("Limit(ArcSin(c+I*t),t->0,Direction->\"FromAbove\",Assumptions->c>3)", //
        "Pi/2+I*ArcCosh(c)");
    check("Limit(ArcTanh(c-I*t),t->0,Direction->\"FromAbove\",Assumptions->c<-1)", //
        "-I*1/2*Pi+ArcCoth(c)");
  }

  @Test
  public void testPolyLog() {
    check("Limit(PolyLog(2,5+I*t),t->0,Direction->\"FromAbove\")", //
        "Pi^2/6+(I*Pi-Log(4))*Log(5)-PolyLog(2,-4)");
    check("Limit(PolyLog(2,5+I*t),t->0,Direction->\"FromBelow\")", //
        "Pi^2/6-(I*Pi+Log(4))*Log(5)-PolyLog(2,-4)");
  }

  @Test
  public void testLogIntegralAtZero() {
    check("Limit(LogIntegral(3*t),t->0,Direction->\"FromBelow\")", //
        "I*Pi");
    check("Limit(LogIntegral(3*t),t->0,Direction->\"FromAbove\")", //
        "0");
  }

  @Test
  public void testLogarithmsWithNegativeFactor() {
    check("Limit(Log(2+c*t)-Log(-2/c-t),t->-2/c,Direction->\"FromBelow\",Assumptions->c<0)", //
        "Log(-c)");
    check("Limit(ExpIntegralEi(-(2+c*t))-Log(2+c*t),t->-2/c,"
        + "Direction->\"FromBelow\",Assumptions->c<0)", //
        "EulerGamma");
  }

  @Test
  public void testZeroBalancedHypergeometric() {
    check("Limit(Log(1-t)+3*t^(4/3)*Hypergeometric2F1(1,4/3,7/3,t)/4,t->1,"
        + "Direction->\"FromBelow\")", //
        "-3+Pi/(2*Sqrt(3))+3/2*Log(3)");
    check("Limit(Log(1-t)+t^(1+c)*Hypergeometric2F1(1,1+c,2+c,t)/(1+c),t->1,"
        + "Direction->\"FromBelow\",Assumptions->c>0)", //
        "-EulerGamma-PolyGamma(0,1+c)");
  }

  @Test
  public void testLogIntegralMinusItsLimit() {
    // LogIntegral(x)-I*Pi is x/Log(-x) up to a relatively small term
    check("Limit((LogIntegral(x)-I*Pi)/x^3,x->0,Direction->\"FromBelow\")", //
        "-Infinity");
    check("Limit((LogIntegral(2*x)-I*Pi)/LogIntegral(-2*x),x->0,Direction->\"FromBelow\")", //
        "-1");
    check("Limit((LogIntegral(x)+3)^2,x->0,Direction->\"FromBelow\")", //
        "(3+I*Pi)^2");
    // the dropped term decides
    check("Limit((LogIntegral(x)+LogIntegral(-x)-I*Pi)/x^2,x->0,Direction->\"FromBelow\")", //
        "Limit((-I*Pi+LogIntegral(-x)+LogIntegral(x))/x^2,x->0,Direction->FromBelow)");
  }

  @Test
  public void testParallelToTheCutAtInfinity() {
    check("Limit(Log(2-3*I-x)-Log(x),x->Infinity)", //
        "-I*Pi");
    check("Limit(Log(2+3*I-x)-Log(x),x->Infinity)", //
        "I*Pi");
    check("Limit(Log(2-3*I+x)-Log(-x),x->-Infinity)", //
        "-I*Pi");
    check("Limit(Log(c-x)-Log(x),x->Infinity,Assumptions->Im(c)<0)", //
        "-I*Pi");
    check("Limit(Sqrt(2-3*I-4*x)/Sqrt(x),x->Infinity)", //
        "-I*2");
  }

  @Test
  public void testLogIntegralOverItsArgument() {
    check("Limit(LogIntegral(x)*Log(x)/x,x->0,Direction->\"FromAbove\")", //
        "1");
    check("Limit(LogIntegral(3*x)*Log(x)/x,x->0,Direction->\"FromAbove\")", //
        "3");
    check("Limit((LogIntegral(x)-I*Pi)*Log(-x)/x,x->0,Direction->\"FromBelow\")", //
        "1");
  }
}
