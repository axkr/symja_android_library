package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.MeshFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.AffineFlat;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

public class RegionNearest extends AbstractFunctionEvaluator {

  /**
   * Is <code>region</code> plainly no region? A symbol left after evaluation has no value, so it
   * is no region either. Regions which this function can't handle yet, like an
   * <code>ImplicitRegion</code>, aren't rejected.
   */
  private static boolean isNoRegion(IExpr region) {
    return region.isSymbol() || RegionQ.isNoRegion(region);
  }

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.isAST1()) {
      if (isNoRegion(RegionPrimitives.unwrapRegion(ast.arg1()))) {
        // A correctly specified region expected at position `1` of `2`.
        return Errors.printMessage(S.RegionNearest, "regp", F.list(F.C1, ast), engine);
      }
      return engine.evaluate(F.RegionNearestFunction(ast.arg1()));
    }
    if (ast.argSize() != 2) {
      return F.NIL;
    }

    IExpr arg1 = RegionPrimitives.unwrapRegion(ast.arg1());
    IExpr p = ast.arg2();
    if (arg1.isAST(S.ImplicitRegion, 3)) {
      return implicitNearest((IAST) arg1, p, engine);
    }
    arg1 = MeshFunctions.normalizeRegion(arg1);

    if (arg1.isAST() && p.isList()) {
      IAST reg = RegionPrimitives.roundForm((IAST) arg1, engine);
      IExpr head = reg.head();

      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Point:
            return pointNearest(reg, p, engine);
          case ID.Line:
            return lineNearest(reg, p, engine);
          case ID.Circle:
          case ID.Sphere:
            return ballNearest(reg, p, engine, true);
          case ID.Disk:
          case ID.Ball:
            return ballNearest(reg, p, engine, false);
          case ID.Ellipsoid:
            return ellipsoidNearest(reg, p, engine);
          case ID.Rectangle:
          case ID.Cuboid:
            return boxNearest(reg, p, engine);
          case ID.Parallelogram:
          case ID.Parallelepiped: {
            IAST box = RegionPrimitives.axisBox(reg);
            return box.isPresent() ? boxNearest(box, p, engine) : F.NIL;
          }
          case ID.Triangle:
          case ID.Polygon:
            return polygonNearest(reg, p, engine);
          case ID.Simplex:
          case ID.Tetrahedron: {
            IAST corners = RegionPrimitives.tetrahedronCorners(reg);
            if (corners.isPresent()) {
              return tetrahedronNearest(corners, p, engine, false);
            }
            return reg.isAST(S.Simplex) ? simplexNearest(reg, p, engine) : F.NIL;
          }
          case ID.BooleanRegion:
            return combinationNearest(reg, p, engine);
          case ID.InfiniteLine:
          case ID.InfinitePlane: {
            AffineFlat flat = AffineFlat.parse(reg, engine);
            return flat == null ? F.NIL : flat.nearest(p, engine);
          }
        }
      }
    }
    if (isNoRegion(arg1)) {
      // A correctly specified region expected at position `1` of `2`.
      return Errors.printMessage(S.RegionNearest, "regp", F.list(F.C1, ast), engine);
    }
    return F.NIL;
  }

  /**
   * The point of <code>ImplicitRegion(cond, {x1, x2, ...})</code> nearest to a point of machine
   * numbers: the point itself if it meets the condition, otherwise the numeric minimum of the
   * squared distance under the condition.
   *
   * @return <code>F.NIL</code> if the point is not one of machine numbers or the minimum isn't found
   */
  static IExpr implicitNearest(IAST region, IExpr p, EvalEngine engine) {
    IExpr variables = region.arg2();
    if (!variables.isList() || !p.isList() || p.argSize() != variables.argSize()
        || !((IAST) p).forAll(x -> x.isReal()) || !((IAST) p).exists(x -> x.isInexactNumber())
        || !((IAST) variables).forAll(x -> x.isVariable())) {
      return F.NIL;
    }
    IExpr condition = region.arg1();
    IASTAppendable rules = F.ListAlloc(p.argSize());
    for (int i = 1; i <= p.argSize(); i++) {
      rules.append(F.Rule(variables.getAt(i), p.getAt(i)));
    }
    if (engine.evalTrue(F.subst(condition, rules))) {
      return p;
    }
    IExpr distance = F.Total(F.Sqr(F.Subtract(variables, p)));
    IExpr minimum = engine.evalQuiet(F.NMinimize(F.list(distance, condition), variables));
    if (!minimum.isList2() || !minimum.second().isListOfRules()) {
      return F.NIL;
    }
    IExpr nearest = engine.evaluate(F.subst(variables, (IAST) minimum.second()));
    if (!nearest.isList() || !((IAST) nearest).forAll(x -> x.isReal())) {
      return F.NIL;
    }
    return polishOnBoundary(condition, (IAST) variables, p, (IAST) nearest, engine);
  }

  /**
   * The nearest point found by the numeric search, refined by Newton's method on the conditions of
   * a minimum on the boundary <code>g == 0</code> of a single comparison <code>lhs op rhs</code>:
   * <code>x - p == lambda grad(g)</code>. The search point is kept if the refinement fails or moves
   * away from it.
   */
  private static IExpr polishOnBoundary(IExpr condition, IAST variables, IExpr p, IAST nearest,
      EvalEngine engine) {
    if (!condition.isAST(S.Equal, 3) && !condition.isAST(S.LessEqual, 3)
        && !condition.isAST(S.Less, 3) && !condition.isAST(S.GreaterEqual, 3)
        && !condition.isAST(S.Greater, 3)) {
      return nearest;
    }
    IExpr g = F.Subtract(condition.first(), condition.second());
    IExpr lambda = F.Dummy("lambda");
    IASTAppendable rules = F.ListAlloc(variables.argSize());
    for (int i = 1; i <= variables.argSize(); i++) {
      rules.append(F.Rule(variables.get(i), nearest.get(i)));
    }
    IExpr gradient = engine.evaluate(F.D(g, F.List(variables)));
    IExpr gradientAt = engine.evaluate(F.subst(gradient, rules));
    IExpr norm2 = engine.evaluate(F.Dot(gradientAt, gradientAt));
    if (!norm2.isReal() || norm2.isZero()) {
      return nearest;
    }
    IExpr lambda0 =
        engine.evaluate(F.Divide(F.Dot(F.Subtract(nearest, p), gradientAt), norm2));
    IASTAppendable equations = F.ListAlloc(variables.argSize() + 1);
    IASTAppendable specs = F.ListAlloc(variables.argSize() + 1);
    for (int i = 1; i <= variables.argSize(); i++) {
      equations.append(F.Equal(
          F.Subtract(F.Subtract(variables.get(i), p.getAt(i)), F.Times(lambda, gradient.getAt(i))),
          F.C0));
      specs.append(F.List(variables.get(i), nearest.get(i)));
    }
    equations.append(F.Equal(g, F.C0));
    specs.append(F.List(lambda, lambda0));
    IASTAppendable findRoot = F.ast(S.FindRoot, 2);
    findRoot.append(equations);
    findRoot.append(specs);
    IExpr root = FindRoot.rootsOnly(() -> engine.evalQuiet(findRoot));
    if (!root.isListOfRules()) {
      return nearest;
    }
    IExpr polished = engine.evaluate(F.subst(variables, (IAST) root));
    if (!polished.isList() || !((IAST) polished).forAll(x -> x.isReal())) {
      return nearest;
    }
    double moved = engine.evaluate(F.Norm(F.Subtract(polished, nearest))).evalfNaN();
    return moved < 1.0e-4 ? polished : nearest;
  }

  private IExpr pointNearest(IAST reg, IExpr p, EvalEngine engine) {
    IAST pts = RegionPrimitives.multiPoints(reg);
    if (pts.isPresent()) {
      IExpr bestPoint = F.NIL;
      IExpr minDist2 = F.NIL;
      for (int i = 1; i <= pts.argSize(); i++) {
        IExpr currentPt = pts.get(i);
        IExpr dist2 = engine.evaluate(F.Total(F.Sqr(F.Subtract(p, currentPt))));
        if (minDist2.isNIL()) {
          minDist2 = dist2;
          bestPoint = currentPt;
        } else {
          IExpr isLess = engine.evaluate(F.Less(dist2, minDist2));
          if (isLess.isTrue()) {
            minDist2 = dist2;
            bestPoint = currentPt;
          }
        }
      }
      return bestPoint;
    }
    if (reg.argSize() == 1 && reg.arg1().isList() && reg.arg1().argSize() > 0) {
      return reg.arg1();
    }
    return F.NIL;
  }

  /**
   * The point of the sector <code>Disk(c, r, {t1, t2})</code> or the arc
   * <code>Circle(c, r, {t1, t2})</code> nearest to <code>p</code>. In the directions between the
   * angles the arc decides; in the other directions the nearest point lies on one of the two radii,
   * or is one of the two end points of the arc.
   */
  private @AllowNIL IExpr sectorNearest(IAST reg, IExpr p, EvalEngine engine,
      boolean isBoundaryOnly) {
    RegionPrimitives.DiskSpec spec = RegionPrimitives.parseDisk(reg);
    if (spec == null || !spec.r1.equals(spec.r2) || !p.isList2()) {
      return F.NIL;
    }
    IExpr member = engine.evaluate(F.RegionMember(reg, p));
    if (member.isTrue()) {
      return p;
    }
    if (!member.isFalse()) {
      return F.NIL;
    }
    IExpr distance = engine.evaluate(F.Norm(F.Subtract(p, spec.center)));
    if (!distance.isZero()) {
      // the sector of the same angles which reaches as far as the point
      IExpr inDirection = engine.evaluate(F.RegionMember(F.ternaryAST3(S.Disk, spec.center,
          F.Times(F.C2, distance), F.list(spec.t1, spec.t2)), p));
      if (inDirection.isTrue()) {
        return engine.evaluate(F.Plus(spec.center,
            F.Times(F.Divide(spec.r1, distance), F.Subtract(p, spec.center))));
      }
      if (!inDirection.isFalse()) {
        return F.NIL;
      }
    }
    IAST start = arcPoint(spec, spec.t1, engine);
    IAST end = arcPoint(spec, spec.t2, engine);
    return isBoundaryOnly ? pointNearest(F.Point(F.list(start, end)), p, engine)
        : nearestOnPolyline(F.list(start, spec.center, end), false, p, engine);
  }

  private static IAST arcPoint(RegionPrimitives.DiskSpec spec, IExpr angle, EvalEngine engine) {
    return (IAST) engine.evaluate(F.Plus(spec.center,
        F.list(F.Times(spec.r1, F.Cos(angle)), F.Times(spec.r1, F.Sin(angle)))));
  }

  /**
   * The nearest point of a union is the nearest one of the points of its parts. The nearest point
   * of an intersection is known if the nearest point of a part belongs to all the other parts.
   */
  private static @AllowNIL IExpr combinationNearest(IAST reg, IExpr p, EvalEngine engine) {
    boolean union = BooleanRegions.isJunction(reg, S.Or);
    if (!union && !BooleanRegions.isJunction(reg, S.And)) {
      return F.NIL;
    }
    IAST parts = (IAST) reg.arg2();
    IASTAppendable points = F.ListAlloc(parts.argSize());
    for (IExpr part : parts) {
      IExpr nearest = engine.evaluate(F.binaryAST2(S.RegionNearest, part, p));
      if (!nearest.isList()) {
        if (union) {
          return F.NIL;
        }
        continue;
      }
      if (!union && parts.forAll(x -> x == part
          || engine.evaluate(F.RegionMember(x, nearest)).isTrue())) {
        return nearest;
      }
      points.append(nearest);
    }
    return union ? closest(points, p, engine) : F.NIL;
  }

  /** The nearest point of a simplex with up to three corners: a point, a segment or a triangle. */
  private @AllowNIL IExpr simplexNearest(IAST reg, IExpr p, EvalEngine engine) {
    IAST corners = RegionPrimitives.verticesOfSimplex(reg);
    if (corners.isNIL()) {
      return F.NIL;
    }
    switch (corners.argSize()) {
      case 1:
        return pointNearest(F.unaryAST1(S.Point, corners), p, engine);
      case 2:
        return lineNearest(F.Line(corners), p, engine);
      case 3:
        return polygonNearest(F.Triangle(corners), p, engine);
      default:
        return F.NIL;
    }
  }

  /**
   * The nearest point of a solid tetrahedron: the point itself inside, otherwise the closest one of
   * the nearest points of the four faces.
   *
   * @param boundary find the nearest point of the surface, also for a point inside
   */
  static @AllowNIL IExpr tetrahedronNearest(IAST corners, IExpr p, EvalEngine engine,
      boolean boundary) {
    if (!p.isList3()) {
      return F.NIL;
    }
    if (!boundary) {
      IExpr inside = engine.evaluate(F.RegionMember(F.unaryAST1(S.Simplex, corners), p));
      if (inside.isTrue()) {
        return p;
      }
    }
    IASTAppendable points = F.ListAlloc(4);
    for (int i = 1; i <= 4; i++) {
      IExpr point = planarNearest(S.Triangle, corners.splice(i), p, engine);
      if (!point.isPresent()) {
        return F.NIL;
      }
      points.append(point);
    }
    IExpr nearest = closest(points, p, engine);
    // the coordinates of the regular tetrahedron are nested sums of square roots
    return nearest.isPresent() && nearest.isNumericFunction(true)
        && !nearest.isFree(IExpr::isSqrt, true) ? engine.evaluate(F.Together(F.Expand(nearest)))
            : nearest;
  }

  /** The point of the list which is closest to <code>p</code>. */
  private static @AllowNIL IExpr closest(IAST points, IExpr p, EvalEngine engine) {
    IExpr best = F.NIL;
    IExpr minimum = F.NIL;
    for (IExpr point : points) {
      IExpr distance = engine.evaluate(F.Total(F.Sqr(F.Subtract(p, point))));
      IExpr less =
          minimum.isNIL() ? S.True : engine.evaluate(F.Less(distance, minimum));
      if (less.isTrue()) {
        minimum = distance;
        best = point;
      } else if (!less.isFalse()) {
        return F.NIL;
      }
    }
    return best;
  }

  /**
   * The nearest point of <code>Ellipsoid(c, {r1, ..., rn})</code>: the ellipse in the plane, the
   * ball for equal semi-axes, and in higher dimensions for machine numbers.
   */
  private @AllowNIL IExpr ellipsoidNearest(IAST reg, IExpr p, EvalEngine engine) {
    if (reg.argSize() != 2 || !reg.arg1().isList() || !reg.arg2().isList()
        || reg.arg2().isListOfLists() || reg.arg1().argSize() != reg.arg2().argSize()
        || p.argSize() != reg.arg1().argSize()) {
      return F.NIL;
    }
    IAST axes = (IAST) reg.arg2();
    if (axes.argSize() == 2) {
      return ballNearest(F.Disk((IAST) reg.arg1(), axes), p, engine, false);
    }
    if (axes.argSize() > 0 && axes.forAll(r -> r.equals(axes.arg1()))) {
      return ballNearest(F.binaryAST2(S.Ball, reg.arg1(), axes.arg1()), p, engine, false);
    }
    IExpr inside = engine.evaluate(F.RegionMember(reg, p));
    if (inside.isTrue()) {
      return p;
    }
    return inside.isFalse() ? EllipseBoundary.nearestFromOutside((IAST) reg.arg1(), axes, (IAST) p)
        : F.NIL;
  }

  private IExpr ballNearest(IAST reg, IExpr p, EvalEngine engine, boolean isBoundaryOnly) {
    if (reg.argSize() == 3) {
      return sectorNearest(reg, p, engine, isBoundaryOnly);
    }
    RegionPrimitives.BallSpec ball = RegionPrimitives.parseBall(reg);
    IExpr c = ball.center;
    IExpr r = ball.radius;

    if (r.isList()) {
      if (!EllipseBoundary.isEllipse(reg)) {
        return F.NIL;
      }
      if (!isBoundaryOnly) {
        IExpr inside = engine.evaluate(F.RegionMember(reg, p));
        if (!inside.isFalse()) {
          return inside.isTrue() ? p : F.NIL;
        }
      }
      return EllipseBoundary.nearest(reg, p, engine);
    }

    if (c.isList() && c.argSize() == ((IAST) p).argSize()) {
      IExpr v = engine.evaluate(F.Subtract(p, c));
      IExpr dist2 = engine.evaluate(F.Total(F.Sqr(v)));

      if (!isBoundaryOnly) {
        IExpr isInside = engine.evaluate(F.LessEqual(dist2, F.Sqr(r)));
        if (isInside.isTrue() || dist2.isZero()) {
          // the center belongs to the region, whatever the radius is
          return p;
        }
      }

      if (dist2.isZero()) {
        // all points of the circle are nearest, the first axis is chosen
        return c.argSize() > 0
            ? engine.evaluate(((IAST) c).setAtCopy(1, F.Plus(c.first(), r)))
            : F.NIL;
      }

      IExpr dist = engine.evaluate(F.Sqrt(dist2));
      IExpr scale = engine.evaluate(F.Divide(r, dist));
      return engine.evaluate(F.Plus(c, F.Times(scale, v)));
    }
    return F.NIL;
  }

  private IExpr boxNearest(IAST reg, IExpr p, EvalEngine engine) {
    IExpr[] corners = SignedRegionDistance.boxCorners(reg, engine);
    IExpr min = corners[0];
    IExpr max = corners[1];

    if (min.isList() && max.isList() && p.argSize() == ((IAST) min).argSize()) {
      IAST pL = (IAST) p;
      IAST minL = (IAST) min;
      IAST maxL = (IAST) max;

      IASTAppendable res = F.ListAlloc(pL.argSize());
      for (int i = 1; i <= pL.argSize(); i++) {
        IExpr clamped = engine.evaluate(F.Max(minL.get(i), F.Min(maxL.get(i), pL.get(i))));
        res.append(clamped);
      }
      return res;
    }
    return F.NIL;
  }

  private IExpr lineNearest(IAST reg, IExpr p, EvalEngine engine) {
    if (reg.argSize() == 1 && reg.arg1().isList()) {
      IAST pts = (IAST) reg.arg1();
      if (pts.argSize() >= 2) {
        return nearestOnPolyline(pts, false, p, engine);
      }
    }
    return F.NIL;
  }

  /**
   * The closest projection of <code>p</code> onto the segments between consecutive points of
   * <code>pts</code>.
   *
   * @param pts the vertices
   * @param closed if <code>true</code> the segment from the last back to the first point is
   *        included (a polygon boundary)
   * @param p the point
   * @param engine the evaluation engine
   * @return the nearest point, or {@link F#NIL} if the distances can't be compared
   */
  private static @AllowNIL IExpr nearestOnPolyline(IAST pts, boolean closed, IExpr p, EvalEngine engine) {
    int n = pts.argSize();
    int segments = closed ? n : n - 1;
    IExpr bestPoint = F.NIL;
    IExpr minDist2 = F.NIL;
    for (int i = 1; i <= segments; i++) {
      IExpr v = pts.get(i);
      IExpr w = pts.get(i % n + 1);
      IExpr proj = closestPointOnSegment(p, v, w, engine);
      IExpr dist2 = engine.evaluate(F.Total(F.Sqr(F.Subtract(p, proj))));
      if (minDist2.isNIL()) {
        minDist2 = dist2;
        bestPoint = proj;
      } else {
        IExpr isLess = engine.evaluate(F.Less(dist2, minDist2));
        if (isLess.isTrue()) {
          minDist2 = dist2;
          bestPoint = proj;
        } else if (!isLess.isFalse()) {
          return F.NIL;
        }
      }
    }
    return bestPoint;
  }

  private @AllowNIL IExpr polygonNearest(IAST reg, IExpr p, EvalEngine engine) {
    IAST pts = RegionPrimitives.vertices(reg);
    if (pts.argSize() < 3 || !pts.forAll(v -> v.isList() && v.argSize() == p.argSize()
        && !v.isListOfLists())) {
      return F.NIL;
    }
    if (p.argSize() == 3) {
      return planarNearest(reg.head(), pts, p, engine);
    }
    IExpr isMem = engine.evaluate(F.RegionMember(reg, p));
    if (isMem.isTrue()) {
      return p;
    }
    return isMem.isFalse() ? nearestOnPolyline(pts, true, p, engine) : F.NIL;
  }

  /**
   * The nearest point of a triangle or polygon which lies in a plane in space: the foot of the
   * perpendicular if it lies inside, otherwise a point of the boundary.
   */
  private static @AllowNIL IExpr planarNearest(IExpr head, IAST pts, IExpr p, EvalEngine engine) {
    IExpr normal = F.NIL;
    for (int i = 3; i < pts.size() && normal.isNIL(); i++) {
      IExpr cross = engine.evaluate(F.Cross(F.Subtract(pts.arg2(), pts.arg1()),
          F.Subtract(pts.get(i), pts.arg1())));
      if (!cross.isList3()) {
        return F.NIL;
      }
      if (!((IAST) cross).forAll(IExpr::isZero)) {
        normal = cross;
      }
    }
    if (normal.isPresent()) {
      IExpr offset = engine.evaluate(F.Divide(F.Dot(F.Subtract(p, pts.arg1()), normal),
          F.Dot(normal, normal)));
      IExpr foot = engine.evaluate(F.Subtract(p, F.Times(offset, normal)));
      // seen along the axis closest to the normal, the polygon stays a polygon
      int drop = 1;
      double largest = -1.0;
      for (int i = 1; i <= 3; i++) {
        double size = Math.abs(((IAST) normal).get(i).evalfNaN());
        if (Double.isNaN(size)) {
          return F.NIL;
        }
        if (size > largest) {
          largest = size;
          drop = i;
        }
      }
      final int axis = drop;
      IExpr isMem = foot.isList3() ? engine.evaluate(F.RegionMember(
          F.unaryAST1(head, pts.map(v -> ((IAST) v).splice(axis))), ((IAST) foot).splice(axis)))
          : F.NIL;
      if (isMem.isTrue()) {
        return foot;
      }
      if (!isMem.isFalse()) {
        return F.NIL;
      }
    }
    return nearestOnPolyline(pts, true, p, engine);
  }

  private static IExpr closestPointOnSegment(IExpr p, IExpr v, IExpr w, EvalEngine engine) {
    IExpr diff = engine.evaluate(F.Subtract(w, v));
    IExpr l2 = engine.evaluate(F.Total(F.Sqr(diff)));
    if (l2.isZero())
      return v;

    IExpr dot = engine.evaluate(F.Dot(F.Subtract(p, v), diff));
    IExpr t = engine.evaluate(F.Max(F.C0, F.Min(F.C1, F.Divide(dot, l2))));

    return engine.evaluate(F.Plus(v, F.Times(t, diff)));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }
}
