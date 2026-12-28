package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>NIntegrate(f, {x, y, ...} ∈ region)</code>: the integral over a region as a sum of
 * iterated integrals <code>NIntegrate(g, {u, a, b}, {v, c(u), d(u)}, ...)</code>.
 *
 * <ul>
 * <li><code>Rectangle, Cuboid</code>: the box itself.</li>
 * <li><code>Disk, Annulus</code> (also ellipses and sectors): polar coordinates.</li>
 * <li><code>Circle</code> (also ellipse arcs) and <code>Line</code>: integrals along the curve, with
 * its arc length element.</li>
 * <li><code>Triangle, Simplex, Tetrahedron</code>: the standard simplex
 * <code>0 <= u1, 0 <= u2 <= 1 - u1, ...</code> mapped affinely onto it; a triangle in space is a
 * surface. <code>Polygon</code>: the triangles of an ear clipping triangulation.</li>
 * <li><code>ParametricRegion</code>: its parameter box, with the absolute Jacobian determinant, or
 * the root of the Gram determinant for a curve or a surface.</li>
 * <li>Any other region with a condition from <code>RegionMember</code>, like
 * <code>ImplicitRegion</code> or a union or intersection of regions: the cylindrical cells which
 * <code>Reduce</code> over the reals gives for it, each an iterated integral with dependent bounds;
 * the cells of lower dimension are left out. If <code>Reduce</code> gives no such cells,
 * <code>f*Boole(condition)</code> over the bounding box from <code>RegionBounds</code>.</li>
 * </ul>
 */
final class NIntegrateRegions {

  /** The time <code>Reduce</code> gets for the cells of a region. */
  private static final long REDUCE_MILLIS = 10000L;

  /** The most cells or pieces a region is split into. */
  private static final int MAX_PIECES = 64;

  private NIntegrateRegions() {}

  /** Is <code>spec</code> a region specification <code>{x, y, ...} ∈ region</code> or <code>x ∈ region</code>. */
  static boolean isRegionSpec(IExpr spec) {
    if (!spec.isAST(S.Element, 3)) {
      return false;
    }
    IExpr variables = spec.first();
    if (variables.isList()) {
      IAST list = (IAST) variables;
      if (list.argSize() == 0) {
        return false;
      }
      for (int i = 1; i < list.size(); i++) {
        if (!list.get(i).isVariable() || list.get(i).isBuiltInSymbol()) {
          return false;
        }
        for (int j = 1; j < i; j++) {
          if (list.get(j).equals(list.get(i))) {
            return false;
          }
        }
      }
      return true;
    }
    return variables.isVariable() && !variables.isBuiltInSymbol();
  }

  /**
   * The integral of <code>f</code> over the region of the specification <code>call.arg2()</code>,
   * with the options of <code>call</code>.
   *
   * @return {@link F#NIL} if the region cannot be integrated over or a piece has no numerical value
   */
  static @AllowNIL IExpr integrate(IAST call, EvalEngine engine) {
    IExpr f = call.arg1();
    IExpr spec = call.arg2();
    IAST variables = spec.first().isList() ? (IAST) spec.first() : F.List(spec.first());
    IExpr region = spec.second();
    IExpr dimension = engine.evalQuiet(F.unaryAST1(S.RegionEmbeddingDimension, region));
    if (dimension.isInteger() && dimension.toIntDefault() != variables.argSize()) {
      // The number of variables `1` should match the region embedding dimension `2`.
      return Errors.printMessage(call.topHead(), "vedim",
          F.List(F.ZZ(variables.argSize()), dimension), engine);
    }
    List<IAST> pieces = pieces(call, f, variables, region, engine);
    if (pieces == null) {
      if (isBasicShape(region)) {
        // Invalid integration variable or limit(s) in `1`.
        return Errors.printMessage(call.topHead(), "ilim", F.List(spec), engine);
      }
      // The region `1` cannot be integrated over in the variables `2`.
      return Errors.printMessage(call.topHead(), "reg", F.List(region, variables), engine);
    }
    IExpr sum = F.C0;
    for (IAST piece : pieces) {
      engine.checkTimeLimit();
      IExpr value = engine.evaluate(piece);
      if (!value.isNumber()) {
        return F.NIL;
      }
      sum = engine.evaluate(F.Plus(sum, value));
    }
    return sum.isExactNumber() ? engine.evaluate(F.N(sum)) : sum;
  }

