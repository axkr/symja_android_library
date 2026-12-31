package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.GeometricRegionFunctions;
import org.matheclipse.core.builtin.MeshFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.ParametricMeasure;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;


public class RegionMeasure extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.isAST1() && RegionQ.isNoRegion(ast.arg1())) {
      return RegionQ.checkRegion(S.RegionMeasure, ast.arg1(), engine);
    }
    if (ast.argSize() > 1 && ast.last().isRuleAST()) {
      // the options AccuracyGoal, Assumptions, PrecisionGoal, WorkingPrecision, ...
      IExpr measure = RegionPrimitives.measureWithOptions(ast, engine);
      if (measure.isPresent()) {
        return measure;
      }
    }
    if (ast.argSize() >= 2 && ast.arg2().isListOfLists()) {
      // RegionMeasure(f, {{u,umin,umax}, ...}) and a chart as third argument
      return ParametricMeasure.measure(ast.arg1(), (IAST) ast.arg2(),
          ast.isAST3() ? ast.arg3() : F.NIL, engine);
    }
    if (ast.isAST3()) {
      return F.NIL;
    }
    if (ast.isAST1()) {
      IExpr transformed = GeometricRegionFunctions.transformedMeasure(ast.arg1(), engine);
      if (transformed.isPresent()) {
        return transformed;
      }
    }
    IExpr arg1 = RegionPrimitives.normalizedRegion(ast.arg1());
    if (MeshFunctions.isMeshRegion(arg1)) {
      int embeddingDimension = MeshFunctions.embeddingDimension((IAST) arg1);
      if (embeddingDimension == 3) {
        return dimensionalMeasure(MeshFunctions.volume3D((IAST) arg1, engine), 3, ast, engine);
      }
      if (embeddingDimension == 2) {
        return dimensionalMeasure(MeshFunctions.area2D((IAST) arg1, engine), 2, ast, engine);
      }
    }
    if (RegionPrimitives.isSinglePoint(arg1)) {
      return dimensionalMeasure(F.C1, 0, ast, engine);
    }
    final IExpr degenerate = RegionPrimitives.degenerateMeasure(arg1);
    if (degenerate != null) {
      if (arg1.isAST(S.Disk, 3) && arg1.second().isList2() && !ast.isAST2()
          && ((IAST) arg1.second()).forAll(IExpr::isNonNegativeResult)) {
        // the segment, which an ellipse with a semi-axis 0 is
        return engine
            .evaluate(F.Times(F.C2, F.Plus(arg1.second().first(), arg1.second().second())));
      }
      if (arg1.isAST(S.Ellipsoid, 3) && !ast.isAST2()) {
        return arg1.first().isList2() ? S.Indeterminate : S.Undefined;
      }
      return F.NIL;
    }
    if (ast.isAST2()) {
      int regionDimension = Area.isFlatTriangle(arg1, engine) ? 1
          : RegionDimension.getRegionDimension(arg1);
      if (regionDimension < 0) {
        return F.NIL;
      }
      IExpr measure = evaluateMeasure(arg1, engine);
      return dimensionalMeasure(measure, regionDimension, ast, engine);
    }
    return evaluateMeasure(arg1, engine);
  }

  /**
   * <code>RegionMeasure(region, d)</code> asks for the <code>d</code>-dimensional measure: below
   * the dimension of the region it is infinite, above it the region is a null set.
   */
  private static IExpr dimensionalMeasure(IExpr measure, int regionDimension, IAST ast,
      EvalEngine engine) {
    if (!ast.isAST2()) {
      return measure;
    }
    int dimension = ast.arg2().toIntDefault();
    if (dimension < 0) {
      return F.NIL;
    }
    if (dimension < regionDimension) {
      return F.CInfinity;
    }
    if (dimension > regionDimension) {
      return F.C0;
    }
    return measure;
  }

  /** The length of the segment which a triangle with its corners on a line is. */
  static @AllowNIL IExpr flatTriangleLength(IAST triangle, EvalEngine engine) {
    // the way around the corners goes there and back
    final IExpr around = RegionPrimitives.polygonPerimeter((IAST) triangle.arg1(), engine);
    return around.isPresent() ? engine.evaluate(F.Times(F.C1D2, around)) : F.NIL;
  }

  /** The total length of the parts of an interval. */
  private static @AllowNIL IExpr intervalMeasure(IAST interval, EvalEngine engine) {
    IASTAppendable lengths = F.PlusAlloc(interval.argSize());
    for (IExpr part : interval) {
      if (!part.isList2()) {
        return F.NIL;
      }
      lengths.append(F.Subtract(part.second(), part.first()));
    }
    return interval.argSize() == 0 ? F.NIL : engine.evaluate(lengths);
  }

  private IExpr evaluateMeasure(IExpr arg1, EvalEngine engine) {

    if (arg1.isAST()) {
      IAST reg = (IAST) arg1;
      IExpr head = reg.head();
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.BooleanRegion:
            return BooleanRegions.measure(reg, engine);
          case ID.Point:
            return pointMeasure(reg, engine);
          case ID.Line:
            return lineMeasure(reg, engine);
          case ID.Interval:
            return intervalMeasure(reg, engine);
          case ID.Circle:
            return circleMeasure(reg, engine);
          case ID.Disk:
            return diskMeasure(reg, engine);
          case ID.Rectangle:
          case ID.Cuboid:
            return boxMeasure(reg, engine);
          case ID.Triangle:
            if (reg.argSize() == 0)
              return F.C1D2;
            IExpr area = S.Area.of(engine, reg);
            if (area == S.Undefined) {
              return flatTriangleLength(reg, engine);
            }
            return area.isPresent() ? area : F.NIL;
          case ID.Polygon:
            return polygonMeasure(reg, engine);
          case ID.Ball:
            return ballMeasure(reg, engine);
          case ID.Sphere:
            return sphereMeasure(reg, engine);
          case ID.Ellipsoid:
            return ellipsoidMeasure(reg, engine);
          case ID.Cylinder:
            return RegionPrimitives.cylinderVolume(reg, engine);
          case ID.Prism:
            return RegionPrimitives.prismVolume(reg, engine);
          case ID.Pyramid:
            return RegionPrimitives.pyramidVolume(reg, engine);
          case ID.RegionProduct:
            return RegionPrimitives.productMeasure(reg, engine);
          case ID.Cone:
            return coneMeasure(reg, engine);
          case ID.Simplex:
            return simplexMeasure(reg, engine);
          case ID.Tetrahedron:
            if (RegionPrimitives.isCornerPointsForm(reg)) {
              return simplexMeasure(reg, engine);
            }
            return platonicSolidMeasure(reg, engine);
          case ID.Cube:
          case ID.Octahedron:
          case ID.Dodecahedron:
          case ID.Icosahedron:
            return platonicSolidMeasure(reg, engine);
          case ID.Parallelepiped:
            return parallelepipedMeasure(reg, engine);
          case ID.Torus:
          case ID.FilledTorus:
            return torusMeasure(reg, engine);
          case ID.Parallelogram:
            return parallelogramMeasure(reg, engine);
          case ID.HalfPlane:
          case ID.InfinitePlane:
          case ID.InfiniteLine:
          case ID.HalfLine:
            return F.CInfinity;
          case ID.HalfSpace:
            return RegionPrimitives.parseHalfSpace(reg, engine) == null ? F.NIL : F.CInfinity;
          case ID.SphericalShell:
            return sphericalShellMeasure(reg, engine);
          case ID.CapsuleShape:
            return capsuleShapeMeasure(reg, engine);
          case ID.StadiumShape:
          case ID.DiskSegment:
          case ID.Annulus:
            // the measure of a two dimensional region is its area
            return S.Area.of(engine, reg);
          case ID.ImplicitRegion:
          case ID.ParametricRegion:
            return IntegrateRegions.measure(reg, 0, engine);
          case ID.EmptyRegion:
            return reg.argSize() == 1 ? F.C0 : F.NIL;
          case ID.FullRegion:
            return reg.argSize() == 1 && reg.arg1().toIntDefault() > 0 ? F.CInfinity : F.NIL;
        }
      }
    }
    return F.NIL;
  }

  private IExpr pointMeasure(IAST reg, EvalEngine engine) {
    IAST pts = RegionPrimitives.multiPoints(reg);
    if (pts.isPresent()) {
      // Point[{{...}, {...}}] -> count points
      return F.ZZ(pts.argSize());
    }
    return reg.argSize() == 1 ? F.C1 : F.NIL;
  }

  // CPD-OFF polyline length kept in each function's own form
  private IExpr lineMeasure(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 1 && reg.arg1().isList()) {
      IAST pts = (IAST) reg.arg1();
      if (pts.argSize() >= 2) {
        // CPD-ON
        // the segment lengths are added up once
        return engine.evaluate(
            F.intSum(i -> F.Norm(F.Subtract(pts.get(i), pts.get(i + 1))), 1, pts.argSize() - 1,
                false));
      }
    }
    return F.NIL;
  }

  private IExpr circleMeasure(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 3) {
      // the length of an arc
      return S.ArcLength.of(engine, reg);
    }
    IExpr r = F.C1;
    if (reg.argSize() >= 2) {
      r = reg.arg2();
    }
    return RegionPrimitives.ellipsePerimeter(r, engine);
  }

  private IExpr diskMeasure(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 0) {
      return S.Pi;
    }
    if (reg.argSize() == 3) {
      // the area of a sector
      return S.Area.of(engine, reg);
    }
    IExpr r = F.C1;
    if (reg.argSize() >= 2) {
      r = reg.arg2();
    }
    if (r.isList2()) {
      IExpr r1 = ((IAST) r).arg1();
      IExpr r2 = ((IAST) r).arg2();
      return engine.evaluate(F.Times(S.Pi, r1, r2));
    }
    return engine.evaluate(F.Times(S.Pi, F.Sqr(r)));
  }

  private IExpr boxMeasure(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 0) {
      return F.C1;
    } else if (reg.argSize() == 1) {
      if (reg.arg1().isList()) {
        return F.C1;
      }
    } else if (reg.argSize() == 2) {
      if (reg.arg1().isList() && reg.arg2().isList()) {
        IAST p1 = (IAST) reg.arg1();
        IAST p2 = (IAST) reg.arg2();
        if (p1.argSize() == p2.argSize()) {
          IExpr prod = F.C1;
          for (int i = 1; i <= p1.argSize(); i++) {
            prod = F.Times(prod, F.Subtract(p2.get(i), p1.get(i)));
          }
          return engine.evaluate(F.Abs(prod));
        }
      }
    }
    return F.NIL;
  }

  private @AllowNIL IExpr polygonMeasure(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 1 && reg.arg1().isList() && reg.arg1().argSize() >= 3
        && ((IAST) reg.arg1()).forAll(IExpr::isList2)) {
      // the plane polygon with the area of Area: a self-intersecting one by the even-odd rule
      return RegionPrimitives.polygonArea((IAST) reg.arg1(), engine);
    }
    if (reg.argSize() == 1 && reg.arg1().isList() && reg.arg1().argSize() > 0
        && (isSpaceFace(reg.arg1())
            || ((IAST) reg.arg1()).forAll(RegionMeasure::isSpaceFace))) {
      // one or several faces in space, such as the boundary of a cuboid
      IAST faces = isSpaceFace(reg.arg1()) ? F.list(reg.arg1()) : (IAST) reg.arg1();
      return faces.argSize() > 1 && RegionPrimitives.facesMayOverlap(faces, engine) ? F.NIL
          : facesMeasure(faces, engine);
    }
    return F.NIL;
  }

  /** The sum of the areas of faces in space, a face which crosses itself by the even-odd rule. */
  private static @AllowNIL IExpr facesMeasure(IAST faces, EvalEngine engine) {
    IASTAppendable sum = F.PlusAlloc(4);
    IASTAppendable simpleFaces = F.ListAlloc(faces.argSize());
    for (int i = 1; i < faces.size(); i++) {
      engine.checkTimeLimit();
      IAST face = (IAST) faces.get(i);
      if (RegionPrimitives.isCrossingSpacePolygon(face, engine)) {
        IExpr area = RegionPrimitives.crossingSpacePolygonArea(face, engine);
        if (area.isNIL()) {
          return F.NIL;
        }
        sum.append(area);
      } else {
        simpleFaces.append(face);
      }
    }
    if (simpleFaces.argSize() > 0) {
      IExpr area = engine.evaluate(F.unaryAST1(S.Area, F.unaryAST1(S.Polygon,
          simpleFaces.argSize() == 1 ? simpleFaces.arg1() : simpleFaces)));
      if (area.isAST(S.Area)) {
        return F.NIL;
      }
      sum.append(area);
    }
    return engine.evaluate(sum);
  }

  /** At least three points in space. */
  private static boolean isSpaceFace(IExpr points) {
    return points.isList() && points.argSize() >= 3 && ((IAST) points).forAll(IExpr::isList3);
  }

  // CPD-OFF polyline length kept in each function's own form
  private IExpr ballMeasure(IAST reg, EvalEngine engine) {
    RegionPrimitives.BallSpec ball = RegionPrimitives.parseBall(reg);
    int dim = ball.center.isList() ? ball.center.argSize() : 3;
    IExpr r = ball.radius;

    // Exact N-dimensional volume formulation: V = (Pi^(dim/2) / Gamma(dim/2 + 1)) * r^dim
    IExpr piPow = F.Power(S.Pi, F.QQ(dim, 2));
    IExpr rPow = F.Power(r, F.ZZ(dim));
    // CPD-ON
    IExpr gamma = F.Gamma(F.Plus(F.QQ(dim, 2), F.C1));
    return engine.evaluate(F.Divide(F.Times(piPow, rPow), gamma));
  }

  // CPD-OFF polyline length kept in each function's own form
  private IExpr sphereMeasure(IAST reg, EvalEngine engine) {
    RegionPrimitives.BallSpec ball = RegionPrimitives.parseBall(reg);
    int dim = ball.center.isList() ? ball.center.argSize() : 3;
    IExpr r = ball.radius;

    // Exact N-dimensional surface formulation: A = 2 * Pi^(dim/2) / Gamma(dim/2) * r^(dim-1)
    IExpr piPow = F.Power(S.Pi, F.QQ(dim, 2));
    IExpr rPow = F.Power(r, F.ZZ(dim - 1));
    // CPD-ON
    IExpr gamma = F.Gamma(F.QQ(dim, 2));
    return engine.evaluate(F.Divide(F.Times(F.C2, piPow, rPow), gamma));
  }

  private IExpr ellipsoidMeasure(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 2) {
      IExpr c = reg.arg1();
      IExpr radii = reg.arg2();
      if (c.isList() && radii.isList() && c.argSize() == radii.argSize()) {
        int dim = c.argSize();
        IExpr piPow = F.Power(S.Pi, F.QQ(dim, 2));
        IExpr gamma = F.Gamma(F.Plus(F.QQ(dim, 2), F.C1));
        IExpr prod = RegionPrimitives.ellipsoidAxesProduct(radii, dim, engine);
        if (prod.isNIL()) {
          return F.NIL;
        }
        return engine.evaluate(F.Divide(F.Times(piPow, prod), gamma));
      }
    }
    return F.NIL;
  }

  private IExpr coneMeasure(IAST reg, EvalEngine engine) {
    IExpr cyl = RegionPrimitives.cylinderVolume(reg, engine);
    if (cyl.isPresent()) {
      return engine.evaluate(F.Times(F.C1D3, cyl));
    }
    return F.NIL;
  }

  private IExpr simplexMeasure(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 1 && reg.arg1().isList()) {
      IAST pts = (IAST) reg.arg1();
      int n = pts.argSize() - 1;
      if (n == 0 && pts.arg1().isList()) {
        // the counting measure of a point
        return F.C1;
      }
      if (n > 0) {
        IExpr p0 = pts.arg1();
        IASTAppendable mat = F.ListAlloc(n);
        for (int i = 2; i <= pts.argSize(); i++) {
          mat.append(engine.evaluate(F.Subtract(pts.get(i), p0)));
        }
        IExpr fact = engine.evaluate(F.Factorial(F.ZZ(n)));
        if (p0.isList() && p0.argSize() != n) {
          if (p0.argSize() < n) {
            return F.NIL;
          }
          // a simplex of a lower dimension than its space: the Gram determinant of its edges
          return engine.evaluate(
              F.Divide(F.Sqrt(F.Det(LinearAlgebraUtil.dotTogether(engine, mat,
                  F.Transpose(mat)))), fact));
        }
        IExpr det = engine.evaluate(F.Det(mat));
        return engine.evaluate(F.Divide(F.Abs(det), fact));
      }
    }
    return F.NIL;
  }

  /**
   * The surface area <code>4*Pi^2*R*r</code> of a <code>Torus</code> and the volume
   * <code>2*Pi^2*R*r^2</code> of a <code>FilledTorus</code>.
   */
  private IExpr torusMeasure(IAST reg, EvalEngine engine) {
    RegionPrimitives.TorusSpec spec = RegionPrimitives.parseTorus(reg, engine);
    if (spec == null) {
      return F.NIL;
    }
    if (reg.head() == S.FilledTorus) {
      return engine.evaluate(F.Times(F.C2, F.Sqr(S.Pi), spec.major, F.Sqr(spec.minor)));
    }
    return engine.evaluate(F.Times(F.C4, F.Sqr(S.Pi), spec.major, spec.minor));
  }

  /** The measure of a full dimensional shell or capsule is its volume. */
  private IExpr sphericalShellMeasure(IAST reg, EvalEngine engine) {
    return RegionPrimitives.sphericalShellVolume(reg, engine);
  }

  private IExpr capsuleShapeMeasure(IAST reg, EvalEngine engine) {
    return RegionPrimitives.capsuleShapeVolume(reg, engine);
  }

  private IExpr parallelogramMeasure(IAST reg, EvalEngine engine) {
    RegionPrimitives.ParallelogramSpec spec = RegionPrimitives.parseParallelogram(reg);
    if (spec == null) {
      return F.NIL;
    }
    return RegionPrimitives.parallelogramArea(spec, engine);
  }

  /** The measure of a full dimensional platonic solid is its volume. */
  private IExpr platonicSolidMeasure(IAST reg, EvalEngine engine) {
    RegionPrimitives.SolidSpec spec = RegionPrimitives.parsePlatonicSolid(reg);
    if (spec == null) {
      return F.NIL;
    }
    return RegionPrimitives.platonicVolume(((IBuiltInSymbol) reg.head()).ordinal(), spec.edge,
        engine);
  }

  private IExpr parallelepipedMeasure(IAST reg, EvalEngine engine) {
    if (reg.argSize() == 2 && reg.arg2().isList()) {
      IAST vecs = (IAST) reg.arg2();
      if (vecs.argSize() > 0 && vecs.argSize() < vecs.arg1().argSize()) {
        // fewer edges than coordinates: the root of the Gram determinant
        return engine.evaluate(F.Sqrt(F.Det(LinearAlgebraUtil.dotTogether(engine, vecs,
            F.Transpose(vecs)))));
      }
      IExpr det = engine.evaluate(F.Det(vecs));
      return engine.evaluate(F.Abs(det));
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_3;
  }
}
