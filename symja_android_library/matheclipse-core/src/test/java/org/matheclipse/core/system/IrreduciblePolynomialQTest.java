package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * JUnit Jupiter tests for {@code IrreduciblePolynomialQ}.
 */
public class IrreduciblePolynomialQTest extends ExprEvaluatorTestCase {

  @Test
  public void testConstants() {
    check("IrreduciblePolynomialQ(0)", //
        "False");
    check("IrreduciblePolynomialQ(1)", //
        "False");
    check("IrreduciblePolynomialQ(2)", //
        "False");
    check("IrreduciblePolynomialQ(-3)", //
        "False");
    check("IrreduciblePolynomialQ(2/3)", //
        "False");
    check("IrreduciblePolynomialQ(5)", //
        "False");
  }

  @Test
  public void testUnivariate() {
    check("IrreduciblePolynomialQ(x)", //
        "True");
    check("IrreduciblePolynomialQ(x+1)", //
        "True");
    check("IrreduciblePolynomialQ(x^2+1)", //
        "True");
    check("IrreduciblePolynomialQ(x^2-1)", //
        "False");
    check("IrreduciblePolynomialQ(x^2+2)", //
        "True");
    check("IrreduciblePolynomialQ(x^3-8)", //
        "False");
    check("IrreduciblePolynomialQ(x^3-2)", //
        "True");
    check("IrreduciblePolynomialQ((x-1)^2)", //
        "False");
  }

  @Test
  public void testRationals() {
    check("IrreduciblePolynomialQ(x^2 + 1)", //
        "True");
    check("IrreduciblePolynomialQ(x^2 - 1)", //
        "False");
    check("IrreduciblePolynomialQ(x^2 - 2)", //
        "True");
    check("IrreduciblePolynomialQ(x^4 + 1)", //
        "True");
    check("IrreduciblePolynomialQ((x - 1)^2)", //
        "False");
  }

  @Test
  public void testGaussianIntegers() {
    check("IrreduciblePolynomialQ(x^2 + 1, GaussianIntegers -> True)", //
        "False");
    check("IrreduciblePolynomialQ(x^2 + 2, GaussianIntegers -> True)", //
        "True");
  }

  @Test
  public void testExtension() {
    check("IrreduciblePolynomialQ(x^2 + 1, Extension -> {I})", //
        "False");
    check("IrreduciblePolynomialQ(x^2 - 2, Extension -> {Sqrt(2)})", //
        "False");
  }

  @Test
  public void testExtensionAutomatic() {
    // Sqrt(2) appears as a coefficient => Extension generators = {Sqrt(2)}
    check("IrreduciblePolynomialQ(x^2 - 2*Sqrt(2)*x + 2, Extension -> Automatic)", //
        "False");
    // No algebraic numbers in the polynomial => equivalent to Extension -> None
    check("IrreduciblePolynomialQ(x^2 + 1, Extension -> Automatic)", //
        "True");
  }


  @Test
  public void testExtensionMultivariate() {
    // x^4 - 3 y^2 = (x^2 - Sqrt(3) y)(x^2 + Sqrt(3) y). */
    check("IrreduciblePolynomialQ(x^4 - 3 y^2, Extension -> Sqrt(3))", //
        "False");
    // x^2 - 3 y^2 = (x - Sqrt(3) y)(x + Sqrt(3) y). */
    check("IrreduciblePolynomialQ(x^2 - 3 y^2, Extension -> Sqrt(3))", "False");
    // x^4 - 3 y^4 = (x^2 - Sqrt(3) y^2)(x^2 + Sqrt(3) y^2). */
    check("IrreduciblePolynomialQ(x^4 - 3 y^4, Extension -> Sqrt(3))", "False");
    // x^2 - 2 y^4 stays irreducible over Q(Sqrt(3)) -- Sqrt(2) is not adjoined.
    check("IrreduciblePolynomialQ(x^2 - 2 y^4, Extension -> Sqrt(3))", "True");
    // Combined Listable + multivariate-extension: the headline bug report (`{x^2 - 2 y^4, x^4 - 3
    check("IrreduciblePolynomialQ({x^2 - 2 y^4, x^4 - 3 y^2},  Extension -> Sqrt(3))", //
        "{True,False}");

    // x * y stays reducible via the existing factor path (independent of the extension); the probe
    // must not regress this.
    check("IrreduciblePolynomialQ(x*y, Extension -> Sqrt(3))", //
        "False");

  }

  @Test
  public void testModulus() {
    check("IrreduciblePolynomialQ(x^2 + x + 1, Modulus -> 2)", //
        "True");
    check("IrreduciblePolynomialQ(x^2 + 1, Modulus -> 2)", //
        "False");
  }

