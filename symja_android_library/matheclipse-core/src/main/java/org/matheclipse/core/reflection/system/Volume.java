package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.MeshFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.ParametricMeasure;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

public class Volume extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr measures = RegionPrimitives.measuresOfRegionList(ast, engine);
    if (measures.isPresent()) {
      return measures;
    }
    if (ast.argSize() > 1 && ast.last().isRuleAST()) {
      // the options AccuracyGoal, Assumptions, PrecisionGoal, WorkingPrecision, ...
      IExpr measure = RegionPrimitives.measureWithOptions(ast, engine);
      if (measure.isPresent()) {
        return measure;
      }
    }
    if (ast.argSize() > 1) {
      // Volume(f, {u,umin,umax}, {v,vmin,vmax}, ...) and a chart as last argument
      final boolean chart = ast.last().isString();
      return ParametricMeasure.measure(ast.arg1(),
          ast.subList(2, chart ? ast.argSize() : ast.size()).apply(S.List),
          chart ? ast.last() : F.NIL, engine);
    }
    IExpr arg1 = RegionPrimitives.normalizedRegion(ast.arg1());
    final IExpr degenerate = RegionPrimitives.degenerateMeasure(arg1);
    if (degenerate != null) {
      return degenerate;
    }
    if (MeshFunctions.isMeshRegion(arg1) && MeshFunctions.embeddingDimension((IAST) arg1) == 3) {
      return MeshFunctions.volume3D((IAST) arg1, engine);
    }

    if (arg1.isAST()) {
      IAST reg = (IAST) arg1;
      IExpr head = reg.head();
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.BooleanRegion: {
            final IExpr withHole = BooleanRegions.holeMeasure(reg, 3, engine);
            return withHole.isPresent() ? withHole : Area.twoRegionMeasure(reg, S.Volume, engine);
          }
          case ID.ImplicitRegion:
          case ID.ParametricRegion:
            final int dimension =
                engine.evalQuiet(F.unaryAST1(S.RegionEmbeddingDimension, reg)).toIntDefault();
            if (dimension == 1 || dimension == 2) {
              // a region of the line or the plane has no volume
              return S.Undefined;
            }
            return IntegrateRegions.measure(reg, 3, engine);
          case ID.EmptyRegion:
            // also the common part of two disjoint solids
            return RegionPrimitives.emptyRegionMeasure(reg);
          case ID.Cuboid:
            return cuboid(reg, engine);
          case ID.Prism:
            return RegionPrimitives.prismVolume(reg, engine);
          case ID.Pyramid:
            return RegionPrimitives.pyramidVolume(reg, engine);
          case ID.RegionProduct: {
            final int productDimension = RegionDimension.getRegionDimension(reg);
            return productDimension < 0 ? F.NIL
                : productDimension == 3 ? RegionPrimitives.productMeasure(reg, engine)
                    : S.Undefined;
          }
          case ID.Cylinder:
            return cylinder(reg, engine, false);
          case ID.Cone:
            return cylinder(reg, engine, true);
          case ID.Ball:
            return ball(reg, engine);
          case ID.Ellipsoid:
            return ellipsoid(reg, engine);
          case ID.Simplex:
            return simplex(reg, engine);
          case ID.Tetrahedron:
            if (RegionPrimitives.isCornerPointsForm(reg)) {
              return simplex(reg, engine);
            }
            return platonicSolid(reg, engine);
          case ID.Cube:
          case ID.Octahedron:
          case ID.Dodecahedron:
          case ID.Icosahedron:
            return platonicSolid(reg, engine);
          case ID.Parallelepiped:
            return parallelepiped(reg, engine);
          case ID.SphericalShell:
            return RegionPrimitives.sphericalShellVolume(reg, engine);
          case ID.CapsuleShape:
            return RegionPrimitives.capsuleShapeVolume(reg, engine);
          case ID.HalfSpace:
          case ID.FullRegion:
            return unboundedVolume(reg, engine);
          case ID.Torus:
          case ID.FilledTorus:
            if (reg.head() == S.FilledTorus) {
              return S.RegionMeasure.of(engine, reg);
            }
            // a Torus is a 2D surface; its 3-volume is Undefined
            return S.Undefined;
          case ID.Point:
          case ID.Line:
          case ID.Circle:
          case ID.Disk:
          case ID.DiskSegment:
          case ID.Rectangle:
          case ID.Triangle:
          case ID.Polygon:
          case ID.Parallelogram:
          case ID.StadiumShape:
          case ID.Sphere: // Sphere is a 2D surface; its 3-volume is Undefined
            return S.Undefined;
        }
      }
    }
    return F.NIL;
  }

  private IExpr cuboid(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 0) {
      return F.C1; // Default Cuboid() is the unit hypercube
    } else if (reg.argSize() == 1) {
      IExpr p = reg.arg1();
      if (p.isList()) {
        if (p.argSize() == 3)
          return F.C1;
        return S.Undefined; // 2D cuboids have no 3-Volume
      }
    } else if (reg.argSize() == 2) {
      IExpr p1 = reg.arg1();
      IExpr p2 = reg.arg2();
      if (p1.isList() && p2.isList()) {
        if (p1.argSize() == 3 && p2.argSize() == 3) {
          IExpr dx = F.Subtract(((IAST) p2).arg1(), ((IAST) p1).arg1());
          IExpr dy = F.Subtract(((IAST) p2).arg2(), ((IAST) p1).arg2());
          IExpr dz = F.Subtract(((IAST) p2).arg3(), ((IAST) p1).arg3());
          if (engine.evaluate(dx).isZero() || engine.evaluate(dy).isZero()
              || engine.evaluate(dz).isZero()) {
            // a flat cuboid has no 3-volume
            return S.Undefined;
          }
          return engine.evaluate(F.Abs(F.Times(dx, dy, dz)));
        }
        return S.Undefined;
      }
    }
    return F.NIL;
  }

  private @AllowNIL IExpr cylinder(IAST reg, EvalEngine engine, boolean isCone) {
    if (reg.argSize() >= 2 && reg.arg2().isNegativeResult()) {
      // no cylinder with a negative radius
      return F.NIL;
    }
    if (reg.argSize() >= 1 && reg.arg1().isList2() && engine
        .evaluate(F.Total(F.Sqr(F.Subtract(reg.arg1().first(), reg.arg1().second())))).isZero()) {
      // equal end points: a disk without 3-volume
      return S.Undefined;
    }
    IExpr vol = RegionPrimitives.cylinderVolume(reg, engine);
    if (isCone) {
      vol = engine.evaluate(F.Times(F.C1D3, vol));
    }
    return vol;
  }

  private IExpr ball(IAST reg, EvalEngine engine) {
    IExpr c = F.List(F.C0, F.C0, F.C0);
    IExpr r = F.C1;

    if (reg.argSize() >= 1) {
      c = reg.arg1();
      if (c.isList() && c.argSize() != 3) {
        return S.Undefined;
      }
    }
    if (reg.argSize() >= 2) {
      r = reg.arg2();
    }

    return engine.evaluate(F.Times(F.QQ(4, 3), S.Pi, F.Power(r, F.C3)));
  }

  private IExpr ellipsoid(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 2) {
      IExpr c = reg.arg1();
      IExpr radii = reg.arg2();
      if (c.isList() && radii.isList()) {
        if (c.argSize() == 3 && (radii.isListOfLists() || radii.argSize() == 3)) {
          IExpr axes = RegionPrimitives.ellipsoidAxesProduct(radii, 3, engine);
          return axes.isPresent() ? engine.evaluate(F.Times(F.QQ(4, 3), S.Pi, axes)) : F.NIL;
        }
        return S.Undefined;
      }
    }
    return F.NIL;
  }

  private IExpr simplex(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 1 && reg.arg1().isList()) {
      IAST pts = (IAST) reg.arg1();
      if (pts.argSize() == 4) { // 3D Simplex / Tetrahedron
        IExpr p1 = pts.arg1();
        IExpr p2 = pts.arg2();
        IExpr p3 = pts.arg3();
        IExpr p4 = pts.arg4();

        if (p1.isList() && p1.argSize() == 3) {
          IAST mat = F.List(engine.evaluate(F.Subtract(p2, p1)),
              engine.evaluate(F.Subtract(p3, p1)), engine.evaluate(F.Subtract(p4, p1)));
          return engine.evaluate(F.Times(F.QQ(1, 6), F.Abs(F.Det(mat))));
        }
        return S.Undefined;
      } else {
        return S.Undefined;
      }
    }
    return F.NIL;
  }

  /**
   * An unbounded region has infinite volume, but only if it is three dimensional - otherwise the
   * three dimensional volume is <code>Undefined</code>.
   */
  private IExpr unboundedVolume(IAST reg, EvalEngine engine) {
    int dim = RegionDimension.getRegionDimension(reg);
    if (dim < 0) {
      return F.NIL;
    }
    return dim == 3 ? F.CInfinity : S.Undefined;
  }

  private IExpr platonicSolid(IAST reg, EvalEngine engine) {
    RegionPrimitives.SolidSpec spec = RegionPrimitives.parsePlatonicSolid(reg);
    if (spec == null) {
      return F.NIL;
    }
    return RegionPrimitives.platonicVolume(((IBuiltInSymbol) reg.head()).ordinal(), spec.edge,
        engine);
  }

  private IExpr parallelepiped(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 2) {
      IExpr base = reg.arg1();
      IExpr vecs = reg.arg2();
      if (base.isList() && vecs.isList()) {
        if (base.argSize() == 3 && vecs.argSize() == 3) {
          return engine.evaluate(F.Abs(F.Det(vecs)));
        }
        return S.Undefined;
      }
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_5;
  }
}
