package org.matheclipse.core.reflection.system;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.ParserConfig;

/**
 * The Permanent function.
 *
 * <pre>
 * Permanent(m)
 * </pre>
 *
 * <blockquote>
 * <p>
 * computes the permanent of the square matrix <code>m</code>, the sum over all permutations
 * <code>s</code> of the products <code>m[[1,s(1)]]*...*m[[n,s(n)]]</code>.
 * </p>
 * </blockquote>
 *
 * <pre>
 * Permanent(m, Modulus -&gt; n)
 * </pre>
 *
 * <blockquote>
 * <p>
 * computes the permanent modulo the integer <code>n</code>, in <code>[0, n)</code> for a positive
 * and in <code>(n, 0]</code> for a negative <code>n</code>. The entries of <code>m</code> must be
 * integers; <code>Modulus -&gt; 0</code> is the exact permanent.
 * </p>
 * </blockquote>
 *
 * <p>
 * The option <code>Method</code> selects the algorithm:
 * </p>
 * <ul>
 * <li><code>"MixedCoefficient"</code> or <code>"MemoizedExpansion"</code>: the rows are multiplied
 * in one at a time, keeping one partial permanent for each set of columns already used. A zero
 * entry prunes every set it would add, so a sparse or banded matrix costs only its reachable
 * column sets, and no term is ever subtracted.
 * <li><code>"Glynn"</code>: Glynn's formula, a signed sum over <code>2^(n-1)</code> sign vectors in
 * Gray code order. It divides by <code>2^(n-1)</code>, so it runs as <code>"Ryser"</code> modulo
 * an even number.
 * <li><code>"Ryser"</code>: Ryser's inclusion-exclusion formula over the <code>2^n</code> column
 * subsets, in Gray code order.
 * <li><code>Automatic</code>: a symbolic matrix uses the column sets. A numeric matrix which is
 * at least half nonzero uses Glynn's formula; otherwise the column sets are tried within a budget
 * of a fraction of Glynn's cost, and Glynn's formula takes over if they exceed it.
 * </ul>
 * <p>
 * Integer and rational matrices run on machine words: Glynn's or Ryser's formula modulo primes
 * below <code>2^31</code>, enough of them for the bound <code>|perm(m)| &lt;= Product(Sum(|m[[i,
 * j]]|, j), i)</code>, combined by the Chinese remainder theorem. The rows of a rational matrix are
 * scaled to integers first. Machine real matrices run on <code>double</code> values; other entries
 * (symbols, numbers of arbitrary precision, complex numbers) run the column sets with expanded
 * products, so the result of a symbolic matrix is an expanded polynomial.
 * </p>
 */
public class Permanent extends AbstractFunctionOptionEvaluator {

  private enum Method {
    AUTOMATIC, COLUMN_SETS, GLYNN, RYSER
  }

  /** The largest dimension of the Gray code methods, whose subsets are the bits of a long. */
  private static final int MAX_GRAY_DIMENSION = 62;

  /**
   * The column sets of one row which make the column set method give up: the Gray code walk takes
   * over, or (above {@link #MAX_GRAY_DIMENSION} and for symbolic entries) the permanent stays
   * unevaluated.
   */
  private static final int MAX_LAYER_SETS = 1 << 22;

  /** The smallest transition budget of the speculative column set method. */
  private static final long MIN_TRANSITION_BUDGET = 1L << 16;

  /**
   * The Gray code steps one column set transition costs about as much as: a hash map update and a
   * multiplication against a few word operations.
   */
  private static final long GRAY_STEPS_PER_TRANSITION = 32L;

  /** The largest prime below <code>2^31</code>. */
  private static final long LARGEST_WORD_PRIME = 2147483647L;

  public Permanent() {
    // default constructor
  }

