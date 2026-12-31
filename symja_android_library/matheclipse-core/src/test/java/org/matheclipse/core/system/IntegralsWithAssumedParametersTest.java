package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Definite integrals whose parameters are integers, real or complex numbers by the assumptions, and
 * the options of <code>Integrate</code>.
 */
public class IntegralsWithAssumedParametersTest extends ExprEvaluatorTestCase {

  @Test
  public void testSpecialIntegers() {
    // the value 0 is wrong for k==0 and for k==3, the form for a real k shows these
    check("Integrate(Cos(2*k*x),{x,0,Pi},Assumptions->Element(k,Integers))", //
        "Sin(2*k*Pi)/(2*k)");
    check("Integrate(Sin(3*x)*Sin(k*x),{x,0,Pi},Assumptions->Element(k,Integers))", //
        "(-3*Sin(k*Pi))/((-3+k)*(3+k))");
    check("Integrate(E^(I*k*x),{x,-Pi,Pi},Assumptions->Element(k,Integers))", //
        "I/(E^(I*k*Pi)*k)+(-I*E^(I*k*Pi))/k");
  }

  @Test
  public void testWithoutSpecialIntegers() {
    check("Integrate(Cos(2*k*x),{x,0,Pi},Assumptions->Element(k,Integers)&&k>=1)", //
        "0");
    check("Integrate(Sin(3*x)*Sin(k*x),{x,0,Pi},Assumptions->Element(k,Integers)&&k>3)", //
        "0");
  }

  @Test
  public void testComplexParameterOnTheLine() {
    check("Integrate(1/(x^2+4*c^2),{x,-Infinity,Infinity},Assumptions->Re(c)<0)", //
        "-Pi/(2*c)");
    check("Integrate(1/((x^2+9)*(x-c)),{x,-Infinity,Infinity},Assumptions->Im(c)>0)", //
        "-Pi/(3*(I*3+c))");
    check("Integrate(1/((x^2+9)*(x-c)),{x,-Infinity,Infinity},Assumptions->Im(c)<0)", //
        "Pi/(I*9-3*c)");
    check("Integrate(1/((x^2+9)*(x-2+I)),{x,-Infinity,Infinity})", //
        "(-1/30-I*1/15)*Pi");
    check("Integrate(x^(b-1)/(x+2*c),{x,0,Infinity},Assumptions->0<b<1&&Im(c)>0)", //
        "(Pi*Csc(b*Pi))/(2^(1-b)*c^(1-b))");
  }

  @Test
  public void testPolesOffTheRealAxis() {
    check("Integrate(1/(x-3*I*c),{x,-2,5},Assumptions->Element(c,Reals))", //
        "ConditionalExpression(Log(-5+I*3*c)-Log(2+I*3*c),c<0||c>0)");
    check("Integrate(1/(x-3*I*c)^2,{x,-2,5},Assumptions->Element(c,Reals))", //
        "ConditionalExpression(-7/(10+I*9*c+9*c^2),c<0||c>0)");
  }

  @Test
  public void testErfcCondition() {
    // Re(c^2)>0 holds for c==-1 too, where the integral diverges
    check("Integrate(Erfc(3*c*x),{x,0,Infinity})", //
        "ConditionalExpression(1/(3*c*Sqrt(Pi)),Re(c^2)>0&&Re(c)>0)");
    check("Integrate(x^2*Erfc(c*x),{x,0,Infinity})", //
        "ConditionalExpression(1/(3*c^3*Sqrt(Pi)),Re(c^2)>0&&Re(c)>0)");
  }

  @Test
  public void testExponentialOverLinear() {
    check("Integrate(E^(-3*x)/(x-c),{x,0,Infinity},Assumptions->Im(c)<0)", //
        "ExpIntegralE(1,-3*c)/E^(3*c)");
    check("Integrate(E^(-b*x)/(x+5),{x,0,Infinity})", //
        "ConditionalExpression(E^(5*b)*ExpIntegralE(1,5*b),Re(b)>0)");
    check("Integrate(E^(-b*x)/(2*x+3),{x,0,Infinity})", //
        "ConditionalExpression(1/2*E^(3/2*b)*ExpIntegralE(1,3/2*b),Re(b)>0)");
  }

  @Test
  public void testBreakPointBetweenSymbolicLimits() {
    check("Integrate(Abs(x-1),{x,a,b},Assumptions->a<1&&b>1)", //
        "1-a+a^2/2-b+b^2/2");
    check("Integrate(Abs(x-1),{x,a,b},Assumptions->a>1&&b>a)", //
        "a-a^2/2-b+b^2/2");
    check("Integrate(Sign(x),{x,a,b},Assumptions->a<0&&b>0)", //
        "a+b");
    check("Integrate(Abs(x-1),{x,a,b},Assumptions->a<b)", //
        "Integrate(Abs(-1+x),{x,a,b},Assumptions->a<b)");
  }

