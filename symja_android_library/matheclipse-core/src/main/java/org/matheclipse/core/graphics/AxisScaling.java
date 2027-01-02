package org.matheclipse.core.graphics;

import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The scaling of one axis of a three dimensional graphic, an element of the option
 * <code>ScalingFunctions</code>: a named scaling or a pair <code>{f, g}</code> of a monotonic
 * function and its inverse.
 */
public final class AxisScaling {

  public static final AxisScaling IDENTITY = new AxisScaling("Identity", x -> x, u -> u);

  public static final AxisScaling LOG =
      new AxisScaling("Log", x -> x > 0.0 ? Math.log10(x) : Double.NaN, u -> Math.pow(10.0, u));

  public static final AxisScaling REVERSE = new AxisScaling("Reverse", x -> -x, u -> -u);

  /** A logarithmic scaling to both sides of zero: <code>Sign(x)*Log(1+Abs(x))</code>. */
  public static final AxisScaling SIGNED_LOG =
      new AxisScaling("SignedLog", x -> Math.copySign(Math.log1p(Math.abs(x)), x),
          u -> Math.copySign(Math.expm1(Math.abs(u)), u));

  /** The part of a range which is left out at an end where the scaling has no finite value. */
  private static final double SINGULAR_END = 1.0e-3;

  private final String name;
  private final DoubleUnaryOperator function;
  private final DoubleUnaryOperator inverse;

  private AxisScaling(String name, DoubleUnaryOperator function, DoubleUnaryOperator inverse) {
    this.name = name;
    this.function = function;
    this.inverse = inverse;
  }

  /**
   * The scaling of one axis, whose name is a string or a symbol; {@link #IDENTITY} for a value which
   * is none.
   */
  public static AxisScaling of(IExpr value) {
    if (isFunctionPair(value)) {
      return new AxisScaling("Function", numeric(value.first()), numeric(value.second()));
    }
    if (value.isString() || value.isSymbol()) {
      for (AxisScaling scaling : new AxisScaling[] {LOG, REVERSE, SIGNED_LOG}) {
        if (scaling.name.equalsIgnoreCase(value.toString())) {
          return scaling;
        }
      }
    }
    return IDENTITY;
  }

  /**
   * The scalings of the x, the y and the z axis: a list has one for each axis, a single one belongs
   * to the z axis.
   *
   * @param option the value of the option <code>ScalingFunctions</code>
   */
  public static AxisScaling[] ofOption(IExpr option) {
    if (option.isList() && option.argSize() >= 3) {
      final IAST list = (IAST) option;
      return new AxisScaling[] {of(list.arg1()), of(list.arg2()), of(list.arg3())};
    }
    return new AxisScaling[] {IDENTITY, IDENTITY, of(option)};
  }

  /** Whether <code>value</code> is a list of two functions, not of two names. */
  private static boolean isFunctionPair(IExpr value) {
    return value.isList2() && isFunction(value.first()) && isFunction(value.second());
  }

  private static boolean isFunction(IExpr value) {
    return !value.isNone() && !value.isAutomatic() && (value.isSymbol() || value.isFunction());
  }

  private static DoubleUnaryOperator numeric(IExpr function) {
    return x -> EvalEngine.get().evalQuiet(F.unaryAST1(function, F.num(x))).evalfNaN();
  }

  public String name() {
    return name;
  }

  public boolean isIdentity() {
    return this == IDENTITY;
  }

  /** The place of the coordinate <code>x</code> on the axis, <code>NaN</code> if it has none. */
  public double apply(double x) {
    return function.applyAsDouble(x);
  }

  /** The coordinate at the place <code>u</code> of the axis. */
  public double invert(double u) {
    return inverse.applyAsDouble(u);
  }

  /** The slope of the scaling at the coordinate <code>x</code>. */
  public double slope(double x) {
    if (isIdentity()) {
      return 1.0;
    }
    final double h = 1.0e-6 * Math.max(Math.abs(x), 1.0e-6);
    double low = x - h;
    double high = x + h;
    double from = apply(low);
    double to = apply(high);
    if (!Double.isFinite(from)) {
      low = x;
      from = apply(x);
    } else if (!Double.isFinite(to)) {
      high = x;
      to = apply(x);
    }
    return (to - from) / (high - low);
  }

