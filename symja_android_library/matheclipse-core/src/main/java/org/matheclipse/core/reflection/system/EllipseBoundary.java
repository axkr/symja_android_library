package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;

/**
 * The boundary of an axis aligned ellipse <code>Disk(c, {a, b})</code> or
 * <code>Circle(c, {a, b})</code> and the point of it which is nearest to a point <code>p</code>.
 *
 * <p>
 * With <code>p = c + {x, y}</code> the nearest point is
 * <code>c + {a^2*x/(a^2-r), b^2*y/(b^2-r)}</code>, where <code>r</code> is the smallest root of
 * <code>(r-a^2)^2*(r-b^2)^2 - a^2*x^2*(r-b^2)^2 - b^2*y^2*(r-a^2)^2</code>. On an axis of the
 * ellipse the point has a closed form.
 */
final class EllipseBoundary {

  private EllipseBoundary() {}

  /** Whether the region is a disk or circle with two radii and without angles. */
  static boolean isEllipse(IAST reg) {
    return (reg.isAST(S.Disk, 3) || reg.isAST(S.Circle, 3)) && reg.arg2().isList2()
        && reg.arg1().isList2();
  }

  /**
   * The vector from the nearest point of the boundary to <code>p</code>.
   *
   * @return {@link F#NIL} if a radius or coordinate isn't a real number or the root isn't found
   */
  private static @AllowNIL IExpr offset(IAST reg, IExpr p, EvalEngine engine) {
    RegionPrimitives.DiskSpec spec = RegionPrimitives.parseDisk(reg);
    if (spec == null || !p.isList2()) {
      return F.NIL;
    }
    IExpr v = engine.evaluate(F.Subtract(p, spec.center));
    IExpr a = spec.r1;
    IExpr b = spec.r2;
    if (!v.isList2() || !a.isRealResult() || !b.isRealResult() || !v.first().isRealResult()
        || !v.second().isRealResult() || !a.isPositiveResult() || !b.isPositiveResult()) {
      return F.NIL;
    }
    IExpr x = v.first();
    IExpr y = v.second();
    boolean inexact =
        reg.has(IExpr::isInexactNumber, false) || p.has(IExpr::isInexactNumber, false);
    if (inexact && !reg.has(e -> e instanceof INum && !e.isMachineNumber(), false)
        && !p.has(e -> e instanceof INum && !e.isMachineNumber(), false)) {
      return machineOffset(a.evalf(), b.evalf(), x.evalf(), y.evalf());
    }
    if (y.isZero()) {
      return axisOffset(x, a, b, false, engine);
    }
    if (x.isZero()) {
      return axisOffset(y, b, a, true, engine);
    }
    IExpr root;
    IExpr a2 = engine.evaluate(F.Sqr(a));
    IExpr b2 = engine.evaluate(F.Sqr(b));
    if (a2.isRational() && b2.isRational() && x.isRational() && y.isRational()) {
      IExpr polynomial = engine.evaluate(F.Expand(F.Subtract(
          F.Times(F.Sqr(F.Subtract(F.Slot1, a2)), F.Sqr(F.Subtract(F.Slot1, b2))),
          F.Plus(F.Times(a2, F.Sqr(x), F.Sqr(F.Subtract(F.Slot1, b2))),
              F.Times(b2, F.Sqr(y), F.Sqr(F.Subtract(F.Slot1, a2)))))));
      root = engine.evaluate(F.Root(F.Function(polynomial), F.C1));
    } else {
      return F.NIL;
    }
    // x - a^2*x/(a^2-r) = x + a^2*x/(r-a^2)
    return engine.evaluate(F.list(
        F.Plus(x, F.Times(a2, x, F.Power(F.Subtract(root, a2), F.CN1))),
        F.Plus(y, F.Times(b2, y, F.Power(F.Subtract(root, b2), F.CN1)))));
  }

  /**
   * The offset of a point at the distance <code>s</code> from the center on the axis with the half
   * length <code>a</code>. Near the center of a long axis two points of the boundary are nearest.
   */
  private static @AllowNIL IExpr axisOffset(IExpr s, IExpr a, IExpr b, boolean swap,
      EvalEngine engine) {
    IExpr focus2 = engine.evaluate(F.Subtract(F.Sqr(a), F.Sqr(b)));
    IExpr inner = engine.evaluate(F.Less(F.Times(F.Abs(s), a), focus2));
    IExpr along;
    IExpr across = F.C0;
    if (inner.isTrue()) {
      IExpr nearest = F.Times(F.Sqr(a), s, F.Power(focus2, F.CN1));
      along = F.Subtract(s, nearest);
      across = F.Times(F.CN1, b, F.Sqrt(F.Subtract(F.C1, F.Sqr(F.Divide(nearest, a)))));
    } else if (inner.isFalse()) {
      along = F.Subtract(s, s.isNegativeResult() ? F.Negate(a) : a);
    } else {
      return F.NIL;
    }
    return engine.evaluate(swap ? F.list(across, along) : F.list(along, across));
  }