  /**
   * The iterated integrals over the pieces of a region with the head of <code>call</code>.
   *
   * @return <code>null</code> if the region cannot be integrated over
   */
  static List<IAST> pieces(IAST call, IExpr f, IAST variables, IExpr region, EvalEngine engine) {
    List<IAST> pieces = explicitPieces(call, f, variables, region, engine);
    return pieces == null ? cellPieces(call, f, variables, region, engine) : pieces;
  }

  /** The iterated integral with the head of <code>call</code> for one piece. */
  private static IAST piece(IAST call, IExpr integrand, IExpr... iterators) {
    IASTAppendable result = F.ast(call.isAST(S.Integrate) ? S.Integrate : S.NIntegrate,
        iterators.length + call.argSize());
    result.append(integrand);
    for (IExpr iterator : iterators) {
      result.append(iterator);
    }
    for (int i = 3; i < call.size(); i++) {
      result.append(call.get(i));
    }
    return result;
  }

  /**
   * Is <code>region</code> a shape given by points and radii, whose parameters are invalid if it
   * cannot be integrated over.
   */
  private static boolean isBasicShape(IExpr region) {
    return region.isAST(S.Disk) || region.isAST(S.Annulus) || region.isAST(S.Circle)
        || region.isAST(S.Rectangle) || region.isAST(S.Cuboid) || region.isAST(S.Triangle)
        || region.isAST(S.Simplex) || region.isAST(S.Tetrahedron) || region.isAST(S.Polygon)
        || region.isAST(S.Line) || region.isAST(S.Ball) || region.isAST(S.Sphere);
  }

  /** <code>f</code> with the variables replaced by the coordinate expressions. */
  private static IExpr substitute(IExpr f, IAST variables, IExpr[] coordinates) {
    IASTAppendable rules = F.ListAlloc(variables.argSize());
    for (int i = 1; i < variables.size(); i++) {
      rules.append(F.Rule(variables.get(i), coordinates[i - 1]));
    }
    return F.subst(f, rules);
  }

  /** A point with <code>dimension</code> numeric coordinates, or <code>null</code>. */
  private static IAST point(IExpr expr, int dimension) {
    if (!expr.isList() || expr.argSize() != dimension) {
      return null;
    }
    for (IExpr coordinate : (IAST) expr) {
      if (!coordinate.isNumericFunction(true)) {
        return null;
      }
    }
    return (IAST) expr;
  }

  /** A list of points of <code>dimension</code> coordinates, or <code>null</code>. */
  private static List<IAST> points(IExpr expr, int dimension) {
    if (!expr.isList() || expr.argSize() == 0) {
      return null;
    }
    List<IAST> result = new ArrayList<IAST>();
    for (IExpr item : (IAST) expr) {
      IAST p = point(item, dimension);
      if (p == null) {
        return null;
      }
      result.add(p);
    }
    return result;
  }

  /** A positive numeric radius, or <code>null</code>. */
  private static IExpr radius(IExpr r, EvalEngine engine) {
    double value = engine.evalN(r).evalfNaN();
    return r.isNumericFunction(true) && value > 0.0 ? r : null;
  }

  /**
   * The pieces of a region with an explicit parametrization.
   *
   * @return <code>null</code> if the region is not one of these or doesn't fit the variables
   */
  private static List<IAST> explicitPieces(IAST call, IExpr f, IAST variables, IExpr region,
      EvalEngine engine) {
    final int n = variables.argSize();
    if ((region.isAST(S.Rectangle) && n == 2) || (region.isAST(S.Cuboid) && n >= 1)) {
      return box(call, f, variables, (IAST) region);
    }
    if (region.isAST(S.Disk) && n == 2) {
      return disk(call, f, variables, (IAST) region, false, engine);
    }
    if (region.isAST(S.Annulus) && n == 2) {
      return disk(call, f, variables, (IAST) region, true, engine);
    }
    if (region.isAST(S.Circle) && n == 2) {
      return circle(call, f, variables, (IAST) region, engine);
    }
    if (region.isAST(S.Line, 2)) {
      return line(call, f, variables, region.first(), engine);
    }
    if (region.isAST(S.Triangle) && region.argSize() <= 1) {
      IExpr vertices = region.argSize() == 0 ? F.List(F.List(F.C0, F.C0), F.List(F.C1, F.C0),
          F.List(F.C0, F.C1)) : region.first();
      List<IAST> p = points(vertices, n);
      return p == null || p.size() != 3 ? null : simplex(call, f, variables, p, engine);
    }
    if ((region.isAST(S.Simplex, 2) || region.isAST(S.Tetrahedron, 2))) {
      List<IAST> p = points(region.first(), n);
      return p == null || p.size() < 2 || p.size() > n + 1 ? null
          : simplex(call, f, variables, p, engine);
    }
    if (region.isAST(S.Polygon, 2) && n == 2) {
      return polygon(call, f, variables, region.first(), engine);
    }
    if (region.isAST(S.ParametricRegion, 3)) {
      return parametric(call, f, variables, (IAST) region, engine);
    }
    if ((region.isAST(S.Parallelogram, 3) || region.isAST(S.Parallelepiped, 3))
        && region.second().argSize() < n) {
      return flatParallelepiped(call, f, variables, (IAST) region, engine);
    }
    return null;
  }

