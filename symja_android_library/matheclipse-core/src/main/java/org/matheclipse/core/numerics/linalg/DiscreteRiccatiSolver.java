package org.matheclipse.core.numerics.linalg;

import java.util.Arrays;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.DecompositionSolver;
import org.hipparchus.linear.EigenDecompositionNonSymmetric;
import org.hipparchus.linear.LUDecomposition;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.QRDecomposition;
import org.hipparchus.linear.RealMatrix;
import org.matheclipse.core.eval.EvalEngine;

/**
 * The stabilizing solution <code>X</code> of the discrete-time algebraic Riccati equation
 *
 * <pre>
 * A<sup>H</sup> X A - X - (A<sup>H</sup> X B + S) (R + B<sup>H</sup> X B)<sup>-1</sup> (B<sup>H</sup> X A + S<sup>H</sup>) + Q == 0
 * </pre>
 *
 * <p>
 * The solution is stabilizing if all the eigenvalues of the closed loop matrix
 * <code>A - B K</code> with the gain <code>K = (R + B<sup>H</sup> X B)<sup>-1</sup> (B<sup>H</sup> X A + S<sup>H</sup>)</code>
 * lie inside the unit circle.
 *
 * <p>
 * Method: the extended pencil <code>L - &lambda; M</code> of order <code>2n+m</code>
 *
 * <pre>
 * L = [[A, 0, B], [-Q, I, -S], [S<sup>H</sup>, 0, R]],  M = [[I, 0, 0], [0, A<sup>H</sup>, 0], [0, -B<sup>H</sup>, 0]]
 * </pre>
 *
 * has the closed loop eigenvalues inside the unit circle, with the eigenvectors
 * <code>[u; X u; -K u]</code>. The Cayley transform <code>(L + M)<sup>-1</sup> (L - M)</code> maps
 * the inside of the unit circle to the left half plane, and the matrix sign function of it gives the
 * projector onto that invariant subspace. <code>X</code> is the least squares solution of
 * <code>X P<sub>1</sub> = P<sub>2</sub></code> for the first two block rows of the projector. Neither
 * <code>A</code> nor <code>R</code> needs to be invertible. A unimodular eigenvalue of the pencil
 * makes <code>L + M</code> singular or the sign iteration diverge; then there is no stabilizing
 * solution.
 *
 * <p>
 * A complex equation is solved as the real equation of twice the order, in which each complex
 * entry <code>a + b I</code> is the block <code>[[a, -b], [b, a]]</code>.
 */
public final class DiscreteRiccatiSolver {

  /** The maximum number of Newton steps of the sign function. */
  private static final int MAX_ITERATIONS = 100;

  /** The relative change of the sign iteration at which it has converged. */
  private static final double SIGN_TOLERANCE = 1.0e-13;

  /** The equation has no stabilizing solution. */
  public static final class NoSolutionException extends Exception {
    private static final long serialVersionUID = 1L;

    private final boolean onUnitCircle;

    NoSolutionException(boolean onUnitCircle) {
      super(onUnitCircle ? "eigenvalue on the unit circle" : "no stabilizing solution", null,
          false, false);
      this.onUnitCircle = onUnitCircle;
    }

    /**
     * Whether an eigenvalue of the pencil lies on the unit circle, or the solution can't be
     * computed otherwise; else the stable invariant subspace exists but isn't the graph of a
     * matrix.
     */
    public boolean isOnUnitCircle() {
      return onUnitCircle;
    }
  }

  private DiscreteRiccatiSolver() {}

