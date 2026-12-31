package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * What a function does while a plot samples it: <code>Throw</code> and <code>Abort</code> leave the
 * plot, a pole is a gap without a message, and the variables of all ranges reach the function.
 */
public class PlotSampledFunctionTest extends ExprEvaluatorTestCase {

  /** The Throw at a sample is caught outside the plot, and the function ran once more only. */
  private void checkThrow(String plot) {
    check("k = 0; stop := (k++; Throw(\"left\")); {Catch(" + plot + "), k}", //
        "{left,1}");
  }

  @Test
  public void testThrowLeavesTheVectorPlots() {
    checkThrow("VectorPlot({stop, u}, {u, 0, 1}, {v, 0, 1})");
    checkThrow("StreamPlot({stop, u}, {u, 0, 1}, {v, 0, 1})");
    checkThrow("VectorPlot3D({stop, u, v}, {u, 0, 1}, {v, 0, 1}, {w, 0, 1})");
    checkThrow("LineIntegralConvolutionPlot({stop, u}, {u, 0, 1}, {v, 0, 1})");
  }

  @Test
  public void testThrowInOnePartOfTheRange() {
    checkThrow("Plot(If(u > 0.75, stop, u), {u, 0, 1})");
    checkThrow("ContourPlot(If(u > 0.75, stop, u), {u, 0, 1}, {v, 0, 1})");
    checkThrow("DensityPlot(If(u > 0.75, stop, u), {u, 0, 1}, {v, 0, 1})");
    checkThrow("ParametricPlot({u, If(u > 0.75, stop, u)}, {u, 0, 1})");
    checkThrow("ParametricPlot3D({u, u, If(u > 0.75, stop, u)}, {u, 0, 1})");
    checkThrow("SphericalPlot3D(If(u > 0.75, stop, 1), {u, 0, 1}, {v, 0, 1})");
    checkThrow("RegionPlot3D(If(u > 0.75, stop, u) > 0, {u, 0, 1}, {v, 0, 1}, {w, 0, 1})");
  }

  @Test
  public void testThrowInARegionFunction() {
    checkThrow("Plot(u, {u, 0, 1}, RegionFunction -> (stop &))");
    checkThrow("Plot3D(u, {u, 0, 1}, {v, 0, 1}, RegionFunction -> (stop &))");
    checkThrow("RegionPlot(u > v, {u, 0, 1}, {v, 0, 1}, RegionFunction -> (stop &))");
  }

  @Test
  public void testAbortLeavesThePlot() {
    check("k = 0; {CheckAbort(VectorPlot({k++; Abort(), u}, {u, 0, 1}, {v, 0, 1}), \"gone\"), k}", //
        "{gone,1}");
    check("k = 0; {CheckAbort(NIntegrate(If(u > 0.75, k++; Abort(), u), {u, 0, 1}), \"gone\"), k}", //
        "{gone,1}");
  }

  @Test
  public void testThrowLeavesNIntegrate() {
    checkThrow("NIntegrate(If(u > 0.75, stop, u), {u, 0, 1})");
  }

  private void checkMessages(String expression, String messages) {
    check("EvaluationData(" + expression + ")[\"MessagesText\"]", messages);
  }

  @Test
  public void testZeroTestWithoutMessage() {
    checkMessages("PossibleZeroQ(ArcTanh(Tanh(2*u))-2*u)", "{}");
  }

  @Test
  public void testPoleWithoutMessage() {
    checkMessages("Plot(1/u^2, {u, -1, 1})", "{}");
    checkMessages("Plot3D(1/(u*v), {u, -1, 1}, {v, -1, 1})", "{}");
    checkMessages("RegionPlot(1/(u*v) > 1, {u, -1, 1}, {v, -1, 1})", "{}");
    checkMessages("ParametricPlot({1/u, u}, {u, -1, 1})", "{}");
    checkMessages("DiscretePlot(1/m, {m, -2, 2})", "{}");
    checkMessages("DiscretePlot3D(1/m, {m, -2, 2}, {n, 0, 1})", "{}");
  }