  /**
   * <code>Parallelepiped(p, {v1, v2, ...})</code> with fewer edges than coordinates, in the
   * parameters <code>p + u1*v1 + u2*v2 + ...</code> from <code>0</code> to <code>1</code>.
   */
  private static List<IAST> flatParallelepiped(IAST call, IExpr f, IAST variables, IAST region,
      EvalEngine engine) {
    final int n = variables.argSize();
    List<IAST> edges = points(region.arg2(), n);
    if (edges == null || point(region.arg1(), n) == null) {
      return null;
    }
    return parallelepiped(call, f, variables, region, engine);
  }

  /** The iterated integral over the parameters of the edges, which may be symbolic. */
  static List<IAST> parallelepiped(IAST call, IExpr f, IAST variables, IAST region,
      EvalEngine engine) {
    final IAST edges = (IAST) region.arg2();
    IASTAppendable sum = F.PlusAlloc(edges.size() + 1);
    sum.append(region.arg1());
    IASTAppendable ranges = F.ListAlloc(edges.size());
    for (IExpr edge : edges) {
      ISymbol u = F.Dummy("u");
      sum.append(F.Times(u, edge));
      ranges.append(F.List(u, F.C0, F.C1));
    }
    return parametric(call, f, variables,
        F.binaryAST2(S.ParametricRegion, engine.evaluate(sum), ranges), engine);
  }

  /** <code>Rectangle({x1, y1}, {x2, y2})</code>, <code>Cuboid(...)</code> and their defaults. */
  private static List<IAST> box(IAST call, IExpr f, IAST variables, IAST region) {
    final int n = variables.argSize();
    IAST lower;
    IAST upper;
    if (region.argSize() == 0) {
      lower = F.constantArray(F.C0, n);
      upper = F.constantArray(F.C1, n);
    } else {
      lower = point(region.arg1(), n);
      if (lower == null) {
        return null;
      }
      if (region.argSize() == 1) {
        upper = (IAST) F.mapList(lower, c -> F.Plus(c, F.C1));
      } else if (region.argSize() == 2) {
        upper = point(region.arg2(), n);
      } else {
        return null;
      }
    }
    if (upper == null) {
      return null;
    }
    IExpr[] iterators = new IExpr[n];
    for (int i = 0; i < n; i++) {
      iterators[i] = F.List(variables.get(i + 1), lower.get(i + 1), upper.get(i + 1));
    }
    List<IAST> result = new ArrayList<IAST>();
    result.add(piece(call, f, iterators));
    return result;
  }

  /**
   * <code>Disk(c, r, {t1, t2})</code> with <code>r</code> or <code>{rx, ry}</code>, and
   * <code>Annulus(c, {r1, r2}, {t1, t2})</code>, in polar coordinates around <code>c</code>.
   */
  private static List<IAST> disk(IAST call, IExpr f, IAST variables, IAST region, boolean annulus,
      EvalEngine engine) {
    IAST center = region.argSize() >= 1 ? point(region.arg1(), 2) : F.List(F.C0, F.C0);
    if (center == null || region.argSize() > 3) {
      return null;
    }
    IExpr rx = F.C1;
    IExpr ry = F.C1;
    IExpr inner = F.C0;
    IExpr outer = F.C1;
    if (region.argSize() >= 2) {
      IExpr r = region.arg2();
      if (annulus) {
        if (!r.isList2()) {
          return null;
        }
        inner = r.first();
        outer = radius(r.second(), engine);
        double innerValue = engine.evalN(inner).evalfNaN();
        if (outer == null || !(innerValue >= 0.0) || !inner.isNumericFunction(true)) {
          return null;
        }
        if (innerValue > engine.evalN(outer).evalfNaN()) {
          // the radii in either order, as Area takes them
          IExpr swap = inner;
          inner = outer;
          outer = swap;
        }
      } else {
        IExpr[] semiAxes = radii(r, engine);
        if (semiAxes == null) {
          return null;
        }
        rx = semiAxes[0];
        ry = semiAxes[1];
      }
    }
    IExpr[] range = angles(region);
    if (range == null) {
      return null;
    }
    IExpr from = range[0];
    IExpr to = range[1];
    ISymbol rho = F.Dummy("ρ");
    ISymbol theta = F.Dummy("θ");
    IExpr x = F.Plus(center.arg1(), F.Times(rx, rho, F.Cos(theta)));
    IExpr y = F.Plus(center.arg2(), F.Times(ry, rho, F.Sin(theta)));
    IExpr integrand = F.Times(substitute(f, variables, new IExpr[] {x, y}), rx, ry, rho);
    List<IAST> result = new ArrayList<IAST>();
    result.add(piece(call, integrand, F.List(theta, from, to),
        annulus ? F.List(rho, inner, outer) : F.List(rho, F.C0, F.C1)));
    return result;
  }

