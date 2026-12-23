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
        "Graphics({{Point({1,2})}},Axes->True,Frame->False)");
    check("InputForm(Show(Graphics({Point({1,2})}),{Axes->True},PlotRange->All))", //
        "Graphics({{Point({1,2})}},Axes->True,PlotRange->All)");
    check("InputForm(Show(Graphics({Point({1,2})}),{}))", //
        "Graphics({Point({1,2})})");
    // the options follow a graphic
    check("Show({Axes->True})", //
        "Show({Axes->True})");
  }
}
