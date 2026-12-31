package org.matheclipse.core.numerics.linalg;

import java.util.ArrayList;
import java.util.List;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.hipparchus.util.FastMath;

/**
 * The gains <code>K</code> which give <code>A - B K</code> the prescribed eigenvalues, by the method
 * of Kautsky, Nichols and Van Dooren.
 *
 * <p>
 * The eigenvector of <code>A - B K</code> to the eigenvalue <code>p</code> lies in the space
 * <code>S(p)</code> of the vectors <code>x</code> for which <code>(A - p) x</code> is in the range of
 * <code>B</code>. With more than one input there is a choice, and the eigenvectors are made as
 * orthogonal to each other as possible: each one in turn is replaced by the projection onto its space
 * of the direction orthogonal to all the others, as long as this increases the determinant of the
 * matrix of the eigenvectors. The eigenvalues are then insensitive to errors in the matrices. A pair
 * of conjugate poles gets conjugate eigenvectors, so the gains are real.
 */
public final class PolePlacement {

  private static final int MAX_SWEEPS = 60;

  /** The relative gain of the determinant in one sweep at which the iteration has converged. */
  private static final double SWEEP_TOLERANCE = 1.0e-8;

  /** The part of a vector outside the span of others below which it is dependent on them. */
  private static final double DEPENDENT = 1.0e-9;

  private PolePlacement() {}

  /** The rank of a matrix relative to its largest singular value. */
  public static int rank(RealMatrix m) {
    double[] values = new SingularValueDecomposition(m).getSingularValues();
    double limit = values[0] * FastMath.max(m.getRowDimension(), m.getColumnDimension())
        * FastMath.ulp(1.0) * 8;
    int rank = 0;
    while (rank < values.length && values[rank] > limit) {
      rank++;
    }
    return rank;
  }

  /** The largest divided by the smallest singular value. */
  public static double condition(RealMatrix m) {
    double[] values = new SingularValueDecomposition(m).getSingularValues();
    return values[0] / values[values.length - 1];
  }

  /**
   * The gains <code>K</code>.
   *
   * @param a the n x n state matrix
   * @param b the n x m input matrix
   * @param poles the n poles, a complex one next to its conjugate
   * @return <code>null</code> if there are no independent eigenvectors, which is the case for a pole
   *         given more often than the rank of <code>B</code> or for a pole of <code>A</code> which
   *         the inputs can't move
   */
  public static double[][] gains(RealMatrix a, RealMatrix b, Complex[] poles) {
    final int n = a.getRowDimension();
    final int rank = b.getFrobeniusNorm() == 0.0 ? 0 : rank(b);
    if (rank == 0) {
      return null;
    }
    // an orthonormal basis of the complement of the range of b
    List<Complex[]> range = new ArrayList<>();
    RealMatrix u = new SingularValueDecomposition(b).getU();
    for (int k = 0; k < rank; k++) {
      range.add(complex(u.getColumn(k)));
    }
    List<Complex[]> complement = complement(range, n);
    List<List<Complex[]>> spaces = new ArrayList<>();
    for (Complex pole : poles) {
      List<Complex[]> rows = new ArrayList<>();
      for (Complex[] w : complement) {
        Complex[] row = new Complex[n];
        for (int j = 0; j < n; j++) {
          Complex sum = w[j].conjugate().multiply(pole).negate();
          for (int i = 0; i < n; i++) {
            sum = sum.add(w[i].conjugate().multiply(a.getEntry(i, j)));
          }
          row[j] = sum.conjugate();
        }
        add(rows, row, 1.0e-13 * (a.getFrobeniusNorm() + pole.norm()));
      }
      spaces.add(complement(rows, n));
    }
    Complex[][] x = start(spaces, poles, n);
    if (x == null) {
      return null;
    }
    improve(x, spaces, poles);
    return solve(a, b, rank, x, poles);
  }

  private static boolean isPair(Complex[] poles, int j) {
    return poles[j].getImaginary() != 0.0;
  }

