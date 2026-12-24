package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>FindRoot</code> with complex start values and functions without a derivative. */
public class ComplexRootSearchTest extends ExprEvaluatorTestCase {
  @Test
  public void testFunctionWithoutDerivative() {
    check("Module({f},f(z_?NumericQ):=z^2+2*z+5;FindRoot(f(z),{z,1.0*I}))", //
        "{z->-1.0+I*2.0}");
    check("Module({f},f(z_?NumericQ):=z^3-2;FindRoot(f(z),{z,-1.0+1.0*I}))", //
        "{z->-0.629961+I*1.09112}");
    check("Module({f},f(z_?NumericQ):=z^2-7;FindRoot(f(z),{z,2}))", //
        "{z->2.64575}");
  }

  @Test
  public void testTwoStartValues() {
    check("FindRoot(x^2-3*I,{x,1+I,2+I})", //
        "{x->1.22474+I*1.22474}");
    check("FindRoot(E^x-2,{x,1,I})", //
        "{x->0.693147}");
  }

  @Test
  public void testWorkingPrecision() {
    check("FindRoot(x^2+6,{x,I,2*I},WorkingPrecision->25)", //
        "{x->I*2.449489742783178098197284}");
  }

  @Test
  public void testSystem() {
    check("Chop({x,y}/.FindRoot({x^2+y^2+3,x-2*y},{{x,I},{y,1}}))", //
        "{I*1.54919,I*0.774597}");
  }

  @Test
  public void testNotNumeric() {
    check("FindRoot(x^2+a,{x,1})", //
        "FindRoot(x^2+a,{x,1})");
    check("FindRoot({x+a,y},{{x,1},{y,2}})", //
        "FindRoot({x+a,y},{{x,1},{y,2}})");
  }
}
