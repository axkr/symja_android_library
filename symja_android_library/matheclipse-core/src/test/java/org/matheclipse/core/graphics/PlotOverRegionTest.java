package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/** Plots of two variables over <code>Element({x, y}, region)</code> in place of two ranges. */
public class PlotOverRegionTest {

  private static ExprEvaluator evaluator;

  @BeforeAll
  public static void setUpEngine() {
    Locale.setDefault(Locale.US);
    Config.MAX_AST_SIZE = Integer.MAX_VALUE;
    Config.MAX_MATRIX_DIMENSION_SIZE = Integer.MAX_VALUE;
    try {
      F.await();
    } catch (InterruptedException ie) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(ie);
    }
    EvalEngine engine = new EvalEngine(true);
    EvalEngine.set(engine);
    engine.init();
    evaluator = new ExprEvaluator(engine, false, (short) 100);
    evaluator.eval("ClearAll(u,v,w,x,y,z)");
  }

  private static void assertSamePicture(String head, String expected, String actual) {
    IExpr picture = evaluator.eval(actual);
    assertEquals(head, picture.head().toString(), actual);
    assertEquals(evaluator.eval(expected), picture, actual);
  }

  /** A rectangle is the same as its two ranges, up to the last sample at the rounded end. */
  @Test
  public void testRectangle() {
    assertSamePicture("Graphics3D",
        "ParametricPlot3D({(3+Cos(v))*Sin(u),(3+Cos(v))*Cos(u),v+Sin(v)},{u,0,Pi},{v,-Pi/3,Pi})",
        "ParametricPlot3D({(3+Cos(v))*Sin(u),(3+Cos(v))*Cos(u),v+Sin(v)},"
            + "Element({u,v},Rectangle({0,-Pi/3},{Pi,Pi})))");
    assertSamePicture("Graphics3D", "Plot3D(x-y^2,{x,0,Pi},{y,0,1/3})",
        "Plot3D(x-y^2,Element({x,y},Rectangle({0,0},{Pi,1/3})))");
    assertSamePicture("Graphics", "ParametricPlot({u+v,u*v},{u,0,Pi},{v,0,1/3})",
        "ParametricPlot({u+v,u*v},Element({u,v},Rectangle({0,0},{Pi,1/3})))");
    assertSamePicture("Graphics", "DensityPlot(x-y^2,{x,0,Pi},{y,0,1/3})",
        "DensityPlot(x-y^2,Element({x,y},Rectangle({0,0},{Pi,1/3})))");
    assertSamePicture("Graphics", "ContourPlot(x-y^2,{x,0,Pi},{y,0,1/3})",
        "ContourPlot(x-y^2,Element({x,y},Rectangle({0,0},{Pi,1/3})))");
  }

  /** Any other region cuts the plot over its bounding box, at the arguments of the parameters. */
  @Test
  public void testRegionIsCutOut() {
    assertSamePicture("Graphics3D",
        "ParametricPlot3D({u,v,u*v},{u,-2,2},{v,-2,2},RegionFunction->(#4^2+#5^2<=4&))",
        "ParametricPlot3D({u,v,u*v},Element({u,v},Disk({0,0},2)))");
    assertSamePicture("Graphics",
        "ParametricPlot({u+v,v},{u,-2,2},{v,-2,2},RegionFunction->(#3^2+#4^2<=4&))",
        "ParametricPlot({u+v,v},Element({u,v},Disk({0,0},2)))");
    assertSamePicture("Graphics3D",
        "Plot3D(x-y,{x,-2,2},{y,-2,2},RegionFunction->(#1^2+#2^2<=4&))",
        "Plot3D(x-y,Element({x,y},Disk({0,0},2)))");
    assertSamePicture("Graphics",
        "DensityPlot(x-y,{x,-2,2},{y,-2,2},RegionFunction->(#1^2+#2^2<=4&))",
        "DensityPlot(x-y,Element({x,y},Disk({0,0},2)))");
  }

  /** The edge of the surface lies on the edge of the disk, not on the samples inside. */
  @Test
  public void testEdgeOfRegion() {
    final double radius = evaluator.eval("Max(Cases(Plot3D(0,Element({x,y},Disk()),Mesh->None),"
        + "GraphicsComplex(p_,___):>Map(Norm,p),Infinity))").evalf();
    assertEquals(1.0, radius, 1.0e-4);
  }

  /** A <code>RegionFunction</code> restricts the region further, also in a list of options. */
  @Test
  public void testWithRegionFunction() {
    final String expected =
        "Plot3D(x-y,{x,-2,2},{y,-2,2},RegionFunction->(#1^2+#2^2<=4&&#1>1/2&))";
    assertSamePicture("Graphics3D", expected,
        "Plot3D(x-y,Element({x,y},Disk({0,0},2)),RegionFunction->(#1>1/2&))");
    assertSamePicture("Graphics3D", expected,
        "Plot3D(x-y,Element({x,y},Disk({0,0},2)),{RegionFunction->(#1>1/2&)})");
  }

  /** The variables are local to the plot, and only a region is accepted. */
  @Test
  public void testVariables() {
    assertSamePicture("Graphics3D", "Plot3D(u*w,Element({u,w},Disk()))",
        "Block({u=7},Plot3D(u*w,Element({u,w},Disk())))");
    final String wrong = evaluator.eval("ParametricPlot3D({u,v,1},Element({u,v},w))").toString();
    assertTrue(wrong.startsWith("ParametricPlot3D("), wrong);
  }
}
