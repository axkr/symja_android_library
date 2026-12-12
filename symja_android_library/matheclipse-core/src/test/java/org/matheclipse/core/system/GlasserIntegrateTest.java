package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Definite integrals over the real line of <code>F(u(x))</code> with <code>u(x)=k*x+a-sum(r/(x-b))
 * </code>: they equal <code>Integrate(F(y),{y,-Infinity,Infinity})/Abs(k)</code>. And integrals
 * whose poles depend on parameters.
 */
public class GlasserIntegrateTest extends ExprEvaluatorTestCase {

  @Test
  public void testRationalShift() {
    check("Integrate(1/(4+(x-2/x)^2), {x,-Infinity,Infinity})", //
        "Pi/2");
    check("Integrate(Exp(-(3*x-1/(x+2))^2), {x,-Infinity,Infinity})", //
        "Sqrt(Pi)/3");
    check("Integrate(1/(1+(x-2/(x-1)-3/(x+1))^2)^2, {x,-Infinity,Infinity})", //
        "Pi/2");
  }

  @Test
  public void testTangentShift() {
    check("Integrate(1/(1+(2*x-Cot(x))^2), {x,-Infinity,Infinity})", //
        "Pi/2");
    check("Integrate(1/(1+(x+2*Tan(x))^2), {x,-Infinity,Infinity})", //
        "Pi");
  }

  @Test
  public void testParameterUnderAssumptions() {
    check("Integrate(1/(9+(x-b/x)^2), {x,-Infinity,Infinity}, Assumptions->b>0)", //
        "Pi/3");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNotApplicable() {
    // x-Tan(2*x) isn't monotone between its poles
    check("Integrate(1/(1+(x-Tan(2*x))^2), {x,-Infinity,Infinity})", //
        "Integrate(1/(1+(x-Tan(2*x))^2),{x,-Infinity,Infinity})");
    // Sin(y)/y isn't absolutely integrable
    check("Integrate(Sin(2*x-1/x)/(2*x-1/x), {x,-Infinity,Infinity})", //
        "Integrate(-Sin(1/x-2*x)/(-1/x+2*x),{x,-Infinity,Infinity})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testParametricWithoutAssumptions() {
    // the value depends on the sign of c: no generic result
    check("Integrate(1/(4+(x-c/x)^2), {x,-Infinity,Infinity})", //
        "Integrate(1/(4+(-c/x+x)^2),{x,-Infinity,Infinity})");
    check("Integrate(1/(1+(x-c/x)^2)^2, {x,-Infinity,Infinity})", //
        "Integrate(1/(1+(-c/x+x)^2)^2,{x,-Infinity,Infinity})");
  }

  @Test
  public void testUnrelatedAssumption() {
    // an assumption on a parameter which doesn't occur must not change the result
    check("Integrate(1/(1+y^2), {y,-Infinity,Infinity}, Assumptions->c>0)", //
        "Pi");
    check("Integrate(1/(2+y^4), {y,-Infinity,Infinity}, Assumptions->c<0)", //
        "Pi/(2*2^(1/4))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testParametricPole() {
    // real poles Sqrt(2-c) for 0<c<2; c>0 doesn't make Sqrt(2-c) a real split point
    check("Integrate(1/(x^2+c-2), {x,-Infinity,Infinity}, Assumptions->c>0)", //
        "ConditionalExpression(Pi/Sqrt(-2+c),c>2)");
    // a common factor of the parameters is cancelled: no 0/0 at a==b
    check("Integrate(1/((x^2+a^2)*(x^2+b^2)), {x,-Infinity,Infinity}, Assumptions->a>0&&b>0)", //
        "Pi/(a*b*(a+b))");
    check("Integrate(1/(x^2+c-2), {x,-Infinity,Infinity}, Assumptions->c>3)", //
        "Pi/Sqrt(-2+c)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPoleRealOnlyForSomeParameters() {
    // the pole Sqrt(1-c) and the shift Sqrt(1-c) are imaginary for c>1, where 1+u^2 vanishes on
    // the real line
    check("Integrate(1/(1+(x-1/(x-Sqrt(1-c)))^2), {x,-Infinity,Infinity}, Assumptions->c>0)", //
        "Integrate(1/(1+(x-1/(-Sqrt(1-c)+x))^2),{x,-Infinity,Infinity},Assumptions->c>0)");
    check("Integrate(1/(1+(x+Sqrt(1-c)-1/x)^2), {x,-Infinity,Infinity}, Assumptions->c>0)", //
        "Integrate(1/(1+(Sqrt(1-c)-1/x+x)^2),{x,-Infinity,Infinity},Assumptions->c>0)");
    check("Integrate(1/(1+(x-1/(x-Sqrt(1+c)))^2), {x,-Infinity,Infinity}, Assumptions->c>0)", //
        "Pi");
  }

  @Test
  public void testComparisonWithInfinity() {
    // Sqrt(1-c) isn't real for every c>0
    check("Assuming(c>0, -Infinity < -Sqrt(1-c))", //
        "-Infinity<-Sqrt(1-c)");
    check("Refine(Element(Sqrt(1-c), Reals), c>0)", //
        "Sqrt(1-c)∈Reals");
    check("Refine(Element(Sqrt(1+c), Reals), c>0)", //
        "True");
    // ArcTan and Tanh saturate along every direction in the right half plane
    check("Limit(ArcTan(x/Sqrt(k)), x->Infinity)", //
        "ConditionalExpression(Pi/2,Re(1/Sqrt(k))>0)");
    check("Limit(Tanh(x/Sqrt(k)), x->Infinity)", //
        "ConditionalExpression(1,Re(1/Sqrt(k))>0)");
    check("Limit(ArcTan((3+2*I)*x), x->Infinity)", //
        "Pi/2");
    // 1/Sqrt(1-Sqrt(1-2*a)-a) isn't real for a>1/2
    check("Assuming(a>0, Refine(Re(1/Sqrt(1-Sqrt(1-2*a)-a))))", //
        "Re(1/Sqrt(1-Sqrt(1-2*a)-a))");
    check("Assuming(a>0, Refine(Im(Sqrt(1-Sqrt(1-2*a)-a))))", //
        "Im(Sqrt(1-Sqrt(1-2*a)-a))");
    check("Assuming(a>0, Refine(Re(Sqrt(2+a))))", //
        "Sqrt(2+a)");
    check("Limit(ArcTan(x*Sqrt(1-c)), x->Infinity, Assumptions->c<1)", //
        "Pi/2");
  }
}
