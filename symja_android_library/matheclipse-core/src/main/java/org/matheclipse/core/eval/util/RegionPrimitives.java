package org.matheclipse.core.eval.util;

import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.matheclipse.core.builtin.GeometricRegionFunctions;
import org.matheclipse.core.builtin.MeshFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;

/**
 * Argument parsing and closed form measures for the geometric region primitives which are shared
 * between {@link org.matheclipse.core.reflection.system.Volume},
 * {@link org.matheclipse.core.reflection.system.SurfaceArea},
 * {@link org.matheclipse.core.reflection.system.RegionMeasure} and the other <code>Region*</code>
 * functions.
 */
public class RegionPrimitives {

  private RegionPrimitives() {}

  // ---------------------------------------------------------------- platonic solids

  /**
   * The center point and the edge length of one of the five platonic solids
   * <code>Tetrahedron, Cube, Octahedron, Dodecahedron, Icosahedron</code>.
   */
  public static final class SolidSpec {
    public final IExpr center;
    public final IExpr edge;

    private SolidSpec(IExpr center, IExpr edge) {
      this.center = center;
      this.edge = edge;
    }
  }

  private static boolean isCoordinateVector(IExpr expr, int size) {
    return expr.isList() && expr.argSize() == size && !((IAST) expr).arg1().isList();
  }

  /**
   * Parse the argument forms of a platonic solid.
   *
   * <pre>
   * X()                 center {0,0,0}, edge length 1
   * X(l)                edge length l
   * X({x,y,z})          center {x,y,z}, edge length 1
   * X({theta,phi})      rotated, center {0,0,0}, edge length 1
   * X(c, l)             center c, edge length l
   * X({theta,phi}, l)   rotated, edge length l
   * X({theta,phi}, c, l)
   * </pre>
   *
   * The <code>{theta,phi}</code> orientation does not change any of the measures, so it is accepted
   * and ignored here.
   *
   * @return <code>null</code> if the arguments don't match one of the forms above or if the edge
   *         length is negative
   */
  public static SolidSpec parsePlatonicSolid(IAST reg) {
    IExpr center = F.List(F.C0, F.C0, F.C0);
    IExpr edge = F.C1;
    switch (reg.argSize()) {
      case 0:
        break;
      case 1: {
        IExpr arg1 = reg.arg1();
        if (isCoordinateVector(arg1, 3)) {
          center = arg1;
        } else if (isCoordinateVector(arg1, 2)) {
          // {theta,phi} orientation
        } else if (arg1.isList()) {
          return null;
        } else {
          edge = arg1;
        }
        break;
      }
      case 2: {
        IExpr arg1 = reg.arg1();
        if (isCoordinateVector(arg1, 3)) {
          center = arg1;
        } else if (!isCoordinateVector(arg1, 2)) {
          return null;
        }
        edge = reg.arg2();
        if (edge.isList()) {
          return null;
        }
        break;
      }
      case 3: {
        if (!isCoordinateVector(reg.arg1(), 2) || !isCoordinateVector(reg.arg2(), 3)) {
          return null;
        }
        center = reg.arg2();
        edge = reg.arg3();
        if (edge.isList()) {
          return null;
        }
        break;
      }
      default:
        return null;
    }
    if (edge.isNegativeResult()) {
      return null;
    }
    return new SolidSpec(center, edge);
  }

  /**
   * <code>Tetrahedron({p1,p2,p3,p4})</code> is the general tetrahedron through four corner points,
   * not the regular solid.
   */
  public static boolean isCornerPointsForm(IAST reg) {
    return reg.argSize() == 1 && reg.arg1().isListOfLists();
  }

  /**
   * The corner points of a solid tetrahedron, which is given as
   * <code>Tetrahedron({p1,p2,p3,p4})</code> or as <code>Simplex({p1,p2,p3,p4})</code> in space, or
   * of the regular <code>Tetrahedron()</code> with the edge length 1 and the center in the origin.
   *
   * @return {@link F#NIL} for another region
   */
  public static @AllowNIL IAST tetrahedronCorners(IAST reg) {
    if ((reg.isAST(S.Tetrahedron) || reg.isAST(S.Simplex)) && isCornerPointsForm(reg)
        && reg.arg1().argSize() == 4 && ((IAST) reg.arg1()).forAll(IExpr::isList3)) {
      return (IAST) reg.arg1();
    }
    if (reg.isAST(S.Tetrahedron, 1)) {
      // the base is parallel to the x-y-plane, one of its corners lies over the x-axis
      final IExpr low = F.Divide(F.CN1, F.Times(F.C2, F.Sqrt(F.C6)));
      final IExpr back = F.Divide(F.CN1, F.Times(F.C2, F.CSqrt3));
      return (IAST) EvalEngine.get()
          .evaluate(F.List(F.List(F.C0, F.C0, F.Times(F.C1D2, F.Sqrt(F.C3D2))),
              F.List(back, F.CN1D2, low), F.List(back, F.C1D2, low),
              F.List(F.Divide(F.C1, F.CSqrt3), F.C0, low)));
    }
    return F.NIL;
  }

  /** The volume of a platonic solid with the given edge length. */
  public static IExpr platonicVolume(int ordinal, IExpr edge, EvalEngine engine) {
    IExpr cube = F.Power(edge, F.C3);
    switch (ordinal) {
      case ID.Tetrahedron:
        // a^3 / (6*Sqrt(2))
        return engine.evaluate(F.Divide(cube, F.Times(F.C6, F.Sqrt(F.C2))));
      case ID.Cube:
        return engine.evaluate(cube);
      case ID.Octahedron:
        // Sqrt(2)/3 * a^3
        return engine.evaluate(F.Times(F.C1D3, F.Sqrt(F.C2), cube));
      case ID.Dodecahedron:
        // (15+7*Sqrt(5))/4 * a^3
        return engine
            .evaluate(F.Times(F.C1D4, F.Plus(F.ZZ(15), F.Times(F.C7, F.Sqrt(F.C5))), cube));
      case ID.Icosahedron:
        // 5*(3+Sqrt(5))/12 * a^3
        return engine.evaluate(F.Times(F.QQ(5, 12), F.Plus(F.C3, F.Sqrt(F.C5)), cube));
    }
    return F.NIL;
  }

  /** The radius of the sphere through the corners of a platonic solid with the edge length 1. */
  public static IExpr platonicCircumradius(int ordinal) {
    switch (ordinal) {
      case ID.Tetrahedron:
        return F.Times(F.C1D4, F.Sqrt(F.C6));
      case ID.Cube:
        return F.Times(F.C1D2, F.CSqrt3);
      case ID.Octahedron:
        return F.C1DSqrt2;
      case ID.Dodecahedron:
        return F.Times(F.C1D4, F.Plus(F.CSqrt3, F.Sqrt(F.ZZ(15))));
      default:
        // Icosahedron
        return F.Times(F.C1D4, F.Sqrt(F.Plus(F.C10, F.Times(F.C2, F.CSqrt5))));
    }
  }

  /** The surface area of a platonic solid with the given edge length. */
  public static IExpr platonicSurfaceArea(int ordinal, IExpr edge, EvalEngine engine) {
    IExpr sqr = F.Sqr(edge);
    switch (ordinal) {
      case ID.Tetrahedron:
        return engine.evaluate(F.Times(F.Sqrt(F.C3), sqr));
      case ID.Cube:
        return engine.evaluate(F.Times(F.C6, sqr));
      case ID.Octahedron:
        return engine.evaluate(F.Times(F.C2, F.Sqrt(F.C3), sqr));
      case ID.Dodecahedron:
        // 3*Sqrt(5*(5+2*Sqrt(5))) * a^2
        return engine.evaluate(
            F.Times(F.C3, F.Sqrt(F.Times(F.C5, F.Plus(F.C5, F.Times(F.C2, F.Sqrt(F.C5))))), sqr));
      case ID.Icosahedron:
        return engine.evaluate(F.Times(F.C5, F.Sqrt(F.C3), sqr));
    }
    return F.NIL;
  }

