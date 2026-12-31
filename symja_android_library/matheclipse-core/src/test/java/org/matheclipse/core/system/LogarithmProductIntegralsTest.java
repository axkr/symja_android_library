package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Definite integrals of products of logarithms, and of a power over an exponential.
 */
public class LogarithmProductIntegralsTest extends ExprEvaluatorTestCase {

  @Test
  public void testBetaLogarithms() {
    check("Integrate(Log(x)^2*Log(1-x)^2, {x,0,1})", //
        "24-4/3*Pi^2-Pi^4/90-8*Zeta(3)");
    check("Integrate(Log(x)^3*Log(1-x)^2/x, {x,0,1})", //
        "-Pi^6/105+6*Zeta(3)^2");
    check("Integrate(Log(x)^2*Log(1-x)^2/(x*(1-x)), {x,0,1})", //
        "-4/3*Pi^2*Zeta(3)+16*Zeta(5)");
    check("Integrate(x^2*(1-x)*Log(x)*Log(1-x)^2, {x,0,1})", //
        "-1835/3456+13/432*Pi^2+Zeta(3)/6");
  }

  @Test
  public void testScaledLogarithmsOfSines() {
    check("Integrate(Log(2*Sin(t/2))^2, {t,0,Pi})", //
        "Pi^3/12");
    check("Integrate(Log(2*Sin(t/2))^3, {t,0,Pi})", //
        "-3/2*Pi*Zeta(3)");
    check("Integrate(Log(2*Cos(t))^2, {t,0,Pi/2})", //
        "Pi^3/24");
    check("Integrate(Log(3*Sin(t)^2)*Log(Cos(t)), {t,0,Pi/2})", //
        "-Pi^3/24+Pi*Log(2)^2-1/2*Pi*Log(2)*Log(3)");
  }

  @Test
  public void testPowerOverExponential() {
    check("Integrate(x*Log(x)/(E^x-1), {x,0,Infinity})", //
        "Pi^2/6-1/6*EulerGamma*Pi^2+Zeta'(2)");
    check("Integrate(Log(x)/(E^(2*x)+1), {x,0,Infinity})", //
        "-3/4*Log(2)^2");
    check("Integrate(x^2*E^(3*x)/(E^(3*x)-1)^2, {x,0,Infinity})", //
        "Pi^2/81");
    check("Integrate(x*E^(3*x)/(2*E^(3*x)+2)^2, {x,0,Infinity})", //
        "Log(2)/36");
  }

  @Test
  public void testTangentOfDifference() {
    check("Integrate(x*(Sin(x)-Cos(x))/(Sin(x)+Cos(x)), {x,0,Pi/2})", //
        "Catalan-1/4*Pi*Log(2)");
  }
}
