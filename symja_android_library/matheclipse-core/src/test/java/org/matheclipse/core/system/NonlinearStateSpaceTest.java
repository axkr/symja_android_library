package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>NonlinearStateSpaceModel</code> and <code>AffineStateSpaceModel</code>. */
public class NonlinearStateSpaceTest extends ExprEvaluatorTestCase {

  private static final String PENDULUM = "{{w, -Sin(a)-w+m}, {a}}";

  @Test
  public void testLinearApproximation() {
    check("StateSpaceModel(NonlinearStateSpaceModel(" + PENDULUM + ", {a,w}, {m}))", //
        "StateSpaceModel({{{0,1},{-1,-1}},{{0},{1}},{{1,0}},{{0}}})");
    // the upper position
    check("StateSpaceModel(NonlinearStateSpaceModel(" + PENDULUM + ", {{a,Pi},w}, {m}))", //
        "StateSpaceModel({{{0,1},{1,-1}},{{0},{1}},{{1,0}},{{0}}})");
    check(
        "StateSpaceModel(AffineStateSpaceModel({{q, -p^3-q}, {{0},{1+p}}, {p*q}, {{3}}}, {{p,2},q}))", //
        "StateSpaceModel({{{0,1},{-12,-1}},{{0},{3}},{{0,2}},{{3}}})");
    // the operating value of an input
    check("StateSpaceModel(NonlinearStateSpaceModel({{-p+p*m^2}, {p+m^3}}, {{p,5}}, {{m,2}}))", //
        "StateSpaceModel({{{3}},{{20}},{{1}},{{12}}})");
    check("TransferFunctionModel(NonlinearStateSpaceModel(" + PENDULUM + ", {a,w}, {m}), s)", //
        "TransferFunctionModel({{{1}},1+s+s^2},s)");
    check("StateSpaceModel(NonlinearStateSpaceModel({{-p^3+m}, {p}}, {p}, {m}, SamplingPeriod->1/2))", //
        "StateSpaceModel({{{0}},{{1}},{{1}},{{0}}},SamplingPeriod->1/2)");
  }

  @Test
  public void testNoLinearApproximation() {
    check("Quiet(StateSpaceModel(NonlinearStateSpaceModel({{Sqrt(p)}, {p}}, {p}, {m})))", //
        "StateSpaceModel(NonlinearStateSpaceModel({{Sqrt(p)},{p}},{p},{m}))");
    // the number of the states
    check("Quiet(StateSpaceModel(NonlinearStateSpaceModel({{p, q}, {p}}, {p}, {m})))", //
        "StateSpaceModel(NonlinearStateSpaceModel({{p,q},{p}},{p},{m}))");
  }

  /** Functions with corners have the derivative of the branch at the operating values. */
  @Test
  public void testCorners() {
    check("StateSpaceModel(NonlinearStateSpaceModel({{-p*Abs(p)+m}, {Sign(p)*p}}, {{p,-1}}, {m}))", //
        "StateSpaceModel({{{-2}},{{1}},{{-1}},{{0}}})");
    check("StateSpaceModel(NonlinearStateSpaceModel({{-Max(p,-1)+m}, {Min(p,3)}}, {{p,2}}, {m}))", //
        "StateSpaceModel({{{-1}},{{1}},{{1}},{{0}}})");
    check("AffineStateSpaceModel(NonlinearStateSpaceModel({{-p+m*Abs(m)}, {p}}, {p}, {{m,2}}))", //
        "AffineStateSpaceModel({{-4-p},{{4}},{p},{{0}}},{p},{{m,2}})");
    // the same derivative on both sides of the corner
    check("StateSpaceModel(NonlinearStateSpaceModel({{-p*Abs(p)+m}, {p}}, {p}, {m}))", //
        "StateSpaceModel({{{0}},{{1}},{{1}},{{0}}})");
    // different derivatives; with the same signs they cancel each other
    check("Quiet(Head(StateSpaceModel(NonlinearStateSpaceModel({{Abs(p)+m}, {p}}, {p}, {m}))[[1]]))", //
        "NonlinearStateSpaceModel");
    check("Quiet(Head(StateSpaceModel(NonlinearStateSpaceModel({{-Abs(p)-Abs(q-p)+m,q}, {p}}, {p,q}, {m}))[[1]]))", //
        "NonlinearStateSpaceModel");
  }

  @Test
  public void testConversions() {
    check("NonlinearStateSpaceModel(AffineStateSpaceModel({{q, -p}, {{0},{1+p}}, {p*q}, {{3}}}, {p,q}, {m}))", //
        "NonlinearStateSpaceModel({{q,-p+m*(1+p)},{3*m+p*q}},{p,q},{m})");
    check("AffineStateSpaceModel(NonlinearStateSpaceModel({{q, -p+m*(1+p)}, {3*m+p*q}}, {p,q}, {m}))", //
        "AffineStateSpaceModel({{q,-p},{{0},{1+p}},{p*q},{{3}}},{p,q},{m})");
    // linear in the input near 1
    check("AffineStateSpaceModel(NonlinearStateSpaceModel({{p*m^2}, {p}}, {p}, {{m,1}}))", //
        "AffineStateSpaceModel({{-p},{{2*p}},{p},{{0}}},{p},{{m,1}})");
    check("StateSpaceModel(NonlinearStateSpaceModel(StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}}})))", //
        "StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}},{{0}}})");
    // e.x' = a.x + b.u
    check("StateSpaceModel(AffineStateSpaceModel(StateSpaceModel({{{-6}},{{4}},{{1}},{{0}},{{2}}})))", //
        "StateSpaceModel({{{-3}},{{2}},{{1}},{{0}}})");
    check("StateSpaceModel(NonlinearStateSpaceModel(TransferFunctionModel(5/(s+2), s)))", //
        "StateSpaceModel({{{-2}},{{1}},{{5}},{{0}}})");
  }

