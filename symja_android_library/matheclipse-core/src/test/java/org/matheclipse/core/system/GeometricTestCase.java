package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;

public class GeometricTestCase extends ExprEvaluatorTestCase {

  @Test
  public void testAASTriangle() {
    check("AASTriangle(Pi/2, Pi/3, b)", //
        "Triangle({{0,0},{b/2,0},{0,1/2*Sqrt(3)*b}})");
    check("AASTriangle(Pi/6, Pi/3, 1)", //
        "Triangle({{0,0},{2,0},{3/2,Sqrt(3)/2}})");
  }

  @Test
  public void testASATriangle() {
    // message ASATriangle: The sum of angles Pi/2 and Pi/2 should be less than Pi.
    check("ASATriangle(Pi/2, a, Pi/2)", //
        "ASATriangle(Pi/2,a,Pi/2)");

    check("ASATriangle(Pi/2, b, Pi/3)", //
        "Triangle({{0,0},{b,0},{0,Sqrt(3)*b}})");

    check("ASATriangle(Pi/6, 1, Pi/3)", //
        "Triangle({{0,0},{1,0},{3/4,Sqrt(3)/4}})");
  }

  @Test
  public void testArcLength() {
    check("ArcLength(Circle())", "2*Pi");
    check("ArcLength({Sin(t), Cos(t)}, {t, 0, 2*Pi})", //
        "2*Pi");
    check("ArcLength({3*Cos(t), 3*Sin(t)}, {t, 0, Pi})", "3*Pi");
    check("ArcLength({Cos(t), Sin(t), t}, {t, 0, 2*Pi})", "2*Sqrt(2)*Pi");
    // an inexact curve or end is integrated numerically
    check("ArcLength({2.0*Cos(t), Sin(t)}, {t, 0, Pi/2})", //
        "2.42211");
    check("ArcLength({3*Cos(t), 3*Sin(t)}, {t, 0, 1.})", //
        "3.0");
    // without an antiderivative the integral of the speed stays
    check("ArcLength({t, Cos(t^4)}, {t, 0, 1})", //
        "Integrate(Sqrt(1+16*t^6*Sin(t^4)^2),{t,0,1})");

    // Infinite lengths
    check("ArcLength(HalfLine({{0, 0}, {1, 1}}))", "Infinity");
    check("ArcLength(InfiniteLine({{0, 0}, {1, 1}}))", "Infinity");

    // Defined boundaries
    check("ArcLength(Circle({0, 0}, r))", "2*Pi*r");
    check("ArcLength(Circle({0, 0}, 5))", "10*Pi");
    check("ArcLength(Line({{0, 0}, {3, 4}}))", "5");
    check("ArcLength(Line({{0, 0}, {1, 0}, {1, 1}}))", "2");

    // Undefined lengths (2D filled shapes)
    check("ArcLength(Polygon({{0, 0}, {1, 0}, {1, 1}, {0, 1}}))", "Undefined");
    check("ArcLength(Disk())", "Undefined");
    check("ArcLength(Triangle({{0, 0}, {1, 0}, {0, 1}}))", "Undefined");
    check("ArcLength(Ellipsoid({0, 0}, {2, 3}))", "Undefined");
    check("ArcLength(Ellipsoid({0, 0, 0}, {1, 2, 3}))", "Undefined");

    check("ArcLength(Line({{a,b},{c,d},{e,f}}))", //
        "Sqrt((a-c)^2+(b-d)^2)+Sqrt((c-e)^2+(d-f)^2)");
    check("ArcLength(Circle({a,b},{r1,r2}))", //
        "4*r2*EllipticE(1-r1^2/r2^2)");
    check("ArcLength(Circle({a,b},{r1,r2},{t1,t2}))", //
        "r2*(-EllipticE(t1,1-r1^2/r2^2)+EllipticE(t2,1-r1^2/r2^2))*UnitStep(2*Pi-Abs(-t1+t2))+\n"//
            + "4*r2*EllipticE(1-r1^2/r2^2)*UnitStep(-2*Pi+Abs(-t1+t2))");

  }

  @Test
  public void testArea() {
    check("Area(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", "4");
    check("Area(Disk())", "Pi");
    check("Area(Disk({0, 0}, 5))", "25*Pi");
    check("Area(Disk({0, 0}, {3, 2}))", "6*Pi");
    check("Area(Rectangle())", "1");
    check("Area(Rectangle({0, 0}, {3, 4}))", "12");
    check("Area(Triangle({{0, 0}, {1, 0}, {0, 1}}))", "1/2");
    check("Area(Polygon({{0, 0}, {4, 0}, {4, 3}, {0, 3}}))", //
        "12");
    check("Area(Circle())", "Undefined");

    // several disjoint components add up
    check("Area(Polygon({{{0, 0}, {1, 0}, {0, 1}}, {{1, 1}, {2, 1}, {1, 2}}}))", //
        "1");
    check("Area(Polygon({{{0,0},{1,0},{0,1}}, {{2,0},{3,0},{2,1}}, {{4,0},{5,0},{4,1}}}))", //
        "3/2");
    // outer -> holes subtracts the holes
    check("Area(Polygon({{0, 0}, {4, 0}, {4, 4}, {0, 4}} -> {{{1, 1}, {3, 1}, {3, 3}, {1, 3}}}))", //
        "12");
    check("Area(Polygon({{0,0},{6,0},{6,6},{0,6}} -> "
        + "{{{1,1},{2,1},{2,2},{1,2}}, {{4,4},{5,4},{5,5},{4,5}}}))", //
        "34");
    // a single hole may be given bare, without the enclosing list
    check("Area(Polygon({{0, 0}, {4, 0}, {4, 4}, {0, 4}} -> {{1, 1}, {3, 1}, {3, 3}, {1, 3}}))", //
        "12");
    // the same, for a polygon embedded in space
    check("Area(Polygon({{0,0,0},{4,0,0},{4,4,0},{0,4,0}} -> "
        + "{{1,1,0},{3,1,0},{3,3,0},{1,3,0}}))", //
        "12");

    // Ellipsoids
    check("Area(Ellipsoid({0, 0}, {2, 3}))", "6*Pi");
    check("Area(Ellipsoid({1, 2}, {3, 5}))", "15*Pi");
    check("Area(Ellipsoid({1, 1}, {4, 4}))", "16*Pi");
    check("Area(Ellipsoid({0, 0, 0}, {2, 3, 4}))", "Undefined"); // 3D solid has no area

    // Symbolic and Defaults
    check("Area(Disk({0, 0}, r))", "Pi*r^2");
    check("Area(Triangle())", "1/2");

    // Regular Polygons
    check("Area(RegularPolygon(6))", "3/2*Sqrt(3)");
    check("Area(RegularPolygon(3))", "3/4*Sqrt(3)");
    check("Area(RegularPolygon(4))", "2");
    check("Area(RegularPolygon(r, 6))", "3/2*Sqrt(3)*r^2");
    check("Area(RegularPolygon(2, 4))", "8");
    check("Area(RegularPolygon({2, Pi/4}, 4))", "8");
    check("Area(RegularPolygon({1, 2}, 2, 4))", "8");

    // Spheres
    check("Area(Sphere())", "4*Pi");
    check("Area(Sphere({c1, c2, c3}, r))", "4*Pi*r^2");
    check("Area(Sphere({0, 0, 0}, 2))", "16*Pi");
    check("Area(Sphere({1, 2, 3}))", "4*Pi");

    check("Area(Triangle({{0,0,0},{1,0,0},{0,1,1}}))", //
        "1/Sqrt(2)");
    check("Area(Triangle({{0, 0}, {1, 0}, {1, 1}}))", //
        "1/2");

    check("Area(Disk({a,b}))", //
        "Pi");
    check("Area(Disk({a,b},{r1,r2}))", //
        "Pi*r1*r2");
    check("Area(Disk({a,b},{r1,r2},{t1,t2}))", //
        "r1*r2*Min(Pi,Abs(-t1+t2)/2)");
    check("Area(Rectangle({a,b},{c,d}))", //
        "Abs((-a+c)*(-b+d))");

    // the area of a region whose dimension is not two is Undefined, also for a head which has no
    // closed form area of its own
    check("Area(Point({1,2}))", //
        "Undefined");
    check("Area(Line({{0,0},{1,1}}))", //
        "Undefined");
    check("Area(Cuboid())", //
        "Undefined");
    check("Area(Ball())", //
        "Undefined");
    check("Area(Tetrahedron())", //
        "Undefined");
    check("Area(Sphere({0,0},1))", //
        "Undefined");
    check("Area(Interval({0,1}))", //
        "Undefined");

    // planar polygons which are embedded in three dimensions
    check("Area(Polygon({{0,0,0},{1,0,0},{0,1,0}}))", //
        "1/2");
    check("Area(Polygon({{0,0,0},{4,0,0},{4,3,0},{0,3,0}}))", //
        "12");

    // Simplex, Annulus, Torus and the planar readings of Ball and Cuboid
    check("Area(Simplex(2))", //
        "1/2");
    check("Area(Simplex({{0,0},{4,0},{0,3}}))", //
        "6");
    check("Area(Annulus({0,0},{1,2}))", //
        "3*Pi");
    check("Area(Annulus())", //
        "3/4*Pi");
    check("Area(Ball({0,0},5))", //
        "25*Pi");
    check("Area(Cuboid({0,0},{3,4}))", //
        "12");
    check("Area(Torus())", //
        "3/4*Pi^2");
    check("Area(EmptyRegion(2))", //
        "0");
    check("Area(HalfPlane({0,0},{1,0}))", //
        "Infinity");

    // options
    check("Area(Rectangle({0,0},{a,b}))", //
        "Abs(a*b)");
    check("Area(Rectangle({0,0},{a,b}), Assumptions->a>0&&b>0)", //
        "a*b");
    check("Area(Disk({0,0},r), Assumptions->r>0)", //
        "Pi*r^2");
    check("Area(Disk(), WorkingPrecision->20)", //
        "3.1415926535897932385");
    // the options which only steer a numerical integration have no effect on a closed form
    check("Area(Disk(), AccuracyGoal->10, PrecisionGoal->10, GenerateConditions->True)", //
        "Pi");
  }

  @Test
  public void testAreaParametric() {
    // Area({x1,...,xn}, {s,smin,smax}, {t,tmin,tmax}) integrates the area element of the first
    // fundamental form over the parameter rectangle
    check("Area({s, t}, {s,0,3}, {t,0,4})", //
        "12");
    check("Area({r*Cos(t), r*Sin(t)}, {r,0,1}, {t,0,2*Pi})", //
        "Pi");
    check("Area({Sin(u)*Cos(v), Sin(u)*Sin(v), Cos(u)}, {u,0,Pi}, {v,0,2*Pi})", //
        "4*Pi");
    check("Area({2*Cos(t), 2*Sin(t), z}, {t,0,2*Pi}, {z,0,5})", //
        "20*Pi");
    // a part which the parametrization covers twice is counted twice
    check("Area({r*Cos(t), r*Sin(t)}, {r,0,1}, {t,0,4*Pi})", //
        "2*Pi");
    // a scalar describes the graph {s,t,x} over the two parameters
    check("Area(0, {s,0,2}, {t,0,3})", //
        "6");

    // a numerical goal hands the integral to NIntegrate, which reaches an integrand that
    // Integrate has no closed form for
    checkNumeric("Area({u, v, u^3+v^3}, {u,0,1}, {v,0,1}, WorkingPrecision->MachinePrecision)", //
        "2.00108", 1.0e-5);
    checkNumeric("Area({s,t}, {s,0,3}, {t,0,4}, PrecisionGoal->8)", //
        "12.0", 1.0e-8);

    // the coordinate chart variant is not supported
    check("Area({s,t}, {s,0,1}, {t,0,1}, \"Cartesian\")", //
        "Area({s,t},{s,0,1},{t,0,1},Cartesian)");
  }

  @Test
  public void testPerimeterParametric() {
    // the total arc length of the image of the four edges of the parameter rectangle
    check("Perimeter({s, t}, {s,0,3}, {t,0,4})", //
        "14");
    check("Perimeter({r*Cos(t), r*Sin(t)}, {r,0,1}, {t,0,2*Pi})", //
        "2+2*Pi");
  }

  @Test
  public void testCircularArcThrough() {
    check("CircularArcThrough({{1, 0}, {0, 1}, {-1, 0}})", "Circle({0,0},1,{0,Pi})");
    check("CircularArcThrough({{1, 0}, {-1, 0}, {0, 1}})", "Circle({0,0},1,{0,Pi})");
    check("CircularArcThrough({{-1, 0}, {0, 1}, {1, 0}})", "Circle({0,0},1,{0,Pi})");
    check("CircularArcThrough({{1, 1}, {2, 2}, {3, 1}})", "Circle({2,1},1,{0,Pi})");
    check("CircularArcThrough({{1, 0}, {0, 1}, {2, 3}})",
        "Circle({3/2,3/2},Sqrt(5/2),{ArcTan(3),Pi+ArcTan(3)})");
    check("CircularArcThrough({{Sqrt(2), 0}, {1, 1}, {0, Sqrt(2)}})",
        "Circle({0,0},Sqrt(2),{0,Pi/2})");
    check("CircularArcThrough({{1, 0}, {0, 1}, {-1, 0}, {0, -1}})", "Circle({0,0},1,{0,3/2*Pi})");
    check("CircularArcThrough({{0, 1}, {1, 0}, {0, -1}})", "Circle({0,0},1,{0,3/2*Pi})");
    check("CircularArcThrough({{1, 0}, {0, 1}})", "Circle({1/2,1/2},1/Sqrt(2),{3/4*Pi,7/4*Pi})");
    check("CircularArcThrough({{0, 0}, {1, 1}})", "Circle({1/2,1/2},1/Sqrt(2),{Pi/4,5/4*Pi})");
    check("CircularArcThrough({{1, 0}, {-1, 0}}, {0, 0})", "Circle({0,0},1,{0,Pi})");
    check("CircularArcThrough({{0, 0}, {2, 0}}, {1, 0})", "Circle({1,0},1,{0,Pi})");
    check("CircularArcThrough({{3, 0}, {0, 3}}, {0, 0})", "Circle({0,0},3,{0,Pi/2})");
    check("CircularArcThrough({{0, 0}, {2, 0}}, {1, 0}, 1)", "Circle({1,0},1,{0,Pi})");
    check("CircularArcThrough({{1, 0}, {0, 1}, {-1, 0}}, {0, 0}, 1)", "Circle({0,0},1,{0,Pi})");
    check("CircularArcThrough({{1, 0}, {0, 2}}, {0, 0})",
        "CircularArcThrough({{1,0},{0,2}},{0,0})");
    check("CircularArcThrough({{1, 0}, {0, 1}}, {0, 0}, 2)",
        "CircularArcThrough({{1,0},{0,1}},{0,0},2)");
    check("CircularArcThrough({{0, 0}, {2, 0}}, Automatic, 2)",
        "CircularArcThrough({{0,0},{2,0}},Automatic,2)");

    // Automatic determines the circle from the points
    check("CircularArcThrough({{0, 0}, {2, 0}}, Automatic)", "Circle({1,0},1,{0,Pi})");
    // points which don't define a circle
    check("CircularArcThrough({{0, 0}, {1, 0}, {2, 0}})",
        "CircularArcThrough({{0,0},{1,0},{2,0}})");
    check("CircularArcThrough({{1, 1}})", "CircularArcThrough({{1,1}})");
    check("CircularArcThrough({{1, 1}, {1, 1}})", "CircularArcThrough({{1,1},{1,1}})");
    check("CircularArcThrough({{a, b}, {c, d}})", "CircularArcThrough({{a,b},{c,d}})");
    check("CircularArcThrough({{1, 0}, {0, 1}, {2, 3}, {5, 5}})",
        "CircularArcThrough({{1,0},{0,1},{2,3},{5,5}})");
    check("CircularArcThrough({{1, 0, 0}, {0, 1, 0}})", "CircularArcThrough({{1,0,0},{0,1,0}})");
  }

  @Test
  public void testCirclePoints() {
    // check("CirclePoints(3)", "{{Sqrt(3)/2,-1/2},{0,1},{-Sqrt(3)/2,-1/2}}");
    check("CirclePoints(2)", //
        "{{1,0},{-1,0}}");

    check("CirclePoints(4)", //
        "{{1/Sqrt(2),-1/Sqrt(2)},{1/Sqrt(2),1/Sqrt(2)},{-1/Sqrt(2),1/Sqrt(2)},{-1/Sqrt(2),-\n"
            + "1/Sqrt(2)}}");
    // check("CirclePoints(10)", "");

    // Single point
    check("CirclePoints(1)", //
        "{{0,1}}");

    // Two points
    check("CirclePoints(2)", //
        "{{1,0},{-1,0}}");

    // Three points
    check("CirclePoints(3)", //
        "{{Sqrt(3)/2,-1/2},{0,1},{-Sqrt(3)/2,-1/2}}");

    // Four points
    check("CirclePoints(4)", //
        "{{1/Sqrt(2),-1/Sqrt(2)},{1/Sqrt(2),1/Sqrt(2)},{-1/Sqrt(2),1/Sqrt(2)},{-1/Sqrt(2),-\n"
            + "1/Sqrt(2)}}");

    // Six points
    check("CirclePoints(6)", //
        "{{1/2,-Sqrt(3)/2},{1,0},{1/2,Sqrt(3)/2},{-1/2,Sqrt(3)/2},{-1,0},{-1/2,-Sqrt(3)/2}}");

    // CirclePoints({r, theta}, n) starts at angle theta with radius r.
    check("CirclePoints({2, 0}, 4)", //
        "{{2,0},{0,2},{-2,0},{0,-2}}");

    check("CirclePoints({1, Pi/2}, 4)", //
        "{{0,1},{-1,0},{0,-1},{1,0}}");

    // CirclePoints(r, n) uses the default starting angle, scaled by r.
    check("CirclePoints(2, 4)", //
        "{{Sqrt(2),-Sqrt(2)},{Sqrt(2),Sqrt(2)},{-Sqrt(2),Sqrt(2)},{-Sqrt(2),-Sqrt(2)}}");

    // CirclePoints({cx, cy}, {r, theta}, n) translates the points to a center.
    check("CirclePoints({1, 1}, {2, 0}, 4)", //
        "{{3,1},{1,3},{-1,1},{1,-1}}");
  }

  @Test
  public void testFindShortestCurve() {
    // The shortest curve between two points on a circle is the shorter arc,
    // returned as Circle[c, r, {θ1, θ2}] with exact angles.
    check("FindShortestCurve(Circle(), {1, 0}, {0, 1})", //
        "Circle({0,0},1,{0,Pi/2})");
    check("FindShortestCurve(Circle(), {-1, 0}, {0, 1})", //
        "Circle({0,0},1,{Pi/2,Pi})");

    // When the shorter arc crosses the ±π branch cut of ArcTan, the spec
    // continues past π instead of taking the long way around.
    check("FindShortestCurve(Circle(), {-Sqrt(2)/2, Sqrt(2)/2}, {-Sqrt(2)/2, -Sqrt(2)/2})", //
        "Circle({0,0},1,{3/4*Pi,5/4*Pi})");
    check("FindShortestCurve(Circle({1, 2}, 3), {4, 2}, {1, 5})", //
        "Circle({1,2},3,{0,Pi/2})");

    // Antipodal points: both arcs are geodesics; the spec starts at the smaller angle.
    check("FindShortestCurve(Circle(), {1, 0}, {-1, 0})", //
        "Circle({0,0},1,{0,Pi})");

    // Machine-precision coordinates give machine-precision angles.
    check("FindShortestCurve(Circle(), {1, 0}, {0.6, 0.8})", //
        "Circle({0,0},1,{0,0.927295})");

    // A point that is not on the circle leaves the call unevaluated.
    check("FindShortestCurve(Circle(), {2, 0}, {0, 1})", //
        "FindShortestCurve(Circle({0,0}),{2,0},{0,1})");

    // ArcLength closes over the returned arc.
    check("ArcLength(FindShortestCurve(Circle(), {1, 0}, {0, 1}))", //
        "Pi/2");

    // In convex solids the geodesic is the straight segment, kept exact.
    check("FindShortestCurve(Disk(), {1/10, 4/5}, {-1/2, 0})", //
        "Line({{1/10,4/5},{-1/2,0}})");
    check("FindShortestCurve(Triangle({{0, 0}, {4, 0}, {0, 3}}), {1, 1}, {2, 0})", //
        "Line({{1,1},{2,0}})");
    check("FindShortestCurve(Cuboid(), {0, 0, 0}, {1, 1, 1})", //
        "Line({{0,0,0},{1,1,1}})");

    // Convex solid point outside unevaluated
    check("FindShortestCurve(Disk(), {2, 0}, {0, 0})", //
        "FindShortestCurve(Disk({0,0}),{2,0},{0,0})");

    // Curve regions are treated as meshes: the sub-path along the polyline,
    // at machine precision, starting at the first query point.
    check("FindShortestCurve(Line({{1, 0}, {2, 1}, {3, 0}, {4, 1}}), {1, 0}, {3, 0})", //
        "Line({{1.0,0.0},{2.0,1.0},{3.0,0.0}})");
    check("FindShortestCurve(Line({{1, 0}, {2, 1}, {3, 0}, {4, 1}}), {3, 0}, {1, 0})", //
        "Line({{3.0,0.0},{2.0,1.0},{1.0,0.0}})");
    check("FindShortestCurve(Line({{0, 0}, {4, 0}}), {1, 0}, {3, 0})", //
        "Line({{1.0,0.0},{3.0,0.0}})");

    // On a closed chain the shorter way around is taken
    check("FindShortestCurve(Line({{0, 0}, {2, 0}, {2, 2}, {0, 2}, {0, 0}}), {1, 0}, {0, 1})", //
        "Line({{1.0,0.0},{0.0,0.0},{0.0,1.0}})");

    // One-dimensional mesh-style chains
    check("FindShortestCurve(Line({{0}, {1}}), {0}, {1})", //
        "Line({{0.0},{1.0}})");

    // Point not on polyline -> unevaluated
    check("FindShortestCurve(Line({{0, 0}, {1, 0}}), {5, 5}, {0, 0})", //
        "FindShortestCurve(Line({{0,0},{1,0}}),{5,5},{0,0})");

    // Unsupported region unevaluated
    check("FindShortestCurve(Annulus(), {1, 0}, {-0.8, 0.4})", //
        "FindShortestCurve(Annulus({0,0},{1/2,1}),{1,0},{-0.8,0.4})");
  }

