package org.matheclipse.external.apfloat;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * The solution of a system of differential equations in more than machine precision: a Taylor
 * polynomial for every component of the state on every step of the integration.
 */
public final class ApfloatTaylorModel implements Serializable {
  private static final long serialVersionUID = 5178036625142840193L;

  /** The polynomials of one step. */
  public static final class Piece implements Serializable {
    private static final long serialVersionUID = -2960446413216217415L;

    /** The lower end of the step. */
    final double low;
    /** The point which the polynomials are expanded at. */
    final Apfloat center;
    /** The coefficients of every component, ascending. */
    final Apfloat[][] coefficients;

    public Piece(double low, Apfloat center, Apfloat[][] coefficients) {
      this.low = low;
      this.center = center;
      this.coefficients = coefficients;
    }
  }

  private final Piece[] pieces;
  /** The digits which the polynomials were computed with. */
  private final long workingDigits;
  /** The digits of the values. */
  private final long precision;

  public ApfloatTaylorModel(List<Piece> pieces, long workingDigits, long precision) {
    this.pieces = pieces.toArray(new Piece[0]);
    Arrays.sort(this.pieces, Comparator.comparingDouble(piece -> piece.low));
    this.workingDigits = workingDigits;
    this.precision = precision;
  }

  public long precision() {
    return precision;
  }

  public long workingDigits() {
    return workingDigits;
  }

  /** The lower ends of the steps, ascending. */
  public double[] stepTimes() {
    return Arrays.stream(pieces).mapToDouble(piece -> piece.low).toArray();
  }

  /** The derivative <code>order</code> of the component at <code>t</code>, by Horner's rule. */
  public Apfloat valueAt(Apfloat t, int component, int order) {
    final double time = t.doubleValue();
    int low = 0;
    int high = pieces.length - 1;
    while (low < high) {
      final int middle = (low + high + 1) >>> 1;
      if (pieces[middle].low <= time) {
        low = middle;
      } else {
        high = middle - 1;
      }
    }
    final Piece piece = pieces[low];
    final Apfloat[] c = piece.coefficients[component];
    final FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingDigits);
    final Apfloat x = h.subtract(t, piece.center);
    Apfloat sum = Apfloat.ZERO;
    for (int k = c.length - 1; k >= order; k--) {
      Apfloat term = c[k];
      for (int j = 0; j < order; j++) {
        term = h.multiply(term, new Apfloat(k - j));
      }
      sum = h.add(h.multiply(sum, x), term);
    }
    return sum;
  }

  /** The derivative <code>order</code> of the component at the machine number <code>t</code>. */
  public double valueAt(double t, int component, int order) {
    return valueAt(new Apfloat(t, workingDigits), component, order).doubleValue();
  }

  /**
   * The derivative <code>order</code> of the component at <code>t</code>, with <code>digits</code>
   * digits.
   */
  public Apfloat valueAt(Apfloat t, int component, int order, long digits) {
    return valueAt(t, component, order).precision(digits);
  }

  /** The natural logarithm of the magnitude, which may be beyond the range of a machine number. */
  public static double logarithm(Apfloat x) {
    if (x.signum() == 0) {
      return Double.NEGATIVE_INFINITY;
    }
    final long scale = x.scale();
    return Math.log(Math.abs(ApfloatMath.scale(x, -scale).doubleValue()))
        + scale * Math.log(10.0);
  }
}