  /** The semi-axes <code>{rx, ry}</code> of a radius <code>r</code> or <code>{rx, ry}</code>, or null. */
  private static IExpr[] radii(IExpr r, EvalEngine engine) {
    IExpr rx = radius(r.isList2() ? r.first() : r, engine);
    IExpr ry = r.isList2() ? radius(r.second(), engine) : rx;
    return rx == null || ry == null ? null : new IExpr[] {rx, ry};
  }

  /**
   * The angles <code>{t1, t2}</code> of the third argument of a disk or circle, <code>{0,
   * 2*Pi}</code> without one, or null. As the region functions take them, the smaller angle comes
   * first, and a range of more than a full turn is the full disk or circle.
   */
  private static IExpr[] angles(IAST region) {
    if (region.argSize() < 3) {
      return new IExpr[] {F.C0, F.C2Pi};
    }
    IExpr range = region.arg3();
    if (!range.isList2() || !range.first().isNumericFunction(true)
        || !range.second().isNumericFunction(true)) {
      return null;
    }
    IExpr from = range.first();
    IExpr to = range.second();
    double fromValue = from.evalfNaN();
    double toValue = to.evalfNaN();
    if (!Double.isFinite(fromValue) || !Double.isFinite(toValue)) {
      return null;
    }
    if (fromValue > toValue) {
      IExpr swap = from;
      from = to;
      to = swap;
    }
    if (Math.abs(toValue - fromValue) >= 2.0 * Math.PI) {
      return new IExpr[] {F.C0, F.C2Pi};
    }
    return new IExpr[] {from, to};
  }

  /** <code>Circle(c, r, {t1, t2})</code> with <code>r</code> or <code>{rx, ry}</code>: a curve. */
  private static List<IAST> circle(IAST call, IExpr f, IAST variables, IAST region,
      EvalEngine engine) {
    IAST center = region.argSize() >= 1 ? point(region.arg1(), 2) : F.List(F.C0, F.C0);
    if (center == null || region.argSize() > 3) {
      return null;
    }
    IExpr rx = F.C1;
    IExpr ry = F.C1;
    if (region.argSize() >= 2) {
      IExpr[] semiAxes = radii(region.arg2(), engine);
      if (semiAxes == null) {
        return null;
      }
      rx = semiAxes[0];
      ry = semiAxes[1];
    }
    IExpr[] range = angles(region);
    if (range == null) {
      return null;
    }
    IExpr from = range[0];
    IExpr to = range[1];
    ISymbol theta = F.Dummy("θ");
    IExpr x = F.Plus(center.arg1(), F.Times(rx, F.Cos(theta)));
    IExpr y = F.Plus(center.arg2(), F.Times(ry, F.Sin(theta)));
    IExpr speed = rx.equals(ry) ? rx
        : F.Sqrt(F.Plus(F.Times(F.Sqr(rx), F.Sqr(F.Sin(theta))),
            F.Times(F.Sqr(ry), F.Sqr(F.Cos(theta)))));
    List<IAST> result = new ArrayList<IAST>();
    result.add(piece(call, F.Times(substitute(f, variables, new IExpr[] {x, y}), speed),
        F.List(theta, from, to)));
    return result;
  }

