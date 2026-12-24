package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>Assuming</code> joins its assumptions with the ones which already hold. */
public class AssumingConjunctionTest extends ExprEvaluatorTestCase {
  @Test
  public void testValueOfAssumptions() {
    check("Assuming({u>1,v<2},$Assumptions)", //
        "u>1&&v<2");
    check("Assuming(u>1,Assuming({v>0,w>3},$Assumptions))", //
        "v>0&&w>3&&u>1");
    check("Assuming(u>1,Assuming(u>1,$Assumptions))", //
        "u>1");
    check("Assuming(u>1,Assuming(u>1&&w>3,$Assumptions))", //
        "u>1&&w>3&&u>1");
    check("{Assuming(u>1,$Assumptions),$Assumptions}", //
        "{u>1,True}");
  }

  @Test
  public void testArgumentAndOuterAssumptions() {
    check("Assuming(u>0,Simplify(Sqrt(u^2*w^2),w<0))", //
        "-u*w");
    check("Assuming(u>0,Refine(Sqrt(u^2*v^2),v>0))", //
        "u*v");
    check("Assuming(u>0,Assuming(v<0,Simplify(Sqrt(u^2*v^2))))", //
        "-u*v");
    check("Simplify(Sqrt(u^2*v^2),v>0)", //
        "Sqrt(u^2)*v");
  }
}
