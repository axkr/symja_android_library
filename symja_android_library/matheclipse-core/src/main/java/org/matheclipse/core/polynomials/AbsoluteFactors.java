package org.matheclipse.core.polynomials;

import edu.jas.arith.BigRational;
import edu.jas.arith.MachinePrime;
import edu.jas.poly.AlgebraicNumber;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.polynomials.AlgebraicCoefficientGCD.CoefficientField;

/**
 * The number of irreducible factors of a polynomial in two or more variables over the algebraic
 * numbers.
 *
 * <p>
 * For a polynomial <code>f</code> of the degrees <code>m</code> in <code>x</code> and
 * <code>n</code> in <code>y</code> without a common factor with <code>f_x</code>, the pairs of
 * polynomials <code>(g, h)</code>, <code>g</code> of the degrees <code>(m-1, n)</code> and
 * <code>h</code> of the degrees <code>(m, n-1)</code>, with
 *
 * <pre>
 * D(g/f, y) == D(h/f, x)
 * </pre>
 *
 * form a vector space whose dimension is the number of the absolutely irreducible factors of
 * <code>f</code> (Ruppert; S. Gao, <i>Factoring multivariate polynomials via partial differential
 * equations</i>, 2003). No extension of the coefficient field is needed. The dimension is computed
 * modulo primes: a dimension of <code>1</code> proves that <code>f</code> is absolutely
 * irreducible, as a factorization of <code>f</code> has an image modulo every prime which keeps the
 * total degree. A larger one is accepted if several primes agree.
 *
 * <p>
 * A polynomial in more variables is restricted to random planes, on which it keeps the number of
 * its factors.
 */
public final class AbsoluteFactors {

  /** The number of primes which are tried. */
  private static final int PRIMES = 4;

  /** The primes which have to agree for a polynomial with more than one factor. */
  private static final int MIN_AGREEING = 2;

  /** The most unknown coefficients of <code>g</code> and <code>h</code>. */
  private static final long MAX_UNKNOWNS = 600;

  /** Values of <code>y</code> tried for a square-free <code>f(x, y0)</code>. */
  private static final int SQUARE_FREE_TRIALS = 8;

  private AbsoluteFactors() {}

  /**
   * The number of absolutely irreducible factors of a non-constant polynomial in two or more
   * variables; at least <code>2</code> for a polynomial with a repeated factor.
   *
   * @param exponents the exponent vector of each monomial
   * @param coefficients the coefficients, rational or algebraic numbers in radicals or
   *        <code>Root</code> objects
   * @return <code>0</code> if the polynomial is too large, a coefficient is of another form or the
   *         primes don't decide it
   */
  public static int count(long[][] exponents, IExpr[] coefficients, EvalEngine engine) {
    final int nvar = exponents[0].length;
    long total = 0;
    final long[] degrees = new long[nvar];
    for (long[] e : exponents) {
      long sum = 0;
      for (int i = 0; i < nvar; i++) {
        sum += e[i];
        degrees[i] = Math.max(degrees[i], e[i]);
      }
      total = Math.max(total, sum);
    }
    final long m = nvar == 2 ? degrees[0] : total;
    final long n = nvar == 2 ? degrees[1] : total;
    if (nvar < 2 || total > MAX_UNKNOWNS || m * (n + 1) + (m + 1) * n > MAX_UNKNOWNS) {
      return 0;
    }
    final Set<IExpr> atoms = new TreeSet<IExpr>();
    for (IExpr c : coefficients) {
      if (!AlgebraicCoefficientGCD.collectAtoms(c, atoms, true)) {
        return 0;
      }
    }
    final long[][] primes;
    final List<AlgebraicNumber<BigRational>> numbers;
    if (atoms.isEmpty()) {
      numbers = null;
      primes = primes();
    } else {
      if (AlgebraicCoefficientGCD.degreeBound(atoms) > AlgebraicCoefficientGCD.MAX_FIELD_DEGREE) {
        return 0;
      }
      final CoefficientField field = AlgebraicCoefficientGCD.coefficientField(atoms, engine);
      if (field == null) {
        return 0;
      }
      numbers = new ArrayList<AlgebraicNumber<BigRational>>(coefficients.length);
      for (IExpr c : coefficients) {
        AlgebraicNumber<BigRational> number = AlgebraicCoefficientGCD.toField(c, field);
        if (number == null) {
          return 0;
        }
        numbers.add(number);
      }
      primes = ModularImage.primeRoots(field.field.minimalPolynomial, PRIMES);
    }

    final Random random = new Random(31L * exponents.length + total);
    int agreeing = 0;
    int smallest = Integer.MAX_VALUE;
    for (long[] primeRoot : primes) {
      final long p = primeRoot[0];
      final long[] c = new long[coefficients.length];
      boolean defined = true;
      for (int i = 0; i < c.length && defined; i++) {
        c[i] = numbers == null ? ModularImage.reduce((IRational) coefficients[i], p)
            : ModularImage.reduce(numbers.get(i), primeRoot);
        defined = c[i] >= 0;
      }
      if (!defined) {
        continue;
      }
      final long[][] f = nvar == 2 ? bivariate(exponents, c, (int) m, (int) n, p)
          : onPlane(exponents, c, (int) total, p, random);
      if (totalDegree(f) != total) {
        // an unlucky prime or plane
        continue;
      }
      final int count = countModulo(f, p, random, engine);
      if (count == 1) {
        return 1;
      }
      agreeing++;
      smallest = Math.min(smallest, count);
    }
    return agreeing >= MIN_AGREEING ? smallest : 0;
  }

