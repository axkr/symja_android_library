package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.system.TestTags;

/**
 * Plots over a range with an infinite bound. The coordinate <code>x</code> stands at
 * <code>10*x/(5+Sqrt(25+x^2))</code> on the axis, which ends at 10.
 */
@Execution(ExecutionMode.CONCURRENT)
@Order(TestTags.LONG_RUNNING_FIRST)
public class InfiniteRangeTest {

  private static final String LABELS = "{-Infinity,-20,-10,-5,-2,0,2,5,10,20,Infinity}";

  private ExprEvaluator evaluator;

  @BeforeEach
  public void setUp() throws InterruptedException {
    Locale.setDefault(Locale.US);
    F.await();
    EvalEngine engine = new EvalEngine(true);
    EvalEngine.set(engine);
    engine.init();
    evaluator = new ExprEvaluator(engine, false, (short) 100);
    evaluator.eval("option(g_,o_):=First(Cases(g,(o->v_):>v,Infinity))");
    evaluator.eval("points(g_):=First(Cases(g,GraphicsComplex(p_,___):>p,Infinity))");
  }

  private void check(String input, String expected) {
    assertEquals(expected, evaluator.eval(input).toString().replaceAll("\\s", ""), input);
  }

  @Test
  public void aSurfaceOverThePlaneReachesItsLimits() {
    String plot = "Plot3D(ArcTan(x)*ArcTan(y/2),{x,-Infinity,Infinity},{y,-Infinity,Infinity})";
    check("Head(" + plot + ")", "Graphics3D");
    check("Chop(Max(points(" + plot + ")[[All,3]])-Pi^2/4,0.0001)", "0");
    check("option(" + plot + ",Ticks)[[1,All,2]]", LABELS);
    check("option(" + plot + ",Ticks)[[2,All,2]]", LABELS);
    check("option(" + plot + ",Ticks)[[3]]", "Automatic");
  }

  @Test
  public void theTicksStandAtTheirCoordinates() {
    check("Max(Abs(Map(#[[1]]-10*#[[2]]/(5+Sqrt(25+#[[2]]^2))&,"
        + "option(Plot(Cos(x)/(1+x^2),{x,-Infinity,Infinity}),Ticks)[[1,2;;-2]])))<10^(-12)",
        "True");
  }

  @Test
  public void theCurveGoesThroughItsPoints() {
    // x^2/(3+x^2) in the position s of x = 100*s/(100-s^2)
    check("Max(Map(Abs(#[[2]]-(100*#[[1]]/(100-#[[1]]^2))^2/(3+(100*#[[1]]/(100-#[[1]]^2))^2))&,"
        + "First(Cases(Plot(x^2/(3+x^2),{x,0,Infinity},PlotRange->All),Line(p_):>p,Infinity))))"
        + "<10^(-9)", "True");
  }

  @Test
  public void everyPlotOverTheLineOrThePlaneTakesAnInfiniteRange() {
    for (String plot : new String[] {"Plot(Exp(-x),{x,0,Infinity}", "Plot(Exp(x),{x,-Infinity,0}",
        "Plot(Exp(-x),{x,Infinity,0}", "LogPlot(1/(2+x^2),{x,-Infinity,Infinity}",
        "ContourPlot(x/(2+x^2+y^2),{x,-Infinity,Infinity},{y,0,Infinity}",
        "DensityPlot(x/(2+x^2+y^2),{x,-Infinity,Infinity},{y,0,3}"}) {
      IExpr graphics = evaluator.eval(plot + ")");
      assertTrue(graphics.isAST(org.matheclipse.core.expression.S.Graphics), plot);
      assertFalse(evaluator.eval("Cases(" + plot + "),_Line|_Polygon|_Raster,Infinity)")
          .argSize() == 0, plot + " draws nothing");
    }
  }

  @Test
  public void aFrameIsLabelledAtItsNearEdges() {
    String plot = "ContourPlot(x/(2+x^2+y^2),{x,-Infinity,Infinity},{y,1,3})";
    check("option(" + plot + ",FrameTicks)[[2,1,All,2]]", LABELS);
    check("Union(option(" + plot + ",FrameTicks)[[2,2,All,2]])", "{}");
    check("option(" + plot + ",FrameTicks)[[1]]", "{Automatic,Automatic}");
  }

