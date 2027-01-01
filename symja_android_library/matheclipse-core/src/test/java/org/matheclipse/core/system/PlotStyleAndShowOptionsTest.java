package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Tests for a list of directives as the style of a single 3D object and for options in lists. */
public class PlotStyleAndShowOptionsTest extends ExprEvaluatorTestCase {

  private void checkStyles(String plot, String styles) {
    check("Union(Cases(" + plot + ", _Opacity|_RGBColor|_AbsoluteThickness, Infinity))", styles);
  }

  @Test
  public void testSingleSurface() {
    checkStyles("Plot3D(x-y,{x,0,1},{y,0,1},PlotPoints->4,PlotStyle->{Opacity(0.25),Red})", //
        "{Opacity(0.25),RGBColor(1,0,0)}");
    checkStyles("ParametricPlot3D({u,v,u-v},{u,0,1},{v,0,1},PlotPoints->4,PlotStyle->{Opacity(0.25),Red})", //
        "{Opacity(0.25),RGBColor(1,0,0)}");
    checkStyles("RevolutionPlot3D(t,{t,0,1},PlotPoints->4,PlotStyle->{Opacity(0.25),Red})", //
        "{Opacity(0.25),RGBColor(1,0,0)}");
    checkStyles("SphericalPlot3D(2,{a,0,Pi},{b,0,2*Pi},PlotPoints->4,PlotStyle->{Opacity(0.25),Red})", //
        "{Opacity(0.25),RGBColor(1,0,0)}");
  }

  @Test
  public void testSingleCurve() {
    checkStyles("ParametricPlot3D({t,1-t,t^2},{t,0,1},PlotPoints->4,PlotStyle->{AbsoluteThickness(5),Blue})", //
        "{AbsoluteThickness(5),RGBColor(0,0,1)}");
  }

  @Test
  public void testOneStylePerSurface() {
    check("Cases(#,_RGBColor,Infinity)& /@ (Plot3D({x,y},{x,0,1},{y,0,1},PlotPoints->4,"
        + "PlotStyle->{Red,Blue})[[1]])", //
        "{{RGBColor(1,0,0)},{RGBColor(0,0,1)}}");
  }

  @Test
  public void testShowOptionsInList() {
    check("InputForm(Show(Graphics({Point({1,2})}),{Axes->True,Frame->False}))", //
        "Graphics({Point({1,2})},Axes->True,Frame->False)");
    check("InputForm(Show(Graphics({Point({1,2})}),{Axes->True},PlotRange->All))", //
        "Graphics({Point({1,2})},Axes->True,PlotRange->All)");
    check("InputForm(Show(Graphics({Point({1,2})}),{}))", //
        "Graphics({Point({1,2})})");
    // the options follow a graphic
    check("Show({Axes->True})", //
        "Show({Axes->True})");
  }

  @Test
  public void testShowOptionsInNestedLists() {
    check("InputForm(Show(Graphics({Point({1,2})}),{{Axes->True},{{Frame->False}},PlotRange->All}))", //
        "Graphics({Point({1,2})},Axes->True,Frame->False,PlotRange->All)");
    // not only options
    check("Head(Quiet(Show(Graphics({Point({1,2})}),{{Axes->True},7})))", //
        "Show");
  }

  @Test
  public void testStyleWithoutColorKeepsTheDefaultColor() {
    // one of two surfaces, whose colours differ
    check("Cases(Plot3D({x,y},{x,0,1},{y,0,1},PlotPoints->4,"
        + "PlotStyle->Opacity(0.25)), Directive(_, c_RGBColor, ___):>c, Infinity)", //
        "{RGBColor(0.880722,0.611041,0.142051),RGBColor(0.368417,0.506779,0.709798)}");
    check("Cases(Plot3D({x,y},{x,0,1},{y,0,1},PlotPoints->4,PlotStyle->{Red,Opacity(0.25)})"
        + "/.(Lighting->_):>Nothing, _RGBColor, Infinity) === {RGBColor(1,0,0), RGBColor(0.368417,0.506779,0.709798)}", //
        "True");
    check("Cases(ParametricPlot3D({t,1-t,t^2},{t,0,1},PlotPoints->4,PlotStyle->Dashed),"
        + " _RGBColor, Infinity) === Cases(ParametricPlot3D({t,1-t,t^2},{t,0,1},PlotPoints->4),"
        + " _RGBColor, Infinity)", //
        "True");
    check("Cases(RegionPlot(x>y,{x,0,1},{y,0,1},PlotPoints->4,PlotStyle->Opacity(0.125),"
        + "BoundaryStyle->None), _Opacity|_RGBColor, Infinity)", //
        "{RGBColor(0.24,0.6,0.8),Opacity(0.125)}");
    // a style with a colour is opaque
    check("Cases(RegionPlot(x>y,{x,0,1},{y,0,1},PlotPoints->4,PlotStyle->Green,"
        + "BoundaryStyle->None), _Opacity|_RGBColor, Infinity)", //
        "{Opacity(1),RGBColor(0,1,0)}");
  }

