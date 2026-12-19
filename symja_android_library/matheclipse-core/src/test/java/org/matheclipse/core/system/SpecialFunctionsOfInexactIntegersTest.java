package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Special functions of inexact arguments with an integer value: the closed forms for exact integers
 * must not turn the result exact, it has the precision of the arguments.
 */
public class SpecialFunctionsOfInexactIntegersTest extends ExprEvaluatorTestCase {

  @Test
  public void testZetaOfInexactNegativeOne() {
    // the closed form -1/12 is for the exact -1 only
    check("Zeta(-1.0)", //
        "-0.0833333");
    check("Zeta(-1.0+0.0*I)", //
        "-0.0833333");
    check("Zeta(-1)", //
        "-1/12");
    check("Zeta(-1.0`30)", //
        "-0.0833333333333333333333333333333");
    check("Zeta(-5.0)", //
        "-0.00396825");
  }

  @Test
  public void testZetaTrivialZeroOfArbitraryPrecision() {
    // a trivial zero is the exact 0, not a zero of infinite precision printed with a garbage
    // precision
    check("Zeta(-2.0`30)", //
        "0");
    check("Precision(Zeta(-4.0`25))", //
        "Infinity");
    check("Head(Zeta(-6.0`40))", //
        "Integer");
    check("Zeta(-2.0)", //
        "0.0");
    check("Zeta(-2)", //
        "0");
  }

  @Test
  public void testHurwitzZetaOfInexactSecondArgument() {
    // Zeta(s, 2) == Zeta(s) - 1 must not give an exact value for a == 2.0
    check("Zeta(-1, 2.0)", //
        "-1.08333");
    check("Zeta(-1.0, 3)", //
        "-3.08333");
    check("Zeta(-3, 2.0`25)", //
        "-0.9916666666666666666666667");
    check("Zeta(-1, -1.0)", //
        "0.916667");
    check("Zeta(3, -1.0)", //
        "2.20206");
    // the term with k + a == 0 is left out
    check("Zeta(2, 0.0)", //
        "1.64493");
    check("Zeta(-3, 0.0)", //
        "0.00833333");
    // the pole at s == 1 is there for every a
    check("Zeta(1, 2.0)", //
        "ComplexInfinity");
    check("Zeta(1.0, 3)", //
        "ComplexInfinity");
    // exact arguments keep their exact values
    check("{Zeta(-1, 2), Zeta(2, 3), Zeta(s, 0), Zeta(s, -1)}", //
        "{-13/12,-5/4+Pi^2/6,Zeta(s),1+Zeta(s)}");
  }

  @Test
  public void testHurwitzZetaOfInexactIntegerReducesToZeta() {
    // next to the pole the reduction to Zeta(s) keeps the digits of s - 1
    check("Zeta(1.0000000000000000001`30, 1.0`30)", //
        "10000000000000000000.5772156649");
    check("Zeta(1+10^-40*1.0`50, 2)", //
        "9999999999999999999999999999999999999999.5772156649");
    // a trivial zero of Zeta(s) and a large negative s
    check("Zeta(-40, 2.0)", //
        "-1.0");
    check("Head(Zeta(-1001, 2.0))", //
        "Real");
    check("Zeta(-2.0`30, 1)", //
        "0");
    // -1 + Zeta(s) is -1 with the precision of s
    check("{Zeta(-2.0`30, 2), Precision(Zeta(-2.0`30, 2))}", //
        "{-1,30}");
    // a symbolic s stays unevaluated
    check("N(Zeta(x, 2.0))", //
        "Zeta(x,2.0)");
    check("N(Zeta(x, -1.0))", //
        "Zeta(x,-1.0)");
  }

  @Test
  public void testZeroOfGivenAccuracy() {
    check("Zeta(0``30)", //
        "-0.5");
    check("Zeta(0``30, 2)", //
        "-1.5");
    check("Zeta(0``30, -1)", //
        "0.5");
    check("BernoulliB(0``30)", //
        "1");
    check("{Precision(BernoulliB(0``30)), Precision(Zeta(0``30))}", //
        "{30,30}");
    check("BernoulliB(0``30, 2)", //
        "1");
  }

  @Test
  public void testProductLogAndBernoulliOfInexactZero() {
    check("{ProductLog(0.0), ProductLog(0), ProductLog(0.0+0.0*I), ProductLog(1, 0.0)}", //
        "{0.0,0,0.0,-Infinity}");
    // a zero of a given accuracy stays that zero
    check("ProductLog(1.0`30 - 1.0`30)", //
        "0.0*10^-29");
    check("{BernoulliB(0.0), BernoulliB(0), BernoulliB(0.0, x), BernoulliB(2.0)}", //
        "{1.0,1,1.0,0.166667}");
  }
}