  @Test
  public void aRangeFarOutHasItsOwnTicks() {
    check("option(Plot(1/x,{x,100,Infinity}),Ticks)[[1,All,2]]", "{100,200,500,1000,Infinity}");
  }

  @Test
  public void theOptionsTakeCoordinates() {
    check("option(Plot(1/(1+x^2),{x,0,Infinity},Ticks->{{2,{5,\"five\"}},Automatic}),Ticks)",
        "{{{1.92582,2},{4.14214,five}},Automatic}");
    check("option(Plot3D(x/(1+x^2),{x,0,Infinity},{y,0,1},Ticks->None),Ticks)", "None");
    // the edge of the region is the coordinate 5, at 4.14214
    check("Round(Min(points(Plot3D(ArcTan(x),{x,-Infinity,Infinity},{y,0,1},"
        + "RegionFunction->(#1>5&)))[[All,1]]),0.01)", "4.14");
    check("Length(Cases(Plot(ArcTan(x),{x,-Infinity,Infinity},Exclusions->{x==3}),"
        + "Line(p_):>p,Infinity))", "2");
  }

  @Test
  public void theMeshOfASurfaceIsTheLineAtZero() {
    String plot = "Length(Cases(Plot3D(ArcTan(x)*ArcTan(y),{x,-Infinity,Infinity},"
        + "{y,-Infinity,Infinity},BoundaryStyle->None";
    check(plot + "),_Line,Infinity))", "2");
    check(plot + ",Mesh->Automatic),_Line,Infinity))", "2");
    check(plot + ",Mesh->None),_Line,Infinity))", "0");
    check(plot + ",Mesh->4),_Line,Infinity))", "8");
  }

  @Test
  public void aLegendNamesTheFunctionAsItIsWritten() {
    check("Cases(Plot({x^2,Exp(-x^2)},{x,0,Infinity},PlotLegends->\"Expressions\"),"
        + "LineLegend(_,names_):>names,Infinity)", "{{x^2,E^(-x^2)}}");
  }

  @Test
  public void aRangeWithoutExtentOrWithADependentOneIsNotPlotted() {
    assertTrue(((IAST) evaluator.eval("Plot3D(x*y,{x,Infinity,Infinity},{y,0,1})")).head()
        .toString().equals("Plot3D"));
    assertTrue(((IAST) evaluator.eval("Plot3D(x*y,{x,-Infinity,Infinity},{y,0,x})")).head()
        .toString().equals("Plot3D"));
  }

  @Test
  public void negativeInfinityIsWrittenWithItsSign() {
    IExpr graphics = evaluator.eval("Plot3D(ArcTan(x),{x,-Infinity,Infinity},{y,0,1})");
    String svg = SVGGraphics3D.toSVG((IAST) graphics);
    assertTrue(svg.contains("-\u221E"), "the label -Infinity");
    assertFalse(svg.contains("Infinity"), "no label in words");
  }

  @Test
  public void aLogarithmicAxisRunsOverThePowersOfTen() {
    check("option(LogLinearPlot(x/(20+x),{x,1,Infinity}),Ticks)[[1,All,2]]",
        "{1,10,Superscript(10,5),Superscript(10,10),Superscript(10,20),Infinity}");
    check("First(option(LogLinearPlot(Exp(-x),{x,0,Infinity}),Ticks)[[1,All,2]])", "0");
    // the coordinate 10^5 stands where 5 stands on a linear axis
    check("Round(Cases(option(LogLinearPlot(x/(20+x),{x,1,Infinity},"
        + "Ticks->{{100000},Automatic}),Ticks),_Real,Infinity),0.0001)", "{4.1421}");
    // the curve at the position s is the function at 10^(100*s/(100-s^2))
    check("Max(Map(Abs(#[[2]]-1/(1+20*10^(-100*#[[1]]/(100-#[[1]]^2))))&,"
        + "First(Cases(LogLinearPlot(x/(20+x),{x,1,Infinity},PlotRange->All),"
        + "Line(p_):>p,Infinity))))<10^(-9)", "True");
  }

  @Test
  public void aLogarithmicAxisHasNoNegativeEnd() {
    check("Head(LogLinearPlot(ArcTan(x),{x,-Infinity,Infinity}))", "LogLinearPlot");
  }

