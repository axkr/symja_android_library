package org.matheclipse.core.eval;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The classical summation theorems for a terminating hypergeometric series
 * <code>pFq(a_1,...,a_p; b_1,...,b_q; z)</code> with an upper parameter <code>-N</code>, where
 * <code>N</code> stands for a non-negative integer, usually the symbolic number of terms of a
 * <code>Sum</code> less one:
 *
 * <ul>
 * <li>Chu-Vandermonde: <code>2F1(-N, b; c; 1) = (c-b)_N/(c)_N</code></li>
 * <li>Bailey: <code>2F1(-N, 1+N; c; 1/2)</code></li>
 * <li><code>2F1(-N, b; 2*b; 2)</code></li>
 * <li>Pfaff-Saalschuetz: the balanced <code>3F2(-N, a, b; c, 1+a+b-c-N; 1)</code></li>
 * <li>Dixon: the well-poised <code>3F2(a, b, c; 1+a-b, 1+a-c; 1)</code></li>
 * <li>Watson: <code>3F2(a, b, c; (a+b+1)/2, 2*c; 1)</code></li>
 * <li>Whipple: <code>3F2(a, 1-a, c; e, 1+2*c-e; 1)</code></li>
 * <li>Dougall: the very-well-poised
 * <code>5F4(a, 1+a/2, b, c, d; a/2, 1+a-b, 1+a-c, 1+a-d; 1)</code>
 * and the very-well-poised 2-balanced <code>7F6</code></li>
 * </ul>
 *
 * The results are written with Pochhammer symbols of index <code>N</code> (or <code>N/2</code>), so
 * that they hold for every non-negative integer <code>N</code> even if other parameters depend on
 * <code>N</code> too, like in <code>3F2(-2*n, -2*n, -2*n; 1, 1; 1)</code>. A Pochhammer symbol
 * <code>(x)_k</code> whose base decreases with <code>N</code> is written as
 * <code>(-1)^k*(1-x-k)_k</code>.
 */
public final class HypergeometricSummation {

  /** The parity of <code>N</code>. */
  private enum Parity {
    EVEN, ODD, UNKNOWN
  }

  private final EvalEngine engine;
  /** The number <code>N</code> of the terminating upper parameter <code>-N</code>. */
  private final IExpr n;
  private final IExpr minusN;
  /** The symbol of <code>N</code>, or <code>null</code> if it has none or several. */
  private final ISymbol symbol;

  private HypergeometricSummation(IExpr n, EvalEngine engine) {
    this.engine = engine;
    this.n = n;
    this.minusN = engine.evaluate(F.Negate(n));
    IAST variables = new VariablesSet(n).getVarList();
    this.symbol = variables.argSize() == 1 && variables.arg1().isSymbol()
        ? (ISymbol) variables.arg1()
        : null;
  }

  /**
   * The value of the terminating series <code>pFq(upper; lower; z)</code> by one of the classical
   * summation theorems.
   *
   * @param upper the upper parameters <code>{a_1,...,a_p}</code>, one of them <code>-N</code>
   * @param lower the lower parameters <code>{b_1,...,b_q}</code>
   * @param z the argument
   * @param n the number <code>N</code>, which stands for a non-negative integer
   * @param engine the evaluation engine
   * @return {@link F#NIL} if no theorem applies
   */
  public static @AllowNIL IExpr terminating(IAST upper, IAST lower, IExpr z, IExpr n,
      EvalEngine engine) {
    if (n.isNumber() || !z.isRational()) {
      return F.NIL;
    }
    HypergeometricSummation summation = new HypergeometricSummation(n, engine);
    List<IExpr> a = toList(upper);
    List<IExpr> b = toList(lower);
    IExpr result = summation.apply(a, b, (IRational) z);
    if (result.isNIL() && summation.cancelPairs(a, b)) {
      result = summation.apply(a, b, (IRational) z);
    }
    return result;
  }