  /** A style that is given makes the filling opaque, whether it names a colour or not. */
  @Test
  public void testRegionPlotOpacity() {
    check("Cases(RegionPlot(x+y<1,{x,0,1},{y,0,1},PlotPoints->4,PlotStyle->Dashed,"
        + "BoundaryStyle->None), _Directive, Infinity)", //
        "{Directive(RGBColor(0.24,0.6,0.8),AbsoluteThickness(2.0),Opacity(1),"
            + "Dashing({Small,Small}))}");
    check("Cases(RegionPlot(x+y<1,{x,0,1},{y,0,1},PlotPoints->4,BoundaryStyle->None),"
        + " _Opacity, Infinity)", //
        "{Opacity(0.3)}");
  }

  /** The highlight belongs to the default colour of a surface. */
  @Test
  public void testHighlightOfSurfaces() {
    check("Cases(DeleteCases(Plot3D({x,y},{x,0,1},{y,0,1},PlotPoints->4,"
        + "PlotStyle->{Red,Opacity(0.25)}), Lighting->_, Infinity), _Directive, Infinity)", //
        "{Directive(RGBColor(1,0,0)),Directive(Specularity(GrayLevel(1),3),"
            + "RGBColor(0.368417,0.506779,0.709798),Opacity(0.25))}");
    check("Cases(DeleteCases(RegionPlot3D(z<0,{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->4,"
        + "PlotStyle->Opacity(0.25)), Lighting->_, Infinity), _Directive, Infinity)", //
        "{Directive(Specularity(GrayLevel(1),3),RGBColor(0.880722,0.611041,0.142051),"
            + "Opacity(0.25))}");
  }

  /** A surface in its default colour carries lights in shades of that colour. */
  @Test
  public void testLightsOfSurfaces() {
    String lights = ",{x,0,1},{y,0,1},PlotPoints->4%s), (Lighting->l_List):>Length(l), Infinity)";
    check("Cases(Plot3D(x*y" + String.format(lights, ""), "{4}");
    check("Cases(Plot3D(x*y" + String.format(lights, ",PlotStyle->Opacity(0.5)"), "{4}");
    check("Cases(Plot3D({x,y}" + String.format(lights, ",PlotStyle->{Red,Opacity(0.5)}"), "{4}");
    // such lights would tint a colour the call chooses, and a Lighting of the call comes first
    check("Cases(Plot3D(x*y" + String.format(lights, ",PlotStyle->Green"), "{}");
    check("Cases(Plot3D(x*y" + String.format(lights, ",ColorFunction->Hue"), "{}");
    check("Cases(Plot3D(x*y" + String.format(lights, ",Lighting->\"Neutral\""), "{}");
  }

  @Test
  public void testColorOfPoints() {
    check("Cases(ListPointPlot3D({{1,2,3},{2,3,7}}), _RGBColor, Infinity)", //
        "{RGBColor(0.216,0.54,0.72)}");
  }

  /** The ranges of the angles may run downwards. */
  @Test
  public void testSphericalPlot3DReversedRange() {
    check("g=SphericalPlot3D(2,{a,Pi/2,0},{b,Pi,0},PlotPoints->9); "
        + "Round(MinMax/@Transpose(First(Cases(g,GraphicsComplex(v_,__):>v,{0,Infinity}))),0.01)", //
        "{{-2.0,2.0},{0.0,2.0},{0.0,2.0}}");
  }

  /** A list in the list of styles belongs to one curve, also if there is a single curve. */
  @Test
  public void testStylesPerCurveForSingleCurve() {
    check("Cases(Plot(x^2,{x,0,2},PlotStyle->{{Green,Thickness(0.03)},Blue}), "
        + "RGBColor(__)|Thickness(_), Infinity)", //
        "{RGBColor(0,1,0),Thickness(0.03)}");
    check("Cases(ListLinePlot({2,5,3},PlotStyle->{{Green,Thickness(0.03)},Blue}), "
        + "RGBColor(__)|Thickness(_), Infinity)", //
        "{RGBColor(0,1,0),Thickness(0.03)}");
  }

  /** The swatch of a legend has the colour of the curve. */
  @Test
  public void testLegendColorOfStyleList() {
    check("Cases(Plot(x^2,{x,0,2},PlotStyle->{Thickness(0.03),Green},PlotLegends->{\"p\"}), "
        + "LineLegend(c_,_):>c, Infinity)", //
        "{{RGBColor(0.0,1.0,0.0)}}");
    check("Cases(Plot({x,x^2},{x,0,2},PlotStyle->{{Thickness(0.03),Green},Blue},"
        + "PlotLegends->{\"p\",\"q\"}), LineLegend(c_,_):>c, Infinity)", //
        "{{RGBColor(0.0,1.0,0.0),RGBColor(0.0,0.0,1.0)}}");
  }

  /** With several curves the first label has the colour of the first curve. */
  @Test
  public void testLegendWithFewerLabelsThanCurves() {
    check("Cases(Plot({x,x^2},{x,0,2},PlotStyle->{Green,Blue},PlotLegends->{\"p\"}), "
        + "LineLegend(c_,_):>c, Infinity)", //
        "{{RGBColor(0.0,1.0,0.0)}}");
  }
}
