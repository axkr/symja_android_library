package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.matheclipse.core.system.TestTags;

/**
 * What a three dimensional picture shows: the automatic range of a parametric plot with a pole, and
 * the contents cut at the sides of an explicit {@code PlotRange}.
 */
@Execution(ExecutionMode.CONCURRENT)
@Order(TestTags.LONG_RUNNING_FIRST)
public class PlotRange3DClippingTest {

  /** <code>x</code> has a pole along a hyperbola and no value between -1/2 and 1/6. */
  private static final String POLE = "ParametricPlot3D[{1/(u^2-v^2+2),u,v},{u,-2,2},{v,-2,2}";

  private ExprEvaluator evaluator;
  private static final ObjectMapper MAPPER = new ObjectMapper();

  @BeforeEach
  public void setUpEngine() {
    Locale.setDefault(Locale.US);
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

  private JsonNode scene(String input) {
    IExpr graphic = evaluator.eval(input);
    assertTrue(graphic.isAST(), input + " did not evaluate to a graphic: " + graphic);
    try {
      return MAPPER.readTree(WebGLGraphics3D.generateJSON((IAST) graphic));
    } catch (java.io.IOException ioe) {
      throw new IllegalStateException("the scene is not JSON: " + input, ioe);
    }
  }

  private JsonNode element(JsonNode scene, String type) {
    for (JsonNode element : scene.get("elements")) {
      if (element.get("type").asText().equals(type)) {
        return element;
      }
    }
    return null;
  }

  private double low(JsonNode scene, int axis) {
    return scene.get("plotRange").get(axis).get(0).asDouble();
  }

  private double high(JsonNode scene, int axis) {
    return scene.get("plotRange").get(axis).get(1).asDouble();
  }

  private double span(JsonNode scene, int axis) {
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

  private static final String[] SURFACES = {"Plot3D[2*Sin[x*y],{x,-2,2},{y,-2,2},",
      "Graphics3D[{Polygon[{{-2,-2,-3},{2,-2,-3},{0,2,3}}],Point[{0,0,1/4}]},",
      "Graphics3D[Line[{{-1,0,-3},{1,0,3}}],"};

  /** The range is written in the numbers of the axis, which a reversed axis runs through downwards. */
  @Test
  public void aReversedAxisIsCutAtItsRange() {
    for (String surface : SURFACES) {
      JsonNode scene = scene(surface + "ScalingFunctions->{\"Identity\",\"Identity\",\"Reverse\"},"
          + "PlotRange->{-1/2,1},PlotRangePadding->None]");
      assertTrue(scene.get("elements").size() > 0, surface + " is empty");
      assertEquals(-1.0, low(scene, 2), 1e-9);
      assertEquals(0.5, high(scene, 2), 1e-9);
      assertFalse(scene.has("rangePlanes"), surface);
      double[] z = extent(scene, 2);
      if (!surface.contains("Point")) {
        assertEquals(-1.0, z[0], 1e-5);
        assertEquals(0.5, z[1], 1e-5);
      }
    }
    assertNotNull(element(
        scene(SURFACES[1] + "ScalingFunctions->\"Reverse\",PlotRange->{-1/2,1}]"), "Point"));
  }

  /** The end which a decreasing function doesn't have is the upper one of the axis. */
  @Test
  public void aDecreasingScalingIsCutAtItsRange() {
    for (String surface : new String[] {
        "Graphics3D[{Polygon[{{0,0,1},{1,0,1},{0,1,100}}],Point[{0,0,2}]},",
        "Graphics3D[Line[{{0,0,1},{1,0,100}}],"}) {
      for (String from : new String[] {"-1", "0"}) {
        final String plot = surface + "ScalingFunctions->{None,None,{-Log[#]&,Exp[-#]&}},"
            + "PlotRangePadding->None,PlotRange->{All,All,{" + from + ",10}}]";
        JsonNode scene = scene(plot);
        assertTrue(scene.get("elements").size() > 0, plot + " is empty");
        assertEquals(-Math.log(10.0), low(scene, 2), 1e-9, plot);
        assertEquals(0.0, high(scene, 2), 1e-9, plot);
        double[] z = extent(scene, 2);
        assertEquals(-Math.log(10.0), z[0], 1e-5, plot);
        assertEquals(0.0, z[1], 1e-5, plot);
      }
    }
  }

  /** The box of a logarithmic axis stands at the logarithms, as its contents do. */
  @Test
  public void aLogarithmicAxisIsCutAtItsRange() {
    String surface = "Graphics3D[{Polygon[{{0,0,1},{1,0,1},{0,1,10^4}}],"
        + "Cuboid[{0,0,10},{1,1,1000}]},"
        + "ScalingFunctions->{\"Identity\",\"Identity\",\"Log\"},PlotRangePadding->None,";
    JsonNode all = scene(surface + "PlotRange->{{0,1},{0,1},{10,1000}}]");
    assertEquals(1.0, low(all, 2), 1e-9);
    assertEquals(3.0, high(all, 2), 1e-9);
    assertFalse(all.has("rangePlanes"), "nothing sticks out of the box");
    double[] z = extent(all, 2);
    assertEquals(1.0, z[0], 1e-5);
    assertEquals(3.0, z[1], 1e-5);

    JsonNode half = scene(surface + "PlotRange->{{0,1},{0,1},{10,100}}]");
    assertEquals(2.0, high(half, 2), 1e-9);
    assertEquals(1, half.get("rangePlanes").size());
    assertEquals(2.0, half.get("rangePlanes").get(0).get(3).asDouble(), 1e-5);
    // a range from 0 or below has no end on this axis
    JsonNode open = scene(surface + "PlotRange->{{0,1},{0,1},{0,100}}]");
    assertEquals(0.0, low(open, 2), 1e-9);
    assertEquals(2.0, high(open, 2), 1e-9);
    assertEquals(2.0, extent(open, 2)[1], 1e-5);
  }

  /** What lies on a side of the box belongs to it, in spite of a rounding error. */
  @Test
  public void aFaceOnTheLimitIsDrawn() {
    String flat = "Plot3D[0.1+0.2,{x,0,1},{y,0,1},Mesh->None,BoundaryStyle->None,";
    JsonNode polygon = element(scene(flat + "PlotRange->{0,0.3}]"), "Polygon");
    assertNotNull(polygon, "the plane is cut away");
    assertTrue(polygon.get("indices").size() > 6);
    JsonNode scene = scene("Graphics3D[{Point[{0,0,0.1+0.2}],Line[{{0,0,0.1+0.2},{1,0,0.1+0.2}}]},"
        + "PlotRange->{{0,1},{0,1},{0,0.3}}]");
    assertNotNull(element(scene, "Point"));
    assertNotNull(element(scene, "Line"));
    assertNull(element(scene("Graphics3D[Point[{0,0,0.31}],PlotRange->{{0,1},{0,1},{0,0.3}}]"),
        "Point"));
  }

  /** The smallest and largest coordinate of the vertices of the polygons and lines of a scene. */
  private double[] extent(JsonNode scene, int axis) {
    double[] extent = {Double.MAX_VALUE, -Double.MAX_VALUE};
    for (JsonNode element : scene.get("elements")) {
      if (element.has("polylines")) {
        element.get("polylines").forEach(line -> extend(extent, line, axis));
      } else if (element.get("type").asText().equals("Polygon")) {
        extend(extent, element.get("points"), axis);
      }
    }
    return extent;
  }

  private void extend(double[] extent, JsonNode points, int axis) {
    for (int i = axis; i < points.size(); i += 3) {
      extent[0] = Math.min(extent[0], points.get(i).asDouble());
      extent[1] = Math.max(extent[1], points.get(i).asDouble());
    }
  }

  /** Every surface with a pole goes on up to the sides of the box which all of them share. */
  @Test
  public void allSurfacesEndAtTheSharedBox() {
    for (String plot : new String[] {
        "ParametricPlot3D[{{1/(u^2-v^2+2),u,v},{20*u,u,v}},{u,-2,2},{v,-2,2}",
        "ParametricPlot3D[{{20*u,u,v},{1/(u^2-v^2+2),u,v}},{u,-2,2},{v,-2,2}"}) {
      for (String exclusions : new String[] {"]", ",Exclusions->None]"}) {
        JsonNode scene = scene(plot + ",Mesh->None,BoundaryStyle->None" + exclusions);
        int surfaces = 0;
        for (JsonNode element : scene.get("elements")) {
          if (!element.get("type").asText().equals("Polygon")) {
            continue;
          }
          surfaces++;
          double[] x = {Double.MAX_VALUE, -Double.MAX_VALUE};
          JsonNode points = element.get("points");
          extend(x, points, 0);
          assertEquals(-40.0, x[0], 0.01, plot);
          assertEquals(40.0, x[1], 0.01, plot);
          if (x[1] - x[0] > 0 && isReciprocal(points)) {
            assertNoFaceThroughThePole(element);
          }
        }
        assertEquals(2, surfaces);
      }
    }
    JsonNode turned = scene("RevolutionPlot3D[{{r,1/(r-1)},{r,30*r-45}},{r,0,3},Mesh->None]");
    JsonNode sphere = scene("SphericalPlot3D[{2/Cos[t],30},{t,0,Pi},{p,0,2*Pi},Mesh->None]");
    double[] z = {Double.MAX_VALUE, -Double.MAX_VALUE};
    extend(z, element(turned, "Polygon").get("points"), 2);
    assertEquals(45.0, z[1], 0.1);
    double[] x = {Double.MAX_VALUE, -Double.MAX_VALUE};
    extend(x, element(sphere, "Polygon").get("points"), 0);
    assertEquals(30.0, x[1], 0.1);
  }

  private boolean isReciprocal(JsonNode points) {
    for (int i = 0; i < points.size(); i += 3) {
      double u = points.get(i + 1).asDouble();
      if (Math.abs(points.get(i).asDouble() - 20 * u) > 1e-3) {
        return true;
      }
    }
    return false;
  }

  /** <code>1/(u^2-v^2+2)</code> has one sign on each side of the pole. */
  private void assertNoFaceThroughThePole(JsonNode polygon) {
    JsonNode points = polygon.get("points");
    JsonNode indices = polygon.get("indices");
    for (int t = 0; t < indices.size(); t += 3) {
      int negative = 0;
      for (int k = 0; k < 3; k++) {
        negative += points.get(3 * indices.get(t + k).asInt()).asDouble() < 0 ? 1 : 0;
      }
      assertTrue(negative == 0 || negative == 3, "a face runs through the pole");
    }
  }

  private int faces(String input) {
    return svg(input).split("<polygon").length - 1;
  }

  private String svg(String input) {
    return SVGGraphics3D.toSVG((IAST) evaluator.eval(input));
  }
}
