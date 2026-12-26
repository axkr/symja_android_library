package org.matheclipse.core.reflection.system;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.hipparchus.analysis.solvers.LaguerreSolver;
import org.hipparchus.complex.Complex;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The scaling function <code>WaveletPhi(wave, x)</code> and the wavelet function
 * <code>WaveletPsi(wave, x)</code> of the orthogonal wavelet families with compact support:
 * <code>HaarWavelet()</code>, <code>DaubechiesWavelet(n)</code> (default <code>n = 2</code>),
 * <code>SymletWavelet(n)</code> (default <code>n = 4</code>) and <code>CoifletWavelet(n)</code>
 * (default <code>n = 2</code>), and of the band limited <code>ShannonWavelet()</code> and
 * <code>MeyerWavelet(n)</code>.
 *
 * <p>
 * The low pass filter <code>h</code> of length <code>2n</code> (normalized to
 * <code>Total(h) == Sqrt(2)</code>) comes from the spectral factorization of the Daubechies
 * polynomial: the minimum phase factor for Daubechies wavelets, the factor with the most nearly
 * linear phase for symlets, oriented so that its energy lies in the first half. The scaling
 * function solves the refinement equation <code>phi(x) == Sqrt(2)*Sum(h_k*phi(2*x-k))</code> on
 * the support <code>[0, 2n-1]</code>, and the wavelet is
 * <code>psi(x) == Sqrt(2)*Sum((-1)^k*h_(1-k)*phi(2*x-k))</code> on the support
 * <code>[1-n, n]</code>.
 *
 * <p>
 * A machine number <code>x</code> is a dyadic rational, so the values are computed exactly up to
 * rounding: the integer values <code>phi(0), phi(1), ...</code> are the eigenvector of the
 * refinement matrix for the eigenvalue <code>1</code>, and each binary digit of the fractional
 * part of <code>x</code> applies one of the two refinement matrices to that vector. This also
 * works for the rough scaling functions of short filters, which no interpolation on a grid
 * resolves. An exact number <code>x</code> gives a machine number too; a symbolic argument gives a
 * <code>Piecewise</code> function for the Haar wavelet and leaves the other calls unevaluated.
 */
public class WaveletFunctions {

  /**
   * A wavelet family like <code>DaubechiesWavelet(n)</code>: the parameters left out take their
   * default values, <code>DaubechiesWavelet()</code> is <code>DaubechiesWavelet(2)</code>.
   */
  public static final class WaveletFamily extends AbstractEvaluator {
    private final IExpr[] defaults;
    private final int[] argSize;

    public WaveletFamily(IExpr... defaults) {
      this.defaults = defaults;
      this.argSize = new int[] {0, defaults.length};
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int n = ast.argSize();
      if (n >= defaults.length) {
        return F.NIL;
      }
      IASTAppendable result = ast.copyAppendable(defaults.length - n);
      for (int i = n; i < defaults.length; i++) {
        result.append(defaults[i]);
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return argSize;
    }
  }


  /** The largest order of a wavelet family, beyond which the root finding loses its accuracy. */
  private static final int MAX_ORDER = 20;

  /** The filters and integer values of the scaling functions computed so far. */
  private static final Map<String, Scaling> CACHE = new ConcurrentHashMap<>();

  /** The low pass filter of a wavelet and its scaling function at the integers. */
  private static final class Scaling {
    /**
     * the refinement coefficients <code>c_k == Sqrt(2)*h_k</code> of the low pass filter, with
     * <code>Total(c) == 2</code>
     */
    final double[] c;
    /** <code>phi(0), phi(1), ..., phi(c.length-2)</code> */
    final double[] integerValues;

    Scaling(double[] c) {
      this.c = c;
      this.integerValues = integerValues(c);
    }

    /** A filter only, without the values of the scaling function. */
    Scaling(double[] c, boolean values) {
      this.c = c;
      this.integerValues = values ? integerValues(c) : null;
    }

    /** The order <code>n</code> of the wavelet, half the filter length. */
    int order() {
      return c.length / 2;
    }

    /**
     * <code>{phi(y), phi(y+1), ..., phi(y+L-2)}</code> for <code>0 <= y < 1</code>, where
     * <code>L</code> is the filter length.
     */
    double[] values(double y) {
      int[] digits = new int[64];
      int count = 0;
      while (y > 0.0 && count < digits.length) {
        y *= 2.0;
        int digit = y >= 1.0 ? 1 : 0;
        y -= digit;
        digits[count++] = digit;
      }
      double[] v = integerValues.clone();
      for (int i = count - 1; i >= 0; i--) {
        v = refine(c, digits[i], v);
      }
      return v;
    }

    double phi(double x) {
      double n = Math.floor(x);
      if (n < 0 || n > c.length - 2) {
        return 0.0;
      }
      return values(x - n)[(int) n];
    }

    double psi(double x) {
      double t = 2.0 * x;
      double n = Math.floor(t);
      int length = c.length;
      if (n < 2 - length || n > length - 1) {
        return 0.0;
      }
      double[] v = values(t - n);
      int shift = (int) n;
      double sum = 0.0;
      for (int j = 0; j <= length - 2; j++) {
        // phi(t - k) with k = shift - j, weighted by (-1)^k * c_(1-k)
        int k = shift - j;
        int m = 1 - k;
        if (m >= 0 && m < length) {
          sum += ((k & 1) == 0 ? c[m] : -c[m]) * v[j];
        }
      }
      return sum;
    }
  }