  /**
   * The stabilizing solution of the real equation.
   *
   * @param a the <code>n x n</code> state matrix
   * @param b the <code>n x m</code> input matrix
   * @param q the <code>n x n</code> state weight
   * @param r the <code>m x m</code> input weight
   * @param s the <code>n x m</code> cross weight, or <code>null</code> for none
   * @throws NoSolutionException if there is no stabilizing solution
   */
  public static RealMatrix solve(RealMatrix a, RealMatrix b, RealMatrix q, RealMatrix r,
      RealMatrix s) throws NoSolutionException {
    final int n = a.getRowDimension();
    final int m = b.getColumnDimension();
    if (s == null) {
      s = MatrixUtils.createRealMatrix(n, m);
    }
    if (q.getNorm1() == 0.0 && s.getNorm1() == 0.0) {
      Complex[] eigenvalues = eigenvalues(a);
      if (eigenvalues != null
          && Arrays.stream(eigenvalues).allMatch(z -> z.norm() < 1.0 - 1.0e-8)) {
        // without a weight of the states nothing has to be done
        return MatrixUtils.createRealMatrix(n, n);
      }
    }
    final int size = 2 * n + m;
    RealMatrix l = MatrixUtils.createRealMatrix(size, size);
    RealMatrix mm = MatrixUtils.createRealMatrix(size, size);
    RealMatrix identity = MatrixUtils.createRealIdentityMatrix(n);
    l.setSubMatrix(a.getData(), 0, 0);
    l.setSubMatrix(b.getData(), 0, 2 * n);
    l.setSubMatrix(q.scalarMultiply(-1.0).getData(), n, 0);
    l.setSubMatrix(identity.getData(), n, n);
    l.setSubMatrix(s.scalarMultiply(-1.0).getData(), n, 2 * n);
    l.setSubMatrix(s.transpose().getData(), 2 * n, 0);
    l.setSubMatrix(r.getData(), 2 * n, 2 * n);
    mm.setSubMatrix(identity.getData(), 0, 0);
    mm.setSubMatrix(a.transpose().getData(), n, n);
    mm.setSubMatrix(b.transpose().scalarMultiply(-1.0).getData(), 2 * n, n);

    DecompositionSolver sum = new LUDecomposition(l.add(mm), 0.0).getSolver();
    if (!sum.isNonSingular()) {
      // -1 is an eigenvalue of the pencil
      throw new NoSolutionException(true);
    }
    RealMatrix cayley = sum.solve(l.subtract(mm));
    RealMatrix x = stableSubspace(cayley, n);
    final boolean symmetric = isSymmetric(q) && isSymmetric(r);
    if (symmetric) {
      x = x.add(x.transpose()).scalarMultiply(0.5);
    }
    if (!isFinite(x)) {
      throw new NoSolutionException(true);
    }
    x = refine(x, a, b, q, r, s, symmetric);
    checkStabilizingSolution(x, a, b, q, r, s);
    return x;
  }

  /**
   * The matrix <code>X</code> for which the columns of <code>[I; X; ...]</code> span the invariant
   * subspace of a matrix to its eigenvalues in the left half plane.
   *
   * @param n the dimension of this subspace
   * @throws NoSolutionException if there is no such matrix
   */
  static RealMatrix stableSubspace(RealMatrix matrix, int n) throws NoSolutionException {
    final int size = matrix.getRowDimension();
    RealMatrix sign = signFunction(matrix);
    if (sign == null) {
      throw new NoSolutionException(true);
    }
    // the projector onto the invariant subspace of the eigenvalues in the left half plane
    RealMatrix projector =
        MatrixUtils.createRealIdentityMatrix(size).subtract(sign).scalarMultiply(0.5);
    if (!(Math.abs(projector.getTrace() - n) < 0.25)) {
      // the subspace doesn't have the dimension n: an eigenvalue on the imaginary axis
      throw new NoSolutionException(true);
    }
    RealMatrix p1 = projector.getSubMatrix(0, n - 1, 0, size - 1);
    RealMatrix p2 = projector.getSubMatrix(n, 2 * n - 1, 0, size - 1);
    // relative to the whole projector, not to 1: a weakly controllable state makes the block small
    DecompositionSolver leastSquares =
        new QRDecomposition(p1.transpose(), 1.0e-14 * projector.getNorm1()).getSolver();
    if (!leastSquares.isNonSingular()) {
      // the subspace isn't the graph of a matrix X
      throw new NoSolutionException(false);
    }
    return leastSquares.solve(p2.transpose()).transpose();
  }

  /**
   * Check that <code>x</code> solves the equation and that the closed loop matrix has its
   * eigenvalues inside the unit circle.
   *
   * @throws NoSolutionException if it doesn't
   */
  private static void checkStabilizingSolution(RealMatrix x, RealMatrix a, RealMatrix b,
      RealMatrix q, RealMatrix r, RealMatrix s) throws NoSolutionException {
    RealMatrix[] residualAndFactors = residual(x, a, b, q, r, s);
    if (residualAndFactors == null) {
      throw new NoSolutionException(true);
    }
    double normA = a.getNorm1();
    double scale = (normA * normA + 1.0) * x.getNorm1() + q.getNorm1();
    if (!(residualAndFactors[0].getNorm1() <= 1.0e-8 * scale)) {
      // a subspace which is nearly not the graph of a matrix
      throw new NoSolutionException(false);
    }
    Complex[] eigenvalues = eigenvalues(residualAndFactors[2]);
    if (eigenvalues == null) {
      // the residual was checked
      return;
    }
    double radius = Arrays.stream(eigenvalues).mapToDouble(Complex::norm).max().orElse(0.0);
    if (radius >= 1.0 + 1.0e-8) {
      throw new NoSolutionException(false);
    }
    if (radius > 1.0 - 1.0e-8) {
      throw new NoSolutionException(true);
    }
  }

