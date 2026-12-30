package org.matheclipse.core.reflection.system;

import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

public class RegionWithin extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() != 2)
      return F.NIL;

    IExpr reg1 = RegionPrimitives.unwrapRegion(ast.arg1());
    IExpr reg2 = RegionPrimitives.unwrapRegion(ast.arg2());

    if (reg1.equals(reg2))
      return S.True;

    if (isFullOrEmpty(reg1) || isFullOrEmpty(reg2)) {
      return fullOrEmptyWithin(reg1, reg2, engine);
    }

    if (BooleanRegions.isBooleanRegion(reg1) || BooleanRegions.isBooleanRegion(reg2)) {
      final IExpr within = booleanWithin(reg1, reg2, engine);
      if (within.isPresent()) {
        return within;
      }
    }

    if (reg2.isAST()) {
      IAST r2 = (IAST) reg2;
      IExpr head2 = r2.head();

      if (head2 == S.Point) {
        IAST pts = RegionPrimitives.multiPoints(r2);
        if (pts.isPresent()) {
          for (int i = 1; i <= pts.argSize(); i++) {
            IExpr mem = engine.evaluate(F.RegionMember(reg1, pts.get(i)));
            if (mem.isFalse())
              return S.False;
            if (!mem.isTrue())
              return F.NIL;
          }
          return S.True;
        }
        if (r2.argSize() == 1) {
          return engine.evaluate(F.RegionMember(reg1, r2.arg1()));
        }
      }
    }

    if (reg1.isAST() && reg2.isAST()) {
      IAST r2 = withoutParallelepiped((IAST) reg2, engine);
      IAST r1 = withoutParallelepiped((IAST) reg1, engine);
      if (isBox(r2.head()) && r1.isAST(S.Line)) {
        // an axis parallel segment as a flat box
        r1 = RegionPrimitives.axisBox(r1).orElse(r1);
      }
      if (r1.isAST(S.Interval) && r2.isAST(S.Interval)) {
        return intervalWithin(r1, r2, engine);
      }
      if ((r2.isAST(S.Circle) || r2.isAST(S.Sphere)) && r2.argSize() <= 2
          && (r1.isAST(S.Disk) || r1.isAST(S.Ball) || isBox(r1.head()))) {
        // a convex region contains a circle exactly when it contains the disk
        r2 = r2.setAtCopy(0, r2.isAST(S.Circle) ? S.Disk : S.Ball);
      }
      IExpr h1 = r1.head();
      IExpr h2 = r2.head();

      if ((h1 == S.Disk || h1 == S.Ball) && h1.equals(h2)) {
        IExpr within = ballWithin(r1, r2, engine);
        // the sector of a disk contains nothing which the whole disk doesn't contain
        return r1.isAST(S.Disk, 4) && !within.isFalse() ? F.NIL : within;
      }

      if (isBox(h1) && isBox(h2)) {
        return boxWithin(r1, r2, engine);
      }

      if (isBox(h1) && (h2 == S.Disk || h2 == S.Ball)) {
        // a ball lies in a box exactly when the box around the ball does
        IAST bounds = ballBounds(r2, engine);
        if (bounds != null)
          return boxWithin(r1, bounds, engine);
      }

      if (isCornerTestable(h1) && (hasVertices(h2) || isBox(h2))) {
        IAST vertices;
        if (isBox(h2)) {
          IAST box = RegionPrimitives.boxCorners(r2);
          vertices = box.isPresent() && box.arg1().argSize() <= 3 && hasPoint(r2, engine)
              ? RegionPrimitives.boxVertices(box)
              : F.NIL;
        } else {
          vertices = RegionPrimitives.vertices(r2);
        }
        if (vertices.isPresent()) {
          boolean undecided = false;
          for (int i = 1; i <= vertices.argSize(); i++) {
            IExpr mem = engine.evaluate(F.RegionMember(r1, vertices.get(i)));
            if (mem.isFalse())
              return S.False;
            if (!mem.isTrue())
              undecided = true;
          }
          // the corners decide only for a convex region that everything between them belongs to it
          return undecided || !isConvex(r1, engine) ? F.NIL : S.True;
        }
      }
    }
    return F.NIL;
  }

  /**
   * One of the regions is a combination of others. A region contains a union exactly when it
   * contains all of its parts, and it lies in an intersection exactly when it lies in all of its
   * parts. A union contains what one of its parts contains, and an intersection, also one with the
   * complement of a region, lies in what contains one of its parts.
   *
   * @return {@link F#NIL} if the parts don't decide
   */
  private static @AllowNIL IExpr booleanWithin(IExpr reg1, IExpr reg2, EvalEngine engine) {
    if (BooleanRegions.isJunction(reg2, S.Or)) {
      return allWithin((IAST) reg2.second(), part -> isWithin(reg1, part, engine));
    }
    if (BooleanRegions.isJunction(reg1, S.And)) {
      return allWithin((IAST) reg1.second(), part -> isWithin(part, reg2, engine));
    }
    if (BooleanRegions.isJunction(reg1, S.Or)
        && ((IAST) reg1.second()).exists(part -> isWithin(part, reg2, engine).isTrue())) {
      return S.True;
    }
    if (BooleanRegions.isBooleanRegion(reg2) && reg2.first().first().isAnd()) {
      final IAST parts = (IAST) reg2.second();
      for (IExpr x : (IAST) reg2.first().first()) {
        final int slot = x.isAST(S.Slot, 2) ? x.first().toIntDefault() : -1;
        if (slot > 0 && slot <= parts.argSize()
            && isWithin(reg1, parts.get(slot), engine).isTrue()) {
          return S.True;
        }
      }
    }
    return F.NIL;
  }

  private static IExpr isWithin(IExpr reg1, IExpr reg2, EvalEngine engine) {
    return engine.evalQuiet(F.binaryAST2(S.RegionWithin, reg1, reg2));
  }

  private static @AllowNIL IExpr allWithin(IAST parts, Function<IExpr, IExpr> within) {
    boolean undecided = false;
    for (IExpr part : parts) {
      final IExpr result = within.apply(part);
      if (result.isFalse()) {
        return S.False;
      }
      undecided |= !result.isTrue();
    }
    return undecided ? F.NIL : S.True;
  }

  private static boolean isFullOrEmpty(IExpr reg) {
    return reg.isAST(S.FullRegion, 2) || reg.isAST(S.EmptyRegion, 2);
  }

  /**
   * One of the regions is the whole space or the empty region. The whole space contains every
   * region and every region contains the empty one; the whole space only lies in a region equal to
   * it, and only a region equal to the empty one lies in the empty region.
   *
   * @return {@link F#NIL} for regions of different or unknown embedding dimensions, or if it's
   *         undecided whether the regions are equal. Two regions written in different ways are only
   *         known to be different from the whole space if they are bounded, and from the empty
   *         region if they have a point.
   */
  private static @AllowNIL IExpr fullOrEmptyWithin(IExpr reg1, IExpr reg2, EvalEngine engine) {
    int dimension = RegionEmbeddingDimension.getEmbeddingDimension(reg1);
    if (dimension < 1 || dimension != RegionEmbeddingDimension.getEmbeddingDimension(reg2)) {
      return F.NIL;
    }
    if (reg1.isAST(S.FullRegion) || reg2.isAST(S.EmptyRegion)) {
      return S.True;
    }
    // a combination of regions is only told apart by a point which belongs to one of the two
    if (!BooleanRegions.isBooleanRegion(reg1) && !BooleanRegions.isBooleanRegion(reg2)
        && !(reg2.isAST(S.FullRegion) ? hasFiniteCoordinates(reg1) : hasPoint(reg2, engine))) {
      return F.NIL;
    }
    IExpr equal = engine.evalQuiet(F.binaryAST2(S.RegionEqual, reg1, reg2));
    return equal.isTrue() || equal.isFalse() ? equal : F.NIL;
  }

  private static boolean hasFiniteCoordinates(IExpr reg) {
    return reg.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate(), false);
  }

  /**
   * An interval without parts, a ball with a negative radius and a box whose upper corner lies below
   * the lower one have no points; other regions are given by some of their points.
   *
   * @return <code>false</code> if the region is empty or a symbol decides
   */
  private static boolean hasPoint(IExpr region, EvalEngine engine) {
    if (region.isAST(S.Interval)) {
      return region.argSize() > 0;
    }
    if (region.isAST(S.Disk) || region.isAST(S.Ball) || region.isAST(S.Circle)
        || region.isAST(S.Sphere)) {
      return region.argSize() < 2
          || engine.evaluate(F.GreaterEqual(((IAST) region).arg2(), F.C0)).isTrue();
    }
    if (isBox(region.head())) {
      IAST corners = RegionPrimitives.boxCorners((IAST) region);
      return corners.isPresent() && ((IAST) corners.arg1()).forAll((x, i) -> engine
          .evaluate(F.LessEqual(x, ((IAST) corners.arg2()).get(i))).isTrue(), 1);
    }
    return true;
  }

  /** The region in its shortest form, a parallelepiped with axis parallel edges as a box. */
  private static IAST withoutParallelepiped(IAST reg, EvalEngine engine) {
    return reg.isAST(S.Parallelogram) || reg.isAST(S.Parallelepiped)
        ? RegionPrimitives.axisBox(reg).orElse(reg)
        : RegionPrimitives.roundForm(reg, engine);
  }

  private static boolean isBox(IExpr head) {
    return head == S.Rectangle || head == S.Cuboid;
  }

  private static boolean isCornerTestable(IExpr head) {
    return head == S.Disk || head == S.Ball || head == S.Rectangle || head == S.Cuboid
        || head == S.Triangle || head == S.Simplex || head == S.Line || head == S.Point
        || head == S.Polygon;
  }

  /** A sector, a polyline and a set of several points aren't convex in general. */
  private static boolean isConvex(IAST reg, EvalEngine engine) {
    if (reg.isAST(S.Polygon)) {
      return RegionPrimitives.convexCorners(reg, engine).isPresent();
    }
    return !reg.isAST(S.Disk, 4) && !(reg.isAST(S.Line, 2) && reg.first().argSize() != 2)
        && !(reg.isAST(S.Point) && RegionPrimitives.multiPoints(reg).argSize() > 1);
  }

  private boolean hasVertices(IExpr head) {
    return head == S.Line || head == S.Triangle || head == S.Polygon || head == S.Simplex;
  }

  private IExpr ballWithin(IAST r1, IAST r2, EvalEngine engine) {
    // both regions have the same head, Disk or Ball
    RegionPrimitives.BallSpec ball1 = RegionPrimitives.parseBall(r1);
    RegionPrimitives.BallSpec ball2 = RegionPrimitives.parseBall(r2);
    IExpr c1 = ball1.center;
    IExpr c2 = ball2.center;
    IExpr rad1 = ball1.radius;
    IExpr rad2 = ball2.radius;

    if (rad1.isList() || rad2.isList())
      return F.NIL;

    if (c1.isList() && c2.isList()) {
      IExpr dist = engine.evaluate(F.Norm(F.Subtract(c1, c2)));
      IExpr within = engine.evaluate(F.LessEqual(F.Plus(dist, rad2), rad1));
      // a sector may lie inside although its full disk doesn't
      return r2.argSize() == 3 && !within.isTrue() ? F.NIL : within;
    }
    return F.NIL;
  }

  /** Whether each part <code>{a, b}</code> of <code>r2</code> lies in a part of <code>r1</code>. */
  private static @AllowNIL IExpr intervalWithin(IAST r1, IAST r2, EvalEngine engine) {
    boolean undecided = false;
    for (IExpr part2 : r2) {
      boolean inside = false;
      boolean outside = true;
      for (IExpr part1 : r1) {
        if (!part1.isList2() || !part2.isList2()) {
          return F.NIL;
        }
        final IExpr within =
            engine.evaluate(F.And(F.LessEqual(part1.first(), part2.first()),
                F.LessEqual(part2.second(), part1.second())));
        inside |= within.isTrue();
        outside &= within.isFalse();
      }
      if (outside) {
        return S.False;
      }
      undecided |= !inside;
    }
    return undecided ? F.NIL : S.True;
  }

  /** The box <code>Cuboid(c - r, c + r)</code> around a ball. */
  private static IAST ballBounds(IAST ball, EvalEngine engine) {
    RegionPrimitives.BallSpec spec = RegionPrimitives.parseBall(ball);
    if (!spec.center.isList() || spec.radius.isList() || ball.argSize() > 2) {
      return null;
    }
    return F.binaryAST2(S.Cuboid, engine.evaluate(F.Subtract(spec.center, spec.radius)),
        engine.evaluate(F.Plus(spec.center, spec.radius)));
  }

  private static @AllowNIL IExpr boxWithin(IAST r1, IAST r2, EvalEngine engine) {
    IAST corners1 = RegionPrimitives.boxCorners(r1);
    IAST corners2 = RegionPrimitives.boxCorners(r2);
    if (corners1.isNIL() || corners2.isNIL()) {
      return F.NIL;
    }
    IExpr min1 = engine.evaluate(corners1.arg1());
    IExpr max1 = engine.evaluate(corners1.arg2());
    IExpr min2 = engine.evaluate(corners2.arg1());
    IExpr max2 = engine.evaluate(corners2.arg2());

    if (min1.isList() && max1.isList() && min2.isList() && max2.isList()) {
      IAST lMin1 = (IAST) min1;
      IAST lMax1 = (IAST) max1;
      IAST lMin2 = (IAST) min2;
      IAST lMax2 = (IAST) max2;
      if (lMin1.argSize() == lMin2.argSize()) {
        for (int i = 1; i <= lMin1.argSize(); i++) {
          IExpr cond1 = engine.evaluate(F.LessEqual(lMin1.get(i), lMin2.get(i)));
          IExpr cond2 = engine.evaluate(F.LessEqual(lMax2.get(i), lMax1.get(i)));
          if (cond1.isFalse() || cond2.isFalse())
            return S.False;
          if (!cond1.isTrue() || !cond2.isTrue())
            return F.NIL;
        }
        return S.True;
      }
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2;
  }
}
