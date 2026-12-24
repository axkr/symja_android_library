package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Numerical functions of an expression in which a symbol has a value that depends on the variable. */
public class AssignedLocalSymbolsTest extends ExprEvaluatorTestCase {
  @Test
  public void testIntegralSumAndProduct() {
    check("Module({u=x^2},NIntegrate(If(x<1/2,u,-u),{x,0,1}))", //
        "-0.25");
    check("Module({u=n+1},NSum(If(n>2,1/u^2,u),{n,1,Infinity}))", //
        "5.28382");
  }

  @Test
  public void testMinimum() {
    check("Module({u=t^2},NMinimize(If(t>0,u-t,-u+t^4),t)[[1]])", //
        "-0.25");
    check("Module({u=t^2},FindMinimum(If(t>0,u-3*t,u),{t,1})[[1]])", //
        "-2.25");
    check("Module({u=t^2},NMaxValue({If(t>0,t-u,0),0<t<2},t))", //
        "0.25");
  }

  @Test
  public void testRoot() {
    check("Module({u=t^2},FindRoot(If(t>0,u-5,-u),{t,1}))", //
        "{t->2.23607}");
    check("Module({u=t^2},FindRoot({If(t>0,u-3,-u),s-2*t},{{t,1},{s,1}}))", //
        "{t->1.73205,s->3.4641}");
  }

  @Test
  public void testFit() {
    check("Module({u=x^2},FindFit({{1,2.1},{2,8.1},{3,17.8}},a*If(x>0,u,-u),{a},x))", //
        "{a->1.98673}");
    check("Module({u=x^2},NonlinearModelFit({{1,2.1},{2,8.1},{3,17.8}},a*If(x>0,u,-u),{a},x)[1.5])", //
        "4.47015");
  }

  @Test
  public void testDifferentialEquation() {
    check("Module({u=t^2},y(2)/.First(NDSolve({y'(t)==If(t>0,u,-u),y(0)==0},y,{t,0,2})))", //
        "2.66667");
  }

  @Test
  public void testAssignmentInAnEventAction() {
    check("Module({u=t^2},NDSolve({y'(t)==2,y(0)==0,WhenEvent(y(t)==1,u=t)},y,{t,0,1});Round(u,1/1000))", //
        "1/2");
    check("Module({v={}},NDSolve({y'(t)==2,y(0)==0,WhenEvent(y(t)==1,AppendTo(v,t))},y,{t,0,1});Round(v,1/1000))", //
        "{1/2}");
  }

  @Test
  public void testBoundVariables() {
    check("k=x^2;NIntegrate(NIntegrate(k*x,{k,0,1}),{x,0,1})", //
        "0.25");
    check("k=x^2;FindRoot(NIntegrate(k*x,{k,0,1})==1/4,{x,1})", //
        "{x->0.5}");
    check("k=x^2;NIntegrate(If(x>0,Sum(k*x,{k,1,3}),0),{x,0,1})", //
        "3.0");
    check("k=x^2;NIntegrate(If(x>0,Function(k,k+x)[2],0),{x,0,1})", //
        "2.5");
    check("k=x^2;NIntegrate(If(x>0,With({k=k},k*x),0),{x,0,1})", //
        "0.25");
    check("k=x^2;NIntegrate(If(x>0,k+Sum(k*x,{k,1,3}),0),{x,0,1})", //
        "3.33333");
    check("k=x^2;z:=k*x;NIntegrate(If(x>0,Sum(z,{k,1,3}),0),{x,0,1})", //
        "3.0");
  }
}
