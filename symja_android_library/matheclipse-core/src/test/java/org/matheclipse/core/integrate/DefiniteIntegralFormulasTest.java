package org.matheclipse.core.integrate;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import org.matheclipse.core.system.TestTags;
import org.matheclipse.core.system.ExprEvaluatorTestCase;

/** Definite integrals with a closed form of their own, see {@link DefiniteIntegralFormulas}. */
public class DefiniteIntegralFormulasTest extends ExprEvaluatorTestCase {

  @Test
  public void testPowersOfBinomials() {
    check("Integrate(1/(1+x^7), {x,0,Infinity})", //
        "1/7*Pi*Csc(Pi/7)");
    check("Integrate(x^2/(3+x^9)^2, {x,0,Infinity})", //
        "4/243*Pi/3^(1/6)");
    check("Integrate(Log(x)/(1+x^5), {x,0,Infinity})", //
        "-1/25*Sqrt(14/5+6/Sqrt(5))*Pi^2");
    check("Integrate(1/(1+x^8), {x,-Infinity,Infinity})", //
        "1/4*Pi*Csc(Pi/8)");
    check("Integrate(1/(x^4+a^4), {x,0,Infinity}, Assumptions->a>0)", //
        "Pi/(2*Sqrt(2)*a^3)");
    check("Integrate(1/Sqrt(1-x^5), {x,0,1})", //
        "(Sqrt(Pi)*Gamma(1/5))/(5*Gamma(7/10))");
    check("Integrate(x*Log(x)/Sqrt(4-x^2), {x,0,2})", //
        "-2+4*Log(2)");
    check("Integrate(1/(x^2*Sqrt(x^3-8)), {x,2,Infinity})", //
        "(Sqrt(Pi/2)*Gamma(5/6))/(12*Gamma(4/3))");
  }

  @Test
  public void testSymbolicPowerOfQuadratic() {
    check("Integrate(1/(9+x^2)^a, {x,0,Infinity})", //
        "ConditionalExpression((9^(1/2-a)*Sqrt(Pi)*Gamma(-1/2+a))/(2*Gamma(a)),Re(a)>1/2)");
    check("Integrate(1/(9+x^2)^a, {x,-Infinity,Infinity}, Assumptions->a>2)", //
        "(9^(1/2-a)*Sqrt(Pi)*Gamma(-1/2+a))/Gamma(a)");
  }

  @Test
  public void testCompleteEllipticIntegrals() {
    check("Integrate(1/Sqrt((1-x^2)*(1-x^2/3)), {x,0,1})", //
        "EllipticK(1/3)");
    check("Integrate(Sqrt(9-x^2)/Sqrt(1-x^2), {x,0,1})", //
        "3*EllipticE(1/9)");
    check("Integrate(x^2/Sqrt((4-x^2)*(9-x^2)), {x,0,2})", //
        "3*(-EllipticE(4/9)+EllipticK(4/9))");
  }

  @Test
  public void testLogarithmsOfSineAndCosine() {
    check("Integrate(Sin(x)^2*Log(Cos(x)), {x,0,Pi/2})", //
        "-Pi/8-1/4*Pi*Log(2)");
    check("Integrate(Sqrt(Tan(x))*Log(Tan(x)), {x,0,Pi/2})", //
        "Pi^2/(2*Sqrt(2))");
    check("Integrate(x^3*E^(-2*x^2)*Log(x), {x,0,Infinity})", //
        "1/16*(1-EulerGamma-Log(2))");
  }

  @Test
  public void testProductsOfSinesOverPower() {
    check("Integrate(Sin(x)*Sin(2*x)*Sin(4*x)/x^3, {x,0,Infinity})", //
        "Pi");
    check("Integrate(Sin(x)^3*Cos(2*x)/x^2, {x,0,Infinity})", //
        "-9/8*Log(3)+5/8*Log(5)");
    // x^(-1) at 0
    check("Integrate(Sin(x)^3/x^4, {x,0,Infinity})", //
        "Integrate(Sin(x)^3/x^4,{x,0,Infinity})");
  }

