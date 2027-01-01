package org.matheclipse.core.reflection.system;

import static org.matheclipse.core.expression.F.C0;
import static org.matheclipse.core.expression.F.C1;
import static org.matheclipse.core.expression.F.C1D2;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Subtract;
import static org.matheclipse.core.expression.F.Times;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.ListFunctions;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.HypergeometricSummation;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.Iterator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DifferenceRootExpr;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IIterator;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.Matcher;
import org.matheclipse.core.reflection.system.rulesets.SumRules;
import org.matheclipse.parser.client.ParserConfig;
import com.google.common.base.Suppliers;

public class Sum extends ListFunctions.Table implements SumRules {

  /**
   * Closed-form evaluation of infinite sums of a hypergeometric term
   * <code>Sum(term, {var, from, Infinity})</code>.
   *
   * <p>
   * The summand is recognized as hypergeometric through its term ratio <code>t(var+1)/t(var)</code>
   * (see {@link Sum#hypergeometricRatio}). After shifting the summation index to start at
   * <code>0</code> the ratio is factored into
   * <code>z * Product(var+a_i) / ((var+1) * Product(var+b_j))</code> to read off the upper
   * parameters <code>a_i</code>, the lower parameters <code>b_j</code> and the argument
   * <code>z</code> of a generalized hypergeometric function. The result is
   * <code>t(from) * pFq(a; b; z)</code>, which is handed to the
   * {@code Hypergeometric0F1/1F1/2F1/PFQ} evaluators for a closed form. A result is only returned
   * if it is free of unevaluated hypergeometric/sum heads and passes a numeric check.
   */
  private final static class SumHypergeometric {

    private SumHypergeometric() {}

    /**
     * <code>Sum(term, {var, from, to})</code> for a hypergeometric <code>term</code>, an integer
     * <code>from &gt;= 0</code> and a symbolic <code>to</code>, if the series stops by itself after
     * <code>to</code>: an upper parameter is <code>from-to</code>, as for <code>Binomial(n,k)^3</code>
     * summed up to <code>n</code>. The result is <code>t(from)*pFq(a; b; z)</code>, or its closed
     * form by a classical summation theorem, see {@link HypergeometricSummation}. A symbolic
     * <code>from</code> is shifted to <code>0</code>; then only a closed form is returned.
     *
     * @param theoremsOnly if <code>true</code>, return only a closed form of a summation theorem
     * @return {@link F#NIL} if the sum isn't of this kind
     */
    public static IExpr terminatingSum(IExpr term, ISymbol var, IExpr from, IExpr to,
        boolean theoremsOnly, EvalEngine engine) {
      try {
        if (to.isNumber() || !to.isFree(var, true)) {
          return F.NIL;
        }
        if (!from.isInteger()) {
          // a symbolic lower bound: sum from 0 to to-from, the result needs a closed form
          IExpr count = engine.evaluate(F.Subtract(to, from));
          if (from.isNumber() || !from.isFree(var, true) || count.isNumber()) {
            return F.NIL;
          }
          IExpr shifted = engine.evaluate(F.xreplace(term, var, F.Plus(var, from)));
          IExpr result = terminatingSum(shifted, var, F.C0, count, theoremsOnly, engine);
          return isClosedForm(result) ? result : F.NIL;
        }
        IExpr[] parameters = parameters(term, var, from, engine);
        if (parameters == null) {
          return F.NIL;
        }
        IAST aList = (IAST) parameters[0];
        IAST bList = (IAST) parameters[1];
        IExpr stop = engine.evaluate(F.Subtract(from, to));
        if (!aList.exists(a -> a.equals(stop))) {
          return F.NIL;
        }
        IExpr firstTerm = engine.evaluate(F.xreplace(term, var, from));
        if (theoremsOnly) {
          // the classical summation theorems for the -N of a terminating series
          IExpr closed = HypergeometricSummation.terminating(aList, bList, parameters[2],
              engine.evaluate(F.Negate(stop)), engine);
          if (closed.isPresent()) {
            IExpr count = engine.evaluate(F.Negate(stop));
            IExpr candidate = cancelBoundBinomials(
                reflectedPochhammers(engine.evaluate(F.Times(firstTerm, closed)), count, engine),
                count, engine);
            candidate = refineForIntegers(candidate, to, engine);
            if (candidate.isFreeAST(S.Sum)
                && agreesOnSmallBounds(candidate, term, var, from, to, engine)) {
              return SumZeilberger.agreesForIntegerParameter(candidate, term, var, from, to,
                  engine) ? candidate
                      : SumZeilberger.regularize(candidate, term, var, from, to, engine);
            }
          }
          return F.NIL;
        }
        IExpr hyper = buildHypergeometric(aList, bList, parameters[2], engine);
        IExpr result = engine.evaluate(F.Times(firstTerm, hyper));
        if (!result.isFreeAST(S.Sum) || !agreesOnSmallBounds(result, term, var, from, to, engine)) {
          return F.NIL;
        }
        return SumZeilberger.agreesForIntegerParameter(result, term, var, from, to, engine)
            ? result
            : SumZeilberger.regularize(result, term, var, from, to, engine);
      } catch (RuntimeException rex) {
        return F.NIL;
      }
    }

    /**
     * <code>result</code> with each <code>Pochhammer(c-count, count)</code> written as
     * <code>(-1)^count*Pochhammer(1-c, count)</code> for a <code>c</code> without
     * <code>count</code>, and <code>Pochhammer(1/2, count)</code> by
     * <code>Binomial(2*count, count)</code>. The first form has a parameter which depends on the
     * bound, and hides that <code>Binomial(2*n,n)*n!/Pochhammer(1/2,n)</code> is <code>4^n</code>.
     */
    private static IExpr reflectedPochhammers(IExpr result, IExpr count, EvalEngine engine) {
      final IExpr reflected = result.replaceAll(x -> {
        if (x.isAST(S.Pochhammer, 3) && x.second().equals(count)
            && !x.first().isFree(count, true)) {
          final IExpr c = engine.evaluate(F.Expand(F.Plus(x.first(), count)));
          if (c.isFree(count, true)) {
            return F.Times(F.Power(F.CN1, count), F.Pochhammer(F.Subtract(F.C1, c), count));
          }
        }
        return F.NIL;
      });
      if (reflected.isNIL()) {
        return result;
      }
      final IExpr factorials = F.subst(engine.evaluate(reflected), x -> {
        if (x.isAST(S.Pochhammer, 3) && x.second().equals(count)) {
          if (x.first().isOne()) {
            return F.Factorial(count);
          }
          if (x.first().equals(F.C1D2)) {
            return F.Times(F.Binomial(F.Times(F.C2, count), count), F.Factorial(count),
                F.Power(F.C4, F.Negate(count)));
          }
        }
        return F.NIL;
      });
      final IExpr simplified = engine.evaluate(factorials);
      return simplified.leafCount() < result.leafCount() ? simplified : result;
    }

    /**
     * <code>result</code> with each <code>Binomial(x, count)</code> written as
     * <code>(-1)^count*Pochhammer(-x, count)/count!</code> if a Pochhammer symbol cancels then, like
     * <code>Binomial(m,n)/Pochhammer(-m,n)</code>, which is 0/0 for an integer <code>m</code> with
     * <code>0 &lt;= m &lt; n</code>. A remaining <code>(-1)^count*Pochhammer(y,count)/count!</code>
     * becomes <code>Binomial(-y, count)</code> again.
     */
    private static IExpr cancelBoundBinomials(IExpr result, IExpr count, EvalEngine engine) {
      IExpr rewritten = result.replaceAll(x -> x.isAST(S.Binomial, 3) && x.second().equals(count)
          ? F.Times(F.Power(F.CN1, count), F.Pochhammer(F.Negate(x.first()), count),
              F.Power(F.Factorial(count), F.CN1))
          : F.NIL);
      if (rewritten.isNIL()) {
        return result;
      }
      IExpr evaluated = engine.evaluate(rewritten);
      if (countPochhammers(evaluated) >= countPochhammers(rewritten)) {
        return result;
      }
      if (evaluated.isTimes()) {
        IAST times = (IAST) evaluated;
        int sign = times.indexOf(F.Power(F.CN1, count));
        int factorial = times.indexOf(F.Power(F.Factorial(count), F.CN1));
        int pochhammer =
            times.indexOf(x -> x.isAST(S.Pochhammer, 3) && x.second().equals(count));
        if (sign > 0 && factorial > 0 && pochhammer > 0) {
          IASTAppendable binomial = times.copyAppendable();
          binomial.set(pochhammer,
              F.Binomial(F.Negate(times.get(pochhammer).first()), count));
          binomial.set(sign, F.C1);
          binomial.set(factorial, F.C1);
          return engine.evaluate(binomial);
        }
      }
      return evaluated;
    }

    /** The number of <code>Pochhammer</code> subexpressions of <code>expr</code>. */
    private static int countPochhammers(IExpr expr) {
      if (expr.isAST(S.Pochhammer, 3)) {
        return 1;
      }
      int count = 0;
      if (expr.isAST()) {
        for (IExpr arg : (IAST) expr) {
          count += countPochhammers(arg);
        }
      }
      return count;
    }

    /**
     * Simplify powers like <code>(-1)^(2*n)</code> in <code>result</code> for integer values of
     * the symbols of the upper bound <code>to</code>.
     */
    private static IExpr refineForIntegers(IExpr result, IExpr to, EvalEngine engine) {
      IAST symbols = new VariablesSet(to).getVarList();
      if (symbols.argSize() != 1 || result.isFree(x -> x.isPower() && x.base().isNumber(), true)) {
        return result;
      }
      IExpr refined =
          engine.evalQuiet(F.Refine(result, F.Element(symbols.arg1(), S.Integers)));
      return refined.isPresent() && refined.isFreeAST(S.Refine) ? refined : result;
    }

    /**
     * The parameters <code>{a, b, z}</code> of the hypergeometric series
     * <code>Sum(term, {var, from, Infinity}) = t(from)*pFq(a; b; z)</code>.
     *
     * @return <code>null</code> if <code>term</code> isn't a hypergeometric term whose ratio splits
     *         into linear factors
     */
    private static IExpr[] parameters(IExpr term, ISymbol var, IExpr from, EvalEngine engine) {
      return from.isInteger() && !from.isNegative() ? parametersFrom(term, var, from, engine)
          : null;
    }

    /** {@link #parameters} for a lower limit which may be symbolic. */
    private static IExpr[] parametersFrom(IExpr term, ISymbol var, IExpr from,
        EvalEngine engine) {
      IExpr[] ratio = Sum.hypergeometricRatio(term, var, engine);
      if (ratio == null) {
        return null;
      }
      // shift the summation index to start at 0: ratio(from + var)
      IExpr num = engine.evaluate(F.Expand(F.xreplace(ratio[0], var, F.Plus(from, var))));
      IExpr den = engine.evaluate(F.Expand(F.xreplace(ratio[1], var, F.Plus(from, var))));
      int degNum = degreeOf(num, var, engine);
      int degDen = degreeOf(den, var, engine);
      if (degNum < 0 || degDen < 0) {
        return null;
      }
      IExpr lcNum = engine.evaluate(F.Coefficient(num, var, F.ZZ(degNum)));
      IExpr lcDen = engine.evaluate(F.Coefficient(den, var, F.ZZ(degDen)));
      if (lcDen.isZero()) {
        return null;
      }
      IExpr z = engine.evaluate(F.Divide(lcNum, lcDen));

      List<IExpr> upperRoots = roots(num, var, engine);
      List<IExpr> lowerRoots = roots(den, var, engine);
      if (upperRoots == null || lowerRoots == null) {
        return null;
      }

      // upper parameters a_i = -root_i of the numerator
      IASTAppendable aList = F.ListAlloc(upperRoots.size() + 1);
      for (IExpr r : upperRoots) {
        aList.append(engine.evaluate(F.Negate(r)));
      }
      // the (var+1) factor accounts for the 1/n! of the hypergeometric series
      boolean removedFactorial = false;
      IASTAppendable bList = F.ListAlloc(lowerRoots.size());
      for (IExpr r : lowerRoots) {
        if (!removedFactorial && engine.evaluate(F.Plus(r, F.C1)).isZero()) {
          removedFactorial = true;
          continue;
        }
        bList.append(engine.evaluate(F.Negate(r)));
      }
      if (!removedFactorial) {
        // multiply numerator and denominator by (var+1): adds an upper parameter 1
        aList.append(F.C1);
      }

      return new IExpr[] {aList, bList, z};
    }

    /**
     * Evaluate <code>Sum(term, {var, from, Infinity})</code> for a hypergeometric <code>term</code>
     * and a non-negative integer <code>from</code>.
     *
     * @return the closed form or {@link F#NIL}
     */
    public static IExpr sumToInfinity(IExpr term, ISymbol var, IExpr from, EvalEngine engine) {
      try {
        IExpr[] parameters = parameters(term, var, from, engine);
        if (parameters == null) {
          return F.NIL;
        }
        IAST aList = (IAST) parameters[0];
        IAST bList = (IAST) parameters[1];
        IExpr z = parameters[2];

        // --- CONVERGENCE CHECK ---
        int p = aList.argSize();
        int q = bList.argSize();
        if (p == q + 1) {
          IExpr absZ = engine.evaluate(F.Abs(z));
          // Diverges strictly for |z| > 1
          if (engine.evalTrue(F.Greater(absZ, F.C1))) {
            Errors.printMessage(S.Sum, "div", F.List(), engine);
            return F.NIL;
          }
          // Pure geometric series (p=1, q=0) also diverges strictly on the boundary |z| >= 1
          if (p == 1 && q == 0 && engine.evalTrue(F.GreaterEqual(absZ, F.C1))) {
            Errors.printMessage(S.Sum, "div", F.List(), engine);
            return F.NIL;
          }
        } else if (p > q + 1) {
          // Radius of convergence is 0
          if (engine.evalTrue(F.Unequal(z, F.C0))) {
            Errors.printMessage(S.Sum, "div", F.List(), engine);
            return F.NIL;
          }
        }

        IExpr hyper = buildHypergeometric(aList, bList, z, engine);
        if (hyper.isNIL()) {
          return fromZero(term, var, from, engine);
        }
        IExpr firstTerm = engine.evaluate(F.xreplace(term, var, from));
        // the first term 0 with a pole of the series isn't the result
        IExpr result = engine.evalQuiet(F.Times(firstTerm, hyper));
        if (!result.isFree(
            x -> x.isAST(S.Gamma, 3) && x.first().isZero() && x.second().isNegativeResult(),
            false)) {
          // the real value: -I*Pi-Gamma(0,-2) is ExpIntegralEi(2)
          result = engine.evalQuiet(F.FunctionExpand(result));
        }
        if (!isClosedForm(result)) {
          // a lower limit past 0 adds parameters: y^k/k!^2 from 2 is 1F2(1; 3, 3; y)
          return fromZero(term, var, from, engine);
        }
        if (p == q + 1 && z.isOne() && result.isSpecialsFree()) {
          // the partial sums converge too slowly to be compared with the result
          return convergesAtOne(term, var, from, firstTerm, aList, bList, engine) ? result : F.NIL;
        }
        if (!numericallyVerify(term, var, from, result, p <= q ? F.NIL : z, aList, bList,
            engine)) {
          return fromZero(term, var, from, engine);
        }
        return result;
      } catch (RuntimeException rex) {
        return F.NIL;
      }
    }

    /**
     * The partial sum of an entire series as the series without its tail:
     * <code>Sum(1/(2*k)!,{k,0,n})</code> is
     * <code>Cosh(1)-HypergeometricPFQ({1},{n+3/2,n+2},1/4)/(2*n+2)!</code>.
     *
     * @return {@link F#NIL} if the term isn't of this kind or the series has no closed form
     */
    static @AllowNIL IExpr withoutTail(IExpr term, ISymbol var, IExpr from, IExpr to,
        EvalEngine engine) {
      if (!from.isInteger() || from.isNegative() || !to.isFree(var)
          || to.isNumericFunction(true)) {
        return F.NIL;
      }
      final IExpr next = engine.evaluate(F.Plus(to, F.C1));
      final IExpr[] parameters = parametersFrom(term, var, next, engine);
      if (parameters == null || parameters[0].argSize() > parameters[1].argSize()
          || !parameters[0].isFree(x -> x.isPower() && x.exponent().isFraction(), true)
          || !parameters[1].isFree(x -> x.isPower() && x.exponent().isFraction(), true)) {
        return F.NIL;
      }
      final IExpr series = sumToInfinity(term, var, from, engine);
      if (series.isNIL() || !series.isFree(x -> x == S.Sum || x == S.HypergeometricPFQ, true)) {
        return F.NIL;
      }
      final IExpr first = engine.evaluate(F.xreplace(term, var, next));
      final IExpr result = engine.evaluate(F.Subtract(series, F.Times(first,
          F.HypergeometricPFQ(parameters[0], parameters[1], parameters[2]))));
      return agreesOnSmallBounds(result, term, var, from, to, engine) ? result : F.NIL;
    }

    /** The number of terms compared in {@link #convergesAtOne}. */
    private static final int VERIFY_TERMS_AT_ONE = 24;

    /**
     * Whether the hypergeometric series with the numeric parameters <code>aList</code>,
     * <code>bList</code> converges at <code>1</code> and, times <code>firstTerm</code>, has the
     * terms of <code>Sum(term, {var, from, Infinity})</code>.
     */
    private static boolean convergesAtOne(IExpr term, ISymbol var, IExpr from, IExpr firstTerm,
        IAST aList, IAST bList, EvalEngine engine) {
      final org.hipparchus.complex.Complex[] a = numericValues(aList, F.CEmptyList, engine);
      final org.hipparchus.complex.Complex[] b = numericValues(bList, F.CEmptyList, engine);
      final int first = from.toIntDefault();
      if (a == null || b == null || F.isNotPresent(first)) {
        return false;
      }
      double excess = 0.0;
      for (org.hipparchus.complex.Complex ai : a) {
        excess -= ai.getReal();
      }
      for (org.hipparchus.complex.Complex bj : b) {
        excess += bj.getReal();
      }
      if (!(excess > 1.0e-9)) {
        return false;
      }
      org.hipparchus.complex.Complex expected = engine.evalQuiet(F.N(firstTerm)).evalfcNaN();
      for (int n = 0; n < VERIFY_TERMS_AT_ONE; n++) {
        final org.hipparchus.complex.Complex value =
            engine.evalQuiet(F.N(F.xreplace(term, var, F.ZZ(first + n)))).evalfcNaN();
        if (value.isNaN() || expected.isNaN()
            || !(value.subtract(expected).norm() <= 1.0e-9 * expected.norm())) {
          return false;
        }
        expected = expected.divide(n + 1.0);
        for (org.hipparchus.complex.Complex ai : a) {
          expected = expected.multiply(ai.add(n));
        }
        for (org.hipparchus.complex.Complex bj : b) {
          expected = expected.divide(bj.add(n));
        }
      }
      return true;
    }

    /** The largest lower limit {@link #fromZero} subtracts the terms below. */
    private static final int MAX_HEAD_TERMS = 20;

    /**
     * <code>Sum(term, {var, 0, Infinity})</code> minus the terms below <code>from</code>, if
     * <code>term</code> is finite at those indices.
     *
     * @return {@link F#NIL} if <code>from</code> isn't a small positive integer, or the sum from 0
     *         has no closed form
     */
    private static @AllowNIL IExpr fromZero(IExpr term, ISymbol var, IExpr from, EvalEngine engine) {
      int n = from.toIntDefault();
      if (n <= 0 || n > MAX_HEAD_TERMS) {
        return F.NIL;
      }
      IASTAppendable head = F.PlusAlloc(n);
      for (int k = 0; k < n; k++) {
        IExpr value = engine.evalQuiet(F.xreplace(term, var, F.ZZ(k)));
        if (!value.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate(), true)) {
          return F.NIL;
        }
        head.append(value);
      }
      IExpr sum = sumToInfinity(term, var, F.C0, engine);
      if (sum.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Subtract(sum, head.oneIdentity0()));
    }

    /**
     * Build the most specific generalized hypergeometric function for the given parameter lists.
     */
    private static IExpr buildHypergeometric(IAST aList, IAST bList, IExpr z, EvalEngine engine) {
      int na = aList.argSize();
      int nb = bList.argSize();
      if (na == 0 && nb == 1) {
        IExpr hyper = engine.evaluate(F.Hypergeometric0F1(bList.arg1(), z));
        return hyper.isAST(S.Hypergeometric0F1) ? besselForm0F1(bList.arg1(), z, engine) : hyper;
      }
      if (na == 1 && nb == 0) {
        // 1F0(a; ; z) = (1-z)^(-a)
        return engine.evaluate(F.Power(F.Subtract(F.C1, z), F.Negate(aList.arg1())));
      }
      if (na == 1 && nb == 1) {
        return engine.evaluate(F.Hypergeometric1F1(aList.arg1(), bList.arg1(), z));
      }
      if (na == 2 && nb == 1) {
        return engine.evaluate(F.Hypergeometric2F1(aList.arg1(), aList.arg2(), bList.arg1(), z));
      }
      return engine.evaluate(F.HypergeometricPFQ(aList, bList, z));
    }

    /**
     * <code>0F1(;b;z) = Gamma(b)*s^(1-b)*BesselI(b-1, 2*s)</code> with <code>s^2 == z</code>, or
     * <code>Gamma(b)*s^(1-b)*BesselJ(b-1, 2*s)</code> with <code>s^2 == -z</code> if the numeric
     * coefficient of <code>z</code> is negative (or negative imaginary). Both are the same entire
     * function of <code>z</code> for either root <code>s</code>, so <code>s</code> is written as
     * <code>Sqrt(c)*Sqrt(w)</code> for <code>z == c*w</code>.
     */
    private static @AllowNIL IExpr besselForm0F1(IExpr b, IExpr z, EvalEngine engine) {
      IExpr c = F.C1;
      IExpr w = z;
      if (z.isNumber()) {
        c = z;
        w = F.C1;
      } else if (z.isTimes() && z.first().isNumber()) {
        c = z.first();
        w = ((IAST) z).rest().oneIdentity1();
      }
      IExpr head = S.BesselI;
      if (c.isNumber()) {
        IExpr re = c.re();
        IExpr im = c.im();
        if (re.isNegative() || (re.isZero() && im.isNegative())) {
          head = S.BesselJ;
          c = c.negate();
        }
      }
      IExpr s = engine.evaluate(F.Times(F.Sqrt(c), F.Sqrt(w)));
      IExpr nu = engine.evaluate(F.Subtract(b, F.C1));
      return engine.evaluate(F.Times(F.Gamma(b), F.Power(s, F.Negate(nu)),
          F.binaryAST2(head, nu, F.Times(F.C2, s))));
    }

    /**
     * <code>Sum(term, {var, from, Infinity})</code> for a hypergeometric <code>term</code> as a
     * hypergeometric function, also if that function has no simpler form. The first terms may be
     * <code>0</code>, as <code>Binomial(2*k-2,k-1)</code> for <code>k == 0</code>.
     *
     * @return {@link F#NIL} if the term isn't hypergeometric or the series isn't known to converge
     */
    public static @AllowNIL IExpr hypergeometricFunction(IExpr term, ISymbol var, IExpr from,
        EvalEngine engine) {
      int first = from.toIntDefault();
      if (F.isNotPresent(first) || first < 0) {
        return F.NIL;
      }
      IExpr firstTerm = engine.evalQuiet(F.xreplace(term, var, F.ZZ(first)));
      for (int i = 0; firstTerm.isZero(); i++) {
        if (i >= MAX_HEAD_TERMS) {
          return F.NIL;
        }
        first++;
        firstTerm = engine.evalQuiet(F.xreplace(term, var, F.ZZ(first)));
      }
      final IExpr direct = seriesFrom(term, var, F.ZZ(first), firstTerm, engine);
      if (first == 0 || first > MAX_HEAD_TERMS) {
        return direct;
      }
      // the parameters are the simplest ones for the lower limit 0:
      // 4*x*HypergeometricPFQ({1,3/2,3/2},{2,2},16*x) is Hypergeometric2F1(1/2,1/2,1,16*x)-1
      IASTAppendable head = F.PlusAlloc(first);
      for (int k = 0; k < first; k++) {
        IExpr value = engine.evalQuiet(F.xreplace(term, var, F.ZZ(k)));
        if (!value.isSpecialsFree()) {
          return direct;
        }
        head.append(value);
      }
      IExpr fromZero =
          seriesFrom(term, var, F.C0, engine.evalQuiet(F.xreplace(term, var, F.C0)), engine);
      if (fromZero.isNIL()) {
        return direct;
      }
      fromZero = engine.evaluate(F.Subtract(fromZero, head.oneIdentity0()));
      if (direct.isNIL()) {
        return fromZero;
      }
      final boolean isGeneral = !direct.isFreeAST(S.HypergeometricPFQ);
      if (isGeneral != !fromZero.isFreeAST(S.HypergeometricPFQ)) {
        return isGeneral ? fromZero : direct;
      }
      return fromZero.leafCount() < direct.leafCount() ? fromZero : direct;
    }

    /** {@link #hypergeometricFunction} for a <code>firstTerm</code> which isn't <code>0</code>. */
    private static @AllowNIL IExpr seriesFrom(IExpr term, ISymbol var, IInteger from,
        IExpr firstTerm, EvalEngine engine) {
      if (firstTerm.isZero() || !firstTerm.isSpecialsFree()) {
        return F.NIL;
      }
      try {
        final IExpr[] parameters = parameters(term, var, from, engine);
        if (parameters == null) {
          return F.NIL;
        }
        final IAST aList = (IAST) parameters[0];
        final IAST bList = (IAST) parameters[1];
        final IExpr z = parameters[2];
        if (aList.argSize() > bList.argSize() + 1
            || !aList.isFree(x -> x.isPower() && x.exponent().isFraction(), true)
            || !bList.isFree(x -> x.isPower() && x.exponent().isFraction(), true)
            || bList.exists(b -> b.isInteger() && !b.isPositive())) {
          // no series, or an irreducible polynomial in the term
          return F.NIL;
        }
        final IExpr value = TimeLimits.callOrNil(engine,
            () -> withoutSymbolicFactors(firstTerm, aList, bList, z, engine),
            MachineProfile.millis(SYMBOLIC_FACTORS_MILLIS));
        if (value.isNIL()) {
          return F.NIL;
        }
        final IExpr result = engine.evaluate(value);
        if (!result.isSpecialsFree()) {
          return F.NIL;
        }
        if (aList.argSize() == bList.argSize() + 1 && z.isOne()) {
          return convergesAtOne(term, var, from, firstTerm, aList, bList, engine) ? result : F.NIL;
        }
        return numericallyVerify(term, var, from, result,
            aList.argSize() <= bList.argSize() ? F.NIL : z, aList, bList, engine) ? result : F.NIL;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
    }

    /** The most factors of the summand with a symbol in {@link #withoutSymbolicFactors}. */
    private static final int MAX_SYMBOLIC_FACTORS = 16;

    /** The time for the coefficients and functions in {@link #withoutSymbolicFactors}. */
    private static final long SYMBOLIC_FACTORS_MILLIS = 5_000L;

    /**
     * <code>factor</code> times the hypergeometric function of the parameters. The factors
     * <code>(k+c)*...*(k+c+m-1)</code> of the summand with a symbol in <code>c</code> give an upper
     * parameter <code>c+m</code> and a lower one <code>c</code>, where the function has a pole for
     * <code>c == 0</code>. The product of all these factors is a polynomial in the summation index
     * <code>k</code>, written as a sum of the falling factorials <code>k*(k-1)*...*(k-j+1)</code>.
     * Each of these gives a function with all other parameters raised by <code>j</code>, and
     * <code>factor</code> cancels the <code>c</code> in the denominator.
     */
    private static @AllowNIL IExpr withoutSymbolicFactors(IExpr factor, IAST aList, IAST bList,
        IExpr z, EvalEngine engine) {
      IAST a = aList;
      IAST b = bList;
      // the coefficients of the falling factorials
      final java.util.List<IExpr> falling = new ArrayList<>();
      falling.add(F.C1);
      final IASTAppendable denominator = F.TimesAlloc(MAX_SYMBOLIC_FACTORS);
      for (int i = 1; i <= b.argSize();) {
        final IExpr c = b.get(i);
        final int j = c.isNumericFunction(true) ? 0
            : symbolicFactors(a, c, MAX_SYMBOLIC_FACTORS - denominator.argSize(), engine);
        if (j == 0) {
          i++;
          continue;
        }
        final int m = engine.evaluate(F.Together(F.Subtract(a.get(j), c))).toIntDefault();
        for (int l = 0; l < m; l++) {
          engine.checkTimeLimit();
          final IExpr shift = engine.evaluate(F.Plus(c, F.ZZ(l)));
          denominator.append(shift);
          // (k+shift)*k*(k-1)*...*(k-n+1) == k*(k-1)*...*(k-n) + (n+shift)*k*(k-1)*...*(k-n+1)
          falling.add(F.C0);
          for (int n = falling.size() - 1; n >= 0; n--) {
            falling.set(n,
                engine.evaluate(F.Expand(F.Plus(n > 0 ? falling.get(n - 1) : F.C0,
                    F.Times(F.Plus(F.ZZ(n), shift), falling.get(n))))));
          }
        }
        a = a.removeAtCopy(j);
        b = b.removeAtCopy(i);
      }
      final int size = falling.size();
      final IASTAppendable sum = F.PlusAlloc(size);
      IExpr next = engine.evaluate(F.Divide(factor, denominator.oneIdentity1()));
      for (int j = 0; j < size; j++) {
        engine.checkTimeLimit();
        final IExpr value = reducedHypergeometric(a, b, z, engine);
        if (value.isNIL()) {
          return F.NIL;
        }
        sum.append(F.Times(size == 1 ? factor
            : engine.evaluate(F.Cancel(F.Together(F.Times(next, falling.get(j))))), value));
        if (j < size - 1) {
          next = engine
              .evaluate(F.Times(next, z, product(a), F.Power(product(b), F.CN1)));
          a = shifted(a, F.C1, engine);
          b = shifted(b, F.C1, engine);
        }
      }
      return sum.oneIdentity1();
    }

    /**
     * The index of a parameter in <code>aList</code> which is <code>c</code> plus an integer from
     * <code>1</code> to <code>max</code>, or <code>0</code>.
     */
    private static int symbolicFactors(IAST aList, IExpr c, int max, EvalEngine engine) {
      return aList.indexOf(a -> {
        final int m = engine.evaluate(F.Together(F.Subtract(a, c))).toIntDefault();
        return m >= 1 && m <= max;
      });
    }

    /**
     * The generalized hypergeometric function for the parameters <code>aList</code>,
     * <code>bList</code>, written with functions of fewer parameters if one of these holds:
     * <ul>
     * <li>an upper parameter is <code>1</code> and a lower one <code>2</code>: these are the terms
     * of a function with all other parameters less <code>1</code>, from the second one on,
     * <li>an upper parameter is <code>b+1</code> for a lower one <code>b</code>: the quotient of
     * the Pochhammer symbols is <code>1+k/b</code>,
     * <li>Clausen's formula for the parameters <code>{1/2,1/2,1/2}, {1,1}</code>.
     * </ul>
     */
    private static @AllowNIL IExpr reducedHypergeometric(IAST aList, IAST bList, IExpr z,
        EvalEngine engine) {
      final IExpr direct = buildHypergeometric(aList, bList, z, engine);
      final int p = aList.argSize();
      final int q = bList.argSize();
      if (p > 3 || q > 2 || p < 1 || q < 1 || direct.isNIL() || isClosedForm(direct)) {
        return direct;
      }
      final int one = aList.indexOf(F.C1);
      final int two = bList.indexOf(F.C2);
      if (one > 0 && two > 0) {
        final IAST a = shifted(aList.removeAtCopy(one), F.CN1, engine);
        final IAST b = shifted(bList.removeAtCopy(two), F.CN1, engine);
        if (!a.exists(x -> x.isZero()) && !b.exists(x -> x.isInteger() && !x.isPositive())) {
          final IExpr reduced = reducedHypergeometric(a, b, z, engine);
          if (reduced.isNIL()) {
            return direct;
          }
          final IExpr factor =
              F.Times(product(b), F.Power(F.Times(product(a), z), F.CN1));
          return engine.evaluate(F.Times(factor, F.Plus(F.CN1, reduced)));
        }
      }
      if (p == 3 && q == 2) {
        for (int i = 1; i <= q; i++) {
          final IExpr b = bList.get(i);
          final int j = aList.indexOf(engine.evaluate(F.Plus(F.C1, b)));
          if (j > 0) {
            final IAST a = aList.removeAtCopy(j);
            final IAST c = bList.removeAtCopy(i);
            final IExpr factor =
                F.Times(z, product(a), F.Power(F.Times(product(c), b), F.CN1));
            return engine.evaluate(F.Plus(buildHypergeometric(a, c, z, engine), F.Times(factor,
                buildHypergeometric(shifted(a, F.C1, engine), shifted(c, F.C1, engine), z,
                    engine))));
          }
        }
        if (aList.forAll(x -> x.equals(F.C1D2)) && bList.forAll(x -> x.isOne())) {
          // (2*EllipticK((1-Sqrt(1-z))/2)/Pi)^2
          return engine.evaluate(F.Times(F.C4, F.Power(S.Pi, F.CN2), F.Sqr(F.EllipticK(
              F.Times(F.C1D2, F.Subtract(F.C1, F.Sqrt(F.Subtract(F.C1, z))))))));
        }
      }
      return direct;
    }

    private static IAST shifted(IAST list, IExpr shift, EvalEngine engine) {
      return list.map(x -> engine.evaluate(F.Plus(x, shift)), 1);
    }

    private static IExpr product(IAST list) {
      return list.apply(S.Times).oneIdentity1();
    }

    /** A result counts as a closed form only if free of unevaluated sum/hypergeometric heads. */
    private static boolean isClosedForm(IExpr result) {
      return result.isPresent() //
          && result.isFreeAST(S.Sum) //
          && result.isFreeAST(S.HypergeometricPFQ) //
          && result.isFreeAST(S.Hypergeometric0F1) //
          && result.isFreeAST(S.Hypergeometric1F1) //
          && result.isFreeAST(S.Hypergeometric2F1);
    }

    /**
     * The multiset of roots of <code>poly</code> in <code>var</code>, or <code>null</code> if the
     * polynomial cannot be split completely into linear factors over the roots found by
     * {@code Solve}.
     */
    private static List<IExpr> roots(IExpr poly, ISymbol var, EvalEngine engine) {
      List<IExpr> result = new ArrayList<>();
      int d = degreeOf(poly, var, engine);
      if (d <= 0) {
        return result;
      }
      // the ratio of a product of Pochhammer symbols and factorials splits into linear factors;
      // Solve would build radicals of the expanded polynomial in the free parameters
      List<IExpr> alphas = linearFactorRoots(poly, var, engine);
      if (alphas != null) {
        for (IExpr alpha : alphas) {
          result.add(engine.evaluate(F.Negate(alpha)));
        }
        return result;
      }
      IExpr p = poly;
      // a polynomial Solve can't split only means the method doesn't apply: no message
      IExpr solutions = engine.evalQuiet(F.SolveDistinct(F.Equal(poly, F.C0), var));
      if (!solutions.isList() || !solutions.isFree(S.Root, true)) {
        // no closed form with a parameter Root(...), and the division by x-Root(...) is slow
        return null;
      }
      for (IExpr sol : (IAST) solutions) {
        if (sol.isList() && sol.size() >= 2 && sol.first().isRuleAST()) {
          IExpr root = engine.evaluate(sol.first().second());
          IExpr factor = F.Subtract(var, root);
          while (true) {
            // a Root(...) object isn't a polynomial coefficient: no division, no message
            IExpr remainder = engine.evalQuiet(F.PolynomialRemainder(p, factor, var));
            if (!remainder.isZero()) {
              break;
            }
            result.add(root);
            p = engine.evaluate(F.PolynomialQuotient(p, factor, var));
          }
        }
      }
      if (degreeOf(p, var, engine) > 0) {
        // could not fully factor -> not a nice hypergeometric term
        return null;
      }
      return result;
    }

    /** The values tried for the free parameters in {@link #numericallyVerify}. */
    private static final double[] VERIFY_SAMPLES = {0.3, 0.1, 0.03, 0.01};

    /** The terms of the partial sum in {@link #numericallyVerify} for <code>Abs(z) &lt;= 1/2</code>. */
    private static final int VERIFY_TERMS = 120;

    /** The most terms of the partial sum in {@link #numericallyVerify}, for a larger <code>z</code>. */
    private static final int VERIFY_MAX_TERMS = 1500;

    /**
     * Confirm <code>Sum(term, {var, from, from+N})</code> approaches <code>result</code>
     * numerically, in complex arithmetic. The free parameters are set to the first value of
     * {@link #VERIFY_SAMPLES} which keeps the argument <code>z</code> of a series with radius 1
     * inside the unit disk, and the partial sum takes enough terms to converge there: more than
     * {@link #VERIFY_TERMS} for <code>Abs(z) &gt; 1/2</code>, as for a constant <code>z</code>, and
     * at most {@link #VERIFY_MAX_TERMS}.
     *
     * @param z the argument of the hypergeometric series with radius of convergence 1, or
     *        {@link F#NIL} for a series which converges everywhere
     */
    private static boolean numericallyVerify(IExpr term, ISymbol var, IExpr from, IExpr result,
        IExpr z, IAST aList, IAST bList, EvalEngine engine) {
      try {
        int fromInt = from.toIntDefault();
        if (fromInt == Integer.MIN_VALUE) {
          return false;
        }
        IAST variables = new VariablesSet(term).getVarList();
        for (double sample : VERIFY_SAMPLES) {
          IASTAppendable rules = F.ListAlloc(variables.size());
          for (IExpr v : variables) {
            if (!v.equals(var)) {
              rules.append(F.Rule(v, F.num(sample)));
            }
          }
          int terms = VERIFY_TERMS;
          if (z.isPresent()) {
            org.hipparchus.complex.Complex zValue =
                engine.evalQuiet(F.N(F.ReplaceAll(z, rules))).evalfcNaN();
            if (zValue.isNaN() || zValue.norm() >= 1.0) {
              continue;
            }
            if (zValue.norm() > 0.5) {
              // Abs(z)^terms below 10^-13
              double needed = Math.ceil(-30.0 / Math.log(zValue.norm()));
              if (needed > VERIFY_MAX_TERMS) {
                continue;
              }
              terms = Math.max(terms, (int) needed);
            }
          }
          org.hipparchus.complex.Complex partial = org.hipparchus.complex.Complex.ZERO;
          org.hipparchus.complex.Complex summand = org.hipparchus.complex.Complex.NaN;
          for (int k = fromInt; k <= fromInt + VERIFY_TERMS; k++) {
            // tiny terms underflow: no General::munfl from this check
            summand = engine.evalQuiet(F.N(F.ReplaceAll(F.xreplace(term, var, F.ZZ(k)), rules)))
                .evalfcNaN();
            if (summand.isNaN()) {
              return false;
            }
            partial = partial.add(summand);
          }
          if (terms > VERIFY_TERMS) {
            // factors like Pochhammer(0.3, k) and k! overflow separately: the later terms by the
            // ratio of consecutive terms, z*Product(k+a)/(Product(k+b)*(k+1)) for the k-th term
            // of the series
            org.hipparchus.complex.Complex zValue =
                engine.evalQuiet(F.N(F.ReplaceAll(z, rules))).evalfcNaN();
            org.hipparchus.complex.Complex[] a = numericValues(aList, rules, engine);
            org.hipparchus.complex.Complex[] b = numericValues(bList, rules, engine);
            if (a == null || b == null) {
              return false;
            }
            for (int n = VERIFY_TERMS; n < terms; n++) {
              if ((n & 63) == 0) {
                engine.checkTimeLimit();
              }
              org.hipparchus.complex.Complex ratio = zValue.divide(n + 1.0);
              for (org.hipparchus.complex.Complex ai : a) {
                ratio = ratio.multiply(ai.add(n));
              }
              for (org.hipparchus.complex.Complex bj : b) {
                ratio = ratio.divide(bj.add(n));
              }
              summand = summand.multiply(ratio);
              if (summand.isNaN()) {
                return false;
              }
              partial = partial.add(summand);
            }
          }
          org.hipparchus.complex.Complex closed =
              engine.evalQuiet(F.N(F.ReplaceAll(result, rules))).evalfcNaN();
          if (closed.isNaN()) {
            return false;
          }
          return partial.subtract(closed).norm() < 1.0e-6 * Math.max(1.0, closed.norm());
        }
        return false;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return false;
      }
    }
  }


  /**
   * The values of the <code>parameters</code> with the <code>rules</code> applied, or
   * <code>null</code> if one isn't numeric.
   */
  private static org.hipparchus.complex.Complex[] numericValues(IAST parameters, IAST rules,
      EvalEngine engine) {
    org.hipparchus.complex.Complex[] values =
        new org.hipparchus.complex.Complex[parameters.argSize()];
    for (int i = 1; i < parameters.size(); i++) {
      values[i - 1] = engine.evalQuiet(F.N(F.ReplaceAll(parameters.get(i), rules))).evalfcNaN();
      if (values[i - 1].isNaN()) {
        return null;
      }
    }
    return values;
  }

  private static com.google.common.base.Supplier<Matcher> MATCHER1;

  /** The largest sum whose head terms are expanded against the sum from 1. */
  private static final int MAX_SPLIT_EXPAND_LEAVES = 200;

  /** The largest power of a sum in the summand which is multiplied out. */
  private static final int MAX_SPLIT_EXPAND_POWER = 8;

  /** The largest number of terms of the multiplied out summand which are summed one by one. */
  private static final int MAX_SPLIT_EXPAND_TERMS = 24;

  /** The largest step for which the root of unity filter is tried. */
  private static final int ROOT_FILTER_MAX_STEP = 12;

  public Sum() {}

  private static Matcher matcher1() {
    return MATCHER1.get();
  }

  /** The largest exponent of a power sum which is factored in a short time. */
  private static final int MAX_FACTORED_POWER = 32;

  /**
   * The summand evaluates with the indices bound, so a symbol whose value mentions an index, as
   * <code>r</code> in <code>r = n^2; Sum(r, {n, 1, k})</code>, means that value. The symbolic
   * methods take the held summand as it is and would read such a symbol as a constant, so its value
   * is written into the summand. A summand with a held call, such as an assignment or local
   * variables, is left alone.
   *
   * @param ast a call of {@link S#Sum} or {@link S#Product}
   * @return {@link F#NIL} if the summand has no such symbol
   */
  static IAST withIndexDependentValues(IAST ast) {
    if (ast.argSize() < 2) {
      return F.NIL;
    }
    final IExpr summand = ast.arg1();
    final Predicate<IExpr> dependent = x -> x.isSymbol() && x.isVariable()
        && ((ISymbol) x).hasAssignedSymbolValue()
        && mentionsIndex(((ISymbol) x).assignedValue(), ast);
    if (summand.isFree(dependent, false) || !summand.isFree(Sum::isHeldCall, true)) {
      return F.NIL;
    }
    return ast.setAtCopy(1,
        F.subst(summand, x -> dependent.test(x) ? ((ISymbol) x).assignedValue() : F.NIL));
  }

  /** A call which doesn't evaluate all its arguments, a nested sum or product aside. */
  private static boolean isHeldCall(IExpr x) {
    return x.isAST() && x.head().isSymbol() && !x.isAST(S.Sum) && !x.isAST(S.Product)
        && (((ISymbol) x.head()).getAttributes() & ISymbol.HOLDALL) != 0;
  }

  /**
   * The sum of the powers <code>i^p</code> of the integers up to a symbol is a polynomial in that
   * symbol, given with its factors: <code>Sum(i^2, {i, 1, n})</code> is
   * <code>1/6*n*(1+n)*(1+2*n)</code>.
   * <p>
   * The polynomial is factored with its exact coefficients, also in the numeric mode of
   * <code>N(expr, precision)</code>: a factorization of the inexact polynomial has approximate
   * roots.
   *
   * @param summand the summand
   * @param iterator <code>{i, from, to}</code>
   * @return {@link F#NIL} if the sum has not this form
   */
  private static @AllowNIL IExpr factoredPowerSum(IExpr summand, IAST iterator,
      EvalEngine engine) {
    if (iterator.isAST3() && summand.isPower() && summand.base().equals(iterator.arg1())
        && iterator.arg1().isSymbol() && summand.exponent().isInteger()
        && summand.exponent().isPositive()
        && summand.exponent().toIntDefault() <= MAX_FACTORED_POWER
        && (iterator.arg2().isZero() || iterator.arg2().isOne())
        && iterator.arg3().isVariable()) {
      return engine.evaluateNonNumeric(F.Factor(sumPowerFormula((ISymbol) iterator.arg1(),
          (IInteger) summand.exponent(), iterator.arg2(), iterator.arg3())));
    }
    return F.NIL;
  }

  private static boolean mentionsIndex(IExpr value, IAST ast) {
    for (int i = 2; i < ast.size(); i++) {
      IExpr index = ast.get(i).isList() && ast.get(i).argSize() >= 1 ? ast.get(i).first() : ast.get(i);
      if (index.isSymbol() && !value.isFree(index)) {
        return true;
      }
    }
    return false;
  }

  private static final IBuiltInSymbol[] OPTIONS = {S.Assumptions, S.GenerateConditions,
      S.GeneratedParameters, S.Method, S.Regularization, S.VerifyConvergence};

  /** The default options of <code>Sum</code> and <code>Product</code>. */
  static IAST defaultOptions() {
    return F.List(F.RuleDelayed(S.Assumptions, S.$Assumptions),
        F.Rule(S.GenerateConditions, S.False), F.Rule(S.GeneratedParameters, S.None),
        F.Rule(S.Method, S.Automatic), F.Rule(S.Regularization, S.None),
        F.Rule(S.VerifyConvergence, S.True));
  }

  /**
   * The call with its options as rules behind the iterators: a list of rules is spliced, the name of
   * an option may be a string, and an option with its default value, or without a meaning for a sum,
   * is dropped. An unknown option prints the message <code>optx</code>.
   *
   * @return <code>ast</code> if there is nothing to change; {@link F#NIL} for an unknown option
   */
  static @AllowNIL IAST withNormalOptions(IAST ast, EvalEngine engine) {
    int first = ast.size();
    while (first > 3 && (ast.get(first - 1).isRuleAST() || isListOfRules(ast.get(first - 1)))) {
      first--;
    }
    if (first == ast.size()) {
      return ast;
    }
    final IASTAppendable result = ast.copyUntil(first);
    for (int i = first; i < ast.size(); i++) {
      for (IExpr rule : ast.get(i).makeList()) {
        final String name = rule.first().isString() || rule.first().isSymbol()
            ? rule.first().toString()
            : "";
        IBuiltInSymbol option = null;
        for (IBuiltInSymbol symbol : OPTIONS) {
          if (symbol.toString().equals(name)) {
            option = symbol;
          }
        }
        if (option == null) {
          return Errors.printUnknownOption(ast.topHead(), (IAST) rule, ast, engine);
        }
        final IExpr value = option == S.Assumptions ? rule.second()
            : engine.evaluate(rule.second());
        final boolean isDefault = option == S.GeneratedParameters
            || (option == S.Assumptions && value == S.$Assumptions)
            || (option == S.GenerateConditions && (value.isFalse() || value.isAutomatic()))
            || (option == S.Method && value.isAutomatic())
            || (option == S.Regularization && (value == S.None || value.isAutomatic()))
            || (option == S.VerifyConvergence && (value.isTrue() || value.isAutomatic()));
        final IBuiltInSymbol key = option;
        if (!isDefault && !result.exists(x -> x.isRuleAST() && x.first() == key, first)) {
          // the first setting of an option counts
          result.append(F.Rule(option, value));
        }
      }
    }
    return result.equals(ast) ? ast : result;
  }

  private static boolean isListOfRules(IExpr x) {
    return x.isList() && x.argSize() > 0 && ((IAST) x).forAll(rule -> rule.isRuleAST());
  }

  /** Test if the last argument of a <code>Sum</code> or <code>Product</code> is <code>Assumptions -> a</code>. */
  static boolean hasAssumptionsOption(IAST ast) {
    return ast.argSize() >= 3 && ast.last().isRuleAST() && ast.last().first() == S.Assumptions;
  }

  /**
   * <code>Sum(f, iterators..., Assumptions -> a)</code> and <code>Product(...)</code>: the sum
   * without the option, evaluated under <code>Assuming(a, ...)</code>.
   *
   * @return {@link F#NIL} if the sum stays unevaluated
   */
  static IExpr withAssumptionsOption(IAST ast, EvalEngine engine) {
    IAST withoutOption = ast.removeAtCopy(ast.argSize());
    IExpr result =
        engine.evaluate(F.binaryAST2(S.Assuming, ast.last().second(), withoutOption));
    if (result.isAST(ast.head()) && result.size() == withoutOption.size()) {
      return F.NIL;
    }
    return result;
  }

  /**
   * <code>Sum(f, iterators..., VerifyConvergence -> False)</code>: a series which doesn't converge
   * has the value to which the closed form of <code>Sum(f*z^k)</code> is continued at
   * <code>z=1</code>, <code>1/2</code> for <code>(-1)^k</code> and <code>-1</code> for
   * <code>2^k</code>.
   *
   * @param option the position of the option
   * @return {@link F#NIL} if the sum stays unevaluated
   */
  private static @AllowNIL IExpr withVerifyConvergence(IAST ast, int option, EvalEngine engine) {
    final IExpr value = ast.get(option).second();
    final IAST sum = ast.removeAtCopy(option);
    if (!value.isFalse()) {
      final IExpr result = value.isTrue() || value.isAutomatic() ? engine.evaluate(sum) : F.NIL;
      return result.isAST(S.Sum) ? F.NIL : result;
    }
    final IExpr result = engine.evalQuiet(sum);
    if (result.isFreeAST(S.Sum) && result.isSpecialsFree()) {
      return result;
    }
    return isSeries(sum, engine) ? abelLimit(sum, false, engine) : F.NIL;
  }

  /**
   * <code>Sum(f, {k, k0, Infinity}, Regularization -> name)</code>: the value of a series, which
   * may diverge, for one of the methods
   * <ul>
   * <li><code>"Abel"</code>: the limit of <code>Sum(f*z^k)</code> for <code>z -> 1</code> from
   * below,
   * <li><code>"Dirichlet"</code>: the value to which <code>Sum(f*k^(-s))</code> is continued at
   * <code>s=0</code>, for <code>k0&gt;=1</code>.
   * </ul>
   *
   * @param option the position of the option
   * @return {@link F#NIL} if the sum stays unevaluated
   */
  private static @AllowNIL IExpr withRegularization(IAST ast, int option, EvalEngine engine) {
    final IExpr method = ast.get(option).second();
    final IAST sum = ast.removeAtCopy(option);
    if (method == S.None || method.isAutomatic()) {
      final IExpr result = engine.evaluate(sum);
      return result.isAST(S.Sum) ? F.NIL : result;
    }
    if (!method.isString() || !isSeries(sum, engine)) {
      return F.NIL;
    }
    switch (method.toString()) {
      case "Abel":
        return abelLimit(sum, true, engine);
      case "Dirichlet":
        return dirichletValue(sum, engine);
      default:
        return F.NIL;
    }
  }

  /** Is it a sum over one index from an integer to <code>Infinity</code>, without other options? */
  private static boolean isSeries(IAST sum, EvalEngine engine) {
    return sum.isAST2() && sum.arg2().isList3() && sum.arg2().first().isVariable()
        && engine.evaluate(sum.arg2().second()).isInteger()
        && engine.evaluate(((IAST) sum.arg2()).arg3()).isInfinity();
  }

  /**
   * The limit of <code>Sum(f*z^k)</code> for <code>z -> 1</code> from below.
   *
   * @param isConvergent must the series converge for <code>0&lt;z&lt;1</code>?
   */
  private static @AllowNIL IExpr abelLimit(IAST sum, boolean isConvergent, EvalEngine engine) {
    final IExpr k = sum.arg2().first();
    final ISymbol z = F.Dummy("z");
    final IExpr term = F.Times(sum.arg1(), F.Power(z, k));
    final IExpr unit = F.And(F.Less(F.C0, z), F.Less(z, F.C1));
    if (isConvergent && !engine.evalQuiet(F.Block(F.list(k),
        F.function(S.SumConvergence, term, k, F.Rule(S.Assumptions, unit)))).isTrue()) {
      return F.NIL;
    }
    final IExpr closed = engine.evalQuiet(F.Sum(term, sum.arg2()));
    if (!closed.isFreeAST(S.Sum) || !closed.isSpecialsFree()) {
      return F.NIL;
    }
    return finiteLimit(F.Limit(closed, F.Rule(z, F.C1),
        F.Rule(S.Direction, F.stringx("FromBelow"))), z, engine);
  }

  private static @AllowNIL IExpr dirichletValue(IAST sum, EvalEngine engine) {
    if (!engine.evaluate(sum.arg2().second()).isPositive()) {
      return F.NIL;
    }
    final IExpr k = sum.arg2().first();
    final ISymbol s = F.Dummy("s");
    final IExpr term = F.Times(sum.arg1(), F.Power(k, F.Negate(s)));
    final IExpr condition =
        engine.evalQuiet(F.Block(F.list(k), F.binaryAST2(S.SumConvergence, term, k)));
    // the series must converge for all large s
    if (!condition.isFree(S.SumConvergence, true)
        || !engine.evalQuiet(F.subst(condition, s, F.ZZ(1000))).isTrue()) {
      return F.NIL;
    }
    final IExpr closed = engine.evalQuiet(F.Sum(term, sum.arg2()));
    return closed.isFreeAST(S.Sum) && closed.isSpecialsFree()
        ? finiteLimit(F.Limit(closed, F.Rule(s, F.C0)), s, engine)
        : F.NIL;
  }

  private static @AllowNIL IExpr finiteLimit(IExpr limit, ISymbol x, EvalEngine engine) {
    final IExpr value = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(limit),
        org.matheclipse.core.basic.MachineProfile.millis(DIVERGENCE_TEST_MILLIS));
    return value.isPresent() && value.isFreeAST(S.Limit) && value.isFree(x)
        && value.isSpecialsFree() ? value : F.NIL;
  }

  /** The position of the <code>option</code> behind the iterators, or <code>0</code>. */
  private static int optionPosition(IAST ast, ISymbol option) {
    for (int i = ast.argSize(); i >= 3 && ast.get(i).isRuleAST(); i--) {
      if (ast.get(i).first() == option) {
        return i;
      }
    }
    return 0;
  }

  /**
   * <code>Sum(f, iterators..., GenerateConditions -> True)</code>: the sum as a
   * <code>ConditionalExpression</code> with the condition for the parameters under which the series
   * converges.
   *
   * @param option the position of the option
   * @return {@link F#NIL} if the sum stays unevaluated or the condition isn't known
   */
  private static @AllowNIL IExpr withGenerateConditions(IAST ast, int option, EvalEngine engine) {
    final IExpr value = ast.get(option).second();
    final IAST sum = ast.removeAtCopy(option);
    final IExpr result = engine.evaluate(sum);
    if (!result.isFreeAST(S.Sum)) {
      return F.NIL;
    }
    if (!value.isTrue()) {
      return value.isFalse() || value.isAutomatic() ? result : F.NIL;
    }
    final IASTAppendable upper = F.ListAlloc();
    final IASTAppendable lower = F.ListAlloc();
    final IASTAppendable variables = F.ListAlloc();
    final IASTAppendable inner = F.ListAlloc();
    IExpr f = sum.arg1();
    boolean isInfiniteRange = false;
    IExpr assumptions = S.$Assumptions;
    int end = sum.size();
    while (end > 3 && (sum.get(end - 1).isRuleAST() || isFiniteIterator(sum.get(end - 1), engine))) {
      // the finite inner sums are the terms of the outer series
      final IExpr x = sum.get(--end);
      if (x.isRuleAST()) {
        assumptions = x.first() == S.Assumptions ? x.second() : assumptions;
      } else {
        f = F.Sum(f, x);
        inner.append(x.first());
      }
    }
    for (int i = 2; i < end; i++) {
      final IExpr x = sum.get(i);
      if (x.isRuleAST()) {
        assumptions = x.first() == S.Assumptions ? x.second() : assumptions;
        continue;
      }
      if (!x.isList() || x.argSize() < 2) {
        continue;
      }
      final IAST iterator = (IAST) x;
      variables.append(iterator.arg1());
      // the limits are held: -Infinity is the product of -1 and Infinity here
      final boolean isUpper =
          engine.evaluate(iterator.get(Math.min(3, iterator.argSize()))).isInfinity();
      final boolean isLower =
          iterator.argSize() >= 3 && engine.evaluate(iterator.arg2()).isNegativeInfinity();
      isInfiniteRange |= isUpper || isLower;
      if (isUpper) {
        upper.append(iterator.arg1());
      }
      if (isLower) {
        lower.append(iterator.arg1());
      }
      if (isUpper && !isLower && iterator.argSize() == 4) {
        // the terms f(n0), f(n0+step), f(n0+2*step), ...
        f = F.ReplaceAll(f, F.Rule(iterator.arg1(),
            F.Plus(iterator.arg2(), F.Times(iterator.arg4(), iterator.arg1()))));
      }
    }
    if (!isInfiniteRange && inner.isEmpty() && variables.argSize() == 1
        && result.isSpecialsFree()) {
      return withRangeCondition(result, sum, engine);
    }
    if (!isInfiniteRange || !result.isSpecialsFree()) {
      return result;
    }
    final boolean hasParameters = !new VariablesSet(sum.arg1()).getVarList()
        .forAll(x -> variables.contains(x) || inner.contains(x));
    if (variables.argSize() > 1 && (upper.argSize() != variables.argSize() || !lower.isEmpty())) {
      return hasParameters ? F.NIL : result;
    }
    final IExpr option1 = F.Rule(S.Assumptions, assumptions);
    IExpr condition = S.True;
    if (!upper.isEmpty()) {
      condition = F.And(condition, F.function(S.SumConvergence, f, upper, option1));
    }
    if (!lower.isEmpty()) {
      condition = F.And(condition,
          F.function(S.SumConvergence, f, lower, option1, F.Rule(S.Direction, F.CN1)));
    }
    // the iterator variables may have values outside of the sum
    variables.appendArgs(inner);
    IExpr converges = engine.evaluate(F.Block(variables, condition));
    if (converges.isAnd()) {
      // both halves of a sum over all integers have the condition Abs(q)<1
      final IASTAppendable distinct = F.ast(S.And, converges.argSize());
      for (IExpr x : (IAST) converges) {
        if (!distinct.contains(x)) {
          distinct.append(x);
        }
      }
      converges = distinct.oneIdentity(S.True);
    }
    if (!upper.isEmpty() && !lower.isEmpty() && converges.isFree(S.SumConvergence, true)
        && !converges.isFalse()) {
      final IExpr poles = withoutIntegerPoles(f, variables.arg1(), engine);
      converges = converges.isTrue() ? poles : engine.evaluate(F.And(converges, poles));
    }
    if (converges.isFalse()) {
      // Sum does not converge.
      return Errors.printMessage(S.Sum, "div", F.List(), engine);
    }
    if (!converges.isFree(S.SumConvergence, true)) {
      return hasParameters ? F.NIL : result;
    }
    return result.isConditionalExpression()
        ? engine.evaluate(F.ConditionalExpression(result.first(),
            F.And(result.second(), converges)))
        : engine.evaluate(F.ConditionalExpression(result, converges));
  }

  /**
   * The condition that no symbolic pole of a rational summand is an integer:
   * <code>NotElement(a, Integers)</code> for <code>1/(k+a)^2</code>.
   */
  private static IExpr withoutIntegerPoles(IExpr f, IExpr k, EvalEngine engine) {
    if (!k.isSymbol()) {
      return S.True;
    }
    final IExpr[] signed = withoutSign(engine.evaluate(f), (ISymbol) k, engine);
    final IExpr rational = signed == null ? engine.evaluate(f) : signed[1];
    if (!isRationalFunction(rational, (ISymbol) k, engine)) {
      return S.True;
    }
    final List<IExpr> roots = SumHypergeometric
        .roots(engine.evaluate(F.Denominator(F.Together(rational))), (ISymbol) k, engine);
    if (roots == null) {
      return S.True;
    }
    final IASTAppendable result = F.ast(S.And, roots.size());
    for (IExpr root : roots) {
      // r and -r are integers together
      final IExpr x = root.isNegative() || engine.evaluate(F.Negate(root)).leafCount() < root
          .leafCount() ? engine.evaluate(F.Negate(root)) : root;
      final IExpr condition = engine.evaluate(F.NotElement(x, S.Integers));
      if (!condition.isTrue() && !result.contains(condition)
          && !result.contains(engine.evaluate(F.NotElement(F.Negate(x), S.Integers)))) {
        result.append(condition);
      }
    }
    return result.oneIdentity(S.True);
  }

  /** Is <code>x</code> an iterator with a number of steps which is finite, though maybe symbolic? */
  private static boolean isFiniteIterator(IExpr x, EvalEngine engine) {
    return x.isList() && (x.argSize() == 2 || x.argSize() == 3) && x.first().isVariable()
        && ((IAST) x).forAll(limit -> engine.evaluate(limit).isSpecialsFree(), 2);
  }

  /**
   * The value of a sum from an integer to a symbolic <code>m</code> holds for an integer
   * <code>m</code> which isn't smaller than the lower limit.
   */
  static IExpr withRangeCondition(IExpr result, IAST sum, EvalEngine engine) {
    final IExpr iterator = sum.arg2();
    if (!iterator.isList() || iterator.argSize() < 2 || iterator.argSize() > 3) {
      return result;
    }
    final IExpr first =
        iterator.argSize() == 2 ? F.C1 : engine.evaluate(((IAST) iterator).arg2());
    final IExpr last = engine.evaluate(((IAST) iterator).last());
    if (!first.isInteger() || last.isNumericFunction(true) || last.isList()) {
      return result;
    }
    IExpr condition = F.And(F.Element(last, S.Integers), F.GreaterEqual(last, first));
    condition = sum.last().isRuleAST() && sum.last().first() == S.Assumptions
        ? F.Refine(condition, sum.last().second())
        : F.Refine(condition);
    return engine.evaluate(F.ConditionalExpression(result, condition));
  }

  /**
   * Whether all iterators of a sum or product are numeric, so that its terms are evaluated one by
   * one. Trailing options are no iterators.
   */
  private static boolean hasOnlyNumericIterators(IAST ast) {
    int last = ast.argSize();
    while (last > 1 && ast.get(last).isRuleAST()) {
      last--;
    }
    return last > 1 && hasNumericIterators(last == ast.argSize() ? ast : ast.copyUntil(last + 1));
  }

  /**
   * Whether the summand has a function whose options the user changed with <code>SetOptions</code>,
   * or a function of the user, which may call one.
   */
  private static boolean mayUseStoredOptions(IExpr summand, EvalEngine engine) {
    return !summand.isFree(x -> x.isSymbol() && (x.isBuiltInSymbol() //
        ? engine.getBuiltinOptions((ISymbol) x) != null
        : ((ISymbol) x).getRulesData() != null), true);
  }

  /**
   * Evaluate a sum or product after the user stored options with <code>SetOptions</code>. The
   * options hold for the functions in the summand, and not for the ones the summation algorithms
   * call.
   *
   * @param symbol <code>Sum</code> or <code>Product</code>
   * @param algorithm evaluates a call of <code>symbol</code>
   */
  static @AllowNIL IExpr evaluateWithStoredOptions(ISymbol symbol, IAST ast,
      UnaryOperator<IExpr> algorithm, EvalEngine engine) {
    final IAST options = engine.getBuiltinOptions(symbol);
    if (ast.isEmpty() || hasOnlyNumericIterators(ast)) {
      // the terms are evaluated one by one, with the options of the user
      return options == null ? algorithm.apply(ast)
          : engine.evalWithUsedOptions(symbol,
              () -> evaluateWithOptions(ast, options, algorithm, engine));
    }
    final IExpr evaluated = evaluatedSummand(ast, engine);
    if (!evaluated.equals(ast.arg1())) {
      return ast.setAtCopy(1, evaluated);
    }
    return engine.evalLibraryAlgorithm(symbol, () -> options == null ? algorithm.apply(ast)
        : evaluateWithOptions(ast, options, algorithm, engine));
  }

  /**
   * The summand evaluated with symbolic iterator variables and the options of the user, if it may
   * depend on them.
   */
  private static IExpr evaluatedSummand(IAST ast, EvalEngine engine) {
    final IExpr summand = ast.arg1();
    return mayUseStoredOptions(summand, engine)
        ? engine.evalBlock(() -> engine.evaluate(summand), NSum.iteratorVariables(ast))
        : summand;
  }

  /**
   * Whether the stored options change the summand for symbolic iterator variables. The terms are
   * added one by one then: <code>Expand(5*k)</code> with <code>Modulus->3</code> is
   * <code>2*k</code>, but <code>5*k</code> for each number.
   */
  private static boolean dependsOnStoredOptions(IAST ast, EvalEngine engine) {
    final IExpr summand = ast.arg1();
    return mayUseStoredOptions(summand, engine) && !engine.evalBlock(() -> {
      final IExpr byDefault =
          engine.evalLibraryAlgorithm(ast.topHead(), () -> engine.evaluate(summand));
      return F.booleSymbol(engine.evaluate(summand).equals(byDefault));
    }, NSum.iteratorVariables(ast)).isTrue();
  }

  /**
   * Evaluate a sum or product with the options which are stored for it. An option in the call takes
   * precedence.
   *
   * @param options the stored options
   * @return {@link F#NIL} if the call stays unevaluated
   */
  private static @AllowNIL IExpr evaluateWithOptions(IAST ast, IAST options,
      UnaryOperator<IExpr> algorithm, EvalEngine engine) {
    if (withNormalOptions(ast, engine).isNIL()) {
      // an unknown option
      return F.NIL;
    }
    final IASTAppendable call = ast.copyAppendable(options.argSize());
    if (ast.argSize() > 1) {
      for (IExpr option : options) {
        if (!hasOption(ast, option.first().toString())) {
          call.append(option);
        }
      }
    }
    IExpr result = algorithm.apply(call);
    if (result.isPresent()) {
      result = engine.evaluate(result);
    }
    // an unevaluated call keeps the options it was written with
    return result.isNIL() || result.head() == ast.head() ? F.NIL : result;
  }

  /**
   * The sum or product of the terms, which are evaluated one by one.
   *
   * @param prototype <code>Plus()</code> or <code>Times()</code>
   * @see #evaluateTableThrow(IAST, IAST, IExpr, EvalEngine)
   */
  static @AllowNIL IExpr evaluateTerms(IAST ast, IAST prototype, EvalEngine engine) {
    return engine.evalUserTerms(() -> evaluateTableThrow(ast, prototype, prototype, engine));
  }

  /** Whether the option is written behind the iterators. */
  private static boolean hasOption(IAST ast, String name) {
    for (int i = ast.argSize(); i > 2; i--) {
      final IExpr x = ast.get(i);
      if (!x.isRuleAST() && !isListOfRules(x)) {
        break;
      }
      if (x.makeList().exists(rule -> rule.first().toString().equals(name))) {
        return true;
      }
    }
    return false;
  }

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    return engine.hasUserOptions()
        ? evaluateWithStoredOptions(S.Sum, ast, x -> evaluateSumCall((IAST) x, engine), engine)
        : evaluateSumCall(ast, engine);
  }

  private @AllowNIL IExpr evaluateSumCall(IAST ast, EvalEngine engine) {
    {
      // Sum[..., {Subscript[k, 1], 1, n}]: a subscript as the iterator variable, or a formal symbol
      IExpr localized =
          org.matheclipse.core.eval.util.Iterator.evaluateWithLocalizedVariables(ast, engine);
      if (localized != null) {
        return localized;
      }
    }
    final IAST withOptions = withNormalOptions(ast, engine);
    if (withOptions != ast) {
      if (withOptions.isNIL()) {
        return F.NIL;
      }
      final IExpr result = engine.evaluate(withOptions);
      return result.isAST(S.Sum) ? F.NIL : result;
    }
    final int verifyConvergence = optionPosition(ast, S.VerifyConvergence);
    if (verifyConvergence > 0) {
      return withVerifyConvergence(ast, verifyConvergence, engine);
    }
    final int regularization = optionPosition(ast, S.Regularization);
    if (regularization > 0) {
      return withRegularization(ast, regularization, engine);
    }
    final int generateConditions = optionPosition(ast, S.GenerateConditions);
    if (generateConditions > 0) {
      return withGenerateConditions(ast, generateConditions, engine);
    }
    if (hasAssumptionsOption(ast)) {
      // unevaluated under the assumptions, the sum keeps its option
      return withAssumptionsOption(ast, engine);
    }
    IAST withValues = withIndexDependentValues(ast);
    if (withValues.isPresent()) {
      return withValues;
    }
    // Optional Method -> "Polynomial" | "Geometric" | "Gosper" | "Zeilberger" as last argument
    // forces one summation algorithm strictly.
    String forcedMethod = null;
    if (ast.argSize() >= 2 && ast.last().isRuleAST() && ast.last().first() == S.Method) {
      forcedMethod = methodName(ast.last().second());
      ast = ast.removeAtCopy(ast.argSize());
      if (hasNumericIterators(ast)) {
        // the terms are added, whatever the method for a closed form is
        forcedMethod = null;
      } else if (forcedMethod == null) {
        return F.NIL;
      }
    }
    if (hasInvalidIterator(ast)) {
      // a count isn't an iterator, Sum(x, 3) stays unevaluated
      return F.NIL;
    }
    final IExpr threaded = threadBounds(ast);
    if (threaded.isPresent()) {
      return threaded;
    }
    if (ast.arg1().isList() && ast.argSize() >= 2 && ast.exists(x -> isEmptyRange(x), 2)) {
      // no term, which could tell the length of the list
      return F.C0;
    }
    if (forcedMethod != null) {
      // the bounds see an outer value of an index, the summand below doesn't
      IAST withEvaluatedBounds = evaluateIteratorBounds(ast, engine);
      if (withEvaluatedBounds.isPresent()) {
        ast = withEvaluatedBounds;
      }
    } else {
      IAST withEvaluatedBounds = evaluateIteratorBounds(ast, engine);
      if (withEvaluatedBounds.isPresent()) {
        // the summand of Sum(f(i), {i, 1, Length(list)}) is evaluated term by term only if the
        // bounds are known to be numbers
        return withEvaluatedBounds;
      }
      IExpr numericSum = numericIteration(ast, Plus(), engine);
      if (numericSum.isPresent()) {
        return numericSum;
      }
    }
    // the bounds were evaluated with an outer value of an index, a symbolic sum runs over the index
    // without it: Block({j = 2}, Sum(1/(j*(j+1)), {j, 1, Infinity})) asked Coefficient for the
    // coefficients of a polynomial in 2. Numeric iterators give their variables the values
    // themselves.
    final IAST locals = hasNumericIterators(ast) ? F.CEmptyList : NSum.iteratorVariables(ast);
    if (locals.argSize() > 0) {
      final IAST sum = ast;
      final String method = forcedMethod;
      return engine.evalBlock(() -> symbolicSum(sum, method, engine), locals);
    }
    return symbolicSum(ast, forcedMethod, engine);
  }

  /** Whether the iterator <code>{i, from, to}</code> with explicit numbers has no value. */
  static boolean isEmptyRange(IExpr iterator) {
    return iterator.isList3() && iterator.second().isReal() && iterator.last().isReal()
        && ((IReal) iterator.last()).isLT((IReal) iterator.second());
  }

  /** The highest degree <code>m</code> of <code>Binomial(p(k), m)</code> as a polynomial. */
  private static final int MAX_BINOMIAL_POLYNOMIAL = 32;

  /**
   * The sum with each <code>Binomial(p(k), m)</code> of a polynomial <code>p(k)</code>, which isn't
   * linear in the summation variable, written as a polynomial in <code>k</code>.
   *
   * @param ast <code>Sum(f(k), {k, a, b})</code>
   * @return {@link F#NIL} if there is no such binomial or the sum has no closed form
   */
  private static @AllowNIL IExpr sumOfBinomialPolynomials(IAST ast, EvalEngine engine) {
    if (!ast.arg2().isList() || ast.arg1().isFree(S.Binomial, true)) {
      return F.NIL;
    }
    final IExpr k = ast.arg2().first();
    final IExpr summand = ast.arg1().replaceAll(x -> {
      if (!x.isAST(S.Binomial, 3) || x.first().isFree(k)) {
        return F.NIL;
      }
      final int m = x.second().toIntDefault();
      return m > 0 && m <= MAX_BINOMIAL_POLYNOMIAL && x.first().linear(k) == null
          && x.first().isPolynomial(F.list(k))
              ? ASTSeriesData.factorialPowerProduct((IAST) x, engine)
              : F.NIL;
    });
    if (summand.isNIL()) {
      return F.NIL;
    }
    final IExpr parametric = parametricBinomialSum(ast, k, engine);
    if (parametric.isPresent()) {
      return parametric;
    }
    return TimeLimits.callOrNil(engine, () -> {
      final IExpr result = engine.evaluateNIL(ast.setAtCopy(1, summand));
      return result.isFree(S.Sum, true) ? result : F.NIL;
    }, MachineProfile.millis(SYMBOLIC_BOUND_MILLIS));
  }

  /**
   * <code>Sum(Binomial(p(k), m)*g(k), {k, a, b})</code> of a polynomial <code>p(k)</code> with
   * other variables: the sums of <code>k^j*g(k)</code> times the coefficients of <code>k^j</code>,
   * which can be large polynomials of these variables. The highest power decides the convergence.
   *
   * @return {@link F#NIL} for other summands or if one of the sums has no closed form
   */
  private static @AllowNIL IExpr parametricBinomialSum(IAST ast, IExpr k, EvalEngine engine) {
    final IAST factors = ast.arg1().makeAST(S.Times);
    final int position = factors.indexOf(x -> x.isAST(S.Binomial, 3) && !x.first().isFree(k)
        && !x.first().isFree(y -> y.isVariable() && !y.equals(k), true));
    if (position <= 0) {
      return F.NIL;
    }
    final IAST binomial = (IAST) factors.get(position);
    final IExpr rest = factors.removeAtCopy(position).oneIdentity1();
    if (!rest.isFree(S.Binomial, true)) {
      return F.NIL;
    }
    return TimeLimits.callOrNil(engine, () -> {
      final IExpr polynomial = ASTSeriesData.factorialPowerProduct(binomial, engine);
      if (polynomial.isNIL()) {
        return F.NIL;
      }
      final IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, k));
      if (!coefficients.isList()) {
        return F.NIL;
      }
      final IASTAppendable result = F.PlusAlloc(coefficients.argSize());
      for (int j = coefficients.argSize(); j >= 1; j--) {
        engine.checkTimeLimit();
        final IExpr coefficient = ((IAST) coefficients).get(j);
        if (coefficient.isZero()) {
          continue;
        }
        final IExpr sum =
            engine.evalQuiet(ast.setAtCopy(1, F.Times(F.Power(k, F.ZZ(j - 1)), rest)));
        if (!sum.isFree(S.Sum, true) || !sum.isSpecialsFree()) {
          return F.NIL;
        }
        result.append(F.Times(coefficient, sum));
      }
      return engine.evaluate(result);
    }, MachineProfile.millis(SYMBOLIC_BOUND_MILLIS));
  }

  /**
   * Whether the first term of a sum with a symbolic upper bound has the factor <code>0^0</code>,
   * like <code>Sum(0^k, {k, 0, n})</code>: such a sum has no closed form.
   */
  private static boolean hasZeroToZeroAtStart(IAST ast, EvalEngine engine) {
    if (!ast.isAST2() || !ast.arg2().isList3() || !ast.arg2().first().isSymbol()
        || !ast.arg2().second().isReal() || ast.arg2().last().isReal()
        || ast.arg2().last().isDirectedInfinity()) {
      return false;
    }
    final IExpr n = ast.arg2().first();
    final IExpr from = ast.arg2().second();
    return ast.arg1().has(x -> x.isPower() && x.base().isZero() && x.base().isExactNumber()
        && !x.exponent().isFree(n, true)
        && engine.evaluate(F.subst(x.exponent(), n, from)).isZero(), false);
  }

  /**
   * A power <code>0^e</code> of an exponent which is linear in the index and positive in every
   * term is <code>0</code>, although the evaluation leaves it as it is: <code>0^(2*n)</code> for
   * <code>n&gt;=1</code>. A finite sum with a term <code>0^0</code> is
   * <code>Indeterminate</code>; in an infinite power series it is <code>1</code>.
   */
  private static @AllowNIL IExpr withoutPowersOfZero(IAST ast, EvalEngine engine) {
    if (!ast.isAST2() || !ast.arg2().isList3() || !ast.arg2().first().isSymbol()
        || !ast.arg2().second().isReal()) {
      return F.NIL;
    }
    final IExpr n = ast.arg2().first();
    final IExpr from = ast.arg2().second();
    final IExpr to = ast.arg2().last();
    final boolean[] hasZeroToZero = {false};
    final List<IExpr> startsAtZero = new ArrayList<>();
    final IExpr summand = F.subst(ast.arg1(), x -> {
      if (x.isPower() && x.base().isZero() && x.base().isExactNumber()
          && !x.exponent().isFree(n, true)) {
        final IExpr slope = engine.evaluate(F.D(x.exponent(), n));
        final IExpr first = engine.evaluate(F.subst(x.exponent(), n, from));
        if (slope.isReal() && slope.isPositive() && first.isReal() && first.isPositive()) {
          return F.C0;
        }
        if (to.isReal() && slope.isReal() && !slope.isZero() && first.isReal()) {
          final IExpr steps = engine.evaluate(F.Divide(F.Negate(first), slope));
          hasZeroToZero[0] |= steps.isInteger() && !steps.isNegative()
              && engine.evalTrue(F.LessEqual(F.Plus(from, steps), to));
        } else if (to.isInfinity() && slope.isReal() && slope.isPositive() && first.isZero()) {
          startsAtZero.add(x);
        }
      }
      return F.NIL;
    });
    if (hasZeroToZero[0]) {
      // Indeterminate expression 0^0 encountered.
      return engine.evaluate(F.Power(F.C0, F.C0));
    }
    if (!startsAtZero.isEmpty()) {
      // the first term with 0^0 as 1, and the others
      final IExpr first =
          F.subst(F.subst(ast.arg1(), x -> startsAtZero.contains(x) ? F.C1 : F.NIL), n, from);
      final IAST iterator = F.list(n, F.Plus(F.C1, from), to);
      return engine.evaluate(F.Plus(first, ast.setAtCopy(2, iterator)));
    }
    if (summand.equals(ast.arg1())) {
      return F.NIL;
    }
    // 0*x is no term of a divergent sum
    return engine.evaluate(summand).isZero() ? F.C0 : ast.setAtCopy(1, summand);
  }

  /**
   * The sum with evaluated bounds, whose iterator variables have no outer values.
   *
   * @param forcedMethod the summation method of the <code>Method</code> option, or
   *        <code>null</code>
   * @return {@link F#NIL} if the sum has no closed form
   */
  private @AllowNIL IExpr symbolicSum(IAST ast, String forcedMethod, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isList()) {
      // Sum({f,g},{i,1,n}) is the list of the two sums
      return arg1.mapThread(ast, 1);
    }
    if (forcedMethod == null) {
      IExpr enumerated = enumerateIndexed(ast, engine);
      if (enumerated.isPresent()) {
        return enumerated;
      }
      IExpr delta = deltaSeries(ast, engine);
      if (delta.isPresent()) {
        return delta;
      }
      IExpr absoluteIndex = seriesOfAbsoluteIndex(ast, engine);
      if (absoluteIndex.isPresent()) {
        return absoluteIndex;
      }
      if (hasZeroToZeroAtStart(ast, engine)) {
        // Indeterminate expression 0^0 encountered.
        engine.evaluate(F.Power(F.C0, F.C0));
        return F.NIL;
      }
      IExpr withoutZeros = withoutPowersOfZero(ast, engine);
      if (withoutZeros.isPresent()) {
        return withoutZeros;
      }
    }
    // the summand of a sum with numeric bounds is evaluated term by term - a Throw or Sow in it
    // happens for each term - a symbolic sum evaluates it once with symbolic iterator variables
    final boolean isNumeric = hasNumericIterators(ast);
    IAST preevaledSum = isNumeric && hasIndexInParameter(ast, engine) ? ast
        : engine.preevalForwardBackwardAST(ast, 1, !isNumeric);
    if (forcedMethod == null && preevaledSum != ast && !preevaledSum.equals(ast)) {
      // continue with the evaluated arguments, so that a sum which can't be computed is returned
      // with them: Sum(1/(i+1),{i,1,Infinity}) gives Sum(1/(1+i),{i,1,Infinity}); the summand is
      // split into its terms only after it is evaluated, Sum(a(k)+a(k),{k,1,n}) is
      // Sum(2*a(k),{k,1,n})
      return preevaledSum;
    }
    if (forcedMethod == null && ast.isAST2() && ast.arg2().isList3()
        && ast.arg2().first().isSymbol() && ast.arg2().second().isInteger()
        && ((IAST) ast.arg2()).arg3().isInfinity()) {
      // before Zeta(k)-1 is split into its terms: their sums diverge
      final IExpr zetaMinusOne = zetaMinusOneSeries(arg1, (ISymbol) ast.arg2().first(),
          (IInteger) ast.arg2().second(), engine);
      if (zetaMinusOne.isPresent()) {
        return zetaMinusOne;
      }
      // the sums of the single terms of Log(1+1/k)-1/k diverge
      final IExpr logarithmic = LogarithmicSums.infiniteSum(arg1, (ISymbol) ast.arg2().first(),
          (IInteger) ast.arg2().second(), engine);
      if (logarithmic.isPresent()) {
        return logarithmic;
      }
    }
    // the expansion evaluates the summand with symbolic iterator variables; a sum over numbers
    // evaluates it for each value: a function of j whose definition has a sum over j of its own
    // would capture the variable. A summand written as a sum is still split into its terms.
    if (arg1.isAST() && !hasNumericIterators(ast)) {
      final IExpr expanded = F.expand(arg1, false, false, false);
      if (expanded.isPlus() && !expanded.equals(arg1)) {
        // the terms 1 and -1 of (1+2^(-k))^2-1 cancel: their sums are Infinity and -Infinity
        final IExpr combined = engine.evaluate(expanded);
        if (!combined.isPlus()) {
          final IExpr sum = engine.evaluate(ast.setAtCopy(1, combined));
          return hasUnevaluatedSum(sum, combined) ? F.NIL : sum;
        }
        arg1 = combined;
      } else {
        arg1 = expanded;
      }
    }
    if (arg1.isPlus()) {
      // a sum is split into the sums of its terms only if all of them have a closed form: a sum
      // with a part which has none stays unevaluated as a whole with its summand as it is written,
      // Sum(k+g(k), {k,1,n}) isn't n*(1+n)/2+Sum(g(k), {k,1,n})
      final boolean isSeries = forcedMethod == null && isInfiniteSeries(ast);
      IASTAppendable split = F.PlusAlloc(arg1.argSize());
      IExpr infinity = F.NIL;
      for (IExpr term : (IAST) arg1) {
        final IAST sum = ast.setAtCopy(1, term);
        // the series of a single term may diverge where the whole one converges
        IExpr termSum = isSeries ? engine.evalQuiet(sum) : engine.evaluate(sum);
        if (isSeries && !termSum.isSpecialsFree()) {
          termSum = engine.evaluate(sum);
        }
        final boolean isOpposite = termSum.isDirectedInfinity() && infinity.isPresent()
            && !infinity.equals(termSum);
        if (isOpposite || hasUnevaluatedSum(termSum, term)) {
          // the remaining terms are not summed: their sums would be dropped anyway
          IExpr telescoping = telescopingSum((IAST) arg1, ast, forcedMethod, engine);
          return telescoping.isPresent() || !isSeries ? telescoping
              : seriesWithRationalPart((IAST) arg1, ast, engine);
        }
        if (termSum.isDirectedInfinity()) {
          infinity = termSum;
        }
        split.append(termSum);
      }
      if (isSeries && infinity.isPresent() && split.argSize() > 1
          && !engine.evalQuiet(split).isDirectedInfinity()) {
        // Infinity-x/(-1+x) is no value of the sum of 1+x^k
        // Sum does not converge.
        return Errors.printMessage(S.Sum, "div", F.List(), engine);
      }
      return split;
    }
    if (forcedMethod == null && isDivergentUnderAssumptions(preevaledSum, engine)) {
      // Sum does not converge.
      return Errors.printMessage(S.Sum, "div", F.List(), engine);
    }
    if (forcedMethod == null && preevaledSum.isAST2()) {
      IExpr byFactorial = isNumeric ? F.NIL : sumGammaAsFactorial(preevaledSum, engine);
      if (byFactorial.isPresent()) {
        return byFactorial;
      }
      IExpr byPolynomial = sumOfBinomialPolynomials(preevaledSum, engine);
      if (byPolynomial.isPresent()) {
        return byPolynomial;
      }
      IExpr fromLowerIndex = sumFromLowerIndex(preevaledSum, engine);
      if (fromLowerIndex.isPresent()) {
        return fromLowerIndex;
      }
      IExpr inexact = inexactRationalSeries(preevaledSum, engine);
      if (inexact.isPresent()) {
        return inexact;
      }
    }
    final IExpr result = evaluateSum(preevaledSum, forcedMethod, engine);
    if (forcedMethod == null
        && (result.isNIL() || hasUnevaluatedSum(result, preevaledSum.arg1()))) {
      final IExpr byTerms = sumOfExpandedTerms(preevaledSum, engine);
      if (byTerms.isPresent()) {
        return byTerms;
      }
      final IExpr shifted = shiftedSeries(preevaledSum, engine);
      if (shifted.isPresent()) {
        return shifted;
      }
    }
    return result;
  }

  /**
   * The terms of a sum from <code>0</code> with a factor <code>Binomial(k,j)</code> are 0 for
   * <code>k&lt;j</code> and an integer <code>j&gt;=0</code>, so the sum starts at <code>j</code>. The quotient of two terms doesn't show
   * this: with the first term <code>Binomial(0,j)</code> the sum would be 0.
   *
   * @return {@link F#NIL} if there is no such factor or no closed form
   */
  private static @AllowNIL IExpr sumFromLowerIndex(IAST sum, EvalEngine engine) {
    if (!sum.arg2().isList3() || !sum.arg2().first().isSymbol() || !sum.arg2().second().isZero()) {
      return F.NIL;
    }
    final IExpr k = sum.arg2().first();
    final IExpr to = ((IAST) sum.arg2()).arg3();
    final IExpr f = sum.arg1();
    final IAST factors = f.isTimes() ? (IAST) f : F.Times(f);
    final int index = factors.indexOf(x -> x.isAST(S.Binomial, 3) && x.first().equals(k)
        && x.second().isVariable() && !x.second().equals(k));
    if (index < 0 || to.isNumber() || !to.isFree(k, true)) {
      return F.NIL;
    }
    final IExpr j = factors.get(index).second();
    if (!engine.evalQuiet(F.Refine(F.And(F.Element(j, S.Integers), F.GreaterEqual(j, F.C0))))
        .isTrue()) {
      // Binomial(0,1/2) isn't 0
      return F.NIL;
    }
    final boolean isSymbolic = to.isVariable() && !to.equals(j);
    IExpr shifted = F.subst(f, k, F.Plus(k, j));
    if (isSymbolic) {
      // up to n-j, which is the new n
      shifted = F.subst(shifted, to, F.Plus(to, j));
    }
    IExpr result = engine.evalQuiet(F.Sum(engine.evaluate(shifted),
        F.list(k, F.C0, to.isInfinity() || isSymbolic ? to : F.Subtract(to, j))));
    if (isSymbolic) {
      result = F.subst(result, to, F.Subtract(to, j));
    }
    return result.isFree(S.Sum, true) && result.isSpecialsFree()
        && result.isFree(S.DifferenceRoot, true) ? engine.evaluate(F.Simplify(result)) : F.NIL;
  }

  /**
   * <code>Sum(Binomial(k+a, m), {k, from, to})</code> for a symbolic <code>m</code>, with Pascal's
   * rule <code>Binomial(x+1, m+1)-Binomial(x, m+1) == Binomial(x, m)</code>. The form with the
   * factor <code>1/(1+m)</code> has no value for <code>m == -1</code>.
   *
   * @param from {@link F#NIL} for the indefinite sum <code>Binomial(k+a, m+1)</code>
   */
  private static @AllowNIL IExpr lowerBinomialSum(IExpr f, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!f.isAST(S.Binomial, 3) || !f.second().isFree(k, true) || f.second().isNumber()) {
      return F.NIL;
    }
    final IExpr[] linear = f.first().linear(k);
    if (linear == null || !linear[1].isOne()) {
      return F.NIL;
    }
    final IExpr m = F.Plus(f.second(), F.C1);
    if (from.isNIL()) {
      return engine.evaluate(F.Binomial(f.first(), m));
    }
    final IExpr upper = F.Binomial(F.Plus(to, linear[0], F.C1), m);
    final IExpr start = engine.evaluate(F.Plus(from, linear[0]));
    // Binomial(m, m+1) is 0
    return engine.evaluate(
        start.equals(f.second()) ? upper : F.Subtract(upper, F.Binomial(start, m)));
  }

  /** The precision of the value of a closed form in {@link #inexactRationalSeries}. */
  private static final int INEXACT_SERIES_DIGITS = 40;

  /**
   * The series of a rational function with inexact coefficients, computed with exact ones: the
   * closed form of <code>1/(k^2-10.^-12)</code> loses the digits of machine numbers.
   *
   * @return {@link F#NIL} if the summand has another form or the exact series has no closed form
   */
  private static @AllowNIL IExpr inexactRationalSeries(IAST sum, EvalEngine engine) {
    if (!isInfiniteSeries(sum) || sum.arg1().isFree(IExpr::isInexactNumber, true)) {
      return F.NIL;
    }
    final IAST range = (IAST) sum.arg2();
    final IExpr f = sum.arg1();
    if (!f.isFree(x -> x.isVariable() && !x.equals(range.arg1()), false)
        || range.isAST3() && !range.arg2().isInteger()) {
      return F.NIL;
    }
    // without the numeric mode, in which the exact 1 is 1.0 again and the sum would call itself
    final IExpr exact = engine.evaluateNonNumeric(F.Rationalize(f, F.C0));
    if (!exact.isFree(IExpr::isInexactNumber, true)
        || !isRationalFunction(exact, (ISymbol) range.arg1(), engine)) {
      return F.NIL;
    }
    final IExpr closed =
        engine.withQuietMode(() -> engine.evaluateNonNumeric(sum.setAtCopy(1, exact)));
    // a RootSum is no numeric function, but has a value
    if (!closed.isFree(S.Sum, true) || !closed.isFree(range.arg1(), true)
        || !closed.isSpecialsFree()) {
      return F.NIL;
    }
    final IExpr precision = engine.evaluate(F.unaryAST1(S.Precision, f));
    // N(closed, 40) sets the significant figures of the output, which are the caller's
    final int significantFigures = engine.getSignificantFigures();
    final IExpr value;
    try {
      value = engine.evalN(closed, INEXACT_SERIES_DIGITS);
    } finally {
      engine.setSignificantFigures(significantFigures);
    }
    if (!value.isNumber()) {
      return F.NIL;
    }
    final boolean isReal = exact.isFree(IExpr::isComplex, true);
    final IExpr number = isReal ? engine.evaluate(F.Re(value)) : value;
    return precision.isReal() && precision.evalf() > ParserConfig.MACHINE_PRECISION
        ? engine.evaluate(F.binaryAST2(S.SetPrecision, number, precision))
        : engine.evaluate(F.unaryAST1(S.N, number));
  }

  /**
   * Whether <code>ast</code> is a sum or product <code>head(f, {k, a, Infinity})</code> with one
   * iterator, whose variable <code>k</code> is a symbol.
   */
  static boolean hasInfiniteRange(IAST ast) {
    return ast.isAST2() && ast.arg2().isAST(S.List, 4) && ast.arg2().first().isSymbol()
        && ast.arg2().last().isInfinity();
  }

  /**
   * An infinite sum over a function of <code>Abs(k)</code>, which is <code>k</code> for the
   * <code>k&gt;=0</code>: <code>Sum(x^Abs(k), {k, -Infinity, Infinity})</code> is
   * <code>(1+x)/(1-x)</code>.
   *
   * @return {@link F#NIL} for other sums, and if one of the series has no closed form
   */
  private static @AllowNIL IExpr seriesOfAbsoluteIndex(IAST ast, EvalEngine engine) {
    if (!hasInfiniteRange(ast)) {
      return F.NIL;
    }
    final IExpr k = ast.arg2().first();
    final IExpr from = ast.arg2().second();
    final IExpr f = ast.arg1();
    final IExpr modulus = F.Abs(k);
    if (f.isFree(modulus, true)) {
      return F.NIL;
    }
    final IExpr nonNegative = F.subst(f, modulus, k);
    if (from.isInteger() && !from.isNegative()) {
      return closedSeries(nonNegative, k, from, F.CInfinity, engine);
    }
    if (!from.isInteger() && !from.isNegativeInfinity()) {
      return F.NIL;
    }
    final IExpr upper = closedSeries(nonNegative, k, F.C0, F.CInfinity, engine);
    if (upper.isNIL()) {
      return F.NIL;
    }
    final IExpr reflected =
        engine.evaluate(F.subst(F.subst(f, modulus, F.Slot1), x -> x.equals(k) ? F.Negate(k)
            : x.equals(F.Slot1) ? k : F.NIL));
    final IExpr lower = closedSeries(reflected, k, F.C1, engine.evaluate(F.Negate(from)), engine);
    return lower.isNIL() ? F.NIL : engine.evaluate(F.Together(F.Plus(upper, lower)));
  }

  /** The value of the sum, {@link F#NIL} if it has no closed form. */
  private static @AllowNIL IExpr closedSeries(IExpr f, IExpr k, IExpr from, IExpr to,
      EvalEngine engine) {
    final IExpr value = engine.evalQuiet(F.Sum(f, F.list(k, from, to)));
    return value.isFreeAST(S.Sum) && value.isSpecialsFree() ? value : F.NIL;
  }

  /**
   * An infinite sum over <code>KroneckerDelta(a*k+b)</code>, <code>KroneckerDelta(k,j)</code> or
   * <code>DiscreteDelta(a*k+b)</code> with numbers <code>a, b, j</code>, or with another polynomial in
   * <code>k</code>: the sum of the values of the other factors at the integers where the argument of
   * the delta is <code>0</code>.
   *
   * @return {@link F#NIL} for other sums
   */
  private static @AllowNIL IExpr deltaSeries(IAST ast, EvalEngine engine) {
    if (!ast.isAST2() || !ast.arg2().isAST(S.List, 4) || !ast.arg2().first().isSymbol()) {
      return F.NIL;
    }
    final IExpr k = ast.arg2().first();
    final IExpr from = ast.arg2().second();
    final IExpr to = ast.arg2().last();
    if (!to.isInfinity() || !(from.isInteger() || from.isNegativeInfinity())) {
      return F.NIL;
    }
    final IAST factors = ast.arg1().isTimes() ? (IAST) ast.arg1() : F.Times(ast.arg1());
    final int position = factors.indexOf(x -> isPolynomialDelta(x, k));
    if (position <= 0) {
      return F.NIL;
    }
    final IAST delta = (IAST) factors.get(position);
    final IExpr argument =
        engine.evaluate(delta.isAST1() ? delta.arg1() : F.Subtract(delta.arg1(), delta.arg2()));
    final IExpr coefficients = engine.evaluate(F.CoefficientList(argument, k));
    if (!coefficients.isList() || coefficients.argSize() < 2
        || !((IAST) coefficients).forAll(x -> x.isRational())) {
      return F.NIL;
    }
    final IExpr others = factors.removeAtCopy(position).oneIdentity1();
    final IASTAppendable result = F.PlusAlloc(4);
    for (IInteger zero : integerZeros(argument, k, engine)) {
      if (!from.isInteger() || !zero.isLT((IInteger) from)) {
        result.append(F.subst(others, k, zero));
      }
    }
    return result.oneIdentity0();
  }

  /**
   * The different integers <code>k</code> at which <code>polynomial</code> is <code>0</code> for all
   * values of its other variables: the zeros of its linear factors.
   */
  static Set<IInteger> integerZeros(IExpr polynomial, IExpr k, EvalEngine engine) {
    final Set<IInteger> zeros = new TreeSet<IInteger>();
    final IExpr factors = engine.evaluate(F.FactorList(polynomial));
    if (factors.isList()) {
      for (IExpr pair : (IAST) factors) {
        final IExpr factor = pair.first();
        if (factor.isFree(k, true) || !factor.isPolynomial(F.list(k))) {
          continue;
        }
        final IExpr coefficients = engine.evaluate(F.CoefficientList(factor, k));
        if (coefficients.isList2()) {
          final IExpr zero = engine
              .evaluate(F.Negate(F.Divide(coefficients.first(), coefficients.second())));
          if (zero.isInteger()) {
            zeros.add((IInteger) zero);
          }
        }
      }
    }
    return zeros;
  }

  private static boolean isPolynomialDelta(IExpr factor, IExpr k) {
    return (factor.isAST(S.KroneckerDelta) || factor.isAST(S.DiscreteDelta, 2))
        && (factor.argSize() == 1 || factor.argSize() == 2) && !factor.isFree(k, true)
        && ((IAST) factor).forAll(x -> x.isPolynomial(F.list(k)));
  }

  /**
   * The series <code>Sum(f(k), {k, a, Infinity})</code> with a lower bound <code>a</code> which is
   * no integer or a symbol, as <code>Sum(f(k+a), {k, 0, Infinity})</code>.
   *
   * @return {@link F#NIL} if this series has no closed form
   */
  private static @AllowNIL IExpr shiftedSeries(IAST ast, EvalEngine engine) {
    if (!hasInfiniteRange(ast)) {
      return F.NIL;
    }
    final IExpr k = ast.arg2().first();
    final IExpr from = ast.arg2().second();
    if (from.isInteger() || from.isDirectedInfinity() || from.isInexactNumber()
        || !from.isFree(k, true)) {
      return F.NIL;
    }
    final IExpr summand = engine.evaluate(F.ExpandAll(F.subst(ast.arg1(), k, F.Plus(k, from))));
    final IExpr sum =
        engine.evalQuiet(F.Sum(summand, F.List(k, F.C0, F.CInfinity)));
    return sum.isFree(S.Sum, true) && sum.isIndeterminateFree() && !sum.isDirectedInfinity()
        ? engine.evaluate(F.Simplify(sum))
        : F.NIL;
  }

  /**
   * A sum whose summand is a product or power which only splits into terms with a closed form if it
   * is multiplied out, like <code>(3^k+2^k)/k!</code> or <code>(2^k+1)^2/5^k</code>.
   *
   * @param sum a sum without a closed form
   * @return {@link F#NIL} if one of the terms has no finite closed form
   */
  private static @AllowNIL IExpr sumOfExpandedTerms(IAST sum, EvalEngine engine) {
    final IExpr summand = sum.arg1();
    if (!sum.isAST2() || !sum.arg2().isList() || !sum.arg2().first().isSymbol()
        || !(summand.isTimes() || summand.isPower()) || hasNumericIterators(sum)
        || summand.leafCount() > MAX_SPLIT_EXPAND_LEAVES) {
      return F.NIL;
    }
    final IExpr k = sum.arg2().first();
    // only a sum which depends on the index gives terms with sums of their own
    if (!summand.has(x -> x.isPlus() && x.exists(term -> isExponentialIn(term, k)), false)
        || summand.has(x -> x.isPower() && x.base().isPlus() && x.exponent().isInteger()
            && !(x.exponent().toIntDefault() <= MAX_SPLIT_EXPAND_POWER), false)) {
      return F.NIL;
    }
    final IExpr expanded = engine.evaluate(F.Expand(summand));
    if (!expanded.isPlus() || expanded.argSize() > MAX_SPLIT_EXPAND_TERMS) {
      return F.NIL;
    }
    final IASTAppendable result = F.PlusAlloc(expanded.argSize());
    for (IExpr term : (IAST) expanded) {
      if (!appendTermSum(result, term, sum, engine)) {
        return F.NIL;
      }
    }
    return engine.evaluate(result);
  }

  /** Whether <code>term</code> has a factor <code>a^(b*k+c)</code>. */
  private static boolean isExponentialIn(IExpr term, IExpr k) {
    return term.isPower() && term.base().isFree(k) && !term.exponent().isFree(k)
        || term.isTimes() && ((IAST) term).exists(factor -> isExponentialIn(factor, k));
  }

  /**
   * Whether <code>$Assumptions</code> about the parameters contradict the condition for the
   * convergence of an infinite sum: <code>Sum(r^k, {k,0,Infinity})</code> for <code>r&gt;1</code>.
   */
  private static boolean isDivergentUnderAssumptions(IAST sum, EvalEngine engine) {
    final IExpr assumptions = OptionArgs.determineAssumptions(S.$Assumptions);
    if (!assumptions.isAST() || !sum.isAST2() || !sum.arg2().isList3()
        || !((IAST) sum.arg2()).arg3().isInfinity()) {
      return false;
    }
    final IExpr k = sum.arg2().first();
    final IExpr f = sum.arg1();
    if (!k.isSymbol() || new VariablesSet(f).getVarList()
        .forAll(x -> x.equals(k) || assumptions.isFree(x))) {
      return false;
    }
    final IExpr condition = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.binaryAST2(S.SumConvergence, f, k)),
        MachineProfile.millis(DIVERGENCE_TEST_MILLIS));
    return condition.isPresent() && condition.isFree(S.SumConvergence, true)
        && engine.evalQuiet(F.Refine(condition, assumptions)).isFalse();
  }

  /** Test for <code>Sum(f, {k, a, Infinity})</code> or <code>Sum(f, {k, Infinity})</code>. */
  private static boolean isInfiniteSeries(IAST sum) {
    return sum.isAST2() && sum.arg2().isList() && sum.arg2().argSize() >= 2
        && sum.arg2().argSize() <= 3 && sum.arg2().first().isSymbol()
        && ((IAST) sum.arg2()).last().isInfinity();
  }

  /**
   * An infinite series of several terms, some of which have no closed form of their own: the
   * rational terms are summed together, because <code>1/k-1/(k+3)</code> converges, but
   * <code>1/k</code> doesn't.
   *
   * @param plus the terms
   * @param sum <code>Sum(f, {k, a, Infinity})</code>
   * @return {@link F#NIL} if there is no closed form; <code>Sum::div</code> is printed if the series
   *         is known to diverge
   */
  private static @AllowNIL IExpr seriesWithRationalPart(IAST plus, IAST sum, EvalEngine engine) {
    final ISymbol k = (ISymbol) sum.arg2().first();
    final IASTAppendable rational = F.PlusAlloc(plus.argSize());
    final IASTAppendable others = F.PlusAlloc(plus.argSize());
    for (IExpr term : plus) {
      (isRationalFunction(term, k, engine) ? rational : others).append(term);
    }
    if (rational.argSize() > 1) {
      if (hasPoleInRange(rational, k, sum.arg2(), engine)) {
        // the pole of 1/(k-3)-1/(k-3)^2+... at k==3 may cancel in Together, but the term is undefined
        // Sum does not converge.
        return Errors.printMessage(S.Sum, "div", F.List(), engine);
      }
      final IExpr together = engine.evaluate(F.Together(rational));
      final IASTAppendable result = F.PlusAlloc(others.argSize() + 1);
      boolean isClosed = true;
      if (!together.isZero()) {
        // a polynomial, which diverges, would be split into its terms again
        isClosed = !together.isPlus() && !isDivergentRational(together, k, engine)
            && appendTermSum(result, together, sum, engine);
      }
      for (int i = 1; i < others.size() && isClosed; i++) {
        isClosed = appendTermSum(result, others.get(i), sum, engine);
      }
      if (isClosed) {
        return result.oneIdentity0();
      }
    }
    if (!others.isEmpty()) {
      // (1+2^k)^2/4^k has a closed form as 4^(-k)+2^(1-k)+1
      final IExpr expanded = engine.evaluate(F.Expand(plus));
      if (expanded.isPlus() && !expanded.equals(plus)) {
        final IASTAppendable result = F.PlusAlloc(1);
        if (appendTermSum(result, expanded, sum, engine)) {
          return result.oneIdentity0();
        }
      }
    }
    // the convergence can't be decided for terms with an unevaluated product or sum
    if (Errors.isHeard(S.Sum, "div", engine) && !engine.isNumericMode()
        && plus.isFree(x -> (x.isAST(S.Product) || x.isAST(S.Sum)) && !x.isFree(k), false)) {
      final IExpr diverges = TimeLimits.callOrNil(engine,
          () -> F.booleSymbol(isDivergentSeries(plus, rational, others, k, engine)),
          MachineProfile.millis(DIVERGENCE_TEST_MILLIS));
      if (diverges.isTrue()) {
        // Sum does not converge.
        return Errors.printMessage(S.Sum, "div", F.List(), engine);
      }
    }
    return F.NIL;
  }

  /**
   * Whether one of the rational <code>terms</code> has a pole at an index of the infinite range
   * <code>iterator</code>.
   */
  private static boolean hasPoleInRange(IAST terms, ISymbol k, IExpr iterator, EvalEngine engine) {
    final IExpr from =
        iterator.argSize() == 2 ? F.C1 : engine.evaluate(((IAST) iterator).arg2());
    for (IExpr term : terms) {
      IExpr denominator = engine.evaluate(F.Denominator(term));
      if (denominator.isFree(k)) {
        continue;
      }
      if (!from.isInteger()) {
        // the indices are from, from+1, from+2,...
        denominator = engine.evaluate(F.subst(denominator, k, F.Plus(from, k)));
      }
      if (hasIntegerRootFrom(denominator, k, from.isInteger() ? (IInteger) from : F.C0, engine)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether the infinite series of the rational function <code>f</code> of <code>k</code>, which
   * isn't <code>0</code>, diverges: the degree of its denominator isn't larger than the one of its
   * numerator by at least <code>2</code>.
   */
  private static boolean isDivergentRational(IExpr f, ISymbol k, EvalEngine engine) {
    final int numerator = engine.evaluate(F.Exponent(F.Numerator(f), k)).toIntDefault();
    final int denominator = engine.evaluate(F.Exponent(F.Denominator(f), k)).toIntDefault();
    return F.isPresent(numerator) && F.isPresent(denominator)
        && (long) denominator - numerator < 2L;
  }

  /**
   * Whether the infinite series of <code>plus</code> diverges: one part of it diverges and the
   * others converge, at least for some values of their parameters, or {@link S#SumConvergence}
   * decides it for the whole summand, where divergent parts may cancel.
   *
   * @param rational the rational terms of <code>plus</code>, which are one part
   * @param others the other terms
   */
  private static boolean isDivergentSeries(IAST plus, IAST rational, IAST others, ISymbol k,
      EvalEngine engine) {
    int divergent = 0;
    boolean isDecided = true;
    final IExpr together = engine.evaluate(F.Together(rational));
    if (!together.isZero()) {
      divergent += isDivergentRational(together, k, engine) ? 1 : 0;
    }
    for (int i = 1; i < others.size() && isDecided && divergent < 2; i++) {
      final IExpr converges = engine.evalQuiet(F.binaryAST2(S.SumConvergence, others.get(i), k));
      divergent += converges.isFalse() ? 1 : 0;
      isDecided = converges.isFree(S.SumConvergence, true);
    }
    if (isDecided && divergent < 2) {
      return divergent == 1;
    }
    return engine.evalQuiet(F.binaryAST2(S.SumConvergence, plus, k)).isFalse();
  }

  /**
   * Append the sum of <code>term</code> over the iterator of <code>sum</code> to
   * <code>result</code>.
   *
   * @return <code>false</code> if it has no finite closed form
   */
  private static boolean appendTermSum(IASTAppendable result, IExpr term, IAST sum,
      EvalEngine engine) {
    final IExpr termSum = engine.evalQuiet(sum.setAtCopy(1, term));
    if (hasUnevaluatedSum(termSum, term) || !termSum.isSpecialsFree()) {
      return false;
    }
    result.append(termSum);
    return true;
  }

  /** A sum with one iterator whose summand is a difference <code>g(k)-g(k+s)</code>. */
  private static @AllowNIL IExpr telescopingSum(IAST plus, IAST sum, String forcedMethod,
      EvalEngine engine) {
    if (forcedMethod != null || !sum.isAST2() || !sum.arg2().isList()) {
      return F.NIL;
    }
    final IAST iterator = (IAST) sum.arg2();
    if (iterator.argSize() < 2 || iterator.argSize() > 3 || !iterator.arg1().isSymbol()) {
      return F.NIL;
    }
    return SumElementary.telescopingSum(plus, (ISymbol) iterator.arg1(),
        iterator.isAST2() ? F.C1 : iterator.arg2(), iterator.last(), engine);
  }

  /**
   * A summand (or factor) with a machine number makes the sum (or product) over numeric iterators
   * a machine number: <code>Sum(1.0/k^2, {k,1,10})</code> is <code>1.54977</code>. Since
   * <code>1.0*f</code> evaluates to <code>f</code> for a symbolic <code>f</code>, the summand
   * isn't evaluated with symbolic iterator variables first: it's evaluated term by term as it is
   * written, where <code>1.0*f</code> is a machine number. A number which is still exact, like
   * <code>1.0*Sqrt(2)</code>, becomes a machine number at the end. A rational number stays exact:
   * the terms of <code>Sum(Floor(2.3+k), {k,1,3})</code> are integers.
   *
   * @param ast <code>Sum(f, iter1, ...)</code> or <code>Product(f, iter1, ...)</code>
   * @param prototype the empty <code>Plus()</code> or <code>Times()</code>
   * @return the sum or product, or {@link F#NIL} if the summand has no machine number or the
   *         iterators aren't numeric
   */
  static @AllowNIL IExpr numericIteration(IAST ast, IAST prototype, EvalEngine engine) {
    if (ast.size() > 2 && !engine.isNumericMode()
        && ast.arg1().has(x -> x.isInexactNumber() && x.isMachineNumber(), false)
        && hasNumericIterators(ast)) {
      IExpr result = evaluateTerms(ast, prototype, engine);
      if (result.isPresent()) {
        result = engine.evaluate(result);
        // a rational number stays exact: 0*1.5 is 0, and Floor(2.3) is 2
        if (!result.isRational() && result.isNumericFunction(true)
            && result.isFree(x -> x.isInexactNumber(), false)) {
          return engine.evalN(result);
        }
        return result;
      }
    }
    return F.NIL;
  }

  /**
   * A list as the upper bound of an iterator stands for one sum of each of its elements:
   * <code>Sum(i, {i, 1, {2, 3}})</code> is <code>{Sum(i, {i, 1, 2}), Sum(i, {i, 1, 3})}</code>.
   */
  static @AllowNIL IExpr threadBounds(IAST ast) {
    for (int i = 2; i < ast.size(); i++) {
      if (ast.get(i).isList() && ast.get(i).argSize() >= 3) {
        final IAST iterator = (IAST) ast.get(i);
        if (iterator.arg3().isList()) {
          final int position = i;
          return ((IAST) iterator.arg3())
              .map(x -> ast.setAtCopy(position, iterator.setAtCopy(3, x)));
        }
      }
    }
    return F.NIL;
  }

  /**
   * Evaluate the bounds and the value lists of the iterators of <code>Sum(f, iter1, ...)</code>
   * before the summand, like <code>Exponent(p, x)</code> in <code>{i, 1, Exponent(p, x)}</code> or
   * <code>g(12)</code> in <code>{f, g(12)}</code>. A bound which contains the variable of an outer
   * iterator is left as it is; the other bounds of an inner iterator are evaluated with the outer
   * iterator variables localized, so that a global value of such a variable doesn't leak in.
   *
   * @return the sum with the evaluated bounds, or {@link F#NIL} if no bound changed
   */
  static @AllowNIL IAST evaluateIteratorBounds(IAST ast, EvalEngine engine) {
    IASTMutable result = F.NIL;
    final IASTAppendable outerVariables = F.ListAlloc(ast.argSize());
    for (int i = 2; i < ast.size(); i++) {
      IExpr iterator = ast.get(i);
      if (!iterator.isList() || iterator.argSize() < 2 || iterator.argSize() > 4) {
        return F.NIL;
      }
      IAST list = (IAST) iterator;
      IASTMutable newList = F.NIL;
      for (int j = 2; j < list.size(); j++) {
        IExpr bound = list.get(j);
        // an association evaluates to a copy which isn't equal to it
        if (bound.isNumber() || bound.isListOrAssociation() || bound.isAST(S.Association)
            || (bound.isAtom() && !bound.isSymbol())
            // exists() compares the arguments only: contains() also matches the head List, so a
            // bound with a list in it like f({1,1}) looked like it depended on an outer variable
            || !bound.isFree(x -> outerVariables.exists(v -> v.equals(x)), true)) {
          continue;
        }
        IExpr value = outerVariables.isEmpty() ? engine.evaluate(bound)
            : engine.evalBlock(() -> engine.evaluate(bound), outerVariables);
        if (!value.equals(bound)) {
          if (newList.isNIL()) {
            newList = list.copy();
          }
          newList.set(j, value);
        }
      }
      if (newList.isPresent()) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        result.set(i, newList);
      }
      if (list.arg1().isVariable()) {
        outerVariables.append(list.arg1());
      }
    }
    return result;
  }

  /**
   * Test if all iterators of <code>Sum(f, iter1, iter2, ...)</code> run over a finite list of
   * numbers: <code>{i, imax}</code>, <code>{i, imin, imax}</code>, <code>{i, imin, imax, di}</code>
   * with real bounds, or <code>{i, {i1, i2, ...}}</code>. The bounds of an inner iterator may
   * depend on the variables of the outer iterators: <code>Sum(f(i,j), {i,1,3}, {j,1,i})</code>.
   */
  static boolean hasNumericIterators(IAST ast) {
    final IASTAppendable outerVariables = F.ListAlloc(ast.argSize());
    for (int i = 2; i < ast.size(); i++) {
      IExpr iterator = ast.get(i);
      if (!iterator.isList() || iterator.argSize() < 2 || iterator.argSize() > 4) {
        return false;
      }
      IAST list = (IAST) iterator;
      if (list.isAST2() && list.arg2().isList()) {
        outerVariables.append(list.arg1());
        continue;
      }
      for (int j = 2; j < list.size(); j++) {
        // the bound is not evaluated here - evaluateIteratorBounds evaluated it before: it is
        // numeric if it has no symbol without a value other than the outer iterator variables
        IExpr bound = list.get(j);
        if (bound.isReal()) {
          continue;
        }
        // a built-in function like Length in {i, 1, Length(list)} is no unknown
        if (!bound.isFree(x -> x == S.Infinity || x == S.ComplexInfinity
            || x.isAST(S.DirectedInfinity) || (x.isSymbol() && !x.isBuiltInSymbol()
                && x.isVariable() && !outerVariables.contains(x)
                && !((ISymbol) x).hasAssignedSymbolValue()),
            true)) {
          return false;
        }
      }
      outerVariables.append(list.arg1());
    }
    return true;
  }

  /**
   * Test if a sum or product over numeric iterators is evaluated term by term, with the iterator
   * variables set, and never with symbolic iterator variables: its summand decides on the form of
   * its arguments. A predicate like <code>OddQ(i)</code> is <code>False</code> for a symbolic
   * <code>i</code>, and <code>Numerator(i/2)</code> is <code>i</code>; such a summand is always
   * evaluated term by term. The rules of a user-defined function may match a symbolic argument
   * differently from a number, or never end for it; such a summand is evaluated term by term if the
   * range has at most {@link #MAX_TERM_BY_TERM} terms.
   *
   * @param ast <code>Sum(f, iter1, ...)</code> or <code>Product(f, iter1, ...)</code>
   */
  static boolean isTermByTerm(IAST ast, EvalEngine engine) {
    if (ast.size() <= 2 || !hasNumericIterators(ast)) {
      return false;
    }
    if (Iterator.hasListValues(ast)) {
      // {5,7} - h with a symbol h isn't {5,7} - {1,0} with h = {1,0}
      return true;
    }
    final IExpr summand = ast.arg1();
    if (engine.hasUserOptions() && termCount(ast, engine) <= MAX_TERM_BY_TERM && !summand
        .isFree(x -> x.isAST(S.Sum) || x.isAST(S.Product), false)) {
      // the stored options hold for a sum or product in the terms, and not for the ones which are
      // made here
      return true;
    }
    if (!summand.isFree(Sum::isStructuralCall, false)) {
      // evaluated with symbolic iterator variables the result is wrong, a long range is slow
      return true;
    }
    // the rules of a user-defined function are mostly fine for symbolic arguments, and a long range
    // keeps its closed form: f(x_):=x^2; Sum(f(i)*j, {i,1,10^6}, {j,1,10^6})
    return !summand.isFree(Sum::isUserFunctionCall, false)
        && termCount(ast, engine) <= MAX_TERM_BY_TERM;
  }

  /**
   * The built-in functions, apart from the predicates whose name ends with <code>Q</code>, whose
   * value for a symbol is not their value at the numbers: <code>Numerator(k/2)</code> is
   * <code>k</code>, <code>Numerator(1/2)</code> is <code>1</code>; <code>Length(Range(k))</code>
   * is <code>1</code>, <code>Length(Range(3))</code> is <code>3</code>.
   */
  private static final java.util.Set<ISymbol> STRUCTURAL_FUNCTIONS =
      java.util.Set.of(S.Switch, S.Numerator, S.Denominator, S.NumeratorDenominator, S.Head,
          S.Exponent, S.Part, S.Depth, S.LeafCount, S.Variables, S.Length, S.Dimensions,
          S.Coefficient);

  /** The functions whose last argument is their variable, the others are parameters. */
  private static final java.util.Set<ISymbol> HYPERGEOMETRIC_FUNCTIONS =
      java.util.Set.of(S.Hypergeometric0F1, S.Hypergeometric0F1Regularized, S.Hypergeometric1F1,
          S.Hypergeometric1F1Regularized, S.Hypergeometric2F1, S.Hypergeometric2F1Regularized,
          S.HypergeometricPFQ, S.HypergeometricPFQRegularized, S.HypergeometricU);

  /**
   * Whether the summand or factor of <code>ast</code> over a short range of numbers has a
   * hypergeometric function with the index in a parameter. Its form for a symbolic <code>k</code>
   * holds for general parameters and has no value at the integers, where the series terminates:
   * <code>Hypergeometric2F1(-k, k+1, -k-1, 1)</code> is <code>ComplexInfinity</code> for a symbol
   * and <code>1</code> for <code>k=0</code>.
   */
  static boolean hasIndexInParameter(IAST ast, EvalEngine engine) {
    final IAST variables = Iterator.iteratorVariables(ast, ast.size());
    return !ast.arg1()
        .isFree(x -> x.isAST() && HYPERGEOMETRIC_FUNCTIONS.contains(x.head())
            && ((IAST) x).argSize() > 1 && !((IAST) x).removeFromEnd(x.argSize())
                .isFree(y -> variables.contains(y), true),
            false)
        && termCount(ast, engine) <= MAX_TERM_BY_TERM;
  }

  /**
   * The built-in functions whose evaluation changes the value of a symbol, has local variables or an
   * output: they are evaluated once for each term, as the random functions are. In
   * <code>g=GCD(u,v); If(g>1,u*g,0)</code> a symbolic <code>v</code> decides the condition before
   * <code>v</code> has a value.
   */
  private static final java.util.Set<ISymbol> SIDE_EFFECT_FUNCTIONS = java.util.Set.of(
      S.CompoundExpression, S.Set, S.SetDelayed, S.Unset, S.Clear, S.ClearAll, S.Module, S.Block,
      S.Do, S.For, S.While, S.Print, S.Echo, S.Sow, S.Throw, S.AppendTo, S.PrependTo, S.AddTo,
      S.SubtractFrom, S.TimesBy, S.DivideBy, S.Increment, S.Decrement, S.PreIncrement,
      S.PreDecrement, S.AssociateTo);

  /** Most terms of a sum or product with a user-defined function evaluated one by one. */
  private static final long MAX_TERM_BY_TERM = 100_000L;

  /** Test if <code>x</code> calls a structural predicate or function. */
  private static boolean isStructuralCall(IExpr x) {
    if (!x.isAST() || !x.head().isBuiltInSymbol()) {
      return false;
    }
    ISymbol head = (ISymbol) x.head();
    // the symbol name is lower case with the relaxed syntax
    String name = head.getSymbolName();
    return STRUCTURAL_FUNCTIONS.contains(head) || SIDE_EFFECT_FUNCTIONS.contains(head)
        || name.regionMatches(true, 0, "Random", 0, 6)
        || (name.length() > 1 && Character.toUpperCase(name.charAt(name.length() - 1)) == 'Q');
  }

  /** Test if a closed form has a function which its summand doesn't have. */
  private static boolean hasNewFunction(IExpr closedForm, IExpr summand) {
    return !closedForm.isFree(x -> x.isAST() && !x.isPlus() && !x.isTimes() && !x.isPower()
        && !x.isList() && summand.isFree(x.head(), true), false);
  }

  /** Test if <code>x</code> calls a symbol which has user-defined rules. */
  private static boolean isUserFunctionCall(IExpr x) {
    return x.isAST() && x.head().isSymbol() && !x.head().isBuiltInSymbol()
        && ((ISymbol) x.head()).getRulesData() != null;
  }

  /**
   * Estimate the number of terms of <code>Sum(f, iter1, iter2, ...)</code> over numeric iterators:
   * a bound which depends on an outer iterator variable is taken at the smallest and the largest
   * value of that variable.
   *
   * @return the estimate, or {@link Long#MAX_VALUE} if a range can't be counted
   */
  private static long termCount(IAST ast, EvalEngine engine) {
    // the smallest and the largest value of each outer iterator variable
    java.util.Map<IExpr, IExpr> lowest = new java.util.HashMap<>();
    java.util.Map<IExpr, IExpr> highest = new java.util.HashMap<>();
    long count = 1L;
    for (int i = 2; i < ast.size(); i++) {
      IAST iterator = (IAST) ast.get(i);
      IExpr variable = iterator.arg1();
      long n;
      if (iterator.isAST2() && iterator.arg2().isList()) {
        n = iterator.arg2().argSize();
      } else {
        IExpr from = iterator.argSize() == 2 ? F.C1 : iterator.arg2();
        IExpr to = iterator.argSize() == 2 ? iterator.arg2() : iterator.arg3();
        IExpr step = iterator.argSize() == 4 ? iterator.arg4() : F.C1;
        double[] fromRange = boundRange(from, lowest, highest, engine);
        double[] toRange = boundRange(to, lowest, highest, engine);
        double[] stepRange = boundRange(step, lowest, highest, engine);
        if (fromRange == null || toRange == null || stepRange == null || stepRange[0] <= 0.0) {
          return Long.MAX_VALUE;
        }
        double terms = Math.floor((toRange[1] - fromRange[0]) / stepRange[0]) + 1.0;
        if (terms > MAX_TERM_BY_TERM) {
          return Long.MAX_VALUE;
        }
        n = Math.max(0L, (long) terms);
        if (variable.isSymbol()) {
          lowest.put(variable, F.num(fromRange[0]));
          highest.put(variable, F.num(toRange[1]));
        }
      }
      count *= Math.max(n, 1L);
      if (count > MAX_TERM_BY_TERM) {
        return Long.MAX_VALUE;
      }
    }
    return count;
  }

  /**
   * The smallest and largest value of an iterator bound, with the outer iterator variables set to
   * their smallest and to their largest values.
   *
   * @return <code>{min, max}</code> or <code>null</code> if the bound is no real number
   */
  private static double[] boundRange(IExpr bound, java.util.Map<IExpr, IExpr> lowest,
      java.util.Map<IExpr, IExpr> highest, EvalEngine engine) {
    double[] range = null;
    for (java.util.Map<IExpr, IExpr> values : java.util.List.of(lowest, highest)) {
      IExpr value = engine.evalQuiet(F.N(values.isEmpty() ? bound : F.subst(bound, values)));
      if (!value.isReal()) {
        return null;
      }
      double d = ((org.matheclipse.core.interfaces.IReal) value).doubleValue();
      if (Double.isNaN(d) || Double.isInfinite(d)) {
        return null;
      }
      range = range == null ? new double[] {d, d}
          : new double[] {Math.min(range[0], d), Math.max(range[1], d)};
    }
    return range;
  }

  /** The longest range of a sum of binomials which is written out term by term. */
  private static final long BINOMIAL_ENUMERATION_LIMIT = 10_000L;

  /**
   * A sum over a range of numbers whose summand has an indexed variable in it, an undefined
   * <code>v(i)</code>: there is no closed form to look for, the terms are written out as they are.
   * <code>Sum((v(i)-i)^2, {i,1,3})</code> is <code>(-1+v(1))^2+(-2+v(2))^2+(-3+v(3))^2</code>;
   * expanded first, it was the polynomial <code>14-2*v(1)+v(1)^2-...</code>, which has rounding
   * errors where the squares have none - <code>FindMinimum</code> reported
   * <code>-1.77636*10^-15</code> as the minimum of the sum of squares.
   *
   * <p>
   * A short range of a summand with a binomial which depends on the iterator variable is written
   * out too: a closed form found for a symbolic binomial may hold only for generic values of the
   * iterator, <code>Binomial(-1, 0)</code> is <code>1</code> though <code>Binomial(k-1, k)</code>
   * is <code>0</code> for every positive <code>k</code>.
   *
   * @return {@link F#NIL} if the sum is not of this form
   */
  private static IExpr enumerateIndexed(IAST ast, EvalEngine engine) {
    for (int i = 2; i < ast.size(); i++) {
      IExpr iterator = ast.get(i);
      if (!iterator.isList() || iterator.argSize() < 2 || iterator.argSize() > 3
          || !iterator.first().isSymbol()) {
        return F.NIL;
      }
      IAST list = (IAST) iterator;
      for (int j = 2; j < list.size(); j++) {
        if (!engine.evaluate(list.get(j)).isInteger()) {
          return F.NIL;
        }
      }
    }
    final IExpr summand = ast.arg1();
    boolean indexed = false;
    for (int i = 2; i < ast.size() && !indexed; i++) {
      final IExpr variable = ast.get(i).first();
      indexed = !summand.isFree(x -> x.isUserSymbolFunction()
          && ((ISymbol) x.head()).getRulesData() == null && !x.isFree(variable), false);
    }
    if (!indexed && termCount(ast, engine) <= BINOMIAL_ENUMERATION_LIMIT) {
      for (int i = 2; i < ast.size() && !indexed; i++) {
        final IExpr variable = ast.get(i).first();
        indexed = !summand.isFree(
            x -> (x.isAST(S.Binomial) || x.isAST(S.Multinomial)) && !x.isFree(variable), false);
      }
    }
    if (!indexed) {
      return F.NIL;
    }
    IASTAppendable table = F.ast(S.Table, ast.size());
    table.append(summand);
    // Table nests its first iterator outermost, as Sum does
    for (int i = 2; i < ast.size(); i++) {
      table.append(ast.get(i));
    }
    IExpr terms = engine.evaluate(table);
    if (!terms.isList()) {
      return F.NIL;
    }
    return ast.size() == 3 ? ((IAST) terms).setAtCopy(0, S.Plus) : F.Total(F.Flatten(terms));
  }

  /**
   * Test if a result contains a <code>Sum</code> which is not already a part of the summand, so
   * that a sum was left unevaluated. An unevaluated sum written in the summand, which doesn't depend
   * on the iterator, may stay: <code>Sum(k+Sum(g(j),{j,1,m}),{k,1,n})</code> has a closed form.
   */
  private static boolean hasUnevaluatedSum(IExpr result, IExpr summand) {
    return !result.isFree(x -> x.isAST(S.Sum) && summand.isFree(x), false);
  }

  /**
   * The summation rules know factorials of the iterator variable, but not the equivalent
   * <code>Gamma</code> - which is how <code>Product</code> writes a shifted linear factor, like
   * <code>Product(k+1, {k,1,n}) == Gamma(2+n)</code>. Retry the sum with
   * <code>Gamma(k+m) -&gt; (k+m-1)!</code> for integers <code>m &gt;= 0</code>.
   *
   * @return {@link F#NIL} if the summand contains no such <code>Gamma</code> or the rewritten sum
   *         has no closed form
   */
  private static IExpr sumGammaAsFactorial(IAST sum, EvalEngine engine) {
    IExpr iterator = sum.arg2();
    IExpr k = iterator.isList() && iterator.argSize() >= 1 ? iterator.first() : iterator;
    if (!k.isSymbol()) {
      return F.NIL;
    }
    IExpr summand = sum.arg1();
    if (!summand.has(S.Gamma, true)) {
      return F.NIL;
    }
    IExpr rewritten = summand.replaceAll(e -> {
      if (e.isAST(S.Gamma, 2) && !e.first().isFree(k)) {
        IExpr shift = engine.evaluate(F.Subtract(e.first(), k));
        if (shift.isInteger() && !shift.isNegative()) {
          return F.Factorial(F.Plus(k, shift, F.CN1));
        }
      }
      return F.NIL;
    });
    if (rewritten.isNIL()) {
      return F.NIL;
    }
    IExpr result = engine.evalQuiet(F.Sum(rewritten, iterator));
    if (result.isFreeAST(S.Sum) && result.isFreeAST(S.DifferenceRoot)) {
      return result;
    }
    return F.NIL;
  }

  /**
   * Map a <code>Method-&gt;...</code> option value to one of the supported algorithm names
   * <code>"Polynomial"</code>, <code>"Geometric"</code> or <code>"Gosper"</code>.
   *
   * @return the canonical method name or <code>null</code> if not recognized
   */
  private static String methodName(IExpr methodValue) {
    String name = null;
    if (methodValue.isString() || methodValue.isSymbol()) {
      name = methodValue.toString();
    }
    if (name != null) {
      if (name.equalsIgnoreCase("Polynomial")) {
        return "Polynomial";
      }
      if (name.equalsIgnoreCase("Geometric")) {
        return "Geometric";
      }
      if (name.equalsIgnoreCase("Gosper")) {
        return "Gosper";
      }
      if (name.equalsIgnoreCase("Zeilberger")) {
        return "Zeilberger";
      }
    }
    return null;
  }

  /** The distance in steps from an inexact upper bound which is taken as having reached it. */
  private static final double ROUNDING_TOLERANCE = 1.0e-12;

  /**
   * The sum with the upper bound of every iterator with numeric bounds replaced by the last value
   * the iterator takes: <code>{k, 0, 5/2}</code> is <code>{k, 0, 2}</code>, so that the closed
   * forms of a symbolic upper bound don't take <code>5/2</code> for it. With an exact lower bound
   * and step an inexact upper bound is reached up to rounding errors like in the end test of the
   * iterator: <code>{k, 0, 2.5}</code> is <code>{k, 0, 2}</code>.
   *
   * @return {@link F#NIL} if all such bounds are reached by the iterator already
   */
  private static @AllowNIL IAST lastValueBounds(IAST sum, EvalEngine engine) {
    IASTMutable result = F.NIL;
    for (int i = 2; i < sum.size(); i++) {
      IExpr iterator = sum.get(i);
      if (!iterator.isList() || iterator.argSize() < 2 || iterator.argSize() > 4
          || !iterator.first().isVariable()) {
        continue;
      }
      IExpr from = iterator.argSize() == 2 ? F.C1 : iterator.second();
      IExpr to = iterator.argSize() == 2 ? iterator.second() : ((IAST) iterator).get(3);
      IExpr step = iterator.argSize() == 4 ? ((IAST) iterator).get(4) : F.C1;
      if (!isRealConstant(from) || !isRealConstant(step) || step.isZero()) {
        continue;
      }
      IExpr count;
      if (isRealConstant(to)) {
        count = engine.evaluate(F.Floor(F.Divide(F.Subtract(to, from), step)));
        if (!count.isInteger()) {
          continue;
        }
      } else if (to.isReal()) {
        double steps = engine.evaluate(F.Divide(F.Subtract(to, from), step)).evalfNaN();
        if (Double.isNaN(steps) || Math.abs(steps) > 1.0e15) {
          continue;
        }
        count = F.ZZ((long) Math.floor(steps + ROUNDING_TOLERANCE));
      } else {
        continue;
      }
      if (count.isNegative()) {
        // an empty range: {k, 0, -1/2} is {k, 0, -1}
        count = F.CN1;
      }
      IExpr last = engine.evaluate(F.Plus(from, F.Times(step, count)));
      if (last.equals(to)) {
        continue;
      }
      IAST bounded = iterator.argSize() == 4
          ? F.List(iterator.first(), from, last, step)
          : F.List(iterator.first(), from, last);
      if (result.isNIL()) {
        result = sum.copy();
      }
      result.set(i, bounded);
    }
    return result;
  }

  /**
   * An exact real number or an exact real numeric constant like <code>Pi</code> or
   * <code>Sqrt(2)</code>. An inexact bound is left to the end test of the iterator, which allows
   * for rounding: <code>{x, 0, 1.-2.^-51, 0.1}</code> ends at <code>1.0</code>.
   */
  private static boolean isRealConstant(IExpr bound) {
    // a symbol like an outer iterator variable may have a global value which the sum must not use
    return bound.isRational() || (bound.isFree(x -> x.isSymbol() && x.isVariable(), true)
        && bound.isFree(x -> x.isInexactNumber(), true) && bound.isNumericFunction(true)
        && bound.isRealResult() && !bound.isDirectedInfinity());
  }

  protected static IExpr evaluateSum(final IAST preevaledSum, EvalEngine engine) {
    return evaluateSum(preevaledSum, null, engine);
  }

  /**
   * A sum or product over several iterators, one of whose outer iterators is <code>{n}</code> with a
   * count <code>n</code> which is no real number: <code>Sum(y, {m}, {2})</code> stays unevaluated,
   * while a numeric constant like <code>{Pi}</code> is a count. Alone, or as the innermost iterator
   * like in <code>Sum(x, {x, 1, 3}, {m})</code>, <code>{m}</code> with a symbol <code>m</code> is
   * the indefinite sum over <code>m</code>.
   */
  static boolean hasSymbolicCount(IAST ast) {
    if (ast.argSize() < 3 || !ast.get(2).isList() || !ast.get(3).isList()) {
      return false;
    }
    for (int i = 2; i < ast.size() - 1; i++) {
      IExpr iterator = ast.get(i);
      // a symbol assumed real is no count either
      if (iterator.isList1() && !iterator.first().isList()
          && !(iterator.first().isNumericFunction(true) && iterator.first().isRealResult())) {
        return true;
      }
    }
    return false;
  }

  protected static IExpr evaluateSum(final IAST preevaledSum, String forcedMethod,
      EvalEngine engine) {
    if (forcedMethod != null) {
      // strictly use the requested algorithm and don't fall back to the heuristic rules
      return forcedSummation(preevaledSum, forcedMethod, engine);
    }
    if (hasSymbolicCount(preevaledSum)) {
      return F.NIL;
    }
    IAST integerRanges = lastValueBounds(preevaledSum, engine);
    if (integerRanges.isPresent()) {
      return evaluateSum(integerRanges, forcedMethod, engine);
    }
    if (preevaledSum.argSize() >= 2) {
      try {
        IExpr lastArg = preevaledSum.last();
        final IAST list = lastArg.makeList();
        if (list.isAST1()) {
          // indefinite sum case
          IExpr variable = list.arg1();
          if (preevaledSum.arg1().isFree(variable) && variable.isVariable()) {
            return indefiniteSum(preevaledSum, variable);
          }
          if (lastArg.isList() && variable.isVariable() && preevaledSum.isAST2()) {
            // Sum(f(n), {n}) with a symbol n is the indefinite sum Sum(f(n), n)
            IExpr indefinite = engine.evaluate(F.Sum(preevaledSum.arg1(), variable));
            return indefinite.isFreeAST(S.Sum) ? indefinite : F.NIL;
          }
        }

        // the variables of the outer iterators are symbolic while the innermost sum is reduced on
        // its own; a global value like i=7 in Sum(x,{i,2},{x,0,i}) must not leak into it
        final IAST outerVariables = Iterator.outerIteratorVariables(preevaledSum);
        IAST sumForm = preevaledSum;
        IAST lastList = list;
        if (list.isAST2() && !list.arg2().isList()) {
          // Sum(f(x),..., {x, a}) ==> Sum(f(x),..., {x, 1, a})
          lastList = F.List(list.arg1(), F.C1, list.arg2());
          sumForm = sumForm.setAtCopy(sumForm.argSize(), lastList);
        }
        if (preevaledSum.isAST2() && lastList.isAST3() && lastList.arg1().isSymbol()) {
          IExpr from = lastList.arg2();
          IExpr to = lastList.arg3();
          if ((from.isInfinity() && !to.isInfinity())
              || (to.isNegativeInfinity() && !from.isNegativeInfinity())) {
            // an empty range: from Infinity down to a finite bound
            return F.C0;
          }
          if (from.isNegativeInfinity()) {
            // k -> -k: a range from -Infinity is one to Infinity, a two-sided one two of them; the
            // closed forms of a finite lower bound don't take -Infinity for it
            IExpr reflected =
                reflectedSum(preevaledSum.arg1(), (ISymbol) lastList.arg1(), to, engine);
            if (reflected.isPresent()) {
              return reflected;
            }
          }
          IExpr pole = poleOnRange(preevaledSum.arg1(), (ISymbol) lastList.arg1(), from, to,
              engine);
          if (pole.isPresent()) {
            if (pole == S.Hold) {
              // a held sum: the symbolic bound may or may not reach the pole
              return F.NIL;
            }
            // 1/0 of the term at the pole
            Errors.printMessage(S.Power, "infy", F.list(F.Power(F.C0, F.CN1)), engine);
            return pole;
          }
        }
        if (preevaledSum.argSize() > 2) {
          if (isTermByTerm(preevaledSum, engine)) {
            // the innermost sum isn't reduced with symbolic outer variables: OddQ(i) would be False
            // for each i, and a recursive h(m_,n_):=Sum(h(i,j),{i,1,m-1},{j,1,n-1}) never ends
            IExpr terms = evaluateTerms(preevaledSum, Plus(), engine);
            return terms.isPresent() ? terms : F.NIL;
          }
          // Multiple iterators: reduce the innermost sum with the full engine, not just with the
          // rule table, and splice the result back. Only a closed form is spliced; a partially
          // evaluated sum, or a DifferenceRoot recurrence, would be pushed into the outer iterator
          // in a shape no outer summation can work with.
          IAST reducedSumForm = F.Sum(preevaledSum.arg1(), lastList);
          IExpr reducedResult =
              engine.evalBlock(() -> engine.evalQuietNIL(reducedSumForm), outerVariables);
          if (reducedResult.isPresent() && !reducedResult.equals(reducedSumForm)
              && reducedResult.isFreeAST(S.Sum) && reducedResult.isFreeAST(S.DifferenceRoot)
              && !Iterator.losesVariable(lastList, reducedResult, outerVariables)) {
            if (hasNewFunction(reducedResult, preevaledSum.arg1())
                && hasNumericIterators(preevaledSum)
                && termCount(preevaledSum, engine) <= MAX_TERM_BY_TERM) {
              // the closed form of Sum(i!, {i,0,k}) has a Subfactorial of a negative number for
              // each number k, which has no simpler form, though its value is an integer
              IExpr terms = evaluateTerms(preevaledSum, Plus(), engine);
              return terms.isPresent() ? terms : F.NIL;
            }
            IASTMutable result = sumForm.removeAtCopy(sumForm.argSize());
            result.set(1, reducedResult);
            // the outer sums must have a closed form too, otherwise the sum stays unevaluated as a
            // whole: Sum(k*g(j), {j,1,n}, {k,1,m}) isn't Sum(m*(1+m)*g(j)/2, {j,1,n})
            IExpr outerResult = engine.evaluate(result);
            return hasUnevaluatedSum(outerResult, preevaledSum.arg1()) ? F.NIL : outerResult;
          }
        } else if (!isSmallSymbolicRange(sumForm.arg1(), lastList, engine)) {
          IExpr powerSum = factoredPowerSum(sumForm.arg1(), lastList, engine);
          if (powerSum.isPresent()) {
            return powerSum;
          }
          if (lastList.isAST3() && lastList.arg1().isSymbol() && lastList.arg2().isInteger()
              && lastList.arg3().isInfinity()) {
            // before the rules, which leave HurwitzLerchPhi(z, 1, 2) for z^k/(k+2)
            IExpr polyLog = geometricRationalSeries(sumForm.arg1(), (ISymbol) lastList.arg1(),
                (IInteger) lastList.arg2(), engine);
            if (polyLog.isPresent()) {
              return polyLog;
            }
          }
          IExpr result = matcher1().apply(sumForm);
          if (result.isPresent()) {
            return result;
          }
        }

        if (preevaledSum.isAST2()) {
          // a long range of a rational summand: a closed form instead of millions of fractions
          final IAST range = lastList;
          IExpr longRange = engine.hasUserOptions() && isLongRange(range)
              && dependsOnStoredOptions(preevaledSum, engine) ? F.NIL
                  : engine.evalLibraryAlgorithm(S.Sum,
                      () -> longRationalRangeSum(preevaledSum.arg1(), range, engine));
          if (longRange.isPresent()) {
            return longRange;
          }
        }
        IExpr temp = evaluateTerms(preevaledSum, Plus(), engine);
        if (temp.isPresent()) {
          return temp;
        }
        VariablesSet variablesSet = determineIteratorExprVariables(preevaledSum);
        IAST varList = variablesSet.getVarList();
        IIterator<IExpr> iterator = null;
        if (lastArg.isList()) {
          lastArg = evalBlockWithoutReap(lastArg, varList);
          if (lastArg.isList()) {
            iterator = Iterator.createLocal((IAST) lastArg, preevaledSum.argSize(), outerVariables,
                engine);
          } else {
            if (lastArg.isReal()) {
              iterator = Iterator.create(F.list(lastArg), preevaledSum.argSize(), engine);
            } else {
              // Non-list iterator `1` at position `2` does not evaluate to a real numeric value.
              return Errors.printMessage(preevaledSum.topHead(), "nliter",
                  F.list(lastArg, F.ZZ(preevaledSum.argSize())), engine);
            }
          }
        }
        IExpr arg1 = preevaledSum.arg1();
        if (arg1.isTimes()) {
          if (variablesSet.size() > 0) {
            temp = collectConstantFactors(preevaledSum, (IAST) arg1, variablesSet, engine);
            if (temp.isPresent()) {
              return temp;
            }
          }
        }

        if (iterator != null) {
          if (arg1.isZero()) {
            // Sum(0, {k, n, m})
            return F.C0;
          }
          // A list style iterator like {e, {2,1,1,1}} has no "upper limit" ({@link IIterator}
          // returns null for it); such iterators are already handled by evaluateTableThrow above.
          if (iterator.isValidVariable() && iterator.getUpperLimit() != null
              && iterator.getUpperLimit().isInfinity()) {
            if (arg1.isPositiveResult() && arg1.isIntegerResult()) {
              // Sum(n, {k, a, Infinity}) ;n is positive integer
              return F.CInfinity;
            }
            if (arg1.isNegativeResult() && arg1.isIntegerResult()) {
              // Sum(n, {k, a, Infinity}) ;n is negative integer
              return F.CNInfinity;
            }
          }

          if (iterator.isValidVariable() && iterator.isNumericFunction()) {
            IAST resultList = Plus();
            temp = evaluateLast(preevaledSum.arg1(), iterator, resultList, F.C0, S.Sum);
            if (temp.isNIL() || temp.equals(resultList)) {
              return F.NIL;
            }
            if (preevaledSum.isAST2()) {
              return temp;
            } else {
              IASTAppendable result = preevaledSum.removeAtClone(preevaledSum.argSize());
              result.set(1, temp);
              return result;
            }
          }

          // The symbolic summation below needs real limits and a step. A list style iterator has
          // none of them ({@link IIterator} returns null), so skip it here.
          if (iterator.isValidVariable() && !iterator.isNumericFunction()
              && iterator.getLowerLimit() != null && iterator.getUpperLimit() != null
              && iterator.getStep() != null) {
            if (arg1.isAST(S.Piecewise) && iterator.getStep().isOne()) {
              IExpr summand = piecewiseInRange((IAST) arg1, iterator.getVariable(),
                  iterator.getLowerLimit(), iterator.getUpperLimit(), engine);
              if (summand.isPresent()) {
                IASTMutable result = preevaledSum.copy();
                result.set(1, summand);
                return result;
              }
            }
            if (iterator.getStep().isOne()) {
              if (iterator.getUpperLimit().isDirectedInfinity()) {
                temp = definiteSumInfinity(arg1, iterator, (IAST) lastArg, engine);
                if (temp.isPresent()) {
                  temp = digammaAtElementaryFractions(temp, engine);
                }
              } else {
                // a summand which ends before the upper bound: the sum to its last nonzero term
                temp = lowerBinomialSum(arg1, iterator.getVariable(), iterator.getLowerLimit(),
                    iterator.getUpperLimit(), engine);
                if (temp.isNIL()) {
                  temp = naturalEndSum(arg1, iterator.getVariable(), iterator.getLowerLimit(),
                      iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL()) {
                  temp = definiteSum(arg1, iterator, (IAST) lastArg, engine);
                }
                if (temp.isNIL()) {
                  temp = SumElementary.definite(arg1, iterator.getVariable(),
                      iterator.getLowerLimit(), iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL()) {
                  temp = alternatingRationalRangeSum(arg1, iterator.getVariable(),
                      iterator.getLowerLimit(), iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL()) {
                  temp = summationByParts(arg1, iterator.getVariable(), iterator.getLowerLimit(),
                      iterator.getUpperLimit(), false, engine);
                }
                if (temp.isNIL()) {
                  temp = binomialMomentSum(arg1, iterator.getVariable(),
                      iterator.getLowerLimit(), iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL()) {
                  // a terminating series summed by a classical theorem: cheaper than Gosper's
                  // algorithm, which can't sum most of them
                  temp = SumHypergeometric.terminatingSum(arg1, iterator.getVariable(),
                      iterator.getLowerLimit(), iterator.getUpperLimit(), true, engine);
                }
                if (temp.isNIL()) {
                  // Polynomial -> Geometric -> Gosper algorithm cascade
                  temp = summationByMethod(arg1, iterator.getVariable(), iterator.getLowerLimit(),
                      iterator.getUpperLimit(), null, engine);
                }
                if (temp.isNIL()) {
                  // partial fractions -> PolyGamma / HarmonicNumber; after Gosper, so that a
                  // telescoping sum keeps its elementary closed form
                  temp = rationalSum(arg1, iterator.getVariable(), iterator.getLowerLimit(),
                      iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL() && iterator.getLowerLimit().isInteger()
                    && !iterator.getUpperLimit().isInteger()
                    && isRationalFunction(arg1, iterator.getVariable(), engine)) {
                  // irreducible factors of the denominator: residues at their roots
                  final IExpr summand = arg1;
                  final IIterator<IExpr> it = iterator;
                  temp = TimeLimits.callOrNil(engine,
                      () -> partialFractionRangeSum(summand, it.getVariable(),
                          (IInteger) it.getLowerLimit(), it.getUpperLimit(), engine),
                      org.matheclipse.core.basic.MachineProfile.millis(SYMBOLIC_BOUND_MILLIS));
                }
                if (temp.isNIL()) {
                  // a partial sum of the exponential series: incomplete Gamma functions
                  temp = exponentialPartialSum(arg1, iterator.getVariable(),
                      iterator.getLowerLimit(), iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL()) {
                  // a partial sum of the series of LerchPhi
                  temp = lerchPartialSum(arg1, iterator.getVariable(), iterator.getLowerLimit(),
                      iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL()) {
                  // a sum which is a hypergeometric term in the upper bound: Zeilberger's
                  // recurrence of order 1
                  temp = SumZeilberger.sum(arg1, iterator.getVariable(), iterator.getLowerLimit(),
                      iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL()) {
                  // a series which stops by itself at the upper bound
                  temp = SumHypergeometric.terminatingSum(arg1, iterator.getVariable(),
                      iterator.getLowerLimit(), iterator.getUpperLimit(), false, engine);
                }
                if (temp.isNIL()) {
                  temp = SumHypergeometric.withoutTail(arg1, iterator.getVariable(),
                      iterator.getLowerLimit(), iterator.getUpperLimit(), engine);
                }
                if (temp.isNIL()) {
                  // DIFFERENCE ROOT FALLBACK
                  // Holonomic sequence encoding using DifferenceRoot
                  temp = differenceRootFallback(arg1, iterator.getVariable(),
                      iterator.getLowerLimit(), iterator.getUpperLimit(), engine);
                }
                temp = rationalInBound(temp, iterator.getUpperLimit(), engine);
              }
            } else {
              // A stepped iterator is reindexed onto a step of 1 and summed again; the engines
              // above all assume a step of 1.
              temp = steppedSum(arg1, iterator, engine);
            }
            if (temp.isPresent()) {
              if (preevaledSum.isAST2()) {
                return temp;
              }
              IASTAppendable result = preevaledSum.removeAtClone(preevaledSum.argSize());
              result.set(1, temp);
              return result;
            }
          }

        } else if (lastArg.isSymbol()) {
          temp = indefiniteSum(arg1, (ISymbol) lastArg);
          if (temp.isNIL()) {
            temp = lowerBinomialSum(arg1, (ISymbol) lastArg, F.NIL, F.NIL, engine);
          }
          if (temp.isNIL()) {
            // Polynomial -> Geometric -> Gosper algorithm cascade for the indefinite sum
            temp = summationByMethod(arg1, (ISymbol) lastArg, F.NIL, F.NIL, null, engine);
          }
          if (temp.isNIL()) {
            // the antidifference Sum(f(j), {j, 1, k-1})
            temp = summationByParts(arg1, (ISymbol) lastArg, F.C1, ((ISymbol) lastArg).dec(), true,
                engine);
          }
          if (temp.isNIL()) {
            temp = SumElementary.indefinite(arg1, (ISymbol) lastArg, engine);
          }
          if (temp.isPresent()) {
            if (preevaledSum.isAST2()) {
              return temp;
            } else {
              IASTAppendable result = preevaledSum.removeAtClone(preevaledSum.argSize());
              result.set(1, temp);
              return result;
            }
          }
        }
      } catch (ValidateException ve) {
        return Errors.printMessage(preevaledSum.topHead(), ve, engine);
      }
    }
    return F.NIL;
  }

  /**
   * A sum which is a rational function of its symbolic upper bound <code>n</code> as one fraction:
   * <code>1-1/(1+n)</code> is <code>n/(1+n)</code>.
   *
   * @return <code>sum</code> unchanged if it isn't a sum of terms rational in <code>n</code> with
   *         <code>n</code> in a denominator
   */
  private static IExpr rationalInBound(IExpr sum, IExpr n, EvalEngine engine) {
    if (!sum.isPlus() || !n.isSymbol() || !isRationalFunction(sum, (ISymbol) n, engine)) {
      return sum;
    }
    IExpr fraction = TimeLimits.callOrNil(engine, () -> {
      IExpr together = AlgebraUtil.togetherExpr(sum, engine);
      if (together.isPresent()) {
        IExpr denominator = engine.evaluate(F.Denominator(together));
        if (!denominator.isFree(n, true)) {
          return engine
              .evaluate(F.Divide(F.Expand(F.Numerator(together)), F.Factor(denominator)));
        }
      }
      return F.NIL;
    }, org.matheclipse.core.basic.MachineProfile.millis(SIMPLIFY_TAIL_MILLIS));
    return fraction.isPresent() ? fraction : sum;
  }

  /** The largest power <code>m</code> of {@link #binomialMomentSum}. */
  private static final int MAX_BINOMIAL_MOMENT = 16;

  /**
   * <code>Sum(c*k^m*x^k*Binomial(n,k), {k, 0, n})</code> with <code>c</code>, <code>x</code> free
   * of <code>k</code> and an integer <code>m &gt; 0</code>, from the falling factorial moments
   * <code>Sum(FactorialPower(k,j)*x^k*Binomial(n,k), {k,0,n}) =
   * FactorialPower(n,j)*x^j*(1+x)^(n-j)</code> and
   * <code>k^m = Sum(StirlingS2(m,j)*FactorialPower(k,j), {j,1,m})</code>. For <code>x == -1</code>
   * only the term <code>j == n</code> is left: <code>c*(-1)^n*n!*StirlingS2(m,n)</code>, which is
   * not zero for <code>n &lt;= m</code>.
   *
   * @return {@link F#NIL} if the sum isn't of this kind
   */
  /**
   * <code>Sum(p(k)*f(k), {k, a, n})</code> for a polynomial <code>p</code> and a function
   * <code>f</code> whose difference <code>f(k+1)-f(k)</code> is a rational function, by summation by
   * parts:
   *
   * <pre>
   * Sum(p(k)*f(k), {k, a, n}) = P(n)*f(n+1) - Sum(P(k)*(f(k+1)-f(k)), {k, a, n})
   * </pre>
   *
   * with <code>P(x) = Sum(p(j), {j, a, x})</code>. The functions are <code>PolyGamma(m, k+c)</code>,
   * with the difference <code>(-1)^m*m!/(k+c)^(m+1)</code>, and <code>HarmonicNumber(k+c, r)</code>,
   * with the difference <code>1/(k+c+1)^r</code>, for an integer <code>c</code>. The sum on the
   * right is a sum of a rational function.
   *
   * <p>
   * The closed form is calculated with exact coefficients, also in the numeric mode of
   * <code>N(expr, precision)</code>.
   *
   * @param indefinite whether <code>to</code> is <code>k-1</code> of the antidifference: the
   *        harmonic numbers of the result are written with the argument <code>k</code> then
   * @return {@link F#NIL} if the summand isn't of this kind or a sum doesn't close
   */
  private static @AllowNIL IExpr summationByParts(IExpr term, ISymbol k, IExpr from, IExpr to,
      boolean indefinite, EvalEngine engine) {
    if (!from.isInteger() || !term.isAST() || to.isDirectedInfinity()) {
      return F.NIL;
    }
    final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    int position = -1;
    IExpr difference = F.NIL;
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      IExpr d = byPartsDifference(factor, k, (IInteger) from, engine);
      if (d.isPresent()) {
        if (position > 0) {
          // more than one factor of this kind
          return F.NIL;
        }
        position = i;
        difference = d;
      }
    }
    if (position < 0) {
      return F.NIL;
    }
    final IExpr f = factors.get(position);
    final IExpr p = factors.isAST1() ? F.C1 : factors.removeAtCopy(position).oneIdentity1();
    if (!p.isPolynomial(F.list(k))) {
      return F.NIL;
    }
    final ISymbol x = F.Dummy("x");
    final IExpr partialSum = engine.evaluateNonNumeric(F.Sum(p, F.list(k, from, x)));
    if (!partialSum.isFreeAST(S.Sum) || !partialSum.isPolynomial(F.list(x))) {
      return F.NIL;
    }
    final IExpr rationalTerm =
        engine.evaluateNonNumeric(F.Apart(F.Times(F.subst(partialSum, x, k), difference), k));
    final IExpr rest = engine.evaluateNonNumeric(F.Sum(rationalTerm, F.list(k, from, x)));
    if (!rest.isFreeAST(S.Sum)) {
      return F.NIL;
    }
    final IExpr coefficient = engine.evaluateNonNumeric(F.Factor(F.subst(partialSum, x, to)));
    // the argument of the harmonic numbers in the result: n, or k for the antidifference
    final IExpr upper = engine.evaluateNonNumeric(indefinite ? F.Plus(to, F.C1) : to);
    final IExpr fNext = engine.evaluateNonNumeric(F.subst(f, k, F.Plus(to, F.C1)));
    final IExpr fAt;
    if (f.isAST(S.HarmonicNumber)) {
      // HarmonicNumber(n+c+1, r) == HarmonicNumber(n+c, r) + 1/(n+c+1)^r: the result is written
      // with HarmonicNumber(n+c, r) like the summand
      fAt = engine.evaluateNonNumeric(F.subst(f, k, upper));
    } else {
      fAt = fNext;
    }
    final IExpr fArgument = f.isAST(S.HarmonicNumber) ? fAt.first() : upper;
    IExpr arithmetic = F.Plus(F.Negate(F.subst(rest, x, to)),
        F.Times(coefficient, F.Subtract(fNext, fAt)));
    arithmetic = harmonicNumbersAt(arithmetic, F.list(fArgument, upper), engine);
    // a multiple c*(HarmonicNumber(n) + 1/(n+1)) gives its rational part to the fraction below
    arithmetic = engine.evaluateNonNumeric(F.Expand(arithmetic));
    // the rational part of the rest as one factored fraction
    final IAST terms = arithmetic.isPlus() ? (IAST) arithmetic : F.Plus(arithmetic);
    final IASTAppendable rational = F.PlusAlloc(terms.size());
    final IASTAppendable others = F.PlusAlloc(terms.size());
    for (IExpr summand : terms) {
      if (summand.isFree(h -> h.isAST() && !h.isPlus() && !h.isTimes() && !h.isPower(), true)) {
        rational.append(summand);
      } else {
        others.append(summand);
      }
    }
    others.append(engine.evaluateNonNumeric(F.Factor(F.Together(rational.oneIdentity0()))));
    return engine.evaluateNonNumeric(F.Plus(F.Times(coefficient, fAt), others.oneIdentity0()));
  }

  /** The largest shift <code>d</code> which {@link #harmonicNumbersAt} writes out as a sum. */
  private static final int MAX_HARMONIC_SHIFT = 8;

  /**
   * Write each <code>HarmonicNumber(u, r)</code> of <code>expr</code> whose argument differs from
   * one of the <code>arguments</code> <code>t</code> by an integer <code>d</code> as
   * <code>HarmonicNumber(t, r)</code> and the <code>d</code> terms between them:
   * <code>HarmonicNumber(t+2) == HarmonicNumber(t)+1/(t+1)+1/(t+2)</code>.
   */
  private static IExpr harmonicNumbersAt(IExpr expr, IAST arguments, EvalEngine engine) {
    final IExpr result = expr.replaceAll(h -> {
      if (!h.isAST(S.HarmonicNumber) || h.argSize() > 2) {
        return F.NIL;
      }
      final IExpr r = h.argSize() == 2 ? h.second() : F.C1;
      if (arguments.contains(h.first())) {
        return F.NIL;
      }
      for (IExpr t : arguments) {
        final int d = engine.evaluateNonNumeric(F.Subtract(h.first(), t)).toIntDefault();
        if (d == Integer.MIN_VALUE || Math.abs(d) > MAX_HARMONIC_SHIFT) {
          continue;
        }
        final IASTAppendable sum = F.PlusAlloc(Math.abs(d) + 1);
        sum.append(F.HarmonicNumber(t, r));
        if (d > 0) {
          for (int i = 1; i <= d; i++) {
            sum.append(F.Power(F.Plus(t, F.ZZ(i)), F.Negate(r)));
          }
        } else {
          for (int i = 0; i < -d; i++) {
            sum.append(F.Negate(F.Power(F.Plus(t, F.ZZ(-i)), F.Negate(r))));
          }
        }
        return sum;
      }
      return F.NIL;
    });
    return result.orElse(expr);
  }

  /**
   * The difference <code>f(k+1)-f(k)</code> of a factor <code>f(k)</code> of
   * {@link #summationByParts(IExpr, ISymbol, IExpr, IExpr, boolean, EvalEngine)}, if <code>f</code>
   * has no pole in the range which starts at <code>from</code>.
   */
  private static @AllowNIL IExpr byPartsDifference(IExpr f, ISymbol k, IInteger from,
      EvalEngine engine) {
    final IExpr argument;
    if (f.isAST(S.PolyGamma, 3)) {
      argument = f.second();
    } else if (f.isAST(S.HarmonicNumber, 2) || f.isAST(S.HarmonicNumber, 3)) {
      argument = f.first();
    } else {
      return F.NIL;
    }
    // the argument k+c with an integer c
    final IExpr shift = engine.evaluateNonNumeric(F.Subtract(argument, k));
    if (!shift.isInteger() || !argument.has(k)) {
      return F.NIL;
    }
    final IInteger start = from.add((IInteger) shift);
    if (f.isAST(S.PolyGamma, 3) && f.first().isInteger() && !((IInteger) f.first()).isNegative()
        && start.isPositive()) {
      // (-1)^m*m!/(k+c)^(m+1)
      IInteger m = (IInteger) f.first();
      return F.Times(F.Power(F.CN1, m), F.Factorial(m), F.Power(argument, F.Negate(m.inc())));
    }
    if (f.isAST(S.HarmonicNumber, 2) && !start.isNegative()) {
      return F.Power(F.Plus(argument, F.C1), F.CN1);
    }
    if (f.isAST(S.HarmonicNumber, 3) && f.second().isInteger()
        && ((IInteger) f.second()).isPositive() && !start.isNegative()) {
      return F.Power(F.Plus(argument, F.C1), F.Negate(f.second()));
    }
    return F.NIL;
  }

  private static IExpr binomialMomentSum(IExpr term, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!(from.isZero() || from.isOne()) || to.isNumber() || !to.isFree(k, true)) {
      return F.NIL;
    }
    IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    int m = 0;
    boolean binomial = false;
    IASTAppendable constant = F.TimesAlloc(factors.size());
    IASTAppendable base = F.TimesAlloc(factors.size());
    for (IExpr f : factors) {
      if (!binomial && f.isAST(S.Binomial, 3) && f.first().equals(to) && f.second().equals(k)) {
        binomial = true;
      } else if (f.equals(k)) {
        m++;
      } else if (f.isPower() && f.base().equals(k) && f.exponent().isInteger()
          && f.exponent().isPositive()) {
        m += f.exponent().toIntDefault(MAX_BINOMIAL_MOMENT + 1);
      } else if (f.isPower() && f.exponent().equals(k) && f.base().isFree(k, true)) {
        base.append(f.base());
      } else if (f.isFree(k, true)) {
        constant.append(f);
      } else {
        return F.NIL;
      }
    }
    if (!binomial || m == 0 || m > MAX_BINOMIAL_MOMENT) {
      return F.NIL;
    }
    IExpr x = engine.evaluate(base.oneIdentity1());
    IExpr c = constant.oneIdentity1();
    if (x.isMinusOne()) {
      return engine.evaluate(F.Times(c, F.Power(F.CN1, to), F.Factorial(to),
          F.StirlingS2(F.ZZ(m), to)));
    }
    IASTAppendable moments = F.PlusAlloc(m);
    for (int j = 1; j <= m; j++) {
      IASTAppendable fallingFactorial = F.TimesAlloc(j);
      for (int i = 0; i < j; i++) {
        fallingFactorial.append(F.Subtract(to, F.ZZ(i)));
      }
      moments.append(F.Times(F.StirlingS2(F.ZZ(m), F.ZZ(j)), fallingFactorial,
          F.Power(x, F.ZZ(j)), F.Power(F.Plus(F.C1, x), F.Subtract(to, F.ZZ(j)))));
    }
    final IExpr result = engine.evaluate(F.Times(c, moments));
    IExpr simplified = TimeLimits.callOrNil(engine,
        () -> engine.evaluate(F.FullSimplify(result)),
        org.matheclipse.core.basic.MachineProfile.millis(SIMPLIFY_TAIL_MILLIS));
    return simplified.isPresent() && simplified.leafCount() < result.leafCount() ? simplified
        : result;
  }

  /**
   * <code>Sum(term, {k, from, k0})</code> for a summand which is a hypergeometric term in
   * <code>k</code> and vanishes past <code>k0 = c*n+d</code>, below the upper bound
   * <code>to = a*n+b</code> for all <code>n &gt;= 0</code>, like <code>Binomial(n,k)^2</code> past
   * <code>k == n</code>. The numerator of the ratio <code>term(k+1)/term(k)</code> vanishes at
   * <code>k0</code>, the term at <code>k0</code> is finite, and the denominator of the ratio has no
   * root between <code>k0</code> and <code>to</code> which would make a later term nonzero again.
   *
   * @return {@link F#NIL} if the summand doesn't end before the upper bound in this way
   */
  private static @AllowNIL IExpr naturalEndSum(IExpr term, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!from.isInteger() || to.isNumber() || !to.isFree(k, true)) {
      return F.NIL;
    }
    IAST symbols = new VariablesSet(to).getVarList();
    if (symbols.argSize() != 1 || !symbols.arg1().isSymbol()) {
      return F.NIL;
    }
    ISymbol n = (ISymbol) symbols.arg1();
    IExpr[] upper = to.linear(n);
    if (upper == null || !upper[0].isInteger() || !upper[1].isInteger()
        || !upper[1].isPositive() || !term.isFree(x -> x.isAST(S.Piecewise), true)) {
      return F.NIL;
    }
    IExpr[] ratio = hypergeometricRatio(term, k, engine);
    if (ratio == null) {
      return F.NIL;
    }
    List<IExpr> zeros = linearFactorRoots(ratio[0], k, engine);
    List<IExpr> poles = zeros == null ? null : linearFactorRoots(ratio[1], k, engine);
    if (poles == null) {
      return F.NIL;
    }
    int fromValue = from.toIntDefault();
    if (fromValue == Integer.MIN_VALUE) {
      return F.NIL;
    }
    IExpr best = null;
    for (IExpr alpha : zeros) {
      // the factor k+alpha vanishes at k0 = -alpha
      IExpr k0 = engine.evaluate(F.Negate(alpha));
      IExpr[] end = k0.linear(n);
      if (end == null || !end[0].isInteger() || !end[1].isInteger() || end[1].isNegative()) {
        continue;
      }
      // fromValue <= k0 <= to for all n >= 0, and k0 < to for some n
      IExpr slack = engine.evaluate(F.Subtract(to, k0));
      IExpr[] gap = slack.linear(n);
      if (gap == null || !gap[0].isInteger() || !gap[1].isInteger() || gap[0].isNegative()
          || gap[1].isNegative() || slack.isZero()
          || ((IInteger) end[0]).toIntDefault() < fromValue) {
        continue;
      }
      // the smallest end for all n >= 0
      IExpr[] difference = best == null ? null : engine.evaluate(F.Subtract(k0, best)).linear(n);
      if (best == null || (difference != null && !difference[0].isPositive()
          && !difference[1].isPositive())) {
        best = k0;
      }
    }
    if (best == null) {
      return F.NIL;
    }
    // the term at k0 is finite
    IExpr last = engine.evalQuiet(F.xreplace(term, k, best));
    if (!last.isFree(x -> x.isIndeterminate() || x.isComplexInfinity() || x.isDirectedInfinity(),
        true)) {
      return F.NIL;
    }
    // no integer pole r(n) of the ratio with k0 <= r < to: the term at r+1 would be nonzero again
    for (IExpr beta : poles) {
      IExpr r = engine.evaluate(F.Negate(beta));
      if (r.isFree(n, true) && !r.isInteger()) {
        continue;
      }
      IExpr[] pole = r.linear(n);
      if (pole == null || !pole[0].isRational() || !pole[1].isRational()) {
        return F.NIL;
      }
      // the set of n with k0 <= r < to is an interval: its ends are 0, a crossing or infinity
      java.util.TreeSet<Integer> values = new java.util.TreeSet<>();
      for (int m = 0; m <= MAX_NATURAL_END_CHECKS; m++) {
        values.add(m);
      }
      values.add(LARGE_NATURAL_END_CHECK);
      for (IExpr bound : new IExpr[] {best, to}) {
        // r(n) == bound(n) at n == (bound_0-r_0)/(r_1-bound_1)
        IExpr[] other = bound.linear(n);
        IExpr slope = engine.evaluate(F.Subtract(pole[1], other[1]));
        IExpr at = slope.isZero() ? F.NIL
            : engine.evaluate(F.Divide(F.Subtract(other[0], pole[0]), slope));
        if (at.isRational()) {
          int c = engine.evaluate(F.Floor(at)).toIntDefault();
          for (int m = c - 1; m <= c + 2 && c != Integer.MIN_VALUE; m++) {
            if (m >= 0 && m <= LARGE_NATURAL_END_CHECK) {
              values.add(m);
            }
          }
        }
      }
      // a pole with fractional coefficients is an integer only on a residue class of n which the
      // samples may miss: any n in the interval refuses it
      boolean integral = pole[0].isInteger() && pole[1].isInteger();
      for (int m : values) {
        IInteger value = F.ZZ(m);
        IExpr rm = engine.evaluate(F.subst(r, n, value));
        if ((rm.isInteger() || (!integral && rm.isRational()))
            && engine.evalTrue(F.LessEqual(F.subst(best, n, value), rm))
            && engine.evalTrue(F.Less(rm, F.subst(to, n, value)))) {
          return F.NIL;
        }
      }
    }
    IExpr result = engine.evaluate(F.Sum(term, F.List(k, from, best)));
    // an unevaluated sum keeps its own bound
    return result.isAST(S.Sum) ? F.NIL : result;
  }

  /** The values of the bound symbol at which a pole is compared with the range past the end. */
  private static final int MAX_NATURAL_END_CHECKS = 64;

  /** A large value of the bound symbol at which a pole is compared with the range past the end. */
  private static final int LARGE_NATURAL_END_CHECK = 1_000_000;

  /**
   * Whether <code>closedForm</code>, the sum of <code>term</code> from <code>from</code> to
   * <code>to</code>, agrees with the sums written out for the first values of <code>to</code>. A
   * closed form found for a generic upper bound can fail for small ones when the summand depends on
   * the bound too: <code>Sum((-1)^k*k^2*Binomial(n,k), {k,0,n})</code> vanishes only from
   * <code>n == 3</code> on. The bound is <code>c*s+d</code> with integers <code>c &gt; 0</code>,
   * <code>d</code> and one symbol <code>s</code>, which runs through the first values with
   * <code>to &gt;= from</code>.
   *
   * @return <code>false</code> also if the bound isn't of this kind
   */
  static boolean agreesOnSmallBounds(IExpr closedForm, IExpr term, ISymbol var,
      IExpr from, IExpr to, EvalEngine engine) {
    return agreesOnSmallBounds(closedForm, term, var, from, to, false, engine);
  }

  /**
   * {@link #agreesOnSmallBounds(IExpr, IExpr, ISymbol, IExpr, IExpr, EvalEngine)}, from the bound
   * symbol 0 on if <code>nonnegative</code>: a closed form found by a recurrence holds for the
   * nonnegative values of the symbol.
   */
  static boolean agreesOnSmallBounds(IExpr closedForm, IExpr term, ISymbol var,
      IExpr from, IExpr to, boolean nonnegative, EvalEngine engine) {
    if (!from.isInteger()) {
      return false;
    }
    IAST symbols = new VariablesSet(to).getVarList();
    if (symbols.argSize() != 1 || !symbols.arg1().isSymbol()) {
      return false;
    }
    ISymbol s = (ISymbol) symbols.arg1();
    IExpr[] linear = to.linear(s);
    if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
        || !linear[1].isPositive()) {
      return false;
    }
    // the smallest s with to >= from
    IExpr first = engine.evaluate(F.Ceiling(F.Divide(F.Subtract(from, linear[0]), linear[1])));
    if (!first.isInteger()) {
      return false;
    }
    if (nonnegative && first.isNegative()) {
      first = F.C0;
    }
    for (int i = 0; i < 4; i++) {
      IInteger value = ((IInteger) first).add(F.ZZ(i));
      IExpr bound = engine.evaluate(F.subst(to, s, value));
      IExpr expected =
          engine.evalQuiet(F.Sum(F.subst(term, s, value), F.List(var, from, bound)));
      if (!expected.isFree(Sum::isUndecided, true)) {
        return false;
      }
      IExpr actual = valueAt(closedForm, s, value, engine);
      if (actual.isNIL()) {
        return false;
      }
      IExpr difference = F.Subtract(actual, expected);
      if (!engine.evalQuiet(F.PossibleZeroQ(difference)).isTrue()
          && !numericallyZero(difference, F.List(actual, expected), var, engine)) {
        return false;
      }
      if (nonZeroAtSmallParameters(difference, F.List(actual, expected), engine)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Whether <code>residual</code> is a nonzero number for small integer values of its free
   * symbols, tried with three sets of values. Parameter values above the bound can make both sides of a comparison vanish, like
   * <code>Binomial(n-2*k, m)</code> for <code>m &gt; n</code>; values which don't evaluate to a
   * number are no evidence either way.
   *
   * @param scaleParts the terms whose difference is <code>residual</code>
   */
  private static boolean nonZeroAtSmallParameters(IExpr residual, IAST scaleParts,
      EvalEngine engine) {
    IAST variables = new VariablesSet(residual).getVarList();
    if (variables.isEmpty()) {
      return false;
    }
    int[] parameterValues = {3, 2, 4, 5, 6, 7, 8, 9, 10, 11};
    if (variables.argSize() > parameterValues.length) {
      return false;
    }
    for (int shift = 0; shift < 3; shift++) {
      IASTAppendable rules = F.ListAlloc(variables.size());
      int p = 0;
      for (IExpr v : variables) {
        rules.append(F.Rule(v, F.ZZ(parameterValues[p++] + shift)));
      }
      if (isNonZeroNumber(residual, scaleParts, rules, engine)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether <code>residual</code> with the values <code>rules</code> is an exact nonzero number or a
   * numeric value which isn't small compared to the <code>scaleParts</code>.
   */
  private static boolean isNonZeroNumber(IExpr residual, IAST scaleParts, IAST rules,
      EvalEngine engine) {
    IExpr value = engine.evalQuiet(F.ReplaceAll(residual, rules));
    if (value.isNumber() && value.isExactNumber()) {
      return !value.isZero();
    }
    double residualValue = numericAbs(value, engine);
    if (Double.isNaN(residualValue)) {
      return false;
    }
    double scale = 1.0;
    for (IExpr part : scaleParts) {
      double partValue = numericAbs(engine.evalQuiet(F.ReplaceAll(part, rules)), engine);
      if (Double.isNaN(partValue)) {
        return false;
      }
      scale = Math.max(scale, partValue);
    }
    return residualValue > 1.0e-8 * scale;
  }

  /**
   * The value of <code>closedForm</code> at <code>s == value</code>, or its limit there for a
   * removable singularity like <code>(n^2-1)/(n-1)</code> at <code>n == 1</code>.
   *
   * @return {@link F#NIL} if neither is a value
   */
  private static IExpr valueAt(IExpr closedForm, ISymbol s, IInteger value, EvalEngine engine) {
    IExpr actual = engine.evalQuiet(F.subst(closedForm, s, value));
    if (actual.isFree(Sum::isUndecided, true)) {
      return actual;
    }
    IExpr limit = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Limit(closedForm, F.Rule(s, value))),
        org.matheclipse.core.basic.MachineProfile.millis(SIMPLIFY_TAIL_MILLIS));
    return limit.isPresent() && limit.isFree(Sum::isUndecided, true) && limit.isFreeAST(S.Limit)
        ? limit
        : F.NIL;
  }

  /** Whether the symbols of the upper bound <code>to</code> occur in <code>term</code>. */
  private static boolean dependsOnBound(IExpr term, IExpr to) {
    return new VariablesSet(to).getVarList().exists(v -> !term.isFree(v, true));
  }

  /**
   * Whether <code>x</code> isn't a settled value: <code>Indeterminate</code>, an infinity, or a sum
   * which stayed unevaluated.
   */
  private static boolean isUndecided(IExpr x) {
    return x.isIndeterminate() || x.isDirectedInfinity() || x.isAST(S.Sum);
  }

  /** Integer ranges up to this many terms are written out term by term. */
  private static final int ENUMERATION_LIMIT = 1_000_000;

  /** The number of terms from which a rational summand is summed in closed form. */
  private static final int LONG_RANGE = 10_000;

  /**
   * Whether the first terms and the last one are the values of the summand for a symbolic index. A
   * function of the user may have another value there: <code>f(k_):=If(OddQ(k),1,0)</code> is
   * <code>0</code> for a symbol.
   */
  private static boolean hasTermsOfSymbolicValue(IExpr summand, ISymbol k, IInteger from,
      IInteger to, IInteger step, EvalEngine engine) {
    if (summand.isFree(Sum::isUserFunctionCall, false)) {
      return true;
    }
    final IExpr symbolic = engine.evalBlock(() -> engine.evaluate(summand), F.List(k));
    for (int i = 0; i <= CHECKED_TERMS; i++) {
      final IExpr value = i == CHECKED_TERMS ? to : from.add(step.multiply(F.ZZ(i)));
      if (i == CHECKED_TERMS && !to.subtract(from).mod(step).isZero()) {
        break;
      }
      final IExpr difference =
          F.Subtract(F.subst(summand, k, value), F.subst(symbolic, k, value));
      if (!engine.evaluate(F.Together(difference)).isZero()) {
        return false;
      }
    }
    return true;
  }

  /** The number of first terms which {@link #hasTermsOfSymbolicValue} compares. */
  private static final int CHECKED_TERMS = 6;

  /**
   * Whether an iterator with evaluated bounds has at least {@link #LONG_RANGE} integer values.
   */
  private static boolean isLongRange(IAST iterator) {
    if (iterator.argSize() < 3 || iterator.argSize() > 4 || !iterator.forAll(IExpr::isInteger, 2)
        || iterator.argSize() == 4 && !iterator.arg4().isPositive()) {
      return false;
    }
    final IInteger step = iterator.argSize() == 4 ? (IInteger) iterator.arg4() : F.C1;
    return !((IInteger) iterator.arg3()).subtract((IInteger) iterator.arg2()).div(step)
        .isLT(F.ZZ(LONG_RANGE));
  }

  /** The time budget of the closed form of a sum over a long range. */
  private static final long LONG_RANGE_MILLIS = 10_000L;

  /**
   * <code>Sum(f, {k, a, b})</code> and <code>Sum(f, {k, a, b, d})</code> with integers
   * <code>a</code>, <code>b</code>, <code>d</code> over at least {@link #LONG_RANGE} terms of an
   * exact rational function <code>f</code> of <code>k</code>: the sum with a symbolic upper bound
   * at <code>b</code>, or the partial fractions of <code>f</code> summed with
   * <code>PolyGamma</code>, see {@link #partialFractionRangeSum}.
   *
   * @return {@link F#NIL} if the sum isn't of this kind or has no closed form in time
   */
  private static @AllowNIL IExpr longRationalRangeSum(IExpr summand, IAST iterator,
      EvalEngine engine) {
    if (iterator.argSize() < 3 || iterator.argSize() > 4 || !iterator.arg1().isSymbol()) {
      return F.NIL;
    }
    final ISymbol k = (ISymbol) iterator.arg1();
    IExpr from = engine.evaluate(iterator.arg2());
    IExpr to = engine.evaluate(iterator.arg3());
    IExpr step = iterator.argSize() == 4 ? engine.evaluate(iterator.arg4()) : F.C1;
    if (!isLongRange(F.List(k, from, to, step)) || summand.isFree(k)
        || !summand.isFree(x -> x.isInexactNumber(), false)
        || !isRationalFunction(summand, k, engine)
        || !hasTermsOfSymbolicValue(summand, k, (IInteger) from, (IInteger) to, (IInteger) step,
            engine)) {
      return F.NIL;
    }
    IInteger count = ((IInteger) to).subtract((IInteger) from).div((IInteger) step);
    if (!step.isOne()) {
      // k == a + d*j for j == 0, ..., (b-a)/d
      ISymbol j = F.Dummy("j");
      IExpr reindexed = engine.evaluate(F.Together(F.subst(summand, k,
          F.Plus(from, F.Times(step, j)))));
      return longRationalRangeSum(reindexed, F.List(j, F.C0, count), engine);
    }
    final IExpr upper = to;
    // the closed form with a symbolic upper bound first: it is telescoping where it can be,
    // 1/(k*(k+1)) sums to 1-1/(n+1); a short budget, since it gives up slowly on a cubic. The
    // value at the bound may be an exact fraction beyond the size limit of the numbers: the
    // partial fractions follow then
    IExpr closed = TimeLimits.callOrNil(engine, () -> {
      ISymbol n = F.Dummy("n");
      IExpr symbolic = engine.evalQuiet(F.Sum(summand, F.List(k, from, n)));
      if (symbolic.isPresent() && symbolic.isFreeAST(S.Sum) && symbolic.isFreeAST(S.DifferenceRoot)
          && symbolic.isFree(k)) {
        return engine.evaluate(F.subst(symbolic, n, upper));
      }
      return F.NIL;
    }, org.matheclipse.core.basic.MachineProfile.millis(SYMBOLIC_BOUND_MILLIS));
    if (closed.isPresent()) {
      return closed;
    }
    return TimeLimits.callOrNil(engine,
        () -> partialFractionRangeSum(summand, k, (IInteger) from, (IInteger) upper, engine),
        org.matheclipse.core.basic.MachineProfile.millis(LONG_RANGE_MILLIS));
  }

  /** The time budget of the sum with a symbolic upper bound in {@link #longRationalRangeSum}. */
  private static final long SYMBOLIC_BOUND_MILLIS = 2_000L;

  /** The time budget of Gosper's algorithm. */
  private static final long GOSPER_MILLIS = 5_000L;

  /**
   * <code>PolyGamma(0, p/q)</code> for <code>q = 2, 3, 4, 6</code> written with logarithms and
   * <code>Pi</code> (Gauss), if this leaves no <code>PolyGamma(0, ...)</code> of a fraction:
   * <code>EulerGamma+PolyGamma(0,3/2)</code> is <code>2-2*Log(2)</code>.
   */
  private static IExpr digammaAtElementaryFractions(IExpr value, EvalEngine engine) {
    java.util.function.Predicate<IExpr> digamma =
        x -> x.isAST(S.PolyGamma, 3) && x.first().isZero() && x.second().isFraction();
    if (!value.has(digamma, true)) {
      return value;
    }
    IExpr expanded = engine.evaluate(F.subst(value, x -> {
      if (!digamma.test(x)) {
        return F.NIL;
      }
      int q = ((org.matheclipse.core.interfaces.IFraction) x.second()).denominator()
          .toIntDefault();
      return q == 2 || q == 3 || q == 4 || q == 6 ? engine.evaluate(F.FunctionExpand(x)) : F.NIL;
    }));
    if (expanded.has(digamma, true)) {
      return value;
    }
    expanded = engine.evaluate(F.Expand(expanded));
    if (expanded.isPlus() && ((IAST) expanded).count(x -> x.has(S.Log, true)) > 2) {
      // Log(2)+Log(12)+Log(Sqrt(3)/2): the logarithms of positive numbers over the primes. Only
      // these: Log(b^2) of a parameter of the summand is not 2*Log(b)
      expanded = engine.evaluate(F.Expand(F.subst(expanded,
          x -> x.isLog() && x.first().isNumericFunction(true) && x.first().isPositiveResult()
              ? engine.evaluate(F.PowerExpand(x))
              : F.NIL)));
    }
    return expanded;
  }

  /**
   * The sum of the rational function <code>f</code> of <code>k</code> from <code>a</code> to
   * <code>b</code> by its partial fractions: a polynomial part is summed in closed form; a term
   * <code>p(k)/q(k)</code> with an irreducible <code>q</code> is
   * <code>RootSum(q, p(r)/q'(r)*(PolyGamma(0, b+1-r) - PolyGamma(0, a-r)))</code>; a term
   * <code>c/(k-r)^m</code> is
   * <code>c*(-1)^m/(m-1)!*(PolyGamma(m-1, a-r) - PolyGamma(m-1, b+1-r))</code>.
   *
   * The upper bound <code>b</code> is an integer, a symbol or <code>Infinity</code>; for
   * <code>Infinity</code> the terms of <code>b+1</code> vanish (the first order ones together, as
   * the degree of the denominator exceeds the one of the numerator by 2 at least), and an
   * irreducible quadratic factor is summed in closed form, see {@link #quadraticTail}.
   *
   * @return {@link F#NIL} if a pole lies on the range, or a power of a nonlinear factor occurs
   */
  private static IExpr partialFractionRangeSum(IExpr f, ISymbol k, IInteger a, IExpr b,
      EvalEngine engine) {
    final boolean infinite = b.isInfinity();
    if (infinite) {
      IExpr together = engine.evaluate(F.Together(f));
      IExpr numeratorDegree = engine.evaluate(F.Exponent(F.Numerator(together), k));
      IExpr denominatorDegree = engine.evaluate(F.Exponent(F.Denominator(together), k));
      if (!numeratorDegree.isInteger() || !denominatorDegree.isInteger()
          || ((IInteger) denominatorDegree).isLT(((IInteger) numeratorDegree).add(F.C2))) {
        // the sum diverges
        return F.NIL;
      }
    }
    IExpr apart = engine.evaluate(F.Apart(f, k));
    IAST terms = apart.isPlus() ? (IAST) apart : F.List(apart);
    IASTAppendable result = F.PlusAlloc(terms.argSize());
    IASTAppendable polynomial = F.PlusAlloc(terms.argSize());
    final IExpr upper = infinite ? F.CInfinity : engine.evaluate(F.Plus(b, F.C1));
    for (IExpr term : terms) {
      engine.checkTimeLimit();
      if (term.isPolynomial(F.list(k))) {
        polynomial.append(term);
        continue;
      }
      IExpr numerator = engine.evaluate(F.Numerator(term));
      IExpr denominator = engine.evaluate(F.Denominator(term));
      IExpr base = denominator;
      int m = 1;
      IExpr constant = F.C1;
      // c*q^m: the constant factor and the power
      if (denominator.isTimes()) {
        IASTAppendable rest = F.TimesAlloc(denominator.argSize());
        for (IExpr factor : (IAST) denominator) {
          if (factor.isFree(k)) {
            constant = F.Times(constant, factor);
          } else {
            rest.append(factor);
          }
        }
        if (rest.argSize() != 1) {
          return F.NIL;
        }
        base = rest.arg1();
      }
      if (base.isPower() && base.exponent().isInteger() && base.exponent().toIntDefault() > 1) {
        m = base.exponent().toIntDefault();
        base = base.base();
      }
      numerator = engine.evaluate(F.Divide(numerator, constant));
      IExpr degree = engine.evaluate(F.Exponent(base, k));
      if (!degree.isInteger() || !((IInteger) degree).isPositive()) {
        return F.NIL;
      }
      if (degree.isOne()) {
        // base == c1*k + c0, the pole r == -c0/c1
        IExpr c1 = engine.evaluate(F.Coefficient(base, k, F.C1));
        IExpr r = engine.evaluate(F.Negate(F.Divide(F.subst(base, k, F.C0), c1)));
        if (r.isInteger() && !((IInteger) r).isLT(a)
            && (!b.isInteger() || !((IInteger) b).isLT((IInteger) r))) {
          // a pole on the range, or one a symbolic bound may reach
          return F.NIL;
        }
        IExpr c = engine.evaluate(F.Divide(numerator, F.Power(c1, F.ZZ(m))));
        if (!c.isFree(k)) {
          return F.NIL;
        }
        if (infinite) {
          result.append(F.Times(c, F.Power(F.CN1, F.ZZ(m)),
              F.Power(F.Factorial(F.ZZ(m - 1)), F.CN1), F.PolyGamma(F.ZZ(m - 1), F.Subtract(a, r))));
          continue;
        }
        if (r.isInteger() && b.isInteger() && ((IInteger) b).isLT((IInteger) r)) {
          // a pole above the range: a - r and b + 1 - r are poles of PolyGamma; with j == r - k
          // the sum is (-1)^m*Sum(1/j^m, {j, r-b, r-a})
          result.append(F.Times(c, F.Power(F.Factorial(F.ZZ(m - 1)), F.CN1),
              F.Subtract(F.PolyGamma(F.ZZ(m - 1), F.Subtract(r, b)),
                  F.PolyGamma(F.ZZ(m - 1), F.Plus(F.Subtract(r, a), F.C1)))));
          continue;
        }
        result.append(F.Times(c, F.Power(F.CN1, F.ZZ(m)), F.Power(F.Factorial(F.ZZ(m - 1)), F.CN1),
            F.Subtract(F.PolyGamma(F.ZZ(m - 1), F.Subtract(a, r)),
                F.PolyGamma(F.ZZ(m - 1), F.Subtract(upper, r)))));
        continue;
      }
      if (m != 1) {
        IExpr repeated = infinite && degree.equals(F.C2)
            ? repeatedQuadraticTail(numerator, base, m, k, a, engine)
            : F.NIL;
        if (repeated.isNIL()) {
          return F.NIL;
        }
        result.append(repeated);
        continue;
      }
      if (infinite && degree.equals(F.C2)) {
        IExpr quadratic = quadraticTail(numerator, base, k, a, engine);
        if (quadratic.isPresent()) {
          result.append(quadratic);
          continue;
        }
      }
      // the residue p(r)/q'(r) at each root r of the irreducible q
      ISymbol r = F.Dummy("r");
      IExpr residue = engine.evaluate(F.Divide(F.subst(numerator, k, r), F.subst(F.D(base, k), k, r)));
      IExpr q = F.Function(F.subst(base, k, F.Slot1));
      IExpr digamma = infinite ? F.Negate(F.PolyGamma(F.C0, F.Subtract(a, r)))
          : F.Subtract(F.PolyGamma(F.C0, F.Subtract(upper, r)), F.PolyGamma(F.C0, F.Subtract(a, r)));
      IExpr g = F.Function(F.subst(F.Times(residue, digamma), r, F.Slot1));
      result.append(F.RootSum(q, g));
    }
    if (infinite) {
      if (polynomial.argSize() > 0) {
        return F.NIL;
      }
      IExpr value = engine.evaluate(result.oneIdentity0());
      // the reflection formulas leave complex rationals: (-I/2)*(-I+I*Pi*Coth(Pi))
      IExpr simplified = TimeLimits.callOrNil(engine, () -> engine.evaluate(F.Simplify(value)),
          org.matheclipse.core.basic.MachineProfile.millis(SIMPLIFY_TAIL_MILLIS));
      return simplified.isPresent() && simplified.leafCount() <= value.leafCount() ? simplified
          : value;
    }
    if (polynomial.argSize() > 0) {
      ISymbol n = F.Dummy("n");
      IExpr symbolic = engine.evalQuiet(F.Sum(polynomial.oneIdentity0(), F.List(k, a, n)));
      if (!symbolic.isFreeAST(S.Sum)) {
        return F.NIL;
      }
      result.append(F.subst(symbolic, n, b));
    }
    return engine.evaluate(result.oneIdentity0());
  }

  /** The time budget of the simplification of a sum to Infinity by residues. */
  private static final long SIMPLIFY_TAIL_MILLIS = 1_000L;

  /** The largest distance of the lower bound from 1 or 1/2 which {@link #quadraticTail} unrolls. */
  private static final int MAX_REFLECTION_SHIFT = 64;

  /**
   * <code>Sum((u*k+v)/q(k), {k, a, Infinity})</code> for an irreducible quadratic
   * <code>q == c2*((k-alpha)^2-beta)</code> with the roots <code>alpha+s, alpha-s</code>,
   * <code>s == Sqrt(beta)</code>, as a term of a sum whose first order parts cancel. With
   * <code>x == a-alpha</code> and <code>w == u*alpha+v</code> it is
   * <code>w/(2*c2*s)*D(x) - u/(2*c2)*(PolyGamma(0,x+s)+PolyGamma(0,x-s))</code>, where
   * <code>D(x) == PolyGamma(0,x+s)-PolyGamma(0,x-s)</code> follows from the reflection formulas
   * <code>D(1) == 1/s-Pi*Cot(Pi*s)</code> and <code>D(1/2) == Pi*Tan(Pi*s)</code> for an integer or
   * half-integer <code>x</code>: <code>Sum(1/(k^2+1), {k, 1, Infinity}) == (Pi*Coth(Pi)-1)/2</code>.
   *
   * @return {@link F#NIL} if <code>q</code> isn't quadratic or the numerator not linear
   */
  private static IExpr quadraticTail(IExpr numerator, IExpr q, ISymbol k, IInteger a,
      EvalEngine engine) {
    IExpr u = engine.evaluate(F.Coefficient(numerator, k, F.C1));
    IExpr v = engine.evaluate(F.subst(numerator, k, F.C0));
    IExpr[] shape = quadraticShape(q, k, a, engine);
    if (shape == null || !u.isFree(k, true) || !v.isFree(k, true)
        || !engine.evaluate(F.Exponent(numerator, k)).isInteger()
        || engine.evaluate(F.Exponent(numerator, k)).toIntDefault() > 1) {
      return F.NIL;
    }
    IExpr c2 = shape[0];
    IExpr alpha = shape[1];
    IExpr s = shape[2];
    IExpr x = shape[3];
    IExpr w = engine.evaluate(F.Plus(F.Times(u, alpha), v));
    IExpr result =
        F.Times(w, F.Power(F.Times(F.C2, c2, s), F.CN1), digammaDifference(x, s, engine));
    if (!u.isZero()) {
      // the first order parts of the quadratic factors cancel only over the same base point:
      // PolyGamma(0, 3/2+s) is PolyGamma(0, 1/2+s) + 1/(1/2+s)
      IExpr sum = F.Plus(shiftedDigamma(x, s, engine), shiftedDigamma(x, F.Negate(s), engine));
      result = F.Subtract(result, F.Times(u, F.Power(F.Times(F.C2, c2), F.CN1), sum));
    }
    return engine.evaluate(result);
  }

  /**
   * The quadratic <code>q == c2*((k-alpha)^2-s^2)</code> with rational coefficients, and
   * <code>x == a-alpha</code>.
   *
   * @return <code>{c2, alpha, s, x}</code> or <code>null</code> if a coefficient isn't rational
   */
  private static IExpr[] quadraticShape(IExpr q, ISymbol k, IInteger a, EvalEngine engine) {
    IExpr c2 = engine.evaluate(F.Coefficient(q, k, F.C2));
    IExpr c1 = engine.evaluate(F.Coefficient(q, k, F.C1));
    IExpr c0 = engine.evaluate(F.subst(q, k, F.C0));
    if (!c2.isRational() || !c1.isRational() || !c0.isRational()) {
      return null;
    }
    IExpr alpha = engine.evaluate(F.Divide(F.Negate(c1), F.Times(F.C2, c2)));
    IExpr beta = engine.evaluate(
        F.Divide(F.Subtract(F.Sqr(c1), F.Times(F.C4, c2, c0)), F.Times(F.C4, F.Sqr(c2))));
    return new IExpr[] {c2, alpha, engine.evaluate(F.Sqrt(beta)),
        engine.evaluate(F.Subtract(a, alpha))};
  }

  /**
   * <code>PolyGamma(0, x+s) - PolyGamma(0, x-s)</code>, by the reflection formulas where
   * {@link #reflectionDifference} applies.
   */
  private static IExpr digammaDifference(IExpr x, IExpr s, EvalEngine engine) {
    IExpr difference = reflectionDifference(x, s, engine);
    return difference.isPresent() ? difference
        : F.Subtract(F.PolyGamma(F.C0, F.Plus(x, s)), F.PolyGamma(F.C0, F.Subtract(x, s)));
  }

  /**
   * <code>Sum(p(k)/q(k)^m, {k, a, Infinity})</code> for an irreducible quadratic <code>q</code> with
   * the roots <code>alpha+s, alpha-s</code> and <code>m &gt; 1</code>: the partial fractions
   * <code>c_j/(k-r)^j</code> over the two roots, with
   * <code>c_j == D(p/(c2^m*(k-r')^m), {k, m-j})/(m-j)!</code> at <code>k == r</code>. A term
   * <code>j &gt; 1</code> gives <code>c_j*(-1)^j/(j-1)!*PolyGamma(j-1, a-r)</code>, and the first
   * order terms cancel to <code>c_1*(PolyGamma(0, x+s)-PolyGamma(0, x-s))</code>,
   * <code>x == a-alpha</code>. For an even numerator around <code>alpha</code> the other pairs are
   * the derivatives of this difference by <code>s</code>,
   * <code>PolyGamma(n, x+s) - (-1)^n*PolyGamma(n, x-s)</code>.
   *
   * @return {@link F#NIL} if <code>q</code> hasn't rational coefficients
   */
  private static IExpr repeatedQuadraticTail(IExpr numerator, IExpr q, int m, ISymbol k,
      IInteger a, EvalEngine engine) {
    IExpr[] shape = quadraticShape(q, k, a, engine);
    if (shape == null || !numerator.isPolynomial(F.list(k))) {
      return F.NIL;
    }
    IExpr c2 = shape[0];
    IExpr alpha = shape[1];
    IExpr s = shape[2];
    IExpr x = shape[3];
    IExpr[] roots = {engine.evaluate(F.Plus(alpha, s)), engine.evaluate(F.Subtract(alpha, s))};
    IASTAppendable result = F.PlusAlloc(2 * m);
    IExpr firstOrder = F.C0;
    // the coefficients of PolyGamma(j-1, x-s) and of PolyGamma(j-1, x+s)
    IExpr[][] coefficients = new IExpr[2][m + 1];
    for (int i = 0; i < 2; i++) {
      IExpr r = roots[i];
      IExpr derivative = F.Divide(numerator,
          F.Times(F.Power(c2, F.ZZ(m)), F.Power(F.Subtract(k, roots[1 - i]), F.ZZ(m))));
      for (int order = 0; order < m; order++) {
        engine.checkTimeLimit();
        int j = m - order;
        IExpr c = engine.evaluate(
            F.Divide(F.subst(derivative, k, r), F.Factorial(F.ZZ(order))));
        if (j == 1) {
          if (i == 0) {
            firstOrder = c;
          }
        } else {
          coefficients[i][j] = engine.evaluate(F.Times(c, F.Power(F.CN1, F.ZZ(j)),
              F.Power(F.Factorial(F.ZZ(j - 1)), F.CN1)));
        }
        derivative = engine.evaluate(F.D(derivative, k));
      }
    }
    final ISymbol t = F.Dummy("t");
    final IExpr difference = reflectionDifference(x, t, engine);
    for (int j = 2; j <= m; j++) {
      final IExpr below = coefficients[0][j];
      final IExpr above = coefficients[1][j];
      final int n = j - 1;
      if (difference.isPresent()
          && engine.evaluate(F.Together((n & 1) == 0 ? F.Plus(below, above)
              : F.Subtract(below, above))).isZero()) {
        result.append(F.Times(above,
            F.subst(engine.evaluate(F.D(difference, F.List(t, F.ZZ(n)))), t, s)));
      } else {
        result.append(F.Times(below, F.PolyGamma(F.ZZ(n), F.Subtract(x, s))));
        result.append(F.Times(above, F.PolyGamma(F.ZZ(n), F.Plus(x, s))));
      }
    }
    result.append(F.Times(firstOrder, digammaDifference(x, s, engine)));
    final IExpr tail = engine.evaluate(result);
    // the products of the imaginary factors are real numbers
    return tail.isFree(S.PolyGamma, true) ? engine.evaluate(F.Together(F.Expand(tail))) : tail;
  }

  /**
   * <code>PolyGamma(0, x+s)</code> for a rational <code>x</code> written at the base point
   * <code>x0 = x-m</code> in <code>(0, 1]</code>:
   * <code>PolyGamma(0, x0+s) + Sum(1/(x0+j+s), {j, 0, m-1})</code>.
   */
  private static IExpr shiftedDigamma(IExpr x, IExpr s, EvalEngine engine) {
    if (!x.isRational()) {
      return F.PolyGamma(F.C0, F.Plus(x, s));
    }
    // m = Ceiling(x) - 1, x0 = x - m in (0, 1]
    int m = engine.evaluate(F.Subtract(F.Ceiling(x), F.C1)).toIntDefault();
    if (m == Integer.MIN_VALUE || Math.abs(m) > MAX_REFLECTION_SHIFT) {
      return F.PolyGamma(F.C0, F.Plus(x, s));
    }
    IExpr x0 = engine.evaluate(F.Subtract(x, F.ZZ(m)));
    IASTAppendable result = F.PlusAlloc(Math.abs(m) + 1);
    result.append(F.PolyGamma(F.C0, F.Plus(x0, s)));
    if (m > 0) {
      for (int j = 0; j < m; j++) {
        result.append(F.Power(F.Plus(x0, F.ZZ(j), s), F.CN1));
      }
    } else {
      for (int j = m; j < 0; j++) {
        result.append(F.Negate(F.Power(F.Plus(x0, F.ZZ(j), s), F.CN1)));
      }
    }
    return result.oneIdentity0();
  }

  /**
   * <code>PolyGamma(0, x+s) - PolyGamma(0, x-s)</code> for an integer or half-integer
   * <code>x</code> through the reflection formulas, or {@link F#NIL}.
   */
  private static IExpr reflectionDifference(IExpr x, IExpr s, EvalEngine engine) {
    IExpr base;
    IRational start;
    if (x.isInteger()) {
      base = F.Subtract(F.Power(s, F.CN1), F.Times(S.Pi, F.Cot(F.Times(S.Pi, s))));
      start = F.C1;
    } else if (x.isRational() && ((IRational) x).denominator().equals(F.C2)) {
      base = F.Times(S.Pi, F.Tan(F.Times(S.Pi, s)));
      start = F.C1D2;
    } else {
      return F.NIL;
    }
    // shift from start to x: D(y+1) == D(y) + 1/(y+s) - 1/(y-s)
    int steps = engine.evaluate(F.Subtract(x, start)).toIntDefault();
    if (steps == Integer.MIN_VALUE || Math.abs(steps) > MAX_REFLECTION_SHIFT) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(Math.abs(steps) + 1);
    sum.append(base);
    for (int j = 0; j < Math.abs(steps); j++) {
      IRational y = steps > 0 ? start.add(F.ZZ(j)) : start.subtract(F.ZZ(j + 1));
      IExpr term = F.Subtract(F.Power(F.Plus(y, s), F.CN1), F.Power(F.Subtract(y, s), F.CN1));
      sum.append(steps > 0 ? term : F.Negate(term));
    }
    return engine.evaluate(sum);
  }

  /** Whether <code>f</code> is a quotient of two polynomials in <code>k</code>. */
  private static boolean isRationalFunction(IExpr f, ISymbol k, EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(f));
    IAST variables = F.list(k);
    return engine.evaluate(F.Numerator(together)).isPolynomial(variables)
        && engine.evaluate(F.Denominator(together)).isPolynomial(variables);
  }

  /**
   * Test if <code>Sum(summand, {i, a, b})</code> runs over at most {@link #ENUMERATION_LIMIT}
   * integers and its terms are not known to be rational numbers. Such a sum is written out term by
   * term instead of matched against the closed-form rules: <code>Sum(x^i, {i,0,3})</code> is
   * <code>1+x+x^2+x^3</code>, not <code>(-1+x^4)/(-1+x)</code>, and <code>Sum(Pi^i, {i,0,3})</code>
   * is <code>1+Pi+Pi^2+Pi^3</code>. A rational summand (see {@link #isRationalTerm(IExpr, IExpr)})
   * keeps the rules, the closed form of a rational sum is the same number.
   */
  private static boolean isSmallSymbolicRange(IExpr summand, IAST iterator, EvalEngine engine) {
    if (iterator.argSize() != 3 || !iterator.arg1().isSymbol()) {
      return false;
    }
    final IExpr variable = iterator.arg1();
    if (summand.isFree(variable)) {
      return false;
    }
    IExpr from = engine.evaluate(iterator.arg2());
    IExpr to = engine.evaluate(iterator.arg3());
    if (!from.isInteger() || !to.isInteger()
        || !((IInteger) to).subtract((IInteger) from).isLT(F.ZZ(ENUMERATION_LIMIT))) {
      return false;
    }
    return !isRationalTerm(summand, variable);
  }

  /** Functions whose value at rational arguments is rational. */
  private static final java.util.Set<IExpr> RATIONAL_FUNCTIONS = java.util.Set.of(S.Plus,
      S.Times, S.Binomial, S.Factorial, S.Factorial2, S.Subfactorial, S.Pochhammer,
      S.Multinomial, S.HarmonicNumber, S.Fibonacci, S.LucasL, S.CatalanNumber, S.BernoulliB,
      S.EulerE, S.StirlingS1, S.StirlingS2, S.KroneckerDelta, S.Abs, S.Sign, S.Floor,
      S.Ceiling, S.Mod, S.Quotient, S.Max, S.Min);

  /**
   * Test structurally, without evaluating it, if every term of <code>summand</code> at an integer
   * <code>variable</code> is a rational number: it is built from the variable, rational numbers,
   * {@link #RATIONAL_FUNCTIONS} and powers whose exponent has no fraction in it.
   * <code>(1/2)^i*Binomial(5,i)</code> is, <code>Sqrt(2)^i</code>, <code>2^(i/2)</code>,
   * <code>Pi^i</code> and <code>Sin(i)</code> are not.
   */
  private static boolean isRationalTerm(IExpr summand, IExpr variable) {
    if (summand.isRational() || summand.equals(variable)) {
      return true;
    }
    if (!summand.isAST()) {
      return false;
    }
    IAST ast = (IAST) summand;
    if (ast.isPower()) {
      return ast.exponent().isFree(x -> x.isFraction(), false) && isRationalTerm(ast.base(), variable)
          && isRationalTerm(ast.exponent(), variable);
    }
    if (!RATIONAL_FUNCTIONS.contains(ast.head())) {
      return false;
    }
    return ast.forAll(arg -> isRationalTerm(arg, variable));
  }

  /**
   * Drop the cases of the summand <code>Piecewise({{v1, c1}, ...}, default)</code> whose
   * condition is <code>False</code> for the integers <code>k</code> of the range
   * <code>from &lt;= k &lt;= to</code>, and stop at the first one whose condition is
   * <code>True</code> there.
   *
   * @return the summand for the range, {@link F#NIL} if no condition is decided
   */
  private static @AllowNIL IExpr piecewiseInRange(IAST piecewise, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!piecewise.arg1().isListOfLists() || piecewise.argSize() > 2) {
      return F.NIL;
    }
    IAST cases = (IAST) piecewise.arg1();
    IExpr defaultValue = piecewise.isAST2() ? piecewise.arg2() : F.C0;
    // k runs through from, from+1, ...: an integer only for an integer start
    IExpr assumptions = from.isInteger() ? F.And(F.Element(k, S.Integers), F.LessEqual(from, k))
        : F.LessEqual(from, k);
    if (!to.isInfinity()) {
      assumptions = F.And(assumptions, F.LessEqual(k, to));
    }
    IASTAppendable remaining = F.ListAlloc(cases.argSize());
    boolean decided = false;
    for (IExpr c : cases) {
      if (!c.isList2()) {
        return F.NIL;
      }
      IExpr condition = engine.evalQuiet(F.Refine(c.second(), assumptions));
      if (condition.isFalse()) {
        decided = true;
        continue;
      }
      if (condition.isTrue()) {
        if (remaining.isEmpty()) {
          return c.first();
        }
        decided = true;
        defaultValue = c.first();
        break;
      }
      remaining.append(c);
    }
    if (!decided) {
      return F.NIL;
    }
    return remaining.isEmpty() ? defaultValue : F.Piecewise(remaining, defaultValue);
  }

  /**
   * Create a new Sum() by removing last iterator or return result of indefinite sum case for Sum(a,
   * x)
   *
   * @param ast
   * @param variable the iterator variable
   * @return
   */
  private static IExpr indefiniteSum(final IAST ast, IExpr variable) {
    IExpr result = F.Times(ast.arg1(), variable);
    int argSize = ast.argSize();
    if (argSize == 2) {
      return result;
    }
    IASTAppendable newSum = ast.removeAtClone(argSize);
    newSum.set(1, result);
    return newSum;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_INFINITY;
  }

  /**
   * Pull the factors which are free of the iterator variables out of the sum, if the remaining sum
   * can be evaluated. A sum which stays unevaluated keeps its factors:
   * <code>Sum(2*a(k), {k,1,n})</code> is returned as it is.
   *
   * @return {@link F#NIL} if there is no constant factor or the reduced sum doesn't evaluate
   */
  private static IExpr collectConstantFactors(final IAST ast, IAST prod,
      VariablesSet variablesSet, EvalEngine engine) {
    IASTAppendable filterAST = F.TimesAlloc(16);
    IASTAppendable restAST = F.TimesAlloc(16);
    prod.filter(filterAST, restAST, VariablesSet.isFree(variablesSet));
    if (filterAST.size() > 1) {
      IASTMutable reducedSum = ast.setAtCopy(1, restAST.oneIdentity1());
      IExpr reducedResult = engine.evalQuiet(reducedSum);
      if (reducedResult.equals(reducedSum)) {
        return F.NIL;
      }
      return F.Times(filterAST.oneIdentity0(), reducedResult);
    }
    return F.NIL;
  }

  /** The maximal number of terms of a sum from a negative lower limit to 0 written out. */
  private static final int NEGATIVE_LOWER_LIMIT_TERMS = 1000;

  /**
   * Evaluate the definite sum: <code>Sum(arg1, {var, from, to})</code>
   *
   * @param expr the first argument of the <code>Sum()</code> function.
   * @param iterator the current iterator definition for which the Sum should be evaluated
   * @param list constructed as <code>{Symbol: var, Integer: from, Symbol: to}</code>
   * @param engine the evaluation engine
   * @return
   */
  private static IExpr definiteSum(final IExpr expr, final IIterator<IExpr> iterator, IAST list,
      EvalEngine engine) {
    final ISymbol var = iterator.getVariable();
    final IExpr from = iterator.getLowerLimit();
    final IExpr to = iterator.getUpperLimit();

    if (expr.isFree(var, true)) {
      if (from.isOne()) {
        return F.Times(to, expr);
      }
      if (from.isZero()) {
        return F.Times(Plus(to, C1), expr);
      }
      if (!F.C1.greater(from).isTrue() && !from.greater(to).isTrue()) {
        return F.Times(Plus(C1, F.Negate(from), to), expr);
      }
    } else {
      if (expr.isTimes()) {
        // Sum( Times(a,b,c,...), {var, from, to} )
        IASTAppendable filterCollector = F.TimesAlloc(16);
        IASTAppendable restCollector = F.TimesAlloc(16);
        ((IAST) expr).filter(filterCollector, restCollector, new Predicate<IExpr>() {
          @Override
          public boolean test(IExpr input) {
            return input.isFree(var, true);
          }
        });
        if (filterCollector.size() > 1) {
          IExpr temp = engine.evalQuiet(F.Sum(restCollector.oneIdentity1(), list));
          if (temp.isFreeAST(S.Sum)) {
            filterCollector.append(temp);
            return filterCollector;
          }
        }
      }

      IExpr special = specialNumberSum(expr, var, from, to, engine);
      if (special.isPresent()) {
        return special;
      }

      if (expr.equals(var)) {
        if ((from.isVariable() && !from.equals(var)) || (to.isVariable() && !to.equals(var))) {
          // Sum(i, {i, from, to})
          return Times(C1D2, Plus(Subtract(to, from), C1), Plus(from, to));
        }
      }

      if (!engine.evalGreater(C0, from) && !engine.evalGreater(from, to)) {
        IExpr temp = F.NIL;
        if (expr.isPower()) {
          temp = sumPower((IAST) expr, var, from, to);
        } else if (expr.equals(var)) {
          temp = sumPowerFormula(var, F.C1, from, to);
        }
        if (temp.isPresent()) {
          return temp;
        }
      }

      if (expr.isPower() && !engine.evalGreater(C1, from) && !engine.evalGreater(from, to)) {
        IAST powAST = (IAST) expr;
        if (powAST.equalsAt(1, var) && powAST.arg2().isFree(var) && to.isFree(var)) {
          IExpr exponent = powAST.arg2();
          if (from.isOne()) {
            // i^(k),{i,1,n}) ==> HarmonicNumber(n,-k)
            return F.HarmonicNumber(to, exponent.negate());
          }
          if (exponent.isNumber() || from.isInteger()) {
            // i^k,{i,n,m} ==> HarmonicNumber(m,-k)-HarmonicNumber(n-1,-k)
            //
            // The HurwitzZeta form below has a pole for the exponent -1: for Sum(1/i,{i,n,m}) it
            // is HurwitzZeta(1,n)-HurwitzZeta(1,1+m), which is ComplexInfinity-ComplexInfinity.
            return F.Subtract(F.HarmonicNumber(to, exponent.negate()),
                F.HarmonicNumber(F.Subtract(from, F.C1), exponent.negate()));
          }
          // i^k,{i,n,m} ==> HurwitzZeta(-k, n)-HurwitzZeta(-k,1+m)
          return F.Subtract(F.HurwitzZeta(F.Negate(exponent), from),
              F.HurwitzZeta(F.Negate(exponent), F.Plus(1, to)));
        }
      }

      try {
        IAST resultList = Plus();
        IExpr temp = evaluateLast(expr, iterator, resultList, F.NIL, S.Sum);
        if (temp.isPresent() && !temp.equals(resultList)) {
          return temp;
        }
      } catch (RecursionLimitExceeded rle) {
        return Errors.printMessage(S.Sum, rle, engine);
      }
    }
    if (from.isInteger() && from.isNegative() && !to.isNumber() && to.isFree(var, true)
        && ((IInteger) from).isGE(F.ZZ(-NEGATIVE_LOWER_LIMIT_TERMS))) {
      // the terms from a negative lower limit up to 0 are written out
      IExpr finite = engine.evalQuiet(F.Sum(expr, F.list(var, from, C0)));
      if (finite.isFreeAST(S.Sum) && !finite.isComplexInfinity() && !finite.isIndeterminate()) {
        IExpr rest = engine.evalQuietNIL(F.Sum(expr, F.list(var, C1, to)));
        if (rest.isPresent() && rest.isFreeAST(S.Sum) && !rest.isComplexInfinity()) {
          return F.Plus(finite, rest);
        }
      }
    }
    if (from.isPositive() && !isRationalInVar(expr, var, true, engine)) {
      // A rational summand is left to rationalSum(): shifting the range to 0 would split its
      // closed form into two PolyGamma() differences around the pole at var == 0.
      IExpr temp1 = engine.evalQuiet(F.Sum(expr, F.list(var, C0, from.minus(F.C1))));
      if (!temp1.isComplexInfinity() && temp1.isFreeAST(S.Sum)) {
        IExpr temp2 = engine.evalQuietNIL(F.Sum(expr, F.list(var, C0, to)));
        if (temp2.isPresent() && !temp2.isComplexInfinity()) {
          return F.Subtract(temp2, temp1);
        }
      }
    }
    return F.NIL;
  }

  /**
   * The series of a product with a power <code>b^(e0+e1*k)</code> whose exponent has a symbolic
   * constant part <code>e0</code>, as <code>b^e0</code> times the series with
   * <code>b^(e1*k)</code>: <code>(-1)^(i+j)/j^2</code> for the index <code>j</code>.
   *
   * @return {@link F#NIL} if there is no such power or the series isn't found
   */
  private static @AllowNIL IExpr withoutConstantPower(IExpr term, ISymbol k, IExpr from,
      EvalEngine engine) {
    final IASTAppendable constant = F.TimesAlloc(2);
    final IASTAppendable rest = F.TimesAlloc(4);
    for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
      if (factor.isPower() && factor.base().isFree(k, true) && factor.exponent().isPlus()) {
        final IExpr[] linear = factor.exponent().linear(k);
        if (linear != null && !linear[1].isZero() && !linear[0].isNumber()) {
          constant.append(F.Power(factor.base(), linear[0]));
          rest.append(F.Power(factor.base(), F.Times(linear[1], k)));
          continue;
        }
      }
      rest.append(factor);
    }
    if (constant.isEmpty()) {
      return F.NIL;
    }
    final IExpr sum = engine.evaluateNIL(F.Sum(rest.oneIdentity1(), F.list(k, from, F.CInfinity)));
    return sum.isPresent() && sum.isFreeAST(S.Sum) ? F.Times(constant, sum) : F.NIL;
  }

  /**
   * The summand with the exponent <code>2+2*k</code> in place of <code>2*(1+k)</code> in the powers
   * whose base is free of the index <code>k</code>: {@link IExpr#linear(IExpr)} doesn't multiply
   * out.
   *
   * @return {@link F#NIL} if no exponent changes
   */
  private static @AllowNIL IExpr expandedExponents(IExpr summand, ISymbol k, EvalEngine engine) {
    final IExpr result = F.subst(summand, x -> {
      if (x.isPower() && x.exponent().isTimes() && x.base().isFree(k) && !x.exponent().isFree(k)
          && x.exponent().linear(k) == null) {
        final IExpr exponent = engine.evaluate(F.Expand(x.exponent()));
        return exponent.linear(k) != null ? F.Power(x.base(), exponent) : F.NIL;
      }
      return F.NIL;
    });
    return result == summand || result.equals(summand) ? F.NIL : result;
  }

  /**
   * The summand with every factor <code>b^(e0 + e1*k)</code>, whose base is free of the index
   * <code>k</code> and whose exponent is linear in <code>k</code> but not <code>k</code> itself,
   * written as <code>b^e0*(b^e1)^k</code>. For an integer <code>k</code> both are the same.
   *
   * @return {@link F#NIL} if no factor changes
   */
  private static @AllowNIL IExpr indexPowers(IExpr summand, ISymbol k, EvalEngine engine) {
    IASTAppendable result = F.TimesAlloc(4);
    boolean changed = false;
    for (IExpr factor : summand.isTimes() ? (IAST) summand : F.List(summand)) {
      if (factor.isPower() && factor.base().isFree(k) && !factor.exponent().isFree(k)
          && !factor.exponent().equals(k)) {
        IExpr[] linear = factor.exponent().linear(k);
        if (linear != null && !linear[1].isZero()) {
          IExpr ratio = engine.evaluate(F.Power(factor.base(), linear[1]));
          IExpr power = engine.evaluate(F.Power(ratio, k));
          if (power.isPower() && power.exponent().equals(k) && power.base().isFree(k)) {
            if (!linear[0].isZero()) {
              result.append(F.Power(factor.base(), linear[0]));
            }
            result.append(power);
            changed = true;
            continue;
          }
        }
      }
      result.append(factor);
    }
    if (!changed) {
      return F.NIL;
    }
    IExpr powers = engine.evaluate(result.oneIdentity1());
    // the evaluation may join the powers again: 3*9^k is 3^(1+2*k)
    for (IExpr factor : powers.isTimes() ? (IAST) powers : F.List(powers)) {
      if (factor.isPower() && factor.base().isFree(k) && !factor.exponent().isFree(k)
          && !factor.exponent().equals(k)) {
        return F.NIL;
      }
    }
    return powers;
  }

  /** The highest degree of the polynomial in {@link #polynomialTimesPowerSum}. */
  private static final int MAX_ARITHMETIC_GEOMETRIC_DEGREE = 12;

  /**
   * The highest degree of the polynomial in {@link #polynomialTimesPowerSum} if the ratio and the
   * coefficients are rational: the sum is a rational number then.
   */
  private static final int MAX_RATIONAL_DEGREE = 100;

  /**
   * <code>Sum(p(k)*r^k, {k, a, Infinity})</code> for a polynomial <code>p</code> and a number
   * <code>r</code> with <code>Abs(r) &lt; 1</code>: with <code>k == a + j</code> and
   * <code>p(a + j) == Sum(c_m*j^m)</code> it is
   * <code>r^a*(c_0/(1 - r) + Sum(c_m*PolyLog(-m, r), {m, 1, deg p}))</code>.
   *
   * @return {@link F#NIL} if the summand isn't of this kind
   */
  private static IExpr polynomialTimesPowerSum(IExpr expr, ISymbol k, IInteger a,
      boolean rational, EvalEngine engine) {
    IExpr r = F.NIL;
    IASTAppendable rest = F.TimesAlloc(expr.isTimes() ? expr.argSize() : 1);
    for (IExpr factor : expr.isTimes() ? (IAST) expr : F.List(expr)) {
      if (factor.isExponentialIn(k)) {
        // b^(e0 + e1*k) == b^e0*(b^e1)^k
        IExpr exponent = factor.exponent();
        if (!exponent.isPolynomial(F.list(k))
            || !engine.evaluate(F.Exponent(exponent, k)).isOne()) {
          return F.NIL;
        }
        IExpr e1 = engine.evaluate(F.Coefficient(exponent, k, F.C1));
        IExpr e0 = engine.evaluate(F.subst(exponent, k, F.C0));
        IExpr ratio = F.Power(factor.base(), e1);
        r = engine.evaluate(r.isNIL() ? ratio : F.Times(r, ratio));
        rest.append(F.Power(factor.base(), e0));
      } else {
        rest.append(factor);
      }
    }
    if (r.isNIL() || !r.isFree(k) || r.isOne() || !r.isFree(x -> x.isInexactNumber(), false)) {
      return F.NIL;
    }
    if (rational && !r.isRational()) {
      return F.NIL;
    }
    // a symbolic ratio gives the closed form of the formal series, a number has to be inside the
    // unit disk
    if (r.isNumericFunction(true) && !engine.evalTrue(F.Less(F.Abs(r), F.C1))) {
      return F.NIL;
    }
    IExpr p = rest.oneIdentity1();
    if (!p.isPolynomial(F.list(k))) {
      return F.NIL;
    }
    ISymbol j = F.Dummy("j");
    IExpr shifted = engine.evaluate(F.Expand(F.subst(p, k, F.Plus(a, j))));
    IExpr degree = engine.evaluate(F.Exponent(shifted, j));
    int n = degree.toIntDefault();
    if (n < 0 || n > (rational ? MAX_RATIONAL_DEGREE : MAX_ARITHMETIC_GEOMETRIC_DEGREE)) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(n + 1);
    for (int m = 0; m <= n; m++) {
      IExpr c = engine.evaluate(F.Coefficient(shifted, j, F.ZZ(m)));
      if (!c.isFree(j) || rational && !c.isRational()) {
        return F.NIL;
      }
      sum.append(F.Times(c,
          m == 0 ? F.Power(F.Subtract(F.C1, r), F.CN1) : F.PolyLog(F.ZZ(-m), r)));
    }
    // not over one denominator: 1-2*E^(1/10^5)+E^(2/10^5) loses ten digits of a machine number
    // which (1-E^(1/10^5))^2 keeps
    IExpr result = engine.evaluate(F.Times(F.Power(r, a), sum));
    if (!r.isNumericFunction(true)) {
      // one denominator with its factors: E^t/(-1+E^t)^2
      IExpr together = engine.evaluate(F.Factor(F.Together(result)));
      if (together.leafCount() < result.leafCount()) {
        return together;
      }
    }
    return result;
  }

  /** The largest degree of the polynomial in {@link #polynomialExponentialSeries}. */
  private static final int MAX_EXPONENTIAL_SERIES_DEGREE = 40;

  /** The largest lower limit of {@link #polynomialExponentialSeries}. */
  private static final int MAX_EXPONENTIAL_SERIES_HEAD = 1000;

  /**
   * <code>Sum(P(k)*c^k/k!, {k, a, Infinity})</code> for a polynomial <code>P</code>: written in
   * falling factorials, <code>P(k) = Sum(D^j P(0)/j!*k*(k-1)*...*(k-j+1), j)</code> with the
   * forward differences <code>D^j P(0)</code>, and every falling factorial sums to
   * <code>c^j*E^c</code>. The terms below <code>a</code> are subtracted.
   *
   * @return the closed form or {@link F#NIL} if <code>expr</code> has not this shape
   */
  private static IExpr polynomialExponentialSeries(IExpr expr, ISymbol k, IInteger from,
      EvalEngine engine) {
    if (!expr.isTimes()) {
      return F.NIL;
    }
    boolean factorial = false;
    final IASTAppendable base = F.TimesAlloc(2);
    final IASTAppendable polynomial = F.TimesAlloc(expr.argSize());
    for (IExpr factor : (IAST) expr) {
      if (!factorial && factor.isPower() && factor.exponent().isMinusOne()
          && factor.base().isAST(S.Factorial, 2) && factor.base().first().equals(k)) {
        factorial = true;
      } else if (factor.isPower() && factor.exponent().equals(k) && factor.base().isFree(k)) {
        base.append(factor.base());
      } else if (factor.isFree(k) || factor.isPolynomial(F.list(k))) {
        polynomial.append(factor);
      } else {
        return F.NIL;
      }
    }
    // the terms below the lower limit are subtracted one by one
    if (!factorial || from.isGT(F.ZZ(MAX_EXPONENTIAL_SERIES_HEAD))) {
      return F.NIL;
    }
    final IExpr c = base.oneIdentity1();
    final IExpr p = engine.evaluate(F.Expand(polynomial.oneIdentity1()));
    if (!p.isPolynomial(F.list(k))) {
      return F.NIL;
    }
    final int n = engine.evaluate(F.Exponent(p, k)).toIntDefault();
    if (n < 0 || n > MAX_EXPONENTIAL_SERIES_DEGREE) {
      return F.NIL;
    }
    // the forward differences of P at 0
    final IExpr[] differences = new IExpr[n + 1];
    for (int i = 0; i <= n; i++) {
      differences[i] = engine.evaluate(F.subst(p, k, F.ZZ(i)));
    }
    final IASTAppendable sum = F.PlusAlloc(n + 1);
    for (int j = 0; j <= n; j++) {
      // differences[0] is now the j-th difference at 0
      sum.append(F.Times(differences[0], F.Power(c, F.ZZ(j)), F.Power(F.Factorial(F.ZZ(j)), F.CN1)));
      for (int i = 0; i < n - j; i++) {
        differences[i] = engine.evaluate(F.Subtract(differences[i + 1], differences[i]));
      }
    }
    // the polynomial factor factored, unless the expanded one is shorter
    final IExpr expanded = engine.evaluate(F.Expand(sum));
    final IExpr factored = engine.evaluate(F.Factor(expanded));
    final IExpr series = F.Times(F.Exp(c),
        factored.leafCount() <= expanded.leafCount() ? factored : expanded);
    if (from.isZero()) {
      return engine.evaluate(series);
    }
    // the terms below the lower limit
    final IASTAppendable head = F.PlusAlloc(from.toIntDefault());
    for (int i = 0; i < from.toIntDefault(); i++) {
      head.append(engine.evaluate(F.subst(expr, k, F.ZZ(i))));
    }
    return engine.evaluate(F.Subtract(series, head));
  }

  /**
   * <code>z</code> if the term is <code>g*z^k</code> with a <code>z</code> free of the index
   * <code>k</code>, where <code>g</code> is the only other factor.
   *
   * @return <code>{g, z}</code>, with <code>z == 1</code> for a term without a power, or
   *         <code>null</code>
   */
  private static IExpr[] withGeometricFactor(IExpr term, ISymbol k) {
    IExpr rest = F.NIL;
    IASTAppendable z = F.TimesAlloc(2);
    for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
      if (factor.isPower() && factor.base().isFree(k) && factor.exponent().equals(k)) {
        z.append(factor.base());
      } else if (factor.isPower() && factor.base().isFree(k)
          && factor.exponent().equals(F.Negate(k).eval())) {
        z.append(F.Power(factor.base(), F.CN1));
      } else if (rest.isNIL()) {
        rest = factor;
      } else {
        return null;
      }
    }
    return rest.isNIL() ? null : new IExpr[] {rest, z.oneIdentity1()};
  }

  /**
   * The generating function <code>Sum(CatalanNumber(k)*z^k, {k, 0, Infinity})</code>, which is
   * <code>2/(1+Sqrt(1-4*z))</code>; a number <code>z</code> has to fulfill
   * <code>Abs(z) &lt;= 1/4</code>.
   */
  private static @AllowNIL IExpr catalanSeries(IExpr term, ISymbol k, EvalEngine engine) {
    if (term.isTimes()) {
      // Binomial(2*k,k)/(1+k) is CatalanNumber(k)
      final IAST times = (IAST) term;
      final int binomial = times.indexOf(x -> x.equals(F.Binomial(F.Times(F.C2, k), k)));
      final int reciprocal = times.indexOf(x -> x.equals(F.Power(F.Plus(F.C1, k), F.CN1)));
      if (binomial > 0 && reciprocal > 0) {
        term = times.setAtCopy(binomial, F.CatalanNumber(k)).removeAtCopy(reciprocal)
            .oneIdentity1();
      }
    }
    IExpr[] parts = withGeometricFactor(term, k);
    if (parts == null || !parts[0].isAST(S.CatalanNumber, 2) || !parts[0].first().equals(k)) {
      return F.NIL;
    }
    IExpr z = engine.evaluate(parts[1]);
    if (z.isNumericFunction(true) && !engine.evalTrue(F.LessEqual(F.Abs(z), F.C1D4))) {
      return F.NIL;
    }
    final IExpr root = F.Sqrt(F.Subtract(F.C1, F.Times(F.C4, z)));
    if (z.isRational() && !z.isZero()) {
      // the same number with a rational denominator
      return engine.evaluate(F.Expand(F.Divide(F.Subtract(F.C1, root), F.Times(F.C2, z))));
    }
    return F.Divide(F.C2, F.Plus(F.C1, root));
  }

  /**
   * Sums of special numbers up to a symbolic bound <code>n</code>:
   * <ul>
   * <li><code>Fibonacci(p*k+q)</code> and <code>LucasL(p*k+q)</code> with a positive integer
   * <code>p</code>, <code>k*Fibonacci(k+q)</code>, <code>k*LucasL(k+q)</code> and
   * <code>Fibonacci(k)^2</code>,
   * <li><code>Binomial(k,r)</code> from <code>k == r</code>,
   * <li>the rows <code>StirlingS2(n,k)*x^k</code> and <code>StirlingS1(n,k)*x^k</code>,
   * <li><code>Binomial(n,k)*Subfactorial(k)</code> and
   * <code>CatalanNumber(k)*CatalanNumber(n-k)</code>.
   * </ul>
   */
  private static @AllowNIL IExpr specialNumberSum(IExpr term, ISymbol k, IExpr from, IExpr n,
      EvalEngine engine) {
    if (!n.isFree(k) || n.isNumber() || n.isDirectedInfinity()) {
      return F.NIL;
    }
    if (term.isAST(S.Binomial, 3) && term.first().equals(k) && term.second().equals(from)
        && from.isFree(k)) {
      return F.Binomial(F.Plus(F.C1, n), F.Plus(F.C1, from));
    }
    if (!from.isInteger()) {
      return F.NIL;
    }
    if (term.isAST(S.Fibonacci, 2) || term.isAST(S.LucasL, 2)) {
      IExpr[] linear = term.first().linear(k);
      int p = linear == null ? -1 : linear[1].toIntDefault(-1);
      if (p <= 0 || p > 100) {
        return F.NIL;
      }
      // g(m+p) == L(p)*g(m) - (-1)^p*g(m-p), so the sum of g(p*k+q) telescopes
      final IExpr head = term.head();
      final IExpr sign = (p % 2 == 0) ? F.C1 : F.CN1;
      IExpr q = linear[0];
      IExpr last = F.Plus(F.Times(F.ZZ(p), n), q);
      IExpr first = F.Plus(F.Times(F.ZZ(p), from), q);
      if (p <= 2) {
        // g(m) == g(m+2) - g(m+1), and for p == 2 g(m) == g(m+1) - g(m-1)
        return engine.evaluate(F.Subtract(F.unaryAST1(head, F.Plus(last, F.ZZ(3 - p))),
            F.unaryAST1(head, F.Plus(first, F.ZZ(3 - 2 * p)))));
      }
      IExpr numerator = F.Plus(F.unaryAST1(head, F.Plus(last, F.ZZ(p))),
          F.Times(F.CN1, sign, F.unaryAST1(head, last)), F.Negate(F.unaryAST1(head, first)),
          F.Times(sign, F.unaryAST1(head, F.Subtract(first, F.ZZ(p)))));
      IExpr denominator = F.Plus(F.LucasL(F.ZZ(p)), F.CN1, F.Negate(sign));
      return engine.evaluate(F.Divide(numerator, denominator));
    }
    if (term.isTimes() && term.argSize() == 2 && term.first().equals(k)
        && (term.second().isAST(S.Fibonacci, 2) || term.second().isAST(S.LucasL, 2))) {
      IExpr[] linear = term.second().first().linear(k);
      if (linear == null || !linear[1].isOne()) {
        return F.NIL;
      }
      // k*g(k+q) == T(k)-T(k-1) for T(k) == k*g(k+q+2)-g(k+q+3)
      final IExpr head = term.second().head();
      final IExpr q = linear[0];
      final IExpr before = F.Subtract(from, F.C1);
      return engine.evaluate(F.Plus(F.Times(n, F.unaryAST1(head, F.Plus(n, q, F.C2))),
          F.Negate(F.unaryAST1(head, F.Plus(n, q, F.C3))),
          F.Times(F.CN1, before, F.unaryAST1(head, F.Plus(before, q, F.C2))),
          F.unaryAST1(head, F.Plus(before, q, F.C3))));
    }
    if (!from.isZero()) {
      return F.NIL;
    }
    if (term.isPower() && term.exponent().equals(F.C2) && term.base().isAST(S.Fibonacci, 2)
        && term.base().first().equals(k)) {
      return F.Times(F.Fibonacci(n), F.Fibonacci(F.Plus(F.C1, n)));
    }
    IExpr[] parts = withGeometricFactor(term, k);
    if (parts != null) {
      if (parts[0].isAST(S.StirlingS2, 3) && parts[0].first().equals(n)
          && parts[0].second().equals(k)) {
        return parts[1].isOne() ? F.BellB(n) : F.BellB(n, parts[1]);
      }
      if (parts[0].isAST(S.StirlingS1, 3) && parts[0].first().equals(n)
          && parts[0].second().equals(k)) {
        return F.FactorialPower(parts[1], n);
      }
      return F.NIL;
    }
    if (term.isTimes() && term.argSize() == 2) {
      final IAST times = (IAST) term;
      final IExpr complement = engine.evaluate(F.Subtract(n, k));
      for (int i = 1; i <= 2; i++) {
        IExpr x = times.get(i);
        IExpr y = times.get(3 - i);
        if (x.isAST(S.CatalanNumber, 2) && x.first().equals(k) && y.isAST(S.CatalanNumber, 2)
            && y.first().equals(complement)) {
          return F.CatalanNumber(F.Plus(F.C1, n));
        }
        if (x.isAST(S.Binomial, 3) && x.first().equals(n)
            && (x.second().equals(k) || x.second().equals(complement)) && y.isAST(S.Subfactorial, 2)
            && (y.first().equals(k) || y.first().equals(complement))) {
          // every permutation has a number of fixed points
          return F.Factorial(n);
        }
      }
    }
    return F.NIL;
  }

  /**
   * <code>Sum(expr, {k, from, Infinity})</code> for a product with <code>Factorial2(u)</code>,
   * <code>Fibonacci(u)</code> or <code>LucasL(u)</code>, <code>u</code> linear in <code>k</code>,
   * and other functions than powers and polynomials, as sums of terms without them:
   *
   * <pre>
   * Factorial2(2*n)   == 2^n*n!
   * Factorial2(2*n+1) == 2^(n+1)*Gamma(n+3/2)/Sqrt(Pi)
   * Fibonacci(n)      == (GoldenRatio^n - (1-GoldenRatio)^n)/Sqrt(5)
   * LucasL(n)         == GoldenRatio^n + (1-GoldenRatio)^n
   * </pre>
   *
   * An argument of <code>Factorial2</code> with an odd slope splits the series into the ones of the
   * even and of the odd indices.
   *
   * @return {@link F#NIL} if there is no such function or a sum isn't found
   */
  private static @AllowNIL IExpr seriesInElementaryTerms(IExpr expr, ISymbol k, IInteger from,
      EvalEngine engine) {
    if (engine.isNumericMode() || from.isNegative()) {
      return F.NIL;
    }
    final java.util.function.Predicate<IExpr> isFactorial2 =
        x -> x.isAST(S.Factorial2, 2) && !x.isFree(k);
    if (expr.has(isFactorial2, true)) {
      if (expr.has(x -> isFactorial2.test(x) && !isIntegerLinear(x.first(), k), true)) {
        return F.NIL;
      }
      final IExpr direct = SumSeries.sum(expr, k, from, engine);
      if (direct.isPresent()) {
        return direct;
      }
      if (expr.has(x -> isFactorial2.test(x) && x.first().linear(k)[1].isOdd(), true)) {
        final IASTAppendable sums = F.PlusAlloc(2);
        for (int i = 0; i < 2; i++) {
          final IExpr term =
              engine.evaluate(F.subst(expr, k, F.Plus(F.Times(F.C2, k), from.add(i))));
          final IExpr sum = engine.evalQuiet(F.Sum(term, F.list(k, F.C0, F.CInfinity)));
          if (!sum.isFreeAST(S.Sum) || !sum.isSpecialsFree()) {
            return F.NIL;
          }
          sums.append(sum);
        }
        return engine.evaluate(sums);
      }
      final IExpr term = engine.evaluate(F.subst(expr, x -> {
        if (!isFactorial2.test(x)) {
          return F.NIL;
        }
        final IExpr u = x.first();
        final IExpr half = engine.evaluate(F.Expand(F.Times(F.C1D2, u)));
        return u.linear(k)[0].isEven() ? F.Times(F.Power(F.C2, half), F.Factorial(half))
            : F.Times(F.Power(F.C2, F.Plus(half, F.C1D2)), F.Gamma(F.Plus(half, F.C1)),
                F.Power(S.Pi, F.CN1D2));
      }));
      final IExpr sum = engine.evaluate(F.Sum(term, F.list(k, from, F.CInfinity)));
      return sum.isFreeAST(S.Sum) ? sum : F.NIL;
    }
    final java.util.function.Predicate<IExpr> isBinet =
        x -> (x.isAST(S.Fibonacci, 2) || x.isAST(S.LucasL, 2)) && !x.isFree(k);
    if (!expr.has(isBinet, true)
        || expr.has(x -> isBinet.test(x) && !isIntegerLinear(x.first(), k), true)) {
      return F.NIL;
    }
    final ISymbol phi = F.Dummy("phi");
    final ISymbol psi = F.Dummy("psi");
    final IExpr powers = engine.evaluate(F.Expand(F.subst(expr, x -> {
      if (!isBinet.test(x)) {
        return F.NIL;
      }
      final IExpr first = F.Power(phi, x.first());
      final IExpr second = F.Power(psi, x.first());
      return x.isAST(S.LucasL, 2) ? F.Plus(first, second)
          : F.Times(F.Power(F.C5, F.CN1D2), F.Subtract(first, second));
    })));
    if (!powers.isPlus() || ((IAST) powers).argSize() > MAX_BINET_TERMS) {
      return F.NIL;
    }
    final IASTAppendable sums = F.PlusAlloc(((IAST) powers).argSize());
    for (IExpr term : (IAST) powers) {
      // the powers of phi and psi with the same exponent aren't combined before they are numbers
      final IExpr number = engine.evaluate(indexBases(term, k, phi, psi, engine));
      final IExpr sum = engine.evalQuiet(F.Sum(number, F.list(k, from, F.CInfinity)));
      if (!sum.isFreeAST(S.Sum) || !sum.isSpecialsFree()) {
        return F.NIL;
      }
      sums.append(sum);
    }
    return engine.evalQuiet(F.Simplify(sums));
  }

  /** The largest number of products of powers {@link #seriesInElementaryTerms} sums. */
  private static final int MAX_BINET_TERMS = 16;

  /**
   * A product with <code>phi^(a*k+b)</code> and <code>psi^(c*k+d)</code> as
   * <code>phi^b*psi^d*(phi^a*psi^c)^k</code> for the integer <code>k</code>, with the numbers
   * <code>phi == (1+Sqrt(5))/2</code> and <code>psi == (1-Sqrt(5))/2</code>.
   */
  private static IExpr indexBases(IExpr term, ISymbol k, ISymbol phi, ISymbol psi,
      EvalEngine engine) {
    IExpr base = F.C1;
    final IASTAppendable rest = F.TimesAlloc(4);
    for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
      if (factor.isPower() && (factor.base().equals(phi) || factor.base().equals(psi))) {
        final IExpr number = F.Times(F.C1D2,
            factor.base().equals(phi) ? F.Plus(F.C1, F.CSqrt5) : F.Subtract(F.C1, F.CSqrt5));
        final IExpr[] linear = engine.evaluate(F.Expand(factor.exponent())).linear(k);
        base = F.Times(base, F.Power(number, linear[1]));
        rest.append(F.Power(number, linear[0]));
      } else {
        rest.append(factor);
      }
    }
    rest.append(F.Power(engine.evaluate(F.RootReduce(base)), k));
    return rest;
  }

  /** The largest order of the recurrence {@link #cFiniteSeries} works with. */
  private static final int MAX_C_FINITE_ORDER = 64;

  /**
   * The generating function <code>Sum(c*t(k)*z^k, {k, from, Infinity})</code> of a product
   * <code>t(k)</code> of powers of <code>Fibonacci(a*k+b)</code>, <code>LucasL(a*k+b)</code> and
   * of polynomials in <code>k</code> with rational coefficients, times powers <code>z^k</code>.
   * <code>t</code> satisfies a linear recurrence with constant coefficients whose order is at most
   * the product of the orders of its factors (<code>m+1</code> for the <code>m</code>-th power of a
   * Fibonacci or Lucas factor, <code>d+1</code> for a polynomial of degree <code>d</code>), so twice
   * that many terms determine its minimal recurrence by the Berlekamp-Massey algorithm, and the
   * sum is <code>z^from*P(z)/Q(z)</code>. A numeric <code>z</code> has to be inside the radius of
   * convergence, the smallest modulus of a root of <code>Q</code>.
   *
   * @return {@link F#NIL} if the summand has another form, or has no Fibonacci or Lucas factor
   */
  private static IExpr cFiniteSeries(IExpr expr, ISymbol k, IInteger from, EvalEngine engine) {
    if (!expr.isTimes()) {
      return F.NIL;
    }
    final IASTAppendable constant = F.TimesAlloc(2);
    final IASTAppendable z = F.TimesAlloc(2);
    final IASTAppendable sequence = F.TimesAlloc(2);
    long order = 1L;
    boolean fibonacci = false;
    for (IExpr factor : (IAST) expr) {
      if (factor.isFree(k)) {
        constant.append(factor);
        continue;
      }
      IExpr base = factor;
      int m = 1;
      if (factor.isPower() && factor.exponent().isInteger() && factor.exponent().isPositive()) {
        base = factor.base();
        m = factor.exponent().toIntDefault();
      } else if (factor.isPower() && factor.base().isFree(k)) {
        IExpr[] linear = factor.exponent().linear(k);
        if (linear == null) {
          return F.NIL;
        }
        // b^(c+a*k) = b^c*(b^a)^k for integer k
        if (!linear[0].isZero()) {
          constant.append(F.Power(factor.base(), linear[0]));
        }
        z.append(F.Power(factor.base(), linear[1]));
        continue;
      }
      long factorOrder;
      if ((base.isAST(S.Fibonacci, 2) || base.isAST(S.LucasL, 2)) && isIntegerLinear(base.first(), k)) {
        fibonacci = true;
        factorOrder = m + 1L;
      } else if (base.isPolynomial(F.list(k)) && isRationalPolynomial(base, k, engine)) {
        int degree = engine.evaluate(F.Exponent(base, k)).toIntDefault();
        if (degree < 0) {
          return F.NIL;
        }
        factorOrder = (long) degree * m + 1L;
      } else {
        return F.NIL;
      }
      order *= factorOrder;
      if (order > MAX_C_FINITE_ORDER || m > MAX_C_FINITE_ORDER) {
        return F.NIL;
      }
      sequence.append(factor);
    }
    if (!fibonacci || z.argSize() == 0) {
      return F.NIL;
    }
    final IExpr zValue = engine.evaluate(z.oneIdentity1());
    final IExpr t = sequence.oneIdentity1();
    if (zValue.isZero()) {
      // 0^0 == 1 in the first term of a power series, every other term vanishes
      if (from.isNegative()) {
        return F.NIL;
      }
      return from.isZero() ? engine.evaluate(F.Times(constant.oneIdentity1(), F.subst(t, k, F.C0)))
          : F.C0;
    }
    final int termCount = 2 * (int) order;
    final IRational[] terms = new IRational[termCount];
    for (int i = 0; i < termCount; i++) {
      IExpr value = engine.evaluate(F.subst(t, k, from.add(F.ZZ(i))));
      if (!value.isRational()) {
        return F.NIL;
      }
      terms[i] = (IRational) value;
    }
    // t(n) + c(1)*t(n-1) + ... + c(L)*t(n-L) == 0
    final IRational[] c = berlekampMassey(terms);
    final int length = c.length - 1;
    if (length == 0) {
      // t vanishes
      return F.C0;
    }
    final ISymbol w = F.Dummy("w");
    final IASTAppendable q = F.PlusAlloc(length + 1);
    final IASTAppendable p = F.PlusAlloc(length);
    for (int i = 0; i <= length; i++) {
      q.append(F.Times(c[i], F.Power(w, F.ZZ(i))));
    }
    for (int i = 0; i < length; i++) {
      // coefficient of w^i in (t(from) + t(from+1)*w + ...)*Q(w)
      IRational sum = F.C0;
      for (int j = 0; j <= i; j++) {
        sum = sum.add(c[j].multiply(terms[i - j]));
      }
      p.append(F.Times(sum, F.Power(w, F.ZZ(i))));
    }
    if (zValue.isNumericFunction()) {
      try {
        double modulus = engine.evaluate(F.N(F.Abs(zValue))).evalf();
        IExpr roots = engine.evaluate(F.NRoots(F.Equal(q, F.C0), w));
        double radius = Double.POSITIVE_INFINITY;
        for (IExpr root : roots.isOr() ? (IAST) roots : F.list(roots)) {
          if (!root.isAST(S.Equal, 3)) {
            return F.NIL;
          }
          radius = Math.min(radius, engine.evaluate(F.N(F.Abs(root.second()))).evalf());
        }
        if (!(modulus < radius * (1.0 - 1.0e-12))) {
          return F.NIL;
        }
      } catch (ArgumentTypeException ate) {
        return F.NIL;
      }
    }
    IExpr gf = F.Times(constant.oneIdentity1(), F.Power(w, from), p.oneIdentity1(),
        F.Power(q.oneIdentity1(), F.CN1));
    return engine.evaluate(F.Together(F.subst(gf, w, zValue)));
  }

  /** Test if <code>arg</code> is <code>a*k+b</code> with integers <code>a</code> and <code>b</code>. */
  private static boolean isIntegerLinear(IExpr arg, ISymbol k) {
    IExpr[] linear = arg.linear(k);
    return linear != null && linear[0].isInteger() && linear[1].isInteger();
  }

  /** Test if the polynomial <code>poly</code> in <code>k</code> has rational coefficients. */
  private static boolean isRationalPolynomial(IExpr poly, ISymbol k, EvalEngine engine) {
    IExpr coefficients = engine.evaluate(F.CoefficientList(poly, k));
    return coefficients.isList() && ((IAST) coefficients).forAll(IExpr::isRational);
  }

  /**
   * The minimal connection polynomial <code>{1, c(1), ..., c(L)}</code> of <code>s</code>:
   * <code>s(n) + c(1)*s(n-1) + ... + c(L)*s(n-L) == 0</code> for <code>L &lt;= n &lt;
   * s.length</code>. It is the minimal recurrence of every sequence of order at most
   * <code>s.length/2</code> which starts with <code>s</code>.
   */
  private static IRational[] berlekampMassey(IRational[] s) {
    IRational[] c = {F.C1};
    IRational[] b = {F.C1};
    int length = 0;
    int shift = 1;
    IRational lastDiscrepancy = F.C1;
    for (int n = 0; n < s.length; n++) {
      IRational d = s[n];
      for (int i = 1; i <= length; i++) {
        d = d.add(c[i].multiply(s[n - i]));
      }
      if (d.isZero()) {
        shift++;
        continue;
      }
      IRational factor = d.divideBy(lastDiscrepancy);
      IRational[] next = new IRational[Math.max(c.length, b.length + shift)];
      for (int i = 0; i < next.length; i++) {
        IRational value = i < c.length ? c[i] : F.C0;
        if (i >= shift && i - shift < b.length) {
          value = value.subtract(factor.multiply(b[i - shift]));
        }
        next[i] = value;
      }
      if (2 * length <= n) {
        b = c;
        length = n + 1 - length;
        lastDiscrepancy = d;
        shift = 1;
      } else {
        shift++;
      }
      c = next;
    }
    IRational[] result = new IRational[length + 1];
    for (int i = 0; i <= length; i++) {
      result[i] = i < c.length ? c[i] : F.C0;
    }
    return result;
  }

  /**
   * Evaluate the definite sum: <code>Sum(arg1, {var, from, Infinity})</code>
   *
   * @param expr the first argument of the <code>Sum()</code> function.
   * @param iterator the current iterator definition for which the Sum should be evaluated
   * @param list constructed as <code>{Symbol: var, Integer: from, Symbol: to}</code>
   * @param engine the evaluation engine
   * @return
   */
  private static IExpr definiteSumInfinity(final IExpr expr, final IIterator<IExpr> iterator,
      IAST list, EvalEngine engine) {
    final ISymbol var = iterator.getVariable();
    final IExpr from = iterator.getLowerLimit();
    final IExpr to = iterator.getUpperLimit();

    if (expr.isZero()) {
      return F.C0;
    }
    final IExpr linearExponents = expandedExponents(expr, var, engine);
    if (linearExponents.isPresent()) {
      return definiteSumInfinity(linearExponents, iterator, list, engine);
    }
    if (to.isInfinity() && !from.isInteger() && !from.isNumericFunction(true)) {
      // the series from 0 without the terms before a symbolic lower limit
      final IExpr before =
          exponentialPartialSum(expr, var, F.C0, engine.evaluate(F.Plus(F.CN1, from)), engine);
      if (before.isPresent()) {
        final IExpr series = engine.evaluateNIL(F.Sum(expr, F.list(var, F.C0, to)));
        if (series.isPresent() && series.isFreeAST(S.Sum)) {
          return engine.evaluate(F.Subtract(series, before));
        }
      }
    }
    if (to.isInfinity() && from.isInteger() && !from.isNegative()
        && SumStructured.isDivergentCentralBinomial(expr, var, engine)) {
      // Sum does not converge.
      return Errors.printMessage(S.Sum, "div", F.List(), engine);
    }
    if (to.isInfinity() && (from.isInteger() || from.isNegativeInfinity())) {
      IExpr structured = SumStructured.sum(expr, var, from, engine);
      if (structured.isPresent()) {
        return structured;
      }
    }
    if (to.isInfinity() && from.isInteger() && !from.isNegative()) {
      IExpr exponential = polynomialExponentialSeries(expr, var, (IInteger) from, engine);
      if (exponential.isPresent()) {
        return exponential;
      }
    }
    if (to.isInfinity() && from.isInteger()) {
      if (from.isZero()) {
        IExpr catalan = catalanSeries(expr, var, engine);
        if (catalan.isPresent()) {
          return catalan;
        }
      }
      IExpr cFinite = cFiniteSeries(expr, var, (IInteger) from, engine);
      if (cFinite.isPresent()) {
        return cFinite;
      }
      IExpr elementary = seriesInElementaryTerms(expr, var, (IInteger) from, engine);
      if (elementary.isPresent()) {
        return elementary;
      }
    }
    if (to.isInfinity() && expr.isPower() && expr.base().equals(var)
        && expr.exponent().isNumber()
        && engine.evalTrue(F.GreaterEqual(F.Re(expr.exponent()), F.CN1))) {
      // k^s with Re(s) >= -1
      return Errors.printMessage(S.Sum, "div", F.List(), engine);
    }
    if (from.isInteger() && !from.isOne() && (!((IInteger) from).isGT(F.C1)
        || poleOnRange(expr, var, C1, from.minus(F.C1), engine).isNIL())) {
      // a pole before from: both sums of the shifted range would be infinite
      IExpr subSum = engine.evaluateNIL(F.Sum(expr, F.list(var, C1, to)));
      if (subSum.isPresent() && to.isInfinity() && !from.isNegative()
          && hasHypergeometricFunction(subSum)) {
        // the parameters depend on the lower limit
        IExpr hyper = hypergeometricSeries(expr, var, from, engine);
        if (hyper.isPresent()) {
          return hyper;
        }
      }
      if (subSum.isPresent()) {
        if (S.Less.ofQ(engine, from, C1)) {
          IExpr subSum2 = engine.evaluateNIL(F.Sum(expr, F.list(var, from, C0)));
          if (subSum2.isPresent()) {
            subSum2 = subSum2.plus(subSum);
            if (subSum2.isPlus()) {
              // the head terms may cancel against a term of the sum from 1:
              // I*z - I*(z - ArcTan(z)) is I*ArcTan(z); only products are distributed, a power
              // of a sum would be multiplied out
              if (subSum2.leafCount() <= MAX_SPLIT_EXPAND_LEAVES && !subSum2.has(
                  e -> e.isPower() && e.base().isPlus() && e.exponent().isInteger()
                      && !e.exponent().isMinusOne(),
                  true)) {
                IExpr expanded = engine.evaluate(F.Expand(subSum2));
                if (!expanded.isPlus() && expanded.leafCount() < subSum2.leafCount()) {
                  return expanded;
                }
              }
              return AlgebraUtil.togetherExpr(subSum2, engine);
            }
            return subSum2;
          }
          return F.NIL;
        }
        if (from.greater(F.C1).isTrue()) {
          IExpr difference = engine
              .evaluate(F.Subtract(subSum, F.Sum(expr, F.list(var, C1, from.minus(F.C1)))));
          if (difference.isPlus()) {
            // c*(u+v) - r as one fraction, if that's shorter
            IExpr together = AlgebraUtil.togetherExpr(difference, engine);
            if (together.isPresent() && together.leafCount() < difference.leafCount()) {
              return together;
            }
          }
          return difference;
        }
      }
    }
    if (from.isOne()) {
      boolean[] divergentPrimes = new boolean[1];
      IExpr primeZeta = primeZetaSeries(expr, var, divergentPrimes, engine);
      if (primeZeta.isPresent()) {
        return primeZeta;
      }
      if (divergentPrimes[0]) {
        return Errors.printMessage(S.Sum, "div", F.List(), engine);
      }
      // an arithmetic function over n^s: its Dirichlet generating function
      IExpr dirichlet = dirichletSeries(expr, var, engine);
      if (dirichlet.isPresent()) {
        return dirichlet;
      }
    }
    // rational summand over [from, Infinity) -> PolyGamma closed form
    IExpr rational = rationalSum(expr, var, from, to, engine);
    if (rational.isPresent()) {
      return rational;
    }
    // (-1)^k times a rational summand -> PolyGamma and Hurwitz Zeta differences
    boolean[] divergent = new boolean[1];
    IExpr alternating = alternatingRationalSum(expr, var, from, divergent, engine);
    if (alternating.isPresent()) {
      return alternating;
    }
    if (divergent[0]) {
      // Sum::div is printed already
      return F.NIL;
    }
    if (from.isInteger()) {
      // r^k times a rational function with integer-shifted poles -> Log and PolyLog
      IExpr polyLog = geometricRationalSeries(expr, var, (IInteger) from, engine);
      if (polyLog.isPresent()) {
        return polyLog;
      }
    }
    if (to.isInfinity() && from.isInteger()) {
      // the hypergeometric form needs the roots of the polynomial, the rational value doesn't
      IExpr value = polynomialTimesPowerSum(expr, var, (IInteger) from, true, engine);
      if (value.isPresent()) {
        return value;
      }
    }
    // hypergeometric summand over [from, Infinity) -> HypergeometricPFQ closed form. Used as a last
    // resort so that summands handled by the rules/reduction above keep their established form.
    if (from.isInteger() && !from.isNegative()) {
      IExpr hyper = SumHypergeometric.sumToInfinity(expr, var, from, engine);
      if (hyper.isPresent()) {
        return hyper;
      }
    }
    if (to.isInfinity() && from.isInteger()) {
      IExpr known = SumSeries.sum(expr, var, from, engine);
      if (known.isPresent()) {
        return known;
      }
    }
    if (from.isInteger()) {
      // a polynomial times r^k, which the hypergeometric closed form leaves for a ratio like
      // 999/1000
      IExpr geometric = polynomialTimesPowerSum(expr, var, (IInteger) from, false, engine);
      if (geometric.isPresent()) {
        return geometric;
      }
      if (isRationalFunction(expr, var, engine)) {
        // a denominator with irreducible factors: residues at its roots, 1/(k^2+1)
        return TimeLimits.callOrNil(engine,
            () -> partialFractionRangeSum(expr, var, (IInteger) from, F.CInfinity, engine),
            org.matheclipse.core.basic.MachineProfile.millis(SYMBOLIC_BOUND_MILLIS));
      }
    }
    if (to.isInfinity()) {
      // b^(e0 + e1*k) == b^e0*(b^e1)^k for the integer index k
      IExpr powers = indexPowers(expr, var, engine);
      if (powers.isPresent()) {
        IExpr sum = engine.evaluateNIL(F.Sum(powers, F.list(var, from, to)));
        if (sum.isPresent() && sum.isFreeAST(S.Sum)) {
          return sum;
        }
      }
    }
    if (to.isInfinity()) {
      final IExpr sum = withoutConstantPower(expr, var, from, engine);
      if (sum.isPresent()) {
        return sum;
      }
    }
    if (to.isInfinity() && from.isInteger() && !from.isNegative() && !engine.isNumericMode()) {
      IExpr hyper = SumHypergeometric.hypergeometricFunction(expr, var, from, engine);
      if (hyper.isPresent()) {
        return hyper;
      }
    }
    // a message nobody hears isn't worth the test: in quiet mode no Check sees it. In numeric mode
    // (NSum, N(Expectation(...))) the symbolic limits of the test changed the precision of the
    // numeric result
    if (Errors.isHeard(S.Sum, "div", engine) && !engine.isNumericMode()
        && isDivergentSeries(expr, var, engine)) {
      // Sum does not converge.
      Errors.printMessage(S.Sum, "div", F.List(), engine);
    }
    return F.NIL;
  }

  /**
   * <code>Sum(term, {var, from, Infinity})</code> for a hypergeometric <code>term</code>, in
   * elementary functions if they are known, or as a hypergeometric function.
   *
   * @return {@link F#NIL} if the term isn't hypergeometric or the series isn't known to converge
   */
  static @AllowNIL IExpr hypergeometricSeries(IExpr term, ISymbol var, IExpr from,
      EvalEngine engine) {
    final IExpr closed = SumHypergeometric.sumToInfinity(term, var, from, engine);
    return closed.isPresent() ? closed
        : SumHypergeometric.hypergeometricFunction(term, var, from, engine);
  }

  /** Test for a generalized hypergeometric function in <code>expr</code>. */
  private static boolean hasHypergeometricFunction(IExpr expr) {
    return expr.has(
        x -> x.isFunctionID(ID.HypergeometricPFQ, ID.Hypergeometric1F1, ID.Hypergeometric2F1),
        true);
  }

  /** The largest pole order of a partial fraction in {@link #geometricRationalSeries}. */
  private static final int MAX_POLYLOG_ORDER = 8;

  /** The largest number of terms subtracted below the lower limit in a partial fraction. */
  private static final int MAX_POLYLOG_HEAD = 100;

  /**
   * <code>Sum(c*r^k*R(k), {k, from, Infinity})</code> for a product <code>r^k</code> of powers
   * whose exponents are linear in <code>k</code> and a rational function <code>R</code> whose
   * denominator splits into factors <code>(k+a)^m</code> with integers <code>a</code>, all poles
   * below the range. Every partial fraction <code>A/(k+a)^m</code> sums to
   * <code>A*r^(-a)*(PolyLog(m, r) - Sum(r^j/j^m, {j, 1, from+a-1}))</code>, and a polynomial part
   * of <code>R</code> is summed by itself.
   *
   * @return {@link F#NIL} if the summand has another form, or <code>r</code> is a number outside
   *         the unit disk
   */
  private static @AllowNIL IExpr geometricRationalSeries(IExpr expr, ISymbol k, IInteger from,
      EvalEngine engine) {
    IExpr r = F.C1;
    boolean exponential = false;
    IASTAppendable rational = F.TimesAlloc(2);
    for (IExpr factor : expr.isTimes() ? (IAST) expr : F.List(expr)) {
      if (factor.isPower() && factor.base().isFree(k) && !factor.exponent().isFree(k)) {
        IExpr[] linear = factor.exponent().linear(k);
        if (linear == null) {
          return F.NIL;
        }
        // b^(e0 + e1*k) == b^e0*(b^e1)^k
        exponential = true;
        r = F.Times(r, F.Power(factor.base(), linear[1]));
        if (!linear[0].isZero()) {
          rational.append(F.Power(factor.base(), linear[0]));
        }
      } else {
        rational.append(factor);
      }
    }
    if (!exponential) {
      return F.NIL;
    }
    r = engine.evaluate(r);
    if (r.isOne() || !r.isFree(k)) {
      return F.NIL;
    }
    if (r.isNumericFunction(true)
        && !engine.evalTrue(F.Less(F.Abs(r), F.C1))) {
      return F.NIL;
    }
    IExpr rationalPart = engine.evaluate(F.Together(rational.oneIdentity1()));
    IExpr numerator = engine.evaluate(F.Numerator(rationalPart));
    IExpr denominator = engine.evaluate(F.Denominator(rationalPart));
    if (denominator.isFree(k) || !numerator.isPolynomial(F.list(k))
        || !denominator.isPolynomial(F.list(k))) {
      return F.NIL;
    }
    IExpr quotientRemainder =
        engine.evaluate(F.PolynomialQuotientRemainder(numerator, denominator, k));
    if (!quotientRemainder.isList2()) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(8);
    IExpr polynomial = quotientRemainder.first();
    if (!polynomial.isZero()) {
      IExpr polynomialSum = engine.evaluateNIL(
          F.Sum(F.Times(polynomial, F.Power(r, k)), F.list(k, from, F.CInfinity)));
      if (polynomialSum.isNIL() || !polynomialSum.isFreeAST(S.Sum)) {
        return F.NIL;
      }
      sum.append(polynomialSum);
    }
    IExpr partialFractions = engine.evaluate(
        F.Apart(F.Divide(quotientRemainder.second(), denominator), k));
    for (IExpr part : partialFractions.isPlus() ? (IAST) partialFractions
        : F.List(partialFractions)) {
      IExpr[] shape = linearDenominatorPower(part, k, engine);
      if (shape == null || !shape[1].isInteger()) {
        return F.NIL;
      }
      int m = shape[2].toIntDefault();
      // the first index of Sum(r^j/j^m, j) is from + a, which has to be past the pole at 0
      IInteger first = from.add((IInteger) shape[1]);
      if (m < 1 || m > MAX_POLYLOG_ORDER || !first.isPositive()
          || first.isGT(F.ZZ(MAX_POLYLOG_HEAD))) {
        return F.NIL;
      }
      IASTAppendable head = F.PlusAlloc(first.toIntDefault());
      for (int j = 1; j < first.toIntDefault(); j++) {
        head.append(F.Times(F.Power(r, F.ZZ(j)), F.Power(F.ZZ(j), F.ZZ(-m))));
      }
      sum.append(F.Times(shape[0], F.Power(r, F.Negate(shape[1])),
          F.Subtract(F.PolyLog(shape[2], r), head.oneIdentity0())));
    }
    IExpr result = engine.evaluate(sum.oneIdentity0());
    // one denominator, unless that more than doubles the size
    IExpr together = engine.evaluate(F.Together(result));
    return together.leafCount() <= 2 * result.leafCount() ? together : result;
  }

  /** The time budget of each limit of {@link #isDivergentSeries}. */
  private static final long DIVERGENCE_TEST_MILLIS = 1_000L;

  /**
   * Whether the series of the summand <code>f</code> without parameters diverges by the term test
   * (<code>f</code> doesn't tend to 0) or the ratio test (<code>Abs(f(k+1)/f(k))</code> tends to a
   * number &gt; 1): <code>Sum(k!*3^k/k^k, {k, 1, Infinity})</code> with the ratio 3/E.
   */
  private static boolean isDivergentSeries(IExpr f, ISymbol k, EvalEngine engine) {
    if (!new VariablesSet(f).getVarList().forAll(v -> v.equals(k))) {
      return false;
    }
    final long millis = org.matheclipse.core.basic.MachineProfile.millis(DIVERGENCE_TEST_MILLIS);
    IExpr term = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Limit(f, F.Rule(k, F.CInfinity))), millis);
    if (term.isPresent() && (term.isDirectedInfinity()
        || (term.isNumericFunction() && !engine.evalQuiet(F.PossibleZeroQ(term)).isTrue()))) {
      return true;
    }
    IExpr ratio = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(
            F.Limit(F.Abs(F.Divide(F.subst(f, k, F.Plus(k, F.C1)), f)), F.Rule(k, F.CInfinity))),
        millis);
    if (ratio.isPresent() && (ratio.isInfinity()
        || (ratio.isRealResult() && engine.evalTrue(F.Greater(ratio, F.C1))))) {
      return true;
    }
    // Sin(k)^2/k is 1/(2*k)-Cos(2*k)/(2*k)
    return TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.binaryAST2(S.SumConvergence, f, k)), millis).isFalse();
  }

  /**
   * <code>Sum(c/Prime(k)^s, {k, 1, Infinity})</code> as <code>c*PrimeZetaP(s)</code>, for a number
   * <code>s</code> with <code>Re(s) &gt; 1</code> or a symbolic <code>s</code>.
   *
   * @param divergent <code>divergent[0]</code> is set to <code>true</code> for a real number
   *        <code>s &lt;= 1</code>
   * @return {@link F#NIL} if the summand doesn't have this form or the series doesn't converge
   */
  private static @AllowNIL IExpr primeZetaSeries(IExpr expr, ISymbol k, boolean[] divergent,
      EvalEngine engine) {
    IAST factors = expr.isTimes() ? (IAST) expr : F.List(expr);
    IASTAppendable constant = F.TimesAlloc(factors.argSize());
    IExpr s = F.NIL;
    for (IExpr factor : factors) {
      if (factor.isFree(k, true)) {
        constant.append(factor);
      } else if (s.isNIL() && factor.isPower() && factor.base().isAST(S.Prime, 2)
          && factor.base().first().equals(k) && factor.exponent().isFree(k, true)) {
        s = engine.evaluate(F.Negate(factor.exponent()));
      } else {
        return F.NIL;
      }
    }
    if (s.isNIL() || (s.isNumber() ? !engine.evalTrue(F.Greater(F.Re(s), F.C1))
        : engine.evalQuiet(F.Greater(F.Re(s), F.C1)).isFalse())) {
      divergent[0] = s.isPresent() && s.isReal() && !constant.oneIdentity1().isZero();
      return F.NIL;
    }
    return engine.evaluate(F.Times(constant.oneIdentity1(), F.unaryAST1(S.PrimeZetaP, s)));
  }

  /**
   * <code>Sum(c*f(n)/n^s, {n, 1, Infinity})</code> for an arithmetic function <code>f</code> as its
   * Dirichlet generating function: <code>DivisorSigma(k, n)</code> gives
   * <code>Zeta(s)*Zeta(s-k)</code>, <code>EulerPhi(n)</code> <code>Zeta(s-1)/Zeta(s)</code>,
   * <code>MoebiusMu(n)</code> <code>1/Zeta(s)</code>, <code>LiouvilleLambda(n)</code>
   * <code>Zeta(2*s)/Zeta(s)</code>, <code>MoebiusMu(n)^2</code> and <code>Abs(MoebiusMu(n))</code>
   * <code>Zeta(s)/Zeta(2*s)</code>, <code>2^PrimeNu(n)</code> <code>Zeta(s)^2/Zeta(2*s)</code>,
   * <code>DivisorSigma(a, n)*DivisorSigma(b, n)</code>
   * <code>Zeta(s)*Zeta(s-a)*Zeta(s-b)*Zeta(s-a-b)/Zeta(2*s-a-b)</code>,
   * <code>MangoldtLambda(n)</code> <code>-Zeta'(s)/Zeta(s)</code> and <code>PrimeNu(n)</code>
   * <code>Zeta(s)*PrimeZetaP(s)</code>. For a number <code>s</code> whose real part is beyond the
   * abscissa of absolute convergence, a symbolic <code>s</code>, and the conditionally convergent
   * <code>s == 1</code> of <code>MoebiusMu</code> and <code>LiouvilleLambda</code> (the sums are
   * <code>0</code>).
   *
   * @return {@link F#NIL} if the summand doesn't have this form or the series doesn't converge
   */
  private static IExpr dirichletSeries(IExpr expr, ISymbol n, EvalEngine engine) {
    IAST factors = expr.isTimes() ? (IAST) expr : F.List(expr);
    IASTAppendable constant = F.TimesAlloc(factors.argSize());
    IExpr s = F.C0;
    IExpr arithmetic = F.NIL;
    IExpr secondDivisorSigma = F.NIL;
    final IExpr sign = F.Power(F.CN1, n);
    final boolean isAlternatingLogarithm = factors.contains(sign) && factors.contains(F.Log(n));
    for (IExpr factor : factors) {
      if (factor.isFree(n, true)) {
        constant.append(factor);
      } else if (factor.equals(n)) {
        s = engine.evaluate(F.Subtract(s, F.C1));
      } else if (factor.isPower() && factor.base().equals(n) && factor.exponent().isFree(n, true)) {
        s = engine.evaluate(F.Subtract(s, factor.exponent()));
      } else if (isAlternatingLogarithm && factor.equals(sign)) {
        continue;
      } else if (arithmetic.isNIL()) {
        arithmetic = factor;
      } else if (secondDivisorSigma.isNIL() && isDivisorSigma(arithmetic, n)
          && isDivisorSigma(factor, n)) {
        secondDivisorSigma = factor;
      } else {
        return F.NIL;
      }
    }
    if (arithmetic.isPower() && arithmetic.exponent().isNumEqualInteger(F.C2)
        && isDivisorSigma(arithmetic.base(), n)) {
      arithmetic = arithmetic.base();
      secondDivisorSigma = arithmetic;
    }
    if (arithmetic.isNIL() || s.isZero() || s.isDirectedInfinity()) {
      return F.NIL;
    }
    IExpr generating;
    IExpr abscissa = F.C1;
    boolean conditionalAtOne = false;
    final IExpr logarithm = arithmetic.isPower() ? arithmetic.base() : arithmetic;
    if (isAlternatingLogarithm) {
      if (!arithmetic.isLog()) {
        return F.NIL;
      }
      // the derivative of (2^(1-s)-1)*Zeta(s), which has a removable singularity at 1
      final IExpr power = F.Power(F.C2, F.Subtract(F.C1, s));
      generating = s.isOne()
          ? F.Subtract(F.Times(S.EulerGamma, F.Log(F.C2)), F.Times(F.C1D2, F.Sqr(F.Log(F.C2))))
          : F.Plus(F.Times(F.Log(F.C2), power, F.Zeta(s)),
              F.Times(F.Subtract(F.C1, power), F.unaryAST1(
                  F.unaryAST1(F.unaryAST1(S.Derivative, F.C1), S.Zeta), s)));
      abscissa = F.C0;
    } else if (logarithm.equals(F.Log(n)) && (arithmetic.isLog() || arithmetic.exponent().isInteger()
        && arithmetic.exponent().isPositive())) {
      // the derivatives of 1/n^s
      final IExpr m = arithmetic.isLog() ? F.C1 : arithmetic.exponent();
      generating = F.Times(F.Power(F.CN1, m), F.unaryAST1(
          F.unaryAST1(F.unaryAST1(S.Derivative, m), S.Zeta), s));
    } else if (arithmetic.equals(F.Power(F.CN1, n))) {
      generating =
          F.Times(F.Subtract(F.Power(F.C2, F.Subtract(F.C1, s)), F.C1), F.Zeta(s));
      abscissa = F.C0;
      if (s.isOne()) {
        return F.NIL;
      }
    } else if (secondDivisorSigma.isPresent()) {
      // Ramanujan's formula
      final IExpr a = arithmetic.first();
      final IExpr b = secondDivisorSigma.first();
      final IExpr shifted = engine.evaluate(F.Subtract(s, F.Plus(a, b)));
      generating = F.Times(F.Zeta(s), F.Zeta(F.Subtract(s, a)), F.Zeta(F.Subtract(s, b)),
          F.Zeta(shifted), F.Power(F.Zeta(F.Plus(s, shifted)), F.CN1));
      abscissa = F.Plus(F.C1, F.Max(F.C0, F.Re(a)), F.Max(F.C0, F.Re(b)));
    } else if (isDivisorSigma(arithmetic, n)) {
      IExpr k = arithmetic.first();
      generating = F.Times(F.Zeta(s), F.Zeta(F.Subtract(s, k)));
      abscissa = F.Plus(F.C1, F.Max(F.C0, F.Re(k)));
    } else if (arithmetic.isAST(S.EulerPhi, 2) && arithmetic.first().equals(n)) {
      generating = F.Divide(F.Zeta(F.Subtract(s, F.C1)), F.Zeta(s));
      abscissa = F.C2;
    } else if (arithmetic.isAST(S.MoebiusMu, 2) && arithmetic.first().equals(n)) {
      generating = F.Power(F.Zeta(s), F.CN1);
      conditionalAtOne = true;
    } else if (arithmetic.isAST(S.LiouvilleLambda, 2) && arithmetic.first().equals(n)) {
      generating = F.Divide(F.Zeta(F.Times(F.C2, s)), F.Zeta(s));
      conditionalAtOne = true;
    } else if (arithmetic.isAST(S.MangoldtLambda, 2) && arithmetic.first().equals(n)) {
      // -Zeta'(s)/Zeta(s), the logarithmic derivative of the Euler product
      generating = F.Negate(F.Divide(
          F.unaryAST1(F.unaryAST1(F.unaryAST1(S.Derivative, F.C1), S.Zeta), s), F.Zeta(s)));
    } else if (arithmetic.isAST(S.PrimeNu, 2) && arithmetic.first().equals(n)) {
      // the number of distinct prime factors: Zeta(s) times the prime zeta function
      generating = F.Times(F.Zeta(s), F.unaryAST1(S.PrimeZetaP, s));
    } else if ((arithmetic.isAST(S.Abs, 2) && arithmetic.first().isAST(S.MoebiusMu, 2)
        && arithmetic.first().first().equals(n))
        || (arithmetic.isEvenIntegerPower() && arithmetic.exponent().isPositive()
            && arithmetic.base().isAST(S.MoebiusMu, 2) && arithmetic.base().first().equals(n))) {
      generating = F.Divide(F.Zeta(s), F.Zeta(F.Times(F.C2, s)));
    } else if (arithmetic.isPower() && arithmetic.base().equals(F.C2)
        && arithmetic.exponent().isAST(S.PrimeNu, 2) && arithmetic.exponent().first().equals(n)) {
      // the number of the squarefree divisors
      generating = F.Divide(F.Sqr(F.Zeta(s)), F.Zeta(F.Times(F.C2, s)));
    } else if (arithmetic.isAST(S.SquaresR, 3) && arithmetic.second().equals(n)
        && arithmetic.first().equals(F.C2)) {
      // 4*Zeta(s)*(1-1/3^s+1/5^s-...)
      generating = F.Times(F.C4, F.Zeta(s), dirichletBeta(s));
    } else if (arithmetic.isAST(S.SquaresR, 3) && arithmetic.second().equals(n)
        && arithmetic.first().equals(F.C4)) {
      // the number is 8 times the sum of the divisors which aren't multiples of 4
      generating = F.Times(F.C8, F.Subtract(F.C1, F.Power(F.C4, F.Subtract(F.C1, s))), F.Zeta(s),
          F.Zeta(F.Subtract(s, F.C1)));
      abscissa = F.C2;
    } else {
      return F.NIL;
    }
    if (conditionalAtOne && s.isOne()) {
      // the prime number theorem
      return F.C0;
    }
    if (s.isNumber() ? !engine.evalTrue(F.Greater(F.Re(s), abscissa))
        : engine.evalQuiet(F.Greater(F.Re(s), abscissa)).isFalse()) {
      // a symbolic exponent gives the generating function where the series converges
      return F.NIL;
    }
    return engine.evaluate(F.Times(constant.oneIdentity1(), generating));
  }

  /** The largest exponent for which {@link #dirichletBeta} is written with an Euler number. */
  private static final int MAX_BETA_VALUE = 100;

  /** <code>1-1/3^s+1/5^s-1/7^s+...</code>. */
  private static IExpr dirichletBeta(IExpr s) {
    if (s.equals(F.C2)) {
      return S.Catalan;
    }
    final int n = s.toIntDefault();
    if (n > 0 && n <= MAX_BETA_VALUE && n % 2 == 1) {
      // Abs(EulerE(n-1))*Pi^n/(2^(n+1)*(n-1)!)
      return F.Times(F.Abs(F.EulerE(F.ZZ(n - 1))), F.Power(S.Pi, s),
          F.Power(F.Times(F.Power(F.C2, F.ZZ(n + 1)), F.Factorial(F.ZZ(n - 1))), F.CN1));
    }
    return F.Times(F.Power(F.C4, F.Negate(s)),
        F.Subtract(F.Zeta(s, F.C1D4), F.Zeta(s, F.QQ(3, 4))));
  }

  /** Test for <code>DivisorSigma(k, n)</code> with a <code>k</code> free of <code>n</code>. */
  private static boolean isDivisorSigma(IExpr expr, IExpr n) {
    return expr.isAST(S.DivisorSigma, 3) && expr.second().equals(n)
        && expr.first().isFree(n, true);
  }

  /**
   * <code>Sum(g(k)*(Zeta(a*k+b)-1), {k, from, Infinity})</code> with integers <code>a &gt; 0</code>
   * and <code>a*from+b &gt; 1</code>: it is the double sum of <code>g(k)/m^(a*k+b)</code> over
   * <code>m &gt;= 2</code> and <code>k</code>, and the sum over <code>k</code> is done first. For a
   * polynomial or a number to the power of <code>k</code> as <code>g(k)</code> it is a rational
   * function of <code>m</code>, for <code>1/(k+j)</code> it has logarithms.
   *
   * <p>
   * With logarithms <code>g(k)*Zeta(a*k+b)+h(k)</code> is summed as
   * <code>g(k)*(Zeta(a*k+b)-1)+(g(k)+h(k))</code> as well.
   *
   * @return {@link F#NIL} if the summand doesn't have this form, the sum diverges or it has no
   *         closed form
   */
  private static @AllowNIL IExpr zetaMinusOneSeries(IExpr expr, ISymbol k, IInteger from,
      EvalEngine engine) {
    final IExpr[] zeta = new IExpr[] {F.NIL};
    final boolean single = expr.isFree(x -> {
      if (!x.isAST(S.Zeta, 2) || x.isFree(k)) {
        return false;
      }
      final boolean first = zeta[0].isNIL();
      zeta[0] = first ? x : zeta[0];
      return !first && !zeta[0].equals(x);
    }, true);
    if (!single || zeta[0].isNIL()) {
      return F.NIL;
    }
    final IExpr u = zeta[0].first();
    final IExpr[] linear = u.linear(k);
    if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
        || !linear[1].isPositive()
        || !engine.evalTrue(F.Greater(F.subst(u, k, from), F.C1))) {
      return F.NIL;
    }
    // the summand vanishes for 1 in the place of the zeta function
    final ISymbol z = F.Dummy("z");
    final IExpr inZ = F.subst(expr, zeta[0], z);
    final IExpr g = engine.evaluate(F.D(inZ, z));
    if (g.isZero() || !g.isFree(z) || !g.isFree(S.Zeta, true)) {
      return F.NIL;
    }
    final IExpr first = engine.evaluate(F.subst(inZ, z, F.C1));
    final boolean vanishes = engine.evaluate(F.Together(first)).isZero();
    // the terms with m == 2 are the largest: g(k)/2^(a*k) has to fall like a geometric sequence
    final IExpr ratio = engine.evalQuiet(F.Limit(
        F.Together(F.Divide(F.subst(g, k, F.Plus(k, F.C1)), g)), F.Rule(k, F.CInfinity)));
    final boolean symbolic = !ratio.isNumericFunction(true);
    if (symbolic ? !ratio.isFree(k) || !ratio.isSpecialsFree() || ratio.has(S.Limit)
        : !engine.evalTrue(F.Less(F.Abs(ratio), F.Power(F.C2, linear[1])))) {
      return F.NIL;
    }
    final ISymbol m = F.Dummy("m");
    final IExpr inner = engine.evalQuiet(F.Sum(F.Times(g, F.Power(m, F.Negate(u))),
        F.list(k, from, F.CInfinity)));
    if (!inner.isFree(x -> x == S.Sum || x == k, true) || !inner.isSpecialsFree()) {
      return F.NIL;
    }
    if (LogarithmicSums.hasLogarithm(inner, m)) {
      if (engine.evaluate(F.Together(F.Subtract(first, g))).isZero()) {
        // Sum(g(k)*Zeta(a*k+b)): the term with m == 1 belongs to the series, it is the sum of g(k)
        if (!symbolic && !(engine.evalTrue(F.LessEqual(F.Abs(ratio), F.C1))
            && engine.evalQuiet(F.Limit(g, F.Rule(k, F.CInfinity))).isZero())) {
          return F.NIL;
        }
        final IExpr all = LogarithmicSums.infiniteSum(inner, m, F.C1, engine);
        if (all.isPresent()) {
          return all;
        }
      }
      final IExpr sum = LogarithmicSums.infiniteSum(inner, m, F.C2, engine);
      if (sum.isNIL() || vanishes) {
        return sum;
      }
      final IExpr firstSum = engine.evalQuiet(F.Sum(first, F.list(k, from, F.CInfinity)));
      return firstSum.isFree(x -> x == S.Sum || x == k, true) && firstSum.isSpecialsFree()
          ? engine.evaluate(F.Expand(F.Plus(firstSum, sum)))
          : F.NIL;
    }
    if (symbolic || !vanishes
        || !inner.isRationalFunctionShape(x -> x == m || x.isNumber())) {
      return F.NIL;
    }
    final IExpr result = engine.evaluate(F.Sum(inner, F.list(m, F.C2, F.CInfinity)));
    return result.isFree(x -> x == S.Sum || x == m, true) && result.isSpecialsFree() ? result
        : F.NIL;
  }

  /**
   * Evaluate the indefinite sum: <code>Sum(arg1, var)</code>
   *
   * @param arg1
   * @param var
   * @return
   */
  private static IExpr indefiniteSum(IExpr arg1, final ISymbol var) {
    if (arg1.isTimes()) {
      // Sum( Times(a,b,c,...), var )
      IASTAppendable filterCollector = F.TimesAlloc(16);
      IASTAppendable restCollector = F.TimesAlloc(16);
      ((IAST) arg1).filter(filterCollector, restCollector, new Predicate<IExpr>() {
        @Override
        public boolean test(IExpr input) {
          return input.isFree(var, true);
        }
      });
      if (filterCollector.size() > 1) {
        if (restCollector.isAST1()) {
          filterCollector.append(F.Sum(restCollector.arg1(), var));
        } else {
          filterCollector.append(F.Sum(restCollector, var));
        }
        return filterCollector;
      }
    } else if (arg1.isPower()) {
      return sumPower((IAST) arg1, var, F.C0, var.dec());
    } else if (arg1.equals(var)) {
      // evaluate as Sum(var, {var, F.C0, var-1)
      return sumPowerFormula(var, F.C1, F.C0, var.dec());
    }
    return F.NIL;
  }

  /**
   * See
   * <a href= "http://en.wikipedia.org/wiki/Summation#Some_summations_of_polynomial_expressions">
   * Wikipedia - Summation#Some_summations_of_polynomial_expressions</a>.
   *
   * @param powAST an AST of the form <code>Power(var, i_Integer)</code>
   * @param var
   * @param from TODO
   * @param to
   */
  public static IExpr sumPower(final IAST powAST, final ISymbol var, IExpr from, final IExpr to) {
    if (powAST.equalsAt(1, var) && powAST.arg2().isInteger()) {
      IInteger p = (IInteger) powAST.arg2();
      if (p.isPositive()) {
        return sumPowerFormula(var, p, from, to);
      }
    }
    return F.NIL;
  }

  /**
   * Sum of {@code k^p} and {@code k} in the range {@code [from,to]}. The formula assumes that
   * {@code 0 <= from <= to}
   * <p>
   * See <a href= "https://en.wikipedia.org/wiki/Faulhaber%27s_formula"> Wikipedia - Faulhaber's
   * formula</a>. * @param k the base of the power {@code k^p}
   * 
   * @param p the exponent of the power {@code k^p}
   * @param from the from value (included) of the range {@code [from,to]}
   * @param to the to value (included) of the range {@code [from,to]}
   */
  public static IExpr sumPowerFormula(final ISymbol k, IInteger p, IExpr from, final IExpr to) {
    // assuming 0 < from < to
    IInteger pInc1 = p.inc();
    IExpr term1 =
        F.Times(F.Divide(1, pInc1), F.Subtract(F.BernoulliB(pInc1, to.inc()), F.BernoulliB(pInc1)));
    if (from.isZero() || from.isOne()) {
      return term1;
    }

    IExpr term2 =
        F.Times(F.Divide(1, pInc1), F.Subtract(F.BernoulliB(pInc1, from), F.BernoulliB(pInc1)));
    return F.Subtract(term1, term2);
  }

  /**
   * Sum over an iterator whose step differs from <code>1</code> by reindexing it onto a step of
   * <code>1</code>, see {@link ListFunctions.Table#reindexStepIterator(IExpr, IIterator)}.
   *
   * @return the closed form or {@link F#NIL} if the reindexed sum has none either
   */
  private static IExpr steppedSum(IExpr expr, IIterator<IExpr> iterator, EvalEngine engine) {
    if (iterator.getUpperLimit().isInfinity() && !iterator.getLowerLimit().isDirectedInfinity()
        && iterator.getStep().isPositiveResult()) {
      return steppedSumToInfinity(expr, iterator, engine);
    }
    IAST reindexed = reindexStepIterator(expr, iterator);
    if (reindexed.isNIL()) {
      return F.NIL;
    }
    IExpr result = engine.evalQuietNIL(F.Sum(reindexed.arg1(), reindexed.arg2()));
    if (result.isPresent() && result.isFreeAST(S.Sum) && result.isFreeAST(S.DifferenceRoot)) {
      return result;
    }
    return F.NIL;
  }

  /**
   * The sum <code>Sum(f(n), {n, a, Infinity, s})</code> over <code>k</code> with
   * <code>n == a + s*k</code>, or by the root of unity filter if that has no closed form.
   *
   * @return the closed form or {@link F#NIL}
   */
  private static IExpr steppedSumToInfinity(IExpr expr, IIterator<IExpr> iterator,
      EvalEngine engine) {
    final ISymbol var = iterator.getVariable();
    final IExpr from = iterator.getLowerLimit();
    final IExpr step = iterator.getStep();
    ISymbol index = F.Dummy(EvalEngine.uniqueName("step$" + var.getSymbolName()));
    IExpr rewritten = F.subst(expr, x -> x.equals(var), F.Plus(from, F.Times(step, index)));
    IExpr term = engine.evaluate(F.Refine(rewritten, F.Element(index, S.Integers)));
    IExpr result = engine.evalQuietNIL(F.Sum(term, F.list(index, F.C0, F.CInfinity)));
    if (isClosedSum(result)
        && (!result.isFreeAST(S.LerchPhi) || hasHypergeometricFunction(result))) {
      // the filter gives polylogarithms or Bessel functions for a small step
      final IExpr filtered = rootOfUnityFilter(expr, var, from, step, engine);
      if (filtered.isPresent() && filtered.isFreeAST(S.LerchPhi)
          && !hasHypergeometricFunction(filtered)) {
        return filtered;
      }
    }
    if (isClosedSum(result)) {
      // PolyGamma(1,2) is -1+Pi^2/6 already: 4*(-1+Pi^2/6) is expanded as well
      IExpr expanded = engine.evaluate(
          F.Expand(result.isFreeAST(S.PolyGamma) ? result : F.FunctionExpand(result)));
      if (expanded.isPlus() && isRationalExpression(expanded)) {
        // a rational function over one denominator: x*(1+x^2)/(-1+x^2)^2
        return engine.evaluate(F.Factor(F.Together(expanded)));
      }
      if (expanded.isPlus() && !expanded.isNumericFunction(true)) {
        // a function of the parameters over one denominator, if that isn't much larger
        IExpr together = engine.evaluate(F.Together(expanded));
        if (!expanded.isFree(IExpr::isExp, true)
            && !expanded.isFree(x -> x.isSin() || x.isCos(), true)) {
          // damped oscillations: a common denominator would only change the exponents
          return result.leafCount() < expanded.leafCount() ? result : expanded;
        }
        if (together.leafCount() <= expanded.leafCount() + 4) {
          return together;
        }
      }
      return expanded;
    }
    return rootOfUnityFilter(expr, var, from, step, engine);
  }

  /**
   * Test if <code>expr</code> is built from numbers and symbols by <code>Plus</code>,
   * <code>Times</code> and integer powers only.
   */
  private static boolean isRationalExpression(IExpr expr) {
    if (expr.isNumber() || expr.isSymbol()) {
      return !expr.isBuiltInSymbol() || expr == S.I;
    }
    if (expr.isPower()) {
      return expr.exponent().isInteger() && isRationalExpression(expr.base());
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(Sum::isRationalExpression);
    }
    return false;
  }

  private static boolean isClosedSum(IExpr result) {
    return result.isPresent() && result.isFreeAST(S.Sum) && result.isFreeAST(S.DifferenceRoot);
  }

  /**
   * <code>Sum(f(n), {n, a, Infinity, s})</code> for integers <code>a</code> and <code>s</code>: with
   * <code>T(w) == Sum(f(n)*w^n, {n, a, Infinity})</code> it is the mean of
   * <code>w^(-a)*T(w)</code> over the <code>s</code>-th roots of unity <code>w</code>. The two terms
   * of a pair of complex conjugate roots are combined into their real part if that is free of
   * functions which aren't analytic.
   *
   * @return the closed form or {@link F#NIL} if there is no closed form for <code>T</code> or a
   *         root has no exact Cartesian form
   */
  private static IExpr rootOfUnityFilter(IExpr expr, ISymbol var, IExpr from, IExpr step,
      EvalEngine engine) {
    final int s = step.toIntDefault();
    if (s < 2 || s > ROOT_FILTER_MAX_STEP || !from.isInteger()) {
      return F.NIL;
    }
    final ISymbol w = F.Dummy("w");
    IExpr closed = engine
        .evalQuietNIL(F.Sum(F.Times(expr, F.Power(w, var)), F.list(var, from, F.CInfinity)));
    if (!isClosedSum(closed)) {
      return F.NIL;
    }
    final IExpr transform = engine.evaluate(F.Expand(F.FunctionExpand(closed)));
    IASTAppendable sum = F.PlusAlloc(s);
    sum.append(F.subst(transform, w, F.C1));
    for (int j = 1; 2 * j <= s; j++) {
      engine.checkTimeLimit();
      IExpr angle = F.Times(F.QQ(2 * j, s), S.Pi);
      IExpr root = engine.evaluate(F.Plus(F.Cos(angle), F.Times(F.CI, F.Sin(angle))));
      if (!root.isFreeAST(S.Cos) || !root.isFreeAST(S.Sin)) {
        return F.NIL;
      }
      IExpr term = F.Times(F.Power(root, from.negate()), F.subst(transform, w, root));
      if (2 * j == s) {
        // the alternating sum by itself has the forms of a negative argument:
        // BesselJ(0, 2*Sqrt(z)) instead of BesselI(0, 2*Sqrt(-z))
        IExpr alternating = engine.evalQuietNIL(F.Sum(F.Times(expr, F.Power(F.CN1, var)),
            F.list(var, from, F.CInfinity)));
        sum.append(isClosedSum(alternating)
            ? F.Times(F.Power(F.CN1, from.negate()),
                engine.evaluate(F.Expand(F.FunctionExpand(alternating))))
            : term);
        continue;
      }
      IExpr real = engine.evaluate(F.ComplexExpand(F.Re(term)));
      if (real.isFree(x -> x.isFunctionID(ID.Re, ID.Im, ID.Abs, ID.Arg, ID.Conjugate, ID.Sign,
          ID.ComplexExpand), true) && real.isFree(x -> x.isComplex(), false)) {
        sum.append(F.Times(F.C2, singleSine(real, engine)));
      } else {
        IExpr conjugate = engine.evaluate(F.Conjugate(root));
        sum.append(term);
        sum.append(F.Times(F.Power(conjugate, from.negate()), F.subst(transform, w, conjugate)));
      }
    }
    IExpr result = engine.evaluate(F.Expand(F.Times(F.QQ(1, s), sum)));
    // the pairs of real roots of an even step give hyperbolic functions
    // Simplify's numeric zero tests of exact differences print no N::meprec
    return (s & 1) == 0 ? engine.evalQuiet(F.Simplify(F.ExpToTrig(result))) : result;
  }

  /**
   * Combine <code>a*Cos(t) + b*Sin(t) + c</code>, which has a numeric quotient <code>a/b</code>
   * with a known <code>ArcTan</code>, into one sine with a positive constant in its argument.
   *
   * @return the combined expression or <code>expr</code> if it has another form
   */
  private static IExpr singleSine(IExpr expr, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(expr));
    java.util.Set<IExpr> arguments = new java.util.HashSet<IExpr>();
    expanded.isFree(x -> {
      if (x.isAST1() && x.isFunctionID(ID.Cos, ID.Sin)) {
        arguments.add(x.first());
      }
      return false;
    }, true);
    if (arguments.size() != 1) {
      return expr;
    }
    final IExpr t = arguments.iterator().next();
    final ISymbol cos = F.Dummy("c");
    final ISymbol sin = F.Dummy("s");
    IExpr poly = F.subst(expanded, x -> {
      if (x.isAST1() && x.first().equals(t)) {
        return x.isFunctionID(ID.Cos) ? cos : x.isFunctionID(ID.Sin) ? sin : F.NIL;
      }
      return F.NIL;
    });
    poly = engine.evaluate(poly);
    IExpr a = engine.evaluate(F.Coefficient(poly, cos));
    IExpr b = engine.evaluate(F.Coefficient(poly, sin));
    IExpr rest =
        engine.evaluate(F.Expand(F.Subtract(poly, F.Plus(F.Times(a, cos), F.Times(b, sin)))));
    if (!rest.isFree(cos) || !rest.isFree(sin) || a.isZero() || b.isZero()) {
      return expr;
    }
    IExpr phi = engine.evaluate(F.ArcTan(F.Simplify(F.Divide(a, b))));
    if (!phi.isFreeAST(S.ArcTan) || !phi.isNumericFunction()) {
      return expr;
    }
    IExpr amplitude = engine.evaluate(F.Simplify(F.Divide(b, F.Cos(phi))));
    if (phi.isNegativeResult()) {
      return F.Plus(rest,
          F.Times(F.CN1, amplitude, F.Sin(F.Together(F.Subtract(phi.negate(), t)))));
    }
    return F.Plus(rest, F.Times(amplitude, F.Sin(F.Together(F.Plus(t, phi)))));
  }

  // ---------------------------------------------------------------------------
  // Rational summands: partial fractions -> PolyGamma / HarmonicNumber
  // ---------------------------------------------------------------------------

  /**
   * Test if <code>term</code> is a rational function of <code>var</code>, that is the quotient of
   * two polynomials in <code>var</code>.
   *
   * @param properOnly only accept a denominator which really depends on <code>var</code>; a
   *        polynomial summand is summed by Faulhaber's formula and is not a case for
   *        {@link #rationalSum(IExpr, ISymbol, IExpr, IExpr, EvalEngine)}
   */
  private static boolean isRationalInVar(IExpr term, ISymbol var, boolean properOnly,
      EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(term));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (properOnly && denominator.isFree(var, true)) {
      return false;
    }
    return engine.evalTrue(F.PolynomialQ(numerator, var))
        && engine.evalTrue(F.PolynomialQ(denominator, var));
  }

  /**
   * Sum a rational summand in closed form by splitting it into partial fractions. Each part has to
   * be of the shape <code>c/(b*var+a)^m</code>; the sum of <code>1/(var+a)^m</code> over
   * <code>[from,to]</code> is
   * <code>(-1)^m/(m-1)! * (PolyGamma(m-1,from+a) - PolyGamma(m-1,to+1+a))</code>, and over
   * <code>[from,Infinity)</code> it is <code>(-1)^m/(m-1)! * PolyGamma(m-1,from+a)</code> once the
   * divergent parts of the first order terms have cancelled.
   *
   * @param term the summand
   * @param var the summation variable
   * @param from the lower limit
   * @param to the upper limit, may be {@link F#CInfinity}
   * @return the closed form or {@link F#NIL}
   */
  private static IExpr rationalSum(IExpr term, ISymbol var, IExpr from, IExpr to,
      EvalEngine engine) {
    try {
      IExpr together = engine.evaluate(F.Together(term));
      IExpr numerator = engine.evaluate(F.Numerator(together));
      IExpr denominator = engine.evaluate(F.Denominator(together));
      if (denominator.isZero() || denominator.isFree(var, true)
          || !engine.evalTrue(F.PolynomialQ(numerator, var))
          || !engine.evalTrue(F.PolynomialQ(denominator, var))) {
        // a polynomial summand is summed by Faulhaber's formula, not here
        return F.NIL;
      }
      final boolean infinite = to.isInfinity();

      // Split off the polynomial part first: Apart() does not do it for a parametric denominator,
      // see Apart(x/(a+b*x),x)
      IExpr polynomialPart = engine.evaluate(F.PolynomialQuotient(numerator, denominator, var));
      IExpr remainder = engine.evaluate(F.PolynomialRemainder(numerator, denominator, var));
      IExpr apart = engine.evaluate(F.Apart(F.Divide(remainder, denominator), var));
      IAST parts = apart.isPlus() ? (IAST) apart : F.Plus(apart);

      IASTAppendable result = F.PlusAlloc(parts.size() + 1);
      IASTAppendable firstOrderCoefficients = F.PlusAlloc(parts.size());
      for (int i = 1; i < parts.size(); i++) {
        IExpr part = parts.get(i);
        if (part.isZero()) {
          continue;
        }
        if (part.isFree(var, true) || engine.evalTrue(F.PolynomialQ(part, var))) {
          // Apart() can leave a polynomial piece behind
          polynomialPart = engine.evaluate(F.Plus(polynomialPart, part));
          continue;
        }
        IExpr[] shiftedPower = linearDenominatorPower(part, var, engine);
        if (shiftedPower == null) {
          // not of the shape c/(b*var+a)^m, for example an irreducible quadratic denominator
          return F.NIL;
        }
        IExpr coefficient = shiftedPower[0];
        IExpr shift = shiftedPower[1];
        int power = shiftedPower[2].toIntDefault();
        if (power < 1) {
          return F.NIL;
        }
        IExpr lower = engine.evaluate(F.Plus(from, shift));
        if (isPolyGammaPole(lower)) {
          // the summation range runs through the pole of this part
          return F.NIL;
        }
        IExpr factor = F.Times(coefficient, polyGammaTailFactor(power));
        if (power == 1) {
          firstOrderCoefficients.append(coefficient);
        }
        if (infinite) {
          result.append(F.Times(factor, F.PolyGamma(F.ZZ(power - 1), lower)));
        } else {
          IExpr upper = engine.evaluate(F.Plus(to, C1, shift));
          if (isPolyGammaPole(upper)) {
            return F.NIL;
          }
          if (shift.isInteger()) {
            // HarmonicNumber reads better than PolyGamma for an integer shift
            result.append(
                F.Times(coefficient, F.Subtract(F.HarmonicNumber(F.Plus(to, shift), F.ZZ(power)),
                    F.HarmonicNumber(F.Plus(from, shift, F.CN1), F.ZZ(power)))));
          } else {
            result.append(F.Times(factor, F.Subtract(F.PolyGamma(F.ZZ(power - 1), lower),
                F.PolyGamma(F.ZZ(power - 1), upper))));
          }
        }
      }

      if (infinite) {
        if (!engine.evaluate(polynomialPart).isZero()) {
          // a polynomial part diverges
          Errors.printMessage(S.Sum, "div", F.List(), engine);
          return F.NIL;
        }
        // Each first order part contributes a divergent Log(); they cancel out exactly when the
        // first order coefficients sum to zero, and what is left is -c*PolyGamma(0, from+a).
        IExpr coefficientSum = engine.evaluate(F.Together(firstOrderCoefficients));
        if (!coefficientSum.isZero()) {
          coefficientSum = engine.evaluate(F.Simplify(coefficientSum));
        }
        if (!coefficientSum.isZero()) {
          if (coefficientSum.isNumber()) {
            Errors.printMessage(S.Sum, "div", F.List(), engine);
          }
          return F.NIL;
        }
      } else if (!engine.evaluate(polynomialPart).isZero()) {
        IExpr antidifference = polynomialAntidifference(polynomialPart, var, engine);
        if (antidifference.isNIL()) {
          return F.NIL;
        }
        // FunctionExpand resolves the FactorialPower() basis the antidifference is built in
        result.append(engine.evaluate(
            F.Expand(F.FunctionExpand(F.Subtract(F.xreplace(antidifference, var, F.Plus(to, C1)),
                F.xreplace(antidifference, var, from))))));
      }
      if (result.isAST0()) {
        return F.NIL;
      }
      if (infinite) {
        // the first order parts cancel against each other, which Together() carries out
        final IExpr polyGammas = engine.evaluate(F.Together(result));
        if (!from.isNumber()) {
          return withoutIntegerShifts(polyGammas, engine).orElse(polyGammas);
        }
        return polyGammas;
      }
      return engine.evaluate(result);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /** The largest difference of two arguments in {@link #withoutIntegerShifts}. */
  private static final int MAX_SHIFT = 32;

  /**
   * The expression without the functions <code>PolyGamma(m,x+d)</code>, if there is
   * <code>PolyGamma(m,x)</code> for a positive integer <code>d</code>, too:
   * <code>PolyGamma(0,x+1)-PolyGamma(0,x)</code> is <code>1/x</code>.
   *
   * @return {@link F#NIL} if there are no such functions or if none cancels
   */
  private static @AllowNIL IExpr withoutIntegerShifts(IExpr f, EvalEngine engine) {
    final Set<IExpr> functions = new LinkedHashSet<IExpr>();
    f.has(x -> {
      if (x.isAST(S.PolyGamma, 3) && x.first().isInteger()) {
        functions.add(x);
      }
      return false;
    }, true);
    final IExpr shifted = f.replaceAll(x -> {
      if (!functions.contains(x)) {
        return F.NIL;
      }
      IExpr base = F.NIL;
      int shift = 0;
      for (IExpr y : functions) {
        final int d = y.first().equals(x.first())
            ? engine.evaluate(F.Expand(F.Subtract(x.second(), y.second()))).toIntDefault()
            : 0;
        if (d > shift && d <= MAX_SHIFT) {
          base = y;
          shift = d;
        }
      }
      if (base.isNIL()) {
        return F.NIL;
      }
      final IInteger order = (IInteger) x.first();
      final IASTAppendable sum = F.PlusAlloc(shift);
      for (int i = 0; i < shift; i++) {
        sum.append(
            F.Power(F.Plus(base.second(), F.ZZ(i)), F.Subtract(F.CN1, order)));
      }
      return F.Plus(base, F.Times(F.Power(F.CN1, order), F.Factorial(order), sum));
    });
    if (shifted.isNIL()) {
      return F.NIL;
    }
    final IExpr result = engine.evaluate(F.Expand(shifted));
    if (result.isFree(S.PolyGamma, true)) {
      return engine.evaluate(F.Factor(result));
    }
    functions.removeIf(x -> !result.isFree(x, true));
    return !functions.isEmpty()
        ? result
        : F.NIL;
  }

  /**
   * <code>Sum((-1)^(k+c)*R(k), {k, from, Infinity})</code> for a rational function <code>R</code>
   * which tends to <code>0</code>: with the partial fractions <code>a/(k+s)^m</code> and
   * <code>L = from + s</code>,
   * <code>Sum((-1)^j/(j+L), {j, 0, Infinity}) = (PolyGamma(0, (L+1)/2) - PolyGamma(0, L/2))/2</code>
   * and
   * <code>Sum((-1)^j/(j+L)^m, {j, 0, Infinity}) = 2^-m (Zeta(m, L/2) - Zeta(m, (L+1)/2))</code>.
   *
   * @param divergent set to <code>true</code> if the terms don't tend to <code>0</code>
   * @return {@link F#NIL} if the summand isn't of this form
   */
  private static IExpr alternatingRationalSum(IExpr term, ISymbol var, IExpr from,
      boolean[] divergent, EvalEngine engine) {
    if (!from.isInteger()) {
      return F.NIL;
    }
    IExpr[] signed = withoutSign(term, var, engine);
    if (signed == null) {
      return F.NIL;
    }
    final IExpr sign = signed[0];
    try {
      IExpr rational = signed[1];
      IExpr together = engine.evaluate(F.Together(rational));
      IExpr numerator = engine.evaluate(F.Numerator(together));
      IExpr denominator = engine.evaluate(F.Denominator(together));
      if (denominator.isFree(var, true) || !engine.evalTrue(F.PolynomialQ(numerator, var))
          || !engine.evalTrue(F.PolynomialQ(denominator, var))) {
        return F.NIL;
      }
      int degreeNumerator = engine.evaluate(F.Exponent(numerator, var)).toIntDefault();
      int degreeDenominator = engine.evaluate(F.Exponent(denominator, var)).toIntDefault();
      if (degreeNumerator >= degreeDenominator || degreeDenominator < 1) {
        // the terms don't tend to 0: no sum
        if (degreeDenominator >= 0 && degreeNumerator >= degreeDenominator
            && engine.evaluate(F.Variables(together)).equals(F.list(var))) {
          Errors.printMessage(S.Sum, "div", F.List(), engine);
          divergent[0] = true;
        }
        return F.NIL;
      }
      IExpr apart = engine.evaluate(F.Apart(together, var));
      IAST parts = apart.isPlus() ? (IAST) apart : F.Plus(apart);
      IExpr tail = alternatingTail(parts, var, from, engine);
      if (tail.isNIL()) {
        IExpr even = evenAlternatingSum(together, var, (IInteger) from, engine);
        if (even.isPresent()) {
          return engine.evaluate(F.Times(sign, even));
        }
        tail = alternatingTail(withSplitQuadratics(parts, var, engine), var, from, engine);
        if (tail.isNIL()) {
          return F.NIL;
        }
        return engine.evaluate(F.Times(sign, ((IInteger) from).isEven() ? F.C1 : F.CN1, tail));
      }
      // (-1)^k = (-1)^from (-1)^(k-from)
      IExpr fromSign = ((IInteger) from).isEven() ? F.C1 : F.CN1;
      return engine.evaluate(F.FunctionExpand(F.Times(sign, fromSign, tail)));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Split each partial fraction <code>(p*k+q)/(a*k^2+b*k+c)</code> into the two fractions of the
   * roots of its denominator.
   */
  private static IAST withSplitQuadratics(IAST parts, ISymbol var, EvalEngine engine) {
    IASTAppendable result = F.PlusAlloc(parts.argSize() + 2);
    for (IExpr part : parts) {
      final IExpr together = engine.evaluate(F.Together(part));
      final IExpr numerator = engine.evaluate(F.Numerator(together));
      final IExpr coefficients =
          engine.evaluate(F.CoefficientList(F.Denominator(together), var));
      if (!coefficients.isList() || coefficients.argSize() != 3
          || !((IAST) coefficients).forAll(x -> x.isRational())) {
        result.append(part);
        continue;
      }
      final IExpr b = coefficients.second();
      final IExpr a = ((IAST) coefficients).arg3();
      final IExpr root = engine.evaluate(
          F.Sqrt(F.Subtract(F.Sqr(b), F.Times(F.C4, a, coefficients.first()))));
      if (root.isZero()) {
        result.append(part);
        continue;
      }
      for (IExpr signedRoot : F.list(root, F.Negate(root))) {
        final IExpr zero = engine.evaluate(F.Plus(F.Divide(b, F.Times(F.CN2, a)),
            F.Divide(signedRoot, F.Times(F.C2, a))));
        final IExpr residue =
            engine.evaluate(F.Simplify(F.Divide(F.subst(numerator, var, zero), signedRoot)));
        result.append(F.Divide(residue, F.Subtract(var, zero)));
      }
    }
    return result;
  }

  /**
   * Split <code>term</code> into <code>(-1)^(k+c)</code> and the remaining factors.
   *
   * @return <code>{(-1)^c, rest}</code>, or <code>null</code> if there is no such power
   */
  private static IExpr[] withoutSign(IExpr term, ISymbol var, EvalEngine engine) {
    IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    IExpr sign = F.NIL;
    IASTAppendable rest = F.TimesAlloc(factors.argSize());
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.base().isMinusOne() && sign.isNIL()) {
        // (-1)^(k + c): the sign (-1)^c
        IExpr c = engine.evaluate(F.Subtract(factor.exponent(), var));
        if (!c.isInteger()) {
          return null;
        }
        sign = c.isEven() ? F.C1 : F.CN1;
      } else {
        rest.append(factor);
      }
    }
    return sign.isNIL() ? null : new IExpr[] {sign, engine.evaluate(rest.oneIdentity1())};
  }

  /**
   * <code>Sum((-1)^j*R(from+j), {j, 0, Infinity})</code> for the partial fractions
   * <code>parts</code> of <code>R</code>.
   *
   * @return {@link F#NIL} if a denominator isn't the power of a linear polynomial
   */
  private static @AllowNIL IExpr alternatingTail(IAST parts, ISymbol var, IExpr from,
      EvalEngine engine) {
    IASTAppendable result = F.PlusAlloc(parts.size());
    for (IExpr part : parts) {
      IExpr[] shiftedPower = linearDenominatorPower(part, var, engine);
      if (shiftedPower == null) {
        return F.NIL;
      }
      IExpr coefficient = shiftedPower[0];
      int power = shiftedPower[2].toIntDefault();
      IExpr lower = engine.evaluate(F.Plus(from, shiftedPower[1]));
      if (power < 1 || isPolyGammaPole(lower)) {
        return F.NIL;
      }
      IExpr half = F.Expand(F.Times(F.C1D2, lower));
      IExpr halfNext = F.Expand(F.Times(F.C1D2, F.Plus(lower, F.C1)));
      IExpr value = power == 1
          ? F.Times(F.C1D2, F.Subtract(F.PolyGamma(F.C0, halfNext), F.PolyGamma(F.C0, half)))
          : F.Times(F.Power(F.C2, F.ZZ(-power)),
              F.Subtract(F.Zeta(F.ZZ(power), half), F.Zeta(F.ZZ(power), halfNext)));
      result.append(F.Times(coefficient, value));
    }
    return result.oneIdentity0();
  }

  /**
   * <code>Sum((-1)^(k+c)*R(k), {k, from, to})</code> for a proper rational function
   * <code>R</code> as the difference of two infinite sums.
   */
  private static @AllowNIL IExpr alternatingRationalRangeSum(IExpr term, ISymbol var, IExpr from,
      IExpr to, EvalEngine engine) {
    IExpr[] signed = from.isInteger() ? withoutSign(term, var, engine) : null;
    if (signed == null || !isRationalInVar(signed[1], var, true, engine)) {
      return F.NIL;
    }
    IAST parts = engine.evaluate(F.Apart(signed[1], var)).makeAST(S.Plus);
    IExpr next = engine.evaluate(F.Plus(to, F.C1));
    IExpr all = alternatingTail(parts, var, from, engine);
    IExpr tail = all.isPresent() ? alternatingTail(parts, var, next, engine) : F.NIL;
    if (tail.isNIL()) {
      return F.NIL;
    }
    IExpr fromSign = ((IInteger) from).isEven() ? F.C1 : F.CN1;
    return engine.evaluate(F.Plus(F.FunctionExpand(F.Times(signed[0], fromSign, all)),
        F.Times(signed[0], F.Power(F.CN1, to), tail)));
  }

  /** Largest first index of an alternating series which is completed to all integers. */
  private static final int MAX_EVEN_SERIES_START = 100;

  /**
   * <code>Sum((-1)^k*R(k), {k, from, Infinity})</code> for an even rational function: half of the
   * sum over all integers and of the term at <code>0</code>, without the terms before
   * <code>from</code>.
   */
  private static @AllowNIL IExpr evenAlternatingSum(IExpr rational, ISymbol var, IInteger from,
      EvalEngine engine) {
    int first = from.toIntDefault();
    if (first == Integer.MIN_VALUE || Math.abs(first) > MAX_EVEN_SERIES_START
        || !engine.evaluate(
            F.Together(F.Subtract(F.subst(rational, var, F.Negate(var)), rational))).isZero()) {
      return F.NIL;
    }
    IExpr all = residueSum(rational, var, true, engine);
    if (all.isNIL()) {
      return F.NIL;
    }
    IASTAppendable result = F.PlusAlloc(Math.abs(first) + 2);
    result.append(F.Times(F.C1D2, F.Plus(all, F.subst(rational, var, F.C0))));
    for (int i = Math.min(first, 0); i < Math.max(first, 0); i++) {
      IExpr value = F.subst(rational, var, F.ZZ(i));
      result.append((i % 2 == 0) == (first < 0) ? value : F.Negate(value));
    }
    return engine.evaluate(F.Together(result));
  }

  /**
   * Decompose a partial fraction <code>part</code> into <code>coefficient/(var+shift)^power</code>.
   *
   * @return the array <code>{coefficient, shift, power}</code> or <code>null</code> if
   *         <code>part</code> does not have that shape
   */
  static IExpr[] linearDenominatorPower(IExpr part, ISymbol var, EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(part));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (!numerator.isFree(var, true)) {
      return null;
    }
    int power = engine.evaluate(F.Exponent(denominator, var)).toIntDefault();
    if (power < 1) {
      return null;
    }
    IExpr leadingCoefficient = engine.evaluate(F.Coefficient(denominator, var, F.ZZ(power)));
    if (leadingCoefficient.isZero() || !leadingCoefficient.isFree(var, true)) {
      return null;
    }
    // For denominator == leadingCoefficient*(var-root)^power the coefficient of var^(power-1) is
    // -power*root*leadingCoefficient, which determines the root without solving anything.
    IExpr root = engine.evaluate(F.Divide(F.Coefficient(denominator, var, F.ZZ(power - 1)),
        F.Times(F.ZZ(-power), leadingCoefficient)));
    IExpr check = engine.evaluate(F.Expand(F.Subtract(denominator,
        F.Times(leadingCoefficient, F.Power(F.Subtract(var, root), F.ZZ(power))))));
    if (!check.isZero()) {
      return null;
    }
    return new IExpr[] {engine.evaluate(F.Divide(numerator, leadingCoefficient)),
        engine.evaluate(F.Negate(root)), F.ZZ(power)};
  }

  /**
   * The factor <code>(-1)^m/(m-1)!</code> which relates <code>PolyGamma(m-1,z)</code> to the tail
   * <code>Sum(1/(z+k)^m, {k,0,Infinity})</code>.
   */
  static IExpr polyGammaTailFactor(int power) {
    IInteger factorial = C1;
    for (int i = 2; i < power; i++) {
      factorial = factorial.multiply(F.ZZ(i));
    }
    IExpr factor = F.QQ(C1, factorial);
    return (power % 2 == 0) ? factor : factor.negate();
  }

  /** Test if <code>expr</code> is a pole of {@code PolyGamma}, i.e. a non positive integer. */
  private static boolean isPolyGammaPole(IExpr expr) {
    return expr.isInteger() && !expr.isPositive();
  }

  // ---------------------------------------------------------------------------
  // Indefinite/symbolic summation engine: Polynomial -> Geometric -> Gosper
  // ---------------------------------------------------------------------------

  /**
   * Strictly evaluate a single-iterator or indefinite <code>Sum</code> with a forced algorithm
   * (<code>Method-&gt;"Polynomial" | "Geometric" | "Gosper" | "Zeilberger"</code>).
   */
  private static IExpr forcedSummation(IAST sum, String method, EvalEngine engine) {
    if (!sum.isAST2()) {
      return F.NIL;
    }
    IExpr term = sum.arg1();
    IExpr spec = sum.arg2();
    if (spec.isSymbol() && spec.isVariable()) {
      return summationByMethod(term, (ISymbol) spec, F.NIL, F.NIL, method, engine);
    }
    IAST list = spec.makeList();
    if (list.isAST1() && list.arg1().isVariable()) {
      return summationByMethod(term, (ISymbol) list.arg1(), F.NIL, F.NIL, method, engine);
    }
    if (list.size() >= 3 && list.arg1().isVariable()) {
      ISymbol var = (ISymbol) list.arg1();
      IExpr from;
      IExpr to;
      if (list.isAST2()) {
        from = F.C1;
        to = list.arg2();
      } else if (list.isAST3()) {
        from = list.arg2();
        to = list.arg3();
      } else {
        return F.NIL;
      }
      if (to.isDirectedInfinity()) {
        return F.NIL;
      }
      if (method.equals("Zeilberger")) {
        return SumZeilberger.sum(term, var, from, to, engine);
      }
      return summationByMethod(term, var, from, to, method, engine);
    }
    return F.NIL;
  }

  /**
   * Compute an indefinite (<code>to.isNIL()</code>) or definite symbolic sum by computing the
   * antidifference <code>T</code> of <code>term</code> (so that
   * <code>T(var+1)-T(var) == term</code> ) via the cascade
   * <code>Polynomial -&gt; Geometric -&gt; Gosper</code> and verifying it.
   *
   * @param term the summand
   * @param var the summation variable
   * @param from lower limit for the definite case (or <code>F.NIL</code>)
   * @param to upper limit for the definite case (or <code>F.NIL</code> for the indefinite sum)
   * @param forcedMethod one of <code>"Polynomial"</code>, <code>"Geometric"</code>,
   *        <code>"Gosper"</code> or <code>null</code> to run the full cascade
   * @return the closed form or <code>F.NIL</code>
   */
  private static IExpr summationByMethod(IExpr term, ISymbol var, IExpr from, IExpr to,
      String forcedMethod, EvalEngine engine) {
    if (term.isFree(var, true)) {
      return F.NIL;
    }
    IExpr antidiff = F.NIL;
    if (forcedMethod == null || forcedMethod.equals("Polynomial")) {
      antidiff = polynomialAntidifference(term, var, engine);
    }
    if (antidiff.isNIL() && (forcedMethod == null || forcedMethod.equals("Geometric"))) {
      antidiff = geometricAntidifference(term, var, engine);
    }
    if (antidiff.isNIL() && (forcedMethod == null || forcedMethod.equals("Gosper"))
        && !crossesCatalanStart(term, var, from)) {
      // the normal form and the key equation of a term with many free parameters can take very
      // long
      antidiff = TimeLimits.callOrNil(engine, () -> gosperAntidifference(term, var, engine),
          org.matheclipse.core.basic.MachineProfile.millis(GOSPER_MILLIS));
    }
    if (antidiff.isNIL()) {
      return F.NIL;
    }
    if (!verifyAntidifference(antidiff, term, var, engine)) {
      return F.NIL;
    }
    if (to.isNIL()) {
      return antidiff;
    }
    IExpr upper = F.xreplace(antidiff, var, F.Plus(to, F.C1));
    IExpr lower = F.xreplace(antidiff, var, from);
    IExpr result = engine.evaluate(F.Subtract(upper, lower));
    if (dependsOnBound(term, to)) {
      if (!agreesOnSmallBounds(result, term, var, from, to, engine)) {
        // the antidifference holds for a generic bound only
        return F.NIL;
      }
      if (!SumZeilberger.agreesForIntegerParameter(result, term, var, from, to, engine)) {
        // 0/0 for some integer values of a parameter
        return SumZeilberger.regularize(result, term, var, from, to, engine);
      }
    }
    return result;
  }

  /**
   * Check that <code>antidiff(var+1) - antidiff(var) == term</code>, i.e. that
   * {@code DifferenceDelta} of the antidifference returns the summand (left inverse property). A
   * symbolic <code>Simplify</code> is tried first; if that does not close to zero (e.g.
   * <code>(q1*q2)^i</code> vs. <code>q1^i*q2^i</code>) the identity is confirmed by numeric
   * sampling.
   */
  private static boolean verifyAntidifference(IExpr antidiff, IExpr term, ISymbol var,
      EvalEngine engine) {
    try {
      IExpr shifted = F.xreplace(antidiff, var, F.Plus(var, F.C1));
      IExpr residual = F.Subtract(F.Subtract(shifted, antidiff), term);
      if (engine.evaluate(F.Simplify(residual)).isZero()) {
        return true;
      }
      IAST scaleParts = F.List(shifted, antidiff, term);
      return numericallyZero(residual, scaleParts, var, engine)
          && !nonZeroAtSmallParameters(residual, scaleParts, engine);
    } catch (RuntimeException rex) {
      return false;
    }
  }

  /**
   * Confirm that <code>residual</code> vanishes by evaluating it at several integer points for
   * <code>var</code> with the remaining free symbols set to distinct sample values. Every sample
   * point has to be decided; a point which does not evaluate to a number leaves the identity
   * unconfirmed and fails the check.
   *
   * @param residual the expression which has to vanish
   * @param scaleParts the terms whose cancellation produces <code>residual</code>; their magnitude
   *        is the scale against which an inexact residual is compared
   * @param var the summation variable
   */
  private static boolean numericallyZero(IExpr residual, IAST scaleParts, ISymbol var,
      EvalEngine engine) {
    IAST variables = new VariablesSet(residual).getVarList();
    // The free parameters are sampled above every sample point of `var`, so that a factor like
    // Binomial(parameter, var) in the residual is not trivially zero at every one of them.
    int[] parameterValues = {11, 13, 17, 19, 23, 29, 31, 37, 41, 43};
    int[] varPoints = {5, 6, 7, 8};
    for (int varValue : varPoints) {
      IASTAppendable rules = F.ListAlloc(variables.size());
      rules.append(F.Rule(var, F.ZZ(varValue)));
      int p = 0;
      for (IExpr v : variables) {
        if (v.equals(var)) {
          continue;
        }
        if (p >= parameterValues.length) {
          // too many free parameters to sample
          return false;
        }
        rules.append(F.Rule(v, F.ZZ(parameterValues[p++])));
      }
      IExpr value = engine.evaluate(F.ReplaceAll(residual, rules));
      if (value.isNumber()) {
        if (!value.isZero()) {
          return false;
        }
        continue;
      }
      // Inexact fallback: compare the residual against the size of the terms which had to cancel.
      // An absolute Chop() would reject a correct antidifference as soon as those terms grow.
      double residualValue = numericAbs(value, engine);
      if (Double.isNaN(residualValue)) {
        return false;
      }
      double scale = 1.0;
      for (IExpr part : scaleParts) {
        double partValue = numericAbs(engine.evaluate(F.ReplaceAll(part, rules)), engine);
        if (Double.isNaN(partValue)) {
          return false;
        }
        scale = Math.max(scale, partValue);
      }
      if (residualValue > 1.0e-8 * scale) {
        return false;
      }
    }
    return true;
  }

  /**
   * The absolute value of <code>expr</code> as a <code>double</code>, or <code>Double.NaN</code> if
   * it does not evaluate to a finite real number.
   */
  private static double numericAbs(IExpr expr, EvalEngine engine) {
    try {
      IExpr value = engine.evalQuietNIL(F.N(F.Abs(expr)));
      if (value.isPresent() && value.isReal()) {
        double d = value.evalf();
        return Double.isFinite(d) ? d : Double.NaN;
      }
    } catch (RuntimeException rex) {
      //
    }
    return Double.NaN;
  }

  /**
   * Polynomial antidifference using Newton forward differences in the falling-factorial basis (no
   * Bernoulli numbers). A polynomial <code>p(var)</code> of degree <code>d</code> is
   * <code>Sum_{m=0..d} (Delta^m p)(0)/m! * FactorialPower(var, m)</code>, so its antidifference is
   * <code>Sum_{m=0..d} (Delta^m p)(0)/(m+1)! * FactorialPower(var, m+1)</code>.
   */
  private static IExpr polynomialAntidifference(IExpr term, ISymbol var, EvalEngine engine) {
    if (!engine.evalTrue(F.PolynomialQ(term, var))) {
      return F.NIL;
    }
    int d = degreeOf(term, var, engine);
    if (d < 0) {
      return F.NIL;
    }
    IASTAppendable result = F.PlusAlloc(d + 2);
    for (int m = 0; m <= d; m++) {
      // forward difference Delta^m p at 0 : Sum_{j=0..m} (-1)^(m-j) Binomial(m,j) p(j)
      IASTAppendable cm = F.PlusAlloc(m + 1);
      for (int j = 0; j <= m; j++) {
        IExpr pj = F.xreplace(term, var, F.ZZ(j));
        cm.append(F.Times(F.Power(F.CN1, F.ZZ(m - j)), F.Binomial(F.ZZ(m), F.ZZ(j)), pj));
      }
      IExpr cmValue = engine.evaluate(cm);
      if (cmValue.isZero()) {
        continue;
      }
      result.append(F.Times(F.Times(cmValue, F.Power(F.Factorial(F.ZZ(m + 1)), F.CN1)),
          F.FactorialPower(var, F.ZZ(m + 1))));
    }
    return engine.evaluate(result);
  }

  /**
   * Antidifference of <code>p(var) * r^var</code> with polynomial <code>p</code> and <code>r</code>
   * free of <code>var</code> (the bases of several <code>r^var</code> factors are combined). The
   * antidifference <code>q(var) r^var</code> is found from
   * <code>r*q(var+1) - q(var) == p(var)</code> by undetermined coefficients.
   */
  private static IExpr geometricAntidifference(IExpr term, ISymbol var, EvalEngine engine) {
    try {
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      IExpr rho = F.C1;
      IASTAppendable polyFactors = F.TimesAlloc(factors.size());
      for (IExpr f : factors) {
        if (f.isPower()) {
          IExpr base = f.base();
          IExpr expo = f.exponent();
          if (base.isFree(var, true)) {
            IExpr[] lin = expo.linear(var);
            if (lin != null && !lin[1].isZero()) {
              rho = F.Times(rho, F.Power(base, lin[1]));
              polyFactors.append(F.Power(base, lin[0]));
              continue;
            }
          }
        }
        if (f.isFree(var, true)) {
          polyFactors.append(f);
          continue;
        }
        if (engine.evalTrue(F.PolynomialQ(f, var))) {
          polyFactors.append(f);
          continue;
        }
        return F.NIL;
      }
      rho = engine.evaluate(rho);
      if (rho.isOne()) {
        // pure polynomial -> handled by the Polynomial method
        return F.NIL;
      }
      IExpr p = engine.evaluate(polyFactors);
      if (!engine.evalTrue(F.PolynomialQ(p, var))) {
        return F.NIL;
      }
      int d = degreeOf(p, var, engine);
      if (d < 0) {
        return F.NIL;
      }
      ISymbol[] coeff = new ISymbol[d + 1];
      IASTAppendable q = F.PlusAlloc(d + 1);
      IASTAppendable unknowns = F.ListAlloc(d + 1);
      for (int j = 0; j <= d; j++) {
        coeff[j] = F.Dummy("geo$" + j);
        q.append(F.Times(coeff[j], F.Power(var, F.ZZ(j))));
        unknowns.append(coeff[j]);
      }
      IExpr qVar = q;
      IExpr qShift = F.xreplace(qVar, var, F.Plus(var, F.C1));
      IExpr equation = F.Subtract(F.Subtract(F.Times(rho, qShift), qVar), p);
      IExpr solution = solveForUnknowns(equation, var, unknowns, engine);
      if (solution.isNIL()) {
        return F.NIL;
      }
      IExpr qSolved = substituteAndZero(qVar, solution, coeff, engine);
      return engine.evaluate(F.Times(qSolved, F.Power(rho, var)));
    } catch (RuntimeException rex) {
      return F.NIL;
    }
  }

  /**
   * Gosper's algorithm for indefinite summation of a hypergeometric term: term-ratio rationality
   * test, Gosper&ndash;Petkov&scaron;ek normal form via dispersion (resultant) and gcd peeling, and
   * the degree-bounded key equation solved by undetermined coefficients. Returns
   * <code>T = (b(var-1)/c(var)) * x(var) * term</code> with <code>T(var+1)-T(var) == term</code>.
   */
  private static IExpr gosperAntidifference(IExpr term, ISymbol var, EvalEngine engine) {
    try {
      if (term.isZero()) {
        return F.C0;
      }
      // term-ratio test: compute t(var+1)/t(var) deterministically per factor so that
      // factorial/polynomial-power ratios reduce exactly to rational functions of var
      IExpr[] ratioND = hypergeometricRatio(term, var, engine);
      if (ratioND == null) {
        return F.NIL;
      }
      IExpr[] normalForm = gosperNormalForm(ratioND[0], ratioND[1], var, engine);
      if (normalForm == null) {
        return F.NIL;
      }
      IExpr a = normalForm[0];
      IExpr b = normalForm[1];
      IExpr c = normalForm[2];
      // key equation: a(var) x(var+1) - b(var-1) x(var) = c(var)
      IExpr bShiftM1 = engine.evaluate(F.xreplace(b, var, F.Subtract(var, F.C1)));
      int maxDeg = gosperDegreeBound(a, bShiftM1, c, var, engine);
      if (maxDeg > 24) {
        maxDeg = 24;
      }
      for (int n = 0; n <= maxDeg; n++) {
        ISymbol[] coeff = new ISymbol[n + 1];
        IASTAppendable xpoly = F.PlusAlloc(n + 1);
        IASTAppendable unknowns = F.ListAlloc(n + 1);
        for (int j = 0; j <= n; j++) {
          coeff[j] = F.Dummy("gosX$" + j);
          xpoly.append(F.Times(coeff[j], F.Power(var, F.ZZ(j))));
          unknowns.append(coeff[j]);
        }
        IExpr xVar = xpoly;
        IExpr xShift = F.xreplace(xVar, var, F.Plus(var, F.C1));
        IExpr equation = F.Subtract(F.Subtract(F.Times(a, xShift), F.Times(bShiftM1, xVar)), c);
        IExpr solution = solveForUnknowns(equation, var, unknowns, engine);
        if (solution.isNIL()) {
          continue;
        }
        IExpr xSolved = substituteAndZero(xVar, solution, coeff, engine);
        if (xSolved.isZero()) {
          continue;
        }
        return engine.evaluate(F.Together(F.Times(bShiftM1, xSolved, F.Power(c, F.CN1), term)));
      }
      return F.NIL;
    } catch (RuntimeException rex) {
      return F.NIL;
    }
  }

  /**
   * The Gosper-Petkovsek normal form <code>a(var)/b(var)*c(var+1)/c(var)</code> of the ratio
   * <code>num/den</code> of polynomials in <code>var</code>: <code>a(var)</code> and
   * <code>b(var+j)</code> have no common factor for any integer <code>j &gt;= 0</code>.
   *
   * @return <code>{a, b, c}</code> or <code>null</code> if the shifts aren't found in time
   */
  static IExpr[] gosperNormalForm(IExpr num, IExpr den, ISymbol var, EvalEngine engine) {
    IExpr a = num;
    IExpr b = den;
    IExpr c = F.C1;
    int[] dispersion = dispersionSet(a, b, var, engine);
    if (dispersion == null) {
      return null;
    }
    for (int j : dispersion) {
      while (true) {
        engine.checkTimeLimit();
        IExpr bShiftJ = F.xreplace(b, var, F.Plus(var, F.ZZ(j)));
        IExpr g = engine.evaluate(F.PolynomialGCD(a, bShiftJ));
        if (degreeOf(g, var, engine) <= 0) {
          break;
        }
        a = engine.evaluate(F.PolynomialQuotient(a, g, var));
        IExpr gShiftMinusJ = F.xreplace(g, var, F.Subtract(var, F.ZZ(j)));
        b = engine.evaluate(F.PolynomialQuotient(b, gShiftMinusJ, var));
        IASTAppendable prod = F.TimesAlloc(j + 1);
        prod.append(c);
        for (int i = 1; i <= j; i++) {
          prod.append(F.xreplace(g, var, F.Subtract(var, F.ZZ(i))));
        }
        c = engine.evaluate(prod);
      }
    }
    return new IExpr[] {a, b, c};
  }

  /**
   * The term ratio <code>t(var+1)/t(var)</code> of a hypergeometric term as numerator/denominator
   * polynomials <code>{num, den}</code> in <code>var</code>, or <code>null</code> if the term is
   * not hypergeometric. The ratio is built factor-by-factor so that <code>Factorial</code> and
   * polynomial-power factors reduce exactly to rational functions.
   */
  static IExpr[] hypergeometricRatio(IExpr term, ISymbol var, EvalEngine engine) {
    IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    IExpr ratio = F.C1;
    for (IExpr f : factors) {
      IExpr factorRatio = factorRatio(f, var, engine);
      if (!factorRatio.isPresent()) {
        return null;
      }
      ratio = F.Times(ratio, factorRatio);
    }
    ratio = engine.evaluate(F.Together(ratio));
    IExpr num = engine.evaluate(F.Cancel(F.Numerator(ratio)));
    IExpr den = engine.evaluate(F.Cancel(F.Denominator(ratio)));
    if (den.isZero() || !engine.evalTrue(F.PolynomialQ(num, var))
        || !engine.evalTrue(F.PolynomialQ(den, var))) {
      return null;
    }
    return new IExpr[] {num, den};
  }

  /** The largest shift <code>m</code> of <code>(k+m)!</code> and degree in a partial sum. */
  private static final int MAX_PARTIAL_SUM_SHIFT = 20;

  /**
   * <code>Sum(c*x^k*p(k)/(k+m)!, {k, a, n})</code> for integers <code>a, m</code>, a polynomial
   * <code>p</code> and <code>c, x</code> free of <code>k</code>.
   * <p>
   * In the falling factorials of <code>j=k+m</code> the polynomial is
   * <code>Sum(d(i)*j!/(j-i)!)</code>, and <code>Sum(x^(j-i)/(j-i)!)</code> is a partial sum of the
   * exponential series up to <code>n+m-i</code>. They all differ by a few terms from
   * <code>Sum(x^l/l!, {l, 0, n}) == E^x*Gamma(n+1, x)/n!</code>.
   *
   * @return {@link F#NIL} if the summand isn't of this form
   */
  private static IExpr exponentialPartialSum(IExpr term, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!from.isInteger() || !to.isFree(k) || to.isNumericFunction(true)) {
      return F.NIL;
    }
    final IASTAppendable coefficient = F.TimesAlloc();
    final IASTAppendable others = F.TimesAlloc();
    final IExpr base = splitPowers(term, k, coefficient, others);
    if (base.isNIL()) {
      return F.NIL;
    }
    IExpr shift = F.NIL;
    final IASTAppendable polynomial = F.TimesAlloc(others.argSize());
    for (IExpr factor : others) {
      if (factor.isPower() && factor.exponent().isMinusOne()
          && factor.base().isAST(S.Factorial, 2) && shift.isNIL()) {
        final IExpr[] linear = factor.base().first().linear(k);
        if (linear == null || !linear[1].isOne() || !linear[0].isInteger()) {
          return F.NIL;
        }
        shift = linear[0];
      } else if (factor.isPolynomial(k)) {
        polynomial.append(factor);
      } else {
        return F.NIL;
      }
    }
    if (shift.isNIL()) {
      return F.NIL;
    }
    final int m = shift.toIntDefault();
    final int a = from.toIntDefault();
    final int start = a + m;
    if (Math.abs((long) m) > MAX_PARTIAL_SUM_SHIFT || a == Integer.MIN_VALUE || start < 0
        || start > 5 * MAX_PARTIAL_SUM_SHIFT) {
      return F.NIL;
    }
    final IExpr x = engine.evaluate(base);
    if (x.isZero()) {
      return F.NIL;
    }
    // p(j-m) divided by j, j-1, j-2, ...: the remainders are the coefficients d(i)
    IExpr rest = engine.evaluate(
        F.Expand(F.subst(polynomial.oneIdentity1(), k, F.Subtract(k, F.ZZ(m)))));
    final List<IExpr> falling = new ArrayList<IExpr>();
    while (!rest.isZero()) {
      if (falling.size() > MAX_PARTIAL_SUM_SHIFT) {
        return F.NIL;
      }
      final IExpr root = F.ZZ(falling.size());
      falling.add(engine.evaluate(F.subst(rest, k, root)));
      rest = engine
          .evaluate(F.Expand(F.PolynomialQuotient(rest, F.Subtract(k, root), k)));
    }
    IExpr series = F.C0;
    final IASTAppendable terms = F.PlusAlloc(16);
    for (int i = 0; i < falling.size(); i++) {
      final IExpr d = engine.evaluate(F.Times(falling.get(i), F.Power(x, i - m)));
      if (d.isZero()) {
        continue;
      }
      series = F.Plus(series, d);
      // the terms between the upper bounds n+m-i and n
      for (int l = 1; l <= m - i; l++) {
        final IExpr upper = F.Plus(to, F.ZZ(l));
        terms.append(F.Times(d, F.Power(x, upper), F.Power(F.Factorial(upper), F.CN1)));
      }
      for (int l = 0; l > m - i; l--) {
        final IASTAppendable product = F.TimesAlloc(-l);
        for (int q = 0; q > l; q--) {
          product.append(F.Plus(to, F.ZZ(q)));
        }
        terms.append(F.Times(F.CN1, d, product.oneIdentity1(), F.Power(x, F.Plus(to, F.ZZ(l))),
            F.Power(F.Factorial(to), F.CN1)));
      }
      // the terms before the lower bound
      for (int l = 0; l < start - i; l++) {
        terms.append(F.Times(F.CN1, d, F.Power(x, l), F.Power(F.Factorial(F.ZZ(l)), F.CN1)));
      }
    }
    series = engine.evaluate(F.Together(series));
    terms.append(
        F.Times(series, F.Exp(x), F.Gamma(F.Plus(to, F.C1), x), F.Power(F.Factorial(to), F.CN1)));
    return engine.evaluate(F.Times(coefficient.oneIdentity1(), engine.evaluate(terms)));
  }

  /**
   * Write a summand as <code>coefficient*base^k*others</code>.
   *
   * @param coefficient receives the factors which are free of <code>k</code>
   * @param others receives the factors which aren't powers of a constant base
   * @return the base, which is <code>1</code> without such powers, or {@link F#NIL} if an exponent
   *         isn't linear in <code>k</code> with integer coefficients
   */
  private static @AllowNIL IExpr splitPowers(IExpr term, ISymbol k, IASTAppendable coefficient,
      IASTAppendable others) {
    IExpr base = F.C1;
    for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
      if (factor.isFree(k)) {
        coefficient.append(factor);
      } else if (factor.isPower() && factor.base().isFree(k)) {
        final IExpr[] linear = factor.exponent().linear(k);
        if (linear == null || !linear[1].isInteger() || !linear[0].isInteger()) {
          return F.NIL;
        }
        base = F.Times(base, F.Power(factor.base(), linear[1]));
        coefficient.append(F.Power(factor.base(), linear[0]));
      } else {
        others.append(factor);
      }
    }
    return base;
  }

  /**
   * <code>Sum(c*x^k/(q*k+r)^s, {k, a, n}) == c/q^s*(x^a*LerchPhi(x,s,a+r/q) -
   * x^(n+1)*LerchPhi(x,s,n+1+r/q))</code> for rational numbers <code>q, r</code> with
   * <code>a+r/q&gt;0</code>, a positive integer <code>s</code> and a parameter <code>x</code> or a
   * number <code>x</code> with an absolute value below <code>1</code>.
   *
   * @return {@link F#NIL} if the summand isn't of this form
   */
  private static @AllowNIL IExpr lerchPartialSum(IExpr term, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!from.isInteger() || !to.isFree(k) || to.isNumericFunction(true) || !term.isTimes()) {
      return F.NIL;
    }
    final IASTAppendable coefficient = F.TimesAlloc();
    final IASTAppendable others = F.TimesAlloc();
    final IExpr base = splitPowers(term, k, coefficient, others);
    if (base.isNIL()) {
      return F.NIL;
    }
    IExpr denominator = F.NIL;
    IExpr s = F.NIL;
    for (IExpr factor : others) {
      if (factor.isPower() && factor.exponent().isInteger()
          && factor.exponent().isNegative() && denominator.isNIL()) {
        denominator = factor.base();
        s = factor.exponent().negate();
      } else {
        return F.NIL;
      }
    }
    if (denominator.isNIL()) {
      return F.NIL;
    }
    final IExpr[] linear = denominator.linear(k);
    if (linear == null || !linear[1].isRational() || !linear[0].isRational()) {
      return F.NIL;
    }
    final IExpr x = engine.evaluate(base);
    if (x.isNumericFunction(true) ? !engine.evalTrue(F.Less(F.Abs(x), F.C1)) || x.isZero()
        : x.isOne()) {
      return F.NIL;
    }
    final IExpr offset = engine.evaluate(F.Divide(linear[0], linear[1]));
    final IExpr first = engine.evaluate(F.Plus(from, offset));
    if (!first.isPositive()) {
      return F.NIL;
    }
    // Sum(x^k/(k+first)^s, {k, 0, Infinity})
    final IExpr whole = s.isOne() && first.isOne()
        ? F.Times(F.CN1, F.Power(x, F.Subtract(from, F.C1)), F.Log(F.Subtract(F.C1, x)))
        : first.isOne() ? F.Times(F.Power(x, F.Subtract(from, F.C1)), F.PolyLog(s, x))
            : F.Times(F.Power(x, from), F.LerchPhi(x, s, first));
    final IExpr next = F.Plus(to, F.C1);
    final IExpr tail =
        F.Times(F.Power(x, next), F.LerchPhi(x, s, F.Plus(next, offset)));
    return engine.evaluate(F.Times(coefficient.oneIdentity1(),
        F.Power(linear[1], s.negate()), F.Subtract(whole, tail)));
  }

  /**
   * Constructs a {@code DifferenceRoot} representation for sums of hypergeometric terms when
   * symbolic upper limits prevent a closed-form Gosper/Geometric evaluation.
   */
  private static IExpr differenceRootFallback(IExpr term, ISymbol var, IExpr from, IExpr to,
      EvalEngine engine) {
    if (from.isInteger()) {

      // Guard: Do not use DifferenceRoot for pure rational functions.
      // Gosper's algorithm and rationalSum() fully handle rational summations. Wrapping a failed
      // rational sum into a DifferenceRoot sequence just creates unsimplifiable noise.
      if (isRationalInVar(term, var, false, engine)) {
        return F.NIL;
      }
      // a parameter of the summand goes into the coefficients of the recurrence, where a
      // replacement doesn't reach it: Sum(Binomial(n,k)^2,{k,0,n}) /. n->3 kept n in its value
      IAST variables = new VariablesSet(term).getVarList();
      if (variables.argSize() != 1 || !variables.arg1().equals(var)
          || crossesCatalanStart(term, var, from)) {
        return F.NIL;
      }

      IExpr[] ratio = hypergeometricRatio(term, var, engine);
      if (ratio != null) {
        IExpr ratioNum = ratio[0];
        IExpr ratioDen = ratio[1];

        // the recurrence of the partial sums divides by f(k) through the term ratio: a zero of a
        // term, or of the ratio's numerator or denominator at an integer of the range, makes it
        // degenerate - Sum(k^2*Binomial(n,k),{k,0,n}) starts with f(0) == 0 and gave Indeterminate
        if (engine.evaluate(F.subst(term, var, from)).isZero()
            || hasIntegerRootFrom(ratioNum, var, (IInteger) from, engine)
            || hasIntegerRootFrom(ratioDen, var, (IInteger) from, engine)) {
          return F.NIL;
        }

        ISymbol y = F.y;
        ISymbol k = F.n;

        IExpr numK = F.subst(ratioNum, var, k);
        IExpr denK = F.subst(ratioDen, var, k);

        IExpr yK = F.unaryAST1(y, k);
        IExpr yKp1 = F.unaryAST1(y, F.Plus(k, F.C1));
        IExpr yKp2 = F.unaryAST1(y, F.Plus(k, F.C2));

        IExpr term1 = F.Times(denK, yKp2);
        IExpr term2 = F.Times(F.Plus(denK, numK), yKp1);
        IExpr term3 = F.Times(numK, yK);

        IExpr homoEq =
            F.Equal(engine.evaluate(F.Expand(F.Plus(term1, F.Negate(term2), term3))), F.C0);

        int a = from.toIntDefault();
        if (a != Integer.MIN_VALUE) {
          IExpr ic1 = F.Equal(F.unaryAST1(y, F.ZZ(a)), F.C0);
          IExpr f_a = engine.evaluate(F.subst(term, var, F.ZZ(a)));
          IExpr ic2 = F.Equal(F.unaryAST1(y, F.ZZ(a + 1)), f_a);

          IAST fun = F.Function(F.List(y, k), F.List(homoEq, ic1, ic2));

          IExpr dre = engine.evaluate(F.DifferenceRoot(fun));

          if (dre instanceof DifferenceRootExpr) {
            IExpr targetIndex = engine.evaluate(F.Plus(to, F.C1));
            return F.unaryAST1(dre, targetIndex);
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * <code>Sum(f(k), {k, -Infinity, to})</code> as sums with a finite lower bound:
   * <code>Sum(f(-k), {k, -to, Infinity})</code>, and for <code>to == Infinity</code>
   * <code>Sum(f(k), {k, 0, Infinity}) + Sum(f(-k), {k, 1, Infinity})</code>.
   *
   * @return {@link F#NIL} if a part has no closed form
   */
  private static IExpr reflectedSum(IExpr f, ISymbol k, IExpr to, EvalEngine engine) {
    IExpr reflected = F.subst(f, k, F.Negate(k));
    IExpr result;
    if (to.isInfinity()) {
      IExpr residues = cotangentResidueSum(f, k, engine);
      if (residues.isPresent()) {
        return residues;
      }
      final IExpr[] signed = withoutSign(f, k, engine);
      if (signed != null) {
        residues = residueSum(signed[1], k, true, engine);
        if (residues.isPresent()) {
          return engine.evaluate(F.Times(signed[0], residues));
        }
      }
      result = engine.evaluate(F.Plus(F.Sum(f, F.List(k, F.C0, F.CInfinity)),
          F.Sum(reflected, F.List(k, F.C1, F.CInfinity))));
      if (result.isPlus() && result.isFreeAST(S.Sum)) {
        // the two halves have the same transcendental parts: Pi*Coth(Pi)
        final IExpr halves = result;
        IExpr simplified = TimeLimits.callOrNil(engine,
            () -> engine.evaluate(F.Simplify(halves)),
            org.matheclipse.core.basic.MachineProfile.millis(SIMPLIFY_TAIL_MILLIS));
        if (simplified.isPresent() && simplified.leafCount() < result.leafCount()) {
          result = simplified;
        }
      }
    } else if (to.isInteger()) {
      result = engine.evaluate(F.Sum(reflected, F.List(k, F.Negate(to), F.CInfinity)));
    } else {
      return F.NIL;
    }
    return result.isFreeAST(S.Sum) ? result : F.NIL;
  }

  /**
   * <code>Sum(f, {k, -Infinity, Infinity})</code> of a rational function <code>f</code> without
   * integer poles whose denominator degree exceeds the numerator degree by 2 at least: minus the
   * sum of the residues of <code>Pi*Cot(Pi*k)*f(k)</code> at the poles of <code>f</code>.
   * <code>Sum(1/(k+1/3)^2, {k, -Infinity, Infinity}) == 4/3*Pi^2</code>.
   *
   * @return {@link F#NIL} if <code>f</code> isn't of this kind or its poles aren't explicit
   */
  private static IExpr cotangentResidueSum(IExpr f, ISymbol k, EvalEngine engine) {
    return residueSum(f, k, false, engine);
  }

  /**
   * The sum over all integers of <code>f(k)</code>, or of <code>(-1)^k*f(k)</code> with the
   * residues of <code>Pi*Csc(Pi*k)*f(k)</code> for an <code>alternating</code> sum, which converges
   * for <code>1/k</code> already.
   */
  private static IExpr residueSum(IExpr f, ISymbol k, boolean alternating, EvalEngine engine) {
    if (!isRationalFunction(f, k, engine)) {
      return F.NIL;
    }
    IExpr together = engine.evaluate(F.Together(f));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    int numeratorDegree = degreeOf(numerator, k, engine);
    int denominatorDegree = degreeOf(denominator, k, engine);
    if (numeratorDegree < 0 || denominatorDegree < numeratorDegree + (alternating ? 1 : 2)) {
      return F.NIL;
    }
    List<IExpr> roots = SumHypergeometric.roots(denominator, k, engine);
    if (roots == null || roots.isEmpty()) {
      return F.NIL;
    }
    IExpr leading =
        engine.evaluate(F.Coefficient(denominator, k, F.ZZ(denominatorDegree)));
    // the distinct poles and their orders
    List<IExpr> poles = new ArrayList<>();
    List<Integer> orders = new ArrayList<>();
    for (IExpr r : roots) {
      if (r.isInteger() || !r.isFree(x -> x.isAST(S.Root), true)) {
        return F.NIL;
      }
      int index = poles.indexOf(r);
      if (index < 0) {
        poles.add(r);
        orders.add(1);
      } else {
        orders.set(index, orders.get(index) + 1);
      }
    }
    IExpr cot = F.Times(S.Pi,
        alternating ? F.Csc(F.Times(S.Pi, k)) : F.Cot(F.Times(S.Pi, k)));
    IASTAppendable sum = F.PlusAlloc(poles.size());
    for (int i = 0; i < poles.size(); i++) {
      engine.checkTimeLimit();
      IASTAppendable others = F.TimesAlloc(poles.size() + 1);
      others.append(leading);
      for (int j = 0; j < poles.size(); j++) {
        if (j != i) {
          others.append(F.Power(F.Subtract(k, poles.get(j)), F.ZZ(orders.get(j))));
        }
      }
      int order = orders.get(i);
      // the residue at a pole of order m: D((k-r)^m*cot*f, {k, m-1})/(m-1)! at k == r
      IExpr g = F.Times(cot, numerator, F.Power(others, F.CN1));
      IExpr derivative = order > 1 ? F.D(g, F.List(k, F.ZZ(order - 1))) : g;
      sum.append(F.Divide(F.subst(engine.evaluate(derivative), k, poles.get(i)),
          F.Factorial(F.ZZ(order - 1))));
    }
    final IExpr value = engine.evaluate(F.Negate(sum));
    if (!value.isFree(k, true) || !value.isFree(Sum::isUndecided, true)) {
      return F.NIL;
    }
    IExpr simplified = TimeLimits.callOrNil(engine, () -> engine.evaluate(F.Simplify(value)),
        org.matheclipse.core.basic.MachineProfile.millis(SIMPLIFY_TAIL_MILLIS));
    return simplified.isPresent() && simplified.leafCount() <= value.leafCount() ? simplified
        : value;
  }

  /**
   * An integer pole of the summand on the range <code>from, from+1, ...</code>: the integer roots of
   * the linear factors of the denominator of <code>Together(f)</code>. A closed form of the sum
   * would step over the pole: <code>Sum(1/(k*(k+1)), {k, -1, n})</code> gave
   * <code>-1-1/(1+n)</code>.
   *
   * @return <code>ComplexInfinity</code> if the range reaches the pole (an integer or infinite
   *         upper bound), {@link S#Hold} if a symbolic upper bound may or may not reach it,
   *         {@link F#NIL} if no integer pole is on the range
   */
  private static IExpr poleOnRange(IExpr f, ISymbol var, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!from.isInteger() || f.isFree(var, true)) {
      return F.NIL;
    }
    // the arithmetic skeleton of f: a call like Sow(k^2) mustn't be evaluated with a symbolic k,
    // and Cos(Pi*k)/((k-3)*(k-2)) keeps the poles of its rational part
    final ISymbol call = F.Dummy("call");
    IExpr skeleton = F.subst(f,
        x -> x.isAST() && !x.isPlus() && !x.isTimes() && !x.isPower() ? call : F.NIL);
    IExpr denominator = engine.evaluate(F.Denominator(F.Together(skeleton)));
    List<IInteger> roots = integerRootsFrom(denominator, var, (IInteger) from, engine);
    if (roots == null) {
      return F.NIL;
    }
    boolean reached = false;
    for (IInteger root : roots) {
      if (to.isInfinity()) {
        reached = true;
      } else if (to.isInteger()) {
        if (!((IInteger) to).isLT(root)) {
          reached = true;
        }
      } else if (to.isFree(var, true)) {
        return S.Hold;
      }
    }
    return reached ? F.CComplexInfinity : F.NIL;
  }

  /**
   * Whether the polynomial <code>p</code> in <code>var</code> has a linear factor with an integer
   * root <code>&gt;= from</code>. A factor with other symbols in it, like <code>n-k</code>, has no
   * such root.
   */
  private static boolean hasIntegerRootFrom(IExpr p, ISymbol var, IInteger from,
      EvalEngine engine) {
    List<IInteger> roots = integerRootsFrom(p, var, from, engine);
    return roots == null ? !p.isFree(var, true) : !roots.isEmpty();
  }

  /**
   * The integer roots <code>&gt;= from</code> of the linear factors of the polynomial
   * <code>p</code> in <code>var</code>.
   *
   * @return <code>null</code> if <code>p</code> is free of <code>var</code> or can't be factored
   */
  private static List<IInteger> integerRootsFrom(IExpr p, ISymbol var, IInteger from,
      EvalEngine engine) {
    if (p.isFree(var, true)) {
      return null;
    }
    IExpr factors = engine.evaluate(F.FactorList(p));
    if (!factors.isList()) {
      return null;
    }
    List<IInteger> roots = new ArrayList<>();
    for (IExpr pair : (IAST) factors) {
      if (!pair.isList2() || pair.first().isFree(var, true)) {
        continue;
      }
      IExpr[] linear = pair.first().linear(var);
      if (linear == null) {
        continue;
      }
      IExpr root = engine.evaluate(F.Negate(F.Divide(linear[0], linear[1])));
      if (root.isInteger() && !((IInteger) root).isLT(from)) {
        IExpr exponent = pair.second();
        if (!exponent.isFree(var, true)) {
          // a power like k^(k-2) vanishes at its root k == 0 only if the exponent is positive
          // there: 0^(-2) is no zero of a denominator
          exponent = engine.evalQuiet(F.subst(exponent, var, root));
          if (!exponent.isPositiveResult()) {
            continue;
          }
        }
        roots.add((IInteger) root);
      }
    }
    return roots;
  }

  /** The ratio <code>f(var+1)/f(var)</code> of a single factor, or {@link F#NIL}. */
  private static IExpr factorRatio(IExpr f, ISymbol var, EvalEngine engine) {
    if (f.isFree(var, true)) {
      return F.C1;
    }
    // Factorial/Gamma/Binomial/Pochhammer factors (also raised to an integer power) reduce
    // exactly to a rational function of var via the shift ratio of their arguments.
    {
      IExpr base = f;
      IExpr expo = F.C1;
      if (f.isPower() && f.exponent().isInteger()) {
        base = f.base();
        expo = f.exponent();
      }
      IExpr special = specialHeadRatio(base, var, engine);
      if (special.isPresent()) {
        return engine.evaluate(F.Power(special, expo));
      }
    }
    if (f.isAST(S.Factorial, 2)) {
      IExpr arg = f.first();
      IExpr[] lin = arg.linear(var);
      if (lin != null) {
        int a = lin[1].toIntDefault();
        if (a >= 1 && a <= 8) {
          // (M+a)!/M! = (M+1)(M+2)...(M+a) with M = arg
          IASTAppendable prod = F.TimesAlloc(a);
          for (int i = 1; i <= a; i++) {
            prod.append(F.Plus(arg, F.ZZ(i)));
          }
          return engine.evaluate(prod);
        }
      }
      return F.NIL;
    }
    if (f.isPower()) {
      IExpr base = f.base();
      IExpr expo = f.exponent();
      if (base.isFree(var, true)) {
        IExpr[] lin = expo.linear(var);
        if (lin != null && !lin[1].isZero()) {
          return engine.evaluate(F.Power(base, lin[1]));
        }
        return F.NIL;
      }
      if (expo.isInteger() && engine.evalTrue(F.PolynomialQ(base, var))) {
        IExpr baseShift = F.xreplace(base, var, F.Plus(var, F.C1));
        return engine.evaluate(F.Power(F.Divide(baseShift, base), expo));
      }
      return F.NIL;
    }
    if (engine.evalTrue(F.PolynomialQ(f, var))) {
      IExpr fShift = F.xreplace(f, var, F.Plus(var, F.C1));
      return engine.evaluate(F.Divide(fShift, f));
    }
    if (!isPeriodicShift(f, var, engine) || !f.isFree(S.Piecewise, true)) {
      // a Piecewise term isn't hypergeometric: its ratio is a Piecewise, and a region where it
      // vanishes would divide by zero
      return F.NIL;
    }
    // generic fallback for other hypergeometric factors
    IExpr fShift = F.xreplace(f, var, F.Plus(var, F.C1));
    IExpr r = engine.evaluate(F.Together(F.Simplify(F.Divide(fShift, f))));
    IExpr rn = engine.evaluate(F.Cancel(F.Numerator(r)));
    IExpr rd = engine.evaluate(F.Cancel(F.Denominator(r)));
    if (engine.evalTrue(F.PolynomialQ(rn, var)) && engine.evalTrue(F.PolynomialQ(rd, var))) {
      return r;
    }
    return F.NIL;
  }

  /**
   * A trigonometric or hyperbolic factor has a rational shift ratio only if the shift
   * <code>var -&gt; var+1</code> moves its argument by a multiple of the half period, like in
   * <code>Cos(Pi*var)</code>. For any other argument, like <code>Sin(2*(k-var)*x)</code>, the factor
   * is no hypergeometric term and <code>Simplify()</code> of its ratio is only wasted time.
   *
   * @return <code>false</code> if <code>f</code> is a trigonometric or hyperbolic function whose
   *         ratio can't be rational, <code>true</code> otherwise
   */
  private static boolean isPeriodicShift(IExpr f, ISymbol var, EvalEngine engine) {
    final IExpr halfPeriod;
    if (f.isAST1() && f.isTrigFunction()) {
      halfPeriod = S.Pi;
    } else if (f.isAST1() && f.isHyperbolicFunction()) {
      halfPeriod = F.Times(F.CI, S.Pi);
    } else {
      return true;
    }
    IExpr[] lin = f.first().linear(var);
    if (lin == null) {
      return false;
    }
    return engine.evaluate(F.Divide(lin[1], halfPeriod)).isInteger();
  }

  /**
   * The shift ratio <code>g(var+1)/g(var)</code> as a rational function of <code>var</code> for the
   * "hypergeometric" heads <code>Factorial</code>, <code>Gamma</code>, <code>Binomial</code> and
   * <code>Pochhammer</code> with arguments that are linear in <code>var</code> with an integer slope,
   * or {@link F#NIL}
   */
  private static IExpr specialHeadRatio(IExpr base, ISymbol var, EvalEngine engine) {
    if (base.isAST(S.Factorial, 2)) {
      IExpr arg = base.first();
      Integer s = shiftSlope(arg, var);
      if (s == null) {
        return F.NIL;
      }
      // arg! = Gamma(arg+1)
      return gammaShiftRatio(F.Plus(arg, F.C1), s, engine);
    }
    if (base.isAST(S.Gamma, 2)) {
      IExpr arg = base.first();
      Integer s = shiftSlope(arg, var);
      if (s == null) {
        return F.NIL;
      }
      return gammaShiftRatio(arg, s, engine);
    }
    if (base.isAST(S.Binomial, 3)) {
      IExpr n = base.first();
      IExpr m = base.second();
      Integer sn = shiftSlope(n, var);
      Integer sm = shiftSlope(m, var);
      if (sn == null || sm == null) {
        return F.NIL;
      }
      // Binomial(n,m) = Gamma(n+1)/(Gamma(m+1)*Gamma(n-m+1))
      IExpr g1 = gammaShiftRatio(F.Plus(n, F.C1), sn, engine);
      IExpr g2 = gammaShiftRatio(F.Plus(m, F.C1), sm, engine);
      IExpr g3 = gammaShiftRatio(F.Plus(F.Subtract(n, m), F.C1), sn - sm, engine);
      return engine.evaluate(F.Times(g1, F.Power(g2, F.CN1), F.Power(g3, F.CN1)));
    }
    if (base.isAST(S.CatalanNumber, 2)) {
      // CatalanNumber(n) = Binomial(2*n,n)/(n+1)
      IExpr n = base.first();
      Integer s = shiftSlope(n, var);
      if (s == null) {
        return F.NIL;
      }
      final IExpr twice = engine.evaluate(F.Expand(F.Times(F.C2, n)));
      IExpr binomial = specialHeadRatio(F.Binomial(twice, n), var, engine);
      return binomial.isPresent()
          ? engine.evaluate(F.Times(binomial, F.Plus(n, F.C1),
              F.Power(F.Plus(n, F.ZZ(s + 1)), F.CN1)))
          : F.NIL;
    }
    if (base.isAST(S.Pochhammer, 3)) {
      IExpr x = base.first();
      IExpr m = base.second();
      Integer sx = shiftSlope(x, var);
      Integer sm = shiftSlope(m, var);
      if (sx == null || sm == null) {
        return F.NIL;
      }
      // Pochhammer(x,m) = Gamma(x+m)/Gamma(x)
      IExpr g1 = gammaShiftRatio(F.Plus(x, m), sx + sm, engine);
      IExpr g2 = gammaShiftRatio(x, sx, engine);
      return engine.evaluate(F.Times(g1, F.Power(g2, F.CN1)));
    }
    return F.NIL;
  }

  /**
   * Whether the range from the integer <code>from</code> on may hold a negative and a nonnegative
   * index <code>n</code> of a factor <code>CatalanNumber(n)</code>. The ratio
   * <code>2*(2*n+1)/(n+2)</code> of consecutive numbers doesn't hold for the step from
   * <code>CatalanNumber(-1) == -1</code> to <code>CatalanNumber(0) == 1</code>.
   */
  private static boolean crossesCatalanStart(IExpr term, ISymbol var, IExpr from) {
    if (!from.isInteger()) {
      return false;
    }
    return term.has(x -> {
      if (!x.isAST(S.CatalanNumber, 2)) {
        return false;
      }
      final IExpr[] linear = x.first().linear(var);
      if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
          || linear[1].isZero()) {
        return false;
      }
      return linear[1].isNegative() || linear[0].plus(linear[1].times(from)).isNegative();
    }, false);
  }

  /**
   * The integer slope <code>c</code> of a linear argument <code>c*var + d</code>, or
   * <code>null</code> if the argument is not linear with an integer slope in <code>var</code>.
   */
  private static Integer shiftSlope(IExpr arg, ISymbol var) {
    IExpr[] lin = arg.linear(var);
    if (lin == null && arg.isTimes()) {
      // 2*(n-k)
      lin = F.evalExpand(arg).linear(var);
    }
    if (lin == null) {
      return null;
    }
    int s = lin[1].toIntDefault();
    if (s == Integer.MIN_VALUE) {
      return null;
    }
    return Integer.valueOf(s);
  }

  /**
   * <code>Gamma(x+s)/Gamma(x)</code> expanded as a rational function using rising/falling
   * factorials for the integer shift <code>s</code>.
   */
  static IExpr gammaShiftRatio(IExpr x, int s, EvalEngine engine) {
    if (s == 0) {
      return F.C1;
    }
    IASTAppendable prod = F.TimesAlloc(Math.abs(s));
    if (s > 0) {
      // Gamma(x+s)/Gamma(x) = x*(x+1)*...*(x+s-1)
      for (int i = 0; i < s; i++) {
        prod.append(F.Plus(x, F.ZZ(i)));
      }
      return engine.evaluate(prod);
    }
    // Gamma(x+s)/Gamma(x) = 1/((x-1)*(x-2)*...*(x+s))
    for (int i = 1; i <= -s; i++) {
      prod.append(F.Plus(x, F.ZZ(-i)));
    }
    return engine.evaluate(F.Power(prod, F.CN1));
  }

  /**
   * The bound of the degree of a polynomial solution <code>x</code> of Gosper's key equation
   * <code>a(var)*x(var+1) - bShift(var)*x(var) == c(var)</code> with <code>bShift = b(var-1)</code>.
   * With <code>d</code> the larger degree of <code>a</code> and <code>bShift</code> it is
   * <code>deg(c)-d</code> if their degrees or leading coefficients differ; else, with
   * <code>a = lambda*var^d+alpha*var^(d-1)+...</code> and
   * <code>bShift = lambda*var^d+beta*var^(d-1)+...</code>, the larger of <code>deg(c)-d+1</code> and
   * <code>(beta-alpha)/lambda</code> if that is a nonnegative integer. A negative bound means that
   * there is no solution; the linear system for a large degree with free parameters can take
   * seconds.
   */
  static int gosperDegreeBound(IExpr a, IExpr bShift, IExpr c, ISymbol var,
      EvalEngine engine) {
    // expanded, so that the degrees and the comparison of the leading coefficients don't depend
    // on how the parameters are written, like (1+m)^2 and 1+2*m+m^2
    a = engine.evaluate(F.Expand(a));
    bShift = engine.evaluate(F.Expand(bShift));
    c = engine.evaluate(F.Expand(c));
    int da = degreeOf(a, var, engine);
    int db = degreeOf(bShift, var, engine);
    int dc = degreeOf(c, var, engine);
    if (da < 0 || db < 0 || dc < 0) {
      return Math.max(Math.max(da, db), dc) + 2;
    }
    int d = Math.max(da, db);
    IExpr lambda = engine.evaluate(F.Coefficient(a, var, F.ZZ(d)));
    if (da != db || !engine
        .evaluate(F.Together(F.Subtract(lambda, F.Coefficient(bShift, var, F.ZZ(d))))).isZero()) {
      return dc - d;
    }
    int bound = dc - d + 1;
    if (d > 0) {
      IExpr alpha = F.Coefficient(a, var, F.ZZ(d - 1));
      IExpr beta = F.Coefficient(bShift, var, F.ZZ(d - 1));
      int root = engine.evaluate(F.Together(F.Divide(F.Subtract(beta, alpha), lambda)))
          .toIntDefault();
      if (root != Integer.MIN_VALUE && root > bound) {
        bound = root;
      }
    }
    return bound;
  }

  /**
   * Solve the polynomial identity <code>equation(var) == 0</code> (which must hold for all
   * <code>var</code>) for the given <code>unknowns</code>. An equation with rational coefficients
   * in its symbols is solved exactly by {@link #solveByNullSpace(IExpr, ISymbol, IAST, EvalEngine)}.
   * Otherwise, with free parameters in the equation it is solved as the linear system of the
   * coefficients of <code>var</code>, so that the parameters stay arbitrary, and without them the
   * {@link SolveAlways} builtin is used first, with the linear system as the fallback. Returns the
   * first solution (a list of rules) or <code>F.NIL</code>.
   */
  private static IExpr solveForUnknowns(IExpr equation, ISymbol var, IAST unknowns,
      EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(equation));
    IExpr exact = solveByNullSpace(expanded, var, unknowns, engine);
    if (exact != null) {
      return exact;
    }
    if (hasFreeParameters(expanded, var, unknowns)) {
      // the equation is linear in the unknowns: SolveAlways would treat the free parameters as
      // unknowns too, which can take very long, and a solution which fixes a parameter doesn't
      // give an antidifference for all its values
      return solveCoefficientSystem(expanded, var, unknowns, engine);
    }

    // 1) SolveAlways(equation == 0, var): values of the parameters making the identity hold for all
    // values of var.
    // an ansatz which has no solution only means the method doesn't apply: no message
    IExpr solveAlways = engine.evalQuiet(solveAlways(F.Equal(expanded, F.C0), var));
    if (solveAlways.isList() && solveAlways.size() >= 2 && solveAlways.first().isList()
        && solvesUnknownsOnly(solveAlways.first(), unknowns)) {
      return solveAlways.first();
    }

    // 2) Fallback: set every coefficient of var to zero and solve the linear system for the
    // unknowns explicitly (keeps free summand parameters symbolic).
    return solveCoefficientSystem(expanded, var, unknowns, engine);
  }

  /**
   * Solve the linear system of the coefficients of <code>var</code> in <code>expanded</code>, an
   * equation <code>L(x) - c == 0</code> which is linear in the <code>unknowns</code> <code>x</code>,
   * with {@link RecurrenceHyper#linearNullSpace(IExpr, ISymbol, List, EvalEngine)}: a null vector
   * of the homogeneous <code>L(x) - t*c</code> with <code>t != 0</code> gives the solution
   * <code>x/t</code>. Unknowns which the system leaves free get the value 0.
   *
   * @return the solution as a list of rules, {@link F#NIL} if there is none, or <code>null</code>
   *         if the equation isn't a polynomial with rational coefficients in its symbols
   */
  private static IExpr solveByNullSpace(IExpr expanded, ISymbol var, IAST unknowns,
      EvalEngine engine) {
    List<ISymbol> columns = new ArrayList<>(unknowns.argSize() + 1);
    IASTAppendable zeros = F.ListAlloc(unknowns.argSize());
    for (IExpr unknown : unknowns) {
      if (!unknown.isSymbol()) {
        return null;
      }
      columns.add((ISymbol) unknown);
      zeros.append(F.Rule(unknown, F.C0));
    }
    // E(x) + (t-1)*E(0) == L(x) - t*c
    ISymbol t = F.Dummy("gosT");
    columns.add(t);
    IExpr constant = engine.evaluate(F.ReplaceAll(expanded, zeros));
    IExpr homogeneous =
        engine.evaluate(F.Expand(F.Plus(expanded, F.Times(F.Plus(t, F.CN1), constant))));
    List<IExpr[]> basis = RecurrenceHyper.linearNullSpace(homogeneous, var, columns, engine);
    if (basis == null) {
      return null;
    }
    int last = columns.size() - 1;
    for (IExpr[] vector : basis) {
      if (vector[last].isZero()) {
        continue;
      }
      IASTAppendable rules = F.ListAlloc(last);
      for (int j = 0; j < last; j++) {
        rules.append(
            F.Rule(columns.get(j), engine.evaluate(F.Together(F.Divide(vector[j], vector[last])))));
      }
      return rules;
    }
    return F.NIL;
  }

  /** Whether <code>expr</code> has symbols besides <code>var</code> and the <code>unknowns</code>. */
  private static boolean hasFreeParameters(IExpr expr, ISymbol var, IAST unknowns) {
    return new VariablesSet(expr).getVarList()
        .exists(v -> !v.equals(var) && !unknowns.contains(v));
  }

  /**
   * Solve the linear system of the coefficients of <code>var</code> in <code>expanded</code> for
   * the <code>unknowns</code>.
   *
   * @return the first solution or {@link F#NIL}
   */
  private static IExpr solveCoefficientSystem(IExpr expanded, ISymbol var, IAST unknowns,
      EvalEngine engine) {
    IExpr coefficients = engine.evaluate(F.CoefficientList(expanded, var));
    if (!coefficients.isList()) {
      return F.NIL;
    }
    IAST coeffList = (IAST) coefficients;
    IASTAppendable equations = F.ListAlloc(coeffList.argSize());
    for (IExpr cf : coeffList) {
      equations.append(F.Equal(cf, F.C0));
    }
    IExpr solutions = engine.evalQuiet(F.SolveDistinct(equations, unknowns));
    if (solutions.isList() && solutions.size() >= 2 && solutions.first().isList()) {
      return solutions.first();
    }
    return F.NIL;
  }

  /** Build a <code>SolveAlways(equation, var)</code> expression. */
  private static IExpr solveAlways(IExpr equation, ISymbol var) {
    IASTAppendable ast = F.ast(S.SolveAlways);
    ast.append(equation);
    ast.append(var);
    return ast;
  }

  /**
   * Check that the solution <code>ruleList</code> contains a rule for every requested unknown and
   * no other rule. A rule for a free parameter of the summand, like <code>m-&gt;0</code>, makes the
   * antidifference hold for that value only.
   */
  private static boolean solvesUnknownsOnly(IExpr ruleList, IAST unknowns) {
    if (!ruleList.isList()) {
      return false;
    }
    for (IExpr rule : (IAST) ruleList) {
      if (!rule.isRuleAST() || !unknowns.contains(rule.first())) {
        return false;
      }
    }
    for (IExpr unknown : unknowns) {
      boolean found = false;
      for (IExpr rule : (IAST) ruleList) {
        if (rule.isRuleAST() && rule.first().equals(unknown)) {
          found = true;
          break;
        }
      }
      if (!found) {
        return false;
      }
    }
    return true;
  }

  /**
   * Apply a solution rule list to <code>template</code>, then set any still unresolved
   * <code>unknowns</code> to zero (the homogeneous freedom).
   */
  private static IExpr substituteAndZero(IExpr template, IExpr solution, ISymbol[] unknowns,
      EvalEngine engine) {
    IExpr substituted = engine.evaluate(F.ReplaceAll(template, solution));
    IASTAppendable zeroRules = F.ListAlloc(unknowns.length);
    for (ISymbol unknown : unknowns) {
      zeroRules.append(F.Rule(unknown, F.C0));
    }
    return engine.evaluate(F.ReplaceAll(substituted, zeroRules));
  }

  /**
   * The (integer) degree of <code>poly</code> in <code>var</code> or a negative number if it cannot
   * be determined.
   */
  static int degreeOf(IExpr poly, ISymbol var, EvalEngine engine) {
    int d = engine.evaluate(F.Exponent(poly, var)).toIntDefault();
    return d == Integer.MIN_VALUE ? -1 : d;
  }

  /**
   * The shifts <code>j &gt;= 0</code> for which <code>a(var)</code> and <code>b(var+j)</code> have a
   * common factor, in descending order and with <code>0</code>. If both polynomials split into
   * linear factors <code>var+alpha</code> and <code>var+beta</code>, these are the integer
   * differences <code>alpha-beta</code>; otherwise the non-negative integer roots of the resultant
   * of <code>a(var)</code> and <code>b(var+h)</code> in <code>h</code>. A resultant with many free
   * parameters can take very long, so it gets a time limit.
   *
   * @return <code>null</code> if the resultant doesn't finish in time
   */
  private static int[] dispersionSet(IExpr a, IExpr b, ISymbol var, EvalEngine engine) {
    List<IExpr> alphas = linearFactorRoots(a, var, engine);
    List<IExpr> betas = alphas == null ? null : linearFactorRoots(b, var, engine);
    if (betas != null) {
      java.util.TreeSet<Integer> shifts = new java.util.TreeSet<>();
      shifts.add(0);
      for (IExpr alpha : alphas) {
        for (IExpr beta : betas) {
          // a(var) has the root -alpha, b(var+j) the root -beta-j
          int j = engine.evaluate(F.Expand(F.Subtract(alpha, beta))).toIntDefault();
          if (j != Integer.MIN_VALUE && j >= 0) {
            shifts.add(j);
          }
        }
      }
      return shifts.descendingSet().stream().mapToInt(Integer::intValue).toArray();
    }
    ISymbol h = F.Dummy("gosH");
    IExpr bShiftH = F.xreplace(b, var, F.Plus(var, h));
    IExpr resultant = TimeLimits.callOrNil(engine,
        () -> engine.evaluate(F.Resultant(a, bShiftH, var)),
        org.matheclipse.core.basic.MachineProfile.millis(SYMBOLIC_BOUND_MILLIS));
    if (resultant.isNIL()) {
      return null;
    }
    return nonNegativeIntegerRoots(resultant, h, engine);
  }

  /**
   * The roots <code>-alpha</code> of a polynomial in <code>var</code> written as a product of powers
   * of factors <code>c*(var+alpha)</code> and factors free of <code>var</code>, as the
   * <code>alpha</code>'s.
   *
   * @return <code>null</code> if <code>poly</code> has a factor of a higher degree or
   *         <code>Factor</code> doesn't finish in time
   */
  static List<IExpr> linearFactorRoots(IExpr poly, ISymbol var, EvalEngine engine) {
    List<Map.Entry<IExpr, Integer>> factors = factorPowers(poly, var,
        org.matheclipse.core.basic.MachineProfile.millis(SIMPLIFY_TAIL_MILLIS), engine);
    if (factors == null) {
      return null;
    }
    List<IExpr> result = new ArrayList<>();
    for (Map.Entry<IExpr, Integer> entry : factors) {
      IExpr[] linear = entry.getKey().linear(var);
      if (linear == null || linear[1].isZero() || !linear[1].isFree(var, true)) {
        return null;
      }
      IExpr alpha = engine.evaluate(F.Divide(linear[0], linear[1]));
      for (int i = 0; i < entry.getValue(); i++) {
        result.add(alpha);
      }
    }
    return result;
  }

  /**
   * The factors of <code>Factor(poly)</code> which depend on <code>var</code>, in the order of the
   * product, each with its positive integer exponent as multiplicity.
   *
   * @return <code>null</code> if <code>Factor</code> doesn't finish within <code>millis</code>
   */
  static List<Map.Entry<IExpr, Integer>> factorPowers(IExpr poly, ISymbol var, long millis,
      EvalEngine engine) {
    IExpr factored =
        TimeLimits.callOrNil(engine, () -> engine.evaluate(F.Factor(poly)), millis);
    if (factored.isNIL()) {
      return null;
    }
    List<Map.Entry<IExpr, Integer>> result = new ArrayList<>();
    IAST factors = factored.isTimes() ? (IAST) factored : F.Times(factored);
    for (IExpr factor : factors) {
      IExpr base = factor;
      int multiplicity = 1;
      if (factor.isPower() && factor.exponent().isInteger() && factor.exponent().isPositive()) {
        base = factor.base();
        multiplicity = factor.exponent().toIntDefault();
      }
      if (!base.isFree(var, true)) {
        result.add(Map.entry(base, multiplicity));
      }
    }
    return result;
  }

  /**
   * Non-negative integer roots <code>j</code> (descending, always including <code>0</code>) of the
   * dispersion polynomial <code>poly(h)</code>.
   */
  private static int[] nonNegativeIntegerRoots(IExpr poly, ISymbol h, EvalEngine engine) {
    java.util.TreeSet<Integer> roots = new java.util.TreeSet<>();
    roots.add(0);
    if (!poly.isZero() && !poly.isFree(h, true)) {
      IExpr solutions = engine.evalQuiet(F.SolveDistinct(F.Equal(poly, F.C0), h));
      if (solutions.isList()) {
        for (IExpr s : (IAST) solutions) {
          if (s.isList() && s.size() >= 2 && s.first().isRuleAST()) {
            int value = engine.evaluate(s.first().second()).toIntDefault();
            if (value != Integer.MIN_VALUE && value >= 0) {
              roots.add(value);
            }
          }
        }
      }
    }
    int[] result = new int[roots.size()];
    int index = 0;
    for (Integer value : roots.descendingSet()) {
      result[index++] = value;
    }
    return result;
  }

  /** Evaluate built-in rules and define Attributes for a function. */
  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDALL);
    setOptions(newSymbol, defaultOptions());
    MATCHER1 = Suppliers.memoize(SumRules::init1);
  }
}
