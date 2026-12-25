package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;

/**
 * <p>
 * BoundingRegion[{pt1, pt2, ...}]
 * </p>
 * <p>
 * Gives the smallest axis-aligned bounding box of a point list. Evaluates to Rectangle in 2D, or
 * Cuboid in 1D and >= 3D.
 * </p>
 * <p>
 * BoundingRegion[{pt1, pt2, ...}, "MinRectangle"] and BoundingRegion[{pt1, pt2, ...}, "MinCuboid"]
 * </p>
 * <p>
 * The same box as a Rectangle of points in the plane, as a Cuboid of points in any dimension.
 * </p>
 * <p>
 * BoundingRegion[{pt1, pt2, ...}, "MinDisk"] and BoundingRegion[{pt1, pt2, ...}, "MinBall"]
 * </p>
 * <p>
 * The smallest disk of points in the plane, the smallest ball of points in any dimension.
 * </p>
 */
public class BoundingRegion extends AbstractFunctionEvaluator {

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
    if (ast.argSize() == 1) {
      return ast.arg1().isList() ? boundingBox((IAST) ast.arg1(), F.NIL, engine) : F.NIL;
    }

    if (ast.argSize() == 2 && ast.arg1().isList() && ast.arg2().isString()) {
      String method = ast.arg2().toString();
      if (method.equals("MinDisk") || method.equals("MinBall")) {
        return minimalBall((IAST) ast.arg1(), method.equals("MinDisk"), engine);
      }
      if (method.equals("MinRectangle")) {
        return boundingBox((IAST) ast.arg1(), S.Rectangle, engine);
      }
      if (method.equals("MinCuboid")) {
        return boundingBox((IAST) ast.arg1(), S.Cuboid, engine);
      }
    }
    // other named methods or invalid arguments stay unevaluated
    return F.NIL;
  }

  /**
   * The smallest box containing the points whose sides are parallel to the axes.
   *
   * @param points points of one dimension
   * @param head <code>Rectangle</code>, <code>Cuboid</code> or {@link F#NIL} for the usual one of
   *        the dimension: a <code>Rectangle</code> in the plane, a <code>Cuboid</code> otherwise
   * @return {@link F#NIL} if the points aren't lists of one common length, or if a
   *         <code>Rectangle</code> is asked for points outside of the plane
   */
  private static @AllowNIL IExpr boundingBox(IAST points, IExpr head, EvalEngine engine) {
    if (points.isEmptyList() || !points.arg1().isList()) {
      return F.NIL;
    }
    int dimension = points.arg1().argSize();
    if (dimension == 0 || (head == S.Rectangle && dimension != 2)) {
      return F.NIL;
    }
    for (IExpr point : points) {
      if (!point.isList() || point.argSize() != dimension) {
        return F.NIL;
      }
    }
    IASTAppendable mins = F.ListAlloc(dimension);
    IASTAppendable maxs = F.ListAlloc(dimension);
    for (int d = 1; d <= dimension; d++) {
      IASTAppendable minAST = F.ast(S.Min, points.argSize());
      IASTAppendable maxAST = F.ast(S.Max, points.argSize());
      for (IExpr point : points) {
        minAST.append(((IAST) point).get(d));
        maxAST.append(((IAST) point).get(d));
      }
      // Min and Max simplify exact values and symbolic coordinates
      mins.append(engine.evaluate(minAST));
      maxs.append(engine.evaluate(maxAST));
    }
    IExpr box = head.isPresent() ? head : dimension == 2 ? S.Rectangle : S.Cuboid;
    return F.binaryAST2(box, mins, maxs);
  }

  /**
   * The smallest ball containing the points, by Welzl's algorithm in exact rational arithmetic:
   * the points in a fixed random order, a point outside of the ball found so far lies on the
   * boundary of the smallest ball of it and the points before it. The center of the ball through
   * the boundary points lies in their affine hull and is found from the Gram system of their
   * differences.
   *
   * @param points real points of one dimension
   * @param disk <code>true</code> for <code>"MinDisk"</code>: points in the plane, a
   *        <code>Disk</code>
   * @return a <code>Disk</code> or a <code>Ball</code>, numeric if a coordinate is inexact, or
   *         {@link F#NIL} if a point isn't a list of real numbers of the common dimension
   */
  private static @AllowNIL IExpr minimalBall(IAST points, boolean disk, EvalEngine engine) {
    if (points.isEmpty() || !points.arg1().isList()) {
      return F.NIL;
    }
    int dimension = points.arg1().argSize();
    if (dimension == 0 || (disk && dimension != 2)) {
      return F.NIL;
    }
    boolean inexact = false;
    List<BigFraction[]> list = new ArrayList<>();
    java.util.Set<List<BigFraction>> seen = new java.util.HashSet<>();
    for (IExpr point : points) {
      if (!point.isList() || point.argSize() != dimension) {
        return F.NIL;
      }
      BigFraction[] p = new BigFraction[dimension];
      for (int k = 0; k < dimension; k++) {
        IExpr x = ((IAST) point).get(k + 1);
        if (x.isRational()) {
          p[k] = new BigFraction(((IRational) x).toBigNumerator(),
              ((IRational) x).toBigDenominator());
        } else if (x.isReal()) {
          inexact = true;
          p[k] = new BigFraction(x.evalf());
        } else {
          return F.NIL;
        }
      }
      if (seen.add(List.of(p))) {
        list.add(p);
      }
    }
    // a fixed order keeps the result reproducible
    Collections.shuffle(list, new Random(list.size()));
    BigFraction[][] pts = list.toArray(new BigFraction[0][]);
    Ball ball = welzl(pts, pts.length, new ArrayList<>(), dimension, engine);
    if (ball == null) {
      return F.NIL;
    }
    IASTAppendable center = F.ListAlloc(dimension);
    for (BigFraction c : ball.center) {
      center.append(F.QQ(c).normalize());
    }
    IExpr radius = F.Sqrt(F.QQ(ball.radius2).normalize());
    IExpr result = disk ? F.Disk(center, radius) : F.binaryAST2(S.Ball, center, radius);
    return engine.evaluate(inexact ? F.N(result) : result);
  }

  /** A ball given by its center and the square of its radius. */
  private static final class Ball {
    final BigFraction[] center;
    final BigFraction radius2;

    Ball(BigFraction[] center, BigFraction radius2) {
      this.center = center;
      this.radius2 = radius2;
    }

    boolean contains(BigFraction[] p) {
      return distance2(center, p).compareTo(radius2) <= 0;
    }
  }

  /**
   * The smallest ball of the first <code>end</code> points with the points <code>boundary</code>
   * on its boundary.
   *
   * @return <code>null</code> if the boundary points are affinely dependent
   */
  private static Ball welzl(BigFraction[][] pts, int end, List<BigFraction[]> boundary,
      int dimension, EvalEngine engine) {
    Ball ball = boundary.isEmpty() ? null : circumball(boundary);
    if (!boundary.isEmpty() && ball == null) {
      return null;
    }
    if (boundary.size() == dimension + 1) {
      return ball;
    }
    for (int i = 0; i < end; i++) {
      if (ball == null || !ball.contains(pts[i])) {
        engine.checkTimeLimit();
        boundary.add(pts[i]);
        ball = welzl(pts, i, boundary, dimension, engine);
        boundary.remove(boundary.size() - 1);
        if (ball == null) {
          return null;
        }
      }
    }
    return ball;
  }

  /**
   * The smallest ball with all the points on its boundary: its center lies in their affine hull.
   * With <code>v_i = p_i - p_0</code> the center is <code>p_0 + Sum(l_j*v_j)</code> where
   * <code>Sum(2*(v_i.v_j)*l_j) = v_i.v_i</code>.
   *
   * @return <code>null</code> if the points are affinely dependent
   */
  private static Ball circumball(List<BigFraction[]> points) {
    BigFraction[] p0 = points.get(0);
    int n = points.size() - 1;
    if (n == 0) {
      return new Ball(p0, BigFraction.ZERO);
    }
    BigFraction[][] v = new BigFraction[n][];
    for (int i = 0; i < n; i++) {
      v[i] = subtract(points.get(i + 1), p0);
    }
    // the augmented Gram system
    BigFraction[][] a = new BigFraction[n][n + 1];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        a[i][j] = dot(v[i], v[j]).multiply(2);
      }
      a[i][n] = dot(v[i], v[i]);
    }
    for (int col = 0; col < n; col++) {
      int pivot = col;
      while (pivot < n && a[pivot][col].equals(BigFraction.ZERO)) {
        pivot++;
      }
      if (pivot == n) {
        return null;
      }
      BigFraction[] t = a[pivot];
      a[pivot] = a[col];
      a[col] = t;
      for (int row = 0; row < n; row++) {
        if (row != col && !a[row][col].equals(BigFraction.ZERO)) {
          BigFraction factor = a[row][col].divide(a[col][col]);
          for (int k = col; k <= n; k++) {
            a[row][k] = a[row][k].subtract(factor.multiply(a[col][k]));
          }
        }
      }
    }
    BigFraction[] center = p0.clone();
    for (int j = 0; j < n; j++) {
      BigFraction lambda = a[j][n].divide(a[j][j]);
      for (int k = 0; k < center.length; k++) {
        center[k] = center[k].add(lambda.multiply(v[j][k]));
      }
    }
    return new Ball(center, distance2(center, p0));
  }

  private static BigFraction[] subtract(BigFraction[] p, BigFraction[] q) {
    BigFraction[] d = new BigFraction[p.length];
    for (int k = 0; k < p.length; k++) {
      d[k] = p[k].subtract(q[k]);
    }
    return d;
  }

  private static BigFraction dot(BigFraction[] p, BigFraction[] q) {
    BigFraction s = BigFraction.ZERO;
    for (int k = 0; k < p.length; k++) {
      s = s.add(p[k].multiply(q[k]));
    }
    return s;
  }

  private static BigFraction distance2(BigFraction[] p, BigFraction[] q) {
    BigFraction[] d = subtract(p, q);
    return dot(d, d);
  }
}
