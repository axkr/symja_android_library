package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Plots over a range with an infinite bound. The coordinate <code>x</code> stands at
 * <code>10*x/(5+Sqrt(25+x^2))</code> on the axis, which ends at 10.
 */
public class InfiniteRangeTest {

  private static final String LABELS = "{-Infinity,-20,-10,-5,-2,0,2,5,10,20,Infinity}";

  private ExprEvaluator evaluator;

  @BeforeEach
  public void setUp() throws InterruptedException {
    Locale.setDefault(Locale.US);
    Config.MAX_AST_SIZE = Integer.MAX_VALUE;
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
}
