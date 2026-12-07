package org.matheclipse.core.polynomials;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.eval.EvalEngine;
import edu.jas.arith.Modular;
import edu.jas.arith.ModularRingFactory;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;
import edu.jas.poly.TermOrder;
import edu.jas.poly.TermOrderByName;
import edu.jas.structure.GcdRingElem;

/**
 * The reduced Groebner basis of an ideal of polynomials over <code>GF(p)</code>, for a prime
 * <code>p</code> below <code>2^31</code>, by the F4 algorithm of Faugere.
 *
 * <p>
 * Each round takes all critical pairs of the lowest degree, writes the two multiples of every pair
 * as rows of a matrix together with a multiple of a basis element for every monomial which a leading
 * monomial divides ("symbolic preprocessing"), and reduces the matrix modulo <code>p</code>. The
 * rows whose leading monomial is new are the new basis elements. The pairs are filtered by the
 * criteria of Buchberger in the form of Gebauer and Moeller. The minimal basis is reduced at the end
 * by one more matrix.
 *
 * <p>
 * Monomials are numbered once in a table; a row is a sorted array of monomial numbers with an array
 * of coefficients <code>0 &lt;= c &lt; p</code>.
 */
public final class F4Modular {

  /**
   * Inputs with a monomial of a higher total degree are left to the algorithm of Buchberger: the
   * matrices of F4 have a column for every monomial between, and the exponents are
   * <code>int</code>s.
   */
  static final int MAX_DEGREE = 1 << 12;

  /** More rows or columns than this in one matrix: F4 gives up, see {@link Declined}. */
  static final int MAX_MATRIX_SIZE = 1 << 21;

  /** The loops test the time limit every so many steps. */
  private static final int TIME_CHECK_INTERVAL = 1 << 10;

  /**
   * F4 gives up on an input whose matrices would grow beyond {@link #MAX_MATRIX_SIZE}; the caller
   * takes the algorithm of Buchberger instead, whose sparse reduction needs no row per monomial.
   */
  private static final class Declined extends RuntimeException {
    private static final long serialVersionUID = 1L;

    Declined() {
      super(null, null, false, false);
    }
  }

  /** The term orders. */
  public enum Order {
    /** Lexicographic, the first variable greatest. */
    LEXICOGRAPHIC,
    /** By total degree, then lexicographic. */
    DEGREE_LEXICOGRAPHIC,
    /** By total degree, then the smaller exponent of the last variable where they differ is greater. */
    DEGREE_REVERSE_LEXICOGRAPHIC
  }

  /** A polynomial: its monomials as exponent vectors, greatest first, and their coefficients. */
  public static final class Polynomial {
    public final int[][] exponents;
    public final long[] coefficients;

    public Polynomial(int[][] exponents, long[] coefficients) {
      this.exponents = exponents;
      this.coefficients = coefficients;
    }
  }

  private final int variables;
  private final long p;
  /**
   * How many pivot rows a dense row takes without a reduction of its entries, or 0 if every
   * addition is reduced at once; see {@link #reduceDense}.
   */
  private final long delayLimit;
  private final Order order;
  private final EvalEngine engine;

  /** The exponent vectors of the monomials, by number. */
  private final List<int[]> monomials = new ArrayList<int[]>();
  private final List<Integer> degrees = new ArrayList<Integer>();
  private final Map<Key, Integer> numbers = new HashMap<Key, Integer>();
  private final Comparator<int[]> comparator;

  /** A basis element: monomial numbers, greatest first, and coefficients, the first one 1. */
  private static final class Row {
    final int[] monomials;
    final long[] coefficients;

    Row(int[] monomials, long[] coefficients) {
      this.monomials = monomials;
      this.coefficients = coefficients;
    }

    int lead() {
      return monomials[0];
    }
  }

  /** A critical pair of basis elements with the least common multiple of their leading monomials. */
  private static final class Pair {
    final int first;
    final int second;
    final int lcm;
    final int degree;

    Pair(int first, int second, int lcm, int degree) {
      this.first = first;
      this.second = second;
      this.lcm = lcm;
      this.degree = degree;
    }
  }

  /** An exponent vector as a key of the monomial table. */
  private static final class Key {
    final int[] exponents;
    final int hash;

