package org.matheclipse.core.numerics.linalg;

import java.util.Arrays;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.LUDecomposition;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.RealMatrix;
import org.matheclipse.core.numerics.linalg.DiscreteRiccatiSolver.NoSolutionException;

/**
 * The stabilizing solution <code>X</code> of the continuous-time algebraic Riccati equation
 *
 * <pre>
 * A<sup>T</sup> X + X A - X B R<sup>-1</sup> B<sup>T</sup> X + Q == 0
 * </pre>
 *
 * <p>
 * The solution is stabilizing if all the eigenvalues of
 * <code>A - B R<sup>-1</sup> B<sup>T</sup> X</code> have a negative real part. The columns of
 * <code>[I; X]</code> span the invariant subspace of the Hamiltonian matrix
 * <code>[[A, -B R<sup>-1</sup> B<sup>T</sup>], [-Q, -A<sup>T</sup>]]</code> to its eigenvalues in the
 * left half plane, which follows from the matrix sign function. Multiple eigenvalues without
 * independent eigenvectors and states which the inputs can't move, but which decay by themselves,
 * are no obstacle.
 */
public final class ContinuousRiccatiSolver {

  private ContinuousRiccatiSolver() {}

  /**
   * The stabilizing solution.
   *
   * @param a the <code>n x n</code> state matrix
   * @param b the <code>n x m</code> input matrix
   * @param q the <code>n x n</code> state weight
   * @param r the <code>m x m</code> input weight
   * @throws NoSolutionException if there is no stabilizing solution
   */
  public static RealMatrix solve(RealMatrix a, RealMatrix b, RealMatrix q, RealMatrix r)
      throws NoSolutionException {
    final int n = a.getRowDimension();
    RealMatrix g = b.multiply(solveScaled(r, b.transpose()));
    if (q.getNorm1() == 0.0 && isStable(a)) {
      // without a weight of the states nothing has to be done
      return MatrixUtils.createRealMatrix(n, n);
    }
    RealMatrix h = MatrixUtils.createRealMatrix(2 * n, 2 * n);
    h.setSubMatrix(a.getData(), 0, 0);
    h.setSubMatrix(g.scalarMultiply(-1.0).getData(), 0, n);
    h.setSubMatrix(q.scalarMultiply(-1.0).getData(), n, 0);
    h.setSubMatrix(a.transpose().scalarMultiply(-1.0).getData(), n, n);
    RealMatrix x = DiscreteRiccatiSolver.stableSubspace(h, n);
    boolean symmetric =
        DiscreteRiccatiSolver.isSymmetric(q) && DiscreteRiccatiSolver.isSymmetric(r);
    if (symmetric) {
      x = symmetrized(x);
    }
    x = refine(x, a, g, q, symmetric);
    double scale = 2 * a.getNorm1() * x.getNorm1() + q.getNorm1()
        + x.getNorm1() * x.getNorm1() * g.getNorm1();
    if (!DiscreteRiccatiSolver.isFinite(x)
        || !(residual(x, a, g, q).getNorm1() <= 1.0e-8 * scale)) {
      throw new NoSolutionException(false);
    }
    // entries of the size of the rounding errors are zero
    final double noise = 1.0e-16 * x.getNorm1();
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        if (Math.abs(x.getEntry(i, j)) < noise) {
          x.setEntry(i, j, 0.0);
        }
      }
    }
    if (!isStable(a.subtract(g.multiply(x)))) {
      throw new NoSolutionException(true);
    }
    return x;
  }

  /**
   * <code>Inverse(R) . M</code>. The rows and columns of <code>R</code> are scaled to the same size
   * before the test for a singular matrix, so small weights beside large ones are no obstacle.
   */
  private static RealMatrix solveScaled(RealMatrix r, RealMatrix m) {
    final int n = r.getRowDimension();
    RealMatrix scale = MatrixUtils.createRealMatrix(n, n);
    for (int i = 0; i < n; i++) {
      double size = Math.sqrt(Math.abs(r.getEntry(i, i)));
      if (size == 0.0) {
        size = Math.sqrt(Math.max(r.getRowVector(i).getLInfNorm(),
            r.getColumnVector(i).getLInfNorm()));
      }
      scale.setEntry(i, i, size > 0.0 ? 1 / size : 1.0);
    }
    RealMatrix scaled = scale.multiply(r).multiply(scale);
    return scale.multiply(new LUDecomposition(scaled).getSolver().solve(scale.multiply(m)));
  }

  /** Whether all the eigenvalues have a negative real part, as far as they can be computed. */
  private static boolean isStable(RealMatrix loop) {
    Complex[] eigenvalues = DiscreteRiccatiSolver.eigenvalues(loop);
    return eigenvalues == null
        || Arrays.stream(eigenvalues).allMatch(z -> z.getReal() < 0.0);
  }

  private static RealMatrix symmetrized(RealMatrix x) {
    return x.add(x.transpose()).scalarMultiply(0.5);
  }

  private static RealMatrix residual(RealMatrix x, RealMatrix a, RealMatrix g, RealMatrix q) {
    return a.transpose().multiply(x).add(x.multiply(a)).subtract(x.multiply(g).multiply(x)).add(q);
  }

  /**
   * Newton steps <code>X + N</code> as long as they decrease the residual <code>C</code>. The
   * solution of <code>L<sup>T</sup> N + N L + C == 0</code> with the closed loop matrix
   * <code>L</code> is half of the upper right block of the sign function of
   * <code>[[L<sup>T</sup>, C], [0, -L]]</code>.
   */
  private static RealMatrix refine(RealMatrix x, RealMatrix a, RealMatrix g, RealMatrix q,
      boolean symmetric) {
    final int n = a.getRowDimension();
    RealMatrix c = residual(x, a, g, q);
    double norm = c.getNorm1();
    for (int step = 0; step < 3 && norm > 0.0; step++) {
      RealMatrix loop = a.subtract(g.multiply(x));
      RealMatrix z = MatrixUtils.createRealMatrix(2 * n, 2 * n);
      z.setSubMatrix(loop.transpose().getData(), 0, 0);
      z.setSubMatrix(c.getData(), 0, n);
      z.setSubMatrix(loop.scalarMultiply(-1.0).getData(), n, n);
      RealMatrix sign = DiscreteRiccatiSolver.signFunction(z);
      if (sign == null) {
        return x;
      }
      RealMatrix next = x.add(sign.getSubMatrix(0, n - 1, n, 2 * n - 1).scalarMultiply(0.5));
      if (symmetric) {
        next = symmetrized(next);
      }
      c = residual(next, a, g, q);
      double nextNorm = c.getNorm1();
      if (!(nextNorm < norm)) {
        return x;
      }
      x = next;
      norm = nextNorm;
    }
    return x;
  }
}
