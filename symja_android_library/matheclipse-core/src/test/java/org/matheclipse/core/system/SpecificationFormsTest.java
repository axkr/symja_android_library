package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Argument and specification forms of several builtins: level swaps, integration paths, empty
 * derivative specifications, Julian date variants, search specifications and similar.
 */
public class SpecificationFormsTest extends ExprEvaluatorTestCase {

  @Test
  public void testPowerRangeNumericRatio() {
    // a ratio below 1 runs down to the limit
    check("PowerRange(2, 0.3, 1/3)", //
        "{2,2/3}");
    check("PowerRange(500.0, 2, 1/5)", //
        "{500.0,100.0,20.0,4.0}");
    // a ratio below 1 can't grow towards a larger limit
    check("PowerRange(3, 50, 0.5)", //
        "{}");
    // a symbolic numeric ratio
    check("PowerRange(1, 20, E)", //
        "{1,E,E^2}");
    check("PowerRange(1/81, 1, 3)", //
        "{1/81,1/27,1/9,1/3,1}");
    check("Check(PowerRange(2, 0, 1/3), failed, PowerRange::range)", //
        "failed");
    // all terms are 0
    check("Check(PowerRange(0, 5, 2), failed, PowerRange::range)", //
        "failed");
    // terms which repeat or stay 0 never pass the limit
    check("Check(PowerRange(3, 8, 1), failed, PowerRange::factor)", //
        "failed");
    check("Check(PowerRange(6, 2, 0), failed, PowerRange::factor)", //
        "failed");
    check("Check(PowerRange(6, 2, -1), failed, PowerRange::factor)", //
        "failed");
    check("Check(PowerRange(1, 5, 3/5+4/5*I), failed, PowerRange::factor)", //
        "failed");
    // an exact ratio slightly above 1 grows
    check("Length(PowerRange(1, 1+3/10^17, 1+1/10^17))", //
        "3");
    // the machine terms overflow before they reach the limit
    check("Check(PowerRange(1.0, 10^400, 10), failed, PowerRange::ovfl)", //
        "failed");
    // an inexact ratio makes the first term inexact too
    check("PowerRange(1, 100, 3.0)", //
        "{1.0,3.0,9.0,27.0,81.0}");
  }

  @Test
  public void testTrigReduceReciprocalProducts() {
    check("TrigReduce(Sec(y)*Csc(y))", //
        "2*Csc(2*y)");
    check("TrigReduce(Sec(a)*Sec(b))", //
        "2/(Cos(a-b)+Cos(a+b))");
    check("TrigReduce(Csch(t)*Sech(t))", //
        "2*Csch(2*t)");
    check("TrigReduce(5*Sec(z)^2)", //
        "10/(1+Cos(2*z))");
    // neither side reduces
    check("TrigReduce(Cos(w)*Sec(z))", //
        "Cos(w)*Sec(z)");
    // the product of the sum rule is a final form
    check("TrigReduce(2*Cot(p)+3*Cot(q))", //
        "Cot(q)+2*Csc(p)*Csc(q)*Sin(p+q)");
    // each element is reduced as on its own
    check("TrigReduce({Cot(p)+Cot(q), Csc(p)*Csc(q)*Sin(p+q)})", //
        "{Csc(p)*Csc(q)*Sin(p+q),(2*Sin(p+q))/(Cos(p-q)-Cos(p+q))}");
  }

  @Test
  public void testRationalizeNegativeTolerance() {
    check("Check(Rationalize(0.75, -1/2), failed, Rationalize::tolnn)", //
        "failed");
  }

  @Test
  public void testExponentOfZeroWithHead() {
    check("Exponent(0, y, g)", //
        "g()");
    check("Exponent(0, y, Max)", //
        "-Infinity");
  }

  @Test
  public void testDtSpecifications() {
    check("Dt(y^3, {y})", //
        "3*y^2");
    check("Dt(y, {z})", //
        "Dt(y,z)");
    check("Dt(z^2, {})", //
        "2*z*Dt(z)");
    check("Dt(y, {})", //
        "Dt(y)");
    check("Check(Dt(y^2, 2), failed, Dt::ivar)", //
        "failed");
    check("Check(Dt(y^2, {3, 2}), failed, Dt::ivar)", //
        "failed");
    // the order is a non-negative integer or symbolic
    check("Check(Dt(y^2, {y, 0.25}), failed, D::dvar)", //
        "failed");
    check("Check(Dt(y^2, {y, 1, 3}), failed, D::dvar)", //
        "failed");
  }

  @Test
  public void testDEmptySpecification() {
    check("D(y^3, {})", //
        "y^3");
    // a numeric constant is not a symbolic order
    check("Check(D(y^4, {y, Pi}), failed, D::dvar)", //
        "failed");
    check("Check(D(3^y, {y, E}), failed, D::dvar)", //
        "failed");
    check("D(3^y, {y, m})", //
        "3^y*Log(3)^m");
    check("Check(D(y^4, {y, 2, 1}), failed, D::dvar)", //
        "failed");
  }

  @Test
  public void testThreadAtom() {
    check("Thread(7)", //
        "7");
  }

  @Test
  public void testTransposeTwoWayRuleIsNoPermutation() {
    // a level swap i<->j is no permutation specification
    check("Check(Transpose({{a,b,c}}, 1<->2), failed, Transpose::permspec)", //
        "failed");
    check("Check(Transpose({{1,2},{3,4}}, 2<->1), failed, Transpose::permspec)", //
        "failed");
  }

