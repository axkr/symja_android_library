package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Limits of <code>0^e</code>, equations whose variable cancels, extraneous roots of radical and
 * inverse-function equations, lost roots of factored systems, kinks and equality constraints in
 * <code>Minimize</code>, Gamma-type integrals and iterated arbitrary-precision
 * <code>NIntegrate</code>.
 */
public class ZeroPowerLimitsAndExtraneousRootsTest extends ExprEvaluatorTestCase {

  @Test
  public void testZeroPowerLimit() {
    check("Limit(0^(u^2), u -> 0)", //
        "0");
    check("Limit(0^(-u^2), u -> 0)", //
        "ComplexInfinity");
    check("Limit(0^(c + u), u -> 0)", //
        "ConditionalExpression(0^c,Re(c)>0)");
    check("Limit(0^Exp(-2*u), u -> Infinity)", //
        "0");
  }

  @Test
  public void testOneSidedAbsLimit() {
    check("Limit(Abs(b*h)/h, h -> 0, Direction -> \"FromAbove\")", //
        "Abs(b)");
    check("Limit(Abs(b*h)/h, h -> 0, Direction -> \"FromBelow\")", //
        "-Abs(b)");
  }

  @Test
  public void testReduceCancelledVariable() {
    check("Reduce(z + w == z + 3, z)", //
        "w==3");
    check("Reduce(z*(c + 2) + w == c*z + 2*z, z)", //
        "w==0");
    // the condition on the parameter is reduced over the requested domain
    check("Reduce(w + v^2 + 4 == w, w, Reals)", //
        "False");
    check("Reduce(w + v^2 + 4 == w && w > 1, w, Reals)", //
        "False");
    check("Reduce(w + v^2 + 4 == w, w)", //
        "v==-I*2||v==I*2");
  }

