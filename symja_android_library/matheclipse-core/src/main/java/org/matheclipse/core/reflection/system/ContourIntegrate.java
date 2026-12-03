package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.Assumptions;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.integrate.ContourIntegration;
import org.matheclipse.core.integrate.ContourPath;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.ParserConfig;

/**
 * <pre>
 * <code>ContourIntegrate(f, Element(z, contour))</code>
 * </pre>
 *
 * <blockquote>
 * <p>
 * the integral of <code>f</code> with respect to the complex variable <code>z</code> along the
 * <code>contour</code>, a curve given by a region whose points <code>{x, y}</code> stand for
 * <code>x+I*y</code>.
 * </p>
 * </blockquote>
 *
 * <p>
 * A region with an area stands for its boundary, which is run counterclockwise around the region:
 * the boundary of a hole runs clockwise. <code>Line</code> and <code>ParametricRegion</code> are
 * run as they are written. <code>Direction-&gt;"Clockwise"</code> runs a circle or a boundary
 * clockwise.
 */
public class ContourIntegrate extends AbstractFunctionOptionEvaluator {

  /** The most vertices of a polygon or a line. */
  private static final int MAX_VERTICES = 256;

  /** The most turns of an arc. */
  private static final int MAX_TURNS = 32;

  public ContourIntegrate() {
    // default ctor
  }

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    if (argSize != 2) {
      return F.NIL;
    }
    IExpr specification = ast.arg2();
    if (!specification.isAST(S.Element, 3)) {
      specification = engine.evaluate(specification);
      if (!specification.isAST(S.Element, 3)) {
        return F.NIL;
      }
    }
    final IExpr variable = specification.first();
    if (!variable.isSymbol() || ((ISymbol) variable).hasProtectedAttribute()) {
      // `1` is not a valid variable.
      return Errors.printMessage(S.ContourIntegrate, "ivar", F.List(variable), engine);
    }
    final ISymbol z = (ISymbol) variable;
    final IExpr region = specification.second();