  @Test
  public void testPrincipalValueOfEvenFunction() {
    check("Integrate(1/(x^2+a),{x,-Infinity,Infinity},Assumptions->a<0,PrincipalValue->True)", //
        "0");
  }

  @Test
  public void testContradictoryAssumptions() {
    check("Integrate(E^(-p*x),{x,0,Infinity},Assumptions->p>2&&p<1)", //
        "Integrate(E^(-p*x),{x,0,Infinity},Assumptions->p>2&&p<1)");
    check("Integrate(E^(-p*x),{x,0,Infinity},Assumptions->False)", //
        "Integrate(E^(-p*x),{x,0,Infinity},Assumptions->False)");
  }

  @Test
  public void testGeneratedParameters() {
    check("Integrate(3*x^2,x,GeneratedParameters->C)", //
        "x^3+C(1)");
    check("Integrate(Cos(x),x,GeneratedParameters->K)", //
        "K(1)+Sin(x)");
    check("Integrate(3*x^2,{x,0,2},GeneratedParameters->C)", //
        "8");
    check("Integrate(3*x^2,x,GeneratedParameters->None)", //
        "x^3");
  }

  @Test
  public void testLimitsWithoutDirection() {
    check("Integrate(x^2,{x,Indeterminate,2})", //
        "Indeterminate");
    check("Integrate(1/(4+x^2),{x,1,ComplexInfinity})", //
        "Integrate(1/(4+x^2),{x,1,ComplexInfinity})");
  }

  @Test
  public void testAssumedImaginaryPart() {
    check("Refine(Element(c,Reals),Im(c)>2)", //
        "False");
    check("Refine(NotElement(c,Reals),Im(c)<0)", //
        "True");
    check("Refine(Element(c,Reals),Im(c)>-1)", //
        "c∈Reals");
  }

  @Test
  public void testPolesOnBothSides() {
    check("Integrate(1/((x-c)*(x+c)),{x,-Infinity,Infinity},Assumptions->Im(c)>0)", //
        "(I*Pi)/c");
    check("Integrate(1/((x-c)*(x+c)),{x,-Infinity,Infinity},Assumptions->Im(c)<0)", //
        "(-I*Pi)/c");
    // the side of each pole is open
    check("Integrate(1/((x-c)*(x+c)),{x,-Infinity,Infinity},Assumptions->Im(c)!=0)", //
        "Integrate(1/((-c+x)*(c+x)),{x,-Infinity,Infinity},Assumptions->Im(c)!=0)");
  }

  @Test
  public void testPoleCrossesTheLine() {
    // the pole c-2*I is real for Im(c)==2
    check("Integrate(1/((x-c)^2+4),{x,-Infinity,Infinity},Assumptions->Im(c)>0)", //
        "Integrate(1/(4+(-c+x)^2),{x,-Infinity,Infinity},Assumptions->Im(c)>0)");
    check("Integrate(1/((x-c)^2+4),{x,-Infinity,Infinity},Assumptions->Im(c)>2)", //
        "0");
    check("Integrate(1/((x-c)^2+4),{x,-Infinity,Infinity},Assumptions->0<Im(c)<2)", //
        "Pi/2");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPolesOfQuarticCrossTheLine() {
    check("Integrate(x^2/(x^4+16*c^4),{x,-Infinity,Infinity},Assumptions->Im(c)>0)", //
        "Integrate(x^2/(16*c^4+x^4),{x,-Infinity,Infinity},Assumptions->Im(c)>0)");
  }

  @Test
  public void testImaginaryPoleWithoutAssumptions() {
    check("Integrate(1/(x-3*I*c),{x,-2,5})", //
        "ConditionalExpression(Log(-5+I*3*c)-Log(2+I*3*c),c<0||c>0)");
    check("Integrate(1/(3*x+I*c),{x,-1,1})/.{{c->2.0},{c->-2.0}}", //
        "{I*(-0.6551958154982194),I*0.6551958154982194}");
  }

  @Test
  public void testOrthogonality() {
    check("Integrate(Sin(2*n*x)*Sin(2*m*x),{x,0,Pi},"
        + "Assumptions->Element(n|m,Integers)&&0<m<n)", //
        "0");
    check("Integrate(Cos(n*x)*Cos(m*x),{x,-Pi,Pi},"
        + "Assumptions->Element(n|m,Integers)&&m!=n&&m>0&&n>0)", //
        "0");
    // m==-n is allowed
    check("Integrate(Cos(n*x)*Cos(m*x),{x,-Pi,Pi},"
        + "Assumptions->Element(n|m,Integers)&&m!=n)", //
        "Sin((m-n)*Pi)/(2*(m-n))-Sin((-m+n)*Pi)/(2*(m-n))+Sin((m+n)*Pi)/(m+n)");
  }
}