  private static long[][] primes() {
    final long[][] result = new long[PRIMES][];
    long p = ModularImage.FIRST_PRIME;
    for (int i = 0; i < PRIMES; i++) {
      while (!MachinePrime.isPrime(p)) {
        p += 2;
      }
      result[i] = new long[] {p, 0};
      p += 2;
    }
    return result;
  }

  /** <code>f[i][j]</code> is the coefficient of <code>x^i*y^j</code>. */
  private static long[][] bivariate(long[][] exponents, long[] c, int m, int n, long p) {
    final long[][] f = new long[m + 1][n + 1];
    for (int k = 0; k < c.length; k++) {
      final int i = (int) exponents[k][0];
      final int j = (int) exponents[k][1];
      f[i][j] = (f[i][j] + c[k]) % p;
    }
    return f;
  }

  /** The polynomial on a random plane <code>x_i == a_i + b_i*x + c_i*y</code>. */
  private static long[][] onPlane(long[][] exponents, long[] c, int total, long p, Random random) {
    final int nvar = exponents[0].length;
    final long[][] plane = new long[nvar][3];
    for (long[] line : plane) {
      for (int k = 0; k < 3; k++) {
        line[k] = 1 + random.nextInt((int) p - 1);
      }
    }
    final long[][] result = new long[total + 1][total + 1];
    for (int k = 0; k < c.length; k++) {
      long[][] product = new long[total + 1][total + 1];
      product[0][0] = c[k];
      int degree = 0;
      for (int v = 0; v < nvar; v++) {
        for (long e = 0; e < exponents[k][v]; e++) {
          final long[][] next = new long[total + 1][total + 1];
          for (int i = 0; i <= degree; i++) {
            for (int j = 0; i + j <= degree; j++) {
              final long value = product[i][j];
              if (value != 0) {
                next[i][j] = (next[i][j] + value * plane[v][0]) % p;
                next[i + 1][j] = (next[i + 1][j] + value * plane[v][1]) % p;
                next[i][j + 1] = (next[i][j + 1] + value * plane[v][2]) % p;
              }
            }
          }
          product = next;
          degree++;
        }
      }
      for (int i = 0; i <= total; i++) {
        for (int j = 0; i + j <= total; j++) {
          result[i][j] = (result[i][j] + product[i][j]) % p;
        }
      }
    }
    return result;
  }

  private static long totalDegree(long[][] f) {
    long result = -1;
    for (int i = 0; i < f.length; i++) {
      for (int j = 0; j < f[i].length; j++) {
        if (f[i][j] != 0) {
          result = Math.max(result, i + j);
        }
      }
    }
    return result;
  }

