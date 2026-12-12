package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.GeoPositionExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.numerics.geodesy.GeodesicSolver;
import org.matheclipse.core.numerics.geodesy.ReferenceEllipsoid;

/**
 * Positions on the Earth and the geodesics between them: <code>Latitude</code>,
 * <code>Longitude</code>, <code>LatitudeLongitude</code>, <code>GeoAntipode</code>,
 * <code>GeoBounds</code>, <code>GeoDirection</code>, <code>GeoDestination</code>,
 * <code>GeoDistance</code>, <code>GeoLength</code> and <code>GeoNearest</code>. The geodesics are
 * those of the GRS80 ellipsoid; distances are given in miles.
 *
 * <p>
 * The public helpers are shared with the module that draws maps, so that a drawn
 * <code>GeoPath</code> or <code>GeoDisk</code> is the same curve these functions measure.
 */
public class GeodesicFunctions {

  private static class Initializer {

    private static void init() {
      S.Latitude.setEvaluator(new Latitude());
      S.Longitude.setEvaluator(new Longitude());
      S.LatitudeLongitude.setEvaluator(new LatitudeLongitude());
      S.GeoAntipode.setEvaluator(new GeoAntipode());
      S.GeoBounds.setEvaluator(new GeoBounds());
      S.GeoDirection.setEvaluator(new GeoDirection());
      S.GeoDestination.setEvaluator(new GeoDestination());
      S.GeoDistance.setEvaluator(new GeoDistance());
      S.GeoLength.setEvaluator(new GeoLength());
      S.GeoNearest.setEvaluator(new GeoNearest());
    }
  }

  /** The ellipsoid of the geodesics. */
  private static final ReferenceEllipsoid ELLIPSOID = ReferenceEllipsoid.GRS80;

  /** The meters of an international mile. */
  public static final double METERS_PER_MILE = 1609.344;

  /**
   * <code>{latitude, longitude}</code> in degrees of a <code>GeoPosition</code> or of a list
   * <code>{latitude, longitude}</code> of numbers.
   *
   * @return <code>null</code> if <code>expr</code> is no position
   */
  public static double[] latitudeLongitude(IExpr expr) {
    if (expr instanceof GeoPositionExpr) {
      GeoPositionExpr position = (GeoPositionExpr) expr;
      return new double[] {position.latitude(), position.longitude()};
    }
    if (expr.isAST(S.GeoPosition, 2)) {
      return latitudeLongitude(expr.first());
    }
    if ((expr.isList2() || expr.isList3()) && expr.first().isReal() && expr.second().isReal()) {
      double latitude = expr.first().evalf();
      double longitude = expr.second().evalf();
      return Math.abs(latitude) <= 90.0 ? new double[] {latitude, longitude} : null;
    }
    return null;
  }

  /**
   * The items of a list of positions, or of <code>GeoPosition({pos1, pos2, ...})</code>.
   *
   * @return <code>null</code> if <code>expr</code> is no such list
   */
  private static IAST positionList(IExpr expr) {
    if (expr.isAST(S.GeoPosition, 2)) {
      expr = expr.first();
    }
    if (!expr.isList() || expr.argSize() == 0 || latitudeLongitude(expr) != null) {
      return null;
    }
    return ((IAST) expr).forAll(x -> latitudeLongitude(x) != null) ? (IAST) expr : null;
  }

  /**
   * The positions of a list of positions, of a <code>GeoPath</code>, a <code>GeoPolygon</code> or a
   * single position.
   *
   * @return <code>null</code> if <code>expr</code> has none
   */
  public static List<double[]> positions(IExpr expr) {
    if (expr.isAST(S.GeoPath) || expr.isAST(S.GeoPolygon)) {
      return expr.argSize() >= 1 ? positions(expr.first()) : null;
    }
    List<double[]> result = new ArrayList<double[]>();
    double[] single = latitudeLongitude(expr);
    if (single != null) {
      result.add(single);
      return result;
    }
    IAST list = positionList(expr);
    if (list == null) {
      return null;
    }
    for (IExpr item : list) {
      result.add(latitudeLongitude(item));
    }
    return result;
  }

  /** The geodesic distance in meters between two positions. */
  public static double distance(double[] from, double[] to) {
    if (from[0] == to[0] && from[1] == to[1]) {
      return 0.0;
    }
    return GeodesicSolver.inverse(ELLIPSOID, from[0], from[1], to[0], to[1])
        .ellipsoidalDistance();
  }

