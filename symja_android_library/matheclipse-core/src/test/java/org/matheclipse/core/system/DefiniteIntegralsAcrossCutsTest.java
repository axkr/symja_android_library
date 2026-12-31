package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Definite integrals whose antiderivative has a branch cut or whose poles move with a parameter.
 */
public class DefiniteIntegralsAcrossCutsTest extends ExprEvaluatorTestCase {

  @Test
  public void testLogIntegral() {
    check("Integrate(1/Log(x),{x,-2,1/3})", //
        "I*Pi-LogIntegral(-2)+LogIntegral(1/3)");
    check("Integrate(1/Log(2*x),{x,-2,1/3})", //
        "I*1/2*Pi-LogIntegral(-4)/2+LogIntegral(2/3)/2");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testExponentialOverLinear() {
    check("Integrate(E^(-2*x)/(x+c),{x,0,Infinity})", //
        "ConditionalExpression(E^(2*c)*ExpIntegralE(1,2*c),c∉Reals||c>0)");
    check("Integrate(Log(1+c*x)*E^(-2*x),{x,0,Infinity},Assumptions->c<0)", //
        "I*1/2*E^(2/c)*Pi-1/2*E^(2/c)*ExpIntegralEi(-2/c)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testLogarithmOfQuadratic() {
    check("Integrate(Log(1+4*c^2*x^2)*E^(-x),{x,0,Infinity},Assumptions->Element(c,Reals))", //
        "ExpIntegralE(1,(-I*1/2)/Abs(c))/E^((I*1/2)/Abs(c))+E^((I*1/2)/Abs(c))*ExpIntegralE(\n"
            + "1,(I*1/2)/Abs(c))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRealFormOfArcTan() {
    check("Integrate(1/(x^2+6*c*x+4),{x,0,Infinity},Assumptions->c>1)", //
        "ArcTanh(Sqrt(-4+9*c^2)/(3*c))/Sqrt(-4+9*c^2)");
    // the condition is always true
    check("Integrate(1/(x^2+2*c*x+1),{x,-Infinity,Infinity},"
        + "Assumptions->Element(c,Reals)&&c^2<1)", //
        "Pi/Sqrt(1-c^2)");
  }

  @Test
  public void testNonRealPoles() {
    check("Integrate(1/(x-2*I*c),{x,-1,3},Assumptions->c>0)", //
        "Log(-3+I*2*c)-Log(1+I*2*c)");
    check("Integrate(1/(x+c-2*I),{x,0,2},Assumptions->Element(c,Reals))", //
        "Log(-2+I*2-c)-Log(I*2-c)");
    check("Integrate(Log(c-2*I*x),{x,-1,2},Assumptions->c<0)", //
        "-3-c*Pi+Log(I*2+c)-I*1/2*c*Log(I*2+c)+2*Log(-I*4+c)+I*1/2*c*Log(-I*4+c)");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testArcSinAcrossTheCut() {
    check("Integrate(1/Sqrt((x-2*I)^2+2),{x,-1,2})", //
        "-2*ArcCosh(Sqrt(2))-I*ArcSin((1+I)*Sqrt(2))+ArcSinh((1+I*2)/Sqrt(2))");
  }

  @Test
  public void testDivergentErfc() {
    check("Integrate(Erfc(c*x),{x,0,Infinity},Assumptions->c<0)", //
        "Integrate(Erfc(c*x),{x,0,Infinity},Assumptions->c<0)");
    check("Integrate(Erfc(c*x),{x,0,Infinity},Assumptions->c>0)", //
        "1/(c*Sqrt(Pi))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testHarmonicNumbers() {
    check("Integrate((1-t^c)/(1-t),{t,0,1},Assumptions->c>0)", //
        "EulerGamma+PolyGamma(0,1+c)");
    check("Integrate((1-t^c)/(1-t),{t,0,1})", //
        "ConditionalExpression(EulerGamma+PolyGamma(0,1+c),Re(c)>-1)");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testStepFunctions() {
    check("Integrate(Floor(2/x),{x,1/2,2})", //
        "13/6");
    check("Integrate(x*Floor(Log(x)),{x,1,9})", //
        "81-E^2/2-E^4/2");
    check("Integrate(Ceiling(Sqrt(x)),{x,1,7})", //
        "15");
    check("Integrate(Mod(E^x,3),{x,0,2})", //
        "-13+E^2+3*Log(3)+3*Log(6)");
    check("Integrate(FractionalPart(1/x),{x,1/4,1})", //
        "-13/12+Log(4)");
    // infinitely many jumps
    check("Integrate(Floor(1/x),{x,-1,2})", //
        "Integrate(Floor(1/x),{x,-1,2})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDivergentExpIntegral() {
    // the integrand tends to I*Pi
    check("Integrate(ExpIntegralEi(2*I*c-x),{x,0,Infinity},Assumptions->c>0)", //
        "Integrate(ExpIntegralEi(I*2*c-x),{x,0,Infinity},Assumptions->c>0)");
    check("Integrate(x*ExpIntegralEi(I*c-3*x),{x,0,Infinity},Assumptions->c>0)", //
        "Integrate(x*ExpIntegralEi(I*c-3*x),{x,0,Infinity},Assumptions->c>0)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInverseFunctionsAcrossSymbolicCut() {
    // the segment crosses the cut at x==0
    checkAgainstQuadrature("ArcSin(c+2*I*x)", "{x,-1,1}", "c<-1", "-5/2");
    checkAgainstQuadrature("ArcTanh(c+I*x)", "{x,-2,3}", "c>1", "7/3");
    checkAgainstQuadrature("ArcTanh(c-I*x)", "{x,-1,2}", "c<-1", "-9/5");
  }

  private void checkAgainstQuadrature(String f, String range, String assumption, String value) {
    final String bounds = range.replace("{x,", "").replace("}", "");
    check("With({v=Integrate(" + f + "," + range + ",Assumptions->" + assumption + ")}," //
        + "{FreeQ(v,Integrate),Abs(N(v/.c->" + value + ")-NIntegrate(" + f + "/.c->" + value //
        + ",{x," + bounds.replace(",", ",0,") + "}))<10^-6})", //
        "{True,True}");
  }
}
