package org.matheclipse.core.eval.util;

import java.util.function.Predicate;
import org.hipparchus.FieldElement;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.FieldDecompositionSolver;
import org.hipparchus.linear.FieldLUDecomposition;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.FieldVector;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;

/**
 * The LU decomposition of a square matrix whose rows are first brought into the order which
 * threshold pivoting selects: a row keeps its place unless its pivot is much smaller than the
 * largest remaining entry of the column, whose row is then taken instead.
 *
 * <p>
 * {@link FieldLUDecomposition} takes either the first entry which isn't zero - a small pivot then
 * loses the digits of the inexact numbers of the other rows - or the one with the largest real part,
 * which is 0 for an imaginary entry. Only the order of the rows is computed with <code>double</code>
 * numbers here, so it can be used for numbers of any precision. A matrix without inexact numbers
 * keeps its order.
 */
public final class PivotedLU<T extends FieldElement<T>> implements FieldDecompositionSolver<T> {

  /** A machine pivot below this fraction of the largest entry of its column is replaced. */
  private static final double PIVOT_THRESHOLD = 0.25;

  /**
   * The threshold for numbers with more digits. They know their accuracy, so the order of the rows
   * is only changed if the pivot costs more than about three digits.
   */
  private static final double PRECISE_PIVOT_THRESHOLD = 0.001;

  private final FieldLUDecomposition<T> lu;

  private final FieldDecompositionSolver<T> solver;

  /** Row <code>i</code> of the decomposed matrix is row <code>order[i]</code> of the given one. */
  private final int[] order;

  private PivotedLU(FieldMatrix<T> matrix, Predicate<T> zeroChecker, int[] order) {
    this.order = order;
    this.lu = new FieldLUDecomposition<T>(order == null ? matrix : permuteRows(matrix, order),
        zeroChecker, false);
    this.solver = lu.getSolver();
  }

  /**
   * Decompose a matrix of expressions.
   *
   * @param zeroChecker the test for a pivot which is zero
   */
  public static PivotedLU<IExpr> of(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
    return new PivotedLU<IExpr>(matrix, zeroChecker, exprOrder(matrix));
  }

  /** Decompose a matrix of complex machine numbers. */
  public static PivotedLU<Complex> of(FieldMatrix<Complex> matrix) {
    final int n = matrix.getRowDimension();
    int[] order = null;
    if (matrix.isSquare()) {
      final Complex[][] entries = new Complex[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          entries[i][j] = matrix.getEntry(i, j);
        }
      }
      order = pivotOrder(entries, PIVOT_THRESHOLD);
    }
    return new PivotedLU<Complex>(matrix, c -> F.isZero(c), order);
  }

  /**
   * @return <code>null</code> if the order of the rows isn't changed: the matrix isn't square, an
   *         entry isn't a number of the <code>double</code> range or there is no inexact number
   */
  private static int[] exprOrder(FieldMatrix<IExpr> matrix) {
    if (!matrix.isSquare()) {
      return null;
    }
    final int n = matrix.getRowDimension();
    final Complex[][] entries = new Complex[n][n];
    boolean inexact = false;
    boolean machine = false;
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        final IExpr entry = matrix.getEntry(i, j);
        if (!entry.isNumber()) {
          return null;
        }
        inexact |= entry.isInexactNumber();
        machine |= entry.isMachineNumber();
        entries[i][j] =
            new Complex(((INumber) entry).reDoubleValue(), ((INumber) entry).imDoubleValue());
      }
    }
    if (!inexact) {
      return null;
    }
    return pivotOrder(entries, machine ? PIVOT_THRESHOLD : PRECISE_PIVOT_THRESHOLD);
  }

  /**
   * The order of the rows which an elimination with threshold pivoting leads to. The entries are
   * overwritten.
   *
   * @param threshold the fraction of the largest entry of a column a pivot must have
   * @return <code>null</code> if it is the given order or if a value leaves the
   *         <code>double</code> range
   */
  private static int[] pivotOrder(Complex[][] a, double threshold) {
    final int n = a.length;
    final int[] order = new int[n];
    for (int i = 0; i < n; i++) {
      order[i] = i;
    }
    boolean changed = false;
    for (int col = 0; col < n; col++) {
      int max = col;
      final double pivot = a[col][col].norm();
      double largest = pivot;
      for (int row = col + 1; row < n; row++) {
        final double size = a[row][col].norm();
        if (size > largest) {
          largest = size;
          max = row;
        }
      }
      if (!Double.isFinite(largest)) {
        return null;
      }
      if (max != col && pivot < threshold * largest) {
        final Complex[] row = a[max];
        a[max] = a[col];
        a[col] = row;
        final int index = order[max];
        order[max] = order[col];
        order[col] = index;
        changed = true;
      }
      if (largest == 0.0) {
        // a singular matrix; the other columns still decide about their rows
        continue;
      }
      for (int row = col + 1; row < n; row++) {
        final Complex factor = a[row][col].divide(a[col][col]);
        for (int k = col + 1; k < n; k++) {
          a[row][k] = a[row][k].subtract(factor.multiply(a[col][k]));
        }
      }
    }
    return changed ? order : null;
  }

  private static <T extends FieldElement<T>> FieldMatrix<T> permuteRows(FieldMatrix<T> matrix,
      int[] order) {
    final FieldMatrix<T> result = matrix.copy();
    for (int i = 0; i < order.length; i++) {
      result.setRowVector(i, matrix.getRowVector(order[i]));
    }
    return result;
  }

  /** The determinant of the given matrix. */
  public T getDeterminant() {
    final T determinant = lu.getDeterminant();
    return isOddOrder() ? determinant.negate() : determinant;
  }

  private boolean isOddOrder() {
    if (order == null) {
      return false;
    }
    boolean odd = false;
    final boolean[] seen = new boolean[order.length];
    for (int i = 0; i < order.length; i++) {
      // a cycle of even length is an odd permutation
      int length = 0;
      for (int k = i; !seen[k]; k = order[k]) {
        seen[k] = true;
        length++;
      }
      odd ^= length > 0 && (length & 1) == 0;
    }
    return odd;
  }

  @Override
  public FieldVector<T> solve(FieldVector<T> b) {
    if (order == null || b.getDimension() != order.length) {
      return solver.solve(b);
    }
    final FieldVector<T> permuted = b.copy();
    for (int i = 0; i < order.length; i++) {
      permuted.setEntry(i, b.getEntry(order[i]));
    }
    return solver.solve(permuted);
  }

  @Override
  public FieldMatrix<T> solve(FieldMatrix<T> b) {
    return solver.solve(
        order == null || b.getRowDimension() != order.length ? b : permuteRows(b, order));
  }

  @Override
  public boolean isNonSingular() {
    return solver.isNonSingular();
  }

  @Override
  public FieldMatrix<T> getInverse() {
    final FieldMatrix<T> inverse = solver.getInverse();
    if (order == null) {
      return inverse;
    }
    // (P.A)^-1 == A^-1.P^-1
    final FieldMatrix<T> result = inverse.copy();
    for (int i = 0; i < order.length; i++) {
      result.setColumnVector(order[i], inverse.getColumnVector(i));
    }
    return result;
  }

  @Override
  public int getRowDimension() {
    return solver.getRowDimension();
  }

  @Override
  public int getColumnDimension() {
    return solver.getColumnDimension();
  }
}
