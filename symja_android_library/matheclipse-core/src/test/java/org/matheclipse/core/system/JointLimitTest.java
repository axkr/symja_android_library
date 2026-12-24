package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Limits in several variables taken together and limits over residue classes. */
public class JointLimitTest extends ExprEvaluatorTestCase {
  @Test
  public void testValueOfContinuousFunction() {
    check("Limit(x*y+Cos(x), {x,y}->{0,3})", //
        "1");
    check("Limit((x+y)/(1+x^2), {x,y}->{1,1})", //
        "1");
  }

  @Test
  public void testNoLimit() {
    check("Limit(x*y/(x^2+2*y^2), {x,y}->{0,0})", //
        "Indeterminate");
    check("Limit((x^2-y^2)/(x^2+y^2), {x,y}->{0,0})", //
        "Indeterminate");
    check("Limit(x^2*y/(x^4+y^2), {x,y}->{0,0})", //
        "Indeterminate");
  }

  @Test
  public void testRemovableSingularity() {
    check("Limit(x^2*y^2/(x^2+3*y^2), {x,y}->{0,0})", //
        "0");
    check("Limit(Sin(x*y)/(x*y), {x,y}->{0,0})", //
        "1");
    check("Limit((x^3+y^3)/(x^2+y^2), {x,y}->{0,0})", //
        "0");
    check("Limit(((x-1)^2*(y+2))/((x-1)^2+(y+2)^2), {x,y}->{1,-2})", //
        "0");
  }

  @Test
  public void testInfinite() {
    check("Limit(1/(x^2+5*y^2), {x,y}->{0,0})", //
        "Infinity");
  }

  /** An even power in the denominator doesn't change the sign of the quotient. */
  @Test
  public void testInfiniteWithEvenPowers() {
    check("Limit((x^2+3*y^2)/(x^2*y^2), {x,y}->{0,0})", //
        "Infinity");
    check("Limit((x^2+y^2)/(x-y)^4, {x,y}->{0,0})", //
        "Infinity");
    check("Limit(-(2*x^2+y^2)/(x^2*y^4), {x,y}->{0,0})", //
        "-Infinity");
    check("Limit((x^2+y^2)/(x^2*y), {x,y}->{0,0})", //
        "Indeterminate");
    check("Limit(x/y^2, {x,y}->{0,0})", //
        "Indeterminate");
  }

  @Test
  public void testThreeVariables() {
    check("Limit(x*y*z/(x^2+y^2+z^2), {x,y,z}->{0,0,0})", //
        "0");
  }

  @Test
  public void testResidueClasses() {
    check("DiscreteLimit(Mod(3*n,5), n->Infinity)", //
        "Indeterminate");
    check("DiscreteLimit(Sin(Pi*n), n->Infinity)", //
        "0");
    check("DiscreteLimit((-1)^n, n->Infinity)", //
        "Indeterminate");
  }

  /** The limits of the residue classes are equal, but written in different forms. */
  @Test
  public void testResidueClassesWithEqualLimits() {
    check("DiscreteLimit(Mod(n,2)*Sqrt(7+4*Sqrt(3))+(1-Mod(n,2))*(2+Sqrt(3)), n->Infinity)//N", //
        "3.73205");
    check("DiscreteLimit(Mod(n,2)*(a-b)^2+(1-Mod(n,2))*(a^2-2*a*b+b^2), n->Infinity)//Expand", //
        "a^2-2*a*b+b^2");
    check("DiscreteLimit(Mod(n,2)*a+(1-Mod(n,2))*b, n->Infinity)", //
        "Indeterminate");
    check("DiscreteLimit(n*(2*Mod(n,2)-1), n->Infinity)", //
        "Indeterminate");
    // the infinities have the same direction if a and b have the same sign
    check("DiscreteLimit(n*(a*Mod(n,2)+b*(1-Mod(n,2))), n->Infinity)", //
        "DiscreteLimit(n*(b*(1-Mod(n,2))+a*Mod(n,2)),n->Infinity)");
  }

  @Test
  public void testPowersOfRootsOfUnity() {
    check("DiscreteLimit((-1)^(4*n)+1/n, n->Infinity)", //
        "1");
    check("DiscreteLimit(I^(4*n+3)+1/n, n->Infinity)", //
        "-I");
    check("DiscreteLimit((-1)^(3*n)/n, n->Infinity)", //
        "0");
  }
}