  /** A distance in meters as a quantity in miles. */
  public static IExpr distanceQuantity(double meters) {
    return F.Quantity(F.num(meters / METERS_PER_MILE), F.stringx("Miles"));
  }

  /**
   * The positions joined by geodesics of at most <code>step</code> meters: the given positions and
   * the points in between, back to the first one if <code>closed</code>.
   */
  public static List<double[]> densify(List<double[]> positions, boolean closed, double step) {
    List<double[]> points = new ArrayList<double[]>(positions.size() * 2);
    int n = positions.size();
    int segments = closed ? n : n - 1;
    for (int i = 0; i < segments; i++) {
      double[] a = positions.get(i);
      double[] b = positions.get((i + 1) % n);
      points.add(a);
      if (a[0] == b[0] && a[1] == b[1]) {
        continue;
      }
      GeodesicSolver.GeodesicCurve curve =
          GeodesicSolver.inverse(ELLIPSOID, a[0], a[1], b[0], b[1]);
      int steps = (int) Math.ceil(curve.ellipsoidalDistance() / step);
      for (int k = 1; k < steps; k++) {
        GeodesicSolver.GeodesicPoint p = GeodesicSolver.direct(ELLIPSOID, a[0], a[1],
            curve.azimuth(), curve.ellipsoidalDistance() * k / steps);
        points.add(new double[] {p.latitude(), p.longitude()});
      }
    }
    if (!closed && n > 0) {
      points.add(positions.get(n - 1));
    }
    return points;
  }

  /**
   * The <code>count + 1</code> points at the geodesic distance <code>radius</code> in meters
   * around <code>center</code>, starting and ending due north.
   */
  public static List<double[]> circle(double[] center, double radius, int count) {
    List<double[]> points = new ArrayList<double[]>(count + 1);
    for (int k = 0; k <= count; k++) {
      points.add(destination(center, 360.0 * k / count, radius));
    }
    return points;
  }

  /** The end of the geodesic of <code>meters</code> from <code>from</code> at an azimuth. */
  private static double[] destination(double[] from, double azimuth, double meters) {
    if (meters == 0.0) {
      return from;
    }
    GeodesicSolver.GeodesicPoint p =
        GeodesicSolver.direct(ELLIPSOID, from[0], from[1], azimuth, meters);
    return new double[] {p.latitude(), p.longitude()};
  }

  /** <code>degrees</code> in <code>-180 &lt; x &lt;= 180</code>. */
  private static double wrapDegrees(double degrees) {
    double x = Math.IEEEremainder(degrees, 360.0);
    return x <= -180.0 ? x + 360.0 : x;
  }

  // ------------------------------------------------------------ rhumb lines

  /**
   * The length of the meridian from the equator to the latitude <code>phi</code> in radians
   * (Helmert's series in the third flattening).
   */
  private static double meridianArc(double phi) {
    double f = ELLIPSOID.flattening();
    double n = f / (2.0 - f);
    double n2 = n * n;
    double n3 = n2 * n;
    double n4 = n2 * n2;
    return ELLIPSOID.semiMajorAxis() / (1.0 + n)
        * ((1.0 + n2 / 4.0 + n4 / 64.0) * phi - 1.5 * (n - n3 / 8.0) * Math.sin(2.0 * phi)
            + 15.0 / 16.0 * (n2 - n4 / 4.0) * Math.sin(4.0 * phi)
            - 35.0 / 48.0 * n3 * Math.sin(6.0 * phi) + 315.0 / 512.0 * n4 * Math.sin(8.0 * phi));
  }

  /** The isometric latitude of the latitude <code>phi</code> in radians. */
  private static double isometricLatitude(double phi) {
    double e = ELLIPSOID.eccentricity();
    double sin = Math.sin(phi);
    return 0.5 * Math.log((1.0 + sin) / (1.0 - sin))
        - e * 0.5 * Math.log((1.0 + e * sin) / (1.0 - e * sin));
  }