  @Test
  public void testPolygonAngle() {
    check("PolygonAngle(Polygon({{0, 0}, {1, 0}, {1, 1}, {0, 1}}))", "{Pi/2,Pi/2,Pi/2,Pi/2}");
    check("PolygonAngle(Polygon({{0, 0}, {1, 0}, {0, 1}}))", "{Pi/2,Pi/4,Pi/4}");
    check("PolygonAngle(Triangle({{0, 0}, {1, 0}, {0, 1}}))", "{Pi/2,Pi/4,Pi/4}");
    check("PolygonAngle(Polygon({{0, 0}, {4, 0}, {4, 3}}))", "{ArcCos(4/5),Pi/2,ArcCos(3/5)}");
    check("PolygonAngle(Polygon({{0, 0}, {2, 0}, {2, 2}, {1, 1}, {0, 2}}))",
        "{Pi/2,Pi/2,Pi/4,3/2*Pi,Pi/4}");
    check("PolygonAngle(Polygon({{0, 0}, {2, 0}, {3, 2}, {1, 3}, {-1, 2}}))",
        "{Pi/2,ArcCos(-1/Sqrt(5)),ArcCos(-1/Sqrt(5)),Pi/2,ArcCos(-3/5)}");
    check("PolygonAngle(Polygon({{0, 0}, {2, 0}, {2, 1}, {0, 1}}), {0, 0})", "Pi/2");
    check("PolygonAngle(Polygon({{0, 0}, {4, 0}, {4, 3}}), {4, 3})", "ArcCos(3/5)");
    check("Total(PolygonAngle(Polygon({{0, 0}, {1, 0}, {1, 1}, {0, 1}})))", "2*Pi");

    // the angles sum up to (n-2)*Pi, also for the concave polygon
    check("Total(PolygonAngle(Polygon({{0, 0}, {2, 0}, {2, 2}, {1, 1}, {0, 2}})))", "3*Pi");
    check("N(Total(PolygonAngle(Polygon({{0, 0}, {2, 0}, {3, 2}, {1, 3}, {-1, 2}}))))", "9.42478");

    // the vertex can be given as index, coordinates or Point in canonical order
    check("Table(PolygonAngle(Polygon({{0, 0}, {4, 0}, {4, 3}}), i), {i, 1, 3})",
        "{ArcCos(4/5),Pi/2,ArcCos(3/5)}");
    check("PolygonAngle(Polygon({{0, 0}, {4, 0}, {4, 3}}), Point({4, 3}))", "ArcCos(3/5)");
    check("PolygonAngle(Polygon({{0, 0}, {4, 0}, {4, 3}}), All)", "{ArcCos(4/5),Pi/2,ArcCos(3/5)}");

    // clockwise oriented vertices give the same angles
    check("PolygonAngle(Polygon({{0, 0}, {4, 3}, {4, 0}}))", "{ArcCos(4/5),Pi/2,ArcCos(3/5)}");

    // interior, exterior and full exterior angle
    check("PolygonAngle(Polygon({{0, 0}, {1, 0}, {0, 1}}), \"Interior\")", "{Pi/2,Pi/4,Pi/4}");
    check("PolygonAngle(Polygon({{0, 0}, {1, 0}, {0, 1}}), \"Exterior\")", "{Pi/2,3/4*Pi,3/4*Pi}");
    check("PolygonAngle(Polygon({{0, 0}, {1, 0}, {0, 1}}), {1, 0}, \"FullExterior\")", "7/4*Pi");

    // degenerate or invalid polygons are returned unevaluated
    check("PolygonAngle(Polygon({{0, 0}, {1, 0}, {2, 0}}))",
        "PolygonAngle(Polygon({{0,0},{1,0},{2,0}}))");
    check("PolygonAngle(Polygon({{1, 2}, {3, 4}}))", "PolygonAngle(Polygon({{1,2},{3,4}}))");
    check("PolygonAngle(Polygon({{a, b}, {c, d}, {e, f}}))",
        "PolygonAngle(Polygon({{a,b},{c,d},{e,f}}))");
  }

  @Test
  public void testPolygonCoordinates() {
    check("PolygonCoordinates(Polygon({{0, 0}, {1, 0}, {0, 1}}))", "{{0,0},{0,1},{1,0}}");
    check("PolygonCoordinates(Polygon({{2, 2}, {0, 0}, {1, 1}, {3, 0}}))",
        "{{0,0},{1,1},{2,2},{3,0}}");
    check("PolygonCoordinates(Triangle({{0, 0}, {2, 0}, {0, 2}}))", "{{0,0},{0,2},{2,0}}");
    check("PolygonCoordinates(Polygon({{0, 0}, {1/2, 0}, {0, 1/2}}))", "{{0,0},{0,1/2},{1/2,0}}");
    check("PolygonCoordinates(Polygon({{c, d}, {a, b}, {e, f}}))", "{{a,b},{c,d},{e,f}}");
    check("PolygonCoordinates(Polygon({{0, 0}, {4, 0}, {4, 3}, {2, 5}, {0, 3}}))",
        "{{0,0},{0,3},{2,5},{4,0},{4,3}}");
    check("PolygonCoordinates(Polygon({{0, 0}, {1, 0}, {2, 0}}))",
        "PolygonCoordinates(Polygon({{0,0},{1,0},{2,0}}))");
    check("PolygonCoordinates(Polygon({{2, 1}, {2, 1}, {0, 0}}))",
        "PolygonCoordinates(Polygon({{2,1},{2,1},{0,0}}))");
    check("PolygonCoordinates(Polygon({{1, 2}, {3, 4}}))",
        "PolygonCoordinates(Polygon({{1,2},{3,4}}))");

    // a repeated coordinate doesn't add a corner
    check("PolygonCoordinates(Polygon({{0, 0}, {1, 0}, {1, 0}, {0, 1}}))", "{{0,0},{0,1},{1,0}}");
  }

  @Test
  public void testPerimeter() {
    check("Perimeter(Polygon({{0, 0}, {1, 0}, {1, 1}, {0, 1}}))", //
        "4");
    check("Perimeter(Rectangle({0, 0}, {3, 4}))", //
        "14");
    check("Perimeter(Rectangle())", //
        "4");
    check("Perimeter(Triangle({{0, 0}, {1, 0}, {0, 1}}))", "2+Sqrt(2)");
    check("Perimeter(Disk({0, 0}, r))", "2*Pi*r");
    check("Perimeter(Disk())", "2*Pi");
    check("Perimeter(Circle({0, 0}, 3))", "Undefined");
    check("Perimeter(Circle())", "Undefined");

    // Ellipsoids
    check("Perimeter(Ellipsoid({0, 0}, {2, 3}))", "12*EllipticE(5/9)");
    check("Perimeter(Ellipsoid({0, 0}, {3, 2}))", "8*EllipticE(-5/4)");
    check("Perimeter(Ellipsoid({0, 0}, {2, 2}))", "4*Pi");
    check("Perimeter(Ellipsoid({1, 2}, {2, 3}))", "12*EllipticE(5/9)");

    check("Perimeter(Disk({a,b}))", //
        "2*Pi");
    check("Perimeter(Disk({a,b},{r1,r2}))", //
        "4*r2*EllipticE(1-r1^2/r2^2)");
    check("Perimeter(Disk({a,b},{r1,r2},{t1,t2}))", //
        "(r2*(-EllipticE(t1,1-r1^2/r2^2)+EllipticE(t2,1-r1^2/r2^2))+Sqrt(r1^2*Cos(t1)^2+r2^\n" //
            + "2*Sin(t1)^2)+Sqrt(r1^2*Cos(t2)^2+r2^2*Sin(t2)^2))*UnitStep(2*Pi-Abs(-t1+t2))+4*r2*EllipticE(\n"//
            + "1-r1^2/r2^2)*UnitStep(-2*Pi+Abs(-t1+t2))");
    check("Perimeter(Rectangle({a,b},{c,d}))", //
        "2*(Abs(-a+c)+Abs(-b+d))");
    check("Perimeter(SSSTriangle(5,6,7))", //
        "18");
    check("Perimeter(Triangle({{0,0,0},{1,0,0},{0,1,1}}))", //
        "1+Sqrt(2)+Sqrt(3)");

    // the perimeter of a region of dimension zero, one, three or higher is Undefined
    check("Perimeter(Point({1,2}))", //
        "Undefined");
    check("Perimeter(Ball())", //
        "Undefined");
    check("Perimeter(Cuboid())", //
        "Undefined");
    check("Perimeter(Tetrahedron())", //
        "Undefined");

    // Simplex, Annulus, Parallelogram, RegularPolygon and the planar readings of Ball and Cuboid
    check("Perimeter(Simplex(2))", //
        "2+Sqrt(2)");
    check("Perimeter(Annulus({0,0},{1,2}))", //
        "6*Pi");
    check("Perimeter(Parallelogram({0,0},{{1,0},{0,1}}))", //
        "4");
    check("Perimeter(Parallelogram())", //
        "2*(1+Sqrt(2))");
    check("Perimeter(RegularPolygon(6))", //
        "6");
    check("Perimeter(RegularPolygon(4))", //
        "4*Sqrt(2)");
    check("Perimeter(Ball({0,0},5))", //
        "10*Pi");
    check("Perimeter(Cuboid({0,0},{3,4}))", //
        "14");
    check("Perimeter(EmptyRegion(2))", //
        "0");

    // A smooth closed surface bounds nothing and falls back to the topological boundary in the
    // surrounding space, whose arc length is infinite. A flat polytope in space is bounded by its
    // edge cycle and keeps a finite perimeter - both readings are confirmed against Wolfram.
    check("Perimeter(Sphere())", //
        "Infinity");
    check("Perimeter(Sphere({1,2,3},5))", //
        "Infinity");
    check("Perimeter(Torus())", //
        "Infinity");
    check("Perimeter(Polygon({{0,0,0},{1,0,0},{0,1,0}}))", //
        "2+Sqrt(2)");

    // the two elliptic readings agree with 4*rMax*EllipticE(1-rMin^2/rMax^2)
    check("Perimeter(Disk({0,0},{3,1}))", //
        "4*EllipticE(-8)");
    check("Perimeter(Disk({0,0},{1,3}))", //
        "12*EllipticE(8/9)");

    // options
    check("Perimeter(Rectangle({0,0},{a,b}), Assumptions->a>0&&b>0)", //
        "2*(a+b)");
    check("Perimeter(Rectangle(), AccuracyGoal->5)", //
        "4");
  }

  @Test
  public void testSASTriangle() {
    check("SASTriangle(1, Pi/3, 1)", //
        "Triangle({{0,0},{1,0},{1/2,Sqrt(3)/2}})");
    check("SASTriangle(1, Pi/2, 2)", //
        "Triangle({{0,0},{Sqrt(5),0},{4/Sqrt(5),2/Sqrt(5)}})");
  }

  @Test
  public void testSSSTriangle() {
    check("SSSTriangle(10,10,10)", //
        "Triangle({{0,0},{10,0},{5,5*Sqrt(3)}})");
    check("SSSTriangle(3,4,5)", //
        "Triangle({{0,0},{5,0},{16/5,12/5}})");
  }

  @Test
  public void testShortestCurveDistance() {
    // Circle Geodesics
    check("ShortestCurveDistance(Circle(), {1, 0}, {0, 1})", //
        "Pi/2");
    check("ShortestCurveDistance(Circle({0, 0}, 2), {2, 0}, {-2, 0})", //
        "2*Pi");

    // Sphere Great-Circles
    check("ShortestCurveDistance(Sphere(), {1, 0, 0}, {x, y, z})", //
        "ArcCos(x)");
    check("ShortestCurveDistance(Sphere(), {0, 0, 1}, {0, 1, 0})", //
        "Pi/2");
    check("ShortestCurveDistance(Sphere({0, 0, 0}, 2), {0, 0, 2}, {0, 2, 0})", //
        "Pi");

    // Convex Solids (Euclidean distance fallthrough)
    check("ShortestCurveDistance(Disk(), {0, 1}, {x, y})", //
        "Sqrt(x^2+(1-y)^2)");
    check("ShortestCurveDistance(Ball(), {-0.2, 0.1, 0.3}, {-0.8, 0.19, -0.01})", //
        "0.681322");
    check("ShortestCurveDistance(Rectangle({0, 0}, {4, 3}), {1, 1}, {3, 2})", //
        "Sqrt(5)");
    check("ShortestCurveDistance(Cuboid(), {0, 0, 0}, {1, 1, 1})", //
        "Sqrt(3)");

    // Segmented Polylines
    check("ShortestCurveDistance(Line({{1, 0}, {2, 1}, {3, 0}, {4, 1}}), {1, 0}, {3, 0})", //
        "2.82843");
    check("ShortestCurveDistance(Line({{0}, {1}}), {0}, {1})", //
        "1.0");

    // Off-region validation defaults to unevaluated
    check("ShortestCurveDistance(Disk(), {5, 5}, {0, 0})", //
        "ShortestCurveDistance(Disk({0,0}),{5,5},{0,0})");
  }

  @Test
  public void testBoundingRegionBoxForms() {
    check("BoundingRegion({{1,5},{4,2},{3,3}},\"MinRectangle\")", //
        "Rectangle({1,2},{4,5})");
    check("BoundingRegion({{0.5,-1},{2,7/2}},\"MinRectangle\")===BoundingRegion({{0.5,-1},{2,7/2}})", //
        "True");
    check("Area(BoundingRegion({{0,0},{3,1},{1,4}},\"MinRectangle\"))", //
        "12");
    check("BoundingRegion({{1,2,6},{4,5,1}},\"MinCuboid\")", //
        "Cuboid({1,2,1},{4,5,6})");
    // a rectangle needs points of the plane, all of one dimension
    check("BoundingRegion({{1,2,6},{4,5,1}},\"MinRectangle\")", //
        "BoundingRegion({{1,2,6},{4,5,1}},MinRectangle)");
    check("BoundingRegion({{1,2},{4,5,1}},\"MinCuboid\")", //
        "BoundingRegion({{1,2},{4,5,1}},MinCuboid)");
    check("BoundingRegion({},\"MinRectangle\")", //
        "BoundingRegion({},MinRectangle)");
  }

  @Test
  public void testBoundingRegionMinDisk() {
    // the circumcircle of an acute triangle
    check("BoundingRegion({{1,1},{5,1},{2,4}},\"MinDisk\")", //
        "Disk({3,2},Sqrt(5))");
    // two points on a diameter, the others inside
    check("BoundingRegion({{-3,0},{3,0},{0,1},{1,-1}},\"MinDisk\")", //
        "Disk({0,0},3)");
    // an obtuse triangle: the longest side is a diameter
    check("BoundingRegion({{0,0},{8,0},{4,1}},\"MinDisk\")", //
        "Disk({4,0},4)");
    check("BoundingRegion({{1,2},{1,2},{1,2}},\"MinDisk\")", //
        "Disk({1,2},0)");
    check("BoundingRegion({{1,0,0},{-1,0,0},{0,1,0},{0,0,1/2}},\"MinBall\")", //
        "Ball({0,0,0},1)");
    check("BoundingRegion({{0.25,0},{2,1}},\"MinDisk\")", //
        "Disk({1.125,0.5},1.00778)");
    check("BoundingRegion({{1,2,3}},\"MinDisk\")", //
        "BoundingRegion({{1,2,3}},MinDisk)");
    check("BoundingRegion({{a,0},{1,1}},\"MinDisk\")", //
        "BoundingRegion({{a,0},{1,1}},MinDisk)");
  }

  @Test
  public void testRegionEqualMeshes() {
    // the hull of the corners and of the corners with interior points
    check("RegionEqual(ConvexHullMesh({{0,0},{4,0},{4,3},{0,3}}),"
        + "ConvexHullMesh({{0,0},{4,0},{4,3},{0,3},{2,1},{1,2}}))", //
        "True");
    check("RegionEqual(ConvexHullMesh({{0,0},{4,0},{4,3},{0,3}}),Rectangle({0,0},{4,3}))", //
        "True");
    check("RegionEqual(ConvexHullMesh({{0,0},{4,0},{4,3},{0,3}}),Rectangle({0,0},{4,2}))", //
        "False");
    // a corner on a straight side isn't one
    check("RegionEqual(Polygon({{0,0},{2,0},{4,0},{4,1},{0,1}}),Rectangle({0,0},{4,1}))", //
        "True");
    check("RegionEqual(ConvexHullMesh({{0,0,0},{2,0,0},{0,2,0},{0,0,2},{1/4,1/4,1/4}}),"
        + "ConvexHullMesh({{0,0,0},{2,0,0},{0,2,0},{0,0,2}}))", //
        "True");
  }

  @Test
  public void testAreaOfTwoRegions() {
    check("Area(RegionUnion(Rectangle({0,0},{3,2}),Rectangle({2,1},{5,4})))", //
        "14");
    check("Area(RegionDifference(Rectangle({0,0},{3,2}),Rectangle({2,1},{5,4})))", //
        "5");
    check("Area(RegionUnion(Rectangle({0,0},{1,1}),Rectangle({3,3},{4,5})))", //
        "3");
    // the lens of two disks
    check("Area(RegionIntersection(Disk({0,0},2),Disk({2,0},2)))", //
        "-2*Sqrt(3)+8/3*Pi");
    check("Area(RegionUnion(Disk({0,0},2),Disk({2,0},2)))", //
        "2*Sqrt(3)+16/3*Pi");
    check("Area(RegionDifference(Disk({0,0},2),Disk({2,0},2)))", //
        "2*Sqrt(3)+4/3*Pi");
    check("Area(RegionIntersection(Disk({0,0},1),Disk({3,0},1)))", //
        "0");
    check("Area(RegionIntersection(Disk({0,0},5),Disk({1,1},2)))", //
        "4*Pi");
  }

  @Test
  public void test2DPoints() {
    // 2D points should evaluate to a Rectangle
    check("BoundingRegion({{0, 0}, {1, 1}})", //
        "Rectangle({0,0},{1,1})");
    check("BoundingRegion({{0, 0}, {2, 3}, {1, -1}})", //
        "Rectangle({0,-1},{2,3})");

    // 3D and higher dimensions should evaluate to a Cuboid
    check("BoundingRegion({{1, 2, 3}, {4, 5, 6}})", //
        "Cuboid({1,2,3},{4,5,6})");
    check("BoundingRegion({{1, 2, 3, 4}, {5, 6, 7, 8}})", //
        "Cuboid({1,2,3,4},{5,6,7,8})");

    // 1D points evaluate to a Cuboid
    check("BoundingRegion({{1}, {5}, {3}})", //
        "Cuboid({1},{5})");

    // Rationals and machine precision reals should be preserved perfectly
    check("BoundingRegion({{1/2, 3}, {2, 1/4}})", //
        "Rectangle({1/2,1/4},{2,3})");
    check("BoundingRegion({{1.5, 2.5}, {3.5, 0.5}})", //
        "Rectangle({1.5,0.5},{3.5,2.5})");

    // A single point results in a degenerate box with min == max
    check("BoundingRegion({{0, 0}})", //
        "Rectangle({0,0},{0,0})");

    // Symbolic variables should remain unevaluated in Min and Max wrappers
    check("BoundingRegion({{a, b}, {c, d}})", "Rectangle({Min(a,c),Min(b,d)},{Max(a,c),Max(b,d)})");

    // Structurally invalid data should remain unevaluated
    check("BoundingRegion()", //
        "BoundingRegion()");
    check("BoundingRegion({})", //
        "BoundingRegion({})");
    check("BoundingRegion({1, 2, 3})", //
        "BoundingRegion({1,2,3})");
    check("BoundingRegion({{1, 2}, {3, 4, 5}})", //
        "BoundingRegion({{1,2},{3,4,5}})");
  }

