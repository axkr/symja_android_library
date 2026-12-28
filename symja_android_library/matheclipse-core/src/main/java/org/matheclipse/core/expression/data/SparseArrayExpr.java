package org.matheclipse.core.expression.data;

import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Map.Entry;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import org.hipparchus.Field;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.exception.NullArgumentException;
import org.hipparchus.linear.AbstractFieldMatrix;
import org.hipparchus.linear.Array2DRowFieldMatrix;
import org.hipparchus.linear.ArrayFieldVector;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.FieldVector;
import org.hipparchus.linear.OpenMapRealMatrix;
import org.hipparchus.linear.OpenMapRealVector;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.hipparchus.util.MathUtils;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.CombinatoricUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Tensors;
import org.matheclipse.core.interfaces.EvalFlags;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.PatternMatcherAndEvaluator;
import org.matheclipse.parser.trie.Trie;
import org.matheclipse.parser.trie.TrieMatch;
import org.matheclipse.parser.trie.TrieNode;
import org.matheclipse.external.fastutil.ints.IntList;

/**
 * A sparse array implementation using a Trie data structure to store non-default elements. This
 * class is designed for efficient handling of arrays with many default-valued (often zero)
 * elements.
 *
 * <p>
 * It supports multi-dimensional arrays and provides various methods for manipulation, such as
 * algebraic operations, transformations, and conversions to other formats (dense arrays, matrices,
 * vectors).
 */