  /** <code>Line({p1, p2, ...})</code> or a list of such lines: the sum over the segments. */
  private static List<IAST> line(IAST call, IExpr f, IAST variables, IExpr points,
      EvalEngine engine) {
    final int n = variables.argSize();
    List<IAST> path = points(points, n);
    List<IAST> result = new ArrayList<IAST>();
    if (path == null) {
      // several lines
      if (!points.isList()) {
        return null;
      }
      for (IExpr line : (IAST) points) {
        List<IAST> pieces = line(call, f, variables, line, engine);
        if (pieces == null) {
          return null;
        }
        result.addAll(pieces);
      }
      return result;
    }
    if (path.size() < 2 || path.size() > MAX_PIECES) {
      return null;
    }
    ISymbol t = F.Dummy("t");
    for (int k = 0; k + 1 < path.size(); k++) {
      IAST p = path.get(k);
      IAST q = path.get(k + 1);
      IExpr[] coordinates = new IExpr[n];
      IASTAppendable difference = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        IExpr d = F.Subtract(q.get(i + 1), p.get(i + 1));
        difference.append(d);
        coordinates[i] = F.Plus(p.get(i + 1), F.Times(t, d));
      }
      IExpr length = engine.evaluate(F.Norm(difference));
      result.add(piece(call, F.Times(substitute(f, variables, coordinates), length),
          F.List(t, F.C0, F.C1)));
    }
    return result;
  }

  /**
   * The simplex with the vertices <code>p0, p1, ..., pm</code> in <code>n</code> dimensions:
   * <code>p0 + u1 (p1 - p0) + ... + um (pm - p0)</code> over <code>0 <= u1 <= 1</code>,
   * <code>0 <= u2 <= 1 - u1</code>, ..., with the volume element of the map.
   */
  private static List<IAST> simplex(IAST call, IExpr f, IAST variables, List<IAST> vertices,
      EvalEngine engine) {
    final int n = variables.argSize();
    final int m = vertices.size() - 1;
    IAST p0 = vertices.get(0);
    ISymbol[] u = new ISymbol[m];
    for (int k = 0; k < m; k++) {
      u[k] = F.Dummy("u" + (k + 1));
    }
    IExpr[] coordinates = new IExpr[n];
    IASTAppendable edges = F.ListAlloc(m);
    for (int k = 1; k <= m; k++) {
      IASTAppendable edge = F.ListAlloc(n);
      for (int i = 1; i <= n; i++) {
        edge.append(F.Subtract(vertices.get(k).get(i), p0.get(i)));
      }
      edges.append(edge);
    }
    for (int i = 0; i < n; i++) {
      IASTAppendable sum = F.PlusAlloc(m + 1);
      sum.append(p0.get(i + 1));
      for (int k = 0; k < m; k++) {
        sum.append(F.Times(u[k], edges.get(k + 1).get(i + 1)));
      }
      coordinates[i] = sum;
    }
    // |det E| for a full simplex, Sqrt(det(E.E^T)) for a lower dimensional one
    IExpr volume = m == n ? engine.evaluate(F.Abs(F.Det(edges)))
        : engine.evaluate(F.Sqrt(F.Det(LinearAlgebraUtil.dotTogether(engine, edges,
            F.Transpose(edges)))));
    if (!volume.isNumericFunction(true) || engine.evalN(volume).isZero()) {
      return null;
    }
    IExpr[] iterators = new IExpr[m];
    IExpr rest = F.C1;
    for (int k = 0; k < m; k++) {
      iterators[k] = F.List(u[k], F.C0, rest);
      rest = F.Subtract(rest, u[k]);
    }
    List<IAST> result = new ArrayList<IAST>();
    result.add(piece(call, F.Times(substitute(f, variables, coordinates), volume), iterators));
    return result;
  }

  /** A simple polygon in the plane, or a list of them: the triangles of ear clipping. */
  private static List<IAST> polygon(IAST call, IExpr f, IAST variables, IExpr vertices,
      EvalEngine engine) {
    List<IAST> corners = points(vertices, 2);
    List<IAST> result = new ArrayList<IAST>();
    if (corners == null) {
      if (!vertices.isList()) {
        return null;
      }
      for (IExpr polygon : (IAST) vertices) {
        List<IAST> pieces = polygon(call, f, variables, polygon, engine);
        if (pieces == null) {
          return null;
        }
        result.addAll(pieces);
      }
      return result;
    }
    int[][] triangles = earClipping(corners, engine);
    if (triangles == null || triangles.length > MAX_PIECES) {
      return null;
    }
    for (int[] triangle : triangles) {
      List<IAST> p = new ArrayList<IAST>();
      for (int index : triangle) {
        p.add(corners.get(index));
      }
      List<IAST> pieces = simplex(call, f, variables, p, engine);
      if (pieces == null) {
        return null;
      }
      result.addAll(pieces);
    }
    return result;
  }

  /**
   * The triangles of a simple polygon, as indices of its corners, by ear clipping.
   *
   * @return <code>null</code> for a polygon with fewer than 3 corners or one which crosses itself
   */
  private static int[][] earClipping(List<IAST> corners, EvalEngine engine) {
    int count = corners.size();
    if (count >= 2 && corners.get(0).equals(corners.get(count - 1))) {
      // a closing corner which repeats the first one
      count--;
    }
    if (count < 3) {
      return null;
    }
    double[] x = new double[count];
    double[] y = new double[count];
    for (int i = 0; i < count; i++) {
      x[i] = engine.evalN(corners.get(i).arg1()).evalfNaN();
      y[i] = engine.evalN(corners.get(i).arg2()).evalfNaN();
      if (!Double.isFinite(x[i]) || !Double.isFinite(y[i])) {
        return null;
      }
    }
    double area = 0.0;
    for (int i = 0; i < count; i++) {
      int j = (i + 1) % count;
      area += x[i] * y[j] - x[j] * y[i];
    }
    if (area == 0.0) {
      return null;
    }
    double orientation = Math.signum(area);
    List<Integer> remaining = new ArrayList<Integer>();
    for (int i = 0; i < count; i++) {
      remaining.add(i);
    }
    List<int[]> triangles = new ArrayList<int[]>();
    int guard = 0;
    while (remaining.size() > 3) {
      if (guard++ > count * count) {
        return null;
      }
      boolean clipped = false;
      int size = remaining.size();
      for (int k = 0; k < size; k++) {
        int a = remaining.get((k + size - 1) % size);
        int b = remaining.get(k);
        int c = remaining.get((k + 1) % size);
        double cross = (x[b] - x[a]) * (y[c] - y[a]) - (y[b] - y[a]) * (x[c] - x[a]);
        if (cross * orientation <= 0.0) {
          // a reflex or straight corner is no ear
          continue;
        }
        boolean empty = true;
        for (int other : remaining) {
          if (other != a && other != b && other != c
              && inTriangle(x[other], y[other], x[a], y[a], x[b], y[b], x[c], y[c])) {
            empty = false;
            break;
          }
        }
        if (empty) {
          triangles.add(new int[] {a, b, c});
          remaining.remove(k);
          clipped = true;
          break;
        }
      }
      if (!clipped) {
        return null;
      }
    }
    triangles.add(new int[] {remaining.get(0), remaining.get(1), remaining.get(2)});
    return triangles.toArray(new int[0][]);
  }

  private static boolean inTriangle(double px, double py, double ax, double ay, double bx,
      double by, double cx, double cy) {
    double d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by);
    double d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy);
    double d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay);
    boolean negative = d1 < 0 || d2 < 0 || d3 < 0;
    boolean positive = d1 > 0 || d2 > 0 || d3 > 0;
    return !(negative && positive);
  }

  /** The coordinates of a <code>ParametricRegion</code>, its parameters and their ranges. */
  static final class ParametricMap {
    final IAST map;
    final IAST parameters;
    /** The lists <code>{u, from, to}</code> in the order of the parameters. */
    final IExpr[] ranges;

    private ParametricMap(IAST map, IAST parameters, IExpr[] ranges) {
      this.map = map;
      this.parameters = parameters;
      this.ranges = ranges;
    }
  }

  /** The parts of a <code>ParametricRegion</code>, or <code>null</code> without simple ranges. */
  static ParametricMap parametricMap(IAST region) {
    IAST map;
    IAST parameters;
    IExpr[] iterators;
    if (region.arg1().isList2() && region.arg1().first().isList() && region.arg2().isList()) {
      map = (IAST) region.arg1().first();
      parameters = (IAST) region.arg2();
      iterators = cellIterators(region.arg1().second(), parameters);
    } else if (region.arg1().isList() && region.arg2().isList()
        && ((IAST) region.arg2()).forAll(IExpr::isList3)) {
      map = (IAST) region.arg1();
      IAST ranges = (IAST) region.arg2();
      parameters = F.mapList(ranges, IExpr::first);
      iterators = new IExpr[ranges.argSize()];
      for (int k = 0; k < iterators.length; k++) {
        iterators[k] = ranges.get(k + 1);
      }
    } else {
      return null;
    }
    return iterators == null || iterators.length == 0 ? null
        : new ParametricMap(map, parameters, iterators);
  }

  /**
   * <code>ParametricRegion({{x1(u), ...}, condition}, {u1, ...})</code> or
   * <code>ParametricRegion({x1(u), ...}, {{u1, a1, b1}, ...})</code>: the parameter ranges with
   * the absolute Jacobian determinant, or the root of the Gram determinant of a curve or surface.
   */
  private static List<IAST> parametric(IAST call, IExpr f, IAST variables, IAST region,
      EvalEngine engine) {
    final int n = variables.argSize();
    final ParametricMap parametric = parametricMap(region);
    if (parametric == null || parametric.map.argSize() != n
        || parametric.parameters.argSize() > n) {
      return null;
    }
    final IAST map = parametric.map;
    final IAST parameters = parametric.parameters;
    final IExpr[] iterators = parametric.ranges;
    final int m = parameters.argSize();
    // the parameters as unique symbols, so that they cannot meet the variables of the integrand
    IASTAppendable rename = F.ListAlloc(m);
    for (int k = 1; k <= m; k++) {
      rename.append(F.Rule(parameters.get(k), F.Dummy("p" + k)));
    }
    IAST coordinates = (IAST) F.subst(map, rename);
    IExpr[] renamedIterators = new IExpr[m];
    for (int k = 0; k < m; k++) {
      renamedIterators[k] = F.subst(iterators[k], rename);
    }
    IASTAppendable jacobian = F.ListAlloc(n);
    for (int i = 1; i <= n; i++) {
      IASTAppendable row = F.ListAlloc(m);
      for (int k = 1; k <= m; k++) {
        row.append(F.D(coordinates.get(i), rename.get(k).second()));
      }
      jacobian.append(row);
    }
    IExpr element = m == n ? F.Abs(F.Det(jacobian))
        : F.Sqrt(F.Det(LinearAlgebraUtil.dotTogether(engine, F.Transpose(jacobian), jacobian)));
    element = engine.evaluate(element);
    IExpr[] substituted = new IExpr[n];
    for (int i = 0; i < n; i++) {
      substituted[i] = coordinates.get(i + 1);
    }
    List<IAST> result = new ArrayList<IAST>();
    result.add(piece(call, F.Times(substitute(f, variables, substituted), element),
        renamedIterators));
    return result;
  }

  /**
   * The cells of a region from its condition: <code>Reduce(condition, variables, Reals)</code>,
   * as a disjunction of conjunctions, each an iterated integral; or <code>f*Boole(condition)</code>
   * over its bounding box.
   *
   * @return <code>null</code> if neither works
   */
  private static List<IAST> cellPieces(IAST call, IExpr f, IAST variables, IExpr region,
      EvalEngine engine) {
    int dimension = RegionDimension.getRegionDimension(RegionPrimitives.unwrapRegion(region));
    if (dimension >= 0 && dimension < variables.argSize()) {
      // a curve or surface has no volume: its cells and its condition would both give 0
      return null;
    }
    IExpr condition = engine.evalQuiet(F.RegionMember(region, variables));
    if (condition.isAST(S.RegionMember) || condition.isFalse() || condition.isTrue()
        || condition.isFree(x -> variables.contains(x), true)) {
      return null;
    }
    IExpr reduced = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.unaryAST1(S.LogicalExpand,
            // the cells of an exact integral can't be checked numerically: no bound may be redundant
            call.isAST(S.Integrate) ? F.binaryAST2(S.CylindricalDecomposition, condition, variables)
                : F.Reduce(condition, variables, S.Reals))),
        REDUCE_MILLIS);
    List<IAST> result = new ArrayList<IAST>();
    if (reduced.isFalse()) {
      // an empty region
      result.add(piece(call, F.C0, F.List(variables.arg1(), F.C0, F.C1)));
      return result;
    }
    if (reduced.isPresent() && !reduced.isAST(S.Reduce)
        && !reduced.isAST(S.CylindricalDecomposition)) {
      IAST cells = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
      boolean complete = cells.argSize() <= MAX_PIECES;
      for (int i = 1; complete && i < cells.size(); i++) {
        IExpr cell = cells.get(i);
        if (isLowerDimensional(cell, variables)) {
          continue;
        }
        IExpr[] iterators = cellIterators(cell, variables);
        if (iterators == null) {
          complete = false;
        } else {
          result.add(piece(call, f, iterators));
        }
      }
      if (complete && !result.isEmpty()) {
        return result;
      }
    }
    if (call.isAST(S.Integrate)) {
      return null;
    }
    // Boole(condition) over the bounding box
    IExpr bounds = engine.evalQuiet(F.unaryAST1(S.RegionBounds, region));
    if (!bounds.isList() || bounds.argSize() != variables.argSize()) {
      return null;
    }
    IExpr[] iterators = new IExpr[variables.argSize()];
    for (int i = 0; i < iterators.length; i++) {
      IExpr range = bounds.getAt(i + 1);
      if (!range.isList2() || !range.first().isNumericFunction(true)
          || !range.second().isNumericFunction(true)) {
        return null;
      }
      iterators[i] = F.List(variables.get(i + 1), range.first(), range.second());
    }
    result.clear();
    result.add(piece(call, F.Times(f, F.Boole(condition)), iterators));
    return result;
  }

  /** Does the cell fix a variable by an equation, so that it has no volume. */
  private static boolean isLowerDimensional(IExpr cell, IAST variables) {
    IAST conjunction = cell.isAnd() ? (IAST) cell : F.And(cell);
    for (IExpr atom : conjunction) {
      if (atom.isEqual() && !atom.isFree(x -> variables.contains(x), true)) {
        return true;
      }
    }
    return false;
  }

  /**
   * The iterators <code>{v1, a1, b1}, {v2, a2(v1), b2(v1)}, ...</code> of a conjunction of bounds
   * on the variables in their order, as <code>Reduce</code> gives them; a variable without a bound
   * on one side ranges to infinity there.
   *
   * @return <code>null</code> if a relation is no bound <code>a < v</code> or <code>v < b</code>
   *         with the bound free of <code>v</code> and the variables after it
   */
  private static IExpr[] cellIterators(IExpr cell, IAST variables) {
    final int n = variables.argSize();
    IExpr[] lower = new IExpr[n];
    IExpr[] upper = new IExpr[n];
    IAST conjunction = cell.isAnd() ? (IAST) cell : F.And(cell);
    for (IExpr atom : conjunction) {
      List<IExpr[]> relations = relations(atom);
      if (relations == null) {
        return null;
      }
      for (IExpr[] relation : relations) {
        // relation[0] < relation[1]
        if (!addBound(relation[0], relation[1], variables, lower, upper)) {
          return null;
        }
      }
    }
    IExpr[] iterators = new IExpr[n];
    for (int k = 0; k < n; k++) {
      iterators[k] = F.List(variables.get(k + 1), lower[k] == null ? F.CNInfinity : lower[k],
          upper[k] == null ? F.CInfinity : upper[k]);
    }
    return iterators;
  }

  /** Record <code>small < large</code> as a bound of one of the variables. */
  private static boolean addBound(IExpr small, IExpr large, IAST variables, IExpr[] lower,
      IExpr[] upper) {
    int k = variables.indexOf(large) - 1;
    if (k >= 0 && isFreeOfLater(small, variables, k)) {
      lower[k] = lower[k] == null ? small : F.Max(lower[k], small);
      return true;
    }
    k = variables.indexOf(small) - 1;
    if (k >= 0 && isFreeOfLater(large, variables, k)) {
      upper[k] = upper[k] == null ? large : F.Min(upper[k], large);
      return true;
    }
    // a relation between constants
    return small.isFree(x -> variables.contains(x), true)
        && large.isFree(x -> variables.contains(x), true);
  }

  private static boolean isFreeOfLater(IExpr bound, IAST variables, int k) {
    for (int j = k + 1; j <= variables.argSize(); j++) {
      if (!bound.isFree(variables.get(j))) {
        return false;
      }
    }
    return true;
  }

  /**
   * The relations <code>{a, b}</code> meaning <code>a < b</code> (or <code>a <= b</code>) of a
   * comparison or a chain of comparisons; an <code>Unequal</code> gives none.
   *
   * @return <code>null</code> for anything else
   */
  private static List<IExpr[]> relations(IExpr atom) {
    List<IExpr[]> result = new ArrayList<IExpr[]>();
    if (atom.isAST(S.Unequal)) {
      return result;
    }
    if (atom.isAST(S.Inequality) && atom.argSize() >= 3 && (atom.argSize() & 1) != 0) {
      for (int i = 1; i + 2 <= atom.argSize(); i += 2) {
        IExpr a = atom.getAt(i);
        IExpr op = atom.getAt(i + 1);
        IExpr b = atom.getAt(i + 2);
        if (op == S.Less || op == S.LessEqual) {
          result.add(new IExpr[] {a, b});
        } else if (op == S.Greater || op == S.GreaterEqual) {
          result.add(new IExpr[] {b, a});
        } else {
          return null;
        }
      }
      return result;
    }
    boolean ascending = atom.isAST(S.Less) || atom.isAST(S.LessEqual);
    boolean descending = atom.isAST(S.Greater) || atom.isAST(S.GreaterEqual);
    if ((!ascending && !descending) || atom.argSize() < 2) {
      return null;
    }
    for (int i = 1; i < atom.argSize(); i++) {
      IExpr a = atom.getAt(i);
      IExpr b = atom.getAt(i + 1);
      result.add(ascending ? new IExpr[] {a, b} : new IExpr[] {b, a});
    }
    return result;
  }
}