  @Test
  public void testRegionDimension() {
    // Fixed dimension regions
    check("RegionDimension(Point({1, 2}))", //
        "0");
    check("RegionDimension(Line({{0, 0}, {1, 1}}))", //
        "1");
    check("RegionDimension(Circle())", //
        "1");
    check("RegionDimension(Disk())", //
        "2");
    check("RegionDimension(Rectangle())", //
        "2");
    check("RegionDimension(Triangle({{0, 0}, {1, 0}, {0, 1}}))", //
        "2");
    check("RegionDimension(Polygon({{0, 0}, {1, 0}, {1, 1}}))", //
        "2");
    check("RegionDimension(Cylinder())", //
        "3");
    check("RegionDimension(Cone())", //
        "3");

    // Ball and Cuboid take the dimension of their defining coordinate vector
    check("RegionDimension(Ball())", //
        "3");
    check("RegionDimension(Ball({0, 0}, 2))", //
        "2");
    check("RegionDimension(Ball({0, 0, 0, 0}, 2))", //
        "4");
    check("RegionDimension(Cuboid())", //
        "3");
    check("RegionDimension(Cuboid({0, 0}, {1, 2}))", //
        "2");
    check("RegionDimension(Ellipsoid({0, 0, 0}, {1, 2, 3}))", //
        "3");

    // A Sphere is the (n-1)-dimensional surface of an n-ball
    check("RegionDimension(Sphere())", //
        "2");
    check("RegionDimension(Sphere({0, 0, 0}, 2))", //
        "2");
    check("RegionDimension(Sphere({0, 0}, 2))", //
        "1");

    // Simplex and Parallelepiped
    check("RegionDimension(Simplex(2))", //
        "2");
    check("RegionDimension(Simplex({{0, 0}, {1, 0}, {0, 1}}))", //
        "2");
    check("RegionDimension(Parallelepiped({0, 0}, {{1, 0}, {0, 1}}))", //
        "2");
    check("RegionDimension(Annulus({0, 0}, {1, 2}))", //
        "2");

    // an ImplicitRegion loses one dimension per equation, and none to an inequality
    check("RegionDimension(ImplicitRegion(x+y==1,{x,y,z}))", //
        "2");
    check("RegionDimension(ImplicitRegion(x^2+y^2<1,{x,y}))", //
        "2");
    check("RegionDimension(ImplicitRegion(x^2+y^2<1&&x>0,{x,y}))", //
        "2");
    // several equations cut away as many dimensions as they are independent, which is the rank of
    // the system they make up: two planes of the space meet in a line
    check("RegionDimension(ImplicitRegion(x==1&&y==1,{x,y,z}))", //
        "1");
    check("RegionDimension(ImplicitRegion(x==1&&y==1&&z==1,{x,y,z}))", //
        "0");
    check("RegionDimension(ImplicitRegion(x==1&&y==1&&z>0,{x,y,z}))", //
        "1");
    // the same plane written twice is still a plane
    check("RegionDimension(ImplicitRegion(x+y==1&&2*x+2*y==2,{x,y,z}))", //
        "2");
    // equations that contradict each other describe nothing at all, and curved surfaces are not
    // counted together - neither dimension is decided here, and neither is what an Or describes
    check("RegionDimension(ImplicitRegion(x+y==1&&2*x+2*y==3,{x,y,z}))", //
        "RegionDimension(ImplicitRegion(x+y==1&&2*x+2*y==3,{x,y,z}))");
    check("RegionDimension(ImplicitRegion(x^2+y^2==1&&z==0,{x,y,z}))", //
        "RegionDimension(ImplicitRegion(x^2+y^2==1&&z==0,{x,y,z}))");
    check("RegionDimension(ImplicitRegion(x==1||y==1,{x,y,z}))", //
        "RegionDimension(ImplicitRegion(x==1||y==1,{x,y,z}))");

    // a BooleanRegion asking for all of its parts is as thin as the thinnest of them: a box cut by
    // a plane is a surface, two solids meet in a solid
    check("RegionDimension(RegionIntersection(Cube({0.5,0.5,0.5},1), ImplicitRegion(x+y==1,{x,y,z})))", //
        "2");
    check(
        "RegionDimension(RegionIntersection(Ball({0.5,0.5,0.5},0.5),"
            + " RegionIntersection(Cube({0.5,0.5,0.5},1), ImplicitRegion(x+y==1,{x,y,z}))))", //
        "2");
    check("RegionDimension(RegionIntersection(Ball({0,0,0},1), Ball({0,0,1},1)))", //
        "3");
    check("RegionDimension(RegionIntersection(Disk({0,0},2), Disk({0,3},2)))", //
        "2");
    // asking for either part is a union, which is as wide as the widest of them
    check("RegionDimension(BooleanRegion(#1||#2&, {Disk({0,0},1), Circle({3,0},1)}))", //
        "2");
    // implicit parts over the same variables are asked for at once, so their equations are counted
    // together: two planes of the space meet in a line, the same plane twice is still a plane
    check(
        "RegionDimension(BooleanRegion(#1&&#2&, {ImplicitRegion(x+y==1,{x,y,z}),"
            + " ImplicitRegion(x-y==0,{x,y,z})}))", //
        "1");
    check(
        "RegionDimension(BooleanRegion(#1&&#2&, {ImplicitRegion(x+y==1,{x,y,z}),"
            + " ImplicitRegion(2*x+2*y==2,{x,y,z})}))", //
        "2");
    check(
        "RegionDimension(BooleanRegion(#1&&#2&&#3&, {Cube({0.5,0.5,0.5},1),"
            + " ImplicitRegion(x+y==1,{x,y,z}), ImplicitRegion(x-y==0,{x,y,z})}))", //
        "1");
    // parts of different spaces are no region at all, and have no dimension either
    check(
        "RegionDimension(BooleanRegion(#1&&#2&, {ImplicitRegion(x+y==1,{x,y,z}),"
            + " ImplicitRegion(x+y==1,{x,y})}))", //
        "RegionDimension(BooleanRegion(#1&&#2&,{ImplicitRegion(x+y==1,{x,y,z}),ImplicitRegion(x+y=="
            + "\n1,{x,y})}))");
  }

  @Test
  public void testRegionEmbeddingDimension() {
    // Ambient embedding dimension regions
    check("RegionEmbeddingDimension(Disk())", //
        "2");
    check("RegionEmbeddingDimension(Circle({1, 1}, 2))", //
        "2"); // Circle is a 1-D curve embedded in the plane
    check("RegionEmbeddingDimension(Ball())", //
        "3");
    check("RegionEmbeddingDimension(Cuboid())", //
        "3");
    check("RegionEmbeddingDimension(Sphere({0, 0, 0}, 1))", //
        "3"); // Sphere is a 2-D surface embedded in 3-space

    // Line and Point embedding dimensions follow their point coordinates
    check("RegionEmbeddingDimension(Line({{0, 0, 0}, {1, 1, 1}}))", //
        "3");
    check("RegionEmbeddingDimension(Point({1, 2, 3}))", //
        "3");

    // Unevaluated cases
    check("RegionEmbeddingDimension(x)", //
        "RegionEmbeddingDimension(x)");
  }

  /**
   * The surface of a solid mesh is the sum of its faces, a machine number; a mesh in the plane
   * bounds an area and has no surface. The values are the reference implementation's.
   */
  @Test
  public void testSurfaceAreaOfAMesh() {
    checkNumeric("SurfaceArea(ConvexHullMesh({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}))", //
        "2.3660254037844384");
    checkNumeric(
        "SurfaceArea(ConvexHullMesh({{0,0,0},{2,0,0},{0,2,0},{0,0,2},{2,2,2},{2,2,0},{1,1,3}}))", //
        "21.797958971132715");
    check(
        "SurfaceArea(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}))", //
        "6.0");
    check("SurfaceArea(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", //
        "Undefined");
  }

  @Test
  public void testVolume() {
    check(
        "Volume(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}))",
        "1");
    check("Volume(Cylinder({{0, 0, 0}, {1, 1, 1}}, 1/2))", //
        "1/4*Sqrt(3)*Pi");
    check("Volume(Ball({a,b,c}, r))", //
        "4/3*Pi*r^3");
    check("Volume(Cuboid({a,b,c}, {x,y,z}))", //
        "Abs((-a+x)*(-b+y)*(-c+z))");
    check("Volume(Ellipsoid({a,b,c}, {x,y,z}))", //
        "4/3*Pi*x*y*z");
    check("Volume(Ellipsoid({0,0,0}, {3,2,1}))", //
        "8*Pi");

    check("Volume(Cuboid())", "1");
    check("Volume(Cuboid({1, 2, 3}))", "1");
    check("Volume(Cuboid({0, 0, 0}, {2, 3, 4}))", "24");
    check("Volume(Cuboid({a, b, c}, {d, e, f}))", "Abs((-a+d)*(-b+e)*(-c+f))");
    check("Volume(Cuboid({0, 0}, {2, 3}))", "Undefined"); // 2D has no 3-volume

    // Cylinder
    check("Volume(Cylinder())", "2*Pi");
    check("Volume(Cylinder({{0, 0, 0}, {0, 0, 5}}, 2))", "20*Pi");
    check("Volume(Cylinder({{0, 0, 0}, {0, 0, 5}}))", "5*Pi");

    // Cone
    check("Volume(Cone())", "2/3*Pi");
    check("Volume(Cone({{0, 0, 0}, {0, 0, 5}}, 2))", "20/3*Pi");
    check("Volume(Cone({{0, 0, 0}, {0, 0, 5}}))", "5/3*Pi");

    // Ball & Ellipsoid
    check("Volume(Ball({0, 0, 0}, 3))", "36*Pi");
    check("Volume(Ball())", "4/3*Pi");
    check("Volume(Ball({1, 2, 3}))", "4/3*Pi");
    check("Volume(Ball({0, 0, 3}, r))", "4/3*Pi*r^3");
    check("Volume(Ball({0, 0}, 2))", "Undefined");
    check("Volume(Ellipsoid({0, 0, 0}, {1, 2, 3}))", "8*Pi");
    check("Volume(Ellipsoid({0, 0, 0}, {r1, r2, r3}))", //
        "4/3*Pi*r1*r2*r3");
    check("Volume(Ellipsoid({0, 0}, {2, 3}))", //
        "Undefined");

    // Polyhedrons
    check("Volume(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}))", //
        "1/6");
    check("Volume(Tetrahedron({{0,0,0},{2,0,0},{7,3,0},{0,5,1}}))", //
        "1");
    check("Volume(Simplex({{0,0,0},{2,0,0},{0,3,0},{0,0,6}}))", //
        "6");
    check("Volume(Parallelepiped({0,0,0},{{1,0,0},{0,2,0},{0,0,3}}))", //
        "6");

    // Lower dimensional regions
    check("Volume(Sphere({0, 0, 0}, 2))", //
        "Undefined");
    check("Volume(Disk())", //
        "Undefined");
    check("Volume(Triangle({{0, 0}, {1, 0}, {0, 1}}))", //
        "Undefined");
  }

  @Test
  public void testRegionMeasure() {
    // convex hull meshes
    check("RegionMeasure(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", "4");
    check("RegionMeasure(ConvexHullMesh({{0,0},{1,0},{1/2,1}}))", "1/2");
    check(
        "RegionMeasure(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}))",
        "1");
    // 3D Solids -> Volume
    check("RegionMeasure(Ellipsoid({0, 0, 0}, {1, 2, 3}))", "8*Pi");
    check("RegionMeasure(Cuboid({0, 0, 0}, {1, 2, 3}))", "6");
    check("RegionMeasure(Cylinder())", "2*Pi");
    check("RegionMeasure(Cone())", "2/3*Pi");
    check("RegionMeasure(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}))", "1/6");
    check("RegionMeasure(Ball())", "4/3*Pi");
    check("RegionMeasure(Ball({0, 0, 0}, 3))", "36*Pi");
    check("RegionMeasure(Ball({0, 0, 0, 0}, 2))", "8*Pi^2");

    // 2D Solids -> Area
    check("RegionMeasure(Ellipsoid({0, 0}, {2, 3}))", "6*Pi");
    check("RegionMeasure(Disk({0, 0}, 2))", "4*Pi");
    check("RegionMeasure(Disk())", "Pi");
    // the area between the radii 1 and 3
    check("RegionMeasure(Annulus({0, 0}, {1, 3}))", "8*Pi");
    check("RegionMeasure(Rectangle({0, 0}, {2, 3}))", "6");
    check("RegionMeasure(Triangle({{0, 0}, {1, 0}, {0, 1}}))", "1/2");
    check("RegionMeasure(Polygon({{0, 0}, {2, 0}, {2, 2}, {0, 2}}))", "4");
    check("RegionMeasure(Simplex({{0,0},{2,0},{0,2}}))", "2");
    check("RegionMeasure(Ball({1, 1}))", "Pi");
    check("RegionMeasure(Sphere({0, 0, 0}, 2))", "16*Pi"); // Surface Area

    // 1D Curves -> Length
    check("RegionMeasure(Circle({0, 0}, 2))", "4*Pi");
    check("RegionMeasure(Line({{0, 0}, {3, 4}}))", "5");

    // 0D -> Point counting
    check("RegionMeasure(Point({1, 2}))", "1");
    check("RegionMeasure(Point({{1, 2}, {3, 4}}))", "2");
  }

  @Test
  public void testRegionCentroid() {
    check("RegionCentroid(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", "{1,1}");
    check(
        "RegionCentroid(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}))",
        "{1/2,1/2,1/2}");
    check("RegionCentroid(Point({3, 4}))", "{3,4}");
    check("RegionCentroid(Disk())", "{0,0}");
    check("RegionCentroid(Disk({3, 4}, 2))", "{3,4}");
    check("RegionCentroid(Disk({a, b}, r))", "{a,b}");
    check("RegionCentroid(Rectangle())", "{1/2,1/2}");
    check("RegionCentroid(Rectangle({0, 0}, {2, 3}))", "{1,3/2}");
    check("RegionCentroid(Rectangle({a, b}, {c, d}))", //
        "{1/2*(a+c),1/2*(b+d)}");
    check("RegionCentroid(Triangle({{0, 0}, {1, 0}, {0, 1}}))", "{1/3,1/3}");
    check("RegionCentroid(Polygon({{0, 0}, {1, 0}, {1, 1}, {0, 1}}))", "{1/2,1/2}");
    check("RegionCentroid(Polygon({{0, 0}, {2, 0}, {3, 1}, {1, 1}}))", "{3/2,1/2}");
    check("RegionCentroid(Line({{0, 0}, {1, 1}}))", "{1/2,1/2}");
    check("RegionCentroid(Ball({1, 2, 3}, 5))", "{1,2,3}");
    check("RegionCentroid(Circle({2, 3}, 1))", "{2,3}");
    check("RegionCentroid(Ellipsoid({1, 2}, {3, 4}))", "{1,2}");
    check("RegionCentroid(Tetrahedron({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}))", "{1/4,1/4,1/4}");
    check("RegionCentroid(foo)", "RegionCentroid(foo)");

    // the centroid of a cone lies a quarter of the way from the base disk to the apex
    check("RegionCentroid(Cone())", //
        "{0,0,-1/2}");
    check("RegionCentroid(Cone({{0,0,0},{0,0,4}},1))", //
        "{0,0,1}");
    check("RegionCentroid(Cylinder())", //
        "{0,0,0}");
    check("RegionCentroid(Cylinder({{0,0,0},{0,0,4}},1))", //
        "{0,0,2}");
    check("RegionCentroid(Annulus({0,0},{1,2}))", //
        "{0,0}");
    check("RegionCentroid(Annulus({3,4},{1,2}))", //
        "{3,4}");
    check("RegionCentroid(Parallelepiped({0,0,0},{{1,0,0},{0,2,0},{0,0,4}}))", //
        "{1/2,1,2}");
    check("RegionCentroid(Simplex(2))", //
        "{1/3,1/3}");
    check("RegionCentroid(Simplex(3))", //
        "{1/4,1/4,1/4}");
    check("RegionCentroid(RegularPolygon({5,6},2,4))", //
        "{5,6}");
    check("RegionCentroid(Interval({1,5}))", //
        "{3}");
    // the empty region has no center of mass
    check("RegionCentroid(EmptyRegion(2))", //
        "{}");
    // a planar polygon which is embedded in three dimensions
    check("RegionCentroid(Polygon({{0,0,0},{1,0,0},{0,1,0}}))", //
        "{1/3,1/3,0}");
    check("RegionCentroid(Polygon({{0,0,0},{4,0,0},{4,3,0},{0,3,0}}))", //
        "{2,3/2,0}");
    // Parallelepiped without the spanning vectors stays unevaluated
    check("RegionCentroid(Parallelepiped({0,0,0}))", //
        "RegionCentroid(Parallelepiped({0,0,0}))");

    // options
    check("RegionCentroid(Disk({a,b},r), Assumptions->r>0)", //
        "{a,b}");
  }

  @Test
  public void testRegionBounds() {
    check("RegionBounds(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", "{{0,2},{0,2}}");
    check("RegionBounds(HalfLine({{0, 0}, {1, 1}}))", //
        "{{0,Infinity},{0,Infinity}}");
    check("RegionBounds(HalfLine({{0, 0}, {-1, -1}}))", //
        "{{-Infinity,0},{-Infinity,0}}");
    check("RegionBounds(HalfLine({{0, 0}, {1, 0}}))", //
        "{{0,Infinity},{0,0}}");
    check("RegionBounds(Line({{0, 0}, {1, 1}}))", //
        "{{0,1},{0,1}}");
    check("RegionBounds(Line({{0, 0}, {1, 1}, {2, -1}}))", //
        "{{0,2},{-1,1}}");

    check("RegionBounds(Disk())", //
        "{{-1,1},{-1,1}}");

    check("RegionBounds(Disk({1, 2}, 3))", //
        "{{-2,4},{-1,5}}");
    check("RegionBounds(Circle({1, 1}, 2))", //
        "{{-1,3},{-1,3}}");
    check("RegionBounds(Ball({0, 0, 0}, 2))", //
        "{{-2,2},{-2,2},{-2,2}}");
    check("RegionBounds(Rectangle({0, 0}, {2, 3}))", //
        "{{0,2},{0,3}}");
    check("RegionBounds(Triangle({{0, 0}, {4, 0}, {1, 3}}))", //
        "{{0,4},{0,3}}");
  }