  /**
   * <code>v(y) == T_d . v(2*y-d)</code> with <code>(T_d)_(k,j) == c_(2*k+d-j)</code>, the
   * refinement equation on the vector of the shifted values.
   */
  private static double[] refine(double[] c, int digit, double[] v) {
    int size = v.length;
    double[] result = new double[size];
    for (int k = 0; k < size; k++) {
      double sum = 0.0;
      for (int j = 0; j < size; j++) {
        int m = 2 * k + digit - j;
        if (m >= 0 && m < c.length) {
          sum += c[m] * v[j];
        }
      }
      result[k] = sum;
    }
    return result;
  }

  /**
   * The scaling function at the integers <code>0, 1, ..., L-2</code>: the eigenvector of
   * <code>T_0</code> for the eigenvalue <code>1</code>, normalized to the sum <code>1</code>.
   */
  private static double[] integerValues(double[] c) {
    int size = c.length - 1;
    double[][] a = new double[size][size + 1];
    for (int k = 0; k < size; k++) {
      for (int j = 0; j < size; j++) {
        int m = 2 * k - j;
        a[k][j] = (m >= 0 && m < c.length ? c[m] : 0.0) - (k == j ? 1.0 : 0.0);
      }
    }
    // the equations are dependent: one of them is replaced by the normalization
    for (int j = 0; j < size; j++) {
      a[size - 1][j] = 1.0;
    }
    a[size - 1][size] = 1.0;
    return solve(a, size);
  }

  /** Gaussian elimination with partial pivoting of the augmented matrix <code>a</code>. */
  private static double[] solve(double[][] a, int size) {
    for (int col = 0; col < size; col++) {
      int pivot = col;
      for (int row = col + 1; row < size; row++) {
        if (Math.abs(a[row][col]) > Math.abs(a[pivot][col])) {
          pivot = row;
        }
      }
      double[] swap = a[col];
      a[col] = a[pivot];
      a[pivot] = swap;
      if (a[col][col] == 0.0) {
        return null;
      }
      for (int row = col + 1; row < size; row++) {
        double factor = a[row][col] / a[col][col];
        if (factor != 0.0) {
          for (int j = col; j <= size; j++) {
            a[row][j] -= factor * a[col][j];
          }
        }
      }
    }
    double[] x = new double[size];
    for (int row = size - 1; row >= 0; row--) {
      double sum = a[row][size];
      for (int j = row + 1; j < size; j++) {
        sum -= a[row][j] * x[j];
      }
      x[row] = sum / a[row][row];
    }
    return x;
  }

  /**
   * The roots <code>z</code> inside the unit circle of the factors of the Daubechies polynomial
   * <code>Sum(Binomial(n-1+k, k)*y^k, {k, 0, n-1})</code> with <code>y == (2-z-1/z)/4</code>,
   * grouped so that a complex conjugate pair forms one group.
   */
  private static Complex[][] rootGroups(int n) {
    if (n <= 1) {
      return new Complex[0][];
    }
    double[] coefficients = new double[n];
    double binomial = 1.0;
    for (int k = 0; k < n; k++) {
      coefficients[k] = binomial;
      // Binomial(n+k, k+1) from Binomial(n-1+k, k)
      binomial = binomial * (n + k) / (k + 1);
    }
    Complex[] yRoots;
    try {
      yRoots = new LaguerreSolver(1.0e-15).solveAllComplex(coefficients, 100_000, 1.0);
    } catch (MathRuntimeException mre) {
      return null;
    }
    Complex[] zRoots = new Complex[yRoots.length];
    for (int i = 0; i < yRoots.length; i++) {
      // z^2 - (2-4*y)*z + 1 == 0, whose roots are z and 1/z
      Complex b = new Complex(2.0, 0.0).subtract(yRoots[i].multiply(4.0));
      Complex z = b.add(b.multiply(b).subtract(4.0).sqrt()).divide(2.0);
      if (z.norm() > 1.0) {
        z = z.reciprocal();
      }
      zRoots[i] = z;
    }
    boolean[] used = new boolean[zRoots.length];
    java.util.List<Complex[]> groups = new java.util.ArrayList<>();
    // a real root comes first: it anchors the orientation of a symlet
    for (int pass = 0; pass < 2; pass++) {
      for (int i = 0; i < zRoots.length; i++) {
        if (used[i]) {
          continue;
        }
        boolean real = Math.abs(zRoots[i].getImaginary()) < 1.0e-9;
        if (pass == 0 && real) {
          used[i] = true;
          groups.add(new Complex[] {new Complex(zRoots[i].getReal(), 0.0)});
        } else if (pass == 1 && !real) {
          used[i] = true;
          int conjugate = -1;
          for (int j = 0; j < zRoots.length; j++) {
            if (!used[j] && (conjugate < 0 || zRoots[j].subtract(zRoots[i].conjugate())
                .norm() < zRoots[conjugate].subtract(zRoots[i].conjugate()).norm())) {
              conjugate = j;
            }
          }
          if (conjugate < 0) {
            return null;
          }
          used[conjugate] = true;
          groups.add(new Complex[] {zRoots[i], zRoots[i].conjugate()});
        }
      }
    }
    if (groups.isEmpty() || Math.abs(groups.get(0)[0].getImaginary()) >= 1.0e-9) {
      // without a real root the group of the largest y root anchors the orientation
      int largest = 0;
      for (int i = 1; i < groups.size(); i++) {
        if (yOf(groups.get(i)[0]).norm() > yOf(groups.get(largest)[0]).norm()) {
          largest = i;
        }
      }
      Complex[] anchor = groups.remove(largest);
      groups.add(0, anchor);
    }
    return groups.toArray(new Complex[0][]);
  }