  @Test
  public void testRationalOverPeriod() {
    check("Integrate(1/((5+3*Cos(x))*(3+Sin(x))), {x,0,2*Pi})", //
        "1/194*(27*Pi+5*Sqrt(2)*Pi)");
    check("Integrate(1/((5+3*Cos(x))*(3+Sin(x))), {x,a,a+2*Pi}, Assumptions->Element(a,Reals)) //N", //
        "0.551739");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRationalOverPeriodBesideTheRealAxis() {
    // the poles between the real axis and the path change the value
    check("Integrate(1/((5+3*Cos(x))*(3+Sin(x))), {x,6*I,6*I+2*Pi})", //
        "Integrate(1/((5+3*Cos(x))*(3+Sin(x))),{x,I*6,I*6+2*Pi})");
  }

  @Test
  public void testLaplaceIntegrals() {
    check("Integrate(E^(-3*x)*SinIntegral(2*x), {x,0,Infinity})", //
        "ArcTan(2/3)/3");
    check("Integrate(E^(-x)*BesselJ(0,3*Sqrt(x)), {x,0,Infinity})", //
        "1/E^(9/4)");
    check("Integrate(E^(-2*x)*Erfc(1/Sqrt(x)), {x,0,Infinity})", //
        "1/(2*E^(2*Sqrt(2)))");
  }

  @Test
  public void testFrullani() {
    check("Integrate((E^(-2*x)-1/(1+3*x))/x, {x,0,Infinity})", //
        "-EulerGamma-Log(2)+Log(3)");
    check("Integrate((Sech(x)-Sech(3*x))/x, {x,0,Infinity})", //
        "Log(3)");
    check("Integrate((E^(-x)-2*E^(-2*x))/x, {x,0,Infinity})", //
        "Integrate((-2/E^(2*x)+E^(-x))/x,{x,0,Infinity})");
  }

  @Test
  public void testFrullaniWithPole() {
    check("Integrate((1/(Sinh(x)-3)-1/(Sinh(5*x)-3))/x, {x,0,Infinity})", //
        "Integrate((1/(-3+Sinh(x))-1/(-3+Sinh(5*x)))/x,{x,0,Infinity})");
    // the values around the pole are tiny
    check("Integrate((1/(Sinh(x)-10^7)-1/(Sinh(3*x)-10^7))/x, {x,0,Infinity})", //
        "Integrate((1/(-10000000+Sinh(x))-1/(-10000000+Sinh(3*x)))/x,{x,0,Infinity})");
    check("Integrate((1/(Sinh(x)+3)-1/(Sinh(5*x)+3))/x, {x,0,Infinity})", //
        "Log(5)/3");
  }

  @Test
  public void testSymmetricSums() {
    check("Integrate(1/(1+Tan(x)^(1/3)), {x,0,Pi/2})", //
        "Pi/4");
    check("Integrate(1/(1+2^Cos(x)), {x,0,Pi})", //
        "Pi/2");
    check("Integrate(1/((1+x^2)*(1+x^Pi)), {x,0,Infinity})", //
        "Pi/4");
    // the reflected sums are constant too, but there is a pole
    check("Integrate(1/(1-Tan(x)^3), {x,0,Pi/2})", //
        "Integrate(1/(1-Tan(x)^3),{x,0,Pi/2})");
    check("Integrate(1/((1+x^2)*(1-x^3)), {x,0,Infinity})", //
        "Integrate(1/((1+x^2)*(1-x^3)),{x,0,Infinity})");
  }

  /** The reflected sums are constant up to terms which are tiny beside the others. */
  @Test
  public void testNearlySymmetricSums() {
    check("Integrate(1/x, {x,1,1+10^(-20)})", //
        "Log(100000000000000000001/100000000000000000000)");
    check("Integrate(1+E^(-100)/(1+x), {x,0,1})", //
        "1+Log(2)/E^100");
    check("Integrate(x/(1+x^2), {x,-10^400,10^401}) // N", //
        "2.30259");
  }

  @Test
  public void testLogarithmAndArcTanOverQuadratic() {
    // the antiderivative at the limits gave a complex value
    check("Integrate(Log(a^2+x^2)/(b^2+x^2), {x,0,Infinity}, Assumptions->a>0&&b>0)", //
        "(Pi*Log(a+b))/b");
    check("Integrate(ArcTan(a*x)/(x*(4+x^2)), {x,0,Infinity}, Assumptions->a>0)", //
        "1/8*Pi*Log(1+2*a)");
  }

  @Test
  public void testBetweenSymbolicZeros() {
    check("Integrate(1/Sqrt((x-a)*(b-x)), {x,a,b}, Assumptions->a<b)", //
        "Pi");
    check("Integrate(1/Sqrt((x-a)*(b-x)), {x,a,b})", //
        "ConditionalExpression(Pi,a<b)");
    check("Integrate(Sqrt(a^2-x^2), {x,-a,a})", //
        "1/2*a*Sqrt(a^2)*Pi");
  }

  @Test
  public void testStepFunctions() {
    check("Integrate(Floor(x)/3^x, {x,0,Infinity})", //
        "1/(2*Log(3))");
    check("Integrate(FractionalPart(x)/x^3, {x,1,Infinity})", //
        "1/12*(12-Pi^2)");
    check("Integrate(1/(Sqrt(FractionalPart(x))*3^Floor(x)), {x,0,Infinity})", //
        "3");
    check("Integrate(Floor(x)/b^x, {x,0,Infinity}, Assumptions->b>1)", //
        "1/(-Log(b)+b*Log(b))");
    // it diverges for b<=1
    check("Integrate(Floor(x)/b^x, {x,0,Infinity}, Assumptions->b>0)", //
        "Integrate(Floor(x)/b^x,{x,0,Infinity},Assumptions->b>0)");
    check("Integrate(Floor(x)/b^x, {x,0,Infinity})", //
        "Integrate(Floor(x)/b^x,{x,0,Infinity})");
  }

  @Test
  public void testDivergentStepFunctions() {
    // a pole in every interval between two integers
    check("Integrate(1/((FractionalPart(x)-1/4)^2*3^Floor(x)), {x,0,Infinity})", //
        "Integrate(1/(3^Floor(x)*(1/4-FractionalPart(x))^2),{x,0,Infinity})");
    // a pole far from the lower limit
    check("Integrate(1/((x-81/2)^2*2^Floor(x)), {x,0,Infinity})", //
        "Integrate(1/(2^Floor(x)*(81/2-x)^2),{x,0,Infinity})");
    // the integrals between two integers are 0, but the integral has no limit
    check("Integrate(3-6*FractionalPart(x), {x,2,Infinity})", //
        "Integrate(3-6*FractionalPart(x),{x,2,Infinity})");
  }

  @Test
  public void testComplexPath() {
    // the path passes through the pole 2*I
    check("Integrate(1/(4+x^2), {x,0,3*I})", //
        "Integrate(1/(4+x^2),{x,0,I*3})");
    check("Integrate(1/(4+x^2), {x,0,I})", //
        "I*1/2*ArcTanh(1/2)");
    // the path crosses the branch cut of the antiderivative
    check("Check(Integrate(x^2, {x,0,1+I}), message)", //
        "-2/3+I*2/3");
    check("Integrate(1/(x-5), {x,3-2*I,3+I}) // N", //
        "-0.235002+I*(-1.24905)");
  }

  @Test
  public void testSymbolicPole() {
    check("Integrate(x^(r-1)*Cos(x), {x,0,1}, Assumptions->r<0)", //
        "Integrate(Cos(x)/x^(1-r),{x,0,1},Assumptions->r<0)");
    check("Integrate(x^(s-1)*E^(-x), {x,0,Infinity}, Assumptions->s<0)", //
        "Integrate(1/(E^x*x^(1-s)),{x,0,Infinity},Assumptions->s<0)");
  }

  @Test
  public void testDigitsOfLaterResults() {
    // the comparison with 30 digits doesn't change the digits which are printed
    check("Integrate(1/(1+Tan(x)^(1/3)), {x,0,Pi/2}); N(3/Pi)", //
        "0.95493");
  }

  @Test
  public void testSymbolicExponents() {
    check("Integrate(x^m*(1-x)^k, {x,0,1})", //
        "ConditionalExpression((Gamma(1+k)*Gamma(1+m))/Gamma(2+k+m),Re(m)>-1&&Re(k)>-1)");
    check("Integrate(x^m*(9-x^2)^k, {x,0,3})", //
        "ConditionalExpression((3^(1+2*k+m)*Gamma(1+k)*Gamma(1/2+m/2))/(2*Gamma(3/2+k+m/2)),Re(m)>-\n1&&Re(k)>-1)");
    check("Integrate(x^(r-1)/(1+x^5), {x,0,Infinity})", //
        "ConditionalExpression(1/5*Pi*Csc(1/5*Pi*r),Re(r)>0&&Re(r)<5)");
    check("Integrate(x^(r-1)/(1+x^5), {x,0,Infinity}, Assumptions->0<r<5)", //
        "1/5*Pi*Csc(1/5*Pi*r)");
    check("Integrate(x^m/(3+x^4)^2, {x,0,Infinity})", //
        "ConditionalExpression((Gamma(7/4-m/4)*Gamma(1/4+m/4))/(4*3^(7/4-m/4)),Re(m)>-1&&Re(m)<\n7)");
    check("Integrate(x^3/(1+x^4)^k, {x,0,Infinity})", //
        "ConditionalExpression(1/(4*(-1+k)),Re(k)>1)");
    check("Integrate(x^m*Log(x)^3, {x,0,1})", //
        "ConditionalExpression(-6/(1+m)^4,Re(m)>-1)");
    check("Integrate(x^m*Log(x), {x,0,1}, Assumptions->Element(m,Reals))", //
        "ConditionalExpression(-1/(1+m)^2,m>-1)");
    check("Integrate(x^m/(4+x^2), {x,0,Infinity}, Assumptions->-1<m<1)", //
        "(Pi*Sec(1/2*m*Pi))/2^(2-m)");
    // the integral diverges
    check("Integrate(x^m/(1+x), {x,0,Infinity}, Assumptions->m>1)", //
        "Integrate(x^m/(1+x),{x,0,Infinity},Assumptions->m>1)");
  }

  @Test
  public void testSymbolicConstantOfBinomial() {
    check("Integrate(1/(c+x^6), {x,0,Infinity})", //
        "ConditionalExpression(Pi/(3*c^(5/6)),Re(c)>0||c∉Reals)");
    check("Integrate(1/(c^4+x^4), {x,0,Infinity}, Assumptions->c>0)", //
        "Pi/(2*Sqrt(2)*c^3)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testConditionOfSymbolicPower() {
    check("Integrate(x^m*Cos(2*x), {x,0,1})[[2]]", //
        "Re(m)>-1");
    check("Integrate(x^(m-2)*Exp(x), {x,0,1})[[2]]", //
        "Re(m)>1");
  }

  @Test
  public void testReflectedSumWithoutValueInTheMiddle() {
    check("Integrate(1/(1+3^(1/x)), {x,-2,2})", //
        "2");
    check("Integrate(1/(1+E^(2/(x-1))), {x,-1,3})", //
        "2");
    check("Integrate(5+Sin(1/x), {x,-1,1})", //
        "10");
    check("Integrate(4+1/x^5, {x,-1,1})", //
        "Integrate(4+1/x^5,{x,-1,1})");
  }
}
