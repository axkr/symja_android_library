package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>FourierTransform</code> of steps and rational functions, and the options of the Fourier transforms. */
public class FourierTransformOptionsTest extends ExprEvaluatorTestCase {
  @Test
  public void testStepFunctions() {
    check("FourierTransform(t^3*E^(-2*t)*HeavisideTheta(t),t,w)", //
        "(3*Sqrt(2))/(Sqrt(Pi)*(I*2+w)^4)");
    check("FourierTransform(E^(3*t)*HeavisideTheta(2-t),t,w)", //
        "E^(6+I*2*w)/(Sqrt(2*Pi)*(3+I*w))");
    check("FourierTransform(UnitStep(t-3),t,w)", //
        "(E^(I*3*w)*(I/w+Pi*DiracDelta(w)))/Sqrt(2*Pi)");
    check("FourierTransform(E^(2*t)*HeavisideTheta(t),t,w)", //
        "FourierTransform(E^(2*t)*HeavisideTheta(t),t,w)");
  }

  @Test
  public void testAbsKernel() {
    check("FourierTransform(Abs(t)^5,t,w)", //
        "(-120*Sqrt(2))/(Sqrt(Pi)*w^6)");
    check("FourierTransform(Abs(t)^(3/2),t,w)", //
        "-3/(4*Abs(w)^(5/2))");
    check("FourierTransform(Abs(t)^(-1/3),t,w)", //
        "Gamma(2/3)/(Sqrt(2*Pi)*Abs(w)^(2/3))");
    check("FourierTransform(t^2*E^(-3*Abs(t)),t,w)", //
        "(-18*Sqrt(2)*(-3+w^2))/(Sqrt(Pi)*(9+w^2)^3)");
    check("FourierTransform(Abs(t)*E^(-a*Abs(t)),t,w,Assumptions->a>0)", //
        "(Sqrt(2)*(a^2-w^2))/(Sqrt(Pi)*(a^2+w^2)^2)");
  }

  @Test
  public void testPowersOfQuadratic() {
    check("FourierTransform(1/(9+t^2)^2,t,w)", //
        "(Sqrt(Pi)*(1+3*Abs(w)))/(54*Sqrt(2)*E^(3*Abs(w)))");
    check("FourierTransform(t/(4+t^2)^2,t,w)", //
        "(I*1/4*Sqrt(Pi)*Abs(w)*Sign(w))/(Sqrt(2)*E^(2*Abs(w)))");
  }

  @Test
  public void testDiracDeltaDerivatives() {
    check("FourierTransform(t^3,t,w,FourierParameters->{0,3})", //
        "I*1/81*Sqrt(6*Pi)*Derivative(3)[DiracDelta][w]");
    check("InverseFourierTransform(w^3,w,t)", //
        "-I*Sqrt(2*Pi)*Derivative(3)[DiracDelta][t]");
  }

  @Test
  public void testParameters() {
    check("FourierTransform(E^(-2*t^2),t,w,FourierParameters->{1,-1})", //
        "Sqrt(Pi/2)/E^(w^2/8)");
    check("FourierSinTransform(E^(-3*t),t,w,FourierParameters->{1,1})", //
        "(2*w)/(9+w^2)");
    check("FourierCosTransform(E^(-3*t),t,w,FourierParameters->{-1,1})", //
        "3/(Pi*(9+w^2))");
    check("InverseFourierSinTransform(w/(4+w^2),w,t,FourierParameters->{1,1})", //
        "1/(2*E^(2*t))");
  }

  @Test
  public void testAssumptions() {
    check("FourierTransform(E^(-a*t^2),t,w,FourierParameters->{1,-1},Assumptions->a>0)", //
        "Sqrt(Pi)/(Sqrt(a)*E^(w^2/(4*a)))");
    check("FourierCosTransform(E^(-a*t),t,w,Assumptions->a>0)", //
        "(a*Sqrt(2/Pi))/(a^2+w^2)");
  }

  @Test
  public void testSeveralVariables() {
    check("FourierTransform(E^(-2*x^2-Abs(y)),{x,y},{u,v})", //
        "1/(E^(u^2/8)*Sqrt(2*Pi)*(1+v^2))");
    check("FourierCosTransform(E^(-2*x-3*y),{x,y},{u,v})", //
        "12/(Pi*(4+u^2)*(9+v^2))");
  }

  @Test
  public void testUnknownOption() {
    check("FourierTransform(E^(-t^2),t,w,Foo->1)", //
        "FourierTransform(E^(-t^2),t,w,foo->1)");
    check("Options(FourierSinTransform)", //
        "{AccuracyGoal->Infinity,Assumptions:>$Assumptions,FourierParameters->{0,1},GenerateC"
            + "onditions->False,Method->Automatic,PerformanceGoal:>$PerformanceGoal,PrecisionGoal->"
            + "Automatic,WorkingPrecision->Automatic}");
  }

  @Test
  public void testGrowingFunctions() {
    check("FourierTransform(Abs(t)*E^(2*Abs(t)),t,w)", //
        "FourierTransform(E^(2*Abs(t))*Abs(t),t,w)");
    check("FourierTransform(E^(3*Abs(t)),t,w)", //
        "FourierTransform(E^(3*Abs(t)),t,w)");
    check("FourierTransform(t^2*E^(-a*Abs(t)),t,w,Assumptions->a<0)", //
        "FourierTransform(t^2/E^(a*Abs(t)),t,w,Assumptions->a<0)");
    check("FourierTransform(UnitStep(t)*E^(a*t),t,w,Assumptions->a>0)", //
        "FourierTransform(E^(a*t)*UnitStep(t),t,w,Assumptions->a>0)");
    check("FourierTransform(t*UnitStep(t)*E^(a*t),t,w,Assumptions->a>0)", //
        "FourierTransform(E^(a*t)*t*UnitStep(t),t,w,Assumptions->a>0)");
    check("FourierTransform(UnitStep(t)*E^(a*t),t,w,Assumptions->a<0)", //
        "-1/(Sqrt(2*Pi)*(a+I*w))");
    check("Assuming(a>0,FourierTransform(UnitStep(t)*E^(a*t),t,w))", //
        "FourierTransform(E^(a*t)*UnitStep(t),t,w)");
  }

  @Test
  public void testRealPoles() {
    check("FourierTransform(1/(a+t^2)^3,t,w,Assumptions->a<0)", //
        "FourierTransform(1/(a+t^2)^3,t,w,Assumptions->a<0)");
    check("FourierTransform(1/(a+t^2)^2,t,w,Assumptions->a>0)", //
        "(Sqrt(Pi)*(1+Sqrt(a)*Abs(w)))/(2*Sqrt(2)*a^(3/2)*E^(Sqrt(a)*Abs(w)))");
  }

  @Test
  public void testFrequenciesNamedLikeVariables() {
    check("FourierTransform(E^(-x^2-y^2),{x,y},{y,x})", //
        "E^(1/4*(-x^2-y^2))/2");
    check("InverseFourierTransform(E^(-x^2-2*y^2),{x,y},{y,x})", //
        "E^(1/8*(-x^2-2*y^2))/(2*Sqrt(2))");
    check("FourierCosTransform(E^(-x-2*y),{x,y},{y,x})", //
        "4/(Pi*(4+x^2)*(1+y^2))");
    check("FourierSinTransform(E^(-x-2*y),{x,y},{y,x})", //
        "(2*x*y)/(Pi*(4+x^2)*(1+y^2))");
  }
}