  /** <code>true</code> for the heads of the five platonic solids. */
  public static boolean isPlatonicSolid(IExpr head) {
    if (head.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.Tetrahedron:
        case ID.Cube:
        case ID.Octahedron:
        case ID.Dodecahedron:
        case ID.Icosahedron:
          return true;
      }
    }
    return false;
  }

  // ---------------------------------------------------------------- Torus / FilledTorus

  /**
   * A <code>Torus</code> or <code>FilledTorus</code>. <code>Torus(c, {rInner, rOuter})</code> is
   * given by its inner and outer radius; <code>major</code> is the radius of the center circle and
   * <code>minor</code> the radius of the tube.
   */
  public static final class TorusSpec {
    public final IExpr center;
    public final IExpr major;
    public final IExpr minor;

    private TorusSpec(IExpr center, IExpr major, IExpr minor) {
      this.center = center;
      this.major = major;
      this.minor = minor;
    }
  }

  /**
   * Parse <code>Torus()</code>, which is equivalent to <code>Torus({0,0,0}, {1/2, 1})</code>, and
   * <code>Torus(c, {rInner, rOuter})</code>.
   *
   * @return <code>null</code> if the arguments don't match one of those forms
   */
  public static TorusSpec parseTorus(IAST reg, EvalEngine engine) {
    IExpr center = F.List(F.C0, F.C0, F.C0);
    IExpr rInner = F.C1D2;
    IExpr rOuter = F.C1;
    if (reg.argSize() == 2) {
      if (!isCoordinateVector(reg.arg1(), 3) || !reg.arg2().isList2()) {
        return null;
      }
      center = reg.arg1();
      rInner = ((IAST) reg.arg2()).arg1();
      rOuter = ((IAST) reg.arg2()).arg2();
    } else if (reg.argSize() != 0) {
      return null;
    }
    IExpr major = engine.evaluate(F.Times(F.C1D2, F.Plus(rOuter, rInner)));
    IExpr minor = engine.evaluate(F.Times(F.C1D2, F.Subtract(rOuter, rInner)));
    return new TorusSpec(center, major, minor);
  }

  // ---------------------------------------------------------------- Ball

  /**
   * The center and the radius of a <code>Ball</code>, <code>Sphere</code>, <code>Disk</code> or
   * <code>Circle</code>.
   */
  public static final class BallSpec {
    public final IExpr center;
    public final IExpr radius;

    private BallSpec(IExpr center, IExpr radius) {
      this.center = center;
      this.radius = radius;
    }
  }

  /**
   * The center and the radius of <code>Ball(c, r)</code>, <code>Sphere(c, r)</code>,
   * <code>Disk(c, r)</code> or <code>Circle(c, r)</code>. Without arguments the center is the
   * origin of the plane for <code>Disk</code> and <code>Circle</code>, of space otherwise; the
   * radius defaults to 1. The arguments are not checked: the center may not be a list.
   */
  public static BallSpec parseBall(IAST reg) {
    if (reg.argSize() == 0) {
      IExpr head = reg.head();
      return new BallSpec(head == S.Disk || head == S.Circle ? F.List(F.C0, F.C0)
          : F.List(F.C0, F.C0, F.C0), F.C1);
    }
    return new BallSpec(reg.arg1(), reg.argSize() >= 2 ? reg.arg2() : F.C1);
  }

  // ---------------------------------------------------------------- Disk

  /**
   * A radius which describes a region: a non-real number or a negative radius doesn't.
   *
   * @return <code>null</code> for a radius which is a non-real number or negative
   */
  public static IExpr validRadius(IExpr r, EvalEngine engine) {
    if (r.isNumber() && !r.isReal()) {
      return null;
    }
    if (r.isNegativeResult()) {
      return null;
    }
    return r;
  }

  /**
   * A radius <code>r</code> or the radii <code>{r1, r2, ...}</code> of a region.
   *
   * @return <code>null</code> if a radius is a non-real number or negative
   */
  public static IExpr validRadii(IExpr r, EvalEngine engine) {
    if (r.isList()) {
      IASTAppendable result = F.ListAlloc(r.argSize());
      for (IExpr ri : (IAST) r) {
        IExpr length = validRadius(ri, engine);
        if (length == null) {
          return null;
        }
        result.append(length);
      }
      return result;
    }
    return validRadius(r, engine);
  }

  /**
   * The radii and the optional angles of <code>Disk(c, ...)</code>: <code>r1 == r2</code> for a
   * circle, and <code>t1</code>, <code>t2</code> for a sector or <code>null</code> for the whole
   * disk.
   */
  public static final class DiskSpec {
    public final IExpr center;
    public final IExpr r1;
    public final IExpr r2;
    public final IExpr t1;
    public final IExpr t2;

    private DiskSpec(IExpr center, IExpr r1, IExpr r2, IExpr t1, IExpr t2) {
      this.center = center;
      this.r1 = r1;
      this.r2 = r2;
      this.t1 = t1;
      this.t2 = t2;
    }
  }

  /**
   * Parse <code>Disk(c)</code>, <code>Disk(c, r)</code>, <code>Disk(c, {r1, r2})</code> and the
   * sectors <code>Disk(c, r, {t1, t2})</code>. The radius defaults to 1; <code>Disk()</code> itself
   * is left to the caller.
   *
   * @return <code>null</code> if the arguments don't match one of those forms
   */
  public static DiskSpec parseDisk(IAST reg) {
    if (reg.argSize() < 1 || reg.argSize() > 3 || !reg.arg1().isList()) {
      return null;
    }
    IExpr r1 = F.C1;
    IExpr r2 = F.C1;
    if (reg.argSize() >= 2) {
      if (reg.arg2().isList2()) {
        r1 = reg.arg2().first();
        r2 = reg.arg2().second();
      } else if (!reg.arg2().isList()) {
        r1 = reg.arg2();
        r2 = r1;
      } else {
        return null;
      }
    }
    if (validRadius(r1, EvalEngine.get()) == null
        || validRadius(r2, EvalEngine.get()) == null) {
      // a negative or non-real radius describes no region
      return null;
    }
    if (reg.argSize() == 3) {
      if (!reg.arg3().isList2()) {
        return null;
      }
      IAST angles = orderedAngles((IAST) reg.arg3(), EvalEngine.get());
      return new DiskSpec(reg.arg1(), r1, r2, angles.arg1(), angles.arg2());
    }
    return new DiskSpec(reg.arg1(), r1, r2, null, null);
  }

  /**
   * A <code>Disk</code> or <code>Circle</code> in its shortest form: the radii <code>{r, r}</code>
   * are the radius <code>r</code>, and angles over a full turn or more are left out.
   *
   * @return <code>reg</code> itself if there is nothing to shorten
   */
  public static IAST roundForm(IAST reg, EvalEngine engine) {
    if (!reg.isAST(S.Disk) && !reg.isAST(S.Circle) || reg.argSize() < 2 || reg.argSize() > 3) {
      return reg;
    }
    IExpr radius = reg.arg2();
    if (radius.isList2() && radius.first().equals(radius.second())) {
      radius = radius.first();
    }
    boolean fullTurn = reg.argSize() == 3 && reg.arg3().isList2() && engine
        .evaluate(F.GreaterEqual(F.Abs(F.Subtract(reg.arg3().second(), reg.arg3().first())), F.C2Pi))
        .isTrue();
    if (fullTurn || reg.argSize() == 2 && radius != reg.arg2()) {
      return F.binaryAST2(reg.head(), reg.arg1(), radius);
    }
    return radius == reg.arg2() ? reg : reg.setAtCopy(2, radius);
  }

  /**
   * The angle range <code>{t1, t2}</code> of a sector or an arc with the smaller angle first: a
   * range which runs backwards covers the same sector as the range running forwards.
   *
   * @param angles a list of two angles
   * @return the angles in increasing order, or <code>angles</code> itself if they are already in
   *         that order or their order can't be decided
   */
  public static IAST orderedAngles(IAST angles, EvalEngine engine) {
    IExpr t1 = angles.arg1();
    IExpr t2 = angles.arg2();
    if (engine.evaluate(F.Subtract(t2, t1)).isNegativeResult()) {
      return F.list(t2, t1);
    }
    return angles;
  }

  /**
   * The range <code>{t, tmin, tmax}</code> of a parameter in ascending order: a curve or surface
   * has the same measure if it is run through backwards.
   *
   * @return <code>range</code> itself unless <code>tmax</code> is known to be below
   *         <code>tmin</code>
   */
  public static IAST ascendingRange(IAST range, EvalEngine engine) {
    final IAST bounds = orderedAngles(F.list(range.arg2(), range.arg3()), engine);
    return bounds.arg1() == range.arg2() ? range
        : F.list(range.arg1(), bounds.arg1(), bounds.arg2());
  }

  /**
   * The centroid of the sector <code>t1 &lt;= t &lt;= t2</code> of the ellipse or ring which is
   * swept by <code>center + rho*{rx*Cos(t), ry*Sin(t)}</code>, where <code>rho</code> is distributed
   * with the density <code>weight</code> along the radius. The centroid lies at <code>center +
   * {rx*(Sin(t2) - Sin(t1)), ry*(Cos(t1) - Cos(t2))} * radialMean / (t2 - t1)</code>; the formula
   * doesn't depend on the direction of the range.
   *
   * @param radialMean the mean of <code>rho</code> over the radial density: <code>2/3</code> for a
   *        disk, <code>1</code> for an arc
   * @return {@link F#NIL} if the range is empty or its extent can't be compared with a full turn;
   *         the center if it covers a full turn
   */
  public static IExpr sectorCentroid(IExpr center, IExpr rx, IExpr ry, IExpr t1, IExpr t2,
      IExpr radialMean, EvalEngine engine) {
    IExpr extent = engine.evaluate(F.Subtract(t2, t1));
    IExpr absExtent = engine.evaluate(F.Abs(extent));
    if (engine.evaluate(F.GreaterEqual(absExtent, F.C2Pi)).isTrue()) {
      // a full turn or more is the whole region
      return center;
    }
    if (!engine.evaluate(F.Less(absExtent, F.C2Pi)).isTrue() || extent.isZero()) {
      return F.NIL;
    }
    IExpr factor = F.Divide(radialMean, extent);
    return engine.evaluate(F.Plus(center, F.list( //
        F.Times(factor, rx, F.Subtract(F.Sin(t2), F.Sin(t1))), //
        F.Times(factor, ry, F.Subtract(F.Cos(t1), F.Cos(t2))))));
  }

  /**
   * The perimeter <code>2*Pi*r</code> of a circle, or of an ellipse if <code>r</code> is the list
   * of radii <code>{r1, r2}</code>.
   */
  public static IExpr ellipsePerimeter(IExpr r, EvalEngine engine) {
    if (r.isList2()) {
      return ellipsePerimeter(((IAST) r).arg1(), ((IAST) r).arg2(), engine);
    }
    return engine.evaluate(F.Times(F.C2, S.Pi, r));
  }

  /** The perimeter <code>4*r2*EllipticE(1 - r1^2/r2^2)</code> of an ellipse with radii r1, r2. */
  public static IExpr ellipsePerimeter(IExpr r1, IExpr r2, EvalEngine engine) {
    return engine.evaluate(
        F.Times(F.C4, r2, F.EllipticE(F.Subtract(F.C1, F.Divide(F.Sqr(r1), F.Sqr(r2))))));
  }

  // ---------------------------------------------------------------- Parallelogram

  /** The base point and the two direction vectors of a <code>Parallelogram</code>. */
  public static final class ParallelogramSpec {
    public final IExpr base;
    public final IAST vectors;

    private ParallelogramSpec(IExpr base, IAST vectors) {
      this.base = base;
      this.vectors = vectors;
    }
  }

  /**
   * Parse <code>Parallelogram()</code>, which is equivalent to
   * <code>Parallelogram({0,0}, {{1,0},{1,1}})</code>, and <code>Parallelogram(p, {v1, v2})</code>.
   *
   * @return <code>null</code> if the arguments don't match one of those forms
   */
  public static ParallelogramSpec parseParallelogram(IAST reg) {
    if (reg.argSize() == 0) {
      return new ParallelogramSpec(F.List(F.C0, F.C0),
          F.list(F.List(F.C1, F.C0), F.List(F.C1, F.C1)));
    }
    if (reg.argSize() == 2 && reg.arg1().isList() && reg.arg2().isList2()
        && reg.arg2().isListOfLists()) {
      return new ParallelogramSpec(reg.arg1(), (IAST) reg.arg2());
    }
    return null;
  }

  /**
   * Parse a <code>Parallelogram</code> like {@link #parseParallelogram(IAST)} and
   * <code>Parallelepiped(p, {v1, ..., vn})</code>.
   *
   * @return <code>null</code> if the arguments don't match one of those forms
   */
  public static ParallelogramSpec parseParallelepiped(IAST reg) {
    if (reg.isAST(S.Parallelogram)) {
      return parseParallelogram(reg);
    }
    if (reg.argSize() == 2 && reg.arg1().isList() && reg.arg2().isListOfLists()) {
      return new ParallelogramSpec(reg.arg1(), (IAST) reg.arg2());
    }
    return null;
  }

  /**
   * The area of the parallelogram spanned by the direction vectors. For vectors embedded in a
   * higher dimensional space this is the square root of the Gram determinant.
   */
  public static IExpr parallelogramArea(ParallelogramSpec spec, EvalEngine engine) {
    IAST v = spec.vectors;
    int embeddingDim = v.arg1().argSize();
    if (embeddingDim == 2) {
      return engine.evaluate(F.Abs(F.Det(v)));
    }
    // Sqrt(Det(v.Transpose(v)))
    return engine.evaluate(F.Sqrt(F.Det(LinearAlgebraUtil.dotTogether(engine, v, F.Transpose(v)))));
  }

  // ---------------------------------------------------------------- SphericalShell

  /** The center point and the inner and outer radius of a <code>SphericalShell</code>. */
  public static final class ShellSpec {
    public final IExpr center;
    public final IExpr rInner;
    public final IExpr rOuter;
    /** <code>true</code> if both radii are explicit real numbers. */
    public final boolean numericRadii;

    private ShellSpec(IExpr center, IExpr rInner, IExpr rOuter, boolean numericRadii) {
      this.center = center;
      this.rInner = rInner;
      this.rOuter = rOuter;
      this.numericRadii = numericRadii;
    }
  }

  /**
   * Bring <code>SphericalShell</code> into the standard form
   * <code>SphericalShell(c, {rInner, rOuter})</code>.
   *
   * <pre>
   * SphericalShell()                  SphericalShell({0,0,0}, {1/2, 1})
   * SphericalShell(r)                 SphericalShell({0,0,0}, {r/2, r})
   * SphericalShell({rin,rout})        SphericalShell({0,0,0}, {rin, rout})
   * SphericalShell(c, r)              SphericalShell(c, {r/2, r})
   * </pre>
   *
   * @return {@link F#NIL} if <code>reg</code> already is in standard form or doesn't match one of
   *         the forms above
   */
  public static IExpr sphericalShellStandardForm(IAST reg) {
    IExpr origin = F.List(F.C0, F.C0, F.C0);
    switch (reg.argSize()) {
      case 0:
        return F.binaryAST2(S.SphericalShell, origin, F.List(F.C1D2, F.C1));
      case 1: {
        IExpr arg1 = reg.arg1();
        if (isCoordinateVector(arg1, 2)) {
          return F.binaryAST2(S.SphericalShell, origin, arg1);
        }
        if (!arg1.isList()) {
          return F.binaryAST2(S.SphericalShell, origin, F.List(F.Times(F.C1D2, arg1), arg1));
        }
        return F.NIL;
      }
      case 2:
        return halfInnerRadius(reg);
      default:
        return F.NIL;
    }
  }

  /**
   * A shell <code>head(c, r)</code> around the point <code>c</code> with the single radius
   * <code>r</code> is the shell <code>head(c, {r/2, r})</code>.
   *
   * @return {@link F#NIL} if <code>shell</code> has no point and single radius
   */
  public static @AllowNIL IExpr halfInnerRadius(IAST shell) {
    if (shell.isAST2() && shell.arg1().isList() && !shell.arg2().isList()) {
      IExpr r = shell.arg2();
      return F.binaryAST2(shell.head(), shell.arg1(), F.List(F.Times(F.C1D2, r), r));
    }
    return F.NIL;
  }

  /**
   * Parse the standard form <code>SphericalShell(c, {rInner, rOuter})</code>. Numeric radii are
   * sorted, so that <code>{5, 2}</code> describes the same region as <code>{2, 5}</code>.
   *
   * @return <code>null</code> if <code>reg</code> is not in standard form
   */
  public static ShellSpec parseSphericalShell(IAST reg) {
    if (reg.argSize() != 2 || !isCoordinateVector(reg.arg1(), 3) || !reg.arg2().isList2()) {
      return null;
    }
    IAST radii = (IAST) reg.arg2();
    IExpr rInner = radii.arg1();
    IExpr rOuter = radii.arg2();
    boolean numeric = rInner.isRealResult() && rInner.isNumber() //
        && rOuter.isRealResult() && rOuter.isNumber();
    if (numeric && rInner.greaterThan(rOuter).isTrue()) {
      IExpr swap = rInner;
      rInner = rOuter;
      rOuter = swap;
    }
    return new ShellSpec(reg.arg1(), rInner, rOuter, numeric);
  }

  // ---------------------------------------------------------------- CapsuleShape

  /** The two end points of the axis segment and the radius of a <code>CapsuleShape</code>. */
  public static final class CapsuleSpec {
    public final IExpr p1;
    public final IExpr p2;
    public final IExpr radius;

    private CapsuleSpec(IExpr p1, IExpr p2, IExpr radius) {
      this.p1 = p1;
      this.p2 = p2;
      this.radius = radius;
    }
  }

  /**
   * Bring <code>CapsuleShape</code> into the standard form <code>CapsuleShape({p1, p2}, r)</code>.
   *
   * <pre>
   * CapsuleShape()      CapsuleShape({{-1,0,0}, {1,0,0}}, 1)
   * CapsuleShape(r)     CapsuleShape({{-1,0,0}, {1,0,0}}, r)
   * </pre>
   */
  public static IExpr capsuleShapeStandardForm(IAST reg) {
    IAST defaultAxis = F.list(F.List(F.CN1, F.C0, F.C0), F.List(F.C1, F.C0, F.C0));
    switch (reg.argSize()) {
      case 0:
        return F.binaryAST2(S.CapsuleShape, defaultAxis, F.C1);
      case 1:
        if (!reg.arg1().isList()) {
          return F.binaryAST2(S.CapsuleShape, defaultAxis, reg.arg1());
        }
        return F.NIL;
      default:
        return F.NIL;
    }
  }

  /**
   * Parse the standard form <code>CapsuleShape({p1, p2}, r)</code>. Only the three dimensional
   * capsule is supported.
   *
   * @return <code>null</code> if <code>reg</code> is not a three dimensional capsule
   */
  public static CapsuleSpec parseCapsuleShape(IAST reg) {
    if (reg.argSize() != 2 || !reg.arg1().isList2()) {
      return null;
    }
    IAST axis = (IAST) reg.arg1();
    if (!axis.arg1().isList() || !((IAST) axis.arg1()).arg1().isList()) {
      // a capsule of any embedding dimension - in the plane it is a stadium
      int dimension = axis.arg1().argSize();
      if (dimension < 2 || !isCoordinateVector(axis.arg1(), dimension)
          || !isCoordinateVector(axis.arg2(), dimension)) {
        return null;
      }
      return new CapsuleSpec(axis.arg1(), axis.arg2(), reg.arg2());
    }
    return null;
  }

  /** The embedding dimension of a parsed capsule. */
  public static int capsuleDimension(CapsuleSpec spec) {
    return spec.p1.argSize();
  }

  /** <code>4*Pi*(rOuter^3 - rInner^3)/3</code> */
  public static IExpr sphericalShellVolume(IAST reg, EvalEngine engine) {
    ShellSpec spec = parseSphericalShell(reg);
    if (spec == null) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.QQ(4, 3), S.Pi,
        F.Subtract(F.Power(spec.rOuter, F.C3), F.Power(spec.rInner, F.C3))));
  }

  /** <code>Pi*r^2*h + 4*Pi*r^3/3</code> for the cylinder and the two hemispherical caps. */
  public static IExpr capsuleShapeVolume(IAST reg, EvalEngine engine) {
    CapsuleSpec spec = parseCapsuleShape(reg);
    if (spec == null || capsuleDimension(spec) != 3) {
      // the cylinder plus two hemispherical caps is the three dimensional formula
      return F.NIL;
    }
    IExpr h = distance(spec.p1, spec.p2, engine);
    return engine.evaluate(F.Plus(//
        F.Times(S.Pi, F.Sqr(spec.radius), h), //
        F.Times(F.QQ(4, 3), S.Pi, F.Power(spec.radius, F.C3))));
  }

  /**
   * <code>Pi*r^2*h</code> of a <code>Cylinder</code>, or of the cylinder around a <code>Cone</code>
   * with the same arguments. The axis runs from <code>{0,0,-1}</code> to <code>{0,0,1}</code> and
   * the radius is <code>1</code> unless given.
   */
  public static IExpr cylinderVolume(IAST reg, EvalEngine engine) {
    IExpr p1 = F.List(F.C0, F.C0, F.CN1);
    IExpr p2 = F.List(F.C0, F.C0, F.C1);
    IExpr r = F.C1;
    if (reg.argSize() >= 1) {
      if (reg.arg1().isList2()) {
        IAST pts = (IAST) reg.arg1();
        p1 = pts.arg1();
        p2 = pts.arg2();
      }
    }
    if (reg.argSize() >= 2) {
      r = reg.arg2();
    }
    IExpr dist2 = engine.evaluate(F.Total(F.Sqr(F.Subtract(p1, p2))));
    return engine.evaluate(F.Times(S.Pi, F.Sqr(r), F.Sqrt(dist2)));
  }

  // ---------------------------------------------------------------- Prism, RegionProduct

  /**
   * The volume of a <code>Prism</code> of <code>2n</code> corners, whose top is its base moved by one
   * vector: the vector area of the base times this vector.
   *
   * @return {@link F#NIL} for any other corners
   */
  public static @AllowNIL IExpr prismVolume(IAST prism, EvalEngine engine) {
    if (!prism.isAST1() || !prism.arg1().isListOfLists()) {
      return F.NIL;
    }
    final IAST corners = (IAST) prism.arg1();
    final int size = corners.argSize();
    if (size < 6 || size % 2 != 0 || !corners.forAll(IExpr::isList3)) {
      return F.NIL;
    }
    final int n = size / 2;
    final IExpr origin = corners.arg1();
    final IExpr offset = engine.evaluate(F.Subtract(corners.get(n + 1), origin));
    for (int i = 2; i <= n; i++) {
      final IExpr difference = engine.evaluate(F.Total(
          F.Sqr(F.Subtract(F.Subtract(corners.get(n + i), corners.get(i)), offset))));
      if (!S.PossibleZeroQ.ofQ(engine, difference)) {
        return F.NIL;
      }
    }
    final IASTAppendable doubled = F.PlusAlloc(n);
    for (int i = 2; i < n; i++) {
      doubled.append(F.Cross(F.Subtract(corners.get(i), origin),
          F.Subtract(corners.get(i + 1), origin)));
    }
    return engine.evaluate(F.Times(F.C1D2, F.Abs(F.Dot(engine.evaluate(doubled), offset))));
  }

  /**
   * The volume of a <code>Pyramid</code>, whose last corner is the apex over the polygon of the
   * other ones.
   *
   * @return {@link F#NIL} if the base isn't known to be flat
   */
  public static @AllowNIL IExpr pyramidVolume(IAST pyramid, EvalEngine engine) {
    if (!pyramid.isAST1() || !pyramid.arg1().isListOfLists()) {
      return F.NIL;
    }
    final IAST corners = (IAST) pyramid.arg1();
    final int n = corners.argSize() - 1;
    if (n < 3 || !corners.forAll(IExpr::isList3)) {
      return F.NIL;
    }
    final IExpr origin = corners.arg1();
    final IASTAppendable doubled = F.PlusAlloc(n);
    for (int i = 2; i < n; i++) {
      doubled.append(F.Cross(F.Subtract(corners.get(i), origin),
          F.Subtract(corners.get(i + 1), origin)));
    }
    final IExpr normal = engine.evaluate(doubled);
    for (int i = 4; i <= n; i++) {
      if (!engine.evalTrue(
          F.PossibleZeroQ(F.Dot(normal, F.Subtract(corners.get(i), origin))))) {
        return F.NIL;
      }
    }
    return engine.evaluate(
        F.Times(F.C1D6, F.Abs(F.Dot(normal, F.Subtract(corners.last(), origin)))));
  }

  /**
   * The sum of the dimensions of the parts of a <code>RegionProduct</code>.
   *
   * @param dimension gives the dimension of a part, a negative number if it isn't known
   * @return <code>-1</code> if the dimension of a part isn't known
   */
  public static int productDimension(IAST product, java.util.function.ToIntFunction<IExpr> dimension) {
    int sum = 0;
    for (IExpr part : product) {
      final int d = dimension.applyAsInt(part);
      if (d < 0) {
        return -1;
      }
      sum += d;
    }
    return product.argSize() == 0 ? -1 : sum;
  }

  /** The measure of a <code>RegionProduct</code>, the product of the measures of its parts. */
  public static @AllowNIL IExpr productMeasure(IAST product, EvalEngine engine) {
    final IASTAppendable factors = F.TimesAlloc(product.argSize());
    boolean zero = false;
    for (IExpr part : product) {
      final IExpr measure = engine.evaluate(F.unaryAST1(S.RegionMeasure, part));
      if (!measure.isFree(S.RegionMeasure, true)) {
        return F.NIL;
      }
      zero |= measure.isZero();
      factors.append(measure);
    }
    // a null set stays a null set, also in the product with an unbounded region
    return product.argSize() == 0 ? F.NIL : zero ? F.C0 : engine.evaluate(factors);
  }

  // ---------------------------------------------------------------- StadiumShape

  /** The two end points of the axis segment and the radius of a <code>StadiumShape</code>. */
  public static final class StadiumSpec {
    public final IExpr p1;
    public final IExpr p2;
    public final IExpr radius;

    private StadiumSpec(IExpr p1, IExpr p2, IExpr radius) {
      this.p1 = p1;
      this.p2 = p2;
      this.radius = radius;
    }
  }

  /**
   * Bring <code>StadiumShape</code> into the standard form <code>StadiumShape({p1, p2}, r)</code>.
   *
   * <pre>
   * StadiumShape()      StadiumShape({{-1,0}, {1,0}}, 1)
   * StadiumShape(r)     StadiumShape({{-1,0}, {1,0}}, r)
   * </pre>
   */
  public static IExpr stadiumShapeStandardForm(IAST reg) {
    IAST defaultAxis = F.list(F.List(F.CN1, F.C0), F.List(F.C1, F.C0));
    switch (reg.argSize()) {
      case 0:
        return F.binaryAST2(S.StadiumShape, defaultAxis, F.C1);
      case 1:
        if (!reg.arg1().isList()) {
          return F.binaryAST2(S.StadiumShape, defaultAxis, reg.arg1());
        }
        return F.NIL;
      default:
        return F.NIL;
    }
  }

  /**
   * Parse the standard form <code>StadiumShape({p1, p2}, r)</code>.
   *
   * @return <code>null</code> if <code>reg</code> is not in standard form
   */
  public static StadiumSpec parseStadiumShape(IAST reg) {
    if (reg.argSize() != 2 || !reg.arg1().isList2() || !reg.arg1().isListOfLists()) {
      return null;
    }
    IAST axis = (IAST) reg.arg1();
    return new StadiumSpec(axis.arg1(), axis.arg2(), reg.arg2());
  }

  /**
   * Parse a <code>StadiumShape</code> or a <code>CapsuleShape</code> in standard form. In the plane
   * a capsule is a stadium: the axis segment and the radius describe both.
   *
   * @return <code>null</code> if <code>reg</code> is neither in standard form
   */
  public static StadiumSpec parsePlanarStadium(IAST reg) {
    if (reg.isAST(S.CapsuleShape)) {
      CapsuleSpec spec = parseCapsuleShape(reg);
      return spec == null ? null : new StadiumSpec(spec.p1, spec.p2, spec.radius);
    }
    return parseStadiumShape(reg);
  }

  // ---------------------------------------------------------------- HalfSpace

  /** The normal vector and the right hand side of the inequality <code>n.x &lt;= c</code>. */
  public static final class HalfSpaceSpec {
    public final IAST normal;
    public final IExpr offset;

    private HalfSpaceSpec(IAST normal, IExpr offset) {
      this.normal = normal;
      this.offset = offset;
    }
  }

  /**
   * Parse <code>HalfSpace(n, c)</code>, the points <code>x</code> with <code>n.x &lt;= c</code>,
   * and <code>HalfSpace(n, p)</code> for a point <code>p</code> on the bounding hyperplane, which
   * is the same as <code>n.x &lt;= n.p</code>.
   *
   * @return <code>null</code> if the arguments don't match one of those forms
   */
  public static HalfSpaceSpec parseHalfSpace(IAST reg, EvalEngine engine) {
    if (reg.argSize() != 2 || !reg.arg1().isList() || reg.arg1().isListOfLists()) {
      return null;
    }
    IAST normal = (IAST) reg.arg1();
    IExpr offset = reg.arg2();
    if (offset.isList()) {
      if (offset.argSize() != normal.argSize()) {
        return null;
      }
      offset = engine.evaluate(F.Dot(normal, offset));
    }
    return new HalfSpaceSpec(normal, offset);
  }

  // ---------------------------------------------------------------- DiskSegment

  /**
   * The center, the two semi axes and the two angles of a <code>DiskSegment</code>. The segment is
   * cut off by the chord between the two boundary points at <code>theta1</code> and
   * <code>theta2</code>.
   */
  public static final class DiskSegmentSpec {
    public final IExpr center;
    public final IExpr rx;
    public final IExpr ry;
    public final IExpr theta1;
    public final IExpr theta2;
    /** <code>theta2 - theta1</code> */
    public final IExpr angle;

    private DiskSegmentSpec(IExpr center, IExpr rx, IExpr ry, IExpr theta1, IExpr theta2,
        IExpr angle) {
      this.center = center;
      this.rx = rx;
      this.ry = ry;
      this.theta1 = theta1;
      this.theta2 = theta2;
      this.angle = angle;
    }

    /** <code>true</code> for a circular, i.e. non elliptical, segment. */
    public boolean isCircular() {
      return rx.equals(ry);
    }
  }

  /**
   * Parse <code>DiskSegment(c, r, {theta1, theta2})</code> and the elliptical
   * <code>DiskSegment(c, {rx, ry}, {theta1, theta2})</code>.
   *
   * @return <code>null</code> if the arguments don't match one of those forms
   */
  public static DiskSegmentSpec parseDiskSegment(IAST reg, EvalEngine engine) {
    if (reg.argSize() != 3 || !isCoordinateVector(reg.arg1(), 2) || !reg.arg3().isList2()) {
      return null;
    }
    IExpr rx;
    IExpr ry;
    if (reg.arg2().isList2()) {
      rx = ((IAST) reg.arg2()).arg1();
      ry = ((IAST) reg.arg2()).arg2();
    } else if (!reg.arg2().isList()) {
      rx = reg.arg2();
      ry = rx;
    } else {
      return null;
    }
    IAST angles = (IAST) reg.arg3();
    IExpr angle = engine.evaluate(F.Subtract(angles.arg2(), angles.arg1()));
    return new DiskSegmentSpec(reg.arg1(), rx, ry, angles.arg1(), angles.arg2(), angle);
  }

  // ---------------------------------------------------------------- region moments

  /**
   * The raw polynomial moment <code>Integrate(x1^p1 * ... * xn^pn)</code> over the region, without
   * normalizing by the region measure.
   *
   * @return {@link F#NIL} if the moment of <code>reg</code> is not supported
   */
  public static IExpr regionMoment(IAST reg, int[] exponents, EvalEngine engine) {
    IExpr head = reg.head();
    if (!head.isBuiltInSymbol()) {
      return F.NIL;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.Rectangle:
      case ID.Cuboid:
        return boxMoment(reg, exponents, engine);
      case ID.Disk:
      case ID.Ball:
        return ballMoment(reg, exponents, engine);
      case ID.Triangle:
        return triangleRegionMoment(reg, exponents, engine);
      case ID.Polygon:
        return polygonMoment(reg, exponents, engine);
      case ID.Tetrahedron:
        return tetrahedronRegionMoment(reg, exponents, engine);
      case ID.Simplex:
        return simplexRegionMoment(reg, exponents, engine);
      case ID.BoundaryMeshRegion:
        return boundaryMeshMoment(reg, exponents, engine);
      case ID.Ellipsoid:
        return ellipsoidMoment(reg, exponents, engine);
      case ID.Cylinder:
      case ID.Cone:
        return cylinderMoment(reg, exponents, engine);
    }
    return F.NIL;
  }

  /**
   * The moment of <code>Ellipsoid(c, {r1, ..., rn})</code>, or a moment up to the second degree of
   * <code>Ellipsoid(c, matrix)</code> with the central moments <code>volume*matrix/(n+2)</code>.
   */
  private static @AllowNIL IExpr ellipsoidMoment(IAST reg, int[] exponents, EvalEngine engine) {
    final int n = exponents.length;
    if (reg.argSize() != 2 || !reg.arg1().isList() || reg.arg1().argSize() != n) {
      return F.NIL;
    }
    if (reg.arg2().isVector() == n) {
      return ballMoment(reg, exponents, engine);
    }
    final IExpr matrix = ellipsoidMatrix(reg.arg2(), n, engine);
    if (matrix.isNIL()) {
      return F.NIL;
    }
    final IExpr volume = engine
        .evaluate(F.Times(unitBallMoment(new int[n], engine), F.Sqrt(F.Det(matrix))));
    return secondDegreeMoment(exponents, volume, (IAST) reg.arg1(),
        F.Times(F.QQ(1, n + 2), matrix), engine);
  }

  /**
   * A moment up to the second degree of a <code>Cylinder</code> or <code>Cone</code>. With the axis
   * <code>w</code> and the radius <code>r</code> the second central moments divided by the volume are
   * <code>a*w.w^T + b*r^2*(1 - w.w^T/|w|^2)</code> with <code>a=1/12, b=1/4</code> for a cylinder and
   * <code>a=3/80, b=3/20</code> for a cone, whose centroid lies at a quarter of its height.
   */
  private static @AllowNIL IExpr cylinderMoment(IAST reg, int[] exponents, EvalEngine engine) {
    if (exponents.length != 3 || reg.argSize() > 2
        || (reg.argSize() == 2 && reg.arg2().isNegativeResult())) {
      return F.NIL;
    }
    final boolean cone = reg.isAST(S.Cone);
    final IAST points =
        reg.argSize() == 0 ? F.list(F.List(F.C0, F.C0, F.CN1), F.List(F.C0, F.C0, F.C1))
            : reg.arg1().isList2() ? (IAST) reg.arg1() : F.NIL;
    if (points.isNIL() || points.arg1().isVector() != 3 || points.arg2().isVector() != 3) {
      return F.NIL;
    }
    final IExpr radius = reg.argSize() == 2 ? reg.arg2() : F.C1;
    final IExpr axis = engine.evaluate(F.Subtract(points.arg2(), points.arg1()));
    final IExpr length2 = engine.evaluate(F.Dot(axis, axis));
    if (length2.isZero()) {
      return F.NIL;
    }
    final IExpr volume = F.Times(cone ? F.C1D3 : F.C1, cylinderVolume(reg, engine));
    final IExpr centroid = engine.evaluate(
        F.Plus(points.arg1(), F.Times(cone ? F.C1D4 : F.C1D2, axis)));
    if (!centroid.isList3()) {
      return F.NIL;
    }
    final IExpr outer = F.ternaryAST3(S.Outer, S.Times, axis, axis);
    final IExpr central = F.Plus(F.Times(cone ? F.QQ(3, 80) : F.QQ(1, 12), outer),
        F.Times(cone ? F.QQ(3, 20) : F.C1D4, F.Sqr(radius),
            F.Subtract(F.IdentityMatrix(F.C3), F.Divide(outer, length2))));
    return secondDegreeMoment(exponents, volume, (IAST) centroid, central, engine);
  }

  /**
   * The moment up to the second degree of a body from its volume, its centroid and the matrix
   * <code>central</code> of its second central moments divided by the volume.
   *
   * @return {@link F#NIL} for a moment of a higher degree
   */
  private static @AllowNIL IExpr secondDegreeMoment(int[] exponents, IExpr volume, IAST centroid,
      IExpr central, EvalEngine engine) {
    final int[] factors = new int[2];
    int degree = 0;
    for (int i = 0; i < exponents.length; i++) {
      for (int j = 0; j < exponents[i]; j++) {
        if (degree == 2) {
          return F.NIL;
        }
        factors[degree++] = i + 1;
      }
    }
    if (degree == 0) {
      return engine.evaluate(volume);
    }
    final IExpr first = centroid.get(factors[0]);
    if (degree == 1) {
      return engine.evaluate(F.Times(volume, first));
    }
    return engine.evaluate(F.Times(volume, F.Plus(F.Times(first, centroid.get(factors[1])),
        F.Part(central, F.ZZ(factors[0]), F.ZZ(factors[1])))));
  }

  /** The moment of a point, a triangle in the plane or a tetrahedron in space. */
  private static @AllowNIL IExpr simplexRegionMoment(IAST reg, int[] exponents,
      EvalEngine engine) {
    final IAST vertices = verticesOfSimplex(reg);
    if (vertices.isNIL() || !vertices.forAll(p -> p.isList() && p.argSize() == exponents.length)) {
      return F.NIL;
    }
    if (vertices.argSize() == 1) {
      // the measure of a point is 1
      final IAST point = (IAST) vertices.arg1();
      IASTAppendable product = F.TimesAlloc(exponents.length);
      for (int i = 0; i < exponents.length; i++) {
        if (exponents[i] != 0) {
          product.append(F.Power(point.get(i + 1), F.ZZ(exponents[i])));
        }
      }
      return engine.evaluate(product.oneIdentity1());
    }
    if (vertices.argSize() != exponents.length + 1) {
      return F.NIL;
    }
    switch (exponents.length) {
      case 2:
        return triangleRegionMoment(F.unaryAST1(S.Triangle, vertices), exponents, engine);
      case 3:
        return tetrahedronRegionMoment(F.unaryAST1(S.Tetrahedron, vertices), exponents, engine);
    }
    return F.NIL;
  }

  private static @AllowNIL IExpr tetrahedronRegionMoment(IAST reg, int[] exponents, EvalEngine engine) {
    if (exponents.length != 3 || reg.argSize() != 1 || !reg.arg1().isListOfLists()
        || reg.arg1().argSize() != 4) {
      return F.NIL;
    }
    IAST p = (IAST) reg.arg1();
    IExpr moment = tetrahedronMoment(p.arg1(), p.arg2(), p.arg3(), p.arg4(), exponents, engine);
    if (moment.isNIL()) {
      return F.NIL;
    }
    // a single tetrahedron has no orientation, so the unsigned volume is used
    IExpr det = tetrahedronDet(p.arg1(), p.arg2(), p.arg3(), p.arg4(), engine);
    return engine.evaluate(F.Times(F.Abs(det), moment));
  }

  /**
   * A <code>BoundaryMeshRegion</code> with outward oriented boundary cells, <code>Line</code>
   * segments in the plane or <code>Polygon</code> faces in space: every boundary cell spans a signed
   * triangle or a fan of signed tetrahedra with the first coordinate. The parts outside of the
   * region cancel out, as for a polygon.
   */
  private static @AllowNIL IExpr boundaryMeshMoment(IAST reg, int[] exponents, EvalEngine engine) {
    int n = exponents.length;
    if (reg.argSize() < 2 || !reg.arg1().isListOfLists() || (n != 2 && n != 3)) {
      return F.NIL;
    }
    // a list of cell specifications, or one of them
    IAST cellSpecs = reg.arg2().isList() ? (IAST) reg.arg2() : F.list(reg.arg2());
    IAST coordinates = (IAST) reg.arg1();
    if (coordinates.argSize() < n + 1 || coordinates.arg1().argSize() != n) {
      return F.NIL;
    }
    IExpr p0 = coordinates.arg1();
    IASTAppendable sum = F.PlusAlloc(16);
    IASTAppendable measure = F.PlusAlloc(16);
    for (IExpr cell : cellSpecs) {
      if (!cell.isAST(n == 2 ? S.Line : S.Polygon, 2)) {
        return F.NIL;
      }
      IExpr indices = cell.first();
      IAST cells = indices.isListOfLists() ? (IAST) indices : F.list(indices);
      for (IExpr c : cells) {
        if (!c.isList() || c.argSize() < n) {
          return F.NIL;
        }
        IAST index = (IAST) c;
        int first = index.arg1().toIntDefault();
        if (first < 1 || first > coordinates.argSize()) {
          return F.NIL;
        }
        // a segment, or the fan of triangles of a face
        for (int i = 2; i + n - 2 <= index.argSize(); i++) {
          int b = index.get(i).toIntDefault();
          int c2 = n == 3 ? index.get(i + 1).toIntDefault() : 0;
          if (b < 1 || b > coordinates.argSize()
              || (n == 3 && (c2 < 1 || c2 > coordinates.argSize()))) {
            return F.NIL;
          }
          IExpr pa = coordinates.get(first);
          IExpr pb = coordinates.get(b);
          IExpr moment;
          IExpr det;
          if (n == 2) {
            moment = triangleMoment(p0, pa, pb, exponents, engine);
            det = triangleDet(p0, pa, pb, engine);
          } else {
            IExpr pc = coordinates.get(c2);
            moment = tetrahedronMoment(p0, pa, pb, pc, exponents, engine);
            det = tetrahedronDet(p0, pa, pb, pc, engine);
          }
          if (moment.isNIL()) {
            return F.NIL;
          }
          if (!det.isZero()) {
            sum.append(F.Times(det, moment));
            measure.append(det);
          }
          if (n == 2) {
            break;
          }
        }
      }
    }
    IExpr result = engine.evaluate(sum);
    // inward oriented cells give a negative measure
    if (engine.evaluate(measure).isNegativeResult()) {
      result = engine.evaluate(F.Negate(result));
    }
    return result;
  }

  /**
   * The product of the semi-axes of <code>Ellipsoid(c, r)</code> of dimension <code>dim</code>:
   * the product of the radii <code>{r1, ..., rn}</code>, or <code>Sqrt(Det(r))</code> for a
   * positive definite matrix <code>r</code> (the region <code>(x-c).Inverse(r).(x-c) &lt;= 1</code>).
   *
   * @return {@link F#NIL} if <code>r</code> is neither
   */
  public static @AllowNIL IExpr ellipsoidAxesProduct(IExpr r, int dim, EvalEngine engine) {
    if (r.isVector() == dim) {
      return engine.evaluate(((IAST) r.normal(false)).setAtCopy(0, S.Times));
    }
    IExpr matrix = ellipsoidMatrix(r, dim, engine);
    return matrix.isPresent() ? engine.evaluate(F.Sqrt(F.Det(matrix))) : F.NIL;
  }

  /**
   * The <code>dim x dim</code> matrix <code>r</code> of <code>Ellipsoid(c, r)</code> as a list of
   * rows.
   *
   * @return {@link F#NIL} if <code>r</code> is no such matrix, if it isn't symmetric, or if it is
   *         numeric and not positive definite: then it describes no ellipsoid
   */
  public static @AllowNIL IExpr ellipsoidMatrix(IExpr r, int dim, EvalEngine engine) {
    int[] dims = r.isMatrix(false);
    if (dims == null || dims[0] != dim || dims[1] != dim) {
      return F.NIL;
    }
    IExpr matrix = r.normal(false);
    if (!engine.evaluate(F.SymmetricMatrixQ(matrix)).isTrue()) {
      return F.NIL;
    }
    boolean numeric = ((IAST) matrix)
        .forAll(row -> row.isAST() && ((IAST) row).forAll(x -> x.isNumericFunction(true)));
    if (numeric
        && !engine.evaluate(F.unaryAST1(S.PositiveDefiniteMatrixQ, matrix)).isTrue()) {
      return F.NIL;
    }
    return matrix;
  }

  /** <code>Det({p2-p1, p3-p1, p4-p1})</code>, six times the signed volume. */
  private static IExpr tetrahedronDet(IExpr p1, IExpr p2, IExpr p3, IExpr p4, EvalEngine engine) {
    return engine.evaluate(
        F.Det(F.List(F.Subtract(p2, p1), F.Subtract(p3, p1), F.Subtract(p4, p1))));
  }

  /**
   * <code>Integrate(x^p * y^q * z^r)</code> over the tetrahedron <code>p1, ..., p4</code>, divided
   * by the determinant {@link #tetrahedronDet}. Substituting
   * <code>x -> x1 + u*(x2-x1) + v*(x3-x1) + w*(x4-x1)</code> maps it onto the unit tetrahedron,
   * where <code>Integrate(u^a * v^b * w^c) == a! * b! * c! / (a+b+c+3)!</code>.
   */
  private static @AllowNIL IExpr tetrahedronMoment(IExpr p1, IExpr p2, IExpr p3, IExpr p4,
      int[] exponents, EvalEngine engine) {
    IExpr[] points = {p1, p2, p3, p4};
    for (IExpr p : points) {
      if (!p.isList3()) {
        return F.NIL;
      }
    }
    if (exponents[0] + exponents[1] + exponents[2] > 12) {
      return F.NIL;
    }
    // per coordinate the terms of (x1 + u*ax + v*bx + w*cx)^p: coefficient and {a, b, c}
    List<List<Object[]>> expansions = new ArrayList<>(3);
    for (int k = 1; k <= 3; k++) {
      IExpr origin = ((IAST) p1).get(k);
      IExpr[] edge = new IExpr[3];
      for (int j = 0; j < 3; j++) {
        edge[j] = F.Subtract(((IAST) points[j + 1]).get(k), origin);
      }
      int p = exponents[k - 1];
      List<Object[]> terms = new ArrayList<>();
      for (int a = 0; a <= p; a++) {
        for (int b = 0; a + b <= p; b++) {
          for (int c = 0; a + b + c <= p; c++) {
            int rest = p - a - b - c;
            long multinomial =
                factorial(p) / (factorial(rest) * factorial(a) * factorial(b) * factorial(c));
            IExpr coefficient = F.Times(F.ZZ(multinomial), intPower(origin, rest),
                intPower(edge[0], a), intPower(edge[1], b), intPower(edge[2], c));
            terms.add(new Object[] {coefficient, new int[] {a, b, c}});
          }
        }
      }
      expansions.add(terms);
    }
    IASTAppendable sum = F.PlusAlloc(
        expansions.get(0).size() * expansions.get(1).size() * expansions.get(2).size());
    for (Object[] tx : expansions.get(0)) {
      for (Object[] ty : expansions.get(1)) {
        for (Object[] tz : expansions.get(2)) {
          int[] ex = (int[]) tx[1];
          int[] ey = (int[]) ty[1];
          int[] ez = (int[]) tz[1];
          int a = ex[0] + ey[0] + ez[0];
          int b = ex[1] + ey[1] + ez[1];
          int c = ex[2] + ey[2] + ez[2];
          sum.append(F.Times((IExpr) tx[0], (IExpr) ty[0], (IExpr) tz[0],
              F.QQ(factorial(a) * factorial(b) * factorial(c), factorial(a + b + c + 3))));
        }
      }
    }
    return engine.evaluate(sum);
  }

  /**
   * The moment of an axis aligned box is the product of the one dimensional moments
   * <code>(upper^(p+1) - lower^(p+1))/(p+1)</code>.
   */
  private static IExpr boxMoment(IAST reg, int[] exponents, EvalEngine engine) {
    int n = reg.head() == S.Rectangle ? 2 : 3;
    IAST lower;
    IAST upper;
    if (reg.argSize() == 0) {
      lower = constantVector(F.C0, n);
      upper = constantVector(F.C1, n);
    } else if (reg.argSize() == 1 && reg.arg1().isList()) {
      lower = (IAST) reg.arg1();
      IASTAppendable up = F.ListAlloc(lower.argSize());
      for (int i = 1; i <= lower.argSize(); i++) {
        up.append(F.Plus(lower.get(i), F.C1));
      }
      upper = up;
    } else if (reg.argSize() == 2 && reg.arg1().isList() && reg.arg2().isList()) {
      lower = (IAST) reg.arg1();
      upper = (IAST) reg.arg2();
    } else {
      return F.NIL;
    }
    if (lower.argSize() != exponents.length || upper.argSize() != exponents.length) {
      return F.NIL;
    }
    IExpr result = F.C1;
    for (int i = 0; i < exponents.length; i++) {
      IInteger power = F.ZZ(exponents[i] + 1);
      result = F.Times(result, F.Divide(
          F.Subtract(F.Power(upper.get(i + 1), power), F.Power(lower.get(i + 1), power)), power));
    }
    return engine.evaluate(result);
  }

  /**
   * <code>Integrate(u1^k1 * ... * un^kn)</code> over the unit ball. The integral vanishes as soon
   * as one exponent is odd, otherwise it is
   * <code>Product(Gamma((ki+1)/2)) / Gamma(1 + (Sum(ki) + n)/2)</code>.
   */
  private static IExpr unitBallMoment(int[] k, EvalEngine engine) {
    int sum = 0;
    for (int ki : k) {
      if ((ki & 1) == 1) {
        return F.C0;
      }
      sum += ki;
    }
    IExpr numerator = F.C1;
    for (int ki : k) {
      numerator = F.Times(numerator, F.Gamma(F.QQ(ki + 1, 2)));
    }
    return engine.evaluate(F.Divide(numerator, F.Gamma(F.Plus(F.C1, F.QQ(sum + k.length, 2)))));
  }

  /**
   * The moment of a <code>Disk</code> or <code>Ball</code>, which is obtained from the unit ball
   * moments by substituting <code>xi -> ci + ri*ui</code>.
   */
  private static @AllowNIL IExpr ballMoment(IAST reg, int[] exponents, EvalEngine engine) {
    if (reg.argSize() > 2) {
      // a sector isn't symmetric to its center
      return F.NIL;
    }
    int n = exponents.length;
    IAST center;
    if (reg.argSize() == 0) {
      center = constantVector(F.C0, n);
    } else if (reg.arg1().isList() && reg.arg1().argSize() == n) {
      center = (IAST) reg.arg1();
    } else {
      return F.NIL;
    }
    IAST radii;
    if (reg.argSize() >= 2) {
      if (reg.arg2().isList()) {
        if (reg.arg2().argSize() != n) {
          return F.NIL;
        }
        radii = (IAST) reg.arg2();
      } else {
        radii = constantVector(reg.arg2(), n);
      }
    } else {
      radii = constantVector(F.C1, n);
    }

    // the substitution contributes the Jacobian Product(ri)
    IExpr jacobian = F.C1;
    for (int i = 1; i <= n; i++) {
      jacobian = F.Times(jacobian, radii.get(i));
    }

    IASTAppendable sum = F.PlusAlloc(8);
    int[] index = new int[n];
    while (true) {
      IExpr term = unitBallMoment(index, engine);
      if (!term.isZero()) {
        for (int i = 0; i < n; i++) {
          term = F.Times(term, //
              F.ZZ(binomial(exponents[i], index[i])), //
              intPower(center.get(i + 1), exponents[i] - index[i]), //
              intPower(radii.get(i + 1), index[i]));
        }
        sum.append(term);
      }
      if (!increment(index, exponents)) {
        break;
      }
    }
    return engine.evaluate(F.Times(jacobian, sum));
  }

  /** Increment the multi-index <code>index</code>, bounded component wise by <code>max</code>. */
  private static boolean increment(int[] index, int[] max) {
    for (int i = index.length - 1; i >= 0; i--) {
      if (index[i] < max[i]) {
        index[i]++;
        return true;
      }
      index[i] = 0;
    }
    return false;
  }

  /**
   * <code>base^exponent</code> for a non-negative machine integer exponent. In contrast to
   * {@link F#Power(IExpr, IExpr)} this gives <code>1</code> for <code>0^0</code>, which is the
   * right value for an empty product in the expansions above.
   */
  private static IExpr intPower(IExpr base, int exponent) {
    if (exponent == 0) {
      return F.C1;
    }
    if (exponent == 1) {
      return base;
    }
    return F.Power(base, F.ZZ(exponent));
  }

  private static long binomial(int n, int k) {
    if (k < 0 || k > n) {
      return 0L;
    }
    long result = 1L;
    for (int i = 1; i <= k; i++) {
      result = result * (n - k + i) / i;
    }
    return result;
  }

  private static long factorial(int n) {
    long result = 1L;
    for (int i = 2; i <= n; i++) {
      result *= i;
    }
    return result;
  }

  private static IExpr triangleRegionMoment(IAST reg, int[] exponents, EvalEngine engine) {
    if (exponents.length != 2) {
      return F.NIL;
    }
    IAST points;
    if (reg.argSize() == 0) {
      points = F.list(F.List(F.C0, F.C0), F.List(F.C1, F.C0), F.List(F.C0, F.C1));
    } else if (reg.argSize() == 1 && reg.arg1().isListOfLists() && reg.arg1().argSize() == 3) {
      points = (IAST) reg.arg1();
    } else {
      return F.NIL;
    }
    IExpr moment = triangleMoment(points.arg1(), points.arg2(), points.arg3(), exponents, engine);
    if (!moment.isPresent()) {
      return F.NIL;
    }
    // a single triangle has no orientation, so the unsigned area is used
    IExpr det = triangleDet(points.arg1(), points.arg2(), points.arg3(), engine);
    return engine.evaluate(F.Times(F.Abs(det), moment));
  }

  /**
   * A simple polygon is decomposed into a triangle fan around its first corner point. The signed
   * determinants make the parts outside of the polygon cancel out, so this works for non convex
   * polygons too.
   */
  private static IExpr polygonMoment(IAST reg, int[] exponents, EvalEngine engine) {
    if (exponents.length != 2 || reg.argSize() != 1 || !reg.arg1().isListOfLists()) {
      return F.NIL;
    }
    IAST points = (IAST) reg.arg1();
    if (points.argSize() < 3) {
      return F.NIL;
    }
    IExpr p1 = points.arg1();
    IASTAppendable sum = F.PlusAlloc(points.argSize());
    IASTAppendable areaSum = F.PlusAlloc(points.argSize());
    for (int i = 2; i < points.argSize(); i++) {
      IExpr p2 = points.get(i);
      IExpr p3 = points.get(i + 1);
      IExpr moment = triangleMoment(p1, p2, p3, exponents, engine);
      if (!moment.isPresent()) {
        return F.NIL;
      }
      IExpr det = triangleDet(p1, p2, p3, engine);
      sum.append(F.Times(det, moment));
      areaSum.append(det);
    }
    IExpr result = engine.evaluate(sum);
    // clockwise corner points give a negative orientation
    if (engine.evaluate(areaSum).isNegativeResult()) {
      result = engine.evaluate(F.Negate(result));
    }
    return result;
  }

  /** <code>Det({p2-p1, p3-p1})</code>, twice the signed area of the triangle. */
  private static IExpr triangleDet(IExpr p1, IExpr p2, IExpr p3, EvalEngine engine) {
    return engine.evaluate(F.Det(F.List(F.Subtract(p2, p1), F.Subtract(p3, p1))));
  }

  /**
   * <code>Integrate(x^p * y^q)</code> over the triangle <code>p1, p2, p3</code>, divided by the
   * determinant <code>Det({p2-p1, p3-p1})</code>. Substituting
   * <code>x -> x1 + u*(x2-x1) + v*(x3-x1)</code> maps the triangle onto the unit triangle, where
   * <code>Integrate(u^a * v^b) == a! * b! / (a+b+2)!</code>.
   */
  private static IExpr triangleMoment(IExpr p1, IExpr p2, IExpr p3, int[] exponents,
      EvalEngine engine) {
    if (!p1.isList2() || !p2.isList2() || !p3.isList2()) {
      return F.NIL;
    }
    IExpr x1 = ((IAST) p1).arg1();
    IExpr y1 = ((IAST) p1).arg2();
    IExpr ax = F.Subtract(((IAST) p2).arg1(), x1);
    IExpr bx = F.Subtract(((IAST) p3).arg1(), x1);
    IExpr ay = F.Subtract(((IAST) p2).arg2(), y1);
    IExpr by = F.Subtract(((IAST) p3).arg2(), y1);

    int p = exponents[0];
    int q = exponents[1];
    IASTAppendable sum = F.PlusAlloc(16);
    for (int a = 0; a <= p; a++) {
      for (int b = 0; a + b <= p; b++) {
        long cx = factorial(p) / (factorial(p - a - b) * factorial(a) * factorial(b));
        IExpr termX = F.Times(F.ZZ(cx), intPower(x1, p - a - b), intPower(ax, a), intPower(bx, b));
        for (int c = 0; c <= q; c++) {
          for (int d = 0; c + d <= q; d++) {
            long cy = factorial(q) / (factorial(q - c - d) * factorial(c) * factorial(d));
            IExpr termY =
                F.Times(F.ZZ(cy), intPower(y1, q - c - d), intPower(ay, c), intPower(by, d));
            // Integrate(u^(a+c) * v^(b+d)) over the unit triangle
            long integral = factorial(a + c) * factorial(b + d);
            sum.append(F.Times(termX, termY, F.QQ(integral, factorial(a + c + b + d + 2))));
          }
        }
      }
    }
    return engine.evaluate(sum);
  }

  /**
   * The moment <code>Integrate((x1-c1)^p1 * ... * (xn-cn)^pn)</code> around the point
   * <code>c</code>, expanded into the raw moments of the region.
   */
  public static IExpr shiftedMoment(IAST reg, int[] exponents, IAST center, EvalEngine engine) {
    int n = exponents.length;
    if (center.argSize() != n) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(8);
    int[] index = new int[n];
    while (true) {
      IExpr moment = regionMoment(reg, index, engine);
      if (!moment.isPresent()) {
        return F.NIL;
      }
      if (!moment.isZero()) {
        IExpr term = moment;
        for (int i = 0; i < n; i++) {
          term = F.Times(term, F.ZZ(binomial(exponents[i], index[i])),
              intPower(F.Negate(center.get(i + 1)), exponents[i] - index[i]));
        }
        sum.append(term);
      }
      if (!increment(index, exponents)) {
        break;
      }
    }
    return engine.evaluate(sum);
  }

  // ---------------------------------------------------------------- helpers

  /** The euclidean distance between two coordinate vectors. */
  public static IExpr distance(IExpr p1, IExpr p2, EvalEngine engine) {
    return engine.evaluate(F.Norm(F.Subtract(p1, p2)));
  }

  /** A list of <code>n</code> copies of <code>expr</code>. */
  public static IAST constantVector(IExpr expr, int n) {
    IASTAppendable result = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      result.append(expr);
    }
    return result;
  }

  /** The midpoint of two coordinate vectors. */
  public static IExpr midpoint(IExpr p1, IExpr p2, EvalEngine engine) {
    return engine.evaluate(F.Times(F.C1D2, F.Plus(p1, p2)));
  }

  /**
   * <code>Indeterminate</code> repeated <code>n</code> times - the centroid of an unbounded region.
   */
  public static IAST indeterminateCentroid(int n) {
    return constantVector(S.Indeterminate, n);
  }

  // ---------------------------------------------------------------- parametrized surfaces

  /** A parameter range <code>{u, umin, umax}</code> of a parametrized surface. */
  public static final class ParameterRange {
    public final IExpr variable;
    public final IExpr min;
    public final IExpr max;

    private ParameterRange(IExpr variable, IExpr min, IExpr max) {
      this.variable = variable;
      this.min = min;
      this.max = max;
    }
  }

  /**
   * Parse a <code>{u, umin, umax}</code> iterator of a parametrized surface.
   *
   * @return <code>null</code> if <code>expr</code> is not such a triple with a symbol in front
   */
  public static ParameterRange parseParameterRange(IExpr expr) {
    if (!expr.isList3()) {
      return null;
    }
    if (!expr.first().isSymbol()) {
      return null;
    }
    IAST range = ascendingRange((IAST) expr, EvalEngine.get());
    return new ParameterRange(range.arg1(), range.arg2(), range.arg3());
  }

  /**
   * The coordinate functions of a parametrized surface. A single scalar <code>x</code> describes
   * the graph <code>{s, t, x}</code> over the two parameters.
   *
   * @return {@link F#NIL} if <code>expr</code> is a list which is not a vector of coordinates
   */
  public static IAST surfaceCoordinates(IExpr expr, ParameterRange s, ParameterRange t) {
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (list.argSize() < 2 || list.arg1().isList()) {
        return F.NIL;
      }
      return list;
    }
    return F.list(s.variable, t.variable, expr);
  }

  /** The parameter ranges and the coordinate functions of a parametrized surface. */
  public static final class ParametricSurface {
    public final ParameterRange s;
    public final ParameterRange t;
    public final IAST coordinates;

    private ParametricSurface(ParameterRange s, ParameterRange t, IAST coordinates) {
      this.s = s;
      this.t = t;
      this.coordinates = coordinates;
    }
  }

  /**
   * Parse the arguments <code>({x1,...,xn}, {s,smin,smax}, {t,tmin,tmax})</code> of a measure of a
   * parametrized surface.
   *
   * @param argSize the number of arguments without options
   * @return <code>null</code> for the coordinate chart variant with more arguments, and if the
   *         arguments are not a coordinate vector and two ranges of different parameters
   */
  public static ParametricSurface parseParametricSurface(IAST ast, int argSize) {
    if (argSize > 3) {
      // the coordinate chart variant is not supported
      return null;
    }
    ParameterRange s = parseParameterRange(ast.arg2());
    ParameterRange t = parseParameterRange(ast.arg3());
    if (s == null || t == null || s.variable.equals(t.variable)) {
      return null;
    }
    IAST coordinates = surfaceCoordinates(ast.arg1(), s, t);
    if (coordinates.isNIL()) {
      return null;
    }
    return new ParametricSurface(s, t, coordinates);
  }

  /**
   * The area element <code>Sqrt(E*G - F^2)</code> of the first fundamental form, where
   * <code>E = rs.rs</code>, <code>F = rs.rt</code> and <code>G = rt.rt</code>. This is the norm of
   * the cross product in three dimensions and generalizes it to any number of coordinates.
   */
  public static IExpr surfaceAreaElement(IAST coordinates, ParameterRange s, ParameterRange t,
      EvalEngine engine) {
    IExpr rs = engine.evaluate(F.D(coordinates, s.variable));
    IExpr rt = engine.evaluate(F.D(coordinates, t.variable));
    if (!rs.isList() || !rt.isList()) {
      return F.NIL;
    }
    IExpr e = F.Dot(rs, rs);
    IExpr f = F.Dot(rs, rt);
    IExpr g = F.Dot(rt, rt);
    return reduceOnDomain(F.Sqrt(F.Subtract(F.Times(e, g), F.Sqr(f))), engine, s, t);
  }

  /**
   * Simplify a square root which the integration has to see in its reduced form, under the
   * assumption that the parameters stay inside their ranges.
   *
   * <p>
   * The area element and the speed of a curve are square roots of a sum of squares, and the
   * {@link S#Simplify} half is what turns the raw first fundamental form of the unit sphere into
   * the <code>Sqrt(Sin(u)^2)</code> that <code>Integrate</code> can work with at all. Restricting
   * the parameters to the rectangle which is integrated over then reduces that to
   * <code>Sin(u)</code>, which is valid because the integral only ever evaluates the element
   * there.
   *
   * <p>
   * The refinement used to be load bearing: <code>Integrate(Sqrt(Sin(u)^2), {u,0,Pi})</code>
   * answered <code>0</code> instead of <code>2</code>, so an unreduced element gave a wrong area.
   * That defect is fixed (the limit machinery now reads <code>Sqrt(f^2)</code> as
   * <code>Abs(f)</code> and the range is split at the sign changes), so this is a simplification
   * aid rather than a correctness workaround.
   */
  private static IExpr reduceOnDomain(IExpr element, EvalEngine engine, ParameterRange... ranges) {
    IASTAppendable bounds = F.ast(S.And, 2 * ranges.length);
    for (ParameterRange range : ranges) {
      bounds.append(F.LessEqual(range.min, range.variable));
      bounds.append(F.LessEqual(range.variable, range.max));
    }
    // Refine has the HoldAll attribute, and an expression which has already been evaluated carries
    // a flag which stops it from being rewritten a second time. So the unevaluated Simplify(...)
    // tree is handed over as a whole and the simplification runs *under* the assumptions - passing
    // an already evaluated element here silently returns it unchanged.
    IExpr refined = engine.evaluate(F.Refine(F.Simplify(element), bounds));
    return refined.isPresent() ? refined : engine.evaluate(F.Simplify(element));
  }

  /**
   * The arc length <code>Integrate(Norm(D(curve, u)), {u, umin, umax})</code> of one coordinate
   * curve of a parametrized surface.
   */
  public static IExpr curveArcLength(IAST coordinates, ParameterRange along, ParameterRange fixed,
      IExpr fixedValue, boolean numeric, EvalEngine engine) {
    IExpr curve = engine.evaluate(F.subst(coordinates, F.Rule(fixed.variable, fixedValue)));
    IExpr derivative = engine.evaluate(F.D(curve, along.variable));
    if (!derivative.isList()) {
      return F.NIL;
    }
    IExpr speed = reduceOnDomain(F.Sqrt(F.Total(F.Sqr(derivative))), engine, along);
    return integrateAlong(speed, along, numeric);
  }

  // ---------------------------------------------------------------- measure options

  /**
   * The option symbols which <code>Area</code>, <code>Perimeter</code> and <code>Volume</code>
   * accept, in the order in which they are handed to the evaluator.
   */
  public static final IBuiltInSymbol[] MEASURE_OPTION_KEYS = new IBuiltInSymbol[] {//
      S.AccuracyGoal, S.Assumptions, S.GenerateConditions, //
      S.PerformanceGoal, S.PrecisionGoal, S.WorkingPrecision};

  /** The default values of {@link #MEASURE_OPTION_KEYS}. */
  public static final IExpr[] MEASURE_OPTION_DEFAULTS = new IExpr[] {//
      F.CInfinity, S.$Assumptions, S.Automatic, //
      S.$PerformanceGoal, S.Automatic, S.Automatic};

  /** The index of <code>AccuracyGoal</code> in {@link #MEASURE_OPTION_KEYS}. */
  public static final int MEASURE_OPTION_ACCURACY_GOAL = 0;

  /** The index of <code>Assumptions</code> in {@link #MEASURE_OPTION_KEYS}. */
  public static final int MEASURE_OPTION_ASSUMPTIONS = 1;

  /** The index of <code>PrecisionGoal</code> in {@link #MEASURE_OPTION_KEYS}. */
  public static final int MEASURE_OPTION_PRECISION_GOAL = 4;

  /** The index of <code>WorkingPrecision</code> in {@link #MEASURE_OPTION_KEYS}. */
  public static final int MEASURE_OPTION_WORKING_PRECISION = 5;

  /** The value of one option, or {@link F#NIL} if the option was not given. */
  private static IExpr option(IExpr[] options, int index) {
    if (options == null || options.length <= index || options[index] == null) {
      return F.NIL;
    }
    return options[index];
  }

  /**
   * One of the numerical goals asks for a number rather than for a closed form, so an integral
   * which a measure has to evaluate should be handed to <code>NIntegrate</code> instead of to
   * <code>Integrate</code>.
   *
   * <p>
   * This only concerns the parametrized forms of <code>Area</code> and <code>Perimeter</code> -
   * the closed form measures of the region primitives never integrate, which is why the same
   * options have no effect on them.
   */
  public static boolean requestsNumericIntegration(IExpr[] options) {
    return isNumericGoal(option(options, MEASURE_OPTION_WORKING_PRECISION))
        || isNumericGoal(option(options, MEASURE_OPTION_PRECISION_GOAL))
        || isNumericGoal(option(options, MEASURE_OPTION_ACCURACY_GOAL));
  }

  /** <code>MachinePrecision</code> or a positive number of digits. */
  private static boolean isNumericGoal(IExpr value) {
    if (value.isNIL() || value == S.Automatic || value.isInfinity()) {
      return false;
    }
    return value == S.MachinePrecision || value.toIntDefault() > 0;
  }

  /**
   * Integrate over the rectangle which the two parameter ranges span, symbolically or - if one of
   * the numerical goals asks for it - numerically.
   */
  public static IExpr integrateOverRectangle(IExpr integrand, ParameterRange s, ParameterRange t,
      boolean numeric, EvalEngine engine) {
    IAST sIterator = F.list(s.variable, s.min, s.max);
    IAST tIterator = F.list(t.variable, t.min, t.max);
    // built explicitly: the three argument F.NIntegrate(f, x, optionRule) convenience overload
    // names its last parameter for an option rule, not for a second iterator
    return engine.evaluate(F.ast(new IExpr[] {integrand, sIterator, tIterator},
        numeric ? S.NIntegrate : S.Integrate));
  }

  /** Integrate along one parameter range, symbolically or numerically. */
  public static IExpr integrateAlong(IExpr integrand, ParameterRange along, boolean numeric) {
    IAST iterator = F.list(along.variable, along.min, along.max);
    return F.ast(new IExpr[] {integrand, iterator}, numeric ? S.NIntegrate : S.Integrate);
  }

  /**
   * Apply the options which change the value of a region measure.
   *
   * <p>
   * <code>Assumptions</code> is used to {@link S#Refine} the symbolic result, so that
   * <code>Area(Rectangle({0,0},{a,b}), Assumptions -> a>0 && b>0)</code> gives <code>a*b</code>
   * instead of <code>Abs(a*b)</code>. <code>WorkingPrecision</code> evaluates the result
   * numerically. The remaining options only steer the numerical integration which Symja does not
   * use for the closed form measures, so they are accepted and ignored.
   *
   * @param result the measure which was computed without looking at the options
   */
  public static IExpr applyMeasureOptions(IExpr result, IExpr[] options, EvalEngine engine) {
    return applyMeasureOptionsTo(result, options, engine);
  }

  /**
   * The measure <code>f(region, ..., options)</code> of a function which reads no options itself:
   * the measure without the trailing options of {@link #MEASURE_OPTION_KEYS}, to which the
   * options are applied as by {@link #applyMeasureOptions(IExpr, IExpr[], EvalEngine)}.
   *
   * @return {@link F#NIL} if <code>ast</code> has no such options or the measure isn't known
   */
  public static IExpr measureWithOptions(IAST ast, EvalEngine engine) {
    int argSize = ast.argSize();
    IExpr[] options = MEASURE_OPTION_DEFAULTS.clone();
    while (argSize > 1 && ast.get(argSize).isRuleAST()) {
      IExpr option = ast.get(argSize);
      int index = java.util.Arrays.asList(MEASURE_OPTION_KEYS).indexOf(option.first());
      if (index < 0) {
        return F.NIL;
      }
      options[index] = option.second();
      argSize--;
    }
    if (argSize == ast.argSize()) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(ast.copyUntil(argSize + 1));
    if (result.isAST(ast.head())) {
      return F.NIL;
    }
    return applyMeasureOptionsTo(result, options, engine);
  }

  private static IExpr applyMeasureOptionsTo(IExpr result, IExpr[] options, EvalEngine engine) {
    if (result.isNIL() || options == null) {
      return result;
    }
    IExpr value = result;
    IExpr assumptions = options.length > MEASURE_OPTION_ASSUMPTIONS //
        ? options[MEASURE_OPTION_ASSUMPTIONS]
        : F.NIL;
    if (assumptions != null && assumptions.isAST()) {
      value = IAssumptions.with(assumptions, engine,
          () -> engine.evaluate(F.Refine(result, assumptions)));
    }
    IExpr workingPrecision = options.length > MEASURE_OPTION_WORKING_PRECISION //
        ? options[MEASURE_OPTION_WORKING_PRECISION]
        : F.NIL;
    if (workingPrecision != null && workingPrecision.isPresent()) {
      if (workingPrecision == S.MachinePrecision) {
        value = engine.evaluate(F.N(value));
      } else {
        int precision = workingPrecision.toIntDefault();
        if (precision > 0) {
          value = engine.evaluate(F.N(value, F.ZZ(precision)));
        }
      }
    }
    return value;
  }

  // ---------------------------------------------------------------- dimensional dispatch

  /** The region has exactly the dimension which was asked for. */
  public static final int DIMENSION_MATCHES = 1;

  /** The dimension of the region could not be determined. */
  public static final int DIMENSION_UNKNOWN = 0;

  /** The region is of a different dimension than the one which was asked for. */
  public static final int DIMENSION_DIFFERS = -1;

  /**
   * Compare the {@link org.matheclipse.core.reflection.system.RegionDimension} of a region with the
   * dimension a measure function asks for.
   *
   * <p>
   * <code>Area</code>, <code>Perimeter</code> and <code>Volume</code> are only defined for regions
   * of one particular dimension and give <code>Undefined</code> for every other region. Deciding
   * that centrally means a head which has no closed form measure still answers
   * <code>Undefined</code> instead of staying unevaluated.
   *
   * @return {@link #DIMENSION_MATCHES}, {@link #DIMENSION_UNKNOWN} or {@link #DIMENSION_DIFFERS}
   */
  public static int dimensionMatch(IExpr region, int wantedDimension) {
    int dimension =
        org.matheclipse.core.reflection.system.RegionDimension.getRegionDimension(region);
    if (dimension < 0) {
      return DIMENSION_UNKNOWN;
    }
    return dimension == wantedDimension ? DIMENSION_MATCHES : DIMENSION_DIFFERS;
  }

  /** The radii of a round region, or {@link F#NIL}. */
  private static @AllowNIL IAST radii(IExpr region) {
    if (!region.isAST() || region.argSize() < 2 || region.argSize() > 3) {
      return F.NIL;
    }
    switch (((IAST) region).headID()) {
      case ID.Ball:
      case ID.Sphere:
      case ID.Disk:
      case ID.Circle:
      case ID.Ellipsoid:
      case ID.Cylinder:
      case ID.Cone:
      case ID.Annulus:
      case ID.SphericalShell:
        final IExpr radius = region.second();
        return radius.isList() ? (radius.isListOfLists() ? F.NIL : (IAST) radius) : F.list(radius);
      default:
        return F.NIL;
    }
  }

  /**
   * The measure of a round region with a radius which leaves nothing to measure: a disk or a
   * cylinder with the radius <code>0</code> has a lower dimension, so its measure is
   * <code>Undefined</code>. A negative radius makes no region, the measure stays unevaluated.
   *
   * @return <code>null</code> if no radius is known to be zero or negative
   */
  public static IExpr degenerateMeasure(IExpr region) {
    final IAST radii = radii(region);
    if (radii.isNIL()) {
      return null;
    }
    if (radii.exists(IExpr::isNegative)) {
      return region.isAST(S.Ellipsoid) ? S.Undefined : F.NIL;
    }
    return radii.exists(IExpr::isZero) && !region.isAST(S.Annulus)
        && !region.isAST(S.SphericalShell) ? S.Undefined : null;
  }

  /** Whether the region is a ball, disk, circle or sphere with the radius <code>0</code>. */
  public static boolean isSinglePoint(IExpr region) {
    final IAST radii = radii(region);
    return radii.isPresent() && radii.forAll(IExpr::isZero) && !region.isAST(S.Cylinder)
        && !region.isAST(S.Cone);
  }

  /**
   * The number of points of an <code>EmptyRegion(n)</code> is zero, so every measure of it is zero.
   *
   * @return {@link F#NIL} if <code>reg</code> is not an <code>EmptyRegion(n)</code>
   */
  public static IExpr emptyRegionMeasure(IAST reg) {
    if (reg.isAST(S.EmptyRegion, 2) && reg.arg1().toIntDefault() > 0) {
      return F.C0;
    }
    return F.NIL;
  }

  // ---------------------------------------------------------------- axis aligned boxes

  /**
   * The two opposite corners of an axis aligned box.
   *
   * <pre>
   * Rectangle()          {0,0} .. {1,1}
   * Cuboid()             {0,0,0} .. {1,1,1}
   * Rectangle(p)         p .. p+1 in every coordinate
   * Rectangle(p1, p2)
   * </pre>
   *
   * @return <code>{lower, upper}</code> or {@link F#NIL} if the arguments don't match one of the
   *         forms above
   */
  public static IAST boxCorners(IAST reg) {
    int n = reg.head() == S.Rectangle ? 2 : 3;
    if (reg.argSize() == 0) {
      return F.list(constantVector(F.C0, n), constantVector(F.C1, n));
    }
    if (reg.argSize() == 1 && reg.arg1().isList() && reg.arg1().argSize() > 0) {
      IAST lower = (IAST) reg.arg1();
      IASTAppendable upper = F.ListAlloc(lower.argSize());
      for (int i = 1; i <= lower.argSize(); i++) {
        upper.append(lower.get(i).plus(F.C1));
      }
      return F.list(lower, upper);
    }
    if (reg.argSize() == 2 && reg.arg1().isList() && reg.arg2().isList()
        && reg.arg1().argSize() == reg.arg2().argSize() && reg.arg1().argSize() > 0) {
      return F.list(reg.arg1(), reg.arg2());
    }
    return F.NIL;
  }

  /**
   * The axis aligned box <code>Cuboid(lower, upper)</code> which a <code>Parallelogram</code> or
   * <code>Parallelepiped</code> with axis parallel edges or an axis parallel segment
   * <code>Line({p, q})</code> describes. The box is flat if there are fewer edges than
   * coordinates.
   *
   * @return {@link F#NIL} for another region
   */
  public static @AllowNIL IAST axisBox(IExpr region) {
    EvalEngine engine = EvalEngine.get();
    IAST base;
    IAST edges;
    if (region.isAST(S.Line, 2) && region.first().isListOfLists()
        && region.first().argSize() == 2) {
      base = (IAST) region.first().first();
      IAST end = (IAST) region.first().second();
      if (base.argSize() != end.argSize()) {
        return F.NIL;
      }
      edges = F.list(engine.evaluate(F.Subtract(end, base)));
    } else if (region.isAST(S.Parallelogram) || region.isAST(S.Parallelepiped)) {
      ParallelogramSpec spec = parseParallelepiped((IAST) region);
      if (spec == null) {
        return F.NIL;
      }
      base = (IAST) spec.base;
      edges = spec.vectors;
    } else {
      return F.NIL;
    }
    final int n = base.argSize();
    IASTMutable lower = base.copy();
    IASTMutable upper = base.copy();
    boolean[] used = new boolean[n + 1];
    for (IExpr edge : edges) {
      if (!edge.isList() || edge.argSize() != n) {
        return F.NIL;
      }
      int axis = 0;
      for (int i = 1; i <= n; i++) {
        if (!((IAST) edge).get(i).isZero()) {
          if (axis > 0) {
            return F.NIL;
          }
          axis = i;
        }
      }
      if (axis == 0 || used[axis]) {
        return F.NIL;
      }
      used[axis] = true;
      IExpr length = ((IAST) edge).get(axis);
      IExpr end = engine.evaluate(F.Plus(base.get(axis), length));
      if (length.isNegativeResult()) {
        lower.set(axis, end);
      } else if (length.isPositiveResult()) {
        upper.set(axis, end);
      } else {
        return F.NIL;
      }
    }
    return F.binaryAST2(S.Cuboid, lower, upper);
  }

  // ---------------------------------------------------------------- Cone / Cylinder

  /**
   * The axis and the radius of a <code>Cone</code> or <code>Cylinder</code>. For a cone
   * <code>base</code> is the center of the base disk and <code>tip</code> the apex.
   */
  public static final class AxisSpec {
    public final IExpr base;
    public final IExpr tip;
    public final IExpr radius;

    private AxisSpec(IExpr base, IExpr tip, IExpr radius) {
      this.base = base;
      this.tip = tip;
      this.radius = radius;
    }
  }

  /**
   * Parse <code>Cone()</code> / <code>Cylinder()</code>, which are equivalent to
   * <code>Cone({{0,0,-1},{0,0,1}}, 1)</code>, and <code>Cone({p1, p2}, r)</code>.
   *
   * @return <code>null</code> if the arguments don't match one of those forms
   */
  public static AxisSpec parseAxisRegion(IAST reg) {
    IExpr base = F.List(F.C0, F.C0, F.CN1);
    IExpr tip = F.List(F.C0, F.C0, F.C1);
    IExpr radius = F.C1;
    if (reg.argSize() >= 1) {
      if (!reg.arg1().isList2() || !((IAST) reg.arg1()).arg1().isList()) {
        return null;
      }
      IAST points = (IAST) reg.arg1();
      base = points.arg1();
      tip = points.arg2();
      if (base.argSize() != tip.argSize()) {
        return null;
      }
    }
    if (reg.argSize() >= 2) {
      radius = reg.arg2();
    }
    if (reg.argSize() > 2) {
      return null;
    }
    return new AxisSpec(base, tip, radius);
  }

  // ---------------------------------------------------------------- annulus

  /** The center and the inner/outer radius of an <code>Annulus</code>. */
  public static final class AnnulusSpec {
    public final IExpr center;
    public final IExpr innerRadius;
    public final IExpr outerRadius;
    /** The angular extent in radians - <code>2*Pi</code> for a full annulus. */
    public final IExpr angle;

    private AnnulusSpec(IExpr center, IExpr innerRadius, IExpr outerRadius, IExpr angle) {
      this.center = center;
      this.innerRadius = innerRadius;
      this.outerRadius = outerRadius;
      this.angle = angle;
    }

    /** The annulus covers the full <code>2*Pi</code> turn. */
    public boolean isFull() {
      return angle.equals(F.C2Pi);
    }
  }

  /**
   * Parse the argument forms of an annulus.
   *
   * <pre>
   * Annulus()                            center {0,0}, radii {1,2}
   * Annulus(c, {rin, rout})
   * Annulus(c, {rin, rout}, {t1, t2})    only the sector between the two angles
   * </pre>
   *
   * @return <code>null</code> if the arguments don't match one of the forms above
   */
  public static AnnulusSpec parseAnnulus(IAST reg, EvalEngine engine) {
    IExpr center = F.CListC0C0;
    IExpr innerRadius = F.C1D2;
    IExpr outerRadius = F.C1;
    IExpr angle = F.C2Pi;
    if (reg.argSize() >= 1) {
      if (!reg.arg1().isList() || reg.arg1().argSize() < 2) {
        return null;
      }
      center = reg.arg1();
    }
    if (reg.argSize() >= 2) {
      if (!reg.arg2().isList2()) {
        return null;
      }
      innerRadius = validRadius(reg.arg2().first(), engine);
      outerRadius = validRadius(reg.arg2().second(), engine);
      if (innerRadius == null || outerRadius == null) {
        return null;
      }
      if (engine.evaluate(F.Subtract(outerRadius, innerRadius)).isNegativeResult()) {
        // the radii in the wrong order describe the same ring
        IExpr r = innerRadius;
        innerRadius = outerRadius;
        outerRadius = r;
      }
    }
    if (reg.argSize() == 3) {
      if (!reg.arg3().isList2()) {
        return null;
      }
      angle = engine.evaluate(F.Abs(F.Subtract(reg.arg3().second(), reg.arg3().first())));
      if (engine.evaluate(F.GreaterEqual(angle, F.C2Pi)).isTrue()) {
        // a full turn or more is the whole annulus
        angle = F.C2Pi;
      }
    }
    if (reg.argSize() > 3) {
      return null;
    }
    return new AnnulusSpec(center, innerRadius, outerRadius, angle);
  }

  // ---------------------------------------------------------------- regular polygon

  /** The center, the circumradius and the number of vertices of a <code>RegularPolygon</code>. */
  public static final class RegularPolygonSpec {
    public final IExpr center;
    public final IExpr radius;
    public final IExpr n;

    private RegularPolygonSpec(IExpr center, IExpr radius, IExpr n) {
      this.center = center;
      this.radius = radius;
      this.n = n;
    }
  }

  /**
   * Parse the argument forms of a regular polygon.
   *
   * <pre>
   * RegularPolygon(n)                 center {0,0}, circumradius 1
   * RegularPolygon(r, n)
   * RegularPolygon({r, theta}, n)     rotated by theta
   * RegularPolygon(c, r, n)
   * RegularPolygon(c, {r, theta}, n)
   * </pre>
   *
   * The rotation angle does not change any of the measures, so it is accepted and ignored here.
   *
   * @return <code>null</code> if the arguments don't match one of the forms above
   */
  public static RegularPolygonSpec parseRegularPolygon(IAST reg) {
    IExpr center = F.CListC0C0;
    IExpr radius = F.C1;
    IExpr n;
    switch (reg.argSize()) {
      case 1:
        n = reg.arg1();
        break;
      case 2:
        radius = radiusOfRegularPolygon(reg.arg1());
        n = reg.arg2();
        break;
      case 3:
        center = reg.arg1();
        radius = radiusOfRegularPolygon(reg.arg2());
        n = reg.arg3();
        break;
      default:
        return null;
    }
    if (radius.isNIL()) {
      return null;
    }
    return new RegularPolygonSpec(center, radius, n);
  }

  /** The circumradius of a regular polygon, given either plainly or as <code>{r, theta}</code>. */
  private static IExpr radiusOfRegularPolygon(IExpr expr) {
    if (expr.isList2()) {
      return ((IAST) expr).arg1();
    }
    return expr.isList() ? F.NIL : expr;
  }

  // ---------------------------------------------------------------- polygons in space

  /**
   * Whether two edges of a plane polygon cross or touch, decided with machine numbers.
   *
   * @return <code>0</code> if no two edges meet, <code>1</code> if some cross or touch and all
   *         coordinates are real numbers, <code>-1</code> if some cross and the coordinates aren't
   *         real numbers. Edges which only touch are no crossing for coordinates which aren't real
   *         numbers, so these keep the shoelace formula.
   */
  private static int selfIntersection(IAST points) {
    final int n = points.argSize();
    final double[] x = new double[n];
    final double[] y = new double[n];
    boolean realNumbers = true;
    for (int i = 0; i < n; i++) {
      IAST p = (IAST) points.get(i + 1);
      realNumbers &= p.arg1().isReal() && p.arg2().isReal();
      try {
        x[i] = p.arg1().evalf();
        y[i] = p.arg2().evalf();
      } catch (RuntimeException rex) {
        // symbolic coordinates: the shoelace formula
        return 0;
      }
    }
    final double tolerance = 1.0e-9;
    for (int i = 0; i < n; i++) {
      for (int j = i + 2; j < n; j++) {
        if (i == 0 && j == n - 1) {
          continue;
        }
        double dx1 = x[(i + 1) % n] - x[i];
        double dy1 = y[(i + 1) % n] - y[i];
        double dx2 = x[(j + 1) % n] - x[j];
        double dy2 = y[(j + 1) % n] - y[j];
        double denominator = dx1 * dy2 - dy1 * dx2;
        if (denominator == 0.0) {
          continue;
        }
        double t = ((x[j] - x[i]) * dy2 - (y[j] - y[i]) * dx2) / denominator;
        double u = ((x[j] - x[i]) * dy1 - (y[j] - y[i]) * dx1) / denominator;
        if (t > -tolerance && t < 1.0 + tolerance && u > -tolerance && u < 1.0 + tolerance) {
          if (realNumbers) {
            // crossing or touching edges, also at a shared vertex: the exact even-odd area
            return 1;
          }
          if (t > tolerance && t < 1.0 - tolerance && u > tolerance && u < 1.0 - tolerance) {
            return -1;
          }
        }
      }
    }
    return 0;
  }

  /**
   * The area of a self-intersecting plane polygon with real number coordinates by the even-odd
   * rule: in each vertical strip between two vertices or crossings the edges don't cross, and the
   * area between the first and the second edge, the third and the fourth, ... is inside. This also
   * holds for edges which only touch, for example two loops through a shared vertex.
   *
   * @return {@link F#NIL} if a coordinate isn't a real number
   */
  private static @AllowNIL IExpr selfIntersectingPolygonArea(IAST points, EvalEngine engine) {
    final int n = points.argSize();
    final IExpr[] x = new IExpr[n];
    final IExpr[] y = new IExpr[n];
    for (int i = 0; i < n; i++) {
      IAST p = (IAST) points.get(i + 1);
      if (!p.arg1().isReal() || !p.arg2().isReal()) {
        return F.NIL;
      }
      x[i] = p.arg1();
      y[i] = p.arg2();
    }
    if (!points.isFree(c -> c.isInexactNumber(), false)) {
      // 0 and 0.0 are one coordinate of a vertical edge
      for (int i = 0; i < n; i++) {
        x[i] = engine.evalN(x[i]);
        y[i] = engine.evalN(y[i]);
      }
    }
    java.util.TreeSet<IExpr> stops = new java.util.TreeSet<>(
        (a, b) -> ((org.matheclipse.core.interfaces.IReal) a).compareTo((org.matheclipse.core.interfaces.IReal) b));
    for (int i = 0; i < n; i++) {
      stops.add(x[i]);
    }
    for (int i = 0; i < n; i++) {
      engine.checkTimeLimit();
      for (int j = i + 2; j < n; j++) {
        if (i == 0 && j == n - 1) {
          continue;
        }
        IExpr t = properCrossing(x[i], y[i], x[(i + 1) % n], y[(i + 1) % n], x[j], y[j],
            x[(j + 1) % n], y[(j + 1) % n], engine);
        if (t.isPresent()) {
          stops.add(engine.evaluate(F.Plus(x[i], F.Times(t, F.Subtract(x[(i + 1) % n], x[i])))));
        }
      }
    }
    IExpr[] xs = stops.toArray(new IExpr[0]);
    IASTAppendable area = F.PlusAlloc(16);
    for (int k = 0; k + 1 < xs.length; k++) {
      engine.checkTimeLimit();
      final IExpr left = xs[k];
      final IExpr right = xs[k + 1];
      List<IExpr[]> heights = new java.util.ArrayList<>();
      for (int i = 0; i < n; i++) {
        IExpr x1 = x[i];
        IExpr x2 = x[(i + 1) % n];
        IExpr low = isLess(x1, x2) ? x1 : x2;
        IExpr high = low == x1 ? x2 : x1;
        if (x1.equals(x2) || isLess(left, low) || isLess(high, right)) {
          // a vertical edge or one outside of the strip
          continue;
        }
        IExpr slope = F.Divide(F.Subtract(y[(i + 1) % n], y[i]), F.Subtract(x2, x1));
        IExpr atLeft = engine.evaluate(F.Plus(y[i], F.Times(slope, F.Subtract(left, x1))));
        IExpr atRight = engine.evaluate(F.Plus(y[i], F.Times(slope, F.Subtract(right, x1))));
        heights.add(new IExpr[] {atLeft, atRight, engine.evaluate(F.Plus(atLeft, atRight))});
      }
      heights.sort((a, b) -> ((org.matheclipse.core.interfaces.IReal) a[2])
          .compareTo((org.matheclipse.core.interfaces.IReal) b[2]));
      for (int i = 0; i + 1 < heights.size(); i += 2) {
        // the trapezoid between the two edges
        area.append(F.Times(F.C1D2, F.Subtract(right, left),
            F.Subtract(heights.get(i + 1)[2], heights.get(i)[2])));
      }
    }
    return engine.evaluate(area);
  }

  /** The shoelace formula gives an exact rational area for rational coordinates. */
  private static IExpr shoelaceArea(IAST points, EvalEngine engine) {
    final int n = points.argSize();
    IASTAppendable sum = F.PlusAlloc(n);
    for (int i = 1; i <= n; i++) {
      IAST p1 = (IAST) points.get(i);
      IAST p2 = (IAST) points.get(i % n + 1);
      sum.append(F.Subtract(F.Times(p1.arg1(), p2.arg2()), F.Times(p2.arg1(), p1.arg2())));
    }
    return engine.evaluate(F.Times(F.C1D2, F.Abs(sum)));
  }

  private static boolean isLess(IExpr a, IExpr b) {
    return ((org.matheclipse.core.interfaces.IReal) a)
        .compareTo((org.matheclipse.core.interfaces.IReal) b) < 0;
  }

  /**
   * The parameter <code>t</code> in <code>(0,1)</code> of the point where the segment
   * <code>p1 p2</code> crosses the segment <code>p3 p4</code> inside of both.
   *
   * @return {@link F#NIL} if they don't cross, are parallel or only touch
   */
  private static @AllowNIL IExpr properCrossing(IExpr x1, IExpr y1, IExpr x2, IExpr y2, IExpr x3, IExpr y3,
      IExpr x4, IExpr y4, EvalEngine engine) {
    IExpr denominator = engine.evaluate(F.Subtract(
        F.Times(F.Subtract(x2, x1), F.Subtract(y4, y3)),
        F.Times(F.Subtract(y2, y1), F.Subtract(x4, x3))));
    if (!denominator.isReal() || denominator.isZero()) {
      return F.NIL;
    }
    IExpr t = engine.evaluate(F.Divide(F.Subtract(
        F.Times(F.Subtract(x3, x1), F.Subtract(y4, y3)),
        F.Times(F.Subtract(y3, y1), F.Subtract(x4, x3))), denominator));
    IExpr u = engine.evaluate(F.Divide(F.Subtract(
        F.Times(F.Subtract(x3, x1), F.Subtract(y2, y1)),
        F.Times(F.Subtract(y3, y1), F.Subtract(x2, x1))), denominator));
    if (t.isReal() && u.isReal() && isLess(F.C0, t) && isLess(t, F.C1) && isLess(F.C0, u)
        && isLess(u, F.C1)) {
      return t;
    }
    return F.NIL;
  }

  /** Whether the points lie in one plane of their space. */
  private static boolean isPlanar(IAST points, EvalEngine engine) {
    final IExpr rank = engine.evaluate(F.MatrixRank(F.mapRange(2, points.size(),
        i -> F.Subtract(points.get(i), points.arg1()))));
    return rank.isInteger() && rank.toIntDefault() <= 2;
  }

  /**
   * Two directions in the plane of a polygon and two axes, such that the plane is not perpendicular
   * to the plane of the axes, determined with machine numbers.
   *
   * @return the positions <code>{p, q, a, b}</code> of two points, which don't lie on a line with
   *         the first point, and of two axes, or <code>null</code> if a coordinate is not numeric or
   *         all points lie on a line
   */
  private static int[] projectionAxes(IAST points) {
    final int n = points.argSize();
    final int dimension = points.arg1().argSize();
    final double[][] v = new double[n][dimension];
    int p = 0;
    double longest = 0.0;
    for (int i = 0; i < n; i++) {
      double length = 0.0;
      for (int k = 0; k < dimension; k++) {
        try {
          v[i][k] = ((IAST) points.get(i + 1)).get(k + 1).evalf() - (i == 0 ? 0.0 : v[0][k]);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return null;
        }
        length = Math.hypot(length, v[i][k]);
      }
      if (i > 0 && length > longest) {
        longest = length;
        p = i;
      }
    }
    int[] result = null;
    double largest = 1.0e-12 * longest * longest;
    for (int q = 1; q < n; q++) {
      for (int a = 0; a < dimension; a++) {
        for (int b = a + 1; b < dimension; b++) {
          final double area = Math.abs(v[p][a] * v[q][b] - v[p][b] * v[q][a]);
          if (area > largest) {
            largest = area;
            result = new int[] {p + 1, q + 1, a + 1, b + 1};
          }
        }
      }
    }
    return result;
  }

  /**
   * The area of a parallelogram in the plane of <code>points</code> divided by the area of its
   * projection onto the plane of two axes, for the result of {@link #projectionAxes(IAST)}.
   */
  private static IExpr projectionFactor(IAST points, int[] axes) {
    final IAST p0 = (IAST) points.arg1();
    final IAST p = (IAST) points.get(axes[0]);
    final IAST q = (IAST) points.get(axes[1]);
    final IASTAppendable projections = F.ListAlloc();
    IExpr projection = F.C1;
    for (int a = 1; a < p0.size(); a++) {
      for (int b = a + 1; b < p0.size(); b++) {
        final IExpr area = F.Subtract(
            F.Times(F.Subtract(p.get(a), p0.get(a)), F.Subtract(q.get(b), p0.get(b))),
            F.Times(F.Subtract(p.get(b), p0.get(b)), F.Subtract(q.get(a), p0.get(a))));
        projections.append(area);
        if (a == axes[2] && b == axes[3]) {
          projection = area;
        }
      }
    }
    return F.Divide(F.Norm(projections), F.Abs(projection));
  }

  /** The largest dimension of a space in which the area of a polygon is computed. */
  private static final int MAX_POLYGON_DIMENSION = 64;

  /** The projection of a polygon onto the plane of the two axes of {@link #projectionAxes(IAST)}. */
  private static IAST projectedPolygon(IAST points, int[] axes) {
    return F.mapRange(1, points.size(), i -> F.list(((IAST) points.get(i)).get(axes[2]),
        ((IAST) points.get(i)).get(axes[3])));
  }

  private static boolean crossesInProjection(IAST points) {
    final int[] axes = projectionAxes(points);
    return axes != null && selfIntersection(projectedPolygon(points, axes)) != 0;
  }

  /**
   * Whether two edges of a planar polygon in space cross or touch.
   *
   * @return <code>false</code> if a coordinate isn't numeric or if the points don't lie in one plane
   */
  public static boolean isCrossingSpacePolygon(IAST points, EvalEngine engine) {
    return points.argSize() > 3 && crossesInProjection(points) && isPlanar(points, engine);
  }

  /**
   * The area of a planar polygon in space which crosses or touches itself, by the even-odd rule. The
   * signed parts of the polygon would cancel; its projection has the same crossings, and all areas of
   * the plane are scaled by the same factor.
   *
   * @return {@link F#NIL} if a coordinate isn't a real number
   */
  public static @AllowNIL IExpr crossingSpacePolygonArea(IAST points, EvalEngine engine) {
    final int[] axes = projectionAxes(points);
    if (axes == null) {
      return F.NIL;
    }
    final IExpr area = polygonArea(projectedPolygon(points, axes), engine);
    return area.isNIL() ? F.NIL : engine.evaluate(F.Times(area, projectionFactor(points, axes)));
  }

  /**
   * Whether two faces in space may have a part of positive area in common, decided with machine
   * numbers. Faces in different planes only share a line.
   *
   * @param faces a list of lists of points with three coordinates
   * @return <code>true</code> also if a coordinate isn't numeric
   */
  public static boolean facesMayOverlap(IAST faces, EvalEngine engine) {
    final int n = faces.argSize();
    final double[][][] v = new double[n][][];
    final double[][] normals = new double[n][];
    double scale = 0.0;
    for (int f = 0; f < n; f++) {
      final IAST face = (IAST) faces.get(f + 1);
      v[f] = new double[face.argSize()][3];
      for (int i = 0; i < v[f].length; i++) {
        for (int k = 0; k < 3; k++) {
          final double x = ((IAST) face.get(i + 1)).get(k + 1).evalfNaN();
          if (!Double.isFinite(x)) {
            return true;
          }
          v[f][i][k] = x;
          scale = Math.max(scale, Math.abs(x - v[0][0][k]));
        }
      }
    }
    final double tolerance = 1.0e-9 * scale;
    for (int f = 0; f < n; f++) {
      normals[f] = unitNormal(v[f]);
    }
    for (int f = 0; f < n; f++) {
      engine.checkTimeLimit();
      if (normals[f] == null) {
        // all points on a line: no area
        continue;
      }
      for (int g = f + 1; g < n; g++) {
        if (normals[g] != null && inPlane(v[g], v[f][0], normals[f], tolerance)
            && planeFacesOverlap(v[f], v[g], normals[f], tolerance, engine)) {
          return true;
        }
      }
    }
    return false;
  }

  /** The unit normal of the plane of the points, or <code>null</code> if they lie on a line. */
  private static double[] unitNormal(double[][] points) {
    int p = 0;
    double longest = 0.0;
    for (int i = 1; i < points.length; i++) {
      final double length = norm(difference(points[i], points[0]));
      if (length > longest) {
        longest = length;
        p = i;
      }
    }
    double[] normal = null;
    double largest = 1.0e-12 * longest * longest;
    for (int i = 1; i < points.length; i++) {
      final double[] u = difference(points[p], points[0]);
      final double[] w = difference(points[i], points[0]);
      final double[] c = {u[1] * w[2] - u[2] * w[1], u[2] * w[0] - u[0] * w[2],
          u[0] * w[1] - u[1] * w[0]};
      final double length = norm(c);
      if (length > largest) {
        largest = length;
        normal = new double[] {c[0] / length, c[1] / length, c[2] / length};
      }
    }
    return normal;
  }

  private static double[] difference(double[] a, double[] b) {
    return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
  }

  private static double norm(double[] a) {
    return Math.hypot(Math.hypot(a[0], a[1]), a[2]);
  }

  private static boolean inPlane(double[][] points, double[] origin, double[] normal,
      double tolerance) {
    for (double[] point : points) {
      final double[] d = difference(point, origin);
      if (Math.abs(d[0] * normal[0] + d[1] * normal[1] + d[2] * normal[2]) > tolerance) {
        return false;
      }
    }
    return true;
  }

  /**
   * Whether two faces in one plane have a part of positive area in common. The axis with the largest
   * component of the normal is left out. In a strip between two neighbouring vertices or crossings
   * the edges keep their order, so the middle of each strip decides.
   */
  private static boolean planeFacesOverlap(double[][] face1, double[][] face2, double[] normal,
      double tolerance, EvalEngine engine) {
    int drop = 0;
    for (int k = 1; k < 3; k++) {
      if (Math.abs(normal[k]) > Math.abs(normal[drop])) {
        drop = k;
      }
    }
    final int a = drop == 0 ? 1 : 0;
    final int b = drop == 2 ? 1 : 2;
    final java.util.List<double[]> edges = new java.util.ArrayList<>();
    final java.util.TreeSet<Double> stops = new java.util.TreeSet<>();
    final double[][][] faces = {face1, face2};
    for (int f = 0; f < 2; f++) {
      final double[][] face = faces[f];
      for (int i = 0; i < face.length; i++) {
        final double[] p = face[i];
        final double[] q = face[(i + 1) % face.length];
        edges.add(new double[] {p[a], p[b], q[a], q[b], f});
        stops.add(p[a]);
      }
    }
    for (int i = 0; i < edges.size(); i++) {
      engine.checkTimeLimit();
      final double[] e1 = edges.get(i);
      for (int j = i + 1; j < edges.size(); j++) {
        final double[] e2 = edges.get(j);
        final double dx1 = e1[2] - e1[0];
        final double dy1 = e1[3] - e1[1];
        final double dx2 = e2[2] - e2[0];
        final double dy2 = e2[3] - e2[1];
        final double t =
            ((e2[0] - e1[0]) * dy2 - (e2[1] - e1[1]) * dx2) / (dx1 * dy2 - dy1 * dx2);
        if (t > 0.0 && t < 1.0) {
          stops.add(e1[0] + t * dx1);
        }
      }
    }
    double left = Double.NaN;
    for (double right : stops) {
      if (right - left > tolerance) {
        engine.checkTimeLimit();
        final double middle = 0.5 * (left + right);
        if (intervalsOverlap(crossings(edges, 0, middle), crossings(edges, 1, middle), tolerance)) {
          return true;
        }
      }
      left = right;
    }
    return false;
  }

  /** The sorted heights at which the edges of a face meet the vertical line at <code>x</code>. */
  private static double[] crossings(java.util.List<double[]> edges, int face, double x) {
    return edges.stream()
        .filter(e -> e[4] == face && Math.min(e[0], e[2]) < x && x < Math.max(e[0], e[2]))
        .mapToDouble(e -> e[1] + (e[3] - e[1]) * (x - e[0]) / (e[2] - e[0])).sorted().toArray();
  }

  /** Whether an interval of <code>p</code> and one of <code>q</code> have more than a point in common. */
  private static boolean intervalsOverlap(double[] p, double[] q, double tolerance) {
    for (int i = 0; i + 1 < p.length; i += 2) {
      for (int j = 0; j + 1 < q.length; j += 2) {
        if (Math.min(p[i + 1], q[j + 1]) - Math.max(p[i], q[j]) > tolerance) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * The area of a planar polygon, which may be embedded in a space of any dimension. In the plane
   * this is the shoelace formula, in higher dimensions the norm of one half of the sum of the
   * successive cross products - which is the same value for a planar polygon.
   *
   * @return {@link F#NIL} if <code>points</code> is not a list of at least three coordinate vectors
   *         of equal length
   */
  public static @AllowNIL IExpr polygonArea(IAST points, EvalEngine engine) {
    int n = points.argSize();
    if (n < 3 || !points.arg1().isList()) {
      return F.NIL;
    }
    int embeddingDimension = points.arg1().argSize();
    for (int i = 1; i <= n; i++) {
      if (!points.get(i).isList() || points.get(i).argSize() != embeddingDimension) {
        return F.NIL;
      }
    }
    if (embeddingDimension == 2) {
      int crossing = selfIntersection(points);
      if (crossing != 0) {
        // the area of a polygon which crosses or touches itself, if its coordinates are real numbers
        return crossing > 0 ? selfIntersectingPolygonArea(points, engine) : F.NIL;
      }
      return shoelaceArea(points, engine);
    }
    if (embeddingDimension == 3) {
      // 1/2 * Norm(Sum(Cross(p_i, p_i+1)))
      IASTAppendable x = F.PlusAlloc(n);
      IASTAppendable y = F.PlusAlloc(n);
      IASTAppendable z = F.PlusAlloc(n);
      for (int i = 1; i <= n; i++) {
        IAST p1 = (IAST) points.get(i);
        IAST p2 = (IAST) points.get(i % n + 1);
        x.append(F.Subtract(F.Times(p1.arg2(), p2.arg3()), F.Times(p1.arg3(), p2.arg2())));
        y.append(F.Subtract(F.Times(p1.arg3(), p2.arg1()), F.Times(p1.arg1(), p2.arg3())));
        z.append(F.Subtract(F.Times(p1.arg1(), p2.arg2()), F.Times(p1.arg2(), p2.arg1())));
      }
      return engine.evaluate(F.Times(F.C1D2, F.Norm(F.list(x, y, z))));
    }
    if (embeddingDimension < 2 || embeddingDimension > MAX_POLYGON_DIMENSION
        || (n > 3 && !isPlanar(points, engine))) {
      return F.NIL;
    }
    if (crossesInProjection(points)) {
      return crossingSpacePolygonArea(points, engine);
    }
    // the areas of the projections onto the planes of two axes are the components of the area
    final IASTAppendable projections = F.ListAlloc();
    for (int a = 1; a <= embeddingDimension; a++) {
      for (int b = a + 1; b <= embeddingDimension; b++) {
        final IASTAppendable sum = F.PlusAlloc(n);
        for (int i = 1; i <= n; i++) {
          final IAST p1 = (IAST) points.get(i);
          final IAST p2 = (IAST) points.get(i % n + 1);
          sum.append(
              F.Subtract(F.Times(p1.get(a), p2.get(b)), F.Times(p1.get(b), p2.get(a))));
        }
        projections.append(sum);
      }
    }
    return engine.evaluate(F.Times(F.C1D2, F.Norm(projections)));
  }

  /**
   * A measure of one polygon boundary, or the sum of the measures of a list of boundaries.
   *
   * <p>
   * A point list and a list of point lists are told apart by looking one level down rather than by
   * counting: <code>{{1,1},{3,1},{3,3}}</code> is one triangle, while
   * <code>{{{1,1},{3,1},{3,3}}}</code> is a list holding one. Both spellings occur in the same
   * position - a single hole may be given bare or wrapped in a list.
   *
   * @param boundary the measure of a single point list
   * @return {@link F#NIL} if <code>spec</code> is no boundary or the measure of a part is
   *         {@link F#NIL}
   */
  public static @AllowNIL IExpr sumOverBoundaries(IExpr spec, Function<IAST, IExpr> boundary,
      EvalEngine engine) {
    if (!spec.isListOfLists()) {
      return F.NIL;
    }
    IAST list = (IAST) spec;
    if (!list.arg1().isListOfLists()) {
      return boundary.apply(list);
    }
    IASTAppendable sum = F.PlusAlloc(list.argSize());
    for (int i = 1; i < list.size(); i++) {
      IExpr part = sumOverBoundaries(list.get(i), boundary, engine);
      if (part.isNIL()) {
        return F.NIL;
      }
      sum.append(part);
    }
    return engine.evaluate(sum);
  }

  /**
   * The sum of the distances between the successive vertices of a closed polygon.
   *
   * @return {@link F#NIL} if <code>points</code> is not a list of at least two coordinate vectors
   */
  public static IExpr polygonPerimeter(IAST points, EvalEngine engine) {
    int n = points.argSize();
    if (n < 2 || !points.arg1().isList()) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(n);
    for (int i = 1; i <= n; i++) {
      sum.append(F.Norm(F.Subtract(points.get(i), points.get(i % n + 1))));
    }
    return engine.evaluate(sum);
  }

  /**
   * The corner points of a region which is given either as an explicit list of vertices or - for
   * <code>Simplex(n)</code> and the box shaped regions - by a defining set of numbers.
   *
   * @return {@link F#NIL} if the vertices of <code>reg</code> are not available
   */
  public static IAST verticesOfSimplex(IAST reg) {
    if (reg.argSize() == 1) {
      if (reg.arg1().isList() && reg.arg1().argSize() > 0 && ((IAST) reg.arg1()).arg1().isList()) {
        return (IAST) reg.arg1();
      }
      int n = reg.arg1().toIntDefault();
      if (n > 0) {
        // the standard simplex: the origin and the n unit vectors of the n dimensional space
        IASTAppendable vertices = F.ListAlloc(n + 1);
        vertices.append(constantVector(F.C0, n));
        for (int i = 1; i <= n; i++) {
          IASTAppendable unit = F.ListAlloc(n);
          for (int j = 1; j <= n; j++) {
            unit.append(i == j ? F.C1 : F.C0);
          }
          vertices.append(unit);
        }
        return vertices;
      }
    } else if (reg.argSize() == 0) {
      // Simplex() is the standard triangle in the plane
      return F.list(F.CListC0C0, F.List(F.C1, F.C0), F.List(F.C0, F.C1));
    }
    return F.NIL;
  }

  /**
   * The corner points of a region given by an explicit list of vertices, or the standard triangle
   * for <code>Triangle()</code>.
   *
   * @return {@link F#NIL} if the vertices of <code>reg</code> are not available
   */
  public static IAST vertices(IAST reg) {
    if (reg.argSize() == 1 && reg.arg1().isList()) {
      return (IAST) reg.arg1();
    }
    if (reg.head() == S.Triangle && reg.argSize() == 0) {
      return F.list(F.CListC0C0, F.List(F.C1, F.C0), F.List(F.C0, F.C1));
    }
    return F.NIL;
  }

  /**
   * The corners of a convex region in the plane which is given by its corners: a
   * <code>Triangle</code>, a <code>Rectangle</code>, a <code>Parallelogram</code> or a convex
   * <code>Polygon</code> with numeric coordinates.
   *
   * @return the corners counter-clockwise or {@link F#NIL} for another region, or if the corners lie
   *         on a line
   */
  public static @AllowNIL IAST convexCorners(IExpr region, EvalEngine engine) {
    IAST corners = F.NIL;
    if (region.isAST(S.Triangle) || region.isAST(S.Polygon, 2)) {
      corners = vertices((IAST) region);
    } else if (region.isAST(S.Rectangle)) {
      final IAST box = boxCorners((IAST) region);
      if (box.isPresent() && box.arg1().isList2() && box.arg2().isList2()) {
        corners = boxVertices(box);
      }
    } else if (region.isAST(S.Parallelogram)) {
      final ParallelogramSpec spec = parseParallelogram((IAST) region);
      if (spec != null && spec.vectors.argSize() == 2) {
        final IExpr p = spec.base;
        final IExpr u = spec.vectors.arg1();
        final IExpr v = spec.vectors.arg2();
        corners = (IAST) engine.evaluate(F.List(p, F.Plus(p, u), F.Plus(p, u, v), F.Plus(p, v)));
      }
    }
    if (corners.argSize() < 3 || !corners
        .forAll(p -> p.isList2() && p.first().isRealResult() && p.second().isRealResult())) {
      return F.NIL;
    }
    final int n = corners.argSize();
    int orientation = 0;
    int turns = 0;
    for (int i = 1; i <= n; i++) {
      final int sign = turn(corners.get(i), corners.get(i % n + 1), corners.get((i + 1) % n + 1), engine);
      if (sign == Integer.MIN_VALUE || (sign != 0 && orientation == -sign)) {
        return F.NIL;
      }
      if (sign != 0) {
        orientation = sign;
      }
      // the direction of the edges changes its half plane twice in one round
      final int from = upperHalfPlane(corners.get(i), corners.get(i % n + 1), engine);
      final int to = upperHalfPlane(corners.get(i % n + 1), corners.get((i + 1) % n + 1), engine);
      if (from < 0 || to < 0) {
        return F.NIL;
      }
      if (from != to) {
        turns++;
      }
    }
    if (orientation == 0 || turns != 2) {
      return F.NIL;
    }
    return orientation > 0 ? corners : corners.reverse(F.ListAlloc(n));
  }

  /**
   * <code>1</code> if the direction from <code>p</code> to <code>q</code> has an angle in
   * <code>[0, Pi)</code>, <code>0</code> for an angle in <code>[Pi, 2*Pi)</code>, <code>-1</code> if
   * the points are equal or undecided.
   */
  private static int upperHalfPlane(IExpr p, IExpr q, EvalEngine engine) {
    final int dy = sign(F.Subtract(q.second(), p.second()), engine);
    final int direction = dy == 0 ? sign(F.Subtract(q.first(), p.first()), engine) : dy;
    return direction == 1 ? 1 : direction == -1 ? 0 : -1;
  }

  /** The corners of a box in the plane or in space from its lower and its upper corner. */
  public static IAST boxVertices(IAST box) {
    final IAST lower = (IAST) box.arg1();
    final IAST upper = (IAST) box.arg2();
    if (lower.argSize() == 2) {
      return F.List(lower, F.List(upper.arg1(), lower.arg2()), upper,
          F.List(lower.arg1(), upper.arg2()));
    }
    final int n = lower.argSize();
    return F.mapRange(0, 1 << n,
        k -> F.mapRange(1, n + 1, i -> (k >> (i - 1) & 1) == 0 ? lower.get(i) : upper.get(i)));
  }

  /**
   * <code>1</code> if the points <code>p, q, r</code> turn to the left, <code>-1</code> if they turn
   * to the right, <code>0</code> if they lie on a line, {@link Integer#MIN_VALUE} if undecided.
   */
  public static int turn(IExpr p, IExpr q, IExpr r, EvalEngine engine) {
    return sign(cross(p, q, r), engine);
  }

  private static int sign(IExpr expr, EvalEngine engine) {
    final IExpr value = engine.evaluate(expr);
    return value.isZero() ? 0
        : value.isPositiveResult() ? 1 : value.isNegativeResult() ? -1 : Integer.MIN_VALUE;
  }

  private static IExpr cross(IExpr p, IExpr q, IExpr r) {
    return F.Subtract(
        F.Times(F.Subtract(q.first(), p.first()), F.Subtract(r.second(), p.second())),
        F.Times(F.Subtract(q.second(), p.second()), F.Subtract(r.first(), p.first())));
  }

  /**
   * The area of the intersection of two convex regions given by their corners: the corners of the
   * first one are cut off along the edges of the second one.
   *
   * @return {@link F#NIL} if a region isn't of this form, see {@link #convexCorners}
   */
  public static @AllowNIL IExpr convexIntersectionArea(IExpr r1, IExpr r2, EvalEngine engine) {
    IAST corners = convexCorners(r1, engine);
    final IAST cut = corners.isPresent() ? convexCorners(r2, engine) : F.NIL;
    if (cut.isNIL()) {
      return F.NIL;
    }
    for (int i = 1; i <= cut.argSize(); i++) {
      final IExpr a = cut.get(i);
      final IExpr b = cut.get(i % cut.argSize() + 1);
      final int n = corners.argSize();
      final IASTAppendable rest = F.ListAlloc(n + 1);
      for (int j = 1; j <= n; j++) {
        final IExpr p = corners.get(j);
        final IExpr q = corners.get(j % n + 1);
        final int side1 = turn(a, b, p, engine);
        final int side2 = turn(a, b, q, engine);
        if (side1 == Integer.MIN_VALUE || side2 == Integer.MIN_VALUE) {
          return F.NIL;
        }
        if (side1 >= 0) {
          rest.append(p);
        }
        if (side1 * side2 < 0) {
          final IExpr t = F.Divide(cross(a, b, p), F.Subtract(cross(a, b, p), cross(a, b, q)));
          rest.append(engine.evaluate(F.Plus(p, F.Times(t, F.Subtract(q, p)))));
        }
      }
      if (rest.argSize() < 3) {
        return F.C0;
      }
      corners = rest;
    }
    return shoelaceArea(corners, engine);
  }

  /** Whether the three corners of a triangle in the plane lie on one line. */
  public static boolean isFlatTriangle(IAST corners, EvalEngine engine) {
    IExpr u = engine.evaluate(F.Subtract(corners.arg2(), corners.arg1()));
    IExpr v = engine.evaluate(F.Subtract(corners.arg3(), corners.arg1()));
    return u.isList2() && v.isList2() && engine.evaluate(F.Subtract(
        F.Times(u.first(), v.second()), F.Times(u.second(), v.first()))).isZero();
  }

  /**
   * The list of points of a multi-point <code>Point({{...}, {...}, ...})</code>.
   *
   * @return {@link F#NIL} if <code>point</code> is not a list of points
   */
  public static IAST multiPoints(IAST point) {
    if (point.argSize() == 1) {
      IExpr pt = point.arg1();
      if (pt.isList() && pt.argSize() > 0 && ((IAST) pt).arg1().isList()) {
        return (IAST) pt;
      }
    }
    return F.NIL;
  }

  /**
   * Strip a <code>Region(reg)</code> display wrapper. <code>Hyperplane</code>,
   * <code>ConicHullRegion</code>, <code>Hexahedron()</code> and an unevaluated
   * <code>TransformedRegion</code> are replaced by an equivalent region the region functions know.
   *
   * @return the wrapped region, or <code>region</code> itself if it is not wrapped
   * @see GeometricRegionFunctions#primitiveForm(IAST, EvalEngine)
   */
  public static IExpr unwrapRegion(IExpr region) {
    IExpr unwrapped = region.isAST(S.Region, 2) ? region.first() : region;
    if (unwrapped.isAST(S.Hexahedron, 1)) {
      // the unit cube
      return F.Cuboid(F.List(F.C0, F.C0, F.C0), F.List(F.C1, F.C1, F.C1));
    }
    if (unwrapped.isAST(S.Hyperplane) || unwrapped.isAST(S.ConicHullRegion)
        || unwrapped.isAST(S.TransformedRegion, 3)) {
      IExpr primitive =
          GeometricRegionFunctions.primitiveForm((IAST) unwrapped, EvalEngine.get());
      if (primitive.isPresent()) {
        return primitive;
      }
    }
    return unwrapped;
  }

  /**
   * Strip a <code>Region(reg)</code> display wrapper and bring a mesh region into its normal form.
   *
   * @see MeshFunctions#normalizeRegion(IExpr)
   */
  public static IExpr normalizedRegion(IExpr region) {
    return withVertices(MeshFunctions.normalizeRegion(unwrapRegion(region)));
  }

  /** The largest dimension of a standard simplex which is written with its vertices. */
  private static final int MAX_SIMPLEX_DIMENSION = 100;

  /** The standard simplex <code>Simplex(n)</code> as the simplex of its <code>n+1</code> vertices. */
  private static IExpr withVertices(IExpr region) {
    if (region.isAST(S.Simplex, 2) && region.first().isInteger()) {
      final int n = region.first().toIntDefault();
      if (n > 0 && n <= MAX_SIMPLEX_DIMENSION) {
        return F.unaryAST1(S.Simplex, verticesOfSimplex((IAST) region));
      }
    }
    return region;
  }

  /**
   * The measures of the regions of the list in <code>Area({r1, r2, ...})</code>,
   * <code>Perimeter(...)</code> or <code>Volume(...)</code>, one for each region.
   *
   * @return {@link F#NIL} if the argument is no list of regions
   */
  public static IExpr measuresOfRegionList(IAST ast, EvalEngine engine) {
    if (ast.argSize() == 1 && ast.arg1().isList()
        && ((IAST) ast.arg1()).forAll(region -> region.isAST() && !region.isList())) {
      return engine.evaluate(((IAST) ast.arg1()).map(region -> F.unaryAST1(ast.head(), region)));
    }
    return F.NIL;
  }
}