    Key(int[] exponents) {
      this.exponents = exponents;
      this.hash = Arrays.hashCode(exponents);
    }

    @Override
    public boolean equals(Object obj) {
      return obj instanceof Key && Arrays.equals(exponents, ((Key) obj).exponents);
    }

    @Override
    public int hashCode() {
      return hash;
    }
  }

  private final List<Row> basis = new ArrayList<Row>();
  /** Elements whose leading monomial a later element's divides. */
  private final List<Boolean> redundant = new ArrayList<Boolean>();
  private List<Pair> pairs = new ArrayList<Pair>();

  private F4Modular(int variables, long p, Order order, EvalEngine engine) {
    this.variables = variables;
    this.p = p;
    this.delayLimit = delayLimit(p);
    this.order = order;
    this.engine = engine;
    this.comparator = comparator(order);
  }

  /**
   * The reduced Groebner basis of the ideal the polynomials generate.
   *
   * @param polynomials the generators, with coefficients <code>0 &lt;= c &lt; p</code>; zero
   *        polynomials (no monomials) are skipped
   * @param variables the number of variables
   * @param p a prime below <code>2^31</code>
   * @param order the term order
   * @param engine the engine whose time limit is checked
   * @return the monic elements, the smallest leading monomial first; <code>{1}</code> for the
   *         whole ring and an empty list for the zero ideal; <code>null</code> if a monomial has a
   *         total degree above {@link #MAX_DEGREE} or a matrix would have more than
   *         {@link #MAX_MATRIX_SIZE} rows or columns
   */
  public static List<Polynomial> groebnerBasis(List<Polynomial> polynomials, int variables, long p,
      Order order, EvalEngine engine) {
    if (p < 2 || p >= (1L << 31)) {
      throw new IllegalArgumentException("prime out of range: " + p);
    }
    for (Polynomial polynomial : polynomials) {
      for (int[] exponents : polynomial.exponents) {
        long degree = 0L;
        for (int e : exponents) {
          if (e < 0) {
            return null;
          }
          degree += e;
        }
        if (degree > MAX_DEGREE) {
          return null;
        }
      }
    }
    F4Modular f4 = new F4Modular(variables, p, order, engine);
    try {
      return f4.compute(polynomials);
    } catch (Declined declined) {
      return null;
    }
  }

  /**
   * The reduced Groebner basis by F4 of polynomials over <code>GF(p)</code> in the JAS ring
   * <code>ring</code>, or <code>null</code> if F4 doesn't apply: the modulus is no prime below
   * <code>2^31</code>, the term order of the ring is none of the three orders, or the degrees or
   * matrices are too large (see {@link #groebnerBasis(List, int, long, Order, EvalEngine)}).
   *
   * @param jasIndex for every variable, the first one the greatest, its position in the exponent
   *        vectors of the ring
   * @return the basis in the order F4 gives it, the smallest leading monomial first
   */
  public static <C extends GcdRingElem<C> & Modular> List<GenPolynomial<C>> groebnerBasis(
      List<GenPolynomial<C>> polynomials, GenPolynomialRing<C> ring, int[] jasIndex,
      EvalEngine engine) {
    Order order = order(ring.tord);
    if (order == null || jasIndex == null) {
      return null;
    }
    @SuppressWarnings("unchecked")
    BigInteger modulus =
        ((ModularRingFactory<C>) ring.coFac).getIntegerModul().getVal();
    if (modulus.bitLength() > 31 || !modulus.isProbablePrime(32)) {
      return null;
    }
    long p = modulus.longValue();
    int n = jasIndex.length;
    List<Polynomial> input = new ArrayList<Polynomial>(polynomials.size());
    for (GenPolynomial<C> polynomial : polynomials) {
      int length = polynomial.length();
      int[][] exponents = new int[length][];
      long[] coefficients = new long[length];
      int k = 0;
      for (Monomial<C> term : polynomial) {
        ExpVector e = term.exponent();
        int[] exponent = new int[n];
        for (int i = 0; i < n; i++) {
          long value = e.getVal(jasIndex[i]);
          if (value > MAX_DEGREE) {
            return null;
          }
          exponent[i] = (int) value;
        }
        exponents[k] = exponent;
        coefficients[k++] = term.coefficient().getInteger().getVal().longValue();
      }
      input.add(new Polynomial(exponents, coefficients));
    }
    List<Polynomial> basis = groebnerBasis(input, n, p, order, engine);
    if (basis == null) {
      return null;
    }
    List<GenPolynomial<C>> result = new ArrayList<GenPolynomial<C>>(basis.size());
    for (Polynomial polynomial : basis) {
      GenPolynomial<C> element = ring.getZERO().copy();
      for (int t = 0; t < polynomial.coefficients.length; t++) {
        long[] e = new long[ring.nvar];
        for (int i = 0; i < n; i++) {
          e[jasIndex[i]] = polynomial.exponents[t][i];
        }
        element.doPutToMap(ExpVector.create(e), ring.coFac.fromInteger(polynomial.coefficients[t]));
      }
      result.add(element);
    }
    return result;
  }

