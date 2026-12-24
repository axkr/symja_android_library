package org.matheclipse.core.eval;

import java.util.ArrayList;
import java.util.List;
import com.google.common.math.LongMath;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.RulesData;

/**
 * The product of two sums of monomials with exact rational coefficients, computed with Johnson's
 * heap algorithm on packed exponent vectors.
 *
 * <p>
 * Each monomial's exponents are packed into one <code>long</code>, a fixed number of bits per
 * variable. Adding two keys multiplies the monomials, and comparing keys is a total order which
 * multiplication preserves. The heap holds one cursor per term of the smaller factor, so the terms
 * of the product come out in descending key order and equal monomials are combined as they appear.
 * The result is sorted into the canonical order of <code>Plus</code> at the end.
 *
 * <p>
 * {@link #power(IAST, int, EvalEngine)} expands a power of a sum of monomials on the same keys.
 */
public final class SparsePolynomialProduct {

  /** The most variables the packed exponent vector holds. */
  private static final int MAX_VARIABLES = 16;

  /** The terms of a sum: packed exponents, coefficients and the degree of each variable. */
  private static final class Terms {
    final long[] keys;
    final IRational[] coefficients;

    Terms(long[] keys, IRational[] coefficients) {
      this.keys = keys;
      this.coefficients = coefficients;
    }
  }

  /** The variables of both factors and their degrees in each factor. */
  private final List<ISymbol> variables = new ArrayList<>();
  private final List<int[]> degrees = new ArrayList<>();

  private int bitsPerVariable;
  private long fieldMask;

  private SparsePolynomialProduct() {}

  /**
   * The expanded product of the sums <code>plus0</code> and <code>plus1</code>.
   *
   * @return {@link F#NIL} if a term isn't a monomial in symbols without definitions, with a
   *         nonnegative integer exponent and a rational coefficient, or the exponents of the product
   *         don't fit into one <code>long</code>
   */
  public static @AllowNIL IExpr multiply(IAST plus0, IAST plus1, EvalEngine engine) {
    return new SparsePolynomialProduct().product(plus0, plus1, engine);
  }

  private @AllowNIL IExpr product(IAST plus0, IAST plus1, EvalEngine engine) {
    // the exponents of every term, unpacked: one row per term
    int[][] exponents0 = new int[plus0.argSize()][];
    IRational[] coefficients0 = new IRational[plus0.argSize()];
    if (!scan(plus0, 0, exponents0, coefficients0)) {
      return F.NIL;
    }
    int[][] exponents1 = new int[plus1.argSize()][];
    IRational[] coefficients1 = new IRational[plus1.argSize()];
    if (!scan(plus1, 1, exponents1, coefficients1)) {
      return F.NIL;
    }
    int n = variables.size();
    if (n == 0) {
      return F.NIL;
    }
    int maxDegree = 0;
    for (int[] d : degrees) {
      maxDegree = Math.max(maxDegree, d[0] + d[1]);
    }
    // one bit more than the largest degree of the product, so a field never carries into the next
    bitsPerVariable = 64 - Long.numberOfLeadingZeros(maxDegree);
    if (bitsPerVariable * n > 63) {
      return F.NIL;
    }
    fieldMask = (1L << bitsPerVariable) - 1L;
    Terms f = pack(exponents0, coefficients0);
    Terms g = pack(exponents1, coefficients1);
    if (f.keys.length > g.keys.length) {
      Terms t = f;
      f = g;
      g = t;
    }
    return toPlus(johnson(f, g, engine), engine);
  }

  /**
   * The expanded power <code>plus^exponent</code> of a sum of monomials.
   *
   * <p>
   * If the multinomial theorem produces about as many terms as the result has, its terms are
   * enumerated directly: each is one sum of keys and one product of coefficients. If many of its
   * terms combine, as in a dense univariate sum, the power is multiplied out with Johnson's
   * algorithm, one factor <code>plus</code> at a time.
   *
   * @param exponent <code>exponent &ge; 2</code>
   * @return {@link F#NIL} if a term isn't a monomial in symbols without definitions, with a
   *         nonnegative integer exponent and a rational coefficient, or the exponents of the power
   *         don't fit into one <code>long</code>
   */
  public static @AllowNIL IExpr power(IAST plus, int exponent, EvalEngine engine) {
    return new SparsePolynomialProduct().powerOf(plus, exponent, engine);
  }

