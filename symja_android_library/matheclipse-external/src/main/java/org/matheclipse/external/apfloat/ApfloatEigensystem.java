package org.matheclipse.external.apfloat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.LongFunction;
import java.util.stream.IntStream;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApcomplexHelper;

/**
 * The eigenvalues and eigenvectors of a square matrix of arbitrary-precision numbers.
 *
 * <p>
 * The eigenvalues are the diagonal of the complex Schur form, see {@link ApfloatSchur}, the
 * eigenvector of a simple eigenvalue follows by back substitution in the triangular matrix. The
 * left and right eigenvectors give the condition of each eigenvalue, and with it a bound of its
 * error. As long as an error is larger than the last digit asked for, the decomposition is repeated
 * with more digits: the <code>m</code> computed values of an eigenvalue with one eigenvector lie on
 * a circle whose radius is the <code>m</code>-th root of the rounding error, so such an eigenvalue
 * needs <code>m</code> times the digits.
 *
 * <p>
 * A matrix which is block triangular in another order of its rows and columns is decomposed block by
 * block. An eigenvalue of several blocks is then a simple one of each of them, and a block of one
 * element is an exact eigenvalue.
 *
 * <p>
 * Values which can't be told apart in the precision of the matrix are one eigenvalue, their mean.
 * Its eigenvectors are an orthonormal basis of the null space of <code>a - value*1</code>; a zero
 * vector stands for each missing one.
 *
 * <p>
 * The eigenvalues of a triangular matrix are its diagonal elements as they are.
 */
public final class ApfloatEigensystem {

  /** The guard digits of the first decomposition. */
  private static final long GUARD_DIGITS = 10L;

  /** The largest number of decompositions; each has at most twice the digits of the one before. */
  private static final int MAX_DECOMPOSITIONS = 8;

  /**
   * The eigenvalues by decreasing absolute value, and the unit eigenvectors in the same order.
   *
   * @param vectors <code>null</code> if only the eigenvalues were asked for
   */
  public record Eigensystem(Apcomplex[] values, Apcomplex[][] vectors) {
  }

  private final Apcomplex[][] a;
  private final int n;
  /** Whether all the entries of the matrix are real. */
  private final boolean real;
  /** The digits of the results. */
  private final long precision;
  /** The working precision. */
  private final long digits;
  private final Runnable checkpoint;
  private final FixedPrecisionApcomplexHelper c;
  /** The Frobenius norm of the matrix. */
  private final Apfloat norm;

  /** The computed eigenvalues. */
  private final Apcomplex[] computed;
  /** The bounds of the rounding errors of the eigenvalues. */
  private final Apfloat[] error;
  /** The change of the eigenvalues by a change of the last digit of all the entries. */
  private final Apfloat[] uncertainty;
  /** The right eigenvectors, not normalized. */
  private final Apcomplex[][] right;

  private ApfloatEigensystem(Apcomplex[][] a, long precision, long digits, Runnable checkpoint) {
    this.a = a;
    this.n = a.length;
    this.precision = precision;
    this.digits = digits;
    this.checkpoint = checkpoint;
    this.c = new FixedPrecisionApcomplexHelper(digits);
    boolean isReal = true;
    Apfloat sum = Apfloat.ZERO;
    for (Apcomplex[] row : a) {
      for (Apcomplex x : row) {
        isReal &= x.imag().signum() == 0;
        sum = c.add(sum, c.norm(x)).real();
      }
    }
    this.real = isReal;
    this.norm = c.sqrt(sum).real();
    this.computed = new Apcomplex[n];
    this.error = new Apfloat[n];
    this.uncertainty = new Apfloat[n];
    this.right = new Apcomplex[n][];
  }