  /** The F4 order of a JAS term order, or <code>null</code>. */
  private static Order order(TermOrder termOrder) {
    int evord = termOrder.getEvord();
    if (termOrder.getEvord2() != 0) {
      // a split order
      return null;
    }
    if (evord == TermOrderByName.Lexicographic.getEvord()) {
      return Order.LEXICOGRAPHIC;
    }
    if (evord == TermOrderByName.DegreeLexicographic.getEvord()) {
      return Order.DEGREE_LEXICOGRAPHIC;
    }
    if (evord == TermOrderByName.DegreeReverseLexicographic.getEvord()) {
      return Order.DEGREE_REVERSE_LEXICOGRAPHIC;
    }
    return null;
  }

  private static Comparator<int[]> comparator(Order order) {
    switch (order) {
      case LEXICOGRAPHIC:
        return F4Modular::compareLexicographic;
      case DEGREE_LEXICOGRAPHIC:
        return (a, b) -> {
          int c = Integer.compare(degree(a), degree(b));
          return c != 0 ? c : compareLexicographic(a, b);
        };
      default:
        return (a, b) -> {
          int c = Integer.compare(degree(a), degree(b));
          if (c != 0) {
            return c;
          }
          for (int i = a.length - 1; i >= 0; i--) {
            if (a[i] != b[i]) {
              return a[i] < b[i] ? 1 : -1;
            }
          }
          return 0;
        };
    }
  }

  private static int compareLexicographic(int[] a, int[] b) {
    for (int i = 0; i < a.length; i++) {
      if (a[i] != b[i]) {
        return a[i] < b[i] ? -1 : 1;
      }
    }
    return 0;
  }

  private static int degree(int[] exponents) {
    int sum = 0;
    for (int e : exponents) {
      sum += e;
    }
    return sum;
  }

  private int number(int[] exponents) {
    Key key = new Key(exponents);
    Integer number = numbers.get(key);
    if (number == null) {
      number = monomials.size();
      monomials.add(exponents);
      degrees.add(degree(exponents));
      numbers.put(key, number);
    }
    return number;
  }

  private int[] exponents(int monomial) {
    return monomials.get(monomial);
  }

  /** Compare two monomials by number in the term order. */
  private int compare(int a, int b) {
    return a == b ? 0 : comparator.compare(monomials.get(a), monomials.get(b));
  }

  private boolean divides(int divisor, int monomial) {
    return divides(monomials.get(divisor), monomials.get(monomial));
  }

  private static boolean divides(int[] d, int[] m) {
    for (int i = 0; i < d.length; i++) {
      if (d[i] > m[i]) {
        return false;
      }
    }
    return true;
  }

  private int lcm(int a, int b) {
    int[] x = monomials.get(a);
    int[] y = monomials.get(b);
    int[] l = new int[variables];
    for (int i = 0; i < variables; i++) {
      l[i] = Math.max(x[i], y[i]);
    }
    return number(l);
  }

  /** Whether <code>l</code> is the least common multiple of <code>a</code> and <code>b</code>. */
  private static boolean isLcm(int[] a, int[] b, int[] l) {
    for (int i = 0; i < l.length; i++) {
      if (Math.max(a[i], b[i]) != l[i]) {
        return false;
      }
    }
    return true;
  }

