package org.matheclipse.core.graphics.svg;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.AxisScaling;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/** Tick placement and label formatting for linear and logarithmic axes. */
public final class TickGenerator {

  private TickGenerator() {}

  /** A tick mark: a position in data coordinates and the text drawn next to it. */
  public static final class Tick {
    public final double value;
    public final String label;
    /** True for a labelled major tick, false for an unlabelled minor one. */
    public final boolean major;

    public Tick(double value, String label, boolean major) {
      this.value = value;
      this.label = label;
      this.major = major;
    }
  }

  /**
   * The positions of the major ticks of a linear axis and of the minor ticks between and beyond
   * them, out to the ends of the range: a major step of <code>2*10^k</code> is divided into 4
   * parts, a step of <code>10^k</code> or <code>5*10^k</code> into 5.
   *
   * @param min lower end of the visible range
   * @param max upper end of the visible range
   */
  public static List<Double> linearWithMinor(double min, double max) {
    List<Double> positions = new ArrayList<>();
    if (!Double.isFinite(min) || !Double.isFinite(max) || max <= min) {
      return positions;
    }
    double step = niceNumber((max - min) / 5.0, true);
    if (!(step > 0) || !Double.isFinite(step)) {
      return positions;
    }
    double mantissa = step / Math.pow(10, Math.floor(Math.log10(step) + 1e-9));
    int parts = Math.abs(mantissa - 2.0) < 1e-6 ? 4 : 5;
    double minor = step / parts;
    long firstIndex = (long) Math.ceil(min / minor - 1e-9);
    long lastIndex = (long) Math.floor(max / minor + 1e-9);
    if (lastIndex - firstIndex > 5000) {
      return positions;
    }
    for (long i = firstIndex; i <= lastIndex; i++) {
      double value = i * minor;
      if (value < min - 1e-12 || value > max + 1e-12) {
        continue;
      }
      positions.add(Math.abs(value) < minor * 1e-9 ? 0.0 : value);
    }
    return positions;
  }

  /**
   * About <code>count</code> round values strictly between <code>min</code> and <code>max</code>,
   * the multiples of a step of <code>1</code>, <code>2</code> or <code>5</code> times a power of
   * ten.
   *
   * @return an empty array if the range is empty or not finite
   */
  public static double[] interiorDivisions(double min, double max, int count) {
    if (!Double.isFinite(min) || !Double.isFinite(max) || max <= min || count < 1) {
      return new double[0];
    }
    double step = niceNumber((max - min) / count, true);
    if (!(step > 0) || !Double.isFinite(step)) {
      return new double[0];
    }
    long firstIndex = (long) Math.floor(min / step + 1e-9) + 1;
    long lastIndex = (long) Math.ceil(max / step - 1e-9) - 1;
    if (lastIndex < firstIndex || lastIndex - firstIndex > 1000) {
      return new double[0];
    }
    double[] values = new double[(int) (lastIndex - firstIndex + 1)];
    for (long i = firstIndex; i <= lastIndex; i++) {
      double value = i * step;
      values[(int) (i - firstIndex)] = Math.abs(value) < step * 1e-9 ? 0.0 : value;
    }
    return values;
  }

  /**
   * Ticks for a linear axis, chosen at "nice" round positions.
   *
   * @param min lower end of the visible range
   * @param max upper end of the visible range
   */
  public static List<Tick> linear(double min, double max) {
    List<Tick> ticks = new ArrayList<>();
    if (!Double.isFinite(min) || !Double.isFinite(max) || max <= min) {
      return ticks;
    }
    double step = niceNumber((max - min) / 5.0, true);
    if (!(step > 0) || !Double.isFinite(step)) {
      return ticks;
    }
    // walking by an index avoids the drift that repeated addition accumulates
    long firstIndex = (long) Math.ceil(min / step - 1e-9);
    long lastIndex = (long) Math.floor(max / step + 1e-9);
    if (lastIndex - firstIndex > 1000) {
      return ticks;
    }
    for (long i = firstIndex; i <= lastIndex; i++) {
      double value = i * step;
      if (value < min - 1e-12 || value > max + 1e-12) {
        continue;
      }
      // -0.0 and values that are zero within rounding both print as "0"
      if (Math.abs(value) < step * 1e-9) {
        value = 0.0;
      }
      ticks.add(new Tick(value, format(value, step), true));
    }
    return ticks;
  }

