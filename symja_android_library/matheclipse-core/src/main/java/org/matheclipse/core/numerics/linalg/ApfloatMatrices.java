package org.matheclipse.core.numerics.linalg;

import java.util.Random;
import java.util.function.UnaryOperator;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractMatrix1Expr;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatArrays;
import org.matheclipse.external.apfloat.ApfloatEigensystem;
import org.matheclipse.external.apfloat.ApfloatMatrixMath;
import org.matheclipse.external.apfloat.ApfloatSVD;
import org.matheclipse.external.apfloat.ApfloatSchur;

/**
 * Matrices of arbitrary-precision numbers: their spectral quantities in the precision of
 * their entries, not in machine precision.
 */
public final class ApfloatMatrices {

  /** The guard digits of the arithmetic. */
  private static final long GUARD_DIGITS = 10L;

  /** The time limit check of the long loops of the arbitrary-precision algorithms. */
  private static final Runnable CHECKPOINT = () -> EvalEngine.get().checkTimeLimit();

  private ApfloatMatrices() {}

  /**
   * The least precision of the arbitrary-precision numbers of a real matrix which has no machine
   * number.
   *
   * @return <code>-1</code> if the matrix isn't such a matrix
   */
  public static long precision(IExpr matrix) {
    return leastPrecision(matrix, false, false);
  }

  /**
   * The least precision of the arbitrary-precision numbers of a matrix of exact and inexact
   * numbers, real ones or also complex ones, which has no machine number.
   *
   * @param complex whether complex entries are allowed
   * @param constants whether exact numeric expressions like <code>Pi</code> or <code>Sqrt(2)</code>
   *        are allowed
   * @return <code>-1</code> if the matrix isn't such a matrix
   */
  private static long leastPrecision(IExpr matrix, boolean complex, boolean constants) {
    int[] dim = matrix.isMatrix(false);
    if (dim == null || dim[0] == 0 || dim[1] == 0
        || !AbstractMatrix1Expr.hasArbitraryPrecisionNumber(matrix)) {
      return -1L;
    }
    long precision = Long.MAX_VALUE;
    IAST rows = (IAST) matrix.normal(false);
    for (IExpr row : rows) {
      for (IExpr entry : (IAST) row) {
        if (entry instanceof ApfloatNum || complex && entry instanceof ApcomplexNum) {
          precision = Math.min(precision, ((INumber) entry).apcomplexValue().precision());
        } else if (!entry.isRational() && !(complex && entry instanceof IComplex)
            && !(constants && !entry.isNumber() && entry.isNumericFunction(false))) {
          return -1L;
        }
      }
    }
    return precision == Long.MAX_VALUE ? -1L : precision;
  }

  /** The entries of a real matrix, see {@link #precision(IExpr)}, with <code>digits</code> digits. */
  private static Apfloat[][] toApfloat(IExpr matrix, long digits) {
    IAST rows = (IAST) matrix.normal(false);
    Apfloat[][] a = new Apfloat[rows.argSize()][];
    for (int i = 1; i < rows.size(); i++) {
      IAST row = (IAST) rows.get(i);
      a[i - 1] = new Apfloat[row.argSize()];
      for (int j = 1; j < row.size(); j++) {
        IExpr entry = row.get(j);
        if (!(entry instanceof ApfloatNum)) {
          entry = EvalEngine.get().evalN(entry, digits);
        }
        if (!(entry instanceof IReal)) {
          return null;
        }
        a[i - 1][j - 1] = ((IReal) entry).apfloatValue().precision(digits);
      }
    }
    return a;
  }