public class SparseArrayExpr extends DataExpr<Trie<int[], IExpr>>
    implements ISparseArray, Externalizable {

  /**
   * Represents a sparse matrix of `IExpr` elements, backed by a `SparseArrayExpr`.
   */
  public static class SparseExprMatrix extends AbstractFieldMatrix<IExpr> {
    final SparseArrayExpr array;

    /**
     * Creates a `SparseExprMatrix` with the given dimensions and default value.
     *
     * @param rowDimension The number of rows.
     * @param columnDimension The number of columns.
     * @param defaultValue The default value for matrix elements.
     */
    public SparseExprMatrix(final int rowDimension, final int columnDimension, IExpr defaultValue) {
      super(F.EXPR_FIELD, rowDimension, columnDimension);
      this.array = new SparseArrayExpr(Config.TRIE_INT2EXPR_BUILDER.build(),
          new int[] {rowDimension, columnDimension}, defaultValue, false);
    }

    /**
     * Creates a `SparseExprMatrix` from a `SparseArrayExpr`.
     *
     * @param array The sparse array.
     * @param copyArray if `true` a deep copy of the array is performed.
     */
    public SparseExprMatrix(SparseArrayExpr array, boolean copyArray) {
      super(F.EXPR_FIELD, array.fDimension[0], array.fDimension[1]);
      if (copyArray) {
        this.array = new SparseArrayExpr(array.fData, array.fDimension, array.fDefaultValue, true);
      } else {
        this.array = array;
      }
    }

    /**
     * Copy constructor.
     *
     * @param other Instance to copy.
     */
    public SparseExprMatrix(SparseExprMatrix other) {
      super(F.EXPR_FIELD, other.array.fDimension[0], other.array.fDimension[1]);
      this.array = new SparseArrayExpr(other.array.fData, other.array.fDimension,
          other.array.fDefaultValue, true);
    }

    /**
     * Change an entry in the specified row and column.
     *
     * @param row Row location of entry to be set.
     * @param column Column location of entry to be set.
     * @param increment Value to add to the current matrix entry in {@code (row, column)}.
     * @throws MathIllegalArgumentException if the row or column index is not valid.
     */
    @Override
    public void addToEntry(int row, int column, IExpr increment)
        throws MathIllegalArgumentException {
      final Trie<int[], IExpr> trie = array.fData;
      final int[] key = new int[] {row + 1, column + 1};
      IExpr value = trie.get(key);
      value = (value != null ? value : array.fDefaultValue).plus(increment);
      if (value.equals(array.fDefaultValue)) {
        trie.remove(key);
      } else {
        trie.put(key, value);
      }
    }

    /**
     * Make a (deep) copy of this.
     *
     * @return a copy of this matrix.
     */
    @Override
    public FieldMatrix<IExpr> copy() {
      return new SparseExprMatrix(this);
    }

    /**
     * Create a new FieldMatrix<T> of the same type as the instance with the supplied row and column
     * dimensions.
     *
     * @param rowDimension the number of rows in the new matrix
     * @param columnDimension the number of columns in the new matrix
     * @return a new matrix of the same type as the instance
     * @throws MathIllegalArgumentException if row or column dimension is not positive.
     */
    @Override
    public SparseExprMatrix createMatrix(int rowDimension, int columnDimension)
        throws MathIllegalArgumentException {
      return new SparseExprMatrix(rowDimension, columnDimension, F.C0);
    }

    @Override
    public int getColumnDimension() {
      return array.fDimension[1];
    }

    /**
     * Returns the entry in the specified row and column.
     *
     * @param row row location of entry to be fetched
     * @param column column location of entry to be fetched
     * @return matrix entry in [row,column] position
     * @throws MathIllegalArgumentException if the row or column index is not valid.
     */
    @Override
    public IExpr getEntry(int row, int column) throws MathIllegalArgumentException {
      IExpr value = array.fData.get(new int[] {row + 1, column + 1});
      return value == null ? array.fDefaultValue : value;
    }

    @Override
    public int getRowDimension() {
      return array.fDimension[0];
    }

    public SparseArrayExpr getSparseArray() {
      return array;
    }

    /**
     * Postmultiply this matrix by {@code m}. If the default value of this matrix is zero, only the
     * stored entries of this matrix are visited, and only the stored entries of {@code m} if
     * {@code m} is a sparse matrix with the default value zero.
     *
     * @param m Matrix to postmultiply by.
     * @return {@code this} * {@code m}.
     * @throws MathIllegalArgumentException if the number of columns of {@code this} matrix is not
     *         equal to the number of rows of matrix {@code m}.
     */
    @Override
    public SparseExprMatrix multiply(final FieldMatrix<IExpr> m)
        throws MathIllegalArgumentException {
      checkMultiplicationCompatible(m);

      final int nRows = getRowDimension();
      final int nCols = m.getColumnDimension();
      final SparseExprMatrix out = createMatrix(nRows, nCols);
      final MatrixRows left = new MatrixRows(this);
      final MatrixRows right = new MatrixRows(m);
      final EvalEngine engine = EvalEngine.get();
      for (int row : left.nonZeroRows()) {
        multiplyRow(left, row, right, engine).forEach((col, value) -> {
          if (!value.equals(F.C0)) {
            out.array.fData.put(new int[] {row + 1, col + 1}, value);
          }
        });
      }
      return out;
    }

    /**
     * The product <code>m . this</code> with a dense matrix {@code m} on the left side.
     *
     * @return a dense matrix
     * @throws MathIllegalArgumentException if the number of rows of {@code this} matrix is not
     *         equal to the number of columns of matrix {@code m}.
     */
    public FieldMatrix<IExpr> preMultiply(final FieldMatrix<IExpr> m)
        throws MathIllegalArgumentException {
      if (m.getColumnDimension() != getRowDimension()) {
        throw new MathIllegalArgumentException(LocalizedCoreFormats.DIMENSIONS_MISMATCH,
            m.getColumnDimension(), getRowDimension());
      }
      final IExpr[][] out = new IExpr[m.getRowDimension()][getColumnDimension()];
      final MatrixRows left = new MatrixRows(m);
      final MatrixRows right = new MatrixRows(this);
      final EvalEngine engine = EvalEngine.get();
      for (int row = 0; row < out.length; row++) {
        final IExpr[] outRow = out[row];
        Arrays.fill(outRow, F.C0);
        multiplyRow(left, row, right, engine).forEach((col, value) -> outRow[col] = value);
      }
      return new Array2DRowFieldMatrix<IExpr>(F.EXPR_FIELD, out, false);
    }

    /**
     * The product <code>v . this</code>.
     *
     * @return a sparse vector if {@code v} is a sparse vector, otherwise a dense vector
     */
    @Override
    public FieldVector<IExpr> preMultiply(final FieldVector<IExpr> v)
        throws MathIllegalArgumentException {
      if (v.getDimension() != getRowDimension()) {
        throw new MathIllegalArgumentException(LocalizedCoreFormats.DIMENSIONS_MISMATCH,
            v.getDimension(), getRowDimension());
      }
      if (!array.fDefaultValue.isZero()) {
        return super.preMultiply(v);
      }
      final java.util.Map<Integer, IASTAppendable> sums = new java.util.TreeMap<>();
      for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
        final int[] key = entry.getKey();
        final IExpr value = v.getEntry(key[0] - 1);
        if (!value.isZero()) {
          sums.computeIfAbsent(key[1] - 1, k -> F.PlusAlloc(8))
              .append(entry.getValue().times(value));
        }
      }
      final EvalEngine engine = EvalEngine.get();
      final FieldVector<IExpr> out;
      if (v instanceof SparseExprVector) {
        out = new SparseExprVector(getColumnDimension(), F.C0);
      } else {
        final IExpr[] zeros = new IExpr[getColumnDimension()];
        Arrays.fill(zeros, F.C0);
        out = new ArrayFieldVector<IExpr>(F.EXPR_FIELD, zeros, false);
      }
      sums.forEach(
          (col, plus) -> out.setEntry(col, engine.evaluate(plus.oneIdentity(F.C0))));
      return out;
    }

    /** One row of the product of two matrices: the values of the columns with a product in it. */
    private static java.util.Map<Integer, IExpr> multiplyRow(MatrixRows left, int row,
        MatrixRows right, EvalEngine engine) {
      engine.checkTimeLimit();
      final java.util.Map<Integer, INumber> numbers = new java.util.HashMap<>();
      final java.util.Map<Integer, IASTAppendable> terms = new java.util.HashMap<>();
      final int[] leftColumns = left.columns(row);
      final IExpr[] leftValues = left.values(row);
      for (int i = 0; i < leftValues.length; i++) {
        final IExpr x = leftValues[i];
        final int k = leftColumns == null ? i : leftColumns[i];
        final int[] columns = right.columns(k);
        final IExpr[] values = right.values(k);
        for (int j = 0; j < values.length; j++) {
          final IExpr y = values[j];
          final int col = columns == null ? j : columns[j];
          if (x.isNumber() && y.isNumber()) {
            numbers.merge(col, ((INumber) x).times((INumber) y), INumber::plus);
          } else {
            terms.computeIfAbsent(col, c -> F.PlusAlloc()).append(F.Times(x, y));
          }
        }
      }
      final java.util.Map<Integer, IExpr> result = new java.util.TreeMap<>(numbers);
      terms.forEach((col, plus) -> {
        final INumber number = numbers.get(col);
        if (number != null) {
          plus.append(number);
        }
        result.put(col, engine.evaluate(plus.oneIdentity0()));
      });
      return result;
    }

    /**
     * The rows of a matrix: the columns and values of the stored entries of a sparse matrix with the
     * default value zero, or all values of the rows of another matrix.
     */
    private static final class MatrixRows {
      private static final int[] NO_COLUMNS = new int[0];
      private static final IExpr[] NO_VALUES = new IExpr[0];

      /** <code>null</code> if all columns of the rows are stored in {@link #values}. */
      private final int[][] columns;
      private final IExpr[][] values;

      MatrixRows(FieldMatrix<IExpr> matrix) {
        final int rows = matrix.getRowDimension();
        values = new IExpr[rows][];
        final SparseArrayExpr sparse =
            matrix instanceof SparseExprMatrix ? ((SparseExprMatrix) matrix).array : null;
        if (sparse == null || !sparse.fDefaultValue.isZero()) {
          columns = null;
          final int cols = matrix.getColumnDimension();
          for (int i = 0; i < rows; i++) {
            final IExpr[] row = new IExpr[cols];
            if (sparse != null) {
              Arrays.fill(row, sparse.fDefaultValue);
            } else {
              for (int j = 0; j < cols; j++) {
                row[j] = matrix.getEntry(i, j);
              }
            }
            values[i] = row;
          }
          if (sparse != null) {
            for (TrieNode<int[], IExpr> entry : sparse.fData.nodeSet()) {
              values[entry.getKey()[0] - 1][entry.getKey()[1] - 1] = entry.getValue();
            }
          }
          return;
        }
        final int[] counts = new int[rows];
        for (TrieNode<int[], IExpr> entry : sparse.fData.nodeSet()) {
          counts[entry.getKey()[0] - 1]++;
        }
        columns = new int[rows][];
        for (TrieNode<int[], IExpr> entry : sparse.fData.nodeSet()) {
          final int[] key = entry.getKey();
          final int row = key[0] - 1;
          if (values[row] == null) {
            columns[row] = new int[counts[row]];
            values[row] = new IExpr[counts[row]];
            counts[row] = 0;
          }
          columns[row][counts[row]] = key[1] - 1;
          values[row][counts[row]++] = entry.getValue();
        }
      }

      /** The columns of {@link #values(int)}, or <code>null</code> for all columns. */
      int[] columns(int row) {
        return columns == null ? null : columns[row] == null ? NO_COLUMNS : columns[row];
      }

      IExpr[] values(int row) {
        return values[row] == null ? NO_VALUES : values[row];
      }

      /** The rows which have at least one entry. */
      int[] nonZeroRows() {
        return java.util.stream.IntStream.range(0, values.length).filter(i -> values[i] != null)
            .toArray();
      }
    }

    /**
     * Change an entry in the specified row and column.
     *
     * @param row Row location of entry to be set.
     * @param column Column location of entry to be set.
     * @param factor Multiplication factor for the current matrix entry in {@code (row,column)}
     * @throws MathIllegalArgumentException if the row or column index is not valid.
     */
    @Override
    public void multiplyEntry(int row, int column, IExpr factor)
        throws MathIllegalArgumentException {
      final Trie<int[], IExpr> trie = array.fData;
      final int[] key = new int[] {row + 1, column + 1};
      IExpr value = trie.get(key);
      value = (value != null ? value : array.fDefaultValue).multiply(factor);
      if (value.equals(array.fDefaultValue)) {
        trie.remove(key);
      } else {
        trie.put(key, value);
      }
    }

    /**
     * Returns the result of multiplying this by the vector {@code fv}. Optimized to iterate over
     * sparse nodes and bypass O(N^2) dense loops when the matrix default value is zero.
     *
     * @param fv the vector to operate on
     * @return {@code this * fv}
     * @throws MathIllegalArgumentException if the number of columns of {@code this} matrix is not
     *         equal to the size of the vector {@code fv}.
     */
    @Override
    public SparseExprVector operate(final FieldVector<IExpr> fv)
        throws MathIllegalArgumentException {
      final int nRows = getRowDimension();
      final int nCols = getColumnDimension();

      if (fv.getDimension() != nCols) {
        throw new MathIllegalArgumentException(LocalizedCoreFormats.DIMENSIONS_MISMATCH,
            fv.getDimension(), nCols);
      }

      SparseExprVector out = new SparseExprVector(nRows, F.C0);

      if (array.fDefaultValue.isZero()) {
        // Fast path: Matrix default is 0. Time complexity is O(k)
        // where k is the number of non-zero matrix elements.
        java.util.Map<Integer, IASTAppendable> rowSums = new java.util.HashMap<>();

        for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
          int[] key = entry.getKey();
          int r = key[0] - 1;
          int c = key[1] - 1;

          IExpr mVal = entry.getValue();
          IExpr vVal = fv.getEntry(c);

          if (!vVal.isZero()) {
            IASTAppendable plus = rowSums.computeIfAbsent(r, k -> F.PlusAlloc(8)); //
            plus.append(mVal.times(vVal));
          }
        }

        EvalEngine engine = EvalEngine.get();
        for (java.util.Map.Entry<Integer, IASTAppendable> rowEntry : rowSums.entrySet()) {
          IExpr evaluatedSum = engine.evaluate(rowEntry.getValue().oneIdentity(F.C0));
          out.setEntry(rowEntry.getKey(), evaluatedSum);
        }
      } else {
        // Slow path: Fallback for non-zero default matrix elements.
        EvalEngine engine = EvalEngine.get();
        for (int row = 0; row < nRows; row++) {
          IASTAppendable plus = F.PlusAlloc(nCols); //
          for (int col = 0; col < nCols; col++) {
            plus.append(getEntry(row, col).times(fv.getEntry(col)));
          }
          out.setEntry(row, engine.evaluate(plus.oneIdentity(F.C0)));
        }
      }

      return out;
    }

    /**
     * Set the entry in the specified row and column.
     *
     * @param row row location of entry to be set
     * @param column column location of entry to be set
     * @param value matrix entry to be set in row,column
     * @throws MathIllegalArgumentException if the row or column index is not valid.
     */
    @Override
    public void setEntry(int row, int column, IExpr value) throws MathIllegalArgumentException {
      final Trie<int[], IExpr> trie = array.fData;
      final int[] key = new int[] {row + 1, column + 1};
      if (value.equals(array.fDefaultValue)) {
        trie.remove(key);
      } else {
        trie.put(key, value);
      }
    }
  }

  /**
   * This class implements the {@link FieldVector} interface with a {@link SparseArrayExpr} backing
   * store.
   *
   * <p>
   * <b>Note:</b> in Symja sparse arrays the offset is +1 compared to java arrays or hipparchus
   * <code>FieldVector</code>.
   */
  public static class SparseExprVector implements FieldVector<IExpr> {
    /** The underlying sparse array. */
    final SparseArrayExpr array;
    /** Dimension of the vector. */
    private final int virtualSize;

    /**
     * Creates a `SparseExprVector` with a given size and default value.
     *
     * @param virtualSize The size of the vector.
     * @param defaultValue The default value for vector elements.
     */
    public SparseExprVector(final int virtualSize, IExpr defaultValue) {
      this.array = new SparseArrayExpr(Config.TRIE_INT2EXPR_BUILDER.build(),
          new int[] {virtualSize}, defaultValue, false);
      this.virtualSize = virtualSize;
    }


    /**
     * Creates a `SparseExprVector` from a `SparseArrayExpr`.
     *
     * @param array The sparse array.
     * @param copyArray if `true` a deep copy of the array is performed.
     */
    public SparseExprVector(SparseArrayExpr array, boolean copyArray) {
      this.array = copyArray ? array.copy() : array;
      this.virtualSize = array.fDimension[0];
    }

    /**
     * Build a resized vector, for use with append.
     *
     * @param array original vector
     * @param resize amount to add.
     */
    protected SparseExprVector(SparseArrayExpr array, int resize) {
      this.array = array.copy();
      this.virtualSize = array.fDimension[0] + resize;
      this.array.fDimension[0] = virtualSize;
    }

    /**
     * Copy constructor.
     *
     * @param other Instance to copy.
     */
    public SparseExprVector(SparseExprVector other) {
      this.array = new SparseArrayExpr(other.array.fData, other.array.fDimension,
          other.array.fDefaultValue, true);
      this.virtualSize = other.array.fDimension[0];
    }

    /**
     * Build a resized vector, for use with append.
     *
     * @param v Original vector
     * @param resize Amount to add.
     */
    protected SparseExprVector(SparseExprVector v, int resize) {
      this(v.array, resize);
    }


    /**
     * Compute the sum of `this` and `v`. Optimized to iterate over sparse nodes if `v` is also a
     * SparseExprVector.
     *
     * @param v vector to be added
     * @return `this + v`
     * @throws MathIllegalArgumentException if `v` is not the same size as `this`
     */
    @Override
    public SparseExprVector add(FieldVector<IExpr> v) throws MathIllegalArgumentException {
      final int n = v.getDimension();
      // CPD-OFF element-wise operators and rank specialisations
      checkVectorDimensions(n);

      if (v instanceof SparseExprVector) {
        SparseExprVector vSparse = (SparseExprVector) v;
        // the positions where both vectors are default hold the sum of the two default values
        IExpr newDefault = array.fDefaultValue.plus(vSparse.array.fDefaultValue);
        SparseExprVector res = new SparseExprVector(getDimension(), newDefault);

        // Add elements present in 'this'
        for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
          int[] key = entry.getKey();
          IExpr vValue = vSparse.array.getIndex(key);
          res.setEntry(key[0] - 1, entry.getValue().plus(vValue));
        }

        // Add elements present in 'v' but default in 'this'
        for (TrieNode<int[], IExpr> entry : vSparse.array.fData.nodeSet()) {
          int[] key = entry.getKey();
          if (!array.fData.containsKey(key)) {
            res.setEntry(key[0] - 1, array.fDefaultValue.plus(entry.getValue()));
            // CPD-ON
          }
        }
        return res;
      }

      // Fallback for dense vectors; every position is set explicitly
      SparseExprVector res = new SparseExprVector(getDimension(), array.fDefaultValue);
      for (int i = 0; i < n; i++) {
        res.setEntry(i, getEntry(i).plus(v.getEntry(i)));
      }
      return res;
    }

    /**
     * Append a vector to `this` vector.
     *
     * @param v vector to be appended
     * @return a new vector
     */
    @Override
    public SparseExprVector append(FieldVector<IExpr> v) {
      final int n = v.getDimension();
      SparseExprVector res = new SparseExprVector(array, n);

      if (v instanceof SparseExprVector) {
        SparseExprVector vSparse = (SparseExprVector) v;
        boolean sameDefault = array.fDefaultValue.equals(vSparse.array.fDefaultValue);

        if (sameDefault) {
          // Fast-path
          for (TrieNode<int[], IExpr> entry : vSparse.array.fData.nodeSet()) {
            res.setEntry(entry.getKey()[0] - 1 + virtualSize, entry.getValue());
          }
        } else {
          // Dense copy to explicitly override mismatched default spaces
          for (int i = 0; i < n; i++) {
            res.setEntry(i + virtualSize, v.getEntry(i));
          }
        }
      } else {
        for (int i = 0; i < n; i++) {
          res.setEntry(i + virtualSize, v.getEntry(i));
        }
      }
      return res;
    }

    /**
     * Append a single element to `this` vector.
     *
     * @param d element to be appended
     * @return a new vector
     */
    @Override
    public SparseExprVector append(IExpr d) {
      MathUtils.checkNotNull(d);
      SparseExprVector res = new SparseExprVector(this, 1);
      res.setEntry(virtualSize, d);
      return res;
    }

    /**
     * Checks if the given index is valid.
     *
     * @param index the index to be checked.
     * @throws MathIllegalArgumentException if the index is not valid.
     */
    private void checkIndex(final int index) throws MathIllegalArgumentException {
      MathUtils.checkRangeInclusive(index, 0, getDimension() - 1);
    }

    /**
     * Checks if the given dimension matches the vector's dimension.
     * 
     * @param n
     * @throws MathIllegalArgumentException
     */
    protected void checkVectorDimensions(int n) throws MathIllegalArgumentException {
      if (getDimension() != n) {
        throw new MathIllegalArgumentException(LocalizedCoreFormats.DIMENSIONS_MISMATCH,
            getDimension(), n);
      }
    }

    @Override
    public SparseExprVector copy() {
      return new SparseExprVector(this);
    }

    /**
     * Compute the dot product.
     *
     * @param v vector with which dot product should be computed
     * @return the scalar dot product of {@code this} and {@code v}
     * @throws MathIllegalArgumentException if {@code v} is not the same size as {@code this}
     */
    @Override
    public IExpr dotProduct(FieldVector<IExpr> v) throws MathIllegalArgumentException {
      checkVectorDimensions(v.getDimension());

      if (array.fDefaultValue.isZero()) {
        // Fast path for standard sparse vectors
        IASTAppendable plus = F.PlusAlloc(array.fData.size());
        for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
          int[] key = entry.getKey();
          plus.append(v.getEntry(key[0] - 1).multiply(entry.getValue()));
        }
        return EvalEngine.get().evaluate(plus.oneIdentity(F.C0));
      } else {
        // Mathematical fallback for vectors with non-zero default elements
        IASTAppendable plus = F.PlusAlloc(virtualSize);
        for (int i = 0; i < virtualSize; i++) {
          plus.append(getEntry(i).multiply(v.getEntry(i)));
        }
        return EvalEngine.get().evaluate(plus.oneIdentity(F.C0));
      }
    }

    /**
     * Element-by-element division. Optimized to avoid dense map lookups when both vectors are
     * sparse.
     *
     * @param v vector by which instance elements must be divided
     * @return a vector containing `this[i] / v[i]` for all `i`
     * @throws MathIllegalArgumentException if `v` is not the same size as `this`
     * @throws MathRuntimeException if one entry of `v` is zero.
     */
    @Override
    public SparseExprVector ebeDivide(FieldVector<IExpr> v)
        // CPD-OFF element-wise operators and rank specialisations
        throws MathIllegalArgumentException, MathRuntimeException {
      checkVectorDimensions(v.getDimension());

      if (v instanceof SparseExprVector) {
        SparseExprVector vSparse = (SparseExprVector) v;
        // the positions where both vectors are default hold the quotient of the two default values
        IExpr newDefault = array.fDefaultValue.divide(vSparse.array.fDefaultValue);
        SparseExprVector res = new SparseExprVector(getDimension(), newDefault);

        // Divide elements present in 'this'
        for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
          int[] key = entry.getKey();
          IExpr vValue = vSparse.array.getIndex(key);
          res.setEntry(key[0] - 1, entry.getValue().divide(vValue));
        }

        // Divide elements present in 'v' but default in 'this'
        for (TrieNode<int[], IExpr> entry : vSparse.array.fData.nodeSet()) {
          int[] key = entry.getKey();
          if (!array.fData.containsKey(key)) {
            res.setEntry(key[0] - 1, array.fDefaultValue.divide(entry.getValue()));
            // CPD-ON
          }
        }
        return res;
      }

      // Fallback for dense vectors; every position is set explicitly
      SparseExprVector res = new SparseExprVector(getDimension(), array.fDefaultValue);
      for (int i = 0; i < getDimension(); i++) {
        res.setEntry(i, getEntry(i).divide(v.getEntry(i)));
      }
      return res;
    }

    /**
     * Element-by-element multiplication. Optimized to avoid dense map lookups when both vectors are
     * sparse.
     *
     * @param v vector by which instance elements must be multiplied
     * @return a vector containing `this[i] * v[i]` for all `i`
     * @throws MathIllegalArgumentException if `v` is not the same size as `this`
     */
    @Override
    // CPD-OFF element-wise operators and rank specialisations
    public SparseExprVector ebeMultiply(FieldVector<IExpr> v) throws MathIllegalArgumentException {
      checkVectorDimensions(v.getDimension());

      if (v instanceof SparseExprVector) {
        SparseExprVector vSparse = (SparseExprVector) v;
        // the positions where both vectors are default hold the product of the two default values
        IExpr newDefault = array.fDefaultValue.times(vSparse.array.fDefaultValue);
        SparseExprVector res = new SparseExprVector(getDimension(), newDefault);

        // Multiply elements present in 'this'
        for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
          int[] key = entry.getKey();
          IExpr vValue = vSparse.array.getIndex(key);
          res.setEntry(key[0] - 1, entry.getValue().times(vValue));
        }

        // Multiply elements present in 'v' but default in 'this'
        for (TrieNode<int[], IExpr> entry : vSparse.array.fData.nodeSet()) {
          int[] key = entry.getKey();
          if (!array.fData.containsKey(key)) {
            res.setEntry(key[0] - 1, array.fDefaultValue.times(entry.getValue()));
            // CPD-ON
          }
        }
        return res;
      }

      // Fallback for dense vectors; every position is set explicitly
      SparseExprVector res = new SparseExprVector(getDimension(), array.fDefaultValue);
      for (int i = 0; i < getDimension(); i++) {
        res.setEntry(i, getEntry(i).times(v.getEntry(i)));
      }
      return res;
    }

    /**
     * Returns the size of the vector.
     *
     * @return size
     */
    @Override
    public int getDimension() {
      return array.fDimension[0];
    }

    /**
     * Returns the entry in the specified index.
     *
     * @param index Index location of entry to be fetched.
     * @return the vector entry at {@code index}.
     * @throws MathIllegalArgumentException if the index is not valid.
     */
    @Override
    public IExpr getEntry(int index) throws MathIllegalArgumentException {
      IExpr value = array.fData.get(new int[] {index + 1});
      return value == null ? array.fDefaultValue : value;
    }

    /**
     * Get the type of field elements of the vector.
     *
     * @return type of field elements of the vector
     */
    @Override
    public Field<IExpr> getField() {
      return F.EXPR_FIELD;
    }

    /**
     * Get the underlying sparse array.
     *
     * @return The sparse array.
     */
    public SparseArrayExpr getSparseArray() {
      return array;
    }

    /**
     * Get a subvector from consecutive elements.
     *
     * @param index index of first element.
     * @param n number of elements to be retrieved.
     * @return a vector containing n elements.
     * @throws MathIllegalArgumentException if the index is not valid.
     * @throws MathIllegalArgumentException if the number of elements if not positive.
     */
    @Override
    public SparseExprVector getSubVector(int index, int n) throws MathIllegalArgumentException {
      if (n < 0) {
        throw new MathIllegalArgumentException(
            LocalizedCoreFormats.NUMBER_OF_ELEMENTS_SHOULD_BE_POSITIVE, n);
      }
      checkIndex(index);
      checkIndex(index + n - 1);
      SparseExprVector res = new SparseExprVector(n, array.fDefaultValue);
      int end = index + n;

      for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
        int[] key = entry.getKey();
        IExpr value = entry.getValue();
        if (key[0] >= index + 1 && key[0] < end + 1) {
          res.setEntry(key[0] - index - 1, value);
        }
      }
      return res;
    }

    /**
     * Map an addition operation to each entry.
     *
     * @param d value to be added to each entry
     * @return {@code this + d}
     * @throws NullArgumentException if {@code d} is {@code null}.
     */
    @Override
    public SparseExprVector mapAdd(IExpr d) throws NullArgumentException {
      return copy().mapAddToSelf(d);
    }

    /**
     * Map an addition operation to each entry.
     *
     * <p>
     * The instance <strong>is</strong> changed by this method.
     *
     * @param d value to be added to each entry
     * @return for convenience, return {@code this}
     * @throws NullArgumentException if {@code d} is {@code null}.
     */
    @Override
    public SparseExprVector mapAddToSelf(IExpr d) throws NullArgumentException {
      IExpr newDefault = array.fDefaultValue.plus(d);
      Trie<int[], IExpr> newTrie = Config.TRIE_INT2EXPR_BUILDER.build();
      for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
        IExpr newVal = entry.getValue().plus(d);
        if (!newVal.equals(newDefault)) {
          newTrie.put(entry.getKey(), newVal);
        }
      }
      array.fDefaultValue = newDefault;
      array.fData = newTrie;
      return this;
    }

    /**
     * Map a division operation to each entry.
     *
     * @param d value to divide all entries by
     * @return {@code this / d}
     * @throws NullArgumentException if {@code d} is {@code null}.
     * @throws MathRuntimeException if {@code d} is zero.
     */
    @Override
    public SparseExprVector mapDivide(IExpr d) throws NullArgumentException, MathRuntimeException {
      return copy().mapDivideToSelf(d);
    }

    /**
     * Map a division operation to each entry.
     *
     * <p>
     * The instance <strong>is</strong> changed by this method.
     *
     * @param d value to divide all entries by
     * @return for convenience, return {@code this}
     * @throws NullArgumentException if {@code d} is {@code null}.
     * @throws MathRuntimeException if {@code d} is zero.
     */
    @Override
    public SparseExprVector mapDivideToSelf(IExpr d)
        throws NullArgumentException, MathRuntimeException {
      IExpr newDefault = array.fDefaultValue.divide(d);
      Trie<int[], IExpr> newTrie = Config.TRIE_INT2EXPR_BUILDER.build();
      for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
        IExpr newVal = entry.getValue().divide(d);
        if (!newVal.equals(newDefault)) {
          newTrie.put(entry.getKey(), newVal);
        }
      }
      array.fDefaultValue = newDefault;
      array.fData = newTrie;
      return this;
    }

    /**
     * Map the 1/x function to each entry.
     *
     * @return a vector containing the result of applying the function to each entry.
     * @throws MathRuntimeException if one of the entries is zero.
     */
    @Override
    public SparseExprVector mapInv() throws MathRuntimeException {
      return copy().mapInvToSelf();
    }

    /**
     * Map the 1/x function to each entry.
     *
     * <p>
     * The instance <strong>is</strong> changed by this method.
     *
     * @return for convenience, return {@code this}
     * @throws MathRuntimeException if one of the entries is zero.
     */
    @Override
    public SparseExprVector mapInvToSelf() throws MathRuntimeException {
      IExpr newDefault = array.fDefaultValue.inverse();
      Trie<int[], IExpr> newTrie = Config.TRIE_INT2EXPR_BUILDER.build();
      for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
        IExpr newVal = entry.getValue().inverse();
        if (!newVal.equals(newDefault)) {
          newTrie.put(entry.getKey(), newVal);
        }
      }
      array.fDefaultValue = newDefault;
      array.fData = newTrie;
      return this;
    }

    /**
     * Map a multiplication operation to each entry.
     *
     * @param d value to multiply all entries by
     * @return {@code this * d}
     * @throws NullArgumentException if {@code d} is {@code null}.
     */
    @Override
    public SparseExprVector mapMultiply(IExpr d) throws NullArgumentException {
      return copy().mapMultiplyToSelf(d);
    }

    /**
     * Map a multiplication operation to each entry.
     *
     * <p>
     * The instance <strong>is</strong> changed by this method.
     *
     * @param d value to multiply all entries by
     * @return for convenience, return {@code this}
     * @throws NullArgumentException if {@code d} is {@code null}.
     */
    @Override
    public SparseExprVector mapMultiplyToSelf(IExpr d) throws NullArgumentException {
      IExpr newDefault = array.fDefaultValue.multiply(d);
      Trie<int[], IExpr> newTrie = Config.TRIE_INT2EXPR_BUILDER.build();
      for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
        IExpr newVal = entry.getValue().multiply(d);
        if (!newVal.equals(newDefault)) {
          newTrie.put(entry.getKey(), newVal);
        }
      }
      array.fDefaultValue = newDefault;
      array.fData = newTrie;
      return this;
    }

    /**
     * Map a subtraction operation to each entry.
     *
     * @param d value to be subtracted to each entry
     * @return {@code this - d}
     * @throws NullArgumentException if {@code d} is {@code null}
     */
    @Override
    public SparseExprVector mapSubtract(IExpr d) throws NullArgumentException {
      return copy().mapSubtractToSelf(d);
    }

    /**
     * Map a subtraction operation to each entry.
     *
     * <p>
     * The instance <strong>is</strong> changed by this method.
     *
     * @param d value to be subtracted to each entry
     * @return for convenience, return {@code this}
     * @throws NullArgumentException if {@code d} is {@code null}
     */
    @Override
    public SparseExprVector mapSubtractToSelf(IExpr d) throws NullArgumentException {
      return mapAddToSelf(d.negate());
    }

    /**
     * Compute the outer product.
     *
     * @param fv vector with which outer product should be computed
     * @return the matrix outer product between instance and fv
     */
    @Override
    public SparseExprMatrix outerProduct(FieldVector<IExpr> fv) {
      final SparseExprVector v = sparseVector(fv);
      final int n = v.getDimension();
      IExpr thisDefault = array.fDefaultValue;
      IExpr thatDefault = v.array.fDefaultValue;
      SparseExprMatrix res = new SparseExprMatrix(virtualSize, n, thisDefault.times(thatDefault));

      if (thisDefault.isZero() && thatDefault.isZero()) {
        // only the products of two stored elements can differ from the default value 0
        for (TrieNode<int[], IExpr> entry1 : array.fData.nodeSet()) {
          int[] key1 = entry1.getKey();
          IExpr value1 = entry1.getValue();

          for (TrieNode<int[], IExpr> entry2 : v.array.fData.nodeSet()) {
            int[] key2 = entry2.getKey();
            res.setEntry(key1[0] - 1, key2[0] - 1, value1.multiply(entry2.getValue()));
          }
        }
        return res;
      }

      // a stored element of one vector combined with the default value of the other one also
      // differs from the default value of the result
      for (int i = 0; i < virtualSize; i++) {
        IExpr value1 = getEntry(i);
        boolean isDefault1 = value1.equals(thisDefault);
        for (int j = 0; j < n; j++) {
          IExpr value2 = v.getEntry(j);
          if (isDefault1 && value2.equals(thatDefault)) {
            // the product is the default value of the result
            continue;
          }
          res.setEntry(i, j, value1.multiply(value2));
        }
      }
      return res;
    }

    /** The vector itself if it is sparse, otherwise a sparse vector with its elements. */
    private static SparseExprVector sparseVector(FieldVector<IExpr> v) {
      if (v instanceof SparseExprVector) {
        return (SparseExprVector) v;
      }
      final SparseExprVector result = new SparseExprVector(v.getDimension(), F.C0);
      for (int i = 0; i < v.getDimension(); i++) {
        result.setEntry(i, v.getEntry(i));
      }
      return result;
    }

    /**
     * Find the orthogonal projection of this vector onto another vector.
     *
     * @param fv field vector onto which {@code this} must be projected
     * @return projection of {@code this} onto {@code fv}
     * @throws MathIllegalArgumentException if {@code fv} is not the same size as {@code this}
     * @throws MathRuntimeException if {@code fv} is the null vector.
     */
    @Override
    public SparseExprVector projection(FieldVector<IExpr> fv)
        throws MathIllegalArgumentException, MathRuntimeException {
      checkVectorDimensions(fv.getDimension());
      final SparseExprVector v = sparseVector(fv);
      return v.mapMultiply(dotProduct(v).divide(v.dotProduct(v)));
    }

    /**
     * Set all elements to a single value.
     *
     * @param value single value to set for all elements
     */
    @Override
    public void set(IExpr value) {
      MathUtils.checkNotNull(value);
      for (int i = 0; i < virtualSize; i++) {
        setEntry(i, value);
      }
    }

    /**
     * Set a single element.
     *
     * @param index element index.
     * @param value new value for the element.
     * @throws MathIllegalArgumentException if the index is not valid.
     * @see #getEntry(int)
     */
    @Override
    public void setEntry(int index, IExpr value) throws MathIllegalArgumentException {
      final Trie<int[], IExpr> trie = array.fData;
      final int[] key = new int[] {index + 1};
      if (value.equals(array.fDefaultValue)) {
        trie.remove(key);
      } else {
        trie.put(key, value);
      }
    }

    /**
     * Set a set of consecutive elements.
     *
     * @param index index of first element to be set.
     * @param v vector containing the values to set.
     * @throws MathIllegalArgumentException if the index is not valid.
     */
    @Override
    public void setSubVector(int index, FieldVector<IExpr> v) throws MathIllegalArgumentException {
      checkIndex(index);
      checkIndex(index + v.getDimension() - 1);
      final int n = v.getDimension();
      for (int i = 0; i < n; i++) {
        setEntry(i + index, v.getEntry(i));
      }
    }

    /**
     * Compute {@code this} minus {@code fv}.
     *
     * @param fv vector to be subtracted
     * @return {@code this - fv}
     * @throws MathIllegalArgumentException if {@code fv} is not the same size as {@code this}
     */
    @Override
    public SparseExprVector subtract(FieldVector<IExpr> fv) throws MathIllegalArgumentException {
      if (fv instanceof SparseExprVector) {
        SparseExprVector v = (SparseExprVector) fv;
        checkVectorDimensions(v.getDimension());

        IExpr newDefault = array.fDefaultValue.subtract(v.array.fDefaultValue);
        SparseExprVector res = new SparseExprVector(getDimension(), newDefault);

        // Subtract explicitly set elements in 'this'
        for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
          int[] key = entry.getKey();
          IExpr vVal = v.array.getIndex(key);
          IExpr newVal = entry.getValue().subtract(vVal);

          if (!newVal.equals(newDefault)) {
            res.array.fData.put(key, newVal);
          }
        }

        // Subtract explicit elements from 'v' that were default in 'this'
        for (TrieNode<int[], IExpr> entry : v.array.fData.nodeSet()) {
          int[] key = entry.getKey();
          if (!array.fData.containsKey(key)) {
            IExpr newVal = array.fDefaultValue.subtract(entry.getValue());
            if (!newVal.equals(newDefault)) {
              res.array.fData.put(key, newVal);
            }
          }
        }
        return res;
      }

      // Fallback for dense subtraction
      SparseExprVector res = new SparseExprVector(getDimension(), array.fDefaultValue);
      for (int i = 0; i < getDimension(); i++) {
        res.setEntry(i, getEntry(i).subtract(fv.getEntry(i)));
      }
      return res;
    }

    /**
     * Convert the vector to a IExpr array.
     *
     * <p>
     * The array is independent from vector data, it's elements are copied.
     *
     * @return array containing a copy of vector elements
     */
    @Override
    public IExpr[] toArray() {
      IExpr[] res = new IExpr[virtualSize];
      for (int i = 0; i < res.length; i++) {
        res[i] = array.fDefaultValue;
      }
      Trie<int[], IExpr> trie = array.fData;
      for (TrieNode<int[], IExpr> entry : trie.nodeSet()) {
        res[entry.getKey()[0] - 1] = entry.getValue();
      }
      return res;
    }

    /**
     * Get a string representation for this vector.
     * 
     * @return a string representation for this vector
     */
    @Override
    public String toString() {
      final int dims = getDimension();
      final StringBuffer res = new StringBuffer();
      String fullClassName = getClass().getName();
      String shortClassName = fullClassName.substring(fullClassName.lastIndexOf('.') + 1);
      res.append(shortClassName).append('{');
      for (int j = 0; j < dims; ++j) {
        if (j > 0) {
          res.append(',');
        }
        res.append(getEntry(j));
      }
      res.append('}');
      return res.toString();
    }
  }

  /**
   * Create array rules from the nested lists. From array rules a sparse array can be created.
   *
   * @param nestedListsOfValues
   */
  public static IAST arrayRules(IAST nestedListsOfValues, IExpr defaultValue) {
    int depth = SparseArrayExpr.depth(nestedListsOfValues, 1);
    if (depth < 0) {
      return F.NIL;
    }
    // default value rule is additionally appended at the end!
    IASTAppendable result =
        F.ListAlloc(F.allocMin32(F.allocLevel1(nestedListsOfValues, x -> x.isList()) + 2));
    IASTMutable positions = F.constantArray(F.C1, depth);
    if (SparseArrayExpr.arrayRulesRecursive(nestedListsOfValues, depth + 1, depth, positions,
        defaultValue, result)) {
      result.append(F.Rule(F.constantArray(F.$b(), depth), defaultValue));
      return result;
    }
    return F.NIL;
  }

  private static boolean arrayRulesRecursive(IAST nestedListsOfValues, int count, int level,
      IASTMutable positions, IExpr defaultValue, IASTAppendable result) {
    final int position = count - level;
    level--;
    for (int i = 1; i < nestedListsOfValues.size(); i++) {
      IExpr arg = nestedListsOfValues.get(i);
      positions.set(position, F.ZZ(i));
      if (level == 0) {
        if (arg.isList()) {
          return false;
        }
        if (!arg.equals(defaultValue)) {
          result.append(F.Rule(positions.copy(), arg));
        }
      } else {
        if (!arg.isList()
            || !arrayRulesRecursive((IAST) arg, count, level, positions, defaultValue, result)) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Add values to the <code>trie</code> according to the pattern matching rule <code>
   * ruleLHSPositionsList -> ruleRHS</code>. Returns <code>true</code> if <code>ruleLHSPositionsList
   * </code> is a list with correct length.
   *
   * @param trie the internal trie structure of the sparse array
   * @param ruleLHSPositionsList
   * @param ruleRHS
   * @param dimension the dimension of the sparse array
   * @param defaultValue <code>defaultValue[0]</code> may be set by this method, if not present.
   * @param arrayRulesList parameter for error message handling
   * @param engine
   * @return
   */
  private static boolean checkPatternPositions(final Trie<int[], IExpr> trie,
      IAST ruleLHSPositionsList, IExpr ruleRHS, int[] dimension, IExpr[] defaultValue,
      IAST arrayRulesList, EvalEngine engine) {
    final int depth = dimension.length;
    if (ruleLHSPositionsList.forAll(x -> x.isBlank())) {
      if (defaultValue[0].isNIL()) {
        defaultValue[0] = ruleRHS;
        return true;
      } else if (!defaultValue[0].equals(ruleRHS)) {
        // The left hand side of `2` in `1` doesn't match an int-array of depth `3`.
        Errors.printMessage(S.SparseArray, "posr",
            F.list(arrayRulesList, ruleLHSPositionsList, F.ZZ(depth)), engine);
        return false;
      }
    } else {
      if (ruleLHSPositionsList.argSize() == depth) {
        // pattern matching
        if (!patternPositionsList(trie, ruleLHSPositionsList, ruleRHS, dimension, arrayRulesList,
            engine)) {
          return false;
        }
      } else {
        // The left hand side of `2` in `1` doesn't match an int-array of depth `3`.
        Errors.printMessage(S.SparseArray, "posr",
            F.list(arrayRulesList, ruleLHSPositionsList, F.ZZ(depth)), engine);
        return false;
      }
    }
    return true;
  }

  private static int[] checkPositions(IAST ast, IExpr arg, EvalEngine engine) {
    if (arg.isNonEmptyList()) {
      IAST list = (IAST) arg;
      int[] result = new int[list.argSize()];
      try {
        IExpr expr;
        for (int i = 1; i < list.size(); i++) {
          expr = list.get(i);
          int intValue = expr.toIntDefault();
          if (F.isNotPresent(intValue)) {
            return null;
          }
          if (intValue <= 0) {
            return null;
          }
          result[i - 1] = intValue;
        }
        return result;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.SparseArray, rex, engine);
      }
    }
    return null;
  }

  /**
   * Creates a sparse array Trie by processing a list of rules.
   *
   * @param arrayRulesList the AST list of rules (e.g., {{1, 1} -> 1, {2, 2} -> 2})
   * @param trie the Trie structure to populate
   * @param dimension the initial dimension array, or null if it needs to be inferred
   * @param defaultDimension a fallback scalar dimension if `dimension` is null (e.g., 5 for a 5x5
   *        matrix)
   * @param defaultValue an array of size 1 containing the default value, updated if a Blank pattern
   *        is found
   * @param engine the EvalEngine for evaluation and messaging
   * @return the determined dimension array, or null if initialization failed.
   */
  private static int[] createTrie(IAST arrayRulesList, final Trie<int[], IExpr> trie,
      int[] dimension, int defaultDimension, IExpr[] defaultValue, EvalEngine engine) {
    boolean determineDimension = defaultDimension < 0 || dimension == null;
    // dimensions given by the caller bound Band blocks; inferred ones grow with them
    final boolean fixedDimension = dimension != null;

    if (!arrayRulesList.isNonEmptyList()) {
      return dimension;
    }

    int depth = 1;
    if (dimension != null) {
      depth = dimension.length;
    }

    IAST rule1 = (IAST) arrayRulesList.arg1();
    IExpr lhs1 = rule1.arg1();

    // 1. Initialize dimensions if they are missing
    if (dimension == null) {
      if (lhs1.isList()) {
        depth = ((IAST) lhs1).argSize();
        dimension = new int[depth];
      } else if (lhs1.isAST(S.Band, 1, 4)) {
        if (((IAST) lhs1).arg1().isList()) {
          depth = ((IAST) ((IAST) lhs1).arg1()).argSize();
          dimension = new int[depth];
        } else {
          return null;
        }
      } else if (lhs1.toIntDefault() > 0) {
        depth = 1;
        dimension = new int[depth];
      } else if (defaultDimension > 0) {
        // a position pattern and a scalar dimension n: a vector of length n
        depth = 1;
        dimension = new int[depth];
      }
      if (dimension != null && defaultDimension > 0) {
        // a scalar dimension n for positions of rank r means the dimensions {n, ..., n}, also if
        // the rules contain only position patterns
        Arrays.fill(dimension, defaultDimension);
      }
    } else {
      // Validate provided dimensions against the first rule
      if (lhs1.isList() && dimension.length != ((IAST) lhs1).argSize()) {
        Errors.printMessage(S.SparseArray, "dimss", F.list(F.ZZ(dimension.length), rule1), engine);
        return null;
      } else if (lhs1.toIntDefault() > 0 && dimension.length != 1) {
        Errors.printMessage(S.SparseArray, "dimss", F.list(F.ZZ(dimension.length), rule1), engine);
        return null;
      }
    }

    if (!fixedDimension && defaultDimension <= 0 && dimension != null) {
      // the dimensions are those of all the explicit positions, also for a pattern rule before
      // the position which widens them
      for (int j = 1; j < arrayRulesList.size(); j++) {
        IExpr rule = arrayRulesList.get(j);
        if (!rule.isRuleAST()) {
          continue;
        }
        IExpr lhs = rule.first();
        if (lhs.isList() && lhs.argSize() == depth
            && ((IAST) lhs).forAll(p -> p.isInteger() && p.toIntDefault() > 0)) {
          for (int i = 0; i < depth; i++) {
            dimension[i] = Math.max(dimension[i], lhs.getAt(i + 1).toIntDefault());
          }
        } else if (depth == 1 && lhs.isInteger() && lhs.toIntDefault() > 0) {
          dimension[0] = Math.max(dimension[0], lhs.toIntDefault());
        }
      }
    }

    // 2. Process the first rule
    if (!processSingleRule(rule1, trie, dimension, depth, determineDimension, fixedDimension,
        defaultDimension, defaultValue, arrayRulesList, true, engine)) {
      return null;
    }

    // 3. Process the remaining rules
    for (int j = 2; j < arrayRulesList.size(); j++) {
      IExpr arg = arrayRulesList.get(j);
      if (arg.isRuleAST()) {
        if (!processSingleRule((IAST) arg, trie, dimension, depth, determineDimension,
            fixedDimension, defaultDimension, defaultValue, arrayRulesList, false, engine)) {
          return null;
        }
      }
    }
    return dimension;
  }

  /**
   * A position with negative entries, which count from the end of their dimension: in an array
   * of the dimensions <code>{3, 3}</code> the position <code>{-1, 1}</code> is <code>{3, 1}</code>.
   *
   * @return <code>position</code> itself if it has no negative entry, or one which does not fit
   */
  private static IExpr positionFromEnd(IExpr position, int[] dimension) {
    if (dimension == null) {
      return position;
    }
    if (position.isInteger() && position.isNegative() && dimension.length >= 1) {
      int n = position.toIntDefault();
      return F.isPresent(n) && dimension[0] + 1 + n >= 1 ? F.ZZ(dimension[0] + 1 + n) : position;
    }
    if (!position.isList() || position.argSize() != dimension.length
        || !((IAST) position).exists(x -> x.isInteger() && x.isNegative())) {
      return position;
    }
    IAST list = (IAST) position;
    IASTAppendable result = F.ListAlloc(list.argSize());
    for (int i = 1; i <= list.argSize(); i++) {
      IExpr entry = list.get(i);
      if (entry.isInteger() && entry.isNegative()) {
        int n = entry.toIntDefault();
        if (!F.isPresent(n) || dimension[i - 1] + 1 + n < 1) {
          return position;
        }
        entry = F.ZZ(dimension[i - 1] + 1 + n);
      }
      result.append(entry);
    }
    return result;
  }

  /**
   * Process a single rule from the sparse array rules list.
   *
   * @param rule the rule AST (LHS -> RHS)
   * @param trie the internal trie structure
   * @param dimension the dimension array of the sparse array
   * @param depth the expected depth of the positions
   * @param determineDimension flag to update dimensions dynamically based on positions
   * @param fixedDimension <code>true</code> if the dimensions were given explicitly
   * @param defaultDimension the default scalar dimension
   * @param defaultValue array holding the default value (modified if a Blank pattern matches)
   * @param arrayRulesList the complete rules list for error reporting
   * @param isFirstRule flag indicating if this is the first rule
   * @param engine the evaluation engine
   * @return <code>true</code> if the rule was processed successfully, false otherwise
   */
  private static boolean processSingleRule(IAST rule, Trie<int[], IExpr> trie, int[] dimension,
      int depth, boolean determineDimension, boolean fixedDimension, int defaultDimension,
      IExpr[] defaultValue, IAST arrayRulesList, boolean isFirstRule, EvalEngine engine) {
    IExpr lhs = fixedDimension ? positionFromEnd(rule.arg1(), dimension) : rule.arg1();
    IExpr rhs = rule.arg2();

    if (lhs.isList()) {
      IAST positionList = (IAST) lhs;
      int[] positions = checkPositions(arrayRulesList, positionList, engine);

      if (positions == null) {
        return checkPatternPositions(trie, positionList, rhs, dimension, defaultValue,
            arrayRulesList, engine);
      }

      if (!isFirstRule && positions.length != depth) {
        Errors.printMessage(S.SparseArray, "posr", F.list(arrayRulesList, lhs, F.ZZ(depth)),
            engine);
        return false;
      }

      updateDimensionsAndInsert(trie, positions, rhs, dimension, depth, determineDimension,
          defaultDimension, isFirstRule);
      return true;

    } else if (lhs.isAST(S.Band, 1, 4)) {
      return processBandRule(trie, (IAST) lhs, rhs, dimension, determineDimension, fixedDimension,
          isFirstRule);
    } else {
      int n = lhs.toIntDefault();
      if (n > 0) {
        int[] positions = new int[] {n};
        updateDimensionsAndInsert(trie, positions, rhs, dimension, depth, determineDimension,
            defaultDimension, isFirstRule);
        return true;
      }

      if (lhs.isBlank()) {
        if (defaultValue[0].isNIL()) {
          defaultValue[0] = rhs;
        } else if (!defaultValue[0].equals(rhs)) {
          Errors.printMessage(S.SparseArray, "posr", F.list(arrayRulesList, lhs, F.ZZ(depth)),
              engine);
          return false;
        }
        return true;
      }

      return patternPositionsList(trie, lhs, rhs, dimension, arrayRulesList, engine);
    }
  }

  /**
   * Helper method to handle dimension updates and insert the value into the trie.
   *
   * @param trie the Trie to populate
   * @param positions the integer positions for the entry
   * @param rhs the value to insert
   * @param dimension the dimension array to optionally update
   * @param depth the length of the dimensions array
   * @param determineDimension <code>true</code> if dimensions can be dynamically expanded
   * @param defaultDimension a scalar to set dimensions to (if it is the first rule and > 0)
   * @param isFirstRule <code>true</code> if this is the first rule being evaluated
   */
  private static void updateDimensionsAndInsert(Trie<int[], IExpr> trie, int[] positions, IExpr rhs,
      int[] dimension, int depth, boolean determineDimension, int defaultDimension,
      boolean isFirstRule) {
    if (isFirstRule && defaultDimension > 0 && dimension != null) {
      for (int i = 0; i < depth; i++) {
        dimension[i] = defaultDimension;
      }
    } else if (determineDimension && dimension != null) {
      for (int i = 0; i < depth; i++) {
        if (positions[i] > dimension[i]) {
          dimension[i] = positions[i];
        }
      }
    }

    if (isFirstRule) {
      trie.put(positions, rhs);
    } else {
      trie.putIfAbsent(positions, rhs);
    }
  }

  /**
   * Determine the sparse array depth from the first entry, which isn't a <code>List(...)</code>.
   *
   * @param list
   * @param count
   * @return
   */
  private static int depth(IAST list, int count) {
    if (list.size() > 1) {
      if (list.arg1().isList()) {
        return depth((IAST) list.arg1(), ++count);
      }
      return count;
    }
    return -1;
  }

  private static void incrementKey(int[] key, int[] bounds) {
    for (int i = key.length - 1; i >= 0; i--) {
      if (key[i] < bounds[i]) {
        key[i]++;
        break;
      } else {
        key[i] = 1;
      }
    }
  }

  private static boolean isWithinBounds(int[] key, int[] bounds) {
    for (int i = 0; i < key.length; i++) {
      if (key[i] > bounds[i])
        return false;
    }
    return true;
  }

  /**
   * Report a rule whose position lies outside the given dimensions, or has another rank, with the
   * message <code>posd</code>: <code>SparseArray({{3, 1} -> 1}, {2, 2})</code> is no array. A
   * position may count from the end with negative entries, a pattern position is checked in its
   * integer entries.
   *
   * @param arrayRulesList the rules
   * @param dimension the given dimensions, or <code>null</code>
   * @param defaultDimension the scalar dimension <code>n</code> for <code>{n, n, ...}</code> of
   *        the rank of the first position, if it is positive
   * @return <code>true</code> if a rule was reported
   */
  public static boolean reportMisplacedRule(IAST arrayRulesList, int[] dimension,
      int defaultDimension, EvalEngine engine) {
    if (!arrayRulesList.isNonEmptyList()) {
      return false;
    }
    if (dimension == null) {
      if (defaultDimension <= 0 || !arrayRulesList.arg1().isRuleAST()) {
        return false;
      }
      final IExpr lhs1 = arrayRulesList.arg1().first();
      final int depth = lhs1.isList() ? lhs1.argSize() : lhs1.isInteger() ? 1 : 0;
      if (depth == 0 || (lhs1.isList() && !((IAST) lhs1).forAll(x -> !x.isList()))) {
        return false;
      }
      dimension = new int[depth];
      Arrays.fill(dimension, defaultDimension);
    }
    final int depth = dimension.length;
    for (IExpr rule : arrayRulesList) {
      if (!rule.isRuleAST()) {
        continue;
      }
      final IExpr lhs = rule.first();
      final IAST position;
      if (lhs.isInteger()) {
        position = F.list(lhs);
      } else if (lhs.isList() && lhs.argSize() > 0 && ((IAST) lhs).forAll(x -> !x.isList())) {
        position = (IAST) lhs;
      } else {
        continue;
      }
      boolean misplaced = position.argSize() != depth
          && position.forAll(x -> x.isInteger());
      for (int i = 1; !misplaced && i <= position.argSize() && position.argSize() == depth; i++) {
        final IExpr entry = position.get(i);
        if (entry.isInteger()) {
          final int p = entry.toIntDefault();
          misplaced = p == 0 || !F.isPresent(p) || p > dimension[i - 1] || p < -dimension[i - 1];
        }
      }
      if (misplaced) {
        // The left-hand side of `1` in `2` is not a position or a pattern that will match the
        // position of an element in an array with dimensions `3`.
        final IASTAppendable dimensions = F.ListAlloc(depth);
        for (int d : dimension) {
          dimensions.append(F.ZZ(d));
        }
        Errors.printMessage(S.SparseArray, "posd", F.list(rule, arrayRulesList, dimensions),
            engine);
        return true;
      }
    }
    return false;
  }

  /**
   * Create a sparse array from the array rules list.
   *
   * @param arrayRulesList
   * @param dimension
   * @param defaultDimension
   * @param defaultValue default value for positions not specified in arrayRulesList. If <code>F.NIL
   *     </code> determine from '_' (Blank) rule.
   * @return <code>null</code> if a new <code>SparseArrayExpr</code> cannot be created.
   */
  public static SparseArrayExpr newArrayRules(IAST arrayRulesList, int[] dimension,
      int defaultDimension, IExpr defaultValue) {
    arrayRulesList = expandPositionListRules(arrayRulesList);
    IExpr[] defValue = new IExpr[] {defaultValue};
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    int[] determinedDimension =
        createTrie(arrayRulesList, trie, dimension, defaultDimension, defValue, EvalEngine.get());
    if (determinedDimension == null) {
      determinedDimension = dimension;
    }
    if (determinedDimension != null) {
      defaultValue = defValue[0].orElse(F.C0);
      removeValue(trie, defaultValue);
      return new SparseArrayExpr(trie, determinedDimension, defaultValue, false);
    }
    return null;
  }

  /**
   * The rule <code>{p1, p2, ...} -> {v1, v2, ...}</code> - a list of positions and the list of
   * their values - as the single rules <code>p1 -> v1, p2 -> v2, ...</code>, and
   * <code>{p1, p2, ...} -> v</code> as <code>p1 -> v, p2 -> v, ...</code>. Read as one position of
   * the wrong depth, the array silently came out empty.
   */
  private static IAST expandPositionListRules(IAST arrayRulesList) {
    IASTAppendable expanded = null;
    for (int i = 1; i < arrayRulesList.size(); i++) {
      IExpr rule = arrayRulesList.get(i);
      boolean positionList = rule.isRuleAST() && rule.first().isList()
          && rule.first().argSize() > 0
          && ((IAST) rule.first()).forAll(p -> p.isList() && ((IAST) p).forAll(IExpr::isInteger));
      boolean valueList = positionList && rule.second().isList()
          && rule.first().argSize() == rule.second().argSize();
      if (rule.isRuleAST() && rule.first().isList() && rule.first().argSize() > 0
          && ((IAST) rule.first()).forAll(IExpr::isInteger) && rule.second().isList()
          && rule.first().argSize() == rule.second().argSize()) {
        // {i1, i2, ...} -> {v1, v2, ...}: the positions of a vector
        positionList = true;
        valueList = true;
      }
      if (rule.isRuleAST() && rule.first().isEmptyList()) {
        // an empty list of positions: no entry, the array keeps its default value
        if (expanded == null) {
          expanded = F.ListAlloc(arrayRulesList.argSize());
          expanded.appendArgs(arrayRulesList, i);
        }
      } else if (positionList && (valueList || !rule.second().isList())) {
        if (expanded == null) {
          expanded = F.ListAlloc(arrayRulesList.argSize() + rule.first().argSize());
          expanded.appendArgs(arrayRulesList, i);
        }
        IAST positions = (IAST) rule.first();
        for (int k = 1; k < positions.size(); k++) {
          expanded.append(
              F.Rule(positions.get(k), valueList ? rule.second().getAt(k) : rule.second()));
        }
      } else if (expanded != null) {
        expanded.append(rule);
      }
    }
    return expanded == null ? arrayRulesList : expanded;
  }

  /**
   * <code>ast</code> with lists in place of the sparse arrays among its arguments, for functions
   * which look at the elements one by one.
   *
   * @return {@link F#NIL} if no argument is a sparse array
   */
  public static @AllowNIL IAST withDenseArguments(IAST ast) {
    return ast.exists(IExpr::isSparseArray)
        ? ast.map(x -> x.isSparseArray() ? x.normal(false) : x, 1)
        : F.NIL;
  }

  /**
   * Create a sparse array from the dense list representation (for example dense vectors and
   * matrices)
   *
   * @param denseList
   * @param defaultValue default value for positions not specified in the dense list representation.
   * @return <code>null</code> if a new <code>SparseArrayExpr</code> cannot be created.
   */
  public static SparseArrayExpr newDenseList(IAST denseList, IExpr defaultValue) {
    IntList dims = LinearAlgebraUtil.dimensions(denseList);
    int dimsSize = dims.size();
    if (dimsSize > 0) {
      defaultValue = defaultValue.orElse(F.C0);
      final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
      if (SparseArrayExpr.depth(denseList, 1) == dimsSize
          && putDenseList(trie, denseList, new int[dimsSize], 0, defaultValue)) {
        return new SparseArrayExpr(trie, dims.toIntArray(), defaultValue, false);
      }
    }
    return null;
  }

  /**
   * Store the elements of nested lists which differ from the default value.
   *
   * @param position the position of <code>list</code> in the first <code>level</code> elements
   * @return <code>false</code> if the lists aren't an array of the depth
   *         <code>position.length</code>
   */
  private static boolean putDenseList(Trie<int[], IExpr> trie, IAST list, int[] position,
      int level, IExpr defaultValue) {
    final boolean elements = level == position.length - 1;
    for (int i = 1; i < list.size(); i++) {
      final IExpr arg = list.get(i);
      if (arg.isList() == elements) {
        return false;
      }
      position[level] = i;
      if (!elements) {
        if (!putDenseList(trie, (IAST) arg, position, level + 1, defaultValue)) {
          return false;
        }
      } else if (!arg.equals(defaultValue)) {
        trie.put(position.clone(), arg);
      }
    }
    return true;
  }

  /**
   * Create a sparse array from the compressed sparse row (CSR) storage format (input form): <code>
   * SparseArray(Automatic, dimension, defaultValue, {1,{rowPointers, columnIndiceMatrix}, nonZeroValues})
   * </code>. See: <a href="http://netlib.org/utk/papers/templates/node91.html">Netlib - Compressed
   * Row Storage (CRS)</a>
   *
   * @param dimension the dimension of the sparse array
   * @param defaultValue default value for positions not specified in input form.
   * @param rowPointers
   * @param columnIndiceMatrix
   * @param nonZeroValues
   * @return <code>null</code> if a new <code>SparseArrayExpr</code> cannot be created.
   */
  public static SparseArrayExpr newInputForm(int[] dimension, IExpr defaultValue, int[] rowPointers,
      IAST columnIndiceMatrix, IExpr nonZeroValues) {
    int first = 0;
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    final int depth = dimension.length;
    int k = 0;
    for (int i = 1; i < columnIndiceMatrix.size(); i++) {
      IAST row = (IAST) columnIndiceMatrix.get(i);
      int[] key = new int[depth];
      if (depth == 1) {
        for (int j = 1; j < row.size(); j++) {
          int p = row.get(j).toIntDefault();
          if (p < 1) {
            return null;
          }
          key[0] = p;
        }
      } else {
        while (rowPointers[k] < i) {
          k++;
          first++;
        }
        key[0] = first;
        for (int j = 1; j < row.size(); j++) {
          int p = row.get(j).toIntDefault();
          if (p < 1) {
            return null;
          }
          key[j] = p;
        }
      }
      if (nonZeroValues.isList()) {
        trie.put(key, nonZeroValues.get(i));
      } else {
        trie.put(key, nonZeroValues);
      }
    }
    return new SparseArrayExpr(trie, dimension, defaultValue, false);
  }

  /**
   * Whether a position pattern of a vector is written for the position as a list:
   * <code>{i_}</code>, <code>{2}|{4}</code>, <code>x_List</code> or one of these with a condition,
   * a test or a name. Any other pattern is written for the index itself, like
   * <code>i_?EvenQ</code>.
   */
  private static boolean isListPositionPattern(IExpr lhs) {
    if (lhs.isList()) {
      return true;
    }
    if (lhs instanceof IPatternObject) {
      return ((IPatternObject) lhs).getHeadTest() == S.List;
    }
    if (lhs.isAST(S.Condition, 3) || lhs.isAST(S.PatternTest, 3)
        || lhs.isAST(S.HoldPattern, 2)) {
      return isListPositionPattern(lhs.first());
    }
    if (lhs.isAST(S.Pattern, 3)) {
      return isListPositionPattern(lhs.second());
    }
    if (lhs.isAST(S.Alternatives) || lhs.isAST(S.Except)) {
      return ((IAST) lhs).exists(x -> isListPositionPattern(x));
    }
    return false;
  }

  /**
   * Fill the sparse array by evaluating the rules left-hand-side as a pattern-matching expression.
   *
   * @param trie the internal trie structure of the sparse array
   * @param ruleLHS
   * @param ruleRHS
   * @param dimension the dimension of the sparse array
   * @param arrayRulesList parameter for error message handling
   * @param engine
   * @return
   */
  private static boolean patternPositionsList(final Trie<int[], IExpr> trie, IExpr ruleLHS,
      IExpr ruleRHS, int[] dimension, IAST arrayRulesList, EvalEngine engine) {
    if (dimension == null) {
      return false;
    }
    final int depth = dimension.length;
    PatternMatcherAndEvaluator matcher = new PatternMatcherAndEvaluator(ruleLHS, ruleRHS);
    if (matcher.isRuleWithoutPatterns()) {
      // The left hand side of `2` in `1` doesn't match an int-array of depth `3`.
      Errors.printMessage(S.SparseArray, "posr", F.list(arrayRulesList, ruleLHS, F.ZZ(depth)),
          EvalEngine.get());
      return false;
    }
    IASTMutable positionList = F.constantArray(F.C1, depth);
    int[] positionsKey = new int[depth];

    IPatternMap patternMap = matcher.getPatternMap();
    IExpr[] patternValuesArray = patternMap.copyPattern();

    // a position of a vector may be written as the index itself: i_?EvenQ matches 2, not {2}
    final boolean scalarIndex = depth == 1 && !isListPositionPattern(ruleLHS);
    patternPositionsRecursive(trie, dimension, engine, matcher, positionList, 0, positionsKey,
        patternMap, patternValuesArray, scalarIndex);

    return true;
  }

  private static void patternPositionsRecursive(final Trie<int[], IExpr> trie, int[] dimension,
      EvalEngine engine, PatternMatcherAndEvaluator matcher, IASTMutable positionList, int pointer,
      int[] positionsKey, IPatternMap patternMap, IExpr[] patternValuesArray,
      boolean scalarIndex) {
    if (pointer == dimension.length) {
      engine.checkTimeLimit();
      try {
        IExpr result =
            matcher.eval(scalarIndex ? positionList.arg1() : positionList.copy(), engine);
        if (result.isPresent()) {
          trie.putIfAbsent(positionsKey.clone(), result);
        }
      } finally {
        patternMap.resetPattern(patternValuesArray);
      }
    } else {
      for (int i = 1; i <= dimension[pointer]; i++) {
        positionsKey[pointer] = i;
        positionList.set(pointer + 1, F.ZZ(i));
        patternPositionsRecursive(trie, dimension, engine, matcher, positionList, pointer + 1,
            positionsKey, patternMap, patternValuesArray, scalarIndex);
      }
    }
  }

  private static void removeValue(final Trie<int[], IExpr> trie, IExpr value) {
    java.util.List<int[]> keys = new java.util.ArrayList<int[]>();
    for (TrieNode<int[], IExpr> entry : trie.nodeSet()) {
      if (value.equals(entry.getValue())) {
        keys.add(entry.getKey());
      }
    }
    keys.forEach(trie::remove);
  }

  /**
   * The maximum number of elements this sparse array could contain.
   *
   * @param dimension assumes dimension contains at least one element.
   * @return total size as a 64-bit long to prevent integer overflow
   */
  private static long totalSize(int[] dimension) {
    long total = 1;
    for (int i = 0; i < dimension.length; i++) {
      total *= dimension[i];
    }
    return total;
  }

  /**
   * Internal marker for a dimension which isn't restricted to a single position, when a part of
   * this array is extracted. Positions are 1-based, so it can't collide with a real position.
   */
  private static final int ALL_POSITIONS = -1;

  /** Flags for controlling evaluation and left-hand-side pattern-matching expressions */
  protected int fEvalFlags = 0;

  /** The dimension of the sparse array. */
  private int[] fDimension;

  /** The default value for the positions with no entry in the map. Usually <code>0</code>. */
  private IExpr fDefaultValue;

  /** Constructor for serialization. */
  public SparseArrayExpr() {
    super(S.SparseArray, null);
  }

  /**
   * Copy constructor. If a deep copy is required, the <code>trie</code> elements will be copied
   * into a new {@link Trie} and new allocated <code>dimension</code> array.
   *
   * <p>
   * See <a href="https://en.wikipedia.org/wiki/Trie">Wikipedia - Trie</a>.
   *
   * @param trie map positions of a sparse array to a value
   * @param dimension the dimensions of the positions
   * @param defaultValue default value for positions not specified in the trie
   * @param deepCopy if <code>true</code> create a deep copy.
   */
  public SparseArrayExpr(final Trie<int[], IExpr> trie, int[] dimension, IExpr defaultValue,
      boolean deepCopy) {
    super(S.SparseArray, trie);
    if (deepCopy) {
      this.fData = Config.TRIE_INT2EXPR_BUILDER.build();
      for (TrieNode<int[], IExpr> entry : trie.nodeSet()) {
        int[] key = entry.getKey();
        int[] newKey = new int[key.length];
        System.arraycopy(key, 0, newKey, 0, key.length);
        this.fData.put(newKey, entry.getValue());
      }
      this.fDimension = new int[dimension.length];
      System.arraycopy(dimension, 0, this.fDimension, 0, dimension.length);
    } else {
      this.fDimension = dimension;
    }
    // this.addFlag(Flag.SEQUENCE_FLATTENED);
    this.fDefaultValue = defaultValue;
  }

  /** {@inheritDoc} */
  @Override
  public final ISparseArray addFlag(EvalFlags.Flag flag) {
    fEvalFlags = (fEvalFlags & ~flag.clears()) | flag.mask();
    return this;
  }

  /** {@inheritDoc} */
  @Override
  public final IExpr addFlags(EvalFlags.Flag first, EvalFlags.Flag second) {
    addFlag(first);
    return addFlag(second);
  }

  /** {@inheritDoc} */
  @Override
  public final IExpr addFlags(EvalFlags.Group group) {
    fEvalFlags |= group.mask();
    return this;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean hasAnyFlag(EvalFlags.Group group) {
    return (fEvalFlags & group.mask()) != 0;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean hasAllFlags(EvalFlags.Group group) {
    return (fEvalFlags & group.mask()) == group.mask();
  }

  /** {@inheritDoc} */
  @Override
  public final boolean hasNoFlag(EvalFlags.Group group) {
    return (fEvalFlags & group.mask()) == 0;
  }

  @Override
  public IAST arrayRules() {
    return arrayRules(fDefaultValue);
  }

  /** Convert this sparse array to array rules list format. */
  @Override
  public IAST arrayRules(IExpr defaultValue) {
    // a stored entry is listed also when it has the default value of the array: the sum of two
    // sparse arrays keeps the positions of both, where the values may have cancelled
    final boolean ownDefault = defaultValue.equals(fDefaultValue);
    if (!ownDefault) {
      // the positions which aren't stored differ from the background of the rules
      return arrayRulesOfAllPositions(defaultValue);
    }
    IASTAppendable result = F.ListAlloc(fData.size() + 1);

    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      int[] key = entry.getKey();
      IExpr value = entry.getValue();
      result.append(F.Rule(F.ast(S.List, key), value));
    }
    result.append(F.Rule(F.constantArray(F.$b(), fDimension.length), defaultValue));
    return result;
  }

  /** The rules of the positions with another value than <code>background</code>. */
  private IAST arrayRulesOfAllPositions(IExpr background) {
    long size = 1L;
    for (int d : fDimension) {
      size *= d;
      if (size > Config.MAX_AST_SIZE) {
        org.matheclipse.core.eval.exception.ASTElementLimitExceeded.throwIt(size);
      }
    }
    final IASTAppendable result = F.ListAlloc((int) size + 1);
    final int[] position = new int[fDimension.length];
    Arrays.fill(position, 1);
    for (long n = 0; n < size; n++) {
      final IExpr stored = fData.get(position);
      final IExpr value = stored == null ? fDefaultValue : stored;
      if (!value.equals(background)) {
        result.append(F.Rule(F.ast(S.List, position.clone()), value));
      }
      incrementKey(position, fDimension);
    }
    result.append(F.Rule(F.constantArray(F.$b(), fDimension.length), background));
    return result;
  }

  @Override
  public SparseArrayExpr copy() {
    return new SparseArrayExpr(fData, fDimension, fDefaultValue, true);
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof SparseArrayExpr) {
      SparseArrayExpr s = (SparseArrayExpr) obj;
      if (Arrays.equals(fDimension, s.fDimension) && fDefaultValue.equals(s.fDefaultValue)) {
        // equal values at every position: a position stored with the default value in one array
        // (a sum where the values cancelled) and not stored in the other is the same
        Trie<int[], IExpr> trie = s.fData;
        for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
          IExpr sValue = trie.get(entry.getKey());
          if (!entry.getValue().equals(sValue != null ? sValue : fDefaultValue)) {
            return false;
          }
        }
        for (TrieNode<int[], IExpr> entry : trie.nodeSet()) {
          if (fData.get(entry.getKey()) == null && !entry.getValue().equals(fDefaultValue)) {
            return false;
          }
        }
        return true;
      }
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr evaluate(EvalEngine engine) {
    // if (hasNoFlag(Flag.BUILT_IN_EVALED)) {
    boolean containsNumericArg = false;
    boolean evaled = false;
    IExpr newDefaultValue = fDefaultValue;
    // in arbitrary precision an exact 0 stays exact
    IExpr temp = engine.isArbitraryMode() && fDefaultValue.isZero() ? F.NIL
        : engine.evaluateNIL(fDefaultValue);
    if (temp.isPresent()) {
      evaled = true;
      if (temp.isNumericArgument(true)) {
        containsNumericArg = true;
      }
      newDefaultValue = temp;
    } else if (fDefaultValue.isNumericArgument(true)) {
      containsNumericArg = true;
    }
    // The new trie is only allocated if the default value or an entry really changes; the unchanged
    // entries which were visited before the first change are copied into it. An array which is
    // already evaluated therefore doesn't rebuild its whole trie on every evaluation.
    Trie<int[], IExpr> trie = evaled ? copyOfData(0, newDefaultValue) : null;
    int visited = 0;
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      IExpr value = entry.getValue();
      temp = engine.evaluateNIL(value);
      IExpr newValue = temp.orElse(value);
      if (newValue.isNumericArgument(true)) {
        containsNumericArg = true;
      }
      if (trie == null && temp.isPresent()) {
        evaled = true;
        trie = copyOfData(visited, newDefaultValue);
      }
      if (trie != null && !newValue.equals(newDefaultValue)) {
        trie.put(entry.getKey(), newValue);
      }
      visited++;
    }
    if (evaled) {
      SparseArrayExpr result = new SparseArrayExpr(trie, fDimension, newDefaultValue, false);
      if (containsNumericArg) {
        result.addFlag(Flag.CONTAINS_NUMERIC_ARG);
        // result.addFlags(Flag.BUILT_IN_EVALED, Flag.CONTAINS_NUMERIC_ARG);
        // } else {
        // result.addFlag(Flag.BUILT_IN_EVALED);
      }
      return result;
    }
    if (containsNumericArg) {
      addFlag(Flag.CONTAINS_NUMERIC_ARG);
      // addFlags(Flag.BUILT_IN_EVALED, Flag.CONTAINS_NUMERIC_ARG);
      // } else {
      // addFlag(Flag.BUILT_IN_EVALED);
    }
    // }
    return F.NIL;
  }

  /**
   * A new {@link Trie} with the first <code>count</code> entries of {@link #fData}, without the
   * entries which are equal to <code>skipValue</code>.
   *
   * @param count the number of entries to copy in the iteration order of {@link #fData}
   * @param skipValue entries equal to this value aren't copied
   */
  private Trie<int[], IExpr> copyOfData(int count, IExpr skipValue) {
    Trie<int[], IExpr> result = Config.TRIE_INT2EXPR_BUILDER.build();
    if (count > 0) {
      int index = 0;
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        if (index++ == count) {
          break;
        }
        IExpr value = entry.getValue();
        if (!value.equals(skipValue)) {
          result.put(entry.getKey(), value);
        }
      }
    }
    return result;
  }

  @Override
  public boolean exists(Predicate<? super IExpr> predicate) {
    if (hasDefaultPositions() && predicate.test(fDefaultValue)) {
      return true;
    }
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      IExpr value = entry.getValue();
      if (predicate.test(value)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean isZeroTensor() {
    return forAll(IExpr::isZero);
  }

  /** Whether at least one position isn't stored, so that its element is the default value. */
  public boolean hasDefaultPositions() {
    return totalSize(fDimension) > fData.size();
  }

  /** {@inheritDoc} */
  @Override
  public IExpr first() {
    return get(1);
  }

  @Override
  public ISparseArray flatten() {
    if (fDimension.length <= 1) {
      return this;
    }

    long vectorDimLong = totalSize(fDimension);
    if (vectorDimLong > Integer.MAX_VALUE) {
      // Cannot be represented as a 1D SparseArrayExpr because dimensions are int[]
      throw new ArithmeticException("Flattened sparse array dimension exceeds Integer.MAX_VALUE");
    }
    int vectorDim = (int) vectorDimLong;

    // Use long for offset calculations to prevent multiplication overflow
    long[] offsets = new long[fDimension.length];
    long val = fDimension[fDimension.length - 1];

    for (int i = offsets.length - 1; i >= 0; i--) {
      offsets[i] = val;
      if (i > 0) {
        val *= fDimension[i - 1];
      }
    }

    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      int[] key = entry.getKey();
      long keyDim = key[key.length - 1];
      for (int i = 0; i < key.length - 1; i++) {
        keyDim += (key[i] - 1) * offsets[i + 1];
      }
      trie.put(new int[] {(int) keyDim}, entry.getValue());
    }

    return new SparseArrayExpr(trie, new int[] {vectorDim}, fDefaultValue, false);
  }

  /** {@inheritDoc} */
  @Override
  public boolean forAll(Predicate<? super IExpr> predicate) {
    if (hasDefaultPositions() && !predicate.test(fDefaultValue)) {
      return false;
    }
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      IExpr value = entry.getValue();
      if (!predicate.test(value)) {
        return false;
      }
    }
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public boolean forAllLeaves(Predicate<? super IExpr> predicate) {
    return forAll(predicate);
  }

  /**
   * The largest number of rows for which {@link #toCSRAST()} writes row pointers for the empty rows
   * behind the last stored element. The reader accepts an array without them.
   */
  private static final int MAX_ROW_POINTERS = 1_000_000;

  /**
   * Converts the internal Trie representation to Compressed Sparse Row (CSR) AST format.
   */
  public IASTAppendable toCSRAST() {
    IAST dimensionList = F.ast(S.List, fDimension);
    IASTAppendable result = F.ast(S.SparseArray, 6);
    result.append(S.Automatic);
    result.append(dimensionList);
    result.append(fDefaultValue);
    // create compressed sparse row (CSR) storage format (input form):
    // SparseArray(Automatic, dimension, defaultValue, {1,{rowPointers, columnIndiceMatrix},
    // nonZeroValues})
    IASTAppendable list1 = F.ListAlloc(4);
    result.append(list1);
    list1.append(F.C1);

    IASTAppendable subList = F.ListAlloc(2);
    list1.append(subList);
    IASTAppendable rowPointers = F.ListAlloc(fData.size());
    subList.append(rowPointers);
    IASTAppendable columnIndiceMatrix = F.ListAlloc(fData.size());
    subList.append(columnIndiceMatrix);
    IASTAppendable nonZeroValues = F.ListAlloc(fData.size());

    int columnIndex = 0;
    int rowCounter = 0;
    if (fDimension.length > 1) {
      // matrix, general case
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        int[] key = entry.getKey();
        int row = key[0];
        while (rowCounter < row) {
          rowPointers.append(columnIndex);
          rowCounter++;
        }
        columnIndex++;
        int[] newKey = new int[key.length - 1];
        System.arraycopy(key, 1, newKey, 0, newKey.length);
        IAST indice = F.ast(S.List, newKey);
        columnIndiceMatrix.append(indice);
        nonZeroValues.append(entry.getValue());
      }
      if (fDimension[0] < Math.min(MAX_ROW_POINTERS, Config.MAX_AST_SIZE)) {
        // the empty rows at the end have a row pointer, too
        while (rowCounter < fDimension[0]) {
          rowPointers.append(columnIndex);
          rowCounter++;
        }
      }
    } else {
      // vector case
      rowPointers.append(columnIndex);
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        int[] key = entry.getKey();
        columnIndex++;
        IAST indice = F.ast(S.List, key);
        columnIndiceMatrix.append(indice);
        nonZeroValues.append(entry.getValue());
      }
    }
    rowPointers.append(columnIndex);
    list1.append(nonZeroValues);
    return result;

  }

  @Override
  public IASTAppendable fullForm() {
    return toCSRAST();
  }

  /**
   * For the FullForm create a compressed sparse row (CSR) representation internally: <code>
   * SparseArray(Automatic, dimension, defaultValue, {1,{rowPointers, columnIndiceMatrix}, nonZeroValues})
   * </code>. See: <a href="http://netlib.org/utk/papers/templates/node91.html">Netlib - Compressed
   * Row Storage (CRS)</a>
   */
  @Override
  public String fullFormString() {
    IASTAppendable result = fullForm();
    return result.fullFormString();
  }

  @Override
  public IExpr get(int position) {
    if (position == 0) {
      return head();
    }
    if (position < 0 || position > fDimension[0]) {
      throw new IndexOutOfBoundsException("Index: " + position + ", Size: " + size());
    }

    int[] partIndex = new int[fDimension.length];
    partIndex[0] = position;
    for (int i = 1; i < partIndex.length; i++) {
      partIndex[i] = ALL_POSITIONS;
    }
    return extractPart(partIndex);
  }

  /**
   * The entries which can match <code>partIndex</code>. The leading concrete positions are used as
   * a {@link TrieMatch#PARTIAL} prefix of the internal {@link Trie}, so that for example a single
   * row of a matrix isn't searched by scanning all entries of the array. The result is a superset
   * of the matching entries, because a prefix which isn't stored in the trie falls back to the
   * subtree of its longest stored prefix.
   *
   * @param partIndex the positions to select, {@link #ALL_POSITIONS} selects all positions of that
   *        dimension
   */
  private Iterable<TrieNode<int[], IExpr>> matchCandidates(int[] partIndex) {
    int prefixLength = 0;
    while (prefixLength < partIndex.length && partIndex[prefixLength] != ALL_POSITIONS) {
      prefixLength++;
    }
    if (prefixLength == 0) {
      return fData.nodeSet();
    }
    return fData.nodeSet(Arrays.copyOf(partIndex, prefixLength), TrieMatch.PARTIAL);
  }

  /**
   * Extract the sub array which is selected by <code>partIndex</code>. The dimensions selected by
   * {@link #ALL_POSITIONS} are kept, the other dimensions are dropped.
   *
   * @param partIndex the positions to select for each dimension; must have one entry for each
   *        dimension of this array
   * @return the selected value if all positions are concrete, otherwise a sparse array of the
   *         remaining dimensions
   */
  private IExpr extractPart(int[] partIndex) {
    int selectedDimensions = 0;
    for (int i = 0; i < partIndex.length; i++) {
      if (partIndex[i] == ALL_POSITIONS) {
        selectedDimensions++;
      }
    }
    if (selectedDimensions == 0) {
      return getIndex(partIndex);
    }
    int[] newDimension = new int[selectedDimensions];
    int count = 0;
    for (int i = 0; i < partIndex.length; i++) {
      if (partIndex[i] == ALL_POSITIONS) {
        newDimension[count++] = fDimension[i];
      }
    }

    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : matchCandidates(partIndex)) {
      int[] key = entry.getKey();
      boolean matched = true;
      for (int i = 0; i < partIndex.length; i++) {
        if (partIndex[i] != ALL_POSITIONS && partIndex[i] != key[i]) {
          matched = false;
          break;
        }
      }
      if (matched) {
        int[] newKey = new int[selectedDimensions];
        int j = 0;
        for (int i = 0; i < partIndex.length; i++) {
          if (partIndex[i] == ALL_POSITIONS) {
            newKey[j++] = key[i];
          }
        }
        trie.put(newKey, entry.getValue());
      }
    }
    return new SparseArrayExpr(trie, newDimension, fDefaultValue.orElse(F.C0), false);
  }

  /**
   * The names <code>s("Properties")</code> answers. <code>"Background"</code>,
   * <code>"NonzeroPositions"</code> and <code>"NonzeroValues"</code> are older names of
   * <code>"ImplicitValue"</code>, <code>"ExplicitPositions"</code> and
   * <code>"ExplicitValues"</code>.
   */
  private static final String[] PROPERTIES = {"AdjacencyLists", "BandWidth", "ColumnIndices",
      "Density", "ExplicitLength", "ExplicitPositions", "ExplicitValues", "ImplicitValue",
      "RowPointers"};

  /**
   * <code>s("name")</code> for a property <code>name</code> of this sparse array: the positions and
   * values of the explicitly stored elements, the background value, the density and the parts of
   * the compressed sparse row form.
   */
  @Override
  public IExpr evaluateHead(IAST ast, EvalEngine engine) {
    if (!ast.isAST1() || !ast.arg1().isString()) {
      return F.NIL;
    }
    final String name = ast.arg1().toString();
    switch (name) {
      case "Background":
      case "ImplicitValue":
        return fDefaultValue;
      case "Properties":
        return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      default:
        break;
    }
    final int[][] positions = nonzeroPositions();
    switch (name) {
      case "ExplicitLength":
        return F.ZZ(positions.length);
      case "NonzeroPositions":
      case "ExplicitPositions":
        return F.mapRange(0, positions.length, i -> F.ast(S.List, positions[i]));
      case "NonzeroValues":
      case "ExplicitValues":
        return F.mapRange(0, positions.length, i -> getIndex(positions[i]));
      case "Density": {
        double size = 1.0;
        for (int d : fDimension) {
          size *= d;
        }
        return F.num(size == 0.0 ? 0.0 : positions.length / size);
      }
      case "RowPointers": {
        // the offsets of the rows into the column indices; a vector is a single row
        final int rows = fDimension.length > 1 ? fDimension[0] : 1;
        IASTAppendable rowPointers = F.ListAlloc(rows + 1);
        int k = 0;
        rowPointers.append(F.C0);
        for (int row = 1; row <= rows; row++) {
          while (k < positions.length && (fDimension.length == 1 || positions[k][0] == row)) {
            k++;
          }
          rowPointers.append(F.ZZ(k));
        }
        return rowPointers;
      }
      case "ColumnIndices":
        return F.mapRange(0, positions.length, i -> F.ast(S.List,
            fDimension.length > 1 ? Arrays.copyOfRange(positions[i], 1, positions[i].length)
                : positions[i]));
      case "BandWidth":
        if (fDimension.length == 2) {
          // the largest distance of a stored element below and above the diagonal
          int lower = 0;
          int upper = 0;
          for (int[] position : positions) {
            lower = Math.max(lower, position[0] - position[1]);
            upper = Math.max(upper, position[1] - position[0]);
          }
          return F.list(F.ZZ(lower), F.ZZ(upper));
        }
        break;
      case "AdjacencyLists":
        if (fDimension.length == 1) {
          return F.mapRange(0, positions.length, i -> F.ZZ(positions[i][0]));
        }
        if (fDimension.length == 2) {
          IASTAppendable lists = F.ListAlloc(fDimension[0]);
          int k = 0;
          for (int row = 1; row <= fDimension[0]; row++) {
            IASTAppendable columns = F.ListAlloc();
            while (k < positions.length && positions[k][0] == row) {
              columns.append(F.ZZ(positions[k++][1]));
            }
            lists.append(columns);
          }
          return lists;
        }
        break;
      default:
        break;
    }
    // There is no method `1` for `2` objects.
    return Errors.printMessage(S.SparseArray, "nomthd", F.list(ast.arg1(), S.SparseArray),
        engine);
  }

  /**
   * The product of every stored entry of <code>a</code> with every stored entry of <code>b</code>
   * as a sparse array, for arrays with the default value <code>0</code>. This is the Kronecker
   * product or the outer product, depending on the strides.
   *
   * @param dimension the dimensions of the result
   * @param strideA the distance in the row-major order of the result of two neighbouring positions
   *        for each level of <code>a</code>
   * @param strideB the same for each level of <code>b</code>
   * @return <code>null</code> if the arrays have another default value
   */
  public static SparseArrayExpr kroneckerProduct(SparseArrayExpr a, SparseArrayExpr b,
      int[] dimension, long[] strideA, long[] strideB, EvalEngine engine) {
    if (!a.fDefaultValue.isZero() || !b.fDefaultValue.isZero()) {
      return null;
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> x : a.fData.nodeSet()) {
      engine.checkTimeLimit();
      final long offset = stridedIndex(x.getKey(), strideA);
      for (TrieNode<int[], IExpr> y : b.fData.nodeSet()) {
        final IExpr value = product(x.getValue(), y.getValue(), engine);
        if (!value.isZero()) {
          trie.put(positionOf(offset + stridedIndex(y.getKey(), strideB), dimension), value);
        }
      }
    }
    return new SparseArrayExpr(trie, dimension, F.C0, false);
  }

  private static long stridedIndex(int[] key, long[] stride) {
    long index = 0;
    for (int i = 0; i < key.length; i++) {
      index += (key[i] - 1) * stride[i];
    }
    return index;
  }

  /**
   * A product of sparse arrays with the background <code>0</code>, of nested lists of the same
   * dimensions and of scalars: the zeros of a sparse array are zeros of the product, so only the
   * positions which the sparse arrays store are computed and the background stays <code>0</code>.
   *
   * @return {@link F#NIL} if the product isn't of this kind
   */
  public static @AllowNIL IExpr timesWithLists(IAST ast, EvalEngine engine) {
    int[] dimension = null;
    boolean lists = false;
    boolean sparse = false;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      final int[] d;
      if (arg instanceof SparseArrayExpr) {
        if (!((SparseArrayExpr) arg).fDefaultValue.equals(F.C0)) {
          return F.NIL;
        }
        sparse = true;
        d = ((SparseArrayExpr) arg).fDimension;
      } else if (arg.isList()) {
        lists = true;
        d = LinearAlgebraUtil.dimensions((IAST) arg).toIntArray();
        if (!isFullArray(arg, d, 0)) {
          // a ragged list has sublists where the sparse arrays have elements
          return F.NIL;
        }
      } else if (arg.isAssociation() || arg.isSparseArray()) {
        return F.NIL;
      } else if (arg.isIndeterminate() || arg.isDirectedInfinity()) {
        // the product of an infinite scalar and the background 0 isn't 0
        return F.NIL;
      } else {
        continue;
      }
      if (dimension == null) {
        dimension = d;
      } else if (!Arrays.equals(dimension, d)) {
        return F.NIL;
      }
    }
    if (!lists || !sparse) {
      return F.NIL;
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    int count = 0;
    for (int[] key : storedPositions(ast, engine)) {
      if ((++count & 1023) == 0) {
        engine.checkTimeLimit();
      }
      IASTMutable call = ast.copy();
      boolean zero = false;
      for (int j = 1; j < ast.size(); j++) {
        IExpr value = valueAt(ast.get(j), key);
        // an exact zero factor gives the background
        zero |= value.equals(F.C0);
        call.set(j, value);
      }
      IExpr product = zero ? F.C0 : engine.evaluate(call);
      if (!product.equals(F.C0)) {
        trie.put(key, product);
      }
    }
    return new SparseArrayExpr(trie, dimension.clone(), F.C0, false);
  }

  /**
   * Whether the nested list has exactly the given dimensions, with neither a list nor an array as
   * an element.
   */
  public static boolean isFullArray(IExpr arg, int[] dimension, int level) {
    if (level == dimension.length) {
      return !arg.isList() && !arg.isSparseArray();
    }
    return arg.isList() && arg.argSize() == dimension[level]
        && ((IAST) arg).forAll(x -> isFullArray(x, dimension, level + 1));
  }

  /** The positions which at least one of the sparse array arguments of <code>ast</code> stores. */
  private static Iterable<int[]> storedPositions(IAST ast, EvalEngine engine) {
    TreeSet<int[]> positions = new TreeSet<int[]>(Arrays::compare);
    int count = 0;
    for (int i = 1; i < ast.size(); i++) {
      if (ast.get(i) instanceof SparseArrayExpr) {
        for (TrieNode<int[], IExpr> entry : ((SparseArrayExpr) ast.get(i)).fData.nodeSet()) {
          if ((++count & 1023) == 0) {
            engine.checkTimeLimit();
          }
          positions.add(entry.getKey());
        }
      }
    }
    return positions;
  }

  /**
   * The element at the position <code>key</code> of a sparse array or of a nested list; a scalar is
   * the same at every position.
   */
  private static IExpr valueAt(IExpr arg, int[] key) {
    if (arg instanceof SparseArrayExpr) {
      SparseArrayExpr array = (SparseArrayExpr) arg;
      IExpr stored = array.fData.get(key);
      return stored != null ? stored : array.fDefaultValue;
    }
    if (arg.isList()) {
      for (int index : key) {
        arg = ((IAST) arg).get(index);
      }
    }
    return arg;
  }

  /**
   * A listable function of sparse arrays of the same dimensions and of scalars, element by
   * element: the function of the default values at the positions where no array stores a value,
   * and of the stored values or the defaults at the union of the stored positions, which all stay
   * stored.
   *
   * @return {@link F#NIL} if an argument is a list or the sparse arrays differ in their
   *         dimensions
   */
  public static IExpr threadSparse(IAST ast, EvalEngine engine) {
    int[] dimension = null;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg instanceof SparseArrayExpr) {
        int[] d = ((SparseArrayExpr) arg).fDimension;
        if (dimension == null) {
          dimension = d;
        } else if (!Arrays.equals(dimension, d)) {
          return F.NIL;
        }
      } else if (arg.isList() || arg.isAssociation() || arg.isSparseArray()) {
        return F.NIL;
      }
    }
    if (dimension == null) {
      return F.NIL;
    }
    // the function of the default values
    IASTMutable defaults = ast.copy();
    for (int i = 1; i < ast.size(); i++) {
      if (ast.get(i) instanceof SparseArrayExpr) {
        defaults.set(i, ((SparseArrayExpr) ast.get(i)).fDefaultValue);
      }
    }
    final IExpr defaultValue = engine.evaluate(defaults);
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    // Plus and Times of numbers without the evaluation of a call
    final boolean arithmetic = ast.isPlus() || ast.isTimes();
    int count = 0;
    for (int[] key : storedPositions(ast, engine)) {
      if ((++count & 1023) == 0) {
        engine.checkTimeLimit();
      }
      IASTMutable call = ast.copy();
      IExpr numeric = arithmetic ? (ast.isPlus() ? F.C0 : F.C1) : F.NIL;
      for (int j = 1; j < ast.size(); j++) {
        IExpr value = valueAt(ast.get(j), key);
        call.set(j, value);
        if (numeric.isPresent()) {
          numeric = value.isNumber()
              ? (ast.isPlus() ? ((INumber) numeric).plus((INumber) value)
                  : ((INumber) numeric).times((INumber) value))
              : F.NIL;
        }
      }
      // a position stored in one of the arrays stays stored, also with the default value
      trie.put(key, numeric.isPresent() ? numeric : engine.evaluate(call));
    }
    return new SparseArrayExpr(trie, dimension.clone(), defaultValue, false);
  }

  /**
   * The <code>rows x columns</code> matrix with the first elements of <code>elements</code> on the
   * diagonal <code>offset</code> and the default value <code>0</code>.
   *
   * @param elements the elements for the 1-based positions of the diagonal
   * @param length the number of the elements
   * @param offset <code>0</code> for the main diagonal, a positive number for a diagonal above it
   */
  public static SparseArrayExpr diagonalMatrix(java.util.function.IntFunction<IExpr> elements,
      int length, int offset, int rows, int columns) {
    if (rows > Config.MAX_MATRIX_DIMENSION_SIZE || columns > Config.MAX_MATRIX_DIMENSION_SIZE) {
      ASTElementLimitExceeded.throwIt(((long) rows) * ((long) columns));
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    final int row = offset < 0 ? -offset : 0;
    final int column = offset > 0 ? offset : 0;
    for (int i = 1; i <= length && (long) row + i <= rows && (long) column + i <= columns; i++) {
      final IExpr value = elements.apply(i);
      if (!value.isZero()) {
        trie.put(new int[] {row + i, column + i}, value);
      }
    }
    return new SparseArrayExpr(trie, new int[] {rows, columns}, F.C0, false);
  }

  /** A test of the 1-based position of an element in a matrix. */
  @FunctionalInterface
  public interface MatrixPosition {
    boolean test(int row, int column);
  }

  /**
   * The matrix with the elements at the positions which pass the test, and <code>0</code> at the
   * other positions.
   */
  public SparseArrayExpr selectMatrixPositions(MatrixPosition test) {
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    if (fDefaultValue.isZero()) {
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        final int[] key = entry.getKey();
        if (test.test(key[0], key[1])) {
          trie.put(key, entry.getValue());
        }
      }
      return new SparseArrayExpr(trie, fDimension.clone(), fDefaultValue, false);
    }
    ASTElementLimitExceeded.checkAllocation(new long[] {fDimension[0], fDimension[1]});
    for (int i = 1; i <= fDimension[0]; i++) {
      for (int j = 1; j <= fDimension[1]; j++) {
        if (test.test(i, j)) {
          final int[] key = {i, j};
          final IExpr value = getIndex(key);
          if (!value.isZero()) {
            trie.put(key, value);
          }
        }
      }
    }
    return new SparseArrayExpr(trie, fDimension.clone(), F.C0, false);
  }

  /**
   * Whether all elements of a matrix at the positions which pass <code>positions</code> satisfy
   * <code>predicate</code>.
   */
  public boolean forAllMatrixPositions(MatrixPosition positions, Predicate<IExpr> predicate) {
    long stored = 0;
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey();
      if (positions.test(key[0], key[1])) {
        if (!predicate.test(entry.getValue())) {
          return false;
        }
        stored++;
      }
    }
    if (!hasDefaultPositions() || predicate.test(fDefaultValue)) {
      return true;
    }
    // the default value fails the test: it must not be at one of the positions
    for (int i = 1; i <= fDimension[0]; i++) {
      for (int j = 1; j <= fDimension[1]; j++) {
        if (positions.test(i, j) && --stored < 0) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * The elements at the positions <code>(i, i + offset)</code> of an array with at least two levels:
   * a sparse vector for a matrix, an array with one level less for a deeper array.
   *
   * @param offset <code>0</code> for the main diagonal, positive for a diagonal above it
   * @return an empty list if the diagonal is outside of the array
   */
  public IExpr diagonal(int offset) {
    final long first = Math.max(1L, 1L - offset);
    final long last = Math.min(fDimension[0], (long) fDimension[1] - offset);
    if (last < first) {
      return F.CEmptyList;
    }
    final int[] dimension = Arrays.copyOfRange(fDimension, 1, fDimension.length);
    dimension[0] = (int) (last - first + 1);
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey();
      if ((long) key[1] - key[0] == offset) {
        final int[] diagonalKey = Arrays.copyOfRange(key, 1, key.length);
        diagonalKey[0] = (int) (key[0] - first + 1);
        trie.put(diagonalKey, entry.getValue());
      }
    }
    return new SparseArrayExpr(trie, dimension, fDefaultValue, false);
  }

  /**
   * Whether the elements at mirrored positions of a square matrix satisfy <code>predicate</code>.
   * An element on the diagonal is its own mirrored element.
   *
   * @param predicate gets the element at <code>(i,j)</code> and the element at <code>(j,i)</code>
   *        for <code>i &lt;= j</code>
   */
  public boolean forAllMirrored(java.util.function.BiPredicate<IExpr, IExpr> predicate) {
    long pairs = 0;
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey();
      final IExpr stored = fData.get(new int[] {key[1], key[0]});
      if (key[0] <= key[1]) {
        pairs++;
        if (!predicate.test(entry.getValue(), stored == null ? fDefaultValue : stored)) {
          return false;
        }
      } else if (stored == null) {
        pairs++;
        if (!predicate.test(fDefaultValue, entry.getValue())) {
          return false;
        }
      }
    }
    final long n = fDimension[0];
    return pairs == n * (n + 1) / 2 || predicate.test(fDefaultValue, fDefaultValue);
  }

  /**
   * The sums over the levels <code>from</code> to <code>to</code>.
   *
   * @param from the first level (1-based)
   * @param to the last level
   * @param sum the sum of the elements in a list
   * @return the sum of all elements, or a sparse array with the dimensions of the other levels
   */
  public IExpr totalLevels(int from, int to, Function<IAST, IExpr> sum) {
    final int depth = fDimension.length;
    final int[] dimension = new int[depth - (to - from + 1)];
    long count = 1;
    for (int i = 0, j = 0; i < depth; i++) {
      if (i >= from - 1 && i < to) {
        count *= fDimension[i];
      } else {
        dimension[j++] = fDimension[i];
      }
    }
    final java.util.Map<int[], IASTAppendable> terms =
        new java.util.TreeMap<int[], IASTAppendable>(Arrays::compare);
    if (dimension.length == 0) {
      terms.put(dimension, F.ListAlloc(fData.size() + 1));
    }
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey();
      final int[] rest = new int[dimension.length];
      for (int i = 0, j = 0; i < depth; i++) {
        if (i < from - 1 || i >= to) {
          rest[j++] = key[i];
        }
      }
      terms.computeIfAbsent(rest, k -> F.ListAlloc(8)).append(entry.getValue());
    }
    final EvalEngine engine = EvalEngine.get();
    final boolean zero = fDefaultValue.isExactNumber() && fDefaultValue.isZero();
    final IExpr defaultSum =
        zero ? F.C0 : engine.evaluate(F.Times(F.ZZ(count), fDefaultValue));
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (java.util.Map.Entry<int[], IASTAppendable> entry : terms.entrySet()) {
      engine.checkTimeLimit();
      final IASTAppendable list = entry.getValue();
      final long defaults = count - list.argSize();
      if (!zero && defaults > 0) {
        list.append(engine.evaluate(F.Times(F.ZZ(defaults), fDefaultValue)));
      }
      final IExpr value = sum.apply(list);
      if (dimension.length == 0) {
        return value;
      }
      if (!value.equals(defaultSum)) {
        trie.put(entry.getKey(), value);
      }
    }
    return new SparseArrayExpr(trie, dimension, defaultSum, false);
  }

  /** The largest number of elements of a dense part in a product with a sparse array. */
  private static final long MAX_DENSE_BLOCK = 10_000_000L;

  /**
   * The matrix which is composed of a matrix of blocks. A block is a matrix or an element, which
   * fills its block.
   *
   * @param blocks the rows of the blocks; dense blocks are lists of lists
   * @param rows the number of rows of each row of blocks
   * @param columns the number of columns of each column of blocks
   * @return a sparse matrix with the default value <code>0</code> or <code>null</code> if it is too
   *         large
   */
  public static SparseArrayExpr blockMatrix(IExpr[][] blocks, int[] rows, int[] columns) {
    final long rowDimension = Arrays.stream(rows).asLongStream().sum();
    final long columnDimension = Arrays.stream(columns).asLongStream().sum();
    if (rowDimension > Integer.MAX_VALUE || columnDimension > Integer.MAX_VALUE) {
      return null;
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    int rowOffset = 0;
    for (int r = 0; r < blocks.length; r++) {
      int columnOffset = 0;
      for (int c = 0; c < blocks[r].length; c++) {
        final IExpr block = blocks[r][c];
        SparseArrayExpr sparse = null;
        if (block instanceof SparseArrayExpr) {
          sparse = (SparseArrayExpr) block;
        } else if (block.isList()) {
          sparse = newDenseList((IAST) block, F.C0);
          if (sparse == null) {
            return null;
          }
        }
        if (sparse != null) {
          for (TrieNode<int[], IExpr> entry : sparse.fData.nodeSet()) {
            final int[] key = entry.getKey();
            if (!entry.getValue().equals(F.C0)) {
              trie.put(new int[] {rowOffset + key[0], columnOffset + key[1]}, entry.getValue());
            }
          }
        }
        final IExpr fill = sparse == null ? block : sparse.fDefaultValue;
        if (!fill.equals(F.C0) && (sparse == null || sparse.hasDefaultPositions())) {
          if ((long) rows[r] * columns[c] > MAX_DENSE_BLOCK) {
            return null;
          }
          for (int i = 1; i <= rows[r]; i++) {
            for (int j = 1; j <= columns[c]; j++) {
              if (sparse == null || sparse.fData.get(new int[] {i, j}) == null) {
                trie.put(new int[] {rowOffset + i, columnOffset + j}, fill);
              }
            }
          }
        }
        columnOffset += columns[c];
      }
      rowOffset += rows[r];
    }
    return new SparseArrayExpr(trie, new int[] {(int) rowDimension, (int) columnDimension}, F.C0,
        false);
  }

  /** A copy of the stored entries, which can be changed. */
  private Trie<int[], IExpr> copyOfEntries() {
    return copyOfData(Integer.MAX_VALUE, F.NIL);
  }

  /** The linear 0-based index of a position in the row-major order of the elements. */
  private long linearIndex(int[] key) {
    long index = 0;
    for (int i = 0; i < key.length; i++) {
      index = index * fDimension[i] + (key[i] - 1);
    }
    return index;
  }

  /** The position with the 0-based row-major <code>index</code> in an array. */
  private static int[] positionOf(long index, int[] dimension) {
    final int[] key = new int[dimension.length];
    for (int i = dimension.length - 1; i >= 0; i--) {
      key[i] = (int) (index % dimension[i]) + 1;
      index /= dimension[i];
    }
    return key;
  }

  /**
   * The array without the positions <code>start[l], start[l] + step[l], ...</code> (<code>count[l]
   * </code> of them) of each level <code>l</code>; the levels behind <code>start.length</code> are
   * kept. This is the opposite of {@link #takeRanges(int[], int[], int[])}.
   *
   * @param start the first position (1-based) of each selected level
   * @param step the step of each selected level (negative to count downwards)
   * @param count the number of positions of each selected level, which may be 0
   */
  public SparseArrayExpr dropRanges(int[] start, int[] step, int[] count) {
    final int[] newDimension = fDimension.clone();
    for (int l = 0; l < start.length; l++) {
      newDimension[l] -= count[l];
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    nextEntry: for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey().clone();
      for (int l = 0; l < start.length; l++) {
        if (count[l] > 0) {
          final int absStep = Math.abs(step[l]);
          final int distance =
              key[l] - (step[l] > 0 ? start[l] : start[l] - (count[l] - 1) * absStep);
          if (distance >= 0) {
            final int before = distance / absStep;
            if (distance % absStep == 0 && before < count[l]) {
              continue nextEntry;
            }
            key[l] -= Math.min(before + 1, count[l]);
          }
        }
      }
      trie.put(key, entry.getValue());
    }
    return new SparseArrayExpr(trie, newDimension, fDefaultValue, false);
  }

  /**
   * The array of the size <code>dimension</code> with the elements of this array moved by
   * <code>before[l]</code> positions at each level <code>l</code>. Elements which are moved outside
   * are dropped and the new positions get the element <code>padding</code>.
   */
  public SparseArrayExpr pad(int[] before, int[] dimension, IExpr padding) {
    final int rank = fDimension.length;
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey().clone();
      boolean inside = true;
      for (int l = 0; l < rank && inside; l++) {
        key[l] += before[l];
        inside = key[l] >= 1 && key[l] <= dimension[l];
      }
      if (inside) {
        trie.put(key, entry.getValue());
      }
    }
    if (!padding.equals(fDefaultValue)) {
      // the new elements differ from the default value, so each of them is stored
      final long[] sizes = Arrays.stream(dimension).asLongStream().toArray();
      ASTElementLimitExceeded.checkAllocation(sizes);
      final EvalEngine engine = EvalEngine.get();
      final long total = totalSize(dimension);
      final int[] key = new int[rank];
      Arrays.fill(key, 1);
      for (long i = 0; i < total; i++) {
        if ((i & 0xFFFF) == 0) {
          engine.checkTimeLimit();
        }
        for (int l = 0; l < rank; l++) {
          if (key[l] <= before[l] || key[l] > before[l] + fDimension[l]) {
            trie.put(key.clone(), padding);
            break;
          }
        }
        incrementKey(key, dimension);
      }
    }
    return new SparseArrayExpr(trie, dimension, fDefaultValue, false);
  }

  /**
   * The array with <code>value</code> as an additional last or first part.
   *
   * @param value an element for a vector, otherwise an array of the size of the other parts
   * @return <code>null</code> if the value isn't such a part
   */
  public SparseArrayExpr append(IExpr value, boolean front) {
    final int[] dimension = fDimension.clone();
    if (dimension[0] == Integer.MAX_VALUE) {
      return null;
    }
    dimension[0]++;
    final int[] before = new int[dimension.length];
    before[0] = front ? 1 : 0;
    final SparseArrayExpr result = pad(before, dimension, fDefaultValue);
    return result.setPart(new int[] {front ? 1 : dimension[0]}, value) ? result : null;
  }

  /**
   * Set the element at <code>position</code> of this new array, which isn't used elsewhere, or a
   * part of a lower rank for a position with fewer levels.
   *
   * @return <code>false</code> if <code>value</code> isn't an element or a part with the dimensions
   *         and the default value of the array
   */
  private boolean setPart(int[] position, IExpr value) {
    if (position.length == fDimension.length) {
      if (value.isList() || value.isSparseArray() || value.isSequence() || value == S.Nothing) {
        return false;
      }
      if (value.equals(fDefaultValue)) {
        fData.remove(position);
      } else {
        fData.put(position, value);
      }
      return true;
    }
    SparseArrayExpr part = null;
    if (value instanceof SparseArrayExpr) {
      part = (SparseArrayExpr) value;
    } else if (value.isList()) {
      part = newDenseList((IAST) value, fDefaultValue);
    }
    if (part == null || !part.fDefaultValue.equals(fDefaultValue) || !Arrays.equals(part.fDimension,
        Arrays.copyOfRange(fDimension, position.length, fDimension.length))) {
      return false;
    }
    final java.util.List<int[]> oldKeys = new java.util.ArrayList<>();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet(position, TrieMatch.PARTIAL)) {
      oldKeys.add(entry.getKey());
    }
    oldKeys.forEach(fData::remove);
    for (TrieNode<int[], IExpr> entry : part.fData.nodeSet()) {
      final int[] key = Arrays.copyOf(position, fDimension.length);
      System.arraycopy(entry.getKey(), 0, key, position.length, entry.getKey().length);
      fData.put(key, entry.getValue());
    }
    return true;
  }

  /**
   * The 1-based position which a list of integers selects; a negative integer counts from the end.
   *
   * @return <code>null</code> if there is no such position in this array
   */
  public int[] resolvePositions(int[] indices) {
    if (indices.length == 0 || indices.length > fDimension.length) {
      return null;
    }
    final int[] result = new int[indices.length];
    for (int i = 0; i < indices.length; i++) {
      result[i] = resolvePosition(indices[i], fDimension[i]);
      if (result[i] < 1) {
        return null;
      }
    }
    return result;
  }

  /**
   * The array with <code>values[i]</code> as the element or the part at the position
   * <code>positions[i]</code>, set in the order of the array.
   *
   * @param positions 1-based positions of this array
   * @return <code>null</code> if a value doesn't fit into an array at its position
   */
  public SparseArrayExpr replaceParts(int[][] positions, IExpr[] values) {
    final SparseArrayExpr result =
        new SparseArrayExpr(copyOfEntries(), fDimension, fDefaultValue, false);
    for (int i = 0; i < positions.length; i++) {
      if (!result.setPart(positions[i], values[i])) {
        return null;
      }
    }
    return result;
  }

  /**
   * The array with the parts at level 1 moved to other positions. The positions which no part moves
   * to get the default value.
   *
   * @param newPosition the new 1-based position for the position of a part, or 0 to drop the part
   * @param size the number of parts of the new array
   */
  public SparseArrayExpr moveParts(java.util.function.IntUnaryOperator newPosition, int size) {
    final int[] dimension = fDimension.clone();
    dimension[0] = size;
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey().clone();
      key[0] = newPosition.applyAsInt(key[0]);
      if (key[0] > 0) {
        trie.put(key, entry.getValue());
      }
    }
    return new SparseArrayExpr(trie, dimension, fDefaultValue, false);
  }

  /**
   * The array without some of its parts at level 1.
   *
   * @param positions 1-based positions in ascending order without repetitions
   */
  public SparseArrayExpr deleteParts(int[] positions) {
    return moveParts(position -> {
      final int index = Arrays.binarySearch(positions, position);
      return index >= 0 ? 0 : position + index + 1;
    }, fDimension[0] - positions.length);
  }

  /**
   * The array with <code>value</code> inserted as a new part in front of the parts at the
   * <code>positions</code> of level 1.
   *
   * @param positions 1-based positions in ascending order; the position behind the last part
   *        appends the value
   * @return <code>null</code> if the value isn't an element or a part of the size of the others
   */
  public SparseArrayExpr insertParts(IExpr value, int[] positions) {
    if ((long) fDimension[0] + positions.length > Integer.MAX_VALUE) {
      return null;
    }
    final SparseArrayExpr result = moveParts(position -> {
      int before = 0;
      while (before < positions.length && positions[before] <= position) {
        before++;
      }
      return position + before;
    }, fDimension[0] + positions.length);
    for (int i = 0; i < positions.length; i++) {
      if (!result.setPart(new int[] {positions[i] + i}, value)) {
        return null;
      }
    }
    return result;
  }

  /**
   * The elements of this vector in their order, but only the first <code>maximum</code> of the
   * elements which aren't stored. The <code>maximum</code> largest or smallest elements of the
   * vector are among them.
   */
  public IAST elementsWithFewDefaults(int maximum) {
    final IASTAppendable result = F.ListAlloc(
        fData.size() + Math.max(0, Math.min(maximum, fDimension[0] - fData.size())));
    int next = 1;
    int defaults = 0;
    for (int[] position : nonzeroPositions()) {
      for (; next < position[0] && defaults < maximum; next++, defaults++) {
        result.append(fDefaultValue);
      }
      result.append(fData.get(position));
      next = position[0] + 1;
    }
    for (; next <= fDimension[0] && defaults < maximum; next++, defaults++) {
      result.append(fDefaultValue);
    }
    return result;
  }

  /**
   * <code>function</code> of the block around every element. The block has
   * <code>2*radii[l]+1</code> elements at each level <code>l</code>; a position outside of the
   * array stands for the nearest position inside. The function is evaluated once for all blocks
   * without a stored element.
   *
   * @param radii the radius for each level of this array
   * @param function gets the block as nested lists
   * @return <code>null</code> if a value isn't an element
   */
  public SparseArrayExpr filterBlocks(int[] radii, Function<IAST, IExpr> function) {
    final int rank = fDimension.length;
    final int[] block = new int[rank];
    for (int i = 0; i < rank; i++) {
      block[i] = 2 * radii[i] + 1;
    }
    ASTElementLimitExceeded.checkAllocation(Arrays.stream(block).asLongStream().toArray());
    final long blockSize = totalSize(block);
    final EvalEngine engine = EvalEngine.get();
    // the centers of the blocks with a stored element
    final java.util.Set<int[]> centers = new java.util.TreeSet<int[]>(Arrays::compare);
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      engine.checkTimeLimit();
      final int[] key = entry.getKey();
      nextOffset: for (long b = 0; b < blockSize; b++) {
        final int[] center = positionOf(b, block);
        for (int i = 0; i < rank; i++) {
          center[i] += key[i] - radii[i] - 1;
          if (center[i] < 1 || center[i] > fDimension[i]) {
            continue nextOffset;
          }
        }
        centers.add(center);
      }
    }
    IExpr defaultValue = fDefaultValue;
    if (centers.size() < totalSize(fDimension)) {
      defaultValue = function.apply(Tensors.build(() -> fDefaultValue, block));
      if (defaultValue.isList() || defaultValue.isSparseArray()) {
        return null;
      }
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (int[] center : centers) {
      engine.checkTimeLimit();
      final int[] position = new int[rank];
      final IExpr value = function.apply(Tensors.build(index -> {
        for (int i = 0; i < rank; i++) {
          position[i] =
              Math.max(1, Math.min(fDimension[i], center[i] + index[i] - radii[i] - 1));
        }
        return getIndex(position);
      }, block));
      if (value.isList() || value.isSparseArray()) {
        return null;
      }
      if (!value.equals(defaultValue)) {
        trie.put(center, value);
      }
    }
    return new SparseArrayExpr(trie, fDimension.clone(), defaultValue, false);
  }

  /**
   * The array of the size <code>dimension</code> with the elements of this array in the same
   * row-major order.
   *
   * @param padding the element for the positions behind the last element of this array
   * @return <code>null</code> if a dimension is 0 or if the array has too many elements
   */
  public SparseArrayExpr reshape(int[] dimension, IExpr padding) {
    final long size = totalSize(fDimension);
    long newSize = 1;
    for (int d : dimension) {
      if (d == 0 || newSize > Long.MAX_VALUE / d) {
        return null;
      }
      newSize *= d;
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final long index = linearIndex(entry.getKey());
      if (index < newSize) {
        trie.put(positionOf(index, dimension), entry.getValue());
      }
    }
    if (newSize > size && !padding.equals(fDefaultValue)) {
      ASTElementLimitExceeded.checkAllocation(newSize - size);
      for (long index = size; index < newSize; index++) {
        trie.put(positionOf(index, dimension), padding);
      }
    }
    return new SparseArrayExpr(trie, dimension, fDefaultValue, false);
  }

  /**
   * The array with a level for each group of levels, whose elements are numbered by the positions
   * of the group; the last level of a group counts fastest.
   *
   * @param groups the 1-based levels of each group; each of the first levels is in one group, and
   *        the levels which aren't mentioned follow unchanged
   * @return <code>null</code> if a new level is too large
   */
  public SparseArrayExpr flattenLevels(int[][] groups) {
    int grouped = 0;
    for (int[] group : groups) {
      grouped += group.length;
    }
    final int rest = fDimension.length - grouped;
    final int[] dimension = new int[groups.length + rest];
    for (int g = 0; g < groups.length; g++) {
      long size = 1;
      for (int level : groups[g]) {
        size *= fDimension[level - 1];
        if (size > Integer.MAX_VALUE) {
          return null;
        }
      }
      dimension[g] = (int) size;
    }
    System.arraycopy(fDimension, grouped, dimension, groups.length, rest);
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey();
      final int[] newKey = new int[dimension.length];
      for (int g = 0; g < groups.length; g++) {
        int index = 0;
        for (int level : groups[g]) {
          index = index * fDimension[level - 1] + key[level - 1] - 1;
        }
        newKey[g] = index + 1;
      }
      System.arraycopy(key, grouped, newKey, groups.length, rest);
      trie.put(newKey, entry.getValue());
    }
    return new SparseArrayExpr(trie, dimension, fDefaultValue, false);
  }

  /**
   * The array of the blocks with <code>size[l]</code> elements at each of the first levels, which
   * start at every <code>offset[l]</code>-th position and lie inside of this array.
   *
   * @return <code>null</code> if there is no such block
   */
  public SparseArrayExpr partition(int[] size, int[] offset) {
    final int levels = size.length;
    final int rank = fDimension.length;
    if (levels > rank) {
      return null;
    }
    final int[] dimension = new int[levels + rank];
    for (int l = 0; l < levels; l++) {
      if (size[l] > fDimension[l]) {
        return null;
      }
      dimension[l] = (fDimension[l] - size[l]) / offset[l] + 1;
      dimension[levels + l] = size[l];
    }
    System.arraycopy(fDimension, levels, dimension, 2 * levels, rank - levels);
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    final EvalEngine engine = EvalEngine.get();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      engine.checkTimeLimit();
      final int[] newKey = new int[levels + rank];
      System.arraycopy(entry.getKey(), levels, newKey, 2 * levels, rank - levels);
      putInBlocks(trie, entry, size, offset, dimension, newKey, 0);
    }
    return new SparseArrayExpr(trie, dimension, fDefaultValue, false);
  }

  /** Store the element of <code>entry</code> in each block of the partition which contains it. */
  private static void putInBlocks(Trie<int[], IExpr> trie, TrieNode<int[], IExpr> entry,
      int[] size, int[] offset, int[] dimension, int[] newKey, int level) {
    if (level == size.length) {
      trie.put(newKey.clone(), entry.getValue());
      return;
    }
    // the block i starts behind the position i * offset
    final int position = entry.getKey()[level];
    final int last = Math.min(dimension[level] - 1, (position - 1) / offset[level]);
    for (int i = last; i >= 0 && position <= (long) i * offset[level] + size[level]; i--) {
      newKey[level] = i + 1;
      newKey[size.length + level] = position - i * offset[level];
      putInBlocks(trie, entry, size, offset, dimension, newKey, level + 1);
    }
  }

  /**
   * The differences of the elements which are <code>step</code> positions apart at the 1-based
   * <code>level</code>.
   *
   * @return an array of the length <code>n - Abs(step)</code> at the level, at least 0
   */
  public SparseArrayExpr differences(int level, int step, EvalEngine engine) {
    final int axis = level - 1;
    final int n = fDimension[axis];
    final long first = Math.max(1L, 1L - step);
    final long last = Math.min(n, (long) n - step);
    final int[] dimension = fDimension.clone();
    dimension[axis] = (int) Math.max(0L, last - first + 1L);
    final IExpr defaultValue = engine.evaluate(F.Subtract(fDefaultValue, fDefaultValue));
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    int count = 0;
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      if ((++count & 1023) == 0) {
        engine.checkTimeLimit();
      }
      // a stored element is the subtrahend of one difference and the minuend of another one
      final int[] key = entry.getKey();
      for (int k = 0; k < (step == 0 ? 1 : 2); k++) {
        final long position = k == 0 ? key[axis] : (long) key[axis] - step;
        if (position < first || position > last) {
          continue;
        }
        final int[] other = key.clone();
        other[axis] = (int) (k == 0 ? position + step : position);
        final IExpr otherValue = fData.get(other);
        if (k == 1 && otherValue != null) {
          // already computed for the other stored element
          continue;
        }
        final IExpr value = otherValue == null ? fDefaultValue : otherValue;
        final IExpr difference = engine.evaluate(k == 0 ? F.Subtract(value, entry.getValue())
            : F.Subtract(entry.getValue(), value));
        if (!difference.equals(defaultValue)) {
          final int[] newKey = key.clone();
          newKey[axis] = (int) (position - first + 1);
          trie.put(newKey, difference);
        }
      }
    }
    return new SparseArrayExpr(trie, dimension, defaultValue, false);
  }

  /**
   * <code>function</code> of the vectors of the elements at the <code>levels</code> for every
   * position of the other levels. The elements of a position without a stored element are the
   * default value, so the function is evaluated once for all these positions.
   *
   * @param levels the 1-based levels; the elements of the last one are neighbours in the vectors
   * @param function gets the sparse vector of the elements
   * @return <code>null</code> if a value isn't an element or if no other level is left
   */
  public SparseArrayExpr reduceLevels(int[] levels, Function<IExpr, IExpr> function) {
    final int rank = fDimension.length;
    if (levels.length >= rank) {
      return null;
    }
    final boolean[] reduced = new boolean[rank];
    long size = 1;
    for (int level : levels) {
      if (level < 1 || level > rank || reduced[level - 1]) {
        return null;
      }
      reduced[level - 1] = true;
      size *= fDimension[level - 1];
      if (size > Integer.MAX_VALUE) {
        return null;
      }
    }
    final int[] dimension = new int[rank - levels.length];
    for (int i = 0, j = 0; i < rank; i++) {
      if (!reduced[i]) {
        dimension[j++] = fDimension[i];
      }
    }
    final java.util.Map<int[], Trie<int[], IExpr>> fibers =
        new java.util.TreeMap<int[], Trie<int[], IExpr>>(Arrays::compare);
    final int[] fiberDimension = {(int) size};
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey();
      int index = 0;
      for (int level : levels) {
        index = index * fDimension[level - 1] + key[level - 1] - 1;
      }
      final int[] rest = new int[dimension.length];
      for (int i = 0, j = 0; i < rank; i++) {
        if (!reduced[i]) {
          rest[j++] = key[i];
        }
      }
      fibers.computeIfAbsent(rest, k -> Config.TRIE_INT2EXPR_BUILDER.build())
          .put(new int[] {index + 1}, entry.getValue());
    }
    IExpr defaultValue = F.C0;
    if (fibers.size() < totalSize(dimension)) {
      defaultValue = function.apply(new SparseArrayExpr(Config.TRIE_INT2EXPR_BUILDER.build(),
          fiberDimension, fDefaultValue, false));
      if (defaultValue.isList() || defaultValue.isSparseArray()) {
        return null;
      }
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (java.util.Map.Entry<int[], Trie<int[], IExpr>> fiber : fibers.entrySet()) {
      final IExpr value = function
          .apply(new SparseArrayExpr(fiber.getValue(), fiberDimension, fDefaultValue, false));
      if (value.isList() || value.isSparseArray()) {
        return null;
      }
      if (!value.equals(defaultValue)) {
        trie.put(fiber.getKey(), value);
      }
    }
    return new SparseArrayExpr(trie, dimension, defaultValue, false);
  }

  /**
   * Nested lists of the parts at a level. The parts are sparse arrays, or elements if
   * <code>level</code> is the last level.
   *
   * @param level the 1-based level
   */
  public IAST nestedParts(int level) {
    if (level >= fDimension.length) {
      return normal(false);
    }
    final IAST parts = parts();
    return level <= 1 ? parts : parts.map(x -> ((SparseArrayExpr) x).nestedParts(level - 1), 1);
  }

  /**
   * The parts at level 1 as lists, without the repetitions of a part which only has default
   * values. The parts are in their order, so the first ones of equal parts are unchanged.
   */
  public IAST partsWithoutRepeatedDefaults() {
    final java.util.TreeSet<Integer> stored = new java.util.TreeSet<>();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      stored.add(entry.getKey()[0]);
    }
    for (int i = 1; i <= fDimension[0]; i++) {
      if (stored.add(i)) {
        // the first part without a stored element
        break;
      }
    }
    final IASTAppendable result = F.ListAlloc(stored.size());
    for (int i : stored) {
      final IExpr part = getPart(i);
      result.append(part.isSparseArray() ? part.normal(false) : part);
    }
    return result;
  }

  /**
   * The correlation or the convolution of a kernel and an array of the same rank with the default
   * value <code>0</code>, for the positions at which the kernel lies inside of the array.
   *
   * @return <code>null</code> if the arrays aren't of this kind
   */
  public static SparseArrayExpr correlate(SparseArrayExpr kernel, SparseArrayExpr array,
      boolean convolve, EvalEngine engine) {
    final int rank = array.fDimension.length;
    if (kernel.fDimension.length != rank || !kernel.fDefaultValue.equals(F.C0)
        || !array.fDefaultValue.equals(F.C0)) {
      return null;
    }
    final int[] dimension = new int[rank];
    for (int i = 0; i < rank; i++) {
      dimension[i] = array.fDimension[i] - kernel.fDimension[i] + 1;
      if (dimension[i] <= 0) {
        return null;
      }
    }
    final java.util.Map<int[], IASTAppendable> sums =
        new java.util.TreeMap<int[], IASTAppendable>(Arrays::compare);
    for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
      engine.checkTimeLimit();
      nextFactor: for (TrieNode<int[], IExpr> factor : kernel.fData.nodeSet()) {
        final int[] key = new int[rank];
        for (int i = 0; i < rank; i++) {
          final int offset = convolve ? kernel.fDimension[i] - factor.getKey()[i]
              : factor.getKey()[i] - 1;
          key[i] = entry.getKey()[i] - offset;
          if (key[i] < 1 || key[i] > dimension[i]) {
            continue nextFactor;
          }
        }
        sums.computeIfAbsent(key, k -> F.PlusAlloc(4))
            .append(product(factor.getValue(), entry.getValue(), engine));
      }
    }
    return ofSums(sums, dimension, engine);
  }

  /**
   * The contraction of the last level of <code>a</code> with the first level of <code>b</code>,
   * for arrays with the default value <code>0</code>.
   *
   * @return <code>null</code> if the arrays aren't of this kind or if both are vectors
   */
  public static SparseArrayExpr dot(SparseArrayExpr a, SparseArrayExpr b, EvalEngine engine) {
    final int restA = a.fDimension.length - 1;
    final int restB = b.fDimension.length - 1;
    if (restA + restB == 0 || a.fDimension[restA] != b.fDimension[0]
        || !a.fDefaultValue.equals(F.C0) || !b.fDefaultValue.equals(F.C0)) {
      return null;
    }
    final int[] dimension = Arrays.copyOf(a.fDimension, restA + restB);
    System.arraycopy(b.fDimension, 1, dimension, restA, restB);
    final java.util.Map<Integer, java.util.List<TrieNode<int[], IExpr>>> parts =
        new java.util.HashMap<>();
    for (TrieNode<int[], IExpr> entry : b.fData.nodeSet()) {
      parts.computeIfAbsent(entry.getKey()[0], k -> new java.util.ArrayList<>()).add(entry);
    }
    final java.util.Map<int[], IASTAppendable> sums =
        new java.util.TreeMap<int[], IASTAppendable>(Arrays::compare);
    for (TrieNode<int[], IExpr> x : a.fData.nodeSet()) {
      engine.checkTimeLimit();
      for (TrieNode<int[], IExpr> y : parts.getOrDefault(x.getKey()[restA],
          java.util.List.of())) {
        final int[] key = Arrays.copyOf(x.getKey(), restA + restB);
        System.arraycopy(y.getKey(), 1, key, restA, restB);
        sums.computeIfAbsent(key, k -> F.PlusAlloc(4))
            .append(product(x.getValue(), y.getValue(), engine));
      }
    }
    return ofSums(sums, dimension, engine);
  }

  /** The array with the default value <code>0</code> and the evaluated sums as elements. */
  private static SparseArrayExpr ofSums(java.util.Map<int[], IASTAppendable> sums,
      int[] dimension, EvalEngine engine) {
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    int count = 0;
    for (java.util.Map.Entry<int[], IASTAppendable> sum : sums.entrySet()) {
      if ((++count & 1023) == 0) {
        engine.checkTimeLimit();
      }
      final IExpr value = engine.evaluate(sum.getValue());
      if (!value.equals(F.C0)) {
        trie.put(sum.getKey(), value);
      }
    }
    return new SparseArrayExpr(trie, dimension, F.C0, false);
  }

  /** The product of two elements, without the evaluation of a call for numbers. */
  private static IExpr product(IExpr x, IExpr y, EvalEngine engine) {
    return x.isNumber() && y.isNumber() ? ((INumber) x).times((INumber) y)
        : engine.evaluate(F.Times(x, y));
  }

  /** The array with the elements of the given (1-based) levels in reversed order. */
  public SparseArrayExpr reverse(int... levels) {
    final boolean[] reversed = new boolean[fDimension.length];
    for (int level : levels) {
      reversed[level - 1] ^= true;
    }
    return mapPositions((position, i) -> reversed[i] ? fDimension[i] + 1 - position : position);
  }

  /**
   * The array with the elements of the first levels rotated.
   *
   * @param shifts the number of positions to the left for each of the first levels
   */
  public SparseArrayExpr rotateLeft(int... shifts) {
    return mapPositions((position, i) -> i < shifts.length
        ? (int) Math.floorMod((long) position - 1 - shifts[i], (long) fDimension[i]) + 1
        : position);
  }

  /**
   * The array of the same dimensions with every element moved to another position.
   *
   * @param function gives the new position for a position and the 0-based index of its level
   */
  private SparseArrayExpr mapPositions(java.util.function.IntBinaryOperator function) {
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey().clone();
      for (int i = 0; i < key.length; i++) {
        key[i] = function.applyAsInt(key[i], i);
      }
      trie.put(key, entry.getValue());
    }
    return new SparseArrayExpr(trie, fDimension.clone(), fDefaultValue, false);
  }

  /**
   * Compare two arrays of numbers element by element.
   *
   * @param equal the comparison of two numbers
   * @return {@link IExpr.COMPARE_TERNARY#UNDECIDABLE} if the arrays have elements which aren't
   *         numbers
   */
  public IExpr.COMPARE_TERNARY equalNumbers(SparseArrayExpr that,
      java.util.function.BiPredicate<IExpr, IExpr> equal) {
    if (!Arrays.equals(fDimension, that.fDimension)) {
      return IExpr.COMPARE_TERNARY.FALSE;
    }
    if (!forAll(IExpr::isNumber) || !that.forAll(IExpr::isNumber)) {
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    long stored = fData.size();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      if (!equal.test(entry.getValue(), that.getIndex(entry.getKey()))) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
    }
    for (TrieNode<int[], IExpr> entry : that.fData.nodeSet()) {
      if (fData.get(entry.getKey()) == null) {
        stored++;
        if (!equal.test(fDefaultValue, entry.getValue())) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }
      }
    }
    return stored == totalSize(fDimension) || equal.test(fDefaultValue, that.fDefaultValue)
        ? IExpr.COMPARE_TERNARY.TRUE
        : IExpr.COMPARE_TERNARY.FALSE;
  }

  /**
   * For a built-in function which has no sparse implementation: evaluate <code>ast</code> with its
   * sparse array arguments replaced by their nested lists.
   *
   * @param ast a call with sparse array arguments
   * @param keepSparse if <code>true</code> and the first argument is a sparse array, an array
   *        result becomes a sparse array with its background
   * @return {@link F#NIL} if no argument is a sparse array or the call doesn't evaluate
   */
  public static IExpr evalNormal(IAST ast, boolean keepSparse, EvalEngine engine) {
    if (!ast.exists(x -> x instanceof ISparseArray)) {
      return F.NIL;
    }
    IExpr call = ast.map(x -> x instanceof ISparseArray ? ((ISparseArray) x).normal(false) : F.NIL,
        1);
    IExpr result = engine.evaluate(call);
    if (result.equals(call)) {
      return F.NIL;
    }
    if (keepSparse && result.isList() && ast.arg1() instanceof ISparseArray) {
      SparseArrayExpr sparseArray =
          newDenseList((IAST) result, ((ISparseArray) ast.arg1()).getDefaultValue());
      if (sparseArray != null) {
        return sparseArray;
      }
    }
    return result;
  }

  /**
   * The positions of the stored elements which differ from the background value, in lexicographic
   * order.
   */
  private int[][] nonzeroPositions() {
    java.util.List<int[]> list = new java.util.ArrayList<int[]>(fData.size());
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      if (!entry.getValue().equals(fDefaultValue)) {
        list.add(entry.getKey());
      }
    }
    int[][] positions = list.toArray(new int[list.size()][]);
    Arrays.sort(positions, Arrays::compare);
    return positions;
  }

  @Override
  public IExpr getDefaultValue() {
    return fDefaultValue;
  }

  @Override
  public int[] getDimension() {
    return fDimension.clone();
  }

  /**
   * Determine the value for the given <code>index</code>. Return the value stored at the
   * <code>index</code> position or otherwise the default value of this sparse array.
   *
   * @param index
   * @return the default value if no element is stored for the index in the internal map.
   */
  @Override
  public IExpr getIndex(int... index) {
    IExpr expr = fData.get(index);
    if (expr == null) {
      return fDefaultValue;
    }
    return expr;
  }

  @Override
  public IExpr getPart(IAST ast, int startPosition) {
    int[] dims = getDimension();

    final int partSize = ast.size() - startPosition;
    if (dims.length >= partSize) {

      int[] partIndex = new int[dims.length];
      for (int i = startPosition; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg == S.All || arg.isBlank()) {
          partIndex[i - startPosition] = ALL_POSITIONS;
        } else {
          int idx = arg.toIntDefault(Integer.MIN_VALUE);
          if (idx == Integer.MIN_VALUE) {
            return Errors.printMessage(S.Part, "partd", F.list(ast), EvalEngine.get());
          }
          if (idx < 0) {
            idx += dims[i - startPosition] + 1; // resolve negative index to tail
          }
          if (idx > dims[i - startPosition] || idx <= 0) {
            return Errors.printMessage(S.Part, "partw", F.list(arg, ast), EvalEngine.get());
          }
          partIndex[i - startPosition] = idx;
        }
      }
      // the dimensions which aren't selected by `ast` are kept completely
      for (int i = partSize; i < dims.length; i++) {
        partIndex[i] = ALL_POSITIONS;
      }
      return extractPart(partIndex);
    }
    return Errors.printMessage(S.Part, "partd", F.list(ast), EvalEngine.get());
  }

  @Override
  public IExpr getPart(final int... positions) {
    int[] dims = getDimension();

    final int partSize = positions.length;
    if (dims.length >= partSize) {
      // copy, because the trailing dimensions are marked as `ALL_POSITIONS` and the argument
      // belongs to the caller
      int[] partIndex = Arrays.copyOf(positions, dims.length);
      for (int i = partSize; i < dims.length; i++) {
        partIndex[i] = ALL_POSITIONS;
      }
      return extractPart(partIndex);
    }
    return F.NIL;
  }

  @Override
  public boolean hasNumericArgument() {
    return exists(x -> x.isNumericArgument());
  }

  @Override
  public int hashCode() {
    // not the number of stored entries: equal arrays may store the default value or not
    return (fData == null) ? 541
        : 541 + 31 * Arrays.hashCode(fDimension) + fDefaultValue.hashCode();
  }

  @Override
  public int hierarchy() {
    return SPARSEARRAYID;
  }

  /** {@inheritDoc} */
  @Override
  public final boolean hasFlag(EvalFlags.Flag flag) {
    return (fEvalFlags & flag.mask()) != 0;
  }

  /** {@inheritDoc} */
  @Override
  public int isInexactVector() {
    int result = isVector();
    if (result >= 0) {
      if (hasFlag(Flag.CONTAINS_NUMERIC_ARG)) {
        return result;
      }
      if (exists(x -> x.isInexactNumber())) {
        return result;
      }
    }
    return -1;
  }

  @Override
  public int[] isMatrix(boolean setMatrixFormat) {
    return fDimension.length == 2 ? fDimension.clone() : null;
  }

  @Override
  public boolean isSparseArray() {
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public ISymbol listableContainerHead() {
    return S.SparseArray;
  }

  @Override
  public int isVector() {
    return (fDimension.length == 1) ? fDimension[0] : -1;
  }

  @Override
  public ISparseArray join(ISparseArray that) {
    return join(java.util.List.of(this, (SparseArrayExpr) that), 1);
  }

  /**
   * Join sparse arrays at the given level.
   *
   * @param arrays the arrays, which must have the same default value and, except for
   *        <code>level</code>, the same dimensions
   * @param level the 1-based level at which the arrays are put one behind the other
   * @return <code>null</code> if the default values or the dimensions don't fit together
   */
  public static SparseArrayExpr join(java.util.List<SparseArrayExpr> arrays, int level) {
    final SparseArrayExpr first = arrays.get(0);
    if (level < 1 || level > first.fDimension.length) {
      return null;
    }
    final int axis = level - 1;
    final int[] dimension = first.fDimension.clone();
    long joined = 0;
    for (SparseArrayExpr array : arrays) {
      dimension[axis] = array.fDimension.length > axis ? array.fDimension[axis] : -1;
      if (!Arrays.equals(dimension, array.fDimension)
          || !array.fDefaultValue.equals(first.fDefaultValue)) {
        return null;
      }
      joined += dimension[axis];
    }
    if (joined > Integer.MAX_VALUE) {
      return null;
    }
    dimension[axis] = (int) joined;
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    int offset = 0;
    for (SparseArrayExpr array : arrays) {
      for (TrieNode<int[], IExpr> entry : array.fData.nodeSet()) {
        final int[] key = entry.getKey().clone();
        key[axis] += offset;
        trie.put(key, entry.getValue());
      }
      offset += array.fDimension[axis];
    }
    return new SparseArrayExpr(trie, dimension, first.fDefaultValue, false);
  }

  /** {@inheritDoc} */
  @Override
  public IExpr last() {
    return get(fDimension[0]);
  }

  /** {@inheritDoc} */
  @Override
  public SparseArrayExpr map(final Function<IExpr, IExpr> function) {
    IExpr newDefault = function.apply(fDefaultValue);
    newDefault = newDefault.isPresent() ? newDefault : fDefaultValue;

    Trie<int[], IExpr> newTrie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      IExpr value = entry.getValue();
      IExpr temp = function.apply(value);
      temp = temp.isPresent() ? temp : value;
      // Guarantee elements matching the new default are cleared out
      if (!temp.equals(newDefault)) {
        newTrie.put(entry.getKey(), temp);
      }
    }

    return new SparseArrayExpr(newTrie, fDimension, newDefault, false);
  }

  /**
   * This method assumes that <code>this</code> is a list of lists in matrix form. It combines the
   * column values in a list as argument for the given <code>function</code>. <b>Example</b> a
   * matrix <code>{{x1, y1,...}, {x2, y2, ...}, ...}</code> will be converted to <code>
   * {f.apply({x1, x2,...}), f.apply({y1, y2, ...}), ...}</code>
   *
   * @param dim the dimension of the matrix
   * @param f a unary function
   */
  @Override
  public IExpr mapMatrixColumns(int[] dim, Function<IExpr, IExpr> f) {
    // Fallback for non-2D matrices
    if (fDimension.length != 2 || dim.length != 2) {
      IAST matrix = normal(false);
      return matrix.mapMatrixColumns(dim, f);
    }

    int rows = fDimension[0];
    int cols = fDimension[1];

    // Group the sparse entries by column index
    // key: column index (1-based), value: Trie of (row -> value)
    java.util.Map<Integer, Trie<int[], IExpr>> columnTries = new java.util.HashMap<>();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      int[] key = entry.getKey();
      if (key.length == 2) {
        int row = key[0];
        int col = key[1];
        Trie<int[], IExpr> colTrie =
            columnTries.computeIfAbsent(col, k -> Config.TRIE_INT2EXPR_BUILDER.build());
        colTrie.put(new int[] {row}, entry.getValue());
      }
    }

    int[] colDim = new int[] {rows};

    // Evaluate the default column once to determine the new default value
    SparseArrayExpr defaultCol =
        new SparseArrayExpr(Config.TRIE_INT2EXPR_BUILDER.build(), colDim, fDefaultValue, false);
    IExpr defaultResult = f.apply(defaultCol.normal(false));
    if (defaultResult == null) {
      defaultResult = F.NIL; //
    }

    // Build the resulting 1D Sparse Array
    Trie<int[], IExpr> resultTrie = Config.TRIE_INT2EXPR_BUILDER.build();

    for (java.util.Map.Entry<Integer, Trie<int[], IExpr>> entry : columnTries.entrySet()) {
      int col = entry.getKey();
      SparseArrayExpr colExpr = new SparseArrayExpr(entry.getValue(), colDim, fDefaultValue, false);

      IExpr colResult = f.apply(colExpr.normal(false));
      if (colResult == null) {
        colResult = F.NIL; //
      }

      if (!colResult.equals(defaultResult)) {
        resultTrie.put(new int[] {col}, colResult);
      }
    }

    return new SparseArrayExpr(resultTrie, new int[] {cols}, defaultResult, false);
  }

  /** {@inheritDoc} */
  @Override
  public final SparseArrayExpr mapThreadSparse(final IAST replacement, int position) {
    final Function<IExpr, IExpr> function = x -> replacement.setAtCopy(position, x);
    return map(function);
  }

  @Override
  public IASTMutable normal(boolean nilIfUnevaluated) {
    if (nilIfUnevaluated && (fDefaultValue.isAST()
        || fData.values().stream().anyMatch(IExpr::isAST))) {
      // like in a list, sparse arrays inside of the elements are converted, too
      return map(x -> x.normal(true).orElse(x)).normal(fDimension);
    }
    return normal(fDimension);
  }

  @Override
  public IASTMutable normal(int[] dimension) {
    if (dimension.length > 0) {
      final long[] lengths = new long[dimension.length];
      for (int i = 0; i < dimension.length; i++) {
        lengths[i] = dimension[i];
      }
      ASTElementLimitExceeded.checkAllocation(lengths);
      if (!Arrays.equals(dimension, fDimension)) {
        return Tensors.build(index -> getIndex(index), dimension);
      }
      final IASTMutable result = Tensors.build(() -> fDefaultValue, dimension);
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        final int[] key = entry.getKey();
        IASTMutable list = result;
        for (int i = 0; i < key.length - 1; i++) {
          list = (IASTMutable) list.get(key[i]);
        }
        list.set(key[key.length - 1], entry.getValue());
      }
      return result;
    }
    return F.headAST0(S.List);
  }

  /**
   * Process a Band(...) rule for sparse arrays.
   *
   * <p>
   * The value may be a scalar (repeated along the band), a list of scalars (one per band position,
   * repeated only up to an explicit end), a single array block of a rank from 2 to the band's rank
   * (placed once at the start, or tiled over the box up to an explicit end) or a list of such
   * blocks (placed one after the other along the diagonal, cycling up to an explicit end). A block
   * of a lower rank spreads over the further axes as {@link #bandBlockExtent(int[], int)} tells.
   *
   * @param trie the internal trie structure
   * @param band the Band AST
   * @param rhs the right hand side value or list of values
   * @param dimension the current dimensions array
   * @param determineDimension whether to update dimensions dynamically
   * @param fixedDimension <code>true</code> if the dimensions were given explicitly
   * @param isFirstRule earlier rules take precedence, so only the first rule may overwrite
   * @return true if successful
   */
  private static boolean processBandRule(final Trie<int[], IExpr> trie, IAST band, IExpr rhs,
      int[] dimension, boolean determineDimension, boolean fixedDimension, boolean isFirstRule) {
    int argSize = band.argSize();
    if (argSize < 1 || argSize > 3) {
      return false;
    }

    IExpr arg1 = band.arg1();
    if (!arg1.isList()) {
      return false;
    }
    IAST startAst = (IAST) arg1;
    int depth = startAst.argSize();
    if (dimension != null && dimension.length != depth) {
      return false;
    }

    int[] start = new int[depth];
    for (int i = 1; i <= depth; i++) {
      int val = startAst.get(i).toIntDefault(Integer.MIN_VALUE);
      if (val < 0 && val != Integer.MIN_VALUE && dimension != null && dimension[i - 1] > 0) {
        // a negative start counts from the last position, like a negative end
        val += dimension[i - 1] + 1;
      }
      if (val <= 0)
        return false;
      start[i - 1] = val;
    }

    int[] step = new int[depth];
    if (argSize == 3) {
      IExpr arg3 = band.arg3();
      if (arg3.isList() && ((IAST) arg3).argSize() == depth) {
        IAST stepAst = (IAST) arg3;
        for (int i = 1; i <= depth; i++) {
          int val = stepAst.get(i).toIntDefault(Integer.MIN_VALUE);
          if (val == Integer.MIN_VALUE || val == 0)
            return false;
          step[i - 1] = val;
        }
      } else {
        return false;
      }
    } else {
      Arrays.fill(step, 1);
    }

    boolean dimensionUnknown = dimension == null;
    if (!dimensionUnknown && !fixedDimension) {
      dimensionUnknown = true;
      for (int d : dimension) {
        if (d > 0) {
          dimensionUnknown = false;
          break;
        }
      }
    }

    int[] end = new int[depth];
    boolean[] endAutomatic = new boolean[depth];
    IAST endAst = null;
    if (argSize >= 2) {
      IExpr arg2 = band.arg2();
      if (arg2.isList() && ((IAST) arg2).argSize() == depth) {
        endAst = (IAST) arg2;
      } else if (arg2 != S.Automatic) {
        return false;
      }
    }
    for (int i = 0; i < depth; i++) {
      int dim = (dimension != null && dimension[i] > 0) ? dimension[i] : -1;
      IExpr ei = endAst == null ? S.Automatic : endAst.get(i + 1);
      int val = ei == S.Automatic ? Integer.MIN_VALUE : ei.toIntDefault(Integer.MIN_VALUE);
      if (val == Integer.MIN_VALUE && ei != S.Automatic) {
        return false;
      }
      if (val > 0) {
        end[i] = val;
      } else if (val < 0 && val != Integer.MIN_VALUE && dim > 0) {
        // negative end counts from the last position: -1 is the last, -2 the one before, ...
        end[i] = dim + 1 + val;
      } else {
        endAutomatic[i] = true;
        if (step[i] < 0) {
          end[i] = 1;
        } else {
          end[i] = dim > 0 ? dim : Integer.MAX_VALUE;
        }
      }
    }

    boolean allAuto = true;
    for (boolean b : endAutomatic) {
      if (!b) {
        allAuto = false;
        break;
      }
    }

    if (depth >= 2 && rhs.isList()) {
      IAST rhsList = (IAST) rhs;
      // without explicit dimensions a block lets the array grow also for a later rule
      int[] blockEnd = end.clone();
      for (int i = 0; i < depth && !fixedDimension; i++) {
        if (endAutomatic[i]) {
          blockEnd[i] = Integer.MAX_VALUE;
        }
      }
      int[] blockDims = rhsList.isEmpty() ? null : arrayDimensions(rhsList, depth);
      if (blockDims != null) {
        putTiledBandBlock(trie, band, rhsList, blockDims, start, blockEnd, endAst != null, dimension,
            determineDimension, fixedDimension, isFirstRule);
        return true;
      }
      if (rhsList.argSize() > 0) {
        int[][] blocks = new int[rhsList.argSize()][];
        for (int k = 1; k < rhsList.size(); k++) {
          IExpr block = rhsList.get(k);
          blocks[k - 1] = block.isList() ? arrayDimensions((IAST) block, depth) : null;
          if (blocks[k - 1] == null) {
            blocks = null;
            break;
          }
        }
        if (blocks != null) {
          // a list of blocks, placed one after the other along the diagonal
          int[] current = start.clone();
          boolean more = true;
          while (more) {
            for (int k = 1; k < rhsList.size() && more; k++) {
              more = isWithin(current, blockEnd);
              if (more) {
                putBandBlock(trie, (IAST) rhsList.get(k), blocks[k - 1], current, blockEnd,
                    dimension, determineDimension, fixedDimension, isFirstRule);
                int[] extent = bandBlockExtent(blocks[k - 1], depth);
                for (int i = 0; i < depth; i++) {
                  current[i] += extent[i];
                }
              }
            }
            // only an explicit end makes the blocks start over
            more &= endAst != null;
          }
          return true;
        }
      }
    }

    boolean rhsIsList = rhs.isList();
    IAST rhsList = rhsIsList ? (IAST) rhs : null;
    int rhsSize = rhsIsList ? rhsList.argSize() : 1;
    if (rhsIsList && rhsSize == 0) {
      return true;
    }
    int rhsIndex = 1;

    if (allAuto && dimensionUnknown && !rhsIsList) {
      // no end in sight: the band covers the start position only
      putBandValue(trie, start, rhs, dimension, determineDimension, isFirstRule);
      return true;
    }

    int[] current = new int[depth];
    System.arraycopy(start, 0, current, 0, depth);

    int count = 0;
    while (true) {
      boolean outOfBounds = false;
      for (int i = 0; i < depth; i++) {
        if (current[i] < 1 || (step[i] > 0 && current[i] > end[i])
            || (step[i] < 0 && current[i] < end[i])) {
          outOfBounds = true;
          break;
        }
      }

      if (allAuto && rhsIsList && rhsIndex > rhsSize) {
        break;
      }

      if (outOfBounds)
        break;

      if (++count > Config.MAX_AST_SIZE) {
        org.matheclipse.core.eval.exception.ASTElementLimitExceeded.throwIt(count);
      }

      IExpr val;
      if (rhsIsList) {
        int idx = (rhsIndex - 1) % rhsSize + 1;
        val = rhsList.get(idx);
      } else {
        val = rhs;
      }

      putBandValue(trie, current.clone(), val, dimension, determineDimension, isFirstRule);

      for (int i = 0; i < depth; i++) {
        current[i] += step[i];
      }
      rhsIndex++;
    }
    return true;
  }

  /**
   * The dimensions of <code>list</code> if it is a full (rectangular) array of a rank from 2 to
   * <code>depth</code> and without lists as its elements, <code>null</code> otherwise.
   */
  private static int[] arrayDimensions(IAST list, int depth) {
    IntList dims = LinearAlgebraUtil.dimensions(list, S.List, Integer.MAX_VALUE, false);
    if (dims.size() < 2 || dims.size() > depth) {
      return null;
    }
    int[] result = new int[dims.size()];
    for (int i = 0; i < result.length; i++) {
      result[i] = dims.getInt(i);
      if (result[i] <= 0) {
        return null;
      }
    }
    return hasListElements(list, result.length) ? null : result;
  }

  private static boolean hasListElements(IAST list, int levels) {
    return list.exists(x -> levels == 1 ? x.isList() : hasListElements((IAST) x, levels - 1));
  }

  /**
   * The extent of a band block of the given shape over all <code>rank</code> axes. The levels of
   * the block span the first axes, and every further axis advances with all of them:
   * <code>Band({1, 1, 1}) -&gt; {{1, 2}, {3, 4}}</code> puts 3 at <code>{2, 1, 2}</code> and 4 at
   * <code>{2, 2, 3}</code>.
   */
  private static int[] bandBlockExtent(int[] shape, int rank) {
    int diagonal = 1;
    for (int n : shape) {
      diagonal += n - 1;
    }
    int[] extent = new int[rank];
    for (int i = 0; i < rank; i++) {
      extent[i] = i < shape.length ? shape[i] : diagonal;
    }
    return extent;
  }

  private static boolean isWithin(int[] position, int[] end) {
    for (int i = 0; i < position.length; i++) {
      if (position[i] > end[i]) {
        return false;
      }
    }
    return true;
  }

  /**
   * Put a single block at <code>start</code>, repeated over the box up to an explicit end. A block
   * which reaches past the box is cut.
   */
  private static void putTiledBandBlock(final Trie<int[], IExpr> trie, IAST band, IAST block,
      int[] blockDims, int[] start, int[] end, boolean explicitEnd, int[] dimension,
      boolean determineDimension, boolean fixedDimension, boolean isFirstRule) {
    int rank = start.length;
    int[] extent = bandBlockExtent(blockDims, rank);
    int[] tiles = new int[rank];
    long total = 1L;
    boolean fits = true;
    for (int i = 0; i < rank; i++) {
      long span = (long) end[i] - start[i] + 1L;
      fits &= extent[i] <= span;
      tiles[i] = explicitEnd && end[i] != Integer.MAX_VALUE
          ? (int) Math.min(Config.MAX_AST_SIZE + 1L, (span + extent[i] - 1L) / extent[i])
          : 1;
      total *= tiles[i];
      if (total > Config.MAX_AST_SIZE) {
        org.matheclipse.core.eval.exception.ASTElementLimitExceeded.throwIt(total);
      }
    }
    if (!fits) {
      // There are insufficient positions available in the `1` to fit all the values `2` so some of
      // the values will be omitted in the specification `3`.
      Errors.printMessage(S.SparseArray, "bndtr", F.list(band, block, F.Rule(band, block)),
          EvalEngine.get());
    }
    int[] tile = new int[rank];
    Arrays.fill(tile, 1);
    for (long n = 0; n < total; n++) {
      int[] origin = new int[rank];
      for (int i = 0; i < rank; i++) {
        origin[i] = start[i] + (tile[i] - 1) * extent[i];
      }
      putBandBlock(trie, block, blockDims, origin, end, dimension, determineDimension,
          fixedDimension, isFirstRule);
      incrementKey(tile, tiles);
    }
  }

  /**
   * Put all entries of the rectangular array <code>block</code> with the upper left corner at
   * <code>origin</code>. Entries behind <code>end</code> or outside of fixed dimensions are
   * dropped.
   */
  private static void putBandBlock(final Trie<int[], IExpr> trie, IAST block, int[] blockDims,
      int[] origin, int[] end, int[] dimension, boolean determineDimension,
      boolean fixedDimension, boolean isFirstRule) {
    int depth = blockDims.length;
    int rank = origin.length;
    long size = 1;
    for (int d : blockDims) {
      size *= d;
    }
    if (size > Config.MAX_AST_SIZE) {
      org.matheclipse.core.eval.exception.ASTElementLimitExceeded.throwIt(size);
    }
    int[] offset = new int[depth];
    Arrays.fill(offset, 1);
    for (long n = 0; n < size; n++) {
      int[] position = new int[rank];
      int diagonal = 0;
      for (int i = 0; i < depth; i++) {
        position[i] = origin[i] + offset[i] - 1;
        diagonal += offset[i] - 1;
      }
      boolean inside = true;
      for (int i = 0; i < rank; i++) {
        if (i >= depth) {
          position[i] = origin[i] + diagonal;
        }
        if (position[i] > end[i] || (fixedDimension && dimension != null
            && position[i] > dimension[i])) {
          inside = false;
        }
      }
      if (inside) {
        IExpr value = block;
        for (int i = 0; i < depth; i++) {
          value = ((IAST) value).get(offset[i]);
        }
        putBandValue(trie, position, value, dimension, determineDimension, isFirstRule);
      }
      incrementKey(offset, blockDims);
    }
  }

  private static void putBandValue(final Trie<int[], IExpr> trie, int[] position, IExpr value,
      int[] dimension, boolean determineDimension, boolean isFirstRule) {
    if (isFirstRule) {
      trie.put(position, value);
    } else {
      trie.putIfAbsent(position, value);
    }
    if (determineDimension && dimension != null) {
      for (int i = 0; i < position.length; i++) {
        if (position[i] > dimension[i]) {
          dimension[i] = position[i];
        }
      }
    }
  }

  @Override
  public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
    fDefaultValue = (IExpr) in.readObject();
    final int len = in.readInt();
    fDimension = new int[len];
    for (int i = 0; i < len; i++) {
      fDimension[i] = in.readInt();
    }
    IAST arrayRulesList = (IAST) in.readObject();
    fData = Config.TRIE_INT2EXPR_BUILDER.build();
    IExpr[] defValue = new IExpr[] {fDefaultValue};
    int[] determinedDimension =
        createTrie(arrayRulesList, fData, fDimension, -1, defValue, EvalEngine.get());
    if (determinedDimension == null) {
      throw new java.io.InvalidClassException("no valid Trie creation");
    }
  }

  /**
   * Resizes the sparse array natively, avoiding dense list allocations. Handles changes in both
   * dimensions and default values. * @param targetDimension the new dimensions, or null to keep the
   * current dimensions
   * 
   * @param targetDefaultValue the new default value, or F.NIL to keep the current default value
   * @return a natively resized SparseArrayExpr
   */
  public SparseArrayExpr resize(int[] targetDimension, IExpr targetDefaultValue) {
    if (targetDimension == null) {
      targetDimension = this.fDimension;
    }
    if (targetDefaultValue == null || targetDefaultValue.isNIL()) {
      targetDefaultValue = this.fDefaultValue;
    }

    boolean sameDefault = targetDefaultValue.equals(this.fDefaultValue);
    boolean sameDimension = Arrays.equals(targetDimension, this.fDimension);

    if (sameDefault && sameDimension) {
      return this; // No changes needed
    }

    boolean sameRank = targetDimension.length == this.fDimension.length;
    Trie<int[], IExpr> newTrie = Config.TRIE_INT2EXPR_BUILDER.build();

    if (sameDefault) {
      // Fast path: Only dimensions changed, default is the same.
      // We rapidly filter the existing trie elements.
      if (sameRank) {
        for (TrieNode<int[], IExpr> entry : this.fData.nodeSet()) {
          int[] key = entry.getKey();
          if (isWithinBounds(key, targetDimension)) {
            newTrie.put(key.clone(), entry.getValue());
          }
        }
      }
    } else {
      // Slow path: Default value changed.
      // Elements within the intersection of old and new dimensions that were implicitly
      // the old default value must now be explicitly stored if they differ from the new default.
      if (sameRank) {
        long intersectionSize = 1;
        int[] minBounds = new int[targetDimension.length];
        for (int i = 0; i < targetDimension.length; i++) {
          minBounds[i] = Math.min(this.fDimension[i], targetDimension[i]);
          intersectionSize *= minBounds[i];
        }

        // Safety limit to prevent memory exhaustion when iterating the bounding box
        if (intersectionSize > Config.MAX_AST_SIZE) {
          org.matheclipse.core.eval.exception.ASTElementLimitExceeded
              .throwIt((int) intersectionSize);
        }

        int[] currentKey = new int[targetDimension.length];
        Arrays.fill(currentKey, 1);

        for (long i = 0; i < intersectionSize; i++) {
          IExpr val = this.fData.get(currentKey);
          if (val != null) {
            if (!val.equals(targetDefaultValue)) {
              newTrie.put(currentKey.clone(), val);
            }
          } else {
            if (!this.fDefaultValue.equals(targetDefaultValue)) {
              newTrie.put(currentKey.clone(), this.fDefaultValue);
            }
          }
          incrementKey(currentKey, minBounds);
        }
      }
    }

    return new SparseArrayExpr(newTrie, targetDimension, targetDefaultValue, false);
  }

  /**
   * <code>Part(sparseArray, spec1, spec2, ...)</code> for specifications which are integers,
   * <code>All</code>, <code>Span</code>s of integers and lists of integers, on the stored entries
   * only, so that the array is never expanded to its dense form.
   *
   * @return {@link F#NIL} if a specification is of another kind or out of range; the caller then
   *         answers it from the dense form
   */
  public IExpr partOfSpecifications(IAST ast, int startPosition) {
    final int levels = ast.size() - startPosition;
    final int rank = fDimension.length;
    if (levels > rank || levels <= 0) {
      return F.NIL;
    }
    // for each level: a single position (scalar[l] > 0), a range start, step, count, or a list
    final int[] scalar = new int[rank];
    final int[] start = new int[rank];
    final int[] step = new int[rank];
    final int[] count = new int[rank];
    final int[][] lists = new int[rank][];
    int keptLevels = 0;
    for (int l = 0; l < rank; l++) {
      final int n = fDimension[l];
      IExpr spec = l < levels ? ast.get(startPosition + l) : S.All;
      if (spec == S.All) {
        start[l] = 1;
        step[l] = 1;
        count[l] = n;
      } else if (spec.isInteger()) {
        int index = resolvePosition(spec.toIntDefault(Integer.MIN_VALUE), n);
        if (index < 1) {
          return F.NIL;
        }
        scalar[l] = index;
        continue;
      } else if (spec.isAST(S.Span, 3, 4)) {
        IAST span = (IAST) spec;
        int first = span.arg1() == S.All ? 1
            : resolvePosition(span.arg1().toIntDefault(Integer.MIN_VALUE), n);
        int last = span.argSize() < 2 || span.arg2() == S.All ? n
            : resolvePosition(span.arg2().toIntDefault(Integer.MIN_VALUE), n);
        int stepSize = span.argSize() >= 3 ? span.arg3().toIntDefault(0) : 1;
        if (first < 1 || last < 1 || stepSize == 0 || F.isNotPresent(stepSize)
            || (stepSize > 0 && last < first) || (stepSize < 0 && last > first)) {
          return F.NIL;
        }
        start[l] = first;
        step[l] = stepSize;
        count[l] =
            stepSize > 0 ? (last - first) / stepSize + 1 : (first - last) / (-stepSize) + 1;
      } else if (spec.isList()) {
        // an empty list of positions gives an empty level
        IAST list = (IAST) spec;
        int[] indices = new int[list.argSize()];
        for (int i = 0; i < indices.length; i++) {
          indices[i] = resolvePosition(list.get(i + 1).toIntDefault(Integer.MIN_VALUE), n);
          if (indices[i] < 1) {
            return F.NIL;
          }
        }
        lists[l] = indices;
        count[l] = indices.length;
      } else {
        return F.NIL;
      }
      keptLevels++;
    }
    if (keptLevels == 0) {
      return getIndex(scalar);
    }
    final int[] newDimension = new int[keptLevels];
    for (int l = 0, j = 0; l < rank; l++) {
      if (scalar[l] == 0) {
        newDimension[j++] = count[l];
      }
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      int[] key = entry.getKey();
      // the new positions of each kept level which this entry has
      int[][] newPositions = new int[keptLevels][];
      boolean matched = true;
      for (int l = 0, j = 0; l < rank && matched; l++) {
        if (scalar[l] > 0) {
          matched = key[l] == scalar[l];
        } else if (lists[l] != null) {
          int found = 0;
          for (int index : lists[l]) {
            if (index == key[l]) {
              found++;
            }
          }
          int[] positions = new int[found];
          for (int i = 0, f = 0; i < lists[l].length; i++) {
            if (lists[l][i] == key[l]) {
              positions[f++] = i + 1;
            }
          }
          matched = found > 0;
          newPositions[j++] = positions;
        } else {
          int distance = step[l] > 0 ? key[l] - start[l] : start[l] - key[l];
          int absStep = Math.abs(step[l]);
          matched = distance >= 0 && distance % absStep == 0 && distance / absStep < count[l];
          newPositions[j++] = new int[] {distance / absStep + 1};
        }
      }
      if (matched) {
        putProduct(trie, newPositions, new int[keptLevels], 0, entry.getValue());
      }
    }
    final SparseArrayExpr part = new SparseArrayExpr(trie, newDimension, fDefaultValue, false);
    // without an element the part is a list
    return Arrays.stream(newDimension).anyMatch(n -> n == 0) ? part.normal(false) : part;
  }

  /**
   * The position <code>p</code> in a dimension of the size <code>n</code>, a negative one counted
   * from the end; <code>-1</code> if there is no such position.
   */
  private static int resolvePosition(int p, int n) {
    if (p == Integer.MIN_VALUE || p == 0 || p > n || p < -n) {
      return -1;
    }
    return p < 0 ? n + 1 + p : p;
  }

  /** Store <code>value</code> at every combination of the <code>positions</code> of the levels. */
  private static void putProduct(Trie<int[], IExpr> trie, int[][] positions, int[] key, int level,
      IExpr value) {
    if (level == positions.length) {
      trie.put(key.clone(), value);
      return;
    }
    for (int p : positions[level]) {
      key[level] = p;
      putProduct(trie, positions, key, level + 1, value);
    }
  }

  /**
   * The sub array of the positions <code>start[l], start[l] + step[l], ...</code> (<code>count[l]
   * </code> of them) of each level <code>l</code>; the levels behind <code>start.length</code> are
   * kept. Only the stored entries are visited, so the array is never expanded to its dense form.
   *
   * @param start the first position (1-based) of each selected level
   * @param step the step of each selected level (negative to count downwards)
   * @param count the number of positions of each selected level (each greater than 0)
   */
  public SparseArrayExpr takeRanges(int[] start, int[] step, int[] count) {
    final int[] newDimension = fDimension.clone();
    for (int l = 0; l < start.length; l++) {
      newDimension[l] = count[l];
    }
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      int[] key = entry.getKey();
      int[] newKey = key.clone();
      boolean matched = true;
      for (int l = 0; l < start.length; l++) {
        int distance = step[l] > 0 ? key[l] - start[l] : start[l] - key[l];
        int absStep = Math.abs(step[l]);
        if (distance < 0 || distance % absStep != 0 || distance / absStep >= count[l]) {
          matched = false;
          break;
        }
        newKey[l] = distance / absStep + 1;
      }
      if (matched) {
        trie.put(newKey, entry.getValue());
      }
    }
    return new SparseArrayExpr(trie, newDimension, fDefaultValue, false);
  }

  public IExpr set(int i, IExpr value) {
    if (fDimension.length == 1 && i > 0 && i <= fDimension[0]) {
      int[] positions = new int[] {i};
      IExpr old = fData.get(positions);
      if (value.equals(fDefaultValue)) {
        fData.remove(positions);
      } else {
        fData.put(positions, value);
      }
      return (old == null) ? fDefaultValue : old;
    }
    throw new IndexOutOfBoundsException("Index: " + i + ", Size: " + fDimension[0]);
  }

  @Override
  public IExpr set(int[] positions, IExpr value) {
    if (positions.length == fDimension.length) {
      for (int i = 0; i < positions.length; i++) {
        if (positions[i] <= 0 || positions[i] > fDimension[i]) {
          throw new IndexOutOfBoundsException(
              "Index: " + i + " Position: " + positions[i] + ", Size: " + fDimension[i]);
        }
      }
      IExpr old = fData.get(positions);
      if (value.equals(fDefaultValue)) {
        fData.remove(positions);
      } else {
        fData.put(positions, value);
      }
      return (old == null) ? fDefaultValue : old;
    }
    throw new IndexOutOfBoundsException(
        "Indeces: " + Arrays.toString(positions) + ", Size: " + fDimension[0]);
  }

  @Override
  public int argSize() {
    return fDimension[0];
  }

  @Override
  public int size() {
    return fDimension[0] + 1;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr subList(int startPosition, int endPosition) {
    if (fDimension.length > 0 && startPosition >= 1 && endPosition <= fDimension[0] + 1
        && startPosition < endPosition) {
      SparseArrayExpr result = new SparseArrayExpr();
      result.fDefaultValue = fDefaultValue;
      Trie<int[], IExpr> newTrie = Config.TRIE_INT2EXPR_BUILDER.build();
      result.fData = newTrie;
      result.fDimension = new int[fDimension.length];
      System.arraycopy(fDimension, 0, result.fDimension, 0, fDimension.length);
      result.fDimension[0] = endPosition - startPosition;

      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        int[] oldKey = entry.getKey();
        int oldPos = oldKey[0];

        if (oldPos >= startPosition && oldPos < endPosition) {
          int newPos = oldPos - startPosition + 1;
          int[] newKey = Arrays.copyOf(oldKey, oldKey.length);
          newKey[0] = newPos;
          newTrie.put(newKey, entry.getValue());
        }
      }
      return result;
    }
    if (fDimension.length >= 1 && fDimension[0] == 1 && startPosition == endPosition) {
      return F.CEmptyList;
    }
    return super.subList(startPosition, endPosition);
  }

  /**
   * Test if the {@link IExpr#evalfNaN()} result <code>converted</code> signals that
   * <code>value</code> has no machine-sized <code>double</code> representation. A
   * {@link Double#NaN} which originates from a real number (for example
   * <code>F.num(Double.NaN)</code>) is a legal entry and not a conversion failure.
   */
  private static boolean isNotConvertible(IExpr value, double converted) {
    return Double.isNaN(converted) && !value.isReal();
  }

  /**
   * {@link #isNotConvertible(IExpr, double)} for an explicitly stored entry; prints the "mindet"
   * message if the entry is <code>Indeterminate</code>.
   */
  private static boolean isNotConvertibleEntry(IExpr value, double converted) {
    if (isNotConvertible(value, converted)) {
      if (value.isIndeterminate()) {
        // Input matrix contains an indeterminate entry.
        Errors.printMessage(S.SparseArray, "mindet", F.List());
      }
      return true;
    }
    return false;
  }

  /** {@inheritDoc} */
  @Override
  public double[][] toDoubleMatrix(boolean setMatrixFormat) {
    if (fDimension.length == 2 && fDimension[0] > 0 && fDimension[1] > 0) {
      double[][] result = new double[fDimension[0]][fDimension[1]];
      if (!fDefaultValue.isZero()) {
        double d = fDefaultValue.evalfNaN();
        if (isNotConvertible(fDefaultValue, d)) {
          return null;
        }
        for (int i = 0; i < fDimension[0]; i++) {
          for (int j = 0; j < fDimension[1]; j++) {
            result[i][j] = d;
          }
        }
      }
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        int[] key = entry.getKey();
        IExpr value = entry.getValue();
        double d = value.evalfNaN();
        if (isNotConvertibleEntry(value, d)) {
          return null;
        }
        result[key[0] - 1][key[1] - 1] = d;
      }
      return result;
    }
    return null;
  }

  /** {@inheritDoc} */
  @Override
  public double[] toDoubleVector() {
    if (fDimension.length == 1 && fDimension[0] > 0) {
      double[] result = new double[fDimension[0]];
      if (!fDefaultValue.isZero()) {
        double d = fDefaultValue.evalfNaN();
        if (isNotConvertible(fDefaultValue, d)) {
          return null;
        }
        for (int i = 0; i < result.length; i++) {
          result[i] = d;
        }
      }
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        int[] key = entry.getKey();
        IExpr value = entry.getValue();
        double d = value.evalfNaN();
        if (isNotConvertibleEntry(value, d)) {
          return null;
        }
        result[key[0] - 1] = d;
      }
      return result;
    }
    return null;
  }

  @Override
  public FieldMatrix<IExpr> toFieldMatrix(boolean copyArray) {
    if (fDimension.length == 2 && fDimension[0] > 0 && fDimension[1] > 0) {
      return new SparseExprMatrix(this, copyArray);
    }
    return null;
  }

  @Override
  public FieldVector<IExpr> toFieldVector(boolean copyArray) {
    if (fDimension.length == 1 && fDimension[0] > 0) {
      return new SparseExprVector(this, copyArray);
    }
    return null;
  }

  /** {@inheritDoc} */
  @Override
  public RealMatrix toRealMatrix() {
    if (fDimension.length == 2 && fDimension[0] > 0 && fDimension[1] > 0) {
      OpenMapRealMatrix result = new OpenMapRealMatrix(fDimension[0], fDimension[1]);
      if (!fDefaultValue.isZero()) {
        double d = fDefaultValue.evalfNaN();
        if (isNotConvertible(fDefaultValue, d)) {
          return null;
        }
        for (int i = 0; i < fDimension[0]; i++) {
          for (int j = 0; j < fDimension[1]; j++) {
            result.setEntry(i, j, d);
          }
        // CPD-OFF element-wise operators and rank specialisations
        }
      }
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        int[] key = entry.getKey();
        IExpr value = entry.getValue();
        double d = value.evalfNaN();
        if (isNotConvertibleEntry(value, d)) {
          return null;
        }
        result.setEntry(key[0] - 1, key[1] - 1, d);
        // CPD-ON
      }
      return result;
    }
    return null;
  }

  /** {@inheritDoc} */
  @Override
  public RealVector toRealVector() {
    if (fDimension.length == 1 && fDimension[0] > 0) {
      OpenMapRealVector result = new OpenMapRealVector(fDimension[0]);
      if (!fDefaultValue.isZero()) {
        double d = fDefaultValue.evalfNaN();
        if (isNotConvertible(fDefaultValue, d)) {
          return null;
        }
        for (int i = 0; i < fDimension[0]; i++) {
          result.setEntry(i, d);
        // CPD-OFF element-wise operators and rank specialisations
        }
      }
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        int[] key = entry.getKey();
        IExpr value = entry.getValue();
        double d = value.evalfNaN();
        if (isNotConvertibleEntry(value, d)) {
          return null;
        }
        result.setEntry(key[0] - 1, d);
        // CPD-ON
      }
      return result;
    }
    return null;
  }

  @Override
  public String toString() {
    StringBuilder buf = new StringBuilder();
    buf.append("SparseArray(Number of elements: ");
    buf.append(fData.size());
    buf.append(" Dimensions: {");
    for (int i = 0; i < fDimension.length; i++) {
      buf.append(fDimension[i]);
      if (i < fDimension.length - 1) {
        buf.append(",");
      }
    }
    buf.append("} Default value: ");
    buf.append(fDefaultValue.toString());
    buf.append(")");
    return buf.toString();
  }

  @Override
  public IExpr total(IExpr head) {
    long totalElements = totalSize(fDimension);

    if (head == S.Plus) {
      // Fast path: O(k) mathematical summation for ANY default value
      IASTAppendable plus = F.PlusAlloc(fData.size());
      for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
        plus.append(entry.getValue());
      }
      IExpr explicitSum = EvalEngine.get().evaluate(plus.oneIdentity(F.C0));

      if (fDefaultValue.isZero()) {
        return explicitSum;
      } else {
        long defaultCount = totalElements - fData.size();
        IExpr defaultSum = EvalEngine.get().evaluate(F.Times(F.ZZ(defaultCount), fDefaultValue));
        return EvalEngine.get().evaluate(F.Plus(explicitSum, defaultSum));
      }
    }

    // Slow path: Building a full dense AST for non-Plus operations
    if (totalElements > Config.MAX_AST_SIZE) {
      org.matheclipse.core.eval.exception.ASTElementLimitExceeded.throwIt(Config.MAX_AST_SIZE);
    }

    IASTAppendable result = F.ast(head, (int) totalElements);
    return totalAppendable(result);
  }

  /**
   * Append all elements of this array in row major order to <code>result</code>. The entries of the
   * internal {@link Trie} are iterated in lexicographic order, which is the same order, so that the
   * gaps between two entries are exactly the positions of the default value and no lookup per
   * element is necessary.
   */
  private IASTAppendable totalAppendable(IASTAppendable result) {
    long position = 0;
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      long entryPosition = rowMajorPosition(entry.getKey());
      for (; position < entryPosition; position++) {
        result.append(fDefaultValue);
      }
      result.append(entry.getValue());
      position++;
    }
    for (long total = totalSize(fDimension); position < total; position++) {
      result.append(fDefaultValue);
    }
    return result;
  }

  /**
   * The 0-based position of the 1-based <code>key</code> in the row major order of this array.
   */
  private long rowMajorPosition(int[] key) {
    long position = 0;
    for (int i = 0; i < key.length; i++) {
      position = position * fDimension[i] + (key[i] - 1);
    }
    return position;
  }

  /**
   * The entries for which the levels with the same number in <code>levels</code> have the same
   * index: the levels <code>{1,1}</code> give the main diagonal of a matrix.
   *
   * @param levels the 1-based level of the result for each level of this array
   * @param resultDimensions the dimensions of the result
   * @param function applied to the entries and the default value
   */
  public ISparseArray diagonal(int[] levels, int[] resultDimensions,
      Function<? super IExpr, ? extends IExpr> function) {
    final Trie<int[], IExpr> resultTrie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (Entry<int[], IExpr> entry : toData().entrySet()) {
      final int[] sequence = entry.getKey();
      final int[] position = new int[resultDimensions.length];
      boolean onDiagonal = true;
      for (int i = 0; i < levels.length && onDiagonal; i++) {
        final int level = levels[i] - 1;
        onDiagonal = position[level] == 0 || position[level] == sequence[i];
        position[level] = sequence[i];
      }
      if (onDiagonal) {
        resultTrie.put(position, function.apply(entry.getValue()));
      }
    }
    return new SparseArrayExpr(resultTrie, resultDimensions, function.apply(getDefaultValue()),
        false);
  }

  @Override
  public ISparseArray transpose(int[] permutation) {
    return transpose(permutation, x -> x);
  }

  @Override
  public ISparseArray transpose(final int[] permutation,
      Function<? super IExpr, ? extends IExpr> function) {
    int length = fDimension.length;
    for (int i = 0; i < permutation.length; i++) {
      if (permutation[i] > permutation.length || permutation[i] < 1) {
        return null;
      }
    }

    IAST permutationList = F.List(permutation);
    int[] dimensionsPermutated = CombinatoricUtil.permute(F.List(fDimension), permutationList);
    IAST range = IAST.range(fDimension.length + 1);
    int[] originalIndices = CombinatoricUtil.permute(range, permutationList);
    if (dimensionsPermutated == null || originalIndices == null) {
      return null;
    }

    final IExpr newDefault = function.apply(fDefaultValue);
    final Trie<int[], IExpr> resultTrie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : fData.nodeSet()) {
      final int[] key = entry.getKey();
      final int[] positions = new int[length];
      for (int i = 0; i < length; i++) {
        positions[i] = key[originalIndices[i] - 1];
      }
      resultTrie.put(positions, function.apply(entry.getValue()));
    }
    return new SparseArrayExpr(resultTrie, dimensionsPermutated, newDefault, false);
  }

  @Override
  public void writeExternal(ObjectOutput output) throws IOException {
    output.writeObject(fDefaultValue);
    output.writeInt(fDimension.length);
    for (int i = 0; i < fDimension.length; i++) {
      output.writeInt(fDimension[i]);
    }
    IAST rules = arrayRules();
    output.writeObject(rules);
  }
}
