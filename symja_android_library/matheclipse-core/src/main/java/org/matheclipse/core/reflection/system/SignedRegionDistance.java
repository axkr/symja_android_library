package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

public class SignedRegionDistance extends AbstractFunctionEvaluator {
  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() != 2)
      return F.NIL;
    if (RegionQ.isNoRegion(ast.arg1())) {
      return RegionQ.checkRegion(S.SignedRegionDistance, ast.arg1(), engine);
    }
    IExpr arg1 = RegionPrimitives.unwrapRegion(ast.arg1());
    IExpr p = ast.arg2();
    if (isListOfPoints(p)) {
      return arg1.isAST() ? mapPoints(ast, engine) : F.NIL;
    }
    if (arg1.isAST()) {
      IAST reg = RegionPrimitives.roundForm((IAST) arg1, engine);
      IExpr head = reg.head();
      if (isWrongDimension(S.SignedRegionDistance, reg, p, engine)) {
        return F.NIL;
      }
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Disk:
            if (reg.argSize() == 3) {
              return sectorDistance(reg, p, engine);
            }
            return ballDistance(reg, p, engine, true);
          case ID.Ball:
            return ballDistance(reg, p, engine, true);
          case ID.Rectangle:
          case ID.Cuboid:
            return boxDistance(reg, p, engine, true);
          case ID.Triangle:
            return p.isList2() ? triangleDistance(reg, p, engine)
                : thinDistance(reg, p, engine);
          case ID.Polygon:
            return p.isList2() ? polygonDistance(reg, p, engine)
                : thinDistance(reg, p, engine);
          case ID.Parallelogram:
            return p.isList2() ? parallelogramDistance(reg, p, engine)
                : thinDistance(reg, p, engine);
          case ID.RegularPolygon:
            if (p.isList2()) {
              IExpr vertices = RegionMember.regularPolygonVertices(reg, engine);
              return vertices.isList() ? polygonDistance(F.Polygon(vertices), p, engine) : F.NIL;
            }
            return F.NIL;
          case ID.Simplex:
            if (p.isList2() && reg.argSize() == 1 && reg.arg1().isList()
                && reg.arg1().argSize() == 3 && ((IAST) reg.arg1()).forAll(IExpr::isList2)) {
              return triangleDistance(F.Triangle((IAST) reg.arg1()), p, engine);
            }
            return RegionPrimitives.tetrahedronCorners(reg).isPresent()
                ? tetrahedronDistance(reg, p, engine)
                : thinDistance(reg, p, engine);
          case ID.Tetrahedron:
            return tetrahedronDistance(reg, p, engine);
          case ID.Interval:
            return intervalDistance(reg, p, engine);
          case ID.Annulus:
            return annulusDistance(reg, p, engine);
          case ID.HalfPlane:
            return halfPlaneDistance(reg, p, engine);
          case ID.Ellipsoid:
            if (reg.argSize() == 2 && reg.arg1().isList2() && reg.arg2().isList2() && p.isList2()) {
              // an axis-parallel ellipse
              return ballDistance(F.Disk((IAST) reg.arg1(), reg.arg2()), p, engine, true);
            }
            return F.NIL;
          case ID.Cylinder:
          case ID.Cone:
            return axisRegionDistance(reg, p, engine);
        }
      }
      return thinDistance(reg, p, engine);
    }
    return F.NIL;
  }

  /** Whether <code>p</code> is a non-empty list of lists. */
  static boolean isListOfPoints(IExpr p) {
    return p.isList() && p.argSize() > 0 && ((IAST) p).forAll(x -> x.isList());
  }

  /**
   * The distances of the points in the second argument of <code>ast</code>.
   *
   * @return {@link F#NIL} if one of them isn't determined
   */
  static @AllowNIL IExpr mapPoints(IAST ast, EvalEngine engine) {
    IAST points = (IAST) ast.arg2();
    IASTAppendable distances = F.ListAlloc(points.argSize());
    for (IExpr point : points) {
      IExpr distance = engine.evaluate(F.binaryAST2(ast.head(), ast.arg1(), point));
      if (distance.has(ast.head())) {
        return F.NIL;
      }
      distances.append(distance);
    }
    return distances;
  }

  /**
   * Whether <code>p</code> is a number, or a vector of numbers whose length isn't the dimension of
   * the space of the region. A message is printed in that case.
   *
   * @param symbol the function which owns the message
   */
  static boolean isWrongDimension(ISymbol symbol, IAST reg, IExpr p, EvalEngine engine) {
    final int dimension =
        reg.isAST(S.Interval) ? 1 : RegionEmbeddingDimension.getEmbeddingDimension(reg);
    if (dimension < 1) {
      return false;
    }
    if (p.isReal() || (dimension > 1 && p.isList() && p.argSize() > 0 && p.argSize() != dimension
        && ((IAST) p).forAll(IExpr::isReal))) {
      // `1` should be a real-valued point or list of points in dimension `2`.
      Errors.printMessage(symbol, "realnl", F.list(p, F.ZZ(dimension)), engine);
      return true;
    }
    return false;
  }

  /**
   * A region without inner points, like a circle or a triangle in space, has the ordinary
   * distance.
   */
  private static @AllowNIL IExpr thinDistance(IAST reg, IExpr p, EvalEngine engine) {
    int dimension = RegionEmbeddingDimension.getEmbeddingDimension(reg);
    if (!reg.isAST(S.EmptyRegion, 2)) {
      int regionDimension = RegionDimension.getRegionDimension(reg);
      if (dimension < 1 || regionDimension < 0 || regionDimension >= dimension) {
        return F.NIL;
      }
    }
    IExpr distance = engine.evaluate(F.binaryAST2(S.RegionDistance, reg, p));
    return distance.has(S.RegionDistance) ? F.NIL : distance;
  }

  /** The distance to a solid tetrahedron, negative inside. */
  private static @AllowNIL IExpr tetrahedronDistance(IAST reg, IExpr p, EvalEngine engine) {
    IAST corners = RegionPrimitives.tetrahedronCorners(reg);
    if (corners.isNIL()) {
      return F.NIL;
    }
    IExpr nearest = RegionNearest.tetrahedronNearest(corners, p, engine, true);
    IExpr inside = engine.evaluate(F.RegionMember(reg, p));
    if (nearest.isNIL() || !inside.isTrue() && !inside.isFalse()) {
      return F.NIL;
    }
    IExpr distance = F.Norm(F.Subtract(p, nearest));
    return engine.evaluate(inside.isTrue() ? F.Negate(distance) : distance);
  }

  /**
   * The distance to the boundary of a sector, the arc and the two radii at its ends, negative
   * inside.
   */
  private static @AllowNIL IExpr sectorDistance(IAST reg, IExpr p, EvalEngine engine) {
    IExpr inside = engine.evaluate(F.RegionMember(reg, p));
    if (inside.isFalse()) {
      IExpr distance = engine.evaluate(F.binaryAST2(S.RegionDistance, reg, p));
      return distance.has(S.RegionDistance) ? F.NIL : distance;
    }
    RegionPrimitives.DiskSpec spec = RegionPrimitives.parseDisk(reg);
    if (!inside.isTrue() || spec == null || !spec.r1.equals(spec.r2)
        || !engine.evaluate(F.Less(F.Subtract(spec.t2, spec.t1), F.C2Pi)).isTrue()) {
      return F.NIL;
    }
    IExpr center = spec.center;
    IExpr r = spec.r1;
    IExpr arc = F.Subtract(r, F.Norm(F.Subtract(p, center)));
    IExpr start = engine.evaluate(F.Plus(center,
        F.list(F.Times(r, F.Cos(spec.t1)), F.Times(r, F.Sin(spec.t1)))));
    IExpr end = engine.evaluate(F.Plus(center,
        F.list(F.Times(r, F.Cos(spec.t2)), F.Times(r, F.Sin(spec.t2)))));
    return engine.evaluate(F.Negate(F.Min(arc, distanceToSegment(p, center, start, engine),
        distanceToSegment(p, center, end, engine))));
  }

  public static IExpr ballDistance(IAST reg, IExpr p, EvalEngine engine, boolean signed) {
    IExpr head = reg.head();
    RegionPrimitives.BallSpec ball = RegionPrimitives.parseBall(reg);
    IExpr c = ball.center;
    IExpr r = ball.radius;
    if (r.isList()) {
      boolean boundary = head == S.Circle || head == S.Sphere;
      IExpr inside = boundary ? S.False : engine.evaluate(F.RegionMember(reg, p));
      if (inside.isTrue() && !signed) {
        return F.C0;
      }
      if (!EllipseBoundary.isEllipse(reg) || !inside.isTrue() && !inside.isFalse()) {
        return F.NIL;
      }
      IExpr distance = EllipseBoundary.distance(reg, p, engine);
      return inside.isTrue() && distance.isPresent() ? engine.evaluate(F.Negate(distance))
          : distance;
    }
    if (c.isList()) {
      IExpr dist = engine.evaluate(F.Norm(F.Subtract(p, c)));
      if (head == S.Circle || head == S.Sphere) {
        return engine.evaluate(F.Abs(F.Subtract(dist, r)));
      }
      if (signed) {
        return engine.evaluate(F.Subtract(dist, r));
      } else {
        return engine.evaluate(F.Max(F.C0, F.Subtract(dist, r)));
      }
    }
    return F.NIL;
  }

  /**
   * The lower and upper corner of <code>Rectangle(...)</code> or <code>Cuboid(...)</code>: the unit
   * box for no arguments, <code>{p, p+1}</code> for one point, and the first two arguments
   * otherwise.
   *
   * @return <code>{min, max}</code>; an entry is <code>F.NIL</code> if it is not given
   */
  static IExpr[] boxCorners(IAST reg, EvalEngine engine) {
    IExpr min = F.NIL;
    IExpr max = F.NIL;
    if (reg.argSize() == 0) {
      boolean rectangle = reg.head() == S.Rectangle;
      min = rectangle ? F.List(F.C0, F.C0) : F.List(F.C0, F.C0, F.C0);
      max = rectangle ? F.List(F.C1, F.C1) : F.List(F.C1, F.C1, F.C1);
    } else if (reg.argSize() == 1) {
      IExpr pt = reg.arg1();
      if (pt.isList()) {
        min = pt;
        IAST ptAST = (IAST) pt;
        IASTAppendable maxList = F.ListAlloc(ptAST.argSize());
        for (int i = 1; i <= ptAST.argSize(); i++) {
          maxList.append(engine.evaluate(F.Plus(ptAST.get(i), F.C1)));
        }
        max = maxList;
      }
    } else if (reg.argSize() >= 2) {
      min = reg.arg1();
      max = reg.arg2();
    }
    return new IExpr[] {min, max};
  }

  public static IExpr boxDistance(IAST reg, IExpr p, EvalEngine engine, boolean signed) {
    IExpr[] corners = boxCorners(reg, engine);
    IExpr min = corners[0];
    IExpr max = corners[1];

    if (min.isList() && max.isList() && p.isList() && p.argSize() == min.argSize()) {
      IExpr center = engine.evaluate(F.Times(F.C1D2, F.Plus(min, max)));
      IExpr halfSize = engine.evaluate(F.Times(F.C1D2, F.Subtract(max, min)));

      IExpr q = engine.evaluate(F.Subtract(F.Abs(F.Subtract(p, center)), halfSize));

      IASTAppendable maxQ0 = F.ListAlloc(((IAST) q).argSize());
      IAST qL = (IAST) q;
      for (int i = 1; i <= qL.argSize(); i++) {
        maxQ0.append(F.Max(qL.get(i), F.C0));
      }
      IExpr normMaxQ0 = engine.evaluate(F.Norm(maxQ0));

      if (signed) {
        IASTAppendable maxQ = F.ast(S.Max, qL.argSize());
        maxQ.appendArgs(qL);
        IExpr minMaxQ0 = engine.evaluate(F.Min(maxQ, F.C0));
        return engine.evaluate(F.Plus(normMaxQ0, minMaxQ0));
      } else {
        return normMaxQ0;
      }
    }
    return F.NIL;
  }

  /** <code>Max(a-x, x-b)</code> for the interval <code>Interval({a, b})</code>. */
  private static @AllowNIL IExpr intervalDistance(IAST reg, IExpr p, EvalEngine engine) {
    if (reg.argSize() != 1 || !reg.arg1().isList2() || !p.isList1() || !p.first().isReal()) {
      return F.NIL;
    }
    IExpr x = p.first();
    IExpr a = reg.arg1().first();
    IExpr b = reg.arg1().second();
    if (!a.isReal() && !a.isInfinity() && !a.isNegativeInfinity()
        || !b.isReal() && !b.isInfinity() && !b.isNegativeInfinity()) {
      return F.NIL;
    }
    return engine.evaluate(F.Max(F.Subtract(a, x), F.Subtract(x, b)));
  }

  /**
   * <code>Max(r1-d, d-r2)</code> for the distance <code>d</code> of the point from the center of
   * <code>Annulus(c, {r1, r2})</code>, <code>d-r2</code> for the disk with <code>r1 == 0</code>.
   */
  private static @AllowNIL IExpr annulusDistance(IAST reg, IExpr p, EvalEngine engine) {
    IExpr center = reg.argSize() >= 1 ? reg.arg1() : F.CListC0C0;
    IExpr radii = reg.argSize() >= 2 ? reg.arg2() : F.list(F.C1D2, F.C1);
    if (reg.argSize() > 2 || !center.isList2() || !radii.isList2() || !p.isList2()) {
      return F.NIL;
    }
    IExpr d = F.Norm(F.Subtract(p, center));
    IExpr outer = F.Subtract(d, radii.second());
    if (engine.evaluate(radii.first()).isZero()) {
      return engine.evaluate(outer);
    }
    return engine.evaluate(F.Max(F.Subtract(radii.first(), d), outer));
  }

  /**
   * The signed distance from the boundary line of <code>HalfPlane({p1, p2}, w)</code> or
   * <code>HalfPlane(p1, v, w)</code>, negative on the side of <code>w</code>.
   */
  private static @AllowNIL IExpr halfPlaneDistance(IAST reg, IExpr p, EvalEngine engine) {
    IExpr origin;
    IExpr direction;
    IExpr side;
    if (reg.argSize() == 2 && reg.arg1().isList() && reg.arg1().argSize() == 2
        && reg.arg1().first().isList2() && reg.arg1().second().isList2()) {
      origin = reg.arg1().first();
      direction = F.Subtract(reg.arg1().second(), origin);
      side = reg.arg2();
    } else if (reg.argSize() == 3 && reg.arg1().isList2()) {
      origin = reg.arg1();
      direction = reg.arg2();
      side = reg.arg3();
    } else {
      return F.NIL;
    }
    if (!p.isList2() || !side.isList2()) {
      return F.NIL;
    }
    direction = engine.evaluate(direction);
    // the part of w which is orthogonal to the boundary line
    IExpr normal = engine.evaluate(F.Subtract(side, F.Times(
        F.Divide(F.Dot(side, direction), F.Dot(direction, direction)), direction)));
    IExpr length = engine.evaluate(F.Norm(normal));
    if (length.isZero() || !length.isNumericFunction(true)) {
      return F.NIL;
    }
    return engine.evaluate(
        F.Negate(F.Divide(F.Dot(normal, F.Subtract(p, origin)), length)));
  }

  /**
   * The signed distance from a solid <code>Cylinder({a, b}, r)</code> or
   * <code>Cone({a, b}, r)</code>, with the position <code>t</code> along the axis of length
   * <code>L</code> and the distance <code>d</code> from the axis.
   *
   * <p>
   * For a cylinder, the distances <code>d-r</code> from the side and <code>Max(-t, t-L)</code> from
   * the caps combine like the distances from the sides of a box. For a cone it is the distance of
   * <code>{d, t}</code> from the triangle which a plane through the axis cuts out.
   */
  private static @AllowNIL IExpr axisRegionDistance(IAST reg, IExpr p, EvalEngine engine) {
    RegionPrimitives.AxisSpec spec = RegionPrimitives.parseAxisRegion(reg);
    if (spec == null || !p.isList3() || !spec.base.isList3() || !spec.tip.isList3()) {
      return F.NIL;
    }
    IExpr a = spec.base;
    IExpr r = spec.radius;
    IExpr length = engine.evaluate(F.Norm(F.Subtract(spec.tip, a)));
    if (length.isZero() || !length.isNumericFunction(true)) {
      return F.NIL;
    }
    IExpr unit = engine.evaluate(F.Divide(F.Subtract(spec.tip, a), length));
    IExpr t = engine.evaluate(F.Dot(F.Subtract(p, a), unit));
    IExpr d = engine.evaluate(F.Norm(F.Subtract(F.Subtract(p, a), F.Times(t, unit))));
    if (reg.isAST(S.Cone)) {
      IAST profile = F.list(F.list(F.Negate(r), F.C0), F.list(r, F.C0), F.list(F.C0, length));
      return triangleDistance(F.Triangle((IAST) engine.evaluate(profile)), F.list(d, t), engine);
    }
    IExpr radial = F.Subtract(d, r);
    IExpr axial = F.Max(F.Negate(t), F.Subtract(t, length));
    return engine.evaluate(F.Plus(F.Min(F.Max(radial, axial), F.C0),
        F.Norm(F.list(F.Max(radial, F.C0), F.Max(axial, F.C0)))));
  }

  /** The distance to the boundary of a parallelogram in the plane, negative inside. */
  private static @AllowNIL IExpr parallelogramDistance(IAST reg, IExpr p, EvalEngine engine) {
    RegionPrimitives.ParallelogramSpec spec = RegionPrimitives.parseParallelogram(reg);
    if (spec == null || !spec.base.isList2() || spec.vectors.argSize() != 2
        || !spec.vectors.forAll(IExpr::isList2)) {
      return F.NIL;
    }
    IExpr b = spec.base;
    IExpr v1 = spec.vectors.arg1();
    IExpr v2 = spec.vectors.arg2();
    IAST corners = F.List(b, F.Plus(b, v1), F.Plus(b, v1, v2), F.Plus(b, v2));
    return polygonDistance(F.Polygon(engine.evaluate(corners)), p, engine);
  }

  /** The distance to the boundary of a polygon in the plane, negative inside. */
  private static @AllowNIL IExpr polygonDistance(IAST reg, IExpr p, EvalEngine engine) {
    IAST pts = RegionPrimitives.vertices(reg);
    if (pts.argSize() < 3 || !p.isList2() || !pts.forAll(v -> v.isList2() && !v.isListOfLists())) {
      return F.NIL;
    }
    IExpr inside = engine.evaluate(F.RegionMember(reg, p));
    if (!inside.isTrue() && !inside.isFalse()) {
      return F.NIL;
    }
    IExpr distance =
        engine.evaluate(F.binaryAST2(S.RegionDistance, F.Line(pts.appendClone(pts.arg1())), p));
    if (distance.has(S.RegionDistance)) {
      return F.NIL;
    }
    return inside.isTrue() ? engine.evaluate(F.Negate(distance)) : distance;
  }

  /** The distance to the boundary of a triangle in the plane, negative inside. */
  private static @AllowNIL IExpr triangleDistance(IAST reg, IExpr p, EvalEngine engine) {
    // reg is a Triangle, so Triangle() is the standard triangle
    IAST pts = RegionPrimitives.vertices(reg);

    if (pts.isPresent() && p.isList2()) {
      if (pts.argSize() == 3 && pts.forAll(v -> v.isList2())) {
        IExpr p1 = pts.arg1();
        IExpr p2 = pts.arg2();
        IExpr p3 = pts.arg3();

        IExpr d1 = distanceToSegment(p, p1, p2, engine);
        IExpr d2 = distanceToSegment(p, p2, p3, engine);
        IExpr d3 = distanceToSegment(p, p3, p1, engine);

        IExpr minDist = engine.evaluate(F.Min(d1, d2, d3));

        IExpr sign1 = edgeSign(p, p1, p2, engine);
        IExpr sign2 = edgeSign(p, p2, p3, engine);
        IExpr sign3 = edgeSign(p, p3, p1, engine);

        IExpr isInside = engine.evaluate(F.Or(
            F.And(F.GreaterEqual(sign1, F.C0), F.GreaterEqual(sign2, F.C0),
                F.GreaterEqual(sign3, F.C0)),
            F.And(F.LessEqual(sign1, F.C0), F.LessEqual(sign2, F.C0), F.LessEqual(sign3, F.C0))));

        if (isInside.isTrue()) {
          return engine.evaluate(F.Negate(minDist));
        } else if (isInside.isFalse()) {
          return minDist;
        }
        if (!p.isNumericFunction() && !p.isFree(S.Symbol)) {
          return F.NIL;
        }
        return engine.evaluate(F.Piecewise(F.List(F.List(F.Negate(minDist), isInside)), minDist));
      }
    }
    return F.NIL;
  }

  private static IExpr edgeSign(IExpr p, IExpr a, IExpr b, EvalEngine engine) {
    IExpr px = ((IAST) p).arg1();
    IExpr py = ((IAST) p).arg2();
    IExpr ax = ((IAST) a).arg1();
    IExpr ay = ((IAST) a).arg2();
    IExpr bx = ((IAST) b).arg1();
    IExpr by = ((IAST) b).arg2();
    return engine.evaluate(F.Subtract(F.Times(F.Subtract(px, ax), F.Subtract(by, ay)),
        F.Times(F.Subtract(py, ay), F.Subtract(bx, ax))));
  }

  public static IExpr distanceToSegment(IExpr p, IExpr v, IExpr w, EvalEngine engine) {
    IExpr l2 = engine.evaluate(F.Total(F.Sqr(F.Subtract(v, w))));
    if (l2.isZero())
      return engine.evaluate(F.Norm(F.Subtract(p, v)));

    IExpr dot = engine.evaluate(F.Dot(F.Subtract(p, v), F.Subtract(w, v)));
    IExpr t = engine.evaluate(F.Max(F.C0, F.Min(F.C1, F.Divide(dot, l2))));

    IExpr proj = engine.evaluate(F.Plus(v, F.Times(t, F.Subtract(w, v))));
    return engine.evaluate(F.Norm(F.Subtract(p, proj)));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2_2;
  }
}
