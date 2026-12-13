package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Tests for NProduct function */
public class NProductTest extends ExprEvaluatorTestCase {

  @Test
  public void testNProductFinite() {
    check("NProduct(k, {k, 1, 5})", //
        "120.0");
    check("NProduct(1+1/k, {k, 1, 10})", //
        "11.0");
    check("NProduct(k, {k, 3, 2})", //
        "1.0");
    check("NProduct(f(k), {k, 1, 3})", //
        "NProduct(f(k),{k,1,3})");
    check("NProduct(k, {2, 1, 3})", //
        "NProduct(k,{2,1,3})");
  }

  @Test
  public void testNProductInfinite() {
    // Sinh(Pi)/Pi
    check("NProduct(1+1/k^2, {k, 1, Infinity})", //
        "3.67608");
    check("NProduct(1-1/k^2, {k, 2, Infinity})", //
        "0.5");
    // QPochhammer(-1/2,1/2)
    check("NProduct(1+1/2^k, {k, 1, Infinity})", //
        "2.38423");
    check("NProduct(Exp(1/k!), {k, 0, Infinity})", //
        "15.15426");
  }

  @Test
  public void testOuterValueOfIndex() {
    // the convergence tests evaluate the factor at a symbolic index, not at the outer value:
    // no message
    check("Check(Block({j = 3}, NProduct(1 - 1/(j + 2)^2, {j, 1, Infinity})), $Failed)", //
        "0.666667");
    check("Check(Block({j = 6}, NProduct(1 - (-1)^j/(j + 1), {j, 1, Infinity})), $Failed)", //
        "1.0");
    // the bounds don't see the outer value either: the bound j is no number
    check("Block({j = 4}, NProduct(1 + 1/j, {j, 1, j}))", //
        "NProduct(1+1/j,{j,1,j})");
    // with a working precision: a global value, which no evaluation after the call removes
    check("j = 3; r = NProduct(1 - 1/(j + 2)^2, {j, 1, Infinity}, WorkingPrecision -> 20); "
        + "Clear(j); r", //
        "0.66666666666666666667");
    check("j = 4; r = NProduct(1 + 1/j, {j, 1, j}, WorkingPrecision -> 20); Clear(j); r", //
        "NProduct(1+1/j,{j,1,j},WorkingPrecision->20)");
    // a bound which is no number
    check("NProduct(1 + 1/k^2, {k, 1, n})", //
        "NProduct(1+1/k^2,{k,1,n})");
  }
}
