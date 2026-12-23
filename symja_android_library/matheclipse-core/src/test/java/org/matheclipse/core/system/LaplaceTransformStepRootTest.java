package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>LaplaceTransform</code> of roots which start at a step, and its options. */
public class LaplaceTransformStepRootTest extends ExprEvaluatorTestCase {
  @Test
  public void testRootsBehindAStep() {
    check("LaplaceTransform(HeavisideTheta(t-5)/Sqrt(t^2-25),t,s)", //
        "BesselK(0,5*s)");
    check("LaplaceTransform(UnitStep(t-2)*t/Sqrt(t^2-4),t,s)", //
        "2*BesselK(1,2*s)");
    check("LaplaceTransform(HeavisideTheta(t-2)*Sqrt(t^2-4),t,s)", //
        "(2*BesselK(1,2*s))/s");
    check("LaplaceTransform(HeavisideTheta(t-4)/Sqrt((t-3)^2-1),t,s)", //
        "BesselK(0,s)/E^(3*s)");
    check("LaplaceTransform(1/Sqrt(t^2+3*t),t,s)", //
        "E^(3/2*s)*BesselK(0,3/2*s)");
  }

  @Test
  public void testAssumptions() {
    check("LaplaceTransform(HeavisideTheta(t-b)/Sqrt(t^2-b^2),t,s,Assumptions->b>0)", //
        "BesselK(0,b*s)");
    check("LaplaceTransform(HeavisideTheta(t-b)*t^3,t,s,Assumptions->b>0)", //
        "(6/s^4+(6*b)/s^3+(3*b^2)/s^2+b^3/s)/E^(b*s)");
    check("LaplaceTransform(HeavisideTheta(t-b)/Sqrt(t^2-b^2),t,s)", //
        "LaplaceTransform(HeavisideTheta(-b+t)/Sqrt(-b^2+t^2),t,s)");
  }

  @Test
  public void testOptions() {
    check("LaplaceTransform(t^3,t,s,Method->Automatic)", //
        "6/s^4");
    check("LaplaceTransform(t^3,t,s,Foo->1)", //
        "LaplaceTransform(t^3,t,s,foo->1)");
    check("Options(LaplaceTransform)", //
        "{AccuracyGoal->Infinity,Assumptions:>$Assumptions,GenerateConditions->False,Method->"
            + "Automatic,PerformanceGoal:>$PerformanceGoal,PrecisionGoal->Automatic,PrincipalValue-"
            + ">False,WorkingPrecision->Automatic}");
  }
}