  /** Independent eigenvectors, <code>null</code> if there are none. */
  private static Complex[][] start(List<List<Complex[]>> spaces, Complex[] poles, int n) {
    Complex[][] x = new Complex[n][];
    List<Complex[]> basis = new ArrayList<>();
    for (int j = 0; j < n; j++) {
      List<Complex[]> space = spaces.get(j);
      boolean pair = isPair(poles, j);
      List<Complex[]> candidates = new ArrayList<>(space);
      if (pair) {
        // a real vector is no candidate, as it equals its conjugate
        for (int p = 0; p < space.size(); p++) {
          for (int q = 0; q < space.size(); q++) {
            if (p != q) {
              candidates.add(combine(space.get(p), Complex.ONE, space.get(q), Complex.I));
            }
          }
        }
      }
      double best = DEPENDENT;
      for (Complex[] candidate : candidates) {
        Complex[] v = normalize(candidate);
        List<Complex[]> extended = new ArrayList<>(basis);
        double size = add(extended, v, DEPENDENT);
        if (pair && size > 0) {
          size *= add(extended, conjugate(v), DEPENDENT);
        }
        if (size > best * (1 + 1.0e-6)) {
          best = size;
          x[j] = v;
        }
      }
      if (x[j] == null) {
        return null;
      }
      add(basis, x[j], DEPENDENT);
      if (pair) {
        x[j + 1] = conjugate(x[j]);
        add(basis, x[j + 1], DEPENDENT);
        j++;
      }
    }
    return x;
  }

  private static void improve(Complex[][] x, List<List<Complex[]>> spaces, Complex[] poles) {
    final int n = x.length;
    for (int sweep = 0; sweep < MAX_SWEEPS; sweep++) {
      double growth = 1.0;
      for (int j = 0; j < n; j++) {
        boolean pair = isPair(poles, j);
        if (spaces.get(j).size() > 1) {
          Complex[] old = x[j];
          double before = volume(x, j, pair);
          Complex[] direction = orthogonal(x, j);
          if (direction != null) {
            Complex[] v = new Complex[n];
            java.util.Arrays.fill(v, Complex.ZERO);
            for (Complex[] s : spaces.get(j)) {
              v = combine(v, Complex.ONE, s, dot(s, direction));
            }
            if (norm(v) > DEPENDENT) {
              set(x, j, normalize(v), pair);
              double after = volume(x, j, pair);
              if (after > before) {
                growth *= after / before;
              } else {
                set(x, j, old, pair);
              }
            }
          }
        }
        if (pair) {
          j++;
        }
      }
      if (growth < 1 + SWEEP_TOLERANCE) {
        return;
      }
    }
  }

  private static void set(Complex[][] x, int j, Complex[] v, boolean pair) {
    x[j] = v;
    if (pair) {
      x[j + 1] = conjugate(v);
    }
  }

  /** The factor of the determinant which comes from the vector <code>j</code> or its pair. */
  private static double volume(Complex[][] x, int j, boolean pair) {
    List<Complex[]> basis = new ArrayList<>();
    for (int k = 0; k < x.length; k++) {
      if (k != j && !(pair && k == j + 1)) {
        add(basis, x[k], 0.0);
      }
    }
    double result = add(basis, x[j], 0.0);
    return pair ? result * add(basis, x[j + 1], 0.0) : result;
  }

  /** The direction orthogonal to all the vectors but <code>j</code>. */
  private static Complex[] orthogonal(Complex[][] x, int j) {
    List<Complex[]> basis = new ArrayList<>();
    for (int k = 0; k < x.length; k++) {
      if (k != j) {
        add(basis, x[k], 0.0);
      }
    }
    List<Complex[]> rest = complement(basis, x.length);
    return rest.isEmpty() ? null : rest.get(0);
  }

