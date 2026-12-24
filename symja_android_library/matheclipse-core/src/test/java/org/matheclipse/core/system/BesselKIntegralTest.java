package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Integrals of an exponential and a power of a quadratic polynomial from its zero to <code>Infinity</code>. */
public class BesselKIntegralTest extends ExprEvaluatorTestCase {
  @Test
  public void testInverseRoot() {
    check("Integrate(E^(-s*t)/Sqrt(t^2-9),{t,3,Infinity})", //
        "ConditionalExpression(BesselK(0,3*s),Re(s)>0)");
    check("Integrate(E^(-4*t)/Sqrt(t^2-9),{t,3,Infinity})", //
        "BesselK(0,12)");
    check("Integrate(E^(-s*t)/Sqrt(t^2-b^2),{t,b,Infinity},Assumptions->s>0&&b>0)", //
        "BesselK(0,b*s)");
  }

  @Test
  public void testPowersAndPolynomials() {
    check("Integrate(E^(-s*t)*Sqrt(t^2-4),{t,2,Infinity},Assumptions->s>0)", //
        "(2*BesselK(1,2*s))/s");
    check("Integrate(t^2*E^(-3*t)/Sqrt(t^2-1),{t,1,Infinity})", //
        "BesselK(0,3)+BesselK(1,3)/3");
    check("Integrate(t^4*E^(-2*t)/Sqrt(t^2-1),{t,1,Infinity})", //
        "7/4*BesselK(2,2)");
    check("Chop(N(Integrate(t^4*E^(-2*t)/Sqrt(t^2-1),{t,1,Infinity}))-NIntegrate(t^4*E^(-2*t)/Sqrt(t^2-1),{t,1,Infinity}),10^(-6))", //
        "0");
    check("Integrate(E^(-s*t)*(t^2-1)^(1/4),{t,1,Infinity},Assumptions->s>0)", //
        "(2^(3/4)*BesselK(3/4,s)*Gamma(5/4))/(Sqrt(Pi)*s^(3/4))");
  }

  @Test
  public void testShiftedQuadratic() {
    check("Integrate(E^(-2*t)/Sqrt(t^2+6*t),{t,0,Infinity})", //
        "E^6*BesselK(0,6)");
    check("Chop(N(Integrate((t+3)*E^(-t)*(5*t^2-10*t)^(1/3),{t,2,Infinity}))-NIntegrate((t+3)*E^(-t)*(5*t^2-10*t)^(1/3),{t,2,Infinity}),10^(-6))", //
        "0");
  }

  @Test
  public void testWholeLine() {
    check("Integrate(Cos(s*t)/Sqrt(t^2+9),{t,-Infinity,Infinity},Assumptions->s>0)", //
        "2*BesselK(0,3*s)");
    check("Integrate(E^(-3*Cosh(u)),{u,-Infinity,Infinity})", //
        "2*BesselK(0,3)");
  }

  @Test
  public void testBesselJTimesSum() {
    check("Integrate(BesselJ(0,k)*(E^(-3*k)-E^(-k)),{k,0,Infinity})", //
        "-1/Sqrt(2)+1/Sqrt(10)");
  }

  @Test
  public void testAntiderivativeOfBesselI() {
    check("Integrate(BesselI(0,2*r),r)", //
        "r*HypergeometricPFQ({1/2},{1,3/2},r^2)");
    check("Integrate(BesselI(4,r),r)", //
        "1/1920*r^5*HypergeometricPFQ({5/2},{7/2,5},r^2/4)");
    check("Chop(D(Integrate(r^2*BesselI(1/3,r),r),r)-r^2*BesselI(1/3,r)/.r->1.3)", //
        "0");
  }

  @Test
  public void testFunctionExpand() {
    check("FunctionExpand(BesselK(5/2,3))", //
        "7/3*Sqrt(Pi/2)/(Sqrt(3)*E^3)");
    check("BesselK(5/2,3)", //
        "BesselK(5/2,3)");
  }

  @Test
  public void testDerivativeOfExpIntegralE() {
    check("Derivative(0,1)[ExpIntegralE]", //
        "-ExpIntegralE(-1+#1,#2)&");
    check("Derivative(1,0)[ExpIntegralE]", //
        "-MeijerG({{},{1,1}},{{0,0,1-#1},{}},#2)/#2^(1-#1)&");
    check("D(ExpIntegralE(3,x^2),x)", //
        "-2*x*ExpIntegralE(2,x^2)");
  }
}