  /** <code>y == (2-z-1/z)/4</code> */
  private static Complex yOf(Complex z) {
    return new Complex(2.0, 0.0).subtract(z).subtract(z.reciprocal()).divide(4.0);
  }

  /**
   * The refinement coefficients of <code>(1+z)^n*Product(z-r)</code>, where a group of the roots
   * <code>r</code> is taken inside the unit circle if its bit in <code>outside</code> is not set,
   * normalized to <code>Total(c) == 2</code>; <code>c_0</code> is the highest coefficient.
   */
  private static double[] filter(int n, Complex[][] groups, int outside) {
    double[] re = {1.0};
    double[] im = {0.0};
    for (int i = 0; i < n; i++) {
      double[][] p = multiply(re, im, 1.0, 0.0);
      re = p[0];
      im = p[1];
    }
    for (int g = 0; g < groups.length; g++) {
      boolean reciprocal = ((outside >> g) & 1) != 0;
      for (Complex root : groups[g]) {
        Complex r = reciprocal ? root.reciprocal() : root;
        // multiply by (z - r)
        double[][] p = multiply(re, im, -r.getReal(), -r.getImaginary());
        re = p[0];
        im = p[1];
      }
    }
    double sum = 0.0;
    for (double c : re) {
      sum += c;
    }
    double[] h = new double[re.length];
    for (int i = 0; i < re.length; i++) {
      h[i] = re[re.length - 1 - i] * 2.0 / sum;
    }
    return h;
  }

  /** <code>p(z)*(z+c)</code> for the coefficients of <code>p</code> in ascending order. */
  private static double[][] multiply(double[] re, double[] im, double cRe, double cIm) {
    double[] rRe = new double[re.length + 1];
    double[] rIm = new double[re.length + 1];
    for (int i = 0; i < re.length; i++) {
      rRe[i + 1] += re[i];
      rIm[i + 1] += im[i];
      rRe[i] += re[i] * cRe - im[i] * cIm;
      rIm[i] += re[i] * cIm + im[i] * cRe;
    }
    return new double[][] {rRe, rIm};
  }

  /**
   * The deviation of the phase of <code>H(w) == Sum(h_k*Exp(-I*k*w))</code> from a linear
   * function: the sum of the squared residuals of the best fit <code>-tau*w</code> on
   * <code>0 < w < Pi</code>. The fit goes through the origin, where the phase of
   * <code>H(0) == Sqrt(2)</code> is <code>0</code>.
   */
  private static double phaseNonlinearity(double[] h) {
    int m = 256;
    double[] w = new double[m - 1];
    double[] phase = new double[m - 1];
    double previous = 0.0;
    for (int i = 1; i < m; i++) {
      double omega = Math.PI * i / m;
      double re = 0.0;
      double im = 0.0;
      for (int k = 0; k < h.length; k++) {
        re += h[k] * Math.cos(k * omega);
        im -= h[k] * Math.sin(k * omega);
      }
      double p = Math.atan2(im, re);
      if (i > 1) {
        while (p - previous > Math.PI) {
          p -= 2.0 * Math.PI;
        }
        while (p - previous < -Math.PI) {
          p += 2.0 * Math.PI;
        }
      }
      w[i - 1] = omega;
      phase[i - 1] = p;
      previous = p;
    }
    int count = w.length;
    double sww = 0.0, swp = 0.0;
    for (int i = 0; i < count; i++) {
      sww += w[i] * w[i];
      swp += w[i] * phase[i];
    }
    double slope = swp / sww;
    double sum = 0.0;
    for (int i = 0; i < count; i++) {
      double r = phase[i] - slope * w[i];
      sum += r * r;
    }
    return sum;
  }

  private static Scaling daubechies(int n) {
    return CACHE.computeIfAbsent("D" + n, key -> {
      if (n == 1) {
        return new Scaling(new double[] {1.0, 1.0});
      }
      Complex[][] groups = rootGroups(n);
      return groups == null ? null : new Scaling(filter(n, groups, 0));
    });
  }

  private static Scaling symlet(int n) {
    if (n <= 1) {
      return daubechies(1);
    }
    return CACHE.computeIfAbsent("S" + n, key -> {
      Complex[][] groups = rootGroups(n);
      if (groups == null) {
        return null;
      }
      // the first group stays inside the unit circle, which picks one of two mirror images
      double best = Double.MAX_VALUE;
      double[] bestFilter = null;
      for (int outside = 0; outside < (1 << groups.length); outside += 2) {
        double[] h = filter(n, groups, outside);
        double nonlinearity = phaseNonlinearity(h);
        if (nonlinearity < best - 1.0e-9) {
          best = nonlinearity;
          bestFilter = h;
        }
      }
      if (bestFilter == null) {
        return null;
      }
      // of the filter and its mirror image the one whose energy lies in the first half
      double energy = 0.0;
      double moment = 0.0;
      for (int k = 0; k < bestFilter.length; k++) {
        energy += bestFilter[k] * bestFilter[k];
        moment += k * bestFilter[k] * bestFilter[k];
      }
      if (moment / energy > (bestFilter.length - 1) / 2.0) {
        double[] reversed = new double[bestFilter.length];
        for (int i = 0; i < reversed.length; i++) {
          reversed[i] = bestFilter[bestFilter.length - 1 - i];
        }
        bestFilter = reversed;
      }
      return new Scaling(bestFilter);
    });
  }

