package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.data.Entities;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.PolyhedronLayouts;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.interfaces.ITensorAccess;
import org.matheclipse.core.numerics.quickhull.ConvexHull3D;
import org.matheclipse.external.fastutil.ints.IntArrayList;

public class ComputationalGeometryFunctions {
  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.AASTriangle.setEvaluator(new AASTriangle());
      S.ASATriangle.setEvaluator(new ASATriangle());
      S.SASTriangle.setEvaluator(new SASTriangle());
      S.SSSTriangle.setEvaluator(new SSSTriangle());


      S.AngleBisector.setEvaluator(new AngleBisector());
      S.ConvexHull.setEvaluator(new ConvexHull());
      S.ConvexHullMesh.setEvaluator(new ConvexHullMesh());
      S.ConvexHullRegion.setEvaluator(new ConvexHullRegion());
      S.ConvexRegionQ.setEvaluator(new ConvexRegionQ());
      S.RegionBoundary.setEvaluator(new RegionBoundary());
      S.CircularArcThrough.setEvaluator(new CircularArcThrough());
      S.CapsuleShape.setEvaluator(new CapsuleShape());
      S.HalfSpace.setEvaluator(new HalfSpace());
      S.SphericalShell.setEvaluator(new SphericalShell());
      S.StadiumShape.setEvaluator(new StadiumShape());
      S.CollinearPoints.setEvaluator(new CollinearPoints());
      S.CoordinateBoundingBox.setEvaluator(new CoordinateBoundingBox());
      S.CoordinateBoundingBoxArray.setEvaluator(new CoordinateBoundingBoxArray());
      S.CoordinateBounds.setEvaluator(new CoordinateBounds());
      S.CoordinateBoundsArray.setEvaluator(new CoordinateBoundsArray());
      S.CoplanarPoints.setEvaluator(new CoplanarPoints());

      S.GeometricTest.setEvaluator(new GeometricTest());
      S.ConvexPolyhedronQ.setEvaluator(new ConvexPolyhedronQ());
      S.RegionProduct.setEvaluator(new RegionProduct());
      S.Circumsphere.setEvaluator(new Circumsphere());
      S.CircleThrough.setEvaluator(new CircleThrough());
      S.Insphere.setEvaluator(new Insphere());
      S.PolyhedronData.setEvaluator(new PolyhedronData());
      Entities.register(PolyhedronData.POLYHEDRON, S.PolyhedronData);
      S.KnotData.setEvaluator(new org.matheclipse.core.reflection.system.KnotData());
      Entities.register(org.matheclipse.core.reflection.system.KnotData.KNOT, S.KnotData);