  private @AllowNIL IExpr powerOf(IAST plus, int exponent, EvalEngine engine) {
    if (exponent < 2) {
      return F.NIL;
    }
    int[][] exponents = new int[plus.argSize()][];
    IRational[] coefficients = new IRational[plus.argSize()];
    if (!scan(plus, 0, exponents, coefficients)) {
      return F.NIL;
    }
    int n = variables.size();
    if (n == 0) {
      return F.NIL;
    }
    long maxDegree = 0;
    for (int[] d : degrees) {
      maxDegree = Math.max(maxDegree, (long) d[0] * exponent);
    }
    if (maxDegree > Integer.MAX_VALUE) {
      return F.NIL;
    }
    bitsPerVariable = 64 - Long.numberOfLeadingZeros(maxDegree);
    if (bitsPerVariable * n > 63) {
      return F.NIL;
    }
    fieldMask = (1L << bitsPerVariable) - 1L;
    Terms base = pack(exponents, coefficients);
    Terms result;
    switch (strategy(base.keys.length, exponent, engine)) {
      case MULTINOMIAL:
        result = multinomial(base, exponent, engine);
        if (result == null) {
          return F.NIL;
        }
        break;
      case REPEATED:
        result = base;
        for (int i = 2; i <= exponent; i++) {
          result = johnson(base, result, engine);
          // base^i has at most as many terms as the multinomial theorem gives for base^exponent,
          // whose number the term by term expansion checks against the limit at once
          if (result.keys.length > Config.MAX_AST_SIZE) {
            throw new ASTElementLimitExceeded(result.keys.length);
          }
        }
        break;
      default:
        // too expensive both ways: the term by term expansion reports the size of the result
        return F.NIL;
    }
    if (result.keys.length > Config.MAX_AST_SIZE) {
      throw new ASTElementLimitExceeded(result.keys.length);
    }
    return toPlus(result, engine);
  }

  /** Expand the power with the multinomial theorem. */
  private static final int MULTINOMIAL = 0;
  /** Expand the power by multiplying with the base <code>exponent-1</code> times. */
  private static final int REPEATED = 1;
  /** Both ways need at least <code>Integer.MAX_VALUE</code> steps. */
  private static final int TOO_EXPENSIVE = 2;

  /**
   * Compare the number of terms of the multinomial theorem with the number of heap steps of
   * multiplying by the base <code>exponent-1</code> times. The size of the power
   * <code>base^i</code> is bounded by the number of its compositions and by the product of
   * <code>i*degree+1</code> over the variables. The estimate of the heap steps grows at least like
   * <code>k*i^2/2</code>, so the loop stops after <code>O(sqrt(Integer.MAX_VALUE/k))</code> steps.
   *
   * @param k the number of terms of the base
   * @return {@link #MULTINOMIAL}, {@link #REPEATED} or {@link #TOO_EXPENSIVE} if both need at least
   *         <code>Integer.MAX_VALUE</code> steps, where the term by term expansion gives up too
   */
  private int strategy(int k, int exponent, EvalEngine engine) {
    final double compositions = binomial(exponent + k - 1, k - 1);
    final double limit = Math.min(compositions, Integer.MAX_VALUE);
    double repeated = 0.0;
    // the number of compositions of i into k parts, Binomial(i+k-1, k-1)
    double compositionsOfI = 1.0;
    for (int i = 1; i < exponent && repeated < limit; i++) {
      compositionsOfI = compositionsOfI * (i + k - 1) / i;
      double dense = 1.0;
      for (int[] d : degrees) {
        dense *= (double) i * d[0] + 1.0;
      }
      repeated += k * Math.min(compositionsOfI, dense);
      if ((i & 0x3FF) == 0) {
        engine.checkTimeLimit();
      }
    }
    if (compositions <= repeated) {
      return MULTINOMIAL;
    }
    return repeated < Integer.MAX_VALUE ? REPEATED : TOO_EXPENSIVE;
  }