  /** <code>CoifletWavelet(n)</code> with the orders 1 to 5. */
  private static Scaling coiflet(IExpr wave) {
    if (wave.argSize() > 1) {
      return null;
    }
    int n = wave.argSize() == 0 ? 2 : wave.first().toIntDefault();
    if (n < 1 || n > WaveletFilterBank.COIFLETS.length) {
      return null;
    }
    return CACHE.computeIfAbsent("C" + n, key -> {
      double[] h = WaveletFilterBank.COIFLETS[n - 1];
      double[] c = new double[h.length];
      for (int i = 0; i < h.length; i++) {
        c[i] = h[i] * Math.sqrt(2.0);
      }
      return new Scaling(c);
    });
  }

  /**
   * The refinement coefficients <code>2*h_0, ..., 2*h_(L-1)</code> of the low pass filter of an
   * orthogonal wavelet with compact support, or <code>null</code>.
   */
  static double[] refinementCoefficients(IExpr wave) {
    Scaling scaling = scaling(wave);
    return scaling == null ? null : scaling.c;
  }

  /**
   * The scaling data of <code>HaarWavelet()</code>, <code>DaubechiesWavelet(n)</code>,
   * <code>SymletWavelet(n)</code> or <code>CoifletWavelet(n)</code>.
   *
   * @return <code>null</code> if <code>wave</code> is no such wavelet
   */
  private static Scaling scaling(IExpr wave) {
    if (!wave.isAST() || wave.argSize() > 1) {
      return null;
    }
    if (wave.isAST(S.CoifletWavelet)) {
      return coiflet(wave);
    }
    if (wave.isAST(S.HaarWavelet)) {
      return wave.argSize() == 0 ? daubechies(1) : null;
    }
    boolean symlet = wave.isAST(S.SymletWavelet);
    if (!symlet && !wave.isAST(S.DaubechiesWavelet)) {
      return null;
    }
    int n = symlet ? 4 : 2;
    if (wave.argSize() == 1) {
      n = wave.first().toIntDefault();
      if (n < 1 || n > MAX_ORDER) {
        return null;
      }
    }
    return symlet ? symlet(n) : daubechies(n);
  }


  /** The largest order of a Battle-Lemarie wavelet. */
  private static final int MAX_BATTLE_LEMARIE_ORDER = 14;

  /** The largest half length of a Battle-Lemarie filter. */
  private static final int MAX_BATTLE_LEMARIE_LIMIT = 200;

  /**
   * The order <code>n</code> and the filter half length <code>lim</code> of
   * <code>BattleLemarieWavelet(n, lim)</code> (defaults <code>3</code> and <code>10</code>).
   *
   * @return <code>null</code> if <code>wave</code> is no valid Battle-Lemarie wavelet
   */
  static int[] battleLemarie(IExpr wave) {
    if (!wave.isAST(S.BattleLemarieWavelet) || wave.argSize() > 2) {
      return null;
    }
    int n = wave.argSize() >= 1 ? wave.first().toIntDefault() : 3;
    int lim = 10;
    if (wave.argSize() == 2) {
      double limit = wave.second().evalfNaN();
      if (!(limit > 0.0) || limit > MAX_BATTLE_LEMARIE_LIMIT) {
        return null;
      }
      lim = (int) Math.floor(limit);
    }
    if (n < 1 || n > MAX_BATTLE_LEMARIE_ORDER) {
      return null;
    }
    return new int[] {n, lim};
  }

  /**
   * The low pass filter <code>h_(-lim), ..., h_lim</code> (with <code>Total(h) == 1</code> for the
   * untruncated filter) of the Battle-Lemarie wavelet of order <code>n</code>, the orthonormalized
   * B-spline of degree <code>n</code>:
   * <code>m0(w) == Exp(-I*eps*w/2)*Cos(w/2)^(n+1)*Sqrt(S(w)/S(2*w))</code> with
   * <code>S(w) == Sum(Sinc((w+2*Pi*k)/2)^(2*(n+1)), {k, -60, 60})</code> and
   * <code>eps == Mod(n+1, 2)</code>, by numerical integration of
   * <code>m0(w)*Exp(I*k*w)/(2*Pi)</code> over <code>[-Pi, Pi]</code>.
   */
  static double[] battleLemarieFilter(int n, int lim) {
    return CACHE.computeIfAbsent("B" + n + "_" + lim, key -> {
      int p = 2 * (n + 1);
      java.util.function.DoubleUnaryOperator sum = w -> {
        double acc = 0.0;
        for (int k = -60; k <= 60; k++) {
          double x = 0.5 * (w + 2.0 * Math.PI * k);
          double sinc = Math.abs(x) < 1.0e-12 ? 1.0 : Math.sin(x) / x;
          acc += Math.pow(sinc, p);
        }
        return acc;
      };
      double eps = (n + 1) % 2;
      int steps = 4096;
      double dw = 2.0 * Math.PI / steps;
      double[] magnitude = new double[steps];
      double[] nodes = new double[steps];
      for (int i = 0; i < steps; i++) {
        double w = -Math.PI + (i + 0.5) * dw;
        nodes[i] = w;
        magnitude[i] = Math.pow(Math.abs(Math.cos(w / 2.0)), n + 1)
            * Math.sqrt(sum.applyAsDouble(w) / sum.applyAsDouble(2.0 * w));
      }
      double[] h = new double[2 * lim + 1];
      for (int k = -lim; k <= lim; k++) {
        double acc = 0.0;
        for (int i = 0; i < steps; i++) {
          acc += magnitude[i] * Math.cos(-eps * nodes[i] / 2.0 + k * nodes[i]);
        }
        h[k + lim] = acc * dw / (2.0 * Math.PI);
      }
      return new Scaling(h, false);
    }).c;
  }