  @Test
  public void testFindSequenceFunctionTwoTerms() {
    check("FindSequenceFunction({7,4}, k)", //
        "7-3*(-1+k)");
    check("FindSequenceFunction({u,v})", //
        "u+(-u+v)*(-1+#1)&");
    check("FindSequenceFunction({2,5})", //
        "2+3*(-1+#1)&");
    check("FindSequenceFunction({6,6}, k)", //
        "6");
    // terms which can't be added
    check("FindSequenceFunction({\"p\",\"q\"})", //
        "FindSequenceFunction({p,q})");
    check("FindSequenceFunction({u->1,v->2})", //
        "FindSequenceFunction({u->1,v->2})");
    // two pairs {n, a(n)}
    check("FindSequenceFunction({{1,4},{2,9}}, k)", //
        "4+5*(-1+k)");
    check("FindSequenceFunction({{0,4},{1,9}}, k)", //
        "4+5*k");
    // evenly spaced indices
    check("FindSequenceFunction({{1,3},{4,9}}, k)", //
        "3+6*(-1+1/3*(2+k))");
    check("FindSequenceFunction({{2,1},{4,5},{6,9}}, k)", //
        "-3+2*k");
  }

  @Test
  public void testIntegratePath() {
    check("Integrate(y^2, {y,0,1,3})", //
        "9");
    check("Integrate(Abs(y), {y,-2,0,2})", //
        "4");
    check("Integrate(y, {y,p,q,r})", //
        "-p^2/2+r^2/2");
    check("Integrate(g(y), {y,0,1,2})", //
        "Integrate(g(y),{y,0,1,2})");
  }

  @Test
  public void testTagSetOutput() {
    // no operator form for four arguments
    check("HoldForm(TagSet(p, q, r, s))", //
        "TagSet(p,q,r,s)");
    check("HoldForm(TagSet(p, q, r))", //
        "p/:q=r");
    check("HoldForm(TagSetDelayed(p, q, r))", //
        "p/:q:=r");
    check("HoldForm(TagSet(p, q, r)+2)", //
        "(p/:q=r)+2");
  }

  @Test
  public void testJulianDateVariants() {
    check("JulianDate(\"Modified\", {2001,3,1})", //
        "51969.0");
    check("JulianDate(\"CNES\", {2001,3,1})", //
        "18687.0");
    check("JulianDate(\"Dublin\", {2001,3,1})", //
        "36949.5");
    check("Head(JulianDate(\"Truncated\"))", //
        "Real");
    check("JulianDate(\"Julian\", {2001,3,1})", //
        "JulianDate(Julian,{2001,3,1})");
    check("Check(JulianDate(\"unknown\"), failed, JulianDate::jdtp)", //
        "failed");
    check("Check(JulianDate(q), failed, JulianDate::arg)", //
        "failed");
    check("FromJulianDate(\"CCSDS\", 3)", //
        "DateObject({1958,1,4,0,0,0},Instant,Gregorian,0.0)");
    check("Check(FromJulianDate(\"Julian\", 5), failed, FromJulianDate::jdtp)", //
        "failed");
    // the first of two arguments is the variant
    check("Check(JulianDate({2001,3,1}, \"Modified\"), failed, JulianDate::jdtp)", //
        "failed");
    // options in a list
    check("FromJulianDate(2451970, {TimeZone -> 1})", //
        "DateObject({2001,3,1,13,0,0},Instant,Gregorian,1.0)");
  }

  @Test
  public void testFindMinimumSpecificationForms() {
    // {x, x0, x1, xmin, xmax}
    check("FindMinimum((x-2)^2, {x,1,1.5,4,6})", //
        "{4.0,{x->4.0}}");
    // a bare variable among the specifications
    check("FindMinimum(x^2+(y+1)^2, x, {y,0})", //
        "{0.0,{x->0.0,y->-1.0}}");
    // a variable which the objective doesn't contain keeps its start value
    check("FindMinimum((x-1)^2, {{x,0},{w,3}})", //
        "{0.0,{x->1.0,w->3.0}}");
    // a trailing symbol is a variable too; without a start value it stays at 1
    check("FindMinimum((x-1)^2, {x,0}, v)", //
        "{0.0,{x->1.0,v->1.0}}");
    check("FindMinimum((x-1)^2, {{x,0}, {v}})", //
        "{0.0,{x->1.0,v->1.0}}");
    // an explicit start value is kept
    check("FindMinimum((x-1)^2, {{x,0}, {v,1.999999999999999}})", //
        "{0.0,{x->1.0,v->2.0}}");
    // infinite bounds
    check("FindMinimum((x-2)^2, {x, 1, -Infinity, 4})", //
        "{0.0,{x->2.0}}");
    check("Check(FindMinimum((x-2)^2, {x,1,a,4,6}), failed, FindMinimum::srect)", //
        "failed");
  }

  @Test
  public void testNSolvePrecisionArgument() {
    check("NSolve(x^2==5, x, 18)", //
        "{{x->-2.2360679774997897},{x->2.2360679774997897}}");
    check("NSolve(x^2==5, x, MachinePrecision)", //
        "{{x->-2.23607},{x->2.23607}}");
    // the variables of the equations
    check("NSolve(x^2==7, 18)", //
        "{{x->-2.64575131106459059},{x->2.64575131106459059}}");
    check("NSolveValues(x^2==5, x, 18)", //
        "{-2.2360679774997897,2.2360679774997897}");
  }
}
