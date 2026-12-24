package org.matheclipse.core.eval.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.parser.trie.TrieNode;

/**
 * Gaussian elimination of a square sparse matrix with exact numbers, which stores only the entries
 * different from zero.
 *
 * <p>
 * Every pivot is the entry in the shortest remaining column of the shortest remaining row (after
 * <a href="https://en.wikipedia.org/wiki/Markowitz_criterion">Markowitz</a>), which keeps the
 * number of new entries small. If the matrix fills up nevertheless, the elimination is given up:
 * the fraction-free elimination of the dense matrix is faster then.
 */
public final class SparseExactElimination {

  /** The smallest number of rows for which the sparse elimination is used. */
  private static final int MIN_ROWS = 8;

  private final int n;
  private final long maxEntries;
  /** The entries of the rows by their column. */
  private final List<Map<Integer, INumber>> rows;
  /** The rows which have an entry in a column. */
  private final List<Set<Integer>> columns;
  private final INumber[] vector;
  private final int[] pivotRows;
  private final int[] pivotColumns;
  private long entries;

  private SparseExactElimination(int n, INumber[] vector) {
    this.n = n;
    this.vector = vector;
    this.maxEntries = (long) n * n / 4;
    this.rows = new ArrayList<>(n);
    this.columns = new ArrayList<>(n);
    for (int i = 0; i < n; i++) {
      rows.add(new HashMap<>());
      columns.add(new HashSet<>());
    }
    this.pivotRows = new int[n];
    this.pivotColumns = new int[n];
  }

  /**
   * The determinant of the matrix.
   *
   * @return <code>null</code> if the matrix isn't a square matrix of exact numbers with the default
   *         value <code>0</code>, or has too many entries
   */
  public static IExpr determinant(SparseArrayExpr matrix, EvalEngine engine) {
    final SparseExactElimination elimination = of(matrix, null);
    if (elimination == null) {
      return null;
    }
    final Boolean regular = elimination.eliminate(engine);
    if (regular == null) {
      return null;
    }
    return regular ? elimination.determinant() : F.C0;
  }

  /**
   * The solution of <code>matrix . x == vector</code>.
   *
   * @return <code>null</code> if the matrix and the vector don't have exact numbers only, the matrix
   *         is singular or has too many entries
   */
  public static IExpr[] solve(SparseArrayExpr matrix, IExpr[] vector, EvalEngine engine) {
    final INumber[] numbers = new INumber[vector.length];
    for (int i = 0; i < vector.length; i++) {
      if (!vector[i].isExactNumber()) {
        return null;
      }
      numbers[i] = (INumber) vector[i];
    }
    final SparseExactElimination elimination = of(matrix, numbers);
    return elimination != null && Boolean.TRUE.equals(elimination.eliminate(engine))
        ? elimination.solution(engine)
        : null;
  }

  private static SparseExactElimination of(SparseArrayExpr matrix, INumber[] vector) {
    final int[] dimension = matrix.getDimension();
    if (dimension.length != 2 || dimension[0] != dimension[1] || dimension[0] < MIN_ROWS
        || (vector != null && vector.length != dimension[0])
        || !matrix.getDefaultValue().equals(F.C0)) {
      return null;
    }
    final SparseExactElimination elimination = new SparseExactElimination(dimension[0], vector);
    if (matrix.toData().size() > elimination.maxEntries) {
      return null;
    }
    for (TrieNode<int[], IExpr> entry : matrix.toData().nodeSet()) {
      final IExpr value = entry.getValue();
      if (!value.isExactNumber()) {
        return null;
      }
      if (!value.isZero()) {
        elimination.put(entry.getKey()[0] - 1, entry.getKey()[1] - 1, (INumber) value);
      }
    }
    return elimination;
  }

  private void put(int row, int column, INumber value) {
    if (rows.get(row).put(column, value) == null) {
      columns.get(column).add(row);
      entries++;
    }
  }

