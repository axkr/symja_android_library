package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.Apint;

/**
 * The Riemann theta function <code>Exp(Pi*I*exponent)*factor*Sum(..)</code> of several variables.
 *
 * <p>
 * The modular transformations bring <code>W</code> next to the fundamental domain first: a reduced
 * basis of the lattice for the quadratic form <code>Im(W)</code>, integers added to
 * <code>Re(W)</code>, and the inversion of the first coordinate by Poisson's summation. The vector
 * is reduced by the quasi-periods. The sum then takes the lattice points of a small ellipsoid.
 */
public final class ApcomplexSiegelThetaMath {

  /** The largest number of terms of the sum. */
  private static final double MAX_TERMS = 3.0e7;

  /** The largest number of transformations; every one of them enlarges <code>Im(W)</code>. */
  private static final int MAX_REDUCTIONS = 10_000;

  private final int g;
  private final int precision;
  private final Apfloat pi;
  private final Apcomplex piI;
  private Apcomplex[][] w;
  private Apcomplex[] z;
  private Apcomplex exponent = Apcomplex.ZERO;
  private Apcomplex factor = Apcomplex.ONE;
  private Apcomplex sum = Apcomplex.ZERO;
  /** the scale of the largest term */
  private long largest = Long.MIN_VALUE;
  /** <code>Exp(Pi*I*w(k,k))</code> in the diagonal and <code>Exp(2*Pi*I*w(j,k))</code> */
  private Apcomplex[][] exponentials;

  /**
   * The function <code>Sum(Exp(Pi*I*((n+a).W.(n+a) + 2*(n+a).z)))</code>.
   *
   * @param matrix the symmetric matrix <code>W</code> with a positive definite imaginary part
   * @param vector the vector <code>z</code>
   * @param a the shift of the lattice
   * @param precision the working precision
   * @param digits the digits of the largest term down to which terms are added
   * @throws ArithmeticException if there are too many transformations or terms
   */
  public ApcomplexSiegelThetaMath(Apcomplex[][] matrix, Apcomplex[] vector, Apcomplex[] a,
      int precision, int digits) throws ApfloatRuntimeException {
    this.g = vector.length;
    this.precision = precision;
    this.pi = ApfloatMath.pi(precision);
    this.piI = new Apcomplex(Apfloat.ZERO, pi);
    this.w = new Apcomplex[g][];
    for (int i = 0; i < g; i++) {
      w[i] = matrix[i].clone();
    }
    this.z = vector.clone();
    // the characteristics are a shift by W.a+b
    final Apcomplex[] shift = multiply(w, a);
    for (int i = 0; i < g; i++) {
      exponent = exponent.add(a[i].multiply(shift[i].add(z[i]).add(z[i])));
      z[i] = z[i].add(shift[i]);
    }
    reduceMatrix();
    reduceVector();
    sumTerms(digits);
  }

  private static Apcomplex[] multiply(Apcomplex[][] m, Apcomplex[] v) {
    final Apcomplex[] result = new Apcomplex[v.length];
    for (int i = 0; i < v.length; i++) {
      result[i] = Apcomplex.ZERO;
      for (int j = 0; j < v.length; j++) {
        result[i] = result[i].add(m[i][j].multiply(v[j]));
      }
    }
    return result;
  }

  private static Apint round(Apfloat x) {
    return x.signum() == 0 ? Apint.ZERO : x.add(new Apfloat("0.5", x.precision())).floor();
  }

  /** The substitution <code>n(j) -> n(j) - q*n(k)</code> of the coordinates. */
  private void addMultiple(int k, int j, Apint q) {
    // the basis vector k becomes b(k) - q*b(j)
    for (int i = 0; i < g; i++) {
      w[i][k] = w[i][k].subtract(q.multiply(w[i][j]));
    }
    for (int i = 0; i < g; i++) {
      w[k][i] = w[k][i].subtract(q.multiply(w[j][i]));
    }
    z[k] = z[k].subtract(q.multiply(z[j]));
  }

