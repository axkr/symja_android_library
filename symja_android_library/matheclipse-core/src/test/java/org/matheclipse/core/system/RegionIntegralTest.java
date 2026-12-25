package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Exact integrals over regions, their measures and centroids. */
public class RegionIntegralTest extends ExprEvaluatorTestCase {

  @Test
  public void testPolynomials() {
    check("Integrate(x^2+3*y, Element({x,y}, Disk({1,2},{3,1})))", //
        "111/4*Pi");
    check("Integrate(x^2*z, Element({x,y,z}, Ball({1,0,2},3)))", //
        "1008/5*Pi");
    check("Integrate(x^2, Element({x,y}, Disk({0,0},r)))", //
        "1/4*Pi*r^4");
    check("Integrate(x+y, Element({x,y}, Triangle({{0,0},{3,0},{0,2}})))", //
        "5");
    check("Integrate(x*y*z, Element({x,y,z}, Tetrahedron({{0,0,0},{2,0,0},{0,1,0},{1,1,3}})))", //
        "7/20");
  }

  @Test
  public void testFunctions() {
    check("Integrate(1/(1+x^2+y^2), Element({x,y}, Disk({0,0},3)))", //
        "Pi*Log(10)");
    check("Integrate(E^z, Element({x,y,z}, Ball()))", //
        "(4*Pi)/E");
    check("Integrate(z, Element({x,y,z}, Cone({{0,0,0},{0,0,3}},2)))", //
        "3*Pi");
    check("Integrate(E^(-x^2-y^2), Element({x,y}, Disk({0,0},r)))", //
        "Pi-Pi/E^r^2");
  }

  @Test
  public void testCurvesSurfacesAndPoints() {
    check("Integrate(x+y^2, Element({x,y}, Circle({1,0},2)))", //
        "12*Pi");
    check("Integrate(x^2, Element({x,y,z}, Sphere({1,1,1},2)))", //
        "112/3*Pi");
    check("Integrate(x^2, Element({x,y}, Line({{0,0},{1,2},{3,1}})))", //
        "14/3*Sqrt(5)");
    check("Integrate(x*y, Element({x,y}, Point({{1,2},{3,4}})))", //
        "14");
  }

  @Test
  public void testImplicitAndParametric() {
    check("Integrate(x+y, Element({x,y}, ImplicitRegion(x+y<=3&&x>=0&&y>=x^2,{x,y})))", //
        "1/120*(-269+221*Sqrt(13))");
    check("Integrate(u+v, Element({u,v}, ParametricRegion({s^2,s*w},{{s,0,1},{w,0,2}})))", //
        "9/5");
    check("Area(ImplicitRegion(x^2<=y<=x,{x,y}))", //
        "1/6");
    check("Area(ParametricRegion({r*Cos(t),r*Sin(t)},{{r,0,2},{t,0,Pi}}))", //
        "2*Pi");
    check("Volume(ImplicitRegion(x+y+2*z<=1&&x>=0&&y>=0&&z>=0,{x,y,z}))", //
        "1/12");
    check("RegionCentroid(ImplicitRegion(x^2<=y<=x,{x,y}))", //
        "{1/2,2/5}");
    check("RegionBounds(ImplicitRegion(x^2+4*y^2<=4,{x,y}))", //
        "{{-2,2},{-1,1}}");
  }

  @Test
  public void testUnevaluated() {
    check("Integrate(g(x,y), Element({x,y}, Disk()))", //
        "Integrate(g(x,y),{x,y}∈Disk())");
    check("Integrate(x, Element({x,y,z}, Disk()))", //
        "Integrate(x,{x,y,z}∈Disk())");
    check("Integrate(x, Element({x,y}, foo))", //
        "Integrate(x,{x,y}∈foo)");
  }

  @Test
  public void testBooleWithSymbolicBounds() {
    check("Integrate(Boole(a^2<=y<=1), {y,-Infinity,Infinity})", //
        "Piecewise({{1-a^2,a>-1&&a<1}},0)");
    check("Integrate(Boole(a<=y<=3), {y,-Infinity,Infinity})", //
        "Piecewise({{3-a,a<=3}},0)");
    check("Integrate(Boole(5<=y<=3), {y,-Infinity,Infinity})", //
        "0");
    check("Integrate(Boole(-a^2-1<=y<=1), {y,-Infinity,Infinity})", //
        "2+a^2");
  }

