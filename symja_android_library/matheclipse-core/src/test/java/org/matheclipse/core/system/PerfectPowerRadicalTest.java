package org.matheclipse.core.system;

import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Integrals with the root of a perfect power, like <code>((x^2+2)^3)^(1/3)</code>, which is the
 * function without the root times a factor that is constant between its jumps.
 */
@Order(TestTags.LONG_RUNNING_FIRST)
public class PerfectPowerRadicalTest extends ExprEvaluatorTestCase {

  /** The derivative of the antiderivative at two points, and whether the integral is solved. */
  private void checkIntegral(String integrand) {
    check("f=" + integrand + "; r=Integrate(f, x); {FreeQ(r, Integrate), "
        + "Chop(N((D(r,x)-f) /. {{x->-7/5},{x->23/10}}, 30), 10^(-15))}", //
        "{True,{0,0}}");
  }

  /** The definite integral in closed form against the quadrature. */
  private void checkDefinite(String integrand, String lower, String upper) {
    check("f=" + integrand + "; r=Integrate(f, {x," + lower + "," + upper + "});"
        + "{FreeQ(r, Integrate), Abs(N(r)-NIntegrate(f, {x," + lower + "," + upper
        + "}, MaxRecursion->20))<10^(-5)}", //
        "{True,True}");
  }

  /** The integral over {x,0,1} with a parameter <code>a</code> against the quadrature. */
  private void checkParameter(String integrand) {
    check("f=" + integrand + "; r=Integrate(f, {x,0,1}); "
        + "Table(Abs(N(r/.a->s)-NIntegrate(Evaluate(f/.a->s), {x,0,If(0<s<1,s,1/2),1}))<10^(-5), "
        + "{s,{-7/5,3/10,4/5,12/5}})", //
        "{True,True,True,True}");
  }

  @Test
  public void testCubeRoot() {
    checkIntegral("1/(5+((x^2+2)^3)^(1/3))");
    checkIntegral("1/(1+x*((x+3)^3)^(1/3))");
  }

  @Test
  public void testFactorAtRootsOfUnity() {
    // with k == 1 the denominator 4+k*x*(x+4) is (x+2)^2: the antiderivative is computed for each
    // of the values 1, (-1)^(2/3), -(-1)^(1/3) of the factor
    checkIntegral("1/(4+x*((x+4)^3)^(1/3))");
    checkIntegral("x/(9+x*Sqrt((x+6)^2))");
    // on the other branches of the factor
    check("f=1/(4+x*((x+4)^3)^(1/3)); r=Integrate(f, x); "
        + "Chop(N((D(r,x)-f) /. {{x->-13/2},{x->I},{x->2-3*I}}, 30), 10^(-15))", //
        "{0,0,0}");
    check("f=x/(9+x*Sqrt((x+6)^2)); r=Integrate(f, x); "
        + "Chop(N((D(r,x)-f) /. {{x->-17/2},{x->-3*I}}, 30), 10^(-15))", //
        "{0,0}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSquareRoot() {
    checkIntegral("1/(2*x+Sqrt((x-3)^2*(x+4)))");
    checkIntegral("Sqrt((x-3)^2/(x+5)^2)/(x+Sqrt((x-3)^2/(x+5)^2))");
    checkIntegral("1/(x+Sqrt((x-2)^2*(x^2+2)))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDefiniteAcrossTheJump() {
    checkDefinite("1/(3+Sqrt((x-2)^2))", "0", "5");
    checkDefinite("Sqrt((1-3*x)^4)/(4+Sqrt((1-3*x)^4)+x^2)", "-2", "1");
    checkDefinite("1/(4+Sqrt((x+5)*(3-x^2)^2))", "0", "3");
    checkDefinite("1/(7+x+Sqrt((1-3*x)^2*(5+x)))", "-2", "3");
    // the cube root of a negative number is complex
    check("Abs(N(Integrate(1/(4+(x^3)^(1/3)), {x,-1,2}))"
        + "-NIntegrate(1/(4+(x^3)^(1/3)), {x,-1,0,2}))<10^(-6)", //
        "True");
  }

  @Test
  public void testComplexCoefficient() {
    // Sqrt((x-3*I)^2) is not Abs(x-3*I)
    check("Abs(N(Integrate(1/(5+Sqrt((x-3*I)^2)), {x,-1,2}))"
        + "-NIntegrate(1/(5+Sqrt((x-3*I)^2)), {x,-1,0,2}))<10^(-6)", //
        "True");
  }

  @Test
  public void testParameter() {
    // the zero x==a lies between the limits for some values of a
    check("Integrate(Sqrt((x-a)^2), {x,0,3})", //
        "ConditionalExpression(Piecewise({{1/2*(9-6*a),a<=0},{1/2*(-9+6*a),a>=3}},1/2*(9-\n"
            + "6*a+2*a^2)),a∈Reals)");
    check("Integrate(Sqrt((x-a)^2), {x,0,3}, Assumptions->Element(a,Reals))", //
        "Piecewise({{1/2*(9-6*a),a<=0},{1/2*(-9+6*a),a>=3}},1/2*(9-6*a+2*a^2))");
    // this antiderivative has no jump
    check("Integrate(Sqrt((a*x+2)^2), {x,0,1})", //
        "ConditionalExpression(-2/a+Abs(2+a)/2+Abs(2+a)/a,a∈Reals)");
    // two zeros: no value for all of their orders
    check("Integrate(Sqrt((x-a)^2*(x-b)^2), {x,0,2})", //
        "Integrate(Sqrt((-a+x)^2*(-b+x)^2),{x,0,2})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testParameterAgainstQuadrature() {
    checkParameter("Sqrt((x-a)^2)/(x+2)");
    checkParameter("1/(3+Sqrt((x-a)^2))");
    checkParameter("Sqrt((x-a)^2*(x+3))");
    checkParameter("Sqrt((x-a)^2*(x+2)^2)");
    checkParameter("((x-a)^4*(x-1/3)^4)^(1/4)");
  }

  @Test
  public void testRationalFunctionWithFactors() {
    // the rules expand the denominator and leave the integral to the next evaluation
    check("r=Integrate(1/(4+(x-1)*(x+1)+(x-1)^2*x^2*(x+1)^2), {x,1,3}); "
        + "{FreeQ(r, Integrate), "
        + "Abs(N(r)-NIntegrate(1/(4+(x-1)*(x+1)+(x-1)^2*x^2*(x+1)^2), {x,1,3}))<10^(-7)}", //
        "{True,True}");
  }
}