      S.VectorGreater.setEvaluator(new VectorGreater());
      S.VectorGreaterEqual.setEvaluator(new VectorGreaterEqual());
      S.VectorLess.setEvaluator(new VectorLess());
      S.VectorLessEqual.setEvaluator(new VectorLessEqual());
    }
  }

  private static class AASTriangle extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr c = ast.arg3();
      IAST angleSum = F.Plus(a, b);
      boolean invalid = invalidAngle(S.AASTriangle, a, engine);
      invalid |= invalidAngle(S.AASTriangle, b, engine);
      invalid |= invalidSide(S.AASTriangle, c, engine);
      if (invalid) {
        return F.NIL;
      }
      if (angleSum.greaterEqualThan(S.Pi).isTrue()) {
        // The sum of angles `1` and `2` should be less than `3`.
        return Errors.printMessage(S.AASTriangle, "asm", F.List(a, b, S.Pi), engine);
      }
      return F.Triangle(//
          F.List(F.CListC0C0, //
              F.List(F.Times(c, F.Csc(a), F.Sin(angleSum)), F.C0), //
              F.List(F.Times(c, F.Cot(a), F.Sin(b)), F.Times(c, F.Sin(b)))) //
      );
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

  }


  private static class ASATriangle extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr c = ast.arg3();
      boolean invalid = invalidAngle(S.ASATriangle, a, engine);
      invalid |= invalidSide(S.ASATriangle, b, engine);
      invalid |= invalidAngle(S.ASATriangle, c, engine);
      if (invalid) {
        return F.NIL;
      }
      IExpr angleSum = engine.evaluate(F.Plus(a, c));
      if (angleSum.greaterEqualThan(S.Pi).isTrue()) {
        // The sum of angles `1` and `2` should be less than `3`.
        return Errors.printMessage(S.ASATriangle, "asm", F.List(a, c, S.Pi), engine);
      }
      // Triangle({{0,0}, {b,0}, {b*Cos(a)*Csc(a+c)*Sin(c), b*Csc(a+c)*Sin(a)*Sin(c)}})
      return F.Triangle(F.list(//
          F.CListC0C0, //
          F.list(b, F.C0), //
          F.list(F.Times(b, F.Cos(a), F.Csc(angleSum), F.Sin(c)), //
              F.Times(b, F.Csc(angleSum), F.Sin(a), F.Sin(c)))));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

  }

  private static class SASTriangle extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr c = ast.arg3();
      // invalid sides or angles leave the triangle unevaluated without a message
      if (a.isList() || b.isList() || c.isList() || isNotPositive(a, engine)
          || isNotPositive(b, engine) || isNotPositive(c, engine)
          || b.greaterEqualThan(S.Pi).isTrue()) {
        return F.NIL;
      }
      IAST plus = F.Plus(F.Sqr(a), F.Sqr(c), F.Times(F.CN2, a, c, F.Cos(b)));
      IExpr sqrtNumerator = F.Power(plus, F.C1D2);
      IExpr sqrtDenominator = F.Power(plus, F.CN1D2);
      // Triangle({{0, 0}, {Sqrt(a^2+c^2-2*a*c*Cos(b)), 0},
      // {(c^2-a*c*Cos(b))/Sqrt(a^2+c^2-2*a*c*Cos(b)),
      // (a*c*Sin(b))/Sqrt(a^2+c^2-2*a*c*Cos(b))}})
      return F.Triangle(F.list(//
          F.CListC0C0, //
          F.list(sqrtNumerator, F.C0), //
          F.list(F.Times(F.Plus(F.Sqr(c), F.Times(F.CN1, a, c, F.Cos(b))), sqrtDenominator), //
              F.Times(a, c, sqrtDenominator, F.Sin(b)))));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

  }

  /**
   * <code>CapsuleShape()</code> and <code>CapsuleShape(r)</code> evaluate to the standard form
   * <code>CapsuleShape({p1, p2}, r)</code>.
   */
  private static class CapsuleShape extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return RegionPrimitives.capsuleShapeStandardForm(ast);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  /**
   * <code>HalfSpace(n)</code> evaluates to <code>HalfSpace(n, 0)</code>, the points <code>x</code>
   * with <code>n.x &lt;= 0</code>.
   */
  private static class HalfSpace extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() == 1 && ast.arg1().isList() && !ast.arg1().isListOfLists()) {
        return F.binaryAST2(S.HalfSpace, ast.arg1(), F.C0);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>SphericalShell()</code>, <code>SphericalShell(r)</code> and
   * <code>SphericalShell({rInner, rOuter})</code> evaluate to the standard form
   * <code>SphericalShell(c, {rInner, rOuter})</code>.
   */
  private static class SphericalShell extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return RegionPrimitives.sphericalShellStandardForm(ast);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }
  }

  /**
   * <code>StadiumShape()</code> and <code>StadiumShape(r)</code> evaluate to the standard form
   * <code>StadiumShape({p1, p2}, r)</code>.
   */
  private static class StadiumShape extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return RegionPrimitives.stadiumShapeStandardForm(ast);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  private static class SSSTriangle extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr b = ast.arg2();
      IExpr c = ast.arg3();
      boolean invalid = invalidSide(S.SSSTriangle, a, engine);
      invalid |= invalidSide(S.SSSTriangle, b, engine);
      invalid |= invalidSide(S.SSSTriangle, c, engine);
      if (isRealNumeric(a) && isRealNumeric(b) && isRealNumeric(c)) {
        // each side has to be shorter than the sum of the other two, the last side is checked
        // first
        invalid |= sideTooLong(c, a, b, engine);
        invalid |= sideTooLong(b, c, a, engine);
        invalid |= sideTooLong(a, b, c, engine);
      }
      if (invalid) {
        return F.NIL;
      }
      return F.Triangle(F.list(//
          F.CListC0C0, //
          F.list(c, F.C0), //
          F.list(//
              F.Times(F.Plus(F.Negate(F.Sqr(a)), F.Sqr(b), F.Sqr(c)),
                  F.Power(F.Times(F.C2, c), F.CN1)),
              F.Times(F.Power(F.Times(F.C2, c), F.CN1), F.Sqrt(F.Times(F.Plus(a, b, F.Negate(c)),
                  F.Plus(a, F.Negate(b), c), F.Plus(F.Negate(a), b, c), F.Plus(a, b, c))))) //
      ));
    }

    /**
     * Print the <code>tri</code> message if the numeric <code>side</code> isn't shorter than the
     * sum of <code>side1</code> and <code>side2</code>.
     *
     * @return <code>true</code> if the side is too long
     */
    private static boolean sideTooLong(IExpr side, IExpr side1, IExpr side2, EvalEngine engine) {
      if (engine.evaluate(F.Less(side, F.Plus(side1, side2))).isTrue()) {
        return false;
      }
      // The triangle side `1` should be less than the sum of sides `2` and `3`.
      Errors.printMessage(S.SSSTriangle, "tri", F.List(side, side1, side2), engine);
      return true;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "tri", F.stringx(
          "The triangle side `1` should be less than the sum of sides `2` and `3`."));
      super.setUp(newSymbol);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

  }

  /** <code>true</code> if <code>expr</code> is a real numeric value, not a list. */
  private static boolean isRealNumeric(IExpr expr) {
    return !expr.isList() && expr.isNumericFunction(true) && expr.isRealResult();
  }

  /** <code>true</code> if <code>expr</code> is numeric but no positive real number. */
  private static boolean isNotPositive(IExpr expr, EvalEngine engine) {
    return expr.isNumericFunction(true) && !engine.evaluate(F.Positive(expr)).isTrue();
  }

  /**
   * Print the <code>nps</code> message of <code>head</code> if <code>side</code> is a list or a
   * numeric value which isn't a positive real number. A symbolic side is valid.
   *
   * @return <code>true</code> if the side is invalid
   */
  private static boolean invalidSide(ISymbol head, IExpr side, EvalEngine engine) {
    if (side.isList() || isNotPositive(side, engine)) {
      // The triangle side `1` should be a positive number.
      Errors.printMessage(head, "nps", F.List(side), engine);
      return true;
    }
    return false;
  }

  /**
   * Print the <code>npa</code> message of <code>head</code> if <code>angle</code> is a list or a
   * numeric value which isn't a positive real number. An angle of <code>Pi</code> or more is
   * reported by the check of the angle sum. A symbolic angle is valid.
   *
   * @return <code>true</code> if the angle is invalid
   */
  private static boolean invalidAngle(ISymbol head, IExpr angle, EvalEngine engine) {
    if (angle.isList() || isNotPositive(angle, engine)) {
      // The angle `1` should be a positive number less than `2`.
      Errors.printMessage(head, "npa", F.List(angle, S.Pi), engine);
      return true;
    }
    return false;
  }

  /**
   * Twice the signed area of the triangle <code>(p1, p2, p3)</code>: the three points are a
   * counter-clockwise turn if the result is positive, a clockwise turn if it's negative and
   * co-linear if it's zero.
   *
   * @return <code>Det2D[p2 - p1, p3 - p1]</code>
   */
  // CPD-OFF short difference components, a helper would read worse
  private static IExpr counterClockwise(IAST p1, IAST p2, IAST p3) {
    IExpr ux = F.eval(p2.arg1().subtract(p1.arg1()));
    IExpr uy = F.eval(p2.arg2().subtract(p1.arg2()));
    IExpr vx = F.eval(p3.arg1().subtract(p1.arg1()));
    IExpr vy = F.eval(p3.arg2().subtract(p1.arg2()));
    return F.eval(ux.times(vy).subtract(uy.times(vx)));
    // CPD-ON
  }

  /** The squared euclidean distance between two 2D points. */
  /** The cross product <code>p x q</code> of two vectors in the plane. */
  private static IExpr cross(IExpr p, IExpr q) {
    return F.Subtract(F.Times(p.first(), q.second()), F.Times(p.second(), q.first()));
  }

  /** The cross product <code>(b - a) x (c - b)</code> of two successive edges in the plane. */
  private static IExpr turn(IExpr a, IExpr b, IExpr c) {
    return F.Subtract(
        F.Times(F.Subtract(b.first(), a.first()), F.Subtract(c.second(), b.second())),
        F.Times(F.Subtract(b.second(), a.second()), F.Subtract(c.first(), b.first())));
  }

  /** The value of {@link #sign(IExpr, EvalEngine)} for a sign which can't be decided. */
  private static final int UNDECIDED_SIGN = 2;

  /**
   * The sign of a numeric expression.
   *
   * @return <code>1</code>, <code>-1</code>, <code>0</code> or {@link #UNDECIDED_SIGN}
   */
  private static int sign(IExpr expr, EvalEngine engine) {
    IExpr sign = engine.evaluate(F.Sign(expr));
    if (sign.isOne()) {
      return 1;
    }
    if (sign.isMinusOne()) {
      return -1;
    }
    return sign.isZero() ? 0 : UNDECIDED_SIGN;
  }

  private static IExpr squaredDistance(IAST p1, IAST p2) {
    IExpr dx = F.eval(p2.arg1().subtract(p1.arg1()));
    IExpr dy = F.eval(p2.arg2().subtract(p1.arg2()));
    return F.eval(dx.times(dx).plus(dy.times(dy)));
  }

  /** The scalar product of the vectors <code>p2 - p1</code> and <code>p3 - p1</code>. */
  // CPD-OFF short difference components, a helper would read worse
  private static IExpr scalarProduct(IAST p1, IAST p2, IAST p3) {
    IExpr ux = F.eval(p2.arg1().subtract(p1.arg1()));
    IExpr uy = F.eval(p2.arg2().subtract(p1.arg2()));
    IExpr vx = F.eval(p3.arg1().subtract(p1.arg1()));
    IExpr vy = F.eval(p3.arg2().subtract(p1.arg2()));
    return F.eval(ux.times(vx).plus(uy.times(vy)));
    // CPD-ON
  }

  /**
   * The center of the circle through the given 2D points: the midpoint if the points define a
   * diameter, otherwise the circumcenter of the first three points which aren't on one line.
   *
   * @param listOfPoints a list of 2D points
   * @return {@link F#NIL} if the points don't define a circle
   */
  private static IAST circleCenter(IAST listOfPoints, EvalEngine engine) {
    IntArrayList candidates = distinctPointIndices(listOfPoints);
    if (candidates.size() < 2) {
      return F.NIL;
    }
    IAST p1 = (IAST) listOfPoints.get(candidates.getInt(0));
    IAST p2 = (IAST) listOfPoints.get(candidates.getInt(1));
    if (candidates.size() == 2) {
      // the two points define the diameter of the circle
      return F.list(F.eval(F.C1D2.times(p1.arg1().plus(p2.arg1()))), //
          F.eval(F.C1D2.times(p1.arg2().plus(p2.arg2()))));
    }
    for (int i = 2; i < candidates.size(); i++) {
      IAST p3 = (IAST) listOfPoints.get(candidates.getInt(i));
      if (!isPossibleZero(counterClockwise(p1, p2, p3), engine)) {
        return circumcenter(p1, p2, p3);
      }
    }
    // all points are on one line
    return F.NIL;
  }

  /** The center of the circle through the three 2D points <code>p1, p2, p3</code>. */
  private static IAST circumcenter(IAST p1, IAST p2, IAST p3) {
    IExpr x1 = p1.arg1();
    IExpr y1 = p1.arg2();
    IExpr x2 = p2.arg1();
    IExpr y2 = p2.arg2();
    IExpr x3 = p3.arg1();
    IExpr y3 = p3.arg2();
    // the squared distances of the points from the origin
    IExpr n1 = x1.times(x1).plus(y1.times(y1));
    IExpr n2 = x2.times(x2).plus(y2.times(y2));
    IExpr n3 = x3.times(x3).plus(y3.times(y3));
    // expand the coordinates, so that they cancel out if the center is a simple point
    IExpr d = F.eval(F.Expand(F.C2.times(counterClockwise(p1, p2, p3))));
    IExpr cx = F.eval(F.Expand(
        n1.times(y2.subtract(y3)).plus(n2.times(y3.subtract(y1))).plus(n3.times(y1.subtract(y2)))));
    IExpr cy = F.eval(F.Expand(
        n1.times(x3.subtract(x2)).plus(n2.times(x1.subtract(x3))).plus(n3.times(x2.subtract(x1)))));
    return F.list(F.eval(cx.divide(d)), F.eval(cy.divide(d)));
  }

  /** Test if <code>expr</code> is zero, also if that requires a symbolic simplification. */
  private static boolean isPossibleZero(IExpr expr, EvalEngine engine) {
    if (expr.isZero()) {
      return true;
    }
    if (expr.isNumber()) {
      return false;
    }
    return S.PossibleZeroQ.of(engine, expr).isTrue();
  }

  /**
   * Test if all elements of <code>listOfPoints</code> are points with the same number of
   * coordinates, which must be <code>2</code> or <code>3</code>.
   *
   * @param listOfPoints a list of points
   */
  private static boolean isPointList(IAST listOfPoints) {
    int dimension = -1;
    for (int i = 1; i < listOfPoints.size(); i++) {
      IExpr point = listOfPoints.get(i);
      if (!point.isList2() && !point.isList3()) {
        return false;
      }
      if (i == 1) {
        dimension = ((IAST) point).argSize();
      } else if (((IAST) point).argSize() != dimension) {
        return false;
      }
    }
    return true;
  }

  /**
   * Test if the points of <code>listOfPoints</code> starting at index <code>from</code> all have
   * <code>dimension</code> coordinates.
   *
   * @param listOfPoints a list of points
   * @param from the first index to check
   * @param dimension <code>2</code> or <code>3</code>
   */
  private static boolean allPointsOfLength(IAST listOfPoints, int from, int dimension) {
    for (int i = from; i < listOfPoints.size(); i++) {
      IExpr point = listOfPoints.get(i);
      if (dimension == 2 ? !point.isList2() : !point.isList3()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Return the index of the first point of <code>listOfPoints</code> which is different from the
   * first point, or <code>-1</code> if all points are identical.
   *
   * @param listOfPoints a list of at least two points
   */
  private static int firstPointDifferentFrom(IAST listOfPoints) {
    IExpr p1 = listOfPoints.arg1();
    for (int i = 2; i < listOfPoints.size(); i++) {
      if (!listOfPoints.get(i).equals(p1)) {
        return i;
      }
    }
    return -1;
  }

  /**
   * Test if the three dimensional points <code>p1, p2, p3</code> are on one line, because the cross
   * product of the vectors <code>p2-p1</code> and <code>p3-p1</code> is the zero vector.
   */
  private static boolean isCollinear3D(IAST p1, IAST p2, IAST p3) {
    IExpr[] cross = crossProduct(difference(p2, p1), difference(p3, p1));
    return cross[0].isZero() && cross[1].isZero() && cross[2].isZero();
  }

  /** Test if every coordinate of every point is a real number. */
  private static boolean isRealPointList(IAST listOfPoints) {
    for (int i = 1; i < listOfPoints.size(); i++) {
      IAST point = (IAST) listOfPoints.get(i);
      for (int j = 1; j < point.size(); j++) {
        if (!point.get(j).isReal()) {
          return false;
        }
      }
    }
    return true;
  }

  /** Test if every coordinate of every point is an exact number. */
  private static boolean isExactPointList(IAST listOfPoints) {
    for (int i = 1; i < listOfPoints.size(); i++) {
      IAST point = (IAST) listOfPoints.get(i);
      for (int j = 1; j < point.size(); j++) {
        if (!point.get(j).isExactNumber()) {
          return false;
        }
      }
    }
    return true;
  }

  /** The indices of the points which occur for the first time in <code>listOfPoints</code>. */
  private static IntArrayList distinctPointIndices(IAST listOfPoints) {
    Map<IExpr, Integer> distinct = new LinkedHashMap<IExpr, Integer>();
    for (int i = 1; i < listOfPoints.size(); i++) {
      distinct.putIfAbsent(listOfPoints.get(i), i);
    }
    return new IntArrayList(distinct.values());
  }

  /**
   * The indices of the convex hull of a list of one dimensional points.
   *
   * @return the indices of the minimum and the maximum point or <code>null</code> if all points are
   *         equal
   */
  private static int[] hullIndices1D(IAST listOfPoints) {
    IntArrayList candidates = distinctPointIndices(listOfPoints);
    if (candidates.size() < 2) {
      return null;
    }
    int minimum = candidates.getInt(0);
    int maximum = candidates.getInt(0);
    for (int i = 1; i < candidates.size(); i++) {
      int index = candidates.getInt(i);
      IExpr coordinate = ((IAST) listOfPoints.get(index)).arg1();
      if (coordinate.compareTo(((IAST) listOfPoints.get(minimum)).arg1()) < 0) {
        minimum = index;
      }
      if (coordinate.compareTo(((IAST) listOfPoints.get(maximum)).arg1()) > 0) {
        maximum = index;
      }
    }
    return new int[] {minimum, maximum};
  }

  /**
   * The convex hull of a list of two dimensional points with a Graham scan.
   *
   * @param listOfPoints a list of 2D points
   * @param allPoints if <code>true</code> the points which lie on a hull edge are part of the
   *        result, if <code>false</code> only the corners of the hull are returned
   * @return the 1-based indices of the hull points in counter-clockwise order, or <code>null</code>
   *         if the points aren't affinely independent (less than three distinct points or all
   *         points co-linear)
   */
  public static int[] hullIndices2D(IAST listOfPoints, boolean allPoints) {
    if (!isRealPointList(listOfPoints)) {
      return null;
    }
    IntArrayList candidates = distinctPointIndices(listOfPoints);
    if (candidates.size() < 3) {
      return null;
    }
    // the point with minimal y coordinate (minimal x coordinate breaks a tie) is a hull point and
    // every other point is seen from it under an angle in the range [0, Pi)
    int pivotIndex = candidates.getInt(0);
    IAST pivot = (IAST) listOfPoints.get(pivotIndex);
    for (int i = 1; i < candidates.size(); i++) {
      IAST point = (IAST) listOfPoints.get(candidates.getInt(i));
      int cmp = point.arg2().compareTo(pivot.arg2());
      if (cmp < 0 || (cmp == 0 && point.arg1().compareTo(pivot.arg1()) < 0)) {
        pivotIndex = candidates.getInt(i);
        pivot = point;
      }
    }

    final IAST pivotPoint = pivot;
    List<Integer> sorted = new ArrayList<Integer>(candidates.size());
    for (int i = 0; i < candidates.size(); i++) {
      if (candidates.getInt(i) != pivotIndex) {
        sorted.add(candidates.getInt(i));
      }
    }
    // sort by the polar angle around the pivot, the nearer point wins a tie
    Collections.sort(sorted, new Comparator<Integer>() {
      @Override
      public int compare(Integer index1, Integer index2) {
        IAST point1 = (IAST) listOfPoints.get(index1);
        IAST point2 = (IAST) listOfPoints.get(index2);
        IExpr ccw = counterClockwise(pivotPoint, point1, point2);
        if (ccw.isPositive()) {
          return -1;
        }
        if (ccw.isNegative()) {
          return 1;
        }
        return squaredDistance(pivotPoint, point1).compareTo(squaredDistance(pivotPoint, point2));
      }
    });

    IntArrayList stack = new IntArrayList(sorted.size() + 1);
    stack.add(pivotIndex);
    for (int i = 0; i < sorted.size(); i++) {
      int index = sorted.get(i);
      IAST point = (IAST) listOfPoints.get(index);
      while (stack.size() >= 2) {
        IAST last = (IAST) listOfPoints.get(stack.getInt(stack.size() - 1));
        IAST beforeLast = (IAST) listOfPoints.get(stack.getInt(stack.size() - 2));
        if (counterClockwise(beforeLast, last, point).isPositive()) {
          break;
        }
        stack.removeInt(stack.size() - 1);
      }
      stack.add(index);
    }
    if (stack.size() < 3) {
      // all points are co-linear - there's no two dimensional hull
      return null;
    }
    if (allPoints) {
      stack = insertEdgePoints(listOfPoints, stack, candidates);
    }
    return stack.toIntArray();
  }

  /**
   * Insert the points which lie on a hull edge between the corners of the hull, ordered along the
   * boundary.
   */
  private static IntArrayList insertEdgePoints(IAST listOfPoints, IntArrayList hull,
      IntArrayList candidates) {
    IntArrayList result = new IntArrayList(candidates.size());
    for (int i = 0; i < hull.size(); i++) {
      int fromIndex = hull.getInt(i);
      int toIndex = hull.getInt(i + 1 == hull.size() ? 0 : i + 1);
      IAST from = (IAST) listOfPoints.get(fromIndex);
      IAST to = (IAST) listOfPoints.get(toIndex);
      result.add(fromIndex);

      List<Integer> onEdge = new ArrayList<Integer>();
      IExpr edgeLength = squaredDistance(from, to);
      for (int j = 0; j < candidates.size(); j++) {
        int index = candidates.getInt(j);
        if (hull.contains(index)) {
          continue;
        }
        IAST point = (IAST) listOfPoints.get(index);
        if (!counterClockwise(from, to, point).isZero()) {
          continue;
        }
        IExpr position = scalarProduct(from, to, point);
        if (position.isPositive() && position.compareTo(edgeLength) < 0) {
          onEdge.add(index);
        }
      }
      if (!onEdge.isEmpty()) {
        final IAST edgeStart = from;
        Collections.sort(onEdge, new Comparator<Integer>() {
          @Override
          public int compare(Integer index1, Integer index2) {
            return squaredDistance(edgeStart, (IAST) listOfPoints.get(index1))
                .compareTo(squaredDistance(edgeStart, (IAST) listOfPoints.get(index2)));
          }
        });
        result.addAll(onEdge);
      }
    }
    return result;
  }

  /**
   * Build the <code>BoundaryMeshRegion</code> of a convex hull.
   *
   * <p>
   * The hull vertices are listed in the order in which they appear in the input, the boundary cells
   * index into that list. If any input coordinate is inexact all coordinates are converted to
   * machine precision numbers, otherwise the exact coordinates are kept and the region carries
   * <code>WorkingPrecision -&gt; Infinity</code>.
   *
   * @param listOfPoints the original input points
   * @param vertexIndices the 1-based indices of the hull vertices, in ascending order
   * @param cells the boundary cells, indexing into <code>vertexIndices</code>
   */
  private static IExpr boundaryMeshRegion(IAST listOfPoints, int[] vertexIndices, IAST cells,
      EvalEngine engine) {
    IASTAppendable coordinates = F.ListAlloc(vertexIndices.length);
    for (int i = 0; i < vertexIndices.length; i++) {
      coordinates.append(listOfPoints.get(vertexIndices[i]));
    }
    boolean exact = isExactPointList(listOfPoints);
    IExpr vertices = exact ? coordinates : engine.evaluate(F.N(coordinates));

    IASTAppendable result = F.ast(S.BoundaryMeshRegion, 4);
    result.append(vertices);
    result.append(cells);
    result.append(F.Rule(S.Method, F.list(F.Rule(F.stringx("SeparateBoundaries"), S.False))));
    if (exact) {
      result.append(F.Rule(S.WorkingPrecision, F.CInfinity));
    }
    return result;
  }

  /**
   * Map the 1-based indices of the input points to the 1-based positions of the hull vertices.
   *
   * @param vertexIndices the hull vertex indices in ascending order
   * @param numberOfPoints the number of input points
   */
  private static int[] positionsOfVertices(int[] vertexIndices, int numberOfPoints) {
    int[] positions = new int[numberOfPoints + 1];
    for (int i = 0; i < vertexIndices.length; i++) {
      positions[vertexIndices[i]] = i + 1;
    }
    return positions;
  }

  /** The convex hull of a list of one dimensional points as a <code>BoundaryMeshRegion</code>. */
  private static @AllowNIL IExpr convexHullMesh1D(IAST listOfPoints, EvalEngine engine) {
    int[] hull = hullIndices1D(listOfPoints);
    if (hull == null) {
      return F.NIL;
    }
    int[] vertexIndices = hull.clone();
    Arrays.sort(vertexIndices);
    int[] positions = positionsOfVertices(vertexIndices, listOfPoints.argSize());
    IAST cells = F.list(F.Point(F.list(F.list(F.ZZ(positions[hull[0]])), //
        F.list(F.ZZ(positions[hull[1]])))));
    return boundaryMeshRegion(listOfPoints, vertexIndices, cells, engine);
  }

  /**
   * The convex hull of a list of two dimensional points as a <code>BoundaryMeshRegion</code> with
   * <code>Line</code> boundary cells. The boundary walk starts at the first hull vertex and runs
   * counter-clockwise.
   */
  private static @AllowNIL IExpr convexHullMesh2D(IAST listOfPoints, EvalEngine engine) {
    int[] cycle = hullIndices2D(listOfPoints, false);
    if (cycle == null) {
      return F.NIL;
    }
    int[] vertexIndices = cycle.clone();
    Arrays.sort(vertexIndices);
    int[] positions = positionsOfVertices(vertexIndices, listOfPoints.argSize());

    // rotate the counter-clockwise walk so that it starts at the first hull vertex
    int start = 0;
    for (int i = 0; i < cycle.length; i++) {
      if (positions[cycle[i]] == 1) {
        start = i;
        break;
      }
    }
    IASTAppendable edges = F.ListAlloc(cycle.length);
    for (int i = 0; i < cycle.length; i++) {
      int from = positions[cycle[(start + i) % cycle.length]];
      int to = positions[cycle[(start + i + 1) % cycle.length]];
      edges.append(F.list(F.ZZ(from), F.ZZ(to)));
    }
    return boundaryMeshRegion(listOfPoints, vertexIndices, F.list(F.Line(edges)), engine);
  }

  /**
   * The faces of a three dimensional hull, renumbered to the positions of the hull vertices and
   * brought into a canonical order: every face keeps its counter-clockwise orientation but starts
   * at its smallest vertex, and the faces are sorted by their vertex indices.
   *
   * @param hullFaces the zero based faces as returned by {@link ConvexHull3D#getFaces()}
   * @param vertexIndices the 1-based input index of every hull vertex
   * @param positions maps an input index to the position of that vertex in the result
   */
  private static IAST canonicalFaces(int[][] hullFaces, int[] vertexIndices, int[] positions) {
    int[][] faces = new int[hullFaces.length][];
    for (int i = 0; i < hullFaces.length; i++) {
      int[] hullFace = hullFaces[i];
      int[] face = new int[hullFace.length];
      int minimum = 0;
      for (int j = 0; j < hullFace.length; j++) {
        face[j] = positions[vertexIndices[hullFace[j]]];
        if (face[j] < face[minimum]) {
          minimum = j;
        }
      }
      // rotate the face so that it starts at its smallest vertex
      int[] rotated = new int[face.length];
      for (int j = 0; j < face.length; j++) {
        rotated[j] = face[(minimum + j) % face.length];
      }
      faces[i] = rotated;
    }
    Arrays.sort(faces, new Comparator<int[]>() {
      @Override
      public int compare(int[] face1, int[] face2) {
        for (int i = 0; i < face1.length && i < face2.length; i++) {
          if (face1[i] != face2[i]) {
            return face1[i] < face2[i] ? -1 : 1;
          }
        }
        return face1.length - face2.length;
      }
    });
    IASTAppendable result = F.ListAlloc(faces.length);
    for (int i = 0; i < faces.length; i++) {
      IASTAppendable face = F.ListAlloc(faces[i].length);
      for (int j = 0; j < faces[i].length; j++) {
        face.append(F.ZZ(faces[i][j]));
      }
      result.append(face);
    }
    return result;
  }

  /**
   * Convert the zero-based point indices of a hull into one-based indices.
   *
   * @param hullVertices zero-based point indices
   * @return a new array with every index incremented by one
   */
  private static int[] oneBasedIndices(int[] hullVertices) {
    int[] vertexIndices = new int[hullVertices.length];
    for (int i = 0; i < hullVertices.length; i++) {
      vertexIndices[i] = hullVertices[i] + 1;
    }
    return vertexIndices;
  }

  /**
   * The convex hull of a list of three dimensional points as a <code>BoundaryMeshRegion</code> with
   * <code>Polygon</code> boundary cells.
   *
   * <p>
   * Co-planar facets are merged by the QuickHull algorithm, so a cube results in six quadrilaterals
   * and not in twelve triangles. Every face is listed counter-clockwise seen from outside the hull
   * and starts at its smallest vertex; the faces are sorted by their vertex indices.
   */
  private static @AllowNIL IExpr convexHullMesh3D(IAST listOfPoints, EvalEngine engine) {
    ConvexHull3D hull = new ConvexHull3D();
    hull.build(listOfPoints);
    int[] hullVertices = hull.getVertexPointIndices();
    int[][] hullFaces = hull.getFaces();
    if (hullVertices.length < 4 || hullFaces.length < 4) {
      return F.NIL;
    }
    int[] vertexIndices = oneBasedIndices(hullVertices);
    int[] sortedVertexIndices = vertexIndices.clone();
    Arrays.sort(sortedVertexIndices);
    int[] positions = positionsOfVertices(sortedVertexIndices, listOfPoints.argSize());

    IAST polygons = canonicalFaces(hullFaces, vertexIndices, positions);
    return boundaryMeshRegion(listOfPoints, sortedVertexIndices, F.list(F.Polygon(polygons)),
        engine);
  }

  /**
   * The two lexicographically extreme points of a set of co-linear points.
   *
   * @return the indices of the smallest and the largest point
   */
  private static int[] extremeIndices(IAST listOfPoints, IntArrayList candidates) {
    int minimum = candidates.getInt(0);
    int maximum = candidates.getInt(0);
    for (int i = 1; i < candidates.size(); i++) {
      int index = candidates.getInt(i);
      if (comparePoints((IAST) listOfPoints.get(index), (IAST) listOfPoints.get(minimum)) < 0) {
        minimum = index;
      }
      if (comparePoints((IAST) listOfPoints.get(index), (IAST) listOfPoints.get(maximum)) > 0) {
        maximum = index;
      }
    }
    return new int[] {minimum, maximum};
  }

  /** Compare two points coordinate by coordinate. */
  private static int comparePoints(IAST point1, IAST point2) {
    for (int i = 1; i < point1.size() && i < point2.size(); i++) {
      int cmp = point1.get(i).compareTo(point2.get(i));
      if (cmp != 0) {
        return cmp;
      }
    }
    return 0;
  }

  /**
   * Project co-planar three dimensional points into the plane they span.
   *
   * @return a list of 2D points in the same order as the input, or {@link F#NIL} if the points
   *         aren't co-planar or span less than a plane
   */
  private static IAST projectToPlane(IAST listOfPoints, IntArrayList candidates) {
    if (candidates.size() < 3) {
      return F.NIL;
    }
    IAST origin = (IAST) listOfPoints.get(candidates.getInt(0));
    IExpr[] u = null;
    IExpr[] w = null;
    for (int i = 1; i < candidates.size(); i++) {
      IExpr[] direction = difference((IAST) listOfPoints.get(candidates.getInt(i)), origin);
      if (u == null) {
        u = direction;
        continue;
      }
      IExpr[] cross = crossProduct(u, direction);
      if (!(cross[0].isZero() && cross[1].isZero() && cross[2].isZero())) {
        w = direction;
        break;
      }
    }
    if (u == null || w == null) {
      return F.NIL;
    }
    // Gram-Schmidt: the second basis vector is orthogonal to the first one
    IExpr uu = F.eval(dotProduct(u, u));
    IExpr wu = F.eval(dotProduct(w, u));
    IExpr[] e2 = new IExpr[3];
    for (int i = 0; i < 3; i++) {
      e2[i] = F.eval(w[i].subtract(F.Divide(wu, uu).times(u[i])));
    }
    IASTAppendable result = F.ListAlloc(listOfPoints.argSize());
    for (int i = 1; i < listOfPoints.size(); i++) {
      IExpr[] direction = difference((IAST) listOfPoints.get(i), origin);
      result.append(F.list(F.eval(dotProduct(direction, u)), F.eval(dotProduct(direction, e2))));
    }
    return result;
  }

  /** <code>p - q</code> evaluated per coordinate; {@link F#NIL} for different dimensions. */
  private static IAST difference(IAST p, IAST q, EvalEngine engine) {
    if (p.argSize() != q.argSize()) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(p.argSize());
    for (int i = 1; i < p.size(); i++) {
      result.append(engine.evaluate(F.Subtract(p.get(i), q.get(i))));
    }
    return result;
  }

  /** The evaluated dot product; {@link F#NIL} for a missing vector or different dimensions. */
  private static @AllowNIL IExpr dot(IAST u, IAST v, EvalEngine engine) {
    if (u.isNIL() || v.isNIL() || u.argSize() != v.argSize()) {
      return F.NIL;
    }
    IASTAppendable sum = F.ast(S.Plus, u.argSize());
    for (int i = 1; i < u.size(); i++) {
      sum.append(F.Times(u.get(i), v.get(i)));
    }
    return engine.evaluate(sum);
  }

  private static IExpr[] difference(IAST point, IAST origin) {
    return new IExpr[] {F.eval(point.arg1().subtract(origin.arg1())), //
        F.eval(point.arg2().subtract(origin.arg2())), //
        F.eval(point.arg3().subtract(origin.arg3()))};
  }

  private static IExpr[] crossProduct(IExpr[] u, IExpr[] v) {
    return new IExpr[] {F.eval(u[1].times(v[2]).subtract(u[2].times(v[1]))), //
        F.eval(u[2].times(v[0]).subtract(u[0].times(v[2]))), //
        F.eval(u[0].times(v[1]).subtract(u[1].times(v[0])))};
  }

  private static IExpr dotProduct(IExpr[] u, IExpr[] v) {
    return u[0].times(v[0]).plus(u[1].times(v[1])).plus(u[2].times(v[2]));
  }

  /** The points of a list selected by their 1-based indices. */
  private static IAST selectPoints(IAST listOfPoints, int[] indices) {
    IASTAppendable result = F.ListAlloc(indices.length);
    for (int i = 0; i < indices.length; i++) {
      result.append(listOfPoints.get(indices[i]));
    }
    return result;
  }

  /**
   * The convex hull as <code>Polygon({p1,...}, {1,...,n})</code>: the hull corners ordered along
   * the counter-clockwise boundary walk, which starts at the corner that appears first in the
   * input.
   */
  private static IExpr hullPolygon(IAST listOfPoints, int[] cycle) {
    int start = 0;
    for (int i = 1; i < cycle.length; i++) {
      if (cycle[i] < cycle[start]) {
        start = i;
      }
    }
    int[] walk = new int[cycle.length];
    IASTAppendable indices = F.ListAlloc(cycle.length);
    for (int i = 0; i < cycle.length; i++) {
      walk[i] = cycle[(start + i) % cycle.length];
      indices.append(F.ZZ(i + 1));
    }
    return F.binaryAST2(S.Polygon, selectPoints(listOfPoints, walk), indices);
  }

  /**
   * The convex hull of a list of points as a geometric region. In contrast to
   * <code>ConvexHullMesh</code> this also handles the degenerate cases where the hull isn't full
   * dimensional.
   */
  /**
   * A region which is convex by construction and therefore already its own convex hull. Only the
   * smooth bodies are listed here - a polytope is rebuilt from its corner points instead, so that
   * redundant vertices are dropped and the result is a canonical <code>Polygon</code> or
   * <code>Polyhedron</code>.
   */
  private static boolean isConvexRegion(IAST reg) {
    int headID = reg.headID();
    switch (headID) {
      case ID.Ball:
      case ID.Ellipsoid:
        return true;
      case ID.Disk:
        // a full disk or ellipse is convex, a sector of it is not
        return reg.argSize() <= 2;
      case ID.HalfSpace:
      case ID.HalfPlane:
      case ID.InfinitePlane:
      case ID.FullRegion:
        return true;
      default:
        return false;
    }
  }

  /**
   * The corner points of a polytope, which the convex hull is then computed from.
   *
   * @return {@link F#NIL} if the corner points of <code>reg</code> are not available
   */
  private static IAST regionVertices(IAST reg) {
    int headID = reg.headID();
    switch (headID) {
      case ID.Point:
      case ID.Line:
      case ID.Polygon:
        if (reg.argSize() == 1 && reg.arg1().isListOfLists()) {
          return (IAST) reg.arg1();
        }
        if (reg.isAST(S.Point, 2) && reg.arg1().isList()) {
          // a single point
          return F.list(reg.arg1());
        }
        return F.NIL;
      case ID.Triangle:
        if (reg.argSize() == 0) {
          return F.list(F.CListC0C0, F.List(F.C1, F.C0), F.List(F.C0, F.C1));
        }
        return reg.argSize() == 1 && reg.arg1().isListOfLists() ? (IAST) reg.arg1() : F.NIL;
      case ID.Simplex:
        return RegionPrimitives.verticesOfSimplex(reg);
      case ID.Rectangle:
      case ID.Cuboid:
        return boxVertices(reg);
      case ID.Parallelogram:
      case ID.Parallelepiped:
        return parallelepipedVertices(reg);
      case ID.Polyhedron:
        return reg.argSize() == 2 && reg.arg1().isListOfLists() ? (IAST) reg.arg1() : F.NIL;
      default:
        return F.NIL;
    }
  }

  /** The <code>2^n</code> corners of an axis aligned box. */
  private static IAST boxVertices(IAST reg) {
    IAST corners = RegionPrimitives.boxCorners(reg);
    if (corners.isNIL()) {
      return F.NIL;
    }
    IAST lower = (IAST) corners.arg1();
    IAST upper = (IAST) corners.arg2();
    int n = lower.argSize();
    if (n > 20) {
      // 2^n corners - refuse to build a list which cannot be handled anyway
      return F.NIL;
    }
    int count = 1 << n;
    IASTAppendable vertices = F.ListAlloc(count);
    for (int mask = 0; mask < count; mask++) {
      IASTAppendable corner = F.ListAlloc(n);
      for (int i = 1; i <= n; i++) {
        corner.append(((mask >> (i - 1)) & 1) == 0 ? lower.get(i) : upper.get(i));
      }
      vertices.append(corner);
    }
    return vertices;
  }

  /** The <code>2^n</code> corners of a parallelepiped: the base plus every subset sum. */
  private static IAST parallelepipedVertices(IAST reg) {
    RegionPrimitives.ParallelogramSpec spec = RegionPrimitives.parseParallelepiped(reg);
    if (spec == null) {
      return F.NIL;
    }
    IExpr base = spec.base;
    IAST vectors = spec.vectors;
    int n = vectors.argSize();
    if (n < 1 || n > 20) {
      return F.NIL;
    }
    EvalEngine engine = EvalEngine.get();
    int count = 1 << n;
    IASTAppendable vertices = F.ListAlloc(count);
    for (int mask = 0; mask < count; mask++) {
      IASTAppendable sum = F.PlusAlloc(n + 1);
      sum.append(base);
      for (int i = 1; i <= n; i++) {
        if (((mask >> (i - 1)) & 1) != 0) {
          sum.append(vectors.get(i));
        }
      }
      IExpr corner = engine.evaluate(sum);
      if (!corner.isList()) {
        return F.NIL;
      }
      vertices.append(corner);
    }
    return vertices;
  }

  private static class ConvexHullRegion extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      // Unwrap Region display wrapper if present
      if (arg1.isAST(S.Region, 2)) {
        arg1 = arg1.first();
      }
      if (MeshFunctions.isMeshRegion(arg1)) {
        arg1 = MeshFunctions.meshCoordinates((IAST) arg1);
      }
      if (!arg1.isListOfLists() && arg1.isAST()) {
        // ConvexHullRegion(region): a convex region is its own hull, a polytope is the hull of its
        // corner points
        IAST reg = (IAST) arg1;
        if (isConvexRegion(reg)) {
          return reg;
        }
        IAST vertices = regionVertices(reg);
        if (vertices.isNIL()) {
          return F.NIL;
        }
        arg1 = vertices;
      }
      if (!arg1.isListOfLists()) {
        return F.NIL;
      }
      IAST listOfPoints = (IAST) arg1;
      IntArrayList dimensions = LinearAlgebraUtil.dimensions(listOfPoints);
      if (dimensions.size() != 2) {
        return F.NIL;
      }
      if (!isRealPointList(listOfPoints)) {
        return F.NIL;
      }
      IntArrayList candidates = distinctPointIndices(listOfPoints);
      if (candidates.size() == 1) {
        return F.Point((IAST) listOfPoints.get(candidates.getInt(0)));
      }
      switch (dimensions.getInt(1)) {
        case 1: {
          // the hull of a set of points on a line is the segment between the two extremes
          int[] extremes = extremeIndices(listOfPoints, candidates);
          return F.Line(selectPoints(listOfPoints, extremes));
        }
        case 2: {
          int[] hull = hullIndices2D(listOfPoints, false);
          if (hull == null) {
            // all points are co-linear
            return F.Line(selectPoints(listOfPoints, extremeIndices(listOfPoints, candidates)));
          }
          return hullPolygon(listOfPoints, hull);
        }
        case 3: {
          try {
            return polyhedron(listOfPoints, engine);
          } catch (IllegalArgumentException iae) {
            // the points are co-planar or co-linear
          }
          IAST projected = projectToPlane(listOfPoints, candidates);
          if (projected.isNIL()) {
            return F.Line(selectPoints(listOfPoints, extremeIndices(listOfPoints, candidates)));
          }
          int[] hull = hullIndices2D(projected, false);
          if (hull == null) {
            return F.Line(selectPoints(listOfPoints, extremeIndices(listOfPoints, candidates)));
          }
          return hullPolygon(listOfPoints, hull);
        }
      }
      return F.NIL;
    }

    /** The three dimensional hull as <code>Polyhedron({p1,...}, {{i,j,k},...})</code>. */
    private static IExpr polyhedron(IAST listOfPoints, EvalEngine engine) {
      ConvexHull3D hull = new ConvexHull3D();
      hull.build(listOfPoints);
      int[] hullVertices = hull.getVertexPointIndices();
      int[][] hullFaces = hull.getFaces();
      if (hullVertices.length < 4 || hullFaces.length < 4) {
        throw new IllegalArgumentException("degenerate hull");
      }
      // the vertices are listed in the order in which they appear in the input
      int[] vertexIndices = oneBasedIndices(hullVertices);
      int[] sortedVertexIndices = vertexIndices.clone();
      Arrays.sort(sortedVertexIndices);
      int[] positions = positionsOfVertices(sortedVertexIndices, listOfPoints.argSize());

      IAST faces = canonicalFaces(hullFaces, vertexIndices, positions);
      return F.binaryAST2(S.Polyhedron, selectPoints(listOfPoints, sortedVertexIndices), faces);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * The planar convex hull as a list of point indices in counter-clockwise order, starting at the
   * rightmost point (the lowest one of several rightmost points). This is the function of the
   * legacy <code>ComputationalGeometry</code> package.
   */
  private static class ConvexHull extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isListOfLists()) {
        return F.NIL;
      }
      IAST listOfPoints = (IAST) arg1;
      IntArrayList dimensions = LinearAlgebraUtil.dimensions(listOfPoints);
      if (dimensions.size() != 2 || dimensions.getInt(1) != 2) {
        return F.NIL;
      }
      boolean allPoints = !options[0].isFalse();
      int[] hull = hullIndices2D(listOfPoints, allPoints);
      if (hull == null) {
        IExpr collinear = collinearHull(listOfPoints, allPoints);
        if (collinear.isPresent()) {
          return collinear;
        }
        // `1` should be a list of `2` or more affinely independent points.
        return Errors.printMessage(ast.topHead(), "affind", F.List(listOfPoints, F.C3), engine);
      }
      // the cycle starts at the rightmost point, the lowest one of several rightmost points
      int start = 0;
      for (int i = 1; i < hull.length; i++) {
        IAST point = (IAST) listOfPoints.get(hull[i]);
        IAST startPoint = (IAST) listOfPoints.get(hull[start]);
        int cmp = Double.compare(point.arg1().evalf(), startPoint.arg1().evalf());
        if (cmp > 0
            || (cmp == 0 && Double.compare(point.arg2().evalf(), startPoint.arg2().evalf()) < 0)) {
          start = i;
        }
      }
      IASTAppendable result = F.ListAlloc(hull.length);
      for (int i = 0; i < hull.length; i++) {
        result.append(F.ZZ(hull[(start + i) % hull.length]));
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    /**
     * The hull of two or more distinct real points on one line: the points ordered along the line
     * by their coordinates, or only its two end points for <code>AllPoints-&gt;False</code>.
     *
     * @return {@link F#NIL} if the points are no such list
     */
    private static @AllowNIL IExpr collinearHull(IAST listOfPoints, boolean allPoints) {
      if (!isRealPointList(listOfPoints)) {
        return F.NIL;
      }
      IntArrayList candidates = distinctPointIndices(listOfPoints);
      if (candidates.size() < 2) {
        return F.NIL;
      }
      // ordered by value; of several points with equal coordinates, as 1 and 1.0, the first one
      // is kept
      List<Integer> sorted = new ArrayList<Integer>(candidates);
      Collections.sort(sorted, (index1, index2) -> {
        int cmp = compareByValue((IAST) listOfPoints.get(index1), (IAST) listOfPoints.get(index2));
        return cmp != 0 ? cmp : Integer.compare(index1, index2);
      });
      for (int k = sorted.size() - 1; k > 0; k--) {
        if (compareByValue((IAST) listOfPoints.get(sorted.get(k - 1)),
            (IAST) listOfPoints.get(sorted.get(k))) == 0) {
          sorted.remove(k);
        }
      }
      if (sorted.size() < 2) {
        return F.NIL;
      }
      IAST first = (IAST) listOfPoints.get(sorted.get(0));
      IAST last = (IAST) listOfPoints.get(sorted.get(sorted.size() - 1));
      for (int index : sorted) {
        if (!counterClockwise(first, last, (IAST) listOfPoints.get(index)).isZero()) {
          // not one line
          return F.NIL;
        }
      }
      if (!allPoints) {
        return F.List(F.ZZ(sorted.get(0)), F.ZZ(sorted.get(sorted.size() - 1)));
      }
      return F.mapRange(0, sorted.size(), i -> F.ZZ(sorted.get(i)));
    }

    /** Compare two planar points by the values of their x, then their y coordinates. */
    private static int compareByValue(IAST point1, IAST point2) {
      int cmp = Double.compare(point1.arg1().evalf(), point2.arg1().evalf());
      return cmp != 0 ? cmp : Double.compare(point1.arg2().evalf(), point2.arg2().evalf());
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.AllPoints, S.True);
    }
  }

  /** Test if a region is convex. */
  private static class ConvexRegionQ extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.Region, 2)) {
        arg1 = arg1.first();
      }
      if (MeshFunctions.isMeshRegion(arg1)) {
        return MeshFunctions.convexQ((IAST) arg1, engine);
      }
      arg1 = MeshFunctions.normalizeRegion(arg1);
      if (arg1.isAST()) {
        IAST region = (IAST) arg1;
        IExpr head = region.head();
        if (head.isBuiltInSymbol()) {
          switch (((IBuiltInSymbol) head).ordinal()) {
            case ID.Point:
            case ID.Line:
            case ID.HalfLine:
            case ID.InfiniteLine:
            case ID.Triangle:
            case ID.Rectangle:
            case ID.Cuboid:
            case ID.Disk:
            case ID.Ball:
            case ID.Ellipsoid:
            case ID.Simplex:
            case ID.Tetrahedron:
            case ID.Parallelepiped:
            case ID.HalfPlane:
            case ID.HalfSpace:
            case ID.Cone:
            case ID.Cylinder:
              return S.True;
            case ID.Annulus:
              return S.False;
            case ID.Polygon:
              if (region.argSize() == 1 && region.arg1().isListOfLists()) {
                return MeshFunctions.convexPointCycleQ((IAST) region.arg1(), engine);
              }
              return F.NIL;
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** The boundary of a region. */
  private static class RegionBoundary extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.Region, 2)) {
        arg1 = arg1.first();
      }
      if (MeshFunctions.isMeshRegion(arg1)) {
        return MeshFunctions.regionBoundary((IAST) arg1);
      }
      arg1 = MeshFunctions.normalizeRegion(arg1);
      if (arg1.isAST()) {
        IAST region = (IAST) arg1;
        IExpr head = region.head();
        if (head.isBuiltInSymbol()) {
          switch (((IBuiltInSymbol) head).ordinal()) {
            case ID.Polygon:
            case ID.Triangle:
              if (region.argSize() == 1 && region.arg1().isListOfLists()) {
                IAST points = (IAST) region.arg1();
                if (points.forAll(IExpr::isListOfLists)) {
                  // a polygon of several parts is bounded by one closed line per part
                  return F.Line(points.map(ring -> closedRing((IAST) ring)));
                }
                return F.Line(closedRing(points));
              }
              return F.NIL;
            case ID.Rectangle:
              return rectangleBoundary(region);
            case ID.Cuboid:
              return cuboidBoundary(region);
            case ID.Point:
              // a point is its own boundary
              return region;
            case ID.Disk:
            case ID.Circle:
              // a closed curve is its own boundary
              return roundBoundary(region, S.Circle, 2);
            case ID.Ball:
            case ID.Sphere:
              return roundBoundary(region, S.Sphere, 3);
            case ID.Line:
              return lineBoundary(region);
            case ID.Parallelogram:
              return parallelogramBoundary(region);
          }
        }
      }
      return F.NIL;
    }

    /** The closed line through <code>points</code>, which ends where it starts. */
    private static IAST closedRing(IAST points) {
      IASTAppendable closed = F.ListAlloc(points.argSize() + 1);
      closed.appendArgs(points);
      closed.append(points.arg1());
      return closed;
    }

    /**
     * The circle or sphere around a disk, circle, ball or sphere, with the center and the radius
     * written out: the origin and <code>1</code> where the region leaves them out.
     *
     * @param dimension the dimension of the default center
     */
    private static @AllowNIL IExpr roundBoundary(IAST region, IBuiltInSymbol head, int dimension) {
      if (region.argSize() > 2) {
        // a sector or an arc isn't bounded by a full circle
        return F.NIL;
      }
      IExpr center = region.argSize() >= 1 ? region.arg1() : F.constantArray(F.C0, dimension);
      IExpr radius = region.argSize() == 2 ? region.arg2() : F.C1;
      return F.binaryAST2(head, center, radius);
    }

    /** A line is its own boundary, written as a line of polylines. */
    private static @AllowNIL IExpr lineBoundary(IAST line) {
      if (line.argSize() != 1 || !line.arg1().isListOfLists() || line.arg1().argSize() == 0) {
        return F.NIL;
      }
      IAST points = (IAST) line.arg1();
      return points.arg1().isListOfLists() ? line : F.Line(F.list(points));
    }

    /** The closed line around a parallelogram, from its corner along the first edge vector. */
    private static @AllowNIL IExpr parallelogramBoundary(IAST parallelogram) {
      if (parallelogram.argSize() != 2 || !parallelogram.arg1().isList()
          || !parallelogram.arg2().isListOfLists() || parallelogram.arg2().argSize() != 2) {
        return F.NIL;
      }
      IExpr p = parallelogram.arg1();
      IExpr u = parallelogram.arg2().first();
      IExpr v = parallelogram.arg2().second();
      IExpr pu = F.eval(F.Plus(p, u));
      return F.Line(F.List(p, pu, F.eval(F.Plus(pu, v)), F.eval(F.Plus(p, v)), p));
    }

    /**
     * The closed line around a rectangle, counterclockwise from its lower left corner.
     */
    private static @AllowNIL IExpr rectangleBoundary(IAST rectangle) {
      IAST[] corners = boxCorners(rectangle, 2);
      if (corners == null) {
        return F.NIL;
      }
      IExpr x1 = corners[0].arg1();
      IExpr y1 = corners[0].arg2();
      IExpr x2 = corners[1].arg1();
      IExpr y2 = corners[1].arg2();
      return F.Line(F.List(F.List(x1, y1), F.List(x2, y1), F.List(x2, y2), F.List(x1, y2),
          F.List(x1, y1)));
    }

    /**
     * The faces of a cuboid's boundary by the corners <code>{p1, p2, p3, p4}</code> of the bottom
     * face and <code>{p5, p6, p7, p8}</code> of the top face, each counterclockwise seen from above
     * from the lowest corner: the bottom, the four sides from the low x side on, and the top.
     */
    private static final int[][] CUBOID_FACES =
        {{2, 3, 4, 1}, {1, 4, 8, 5}, {4, 3, 7, 8}, {3, 2, 6, 7}, {2, 1, 5, 6}, {5, 8, 7, 6}};

    /** The six faces of a cuboid as one polygon. */
    private static @AllowNIL IExpr cuboidBoundary(IAST cuboid) {
      IAST[] corners = boxCorners(cuboid, 3);
      if (corners == null) {
        return F.NIL;
      }
      IExpr[] x = {corners[0].arg1(), corners[1].arg1()};
      IExpr[] y = {corners[0].arg2(), corners[1].arg2()};
      IExpr[] z = {corners[0].arg3(), corners[1].arg3()};
      IAST[] box = new IAST[8];
      for (int level = 0; level < 2; level++) {
        box[4 * level] = F.List(x[0], y[0], z[level]);
        box[4 * level + 1] = F.List(x[1], y[0], z[level]);
        box[4 * level + 2] = F.List(x[1], y[1], z[level]);
        box[4 * level + 3] = F.List(x[0], y[1], z[level]);
      }
      IASTAppendable faces = F.ListAlloc(CUBOID_FACES.length);
      for (int[] face : CUBOID_FACES) {
        IASTAppendable polygon = F.ListAlloc(face.length);
        for (int corner : face) {
          polygon.append(box[corner - 1]);
        }
        faces.append(polygon);
      }
      return F.Polygon(faces);
    }

    /**
     * The lower and the upper corner of a rectangle or cuboid: a single corner stands for the unit
     * box there, and no corner at all for the unit box at the origin.
     *
     * @return <code>null</code> if the corners aren't points of <code>dimension</code> coordinates
     */
    private static IAST[] boxCorners(IAST box, int dimension) {
      if (box.argSize() > 2) {
        return null;
      }
      IExpr lower = box.argSize() >= 1 ? box.arg1() : F.constantArray(F.C0, dimension);
      if (!lower.isList() || lower.argSize() != dimension) {
        return null;
      }
      IExpr upper = box.argSize() == 2 ? box.arg2() : ((IAST) lower).map(c -> F.Plus(c, F.C1));
      if (!upper.isList() || upper.argSize() != dimension) {
        return null;
      }
      return new IAST[] {(IAST) lower, (IAST) F.eval(upper)};
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class ConvexHullMesh extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (MeshFunctions.isMeshRegion(arg1)) {
        arg1 = MeshFunctions.meshCoordinates((IAST) arg1);
      }
      if (!arg1.isListOfLists() || arg1.argSize() == 0) {
        // `1` should be a non-empty list of points.
        return Errors.printMessage(S.ConvexHullMesh, "pts", F.List(arg1), engine);
      }
      IAST listOfPoints = (IAST) arg1;
      IntArrayList dimensions = LinearAlgebraUtil.dimensions(listOfPoints);
      if (dimensions.size() != 2) {
        return F.NIL;
      }
      int embeddingDimension = dimensions.getInt(1);
      // everything after the points is an option; anything else is reported the way the
      // reference does it, as points that do not span a hull
      IASTAppendable options = F.ListAlloc();
      for (int i = 2; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg.isRuleAST()) {
          options.append(arg);
        } else if (arg.isList() && arg.argSize() > 0 && ((IAST) arg).forAll(x -> x.isRuleAST())) {
          options.appendArgs((IAST) arg);
        } else {
          // `1` should be a list of `2` or more affinely independent points.
          return Errors.printMessage(ast.topHead(), "affind",
              F.List(listOfPoints, F.ZZ(embeddingDimension + 1)), engine);
        }
      }
      try {
        IExpr mesh;
        switch (embeddingDimension) {
          case 1:
            mesh = convexHullMesh1D(listOfPoints, engine);
            break;
          case 2:
            mesh = convexHullMesh2D(listOfPoints, engine);
            break;
          case 3:
            mesh = convexHullMesh3D(listOfPoints, engine);
            break;
          default:
            return F.NIL;
        }
        if (mesh.isPresent()) {
          return withOptions((IAST) mesh, options);
        }
        // `1` should be a list of `2` or more affinely independent points.
        return Errors.printMessage(ast.topHead(), "affind",
            F.List(listOfPoints, F.ZZ(embeddingDimension + 1)), engine);
      } catch (IllegalArgumentException iae) {
        // the points are coincident, co-linear or co-planar
        return Errors.printMessage(ast.topHead(), "affind",
            F.List(listOfPoints, F.ZZ(embeddingDimension + 1)), engine);
      }
    }

    /**
     * The hull with the options it was asked for, placed where the reference places them.
     *
     * <p>
     * <code>MeshCellStyle</code> is written out cell by cell as <code>Properties</code> ahead of
     * <code>Method</code>; every other option is kept as given, gathered into one list at the end.
     */
    private static @AllowNIL IExpr withOptions(IAST mesh, IAST options) {
      if (options.argSize() == 0) {
        return mesh;
      }
      IExpr cellStyle = F.NIL;
      IASTAppendable others = F.ListAlloc(options.argSize());
      for (IExpr option : options) {
        if (option.first() == S.MeshCellStyle) {
          cellStyle = option.second();
        } else {
          others.append(option);
        }
      }
      IAST properties =
          cellStyle.isPresent() ? MeshFunctions.meshCellStyleProperties(mesh, cellStyle) : F.NIL;
      IASTAppendable result = F.ast(S.BoundaryMeshRegion, mesh.size() + 2);
      result.append(mesh.arg1());
      result.append(mesh.arg2());
      if (properties.isPresent()) {
        result.append(F.Rule(S.Properties, properties));
      }
      for (int i = 3; i < mesh.size(); i++) {
        result.append(mesh.get(i));
      }
      if (others.argSize() > 0) {
        result.append(others);
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }


  /**
   * <pre>
   * AngleBisector({q1, p, q2})
   * AngleBisector({q1, p, q2}, "Exterior")
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the line which bisects the interior (or exterior) angle at the point <code>p</code> of
   * the plane.
   *
   * </blockquote>
   */
  private static final class AngleBisector extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr points = ast.arg1();
      if (!points.isList() || points.argSize() != 3
          || !((IAST) points).forAll(point -> point.isVector() == 2)) {
        return F.NIL;
      }
      boolean interior = true;
      if (ast.isAST2()) {
        interior = ast.arg2().isString("Interior");
        if (!interior && !ast.arg2().isString("Exterior")) {
          return F.NIL;
        }
      }
      return org.matheclipse.core.reflection.system.TriangleConstruct
          .angleBisector((IAST) points.normal(false), interior, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <pre>
   * CoordinateBoundsArray({{xmin, xmax}, {ymin, ymax}, ...}, d, offset, padding)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the array of the coordinates of a grid over the ranges. The step size <code>d</code>
   * defaults to <code>1</code> and can be <code>Into(n)</code> for <code>n</code> equal parts, the
   * <code>offset</code> shifts the grid by its value modulo the step size and is half a step for
   * <code>Center</code>, the <code>padding</code> gives the number of steps which are added to the
   * ranges. Each of the three values can be given for all dimensions or as a list with one value
   * for each dimension; the padding of a dimension can be a list <code>{low, high}</code>.
   *
   * </blockquote>
   */
  private static class CoordinateBoundsArray extends AbstractEvaluator {

    /**
     * The list of the ranges <code>{min, max}</code> given by the first argument.
     *
     * @return {@link F#NIL} if the argument doesn't describe ranges of real numbers
     */
    protected IAST ranges(IExpr bounds, EvalEngine engine) {
      if (bounds.isList() && bounds.argSize() > 0 && ((IAST) bounds).forAll(
          range -> range.isList2() && isRealValue(range.first()) && isRealValue(range.second()))) {
        return (IAST) bounds;
      }
      return F.NIL;
    }

    /** Print the message for an invalid first argument. */
    protected IExpr invalidBounds(IExpr bounds, EvalEngine engine) {
      // Invalid bounds specification `1`.
      return Errors.printMessage(S.CoordinateBoundsArray, "bound", F.list(bounds), engine);
    }

    private static boolean isRealValue(IExpr expr) {
      return expr.isNumericFunction() && expr.isRealResult();
    }

    /**
     * The value of a specification for the dimension <code>index</code>.
     *
     * @return <code>spec</code> or the element of the list <code>spec</code>; {@link F#NIL} for a
     *         list which hasn't one element for each dimension
     */
    private static @AllowNIL IExpr dimensionValue(IExpr spec, int index, int rank) {
      if (spec.isList()) {
        return spec.argSize() == rank ? ((IAST) spec).get(index) : F.NIL;
      }
      return spec;
    }

    /** The step size for <code>spec</code> or {@link F#NIL} if the specification is invalid. */
    private static @AllowNIL IExpr step(IExpr spec, IExpr min, IExpr max, EvalEngine engine) {
      if (spec.isAST(S.Into, 2)) {
        int parts = spec.first().toIntDefault();
        return parts > 0 ? engine.evaluate(F.Divide(F.Subtract(max, min), F.ZZ(parts))) : F.NIL;
      }
      return spec.isPresent() && isRealValue(spec) ? spec : F.NIL;
    }

    /** The offset for <code>spec</code> or {@link F#NIL} if the specification is invalid. */
    private static @AllowNIL IExpr offset(IExpr spec, IExpr step, EvalEngine engine) {
      if (spec == S.Center) {
        return engine.evaluate(F.Times(F.C1D2, step));
      }
      return spec.isPresent() && isRealValue(spec) ? spec : F.NIL;
    }

    /**
     * The number of additional steps below (<code>low == true</code>) or above the range.
     *
     * @return {@link Integer#MIN_VALUE} if the specification is invalid
     */
    private static int padding(IExpr spec, boolean low) {
      if (spec.isList()) {
        return spec.isList2() ? (low ? spec.first() : spec.second()).toIntDefault()
            : Integer.MIN_VALUE;
      }
      return spec.toIntDefault();
    }

    /** The coordinates of the grid in one dimension. */
    private static IAST coordinates(IExpr start, IExpr step, IExpr max, EvalEngine engine) {
      IASTAppendable values = F.ListAlloc();
      if (engine.evalTrue(F.Greater(step, F.C0))) {
        for (int i = 0;; i++) {
          engine.checkTimeLimit();
          IExpr value = engine.evaluate(F.Plus(start, F.Times(F.ZZ(i), step)));
          if (!engine.evalTrue(F.LessEqual(value, max))) {
            break;
          }
          if (i >= Config.MAX_AST_SIZE) {
            ASTElementLimitExceeded.throwIt(i);
          }
          values.append(value);
        }
      }
      return values;
    }

    /** The nested list of all the coordinate tuples which start with <code>prefix</code>. */
    private static IAST grid(IAST values, int level, IExpr[] prefix) {
      IAST dimension = (IAST) values.get(level + 1);
      IASTAppendable result = F.ListAlloc(dimension.argSize());
      for (int i = 1; i < dimension.size(); i++) {
        prefix[level] = dimension.get(i);
        result.append(level + 1 == prefix.length ? F.List(prefix.clone())
            : grid(values, level + 1, prefix));
      }
      return result;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST ranges = ranges(ast.arg1(), engine);
      if (ranges.isNIL()) {
        return invalidBounds(ast.arg1(), engine);
      }
      final int rank = ranges.argSize();
      IExpr stepSpec = ast.argSize() >= 2 ? ast.arg2() : F.C1;
      IExpr offsetSpec = ast.argSize() >= 3 ? ast.arg3() : F.C0;
      IExpr paddingSpec = ast.argSize() >= 4 ? ast.arg4() : F.C0;
      IASTAppendable values = F.ListAlloc(rank);
      long size = 1L;
      for (int i = 1; i <= rank; i++) {
        IExpr min = ranges.get(i).first();
        IExpr max = ranges.get(i).second();
        IExpr step = step(dimensionValue(stepSpec, i, rank), min, max, engine);
        if (step.isNIL()) {
          return F.NIL;
        }
        IExpr offset = offset(dimensionValue(offsetSpec, i, rank), step, engine);
        if (offset.isNIL()) {
          // Invalid offset specification `1`.
          return Errors.printMessage(ast.topHead(), "offs", F.list(offsetSpec), engine);
        }
        IExpr padding = dimensionValue(paddingSpec, i, rank);
        if (padding.isNIL()) {
          return F.NIL;
        }
        int low = padding(padding, true);
        int high = padding(padding, false);
        if (low == Integer.MIN_VALUE || high == Integer.MIN_VALUE) {
          return F.NIL;
        }
        // a machine number in a dimension makes the whole dimension inexact
        IAST numbers = F.List(min, max, step, offset);
        if (numbers.exists(x -> x.isInexactNumber())) {
          numbers = (IAST) engine.evaluate(F.N(numbers));
        }
        step = numbers.arg3();
        IExpr start = engine.evaluate(F.Plus(numbers.arg1(), F.Times(F.ZZ(-low), step),
            F.Mod(numbers.arg4(), step)));
        IExpr end = engine.evaluate(F.Plus(numbers.arg2(), F.Times(F.ZZ(high), step)));
        IAST coordinates = coordinates(start, step, end, engine);
        size *= coordinates.argSize();
        if (size > Config.MAX_AST_SIZE) {
          ASTElementLimitExceeded.throwIt(size);
        }
        values.append(coordinates);
      }
      return grid(values, 0, new IExpr[rank]);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }
  }

  /**
   * <pre>
   * CoordinateBoundingBoxArray({{xmin, ymin, ...}, {xmax, ymax, ...}}, d, offset, padding)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the array of the coordinates of a grid over the box with the two given corners, see
   * <code>CoordinateBoundsArray</code>.
   *
   * </blockquote>
   */
  private static final class CoordinateBoundingBoxArray extends CoordinateBoundsArray {

    @Override
    protected IAST ranges(IExpr bounds, EvalEngine engine) {
      if (bounds.isList2() && bounds.first().isVector() > 0
          && bounds.first().isVector() == bounds.second().isVector()) {
        return super.ranges(engine.evaluate(F.Transpose(bounds)), engine);
      }
      return F.NIL;
    }

    @Override
    protected IExpr invalidBounds(IExpr bounds, EvalEngine engine) {
      // Invalid bounding box specification `1`.
      return Errors.printMessage(S.CoordinateBoundingBoxArray, "bbox", F.list(bounds), engine);
    }
  }

  private static class CoordinateBoundingBox extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isListOfLists()) {
        IASTAppendable listOfPoints = F.ListAlloc();
        if (!collectPoints(ast.arg1(), listOfPoints)) {
          return F.NIL;
        }
        if (listOfPoints.argSize() > 0) {
          IAST points0 = (IAST) listOfPoints.arg1();
          int dim = points0.argSize();
          if (dim > 0) {
            IASTAppendable minList = F.ListAlloc(dim);
            IASTAppendable maxList = F.ListAlloc(dim);

            for (int i = 1; i <= dim; i++) {
              minList.append(F.ast(S.Min, listOfPoints.argSize()));
              maxList.append(F.ast(S.Max, listOfPoints.argSize()));
            }

            for (int i = 1; i <= listOfPoints.argSize(); i++) {
              IExpr ptExpr = listOfPoints.get(i);
              if (!ptExpr.isList()) {
                return F.NIL;
              }
              IAST pt = (IAST) ptExpr;
              if (pt.argSize() != dim) {
                return F.NIL;
              }
              for (int j = 1; j <= dim; j++) {
                ((IASTAppendable) minList.get(j)).append(pt.get(j));
                ((IASTAppendable) maxList.get(j)).append(pt.get(j));
              }
            }

            // evaluate the Min and Max calculations
            for (int j = 1; j <= dim; j++) {
              minList.set(j, engine.evaluate(minList.get(j)));
              maxList.set(j, engine.evaluate(maxList.get(j)));
            }

            if (ast.isAST1()) {
              return F.List(minList, maxList);
            }

            if (ast.isAST2()) {
              IExpr padArg = ast.arg2();
              boolean isScaled = false;
              if (padArg.isAST(S.Scaled, 2)) {
                isScaled = true;
                padArg = padArg.first();
              }

              IASTAppendable finalMinList = F.ListAlloc(dim);
              IASTAppendable finalMaxList = F.ListAlloc(dim);

              for (int j = 1; j <= dim; j++) {
                IExpr minPart = minList.get(j);
                IExpr maxPart = maxList.get(j);
                IExpr padMin = F.C0;
                IExpr padMax = F.C0;

                if (padArg.isList()) {
                  IAST padList = (IAST) padArg;
                  // Handle different padding lengths if provided as lists
                  if (padList.argSize() != dim) {
                    return F.NIL;
                  }
                  IExpr p = padList.get(j);
                  if (p.isList2()) {
                    padMin = ((IAST) p).arg1();
                    padMax = ((IAST) p).arg2();
                  } else {
                    padMin = p;
                    padMax = p;
                  }
                } else {
                  padMin = padArg;
                  padMax = padArg;
                }

                IExpr newMin;
                IExpr newMax;

                // Scale calculations identically to maintain formula AST matches in tests
                if (isScaled) {
                  IExpr diffMin = engine.evaluate(F.Subtract(minPart, maxPart));
                  IExpr diffMax = engine.evaluate(F.Subtract(maxPart, minPart));
                  newMin = engine.evaluate(F.Plus(minPart, F.Times(padMin, diffMin)));
                  newMax = engine.evaluate(F.Plus(maxPart, F.Times(padMax, diffMax)));
                } else {
                  newMin = engine.evaluate(F.Subtract(minPart, padMin));
                  newMax = engine.evaluate(F.Plus(maxPart, padMax));
                }

                finalMinList.append(newMin);
                finalMaxList.append(newMax);
              }

              return F.List(finalMinList, finalMaxList);
            }
          }
        }
      }
      return F.NIL;
    }

    /**
     * The points of a list, however deeply they are nested in it: the faces of
     * <code>Cases(g, Polygon(x_) :> x, Infinity)</code> are lists of point lists, and their corners
     * are what the box is taken around, not the faces themselves. A list of numbers (or of any
     * scalars) is one point.
     *
     * @return <code>false</code> when a list mixes points with scalars
     */
    private static boolean collectPoints(IExpr expr, IASTAppendable points) {
      if (!expr.isList()) {
        return false;
      }
      IAST list = (IAST) expr;
      if (list.exists(x -> x.isList())) {
        for (int i = 1; i < list.size(); i++) {
          if (!collectPoints(list.get(i), points)) {
            return false;
          }
        }
        return true;
      }
      points.append(list);
      return true;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static class CoordinateBounds extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isListOfLists()) {
        IAST listOfPoints = (IAST) arg1;
        if (listOfPoints.argSize() > 0) {
          // CoordinateBounds(pts, pad) behaves identically to Transpose(CoordinateBoundingBox(pts,
          // pad))
          IExpr bbox;
          if (ast.isAST1()) {
            bbox = F.CoordinateBoundingBox.of(engine, listOfPoints);
          } else if (ast.isAST2()) {
            bbox = F.CoordinateBoundingBox.of(engine, listOfPoints, ast.arg2());
          } else {
            return F.NIL;
          }

          if (bbox.isList()) {
            return S.Transpose.of(engine, bbox);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>CoplanarPoints({{x1,y1,z1},{x2,y2,z2},{x3,y3,z3},{a,b,c},...})
   * </code>
   * </pre>
   *
   * <p>
   * returns true if the point <code>{a,b,c]</code> is on the plane defined by the first three
   * points <code>{x1,y1,z1},{x2,y2,z2},{x3,y3,z3}</code>.
   *
   * <p>
   * The plane is defined by the first three points of the list which don't lie on one line. A list
   * of less than four points and a list of points on one line are coplanar.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Coplanarity">Wikipedia - Coplanarity</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; CoplanarPoints( {{3,2,-5}, {-1,4,-3}, {-3,8,-5}, {-3,2,1}})
   * True
   *
   * &gt;&gt; CoplanarPoints( {{0,-1,-1}, {4,5,1}, {3,9,4}, {-4,4,3}})
   * False
   * </code>
   * </pre>
   */
  private static class CoplanarPoints extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        // `1` should be a non-empty list of points.
        return Errors.printMessage(ast.topHead(), "pts", F.list(ast.arg1()), engine);
      }
      if (ast.isAST2()) {
        return F.NIL;
      }
      if (ast.arg1().isList()) {
        IAST listOfPoints = (IAST) ast.arg1();
        if (listOfPoints.argSize() == 0) {
          return F.NIL;
        }
        if (listOfPoints.argSize() <= 3) {
          // less than four points are always coplanar
          return isPointList(listOfPoints) ? S.True : F.NIL;
        }
        if (listOfPoints.arg1().isList2()) {
          // all 2D points lie on the same plane
          if (!allPointsOfLength(listOfPoints, 2, 2)) {
            // `1` should be a non-empty list of points.
            return Errors.printMessage(ast.topHead(), "pts", F.list(listOfPoints), engine);
          }
          return S.True;
        } else if (listOfPoints.argSize() > 3 && listOfPoints.arg1().isList3()
            && listOfPoints.arg2().isList3() && listOfPoints.arg3().isList3()) {
          if (!allPointsOfLength(listOfPoints, 4, 3)) {
            // `1` should be a non-empty list of points.
            return Errors.printMessage(ast.topHead(), "pts", F.list(listOfPoints), engine);
          }
          return coplanarPoints(listOfPoints, engine);
        }
      }

      return F.NIL;
    }

    /**
     * Test if all points of <code>listOfPoints</code> are on the plane defined by the first three
     * points of the list which don't lie on one line.
     *
     * @param listOfPoints a list of at least four points with 3 coordinates each
     * @param engine
     */
    private static @AllowNIL IExpr coplanarPoints(IAST listOfPoints, EvalEngine engine) {
      IAST p1 = (IAST) listOfPoints.arg1();
      // the first point which is different from p1 spans a line together with p1
      int lineIndex = firstPointDifferentFrom(listOfPoints);
      if (lineIndex < 0) {
        // all points are identical
        return S.True;
      }
      IAST p2 = (IAST) listOfPoints.get(lineIndex);
      // the first point which isn't on this line spans the plane together with p1 and p2
      int planeIndex = -1;
      for (int i = lineIndex + 1; i < listOfPoints.size(); i++) {
        if (!isCollinear3D(p1, p2, (IAST) listOfPoints.get(i))) {
          planeIndex = i;
          break;
        }
      }
      if (planeIndex < 0) {
        // all points are on one line
        return S.True;
      }
      IAST p3 = (IAST) listOfPoints.get(planeIndex);

      // equation of plane is: a*x + b*y + c*z = 0
      IASTAppendable result = F.ast(S.And, listOfPoints.argSize() - 3);
      for (int i = 2; i < listOfPoints.size(); i++) {
        if (i == lineIndex || i == planeIndex) {
          continue;
        }
        IAST p4 = (IAST) listOfPoints.get(i);
        IExpr temp = coplanarPoints3D(p1, p2, p3, p4, engine);
        if (temp.isNIL()) {
          return F.NIL;
        }
        result.append(temp);
      }
      if (result.argSize() == 1) {
        return result.arg1();
      }
      return result;
    }

    /**
     * Gives <code>true</code>, if the point <code>p4</code> is on the plane defined through <code>
     * p1,p2,p3</code>. Return an equation equal to <code>0</code> for symbolic parameterized
     * points.
     *
     * @param p1 a point with 3 elements in list form (x,y,z coordinates)
     * @param p2 a point with 3 elements in list form (x,y,z coordinates)
     * @param p3 a point with 3 elements in list form (x,y,z coordinates)
     * @param p4 a point with 3 elements in list form (x,y,z coordinates)
     * @param engine
     */
    // CPD-OFF short difference components, a helper would read worse
    private static IExpr coplanarPoints3D(IAST p1, IAST p2, IAST p3, IAST p4, EvalEngine engine) {
      IExpr x1 = p1.arg1();
      IExpr y1 = p1.arg2();
      IExpr z1 = p1.arg3();
      IExpr x2 = p2.arg1();
      IExpr y2 = p2.arg2();
      IExpr z2 = p2.arg3();
      IExpr x3 = p3.arg1();
      IExpr y3 = p3.arg2();
      IExpr z3 = p3.arg3();

      IExpr a1 = z1.subtract(z2);
      // CPD-ON
      IExpr b1 = y2.subtract(y1);
      IExpr a22 = x1.subtract(x3);
      IExpr b2 = y3.subtract(y1);
      IExpr b22 = y1.subtract(y3);
      IExpr c1 = x1.subtract(x2);
      IExpr c2 = z3.subtract(z1);

      IExpr px = p4.arg1();
      IExpr py = p4.arg2();
      IExpr pz = p4.arg3();

      IExpr times1 = S.Times.of(engine, a1,
          F.Plus(F.Times(py, a22), F.Times(x3, y1), F.Times(-1, x1, y3), F.Times(px, b2)));
      IExpr times2 = S.Times.of(engine, b1,
          F.Plus(F.Times(pz, a22), F.Times(x3, z1), F.Times(-1, x1, z3), F.Times(px, c2)));

      IExpr times3 = S.Times.of(engine, c1,
          F.Plus(F.Times(pz, b22), F.Times(y3, z1), F.Times(-1, y1, z3), F.Times(py, c2)));
      IExpr calc = F.Plus.of(engine, times1, times2, times3);

      if (calc.isZero()) {
        return S.True;
      } else if (calc.isNumber()) {
        return S.False;
      }
      final IExpr factored = engine.evaluate(F.Factor(calc));
      // a numeric factor has no influence on the zeros
      return engine.evaluate(F.Equal(factored.isTimes() && factored.first().isNumber()
          ? ((IAST) factored).rest().oneIdentity1()
          : factored, F.C0));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // a second argument, a tolerance, is accepted without a message and leaves the call
      // unevaluated
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * <code>CollinearPoints({{x1,y1},{x2,y2},{a,b},...})
   * </code>
   * </pre>
   *
   * <p>
   * returns true if the point <code>{a,b]</code> is on the line defined by the first two points
   * <code>{x1,y1},{x2,y2}</code>.
   *
   * <pre>
   * <code>CollinearPoints({{x1,y1,z1},{x2,y2,z2},{a,b,c},...})
   * </code>
   * </pre>
   *
   * <p>
   * returns true if the point <code>{a,b,c]</code> is on the line defined by the first two points
   * <code>{x1,y1,z1},{x2,y2,z2}</code>.
   *
   * <p>
   * The line is defined by the first two <i>different</i> points of the list. A list of less than
   * three points and a list of identical points are collinear.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Collinearity">Wikipedia - Collinearity</a>
   * <li><a href="https://youtu.be/UDt9M8_zxlw">Youtube - Collinear Points in 3D (Ch1 Pr18)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; CollinearPoints({{1,2,3}, {3,8,1}, {7,20,-3}})
   * True
   * </code>
   * </pre>
   */
  private static class CollinearPoints extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList()) {
        IAST listOfPoints = (IAST) ast.arg1();
        if (listOfPoints.argSize() > 0 && listOfPoints.argSize() <= 2) {
          // less than three points are always collinear
          return isPointList(listOfPoints) ? S.True : F.NIL;
        }
        if (listOfPoints.argSize() > 2 && listOfPoints.arg1().isList2()
            && listOfPoints.arg2().isList2()) {
          if (!allPointsOfLength(listOfPoints, 3, 2)) {
            // `1` should be a non-empty list of points.
            return Errors.printMessage(ast.topHead(), "pts", F.list(listOfPoints), engine);
          }
          return collinearPoints(listOfPoints, 2, engine);
        } else if (listOfPoints.argSize() > 2 && listOfPoints.arg1().isList3()
            && listOfPoints.arg2().isList3() && listOfPoints.arg3().isList3()) {
          if (!allPointsOfLength(listOfPoints, 4, 3)) {
            // `1` should be a non-empty list of points.
            return Errors.printMessage(ast.topHead(), "pts", F.list(listOfPoints), engine);
          }
          return collinearPoints(listOfPoints, 3, engine);
        }
      }

      return F.NIL;
    }

    /**
     * Test if all points of <code>listOfPoints</code> are on the line defined by the first two
     * different points of the list.
     *
     * @param listOfPoints a list of at least three points, which all have <code>dimension</code>
     *        coordinates
     * @param dimension the number of coordinates of each point; <code>2</code> or <code>3</code>
     * @param engine
     */
    private static @AllowNIL IExpr collinearPoints(IAST listOfPoints, int dimension, EvalEngine engine) {
      IAST p1 = (IAST) listOfPoints.arg1();
      // the first point which is different from p1 defines the line together with p1
      int lineIndex = firstPointDifferentFrom(listOfPoints);
      if (lineIndex < 0) {
        // all points are identical
        return S.True;
      }
      IAST p2 = (IAST) listOfPoints.get(lineIndex);

      IASTAppendable result = F.ast(S.And, listOfPoints.argSize() - 2);
      for (int i = 2; i < listOfPoints.size(); i++) {
        if (i == lineIndex) {
          continue;
        }
        IAST p3 = (IAST) listOfPoints.get(i);
        IExpr temp = dimension == 2 //
            ? collinearPoints2D(p1, p2, p3, engine)
            : collinearPoints3D(p1, p2, p3, engine);
        if (temp.isNIL()) {
          return F.NIL;
        }
        result.append(temp);
      }
      if (result.argSize() == 1) {
        return result.arg1();
      }
      return result;
    }

    private static IExpr collinearPoints2D(IAST p1, IAST p2, IAST p3, EvalEngine engine) {
      IExpr x1 = p1.arg1();
      IExpr y1 = p1.arg2();
      IExpr x2 = p2.arg1();
      IExpr y2 = p2.arg2();

      IExpr px = p3.arg1();
      IExpr py = p3.arg2();

      IAST plus1 = F.Plus(px.times(y2.subtract(y1)), x2.times(y1));
      IAST plus2 = F.Plus(py.times(x2.subtract(x1)), x1.times(y2));
      IExpr calc = F.Subtract.of(engine, plus1, plus2);
      if (calc.isZero()) {
        return S.True;
      } else if (calc.isNumber()) {
        return S.False;
      }
      if (calc.isPlusTimesPower()) {
        IExpr solved = solvedForVariable(calc, engine);
        return solved.isPresent() ? solved : engine.evaluate(F.Equal(plus1, plus2));
      }
      return engine.evaluate(F.Equal(calc, F.C0));
    }

    /** <code>x == value</code> if the linear expression in a single variable <code>x</code> is 0. */
    private static @AllowNIL IExpr solvedForVariable(IExpr expr, EvalEngine engine) {
      IExpr variables = engine.evaluate(F.Variables(expr));
      if (!variables.isList1() || !variables.first().isSymbol()) {
        return F.NIL;
      }
      IExpr x = variables.first();
      IExpr coefficients = engine.evaluate(F.CoefficientList(expr, x));
      if (!coefficients.isList2() || !coefficients.first().isNumber()
          || !coefficients.second().isNumber()) {
        return F.NIL;
      }
      return F.Equal(x, engine
          .evaluate(F.Negate(F.Divide(coefficients.first(), coefficients.second()))));
    }

    // CPD-OFF short difference components, a helper would read worse
    private static @AllowNIL IExpr collinearPoints3D(IAST p1, IAST p2, IAST p3, EvalEngine engine) {
      IExpr x1 = p1.arg1();
      IExpr y1 = p1.arg2();
      IExpr z1 = p1.arg3();
      IExpr x2 = p2.arg1();
      IExpr y2 = p2.arg2();
      IExpr z2 = p2.arg3();
      IExpr x3 = p3.arg1();
      IExpr y3 = p3.arg2();
      IExpr z3 = p3.arg3();

      // vector p2-p1
      // CPD-ON
      IExpr x21 = x2.subtract(x1);
      IExpr y21 = y2.subtract(y1);
      IExpr z21 = z2.subtract(z1);
      if (x21.isZero() && y21.isZero() && z21.isZero()) {
        // p1 and p2 are identical - they don't define a line, so every point is collinear with them
        return S.True;
      }
      // vector p3-p1
      IExpr x31 = x3.subtract(x1);
      IExpr y31 = y3.subtract(y1);
      IExpr z31 = z3.subtract(z1);
      // factors
      IExpr fx = F.C0;
      IExpr fy = F.C0;
      IExpr fz = F.C0;
      IASTAppendable equalAST = F.ast(S.Equal, 3);
      if (!x21.isZero()) {
        fx = x31.divide(x21);
        equalAST.append(fx);
      } else if (!x31.isZero()) {
        return S.False;
      }
      if (!y21.isZero()) {
        fy = y31.divide(y21);
        equalAST.append(fy);
      } else if (!y31.isZero()) {
        return S.False;
      }
      if (!z21.isZero()) {
        fz = z31.divide(z21);
        equalAST.append(fz);
      } else if (!z31.isZero()) {
        return S.False;
      }
      IExpr calc = engine.evaluate(equalAST);
      if (calc.isTrue()) {
        return S.True;
      } else if (calc.isFalse()) {
        return S.False;
      } else if (fx.isNumber() && fy.isNumber() && fz.isNumber()) {
        return S.False;
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

  }

  /**
   *
   *
   * <pre>
   * <code>CircularArcThrough({{x1,y1},{x2,y2},...})
   * </code>
   * </pre>
   *
   * <p>
   * returns the circular arc through the 2D points <code>{x1,y1},{x2,y2},...</code> as a
   * <code>Circle(center, radius, {startAngle, endAngle})</code> object.
   *
   * <pre>
   * <code>CircularArcThrough({{x1,y1},{x2,y2},...}, center)
   * </code>
   * </pre>
   *
   * <p>
   * returns the circular arc through the points around the given <code>center</code>.
   *
   * <pre>
   * <code>CircularArcThrough({{x1,y1},{x2,y2},...}, center, radius)
   * </code>
   * </pre>
   *
   * <p>
   * returns the circular arc through the points around the given <code>center</code> with the given
   * <code>radius</code>.
   *
   * <p>
   * Two points define the diameter of the circle, three or more points define the circle through
   * them. The arc starts at the smallest and ends at the largest angle of the points, measured
   * counter-clockwise from the center. If the points aren't on a common circle or don't define one,
   * the expression is returned unevaluated.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Circular_arc">Wikipedia - Circular arc</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; CircularArcThrough({{1,0}, {0,1}, {-1,0}})
   * Circle({0,0},1,{0,Pi})
   *
   * &gt;&gt; CircularArcThrough({{3,0}, {0,3}}, {0,0})
   * Circle({0,0},3,{0,Pi/2})
   * </code>
   * </pre>
   */
  private static class CircularArcThrough extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      IAST listOfPoints = (IAST) ast.arg1();
      if (listOfPoints.argSize() < 2) {
        return F.NIL;
      }
      for (int i = 1; i < listOfPoints.size(); i++) {
        if (!listOfPoints.get(i).isList2()) {
          return F.NIL;
        }
      }

      IAST center;
      if (ast.argSize() >= 2 && ast.arg2() != S.Automatic) {
        if (!ast.arg2().isList2()) {
          return F.NIL;
        }
        center = (IAST) ast.arg2();
      } else {
        center = circleCenter(listOfPoints, engine);
        if (center.isNIL()) {
          return F.NIL;
        }
      }

      // all points must have the same distance from the center
      IExpr squaredRadius = squaredDistance(center, (IAST) listOfPoints.arg1());
      if (isPossibleZero(squaredRadius, engine)) {
        return F.NIL;
      }
      for (int i = 2; i < listOfPoints.size(); i++) {
        IExpr squared = squaredDistance(center, (IAST) listOfPoints.get(i));
        if (!isPossibleZero(F.eval(squared.subtract(squaredRadius)), engine)) {
          return F.NIL;
        }
      }
      if (ast.argSize() == 3) {
        IExpr radius = ast.arg3();
        if (radius.isNegativeResult()
            || !isPossibleZero(F.eval(radius.times(radius).subtract(squaredRadius)), engine)) {
          return F.NIL;
        }
      }

      // the arc reaches from the smallest to the largest angle of the points
      IExpr startAngle = F.NIL;
      IExpr endAngle = F.NIL;
      double minimum = Double.POSITIVE_INFINITY;
      double maximum = Double.NEGATIVE_INFINITY;
      for (int i = 1; i < listOfPoints.size(); i++) {
        IAST point = (IAST) listOfPoints.get(i);
        IExpr dx = F.eval(point.arg1().subtract(center.arg1()));
        IExpr dy = F.eval(point.arg2().subtract(center.arg2()));
        if (!dx.isNumericFunction() || !dy.isNumericFunction()) {
          return F.NIL;
        }
        IExpr angle = F.eval(F.ArcTan(dx, dy));
        // the angle itself can be an exact expression which isn't machine-sized numeric
        double value = Math.atan2(engine.evalDouble(dy, null, Double.NaN),
            engine.evalDouble(dx, null, Double.NaN));
        if (Double.isNaN(value)) {
          return F.NIL;
        }
        if (value < 0.0) {
          // normalize the angle to the range 0 <= angle < 2*Pi
          angle = F.eval(F.Plus(angle, F.C2Pi));
          value += 2.0 * Math.PI;
        }
        if (value < minimum) {
          minimum = value;
          startAngle = angle;
        }
        if (value > maximum) {
          maximum = value;
          endAngle = angle;
        }
      }
      return F.Circle(center, F.eval(F.Sqrt(squaredRadius)), F.list(startAngle, endAngle));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

  }

  private static class VectorGreater extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList2()) {
        IAST listOfVectors = (IAST) arg1;
        IExpr arg11 = listOfVectors.arg1();
        IExpr arg12 = listOfVectors.arg2();
        return compareRecursive(arg11, arg12, engine);
      }
      if (!arg1.isList() && !arg1.isVariable()) {
        // List expected at position `1` in `2`.
        return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
      }
      return F.NIL;
    }


    private @AllowNIL IExpr compareRecursive(IExpr arg11, IExpr arg12, EvalEngine engine) {
      int n1 = -1;
      int n2 = -1;
      ITensorAccess v1 = F.NIL;
      ITensorAccess v2 = F.NIL;
      if (arg11 instanceof ITensorAccess) {
        v1 = (ITensorAccess) arg11;
        IntArrayList dim1 = LinearAlgebraUtil.dimensions(v1, S.List);
        if (dim1.size() < 1) {
          return F.NIL;
        }
        n1 = dim1.getInt(0);
      }
      if (arg12 instanceof ITensorAccess) {
        v2 = (ITensorAccess) arg12;
        IntArrayList dim2 = LinearAlgebraUtil.dimensions(v2, S.List);
        if (dim2.size() < 1) {
          return F.NIL;
        }
        n2 = dim2.getInt(0);
        if (n1 > 0 && n1 != n2) {
          return S.False;
        }
      }
      if (arg11.isReal()) {
        if (arg12.isReal()) {
          v1 = F.List(arg11);
          v2 = F.List(arg12);
        } else {
          if (n2 > 0) {
            v1 = F.constantArray(arg11, n2);
          }
        }
      } else {
        if (arg12.isReal()) {
          if (n1 > 0) {
            v2 = F.constantArray(arg12, n1);
          }
        }
      }
      if (v1.isPresent() && v2.isPresent()) {
        for (int i = 1; i < v1.size(); i++) {
          IExpr subV1 = v1.get(i);
          IExpr subV2 = v2.get(i);
          if (subV1 instanceof ITensorAccess || subV2 instanceof ITensorAccess) {
            final IExpr compareResult = compareRecursive(subV1, subV2, engine);
            if (compareResult.isPresent()) {
              if (compareResult.isTrue()) {
                continue;
              } else if (compareResult.isFalse()) {
                return S.False;
              }
            }
            // undecidable
            return F.NIL;
          }
          IExpr a1 = v1.get(i);
          IExpr a2 = v2.get(i);

          final IExpr compareResult = compare(a1, a2, engine);
          if (compareResult.isPresent()) {
            if (compareResult.isTrue()) {
              continue;
            } else if (compareResult.isFalse()) {
              return S.False;
            }
          }
          // undecidable
          return F.NIL;
        }
        return S.True;
      }
      return F.NIL;
    }


    protected IExpr compare(IExpr v1, IExpr v2, EvalEngine engine) {
      return S.Greater.ofNIL(engine, v1, v2);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class VectorGreaterEqual extends VectorGreater {

    @Override
    protected IExpr compare(IExpr v1, IExpr v2, EvalEngine engine) {
      return S.GreaterEqual.ofNIL(engine, v1, v2);
    }

  }

  private static class VectorLess extends VectorGreater {

    @Override
    protected IExpr compare(IExpr v1, IExpr v2, EvalEngine engine) {
      return S.Less.ofNIL(engine, v1, v2);
    }

  }

  private static class VectorLessEqual extends VectorGreater {

    @Override
    protected IExpr compare(IExpr v1, IExpr v2, EvalEngine engine) {
      return S.LessEqual.ofNIL(engine, v1, v2);
    }

  }

  /**
   * <code>GeometricTest(objects, "property"...)</code> - test one or more geometric properties of
   * <code>objects</code>. All the requested properties have to hold.
   *
   * <p>
   * The shape of <code>objects</code> depends on the property, not on the argument count: a point
   * list for <code>"Collinear"</code>, a single region for <code>"Convex"</code>,
   * <code>"Regular"</code> and <code>"Rectangle"</code>, and a list of exactly two objects for the
   * relational properties <code>"Parallel"</code>, <code>"Perpendicular"</code>,
   * <code>"Similar"</code> and <code>"Congruent"</code>.
   */
  private static class GeometricTest extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr objects = ast.arg1();
      IASTAppendable result = F.ast(S.And, ast.argSize() - 1);
      for (int i = 2; i < ast.size(); i++) {
        if (!ast.get(i).isString()) {
          return F.NIL;
        }
        IExpr test = test(objects, ast.get(i).toString(), engine);
        if (test.isNIL()) {
          // an unsupported property leaves the whole expression unevaluated rather than silently
          // dropping a conjunct
          return F.NIL;
        }
        result.append(test);
      }
      if (result.argSize() == 1) {
        return result.arg1();
      }
      return engine.evaluate(result);
    }

    private static @AllowNIL IExpr test(IExpr objects, String property, EvalEngine engine) {
      switch (property) {
        case "Collinear":
          return S.CollinearPoints.ofNIL(engine, objects);
        case "Convex":
          return S.ConvexRegionQ.ofNIL(engine, objects);
        case "Regular":
          return regularQ(vertices(objects), engine);
        case "Rectangle":
          return rectangleQ(vertices(objects), engine);
        case "Parallel":
        case "Perpendicular":
          return directionTest(objects, "Parallel".equals(property), engine);
        case "Similar":
        case "Congruent":
          return shapeTest(objects, "Congruent".equals(property), engine);
        default:
          return F.NIL;
      }
    }

    /**
     * The corner points of a region, or the list itself if it already is a list of points.
     *
     * @return {@link F#NIL} if no point list can be read off
     */
    private static IAST vertices(IExpr object) {
      if (object.isAST(S.Polygon, 2) || object.isAST(S.Triangle, 2) || object.isAST(S.Line, 2)
          || object.isAST(S.InfiniteLine, 2) || object.isAST(S.HalfLine, 2)) {
        IExpr points = object.first();
        return points.isListOfLists() ? (IAST) points : F.NIL;
      }
      return object.isListOfLists() ? (IAST) object : F.NIL;
    }

    /** Equilateral and equiangular: equal side lengths alone would also admit a rhombus. */
    private static @AllowNIL IExpr regularQ(IAST corners, EvalEngine engine) {
      if (corners.isNIL() || corners.argSize() < 3) {
        return F.NIL;
      }
      IAST sides = squaredSides(corners, engine);
      IAST radii = squaredCircumradii(corners, engine);
      if (sides.isNIL() || radii.isNIL()) {
        return F.NIL;
      }
      return allEqual(sides, engine).isTrue() && allEqual(radii, engine).isTrue() //
          ? S.True
          : S.False;
    }

    /** Four corners meeting at four right angles. */
    private static @AllowNIL IExpr rectangleQ(IAST corners, EvalEngine engine) {
      if (corners.isNIL() || corners.argSize() != 4) {
        return corners.isNIL() ? F.NIL : S.False;
      }
      for (int i = 1; i <= 4; i++) {
        IAST previous = (IAST) corners.get(i == 1 ? 4 : i - 1);
        IAST corner = (IAST) corners.get(i);
        IAST next = (IAST) corners.get(i == 4 ? 1 : i + 1);
        IExpr dot =
            dot(difference(previous, corner, engine), difference(next, corner, engine), engine);
        if (dot.isNIL()) {
          return F.NIL;
        }
        if (!dot.isZero()) {
          return S.False;
        }
      }
      return S.True;
    }

    /** Parallel or perpendicular directions of two lines. */
    private static @AllowNIL IExpr directionTest(IExpr objects, boolean parallel, EvalEngine engine) {
      IAST pair = objectPair(objects);
      if (pair.isNIL()) {
        return F.NIL;
      }
      IAST first = vertices(pair.arg1());
      IAST second = vertices(pair.arg2());
      if (first.isNIL() || second.isNIL() || first.argSize() < 2 || second.argSize() < 2) {
        return F.NIL;
      }
      IAST d1 = direction(first, engine);
      IAST d2 = direction(second, engine);
      if (d1.isNIL() || d2.isNIL() || d1.argSize() != d2.argSize()) {
        return F.NIL;
      }
      // Perpendicular is the vanishing dot product; parallel is the vanishing cross product, which
      // in the plane is the single determinant below.
      IExpr measure;
      if (parallel) {
        if (d1.argSize() != 2) {
          return F.NIL;
        }
        measure = engine.evaluate(F.Subtract(F.Times(d1.arg1(), d2.arg2()), //
            F.Times(d1.arg2(), d2.arg1())));
      } else {
        measure = dot(d1, d2, engine);
      }
      return measure.isNIL() ? F.NIL : (measure.isZero() ? S.True : S.False);
    }

    /** Equal side lengths (congruent) or proportional side lengths (similar). */
    private static @AllowNIL IExpr shapeTest(IExpr objects, boolean congruent, EvalEngine engine) {
      IAST pair = objectPair(objects);
      if (pair.isNIL()) {
        return F.NIL;
      }
      IAST first = vertices(pair.arg1());
      IAST second = vertices(pair.arg2());
      if (first.isNIL() || second.isNIL() || first.argSize() != second.argSize()) {
        return first.isNIL() || second.isNIL() ? F.NIL : S.False;
      }
      double[] a = sortedSideLengths(first, engine);
      double[] b = sortedSideLengths(second, engine);
      if (a == null || b == null) {
        return F.NIL;
      }
      if (congruent) {
        for (int i = 0; i < a.length; i++) {
          if (!isClose(a[i], b[i])) {
            return S.False;
          }
        }
        return S.True;
      }
      // Similar: one common ratio across every corresponding pair of sides.
      if (b[0] == 0.0) {
        return S.False;
      }
      double ratio = a[0] / b[0];
      for (int i = 1; i < a.length; i++) {
        if (b[i] == 0.0 || !isClose(a[i] / b[i], ratio)) {
          return S.False;
        }
      }
      return S.True;
    }

    private static boolean isClose(double x, double y) {
      return Math.abs(x - y) <= 1.0e-10 * Math.max(1.0, Math.max(Math.abs(x), Math.abs(y)));
    }

    /** A list of exactly two geometric objects, as the relational properties expect. */
    private static IAST objectPair(IExpr objects) {
      return objects.isList2() ? (IAST) objects : F.NIL;
    }

    private static IAST direction(IAST points, EvalEngine engine) {
      return difference((IAST) points.arg2(), (IAST) points.arg1(), engine);
    }

    /** Squared lengths of the closed edge cycle, so no square roots enter the comparison. */
    private static IAST squaredSides(IAST corners, EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(corners.argSize());
      for (int i = 1; i < corners.size(); i++) {
        if (!corners.get(i).isList()) {
          return F.NIL;
        }
        IAST from = (IAST) corners.get(i);
        IAST to = (IAST) corners.get(i == corners.argSize() ? 1 : i + 1);
        IAST edge = difference(to, from, engine);
        IExpr squared = dot(edge, edge, engine);
        if (squared.isNIL()) {
          return F.NIL;
        }
        result.append(squared);
      }
      return result;
    }

    /** Squared distances from the centroid; equal for a regular polygon. */
    private static IAST squaredCircumradii(IAST corners, EvalEngine engine) {
      int n = corners.argSize();
      if (!corners.arg1().isList()) {
        return F.NIL;
      }
      int dimension = ((IAST) corners.arg1()).argSize();
      IASTAppendable centroid = F.ListAlloc(dimension);
      for (int c = 1; c <= dimension; c++) {
        IASTAppendable sum = F.ast(S.Plus, n);
        for (int i = 1; i < corners.size(); i++) {
          if (!corners.get(i).isList() || ((IAST) corners.get(i)).argSize() != dimension) {
            return F.NIL;
          }
          sum.append(((IAST) corners.get(i)).get(c));
        }
        centroid.append(engine.evaluate(F.Divide(sum, F.ZZ(n))));
      }
      IASTAppendable result = F.ListAlloc(n);
      for (int i = 1; i < corners.size(); i++) {
        IAST radius = difference((IAST) corners.get(i), centroid, engine);
        IExpr squared = dot(radius, radius, engine);
        if (squared.isNIL()) {
          return F.NIL;
        }
        result.append(squared);
      }
      return result;
    }

    private static IExpr allEqual(IAST values, EvalEngine engine) {
      for (int i = 2; i < values.size(); i++) {
        IExpr equal = engine.evaluate(F.Equal(values.arg1(), values.get(i)));
        if (!equal.isTrue()) {
          return S.False;
        }
      }
      return S.True;
    }

    /**
     * Side lengths in ascending order, so two shapes can be compared without knowing which corner
     * matches which. Returns {@code null} when a length is not a real number.
     */
    private static double[] sortedSideLengths(IAST corners, EvalEngine engine) {
      IAST squared = squaredSides(corners, engine);
      if (squared.isNIL()) {
        return null;
      }
      double[] lengths = new double[squared.argSize()];
      for (int i = 1; i < squared.size(); i++) {
        IExpr value = engine.evalN(squared.get(i));
        if (!value.isReal()) {
          return null;
        }
        lengths[i - 1] = Math.sqrt(value.evalf());
      }
      Arrays.sort(lengths);
      return lengths;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }
  }

  /**
   * <code>ConvexPolyhedronQ(region)</code> - test whether <code>region</code> is a convex
   * polyhedron.
   *
   * <p>
   * Two conditions, and both matter: the region has to be a <i>polyhedron</i> - bounded by flat
   * faces, in three dimensions - and it has to be convex. A <code>Ball</code> is convex but has no
   * faces, and <code>Simplex(2)</code> is a convex triangle but lives in the plane; both are
   * <code>False</code>.
   */
  private static class ConvexPolyhedronQ extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.Region, 2)) {
        arg1 = arg1.first();
      }
      arg1 = MeshFunctions.normalizeRegion(arg1);
      if (!arg1.isAST()) {
        return F.NIL;
      }
      IAST region = (IAST) arg1;
      if (!region.head().isBuiltInSymbol()) {
        return F.NIL;
      }
      switch (((IBuiltInSymbol) region.head()).ordinal()) {
        case ID.Cube:
        case ID.Hexahedron:
        case ID.Tetrahedron:
        case ID.Octahedron:
        case ID.Dodecahedron:
        case ID.Icosahedron:
        case ID.Cuboid:
        case ID.Parallelepiped:
          return S.True;
        case ID.Simplex:
          // Simplex(n) is n-dimensional; only the 3-simplex is a polyhedron.
          return region.isAST1() ? F.booleSymbol(region.arg1().equals(F.C3)) : F.NIL;
        case ID.Prism:
          return prismConvexQ(region, engine);
        case ID.Ball:
        case ID.Sphere:
        case ID.Ellipsoid:
        case ID.Cylinder:
        case ID.Cone:
        case ID.Disk:
        case ID.Circle:
        case ID.Rectangle:
        case ID.Triangle:
        case ID.Polygon:
          // curved, or not three-dimensional
          return S.False;
        default:
          return F.NIL;
      }
    }

    /**
     * A <code>Prism</code> of <code>2n</code> corners is the solid between two <code>n</code>-gons.
     * It is convex exactly when the base is convex and the top is the base shifted by one constant
     * vector; any other top makes the lateral faces non-planar.
     */
    private static @AllowNIL IExpr prismConvexQ(IAST prism, EvalEngine engine) {
      if (!prism.isAST1() || !prism.arg1().isListOfLists()) {
        return F.NIL;
      }
      IAST corners = (IAST) prism.arg1();
      int size = corners.argSize();
      if (size < 6 || (size & 1) != 0) {
        return F.NIL;
      }
      int n = size / 2;
      IASTAppendable base = F.ListAlloc(n);
      for (int i = 1; i <= n; i++) {
        base.append(corners.get(i));
      }
      // Every top corner has to sit at the same offset from its base corner.
      IExpr offset = engine.evaluate(F.Subtract(corners.get(n + 1), corners.arg1()));
      for (int i = 2; i <= n; i++) {
        IExpr other = engine.evaluate(F.Subtract(corners.get(n + i), corners.get(i)));
        if (!engine.evaluate(F.Equal(offset, other)).isTrue()) {
          return S.False;
        }
      }
      IExpr convexBase = base.arg1().isList2() //
          ? MeshFunctions.convexPointCycleQ(base, engine)
          : convexPlanarCycleQ(base, engine);
      return convexBase.isTrue() ? S.True : (convexBase.isFalse() ? S.False : F.NIL);
    }

    /**
     * Convexity of a planar point cycle given in 3D. {@link MeshFunctions#convexPointCycleQ} only
     * accepts 2D points, but the base face of a prism is embedded in space, so the turn direction
     * is a cross product rather than a scalar: the polygon is convex when every turn points the
     * same way, i.e. no two cross products oppose each other.
     */
    private static @AllowNIL IExpr convexPlanarCycleQ(IAST points, EvalEngine engine) {
      int size = points.argSize();
      if (size < 3) {
        return F.NIL;
      }
      IAST reference = F.NIL;
      for (int i = 1; i <= size; i++) {
        IExpr a = points.get(i);
        IExpr b = points.get(i % size + 1);
        IExpr c = points.get((i + 1) % size + 1);
        if (!a.isList3() || !b.isList3() || !c.isList3()) {
          return F.NIL;
        }
        IAST turn = cross(difference((IAST) b, (IAST) a, engine),
            difference((IAST) c, (IAST) b, engine), engine);
        if (turn.isNIL()) {
          return F.NIL;
        }
        IExpr norm = dot(turn, turn, engine);
        if (norm.isNIL()) {
          return F.NIL;
        }
        if (norm.isZero()) {
          // three collinear corners bend neither way
          continue;
        }
        if (reference.isNIL()) {
          reference = turn;
          continue;
        }
        IExpr orientation = dot(turn, reference, engine);
        if (orientation.isNIL()) {
          return F.NIL;
        }
        if (orientation.isNegativeResult()) {
          return S.False;
        }
        if (!orientation.isPositiveResult()) {
          return F.NIL;
        }
      }
      return reference.isNIL() ? F.NIL : S.True;
    }

    private static IAST cross(IAST u, IAST v, EvalEngine engine) {
      if (u.isNIL() || v.isNIL() || u.argSize() != 3 || v.argSize() != 3) {
        return F.NIL;
      }
      return F.List( //
          engine.evaluate(F.Subtract(F.Times(u.arg2(), v.arg3()), F.Times(u.arg3(), v.arg2()))), //
          engine.evaluate(F.Subtract(F.Times(u.arg3(), v.arg1()), F.Times(u.arg1(), v.arg3()))), //
          engine.evaluate(F.Subtract(F.Times(u.arg1(), v.arg2()), F.Times(u.arg2(), v.arg1()))));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>RegionProduct(r1, r2)</code> - the Cartesian product of two regions.
   *
   * <p>
   * Only products that have a name of their own are built; anything else stays unevaluated rather
   * than inventing a representation for it.
   */
  private static class RegionProduct extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr first = MeshFunctions.normalizeRegion(ast.arg1());
      IExpr second = MeshFunctions.normalizeRegion(ast.arg2());

      IAST firstExtent = lineExtent(first);
      IAST secondExtent = lineExtent(second);

      // an interval times an interval is an axis-aligned rectangle
      if (firstExtent.isPresent() && secondExtent.isPresent()) {
        return F.binaryAST2(S.Rectangle, F.List(firstExtent.arg1(), secondExtent.arg1()), //
            F.List(firstExtent.arg2(), secondExtent.arg2()));
      }
      // a planar region extruded along an interval
      if (secondExtent.isPresent()) {
        return extrude(first, secondExtent.arg1(), secondExtent.arg2(), engine);
      }
      return F.NIL;
    }

    /**
     * The endpoints of a one-dimensional region. Both <code>Interval({a, b})</code> and a
     * <code>Line</code> between two 1-coordinate points denote the same segment.
     */
    private static IAST lineExtent(IExpr region) {
      if (region.isAST(S.Interval, 2) && region.first().isList2()) {
        return (IAST) region.first();
      }
      if (region.isAST(S.Line, 2) && region.first().isListOfLists()) {
        IAST points = (IAST) region.first();
        if (points.argSize() == 2 && points.arg1().isList1() && points.arg2().isList1()) {
          return F.List(points.arg1().first(), points.arg2().first());
        }
      }
      return F.NIL;
    }

    /** Sweep a planar region from height {@code low} to {@code high}. */
    private static @AllowNIL IExpr extrude(IExpr base, IExpr low, IExpr high, EvalEngine engine) {
      if (base.isAST(S.Disk, 2) || base.isAST(S.Disk, 3)) {
        IExpr center = base.first();
        if (!center.isList2()) {
          return F.NIL;
        }
        IExpr radius = base.isAST(S.Disk, 3) ? base.second() : F.C1;
        return F.binaryAST2(S.Cylinder, F.List( //
            F.List(center.first(), center.second(), low), //
            F.List(center.first(), center.second(), high)), radius);
      }
      IAST corners = polygonCorners(base);
      if (corners.isPresent()) {
        IASTAppendable prism = F.ListAlloc(corners.argSize() * 2);
        appendLifted(prism, corners, low);
        appendLifted(prism, corners, high);
        return F.unaryAST1(S.Prism, prism);
      }
      return F.NIL;
    }

    private static void appendLifted(IASTAppendable result, IAST corners, IExpr height) {
      for (int i = 1; i < corners.size(); i++) {
        IAST point = (IAST) corners.get(i);
        result.append(F.List(point.arg1(), point.arg2(), height));
      }
    }

    /** The 2D corner cycle of a polygonal region. {@code Triangle()} is the standard triangle. */
    private static IAST polygonCorners(IExpr region) {
      if (region.isAST(S.Triangle, 1)) {
        return F.List(F.List(F.C0, F.C0), F.List(F.C1, F.C0), F.List(F.C0, F.C1));
      }
      if (region.isAST(S.Triangle, 2) || region.isAST(S.Polygon, 2)) {
        IExpr points = region.first();
        if (points.isListOfLists() && ((IAST) points).forAll(p -> p.isList2())) {
          return (IAST) points;
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * The two opposite corners of a <code>Cuboid</code> or a <code>Rectangle</code>, or
   * <code>null</code> for another region.
   */
  private static IExpr[] boxEnds(IExpr region) {
    if (!region.isAST(S.Cuboid) && !region.isAST(S.Rectangle)
        || region.argSize() > 2 || !((IAST) region).forAll(corner -> corner.isList())) {
      return null;
    }
    final IExpr from = region.argSize() > 0 ? region.first()
        : F.constantArray(F.C0, region.isAST(S.Rectangle) ? 2 : 3);
    final IExpr to = region.argSize() == 2 ? region.second() : F.Plus(F.C1, from);
    return region.argSize() == 2 && from.argSize() != to.argSize() ? null
        : new IExpr[] {from, to};
  }

  /**
   * <code>Circumsphere(points)</code> - the sphere through <code>n + 1</code> points in
   * <code>n</code> dimensions.
   *
   * <p>
   * <code>Circumsphere(polygon)</code> - the circle through all vertices of a <code>Polygon</code>,
   * <code>Triangle</code> or <code>RegularPolygon</code> in the plane. A polygon whose vertices
   * don't lie on one circle has no circumsphere.
   *
   * <p>
   * The result is a <code>Sphere</code> in every dimension, so the circumcircle of three points in
   * the plane also comes back as <code>Sphere</code>.
   */
  private static class Circumsphere extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.RegularPolygon)) {
        RegionPrimitives.RegularPolygonSpec spec =
            RegionPrimitives.parseRegularPolygon((IAST) arg1);
        if (spec == null || !isRegularPolygonOrder(spec.n)) {
          return F.NIL;
        }
        return F.Sphere(spec.center, spec.radius);
      }
      IAST vertices = planarPolygonVertices(arg1);
      if (vertices.isPresent()) {
        int turn = sign(turn(vertices.arg1(), vertices.arg2(), vertices.arg3()), engine);
        if (turn == UNDECIDED_SIGN) {
          return F.NIL;
        }
        // three collinear vertices are on no circle
        IExpr sphere = turn == 0 ? F.NIL
            : circumsphere(F.List(vertices.arg1(), vertices.arg2(), vertices.arg3()), engine);
        if (sphere.isPresent()) {
          IExpr center = sphere.first();
          IExpr radiusSquared = squaredDistance(center, vertices.arg1(), engine);
          int i = 4;
          while (i < vertices.size() && S.PossibleZeroQ.ofQ(engine,
              F.Subtract(squaredDistance(center, vertices.get(i), engine), radiusSquared))) {
            i++;
          }
          if (i == vertices.size()) {
            return sphere;
          }
        }
        // Circumsphere does not exist for `polygon`.
        return Errors.printMessage(S.Circumsphere, "indep", F.list(S.Circumsphere, arg1), engine);
      }
      final IExpr[] box = boxEnds(arg1);
      if (box != null) {
        final IExpr diagonal = F.Subtract(box[1], box[0]);
        return engine.evaluate(F.Sphere(F.Times(F.C1D2, F.Plus(box[0], box[1])),
            F.Times(F.C1D2, F.Sqrt(F.Dot(diagonal, diagonal)))));
      }
      if (arg1.isAST(S.Simplex, 2) && arg1.first().isListOfLists()) {
        return ast.setAtCopy(1, arg1.first());
      }
      if (arg1.isAST(S.Tetrahedron)) {
        final IAST corners = RegionPrimitives.tetrahedronCorners((IAST) arg1);
        if (corners.isPresent()) {
          return ast.setAtCopy(1, corners);
        }
      }
      if (RegionPrimitives.isPlatonicSolid(arg1.head())) {
        final RegionPrimitives.SolidSpec solid = RegionPrimitives.parsePlatonicSolid((IAST) arg1);
        if (solid != null) {
          return engine.evaluate(F.Sphere(solid.center,
              F.Times(solid.edge, RegionPrimitives.platonicCircumradius(arg1.headID()))));
        }
      }
      if (!arg1.isListOfLists() || arg1.argSize() == 0) {
        // `1` is not a valid Circumsphere specification.
        return Errors.printMessage(S.Circumsphere, "spec", F.List(arg1), engine);
      }
      final IAST points = (IAST) arg1;
      final IExpr sphere = circumsphere(points, engine);
      final int dimension = points.arg1().argSize();
      if (sphere.isNIL() && points.argSize() <= dimension + 1
          && points.forAll(x -> x.argSize() == dimension)) {
        // too few or degenerate points: `1` does not exist for `2`.
        return Errors.printMessage(S.Circumsphere, "indep", F.List(S.Circumsphere, arg1), engine);
      }
      return sphere;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "spec", F.stringx(Errors.CIRCUMSPHERE_SPEC));
    }

    /**
     * The sphere through <code>n + 1</code> points in <code>n</code> dimensions.
     *
     * @return {@link F#NIL} if the points are not of that shape or if they are degenerate
     */
    private static @AllowNIL IExpr circumsphere(IAST points, EvalEngine engine) {
      int count = points.argSize();
      if (count < 2 || !points.arg1().isList()) {
        return F.NIL;
      }
      int dimension = ((IAST) points.arg1()).argSize();
      if (count != dimension + 1) {
        return F.NIL;
      }
      for (int i = 1; i < points.size(); i++) {
        if (!points.get(i).isList() || ((IAST) points.get(i)).argSize() != dimension) {
          return F.NIL;
        }
      }
      // Every point is equidistant from the centre x, so subtracting the equation for p0 from the
      // one for pi clears the quadratic term and leaves n linear equations:
      // 2*(pi - p0).x == |pi|^2 - |p0|^2
      IAST first = (IAST) points.arg1();
      IExpr firstNorm = squaredNorm(first, engine);
      IASTAppendable matrix = F.ListAlloc(dimension);
      IASTAppendable rhs = F.ListAlloc(dimension);
      for (int i = 2; i < points.size(); i++) {
        IAST point = (IAST) points.get(i);
        IASTAppendable row = F.ListAlloc(dimension);
        for (int c = 1; c <= dimension; c++) {
          row.append(F.Times(F.C2, F.Subtract(point.get(c), first.get(c))));
        }
        matrix.append(row);
        rhs.append(F.Subtract(squaredNorm(point, engine), firstNorm));
      }
      IExpr center = engine.evalQuiet(F.LinearSolve(matrix, rhs));
      if (!center.isList() || center.argSize() != dimension) {
        // degenerate: the points are collinear / coplanar and have no circumsphere
        return F.NIL;
      }
      IExpr radius = engine.evaluate(F.Simplify(F.EuclideanDistance(center, first)));
      return F.binaryAST2(S.Sphere, center, radius);
    }

    private static IExpr squaredNorm(IAST point, EvalEngine engine) {
      IASTAppendable sum = F.ast(S.Plus, point.argSize());
      for (int i = 1; i < point.size(); i++) {
        sum.append(F.Sqr(point.get(i)));
      }
      return engine.evaluate(sum);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>CircleThrough({p1, p2, p3})</code> - the circle through three points in the plane.
   *
   * <p>
   * <code>CircleThrough({p1, ...}, q)</code> and <code>CircleThrough({p1, ...}, q, r)</code> - the
   * circle with center <code>q</code> (and radius <code>r</code>) through the points; it stays
   * unevaluated if the points aren't all on that circle.
   */
  private static class CircleThrough extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr points = ast.arg1();
      if (!points.isListOfLists() || points.argSize() < 1) {
        return F.NIL;
      }
      for (IExpr point : (IAST) points) {
        if (!point.isList2()) {
          return F.NIL;
        }
      }
      if (ast.isAST1()) {
        IExpr sphere = points.argSize() == 3 ? Circumsphere.circumsphere((IAST) points, engine)
            : F.NIL;
        return sphere.isPresent() ? ((IAST) sphere).setAtCopy(0, S.Circle) : F.NIL;
      }
      IExpr center = ast.arg2();
      if (!center.isList2()) {
        return F.NIL;
      }
      IExpr radiusSquared = ast.isAST3() ? engine.evaluate(F.Sqr(ast.arg3()))
          : squaredDistance(center, points.first(), engine);
      for (IExpr point : (IAST) points) {
        if (!S.PossibleZeroQ.ofQ(engine,
            F.Subtract(squaredDistance(center, point, engine), radiusSquared))) {
          return F.NIL;
        }
      }
      IExpr radius = ast.isAST3() ? ast.arg3() : engine.evaluate(F.Sqrt(radiusSquared));
      return F.binaryAST2(S.Circle, center, radius);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   * <code>Insphere(polygon)</code> - the circle inside a <code>Polygon</code>,
   * <code>Triangle</code> or <code>RegularPolygon</code> in the plane which touches every edge.
   *
   * <p>
   * <code>Insphere({p1, p2, p3})</code> - the incircle of the triangle with these corners.
   *
   * <p>
   * Only a convex polygon whose edge lines all have the same distance from one inner point has an
   * insphere; for any other polygon a message is printed and the call stays unevaluated. A
   * <code>RegularPolygon(c, r, n)</code> with a center and a plain radius gets that message too.
   */
  private static class Insphere extends AbstractEvaluator {

    /** The sphere in a box with equal sides. */
    private static @AllowNIL IExpr cubeInsphere(IExpr[] box, EvalEngine engine) {
      final IExpr sides = engine.evaluate(F.Subtract(box[1], box[0]));
      if (!sides.isList() || !((IAST) sides)
          .forAll(side -> side.equals(sides.first()) && side.isPositiveResult())) {
        return F.NIL;
      }
      return engine.evaluate(F.Sphere(F.Times(F.C1D2, F.Plus(box[0], box[1])),
          F.Times(F.C1D2, sides.first())));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.RegularPolygon)) {
        IAST regularPolygon = (IAST) arg1;
        RegionPrimitives.RegularPolygonSpec spec =
            RegionPrimitives.parseRegularPolygon(regularPolygon);
        if (spec == null || !isRegularPolygonOrder(spec.n)) {
          return F.NIL;
        }
        if (regularPolygon.argSize() == 3 && !regularPolygon.arg2().isList()) {
          // Insphere does not exist for `polygon`.
          return Errors.printMessage(S.Insphere, "indep", F.list(S.Insphere, arg1), engine);
        }
        // the apothem of a regular n-gon is r*Cos(Pi/n)
        IExpr apothem =
            engine.evaluate(F.Simplify(F.Times(spec.radius, F.Cos(F.Divide(S.Pi, spec.n)))));
        return F.Sphere(spec.center, apothem);
      }
      IAST vertices = planarPolygonVertices(arg1);
      if (vertices.isNIL() && arg1.isListOfLists() && arg1.argSize() == 3) {
        vertices = planarPolygonVertices(F.Triangle((IAST) arg1));
      }
      if (vertices.isNIL()) {
        final IExpr[] box = boxEnds(arg1);
        if (box != null) {
          return cubeInsphere(box, engine);
        }
        final IAST corners = simplexCorners(arg1);
        if (corners.isNIL()) {
          return F.NIL;
        }
        final IExpr sphere = simplexInsphere(corners, engine);
        // Insphere does not exist for `polygon`.
        return sphere.isPresent() ? sphere
            : Errors.printMessage(S.Insphere, "indep", F.list(S.Insphere, arg1), engine);
      }
      IExpr sphere = insphere(vertices, engine);
      if (sphere == null) {
        return F.NIL;
      }
      if (sphere.isNIL()) {
        // Insphere does not exist for `polygon`.
        return Errors.printMessage(S.Insphere, "indep", F.list(S.Insphere, arg1), engine);
      }
      return sphere;
    }

    /**
     * The <code>n + 1</code> corners with <code>n >= 3</code> numeric coordinates of a list of
     * points, a <code>Simplex</code> or a <code>Tetrahedron</code>.
     */
    private static IAST simplexCorners(IExpr region) {
      IExpr points = region;
      if (region.isAST(S.Tetrahedron)) {
        points = RegionPrimitives.tetrahedronCorners((IAST) region);
      } else if (region.isAST(S.Simplex, 2)) {
        points = region.first();
      }
      if (!points.isListOfLists() || points.argSize() < 4) {
        return F.NIL;
      }
      final int dimension = points.argSize() - 1;
      final IAST corners = (IAST) points;
      return corners.forAll(point -> point.argSize() == dimension
          && ((IAST) point).forAll(x -> x.isNumericFunction())) ? corners : F.NIL;
    }

    /**
     * The sphere inside a simplex. Its center is the mean of the corners weighted by the content of
     * the opposite faces, its radius is <code>n</code> times the content of the simplex divided by
     * the one of all faces.
     *
     * @return {@link F#NIL} if the corners lie in a hyperplane
     */
    private static @AllowNIL IExpr simplexInsphere(IAST corners, EvalEngine engine) {
      final int size = corners.argSize();
      final IExpr determinant = engine.evaluate(F.Det(edgesFrom(corners, 1, 0)));
      if (S.PossibleZeroQ.ofQ(engine, determinant)) {
        return F.NIL;
      }
      // (n-1)! times the content of a face is the root of the Gram determinant of its edges
      final IASTAppendable contents = F.ListAlloc(size + 1);
      for (int i = 1; i <= size; i++) {
        final IExpr edges = engine.evaluate(edgesFrom(corners, i == 1 ? 2 : 1, i));
        contents.append(F.Sqrt(F.Det(LinearAlgebraUtil.dotTogether(engine, edges,
            F.Transpose(edges)))));
      }
      contents.append(F.Abs(determinant));
      final IAST scaled = withoutCommonFactor((IAST) engine.evaluate(contents), engine);
      final IASTAppendable center = F.PlusAlloc(size);
      final IASTAppendable sum = F.PlusAlloc(size);
      for (int i = 1; i <= size; i++) {
        sum.append(scaled.get(i));
        center.append(F.Times(scaled.get(i), corners.get(i)));
      }
      final IExpr total = engine.evaluate(sum);
      return engine
          .evaluate(F.Sphere(F.Divide(center, total), F.Divide(scaled.last(), total)));
    }

    /** The numbers <code>q*Sqrt(r)</code> divided by the common factor of the rational parts. */
    private static IAST withoutCommonFactor(IAST numbers, EvalEngine engine) {
      final IASTAppendable gcd = F.ast(S.GCD, numbers.argSize());
      for (IExpr x : numbers) {
        final IExpr factor = x.isTimes() ? x.first() : x;
        gcd.append(factor.isRational() ? factor : F.C1);
      }
      return numbers.has(IExpr::isInexactNumber, false) ? numbers
          : (IAST) engine.evaluate(F.Divide(numbers, gcd));
    }

    /** The vectors from one corner to all others, without the corner <code>omit</code>. */
    private static IAST edgesFrom(IAST corners, int from, int omit) {
      final IASTAppendable edges = F.ListAlloc(corners.argSize());
      for (int i = 1; i < corners.size(); i++) {
        if (i != from && i != omit) {
          edges.append(F.Subtract(corners.get(i), corners.get(from)));
        }
      }
      return edges;
    }

    /**
     * The incircle of a convex polygon in the plane.
     *
     * @param vertices at least three numeric points in the plane
     * @return {@link F#NIL} if the polygon is not strictly convex or no inner point has the same
     *         distance from all edge lines, <code>null</code> if a sign can't be decided
     */
    private static @AllowNIL IExpr insphere(IAST vertices, EvalEngine engine) {
      final int n = vertices.argSize();
      // twice the signed area gives the orientation
      IASTAppendable doubleArea = F.PlusAlloc(n);
      for (int i = 1; i <= n; i++) {
        doubleArea.append(cross(vertices.get(i), vertices.get(i % n + 1)));
      }
      int orientation = sign(doubleArea, engine);
      if (orientation == UNDECIDED_SIGN) {
        return null;
      }
      if (orientation == 0) {
        return F.NIL;
      }
      for (int i = 1; i <= n; i++) {
        int turn = sign(
            turn(vertices.get(i), vertices.get(i % n + 1), vertices.get((i + 1) % n + 1)), engine);
        if (turn == UNDECIDED_SIGN) {
          return null;
        }
        if (turn != orientation) {
          // not strictly convex
          return F.NIL;
        }
      }
      if (n == 3) {
        // the incenter is the mean of the corners weighted by the lengths of the opposite sides
        IExpr p1 = vertices.arg1();
        IExpr p2 = vertices.arg2();
        IExpr p3 = vertices.arg3();
        IExpr a = F.EuclideanDistance(p2, p3);
        IExpr b = F.EuclideanDistance(p3, p1);
        IExpr c = F.EuclideanDistance(p1, p2);
        IExpr perimeter = F.Plus(a, b, c);
        IExpr center = engine.evaluate(F.Simplify(
            F.Divide(F.Plus(F.Times(a, p1), F.Times(b, p2), F.Times(c, p3)), perimeter)));
        IExpr radius = engine.evaluate(F.Simplify(F.Divide(F.Abs(doubleArea), perimeter)));
        return F.Sphere(center, radius);
      }
      // the signed distance of {x, y} from the line of edge i is u_i.{x, y} - u_i.v_i with the
      // inward unit normal u_i; the first three edges determine the point at distance r from them
      IAST[] normals = new IAST[n + 1];
      IExpr[] offsets = new IExpr[n + 1];
      for (int i = 1; i <= n; i++) {
        IAST a = (IAST) vertices.get(i);
        IAST b = (IAST) vertices.get(i % n + 1);
        IExpr dx = F.Subtract(b.arg1(), a.arg1());
        IExpr dy = F.Subtract(b.arg2(), a.arg2());
        IExpr length = F.Sqrt(F.Plus(F.Sqr(dx), F.Sqr(dy)));
        IAST normal = orientation > 0 //
            ? F.List(F.Divide(F.Negate(dy), length), F.Divide(dx, length))
            : F.List(F.Divide(dy, length), F.Divide(F.Negate(dx), length));
        normals[i] = (IAST) engine.evaluate(normal);
        offsets[i] = engine.evaluate(F.Dot(normals[i], a));
      }
      IASTAppendable matrix = F.ListAlloc(3);
      IASTAppendable rhs = F.ListAlloc(3);
      for (int i = 1; i <= 3; i++) {
        matrix.append(F.List(normals[i].arg1(), normals[i].arg2(), F.CN1));
        rhs.append(offsets[i]);
      }
      IExpr solution = S.LinearSolve.ofNIL(engine, matrix, rhs);
      if (!solution.isList() || solution.argSize() != 3) {
        return F.NIL;
      }
      IExpr x = engine.evaluate(F.Simplify(solution.first()));
      IExpr y = engine.evaluate(F.Simplify(solution.second()));
      IExpr r = engine.evaluate(F.Simplify(((IAST) solution).arg3()));
      int radiusSign = sign(r, engine);
      if (radiusSign == UNDECIDED_SIGN) {
        return null;
      }
      if (radiusSign <= 0) {
        return F.NIL;
      }
      for (int i = 4; i <= n; i++) {
        IExpr distance = F.Plus(F.Times(normals[i].arg1(), x), F.Times(normals[i].arg2(), y),
            F.Negate(offsets[i]), F.Negate(r));
        if (!S.PossibleZeroQ.ofQ(engine, distance)) {
          return F.NIL;
        }
      }
      return F.Sphere(F.List(x, y), r);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>true</code> if <code>n</code> is an integer number of vertices of a regular polygon. */
  private static boolean isRegularPolygonOrder(IExpr n) {
    return n.isInteger() && ((IInteger) n).isGT(F.C2);
  }

  /**
   * The vertices of a <code>Polygon(points)</code> or <code>Triangle(points)</code> in the plane
   * with numeric coordinates.
   *
   * @return {@link F#NIL} for any other expression
   */
  private static IAST planarPolygonVertices(IExpr region) {
    IExpr points;
    if (region.isAST(S.Triangle, 1)) {
      points = F.List(F.CListC0C0, F.List(F.C1, F.C0), F.List(F.C0, F.C1));
    } else if (region.isAST(S.Triangle, 2) || region.isAST(S.Polygon, 2)) {
      points = region.first();
    } else {
      return F.NIL;
    }
    if (!points.isListOfLists() || points.argSize() < 3
        || (region.isAST(S.Triangle) && points.argSize() != 3)) {
      return F.NIL;
    }
    IAST list = (IAST) points;
    for (int i = 1; i < list.size(); i++) {
      IExpr point = list.get(i);
      if (point.argSize() != 2 || !point.first().isNumericFunction()
          || !point.second().isNumericFunction()) {
        return F.NIL;
      }
    }
    return list;
  }

  private static IExpr squaredDistance(IExpr p, IExpr q, EvalEngine engine) {
    return engine.evaluate(F.Plus(F.Sqr(F.Subtract(p.first(), q.first())),
        F.Sqr(F.Subtract(p.second(), q.second()))));
  }

  /**
   * <code>PolyhedronData("name", "property")</code> - properties of a named polyhedron;
   * <code>PolyhedronData(class, "property")</code> the list of the property of the members of a
   * class like <code>"Platonic"</code> or <code>"Antiprism"</code>, in the order
   * <code>PolyhedronData(class)</code> gives them.
   *
   * <p>
   * The combinatorics are <b>derived</b>, not tabulated: vertices come from their coordinate
   * definition, edges are the shortest vertex pairs, and faces follow from those. Only the scalar
   * properties that have no such derivation (exact volumes, circumradii) are listed, and a property
   * that has not been entered returns <code>Missing(NotAvailable)</code> rather than a guess.
   *
   * <p>
   * A question this function does not understand at all - a property which is not in
   * {@link PolyhedronData#PROPERTIES}, a solid which is not in {@link PolyhedronData#SOLIDS} - is
   * no answer rather than missing data: the call stays unevaluated, with a message for the
   * property. That is what {@link org.matheclipse.core.reflection.system.EntityValue} needs to tell
   * an unknown solid from an unknown property, and it is what the reference implementation does.
   */
  private static class PolyhedronData extends AbstractEvaluator {

    /** The entity type these solids belong to: <code>Entity("Polyhedron", name)</code>. */
    static final String POLYHEDRON = "Polyhedron";

    private static final double GOLDEN = (1.0 + Math.sqrt(5.0)) / 2.0;

    /** Squared-distance slack when deciding which vertices are nearest neighbours. */
    private static final double TOLERANCE = 1.0e-6;

    /**
     * The solids this table knows anything at all about, in the order <code>PolyhedronData()</code>
     * reports them. A name which is not here is no solid of ours: the call stays unevaluated, which
     * is what lets {@link org.matheclipse.core.reflection.system.EntityValue} tell an unknown solid
     * from an unknown property.
     */
    private static final String[] SOLIDS = {"Cube", "Cuboctahedron", "Dodecahedron",
        "Icosahedron", "Icosidodecahedron", "Octahedron", "RhombicDodecahedron",
        "RhombicTriacontahedron", "SquarePyramid", "Tetrahedron", "TruncatedIcosahedron"};

    /** The five regular convex solids: <code>PolyhedronData("Platonic")</code>. */
    private static final String[] PLATONIC =
        {"Cube", "Dodecahedron", "Icosahedron", "Octahedron", "Tetrahedron"};

    /**
     * The convex solids of {@link #SOLIDS} whose vertices are known here:
     * <code>PolyhedronData("Convex")</code>.
     */
    private static final String[] CONVEX = {"Cube", "Cuboctahedron", "Dodecahedron",
        "Icosahedron", "Icosidodecahedron", "Octahedron", "RhombicDodecahedron", "SquarePyramid",
        "Tetrahedron", "TruncatedIcosahedron"};

    /** The families <code>{"Antiprism", n}</code>, ... of solids with unit edges. */
    private static final String ANTIPRISM = "Antiprism";
    private static final String PRISM = "Prism";
    private static final String PYRAMID = "Pyramid";
    private static final String DIPYRAMID = "Dipyramid";

    /**
     * The properties one solid answers for, in the order <code>PolyhedronData("Properties")</code>
     * reports them. The switch below reads from this array, so the two cannot drift apart; a
     * property which is not here is not a question this function understands.
     */
    private static final String[] PROPERTIES = {"Circumradius", "Dual", "EdgeCount",
        "EdgeIndices", "Edges", "FaceCount", "FaceCountRules", "FaceIndices", "Faces", "Image",
        "Name", "NetCoordinates", "NetFaceIndices", "NetFaces", "NetGraph", "NetImage",
        "SkeletonImage", "StandardName", "SurfaceArea", "VertexCoordinates", "VertexCount",
        "Volume"};

    /**
     * The dual of each named solid whose dual is known here, both ways round. The tetrahedron is
     * its own dual.
     */
    private static final String[][] DUALS = {{"Cube", "Octahedron"},
        {"Dodecahedron", "Icosahedron"}, {"Cuboctahedron", "RhombicDodecahedron"},
        {"Icosidodecahedron", "RhombicTriacontahedron"},
        {"TruncatedIcosahedron", "PentakisDodecahedron"}, {"Tetrahedron", "Tetrahedron"}};

    /** The largest <code>n</code> of the prisms and antiprisms <code>{"Prism", n}</code>, ... */
    private static final int MAX_PRISM_SIDES = 10;

    /** The adjectives of the regular <code>n</code>-gons, <code>n = 3, ..., 10</code>. */
    private static final String[] POLYGON_ADJECTIVES = {"triangular", "square", "pentagonal",
        "hexagonal", "heptagonal", "octagonal", "nonagonal", "decagonal"};

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0() || (ast.isAST1() && ast.arg1() == S.All)) {
        return entities();
      }
      if (ast.isAST1() && ast.arg1().isInteger() && ast.arg1().isPositive()) {
        return withFaceCount(ast.arg1().toIntDefault());
      }
      IExpr arg1 = Entities.nameOf(ast.arg1(), POLYHEDRON);
      if (ast.argSize() == 3) {
        return dualName(ast, arg1);
      }
      if (arg1.isList2() && arg1.first().isString() && arg1.second().isInteger()) {
        return family(ast, arg1.first().toString(), arg1.second().toIntDefault(), engine);
      }
      if (!arg1.isString()) {
        return F.NIL;
      }
      String name = arg1.toString();
      if (ast.isAST1()) {
        switch (name) {
          case "Properties":
            // the properties of the nets are not listed
            return names(java.util.Arrays.stream(PROPERTIES)
                .filter(p -> !p.startsWith("Net")).toArray(String[]::new));
          case "Platonic":
            return names(PLATONIC);
          case "Convex":
            return names(CONVEX);
          case PRISM:
            // {"Prism", 4} is the cube
            return familyMembers(PRISM, 4, "Cube", true);
          case ANTIPRISM:
            // {"Antiprism", 3} is the octahedron
            return familyMembers(ANTIPRISM, 3, "Octahedron", false);
          default:
            break;
        }
      } else if (ast.isAST2() && isClass(name)) {
        // a property of a class is the list of the property of its members
        IExpr members = engine.evaluate(F.unaryAST1(S.PolyhedronData, arg1));
        if (members.isList()) {
          return ((IAST) members).map(member -> engine.evaluate(F.binaryAST2(S.PolyhedronData,
              member, ast.arg2())), 1);
        }
        return F.NIL;
      }
      if (!isKnown(name)) {
        return F.NIL;
      }
      if ("SquarePyramid".equals(name)) {
        return family(ast, PYRAMID, 4, engine);
      }
      if (ast.isAST1()) {
        return graphics(name);
      }
      IExpr propertySpec = Entities.propertyOf(ast.arg2(), POLYHEDRON);
      if (!propertySpec.isString()) {
        return F.NIL;
      }
      String property = propertySpec.toString();
      if (!isProperty(property)) {
        // `1` is not a known property or size specification for `2`.
        return Errors.printMessage(S.PolyhedronData, "notprop",
            F.List(propertySpec, S.PolyhedronData), engine);
      }
      switch (property) {
        case "Volume":
          return volume(name);
        case "Circumradius":
          return circumradius(name);
        case "Name":
          return F.stringx(displayName(name));
        case "StandardName":
          return F.stringx(name);
        case "Image":
          return graphics(name);
        default:
          break;
      }
      double[][] vertices = vertices(name);
      if (vertices == null) {
        return F.Missing(S.NotAvailable);
      }
      List<int[]> faces = faces(name, vertices);
      if (faces == null) {
        return F.Missing(S.NotAvailable);
      }
      return combinatorialProperty(property, exactVertices(name), vertices, faces);
    }

    /** Whether a name is one of the classes <code>PolyhedronData(class)</code> lists. */
    private static boolean isClass(String name) {
      switch (name) {
        case "Platonic":
        case "Convex":
        case PRISM:
        case ANTIPRISM:
          return true;
        default:
          return false;
      }
    }

    /**
     * <code>PolyhedronData()</code>: the named solids and the members <code>{kind, n}</code> of the
     * families which have no name of their own here, sorted by their names. The square pyramid is
     * listed as <code>{"Pyramid", 4}</code>.
     */
    private static IAST entities() {
      List<IExpr> entities = new ArrayList<IExpr>();
      for (String solid : SOLIDS) {
        if (!"SquarePyramid".equals(solid)) {
          entities.add(F.stringx(solid));
        }
      }
      for (int n = 3; n <= MAX_PRISM_SIDES; n++) {
        if (n != 3) {
          entities.add(F.list(F.stringx(ANTIPRISM), F.ZZ(n)));
        }
        if (n != 4) {
          entities.add(F.list(F.stringx(PRISM), F.ZZ(n)));
        }
        if (n == 4 || n == 5) {
          entities.add(F.list(F.stringx(PYRAMID), F.ZZ(n)));
        }
      }
      entities.sort(Comparator.comparing((IExpr e) -> (e.isList() ? e.first() : e).toString(),
          String.CASE_INSENSITIVE_ORDER)
          .thenComparingInt(e -> e.isList() ? e.second().toIntDefault() : 0));
      return F.ListAlloc(entities);
    }

    /**
     * <code>PolyhedronData(f)</code>: the solids of {@link #entities()} with <code>f</code> faces,
     * <code>{}</code> if there is none.
     */
    private static IExpr withFaceCount(int faceCount) {
      IASTAppendable result = F.ListAlloc();
      if (faceCount < 4) {
        return result;
      }
      for (IExpr entity : entities()) {
        if (faceCount(entity) == faceCount) {
          result.append(entity);
        }
      }
      return result;
    }

    /** The number of faces of an entry of {@link #entities()}, or -1 if it is not known. */
    private static int faceCount(IExpr entity) {
      if (entity.isList()) {
        int n = entity.second().toIntDefault();
        switch (entity.first().toString()) {
          case ANTIPRISM:
            return 2 * n + 2;
          case PRISM:
            return n + 2;
          default:
            return n + 1;
        }
      }
      String name = entity.toString();
      double[][] vertices = vertices(name);
      List<int[]> faces = vertices == null ? null : faces(name, vertices);
      return faces == null ? -1 : faces.size();
    }

    /**
     * A property of a solid which follows from its vertices and its faces.
     *
     * @param exact the exact vertex coordinates
     * @param vertices the same coordinates as machine numbers
     * @param faces the faces as 0-based vertex index cycles
     */
    private static IExpr combinatorialProperty(String property, IExpr exact, double[][] vertices,
        List<int[]> faces) {
      switch (property) {
        case "VertexCount":
          return F.ZZ(vertices.length);
        case "VertexCoordinates":
          return exact;
        case "FaceCount":
          return F.ZZ(faces.size());
        case "EdgeCount":
          return F.ZZ(edgeIndices(faces).argSize());
        case "Edges":
        case "EdgeIndices":
          return edgeIndices(faces);
        case "FaceIndices":
          return faceIndices(faces);
        case "FaceCountRules":
          return faceCountRules(faces);
        case "SurfaceArea":
          return surfaceArea(exact, vertices, faces);
        case "Faces":
          return facesComplex(exact, faces);
        case "Image":
          return F.Graphics3D(facesComplex(exact, faces));
        case "Dual":
          return dualGraphics(exact, vertices, faces);
        case "SkeletonImage":
          return skeletonImage(vertices, faces);
        case "NetFaces":
          return netFaces(vertices, faces);
        case "NetCoordinates": {
          IExpr net = netFaces(vertices, faces);
          return net.isAST(S.GraphicsComplex, 3) ? net.first() : net;
        }
        case "NetFaceIndices": {
          // the faces of the net as lists of indices into "NetCoordinates"
          IExpr net = netFaces(vertices, faces);
          return net.isAST(S.GraphicsComplex, 3) && net.second().isAST(S.Polygon, 2)
              ? net.second().first()
              : net;
        }
        case "NetGraph":
          return netGraph(vertices, faces);
        case "NetImage": {
          IExpr net = netFaces(vertices, faces);
          if (!net.isAST(S.GraphicsComplex, 3)) {
            return net;
          }
          // the faces filled, with their edges drawn
          return F.Graphics(F.GraphicsComplex(net.first(),
              F.List(F.EdgeForm(F.GrayLevel(F.C0)), F.RGBColor(1.0, 0.8, 0.5),
                  net.second())));
        }
        default:
          return F.Missing(S.NotAvailable);
      }
    }

    /**
     * <code>"SkeletonImage"</code>: the vertices and edges drawn flat, as the Schlegel diagram seen
     * through the largest face.
     */
    private static IExpr skeletonImage(double[][] vertices, List<int[]> faces) {
      double[][] points = PolyhedronLayouts.schlegel(vertices, faces);
      IAST indices = F.mapRange(1, vertices.length + 1, i -> F.ZZ(i));
      return F.Graphics(F.GraphicsComplex(points2D(points),
          F.List(F.Line(edgeIndices(faces)), F.Point(indices))));
    }

    /**
     * <code>"NetFaces"</code>: the surface unfolded into the plane, the faces in their usual order
     * as polygons over the points of the unfolding; <code>Missing(NotAvailable)</code> when no
     * unfolding without overlapping faces was found.
     */
    private static IExpr netFaces(double[][] vertices, List<int[]> faces) {
      PolyhedronLayouts.Net net = PolyhedronLayouts.unfold(vertices, faces);
      if (net == null) {
        return F.Missing(S.NotAvailable);
      }
      return F.GraphicsComplex(points2D(net.points), F.Polygon(faceIndices(net.faces)));
    }

    /**
     * <code>"NetGraph"</code>: the points of the unfolding as vertices, joined by the edges of its
     * faces, and drawn where they lie in the unfolding.
     */
    private static IExpr netGraph(double[][] vertices, List<int[]> faces) {
      PolyhedronLayouts.Net net = PolyhedronLayouts.unfold(vertices, faces);
      if (net == null) {
        return F.Missing(S.NotAvailable);
      }
      java.util.Set<Long> seen = new java.util.HashSet<Long>();
      IASTAppendable edges = F.ListAlloc();
      for (int[] face : net.faces) {
        for (int k = 0; k < face.length; k++) {
          int a = face[k];
          int b = face[(k + 1) % face.length];
          long key = Math.min(a, b) * (long) net.points.length + Math.max(a, b);
          if (a != b && seen.add(key)) {
            edges.append(F.UndirectedEdge(F.ZZ(Math.min(a, b) + 1), F.ZZ(Math.max(a, b) + 1)));
          }
        }
      }
      IAST vertexList = F.mapRange(1, net.points.length + 1, i -> F.ZZ(i));
      return F.Graph(vertexList, edges, F.Rule(S.VertexCoordinates, points2D(net.points)));
    }

    /** The points as machine numbers, rounding-off noise next to 0 taken away. */
    private static IAST points2D(double[][] points) {
      return F.mapRange(0, points.length,
          i -> F.List(F.num(chopped(points[i][0])), F.num(chopped(points[i][1]))));
    }

    private static double chopped(double value) {
      return Math.abs(value) < 1.0e-12 ? 0.0 : value;
    }

    /**
     * <code>PolyhedronData(solid, "Dual", "Name")</code>: the name of the dual solid, or
     * <code>Missing(NotAvailable)</code> when it has no name here. Any other three-argument form
     * stays unevaluated.
     */
    private static @AllowNIL IExpr dualName(IAST ast, IExpr solid) {
      IExpr propertySpec = Entities.propertyOf(ast.arg2(), POLYHEDRON);
      if (!propertySpec.isString("Dual") || !ast.arg3().isString("Name")) {
        return F.NIL;
      }
      if (solid.isList2() && solid.first().isString() && solid.second().isInteger()) {
        String kind = solid.first().toString();
        int n = solid.second().toIntDefault();
        boolean cone = PYRAMID.equals(kind) || DIPYRAMID.equals(kind);
        if (!(ANTIPRISM.equals(kind) || PRISM.equals(kind) || cone) || n < 3
            || n > MAX_PRISM_SIDES || (cone && n > 5)) {
          return F.NIL;
        }
        if (PRISM.equals(kind) && n == 4) {
          return dual("Cube");
        }
        if (ANTIPRISM.equals(kind) && n == 3) {
          return dual("Octahedron");
        }
        return familyDual(solid, kind, n);
      }
      if (!solid.isString() || !isKnown(solid.toString())) {
        return F.NIL;
      }
      return "SquarePyramid".equals(solid.toString()) ? solid : dual(solid.toString());
    }

    /**
     * <code>"Dual"</code>: the polar reciprocal of the solid in the sphere about the centre
     * <code>c</code> of its vertices through the midpoints of its edges, so that the edges of the
     * solid and of its dual touch that sphere at the same points. Where the edge midpoints are not
     * all equally far from <code>c</code>, the mean of their squared distances <code>r^2</code>
     * is used. The plane of a face, <code>N.(x - c) = D</code>, becomes the vertex
     * <code>c + r^2 N/D</code> of the dual, so the coordinates stay exact; each vertex of the solid
     * becomes a face of the dual, through the vertices of the faces around it.
     *
     * @param exact the exact vertex coordinates
     * @param vertices the same coordinates as machine numbers
     * @param faces the faces as 0-based vertex index cycles, counterclockwise seen from outside
     */
    /** The time, in milliseconds, the simplification of the vertices of a dual may take. */
    private static final long DUAL_SIMPLIFY_MILLIS = 1500L;

    private static IExpr dualGraphics(IExpr exact, double[][] vertices, List<int[]> faces) {
      if (!exact.isList()) {
        return F.Missing(S.NotAvailable);
      }
      EvalEngine engine = EvalEngine.get();
      IAST points = (IAST) exact;
      IExpr centre = engine.evaluate(F.Mean(points));
      IASTAppendable dualExact = F.ListAlloc(faces.size());
      double[][] dualVertices = new double[faces.size()][];
      double[] numericCentre = new double[3];
      for (double[] vertex : vertices) {
        for (int c = 0; c < 3; c++) {
          numericCentre[c] += vertex[c] / vertices.length;
        }
      }
      IExpr radiusSquared = midsphereRadiusSquared(points, centre, vertices, numericCentre, faces);
      double numericRadiusSquared = engine.evalDouble(radiusSquared);
      // the simplification of the vertices shares one time budget; a vertex whose turn comes
      // after the budget is spent keeps the exact form it was computed in
      final long simplifyUntil = System.currentTimeMillis() + DUAL_SIMPLIFY_MILLIS;
      for (int f = 0; f < faces.size(); f++) {
        int[] face = faces.get(f);
        IExpr p0 = F.Subtract(points.get(face[0] + 1), centre);
        IExpr p1 = F.Subtract(points.get(face[1] + 1), centre);
        IExpr p2 = F.Subtract(points.get(face[2] + 1), centre);
        IExpr normal = F.Cross(F.Subtract(p1, p0), F.Subtract(p2, p0));
        IExpr pole = F.Times(radiusSquared, F.Divide(normal, F.Dot(normal, p0)));
        IExpr vertex = engine.evaluate(F.Plus(centre, pole));
        final long left = simplifyUntil - System.currentTimeMillis();
        if (left > 0L) {
          // a share of what is left for each remaining vertex
          final IExpr simplified =
              TimeLimits.evaluateOrNil(F.Simplify(vertex), Math.max(1L, left / (faces.size() - f)));
          if (simplified.isPresent()) {
            vertex = simplified;
          }
        }
        dualExact.append(vertex);
        double[] p = subtract(vertices[face[0]], numericCentre);
        double[] n = cross(subtract(vertices[face[1]], vertices[face[0]]),
            subtract(vertices[face[2]], vertices[face[0]]));
        double offset = dotProduct(n, p);
        dualVertices[f] = new double[3];
        for (int c = 0; c < 3; c++) {
          dualVertices[f][c] = numericCentre[c] + numericRadiusSquared * n[c] / offset;
        }
      }
      List<int[]> dualFaces = new ArrayList<int[]>(vertices.length);
      for (int v = 0; v < vertices.length; v++) {
        List<Integer> around = new ArrayList<Integer>();
        for (int f = 0; f < faces.size(); f++) {
          for (int index : faces.get(f)) {
            if (index == v) {
              around.add(Integer.valueOf(f));
              break;
            }
          }
        }
        int[] face = new int[around.size()];
        for (int k = 0; k < face.length; k++) {
          face[k] = around.get(k).intValue();
        }
        dualFaces.add(sortAround(dualVertices, face, centroid(dualVertices, face),
            subtract(vertices[v], numericCentre)));
      }
      return F.Graphics3D(facesComplex(dualExact, dualFaces));
    }

    /**
     * The squared distance of the edge midpoints from <code>centre</code>, exactly: that of the
     * first edge where all are equally far, otherwise the mean over the edges.
     */
    private static IExpr midsphereRadiusSquared(IAST points, IExpr centre, double[][] vertices,
        double[] numericCentre, List<int[]> faces) {
      IAST edges = edgeIndices(faces);
      double smallest = Double.MAX_VALUE;
      double largest = 0.0;
      IASTAppendable squares = F.ListAlloc(edges.argSize());
      for (IExpr edge : edges) {
        int a = edge.first().toIntDefault();
        int b = edge.second().toIntDefault();
        double[] middle = along(vertices[a - 1], vertices[b - 1], 0.5);
        double distance = squaredDistance(middle, numericCentre);
        smallest = Math.min(smallest, distance);
        largest = Math.max(largest, distance);
        IExpr offset = F.Subtract(F.Times(F.C1D2, F.Plus(points.get(a), points.get(b))), centre);
        squares.append(F.Dot(offset, offset));
      }
      EvalEngine engine = EvalEngine.get();
      if (largest - smallest < TOLERANCE) {
        return engine.evaluate(F.Simplify(squares.arg1()));
      }
      return engine.evaluate(F.Simplify(F.Mean(squares)));
    }

    /**
     * The name of the dual of a named solid, or <code>Missing(NotAvailable)</code> when the dual
     * has no name here.
     */
    private static IExpr dual(String name) {
      for (String[] pair : DUALS) {
        if (pair[0].equals(name)) {
          return F.stringx(pair[1]);
        }
        if (pair[1].equals(name)) {
          return F.stringx(pair[0]);
        }
      }
      return F.Missing(S.NotAvailable);
    }

    /**
     * The name of the dual of a member of a family: a pyramid is its own dual, the prisms and the
     * dipyramids are dual to each other (the square dipyramid is the octahedron, whose dual is the
     * cube), and the duals of the antiprisms, the trapezohedra, have no name here.
     */
    private static IExpr familyDual(IExpr spec, String kind, int n) {
      switch (kind) {
        case PYRAMID:
          return spec;
        case PRISM:
          return F.list(F.stringx(DIPYRAMID), F.ZZ(n));
        case DIPYRAMID:
          return n == 4 ? F.stringx("Cube") : F.list(F.stringx(PRISM), F.ZZ(n));
        default:
          return F.Missing(S.NotAvailable);
      }
    }

    /**
     * <code>PolyhedronData({family, n})</code> and <code>PolyhedronData({family, n}, property)</code>
     * for the solids with unit edges around a regular <code>n</code>-gon: the
     * <code>"Prism"</code> and the <code>"Antiprism"</code> with the two <code>n</code>-gons at
     * <code>z = -h/2</code> and <code>z = h/2</code>, the <code>"Pyramid"</code> with its apex
     * (vertex 1) above the <code>n</code>-gon in the plane <code>z = 0</code>, and the
     * <code>"Dipyramid"</code> with the apexes below and above (vertices 1 and 2) the
     * <code>n</code>-gon in the plane <code>z = 0</code>. Pyramids and dipyramids with unit edges
     * exist for <code>n = 3, 4, 5</code> only, prisms and antiprisms are known for <code>n &lt;=
     * 10</code>; other families stay unevaluated.
     *
     * <p>
     * The prism <code>{"Prism", 4}</code> is the <code>"Cube"</code> and the antiprism
     * <code>{"Antiprism", 3}</code> the <code>"Octahedron"</code>, which answer for them. The
     * other prisms and antiprisms have the vertices of the top <code>n</code>-gon at the angles
     * <code>2 k Pi / n</code> (those of an antiprism's bottom <code>n</code>-gon are turned by
     * <code>Pi / n</code>) numbered in the canonical order of their coordinates. Their faces are the
     * bottom and the top <code>n</code>-gon and then the lateral faces.
     */
    private static @AllowNIL IExpr family(final IAST ast, String kind, int n, EvalEngine engine) {
      boolean cone = PYRAMID.equals(kind) || DIPYRAMID.equals(kind);
      if (!(ANTIPRISM.equals(kind) || PRISM.equals(kind) || cone) || n < 3
          || n > MAX_PRISM_SIDES || (cone && n > 5)) {
        return F.NIL;
      }
      if ((PRISM.equals(kind) && n == 4) || (ANTIPRISM.equals(kind) && n == 3)) {
        // the degenerate members are the solids of their own name
        return engine.evaluate(ast.setAtCopy(1, F.stringx(n == 4 ? "Cube" : "Octahedron")));
      }
      String property = null;
      if (ast.argSize() >= 2) {
        IExpr propertySpec = Entities.propertyOf(ast.arg2(), POLYHEDRON);
        if (!propertySpec.isString()) {
          return F.NIL;
        }
        property = propertySpec.toString();
        if (!isProperty(property)) {
          // `1` is not a known property or size specification for `2`.
          return Errors.printMessage(S.PolyhedronData, "notprop",
              F.List(propertySpec, S.PolyhedronData), engine);
        }
        if ("Name".equals(property) || "StandardName".equals(property)) {
          return familyName(kind, n, "StandardName".equals(property));
        }
      }
      final IExpr piOverN = F.Divide(S.Pi, F.ZZ(n));
      // the circumradius of the n-gon with unit sides
      final IExpr radius = F.Divide(F.C1, F.Times(F.C2, F.Sin(piOverN)));
      // the area of the n-gon
      final IExpr area = F.Divide(F.ZZ(n), F.Times(F.C4, F.Tan(piOverN)));
      IASTAppendable exact = F.ListAlloc();
      List<int[]> faces = new ArrayList<int[]>();
      IExpr volume;
      switch (kind) {
        case ANTIPRISM: {
          // a lateral edge from (R, 0, h/2) to (R Cos(Pi/n), R Sin(Pi/n), -h/2) has length 1
          IExpr height = F.Sqrt(F.Subtract(F.C1,
              F.Divide(F.C1, F.Times(F.C2, F.Plus(F.C1, F.Cos(piOverN))))));
          // the bottom n-gon (vertices 0, ..., n-1) is turned by Pi/n against the top one
          ring(exact, n, radius, 1, F.Times(F.CN1D2, height));
          ring(exact, n, radius, 0, F.Times(F.C1D2, height));
          faces.add(reversedRing(0, n));
          faces.add(ring(n, n));
          // the triangles on an edge of the top and then those on an edge of the bottom n-gon
          for (int k = 0; k < n; k++) {
            int next = (k + 1) % n;
            faces.add(new int[] {k, n + next, n + k});
          }
          for (int k = 0; k < n; k++) {
            int next = (k + 1) % n;
            faces.add(new int[] {k, next, n + next});
          }
          // the prismatoid formula; the middle section is the regular 2n-gon through the
          // midpoints of the lateral edges
          IExpr middle = F.Times(F.ZZ(n), F.Sqr(radius),
              F.Sqr(F.Cos(F.Divide(S.Pi, F.ZZ(2 * n)))), F.Sin(piOverN));
          volume = F.Times(F.Divide(height, F.C6),
              F.Plus(F.Times(F.C2, area), F.Times(F.C4, middle)));
          break;
        }
        case PRISM: {
          ring(exact, n, radius, 0, F.CN1D2);
          ring(exact, n, radius, 0, F.C1D2);
          faces.add(reversedRing(0, n));
          faces.add(ring(n, n));
          for (int k = 0; k < n; k++) {
            int next = (k + 1) % n;
            faces.add(new int[] {k, next, n + next, n + k});
          }
          volume = area;
          break;
        }
        default: {
          // the lateral edges from the apexes at the height h to the n-gon have length 1
          IExpr height = F.Sqrt(F.Subtract(F.C1, F.Sqr(radius)));
          boolean pyramid = PYRAMID.equals(kind);
          int apexes = pyramid ? 1 : 2;
          if (!pyramid) {
            exact.append(F.List(F.C0, F.C0, F.Negate(height)));
          }
          exact.append(F.List(F.C0, F.C0, height));
          ring(exact, n, radius, 1, F.C0);
          if (pyramid) {
            faces.add(reversedRing(apexes, n));
          }
          int top = apexes - 1;
          for (int k = 0; k < n; k++) {
            int next = (k + 1) % n;
            faces.add(new int[] {apexes + k, apexes + next, top});
            if (!pyramid) {
              faces.add(new int[] {apexes + next, apexes + k, 0});
            }
          }
          volume = F.Times(F.ZZ(apexes), F.C1D3, area, height);
          break;
        }
      }
      IExpr coordinates = engine.evaluate(exact);
      if (!cone && coordinates.isList()) {
        coordinates = canonicalVertexOrder((IAST) coordinates, faces);
      }
      if (property == null) {
        return F.Graphics3D(facesComplex(coordinates, faces));
      }
      switch (property) {
        case "Volume":
          return engine.evaluate(F.FullSimplify(volume));
        case "Circumradius":
          return F.Missing(S.NotAvailable);
        default:
          break;
      }
      double[][] vertices = engine.evalN(coordinates).toDoubleMatrix();
      if (vertices == null) {
        return F.NIL;
      }
      return combinatorialProperty(property, coordinates, vertices, faces);
    }

    /**
     * The vertices sorted in the canonical order of their coordinates; the faces, 0-based vertex
     * indices, are renumbered in place.
     */
    private static IAST canonicalVertexOrder(IAST coordinates, List<int[]> faces) {
      final int count = coordinates.argSize();
      Integer[] order = new Integer[count];
      for (int i = 0; i < count; i++) {
        order[i] = i;
      }
      java.util.Arrays.sort(order,
          (a, b) -> coordinates.get(a + 1).compareTo(coordinates.get(b + 1)));
      int[] newIndex = new int[count];
      IASTAppendable sorted = F.ListAlloc(count);
      for (int i = 0; i < count; i++) {
        newIndex[order[i]] = i;
        sorted.append(coordinates.get(order[i] + 1));
      }
      for (int[] face : faces) {
        for (int j = 0; j < face.length; j++) {
          face[j] = newIndex[face[j]];
        }
      }
      return sorted;
    }

    /**
     * <code>PolyhedronData("Prism")</code> and <code>PolyhedronData("Antiprism")</code>: the members
     * <code>{kind, n}</code> for <code>n = 3, ..., 10</code>, the member <code>{kind, degenerate}
     * </code> by the name of the solid it is, which comes first or last as the names sort.
     */
    private static IAST familyMembers(String kind, int degenerate, String solid,
        boolean solidFirst) {
      IASTAppendable result = F.ListAlloc(MAX_PRISM_SIDES - 1);
      if (solidFirst) {
        result.append(F.stringx(solid));
      }
      for (int n = 3; n <= MAX_PRISM_SIDES; n++) {
        if (n != degenerate) {
          result.append(F.list(F.stringx(kind), F.ZZ(n)));
        }
      }
      if (!solidFirst) {
        result.append(F.stringx(solid));
      }
      return result;
    }

    /**
     * The <code>"Name"</code> (<code>standard == false</code>) or the <code>"StandardName"</code> of
     * a member <code>{kind, n}</code> of a family: the members which are solids of their own are
     * named by them, the others by the specification itself.
     */
    private static IExpr familyName(String kind, int n, boolean standard) {
      String solid = null;
      if (PYRAMID.equals(kind) && n == 3) {
        solid = "Tetrahedron";
      } else if (DIPYRAMID.equals(kind) && n == 4) {
        solid = "Octahedron";
      }
      if (solid != null) {
        return F.stringx(standard ? solid : displayName(solid));
      }
      if (standard) {
        return F.list(F.stringx(kind), F.ZZ(n));
      }
      String adjective = POLYGON_ADJECTIVES[n - 3];
      switch (kind) {
        case DIPYRAMID:
          return F.stringx("equilateral " + adjective + " dipyramid");
        case PYRAMID:
          return F.stringx(adjective + " pyramid");
        case ANTIPRISM:
          return F.stringx(adjective + " antiprism");
        default:
          return F.stringx(adjective + " prism");
      }
    }

    /** The name of a solid in lowercase words: <code>"TruncatedIcosahedron"</code> is <code>
     * "truncated icosahedron"</code>. */
    private static String displayName(String name) {
      StringBuilder buf = new StringBuilder();
      for (int i = 0; i < name.length(); i++) {
        char c = name.charAt(i);
        if (Character.isUpperCase(c) && i > 0) {
          buf.append(' ');
        }
        buf.append(Character.toLowerCase(c));
      }
      return buf.toString();
    }

    /**
     * Append the <code>n</code> vertices of the regular <code>n</code>-gon with circumradius
     * <code>radius</code> in the plane at the height <code>z</code>, at the angles
     * <code>(2 k + offset) Pi / n</code>.
     */
    private static void ring(IASTAppendable vertices, int n, IExpr radius, int offset, IExpr z) {
      for (int k = 0; k < n; k++) {
        IExpr angle = F.Times(F.QQ(2 * k + offset, n), S.Pi);
        vertices.append(
            F.List(F.Times(radius, F.Cos(angle)), F.Times(radius, F.Sin(angle)), z));
      }
    }

    /** The face <code>first, ..., first + n - 1</code>, counterclockwise seen from above. */
    private static int[] ring(int first, int n) {
      int[] face = new int[n];
      for (int k = 0; k < n; k++) {
        face[k] = first + k;
      }
      return face;
    }

    /** The face <code>first, ..., first + n - 1</code>, counterclockwise seen from below. */
    private static int[] reversedRing(int first, int n) {
      int[] face = new int[n];
      for (int k = 0; k < n; k++) {
        face[k] = first + n - 1 - k;
      }
      return face;
    }

    private static boolean isKnown(String name) {
      for (String solid : SOLIDS) {
        if (solid.equals(name)) {
          return true;
        }
      }
      return false;
    }

    private static boolean isProperty(String property) {
      for (String known : PROPERTIES) {
        if (known.equals(property)) {
          return true;
        }
      }
      return false;
    }

    /** A listing - of solids or of properties. */
    private static IAST names(String[] names) {
      return F.mapRange(0, names.length, i -> F.stringx(names[i]));
    }

    /**
     * <code>Faces</code>: the vertices with the faces as index lists into them.
     *
     * <p>
     * The coordinates are the exact ones, so that <code>Normal</code> of this reports a solid in
     * exact coordinates rather than in the machine numbers the combinatorics are derived from.
     */
    private static IExpr facesComplex(IExpr exactVertices, List<int[]> faces) {
      return F.binaryAST2(S.GraphicsComplex, exactVertices,
          F.unaryAST1(S.Polygon, faceIndices(faces)));
    }

    /**
     * The picture <code>PolyhedronData(name)</code> stands for, or
     * <code>Missing(NotAvailable)</code> when this table has no coordinates for the solid.
     */
    private static IExpr graphics(String name) {
      double[][] vertices = vertices(name);
      List<int[]> faces = vertices == null ? null : faces(name, vertices);
      return faces == null ? F.Missing(S.NotAvailable)
          : F.Graphics3D(facesComplex(exactVertices(name), faces));
    }

    /**
     * The sum of the areas of the faces of the solid with edges of length 1, as for the volume: a
     * regular polygon by its number of edges, a face of another form from its exact vertices.
     */
    private static IExpr surfaceArea(IExpr exact, double[][] vertices, List<int[]> faces) {
      final EvalEngine engine = EvalEngine.get();
      final IASTAppendable sum = F.PlusAlloc(faces.size());
      final int v0 = faces.get(0)[0];
      final int v1 = faces.get(0)[1];
      final double edge = distance(vertices[v0], vertices[v1]);
      for (int[] face : faces) {
        if (isRegular(vertices, face, edge)) {
          sum.append(regularPolygonArea(face.length));
          continue;
        }
        if (!exact.isList()) {
          return F.Missing(S.NotAvailable);
        }
        // half of the norm of the sum of the cross products of the triangles at the first vertex
        final IExpr origin = ((IAST) exact).get(face[0] + 1);
        final IASTAppendable crosses = F.PlusAlloc(face.length);
        for (int i = 1; i < face.length - 1; i++) {
          crosses.append(F.Cross(F.Subtract(((IAST) exact).get(face[i] + 1), origin),
              F.Subtract(((IAST) exact).get(face[i + 1] + 1), origin)));
        }
        final IExpr edgeSquared = F.binaryAST2(S.SquaredEuclideanDistance, ((IAST) exact).get(v0 + 1),
            ((IAST) exact).get(v1 + 1));
        sum.append(engine.evaluate(
            F.Times(F.C1D2, F.FullSimplify(F.Divide(F.Norm(crosses), edgeSquared)))));
      }
      return engine.evaluate(sum);
    }

    private static boolean isRegular(double[][] vertices, int[] face, double edge) {
      final int n = face.length;
      // the second diagonals of a regular polygon have the length 2*Cos(Pi/n)
      final double diagonal = n == 3 ? 1.0 : 2.0 * Math.cos(Math.PI / n);
      for (int i = 0; i < n; i++) {
        final double[] v = vertices[face[i]];
        if (Math.abs(distance(v, vertices[face[(i + 1) % n]]) / edge - 1.0) > 1.0e-9
            || Math.abs(distance(v, vertices[face[(i + 2) % n]]) / edge - diagonal) > 1.0e-9) {
          return false;
        }
      }
      return true;
    }

    private static double distance(double[] a, double[] b) {
      double sum = 0.0;
      for (int i = 0; i < a.length; i++) {
        sum += (a[i] - b[i]) * (a[i] - b[i]);
      }
      return Math.sqrt(sum);
    }

    /** The area of the regular polygon with <code>n</code> edges of length 1. */
    private static IExpr regularPolygonArea(int n) {
      switch (n) {
        case 4:
          return F.C1;
        case 5:
          return F.Times(F.C1D4, F.Sqrt(F.Plus(F.ZZ(25), F.Times(F.C10, F.Sqrt(F.C5)))));
        case 10:
          return F.Times(F.QQ(5, 2), F.Sqrt(F.Plus(F.C5, F.Times(F.C2, F.Sqrt(F.C5)))));
        default:
          return F.Times(F.QQ(n, 4), F.Cot(F.Divide(S.Pi, F.ZZ(n))));
      }
    }

    private static IExpr volume(String name) {
      switch (name) {
        case "Icosahedron":
          // 5*(3 + Sqrt(5))/12
          return F.Times(F.QQ(5, 12), F.Plus(F.C3, F.Sqrt(F.C5)));
        case "TruncatedIcosahedron":
          // (125 + 43*Sqrt(5))/4
          return F.Divide(F.Plus(F.ZZ(125), F.Times(F.ZZ(43), F.Sqrt(F.C5))), F.C4);
        case "Icosidodecahedron":
          // (45 + 17*Sqrt(5))/6
          return F.Divide(F.Plus(F.ZZ(45), F.Times(F.ZZ(17), F.Sqrt(F.C5))), F.C6);
        case "Cube":
          return F.C1;
        case "Tetrahedron":
          // Sqrt(2)/12
          return F.Times(F.QQ(1, 12), F.Sqrt(F.C2));
        case "Octahedron":
          // Sqrt(2)/3
          return F.Times(F.C1D3, F.Sqrt(F.C2));
        case "Dodecahedron":
          // (15 + 7*Sqrt(5))/4
          return F.Divide(F.Plus(F.ZZ(15), F.Times(F.ZZ(7), F.Sqrt(F.C5))), F.C4);
        case "Cuboctahedron":
          // 5*Sqrt(2)/3
          return F.Times(F.QQ(5, 3), F.Sqrt(F.C2));
        case "RhombicDodecahedron":
          // 16*Sqrt(3)/9
          return F.Times(F.QQ(16, 9), F.Sqrt(F.C3));
        default:
          return F.Missing(S.NotAvailable);
      }
    }

    private static IExpr circumradius(String name) {
      switch (name) {
        case "RhombicTriacontahedron":
          // Its vertices lie on two different spheres, so no single circumradius exists.
          return F.Missing(S.NotApplicable);
        default:
          return F.Missing(S.NotAvailable);
      }
    }

    /** Vertex coordinates, or {@code null} when the solid is not known here. */
    private static double[][] vertices(String name) {
      switch (name) {
        case "Icosahedron":
          return icosahedron();
        case "TruncatedIcosahedron":
          return truncatedIcosahedron();
        default:
          IExpr exact = exactVertices(name);
          return exact.isList() ? EvalEngine.get().evalN(exact).toDoubleMatrix() : null;
      }
    }

    /** The cyclic permutations of {@code (0, +-1, +-golden)}. */
    private static double[][] icosahedron() {
      double[][] result = new double[12][];
      int k = 0;
      for (int s1 = 1; s1 >= -1; s1 -= 2) {
        for (int s2 = 1; s2 >= -1; s2 -= 2) {
          result[k++] = new double[] {0, s1, s2 * GOLDEN};
          result[k++] = new double[] {s1, s2 * GOLDEN, 0};
          result[k++] = new double[] {s2 * GOLDEN, 0, s1};
        }
      }
      return result;
    }

    /** Each icosahedron edge is cut at its two third-points, giving 60 vertices. */
    private static double[][] truncatedIcosahedron() {
      double[][] seed = icosahedron();
      List<int[]> seedEdges = edges(seed);
      double[][] result = new double[seedEdges.size() * 2][];
      int k = 0;
      for (int[] edge : seedEdges) {
        result[k++] = along(seed[edge[0]], seed[edge[1]], 1.0 / 3.0);
        result[k++] = along(seed[edge[0]], seed[edge[1]], 2.0 / 3.0);
      }
      return result;
    }

    private static double[] along(double[] from, double[] to, double t) {
      double[] result = new double[from.length];
      for (int i = 0; i < from.length; i++) {
        result[i] = from[i] + (to[i] - from[i]) * t;
      }
      return result;
    }

    /** Vertex pairs at the (equal) shortest distance. */
    private static List<int[]> edges(double[][] vertices) {
      double shortest = Double.MAX_VALUE;
      for (int i = 0; i < vertices.length; i++) {
        for (int j = i + 1; j < vertices.length; j++) {
          shortest = Math.min(shortest, squaredDistance(vertices[i], vertices[j]));
        }
      }
      List<int[]> result = new ArrayList<int[]>();
      for (int i = 0; i < vertices.length; i++) {
        for (int j = i + 1; j < vertices.length; j++) {
          if (squaredDistance(vertices[i], vertices[j]) - shortest < TOLERANCE) {
            result.add(new int[] {i, j});
          }
        }
      }
      return result;
    }

    /**
     * The faces of the solids whose faces are listed rather than derived, as 0-based vertex index
     * cycles counterclockwise seen from outside, in the order and from the corner they are
     * reported with.
     */
    private static final Map<String, int[][]> LISTED_FACES = listedFaces();

    private static Map<String, int[][]> listedFaces() {
      Map<String, int[][]> map = new java.util.HashMap<String, int[][]>();
      map.put("Cube", new int[][] {{7, 3, 1, 5}, {7, 5, 4, 6}, {7, 6, 2, 3}, {3, 2, 0, 1},
          {0, 2, 6, 4}, {1, 0, 4, 5}});
      map.put("Tetrahedron", new int[][] {{1, 2, 3}, {2, 1, 0}, {3, 0, 1}, {0, 3, 2}});
      return map;
    }

    /**
     * Faces as 0-based vertex index cycles, or {@code null} when they are not derived here.
     *
     * <p>
     * The truncated icosahedron's faces come from the solid it was cut from: one pentagon around
     * each of the 12 original vertices and one hexagon in each of the 20 original faces. Pentagons
     * are emitted first.
     */
    private static List<int[]> faces(String name, double[][] vertices) {
      int[][] listed = LISTED_FACES.get(name);
      if (listed != null) {
        return Arrays.asList(listed);
      }
      if ("Icosahedron".equals(name)) {
        return triangularFaces(vertices);
      }
      if ("TruncatedIcosahedron".equals(name)) {
        double[][] seed = icosahedron();
        List<int[]> result = new ArrayList<int[]>();
        for (double[] corner : seed) {
          result.add(cycleAround(vertices, corner, 5));
        }
        for (int[] face : triangularFaces(seed)) {
          double[] centre = centroid(seed, face);
          result.add(cycleAround(vertices, centre, 6));
        }
        return result;
      }
      return convexFaces(vertices);
    }

    /**
     * The faces of the convex hull of vertices which all are corners of it: the planes through
     * three vertices with every vertex on the inner side, each with the vertices in it ordered
     * counterclockwise seen from outside.
     */
    private static List<int[]> convexFaces(double[][] vertices) {
      final int count = vertices.length;
      double[] centre = new double[3];
      for (double[] vertex : vertices) {
        for (int c = 0; c < 3; c++) {
          centre[c] += vertex[c] / count;
        }
      }
      List<int[]> result = new ArrayList<int[]>();
      Set<List<Integer>> seen = new HashSet<List<Integer>>();
      for (int i = 0; i < count; i++) {
        for (int j = i + 1; j < count; j++) {
          for (int k = j + 1; k < count; k++) {
            double[] normal = cross(subtract(vertices[j], vertices[i]),
                subtract(vertices[k], vertices[i]));
            double length = Math.sqrt(dotProduct(normal, normal));
            if (length < TOLERANCE) {
              continue;
            }
            for (int c = 0; c < 3; c++) {
              normal[c] /= length;
            }
            double offset = dotProduct(normal, vertices[i]);
            if (dotProduct(normal, centre) > offset) {
              for (int c = 0; c < 3; c++) {
                normal[c] = -normal[c];
              }
              offset = -offset;
            }
            List<Integer> face = new ArrayList<Integer>();
            boolean supporting = true;
            for (int v = 0; v < count && supporting; v++) {
              double distance = dotProduct(normal, vertices[v]) - offset;
              if (distance > TOLERANCE) {
                supporting = false;
              } else if (distance > -TOLERANCE) {
                face.add(Integer.valueOf(v));
              }
            }
            if (supporting && seen.add(face)) {
              int[] indices = new int[face.size()];
              for (int v = 0; v < indices.length; v++) {
                indices[v] = face.get(v).intValue();
              }
              result.add(sortAround(vertices, indices, centroid(vertices, indices), normal));
            }
          }
        }
      }
      return result;
    }

    /** For a deltahedron: every mutually adjacent triple of vertices is a face. */
    private static List<int[]> triangularFaces(double[][] vertices) {
      boolean[][] adjacent = new boolean[vertices.length][vertices.length];
      for (int[] edge : edges(vertices)) {
        adjacent[edge[0]][edge[1]] = true;
        adjacent[edge[1]][edge[0]] = true;
      }
      List<int[]> result = new ArrayList<int[]>();
      for (int i = 0; i < vertices.length; i++) {
        for (int j = i + 1; j < vertices.length; j++) {
          for (int k = j + 1; k < vertices.length; k++) {
            if (adjacent[i][j] && adjacent[i][k] && adjacent[j][k]) {
              result.add(new int[] {i, j, k});
            }
          }
        }
      }
      return result;
    }

    /** The {@code expected} vertices nearest {@code centre}, ordered around it. */
    private static int[] cycleAround(double[][] vertices, double[] centre, int expected) {
      Integer[] order = new Integer[vertices.length];
      for (int i = 0; i < vertices.length; i++) {
        order[i] = Integer.valueOf(i);
      }
      Arrays.sort(order, Comparator.comparingDouble(i -> squaredDistance(vertices[i], centre)));
      int[] face = new int[expected];
      for (int i = 0; i < expected; i++) {
        face[i] = order[i].intValue();
      }
      return sortAroundCentre(vertices, face, centre);
    }

    /**
     * Order a face's vertices by their angle in the face plane, so the result is a boundary cycle
     * rather than an arbitrary set.
     */
    private static int[] sortAroundCentre(double[][] vertices, int[] face, double[] centre) {
      return sortAround(vertices, face, centre, centre.clone());
    }

    /**
     * Order a face's vertices by their angle around <code>centre</code>, counterclockwise seen
     * from the side <code>normal</code> points to.
     */
    private static int[] sortAround(double[][] vertices, int[] face, double[] centre,
        double[] normal) {
      double[] first = subtract(vertices[face[0]], centre);
      double[] axis2 = cross(normal, first);
      Integer[] boxed = new Integer[face.length];
      for (int i = 0; i < face.length; i++) {
        boxed[i] = Integer.valueOf(face[i]);
      }
      Arrays.sort(boxed, Comparator.comparingDouble(v -> {
        double[] radial = subtract(vertices[v.intValue()], centre);
        return Math.atan2(dotProduct(radial, axis2), dotProduct(radial, first));
      }));
      int[] result = new int[face.length];
      for (int i = 0; i < face.length; i++) {
        result[i] = boxed[i].intValue();
      }
      return result;
    }

    private static double[] centroid(double[][] vertices, int[] face) {
      double[] result = new double[vertices[face[0]].length];
      for (int index : face) {
        for (int c = 0; c < result.length; c++) {
          result[c] += vertices[index][c] / face.length;
        }
      }
      return result;
    }

    private static double[] subtract(double[] u, double[] v) {
      double[] result = new double[u.length];
      for (int i = 0; i < u.length; i++) {
        result[i] = u[i] - v[i];
      }
      return result;
    }

    private static double[] cross(double[] u, double[] v) {
      return new double[] {u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2],
          u[0] * v[1] - u[1] * v[0]};
    }

    private static double dotProduct(double[] u, double[] v) {
      double result = 0;
      for (int i = 0; i < u.length; i++) {
        result += u[i] * v[i];
      }
      return result;
    }

    private static double squaredDistance(double[] u, double[] v) {
      double result = 0;
      for (int i = 0; i < u.length; i++) {
        double d = u[i] - v[i];
        result += d * d;
      }
      return result;
    }

    /** Face vertex indices. */
    private static IAST faceIndices(List<int[]> faces) {
      IASTAppendable result = F.ListAlloc(faces.size());
      for (int[] face : faces) {
        IASTAppendable indices = F.ListAlloc(face.length);
        for (int index : face) {
          indices.append(F.ZZ(index + 1));
        }
        result.append(indices);
      }
      return result;
    }

    /**
     * The edges as pairs of vertex indices, the smaller index first, in the order they are met
     * going round the faces one after the other.
     */
    private static IAST edgeIndices(List<int[]> faces) {
      Set<Long> seen = new HashSet<Long>();
      int sides = 0;
      for (int[] face : faces) {
        sides += face.length;
      }
      // every edge is a side of two faces
      IASTAppendable result = F.ListAlloc(sides / 2);
      for (int[] face : faces) {
        for (int i = 0; i < face.length; i++) {
          int from = Math.min(face[i], face[(i + 1) % face.length]);
          int to = Math.max(face[i], face[(i + 1) % face.length]);
          if (seen.add(Long.valueOf(((long) from << 32) | to))) {
            result.append(F.List(F.ZZ(from + 1), F.ZZ(to + 1)));
          }
        }
      }
      return result;
    }

    /** How many faces have how many sides, one rule per side count, fewest sides first. */
    private static IAST faceCountRules(List<int[]> faces) {
      Map<Integer, Integer> counts = new TreeMap<Integer, Integer>();
      for (int[] face : faces) {
        Integer sides = Integer.valueOf(face.length);
        Integer seen = counts.get(sides);
        counts.put(sides, Integer.valueOf(seen == null ? 1 : seen.intValue() + 1));
      }
      IASTAppendable result = F.ListAlloc(counts.size());
      for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
        result.append(F.Rule(F.ZZ(entry.getKey().intValue()), F.ZZ(entry.getValue().intValue())));
      }
      return result;
    }

    /**
     * The vertex coordinates exactly, in the same order as the machine numbers of
     * {@link #vertices(String)}.
     *
     * <p>
     * The combinatorics need distances and angles and so are derived from the machine numbers; only
     * what is reported comes from here, which is why the two orders have to agree.
     * <code>Missing(NotAvailable)</code> for a solid this table has no coordinates for.
     */
    private static IExpr exactVertices(String name) {
      switch (name) {
        case "Icosahedron":
          return F.eval(exactIcosahedron());
        case "TruncatedIcosahedron":
          return F.eval(exactTruncatedIcosahedron());
        case "Cube": {
          // {+-1/2, +-1/2, +-1/2}, the negative coordinate first and the last one fastest
          IASTAppendable result = F.ListAlloc(8);
          for (IExpr x : new IExpr[] {F.CN1D2, F.C1D2}) {
            for (IExpr y : new IExpr[] {F.CN1D2, F.C1D2}) {
              for (IExpr z : new IExpr[] {F.CN1D2, F.C1D2}) {
                result.append(F.List(x, y, z));
              }
            }
          }
          return result;
        }
        case "Tetrahedron": {
          // standing on a face parallel to the xy plane, the apex above the origin, one edge of the
          // base parallel to the y axis
          IExpr apex = F.eval(F.Subtract(F.Sqrt(F.QQ(2, 3)),
              F.Divide(F.C1, F.Times(F.C2, F.Sqrt(F.C6)))));
          IExpr baseZ = F.eval(F.Negate(F.Divide(F.C1, F.Times(F.C2, F.Sqrt(F.C6)))));
          IExpr nearX = F.eval(F.Negate(F.Divide(F.C1, F.Times(F.C2, F.Sqrt(F.C3)))));
          IExpr farX = F.eval(F.Divide(F.C1, F.Sqrt(F.C3)));
          return F.List(F.List(F.C0, F.C0, apex), F.List(nearX, F.CN1D2, baseZ),
              F.List(nearX, F.C1D2, baseZ), F.List(farX, F.C0, baseZ));
        }
        case "Octahedron": {
          // the cyclic permutations of {+-1/Sqrt(2), 0, 0}
          IExpr a = F.eval(F.Divide(F.C1, F.Sqrt(F.C2)));
          IASTAppendable result = F.ListAlloc(6);
          cyclic(result, F.List(a, F.C0, F.C0));
          return result;
        }
        case "Dodecahedron": {
          // {+-GoldenRatio/2, +-GoldenRatio/2, +-GoldenRatio/2} and the cyclic permutations of
          // {0, +-1/2, +-GoldenRatio^2/2}
          IExpr half = F.eval(F.Times(F.C1D2, S.GoldenRatio));
          IASTAppendable result = F.ListAlloc(20);
          signs(result, F.List(half, half, half));
          cyclic(result,
              F.List(F.C0, F.C1D2, F.eval(F.Times(F.C1D2, F.Plus(F.C1, S.GoldenRatio)))));
          return result;
        }
        case "Cuboctahedron": {
          // the cyclic permutations of {+-1/Sqrt(2), +-1/Sqrt(2), 0}
          IExpr a = F.eval(F.Divide(F.C1, F.Sqrt(F.C2)));
          IASTAppendable result = F.ListAlloc(12);
          cyclic(result, F.List(a, a, F.C0));
          return result;
        }
        case "Icosidodecahedron": {
          // the cyclic permutations of {0, 0, +-GoldenRatio} and of
          // {+-1/2, +-GoldenRatio/2, +-GoldenRatio^2/2}
          IASTAppendable result = F.ListAlloc(30);
          cyclic(result, F.List(F.C0, F.C0, S.GoldenRatio));
          cyclic(result, F.List(F.C1D2, F.eval(F.Times(F.C1D2, S.GoldenRatio)),
              F.eval(F.Times(F.C1D2, F.Plus(F.C1, S.GoldenRatio)))));
          return result;
        }
        case "RhombicDodecahedron": {
          // {+-1, +-1, +-1}/Sqrt(3) and the cyclic permutations of {+-2/Sqrt(3), 0, 0}
          IExpr a = F.eval(F.Divide(F.C1, F.Sqrt(F.C3)));
          IASTAppendable result = F.ListAlloc(14);
          signs(result, F.List(a, a, a));
          cyclic(result, F.List(F.eval(F.Times(F.C2, a)), F.C0, F.C0));
          return result;
        }
        default:
          return F.Missing(S.NotAvailable);
      }
    }

    /** Append the points <code>point</code> with every sign of the coordinates which aren't 0. */
    private static void signs(IASTAppendable result, IAST point) {
      signs(result, point, 1);
    }

    private static void signs(IASTAppendable result, IAST point, int position) {
      if (position > 3) {
        result.append(point);
        return;
      }
      signs(result, point, position + 1);
      if (!point.get(position).isZero()) {
        signs(result, point.setAtCopy(position, F.eval(F.Negate(point.get(position)))),
            position + 1);
      }
    }

    /**
     * Append the points of {@link #signs(IASTAppendable, IAST)} for <code>point</code> and for its
     * two other cyclic permutations.
     */
    private static void cyclic(IASTAppendable result, IAST point) {
      signs(result, point);
      signs(result, F.List(point.arg3(), point.arg1(), point.arg2()));
      signs(result, F.List(point.arg2(), point.arg3(), point.arg1()));
    }

    /** The cyclic permutations of {@code (0, +-1, +-GoldenRatio)}, as {@link #icosahedron()}. */
    private static IAST exactIcosahedron() {
      IASTAppendable result = F.ListAlloc(12);
      for (int s1 = 1; s1 >= -1; s1 -= 2) {
        for (int s2 = 1; s2 >= -1; s2 -= 2) {
          IExpr one = F.ZZ(s1);
          IExpr golden = F.ZZ(s2).times(S.GoldenRatio);
          result.append(F.List(F.C0, one, golden));
          result.append(F.List(one, golden, F.C0));
          result.append(F.List(golden, F.C0, one));
        }
      }
      return result;
    }

    /** The third-points of every icosahedron edge, as {@link #truncatedIcosahedron()}. */
    private static IAST exactTruncatedIcosahedron() {
      IAST seed = exactIcosahedron();
      List<int[]> seedEdges = edges(icosahedron());
      IASTAppendable result = F.ListAlloc(seedEdges.size() * 2);
      for (int[] edge : seedEdges) {
        IAST from = (IAST) seed.get(edge[0] + 1);
        IAST to = (IAST) seed.get(edge[1] + 1);
        result.append(exactAlong(from, to, F.C1D3));
        result.append(exactAlong(from, to, F.QQ(2, 3)));
      }
      return result;
    }

    private static IAST exactAlong(IAST from, IAST to, IExpr t) {
      return F.mapRange(1, from.size(),
          i -> F.Plus(from.get(i), F.Times(t, F.Subtract(to.get(i), from.get(i)))));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private ComputationalGeometryFunctions() {}
}
