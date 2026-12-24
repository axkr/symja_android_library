package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Survival and hazard functions far from the center, where the distribution function is 1. */
public class SurvivalTailTest extends ExprEvaluatorTestCase {

  @Test
  public void testSurvivalFunctionTail() {
    check("SurvivalFunction(LogNormalDistribution(0,1/6),8.0)", //
        "5.00558*10^-36");
    check("SurvivalFunction(LaplaceDistribution(0,1),50.0)", //
        "9.64375*10^-23");
    check("SurvivalFunction(StudentTDistribution(3),1000.0)", //
        "1.10265*10^-9");
    check("SurvivalFunction(MaxwellDistribution(2),30.0)", //
        "1.66655*10^-48");
  }

  @Test
  public void testSurvivalFunctionForms() {
    check("SurvivalFunction(LogisticDistribution(0,1),x)", //
        "1/(1+E^x)");
    check("SurvivalFunction(HalfNormalDistribution(2),x)", //
        "Piecewise({{Erfc((2*x)/Sqrt(Pi)),x>0}},1)");
    check("SurvivalFunction(MaxwellDistribution(2),x)", //
        "Piecewise({{(Sqrt(2/Pi)*x)/(2*E^(x^2/8))+Erfc(x/(2*Sqrt(2))),x>0}},1)");
    check("SurvivalFunction(BetaDistribution(2,3),x)", //
        "Piecewise({{-(-1+x)^3*(1+3*x),0<x<1},{0,x>=1}},1)");
  }

  @Test
  public void testHazardFunctionTail() {
    check("HazardFunction(NormalDistribution(0,1),50.0)", //
        "50.019984031905636");
    check("HazardFunction(LogisticDistribution(0,1),100.0)", //
        "1.0");
    check("HazardFunction(LaplaceDistribution(1,2),100.0)", //
        "0.5");
    check("HazardFunction(WeibullDistribution(3,1/3),9.0)", //
        "6561.0");
  }

  @Test
  public void testFRatioSurvivalFunction() {
    check("SurvivalFunction(FRatioDistribution(3,4),x)", //
        "Piecewise({{BetaRegularized(4/(4+3*x),2,3/2),x>0}},1)");
    check("SurvivalFunction(FRatioDistribution(3,4),10.0^8)", //
        "3.33333*10^-16");
    check("SurvivalFunction(FRatioDistribution(3,4),{-1,-1.0,0,Infinity,2.0})", //
        "{1,1.0,1,0,0.256387}");
  }

  /** Outside of the support the density is 0, and so is the hazard. */
  @Test
  public void testHazardFunctionOutsideOfSupport() {
    check("HazardFunction(UniformDistribution({0,1}),{-1,1/2,2,1.5})", //
        "{0,2,0,0.0}");
    check("HazardFunction(BetaDistribution(2,3),{1,1.5})", //
        "{0,0.0}");
    check("HazardFunction(UniformDistribution({0,1}),x)", //
        "Piecewise({{1/(1-x),0<=x<=1}},0)");
    check("HazardFunction(TriangularDistribution({0,2},1),x)", //
        "Piecewise({{(2*x)/(2-x^2),0<=x<=1},{2/(2-x),1<x<=2}},0)");
  }

  /** The density is positive, but neither it nor the survival function has a value. */
  @Test
  public void testHazardFunctionOfUnderflow() {
    check("Quiet(HazardFunction(NormalDistribution(0,1),10.0^200))", //
        "Indeterminate");
  }

  @Test
  public void testMachineUnderflowMessage() {
    check("{Check(Sech(1000.0),lost),Check(Csch(-1000.0),lost),Check(Sech(3.0),lost)}", //
        "{lost,lost,0.0993279}");
    check("Quiet({Sech(1000.0),Csch(1000.0)})", //
        "{0.0,0.0}");
  }
}