  /**
   * The scaling data of the truncated Battle-Lemarie filter, its even and its odd coefficients
   * scaled to the sum <code>1</code> each, so that the refinement equation has a solution.
   */
  private static Scaling battleLemarieScaling(int n, int lim) {
    return CACHE.computeIfAbsent("BS" + n + "_" + lim, key -> {
      double[] h = battleLemarieFilter(n, lim);
      double even = 0.0;
      double odd = 0.0;
      for (int i = 0; i < h.length; i++) {
        if (i % 2 == 0) {
          even += h[i];
        } else {
          odd += h[i];
        }
      }
      double[] c = new double[h.length];
      for (int i = 0; i < h.length; i++) {
        c[i] = h[i] / (i % 2 == 0 ? even : odd);
      }
      return new Scaling(c);
    });
  }

  /**
   * The B-spline low pass filter <code>u^eps*Cos(w/2)^n</code> and its shortest biorthogonal
   * complement <code>u^eps*Cos(w/2)^m*Sum(Binomial(q-1+j, j)*Sin(w/2)^(2*j), {j, 0, q-1})</code>
   * with <code>q == (n+m)/2</code>, <code>u == Exp(-I*w)</code> and <code>eps == Mod(n, 2)</code>,
   * as maps from the index to the exact coefficient.
   */
  static java.util.TreeMap<Integer, BigFraction>[] biorthogonalSpline(int n, int m) {
    int eps = n % 2;
    // Laurent polynomials in u^(1/2): the keys are twice the exponents
    java.util.TreeMap<Integer, BigFraction> cosHalf = new java.util.TreeMap<>();
    cosHalf.put(-1, new BigFraction(1, 2));
    cosHalf.put(1, new BigFraction(1, 2));
    java.util.TreeMap<Integer, BigFraction> sin2Half = new java.util.TreeMap<>();
    sin2Half.put(-2, new BigFraction(-1, 4));
    sin2Half.put(0, new BigFraction(1, 2));
    sin2Half.put(2, new BigFraction(-1, 4));
    java.util.TreeMap<Integer, BigFraction> shift = new java.util.TreeMap<>();
    shift.put(2 * eps, BigFraction.ONE);
    java.util.TreeMap<Integer, BigFraction> primal = multiply(shift, power(cosHalf, n));
    int q = (n + m) / 2;
    java.util.TreeMap<Integer, BigFraction> series = new java.util.TreeMap<>();
    java.util.TreeMap<Integer, BigFraction> sinPower = new java.util.TreeMap<>();
    sinPower.put(0, BigFraction.ONE);
    for (int j = 0; j < q; j++) {
      BigFraction binomial = new BigFraction(
          org.hipparchus.util.CombinatoricsUtils.binomialCoefficient(q - 1 + j, j));
      for (Map.Entry<Integer, BigFraction> term : sinPower.entrySet()) {
        series.merge(term.getKey(), term.getValue().multiply(binomial), BigFraction::add);
      }
      sinPower = multiply(sinPower, sin2Half);
    }
    java.util.TreeMap<Integer, BigFraction> dual =
        multiply(multiply(shift, power(cosHalf, m)), series);
    @SuppressWarnings("unchecked")
    java.util.TreeMap<Integer, BigFraction>[] result = new java.util.TreeMap[] {
        halveExponents(primal), halveExponents(dual)};
    return result;
  }

  private static java.util.TreeMap<Integer, BigFraction> multiply(
      java.util.TreeMap<Integer, BigFraction> a, java.util.TreeMap<Integer, BigFraction> b) {
    java.util.TreeMap<Integer, BigFraction> result = new java.util.TreeMap<>();
    for (Map.Entry<Integer, BigFraction> x : a.entrySet()) {
      for (Map.Entry<Integer, BigFraction> y : b.entrySet()) {
        result.merge(x.getKey() + y.getKey(), x.getValue().multiply(y.getValue()),
            BigFraction::add);
      }
    }
    return result;
  }

  private static java.util.TreeMap<Integer, BigFraction> power(
      java.util.TreeMap<Integer, BigFraction> a, int n) {
    java.util.TreeMap<Integer, BigFraction> result = new java.util.TreeMap<>();
    result.put(0, BigFraction.ONE);
    for (int i = 0; i < n; i++) {
      result = multiply(result, a);
    }
    return result;
  }

  /** The polynomial in <code>u</code> of a polynomial in <code>u^(1/2)</code>, without zeros. */
  private static java.util.TreeMap<Integer, BigFraction> halveExponents(
      java.util.TreeMap<Integer, BigFraction> a) {
    java.util.TreeMap<Integer, BigFraction> result = new java.util.TreeMap<>();
    for (Map.Entry<Integer, BigFraction> term : a.entrySet()) {
      if (term.getValue().signum() != 0) {
        // an odd order has odd keys, which are all shifted down
        result.put(Math.floorDiv(term.getKey(), 2), term.getValue());
      }
    }
    return result;
  }

  /**
   * The orders of <code>BiorthogonalSplineWavelet(n, m)</code> or
   * <code>ReverseBiorthogonalSplineWavelet(n, m)</code>, default <code>(4, 2)</code>.
   */
  static int[] biorthogonalOrders(IExpr wave) {
    if (wave.argSize() == 0) {
      return new int[] {4, 2};
    }
    if (wave.argSize() != 2) {
      return null;
    }
    int n = wave.first().toIntDefault();
    int m = wave.second().toIntDefault();
    if (n < 1 || m < 1 || n > 9 || m > 9 || ((n + m) & 1) != 0) {
      return null;
    }
    return new int[] {n, m};
  }