  @Test
  public void testMultivariate() {
    check("IrreduciblePolynomialQ(x^2 + y^2)", //
        "True");
    check("IrreduciblePolynomialQ(x^2 + y^2, GaussianIntegers -> True)", //
        "False");
    check("IrreduciblePolynomialQ(x^2 - y^2)", //
        "False");
  }

  @Test
  public void testListable() {
    check("IrreduciblePolynomialQ({x^2 + 1, x^2 - 1, x^2 - 2})", //
        "{True,False,True}");
  }

  @Test
  public void testSqrt() {
    check("IrreduciblePolynomialQ(x^4 - 3 y^2, Extension -> Sqrt(3))", //
        "False");
    check("IrreduciblePolynomialQ(x^2 - 3 y^2, Extension -> Sqrt(3))", //
        "False");
    check("IrreduciblePolynomialQ(x^4 - 3 y^4, Extension -> Sqrt(3))", //
        "False");

    check("IrreduciblePolynomialQ(x^2 - 2 y^4, Extension -> Sqrt(3))", //
        "True");
  }

  @Test
  public void testExtensionAll() {
    check("IrreduciblePolynomialQ(x^2 + y^2, Extension -> All)", //
        "False");
  }

  @Test
  public void testImaginaryUnit() {
    check("IrreduciblePolynomialQ(x^2 + 2*I*x - 1)", //
        "False");
  }

  @Test
  public void testCubeRoot() {
    check("IrreduciblePolynomialQ(x^3 - 3, Extension -> 2^(1/3))", //
        "True");
  }

  @Test
  public void testGaussian() {
    check("IrreduciblePolynomialQ(x^2 + 1, GaussianIntegers -> True)", //
        "False");
    check("IrreduciblePolynomialQ(x^2 + 1, GaussianIntegers -> False)", //
        "True");
    check("IrreduciblePolynomialQ(x^2 + y^2, GaussianIntegers -> True)", //
        "False");
  }

  @Test
  public void testRepeatedFactorOverExtension() {
    // (u+Sqrt(5)*v)^2: the norm of a square is never square-free
    check("IrreduciblePolynomialQ(u^2 + 2*Sqrt(5)*u*v + 5*v^2, Extension -> Automatic)", //
        "False");
    check("IrreduciblePolynomialQ(u^2 + 2*Sqrt(5)*u*v + 5*v^2, Extension -> Sqrt(5))", //
        "False");
    check("IrreduciblePolynomialQ(u^2 + 2*Sqrt(5)*u*v + 7*v^2, Extension -> Automatic)", //
        "True");
  }

  /** The field of all generators counts: it has Sqrt(10) and I*Sqrt(5), too. */
  @Test
  public void testExtensionBySeveralGenerators() {
    check("IrreduciblePolynomialQ(x^2-10*y^2, Extension->{Sqrt(2),Sqrt(5)})", //
        "False");
    check("IrreduciblePolynomialQ(x^2-10, Extension->{Sqrt(2),Sqrt(5)})", //
        "False");
    check("IrreduciblePolynomialQ(x^2+5*y^2, Extension->{I,Sqrt(5)})", //
        "False");
    check("IrreduciblePolynomialQ(x^2+5, Extension->Sqrt(5), GaussianIntegers->True)", //
        "False");
    check("IrreduciblePolynomialQ(Expand((x-Sqrt(3)*y+2)*(x+Sqrt(7)*y-1)), Extension->Automatic)", //
        "False");
    check("IrreduciblePolynomialQ(x^2-3*y^2, Extension->{Sqrt(2),Sqrt(5)})", //
        "True");
    check("IrreduciblePolynomialQ(x^2-Sqrt(3)*y^2+Sqrt(7), Extension->Automatic)", //
        "True");
  }

  /** A field of a large degree: decided by the coprime degrees only. */
  @Test
  public void testExtensionOfLargeDegree() {
    check("IrreduciblePolynomialQ(x^2-5, Extension->3^(1/11))", //
        "True");
    check("IrreduciblePolynomialQ(x^2-30, Extension->{Sqrt(2),Sqrt(3),Sqrt(5),Sqrt(7)})", //
        "False");
  }

  /** Square roots: the quadratic subfields decide, also for a field of a large degree. */
  @Test
  public void testExtensionByManySquareRoots() {
    check("IrreduciblePolynomialQ(x^2-110*y^4, Extension->{Sqrt(2),Sqrt(5),Sqrt(7),Sqrt(11)})", //
        "False");
    check("IrreduciblePolynomialQ(x^2-13*y^4, Extension->{Sqrt(2),Sqrt(5),Sqrt(7),Sqrt(11)})", //
        "True");
    check("IrreduciblePolynomialQ(x^2+x*y+y^2, Extension->{I,Sqrt(2),Sqrt(3),Sqrt(5)})", //
        "False");
    check("IrreduciblePolynomialQ(x^3-x*y^2+5, Extension->{I,Sqrt(2),Sqrt(3),Sqrt(5)})", //
        "True");
  }