  private static List<IExpr> toList(IAST list) {
    List<IExpr> result = new ArrayList<>(list.argSize());
    for (IExpr x : list) {
      result.add(x);
    }
    return result;
  }

  /**
   * Remove the parameters which are both upper and lower parameters, except <code>-N</code>.
   *
   * @return <code>true</code> if a pair was removed
   */
  private boolean cancelPairs(List<IExpr> a, List<IExpr> b) {
    boolean removed = false;
    for (int i = a.size() - 1; i >= 0; i--) {
      if (equal(a.get(i), minusN)) {
        continue;
      }
      int j = indexOf(b, a.get(i));
      if (j >= 0) {
        a.remove(i);
        b.remove(j);
        removed = true;
      }
    }
    return removed;
  }

  private @AllowNIL IExpr apply(List<IExpr> a, List<IExpr> b, IRational z) {
    if (indexOf(a, minusN) < 0) {
      return F.NIL;
    }
    int p = a.size();
    int q = b.size();
    if (p == 2 && q == 1) {
      if (z.isOne()) {
        return chuVandermonde(a, b.get(0));
      }
      if (z.equals(F.C1D2)) {
        return bailey(a, b.get(0));
      }
      if (z.equals(F.C2)) {
        return argumentTwo(a, b.get(0));
      }
      return F.NIL;
    }
    if (!z.isOne()) {
      return F.NIL;
    }
    if (p == 3 && q == 2) {
      IExpr result = saalschuetz(a, b);
      if (result.isPresent()) {
        return result;
      }
      result = dixon(a, b);
      if (result.isPresent()) {
        return result;
      }
      result = watson(a, b);
      if (result.isPresent()) {
        return result;
      }
      return whipple(a, b);
    }
    if (p == 5 && q == 4) {
      return dougall5F4(a, b);
    }
    if (p == 7 && q == 6) {
      return dougall7F6(a, b);
    }
    return F.NIL;
  }

  /** <code>2F1(-N, b; c; 1) = (c-b)_N/(c)_N</code>. */
  private IExpr chuVandermonde(List<IExpr> a, IExpr c) {
    IExpr b = others(a).get(0);
    return engine.evaluate(F.Divide(pochhammer(F.Subtract(c, b), n), pochhammer(c, n)));
  }

