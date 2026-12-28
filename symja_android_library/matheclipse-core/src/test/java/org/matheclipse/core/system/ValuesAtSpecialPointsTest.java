package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Values at zeros, principal branches, Gaussian factors and sectors which are moved. */
public class ValuesAtSpecialPointsTest extends ExprEvaluatorTestCase {

  @Test
  public void testHalfIntegerBesselAtZero() {
    check("{BesselJ(1/2,0),BesselI(1/2,0),BesselI(3/2,0)}", //
        "{0,0,0}");
    check("{BesselY(-1/2,0),BesselY(-3/2,0),BesselY(-7/2,0)}", //
        "{0,0,0}");
  }

  @Test
  public void testInverseOfExponential() {
    check("{InverseFunction(E^(3*#)-7&),InverseFunction(Exp(#)&)}", //
        "{Log(7+#1)/3&,Log(#1)&}");
  }

  @Test
  public void testSquareFreeGaussian() {
    // 2 is -I*(1+I)^2
    check("Map(SquareFreeQ(#,GaussianIntegers->True)&,{10,15,1,-3})", //
        "{False,True,True,True}");
    check("SquareFreeQ(10)", //
        "True");
  }

  @Test
  public void testTransformedSector() {
    check("TransformedRegion(Disk({1,0},2,{0,Pi/3}),TranslationTransform({2,5}))", //
        "Disk({3,5},2,{0,Pi/3})");
    check("TransformedRegion(Disk({0,0},2,{0,Pi/2}),RotationTransform(Pi/2))", //
        "Disk({0,0},2,{Pi/2,Pi})");
    check("TransformedRegion(Circle({0,0},1,{0,Pi/2}),ReflectionTransform({1,0}))", //
        "Circle({0,0},1,{Pi/2,Pi})");
  }

  @Test
  public void testSeriesAtSymbolicPoint() {
    check("Series(Exp(y-a),{y,a,2})", //
        "1+(-a+y)+(-a+y)^2/2+O(-a+y)^3");
  }

  @Test
  public void testTransformedAxisSolids() {
    check("TransformedRegion(Cone({{0,0,0},{0,0,3}},1),TranslationTransform({3,1,-2}))", //
        "Cone({{3,1,-2},{3,1,1}},1)");
    check("TransformedRegion(Cylinder({{0,0,0},{0,0,3}}),ScalingTransform({2,2,2}))", //
        "Cylinder({{0,0,0},{0,0,6}},2)");
    check("TransformedRegion(CapsuleShape({{0,0,0},{0,0,3}},2),RotationTransform(Pi/2,{1,0,0}))", //
        "CapsuleShape({{0,0,0},{0,-3,0}},2)");
    // no similarity
    check("Head(TransformedRegion(Cone({{0,0,0},{0,0,3}},1),ScalingTransform({1,2,1})))", //
        "TransformedRegion");
  }
}