  /**
   * The eigenvalues, and if requested the eigenvectors, of a square matrix.
   *
   * @param matrix the entries of the matrix with a given number of digits
   * @param precision the precision of the entries and of the result
   * @param withVectors whether the eigenvectors are computed
   * @param checkpoint called in the long loops; it may throw to stop the computation, for a
   *        time limit
   * @return <code>null</code> if the iteration doesn't converge
   */
  public static Eigensystem decompose(LongFunction<Apcomplex[][]> matrix, long precision,
      boolean withVectors, Runnable checkpoint) {
    long digits = precision + GUARD_DIGITS;
    for (int i = 0; i < MAX_DECOMPOSITIONS; i++) {
      final ApfloatEigensystem system =
          new ApfloatEigensystem(matrix.apply(digits), precision, digits, checkpoint);
      if (system.isUpperTriangular()) {
        return system.triangular(system.a, false, withVectors);
      }
      final Apcomplex[][] reversed = system.reversed();
      if (reversed != null) {
        return system.triangular(reversed, true, withVectors);
      }
      if (!system.analyze()) {
        return null;
      }
      final long missing = system.missingDigits();
      if (missing == 0L) {
        return system.eigensystem(withVectors);
      }
      digits += Math.min(missing, digits);
    }
    return null;
  }

  private static boolean isZero(Apcomplex x) {
    return x.real().signum() == 0 && x.imag().signum() == 0;
  }

  private Apfloat abs(Apcomplex x) {
    return c.abs(x).real();
  }

  private Apfloat add(Apfloat x, Apfloat y) {
    return c.add(x, y).real();
  }

  private Apfloat mul(Apfloat x, Apfloat y) {
    return c.multiply(x, y).real();
  }

  /** <code>factor * 10^exponent * x</code>. */
  private Apfloat scaled(Apfloat x, long factor, long exponent) {
    return mul(x, new Apfloat(factor + "e" + exponent, digits));
  }

  private static Apfloat min(Apfloat x, Apfloat y) {
    return x.compareTo(y) <= 0 ? x : y;
  }

  private Apfloat length(Apcomplex[] vector) {
    Apfloat sum = Apfloat.ZERO;
    for (Apcomplex x : vector) {
      sum = add(sum, c.norm(x));
    }
    return c.sqrt(sum).real();
  }

  /**
   * Compute the eigenvalues with their errors and the eigenvectors.
   *
   * @return <code>false</code> if the iteration doesn't converge
   */
  private boolean analyze() {
    final List<int[]> blocks = diagonalBlocks();
    if (blocks.size() == 1) {
      final Apcomplex[][][] pt = ApfloatSchur.complexSchur(a, digits, checkpoint);
      if (pt == null) {
        return false;
      }
      analyze(pt[0], pt[1]);
      return true;
    }
    // the unitary matrix, which makes the block triangular matrix triangular
    final Apcomplex[][] p = new Apcomplex[n][n];
    for (Apcomplex[] row : p) {
      Arrays.fill(row, Apcomplex.ZERO);
    }
    int start = 0;
    for (int[] block : blocks) {
      final int size = block.length;
      final Apcomplex[][] entries = new Apcomplex[size][size];
      for (int i = 0; i < size; i++) {
        for (int j = 0; j < size; j++) {
          entries[i][j] = a[block[i]][block[j]];
        }
      }
      if (size == 1) {
        p[block[0]][start] = Apcomplex.ONE;
        computed[start] = entries[0][0];
        error[start] = Apfloat.ZERO;
        uncertainty[start] = scaled(abs(entries[0][0]), 5L, -precision);
      } else {
        final ApfloatEigensystem system =
            new ApfloatEigensystem(entries, precision, digits, checkpoint);
        final Apcomplex[][][] pt = ApfloatSchur.complexSchur(entries, digits, checkpoint);
        if (pt == null) {
          return false;
        }
        system.analyze(pt[0], pt[1]);
        for (int i = 0; i < size; i++) {
          System.arraycopy(pt[0][i], 0, p[block[i]], start, size);
        }
        System.arraycopy(system.computed, 0, computed, start, size);
        System.arraycopy(system.error, 0, error, start, size);
        System.arraycopy(system.uncertainty, 0, uncertainty, start, size);
      }
      start += size;
    }
    final Apcomplex[][] t = triangularForm(p);
    final Apfloat smallest = scaled(norm, 1L, 3L - digits);
    for (int k = 0; k < n; k++) {
      checkpoint.run();
      right[k] = transformed(p, backSubstitution(t, k, smallest), k);
    }
    return true;
  }