  @Test
  public void testSolveExtraneousRoots() {
    check("Solve(3*u == Sqrt(4 + u^2), u)", //
        "{{u->1/Sqrt(2)}}");
    // Cosh(3) and I*Sin(3) are outside the ranges of the principal values
    check("Solve(ArcCosh(z) == -3, z)", //
        "{}");
    check("Solve(ArcSinh(z) == 3*I, z)", //
        "{}");
    // the poles of the left side at v == Pi+2*Pi*k are no solutions
    check("Solve(Sin(v)/(1 + Cos(v)) == Sqrt(3), v)", //
        "{{v->ConditionalExpression(2/3*Pi+2*Pi*C(1),C(1)∈Integers)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSolveFactoredSystemKeepsAllRoots() {
    check("Length(Solve({u^4*v == 1, u*v^4 == 1}, {u, v}))", //
        "15");
    check("Solve((x - 1)^2*(x + 2)*x == 0, x)", //
        "{{x->-2},{x->0},{x->1},{x->1}}");
    // Bezout: 3*3 solutions
    check("Length(Solve({3*u^3 == 6*v, 2*v^3 == 4*u}, {u, v}))", //
        "9");
  }

  @Test
  public void testSolveUnderdeterminedSystemWithDuplicateEquation() {
    // b^2+c^2==1 twice after d -> b: a curve of solutions with the parameter b
    check("Solve({b^2 + c^2 == 1, c^2 + d^2 == 1, b == d}, {b, c, d})", //
        "{{c->Sqrt(1-b^2),d->b},{c->-Sqrt(1-b^2),d->b}}");
    // the earlier variables stay free
    check("Solve({p^2 + q^2 == 4, r^2 + s^2 == 4, p == r, q == s}, {p, q, r, s})", //
        "{{q->Sqrt(4-p^2),s->Sqrt(4-p^2),r->p},{q->-Sqrt(4-p^2),s->-Sqrt(4-p^2),r->p}}");
    check("Solve({p^2 + q^2 == 4, r^2 + s^2 == 4, p == r, q == s}, {s, r, q, p})", //
        "{{r->Sqrt(4-s^2),q->s,p->Sqrt(4-s^2)},{r->-Sqrt(4-s^2),q->s,p->-Sqrt(4-s^2)}}");
    check("NSolve({Cos(p) == Cos(q), Sin(p) == Sin(q)}, {p, q})", //
        "NSolve({Cos(p)==Cos(q),Sin(p)==Sin(q)},{p,q})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateMovingStepNotDifferentiated() {
    // the step moves with a: its derivative by a is a point mass, not 0
    check("Integrate(UnitStep(t - a)*E^(-s*t), {t, 0, Infinity})", //
        "Integrate(UnitStep(-a+t)/E^(s*t),{t,0,Infinity})");
  }

  @Test
  public void testMinimizeKinkAndEqualityConstraint() {
    check("Minimize({Abs(z^2 - 3), 0 <= z <= 4}, z)", //
        "{0,{z->Sqrt(3)}}");
    check("Minimize({z^3 + z, z^2 == 5}, z)", //
        "{-6*Sqrt(5),{z->-Sqrt(5)}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNMinimizeIntegerStrictConstraint() {
    check("NMinimize({(z - 3.6)^2, z < 3 || z > 7, Element(z, Integers)}, z)", //
        "{2.56,{z->2}}");
    // the relaxed optimum lies on the strict boundary 2*u+v==7
    check("NMinimize({-2*u - v, 2*u + v < 7, 0 <= u <= 4, 0 <= v <= 4, Element(u, Integers), "
        + "Element(v, Integers)}, {u, v})", //
        "{-6.0,{u->3,v->0}}");
    check("NMaximize({m + 3*n, m + n < 6, 0 <= m <= 7, 0 <= n <= 2, Element(m, Integers), "
        + "Element(n, Integers)}, {m, n})", //
        "{9.0,{m->3,n->2}}");
  }

  @Test
  public void testFindMinimumEqualityConstraintRestart() {
    check("FindMinimum({2*u + v, u^2 + v^2 == 5}, {{u, 0.3}, {v, 1.5}})", //
        "{-5.0,{u->-2.0,v->-1.0}}");
  }

  @Test
  public void testGammaTypeIntegrals() {
    check("Integrate(t^3*E^(-c*t), {t, 0, Infinity})", //
        "ConditionalExpression(6/c^4,Re(c)>0)");
    check("Integrate(x^b*E^(-x^3), {x, 0, Infinity})", //
        "ConditionalExpression(Gamma(1/3*(1+b))/3,Re(b)>-1)");
    check("Integrate(x^4*E^(-c*x^2), {x, -Infinity, Infinity})", //
        "ConditionalExpression(3/4*Sqrt(Pi)/c^(5/2),Re(c)>0)");
  }

  @Test
  public void testComplexRateExponentialIntegral() {
    check("Integrate(E^(-2*t - I*k*t), {t, 0, Infinity}, Assumptions -> Element(k, Reals))", //
        "1/(2+I*k)");
    check("Integrate(Cos(3*t)*E^(-c*t), {t, 0, Infinity}, Assumptions -> c > 0)", //
        "c/(9+c^2)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNIntegrateIteratedWorkingPrecision() {
    check("NIntegrate(E^(x*y/2), {x, 0, 1}, {y, 0, x}, WorkingPrecision -> 25)", //
        "0.5701514205215860287312438");
    // a complex value has the requested precision
    check("Precision(NIntegrate(E^(I*x*y/2), {x, 0, 1}, {y, 0, x}, WorkingPrecision -> 20))", //
        "20");
  }

  @Test
  public void testExtremumOfKinkedObjectiveOnInterval() {
    // the objective is smooth between the kinks of Abs, Max and Min
    check("Maximize({-Abs(w - 3), -2 <= w <= 6}, w)", //
        "{0,{w->3}}");
    check("Minimize({Max(2*w, 3 - w), -1 <= w <= 4}, w)", //
        "{2,{w->1}}");
    check("Maximize({Min(w, 6 - w, 2), 0 <= w <= 6}, w)", //
        "{2,{w->5/2}}");
    // constant between the kinks: a point inside of the stretch
    check("Minimize({Abs(w - 2) + Abs(w - 5), w >= 0}, w)", //
        "{3,{w->7/2}}");
    check("Minimize({Abs(Abs(w) - 2), -3 <= w <= 1}, w)", //
        "{0,{w->-2}}");
    // a periodic family of kinks in a bounded interval
    check("Maximize({Abs(Cos(w)), 1 <= w <= 4}, w)", //
        "{1,{w->Pi}}");
  }

  @Test
  public void testLaplaceTransformOfStepWithUnknownShift() {
    check("LaplaceTransform(UnitStep(t - c), t, s)", //
        "Piecewise({{1/s,c<=0}},1/(E^(c*s)*s))");
    check("LaplaceTransform(Cos(t)*UnitStep(t - c), t, s)", //
        "Piecewise({{s/(1+s^2),c<=0}},(s*Cos(c)-Sin(c))/(E^(c*s)*(1+s^2)))");
  }

  @Test
  public void testRowReduceArbitraryPrecisionExactPivots() {
    check("RowReduce({{3`25, 1}, {5, 2}})", //
        "{{1,0},\n {0,1}}");
    check("Precision(RowReduce({{3`25, 6`25}, {1`25, 2`25}})[[1, 2]])>20", //
        "True");
    check("RowReduce({{3`25, 6`25}, {1`25, 2`25}})[[2]]", //
        "{0,0}");
    // a gap far above the precision is no zero
    check("MatrixRank({{1`25, 3}, {3, 9 + 10^-19}})", //
        "2");
    check("MatrixRank({{1`25, 3}, {3, 9 + 10^-24}})", //
        "1");
  }

  @Test
  public void testOrthogonalizeKeepsPrecision() {
    check("Precision(First(First(Orthogonalize({{2, 0.5`25}, {1, 3}}))))>20", //
        "True");
  }
}