    final IAssumptions oldAssumptions = engine.getAssumptions();
    try {
      final IExpr assumptions =
          Integrate.assumptionsInForce(engine.evaluate(options[0]));
      final boolean generateConditions = !engine.evaluate(options[1]).isFalse();
      final IExpr direction = engine.evaluate(options[2]);
      final boolean clockwise = direction.isString() && "Clockwise".equals(direction.toString());
      if (direction != S.Automatic && !clockwise) {
        return F.NIL;
      }
      final boolean principalValue = engine.evaluate(options[3]).isTrue();
      final IExpr workingPrecision = engine.evaluate(options[4]);
      // the variable is local: a value it has outside does not reach the call
      return engine.evalBlock(() -> integrate(ast, z, region, assumptions, generateConditions,
          clockwise, principalValue, workingPrecision, engine), F.List(z));
    } finally {
      engine.setAssumptions(oldAssumptions);
    }
  }

  private static @AllowNIL IExpr integrate(IAST ast, ISymbol z, IExpr region,
      IExpr assumptions, boolean generateConditions, boolean clockwise, boolean principalValue,
      IExpr workingPrecision, EvalEngine engine) {
    IExpr function = engine.evaluate(ast.arg1());
    if (function.isList()) {
      // not Listable: the second argument is a specification, which is not threaded over
      return engine.evaluate(((IAST) function).mapThread(ast, 1));
    }
    IExpr contour = RegionPrimitives.normalizedRegion(engine.evaluate(region));

    long precision = -1;
    // the input as written too: 1.0/z evaluates to 1/z
    final boolean inexact = ContourPath.hasInexactNumber(ast.arg1())
        || ContourPath.hasInexactNumber(function) || ContourPath.hasInexactNumber(contour);
    boolean numeric = engine.isNumericMode() || inexact;
    if (workingPrecision != S.Automatic) {
      if (workingPrecision != S.MachinePrecision) {
        int digits = workingPrecision.toIntDefault();
        if (digits <= 0) {
          return F.NIL;
        }
        if (digits > ParserConfig.MACHINE_PRECISION) {
          precision = digits;
        }
      }
      numeric = true;
    }

    boolean exactRoute = !numeric;
    if (numeric && principalValue) {
      // the principal value of an inexact problem: computed exactly, then evaluated
      function = engine.evaluate(F.Rationalize(function, F.C0));
      contour = engine.evaluate(F.Rationalize(contour, F.C0));
      exactRoute = true;
    }

    // a symbolic radius is the radius of a circle and positive
    final IExpr allAssumptions = positiveRadius(contour, assumptions);
    if (allAssumptions.isPresent() && allAssumptions.isAST()) {
      IAssumptions old = engine.getAssumptions();
      IAssumptions merged = old != null ? old.copy().addAssumption(allAssumptions)
          : Assumptions.getInstance(allAssumptions);
      if (merged != null) {
        engine.setAssumptions(merged);
      }
    }

    ContourPath path = path(contour, engine);
    if (path == null) {
      return F.NIL;
    }
    if (clockwise && runsCounterclockwise(contour, engine)) {
      path = path.reverse(engine);
    }

    if (exactRoute) {
      IExpr result = ContourIntegration.integrate(function, z, path, allAssumptions,
          principalValue, generateConditions, ast, engine);
      if (result.isPresent() && numeric) {
        return precision > 0 ? engine.evaluate(F.N(result, F.ZZ(precision)))
            : engine.evaluate(F.N(result));
      }
      return result;
    }
    if (!path.isNumeric()) {
      return F.NIL;
    }
    if (!inexact && ContourIntegration.isDivergent(function, z, path, engine)) {
      if (path.isClosed(engine)) {
        return S.Undefined;
      }
      // Integral of `1` does not converge on `2`.
      return Errors.printMessage(S.ContourIntegrate, "idiv", F.List(function, ast.arg2()),
          engine);
    }
    return ContourIntegration.numeric(function, z, path, precision, engine);
  }

  /**
   * Whether <code>Direction-&gt;"Clockwise"</code> turns the path of the contour round. The
   * direction of <code>Line</code> and <code>ParametricRegion</code> is given by their points, and
   * an arc or a sector with <code>t2 &lt; t1</code> runs clockwise already.
   */
  private static boolean runsCounterclockwise(IExpr contour, EvalEngine engine) {
    if (contour.isAST(S.Line) || contour.isAST(S.ParametricRegion)) {
      return false;
    }
    return !((contour.isAST(S.Circle) || contour.isAST(S.Annulus)) && contour.argSize() == 3
        && isBackwards(((IAST) contour).arg3(), engine));
  }

  /** Whether the angle range <code>{t1, t2}</code> has <code>t2 &lt; t1</code>. */
  private static boolean isBackwards(IExpr range, EvalEngine engine) {
    if (!range.isList2()) {
      return false;
    }
    Complex extent = number(F.Subtract(range.second(), range.first()), engine);
    return extent != null && extent.getImaginary() == 0.0 && extent.getReal() < 0.0;
  }

  /** The assumptions, with <code>r &gt; 0</code> for the symbolic radii of a contour. */
  private static IExpr positiveRadius(IExpr contour, IExpr assumptions) {
    if (!contour.isAST() || contour.argSize() < 2
        || !(contour.isAST(S.Circle) || contour.isAST(S.Disk))) {
      return assumptions;
    }
    IExpr radius = ((IAST) contour).arg2();
    IASTAppendable conditions = F.ast(S.And, 3);
    for (IExpr r : radius.isList() ? (IAST) radius : F.List(radius)) {
      if (r.isSymbol() && !r.isNumericFunction(true)) {
        conditions.append(F.Greater(r, F.C0));
      }
    }
    if (conditions.argSize() == 0) {
      return assumptions;
    }
    if (assumptions.isPresent() && assumptions.isAST()) {
      conditions.append(assumptions);
    }
    return conditions.oneIdentity1();
  }

  // --------------------------------------------------------------------------------------------
  // regions
  // --------------------------------------------------------------------------------------------

  /** The oriented path of a region, or <code>null</code> if it is not supported. */
  private static ContourPath path(IExpr region, EvalEngine engine) {
    if (!region.isAST() || !region.head().isBuiltInSymbol()) {
      return null;
    }
    final IAST reg = (IAST) region;
    switch (((IBuiltInSymbol) reg.head()).ordinal()) {
      case ID.Circle:
        return ellipse(reg, false, engine);
      case ID.Disk:
        return ellipse(reg, true, engine);
      case ID.Annulus:
        return annulus(reg, engine);
      case ID.Rectangle:
        return rectangle(reg, engine);
      case ID.Triangle:
        return triangle(reg, engine);
      case ID.Polygon:
        return polygon(reg, engine);
      case ID.RegularPolygon:
        return regularPolygon(reg, engine);
      case ID.Line:
        return line(reg, engine);
      case ID.ParametricRegion:
        return parametric(reg, engine);
      default:
        return null;
    }
  }

  /**
   * The angle range of a sector in increasing order; a full turn or more is the whole region.
   *
   * @return <code>null</code> if the order of the angles can't be decided
   */
  private static IExpr[] angles(IExpr range, EvalEngine engine) {
    if (!range.isList2()) {
      return null;
    }
    IExpr t1 = range.first();
    IExpr t2 = range.second();
    Complex extent = number(F.Subtract(t2, t1), engine);
    if (extent == null || extent.getImaginary() != 0.0 || extent.getReal() == 0.0) {
      return null;
    }
    if (extent.getReal() < 0.0) {
      IExpr swap = t1;
      t1 = t2;
      t2 = swap;
    }
    if (Math.abs(extent.getReal()) > 2.0 * Math.PI - 1e-12) {
      t2 = engine.evaluate(F.Plus(t1, F.C2Pi));
    }
    return new IExpr[] {t1, t2};
  }

  /** The radius, or <code>null</code> if it is not positive. */
  private static IExpr radius(IExpr r, EvalEngine engine) {
    IExpr value = RegionPrimitives.validRadius(r, engine);
    return value == null || value.isZero() || value.isList() ? null : value;
  }

  /**
   * <code>Circle(c, r, {t1,t2})</code>, which runs from <code>t1</code> to <code>t2</code> as
   * written, or the counterclockwise boundary of the sector <code>Disk(c, r, {t1,t2})</code> with
   * <code>t1 &lt; t2</code>.
   */
  private static ContourPath ellipse(IAST reg, boolean area, EvalEngine engine) {
    if (reg.argSize() > 3) {
      return null;
    }
    IExpr center = reg.argSize() == 0 ? F.C0 : ContourPath.toPoint(reg.arg1(), engine);
    if (center.isNIL()) {
      return null;
    }
    IExpr r = reg.argSize() >= 2 ? reg.arg2() : F.C1;
    IExpr rx = radius(r.isList2() ? r.first() : r, engine);
    IExpr ry = radius(r.isList2() ? r.second() : r, engine);
    if (rx == null || ry == null) {
      return null;
    }
    IExpr t1 = F.CNPi;
    IExpr t2 = S.Pi;
    boolean full = true;
    boolean clockwise = false;
    if (reg.argSize() == 3 && area) {
      IExpr[] range = isBackwards(reg.arg3(), engine) ? null : angles(reg.arg3(), engine);
      if (range == null) {
        return null;
      }
      t1 = range[0];
      t2 = range[1];
      full = engine.evaluate(F.Subtract(F.Subtract(t2, t1), F.C2Pi)).isZero();
    } else if (reg.argSize() == 3) {
      if (!reg.arg3().isList2()) {
        return null;
      }
      t1 = reg.arg3().first();
      t2 = reg.arg3().second();
      Complex extent = number(F.Subtract(t2, t1), engine);
      if (extent == null || extent.getImaginary() != 0.0 || extent.getReal() == 0.0
          || Math.abs(extent.getReal()) > MAX_TURNS * 2.0 * Math.PI) {
        return null;
      }
      clockwise = extent.getReal() < 0.0;
    }
    List<ContourPath.Piece> pieces = new ArrayList<ContourPath.Piece>();
    ContourPath.Piece arc =
        ContourPath.Piece.arc(center, rx, ry, t1, t2, clockwise, engine);
    pieces.add(arc);
    if (area && !full) {
      pieces.add(ContourPath.Piece.segment(arc.end, center, engine));
      pieces.add(ContourPath.Piece.segment(center, arc.start, engine));
    }
    return new ContourPath().add(pieces);
  }

  /**
   * The outer boundary counterclockwise, the inner one clockwise; a sector with the angles
   * <code>{t1,t2}</code> and <code>t2 &lt; t1</code> is run the other way.
   */
  private static ContourPath annulus(IAST reg, EvalEngine engine) {
    RegionPrimitives.AnnulusSpec spec = RegionPrimitives.parseAnnulus(reg, engine);
    if (spec == null || !spec.center.isList2()) {
      return null;
    }
    IExpr center = ContourPath.toPoint(spec.center, engine);
    IExpr inner = radius(spec.innerRadius, engine);
    IExpr outer = radius(spec.outerRadius, engine);
    if (center.isNIL() || inner == null || outer == null) {
      return null;
    }
    IExpr t1 = F.CNPi;
    IExpr t2 = S.Pi;
    boolean full = true;
    boolean backwards = false;
    if (reg.argSize() == 3) {
      backwards = isBackwards(reg.arg3(), engine);
      IExpr[] range = angles(reg.arg3(), engine);
      if (range == null) {
        return null;
      }
      full = spec.isFull();
      if (!full) {
        t1 = range[0];
        t2 = range[1];
      }
    }
    ContourPath.Piece outerArc =
        ContourPath.Piece.arc(center, outer, outer, t1, t2, false, engine);
    ContourPath.Piece innerArc = ContourPath.Piece.arc(center, inner, inner, t2, t1, true, engine);
    ContourPath path = new ContourPath();
    if (full) {
      List<ContourPath.Piece> first = new ArrayList<ContourPath.Piece>();
      first.add(outerArc);
      List<ContourPath.Piece> second = new ArrayList<ContourPath.Piece>();
      second.add(innerArc);
      path.add(first).add(second);
      return backwards ? path.reverse(engine) : path;
    }
    List<ContourPath.Piece> pieces = new ArrayList<ContourPath.Piece>();
    pieces.add(outerArc);
    pieces.add(ContourPath.Piece.segment(outerArc.end, innerArc.start, engine));
    pieces.add(innerArc);
    pieces.add(ContourPath.Piece.segment(innerArc.end, outerArc.start, engine));
    path.add(pieces);
    return backwards ? path.reverse(engine) : path;
  }

  private static ContourPath rectangle(IAST reg, EvalEngine engine) {
    IAST corners = RegionPrimitives.boxCorners(reg);
    if (corners.isNIL() || !corners.first().isList2() || !corners.second().isList2()) {
      return null;
    }
    IExpr x1 = corners.first().first();
    IExpr y1 = corners.first().second();
    IExpr x2 = corners.second().first();
    IExpr y2 = corners.second().second();
    // symbolic corners are taken as the lower and the upper one, as written
    Complex width = number(F.Subtract(x2, x1), engine);
    Complex height = number(F.Subtract(y2, y1), engine);
    if ((width != null && width.getReal() == 0.0)
        || (height != null && height.getReal() == 0.0)) {
      return null;
    }
    if (width != null && width.getReal() < 0.0) {
      IExpr swap = x1;
      x1 = x2;
      x2 = swap;
    }
    if (height != null && height.getReal() < 0.0) {
      IExpr swap = y1;
      y1 = y2;
      y2 = swap;
    }
    List<IExpr> points = new ArrayList<IExpr>();
    points.add(point(x1, y1, engine));
    points.add(point(x2, y1, engine));
    points.add(point(x2, y2, engine));
    points.add(point(x1, y2, engine));
    return new ContourPath().add(segments(points, true, engine));
  }

  private static ContourPath triangle(IAST reg, EvalEngine engine) {
    IExpr vertices = reg.argSize() == 0
        ? F.List(F.List(F.C0, F.C0), F.List(F.C1, F.C0), F.List(F.C0, F.C1))
        : reg.arg1();
    if (reg.argSize() > 1 || !vertices.isList3()) {
      return null;
    }
    List<ContourPath.Piece> ring = ring(vertices, 1, null, engine);
    return ring == null ? null : new ContourPath().add(ring);
  }

  /** <code>Polygon(points)</code>, a list of rings or <code>outer -&gt; holes</code>. */
  private static ContourPath polygon(IAST reg, EvalEngine engine) {
    if (reg.argSize() != 1) {
      return null;
    }
    final ContourPath path = new ContourPath();
    // the corners of the rings added so far, the outer ring first
    final List<Complex[]> corners = new ArrayList<Complex[]>();
    IExpr data = reg.arg1();
    if (data.isRuleAST()) {
      List<ContourPath.Piece> outer = ring(data.first(), 1, corners, engine);
      if (outer == null || !data.second().isList()) {
        return null;
      }
      path.add(outer);
      IAST holes = (IAST) data.second();
      if (isPointList(holes)) {
        holes = F.List(holes);
      }
      for (int i = 1; i < holes.size(); i++) {
        engine.checkTimeLimit();
        List<ContourPath.Piece> hole = ring(holes.get(i), -1, corners, engine);
        if (hole == null) {
          return null;
        }
        // a hole lies inside the outer ring and apart from the other holes
        Complex[] last = corners.get(i);
        if (!inside(last, corners.get(0))) {
          return null;
        }
        for (int j = 1; j < i; j++) {
          if (!apart(last, corners.get(j))) {
            return null;
          }
        }
        path.add(hole);
      }
      return path;
    }
    if (!data.isList()) {
      return null;
    }
    IAST rings = isPointList(data) ? F.List(data) : (IAST) data;
    for (int i = 1; i < rings.size(); i++) {
      engine.checkTimeLimit();
      List<ContourPath.Piece> ring = ring(rings.get(i), 1, corners, engine);
      if (ring == null) {
        if (rings.argSize() == 1) {
          List<IExpr> vertices = openPoints(rings.arg1(), engine);
          return vertices == null ? null : ContourPath.crossingPolygon(vertices, engine);
        }
        return null;
      }
      // the regions of a list of rings must not overlap or nest
      Complex[] last = corners.get(i - 1);
      for (int j = 0; j < i - 1; j++) {
        if (!apart(last, corners.get(j))) {
          return null;
        }
      }
      path.add(ring);
    }
    return rings.argSize() == 0 ? null : path;
  }

  /** Whether the simple polygon <code>inner</code> lies inside <code>outer</code>. */
  private static boolean inside(Complex[] inner, Complex[] outer) {
    return !edgesMeet(inner, outer) && contains(outer, inner[0]);
  }

  /** Whether the regions of two simple polygons have no point in common. */
  private static boolean apart(Complex[] a, Complex[] b) {
    return !edgesMeet(a, b) && !contains(a, b[0]) && !contains(b, a[0]);
  }

  /** Whether an edge of the polygon <code>a</code> meets an edge of the polygon <code>b</code>. */
  private static boolean edgesMeet(Complex[] a, Complex[] b) {
    for (int i = 0; i < a.length; i++) {
      for (int j = 0; j < b.length; j++) {
        if (intersect(a[i], a[(i + 1) % a.length], b[j], b[(j + 1) % b.length])) {
          return true;
        }
      }
    }
    return false;
  }

  /** Whether the point, which is not on the boundary, lies inside the simple polygon. */
  private static boolean contains(Complex[] polygon, Complex point) {
    final double x = point.getReal();
    final double y = point.getImaginary();
    boolean inside = false;
    for (int i = 0, j = polygon.length - 1; i < polygon.length; j = i++) {
      final double xi = polygon[i].getReal();
      final double yi = polygon[i].getImaginary();
      final double xj = polygon[j].getReal();
      final double yj = polygon[j].getImaginary();
      if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
        inside = !inside;
      }
    }
    return inside;
  }

  /**
   * The boundary of a simple polygon with the given orientation, <code>1</code> for
   * counterclockwise and <code>-1</code> for clockwise.
   *
   * @param corners if not <code>null</code>, the corners of the polygon are added to it
   * @return <code>null</code> if the points don't form a simple polygon
   */
  private static List<ContourPath.Piece> ring(IExpr vertices, int orientation,
      List<Complex[]> corners, EvalEngine engine) {
    List<IExpr> points = openPoints(vertices, engine);
    if (points == null) {
      return null;
    }
    final int n = points.size();
    if (n < 3) {
      return null;
    }
    Complex[] v = new Complex[n];
    for (int i = 0; i < n; i++) {
      v[i] = number(points.get(i), engine);
      if (v[i] == null) {
        return null;
      }
    }
    double area = 0.0;
    for (int i = 0; i < n; i++) {
      Complex p = v[i];
      Complex q = v[(i + 1) % n];
      area += p.getReal() * q.getImaginary() - q.getReal() * p.getImaginary();
      for (int j = i + 2; j < n; j++) {
        if ((j + 1) % n != i && intersect(p, q, v[j], v[(j + 1) % n])) {
          return null;
        }
      }
    }
    if (area == 0.0) {
      return null;
    }
    if (Math.signum(area) != orientation) {
      java.util.Collections.reverse(points);
    }
    if (corners != null) {
      corners.add(v);
    }
    return segments(points, true, engine);
  }

  /** The points of a ring, without a last one which repeats the first one. */
  private static List<IExpr> openPoints(IExpr vertices, EvalEngine engine) {
    List<IExpr> points = points(vertices, engine);
    if (points != null && points.size() > 1
        && points.get(0).equals(points.get(points.size() - 1))) {
      points.remove(points.size() - 1);
    }
    return points;
  }

  /** Whether the closed segments <code>a b</code> and <code>c d</code> meet. */
  private static boolean intersect(Complex a, Complex b, Complex c, Complex d) {
    double d1 = cross(a, b, c);
    double d2 = cross(a, b, d);
    double d3 = cross(c, d, a);
    double d4 = cross(c, d, b);
    if (d1 * d2 < 0.0 && d3 * d4 < 0.0) {
      return true;
    }
    return (d1 == 0.0 && between(a, b, c)) || (d2 == 0.0 && between(a, b, d))
        || (d3 == 0.0 && between(c, d, a)) || (d4 == 0.0 && between(c, d, b));
  }

  private static double cross(Complex a, Complex b, Complex c) {
    return (b.getReal() - a.getReal()) * (c.getImaginary() - a.getImaginary())
        - (b.getImaginary() - a.getImaginary()) * (c.getReal() - a.getReal());
  }

  private static boolean between(Complex a, Complex b, Complex c) {
    return c.getReal() >= Math.min(a.getReal(), b.getReal())
        && c.getReal() <= Math.max(a.getReal(), b.getReal())
        && c.getImaginary() >= Math.min(a.getImaginary(), b.getImaginary())
        && c.getImaginary() <= Math.max(a.getImaginary(), b.getImaginary());
  }

  private static ContourPath regularPolygon(IAST reg, EvalEngine engine) {
    IExpr vertices = RegionMember.regularPolygonVertices(reg, engine);
    if (vertices.isNIL()) {
      return null;
    }
    List<IExpr> points = points(vertices, engine);
    return points == null ? null : new ContourPath().add(segments(points, true, engine));
  }

  /** A polyline, or a list of polylines, run as written. */
  private static ContourPath line(IAST reg, EvalEngine engine) {
    if (reg.argSize() < 1 || !reg.arg1().isList()) {
      return null;
    }
    for (int i = 2; i < reg.size(); i++) {
      if (!reg.get(i).isRuleAST()) {
        return null;
      }
    }
    IAST data = (IAST) reg.arg1();
    IAST lines = isPointList(data) ? F.List(data) : data;
    final ContourPath path = new ContourPath();
    for (int i = 1; i < lines.size(); i++) {
      List<IExpr> points = points(lines.get(i), engine);
      if (points == null) {
        return null;
      }
      List<ContourPath.Piece> pieces = segments(points, false, engine);
      if (pieces.isEmpty()) {
        return null;
      }
      path.add(pieces);
    }
    return lines.argSize() == 0 ? null : path;
  }

  /** A curve <code>ParametricRegion({x(t), y(t)}, {{t, min, max}})</code>. */
  private static ContourPath parametric(IAST reg, EvalEngine engine) {
    IAST functions = ParametricRegion.coordinateFunctions(reg);
    if (reg.argSize() != 2 || functions.isNIL() || functions.argSize() != 2
        || !reg.arg2().isList1()) {
      return null;
    }
    final IExpr u = reg.arg2().first();
    final IExpr condition = ParametricRegion.parameterCondition(reg);
    if (!u.isSymbol() || !condition.isAST(S.Inequality, 6)) {
      return null;
    }
    IAST range = (IAST) condition;
    if (range.arg2() != S.LessEqual || !range.arg3().equals(u) || range.arg4() != S.LessEqual) {
      return null;
    }
    ISymbol t = F.Dummy("t");
    IExpr z = engine.evaluate(F.subst(
        F.Plus(functions.arg1(), F.Times(F.CI, functions.arg2())), u, t));
    ContourPath.Piece curve =
        ContourPath.Piece.curve(z, t, range.arg1(), range.arg5(), engine);
    if (number(curve.start, engine) == null || number(curve.end, engine) == null) {
      return null;
    }
    List<ContourPath.Piece> pieces = new ArrayList<ContourPath.Piece>();
    pieces.add(curve);
    return new ContourPath().add(pieces);
  }

  /** Whether the list is a list of points <code>{x, y}</code>. */
  private static boolean isPointList(IExpr list) {
    return list.isList() && list.argSize() > 0 && ((IAST) list).arg1().isList2()
        && !((IAST) list).arg1().first().isList();
  }

  private static List<IExpr> points(IExpr list, EvalEngine engine) {
    if (!list.isList() || list.argSize() < 2 || list.argSize() > MAX_VERTICES) {
      return null;
    }
    IAST coordinates = (IAST) list;
    List<IExpr> points = new ArrayList<IExpr>(coordinates.argSize());
    for (int i = 1; i < coordinates.size(); i++) {
      IExpr point = ContourPath.toPoint(coordinates.get(i), engine);
      if (point.isNIL()) {
        return null;
      }
      points.add(point);
    }
    return points;
  }

  private static IExpr point(IExpr x, IExpr y, EvalEngine engine) {
    return engine.evaluate(F.Plus(x, F.Times(F.CI, y)));
  }

  /** The segments between consecutive different points. */
  private static List<ContourPath.Piece> segments(List<IExpr> points, boolean closed,
      EvalEngine engine) {
    List<ContourPath.Piece> pieces = new ArrayList<ContourPath.Piece>();
    final int n = points.size();
    for (int i = 0; i < (closed ? n : n - 1); i++) {
      IExpr from = points.get(i);
      IExpr to = points.get((i + 1) % n);
      if (!from.equals(to)) {
        pieces.add(ContourPath.Piece.segment(from, to, engine));
      }
    }
    return pieces;
  }

  private static Complex number(IExpr expr, EvalEngine engine) {
    Complex value = null;
    IExpr n = engine.evalQuiet(F.N(expr));
    if (n.isNumber()) {
      value = n.evalfc();
    }
    return value != null && Double.isFinite(value.getReal())
        && Double.isFinite(value.getImaginary()) ? value : null;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDALL);
    setOptions(newSymbol,
        new IBuiltInSymbol[] {S.Assumptions, S.GenerateConditions, S.Direction, S.PrincipalValue,
            S.WorkingPrecision},
        new IExpr[] {S.$Assumptions, S.Automatic, S.Automatic, S.False, S.Automatic});
  }
}