  private boolean coprime(int a, int b) {
    int[] x = monomials.get(a);
    int[] y = monomials.get(b);
    for (int i = 0; i < variables; i++) {
      if (x[i] != 0 && y[i] != 0) {
        return false;
      }
    }
    return true;
  }

  private int quotient(int monomial, int divisor) {
    int[] m = monomials.get(monomial);
    int[] d = monomials.get(divisor);
    int[] q = new int[variables];
    for (int i = 0; i < variables; i++) {
      q[i] = m[i] - d[i];
    }
    return number(q);
  }

  private int product(int a, int[] b) {
    int[] x = monomials.get(a);
    int[] r = new int[variables];
    for (int i = 0; i < variables; i++) {
      r[i] = x[i] + b[i];
    }
    return number(r);
  }

  private long inverse(long a) {
    return UnivariateModularGCD.inverse(a, p);
  }

  private List<Polynomial> compute(List<Polynomial> polynomials) {
    List<Row> input = new ArrayList<Row>();
    for (Polynomial polynomial : polynomials) {
      Row row = row(polynomial);
      if (row != null) {
        input.add(row);
      }
    }
    if (input.isEmpty()) {
      return new ArrayList<Polynomial>();
    }
    // the generators are reduced against each other first, as one matrix
    List<Row> generators = echelon(input, new ArrayList<Row>(), false, false);
    generators.sort((a, b) -> compare(a.lead(), b.lead()));
    for (Row row : generators) {
      if (isConstant(row)) {
        return unit();
      }
      add(row);
    }
    while (!pairs.isEmpty()) {
      engine.checkTimeLimit();
      int degree = Integer.MAX_VALUE;
      for (Pair pair : pairs) {
        degree = Math.min(degree, pair.degree);
      }
      List<Pair> selected = new ArrayList<Pair>();
      List<Pair> rest = new ArrayList<Pair>();
      for (Pair pair : pairs) {
        (pair.degree == degree ? selected : rest).add(pair);
      }
      pairs = rest;
      List<Row> sRows = new ArrayList<Row>(2 * selected.size());
      Map<Long, Boolean> seen = new HashMap<Long, Boolean>();
      for (Pair pair : selected) {
        for (int element : new int[] {pair.first, pair.second}) {
          // the same multiple of the same element is written once
          long id = ((long) element << 32) | pair.lcm;
          if (seen.put(id, Boolean.TRUE) == null) {
            Row g = basis.get(element);
            sRows.add(multiple(g, quotient(pair.lcm, g.lead())));
          }
        }
      }
      List<Row> reducers = preprocess(sRows);
      List<Row> found = echelon(sRows, reducers, false, true);
      found.sort((a, b) -> compare(a.lead(), b.lead()));
      for (Row row : found) {
        if (isConstant(row)) {
          return unit();
        }
        add(row);
      }
    }
    return reducedBasis();
  }

  private List<Polynomial> unit() {
    List<Polynomial> one = new ArrayList<Polynomial>();
    one.add(new Polynomial(new int[][] {new int[variables]}, new long[] {1L}));
    return one;
  }

  private boolean isConstant(Row row) {
    return degrees.get(row.lead()) == 0;
  }

  private Row row(Polynomial polynomial) {
    int n = polynomial.coefficients.length;
    Map<Integer, Long> terms = new HashMap<Integer, Long>();
    for (int i = 0; i < n; i++) {
      long c = polynomial.coefficients[i] % p;
      if (c < 0) {
        c += p;
      }
      if (c != 0L) {
        terms.merge(number(polynomial.exponents[i].clone()), c, (a, b) -> (a + b) % p);
      }
    }
    terms.values().removeIf(c -> c == 0L);
    if (terms.isEmpty()) {
      return null;
    }
    Integer[] keys = terms.keySet().toArray(new Integer[0]);
    Arrays.sort(keys, (a, b) -> compare(b, a));
    int[] mons = new int[keys.length];
    long[] coefficients = new long[keys.length];
    for (int i = 0; i < keys.length; i++) {
      mons[i] = keys[i];
      coefficients[i] = terms.get(keys[i]);
    }
    return monic(new Row(mons, coefficients));
  }