  /**
   * <code>WaveletFilterCoefficients(wave)</code>, <code>WaveletFilterCoefficients(wave, filter)
   * </code> - the coefficients <code>{{k, h_k}, ...}</code> of the filter
   * <code>"PrimalLowpass"</code> (default), <code>"PrimalHighpass"</code>,
   * <code>"DualLowpass"</code> or <code>"DualHighpass"</code> of the wavelet, or a list of them.
   * <code>"Properties"</code> lists the filters of the wavelet and <code>"LiftingFilter"</code>
   * gives the <code>LiftingFilterData</code> of a wavelet with compact support.
   *
   * <p>
   * The low pass filters are normalized to the sum <code>1</code>. The high pass filters are the
   * quadrature mirrors <code>g_k == (-1)^k*h_(1-k)</code> of the low pass filter of the other kind.
   * The option <code>WorkingPrecision -> Infinity</code> gives exact coefficients for the families
   * which have a closed form.
   */
  public static final class WaveletFilterCoefficients extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      int argSize = ast.argSize();
      boolean exact = false;
      if (argSize >= 2 && ast.get(argSize).isRuleAST()) {
        IExpr option = ast.get(argSize);
        if (option.first() != S.WorkingPrecision) {
          return F.NIL;
        }
        exact = option.second().isInfinity();
        argSize--;
      }
      if (argSize < 1 || argSize > 2) {
        return F.NIL;
      }
      IExpr wave = ast.arg1();
      WaveletFilterBank bank = WaveletFilterBank.of(wave);
      if (bank == null) {
        return Errors.printMessage(S.WaveletFilterCoefficients, "invw", F.list(wave), engine);
      }
      IExpr spec = argSize == 2 ? ast.arg2() : F.stringx("PrimalLowpass");
      if (spec.isList()) {
        IASTAppendable result = F.ListAlloc(spec.argSize());
        for (IExpr each : (IAST) spec) {
          IExpr value = filter(wave, bank, each, exact);
          if (value.isNIL()) {
            return F.NIL;
          }
          result.append(value);
        }
        return result;
      }
      return filter(wave, bank, spec, exact);
    }

