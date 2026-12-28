package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Eigenvalues and eigenvectors of complex machine matrices with more than 20 rows. */
public class ComplexEigenvaluesTest extends ExprEvaluatorTestCase {

  /** The eigenvalues of the matrix are the 23 roots of x^23==1-2*I. */
  private static final String MATRIX =
      "m=N(Table(If(i==j+1,1,If(i==1&&j==23,1-2*I,0)),{i,23},{j,23}));";

  @Test
  public void testEigenvalues() {
    check(MATRIX + "e=Eigenvalues(m);{Length(e),Max(Abs(e^23-(1-2*I)))<10^(-10)}", //
        "{23,True}");
  }

  @Test
  public void testLargestEigenvalues() {
    check(MATRIX + "Abs(Eigenvalues(m,2)^23-(1-2*I))<10^(-10)//Thread", //
        "{True,True}");
  }

  @Test
  public void testEigensystem() {
    check(MATRIX + "{e,v}=Eigensystem(m);Max(Abs(Flatten(m.Transpose(v)-Transpose(v).DiagonalMatrix(e))))<10^(-10)", //
        "True");
  }

  @Test
  public void testEigenvectors() {
    check(MATRIX + "v=Eigenvectors(m);Max(Abs(Table(Norm(m.w)-5^(1/46),{w,v})))<10^(-10)", //
        "True");
  }
}
