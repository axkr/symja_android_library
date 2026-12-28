package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Lists and matrices with exact numbers, machine numbers and numbers of a higher precision. */
public class MixedPrecisionListTest extends ExprEvaluatorTestCase {

  @Test
  public void testListableKeepsExactElements() {
    // a list which is the value of a function call is treated like a literal list
    check("{-Reverse({2.5,Pi,3}),-{3,Pi,2.5}}", //
        "{{-3,-Pi,-2.5},{-3,-Pi,-2.5}}");
    check("Reverse({2.5,Pi,3})/3", //
        "{1,Pi/3,0.833333}");
    check("Sqrt(Reverse({2.25,Pi,3}))", //
        "{Sqrt(3),Sqrt(Pi),1.5}");
    check("Reverse({{2.5,Pi},{3,4}})*2", //
        "{{6,8},{5.0,2*Pi}}");
  }

  @Test
  public void testListableWithInexactFactor() {
    check("Reverse({2.5,4.5})*Pi", //
        "{14.13717,7.85398}");
    check("Reverse({x,Pi,3})*0.5", //
        "{1.5,1.5708,0.5*x}");
    check("N(Reverse({2.5,Pi,3}))", //
        "{3.0,3.14159,2.5}");
  }

  @Test
  public void testMatrixFunctionOfManyDigits() {
    check("Max(Abs(MatrixFunction(Sin,N({{2,1},{1,3}},30))"
        + "-N(MatrixFunction(Sin,{{2,1},{1,3}}),30)))<10^-28", //
        "True");
    // a machine number makes all of them machine numbers
    check("MatrixFunction(Exp,{{N(1/3,30),2.5},{3,4}})", //
        "{{52.528111651435225,89.25189173446181},\n" //
            + " {107.10227008135423,183.43088619531258}}");
  }

  @Test
  public void testMatrixFunctionOfTinyNumber() {
    // there is no fraction of a reasonable size for it
    check("Head(MatrixFunction(Cos,{{N(10,30)^(-30000),2},{3,4}}))", //
        "MatrixFunction");
  }

  @Test
  public void testPseudoInverseTolerance() {
    check("Normal(PseudoInverse({{1.0,0.0},{0.0,0.001}},Tolerance->0.01))=={{1,0},{0,0}}", //
        "True");
    check("Normal(PseudoInverse({{1.0,0.0},{0.0,0.001}}))=={{1,0},{0,1000}}", //
        "True");
  }

  @Test
  public void testVarianceOfComplexNumbers() {
    check("{Variance({1.5+2.0*I,3.0-I,0.5*I}),Variance({1+2*I,3-I,I})}", //
        "{4.5,14/3}");
  }
}