  /**
   * The length in meters of the rhumb line, the line of constant bearing, from one position to
   * another; it goes the shorter way round in longitude.
   */
  public static double rhumbDistance(double[] from, double[] to) {
    double phi1 = Math.toRadians(from[0]);
    double phi2 = Math.toRadians(to[0]);
    double dLambda = Math.toRadians(wrapDegrees(to[1] - from[1]));
    if (Math.abs(phi2 - phi1) < 1.0e-12) {
      // along a parallel
      double sin = Math.sin(phi1);
      double radius = ELLIPSOID.semiMajorAxis()
          / Math.sqrt(1.0 - ELLIPSOID.eccentricitySquared() * sin * sin);
      return Math.abs(dLambda) * radius * Math.cos(phi1);
    }
    double dM = meridianArc(phi2) - meridianArc(phi1);
    double dPsi = Math.abs(from[0]) >= 90.0 || Math.abs(to[0]) >= 90.0 ? Double.POSITIVE_INFINITY
        : isometricLatitude(phi2) - isometricLatitude(phi1);
    double ratio = dLambda / dPsi;
    return Math.abs(dM) * Math.sqrt(1.0 + ratio * ratio);
  }

  // ------------------------------------------------------------ arguments

  /** The angle in degrees of a number or of an angle quantity, <code>NaN</code> otherwise. */
  private static double degrees(IExpr angle, EvalEngine engine) {
    if (angle.isQuantity()) {
      IExpr value = engine.evaluate(
          F.QuantityMagnitude(F.binaryAST2(S.UnitConvert, angle, F.stringx("AngularDegrees"))));
      return value.evalfNaN();
    }
    return angle.evalfNaN();
  }

  /** The length in meters of a number or of a length quantity, <code>NaN</code> otherwise. */
  public static double meters(IExpr length, EvalEngine engine) {
    if (length.isQuantity()) {
      IExpr value = engine.evaluate(
          F.QuantityMagnitude(F.binaryAST2(S.UnitConvert, length, F.stringx("Meters"))));
      return value.evalfNaN();
    }
    return length.evalfNaN();
  }

  private abstract static class GeoEvaluator extends AbstractEvaluator {

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  // ------------------------------------------------------------ accessors

  /** The latitude or longitude of a position, keeping exact coordinates of a list. */
  private static @AllowNIL IExpr coordinate(IExpr position, int index) {
    if ((position.isList2() || position.isList3()) && position.first().isReal()
        && position.second().isReal()) {
      return Math.abs(position.first().evalf()) <= 90.0
          ? F.Quantity(position.getAt(index + 1), F.stringx("AngularDegrees"))
          : F.NIL;
    }
    double[] latLon = latitudeLongitude(position);
    return latLon == null ? F.NIL
        : F.Quantity(F.num(latLon[index]), F.stringx("AngularDegrees"));
  }

  /** The latitude and the longitude of a position as a list of two angles. */
  private static @AllowNIL IExpr latitudeAndLongitude(IExpr position) {
    IExpr latitude = coordinate(position, 0);
    IExpr longitude = coordinate(position, 1);
    if (latitude.isNIL() || longitude.isNIL()) {
      return F.NIL;
    }
    return F.List(latitude, longitude);
  }

  /**
   * The value of <code>accessor</code> for a position, or the list of its values for a list of
   * positions; the message <code>invloc</code> for anything else.
   */
  private static @AllowNIL IExpr access(IAST ast, java.util.function.Function<IExpr, IExpr> accessor,
      EvalEngine engine) {
    IExpr position = ast.arg1();
    IExpr single = accessor.apply(position);
    if (single.isPresent()) {
      return single;
    }
    IAST list = positionList(position);
    if (list != null) {
      return list.map(accessor);
    }
    // `1` is not a valid location specification.
    return Errors.printMessage(ast.topHead(), "invloc", F.List(position), engine);
  }