  @Test
  public void testBooleOfSeveralVariables() {
    // reversed bounds don't describe an empty region
    check("Integrate(Boole(x+y<1), {x,1,0}, {y,0,1})", //
        "-1/2");
    check("Integrate(Boole(x^2<=y<=1), {x,-Infinity,Infinity}, {y,-Infinity,Infinity})", //
        "4/3");
    check("Integrate(Boole(x+y+z<3/2), {x,0,1}, {y,0,1}, {z,0,1})", //
        "1/2");
    check("Integrate(x*Boole(x^2+y^2<=1&&x>0), {x,-Infinity,Infinity}, {y,-Infinity,Infinity})", //
        "2/3");
  }

  @Test
  public void testDiskSector() {
    check("Integrate(1, Element({x,y}, Disk({0,0},1,{0,Pi/2})))", //
        "Pi/4");
    check("Integrate(x*y, Element({x,y}, Disk({0,0},{2,1},{0,Pi/2})))", //
        "1/2");
  }

  @Test
  public void testParametrizationWhichIsNotOneToOne() {
    // two turns, a line which is run through twice and a disk with negative radii
    check("RegionMeasure(ParametricRegion({Cos(t),Sin(t)},{{t,0,4*Pi}}))", //
        "RegionMeasure(ParametricRegion({{Cos(t),Sin(t)},0<=t<=4*Pi},{t}))");
    check("RegionMeasure(ParametricRegion({t^2,0},{{t,-1,1}}))", //
        "RegionMeasure(ParametricRegion({{t^2,0},-1<=t<=1},{t}))");
    check("Area(ParametricRegion({r*Cos(t),r*Sin(t)},{{r,-1,1},{t,0,2*Pi}}))", //
        "Area(ParametricRegion({{r*Cos(t),r*Sin(t)},-1<=r<=1&&0<=t<=2*Pi},{r,t}))");
    check("RegionCentroid(ParametricRegion({Cos(t),Sin(t)},{{t,0,3*Pi}}))", //
        "RegionCentroid(ParametricRegion({{Cos(t),Sin(t)},0<=t<=3*Pi},{t}))");
  }

  @Test
  public void testParametrizationWhichIsOneToOne() {
    check("RegionMeasure(ParametricRegion({3+Cos(2*t),1+Sin(2*t)},{{t,0,Pi}}))", //
        "2*Pi");
    check("RegionMeasure(ParametricRegion({t^2,t},{{t,-1,1}}))", //
        "Sqrt(5)+ArcSinh(2)/2");
    check("Area(ParametricRegion({p+q,p-q},{{p,0,1},{q,0,1}}))", //
        "2");
    check("Area(ParametricRegion({Sin(p)*Cos(t),Sin(p)*Sin(t),Cos(p)},{{p,0,Pi},{t,0,2*Pi}}))", //
        "4*Pi");
  }

  @Test
  public void testEmptyRegionHasNoComplexBounds() {
    check("RegionBounds(ImplicitRegion(x^2+y^2<=-1,{x,y}))", //
        "RegionBounds(ImplicitRegion(x^2+y^2<=-1,{x,y}))");
  }

  @Test
  public void testVectorsAndProjections() {
    check("Integrate(p,Element(p,Disk({3,1},2)))", //
        "{12*Pi,4*Pi}");
    check("Integrate(p.p,Element(p,Disk({3,1},2)))", //
        "48*Pi");
    check("Integrate(p,Element(p,Interval({1,3})))", //
        "{4}");
    check("RegionBounds(ImplicitRegion(x>=y^2+1,{x,y}))", //
        "{{1,Infinity},{-Infinity,Infinity}}");
    check("Volume(ImplicitRegion(x^2+y^2<=1,{x,y}))", //
        "Undefined");
    check("Integrate(p,Element({p,q},Ball()))", //
        "Integrate(p,{p,q}∈Ball())");
    check("Integrate(Boole(b^2<=y<=4),{y,-Infinity,Infinity})", //
        "Piecewise({{4-b^2,b>-2&&b<2}},0)");
    check("Integrate(Boole(y>3*x&&y<x^2+2),{y,-Infinity,Infinity})", //
        "Piecewise({{2-3*x+x^2,x<1||x>2}},0)");
  }
}
