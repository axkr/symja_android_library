package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>Eigenvalues</code>, <code>Eigenvectors</code> and <code>Eigensystem</code> of matrices with
 * numbers of more than machine precision.
 */
public class ArbitraryPrecisionEigensystemTest extends ExprEvaluatorTestCase {

  /** The largest residual of all eigenvectors, and the largest distance of their norms to 1. */
  private void checkEigensystem(String matrix, int digits, int vectors) {
    check("m=N(" + matrix + "," + digits + ");{v,u}=Eigensystem(m);w=Select(u,Norm(#)>0&);" //
        + "{Max(Table(Norm(m.u[[k]]-v[[k]]*u[[k]]),{k,Length(v)}))<10^(3-" + digits + ")*Norm(N("
        + matrix + "),\"Frobenius\")," //
        + "Max(Abs(Map(Norm,w)-1))<10^(2-" + digits + "),Length(w)," //
        + "Eigenvalues(m)===v,Eigenvectors(m)===u,Precision(v)}", //
        "{True,True," + vectors + ",True,True," + digits + "}");
  }

  @Test
  public void testRealEigenvalues() {
    check("Eigenvalues(N({{2,1},{5,3}},30))", //
        "{4.79128784747792000329402359686,0.208712152522079996705976403136}");
    check("Eigenvectors(N({{2,1},{5,3}},30))", //
        "{{0.337266922622410974051775326415,0.941409062472211730480820671676}," //
            + "{-0.487444739694829407735427173137,0.87315383853238599841528583186}}");
    checkEigensystem("{{2,1},{5,3}}", 30, 2);
    checkEigensystem("{{1/3,2,-1},{4,1/7,0},{5,-2,3}}", 50, 3);
    checkEigensystem("Table(1/(i+2*j),{i,6},{j,6})", 40, 6);
  }

  @Test
  public void testComplexPairs() {
    check("Eigensystem(N({{0,1},{-1,0}},20))", //
        "{{I*1,I*(-1)}," //
            + "{{0.7071067811865475244,I*0.7071067811865475244}," //
            + "{0.7071067811865475244,I*(-0.7071067811865475244)}}}");
    checkEigensystem("{{1,2},{-3,4}}", 30, 2);
    checkEigensystem("{{2,1,0,0},{0,2,1,0},{1,0,1,0},{0,3,0,1}}", 30, 4);
    // the second value of a pair is the conjugate of the first one
    check("v=Eigenvalues(N({{1,2,0},{-3,4,1},{1,-1,2}},30));v[[1]]===Conjugate(v[[2]])", //
        "True");
  }

  @Test
  public void testComplexMatrix() {
    check("Eigenvalues(N({{1,I},{2,3-I}},25))", //
        "{3,1+I*(-1)}");
    checkEigensystem("{{1,I},{2,3-I}}", 25, 2);
    checkEigensystem("{{I,2-I,0},{3,-I/3,1},{1+I,4,2/7}}", 45, 3);
  }

  @Test
  public void testHermitianMatrix() {
    check("Eigensystem(N({{2,I},{-I,2}},20))", //
        "{{3,1},{{0.7071067811865475244,I*(-0.7071067811865475244)}," //
            + "{0.7071067811865475244,I*0.7071067811865475244}}}");
    check("Eigenvalues(N({{4,2*I,0},{-2*I,1,3},{0,3,-5}},30))", //
        "{-6.30179780072571479421440970038,5.20406921942467555116884370265," //
            + "1.09772858130103924304556599773}");
    checkEigensystem("{{4,2*I,0},{-2*I,1,3},{0,3,-5}}", 30, 3);
    // the eigenvectors of a repeated eigenvalue are orthogonal too
    check("u=Eigenvectors(N({{1,1,1},{1,1,1},{1,1,1}},30));" //
        + "Max(Abs(u.Transpose(u)-IdentityMatrix(3)))<10^-28", //
        "True");
  }

  @Test
  public void testRepeatedEigenvalues() {
    // as many eigenvectors as the null space has, then zero vectors
    check("Eigensystem(N({{3,1},{-1,1}},20))", //
        "{{2,2},{{0.7071067811865475244,-0.7071067811865475244},{0,0}}}");
    checkEigensystem("{{4,1,-1},{2,5,-2},{1,1,2}}", 30, 3);
    checkEigensystem("{{2,-1,0},{1,2,1},{0,1,2}}", 30, 1);
    checkEigensystem("{{7,-3,2},{12,-5,4},{0,0,1}}", 40, 2);
    check("Eigenvalues(N({{2,-1,0},{1,2,1},{0,1,2}},30))", //
        "{2,2,2}");
    // two complex conjugate pairs which are equal
    checkEigensystem("{{0,1,1,0},{-1,0,0,1},{0,0,0,1},{0,0,-1,0}}", 30, 2);
  }

