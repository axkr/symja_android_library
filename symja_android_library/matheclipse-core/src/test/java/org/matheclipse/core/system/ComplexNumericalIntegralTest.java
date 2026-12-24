package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>NIntegrate</code> of integrands with break points, branch points and complex values. */
public class ComplexNumericalIntegralTest extends ExprEvaluatorTestCase {
  @Test
  public void testBreakPointsOfConditions() {
    check("NIntegrate(If(E^x<5/2,1,0),{x,0,1})", //
        "0.916291");
    check("NIntegrate(If(x^3<1/7,2,x),{x,0,1})", //
        "1.40888");
    check("NIntegrate(Which(x<1/4,1,x<3/5,x,True,x^2),{x,0,1})", //
        "0.660083");
    check("NIntegrate(UnitStep(Cos(x)-1/5)*E^(-x),{x,0,Infinity})", //
        "0.752633");
    check("NIntegrate(Sign(Sin(4*x)-1/3),{x,0,2})", //
        "-0.0805517");
    check("NIntegrate(Abs(Cos(x)-x/2),{x,0,3})", //
        "3.29303");
  }

  @Test
  public void testComplexBranches() {
    check("NIntegrate(If(x<2/7,I,3),{x,0,1})", //
        "2.14286+I*0.285714");
    check("NIntegrate(If(x+y<1/3,I,2),{x,0,1},{y,0,1})", //
        "1.88889+I*0.0555556");
    check("NIntegrate(Which(x<1/4,2*I,x<1/2,1,True,-I),{x,0,1})", //
        "0.25");
  }

  @Test
  public void testBranchPointsOfRootsAndLogarithms() {
    check("NIntegrate(Sqrt(x-2/3),{x,0,1})", //
        "0.1283+I*0.362887");
    check("NIntegrate((x-2/5)^(1/3),{x,0,1})", //
        "0.490066+I*0.191428");
    check("NIntegrate(Log(x-3/20),{x,0,1})", //
        "-1.42271+I*0.471239");
    check("NIntegrate(Sqrt(x+y-3/2),{x,0,1},{y,0,1})", //
        "0.0471405+I*0.640566");
  }

  @Test
  public void testInfiniteEndOfPrincipalValue() {
    check("NIntegrate(E^(-2*x)/(x-1),{x,0,1,Infinity},Method->\"PrincipalValue\")", //
        "-0.670483");
  }

  @Test
  public void testLogarithmOfAProduct() {
    check("TimeConstrained(NIntegrate(Log(x*y),{x,-1,0},{y,0,1}),20)", //
        "-2.0+I*3.14159");
    check("TimeConstrained(NIntegrate(Im(Log(x*y)),{x,-1,0},{y,1,2}),20)", //
        "3.14159");
  }
}
