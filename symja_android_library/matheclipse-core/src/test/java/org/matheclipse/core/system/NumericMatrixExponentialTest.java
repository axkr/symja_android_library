package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>MatrixExp</code> of inexact matrices. */
public class NumericMatrixExponentialTest extends ExprEvaluatorTestCase {
  @Test
  public void testMachineNumbers() {
    check("MatrixExp({{0.0,2.0},{-2.0,0.0}})", //
        "{{-0.416147,0.909297},\n {-0.909297,-0.416147}}");
    check("MatrixExp({{1.5,0},{0,-2}})", //
        "{{4.48169,0.0},\n {0.0,0.135335}}");
    check("MatrixExp({{3.5}})", //
        "{{33.11545}}");
    check("MatrixExp({{0.0,1.0},{0.0,0.0}})", //
        "{{1.0,1.0},\n {0.0,1.0}}");
    check("MatrixExp({{0.25,y},{0,2}})", //
        "{{1.28403,3.48859*y},\n {0.0,7.38906}}");
    check("MatrixExp({{1,y},{0,2}})", //
        "{{E,(-1+E)*E*y},\n {0,E^2}}");
  }

  @Test
  public void testDefectiveMatrix() {
    check("MatrixExp({{2.0,1.0},{1.0*10^(-18),2.0}})", //
        "{{7.38906,7.38906},\n {7.38906*10^-18,7.38906}}");
  }

  @Test
  public void testLargeNorm() {
    check("MatrixExp({{100.0,2.0},{3.0,-400.0}})[[1,1]]/E^(100.012)", //
        "0.999976");
  }

  @Test
  public void testComplexMachineNumbers() {
    check("Max(Abs(MatrixExp({{1.0,2.0*I},{0.5,-1.0}})-N(MatrixExp({{1,2*I},{1/2,-1}}))))<10^(-13)", //
        "True");
  }

  @Test
  public void testArbitraryPrecision() {
    check("Max(Abs(MatrixExp(N({{2,1},{3,-4}},30))-N(MatrixExp({{2,1},{3,-4}}),30)))<10^(-26)", //
        "True");
    check("Precision(MatrixExp(N({{2,1},{3,-4}},30)))>25", //
        "True");
    check("Abs(MatrixExp(N({{0,0,1},{1,0,0},{0,1,0}},30))[[1,1]]-N((E+2*E^(-1/2)*Cos(Sqrt(3)/2))/3,30))<10^(-26)", //
        "True");
  }

  @Test
  public void testInputForm() {
    check("InputForm(MatrixExp({{100.0,0.0,0.0},{0.0,1.0,0.0},{0.0,0.0,0.0}}))", //
        "{{2.688117141817812`*^43,0.0`,0.0`},\n {0.0`,2.718281828459033`,0.0`},\n {0.0`,0.0`,"
            + "0.9999999999999982`}}");
  }

  @Test
  public void testBeyondTheDoubleRange() {
    check("MatrixExp({{1000.0,1},{0,1}})", //
        "{{1.970071114017*10^434,1.972043157174221*10^431},\n" //
            + " {0.0,2.71828}}");
    check("FreeQ(MatrixExp({{1000.0+1000*I,1},{0,1}}),Indeterminate|DirectedInfinity(_))", //
        "True");
  }

  @Test
  public void testInexactZeros() {
    check("MatrixExp({{0``20,1},{0,0}})-{{1,1},{0,1}}//Chop", //
        "{{0,0},{0,0}}");
    check("Precision(MatrixExp({{0``20,1},{0,0}}))", //
        "20");
  }
}