  private void swap(int k, int j) {
    for (int i = 0; i < g; i++) {
      final Apcomplex t = w[i][k];
      w[i][k] = w[i][j];
      w[i][j] = t;
    }
    final Apcomplex[] row = w[k];
    w[k] = w[j];
    w[j] = row;
    final Apcomplex t = z[k];
    z[k] = z[j];
    z[j] = t;
  }

  /** A reduced basis for the quadratic form <code>Im(W)</code>, by the LLL algorithm. */
  private void reduceBasis() {
    int k = 1;
    while (k < g) {
      ApfloatHelperShim.checkInterrupted();
      for (int j = k - 1; j >= 0; j--) {
        final Apfloat[][] mu = orthogonalize(k + 1);
        final Apint q = round(mu[k][j]);
        if (q.signum() != 0) {
          addMultiple(k, j, q);
        }
      }
      final Apfloat[][] mu = orthogonalize(k + 1);
      // mu[i][i] is the squared length of the orthogonalized vector i
      final Apfloat bound = new Apfloat("0.99", precision)
          .subtract(mu[k][k - 1].multiply(mu[k][k - 1])).multiply(mu[k - 1][k - 1]);
      if (mu[k][k].compareTo(bound) >= 0) {
        k++;
      } else {
        swap(k, k - 1);
        k = Math.max(1, k - 1);
      }
    }
  }

  /** The coefficients of Gram and Schmidt, with the squared lengths in the diagonal. */
  private Apfloat[][] orthogonalize(int size) {
    final Apfloat[][] mu = new Apfloat[size][size];
    for (int i = 0; i < size; i++) {
      for (int j = 0; j <= i; j++) {
        Apfloat x = w[i][j].imag();
        for (int k = 0; k < j; k++) {
          x = x.subtract(mu[i][k].multiply(mu[j][k]).multiply(mu[k][k]));
        }
        if (j < i) {
          x = x.divide(mu[j][j]);
        } else if (x.signum() <= 0) {
          throw new ArithmeticException("the precision doesn't suffice");
        }
        mu[i][j] = x;
      }
    }
    return mu;
  }

  private void reduceMatrix() {
    for (int step = 0; step < MAX_REDUCTIONS; step++) {
      reduceBasis();
      for (int i = 0; i < g; i++) {
        for (int j = 0; j <= i; j++) {
          final Apint q = round(w[i][j].real());
          if (q.signum() != 0) {
            w[i][j] = w[i][j].subtract(q);
            if (i != j) {
              w[j][i] = w[i][j];
            } else {
              // Exp(Pi*I*q*n^2) == Exp(Pi*I*q*n)
              z[i] = z[i].add(q.divide(new Apfloat(2, precision)));
            }
          }
        }
      }
      final Apcomplex t = w[0][0];
      final Apfloat norm = t.real().multiply(t.real()).add(t.imag().multiply(t.imag()));
      if (norm.compareTo(new Apfloat("0.999", precision)) >= 0) {
        return;
      }
      invert();
    }
    throw new ArithmeticException("no reduced matrix");
  }

  /** Poisson's summation for the first coordinate. */
  private void invert() {
    final Apcomplex t = w[0][0];
    final Apcomplex q = z[0].divide(t);
    exponent = exponent.subtract(z[0].multiply(q));
    factor = factor.divide(ApcomplexMath.sqrt(new Apcomplex(t.imag(), t.real().negate())));
    final Apcomplex[] v = new Apcomplex[g];
    for (int i = 1; i < g; i++) {
      v[i] = w[i][0].divide(t);
    }
    for (int i = 1; i < g; i++) {
      z[i] = z[i].subtract(w[i][0].multiply(q));
      for (int j = 1; j <= i; j++) {
        w[i][j] = w[i][j].subtract(w[i][0].multiply(v[j]));
        w[j][i] = w[i][j];
      }
    }
    for (int i = 1; i < g; i++) {
      w[i][0] = v[i];
      w[0][i] = v[i];
    }
    w[0][0] = Apcomplex.ONE.divide(t).negate();
    z[0] = q;
  }