  @Test
  public void aDoublyLogarithmicCurveKeepsItsPeak() {
    for (String range : new String[] {"{x,0.001,1000}", "{x,0,Infinity}"}) {
      // one line, in logarithms or in values, whose highest value is 1/2
      String lines = "Cases(LogLogPlot(x/(1+x^2)," + range + "),Line(p_):>p,Infinity)";
      check("Length(" + lines + ")", "1");
      check("Abs(Max(First(" + lines + ")[[All,2]])-Log(1/2))<0.01||Abs(Max(First(" + lines
          + ")[[All,2]])-1/2)<0.01", "True");
    }
  }

  @Test
  public void aParameterRunsToInfinity() {
    // from (-Pi/2, 0) through (0, 1) to (Pi/2, 0)
    String points = "First(Cases(ParametricPlot({ArcTan(t),1/(1+t^2)},{t,-Infinity,Infinity},"
        + "PlotRange->All),Line(p_):>p,Infinity))";
    check("Max(Map(Abs(#[[2]]-Cos(#[[1]])^2)&," + points + "))<10^(-9)", "True");
    check("Chop(First(" + points + ")+{Pi/2,0},0.0001)", "{0,0}");
    check("Chop(Last(" + points + ")-{Pi/2,0},0.0001)", "{0,0}");
    // a parameter has no axis
    check("Cases(ParametricPlot({ArcTan(t),1/(1+t^2)},{t,-Infinity,Infinity}),"
        + "HoldPattern(Ticks->_List),Infinity)", "{Ticks->{Automatic,Automatic}}");
    check("Head(ParametricPlot({ArcTan(u),v/(1+u^2)},{u,-Infinity,Infinity},{v,1,2}))",
        "Graphics");
  }

  @Test
  public void aCurveWhichTurnsForeverHasNoChords() {
    String smallest = "Min(Map(Norm,Flatten(Cases(";
    String circle = smallest + "ParametricPlot({Cos(t),Sin(t)},{t,0,Infinity})";
    check(circle + ",Line(p_):>(Most(p)+Rest(p))/2,Infinity),1)))>0.98", "True");
    // the circle is measured by itself, not by the larger curve beside it
    String both = smallest + "ParametricPlot({{Cos(t),Sin(t)},{t,5+t^2}},{t,-Infinity,3})";
    check(both + ",Line(p_):>(Most(p)+Rest(p))/2,Infinity),1)))>0.98", "True");
    check("Max(Abs(points(ParametricPlot3D({Cos(t),Sin(t),t},{t,-Infinity,Infinity},"
        + "PlotPoints->50))[[All,3]]))<20", "True");
    String polar = smallest + "PolarPlot(1+1/(1+t),{t,-1/2,Infinity})";
    check(polar + ",Line(p_):>(Most(p)+Rest(p))/2,Infinity),1)))>0.98", "True");
    check("Min(Map(Norm(Take(#,2))&,points(ParametricPlot3D({Cos(t),Sin(t),t/(5+t)},"
        + "{t,0,Infinity}))))>0.98", "True");
    check("Length(points(ParametricPlot3D({Cos(t),Sin(t),t/(5+t)},{t,0,Infinity},"
        + "PlotPoints->Automatic)))", "1200");
  }

  @Test
  public void anAngleRunsToInfinity() {
    // the radius of every point belongs to its angle up to whole turns
    check("Max(Map(Abs(Sin(-10*Log(Norm(#))-ArcTan(#[[1]],#[[2]])))&,"
        + "First(Cases(PolarPlot(Exp(-t/10),{t,0,Infinity},PlotRange->All),"
        + "Line(p_):>p,Infinity))[[1;;100]]))<10^(-9)", "True");
  }

  @Test
  public void aSurfaceOfInfiniteParametersReachesItsLimits() {
    String plot = "ParametricPlot3D({ArcTan(u),ArcTan(v),u*v/(1+u^2+v^2)},"
        + "{u,-Infinity,Infinity},{v,-Infinity,Infinity}";
    check("Chop(Max(points(" + plot + "))[[All,1]])-Pi/2,0.0001)", "0");
    // the region function is given the parameters behind the coordinates
    check("Round(Min(points(" + plot + ",RegionFunction->(#4>5&)))[[All,1]]),0.01)", "1.37");
  }

  @Test
  public void theOriginOfTheAxesIsACoordinate() {
    check("Round(option(Plot(ArcTan(x),{x,-Infinity,Infinity},AxesOrigin->{5,0}),AxesOrigin),"
        + "0.01)", "{4.14,0.0}");
  }