  /**
   * The part of the range from <code>min</code> to <code>max</code> where the scaling is finite: an
   * end without a finite value moves to the place where the values begin, like the one of a
   * logarithm at 0, and from there inwards by a small part of the range.
   *
   * @return <code>{min, max}</code> or <code>null</code> if the scaling isn't defined on the range
   */
  public double[] finiteRange(double min, double max) {
    final boolean hasLow = Double.isFinite(apply(min));
    final boolean hasHigh = Double.isFinite(apply(max));
    final double inside = hasHigh ? max : hasLow ? min : finiteInside(min, max);
    if (Double.isNaN(inside)) {
      return null;
    }
    final double start = hasLow ? min : singularEnd(min, inside);
    final double end = hasHigh ? max : singularEnd(max, inside);
    final double margin = SINGULAR_END * (end - start);
    final double low = hasLow ? min : start + margin;
    final double high = hasHigh ? max : end - margin;
    final double from = apply(low);
    final double to = apply(high);
    return Double.isFinite(from) && Double.isFinite(to) && from != to ? new double[] {low, high}
        : null;
  }

  /** A point between the ends at which the scaling is finite, or <code>NaN</code>. */
  private double finiteInside(double min, double max) {
    for (int parts = 2; parts <= 16; parts *= 2) {
      for (int i = 1; i < parts; i += 2) {
        final double x = min + (max - min) * i / parts;
        if (Double.isFinite(apply(x))) {
          return x;
        }
      }
    }
    return Double.NaN;
  }

  /**
   * The place where the values of the scaling begin.
   *
   * @param outside a point where the scaling isn't finite, and <code>inside</code> one where it is
   */
  private double singularEnd(double outside, double inside) {
    for (int i = 0; i < 60; i++) {
      final double middle = outside + (inside - outside) / 2.0;
      if (Double.isFinite(apply(middle))) {
        inside = middle;
      } else {
        outside = middle;
      }
    }
    return outside;
  }

  /**
   * The normal of a surface after the scaling of the space.
   *
   * @param at the point of the surface before the scaling
   */
  public static double[] scaledNormal(AxisScaling[] scaling, double[] normal, double[] at) {
    return normal(scaling, normal, at, false);
  }

  /**
   * The normal before the scaling of the space, of a surface with the given one after it.
   *
   * @param at the point of the surface before the scaling
   */
  public static double[] unscaledNormal(AxisScaling[] scaling, double[] normal, double[] at) {
    return normal(scaling, normal, at, true);
  }

  private static double[] normal(AxisScaling[] scaling, double[] normal, double[] at,
      boolean unscaled) {
    if (isIdentity(scaling)) {
      return normal;
    }
    final double[] result = new double[3];
    double square = 0.0;
    for (int c = 0; c < 3; c++) {
      final double slope = scaling[c].slope(at[c]);
      result[c] = unscaled ? normal[c] * slope : normal[c] / slope;
      square += result[c] * result[c];
    }
    final double length = Math.sqrt(square);
    if (!Double.isFinite(length) || !(length > 0.0)) {
      return normal;
    }
    for (int c = 0; c < 3; c++) {
      result[c] /= length;
    }
    return result;
  }

  public static boolean isIdentity(AxisScaling[] scaling) {
    return scaling[0].isIdentity() && scaling[1].isIdentity() && scaling[2].isIdentity();
  }

  /**
   * Whether the scaling shows the space as in a mirror, which turns the faces of a surface round.
   *
   * @param at a point where the scaling is defined
   */
  public static boolean isMirrored(AxisScaling[] scaling, double[] at) {
    boolean mirrored = false;
    for (int c = 0; c < 3; c++) {
      mirrored ^= scaling[c].slope(at[c]) < 0.0;
    }
    return mirrored;
  }
}