  /** Without an extension the radicals in the coefficients are independent quantities. */
  @Test
  public void testRadicalCoefficientsWithoutExtension() {
    check("IrreduciblePolynomialQ(Expand((x-Sqrt(5)*y+1)*(x+Sqrt(11)*y-3)))", //
        "False");
    check("IrreduciblePolynomialQ(Expand((x+Sqrt(2)*y)*(x^2+5^(1/3)*y+1)))", //
        "False");
    check("IrreduciblePolynomialQ(x^2-2*Sqrt(2)*x+2)", //
        "True");
    check("IrreduciblePolynomialQ(Sqrt(5)*x+Sqrt(15)*y)", //
        "True");
    check("IrreduciblePolynomialQ(Expand((x-Sqrt(3)*y)*(x+Sqrt(3)*y)))", //
        "True");
  }

  @Test
  public void testExtensionNotAlgebraic() {
    // message: E is not an explicit algebraic number.
    check("IrreduciblePolynomialQ(x^2+5, Extension->E)", //
        "IrreduciblePolynomialQ(5+x^2,Extension->E)");
    check("IrreduciblePolynomialQ(x^2+5, Extension->{Sqrt(2),a})", //
        "IrreduciblePolynomialQ(5+x^2,Extension->{Sqrt(2),a})");
    check("{IrreduciblePolynomialQ(x^2-5, Extension->GoldenRatio),"
        + "IrreduciblePolynomialQ(x^2-3, Extension->GoldenRatio)}", //
        "{False,True}");
  }

  /** Polynomials which split over a field that the coefficients don't show. */
  @Test
  public void testSplitOverAlgebraicNumbers() {
    check("IrreduciblePolynomialQ(y^4-7*(x^2+3)^2, Extension->All)", //
        "False");
    check("IrreduciblePolynomialQ(x^3-5*(y^2+2)^3, Extension->All)", //
        "False");
    check("IrreduciblePolynomialQ(y^4-3*Sqrt(2)*(x^3+1)^2, Extension->All)", //
        "False");
    check("IrreduciblePolynomialQ(y^4-7*(x^2+3)^3, Extension->All)", //
        "True");
    check("IrreduciblePolynomialQ(Expand((x^2+x*y+z+1)^2-6*(y*z-x)^2), Extension->All)", //
        "False");
    check("IrreduciblePolynomialQ(x^3+y^3+z^3+x*y*z+2, Extension->All)", //
        "True");
  }

  /** Conjugate factors, irreducible over the rationals. */
  @Test
  public void testConjugateFactors() {
    check("p=Expand((x^2+3*y+1)^2-11*(x*y-2)^2); {IrreduciblePolynomialQ(p),"
        + "IrreduciblePolynomialQ(p, Extension->Sqrt(11)), IrreduciblePolynomialQ(p, Extension->All)}", //
        "{True,False,False}");
  }

  /** A polynomial in a linear form is invariant under shifts along the form. */
  @Test
  public void testLinearFormOverExtension() {
    check("IrreduciblePolynomialQ(Expand((x-2*y)^2-5), Extension->Sqrt(5))", //
        "False");
    check("IrreduciblePolynomialQ(Expand((x-2*y+z)^2-5), Extension->Sqrt(5))", //
        "False");
    check("IrreduciblePolynomialQ(Expand((x-2*y)^2-42), Extension->{Sqrt(2),Sqrt(3),Sqrt(7),Sqrt(11)})", //
        "False");
    check("IrreduciblePolynomialQ(Expand((x-2*y+z)^2-7), Extension->Sqrt(5))", //
        "True");
    check("Factor(Expand((x-2*y)^2-5), Extension->Sqrt(5))", //
        "-(Sqrt(5)+x-2*y)*(Sqrt(5)-x+2*y)");
  }

  /** The extension does not hide a factorization modulo a prime number. */
  @Test
  public void testExtensionWithModulus() {
    check("IrreduciblePolynomialQ(x^2-5, Extension->Sqrt(2), Modulus->11)", //
        "False");
    check("IrreduciblePolynomialQ(x^2-5*y^2, Extension->Sqrt(2), Modulus->11)", //
        "False");
    check("IrreduciblePolynomialQ(x^3+x+1, Extension->Sqrt(2), Modulus->5)", //
        "True");
  }