  @Override
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    IExpr matrix = ast.arg1();
    if (matrix.isSparseArray()) {
      matrix = matrix.normal(false);
    }
    if (matrix.isEmptyList()) {
      return F.C0;
    }
    int[] dims = matrix.isMatrix(false);
    if (dims == null || dims[0] != dims[1] || dims[0] == 0) {
      // Argument `1` at position `2` is not a non-empty square matrix.
      return Errors.printPositionMessage(S.Permanent, "matsq", ast, 1, engine);
    }
    final int n = dims[0];
    final IExpr[][] m = new IExpr[n][n];
    for (int i = 0; i < n; i++) {
      IAST row = (IAST) ((IAST) matrix).get(i + 1);
      for (int j = 0; j < n; j++) {
        m[i][j] = row.get(j + 1);
      }
    }
    final Method method = method(options[0]);
    if (method == null) {
      // Warning: the value of the option Method -> `1` is not valid; use Method -> Automatic
      // instead.
      return Errors.printOptionValue(S.Permanent, "nmthd", S.Method, options[0], engine);
    }

    IExpr modulusValue = options[1];
    if (modulusValue.isPresent() && modulusValue != S.None && modulusValue != S.Automatic) {
      if (!modulusValue.isInteger()) {
        // The value of the option Modulus -> `1` should be an integer.
        return Errors.printOptionValue(S.Permanent, "modn", S.Modulus, modulusValue, engine);
      }
      BigInteger signedModulus = ((IInteger) modulusValue).toBigNumerator();
      if (signedModulus.signum() != 0) {
        IExpr value =
            modularPermanent(ast, m, modulusValue, signedModulus.abs(), method, engine);
        if (signedModulus.signum() < 0 && value.isInteger() && !value.isZero()) {
          // a negative modulus gives the representative in (modulus, 0]
          return F.ZZ(((IInteger) value).toBigNumerator().add(signedModulus));
        }
        return value;
      }
    }

