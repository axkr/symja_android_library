package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Equations in absolute values and in inverse functions of degrees, integers of one sign,
 * quantified rational equations, limits of step functions and conditions.
 */
public class EquationsAndLimitsOfConditionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testEquationsInAbs() {
    check("Solve(Abs(t)^2-Abs(t)==12,t)", //
        "{{t->-4},{t->4}}");
    check("Solve(Abs(t)^2-5*Abs(t)+6==0,t)", //
        "{{t->-3},{t->-2},{t->2},{t->3}}");
    check("Solve(Abs(t)^2+3*Abs(t)==-2,t)", //
        "{}");
    check("Solve(Abs(t-1)^2==9,t)", //
        "{{t->-2},{t->4}}");
  }

  @Test
  public void testInverseFunctionsOfDegrees() {
    check("Solve(ArcSinDegrees(t)==45,t)", //
        "{{t->1/Sqrt(2)}}");
    check("Solve(ArcCotDegrees(3*t)==25,t)", //
        "{{t->CotDegrees(25)/3}}");
    check("Solve(ArcCosDegrees(t)==60,t)", //
        "{{t->1/2}}");
    // the values of ArcSinDegrees are at most 90
    check("Solve(ArcSinDegrees(t)==100,t)", //
        "{}");
  }

  @Test
  public void testIntegersOfOneSign() {
    check("Solve(t<=3,t,PositiveIntegers)", //
        "{{t->1},{t->2},{t->3}}");
    check("Solve(t^2<=4,t,NonNegativeIntegers)", //
        "{{t->0},{t->1},{t->2}}");
    check("Solve(t^2==9,t,NegativeIntegers)", //
        "{{t->-3}}");
    check("Solve(t+s==5,{t,s},PositiveIntegers)", //
        "{{t->1,s->4},{t->2,s->3},{t->3,s->2},{t->4,s->1}}");
    check("Solve(t^2+s^2==25,{t,s},PositiveIntegers)", //
        "{{t->4,s->3},{t->3,s->4}}");
    check("Solve({t+s==5,t-s==9},{t,s},PositiveIntegers)", //
        "{}");
  }

  @Test
  public void testIntegerRanges() {
    check("Reduce(1/4<t<3/4||t>7/2,t,Integers)", //
        "t∈Integers&&t>=4");
    check("FindInstance(t^2<-1,t,Integers)", //
        "{}");
    check("Reduce(2<=t<=2||t>9,t,Integers)", //
        "t∈Integers&&(t>=10||t==2)");
    check("FindInstance(t>1&&t^2<3,t,Rationals)", //
        "{{t->4/3}}");
    check("FindInstance(t>1&&t^2<3,t,Rationals,3)", //
        "{{t->5/4},{t->4/3},{t->3/2}}");
  }

  @Test
  public void testVanishingCoefficient() {
    check("Reduce((s-1)*t==s-1,t)", //
        "(s!=1&&t==1)||s==1");
    check("Reduce(s*t==u*s,t)", //
        "(s!=0&&t==u)||s==0");
    check("Reduce(s*t==u,t)", //
        "(s!=0&&t==u/s)||(s==0&&u==0)");
    check("Reduce(s*t^2==s*t,t)", //
        "(s!=0&&(t==0||t==1))||s==0");
  }

  @Test
  public void testExistsRationalEquation() {
    check("Resolve(Exists(t,1/t==c))", //
        "c!=0");
    check("Resolve(Exists(t,(2*t+1)/(t-3)==c))", //
        "c!=2");
    check("Resolve(Exists(t,1/(t^2+4)==c))", //
        "c!=0");
  }

  @Test
  public void testStepFunctions() {
    check("Limit(Floor(2*Sin(t)),t->Pi/2)", //
        "1");
    check("Limit(FractionalPart(-t^4),t->0)", //
        "0");
    check("Limit(IntegerPart(t^2),t->0)", //
        "0");
    check("Limit(HeavisideTheta(t^4),t->0)", //
        "1");
    check("Limit(HeavisideTheta(-t^2),t->0)", //
        "0");
    check("Limit(Cos(t)<3/2,t->Infinity)", //
        "True");
    check("Limit(Cos(t)>5,t->Infinity)", //
        "False");
    check("Limit(Cos(t)<1/2,t->Infinity)", //
        "Limit(Cos(t)<1/2,t->Infinity)");
  }

  @Test
  public void testTransforms() {
    check("InverseLaplaceTransform(1/(p+2*q),3,t)", //
        "DiracDelta(t)/(p+2*q)");
    check("PadeApproximant(Sin(b),{t,0,{2,1}})", //
        "Sin(b)");
    check("Together((5+b)^2,Modulus->3)", //
        "(2+b)^2");
    check("Curl(s^2*t,{s,t})", //
        "{-s^2,2*s*t}");
    check("FunctionContinuous(t+Infinity,t)", //
        "False");
    check("Area(RegularPolygon(2))", //
        "Undefined");
    check("Coefficient(b*t^2+3*u,4,u)", //
        "0");
    check("HypergeometricPFQ({2,5},{},1)", //
        "ComplexInfinity");
  }

  @Test
  public void testSimplifyRelationsWithFractions() {
    check("Simplify(t>2/7)", //
        "t>2/7");
    check("Simplify(t/3<=5/7)", //
        "t<=15/7");
    check("Simplify(7*t==3)", //
        "t==3/7");
    check("Simplify(t!=3/7)", //
        "t!=3/7");
    check("Simplify(t/4+s/6<1/3)", //
        "2*s+3*t<4");
  }

  @Test
  public void testEquationsInAbsWithMaxRoots() {
    check("Solve(Abs(t)^2-7*Abs(t)+12==0,t,MaxRoots->1)", //
        "{{t->-4}}");
    check("Solve(Abs(t)^2-7*Abs(t)+12==0,t,MaxRoots->3)", //
        "{{t->-4},{t->-3},{t->3}}");
    check("Solve(Abs(t)^2-7*Abs(t)+12==0,t,MaxRoots->Infinity)", //
        "{{t->-4},{t->-3},{t->3},{t->4}}");
  }

  @Test
  public void testOscillatingArguments() {
    // the argument tends to a jump, but changes its side again and again
    check("Limit(3*Sin(t)/t>0,t->Infinity)", //
        "Limit(Sin(t)/t>0,t->Infinity)");
    check("Limit(Floor(Cos(t)/t),t->Infinity)", //
        "Limit(Floor(Cos(t)/t),t->Infinity)");
    check("Limit(UnitStep(Cos(t)/t),t->Infinity)", //
        "Limit(UnitStep(Cos(t)/t),t->Infinity)");
    check("Limit((3+Cos(t))/t>0,t->Infinity)", //
        "True");
    check("Limit(Floor((Sin(t)-4)/t),t->Infinity)", //
        "-1");
    check("Limit(Floor(Cos(t))/t,t->Infinity)", //
        "0");
    check("Limit(Ceiling(1/Gamma(t)),t->Infinity)", //
        "1");
  }

  @Test
  public void testAllComplexDirections() {
    check("Limit(E^(-2/t^2),t->0,Direction->Complexes)", //
        "Indeterminate");
    check("Limit(Abs(t)^4/t^4,t->0,Direction->Complexes)", //
        "Indeterminate");
    check("Limit(Re(t)/t,t->0,Direction->Complexes)", //
        "Indeterminate");
    check("Limit(Sqrt(t),t->-4,Direction->Complexes)", //
        "Indeterminate");
    check("Limit(Sqrt(t),t->0,Direction->Complexes)", //
        "0");
    check("Limit(Sin(3*t)/t,t->0,Direction->Complexes)", //
        "3");
    check("Limit(Abs(t)+1,t->0,Direction->Complexes)", //
        "1");
    check("Limit(5/t^3,t->0,Direction->Complexes)", //
        "ComplexInfinity");
    check("Limit(1/Sqrt(t),t->0,Direction->Complexes)", //
        "ComplexInfinity");
  }

  @Test
  public void testUnequalComparesAllPairs() {
    check("Limit(Unequal(t,7,Sqrt(t^2)),t->2)", //
        "False");
    check("Limit(Unequal(t,7,t+2),t->2)", //
        "True");
  }
}