  @Test
  public void testSingularMatrix() {
    check("Eigensystem(N({{1,2},{2,4}},20))", //
        "{{5,0},{{0.44721359549995793928,0.89442719099991587856}," //
            + "{0.89442719099991587856,-0.44721359549995793928}}}");
    check("Eigensystem(N({{0,0},{0,0}},20))", //
        "{{0,0},{{0,1},{1,0}}}");
    check("Eigenvalues(N({{1,1,1},{-1,-1,-1},{0,0,0}},30))", //
        "{0,0,0}");
    // the last digit of the entries decides whether an eigenvalue is zero
    check("Eigenvalues({{N(1/3,30),N(1/7,30)},{N(2/3,30),N(2/7,30)}})", //
        "{0.619047619047619047619047619048,0}");
  }

  @Test
  public void testTriangularMatrix() {
    check("Eigensystem(N({{1,1,1},{0,2,1},{0,0,1}},20))", //
        "{{2,1,1},{{0.7071067811865475244,0.7071067811865475244,0},{1,0,0}," //
            + "{0,-0.7071067811865475244,0.7071067811865475244}}}");
    check("Eigensystem(N({{2,0,0},{1,2,0},{0,0,3}},20))", //
        "{{3,2,2},{{0,0,1},{0,1,0},{0,0,0}}}");
    // the null space of a triple eigenvalue has two dimensions
    checkEigensystem("{{-1,1,1},{0,-1,0},{0,0,-1}}", 30, 2);
  }

  @Test
  public void testEntriesOfDifferentSize() {
    check("Max(Abs(Eigenvalues(N({{10^40,1},{1,1}},30))/{10^40,1}-1))<10^-29", //
        "True");
    // the least precision of the entries
    check("Precision(Eigenvalues({{N(2/3,25),1},{N(1/7,40),3}}))", //
        "25");
  }

  @Test
  public void testCount() {
    check("Eigenvalues(N({{2,1},{5,3}},20),1)", //
        "{4.7912878474779200033}");
    check("Eigenvalues(N({{2,1},{5,3}},20),-1)", //
        "{0.20871215252207999671}");
    check("Eigenvectors(N({{2,1},{5,3}},20),{2})", //
        "{{-0.48744473969482940774,0.87315383853238599842}}");
    check("Length/@Eigensystem(N({{2,1},{5,3}},20),UpTo(5))", //
        "{2,2}");
    check("Length/@Eigensystem(N({{2,1},{5,3}},20),1)", //
        "{1,1}");
  }

  @Test
  public void testMachineNumbersWithHigherPrecision() {
    // a machine number makes the matrix a machine matrix
    check("Eigenvalues({{N(1/3,30),2.5},{3,4}})", //
        "{5.462286655547532,-1.1289533222141983}");
    check("{Max(Abs(Eigenvalues({{1.5,2+I},{3,4}})-Eigenvalues({{3/2,2+I},{3,4}})))<10^-12,N(1/3,20)}", //
        "{True,0.33333333333333333333}");
  }

  @Test
  public void testTimeLimit() {
    check("TimeConstrained(Eigenvalues(N(Table(Mod(i^2+3*i*j+j^3,17)-8,{i,40},{j,40}),200)),1/5)", //
        "$Aborted");
  }

  @Test
  public void testBlockTriangularMatrix() {
    // the eigenvalues 1 and -1 of a block, and the 0 of two blocks of one element
    check("Eigensystem(N({{0,1,0,0},{0,0,0,0},{0,2,0,1},{0,0,1,0}},20))", //
        "{{-1,1,0,0},{{0,0,0.7071067811865475244,-0.7071067811865475244}," //
            + "{0,0,0.7071067811865475244,0.7071067811865475244},{1,0,0,0},{0,0,0,0}}}");
    // the eigenvalue 3 of two blocks, coupled and not coupled
    check("MatrixRank/@{Eigenvectors(N({{1,2,1,0},{2,1,0,0},{0,0,1,2},{0,0,2,1}},25)),"
        + "Eigenvectors(N({{1,2,0,0},{2,1,0,0},{0,0,1,2},{0,0,2,1}},25))}", //
        "{2,4}");
  }

  @Test
  public void testNumericConstants() {
    check("Eigenvalues({{N(1/3,30),Pi},{1,2}})", //
        "{3.12524704490858035310322239837,-0.791913711575247019769889065038}");
    check("Precision(Eigenvalues({{N(1/3,20),Sqrt(2)},{I*E,2}}))", //
        "20");
    // not a number
    check("Eigenvalues({{N(1/3,30),a},{1,2}})", //
        "Eigenvalues(\n" //
            + "{{0.333333333333333333333333333333,a},\n" //
            + " {1,2}})");
  }
}
