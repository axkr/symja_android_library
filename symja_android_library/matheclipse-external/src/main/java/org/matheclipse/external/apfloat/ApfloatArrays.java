package org.matheclipse.external.apfloat;

import java.math.BigDecimal;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;

/**
 * Operations on arrays of arbitrary precision numbers.
 */
public final class ApfloatArrays {

  private ApfloatArrays() {}

  public static Apfloat[][] realParts(Apcomplex[][] a) {
    final Apfloat[][] result = new Apfloat[a.length][];
    for (int i = 0; i < a.length; i++) {
      result[i] = new Apfloat[a[i].length];
      for (int j = 0; j < a[i].length; j++) {
        result[i][j] = a[i][j].real();
      }
    }
    return result;
  }

  /** The complex number with the exact values of two finite machine numbers, up to the digits. */
  public static Apcomplex exactValue(double re, double im, long digits) {
    return new Apcomplex(new Apfloat(new BigDecimal(re), digits),
        new Apfloat(new BigDecimal(im), digits));
  }

  /** The identity matrix, whose entries can be replaced by complex numbers. */
  static Apcomplex[][] identity(int n) {
    final Apcomplex[][] result = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        result[i][j] = i == j ? Apcomplex.ONE : Apcomplex.ZERO;
      }
    }
    return result;
  }

  /** The machine numbers next to the elements of <code>a</code>. */
  public static double[] doubleValues(Apfloat[] a) {
    final double[] result = new double[a.length];
    for (int i = 0; i < result.length; i++) {
      result[i] = a[i].doubleValue();
    }
    return result;
  }

  public static Apfloat max(Apfloat u, Apfloat v) {
    return u.compareTo(v) >= 0 ? u : v;
  }

  public static Apfloat maxAbs(Apfloat max, Apfloat value) {
    Apfloat abs = value.signum() < 0 ? value.negate() : value;
    return abs.compareTo(max) > 0 ? abs : max;
  }

  public static void sortRow(int[] columns, double[] values, Apfloat[] precise, int from,
      int to) {
    for (int a = from + 1; a < to; a++) {
      int c = columns[a];
      double v = values[a];
      Apfloat p = precise != null ? precise[a] : null;
      int b = a - 1;
      while (b >= from && columns[b] > c) {
        columns[b + 1] = columns[b];
        values[b + 1] = values[b];
        if (precise != null) {
          precise[b + 1] = precise[b];
        }
        b--;
      }
      columns[b + 1] = c;
      values[b + 1] = v;
      if (precise != null) {
        precise[b + 1] = p;
      }
    }
  }

  /** The machine number of <code>x</code>, or <code>0.0</code> if it isn't above a bound. */
  public static double significant(Apfloat x, Apfloat negligible) {
    return ApfloatMath.abs(x).compareTo(negligible) <= 0 ? 0.0 : x.doubleValue();
  }
}