  private Row monic(Row row) {
    long c = row.coefficients[0];
    if (c == 1L) {
      return row;
    }
    long inverse = inverse(c);
    long[] coefficients = new long[row.coefficients.length];
    for (int i = 0; i < coefficients.length; i++) {
      coefficients[i] = row.coefficients[i] * inverse % p;
    }
    return new Row(row.monomials, coefficients);
  }

  /** <code>monomial * g</code>; multiplying by a monomial keeps the order of the terms. */
  private Row multiple(Row g, int monomial) {
    int[] m = monomials.get(monomial);
    int[] mons = new int[g.monomials.length];
    for (int i = 0; i < mons.length; i++) {
      mons[i] = product(g.monomials[i], m);
    }
    return new Row(mons, g.coefficients);
  }

  /** A reducer for every monomial of the rows which a leading monomial of the basis divides. */
  private List<Row> preprocess(List<Row> rows) {
    List<Row> reducers = new ArrayList<Row>();
    java.util.Set<Integer> done = new java.util.HashSet<Integer>();
    java.util.ArrayDeque<Integer> todo = new java.util.ArrayDeque<Integer>();
    for (Row row : rows) {
      done.add(row.lead());
    }
    for (Row row : rows) {
      for (int i = 1; i < row.monomials.length; i++) {
        if (done.add(row.monomials[i])) {
          todo.add(row.monomials[i]);
        }
      }
    }
    // the candidates, the shortest first, so that the first divisor found is the shortest one
    List<Row> candidates = new ArrayList<Row>();
    for (int k = 0; k < basis.size(); k++) {
      if (!redundant.get(k)) {
        candidates.add(basis.get(k));
      }
    }
    candidates.sort((a, b) -> Integer.compare(a.monomials.length, b.monomials.length));
    int[][] leads = new int[candidates.size()][];
    int[] leadDegrees = new int[candidates.size()];
    for (int k = 0; k < leads.length; k++) {
      leads[k] = monomials.get(candidates.get(k).lead());
      leadDegrees[k] = degrees.get(candidates.get(k).lead());
    }
    int steps = 0;
    while (!todo.isEmpty()) {
      if (++steps % TIME_CHECK_INTERVAL == 0) {
        engine.checkTimeLimit();
        if (done.size() > MAX_MATRIX_SIZE || reducers.size() > MAX_MATRIX_SIZE) {
          throw new Declined();
        }
      }
      int monomial = todo.poll();
      int[] m = monomials.get(monomial);
      int degree = degrees.get(monomial);
      Row reducer = null;
      for (int k = 0; k < leads.length && reducer == null; k++) {
        if (leadDegrees[k] <= degree && divides(leads[k], m)) {
          reducer = candidates.get(k);
        }
      }
      if (reducer == null) {
        continue;
      }
      Row multiple = multiple(reducer, quotient(monomial, reducer.lead()));
      reducers.add(multiple);
      for (int i = 1; i < multiple.monomials.length; i++) {
        if (done.add(multiple.monomials[i])) {
          todo.add(multiple.monomials[i]);
        }
      }
    }
    return reducers;
  }

