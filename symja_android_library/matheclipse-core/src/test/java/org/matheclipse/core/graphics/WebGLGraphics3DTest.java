package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.List;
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
 * Asserts what the {@code Graphics3D} to WebGL converter puts in the scene it hands the renderer.
 *
 * <p>
 * These are the checks that would otherwise need a browser: that a primitive turns into the element
 * the renderer knows how to build, that a directive survives the walk. They run headlessly, so a
 * regression in the converter is caught without anybody having to look at a picture.
 */
public class WebGLGraphics3DTest {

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
    evaluator.eval("ClearAll(a,b,c,i,j,k,n,r,s,t,u,v,w,x,y,z,p)");
  }

  private static JsonNode scene(String input) {
    IExpr result = evaluator.eval(input);
    assertTrue(result.isAST(), input + " did not evaluate to a graphic: " + result);
    try {
      return MAPPER.readTree(WebGLGraphics3D.generateJSON((IAST) result));
    } catch (Exception e) {
      throw new IllegalStateException("could not parse the scene of " + input, e);
    }
  }

  /** The first element of the given type, or {@code null}. */
  private static JsonNode element(JsonNode scene, String type) {
    for (JsonNode element : scene.get("elements")) {
      if (element.get("type").asText().equals(type)) {
        return element;
      }
    }
    return null;
  }

  private static int count(JsonNode scene, String type) {
    int n = 0;
    for (JsonNode element : scene.get("elements")) {
      if (element.get("type").asText().equals(type)) {
        n++;
      }
    }
    return n;
  }

  // ------------------------------------------------------------------ options

  /**
   * An option given as a <code>Dynamic</code> is drawn with its current value, not as if it were
   * absent; that is what <code>ViewPoint -&gt; Dynamic[vp]</code> means outside a Manipulate too.
   */
  @Test
  public void dynamicOptionValuesAreResolved() {
    evaluator.eval("vpDyn = {0, 0, 5}");
    JsonNode scene = scene("Graphics3D[Sphere[], ViewPoint -> Dynamic[vpDyn]]");
    assertEquals(0.0, scene.get("viewPoint").get(0).asDouble(), 1e-9);
    assertEquals(5.0, scene.get("viewPoint").get(2).asDouble(), 1e-9);
  }

  /** A directive or a transformation which was written without arguments is passed over. */
  @Test
  public void directivesWithoutArgumentsAreIgnored() {
    for (String head : new String[] {"Thickness", "AbsoluteThickness", "PointSize",
        "AbsolutePointSize", "Dashing", "AbsoluteDashing", "Opacity", "Arrowheads", "Translate",
        "Rotate", "Scale", "GeometricTransformation"}) {
      String input = "Graphics3D[{" + head + "[], Sphere[]}]";
      assertEquals(1, count(scene(input), "Sphere"), input);
    }
    assertEquals(0, count(scene("Graphics3D[Tube[BSplineCurve[]]]"), "Tube"));
  }

  /** {@code CapForm[None]} leaves a cylinder or a cone open; the default closes both ends. */
  @Test
  public void capFormNoneOpensCylindersAndCones() {
    JsonNode capped = element(scene("Graphics3D[{Cylinder[{{0,0,0},{0,0,1}},1]}]"), "Cylinder");
    assertFalse(capped.has("openEnded"), "a cylinder is closed by default");
    JsonNode open =
        element(scene("Graphics3D[{CapForm[None], Cylinder[{{0,0,0},{0,0,1}},1]}]"), "Cylinder");
    assertTrue(open.get("openEnded").asBoolean());
    assertTrue(
        element(scene("Graphics3D[{CapForm[None], Cone[]}]"), "Cone").get("openEnded").asBoolean());
    // the static renderer leaves the discs off as well
    String closedSvg = org.matheclipse.core.graphics.SVGGraphics3D
        .toSVG((IAST) evaluator.eval("Graphics3D[{Cylinder[{{0,0,0},{0,0,1}},1]}]"));
    String openSvg = org.matheclipse.core.graphics.SVGGraphics3D
        .toSVG((IAST) evaluator.eval("Graphics3D[{CapForm[None], Cylinder[{{0,0,0},{0,0,1}},1]}]"));
    assertTrue(openSvg.length() < closedSvg.length(), "the caps are faces of their own");
  }

  /**
   * {@code MeshShading} colours the bands the {@code MeshFunctions} lines cut a parametric surface
   * into: the plane cut at x = 0 is red on one side and blue on the other.
   */
  @Test
  public void parametricPlot3DMeshShading() {
    JsonNode scene = scene("ParametricPlot3D[{u,v,u},{u,-2,2},{v,-2,2}, "
        + "MeshFunctions->(#1&), Mesh->{{0}}, MeshShading->{Red,Blue}]");
    java.util.Set<Integer> colours = new java.util.TreeSet<>();
    for (JsonNode element : scene.get("elements")) {
      if ("Polygon".equals(element.get("type").asText())) {
        // a patch has one colour, it isn't blended into its neighbour
        assertFalse(element.has("vertexColors"));
        colours.add(element.get("color").asInt());
      }
    }
    assertEquals(java.util.Set.of(0xFF0000, 0x0000FF), colours);
  }

  /**
   * The lines of {@code MeshFunctions} are drawn inside the surface's {@code GraphicsComplex}, as
   * indexed segments in a group of their own, the way Mathematica writes a mesh; they used to be
   * separate lines with coordinates beside it. They replace the sampling grid's lines, and every
   * vertex they add carries a real colour, so the colour list stays aligned with the points.
   */
  @Test
  public void meshFunctionLinesAreInsideTheComplex() {
    for (String plot : new String[] {
        "ParametricPlot3D[{u,v,u},{u,-1,1},{v,-1,1}, PlotPoints->3, MeshFunctions->(#1&), "
            + "Mesh->{{0.5}}, MeshShading->{Red,Blue}]",
        "Plot3D[x*y,{x,-1,1},{y,-1,1}, PlotPoints->3, MaxRecursion->0, MeshFunctions->{#3&}, "
            + "Mesh->{{0.1}}, BoundaryStyle->None]"}) {
      evaluator.eval("meshPlot = " + plot);
      assertEquals("0", evaluator
          .eval("Length[Cases[meshPlot /. _GraphicsComplex -> Null, _Line, Infinity]]").toString(),
          plot + ": no line outside the complex");
      assertEquals("1",
          evaluator
              .eval("Length[Cases[meshPlot, {GrayLevel[0], "
                  + "Line[{__Integer}, VertexColors -> None] ..}, Infinity]]")
              .toString(),
          plot + ": one indexed group of mesh segments");
      assertEquals("0",
          evaluator.eval(
              "Length[Cases[meshPlot, Line[{_Integer, _Integer, _Integer, ___}], " + "Infinity]]")
              .toString(),
          plot + ": no line along the sampling grid");
    }
    assertEquals("True",
        evaluator.eval("With[{gc = First[Cases[ParametricPlot3D[{u,v,u},"
            + "{u,-1,1},{v,-1,1}, PlotPoints->3, MeshFunctions->(#1&), Mesh->{{0.5}}, "
            + "ColorFunction->Hue], _GraphicsComplex, Infinity]]}, "
            + "Length[gc[[1]]] == Length[VertexColors /. List @@ Rest[Rest[gc]]] && "
            + "FreeQ[VertexColors /. List @@ Rest[Rest[gc]], Automatic]]").toString());
  }

  /**
   * A line inside a {@code GraphicsComplex} that draws a surface lies on it, and is marked so that
   * a renderer lets it win against the faces under it. A line on its own, or in a complex of lines
   * only, is not.
   */
  @Test
  public void linesOnASurfaceAreMarked() {
    JsonNode onPlot = element(
        scene("Plot3D[x+y, {x,0,1}, {y,0,1}, PlotPoints->3, " + "MaxRecursion->0]"), "Line");
    assertTrue(onPlot.path("onSurface").asBoolean(false), "a plot's mesh lies on its surface");
    JsonNode bare = element(scene("Graphics3D[Line[{{0,0,0},{1,1,1}}]]"), "Line");
    assertFalse(bare.has("onSurface"), "a line in space is not on a surface");
    JsonNode linesOnly =
        element(scene("Graphics3D[GraphicsComplex[{{0,0,0},{1,1,1}}, " + "Line[{1,2}]]]"), "Line");
    assertFalse(linesOnly.has("onSurface"), "a complex of lines has no surface to lie on");
  }

  /**
   * A tube whose path returns to its start is one closed tube, and the repeated end point is
   * dropped; an open path stays open. The knot's tube used to be open, and its two ends met in a
   * seam with a dark rim round it.
   */
  @Test
  public void aTubeAlongAClosedPathIsClosed() {
    JsonNode loop =
        element(scene("Graphics3D[Tube[{{0,0,0},{1,0,0},{1,1,0},{0,1,0},{0,0,0}}, 0.1]]"), "Tube");
    assertTrue(loop.path("closed").asBoolean(false), "a path back to its start is one closed tube");
    assertEquals(4 * 3, loop.get("polylines").get(0).size(), "the repeated end point is dropped");
    JsonNode open =
        element(scene("Graphics3D[Tube[{{0,0,0},{1,0,0},{1,1,0},{0,1,0}}, 0.1]]"), "Tube");
    assertFalse(open.has("closed"), "a path that does not return stays open");
  }

  /**
   * A plot of one surface is that surface's GraphicsComplex, as Mathematica writes it, so
   * First(plot) can be moved or rotated into another scene. Several surfaces stay a list, and so
   * does the surface of a region.
   */
  @Test
  public void oneSurfaceIsItsGraphicsComplex() {
    for (String plot : new String[] {"Plot3D[x*y,{x,0,1},{y,0,1},PlotPoints->3]",
        "ParametricPlot3D[{u,v,u},{u,0,1},{v,0,1},PlotPoints->3]"}) {
      assertEquals("GraphicsComplex", evaluator.eval("Head[First[" + plot + "]]").toString(), plot);
    }
    // the surface of a region stays in a list of primitives
    assertEquals("{GraphicsComplex}", evaluator
        .eval("Head /@ First[RegionPlot3D[x^2 + z^2 < 1, {x, 0, 1}, {y, 0, 0.001}, {z, -1, 1}]]")
        .toString());
    assertEquals("{GraphicsComplex,GraphicsComplex}",
        evaluator
            .eval(
                "Head /@ First[ParametricPlot3D[{{u,v,u},{u,v,-u}},{u,0,1},{v,0,1},PlotPoints->3]]")
            .toString());
    // The cap of a cylinder, moved and turned, beside itself
    JsonNode scene = scene("capW = First[RegionPlot3D[x^2 + z^2 < 1, {x, 0, 1}, {y, 0, 0.001}, "
        + "{z, -1, 1}]]; Graphics3D[{Rotate[Translate[capW, {2, 0, 0}], Pi/2, {0, 0, 1}], capW}]");
    assertEquals(2, count(scene, "Polygon"));
  }

  @Test
  public void defaultsFollowTheWMA() {
    JsonNode scene = scene("Graphics3D[Sphere[]]");
    assertTrue(scene.get("boxed").asBoolean(), "Boxed defaults to True");
    assertTrue(!scene.get("axes").get(0).asBoolean(), "Axes defaults to False for Graphics3D");
    assertEquals(1.3, scene.get("viewPoint").get(0).asDouble(), 1e-9);
    assertEquals(-2.4, scene.get("viewPoint").get(1).asDouble(), 1e-9);
    assertEquals(2.0, scene.get("viewPoint").get(2).asDouble(), 1e-9);
    assertEquals(0.0, scene.get("viewVertical").get(0).asDouble(), 1e-9);
    assertEquals(1.0, scene.get("viewVertical").get(2).asDouble(), 1e-9);
    assertEquals("Perspective", scene.get("viewProjection").asText());
  }

  @Test
  public void plot3DTurnsOnItsAxes() {
    JsonNode scene = scene("Plot3D[x+y,{x,0,1},{y,0,1},PlotPoints->4]");
    assertTrue(scene.get("axes").get(0).asBoolean(), "a plot draws axes");
    assertEquals(0.4, scene.get("boxRatios").get(2).asDouble(), 1e-9,
        "Plot3D uses WMA's flattened box");
  }

  @Test
  public void viewOptionsReachTheScene() {
    JsonNode scene =
        scene("Graphics3D[Sphere[],ViewPoint->{0,0,3},ViewProjection->\"Orthographic\","
            + "ViewVertical->{0,1,0},Boxed->False,ImageSize->200,Background->White]");
    assertEquals(3.0, scene.get("viewPoint").get(2).asDouble(), 1e-9);
    assertEquals("Orthographic", scene.get("viewProjection").asText());
    assertEquals(1.0, scene.get("viewVertical").get(1).asDouble(), 1e-9);
    assertTrue(!scene.get("boxed").asBoolean());
    assertEquals(200.0, scene.get("imageSize").get(0).asDouble(), 1e-9);
    assertEquals(0xFFFFFF, scene.get("background").asInt());
  }

  @Test
  public void namedViewPointsResolve() {
    assertEquals(2.0,
        scene("Graphics3D[Sphere[],ViewPoint->\"Above\"]").get("viewPoint").get(2).asDouble(),
        1e-9);
    assertEquals(-2.0,
        scene("Graphics3D[Sphere[],ViewPoint->\"Front\"]").get("viewPoint").get(1).asDouble(),
        1e-9);
  }

  /** Ticks are placed by the converter, so both output paths label an axis the same way. */
  @Test
  public void ticksArePlacedAtRoundNumbers() {
    JsonNode ticks = scene("Graphics3D[Cuboid[{0,0,0},{1,1,1}],Axes->True]").get("ticks").get(0);
    assertTrue(ticks.size() >= 3, "expected several ticks, got " + ticks);
    assertEquals("0", ticks.get(0).get("label").asText());
    assertEquals(0.0, ticks.get(0).get("position").asDouble(), 1e-9);
  }

  @Test
  public void ticksNoneSuppressesThem() {
    JsonNode ticks = scene("Graphics3D[Sphere[],Axes->True,Ticks->None]").get("ticks");
    assertEquals(0, ticks.get(0).size());
  }

  /** A logarithmic axis carries mapped coordinates but must read in the original units. */
  @Test
  public void logScalingLabelsThePowers() {
    JsonNode scene = scene("Plot3D[Exp[x+y],{x,0,2},{y,0,2},PlotPoints->6,"
        + "ScalingFunctions->{\"Identity\",\"Identity\",\"Log\"}]");
    assertEquals("Log", scene.get("scaling").get(2).asText());
    JsonNode zTicks = scene.get("ticks").get(2);
    assertTrue(zTicks.size() > 0, "a log axis still gets ticks");
    for (JsonNode tick : zTicks) {
      assertTrue(!tick.get("label").asText().isEmpty());
    }
  }

  /** The labels of the z axis which have a place on it, in the order of the places. */
  private static String zLabels(JsonNode scene) {
    final java.util.TreeMap<Double, String> labels = new java.util.TreeMap<>();
    for (JsonNode tick : scene.get("ticks").get(2)) {
      if (!tick.get("label").asText().isEmpty()) {
        labels.put(tick.get("position").asDouble(), tick.get("label").asText());
      }
    }
    return String.join(" ", labels.values());
  }

  @Test
  public void otherScalingsLabelTheDataValues() {
    final String plot = "RegionPlot3D[x^2+y^2<z^2,{x,-10,10},{y,-10,10},PlotPoints->5,";
    JsonNode scene = scene(plot.replace("PlotPoints", "{z,-10,10},PlotPoints")
        + "ScalingFunctions->{None,None,\"SignedLog\"}]");
    assertEquals("SignedLog", scene.get("scaling").get(2).asText());
    assertEquals("-10 -5 -1 -0.5 0 0.5 1 5 10", zLabels(scene));
    // the axis runs downwards
    scene = scene(plot.replace("PlotPoints", "{z,0,10},PlotPoints")
        + "ScalingFunctions->{None,None,{-Log[#]&,Exp[-#]&}}]");
    assertEquals("Function", scene.get("scaling").get(2).asText());
    assertEquals("10 5 1 0.5 0.1 0.05 0.01", zLabels(scene));
  }

  /** A scaling may be written as a symbol in place of its name. */
  @Test
  public void scalingGivenAsASymbol() {
    final String points = "Graphics3D[{Point[{1,1,1}],Point[{1,1,100}]},ScalingFunctions->";
    for (String name : new String[] {"Log", "Reverse"}) {
      final String scaled = scene(points + "{None,None,\"" + name + "\"}]").toString();
      assertEquals(name, scene(points + name + "]").get("scaling").get(2).asText());
      assertEquals(scaled, scene(points + name + "]").toString());
      assertEquals(scaled, scene(points + "{None,None," + name + "}]").toString());
    }
  }

  /** The normals belong to the surface as it is shown, after the scaling. */
  @Test
  public void normalsFollowTheScaling() {
    // on a logarithmic axis this is the plane u=(x+y)/Log(10)
    JsonNode scene = scene("Plot3D[Exp[x+y],{x,0,2},{y,0,2},PlotPoints->30,"
        + "ScalingFunctions->{\"Identity\",\"Identity\",\"Log\"}]");
    JsonNode normals = element(scene, "Polygon").get("vertexNormals");
    final double slope = 1.0 / Math.log(10.0);
    final double length = Math.sqrt(1.0 + 2.0 * slope * slope);
    for (int i = 0; i < normals.size(); i += 3) {
      assertEquals(-slope / length, normals.get(i).asDouble(), 0.05);
      assertEquals(1.0 / length, normals.get(i + 2).asDouble(), 0.05);
    }
  }

  // --------------------------------------------------------------- primitives

  @Test
  public void primitivesBecomeTheirOwnElements() {
    assertNotNull(element(scene("Graphics3D[Sphere[]]"), "Sphere"));
    assertNotNull(element(scene("Graphics3D[Cylinder[]]"), "Cylinder"));
    assertNotNull(element(scene("Graphics3D[Cone[]]"), "Cone"));
    assertNotNull(element(scene("Graphics3D[Cuboid[]]"), "Cuboid"));
    assertNotNull(element(scene("Graphics3D[Tetrahedron[]]"), "Polyhedron"));
    assertNotNull(element(scene("Graphics3D[Line[{{0,0,0},{1,1,1}}]]"), "Line"));
    assertNotNull(element(scene("Graphics3D[Point[{0,0,0}]]"), "Point"));
    assertNotNull(element(scene("Graphics3D[Polygon[{{0,0,0},{1,0,0},{1,1,1}}]]"), "Polygon"));
    assertNotNull(element(scene("Graphics3D[Text[\"a\",{0,0,0}]]"), "Text"));
    assertNotNull(element(scene("Graphics3D[Arrow[{{0,0,0},{1,1,1}}]]"), "Arrow"));
    assertNotNull(element(scene("Graphics3D[Tube[{{0,0,0},{1,1,1}}]]"), "Tube"));
    assertNotNull(
        element(scene("Graphics3D[BSplineCurve[{{0,0,0},{1,1,0},{2,0,1}}]]"), "BSplineCurve"));
  }

  /**
   * A multi segment {@code Line} must stay several polylines.
   *
   * <p>
   * Flattening them into one buffer draws a stray segment from the end of each line to the start of
   * the next, which is what the old converter did.
   */
  @Test
  public void separateLinesStaySeparate() {
    JsonNode line =
        element(scene("Graphics3D[Line[{{{0,0,0},{1,0,0}},{{0,1,0},{1,1,0}}}]]"), "Line");
    assertEquals(2, line.get("polylines").size());
    assertEquals(6, line.get("polylines").get(0).size());
  }

  @Test
  public void sphereAcceptsSeveralCentres() {
    JsonNode sphere = element(scene("Graphics3D[Sphere[{{0,0,0},{2,0,0},{4,0,0}},0.5]]"), "Sphere");
    assertEquals(9, sphere.get("centers").size(), "three centres, three coordinates each");
    assertEquals(0.5, sphere.get("radius").asDouble(), 1e-9);
  }

  /**
   * {@code Sphere[{p1, p2, ...}, {r1, r2, ...}]} gives each centre its own radius. A radius list
   * used to read as no number at all, and every sphere came out with radius 1.
   */
  @Test
  public void sphereAcceptsAListOfRadii() {
    for (String head : new String[] {"Sphere", "Ball"}) {
      JsonNode scene = scene("Graphics3D[" + head + "[{{1,0,0},{-1,0,0}},{0.25,0.75}]]");
      assertEquals(2, count(scene, "Sphere"), head + ": one element per distinct radius");
      double sum = 0;
      for (JsonNode element : scene.get("elements")) {
        assertEquals(3, element.get("centers").size());
        sum += element.get("radius").asDouble();
      }
      assertEquals(1.0, sum, 1e-9, head + ": radii 0.25 and 0.75");
    }
    JsonNode equal = scene("Graphics3D[Sphere[{{1,0,0},{-1,0,0}},{0.5,0.5}]]");
    assertEquals(1, count(equal, "Sphere"), "equal radii stay one instanced element");
    assertEquals(6, element(equal, "Sphere").get("centers").size());
  }

  /**
   * {@code Sphere[c, Scaled[s]]} is a fraction of the scene diagonal, which only the renderer
   * knows, so it travels as {@code radiusScaled} and never as a length of its own.
   */
  @Test
  public void sphereAcceptsAScaledRadius() {
    JsonNode sphere = element(scene("Graphics3D[Sphere[{0,0,0},Scaled[0.1]]]"), "Sphere");
    assertEquals(0.1, sphere.get("radiusScaled").asDouble(), 1e-9);
    assertFalse(sphere.has("radius"), "a scaled radius is not also written as a length");

    // a scaled sphere does not widen the extent its own size is measured against
    JsonNode scaled = scene("Graphics3D[Sphere[{0,0,0},Scaled[0.5]]]");
    JsonNode plain = scene("Graphics3D[Point[{0,0,0}]]");
    assertEquals(plain.get("plotRange").toString(), scaled.get("plotRange").toString());

    // mixed with a plain radius, each kind keeps its own element
    JsonNode mixed = scene("Graphics3D[{Sphere[{1,0,0},Scaled[0.1]], Sphere[{-1,0,0},0.3]}]");
    assertEquals(2, count(mixed, "Sphere"));
    assertEquals(0.1, mixed.get("elements").get(0).get("radiusScaled").asDouble(), 1e-9);
    assertEquals(0.3, mixed.get("elements").get(1).get("radius").asDouble(), 1e-9);

    // and a list of equal scaled radii stays one instanced element
    JsonNode list = element(
        scene("Graphics3D[Sphere[{{1,0,0},{-1,0,0}},{Scaled[0.1],Scaled[0.1]}]]"), "Sphere");
    assertEquals(0.1, list.get("radiusScaled").asDouble(), 1e-9);
    assertEquals(6, list.get("centers").size());
  }

  /** A radius list that does not match the centres one-for-one draws unit spheres, as in WMA. */
  @Test
  public void sphereWithAMismatchedRadiusListIsUnitSpheres() {
    JsonNode sphere =
        element(scene("Graphics3D[Sphere[{{1,0,0},{-1,0,0},{0,1,0}},{0.25,0.75}]]"), "Sphere");
    assertEquals(9, sphere.get("centers").size());
    assertEquals(1.0, sphere.get("radius").asDouble(), 1e-9);
  }

  // --------------------------------------------------------------- directives

  @Test
  public void directivesReachTheElement() {
    assertEquals(0xFF0000,
        element(scene("Graphics3D[{Red,Sphere[]}]"), "Sphere").get("color").asInt());
    assertEquals(0.3,
        element(scene("Graphics3D[{Opacity[0.3],Sphere[]}]"), "Sphere").get("opacity").asDouble(),
        1e-9);
    assertEquals(2.0, element(scene("Graphics3D[{Thick,Line[{{0,0,0},{1,1,1}}]}]"), "Line")
        .get("thickness").asDouble(), 1e-9, "Thick is two printer's points");
    assertTrue(
        element(scene("Graphics3D[{Dashed,Line[{{0,0,0},{1,1,1}}]}]"), "Line").has("dashing"));
    assertTrue(
        element(scene("Graphics3D[{Specularity[0.7],Sphere[]}]"), "Sphere").has("specularity"));
    assertTrue(element(scene("Graphics3D[{Glow[Red],Sphere[]}]"), "Sphere").has("glow"));
    assertTrue(element(scene("Graphics3D[{EdgeForm[Black],Cuboid[]}]"), "Cuboid").get("showMesh")
        .asBoolean());
  }

  /** A directive inside a sublist must not leak out of it. */
  @Test
  public void directivesAreScopedByTheirList() {
    JsonNode scene = scene("Graphics3D[{{Red,Sphere[{0,0,0}]},Sphere[{2,0,0}]}]");
    assertEquals(0xFF0000, scene.get("elements").get(0).get("color").asInt());
    assertTrue(scene.get("elements").get(1).get("color").asInt() != 0xFF0000,
        "the colour set inside the sublist leaked out of it");
  }

  @Test
  public void styleWrapperAppliesToItsContent() {
    assertEquals(0x00FF00,
        element(scene("Graphics3D[Style[Sphere[],Green]]"), "Sphere").get("color").asInt());
  }

  @Test
  public void textDefaultsToBlackButFollowsAColourDirective() {
    assertEquals(0x000000,
        element(scene("Graphics3D[Text[\"a\",{0,0,0}]]"), "Text").get("color").asInt());
    assertEquals(0xFF0000,
        element(scene("Graphics3D[{Red,Text[\"a\",{0,0,0}]}]"), "Text").get("color").asInt());
  }

  @Test
  public void textFollowsTheFontOptionsOfAStyle() {
    JsonNode text = element(scene("Graphics3D[{Red,Style[Text[\"a\",{0,0,0}],"
        + "FontColor->Blue,FontSize->20,FontFamily->\"Courier\",Bold,Italic]}]"), "Text");
    assertEquals(0x0000FF, text.get("color").asInt());
    assertEquals(20.0, text.get("fontSize").asDouble());
    assertEquals("Courier", text.get("fontFamily").asText());
    assertEquals("bold", text.get("fontWeight").asText());
    assertEquals("italic", text.get("fontStyle").asText());
  }

  @Test
  public void textTakesTheNamedFontSizes() {
    assertEquals(6.0, element(scene("Graphics3D[Style[Text[\"a\",{0,0,0}],FontSize->Tiny]]"),
        "Text").get("fontSize").asDouble());
    assertEquals(18.0, element(scene("Graphics3D[Style[Text[\"a\",{0,0,0}],FontSize->Large]]"),
        "Text").get("fontSize").asDouble());
  }

  // ---------------------------------------------------------- transformations

  @Test
  public void transformationsBecomeAMatrix() {
    JsonNode rotated = element(scene("Graphics3D[Rotate[Cuboid[],Pi/2,{0,0,1}]]"), "Cuboid");
    assertTrue(rotated.has("matrix"));
    assertEquals(16, rotated.get("matrix").size());
    JsonNode translated = element(scene("Graphics3D[Translate[Cuboid[],{2,0,0}]]"), "Cuboid");
    // column major, so the translation sits in the last column
    assertEquals(2.0, translated.get("matrix").get(12).asDouble(), 1e-9);
    assertTrue(!element(scene("Graphics3D[Cuboid[]]"), "Cuboid").has("matrix"),
        "an untransformed primitive carries no matrix");
  }

  @Test
  public void aTransformationWidensTheRange() {
    JsonNode scene = scene("Graphics3D[Translate[Cuboid[],{2,0,0}]]");
    assertTrue(scene.get("plotRange").get(0).get(1).asDouble() >= 3.0,
        "the moved box has to be inside the plot range");
  }

  // ------------------------------------------------------------ plot geometry

  /**
   * A surface must carry vertex normals, and its winding must agree with them.
   *
   * <p>
   * When the two disagree the renderer treats every visible fragment as a back face and flips the
   * normal, which leaves the surface unlit; that is invisible to any test that only counts
   * elements, so the orientation is checked here directly.
   */
  /**
   * A triangulated point cloud has no grid lines to thin out, so its mesh is every triangle edge
   * once; {@code Mesh -> None} leaves only the outline, and {@code MeshStyle} colours the edges.
   */
  @Test
  public void listPlot3DPointCloudMeshIsItsTriangleEdges() {
    String cloud = "ListPlot3D[{{0,0,0},{1,0,1},{0,1,2},{1,1,3},{0.5,0.5,1}}";
    JsonNode meshed = scene(cloud + "]");
    assertNotNull(element(meshed, "Polygon"), "no surface");
    JsonNode line = element(meshed, "Line");
    assertNotNull(line, "the default mesh draws the triangulation");
    assertEquals(1, count(scene(cloud + ", Mesh -> None]"), "Line"),
        "Mesh -> None draws no edges, only the outline");
    assertEquals(0, count(scene(cloud + ", Mesh -> None, BoundaryStyle -> None]"), "Line"),
        "without the outline the surface is bare");
    JsonNode red = element(scene(cloud + ", MeshStyle -> Red]"), "Line");
    assertNotNull(red);
    assertFalse(line.get("color").equals(red.get("color")), "MeshStyle colours the edges");
  }

  @Test
  public void surfaceNormalsAgreeWithTheWinding() {
    for (String plot : new String[] { //
        "Plot3D[x+y,{x,0,1},{y,0,1},PlotPoints->4]", //
        "Plot3D[Sin[x] Cos[y],{x,-2,2},{y,-2,2},PlotPoints->8]", //
        "ParametricPlot3D[{Cos[u]Cos[v],Sin[u]Cos[v],Sin[v]},{u,0,6},{v,-1,1},PlotPoints->8]", //
        "SphericalPlot3D[1,{t,0,3},{p,0,6},PlotPoints->8]", //
        "RevolutionPlot3D[Sqrt[t],{t,0,4},PlotPoints->8]", //
        "ComplexPlot3D[z^2,{z,-1-I,1+I},PlotPoints->8]", //
        "ContourPlot3D[x^2+y^2+z^2==1,{x,-2,2},{y,-2,2},{z,-2,2},PlotPoints->12]", //
        "ListPlot3D[{{1,2,3,4},{4,5,6,7},{7,8,9,10},{2,4,6,8}}]"}) {
      JsonNode polygon = element(scene(plot), "Polygon");
      assertNotNull(polygon, plot + " produced no surface");
      assertTrue(polygon.has("vertexNormals"), plot + " supplies no normals");
      assertEquals(polygon.get("points").size(), polygon.get("vertexNormals").size(), plot);

      JsonNode indices = polygon.get("indices");
      int disagreeing = 0;
      for (int t = 0; t + 2 < indices.size(); t += 3) {
        double[] geometric = cross(subtract(corner(polygon, t + 1), corner(polygon, t)),
            subtract(corner(polygon, t + 2), corner(polygon, t)));
        double[] supplied = normal(polygon, indices.get(t).asInt());
        double alignment =
            geometric[0] * supplied[0] + geometric[1] * supplied[1] + geometric[2] * supplied[2];
        if (alignment < 0) {
          disagreeing++;
        }
      }
      assertEquals(0, disagreeing, plot + " winds " + disagreeing
          + " triangles against their own normals, so they would" + " render unlit");
    }
  }

  private static double[] normal(JsonNode polygon, int vertex) {
    return new double[] {polygon.get("vertexNormals").get(vertex * 3).asDouble(),
        polygon.get("vertexNormals").get(vertex * 3 + 1).asDouble(),
        polygon.get("vertexNormals").get(vertex * 3 + 2).asDouble()};
  }

  /** The coordinate of the corner at the given position in the index list. */
  private static double[] corner(JsonNode polygon, int position) {
    int index = polygon.get("indices").get(position).asInt();
    return new double[] {polygon.get("points").get(index * 3).asDouble(),
        polygon.get("points").get(index * 3 + 1).asDouble(),
        polygon.get("points").get(index * 3 + 2).asDouble()};
  }

  private static double[] subtract(double[] a, double[] b) {
    return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
  }

  private static double[] cross(double[] a, double[] b) {
    return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]};
  }

  /** Mesh lines are their own lines along the grid, not an outline on every quad. */
  @Test
  public void meshIsDrawnAsGridLines() {
    JsonNode withMesh = scene("Plot3D[x+y,{x,0,1},{y,0,1},PlotPoints->10]");
    assertTrue(count(withMesh, "Line") > 0, "the default mesh draws lines");
    assertTrue(!element(withMesh, "Polygon").get("showMesh").asBoolean(),
        "the surface itself carries no per quad edges");

    // Mesh -> None leaves the outline Mathematica draws round the surface, and nothing else
    JsonNode withoutMesh = scene("Plot3D[x+y,{x,0,1},{y,0,1},PlotPoints->10,Mesh->None]");
    assertEquals(1, count(withoutMesh, "Line"), "Mesh -> None draws only the outline");
    JsonNode bare =
        scene("Plot3D[x+y,{x,0,1},{y,0,1},PlotPoints->10,Mesh->None,BoundaryStyle->None]");
    assertEquals(0, count(bare, "Line"), "and BoundaryStyle -> None takes that away too");
  }

  /**
   * {@code Mesh -> n} spaces the lines by the request, not by how finely the surface is sampled.
   */
  @Test
  public void meshCountIsIndependentOfSampling() {
    int coarse = count(scene("Plot3D[x+y,{x,0,1},{y,0,1},PlotPoints->20,Mesh->4]"), "Line");
    int fine = count(scene("Plot3D[x+y,{x,0,1},{y,0,1},PlotPoints->40,Mesh->4]"), "Line");
    assertEquals(coarse, fine, "the same Mesh must give the same number of lines");
    assertTrue(coarse >= 8 && coarse <= 14, "expected about four lines each way, got " + coarse);
  }

  /** Vertices of a {@code GraphicsComplex} keep their own colours. */
  @Test
  public void vertexColoursSurviveTheWalk() {
    JsonNode polygon =
        element(scene("Graphics3D[GraphicsComplex[{{0,0,0},{1,0,0},{0,1,0}},{Polygon[{1,2,3}]},"
            + "VertexColors->{Red,Green,Blue}]]"), "Polygon");
    assertTrue(polygon.has("vertexColors"));
    assertEquals(9, polygon.get("vertexColors").size());
    assertEquals(1.0, polygon.get("vertexColors").get(0).asDouble(), 1e-9,
        "the first vertex is red");
  }

  /**
   * A list of integers inside a {@code GraphicsComplex} indexes the vertex pool.
   *
   * <p>
   * Three integers also look like a coordinate, and reading them that way collapsed every mesh line
   * of every surface plot to a single point, which drew nothing at all.
   */
  @Test
  public void indicesInsideAComplexAreNotCoordinates() {
    JsonNode line = element(
        scene("Graphics3D[GraphicsComplex[{{0,0,0},{1,0,0},{2,1,0}},{Line[{1,2,3}]}]]"), "Line");
    assertNotNull(line, "the indexed line was dropped");
    assertEquals(1, line.get("polylines").size());
    assertEquals(9, line.get("polylines").get(0).size(), "three vertices, three coordinates each");
  }

  /**
   * A closed isosurface must come out watertight.
   *
   * <p>
   * A hole in the surface shows as a white gap through it, and comes from a marching cubes cell
   * that triangulated the wrong edges. Counting edges catches that without anybody having to spot
   * the gap: in a closed surface every edge is shared by exactly two triangles.
   */
  @Test
  public void aClosedIsosurfaceHasNoHoles() {
    JsonNode polygon =
        element(scene("ContourPlot3D[x^2+y^2+z^2==1,{x,-2,2},{y,-2,2},{z,-2,2},PlotPoints->12]"),
            "Polygon");
    assertNotNull(polygon);
    JsonNode indices = polygon.get("indices");
    java.util.Map<Long, Integer> edges = new java.util.HashMap<>();
    for (int t = 0; t + 2 < indices.size(); t += 3) {
      int[] corner =
          {indices.get(t).asInt(), indices.get(t + 1).asInt(), indices.get(t + 2).asInt()};
      for (int c = 0; c < 3; c++) {
        int a = corner[c];
        int b = corner[(c + 1) % 3];
        edges.merge((long) Math.min(a, b) * 1_000_000L + Math.max(a, b), 1, Integer::sum);
      }
    }
    int unpaired = 0;
    for (int shared : edges.values()) {
      if (shared != 2) {
        unpaired++;
      }
    }
    assertEquals(0, unpaired, "the sphere has " + unpaired + " edges that are not shared by two"
        + " triangles, so it is not closed");
  }

  /**
   * {@code ExtentSize} chooses between the three ways a discrete plot can mark a value.
   *
   * <p>
   * {@code Automatic} is default appearance, a stem with a marker on top. The stem has to be a
   * line: drawn as a very thin box instead, a grid of them reads as a barcode.
   */
  @Test
  public void extentSizeChoosesHowValuesAreMarked() {
    JsonNode stems = scene("DiscretePlot3D[i+j,{i,1,4},{j,1,4}]");
    assertTrue(count(stems, "Line") > 0, "the default draws stems");
    assertTrue(count(stems, "Point") > 0, "the default marks each value");
    assertEquals(0, count(stems, "Cuboid"), "the default draws no bars");

    JsonNode bars = scene("DiscretePlot3D[i+j,{i,1,4},{j,1,4},ExtentSize->Full]");
    assertTrue(count(bars, "Cuboid") > 0, "ExtentSize -> Full draws bars");
    assertEquals(0, count(bars, "Line"));

    JsonNode points = scene("DiscretePlot3D[i+j,{i,1,4},{j,1,4},ExtentSize->None]");
    assertTrue(count(points, "Point") > 0, "ExtentSize -> None marks the values");
    assertEquals(0, count(points, "Line"), "ExtentSize -> None draws no stems");
    assertEquals(0, count(points, "Cuboid"));
  }

  /**
   * A discrete plot has to show its own tallest value.
   *
   * <p>
   * The outlier clamp that keeps a sampled function's poles from flattening the rest of a surface
   * is wrong here, because every value of a discrete plot is a real measurement. Applied to a
   * probability mass function it cut the range off below the peak, and the bars that reached above
   * it stood out through the top of the box.
   */
  @Test
  public void aDiscretePlotShowsItsWholeRange() {
    String call = "DiscretePlot3D[PDF[MultivariatePoissonDistribution[3,{1,1}],{t,u}],"
        + "{t,0,8},{u,0,8},ExtentSize->Full]";
    JsonNode scene = scene(call);
    double top = scene.get("plotRange").get(2).get(1).asDouble();
    double tallest = 0;
    for (JsonNode element : scene.get("elements")) {
      if (element.get("type").asText().equals("Cuboid")) {
        tallest = Math.max(tallest, element.get("max").get(2).asDouble());
      }
    }
    assertTrue(tallest > 0, "no bars were drawn");
    assertTrue(tallest <= top + 1e-9,
        "the tallest bar reaches " + tallest + " but the box only goes to " + top);
    assertTrue(top >= 0.06, "the range stops at " + top + ", below the peak of this distribution");
  }

  /** The 8 bit colour a {@code RGBColor} triple resolves to. */
  private static int rgb(double r, double g, double b) {
    return new java.awt.Color((float) r, (float) g, (float) b).getRGB() & 0x00FFFFFF;
  }

  /**
   * A surface does not start from the colour a curve does: a single {@code Plot3D} is gold, and
   * only the second surface in the same picture is the blue that a curve would have started at.
   */
  @Test
  public void surfaceColoursMatchTheWMADefaults() {
    JsonNode one = scene("Plot3D[Sin[x + y^2],{x,-3,3},{y,-2,2},PlotPoints->6]");
    assertEquals(rgb(0.880722, 0.611041, 0.142051), element(one, "Polygon").get("color").asInt(),
        "a single surface is WMA's gold");

    JsonNode many = scene("Plot3D[{x+y,x-y,x y},{x,-1,1},{y,-1,1},PlotPoints->4]");
    List<Integer> colours = new ArrayList<>();
    for (JsonNode element : many.get("elements")) {
      if (element.get("type").asText().equals("Polygon")) {
        colours.add(element.get("color").asInt());
      }
    }
    assertEquals(3, colours.size(), "one surface per function");
    assertEquals(rgb(0.880722, 0.611041, 0.142051), (int) colours.get(0));
    assertEquals(rgb(0.368417, 0.506779, 0.709798), (int) colours.get(1));
    assertEquals(rgb(0.560181, 0.691569, 0.194885), (int) colours.get(2));
    assertEquals(3, new java.util.HashSet<>(colours).size(),
        "surfaces drawn together must not share a colour");
  }

  /** A surface carries the white highlight. */
  @Test
  public void surfacesCarryTheWMAHighlight() {
    JsonNode polygon = element(scene("Plot3D[x+y,{x,0,1},{y,0,1},PlotPoints->4]"), "Polygon");
    assertTrue(polygon.has("specularity"), "a plotted surface has a specular highlight");
    assertEquals(1.0, polygon.get("specularity").asDouble(), 1e-9, "the highlight is white");
    assertEquals(3.0, polygon.get("specularExponent").asDouble(), 1e-9);
  }

  /**
   * A chart element is a darkened palette entry, and the body of a bar a lightened translucent one,
   * which is how we keeps overlapping bars readable.
   */
  @Test
  public void chartColoursMatchTheWMADefaults() {
    JsonNode bars = scene("DiscretePlot3D[i+j,{i,1,3},{j,1,3},ExtentSize->Full]");
    JsonNode bar = element(bars, "Cuboid");
    assertEquals(rgb(0.4512, 0.678, 0.8039999999999999), bar.get("color").asInt(),
        "the bar face is the lightened palette entry");
    assertEquals(0.5, bar.get("opacity").asDouble(), 1e-9, "and it is half transparent");

    JsonNode stems = scene("DiscretePlot3D[i+j,{i,1,3},{j,1,3}]");
    assertEquals(rgb(0.216, 0.54, 0.72), element(stems, "Line").get("color").asInt(),
        "a stem is the darkened palette entry");
  }

  /**
   * A curve or a scatter of points follows the ordinary plot cycle, which starts at blue; the points
   * are darkened like the markers of a chart.
   */
  @Test
  public void curvesAndPointsUseThePlotCycle() {
    assertEquals(rgb(0.216, 0.54, 0.72),
        element(scene("ListPointPlot3D[{{1,1,1},{2,2,2}}]"), "Point").get("color").asInt());
    assertEquals(rgb(0.24, 0.6, 0.8),
        element(scene("ParametricPlot3D[{Cos[t],Sin[t],t},{t,0,6},PlotPoints->8]"), "Line")
            .get("color").asInt());
  }

  /**
   * An unstyled solid is white and gets its shape from coloured lights.
   *
   * <p>
   * The three visible faces of a plain {@code Cuboid[]} are warm on top, magenta towards the viewer
   * and blue to the right. None of that is in the box: it is the lighting, and giving the box a
   * colour of its own would tint all three faces alike and flatten it.
   */
  @Test
  public void anUnstyledSolidIsWhiteAndLitByColouredLights() {
    JsonNode scene = scene("Graphics3D[Cuboid[]]");
    assertEquals(0xFFFFFF, element(scene, "Cuboid").get("color").asInt(),
        "an unstyled solid carries no colour of its own");

    JsonNode lights = scene.get("lights");
    assertEquals(5, lights.size(), "WMA's Automatic lighting is an ambient and four lights");
    assertEquals("AmbientLight", lights.get(0).get("type").asText());
    assertEquals(rgb(0.4, 0.2, 0.2), lights.get(0).get("color").asInt(), "a warm ambient");
    assertEquals(rgb(0.0, 0.18, 0.5), lights.get(1).get("color").asInt(), "blue from the right");
    assertEquals(rgb(0.18, 0.5, 0.18), lights.get(2).get("color").asInt(), "green from above");
    assertEquals(rgb(0.5, 0.18, 0.0), lights.get(3).get("color").asInt(), "red from the left");
    for (int i = 1; i < lights.size(); i++) {
      assertTrue(lights.get(i).get("fixedToCamera").asBoolean(),
          "the lights travel with the camera, so shading holds while the scene is turned");
    }
    // the ImageScaled position {2,0,2} is the direction the light comes from
    assertEquals(2.0, lights.get(1).get("position").get(0).asDouble(), 1e-9);
    assertEquals(0.0, lights.get(1).get("position").get(1).asDouble(), 1e-9);
  }

  /** An unstyled line is not lit, so white would make it invisible; it is black. */
  @Test
  public void anUnstyledLineIsBlack() {
    assertEquals(0x000000,
        element(scene("Graphics3D[Line[{{0,0,0},{1,1,1}}]]"), "Line").get("color").asInt());
    assertEquals(0x000000,
        element(scene("Graphics3D[Point[{0,0,0}]]"), "Point").get("color").asInt());
    assertEquals(0xFF0000,
        element(scene("Graphics3D[{Red,Line[{{0,0,0},{1,1,1}}]}]"), "Line").get("color").asInt(),
        "a colour directive still wins");
  }

  /** {@code Lighting -> "Neutral"} is white light, which a plotted surface asks for. */
  @Test
  public void neutralLightingIsWhite() {
    JsonNode lights = scene("Graphics3D[Sphere[],Lighting->\"Neutral\"]").get("lights");
    assertEquals(4, lights.size());
    assertEquals(rgb(0.35, 0.35, 0.35), lights.get(0).get("color").asInt());
    for (int i = 1; i < lights.size(); i++) {
      assertEquals(rgb(0.37, 0.37, 0.37), lights.get(i).get("color").asInt());
    }
    assertEquals(0, scene("Graphics3D[Sphere[],Lighting->None]").get("lights").size(),
        "Lighting -> None installs no lights at all");
  }

  /**
   * A ContourPlot3D lights each surface with lights of its own colour and gives the picture no
   * Lighting. What has no lights of its own in such a scene is lit neutrally.
   */
  @Test
  public void surfacesWithTheirOwnLightsAreLitNeutrally() {
    JsonNode lights =
        scene("ContourPlot3D[x^2+y^2+z^2,{x,-1,1},{y,-1,1},{z,-1,1},Contours->{1},PlotPoints->8]")
            .get("lights");
    assertEquals(4, lights.size(), "the neutral set, not the coloured automatic one");
    assertEquals(rgb(0.35, 0.35, 0.35), lights.get(0).get("color").asInt());
  }

  /** Lights which move with the camera multiply the colours as they are, lamps in the scene don't. */
  @Test
  public void cameraLightIsPlain() {
    assertTrue(scene("Plot3D[x*y,{x,0,1},{y,0,1},PlotPoints->5,ColorFunction->Hue]")
        .get("plainLights").asBoolean());
    assertTrue(scene("Graphics3D[Sphere[],Lighting->\"Neutral\"]").has("plainLights"));
    assertTrue(scene("Graphics3D[Sphere[]]").has("plainLights"));
    assertFalse(scene("Graphics3D[Sphere[],Lighting->{{\"Point\",Red,{2,2,2}}}]").has("plainLights"));
  }

  /** A surface in a given colour is lit as an object in a hand written Graphics3D is. */
  @Test
  public void aStyledSurfaceIsLitByTheColouredLights() {
    for (String plot : new String[] {"Plot3D[u*v", "ParametricPlot3D[{u,v,u*v}"}) {
      String input = plot + ",{u,0,1},{v,0,1},PlotPoints->5";
      assertEquals(rgb(0.4, 0.2, 0.2), ambient(input + ",PlotStyle->Orange]"), input);
      JsonNode polygon = element(
          scene(input + ",PlotStyle->{Orange,Specularity[White,10]}]"), "Polygon");
      assertFalse(polygon.has("lights"), input);
      // white light on a default surface and on the colours of a function
      assertEquals(rgb(0.35, 0.35, 0.35), ambient(input + "]"), input);
      assertEquals(rgb(0.35, 0.35, 0.35), ambient(input + ",ColorFunction->Hue]"), input);
      assertEquals(rgb(0.35, 0.35, 0.35),
          ambient(input + ",PlotStyle->Orange,Lighting->\"Neutral\"]"), input);
    }
  }

  private static int ambient(String input) {
    JsonNode light = scene(input).get("lights").get(0);
    assertEquals("AmbientLight", light.get("type").asText());
    return light.get("color").asInt();
  }

  /**
   * The parameters run over this sphere twice, the second time with the opposite orientation. Two
   * equal sheets with opposite normals flicker through each other, so each face is there once.
   */
  @Test
  public void aSurfaceWhichIsCoveredTwiceIsDrawnOnce() {
    String sphere = "ParametricPlot3D[{Sin[u]*Sin[v],Cos[u]*Sin[v],Cos[v]},{u,-Pi,Pi},"
        + "{v,-Pi,Pi},PlotPoints->9,MaxRecursion->0,PlotStyle->Orange,Mesh->None]";
    JsonNode indices = element(scene(sphere), "Polygon").get("indices");
    java.util.Set<List<Integer>> faces = new java.util.HashSet<>();
    for (int t = 0; t + 2 < indices.size(); t += 3) {
      List<Integer> face = new ArrayList<>(List.of(indices.get(t).asInt(),
          indices.get(t + 1).asInt(), indices.get(t + 2).asInt()));
      java.util.Collections.sort(face);
      // the facets at the poles have no area
      if (face.stream().distinct().count() == 3) {
        assertTrue(faces.add(face), "the face " + face + " is there twice");
      }
    }
    // 8 triangles around each pole and 16 quadrilaterals between them
    assertEquals(48, faces.size());
  }

  /** The renderer of a page is loaded after the scene is queued, so the page draws the queue. */
  @Test
  public void aStandalonePageDrawsItsScene() {
    String page =
        WebGLGraphics3D.generateStandaloneHTML((IAST) evaluator.eval("Graphics3D[Cuboid[]]"));
    int queued = page.indexOf("window.SymjaWebGLQueue.push(['webgl-container'");
    assertTrue(queued > 0);
    String module = page.substring(queued, page.indexOf("</script>", queued));
    assertTrue(module.contains("window.drainSymjaWebGLQueue();"), "the page never draws its queue");
  }

  /** The lights in the style of a surface go with the surface. */
  @Test
  public void aSurfaceCarriesItsOwnLights() {
    String plot = "Plot3D[x*y,{x,0,1},{y,0,1},PlotPoints->5";
    JsonNode lights = element(scene(plot + "]"), "Polygon").get("lights");
    assertEquals(4, lights.size());
    assertEquals("AmbientLight", lights.get(0).get("type").asText());
    assertEquals(rgb(0.30100577, 0.224146685, 0.090484535), lights.get(0).get("color").asInt());
    assertEquals("DirectionalLight", lights.get(1).get("type").asText());
    assertTrue(lights.get(1).get("fixedToCamera").asBoolean());
    assertEquals("[0.0,2.0,2.0]", lights.get(1).get("position").toString());
    assertTrue(element(scene(plot + ",PlotStyle->Red]"), "Polygon").get("lights") == null,
        "a colour of the call is lit by the lights of the scene");
  }

  @Test
  public void legendedIsUnwrappedAndItsTextKept() {
    JsonNode scene = scene("Legended[Graphics3D[Sphere[]],\"a sphere\"]");
    assertTrue(scene.get("showLegend").asBoolean());
    assertEquals("a sphere", scene.get("legendText").asText());
    assertNotNull(element(scene, "Sphere"));
  }

  /** The snippet has to carry the size the graphic asked for. */
  @Test
  public void theSnippetUsesTheRequestedImageSize() {
    IExpr result = evaluator.eval("Graphics3D[Sphere[],ImageSize->{640,480}]");
    String html = WebGLGraphics3D.generateHTMLSnippet((IAST) result);
    assertTrue(html.contains("width: 640px"), html.substring(0, Math.min(200, html.length())));
    assertTrue(html.contains("height: 480px"));
    assertTrue(html.contains("data-type=\"webgl\""),
        "the front end finds a 3D graphic by this marker");
  }

  /** The renderer the pages inline has to be readable from the classpath. */
  @Test
  public void theRendererScriptIsOnTheClasspath() {
    String script = WebGLGraphics3D.rendererScript();
    assertTrue(script.contains("renderSymjaWebGL"),
        "symja_webgl.js was not found next to the converter");
    assertTrue(script.length() > 10000, "the renderer looks truncated: " + script.length());
  }

  /** A browser that refuses WebGL still has to show the graphic. */
  @Test
  public void theRendererScriptDoesNotDependOnWebGL() {
    String script = WebGLGraphics3D.rendererScript();
    assertTrue(script.contains("var renderer = createRenderer();"),
        "a scene has to ask for whichever renderer the browser allows");
    assertTrue(script.contains("return new SoftwareRenderer();"),
        "the fallback without WebGL is missing");
  }

  // --------------------------------------------------------------- outline

  /**
   * A face is outlined whether or not an {@code EdgeForm} asked for it, and the crease angle says
   * how much of the shape the outline follows: the whole mesh when the user named an
   * {@code EdgeForm}, only the creases of the shape when nobody did.
   */
  @Test
  public void everyFaceAsksForAnOutline() {
    JsonNode plain = element(scene("Graphics3D[Cuboid[]]"), "Cuboid");
    assertTrue(plain.get("showMesh").asBoolean(), "a bare Cuboid is outlined");
    assertEquals(30.0, plain.get("edgeAngle").asDouble(), 1e-9, "creases only");

    JsonNode asked = element(scene("Graphics3D[{EdgeForm[Black],Cuboid[]}]"), "Cuboid");
    assertEquals(1.0, asked.get("edgeAngle").asDouble(), 1e-9, "an EdgeForm means the mesh");
    assertEquals(0, asked.get("edgeColor").asInt());

    for (String off : new String[] {"Graphics3D[{EdgeForm[],Cuboid[]}]",
        "Graphics3D[{EdgeForm[None],Cuboid[]}]"}) {
      assertFalse(element(scene(off), "Cuboid").get("showMesh").asBoolean(),
          off + " draws no edge");
    }
  }

  /** {@code Opacity} tints the face; the outline keeps its own transparency. */
  @Test
  public void opacityDoesNotReachTheOutline() {
    JsonNode faded =
        element(scene("Graphics3D[{Opacity[0.3],EdgeForm[Black],Cuboid[]}]"), "Cuboid");
    assertEquals(0.3, faded.get("opacity").asDouble(), 1e-9);
    assertEquals(1.0, faded.get("edgeOpacity").asDouble(), 1e-9, "the outline stays opaque");

    JsonNode wireframe = element(scene("Graphics3D[{Opacity[0],Cuboid[]}]"), "Cuboid");
    assertEquals(0.0, wireframe.get("opacity").asDouble(), 1e-9);
    assertEquals(1.0, wireframe.get("edgeOpacity").asDouble(), 1e-9);

    // an Opacity inside the EdgeForm, in either of the two forms it can take, does fade it
    for (String input : new String[] {"Graphics3D[{EdgeForm[Opacity[0.5,Black]],Cuboid[]}]",
        "Graphics3D[{EdgeForm[{Opacity[0.5],Black}],Cuboid[]}]"}) {
      assertEquals(0.5, element(scene(input), "Cuboid").get("edgeOpacity").asDouble(), 0.01, input);
    }
  }

  /**
   * A plotted surface carries an explicit {@code EdgeForm[None]}, so the default cannot reach it.
   */
  @Test
  public void aPlottedSurfaceKeepsItsCleanSkin() {
    for (String input : new String[] {"Plot3D[Sin[x y],{x,-1,1},{y,-1,1},PlotPoints->4]",
        "ParametricPlot3D[{Cos[t],Sin[t],u},{t,0,Pi},{u,0,1},PlotPoints->4]",
        "ListPlot3D[{{1,2},{3,4}}]"}) {
      assertFalse(element(scene(input), "Polygon").get("showMesh").asBoolean(),
          input + " must not outline every facet");
    }
  }

  /**
   * Polygons without normals are flat in the browser as well. The script must not average the faces
   * around a shared vertex, which gives a smooth surface and takes the effect from
   * <code>NormalsFunction -> None</code>.
   */
  @Test
  public void aSurfaceWithoutNormalsShowsItsFlatFaces() {
    JsonNode flat = element(scene("RegionPlot3D[x^2+y^2+z^2<1,{x,-2,2},{y,-2,2},{z,-2,2},"
        + "PlotPoints->9,NormalsFunction->None,Mesh->None]"), "Polygon");
    assertTrue(flat.get("vertexNormals") == null);
    String script = WebGLGraphics3D.rendererScript();
    int from = script.indexOf("function buildPolygon(el)");
    String polygon = script.substring(from, script.indexOf("\n    }\n", from));
    int split = polygon.indexOf("geometry = geometry.toNonIndexed()");
    assertTrue(split > 0, "the faces share their vertices");
    assertTrue(polygon.indexOf("geometry.computeVertexNormals()") > split);
  }

  /** The triangles between scattered points form a smooth surface like the cells of a grid. */
  @Test
  public void aSurfaceOverScatteredPointsIsSmooth() {
    // the corners of a square pyramid and its top
    JsonNode normals = element(scene("ListPlot3D[{{-1,-1,0},{1,-1,0},{1,1,0},{-1,1,0},{0,0,1}},"
        + "Mesh->None,BoundaryStyle->None]"), "Polygon").get("vertexNormals");
    assertNotNull(normals);
    assertEquals(15, normals.size());
    boolean top = false;
    for (int i = 0; i < 15; i += 3) {
      double x = normals.get(i).asDouble();
      double y = normals.get(i + 1).asDouble();
      double z = normals.get(i + 2).asDouble();
      assertEquals(1.0, Math.sqrt(x * x + y * y + z * z), 1e-9);
      assertTrue(z > 0.5);
      top |= Math.abs(x) < 1e-9 && Math.abs(y) < 1e-9;
    }
    assertTrue(top, "the faces around the top share its normal");
  }

  /** A curved slice is smooth and a plane is flat, also where several planes meet. */
  @Test
  public void aCurvedSliceIsSmooth() {
    for (String plot : new String[] {"SliceDensityPlot3D", "SliceContourPlot3D"}) {
      String ranges = ",{x,-1,1},{y,-1,1},{z,-1,1},PlotPoints->9]";
      JsonNode sphere = element(scene(plot + "[x+y*z,x^2+y^2+z^2==0.8" + ranges), "Polygon");
      JsonNode points = sphere.get("points");
      JsonNode normals = sphere.get("vertexNormals");
      assertNotNull(normals, plot);
      assertEquals(points.size(), normals.size());
      for (int i = 0; i < points.size(); i += 3) {
        double[] p = {points.get(i).asDouble(), points.get(i + 1).asDouble(),
            points.get(i + 2).asDouble()};
        double[] n = {normals.get(i).asDouble(), normals.get(i + 1).asDouble(),
            normals.get(i + 2).asDouble()};
        assertTrue(Math.abs(Vec3.dot(p, n)) > 0.97 * Vec3.length(p) * Vec3.length(n), plot);
      }
      assertTrue(element(scene(plot + "[x+y*z,\"CenterPlanes\"" + ranges), "Polygon")
          .get("vertexNormals") == null, plot);
    }
  }
}
