package org.matheclipse.core.system;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.expression.S;

/** Deeply nested chains of one function. */
@Isolated("a changed built-in symbol makes a deep expression evaluate again, beyond the recursion limit")
public class DeepChainsTest extends ExprEvaluatorTestCase {

  @Override
  @BeforeEach
  public void setUp() {
    super.setUp();
    try {
      // the integration rules are installed in the background; the epoch move at the end of
      // their installation makes every stored expression evaluate once more
      S.Integrate.getEvaluator().await();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  @Test
  public void testDeepChains() {
    // each new element is compared with the last one: the hash codes differ at once
    check("Length(FixedPointList(w, v, 3000))", //
        "3001");
    // the numeric argument test walked all nested lists at every level
    check("Depth(Nest(List, 1, 30000))", //
        "30001");
    check("Nest(w, 0.1+0.2, 30000) === Nest(w, 0.3, 30000)", //
        "True");
    check("Nest(w, 0.1+0.2, 30000) === Nest(w, 0.4, 30000)", //
        "False");
    // the leaves of a chain are counted in a loop
    check("LeafCount(Nest(w, v, 100000))", //
        "100001");
    check("LeafCount(Nest(w, v, 100000), Heads -> False)", //
        "1");
    check("LeafCount(Nest(w, v_, 3000))", //
        "3003");
  }

  @Test
  public void testLongNestList() {
    check("Length(NestList(f, x, 5000))", //
        "5001");
  }
}
