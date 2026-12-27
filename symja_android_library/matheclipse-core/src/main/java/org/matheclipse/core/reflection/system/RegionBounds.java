package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.MeshFunctions;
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

public class RegionBounds extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    boolean finite = false;
    if (ast.isAST2()) {
      if (!ast.arg2().isString()) {
        return F.NIL;
      }
      switch (ast.arg2().toString()) {
        case "Finite":
          // the bounds of the points which define an unbounded region
          finite = true;
          break;
        case "Minimal":
        case "Sufficient":
          break;
        default:
          return F.NIL;
      }
    }
    IExpr arg1 = RegionPrimitives.normalizedRegion(ast.arg1());
    if (arg1.isAST(S.InfiniteLine, 3) || arg1.isAST(S.HalfLine, 3)) {
      // the point and direction form {p, v} is the line through p and p+v
      arg1 = F.unaryAST1(arg1.head(),
          engine.evaluate(F.List(arg1.first(), F.Plus(arg1.first(), arg1.second()))));
    } else if (arg1.isAST(S.InfinitePlane, 3) && arg1.second().isList2()) {
      IExpr p = arg1.first();
      arg1 = F.unaryAST1(S.InfinitePlane, engine.evaluate(F.List(p,
          F.Plus(p, arg1.second().first()), F.Plus(p, arg1.second().second()))));
    }
    if (finite && (arg1.isAST(S.InfiniteLine, 2) || arg1.isAST(S.HalfLine, 2)
        || arg1.isAST(S.InfinitePlane, 2)) && arg1.first().isListOfLists()) {
      return engine.evaluate(F.CoordinateBounds(arg1.first()));
    }
    if (MeshFunctions.isMeshRegion(arg1)) {
      return MeshFunctions.bounds((IAST) arg1, engine);
    }
    if (arg1.isAST()) {
      IAST reg = (IAST) arg1;
      IExpr head = reg.head();
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Point:
          case ID.Line:
          case ID.Triangle:
          case ID.Polygon:
          case ID.Simplex:
          case ID.Tetrahedron:
          case ID.Hexahedron:
          case ID.Pyramid:
          case ID.Prism:
            return pointBounds(reg, engine);
          case ID.InfinitePlane:
            return planeBounds(reg, engine);
          case ID.HalfLine:
            return lineBounds(reg, engine, true);
          case ID.InfiniteLine:
            return lineBounds(reg, engine, false);
          case ID.Disk:
          case ID.Circle:
          case ID.Ball:
          case ID.Sphere:
            return ballBounds(reg, engine);
          case ID.Ellipsoid:
            return ellipsoidBounds(reg, engine);
          case ID.BooleanRegion:
            return unionBounds(reg, ast, engine);
          case ID.ImplicitRegion:
            return IntegrateRegions.bounds(reg, engine);
          case ID.Annulus: {
            RegionPrimitives.AnnulusSpec spec = RegionPrimitives.parseAnnulus(reg, engine);
            return spec == null ? F.NIL : ballBounds(F.binaryAST2(S.Disk, spec.center, spec.outerRadius), engine);
          }
          case ID.Rectangle:
          case ID.Cuboid:
            return boxBounds(reg, engine);
          case ID.Torus:
          case ID.FilledTorus:
            return torusBounds(reg, engine);
          case ID.Parallelogram:
            return parallelogramBounds(reg, engine);
          case ID.Parallelepiped:
            return parallelepipedBounds(reg, engine);
        }
      }
    }
    return F.NIL;
  }

  /**
   * The bounds of a union reach from the least lower to the largest upper bound of its parts.
   *
   * @return {@link F#NIL} for another combination of regions, or if a part has no bounds
   */
  private static @AllowNIL IExpr unionBounds(IAST reg, IAST ast, EvalEngine engine) {
    if (!BooleanRegions.isJunction(reg, S.Or)) {
      return F.NIL;
    }
    IAST result = F.NIL;
    for (IExpr part : (IAST) reg.arg2()) {
      IExpr bounds = engine.evaluate(ast.setAtCopy(1, part));
      if (!bounds.isList() || !((IAST) bounds).forAll(IExpr::isList2)
          || result.isPresent() && result.argSize() != bounds.argSize()) {
        return F.NIL;
      }
      if (result.isNIL()) {
        result = (IAST) bounds;
      } else {
        final IAST previous = result;
        final IAST next = (IAST) bounds;
        result = F.mapRange(1, next.size(),
            i -> F.list(F.Min(previous.get(i).first(), next.get(i).first()),
                F.Max(previous.get(i).second(), next.get(i).second())));
      }
    }
    return result.isPresent() ? engine.evaluate(result) : F.NIL;
  }

  private IExpr pointBounds(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 0) {
      if (reg.head() == S.Triangle || reg.head() == S.Simplex) {
        return F.List(F.List(F.C0, F.C1), F.List(F.C0, F.C1));
      }
      return F.NIL;
    }
    if (reg.isAST(S.Point, 2) && reg.arg1().isNonEmptyList()
        && ((IAST) reg.arg1()).forAll(x -> !x.isList())) {
      // one point
      return ((IAST) reg.arg1()).map(x -> F.list(x, x));
    }
    if (reg.argSize() >= 1 && reg.arg1().isList()) {
      return engine.evaluate(F.CoordinateBounds(reg.arg1()));
    }
    return F.NIL;
  }

  /**
   * A torus around the z-axis extends by the outer radius in the x- and y-direction and by the tube
   * radius in the z-direction. A <code>FilledTorus</code> has the same bounding box.
   */
  private IExpr torusBounds(IAST reg, EvalEngine engine) {
    RegionPrimitives.TorusSpec spec = RegionPrimitives.parseTorus(reg, engine);
    if (spec == null || !spec.center.isList3()) {
      return F.NIL;
    }
    IAST c = (IAST) spec.center;
    IExpr outer = engine.evaluate(F.Plus(spec.major, spec.minor));
    return engine.evaluate(F.List(//
        F.List(F.Subtract(c.arg1(), outer), F.Plus(c.arg1(), outer)), //
        F.List(F.Subtract(c.arg2(), outer), F.Plus(c.arg2(), outer)), //
        F.List(F.Subtract(c.arg3(), spec.minor), F.Plus(c.arg3(), spec.minor))));
  }

  /** In every coordinate the negative edges reach down and the positive edges reach up. */
  private static @AllowNIL IExpr parallelepipedBounds(IAST reg, EvalEngine engine) {
    RegionPrimitives.ParallelogramSpec spec = RegionPrimitives.parseParallelepiped(reg);
    if (spec == null) {
      return F.NIL;
    }
    int dimension = spec.base.argSize();
    IASTAppendable bounds = F.ListAlloc(dimension);
    for (int i = 1; i <= dimension; i++) {
      IASTAppendable lower = F.PlusAlloc(spec.vectors.argSize() + 1);
      IASTAppendable upper = F.PlusAlloc(spec.vectors.argSize() + 1);
      lower.append(spec.base.getAt(i));
      upper.append(spec.base.getAt(i));
      for (IExpr vector : spec.vectors) {
        if (vector.argSize() != dimension) {
          return F.NIL;
        }
        lower.append(F.Min(F.C0, vector.getAt(i)));
        upper.append(F.Max(F.C0, vector.getAt(i)));
      }
      bounds.append(F.list(lower, upper));
    }
    return engine.evaluate(bounds);
  }

  /** The bounding box of the four corner points of the parallelogram. */
  private IExpr parallelogramBounds(IAST reg, EvalEngine engine) {
    RegionPrimitives.ParallelogramSpec spec = RegionPrimitives.parseParallelogram(reg);
    if (spec == null) {
      return F.NIL;
    }
    IExpr v1 = spec.vectors.arg1();
    IExpr v2 = spec.vectors.arg2();
    IAST corners = F.List(spec.base, //
        F.Plus(spec.base, v1), //
        F.Plus(spec.base, v2), //
        F.Plus(spec.base, v1, v2));
    return engine.evaluate(F.CoordinateBounds(corners));
  }

  private IExpr boxBounds(IAST reg, EvalEngine engine) {
    IExpr[] corners = SignedRegionDistance.boxCorners(reg, engine);
    IExpr min = corners[0];
    IExpr max = corners[1];
    if (min.isList() && max.isList() && min.argSize() == max.argSize()) {
      IASTAppendable res = F.ListAlloc(min.argSize());
      IAST minL = (IAST) min;
      IAST maxL = (IAST) max;
      for (int i = 1; i <= min.argSize(); i++) {
        res.append(F.List(engine.evaluate(F.Min(minL.get(i), maxL.get(i))),
            engine.evaluate(F.Max(minL.get(i), maxL.get(i)))));
      }
      return res;
    }
    return F.NIL;
  }

  /**
   * <code>Ellipsoid(c, {r1, ..., rn})</code> extends by <code>ri</code> in the i-th coordinate,
   * <code>Ellipsoid(c, m)</code> with a matrix <code>m</code> by <code>Sqrt(m[[i,i]])</code>.
   */
  private static @AllowNIL IExpr ellipsoidBounds(IAST reg, EvalEngine engine) {
    if (reg.argSize() != 2) {
      return F.NIL;
    }
    int n = reg.arg1().isVector();
    if (n <= 0) {
      return F.NIL;
    }
    boolean matrix = RegionPrimitives.ellipsoidMatrix(reg.arg2(), n, engine).isPresent();
    if (!matrix && reg.arg2().isVector() != n) {
      return F.NIL;
    }
    IAST center = (IAST) reg.arg1().normal(false);
    IAST r = (IAST) reg.arg2().normal(false);
    return engine.evaluate(F.mapRange(1, n + 1, i -> {
      IExpr extent = matrix ? F.Sqrt(r.getPart(i, i)) : r.get(i);
      return F.List(F.Subtract(center.get(i), extent), F.Plus(center.get(i), extent));
    }));
  }

  private IExpr ballBounds(IAST reg, EvalEngine engine) {
    RegionPrimitives.BallSpec ball = RegionPrimitives.parseBall(reg);
    IExpr c = ball.center;
    IExpr r = ball.radius;
    if (c.isList()) {
      IAST cL = (IAST) c;
      IASTAppendable res = F.ListAlloc(cL.argSize());
      for (int i = 1; i <= cL.argSize(); i++) {
        IExpr ri = r;
        if (r.isList()) {
          ri = ((IAST) r).get(i);
        }
        res.append(F.List(engine.evaluate(F.Subtract(cL.get(i), ri)),
            engine.evaluate(F.Plus(cL.get(i), ri))));
      }
      return res;
    }
    return F.NIL;
  }

  /**
   * The bounds of <code>HalfLine({p1, p2})</code> or, without <code>half</code>, of
   * <code>InfiniteLine({p1, p2})</code>: per coordinate the point itself where the direction does
   * not change it, otherwise unbounded - on one side for a half line, on both for a line. A half
   * line whose direction has a coordinate of unknown sign has no bounds.
   */
  private IExpr lineBounds(IAST reg, EvalEngine engine, boolean half) {
    if (reg.argSize() == 1 && reg.arg1().isList2()) {
      IAST pts = (IAST) reg.arg1();
      IExpr p1 = pts.arg1();
      IExpr p2 = pts.arg2();
      if (p1.isList() && p2.isList() && p1.argSize() == p2.argSize()) {
        IAST p1L = (IAST) p1;
        IAST p2L = (IAST) p2;
        IASTAppendable res = F.ListAlloc(p1L.argSize());
        for (int i = 1; i <= p1L.argSize(); i++) {
          IExpr diff = engine.evaluate(F.Subtract(p2L.get(i), p1L.get(i)));
          if (!half) {
            if (!diff.isZero()) {
              res.append(F.List(F.CNInfinity, S.Infinity));
            } else {
              res.append(F.List(p1L.get(i), p1L.get(i)));
            }
          } else if (diff.isPositiveResult()) {
            res.append(F.List(p1L.get(i), S.Infinity));
          } else if (diff.isNegativeResult()) {
            res.append(F.List(F.CNInfinity, p1L.get(i)));
          } else if (diff.isZero()) {
            res.append(F.List(p1L.get(i), p1L.get(i)));
          } else {
            return F.NIL;
          }
        }
        return res;
      }
    }
    return F.NIL;
  }

  /**
   * The bounds of <code>InfinitePlane({p1, p2, p3})</code>: per coordinate the point itself where
   * neither spanning direction changes it, otherwise unbounded on both sides.
   */
  private IExpr planeBounds(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 1 && reg.arg1().isList() && reg.arg1().argSize() == 3) {
      IAST pts = (IAST) reg.arg1();
      int[] dim = pts.isMatrix();
      if (dim == null) {
        return F.NIL;
      }
      IAST p1 = (IAST) pts.arg1();
      IAST p2 = (IAST) pts.arg2();
      IAST p3 = (IAST) pts.arg3();
      IASTAppendable res = F.ListAlloc(dim[1]);
      for (int i = 1; i <= dim[1]; i++) {
        IExpr d1 = engine.evaluate(F.Subtract(p2.get(i), p1.get(i)));
        IExpr d2 = engine.evaluate(F.Subtract(p3.get(i), p1.get(i)));
        if (d1.isZero() && d2.isZero()) {
          res.append(F.List(p1.get(i), p1.get(i)));
        } else {
          res.append(F.List(F.CNInfinity, S.Infinity));
        }
      }
      return res;
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }
}