  /**
   * The upper triangular matrix <code>ConjugateTranspose(p) . a . p</code> with the computed
   * eigenvalues as its diagonal.
   */
  private Apcomplex[][] triangularForm(Apcomplex[][] p) {
    final Apcomplex[][] t = new Apcomplex[n][n];
    for (int j = 0; j < n; j++) {
      checkpoint.run();
      final Apcomplex[] column = new Apcomplex[n];
      for (int i = 0; i < n; i++) {
        Apcomplex sum = Apcomplex.ZERO;
        for (int k = 0; k < n; k++) {
          if (!isZero(a[i][k]) && !isZero(p[k][j])) {
            sum = c.add(sum, c.multiply(a[i][k], p[k][j]));
          }
        }
        column[i] = sum;
      }
      for (int i = 0; i < n; i++) {
        Apcomplex sum = Apcomplex.ZERO;
        for (int k = 0; i < j && k < n; k++) {
          if (!isZero(column[k]) && !isZero(p[k][i])) {
            sum = c.add(sum, c.multiply(c.conj(p[k][i]), column[k]));
          }
        }
        t[i][j] = i == j ? computed[i] : sum;
      }
    }
    return t;
  }

  /**
   * The indices of the rows and columns of the diagonal blocks, which can't be split further, of
   * the matrix as a block upper triangular one: the strongly connected components of the graph with
   * an edge for each non-zero element, each one before the components it leads to.
   */
  private List<int[]> diagonalBlocks() {
    final boolean[][] reachable = new boolean[n][n];
    for (int i = 0; i < n; i++) {
      final int[] stack = new int[n];
      int size = 1;
      stack[0] = i;
      reachable[i][i] = true;
      while (size > 0) {
        final int k = stack[--size];
        for (int j = 0; j < n; j++) {
          if (!reachable[i][j] && !isZero(a[k][j])) {
            reachable[i][j] = true;
            stack[size++] = j;
          }
        }
      }
    }
    final List<int[]> blocks = new ArrayList<int[]>();
    final int[] counts = new int[n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        counts[i] += reachable[i][j] ? 1 : 0;
      }
    }
    // a component reaches more elements than the ones it leads to
    for (int count = n; count > 0; count--) {
      for (int i = 0; i < n; i++) {
        final int first = i;
        final int[] block = IntStream.range(0, n)
            .filter(j -> reachable[first][j] && reachable[j][first]).toArray();
        if (counts[i] == count && block[0] == i) {
          blocks.add(block);
        }
      }
    }
    return blocks;
  }

  /** The eigenvector of the diagonal element <code>k</code> of the triangular matrix. */
  private Apcomplex[] backSubstitution(Apcomplex[][] t, int k, Apfloat smallest) {
    final Apcomplex[] x = new Apcomplex[n];
    Arrays.fill(x, Apcomplex.ZERO);
    x[k] = Apcomplex.ONE;
    for (int i = k - 1; i >= 0; i--) {
      Apcomplex sum = Apcomplex.ZERO;
      for (int j = i + 1; j <= k; j++) {
        sum = c.add(sum, c.multiply(t[i][j], x[j]));
      }
      x[i] = c.divide(sum, difference(t[k][k], t[i][i], smallest));
    }
    return x;
  }

  /** The product of <code>p</code> with a vector which is zero behind the position <code>k</code>. */
  private Apcomplex[] transformed(Apcomplex[][] p, Apcomplex[] x, int k) {
    final Apcomplex[] v = new Apcomplex[n];
    for (int i = 0; i < n; i++) {
      Apcomplex sum = Apcomplex.ZERO;
      for (int j = 0; j <= k; j++) {
        sum = c.add(sum, c.multiply(p[i][j], x[j]));
      }
      v[i] = sum;
    }
    return v;
  }

  /**
   * The error and the eigenvector of each diagonal element of the Schur form
   * <code>a == p . t . ConjugateTranspose(p)</code>. The left eigenvector is scaled, so that its
   * product with the right one is <code>1</code>.
   */
  private void analyze(Apcomplex[][] p, Apcomplex[][] t) {
    // stands for the difference of two eigenvalues which agree in all their digits
    final Apfloat smallest = scaled(norm, 1L, 3L - digits);
    final Apfloat rounding = scaled(norm, n, 3L - digits);
    for (int k = 0; k < n; k++) {
      checkpoint.run();
      final Apcomplex value = t[k][k];
      computed[k] = value;
      final Apcomplex[] x = backSubstitution(t, k, smallest);
      final Apcomplex[] y = new Apcomplex[n];
      Arrays.fill(y, Apcomplex.ZERO);
      y[k] = Apcomplex.ONE;
      for (int j = k + 1; j < n; j++) {
        Apcomplex sum = Apcomplex.ZERO;
        for (int i = k; i < j; i++) {
          sum = c.add(sum, c.multiply(y[i], t[i][j]));
        }
        y[j] = c.divide(sum, difference(value, t[j][j], smallest));
      }
      final Apfloat scatter = scatter(t, k);
      error[k] = mul(rounding, mul(length(x), length(y)));
      if (scatter != null) {
        // an accidentally small difference of two values doesn't give a larger error
        error[k] = min(error[k], scatter);
      }
      final Apcomplex[] v = transformed(p, x, k);
      final Apfloat[] absV = new Apfloat[n];
      final Apfloat[] absW = new Apfloat[n];
      for (int i = 0; i < n; i++) {
        Apcomplex sumW = Apcomplex.ZERO;
        for (int j = k; j < n; j++) {
          sumW = c.add(sumW, c.multiply(y[j], c.conj(p[i][j])));
        }
        absV[i] = abs(v[i]);
        absW[i] = abs(sumW);
      }
      Apfloat sum = Apfloat.ZERO;
      for (int i = 0; i < n; i++) {
        Apfloat row = Apfloat.ZERO;
        for (int j = 0; j < n; j++) {
          if (!isZero(a[i][j])) {
            row = add(row, mul(abs(a[i][j]), absV[j]));
          }
        }
        sum = add(sum, mul(absW[i], row));
      }
      uncertainty[k] = scaled(sum, 5L, -precision);
      right[k] = v;
    }
  }

  /**
   * The largest error of the diagonal element <code>k</code> of <code>t</code> as one of the
   * <code>m</code> computed values of a multiple eigenvalue: about the <code>m</code>-th root of
   * the relative rounding error, for the largest <code>m</code> with <code>m</code> values in that
   * distance.
   *
   * @return <code>null</code> if no other value is that close
   */
  private Apfloat scatter(Apcomplex[][] t, int k) {
    final Apfloat[] distances = new Apfloat[n];
    for (int i = 0; i < n; i++) {
      distances[i] = abs(c.subtract(t[i][i], t[k][k]));
    }
    Arrays.sort(distances);
    for (int m = n; m > 1; m--) {
      final Apfloat scatter = scaled(norm, 1L, 2L - (digits - 3L) / m);
      if (distances[m - 1].compareTo(scatter) <= 0) {
        return scatter;
      }
    }
    return null;
  }

  private Apcomplex difference(Apcomplex x, Apcomplex y, Apfloat smallest) {
    final Apcomplex difference = c.subtract(x, y);
    return abs(difference).compareTo(smallest) < 0 ? smallest : difference;
  }

  /** The absolute value up to which the eigenvalue <code>k</code> is zero. */
  private Apfloat zeroTolerance(int k) {
    return ApfloatArrays.max(min(uncertainty[k], scaled(norm, 1L, 1L - precision)),
        scaled(norm, 1L, -2L * precision));
  }

  private boolean isZeroValue(int k) {
    return add(abs(computed[k]), error[k]).compareTo(zeroTolerance(k)) <= 0;
  }

  /**
   * The digits which the working precision lacks for eigenvalues with {@link #precision} digits.
   *
   * @return <code>0</code> if the eigenvalues are accurate
   */
  private long missingDigits() {
    long missing = 0L;
    int[] group = null;
    for (int k = 0; k < n; k++) {
      final Apfloat size = abs(computed[k]);
      final Apfloat lastDigit = scaled(size, 1L, -precision);
      if (isZeroValue(k) || error[k].compareTo(lastDigit) <= 0) {
        continue;
      }
      if (group == null) {
        group = groups(false);
      }
      int members = 0;
      for (int g : group) {
        if (g == group[k]) {
          members++;
        }
      }
      final Apfloat target = size.compareTo(error[k]) <= 0 ? zeroTolerance(k) : lastDigit;
      missing = Math.max(missing, members * Math.max(1L, error[k].scale() - target.scale() + 2L));
    }
    return missing;
  }

  /**
   * The index of the first member of the group of each eigenvalue. Eigenvalues are in one group, if
   * their difference is not larger than their errors, directly or by way of other eigenvalues.
   *
   * @param uncertain differences up to the {@link #uncertainty} join a group too
   */
  private int[] groups(boolean uncertain) {
    final int[] group = new int[n];
    for (int i = 0; i < n; i++) {
      group[i] = i;
      for (int j = 0; j < i; j++) {
        if (group[i] != group[j] && isSame(i, j, uncertain)) {
          final int from = Math.max(group[i], group[j]);
          final int to = Math.min(group[i], group[j]);
          for (int k = 0; k <= i; k++) {
            if (group[k] == from) {
              group[k] = to;
            }
          }
        }
      }
    }
    return group;
  }

  private boolean isSame(int i, int j, boolean uncertain) {
    Apfloat tolerance = add(error[i], error[j]);
    if (uncertain) {
      if (isZeroValue(i) || isZeroValue(j)) {
        return isZeroValue(i) && isZeroValue(j);
      }
      tolerance = add(tolerance, min(add(uncertainty[i], uncertainty[j]),
          scaled(abs(computed[i]), 1L, 1L - precision)));
    }
    return abs(c.subtract(computed[i], computed[j])).compareTo(tolerance) <= 0;
  }

  /** The result of accurate eigenvalues. */
  private Eigensystem eigensystem(boolean withVectors) {
    final boolean hermitian = isHermitian();
    final int[] group = groups(true);
    final Apcomplex[] values = new Apcomplex[n];
    final Apcomplex[][] vectors = withVectors ? new Apcomplex[n][] : null;
    for (int first = 0; first < n; first++) {
      if (group[first] != first) {
        continue;
      }
      checkpoint.run();
      final List<Integer> members = new ArrayList<Integer>();
      Apcomplex mean = Apcomplex.ZERO;
      Apfloat tolerance = Apfloat.ZERO;
      for (int k = first; k < n; k++) {
        if (group[k] == first) {
          members.add(k);
          mean = c.add(mean, computed[k]);
          tolerance = ApfloatArrays.max(tolerance, add(error[k],
              min(uncertainty[k], scaled(abs(computed[k]), 1L, 1L - precision))));
        }
      }
      mean = isZeroValue(first) ? Apcomplex.ZERO
          : chop(c.divide(mean, new Apfloat(members.size(), digits)), tolerance);
      if (hermitian) {
        mean = mean.real();
      }
      Apcomplex[][] basis = null;
      if (withVectors) {
        basis = members.size() == 1 ? new Apcomplex[][] {unitVector(right[first])}
            : nullSpace(mean, members.size());
        if (real && mean.imag().signum() == 0) {
          for (Apcomplex[] vector : basis) {
            for (int i = 0; i < n; i++) {
              vector[i] = vector[i].real();
            }
          }
        }
      }
      for (int i = 0; i < members.size(); i++) {
        values[members.get(i)] = mean;
        if (withVectors) {
          vectors[members.get(i)] = basis[i];
        }
      }
    }
    if (real) {
      conjugatePairs(values, vectors);
    }
    return ordered(values, vectors, real);
  }

  /** The number with a real or imaginary part up to <code>tolerance</code> replaced by zero. */
  private static Apcomplex chop(Apcomplex x, Apfloat tolerance) {
    final Apfloat re = x.real();
    final Apfloat im = x.imag();
    final Apfloat least = tolerance.negate();
    final boolean noRe = re.compareTo(tolerance) <= 0 && re.compareTo(least) >= 0;
    final boolean noIm = im.compareTo(tolerance) <= 0 && im.compareTo(least) >= 0;
    return noRe || noIm ? new Apcomplex(noRe ? Apfloat.ZERO : re, noIm ? Apfloat.ZERO : im) : x;
  }

  /**
   * The eigenvalues of a real matrix with a negative imaginary part, and their eigenvectors, are
   * the conjugates of the ones with a positive imaginary part.
   */
  private void conjugatePairs(Apcomplex[] values, Apcomplex[][] vectors) {
    final boolean[] used = new boolean[n];
    for (int k = 0; k < n; k++) {
      if (values[k].imag().signum() <= 0) {
        continue;
      }
      final Apcomplex conjugate = c.conj(values[k]);
      int nearest = -1;
      Apfloat distance = null;
      for (int j = 0; j < n; j++) {
        if (!used[j] && values[j].imag().signum() < 0) {
          final Apfloat d = abs(c.subtract(computed[j], conjugate));
          if (distance == null || d.compareTo(distance) < 0) {
            distance = d;
            nearest = j;
          }
        }
      }
      if (nearest < 0) {
        continue;
      }
      used[nearest] = true;
      values[nearest] = conjugate;
      if (vectors != null) {
        final Apcomplex[] vector = new Apcomplex[n];
        for (int i = 0; i < n; i++) {
          vector[i] = c.conj(vectors[k][i]);
        }
        vectors[nearest] = vector;
      }
    }
  }

  private boolean isHermitian() {
    for (int i = 0; i < n; i++) {
      for (int j = i; j < n; j++) {
        if (!a[i][j].equals(a[j][i].conj())) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * The vector of the norm <code>1</code> whose first component of the largest absolute value is
   * positive. Components below the last digit are zero.
   */
  private Apcomplex[] unitVector(Apcomplex[] vector) {
    final Apfloat length = length(vector);
    Apfloat largest = Apfloat.ZERO;
    final Apfloat[] sizes = new Apfloat[n];
    for (int i = 0; i < n; i++) {
      sizes[i] = abs(vector[i]);
      largest = ApfloatArrays.max(largest, sizes[i]);
    }
    int k = 0;
    while (add(sizes[k], scaled(largest, 1L, -8L)).compareTo(largest) < 0) {
      k++;
    }
    final Apcomplex factor = c.divide(c.conj(vector[k]), mul(sizes[k], length));
    final Apfloat lastDigit = scaled(Apfloat.ONE, 1L, -precision);
    final Apcomplex[] result = new Apcomplex[n];
    for (int i = 0; i < n; i++) {
      result[i] = i == k ? c.divide(sizes[k], length).real()
          : chop(c.multiply(vector[i], factor), lastDigit);
    }
    return result;
  }

  /**
   * The orthonormal basis of the null space of <code>a - value*1</code> by an elimination with
   * complete pivoting, followed by zero vectors up to <code>count</code> vectors. The rows are
   * scaled to the largest entry <code>1</code> before, the null space has at least one and at most
   * <code>count</code> dimensions.
   */
  private Apcomplex[][] nullSpace(Apcomplex value, int count) {
    final Apcomplex[][] m = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      Apfloat largest = Apfloat.ZERO;
      for (int j = 0; j < n; j++) {
        m[i][j] = i == j ? c.subtract(a[i][j], value) : a[i][j];
        largest = ApfloatArrays.max(largest, abs(a[i][j]));
      }
      largest = ApfloatArrays.max(largest, abs(value));
      if (largest.signum() != 0) {
        for (int j = 0; j < n; j++) {
          m[i][j] = c.divide(m[i][j], largest);
        }
      }
    }
    final Apfloat tolerance = scaled(Apfloat.ONE, n, 1L - precision);
    final int[] columns = new int[n];
    for (int j = 0; j < n; j++) {
      columns[j] = j;
    }
    int rank = 0;
    for (; rank < n - 1; rank++) {
      checkpoint.run();
      int row = rank;
      int column = rank;
      Apfloat pivot = Apfloat.ZERO;
      for (int i = rank; i < n; i++) {
        for (int j = rank; j < n; j++) {
          final Apfloat size = abs(m[i][columns[j]]);
          if (size.compareTo(pivot) > 0) {
            pivot = size;
            row = i;
            column = j;
          }
        }
      }
      if (pivot.signum() == 0 || n - rank <= count && pivot.compareTo(tolerance) <= 0) {
        break;
      }
      final Apcomplex[] pivotRow = m[row];
      m[row] = m[rank];
      m[rank] = pivotRow;
      final int pivotColumn = columns[column];
      System.arraycopy(columns, rank, columns, rank + 1, column - rank);
      columns[rank] = pivotColumn;
      for (int i = 0; i < n; i++) {
        if (i == rank || isZero(m[i][pivotColumn])) {
          continue;
        }
        final Apcomplex factor = c.divide(m[i][pivotColumn], pivotRow[pivotColumn]);
        for (int j = rank + 1; j < n; j++) {
          m[i][columns[j]] =
              c.subtract(m[i][columns[j]], c.multiply(factor, pivotRow[columns[j]]));
        }
        m[i][pivotColumn] = Apcomplex.ZERO;
      }
    }
    final Apcomplex[][] basis = new Apcomplex[count][n];
    final Apcomplex[][] unrotated = new Apcomplex[count][];
    for (int k = 0; k < count; k++) {
      Arrays.fill(basis[k], Apcomplex.ZERO);
      if (rank + k >= n) {
        continue;
      }
      final Apcomplex[] vector = basis[k].clone();
      vector[columns[rank + k]] = Apcomplex.ONE;
      for (int i = 0; i < rank; i++) {
        vector[columns[i]] =
            c.divide(m[i][columns[rank + k]], m[i][columns[i]]).negate();
      }
      // twice, which removes the cancellation errors of the first time
      for (int pass = 0; pass < 2; pass++) {
        for (int j = 0; j < k; j++) {
          Apcomplex product = Apcomplex.ZERO;
          for (int i = 0; i < n; i++) {
            product = c.add(product, c.multiply(c.conj(unrotated[j][i]), vector[i]));
          }
          for (int i = 0; i < n; i++) {
            vector[i] = c.subtract(vector[i], c.multiply(product, unrotated[j][i]));
          }
        }
      }
      final Apfloat length = length(vector);
      for (int i = 0; i < n; i++) {
        vector[i] = c.divide(vector[i], length);
      }
      unrotated[k] = vector;
      basis[k] = unitVector(vector);
    }
    return basis;
  }

  private boolean isUpperTriangular() {
    for (int i = 1; i < n; i++) {
      for (int j = 0; j < i; j++) {
        if (!isZero(a[i][j])) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * The lower triangular matrix with its rows and columns in the reversed order, which is upper
   * triangular.
   *
   * @return <code>null</code> if the matrix isn't lower triangular
   */
  private Apcomplex[][] reversed() {
    final Apcomplex[][] result = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        if (j > i && !isZero(a[i][j])) {
          return null;
        }
        result[n - 1 - i][n - 1 - j] = a[i][j];
      }
    }
    return result;
  }

  /**
   * The eigensystem of the upper triangular matrix <code>t</code>. The eigenvector of the diagonal
   * element at position <code>k</code> has a positive component there, zeros below, and the rest
   * by substitution. A substitution which divides a non-zero value by <code>0</code> gives a zero
   * vector, which comes after the other vectors of the same eigenvalue. If the null space has more
   * dimensions than the substitution finds vectors, its basis replaces them.
   *
   * @param reversed <code>t</code> is the reversed matrix
   */
  private Eigensystem triangular(Apcomplex[][] t, boolean reversed, boolean withVectors) {
    final Apcomplex[] values = new Apcomplex[n];
    final Apcomplex[][] vectors = withVectors ? new Apcomplex[n][] : null;
    for (int position = 0; position < n; position++) {
      final int k = reversed ? n - 1 - position : position;
      values[position] = t[k][k];
      if (withVectors) {
        checkpoint.run();
        final Apcomplex[] x = substitution(t, k);
        vectors[position] = new Apcomplex[n];
        for (int i = 0; i < n; i++) {
          vectors[position][i] = x[reversed ? n - 1 - i : i];
        }
      }
    }
    if (withVectors) {
      completeVectors(values, vectors);
    }
    return ordered(values, vectors, real || !isHermitian());
  }

  /** Replace the vectors of an eigenvalue by the basis of its null space, if that has more. */
  private void completeVectors(Apcomplex[] values, Apcomplex[][] vectors) {
    for (int k = 0; k < n; k++) {
      final List<Integer> members = new ArrayList<Integer>();
      int zeros = 0;
      for (int i = 0; i < n; i++) {
        if (values[i].equals(values[k])) {
          members.add(i);
          zeros += isZeroVector(vectors[i]) ? 1 : 0;
        }
      }
      if (members.get(0) != k || zeros == 0 || members.size() < 3) {
        continue;
      }
      final Apcomplex[][] basis = nullSpace(values[k], members.size());
      if (!isZeroVector(basis[members.size() - zeros])) {
        for (int i = 0; i < basis.length; i++) {
          vectors[members.get(i)] = basis[i];
        }
      }
    }
  }

  private Apcomplex[] substitution(Apcomplex[][] t, int k) {
    final Apcomplex[] x = new Apcomplex[n];
    Arrays.fill(x, Apcomplex.ZERO);
    x[k] = Apcomplex.ONE;
    for (int i = k - 1; i >= 0; i--) {
      Apcomplex sum = Apcomplex.ZERO;
      Apfloat size = Apfloat.ZERO;
      for (int j = i + 1; j <= k; j++) {
        if (!isZero(x[j]) && !isZero(t[i][j])) {
          final Apcomplex product = c.multiply(t[i][j], x[j]);
          sum = c.add(sum, product);
          size = add(size, abs(product));
        }
      }
      if (abs(sum).compareTo(scaled(size, 5L, -precision)) <= 0) {
        continue;
      }
      if (t[i][i].equals(t[k][k])) {
        Arrays.fill(x, Apcomplex.ZERO);
        return x;
      }
      x[i] = c.divide(sum, c.subtract(t[k][k], t[i][i]));
    }
    final Apfloat length = length(x);
    for (int i = 0; i <= k; i++) {
      x[i] = c.divide(x[i], length);
    }
    return x;
  }

  /**
   * The eigenvalues by decreasing absolute value. Among equal absolute values:
   * <ul>
   * <li>for <code>nonRealFirst</code> a non-real value comes before a real one, then the smaller
   * real part and then the larger imaginary part first,
   * <li>otherwise the smaller imaginary part and then the smaller real part comes first.
   * </ul>
   * The zero vectors of an eigenvalue come last.
   */
  private Eigensystem ordered(Apcomplex[] values, Apcomplex[][] vectors, boolean nonRealFirst) {
    final Apfloat[] sizes = new Apfloat[n];
    for (int i = 0; i < n; i++) {
      sizes[i] = abs(values[i]);
    }
    // a stable insertion sort: comparisons with a tolerance aren't transitive
    final int[] order = new int[n];
    for (int i = 0; i < n; i++) {
      int j = i;
      while (j > 0 && precedes(values, sizes, vectors, i, order[j - 1], nonRealFirst)) {
        order[j] = order[j - 1];
        j--;
      }
      order[j] = i;
    }
    final Apcomplex[] sortedValues = new Apcomplex[n];
    final Apcomplex[][] sortedVectors = vectors == null ? null : new Apcomplex[n][];
    for (int i = 0; i < n; i++) {
      sortedValues[i] = values[order[i]];
      if (vectors != null) {
        sortedVectors[i] = vectors[order[i]];
      }
    }
    return new Eigensystem(sortedValues, sortedVectors);
  }

  private boolean precedes(Apcomplex[] values, Apfloat[] sizes, Apcomplex[][] vectors, int i,
      int j, boolean nonRealFirst) {
    final Apcomplex x = values[i];
    final Apcomplex y = values[j];
    if (x.equals(y)) {
      return vectors != null && isZeroVector(vectors[j]) && !isZeroVector(vectors[i]);
    }
    final Apfloat tolerance = scaled(sizes[i], 1L, 1L - precision);
    int compare = compare(sizes[j], sizes[i], tolerance);
    if (compare == 0) {
      final int re = compare(x.real(), y.real(), tolerance);
      final int im = compare(x.imag(), y.imag(), tolerance);
      if (nonRealFirst) {
        final boolean realX = x.imag().signum() == 0;
        final boolean realY = y.imag().signum() == 0;
        compare = realX != realY ? (realX ? 1 : -1) : re != 0 ? re : -im;
      } else {
        compare = im != 0 ? im : re;
      }
    }
    return compare < 0;
  }

  private int compare(Apfloat x, Apfloat y, Apfloat tolerance) {
    final Apfloat difference = c.subtract(x, y).real();
    return abs(difference).compareTo(tolerance) <= 0 ? 0 : difference.signum();
  }

  private static boolean isZeroVector(Apcomplex[] vector) {
    for (Apcomplex x : vector) {
      if (!isZero(x)) {
        return false;
      }
    }
    return true;
  }
}
