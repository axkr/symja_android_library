package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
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

/**
 * <pre>
 * RegionDistance(region, point)
 * </pre>
 * 
 * <blockquote>
 * <p>
 * gives the shortest distance from point to the region. <code>RegionDistance(region)</code> is a
 * function which can be applied to a point.
 * </p>
 * </blockquote>
 */
public class RegionDistance extends AbstractFunctionEvaluator {
  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() != 2)
      return F.NIL;
    IExpr arg1 = RegionPrimitives.unwrapRegion(ast.arg1());
    IExpr p = ast.arg2();
    if (SignedRegionDistance.isListOfPoints(p)) {
      return arg1.isAST() ? SignedRegionDistance.mapPoints(ast, engine) : F.NIL;
    }
    if (arg1.isAST(S.ImplicitRegion, 3)) {
      IExpr nearest = RegionNearest.implicitNearest((IAST) arg1, p, engine);
      return nearest.isPresent() ? engine.evaluate(F.Norm(F.Subtract(p, nearest))) : F.NIL;
    }

    if (arg1.isAST()) {
      IAST reg = RegionPrimitives.roundForm((IAST) arg1, engine);
      IExpr head = reg.head();
      if (SignedRegionDistance.isWrongDimension(S.RegionDistance, reg, p, engine)) {
        return F.NIL;
      }
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Point:
            return pointDistance(reg, p, engine);
          case ID.Line:
            return lineDistance(reg, p, engine);
          case ID.Circle:
          case ID.Disk:
            if (reg.argSize() == 3) {
              return nearestDistance(reg, p, engine);
            }
            return SignedRegionDistance.ballDistance(reg, p, engine, false);
          case ID.Sphere:
          case ID.Ball:
            return SignedRegionDistance.ballDistance(reg, p, engine, false);
          case ID.Rectangle:
          case ID.Cuboid:
            return SignedRegionDistance.boxDistance(reg, p, engine, false);
          case ID.Parallelogram:
          case ID.Parallelepiped: {
            IAST box = RegionPrimitives.axisBox(reg);
            return box.isPresent() ? SignedRegionDistance.boxDistance(box, p, engine, false)
                : F.NIL;
          }
          case ID.Triangle: {
            IAST corners = RegionPrimitives.vertices(reg);
            if (corners.argSize() == 3 && p.isList2()
                && RegionPrimitives.isFlatTriangle(corners, engine)) {
              return lineDistance(F.Line(corners.appendClone(corners.arg1())), p, engine);
            }
            return nearestDistance(reg, p, engine);
          }
          case ID.Ellipsoid:
          case ID.Polygon:
          case ID.Simplex:
          case ID.Tetrahedron:
            return nearestDistance(reg, p, engine);
          case ID.EmptyRegion:
            return reg.isAST1() ? F.CInfinity : F.NIL;
          case ID.BooleanRegion:
            return unionDistance(reg, p, engine);
          case ID.HalfSpace:
            return halfSpaceDistance(reg, p, engine);
          case ID.StadiumShape:
            return stadiumShapeDistance(reg, p, engine);
          case ID.InfiniteLine:
          case ID.InfinitePlane: {
            // a degenerate line or plane has the distance to the span of its points
            AffineFlat flat = AffineFlat.parseSpan(reg, engine);
            return flat == null ? F.NIL : flat.distance(p, engine);
          }
        }
      }
    }
    return F.NIL;
  }

  /** The distance to the point which <code>RegionNearest</code> finds. */
  private static @AllowNIL IExpr nearestDistance(IAST reg, IExpr p, EvalEngine engine) {
    IExpr nearest = engine.evaluate(F.binaryAST2(S.RegionNearest, reg, p));
    if (!nearest.isList()) {
      return F.NIL;
    }
    if (reg.isAST(S.Tetrahedron, 1) && nearest.isNumericFunction(true) && p.isNumericFunction(true)) {
      // combine the square roots of the coordinates of the regular tetrahedron
      return engine.evaluate(
          F.Sqrt(F.Together(F.Expand(F.Total(F.Sqr(F.Subtract(p, nearest)))))));
    }
    return engine.evaluate(F.Norm(F.Subtract(p, nearest)));
  }

  /** The distance to a union of regions is the smallest distance to one of them. */
  private static @AllowNIL IExpr unionDistance(IAST reg, IExpr p, EvalEngine engine) {
    if (!BooleanRegions.isJunction(reg, S.Or)) {
      return nearestDistance(reg, p, engine);
    }
    IAST regions = (IAST) reg.arg2();
    IASTAppendable min = F.ast(S.Min, regions.argSize());
    for (IExpr region : regions) {
      IExpr distance = engine.evaluate(F.binaryAST2(S.RegionDistance, region, p));
      if (distance.has(S.RegionDistance)) {
        return F.NIL;
      }
      min.append(distance);
    }
    return engine.evaluate(min);
  }

  /**
   * Points inside the half-space have distance <code>0</code>, outside points the perpendicular
   * distance <code>(n.p - c)/Norm(n)</code> to the bounding hyperplane.
   */
  private IExpr halfSpaceDistance(IAST reg, IExpr p, EvalEngine engine) {
    RegionPrimitives.HalfSpaceSpec spec = RegionPrimitives.parseHalfSpace(reg, engine);
    if (spec == null || !p.isList() || p.argSize() != spec.normal.argSize()) {
      return F.NIL;
    }
    return engine.evaluate(F.Max(F.C0, //
        F.Divide(F.Subtract(F.Dot(spec.normal, p), spec.offset), F.Norm(spec.normal))));
  }

  /** The distance to the axis segment, reduced by the radius. */
  private IExpr stadiumShapeDistance(IAST reg, IExpr p, EvalEngine engine) {
    RegionPrimitives.StadiumSpec spec = RegionPrimitives.parseStadiumShape(reg);
    if (spec == null || !p.isList2()) {
      return F.NIL;
    }
    IExpr distance = SignedRegionDistance.distanceToSegment(p, spec.p1, spec.p2, engine);
    if (!distance.isPresent()) {
      return F.NIL;
    }
    return engine.evaluate(F.Max(F.C0, F.Subtract(distance, spec.radius)));
  }

  private IExpr pointDistance(IAST reg, IExpr p, EvalEngine engine) {
    IAST pts = RegionPrimitives.multiPoints(reg);
    if (pts.isPresent()) {
      IExpr minDist = engine.evaluate(F.Norm(F.Subtract(p, pts.arg1())));
      for (int i = 2; i <= pts.argSize(); i++) {
        minDist = engine.evaluate(F.Min(minDist, F.Norm(F.Subtract(p, pts.get(i)))));
      }
      return minDist;
    }
    if (reg.argSize() == 1 && reg.arg1().isList() && reg.arg1().argSize() > 0) {
      return engine.evaluate(F.Norm(F.Subtract(p, reg.arg1())));
    }
    return F.NIL;
  }

  private IExpr lineDistance(IAST reg, IExpr p, EvalEngine engine) {
    if (reg.argSize() == 1 && reg.arg1().isList()) {
      IAST pts = (IAST) reg.arg1();
      if (pts.argSize() >= 2) {
        IExpr minDist = SignedRegionDistance.distanceToSegment(p, pts.arg1(), pts.arg2(), engine);
        for (int i = 2; i < pts.argSize(); i++) {
          minDist = engine.evaluate(F.Min(minDist,
              SignedRegionDistance.distanceToSegment(p, pts.get(i), pts.get(i + 1), engine)));
        }
        return minDist;
      }
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2_2;
  }
}