  /** The binomial coefficient as a <code>double</code>, which may be infinite. */
  private static double binomial(int n, int k) {
    k = Math.min(k, n - k);
    double result = 1.0;
    for (int i = 1; i <= k && result < Double.MAX_VALUE; i++) {
      result = result * (n - k + i) / i;
    }
    return result;
  }

  /**
   * The terms of <code>base^exponent</code> by the multinomial theorem, enumerated depth first:
   * level <code>i</code> chooses the exponent <code>j[i]</code> of term <code>i</code> of the base
   * and carries the sum of keys and the product of
   * <code>Binomial(r[i], j[i])*c[i]^j[i]</code> to the next level, where <code>r[i]</code> is the
   * part of the exponent the previous levels left.
   *
   * @return <code>null</code> if there are more terms than an AST may have
   */
  private static Terms multinomial(Terms base, int exponent, EvalEngine engine) {
    final long[] keys = base.keys;
    final int k = keys.length;
    long count = LongMath.binomial(exponent + k - 1, k - 1);
    if (count > Config.MAX_AST_SIZE || count >= Integer.MAX_VALUE) {
      return null;
    }
    // the powers of the coefficients of the base
    IRational[][] coefficientPowers = new IRational[k][];
    for (int i = 0; i < k; i++) {
      IRational c = base.coefficients[i];
      IRational[] powers = new IRational[exponent + 1];
      powers[0] = F.C1;
      for (int j = 1; j <= exponent; j++) {
        if (c.isOne()) {
          powers[j] = F.C1;
        } else {
          powers[j] = powers[j - 1].multiply(c);
          if ((j & 0xFF) == 0) {
            engine.checkTimeLimit();
          }
        }
      }
      coefficientPowers[i] = powers;
    }
    long[] resultKeys = new long[(int) count];
    IRational[] resultCoefficients = new IRational[(int) count];
    int size = 0;

    int[] j = new int[k];
    int[] r = new int[k];
    long[] prefixKey = new long[k];
    IRational[] prefixCoefficient = new IRational[k];
    IInteger[] binomial = new IInteger[k];
    r[0] = exponent;
    prefixCoefficient[0] = F.C1;
    binomial[0] = F.C1;
    int level = 0;
    while (true) {
      if (level == k - 1 || r[level] == 0) {
        // the remaining exponent goes to term level, the terms after it get exponent 0
        int rest = r[level];
        IRational coefficient = prefixCoefficient[level];
        IRational power = coefficientPowers[level][rest];
        resultKeys[size] = prefixKey[level] + rest * keys[level];
        resultCoefficients[size++] = power.isOne() ? coefficient : coefficient.multiply(power);
        if ((size & 0xFFF) == 0) {
          engine.checkTimeLimit();
        }
        // backtrack to the deepest level whose exponent can grow
        level--;
        while (level >= 0 && j[level] == r[level]) {
          level--;
        }
        if (level < 0) {
          break;
        }
        int next = ++j[level];
        binomial[level] = binomial[level].multiply(r[level] - next + 1).div(next);
      }
      // descend with exponent j[level] for term level
      int jl = j[level];
      IRational coefficient = prefixCoefficient[level];
      if (!binomial[level].isOne()) {
        coefficient = coefficient.multiply(binomial[level]);
      }
      IRational power = coefficientPowers[level][jl];
      if (!power.isOne()) {
        coefficient = coefficient.multiply(power);
      }
      prefixCoefficient[level + 1] = coefficient;
      prefixKey[level + 1] = prefixKey[level] + jl * keys[level];
      r[level + 1] = r[level] - jl;
      level++;
      j[level] = 0;
      binomial[level] = F.C1;
    }
    return combine(resultKeys, resultCoefficients, size);
  }