  /**
   * Reduce the rows modulo <code>p</code> with the reducers, which have pairwise different leading
   * monomials, and with each other.
   *
   * @param full also remove from every row the monomials which the leading monomial of another row
   *        is (the reduced echelon form)
   * @param onlyNew return only the rows with a leading monomial which no row had before the
   *        reduction: the others are in the ideal the leading monomials of the basis generate
   * @return the reduced rows which don't vanish, monic, with leading monomials which no reducer
   *         has; with <code>full</code> all rows, reducers included, in the reduced form
   */
  private List<Row> echelon(List<Row> rows, List<Row> reducers, boolean full, boolean onlyNew) {
    // the columns: every monomial, greatest first
    java.util.Set<Integer> all = new java.util.HashSet<Integer>();
    for (List<Row> list : java.util.List.of(rows, reducers)) {
      for (Row row : list) {
        for (int m : row.monomials) {
          all.add(m);
        }
      }
    }
    if (all.size() > MAX_MATRIX_SIZE) {
      throw new Declined();
    }
    engine.checkTimeLimit();
    Integer[] sorted = all.toArray(new Integer[0]);
    Arrays.sort(sorted, (a, b) -> compare(b, a));
    int columns = sorted.length;
    int[] monomialOfColumn = new int[columns];
    Map<Integer, Integer> columnOf = new HashMap<Integer, Integer>(2 * columns);
    for (int c = 0; c < columns; c++) {
      monomialOfColumn[c] = sorted[c];
      columnOf.put(sorted[c], c);
    }
    // pivot rows by their leading column, as column indices and coefficients
    int[][] pivotColumns = new int[columns][];
    long[][] pivotCoefficients = new long[columns][];
    for (Row reducer : reducers) {
      int[] cols = columnsOf(reducer, columnOf);
      if (pivotColumns[cols[0]] == null) {
        pivotColumns[cols[0]] = cols;
        pivotCoefficients[cols[0]] = reducer.coefficients;
      }
    }
    // the leading columns of the rows before the reduction
    boolean[] isOldLead = new boolean[columns];
    for (int c = 0; c < columns; c++) {
      isOldLead[c] = pivotColumns[c] != null;
    }
    if (onlyNew) {
      for (Row row : rows) {
        isOldLead[columnOf.get(row.lead())] = true;
      }
    }
    long[] dense = new long[columns];
    List<Integer> newPivots = new ArrayList<Integer>();
    for (Row row : rows) {
      engine.checkTimeLimit();
      int[] cols = columnsOf(row, columnOf);
      for (int i = 0; i < cols.length; i++) {
        dense[cols[i]] = row.coefficients[i];
      }
      int lead = reduceDense(dense, cols[0], columns, pivotColumns, pivotCoefficients);
      if (lead < 0) {
        continue;
      }
      storePivot(dense, lead, columns, pivotColumns, pivotCoefficients);
      newPivots.add(lead);
    }
    List<Row> result = new ArrayList<Row>();
    if (full) {
      // back substitution, the smallest leading column first: every pivot row loses the columns
      // which other pivots lead
      for (int c = columns - 1; c >= 0; c--) {
        if (c % TIME_CHECK_INTERVAL == 0) {
          engine.checkTimeLimit();
        }
        if (pivotColumns[c] == null) {
          continue;
        }
        int[] cols = pivotColumns[c];
        long[] coefficients = pivotCoefficients[c];
        boolean reducible = false;
        for (int i = 1; i < cols.length && !reducible; i++) {
          reducible = pivotColumns[cols[i]] != null;
        }
        if (reducible) {
          for (int i = 0; i < cols.length; i++) {
            dense[cols[i]] = coefficients[i];
          }
          // only the tail is reduced: the leading coefficient stays 1
          reduceDense(dense, c + 1, columns, pivotColumns, pivotCoefficients);
          dense[c] = 1L;
          storePivot(dense, c, columns, pivotColumns, pivotCoefficients);
        }
      }
      for (int c = 0; c < columns; c++) {
        if (pivotColumns[c] != null) {
          result.add(toRow(pivotColumns[c], pivotCoefficients[c], monomialOfColumn));
        }
      }
      return result;
    }
    for (int lead : newPivots) {
      if (!isOldLead[lead]) {
        result.add(toRow(pivotColumns[lead], pivotCoefficients[lead], monomialOfColumn));
      }
    }
    return result;
  }

  private static int[] columnsOf(Row row, Map<Integer, Integer> columnOf) {
    int[] cols = new int[row.monomials.length];
    for (int i = 0; i < cols.length; i++) {
      cols[i] = columnOf.get(row.monomials[i]);
    }
    return cols;
  }

  /**
   * The number of products below <code>(p-1)^2</code> which an entry below <code>p^2</code> takes
   * before it could pass the largest <code>long</code>, or 0 if that number is too small to pay
   * for the occasional reduction of the whole row: then every addition is reduced at once.
   */
  private static long delayLimit(long p) {
    if (p >= DELAYED_PRIME_BOUND) {
      return 0L;
    }
    return (Long.MAX_VALUE - p * p) / ((p - 1) * (p - 1));
  }

