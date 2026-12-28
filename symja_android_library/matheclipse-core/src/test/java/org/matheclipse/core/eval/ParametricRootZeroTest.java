package org.matheclipse.core.eval;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.interfaces.IAST;

/** Zero tests of expressions with a root of a polynomial with parameters. */
public class ParametricRootZeroTest {

  private static final String ROOT = "Root(7-a+2*#1+#1^5&,1,0)";

  private EvalEngine engine;

  @BeforeEach
  public void setUp() {
    engine = new EvalEngine(true);
    EvalEngine.set(engine);
  }

  private IAST parse(String input) {
    return (IAST) engine.evaluate(engine.parse(input));
  }

  private boolean isZeroAtRoot(String input) {
    return CompareUtil.isZeroAtParametricRoot(parse(input), engine);
  }

  @Test
  public void testDivisibilityShowsZero() {
    assertTrue(isZeroAtRoot("(a*r-1)*(r^5+2*r+7-a) /. r->" + ROOT));
    // a multiple of the polynomial, with a parameter in the quotient
    assertTrue(isZeroAtRoot("Expand((r+b)*(r^5+2*r+7-a)) /. r->" + ROOT));
    assertTrue(isZeroAtRoot("(r-3)*(r^5+2*r+7-a)^2 /. r->" + ROOT));
    assertTrue(isZeroAtRoot("r^3-b*r-c /. r->Root(-c-b*#1+#1^3&,2,0)"));
  }

  @Test
  public void testDivisibilityShowsNothing() {
    assertFalse(isZeroAtRoot("(a*r-1)*(r^5+2*r+8-a) /. r->" + ROOT));
    // the denominator is 0 too
    assertFalse(isZeroAtRoot("(r^5+2*r+7-a)/(r^6+2*r^2+(7-a)*r) /. r->" + ROOT));
    // not a polynomial in the root
    assertFalse(isZeroAtRoot("(Sin(r)-a)*(r^5+2*r+7-a) /. r->" + ROOT));
  }

  @Test
  public void testTimeoutIsNoRefutation() {
    IAST zero = parse("(Sin(r)-a)*(r^5+2*r+7-a) /. r->" + ROOT);
    assertFalse(CompareUtil.isNonzero(zero, 60_000L, engine));
    IAST nonzero = parse("(Sin(r)-a)*(r^5+2*r+8-a) /. r->" + ROOT);
    assertTrue(CompareUtil.isNonzero(nonzero, 60_000L, engine));
    // the values of thousands of terms take longer than the limit: nothing is shown
    IAST slow = parse("(Sum(Sin(k*r),{k,1,1500})-a)*(r^5+2*r+8-a) /. r->" + ROOT);
    assertFalse(CompareUtil.isNonzero(slow, 1L, engine));
  }
}