  /** Ticks for a logarithmic axis, at powers of ten and, when there is room, at 2 and 5. */
  public static List<Tick> logarithmic(double min, double max) {
    List<Tick> ticks = new ArrayList<>();
    double lo = min <= 0 ? Viewport2D.LOG_MIN_CLAMP : min;
    if (!Double.isFinite(lo) || !Double.isFinite(max) || max <= lo) {
      return ticks;
    }
    double logMin = Math.log10(lo);
    double logMax = Math.log10(max);
    double span = logMax - logMin;
    int startPow = (int) Math.floor(logMin);
    int endPow = (int) Math.ceil(logMax);
    if (endPow - startPow > 400) {
      return ticks;
    }
    if (span >= 3.0) {
      int stride = span >= 8.0 ? (int) Math.ceil(span / 8.0) : 1;
      for (int p = startPow; p <= endPow; p++) {
        if (Math.floorMod(p, stride) != 0) {
          continue;
        }
        double value = Math.pow(10, p);
        if (value >= lo && value <= max) {
          ticks.add(new Tick(value, powerLabel(p), true));
        }
      }
    } else {
      double[] mantissas = {1.0, 2.0, 5.0};
      for (int p = startPow; p <= endPow; p++) {
        double base = Math.pow(10, p);
        for (double m : mantissas) {
          double value = m * base;
          if (value >= lo && value <= max) {
            ticks
                .add(new Tick(value, m == 1.0 ? powerLabel(p) : format(value, value / 10.0), true));
          }
        }
      }
    }
    Collections.sort(ticks, (a, b) -> Double.compare(a.value, b.value));
    return ticks;
  }

  /** The least distance between two ticks of a scaled axis, as a part of its length. */
  private static final double LEAST_TICK_DISTANCE = 0.05;

  /**
   * Ticks for an axis with any monotonic scaling: the evenly spaced numbers of {@link #linear}, or
   * 0 and the numbers <code>1*10^k, 5*10^k</code> of both signs, whichever leave the smaller gap on
   * the axis.
   *
   * @param min lower end of the visible range, before the scaling
   * @param max upper end of the visible range, before the scaling
   */
  public static List<Tick> scaled(double min, double max, AxisScaling scaling) {
    final double from = scaling.apply(min);
    final double to = scaling.apply(max);
    if (!Double.isFinite(from) || !Double.isFinite(to) || from == to || !(max > min)) {
      return new ArrayList<>();
    }
    final List<Tick> candidates = new ArrayList<>();
    candidates.add(new Tick(0.0, "0", true));
    final double largest = Math.max(Math.abs(min), Math.abs(max));
    final int highest = (int) Math.floor(Math.log10(largest) + 1e-9);
    // the large ones first, which win where there is no room for all
    for (int p = highest; p > highest - MAX_TICK_DECADES; p--) {
      for (double mantissa : new double[] {5.0, 1.0}) {
        final double value = mantissa * Math.pow(10, p);
        final String label = trim(value);
        candidates.add(new Tick(value, label, true));
        candidates.add(new Tick(-value, "-" + label, true));
      }
    }
    final List<Tick> decades = spread(candidates, min, max, scaling);
    final List<Tick> even = spread(linear(min, max), min, max, scaling);
    return largestGap(even, from, to, scaling) <= largestGap(decades, from, to, scaling) ? even
        : decades;
  }

  /** How many powers of ten the ticks of a scaled axis reach down from the largest number. */
  private static final int MAX_TICK_DECADES = 12;