  /**
   * The largest singular value of a real matrix of arbitrary-precision numbers, in the least
   * precision of its entries: the power iteration on <code>Transpose(a) . a</code> from the machine
   * singular vector costs <code>O(m n)</code> per step. The error left is estimated from the rate
   * of the last changes; a slow rate falls back to all the eigenvalues of
   * <code>Transpose(a) . a</code>.
   *
   * @return {@link F#NIL} if it isn't such a matrix
   */
  public static @AllowNIL IExpr largestSingularValue(IExpr matrix) {
    final long precision = precision(matrix);
    if (precision < 0) {
      return F.NIL;
    }
    final long digits = precision + GUARD_DIGITS;
    final Apfloat[][] a = toApfloat(matrix, digits);
    if (a == null) {
      return F.NIL;
    }
    final Apfloat largest = ApfloatMatrixMath.largestSingularValue(a, machineSingularVector(a),
        precision, digits, CHECKPOINT);
    if (largest != null) {
      return F.num(largest);
    }
    // a matrix of tiny numbers, or a slow rate: all the singular values
    IAST all = singularValues(matrix, true);
    return all.isPresent() ? all.arg1() : F.NIL;
  }

  /**
   * The right singular vector of the largest singular value of the machine matrix of
   * <code>a</code>, or a vector of ones if the machine decomposition fails.
   */
  private static double[] machineSingularVector(Apfloat[][] a) {
    final int columns = a[0].length;
    double[] ones = new double[columns];
    java.util.Arrays.fill(ones, 1.0);
    try {
      double[][] d = new double[a.length][columns];
      for (int i = 0; i < a.length; i++) {
        for (int j = 0; j < columns; j++) {
          d[i][j] = a[i][j].doubleValue();
        }
      }
      org.hipparchus.linear.SingularValueDecomposition svd =
          new org.hipparchus.linear.SingularValueDecomposition(
              new org.hipparchus.linear.Array2DRowRealMatrix(d, false));
      double[] v = svd.getV().getColumn(0);
      for (double x : v) {
        if (!Double.isFinite(x)) {
          return ones;
        }
      }
      return v;
    } catch (RuntimeException rex) {
      return ones;
    }
  }

  /**
   * Whether <code>matrix</code> is a square matrix of arbitrary-precision numbers, exact numbers
   * and numeric constants, real or complex, with at least one arbitrary-precision number and no
   * machine number.
   */
  public static boolean isSquareMatrix(IExpr matrix) {
    final int[] dim = matrix.isMatrix(false);
    return dim != null && dim[0] == dim[1] && leastPrecision(matrix, true, true) >= 0;
  }

  /**
   * The eigenvalues and the unit eigenvectors <code>{values, vectors}</code> of a real or complex
   * square matrix of arbitrary-precision numbers in the least precision of its entries, by
   * decreasing absolute value, see {@link ApfloatEigensystem}.
   *
   * @param withVectors whether the eigenvectors are needed; without them the second list is empty
   * @param head the symbol of the message for an iteration which doesn't converge
   * @return {@link F#NIL} if it isn't such a matrix or the iteration doesn't converge
   */
  public static @AllowNIL IAST eigensystem(IExpr matrix, boolean withVectors, ISymbol head) {
    if (!isSquareMatrix(matrix)) {
      return F.NIL;
    }
    final long precision = leastPrecision(matrix, true, true);
    if (toApcomplex(matrix, precision) == null) {
      return F.NIL;
    }
    final ApfloatEigensystem.Eigensystem system = ApfloatEigensystem
        .decompose(digits -> toApcomplex(matrix, digits), precision, withVectors, CHECKPOINT);
    if (system == null) {
      // The iteration for the eigenvalues of the matrix `1` did not converge.
      return Errors.printMessage(head, "eigcnv", F.List(matrix), EvalEngine.get());
    }
    final Apcomplex[][] vectors = system.vectors();
    return F.List(toList(system.values(), precision), vectors == null ? F.CEmptyList
        : F.mapRange(0, vectors.length, i -> toList(vectors[i], precision)));
  }

  /** The decimal digits which represent a machine number. */
  private static final long MACHINE_DIGITS = 17L;

  /** The eigenvalues of a machine matrix and the eigenvectors in the same order. */
  public record MachineEigensystem(org.hipparchus.complex.Complex[] values,
      org.hipparchus.complex.Complex[][] vectors) {
  }

