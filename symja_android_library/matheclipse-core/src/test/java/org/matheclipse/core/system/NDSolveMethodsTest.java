package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The options, problem classes and methods of <code>NDSolve</code>: monitors, invalid option
 * values, boundary value problems, implicit equations, constrained systems, delays, partial
 * differential equations by lines, conditions on regions, parameters and more than machine
 * precision.
 */
public class NDSolveMethodsTest extends ExprEvaluatorTestCase {

  @Test
  public void testMonitors() {
    check("Module({c=0}, NDSolve({y'(t)==2-y(t),y(0)==0},y,{t,0,1},StepMonitor:>c++); c>1)", //
        "True");
    check("Catch(NDSolve({y'(t)==2-y(t),y(0)==0},y,{t,0,1},"
        + "EvaluationMonitor:>If(t>0.25,Throw(t>0.25))))", //
        "True");
  }

  @Test
  public void testCloseEvents() {
    // the zeros of Cos(80*t) for 0<t<1
    check("Length(First(Reap(NDSolve({y'(t)==2,y(0)==0,WhenEvent(Cos(40*y(t))==0,Sow(t))},y,"
        + "{t,0,1}))[[2]]))", //
        "25");
  }

  @Test
  public void testMethodNames() {
    check("(Abs(NDSolveValue({y'(t)==2-y(t),y(0)==0},y(1),{t,0,1},Method->#)-2+2*Exp(-1.0))<10^-6)&"
        + "/@{\"LSODA\",\"IDA\",\"ImplicitRungeKutta\"}", //
        "{True,True,True}");
  }

  @Test
  public void testInvalidProblems() {
    // contradictory initial values
    check("NDSolve({y'(t)==2-y(t),y(0)==0,y(0)==3},y,{t,0,1})//Head", //
        "NDSolve");
    check("NDSolve({y'(t)==2-y(t),y(0)==0},y,{t,0,1},MaxStepFraction->-3)//Head", //
        "NDSolve");
    check("NDSolve({y'(t)==2-y(t),y(0)==0},y,{t,0,1},MaxSteps->0)//Head", //
        "NDSolve");
    check("NDSolve({y'(t)==2-y(t),y(0)==0},y,{t,0,1},WorkingPrecision->-4)//Head", //
        "NDSolve");
  }

  @Test
  public void testSeveralSolutionsForTheDerivative() {
    // y == (1-t)^2 and y == (1+t)^2
    check("Chop(y(1/2)/.NDSolve({y'(t)^2==4*y(t),y(0)==1},y,{t,0,1/2}))", //
        "{0.25,2.25}");
  }

  @Test
  public void testImplicitDerivative() {
    check("NDSolveValue({2*y'(t)+Tanh(y'(t))==y(t),y(0)==2+Tanh(1.0)},y'(0),{t,0,1})", //
        "1.0");
  }

  @Test
  public void testBoundaryLayers() {
    // single shooting loses all digits of y'(0)
    check("Abs(NDSolveValue({y''(t)==225*y(t),y(0)==1,y(8)==1},y(1/15),{t,0,8})-Exp(-1.0))<10^-8", //
        "True");
    check("Abs(NDSolveValue({y''(t)==16*y(t),y(0)+y'(0)==3,y(6)==0},y(1/4),{t,0,6})+Exp(-1.0))"
        + "<10^-8", //
        "True");
  }

  @Test
  public void testIndexReduction() {
    // a pendulum of length 2: the length and the energy are kept
    check("s=NDSolveValue({u''(t)==-2*w(t)*u(t),v''(t)==-2*w(t)*v(t)-3,u(t)^2+v(t)^2==4,"
        + "u(0)==2,v(0)==0,u'(0)==0,v'(0)==0},{u,v},{t,0,3});"
        + "{Abs(s[[1]][3]^2+s[[2]][3]^2-4)<10^-6,"
        + "Abs((s[[1]]'[3])^2+(s[[2]]'[3])^2+6*s[[2]][3])<10^-6}", //
        "{True,True}");
  }