  @Test
  public void testMessageOfTheFunction() {
    String own =
        "own::msg = \"value `1`\"; own(a_?NumericQ) := (If(a > 0.9, Message(own::msg, 7)); a); ";
    for (String plot : new String[] {"DensityPlot(own(u), {u, 0, 1}, {v, 0, 1}, PlotPoints -> 4)",
        "ContourPlot(own(u), {u, 0, 1}, {v, 0, 1}, PlotPoints -> 4)",
        "RegionPlot(own(u) > v, {u, 0, 1}, {v, 0, 1}, PlotPoints -> 4)",
        "SphericalPlot3D(own(u), {u, 0, 1}, {v, 0, 1}, PlotPoints -> 4)",
        "ParametricPlot3D({own(u), u, u}, {u, 0, 1}, PlotPoints -> 4)",
        "DiscretePlot(own(m), {m, 0, 2})"}) {
      check(own + "EvaluationData(" + plot + ")[\"MessagesText\"]", //
          "{}");
    }
    // an iterator without a value is a mistake in the call
    checkMessages("DiscretePlot(m, {m, b})", //
        "{Table::iterb: Iterator {m,b} does not have appropriate bounds.}");
  }

  @Test
  public void testRegionPlotConstantAndRegionFunction() {
    String area = "boxArea(g_) := Total(Map(Abs(Det({#[[2]] - #[[1]], #[[3]] - #[[1]]})) &, "
        + "Module({c = First(Cases(g, _GraphicsComplex, Infinity))}, "
        + "Map(c[[1, #]] &, Join @@ Cases(c, Polygon(l_) :> l, Infinity)))));";
    // the whole box is made of rectangles
    check(area + " boxArea(RegionPlot(True, {u, 0, 3}, {v, 0, 2}, PlotPoints -> 4))", //
        "6.0");
    check(area + " Round(boxArea(RegionPlot(True, {u, 0, 3}, {v, 0, 2}, PlotPoints -> 6, "
        + "RegionFunction -> Function({a, b}, a < 1))), 0.01)", //
        "2.0");
    check("Cases(RegionPlot(False, {u, 0, 3}, {v, 0, 2}), _Polygon, Infinity)", //
        "{}");
  }

  @Test
  public void testConstantDensityAndComplexPlot() {
    check("Length(Cases(DensityPlot(5, {u, 0, 1}, {v, 0, 1}, PlotPoints -> 4), "
        + "_Raster | _Polygon, Infinity)) > 0", //
        "True");
    check("Head(ComplexPlot(3 + I, {w, 0, 1 + I}, PlotPoints -> 4))", //
        "Graphics");
  }

  /** The ranges of the points of a surface along the axes. */
  private void checkBox(String plot, String box) {
    check("Round(Map(MinMax, Transpose(First(Cases(" + plot
        + ", GraphicsComplex(p_, __) :> p, Infinity)))), 0.05)", box);
  }

  @Test
  public void testRevolutionPlot3DStartsAtTheXAxis() {
    // a quarter turn from the x axis to the y axis
    checkBox("RevolutionPlot3D(t, {t, 0, 2}, {p, 0, Pi/2})", //
        "{{0.0,2.0},{0.0,2.0},{0.0,2.0}}");
    checkBox("RevolutionPlot3D(t, {t, 0, 2}, {p, 0, Pi})", //
        "{{-2.0,2.0},{0.0,2.0},{0.0,2.0}}");
    // a range written downwards
    checkBox("RevolutionPlot3D(t, {t, 2, 0}, {p, Pi, 0})", //
        "{{-2.0,2.0},{0.0,2.0},{0.0,2.0}}");
  }

