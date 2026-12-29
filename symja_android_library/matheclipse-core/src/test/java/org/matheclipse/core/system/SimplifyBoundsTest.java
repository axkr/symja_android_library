package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>Simplify</code> merges the bounds of each variable. */
public class SimplifyBoundsTest extends ExprEvaluatorTestCase {

  @Test
  public void testBoundsOfSeveralVariables() {
    check("Simplify(u>4&&v>1&&u>7&&v>5)", //
        "u>7&&v>5");
    check("Simplify(u<4||v>1||u<7)", //
        "u<7||v>1");
    check("Simplify(u>4&&u>7&&u+v>0)", //
        "u>7&&u+v>0");
    check("Simplify(u>4&&u<3&&v>0)", //
        "False");
  }

  @Test
  public void testPolynomialBound() {
    check("Simplify(u^2>9&&u>0&&v<1)", //
        "u>3&&v<1");
    // I^2<9, but I isn't between -3 and 3
    check("Simplify(u^2<9&&u^2<25)", //
        "u^2<9");
  }

  @Test
  public void testBoundsOfExpression() {
    check("Simplify((u>3||u>4)&&v<1)", //
        "u>3&&v<1");
    check("Simplify(g(u)<5&&v>0&&g(u)<=3)", //
        "g(u)<=3&&v>0");
    check("Simplify(Cos(u)>=1/2||Cos(u)>1/4)", //
        "Cos(u)>1/4");
    check("Simplify(g(u)<=3&&g(u)<3)", //
        "g(u)<3");
    // bounds in different directions
    check("Simplify(g(u)<3&&g(u)>1)", //
        "g(u)<3&&g(u)>1");
  }
}