  /** Combine the terms with equal keys and drop the zero terms. */
  private static Terms combine(long[] keys, IRational[] coefficients, int size) {
    long[] unique = java.util.Arrays.copyOf(keys, size);
    java.util.Arrays.sort(unique);
    int uniqueSize = 0;
    for (int i = 0; i < size; i++) {
      if (uniqueSize == 0 || unique[uniqueSize - 1] != unique[i]) {
        unique[uniqueSize++] = unique[i];
      }
    }
    IRational[] sums;
    if (uniqueSize == size) {
      // all monomials are different
      unique = keys;
      sums = coefficients;
    } else {
      sums = new IRational[uniqueSize];
      for (int i = 0; i < size; i++) {
        int index = java.util.Arrays.binarySearch(unique, 0, uniqueSize, keys[i]);
        sums[index] = sums[index] == null ? coefficients[i] : sums[index].add(coefficients[i]);
      }
    }
    int count = 0;
    long[] resultKeys = new long[uniqueSize];
    IRational[] resultCoefficients = new IRational[uniqueSize];
    for (int i = 0; i < uniqueSize; i++) {
      if (!sums[i].isZero()) {
        resultKeys[count] = unique[i];
        resultCoefficients[count++] = sums[i];
      }
    }
    return new Terms(java.util.Arrays.copyOf(resultKeys, count),
        java.util.Arrays.copyOf(resultCoefficients, count));
  }

  /**
   * Collect the coefficient and the exponents of every term of <code>plus</code> into
   * <code>exponents</code> and <code>coefficients</code>.
   *
   * @param factor <code>0</code> or <code>1</code>: the factor whose degrees are recorded
   * @return <code>false</code> if a term isn't a monomial
   */
  private boolean scan(IAST plus, int factor, int[][] exponents, IRational[] coefficients) {
    for (int i = 1; i < plus.size(); i++) {
      IExpr term = plus.get(i);
      IRational coefficient = F.C1;
      int[] row = new int[MAX_VARIABLES];
      if (term.isRational()) {
        coefficient = (IRational) term;
      } else if (term.isTimes()) {
        IAST times = (IAST) term;
        int start = 1;
        if (times.arg1().isRational()) {
          coefficient = (IRational) times.arg1();
          start = 2;
        }
        for (int j = start; j < times.size(); j++) {
          if (!factor(times.get(j), factor, row)) {
            return false;
          }
        }
      } else if (!factor(term, factor, row)) {
        return false;
      }
      exponents[i - 1] = row;
      coefficients[i - 1] = coefficient;
    }
    return true;
  }

  /**
   * Add the exponent of the power of a variable <code>expr</code> to <code>row</code>.
   *
   * @return <code>false</code> if <code>expr</code> is no variable or no power of a variable with
   *         a positive machine integer exponent
   */
  private boolean factor(IExpr expr, int factor, int[] row) {
    IExpr base = expr;
    int exponent = 1;
    if (expr.isPower()) {
      base = expr.base();
      exponent = expr.exponent().toIntDefault();
      // half the int range leaves room for the sum of the degrees of both factors
      if (exponent <= 0 || exponent > Integer.MAX_VALUE / 4) {
        return false;
      }
    }
    int index = variableIndex(base);
    if (index < 0) {
      return false;
    }
    row[index] += exponent;
    int[] d = degrees.get(index);
    d[factor] = Math.max(d[factor], row[index]);
    return true;
  }

  /**
   * The index of the variable <code>expr</code>, added if it is new.
   *
   * @return <code>-1</code> if <code>expr</code> isn't a symbol without definitions or there are
   *         too many variables
   */
  private int variableIndex(IExpr expr) {
    if (!expr.isSymbol() || expr.isBuiltInSymbol()) {
      return -1;
    }
    ISymbol symbol = (ISymbol) expr;
    for (int i = 0; i < variables.size(); i++) {
      if (variables.get(i) == symbol) {
        return i;
      }
    }
    if (variables.size() >= MAX_VARIABLES || symbol.hasAssignedSymbolValue()
        || symbol.getRulesData() != null) {
      return -1;
    }
    variables.add(symbol);
    degrees.add(new int[2]);
    return variables.size() - 1;
  }