  /**
   * The eigenvalues of a real matrix, <code>null</code> if they can't be computed: the decomposition
   * fails for some matrices.
   */
  public static Complex[] eigenvalues(RealMatrix matrix) {
    if (matrix.getNorm1() == 0.0) {
      Complex[] result = new Complex[matrix.getRowDimension()];
      Arrays.fill(result, Complex.ZERO);
      return result;
    }
    try {
      return new EigenDecompositionNonSymmetric(matrix).getEigenvalues();
    } catch (MathRuntimeException | IndexOutOfBoundsException ex) {
      return null;
    }
  }

  /**
   * Newton steps <code>X + N</code>, with the correction <code>N</code> of the Stein equation
   * <code>W<sub>l</sub> N W<sub>r</sub> - N + Res(X) == 0</code> of the linearized equation, as
   * long as they decrease the residual. For a symmetric solution
   * <code>W<sub>l</sub> = W<sub>r</sub><sup>T</sup></code> is the transposed closed loop matrix.
   */
  private static RealMatrix refine(RealMatrix x, RealMatrix a, RealMatrix b, RealMatrix q,
      RealMatrix r, RealMatrix s, boolean symmetric) {
    RealMatrix[] residualAndLoop = residual(x, a, b, q, r, s);
    if (residualAndLoop == null) {
      return x;
    }
    double norm = residualAndLoop[0].getNorm1();
    for (int step = 0; step < 3 && norm > 0.0; step++) {
      RealMatrix correction =
          steinSolve(residualAndLoop[1], residualAndLoop[2], residualAndLoop[0]);
      if (correction == null) {
        return x;
      }
      RealMatrix next = x.add(correction);
      if (symmetric) {
        next = next.add(next.transpose()).scalarMultiply(0.5);
      }
      RealMatrix[] nextResidual = residual(next, a, b, q, r, s);
      if (nextResidual == null || !isFinite(next)) {
        return x;
      }
      double nextNorm = nextResidual[0].getNorm1();
      if (!(nextNorm < 0.5 * norm)) {
        return nextNorm < norm ? next : x;
      }
      x = next;
      residualAndLoop = nextResidual;
      norm = nextNorm;
    }
    return x;
  }

  /**
   * The residual of the equation for <code>x</code> and the factors
   * <code>W<sub>l</sub> = A<sup>T</sup> - (A<sup>T</sup> X B + S) G<sup>-1</sup> B<sup>T</sup></code>
   * and <code>W<sub>r</sub> = A - B G<sup>-1</sup> (B<sup>T</sup> X A + S<sup>T</sup>)</code> of its
   * derivative <code>dX -&gt; W<sub>l</sub> dX W<sub>r</sub> - dX</code>, with
   * <code>G = R + B<sup>T</sup> X B</code>.
   *
   * @return <code>null</code> if <code>G</code> is singular
   */
  private static RealMatrix[] residual(RealMatrix x, RealMatrix a, RealMatrix b, RealMatrix q,
      RealMatrix r, RealMatrix s) {
    RealMatrix at = a.transpose();
    RealMatrix bt = b.transpose();
    RealMatrix g = r.add(bt.multiply(x).multiply(b));
    DecompositionSolver gain = new LUDecomposition(g, 0.0).getSolver();
    if (!gain.isNonSingular()) {
      return null;
    }
    RealMatrix k = gain.solve(bt.multiply(x).multiply(a).add(s.transpose()));
    RealMatrix axbs = at.multiply(x).multiply(b).add(s);
    // (A^T X B + S) G^-1, from G^T Y = (A^T X B + S)^T
    RealMatrix leftGain =
        new LUDecomposition(g.transpose(), 0.0).getSolver().solve(axbs.transpose()).transpose();
    RealMatrix residual = at.multiply(x).multiply(a).subtract(x).subtract(axbs.multiply(k)).add(q);
    return new RealMatrix[] {residual, at.subtract(leftGain.multiply(bt)),
        a.subtract(b.multiply(k))};
  }

  /**
   * The solution <code>N = &sum; W<sub>l</sub><sup>k</sup> C W<sub>r</sub><sup>k</sup></code> of
   * the Stein equation <code>W<sub>l</sub> N W<sub>r</sub> - N + C == 0</code> by the doubling
   * iteration.
   *
   * @return <code>null</code> if the iteration doesn't converge
   */
  private static RealMatrix steinSolve(RealMatrix left, RealMatrix right, RealMatrix c) {
    RealMatrix n = c;
    RealMatrix l = left;
    RealMatrix r = right;
    for (int i = 0; i < 64; i++) {
      RealMatrix term = l.multiply(n).multiply(r);
      n = n.add(term);
      if (!isFinite(n)) {
        return null;
      }
      if (term.getNorm1() <= 1.0e-17 * n.getNorm1()) {
        return n;
      }
      l = l.multiply(l);
      r = r.multiply(r);
    }
    return null;
  }