  /** Algebraic numbers without a form in real radicals. */
  @Test
  public void testExtensionByTrigonometricNumbers() {
    check("IrreduciblePolynomialQ(x^2-5, Extension->Cos(Pi/7))", //
        "True");
    check("IrreduciblePolynomialQ(8*x^3-4*x^2-4*x+1, Extension->Cos(Pi/7))", //
        "False");
    check("IrreduciblePolynomialQ(x^2+7, Extension->E^(2*Pi*I/7))", //
        "False");
  }

  /** The degree of the field is the product of coprime degrees. */
  @Test
  public void testExtensionOfCoprimeDegrees() {
    check("IrreduciblePolynomialQ(x^2-7, Extension->{3^(1/3),2^(1/5)})", //
        "True");
    check("IrreduciblePolynomialQ(x^2-y^3, Extension->{3^(1/3),2^(1/5)})", //
        "True");
    check("IrreduciblePolynomialQ(x^5-3, Extension->{I,2^(1/7)})", //
        "True");
  }

  /** <code>11</code> occurs only beside a smaller prime number, in Sqrt(22) and Sqrt(33). */
  @Test
  public void testRadicalsOfCompositeNumbers() {
    check("IrreduciblePolynomialQ(Expand((Sqrt(2)*x+Sqrt(3))*(y+Sqrt(11))))", //
        "False");
    check("IrreduciblePolynomialQ(Expand((x+Sqrt(6))*(y+Sqrt(55))))", //
        "False");
    check("IrreduciblePolynomialQ(x^2+Sqrt(6)*x*y+Sqrt(22)*y^2+Sqrt(33))", //
        "True");
  }

  /** The generators may have a smaller degree modulo a prime number than over the rationals. */
  @Test
  public void testExtensionOfFiniteField() {
    // 3 is 4^2 modulo 13, 5 is no square modulo 13
    check("{IrreduciblePolynomialQ(x^2-5, Extension->Sqrt(3), Modulus->13),"
        + "IrreduciblePolynomialQ(x^2-5, Extension->Sqrt(7), Modulus->13)}", //
        "{True,False}");
    check("{IrreduciblePolynomialQ(x^2+x*y+3*y^2, Extension->Sqrt(3), Modulus->13),"
        + "IrreduciblePolynomialQ(x^3-2, Extension->{Sqrt(3),Sqrt(7)}, Modulus->13),"
        + "IrreduciblePolynomialQ(x^3-2, Extension->4^(1/3), Modulus->13)}", //
        "{True,True,False}");
    check("{IrreduciblePolynomialQ(x^2+1, Extension->I, Modulus->11),"
        + "IrreduciblePolynomialQ(x^3+x+4, Extension->{I,Sqrt(2)}, Modulus->11)}", //
        "{False,True}");
    // t^3-3 is a product of factors of the degrees 1 and 2 modulo 11
    check("IrreduciblePolynomialQ(x^2+1, Extension->3^(1/3), Modulus->11)", //
        "IrreduciblePolynomialQ(1+x^2,Extension->3^(1/3),Modulus->11)");
  }

  /** A transcendental constant is independent of the extension. */
  @Test
  public void testTranscendentalCoefficients() {
    check("{IrreduciblePolynomialQ(x^2-3*Pi, Extension->Sqrt(3)),"
        + "IrreduciblePolynomialQ(x^3-E*x+2, Extension->5^(1/3)),"
        + "IrreduciblePolynomialQ(x^2-Log(5), Extension->{I,Sqrt(7)})}", //
        "{True,True,True}");
    check("{IrreduciblePolynomialQ(x^2-3*Pi^2, Extension->Sqrt(3)),"
        + "IrreduciblePolynomialQ(x^2-3/E^4, Extension->Sqrt(3)),"
        + "IrreduciblePolynomialQ(x^2+Pi^2, Extension->I)}", //
        "{False,False,False}");
    // Pi is a unit
    check("{IrreduciblePolynomialQ(Pi*x^2-5*Pi, Extension->Sqrt(3)),"
        + "IrreduciblePolynomialQ(Expand((Pi+Sqrt(3))*(x^2-5)), Extension->Sqrt(3)),"
        + "IrreduciblePolynomialQ(Pi*x^2-3*Pi, Extension->Sqrt(3))}", //
        "{True,True,False}");
    check("{IrreduciblePolynomialQ(x^2-GoldenRatio, Extension->Sqrt(3)),"
        + "IrreduciblePolynomialQ(x^2-Cos(Pi/9), Extension->Sqrt(3)),"
        + "IrreduciblePolynomialQ(x^2-3*GoldenRatio^2, Extension->Sqrt(3))}", //
        "{True,True,False}");
    // Log(2) and Log(3) are not known to be independent
    check("IrreduciblePolynomialQ(x^2-Log(2)*Log(3), Extension->Sqrt(3))", //
        "IrreduciblePolynomialQ(x^2-Log(2)*Log(3),Extension->Sqrt(3))");
  }
}