  @Test
  public void testRegionMember() {
    check("RegionMember(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}), {1,1})", "True");
    check("RegionMember(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}), {3,1})", "False");
    check(
        "RegionMember(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}), {0.5,0.5,0.5})",
        "True");
    check(
        "RegionMember(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}), {2,0.5,0.5})",
        "False");
    check("RegionMember(Disk({0, 0}, 1), {0.5, 0.5})", "True");
    check("RegionMember(Disk({0, 0}, 1), {1, 0})", "True");
    check("RegionMember(Disk({0, 0}, 1), {2, 0})", "False");
    check("RegionMember(Disk(), {0.3, 0.3})", "True");
    check("RegionMember(Ball({0, 0, 0}, 1), {0.5, 0.5, 0.5})", "True");
    check("RegionMember(Rectangle({0, 0}, {2, 3}), {1, 1})", "True");
    check("RegionMember(Rectangle({0, 0}, {2, 3}), {3, 1})", "False");

    // Boundaries
    check("RegionMember(Circle({0, 0}, 1), {1, 0})", "True");
    check("RegionMember(Circle({0, 0}, 1), {0.5, 0.5})", "False");

    // Polygons
    check("RegionMember(Triangle({{0, 0}, {4, 0}, {0, 3}}), {1, 1})", "True");
    check("RegionMember(Triangle({{0, 0}, {4, 0}, {0, 3}}), {3, 3})", "False");
    check("RegionMember(Polygon({{0, 0}, {4, 0}, {4, 4}, {2, 1}, {0, 4}}), {2, 3})", "False");

    // for a point with symbolic coordinates the membership condition itself is the result
    check("RegionMember(Disk(), {x,y})", //
        "x^2+y^2<=1");
    check("RegionMember(Ball(), {x,y,z})", //
        "x^2+y^2+z^2<=1");
    check("RegionMember(Circle(), {x,y})", //
        "x^2+y^2==1");
    check("RegionMember(Ellipsoid({0,0},{2,3}), {x,y})", //
        "x^2/4+y^2/9<=1");
    check("RegionMember(Rectangle({0,0},{2,3}), {x,y})", //
        "0<=x&&x<=2&&0<=y&&y<=3");
    check("RegionMember(Cuboid(), {x,y,z})", //
        "0<=x&&x<=1&&0<=y&&y<=1&&0<=z&&z<=1");
    check("RegionMember(Simplex(2), {x,y})", //
        "x>=0&&y>=0&&x+y<=1");
    check("RegionMember(Triangle({{0,0},{1,0},{0,1}}), {x,y})", //
        "x>=0&&y>=0&&x+y<=1");
    check("RegionMember(Annulus({0,0},{1,2}), {x,y})", //
        "1<=x^2+y^2&&x^2+y^2<=4");
    check("RegionMember(HalfSpace({1,1},1), {x,y})", //
        "x+y<=1");
    check("RegionMember(Interval({1,5}), {x})", //
        "1<=x&&x<=5");
    check("RegionMember(Point({1,2}), {x,y})", //
        "x==1&&y==2");
    check("RegionMember(Parallelogram(), {x,y})", //
        "0<=x-y&&x-y<=1&&0<=y&&y<=1");
    // a cylinder is a tube of constant radius, the radius of a cone shrinks towards the apex
    check("RegionMember(Cylinder(), {x,y,z})", //
        "z>=-1&&z<=1&&x^2+y^2<=1");
    check("RegionMember(Cone(), {x,y,z})", //
        "z>=-1&&z<=1&&x^2+y^2<=(1/2-z/2)^2");
    // collinearity, with the segment and the half line bounded by their projection parameter
    check("RegionMember(InfiniteLine({{0,0},{1,1}}), {x,y})", //
        "x==y");
    check("RegionMember(HalfLine({{0,0},{1,1}}), {x,y})", //
        "x==y&&x+y>=0");
    check("RegionMember(Line({{0,0},{1,1}}), {x,y})", //
        "x==y&&0<=x+y&&x+y<=2");

    // numeric points decide the condition
    check("RegionMember(Simplex(2), {1/4,1/4})", //
        "True");
    check("RegionMember(Simplex(3), {1/4,1/4,1/4})", //
        "True");
    check("RegionMember(Simplex(2), {1,1})", //
        "False");
    check("RegionMember(Cone(), {0,0,0})", //
        "True");
    check("RegionMember(Cone(), {9/10,0,0})", //
        "False");
    check("RegionMember(Cylinder(), {9/10,0,0})", //
        "True");
    check("RegionMember(Line({{0,0},{2,2}}), {1,1})", //
        "True");
    check("RegionMember(Line({{0,0},{2,2}}), {1,0})", //
        "False");
    check("RegionMember(HalfLine({{0,0},{1,1}}), {-1,-1})", //
        "False");
    check("RegionMember(HalfLine({{0,0},{1,1}}), {3,3})", //
        "True");
    check("RegionMember(Point({{1,2},{3,4}}), {3,4})", //
        "True");
    check("RegionMember(Annulus({0,0},{1,2}), {3/2,0})", //
        "True");
    check("RegionMember(Annulus({0,0},{1,2}), {1/2,0})", //
        "False");
    check("RegionMember(Parallelepiped({0,0,0},{{1,0,0},{0,1,0},{0,0,1}}), {1/2,1/2,1/2})", //
        "True");
    check("RegionMember(SphericalShell({0,0,0},{1,2}), {3/2,0,0})", //
        "True");
    check("RegionMember(EmptyRegion(2), {0,0})", //
        "False");
    check("RegionMember(FullRegion(2), {0,0})", //
        "True");

    // a convex outline is the intersection of the half planes of its edges; collinear edges bound
    // the same half plane and are listed once
    check("RegionMember(Polygon({{0,0},{4,0},{4,3},{0,3}}), {x,y})", //
        "y>=0&&x<=4&&y<=3&&x>=0");
    check("RegionMember(Polygon({{0,0},{2,0},{4,0},{4,3},{0,3}}), {x,y})", //
        "y>=0&&x<=4&&y<=3&&x>=0");
    // a clockwise outline gives the same region
    check("RegionMember(Polygon({{0,0},{0,3},{4,3},{4,0}}), {x,y})", //
        "x>=0&&y<=3&&x<=4&&y>=0");
    // a non convex outline is cut into ear triangles
    check("RegionMember(Polygon({{0,0},{4,0},{4,4},{2,1},{0,4}}), {x,y})", //
        "(x<=4&&3*x-2*y>=4&&x+2*y>=4)||(y>=0&&-x-2*y>=-4&&x-2*y>=0)||(-x+2*y>=0&&-3*x-2*y>=-\n"
            + "8&&x>=0)");
    // a self intersecting outline is declined rather than answered wrongly
    check("RegionMember(Polygon({{0,0},{2,2},{2,0},{0,2}}), {x,y})", //
        "RegionMember(Polygon({{0,0},{2,2},{2,0},{0,2}}),{x,y})");

    // sectors: the polar angle of the point is measured relative to the start of the sector
    check("RegionMember(Disk({0,0},1,{0,Pi/2}), {1/2,1/2})", //
        "True");
    check("RegionMember(Disk({0,0},1,{0,Pi/2}), {-1/2,1/2})", //
        "False");
    // the center belongs to a disk sector but not to an arc
    check("RegionMember(Disk({0,0},1,{0,Pi/2}), {0,0})", //
        "True");
    check("RegionMember(Circle({0,0},1,{0,Pi/2}), {0,0})", //
        "False");
    check("RegionMember(Circle({0,0},1,{0,Pi/2}), {1,0})", //
        "True");
    // a range which crosses the negative x axis is handled
    check("RegionMember(Disk({0,0},1,{3*Pi/4,5*Pi/4}), {-1/2,0})", //
        "True");
    check("RegionMember(Disk({0,0},1,{3*Pi/4,5*Pi/4}), {1/2,0})", //
        "False");
    // a full turn is the whole disk
    check("RegionMember(Disk({0,0},1,{0,2*Pi}), {-1/2,-1/2})", //
        "True");
    check("RegionMember(Annulus({0,0},{1,2},{0,Pi/2}), {3/2,0})", //
        "True");
    check("RegionMember(Annulus({0,0},{1,2},{0,Pi/2}), {-3/2,0})", //
        "False");
  }

  @Test
  public void testReversedAngleRangeSectors() {
    // a range which runs backwards is the same sector as the range running forwards
    check("RegionMeasure(Disk({1,1}, 3, {2*Pi/3, Pi/3}))", //
        "3/2*Pi");
    check("RegionMeasure(Disk({1,1}, 3, {Pi/3, 2*Pi/3}))", //
        "3/2*Pi");
    check("Area(Disk({0,0}, 2, {Pi/2, 0}))", //
        "Pi");
    check("RegionMeasure(Disk({0,0}, {2,5}, {Pi/2, 0}))", //
        "5/2*Pi");
    check("Perimeter(Disk({0,0}, 2, {Pi/2, 0}))", //
        "4+Pi");
    check("Perimeter(Disk({0,0}, 2, {0, Pi/2}))", //
        "4+Pi");
    check("RegionCentroid(Disk({0,0}, 2, {Pi/2, 0}))", //
        "{8/(3*Pi),8/(3*Pi)}");
    check("RegionCentroid(Disk({0,0}, 2, {0, Pi/2}))", //
        "{8/(3*Pi),8/(3*Pi)}");
    check("RegionMember(Disk({0,0}, 2, {Pi/2, 0}), {1/3,1/3})", //
        "True");
    check("RegionMember(Disk({0,0}, 2, {Pi/2, 0}), {-1/3,1/3})", //
        "False");

    // arcs
    check("ArcLength(Circle({0,0}, 2, {Pi/2, 0}))", //
        "Pi");
    check("RegionMeasure(Circle({0,0}, 2, {Pi/2, 0}))", //
        "Pi");
    check("RegionCentroid(Circle({0,0}, 2, {Pi/2, 0}))", //
        "{4/Pi,4/Pi}");
    // an elliptical arc which runs backwards has a positive length
    check("ArcLength(Circle({0,0}, {3,5}, {Pi/2, 0})) - ArcLength(Circle({0,0}, {3,5}, {0, Pi/2}))", //
        "0");
    check("N(ArcLength(Circle({0,0}, {3,5}, {Pi/2, 0})) - 5*EllipticE(16/25))", //
        "0.0");

    // annulus sectors
    check("RegionMeasure(Annulus({0,0}, {2,3}, {Pi/2, 0}))", //
        "5/4*Pi");
    check("RegionCentroid(Annulus({0,0}, {2,3}, {Pi/2, 0}))", //
        "{76/(15*Pi),76/(15*Pi)}");
  }

  @Test
  public void testFullTurnSectors() {
    // a full turn or more is the whole disk or circle, counted once
    check("ArcLength(Circle({0,0}, 3, {0, 2*Pi}))", //
        "6*Pi");
    check("ArcLength(Circle({0,0}, 3, {2*Pi, 0}))", //
        "6*Pi");
    check("Perimeter(Disk({0,0}, 3, {0, 2*Pi}))", //
        "6*Pi");
    check("RegionCentroid(Disk({4,5}, 3, {0, 5*Pi/2}))", //
        "{4,5}");
    check("Area(Annulus({0,0}, {2,3}, {0, 8}))", //
        "5*Pi");
    check("Perimeter(Annulus({0,0}, {2,3}, {0, 8}))", //
        "10*Pi");
    check("RegionCentroid(Annulus({4,5}, {2,3}, {0, 8}))", //
        "{4,5}");
    // the centroid of an elliptical arc and of a symbolic sector is left unevaluated
    check("RegionCentroid(Circle({0,0}, {3,5}, {0, Pi/2}))", //
        "RegionCentroid(Circle({0,0},{3,5},{0,Pi/2}))");
    check("RegionCentroid(Disk({0,0}, s, {p, q}))", //
        "RegionCentroid(Disk({0,0},s,{p,q}))");
  }

  @Test
  public void testRegionMemberFormulaRegions() {
    // ImplicitRegion is defined by its condition, so membership is that condition with the
    // coordinates substituted
    check("RegionMember(ImplicitRegion(x^2+y^2<=1, {x,y}), {1/2,1/2})", //
        "True");
    check("RegionMember(ImplicitRegion(x^2+y^2<=1, {x,y}), {2,2})", //
        "False");
    check("RegionMember(ImplicitRegion(x^2+y^2<=1, {x,y}), {a,b})", //
        "a^2+b^2<=1");
    // a variable may carry its own bounds
    check("RegionMember(ImplicitRegion(x^2<=4, {{x,0,3}}), {1})", //
        "True");
    check("RegionMember(ImplicitRegion(x^2<=4, {{x,0,3}}), {3})", //
        "False");

    // a Boolean combination of regions combines their membership conditions
    check("RegionMember(RegionUnion(Disk({0,0},1), Disk({3,0},1)), {3,0})", //
        "True");
    check("RegionMember(RegionUnion(Disk({0,0},1), Disk({3,0},1)), {3/2,0})", //
        "False");
    check("RegionMember(RegionIntersection(Disk({0,0},1), Disk({1,0},1)), {1/2,0})", //
        "True");
    check("RegionMember(RegionIntersection(Disk({0,0},1), Disk({3,0},1)), {1/2,0})", //
        "False");
    check("RegionMember(RegionDifference(Disk({0,0},2), Disk({0,0},1)), {3/2,0})", //
        "True");
    check("RegionMember(RegionDifference(Disk({0,0},2), Disk({0,0},1)), {1/2,0})", //
        "False");
    check("RegionMember(RegionSymmetricDifference(Disk({0,0},1), Disk({1,0},1)), {-1/2,0})", //
        "True");
    check("RegionMember(RegionSymmetricDifference(Disk({0,0},1), Disk({1,0},1)), {1/2,0})", //
        "False");
    check("RegionMember(RegionUnion(Disk(), Disk({3,0},1)), {x,y})", //
        "x^2+y^2<=1||(3-x)^2+y^2<=1");
  }

  @Test
  public void testConstantRegionQ() {
    check("ConstantRegionQ(Disk({0,0},2))", //
        "True");
    check("ConstantRegionQ(Disk({0,0},r))", //
        "False");
    check("ConstantRegionQ(Triangle({{0,0},{1,0},{0,1}}))", //
        "True");
    check("ConstantRegionQ(ImplicitRegion(x^2+y^2<=1, {x,y}))", //
        "True");
    // the variables of the formula are bound by the region, a free parameter is not
    check("ConstantRegionQ(ImplicitRegion(x^2+y^2<=r, {x,y}))", //
        "False");
    check("ConstantRegionQ(RegionUnion(Disk(), Disk({3,0},1)))", //
        "True");
    check("ConstantRegionQ(42)", //
        "False");
    check("ConstantRegionQ(foo)", //
        "False");
  }

  @Test
  public void testFullRegion() {
    check("RegionDimension(FullRegion(3))", //
        "3");
    check("RegionEmbeddingDimension(FullRegion(3))", //
        "3");
    check("RegionMember(FullRegion(2), {5,5})", //
        "True");
    check("Area(FullRegion(2))", //
        "Infinity");
    check("Volume(FullRegion(3))", //
        "Infinity");
    check("RegionMeasure(FullRegion(3))", //
        "Infinity");
    check("BoundedRegionQ(FullRegion(2))", //
        "False");
    check("RegionCentroid(FullRegion(2))", //
        "{Indeterminate,Indeterminate}");
  }

  @Test
  public void testRegionQBoundedRegionQSameHeads() {
    check("RegionQ(FullRegion(3))", //
        "True");
    check("BoundedRegionQ(FullRegion(3))", //
        "False");
    check("{RegionQ(HalfSpace({1,1,0},{0,0,4})), BoundedRegionQ(HalfSpace({1,1,0},{0,0,4}))}", //
        "{True,False}");
    // a pyramid over the unit square given only by its faces
    check("BoundedRegionQ(Polyhedron({{{0,0,0},{1,0,0},{1,1,0},{0,1,0}},{{0,0,0},{1,0,0},{0,0,3}},"
        + "{{1,0,0},{1,1,0},{0,0,3}},{{1,1,0},{0,1,0},{0,0,3}},{{0,1,0},{0,0,0},{0,0,3}}}))", //
        "True");
    check("BoundedRegionQ(Annulus({2,-1},{1,3}))", //
        "True");
    check("BoundedRegionQ(foo(1,2))", //
        "BoundedRegionQ(foo(1,2))");
  }

  @Test
  public void testFormulaRegionDimensions() {
    check("RegionEmbeddingDimension(ImplicitRegion(x^2+y^2<=1, {x,y}))", //
        "2");
    check("RegionDimension(ParametricRegion({r*Cos(t), r*Sin(t)}, {r,t}))", //
        "2");
    check("RegionEmbeddingDimension(ParametricRegion({r*Cos(t), r*Sin(t)}, {r,t}))", //
        "2");
    check("RegionEmbeddingDimension(RegionUnion(Disk(), Disk({3,0},1)))", //
        "2");
  }

  @Test
  public void testRegionMemberFunction() {
    // RegionMember(region) is the membership test as a reusable function object
    check("Head(RegionMember(Disk()))", //
        "RegionMemberFunction");
    check("RegionMember(Disk())", //
        "RegionMemberFunction(Disk({0,0}))");
    check("RegionMember(Disk())[{0,0}]", //
        "True");
    check("RegionMember(Disk())[{2,2}]", //
        "False");
    // a list of points is tested point by point
    check("RegionMember(Disk())[{{0,0},{2,2}}]", //
        "{True,False}");
    check("RegionMember(Ball({0,0,0},2))[{{1,1,1},{2,2,2}}]", //
        "{True,False}");
    check("RegionMember(Disk())[{x,y}]", //
        "x^2+y^2<=1");
  }

  @Test
  public void testRegionDistance() {
    check("RegionDistance(Disk({0, 0}, 1), {3, 0})", "2");
    check("RegionDistance(Disk({0, 0}, 2), {3, 4})", "3");
    check("RegionDistance(Disk({0, 0}, 1), {0.5, 0})", "0");
    check("RegionDistance(Point({0, 0}), {3, 4})", "5");
    check("RegionDistance(Circle({0, 0}, 1), {0.5, 0})", "0.5");
    check("RegionDistance(Circle({0, 0}, 1), {3, 0})", "2");
    check("RegionDistance(Rectangle({0, 0}, {2, 2}), {3, 1})", "1");
    check("RegionDistance(Rectangle({0, 0}, {2, 2}), {3, 3})", "Sqrt(2)");
    check("RegionDistance(Line({{0, 0}, {4, 0}}), {2, 5})", "5");
    check("RegionDistance(Triangle({{0, 0}, {4, 0}, {0, 3}}), {5, 5})", "23/5");

    // SignedRegionDistance
    check("SignedRegionDistance(Disk({0, 0}, 1), {3, 0})", "2");
    check("SignedRegionDistance(Disk({0, 0}, 1), {0.5, 0})", "-0.5");
    check("SignedRegionDistance(Disk({0, 0}, 1), {0, 0})", "-1");
    check("SignedRegionDistance(Disk({0, 0}, 1), {1, 0})", "0");
    check("SignedRegionDistance(Rectangle({0, 0}, {4, 2}), {1, 1})", "-1");
    check("SignedRegionDistance(Rectangle({0, 0}, {2, 2}), {3, 3})", "Sqrt(2)");
    check("SignedRegionDistance(Triangle({{0, 0}, {4, 0}, {0, 3}}), {1, 1})", "-1");
  }

  @Test
  public void testRegionDisplayWrapper() {
    // a region wrapped in Region(...) is measured like the region itself
    check("Area(Region(Disk({0,0},2)))", //
        "4*Pi");
    check("Area(Region(Disk({1,-1},3)))", //
        "9*Pi");
    check("Perimeter(Region(Rectangle({0,0},{2,3})))", //
        "10");
    check("RegionMeasure(Region(Line({{0,0},{3,4}})))", //
        "5");
    check("RegionCentroid(Region(Rectangle({0,0},{4,2})))", //
        "{2,1}");
    check("RegionDimension(Region(Disk()))", //
        "2");
    check("RegionEmbeddingDimension(Region(Ball()))", //
        "3");
    check("SurfaceArea(Region(Sphere()))", //
        "4*Pi");
    check("Volume(Region(Ball({0,0,0},3)))", //
        "36*Pi");
    check("RegionDistance(Region(Disk()), {3,0})", //
        "2");
    check("SignedRegionDistance(Region(Disk({0,0},2)), {0,1})", //
        "-1");
    check("RegionNearest(Region(Disk({0,0},2)), {0,5})", //
        "{0,2}");
    check("RegionQ(Region(Ball()))", //
        "True");
    check("BoundedRegionQ(Region(Rectangle()))", //
        "True");
    check("ConstantRegionQ(Region(Disk({0,0},3)))", //
        "True");
    check("RegionWithin(Region(Disk({0,0},5)), Region(Disk({1,1},1)))", //
        "True");
    check("RegionBounds(Region(Rectangle({1,2},{4,7})))", //
        "{{1,4},{2,7}}");

    // multi-point Point regions
    check("RegionDistance(Point({{0,0},{5,0}}), {4,0})", //
        "1");
    check("RegionNearest(Point({{0,0},{5,0}}), {4,1})", //
        "{5,0}");
    check("RegionMeasure(Point({{1,2},{3,4},{5,6}}))", //
        "3");
    check("RegionWithin(Disk({0,0},2), Point({{0,0},{1,1}}))", //
        "True");
    check("RegionWithin(Disk({0,0},2), Point({{0,0},{3,1}}))", //
        "False");

    // a planar capsule is a stadium
    check("Area(CapsuleShape({{0,0},{2,0}},1))", //
        "4+Pi");
    check("Perimeter(CapsuleShape({{0,0},{2,0}},1))", //
        "4+2*Pi");
    check("Area(StadiumShape({{0,0},{2,0}},1))", //
        "4+Pi");
  }

  @Test
  public void testDelaunayVoronoiPoints() {
    // the triangles are oriented counterclockwise, smallest index first
    // a thin triangle at the convex hull, (-5,-1), (2,1), (5,2), is part of the triangulation
    check("pts={{-5,-1},{-5,-2},{-3,-1},{2,1},{0,-5},{-1,-4},{-3,-2},{0,-3},{5,2}};"
        + "{Area(DelaunayMesh(pts)), Length(MeshCells(DelaunayMesh(pts), 2))}", //
        "{30,12}");
    check("MeshCells(DelaunayMesh({{0,0},{3,0},{0,2}}), 2)", //
        "{Polygon({1,2,3})}");
    check("MeshCells(DelaunayMesh({{0,0},{0,2},{3,0}}), 2)", //
        "{Polygon({1,3,2})}");
    check("MeshCellCount(DelaunayMesh({{0,0},{4,0},{4,3},{0,3},{2,1}}), 2)", //
        "4");
    // non numeric or non planar points
    check("DelaunayMesh({{0,0},{1,a},{2,0}})", //
        "DelaunayMesh({{0,0},{1,a},{2,0}})");
    check("DelaunayMesh({{0,0,0},{1,0,0},{0,1,0}})", //
        "DelaunayMesh({{0,0,0},{1,0,0},{0,1,0}})");
    check("VoronoiMesh({{0,0},{1,b},{2,0}})", //
        "EmptyRegion(2)");
    check("VoronoiMesh({{0,0},{1,0,0}})", //
        "EmptyRegion(2)");
    check("MeshCellCount(VoronoiMesh({{0,0},{3,0},{0,3},{3,3}}), 2)", //
        "4");
  }