  /** Subtract periods and quasi-periods from the vector. */
  private void reduceVector() {
    final Apfloat[][] mu = orthogonalize(g);
    // solve Im(W).x == Im(z)
    final Apfloat[] x = new Apfloat[g];
    for (int i = 0; i < g; i++) {
      x[i] = z[i].imag();
      for (int j = 0; j < i; j++) {
        x[i] = x[i].subtract(mu[i][j].multiply(x[j]));
      }
    }
    final Apcomplex[] m = new Apcomplex[g];
    for (int i = g - 1; i >= 0; i--) {
      x[i] = x[i].divide(mu[i][i]);
      for (int j = i + 1; j < g; j++) {
        x[i] = x[i].subtract(mu[j][i].multiply(x[j]));
      }
    }
    for (int i = 0; i < g; i++) {
      m[i] = round(x[i]);
    }
    final Apcomplex[] shift = multiply(w, m);
    for (int i = 0; i < g; i++) {
      z[i] = z[i].subtract(shift[i]);
      exponent = exponent.subtract(m[i].multiply(shift[i].add(z[i]).add(z[i])));
    }
    for (int i = 0; i < g; i++) {
      z[i] = z[i].subtract(round(z[i].real()));
    }
  }

  /** The sum over the lattice points whose terms count for so many digits. */
  private void sumTerms(int digits) {
    final Apfloat[][] gram = orthogonalize(g);
    final double[][] mu = new double[g][g];
    final double[] y = new double[g];
    for (int i = 0; i < g; i++) {
      y[i] = z[i].imag().doubleValue();
      for (int j = 0; j <= i; j++) {
        mu[i][j] = gram[i][j].doubleValue();
      }
    }
    // the center c of the ellipsoid (n-c).Im(W).(n-c) <= radius solves Im(W).c == -Im(z)
    final double[] center = new double[g];
    for (int i = 0; i < g; i++) {
      center[i] = -y[i];
      for (int j = 0; j < i; j++) {
        center[i] -= mu[i][j] * center[j];
      }
    }
    for (int i = g - 1; i >= 0; i--) {
      center[i] /= mu[i][i];
      for (int j = i + 1; j < g; j++) {
        center[i] -= mu[j][i] * center[j];
      }
    }
    // a point next to the center, whose term is about the largest one
    final long[] n = new long[g];
    double radius = 0.0;
    for (int k = g - 1; k >= 0; k--) {
      final double middle = middle(k, mu, center, n);
      n[k] = Math.round(middle);
      radius += mu[k][k] * (n[k] - middle) * (n[k] - middle);
    }
    radius += (digits * Math.log(10.0) + 3.0 * g) / Math.PI;
    double count = 1.0;
    for (int k = 0; k < g; k++) {
      count *= Math.sqrt(Math.PI * radius / mu[k][k]);
    }
    // the volume of the ellipsoid is count/Gamma(g/2+1)
    for (double x = 0.5 * g; x > 0.0; x--) {
      count /= x;
    }
    if (g % 2 == 1) {
      count /= Math.sqrt(Math.PI);
    }
    if (count > MAX_TERMS) {
      throw new ArithmeticException("too many terms");
    }
    exponentials = new Apcomplex[g][g];
    final Apcomplex[] linear = new Apcomplex[g];
    for (int i = 0; i < g; i++) {
      linear[i] = ApcomplexMath.exp(piI.multiply(z[i].add(z[i])));
      for (int j = 0; j <= i; j++) {
        exponentials[i][j] = exponentials[j][i] = ApcomplexMath
            .exp(piI.multiply(i == j ? w[i][j] : w[i][j].add(w[i][j])));
      }
    }
    enumerate(g - 1, radius, mu, center, n, Apcomplex.ONE, linear);
  }