  /** <code>K = Pseudoinverse(B) . (A - X . Diagonal(poles) . Inverse(X))</code>. */
  private static double[][] solve(RealMatrix a, RealMatrix b, int rank, Complex[][] x,
      Complex[] poles) {
    final int n = x.length;
    // real and imaginary part of the vectors of a pair span the same space
    double[][] vectors = new double[n][n];
    double[][] images = new double[n][n];
    for (int j = 0; j < n; j++) {
      boolean pair = isPair(poles, j);
      for (int i = 0; i < n; i++) {
        Complex image = x[j][i].multiply(poles[j]);
        vectors[i][j] = x[j][i].getReal();
        images[i][j] = image.getReal();
        if (pair) {
          vectors[i][j + 1] = x[j][i].getImaginary();
          images[i][j + 1] = image.getImaginary();
        }
      }
      if (pair) {
        j++;
      }
    }
    SingularValueDecomposition svd = new SingularValueDecomposition(new Array2DRowRealMatrix(vectors));
    if (!svd.getSolver().isNonSingular()) {
      return null;
    }
    RealMatrix m = new Array2DRowRealMatrix(images).multiply(svd.getSolver().getInverse());
    SingularValueDecomposition inputs = new SingularValueDecomposition(b);
    RealMatrix projected = inputs.getU().transpose().multiply(a.subtract(m));
    double[] values = inputs.getSingularValues();
    for (int i = 0; i < projected.getRowDimension(); i++) {
      double factor = i < rank ? 1 / values[i] : 0.0;
      for (int j = 0; j < n; j++) {
        projected.multiplyEntry(i, j, factor);
      }
    }
    return inputs.getV().multiply(projected).getData();
  }

  // ----------------------------------------------------------------------- complex vectors

  private static Complex[] complex(double[] v) {
    Complex[] result = new Complex[v.length];
    java.util.Arrays.setAll(result, i -> new Complex(v[i]));
    return result;
  }

  private static Complex[] conjugate(Complex[] v) {
    Complex[] result = new Complex[v.length];
    java.util.Arrays.setAll(result, i -> v[i].conjugate());
    return result;
  }

  private static Complex dot(Complex[] v, Complex[] w) {
    Complex sum = Complex.ZERO;
    for (int i = 0; i < v.length; i++) {
      sum = sum.add(v[i].conjugate().multiply(w[i]));
    }
    return sum;
  }

  private static double norm(Complex[] v) {
    return FastMath.sqrt(dot(v, v).getReal());
  }

  private static Complex[] combine(Complex[] v, Complex p, Complex[] w, Complex q) {
    Complex[] result = new Complex[v.length];
    java.util.Arrays.setAll(result, i -> v[i].multiply(p).add(w[i].multiply(q)));
    return result;
  }

  private static Complex[] normalize(Complex[] v) {
    return combine(v, new Complex(1 / norm(v)), v, Complex.ZERO);
  }

  /**
   * Extend an orthonormal basis by the part of a vector which is orthogonal to it.
   *
   * @param limit the length up to which this part counts as zero
   * @return the length of this part, 0 if the basis isn't extended
   */
  private static double add(List<Complex[]> basis, Complex[] v, double limit) {
    Complex[] rest = v;
    for (int pass = 0; pass < 2; pass++) {
      for (Complex[] w : basis) {
        rest = combine(rest, Complex.ONE, w, dot(w, rest).negate());
      }
    }
    double size = norm(rest);
    if (!(size > limit)) {
      return 0.0;
    }
    basis.add(normalize(rest));
    return size;
  }

  /** An orthonormal basis of the space orthogonal to the vectors of an orthonormal basis. */
  private static List<Complex[]> complement(List<Complex[]> basis, int n) {
    List<Complex[]> all = new ArrayList<>(basis);
    List<Complex[]> result = new ArrayList<>();
    while (all.size() < n) {
      // the unit vector with the longest part outside the span
      int best = 0;
      double length = -1.0;
      for (int i = 0; i < n; i++) {
        double inside = 0.0;
        for (Complex[] w : all) {
          inside += w[i].getReal() * w[i].getReal() + w[i].getImaginary() * w[i].getImaginary();
        }
        if (1 - inside > length + 1.0e-12) {
          length = 1 - inside;
          best = i;
        }
      }
      double[] unit = new double[n];
      unit[best] = 1.0;
      add(all, complex(unit), 0.0);
      result.add(all.get(all.size() - 1));
    }
    return result;
  }
}
