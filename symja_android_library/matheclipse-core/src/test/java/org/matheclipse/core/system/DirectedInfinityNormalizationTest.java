package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * An inexact direction is normalised once. The absolute value of the normalised direction is 1 up
 * to the rounding only, and dividing by it again ran into the iteration limit.
 */
public class DirectedInfinityNormalizationTest extends ExprEvaluatorTestCase {

  @Test
  public void testMachineNumbers() {
    check("-8161*Infinity*(-7.375-6.5*I)", //
        "DirectedInfinity(0.750209+I*0.661201)");
    check("-8161/13*Infinity*(-7.375-6.5*I)", //
        "DirectedInfinity(0.750209+I*0.661201)");
    check("And@@Flatten(Table(MatchQ(k*Infinity*(0.1*m+0.7*I),DirectedInfinity(_Complex))," //
        + "{k,1,1999,37},{m,-9,9,4}))", //
        "True");
  }

  @Test
  public void testArbitraryPrecision() {
    check("MatchQ(-8161*Infinity*(-7.375`30-6.5`30*I),DirectedInfinity(_Complex))", //
        "True");
  }

  @Test
  public void testNestedDirection() {
    check("DirectedInfinity(DirectedInfinity(5+12*I))", //
        "DirectedInfinity(5/13+I*12/13)");
    check("DirectedInfinity(DirectedInfinity(z))", //
        "DirectedInfinity(z)");
    check("DirectedInfinity(-Infinity)", //
        "-Infinity");
    check("DirectedInfinity(ComplexInfinity)", //
        "ComplexInfinity");
  }

  /** A direction with a few digits is normalised, too: 0.5 or 0.9 is not 1 up to the rounding. */
  @Test
  public void testLowPrecision() {
    check("DirectedInfinity(0.3`2+0.4`2*I)", //
        "DirectedInfinity(0.6+I*0.8)");
    check("DirectedInfinity(0.27`3+0.36`3*I)", //
        "DirectedInfinity(0.6+I*0.8)");
    check("DirectedInfinity(0.54`3+0.72`3*I)", //
        "DirectedInfinity(0.6+I*0.8)");
    check("DirectedInfinity(0.54`1+0.72`1*I)===Infinity*(0.54`1+0.72`1*I)", //
        "True");
    check("Union(Flatten(Table(Abs(Abs(First(DirectedInfinity(SetPrecision(k/7,p)" //
        + "+SetPrecision(3/11,p)*I)))-1)<10^(2-p),{p,3,40},{k,1,9,2})))", //
        "{True}");
  }
}
