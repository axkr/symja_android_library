package org.matheclipse.astro.builtin;

import java.util.ArrayList;
import java.util.List;
import org.hipparchus.util.FastMath;
import org.matheclipse.astro.convert.AstroConvert;
import org.matheclipse.astro.geo.WorldOutline;
import org.matheclipse.astro.project.MapProjection;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.GeoPositionExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>GeoGraphics</code> - a map.
 *
 * <p>
 * This is the counterpart of {@link AstroGraphicsFunctions} and works the same way: project, scale,
 * and emit plain 2D primitives inside an ordinary <code>Graphics</code> for the existing SVG pipeline
 * to render. The projections are shared, since the Earth and the celestial sphere are the same
 * geometry - the difference is only what is drawn on them, and that a map is not mirrored.
 *
 * <p>
 * It is also what finally makes the tier 3 geographic primitives drawable:
 * <code>DayNightTerminator</code>, <code>DayHemisphere</code> and <code>NightHemisphere</code>
 * return <code>Line</code> and <code>Polygon</code> over <code>GeoPosition</code> points, and
 * nothing in the renderer understands a <code>GeoPosition</code>. This does, replacing each with
 * chart coordinates.
 */
public class GeoGraphicsFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.GeoGraphics.setEvaluator(new GeoGraphics());
    }
  }

  /** Everything one map needs, resolved from the options once. */
  private static final class Chart {
    MapProjection projection;
    double centerLongitude;
    double centerLatitude;

    /** Angular radius of the view, in degrees. */
    double range;

    /**
     * The shown area <code>{latmin, latmax, lonmin, lonmax}</code> in degrees, or
     * <code>null</code> for everything within {@link #range} of the centre.
     */
    double[] box;

    /**
     * The projected rectangle <code>{minX, maxX, minY, maxY}</code> of {@link #box} which drawn
     * lines and polygons are cut to, or <code>null</code>.
     */
    double[] clip;

    /** Project a geographic position, or <code>null</code> if it is not visible. */
    double[] map(double longitude, double latitude) {
      return projection.project(FastMath.toRadians(longitude), FastMath.toRadians(latitude));
    }

    /** Angular distance from the centre of the map, in degrees. */
    double distance(double longitude, double latitude) {
      double lon1 = FastMath.toRadians(centerLongitude);
      double lat1 = FastMath.toRadians(centerLatitude);
      double lon2 = FastMath.toRadians(longitude);
      double lat2 = FastMath.toRadians(latitude);
      double cos = FastMath.sin(lat1) * FastMath.sin(lat2)
          + FastMath.cos(lat1) * FastMath.cos(lat2) * FastMath.cos(lon2 - lon1);
      return FastMath.toDegrees(FastMath.acos(FastMath.max(-1.0, FastMath.min(1.0, cos))));
    }
  }

  private static final class GeoGraphics extends AbstractFunctionOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      Chart chart = new Chart();
      IExpr shown = argSize >= 1 ? GeoPrimitiveFunctions.expand(ast.arg1()) : null;
      chart.box = resolveBox(options[4]);
      if (chart.box == null && options[1] == S.Automatic && options[4] == S.Automatic
          && shown != null) {
        chart.box = automaticBox(shown);
      }

      String defaultProjection;
      if (chart.box != null) {
        chart.centerLatitude = (chart.box[0] + chart.box[1]) / 2.0;
        chart.centerLongitude = (chart.box[2] + chart.box[3]) / 2.0;
        // the area is cut out of the projected map, see #clip
        chart.range = 180.0;
        defaultProjection = "Mercator";
      } else {
        double[] center = resolveCenter(options[1], engine);
        if (center == null) {
          return Errors.printMessage(S.GeoGraphics, "astrocenter", F.List(S.GeoCenter, options[1]),
              engine);
        }
        chart.centerLongitude = center[0];
        chart.centerLatitude = center[1];

        Double range = resolveRange(options[4], engine);
        if (range == null) {
          return Errors.printMessage(S.GeoGraphics, "astrorange", F.List(S.GeoRange, options[4]),
              engine);
        }
        chart.range = range.doubleValue();
        defaultProjection = chart.range >= 180.0 - 1.0e-9 ? "Equirectangular" : "Orthographic";
      }

      String projectionName = AstroConvert.optionString(options[3], defaultProjection);
      chart.projection = MapProjection.of(projectionName,
          FastMath.toRadians(chart.centerLongitude), FastMath.toRadians(chart.centerLatitude));
      if (chart.projection == null) {
        return Errors.printMessage(S.GeoGraphics, "astroproj",
            F.List(F.stringx(projectionName), ast), engine);
      }

      if (chart.box != null) {
        chart.clip = boxBounds(chart);
      }
      IASTAppendable primitives = F.ListAlloc(8);
      appendLand(primitives, chart, options[0]);
      appendGridLines(primitives, chart, options[2]);
      if (shown != null) {
        primitives.append(projectPrimitives(shown, chart));
      }
      return buildGraphics(primitives, chart, options[4]);
    }

    // ------------------------------------------------------------ options

    /** A <code>GeoPosition</code> or a <code>{latitude, longitude}</code> pair. */
    private double[] resolveCenter(IExpr center, EvalEngine engine) {
      if (center == null || center == S.Automatic) {
        return new double[] {0.0, 0.0};
      }
      if (center instanceof GeoPositionExpr) {
        GeoPositionExpr geo = (GeoPositionExpr) center;
        return new double[] {geo.longitude(), geo.latitude()};
      }
      if (center.isList() && ((IAST) center).argSize() == 2) {
        double[] vector = center.toDoubleVector();
        if (vector != null) {
          // a geographic pair is written latitude first, as GeoPosition does
          return new double[] {vector[1], vector[0]};
        }
      }
      return null;
    }

    /**
     * The area of <code>GeoRange -&gt; {{latmin, latmax}, {lonmin, lonmax}}</code>, or
     * <code>null</code> for any other range.
     */
    private static double[] resolveBox(IExpr range) {
      if (range == null || !range.isList2() || !range.first().isList2()
          || !range.second().isList2()) {
        return null;
      }
      double[] latitudes = range.first().toDoubleVector();
      double[] longitudes = range.second().toDoubleVector();
      if (latitudes == null || longitudes == null || !(latitudes[0] < latitudes[1])
          || !(longitudes[0] < longitudes[1]) || latitudes[0] < -90.0 || latitudes[1] > 90.0) {
        return null;
      }
      return new double[] {latitudes[0], latitudes[1], longitudes[0], longitudes[1]};
    }

    /**
     * The area that shows the positions of the primitives: their bounds widened by a tenth about
     * their middle, at least a degree across. <code>null</code> if there are no positions or the
     * area is so large that the whole world is shown.
     */
    private static double[] automaticBox(IExpr shown) {
      double[] bounds = {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
          Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
      collectBounds(shown, bounds);
      if (bounds[0] > bounds[1]) {
        return null;
      }
      double latitude = (bounds[0] + bounds[1]) / 2.0;
      double longitude = (bounds[2] + bounds[3]) / 2.0;
      double latitudeHalf = FastMath.max(0.5, 1.1 * (bounds[1] - bounds[0]) / 2.0);
      double longitudeHalf = FastMath.max(0.5, 1.1 * (bounds[3] - bounds[2]) / 2.0);
      if (bounds[1] - bounds[0] < 1.0e-9 && bounds[3] - bounds[2] < 1.0e-9) {
        latitudeHalf = 0.5;
        longitudeHalf = 0.5;
      } else if (bounds[1] - bounds[0] < 1.0e-9) {
        latitudeHalf = longitudeHalf / 2.0;
      } else if (bounds[3] - bounds[2] < 1.0e-9) {
        longitudeHalf = latitudeHalf / 2.0;
      }
      if (FastMath.abs(latitude) + latitudeHalf > 80.0 || longitudeHalf > 120.0) {
        return null;
      }
      return new double[] {latitude - latitudeHalf, latitude + latitudeHalf,
          longitude - longitudeHalf, longitude + longitudeHalf};
    }

    /** Widen <code>{latmin, latmax, lonmin, lonmax}</code> to every position in a tree. */
    private static void collectBounds(IExpr expr, double[] bounds) {
      if (expr instanceof GeoPositionExpr) {
        GeoPositionExpr geo = (GeoPositionExpr) expr;
        bounds[0] = FastMath.min(bounds[0], geo.latitude());
        bounds[1] = FastMath.max(bounds[1], geo.latitude());
        bounds[2] = FastMath.min(bounds[2], geo.longitude());
        bounds[3] = FastMath.max(bounds[3], geo.longitude());
      } else if (expr.isAST()) {
        for (IExpr arg : (IAST) expr) {
          collectBounds(arg, bounds);
        }
      }
    }

    private Double resolveRange(IExpr range, EvalEngine engine) {
      if (range == null || range == S.Automatic || range == S.All) {
        return Double.valueOf(180.0);
      }
      Double radians = AstroConvert.toRadians(range, engine);
      if (radians == null) {
        return null;
      }
      double degrees = FastMath.toDegrees(radians.doubleValue());
      if (degrees <= 0.0 || degrees > 180.0) {
        return null;
      }
      return Double.valueOf(degrees);
    }

    // --------------------------------------------------------- primitives

    /** The landmass basemap. */
    private void appendLand(IASTAppendable primitives, Chart chart, IExpr background) {
      if (background == S.None) {
        return;
      }
      IExpr fill = background == null || background == S.Automatic
          ? F.GrayLevel(0.85) : background;
      IASTAppendable group = F.ListAlloc(4);
      group.append(fill);
      for (double[][] ring : WorldOutline.get().land()) {
        appendRingRuns(group, S.Polygon, projectRing(ring, chart), 3, chart);
      }
      primitives.append(group);
    }

    /** Meridians and parallels. */
    private void appendGridLines(IASTAppendable primitives, Chart chart, IExpr gridLines) {
      if (gridLines == S.None || gridLines == null) {
        return;
      }
      IASTAppendable group = F.ListAlloc(16);
      group.append(F.GrayLevel(0.6));
      group.append(F.Thickness(0.0010));
      for (double lon = -180.0; lon <= 180.0 + 1.0e-9; lon += 30.0) {
        IASTAppendable line = F.ListAlloc(91);
        for (double lat = -90.0; lat <= 90.0; lat += 2.0) {
          appendVisible(line, chart, lon, lat);
        }
        appendRingRuns(group, S.Line, line, 2, chart);
      }
      for (double lat = -60.0; lat <= 60.0 + 1.0e-9; lat += 30.0) {
        IASTAppendable line = F.ListAlloc(181);
        for (double lon = -180.0; lon <= 180.0; lon += 2.0) {
          appendVisible(line, chart, lon, lat);
        }
        appendRingRuns(group, S.Line, line, 2, chart);
      }
      primitives.append(group);
    }

    /**
     * Replace every <code>GeoPosition</code> in a primitive tree with chart coordinates, leaving
     * heads, styles and everything else alone.
     */
    private IExpr projectPrimitives(IExpr expr, Chart chart) {
      if (expr instanceof GeoPositionExpr) {
        GeoPositionExpr geo = (GeoPositionExpr) expr;
        if (chart.distance(geo.longitude(), geo.latitude()) > chart.range) {
          return F.List();
        }
        double[] xy = chart.map(geo.longitude(), geo.latitude());
        return xy == null ? F.List() : F.List(F.num(xy[0]), F.num(xy[1]));
      }
      if (!expr.isAST()) {
        return expr;
      }
      IAST list = (IAST) expr;
      // A Line or Polygon over geographic points has to be split where it crosses the
      // antimeridian, or the projected shape is joined straight across the map instead of
      // wrapping round the edge. Handled here rather than point by point because the split
      // produces several primitives from one.
      if ((list.isAST(S.Polygon, 2) || list.isAST(S.Line, 2)) && isGeoRing(list.arg1())) {
        return splitGeoRing(list.head(), (IAST) list.arg1(), chart);
      }
      IASTAppendable result = F.ast(list.head(), list.argSize());
      for (int i = 1; i < list.size(); i++) {
        result.append(projectPrimitives(list.get(i), chart));
      }
      return result;
    }

    // ------------------------------------------------------------ output

    private IExpr buildGraphics(IAST primitives, Chart chart, IExpr rangeOption) {
      double[] bounds;
      IExpr range;
      if (chart.box != null) {
        bounds = chart.clip;
        range = F.List(F.List(F.num(chart.box[0]), F.num(chart.box[1])),
            F.List(F.num(chart.box[2]), F.num(chart.box[3])));
      } else {
        bounds = projectionBounds(chart);
        double padX = (bounds[1] - bounds[0]) * 0.02;
        double padY = (bounds[3] - bounds[2]) * 0.02;
        bounds = new double[] {bounds[0] - padX, bounds[1] + padX, bounds[2] - padY,
            bounds[3] + padY};
        range = rangeOption == S.Automatic || rangeOption == null ? S.All : rangeOption;
      }
      IASTAppendable graphics = F.ast(S.Graphics, 8);
      graphics.append(primitives);
      graphics.append(F.Rule(S.PlotRange, F.List(//
          F.List(F.num(bounds[0]), F.num(bounds[1])), //
          F.List(F.num(bounds[2]), F.num(bounds[3])))));
      graphics.append(F.Rule(S.AspectRatio,
          F.num((bounds[3] - bounds[2]) / (bounds[1] - bounds[0]))));
      graphics.append(F.Rule(S.Axes, S.False));
      // the map's own options, for Options and a later GeoGraphics of the same area
      graphics.append(F.Rule(S.GeoCenter,
          GeoPositionExpr.newInstance(chart.centerLatitude, chart.centerLongitude)));
      graphics.append(F.Rule(S.GeoProjection, F.stringx(chart.projection.name())));
      graphics.append(F.Rule(S.GeoRange, range));
      return graphics;
    }

    /** The extent of the projected area of the chart. */
    private static double[] boxBounds(Chart chart) {
      double[] box = chart.box;
      double minX = Double.POSITIVE_INFINITY;
      double maxX = Double.NEGATIVE_INFINITY;
      double minY = Double.POSITIVE_INFINITY;
      double maxY = Double.NEGATIVE_INFINITY;
      int samples = 32;
      for (int i = 0; i <= samples; i++) {
        double latitude = box[0] + (box[1] - box[0]) * i / samples;
        for (int j = 0; j <= samples; j++) {
          if (i != 0 && i != samples && j != 0 && j != samples) {
            continue;
          }
          double longitude = box[2] + (box[3] - box[2]) * j / samples;
          double[] xy = chart.map(longitude, latitude);
          if (xy == null) {
            continue;
          }
          minX = FastMath.min(minX, xy[0]);
          maxX = FastMath.max(maxX, xy[0]);
          minY = FastMath.min(minY, xy[1]);
          maxY = FastMath.max(maxY, xy[1]);
        }
      }
      if (minX >= maxX || minY >= maxY) {
        return new double[] {-1.0, 1.0, -1.0, 1.0};
      }
      return new double[] {minX, maxX, minY, maxY};
    }

    /** Sample the visible sphere for the extent the projection covers. */
    private double[] projectionBounds(Chart chart) {
      double minX = Double.POSITIVE_INFINITY;
      double maxX = Double.NEGATIVE_INFINITY;
      double minY = Double.POSITIVE_INFINITY;
      double maxY = Double.NEGATIVE_INFINITY;
      for (double lon = -180.0; lon <= 180.0; lon += 2.0) {
        for (double lat = -90.0; lat <= 90.0; lat += 2.0) {
          if (chart.distance(lon, lat) > chart.range) {
            continue;
          }
          double[] xy = chart.map(lon, lat);
          if (xy == null) {
            continue;
          }
          minX = FastMath.min(minX, xy[0]);
          maxX = FastMath.max(maxX, xy[0]);
          minY = FastMath.min(minY, xy[1]);
          maxY = FastMath.max(maxY, xy[1]);
        }
      }
      if (minX > maxX || minY > maxY) {
        return new double[] {-1.0, 1.0, -1.0, 1.0};
      }
      return new double[] {minX, maxX, minY, maxY};
    }

    // ----------------------------------------------------------- helpers

    private IAST projectRing(double[][] ring, Chart chart) {
      IASTAppendable points = F.ListAlloc(ring.length);
      double previousLongitude = Double.NaN;
      double previousLatitude = Double.NaN;
      for (double[] point : ring) {
        if (crossesAntimeridian(previousLongitude, previousLatitude, point[0], point[1])) {
          points.append(F.List());
        }
        previousLongitude = point[0];
        previousLatitude = point[1];
        appendVisible(points, chart, point[0], point[1]);
      }
      return points;
    }

    /**
     * Whether two consecutive longitudes step across the antimeridian.
     *
     * <p>
     * A real edge never jumps half way round the world between two points, so a step that large can
     * only be the seam at 180 degrees, where the data wraps from one end of the range to the other.
     */
    private static boolean crossesAntimeridian(double previousLongitude, double previousLatitude,
        double longitude, double latitude) {
      if (Double.isNaN(previousLongitude) || FastMath.abs(longitude - previousLongitude) <= 180.0) {
        return false;
      }
      // A segment which touches a pole is the edge that closes a polygon along the top or bottom
      // of the map - DayHemisphere and NightHemisphere are built that way - and must be kept.
      return FastMath.abs(previousLatitude) < 90.0 && FastMath.abs(latitude) < 90.0;
    }

    /** Whether a list holds only geographic positions, i.e. is a ring this can project. */
    private static boolean isGeoRing(IExpr expr) {
      if (!expr.isList() || ((IAST) expr).argSize() < 2) {
        return false;
      }
      IAST list = (IAST) expr;
      for (int i = 1; i < list.size(); i++) {
        if (!(list.get(i) instanceof GeoPositionExpr)) {
          return false;
        }
      }
      return true;
    }

    /**
     * Project a ring of geographic positions, splitting it at the antimeridian and wherever it
     * leaves the visible area, and return the pieces under {@code head}.
     */
    private IExpr splitGeoRing(IExpr head, IAST ring, Chart chart) {
      IASTAppendable points = F.ListAlloc(ring.argSize());
      double previousLongitude = Double.NaN;
      double previousLatitude = Double.NaN;
      for (int i = 1; i < ring.size(); i++) {
        GeoPositionExpr geo = (GeoPositionExpr) ring.get(i);
        if (crossesAntimeridian(previousLongitude, previousLatitude, geo.longitude(),
            geo.latitude())) {
          points.append(F.List());
        }
        previousLongitude = geo.longitude();
        previousLatitude = geo.latitude();
        appendVisible(points, chart, geo.longitude(), geo.latitude());
      }
      IASTAppendable pieces = F.ListAlloc(4);
      appendRingRuns(pieces, head, points, head == S.Polygon ? 3 : 2, chart);
      return pieces;
    }

    /** Append a projected point, or an empty list to mark a break in the line. */
    private void appendVisible(IASTAppendable points, Chart chart, double longitude,
        double latitude) {
      if (chart.distance(longitude, latitude) > chart.range) {
        points.append(F.List());
        return;
      }
      double[] xy = chart.map(longitude, latitude);
      points.append(xy == null ? F.List() : F.List(F.num(xy[0]), F.num(xy[1])));
    }

    /**
     * Split a point list on its gap markers and append each run under {@code head}, cut to the
     * rectangle of the chart if it has one.
     *
     * @param minimumPoints 2 for a line, 3 for a polygon which needs an area to fill
     */
    private static void appendRingRuns(IASTAppendable group, IExpr head, IAST points,
        int minimumPoints, Chart chart) {
      List<double[]> run = new ArrayList<double[]>();
      for (int i = 1; i < points.size(); i++) {
        IExpr point = points.get(i);
        double[] xy = point.isList() && ((IAST) point).argSize() == 2 ? point.toDoubleVector() : null;
        // a step over half the map is the seam of the projection, not an edge
        if (xy == null || (chart.clip != null && !run.isEmpty()
            && FastMath.abs(xy[0] - run.get(run.size() - 1)[0]) > FastMath.PI)) {
          appendRun(group, head, run, minimumPoints, chart);
          run = new ArrayList<double[]>();
        }
        if (xy != null) {
          run.add(xy);
        }
      }
      appendRun(group, head, run, minimumPoints, chart);
    }

    private static void appendRun(IASTAppendable group, IExpr head, List<double[]> run,
        int minimumPoints, Chart chart) {
      if (run.size() < minimumPoints) {
        return;
      }
      if (chart.clip == null) {
        group.append(F.unaryAST1(head, points(run)));
      } else if (head == S.Polygon) {
        List<double[]> clipped = clipPolygon(run, chart.clip);
        if (clipped.size() >= 3) {
          group.append(F.unaryAST1(head, points(clipped)));
        }
      } else {
        for (List<double[]> piece : clipLine(run, chart.clip)) {
          group.append(F.unaryAST1(head, points(piece)));
        }
      }
    }

    private static IAST points(List<double[]> run) {
      IASTAppendable list = F.ListAlloc(run.size());
      for (double[] xy : run) {
        list.append(F.List(F.num(xy[0]), F.num(xy[1])));
      }
      return list;
    }

    /** Whether a point is on the inner side of an edge of the rectangle. */
    private static boolean inside(double[] p, int edge, double[] r) {
      switch (edge) {
        case 0:
          return p[0] >= r[0];
        case 1:
          return p[0] <= r[1];
        case 2:
          return p[1] >= r[2];
        default:
          return p[1] <= r[3];
      }
    }

    /** Where the segment from <code>p</code> to <code>q</code> crosses an edge line. */
    private static double[] crossing(double[] p, double[] q, int edge, double[] r) {
      if (edge < 2) {
        double x = r[edge];
        double t = (x - p[0]) / (q[0] - p[0]);
        return new double[] {x, p[1] + t * (q[1] - p[1])};
      }
      double y = r[edge];
      double t = (y - p[1]) / (q[1] - p[1]);
      return new double[] {p[0] + t * (q[0] - p[0]), y};
    }

    /**
     * The part of a polygon inside the rectangle <code>{minX, maxX, minY, maxY}</code>, cut edge by
     * edge (Sutherland and Hodgman).
     */
    private static List<double[]> clipPolygon(List<double[]> polygon, double[] r) {
      List<double[]> out = polygon;
      for (int edge = 0; edge < 4 && !out.isEmpty(); edge++) {
        List<double[]> in = out;
        out = new ArrayList<double[]>(in.size() + 4);
        double[] previous = in.get(in.size() - 1);
        for (double[] current : in) {
          boolean currentInside = inside(current, edge, r);
          boolean previousInside = inside(previous, edge, r);
          if (currentInside) {
            if (!previousInside) {
              out.add(crossing(previous, current, edge, r));
            }
            out.add(current);
          } else if (previousInside) {
            out.add(crossing(previous, current, edge, r));
          }
          previous = current;
        }
      }
      return out;
    }

    /**
     * The pieces of a line inside the rectangle <code>{minX, maxX, minY, maxY}</code>, each segment
     * cut by its parameter range (Liang and Barsky).
     */
    private static List<List<double[]>> clipLine(List<double[]> line, double[] r) {
      List<List<double[]>> pieces = new ArrayList<List<double[]>>();
      List<double[]> run = new ArrayList<double[]>();
      for (int i = 1; i < line.size(); i++) {
        double[] p = line.get(i - 1);
        double[] q = line.get(i);
        double dx = q[0] - p[0];
        double dy = q[1] - p[1];
        double t0 = 0.0;
        double t1 = 1.0;
        double[] num = {p[0] - r[0], r[1] - p[0], p[1] - r[2], r[3] - p[1]};
        double[] den = {-dx, dx, -dy, dy};
        boolean visible = true;
        for (int k = 0; k < 4 && visible; k++) {
          if (den[k] == 0.0) {
            visible = num[k] >= 0.0;
          } else {
            double t = num[k] / den[k];
            if (den[k] < 0.0) {
              t0 = FastMath.max(t0, t);
            } else {
              t1 = FastMath.min(t1, t);
            }
            visible = t0 <= t1;
          }
        }
        if (!visible) {
          if (run.size() >= 2) {
            pieces.add(run);
          }
          run = new ArrayList<double[]>();
          continue;
        }
        if (t0 > 0.0 || run.isEmpty()) {
          if (run.size() >= 2) {
            pieces.add(run);
          }
          run = new ArrayList<double[]>();
          run.add(new double[] {p[0] + t0 * dx, p[1] + t0 * dy});
        }
        run.add(new double[] {p[0] + t1 * dx, p[1] + t1 * dy});
        if (t1 < 1.0) {
          pieces.add(run);
          run = new ArrayList<double[]>();
        }
      }
      if (run.size() >= 2) {
        pieces.add(run);
      }
      return pieces;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, //
          new IBuiltInSymbol[] {S.GeoBackground, S.GeoCenter, S.GeoGridLines, S.GeoProjection,
              S.GeoRange}, //
          new IExpr[] {S.Automatic, S.Automatic, S.Automatic, S.Automatic, S.Automatic});
    }

    @Override
    public int status() {
      // only a landmass basemap: no coastline detail, political borders or tile imagery
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private GeoGraphicsFunctions() {}
}