  /**
   * Below this prime a dense row adds the products of its pivot rows without any reduction: the
   * bound leaves room for at least 2^11 products, at <code>p = 65521</code> for about 2^31.
   */
  private static final long DELAYED_PRIME_BOUND = 1L << 26;

  /**
   * Reduce the dense row from column <code>start</code> on by the pivot rows.
   *
   * <p>
   * A column is reduced modulo <code>p</code> when the loop reaches it, which is after the last
   * addition to it, since a pivot row only adds to the columns after its own. Between, the entries
   * grow:
   * <ul>
   * <li>for a prime below {@link #DELAYED_PRIME_BOUND} the product of a pivot row is added as it
   * is; after {@link #delayLimit} pivot rows, when an entry could pass the largest
   * <code>long</code>, the entries right of the current column are reduced modulo <code>p</code>
   * and the count starts again;
   * <li>for a larger prime the entries stay below <code>p^2</code>: one product of two residues is
   * below <code>p^2 &lt; 2^62</code>, so the sum of an entry and a product fits a
   * <code>long</code>, and a comparison replaces the remainder of every operation.
   * </ul>
   * Both give the same row.
   *
   * @return the leading column of the rest, or -1 if it vanishes; the row stays in
   *         <code>dense</code>, not yet monic, every column from <code>start</code> on reduced
   *         modulo <code>p</code>
   */
  private int reduceDense(long[] dense, int start, int columns, int[][] pivotColumns,
      long[][] pivotCoefficients) {
    final long p2 = p * p;
    final long limit = delayLimit;
    long applied = 0L;
    int lead = -1;
    for (int c = start; c < columns; c++) {
      long a = dense[c];
      if (a == 0L) {
        continue;
      }
      if (a >= p) {
        a %= p;
        dense[c] = a;
        if (a == 0L) {
          continue;
        }
      }
      int[] cols = pivotColumns[c];
      if (cols == null) {
        if (lead < 0) {
          lead = c;
        }
        continue;
      }
      long[] coefficients = pivotCoefficients[c];
      long factor = p - a;
      dense[c] = 0L;
      if (limit > 0L) {
        if (applied == limit) {
          for (int k = c + 1; k < columns; k++) {
            if (dense[k] >= p) {
              dense[k] %= p;
            }
          }
          applied = 0L;
        }
        applied++;
        for (int i = 1; i < cols.length; i++) {
          dense[cols[i]] += factor * coefficients[i];
        }
        continue;
      }
      for (int i = 1; i < cols.length; i++) {
        int col = cols[i];
        long value = dense[col] + factor * coefficients[i];
        dense[col] = value >= p2 ? value - p2 : value;
      }
    }
    return lead;
  }

  /** Make the dense row monic, store it as the pivot of <code>lead</code> and clear the array. */
  private void storePivot(long[] dense, int lead, int columns, int[][] pivotColumns,
      long[][] pivotCoefficients) {
    int count = 0;
    for (int c = lead; c < columns; c++) {
      if (dense[c] != 0L) {
        count++;
      }
    }
    int[] cols = new int[count];
    long[] coefficients = new long[count];
    long inverse = inverse(dense[lead]);
    int k = 0;
    for (int c = lead; c < columns; c++) {
      if (dense[c] != 0L) {
        cols[k] = c;
        coefficients[k++] = dense[c] * inverse % p;
        dense[c] = 0L;
      }
    }
    pivotColumns[lead] = cols;
    pivotCoefficients[lead] = coefficients;
  }

  private static Row toRow(int[] cols, long[] coefficients, int[] monomialOfColumn) {
    int[] mons = new int[cols.length];
    for (int i = 0; i < cols.length; i++) {
      mons[i] = monomialOfColumn[cols[i]];
    }
    return new Row(mons, coefficients.clone());
  }

