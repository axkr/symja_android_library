package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Tests for the numerical ODE solvers <code>NDSolve</code> and <code>NDSolveValue</code>.
 *
 * <p>
 * The solutions are compared against their closed forms with a tolerance rather than against the
 * printed digits of the current implementation, so that a change of step size, solver or error
 * control does not break a test whose answer got no worse. See
 * {@link ExprEvaluatorTestCase#checkApprox(String, double, double)}.
 *
 * <p>
 * A solution is always bound to a symbol before it is applied - <code>f=y/.Part(s,1);f(1.0)</code>
 * rather than <code>(y/.Part(s,1))(1.0)</code>. Only an identifier can head a function application
 * in the relaxed syntax these tests are parsed with; a parenthesized expression followed by another
 * parenthesized expression is implicit multiplication, so the second form silently evaluates to
 * <code>1.0*InterpolatingFunction(...)</code> instead of sampling the solution at <code>1.0</code>.
 */
public class NDSolveTest extends ExprEvaluatorTestCase {

  /**
   * A <code>WhenEvent</code> whose first argument is a real valued expression fires where it
   * changes its sign, in both directions; <code>"StopIntegration"</code>, also thrown, ends the
   * solution there.
   */
  @Test
  public void testStopIntegrationDomainEndsAtEvent() {
    check("te = 0; s = NDSolve({y'(t) == -y(t), y(0) == 4, "
        + "WhenEvent(y(t) == 1, te = t; \"StopIntegration\")}, y, {t, 0, 3}); "
        + "{te, (y(\"Domain\") /. First(s))[[1, 2]] == te}", //
        "{1.38629,True}");
  }

  @Test
  public void testWhenEventRealValuedExpression() {
    check("tt = 0; s = NDSolve({y''(t) == -4*y(t), y(0) == 2, y'(0) == 0, "
        + "WhenEvent(y(t) - 1, Throw(tt = t, \"StopIntegration\"))}, y, {t, 0, 5});"
        + "{Round(10^6*tt), Round(10^6*(y(\"Domain\") /. First(s))), Round(10^6*Pi/6)}", //
        "{523599,{{0,523599}},523599}");
    check("tt = 0; NDSolve({y'(t) == -2*y(t), y(0) == 3, "
        + "WhenEvent(3*(y(t) - 1), tt = t; \"StopIntegration\")}, y, {t, 0, 4});"
        + "{Round(10^6*tt), Round(10^6*Log(3)/2)}", //
        "{549306,549306}");
    // Pi/6, 5*Pi/6 and 13*Pi/6, upwards and downwards
    check("tt = {}; NDSolve({y'(t) == Cos(t), y(0) == 0, WhenEvent(y(t) - 1/2, AppendTo(tt, t))}, "
        + "y, {t, 0, 7}); Round(10^5*tt)", //
        "{52360,261799,680678}");
  }

  /** The first event of a fast oscillator is located, with the derivative there. */
  @Test
  public void testWhenEventFastOscillator() {
    check("Table(tt = 0; s = NDSolve({y''(t) == -w^2*y(t), y(0) == 1, y'(0) == 0, "
        + "WhenEvent(y(t) - 1/4, tt = t; \"StopIntegration\")}, y, {t, 0, 50}); f = y /. First(s);"
        + "{Round(10^6*(tt - ArcCos(1/4)/w)), Round(10^3*(f'(tt)/w + Sin(ArcCos(1/4))))}, "
        + "{w, {30, 150, 400}})", //
        "{{0,0},{0,0},{0,0}}");
  }

  /** A machine number initial value of a constant solution is its value everywhere. */
  @Test
  public void testNDSolveConstantSolutionKeepsInitialValue() {
    check("s = y /. First(NDSolve({y'(t) == 0, y(0) == 0.3}, y, {t, 0, 40}));"
        + "Union(Table(s(t) - 0.3, {t, 0, 40, 0.23}))", //
        "{0.0}");
    check("s = y /. First(NDSolve({y'(t) == 0, y(0) == 0.7}, y, {t, -2, 9}));"
        + "Union(Table(s(t) - 0.7, {t, -2, 9, 0.11}))", //
        "{0.0}");
  }

  @Test
  public void testNDSolveAlgebraicEquationWithConsistentDerivativeValue() {
    // w(t) == 3*v(t) fixes w; v'(0) == 3 only repeats what the equations give at t == 0
    checkApprox("sol=NDSolve({v'(t)==w(t),w(t)==3*v(t),v(0)==1,v'(0)==3},{v,w},{t,0,1});"
        + "v(0.5)/.First(sol)", //
        Math.exp(1.5), 1.0e-6);
    checkApprox("sol=NDSolve({v'(t)==w(t),w(t)==3*v(t),v(0)==1,v'(0)==3},{v,w},{t,0,1});"
        + "w(0.5)/.First(sol)", //
        3.0 * Math.exp(1.5), 1.0e-5);
    // an inconsistent derivative value isn't dropped
    check("NDSolve({v'(t)==w(t),w(t)==3*v(t),v(0)==1,v'(0)==2},{v,w},{t,0,1})", //
        "NDSolve({v'(t)==w(t),w(t)==3*v(t),v(0)==1,v'(0)==2},{v,w},{t,0,1})");
  }

  @Test
  public void testNDSolveIndexArgumentUnknowns() {
    // the unknowns q(1, t), q(2, t) of a function q whose first argument is an index
    checkApprox("s=NDSolve({Derivative(0,1)[q][1,t]==2*q(2,t),Derivative(0,1)[q][2,t]==-2*q(1,t),"
        + "q(1,0)==0,q(2,0)==1},{q(1,t),q(2,t),Derivative(0,1)[q][2,t]},{t,0,1});"
        + "q(1,t)/.First(s)/.t->0.25", //
        Math.sin(0.5), 1.0e-6);
    checkApprox("s=NDSolve({Derivative(0,1)[q][1,t]==2*q(2,t),Derivative(0,1)[q][2,t]==-2*q(1,t),"
        + "q(1,0)==0,q(2,0)==1},{q(1,t),q(2,t),Derivative(0,1)[q][2,t]},{t,0,1});"
        + "Derivative(0,1)[q][2,t]/.First(s)/.t->0.25", //
        -2.0 * Math.sin(0.5), 1.0e-5);
    check("s=NDSolve({Derivative(0,1)[q][1,t]==2*q(2,t),Derivative(0,1)[q][2,t]==-2*q(1,t),"
        + "q(1,0)==0,q(2,0)==1},{q(1,t),q(2,t),Derivative(0,1)[q][2,t]},{t,0,1});"
        + "Keys(First(s))", //
        "{q(1,t),q(2,t),Derivative(0,1)[q][2,t]}");
  }

  // exponential_growth
  @Test
  public void testNDSolveExponentialGrowth() {
    checkApprox("sol=NDSolve({y'(x)==y(x),y(0)==1},y,{x,0,1});y(0.5)/.Part(sol,1)", //
        Math.exp(0.5), 0.001);
  }

  // linear_growth
  @Test
  public void testNDSolveLinearGrowth() {
    checkApprox("sol=NDSolve({y'(x)==1,y(0)==0},y,{x,0,1});y(0.5)/.Part(sol,1)", //
        0.5, 0.001);
  }

  // quadratic_growth
  @Test
  public void testNDSolveQuadraticGrowth() {
    checkApprox("sol=NDSolve({y'(x)==x,y(0)==0},y,{x,0,1});y(1)/.Part(sol,1)", //
        0.5, 0.001);
  }

  // interpolating_function_display / dependent_variable_form_keeps_the_argument
  @Test
  public void testNDSolveInterpolatingFunctionDisplay1() {
    check("NDSolve({y'(x)==y(x),y(0)==1},y(x),{x,0,1})", //
        "{{y(x)->InterpolatingFunction({{0.0,1.0}},<>)(x)}}");
  }

  // dependent_variable_form_keeps_the_argument
  @Test
  public void testNDSolveInterpolatingFunctionDisplay2() {
    check("NDSolve({y'(x)==y(x),y(0)==1},y,{x,0,1})", //
        "{{y->InterpolatingFunction({{0.0,1.0}},<>)}}");
  }

  // second_order_harmonic
  @Test
  public void testNDSolveSecondOrderHarmonic() {
    checkApprox("sol=NDSolve({y''(x)+y(x)==0,y(0)==1,y'(0)==0},y,{x,0,4});y(N(Pi))/.Part(sol,1)", //
        -1.0, 0.01);
  }

  // coupled_first_order_system
  @Test
  public void testNDSolveCoupledFirstOrderSystem() {
    checkApprox(
        "s=NDSolve({x'(t)==y(t),y'(t)==-x(t),x(0)==1,y(0)==0},{x,y},{t,0,4});fx=x/.Part(s,1);fx(N(Pi))", //
        -1.0, 0.01);
  }

  // implicit_second_order_system
  @Test
  public void testNDSolveImplicitSecondOrderSystem() {
    // u''(t) + v''(t) == -(u(t) + v(t))
    // u''(t) - v''(t) == -(u(t) - v(t))
    checkApprox(
        "s=NDSolve({u''(t)+v''(t)==-1*(u(t)+v(t)),u''(t)-v''(t)==-1*(u(t)-v(t)),u(0)==1,u'(0)==0,v(0)==0,v'(0)==0},{u,v},{t,0,3});fu=u/.Part(s,1);fu(1.0)", //
        Math.cos(1.0), 0.01);
  }

  // interior_initial_point_integrates_both_directions
  @Test
  public void testNDSolveInteriorInitialPoint() {
    // w(0) and w(2) are E^-1 and E^1. Neither is reproduced to the last bit: the values come out of
    // an adaptive integrator started at the interior point t==1 and run in both directions, so they
    // carry its error - measured at roughly 4*10^-12 backwards and 3*10^-11 forwards. Compared with
    // a relative tolerance for that reason, rather than as printed strings.
    checkNumeric("s=NDSolve({w'(t)==w(t),w(1)==1},w,{t,0,2});f=w/.Part(s,1);{f(0.0),f(2.0)}", //
        "{0.36787944117144233,2.718281828459045}", 1.0e-8);
  }

  // event_locator_stops_integration
  @Test
  public void testNDSolveEventLocatorStopsIntegration() {
    // the event y(t)==0.5 of y'==-y, y(0)==1 is located at Log(2). The root is bracketed on the
    // integrator's continuous extension, so its accuracy is bounded by the solver tolerance and not
    // by the root finder - compared with a relative tolerance for that reason.
    checkNumeric(
        "s=NDSolve({y'(t)==-y(t),y(0)==1},y,{t,0,10},Method->{\"EventLocator\",\"Event\"->y(t)-0.5,\"EventAction\":>Throw(stopT=t,\"StopIntegration\")});fy=y/.Part(s,1);{stopT,fy(stopT)}", //
        "{0.6931471805599453,0.5}", 1.0e-8);
  }

  @Test
  public void testNDSolveEventLocatorListOfEvents() {
    // of the two events y(t)==0.8 and y(t)==0.25 of y'==-y, y(0)==1 the first one met, at
    // Log(5/4), stops the integration
    checkNumeric(
        "s=NDSolve({y'(t)==-y(t),y(0)==1},y,{t,0,10},Method->{\"EventLocator\",\"Event\"->{y(t)-0.25,y(t)-0.8},\"EventAction\":>Throw(stopT=t,\"StopIntegration\")});fy=y/.Part(s,1);{stopT,fy(stopT)}", //
        "{0.22314355131420976,0.8}", 1.0e-8);
  }

  // symbolic_initial_condition_value
  @Test
  public void testNDSolveSymbolicInitialConditionValue() {
    checkApprox("s=NDSolve({y'(t)==0,y(0)==-1*ArcCos(31/40)},y,{t,0,1});fy=y/.Part(s,1);fy(1.0)", //
        -Math.acos(31.0 / 40.0), 0.001);
  }

  // ndsolve_value returns_interpolating_function
  @Test
  public void testNDSolveValueReturnsInterpolatingFunction() {
    check("NDSolveValue({y'(x)==-y(x),y(0)==1},y,{x,0,10})", //
        "InterpolatingFunction({{0.0,10.0}},<>)");
  }

  @Test
  public void testNDSolveValueListOfOneFunction() {
    // a list was asked for, so that a list is returned
    check("NDSolveValue({x'(t)==-x(t),x(0)==1},{x},{t,0,1})", //
        "{InterpolatingFunction({{0.0,1.0}},<>)}");
    check("NDSolveValue({x'(t)==-x(t),x(0)==1},{x(t)},{t,0,1})", //
        "{InterpolatingFunction({{0.0,1.0}},<>)(t)}");
    check("NDSolveValue({x'(t)==-x(t),x(0)==1},x,{t,0,1})", //
        "InterpolatingFunction({{0.0,1.0}},<>)");
    // a delay, a boundary value problem and more digits
    check("NDSolveValue({x'(t)==-x(t-1),x(t/;t<=0)==1},{x},{t,0,1})", //
        "{InterpolatingFunction({{0.0,1.0}},<>)}");
    check("NDSolveValue({x''(t)==-x(t),x(0)==0,x(1)==1},{x},{t,0,1})", //
        "{InterpolatingFunction({{0.0,1.0}},<>)}");
    check("NDSolveValue({x'(t)==x(t),x(0)==1},{x},{t,0,1},WorkingPrecision->30)", //
        "{InterpolatingFunction({{0.0,1.0}},<>)}");
    check("ParametricNDSolveValue({x'(t)==-c*x(t),x(0)==1},{x},{t,0,1},{c})[2]", //
        "{InterpolatingFunction({{0.0,1.0}},<>)}");
  }

  // ndsolve_value can_evaluate
  @Test
  public void testNDSolveValueCanEvaluate() {
    checkApprox("f=NDSolveValue({y'(x)==-y(x),y(0)==1},y,{x,0,10});f(0)", //
        1.0, 0.001);
  }

  // the equations and the initial conditions may be combined with `&&` instead of a list
  @Test
  public void testAndOperatorInsteadOfList() {
    check("NDSolve(y'(x)==y(x) && y(0)==1,y(x),{x,0,1})", //
        "{{y(x)->InterpolatingFunction({{0.0,1.0}},<>)(x)}}");
    checkApprox("sol=NDSolve(y'(x)==y(x) && y(0)==1,y,{x,0,1});y(0.5)/.Part(sol,1)", //
        Math.exp(0.5), 0.001);
    checkApprox(
        "sol=NDSolve(y''(x)+y(x)==0 && y(0)==1 && y'(0)==0,y,{x,0,4});y(N(Pi))/.Part(sol,1)", //
        -1.0, 0.01);
    checkApprox(
        "s=NDSolve(x'(t)==y(t) && y'(t)==-x(t) && x(0)==1 && y(0)==0,{x,y},{t,0,4});fx=x/.Part(s,1);fx(N(Pi))", //
        -1.0, 0.01);
    check("NDSolveValue(y'(x)==-y(x) && y(0)==1,y,{x,0,10})", //
        "InterpolatingFunction({{0.0,10.0}},<>)");
  }

  // blow_up_before_domain_end_returns_a_truncated_interpolating_function
  @Test
  public void testNDSolveBlowUpBeforeDomainEnd() {
    // y' == y^2, y(0) == 1 is 1/(1-t), which has a pole at t == 1. Asking for {t,0,2} used to throw
    // away every point which had been integrated up to the pole and leave NDSolve unevaluated. A
    // shooting method guesses initial values whose trajectory blows up before the endpoint all the
    // time, so failing the whole call on such a guess breaks the search which made it. The solution
    // has to come back as an InterpolatingFunction over the range it did reach instead.
    check("sol=NDSolve({y'(t)==y(t)^2, y(0)==1}, y, {t,0,2});Head(Part(sol,1,1,2))", //
        "InterpolatingFunction");
    // Message NDSolve: At t == 1.0, step size is effectively zero; singularity or stiff system
    // suspected.
    // The range ends just short of the pole rather than at the requested 2. Matched as a pattern
    // because where exactly the stepping gives up is a property of the solver and its tolerances.
    checkRegex("sol=NDSolve({y'(t)==y(t)^2, y(0)==1}, y, {t,0,2});f=y/.Part(sol,1);Normal(f)", //
        "InterpolatingFunction\\(\\{\\{0\\.0,0\\.9\\d*\\}\\},<>\\)");
    // and the part of the solution which was integrated is the right one
    checkApprox("sol=NDSolve({y'(t)==y(t)^2, y(0)==1}, y, {t,0,2});f=y/.Part(sol,1);f(0.5)", //
        2.0, 1e-6);
    checkApprox("sol=NDSolve({y'(t)==y(t)^2, y(0)==1}, y, {t,0,2});f=y/.Part(sol,1);f(0.9)", //
        10.0, 1e-4);
  }

  // the same for an integration which runs backwards from the initial point
  @Test
  public void testNDSolveBlowUpBackwards() {
    checkRegex("sol=NDSolve({y'(t)==y(t)^2, y(0)==-1}, y, {t,-2,0});f=y/.Part(sol,1);Normal(f)", //
        "InterpolatingFunction\\(\\{\\{-0\\.9\\d*,0\\.0\\}\\},<>\\)");
    // y' == y^2, y(0) == -1 is -1/(1+t), with its pole at t == -1
    checkApprox("sol=NDSolve({y'(t)==y(t)^2, y(0)==-1}, y, {t,-2,0});f=y/.Part(sol,1);f(-0.5)", //
        -2.0, 1e-6);
  }

  // the unknown written with the space variable first, its derivatives and its domain in that
  // order
  @Test
  public void testNDSolvePDESpaceFirst() {
    check("u=NDSolveValue({D(w(x,t),t)==D(w(x,t),x,x), w(x,0)==Sin(Pi*x), w(0,t)==0, w(1,t)==0}, "
        + "w, {t,0,2}, {x,0,1});{Abs(u(0.25,0.05)-Sin(Pi/4)*Exp(-Pi^2*0.05))<10^-3, u(\"Domain\")}", //
        "{True,{{0.0,1.0},{0.0,2.0}}}");
  }

  // the slope at an end, a DirichletCondition written into the equation or given at the start
  @Test
  public void testNDSolvePDEEndConditions() {
    // the steady state of w(t,0) == 0 and a slope 1/2 at x == 2 is w = x/2
    check("u=NDSolveValue({D(w(t,x),t)==3*D(w(t,x),x,x), w(0,x)==0, w(t,0)==0, "
        + "Derivative(0,1)[w][t,2]==1/2}, w, {t,0,20}, {x,0,2});Round(1000*{u(20,1),u(20,2)})", //
        "{500,1000}");
    check("u=NDSolveValue({D(w(x,t),t)==D(w(x,t),x,x), w(x,0)==0, Derivative(1,0)[w][0,t]==-2, "
        + "w(3,t)==0}, w, {t,0,40}, {x,0,3});Round(1000*{u(0,40),u(1,40)})", //
        "{6000,4000}");
    // both ends insulated: the cosine mode decays as Exp(-k^2*t)
    check("u=NDSolveValue({D(w(t,x),t)==D(w(t,x),x,x), w(0,x)==Cos(2*x), "
        + "Derivative(0,1)[w][t,0]==0, Derivative(0,1)[w][t,Pi]==0}, w, {t,0,1/4}, {x,0,Pi});"
        + "Abs(u(1/4,1/2)-Exp(-1)*Cos(1))<10^-3", //
        "True");
    check("u=NDSolveValue({D(w(t,x),t)==D(w(t,x),x,x)+DirichletCondition(w(t,x)==1,x==0)"
        + "+DirichletCondition(w(t,x)==3,x==2), DirichletCondition(w(t,x)==1,t==0)}, w, "
        + "{t,0,10}, {x,0,2});Round(1000*u(10,1))", //
        "2000");
  }

  // an If on the state switches the right hand side where its test changes, followed exactly
  @Test
  public void testNDSolveIfSwitch() {
    check("s=NDSolveValue({y'(t)==If(y(t)<1/100,5000,(2-y(t))/10), y(0)==0}, y, {t,0,300});"
        + "{s(\"Domain\"), Abs(s(10^-6)-1/200)<10^-8, Abs(s(50)-(2-199/100*Exp(-5)))<10^-5}", //
        "{{{0.0,300.0}},True,True}");
    check("s=NDSolveValue({y'(t)==If(t>=1,0,3), y(0)==0}, y, {t,0,2});Abs(s(2)-3)<10^-8", //
        "True");
    check("s=NDSolveValue({y'(t)==If(y(t)>1,-1,1), y(0)==0}, y, {t,0,3});Abs(s(1/2)-1/2)<10^-8", //
        "True");
  }

  // a factor of the time derivative that depends on x or t and keeps its sign: the equation is
  // divided by it; w = t + Sin(Pi x) and w = Sin(Pi x)/(1+t)^(Pi^2)
  @Test
  public void testNDSolvePDEVariableTimeFactor() {
    check("u=NDSolveValue({(3-x)*D(w(t,x),t)==D(w(t,x),x,x)+(3-x)+Pi^2*Sin(Pi*x), "
        + "w(0,x)==Sin(Pi*x), w(t,0)==t, w(t,1)==t}, w, {t,0,1/2}, {x,0,1});"
        + "Abs(u(1/2,1/3)-1/2-Sin(Pi/3))<10^-5", //
        "True");
    check("u=NDSolveValue({-(3-x)*D(w(t,x),t)==-D(w(t,x),x,x)-(3-x)-Pi^2*Sin(Pi*x), "
        + "w(0,x)==Sin(Pi*x), w(t,0)==t, w(t,1)==t}, w, {t,0,1/2}, {x,0,1});"
        + "Abs(u(1/2,1/3)-1/2-Sin(Pi/3))<10^-5", //
        "True");
    check("u=NDSolveValue({(1+t)*D(w(t,x),t)==D(w(t,x),x,x), w(0,x)==Sin(Pi*x), "
        + "w(t,0)==0, w(t,1)==0}, w, {t,0,1/2}, {x,0,1});"
        + "Abs(u(1/2,1/2)-(3/2)^(-Pi^2))<10^-6", //
        "True");
    // a flux through an end is divided by the factor there; w = t + Cos(Pi x) + x^2/2
    check("u=NDSolveValue({(2+x)*D(w(t,x),t)==D(w(t,x),x,x)+1+x+Pi^2*Cos(Pi*x)"
        + "+NeumannValue(1,x==1), w(0,x)==Cos(Pi*x)+x^2/2}, w, {t,0,1/2}, {x,0,1});"
        + "{Abs(u(1/2,0.4)-1/2-Cos(0.4*Pi)-0.08)<10^-3, Abs(u(1/2,1))<10^-3}", //
        "{True,True}");
    // a factor that vanishes on the domain is not divided by
    check("NDSolveValue({x*D(w(t,x),t)==D(w(t,x),x,x), w(0,x)==Sin(Pi*x), w(t,0)==0, "
        + "w(t,1)==0}, w, {t,0,1}, {x,0,1})//Head", //
        "NDSolveValue");
    check("NDSolveValue({(1/3-x)*D(w(t,x),t)==D(w(t,x),x,x), w(0,x)==Sin(Pi*x), w(t,0)==0, "
        + "w(t,1)==0}, w, {t,0,1}, {x,0,1})//Head", //
        "NDSolveValue");
  }

  // the "Grid" of a solution lists the times the integrator stepped to, ascending
  @Test
  public void testNDSolveSolutionGrid() {
    check("g=NDSolveValue({y'(t)==-2*y(t), y(0)==3}, y, {t,-1,2})[\"Grid\"];"
        + "{First(g), Last(g), OrderedQ(g), 5<Length(g)<200, Dimensions(g)[[2]]}", //
        "{{-1.0},{2.0},True,True,1}");
    // a switch located once takes few steps
    check("Length(NDSolveValue({y'(t)==If(y(t)<10^-2, 10^5, (2-y(t))/20), y(0)==0}, y, "
        + "{t,0,500})[\"Grid\"])<300", //
        "True");
  }

  // a coefficient without a value at a grid point, 1/r through r == 0, leaves the problem unsolved
  @Test
  public void testNDSolvePDESingularCoefficient() {
    check("NDSolveValue({D(w(t,r),t)==1/r*D(r*D(w(t,r),r),r), w(0,r)==Cos(Pi*r/2), "
        + "w(t,-1)==0, w(t,1)==0}, w, {t,0,1/10}, {r,-1,1})//Head", //
        "NDSolveValue");
    // the pole between the grid points is found too
    check("NDSolveValue({D(w(t,r),t)==1/r*D(r*D(w(t,r),r),r), w(0,r)==Cos(Pi*r/2.02), "
        + "w(t,-1)==0, w(t,1.01)==0}, w, {t,0,1/10}, {r,-1,1.01})//Head", //
        "NDSolveValue");
    check("NDSolveValue({D(w(t,x),t)==D(w(t,x),x,x)+D(w(t,x),x)/(x-0.3337), w(0,x)==Sin(Pi*x), "
        + "w(t,0)==0, w(t,1)==0}, w, {t,0,1/10}, {x,0,1})//Head", //
        "NDSolveValue");
    // away from the axis the radial operator has its values
    check("u=NDSolveValue({D(w(t,r),t)==1/r*D(r*D(w(t,r),r),r), w(0,r)==1, "
        + "w(t,1/2)==1, w(t,1)==1}, w, {t,0,1/10}, {r,1/2,1});Abs(u(1/10,3/4)-1)<10^-8", //
        "True");
  }

  // a NeumannValue is the flux into the bar through its end: the total grows by it
  @Test
  public void testNDSolvePDENeumannValue() {
    check("u=NDSolveValue({D(w(x,t),t)-3*D(w(x,t),x,x)==NeumannValue(2,x==0)+NeumannValue(0,x==1), "
        + "w(x,0)==0}, w, {t,0,1/2}, {x,0,1});Round(100*NIntegrate(u(x,0.5),{x,0,1}))", //
        "100");
    // an end without a condition is insulated: w = t + (x-1)^2/2 - 1/6 once the start has died away
    check("u=NDSolveValue({D(w(x,t),t)-D(w(x,t),x,x)==NeumannValue(1,x==0), w(x,0)==0}, "
        + "w, {t,0,1}, {x,0,1});{Abs(u(0,1)-4/3)<10^-3, Abs(u(1,1)-5/6)<10^-3}", //
        "{True,True}");
    // a value at one end and a flux at the other; the steady state is w = x/2
    check("u=NDSolveValue({D(w(x,t),t)==D(w(x,t),x,x)+NeumannValue(1/2,x==1), w(x,0)==0, "
        + "DirichletCondition(w(x,t)==0,x==0)}, w, {t,0,6}, {x,0,1});Abs(u(0.6,6)-0.3)<10^-3", //
        "True");
    // before the steady state
    check("u=NDSolveValue({D(w(x,t),t)==D(w(x,t),x,x)+NeumannValue(1,x==1), w(x,0)==0, "
        + "DirichletCondition(w(x,t)==0,x==0)}, w, {t,0,5}, {x,0,1});Abs(u(1,1.0)-0.93128)<10^-4", //
        "True");
    // with a drift term the NeumannValue is still the diffusive flux
    check("u=NDSolveValue({D(w(x,t),t)==D(w(x,t),x,x)-D(w(x,t),x)+NeumannValue(1,x==0), "
        + "w(x,0)==0}, w, {t,0,1}, {x,0,1});Abs(u(0.5,1)-1.49114)<10^-4", //
        "True");
  }

  // a field which diffuses, coupled through its end to a quantity without a space derivative: what
  // the one gains the other loses
  @Test
  public void testNDSolvePDECoupledReservoir() {
    check("s=NDSolveValue({D(p(x,t),t)-2*D(p(x,t),x,x)==NeumannValue(-(p(x,t)-q(x,t)),x==1), "
        + "p(x,0)==1, 3*D(q(x,t),t)==-(q(x,t)-p(x,t)), q(x,0)==0}, {p,q}, {t,0,1}, {x,0,1});"
        + "Round(1000*(NIntegrate(s[[1]](x,1),{x,0,1})+3*s[[2]](1,1)))", //
        "1000");
  }

  @Test
  public void testNDSolveValueOfExpression() {
    // a value of the solution, not the solution: y(x) = E^(-2*x)
    checkApprox("NDSolveValue({y'(x)==-2*y(x),y(0)==1},y(1),{x,0,1})", //
        Math.exp(-2.0), 1.0e-6);
    checkApprox("NDSolveValue({y'(x)==-2*y(x),y(0)==1},y(1/2)+y(1),{x,0,1})", //
        Math.exp(-1.0) + Math.exp(-2.0), 1.0e-6);
  }

  @Test
  public void testParametricNDSolveValueFunctionOfParameter() {
    // y(x) = 3*E^(c*x)
    check("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{c});"
        + "{Head(pf),MatchQ(pf,_ParametricFunction),Head(pf(0.5))}", //
        "{ParametricFunction,True,InterpolatingFunction}");
    checkApprox(
        "pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{c});f=pf(0.5);f(2.0)", //
        3.0 * Math.exp(1.0), 1.0e-5);
    checkApprox(
        "pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{c});f=pf(-3/4);f(2.0)", //
        3.0 * Math.exp(-1.5), 1.0e-5);
  }

  @Test
  public void testParametricNDSolveValueExpressionTargets() {
    // u(s) = h*Cos(w*s); the parameter w is given with a range
    checkApprox("pf=ParametricNDSolveValue({u''(s)==-w^2*u(s),u(0)==h,u'(0)==0},u(1),{s,0,1},"
        + "{{w,1,3},h});pf(2.0,0.5)", //
        0.5 * Math.cos(2.0), 1.0e-5);
    checkApprox("pf=ParametricNDSolveValue({u''(s)==-w^2*u(s),u(0)==h,u'(0)==0},{u(1),u'(1)},"
        + "{s,0,1},{w,h});v=pf(2.0,0.5);v[[2]]", //
        -0.5 * 2.0 * Math.sin(2.0), 1.0e-5);
  }

  @Test
  public void testParametricNDSolveValueSolutionsAreKept() {
    // the same parameter value gives the same solution object, not a second solution
    check("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{c});"
        + "{pf(0.25)===pf(0.25),pf(0.25)===pf(0.75)}", //
        "{True,False}");
    // only a few recent values are kept: after a sweep over 20 others the first one is solved
    // again, with the same values
    check("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{c});f=pf(0.25);"
        + "Do(pf(k/10.0),{k,20});g=pf(0.25);{f===g,f(2.0)==g(2.0),pf(2.0)===pf(2.0)}", //
        "{False,True,True}");
  }

  @Test
  public void testParametricNDSolveValueOutsideRangeAndComplex() {
    // a range doesn't restrict the values; y(1) = 3*E^c
    checkApprox("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y(1),{x,0,2},{{c,0,1}});"
        + "pf(-2.0)", //
        3.0 * Math.exp(-2.0), 1.0e-5);
    check("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y(1),{x,0,2},{{c,0,1}});"
        + "v=pf(I);Round(10^5*{Re(v),Im(v)})", //
        "{162091,252441}");
  }

  @Test
  public void testParametricNDSolveValueUnevaluated() {
    // a symbolic value stays without a message, the wrong number of values gives one
    check("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{c});"
        + "{pf(z),Check(pf(1.0,2.0),err)}", //
        "{ParametricFunction(<>)[z],err}");
    // fewer values than parameters give the same message
    check("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==d},y,{x,0,2},{c,d});"
        + "{Check(pf(1.0),err),pf(1.0)}", //
        "{err,ParametricFunction(<>)[1.0]}");
    // no parameter symbol
    check("Check(ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{Sin}),err)", //
        "err");
    check("ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{Sin})", //
        "ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y,{x,0,2},{Sin})");
  }

  @Test
  public void testParametricNDSolveValueRepeatedParameter() {
    // a repeated parameter takes one value per position; the first one is used
    check("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y(1),{x,0,2},{c,c});"
        + "{Head(pf),Check(pf(0.5),err)}", //
        "{ParametricFunction,err}");
    checkApprox("pf=ParametricNDSolveValue({y'(x)==c*y(x),y(0)==3},y(1),{x,0,2},{c,c});"
        + "pf(0.5,7.0)", //
        3.0 * Math.exp(0.5), 1.0e-5);
  }

  @Test
  public void testNDSolveTinyTimeScale() {
    // ranges of a few 10^-14 are far shorter than the smallest step an ordinary range may take
    check("s=NDSolve({y'(t)==-y(t)/10^-14,y(0)==2},y,{t,0,4*10^-14});"
        + "Abs((y(2*10^-14)/.First(s))-2*Exp(-2.0))<10^-6", //
        "True");
    check("w=2*10^14;s=NDSolve({p'(t)==q(t),q'(t)==-w^2*p(t),p(0)==0,q(0)==w},{p,q},"
        + "{t,0,3*10^-14});Abs((p(2*10^-14)/.First(s))-Sin(4.0))<10^-6", //
        "True");
  }

  @Test
  public void testNDSolveEventLocatorLogicalEvent() {
    // a logical event happens where its truth value changes; without an action the integration
    // stops at the first one
    check("s=NDSolve({y'(t)==2*t,y(0)==0},y,{t,0,5},"
        + "Method->{\"EventLocator\",\"Event\":>y(t)>9||y(t)<-4});"
        + "Round(1000*y(\"Domain\")/.First(s))", //
        "{{0,3000}}");
    check("s=NDSolve({y'(t)==-1,y(0)==0},y,{t,0,5},"
        + "Method->{\"EventLocator\",\"Event\":>y(t)<-2.5});"
        + "Round(1000*y(\"Domain\")/.First(s))", //
        "{{0,2500}}");
    // an equation event happens where both sides are equal
    check("s=NDSolve({y'(t)==2,y(0)==0},y,{t,0,10},"
        + "Method->{\"EventLocator\",\"Event\":>y(t)==5});"
        + "Round(1000*y(\"Domain\")/.First(s))", //
        "{{0,2500}}");
    // with an action the integration goes on, and the action runs at every change of the truth
    // value, when it turns true and when it turns false again
    check("r=Reap(NDSolve({y'(t)==Cos(t),y(0)==0},y,{t,0,10},"
        + "Method->{\"EventLocator\",\"Event\":>y(t)>0.5,\"EventAction\":>Sow(t)}));"
        + "{Round(1000*r[[2,1]]),y(\"Domain\")/.r[[1,1]]}", //
        "{{524,2618,6807,8901},{{0.0,10.0}}}");
  }

  @Test
  public void testFamilyOverAParameter() {
    // the second variable is never differentiated: an equation in t for each of its values
    check("f=NDSolveValue({D(u(t,c),t)==-c*u(t,c),u(0,c)==2-c},u,{t,0,1},{c,0,2});"
        + "{f(\"Domain\"),Abs(f(0.5,1.3)-0.7*Exp(-0.65))<10^-6,"
        + "Abs(Derivative(1,0)[f][0.5,1.3]+1.3*0.7*Exp(-0.65))<10^-5,"
        + "Last(Dimensions(f(\"ValuesOnGrid\")))}", //
        "{{{0.0,1.0},{0.0,2.0}},True,True,51}");
    // second order with an initial velocity
    check("sol=NDSolve({D(v(t,w),t,t)==-w^2*v(t,w),v(0,w)==0,Derivative(1,0)[v][0,w]==w},"
        + "v,{t,0,2},{w,1,3});Abs((v(1.2,2.5)/.sol[[1]])-Sin(3.0))<10^-6", //
        "True");
    // the parameter as the first argument, and a given number of its points
    check("f=NDSolveValue({D(u(c,t),t)==-u(c,t),u(c,0)==c},u,{t,0,1},{c,0,1},\"MinPoints\"->61);"
        + "{f(\"Domain\"),Dimensions(f(\"ValuesOnGrid\"))[[1]],Abs(f(0.4,0.5)-0.4*Exp(-0.5))<10^-6}", //
        "{{{0.0,1.0},{0.0,1.0}},61,True}");
    // the points of the parameter as a method option of the spatial discretization; fewer than
    // the default 51 aren't used
    check("f=NDSolveValue({D(u(c,t),t)==-u(c,t),u(c,0)==c},u,{t,0,1},{c,0,1},"
        + "Method->{\"MethodOfLines\",\"SpatialDiscretization\"->{\"TensorProductGrid\",\"MinPoints\"->71}});"
        + "Dimensions(f(\"ValuesOnGrid\"))[[1]]", //
        "71");
    check("f=NDSolveValue({D(u(c,t),t)==-u(c,t),u(c,0)==c},u,{t,0,1},{c,0,1},"
        + "Method->{\"MethodOfLines\",\"SpatialDiscretization\"->{\"TensorProductGrid\",\"MinPoints\"->9}});"
        + "Dimensions(f(\"ValuesOnGrid\"))[[1]]", //
        "51");
    // a member which runs into a singularity ends the family there: u == c/(2-c*t) for c == 1
    // at t == 2
    check("f=NDSolveValue({D(u(t,c),t)==u(t,c)^2,u(0,c)==c/2},u,{t,0,3},{c,0,1});"
        + "{Abs(f(\"Domain\")[[1,2]]-2)<10^-6,Abs(f(1.5,0.5)-0.4)<10^-5}", //
        "{True,True}");
    // an unknown given as a call: the rule and the value are calls too
    check("sol=NDSolve({D(u(t,c),t)==-2*u(t,c),u(0,c)==c},u(t,c),{t,0,1},{c,0,1});"
        + "{sol[[1,1,1]],Abs((u(t,c)/.sol[[1]]/.{t->0.5,c->0.8})-0.8*Exp(-1.0))<10^-6}", //
        "{u(t,c),True}");
  }

  @Test
  public void testFirstPartIsTheDomain() {
    check("sol=NDSolve({y'(t)==2,y(0)==1},y,{t,0,3});"
        + "{(y/.sol[[1]])[[1]],(y/.sol[[1]])[[1,1,2]]}", //
        "{{{0.0,3.0}},3.0}");
  }

  /**
   * A function which is never differentiated and only appears together with derivatives: the
   * equations are solved together for the derivatives and the function. Exactly y = (5+3*t)/4 and
   * q = ((5+3*t)/5)^(-8/3).
   */
  @Test
  public void testAlgebraicFunctionTimesDerivative() {
    check("s = NDSolve({y(t)*q'(t) + 2*q(t) == 0, y(t)*(q'(t) + 4*q(t)) == 3*(1 + t)*q(t),"
        + " q(0) == 1}, {q, y}, {t, 0, 2});"
        + "Max(Abs(({q(2), y(2), q(1), y(1)} /. First(s)) - {(11/5)^(-8/3), 11/4, (8/5)^(-8/3),"
        + " 2})) < 10^-8", //
        "True");
  }

  /**
   * The equations for the derivative and the function which is never differentiated have two
   * solutions: the one whose value starts at the given initial value is followed.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testAlgebraicFunctionFollowsInitialBranch() {
    check("s = NDSolve({y(a)*q'(a) == D(q(a)*x(a), a), -y(a)*q'(a) == 4*x(a) - y(a),"
        + " -(1 - y(a))*q'(a) == (4*(1 - x(a)) - (1 - y(a)))/3, x(0) == 0.4, y(0) == 0.6,"
        + " q(0) == 8}, {x, y, q}, {a, 0, 1});"
        + "Max(Abs(({x(1), y(1), q(1)} /. First(s)) - {0.3550606852026396, 0.5505213099370134,"
        + " 6.3758837744968355})) < 10^-8", //
        "True");
    // without y(0) the solution nearest to the guess 1 is followed: y(0) is 0.6, not 4
    check("s = NDSolve({y(a)*q'(a) == D(q(a)*x(a), a), -y(a)*q'(a) == 4*x(a) - y(a),"
        + " -(1 - y(a))*q'(a) == (4*(1 - x(a)) - (1 - y(a)))/3, x(0) == 0.4, q(0) == 8},"
        + " {x, y, q}, {a, 0, 1});"
        + "Max(Abs(({y(0), x(1), y(1), q(1)} /. First(s)) - {0.6, 0.3550606852026396,"
        + " 0.5505213099370134, 6.3758837744968355})) < 10^-8", //
        "True");
  }

  /** The values of the solutions, also of a function which is never differentiated. */
  @Test
  public void testNDSolveValueOfAlgebraicFunction() {
    check("Max(Abs(NDSolveValue({y(t)*q'(t) + 2*q(t) == 0,"
        + " y(t)*(q'(t) + 4*q(t)) == 3*(1 + t)*q(t), q(0) == 1}, {q(2), y(2)}, {t, 0, 2})"
        + " - {(11/5)^(-8/3), 11/4})) < 10^-8", //
        "True");
  }

  /** A coefficient function with definitions is no unknown function of the equations. */
  @Test
  public void testNDSolveValueDefinedCoefficient() {
    check("h(s_?NumberQ) := 2*s", //
        "");
    check("Abs(NDSolveValue({w'(s) == h(s)*w(s), w(0) == 2}, w(1), {s, 0, 3}) - 2*E) < 10^-6", //
        "True");
    check("ClearAll(h)", //
        "");
    // a cleared function is unknown again
    check("v(s_) := s", //
        "");
    check("Clear(v)", //
        "");
    check("Max(Abs(NDSolveValue({v(s)*p'(s) + 2*p(s) == 0,"
        + " v(s)*(p'(s) + 4*p(s)) == 3*(1 + s)*p(s), p(0) == 1}, {p(2), v(2)}, {s, 0, 2})"
        + " - {(11/5)^(-8/3), 11/4})) < 10^-8", //
        "True");
    check("ClearAll(v)", //
        "");
  }

  /**
   * Mod(t, p) == c fires once per period; c == p fires where Mod(t, p) jumps back to 0, and c
   * outside of [0, p] never.
   */
  @Test
  public void testWhenEventModResidue() {
    check("cnt(ev_) := n(5.3) /. First(NDSolve({n'(t) == 0, n(0) == 0, WhenEvent(ev, n(t) -> n(t) + 1)}, n, {t, 0, 5.3}));"
        + "{cnt(Mod(t, 2) == 0.75), cnt(Mod(t, 3/2) == 1), cnt(Mod(t, 2) == 2), cnt(Mod(t, 2) == 5/2), cnt(Mod(t, 2) == -1/2)}", //
        "{3.0,3.0,2.0,0.0,0.0}");
    check("ClearAll(cnt)", //
        "");
  }

  @Test
  public void testDiscreteVariables() {
    // the slope a changes sign at every whole t and is constant in between
    check("s = NDSolve({x'(t) == a(t), x(0) == 0, a(0) == 1, "
        + "WhenEvent(Mod(t, 1) == 0, a(t) -> -a(t))}, {x, a}, {t, 0, 3}, "
        + "DiscreteVariables -> {a}); {x(0.5), x(1.5), x(2.5), a(0.5), a(1.5)} /. s", //
        "{{0.5,0.5,0.5,1.0,-1.0}}");
    // a discrete variable which isn't asked for is left out of the result
    check("s = NDSolve({x'(t) == a(t), x(0) == 0, a(0) == 1, WhenEvent(x(t) == 3/4, a(t) -> 0)}, "
        + "x, {t, 0, 3}, DiscreteVariables -> a); {x(1/2), x(2), Length(s(1))} /. s", //
        "{{0.5,0.75,1}}");
    check("NDSolveValue({x'(t) == a(t), x(0) == 0, a(0) == 2, WhenEvent(t == 1, a(t) -> -1)}, "
        + "x(3), {t, 0, 3}, DiscreteVariables -> {a(t)}) // Chop", //
        "0");
    // at the time of an event the discrete variable has its new value
    check("s = NDSolve({x'(t) == a(t), x(0) == 0, a(0) == 1, WhenEvent(t == 1, a(t) -> 3)}, "
        + "{x, a}, {t, 0, 2}, DiscreteVariables -> {a}); {a(0.5), a(1), a(1.5), x(2)} /. s", //
        "{{1.0,3.0,3.0,4.0}}");
    // an event at the end of the range acts there too
    check("s = NDSolve({x'(t) == a(t), x(0) == 0, a(0) == 1, "
        + "WhenEvent(Mod(t, 1) == 0, a(t) -> -a(t))}, {x, a}, {t, 0, 3}, "
        + "DiscreteVariables -> {a}); {x(3), a(3), a(2), a(1)} /. s", //
        "{{1.0,-1.0,1.0,-1.0}}");
    check("s = NDSolve({x'(t) == a(t), x(0) == 0, a(0) == 1, WhenEvent(t == 2, a(t) -> 5)}, "
        + "{x, a}, {t, 0, 2}, DiscreteVariables -> {a}); {x(2), a(2), a(1.9)} /. s", //
        "{{2.0,5.0,1.0}}");
    // a built-in symbol is no discrete variable
    check("NDSolve({x'(t) == x(t), x(0) == 1}, x, {t, 0, 1}, DiscreteVariables -> {Sin})", //
        "NDSolve({x'(t)==x(t),x(0)==1},x,{t,0,1},DiscreteVariables->{Sin})");
    // a discrete variable needs an initial value
    check("NDSolve({x'(t) == a(t), x(0) == 0, WhenEvent(t == 1, a(t) -> -1)}, x, {t, 0, 2}, "
        + "DiscreteVariables -> {a})", //
        "NDSolve({x'(t)==a(t),x(0)==0,WhenEvent(t==1,a(t)->-1)},x,{t,0,2},DiscreteVariables->{a})");
    check("MemberQ(Options(NDSolve)[[All, 1]], DiscreteVariables)", //
        "True");
  }

  /** An event whose action makes its own condition true again runs once. */
  @Test
  public void testWhenEventResetsItsOwnCondition() {
    check("NDSolveValue({y''(t)==-10, y(0)==5, y'(0)==0, WhenEvent(y(t)<=0, "
        + "{y(t)->0, y'(t)->-9/10*y'(t)})}, {y(1.5), y'(1.5)}, {t, 0, 1.6})", //
        "{3.25,4.0}");
  }

  @Test
  public void testEventSetOffUsesDerivative() {
    check("NDSolveValue({x'(t)==-x(t), x(0)==1, n(0)==0, a(0)==0, WhenEvent(t==1, n(t)->1), "
        + "WhenEvent(n(t)>=1, a(t)->x'(t))}, a(3/2), {t, 0, 2}, "
        + "DiscreteVariables->{n, a}) + Exp(-1) // Chop(#, 10^-6)&", //
        "0");
    // the jump of n doubles the derivative
    check("NDSolveValue({x'(t)==-n(t)*x(t), x(0)==1, n(0)==1, a(0)==0, WhenEvent(t==1, n(t)->2), "
        + "WhenEvent(x'(t)<-1/2 && t>1/2, a(t)->x'(t))}, a(3/2), {t, 0, 2}, "
        + "DiscreteVariables->{n, a}) + 2*Exp(-1) // Chop(#, 10^-6)&", //
        "0");
    // the derivative at a delayed time
    check("Quiet(NDSolveValue({x'(t)==-x(t-1), x(t/;t<=0)==1, n(0)==0, a(0)==0, "
        + "WhenEvent(t==1/2, n(t)->1), WhenEvent(n(t)>=1, a(t)->x'(t))}, a(3/2), {t, 0, 2}, "
        + "DiscreteVariables->{n, a}))", //
        "-1.0");
  }

  /** Of the alternative events at one time only the first one acts. */
  @Test
  public void testAlternativeEvents() {
    check("NDSolveValue({x'(t)==1, x(0)==0, n(0)==0, "
        + "WhenEvent(Mod(t,2)==0, n(t)->n(t)+10, \"Alternative\"->{1,0}), "
        + "WhenEvent(Mod(t,1)==0, n(t)->n(t)+1, \"Alternative\"->{1,1})}, "
        + "{n(1.5), n(2.5), n(3.5)}, {t, 0, 4}, DiscreteVariables->{n})", //
        "{1.0,11.0,12.0}");
    // the first event is found last, and the other one jumps to where its condition holds
    check("NDSolveValue({x'(t)==1, x(0)==0, n(0)==0, "
        + "WhenEvent(x(t)>=1, n(t)->n(t)+1, \"Alternative\"->{1,1}), "
        + "WhenEvent(t>=1, {n(t)->n(t)+10, x(t)->2}, \"Alternative\"->{1,0})}, "
        + "{n(1.5), x(1.5)}, {t, 0, 2}, DiscreteVariables->{n}) // Chop", //
        "{10.0,2.5}");
  }

  /** After one event has changed the state, the other ones at the same time still act. */
  @Test
  public void testEventsAtTheSameTime() {
    check("NDSolveValue({x'(t)==1, x(0)==0, n(0)==0, m(0)==0, "
        + "WhenEvent(Floor(50*t)>n(t), n(t)->n(t)+1), "
        + "WhenEvent(Mod(t,1/50)==0&&t>1/100, {m(t)->x(t), x(t)->0})}, "
        + "{n(0.065), n(0.105), m(0.065), x(0.105)}, {t, 0, 0.11}, DiscreteVariables->{n,m}) "
        + "// Chop", //
        "{3.0,5.0,0.02,0.005}");
    // each of the events counts
    check("NDSolveValue({x'(t)==1, x(0)==0, n(0)==0, WhenEvent(Mod(t,1)==0, n(t)->n(t)+1), "
        + "WhenEvent(Mod(t,2)==0, n(t)->n(t)+1)}, {n(1.5), n(2.5), n(4.5)}, {t, 0, 5}, "
        + "DiscreteVariables->{n})", //
        "{1.0,3.0,6.0}");
    // the events act in their order, and p and q are the values before all of them
    check("NDSolveValue({x'(t)==1, x(0)==0, a(0)==1, b(0)==2, "
        + "WhenEvent(Mod(t,1)==0, a(t)->q, \"Alternative\"->{0,0,0,{q->b(t)}}), "
        + "WhenEvent(Mod(t,1)==0, b(t)->p, \"Alternative\"->{1,0,0,{p->a(t)}})}, "
        + "{a(1.5), b(1.5), a(2.5), b(2.5)}, {t, 0, 3}, DiscreteVariables->{a,b})", //
        "{2.0,1.0,1.0,2.0}");
    check("NDSolveValue({x'(t)==1, x(0)==0, a(0)==0, b(0)==0, "
        + "WhenEvent(x(t)>1, b(t)->5, \"Alternative\"->{0,0}), "
        + "WhenEvent(t>1, a(t)->10*b(t), \"Alternative\"->{1,0})}, "
        + "{a(1.5), b(1.5)}, {t, 0, 3}, DiscreteVariables->{a,b})", //
        "{50.0,5.0}");
  }

  /** The rates are constant, and the last event is at the end. */
  @Test
  public void testEventAtTheEnd() {
    check("NDSolveValue({x'(t)==1, x(0)==0, a(0)==0, WhenEvent(Mod(t,1/100)==0, x(t)->0), "
        + "WhenEvent(Sin(100*Pi*t)<0, a(t)->t)}, {a(0.013), a(0.035), x(0.013)}, {t, 0, 0.05}, "
        + "DiscreteVariables->{a}) // Chop", //
        "{0.01,0.03,0.003}");
  }

  /** The events are closer together than the usual distance of two looks at the function. */
  @Test
  public void testManyPeriodicEvents() {
    check("NDSolveValue({x'(t)==1, x(0)==0, n(0)==0, WhenEvent(Mod(t,1/1000)==0, n(t)->n(t)+1)}, "
        + "n(1.0005), {t, 0, 2}, DiscreteVariables->{n})", //
        "1000.0");
  }

  /**
   * A pulse is much shorter than the distance of two looks at the function. Its end is known from the
   * start time, which another event sets.
   */
  @Test
  public void testShortPulses() {
    for (String width : new String[] {"0.00001", "0.000001"}) {
      String pulse = "Piecewise({{False, t-a(t) < 0.0054}, {True, t-a(t) < 0.0054+" + width
          + "}}, False)";
      checkApprox("f = NDSolveValue({x'(t)==m(t), m(0)==0, a(0)==0, x(0)==0, "
          + "WhenEvent(Mod(t,0.01)==0, a(t)->t, \"Alternative\"->{2,0,0,{},{}}), "
          + "WhenEvent(" + pulse + "&&m(t)<=1/2, m(t)->1, \"Alternative\"->{0,0,1,{},{}}), "
          + "WhenEvent(Not(" + pulse + ")&&m(t)>1/2, m(t)->0, \"Alternative\"->{1,0,1,{},{}})}, "
          + "x, {t, 0, 2}, DiscreteVariables->{m,a}); f(0.1)/" + width, 10.0, 1.0e-3);
    }
  }
}