  /**
   * The offset in machine numbers. The larger radius is the unit of length, so that the squares of
   * very large or very small radii don't leave the range of the numbers.
   */
  private static @AllowNIL IExpr machineOffset(double a, double b, double x, double y) {
    double unit = Math.max(a, b);
    a /= unit;
    b /= unit;
    x /= unit;
    y /= unit;
    double u;
    double v;
    if (y == 0.0 && Math.abs(x) * a < (a - b) * (a + b)) {
      // near the center of the long axis: two points of the boundary are nearest
      double nearest = a * a * x / ((a - b) * (a + b));
      u = x - nearest;
      v = -b * Math.sqrt((1.0 - nearest / a) * (1.0 + nearest / a));
    } else if (x == 0.0 && Math.abs(y) * b < (b - a) * (b + a)) {
      double nearest = b * b * y / ((b - a) * (b + a));
      u = -a * Math.sqrt((1.0 - nearest / b) * (1.0 + nearest / b));
      v = y - nearest;
    } else if (y == 0.0) {
      u = x - Math.copySign(a, x);
      v = 0.0;
    } else if (x == 0.0) {
      u = 0.0;
      v = y - Math.copySign(b, y);
    } else {
      // x - a^2*x/(a^2-r) = -r*x/(a^2-r)
      double root = machineRoot(a, b, x, y);
      u = -root * x / (a * a - root);
      v = -root * y / (b * b - root);
    }
    u *= unit;
    v *= unit;
    return Double.isFinite(u) && Double.isFinite(v) ? F.list(F.num(u), F.num(v)) : F.NIL;
  }

  /**
   * The smallest root for the radii <code>a, b</code> by bisection: the function decreases from
   * infinity at the left end.
   */
  private static double machineRoot(double a, double b, double x, double y) {
    double a2 = a * a;
    double b2 = b * b;
    double min = Math.min(a2, b2);
    double right = min;
    double left = min - Math.hypot(a * x, b * y) - Math.ulp(min);
    for (int i = 0; i < 1100; i++) {
      double middle = left + (right - left) / 2.0;
      if (middle <= left || middle >= right) {
        break;
      }
      double u = x / (a2 - middle);
      double v = y / (b2 - middle);
      if (a2 * u * u + b2 * v * v < 1.0) {
        left = middle;
      } else {
        right = middle;
      }
    }
    return left;
  }

  /**
   * The point of the ellipsoid with the semi-axes <code>axes</code> which is nearest to a point
   * <code>p</code> outside, in machine numbers. With <code>v = p - center</code> it is
   * <code>center + a_i^2*v_i/(a_i^2+t)</code> for the only positive root <code>t</code> of
   * <code>Sum((a_i*v_i/(a_i^2+t))^2) == 1</code>, whose left side decreases.
   *
   * @return {@link F#NIL} if there is no machine number in the arguments, or an argument isn't a
   *         real number
   */
  static @AllowNIL IExpr nearestFromOutside(IAST center, IAST axes, IAST p) {
    final int n = axes.argSize();
    if (!(center.has(IExpr::isMachineNumber, false) || axes.has(IExpr::isMachineNumber, false)
        || p.has(IExpr::isMachineNumber, false))) {
      return F.NIL;
    }
    final double[] a = new double[n];
    final double[] v = new double[n];
    double unit = 0.0;
    for (int i = 0; i < n; i++) {
      a[i] = axes.get(i + 1).evalfNaN();
      v[i] = p.get(i + 1).evalfNaN() - center.get(i + 1).evalfNaN();
      if (!(a[i] > 0.0) || !Double.isFinite(a[i]) || !Double.isFinite(v[i])) {
        return F.NIL;
      }
      unit = Math.max(unit, a[i]);
    }
    double right = 0.0;
    for (int i = 0; i < n; i++) {
      a[i] /= unit;
      v[i] /= unit;
      right = Math.hypot(right, a[i] * v[i]);
    }
    double left = 0.0;
    while (true) {
      final double middle = left + (right - left) / 2.0;
      if (middle <= left || middle >= right) {
        break;
      }
      double sum = 0.0;
      for (int i = 0; i < n; i++) {
        final double term = a[i] * v[i] / (a[i] * a[i] + middle);
        sum += term * term;
      }
      if (sum > 1.0) {
        left = middle;
      } else {
        right = middle;
      }
    }
    final double root = left;
    final double scale = unit;
    return F.mapRange(1, n + 1, i -> F.num(center.get(i).evalf()
        + scale * (a[i - 1] * a[i - 1] * v[i - 1] / (a[i - 1] * a[i - 1] + root))));
  }

  /** The point of the boundary nearest to <code>p</code>. */
  static @AllowNIL IExpr nearest(IAST reg, IExpr p, EvalEngine engine) {
    IExpr offset = offset(reg, p, engine);
    return offset.isList2() ? engine.evaluate(F.Subtract(p, offset)) : F.NIL;
  }

  /** The distance from <code>p</code> to the boundary. */
  static @AllowNIL IExpr distance(IAST reg, IExpr p, EvalEngine engine) {
    IExpr offset = offset(reg, p, engine);
    if (offset.isList2() && offset.first().isMachineNumber()
        && offset.second().isMachineNumber()) {
      return F.num(Math.hypot(offset.first().evalf(), offset.second().evalf()));
    }
    // the coordinates are real
    return offset.isList2()
        ? engine.evaluate(F.Sqrt(F.Plus(F.Sqr(offset.first()), F.Sqr(offset.second()))))
        : F.NIL;
  }
}