    IExpr value;
    if (isRationalMatrix(m)) {
      value = rationalPermanent(m, method, engine);
    } else if (isMachineRealMatrix(m)) {
      value = machinePermanent(m, method, engine);
    } else {
      value = expressionPermanent(m, engine);
    }
    if (value == null) {
      return tooManyColumnSets(n, engine);
    }
    return value;
  }

  private static IExpr tooManyColumnSets(int n, EvalEngine engine) {
    return Errors.printMessage(S.Permanent, "error",
        F.List(F.$str("The permanent of the " + n + " x " + n + " matrix needs more than "
            + MAX_LAYER_SETS + " column sets in one step.")),
        engine);
  }

  /**
   * The permanent of a machine real matrix. Each row is scaled by a power of two so that its
   * largest entry is in <code>[1, 2)</code>; the permanent is linear in each row, so the power of
   * two of all rows multiplies the result, which leaves the range of <code>double</code> only
   * then.
   *
   * @return <code>null</code> if the column sets exceed their limit
   */
  private static IExpr machinePermanent(IExpr[][] m, Method method, EvalEngine engine) {
    final int n = m.length;
    double[][] d = new double[n][n];
    long exponent = 0L;
    for (int i = 0; i < n; i++) {
      double largest = 0.0;
      for (int j = 0; j < n; j++) {
        d[i][j] = m[i][j].evalf();
        largest = Math.max(largest, Math.abs(d[i][j]));
      }
      if (largest == 0.0) {
        return F.CD0;
      }
      int rowExponent = Math.getExponent(largest);
      if (rowExponent < Double.MIN_EXPONENT) {
        // subnormal: the exponent of its leading bit
        rowExponent = Math.getExponent(largest * 0x1p64) - 64;
      }
      for (int j = 0; j < n; j++) {
        d[i][j] = Math.scalb(d[i][j], -rowExponent);
      }
      exponent += rowExponent;
    }
    Double value = doublePermanent(d, method, engine);
    if (value == null) {
      return null;
    }
    if (value == 0.0 || exponent == 0L) {
      return F.num(value);
    }
    if (Math.abs(exponent) < 2 * Double.MAX_EXPONENT) {
      double scaled = Math.scalb(value, (int) exponent);
      if (Double.isFinite(scaled) && Math.abs(scaled) >= Double.MIN_NORMAL) {
        return F.num(scaled);
      }
    }
    // outside the range of double: a number of machine precision
    return engine.evaluate(
        F.Times(F.num(new org.apfloat.Apfloat(value, ParserConfig.MACHINE_PRECISION)),
            F.Power(F.C2, F.ZZ(exponent))));
  }

  /** The method named by the option value, or <code>null</code> for an unknown value. */
  private static Method method(IExpr option) {
    if (option.isNIL() || option == S.Automatic) {
      return Method.AUTOMATIC;
    }
    if (option.isString()) {
      switch (option.toString()) {
        case "MixedCoefficient":
        case "MemoizedExpansion":
          return Method.COLUMN_SETS;
        case "Glynn":
          return Method.GLYNN;
        case "Ryser":
          return Method.RYSER;
        case "Automatic":
          return Method.AUTOMATIC;
        default:
          break;
      }
    }
    return null;
  }

  private static boolean isRationalMatrix(IExpr[][] m) {
    for (IExpr[] row : m) {
      for (IExpr x : row) {
        if (!x.isRational()) {
          return false;
        }
      }
    }
    return true;
  }

  /** Every entry is a machine real number or a rational number, and one is a machine number. */
  private static boolean isMachineRealMatrix(IExpr[][] m) {
    boolean machine = false;
    for (IExpr[] row : m) {
      for (IExpr x : row) {
        if (x.isRational()) {
          continue;
        }
        if (x.isReal() && x.isMachineNumber()) {
          machine = true;
          continue;
        }
        return false;
      }
    }
    return machine;
  }

  private static boolean isDense(int[][] nonzeroColumns, int n) {
    long nonzeros = 0;
    for (int[] columns : nonzeroColumns) {
      nonzeros += columns.length;
    }
    return 2 * nonzeros >= (long) n * n;
  }

  /**
   * The column set budget of the method <code>Automatic</code>: a fraction of the Gray code walk
   * which takes over, or <code>0</code> (no budget) if no Gray code walk can take over.
   */
  private static long transitionBudget(int n) {
    if (n > MAX_GRAY_DIMENSION) {
      return 0L;
    }
    double grayCost = n * Math.pow(2.0, n - 1);
    return Math.max(MIN_TRANSITION_BUDGET, (long) (grayCost / GRAY_STEPS_PER_TRANSITION));
  }

  // ---------------------------------------------------------------------------------------------
  // modular and exact rational matrices

  /**
   * The permanent modulo <code>modulus &gt; 0</code> in <code>[0, modulus)</code>. Every entry must
   * be an integer.
   */
  private static @AllowNIL IExpr modularPermanent(IAST ast, IExpr[][] m, IExpr modulusValue,
      BigInteger modulus, Method method, EvalEngine engine) {
    final int n = m.length;
    BigInteger[][] reduced = new BigInteger[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        if (!m[i][j].isInteger()) {
          // `1` is not valid modulo `2`.
          return Errors.printMessage(S.Permanent, "nmod", F.List(ast.arg1(), modulusValue),
              engine);
        }
        reduced[i][j] = ((IInteger) m[i][j]).toBigNumerator().mod(modulus);
      }
    }
    if (modulus.bitLength() > 31) {
      // the exact permanent of the representatives, reduced
      BigInteger value = integerPermanent(reduced, method, engine);
      if (value == null) {
        return tooManyColumnSets(n, engine);
      }
      return F.ZZ(value.mod(modulus));
    }
    final long p = modulus.longValueExact();
    if (p == 1L) {
      return F.C0;
    }
    long[][] a = new long[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        a[i][j] = reduced[i][j].longValueExact();
      }
    }
    int[][] nonzeroColumns = nonzeroColumns(n, (i, j) -> a[i][j] != 0L);
    long budget = columnSetBudget(nonzeroColumns, method);
    if (budget >= 0L) {
      Long value = columnSets(nonzeroColumns, (i, j) -> a[i][j], new ModularRing(p), budget,
          engine);
      if (value != null) {
        return F.ZZ(value);
      }
    }
    if (n > MAX_GRAY_DIMENSION) {
      return tooManyColumnSets(n, engine);
    }
    return F.ZZ(grayModular(a, p, method, engine));
  }

  /** @return <code>null</code> if the column sets exceed their limit */
  private static IExpr rationalPermanent(IExpr[][] m, Method method, EvalEngine engine) {
    final int n = m.length;
    // scale every row to integers; the permanent is linear in each row
    BigInteger[][] a = new BigInteger[n][n];
    BigInteger scale = BigInteger.ONE;
    for (int i = 0; i < n; i++) {
      BigInteger rowScale = BigInteger.ONE;
      for (int j = 0; j < n; j++) {
        BigInteger denominator = ((IRational) m[i][j]).toBigDenominator();
        rowScale = rowScale.divide(rowScale.gcd(denominator)).multiply(denominator);
      }
      for (int j = 0; j < n; j++) {
        IRational x = (IRational) m[i][j];
        a[i][j] = x.toBigNumerator().multiply(rowScale.divide(x.toBigDenominator()));
      }
      scale = scale.multiply(rowScale);
    }
    BigInteger value = integerPermanent(a, method, engine);
    if (value == null) {
      return null;
    }
    return F.QQ(F.ZZ(value), F.ZZ(scale)).normalize();
  }

  /** @return <code>null</code> if the column sets exceed their limit */
  private static BigInteger integerPermanent(BigInteger[][] a, Method method,
      EvalEngine engine) {
    final int n = a.length;
    int[][] nonzeroColumns = nonzeroColumns(n, (i, j) -> a[i][j].signum() != 0);
    long budget = columnSetBudget(nonzeroColumns, method);
    if (budget >= 0L) {
      BigInteger value =
          columnSets(nonzeroColumns, (i, j) -> a[i][j], BIG_INTEGERS, budget, engine);
      if (value != null) {
        return value;
      }
    }
    if (n > MAX_GRAY_DIMENSION) {
      return null;
    }
    return grayExact(a, method, engine);
  }

  /**
   * The permanent of an integer matrix from Glynn's (or Ryser's) formula modulo word primes,
   * combined by the Chinese remainder theorem.
   */
  private static BigInteger grayExact(BigInteger[][] a, Method method, EvalEngine engine) {
    final int n = a.length;
    // |perm(a)| <= product of the row sums of the absolute values
    BigInteger bound = BigInteger.ONE;
    for (BigInteger[] row : a) {
      BigInteger rowSum = BigInteger.ZERO;
      for (BigInteger x : row) {
        rowSum = rowSum.add(x.abs());
      }
      if (rowSum.signum() == 0) {
        return BigInteger.ZERO;
      }
      bound = bound.multiply(rowSum);
    }
    // the symmetric residues modulo a product above 2*bound determine the value
    BigInteger needed = bound.shiftLeft(1);
    BigInteger value = BigInteger.ZERO;
    BigInteger product = BigInteger.ONE;
    long p = LARGEST_WORD_PRIME;
    while (product.compareTo(needed) <= 0) {
      BigInteger bigP = BigInteger.valueOf(p);
      long[][] reduced = new long[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          reduced[i][j] = a[i][j].mod(bigP).longValue();
        }
      }
      long residue = grayModular(reduced, p, method, engine);
      // Garner: value + product * t == residue (mod p)
      long valueModP = value.mod(bigP).longValue();
      long inverse = product.mod(bigP).modInverse(bigP).longValue();
      long t = Math.floorMod(residue - valueModP, p) * inverse % p;
      value = value.add(product.multiply(BigInteger.valueOf(t)));
      product = product.multiply(bigP);
      p = previousPrime(p);
    }
    if (value.shiftLeft(1).compareTo(product) > 0) {
      value = value.subtract(product);
    }
    return value;
  }

  private static long previousPrime(long p) {
    long q = p - 2;
    while (!BigInteger.valueOf(q).isProbablePrime(40)) {
      q -= 2;
    }
    return q;
  }

  // ---------------------------------------------------------------------------------------------
  // Gray code walks on machine words

  /**
   * Glynn's formula modulo <code>p</code> (or Ryser's, if <code>p</code> is even or Ryser's
   * formula is asked for). The entries of <code>a</code> are in <code>[0, p)</code> and
   * <code>p &lt; 2^31</code>.
   */
  private static long grayModular(long[][] a, long p, Method method, EvalEngine engine) {
    if (method == Method.RYSER || (p & 1L) == 0L) {
      return ryserModular(a, p, engine);
    }
    return glynnModular(a, p, engine);
  }

  private static long glynnModular(long[][] a, long p, EvalEngine engine) {
    final int n = a.length;
    // v[j] = sum(delta[i]*a[i][j], i), all signs delta[i] = +1 at the start
    long[] v = new long[n];
    long[][] twice = new long[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        v[j] = (v[j] + a[i][j]) % p;
        twice[i][j] = (2 * a[i][j]) % p;
      }
    }
    boolean[] negative = new boolean[n];
    int negatives = 0;
    long total = product(v, p);
    final long steps = 1L << (n - 1);
    for (long k = 1; k < steps; k++) {
      // the sign of row i flips; row 0 keeps the sign +1
      final int i = Long.numberOfTrailingZeros(k) + 1;
      final long[] rowTwice = twice[i];
      if (negative[i]) {
        negative[i] = false;
        negatives--;
        for (int j = 0; j < n; j++) {
          long x = v[j] + rowTwice[j];
          v[j] = x >= p ? x - p : x;
        }
      } else {
        negative[i] = true;
        negatives++;
        for (int j = 0; j < n; j++) {
          long x = v[j] - rowTwice[j];
          v[j] = x < 0 ? x + p : x;
        }
      }
      long term = product(v, p);
      if ((negatives & 1) == 0) {
        total += term;
        if (total >= p) {
          total -= p;
        }
      } else {
        total -= term;
        if (total < 0) {
          total += p;
        }
      }
      if ((k & 0x3FFF) == 0) {
        engine.checkTimeLimit();
      }
    }
    // divide by 2^(n-1)
    long inverseOfTwo = (p + 1) / 2;
    long divisor = BigInteger.valueOf(inverseOfTwo).modPow(BigInteger.valueOf(n - 1),
        BigInteger.valueOf(p)).longValue();
    return total * divisor % p;
  }

  private static long ryserModular(long[][] a, long p, EvalEngine engine) {
    final int n = a.length;
    // perm(a) = (-1)^n * sum((-1)^|S| * product(sum(a[i][j], j in S), i), S)
    long[] rowSums = new long[n];
    long total = 0L;
    final long steps = 1L << n;
    for (long k = 1; k < steps; k++) {
      final int j = Long.numberOfTrailingZeros(k);
      final long gray = k ^ (k >>> 1);
      if ((gray & (1L << j)) != 0L) {
        for (int i = 0; i < n; i++) {
          long x = rowSums[i] + a[i][j];
          rowSums[i] = x >= p ? x - p : x;
        }
      } else {
        for (int i = 0; i < n; i++) {
          long x = rowSums[i] - a[i][j];
          rowSums[i] = x < 0 ? x + p : x;
        }
      }
      long term = product(rowSums, p);
      if (((n - Long.bitCount(gray)) & 1) == 0) {
        total += term;
        if (total >= p) {
          total -= p;
        }
      } else {
        total -= term;
        if (total < 0) {
          total += p;
        }
      }
      if ((k & 0x3FFF) == 0) {
        engine.checkTimeLimit();
      }
    }
    return total;
  }

  private static long product(long[] v, long p) {
    long result = 1L;
    for (int j = 0; j < v.length; j++) {
      if (v[j] == 0L) {
        return 0L;
      }
      result = result * v[j] % p;
    }
    return result;
  }

  // ---------------------------------------------------------------------------------------------
  // machine real matrices

  /** @return <code>null</code> if the column sets exceed their limit */
  private static Double doublePermanent(double[][] a, Method method, EvalEngine engine) {
    final int n = a.length;
    int[][] nonzeroColumns = nonzeroColumns(n, (i, j) -> a[i][j] != 0.0);
    long budget = columnSetBudget(nonzeroColumns, method);
    if (budget >= 0L) {
      Double value = columnSets(nonzeroColumns, (i, j) -> a[i][j], DOUBLES, budget, engine);
      if (value != null) {
        return value;
      }
    }
    if (n > MAX_GRAY_DIMENSION) {
      return null;
    }
    if (method == Method.RYSER) {
      return ryserDouble(a, engine);
    }
    return glynnDouble(a, engine);
  }

  private static double glynnDouble(double[][] a, EvalEngine engine) {
    final int n = a.length;
    boolean[] negative = new boolean[n];
    double[] v = new double[n];
    glynnColumnSums(a, negative, v);
    int negatives = 0;
    // Neumaier's compensated sum of the terms
    double sum = 0.0;
    double compensation = 0.0;
    double term = product(v);
    sum = term;
    final long steps = 1L << (n - 1);
    for (long k = 1; k < steps; k++) {
      final int i = Long.numberOfTrailingZeros(k) + 1;
      final double[] row = a[i];
      negative[i] = !negative[i];
      if (negative[i]) {
        negatives++;
      } else {
        negatives--;
      }
      if ((k & 0x3FF) == 0) {
        // rebuild the column sums, so that rounding doesn't ride along the walk
        glynnColumnSums(a, negative, v);
        if ((k & 0x3FFF) == 0) {
          engine.checkTimeLimit();
        }
      } else if (negative[i]) {
        for (int j = 0; j < n; j++) {
          v[j] -= 2.0 * row[j];
        }
      } else {
        for (int j = 0; j < n; j++) {
          v[j] += 2.0 * row[j];
        }
      }
      term = product(v);
      if ((negatives & 1) != 0) {
        term = -term;
      }
      double t = sum + term;
      if (Math.abs(sum) >= Math.abs(term)) {
        compensation += (sum - t) + term;
      } else {
        compensation += (term - t) + sum;
      }
      sum = t;
    }
    return Math.scalb(sum + compensation, -(n - 1));
  }

  private static void glynnColumnSums(double[][] a, boolean[] negative, double[] v) {
    Arrays.fill(v, 0.0);
    for (int i = 0; i < a.length; i++) {
      for (int j = 0; j < v.length; j++) {
        v[j] += negative[i] ? -a[i][j] : a[i][j];
      }
    }
  }

  private static double ryserDouble(double[][] a, EvalEngine engine) {
    final int n = a.length;
    double[] rowSums = new double[n];
    double sum = 0.0;
    double compensation = 0.0;
    final long steps = 1L << n;
    for (long k = 1; k < steps; k++) {
      final int j = Long.numberOfTrailingZeros(k);
      final long gray = k ^ (k >>> 1);
      if ((k & 0x3FF) == 0) {
        Arrays.fill(rowSums, 0.0);
        for (int c = 0; c < n; c++) {
          if ((gray & (1L << c)) != 0L) {
            for (int i = 0; i < n; i++) {
              rowSums[i] += a[i][c];
            }
          }
        }
        if ((k & 0x3FFF) == 0) {
          engine.checkTimeLimit();
        }
      } else if ((gray & (1L << j)) != 0L) {
        for (int i = 0; i < n; i++) {
          rowSums[i] += a[i][j];
        }
      } else {
        for (int i = 0; i < n; i++) {
          rowSums[i] -= a[i][j];
        }
      }
      double term = product(rowSums);
      if (((n - Long.bitCount(gray)) & 1) != 0) {
        term = -term;
      }
      double t = sum + term;
      if (Math.abs(sum) >= Math.abs(term)) {
        compensation += (sum - t) + term;
      } else {
        compensation += (term - t) + sum;
      }
      sum = t;
    }
    return sum + compensation;
  }

  private static double product(double[] v) {
    double result = 1.0;
    for (double x : v) {
      result *= x;
    }
    return result;
  }

  // ---------------------------------------------------------------------------------------------
  // other entries

  /** @return <code>null</code> if the column sets exceed their limit */
  private static IExpr expressionPermanent(IExpr[][] m, EvalEngine engine) {
    final int n = m.length;
    boolean symbolic = false;
    int[][] nonzeroColumns = nonzeroColumns(n, (i, j) -> !m[i][j].isZero());
    for (int i = 0; i < n; i++) {
      for (IExpr x : m[i]) {
        if (!x.isNumber()) {
          symbolic = true;
        }
      }
    }
    IExpr value =
        columnSets(nonzeroColumns, (i, j) -> m[i][j], new ExpressionRing(symbolic, engine), 0L,
            engine);
    return value;
  }

  // ---------------------------------------------------------------------------------------------
  // the column set method

  @FunctionalInterface
  private interface Entry<T> {
    T get(int i, int j);
  }

  /** The arithmetic the column set method needs. */
  private interface Ring<T> {
    T zero();

    T multiply(T entry, T value);

    boolean isZero(T value);

    Sum<T> newSum();
  }

  private interface Sum<T> {
    void add(T x);

    T value();
  }

  private static final Ring<BigInteger> BIG_INTEGERS = new Ring<BigInteger>() {
    @Override
    public BigInteger zero() {
      return BigInteger.ZERO;
    }

    @Override
    public BigInteger multiply(BigInteger entry, BigInteger value) {
      return entry.multiply(value);
    }

    @Override
    public boolean isZero(BigInteger value) {
      return value.signum() == 0;
    }

    @Override
    public Sum<BigInteger> newSum() {
      return new Sum<BigInteger>() {
        BigInteger sum = BigInteger.ZERO;

        @Override
        public void add(BigInteger x) {
          sum = sum.add(x);
        }

        @Override
        public BigInteger value() {
          return sum;
        }
      };
    }
  };

  private static final Ring<Double> DOUBLES = new Ring<Double>() {
    @Override
    public Double zero() {
      return 0.0;
    }

    @Override
    public Double multiply(Double entry, Double value) {
      return entry * value;
    }

    @Override
    public boolean isZero(Double value) {
      return value == 0.0;
    }

    @Override
    public Sum<Double> newSum() {
      return new Sum<Double>() {
        double sum = 0.0;
        double compensation = 0.0;

        @Override
        public void add(Double x) {
          double t = sum + x;
          if (Math.abs(sum) >= Math.abs(x)) {
            compensation += (sum - t) + x;
          } else {
            compensation += (x - t) + sum;
          }
          sum = t;
        }

        @Override
        public Double value() {
          return sum + compensation;
        }
      };
    }
  };

  private static final class ModularRing implements Ring<Long> {
    final long p;

    ModularRing(long p) {
      this.p = p;
    }

    @Override
    public Long zero() {
      return 0L;
    }

    @Override
    public Long multiply(Long entry, Long value) {
      return entry * value % p;
    }

    @Override
    public boolean isZero(Long value) {
      return value == 0L;
    }

    @Override
    public Sum<Long> newSum() {
      return new Sum<Long>() {
        long sum = 0L;

        @Override
        public void add(Long x) {
          sum += x;
          if (sum >= p) {
            sum -= p;
          }
        }

        @Override
        public Long value() {
          return sum;
        }
      };
    }
  }

  /**
   * Expressions; the products of one column set are summed (and expanded, if an entry is
   * symbolic) in one evaluation.
   */
  private static final class ExpressionRing implements Ring<IExpr> {
    final boolean symbolic;
    final EvalEngine engine;

    ExpressionRing(boolean symbolic, EvalEngine engine) {
      this.symbolic = symbolic;
      this.engine = engine;
    }

    @Override
    public IExpr zero() {
      return F.C0;
    }

    @Override
    public IExpr multiply(IExpr entry, IExpr value) {
      return F.Times(entry, value);
    }

    @Override
    public boolean isZero(IExpr value) {
      return value.isZero();
    }

    @Override
    public Sum<IExpr> newSum() {
      return new Sum<IExpr>() {
        final IASTAppendable sum = F.PlusAlloc(4);

        @Override
        public void add(IExpr x) {
          sum.append(x);
        }

        @Override
        public IExpr value() {
          IExpr result = sum.argSize() == 1 ? sum.arg1() : sum;
          return symbolic ? engine.evaluate(F.Expand(result)) : engine.evaluate(result);
        }
      };
    }
  }

  /** A set of columns as the bits of an array of longs. */
  private static final class ColumnSet {
    final long[] words;
    final int hash;

    ColumnSet(long[] words) {
      this.words = words;
      this.hash = Arrays.hashCode(words);
    }

    boolean contains(int column) {
      return (words[column >>> 6] & (1L << column)) != 0L;
    }

    ColumnSet with(int column) {
      long[] copy = words.clone();
      copy[column >>> 6] |= 1L << column;
      return new ColumnSet(copy);
    }

    @Override
    public boolean equals(Object obj) {
      return obj instanceof ColumnSet && Arrays.equals(words, ((ColumnSet) obj).words);
    }

    @Override
    public int hashCode() {
      return hash;
    }
  }

  @FunctionalInterface
  private interface NonzeroTest {
    boolean test(int i, int j);
  }

  /** For each row the columns of its nonzero entries. */
  private static int[][] nonzeroColumns(int n, NonzeroTest nonzero) {
    int[][] result = new int[n][];
    for (int i = 0; i < n; i++) {
      final int row = i;
      result[i] = java.util.stream.IntStream.range(0, n).filter(j -> nonzero.test(row, j)).toArray();
    }
    return result;
  }

  /**
   * The transition budget of the column set method: <code>0</code> for no limit, or
   * <code>-1</code> if the Gray code walk runs right away.
   */
  private static long columnSetBudget(int[][] nonzeroColumns, Method method) {
    final int n = nonzeroColumns.length;
    if (n <= 3 || n > MAX_GRAY_DIMENSION || method == Method.COLUMN_SETS) {
      return 0L;
    }
    if (method == Method.AUTOMATIC && !isDense(nonzeroColumns, n)) {
      return transitionBudget(n);
    }
    return -1L;
  }

  /**
   * The rows in the order which adds the fewest new columns at each step (ties: the fewest
   * nonzero entries), so that a banded matrix keeps its band order.
   */
  private static int[] rowOrder(int[][] nonzeroColumns) {
    final int n = nonzeroColumns.length;
    int[] order = new int[n];
    boolean[] taken = new boolean[n];
    boolean[] touched = new boolean[n];
    for (int step = 0; step < n; step++) {
      int best = -1;
      int bestNew = Integer.MAX_VALUE;
      int bestCount = Integer.MAX_VALUE;
      for (int i = 0; i < n; i++) {
        if (taken[i]) {
          continue;
        }
        int newColumns = 0;
        for (int j : nonzeroColumns[i]) {
          if (!touched[j]) {
            newColumns++;
          }
        }
        if (newColumns < bestNew
            || (newColumns == bestNew && nonzeroColumns[i].length < bestCount)) {
          best = i;
          bestNew = newColumns;
          bestCount = nonzeroColumns[i].length;
        }
      }
      order[step] = best;
      taken[best] = true;
      for (int j : nonzeroColumns[best]) {
        touched[j] = true;
      }
    }
    return order;
  }

  /**
   * The permanent by the column set method: after the first <code>r</code> rows, the partial
   * permanent of each set of <code>r</code> columns these rows can cover.
   *
   * @param budget the most transitions to try, or <code>0</code> for no limit
   * @return the permanent, or <code>null</code> if the budget or the limit of
   *         {@link #MAX_LAYER_SETS} column sets per row (which holds for every budget) was
   *         exceeded
   */
  private static <T> T columnSets(int[][] nonzeroColumns, Entry<T> entry, Ring<T> ring,
      long budget, EvalEngine engine) {
    final int n = nonzeroColumns.length;
    for (int[] columns : nonzeroColumns) {
      if (columns.length == 0) {
        return ring.zero();
      }
    }
    final int[] order = rowOrder(nonzeroColumns);
    final int words = (n + 63) >>> 6;
    Map<ColumnSet, T> current = new HashMap<>();
    int first = order[0];
    for (int j : nonzeroColumns[first]) {
      current.put(new ColumnSet(new long[words]).with(j), entry.get(first, j));
    }
    long transitions = 0L;
    for (int step = 1; step < n; step++) {
      final int row = order[step];
      Map<ColumnSet, Sum<T>> next = new HashMap<>();
      for (Map.Entry<ColumnSet, T> state : current.entrySet()) {
        ColumnSet set = state.getKey();
        T value = state.getValue();
        for (int j : nonzeroColumns[row]) {
          if (set.contains(j)) {
            continue;
          }
          if ((++transitions & 0xFFF) == 0) {
            if ((budget > 0L && transitions > budget) || next.size() > MAX_LAYER_SETS) {
              return null;
            }
            engine.checkTimeLimit();
          }
          next.computeIfAbsent(set.with(j), k -> ring.newSum())
              .add(ring.multiply(entry.get(row, j), value));
        }
      }
      if (next.size() > MAX_LAYER_SETS) {
        return null;
      }
      Map<ColumnSet, T> layer = new HashMap<>(next.size() * 2);
      for (Map.Entry<ColumnSet, Sum<T>> state : next.entrySet()) {
        T value = state.getValue().value();
        if (!ring.isZero(value)) {
          layer.put(state.getKey(), value);
        }
      }
      if (layer.isEmpty()) {
        return ring.zero();
      }
      current = layer;
      engine.checkTimeLimit();
    }
    if (current.isEmpty()) {
      return ring.zero();
    }
    // after n rows the only set is the set of all columns
    return current.values().iterator().next();
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, new IBuiltInSymbol[] {S.Method, S.Modulus},
        new IExpr[] {S.Automatic, F.C0});
  }
}
