package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Closed forms of finite and infinite products and the options of <code>Product</code>. */
public class ProductClosedFormsAndOptionsTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testIndefiniteProduct() {
    // the quotient of the products up to k+1 and k is the factor
    check("Product(j^j,j)", //
        "Hyperfactorial(-1+j)");
    check("Product(j^j,{j,1,n})", //
        "Hyperfactorial(n)");
    check("Product(j^3,j)", //
        "((-1+j)!)^3");
    check("Product(1-q^j,j)", //
        "QPochhammer(q,q,-1+j)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testGammaOfMultiples() {
    check("Product(Gamma(2*j+b),{j,1,n})", //
        "(2^(n*(b+n))*BarnesG(1+b/2+n)*BarnesG(1/2*(3+b)+n))/(Pi^(n/2)*BarnesG(1/2*(2+b))*BarnesG(\n"//
            + "1/2*(3+b)))");
    check("Product((2*j+1)!,{j,0,n})", //
        "(2^(23/24+2*n+n^2)*Glaisher^(3/2)*Pi^(1/4*(-3-2*n))*BarnesG(2+n)*BarnesG(5/2+n))/E^(\n"//
            + "1/8)");
    check("N(Product((2*j+1)!,{j,0,n})/.n->4)", //
        "1.31682*10^12");
    check("Product((2*j+1)!,{j,0,4})", //
        "1316818944000");
  }

  @Test
  public void testCircularFunctionsOfPartsOfPi() {
    check("Product(Tan(j*Pi/(2*m+1)),{j,1,m})", //
        "Sqrt(1+2*m)");
    check("Product(Cot(j*Pi/(2*m+1)),{j,1,m})", //
        "1/Sqrt(1+2*m)");
    check("Product(Sin(t+j*Pi/m),{j,0,m-1})", //
        "2^(1-m)*Sin(m*t)");
    check("Product(t-E^(2*Pi*I*j/m),{j,0,m-1})", //
        "-1+t^m");
  }

  @Test
  public void testHalvedArguments() {
    check("Product(Cosh(t/2^j),{j,1,n})", //
        "(Csch(t/2^n)*Sinh(t))/2^n");
    check("Product(Cosh(t/2^j),{j,1,Infinity})", //
        "Sinh(t)/t");
    check("Product(Sec(t/2^j),{j,1,n})", //
        "2^n*Csc(t)*Sin(t/2^n)");
    check("Product(1+t^(3^j)+t^(2*3^j),{j,0,n})", //
        "(-1+t^3^(1+n))/(-1+t)");
  }

  @Test
  public void testNegativeLinearFactors() {
    check("Product(Sqrt(-j),{j,1,n})", //
        "I^n*Sqrt(n!)");
    check("Product((-j)^j,{j,1,n})", //
        "I^(n*(1+n))*Hyperfactorial(n)");
    check("Simplify((Product(Sqrt(-j),{j,1,n})/.n->4)-Product(Sqrt(-j),{j,1,4}))", //
        "0");
  }

  @Test
  public void testOptions() {
    check("Product(j^2,{j,1,n},Method->Automatic)", //
        "(n!)^2");
    check("Product(j^2,{j,1,4},Method->\"X\")", //
        "576");
    check("Product(2+1/j,{j,1,Infinity},VerifyConvergence->False)", //
        "Product(2+1/j,{j,1,Infinity},VerifyConvergence->False)");
    check("Product(1+1/j^2,{j,1,Infinity},Regularization->None)", //
        "Sinh(Pi)/Pi");
    check("Options(Product)", //
        "{Assumptions:>$Assumptions,GenerateConditions->False,GeneratedParameters->None,Method->Automatic,Regularization->None,VerifyConvergence->True}");
  }
}