  /** The exact values of the entries of a square machine matrix with a given precision. */
  private static Apcomplex[][] exactEntries(org.hipparchus.complex.Complex[][] matrix,
      long digits) {
    final Apcomplex[][] a = new Apcomplex[matrix.length][matrix.length];
    for (int i = 0; i < matrix.length; i++) {
      for (int j = 0; j < matrix.length; j++) {
        a[i][j] = ApfloatArrays.exactValue(matrix[i][j].getReal(), matrix[i][j].getImaginary(),
            digits);
      }
    }
    return a;
  }

  /**
   * The eigenvalues and the unit eigenvectors of a square machine matrix, computed from the exact
   * values of its entries with more digits and rounded to machine numbers, see
   * {@link ApfloatEigensystem}. It is the fallback for the matrices whose eigenvectors the machine
   * iterations don't find.
   *
   * @return <code>null</code> if an entry is infinite or indeterminate, or if the iteration doesn't
   *         converge
   */
  public static MachineEigensystem machineEigensystem(
      org.hipparchus.complex.Complex[][] matrix) {
    for (org.hipparchus.complex.Complex[] row : matrix) {
      for (org.hipparchus.complex.Complex z : row) {
        if (!Double.isFinite(z.getReal()) || !Double.isFinite(z.getImaginary())) {
          return null;
        }
      }
    }
    final int n = matrix.length;
    final ApfloatEigensystem.Eigensystem system = ApfloatEigensystem
        .decompose(digits -> exactEntries(matrix, digits), MACHINE_DIGITS, true, CHECKPOINT);
    if (system == null) {
      return null;
    }
    final org.hipparchus.complex.Complex[][] vectors = new org.hipparchus.complex.Complex[n][];
    for (int i = 0; i < n; i++) {
      vectors[i] = toComplex(system.vectors()[i]);
    }
    return new MachineEigensystem(toComplex(system.values()), vectors);
  }

  /** The digits of the values of the function in {@link #machineMatrixFunction}. */
  public static final long FUNCTION_DIGITS = 80L;

  /** The relative change of a matrix is <code>10^-25</code>. */
  private static final long CHANGE_DIGITS = 25L;

  /** The largest relative difference of the functions of two changed matrices. */
  private static final double MAX_DIFFERENCE = 1.0e-15;

  /** The relative size of an entry which only stands for the change of the matrix. */
  private static final double NEGLIGIBLE_ENTRY = 1.0e-20;

