package org.matheclipse.core.numerics.functions;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * The Airy functions <code>Ai</code>, <code>Bi</code> and their derivatives for real machine
 * numbers up to {@link #MAX_ARGUMENT}.
 *
 * <p>
 * The arbitrary precision series takes about 45 ms for each value. Here the values are Taylor
 * polynomials of <code>w'' = x*w</code> at the nearest multiple of <code>1/2</code>. The values at
 * these points come from the series at <code>0</code> with enough digits for the cancellation, once
 * for all calls. Against a 30 digit reference the error is below <code>5*10^(-15)</code>
 * relative to the size of the function, which is its amplitude for a negative argument.
 */
public final class RealAiry {

  /** The largest absolute value of the argument. */
  public static final double MAX_ARGUMENT = 12.0;

  /** <code>Ai(0)</code> */
  private static final BigDecimal AI_ZERO =
      new BigDecimal("0.355028053887817239260063186004183176397979174199177240583327");

  /** <code>-Ai'(0)</code> */
  private static final BigDecimal MINUS_AI_PRIME_ZERO =
      new BigDecimal("0.258819403792806798405183560189203963479091138354934582210002");

  private static final MathContext DIGITS = new MathContext(60);

  /** The distance of the points is <code>1/POINTS</code>. */
  private static final int POINTS = 2;

  private static final int LAST = (int) MAX_ARGUMENT * POINTS;

  /** The values <code>{Ai, Ai', Bi, Bi'}</code> at the points. */
  private static final double[][] VALUES = new double[2 * LAST + 1][];

  static {
    for (int i = -LAST; i <= LAST; i++) {
      VALUES[i + LAST] = seriesAtZero(BigDecimal.valueOf(i).divide(BigDecimal.valueOf(POINTS)));
    }
  }

  private RealAiry() {}

  private static double[] seriesAtZero(BigDecimal x) {
    final BigDecimal square = x.multiply(x);
    final BigDecimal cube = square.multiply(x);
    final BigDecimal limit = BigDecimal.ONE.movePointLeft(60);
    // f = 1+x^3/6+... and g = x+x^4/12+... with the derivatives
    BigDecimal f = BigDecimal.ONE;
    BigDecimal g = x;
    BigDecimal df = BigDecimal.ZERO;
    BigDecimal dg = BigDecimal.ONE;
    BigDecimal fTerm = BigDecimal.ONE;
    // the term of g without one factor x
    BigDecimal gTerm = BigDecimal.ONE;
    for (int k = 3;; k += 3) {
      // the derivative of x^k/... is k*x^(k-1)/..., from the term before
      df = df.add(fTerm.multiply(square).divide(BigDecimal.valueOf(k - 1L), DIGITS));
      fTerm = fTerm.multiply(cube).divide(BigDecimal.valueOf(k * (k - 1L)), DIGITS);
      gTerm = gTerm.multiply(cube).divide(BigDecimal.valueOf(k * (k + 1L)), DIGITS);
      f = f.add(fTerm);
      g = g.add(gTerm.multiply(x));
      dg = dg.add(gTerm.multiply(BigDecimal.valueOf(k + 1L)));
      final BigDecimal size = fTerm.abs().add(gTerm.abs());
      if (size.multiply(BigDecimal.valueOf(100L * k)).compareTo(limit) < 0) {
        break;
      }
    }
    final BigDecimal root = BigDecimal.valueOf(3).sqrt(DIGITS);
    final BigDecimal a = f.multiply(AI_ZERO);
    final BigDecimal b = g.multiply(MINUS_AI_PRIME_ZERO);
    final BigDecimal da = df.multiply(AI_ZERO);
    final BigDecimal db = dg.multiply(MINUS_AI_PRIME_ZERO);
    return new double[] {a.subtract(b).doubleValue(), da.subtract(db).doubleValue(),
        a.add(b).multiply(root).doubleValue(), da.add(db).multiply(root).doubleValue()};
  }

  /**
   * @param x an argument with <code>Abs(x)&lt;=MAX_ARGUMENT</code>
   * @param second <code>Bi</code> instead of <code>Ai</code>
   * @param derivative the derivative of the function
   */
  public static double value(double x, boolean second, boolean derivative) {
    final int index = (int) Math.rint(x * POINTS);
    final double point = index / (double) POINTS;
    final double h = x - point;
    final double[] values = VALUES[index + LAST];
    final double w = values[second ? 2 : 0];
    final double dw = values[second ? 3 : 1];
    // the coefficients c(k) of h^k: (k+1)*(k+2)*c(k+2) = point*c(k)+c(k-1)
    double before = 0.0;
    double current = w;
    double next = dw;
    double power = h;
    double sum = 0.0;
    double last = Double.MAX_VALUE;
    for (int k = 0; k < 60; k++) {
      final double following = (point * current + before) / ((k + 1.0) * (k + 2.0));
      // the term of c(k+2), as the first two are added at the end
      final double term =
          derivative ? (k + 2.0) * following * power : following * power * h;
      sum += term;
      power *= h;
      before = current;
      current = next;
      next = following;
      // one term alone can be zero: every third one is at the point 0
      if (Math.abs(term) + last <= 1.0e-19 * (Math.abs(w) + Math.abs(dw))) {
        break;
      }
      last = Math.abs(term);
    }
    return derivative ? dw + sum : w + (dw * h + sum);
  }
}