  /** Pack the rows of exponents into keys, sorted descending, combining equal monomials. */
  private Terms pack(int[][] exponents, IRational[] coefficients) {
    int length = exponents.length;
    long[] keys = new long[length];
    Integer[] order = new Integer[length];
    for (int i = 0; i < length; i++) {
      long key = 0L;
      for (int v = 0; v < variables.size(); v++) {
        key |= ((long) exponents[i][v]) << (v * bitsPerVariable);
      }
      keys[i] = key;
      order[i] = i;
    }
    java.util.Arrays.sort(order, (a, b) -> Long.compare(keys[b], keys[a]));
    long[] sortedKeys = new long[length];
    IRational[] sortedCoefficients = new IRational[length];
    int count = 0;
    for (int i = 0; i < length; i++) {
      long key = keys[order[i]];
      IRational coefficient = coefficients[order[i]];
      if (count > 0 && sortedKeys[count - 1] == key) {
        sortedCoefficients[count - 1] = sortedCoefficients[count - 1].add(coefficient);
      } else {
        sortedKeys[count] = key;
        sortedCoefficients[count++] = coefficient;
      }
    }
    return new Terms(java.util.Arrays.copyOf(sortedKeys, count),
        java.util.Arrays.copyOf(sortedCoefficients, count));
  }

  /**
   * Johnson's algorithm: the product of <code>f</code> and <code>g</code> in descending key order.
   * Cursor <code>(i, j)</code> stands for the term <code>f[i]*g[j]</code>; the heap holds at most
   * one cursor per term of <code>f</code>. Cursor <code>(i+1, 0)</code> enters when
   * <code>(i, 0)</code> leaves, so terms of <code>f</code> join only when their products can be
   * the largest.
   */
  private static Terms johnson(Terms f, Terms g, EvalEngine engine) {
    final long[] fk = f.keys;
    final long[] gk = g.keys;
    final int n = fk.length;
    final int m = gk.length;
    // the heap: key and cursor of each entry
    long[] heapKey = new long[n + 1];
    int[] heapI = new int[n + 1];
    int[] heapJ = new int[n + 1];
    int size = 0;
    int capacity = Math.max(16, n + m);
    long[] resultKeys = new long[capacity];
    IRational[] resultCoefficients = new IRational[capacity];
    int count = 0;
    if (n > 0 && m > 0) {
      size = push(heapKey, heapI, heapJ, size, fk[0] + gk[0], 0, 0);
    }
    long pops = 0;
    while (size > 0) {
      long key = heapKey[0];
      IRational sum = null;
      // pop every cursor with this key
      while (size > 0 && heapKey[0] == key) {
        int i = heapI[0];
        int j = heapJ[0];
        size = pop(heapKey, heapI, heapJ, size);
        IRational product = f.coefficients[i].multiply(g.coefficients[j]);
        sum = sum == null ? product : sum.add(product);
        if (j == 0 && i + 1 < n) {
          size = push(heapKey, heapI, heapJ, size, fk[i + 1] + gk[0], i + 1, 0);
        }
        if (j + 1 < m) {
          size = push(heapKey, heapI, heapJ, size, fk[i] + gk[j + 1], i, j + 1);
        }
        if ((++pops & 0xFFF) == 0) {
          engine.checkTimeLimit();
        }
      }
      if (!sum.isZero()) {
        if (count == resultKeys.length) {
          int grown = count + (count >> 1) + 1;
          resultKeys = java.util.Arrays.copyOf(resultKeys, grown);
          resultCoefficients = java.util.Arrays.copyOf(resultCoefficients, grown);
        }
        resultKeys[count] = key;
        resultCoefficients[count++] = sum;
      }
    }
    return new Terms(java.util.Arrays.copyOf(resultKeys, count),
        java.util.Arrays.copyOf(resultCoefficients, count));
  }

  /** Insert an entry into the max-heap of <code>size</code> entries; returns the new size. */
  private static int push(long[] heapKey, int[] heapI, int[] heapJ, int size, long key, int i,
      int j) {
    int k = size;
    while (k > 0) {
      int parent = (k - 1) >>> 1;
      if (heapKey[parent] >= key) {
        break;
      }
      heapKey[k] = heapKey[parent];
      heapI[k] = heapI[parent];
      heapJ[k] = heapJ[parent];
      k = parent;
    }
    heapKey[k] = key;
    heapI[k] = i;
    heapJ[k] = j;
    return size + 1;
  }

