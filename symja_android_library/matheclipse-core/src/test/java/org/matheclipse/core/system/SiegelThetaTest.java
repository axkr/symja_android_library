package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The Riemann theta function SiegelTheta. */
public class SiegelThetaTest extends ExprEvaluatorTestCase {

  @Test
  public void testOneDimension() {
    check("Chop(SiegelTheta({{0.4+0.6*I}},{0.3+0.2*I})-EllipticTheta(3,Pi*(0.3+0.2*I),Exp"
        + "(I*Pi*(0.4+0.6*I))),10^(-12))", //
        "0");
    // the transformed sum converges for a small imaginary part
    check("Abs(SiegelTheta({{0.002*I}},{0.0})-1/Sqrt(0.002))<10^(-10)", //
        "True");
  }

  @Test
  public void testDefinition() {
    check("ww={{0.2+0.9*I,0.1-0.3*I},{0.1-0.3*I,-0.4+0.8*I}}; "
        + "zz={0.21+0.1*I,-0.3+0.6*I}; "
        + "Abs(SiegelTheta(ww,zz)-Sum(Exp(Pi*I*({a1,b1}.ww.{a1,b1}+2*{a1,b1}.zz)),{a1,-9,"
        + "9},{b1,-9,9}))<10^(-11)", //
        "True");
    // characteristics
    check("ww={{0.2+0.9*I,0.1-0.3*I},{0.1-0.3*I,-0.4+0.8*I}}; "
        + "zz={0.21+0.1*I,-0.3+0.6*I}; aa={0.3,0.4}; bb={0.2,-0.1}; "
        + "Abs(SiegelTheta({aa,bb},ww,zz)-Sum(Exp(Pi*I*(({a1,b1}+aa).ww.({a1,b1}+aa)+2*({"
        + "a1,b1}+aa).(zz+bb))),{a1,-9,9},{b1,-9,9}))<10^(-11)", //
        "True");
  }

  @Test
  public void testQuasiPeriods() {
    check("ww={{0.2+0.9*I,0.1-0.3*I},{0.1-0.3*I,-0.4+0.8*I}}; "
        + "zz={0.21+0.1*I,-0.3+0.6*I}; mm={1,-2}; "
        + "{Abs(SiegelTheta(ww,zz+mm)-SiegelTheta(ww,zz))<10^(-11), "
        + "Abs(SiegelTheta(ww,zz+ww.mm)/(Exp(-Pi*I*(mm.ww.mm+2*mm.zz))*SiegelTheta(ww,zz)"
        + ")-1)<10^(-10)}", //
        "{True,True}");
  }

  @Test
  public void testDiagonalMatrixIsProduct() {
    check("Abs(SiegelTheta(DiagonalMatrix({0.8*I,1.1*I,0.7*I}),{0.1,0.2,0.3})-EllipticThe"
        + "ta(3,0.1*Pi,Exp(-0.8*Pi))*EllipticTheta(3,0.2*Pi,Exp(-1.1*Pi))*EllipticTheta(3"
        + ",0.3*Pi,Exp(-0.7*Pi)))<10^(-12)", //
        "True");
  }

  @Test
  public void testPrecision() {
    check("Abs(N(SiegelTheta({{I}},{0}),40)-N(Pi^(1/4)/Gamma(3/4),40))<10^(-36)", //
        "True");
    check("SiegelTheta({{I}},{0})", //
        "SiegelTheta({{I}},{0})");
  }

  @Test
  public void testInvalidArguments() {
    check("SiegelTheta({{-1.0*I}},{0.1})", //
        "SiegelTheta({{I*(-1.0)}},{0.1})");
    check("SiegelTheta({{I,0},{0,I}},{0.1})", //
        "SiegelTheta({{I,0},{0,I}},{0.1})");
  }

  @Test
  public void testSparseArrays() {
    check("SiegelTheta(SparseArray({{1,1}->1.5*I,{2,2}->I},{2,2}),SparseArray({0.3,0.1}))"
        + "==SiegelTheta({{1.5*I,0},{0,I}},{0.3,0.1})", //
        "True");
  }
}
