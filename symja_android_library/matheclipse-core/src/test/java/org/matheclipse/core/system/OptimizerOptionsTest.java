package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

/**
 * The options and argument forms of the numerical optimizers and of <code>FindRoot</code>, rules as
 * arguments which are no options, and the bin specifications of <code>Histogram</code>.
 */
@Isolated("<code>SetOptions</code> of a built-in function holds for the JVM")
public class OptimizerOptionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testWorkingPrecisionWithMachineNumbers() {
    // the minimum is as precise as its position
    check("Precision(First(FindMinimum((x-0.3)^2+0.7*Exp(x),{x,0},WorkingPrecision->25)))", //
        "25");
    check("FindMinimum((x-2)^2+1,{x,0},WorkingPrecision->-2)//Head", //
        "FindMinimum");
  }

  @Test
  public void testConstraintsAsSeparateArgument() {
    check("Chop(NArgMin((x-3)^2+(y+1)^2,{x>=4},{x,y})-{4,-1},10^-6)", //
        "{0,0}");
    check("Module({c=0},NMinValue((x-3)^2+1,x,StepMonitor:>c++);c>0)", //
        "True");
  }

  @Test
  public void testStartWhereTheFunctionOverflows() {
    check("First(FindMinimum(Exp(x-1),{x,900}))<10^-100", //
        "True");
  }

  @Test
  public void testDampedNewtonSteps() {
    // the full Newton steps leave the region of convergence
    check("x/.FindRoot(Tanh(x)-0.3,{x,-6})", //
        "0.30952");
    check("x/.FindRoot(ArcTan(x-2),{x,7})", //
        "2.0");
    check("x/.FindRoot(Cos(x)==x/2,{x,1},Method->\"Secant\")", //
        "1.02987");
  }

  @Test
  public void testSearchWithoutRootGivesThePointReached() {
    // the last of the iterations 2, 4, 8, ...
    check("FindRoot(1/x,{x,1},MaxIterations->20)", //
        "{x->1.04858*10^6}");
    // the full step to 3 gets no closer to zero, half of it does
    check("FindRoot(x^2-5,{x,1},MaxIterations->1)", //
        "{x->2.0}");
    // the function is closest to zero at Pi
    check("Abs(Pi-x/.FindRoot(Cos(x)+3/2,{x,1}))<10^-3", //
        "True");
    check("Abs(Pi-x/.FindRoot(Cos(x)+3/2,{x,1},Method->\"Secant\"))<10^-3", //
        "True");
    // such a point is no solution
    check("NSolve(Cos(x)+3/2==0&&0<x<6,x,Reals)", //
        "{}");
  }

  @Test
  public void testNewtonMethodOptions() {
    check("x/.FindRoot(Exp(x)==4-x,{x,1},Method->{\"Newton\",\"UpdateJacobian\"->2})", //
        "1.07373");
    check("FindRoot(Exp(x)==4-x,{x,1},Method->{\"Newton\",\"Bar\"->2})//Head", //
        "FindRoot");
    check("FindRoot(Exp(x)==4-x,{x,1},Method->{\"Newton\",\"UpdateJacobian\"->-3})//Head", //
        "FindRoot");
    // the name in the list selects the method, which needs a bracket
    check("FindRoot(Exp(x)==4-x,{x,1},Method->{\"Brent\"})//Head", //
        "FindRoot");
  }

  @Test
  public void testZeroMinimumWithWorkingPrecision() {
    // zero to 30 digits is no exact zero
    check("Head(First(FindMinimum((x-4)^2,{x,1},WorkingPrecision->30)))", //
        "Real");
  }

  @Test
  public void testDefaultOptions() {
    check("Options(NMinimize,MaxIterations)", //
        "{MaxIterations->Automatic}");
    check("Options(FindRoot,Evaluated)", //
        "{Evaluated->True}");
    check("Options(#,{MaxSteps,WorkingPrecision})&/@{NDSolve,NDSolveValue,ParametricNDSolveValue}", //
        "{{MaxSteps->Automatic,WorkingPrecision->MachinePrecision},"
            + "{MaxSteps->Automatic,WorkingPrecision->MachinePrecision},"
            + "{MaxSteps->Automatic,WorkingPrecision->MachinePrecision}}");
  }

  @Test
  public void testSetOptionsOfNDSolve() {
    check("old=Options(NDSolveValue); SetOptions(NDSolveValue,WorkingPrecision->28); "
        + "p={Precision(NDSolveValue({y'(t)==-3*y(t),y(0)==1},y(1),{t,0,1})), "
        + "Precision(NDSolveValue({y'(t)==-3*y(t),y(0)==1},y(1),{t,0,1},WorkingPrecision->20))}; "
        + "SetOptions(NDSolveValue,old); p", //
        "{28,20}");
  }

  @Test
  public void testRuleAsArgument() {
    // the second of two arguments is the expression, not an option
    check("{Apply(g,Heads->False), Apply(g,Heads->(a+b)^2)}", //
        "{g(Heads,False),g(Heads,(a+b)^2)}");
    // both sides of a rule are expanded, the right hand side of a delayed rule is held
    check("Expand({(c+1)*c->(c-1)*(c+1), c:>(c+1)*c})", //
        "{c+c^2->-1+c^2,c:>(c+1)*c}");
    check("Expand(z->(z+1)^2,Modulus->2)", //
        "z->1+z^2");
  }

  @Test
  public void testFactorIntegerOption() {
    check("FactorInteger(13,GaussianIntegers->False)", //
        "{{13,1}}");
  }

  @Test
  public void testHistogramBins() {
    check("Cases(Histogram({1,2,2,5,7},{0,9,3}),Rectangle(a_,b_):>{a,b},Infinity)", //
        "{{{0.0,0.0},{3.0,3.0}},{{3.0,0.0},{6.0,1.0}},{{6.0,0.0},{9.0,1.0}}}");
    check("Cases(Histogram({1,2,2,5,7},{{0,4,8}},\"PDF\"),Rectangle(a_,b_):>{a,b},Infinity)", //
        "{{{0.0,0.0},{4.0,0.15}},{{4.0,0.0},{8.0,0.1}}}");
  }

  @Test
  public void testUnknownPerformanceGoal() {
    // message: The PerformanceGoal option specification Best is not supported.
    check("Check(FindMinimum((x-3)^2,{x,0},PerformanceGoal->\"Best\"),\"message\")", //
        "message");
    check("Check(FindMinimum((x-3)^2,{x,0},PerformanceGoal->\"Speed\"),\"message\")//Chop", //
        "{0,{x->3.0}}");
  }
}
