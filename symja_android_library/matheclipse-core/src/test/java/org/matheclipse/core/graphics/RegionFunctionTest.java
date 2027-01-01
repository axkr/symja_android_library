package org.matheclipse.core.graphics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * {@code RegionFunction} across the plot families.
 *
 * <p>
 * {@link PlotOptionMatrixTest} and {@link Graphics3DOptionMatrixTest} assert that the option
 * changes the picture at all. These are the cases where the change has to be a particular one -
 * fewer samples, a curve broken into two, a raster cell that went transparent - so they are counted
 * rather than compared.
 *
 * <p>
 * The predicate is handed the whole tuple its family documents - real coordinates everywhere except
 * the two complex plots, which pass the sample point and the value - and that is more arguments
 * than most predicates name. That is deliberate and is pinned here: {@code Function} binds the
 * parameters it declares and discards the rest, so a caller may write {@code Function({x, y}, ...)}
 * for a plot that supplies three coordinates.
 */
public class RegionFunctionTest {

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
    evaluator.eval("ClearAll(a,b,c,f,i,j,k,n,p,r,s,t,u,v,w,x,y,z)");
  }

  private static int count(String expression) {
    IExpr result = evaluator.eval(expression);
    int value = result.toIntDefault(-1);
    assertTrue(value >= 0, expression + " did not count anything: " + result);
    return value;
  }

  /** The least and the greatest squared distance from the origin of a point of a polygon. */
  private static String shadedRadii(String plot) {
    return "With({g = " + plot + "}, MinMax(Map(#.# &, "
        + "First(Cases(g, GraphicsComplex(q_, ___) :> q, Infinity))"
        + "[[Union(Flatten(Cases(g, Polygon(l_) :> l, Infinity)))]])))";
  }

  /** How many separate polylines the graphic carries. */
  private static int lines(String plot) {
    return count("Length(Cases(" + plot + ",_Line,Infinity))");
  }

  /** How many points those polylines are drawn through, all of them together. */
  private static int linePoints(String plot) {
    return count("Total(Cases(" + plot + ",Line(l_):>Length(l),Infinity))");
  }

  /** How many vertices a {@code GraphicsComplex} was built from. */
  private static int vertices(String plot) {
    return count("Total(Cases(" + plot + ",GraphicsComplex(v_,__):>Length(v),Infinity))");
  }

  /** How many corners the drawn polygons have, all of them together. */
  private static int polygonPoints(String plot) {
    return count("Total(Cases(" + plot + ",Polygon(l_):>Length(l),Infinity))");
  }

  /**
   * How many raster cells were left unpainted: the cells of fully transparent colour. A raster's
   * cells are numbers, {r, g, b} or {r, g, b, a}.
   */
  private static int transparentCells(String plot) {
    return count(
        "Count(Flatten(Cases(" + plot + ",Raster(d_,___):>d,Infinity),2)," + "{_,_,_,a_/;a==0})");
  }

  // -----------------------------------------------------------------------------------------
  // 2D plots that sample a curve
  // -----------------------------------------------------------------------------------------

  /**
   * The curve stops where the region does, and starts again on the other side.
   *
   * <p>
   * Two humps of a sine are two separate polylines, not one polyline with a chord along the axis
   * between them. The region is tested inside the sampler, so the adaptive refinement finds the
   * crossing rather than stepping over it.
   */
  @Test
  public void plotBreaksTheCurveWhereTheRegionEnds() {
    String base = "Plot(Sin(x),{x,0,12},PlotPoints->60";
    assertEquals(1, lines(base + ")"), "the whole sine is one polyline");
    assertEquals(60, linePoints(base + ")"));

    String half = base + ",RegionFunction->Function({x,y},y>0))";
    assertEquals(2, lines(half), "the two humps above the axis are two polylines");
    assertTrue(linePoints(half) < 40, "only the samples above the axis are drawn");
  }

  /** The settings that mean "no region" leave the picture exactly as it was. */
  @Test
  public void theDefaultsKeepTheWholePicture() {
    String base = "Plot(Sin(x),{x,0,12},PlotPoints->60";
    int whole = linePoints(base + ")");
    assertEquals(whole, linePoints(base + ",RegionFunction->Automatic)"));
    assertEquals(whole, linePoints(base + ",RegionFunction->None)"));
    assertEquals(whole, linePoints(base + ",RegionFunction->(True&))"), "(True&) is the default");
  }

  @Test
  public void polarPlotIsClippedInPolarCoordinates() {
    String base = "PolarPlot(1+Cos(t),{t,0,6.28}";
    assertEquals(1, lines(base + ")"));
    // the cardioid's radius drops below one over the second half of its sweep
    String outer = base + ",RegionFunction->Function({x,y,th,r},r>1))";
    assertEquals(2, lines(outer), "the lobe is cut where the radius drops below one");
    assertTrue(linePoints(outer) < linePoints(base + ")"));
  }

  @Test
  public void parametricPlotBreaksTheCurve() {
    String base = "ParametricPlot({Cos(t),Sin(t)},{t,0,6.3}";
    assertEquals(1, lines(base + ")"), "a circle is one closed polyline");
    String upper = base + ",RegionFunction->Function({x,y,t},y>0))";
    assertEquals(2, lines(upper), "the two ends of the upper half arrive separately");
    // the samples above the axis, and the point of the axis each of the three ends runs up to
    assertTrue(linePoints(upper) < linePoints(base + ")") / 2 + 10,
        "about half the sweep is above the axis");
  }

  /**
   * A curve does not stop at the last sample the region takes: it runs up to the edge of the
   * region, which is located between that sample and the next one.
   */
  @Test
  public void aParametricCurveRunsUpToTheEdgeOfTheRegion() {
    // the parabola leaves the strip 1/4 < y < 2 at x = +-1/2 and x = +-Sqrt(2)
    String ends = "Cases(ParametricPlot({t,t^2},{t,-2,2},PlotPoints->50,"
        + "RegionFunction->Function({x,y},1/4<y<2)),Line(l_):>{First(l),Last(l)},Infinity)";
    assertEquals("True", evaluator.eval("Max(Abs(Flatten(" + ends + ")-Flatten({"
        + "{{-Sqrt(2),2},{-1/2,1/4}},{{1/2,1/4},{Sqrt(2),2}}})))<10^-9").toString());
    // the parameter is the third argument of the region
    String half = "Cases(ParametricPlot({3*Cos(t),Sin(t)},{t,0,6},PlotPoints->40,"
        + "RegionFunction->Function({x,y,u},1<u<4)),Line(l_):>{First(l),Last(l)},Infinity)";
    assertEquals("True", evaluator.eval("Max(Abs(Flatten(" + half + ")-Flatten({"
        + "{{3*Cos(1),Sin(1)},{3*Cos(4),Sin(4)}}})))<10^-9").toString());
    // a point the region takes never lies outside of it
    assertEquals("True",
        evaluator.eval("AllTrue(Flatten(Cases(ParametricPlot({t,t^2},{t,-2,2},PlotPoints->50,"
            + "RegionFunction->Function({x,y},1/4<y<2)),Line(l_):>l,Infinity),2)[[2;;;;2]],"
            + "1/4<#<2&)").toString());
    // where the curve has no value there is no edge to look for
    assertEquals(2, lines("ParametricPlot({t,1/t},{t,-1,1},PlotPoints->40,"
        + "RegionFunction->Function({x,y},Abs(y)<50))"));
  }

  @Test
  public void aParametricRegionIsCutToShape() {
    String base = "ParametricPlot({u,v},{u,0,1},{v,0,1}";
    int square = polygonPoints(base + ")");
    int triangle = polygonPoints(base + ",RegionFunction->Function({x,y,u,v},x+y<1))");
    assertTrue(triangle > 0 && triangle < square,
        "half a square is fewer cells than all of it, got " + triangle + " of " + square);
  }

  // -----------------------------------------------------------------------------------------
  // 2D plots that sample a grid
  // -----------------------------------------------------------------------------------------

  @Test
  public void contourPlotIsRestrictedToTheRegion() {
    String base = "ContourPlot(x*y,{x,0,3},{y,0,3},PlotPoints->10";
    int whole = polygonPoints(base + ")");
    int right = polygonPoints(base + ",RegionFunction->Function({x,y,z},x>1))");
    assertTrue(right > 0 && right < whole,
        "two thirds of the square is less than all of it, got " + right + " of " + whole);
    assertEquals(whole, polygonPoints(base + ",RegionFunction->Automatic)"));
  }

  /**
   * A contour plot restricted to an annulus.
   *
   * <p>
   * Before the region was honoured this drew a filled square, because the grid sampler ignored the
   * option entirely. The hole in the middle is what the option is for.
   */
  @Test
  public void anAnnulusIsHollow() {
    String base = "ContourPlot(x^2-y^2,{x,-3,3},{y,-3,3},PlotPoints->20";
    String annulus = base + ",RegionFunction->Function({x,y,z},2<x^2+y^2<9))";
    // the squared radii of the shaded points: the whole square without the region, the annulus
    // up to the clipping along its circles with it
    IExpr square = evaluator.eval(shadedRadii(base + ")"));
    IExpr ring = evaluator.eval(shadedRadii(annulus));
    assertTrue(square.first().evalf() < 0.5 && square.second().evalf() > 17.0,
        "without the region the corners and the middle are drawn, got " + square);
    assertTrue(ring.first().evalf() > 1.9 && ring.second().evalf() < 9.1,
        "the disc in the middle and the corners outside are not drawn, got " + ring);
    // a point in the hole is not covered by any polygon
    IExpr covered = evaluator.eval(
        "MemberQ(Cases(Normal(" + annulus
            + "),Polygon(l_):>l,Infinity),{___,{x_,y_},___}/;x^2+y^2<1)");
    assertTrue(covered.isFalse(), "nothing is drawn inside the inner radius");
  }

  @Test
  public void densityPlotLeavesRejectedCellsTransparent() {
    String base = "DensityPlot(x*y,{x,0,3},{y,0,3},PlotPoints->10";
    assertEquals(0, transparentCells(base + ")"), "every cell is painted without a region");
    assertTrue(transparentCells(base + ",RegionFunction->Function({x,y,z},x>1))") > 0,
        "the cells outside the region are left unpainted");
  }

  @Test
  public void theListVariantsTakeTheSameRegion() {
    String contour = "ListContourPlot(Table(x*y,{x,1,8},{y,1,8})";
    assertTrue(polygonPoints(contour + ",RegionFunction->Function({x,y,z},x>4))") //
        < polygonPoints(contour + ")"));

    String density = "ListDensityPlot(Table(x*y,{x,1,8},{y,1,8})";
    assertEquals(0, transparentCells(density + ")"));
    assertTrue(transparentCells(density + ",RegionFunction->Function({x,y,z},x>4))") > 0);
  }

  /**
   * The complex plots select on the sample point and on the value, both complex.
   *
   * <p>
   * This is the one family that is not handed a tuple of real coordinates: {@code z} is the point
   * the function was sampled at and {@code f} is what it came back with, so a region may be written
   * either way round - {@code Abs(z) < 2} shapes the domain, {@code 1 <= Abs(f) <= 2} cuts the
   * zeros and the poles out of it.
   */
  @Test
  public void theComplexPlotsSelectOnThePointAndOnTheValue() {
    String plot = "ComplexPlot(z,{z,-2-2*I,2+2*I},PlotPoints->40";
    assertEquals(0, transparentCells(plot + ")"), "every cell is painted without a region");
    // the disc of radius two covers pi/4 of the square it is inscribed in
    int outsideDisc = transparentCells(plot + ",RegionFunction->Function({z,f},Abs(z)<2))");
    assertTrue(outsideDisc > 250 && outsideDisc < 450,
        "about a fifth of the square lies outside the disc, got " + outsideDisc + " of 1600");
    assertEquals(800,
        transparentCells(plot + ",RegionFunction->Function({z,f},-Pi/2<=Arg(z)<Pi/2))"),
        "half the plane by argument is exactly half the cells");
    assertEquals(0, transparentCells(plot + ",RegionFunction->Automatic)"));

    // a region on the value rather than on the point
    assertTrue(transparentCells("ComplexPlot((z^2-1)/(z^2+1),{z,-2-2*I,2+2*I},PlotPoints->40,"
        + "RegionFunction->Function({z,f},1<=Abs(f)<=2))") > 0);

    String surface = "ComplexPlot3D(z,{z,-2-2*I,2+2*I},PlotPoints->20";
    assertEquals(400, vertices(surface + ")"));
    assertTrue(vertices(surface + ",RegionFunction->Function({z,f},Abs(z)<2))") < 400);
    assertTrue(vertices("ComplexPlot3D(Sqrt(z),{z,-2-2*I,2+2*I},PlotPoints->20,"
        + "RegionFunction->Function({z,f},Abs(f)<1))") < 400);
    assertEquals(400, vertices(surface + ",RegionFunction->Automatic)"));
  }

  /**
   * Every 3D plot with a sampling grid outlines what it drew, when asked.
   *
   * <p>
   * {@code Plot3D} and {@code ListPlot3D} outline their surface by default, as Mathematica does:
   * its output carries {@code {GrayLevel[0], Line[...]}} even with {@code Mesh -> None}. For them
   * {@code None} takes the outline away. {@code SphericalPlot3D} outlines a surface in a dark grey
   * at the ends of its ranges. The other surfaces draw none until asked, so for them
   * {@code Automatic} and {@code None} leave the graphic byte for byte the same as no option at
   * all.
   */
  @Test
  public void theThreeDimensionalSurfacesOutlineWhatTheyDrew() {
    String[] outlined = { //
        "ListPlot3D(Table(i*j,{i,1,8},{j,1,8})", "Plot3D(x+y,{x,-2,2},{y,-2,2},PlotPoints->12",
        "SphericalPlot3D(1,{t,0,3},{p,0,6},PlotPoints->12"};
    for (String base : outlined) {
      assertEquals(lines(base + ",BoundaryStyle->None)") + 1, lines(base + ")"),
          base + " drew no rim by default");
      assertTrue(
          evaluator.eval("SameQ(" + base + ")," + base + ",BoundaryStyle->Automatic))").isTrue(),
          base + " is not outlined the way Automatic outlines it");
      String rim = base.startsWith("Spherical") ? "GrayLevel(0.2)" : "GrayLevel(0)";
      assertTrue(evaluator.eval("MemberQ(" + base + "),{" + rim + ",_Line},Infinity)").isTrue(),
          base + " did not draw the default rim in " + rim);
      assertTrue(evaluator.eval("MemberQ(" + base + ",BoundaryStyle->Red),Red,Infinity)").isTrue(),
          base + " did not draw the rim in the style it was given");
    }

    String[] bases = { //
        "ParametricPlot3D({Cos(u)*Cos(v),Sin(u)*Cos(v),Sin(v)},{u,0,6},{v,-1,1},PlotPoints->12",
        "RevolutionPlot3D(Sqrt(t),{t,0,4},PlotPoints->12"};
    for (String base : bases) {
      int plain = lines(base + ")");
      assertTrue(lines(base + ",BoundaryStyle->Red)") > plain, base + " drew no rim");
      assertTrue(
          evaluator.eval("SameQ(" + base + ")," + base + ",BoundaryStyle->Automatic))").isTrue(),
          base + " changed without being asked to");
      assertTrue(evaluator.eval("SameQ(" + base + ")," + base + ",BoundaryStyle->None))").isTrue(),
          base + " outlined something for None");
      assertTrue(evaluator.eval("MemberQ(" + base + ",BoundaryStyle->Red),Red,Infinity)").isTrue(),
          base + " did not draw the rim in the style it was given");
    }
  }

  /** The ranges of a closed sphere end in the seam from pole to pole, which is drawn once. */
  @Test
  public void aClosedSphereIsOutlinedByItsSeam() {
    String sphere =
        "SphericalPlot3D(1,{t,0,Pi},{p,0,2*Pi},PlotPoints->12,MaxRecursion->0,Mesh->None";
    assertEquals(1, lines(sphere + ")"));
    assertEquals(0, lines(sphere + ",BoundaryStyle->None)"));
    evaluator.eval("seam=Module({g=First(Cases(" + sphere + "),_GraphicsComplex,Infinity))},"
        + "Map(g[[1]][[#]]&,First(Cases(g,Line(l_,___):>l,Infinity))))");
    assertEquals("11", evaluator.eval("Length(seam)").toString());
    assertTrue(evaluator
        .eval("AllTrue(Flatten(seam,1),#[[1]]>-10^-9&&Abs(#[[2]])<10^-9&)").isTrue(),
        "the seam lies at the start of the second range");
    assertEquals(1, lines(sphere.replace("2*Pi", "3") + ")"));
  }

  /** The rim follows the edge a region cut, not the edge of the sampled rectangle. */
  @Test
  public void theOutlineFollowsTheRegionEdge() {
    String[][] regions = { //
        {"ParametricPlot3D({Cos(u)*Cos(v),Sin(u)*Cos(v),Sin(v)},{u,0,6},{v,-1,1},PlotPoints->12",
            "RegionFunction->Function({x,y,z,u,v},z>0)"},
        {"SphericalPlot3D(1,{t,0,3},{p,0,6},PlotPoints->16",
            "RegionFunction->Function({x,y,z,t,p,r},z>0)"},
        {"RevolutionPlot3D(Sqrt(t),{t,0,4},PlotPoints->12",
            "RegionFunction->Function({x,y,z,t,th,r},x>0)"},
        {"ListPlot3D(Table(i*j,{i,1,8},{j,1,8})", "RegionFunction->Function({x,y,z},x>4)"},
        {"Plot3D(x+y,{x,-2,2},{y,-2,2},PlotPoints->20",
            "RegionFunction->Function({x,y,z},x^2+y^2<1)"}};
    for (String[] row : regions) {
      String cut = row[0] + "," + row[1];
      assertTrue(lines(cut + ",BoundaryStyle->None)") < lines(cut + ",BoundaryStyle->Red)"),
          row[0] + " did not outline the edge its region cut");
    }
  }

  /** The sides of the polygons as pairs of points, and how many polygons each belongs to. */
  private static Map<Set<IExpr>, Integer> polygonSides(IExpr graphic) {
    Map<Set<IExpr>, Integer> sides = new HashMap<>();
    IAST points = (IAST) evaluator.getEvalEngine()
        .evaluate(F.First(F.Cases(graphic, F.$b(S.GraphicsComplex), F.CInfinity))).first();
    IAST polygons = (IAST) evaluator.getEvalEngine()
        .evaluate(F.Cases(graphic, F.$b(S.Polygon), F.CInfinity));
    for (IExpr polygon : polygons) {
      IAST faces = (IAST) polygon.first();
      for (IExpr element : faces.arg1().isList() ? faces : F.list(faces)) {
        IAST face = (IAST) element;
        for (int k = 1; k <= face.argSize(); k++) {
          IExpr from = points.get(face.get(k).toIntDefault());
          IExpr to = points.get(face.get(k % face.argSize() + 1).toIntDefault());
          if (!from.equals(to)) {
            sides.merge(Set.of(from, to), 1, Integer::sum);
          }
        }
      }
    }
    return sides;
  }

  /** The segments of the lines as pairs of points, the points taken from the complex or given. */
  private static Set<Set<IExpr>> lineSegments(IExpr graphic) {
    Set<Set<IExpr>> segments = new HashSet<>();
    IAST points = (IAST) evaluator.getEvalEngine()
        .evaluate(F.First(F.Cases(graphic, F.$b(S.GraphicsComplex), F.CInfinity))).first();
    IAST lines =
        (IAST) evaluator.getEvalEngine().evaluate(F.Cases(graphic, F.$b(S.Line), F.CInfinity));
    for (IExpr line : lines) {
      IAST list = (IAST) line.first();
      // one segment of two points in space, or a list of pairs of vertex numbers
      boolean spatial = list.arg1().first().isReal() && list.arg1().argSize() == 3;
      for (IExpr element : spatial ? F.list(list) : list) {
        IAST pair = (IAST) element;
        IExpr from = spatial ? pair.arg1() : points.get(pair.arg1().toIntDefault());
        IExpr to = spatial ? pair.arg2() : points.get(pair.arg2().toIntDefault());
        segments.add(Set.of(from, to));
      }
    }
    return segments;
  }

  /**
   * The outline runs along the edge of the patches a region leaves, not across them.
   *
   * <p>
   * A side of the outline belongs to one polygon; a side two polygons share lies inside a patch.
   * The patches here are only a few samples wide, so most of each of them is cells the region cut.
   */
  @Test
  public void theOutlineIsNotDrawnOnThePatches() {
    String[] plots = { //
        "RevolutionPlot3D({2+Cos(t),Sin(t)},{t,0,3},PlotPoints->20,"
            + "RegionFunction->Function({x,y,z,t,p,r},Sin(5*t)*Sin(4*p)>0.2)",
        "RevolutionPlot3D({2+Cos(t),Sin(t)},{t,0,3},PlotPoints->20,MeshShading->{Red,Blue},"
            + "RegionFunction->Function({x,y,z,t,p,r},Sin(5*t)*Sin(4*p)>0.2)",
        "ParametricPlot3D({u,v,u*v},{u,0,3},{v,0,3},PlotPoints->20,"
            + "RegionFunction->Function({x,y,z,u,v},Sin(5*u)*Sin(4*v)>0.2)",
        "SphericalPlot3D(2+Cos(t),{t,0,3},{p,0,6},PlotPoints->20,"
            + "RegionFunction->Function({x,y,z,t,p,r},Sin(5*t)*Sin(4*p)>0.2)",
        "ComplexPlot3D(z^2,{z,-2-2*I,2+2*I},PlotPoints->20,"
            + "RegionFunction->Function({z,f},Sin(4*Re(z))*Sin(3*Im(z))>0.2)",
        "Plot3D(x-y,{x,0,3},{y,0,3},PlotPoints->20,"
            + "RegionFunction->Function({x,y,z},Sin(5*x)*Sin(4*y)>0.2)"};
    for (String plot : plots) {
      IExpr graphic = evaluator.eval(plot + ",Mesh->None,BoundaryStyle->Yellow)");
      Set<Set<IExpr>> rim = new HashSet<>();
      polygonSides(graphic).forEach((side, polygons) -> {
        if (polygons == 1) {
          rim.add(side);
        }
      });
      assertTrue(rim.size() > 50, plot + " has patches");
      assertEquals(rim, lineSegments(graphic), plot);
    }
  }

  /**
   * {@code ComplexPlot3D} outlines the domain it drew.
   *
   * <p>
   * Without a region that is one closed line round the rectangle, which is what it always drew.
   * With one the rectangle has holes in it, so the outline has to follow the edge of what survived
   * instead - and a single closed line cannot describe that.
   */
  @Test
  public void theComplexSurfaceOutlinesWhatSurvived() {
    String base = "ComplexPlot3D(z,{z,-2-2*I,2+2*I},PlotPoints->20";
    assertEquals(1, lines(base + ")"), "the rim of the rectangle is one closed line");
    assertTrue(lines(base + ",RegionFunction->Function({z,f},Abs(z)<2))") > 1,
        "the edge of the region is followed segment by segment");
    assertEquals(0, lines(base + ",RegionFunction->Function({z,f},Abs(z)<2),BoundaryStyle->None)"),
        "None outlines nothing, region or no region");
  }

  /**
   * {@code BoundaryStyle} outlines what was drawn.
   *
   * <p>
   * With no region that is the rim of the plot rectangle; with one it is also the edge the region
   * cuts, which is why the outlined picture carries more segments than the plain rectangle does.
   */
  @Test
  public void boundaryStyleOutlinesTheRegionEdge() {
    String base = "ContourPlot(x*y,{x,0,3},{y,0,3},PlotPoints->10";
    int plain = lines(base + ")");
    int rim = lines(base + ",BoundaryStyle->Red)");
    assertTrue(rim > plain, "the rim of the rectangle is drawn");
    assertEquals(plain, lines(base + ",BoundaryStyle->Automatic)"), "no outline unless asked");
    assertEquals(plain, lines(base + ",BoundaryStyle->None)"));

    String region = base + ",RegionFunction->Function({x,y,z},x^2+y^2<4)";
    assertTrue(lines(region + ",BoundaryStyle->Red)") > lines(region + ")"),
        "the edge of the region is outlined too");

    String density = "DensityPlot(x*y,{x,0,3},{y,0,3},PlotPoints->10";
    assertTrue(lines(density + ",BoundaryStyle->Red)") > lines(density + ")"));
  }

  /**
   * The polylines of a {@code Line} as {@code {x, y}} points: {@code points} are given as they are
   * or as vertex numbers of the complex with the coordinates {@code vertices}.
   */
  private static void polylines(IAST points, IAST vertices, List<double[][]> result) {
    if (points.arg1().isList() && points.arg1().first().isList()
        || points.arg1().isList() && points.arg1().first().isInteger()) {
      for (IExpr part : points) {
        polylines((IAST) part, vertices, result);
      }
      return;
    }
    double[][] line = new double[points.argSize()][];
    for (int k = 0; k < line.length; k++) {
      IExpr point = points.get(k + 1);
      IExpr at = point.isList() ? point : vertices.get(point.toIntDefault());
      line[k] = new double[] {at.first().evalf(), at.second().evalf()};
    }
    result.add(line);
  }

  /** The lines drawn in {@code Yellow}, which is the style the outline is asked for in. */
  private static List<double[][]> yellowLines(String plot) {
    List<double[][]> result = new ArrayList<>();
    IExpr graphic = evaluator.eval(plot);
    IAST complexes = (IAST) evaluator.getEvalEngine()
        .evaluate(F.Cases(graphic, F.$b(S.GraphicsComplex), F.CInfinity));
    IAST vertices = complexes.isEmpty() ? F.CEmptyList : (IAST) complexes.arg1().first();
    IAST groups = (IAST) evaluator.getEvalEngine()
        .evaluate(F.Cases(graphic, F.List(F.eval(S.Yellow), F.$ps("x")), F.CInfinity));
    for (IExpr group : groups) {
      for (IExpr line : (IAST) evaluator.getEvalEngine()
          .evaluate(F.Cases(group, F.$b(S.Line), F.CInfinity))) {
        polylines((IAST) line.first(), vertices, result);
      }
    }
    return result;
  }

  /**
   * The outline follows the edge of the region, not the cells of the sampling grid inside it: a
   * quarter of a disc is outlined by its arc and its two radii on the rim of the plot.
   */
  @Test
  public void theFlatOutlineFollowsTheRegionEdge() {
    String region = "RegionFunction->Function({x,y,z},x^2+y^2<2.25),BoundaryStyle->Yellow)";
    String data = "(Table(x+2*y,{y,0,2,0.1},{x,0,2,0.1}),DataRange->{{0,2},{0,2}},";
    String[] plots = { //
        "ContourPlot(x+2*y,{x,0,2},{y,0,2},PlotPoints->20," + region,
        "DensityPlot(x+2*y,{x,0,2},{y,0,2},PlotPoints->20," + region,
        "ListContourPlot" + data + region, //
        "ListDensityPlot" + data + region};
    for (String plot : plots) {
      double length = 0.0;
      for (double[][] line : yellowLines(plot)) {
        for (int k = 0; k < line.length; k++) {
          double x = line[k][0];
          double y = line[k][1];
          double offEdge = Math.min(Math.min(x, y), Math.abs(Math.hypot(x, y) - 1.5));
          assertEquals(0.0, offEdge, 0.005, plot + " at " + x + ", " + y);
          if (k > 0) {
            length += Math.hypot(x - line[k - 1][0], y - line[k - 1][1]);
          }
        }
      }
      assertEquals(3.0 + 0.75 * Math.PI, length, 0.02, plot);
    }
  }

  /** Without a region the outline is the frame, and the frame of a hole without values. */
  @Test
  public void theFlatOutlineGoesRoundAHole() {
    String plot = "DensityPlot(If(Abs(x-2)<0.9&&Abs(y-2)<0.9,Indeterminate,x+y),{x,0,4},{y,0,4},"
        + "PlotPoints->8,BoundaryStyle->Yellow)";
    double length = 0.0;
    for (double[][] line : yellowLines(plot)) {
      for (int k = 1; k < line.length; k++) {
        length += Math.hypot(line[k][0] - line[k - 1][0], line[k][1] - line[k - 1][1]);
      }
    }
    // the samples at 1.5, 2 and 2.5 have no value, which leaves the hole from 1 to 3
    assertEquals(16.0 + 8.0, length, 1.0e-9);
  }

  // -----------------------------------------------------------------------------------------
  // 3D plots
  // -----------------------------------------------------------------------------------------

  @Test
  public void theThreeDimensionalSurfacesAreCutToo() {
    String plot3D = "Plot3D(x+y,{x,-2,2},{y,-2,2},PlotPoints->20";
    assertTrue(vertices(plot3D + ",RegionFunction->Function({x,y,z},x^2+y^2<1))") //
        < vertices(plot3D + ")") / 2);

    String parametric = "ParametricPlot3D({Cos(u)*Cos(v),Sin(u)*Cos(v),Sin(v)},"
        + "{u,0,6},{v,-1,1},PlotPoints->20";
    assertTrue(vertices(parametric + ",RegionFunction->Function({x,y,z,u,v},z>0))") //
        < vertices(parametric + ")"));

    String spherical = "SphericalPlot3D(1,{t,0,3},{p,0,6},PlotPoints->12";
    assertTrue(vertices(spherical + ",RegionFunction->Function({x,y,z,t,p,r},z>0))") //
        < vertices(spherical + ")"));

    String revolution = "RevolutionPlot3D(Sqrt(t),{t,0,4},PlotPoints->12";
    assertTrue(vertices(revolution + ",RegionFunction->Function({x,y,z,t,th,r},x>0))") //
        < vertices(revolution + ")"));

    String contour3D = "ContourPlot3D(x^2+y^2+z^2==1,{x,-2,2},{y,-2,2},{z,-2,2},PlotPoints->12";
    assertTrue(polygonPoints(contour3D + ",RegionFunction->Function({x,y,z,f},z>0))") //
        < polygonPoints(contour3D + ")"));
  }

  /** A space curve is broken where the region ends, rather than jumped across. */
  @Test
  public void aSpaceCurveIsCutWhereTheRegionEnds() {
    String base = "ParametricPlot3D({Cos(t),Sin(t),t},{t,0,6},PlotPoints->30";
    assertEquals(30, linePoints(base + ")"));
    assertTrue(linePoints(base + ",RegionFunction->Function({x,y,z,u},z<3))") < 20,
        "only the part below z == 3 is drawn");
  }

  @Test
  public void theThreeDimensionalDataPlotsTakeTheSameRegion() {
    String surface = "ListPlot3D(Table(i*j,{i,1,8},{j,1,8})";
    assertEquals(64, vertices(surface + ")"));
    assertEquals(32, vertices(surface + ",RegionFunction->Function({x,y,z},x>4))"));

    String points = "ListPointPlot3D(Flatten(Table({i,j,i*j},{i,1,5},{j,1,5}),1)";
    assertEquals(25, vertices(points + ")"));
    assertEquals(15, vertices(points + ",RegionFunction->Function({x,y,z},x>2))"));

    String polylines = "ListLinePlot3D(Table(i*j,{i,1,5},{j,1,5})";
    assertEquals(25, linePoints(polylines + ")"));
    assertEquals(15, linePoints(polylines + ",RegionFunction->Function({x,y,z},y>2))"));

    // the markers of one function are a single point primitive
    String discrete = "DiscretePlot3D(i+j,{i,1,4},{j,1,4}";
    assertEquals(16, count("Length(First(Cases(" + discrete + "),Point(p_):>p,Infinity)))"));
    assertEquals(8, count("Length(First(Cases(" + discrete
        + ",RegionFunction->Function({x,y,z},x>2)),Point(p_):>p,Infinity)))"));
  }

  // -----------------------------------------------------------------------------------------
  // Corner cases
  // -----------------------------------------------------------------------------------------

  /** The value of an expression that evaluates to one real number. */
  private static double number(String expression) {
    IExpr result = evaluator.eval(expression);
    double value = result.evalfNaN();
    assertTrue(Double.isFinite(value), expression + " is not a number: " + result);
    return value;
  }

  /**
   * The edge of a region is not quantised to the sampling grid.
   *
   * <p>
   * Masking a grid can only drop whole cells, which leaves a smooth region drawn as a staircase
   * with one step per sample. The cells the boundary crosses are cut along it instead, so the
   * drawing reaches the region's own edge rather than stopping at the last cell wholly inside it.
   * Both numbers below would be a whole cell out - and here that is a twentieth of the picture - if
   * the cells were being dropped rather than cut.
   */
  @Test
  public void theEdgeOfARegionIsNotQuantisedToTheSamplingGrid() {
    // an annulus with radii Sqrt(2) and 3, sampled every 0.3
    String annulus = "ContourPlot(x^2-y^2,{x,-3,3},{y,-3,3},PlotPoints->20,"
        + "RegionFunction->Function({x,y,z},2<x^2+y^2<9))";
    String corners = "Norm/@Flatten(Cases(Normal(" + annulus + "),Polygon(l_):>l,Infinity),1)";
    assertEquals(Math.sqrt(2.0), number("Min(" + corners + ")"), 0.02,
        "the shading reaches the inner edge of the annulus");
    assertEquals(3.0, number("Max(" + corners + ")"), 0.02, "and stops at the outer one");

    // the same for a surface, where nothing else can put a vertex between two samples
    String disc = "Plot3D(x+y,{x,-3,3},{y,-3,3},PlotPoints->21,"
        + "RegionFunction->Function({x,y,z},x^2+y^2<4))";
    String vertices = "Cases(" + disc + ",GraphicsComplex(vv_,__):>vv,Infinity)[[1]]";
    assertEquals(2.0, number("Max(Norm/@(Most/@" + vertices + "))"), 0.02,
        "the surface reaches the edge of the disc");
    assertTrue(
        number("Count(" + vertices
            + ",{q_,_,_}/;Min(Abs(Mod(q+3,0.3)),Abs(Mod(q+3,0.3)-0.3))>0.01)") > 0,
        "some vertices lie between two samples, which is where the region ends");
  }

  /**
   * A raster cannot be cut, so the cells the boundary crosses are drawn as polygons over it.
   *
   * <p>
   * A plot without a region draws none of them: every cell is a whole cell, and the raster paints
   * all of them.
   */
  @Test
  public void aDensityRasterGrowsPolygonsAlongTheRegionEdge() {
    String base = "DensityPlot(Sin(x)*Cos(y),{x,-3,3},{y,-3,3},PlotPoints->20";
    assertEquals(0, count("Length(Cases(" + base + "),_Polygon,Infinity))"));
    assertTrue(
        count("Length(Cases(" + base
            + ",RegionFunction->Function({x,y},x^2+y^2<6)),_Polygon,Infinity))") > 0,
        "the cells the edge runs through are drawn cut to it");
  }

  /**
   * A predicate may name fewer parameters than the plot supplies.
   *
   * <p>
   * This is what the whole design rests on: every family hands over the tuple documents for it, and
   * {@code Function} discards the arguments it did not declare. If that ever stopped being true,
   * every predicate written the short way would silently reject every point.
   */
  @Test
  public void aPredicateMayIgnoreTheArgumentsItDoesNotName() {
    String base = "ContourPlot(x*y,{x,0,3},{y,0,3},PlotPoints->10";
    int byThree = polygonPoints(base + ",RegionFunction->Function({x,y,z},x>1))");
    int byTwo = polygonPoints(base + ",RegionFunction->Function({x,y},x>1))");
    assertEquals(byThree, byTwo, "the third argument is simply not looked at");
    assertEquals(byThree, polygonPoints(base + ",RegionFunction->(#1>1&))"),
        "a slot function ignores the arguments its body does not mention");
  }

  /** A region that keeps nothing draws nothing, and does not fail. */
  @Test
  public void aRegionThatKeepsNothingIsNotAnError() {
    String[] plots = { //
        "Plot(Sin(x),{x,0,6},RegionFunction->Function({x,y},y>1000))",
        "PolarPlot(1+Cos(t),{t,0,6.28},RegionFunction->Function({x,y,th,r},r>1000))",
        "ParametricPlot({Cos(t),Sin(t)},{t,0,6.3},RegionFunction->Function({x,y,t},y>1000))",
        "ContourPlot(x*y,{x,0,3},{y,0,3},PlotPoints->6,"
            + "RegionFunction->Function({x,y,z},x>1000))",
        "DensityPlot(x*y,{x,0,3},{y,0,3},PlotPoints->6,"
            + "RegionFunction->Function({x,y,z},x>1000))",
        "ListContourPlot(Table(x*y,{x,1,6},{y,1,6}),RegionFunction->Function({x,y,z},x>1000))",
        "ListDensityPlot(Table(x*y,{x,1,6},{y,1,6}),RegionFunction->Function({x,y,z},x>1000))",
        "Plot3D(x+y,{x,0,1},{y,0,1},PlotPoints->6,RegionFunction->Function({x,y,z},x>1000))",
        "ListPlot3D(Table(i*j,{i,1,4},{j,1,4}),RegionFunction->Function({x,y,z},x>1000))",
        "ListLinePlot3D(Table(i*j,{i,1,4},{j,1,4}),RegionFunction->Function({x,y,z},x>1000))",
        "ComplexPlot(z,{z,-1-I,1+I},PlotPoints->8,RegionFunction->Function({z,f},Abs(z)>1000))",
        "ComplexPlot3D(z,{z,-1-I,1+I},PlotPoints->8,"
            + "RegionFunction->Function({z,f},Abs(z)>1000))"};
    for (String plot : plots) {
      IExpr result = evaluator.eval(plot);
      assertTrue(result.isPresent(), plot + " threw instead of drawing nothing");
    }
  }

  /** A predicate that does not answer with a boolean leaves the point out rather than failing. */
  @Test
  public void aPredicateThatDoesNotDecideIsNotAnError() {
    assertTrue(evaluator.eval("Head(Plot(Sin(x),{x,0,6},RegionFunction->Function({x,y},foo)))")
        .toString().equals("Graphics"));
    assertTrue(evaluator.eval("Head(Plot(Sin(x),{x,0,6},RegionFunction->Function({x,y},1/0>0)))") //
        .toString().equals("Graphics"));
  }

  /**
   * A grid cell with a corner that has no value is left out entirely.
   *
   * <p>
   * {@code NaN >= level} is false, so an undefined corner used to be classified as lying below the
   * level; the cell was then shaded up to that corner and the interpolation across the undefined
   * edge produced polygon vertices that were not numbers at all. That is the machinery a region
   * hole travels through, so it has to be right whether or not a region was asked for.
   */
  @Test
  public void anUndefinedCornerDoesNotProduceCoordinatesThatAreNotNumbers() {
    for (String plot : new String[] { //
        "ContourPlot(Sqrt(x*y),{x,-1,1},{y,-1,1},PlotPoints->6)",
        "ContourPlot(Log(x*y),{x,-1,1},{y,-1,1},PlotPoints->6)"}) {
      IExpr result = evaluator.eval(plot);
      assertTrue(!result.toString().contains("NaN"), plot + " drew a point that is not a number");
    }
  }
}