  /**
   * The stabilizing solution of the complex equation, given by the real and imaginary parts of
   * the matrices.
   *
   * @param s the real and imaginary part of the cross weight, or <code>null</code> for none
   * @return the real and imaginary part of the solution
   * @throws NoSolutionException if there is no stabilizing solution
   */
  public static RealMatrix[] solve(RealMatrix[] a, RealMatrix[] b, RealMatrix[] q,
      RealMatrix[] r, RealMatrix[] s) throws NoSolutionException {
    RealMatrix x =
        solve(realBlock(a), realBlock(b), realBlock(q), realBlock(r), s == null ? null : realBlock(s));
    final int n = a[0].getRowDimension();
    // the solution has the block form [[re, -im], [im, re]]
    RealMatrix re = x.getSubMatrix(0, n - 1, 0, n - 1)
        .add(x.getSubMatrix(n, 2 * n - 1, n, 2 * n - 1)).scalarMultiply(0.5);
    RealMatrix im = x.getSubMatrix(n, 2 * n - 1, 0, n - 1)
        .subtract(x.getSubMatrix(0, n - 1, n, 2 * n - 1)).scalarMultiply(0.5);
    if (isSymmetric(realBlock(q)) && isSymmetric(realBlock(r))) {
      // a Hermitian solution
      re = re.add(re.transpose()).scalarMultiply(0.5);
      im = im.subtract(im.transpose()).scalarMultiply(0.5);
    }
    return new RealMatrix[] {re, im};
  }

  /** The real matrix <code>[[re, -im], [im, re]]</code> of a complex one. */
  private static RealMatrix realBlock(RealMatrix[] complex) {
    RealMatrix re = complex[0];
    RealMatrix im = complex[1];
    final int rows = re.getRowDimension();
    final int columns = re.getColumnDimension();
    RealMatrix result = new Array2DRowRealMatrix(2 * rows, 2 * columns);
    result.setSubMatrix(re.getData(), 0, 0);
    result.setSubMatrix(im.scalarMultiply(-1.0).getData(), 0, columns);
    result.setSubMatrix(im.getData(), rows, 0);
    result.setSubMatrix(re.getData(), rows, columns);
    return result;
  }

  /**
   * The matrix sign function by the Newton iteration <code>Z = (c Z + (c Z)<sup>-1</sup>)/2</code>
   * with the determinant scaling <code>c</code>.
   *
   * @return <code>null</code> if an iterate is singular or the iteration doesn't converge, which
   *         happens for an eigenvalue on the imaginary axis
   */
  static RealMatrix signFunction(RealMatrix z) {
    final int size = z.getRowDimension();
    final EvalEngine engine = EvalEngine.get();
    boolean scaling = true;
    double previousChange = Double.POSITIVE_INFINITY;
    for (int i = 0; i < MAX_ITERATIONS; i++) {
      engine.checkTimeLimit();
      LUDecomposition lu = new LUDecomposition(z, 0.0);
      DecompositionSolver solver = lu.getSolver();
      if (!solver.isNonSingular()) {
        return null;
      }
      double c = 1.0;
      if (scaling) {
        double logDeterminant = 0.0;
        RealMatrix u = lu.getU();
        for (int j = 0; j < size; j++) {
          logDeterminant += Math.log(Math.abs(u.getEntry(j, j)));
        }
        c = Math.exp(-logDeterminant / size);
        if (!Double.isFinite(c) || c == 0.0) {
          return null;
        }
      }
      RealMatrix next =
          z.scalarMultiply(c).add(solver.getInverse().scalarMultiply(1.0 / c)).scalarMultiply(0.5);
      if (!isFinite(next)) {
        return null;
      }
      double change = next.subtract(z).getNorm1();
      z = next;
      double norm = z.getNorm1();
      if (change <= SIGN_TOLERANCE * norm) {
        return z;
      }
      if (!scaling && change >= previousChange && change < 1.0e-8 * norm) {
        // the rounding errors stop the quadratic convergence
        return z;
      }
      previousChange = change;
      if (change < 1.0e-2 * norm) {
        // close to the limit the scaling would slow down the quadratic convergence
        scaling = false;
      }
    }
    return null;
  }

  /** Whether a complex matrix, given by its real and imaginary part, is Hermitian. */
  public static boolean isHermitian(RealMatrix[] complex) {
    return isSymmetric(realBlock(complex));
  }

  static boolean isSymmetric(RealMatrix m) {
    return MatrixUtils.isSymmetric(m, 1.0e-12 * Math.max(m.getNorm1(), 1.0));
  }

  static boolean isFinite(RealMatrix m) {
    for (int i = 0; i < m.getRowDimension(); i++) {
      for (int j = 0; j < m.getColumnDimension(); j++) {
        if (!Double.isFinite(m.getEntry(i, j))) {
          return false;
        }
      }
    }
    return true;
  }
}