  /**
   * <code>Latitude(pos)</code> - the latitude of a <code>GeoPosition</code> or of a list
   * <code>{lat, lon}</code> in angular degrees; for a list of positions the list of their
   * latitudes.
   */
  private static class Latitude extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return access(ast, x -> coordinate(x, 0), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>Longitude(pos)</code> - the longitude of a position in angular degrees. */
  private static class Longitude extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return access(ast, x -> coordinate(x, 1), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>LatitudeLongitude(pos)</code> - the latitude and the longitude of a position. */
  private static class LatitudeLongitude extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return access(ast, GeodesicFunctions::latitudeAndLongitude, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>GeoAntipode(pos)</code> - the point opposite <code>pos</code> on the Earth: the latitude
   * negated and the longitude turned by 180 degrees into <code>-180 &lt; lon &lt;= 180</code>.
   */
  private static class GeoAntipode extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr position = ast.arg1();
      if ((position.isList2() || position.isList3()) && position.first().isReal()
          && position.second().isReal()) {
        IExpr latitude = engine.evaluate(F.Negate(position.first()));
        IExpr longitude = engine.evaluate(F.Plus(position.second(), F.ZZ(180)));
        if (longitude.evalf() > 180.0) {
          longitude = engine.evaluate(F.Plus(longitude, F.ZZ(-360)));
        }
        IASTAppendable result = ((IAST) position).copyAppendable();
        result.set(1, latitude);
        result.set(2, longitude);
        return result;
      }
      if (position instanceof GeoPositionExpr) {
        GeoPositionExpr geo = (GeoPositionExpr) position;
        double longitude = geo.longitude() + 180.0;
        if (longitude > 180.0) {
          longitude -= 360.0;
        }
        return GeoPositionExpr.newInstance(-geo.latitude(), longitude, geo.altitude());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  // ------------------------------------------------------------ bounds

  /** The longest geodesic step in meters between the sampled points of a path. */
  private static final double BOUNDS_STEP = 10000.0;

  /** Widen <code>{latmin, latmax, lonmin, lonmax}</code> to a position. */
  private static void addPoint(double[] bounds, double latitude, double longitude) {
    bounds[0] = Math.min(bounds[0], latitude);
    bounds[1] = Math.max(bounds[1], latitude);
    bounds[2] = Math.min(bounds[2], longitude);
    bounds[3] = Math.max(bounds[3], longitude);
  }

  /**
   * Widen <code>{latmin, latmax, lonmin, lonmax}</code> to a <code>GeoPosition</code>, a
   * <code>GeoPath</code>, <code>GeoPolygon</code>, <code>GeoCircle</code>, <code>GeoDisk</code>
   * or a list of them. A plain list <code>{lat, lon}</code> is a position only inside a path or
   * polygon.
   *
   * @return <code>false</code> if <code>expr</code> is none of them
   */
  public static boolean addBounds(IExpr expr, double[] bounds, EvalEngine engine) {
    if (expr instanceof GeoPositionExpr) {
      GeoPositionExpr geo = (GeoPositionExpr) expr;
      addPoint(bounds, geo.latitude(), geo.longitude());
      return true;
    }
    if (expr.isAST(S.GeoPosition, 2)) {
      List<double[]> positions = positions(expr.first());
      if (positions == null) {
        return false;
      }
      positions.forEach(p -> addPoint(bounds, p[0], p[1]));
      return true;
    }
    if (expr.isAST(S.GeoPath) || expr.isAST(S.GeoPolygon)) {
      List<double[]> positions = positions(expr);
      if (positions == null) {
        return false;
      }
      boolean closed = expr.isAST(S.GeoPolygon) && positions.size() > 2;
      for (double[] p : densify(positions, closed, BOUNDS_STEP)) {
        addPoint(bounds, p[0], p[1]);
      }
      return true;
    }
    if ((expr.isAST(S.GeoCircle) || expr.isAST(S.GeoDisk)) && expr.argSize() >= 2) {
      double[] center = latitudeLongitude(expr.first());
      double radius = meters(expr.second(), engine);
      if (center == null || !(radius >= 0.0)) {
        return false;
      }
      addDiskBounds(center, radius, bounds);
      return true;
    }
    if (expr.isList() && expr.argSize() > 0 && latitudeLongitude(expr) == null) {
      for (IExpr item : (IAST) expr) {
        if (item.isList() || !addBounds(item, bounds, engine)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /** Widen the bounds to the disk of geodesic radius <code>radius</code> around a center. */
  private static void addDiskBounds(double[] center, double radius, double[] bounds) {
    double[] north = destination(center, 0.0, radius);
    double[] south = destination(center, 180.0, radius);
    // a disk over a pole reaches it and every longitude
    boolean northPole = Math.abs(wrapDegrees(north[1] - center[1])) > 90.0;
    boolean southPole = Math.abs(wrapDegrees(south[1] - center[1])) > 90.0;
    addPoint(bounds, northPole ? 90.0 : north[0], center[1]);
    addPoint(bounds, southPole ? -90.0 : south[0], center[1]);
    if (northPole || southPole) {
      addPoint(bounds, center[0], -180.0);
      addPoint(bounds, center[0], 180.0);
      return;
    }
    // the widest point east of the center; the circle is symmetric about the meridian
    java.util.function.DoubleUnaryOperator east =
        az -> wrapDegrees(destination(center, az, radius)[1] - center[1]);
    int samples = 180;
    int best = 0;
    double widest = Double.NEGATIVE_INFINITY;
    for (int k = 0; k <= samples; k++) {
      double value = east.applyAsDouble(180.0 * k / samples);
      if (value > widest) {
        widest = value;
        best = k;
      }
    }
    double lo = 180.0 * Math.max(0, best - 1) / samples;
    double hi = 180.0 * Math.min(samples, best + 1) / samples;
    double ratio = (Math.sqrt(5.0) - 1.0) / 2.0;
    for (int i = 0; i < 80 && hi - lo > 1.0e-12; i++) {
      double a = hi - ratio * (hi - lo);
      double b = lo + ratio * (hi - lo);
      if (east.applyAsDouble(a) < east.applyAsDouble(b)) {
        lo = a;
      } else {
        hi = b;
      }
    }
    widest = Math.max(widest, east.applyAsDouble((lo + hi) / 2.0));
    addPoint(bounds, center[0], center[1] - widest);
    addPoint(bounds, center[0], center[1] + widest);
  }

  /**
   * <code>GeoBounds(g)</code> - <code>{{latmin, latmax}, {lonmin, lonmax}}</code> of a
   * <code>GeoPosition</code>, a <code>GeoPath</code>, <code>GeoPolygon</code>,
   * <code>GeoCircle</code>, <code>GeoDisk</code> or a list of them. Paths and edges are the
   * geodesics between their positions.
   */
  private static class GeoBounds extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      double[] bounds = {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
          Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
      if (!addBounds(ast.arg1(), bounds, engine)) {
        return F.NIL;
      }
      return F.List(F.List(F.num(bounds[0]), F.num(bounds[1])),
          F.List(F.num(bounds[2]), F.num(bounds[3])));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  // ------------------------------------------------------------ geodesics

  /**
   * <code>GeoDirection(pos1, pos2)</code> - the initial bearing of the geodesic from
   * <code>pos1</code> to <code>pos2</code>, in angular degrees clockwise from north in
   * <code>-180 &lt; az &lt;= 180</code>; <code>180</code> for two equal positions.
   */
  private static class GeoDirection extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      double[] from = latitudeLongitude(ast.arg1());
      double[] to = latitudeLongitude(ast.arg2());
      if (from == null || to == null) {
        return F.NIL;
      }
      double azimuth = from[0] == to[0] && from[1] == to[1] ? 180.0
          : GeodesicSolver.inverse(ELLIPSOID, from[0], from[1], to[0], to[1]).azimuth();
      if (azimuth > 180.0) {
        azimuth -= 360.0;
      }
      return F.Quantity(F.num(azimuth), F.stringx("AngularDegrees"));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>GeoDestination(pos, {d, az})</code> - the position reached from <code>pos</code> along
   * the geodesic of the initial bearing <code>az</code> (degrees or an angle quantity) after the
   * distance <code>d</code> (meters or a length quantity).
   */
  private static class GeoDestination extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      double[] from = latitudeLongitude(ast.arg1());
      if (from == null || !ast.arg2().isList2()) {
        return F.NIL;
      }
      double distance = meters(ast.arg2().first(), engine);
      double azimuth = degrees(ast.arg2().second(), engine);
      if (Double.isNaN(distance) || Double.isNaN(azimuth)) {
        return F.NIL;
      }
      double[] point = destination(from, azimuth, distance);
      return GeoPositionExpr.newInstance(point[0], point[1]);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /** The length in meters of the geodesics or rhumb lines from one position to the next. */
  private static double pathLength(List<double[]> positions, boolean rhumb) {
    double length = 0.0;
    for (int i = 1; i < positions.size(); i++) {
      length += rhumb ? rhumbDistance(positions.get(i - 1), positions.get(i))
          : distance(positions.get(i - 1), positions.get(i));
    }
    return length;
  }

  /**
   * <code>GeoDistance(pos1, pos2)</code> - the length of the geodesic between two positions;
   * <code>GeoDistance({pos1, pos2, ...})</code> - the length of the geodesics from one position to
   * the next.
   */
  private static class GeoDistance extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IAST list = positionList(ast.arg1());
        if (list == null || list.argSize() < 2) {
          return F.NIL;
        }
        return distanceQuantity(pathLength(positions(list), false));
      }
      double[] from = latitudeLongitude(ast.arg1());
      double[] to = latitudeLongitude(ast.arg2());
      if (from == null || to == null) {
        return F.NIL;
      }
      return distanceQuantity(distance(from, to));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>GeoLength(GeoPath({pos1, pos2, ...}))</code> - the length of the geodesics from one
   * position to the next; <code>GeoLength(GeoPath(positions, "Rhumb"))</code> - of the rhumb
   * lines.
   */
  private static class GeoLength extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr path = ast.arg1();
      if (!path.isAST(S.GeoPath) || path.argSize() < 1) {
        return F.NIL;
      }
      boolean rhumb = false;
      if (path.argSize() >= 2) {
        if (path.second().isString("Rhumb")) {
          rhumb = true;
        } else if (!path.second().isString("Geodesic")) {
          return F.NIL;
        }
      }
      List<double[]> positions = positions(path.first());
      if (positions == null || positions.size() < 2) {
        return F.NIL;
      }
      return distanceQuantity(pathLength(positions, rhumb));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>GeoNearest({loc1, loc2, ...}, pos)</code> - the locations nearest to <code>pos</code>;
   * <code>GeoNearest(locations, pos, n)</code> - the <code>n</code> nearest, nearest first. A
   * location is a <code>GeoPosition</code>, or a rule <code>pos -&gt; v</code> which gives
   * <code>v</code>.
   */
  private static class GeoNearest extends GeoEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isList()) {
        return F.NIL;
      }
      IAST items = (IAST) arg1;
      double[][] locations = new double[items.argSize()][];
      for (int i = 0; i < locations.length; i++) {
        IExpr item = items.get(i + 1);
        locations[i] = item.isRuleAST() ? latitudeLongitude(item.first())
            : item.isList() ? null : latitudeLongitude(item);
        if (locations[i] == null) {
          // `1` is not a valid entity type pattern, a valid list of locations or a valid list of
          // rules.
          return Errors.printMessage(S.GeoNearest, "geonear1", F.List(arg1), engine);
        }
      }
      double[] target = latitudeLongitude(ast.arg2());
      if (target == null || locations.length == 0) {
        return F.NIL;
      }
      int n = 1;
      if (ast.argSize() == 3) {
        n = ast.arg3().toIntDefault();
        if (n <= 0) {
          return F.NIL;
        }
      }
      double[] distances = new double[locations.length];
      Integer[] order = new Integer[distances.length];
      for (int i = 0; i < distances.length; i++) {
        distances[i] = distance(locations[i], target);
        order[i] = i;
      }
      java.util.Arrays.sort(order, (a, b) -> Double.compare(distances[a], distances[b]));
      int count = Math.min(n, order.length);
      if (ast.argSize() == 2) {
        // all locations at the smallest distance
        while (count < order.length && distances[order[count]] == distances[order[0]]) {
          count++;
        }
      }
      IASTAppendable result = F.ListAlloc(count);
      for (int k = 0; k < count; k++) {
        IExpr item = items.get(order[k] + 1);
        result.append(item.isRuleAST() ? item.second() : item);
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  // ------------------------------------------------------------ map projections

  /**
   * The inverse of the map projections of <code>GeoGridPosition</code>, which the module that
   * draws maps provides: <code>{latitude, longitude}</code> in degrees of a
   * <code>GeoGridPosition({x, y}, projection)</code>, or <code>null</code>.
   */
  private static volatile java.util.function.Function<IAST, double[]> gridInverse = null;

  /** Register the inverse of the map projections of <code>GeoGridPosition</code>. */
  public static void setGridPositionInverse(java.util.function.Function<IAST, double[]> inverse) {
    gridInverse = inverse;
  }

  /**
   * <code>{latitude, longitude}</code> in degrees of a <code>GeoGridPosition({x, y}, proj)</code>.
   *
   * @return <code>null</code> if no module provides the projection or the point is off the map
   */
  public static double[] gridPositionInverse(IAST gridPosition) {
    java.util.function.Function<IAST, double[]> inverse = gridInverse;
    return inverse == null ? null : inverse.apply(gridPosition);
  }

  public static void initialize() {
    Initializer.init();
  }

  private GeodesicFunctions() {}
}
