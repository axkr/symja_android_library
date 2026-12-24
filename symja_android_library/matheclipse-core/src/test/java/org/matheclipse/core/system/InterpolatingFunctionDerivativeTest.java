package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Derivatives and list arguments of an <code>InterpolatingFunction</code>, and of the solutions of
 * <code>NDSolve</code>.
 */
public class InterpolatingFunctionDerivativeTest extends ExprEvaluatorTestCase {

  private static final String EXACT =
      "f = Interpolation({{0,2},{1,5},{2,4},{4,1},{5,3},{7,0}}); ";

  private static final String MACHINE =
      "g = Interpolation(Table({k/4., (k/4.)^3-k}, {k,0,12})); ";

  @Test
  public void testExactData() {
    // in the last piece and at a point where two pieces meet
    check(EXACT + "{f'(1/2), f'(3), f'(4), f''(6), Round(f'(6.5), 10^(-9))}", //
        "{277/96,-11/6,1/6,-21/5,-3483333333/1000000000}");
    check(EXACT + "{f({1/2,3}), f'({1/2,6}), f({{1,2},{4,7}})}", //
        "{{267/64,2},{277/96,-31/30},{{5,4},{1,0}}}");
  }

  @Test
  public void testDerivativeIsAnInterpolatingFunction() {
    check(MACHINE + "{Head(g'), g', g'(\"Domain\"), g'(u)}", //
        "{InterpolatingFunction,InterpolatingFunction({{0.0,3.0}},<>),{{0.0,3.0}},InterpolatingFunction({{0.0,3.0}},<>)(u)}");
    check(MACHINE + "{g'===g', g'===g'', Derivative(1)[g']===g''}", //
        "{True,False,True}");
    // the data are those of u^3-4*u
    check(MACHINE + "Round({g'(1.3), g''(1.3), g'''(1.3), g''''(1.3), g({0.3,2.2}), g'({1.,2.})},10^(-9))", //
        "{107/100,39/5,6,0,{-1173/1000,231/125},{-1,8}}");
  }

  @Test
  public void testVectorValues() {
    check("v = Interpolation(Table({1.*k, {k^2, 2*k+1}}, {k,0,4})); "
        + "{v(1.5), v'(1.5), v''(1.5), v({0.5,1.5})}", //
        "{{2.25,4.0},{3.0,2.0},{2.0,0.0},{{0.25,2.0},{2.25,4.0}}}");
  }

  @Test
  public void testManyPoints() {
    // a value doesn't walk through all pieces
    check("g = Interpolation(Table({1.*k, Mod(k,7)}, {k,0,20000})); "
        + "First(AbsoluteTiming(Total(Table(g(k+0.5), {k,10,400})))) < 5", //
        "True");
    check("g = Interpolation(Table({1.*k, Mod(k,7)}, {k,0,3000})); {g(1753.0), g(2999.), g(3000.)}", //
        "{3.0,3.0,4.0}");
  }

  @Test
  public void testHermiteMethodWithValuesOnly() {
    check("d = Table({1.*k, Mod(k^2,5)}, {k,0,7}); "
        + "h = Interpolation(d, Method->\"Hermite\"); p = Interpolation(d); "
        + "{h(3.3)-p(3.3), h'(3.3)-p'(3.3), FreeQ(h'(3.3), Derivative)}", //
        "{0.0,0.0,True}");
    check("d = Table({1.*k, Mod(k^2,5)}, {k,0,7}); "
        + "h = Interpolation(d, Method->\"Hermite\", InterpolationOrder->2); "
        + "h(3.3) == Interpolation(d, InterpolationOrder->2)[3.3]", //
        "True");
  }

  @Test
  public void testHigherDerivativesOfNDSolve() {
    check("s = NDSolveValue({y'(t)==-2*t*y(t), y(0)==1}, y, {t,0,2}); "
        + "{Max(Abs(Table(s''(t)-(4*t^2-2)*Exp(-t^2), {t,{0.,0.7,1.6,2.}}))) < 10^(-6), s'(0.)}", //
        "{True,0.0}");
    check("u = NDSolveValue({y''(t)==-y(t), y(0)==0, y'(0)==1}, y, {t,0,6}); "
        + "Max(Abs({u''(2.)+Sin(2.), u'''(2.)+Cos(2.), u'''(5.5)+Cos(5.5)})) < 10^(-5)", //
        "True");
    // the solution goes to both sides of the initial point
    check("s = NDSolveValue({y'(t)==y(t), y(1)==1}, y, {t,0,3}); "
        + "Max(Abs({s''(0.25)-Exp(-0.75), s''(2.5)-Exp(1.5)})) < 10^(-6)", //
        "True");
  }