  /** Add an element and update the critical pairs (Gebauer and Moeller). */
  private void add(Row h) {
    engine.checkTimeLimit();
    int index = basis.size();
    int lead = h.lead();
    // new pairs with every element which isn't redundant
    List<Pair> candidates = new ArrayList<Pair>();
    List<Boolean> coprimes = new ArrayList<Boolean>();
    for (int k = 0; k < index; k++) {
      if (!redundant.get(k)) {
        int l = lcm(basis.get(k).lead(), lead);
        candidates.add(new Pair(k, index, l, degrees.get(l)));
        coprimes.add(coprime(basis.get(k).lead(), lead));
      }
    }
    // the chain criterion among the new pairs: in the order of the degrees of their lcms, and of
    // equal lcms the coprime pairs first, a pair whose lcm is a multiple of an lcm met before isn't
    // needed. A coprime pair still removes the others with its lcm, but the product criterion
    // removes it as well.
    Integer[] byDegree = new Integer[candidates.size()];
    for (int i = 0; i < byDegree.length; i++) {
      byDegree[i] = i;
    }
    Arrays.sort(byDegree, (a, b) -> {
      int c = Integer.compare(candidates.get(a).degree, candidates.get(b).degree);
      if (c != 0) {
        return c;
      }
      c = Boolean.compare(!coprimes.get(a), !coprimes.get(b));
      return c != 0 ? c : Integer.compare(a, b);
    });
    List<int[]> minimalLcms = new ArrayList<int[]>();
    List<Pair> kept = new ArrayList<Pair>();
    for (int i : byDegree) {
      Pair pair = candidates.get(i);
      int[] l = monomials.get(pair.lcm);
      boolean needed = true;
      for (int k = 0; k < minimalLcms.size() && needed; k++) {
        needed = !divides(minimalLcms.get(k), l);
      }
      if (needed) {
        minimalLcms.add(l);
        if (!coprimes.get(i)) {
          // the product criterion
          kept.add(pair);
        }
      }
    }
    // the old pairs which the new leading monomial makes superfluous
    int[] leadExponents = monomials.get(lead);
    List<Pair> old = new ArrayList<Pair>(pairs.size());
    for (Pair pair : pairs) {
      int[] l = monomials.get(pair.lcm);
      if (divides(leadExponents, l)
          && !isLcm(monomials.get(basis.get(pair.first).lead()), leadExponents, l)
          && !isLcm(monomials.get(basis.get(pair.second).lead()), leadExponents, l)) {
        continue;
      }
      old.add(pair);
    }
    old.addAll(kept);
    pairs = old;
    for (int k = 0; k < index; k++) {
      if (!redundant.get(k) && divides(lead, basis.get(k).lead())) {
        redundant.set(k, Boolean.TRUE);
      }
    }
    basis.add(h);
    redundant.add(Boolean.FALSE);
  }

  /** The minimal basis, reduced as one matrix, the smallest leading monomial first. */
  private List<Polynomial> reducedBasis() {
    // an element whose leading monomial another one's divides isn't part of the minimal basis;
    // of equal leading monomials the first one stays
    List<Row> minimal = new ArrayList<Row>();
    for (int k = 0; k < basis.size(); k++) {
      if (redundant.get(k)) {
        continue;
      }
      if (k % TIME_CHECK_INTERVAL == 0) {
        engine.checkTimeLimit();
      }
      int lead = basis.get(k).lead();
      boolean divisible = false;
      for (int j = 0; j < basis.size() && !divisible; j++) {
        if (j != k && !redundant.get(j)) {
          int other = basis.get(j).lead();
          divisible = divides(other, lead) && (other != lead || j < k);
        }
      }
      if (!divisible) {
        minimal.add(basis.get(k));
      }
    }
    java.util.Set<Integer> leads = new java.util.HashSet<Integer>();
    for (Row row : minimal) {
      leads.add(row.lead());
    }
    List<Row> reducers = preprocess(minimal);
    reducers.addAll(minimal);
    List<Row> reduced = echelon(new ArrayList<Row>(), reducers, true, false);
    List<Row> result = new ArrayList<Row>();
    for (Row row : reduced) {
      if (leads.contains(row.lead())) {
        result.add(row);
      }
    }
    result.sort((a, b) -> compare(a.lead(), b.lead()));
    List<Polynomial> polynomials = new ArrayList<Polynomial>(result.size());
    for (Row row : result) {
      int[][] exponents = new int[row.monomials.length][];
      for (int i = 0; i < exponents.length; i++) {
        exponents[i] = exponents(row.monomials[i]).clone();
      }
      polynomials.add(new Polynomial(exponents, row.coefficients.clone()));
    }
    return polynomials;
  }
}
