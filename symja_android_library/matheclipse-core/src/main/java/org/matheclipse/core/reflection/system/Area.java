package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.builtin.MeshFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.Vec3;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>Area(region)</code> - the two dimensional measure of a region.
 *
 * <p>
 * The area of a region whose {@link RegionDimension} is not two is <code>Undefined</code>. That
 * test is done centrally in {@link #evaluate(IAST, EvalEngine)}, so a head which has no closed form
 * area still answers <code>Undefined</code> rather than staying unevaluated.
 */
// CPD-OFF per-measure dispatch over region heads
public class Area extends AbstractFunctionOptionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    IExpr measures = RegionPrimitives.measuresOfRegionList(originalAST, engine);
    if (measures.isPresent()) {
      return measures;
    }
    return RegionPrimitives.applyMeasureOptions(measure(ast, argSize, options, engine), options,
        engine);
  }

  /** The area of the region, computed without looking at the options. */
  private static IExpr measure(final IAST ast, int argSize, IExpr[] options,
      EvalEngine engine) {
    // argSize is the number of positional arguments - the trailing options are already stripped
    if (argSize >= 3) {
      return parametricArea(ast, argSize, options, engine);
      // CPD-ON
    }
    if (argSize != 1) {
      return F.NIL;
    }
    IExpr arg1 = RegionPrimitives.normalizedRegion(ast.arg1());
    final IExpr degenerate = RegionPrimitives.degenerateMeasure(arg1);
    if (degenerate != null) {
      return degenerate;
    }
    if (MeshFunctions.isMeshRegion(arg1) && MeshFunctions.embeddingDimension((IAST) arg1) == 2) {
      return MeshFunctions.area2D((IAST) arg1, engine);
    }

    if (arg1.isAST() && arg1.isBuiltInFunction()) {
      IAST geoForm = (IAST) arg1;
      if (RegionPrimitives.dimensionMatch(geoForm, 2) == RegionPrimitives.DIMENSION_DIFFERS) {
        // a region of dimension zero, one, three or higher has no area
        return S.Undefined;
      }
      if (isFlat(geoForm, engine)) {
        return S.Undefined;
      }
      return area(geoForm, engine);
    }
    return F.NIL;
  }

  /**
   * Whether the region is a triangle, polygon, rectangle or parallelogram whose corners lie on a
   * line. A symbolic corner decides nothing.
   */
  static boolean isFlat(IAST region, EvalEngine engine) {
    final IAST corners;
    switch (region.headID()) {
      case ID.Triangle:
        return isFlatTriangle(region, engine);
      case ID.Polygon:
        if (region.argSize() != 1 || !region.arg1().isListOfLists()
            || region.arg1().first().isListOfLists() || region.arg1().argSize() < 3) {
          return false;
        }
        corners = (IAST) region.arg1();
        break;
      case ID.Rectangle:
      case ID.Cuboid:
        final IAST box = RegionPrimitives.boxCorners(region);
        if (box.isNIL() || !box.arg1().isList2() || !box.arg2().isList2()) {
          return false;
        }
        return engine.evaluate(F.Subtract(box.arg1().first(), box.arg2().first())).isZero()
            || engine.evaluate(F.Subtract(box.arg1().second(), box.arg2().second())).isZero();
      case ID.Parallelogram:
        final RegionPrimitives.ParallelogramSpec spec =
            RegionPrimitives.parseParallelogram(region);
        if (spec == null) {
          return false;
        }
        final IExpr v = spec.vectors.arg1();
        final IExpr w = spec.vectors.arg2();
        corners = F.list(engine.evaluate(F.Times(F.C0, v)), v, w);
        break;
      default:
        return false;
    }
    return engine.evalQuiet(F.unaryAST1(S.CollinearPoints, corners)).isTrue();
  }

  /** Whether the region is a triangle whose corners lie on a line. */
  public static boolean isFlatTriangle(IExpr region, EvalEngine engine) {
    return region.isAST(S.Triangle, 2) && region.first().isList3()
        && engine.evalQuiet(F.unaryAST1(S.CollinearPoints, region.first())).isTrue();
  }

  /**
   * <code>Area({x1,...,xn}, {s,smin,smax}, {t,tmin,tmax})</code> - the area of a parametrized
   * surface, which is the integral of the area element of the first fundamental form over the
   * parameter rectangle. A part of the surface which the parametrization covers more than once is
   * counted as often as it is covered.
   *
   * @return {@link F#NIL} if the arguments are not a coordinate vector and two parameter ranges
   */
  private static IExpr parametricArea(IAST ast, int argSize, IExpr[] options,
      EvalEngine engine) {
    RegionPrimitives.ParametricSurface surface =
        RegionPrimitives.parseParametricSurface(ast, argSize);
    if (surface == null) {
      return F.NIL;
    }
    RegionPrimitives.ParameterRange s = surface.s;
    RegionPrimitives.ParameterRange t = surface.t;
    IAST coordinates = surface.coordinates;
    IExpr element = RegionPrimitives.surfaceAreaElement(coordinates, s, t, engine);
    if (element.isNIL()) {
      return F.NIL;
    }
    return RegionPrimitives.integrateOverRectangle(element, s, t,
        RegionPrimitives.requestsNumericIntegration(options), engine);
  }


  /**
   * The area of the union, the difference, the symmetric difference or the intersection of two
   * regions in the plane: by
   * inclusion and exclusion from the area of their intersection, and for the intersection of two
   * disks from the lens they have in common.
   *
   * @return {@link F#NIL} if the region has another form or an area stays unevaluated
   */
  private static IExpr twoRegionArea(IAST region, EvalEngine engine) {
    return twoRegionMeasure(region, S.Area, engine);
  }

  /**
   * The area or the volume of the union, the difference, the symmetric difference or the
   * intersection of two regions, see {@link #twoRegionArea}.
   *
   * @param measure {@link S#Area} or {@link S#Volume}
   */
  static @AllowNIL IExpr twoRegionMeasure(IAST region, IBuiltInSymbol measure, EvalEngine engine) {
    if (!region.isAST(S.BooleanRegion, 3) || !region.second().isList()
        || region.second().argSize() != 2 || !region.first().isAST(S.Function, 2)) {
      return F.NIL;
    }
    IExpr body = region.first().first();
    IExpr r1 = region.second().first();
    IExpr r2 = region.second().second();
    boolean union = body.equals(F.Or(F.Slot1, F.Slot2));
    boolean difference = body.equals(F.And(F.Slot1, F.Not(F.Slot2)));
    if (body.equals(F.And(F.Slot1, F.Slot2))) {
      if (measure == S.Volume) {
        return lensMeasure(r1, r2, true, engine);
      }
      final IExpr lens = lensMeasure(r1, r2, false, engine);
      return lens.isPresent() ? lens : RegionPrimitives.convexIntersectionArea(r1, r2, engine);
    }
    boolean symmetric = body.equals(F.binaryAST2(S.Xor, F.Slot1, F.Slot2));
    if (!union && !difference && !symmetric) {
      return F.NIL;
    }
    boolean flat1 = measure == S.Area && r1.isAST() && isFlat((IAST) r1, engine);
    boolean flat2 = measure == S.Area && r2.isAST() && isFlat((IAST) r2, engine);
    if (flat1 && (flat2 || difference)) {
      return S.Undefined;
    }
    if (flat1 || flat2) {
      // a region whose corners lie on a line adds nothing and takes nothing away
      IExpr area = engine.evaluate(F.Area(flat1 ? r2 : r1));
      return area.isFree(S.Area) && area != S.Undefined ? area : F.NIL;
    }
    IExpr a1 = engine.evaluate(F.unaryAST1(measure, r1));
    IExpr a2 = difference ? F.C0 : engine.evaluate(F.unaryAST1(measure, r2));
    if (!a1.isFree(measure) || a1 == S.Undefined || !a2.isFree(measure) || a2 == S.Undefined) {
      return F.NIL;
    }
    final IExpr intersection = engine.evaluate(F.binaryAST2(S.RegionIntersection, r1, r2));
    IExpr common = intersection.isAST(S.EmptyRegion) ? F.C0
        : engine.evaluate(F.unaryAST1(measure, intersection));
    if (common == S.Undefined) {
      // the regions only touch
      common = F.C0;
    }
    if (!common.isFree(measure)) {
      return F.NIL;
    }
    IExpr sum = engine.evaluate(F.Plus(a1, a2));
    return BooleanRegions.isUndecidedDifference(sum, common) ? F.NIL
        : engine.evaluate(F.Subtract(sum, symmetric ? F.Times(F.C2, common) : common));
  }

  /**
   * The measure of the intersection of two disks in the plane or of two balls in space with radii
   * <code>a, b</code> and centers at the distance <code>d</code>: <code>0</code> if they don't
   * overlap, the smaller one if it lies in the larger one, else the lens
   * <code>a^2*ArcCos((d^2+a^2-b^2)/(2*d*a)) + b^2*ArcCos((d^2+b^2-a^2)/(2*d*b))
   * - Sqrt((a+b-d)*(d+a-b)*(d-a+b)*(d+a+b))/2</code> or
   * <code>Pi*(a+b-d)^2*(d^2+2*d*(a+b)-3*(a-b)^2)/(12*d)</code>.
   *
   * @param space <code>true</code> for balls in space, <code>false</code> for disks in the plane
   * @return {@link F#NIL} unless both regions are round with numeric data in that dimension
   */
  private static @AllowNIL IExpr lensMeasure(IExpr r1, IExpr r2, boolean space,
      EvalEngine engine) {
    final IExpr[] ball1 = roundBall(r1);
    final IExpr[] ball2 = roundBall(r2);
    final int dimension = space ? 3 : 2;
    if (ball1 == null || ball2 == null || ball1[0].argSize() != dimension
        || ball2[0].argSize() != dimension) {
      return F.NIL;
    }
    final IExpr a = ball1[1];
    final IExpr b = ball2[1];
    final IExpr d = engine.evaluate(F.Sqrt(F.Total(F.Sqr(F.Subtract(ball1[0], ball2[0])))));
    if (!d.isRealResult() || !a.isRealResult() || !b.isRealResult()) {
      return F.NIL;
    }
    if (engine.evalTrue(F.GreaterEqual(d, F.Plus(a, b)))) {
      return F.C0;
    }
    if (engine.evalTrue(F.LessEqual(d, F.Abs(F.Subtract(a, b))))) {
      return engine.evaluate(space ? F.Times(F.QQ(4, 3), S.Pi, F.Power(F.Min(a, b), F.C3))
          : F.Times(S.Pi, F.Sqr(F.Min(a, b))));
    }
    if (space) {
      return engine.evaluate(F.Times(S.Pi, F.Sqr(F.Plus(a, b, F.Negate(d))),
          F.Plus(F.Sqr(d), F.Times(F.C2, d, F.Plus(a, b)),
              F.Times(F.CN3, F.Sqr(F.Subtract(a, b)))),
          F.Power(F.Times(F.ZZ(12), d), F.CN1)));
    }
    IExpr d2 = F.Sqr(d);
    return engine.evaluate(F.Plus(
        F.Times(F.Sqr(a),
            F.ArcCos(F.Divide(F.Plus(d2, F.Sqr(a), F.Negate(F.Sqr(b))), F.Times(F.C2, d, a)))),
        F.Times(F.Sqr(b),
            F.ArcCos(F.Divide(F.Plus(d2, F.Sqr(b), F.Negate(F.Sqr(a))), F.Times(F.C2, d, b)))),
        F.Times(F.CN1D2, F.Sqrt(F.Times(F.Plus(F.Negate(d), a, b), F.Plus(d, a, F.Negate(b)),
            F.Plus(d, F.Negate(a), b), F.Plus(d, a, b))))));
  }

  /** The center and the radius of a round disk or ball, <code>null</code> for another region. */
  private static IExpr[] roundBall(IExpr region) {
    if (!region.isAST(S.Disk) && !region.isAST(S.Ball)) {
      return null;
    }
    IAST disk = (IAST) region;
    IExpr center = disk.argSize() >= 1 ? disk.arg1()
        : RegionPrimitives.constantVector(F.C0, disk.isAST(S.Disk) ? 2 : 3);
    IExpr radius = disk.argSize() >= 2 ? disk.arg2() : F.C1;
    if (!center.isList() || radius.isList() || disk.argSize() > 2) {
      return null;
    }
    return new IExpr[] {center, radius};
  }

  /** How close to the plane a corner has to be to count as lying on it. */
  private static final double PLANE_TOLERANCE = 1.0e-12;

  /**
   * The area of a <code>BooleanRegion</code> that is a flat cross section: a plane, together with
   * the solids that cut it down.
   *
   * <p>
   * A solid and a plane meet in a flat cross section - the shape a saw leaves - which has an area
   * although neither of the two regions has one. That is a region an intersection cannot draw as a
   * single shape, so it arrives here as <code>BooleanRegion(#1 && #2 &, {solid, plane})</code>: a
   * cube cut by <code>x + y == 1</code> is a rectangle, a ball cut by a plane is a disk, and a ball
   * and a cube together leave the part of that disk lying inside that rectangle. A plane that
   * misses the solid cuts nothing.
   *
   * <p>
   * Anything else - two solids of the same kind, no plane at all, a plane that is not flat in the
   * coordinates - is left alone.
   */
  private static IExpr booleanRegion(IAST region, EvalEngine engine) {
    List<IExpr> parts = new ArrayList<IExpr>();
    if (!conjunctionParts(region, parts)) {
      return F.NIL;
    }
    double[][] box = null;
    double[] plane = null;
    double[] ball = null;
    for (int i = 0; i < parts.size(); i++) {
      IExpr part = parts.get(i);
      double[][] nextBox = box(part);
      if (nextBox != null) {
        if (box != null) {
          return F.NIL;
        }
        box = nextBox;
        continue;
      }
      double[] nextPlane = plane(part, engine);
      if (nextPlane != null) {
        if (plane != null) {
          return F.NIL;
        }
        plane = nextPlane;
        continue;
      }
      double[] nextBall = ball(part);
      if (nextBall != null) {
        if (ball != null) {
          return F.NIL;
        }
        ball = nextBall;
        continue;
      }
      return F.NIL;
    }
    if (plane == null || (box == null && ball == null)) {
      // without a plane the parts meet in a solid, which has a volume and no area; without a solid
      // the plane itself is unbounded
      return F.NIL;
    }
    double area = crossSectionArea(box, ball, plane);
    // a plane which misses the solid leaves no region to measure; the call stays as it is
    return area > 0.0 ? F.num(area) : F.NIL;
  }

  /**
   * The parts of a conjunction of <code>BooleanRegion</code>s, a nested one taken apart -
   * intersecting a region with an intersection asks for all of them at once.
   *
   * @return whether the region is such a conjunction
   */
  private static boolean conjunctionParts(IExpr region, List<IExpr> parts) {
    if (!region.isAST(S.BooleanRegion, 3) || !region.second().isList()) {
      return false;
    }
    IAST list = (IAST) region.second();
    if (!isConjunction(region.first(), list.argSize())) {
      return false;
    }
    for (int i = 1; i <= list.argSize(); i++) {
      IExpr part = list.get(i);
      if (part.isAST(S.BooleanRegion)) {
        if (!conjunctionParts(part, parts)) {
          return false;
        }
      } else {
        parts.add(part);
      }
    }
    return true;
  }

  /** Whether the function of a <code>BooleanRegion</code> asks for all of its parts at once. */
  private static boolean isConjunction(IExpr function, int partCount) {
    if (!function.isAST(S.Function, 2) || !function.first().isAST(S.And)) {
      return false;
    }
    IAST and = (IAST) function.first();
    if (and.argSize() != partCount) {
      return false;
    }
    for (int i = 1; i <= and.argSize(); i++) {
      if (!and.get(i).isAST(S.Slot, 2) || and.get(i).first().toIntDefault() != i) {
        return false;
      }
    }
    return true;
  }

  /**
   * An axis aligned box of the space as its lower and upper corner, or <code>null</code>.
   * <code>Cube(c, a)</code> is the box of edge <code>a</code> about <code>c</code>.
   */
  private static double[][] box(IExpr region) {
    if (region.isAST(S.Cuboid)) {
      IAST corners = RegionPrimitives.boxCorners((IAST) region);
      if (corners.isNIL() || corners.arg1().argSize() != 3) {
        return null;
      }
      return corners(((IAST) corners.arg1()), ((IAST) corners.arg2()));
    }
    if (!region.isAST(S.Cube)) {
      return null;
    }
    IAST cube = (IAST) region;
    IExpr centre = cube.argSize() >= 1 ? cube.arg1() : F.List(F.C0, F.C0, F.C0);
    if (!centre.isList() || centre.argSize() != 3) {
      return null;
    }
    double edge = cube.argSize() >= 2 ? cube.arg2().evalfNaN() : 1.0;
    if (!Double.isFinite(edge) || edge <= 0.0) {
      return null;
    }
    double[][] box = new double[2][3];
    for (int i = 0; i < 3; i++) {
      double middle = ((IAST) centre).get(i + 1).evalfNaN();
      if (!Double.isFinite(middle)) {
        return null;
      }
      box[0][i] = middle - edge / 2.0;
      box[1][i] = middle + edge / 2.0;
    }
    return box;
  }

  private static double[][] corners(IAST lower, IAST upper) {
    double[][] box = new double[2][3];
    for (int i = 0; i < 3; i++) {
      double low = lower.get(i + 1).evalfNaN();
      double high = upper.get(i + 1).evalfNaN();
      if (!Double.isFinite(low) || !Double.isFinite(high)) {
        return null;
      }
      box[0][i] = Math.min(low, high);
      box[1][i] = Math.max(low, high);
    }
    return box;
  }

  /**
   * A ball of the space as <code>{x, y, z, radius}</code>, or <code>null</code>. A
   * <code>Sphere</code> is none: its surface meets a plane in a circle, which is a curve and has no
   * area.
   */
  private static double[] ball(IExpr region) {
    if (!region.isAST(S.Ball)) {
      return null;
    }
    IAST region1 = (IAST) region;
    IExpr centre = region1.argSize() >= 1 ? region1.arg1() : F.List(F.C0, F.C0, F.C0);
    if (!centre.isList() || centre.argSize() != 3) {
      return null;
    }
    double[] ball = new double[4];
    for (int i = 0; i < 3; i++) {
      ball[i] = ((IAST) centre).get(i + 1).evalfNaN();
      if (!Double.isFinite(ball[i])) {
        return null;
      }
    }
    ball[3] = region1.argSize() >= 2 ? region1.arg2().evalfNaN() : 1.0;
    if (!Double.isFinite(ball[3]) || ball[3] < 0.0) {
      return null;
    }
    return ball;
  }

  /**
   * A plane <code>ImplicitRegion(lhs == rhs, {x, y, z})</code> as <code>{a, b, c, d}</code> with
   * <code>a x + b y + c z == d</code>, or <code>null</code> when the equation is not flat.
   */
  private static double[] plane(IExpr region, EvalEngine engine) {
    if (!region.isAST(S.ImplicitRegion, 3) || !region.first().isAST(S.Equal, 3)
        || !region.second().isList() || region.second().argSize() != 3) {
      return null;
    }
    IAST variables = (IAST) region.second();
    for (int i = 1; i <= 3; i++) {
      if (!variables.get(i).isVariable()) {
        return null;
      }
    }
    IAST equation = (IAST) region.first();
    IExpr form = engine.evaluate(F.Subtract(equation.arg1(), equation.arg2()));
    double[] plane = new double[4];
    IASTAppendable origin = F.ListAlloc(3);
    for (int i = 1; i <= 3; i++) {
      // the coefficient of each coordinate, which has to be a number for the equation to be a
      // plane rather than a curved surface
      IExpr slope = engine.evaluate(F.D(form, variables.get(i)));
      plane[i - 1] = slope.evalfNaN();
      if (!Double.isFinite(plane[i - 1]) || !slope.isNumber()) {
        return null;
      }
      origin.append(F.Rule(variables.get(i), F.C0));
    }
    if (plane[0] == 0.0 && plane[1] == 0.0 && plane[2] == 0.0) {
      return null;
    }
    double constant = engine.evaluate(F.subst(form, origin)).evalfNaN();
    if (!Double.isFinite(constant)) {
      return null;
    }
    plane[3] = -constant;
    return plane;
  }

  /**
   * The area of the cross section the plane is cut down to by the box and the ball, either of
   * which may be missing.
   *
   * <p>
   * Everything is measured in the plane's own two directions, where the box leaves a polygon and
   * the ball a disk, so that the two shapes can be cut against each other.
   */
  private static double crossSectionArea(double[][] box, double[] ball, double[] plane) {
    double length =
        Math.sqrt(plane[0] * plane[0] + plane[1] * plane[1] + plane[2] * plane[2]);
    double[] normal = {plane[0] / length, plane[1] / length, plane[2] / length};
    // the point of the plane closest to the origin, which serves as the origin of its coordinates
    double offset = plane[3] / length;
    double[] origin = {normal[0] * offset, normal[1] * offset, normal[2] * offset};
    double[][] basis = basis(normal);

    double[] disk = null;
    if (ball != null) {
      double distance =
          ball[0] * normal[0] + ball[1] * normal[1] + ball[2] * normal[2] - offset;
      double radius = ball[3] * ball[3] - distance * distance;
      if (radius <= 0.0) {
        // the plane misses the ball, or touches it in the single point where it is tangent
        return 0.0;
      }
      double[] middle = new double[3];
      for (int i = 0; i < 3; i++) {
        middle[i] = ball[i] - distance * normal[i];
      }
      double[] flat = project(middle, origin, basis);
      disk = new double[] {flat[0], flat[1], Math.sqrt(radius)};
    }
    if (box == null) {
      return Math.PI * disk[2] * disk[2];
    }
    List<double[]> corners = crossSectionCorners(box, plane, origin, basis);
    if (corners.size() < 3) {
      // the plane misses the box, touches it at a corner, or grazes one edge: nothing is cut
      return 0.0;
    }
    sortAround(corners);
    return disk == null ? polygonArea(corners) : diskPolygonArea(disk, corners);
  }

  /**
   * The corners of the polygon the plane cuts out of the box, in the plane's own coordinates.
   *
   * <p>
   * Every edge of the box that crosses the plane gives one corner.
   */
  private static List<double[]> crossSectionCorners(double[][] box, double[] plane,
      double[] origin, double[][] basis) {
    List<double[]> corners = new ArrayList<double[]>();
    for (int axis = 0; axis < 3; axis++) {
      for (int first = 0; first < 2; first++) {
        for (int second = 0; second < 2; second++) {
          double[] from = new double[3];
          double[] to = new double[3];
          for (int i = 0; i < 3; i++) {
            int which = i == axis ? 0 : i == (axis + 1) % 3 ? first : second;
            from[i] = box[which][i];
            to[i] = box[which][i];
          }
          from[axis] = box[0][axis];
          to[axis] = box[1][axis];
          double[] crossing = crossing(from, to, plane);
          if (crossing != null) {
            add(corners, project(crossing, origin, basis));
          }
        }
      }
    }
    return corners;
  }

  /** Where the segment meets the plane, or <code>null</code> when it does not cross it. */
  private static double[] crossing(double[] from, double[] to, double[] plane) {
    double atFrom = plane[0] * from[0] + plane[1] * from[1] + plane[2] * from[2] - plane[3];
    double atTo = plane[0] * to[0] + plane[1] * to[1] + plane[2] * to[2] - plane[3];
    if (Math.abs(atFrom) <= PLANE_TOLERANCE) {
      return from;
    }
    if (Math.abs(atTo) <= PLANE_TOLERANCE) {
      return to;
    }
    if (atFrom * atTo > 0.0) {
      return null;
    }
    double t = atFrom / (atFrom - atTo);
    double[] point = new double[3];
    for (int i = 0; i < 3; i++) {
      point[i] = from[i] + t * (to[i] - from[i]);
    }
    return point;
  }

  /** Add a corner, unless the same one is there already - box edges share their ends. */
  private static void add(List<double[]> corners, double[] point) {
    for (double[] corner : corners) {
      if (Math.abs(corner[0] - point[0]) <= 1.0e-9 && Math.abs(corner[1] - point[1]) <= 1.0e-9) {
        return;
      }
    }
    corners.add(point);
  }

  /**
   * Put the corners in order around their middle. An edge list alone does not say which corner
   * follows which, and a polygon whose corners are in the wrong order is a different shape.
   */
  private static void sortAround(List<double[]> corners) {
    double[] middle = new double[2];
    for (double[] corner : corners) {
      middle[0] += corner[0] / corners.size();
      middle[1] += corner[1] / corners.size();
    }
    corners.sort((a, b) -> Double.compare(Math.atan2(a[1] - middle[1], a[0] - middle[0]),
        Math.atan2(b[1] - middle[1], b[0] - middle[0])));
  }

  /** The area of a polygon given by its corners in order. */
  private static double polygonArea(List<double[]> corners) {
    double sum = 0.0;
    for (int i = 0; i < corners.size(); i++) {
      sum += cross2(corners.get(i), corners.get((i + 1) % corners.size()));
    }
    return Math.abs(sum) / 2.0;
  }

  /**
   * The area of the part of a disk that lies inside a polygon.
   *
   * <p>
   * The polygon is cut into triangles from the middle of the disk, and each triangle contributes
   * the part of itself that is inside the circle: a straight piece where the triangle's far side
   * runs inside the circle, and a circular wedge where it runs outside. The pieces are signed, so
   * that the ones a triangle reaching around the middle counts twice cancel again.
   */
  private static double diskPolygonArea(double[] disk, List<double[]> corners) {
    double area = 0.0;
    for (int i = 0; i < corners.size(); i++) {
      double[] from = relative(corners.get(i), disk);
      double[] to = relative(corners.get((i + 1) % corners.size()), disk);
      area += insideCircle(from, to, disk[2]);
    }
    return Math.abs(area);
  }

  private static double[] relative(double[] point, double[] disk) {
    return new double[] {point[0] - disk[0], point[1] - disk[1]};
  }

  /** The signed area of the part of the triangle <code>(0, from, to)</code> inside the circle. */
  private static double insideCircle(double[] from, double[] to, double radius) {
    double[] step = {to[0] - from[0], to[1] - from[1]};
    double along = step[0] * step[0] + step[1] * step[1];
    if (along <= 0.0) {
      return 0.0;
    }
    double half = from[0] * step[0] + from[1] * step[1];
    double outside = from[0] * from[0] + from[1] * from[1] - radius * radius;
    double discriminant = half * half - along * outside;
    if (discriminant <= 0.0) {
      return sector(from, to, radius);
    }
    double root = Math.sqrt(discriminant);
    double enter = (-half - root) / along;
    double leave = (-half + root) / along;
    if (enter >= 1.0 || leave <= 0.0) {
      // the side's own line meets the circle, but the side itself stays outside of it
      return sector(from, to, radius);
    }
    enter = Math.max(enter, 0.0);
    leave = Math.min(leave, 1.0);
    double[] in = {from[0] + enter * step[0], from[1] + enter * step[1]};
    double[] out = {from[0] + leave * step[0], from[1] + leave * step[1]};
    return sector(from, in, radius) + cross2(in, out) / 2.0 + sector(out, to, radius);
  }

  /** The signed area of the circular wedge between two directions. */
  private static double sector(double[] from, double[] to, double radius) {
    return 0.5 * radius * radius
        * Math.atan2(cross2(from, to), from[0] * to[0] + from[1] * to[1]);
  }

  private static double cross2(double[] a, double[] b) {
    return a[0] * b[1] - a[1] * b[0];
  }

  /** Two directions at right angles within the plane of the normal. */
  private static double[][] basis(double[] normal) {
    double[] first = Math.abs(normal[0]) < 0.9 ? new double[] {1, 0, 0} : new double[] {0, 1, 0};
    double[] u = Vec3.cross(normal, first);
    Vec3.normalizeInPlace(u);
    double[] v = Vec3.cross(normal, u);
    Vec3.normalizeInPlace(v);
    return new double[][] {u, v};
  }

  /** A point of the plane in the plane's own coordinates. */
  private static double[] project(double[] point, double[] origin, double[][] basis) {
    double[] flat = new double[2];
    for (int i = 0; i < 3; i++) {
      flat[0] += (point[i] - origin[i]) * basis[0][i];
      flat[1] += (point[i] - origin[i]) * basis[1][i];
    }
    return flat;
  }


  /**
   * The closed form area of a two dimensional region primitive.
   *
   * @return {@link F#NIL} if <code>geoForm</code> is not a supported region
   */
  private static IExpr area(IAST geoForm, EvalEngine engine) {
    int headID = geoForm.headID();
    if (headID < 0) {
      return F.NIL;
    }
    switch (headID) {
      case ID.ImplicitRegion:
      case ID.ParametricRegion:
        return IntegrateRegions.measure(geoForm, 2, engine);
      case ID.BooleanRegion: {
        IExpr withHole = BooleanRegions.holeMeasure(geoForm, 2, engine);
        if (withHole.isPresent()) {
          return withHole;
        }
        IExpr twoRegions = twoRegionArea(geoForm, engine);
        return twoRegions.isPresent() ? twoRegions : booleanRegion(geoForm, engine);
      }
      // CPD-OFF per-measure dispatch over region heads
      case ID.Disk:
      case ID.Ball:
        // in the plane a ball is a disk
        return disk(geoForm, engine);
      case ID.Rectangle:
      case ID.Cuboid:
        // in the plane a cuboid is a rectangle
        return rectangle(geoForm, engine);
      case ID.Triangle:
        return triangle(geoForm, engine);
      case ID.Polygon:
        return polygon(geoForm, engine);
      case ID.Simplex:
        return simplex(geoForm, engine);
      case ID.Annulus:
        return annulus(geoForm, engine);
      case ID.Ellipsoid:
        return ellipsoid(geoForm, engine);
        // CPD-ON
      case ID.RegularPolygon:
        return regularPolygon(geoForm, engine);
      case ID.Sphere:
        return sphere(geoForm, engine);
      case ID.Torus:
        return torus(geoForm, engine);
      case ID.DiskSegment:
        return diskSegment(geoForm, engine);
      case ID.StadiumShape:
      case ID.CapsuleShape:
        // in the plane a capsule is a stadium
        return stadiumShape(geoForm, engine);
      case ID.EmptyRegion:
        return RegionPrimitives.emptyRegionMeasure(geoForm);
      case ID.Parallelogram: {
        RegionPrimitives.ParallelogramSpec spec = RegionPrimitives.parseParallelogram(geoForm);
        return spec == null ? F.NIL : RegionPrimitives.parallelogramArea(spec, engine);
      }
      case ID.HalfPlane:
      case ID.InfinitePlane:
      case ID.HalfSpace:
      case ID.FullRegion:
        // an unbounded two dimensional region has infinite area
        return F.CInfinity;
    }
    return F.NIL;
  }

  /**
   * The area <code>rx*ry*(theta - Sin(theta))/2</code> which the chord cuts off the disk. For an
   * angle running backwards the segment is not defined.
   */
  private static IExpr diskSegment(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.DiskSegmentSpec spec = RegionPrimitives.parseDiskSegment(geoForm, engine);
    if (spec == null) {
      return F.NIL;
    }
    if (spec.angle.isNegativeResult()) {
      return S.Undefined;
    }
    return engine.evaluate(F.Times(F.C1D2, spec.rx, spec.ry, //
        F.Subtract(spec.angle, F.Sin(spec.angle))));
  }

  /** The rectangle <code>2*r*d</code> plus the two semicircular caps <code>Pi*r^2</code>. */
  private static IExpr stadiumShape(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.StadiumSpec spec = RegionPrimitives.parsePlanarStadium(geoForm);
    if (spec == null) {
      return F.NIL;
    }
    return engine.evaluate(F.Plus(//
        F.Times(F.C2, spec.radius, RegionPrimitives.distance(spec.p1, spec.p2, engine)), //
        F.Times(S.Pi, F.Sqr(spec.radius))));
  }

  /**
   * The area of the sector of an annulus is <code>theta/2*(rOuter^2 - rInner^2)</code>, which is
   * <code>Pi*(rOuter^2 - rInner^2)</code> for the full annulus.
   */
  private static IExpr annulus(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.AnnulusSpec spec = RegionPrimitives.parseAnnulus(geoForm, engine);
    if (spec == null) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.C1D2, spec.angle, //
        F.Subtract(F.Sqr(spec.outerRadius), F.Sqr(spec.innerRadius))));
  }

  /** The surface of a torus is <code>4*Pi^2*major*minor</code>. */
  private static IExpr torus(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.TorusSpec spec = RegionPrimitives.parseTorus(geoForm, engine);
    if (spec == null) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.C4, F.Sqr(S.Pi), spec.major, spec.minor));
  }

  /** A two dimensional simplex is the triangle through its three corner points. */
  private static IExpr simplex(IAST geoForm, EvalEngine engine) {
    IAST vertices = RegionPrimitives.verticesOfSimplex(geoForm);
    return vertices.isNIL() ? F.NIL : RegionPrimitives.polygonArea(vertices, engine);
  }

  private static IExpr disk(IAST geoForm, EvalEngine engine) {
    if (geoForm.argSize() == 0) {
      return S.Pi;
    }
    RegionPrimitives.DiskSpec spec = RegionPrimitives.parseDisk(geoForm);
    if (spec == null) {
      return F.NIL;
    }
    IExpr r1 = spec.r1;
    IExpr r2 = spec.r2;
    if (spec.t1 != null) {
      IExpr t1 = spec.t1;
      IExpr t2 = spec.t2;
      return
      // [$ (r1*r2*Min(Pi, Abs(-t1+t2)/2)) $]
      F.Times(r1, r2, F.Min(S.Pi, F.Times(F.C1D2, F.Abs(F.Plus(F.Negate(t1), t2))))); // $$;
    }
    return F.Times(S.Pi, r1, r2);
  }

  /** The product of the side lengths of an axis aligned box. */
  private static IExpr rectangle(IAST geoForm, EvalEngine engine) {
    IAST corners = RegionPrimitives.boxCorners(geoForm);
    if (corners.isNIL()) {
      return F.NIL;
    }
    IAST lower = (IAST) corners.arg1();
    IAST upper = (IAST) corners.arg2();
    return engine.evaluate(F.Abs(F.Times(F.Subtract(upper.arg1(), lower.arg1()),
        F.Subtract(upper.arg2(), lower.arg2()))));
  }

  private static IExpr triangle(IAST geoForm, EvalEngine engine) {
    if (geoForm.argSize() == 0) {
      // the default triangle {{0,0},{1,0},{0,1}}
      return F.C1D2;
    }
    if (geoForm.argSize() == 1 && geoForm.arg1().isList3()) {
      return RegionPrimitives.polygonArea((IAST) geoForm.arg1(), engine);
    }
    return F.NIL;
  }

  /**
   * The area of a <code>Polygon</code> in any of its forms: a single boundary
   * <code>Polygon({p1, ..., pn})</code>, several disjoint components
   * <code>Polygon({poly1, poly2, ...})</code>, or components with holes cut out of them,
   * <code>Polygon(outer -> holes)</code>.
   */
  private static IExpr polygon(IAST geoForm, EvalEngine engine) {
    if (geoForm.argSize() != 1) {
      return F.NIL;
    }
    IExpr spec = geoForm.arg1();
    if (spec.isRuleAST()) {
      IExpr outer = boundaryArea(spec.first(), engine);
      IExpr holes = boundaryArea(spec.second(), engine);
      if (outer.isNIL() || holes.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Subtract(outer, holes));
    }
    return boundaryArea(spec, engine);
  }

  /** The area enclosed by one boundary, or the summed area of a list of boundaries. */
  private static IExpr boundaryArea(IExpr spec, EvalEngine engine) {
    return RegionPrimitives.sumOverBoundaries(spec,
        list -> RegionPrimitives.polygonArea(list, engine), engine);
  }

  private static @AllowNIL IExpr ellipsoid(IAST geoForm, EvalEngine engine) {
    if (geoForm.argSize() == 2 && geoForm.arg1().isVector() == 2) {
      IExpr axes = RegionPrimitives.ellipsoidAxesProduct(geoForm.arg2(), 2, engine);
      if (axes.isPresent()) {
        return F.Times(S.Pi, axes);
      }
    }
    return F.NIL;
  }

  /** <code>n/2 * Sin(2*Pi/n) * r^2</code> for the regular <code>n</code>-gon of circumradius r. */
  private static IExpr regularPolygon(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.RegularPolygonSpec spec = RegionPrimitives.parseRegularPolygon(geoForm);
    if (spec == null) {
      return F.NIL;
    }
    if (spec.n.isOne() || spec.n.equals(F.C2)) {
      // no polygon
      return S.Undefined;
    }
    return engine.evaluate(F.Times(F.C1D2, spec.n, //
        F.Sin(F.Times(F.C2Pi, F.Power(spec.n, F.CN1))), F.Sqr(spec.radius)));
  }

  /** The surface <code>4*Pi*r^2</code> of the two dimensional sphere in three dimensions. */
  private static IExpr sphere(IAST geoForm, EvalEngine engine) {
    IExpr r = geoForm.argSize() >= 2 ? geoForm.arg2() : F.C1;
    return engine.evaluate(F.Times(F.C4, S.Pi, F.Sqr(r)));
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, RegionPrimitives.MEASURE_OPTION_KEYS,
        RegionPrimitives.MEASURE_OPTION_DEFAULTS);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // Area(reg) and Area({x1,...,xn}, {s,smin,smax}, {t,tmin,tmax}, chart)
    return ARGS_1_4;
  }
}