  @Test
  public void testRegionNearest() {
    check("RegionNearest(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}), {5,1})", //
        "{2,1}");
    check("RegionNearest(x, y)", //
        "RegionNearest(x,y)");

    // Disks project outside to boundary, inside return itself
    check("RegionNearest(Disk({0, 0}, 1), {3, 0})", //
        "{1,0}");
    check("RegionNearest(Disk({0, 0}, 2), {3, 4})", //
        "{6/5,8/5}");
    check("RegionNearest(Disk({0, 0}, 1), {0.5, 0})", //
        "{0.5,0}");

    // Points and Balls
    check("RegionNearest(Point({2, 3}), {5, 7})", //
        "{2,3}");
    check("RegionNearest(Ball({0, 0, 0}, 1), {0, 0, 3})", //
        "{0,0,1}");

    // Circles strictly map to their perimeter
    check("RegionNearest(Circle({0, 0}, 1), {3, 4})", //
        "{3/5,4/5}");

    // Rectangles clamp nearest coordinates
    check("RegionNearest(Rectangle({0, 0}, {2, 2}), {3, 1})", //
        "{2,1}");
    check("RegionNearest(Rectangle({0, 0}, {2, 2}), {3, 3})", //
        "{2,2}");
    check("RegionNearest(Rectangle({0, 0}, {2, 2}), {1, 1})", //
        "{1,1}");

    // Line segments strictly limit bounds to start/end nodes
    check("RegionNearest(Line({{0, 0}, {2, 2}}), {2, 0})", //
        "{1,1}");
    check("RegionNearest(Line({{0, 0}, {4, 0}}), {2, 5})", //
        "{2,0}");
    check("RegionNearest(Line({{0, 0}, {4, 0}}), {-1, 3})", //
        "{0,0}");
    check("RegionNearest(Line({{0, 0}, {3, 3}}), {3, 0})", //
        "{3/2,3/2}");
    check("RegionNearest(Line({{0, 0, 0}, {2, 2, 2}}), {2, 0, 0})", //
        "{2/3,2/3,2/3}");

    // Polylines snap to nearest active segmented path
    check("RegionNearest(Line({{0, 0}, {2, 0}, {2, 2}}), {3, 1})", //
        "{2,1}");

    // Boundary resolving algorithms for non-member paths
    check("RegionNearest(Triangle({{0, 0}, {4, 0}, {0, 3}}), {1, 1})", //
        "{1,1}");
    check("RegionNearest(Triangle({{0, 0}, {4, 0}, {0, 3}}), {5, 5})", //
        "{56/25,33/25}");
    check("RegionNearest(Triangle({{0, 0}, {4, 0}, {0, 3}}), {-1, -1})", //
        "{0,0}");

    // Polygons operate securely with interior checks falling to perimeter mapping
    check("RegionNearest(Polygon({{0,0},{2,0},{2,2},{0,2}}), {3, 1})", //
        "{2,1}");
  }

  @Test
  public void testRegionNearestFunction() {
    // 1. Create the function representation
    check("f = RegionNearestFunction(Rectangle({0, 0}, {2, 2}))", //
        "RegionNearestFunction(Rectangle({0,0},{2,2}))");

    // 2. Apply the pre-calculated DataExpr to a point
    check("f({3, 1})", //
        "{2,1}");

    // 3. Apply to an interior point
    check("f({1, 1})", //
        "{1,1}");

    // 4. Test inline immediate application
    check("RegionNearest(Disk({0, 0}, 1))[{3, 0}]", //
        "{1,0}");

    // 5. Test 1D/2D nested structures
    check("rnf = RegionNearest(Line({{0, 0}, {4, 0}})); rnf({2, 5})", //
        "{2,0}");
  }

  @Test
  public void testRegionWithin() {
    // Identity evaluations short-circuit immediately
    check("RegionWithin(Disk({0, 0}, 2), Disk({0, 0}, 2))", //
        "True");
    check("RegionWithin(Rectangle(), Rectangle())", //
        "True");

    // Circular/Spherical Bounding (Norm(c1 - c2) + r2 <= r1)
    check("RegionWithin(Disk({0, 0}, 5), Disk({0, 0}, 2))", //
        "True");
    check("RegionWithin(Disk({0, 0}, 2), Disk({0, 0}, 5))", //
        "False");
    check("RegionWithin(Disk({0, 0}, 5), Disk({2, 0}, 2))", //
        "True");
    check("RegionWithin(Disk({0, 0}, 5), Disk({4, 0}, 2))", //
        "False");
    check("RegionWithin(Ball({0, 0, 0}, 5), Ball({1, 0, 0}, 2))", //
        "True");

    // Rectangular/Cuboid Bounding (min1 <= min2 && max2 <= max1)
    check("RegionWithin(Rectangle({0, 0}, {5, 5}), Rectangle({1, 1}, {2, 2}))", //
        "True");
    check("RegionWithin(Rectangle({1, 1}, {2, 2}), Rectangle({0, 0}, {5, 5}))", //
        "False");
    check("RegionWithin(Rectangle({0, 0}, {3, 3}), Rectangle({2, 2}, {4, 4}))", //
        "False");
    check("RegionWithin(Cuboid({0, 0, 0}, {5, 5, 5}), Cuboid({1, 1, 1}, {2, 2, 2}))", //
        "True");

    // Single Points and Point Collections fallback reliably to RegionMember
    check("RegionWithin(Disk(), Point({0.5, 0.5}))", //
        "True");
    check("RegionWithin(Disk(), Point({2, 0}))", //
        "False");
    check("RegionWithin(Rectangle(), Point({{0.5, 0.5}, {0.1, 0.1}}))", //
        "True");
    check("RegionWithin(Rectangle(), Point({{0.5, 0.5}, {2, 2}}))", //
        "False");

    // Complex Vertex geometries securely bounding inside Convex Regions
    check("RegionWithin(Rectangle(), Line({{0.1, 0.1}, {0.9, 0.9}}))", //
        "True");
    check("RegionWithin(Rectangle(), Line({{0.1, 0.1}, {2, 2}}))", //
        "False");
    check("RegionWithin(Disk(), Triangle({{0, 0}, {0.5, 0}, {0, 0.5}}))", //
        "True");
    check("RegionWithin(Disk(), Triangle({{0, 0}, {2, 0}, {0, 2}}))", //
        "False");
    check("RegionWithin(Rectangle(), Polygon({{0.1, 0.1}, {0.9, 0.1}, {0.5, 0.9}}))", //
        "True");
  }

  @Test
  public void testRegionWithinFullAndEmptyRegion() {
    // the whole space contains every region of its dimension
    check("Map(RegionWithin(FullRegion(2),#)&,{Disk({1,2},3),Circle(),Line({{0,0},{1,4}}),EmptyRegion(2),FullRegion(2),HalfPlane({{0,0},{1,0}},{0,1})})", //
        "{True,True,True,True,True,True}");
    check("{RegionWithin(FullRegion(3),Ball({1,2,3},4)),RegionWithin(FullRegion(1),Interval({1,2})),RegionWithin(FullRegion(2),Point({1,2}))}", //
        "{True,True,True}");
    // no bounded region contains the whole space
    check("{RegionWithin(Disk(),FullRegion(2)),RegionWithin(Cuboid(),FullRegion(3)),RegionWithin(EmptyRegion(2),FullRegion(2))}", //
        "{False,False,False}");
    // every region contains the empty region, which contains no other region
    check("{RegionWithin(Disk(),EmptyRegion(2)),RegionWithin(Line({{0,0},{1,4}}),EmptyRegion(2)),RegionWithin(EmptyRegion(2),Disk()),RegionWithin(EmptyRegion(3),Ball())}", //
        "{True,True,False,False}");
    // the dimensions are different
    check("{RegionWithin(FullRegion(3),Disk()),RegionWithin(Disk(),EmptyRegion(3))}", //
        "{RegionWithin(FullRegion(3),Disk({0,0})),RegionWithin(Disk({0,0}),EmptyRegion(3))}");
  }

  @Test
  public void testRegionWithinUnboundedOrEmpty() {
    // an unbounded region may be the whole space
    check("Map(FreeQ(RegionWithin(#,FullRegion(1)),False)&,{Interval({-Infinity,Infinity}),Interval({-Infinity,3},{2,Infinity}),Line({{-Infinity},{Infinity}})})", //
        "{True,True,True}");
    check("Map(FreeQ(RegionWithin(#,FullRegion(2)),False)&,{Rectangle({-Infinity,-Infinity},{Infinity,Infinity}),Disk({0,0},Infinity)})", //
        "{True,True}");
    check("FreeQ(RegionWithin(Cuboid({-Infinity,-Infinity,-Infinity},{Infinity,Infinity,Infinity}),FullRegion(3)),False)", //
        "True");
    // a region without points lies in the empty region
    check("{FreeQ(RegionWithin(EmptyRegion(1),Interval()),False),FreeQ(RegionWithin(EmptyRegion(2),Disk({0,0},r)),False),FreeQ(RegionWithin(EmptyRegion(2),Rectangle({1,1},{0,0})),False)}", //
        "{True,True,True}");
    // bounded regions and regions with a point
    check("{RegionWithin(Interval({1,2}),FullRegion(1)),RegionWithin(Rectangle({1,2},{3,4}),FullRegion(2)),RegionWithin(Point({a,b}),FullRegion(2))}", //
        "{False,False,False}");
    check("{RegionWithin(EmptyRegion(1),Interval({1,2})),RegionWithin(EmptyRegion(2),Disk({0,0},0)),RegionWithin(EmptyRegion(2),Rectangle({1,2},{3,4})),RegionWithin(EmptyRegion(3),Cuboid({1,2,3})),RegionWithin(EmptyRegion(2),Point({a,b}))}", //
        "{False,False,False,False,False}");
    // the center of the hole belongs only to the whole space
    check("RegionWithin(RegionDifference(FullRegion(2),Disk()),FullRegion(2))", //
        "False");
  }

  @Test
  public void testMeasureOfFullRegionWithHole() {
    check("{RegionMeasure(RegionDifference(FullRegion(2),Disk())),Area(RegionDifference(FullRegion(2),Disk())),Volume(RegionDifference(FullRegion(3),Ball()))}", //
        "{Infinity,Infinity,Infinity}");
    // the hole is unbounded too, or a symbol decides
    check("RegionMeasure(RegionDifference(FullRegion(2),HalfPlane({{0,0},{1,0}},{0,1})))", //
        "RegionMeasure(BooleanRegion(#1&&!#2&,{FullRegion(2),HalfPlane({{0,0},{1,0}},{0,1})}))");
    check("Area(RegionDifference(FullRegion(2),HalfPlane({{0,0},{1,0}},{0,1})))", //
        "Area(BooleanRegion(#1&&!#2&,{FullRegion(2),HalfPlane({{0,0},{1,0}},{0,1})}))");
    check("Volume(RegionDifference(FullRegion(3),HalfSpace({0,0,1},0)))", //
        "Volume(BooleanRegion(#1&&!#2&,{FullRegion(3),HalfSpace({0,0,1},0)}))");
    check("Head(RegionCentroid(RegionDifference(FullRegion(2),HalfPlane({{0,0},{1,0}},{0,1}))))", //
        "RegionCentroid");
    check("RegionMeasure(RegionDifference(FullRegion(2),Disk({0,0},r)))", //
        "RegionMeasure(BooleanRegion(#1&&!#2&,{FullRegion(2),Disk({0,0},r)}))");
    // the area of a solid and the volume of a plane region
    check("{Area(RegionDifference(FullRegion(3),Ball())),Volume(RegionDifference(FullRegion(2),Disk())),Area(RegionDifference(FullRegion(1),Interval({0,1})))}", //
        "{Undefined,Undefined,Undefined}");
    check("{Volume(RegionDifference(Disk({0,0},3),Disk())),Area(RegionDifference(Ball({0,0,0},3),Ball()))}", //
        "{Undefined,Undefined}");
    check("{Area(RegionDifference(Disk({0,0},3),Disk())),Volume(RegionDifference(Ball({0,0,0},3),Ball())),RegionMeasure(RegionDifference(Ball({0,0,0},3),Ball()))}", //
        "{8*Pi,104/3*Pi,104/3*Pi}");
  }

  @Test
  public void testBoundaryMeshRegion() {
    // a boundary mesh region stays unevaluated, but an index which doesn't address a coordinate
    // is rejected
    check("BoundaryMeshRegion({{0,0},{2,0},{2,2},{0,2}}, {Line({{1,2},{2,3},{3,4},{4,1}})})", //
        "BoundaryMeshRegion({{0,0},{2,0},{2,2},{0,2}},{Line({{1,2},{2,3},{3,4},{4,1}})})");
    check("BoundaryMeshRegionQ(BoundaryMeshRegion({{0,0},{2,0}},{Line({{1,5}})}))", //
        "False");
    check("BoundaryMeshRegionQ(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", //
        "True");
    check("MeshRegionQ(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", //
        "True");
    check("BoundaryMeshRegionQ(Polygon({{0,0},{2,0},{2,2}}))", //
        "False");

    check("MeshCoordinates(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", //
        "{{0,0},{2,0},{2,2},{0,2}}");
    check("MeshCells(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}), 0)", //
        "{Point({1}),Point({2}),Point({3}),Point({4})}");
    check("MeshCells(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}), 1)", //
        "{Line({1,2}),Line({2,3}),Line({3,4}),Line({4,1})}");
    // the two dimensional cell is the polygon which the boundary encloses
    check("MeshCells(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}), 2)", //
        "{Polygon({1,2,3,4})}");
    check("MeshCells(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}), {1,2})", //
        "Line({2,3})");
    check("MeshCellCount(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", //
        "{4,4}");
    check("MeshCellCount(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}), 1)", //
        "4");

    // in 3D the edges are derived from the polygon boundaries
    check(
        "MeshCells(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}), 2)", //
        "{Polygon({1,2,6,5}),Polygon({1,4,3,2}),Polygon({1,5,8,4}),Polygon({2,3,7,6}),Polygon({\n"
            + "3,4,8,7}),Polygon({5,6,7,8})}");
    check(
        "MeshCellCount(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}))", //
        "{8,12,6}");
    // the solid cell of a three dimensional region isn't representable as an index based cell
    check(
        "Head(MeshCells(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}), 3))", //
        "MeshCells");
  }

  @Test
  public void testIndexedPolygon() {
    // ConvexHullRegion returns the index based Polygon({p1,...}, {i1,...}); the region functions
    // resolve the indices
    check("Area(ConvexHullRegion({{0,0},{2,0},{2,2},{0,2}}))", //
        "4");
    check("RegionMember(ConvexHullRegion({{0,0},{2,0},{2,2},{0,2}}), {1,1})", //
        "True");
    check("RegionCentroid(ConvexHullRegion({{0,0},{2,0},{2,2},{0,2}}))", //
        "{1,1}");
    check("Perimeter(ConvexHullRegion({{0,0},{2,0},{2,2},{0,2}}))", //
        "8");
    check("RegionBoundary(ConvexHullRegion({{0,0},{2,0},{2,2},{0,2}}))", //
        "Line({{0,0},{2,0},{2,2},{0,2},{0,0}})");
  }

  @Test
  public void testPolyhedronRegion() {
    // ConvexHullRegion returns a Polyhedron in 3D; the region functions treat it like the
    // boundary mesh region it describes
    String tetrahedron = "ConvexHullRegion({{0,0,0},{1,0,0},{0,1,0},{0,0,1}})";
    check("Volume(" + tetrahedron + ")", //
        "1/6");
    check("RegionMeasure(" + tetrahedron + ")", //
        "1/6");
    check("RegionCentroid(" + tetrahedron + ")", //
        "{1/4,1/4,1/4}");
    check("RegionBounds(" + tetrahedron + ")", //
        "{{0,1},{0,1},{0,1}}");
    check("RegionMember(" + tetrahedron + ", {1/10,1/10,1/10})", //
        "True");
    check("RegionMember(" + tetrahedron + ", {1,1,1})", //
        "False");

    // a cube with one corner pushed inwards isn't convex; its volume is still computed from the
    // boundary, but the half space membership test isn't applicable
    String dented = "BoundaryMeshRegion({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},"
        + "{1/2,1/2,1/2},{0,1,1}},{Polygon({{1,2,6,5},{1,4,3,2},{1,5,8,4},{2,3,7,6},{3,4,8,7},"
        + "{5,6,7,8}})})";
    check("ConvexRegionQ(" + dented + ")", //
        "False");
    check("Volume(" + dented + ")", //
        "7/12");
    check("Head(RegionMember(" + dented + ", {9/10,9/10,9/10}))", //
        "RegionMember");
  }

  @Test
  public void testGeometricTest() {
    check("GeometricTest({{2,3},{4,6},{-2,-3}}, \"Collinear\")", //
        "True");
    check("GeometricTest({{0,0},{1,1},{2,3}}, \"Collinear\")", //
        "False");
    check("GeometricTest(Polygon({{0,0},{5,1},{4,4},{-2,0}}), \"Convex\")", //
        "True");
    check("GeometricTest(Polygon({{0,0},{2,0},{2,2},{0,2}}), \"Regular\")", //
        "True");
    check("GeometricTest(Polygon({{0,0},{2,0},{2,2},{0,2}}), \"Rectangle\")", //
        "True");
    check("GeometricTest({InfiniteLine({{0,0},{1,1}}), InfiniteLine({{0,1},{1,2}})}, \"Parallel\")", //
        "True");
    check("GeometricTest({InfiniteLine({{0,0},{1,1}}), InfiniteLine({{0,0},{1,-1}})}, \"Perpendicular\")", //
        "True");
    check("GeometricTest({Triangle({{0,0},{3,0},{0,4}}), Triangle({{0,0},{6,0},{0,8}})}, \"Similar\")", //
        "True");
    check("GeometricTest({Triangle({{0,0},{3,0},{0,4}}), Triangle({{0,0},{6,0},{0,8}})}, \"Congruent\")", //
        "False");
    // every listed property has to hold
    check("GeometricTest(Polygon({{0,0},{2,0},{2,2},{0,2}}), \"Convex\", \"Rectangle\")", //
        "True");
    // regular means equilateral *and* equiangular: a rhombus is neither a rectangle nor regular,
    // and an oblong is a rectangle but not regular
    check("GeometricTest(Polygon({{0,0},{2,1},{4,0},{2,-1}}), \"Regular\")", //
        "False");
    check("GeometricTest(Polygon({{0,0},{4,0},{4,2},{0,2}}), \"Rectangle\")", //
        "True");
    check("GeometricTest(Polygon({{0,0},{4,0},{4,2},{0,2}}), \"Regular\")", //
        "False");
    // an unknown property leaves the expression alone
    check("GeometricTest(Polygon({{0,0},{2,0},{2,2},{0,2}}), \"Nonsense\")", //
        "GeometricTest(Polygon({{0,0},{2,0},{2,2},{0,2}}),Nonsense)");
  }

  @Test
  public void testConvexPolyhedronQ() {
    check("ConvexPolyhedronQ(Cube())", //
        "True");
    check("ConvexPolyhedronQ(Tetrahedron())", //
        "True");
    // convex, but not bounded by flat faces
    check("ConvexPolyhedronQ(Ball())", //
        "False");
    check("ConvexPolyhedronQ(Cylinder())", //
        "False");
    // Simplex(n) is n-dimensional; only the 3-simplex is a polyhedron
    check("ConvexPolyhedronQ(Simplex(2))", //
        "False");
    check("ConvexPolyhedronQ(Simplex(3))", //
        "True");
    // a genuine prism, then one whose top face is not a translate of the bottom
    check("ConvexPolyhedronQ(Prism({{0,0,0},{1,0,0},{0,1,0},{0,0,1},{1,0,1},{0,1,1}}))", //
        "True");
    check("ConvexPolyhedronQ(Prism({{0,0,0},{1,0,0},{0,1,0},{0,0,1},{5,0,1},{0,1,1}}))", //
        "False");
  }

  @Test
  public void testBoundedRegionProduct() {
    check("BoundedRegionQ(RegionProduct(Interval({-1,4}),Disk({2,0},3)))", //
        "True");
    check("BoundedRegionQ(RegionProduct(Interval({-Infinity,4}),Disk({2,0},3)))", //
        "False");
    check("BoundedRegionQ(RegionProduct(Interval({0,1},{2,Infinity}),Disk({2,0},3)))", //
        "False");
  }

  @Test
  public void testRegionProductProperties() {
    check("RegionMeasure(RegionProduct(Disk({1,2},3), Disk()))", //
        "9*Pi^2");
    check("RegionDimension(RegionProduct(Disk({1,2},3), Circle()))", //
        "3");
    check("RegionEmbeddingDimension(RegionProduct(Disk({1,2},3), Circle()))", //
        "4");
    check("RegionQ(RegionProduct(Disk(), Disk()))", //
        "True");
    check("BoundedRegionQ(RegionProduct(Disk(), HalfPlane({{0,0},{1,0}},{0,1})))", //
        "False");
    check("RegionMember(RegionProduct(Interval({1,3}), Circle()), {x,y,z})", //
        "1<=x&&x<=3&&y^2+z^2==1");
    check("RegionMember(RegionProduct(Line({{3},{1}}), Circle()), {x,0,1})", //
        "1<=x&&x<=3");
    check("RegionMember(RegionProduct(Disk(), Disk()), {0,1/2,1/2,1})", //
        "False");
    check("Volume(RegionProduct(Interval({0,3}), Disk()))", //
        "3*Pi");
  }