  @Test
  public void testNonlinearPDE() {
    // a viscous shock 1-Tanh(10*(x-t))
    check("Abs(NDSolveValue({D(u(t,x),t)==D(u(t,x),x,x)/20-u(t,x)*D(u(t,x),x),"
        + "u(0,x)==1-Tanh(10*x),u(t,-3)==2,u(t,3)==0},u(1/2,0.6),{t,0,1/2},{x,-3,3})"
        + "-1+Tanh(1.0))<10^-4", //
        "True");
  }

  @Test
  public void testDampedWavePDE() {
    check("w=Sqrt(4*Pi^2-1.0);"
        + "Abs(NDSolveValue({D(u(t,x),{t,2})+2*D(u(t,x),t)==D(u(t,x),{x,2}),u(0,x)==Sin(2*Pi*x),"
        + "Derivative(1,0)[u][0,x]==0,u(t,0)==0,u(t,1)==0},u(1/2,1/4),{t,0,1/2},{x,0,1})"
        + "-Exp(-1/2)*(Cos(w/2)+Sin(w/2)/w))<10^-5", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testThirdOrderPDE() {
    // a soliton 12*k^2*Sech(k*(x-10-4*k^2*t))^2 with k==1/2
    check("Abs(NDSolveValue({D(u(t,x),t)+u(t,x)*D(u(t,x),x)+D(u(t,x),{x,3})==0,"
        + "u(0,x)==3*Sech((x-10)/2)^2,u(t,0)==u(t,40)},u,{t,0,1/4},{x,0,40})[1/4,10.25]-3)<10^-3", //
        "True");
  }

  @Test
  public void testDelayEquations() {
    // the initial value is the history, and the derivative before t==0 is zero
    check("Chop(NDSolveValue({y''(t)==-4*y(t-1)+y'(t-1),y(0)==1,y'(0)==3},y(1),{t,0,1})-2,10^-9)", //
        "0");
    // a delayed highest derivative
    check("Chop(NDSolveValue({y'(t)==2*t+y'(t-1),y(t/;t<=0)==t^2},y(2),{t,0,2})-3,10^-9)", //
        "0");
  }

  @Test
  public void testConditionsOnRegions() {
    // u == 1+2*x-x^2
    check("NDSolveValue({-3*u''(x)==6,DirichletCondition(u(x)==1,x==0||x==2)},u,"
        + "Element({x},Line({{0},{2}})))[1/2]", //
        "1.75");
    // the flux 6 into the right end is a slope 2 there: u == 1+6*x-x^2
    check("Chop(NDSolveValue({-3*u''(x)==6+NeumannValue(6,x==2),"
        + "DirichletCondition(u(x)==1,x==0)},u,{x,0,2})[1]-6)", //
        "0");
  }

  @Test
  public void testParameterSensitivity() {
    // y(1) == 1+2*Exp(-a)
    check("Chop(Derivative(1)[ParametricNDSolveValue({y'(t)==-a*y(t)+a,y(0)==3},y(1),{t,0,1},{a})]"
        + "[2]+2*Exp(-2.0),10^-8)", //
        "0");
    check("Chop(Derivative(1,1)[ParametricNDSolveValue({y'(t)==-a*y(t),y(0)==b},y,{t,0,2},{a,b})]"
        + "[1,5][2]+2*Exp(-2.0),10^-8)", //
        "0");
  }

  @Test
  public void testWorkingPrecision() {
    check("NDSolveValue({y'(t)==-2*t*y(t),y(0)==1},y(3/2),{t,0,2},WorkingPrecision->32)" //
        + "-N(Exp(-9/4),32)==0", //
        "True");
    check("Precision(NDSolveValue({y'(t)==-2*t*y(t),y(0)==1},y'(3/2),{t,-1,2},"
        + "WorkingPrecision->32))", //
        "32");
    // a problem with most of the supported functions: more digits confirm the first ones
    check("f(p_):=NDSolveValue({y'(t)==Tan(t)*y(t)+Log(2+t)/Cosh(y(t))+ArcSinh(t),y(0)==1/2},y(1),"
        + "{t,0,1},WorkingPrecision->p);Abs(f(25)-f(30))<10^-23", //
        "True");
    // the pole at t==1/2 ends the solution
    check("Round(1000*NDSolveValue({y'(t)==y(t)^3,y(0)==1},y,{t,0,1},WorkingPrecision->24)"
        + "[\"Domain\"])", //
        "{{0,500}}");
    // sums of squares which stay constant to all digits
    check("Total(NDSolveValue({x'(t)==y(t),y'(t)==-9*x(t),x(0)==1,y(0)==0},{x(1)^2,y(1)^2/9},"
        + "{t,0,1},WorkingPrecision->28))-1==0", //
        "True");
  }

  @Test
  public void testStepOptions() {
    // a fraction of the range above 1 doesn't limit the steps
    check("Chop(NDSolveValue({y'(t)==3-y(t),y(0)==0},y(1),{t,0,1},MaxStepFraction->4)"
        + "-3+3*Exp(-1.0),10^-7)", //
        "0");
  }

  @Test
  public void testMessages() {
    check("Check(NDSolve({y'(t)==3-y(t)*z(t),y(0)==0},y,{t,0,1}),seen,NDSolve::underdet)", //
        "seen");
    check("Check(NDSolve({y'(t)==y(t),y'(t)==2*y(t),y(0)==1},y,{t,0,1}),seen,NDSolve::overdet)", //
        "seen");
    check("Check(NDSolve({y'(t)==y(t),z'(t)==z(t),y(0)==1},{y,z},{t,0,1}),seen,NDSolve::ndnco)", //
        "seen");
    check("Check(NDSolve({y'(t)==3-y(t),y(0)==0},y,{t,0,1},MaxSteps->-7),seen,NDSolve::ioppf)", //
        "seen");
    check("Check(NDSolve({y'(t)==3-y(t),y(0)==0},y,{t,0,1},StartingStepSize->0),seen,"
        + "NDSolve::ndsss)", //
        "seen");
    check("Check(NDSolve({y'(t)==3-y(t),y(0)==0},y,{t,0,1},PrecisionGoal->q),seen,"
        + "NDSolve::precg)", //
        "seen");
    check("Check(NDSolve({y''(t)==-y(t),y(0)==0,y(1)==1},y,{t,0,1},Method->\"Collocation\"),seen,"
        + "NDSolve::bdmtd)", //
        "seen");
    // the first solution is given
    check("Check(NDSolveValue({y'(t)^2==9*y(t)^2,y(0)==1},y(1/3),{t,0,1/3}),seen,"
        + "NDSolveValue::ndsvb)", //
        "seen");
    // the pole at r==0 is no underdetermined system
    check("Check(NDSolve({D(w(t,r),t)==D(w(t,r),r)/r+D(w(t,r),r,r),w(0,r)==1-r^2,w(t,-1)==0,"
        + "w(t,1)==0},w,{t,0,1/10},{r,-1,1}),seen,NDSolve::underdet)//Head", //
        "NDSolve");
  }

  @Test
  public void testDelayEquationMessages() {
    check("Check(NDSolveValue({y'(t)==-3*y(t-2),y(0)==1},y(1),{t,0,1}),seen,"
        + "NDSolveValue::ihist)", //
        "seen");
    check("Check(NDSolveValue({y'(t)==-y(t/3),y(0)==1},y(1),{t,0,1}),seen,NDSolveValue::cdelay)", //
        "seen");
  }

  @Test
  public void testDelayEquationEvents() {
    // y == 1-2*t for 0<=t<=1/2: the zero is where two pieces of the integration meet
    check("Chop(NDSolveValue({y'(t)==-2*y(t-1/2),y(t/;t<=0)==1,"
        + "WhenEvent(y(t)==0,\"StopIntegration\")},y,{t,0,3})[\"Domain\"]-{{0,1/2}},10^-9)", //
        "{{0,0}}");
    check("Chop(NDSolveValue({y'(t)==-2*y(t-1/2),y(t/;t<=0)==1,"
        + "WhenEvent(y(t)<0,\"StopIntegration\")},y,{t,0,3})[\"Domain\"]-{{0,1/2}},10^-9)", //
        "{{0,0}}");
    // the new state at t==1/2 is a jump, which the delay repeats at t==3/2
    check("Chop(NDSolveValue({y'(t)==-y(t-1),y(t/;t<=0)==1,WhenEvent(t==1/2,y(t)->4)},"
        + "{y(1/4),y(1),y(7/4)},{t,0,2})-{3/4,7/2,69/32},10^-9)", //
        "{0,0,0}");
  }

  @Test
  public void testDerivativeOfParametricFunction() {
    // y(1) == Exp(-2*a)
    check("p=ParametricNDSolveValue({y'(t)==-2*a*y(t),y(0)==1},y(1),{t,0,1},{a});"
        + "Chop((D(p(z^2),z)/.z->0.5)+2*Exp(-1/2),10^-7)", //
        "0");
  }

  @Test
  public void testWorkingPrecisionDomain() {
    check("NDSolveValue({y'(t)==3*y(t),y(0)==1},y,{t,0,2},WorkingPrecision->25)[\"Domain\"]"
        + "//Precision", //
        "25");
  }

  @Test
  public void testWorkingPrecisionAiryFunctions() {
    // the Airy functions themselves solve w'' == t*w
    check("Abs(NDSolveValue({y'(t)==AiryBiPrime(t)-AiryAiPrime(2*t),y(0)==AiryBi(0)-AiryAi(0)/2},"
        + "y(1),{t,0,1},WorkingPrecision->30)-N(AiryBi(1)-AiryAi(2)/2,30))<10^-28", //
        "True");
  }

  @Test
  public void testWorkingPrecisionBoundaryValues() {
    check("Abs(NDSolveValue({y''(t)==-4*y(t),y(0)==0,y(1)==1},y(1/4),{t,0,1},"
        + "WorkingPrecision->30)-N(Sin(1/2)/Sin(2),30))<10^-28", //
        "True");
    // y == 1/(1+t)^2
    check("Abs(NDSolveValue({y''(t)==6*y(t)^2,y(0)==1,y(1)==1/4},y(1/2),{t,0,1},"
        + "WorkingPrecision->30)-4/9)<10^-28", //
        "True");
  }

  /** One infinite goal leaves the other one to control the steps, two of them leave no tolerance. */
  @Test
  public void testInfiniteGoals() {
    check("Head(Quiet(NDSolve({y'(t)==3-y(t),y(0)==0},y,{t,0,1},"
        + "AccuracyGoal->Infinity,PrecisionGoal->Infinity)))", //
        "NDSolve");
    check("Abs(NDSolveValue({y'(t)==3-y(t),y(0)==0},y(1),{t,0,1},AccuracyGoal->Infinity)"
        + "-3*(1-Exp(-1)))<10^(-6)", //
        "True");
  }

  @Test
  public void testDelayedAlgebraicFunctions() {
    // z(t) is t until 1/2 and 1-t after it
    check("Chop(NDSolveValue({x'(t)==z(t-1/4),z(t)==If(t<1/2,t,1-t),x(0)==0,z(0)==0},x(1),"
        + "{t,0,1})-7/32,10^-9)", //
        "0");
    // the function depends on its own earlier values, 1+1/2+1/4+1/8
    check("Chop(NDSolveValue({x'(t)==1,z(t)==1/2*z(t-1/4)+UnitStep(t-1/10),x(0)==0,z(0)==0},z(1),"
        + "{t,0,1})-15/8,10^-9)", //
        "0");
    // the delay depends on the state
    check("Chop(NDSolveValue({x'(t)==1,z(t)==x(t-(3/10+x(t)^2/10)),x(0)==0,z(0)==0},z(1),"
        + "{t,0,1})-3/5,10^-9)", //
        "0");
    // a very short range of time
    check("Chop(NDSolveValue({10^-9*x'(t)==z(t-1/4*10^-9),z(t)==If(t<1/2*10^-9,1,-1),x(0)==0,"
        + "z(0)==1},x(10^-9),{t,0,10^-9})-1/2,10^-7)", //
        "0");
  }

  @Test
  public void testDelayedValueStartsToMove() {
    // z(t) is 0 until 1/4, where its slope jumps; the kink returns in w(t) at 1/2
    check("Chop(NDSolveValue({x'(t)==1,z(t)==x(t-1/4),w(t)==z(t-1/4)^2,y'(t)==w(t),x(0)==0,"
        + "z(0)==0,w(0)==0,y(0)==0},{z(3/8),w(3/4),y(1)},{t,0,1})-{1/8,1/16,1/24},10^-8)", //
        "{0,0,0}");
  }

  /** The solution of <code>x'(t) == -x(q*t)</code> with <code>x(0) == 1</code>. */
  private static String pantograph(String q, String t) {
    return "Sum((-1)^k*(" + q + ")^(k*(k-1)/2)*(" + t + ")^k/k!,{k,0,40})";
  }

  @Test
  public void testDelayShorterThanAStep() {
    // the delay grows from 0
    check("Chop(NDSolveValue({x'(t)==-z(t),z(t)==x(t/2),x(0)==1,z(0)==1},{x(1),x(5)},{t,0,5})-{"
        + pantograph("1/2", "1") + "," + pantograph("1/2", "5") + "},10^-8)", //
        "{0,0}");
    check("Chop(NDSolveValue({x'(t)==-z(t),z(t)==x(9/10*t),x(0)==1,z(0)==1},x(2),{t,0,2},"
        + "Method->\"BDF\")-" + pantograph("9/10", "2") + ",10^-6)", //
        "0");
    // the delay is 0 at t == 1
    check("Chop(NDSolveValue({x'(t)==1,z(t)==x(t-Abs(1-t)),x(0)==0,z(0)==0},{z(3/4),z(1),z(5/4)},"
        + "{t,0,2})-{1/2,1,1},10^-8)", //
        "{0,0,0}");
    // the delay is constant, but much shorter than the range
    check("Chop(NDSolveValue({x'(t)==-z(t),z(t)==x(t-10^-6),x(0)==1,z(0)==1},{x(1),x(10)},"
        + "{t,0,10})-{Exp(-1),Exp(-10)},10^-6)", //
        "{0,0}");
    // steps of any size give the same solution
    check("Chop(Subtract@@(NDSolveValue({x'(t)==-5*z(t),z(t)==x(t-1/10*(1+Sin(t)/2)),x(0)==1,"
        + "z(0)==1},{x(1),x(2)},{t,0,2},MaxStepSize->#)&/@{1/50,1}),10^-8)", //
        "{0,0}");
  }

  @Test
  public void testDelayedValuesInEvents() {
    check("NDSolveValue({x'(t)==1,z(t)==x(t-1/4),x(0)==0,z(0)==0,n(0)==0,"
        + "WhenEvent(x(t-1/4)>1/2,n(t)->1)},{n(0.74),n(0.76)},{t,0,1},DiscreteVariables->{n})", //
        "{0.0,1.0}");
    check("Chop(NDSolveValue({x'(t)==1,x(0)==0,n(0)==0,WhenEvent(x(t)>1/2,n(t)->x(t-1/4))},"
        + "n(1),{t,0,1},DiscreteVariables->{n})-1/4,10^-9)", //
        "0");
    check("Head(NDSolveValue({x'(t)==-x(t-1/4),x(t/;t<=0)==1,WhenEvent(x(t-1/4)<1/2,"
        + "\"StopIntegration\")},x,{t,0,2}))", //
        "NDSolveValue");
  }

  /** The product of two values of the function is too small for a machine number. */
  @Test
  public void testEventNextToZero() {
    check("NDSolveValue({x'(t)==If(t<1,1-t,0),x(0)==0,n(0)==0,"
        + "WhenEvent(If(t<1,1-t,0)<2.0*10^-308&&n(t)<=1/2,{n(t)->1})},{n(1/2),n(3/2)},{t,0,2},"
        + "DiscreteVariables->{n})", //
        "{0.0,1.0}");
  }

  /** The values between the steps of a stiff method are as exact as the ones at the steps. */
  @Test
  public void testValuesWithinStiffSteps() {
    check("Module({f=NDSolveValue({y'(t)==-100000*(y(t)-Cos(t)),y(0)==1},y,{t,0,2},"
        + "Method->\"StiffnessSwitching\")},"
        + "Max(Table(Abs(f(t)-(10^10*Cos(t)+10^5*Sin(t))/(1+10^10)),{t,0.5,1.99,0.0171}))<10^-8)", //
        "True");
  }

  /** The numbers of the steps show that the stiff method takes over early. */
  @Test
  public void testEarlySwitchToStiffMethod() {
    check("Module({c=0}, NDSolve({y'(t)==-10^6*(y(t)-Cos(t)),y(0)==1},y,{t,0,10},"
        + "StepMonitor:>c++); c<1000)", //
        "True");
  }

  /** A component which only events change, and a stiff one. */
  @Test
  public void testEventsWithStiffMethod() {
    check("Module({s=NDSolveValue({y'(t)==-10^5*(y(t)-k(t)),y(0)==0,k(0)==1,"
        + "WhenEvent(Mod(t,1)==0,k(t)->k(t)+1)},{y,k},{t,0,3.5},DiscreteVariables->{k})},"
        + "Round({s[[1]][0.5],s[[1]][1.5],s[[1]][3.4],s[[2]][3.4]},10^-6)//N)", //
        "{1.0,2.0,4.0,4.0}");
  }

  /** A step beyond the end of the domain of the right hand side is repeated with a smaller size. */
  @Test
  public void testStepWithoutValue() {
    check("Abs(NDSolveValue({y'(t)==-Sqrt(y(t)),y(0)==1},y(1.99),{t,0,1.99})-0.005^2)<10^-7", //
        "True");
    check("Abs(NDSolveValue({y'(t)==1/Log(y(t)),y(0)==1/2},y(0.153),{t,0,0.153})*"
        + "(Log(NDSolveValue({y'(t)==1/Log(y(t)),y(0)==1/2},y(0.153),{t,0,0.153}))-1)"
        + "-(1/2*(Log(1/2)-1)+0.153))<10^-6", //
        "True");
  }

  /**
   * The steps near the slowly varying solution of a very stiff system are long, and the values
   * between them are as exact as the ones at their ends.
   */
  @Test
  public void testLongStepsOfAVeryStiffSystem() {
    for (String rate : new String[] {"10^4", "10^6", "10^8"}) {
      check("n=0;s=NDSolveValue({y'(t)==-" + rate + "*(y(t)-Cos(t))-Sin(t),y(0)==1},y,{t,0,10}, "
          + "Method->\"BDF\",EvaluationMonitor:>(n++)); "
          + "{Max(Table(Abs(s(x)-Cos(x)),{x,0.0,10.0,0.013}))<5*10^-8,n<2000}", //
          "{True,True}");
    }
    // a fast transient at the start, and to the left
    check("s=NDSolveValue({y'(t)==10^6*(y(t)-Cos(t)),y(0)==0},y,{t,0,-3},Method->\"BDF\"); "
        + "Chop({s(-2.0)-Cos(2.0),s(-2.9)-Cos(2.9)},2*10^-6)", //
        "{0,0}");
    // an event within a long step
    check("NDSolveValue({y'(t)==-Sin(t)-1000*(y(t)-Cos(t))^3-10^9*(y(t)-Cos(t)),y(0)==1, "
        + "WhenEvent(y(t)==0,e=t)},y,{t,0,2},Method->\"BDF\"); Chop(e-Pi/2,10^-8)", //
        "0");
  }

  /** The derivatives with respect to the variables are approximated by differences. */
  @Test
  public void testStiffSystemWithANumericFunction() {
    check("g(a_?NumericQ,b_?NumericQ):=10^7*(a-b^2); "
        + "n=0;s=NDSolveValue({u'(t)==-g(u(t),v(t)),v'(t)==-v(t),u(0)==1,v(0)==1},{u,v},{t,0,2}, "
        + "Method->\"BDF\",EvaluationMonitor:>(n++)); "
        + "{Chop(s[[1]][1.5]-Exp(-3.0),10^-6),Chop(s[[2]][1.5]-Exp(-1.5),10^-7),n<2000}", //
        "{0,0,True}");
  }
}