  @Test
  public void testPiecewiseInPureFunction() {
    check("w = Function(Piecewise({{#^2,#<1},{#^3,#<2}},5*#)); {w'(1/2), w'(3/2), w'(3), w'(2)}", //
        "{1,27/4,5,Indeterminate}");
  }

  @Test
  public void testDerivativesAreDifferentElementsOfASet() {
    check(MACHINE + "Length/@{Union({g',g''}), Union({g'(u),g''(u)}), Union({g',g'}), "
        + "Complement({g',g''},{g'}), Intersection({g'},{g''}), Union({g,g',g'',g'''})}", //
        "{2,2,1,1,0,4}");
    check("s = NDSolveValue({y'(t)==y(t), y(0)==1}, y, {t,0,1}); "
        + "v = NDSolveValue({y'(t)==-y(t), y(0)==1}, y, {t,0,1}); "
        + "Length/@{Union({s,v}), Union({s',s''}), Union({s',s'}), Union({s,s',s'',v,v'})}", //
        "{2,2,1,5}");
  }

  @Test
  public void testHigherDerivativeOutsideOfTheSolvedRange() {
    // the derivative of the polynomial which continues y' there, no rounding errors
    // the polynomial of the last step grows fast beyond its end: the steps have a fixed length,
    // because otherwise the length of the last one depends on the rounding errors of the platform
    check("s = NDSolveValue({y'(t)==-y(t)+Sin(20*t), y(0)==1}, y, {t,0,6}, "
        + "StartingStepSize->1/128, MaxStepSize->1/128); "
        + "Quiet(Table(Abs(s''(t)-(s'(t+0.0001)-s'(t-0.0001))/0.0002) < 0.01, {t,{6+4/128.0,6+8/128.0}}))", //
        "{True,True}");
  }

  @Test
  public void testPiecewiseWithNestedPureFunction() {
    check("w = Function(Piecewise({{Root(#^5-#-3&,1)*#,#<1}},4*#)); {w'(1/2), w'(3)}", //
        "{Root(-3-#1+#1^5&,1,0),4}");
    check("w = Function(Piecewise({{Total(Map(#^3&,{2,#})),#<1}},4*#)); {w'(1/2), w'(3)}", //
        "{3/4,4}");
  }

  /** A point where two pieces meet belongs to the left one. */
  @Test
  public void testDerivativeAtTheDataPoints() {
    check("f = Interpolation({{0,1},{1,3},{3,2},{4,4},{6,1},{7,5}}); "
        + "l = Table(Limit(InterpolatingPolynomial({{0,1},{1,3},{3,2},{4,4}},x) // D(#,x)&, x->p), {p,{0,1,3}}); "
        + "{f'(0),f'(1),f'(3)} == l", //
        "True");
    check("Abs({f'(0.),f'(1.),f'(3.)}-l) < 10^(-12) // Thread", //
        "{True,True,True}");
    check("(f'(t) /. t->3) == f'(3)", //
        "True");
    // piecewise linear in one and in two variables
    check("g = Interpolation({{1,2.},{2,5.},{4,1.}}, InterpolationOrder->1); "
        + "{g'(1.), g'(2.), g'(2), g'(4.)}", //
        "{3.0,3.0,3.0,-2.0}");
    check("h = Interpolation(Flatten(Table({{x,y},Abs(x-2)+y},{x,0,4},{y,0,2}),1), "
        + "InterpolationOrder->1); {Derivative(1,0)[h][2,1], Derivative(1,0)[h][5/2,1]}", //
        "{-1,1}");
  }

  @Test
  public void testInterpolationOrderOfADerivative() {
    check("g = Interpolation(Table({k/2., k^3-k}, {k,0,9})); "
        + "#(\"InterpolationOrder\")& /@ {g,g',g'',g'''''}", //
        "{{3},{2},{1},{0}}");
    check("v = Interpolation(Table({1.*k,{k^2,k+3}}, {k,0,5})); "
        + "{v'(\"InterpolationOrder\"), v'''''(2.5)}", //
        "{{2},{0.0,0.0}}");
    check("h = Interpolation(Flatten(Table({{x,y},x^3-y},{x,0,4},{y,0,4}),1)); "
        + "Derivative(1,0)[h][\"InterpolationOrder\"]", //
        "{2,3}");
  }
}