  /**
   * The function of a machine matrix which has no basis of eigenvectors, or one which is too close
   * to a singular matrix for machine numbers. Such a matrix is changed by a relative amount of
   * <code>10^-25</code>, after which its eigenvalues are different, and the function is computed
   * from the eigenvectors with enough digits. This is done for two changes; if the function isn't
   * differentiable at an eigenvalue, like <code>Sqrt</code> at <code>0</code>, or if it jumps there,
   * the two results are different.
   *
   * @param matrix the entries of a square matrix
   * @param function the values of the function for arbitrary-precision numbers; <code>null</code>
   *        for a missing one
   * @return <code>null</code> if the function isn't found
   */
  public static org.hipparchus.complex.Complex[][] machineMatrixFunction(
      org.hipparchus.complex.Complex[][] matrix, UnaryOperator<Apcomplex> function) {
    final Apcomplex[][] first = changedMatrixFunction(matrix, function, 1);
    final Apcomplex[][] second = first == null ? null : changedMatrixFunction(matrix, function, 2);
    if (second == null) {
      return null;
    }
    final int n = matrix.length;
    final FixedPrecisionApcomplexHelper h = new FixedPrecisionApcomplexHelper(FUNCTION_DIGITS);
    Apfloat size = Apfloat.ZERO;
    Apfloat difference = Apfloat.ZERO;
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        size = ApfloatArrays.max(size, h.abs(first[i][j]));
        difference = ApfloatArrays.max(difference, h.abs(h.subtract(first[i][j], second[i][j])));
      }
    }
    if (difference.compareTo(size.multiply(new Apfloat(MAX_DIFFERENCE))) > 0) {
      return null;
    }
    final Apfloat negligible = size.multiply(new Apfloat(NEGLIGIBLE_ENTRY));
    final org.hipparchus.complex.Complex[][] result = new org.hipparchus.complex.Complex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        result[i][j] =
            new org.hipparchus.complex.Complex(
                ApfloatArrays.significant(first[i][j].real(), negligible),
                ApfloatArrays.significant(first[i][j].imag(), negligible));
        if (!Double.isFinite(result[i][j].norm())) {
          return null;
        }
      }
    }
    return result;
  }

  /** The function of the matrix with a small change of its entries, which depends on the seed. */
  private static Apcomplex[][] changedMatrixFunction(org.hipparchus.complex.Complex[][] matrix,
      UnaryOperator<Apcomplex> function, long seed) {
    final int n = matrix.length;
    double size = 0.0;
    for (org.hipparchus.complex.Complex[] row : matrix) {
      for (org.hipparchus.complex.Complex z : row) {
        size = Math.max(size, z.norm());
      }
    }
    if (size == 0.0 || !Double.isFinite(size)) {
      return null;
    }
    final Random random = new Random(seed);
    final double[][] change = new double[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        change[i][j] = 2.0 * random.nextDouble() - 1.0;
      }
    }
    final double largest = size;
    final ApfloatEigensystem.Eigensystem system = ApfloatEigensystem.decompose(digits -> {
      final Apfloat unit =
          new Apfloat(largest, digits).multiply(new Apfloat("1e-" + CHANGE_DIGITS, digits));
      final Apcomplex[][] a = exactEntries(matrix, digits);
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          a[i][j] = a[i][j].add(unit.multiply(new Apfloat(change[i][j], digits)));
        }
      }
      return a;
    }, FUNCTION_DIGITS, true, CHECKPOINT);
    if (system == null) {
      return null;
    }
    final Apcomplex[] values = new Apcomplex[n];
    for (int i = 0; i < n; i++) {
      values[i] = function.apply(system.values()[i]);
      if (values[i] == null) {
        return null;
      }
    }
    return ApfloatMatrixMath.fromEigensystem(values, system.vectors(), FUNCTION_DIGITS);
  }

  private static org.hipparchus.complex.Complex[] toComplex(Apcomplex[] a) {
    final org.hipparchus.complex.Complex[] result = new org.hipparchus.complex.Complex[a.length];
    for (int i = 0; i < a.length; i++) {
      result[i] = new org.hipparchus.complex.Complex(a[i].real().doubleValue(),
          a[i].imag().doubleValue());
    }
    return result;
  }

  /** A list of numbers in the given precision, the ones without an imaginary part as reals. */
  private static IAST toList(Apcomplex[] a, long precision) {
    return F.mapRange(0, a.length, i -> a[i].imag().signum() == 0 //
        ? F.num(a[i].real().precision(precision))
        : F.complexNum(a[i].precision(precision)));
  }

  /** A matrix of numbers in the given precision. */
  private static IAST toList(Apfloat[][] a, long precision) {
    return F.mapRange(0, a.length, i -> F.mapRange(0, a[i].length, j -> F.num(a[i][j].precision(precision))));
  }

  /** A matrix of complex numbers in the given precision. */
  private static IAST toList(Apcomplex[][] a, long precision) {
    return F.mapRange(0, a.length,
        i -> F.mapRange(0, a[i].length, j -> F.complexNum(a[i][j].precision(precision))));
  }

  /**
   * The singular value decomposition <code>{u, s, v}</code> of a real or complex matrix of
   * arbitrary-precision numbers in the least precision of its entries, see {@link ApfloatSVD}:
   * <code>u</code> and <code>v</code> are unitary (orthogonal for a real matrix) and <code>s</code>
   * is a real matrix with the shape of the matrix.
   *
   * @return {@link F#NIL} if it isn't such a matrix or the iteration doesn't converge
   */
  public static @AllowNIL IAST singularValueDecomposition(IExpr matrix) {
    long precision = precision(matrix);
    final boolean real = precision >= 0;
    if (!real) {
      precision = complexPrecision(matrix);
      if (precision < 0) {
        return F.NIL;
      }
    }
    final long digits = precision + GUARD_DIGITS;
    final Apcomplex[][] a = real ? toApfloat(matrix, digits) : toApcomplex(matrix, digits);
    if (a == null) {
      return F.NIL;
    }
    final Apcomplex[][][] usv = ApfloatSVD.decompose(a, digits, precision, CHECKPOINT);
    if (usv == null) {
      return F.NIL;
    }
    final int m = a.length;
    final int n = a[0].length;
    final Apcomplex[] sigma = usv[1][0];
    final Apfloat[][] s = new Apfloat[m][n];
    for (int i = 0; i < m; i++) {
      for (int j = 0; j < n; j++) {
        s[i][j] = i == j ? sigma[i].real() : Apfloat.ZERO;
      }
    }
    if (real) {
      // the imaginary parts of the factors of a real matrix are exact zeros
      return F.list(toList(ApfloatArrays.realParts(usv[0]), precision), toList(s, precision),
          toList(ApfloatArrays.realParts(usv[2]), precision));
    }
    return F.list(toList(usv[0], precision), toList(s, precision), toList(usv[2], precision));
  }

  /**
   * The Hessenberg decomposition <code>{p, h}</code> of a real or complex square matrix of
   * arbitrary-precision numbers in the least precision of its entries, see {@link ApfloatSchur}.
   *
   * @return {@link F#NIL} if it isn't such a matrix
   */
  public static @AllowNIL IAST hessenbergDecomposition(IExpr matrix) {
    return squareDecomposition(matrix, ApfloatSchur::hessenberg, ApfloatSchur::complexHessenberg);
  }

  /**
   * The Schur decomposition <code>{p, t}</code> of a square matrix of arbitrary-precision numbers in
   * the least precision of its entries, see {@link ApfloatSchur}: the real Schur form of a real
   * matrix, a triangular <code>t</code> for a complex one.
   *
   * @return {@link F#NIL} if it isn't such a matrix or the iteration doesn't converge
   */
  public static @AllowNIL IAST schurDecomposition(IExpr matrix) {
    return squareDecomposition(matrix, ApfloatSchur::realSchur, ApfloatSchur::complexSchur);
  }

  /** A decomposition of a square matrix into two matrices, <code>null</code> if it fails. */
  @FunctionalInterface
  private interface SquareDecomposition<T extends Apcomplex> {
    T[][][] apply(T[][] a, long digits, Runnable checkpoint);
  }

  /**
   * The decomposition <code>{p, x}</code> of a square matrix of arbitrary-precision numbers in the
   * least precision of its entries: by <code>real</code> for a real matrix, else by
   * <code>complex</code>.
   *
   * @return {@link F#NIL} if it isn't such a matrix or the decomposition fails
   */
  private static @AllowNIL IAST squareDecomposition(IExpr matrix, SquareDecomposition<Apfloat> real,
      SquareDecomposition<Apcomplex> complex) {
    final int[] dim = matrix.isMatrix(false);
    if (dim == null || dim[0] == 0 || dim[0] != dim[1]) {
      return F.NIL;
    }
    final long precision = precision(matrix);
    if (precision >= 0) {
      final long digits = precision + GUARD_DIGITS;
      final Apfloat[][] a = toApfloat(matrix, digits);
      if (a == null) {
        return F.NIL;
      }
      final Apfloat[][][] px = real.apply(a, digits, CHECKPOINT);
      return px == null ? F.NIL : F.list(toList(px[0], precision), toList(px[1], precision));
    }
    final long complexPrecision = complexPrecision(matrix);
    if (complexPrecision < 0) {
      return F.NIL;
    }
    final long digits = complexPrecision + GUARD_DIGITS;
    final Apcomplex[][] a = toApcomplex(matrix, digits);
    if (a == null) {
      return F.NIL;
    }
    final Apcomplex[][][] px = complex.apply(a, digits, CHECKPOINT);
    return px == null ? F.NIL
        : F.list(toList(px[0], complexPrecision), toList(px[1], complexPrecision));
  }

  /** The digits of the arbitrary-precision fallback of the machine Schur decompositions. */
  private static final long MACHINE_FALLBACK_DIGITS = 30L;

  /**
   * The real Schur decomposition <code>{p, t}</code> of a machine matrix, computed with
   * {@link #MACHINE_FALLBACK_DIGITS} digits and rounded to machine numbers. It is the fallback for
   * the matrices the machine iteration doesn't decompose.
   *
   * @return <code>null</code> if the iteration doesn't converge
   */
  public static org.hipparchus.linear.RealMatrix[] machineRealSchur(
      org.hipparchus.linear.RealMatrix matrix) {
    final int n = matrix.getRowDimension();
    final Apfloat[][] a = new Apfloat[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        a[i][j] = new Apfloat(matrix.getEntry(i, j), MACHINE_FALLBACK_DIGITS);
      }
    }
    final Apfloat[][][] pt = ApfloatSchur.realSchur(a, MACHINE_FALLBACK_DIGITS, CHECKPOINT);
    if (pt == null) {
      return null;
    }
    final org.hipparchus.linear.RealMatrix[] result = new org.hipparchus.linear.RealMatrix[2];
    for (int k = 0; k < 2; k++) {
      final double[][] d = new double[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          d[i][j] = pt[k][i][j].doubleValue();
        }
      }
      result[k] = new org.hipparchus.linear.Array2DRowRealMatrix(d, false);
    }
    return result;
  }

  /**
   * The complex Schur decomposition <code>{p, t}</code> of a machine matrix, computed with
   * {@link #MACHINE_FALLBACK_DIGITS} digits and rounded to machine numbers. It is the fallback for
   * the matrices the machine iteration doesn't decompose.
   *
   * @return <code>null</code> if the iteration doesn't converge
   */
  public static org.hipparchus.linear.FieldMatrix<org.hipparchus.complex.Complex>[] machineComplexSchur(
      org.hipparchus.linear.FieldMatrix<org.hipparchus.complex.Complex> matrix) {
    return machineComplexDecomposition(matrix, ApfloatSchur::complexSchur);
  }

  /**
   * The Hessenberg decomposition <code>{p, h}</code> of a complex machine matrix, computed with
   * {@link #MACHINE_FALLBACK_DIGITS} digits and rounded to machine numbers.
   */
  public static org.hipparchus.linear.FieldMatrix<org.hipparchus.complex.Complex>[] machineComplexHessenberg(
      org.hipparchus.linear.FieldMatrix<org.hipparchus.complex.Complex> matrix) {
    return machineComplexDecomposition(matrix, ApfloatSchur::complexHessenberg);
  }

  /** A decomposition of a complex machine matrix with {@link #MACHINE_FALLBACK_DIGITS} digits. */
  @SuppressWarnings("unchecked")
  private static org.hipparchus.linear.FieldMatrix<org.hipparchus.complex.Complex>[] machineComplexDecomposition(
      org.hipparchus.linear.FieldMatrix<org.hipparchus.complex.Complex> matrix,
      SquareDecomposition<Apcomplex> decomposition) {
    final int n = matrix.getRowDimension();
    final Apcomplex[][] a = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        final org.hipparchus.complex.Complex z = matrix.getEntry(i, j);
        a[i][j] = new Apcomplex(new Apfloat(z.getReal(), MACHINE_FALLBACK_DIGITS),
            new Apfloat(z.getImaginary(), MACHINE_FALLBACK_DIGITS));
      }
    }
    final Apcomplex[][][] pt = decomposition.apply(a, MACHINE_FALLBACK_DIGITS, CHECKPOINT);
    if (pt == null) {
      return null;
    }
    final org.hipparchus.linear.FieldMatrix<org.hipparchus.complex.Complex>[] result =
        new org.hipparchus.linear.FieldMatrix[2];
    for (int k = 0; k < 2; k++) {
      final org.hipparchus.complex.Complex[][] d = new org.hipparchus.complex.Complex[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          d[i][j] = new org.hipparchus.complex.Complex(pt[k][i][j].real().doubleValue(),
              pt[k][i][j].imag().doubleValue());
        }
      }
      result[k] = new org.hipparchus.linear.Array2DRowFieldMatrix<>(d, false);
    }
    return result;
  }

  /**
   * Whether <code>p . t . Transpose(p)</code> reproduces the machine matrix up to a relative error
   * of <code>1e-8</code>.
   */
  public static boolean reconstructs(org.hipparchus.linear.RealMatrix matrix,
      org.hipparchus.linear.RealMatrix p, org.hipparchus.linear.RealMatrix t) {
    final org.hipparchus.linear.RealMatrix difference =
        p.multiply(t).multiplyTransposed(p).subtract(matrix);
    final int n = matrix.getRowDimension();
    double norm = 0.0;
    double error = 0.0;
    for (int i = 0; i < n; i++) {
      CHECKPOINT.run();
      for (int j = 0; j < n; j++) {
        final double d = Math.abs(difference.getEntry(i, j));
        if (!Double.isFinite(d)) {
          return false;
        }
        error = Math.max(error, d);
        norm = Math.max(norm, Math.abs(matrix.getEntry(i, j)));
      }
    }
    return error <= 1.0e-8 * Math.max(norm, Double.MIN_NORMAL);
  }

  /**
   * The least precision of the arbitrary-precision numbers of a matrix of exact and inexact
   * complex numbers which has no machine number.
   *
   * @return <code>-1</code> if the matrix isn't such a matrix
   */
  private static long complexPrecision(IExpr matrix) {
    return leastPrecision(matrix, true, false);
  }

  /** The entries of a complex matrix, see {@link #complexPrecision(IExpr)}, with the digits. */
  private static Apcomplex[][] toApcomplex(IExpr matrix, long digits) {
    IAST rows = (IAST) matrix.normal(false);
    Apcomplex[][] a = new Apcomplex[rows.argSize()][];
    for (int i = 1; i < rows.size(); i++) {
      IAST row = (IAST) rows.get(i);
      a[i - 1] = new Apcomplex[row.argSize()];
      for (int j = 1; j < row.size(); j++) {
        IExpr entry = row.get(j);
        if (!(entry instanceof ApfloatNum) && !(entry instanceof ApcomplexNum)) {
          entry = EvalEngine.get().evalN(entry, digits);
        }
        if (!(entry instanceof INumber)) {
          return null;
        }
        a[i - 1][j - 1] = ((INumber) entry).apcomplexValue().precision(digits);
      }
    }
    return a;
  }

  /**
   * The singular values of a real matrix of arbitrary-precision numbers in decreasing order, in the
   * least precision of its entries: the square roots of the eigenvalues of
   * <code>Transpose(a) . a</code>, computed with twice the digits so that the small ones keep
   * theirs.
   *
   * @param largestOnly only the largest singular value, for which the precision of the entries
   *        suffices
   * @return {@link F#NIL} if it isn't such a matrix
   */
  public static @AllowNIL IAST singularValues(IExpr matrix, boolean largestOnly) {
    long precision = precision(matrix);
    if (precision < 0) {
      return F.NIL;
    }
    long digits = (largestOnly ? precision : 2L * precision) + GUARD_DIGITS;
    Apfloat[][] a = toApfloat(matrix, digits);
    if (a == null) {
      return F.NIL;
    }
    Apfloat[] values = ApfloatMatrixMath.singularValues(a, digits, CHECKPOINT);
    if (values == null) {
      return F.NIL;
    }
    int count = largestOnly ? 1 : values.length;
    return F.mapRange(0, count, i -> F.num(values[i].precision(precision)));
  }
}
