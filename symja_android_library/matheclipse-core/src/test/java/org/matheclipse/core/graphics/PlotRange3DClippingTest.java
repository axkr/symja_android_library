package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * What a three dimensional picture shows: the automatic range of a parametric plot with a pole, and
 * the contents cut at the sides of an explicit {@code PlotRange}.
 */
public class PlotRange3DClippingTest {

  /** <code>x</code> has a pole along a hyperbola and no value between -1/2 and 1/6. */
  private static final String POLE = "ParametricPlot3D[{1/(u^2-v^2+2),u,v},{u,-2,2},{v,-2,2}";

  private static ExprEvaluator evaluator;
  private static final ObjectMapper MAPPER = new ObjectMapper();

  @BeforeAll
  public static void setUpEngine() {
    Locale.setDefault(Locale.US);
    Config.MAX_AST_SIZE = Integer.MAX_VALUE;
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
  }

  private static JsonNode scene(String input) {
    IExpr graphic = evaluator.eval(input);
    assertTrue(graphic.isAST(), input + " did not evaluate to a graphic: " + graphic);
    try {
      return MAPPER.readTree(WebGLGraphics3D.generateJSON((IAST) graphic));
    } catch (java.io.IOException ioe) {
      throw new IllegalStateException("the scene is not JSON: " + input, ioe);
    }
  }

  private static JsonNode element(JsonNode scene, String type) {
    for (JsonNode element : scene.get("elements")) {
      if (element.get("type").asText().equals(type)) {
        return element;
      }
    }
    return null;
  }

  private static double low(JsonNode scene, int axis) {
    return scene.get("plotRange").get(axis).get(0).asDouble();
  }

  private static double high(JsonNode scene, int axis) {
    return scene.get("plotRange").get(axis).get(1).asDouble();
  }

  private static double span(JsonNode scene, int axis) {
    return high(scene, axis) - low(scene, axis);
  }

  /** The box ends a few times the usual values away from them, not at the largest sample. */
  @Test
  public void aPoleDoesNotStretchTheBox() {
    JsonNode scene = scene(POLE + "]");
    assertTrue(span(scene, 0) > 1.0 && span(scene, 0) < 8.0, "x range " + span(scene, 0));
    // the other axes show everything, with the usual padding
    assertEquals(4.0 / 0.96, span(scene, 1), 1e-9);
    assertEquals(4.0 / 0.96, span(scene, 2), 1e-9);
    // the box has the proportions of what it shows
    JsonNode ratios = scene.get("boxRatios");
    assertEquals(span(scene, 0) / span(scene, 1),
        ratios.get(0).asDouble() / ratios.get(1).asDouble(), 1e-9);
  }

  /** The two sides of the pole are not connected, and the surface ends at the range. */
  @Test
  public void theSurfaceIsOpenAtAPole() {
    for (String exclusions : new String[] {"]", ",Exclusions->{u^2-v^2+2==0}]",
        ",Exclusions->None]"}) {
      JsonNode scene = scene(POLE + exclusions);
      JsonNode polygon = element(scene, "Polygon");
      JsonNode points = polygon.get("points");
      JsonNode indices = polygon.get("indices");
      for (int t = 0; t < indices.size(); t += 3) {
        int negative = 0;
        for (int k = 0; k < 3; k++) {
          double x = points.get(3 * indices.get(t + k).asInt()).asDouble();
          assertTrue(x >= low(scene, 0) && x <= high(scene, 0), "x = " + x);
          negative += x < 0 ? 1 : 0;
        }
        assertTrue(negative == 0 || negative == 3, "a face runs through the pole: " + exclusions);
      }
    }
  }

  @Test
  public void plotRangeAllShowsThePole() {
    assertTrue(span(scene(POLE + ",PlotRange->All]"), 0) > 15.0);
  }

  /** Writing out the defaults changes nothing. */
  @Test
  public void theDefaultsCanBeWrittenOut() {
    assertEquals(scene(POLE + "]"),
        scene(POLE + ",PlotRange->Automatic,PlotRangePadding->Automatic]"));
    assertEquals(svg(POLE + "]"), svg(POLE + ",BoxRatios->Automatic]"));
    assertEquals(span(scene(POLE + "]"), 1) * 0.96,
        span(scene(POLE + ",PlotRangePadding->None]"), 1), 1e-9);
  }

  /** Other plots over parameters choose their range in the same way. */
  @Test
  public void otherParametricPlotsWithAPole() {
    assertTrue(span(scene("RevolutionPlot3D[1/(r-1),{r,0,3}]"), 2) < 30.0);
    JsonNode plane = scene("SphericalPlot3D[2/Cos[t],{t,0,Pi},{p,0,2*Pi}]");
    assertTrue(span(plane, 0) < 30.0 && span(plane, 1) < 30.0);
    JsonNode curve = scene("ParametricPlot3D[{Cos[t],Sin[t],Tan[t]},{t,0,2*Pi}]");
    assertTrue(span(curve, 2) < 30.0);
    for (JsonNode line : element(curve, "Line").get("polylines")) {
      for (int i = 5; i < line.size(); i += 3) {
        assertTrue(Math.abs(line.get(i).asDouble() - line.get(i - 3).asDouble()) < span(curve, 2) / 2,
            "the curve runs through the pole");
      }
    }
  }

