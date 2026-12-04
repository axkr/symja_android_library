package org.matheclipse.core.eval;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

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
    return toPlus(johnson(f, g, engine));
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

  /** The sum of the terms, each as a sorted <code>Times</code>, in canonical order. */
  private IExpr toPlus(Terms terms) {
    int length = terms.keys.length;
    if (length == 0) {
      return F.C0;
    }
    int n = variables.size();
    IASTAppendable plus = F.PlusAlloc(length);
    for (int t = 0; t < length; t++) {
      long key = terms.keys[t];
      IRational coefficient = terms.coefficients[t];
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
      plus.append(term);
    }
    IExpr result = plus.oneIdentity0();
    if (result.isPlus()) {
      EvalAttributes.sortWithFlags((IASTMutable) result);
    }
    return result;
  }
}