  /** The graphics drawn over or under the plot are given in the coordinates of the plot. */
  @Test
  public void epilogAndPrologTakeCoordinates() {
    String plot = "option(Plot(ArcTan(x),{x,-Infinity,Infinity},Epilog->";
    // the coordinates 2, 5, 10 stand at 1.92582, 4.14214, 6.18034
    check(plot + "Point({10,1})),Epilog)", "Point({6.18034,1})");
    check(plot + "{Red,PointSize(0.02),Point({{2,1},{-5,1}}),Line({{{2,0},{5,3}}}),"
        + "Text(\"a\",{10,1},{-1,0})}),Epilog)",
        "{RGBColor(1,0,0),PointSize(0.02),Point({{1.92582,1},{-4.14214,1}}),"
            + "Line({{{1.92582,0},{4.14214,3}}}),Text(a,{6.18034,1},{-1,0})}");
    check(plot + "{Point(Scaled({1/2,1/3})),Text(\"b\",Scaled({1/2,1})),"
        + "Inset(Graphics(Point({10,1})),{10,1},{2,2}),Tooltip(Point({5,1}),\"{2,5}\")}),"
        + "Epilog)",
        "{Point(Scaled({1/2,1/3})),Text(b,Scaled({1/2,1})),"
            + "Inset(Graphics(Point({10,1})),{6.18034,1},{2,2}),"
            + "Tooltip(Point({4.14214,1}),{2,5})}");
    // a box from 2 to 10, and a disc which fills the box from 0 to 10
    check(plot + "Rectangle({2,0},{10,1})),Epilog)", "Rectangle({1.92582,0},{6.18034,1})");
    check(plot + "Disk({5,1},5)),Epilog)", "Disk({3.09017,1},{3.09017,5})");
    check("option(Plot(ArcTan(x),{x,0,Infinity},Prolog->Point({Infinity,1})),Prolog)",
        "Point({9.99999,1})");
    check(plot + "GraphicsComplex({{2,1},{5,1}},Line({1,2}))),Epilog)",
        "GraphicsComplex({{1.92582,1},{4.14214,1}},Line({1,2}))");
    check("option(ContourPlot(ArcTan(x)*y,{x,0,1},{y,0,Infinity},Epilog->Point({5,5})),Epilog)",
        "Point({5,4.14214})");
    check("option(LogLinearPlot(1/(1+x),{x,1,Infinity},Epilog->Point({100000,1/2})),Epilog)",
        "Point({4.14214,1/2})");
    // the axes of a curve are the ones of its points
    check("option(ParametricPlot({ArcTan(t),1/(1+t^2)},{t,-Infinity,Infinity},"
        + "Epilog->Point({1,1})),Epilog)", "Point({1,1})");
  }

  /** A curve is broken at a coordinate which is given as a number. */
  @Test
  public void numbersInExclusionsAreCoordinates() {
    // the coordinates 5 and 20 and the power 5 of 10 stand at 4.142, 7.808 and 4.142
    checkEnds("Plot(ArcTan(x),{x,-Infinity,Infinity},Exclusions->{20})", "{7.808,10}");
    checkEnds("Plot(ArcTan(x),{x,-Infinity,Infinity},Exclusions->5)", "{4.142,10}");
    checkEnds("Plot(ArcTan(x),{x,-Infinity,Infinity},Exclusions->{5,x==20})",
        "{4.142,7.808,10}");
    // a logarithmic axis is sampled up to 9.5
    checkEnds("LogLinearPlot(1/(1+x),{x,1,Infinity},Exclusions->{-2,100000})", "{4.142,9.5}");
    // the parameter 2, where the curve is at 2/3
    checkEnds("ParametricPlot({t/(1+t),Exp(-t)},{t,0,Infinity},Exclusions->{2})", "{2/3,1}");
  }

  /** The lines of a plot end next to these numbers, one step of the sampling away at most. */
  private void checkEnds(String plot, String ends) {
    String last = "Map(#[[-1,1]]&,Cases(" + plot + ",Line(p_):>p,Infinity))";
    check("Length(" + last + ")==Length(" + ends + ")", "True");
    check("Max(Abs(" + last + "-" + ends + "))<0.35", "True");
  }
}