  /** The ticks in the range which keep their distance from the ones before them in the list. */
  private static List<Tick> spread(List<Tick> candidates, double min, double max,
      AxisScaling scaling) {
    final double least =
        LEAST_TICK_DISTANCE * Math.abs(scaling.apply(max) - scaling.apply(min));
    final double tolerance = 1e-9 * (max - min);
    final List<Tick> ticks = new ArrayList<>();
    for (Tick tick : candidates) {
      if (tick.value >= min - tolerance && tick.value <= max + tolerance) {
        final double position = scaling.apply(tick.value);
        if (Double.isFinite(position) && ticks.stream()
            .allMatch(other -> Math.abs(scaling.apply(other.value) - position) >= least)) {
          ticks.add(tick);
        }
      }
    }
    Collections.sort(ticks, (a, b) -> Double.compare(a.value, b.value));
    return ticks;
  }

  /** The largest part of an axis without a tick. */
  private static double largestGap(List<Tick> ticks, double from, double to,
      AxisScaling scaling) {
    double gap = 0.0;
    double last = from;
    for (Tick tick : ticks) {
      final double position = scaling.apply(tick.value);
      gap = Math.max(gap, Math.abs(position - last));
      last = position;
    }
    return Math.max(gap, Math.abs(to - last));
  }

  /**
   * The specification of the ticks or grid lines of an axis which is given as a function: its value
   * for the displayed range <code>min, max</code> of the axis.
   *
   * @return <code>spec</code> itself if it is a setting such as <code>Automatic</code> or a list of
   *         positions, <code>Automatic</code> if the value of the function is no list
   */
  public static IExpr forRange(IExpr spec, double min, double max) {
    if (spec == null || spec.isList() || spec.isNumber() || spec.isString() || spec.isTrue()
        || spec.isFalse() || spec.isNone() || spec == S.Automatic || spec == S.All
        || spec == S.Full || !(spec.isSymbol() || spec.isAST())) {
      return spec;
    }
    if (!Double.isFinite(min) || !Double.isFinite(max)) {
      return S.Automatic;
    }
    IExpr value = EvalEngine.get().evalQuiet(F.binaryAST2(spec, F.num(min), F.num(max)));
    return value.isList() ? ((IAST) value).normal(false) : S.Automatic;
  }

  /**
   * Interpret an explicit tick specification: a list whose entries are a bare position,
   * {@code {position, label}}, or {@code {position, label, length}}.
   *
   * @return the ticks, or {@code null} when {@code spec} is not an explicit list
   */
  public static List<Tick> explicit(IExpr spec) {
    if (spec == null || !spec.isList()) {
      return null;
    }
    List<Tick> ticks = new ArrayList<>();
    IAST list = (IAST) spec;
    for (int i = 1; i <= list.argSize(); i++) {
      IExpr entry = list.get(i);
      if (entry.isList() && ((IAST) entry).argSize() >= 1) {
        IAST pair = (IAST) entry;
        double value = ColorUtil.dbl(pair.arg1(), Double.NaN);
        if (Double.isNaN(value)) {
          continue;
        }
        String label =
            pair.argSize() >= 2 ? LabelText.of(pair.arg2()) : trim(value);
        ticks.add(new Tick(value, label, true));
      } else {
        double value = ColorUtil.dbl(entry, Double.NaN);
        if (!Double.isNaN(value)) {
          // an exact position is labelled the way it is written, Pi/2 as π/2 and 1/3 as 1/3
          ticks.add(new Tick(value, isExactLabel(entry) ? LabelText.of(entry) : trim(value), true));
        }
      }
    }
    return ticks;
  }

  /**
   * <code>true</code> for a tick position which is no machine number and not a plain integer
   * either: a fraction or an expression like <code>Pi/2</code>, which reads better as written.
   */
  private static boolean isExactLabel(IExpr position) {
    return position.isFraction() || !position.isNumber();
  }

