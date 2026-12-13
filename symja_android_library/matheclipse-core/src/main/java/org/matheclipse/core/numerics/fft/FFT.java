package org.matheclipse.core.numerics.fft;

/**
 * Fast discrete Fourier transforms of machine numbers of any length.
 *
 * <p>
 * A length which is a power of two uses an iterative radix 2 transform. Every other length, and a
 * transform with a non-unit frequency factor <code>b</code>, uses Bluestein's chirp transform: the
 * identity <code>r*s = (r^2 + s^2 - (s-r)^2)/2</code> turns the sum into a convolution, which is
 * evaluated with radix 2 transforms of a power of two length <code>m &gt;= 2n-1</code>. The cost is
 * <code>O(n log n)</code> for every length, also for prime lengths.
 */
public final class FFT {

  private FFT() {}

  /**
   * The discrete Fourier transform <code>X(k) = Sum(x(j) exp(-2 Pi I j k/n), {j, 0, n-1})</code> of
   * any length in place. The inverse uses <code>exp(+2 Pi I j k/n)</code> and divides by
   * <code>n</code>.
   *
   * @param re the real parts, replaced by the real parts of the transform
   * @param im the imaginary parts, replaced by the imaginary parts of the transform
   * @param inverse <code>true</code> for the inverse transform
   */
  public static void transform(double[] re, double[] im, boolean inverse) {
    final int n = re.length;
    if (n <= 1) {
      return;
    }
    unscaled(re, im, inverse ? 1.0 : -1.0);
    if (inverse) {
      for (int i = 0; i < n; i++) {
        re[i] /= n;
        im[i] /= n;
      }
    }
  }

  /**
   * The unscaled transform <code>X(s) = Sum(x(r) exp(2 Pi I b r s/n), {r, 0, n-1})</code> of any
   * length and any real frequency factor <code>b</code> in place.
   *
   * @param re the real parts, replaced by the real parts of the transform
   * @param im the imaginary parts, replaced by the imaginary parts of the transform
   * @param b the frequency factor; <code>-1</code> is the forward and <code>1</code> the unscaled
   *        inverse transform
   */
  public static void unscaled(double[] re, double[] im, double b) {
    final int n = re.length;
    if (n <= 1) {
      return;
    }
    if (Integer.bitCount(n) == 1 && Math.abs(b) == 1.0) {
      radix2(re, im, b > 0.0);
    } else {
      bluestein(re, im, b);
    }
  }

  /** The unscaled radix 2 transform of a power of two length. */
  private static void radix2(double[] re, double[] im, boolean inverse) {
    final int n = re.length;
    for (int i = 1, j = 0; i < n; i++) {
      int bit = n >> 1;
      for (; (j & bit) != 0; bit >>= 1) {
        j ^= bit;
      }
      j ^= bit;
      if (i < j) {
        double t = re[i];
        re[i] = re[j];
        re[j] = t;
        t = im[i];
        im[i] = im[j];
        im[j] = t;
      }
    }
    final double sign = inverse ? 1.0 : -1.0;
    for (int length = 2; length <= n; length <<= 1) {
      int half = length >> 1;
      for (int k = 0; k < half; k++) {
        double angle = sign * 2.0 * Math.PI * k / length;
        double wr = Math.cos(angle);
        double wi = Math.sin(angle);
        for (int start = 0; start < n; start += length) {
          int a = start + k;
          int c = a + half;
          double tr = re[c] * wr - im[c] * wi;
          double ti = re[c] * wi + im[c] * wr;
          re[c] = re[a] - tr;
          im[c] = im[a] - ti;
          re[a] += tr;
          im[a] += ti;
        }
      }
    }
  }

  /**
   * The angle <code>Pi b k^2/n</code> of the chirp. For an integer <code>b</code> the product
   * <code>b k^2</code> is reduced modulo <code>2n</code> first, so the angle stays exact for large
   * <code>k</code>.
   */
  private static double chirpAngle(long k, int n, double b, boolean integerFactor) {
    final long twoN = 2L * n;
    if (integerFactor) {
      long factor = ((long) b) % twoN;
      if (factor < 0) {
        factor += twoN;
      }
      long square = (k * k) % twoN;
      // the convolution array of length 2n or more limits n to 2^30: factor and square are below
      // 2n <= 2^31, their product fits into a long
      return Math.PI * ((factor * square) % twoN) / n;
    }
    // b k^2/n modulo 2, the angle of the same unit complex number
    double turns = b * ((double) k * k) / n;
    turns -= 2.0 * Math.floor(turns / 2.0);
    return Math.PI * turns;
  }

  /** The unscaled transform of any length as a convolution of power of two length. */
  private static void bluestein(double[] re, double[] im, double b) {
    final int n = re.length;
    int m = Integer.highestOneBit(2 * n - 1);
    if (m < 2 * n - 1) {
      m <<= 1;
    }
    // reducing k^2 modulo 2n keeps the angle exact, but only for an integer factor; every double
    // of a magnitude below 2^63 which is an integer converts to a long exactly
    final boolean integerFactor = b == Math.rint(b) && Math.abs(b) < 0x1p63;
    // the chirp w(k) = exp(I Pi b k^2/n)
    double[] chirpRe = new double[n];
    double[] chirpIm = new double[n];
    for (int k = 0; k < n; k++) {
      double angle = chirpAngle(k, n, b, integerFactor);
      chirpRe[k] = Math.cos(angle);
      chirpIm[k] = Math.sin(angle);
    }
    // a(k) = x(k) w(k)
    double[] aRe = new double[m];
    double[] aIm = new double[m];
    for (int k = 0; k < n; k++) {
      aRe[k] = re[k] * chirpRe[k] - im[k] * chirpIm[k];
      aIm[k] = re[k] * chirpIm[k] + im[k] * chirpRe[k];
    }
    // the kernel conj(w(d)) for d = -(n-1) .. n-1, wrapped around modulo m
    double[] kRe = new double[m];
    double[] kIm = new double[m];
    kRe[0] = chirpRe[0];
    kIm[0] = -chirpIm[0];
    for (int k = 1; k < n; k++) {
      kRe[k] = kRe[m - k] = chirpRe[k];
      kIm[k] = kIm[m - k] = -chirpIm[k];
    }
    radix2(aRe, aIm, false);
    radix2(kRe, kIm, false);
    for (int i = 0; i < m; i++) {
      double r = aRe[i] * kRe[i] - aIm[i] * kIm[i];
      aIm[i] = aRe[i] * kIm[i] + aIm[i] * kRe[i];
      aRe[i] = r;
    }
    radix2(aRe, aIm, true);
    // X(s) = w(s) (a * conj(w))(s)
    for (int k = 0; k < n; k++) {
      double r = aRe[k] / m;
      double i = aIm[k] / m;
      re[k] = r * chirpRe[k] - i * chirpIm[k];
      im[k] = r * chirpIm[k] + i * chirpRe[k];
    }
  }
}