  /** The number of the absolutely irreducible factors over <code>GF(p)</code>. */
  private static int countModulo(long[][] f, long p, Random random, EvalEngine engine) {
    int m = 0;
    int n = 0;
    for (int i = 0; i < f.length; i++) {
      final int degree = ModularImage.degree(f[i]);
      if (degree >= 0) {
        m = i;
        n = Math.max(n, degree);
      }
    }
    if (m == 0 || n == 0) {
      // a polynomial in one variable is a product of linear factors
      return m + n;
    }
    long[] content = new long[0];
    for (int i = 0; i <= m; i++) {
      content = ModularImage.gcd(content, f[i], p);
    }
    if (ModularImage.degree(content) > 0) {
      // a factor without x
      return 2;
    }
    if (!isSquareFree(f, m, p, random)) {
      return 2;
    }

    // a row for each unknown coefficient of g and h, a column for each monomial of
    // f*D(g,y) - g*D(f,y) - f*D(h,x) + h*D(f,x)
    final int width = 2 * n;
    final int columns = 2 * m * width;
    final long[][] rows = new long[m * (n + 1) + (m + 1) * n][];
    int row = 0;
    for (int i = 0; i < m; i++) {
      for (int j = 0; j <= n; j++) {
        final long[] r = new long[columns];
        for (int a = 0; a <= m; a++) {
          for (int b = 0; b <= n; b++) {
            if (f[a][b] != 0 && j != b) {
              final int column = (i + a) * width + j + b - 1;
              r[column] = Math.floorMod(r[column] + f[a][b] * (j - b), p);
            }
          }
        }
        rows[row++] = r;
      }
    }
    for (int i = 0; i <= m; i++) {
      for (int j = 0; j < n; j++) {
        final long[] r = new long[columns];
        for (int a = 0; a <= m; a++) {
          for (int b = 0; b <= n; b++) {
            if (f[a][b] != 0 && a != i) {
              final int column = (i + a - 1) * width + j + b;
              r[column] = Math.floorMod(r[column] + f[a][b] * (a - i), p);
            }
          }
        }
        rows[row++] = r;
      }
    }
    return rows.length - rank(rows, columns, p, engine);
  }

  /**
   * Whether <code>f(x, y0)</code> has the degree <code>m</code> and no repeated root for one of
   * some random <code>y0</code>: <code>f</code> and <code>f_x</code> are coprime then.
   */
  private static boolean isSquareFree(long[][] f, int m, long p, Random random) {
    for (int trial = 0; trial < SQUARE_FREE_TRIALS; trial++) {
      final long y0 = random.nextInt((int) p);
      final long[] g = new long[m + 1];
      for (int i = 0; i <= m; i++) {
        g[i] = ModularImage.evaluate(f[i], y0, p);
      }
      if (g[m] != 0
          && ModularImage.degree(ModularImage.gcd(g, ModularImage.derivative(g, p), p)) == 0) {
        return true;
      }
    }
    return false;
  }

  /** The rank of the matrix over <code>GF(p)</code>, whose rows are modified. */
  private static int rank(long[][] rows, int columns, long p, EvalEngine engine) {
    int rank = 0;
    for (int column = 0; column < columns && rank < rows.length; column++) {
      int pivot = rank;
      while (pivot < rows.length && rows[pivot][column] == 0) {
        pivot++;
      }
      if (pivot == rows.length) {
        continue;
      }
      engine.checkTimeLimit();
      final long[] pivotRow = rows[pivot];
      rows[pivot] = rows[rank];
      rows[rank] = pivotRow;
      final long inverse = ModularImage.inverse(pivotRow[column], p);
      for (int i = rank + 1; i < rows.length; i++) {
        final long[] r = rows[i];
        if (r[column] != 0) {
          final long factor = p - r[column] * inverse % p;
          for (int k = column; k < columns; k++) {
            if (pivotRow[k] != 0) {
              r[k] = (r[k] + factor * pivotRow[k]) % p;
            }
          }
        }
      }
      rank++;
    }
    return rank;
  }
}
