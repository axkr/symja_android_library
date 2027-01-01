package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>ContourPlot</code> and <code>ContourPlot3D</code> over <code>Element(vars, region)</code>. */
public class ContourPlotOverRegionTest extends ExprEvaluatorTestCase {

  private static final String PARTS = "s=Cases(First(p),_GraphicsComplex,Infinity);";

  /** The box is the bounding box of the region, and the surfaces end at the region. */
  @Test
  public void testSurfacesEndAtTheRegion() {
    check("p=ContourPlot3D(x^2+2*y-z,Element({x,y,z},Ball({1,0,0},2)),PlotPoints->12);" + PARTS
        + "{Head(p),Lookup(Options(p),PlotRange),Length(s),"
        + "Max(Map(Norm(#-{1,0,0})&,Flatten(Map(First,Most(s)),1)))<2+10^-6}", //
        "{Graphics3D,{{-1.0,3.0},{-2.0,2.0},{-2.0,2.0}},4,True}");
    check("Lookup(Options(ContourPlot3D(x+y+z,Element({x,y,z},Cuboid({0,0,0},{1,2,3})),"
        + "PlotPoints->6)),PlotRange)", //
        "{{0.0,1.0},{0.0,2.0},{0.0,3.0}}");
  }

  /** The boundary of the region is a translucent hull after the surfaces. */
  @Test
  public void testRegionBoundaryStyle() {
    String plot = "ContourPlot3D(x+y==z,Element({x,y,z},Ball({0,0,0},2)),PlotPoints->8";
    check("p=" + plot + ");h=Last(First(p));v=First(h);"
        + "{Length(First(p)),FreeQ(h,_Line),Cases(h,_Opacity|_Hue,Infinity),"
        + "Max(Abs(Map(Norm,v)-2))<0.01,Lookup(Options(p),Lighting)}", //
        "{2,True,{Opacity(0.3),Hue(0.6,0.3,0.95)},True,Automatic}");
    check("Count(" + plot + ",RegionBoundaryStyle->None),_GraphicsComplex,Infinity)", //
        "1");
    check("h=Last(First(" + plot + ",RegionBoundaryStyle->Green)));"
        + "Cases(h,_Opacity|_RGBColor,Infinity)", //
        "{Opacity(0.3),RGBColor(0,1,0)}");
    // without a region there is no hull
    check("Count(ContourPlot3D(x+y==z,{x,-2,2},{y,-2,2},{z,-2,2},PlotPoints->8),"
        + "_GraphicsComplex,Infinity)", //
        "1");
  }

  /** The hull has a smooth rim where the region touches its bounding box. */
  @Test
  public void testHullOfARegionWithFlatFaces() {
    check("h=First(Last(First(ContourPlot3D(x+y+z,Element({x,y,z},Cylinder({{0,0,-1},{0,0,1}},1)),"
        + "PlotPoints->6))));face=Select(h,Chop(#[[3]]-1,10^-6)==0&);"
        + "rim=Select(face,Norm(Most(#))>0.999&);"
        + "{Length(rim)>60,Max(Differences(Sort(Map(ArcTan(#[[1]],#[[2]])&,rim))))<0.2}", //
        "{True,True}");
  }

  /** A point has to satisfy the <code>RegionFunction</code> as well. */
  @Test
  public void testRegionFunctionAndRegion() {
    check("p=ContourPlot3D(x+y==z,Element({x,y,z},Ball({0,0,0},2)),PlotPoints->10,"
        + "RegionFunction->Function({x,y,z},x>1/2),RegionBoundaryStyle->None);"
        + "v=First(First(Cases(p,_GraphicsComplex,Infinity)));{Min(Map(First,v))>0.499,Max(Map(Norm,v))<2+10^-6}", //
        "{True,True}");
    check("p=ContourPlot(x*y,Element({x,y},Disk({0,0},2)),PlotPoints->10,MaxRecursion->0,"
        + "RegionFunction->Function({x,y},x>1/2));"
        + "v=Flatten(Cases(p,Polygon(l_,___):>l,Infinity),1);"
        + "v=If(MatrixQ(v,NumberQ),v,First(Cases(p,GraphicsComplex(l_,___):>l,Infinity)));"
        + "{Min(Map(First,v))>0.499,Max(Map(Norm,v))<2+10^-3}", //
        "{True,True}");
  }

  /** An unbounded direction gets a finite range, and the plot still ends at the region. */
  @Test
  public void testUnboundedRegion() {
    check("p=ContourPlot3D(x*y*z,Element({x,y,z},ImplicitRegion(x+2*y<=z,{x,y,z})),"
        + "PlotPoints->10);" + PARTS + "{Lookup(Options(p),PlotRange),Length(s),"
        + "Max(Map(#[[1]]+2*#[[2]]-#[[3]]&,Flatten(Map(First,Most(s)),1)))<10^-6}", //
        "{{{-1.0,1.0},{-1.0,1.0},{-1.0,1.0}},4,True}");
    String range = ",PlotPoints->6)),PlotRange)";
    check("Lookup(Options(ContourPlot3D(x+y+z,Element({x,y,z},"
        + "ImplicitRegion(x>=2&&y^2+z^2<=9,{x,y,z}))" + range, //
        "{{2.0,8.0},{-3.0,3.0},{-3.0,3.0}}");
    check("Lookup(Options(ContourPlot3D(x+y+z,Element({x,y,z},HalfSpace({1,1,-1},0))" + range, //
        "{{-1.0,1.0},{-1.0,1.0},{-1.0,1.0}}");
  }

  /** The bounds of a region without <code>RegionBounds</code> come from its condition. */
  @Test
  public void testBoundsFromTheCondition() {
    check("Lookup(Options(ContourPlot3D(x+y+z,Element({x,y,z},"
        + "RegionDifference(Ball({0,0,0},2),Ball({2,0,0},2))),PlotPoints->6)),PlotRange)", //
        "{{-2.0,1.0},{-2.0,2.0},{-2.0,2.0}}");
    check("Head(ContourPlot(x*y,Element({x,y},RegionUnion(Disk({0,0},1),Disk({1,0},1))),"
        + "PlotPoints->6))", //
        "Graphics");
  }

  /** The variables are local, as the ones of iterators are. */
  @Test
  public void testVariablesAreLocal() {
    check("x=7;{Head(ContourPlot3D(x*y*z,Element({x,y,z},Ball()),PlotPoints->6)),"
        + "Head(ContourPlot(x*y,Element({x,y},Disk()),PlotPoints->6)),x}", //
        "{Graphics3D,Graphics,7}");
  }

  /** A region of another dimension or without bounds leaves the call as it is, with a message. */
  @Test
  public void testNoRegionInSpace() {
    check("Check(ContourPlot3D(x*y*z,Element({x,y},Disk())),failed,ContourPlot3D::pllim)", //
        "failed");
    check("Check(ContourPlot(x*y,Element({x,y},foo)),failed,ContourPlot::pllim)", //
        "failed");
    check("Check(ContourPlot3D(x+y,{x,0,1},{y,0,1}),failed,ContourPlot3D::argm)", //
        "failed");
  }
}
