package org.matheclipse.core.system;

import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Integrals which reach Rubi rules whose text was corrected: a wrong letter, sign or exponent in the
 * right-hand side, a function name which belongs to a neighbouring rule, or a missing condition.
 * Each antiderivative was checked by differentiating it numerically.
 */
@Order(TestTags.LONG_RUNNING_FIRST)
public class RubiRuleCorrectionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testAlgebraicFactors() {
    // the piecewise constant factor is (f*x)^m/x^m
    check("Integrate((f*x)^(1/2)*((3-x^(3/2))/(1+2*x^(3/2)))^(1/3), x)", //
        "-7/2*(Sqrt(f*x)*((3-x^(3/2))/(1+2*x^(3/2)))^(4/3)*Hypergeometric2F1(4/3,2,7/3,(-\n" //
            + "2*(3-x^(3/2)))/(1+2*x^(3/2))))/Sqrt(x)");
    // (d+e*x)^m*(a+b*x+c*x^2)^p with a linear factor of the quadratic: d^(m+IntPart(p))
    check("Integrate((5+x)^(1/3)/(-10+3*x+x^2)^(5/4), x)", //
        "(-4*(5+x)^(1/4)*Hypergeometric2F1(-1/4,11/12,3/4,1/7*(2-x)))/(7^(11/12)*(-10+3*x+x^\n" //
            + "2)^(1/4))");
    // a linear factor without constant term does not reach the rule which divides by a*e+c*d*x
    check("Integrate(x*(1+2*x+x^3)/(3*x+x^2)^(3/2), x)", //
        "-445/12*x/Sqrt(3*x+x^2)-15/4*x^2/Sqrt(3*x+x^2)+x^3/(2*Sqrt(3*x+x^2))+151/8*(Log(\n" //
            + "1+x/Sqrt(x*(3+x)))-Log(1-x/Sqrt(x*(3+x))))");
    // x^m*(a1+b1*x^n)^p*(a2+b2*x^n)^p with a2*b1+a1*b2==0
    check("Integrate(x^3/((-2+x^(3/2))^(1/3)*(3+3/2*x^(3/2))^(1/3)), x)", //
        "(-(2/3)^(1/3)*x^4*Hypergeometric2F1(4/3,2,7/3,-x^3/((2-x^(3/2))*(2+x^(3/2)))))/((-\n" //
            + "2+x^(3/2))^(4/3)*(2+x^(3/2))^(4/3))");
  }

  @Test
  public void testLogarithmOfSquareRoot() {
    // Log(d+e*x+f*Sqrt(a+c*x^2)) needs a!=0
    check("Integrate(Log(2*x+Sqrt(4*x^2)), x)", //
        "-x+x*Log(2*x+2*Sqrt(x^2))");
    check("Integrate(x^(3/2)*Log(2*x+Sqrt(4*x^2)), x)", //
        "-4/25*x^(5/2)+2/5*x^(5/2)*Log(2*x+2*Sqrt(x^2))");
    check("Integrate(Sqrt(2+6*x)*Erf(Log(1+3*x)), x)", //
        "2/9*Sqrt(2)*(E^(9/16)*Erf(1/4*(3-4*Log(1+3*x)))+(1+3*x)^(3/2)*Erf(Log(1+3*x)))");
  }

  @Test
  public void testInverseHyperbolicCotangent() {
    check("Integrate(x/((4-x^2)*ArcCoth(x/2)^3), x)", //
        "-x/(4*ArcCoth(x/2)^2)+Integrate(1/ArcCoth(x/2)^2,x)/4");
    check("Integrate(x*Sqrt(ArcCoth(x/2))/(4-x^2), x)", //
        "1/3*x*ArcCoth(x/2)^(3/2)-Integrate(ArcCoth(x/2)^(3/2),x)/3");
    check("Integrate(1/(Sqrt(3+4*x^2)*ArcCoth(2*x/Sqrt(3+4*x^2))), x)", //
        "Log(ArcCoth((2*x)/Sqrt(3+4*x^2)))/2");
    check("Integrate(ArcCoth(2*x/Sqrt(3+4*x^2))^3/Sqrt(3+4*x^2), x)", //
        "ArcCoth((2*x)/Sqrt(3+4*x^2))^4/8");
  }

  @Test
  public void testSecantTrinomials() {
    check("Integrate(Sin(x)^5*(1+3*Sec(x)^2+2*Sec(x)^4)^2, x)", //
        "-2*Cos(x)-4/3*Cos(x)^3-Cos(x)^5/5+1/105*(60+84*Cos(x)^2-245*Cos(x)^4-840*Cos(x)^\n" //
            + "6)*Sec(x)^7");
    check("Integrate(Cos(x)^5*(1+3*Csc(x)^2+2*Csc(x)^4)^2, x)", //
        "2*Sin(x)+4/3*Sin(x)^3+Sin(x)^5/5+1/105*Csc(x)^7*(-60-84*Sin(x)^2+245*Sin(x)^4+\n" //
            + "840*Sin(x)^6)");
    check("Integrate(Tan(x)^5*(1+3*Sec(x)^2+2*Sec(x)^4)^2, x)", //
        "-Log(Cos(x))+1/120*(40+48*Cos(x)^2-105*Cos(x)^4-160*Cos(x)^6+60*Cos(x)^8+240*Cos(x)^\n" //
            + "10)*Sec(x)^12");
  }

  @Test
  public void testProductLog() {
    check("Integrate(ProductLog(1+2*x)/(3+3*ProductLog(1+2*x)), x)", //
        "x/3+(-1-2*x)/(6*ProductLog(1+2*x))");
  }

  @Test
  public void testExponentDependsOnVariable() {
    // the hypergeometric form and the factors in front of the integral need constant exponents
    check("Integrate((1+x)^(1/3)*(1-x^2)^x, x)", //
        "Integrate((1+x)^(1/3)*(1-x^2)^x,x)");
    check("Integrate((2+x)^(1/3)*(4-x^2)^x, x)", //
        "Integrate((2+x)^(1/3)*(4-x^2)^x,x)");
    check("Integrate((2+x)^(1/3)*(-4+x^2)^x, x)", //
        "Integrate((2+x)^(1/3)*(-4+x^2)^x,x)");
    check("Integrate((2+x)^(1/3)*(6+5*x+x^2)^x, x)", //
        "Integrate((2+x)^(1/3)*(6+5*x+x^2)^x,x)");
    check("Integrate((-2+x)^(1/3)*(6-5*x+x^2)^x, x)", //
        "Integrate((-2+x)^(1/3)*(6-5*x+x^2)^x,x)");
    check("Integrate(x^(1/3)*(2*x+3*x^2)^x, x)", //
        "Integrate(x^(1/3)*(2*x+3*x^2)^x,x)");
    check("Integrate((1+2*x)^x*(3+x)^x, x)", //
        "Integrate((3+x)^x*(1+2*x)^x,x)");
    check("Integrate((1+x)^x*Sqrt(2+3*x), x)", //
        "Integrate((1+x)^x*Sqrt(2+3*x),x)");
    check("Integrate((5+2*x)^(3*x)/(3+x), x)", //
        "Integrate((5+2*x)^(3*x)/(3+x),x)");
    check("Integrate(ArcTanh(Tanh(x))^(2*x)/(3+x), x)", //
        "Integrate(ArcTanh(Tanh(x))^(2*x)/(3+x),x)");
    check("Integrate(Log(x)*PolyLog(2,x^(2*x))/x, x)", //
        "Integrate((Log(x)*PolyLog(2,x^(2*x)))/x,x)");
  }

  @Test
  public void testConstantExponent() {
    check("Integrate((2+x)^(1/3)*(4-x^2)^(1/5), x)", //
        "-5/3*2^(1/15)*(2-x)^(6/5)*Hypergeometric2F1(-8/15,6/5,11/5,1/4*(2-x))");
    check("Integrate((1+x)^m*(2+3*x)^n, x)", //
        "((2+3*x)^(1+n)*Hypergeometric2F1(-m,1+n,2+n,-2-3*x))/(3^(1+m)*(1+n))");
  }

  @Test
  public void testFresnelPower() {
    // the cosine is even, so that the factor is 1/b for both signs of d in Cos(d*x^2)
    check("Integrate(Cosh(Pi*x^2)*FresnelC((1-I)*x)^2, x)", //
        "(1/6+I*1/6)*FresnelC((1-I)*x)^3");
    check("Integrate(Cos(9/2*Pi*x^2)*FresnelC(3*x)^3, x)", //
        "FresnelC(3*x)^4/12");
  }

  @Test
  public void testZetaOfZero() {
    // Zeta(0,u) is 1/2-u
    check("Integrate(Zeta(0,2+x)/(1+x)^2, x)", //
        "1/(2*(1+x))-Log(1+x)");
    check("Integrate(Zeta(0,x)/x^2, x)", //
        "-1/(2*x)-Log(x)");
    check("Integrate(Zeta(0,2+x)/Sqrt(1+x), x)", //
        "-Sqrt(1+x)-2/3*(1+x)^(3/2)");
    check("Integrate(Cos(x)*Zeta(0,1+x^2), x)", //
        "-2*x*Cos(x)+3/2*Sin(x)-x^2*Sin(x)");
    check("Integrate(Zeta(0,2+x)/(1+x)^2, {x,0,3})", //
        "-3/8-Log(4)");
    // the rule for a negative power goes from s to s+1
    check("Integrate(Zeta(-1,2+x)/(1+x)^3, x)", //
        "1/(4*(1+x))-Log(1+x)/2-Zeta(-1,2+x)/(2*(1+x)^2)");
    check("Integrate(Zeta(s,2+x)/(1+x)^2, x)", //
        "-s*Integrate(Zeta(1+s,2+x)/(1+x),x)-Zeta(s,2+x)/(1+x)");
  }

  @Test
  public void testSineOfDoubledAngle() {
    // (e*Cos(x))^(1-p)*(f*Sin(x))^(-1-p)*(g*Sin(2*x))^p has a logarithm instead of a power
    check("Integrate(Cos(x)^(2/3)*Sin(2*x)^(1/3)/Sin(x)^(4/3), x)", //
        "(Log(Sin(x))*Sin(2*x)^(1/3))/(Cos(x)^(1/3)*Sin(x)^(1/3))");
    check("Integrate(Sin(x)^(3/2)/(Sqrt(Cos(x))*Sqrt(Sin(2*x))), x)", //
        "(-Sqrt(Cos(x))*Log(Cos(x))*Sqrt(Sin(x)))/Sqrt(Sin(2*x))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHyperbolicCotangentTrinomials() {
    // Sin(I*x) has the free factor I, whose power stands in front of the substituted integral
    checkDerivative("Coth(x)*(2+3*Csch(x)+Csch(x)^2)");
    checkDerivative("Coth(x)*(2+3*Csch(x)^2+Csch(x)^4)");
    checkDerivative("Coth(1+2*x)^3/(2+5*Csch(1+2*x)+Csch(1+2*x)^2)");
    checkDerivative("Tanh(x)/(2+3*Csch(x)^2+Csch(x)^4)");
    checkDerivative("Coth(x)/(2+5*Sinh(x)^2+Sinh(x)^4)");
    checkDerivative("Coth(x)^3*(2+3*Sinh(x)^2+Sinh(x)^4)");
    checkDerivative("Coth(x)*Sqrt(2+5*Sinh(x)^2+Sinh(x)^4)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testCosecantPowerFactor() {
    // (a+b*Csc(x))^m*(d*Csc(x))^n with a^2==b^2 and a*d/b<0: the factor is a^(2-n)
    checkDerivative("(2-2*Sec(x))^(1/3)*Sec(x)^(1/3)");
    checkDerivative("(3-3*Sec(x))^(1/3)*Sqrt(Sec(x))");
    checkDerivative("(4-4*Csc(x))^(1/3)/Csc(x)^(1/3)");
    checkDerivative("(2+2*Csc(x))^(1/3)*(-3*Csc(x))^(1/3)", "x->-3/10");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSecantTimesCosine() {
    // the rule for (c*Csc(x))^m*(d*Sin(x))^n does not apply to the secant and the cosine
    checkDerivative("Sec(x)^(1/3)*Sqrt(Cos(x))*(2+Sin(x))");
    checkDerivative("Sqrt(2*Sec(x))*(3*Cos(x))^(1/3)*Sin(x)^3");
    checkDerivative("(2*Sec(x))^a*(3*Cos(x))^b*Sin(x)^2", "{a->1/3,b->3/5,x->2/5}");
    checkDerivative("(2*Csc(x))^(1/3)*Sqrt(3*Sin(x))*(1+2*Cos(x))");
  }

  /** The difference between the derivative of the antiderivative and the integrand at x=7/5. */
  private void checkDerivative(String integrand) {
    checkDerivative(integrand, "x->7/5");
  }

  /** The difference between the derivative of the antiderivative and the integrand at a point. */
  private void checkDerivative(String integrand, String point) {
    check("Chop(N(D(Integrate(" + integrand + ", x), x)-(" + integrand + ") /. " + point
        + ", 30), 10^-12)", //
        "0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testConstantFactorInPower() {
    // the free factor -1 of -Cot(x) stays inside the fractional power
    checkDerivative("Sqrt(Cot(x))*(2+Cos(x)^6)");
    checkDerivative("Cot(x)^(1/3)*(3-Cos(x)^6)");
    // the factor f of the power (f*x)^m
    checkDerivative("Sqrt(f*x)*ArcTanh(2*x)/(1-4*x^2)^(7/4)", "{f->3,x->1/5}");
    checkDerivative("ArcTanh(x)/((f*x)^(3/2)*(1-x^2)^(3/4))", "{f->3,x->1/5}");
    checkDerivative("ArcCoth(x)/((f*x)^(3/2)*(1-x^2)^(3/4))", "{f->3,x->1/5}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDerivativeIsTheIntegrand() {
    // the exponent of ArcCoth must not depend on x
    check("Integrate(x*ArcCoth(2*x)^x/(1-4*x^2), x)", //
        "-Integrate(ArcCoth(2*x)^x/(-1+2*x),x)/4-Integrate(ArcCoth(2*x)^x/(1+2*x),x)/4");
    // substituted powers of f*x
    checkDerivative("Sqrt(3*x)*(1+2*x^3)^(1/3)/(5+x^6)");
    checkDerivative("(3*x)^(1/3)*Sqrt(1+2*x^2)/(3+x^2+x^4)");
    checkDerivative("(3*x)^(1/3)*Sqrt(1+2*x^2)/(3+x^4)");
    checkDerivative("x^(1/2)*(1+x^3)^(1/3)*(2+x^3)^(1/4)*(5+7*x^3)");
    checkDerivative("x^(1/2)*(1+x^2)^(1/3)*(2+x^2)^(1/4)*(5+7*x^2)^2");
    // exponentials of inverse tangents of a + b*x
    checkDerivative("(-5-4*x-x^2)^(1/3)*E^ArcTan(2+x)");
    checkDerivative("(-5-4*x-x^2)^(1/3)*E^ArcCot(2+x)");
    checkDerivative("(-8/9+2/3*x+x^2)^(1/3)*E^ArcTanh(1/3+x)");
    checkDerivative("(-8/9+2/3*x+x^2)^(1/3)*E^ArcCoth(1/3+x)");
    // ArcCot and ArcCoth are different functions
    checkDerivative("x^3*E^ArcCot(3*x)");
    checkDerivative("x^(1/3)*E^ArcCot(2*x)");
    checkDerivative("E^(I/3*ArcCoth(2+3*x))/x^2");
    checkDerivative("(1+x)^(1/2)*E^ArcCoth(1+3*x)");
    checkDerivative("(2+I/x)^(1/3)*E^(2*I*ArcTan(2*x))");
    checkDerivative("ArcCot(2*x)^2*Log(1+2*I*x)/(3+12*x^2)");
    // trigonometric trinomials
    checkDerivative("Cos(x)^5*(2+Cot(x)^2+3*Tan(x)^4)^2");
    checkDerivative("Sin(x)^2/(Cos(x)^(1/3)*Sin(2*x)^(2/3))");
    checkDerivative("Cos(x)^3/(Sin(x)^(1/3)*Sin(2*x)^(2/3))");
    checkDerivative("(2+3*Csc(x))^2*(5*(3*Csc(x))^(5/2))^(1/3)");
    checkDerivative("(6+5*x)^2*Erf(2*Log(1+3*x))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHyperbolicTrinomials() {
    // Tan(I*x) and Cot(I*x) have the free factors I and -I, which the substituted trinomial keeps
    checkDerivative("Sinh(x)^2/(1+4*Sinh(x)^2+2*Sinh(x)^4)");
    checkDerivative("Cosh(1+2*x)^4/(1+4*Cosh(1+2*x)^2+2*Cosh(1+2*x)^4)");
    checkDerivative("Cosh(x)^2/(2+5*Sinh(x)^2+Sinh(x)^4)");
    checkDerivative("Sinh(x)^4/(1+4*Cosh(x)^2+2*Cosh(x)^4)");
    checkDerivative("Tanh(x)^4/(1+4*Sinh(x)^2+2*Sinh(x)^4)");
    checkDerivative("Coth(x)^2/(2+5*Cosh(x)^2+Cosh(x)^4)");
    checkDerivative("Cosh(x)/(2+5*Tanh(x)^2+Tanh(x)^4)");
    checkDerivative("Sinh(x)/(2+5*Coth(x)^2+Coth(x)^4)");
    checkDerivative("Tan(x)^2/(2+5*Sin(x)^2+Sin(x)^4)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSquareTrinomials() {
    // a+b*u^n+c*u^(2*n) with b^2==4*a*c
    checkDerivative("Sqrt(9+6*Sin(x)^(7/2)+Sin(x)^7)");
    checkDerivative("Sqrt(9+6*Cos(x)^(7/2)+Cos(x)^7)");
    checkDerivative("Sqrt(9+6*Sec(x)^(5/2)+Sec(x)^5)");
    checkDerivative("Sqrt(9+6*Csc(x)^(5/2)+Csc(x)^5)");
  }
}
