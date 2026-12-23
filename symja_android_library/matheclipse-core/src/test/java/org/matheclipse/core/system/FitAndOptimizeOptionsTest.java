package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Options and arguments of the fitting, minimization and root finding functions. */
public class FitAndOptimizeOptionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testLinearFitWithWorkingPrecision() {
    check("FindFit({{1,3},{2,5},{4,9}},a*x+b,{a,b},x,WorkingPrecision->Infinity)", //
        "{a->2,b->1}");
    check("FindFit({{1,2},{2,5},{3,7}},a*x+b,{a,b},x,WorkingPrecision->25)", //
        "{a->2.5,b->-0.3333333333333333333333333}");
  }

  @Test
  public void testLevenbergMarquardt() {
    check("FindMinimum((x-3)^2+(y+1)^2,{{x,0},{y,0}},Method->\"LevenbergMarquardt\")", //
        "{0.0,{x->3.0,y->-1.0}}");
    check("FindMinimum(x^4-x,{x,1},Method->\"LevenbergMarquardt\")", //
        "FindMinimum(x^4-x,{x,1},Method->LevenbergMarquardt)");
  }

  @Test
  public void testFindRootSystemForms() {
    check("FindRoot(x+y==3&&x-y==1,{{x,0.5},{y,0.5}})", //
        "{x->2.0,y->1.0}");
    check("FindRoot({{2,1},{1,3}}.v=={3,5},{v,{1,1}})", //
        "{v->{0.8,1.4}}");
  }

  @Test
  public void testInvalidData() {
    check("FindFit({{1,2},{2,Indeterminate},{3,4}},a*x+b,{a,b},x)", //
        "FindFit({{1,2},{2,Indeterminate},{3,4}},a*x+b,{a,b},x)");
    check("Fit({{1,2},{2,Infinity},{3,4}},{1,x},x)", //
        "Fit(\n{{1,2},\n {2,Infinity},\n {3,4}},{1,x},x)");
  }

  @Test
  public void testNMinimizeFarFromStartRegion() {
    check("Round(First(NMinimize(Cos(x/90)+(x/4000-1)^2,x)),0.001)", //
        "-0.996");
  }

  @Test
  public void testStepMonitorOfLinearFit() {
    check("steps=0; {FindFit({{1,3},{2,5},{4,9}},a*x+b,{a,b},x,WorkingPrecision->Infinity,StepMonitor:>(steps++)),steps>0}", //
        "{{a->2,b->1},True}");
    check("steps=0; {Round(Values(FindFit({{1,3},{2,5},{4,9}},a*x+b,{a,b},x,Method->\"NMinimize\",StepMonitor:>(steps++))),0.001),steps>0}", //
        "{{2.0,1.0},True}");
  }

  @Test
  public void testLevenbergMarquardtEvenPowers() {
    check("Round(First(FindMinimum(x^4+(y-2)^2,{{x,1},{y,0}},Method->\"LevenbergMarquardt\")),0.001)", //
        "0.0");
    check("Round(First(FindMinimum(E^(2*x)+x^2,{x,1},Method->\"LevenbergMarquardt\")),0.001)", //
        "0.608");
  }

  /** A quadratic valley with many local minima far away. */
  @Test
  public void testFarMinimum() {
    check("Round(x/.Last(NMinimize((x-1800)^2/10^6-Cos(x/90-20),x)),0.01)", //
        "1800.0");
  }

  /** The minimum of a sum of squares has machine precision. */
  @Test
  public void testLevenbergMarquardtDigits() {
    check("Abs(2*(x-2)+2*Sin(x)*Cos(x)/.Last(FindMinimum((x-2)^2+Sin(x)^2,{x,1},Method->\"LevenbergMarquardt\")))<10^(-13)", //
        "True");
  }

  /** The normal equations keep the working precision. */
  @Test
  public void testFitWorkingPrecision() {
    check("Precision(Last(CoefficientList(Fit({{1,3},{2,4},{3,7}},{1,x},x,WorkingPrecision->30),x)))", //
        "30");
  }

  /** The monitor gets the value of a vector variable. */
  @Test
  public void testMonitorOfVectorVariable() {
    check("Reap(FindRoot({{3.0,1.0},{1.0,2.0}}.v=={5,5},{v,{1,1}},StepMonitor:>Sow(Round(v))))", //
        "{{v->{1.0,2.0}},{{{1,2},{1,2}}}}");
  }

  @Test
  public void testGlobalFitWithWorkingPrecision() {
    check("FindFit({{0,2},{1,3},{2,7}},a*Exp(b*x),{a,b},x,Method->\"NMinimize\",WorkingPrecision->25)", //
        "{a->1.631330693689246981690019,b->0.7220039194269184683171707}");
  }

  /** Parameters which the data don't determine: the solution with the smallest norm. */
  @Test
  public void testUndeterminedParametersWithWorkingPrecision() {
    check("FindFit({{0,1.0},{1,3.0}},a*x+b*x,{a,b},x,WorkingPrecision->20)", //
        "{a->1.5,b->1.5}");
    check("Fit({{0,1},{1,3},{2,8}},{x,2*x,3*x},x,WorkingPrecision->20)", //
        "3.8*x");
    // a+b*Pi is the coefficient of E^x
    check("Abs((a+b*Pi/.FindFit({{0,1},{1,3},{2,8}},a*Exp(x)+b*Pi*Exp(x),{a,b},x,WorkingPrecision->25))-(1+3*E+8*E^2)/(1+E^2+E^4))<10^(-22)", //
        "True");
  }
}