    /** One filter of the wavelet, or the list of the filters for <code>"Properties"</code>. */
    @AllowNIL
    private static IExpr filter(IExpr wave, WaveletFilterBank bank, IExpr spec, boolean exact) {
      if (!spec.isString()) {
        return F.NIL;
      }
      String name = spec.toString();
      if (name.equals("Properties")) {
        IASTAppendable properties = F.ListAlloc(7);
        properties.append(F.stringx("PrimalLowpass"));
        properties.append(F.stringx("PrimalHighpass"));
        if (bank.isBiorthogonal()) {
          properties.append(F.stringx("DualLowpass"));
          properties.append(F.stringx("DualHighpass"));
        }
        if (bank.compact) {
          properties.append(F.stringx("LiftingFilter"));
          properties.append(F.stringx("AllLiftingFilter"));
          properties.append(F.stringx("BestLiftingFilter"));
        }
        return properties;
      }
      if (name.equals("LiftingFilter")) {
        return bank.compact ? F.unaryAST1(S.LiftingFilterData, wave) : F.NIL;
      }
      WaveletFilterBank.Filter h = bank.named(name);
      if (h == null) {
        return F.NIL;
      }
      boolean useExact = exact && h.exact != null;
      IASTAppendable result = F.ListAlloc(h.length());
      for (int i = 0; i < h.length(); i++) {
        result.append(F.list(F.ZZ(h.start + i), useExact ? h.exact[i] : F.num(h.value[i])));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private abstract static class AbstractWaveletFunction extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr wave = ast.arg1();
      if (wave.isAST(S.BiorthogonalSplineWavelet)
          || wave.isAST(S.ReverseBiorthogonalSplineWavelet) || wave.isAST(S.CDFWavelet)) {
        return biorthogonalValue(ast);
      }
      if (!ast.isAST2()) {
        return F.NIL;
      }
      ContinuousWavelets.Family family = ContinuousWavelets.Family.of(wave);
      if (family != null) {
        return continuousValue(family, ast.arg2(), engine);
      }
      if (wave.isAST(S.ShannonWavelet)) {
        return WaveletFilterBank.shannonLimit(wave) < 0 ? F.NIL : shannonValue(ast.arg2(), engine);
      }
      int[] meyer = WaveletFilterBank.meyer(wave);
      if (meyer != null) {
        return meyerValue(meyer[0], ast.arg2());
      }
      int[] battleLemarie = battleLemarie(ast.arg1());
      if (battleLemarie != null) {
        return battleLemarieValue(battleLemarie[0], battleLemarie[1], ast.arg2());
      }
      Scaling scaling = scaling(ast.arg1());
      if (scaling == null) {
        return F.NIL;
      }
      IExpr x = ast.arg2();
      boolean isRealValue = x.isNumericFunction(true) && x.isRealResult();
      if (wave.isAST(S.HaarWavelet)) {
        if (x.isList()) {
          return x.mapThread(ast, 2);
        }
        if (isRealValue) {
          return engine.evalN(haarValue(x));
        }
        return x.isNumericFunction(true) || x.isSparseArray() || x.isAssociation() || x.isString()
            || x.isIndeterminate() || x.isComplexInfinity() ? F.NIL : haarValue(x);
      }
      if (!isRealValue) {
        return F.NIL;
      }
      double value = x.evalf() + offset(wave, scaling);
      double[] support = support(scaling.order());
      return value < support[0] || value >= support[1] ? F.CD0 : F.num(value(scaling, value));
    }

    /** A continuous wavelet family has no scaling function. */
    @AllowNIL
    IExpr continuousValue(ContinuousWavelets.Family family, IExpr x, EvalEngine engine) {
      return F.NIL;
    }

    /**
     * The primal or <code>"Dual"</code> function of a biorthogonal wavelet at a machine number,
     * from the samples of eight steps of the cascade algorithm.
     */
    @AllowNIL
    private IExpr biorthogonalValue(IAST ast) {
      WaveletFilterBank bank = WaveletFilterBank.of(ast.arg1());
      IExpr x = ast.arg2();
      String side = ast.isAST3() ? ast.arg3().toString() : "Primal";
      if (bank == null || !x.isReal() || !x.isInexactNumber()
          || !(side.equals("Primal") || side.equals("Dual"))) {
        return F.NIL;
      }
      double value = sampled(bank, side, x.evalf());
      if (Double.isNaN(value)) {
        // Refinement equation failed to converge.
        return Errors.printMessage(ast.topHead(), "wconv", F.CEmptyList, EvalEngine.get());
      }
      return F.num(value);
    }

    /** The function of the low pass and the high pass filter of one side at <code>x</code>. */
    abstract double sampled(WaveletFilterBank bank, String side, double x);

    /** The difference between the index of the coefficients and the one of the filter. */
    int offset(IExpr wave, Scaling scaling) {
      return 0;
    }

    /**
     * The value of the function of <code>BattleLemarieWavelet(n, lim)</code> at a machine number
     * <code>x</code>.
     */
    IExpr battleLemarieValue(int n, int lim, IExpr x) {
      return F.NIL;
    }

    /** The closed form of the function of the Shannon wavelet. */
    @AllowNIL
    abstract IExpr shannonValue(IExpr x, EvalEngine engine);

    /**
     * The function of the Meyer wavelet of order <code>n</code> at a machine number <code>x</code>,
     * by numerical integration of its Fourier transform.
     */
    @AllowNIL
    private IExpr meyerValue(int n, IExpr x) {
      if (!x.isReal() || !x.isInexactNumber()) {
        return F.NIL;
      }
      double t = x.evalf();
      if (!(Math.abs(t) <= 1000.0)) {
        return F.NIL;
      }
      // a few points per oscillation of the integrand
      int steps = 2 * (1000 + 4 * (int) Math.abs(t));
      return F.num(meyer(n, t, steps));
    }

    abstract double meyer(int n, double t, int steps);

    /** The support <code>{a, b}</code> of the function for a wavelet of order <code>n</code>. */
    abstract double[] support(int n);

    abstract double value(Scaling scaling, double x);

    /** The Haar function of <code>x</code>. */
    abstract IExpr haarValue(IExpr x);

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.NUMERICFUNCTION);
    }
  }

  /** <code>WaveletPhi(wave, x)</code> - the scaling function of the wavelet at <code>x</code>. */
  public static final class WaveletPhi extends AbstractWaveletFunction {
    /** <code>Sinc(Pi*x)</code> */
    @Override
    IExpr shannonValue(IExpr x, EvalEngine engine) {
      return engine.evaluate(F.Sinc(F.Times(S.Pi, x)));
    }

    /** The Fourier transform is <code>1</code> up to <code>2*Pi/3</code>. */
    @Override
    double meyer(int n, double t, int steps) {
      double a = 2.0 * Math.PI / 3.0;
      double flat = Math.abs(t) < 1.0e-12 ? a : Math.sin(a * t) / t;
      double band = WaveletFilterBank.simpson(
          w -> Math.cos(Math.PI / 2.0 * WaveletFilterBank.meyerNu(n, w / a - 1.0))
              * Math.cos(w * t),
          a, 2.0 * a, steps);
      return (flat + band) / Math.PI;
    }

    /**
     * The scaling function of the truncated filter <code>h_(-lim), ..., h_lim</code> lives on
     * <code>[-lim, lim]</code>.
     */
    @Override
    IExpr battleLemarieValue(int n, int lim, IExpr x) {
      if (!x.isReal() || !x.isInexactNumber()) {
        return F.NIL;
      }
      double value = x.evalf();
      if (value < -lim || value >= lim) {
        return F.CD0;
      }
      return F.num(battleLemarieScaling(n, lim).phi(value + lim));
    }

    @Override
    double[] support(int n) {
      return new double[] {0.0, 2.0 * n - 1.0};
    }

    @Override
    double value(Scaling scaling, double x) {
      return scaling.phi(x);
    }

    @Override
    double sampled(WaveletFilterBank bank, String side, double x) {
      WaveletFilterBank.Filter h = bank.named(side + "Lowpass");
      return cascadeValue(h, h, h.start, h.end(), zeros(bank), x);
    }

    /** The filter of a Coiflet wavelet starts at a negative index. */
    @Override
    int offset(IExpr wave, Scaling scaling) {
      return wave.isAST(S.CoifletWavelet) ? scaling.c.length / 3 : 0;
    }

    @Override
    IExpr haarValue(IExpr x) {
      return F.Piecewise(
          F.list(F.list(F.C1, F.And(F.LessEqual(F.C0, x), F.Less(x, F.C1)))), F.C0);
    }
  }

  /** <code>WaveletPsi(wave, x)</code> - the wavelet function of the wavelet at <code>x</code>. */
  public static final class WaveletPsi extends AbstractWaveletFunction {
    /** <code>2*(Sin(2*Pi*x)-Cos(Pi*x))/(Pi-2*Pi*x)</code>, which is <code>1</code> at 1/2. */
    @Override
    IExpr shannonValue(IExpr x, EvalEngine engine) {
      if (x.isNumber() && engine.evaluate(F.Subtract(x, F.C1D2)).isZero()) {
        return x.isInexactNumber() ? F.CD1 : F.C1;
      }
      IExpr piX = F.Times(S.Pi, x);
      return engine.evaluate(F.Divide(
          F.Times(F.C2, F.Subtract(F.Sin(F.Times(F.C2, piX)), F.Cos(piX))),
          F.Subtract(S.Pi, F.Times(F.C2, piX))));
    }

    /** The two frequency bands, centred at <code>1/2</code>. */
    @Override
    double meyer(int n, double t, int steps) {
      double a = 2.0 * Math.PI / 3.0;
      double shifted = t - 0.5;
      double rising = WaveletFilterBank.simpson(
          w -> Math.sin(Math.PI / 2.0 * WaveletFilterBank.meyerNu(n, w / a - 1.0))
              * Math.cos(w * shifted),
          a, 2.0 * a, steps);
      double falling = WaveletFilterBank.simpson(
          w -> Math.cos(Math.PI / 2.0 * WaveletFilterBank.meyerNu(n, w / (2.0 * a) - 1.0))
              * Math.cos(w * shifted),
          2.0 * a, 4.0 * a, 2 * steps);
      return (rising + falling) / Math.PI;
    }

    @Override
    double[] support(int n) {
      return new double[] {1.0 - n, n};
    }

    @Override
    double value(Scaling scaling, double x) {
      return scaling.psi(x);
    }

    @Override
    @AllowNIL
    IExpr continuousValue(ContinuousWavelets.Family family, IExpr x, EvalEngine engine) {
      if (x.isReal() && x.isInexactNumber()) {
        java.util.function.DoubleFunction<double[]> psi = family.numeric(engine);
        if (psi == null) {
          return F.NIL;
        }
        double[] value = psi.apply(x.evalf());
        return family.isComplex() ? F.complexNum(value[0], value[1]) : F.num(value[0]);
      }
      return engine.evaluate(family.psiExpr(x));
    }

    @Override
    double sampled(WaveletFilterBank bank, String side, double x) {
      WaveletFilterBank.Filter h = bank.named(side + "Lowpass");
      WaveletFilterBank.Filter g = bank.named(side + "Highpass");
      return cascadeValue(g, h, (g.start + h.start) / 2.0, (g.end() + h.end()) / 2.0, zeros(bank),
          x);
    }

    @Override
    IExpr haarValue(IExpr x) {
      return F.Piecewise(
          F.list(F.list(F.CN1, F.Less(F.C1D2, x, F.C1)), F.list(F.C1, F.Less(F.C0, x, F.C1D2))),
          F.C0);
    }
  }

  /** The zeros at each end of the samples, more for the wavelets of odd orders. */
  private static int zeros(WaveletFilterBank bank) {
    return bank.analysis.start + bank.analysis.end() == 0 ? 2 : 4;
  }

  /** The number of refinement steps of the sampled functions. */
  private static final int CASCADE_LEVELS = 8;

  /**
   * The cascade algorithm doesn't converge if the largest sample grows by more than this factor in
   * the last refinement step. The samples of a converging cascade grow by at most 11 percent, the
   * ones of a diverging cascade by 40 percent or more.
   */
  private static final double CASCADE_GROWTH = 1.25;

  /**
   * The value at <code>x</code> of the function on <code>[a, b]</code> of the cascade algorithm:
   * the coefficients <code>2*first</code> are refined seven times with <code>2*h</code>. The
   * samples, with <code>zeros</code> zeros at each end, are spread evenly over the interval and
   * interpolated linearly. Outside of the interval the value is <code>0</code>, if the cascade
   * converges.
   *
   * @return <code>NaN</code> if the cascade diverges, for every <code>x</code>
   */
  private static double cascadeValue(WaveletFilterBank.Filter first, WaveletFilterBank.Filter h,
      double a, double b, int zeros, double x) {
    double[] c = new double[first.length()];
    for (int i = 0; i < c.length; i++) {
      c[i] = 2.0 * first.value[i];
    }
    double previous = 0.0;
    for (int level = 1; level < CASCADE_LEVELS; level++) {
      previous = maxAbs(c);
      double[] next = new double[2 * (c.length - 1) + h.length()];
      for (int n = 0; n < c.length; n++) {
        for (int i = 0; i < h.length(); i++) {
          next[2 * n + i] += 2.0 * h.value[i] * c[n];
        }
      }
      c = next;
    }
    if (!(maxAbs(c) <= CASCADE_GROWTH * previous)) {
      return Double.NaN;
    }
    if (!(x >= a && x <= b)) {
      return 0.0;
    }
    int count = c.length + 2 * zeros;
    double position = (x - a) * (count - 1) / (b - a);
    int index = Math.min((int) position, count - 2);
    double fraction = position - index;
    int i = index - zeros;
    double left = i >= 0 && i < c.length ? c[i] : 0.0;
    double right = i + 1 >= 0 && i + 1 < c.length ? c[i + 1] : 0.0;
    return (1.0 - fraction) * left + fraction * right;
  }

  private static double maxAbs(double[] samples) {
    double result = 0.0;
    for (double sample : samples) {
      result = Math.max(result, Math.abs(sample));
    }
    return result;
  }

  private WaveletFunctions() {}
}