  /** The center of the coordinate <code>k</code> for the given coordinates behind it. */
  private double middle(int k, double[][] mu, double[] center, long[] n) {
    double middle = center[k];
    for (int i = k + 1; i < g; i++) {
      middle -= mu[i][k] * (n[i] - center[i]);
    }
    return middle;
  }

  /**
   * Add the terms with the given coordinates behind <code>k</code>. The quadratic form is
   * <code>Sum(mu(j,j)*(x(j)+Sum(mu(i,j)*x(i), i>j))^2)</code> with <code>x = n - center</code>.
   * For the coordinate <code>m = n(k)</code> the term is multiplied by
   * <code>linear(k)^m*Exp(Pi*I*w(k,k)*m^2)</code>, and <code>linear(j)</code> by
   * <code>Exp(2*Pi*I*w(j,k)*m)</code>.
   */
  private void enumerate(int k, double radius, double[][] mu, double[] center, long[] n,
      Apcomplex term, Apcomplex[] linear) {
    final double middle = middle(k, mu, center, n);
    final double range = Math.sqrt(Math.max(0.0, radius) / mu[k][k]);
    final long from = (long) Math.ceil(middle - range);
    final long to = (long) Math.floor(middle + range);
    if (from > to) {
      return;
    }
    ApfloatHelperShim.checkInterrupted();
    // outwards from the largest term, so that the errors of the products stay small
    final long start = Math.max(from, Math.min(to, Math.round(middle)));
    final Apcomplex diagonal = exponentials[k][k];
    final Apcomplex square = diagonal.multiply(diagonal);
    final Apcomplex first = term.multiply(ApcomplexMath.pow(linear[k], start))
        .multiply(ApcomplexMath.pow(diagonal, start * start));
    for (int side = 1; side >= -1; side -= 2) {
      final long end = side > 0 ? to : from;
      // the quotient of the terms of m+side and m
      Apcomplex quotient = (side > 0 ? linear[k] : Apcomplex.ONE.divide(linear[k]))
          .multiply(ApcomplexMath.pow(diagonal, 2 * side * start + 1));
      Apcomplex next = first;
      for (long m = start; side * m <= side * end; m += side) {
        if (m != start) {
          next = next.multiply(quotient);
          quotient = quotient.multiply(square);
        } else if (side < 0) {
          continue;
        }
        if (k == 0) {
          sum = sum.add(next);
          largest = Math.max(largest, next.scale());
        } else {
          n[k] = m;
          final Apcomplex[] inner = new Apcomplex[k];
          for (int j = 0; j < k; j++) {
            inner[j] = linear[j].multiply(ApcomplexMath.pow(exponentials[j][k], m));
          }
          enumerate(k - 1, radius - mu[k][k] * (m - middle) * (m - middle), mu, center, n, next,
              inner);
        }
      }
    }
  }

  /** The digits lost by the cancellation of the terms. */
  public int lostDigits() {
    return sum.equals(Apcomplex.ZERO) ? precision
        : (int) Math.max(0L, Math.min(precision, largest - sum.scale()));
  }

  /** The value of the function. */
  public Apcomplex value() throws ApfloatRuntimeException {
    return ApcomplexMath.exp(piI.multiply(exponent)).multiply(factor).multiply(sum);
  }

  /** The pivots of a symmetric matrix, or <code>null</code> if it isn't positive definite. */
  public static double[] pivots(Apfloat[][] y) {
    final int g = y.length;
    final Apfloat[][] m = new Apfloat[g][];
    for (int i = 0; i < g; i++) {
      m[i] = y[i].clone();
    }
    final double[] pivots = new double[g];
    for (int k = 0; k < g; k++) {
      if (m[k][k].signum() <= 0) {
        return null;
      }
      pivots[k] = m[k][k].doubleValue();
      for (int i = k + 1; i < g; i++) {
        final Apfloat q = m[i][k].divide(m[k][k]);
        for (int j = k + 1; j < g; j++) {
          m[i][j] = m[i][j].subtract(q.multiply(m[k][j]));
        }
      }
    }
    return pivots;
  }
}
