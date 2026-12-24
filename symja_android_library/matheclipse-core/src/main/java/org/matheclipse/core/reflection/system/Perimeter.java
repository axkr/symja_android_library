package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>Perimeter(region)</code> - the arc length of the boundary of a two dimensional region.
 *
 * <p>
 * The perimeter of a region whose {@link RegionDimension} is not two is <code>Undefined</code>.
 * That test is done centrally in {@link #evaluate(IAST, EvalEngine)}, so a head which has no closed
 * form perimeter still answers <code>Undefined</code> rather than staying unevaluated.
 */
// CPD-OFF per-measure dispatch over region heads
public class Perimeter extends AbstractFunctionOptionEvaluator {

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

  /** The perimeter of the region, computed without looking at the options. */
  private static IExpr measure(final IAST ast, int argSize, IExpr[] options,
      EvalEngine engine) {
    // argSize is the number of positional arguments - the trailing options are already stripped
    if (argSize >= 3) {
      return parametricPerimeter(ast, argSize, options, engine);
      // CPD-ON
    }
    if (argSize != 1) {
      return F.NIL;
    }
    IExpr arg1 = RegionPrimitives.normalizedRegion(ast.arg1());

    if (arg1.isAST() && arg1.isBuiltInFunction()) {
      IAST geoForm = (IAST) arg1;
      if (RegionPrimitives.dimensionMatch(geoForm, 2) == RegionPrimitives.DIMENSION_DIFFERS) {
        // the perimeter of a region of dimension zero, one, three or higher is undefined
        return S.Undefined;
      }
      if (Area.isFlat(geoForm, engine)) {
        return S.Undefined;
      }
      return perimeter(geoForm, engine);
    }
    return F.NIL;
  }

  /**
   * <code>Perimeter({x1,x2}, {s,smin,smax}, {t,tmin,tmax})</code> - the perimeter of a parametrized
   * region, which is the total arc length of the image of the four edges of the parameter
   * rectangle.
   *
   * @return {@link F#NIL} if the arguments are not a coordinate vector and two parameter ranges
   */
  private static IExpr parametricPerimeter(IAST ast, int argSize, IExpr[] options,
      EvalEngine engine) {
    RegionPrimitives.ParametricSurface surface =
        RegionPrimitives.parseParametricSurface(ast, argSize);
    if (surface == null) {
      return F.NIL;
    }
    RegionPrimitives.ParameterRange s = surface.s;
    RegionPrimitives.ParameterRange t = surface.t;
    IAST coordinates = surface.coordinates;
    boolean numeric = RegionPrimitives.requestsNumericIntegration(options);
    // the four edges of the parameter rectangle, each traversed once
    IExpr[] edges = new IExpr[] {//
        RegionPrimitives.curveArcLength(coordinates, s, t, t.min, numeric, engine), //
        RegionPrimitives.curveArcLength(coordinates, t, s, s.max, numeric, engine), //
        RegionPrimitives.curveArcLength(coordinates, s, t, t.max, numeric, engine), //
        RegionPrimitives.curveArcLength(coordinates, t, s, s.min, numeric, engine)};
    IASTAppendable sum = F.PlusAlloc(4);
    for (IExpr edge : edges) {
      if (edge.isNIL()) {
        return F.NIL;
      }
      sum.append(edge);
    }
    return engine.evaluate(sum);
  }

  /**
   * The closed form perimeter of a two dimensional region primitive.
   *
   * @return {@link F#NIL} if <code>geoForm</code> is not a supported region
   */
  private static IExpr perimeter(IAST geoForm, EvalEngine engine) {
    int headID = geoForm.headID();
    if (headID < 0) {
      return F.NIL;
    }
    switch (headID) {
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
      case ID.DiskSegment:
        return diskSegment(geoForm, engine);
      case ID.StadiumShape:
      case ID.CapsuleShape:
        // in the plane a capsule is a stadium
        return stadiumShape(geoForm, engine);
      case ID.Parallelogram:
        return parallelogram(geoForm, engine);
      case ID.EmptyRegion:
        return RegionPrimitives.emptyRegionMeasure(geoForm);
      case ID.HalfPlane:
      case ID.InfinitePlane:
      case ID.HalfSpace:
      case ID.FullRegion:
        // an unbounded two dimensional region has an infinite perimeter
        return F.CInfinity;
      case ID.Sphere:
      case ID.Torus:
        // A smooth closed surface bounds nothing, so it falls back to the topological boundary in
        // the surrounding space, which for a set with empty interior is the set itself - and the
        // arc length of a two dimensional set is infinite.
        //
        // This is a property of the *closed surface*, not of the embedding dimension: a flat
        // Triangle or Polygon in space is a polytope whose boundary is its combinatorial edge
        // cycle, so it keeps the finite perimeter computed above. Both readings are confirmed
        // against Wolfram, so do not "fix" one of them into the other.
        return F.CInfinity;
    }
    return F.NIL;
  }

  /**
   * The chord <code>2*r*Sin(theta/2)</code> plus the arc <code>r*theta</code>. The perimeter of an
   * elliptical segment has no closed form.
   */
  private static IExpr diskSegment(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.DiskSegmentSpec spec = RegionPrimitives.parseDiskSegment(geoForm, engine);
    if (spec == null || !spec.isCircular()) {
      return F.NIL;
    }
    if (spec.angle.isNegativeResult()) {
      return S.Undefined;
    }
    return engine.evaluate(F.Plus(//
        F.Times(F.C2, spec.rx, F.Sin(F.Times(F.C1D2, spec.angle))), //
        F.Times(spec.rx, spec.angle)));
  }

  /** The two straight sides <code>2*d</code> plus the two semicircular caps <code>2*Pi*r</code>. */
  private static IExpr stadiumShape(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.StadiumSpec spec = RegionPrimitives.parsePlanarStadium(geoForm);
    if (spec == null) {
      return F.NIL;
    }
    return engine.evaluate(F.Plus(//
        F.Times(F.C2, RegionPrimitives.distance(spec.p1, spec.p2, engine)), //
        F.Times(F.C2, S.Pi, spec.radius)));
  }

  /**
   * The boundary of a full annulus is the pair of circles <code>2*Pi*(rInner + rOuter)</code>. The
   * boundary of a sector adds the two radial cuts instead of closing the circles.
   */
  private static IExpr annulus(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.AnnulusSpec spec = RegionPrimitives.parseAnnulus(geoForm, engine);
    if (spec == null) {
      return F.NIL;
    }
    if (spec.isFull()) {
      return engine.evaluate(F.Times(F.C2Pi, F.Plus(spec.innerRadius, spec.outerRadius)));
    }
    // the two arcs plus the two radial segments
    return engine.evaluate(F.Plus(//
        F.Times(spec.angle, F.Plus(spec.innerRadius, spec.outerRadius)), //
        F.Times(F.C2, F.Subtract(spec.outerRadius, spec.innerRadius))));
  }

  /** The two straight sides of the parallelogram, each of them twice. */
  private static IExpr parallelogram(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.ParallelogramSpec spec = RegionPrimitives.parseParallelogram(geoForm);
    if (spec == null) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.C2, //
        F.Plus(F.Norm(spec.vectors.arg1()), F.Norm(spec.vectors.arg2()))));
  }

  /** A two dimensional simplex is the triangle through its three corner points. */
  private static IExpr simplex(IAST geoForm, EvalEngine engine) {
    IAST vertices = RegionPrimitives.verticesOfSimplex(geoForm);
    return vertices.isNIL() ? F.NIL : RegionPrimitives.polygonPerimeter(vertices, engine);
  }

  /** <code>2*n*r*Sin(Pi/n)</code> for the regular <code>n</code>-gon of circumradius r. */
  private static IExpr regularPolygon(IAST geoForm, EvalEngine engine) {
    RegionPrimitives.RegularPolygonSpec spec = RegionPrimitives.parseRegularPolygon(geoForm);
    if (spec == null) {
      return F.NIL;
    }
    return engine.evaluate(
        F.Times(F.C2, spec.n, spec.radius, F.Sin(F.Times(S.Pi, F.Power(spec.n, F.CN1)))));
  }

  private static IExpr disk(IAST geoForm, EvalEngine engine) {
    if (geoForm.argSize() == 0) {
      return F.C2Pi;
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
      if (engine.evaluate(F.GreaterEqual(F.Abs(F.Subtract(t2, t1)), F.C2Pi)).isTrue()) {
        // a sector of a full turn or more is the whole disk, whose boundary is counted once
        return RegionPrimitives.ellipsePerimeter(r1, r2, engine);
      }
      return engine.evaluate(
          // [$ (r2*(-EllipticE(t1, 1 - r1^2/r2^2) + EllipticE(t2, 1 - r1^2/r2^2)) +
          // Sqrt(r1^2*Cos(t1)^2 + r2^2*Sin(t1)^2) +
          // Sqrt(r1^2*Cos(t2)^2 + r2^2*Sin(t2)^2))*UnitStep(2*Pi - Abs(-t1 + t2)) +
          // 4*r2*EllipticE(1 - r1^2/r2^2)*UnitStep(-2*Pi + Abs(-t1 + t2)) $]
          F.Plus(
              F.Times(
                  F.Plus(
                      F.Times(
                          r2, F
                              .Plus(
                                  F.Negate(F.EllipticE(t1,
                                      F.Plus(F.C1,
                                          F.Times(F.CN1, F.Sqr(r1), F.Power(r2, F.CN2))))),
                                  F.EllipticE(t2,
                                      F.Plus(F.C1,
                                          F.Times(F.CN1, F.Sqr(r1), F.Power(r2, F.CN2)))))),
                      F.Sqrt(F.Plus(F.Times(F.Sqr(r1), F.Sqr(F.Cos(t1))),
                          F.Times(F.Sqr(r2), F.Sqr(F.Sin(t1))))),
                      F.Sqrt(F.Plus(F.Times(F.Sqr(r1), F.Sqr(F.Cos(t2))),
                          F.Times(F.Sqr(r2), F.Sqr(F.Sin(t2)))))),
                  F.UnitStep(F.Subtract(F.C2Pi, F.Abs(F.Plus(F.Negate(t1), t2))))),
              F.Times(F.C4, r2,
                  F.EllipticE(F.Plus(F.C1, F.Times(F.CN1, F.Sqr(r1), F.Power(r2, F.CN2)))),
                  F.UnitStep(F.Plus(F.CN2Pi, F.Abs(F.Plus(F.Negate(t1), t2)))))) // $$;
      );
    }
    return RegionPrimitives.ellipsePerimeter(r1, r2, engine);
  }

  /** Twice the sum of the side lengths of an axis aligned box. */
  private static IExpr rectangle(IAST geoForm, EvalEngine engine) {
    IAST corners = RegionPrimitives.boxCorners(geoForm);
    if (corners.isNIL()) {
      return F.NIL;
    }
    IAST lower = (IAST) corners.arg1();
    IAST upper = (IAST) corners.arg2();
    return engine.evaluate(F.Times(F.C2, //
        F.Plus(F.Abs(F.Subtract(upper.arg1(), lower.arg1())), //
            F.Abs(F.Subtract(upper.arg2(), lower.arg2())))));
  }

  private static IExpr triangle(IAST geoForm, EvalEngine engine) {
    if (geoForm.argSize() == 0) {
      // the default triangle {{0,0},{1,0},{0,1}}
      return F.Plus(F.C2, F.CSqrt2);
    }
    if (geoForm.argSize() == 1 && geoForm.arg1().isList3()) {
      return RegionPrimitives.polygonPerimeter((IAST) geoForm.arg1(), engine);
    }
    return F.NIL;
  }

  /**
   * The perimeter of a <code>Polygon</code>: of a single boundary, the sum over several disjoint
   * components <code>Polygon({poly1, poly2, ...})</code>, and for components with holes
   * <code>Polygon(outer -> holes)</code> the boundaries of the holes count too.
   */
  private static IExpr polygon(IAST geoForm, EvalEngine engine) {
    if (geoForm.argSize() != 1) {
      return F.NIL;
    }
    IExpr spec = geoForm.arg1();
    if (spec.isRuleAST()) {
      IExpr outer = boundaryPerimeter(spec.first(), engine);
      IExpr holes = boundaryPerimeter(spec.second(), engine);
      if (outer.isNIL() || holes.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Plus(outer, holes));
    }
    return boundaryPerimeter(spec, engine);
  }

  /** The length of one boundary, or the summed length of a list of boundaries. */
  private static IExpr boundaryPerimeter(IExpr spec, EvalEngine engine) {
    return RegionPrimitives.sumOverBoundaries(spec,
        list -> RegionPrimitives.polygonPerimeter(list, engine), engine);
  }

  private static @AllowNIL IExpr ellipsoid(IAST geoForm, EvalEngine engine) {
    if (geoForm.argSize() == 2) {
      IExpr center = geoForm.arg1();
      IExpr radii = geoForm.arg2();
      if (center.isVector() == 2 && radii.isVector() == 2) {
        IAST r = (IAST) radii.normal(false);
        return RegionPrimitives.ellipsePerimeter(r.arg1(), r.arg2(), engine);
      }
      IExpr matrix = RegionPrimitives.ellipsoidMatrix(radii, 2, engine);
      if (center.isVector() == 2 && matrix.isPresent()) {
        // the semi-axes are the square roots of the eigenvalues of the matrix
        IExpr eigenvalues = engine.evaluate(F.Eigenvalues(matrix));
        if (eigenvalues.isList2()) {
          IExpr r1 = engine.evaluate(F.Sqrt(eigenvalues.first()));
          IExpr r2 = engine.evaluate(F.Sqrt(eigenvalues.second()));
          // the larger semi-axis last: 12*EllipticE(5/9) and not 8*EllipticE(-5/4)
          return engine.evaluate(F.Greater(r1, r2)).isTrue()
              ? RegionPrimitives.ellipsePerimeter(r2, r1, engine)
              : RegionPrimitives.ellipsePerimeter(r1, r2, engine);
        }
      }
    }
    return F.NIL;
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
    // Perimeter(reg) and Perimeter({x1,x2}, {s,smin,smax}, {t,tmin,tmax}, chart)
    return ARGS_1_4;
  }
}
