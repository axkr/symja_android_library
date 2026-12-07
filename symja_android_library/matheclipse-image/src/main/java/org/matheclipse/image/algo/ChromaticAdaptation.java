package org.matheclipse.image.algo;

/**
 * The Bradford chromatic adaptation of sRGB colours: the linear sRGB values are taken to the
 * Bradford cone responses, scaled channel by channel so that a reference colour becomes a target
 * colour, and taken back.
 */
public final class ChromaticAdaptation {

  /** Linear sRGB to CIE XYZ, white point D65. */
  private static final double[][] SRGB_TO_XYZ = {{0.4124564, 0.3575761, 0.1804375},
      {0.2126729, 0.7151522, 0.0721750}, {0.0193339, 0.1191920, 0.9503041}};

  /** CIE XYZ to the Bradford cone responses. */
  private static final double[][] BRADFORD =
      {{0.8951, 0.2664, -0.1614}, {-0.7502, 1.7135, 0.0367}, {0.0389, -0.0685, 1.0296}};

  /** The luminance row of linear sRGB to CIE XYZ adapted to the white point D50. */
  private static final double[] LUMINANCE_D50 = {0.2225045, 0.7168786, 0.0606169};

  /** Linear sRGB to the Bradford cone responses. */
  private static final double[][] TO_CONES = multiply(BRADFORD, SRGB_TO_XYZ);

  private static final double[][] FROM_CONES = invert(TO_CONES);

  /** The linear value of a gamma encoded sRGB sample. */
  public static double toLinear(double c) {
    return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  }

  /** The gamma encoded sRGB sample of a linear value. */
  public static double toGamma(double c) {
    return c <= 0.0031308 ? 12.92 * c : 1.055 * Math.pow(c, 1.0 / 2.4) - 0.055;
  }

  /** The luminance of a gamma encoded sRGB colour, relative to D50. */
  public static double luminance(double[] rgb) {
    double y = 0.0;
    for (int i = 0; i < 3; i++) {
      y += LUMINANCE_D50[i] * toLinear(rgb[i]);
    }
    return y;
  }

  /**
   * The matrix on linear sRGB values which takes the gamma encoded colour <code>reference</code> to
   * the colour <code>target</code>.
   *
   * @param targetLinear whether <code>target</code> is given as linear values
   * @return <code>null</code> if a cone response of the reference is zero
   */
  public static double[][] matrix(double[] reference, double[] target, boolean targetLinear) {
    double[] r = apply(TO_CONES, linear(reference));
    double[] t = apply(TO_CONES, targetLinear ? target : linear(target));
    double[][] scaled = new double[3][3];
    for (int i = 0; i < 3; i++) {
      if (r[i] == 0.0) {
        return null;
      }
      for (int j = 0; j < 3; j++) {
        scaled[i][j] = t[i] / r[i] * TO_CONES[i][j];
      }
    }
    return multiply(FROM_CONES, scaled);
  }

  /** The gamma encoded colour <code>rgb</code> adapted by <code>matrix</code>. */
  public static double[] adapt(double[][] matrix, double[] rgb) {
    double[] result = apply(matrix, linear(rgb));
    for (int i = 0; i < 3; i++) {
      result[i] = toGamma(result[i]);
    }
    return result;
  }

  private static double[] linear(double[] rgb) {
    return new double[] {toLinear(rgb[0]), toLinear(rgb[1]), toLinear(rgb[2])};
  }

  private static double[] apply(double[][] m, double[] v) {
    double[] result = new double[3];
    for (int i = 0; i < 3; i++) {
      result[i] = m[i][0] * v[0] + m[i][1] * v[1] + m[i][2] * v[2];
    }
    return result;
  }

  private static double[][] multiply(double[][] a, double[][] b) {
    double[][] result = new double[3][3];
    for (int i = 0; i < 3; i++) {
      for (int j = 0; j < 3; j++) {
        for (int k = 0; k < 3; k++) {
          result[i][j] += a[i][k] * b[k][j];
        }
      }
    }
    return result;
  }

  private static double[][] invert(double[][] m) {
    double a = m[0][0], b = m[0][1], c = m[0][2];
    double d = m[1][0], e = m[1][1], f = m[1][2];
    double g = m[2][0], h = m[2][1], i = m[2][2];
    double det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
    return new double[][] {{(e * i - f * h) / det, (c * h - b * i) / det, (b * f - c * e) / det},
        {(f * g - d * i) / det, (a * i - c * g) / det, (c * d - a * f) / det},
        {(d * h - e * g) / det, (b * g - a * h) / det, (a * e - b * d) / det}};
  }

  private ChromaticAdaptation() {}
}
