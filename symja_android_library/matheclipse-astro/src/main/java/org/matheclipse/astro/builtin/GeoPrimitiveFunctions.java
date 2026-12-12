package org.matheclipse.astro.builtin;

import java.util.List;
import org.matheclipse.astro.project.GridProjection;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.GeodesicFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.GeoPositionExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The geographic primitives of <code>GeoGraphics</code> - <code>GeoPath</code>,
 * <code>GeoPolygon</code>, <code>GeoCircle</code>, <code>GeoDisk</code>, <code>GeoMarker</code>
 * and <code>GeoStyling</code> - and the functions <code>GeoGridPosition</code>,
 * <code>GeoHistogram</code> and <code>GeoRegionValuePlot</code>.
 *
 * <p>
 * Outside <code>GeoGraphics</code> the primitives are inert. Inside it {@link #expand(IExpr)}
 * turns them into <code>Line</code>, <code>Polygon</code> and <code>Point</code> over
 * <code>GeoPosition</code> points, which <code>GeoGraphics</code> projects: paths and edges follow
 * the geodesics of the GRS80 ellipsoid, circles are the points at a geodesic distance.
 */
public class GeoPrimitiveFunctions {

  private static class Initializer {

    private static void init() {
      S.GeoGridPosition.setEvaluator(new GeoGridPosition());
      S.GeoHistogram.setEvaluator(new GeoHistogram());
      S.GeoRegionValuePlot.setEvaluator(new GeoRegionValuePlot());
      GeodesicFunctions.setGridPositionInverse(GeoPrimitiveFunctions::inverse);
    }
  }

  /** The longest geodesic step of a drawn path in meters. */
  private static final double STEP = 100000.0;

  /** The number of points of a drawn circle. */
  private static final int CIRCLE_POINTS = 72;

  /**
   * The primitives of <code>expr</code> with every geographic primitive replaced by plain
   * primitives over <code>GeoPosition</code> points.
   */
  static IExpr expand(IExpr expr) {
    return expr.replaceAll(x -> expandPrimitive(x)).orElse(expr);
  }

  @AllowNIL
  private static IExpr expandPrimitive(IExpr x) {
    if (x instanceof GeoPositionExpr || !x.isAST() || x.argSize() == 0) {
      return F.NIL;
    }
    if (x.isAST(S.GeoPath)) {
      List<double[]> positions = GeodesicFunctions.positions(x.first());
      return positions == null || positions.size() < 2 ? F.NIL
          : F.Line(geoPoints(GeodesicFunctions.densify(positions, false, STEP)));
    }
    if (x.isAST(S.GeoPolygon)) {
      List<double[]> positions = GeodesicFunctions.positions(x.first());
      return positions == null || positions.size() < 3 ? F.NIL
          : F.Polygon(geoPoints(GeodesicFunctions.densify(positions, true, STEP)));
    }
    if (x.isAST(S.GeoCircle) || x.isAST(S.GeoDisk)) {
      double[] center = GeodesicFunctions.latitudeLongitude(x.first());
      double radius = x.argSize() >= 2 ? GeodesicFunctions.meters(x.second(), EvalEngine.get())
          : Double.NaN;
      if (center == null || !(radius > 0.0)) {
        return F.NIL;
      }
      IAST ring = geoPoints(GeodesicFunctions.circle(center, radius, CIRCLE_POINTS));
      return x.isAST(S.GeoCircle) ? F.Line(ring) : F.Polygon(ring);
    }
    if (x.isAST(S.GeoMarker)) {
      double[] position = GeodesicFunctions.latitudeLongitude(x.first());
      if (position == null) {
        return F.NIL;
      }
      return F.List(F.RGBColor(0.8, 0.15, 0.15), F.unaryAST1(S.PointSize, F.num(0.02)),
          F.Point(GeoPositionExpr.newInstance(position[0], position[1])));
    }
    if (x.isAST(S.GeoStyling)) {
      // named map styles have no meaning for the plain map; the other arguments are directives
      IASTAppendable directive = F.ast(S.Directive);
      for (IExpr arg : (IAST) x) {
        if (!arg.isString()) {
          directive.append(arg);
        }
      }
      return directive.argSize() == 0 ? F.CEmptyList : directive;
    }
    return F.NIL;
  }

  /** Positions as a list of <code>GeoPosition</code> points. */
  private static IAST geoPoints(List<double[]> positions) {
    IASTAppendable points = F.ListAlloc(positions.size());
    for (double[] p : positions) {
      points.append(GeoPositionExpr.newInstance(p[0], p[1]));
    }
    return points;
  }

  /**
   * <code>GeoGridPosition(pos, proj)</code> - the coordinates <code>{x, y}</code> of a
   * <code>GeoPosition</code> in the map projection <code>proj</code>, as
   * <code>GeoGridPosition({x, y}, proj)</code>; <code>GeoGridPosition(grid, proj)</code> converts
   * the coordinates of another projection. See {@link GridProjection} for the projections and
   * their units.
   */
  private static class GeoGridPosition extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST2() || !ast.arg2().isString()) {
        return F.NIL;
      }
      GridProjection projection = GridProjection.of(ast.arg2().toString());
      if (projection == null) {
        return F.NIL;
      }
      double[] latLon;
      if (ast.arg1().isAST(S.GeoGridPosition, 3)) {
        latLon = inverse((IAST) ast.arg1());
      } else if (ast.arg1() instanceof GeoPositionExpr || ast.arg1().isAST(S.GeoPosition, 2)) {
        latLon = GeodesicFunctions.latitudeLongitude(ast.arg1());
      } else {
        return F.NIL;
      }
      if (latLon == null) {
        return F.NIL;
      }
      double[] xy = projection.forward(latLon[0], latLon[1]);
      if (xy == null) {
        return F.NIL;
      }
      return F.binaryAST2(S.GeoGridPosition, F.List(F.num(xy[0]), F.num(xy[1])), ast.arg2());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>{latitude, longitude}</code> in degrees of <code>GeoGridPosition({x, y}, proj)</code>,
   * or <code>null</code>.
   */
  static double[] inverse(IAST gridPosition) {
    if (!gridPosition.isAST(S.GeoGridPosition, 3) || !gridPosition.arg2().isString()) {
      return null;
    }
    GridProjection projection = GridProjection.of(gridPosition.arg2().toString());
    double[] xy = gridPosition.arg1().isList2() ? gridPosition.arg1().toDoubleVector() : null;
    if (projection == null || xy == null) {
      return null;
    }
    double[] latLon = projection.inverse(xy[0], xy[1]);
    return latLon == null || Double.isNaN(latLon[0]) || Double.isNaN(latLon[1]) ? null : latLon;
  }

  /** A color from light to dark for <code>t</code> in <code>0 ... 1</code>. */
  private static IExpr color(double t) {
    t = Math.max(0.0, Math.min(1.0, t));
    return F.RGBColor(0.98 - 0.74 * t, 0.92 - 0.52 * t, 0.65 + 0.1 * t);
  }

  /** The colors of {@link #color(double)} as a pure function, for a legend. */
  private static IExpr colorFunction() {
    return F.Function(F.RGBColor(F.Plus(F.num(0.98), F.Times(F.num(-0.74), F.Slot1)),
        F.Plus(F.num(0.92), F.Times(F.num(-0.52), F.Slot1)),
        F.Plus(F.num(0.65), F.Times(F.num(0.1), F.Slot1))));
  }

  /** The step of <code>1, 2 or 5</code> times a power of ten next to <code>raw</code>. */
  private static double niceStep(double raw) {
    double power = Math.pow(10.0, Math.floor(Math.log10(raw)));
    double m = raw / power;
    return (m < 1.5 ? 1.0 : m < 3.5 ? 2.0 : m < 7.5 ? 5.0 : 10.0) * power;
  }

  /**
   * <code>GeoHistogram(positions)</code>, <code>GeoHistogram(positions, w)</code> - a map of the
   * number of positions in cells of <code>w</code> degrees of latitude and longitude (by default
   * about the extent of the positions over the square root of their number), darker for more.
   */
  private static class GeoHistogram extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      List<double[]> positions = GeodesicFunctions.positions(ast.arg1());
      if (positions == null || !ast.arg1().isList()) {
        return F.NIL;
      }
      double[] bounds = {90.0, -90.0, 180.0, -180.0};
      for (double[] p : positions) {
        bounds[0] = Math.min(bounds[0], p[0]);
        bounds[1] = Math.max(bounds[1], p[0]);
        bounds[2] = Math.min(bounds[2], p[1]);
        bounds[3] = Math.max(bounds[3], p[1]);
      }
      double width;
      if (ast.argSize() >= 2) {
        width = ast.arg2().evalfNaN();
        if (!(width > 0.0)) {
          return F.NIL;
        }
      } else {
        double extent = Math.max(bounds[1] - bounds[0], bounds[3] - bounds[2]);
        width = niceStep(Math.max(0.1, extent / Math.max(1.0, Math.sqrt(positions.size()))));
      }
      java.util.Map<Long, Integer> counts = new java.util.TreeMap<Long, Integer>();
      int max = 0;
      for (double[] p : positions) {
        long row = (long) Math.floor(p[0] / width);
        long column = (long) Math.floor(p[1] / width);
        long key = (row + 100000L) * 1000000L + (column + 100000L);
        int count = counts.merge(key, 1, Integer::sum);
        max = Math.max(max, count);
      }
      IASTAppendable cells = F.ListAlloc(counts.size());
      for (java.util.Map.Entry<Long, Integer> entry : counts.entrySet()) {
        engine.checkTimeLimit();
        double south = (entry.getKey() / 1000000L - 100000L) * width;
        double west = (entry.getKey() % 1000000L - 100000L) * width;
        IAST corners = F.List(F.List(F.num(south), F.num(west)),
            F.List(F.num(south), F.num(west + width)),
            F.List(F.num(south + width), F.num(west + width)),
            F.List(F.num(south + width), F.num(west)));
        cells.append(F.List(F.unaryAST1(S.FaceForm, color((double) entry.getValue() / max)),
            F.unaryAST1(S.GeoPolygon, corners)));
      }
      return engine.evaluate(F.unaryAST1(S.GeoGraphics,
          F.List(F.unaryAST1(S.EdgeForm, F.GrayLevel(F.num(0.5))), cells)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>GeoRegionValuePlot({region1 -&gt; v1, ...})</code> - a map of the regions
   * (<code>GeoPolygon</code>, <code>GeoDisk</code>, positions) colored by their values, darker for
   * larger values, with a bar legend of the values.
   */
  private static class GeoRegionValuePlot extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr rules = ast.arg1();
      if (rules.isAssociation()) {
        rules = engine.evaluate(F.Normal(rules));
      }
      if (!rules.isList() || rules.argSize() == 0
          || !((IAST) rules).forAll(r -> r.isRuleAST() && r.second().isReal())) {
        return F.NIL;
      }
      double lo = Double.POSITIVE_INFINITY;
      double hi = Double.NEGATIVE_INFINITY;
      for (IExpr rule : (IAST) rules) {
        double v = rule.second().evalf();
        lo = Math.min(lo, v);
        hi = Math.max(hi, v);
      }
      IASTAppendable regions = F.ListAlloc(rules.argSize());
      for (IExpr rule : (IAST) rules) {
        double t = hi > lo ? (rule.second().evalf() - lo) / (hi - lo) : 0.5;
        IExpr region = rule.first();
        if (region instanceof GeoPositionExpr) {
          region = F.Point(region);
        }
        regions.append(F.List(F.unaryAST1(S.FaceForm, color(t)), color(t), region));
      }
      IExpr map = engine.evaluate(F.unaryAST1(S.GeoGraphics, regions));
      return F.binaryAST2(S.Legended, map,
          F.unaryAST1(S.BarLegend, F.List(colorFunction(), F.List(F.num(lo), F.num(hi)))));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private GeoPrimitiveFunctions() {}
}
