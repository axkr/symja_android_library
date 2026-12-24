package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Integrals of functions of <code>k*Cos(x)</code> and <code>k*Sin(x)</code> over quarter periods. */
public class BesselAngleIntegrationTest extends ExprEvaluatorTestCase {

  @Test
  public void testCosineOfWave() {
    check("Integrate(Cos(k*Cos(t)), {t,0,Pi})", //
        "Pi*BesselJ(0,k)");
    check("Integrate(Cos(5*Sin(t)), {t,0,Pi/2})", //
        "1/2*Pi*BesselJ(0,5)");
    check("Integrate(Cos(5*Sin(t)), {t,3*Pi/2,0})", //
        "-3/2*Pi*BesselJ(0,5)");
    check("Integrate(Cos((u-v)*Cos(4*t)), {t,0,Pi/4})", //
        "1/4*Pi*BesselJ(0,u-v)");
    check("Integrate(c*Cos(k*Cos(t))^2, {t,0,Pi})", //
        "1/2*c*Pi+1/2*c*Pi*BesselJ(0,2*k)");
  }

  @Test
  public void testSineOfWave() {
    check("Integrate(Sin(k*Sin(t)), {t,0,Pi})", //
        "Pi*StruveH(0,k)");
    check("Integrate(Sin(5*Cos(t)), {t,0,Pi})", //
        "0");
    check("Integrate(Sin(5*Sin(t)), {t,Pi/2,2*Pi})", //
        "-1/2*Pi*StruveH(0,5)");
  }

  @Test
  public void testExponentialOfWave() {
    check("Integrate(E^(k*Cos(t)), {t,0,Pi})", //
        "Pi*BesselI(0,k)");
    check("Integrate(E^(k*Sin(t)), {t,0,3/2*Pi})", //
        "1/2*Pi*(3*BesselI(0,k)+StruveL(0,k))");
    check("Integrate(E^(-5*I*Cos(t)), {t,0,Pi/2})", //
        "1/2*Pi*(BesselJ(0,5)-I*StruveH(0,5))");
    check("Integrate(E^(k*Sin(t)^2), {t,0,Pi/2})", //
        "1/2*E^(k/2)*Pi*BesselI(0,k/2)");
    check("Integrate(Cosh(5*Cos(t)), {t,0,Pi/2})", //
        "1/2*Pi*BesselI(0,5)");
  }

  @Test
  public void testTrigonometricPolynomialFactor() {
    check("Integrate(Cos(6*t)*Cos(k*Cos(t)), {t,0,Pi})", //
        "-Pi*BesselJ(6,k)");
    check("Integrate(Sin(3*t)*Sin(k*Sin(t)), {t,0,Pi/2})", //
        "1/2*Pi*BesselJ(3,k)");
    check("Integrate(Cos(4*t-5*Sin(t)), {t,0,Pi})", //
        "Pi*BesselJ(4,5)");
    check("Integrate(Cos(t)*Cos(5*Cos(t)), {t,0,Pi/2})", //
        "1-1/2*Pi*StruveH(1,5)");
    check("Integrate((2+Sin(t))*Cosh(k*Cos(t)), {t,0,Pi/2})", //
        "Pi*BesselI(0,k)+Sinh(k)/k");
    check("Integrate(Cos(t)*Sinh(5*Cos(t)), {t,0,Pi})", //
        "Pi*BesselI(1,5)");
  }

  @Test
  public void testStruveRecurrence() {
    check("Integrate(Cos(2*t)*Sin(3*Cos(t)), {t,0,Pi/2})", //
        "1/6*Pi*(3*StruveH(0,3)-2*StruveH(1,3))");
    check("Integrate(Cos(2*t)*Sin(k*Cos(t)), {t,0,Pi/2})", //
        "1/2*Pi*(StruveH(0,k)+(-2*StruveH(1,k))/k)");
    check("Integrate(Cos(5*t)*Cosh(2*Cos(t)), {t,0,Pi/2})", //
        "17+1/2*Pi*(-30*StruveL(0,2)+43*StruveL(1,2))");
  }

  /** <code>BesselJ(0,k)+BesselJ(2,k)</code> is <code>2/k*BesselJ(1,k)</code>. */
  @Test
  public void testContractedSum() {
    check("Integrate(Sin(t)^2*Cos(k*Cos(t)), {t,0,Pi})", //
        "(Pi*BesselJ(1,k))/k");
    check("Integrate(Sin(t)^6*Cos(7*Cos(t)), {t,0,Pi/2})", //
        "15/686*Pi*BesselJ(3,7)");
    check("Integrate(Sin(t)^4*E^(k*Cos(t)), {t,0,Pi})", //
        "(3*Pi*BesselI(2,k))/k^2");
    // no pairs
    check("Integrate(Cos(t)^2*Cos(k*Cos(t)), {t,0,Pi})", //
        "1/2*Pi*(BesselJ(0,k)-BesselJ(2,k))");
    check("Integrate(r*Sin(t)^2*Cos(r*Cos(t)), {r,0,3}, {t,0,Pi})", //
        "Pi-Pi*BesselJ(0,3)");
  }

  @Test
  public void testShiftedRange() {
    // the integrand has the period Pi
    check("Integrate(Cos(5*Cos(t)), {t,Pi/7,8/7*Pi})", //
        "Pi*BesselJ(0,5)");
    check("Integrate(Cos(k*Sin(t+c)), {t,0,2*Pi})", //
        "2*Pi*BesselJ(0,k)");
    check("Integrate(Cos(u*Cos(t)-v*Sin(t)), {t,0,2*Pi})", //
        "2*Pi*BesselJ(0,Sqrt(u^2+v^2))");
    check("Integrate(E^(I*(u*Cos(t)+v*Sin(t))), {t,0,2*Pi})", //
        "2*Pi*BesselJ(0,Sqrt(u^2+v^2))");
  }

  @Test
  public void testInexactAmplitude() {
    check("Integrate(Cos(2.5*Cos(t)), {t,0,Pi})", //
        "-0.152002");
  }

  @Test
  public void testOuterIntegral() {
    check("Integrate(r*Cos(r*Sin(t)), {r,0,3}, {t,0,Pi/2})", //
        "3/2*Pi*BesselJ(1,3)");
  }

  @Test
  public void testElementaryIntegralKeepsItsForm() {
    check("Integrate(Cos(t)*Cos(5*Sin(t)), {t,0,Pi/2})", //
        "Sin(5)/5");
  }
}
