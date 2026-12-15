package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>Reduce</code> over the default domain of inequalities in which a variable occurs only
 * inside a non-algebraic function: the variable is complex, the function value is real.
 */
public class ReduceRealStandInTest extends ExprEvaluatorTestCase {

  @Test
  public void testNonAlgebraicOccurrence() {
    check("Reduce(2^(x+1) > 2^x)", //
        "2^x<2^(1+x)");
    check("Reduce(Cos(x) < -3)", //
        "Cos(x)<-3");
    check("Reduce(E^x-1 > E^x)", //
        "False");
    check("Reduce(Sinh(x) > 0)", //
        "Sinh(x)>0");
    check("Reduce(Cos(x) > y, {x,y})", //
        "Cos(x)>y");
    // each disjunct needs only its own subterm to be real
    check("Reduce(Cosh(x) < -1 || Sinh(x) > 4)", //
        "Cosh(x)<-1||Sinh(x)>4");
  }

  @Test
  public void testAlgebraicOccurrence() {
    check("Reduce(Log(x) < 0)", //
        "x>0&&x<1");
    check("Reduce(x^4 > -2)", //
        "x∈Reals");
    check("Reduce(x+Cos(x) > 0 && x < -2)", //
        "x<-2&&x+Cos(x)>0");
    check("Reduce(E^x > 3, x, Reals)", //
        "x>Log(3)");
  }

}