  @Test
  public void testDifferentialEquations() {
    check("NonlinearStateSpaceModel({m*z''(t)+k*z(t)^3==w(t)}, {z(t)}, {w(t)}, {z(t),z'(t)}, t)", //
        "NonlinearStateSpaceModel({{z'(t),(w(t)-k*z(t)^3)/m},{z(t),z'(t)}},{z(t),z'(t)},{w(t)})");
    check("StateSpaceModel({m*z''(t)+k*z(t)^3==w(t)}, {{z(t),1}}, {w(t)}, {z(t),z''(t)}, t)", //
        "StateSpaceModel({{{0,1},{(-3*k)/m,0}},{{0},{1/m}},{{1,0},{(-3*k)/m,0}},{{0},{1/m}}})");
    // an algebraic variable
    check("NonlinearStateSpaceModel({z'(t)==-r(t), r(t)==z(t)*w(t)}, z(t), w(t), r(t), t)", //
        "NonlinearStateSpaceModel({{-w(t)*z(t)},{w(t)*z(t)}},{z(t)},{w(t)})");
    // the given order of the states, which are completed
    check("StateSpaceModel({z''(t)+3*z'(t)+2*z(t)==w(t)}, {z'(t),z(t)}, {w(t)}, {z(t)}, t)", //
        "StateSpaceModel({{{-3,-2},{1,0}},{{1},{0}},{{0,1}},{{0}}})");
    check("NonlinearStateSpaceModel({z''(t)==h(t)-z(t), h''(t)==w(t)}, {z(t),h(t),z'(t),h'(t)}, {w(t)}, {z(t)}, t)[[2]]", //
        "{z(t),h(t),z'(t),h'(t)}");
    check("NonlinearStateSpaceModel({z''(t)==h(t)-z(t), h'(t)==w(t)}, {h(t),{z'(t),2}}, {w(t)}, {z(t)}, t)", //
        "NonlinearStateSpaceModel({{w(t),z'(t),h(t)-z(t)},{z(t)}},{h(t),z(t),{z'(t),2}},{w(t)})");
    // the names of the functions
    check("NonlinearStateSpaceModel({z'(t)==-z(t)+w}, {z}, {w}, {2*z+w}, t)", //
        "NonlinearStateSpaceModel({{w(t)-z(t)},{w(t)+2*z(t)}},{z(t)},{w(t)})");
    // a derivative as a state
    check("AffineStateSpaceModel({z''(t)+Sin(z(t))==w(t)*Cos(z(t))}, {z(t)}, {w(t)}, {z(t)}, t)", //
        "AffineStateSpaceModel({{z'(t),-Sin(z(t))},{{0},{Cos(z(t))}},{z(t)},{{0}}},{z(t),z'(t)},{w(t)})");
    // the time isn't a variable of a model
    check("Quiet(NonlinearStateSpaceModel({z'(t)==t*z(t)}, {z(t)}, {w(t)}, {z(t)}, t))", //
        "NonlinearStateSpaceModel({z'(t)==t*z(t)},{z(t)},{w(t)},{z(t)},t)");
  }

  @Test
  public void testOutputResponse() {
    // p' = -p^2 has the solution p0/(1+p0*t)
    check("Round(OutputResponse(NonlinearStateSpaceModel({{-p^2+m}, {p, 1/p}}, {{p,1}}, {m}), 0, {t,0,3}) /. t->2, 10^-5)", //
        "{33333/100000,3}");
    check("Round(OutputResponse({NonlinearStateSpaceModel({{-p^2+m}, {p}}, {p}, {m}), {2}}, 0, {t,0,3}) /. t->2, 10^-5)", //
        "{2/5}");
    // the same response as the one of the linear model
    check("m1 = StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}}}); "
        + "Max(Abs(Table((OutputResponse(AffineStateSpaceModel(m1), Sin(t), {t,0,4}) - "
        + "OutputResponse(m1, Sin(t), t))/.t->k, {k, {0.5,2.0,3.5}})))<10^-5", //
        "True");
    // samples
    check("OutputResponse(NonlinearStateSpaceModel({{p^2+m}, {p-m}}, {p}, {m}, SamplingPeriod->1), {1,2,3})", //
        "{{-1,-1,0}}");
    // the number of the inputs
    check("OutputResponse(NonlinearStateSpaceModel({{p^2+m}, {p}}, {p}, {m}), {1,t}, {t,0,1})", //
        "OutputResponse(NonlinearStateSpaceModel({{m+p^2},{p}},{p},{m}),{1,t},{t,0,1})");
  }

  @Test
  public void testStartOfLinearModel() {
    check("OutputResponse({StateSpaceModel({{{0,1},{-1,0}},{{0},{1}},{{1,0}}}), {1,0}}, 0, t)", //
        "{Cos(t)}");
    check("OutputResponse({StateSpaceModel({{{-1}},{{1}},{{1}}}), {5}}, 1, t)", //
        "{1+4/E^t}");
  }
}