  /** A curve or surface which grows fast, but smoothly, is shown to its end. */
  @Test
  public void smoothGrowthIsNotCut() {
    JsonNode spiral = scene("ParametricPlot3D[{Exp[t/3]*Cos[t],Exp[t/3]*Sin[t],t},{t,0,6*Pi}]");
    assertTrue(high(spiral, 0) > Math.exp(2 * Math.PI) * 0.99);
    JsonNode horn = scene(
        "ParametricPlot3D[{Exp[u/2]*Cos[v],Exp[u/2]*Sin[v],u},{u,0,12},{v,0,2*Pi},PlotPoints->40]");
    assertTrue(high(horn, 0) > Math.exp(6) * 0.99);
  }

  /** What lies behind a jump belongs to the picture, however far away it is. */
  @Test
  public void aFarSheetBehindAJumpIsShown() {
    JsonNode sheets =
        scene("ParametricPlot3D[{u,v,Sin[u]+40*UnitStep[u-3.5]},{u,0,4},{v,0,4},PlotPoints->25]");
    assertTrue(high(sheets, 2) > 39.0, "z ends at " + high(sheets, 2));
    JsonNode curve = scene("ParametricPlot3D[{Cos[t],Sin[t],t+90*UnitStep[t-5.8]},{t,0,6}]");
    assertTrue(high(curve, 2) > 95.0, "z ends at " + high(curve, 2));
  }

  /** A polygon is cut at the sides of the box, and the colours at the cut lie in between. */
  @Test
  public void polygonsAreCutAtAnExplicitRange() {
    JsonNode scene = scene("Graphics3D[GraphicsComplex[{{0,0,0},{4,0,0},{0,4,0}},"
        + "Polygon[{1,2,3}],VertexColors->{GrayLevel[0],GrayLevel[1],GrayLevel[1]}],"
        + "PlotRange->{{0,2},{0,1},{-1,1}}]");
    JsonNode polygon = element(scene, "Polygon");
    JsonNode points = polygon.get("points");
    JsonNode colors = polygon.get("vertexColors");
    assertEquals(points.size(), colors.size());
    double area = 0;
    JsonNode indices = polygon.get("indices");
    for (int t = 0; t < indices.size(); t += 3) {
      double[][] p = new double[3][2];
      for (int k = 0; k < 3; k++) {
        int at = 3 * indices.get(t + k).asInt();
        p[k][0] = points.get(at).asDouble();
        p[k][1] = points.get(at + 1).asDouble();
        assertTrue(p[k][0] <= 2.0 && p[k][1] <= 1.0, p[k][0] + ", " + p[k][1]);
        assertEquals((p[k][0] + p[k][1]) / 4.0, colors.get(at).asDouble(), 0.01);
      }
      area += Math.abs((p[1][0] - p[0][0]) * (p[2][1] - p[0][1])
          - (p[2][0] - p[0][0]) * (p[1][1] - p[0][1])) / 2;
    }
    assertEquals(2.0, area, 1e-9);
  }

  @Test
  public void pointsOutsideAnExplicitRangeAreLeftOut() {
    JsonNode point = element(scene(
        "Graphics3D[Point[{{0,0,0},{5,0,0},{1,1,1}}],PlotRange->{{-1,1},{-1,1},{-1,1}}]"), "Point");
    assertEquals(6, point.get("points").size());
  }

  /** A solid is cut by the renderer, on the sides where it sticks out of the box. */
  @Test
  public void solidsAreCutAtAnExplicitRange() {
    String ball = "Graphics3D[Sphere[],PlotRange->{{-1,1},{-1,1},";
    JsonNode cut = scene(ball + "{0,1}}]").get("rangePlanes");
    assertNotNull(cut);
    assertEquals(1, cut.size());
    assertEquals(1.0, cut.get(0).get(2).asDouble(), 0.0);
    assertFalse(scene(ball + "{-1,1}}]").has("rangePlanes"));
    assertFalse(scene("Graphics3D[Sphere[]]").has("rangePlanes"));

    int whole = faces(ball + "{-1,1}}]");
    int half = faces(ball + "{0,1}}]");
    assertTrue(half < 0.6 * whole, half + " of " + whole + " faces");
  }

  private static int faces(String input) {
    return svg(input).split("<polygon").length - 1;
  }

  private static String svg(String input) {
    return SVGGraphics3D.toSVG((IAST) evaluator.eval(input));
  }
}