  @Test
  public void testRevolutionAxisNames() {
    checkBox("RevolutionPlot3D({t, 1}, {t, 0, 2}, RevolutionAxis -> \"X\")", //
        "{{0.0,2.0},{-1.0,1.0},{-1.0,1.0}}");
    checkBox("RevolutionPlot3D({t, 0.5}, {t, 1, 2}, RevolutionAxis -> \"Y\")", //
        "{{-2.05,2.05},{0.0,0.0},{-2.05,2.05}}");
    check("RevolutionPlot3D(t, {t, 0, 2}, RevolutionAxis -> \"Z\")[[1]] === "
        + "RevolutionPlot3D(t, {t, 0, 2})[[1]]", //
        "True");
    // a direction {x, z}
    check("RevolutionPlot3D(t, {t, 0, 2}, RevolutionAxis -> {1, 1})[[1]] === "
        + "RevolutionPlot3D(t, {t, 0, 2}, RevolutionAxis -> {1, 0, 1})[[1]]", //
        "True");
  }

  @Test
  public void testRevolutionPlot3DOfTheAngle() {
    // a ramp which rises with the angle
    checkBox("RevolutionPlot3D(t + p, {t, 0, 1}, {p, 0, Pi})", //
        "{{-1.0,1.0},{0.0,1.0},{0.0,4.15}}");
  }

  @Test
  public void testRevolutionPlot3DRange() {
    check("RevolutionPlot3D(t, {t, 0})", //
        "RevolutionPlot3D(t,{t,0})");
    checkMessages("RevolutionPlot3D(t, {t, 0})",
        "{RevolutionPlot3D::pllim: Range specification {t,0} is not of the form {x, xmin, xmax}.}");
  }

  @Test
  public void testUnsetMessage() {
    check("obj::one = \"first\"; obj::two = \"second\"; obj::one =.; {obj::one, obj::two}", //
        "{obj::one,second}");
    check("Unset(obj::two); Messages(obj)", //
        "{}");
    check("Quiet({Unset(obj::two), Plot::argx =.})", //
        "{$Failed,$Failed}");
  }

  @Test
  public void testDiscretePlotIterator() {
    // the points are in increasing order
    check("Cases(DiscretePlot(m^2, {m, {2, 7, 4}}), Point(p_) :> p, Infinity)", //
        "{{{2,4},{4,16},{7,49}}}");
    check("Cases(DiscretePlot({m, 2*m}, {m, 5, 1, -2}), Point(p_) :> p, Infinity)", //
        "{{{1,1},{3,3},{5,5}},{{1,2},{3,6},{5,10}}}");
    check("DiscretePlot(m, {m, 5, 2})", //
        "DiscretePlot(m,{m,5,2})");
    checkMessages("DiscretePlot(m, {m, 5, 2})", //
        "{DiscretePlot::eitr: The iterator {m,5,2} should correspond to a nonempty set of numbers.}");
  }

  @Test
  public void testHistogramHeightSpecification() {
    check("Histogram({1, 3, 3, 4}, {1}, \"nothing\")", //
        "Histogram({1,3,3,4},{1},nothing)");
    checkMessages("Histogram({1, 3, 3, 4}, {1}, \"nothing\")", //
        "{Histogram::hspec: The height specification nothing is not one of the named height "
            + "functions or a function that can be used to compute the heights for each bin.}");
    check("Head(Histogram({1, 3, 3, 4}, {1}, \"CDF\"))", //
        "Graphics");
  }

  @Test
  public void testContourSpecification() {
    checkMessages("ContourPlot3D(w, {u, 0, 1}, {v, 0, 1}, {w, 0, 1}, Contours -> -3)", //
        "{Contours::ilevels: -3 is not a valid contour specification.}");
    checkMessages("ContourPlot3D(w, {u, 0, 1}, {v, 0, 1}, {w, 0, 1}, Contours -> {b, 1/2})", //
        "{Contours::ilevels: {b,1/2} is not a valid contour specification.}");
    checkMessages("ContourPlot3D(w, {u, 0, 1}, {v, 0, 1}, {w, 0, 1}, Contours -> {1/3, 1/2})", //
        "{}");
  }