  @Test
  public void testPrismVolume() {
    // the top is the base moved by one vector
    check("Volume(Prism({{0,0,0},{1,0,0},{0,1,0},{1,1,2},{2,1,2},{1,2,2}}))", //
        "1");
    check("RegionMeasure(RegionProduct(Polygon({{0,0},{3,0},{3,2},{0,2}}), Interval({1,5})))", //
        "24");
    check("RegionDimension(RegionProduct(Triangle(), Interval({0,2})))", //
        "3");
    check("Volume(Prism({{0,0,0},{1,0,0},{0,1,0},{0,0,2},{1,0,2},{0,1,3}}))", //
        "Volume(Prism({{0,0,0},{1,0,0},{0,1,0},{0,0,2},{1,0,2},{0,1,3}}))");
  }

  @Test
  public void testRegionProduct() {
    check("RegionProduct(Line({{0},{2}}), Line({{0},{3}}))", //
        "Rectangle({0,0},{2,3})");
    check("RegionProduct(Disk({1,2},3), Interval({4,6}))", //
        "Cylinder({{1,2,4},{1,2,6}},3)");
    check("RegionProduct(Triangle(), Interval({0,2}))", //
        "Prism({{0,0,0},{1,0,0},{0,1,0},{0,0,2},{1,0,2},{0,1,2}})");
    check("RegionMeasure(RegionProduct(Disk(), Line({{0},{1}})))", //
        "Pi");
    // a product with no name of its own stays unevaluated
    check("RegionProduct(Disk(), Disk())", //
        "RegionProduct(Disk({0,0}),Disk({0,0}))");
  }

  @Test
  public void testCircumsphere() {
    check("Circumsphere({{0,0},{4,0},{0,3}})", //
        "Sphere({2,3/2},5/2)");
    check("Circumsphere({{0,0,0},{2,0,0},{0,2,0},{0,0,2}})", //
        "Sphere({1,1,1},Sqrt(3))");
    // collinear points have no circumsphere
    check("Circumsphere({{0,0},{1,1},{2,2}})", //
        "Circumsphere({{0,0},{1,1},{2,2}})");
  }

  @Test
  public void testPolyhedronData() {
    // the cube and the tetrahedron have listed faces, counterclockwise seen from outside
    check("PolyhedronData(\"Cube\", \"FaceIndices\")", //
        "{{8,4,2,6},{8,6,5,7},{8,7,3,4},{4,3,1,2},{1,3,7,5},{2,1,5,6}}");
    check("PolyhedronData(\"Cube\", \"VertexCoordinates\")[[{1,2,8}]]", //
        "{{-1/2,-1/2,-1/2},{-1/2,-1/2,1/2},{1/2,1/2,1/2}}");
    check("PolyhedronData(\"Tetrahedron\", \"FaceIndices\")", //
        "{{2,3,4},{3,2,1},{4,1,2},{1,4,3}}");
    check("v=N(PolyhedronData(\"Tetrahedron\", \"VertexCoordinates\"));"
        + "Chop({Total(v), EuclideanDistance(v[[2]], v[[4]]), v[[1,3]] + 3*v[[3,3]]})", //
        "{{0,0,0},1.0,0}");
    // the faces of the cube's mesh are numbered by the corners they first use
    check("MeshCells(DiscretizeGraphics(PolyhedronData(\"Cube\")), 2)[[{1, 5}]]", //
        "{Polygon({1,2,3,4}),Polygon({8,7,6,5})}");
    check("PolyhedronData(\"TruncatedIcosahedron\", \"FaceCount\")", //
        "32");
    // 12 pentagons and 20 hexagons - the faces are derived from the icosahedron the solid is cut
    // from, not tabulated
    check("Tally(Length /@ PolyhedronData(\"TruncatedIcosahedron\", \"FaceIndices\"))", //
        "{{5,12},{6,20}}");
    check("PolyhedronData(\"Icosidodecahedron\", \"Volume\")", //
        "1/6*(45+17*Sqrt(5))");
    // its vertices lie on two different spheres, so there is no single circumradius
    check("PolyhedronData(\"RhombicTriacontahedron\", \"Circumradius\")", //
        "Missing(NotApplicable)");
    check("Head(PolyhedronData(\"Icosahedron\", \"Faces\"))", //
        "GraphicsComplex");
    check("PolyhedronData(\"Icosahedron\", \"VertexCount\")", //
        "12");
    check("PolyhedronData(\"Icosahedron\", \"EdgeCount\")", //
        "30");
    check("PolyhedronData(\"Icosahedron\", \"FaceCount\")", //
        "20");
    // Euler's formula holds for the derived combinatorics
    check("PolyhedronData(\"TruncatedIcosahedron\",\"VertexCount\")"
        + "-PolyhedronData(\"TruncatedIcosahedron\",\"EdgeCount\")"
        + "+PolyhedronData(\"TruncatedIcosahedron\",\"FaceCount\")", //
        "2");
    // 12 pentagons and 20 hexagons, the same tally as above but read off directly
    check("PolyhedronData(\"TruncatedIcosahedron\", \"FaceCountRules\")", //
        "{5->12,6->20}");
    check("PolyhedronData(\"Icosahedron\", \"FaceCountRules\")", //
        "{3->20}");
    check("Total(Last/@PolyhedronData(\"TruncatedIcosahedron\", \"FaceCountRules\"))"
        + "==PolyhedronData(\"TruncatedIcosahedron\", \"FaceCount\")", //
        "True");
    // the coordinates are exact, although the combinatorics above are derived from machine numbers
    check("First(PolyhedronData(\"Icosahedron\", \"VertexCoordinates\"))", //
        "{0,1,GoldenRatio}");
    check("Head(PolyhedronData(\"Icosahedron\"))", //
        "Graphics3D");
    // the named solids and the family members, sorted by name; the square pyramid is {Pyramid,4}
    check("PolyhedronData()", //
        "{{Antiprism,4},{Antiprism,5},{Antiprism,6},{Antiprism,7},{Antiprism,8},{Antiprism,\n"
            + "9},{Antiprism,10},Cube,Cuboctahedron,Dodecahedron,Icosahedron,Icosidodecahedron,Octahedron,{Prism,\n"
            + "3},{Prism,5},{Prism,6},{Prism,7},{Prism,8},{Prism,9},{Prism,10},{Pyramid,4},{Pyramid,\n"
            + "5},RhombicDodecahedron,RhombicTriacontahedron,Tetrahedron,TruncatedIcosahedron}");
    // the faces of the net as indices into its coordinates
    check("{PolyhedronData(\"Octahedron\", \"NetFaceIndices\") === "
        + "PolyhedronData(\"Octahedron\", \"NetFaces\")[[2, 1]], "
        + "Length(PolyhedronData(\"Octahedron\", \"NetFaceIndices\"))}", //
        "{True,8}");
    check("PolyhedronData(\"Properties\")", //
        "{Circumradius,Dual,EdgeCount,EdgeIndices,Edges,FaceCount,FaceCountRules,FaceIndices,Faces,Image,Name,SkeletonImage,StandardName,SurfaceArea,VertexCoordinates,VertexCount,Volume}");
    // the edges are vertex index pairs, as many as EdgeCount, each joining two vertices of a face
    check("{Length(PolyhedronData(\"TruncatedIcosahedron\", \"Edges\")), "
        + "PolyhedronData(\"TruncatedIcosahedron\", \"EdgeCount\"), "
        + "Union(Length /@ PolyhedronData(\"TruncatedIcosahedron\", \"Edges\"))}", //
        "{90,90,{2}}");
    check("Take(PolyhedronData(\"Icosahedron\", \"Edges\"), 3)", //
        "{{1,2},{2,3},{1,3}}");
    check("Union(Flatten(PolyhedronData(\"Icosahedron\", \"Edges\"))) == Range(12)", //
        "True");
    // a question this function does not understand is a message, not missing data
    check("PolyhedronData(\"Icosahedron\", \"Nonsense\")", //
        "PolyhedronData(Icosahedron,Nonsense)");
    // a solid this table never heard of stays unevaluated too
    check("PolyhedronData(\"Nonesuch\", \"FaceCount\")", //
        "PolyhedronData(Nonesuch,FaceCount)");
  }