  /** Remove the largest entry of the max-heap of <code>size</code> entries; returns the new size. */
  private static int pop(long[] heapKey, int[] heapI, int[] heapJ, int size) {
    size--;
    if (size == 0) {
      return 0;
    }
    long key = heapKey[size];
    int i = heapI[size];
    int j = heapJ[size];
    int k = 0;
    while (true) {
      int child = 2 * k + 1;
      if (child >= size) {
        break;
      }
      if (child + 1 < size && heapKey[child + 1] > heapKey[child]) {
        child++;
      }
      if (heapKey[child] <= key) {
        break;
      }
      heapKey[k] = heapKey[child];
      heapI[k] = heapI[child];
      heapJ[k] = heapJ[child];
      k = child;
    }
    heapKey[k] = key;
    heapI[k] = i;
    heapJ[k] = j;
    return size;
  }

  /**
   * Is a sum of products of powers of the variables with rational coefficients, built in canonical
   * order, a fixed point of the evaluator? The variables have no values or rules (see
   * {@link #variableIndex(IExpr)}). The engine must not be in numeric mode, which turns the
   * rational coefficients into numbers, <code>Plus</code> and <code>Times</code> must have no rules,
   * and every rule of <code>Power</code> must have a built-in symbol as base, like the built-in
   * rules for <code>E^(I*Pi*n)</code>, so that it can't match a power of a variable.
   */
  private static boolean isStampable(EvalEngine engine) {
    if (engine.isNumericMode() || hasRules(S.Plus) || hasRules(S.Times)) {
      return false;
    }
    RulesData rules = S.Power.getRulesData();
    if (rules == null) {
      return true;
    }
    if (rules.hasUpRules()) {
      return false;
    }
    for (IExpr lhs : rules.getEqualDownRules().keySet()) {
      if (!hasBuiltinBase(lhs)) {
        return false;
      }
    }
    for (IPatternMatcher matcher : rules.patternDownRules()) {
      if (!hasBuiltinBase(matcher.getLHS())) {
        return false;
      }
    }
    return true;
  }

  private static boolean hasRules(ISymbol symbol) {
    RulesData rules = symbol.getRulesData();
    return rules != null && rules.isDefinitionsPresent();
  }

  private static boolean hasBuiltinBase(IExpr lhs) {
    return lhs.isPower() && lhs.base().isBuiltInSymbol();
  }

  /**
   * The sum of the terms, each as a sorted <code>Times</code>, in canonical order. If no rule can
   * change them, the sum and its parts are stamped as evaluated, so the evaluator doesn't run over
   * every term once more.
   */
  private IExpr toPlus(Terms terms, EvalEngine engine) {
    int length = terms.keys.length;
    if (length == 0) {
      return F.C0;
    }
    final boolean stamp = isStampable(engine);
    int n = variables.size();
    IASTAppendable plus = F.PlusAlloc(length);
    for (int t = 0; t < length; t++) {
      long key = terms.keys[t];
      // a sum of fractions like -7/6+1/6 is still the fraction -1/1
      IRational coefficient = terms.coefficients[t].normalize();
      IASTAppendable times = F.TimesAlloc(n + 1);
      if (!coefficient.isOne()) {
        times.append(coefficient);
      }
      for (int v = 0; v < n; v++) {
        int exponent = (int) ((key >>> (v * bitsPerVariable)) & fieldMask);
        if (exponent == 1) {
          times.append(variables.get(v));
        } else if (exponent > 1) {
          times.append(F.Power(variables.get(v), F.ZZ(exponent)));
        }
      }
      IExpr term = times.oneIdentity1();
      if (term.isTimes()) {
        EvalAttributes.sortWithFlags((IASTMutable) term);
      }
      if (stamp && term.isAST()) {
        IAST ast = (IAST) term;
        for (int i = 1; i < ast.size(); i++) {
          if (ast.get(i).isAST()) {
            engine.stampConstructedFixedPoint((IAST) ast.get(i));
          }
        }
        engine.stampConstructedFixedPoint(ast);
      }
      plus.append(term);
    }
    IExpr result = plus.oneIdentity0();
    if (result.isPlus()) {
      EvalAttributes.sortWithFlags((IASTMutable) result);
      if (stamp) {
        engine.stampConstructedFixedPoint((IAST) result);
      }
    }
    return result;
  }
}