  /** A contour which covers a side of the box, or a plane inside it, is drawn as a rectangle. */
  @Test
  public void testContourOnTheBox() {
    String area = "faceArea(g_) := Module({m = First(Cases(g, GraphicsComplex(p_, __) :> p, "
        + "Infinity)), f = Join @@ Cases(g, Polygon(l_) :> l, Infinity)}, "
        + "Total(Map(Norm(Cross(m[[#[[2]]]] - m[[#[[1]]]], m[[#[[3]]]] - m[[#[[1]]]]))/2 &, f))); ";
    for (String plane : new String[] {"u == 0", "0 == u", "u == 3", "3 == u", "v == 0", "0 == w",
        "w == 3", "u == 1"}) {
      check(area + "Round(faceArea(ContourPlot3D(" + plane + ", {u, 0, 3}, {v, 0, 3}, {w, 0, 3}, "
          + "PlotPoints -> 5, Mesh -> None)), 0.001)", //
          "9.0");
    }
  }

  @Test
  public void testValuesOfTheContours() {
    check("Round(Union(Cases(ContourPlot(u + v, {u, 0, 1}, {v, 0, 1}, Contours -> {1/2, 3/2}), "
        + "Tooltip(_, l_) :> l, Infinity)), 0.01)", //
        "{0.5,1.5}");
    // an equation has no value to tell, a label of the plot takes the place of the values
    check("Cases(ContourPlot(u == v, {u, 0, 1}, {v, 0, 1}), _Tooltip, Infinity)", //
        "{}");
    check("Union(Cases(ContourPlot(Tooltip(u + v, \"sum\"), {u, 0, 1}, {v, 0, 1}), "
        + "Tooltip(_, l_) :> l, Infinity))", //
        "{sum}");
  }

  /** <code>PlotRange -&gt; r</code>. */
  @Test
  public void testScalarPlotRange() {
    check("PlotRange /. Options(ListPlot({2, 4, 7}, PlotRange -> 3))", //
        "{{0.0,3.0},{0.0,3.0}}");
    check("PlotRange /. Options(ListLinePlot({2, 4, 7}, PlotRange -> 3))", //
        "{{0.0,3.0},{0.0,3.0}}");
    check("PlotRange /. Options(ListLinePlot({2, 4, 7}, PlotRange -> {0, 3}))", //
        "{{0.0,3.0},{0.0,3.0}}");
    check("PlotRange /. Options(Plot3D(u*v, {u, 0, 1}, {v, 0, 2}, PlotRange -> 3))", //
        "{{0.0,1.0},{0.0,2.0},{-3.0,3.0}}");
    check("PlotRange /. Options(ListPlot3D({{1, 2}, {3, 4}}, PlotRange -> 3))", //
        "{All,All,{-3.0,3.0}}");
  }

  @Test
  public void testPaddingOfAllValues() {
    check("PlotRangePadding /. Options(Plot(u^2, {u, 0, 1}, PlotRange -> All))", //
        "{Automatic,Scaled(0.05)}");
  }

  @Test
  public void testParametricPlotOfAPoint() {
    // a curve in the plane has two coordinates
    check("Length(Cases(ParametricPlot({{t, 1, 2*t, 5}}, {t, 0, 1}), _Line, Infinity))", //
        "0");
    check("Length(Cases(ParametricPlot({{t, 1}, {2*t, 5}}, {t, 0, 1}), _Line, Infinity))", //
        "2");
  }

  @Test
  public void testUnsetOfAMessageWhichIsNotThere() {
    checkMessages("Unset(own2::none)", //
        "{Unset::norep: Assignment on own2 for own2::none not found.}");
    checkMessages("Plot::argx =.", //
        "{Unset::norep: Assignment on Plot for Plot::argx not found.}");
  }

  @Test
  public void testShowOfOneGraphic() {
    check("InputForm(Show(Graphics({Point({3, 2})}), Axes -> True))", //
        "Graphics({Point({3,2})},Axes->True)");
  }
}
