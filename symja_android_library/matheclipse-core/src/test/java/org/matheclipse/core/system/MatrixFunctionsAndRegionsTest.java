package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Functions of matrices without a basis of eigenvectors, combined regions, and smaller cases found
 * by the property tests 2901-3000.
 */
public class MatrixFunctionsAndRegionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testFunctionOfDefectiveMachineMatrix() {
    check("m={{5.0,1.0,0},{-1,3,0},{0,1,4}};MatrixLog(m)", //
        "{{1.63629,0.25,0.0},{-0.25,1.13629,0.0},{0.03125,0.28125,1.38629}}");
    check("Max(Abs(Flatten(MatrixLog(m)-N(MatrixLog(Rationalize(m))))))<10^-14", //
        "True");
    check("Max(Abs(Flatten(MatrixPower(MatrixPower(m,1/2),2)-m)))<10^-13", //
        "True");
    check("Max(Abs(Flatten(MatrixPower(m,0.3)-N(MatrixPower(Rationalize(m),3/10)))))<10^-14", //
        "True");
    check("Max(Abs(Flatten(MatrixFunction(Sin,m)-N(MatrixFunction(Sin,Rationalize(m))))))<10^-14", //
        "True");
  }

  @Test
  public void testFunctionOfNearlyDefectiveMachineMatrix() {
    // the eigenvalue 3 is found with 8 digits only
    check("d=MatrixLog(N({{1,1},{-1,-1}})/12+3*IdentityMatrix(2))"
        + "-({{1/36,1/36},{-1/36,-1/36}}+Log(3)*IdentityMatrix(2));Max(Abs(Flatten(d)))<10^-14", //
        "True");
  }

  @Test
  public void testFunctionNotDifferentiableAtEigenvalue() {
    check("Quiet(MatrixPower({{0.0,1.0},{0.0,0.0}},1/2))//Head", //
        "MatrixPower");
    check("Quiet(MatrixLog({{0.0,1.0},{0.0,0.0}}))//Head", //
        "MatrixLog");
  }

  @Test
  public void testLogarithmOf30DigitMatrix() {
    check("d=MatrixLog(N({{37/12,1/12},{-1/12,35/12}},30))"
        + "-({{1/36,1/36},{-1/36,-1/36}}+Log(3)*IdentityMatrix(2));Max(Abs(Flatten(d)))<10^-25", //
        "True");
  }

  @Test
  public void testSumOfLogarithmsWithHugeFactor() {
    check("Simplify(12345678901234567890123*Log(3)+2*Log(5))", //
        "12345678901234567890123*Log(3)+Log(25)");
    check("Simplify(4*Log(2)+Log(3))", //
        "Log(48)");
  }

  @Test
  public void testCoprimeQGaussianIntegersOption() {
    check("CoprimeQ(3,-7,GaussianIntegers->True)", //
        "True");
    check("CoprimeQ(5,2+I,GaussianIntegers->True)", //
        "False");
    check("CoprimeQ({4,9},15,GaussianIntegers->True)", //
        "{True,False}");
    check("Options(CoprimeQ)", //
        "{GaussianIntegers->False}");
  }

  @Test
  public void testLimitOfProductWithDecayingExponential() {
    check("Limit(x*(2+x^2/E^x)*Sin(3/x),x->Infinity)", //
        "6");
    check("Limit(x^2*(2+x/E^x)*(1-Cos(3/x)),x->Infinity)", //
        "9");
    check("Limit((2+x/E^x)*Sin(x),x->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testLimitOfQuotientWithHyperbolicSum() {
    check("Limit((x-x^2)/(x^2+5)/(Coth(x)+5/x),x->Infinity)", //
        "-1");
    check("Limit((5+x*Coth(x))/(3-x*Tanh(2*x)+x^3*E^x),x->-Infinity)", //
        "-1");
    // nothing algebraic is left of Tanh(x)-1
    check("Limit((x*Tanh(x)-x)*E^(2*x)/x,x->Infinity)", //
        "-2");
  }

  @Test
  public void testStringInsertCodePoints() {
    check("StringInsert(\"a\\|01f642bc\",\"XY\",3)==\"a\\|01f642XYbc\"", //
        "True");
    check("StringInsert(\"a\\|01f642bc\",\"XY\",{2,-1})==\"aXY\\|01f642bcXY\"", //
        "True");
    check("Head(Quiet(StringInsert(\"a\\|01f642bc\",\"XY\",6)))", //
        "StringInsert");
  }

  @Test
  public void testRegionMemberTriangleInSpace() {
    check("t=Triangle({{0,0,0},{2,0,1},{0,3,1}});RegionMember(t,{2/3,1,2/3})", //
        "True");
    check("RegionMember(t,{2/3,1,7/10})", //
        "False");
    check("RegionMember(t,{2,3,2})", //
        "False");
    check("RegionMember(Triangle({{0,0,0},{1,0,0},{0,1,0}}),{x,y,z})", //
        "x>=0&&y>=0&&x+y<=1&&z==0");
    check("p={{0.1,0.2,0.3},{1.3,0.7,0.1},{0.4,1.9,0.2}};"
        + "{RegionMember(Triangle(p),Total(p)/3),RegionMember(Triangle(p),Total(p)/3+{0,0,0.001})}", //
        "{True,False}");
    check("RegionMember(Simplex({{0,0,0,0},{1,1,0,0},{0,1,1,0}}),{1/2,1,1/2,0})", //
        "True");
  }

  @Test
  public void testBoundedRegionQOfCombinations() {
    check("RegionQ(RegionUnion(Disk(),Disk({3,0})))", //
        "True");
    check("BoundedRegionQ(RegionUnion(Disk(),Disk({3,0})))", //
        "True");
    check("h=HalfPlane({{0,0},{1,0}},{0,1});BoundedRegionQ(RegionIntersection(Disk(),h))", //
        "True");
    check("BoundedRegionQ(RegionUnion(Disk(),h))", //
        "False");
    check("BoundedRegionQ(RegionDifference(h,Disk()))", //
        "False");
  }

  @Test
  public void testRegionWithinCombinations() {
    check("u=RegionUnion(Disk(),Disk({1,0}));{RegionWithin(u,Disk()),RegionWithin(Disk({0,0},3),u),"
        + "RegionWithin(Disk(),u)}", //
        "{True,True,False}");
    check("s=RegionIntersection(Disk(),Disk({1,0}));"
        + "{RegionWithin(Disk(),s),RegionWithin(s,Disk({1/2,0},1/10)),RegionWithin(s,Disk())}", //
        "{True,True,False}");
    check("RegionWithin(Disk(),RegionDifference(Disk(),Disk({1,0})))", //
        "True");
  }

  @Test
  public void testBooleanMinimizeSingleOperator() {
    check("BooleanMinimize(a&&b||a&&!b||c,\"AND\")", //
        "!(!a&&!c)");
    check("BooleanMinimize(a&&b||a&&!b||c,\"OR\")", //
        "a||c");
  }

  @Test
  public void testBooleanMinimizeConjunctiveForm() {
    check("BooleanMinimize((a||b||c)&&(a||!b),\"CNF\")", //
        "(a||!b)&&(a||c)");
    check("BooleanMinimize((a||b)&&(a||!b),\"CNF\")", //
        "a");
    check("{BooleanMinimize(a||!a,\"CNF\"),BooleanMinimize(a&&!a,\"CNF\")}", //
        "{True,False}");
  }

  @Test
  public void testChebyshevTAtOne() {
    check("{ChebyshevT(n,1),ChebyshevT(3/2,1),ChebyshevT(7,1)}", //
        "{1,1,1}");
  }
}