  /**
   * Eliminate the entries below the pivots.
   *
   * @return <code>false</code> if the matrix is singular, <code>null</code> if it has too many
   *         entries
   */
  private Boolean eliminate(EvalEngine engine) {
    // the remaining rows, the shortest one first
    final TreeSet<long[]> queue = new TreeSet<>(
        (a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
    for (int i = 0; i < n; i++) {
      queue.add(new long[] {rows.get(i).size(), i});
    }
    for (int step = 0; step < n; step++) {
      engine.checkTimeLimit();
      final int pivotRow = (int) queue.pollFirst()[1];
      final Map<Integer, INumber> pivotEntries = rows.get(pivotRow);
      int pivotColumn = -1;
      for (int column : pivotEntries.keySet()) {
        final int size = columns.get(column).size();
        final int best = pivotColumn < 0 ? Integer.MAX_VALUE : columns.get(pivotColumn).size();
        if (size < best || (size == best && column < pivotColumn)) {
          pivotColumn = column;
        }
      }
      if (pivotColumn < 0) {
        return Boolean.FALSE;
      }
      pivotRows[step] = pivotRow;
      pivotColumns[step] = pivotColumn;
      // the columns count the remaining rows only
      for (int column : pivotEntries.keySet()) {
        columns.get(column).remove(pivotRow);
      }
      final INumber pivot = pivotEntries.get(pivotColumn);
      for (int row : columns.get(pivotColumn)) {
        final Map<Integer, INumber> target = rows.get(row);
        queue.remove(new long[] {target.size(), row});
        final INumber factor = target.remove(pivotColumn).divide(pivot).negate();
        entries--;
        for (Map.Entry<Integer, INumber> entry : pivotEntries.entrySet()) {
          final int column = entry.getKey();
          if (column == pivotColumn) {
            continue;
          }
          final INumber product = factor.times(entry.getValue());
          final INumber old = target.get(column);
          final INumber value = old == null ? product : old.plus(product);
          if (value.isZero()) {
            target.remove(column);
            columns.get(column).remove(row);
            entries--;
          } else {
            put(row, column, value);
          }
        }
        if (vector != null && !vector[pivotRow].isZero()) {
          vector[row] = vector[row].plus(factor.times(vector[pivotRow]));
        }
        queue.add(new long[] {target.size(), row});
      }
      columns.get(pivotColumn).clear();
      if (entries > maxEntries) {
        return null;
      }
    }
    return Boolean.TRUE;
  }

  /** The product of the pivots with the sign of the permutation from their rows to their columns. */
  private IExpr determinant() {
    final int[] permutation = new int[n];
    // multiply numbers of similar size
    INumber[] factors = new INumber[n];
    for (int i = 0; i < n; i++) {
      permutation[pivotRows[i]] = pivotColumns[i];
      factors[i] = rows.get(pivotRows[i]).get(pivotColumns[i]);
    }
    while (factors.length > 1) {
      final INumber[] products = new INumber[(factors.length + 1) / 2];
      for (int i = 0; i < products.length; i++) {
        products[i] = 2 * i + 1 < factors.length ? factors[2 * i].times(factors[2 * i + 1])
            : factors[2 * i];
      }
      factors = products;
    }
    return isOddPermutation(permutation) ? factors[0].negate() : factors[0];
  }

  private IExpr[] solution(EvalEngine engine) {
    final IExpr[] result = new IExpr[n];
    for (int step = n - 1; step >= 0; step--) {
      engine.checkTimeLimit();
      final int row = pivotRows[step];
      final int pivotColumn = pivotColumns[step];
      INumber sum = vector[row];
      for (Map.Entry<Integer, INumber> entry : rows.get(row).entrySet()) {
        if (entry.getKey() != pivotColumn) {
          sum = sum.plus(entry.getValue().times((INumber) result[entry.getKey()]).negate());
        }
      }
      result[pivotColumn] = sum.divide(rows.get(row).get(pivotColumn));
    }
    return result;
  }

  /** Whether the permutation of the numbers <code>0, 1, ..., n-1</code> is odd. */
  public static boolean isOddPermutation(int[] permutation) {
    final boolean[] visited = new boolean[permutation.length];
    boolean odd = false;
    for (int i = 0; i < permutation.length; i++) {
      // a cycle of even length is an odd permutation
      for (int j = i; !visited[j]; j = permutation[j]) {
        visited[j] = true;
        if (permutation[j] != i) {
          odd = !odd;
        }
      }
    }
    return odd;
  }
}