  /**
   * <code>2F1(-N, 1+N; c; 1/2) =
   * Sqrt(Pi)*2^(1-c)*Gamma(c)/(Gamma((c-N)/2)*Gamma((c+N+1)/2))</code>.
   */
  private @AllowNIL IExpr bailey(List<IExpr> a, IExpr c) {
    IExpr b = others(a).get(0);
    if (!equal(b, F.Plus(F.C1, n))) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(F.CSqrtPi, F.Power(F.C2, F.Subtract(F.C1, c)), F.Gamma(c),
        F.Power(F.Gamma(F.Times(F.C1D2, F.Subtract(c, n))), F.CN1),
        F.Power(F.Gamma(F.Times(F.C1D2, F.Plus(c, n, F.C1))), F.CN1)));
  }

  /**
   * <code>2F1(-N, b; 2*b; 2) = (1/2)_m/(b+1/2)_m</code> for <code>N = 2*m</code> and <code>0</code>
   * for an odd <code>N</code>.
   */
  private @AllowNIL IExpr argumentTwo(List<IExpr> a, IExpr c) {
    IExpr b = others(a).get(0);
    if (!equal(c, F.Times(F.C2, b))) {
      return F.NIL;
    }
    IExpr m = half();
    return evenPart(F.Divide(pochhammer(F.C1D2, m), pochhammer(F.Plus(b, F.C1D2), m)));
  }

  /**
   * Pfaff-Saalschuetz: <code>3F2(-N, a, b; c, d; 1) = (c-a)_N*(c-b)_N/((c)_N*(c-a-b)_N)</code> for
   * <code>c+d == 1+a+b-N</code>.
   */
  private @AllowNIL IExpr saalschuetz(List<IExpr> upper, List<IExpr> lower) {
    List<IExpr> ab = others(upper);
    IExpr a = ab.get(0);
    IExpr b = ab.get(1);
    IExpr c = lower.get(0);
    IExpr d = lower.get(1);
    if (!equal(F.Plus(c, d), F.Plus(F.C1, a, b, minusN))) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(pochhammer(F.Subtract(c, a), n),
        pochhammer(F.Subtract(c, b), n), F.Power(pochhammer(c, n), F.CN1),
        F.Power(pochhammer(F.Subtract(F.Subtract(c, a), b), n), F.CN1)));
  }

  /**
   * Dixon: <code>3F2(a, b, c; 1+a-b, 1+a-c; 1)</code>, which is
   * <code>(1+a)_N*(1+a/2-b)_N/((1+a/2)_N*(1+a-b)_N)</code> for <code>c = -N</code> and
   * <code>N!*(m+b+c)_m/(m!*(m+b)_m*(m+c)_m)</code> for <code>a = -N = -2*m</code> (<code>0</code>
   * for an odd <code>N</code>).
   */
  private @AllowNIL IExpr dixon(List<IExpr> upper, List<IExpr> lower) {
    // the case a = -N first: if b or c is -N too, the other form divides 0 by 0
    for (int i = 0; i < 3; i++) {
      IExpr a = upper.get(i);
      List<IExpr> bc = without(upper, i);
      if (!wellPoised(a, bc, lower)) {
        continue;
      }
      IExpr b = bc.get(0);
      IExpr c = bc.get(1);
      if (equal(a, minusN)) {
        IExpr m = half();
        return evenPart(F.Times(F.Factorial(n), pochhammer(F.Plus(m, b, c), m),
            F.Power(F.Times(F.Factorial(m), pochhammer(F.Plus(m, b), m),
                pochhammer(F.Plus(m, c), m)), F.CN1)));
      }
    }
    for (int i = 0; i < 3; i++) {
      IExpr a = upper.get(i);
      List<IExpr> bc = without(upper, i);
      if (!wellPoised(a, bc, lower)) {
        continue;
      }
      int j = indexOf(bc, minusN);
      if (j >= 0) {
        IExpr b = bc.get(1 - j);
        IExpr aHalf = F.Times(F.C1D2, a);
        return engine.evaluate(F.Times(pochhammer(F.Plus(F.C1, a), n),
            pochhammer(F.Subtract(F.Plus(F.C1, aHalf), b), n),
            F.Power(pochhammer(F.Plus(F.C1, aHalf), n), F.CN1),
            F.Power(pochhammer(F.Subtract(F.Plus(F.C1, a), b), n), F.CN1)));
      }
    }
    return F.NIL;
  }

  /**
   * Watson: <code>3F2(-N, b, c; (1-N+b)/2, 2*c; 1) =
   * (1/2)_m*(c-b/2+1/2)_m/((c+1/2)_m*(1/2-b/2)_m)</code> for <code>N = 2*m</code> and
   * <code>0</code> for an odd <code>N</code>.
   */
  private @AllowNIL IExpr watson(List<IExpr> upper, List<IExpr> lower) {
    List<IExpr> rest = others(upper);
    for (int i = 0; i < 2; i++) {
      IExpr b = rest.get(i);
      IExpr c = rest.get(1 - i);
      for (int j = 0; j < 2; j++) {
        if (equal(lower.get(j), F.Times(F.C2, c))
            && equal(lower.get(1 - j), F.Times(F.C1D2, F.Plus(F.C1, minusN, b)))) {
          IExpr m = half();
          IExpr bHalf = F.Times(F.C1D2, b);
          return evenPart(F.Times(pochhammer(F.C1D2, m),
              pochhammer(F.Plus(F.Subtract(c, bHalf), F.C1D2), m),
              F.Power(pochhammer(F.Plus(c, F.C1D2), m), F.CN1),
              F.Power(pochhammer(F.Subtract(F.C1D2, bHalf), m), F.CN1)));
        }
      }
    }
    return F.NIL;
  }

  /**
   * Whipple: <code>3F2(a, 1-a, c; e, f; 1) =
   * Pi*2^(1-2*c)*Gamma(e)*Gamma(f)
   * /(Gamma((a+e)/2)*Gamma((a+f)/2)*Gamma((1-a+e)/2)*Gamma((1-a+f)/2))</code>
   * for <code>e+f == 1+2*c</code>.
   */
  private @AllowNIL IExpr whipple(List<IExpr> upper, List<IExpr> lower) {
    IExpr e = lower.get(0);
    IExpr f = lower.get(1);
    for (int i = 0; i < 3; i++) {
      IExpr c = upper.get(i);
      List<IExpr> pair = without(upper, i);
      IExpr a = pair.get(0);
      if (equal(F.Plus(a, pair.get(1)), F.C1)
          && equal(F.Plus(e, f), F.Plus(F.C1, F.Times(F.C2, c)))) {
        IExpr oneMinusA = F.Subtract(F.C1, a);
        return engine.evaluate(F.Times(S.Pi, F.Power(F.C2, F.Subtract(F.C1, F.Times(F.C2, c))),
            F.Gamma(e), F.Gamma(f),
            F.Power(F.Times(F.Gamma(F.Times(F.C1D2, F.Plus(a, e))),
                F.Gamma(F.Times(F.C1D2, F.Plus(a, f))),
                F.Gamma(F.Times(F.C1D2, F.Plus(oneMinusA, e))),
                F.Gamma(F.Times(F.C1D2, F.Plus(oneMinusA, f)))), F.CN1)));
      }
    }
    return F.NIL;
  }

  /**
   * The upper parameters other than <code>a</code> (at <code>index</code>), <code>1+a/2</code> and
   * <code>-N</code> of a very well-poised series terminated by <code>-N</code>.
   *
   * @return <code>null</code> if the series isn't of this kind
   */
  private List<IExpr> terminatingParameters(IExpr a, List<IExpr> upper, int index,
      List<IExpr> lower) {
    List<IExpr> rest = veryWellPoised(a, upper, index, lower);
    if (rest == null) {
      return null;
    }
    int j = indexOf(rest, minusN);
    return j < 0 ? null : without(rest, j);
  }

  /**
   * Dougall: <code>5F4(a, 1+a/2, b, c, -N; a/2, 1+a-b, 1+a-c, 1+a+N; 1) =
   * (1+a)_N*(1+a-b-c)_N/((1+a-b)_N*(1+a-c)_N)</code>.
   */
  private @AllowNIL IExpr dougall5F4(List<IExpr> upper, List<IExpr> lower) {
    for (int i = 0; i < upper.size(); i++) {
      IExpr a = upper.get(i);
      List<IExpr> bc = terminatingParameters(a, upper, i, lower);
      if (bc == null) {
        continue;
      }
      IExpr b = bc.get(0);
      IExpr c = bc.get(1);
      IExpr a1 = F.Plus(F.C1, a);
      return engine.evaluate(F.Times(pochhammer(a1, n),
          pochhammer(F.Subtract(F.Subtract(a1, b), c), n),
          F.Power(pochhammer(F.Subtract(a1, b), n), F.CN1),
          F.Power(pochhammer(F.Subtract(a1, c), n), F.CN1)));
    }
    return F.NIL;
  }

  /**
   * Dougall: <code>7F6(a, 1+a/2, b, c, d, e, -N; a/2, 1+a-b, 1+a-c, 1+a-d, 1+a-e, 1+a+N; 1) =
   * (1+a)_N*(1+a-b-c)_N*(1+a-b-d)_N*(1+a-c-d)_N
   * /((1+a-b)_N*(1+a-c)_N*(1+a-d)_N*(1+a-b-c-d)_N)</code>
   * for <code>1+2*a == b+c+d+e-N</code>.
   */
  private @AllowNIL IExpr dougall7F6(List<IExpr> upper, List<IExpr> lower) {
    for (int i = 0; i < upper.size(); i++) {
      IExpr a = upper.get(i);
      List<IExpr> bcde = terminatingParameters(a, upper, i, lower);
      if (bcde == null) {
        continue;
      }
      IExpr b = bcde.get(0);
      IExpr c = bcde.get(1);
      IExpr d = bcde.get(2);
      IExpr e = bcde.get(3);
      if (!equal(F.Plus(F.C1, F.Times(F.C2, a)), F.Plus(b, c, d, e, minusN))) {
        continue;
      }
      IExpr a1 = F.Plus(F.C1, a);
      return engine.evaluate(F.Times(pochhammer(a1, n),
          pochhammer(F.Subtract(F.Subtract(a1, b), c), n),
          pochhammer(F.Subtract(F.Subtract(a1, b), d), n),
          pochhammer(F.Subtract(F.Subtract(a1, c), d), n),
          F.Power(F.Times(pochhammer(F.Subtract(a1, b), n), pochhammer(F.Subtract(a1, c), n),
              pochhammer(F.Subtract(a1, d), n),
              pochhammer(F.Subtract(F.Subtract(F.Subtract(a1, b), c), d), n)), F.CN1)));
    }
    return F.NIL;
  }

  /**
   * <code>true</code> if the lower parameters are <code>1+a-x</code> for the upper parameters
   * <code>x</code> in <code>rest</code>, in some order.
   */
  private boolean wellPoised(IExpr a, List<IExpr> rest, List<IExpr> lower) {
    if (rest.size() != lower.size()) {
      return false;
    }
    List<IExpr> open = new ArrayList<>(lower);
    for (IExpr x : rest) {
      int j = indexOf(open, F.Subtract(F.Plus(F.C1, a), x));
      if (j < 0) {
        return false;
      }
      open.remove(j);
    }
    return true;
  }

  /**
   * The upper parameters <code>x</code> paired with the lower parameters <code>1+a-x</code> of a
   * very-well-poised series with the upper parameters <code>a = upper[i]</code> and
   * <code>1+a/2</code> and the lower parameter <code>a/2</code>.
   *
   * @return <code>null</code> if the series isn't very-well-poised with this <code>a</code>
   */
  private List<IExpr> veryWellPoised(IExpr a, List<IExpr> upper, int i, List<IExpr> lower) {
    List<IExpr> rest = without(upper, i);
    int k = indexOf(rest, F.Plus(F.C1, F.Times(F.C1D2, a)));
    if (k < 0) {
      return null;
    }
    rest.remove(k);
    List<IExpr> restLower = new ArrayList<>(lower);
    int l = indexOf(restLower, F.Times(F.C1D2, a));
    if (l < 0) {
      return null;
    }
    restLower.remove(l);
    return wellPoised(a, rest, restLower) ? rest : null;
  }

  /** The upper parameters without one <code>-N</code>. */
  private List<IExpr> others(List<IExpr> upper) {
    return without(upper, indexOf(upper, minusN));
  }

  private static List<IExpr> without(List<IExpr> list, int i) {
    List<IExpr> result = new ArrayList<>(list);
    result.remove(i);
    return result;
  }

  private int indexOf(List<IExpr> list, IExpr value) {
    for (int i = 0; i < list.size(); i++) {
      if (equal(list.get(i), value)) {
        return i;
      }
    }
    return -1;
  }

  /** <code>true</code> if <code>x-y</code> expands to the exact zero. */
  private boolean equal(IExpr x, IExpr y) {
    engine.checkTimeLimit();
    return engine.evaluate(F.Expand(F.Subtract(x, y))).isZero();
  }

  /** <code>N/2</code>. */
  private IExpr half() {
    return engine.evaluate(F.Times(F.C1D2, n));
  }

  /**
   * <code>value</code> for an even <code>N</code> and <code>0</code> for an odd <code>N</code>.
   */
  private IExpr evenPart(IExpr value) {
    switch (parity()) {
      case EVEN:
        return engine.evaluate(value);
      case ODD:
        return F.C0;
      default:
        return engine.evaluate(F.Times(F.C1D2, F.Plus(F.C1, F.Power(F.CN1, n)), value));
    }
  }

  /** The parity of <code>N = k*s+j</code> for integers <code>k, j</code>. */
  private Parity parity() {
    if (symbol == null) {
      return Parity.UNKNOWN;
    }
    IExpr[] linear = n.linear(symbol);
    if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
        || !linear[1].isEven()) {
      return Parity.UNKNOWN;
    }
    return linear[0].isEven() ? Parity.EVEN : Parity.ODD;
  }

  /**
   * The Pochhammer symbol <code>(x)_k</code>. If <code>x</code> decreases with the symbol of
   * <code>N</code>, the factors are negative integers for integer parameters and the symbol is
   * written as <code>(-1)^k*(1-x-k)_k</code>, or as <code>(-1)^k*Gamma(1-x)/Gamma(1-x-k)</code> if
   * <code>1-x-k</code> decreases too.
   */
  private IExpr pochhammer(IExpr x, IExpr k) {
    x = engine.evaluate(x);
    if (decreases(x)) {
      IExpr reflected = engine.evaluate(F.Subtract(F.Subtract(F.C1, x), k));
      if (decreases(reflected)) {
        return F.Times(F.Power(F.CN1, k), F.Gamma(F.Subtract(F.C1, x)),
            F.Power(F.Gamma(reflected), F.CN1));
      }
      return F.Times(F.Power(F.CN1, k), pochhammerOrFactorials(reflected, k));
    }
    return pochhammerOrFactorials(x, k);
  }

  /**
   * <code>(x)_k</code>, as <code>(x+k-1)!/(x-1)!</code> if <code>x-1</code> and <code>k</code> are
   * non-negative rational multiples of the symbol of <code>N</code> plus non-negative rationals,
   * like <code>(1)_n = n!</code> and <code>(1+n)_n = (2*n)!/n!</code>.
   */
  private IExpr pochhammerOrFactorials(IExpr x, IExpr k) {
    IExpr xMinus1 = engine.evaluate(F.Subtract(x, F.C1));
    if (isNonNegativeIntegerForm(xMinus1) && isNonNegativeIntegerForm(k)) {
      return F.Times(F.Factorial(F.Plus(xMinus1, k)), F.Power(F.Factorial(xMinus1), F.CN1));
    }
    return F.Pochhammer(x, k);
  }

  /**
   * <code>true</code> for <code>i*s+j</code> with the symbol <code>s</code> of <code>N</code> and
   * rationals <code>i, j &gt;= 0</code>.
   */
  private boolean isNonNegativeIntegerForm(IExpr x) {
    if (x.isRational()) {
      return !x.isNegative();
    }
    if (symbol == null) {
      return false;
    }
    IExpr[] linear = x.linear(symbol);
    return linear != null && linear[0].isRational() && !linear[0].isNegative()
        && linear[1].isRational() && !linear[1].isNegative();
  }

  /**
   * <code>true</code> if <code>x</code> is linear in the symbol of <code>N</code> with a negative
   * slope.
   */
  private boolean decreases(IExpr x) {
    if (symbol == null) {
      return false;
    }
    IExpr[] linear = x.linear(symbol);
    return linear != null && linear[1].isRational() && linear[1].isNegative();
  }
}