  /**
   * The knots of the Rolfsen table, named by {n, k} or a standard name, and every coprime
   * {"TorusKnot", {p, q}}. The table entries, names and forms are the reference implementation's.
   */
  @Test
  public void testKnotData() {
    check("KnotData(\"Trefoil\", \"CrossingNumber\")", //
        "3");
    check("KnotData(\"Trefoil\", \"AlexanderBriggsNotation\")", //
        "Subscript(3,1)");
    check("KnotData(\"Trefoil\", \"AlexanderBriggsList\")", //
        "{3,1}");
    check("Table({KnotData(k, \"StandardName\"), KnotData(k, \"Name\"), "
        + "KnotData(k, \"CrossingNumber\")}, "
        + "{k, {{0,1}, {3,1}, {4,1}, {5,1}, {5,2}, {6,1}, {10,161}}})", //
        "{{Unknot,unknot,0},{Trefoil,trefoil,3},{FigureEight,figure eight knot,4},{SolomonSeal,Solomon seal knot,\n"
            + "5},{{Knot,{5,2}},knot 5-2,5},{Stevedore,Stevedore knot,6},{PerkoPair,Perko pair,\n"
            + "10}}");
    check("KnotData()", //
        "{Unknot,Trefoil,FigureEight,SolomonSeal,Stevedore,PerkoPair}");
    // the table: every prime knot of up to ten crossings, and the unknot
    check("{Length(KnotData(All)), Take(KnotData(All), 5), Last(KnotData(All)), "
        + "Counts(First /@ KnotData(All))}", //
        "{250,{{0,1},{3,1},{4,1},{5,1},{5,2}},{10,165},<|0->1,3->1,4->1,5->2,6->3,7->7,8->\n"
            + "21,9->49,10->165|>}");
    // the trefoil's space curve is the classic one
    check("KnotData(\"Trefoil\", \"SpaceCurve\")", //
        "{Sin(#1)+2*Sin(2*#1),Cos(#1)-2*Cos(2*#1),-Sin(3*#1)}&");
    check("KnotData(\"Trefoil\", \"SpaceCurve\") @ 0", //
        "{0,-1,0}");
    check("Chop(N(KnotData(\"Trefoil\", \"SpaceCurve\") @ (2*Pi) - "
        + "KnotData(\"Trefoil\", \"SpaceCurve\") @ 0))", //
        "{0,0,0}");
    // a torus knot winds round a tube of radius 1 about the core circle of radius 2
    check("KnotData({\"TorusKnot\", {2, 5}}, \"SpaceCurve\")", //
        "{Cos(2*#1)*(2+Cos(5*#1)),(2+Cos(5*#1))*Sin(2*#1),Sin(5*#1)}&");
    check("With({r = KnotData(\"SolomonSeal\", \"SpaceCurve\")}, "
        + "N(Table(Round((Sqrt(r(t)[[1]]^2 + r(t)[[2]]^2) - 2)^2 + r(t)[[3]]^2, 10^-9), "
        + "{t, 0, 2*Pi, Pi/5})))", //
        "{1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0}");
    check("{KnotData({\"TorusKnot\", {2, 5}}, \"CrossingNumber\"), "
        + "KnotData({\"TorusKnot\", {3, 5}}, \"CrossingNumber\"), "
        + "KnotData({\"TorusKnot\", {3, 4}}, \"AlexanderBriggsList\"), "
        + "KnotData({\"TorusKnot\", {3, 4}}, \"Name\"), "
        + "KnotData({\"TorusKnot\", {3, 4}}, \"StandardName\")}", //
        "{5,10,Missing(NotApplicable),(3,4)-torus knot,{TorusKnot,{3,4}}}");
    // not coprime: several loops and no knot; an Alexander-Briggs label is no name, and the
    // table ends at ten crossings
    check("KnotData({\"TorusKnot\", {2, 4}}, \"CrossingNumber\")", //
        "KnotData({TorusKnot,{2,4}},CrossingNumber)");
    check("KnotData(\"NoSuchKnot\", \"CrossingNumber\")", //
        "KnotData(NoSuchKnot,CrossingNumber)");
    check("KnotData(\"3_1\", \"CrossingNumber\")", //
        "KnotData(3_1,CrossingNumber)");
    check("KnotData({11, 1}, \"CrossingNumber\")", //
        "KnotData({11,1},CrossingNumber)");
    check("KnotData(\"Trefoil\", \"NoSuchProperty\")", //
        "KnotData(Trefoil,NoSuchProperty)");
    check("KnotData(\"Properties\")", //
        "{AlexanderBriggsList,AlexanderBriggsNotation,CrossingNumber,Image,ImageData,Name,SpaceCurve,StandardName}");
    // ImageData is the tube as one closed surface: a list of one GraphicsComplex whose rings are
    // centred on the space curve at t = 2 Pi k/96
    check("{Head(#), Length(#), Head(First(#))}&(KnotData(\"Trefoil\", \"ImageData\"))", //
        "{List,1,GraphicsComplex}");
    check("With({r = KnotData(\"Trefoil\", \"SpaceCurve\"), "
        + "pts = First(KnotData(\"Trefoil\", \"ImageData\"))[[1]]}, "
        + "With({centers = Mean /@ Partition(pts, Length(pts)/96)}, "
        + "Max(Norm /@ (centers - Table(r(2*Pi*k/96), {k, 0, 95}))) < 10^-9))", //
        "True");
    check("Head(Graphics3D(Scale(KnotData({\"TorusKnot\", {2, 7}}, \"ImageData\"), 6)))", //
        "Graphics3D");
    check("Head(First(KnotData({\"TorusKnot\", {3, 4}}, \"ImageData\")))", //
        "GraphicsComplex");
    check("Head(KnotData(\"Trefoil\"))", //
        "Graphics3D");
    // no curve is known for a knot which is neither the trefoil nor a torus knot
    check("KnotData(\"FigureEight\")", //
        "KnotData(FigureEight)");
    check("EntityValue(Entity(\"Knot\", \"Trefoil\"), \"CrossingNumber\")", //
        "3");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPolyhedronDataDual() {
    // the dual is drawn: the polar reciprocal in the sphere through the edge midpoints, here the
    // cube with the edge 1/Sqrt(2) around the octahedron with the edge 1
    check("PolyhedronData(\"Octahedron\", \"Dual\") // InputForm", //
        "Graphics3D(GraphicsComplex({{1/(2*Sqrt(2)),1/(2*Sqrt(2)),1/(2*Sqrt(2))},"
            + "{1/(2*Sqrt(2)),1/(2*Sqrt(2)),-1/(2*Sqrt(2))},{1/(2*Sqrt(2)),-1/(2*Sqrt(2)),1/(2*Sqrt(2))},"
            + "{1/(2*Sqrt(2)),-1/(2*Sqrt(2)),-1/(2*Sqrt(2))},{-1/(2*Sqrt(2)),1/(2*Sqrt(2)),1/(2*Sqrt(2))},"
            + "{-1/(2*Sqrt(2)),1/(2*Sqrt(2)),-1/(2*Sqrt(2))},{-1/(2*Sqrt(2)),-1/(2*Sqrt(2)),1/(2*Sqrt(2))},"
            + "{-1/(2*Sqrt(2)),-1/(2*Sqrt(2)),-1/(2*Sqrt(2))}},"
            + "Polygon({{2,1,3,4},{7,5,6,8},{5,1,2,6},{4,3,7,8},{3,1,5,7},{6,2,4,8}})))");
    // a vertex of the dual for every face, a face of the dual for every vertex
    check("d = PolyhedronData(\"Icosidodecahedron\", \"Dual\"); "
        + "{Length(d[[1, 1]]), Length(d[[1, 2, 1]]), Union(Length /@ d[[1, 2, 1]])}", //
        "{32,30,{4}}");
    // the dual of a square pyramid is again a square pyramid, that of a prism a dipyramid
    check("Map(Length, PolyhedronData(#, \"Dual\")[[1, 2, 1]] & /@ {\"SquarePyramid\", "
        + "{\"Prism\", 7}, {\"Antiprism\", 4}}, {2})", //
        "{{4,3,3,3,3},{3,3,3,3,3,3,3,3,3,3,3,3,3,3},{4,4,4,4,4,4,4,4}}");
    // the name of the dual
    check("PolyhedronData(#, \"Dual\", \"Name\") & /@ {\"Icosahedron\", \"Icosidodecahedron\", "
        + "\"RhombicDodecahedron\", \"TruncatedIcosahedron\"}", //
        "{Dodecahedron,RhombicTriacontahedron,Cuboctahedron,PentakisDodecahedron}");
    // prisms and dipyramids are dual to each other, a pyramid to itself; the antiprism duals have
    // no name here
    check("PolyhedronData(#, \"Dual\", \"Name\") & /@ {{\"Prism\", 7}, {\"Dipyramid\", 5}, "
        + "{\"Pyramid\", 5}, {\"Antiprism\", 8}, {\"Dipyramid\", 4}}", //
        "{{Dipyramid,7},{Prism,5},{Pyramid,5},Missing(NotAvailable),Cube}");
  }

  @Test
  public void testPolyhedronDataPictures() {
    // "Image" is the picture of PolyhedronData(name)
    check("{PolyhedronData(\"Icosidodecahedron\", \"Image\") === PolyhedronData(\"Icosidodecahedron\"), "
        + "PolyhedronData({\"Antiprism\", 5}, \"Image\") === PolyhedronData({\"Antiprism\", 5})}", //
        "{True,True}");
    // the skeleton: flat points, every edge once, every vertex once
    check("g = PolyhedronData(\"Icosahedron\", \"SkeletonImage\"); "
        + "{Head(g), Dimensions(g[[1, 1]]), Length(Cases(g, Line(e_) :> e, Infinity)[[1]]), "
        + "Length(Cases(g, Point(p_) :> p, Infinity)[[1]])}", //
        "{Graphics,{12,2},30,12}");
    // a net keeps the side count of every face and the unit edges
    check("net = PolyhedronData({\"Prism\", 6}, \"NetFaces\"); "
        + "{Head(net), Length /@ net[[2, 1]], Union(Round(Flatten(Map(Norm(net[[1, #[[1]]]] - net[[1, #[[2]]]]) &, "
        + "Partition(#, 2, 1, 1) & /@ net[[2, 1]], {2})), 10^-9))}", //
        "{GraphicsComplex,{6,6,4,4,4,4,4,4},{1}}");
    // the faces of the unfolding of the cube share their corners: 14 points, not 24
    check("Dimensions(PolyhedronData(\"Cube\", \"NetFaces\")[[1]])", //
        "{14,2}");
    // the unfolded faces have the area of the surface
    check("net = PolyhedronData(\"Dodecahedron\", \"NetFaces\"); "
        + "Chop(Total(Area(Polygon(net[[1, #]])) & /@ net[[2, 1]]) - 3*Sqrt(25 + 10*Sqrt(5)))", //
        "0");
    check("Head /@ {PolyhedronData(\"Tetrahedron\", \"NetImage\"), "
        + "PolyhedronData(\"RhombicTriacontahedron\", \"NetFaces\")}", //
        "{Graphics,Missing}");
  }

  @Test
  public void testPolyhedronDataClassProperty() {
    // a property of a class maps over its members, in the order of PolyhedronData(class)
    check("PolyhedronData(\"Prism\", \"EdgeCount\")", //
        "{12,9,15,18,21,24,27,30}");
    check("PolyhedronData(\"Platonic\", \"VertexCount\")", //
        "{8,20,12,6,4}");
  }

  @Test
  public void testPolyhedronDataEntity() {
    // an entity and a bare name are the same question, and so are a property and its name
    check("PolyhedronData(Entity(\"Polyhedron\", \"Icosahedron\"), \"FaceCount\")", //
        "20");
    check("PolyhedronData(\"Icosahedron\", EntityProperty(\"Polyhedron\", \"FaceCount\"))", //
        "20");
    check("EntityValue(Entity(\"Polyhedron\", \"Icosahedron\"), \"FaceCount\")", //
        "20");
    check("EntityValue(Entity(\"Polyhedron\", \"Icosahedron\"), {\"VertexCount\",\"EdgeCount\"})", //
        "{12,30}");
    check("EntityValue(\"Polyhedron\", \"Properties\")", //
        "{Circumradius,Dual,EdgeCount,EdgeIndices,Edges,FaceCount,FaceCountRules,FaceIndices,Faces,Image,Name,SkeletonImage,StandardName,SurfaceArea,VertexCoordinates,VertexCount,Volume}");
    // the edges are vertex index pairs, as many as EdgeCount, each joining two vertices of a face
    check("{Length(PolyhedronData(\"TruncatedIcosahedron\", \"Edges\")), "
        + "PolyhedronData(\"TruncatedIcosahedron\", \"EdgeCount\"), "
        + "Union(Length /@ PolyhedronData(\"TruncatedIcosahedron\", \"Edges\"))}", //
        "{90,90,{2}}");
    check("Take(PolyhedronData(\"Icosahedron\", \"Edges\"), 3)", //
        "{{1,2},{2,3},{1,3}}");
    check("Union(Flatten(PolyhedronData(\"Icosahedron\", \"Edges\"))) == Range(12)", //
        "True");
    check("Take(EntityList(\"Polyhedron\"), {6, 9})", //
        "{Entity(Polyhedron,{Antiprism,9}),Entity(Polyhedron,{Antiprism,10}),"
            + "Entity(Polyhedron,Cube),Entity(Polyhedron,Cuboctahedron)}");
    check("EntityValue(Entity(\"Polyhedron\", {\"Antiprism\", 7}), \"FaceCount\")", //
        "16");
    // which half of the question was not understood
    check("EntityValue(Entity(\"Polyhedron\", \"Nonesuch\"), \"FaceCount\")", //
        "Missing(UnknownEntity,{Polyhedron,Nonesuch})");
    check("EntityValue(Entity(\"Polyhedron\", \"Icosahedron\"), \"Nonsense\")", //
        "Missing(UnknownProperty,{Polyhedron,Nonsense})");
  }

  @Test
  public void testPolyhedronDataNormal() {
    // Normal substitutes the indices of a GraphicsComplex with the points they stand for; a
    // Point becomes a list of single points
    check("Normal(GraphicsComplex({{0,0},{Sqrt(3),Sqrt(3)/2}}, {Point(1), Line({1,2})}))", //
        "{{Point({0,0})},Line({{0,0},{Sqrt(3),Sqrt(3)/2}})}");
    // data which is not a list becomes one
    check("Normal(GraphicsComplex({{0,0},{1,0},{1,1}}, Polygon({1,2,3})))", //
        "{Polygon({{0,0},{1,0},{1,1}})}");
    check("Normal(GraphicsComplex({{0,0},{1,0}}, Point(1)))", //
        "{{Point({0,0})}}");
    // a primitive of several index lists becomes one primitive each
    check("Normal(GraphicsComplex({{0,0,0},{1,0,0},{0,1,0},{0,0,1}}, Polygon({{1,2,3},{1,2,4}})))", //
        "{{Polygon({{0,0,0},{1,0,0},{0,1,0}}),Polygon({{0,0,0},{1,0,0},{0,0,1}})}}");
    check("Normal(GraphicsComplex({{0,0},{1,1},{2,0}}, {Point({1,2}), Line({{1,2},{2,3}})}))", //
        "{{Point({0,0}),Point({1,1})},{Line({{0,0},{1,1}}),Line({{1,1},{2,0}})}}");
    // the point arguments of shapes are resolved too
    check(
        "Normal(GraphicsComplex({{0,0},{1,1},{2,0}}, {Disk(1,0.1), Circle(3), Rectangle(1,2), Inset(x,2)}))", //
        "{Disk({0,0},0.1),Circle({2,0}),Rectangle({0,0},{1,1}),Inset(x,{1,1})}");
    // the vertex colors move onto each polygon, a line gets none
    check(
        "Normal(GraphicsComplex({{0,0},{1,1},{2,0}}, {Polygon({1,2,3}), Line({1,2})}, VertexColors->{Red,Green,Blue}))", //
        "{Polygon({{0,0},{1,1},{2,0}},VertexColors->{RGBColor(1,0,0),RGBColor(0,1,0),RGBColor(\n"
            + "0,0,1)}),Line({{0,0},{1,1}})}");
    // the directives between the primitives are carried over
    check("Normal(GraphicsComplex({{0,0},{1,0},{0,1}}, {Red, Polygon({1,2,3})}))", //
        "{RGBColor(1,0,0),Polygon({{0,0},{1,0},{0,1}})}");
    check("Normal(PolyhedronData(\"Icosahedron\", \"Faces\"))[[1,1,1]]", //
        "{{0,1,GoldenRatio},{1,GoldenRatio,0},{GoldenRatio,0,1}}");
  }

  @Test
  public void testConvexRegionQ() {
    check("ConvexRegionQ(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", //
        "True");
    check(
        "ConvexRegionQ(ConvexHullMesh({{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,1},{1,0,1},{1,1,1},{0,1,1}}))", //
        "True");
    check("ConvexRegionQ(Polygon({{0,0},{2,0},{1,1/10},{2,2},{0,2}}))", //
        "False");
    check("ConvexRegionQ(Polygon({{0,0},{2,0},{2,2},{0,2}}))", //
        "True");
    check("ConvexRegionQ(ConvexHullRegion({{0,0},{2,0},{2,2},{0,2}}))", //
        "True");
    check("ConvexRegionQ(Disk())", //
        "True");
    check("ConvexRegionQ(Annulus())", //
        "False");
  }

  @Test
  public void testRegionBoundary() {
    check("RegionBoundary(ConvexHullMesh({{0,0},{2,0},{2,2},{0,2}}))", //
        "MeshRegion({{0,0},{2,0},{2,2},{0,2}},{Line({1,2}),Line({2,3}),Line({3,4}),Line({\n"
            + "4,1})},Method->{SeparateBoundaries->False})");
    check("RegionBoundary(Polygon({{0,0},{1,0},{0,1}}))", //
        "Line({{0,0},{1,0},{0,1},{0,0}})");
    check("RegionBoundary(Disk({0,0},2))", //
        "Circle({0,0},2)");
    check("RegionBoundary(Ball({0,0,0},2))", //
        "Sphere({0,0,0},2)");
  }

  @Test
  public void testRegionBoundaryOfPrimitives() {
    // the default center and radius are written out
    check("RegionBoundary(Ball())", //
        "Sphere({0,0,0},1)");
    check("RegionBoundary(Ball({1,-2,3}))", //
        "Sphere({1,-2,3},1)");
    // a sector isn't bounded by a circle alone
    check("RegionBoundary(Disk({0,0},1,{0,Pi/2}))", //
        "RegionBoundary(Disk({0,0},1,{0,Pi/2}))");
    // counterclockwise from the lower corner, closed
    check("RegionBoundary(Rectangle({-1,2},{3,5}))", //
        "Line({{-1,2},{3,2},{3,5},{-1,5},{-1,2}})");
    check("RegionBoundary(Rectangle({4,7}))", //
        "Line({{4,7},{5,7},{5,8},{4,8},{4,7}})");
    check("RegionBoundary(Point({{3,1},{-2,4}}))", //
        "Point({{3,1},{-2,4}})");
    // one closed line per part
    check("RegionBoundary(Polygon({{{1,1},{4,1},{1,3}},{{5,5},{6,5},{6,7},{5,7}}}))", //
        "Line({{{1,1},{4,1},{1,3},{1,1}},{{5,5},{6,5},{6,7},{5,7},{5,5}}})");
    // six faces, the bottom one first
    check("RegionBoundary(Cuboid({-1,0,2},{1,3,4}))", //
        "Polygon({{{1,0,2},{1,3,2},{-1,3,2},{-1,0,2}},{{-1,0,2},{-1,3,2},{-1,3,4},{-1,0,4}},{{-\n"
            + "1,3,2},{1,3,2},{1,3,4},{-1,3,4}},{{1,3,2},{1,0,2},{1,0,4},{1,3,4}},{{1,0,2},{-1,\n"
            + "0,2},{-1,0,4},{1,0,4}},{{-1,0,4},{-1,3,4},{1,3,4},{1,0,4}}})");
    // a closed curve or surface is its own boundary
    check("RegionBoundary /@ {Circle({1,2}), Sphere({0,0,1},3), Disk({1,1})}", //
        "{Circle({1,2},1),Sphere({0,0,1},3),Circle({1,1},1)}");
    // a line is its own boundary, as a line of polylines
    check("RegionBoundary /@ {Line({{0,1},{2,3},{4,1}}), Line({{{0,0},{1,0}},{{2,2},{3,3}}})}", //
        "{Line({{{0,1},{2,3},{4,1}}}),Line({{{0,0},{1,0}},{{2,2},{3,3}}})}");
    check("RegionBoundary(Parallelogram({1,1},{{2,0},{1,3}}))", //
        "Line({{1,1},{3,1},{4,4},{2,4},{1,1}})");
    check("Area(RegionBoundary(Cuboid({-1,0,2},{1,3,4})))", //
        "32");
  }

  @Test
  public void testDiscretizeGraphics() {
    // corners shared by two polygons are one mesh point, numbered in the order of first use
    check(
        "DiscretizeGraphics(Graphics({Red,Polygon({{2,1},{4,1},{3,3}}),Polygon({{4,1},{6,2},{3,3}})}))", //
        "MeshRegion({{2.0,1.0},{4.0,1.0},{3.0,3.0},{6.0,2.0}},{Polygon({{1,2,3},{2,4,3}})})");
    check("m=DiscretizeGraphics(Graphics3D(GraphicsComplex({{0,0,0},{2,0,0},{0,2,0},{0,0,2}},"
        + "Polygon({{4,2,1},{1,3,4},{2,3,1},{2,4,3}}))));"
        + "{MeshCoordinates(m),MeshCells(m,2),First(MeshPrimitives(m,2))}", //
        "{{{0.0,0.0,2.0},{2.0,0.0,0.0},{0.0,0.0,0.0},{0.0,2.0,0.0}},{Polygon({1,2,3}),Polygon({\n"
            + "3,4,1}),Polygon({2,4,3}),Polygon({2,1,4})},Polygon({{0.0,0.0,2.0},{2.0,0.0,0.0},{0.0,0.0,0.0}})}");
    // a single region primitive is discretized as that region
    check("Head(DiscretizeGraphics(Graphics({Blue,Rectangle({0,0},{2,1})})))", //
        "MeshRegion");
    // a line beside polygons isn't part of their mesh
    check("DiscretizeGraphics({Line({{0,0},{1,1}}),Polygon({{0,0},{1,0},{0,1}})})", //
        "DiscretizeGraphics({Line({{0,0},{1,1}}),Polygon({{0,0},{1,0},{0,1}})})");
    // a solid isn't dropped as if it were a directive
    check("DiscretizeGraphics({Cuboid({0,0,0}),Polygon({{0,0,2},{1,0,2},{0,1,2}})})", //
        "DiscretizeGraphics({Cuboid({0,0,0}),Polygon({{0,0,2},{1,0,2},{0,1,2}})})");
  }

  /**
   * <code>RegionIntersection</code> works the intersection out where it is certainly known, and is
   * otherwise left standing - which is itself a region, and the form <code>RegionMember</code>
   * reads as the conjunction of its parts. Every answer below was measured in Mathematica on
   * 2026-09-20.
   */
  /**
   * <code>RegionUnion</code> and <code>RegionDifference</code> are carried as a
   * <code>BooleanRegion</code>, a nested one inlined with its slots renumbered - the forms
   * Mathematica gives.
   */
  @Test
  public void testRegionUnionAndDifference() {
    check("RegionUnion(Disk(), Disk({3,0},1))", //
        "BooleanRegion(#1||#2&,{Disk({0,0}),Disk({3,0},1)})");
    check("RegionUnion(Disk(), RegionUnion(Disk({3,0},1), Disk({6,0},1)))", //
        "BooleanRegion(#1||#2||#3&,{Disk({0,0}),Disk({3,0},1),Disk({6,0},1)})");
    // a Region wrapper is taken off, a union already carried as a BooleanRegion is taken apart
    check("RegionUnion(Region(Disk()), Disk({3,0},1))", //
        "BooleanRegion(#1||#2&,{Disk({0,0}),Disk({3,0},1)})");
    check("RegionUnion(BooleanRegion(#1||#2&,{Disk(),Disk({3,0},1)}), Disk({6,0},1))", //
        "BooleanRegion(#1||#2||#3&,{Disk({0,0}),Disk({3,0},1),Disk({6,0},1)})");
    check("RegionIntersection(Region(Disk({0,0},2)), Disk({0,0},1))", //
        "Disk({0,0},1)");
    check("RegionIntersection(RegionUnion(Ball(), ImplicitRegion(x==0,{x,y,z})), Cube())", //
        "BooleanRegion((#1||#2)&&#3&,{Ball(),ImplicitRegion(x==0,{x,y,z}),Cube()})");
    check("RegionDifference(Cube(), RegionUnion(Ball(), ImplicitRegion(x==0,{x,y,z})))", //
        "BooleanRegion(#1&&!(#2||#3)&,{Cube(),Ball(),ImplicitRegion(x==0,{x,y,z})})");
    // an empty part adds nothing, a full one covers everything, a repeated one counts once
    check("RegionUnion(Disk(), EmptyRegion(2))", //
        "Disk({0,0})");
    check("RegionUnion(Disk(), FullRegion(2))", //
        "FullRegion(2)");
    check("RegionUnion(Disk(), Disk())", //
        "Disk({0,0})");
    check("RegionUnion(Interval({0,1}), Interval({3,4}))", //
        "Interval({0,1},{3,4})");
    check("RegionDifference(Disk(), Disk())", //
        "EmptyRegion(2)");
    check("RegionDifference(Disk(), EmptyRegion(2))", //
        "Disk({0,0})");
    check("RegionDifference(Disk(), FullRegion(2))", //
        "EmptyRegion(2)");
    check("RegionUnion(Disk(), Ball())", //
        "RegionUnion(Disk({0,0}),Ball())");
    check("RegionDimension(RegionUnion(Disk(), Line({{0,0},{1,1}})))", //
        "2");
  }

  @Test
  public void testRegionNearestInfiniteFlats() {
    // a line through two points and a line through a point in a direction
    check("RegionNearest(InfiniteLine({{1,1},{4,5}}), {2,7})", //
        "{106/25,133/25}");
    check("RegionNearest(InfiniteLine({2,0,1},{1,2,2}), {0,3,0})", //
        "{20/9,4/9,13/9}");
    // a plane through three points and a plane through a point spanned by two directions
    check("RegionNearest(InfinitePlane({{2,0,0},{0,4,0},{0,0,4}}), {0,0,0})", //
        "{4/3,2/3,2/3}");
    check("RegionNearest(InfinitePlane({0,0,0,1},{{1,0,0,0},{0,1,1,0}}), {3,1,5,2})", //
        "{3,3,3,1}");
    // a machine number gives a machine result
    check("RegionNearest(InfiniteLine({{0,0},{2,1}}), {1.5,0})", //
        "{1.2,0.6}");
    // coincident points, a zero direction and parallel directions span no line or plane
    check("RegionNearest(InfiniteLine({{1,1},{1,1}}), {2,3})", //
        "RegionNearest(InfiniteLine({{1,1},{1,1}}),{2,3})");
    check("RegionNearest(InfiniteLine({1,1},{0,0}), {2,3})", //
        "RegionNearest(InfiniteLine({1,1},{0,0}),{2,3})");
    check("RegionNearest(InfinitePlane({{0,0,0},{1,2,0},{2,4,0}}), {1,1,1})", //
        "RegionNearest(InfinitePlane({{0,0,0},{1,2,0},{2,4,0}}),{1,1,1})");
    check("RegionNearest(InfinitePlane({0,0,0},{{1,1,0},{-2,-2,0}}), {1,1,1})", //
        "RegionNearest(InfinitePlane({0,0,0},{{1,1,0},{-2,-2,0}}),{1,1,1})");
    // a list of points gives the list of nearest points
    check("RegionNearest(InfiniteLine({{0,0},{2,1}}), {{5,0},{0,5}})", //
        "{{4,2},{2,1}}");
    // symbolic coordinates
    check("RegionNearest(InfiniteLine({0,c},{0,1}), {u,v})", //
        "{0,v}");
    // a plane of the plane is all of it
    check("RegionNearest(InfinitePlane({{1,1},{2,1},{1,3}}), {4,-7})", //
        "{4,-7}");
  }

  @Test
  public void testRegionDistanceInfiniteFlats() {
    check("RegionDistance(InfiniteLine({{1,1},{4,5}}), {2,7})", //
        "14/5");
    check("RegionDistance(InfinitePlane({{2,0,0},{0,4,0},{0,0,4}}), {0,0,0})", //
        "2*Sqrt(2/3)");
    check("RegionDistance(InfinitePlane({0,0,0,1},{{1,0,0,0},{0,1,1,0}}), {3,1,5,2})", //
        "3");
    check("RegionDistance(InfiniteLine({0,0,0},{0,0,1.0}), {3,4,1})", //
        "5.0");
    check("RegionDistance(InfiniteLine({{0,0},{2,1}}), {{5,0},{0,5}})", //
        "{Sqrt(5),2*Sqrt(5)}");
    // the distance to a plane spanned by parallel directions is the distance to their line
    check("RegionDistance(InfinitePlane({0,0,0},{{0,1,1},{0,3,3}}), {2,1,0})", //
        "3/Sqrt(2)");
    // a line in the zero direction has no distance to measure
    check("RegionDistance(InfiniteLine({1,4},{0,0}), {3,3})", //
        "Indeterminate");
    check("RegionDistance(InfinitePlane({{1,1,1},{1,1,1},{1,1,1}}), {0,2,0})", //
        "Indeterminate");
  }

  @Test
  public void testRegionIntersectionInfiniteFlats() {
    // a segment through a plane, and one which stops short of it
    check("RegionIntersection(InfinitePlane({0,0,0},{{1,0,0},{0,1,0}}), Line({{1,2,-1},{3,4,3}}))", //
        "Point({{3/2,5/2,0}})");
    check("RegionIntersection(InfinitePlane({0,0,0},{{1,0,0},{0,1,0}}), Line({{0,0,1},{1,1,2}}))", //
        "EmptyRegion(3)");
    check("RegionIntersection(InfiniteLine({1,0},{0,1}), Line({{0,0},{3,3}}))", //
        "Point({{1,1}})");
    // a polyline crossing the line at one of its corners meets it there once
    check("RegionIntersection(InfiniteLine({{0,2},{1,2}}), Line({{0,0},{1,2},{2,4}}))", //
        "Point({{1,2}})");
    // a machine polyline with a corner on the line meets it there once
    check("RegionIntersection(InfiniteLine({0.1,0.2},{0.3,0.7}), Line({{-1.4,2.5},{0.271,0.599},{4.4,-1.1}}))", //
        "Point({{0.271,0.599}})");
    // a polyline which crosses the line twice at one point, in segments which aren't adjacent
    check("RegionIntersection(InfiniteLine({{0,0},{1,0}}), Line({{0,-1},{0,1},{1,1},{-1,-1}}))", //
        "Point({{0,0},{0,0}})");
    // a machine number only spreads into the coordinates it enters
    check("RegionIntersection(Line({{0.,0},{4,2}}), InfiniteLine({{0,1},{1,1}}))", //
        "Point({{2.0,1}})");
    check("RegionIntersection(Line({{0.,0},{4,2.}}), InfiniteLine({{0,1},{1,1}}))", //
        "Point({{2.0,1.0}})");
    // a segment or a line lying in the other region is itself the intersection
    check("RegionIntersection(InfiniteLine({{0,0},{1,1}}), Line({{2,2},{5,5}}))", //
        "Line({{2,2},{5,5}})");
    // the segments of a polyline lying on the line, if its other crossings lie on them
    check("RegionIntersection(InfiniteLine({{0,1},{1,1}}), Line({{0,0},{1,1},{4,1},{5,3},{6,1},{7,1}}))", //
        "Line({{{1,1},{4,1}},{{6,1},{7,1}}})");
    check("RegionIntersection(InfiniteLine({{0,1},{1,1}}), Line({{1,1},{4,1},{5,3},{2,-1}}))", //
        "Line({{{1,1},{4,1}}})");
    check("RegionIntersection(InfinitePlane({0,0,2},{{1,0,0},{0,1,0}}), InfiniteLine({0,0,2},{3,4,0}))", //
        "InfiniteLine({0,0,2},{3,4,0})");
    // two lines, or a line and a plane, cross in a single point
    check("RegionIntersection(InfiniteLine({{0,0},{1,2}}), InfiniteLine({{3,0},{3,1}}))", //
        "Point({3,6})");
    check("RegionIntersection(InfinitePlane({0,0,0},{{1,0,0},{0,1,0}}), InfiniteLine({1,1,1},{1,0,-1}))", //
        "Point({2,1,0})");
    // two planes of space meet in a line through its point nearest to the origin
    check("RegionIntersection(InfinitePlane({0,0,3},{{1,0,0},{0,1,0}}), InfinitePlane({2,0,0},{{0,1,0},{0,0,1}}))", //
        "InfiniteLine({2,0,3},{0,1,0})");
    check("RegionIntersection(InfinitePlane({0,0,3},{{1,0,0},{0,1,0}}), InfinitePlane({0,0,1},{{1,1,0},{0,1,0}}))", //
        "EmptyRegion(3)");
    // parallel lines, skew lines and a line parallel to a plane don't meet
    check("RegionIntersection(InfiniteLine({{0,0},{1,2}}), InfiniteLine({{1,0},{2,2}}))", //
        "EmptyRegion(2)");
    check("RegionIntersection(InfiniteLine({{0,0,0},{1,0,0}}), InfiniteLine({{0,1,1},{0,2,1}}))", //
        "EmptyRegion(3)");
    check("RegionIntersection(InfinitePlane({0,0,1},{{1,0,0},{0,1,0}}), InfiniteLine({0,0,0},{1,1,0}))", //
        "EmptyRegion(3)");
  }

  @Test
  public void testRegionIntersection() {
    // one region is itself, and a region intersected with itself is itself
    check("RegionIntersection(Disk({0,0},1))", //
        "Disk({0,0},1)");
    check("RegionIntersection(Disk({0,0},1), Disk({0,0},1))", //
        "Disk({0,0},1)");
    // boxes overlap in a box, and keep exact corners and the head they were written with
    check("RegionIntersection(Rectangle({0,0},{2,2}), Rectangle({1,1},{3,3}))", //
        "Rectangle({1,1},{2,2})");
    check("RegionIntersection(Cuboid({0,0},{2,2}), Cuboid({1,1},{3,3}))", //
        "Cuboid({1,1},{2,2})");
    check("RegionIntersection(Cuboid({0,0,0},{2,2,2}), Cuboid({1,1,1},{3,3,3}))", //
        "Cuboid({1,1,1},{2,2,2})");
    check("Area(RegionIntersection(Rectangle({0,0},{2,2}), Rectangle({1,1},{3,3})))", //
        "1");
    // boxes that do not overlap meet in nothing
    check("RegionIntersection(Rectangle({0,0},{1,1}), Rectangle({5,5},{6,6}))", //
        "EmptyRegion(2)");
    // balls about one centre: the smallest lies inside the others
    check("RegionIntersection(Disk({0,0},2), Disk({0,0},1))", //
        "Disk({0,0},1)");
    check("RegionIntersection(Ball({0,0,0},2), Ball({0,0,0},1))", //
        "Ball({0,0,0},1)");
    // regions that lie apart from one another meet in nothing
    check("RegionIntersection(Disk({0,0},1), Disk({9,9},1))", //
        "EmptyRegion(2)");
    // intervals of the line have an intersection of their own
    check("RegionIntersection(Interval({0,3}), Interval({1,5}))", //
        "Interval({1,3})");
    // nothing lies in the empty region; everything lies in the full one
    check("RegionIntersection(Disk({0,0},1), EmptyRegion(2))", //
        "EmptyRegion(2)");
    check("RegionIntersection(Disk({0,0},1), FullRegion(2))", //
        "Disk({0,0},1)");
    check("RegionIntersection(FullRegion(2), FullRegion(2))", //
        "FullRegion(2)");
    // formula regions over the same variables are one formula region
    check("RegionIntersection(ImplicitRegion(x^2+y^2<1,{x,y}), ImplicitRegion(x>0,{x,y}))", //
        "ImplicitRegion(x^2+y^2<1&&x>0,{x,y})");
    // intersecting is associative
    check("RegionIntersection(RegionIntersection(Disk({0,0},2), Disk({0,0},1)), Disk({0,0},3))", //
        "Disk({0,0},1)");
    // two disks that are not concentric cannot be drawn as one shape, so the intersection is
    // carried as the condition a point has to meet - which still answers who lies in both
    check("ToString(RegionIntersection(Disk({0,0},2), Disk({0,3},2)), InputForm)", //
        "BooleanRegion(#1&&#2&,{Disk({0,0},2),Disk({0,3},2)})");
    check("RegionMember(RegionIntersection(Disk({0,0},2), Disk({0,3},2)), {x,y})", //
        "x^2+y^2<=4&&x^2+(3-y)^2<=4");
    // a BooleanRegion written by hand answers the same way
    check("RegionMember(BooleanRegion(#1 || #2 &, {Disk({0,0},1), Disk({3,0},1)}), {3,0})", //
        "True");
    check("RegionMember(RegionIntersection(Disk({0,0},1), Disk({1,0},1)), {1/2,0})", //
        "True");
    check("RegionMember(RegionIntersection(Disk({0,0},1), Disk({3,0},1)), {1/2,0})", //
        "False");
    check("RegionEmbeddingDimension(RegionIntersection(Disk({0,0},2), Disk({0,3},2)))", //
        "2");
    // parts of different spaces are no region at all, and RegionIntersection::regdims says so
    check("RegionIntersection(Disk({0,0},1), Ball({0,0,0},1))", //
        "RegionIntersection(Disk({0,0},1),Ball({0,0,0},1))");
    // an intersection carried as a BooleanRegion asks for all of its parts, so intersecting it
    // again takes it apart rather than nesting it
    check("RegionIntersection(Disk({1,0},2), RegionIntersection(Disk({0,0},2), Disk({0,3},2)))", //
        "BooleanRegion(#1&&#2&&#3&,{Disk({1,0},2),Disk({0,0},2),Disk({0,3},2)})");
    check(
        "RegionIntersection(Ball({0.5,0.5,0.5},0.5), RegionIntersection(Cube({0.5,0.5,0.5},1),"
            + " ImplicitRegion(x+y==1,{x,y,z})))", //
        // the long line is wrapped where the output wraps it
        "BooleanRegion(#1&&#2&&#3&,{Ball({0.5,0.5,0.5},0.5),Cube({0.5,0.5,0.5},1),ImplicitRegion(x+"
            + "y==\n1,{x,y,z})})");
    // a region that asks for either of its parts is inlined with its slots renumbered
    check(
        "RegionIntersection(Disk({0,0},2), BooleanRegion(#1||#2&, {Disk({0,3},2), Disk({1,1},1)}))", //
        "BooleanRegion(#1&&(#2||#3)&,{Disk({0,0},2),Disk({0,3},2),Disk({1,1},1)})");
  }

  /**
   * A solid and a plane meet in a flat cross section, which has an area although neither of the
   * two regions does. The cube cut by <code>x + y == 1</code> is a rectangle of the face diagonal
   * by the height, <code>Sqrt(2)</code>.
   */
  @Test
  public void testAreaOfABoxCutByAPlane() {
    checkNumeric("Area(RegionIntersection(Cube({0.5,0.5,0.5},1), ImplicitRegion(x+y==1,{x,y,z})))", //
        "1.4142135623730951");
    // straight through the middle: the unit square
    check("Area(RegionIntersection(Cube({0.5,0.5,0.5},1), ImplicitRegion(z==1/2,{x,y,z})))", //
        "1.0");
    // the long diagonal cuts a regular hexagon of 3*Sqrt(3)/4
    checkNumeric(
        "Area(RegionIntersection(Cube({0.5,0.5,0.5},1), ImplicitRegion(x+y+z==3/2,{x,y,z})))", //
        "1.299038105676658");
    // a Cuboid says the same as the Cube it equals
    checkNumeric(
        "Area(RegionIntersection(Cuboid({0,0,0},{1,1,1}), ImplicitRegion(x+y==1,{x,y,z})))", //
        "1.4142135623730951");
    // a plane that misses the box cuts nothing, and there is no region to measure
    check("Area(RegionIntersection(Cube({0.5,0.5,0.5},1), ImplicitRegion(x==10,{x,y,z})))", //
        "Area(BooleanRegion(#1&&#2&,{Cube({0.5,0.5,0.5},1),ImplicitRegion(x==10,{x,y,z})}))");
    // a surface that is not flat, and a region that asks for either part rather than both, are
    // left alone
    check("Area(RegionIntersection(Cube({0.5,0.5,0.5},1), ImplicitRegion(x^2+y==1,{x,y,z})))", //
        "Area(BooleanRegion(#1&&#2&,{Cube({0.5,0.5,0.5},1),ImplicitRegion(x^2+y==1,{x,y,z})}))");
    // a region that asks for either part is as wide as the cube, and a solid has no area
    check(
        "Area(BooleanRegion(#1||#2&, {Cube({0.5,0.5,0.5},1), ImplicitRegion(x+y==1,{x,y,z})}))", //
        "Undefined");
  }

  /**
   * A ball cut by a plane is a disk, and a ball and a box together cut the plane down to the part
   * of that disk lying inside the box's cross section.
   */
  @Test
  public void testAreaOfABallCutByAPlane() {
    // the great circle of the unit ball, whatever direction the plane runs in
    checkNumeric("Area(RegionIntersection(Ball({0,0,0},1), ImplicitRegion(z==0,{x,y,z})))", //
        "3.141592653589793");
    checkNumeric("Area(RegionIntersection(Ball({0,0,0},1), ImplicitRegion(x+y+z==0,{x,y,z})))", //
        "3.141592653589793");
    // a plane off the middle cuts a smaller disk, of radius Sqrt(r^2-d^2): here Sqrt(3)
    checkNumeric("Area(RegionIntersection(Ball({0,0,0},2), ImplicitRegion(z==1,{x,y,z})))", //
        "9.42477796076938");
    // a plane past the ball, and one tangent to it, cut nothing
    check("Area(RegionIntersection(Ball({0,0,0},2), ImplicitRegion(z==5,{x,y,z})))", //
        "Area(BooleanRegion(#1&&#2&,{Ball({0,0,0},2),ImplicitRegion(z==5,{x,y,z})}))");
    check("Area(RegionIntersection(Ball({0,0,0},2), ImplicitRegion(z==2,{x,y,z})))", //
        "Area(BooleanRegion(#1&&#2&,{Ball({0,0,0},2),ImplicitRegion(z==2,{x,y,z})}))");
    // a small ball which the plane misses inside the box
    check(
        "Area(RegionIntersection(Ball({0.5,0.5,0.5},0.1), RegionIntersection(Cube({0.5,0.5,0.5},1),"
            + " ImplicitRegion(x+y==1.9,{x,y,z}))))", //
        "Area(BooleanRegion(#1&&#2&&#3&,{Ball({0.5,0.5,0.5},0.1),Cube({0.5,0.5,0.5},1),ImplicitRegion(x+y==1.9,{x,y,z})}))");

    // the cube's inscribed ball meets the diagonal cross section at its great circle, and that
    // disk of radius 1/2 just fits inside the Sqrt(2) by 1 rectangle: Pi/4
    checkNumeric(
        "Area(RegionIntersection(Ball({0.5,0.5,0.5},0.5), RegionIntersection(Cube({0.5,0.5,0.5},1),"
            + " ImplicitRegion(x+y==1,{x,y,z}))))", //
        "0.7853981633974483");
    // a small ball about the middle of the cross section keeps its whole disk: Pi/100
    checkNumeric(
        "Area(RegionIntersection(Ball({0.5,0.5,0.5},0.1), RegionIntersection(Cube({0.5,0.5,0.5},1),"
            + " ImplicitRegion(x+y==1,{x,y,z}))))", //
        "0.03141592653589794");
    // a wider ball has the rectangle's two long sides cut a cap off its disk each
    checkNumeric(
        "Area(RegionIntersection(Ball({0.5,0.5,0.5},0.6), RegionIntersection(Cube({0.5,0.5,0.5},1),"
            + " ImplicitRegion(x+y==1,{x,y,z}))))", //
        "1.0409422430387167");
    // a ball about the rectangle's short side keeps half of its disk: Pi*0.4^2/2
    checkNumeric(
        "Area(RegionIntersection(Ball({1,0,0.5},0.4), RegionIntersection(Cube({0.5,0.5,0.5},1),"
            + " ImplicitRegion(x+y==1,{x,y,z}))))", //
        "0.25132741228718347");
    // a ball that swallows the box leaves the whole cross section
    checkNumeric(
        "Area(RegionIntersection(Ball({0.5,0.5,0.5},10), RegionIntersection(Cube({0.5,0.5,0.5},1),"
            + " ImplicitRegion(x+y==1,{x,y,z}))))", //
        "1.4142135623730951");
    // the parts may arrive in any order and as one intersection: Pi/16
    checkNumeric(
        "Area(RegionIntersection(Cuboid({0,0,0},{1,1,1}), ImplicitRegion(z==1/2,{x,y,z}),"
            + " Ball({0.5,0.5,0.5},0.25)))", //
        "0.19634954084936207");

    // a Sphere is a surface, and meets a plane in a circle rather than a disk, so it is left alone
    check("Area(RegionIntersection(Sphere({0,0,0},1), ImplicitRegion(z==0,{x,y,z})))", //
        "Area(BooleanRegion(#1&&#2&,{Sphere({0,0,0},1),ImplicitRegion(z==0,{x,y,z})}))");
    // two balls meet in a solid, which has a volume and no area
    check("Area(RegionIntersection(Ball({0,0,0},1), Ball({0,0,1},1)))", //
        "Undefined");
    check("Area(RegionIntersection(Ball({0,0,0},2), Ball({0,0,0},1)))", //
        "Undefined");
  }

  @Test
  public void testPolyhedronDataNetGraph() {
    // the unfolding as a graph: its points joined by the edges of the faces, a planar graph with
    // one face more than the solid
    check("Table(g = PolyhedronData(s, \"NetGraph\"); {Head(g), "
        + "Length(g[[1]]) == Length(PolyhedronData(s, \"NetCoordinates\")), "
        + "Length(g[[2]]) == Length(g[[1]]) - 1 + PolyhedronData(s, \"FaceCount\")}, "
        + "{s, {\"Octahedron\", \"Icosahedron\"}})", //
        "{{Graph,True,True},{Graph,True,True}}");
  }

  @Test
  public void testDelaunayMeshRoundingErrors() {
    // the points of a tilted grid are collinear and cocircular up to rounding errors only
    check("m=DelaunayMesh(Flatten(Table({i/10-j/7,i/7+j/10},{i,0,4},{j,0,4}),1)); {Area(m),MeshCellCount(m,2)}", //
        "{596/1225,32}");
    check("m=DelaunayMesh(Flatten(Table({i*Cos(0.3)-j*Sin(0.3),i*Sin(0.3)+j*Cos(0.3)},{i,0,9},{j,0,9}),1)); {Area(m),MeshCellCount(m,2)}", //
        "{81.0,162}");
    check("m=DelaunayMesh(Table({Cos(2*Pi*k/6.0),Sin(2*Pi*k/6.0)},{k,0,5})); {Area(m),MeshCellCount(m,2)}", //
        "{2.59808,4}");
    check("MeshCellCount(DelaunayMesh({{0,0},{1,0},{0,1/10^20}}),2)", //
        "1");
  }

  @Test
  public void testVolumeDegenerateSolids() {
    // a flat cuboid and a cylinder of zero height have no 3-volume
    check("{Volume(Cuboid({1,2,3},{4,2,5})),Volume(Cylinder({{1,1,1},{1,1,1}},2)),Volume(Cone({{0,1,0},{0,1,0}},3))}", //
        "{Undefined,Undefined,Undefined}");
    check("Volume(Cylinder({{0,0,1},{0,0,4}},-2))", //
        "Volume(Cylinder({{0,0,1},{0,0,4}},-2))");
    check("{Volume(Cuboid({1,2,3},{4,5,5})),Volume(Cylinder({{0,0,1},{0,0,4}},2))}", //
        "{18,12*Pi}");
  }

  @Test
  public void testAreaSelfIntersectingPolygon() {
    // the even-odd rule: both triangles of a bow tie
    check("Area(Polygon({{0,0},{6,3},{6,0},{0,3}}))", //
        "9");
    check("RegionMeasure(Polygon({{0,0},{6,3},{6,0},{0,3}}))", //
        "9");
    check("Area(Polygon({{0.0,0.0},{6.0,3.0},{6.0,0.0},{0.0,3.0}}))", //
        "9.0");
    // the inner pentagon of a pentagram is outside
    check("Area(Polygon(N(Table({Cos(4*Pi*k/5),Sin(4*Pi*k/5)},{k,0,4}))))", //
        "0.775677");
    // exact non-rational coordinates of a self-intersecting polygon
    check("Area(Polygon({{0,0},{Sqrt(2),Sqrt(2)},{Sqrt(2),0},{0,Sqrt(2)}}))", //
        "Area(Polygon({{0,0},{Sqrt(2),Sqrt(2)},{Sqrt(2),0},{0,Sqrt(2)}}))");
    check("Area(Polygon({{0,0},{5,0},{5,2},{0,2}}))", //
        "10");
    // two loops through a shared vertex, with opposite and with equal orientation
    check("Area(Polygon({{0,0},{2,0},{1,1},{0,2},{2,2},{1,1}}))", //
        "2");
    check("Area(Polygon({{0,0},{2,0},{1,1},{2,2},{0,2},{1,1}}))", //
        "2");
    check("Area(Polygon({{0,0},{4,0},{2,2},{4,4},{0,4},{2,2},{1,2}}))", //
        "9");
    // exact non-rational coordinates of edges which only touch
    check("Area(Polygon(Sqrt(2)*{{0,0},{2,0},{1,1},{2,2},{0,2},{1,1}}))", //
        "4");
  }

  /** The area of a polygon which lies in a plane of a space with more than 3 dimensions. */
  @Test
  public void testAreaInFourDimensions() {
    check("Area(Triangle({{0,0,0,0},{1,0,0,1},{0,1,1,0}}))", //
        "1");
    check("Area(Polygon({{0,0,0,0},{1,0,0,0},{1,1,0,0},{0,1,0,0}}))", //
        "1");
    check("Area(Polygon({{0,0,0,0},{1,0,0,0},{1,1,0,0},{0,1,0,1}}))", //
        "Area(Polygon({{0,0,0,0},{1,0,0,0},{1,1,0,0},{0,1,0,1}}))");
  }

  /** The parts of a polygon which crosses itself do not cancel in a space with more than 3 dimensions. */
  @Test
  public void testAreaOfCrossingPolygonInFourDimensions() {
    check("Area(Polygon({{0,0,0,0},{3,3,0,0},{3,0,0,0},{0,3,0,0}}))", //
        "9/2");
    check("Area(Polygon({{0,0,0,0},{1,1,1,1},{1,0,1,0},{0,1,0,1}}))", //
        "1");
    check("Area(Polygon({{0.0,0,0,0},{1,1,1,1},{1,0,1,0},{0,1,0,1}}))", //
        "1.0");
  }

  /** The moments of inertia of an ellipsoid, a cylinder and a cone. */
  @Test
  public void testMomentsOfEllipsoidCylinderCone() {
    check("MomentOfInertia(Ellipsoid({0,0,0},{1,2,3}))", //
        "{{104/5*Pi,0,0},{0,16*Pi,0},{0,0,8*Pi}}");
    check("MomentOfInertia(Cylinder({{0,0,-1},{0,0,1}},2))", //
        "{{32/3*Pi,0,0},{0,32/3*Pi,0},{0,0,16*Pi}}");
    check("MomentOfInertia(Cone({{0,0,0},{0,0,4}},2))", //
        "{{32/5*Pi,0,0},{0,32/5*Pi,0},{0,0,32/5*Pi}}");
    check("RegionMoment(Ellipsoid({0,0},{2,3}),{2,0})", //
        "6*Pi");
  }

  /** The measure of the common part, the union and the difference of two convex regions. */
  @Test
  public void testMeasureOfTwoRegions() {
    check("Area(RegionIntersection(Rectangle({0,0},{3,2}),Rectangle({1,1},{5,5})))", //
        "2");
    check("Area(RegionUnion(Rectangle({0,0},{3,2}),Rectangle({1,1},{5,5})))", //
        "20");
    check("Area(RegionIntersection(Triangle({{0,0},{4,0},{0,4}}),Rectangle({0,0},{3,3})))", //
        "7");
    check("Volume(RegionIntersection(Ball({0,0,0},2),Ball({2,0,0},2)))", //
        "10/3*Pi");
    check("RegionMeasure(RegionIntersection(Cuboid({0,0,0},{2,2,2}),Cuboid({1,1,1},{3,4,5})))", //
        "1");
    check("RegionMeasure(RegionDifference(Cuboid({0,0,0},{2,2,2}),Cuboid({1,1,1},{3,4,5})))", //
        "7");
  }

  /** Two regions without a common part, and one region inside of the other. */
  @Test
  public void testMeasureOfDisjointAndNestedRegions() {
    check("Area(RegionIntersection(Disk({0,0},2),Disk({5,0},1)))", //
        "0");
    check("Area(RegionDifference(Disk({0,0},1),Disk({0,0},3)))", //
        "0");
    check("Volume(RegionIntersection(Ball({0,0,0},1),Ball({9,0,0},2)))", //
        "0");
    check("Volume(RegionUnion(Ball({0,0,0},1),Ball({9,0,0},2)))", //
        "12*Pi");
    check("Volume(EmptyRegion(3))", //
        "0");
  }

  /**
   * A convex region lies in another one if its corners do; a disk needs the distance of the
   * centers.
   */
  @Test
  public void testRegionWithinConvex() {
    check("RegionWithin(Disk({0,0},3),Disk({1,0},2))", //
        "True");
    check("RegionWithin(Disk({0,0},3),Disk({1,0},5/2))", //
        "False");
    check("RegionWithin(Ball({0,0,0},4),Cuboid({0,0,0},{2,2,2}))", //
        "True");
    check("RegionWithin(Rectangle({0,0},{4,4}),Triangle({{1,1},{3,1},{2,3}}))", //
        "True");
  }
}