  /**
   * Format a tick label for an axis whose ticks are {@code step} apart, so that neighbouring labels
   * carry just enough decimals to be distinct and no trailing zeros beyond that.
   */
  public static String format(double value, double step) {
    if (!Double.isFinite(value)) {
      return "";
    }
    if (value == 0.0) {
      return "0";
    }
    double absStep = Math.abs(step);
    int decimals = 0;
    if (absStep > 0 && absStep < 1) {
      decimals = (int) Math.ceil(-Math.log10(absStep) - 1e-9);
      decimals = Math.max(0, Math.min(10, decimals));
    }
    double absValue = Math.abs(value);
    if (absValue >= 1e6 || (absValue < SMALLEST_DECIMAL && absValue > 0)) {
      return scientific(value);
    }
    if (absValue < 1e-4) {
      // a value from 10^-5 on is written in decimals, with the digits it needs
      decimals = Math.max(decimals, 5);
    }
    BigDecimal rounded = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP);
    return trimZeros(rounded.toPlainString());
  }

  /** Format a value with no particular step in mind. */
  public static String trim(double value) {
    if (!Double.isFinite(value)) {
      return "";
    }
    if (value == 0.0) {
      return "0";
    }
    double absValue = Math.abs(value);
    if (absValue >= 1e6 || absValue < SMALLEST_DECIMAL) {
      return scientific(value);
    }
    BigDecimal rounded = new BigDecimal(value, new MathContext(6, RoundingMode.HALF_UP));
    return trimZeros(rounded.toPlainString());
  }

  /**
   * The smallest magnitude written in decimals, a little below <code>10^-5</code> so that a computed
   * tick at <code>10^-5</code> counts.
   */
  private static final double SMALLEST_DECIMAL = 1e-5 * (1 - 1e-9);

  /** A value as <code>mantissa×10ⁿ</code>, the exponent in superscript digits. */
  private static String scientific(double value) {
    String s = String.format(Locale.US, "%.2e", value);
    // the mantissa without trailing zeros, which read as false precision
    String[] parts = s.split("e");
    return trimZeros(parts[0]) + "\u00D710" + superscript(Integer.parseInt(parts[1]));
  }

  private static String superscript(int exponent) {
    String digits = Integer.toString(exponent);
    StringBuilder result = new StringBuilder(digits.length());
    for (int i = 0; i < digits.length(); i++) {
      char c = digits.charAt(i);
      result.append(c == '-' ? '\u207B' : SUPERSCRIPT_DIGITS.charAt(c - '0'));
    }
    return result.toString();
  }

  private static final String SUPERSCRIPT_DIGITS =
      "\u2070\u00B9\u00B2\u00B3\u2074\u2075\u2076\u2077\u2078\u2079";

  private static String trimZeros(String s) {
    if (s.indexOf('.') < 0) {
      return s;
    }
    String out = s;
    while (out.endsWith("0")) {
      out = out.substring(0, out.length() - 1);
    }
    if (out.endsWith(".")) {
      out = out.substring(0, out.length() - 1);
    }
    return out.isEmpty() || out.equals("-") ? "0" : out;
  }

  /** A power of ten, as a superscript when the exponent is large enough to be worth it. */
  private static String powerLabel(int exponent) {
    if (exponent >= -3 && exponent <= 3) {
      return trim(Math.pow(10, exponent));
    }
    return "10^" + exponent;
  }

  /** True when a label produced by {@link #logarithmic} needs superscript markup. */
  public static boolean isPowerLabel(String label) {
    return label != null && label.startsWith("10^");
  }

  /** The exponent part of a {@code 10^n} label. */
  public static String powerExponent(String label) {
    return label.substring(3);
  }

  /** Round a value to a "nice" number: 1, 2, 5 or 10 times a power of ten. */
  static double niceNumber(double range, boolean round) {
    if (!(range > 0) || !Double.isFinite(range)) {
      return 0;
    }
    double exponent = Math.floor(Math.log10(range));
    double fraction = range / Math.pow(10, exponent);
    double niceFraction;
    if (round) {
      if (fraction < 1.5) {
        niceFraction = 1;
      } else if (fraction < 3) {
        niceFraction = 2;
      } else if (fraction < 7) {
        niceFraction = 5;
      } else {
        niceFraction = 10;
      }
    } else {
      if (fraction <= 1) {
        niceFraction = 1;
      } else if (fraction <= 2) {
        niceFraction = 2;
      } else if (fraction <= 5) {
        niceFraction = 5;
      } else {
        niceFraction = 10;
      }
    }
    return niceFraction * Math.pow(10, exponent);
  }
}
