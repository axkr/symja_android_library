package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for the geometric constructions and region functions: Hyperplane, ConicHullRegion,
 * TransformedRegion, Midpoint, PerpendicularBisector, DihedralAngle, SolidAngle,
 * CircumscribedBall, RegionConvert, RegionDisjoint, ConvexPolygonQ, SimplePolygonQ,
 * ConnectedMeshComponents, TriangulateMesh, CoordinateTransform and TransformedField.
 */
public class GeometricRegionFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testSignedRegionDistanceMoreRegions() {
    check("{SignedRegionDistance(Interval({-1,2}),{5}),SignedRegionDistance(Interval({-1,2}),{0})}", //
        "{3,-1}");
    // a number isn't a point, and the point must have the dimension of the space
    check("SignedRegionDistance(Interval({-1,2}),5)", //
        "SignedRegionDistance(Interval({-1,2}),5)");
    check("SignedRegionDistance(Disk({0,0},1),5)", //
        "SignedRegionDistance(Disk({0,0},1),5)");
    check("RegionDistance(Disk({0,0},1),{1,2,3})", //
        "RegionDistance(Disk({0,0},1),{1,2,3})");
    check("SignedRegionDistance(Cone(),{2,0,0})", //
        "3/Sqrt(5)");
    check("{SignedRegionDistance(Cone(),{0,0,0}),SignedRegionDistance(Cone(),{0,0,3}),SignedRegionDistance(Cone(),{0,0,-2}),SignedRegionDistance(Cone(),{1.0,1.0,0.5})}", //
        "{-1/Sqrt(5),2,1,1.0413}");
    check("{SignedRegionDistance(Annulus(),{0.7,0}),SignedRegionDistance(Annulus({0,0},{1,2}),{3,4})}", //
        "{-0.2,3}");
    // negative on the side of the given direction
    check("{SignedRegionDistance(HalfPlane({{0,0},{1,0}},{0,1}),{2,3}),SignedRegionDistance(HalfPlane({{0,0},{1,0}},{0,1}),{2,-3})}", //
        "{-3,3}");
    check("{SignedRegionDistance(Cylinder(),{3,0,5}),SignedRegionDistance(Cylinder(),{0,0,0})}", //
        "{2*Sqrt(5),-1}");
    check("SignedRegionDistance(Parallelogram({0,0},{{2,0},{1,1}}),{5,0})", //
        "Sqrt(5)");
    check("SignedRegionDistance(RegularPolygon(4),{3,0})", //
        "3-1/Sqrt(2)");
    check("SignedRegionDistance(Simplex({{0,0},{1,0},{0,1}}),{2,2})", //
        "3/Sqrt(2)");
    check("SignedRegionDistance(Ellipsoid({0,0},{2,1}),{4,0})", //
        "2");
  }

  @Test
  public void testHyperplane() {
    check("Hyperplane({2,-1}, 3)", //
        "Hyperplane({2,-1},3)");
    check("Hyperplane({1,1})", //
        "Hyperplane({1,1},0)");
  }

  @Test
  public void testRegionMember() {
    check("RegionMember(Hyperplane({2,-1}, 3), {2,1})", //
        "True");
    check("RegionMember(Hyperplane({2,-1}, 3), {1,1})", //
        "False");
    check("RegionMember(Hyperplane({1,1,1,1}, 2), {1,1,0,0})", //
        "True");
    check("RegionMember(TransformedRegion(Disk({0,0},1), ShearingTransform(Pi/4,{1,0},{0,1})), {1,1})", //
        "True");
    check("RegionMember(TransformedRegion(Disk({0,0},1), ShearingTransform(Pi/4,{1,0},{0,1})), {2,0})", //
        "False");
    check("RegionMember(ConicHullRegion({{0,0}},{{1,0},{1,1}}), {3,1})", //
        "True");
    check("RegionMember(ConicHullRegion({{0,0}},{{1,0},{1,1}}), {1,2})", //
        "False");
    check("RegionMember(ConicHullRegion({{1,1}},{{0,1}}), {1,5})", //
        "True");
    check("RegionMember(ConicHullRegion({{0,0},{2,1},{1,3}}), {3,3})", //
        "True");
    check("RegionMember(ConicHullRegion({{0,0},{1,1}}), {3,3})", //
        "True");
    check("RegionMember(ConicHullRegion({{0,0},{1,1}}), {3,2})", //
        "False");
    check("RegionMember(ConicHullRegion({{0,0,0},{1,0,0},{0,1,0}}), {5,-7,0})", //
        "True");
    check("RegionMember(Hyperplane({1,2,2}, 3), {1,1,0})", //
        "True");
    check("RegionMember(Hyperplane({1,2,2}, 3), {1,1,1})", //
        "False");
    check("RegionMember(InfinitePlane({{0,0,0},{1,0,0},{0,1,0}}), {x,y,z})", //
        "z==0");
    check("RegionMember(InfinitePlane({0,0,0}, SparseArray({{1,0,0},{0,1,0}})), {1,2,0})", //
        "True");
  }

  @Test
  public void testRegionDistance() {
    check("RegionDistance(Hyperplane({3,4}, 10), {0,0})", //
        "2");
    check("RegionDistance(Hyperplane({0,0,2}, 4), {5,6,7})", //
        "5");
  }

  @Test
  public void testRegionDimensionOfEmptyRegion() {
    check("RegionDimension(EmptyRegion(3))", //
        "-Infinity");
    check("RegionDimension(RegionIntersection(Disk({0,0},1),Disk({9,0},2)))", //
        "-Infinity");
    check("RegionDimension(EmptyRegion(n))", //
        "RegionDimension(EmptyRegion(n))");
  }

  @Test
  public void testRegionDimension() {
    check("RegionDimension(Hyperplane({1,2,2}, {1,0,0}))", //
        "2");
    check("RegionDimension(ConicHullRegion({{0,0,0}},{{1,0,0},{0,1,0},{0,0,1}}))", //
        "3");
  }

  @Test
  public void testRegionMeasure() {
    // an ellipsoid given by a positive definite matrix
    check("RegionMeasure(Ellipsoid({1,2},{{2,1},{1,3}}))", //
        "Sqrt(5)*Pi");
    check("Area(Ellipsoid({1,2},{{2,1},{1,3}}))", //
        "Sqrt(5)*Pi");
    check("Volume(Ellipsoid({1,2,3},{{2,1,0},{1,3,0},{0,0,1}}))", //
        "4/3*Sqrt(5)*Pi");
    check("RegionMeasure(Ellipsoid({1,2,3},{{2,1,0},{1,3,0},{0,0,1}}))", //
        "4/3*Sqrt(5)*Pi");
    check("RegionMeasure(Hyperplane({1,1}, 0))", //
        "Infinity");
    check("RegionMeasure(TransformedRegion(Disk({0,0},1), ShearingTransform(Pi/4,{1,0},{0,1})))", //
        "Pi");
    check("RegionMeasure(TriangulateMesh(Polygon({{0,0},{3,0},{3,3},{2,3},{2,1},{0,1}})))", //
        "5");
    check("RegionMeasure(TriangulateMesh(Polygon({{0,0},{2,0},{2,2},{0,2}}), MaxCellMeasure -> {\"Length\" -> 0.6}))", //
        "4");
  }

  @Test
  public void testMidpoint() {
    check("Midpoint({{2,5},{8,-1}})", //
        "{5,2}");
    check("Midpoint(Line({{1,0,3},{4,2,-1}}))", //
        "{5/2,1,1}");
    check("Midpoint({{a,b},{c,d}})", //
        "{1/2*(a+c),1/2*(b+d)}");
  }

  @Test
  public void testPerpendicularBisector() {
    check("PerpendicularBisector({{1,1},{5,3}})", //
        "InfiniteLine({3,2},{2,-4})");
    check("PerpendicularBisector(Line({{-2,0},{0,4}}))", //
        "InfiniteLine({-1,2},{4,-2})");
    check("PerpendicularBisector({{0,0,0},{2,4,6}})", //
        "PerpendicularBisector({{0,0,0},{2,4,6}})");
    check("PerpendicularBisector({{1,2},{1,2}})", //
        "PerpendicularBisector({{1,2},{1,2}})");
  }

  @Test
  public void testDihedralAngle() {
    check("DihedralAngle({{0,0,0},{0,0,3}},{{2,0,0},{1,1,5}})", //
        "Pi/4");
    check("DihedralAngle({{1,0,0},{1,2,0}},{{0,0,1},{3,0,-1}})", //
        "ArcCos(-1/Sqrt(10))");
    check("DihedralAngle({{0,0,0},{1,1,1}},{{1,-1,0},{1,0,-1}})", //
        "Pi/3");
  }

  @Test
  public void testSolidAngle() {
    check("SolidAngle({0,0,0}, {{3,0,0},{0,2,0},{0,0,7}})", //
        "Pi/2");
    check("SolidAngle({2,2,2}, {{3,2,2},{2,3,2},{2,2,1}})", //
        "Pi/2");
    check("SolidAngle({0,0,0}, {{1,0,0},{0,1,0},{1,1,1}})", //
        "2*ArcTan(1/(2+Sqrt(3)))");
    check("SolidAngle({1,1}, {{3,1},{1,4}})", //
        "Pi/2");
    check("SolidAngle({0,0,0}, {{1,0,0},{0,1,0},{1,1,0}})", //
        "0");
  }

  @Test
  public void testN() {
    check("N(SolidAngle({0,0,0}, {{1,0,0},{0,1,0},{1,1,1}}))", //
        "0.523599");
  }

  @Test
  public void testCircumscribedBall() {
    check("CircumscribedBall({{0,0},{6,0},{0,8}})", //
        "Ball({3,4},5)");
    check("CircumscribedBall({{0,0},{10,0},{5,1}})", //
        "Ball({5,0},5)");
    check("CircumscribedBall({{1,1},{3,1}})", //
        "Ball({2,1},1)");
    check("CircumscribedBall({{2,3}})", //
        "Ball({2,3},0)");
    check("CircumscribedBall({{0,0,0},{2,0,0},{0,2,0},{0,0,2}})", //
        "Ball({2/3,2/3,2/3},2*Sqrt(2/3))");
    check("CircumscribedBall(Polygon({{0,0},{4,0},{4,2},{0,2}}))", //
        "Ball({2,1},Sqrt(5))");
    check("CircumscribedBall({{0.,0.},{3.,0.},{0.,4.}})", //
        "Ball({1.5,2.0},2.5)");
    check("CircumscribedBall({{x,0},{1,1}})", //
        "CircumscribedBall({{x,0},{1,1}})");
    check("CircumscribedBall(Tuples(Range(0,7),2))", //
        "Ball({7/2,7/2},7/Sqrt(2))");
    check("CircumscribedBall({{0,0},{1,0},{2,0},{3,0}})", //
        "Ball({3/2,0},3/2)");
  }

  @Test
  public void testRegionConvert() {
    check("RegionConvert(Rectangle({-1,0},{2,4}), \"Implicit\")", //
        "ImplicitRegion(-1<=x<=2&&0<=y<=4,{x,y})");
    check("RegionConvert(Disk({2,-1},5), \"Implicit\")", //
        "ImplicitRegion((2-x)^2+(1+y)^2<=25,{x,y})");
    check("RegionConvert(Disk({0,0},{3,2}), \"Implicit\")", //
        "ImplicitRegion(4*x^2+9*y^2<=36,{x,y})");
    check("RegionConvert(Ball({0,1,0},3), \"Implicit\")", //
        "ImplicitRegion(x^2+(1-y)^2+z^2<=9,{x,y,z})");
    check("RegionConvert(Cuboid({0,0,0},{1,2,3}), \"Implicit\")", //
        "ImplicitRegion(0<=x<=1&&0<=y<=2&&0<=z<=3,{x,y,z})");
    check("RegionConvert(Parallelogram({0,0},{{2,0},{1,1}}), \"Implicit\")", //
        "ImplicitRegion(0<=x-y<=2&&0<=y<=1,{x,y})");
    check("RegionConvert(Triangle({{0,0},{2,0},{0,2}}), \"Implicit\")", //
        "ImplicitRegion(x>=0&&y>=0&&x+y<=2,{x,y})");
    check("RegionConvert(ImplicitRegion(x^2<=y, {x,y}), \"Implicit\")", //
        "ImplicitRegion(x^2<=y,{x,y})");
    check("RegionConvert(Hyperplane({1,2}, 3), \"Implicit\")", //
        "ImplicitRegion(x+2*y==3,{x,y})");
    check("RegionConvert(Hyperplane({1,0,2}, {1,1,1}), \"Implicit\")", //
        "ImplicitRegion(x+2*z==3,{x,y,z})");
  }

  @Test
  public void testRegionDisjoint() {
    check("RegionDisjoint(Disk({0,0},1), Disk({5,0},2))", //
        "True");
    check("RegionDisjoint(Disk({0,0},2), Disk({3,0},1))", //
        "False");
    check("RegionDisjoint(Disk({0,0},1), Disk({1,1},1))", //
        "False");
    check("RegionDisjoint(Ball({0,0,0},1), Ball({0,0,3},1), Ball({4,0,0},1))", //
        "True");
    check("RegionDisjoint(Rectangle({0,0},{1,1}), Rectangle({1,1},{2,2}))", //
        "False");
    check("RegionDisjoint(Rectangle({0,0},{1,1}), Rectangle({1.5,0},{2,2}))", //
        "True");
    check("RegionDisjoint(Disk({0,0},1), Rectangle({1,1},{2,2}))", //
        "True");
    check("RegionDisjoint(Disk({0,0},2), Rectangle({1,1},{2,2}))", //
        "False");
    check("RegionDisjoint(Point({3,3}), Disk({0,0},1))", //
        "True");
    check("RegionDisjoint(Disk({0,0},1))[Disk({4,4},1)]", //
        "True(Disk({4,4},1))");
    check("RegionDisjoint(Disk())", //
        "True");
  }

  @Test
  public void testConvexPolygonQ() {
    check("ConvexPolygonQ(Polygon({{0,0},{3,0},{3,2},{0,2}}))", //
        "True");
    check("ConvexPolygonQ(Polygon({{0,0},{3,0},{1,1},{0,3}}))", //
        "False");
    check("ConvexPolygonQ(Polygon({{0,0},{0,2},{2,2},{2,0}}))", //
        "True");
    check("ConvexPolygonQ(Polygon({{0,0},{2,0},{0,2},{2,2}}))", //
        "False");
    check("ConvexPolygonQ(Polygon({{0,0},{1,0},{2,0},{1,1}}))", //
        "True");
    check("ConvexPolygonQ(Polygon({{1,0},{0.30901699437494745,0.9510565162951535},{-0.8090169943749473,0.5877852522924732},{-0.8090169943749476,-0.587785252292473},{0.30901699437494723,-0.9510565162951536}}))", //
        "True");
    check("ConvexPolygonQ(Polygon({{0,0,0},{1,0,1},{1,1,1},{0,1,0}}))", //
        "True");
    check("ConvexPolygonQ(Polygon({{0,0},{1,a},{0,1}}))", //
        "True");
    check("ConvexPolygonQ(Disk())", //
        "False");
    check("ConvexPolygonQ(Polygon({{0,0},{1,a},{0,1}}))", //
        "True");
  }

  @Test
  public void testSimplePolygonQ() {
    check("SimplePolygonQ(Polygon({{0,0},{4,0},{4,3},{2,1},{0,3}}))", //
        "True");
    check("SimplePolygonQ(Polygon({{0,0},{2,2},{2,0},{0,2}}))", //
        "False");
    check("SimplePolygonQ(Polygon({{0,0},{2,0},{2,2},{1,0},{0,2}}))", //
        "False");
    check("SimplePolygonQ(Polygon({{0,0},{2,0},{2,2},{0,0},{0,2}}))", //
        "False");
    check("SimplePolygonQ(Polygon({{0,0},{1,0},{2,0}}))", //
        "False");
    check("SimplePolygonQ(Polygon({{1,0},{0,1},{-1,0},{0,-1}}))", //
        "True");
    check("SimplePolygonQ(Polygon({{100000000.,0.},{100000005.,0.},{100000005.,10000.},{100000000.,10000.}}))", //
        "True");
    check("SimplePolygonQ(Polygon({{0,0},{1,0},{1,1},{0,1}},{{1,2,3,4}}))", //
        "True");
  }

  @Test
  public void testTransformedRegion() {
    // a general invertible map takes a ball to an ellipsoid with a matrix
    check("Flatten(List@@TransformedRegion(Disk({1,1},2), AffineTransform({{{1,2},{0,1}},{0,0}})))", //
        "{3,1,20,8,8,4}");
    check("RegionMember(Ellipsoid({1,2},{{2,1},{1,3}}), {{2,3},{3,2}})", //
        "{True,False}");
    check("RegionMember(Disk(), {{0,0},{x,y}})", //
        "{True,x^2+y^2<=1}");
    check("RegionBounds(Ellipsoid({1,2},{{2,1},{1,3}}))", //
        "{{1-Sqrt(2),1+Sqrt(2)},{2-Sqrt(3),2+Sqrt(3)}}");
    check("RegionBounds(Ellipsoid({0,0,1},{2,3,1}))", //
        "{{-2,2},{-3,3},{0,2}}");
    // the larger semi-axis first or last
    check("{Perimeter(Ellipsoid({0,0},{{4,0},{0,9}})), Perimeter(Ellipsoid({0,0},{{9,0},{0,4}}))}", //
        "{12*EllipticE(5/9),12*EllipticE(5/9)}");
    check("RegionMember(Ellipsoid({1,2},{{2,1},{1,3}}), {2,3})", //
        "True");
    check("RegionMember(Ellipsoid({1,2},{{2,1},{1,3}}), {3,2})", //
        "False");
    check("Area(TransformedRegion(Disk({1,1},{2,3}), AffineTransform({{{1,2},{0,1}},{0,0}})))", //
        "6*Pi");
    check("Flatten(List@@TransformedRegion(Ellipsoid({0,0,0},{1,2,3}), AffineTransform({{{1,1,0},{0,1,0},{0,0,1}},{0,0,0}})))", //
        "{0,0,0,5,4,0,4,4,0,0,0,9}");
    check("Volume(TransformedRegion(Ball({2,0,2},1), AffineTransform({{{0,-4,-7},{0,1,2},{1,5,9}},{-2,2,-2}})))", //
        "4/3*Pi");
    // a mesh: its coordinates are mapped, a reflection reverses the orientation of its cells
    check("Volume(TransformedRegion(BoundaryMeshRegion({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}, "
        + "Polygon({{1,3,2},{1,2,4},{1,4,3},{2,3,4}})), ScalingTransform({-2,2,2})))", //
        "4/3");
    check("RegionCentroid(TransformedRegion(BoundaryMeshRegion({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}, "
        + "Polygon({{1,3,2},{1,2,4},{1,4,3},{2,3,4}})), TranslationTransform({1,1,1})))", //
        "{5/4,5/4,5/4}");
    check("TransformedRegion(Disk({1,1},2), TranslationTransform({3,-1}))", //
        "Disk({4,0},2)");
    check("TransformedRegion(Disk({0,0},1), ScalingTransform({3,2}))", //
        "Disk({0,0},{3,2})");
    check("TransformedRegion(Ball({0,0,0},2), ScalingTransform({1,2,3}))", //
        "Ellipsoid({0,0,0},{2,4,6})");
    check("TransformedRegion(Disk({1,0},1), RotationTransform(Pi/2))", //
        "Disk({0,1},1)");
    check("TransformedRegion(Rectangle({0,0},{2,1}), ScalingTransform({2,3}))", //
        "Rectangle({0,0},{4,3})");
    check("TransformedRegion(Rectangle({0,0},{2,1}), RotationTransform(Pi/2))", //
        "Rectangle({-1,0},{0,2})");
    check("TransformedRegion(Triangle({{0,0},{1,0},{0,1}}), AffineTransform({{{1,2},{0,1}},{1,1}}))", //
        "Triangle({{1,1},{2,1},{3,2}})");
    check("TransformedRegion(Polygon({{0,0},{2,0},{1,3}}), ReflectionTransform({1,0}))", //
        "Polygon({{0,0},{-2,0},{-1,3}})");
    check("TransformedRegion(HalfSpace({1,0}, 2), TranslationTransform({3,0}))", //
        "HalfSpace({1,0},{5,0})");
    check("TransformedRegion(TransformedRegion(Point({1,2}), TranslationTransform({1,1})), ScalingTransform({2,2}))", //
        "Point({4,6})");
    check("Flatten(List@@TransformedRegion(Disk({0,0},1), ShearingTransform(Pi/4,{1,0},{0,1})))", //
        "{0,0,2,1,1,1}");
    check("TransformedRegion(Disk(), f)", //
        "TransformedRegion(Disk({0,0}),f)");
    check("TransformedRegion(TransformedRegion(Point({1,2,3}), TranslationTransform({1,1,1})), ScalingTransform({2,2}))", //
        "TransformedRegion(Point({2,3,4}),TransformationFunction({{2,0,0},{0,2,0},{0,0,1}}))");
  }

  @Test
  public void testConicHullRegion() {
    check("ConicHullRegion({{0,0}},{{1,0},{1,1}})", //
        "ConicHullRegion({{0,0}},{{1,0},{1,1}})");
    check("ConicHullRegion({{0,0},{2,1},{1,3}})", //
        "FullRegion(2)");
    check("ConicHullRegion({{0,0},{a,0},{0,b}})", //
        "ConicHullRegion({{0,0},{a,0},{0,b}})");
  }

  @Test
  public void testConnectedMeshComponents() {
    check("ConnectedMeshComponents(MeshRegion({{0,0},{1,0},{0,1},{5,5},{6,5},{5,6}}, {Polygon({1,2,3}), Polygon({4,5,6})}))", //
        "{MeshRegion({{0,0},{1,0},{0,1}},{Polygon({1,2,3})}),MeshRegion({{5,5},{6,5},{5,6}},{Polygon({\n1,2,3})})}");
    check("ConnectedMeshComponents(MeshRegion({{0,0},{1,0},{2,0},{7,7},{8,8}}, {Line({{1,2},{2,3}}), Line({4,5})}))", //
        "{MeshRegion({{0,0},{1,0},{2,0}},{Line({{1,2},{2,3}})}),MeshRegion({{7,7},{8,8}},{Line({\n1,2})})}");
    check("ConnectedMeshComponents(MeshRegion({{0,0},{1,0},{0,1},{1,1}}, {Polygon({{1,2,3},{2,4,3}})}))", //
        "{MeshRegion({{0,0},{1,0},{0,1},{1,1}},{Polygon({{1,2,3},{2,4,3}})})}");
    check("ConnectedMeshComponents(BoundaryMeshRegion({{0,0},{1,0},{1,1},{0,1},{3,0},{4,0},{4,1}}, {Line({1,2,3,4,1}), Line({5,6,7,5})}))", //
        "{BoundaryMeshRegion({{0,0},{1,0},{1,1},{0,1}},Line({1,2,3,4,1})),BoundaryMeshRegion({{\n3,0},{4,0},{4,1}},Line({1,2,3,1}))}");
    check("ConnectedMeshComponents(BoundaryMeshRegion({{0,0},{4,0},{4,4},{0,4},{1,1},{2,1},{2,2},{1,2}}, {Line({1,2,3,4,1}), Line({5,8,7,6,5})}))", //
        "{BoundaryMeshRegion({{0,0},{4,0},{4,4},{0,4},{1,1},{1,2},{2,2},{2,1}},{Line({1,2,\n3,4,1}),Line({5,6,7,8,5})})}");
  }

  @Test
  public void testLength() {
    check("Length(ConnectedMeshComponents(BoundaryMeshRegion({{0,0},{4,0},{4,4},{0,4},{1,1},{2,1},{2,2},{1,2}}, {Line({1,2,3,4,1}), Line({5,8,7,6,5})})))", //
        "1");
  }

  @Test
  public void testTriangulateMesh() {
    check("TriangulateMesh(Polygon({{0,0},{3,0},{3,3},{2,3},{2,1},{0,1}}))", //
        "MeshRegion({{0,0},{3,0},{3,3},{2,3},{2,1},{0,1}},{Polygon({{6,1,2},{2,3,4},{2,4,\n5},{2,5,6}})})");
    check("TriangulateMesh(BoundaryMeshRegion({{0,0},{2,0},{2,2},{0,2}}, Line({1,2,3,4,1})))", //
        "MeshRegion({{0,0},{2,0},{2,2},{0,2}},{Polygon({{4,1,2},{2,3,4}})})");
    check("TriangulateMesh(Polygon({{0,0},{0,2},{2,2},{2,0}}))", //
        "MeshRegion({{0,0},{0,2},{2,2},{2,0}},{Polygon({{1,4,3},{3,2,1}})})");
    check("TriangulateMesh(Polygon({{0,0},{2,0},{2,2},{0,2}}), MaxCellMeasure -> 1)", //
        "MeshRegion({{0,0},{2,0},{2,2},{0,2},{0,1},{1,0},{1,1},{2,1},{1,2}},{Polygon({{4,\n5,7},{5,1,6},{7,6,2},{5,6,7},{2,8,7},{8,3,9},{7,9,4},{8,9,7}})})");
    check("TriangulateMesh(MeshRegion({{0,0},{2,0},{2,2},{0,2},{3,0},{3,1}}, {Polygon({1,2,3,4}), Polygon({2,5,6})}))", //
        "MeshRegion({{0,0},{2,0},{2,2},{0,2},{3,0},{3,1}},{Polygon({{4,1,2},{2,3,4},{2,5,\n6}})})");
    check("TriangulateMesh(Polygon({{10^20,0},{10^20+1,0},{10^20+1,1},{10^20,1}}))", //
        "MeshRegion({{100000000000000000000,0},{100000000000000000001,0},{\n100000000000000000001,1},{100000000000000000000,1}},{Polygon({{4,1,2},{2,3,4}})})");
  }

  @Test
  public void testMeshCellCount() {
    check("MeshCellCount(TriangulateMesh(Polygon({{0,0},{2,0},{2,2},{0,2}}), MaxCellMeasure -> 0.1), 2)", //
        "128");
  }

  @Test
  public void testCoordinateTransform() {
    check("CoordinateTransform(\"Polar\" -> \"Cartesian\", {2, Pi/3})", //
        "{1,Sqrt(3)}");
    check("CoordinateTransform(\"Cartesian\" -> \"Polar\", {u, v})", //
        "{Sqrt(u^2+v^2),ArcTan(u,v)}");
    check("CoordinateTransform(\"Cartesian\" -> \"Spherical\", {1, 1, Sqrt(2)})", //
        "{2,Pi/4,Pi/4}");
    check("CoordinateTransform(\"Cylindrical\" -> \"Cartesian\", {{1, 0, 2}, {2, Pi/2, -1}})", //
        "{{1,0,2},{0,2,-1}}");
    check("CoordinateTransform(\"Spherical\" -> \"Cylindrical\", {r, t, p})", //
        "{r*Sin(t),p,r*Cos(t)}");
    check("CoordinateTransform(\"Polar\" -> \"Polar\", {1, 2})", //
        "{1,2}");
    check("CoordinateTransform(\"Cylindrical\" -> \"Spherical\", {1, p, 1})", //
        "{Sqrt(2),Pi/4,p}");
  }

  @Test
  public void testTransformedField() {
    check("TransformedField(\"Polar\" -> \"Cartesian\", r^3*Cos(t), {r, t} -> {x, y})", //
        "x*(x^2+y^2)");
    check("TransformedField(\"Cartesian\" -> \"Polar\", x^2 - y^2, {x, y} -> {r, t})", //
        "r^2*Cos(2*t)");
    check("TransformedField(\"Spherical\" -> \"Cartesian\", r^2, {r, t, p} -> {x, y, z})", //
        "x^2+y^2+z^2");
    check("TransformedField(\"Cartesian\" -> \"Polar\", {x, y}, {x, y} -> {r, t})", //
        "{r,0}");
    check("TransformedField(\"Polar\" -> \"Cartesian\", {1, 0}, {r, t} -> {x, y})", //
        "{x/Sqrt(x^2+y^2),y/Sqrt(x^2+y^2)}");
    check("TransformedField(\"Cartesian\" -> \"Cylindrical\", {-y, x, z}, {x, y, z} -> {r, t, h})", //
        "{0,r,h}");
    check("TransformedField(\"Spherical\" -> \"Cartesian\", {r, 0, 0}, {r, t, p} -> {x, y, z})", //
        "{x,y,z}");
  }

  @Test
  public void testMomentOfInertia() {
    // about the centroid
    check("MomentOfInertia(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}))", //
        "{{1/80,1/480,1/480},{1/480,1/80,1/480},{1/480,1/480,1/80}}");
    // the same solid as a boundary mesh, with the cells oriented either way
    check("MomentOfInertia(BoundaryMeshRegion({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}, "
        + "Polygon({{1,3,2},{1,2,4},{1,4,3},{2,3,4}})))", //
        "{{1/80,1/480,1/480},{1/480,1/80,1/480},{1/480,1/480,1/80}}");
    check("MomentOfInertia(BoundaryMeshRegion({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}, "
        + "Polygon({{1,2,3},{1,4,2},{1,3,4},{2,4,3}})))", //
        "{{1/80,1/480,1/480},{1/480,1/80,1/480},{1/480,1/480,1/80}}");
    check("MomentOfInertia(BoundaryMeshRegion({{0,0},{1,0},{0,1}}, Line({{1,2},{2,3},{3,1}})))", //
        "{{1/36,1/72},{1/72,1/36}}");
    check("MomentOfInertia(Triangle({{0,0},{1,0},{0,1}}))", //
        "{{1/36,1/72},{1/72,1/36}}");
  }

  @Test
  public void testEllipsoidArguments() {
    // a matrix which isn't symmetric and positive definite describes no ellipsoid
    check("Area(Ellipsoid({0,0},{{1,2},{2,1}}))", //
        "Area(Ellipsoid({0,0},{{1,2},{2,1}}))");
    check("Perimeter(Ellipsoid({0,0},{{1,2},{2,1}}))", //
        "Perimeter(Ellipsoid({0,0},{{1,2},{2,1}}))");
    check("RegionMember(Ellipsoid({0,0},{{-1,0},{0,-1}}),{5,5})", //
        "RegionMember(Ellipsoid({0,0},{{-1,0},{0,-1}}),{5,5})");
    check("RegionMeasure(Ellipsoid({0,0},{{2,1},{0,2}}))", //
        "RegionMeasure(Ellipsoid({0,0},{{2,1},{0,2}}))");
    check("RegionBounds(Ellipsoid({0,0},{{1,2},{2,1}}))", //
        "RegionBounds(Ellipsoid({0,0},{{1,2},{2,1}}))");
    check("Area(Ellipsoid({0,0},{{a,b},{b,c}}))", //
        "Sqrt(-b^2+a*c)*Pi");
    // sparse arrays
    check("{RegionMember(Ellipsoid({1,2},SparseArray({3,4})),{1,1}), Perimeter(Ellipsoid({1,2},SparseArray({3,4})))}", //
        "{True,16*EllipticE(7/16)}");
    check("Volume(Ellipsoid({0,0,0},{1,2}))", //
        "Undefined");
    // symbolic radii keep their simple measure
    check("shear=ShearingTransform(Pi/4,{1,0},{0,1}); {RegionMeasure(TransformedRegion(Disk({0,0},r),shear)), RegionMeasure(TransformedRegion(Disk({0,0},{a,b}),shear))}", //
        "{Pi*r^2,a*b*Pi}");
    check("RegionMeasure(TransformedRegion(Ellipsoid({0,0,0},{a,b,c}),ShearingTransform(Pi/4,{1,0,0},{0,1,0})))", //
        "4/3*a*b*c*Pi");
    // a reflection reverses the orientation of a solid cell
    check("Last(TransformedRegion(MeshRegion({{0,0,0},{1,0,0},{0,1,0},{0,0,1}},Tetrahedron({1,2,3,4})),ReflectionTransform({1,0,0})))", //
        "Tetrahedron({1,3,2,4})");
  }

  @Test
  public void testRegionDistanceInside() {
    // a triangle is a filled region
    check("RegionDistance(Triangle({{0,0},{3,0},{0,3}}),{1,1})", //
        "0");
    check("RegionDistance(Triangle({{0,0,0},{3,0,0},{0,3,0}}),{1,1,5})", //
        "5");
    check("RegionDistance(Triangle({{0,0},{3,0},{0,3}}),{x,y})", //
        "RegionDistance(Triangle({{0,0},{3,0},{0,3}}),{x,y})");
    check("RegionDistance(Polygon({{0,0,0},{3,0,0},{3,3,0},{0,3,0}}),{1,1,5})", //
        "5");
    check("RegionDistance(Polygon({{0,0,0},{3,0,0},{3,3,0},{0,3,0}}),{5,1,0})", //
        "2");
    check("{SignedRegionDistance(Polygon({{0,0},{4,0},{4,1},{0,1}}),{2,5}),SignedRegionDistance(Polygon({{0,0},{4,0},{4,1},{0,1}}),{2,1/2})}", //
        "{4,-1/2}");
  }

  @Test
  public void testRegionDistanceSector() {
    check("{RegionNearest(Disk({0,0},3,{0,Pi/2}),{-5,0}),RegionNearest(Disk({0,0},3,{0,Pi/2}),{-5,1})}", //
        "{{0,0},{0,1}}");
    check("RegionDistance(Disk({0,0},3,{0,Pi/2}),{3,4})", //
        "2");
    check("{RegionDistance(Circle({0,0},3,{0,Pi/2}),{-1,1}),RegionDistance(Circle({0,0},3,{0,3*Pi/2}),{1,-1})}", //
        "{Sqrt(5),Sqrt(5)}");
    check("RegionDistance(Disk({0,0},{3,1}),{5,0})", //
        "2");
    check("RegionDistance(Disk({0,0},{3,1}),{1,0})", //
        "0");
    check("RegionDistance(RegionUnion(Disk(),Disk({5,0},1)),{3,0})", //
        "1");
  }

  @Test
  public void testRegionDisjointPairs() {
    check("RegionDisjoint(Disk(),Disk())", //
        "False");
    check("RegionDisjoint(Line({{0,0},{2,2}}),Line({{0,2},{2,0}}))", //
        "False");
    // a circle has no interior
    check("{RegionDisjoint(Circle(),Disk({0,0},1/2)),RegionDisjoint(Circle(),Circle({1,0},2)),RegionDisjoint(Circle(),Circle({1/2,0},2))}", //
        "{True,False,True}");
    check("RegionDisjoint(Circle({0,0},3),Polygon({{0,0},{1,0},{0,1}}))", //
        "True");
    check("{RegionDisjoint(Sphere({0,0,0},3),Cuboid({0,0,0},{1,1,1})),RegionDisjoint(Sphere({0,0,0},3),Cuboid({0,0,0},{3,1,1}))}", //
        "{True,False}");
    // one polygon inside of the other
    check("RegionDisjoint(Polygon({{0,0},{9,0},{9,9},{0,9}}),Triangle({{1,1},{2,1},{1,2}}))", //
        "False");
    check("RegionDisjoint(Polygon({{0,0},{9,0},{9,9},{0,9}}),Triangle({{11,1},{12,1},{11,2}}))", //
        "True");
    check("RegionDisjoint(Triangle({{0,0},{3,0},{0,3}}),Disk({1,1},1/10))", //
        "False");
    check("{RegionDisjoint(RegionUnion(Disk(),Disk({5,0},1)),Disk({2,0},1/2)),RegionDisjoint(RegionUnion(Disk(),Disk({5,0},1)),Disk({3,0},1))}", //
        "{True,False}");
    check("RegionDisjoint(Point({{0,0},{5,5}}),Disk({3,0},1))", //
        "True");
    check("{RegionDisjoint(Disk({0,0},a),Disk({0,0},b)),RegionDisjoint(Disk({0,0},a),Disk({3,0},b)),RegionDisjoint(Disk({0,0},a),Triangle())}", //
        "{False,9>(a+b)^2,False}");
  }

  @Test
  public void testRegionEqualCombinations() {
    check("RegionEqual(RegionUnion(Disk({0,0},1),Disk({1,0},1)),RegionUnion(Disk({1,0},1),Disk({0,0},1)))", //
        "True");
    check("RegionEqual(RegionUnion(Disk({0,0},1),Disk({1,0},1)),RegionUnion(Disk({1,0},1),Disk({0,0},2)))", //
        "False");
    check("RegionEqual(RegionIntersection(Disk({0,0},1),Disk({1,0},1)),Disk())", //
        "False");
    check("RegionEqual(EmptyRegion(2),EmptyRegion(2))", //
        "True");
    check("{RegionEqual(Cuboid({0,0,0},{1,1,1}),Cuboid()),RegionEqual(Cuboid({0,0,0},{1,1,1}),Cuboid({0,0,0},{1,1,2}))}", //
        "{True,False}");
    check("RegionEqual(Cuboid({0,0},{1,2}),Rectangle({0,0},{1,2}))", //
        "True");
    // the same form, even if it is degenerate
    check("RegionEqual(Rectangle({2,-1},{7,-1}),Rectangle({2,-1},{7,-1}))", //
        "True");
    // the radius 1 is the radius 1.0
    check("RegionEqual(Disk({0,0},1),Disk({0,0},1.0))", //
        "True");
    check("{RegionEqual(Disk({0,0},a),Disk({0,0},a)),RegionEqual(Disk({0,0},a),Disk({0,0},b))}", //
        "{True,a==b}");
  }

  @Test
  public void testEllipseDistance() {
    check("RegionDistance(Disk({0,0},{3,1}),{1,2})", //
        "Sqrt((1+9/(-9+Root(-252-90*#1+105*#1^2-20*#1^3+#1^4&,1,0)))^2+(2+2/(-1+Root(-252-\n90*#1+105*#1^2-20*#1^3+#1^4&,1,0)))^2)");
    check("{RegionDistance(Disk({0,0},{3,1}),{1.0,2.0}),N(RegionDistance(Disk({0,0},{3,1}),{1,2}))}", //
        "{1.05079,1.05079}");
    check("{SignedRegionDistance(Disk({0,0},{3,1}),{0,0}),SignedRegionDistance(Disk({0,0},{3,1}),{1.0,0.5})}", //
        "{-1,-0.439579}");
    // two nearest points, the upper one is given
    check("RegionNearest(Circle({0,0},{3,1}),{1,0})", //
        "{9/8,Sqrt(55)/8}");
    check("RegionDistance(Disk({0,0},{a,b}),{1,6})", //
        "RegionDistance(Disk({0,0},{a,b}),{1,6})");
  }

  @Test
  public void testRegionDistanceSpecial() {
    check("{RegionNearest(Circle(),{0,0}),RegionDistance(EmptyRegion(2),{1,2})}", //
        "{{1,0},Infinity}");
    // the nearest point of one disk belongs to the other one
    check("RegionDistance(RegionIntersection(Disk(),Disk({1,0},1)),{3,0})", //
        "2");
    check("RegionNearest(RegionUnion(Disk(),Disk({5,0},1)),{3,0})", //
        "{4,0}");
    check("{SignedRegionDistance(Disk({0,0},3,{0,Pi/2}),{1,1}),SignedRegionDistance(Disk({0,0},3,{0,Pi/2}),{-1,1})}", //
        "{-1,1}");
    // regions without inner points
    check("{SignedRegionDistance(Circle(),{0,0}),SignedRegionDistance(Triangle({{0,0,0},{3,0,0},{0,3,0}}),{1,1,5})}", //
        "{1,5}");
  }

  @Test
  public void testRegionsTouch() {
    check("RegionIntersection(Rectangle({0,0},{1,1}),Rectangle({1,0},{2,1}))", //
        "Line({{1,0},{1,1}})");
    check("RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,0,0},{2,1,1}))", //
        "Parallelepiped({1,0,0},{{0,1,0},{0,0,1}})");
    check("RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,1,1},{2,2,2}))", //
        "Point({1,1,1})");
    check("{RegionIntersection(Disk(),Disk({2,0},1)),RegionIntersection(Disk(),Disk({1,1},1/3))}", //
        "{Point({1,0}),EmptyRegion(2)}");
    check("Area(RegionUnion(Rectangle({0,0},{1,1}),Rectangle({1,0},{2,1})))", //
        "2");
    // a face in space
    check("RegionMember(Parallelepiped({1,0,0},{{0,1,0},{0,0,1}}),#)&/@{{1,1/2,1/2},{2,1/2,1/2},{1,3/2,1/2}}", //
        "{True,False,False}");
    check("{RegionMeasure(Parallelepiped({1,0,0},{{0,2,0},{0,0,3}})),RegionBounds(Parallelepiped({1,0,0},{{0,2,0},{0,-1,3}}))}", //
        "{6,{{1,1},{-1,2},{0,3}}}");
  }

  @Test
  public void testRegionsInside() {
    check("{RegionUnion(Disk({0,0},2),Disk()),RegionIntersection(Rectangle({0,0},{5,5}),Triangle({{1,1},{2,1},{1,2}}))}", //
        "{Disk({0,0},2),Triangle({{1,1},{2,1},{1,2}})}");
    check("{RegionEqual(RegionUnion(Disk(),Disk({0,0},1/2)),Disk()),RegionEqual(FullRegion(2),Disk())}", //
        "{True,False}");
    check("RegionDisjoint(Disk(),Ball({0,0,0},1))", //
        "True");
    check("RegionDisjoint(Point({x,0}),Disk({3,0},1))", //
        "(3-x)^2>1");
    // neither a sector nor a polyline is convex
    check("RegionWithin(Disk({0,0},1,{0,Pi}),Disk({0,0},1/2))", //
        "RegionWithin(Disk({0,0},1,{0,Pi}),Disk({0,0},1/2))");
    check("RegionWithin(Line({{0,0},{1,1},{2,0}}),Line({{0,0},{2,0}}))", //
        "RegionWithin(Line({{0,0},{1,1},{2,0}}),Line({{0,0},{2,0}}))");
    check("{Area(Triangle({{0,0},{1,1},{2,2}})),CollinearPoints({{0,0},{1,1},{2,a}}),CollinearPoints({{0,0},{2,4},{1,a}})}", //
        "{Undefined,a==2,a==2}");
  }

  @Test
  public void testAbsorbPointSet() {
    check("RegionIntersection(Point({{0,0},{2,0}}),Line({{0,0},{2,0}}))", //
        "Point({{0,0},{2,0}})");
    check("RegionIntersection(Point({{0,0},{1,0},{0,1}}),Triangle())", //
        "Point({{0,0},{1,0},{0,1}})");
    check("RegionWithin(Point({{0,0},{2,0}}),Line({{0,0},{3,0}}))", //
        "False");
  }

  @Test
  public void testRegionEqualSector() {
    check("RegionEqual(RegionUnion(Disk({0,0},1,{0,Pi}),Disk({5,0},1)),RegionUnion(Disk({0,0},1,{0,Pi}),Disk({5,0},1)))", //
        "True");
    check("RegionEqual(RegionUnion(Disk({0,0},1,{0,Pi}),Disk({5,0},1)),RegionUnion(Disk({0,0},1,{Pi,2*Pi}),Disk({5,0},1)))", //
        "False");
    check("RegionEqual(Disk({0,0},1,{0,Pi}),Disk())", //
        "False");
    check("RegionEqual(Disk({0,0},1,{0,Pi}),Disk({0,0},1,{2*Pi,3*Pi}))", //
        "True");
    check("RegionEqual(Circle({0,0},1,{0,Pi}),Line({{0,0},{1,1}}))", //
        "False");
    check("RegionEqual(Disk({0,0},1,{0,2*Pi}),Disk())", //
        "True");
  }

  @Test
  public void testRegionEqualShapesWithSymbols() {
    check("RegionEqual(Circle(),Disk({0,0},a))", //
        "False");
    check("RegionEqual(Disk(),Rectangle({0,0},{a,1}))", //
        "False");
    check("RegionEqual(Sphere(),Ball({0,0,0},a))", //
        "False");
    check("RegionEqual(Disk({0,0},a),Disk({0,0},b))", //
        "a==b");
  }

  @Test
  public void testRegionEqualOneDimensional() {
    check("RegionEqual(Cuboid({0},{1}),Interval({0,1}))", //
        "True");
    check("RegionEqual(Cuboid({0},{1}),Line({{1},{0}}))", //
        "True");
    check("RegionEqual(Ball({0},1),Interval({-1,1}))", //
        "True");
    check("RegionEqual(Cuboid({0},{1}),Interval({0,2}))", //
        "False");
  }

  @Test
  public void testRegionBoundsOfUnion() {
    check("RegionBounds(RegionUnion(Disk({0,0},1),Rectangle({2,2},{3,4})))", //
        "{{-1,3},{-1,4}}");
    check("RegionBounds(RegionUnion(Ball({0,0,0},1),Cuboid({2,2,2}),Point({-3,0,0})))", //
        "{{-3,3},{-1,3},{-1,3}}");
    check("RegionBounds(RegionIntersection(Disk({0,0},1),Disk({1,0},1)))", //
        "RegionBounds(BooleanRegion(#1&&#2&,{Disk({0,0},1),Disk({1,0},1)}))");
  }

  @Test
  public void testRegionNearestOfEllipsoid() {
    check("RegionNearest(Ellipsoid({-3,3},{4,2}),{9,3})", //
        "{1,3}");
    check("RegionDistance(Ellipsoid({-3,3},{4,2}),{9,3})", //
        "8");
    check("RegionNearest(Ellipsoid({-3,3},{4,2}),{9.0,7.0})-RegionNearest(Disk({-3,3},{4,2}),"
        + "{9.0,7.0})", //
        "{0.0,0.0}");
    check("RegionNearest(Ellipsoid({1,2,3},{2,2,2}),{9,2,3})", //
        "{3,2,3}");
    check("RegionNearest(Ellipsoid({1,2,3},{4,2,1}),{2,2,3})", //
        "{2,2,3}");
    check("RegionNearest(Ellipsoid({1,2,3},{4,2,1}),{9.0,2.0,3.0})", //
        "{5.0,2.0,3.0}");
    // the point lies on the surface, and the way to it is orthogonal to the surface
    check("With({q=RegionNearest(Ellipsoid({1,2,3},{4,2,1}),{9.0,7.0,2.0})},"
        + "With({v=(q-{1,2,3})/{16,4,1}},{Abs(v.(q-{1,2,3})-1)<10^-12,"
        + "Norm(Cross(v,{9.0,7.0,2.0}-q))<10^-12}))", //
        "{True,True}");
    check("RegionNearest(Ellipsoid({1,2,3},{4,2,1}),{9,2,3})", //
        "RegionNearest(Ellipsoid({1,2,3},{4,2,1}),{9,2,3})");
  }

  @Test
  public void testRegionNearestSymbolicRadius() {
    check("RegionNearest(Disk({0,0},a),{0,0})", //
        "{0,0}");
    check("RegionNearest(Ball({1,2,3},r),{1,2,3})", //
        "{1,2,3}");
    check("RegionNearest(Circle({0,0},a),{0,0})", //
        "{a,0}");
  }

  @Test
  public void testFlatParallelepipedMember() {
    check("RegionMember(Parallelepiped({0,0,0},{{1,0,1},{0,1,1}}),{0.7,0.1,0.8})", //
        "True");
    check("RegionMember(Parallelepiped({0,0,0},{{1,0,1},{0,1,1}}),{0.7,0.1,0.8001})", //
        "False");
    check("RegionMember(Parallelepiped({0,0,0},{{1,0,1},{0,1,1}}),{1.1,0.1,1.2})", //
        "False");
    check("RegionMember(Parallelepiped({0,0,0},{{1,0,0},{2,0,0}}),{3,0,0})===False", //
        "False");
  }

  @Test
  public void testFlatParallelepipedIntegral() {
    check("NIntegrate(1,Element({x,y,z},Parallelogram({0,0,0},{{1,0,1},{0,1,1}})))", //
        "1.73205");
    check("NIntegrate(x+y,Element({x,y,z},Parallelogram({0,0,0},{{1,0,0},{0,1,0}})))", //
        "1.0");
    check("NIntegrate(1,Element({x,y},Parallelepiped({0,0},{{1,1}})))", //
        "1.41421");
  }

  @Test
  public void testCommonFaceOfBoxes() {
    check("RegionDistance(RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,0,0},{2,1,1})),{3,0,0})", //
        "2");
    check("RegionNearest(RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,0,0},{2,1,1})),{3,0,0})", //
        "{1,0,0}");
    check("RegionIntersection(RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,0,0},{2,1,1})),Cuboid({0,0,0},{2,1/2,1}))", //
        "Parallelepiped({1,0,0},{{0,1/2,0},{0,0,1}})");
    check("RegionWithin(Cuboid({0,0,0},{1,1,1}),RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,0,0},{2,1,1})))", //
        "True");
    check("RegionWithin(RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,0,0},{2,1,1})),Cuboid({0,0,0},{1,1,1}))", //
        "False");
    check("RegionDisjoint(RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,0,0},{2,1,1})),Ball({3,0,0},1))", //
        "True");
    check("RegionDisjoint(RegionIntersection(Cuboid({0,0,0},{1,1,1}),Cuboid({1,0,0},{2,1,1})),Ball({3,0,0},2))", //
        "False");
    check("RegionIntersection(Line({{1,0},{1,1}}),Rectangle({0,1/2},{3,3}))", //
        "Line({{1,1/2},{1,1}})");
    check("RegionIntersection(Line({{1,0},{1,1}}),Rectangle({1,1},{3,3}))", //
        "Point({1,1})");
  }

  @Test
  public void testRegionWithinSector() {
    check("RegionWithin(Disk({0,0},1,{0,Pi}),Triangle({{5,5},{6,6},{6,5}}))", //
        "False");
    check("RegionWithin(Disk({0,0},1,{0,Pi}),Disk({5,5},1))", //
        "False");
    check("RegionWithin(Disk({0,0},1,{0,Pi}),Disk({0,0},1/2))===True", //
        "False");
    check("RegionWithin(Line({{0,0},{1,0},{2,0}}),Line({{0,0},{5,5}}))", //
        "False");
  }

  @Test
  public void testFlatTriangle() {
    check("Area(Triangle({{0,0},{1,0},{2,0}}))", //
        "Undefined");
    // the length of the segment
    check("RegionMeasure(Triangle({{0,0},{1,0},{2,0}}))", //
        "2");
    check("Area(RegionUnion(Triangle({{0,0},{1,1},{2,2}}),Disk({9,9},1)))", //
        "Pi");
    check("RegionDistance(Triangle({{0,0},{1,1},{2,2}}),{3,1})", //
        "Sqrt(2)");
    check("RegionNearest(Triangle({{0,0},{1,1},{2,2}}),{3,1})", //
        "{2,2}");
    check("RegionNearest(Triangle({{0,0},{0,0},{2,2}}),{3,1})", //
        "{2,2}");
    check("RegionMember(Triangle({{0,0},{1,1},{2,2}}),{3/2,3/2})", //
        "True");
    check("RegionMember(Triangle({{0,0},{1,1},{2,2}}),{1/2,1/4})", //
        "False");
  }

  @Test
  public void testRegionDisjointOneDimensionalSphere() {
    check("RegionDisjoint(Sphere({0},2),Sphere({1},2))", //
        "True");
    check("RegionDisjoint(Sphere({0},2),Sphere({4},2))", //
        "False");
    check("RegionDisjoint(Ball({0},1),Sphere({0},2))", //
        "True");
    check("RegionDisjoint(Sphere({0},2),Ball({4},2))", //
        "False");
  }

  @Test
  public void testRoundDiskForms() {
    check("SignedRegionDistance(Disk({0,0},1,{0,2*Pi}),{1/2,0})", //
        "-1/2");
    check("RegionDistance(Disk({0,0},{a,a}),{5,0})", //
        "Max(0,5-a)");
    check("RegionDistance(Disk({0,0},{3,3}),{x,y})", //
        "Max(0,-3+Sqrt(Abs(x)^2+Abs(y)^2))");
    check("RegionDistance(Disk({0,0},{3,3}),{5,5})", //
        "-3+5*Sqrt(2)");
  }

  @Test
  public void testEllipseDistanceScale() {
    check("RegionDistance(Disk({0,0},{2.0,1.0}),{3.0,1.0})", //
        "1.29718");
    check("RegionDistance(Disk({0,0},{2.0*10^160,1.0*10^160}),{3.0*10^160,1.0*10^160})", //
        "1.29718*10^160");
    check("RegionDistance(Disk({0,0},{2.0*10^-165,1.0*10^-165}),{3.0*10^-165,1.0*10^-165})", //
        "1.29718*10^-165");
  }

  @Test
  public void testDistancesOfSeveralPoints() {
    check("SignedRegionDistance(HalfPlane({{0,0},{1,0}},{0,1}),{{2,3},{2,-3}})", //
        "{-3,3}");
    check("{SignedRegionDistance(Annulus(),{{3,0},{4,0}}),SignedRegionDistance(Interval({1,4}),{{0},{2}})}", //
        "{{2,3},{1,-1}}");
    check("SignedRegionDistance(Cylinder(),{{3,0,0},{4,0,0},{5,0,0}})", //
        "{2,3,4}");
    check("{SignedRegionDistance(Disk(),{{3,0},{0,0}}),RegionDistance(Disk(),{{3,0},{0,0}})}", //
        "{{2,-1},{2,0}}");
  }

  /** An annulus with the inner radius 0 is a disk: its center is no boundary point. */
  @Test
  public void testSignedDistanceAnnulusWithoutHole() {
    check("SignedRegionDistance(Annulus({0,0},{0,2}), {1/2,0})", //
        "-3/2");
    check("SignedRegionDistance(Annulus({1,0},{0,2}), {1,0})", //
        "-2");
    check("SignedRegionDistance(Annulus({0,0},{1,2}), {1/2,0})", //
        "1/2");
  }

  @Test
  public void testTetrahedronMemberAndDistance() {
    check("RegionMember(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}),{x,y,z})", //
        "x>=0&&y>=0&&z>=0&&x+y+z<=1");
    check("RegionNearest(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}),{1,1,1})", //
        "{1/3,1/3,1/3}");
    check("RegionDistance(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}),{{1,1,1},{0,0,0}})", //
        "{2/Sqrt(3),0}");
    check("RegionDistance(Simplex({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}),{1/10,1/10,1/10})", //
        "0");
    check("SignedRegionDistance(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}),{1/10,1/5,1/5})", //
        "-1/10");
    check("RegionNearest(Simplex({{0,0},{1,0},{0,1}}),{1,1})", //
        "{1/2,1/2}");
    check("RegionDistance(Simplex({{0,0},{1,0}}),{2,2})", //
        "Sqrt(5)");
    check("RegionMember(RegionUnion(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}),Ball({3,3,3},1)),{3,3,3})", //
        "True");
  }

  @Test
  public void testRegularTetrahedronAndUnitHexahedron() {
    check("{RegionMember(Tetrahedron(),{0,0,0}),RegionMember(Tetrahedron(),{1,0,0})}", //
        "{True,False}");
    check("RegionDistance(Tetrahedron(),{0,0,3})", //
        "Sqrt(3/2*(25-4*Sqrt(6)))/2");
    check("RegionNearest(Tetrahedron(),{2,0,1})", //
        "{1/6*(4-2*Sqrt(2)+Sqrt(3)),0,1/12*(8-8*Sqrt(2)+Sqrt(6))}");
    check("SignedRegionDistance(Tetrahedron(),{0,0,0})", //
        "-1/(2*Sqrt(6))");
    check("{RegionDistance(Hexahedron(),{3,1/2,-1}),RegionMember(Hexahedron(),{1/2,1/3,1}),Volume(Hexahedron())}", //
        "{Sqrt(5),True,1}");
  }

  @Test
  public void testFlatTetrahedronMember() {
    check("RegionMember(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{1,1,0}}),{9/10,9/10,0})", //
        "True");
    check("RegionMember(Simplex({{0,0,0},{1,0,0},{0,1,0},{1,1,0}}),{11/10,9/10,0})", //
        "False");
    check("RegionMember(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{1,1,0}}),{9/10,9/10,1})", //
        "False");
    check("RegionMember(Tetrahedron({{0,0,0},{1,1,1},{2,2,2},{3,3,3}}),{5/2,5/2,5/2})", //
        "True");
  }

  @Test
  public void testFlatTriangleAsHole() {
    // the segment has a length, but takes nothing away from the area
    check("RegionMeasure(RegionDifference(Disk({0,0},9),Triangle({{0,0},{1,1},{2,2}})))", //
        "81*Pi");
    check("RegionCentroid(RegionDifference(Disk({0,0},9),Triangle({{0,0},{1,1},{2,2}})))", //
        "{0,0}");
    check("RegionMeasure(RegionDifference(Disk({0,0},9),Triangle({{0,0},{1,1},{2,3}})))", //
        "-1/2+81*Pi");
    // the length of the image of the segment
    check("RegionMeasure(TransformedRegion(Triangle({{0,0},{1,1},{2,2}}),ScalingTransform({3,4})))", //
        "10");
    check("RegionMeasure(TransformedRegion(Triangle({{0,0},{1,1},{2,3}}),ScalingTransform({3,4})))", //
        "6");
  }

  @Test
  public void testIntervalAsRegion() {
    check("{RegionDisjoint(Interval({1,2}),Interval({3,4})),RegionDisjoint(Interval({1,2}),Interval({2,4})),RegionDisjoint(Interval({-7,-5}),Interval({-7,-5}))}", //
        "{True,False,False}");
    check("{RegionDisjoint(Interval({1,2},{5,6}),Point({5})),RegionDisjoint(Interval({1,2},{5,6}),Point({3})),RegionDisjoint(Interval({1,2}),Line({{5},{0}}))}", //
        "{False,True,False}");
    check("{RegionIntersection(Interval({1,2}),EmptyRegion(1)),RegionUnion(Interval({1,2}),EmptyRegion(1)),RegionDifference(Interval({1,2}),EmptyRegion(1))}", //
        "{EmptyRegion(1),Interval({1,2}),Interval({1,2})}");
    check("RegionEmbeddingDimension(Interval({1,2}))", //
        "1");
  }

  @Test
  public void testIntervalMeasure() {
    check("{RegionMeasure(Interval({1,3},{5,6})),RegionMeasure(Interval({1,Infinity})),RegionMeasure(Interval({1,3}),2)}", //
        "{3,Infinity,0}");
    check("RegionIntersection(Interval({1,2}),Interval({3,4}))", //
        "EmptyRegion(1)");
  }

  @Test
  public void testRegionDisjointIntervalSymbolicPoint() {
    check("{RegionDisjoint(Interval({1,2}),Point({a})),RegionDisjoint(Interval({u,v}),Point({3/2}))}", //
        "{!(1<=a&&a<=2),!(u<=3/2&&3/2<=v)}");
    check("RegionDisjoint(Interval({u,v}),Point({3/2}))/.{u->1,v->2}", //
        "False");
    check("{RegionDisjoint(Interval({1,2},{4,5}),Point({3})),RegionDisjoint(Interval({1,2},{4,5}),Point({4.5})),RegionDisjoint(Interval({1,2},{4,5}),Point({a}))}", //
        "{True,False,!((1<=a&&a<=2)||(4<=a&&a<=5))}");
  }

  /** A point with numeric coordinates is an element of a region or not. */
  @Test
  public void testElementOfRegion() {
    check("Element({1/2,1/3},Disk({0,0},1))", //
        "True");
    check("Element({3,1/3},Disk({0,0},1))", //
        "False");
    check("Element({p,1/3},Disk({0,0},1))", //
        "{p,1/3}∈Disk({0,0},1)");
  }

  /** The points of alternatives lie in a region, if every one of them does. */
  @Test
  public void testElementOfAlternativePoints() {
    check("Element({0,0}|{1,0},Disk({0,0},1))", //
        "True");
    check("Element({0,0}|{3,0},Disk({0,0},1))", //
        "False");
    check("Element({0,0}|{p,0},Disk({0,0},1))", //
        "{p,0}∈Disk({0,0},1)");
    check("Element({q,0}|{p,0},Disk({0,0},1))", //
        "({q,0}|{p,0})∈Disk({0,0},1)");
  }

  @Test
  public void testSymmetricDifferenceAndDisjointDifference() {
    // the area by inclusion and exclusion; a difference has no point in the second region
    check("Area(RegionSymmetricDifference(Rectangle({0,0},{2,2}),Rectangle({1,1},{3,3})))", //
        "6");
    check("Area(RegionSymmetricDifference(Disk({0,0},3),Disk({1,0})))", //
        "8*Pi");
    check("Area(RegionSymmetricDifference(Disk(),Disk({5,0})))", //
        "2*Pi");
    check("RegionDisjoint(RegionDifference(Disk(),Disk({1,0})),Disk({1,0}))", //
        "True");
    check("RegionDisjoint(RegionDifference(Disk(),Disk({1,0})),Disk({5,0}))", //
        "True");
    check("DelaunayMesh({{0,0},{1,0},{0,1},{0,0}})", //
        "MeshRegion({{0,0},{1,0},{0,1}},{Polygon({{1,2,3}})},WorkingPrecision->Infinity)");
  }
}
