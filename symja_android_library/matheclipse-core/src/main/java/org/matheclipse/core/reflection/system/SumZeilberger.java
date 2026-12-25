package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Zeilberger's algorithm (creative telescoping) for a definite sum
 * <code>S(n) = Sum(F(n,k), {k, from, to(n)})</code> of a term <code>F(n,k)</code> which is
 * hypergeometric in <code>n</code> and in <code>k</code>.
 *
 * <p>
 * For the order <code>J</code> it looks for coefficients <code>sigma_j(n)</code>, free of
 * <code>k</code>, such that <code>t(k) = Sum(sigma_j(n)*F(n+j,k), {j, 0, J})</code> has a
 * hypergeometric antidifference in <code>k</code>. With <code>t(k) = P(k)*Fbar(k)</code>, where
 * the polynomial <code>P(k)</code> is linear in the <code>sigma_j</code>, Gosper's key equation
 * <code>a(k)*x(k+1) - b(k-1)*x(k) = c(k)*P(k)</code> for the normal form
 * <code>a(k)/b(k)*c(k+1)/c(k)</code> of the ratio of <code>Fbar(k)</code> is a homogeneous linear
 * system in the coefficients of the polynomial <code>x(k)</code> and the <code>sigma_j</code>. A
 * solution with a nonzero <code>sigma</code> gives the recurrence
 * <code>Sum(sigma_j(n)*S(n+j), {j, 0, J}) == 0</code> when the boundary terms of the telescoping
 * sum vanish. Instead of a proof of that, the recurrence is checked on the sums written out for the
 * first values of <code>n</code>.
 *
 * <p>
 * A recurrence of order 1, <code>S(n+1) == R(n)*S(n)</code> with a rational function
 * <code>R(n)</code> which splits into linear factors, gives the closed form
 * <code>S(n0)*Product(R(i), {i, n0, n-1})</code> written with Pochhammer symbols and factorials.
 * For a recurrence of order 2 or 3 the hypergeometric solutions found by {@link RecurrenceHyper} are
 * fitted to the sums written out for the first values of <code>n</code>; the sum has a closed form
 * if it is a linear combination of them.
 *
 * <p>
 * A summand with a free parameter which is only defined for integer values of it, like
 * <code>Binomial(n-2*k, m)</code>, is checked with integer values. A product form starting at the
 * first value of <code>n</code> would be 0/0 for an integer parameter, so the closed form of a
 * recurrence of order 1 is built with factorials and normalized by the recurrence in the parameter.
 */
final class SumZeilberger {

  /** The highest order of the recurrence which is searched for. */
  private static final int MAX_ORDER = 3;

  /** The largest degree of the polynomial <code>x(k)</code> in the key equation. */
  private static final int MAX_DEGREE = 12;

  /** The largest integer difference of two linear factors which are multiplied out. */
  private static final int MAX_PAIR_SHIFT = 16;

  /** The number of values of <code>n</code> at which the recurrence is checked. */
  private static final int CHECK_POINTS = 6;

  /** The number of values of <code>n</code> beyond the fitted ones in the fit of the solutions. */
  private static final int FIT_CHECKS = 3;

  /** The time budget of the search for a recurrence of an order from 2 on. */
  private static final long HIGHER_ORDER_MILLIS = 1_000L;

  /** The time budget of a simplification of a closed form. */
  private static final long SIMPLIFY_MILLIS = 1_000L;

  /** The time budget of the algorithm. */
  private static final long MILLIS = 5_000L;

  /** Values of the free parameters of the summand in the check of the recurrence. */
  private static final IExpr[] PARAMETER_VALUES = {F.QQ(2, 7), F.QQ(3, 11), F.QQ(5, 13),
      F.QQ(7, 17), F.QQ(9, 19), F.QQ(11, 23), F.QQ(13, 29), F.QQ(17, 31)};

  /** Values of integer parameters of the summand in the check of a recurrence. */
  private static final int[] INTEGER_VALUES = {2, 3, 4, 5, 6, 7, 8, 9};

  /** The value of the symbol of the upper bound in the check of a recurrence in a parameter. */
  private static final int BOUND_VALUE = 9;

  /** The values of an integer parameter at which a closed form is compared with the sums. */
  private static final int PARAMETER_CHECKS = 5;

  /** The largest number of factors whose Gamma functions are tried in both orientations. */
  private static final int MAX_REFLECTED_FACTORS = 6;

  private final IExpr term;
  private final ISymbol k;
  /** The symbol of the recurrence: the symbol of the upper bound or an integer parameter. */
  private final ISymbol n;
  private final IExpr from;
  private final IExpr to;
  private final EvalEngine engine;
  /** The symbol of the upper bound <code>to</code>. */
  private final ISymbol bound;
  /**
   * Whether the free parameters take integer values in the checks: the summand isn't defined for
   * other values, like <code>Binomial(n-2*k, m)</code> at <code>n-2*k == -1</code>.
   */
  private boolean integerParameters;
  /**
   * Whether the sums written out have values for rational values of the free parameters, like
   * <code>Sum(Binomial(k, 2/7), ...)</code> with <code>Gamma</code> and <code>Pi</code> in it,
   * although the checks use integer values.
   */
  private boolean definedForRationalParameters;
  /** The sums written out in the checks with an integer parameter. */
  private final java.util.Map<String, IExpr> gridSums = new java.util.HashMap<>();

  private SumZeilberger(IExpr term, ISymbol k, ISymbol n, ISymbol bound, IExpr from, IExpr to,
      EvalEngine engine) {
    this.term = term;
    this.k = k;
    this.n = n;
    this.bound = bound;
    this.from = from;
    this.to = to;
    this.engine = engine;
  }

  /**
   * The closed form of <code>Sum(term, {k, from, to})</code> by a recurrence of order 1 to 3 in the
   * symbol <code>n</code> of the upper bound <code>to = c*n+d</code> (integers <code>c &gt; 0</code>,
   * <code>d</code>).
   *
   * @return {@link F#NIL} if the sum isn't of this kind, no recurrence is found or it doesn't give
   *         a closed form
   */
  static @AllowNIL IExpr sum(IExpr term, ISymbol k, IExpr from, IExpr to, EvalEngine engine) {
    if (!from.isInteger() || to.isNumber() || !to.isFree(k, true)) {
      return F.NIL;
    }
    ISymbol n = upperBoundSymbol(to);
    if (n == null || term.isFree(n, true)) {
      return F.NIL;
    }
    SumZeilberger zeilberger = new SumZeilberger(term, k, n, n, from, to, engine);
    return TimeLimits.callOrNil(engine, zeilberger::closedForm, MachineProfile.millis(MILLIS));
  }

  private @AllowNIL IExpr closedForm() {
    integerParameters = undefinedForRationalParameters();
    IExpr[] sigma = recurrence(1);
    if (sigma != null && sigma.length > 2) {
      // the recurrence of order 1 with the terms at the bounds annihilated; without a closed form
      // from it a recurrence of a higher order is searched
      if (integerParameters) {
        return F.NIL;
      }
      IExpr result = hyperForm(sigma);
      if (result.isPresent()) {
        return result;
      }
      sigma = higherOrderRecurrence();
      return sigma == null ? F.NIL : hyperForm(sigma);
    }
    if (sigma != null) {
      IExpr ratio = engine.evaluate(F.Together(F.Divide(F.Negate(sigma[0]), sigma[1])));
      if (!integerParameters) {
        return productForm(ratio);
      }
      IExpr result = parameterForm(ratio);
      return result.isPresent() && agreesForRationalParameters(result) ? result : F.NIL;
    }
    if (integerParameters) {
      return F.NIL;
    }
    sigma = higherOrderRecurrence();
    return sigma == null ? F.NIL : hyperForm(sigma);
  }

  /**
   * The recurrence of the lowest order from 2 to {@link #MAX_ORDER}, searched with one time limit
   * {@link #HIGHER_ORDER_MILLIS} for all orders: the linear systems of the higher orders for a
   * summand without such a recurrence can take seconds.
   *
   * @return <code>null</code> if none is found in time
   */
  private IExpr[] higherOrderRecurrence() {
    IExpr found = TimeLimits.callOrNil(engine, () -> {
      for (int order = 2; order <= MAX_ORDER; order++) {
        IExpr[] sigma = recurrence(order);
        if (sigma != null) {
          return F.List(sigma);
        }
      }
      return F.NIL;
    }, MachineProfile.millis(HIGHER_ORDER_MILLIS));
    if (!found.isList()) {
      return null;
    }
    IExpr[] sigma = new IExpr[found.argSize()];
    for (int j = 0; j < sigma.length; j++) {
      sigma[j] = ((IAST) found).get(j + 1);
    }
    return sigma;
  }

  /**
   * Whether the sum written out is no number for rational values of the free parameters, but for
   * integer values. If it has an exact value with <code>Gamma</code> or <code>Pi</code> for the
   * rational values, {@link #definedForRationalParameters} is set: a closed form found with integer
   * values must hold for the rational values too.
   */
  private boolean undefinedForRationalParameters() {
    IAST variables = new VariablesSet(term).getVarList();
    if (!variables.exists(v -> !v.equals(n) && !v.equals(k))) {
      return false;
    }
    int first = firstValue();
    if (first == Integer.MIN_VALUE) {
      return false;
    }
    integerParameters = false;
    IExpr rational = checkSum(checkValues(variables), first + 2);
    if (rational.isNumber()) {
      return false;
    }
    definedForRationalParameters = isFiniteValue(rational);
    integerParameters = true;
    return checkSum(checkValues(variables), first + 2).isNumber();
  }

  /**
   * The values of the symbols of <code>variables</code> besides <code>n</code> and <code>k</code>
   * in the check of a recurrence: {@link #BOUND_VALUE} for the symbol of the upper bound, integer or
   * rational values for the free parameters.
   *
   * @return <code>null</code> if there are too many parameters
   */
  private IAST checkValues(IAST variables) {
    IASTAppendable values = F.ListAlloc();
    int index = 0;
    for (IExpr v : variables) {
      if (v.equals(n) || v.equals(k)) {
        continue;
      }
      if (v.equals(bound)) {
        values.append(F.Rule(v, F.ZZ(BOUND_VALUE)));
        continue;
      }
      if (index >= PARAMETER_VALUES.length) {
        return null;
      }
      values.append(F.Rule(v,
          integerParameters ? F.ZZ(INTEGER_VALUES[index]) : PARAMETER_VALUES[index]));
      index++;
    }
    return values;
  }

  /**
   * The sum written out for <code>n == m</code> and the <code>values</code> of the other symbols.
   */
  private @AllowNIL IExpr checkSum(IAST values, int m) {
    if (values == null) {
      return F.NIL;
    }
    IInteger value = F.ZZ(m);
    IExpr specialized = F.subst(term, n, value);
    IExpr upper = F.subst(to, n, value);
    if (!values.isEmpty()) {
      specialized = F.ReplaceAll(specialized, values);
      upper = F.ReplaceAll(upper, values);
    }
    return engine.evalQuiet(F.Sum(engine.evaluate(specialized),
        F.List(k, from, engine.evaluate(upper))));
  }

  /**
   * Whether a closed form of <code>Sum(term, {k, from, to})</code> agrees with the sums written out
   * for the first values of the symbol of <code>to</code> and of a parameter which takes only
   * integer values, like <code>m</code> in <code>Binomial(n-2*k, m)</code>. A form like
   * <code>Binomial(m,n)/Pochhammer(-m,n)</code> is 0/0 for such values.
   *
   * @return <code>true</code> also if the summand has no single parameter of this kind
   */
  static boolean agreesForIntegerParameter(IExpr closedForm, IExpr term, ISymbol k, IExpr from,
      IExpr to, EvalEngine engine) {
    if (!from.isInteger()) {
      return true;
    }
    IAST symbols = new VariablesSet(to).getVarList();
    if (symbols.argSize() != 1 || !symbols.arg1().isSymbol()) {
      return true;
    }
    ISymbol n = (ISymbol) symbols.arg1();
    IExpr[] linear = to.linear(n);
    if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
        || !linear[1].isPositive()) {
      return true;
    }
    SumZeilberger zeilberger = new SumZeilberger(term, k, n, n, from, to, engine);
    if (!zeilberger.undefinedForRationalParameters()) {
      return true;
    }
    ISymbol p = zeilberger.singleParameter();
    int first = zeilberger.firstValue();
    return p == null || first == Integer.MIN_VALUE
        || zeilberger.agreesOnIntegerGrid(closedForm, p, first, 0);
  }

  /**
   * The symbol <code>n</code> of an upper bound <code>to = c*n+d</code> with integers
   * <code>c &gt; 0</code> and <code>d</code>.
   *
   * @return <code>null</code> if <code>to</code> isn't of this form
   */
  private static ISymbol upperBoundSymbol(IExpr to) {
    IAST symbols = new VariablesSet(to).getVarList();
    if (symbols.argSize() != 1 || !symbols.arg1().isSymbol()) {
      return null;
    }
    ISymbol n = (ISymbol) symbols.arg1();
    IExpr[] linear = to.linear(n);
    if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
        || !linear[1].isPositive()) {
      return null;
    }
    return n;
  }

  /**
   * A closed form of <code>Sum(term, {k, from, to})</code> which is defined for the integer values
   * of a parameter which takes only integer values, made from a closed form which is a
   * hypergeometric term in the symbol of <code>to</code> and in the parameter but 0/0 for some of
   * these values, like <code>m*Binomial(0,m)/(m-n)</code>. Its ratios in both symbols give the
   * product of factorials of {@link #parameterForm(IExpr, IExpr)}.
   *
   * @return {@link F#NIL} if there is no such parameter, <code>closedForm</code> isn't such a term
   *         or the result disagrees with the sums written out; <code>closedForm</code> if the sums
   *         have values for rational parameters, which the result doesn't give
   */
  static @AllowNIL IExpr regularize(IExpr closedForm, IExpr term, ISymbol k, IExpr from,
      IExpr to, EvalEngine engine) {
    ISymbol n = upperBoundSymbol(to);
    if (!from.isInteger() || n == null) {
      return F.NIL;
    }
    SumZeilberger zeilberger = new SumZeilberger(term, k, n, n, from, to, engine);
    if (!zeilberger.undefinedForRationalParameters()) {
      return F.NIL;
    }
    zeilberger.integerParameters = true;
    IExpr result = zeilberger.regularForm(closedForm);
    if (result.isPresent() && zeilberger.agreesForRationalParameters(result)) {
      return result;
    }
    // a sum with values for rational parameters keeps its closed form, which holds for them, even
    // if it is 0/0 for some integer values
    return zeilberger.definedForRationalParameters ? closedForm : F.NIL;
  }

  /**
   * The form of {@link #parameterForm(IExpr, IExpr)} made from the ratios of
   * <code>closedForm</code> in <code>n</code> and in the parameter.
   *
   * @return {@link F#NIL} if there is no single parameter or <code>closedForm</code> isn't a
   *         hypergeometric term in both symbols
   */
  private @AllowNIL IExpr regularForm(IExpr closedForm) {
    ISymbol p = singleParameter();
    if (p == null) {
      return F.NIL;
    }
    IExpr[] ratioN = Sum.hypergeometricRatio(closedForm, n, engine);
    IExpr[] ratioP = ratioN == null ? null : Sum.hypergeometricRatio(closedForm, p, engine);
    if (ratioP == null) {
      return F.NIL;
    }
    return TimeLimits.callOrNil(engine,
        () -> parameterForm(engine.evaluate(F.Divide(ratioN[0], ratioN[1])),
            engine.evaluate(F.Divide(ratioP[0], ratioP[1]))),
        MachineProfile.millis(MILLIS));
  }

  /** Whether <code>value</code> is an exact or numeric value which is finite. */
  private static boolean isFiniteValue(IExpr value) {
    return value.isPresent() && value.isNumericFunction(true)
        && value.isFree(x -> x.isIndeterminate() || x.isDirectedInfinity(), true);
  }

  /**
   * Whether a closed form found with integer values of the parameters agrees with the sums written
   * out for rational values, to 20 digits, if these sums are defined: then the closed form must hold
   * for them too. <code>Binomial(n,m)*2^(n-m)</code> holds for <code>Sum(Binomial(n,k)*Binomial(k,m),
   * {k,0,n})</code> with integer <code>m</code> only.
   */
  private boolean agreesForRationalParameters(IExpr closedForm) {
    if (!definedForRationalParameters) {
      return true;
    }
    return TimeLimits.callOrNil(engine,
        () -> rationalValuesAgree(closedForm) ? S.True : S.False,
        MachineProfile.millis(SIMPLIFY_MILLIS)).isTrue();
  }

  private boolean rationalValuesAgree(IExpr closedForm) {
    int first = firstValue();
    boolean saved = integerParameters;
    integerParameters = false;
    try {
      IAST values = checkValues(new VariablesSet(term).getVarList());
      if (values == null || first == Integer.MIN_VALUE) {
        return false;
      }
      for (int m = first + 1; m <= first + 3; m++) {
        IExpr sum = checkSum(values, m);
        if (!isFiniteValue(sum)) {
          return false;
        }
        IExpr form = F.ReplaceAll(F.subst(closedForm, n, F.ZZ(m)), values);
        // both values numerically first: the exact difference is 0, whose digits N would chase
        IExpr formValue = engine.evalQuiet(F.N(form, F.ZZ(30)));
        IExpr sumValue = engine.evalQuiet(F.N(sum, F.ZZ(30)));
        if (!formValue.isNumber() || !sumValue.isNumber()) {
          return false;
        }
        double difference = engine.evalQuiet(F.Abs(F.Subtract(formValue, sumValue))).evalfNaN();
        double scale = engine.evalQuiet(F.Abs(sumValue)).evalfNaN();
        if (!(difference <= 1.0e-20 * Math.max(1.0, scale))) {
          return false;
        }
      }
      return true;
    } finally {
      integerParameters = saved;
    }
  }

  /** The only free parameter of the summand, or <code>null</code>. */
  private ISymbol singleParameter() {
    List<ISymbol> parameters = new ArrayList<>();
    for (IExpr v : new VariablesSet(term).getVarList()) {
      if (!v.equals(n) && !v.equals(k) && v.isSymbol()) {
        parameters.add((ISymbol) v);
      }
    }
    return parameters.size() == 1 ? parameters.get(0) : null;
  }

  /**
   * The closed form <code>K(p)*G(n,p)</code> for a summand with one integer parameter
   * <code>p</code> and the recurrence <code>S(n+1) == ratio(n)*S(n)</code>, with
   * <code>ratio = c*Product(n+alpha)/Product(n+beta)</code>. <code>G(n,p)</code> is a product of
   * <code>c^n</code> and, for each factor, a Gamma function of increasing or of decreasing argument:
   * <code>Gamma(n+alpha)</code> or <code>(-1)^n/Gamma(1-n-alpha)</code> for <code>n+alpha</code>,
   * <code>1/Gamma(n+beta)</code> or <code>(-1)^n*Gamma(1-n-beta)</code> for <code>n+beta</code>,
   * written with factorials. A Gamma function in the denominator vanishes at its poles, as the sum
   * does; the orientations are tried until the result agrees with the sums written out.
   * <code>K(p) = S/G</code> is free of <code>n</code>; the recurrence
   * <code>S(n,p+1) == R(n,p)*S(n,p)</code>, found by Zeilberger's algorithm in <code>p</code>, gives
   * its ratio <code>R(n,p)*G(n,p)/G(n,p+1)</code>, and a sum written out gives its first value. A
   * product of the values from the first <code>n</code> on wouldn't do: a factor like
   * <code>Pochhammer(1-p,n)</code> is 0 for an integer <code>p</code>.
   *
   * @return {@link F#NIL} if the summand has another number of parameters, a ratio doesn't have
   *         this form or no result agrees with the sums written out
   */
  private @AllowNIL IExpr parameterForm(IExpr ratio) {
    return parameterForm(ratio, null);
  }

  /**
   * As {@link #parameterForm(IExpr)} with the ratio <code>ratioP = S(n,p+1)/S(n,p)</code> in the
   * parameter given, or found by Zeilberger's algorithm in <code>p</code> if it is
   * <code>null</code>.
   */
  private @AllowNIL IExpr parameterForm(IExpr ratio, IExpr givenRatioP) {
    ISymbol p = singleParameter();
    int first = firstValue();
    if (p == null || first == Integer.MIN_VALUE) {
      return F.NIL;
    }
    IExpr num = engine.evaluate(F.Numerator(ratio));
    IExpr den = engine.evaluate(F.Denominator(ratio));
    List<IExpr> upper = Sum.linearFactorRoots(num, n, engine);
    List<IExpr> lower = upper == null ? null : Sum.linearFactorRoots(den, n, engine);
    if (lower == null) {
      return F.NIL;
    }
    IExpr constant = engine.evaluate(F.Together(F.Divide(
        F.Divide(num, linearProduct(upper, n)), F.Divide(den, linearProduct(lower, n)))));
    if (!constant.isFree(n, true) || !constant.isFree(p, true)) {
      return F.NIL;
    }
    IExpr ratioP = givenRatioP;
    if (ratioP == null) {
      // the recurrence in p, checked with n == BOUND_VALUE
      SumZeilberger inP = new SumZeilberger(term, k, p, n, from, to, engine);
      inP.integerParameters = true;
      IExpr[] sigma = inP.recurrence(1);
      if (sigma == null) {
        return F.NIL;
      }
      ratioP = F.Divide(F.Negate(sigma[0]), sigma[1]);
    }
    // the Gamma arguments of the increasing orientation, with their exponents
    List<IExpr> arguments = new ArrayList<>();
    List<Integer> exponents = new ArrayList<>();
    for (IExpr alpha : upper) {
      arguments.add(F.Plus(n, alpha));
      exponents.add(1);
    }
    for (IExpr beta : lower) {
      arguments.add(F.Plus(n, beta));
      exponents.add(-1);
    }
    int orientations = arguments.size() <= MAX_REFLECTED_FACTORS ? 1 << arguments.size() : 1;
    for (int mask = 0; mask < orientations; mask++) {
      IExpr result = orientedForm(mask, arguments, exponents, constant, ratioP, p, first);
      if (result.isPresent()) {
        return result;
      }
    }
    return F.NIL;
  }

  /**
   * The closed form of {@link #parameterForm(IExpr)} with the Gamma functions of the factors whose
   * bit is set in <code>mask</code> reflected to a decreasing argument.
   */
  private @AllowNIL IExpr orientedForm(int mask, List<IExpr> arguments, List<Integer> exponents,
      IExpr constant, IExpr ratioP, ISymbol p, int first) {
    IASTAppendable g = F.TimesAlloc(arguments.size() + 2);
    g.append(F.Power(constant, n));
    // G(n,p)/G(n,p+1) as a rational function
    IASTAppendable shift = F.TimesAlloc(arguments.size());
    int reflected = 0;
    for (int i = 0; i < arguments.size(); i++) {
      IExpr argument = arguments.get(i);
      int exponent = exponents.get(i);
      if ((mask & (1 << i)) != 0) {
        // x = n+a: Gamma(x) ~ (-1)^n/Gamma(1-x)
        argument = F.Subtract(F.C1, argument);
        exponent = -exponent;
        reflected++;
      }
      IExpr x = engine.evaluate(argument);
      int d = engine.evaluate(F.Subtract(F.subst(x, p, F.Plus(p, F.C1)), x)).toIntDefault();
      if (d == Integer.MIN_VALUE) {
        return F.NIL;
      }
      g.append(F.Power(F.Factorial(F.Plus(x, F.CN1)), F.ZZ(exponent)));
      // (Gamma(x)/Gamma(x+d))^exponent
      shift.append(F.Power(Sum.gammaShiftRatio(x, d, engine), F.ZZ(-exponent)));
    }
    if ((reflected & 1) != 0) {
      g.append(F.Power(F.CN1, n));
    }
    IExpr gForm = engine.evaluate(g);
    IExpr kRatio = engine.evaluate(F.Cancel(together(F.Times(ratioP, shift))));
    if (!kRatio.isFree(n, true)) {
      return F.NIL;
    }
    Term kTerm = hypergeometricTerm(kRatio, p, 0);
    if (kTerm == null) {
      return F.NIL;
    }
    // K(p0) = S(n, p0)/G(n, p0) at the first n with a finite and nonzero G
    IInteger p0 = F.ZZ(kTerm.start);
    IExpr initial = F.NIL;
    for (int m = first; m < first + CHECK_POINTS && initial.isNIL(); m++) {
      IExpr gValue = engine.evalQuiet(F.subst(F.subst(gForm, n, F.ZZ(m)), p, p0));
      if (!gValue.isNumber() || gValue.isZero()) {
        continue;
      }
      IExpr sValue = gridSum(p, kTerm.start, m);
      if (sValue.isNumber()) {
        initial = engine.evaluate(F.Divide(sValue, gValue));
      }
    }
    if (initial.isNIL()) {
      return F.NIL;
    }
    IExpr result = tidyFactorials(engine.evaluate(F.Times(initial, kTerm.form, gForm)));
    if (!agreesOnIntegerGrid(result, p, first, kTerm.start)) {
      return F.NIL;
    }
    // K(p) is a product from p0 on: below p0 the form may differ from the sums, like
    // 2^(m-n)*Binomial(1+m+n,-m+n) at m == -2, n == 0
    return agreesBelowStart(result, p, first, kTerm.start) ? result
        : F.ConditionalExpression(result, F.GreaterEqual(p, p0));
  }

  /**
   * Whether <code>closedForm</code> agrees with the sums written out for the values
   * <code>start-1, start-2, ...</code> of the integer parameter <code>p</code> at which the sums
   * have values.
   */
  private boolean agreesBelowStart(IExpr closedForm, ISymbol p, int first, int start) {
    for (int pv = start - 1; pv >= start - PARAMETER_CHECKS; pv--) {
      for (int m = first; m < first + CHECK_POINTS + PARAMETER_CHECKS; m++) {
        IExpr expected = gridSum(p, pv, m);
        if (!expected.isNumber()) {
          // the sum has no value here, the closed form claims none
          continue;
        }
        IExpr actual = engine.evalQuiet(F.subst(F.subst(closedForm, n, F.ZZ(m)), p, F.ZZ(pv)));
        if (!actual.isNumber() || !engine.evaluate(F.Subtract(actual, expected)).isZero()) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Whether <code>closedForm</code> agrees with the sums written out for the first values of
   * <code>n</code> and of the integer parameter <code>p</code> from <code>start</code> on.
   */
  private boolean agreesOnIntegerGrid(IExpr closedForm, ISymbol p, int first, int start) {
    for (int pv = start; pv < start + PARAMETER_CHECKS; pv++) {
      for (int m = first; m < first + CHECK_POINTS + PARAMETER_CHECKS; m++) {
        IExpr expected = gridSum(p, pv, m);
        IExpr actual = engine.evalQuiet(F.subst(F.subst(closedForm, n, F.ZZ(m)), p, F.ZZ(pv)));
        if (!expected.isNumber() || !actual.isNumber()
            || !engine.evaluate(F.Subtract(actual, expected)).isZero()) {
          return false;
        }
      }
    }
    return true;
  }

  /** The sum written out for <code>n == m</code> and <code>p == pv</code>, computed once. */
  private IExpr gridSum(ISymbol p, int pv, int m) {
    return gridSums.computeIfAbsent(pv + "," + m,
        key -> checkSum(F.List(F.Rule(p, F.ZZ(pv))), m));
  }

  /**
   * A shorter form of a product of factorials: a factorial of the numerator and one of the
   * denominator whose arguments differ by an integer give a polynomial, and a quotient
   * <code>x!/(y!*z!)</code> with an integer <code>x-y-z</code> gives a binomial coefficient.
   */
  private IExpr tidyFactorials(IExpr expr) {
    if (!expr.isTimes()) {
      return expr;
    }
    List<IExpr> rest = new ArrayList<>();
    List<IExpr> upper = new ArrayList<>();
    List<IExpr> lower = new ArrayList<>();
    for (IExpr factor : (IAST) expr) {
      if (factor.isAST(org.matheclipse.core.expression.S.Factorial, 2)) {
        upper.add(factor.first());
      } else if (factor.isPower() && factor.exponent().isMinusOne()
          && factor.base().isAST(org.matheclipse.core.expression.S.Factorial, 2)) {
        lower.add(factor.base().first());
      } else {
        rest.add(factor);
      }
    }
    // x!/y! with an integer d = x-y
    for (int i = upper.size() - 1; i >= 0; i--) {
      for (int j = 0; j < lower.size(); j++) {
        int d = integerDifference(upper.get(i), lower.get(j));
        if (d == Integer.MIN_VALUE || Math.abs(d) > MAX_PAIR_SHIFT) {
          continue;
        }
        IExpr low = d >= 0 ? lower.get(j) : upper.get(i);
        for (int t = 1; t <= Math.abs(d); t++) {
          IExpr factor = F.Plus(low, F.ZZ(t));
          rest.add(d >= 0 ? factor : F.Power(factor, F.CN1));
        }
        upper.remove(i);
        lower.remove(j);
        break;
      }
    }
    IExpr best = cancel(factorialProduct(rest, upper, lower));
    // x!/(y!*z!) == Binomial(x,y)*(x-y)!/z! with an integer e = x-y-z
    for (int i = 0; i < upper.size(); i++) {
      for (int j = 0; j < lower.size(); j++) {
        for (int l = 0; l < lower.size(); l++) {
          if (l == j) {
            continue;
          }
          IExpr x = upper.get(i);
          IExpr y = lower.get(j);
          IExpr z = lower.get(l);
          int e = integerDifference(F.Subtract(x, y), z);
          if (e == Integer.MIN_VALUE || Math.abs(e) > 2) {
            continue;
          }
          List<IExpr> factors = new ArrayList<>(rest);
          factors.add(F.Binomial(x, y));
          for (int t = 1; t <= Math.abs(e); t++) {
            factors.add(e > 0 ? F.Plus(z, F.ZZ(t))
                : F.Power(F.Plus(F.Subtract(x, y), F.ZZ(t)), F.CN1));
          }
          List<IExpr> u = new ArrayList<>(upper);
          u.remove(i);
          List<IExpr> w = new ArrayList<>(lower);
          w.remove(Math.max(j, l));
          w.remove(Math.min(j, l));
          IExpr candidate = cancel(factorialProduct(factors, u, w));
          if (candidate.leafCount() < best.leafCount()) {
            best = candidate;
          }
        }
      }
    }
    // 1/(y!*z!) == Binomial(e,y)/e! with an integer e = y+z >= 0
    for (int j = 0; j < lower.size(); j++) {
      for (int l = j + 1; l < lower.size(); l++) {
        IExpr y = lower.get(j);
        IExpr z = lower.get(l);
        int e = integerDifference(F.Plus(y, z), F.C0);
        if (e < 0 || e > 2) {
          continue;
        }
        List<IExpr> factors = new ArrayList<>(rest);
        factors.add(F.Binomial(F.ZZ(e), y));
        factors.add(F.Power(F.Factorial(F.ZZ(e)), F.CN1));
        List<IExpr> w = new ArrayList<>(lower);
        w.remove(l);
        w.remove(j);
        IExpr candidate = cancel(factorialProduct(factors, upper, w));
        if (candidate.leafCount() < best.leafCount()) {
          best = candidate;
        }
      }
    }
    return best.leafCount() < expr.leafCount() ? best : expr;
  }

  /** The evaluated <code>x</code> or its <code>Cancel</code> form if that is shorter. */
  private IExpr cancel(IExpr x) {
    IExpr evaluated = engine.evaluate(x);
    IExpr cancelled = engine.evaluate(F.Cancel(evaluated));
    return cancelled.leafCount() < evaluated.leafCount() ? cancelled : evaluated;
  }

  /** <code>Product(rest)*Product(upper!)/Product(lower!)</code>. */
  private static IExpr factorialProduct(List<IExpr> rest, List<IExpr> upper, List<IExpr> lower) {
    IASTAppendable product = F.TimesAlloc(rest.size() + upper.size() + lower.size());
    rest.forEach(product::append);
    upper.forEach(x -> product.append(F.Factorial(x)));
    lower.forEach(x -> product.append(F.Power(F.Factorial(x), F.CN1)));
    return product.oneIdentity1();
  }

  /** <code>x-y</code> if it is an integer, else {@link Integer#MIN_VALUE}. */
  private int integerDifference(IExpr x, IExpr y) {
    return engine.evaluate(F.Expand(F.Subtract(x, y))).toIntDefault();
  }

  /**
   * The sum as a linear combination of the hypergeometric solutions of the recurrence
   * <code>Sum(sigma_j(n)*S(n+j), {j, 0, J}) == 0</code>, found by
   * {@link RecurrenceHyper}. The coefficients are fitted to the sums written out for the first
   * values of <code>n</code>, with {@link #FIT_CHECKS} more values than coefficients.
   *
   * @return {@link F#NIL} if the hypergeometric solutions don't give the sum
   */
  private @AllowNIL IExpr hyperForm(IExpr[] sigma) {
    IExpr[] p = polynomialCoefficients(sigma);
    // Sum(p_j(n)*S(n+j), {j, low, high}) == 0 is a recurrence of order high-low for S(n+low)
    int low = 0;
    while (low < p.length && p[low].isZero()) {
      low++;
    }
    int high = p.length - 1;
    while (high > low && p[high].isZero()) {
      high--;
    }
    if (high - low < 1) {
      return F.NIL;
    }
    IExpr[] reduced = new IExpr[high - low + 1];
    for (int j = 0; j < reduced.length; j++) {
      reduced[j] = engine.evaluate(F.Expand(F.xreplace(p[low + j], n, F.Plus(n, F.ZZ(-low)))));
    }
    List<RecurrenceHyper.Solutions> solutions = RecurrenceHyper.solve(reduced, n, engine);
    if (solutions == null || solutions.isEmpty()) {
      return F.NIL;
    }
    List<Term> terms = new ArrayList<>();
    List<IExpr> polynomials = new ArrayList<>();
    int start = firstValue();
    if (start == Integer.MIN_VALUE) {
      return F.NIL;
    }
    for (RecurrenceHyper.Solutions solution : solutions) {
      Term t = hypergeometricTerm(solution.ratio);
      if (t == null) {
        continue;
      }
      start = Math.max(start, t.start);
      for (IExpr polynomial : solution.polynomials) {
        terms.add(t);
        polynomials.add(polynomial);
      }
    }
    int count = terms.size();
    if (count == 0) {
      return F.NIL;
    }
    int points = count + FIT_CHECKS;
    // the values of the hypergeometric terms from their start on
    List<IExpr[]> rows = new ArrayList<>();
    for (int i = 0; i < points; i++) {
      rows.add(new IExpr[count + 1]);
    }
    for (int j = 0; j < count; j++) {
      Term t = terms.get(j);
      IExpr value = F.C1;
      for (int m = t.start; m < start + points; m++) {
        if (m >= start) {
          rows.get(m - start)[j] =
              together(F.Times(value, F.subst(polynomials.get(j), n, F.ZZ(m))));
        }
        value = together(F.Times(value, F.subst(t.ratio, n, F.ZZ(m))));
      }
    }
    for (int i = 0; i < points; i++) {
      IExpr sum = explicitSum(start + i);
      if (sum.isNIL()) {
        return F.NIL;
      }
      rows.get(i)[count] = together(F.Negate(sum));
    }
    for (IExpr[] vector : RecurrenceHyper.nullSpace(rows, count + 1, engine)) {
      if (vector[count].isZero()) {
        continue;
      }
      IASTAppendable combination = F.PlusAlloc(count);
      for (int j = 0; j < count; j++) {
        IExpr u = together(F.Divide(vector[j], vector[count]));
        if (!u.isZero()) {
          combination.append(F.Times(u, polynomials.get(j), terms.get(j).form));
        }
      }
      IExpr raw = engine.evaluate(combination.oneIdentity0());
      IExpr folded = TimeLimits.callOrNil(engine, () -> foldPowers(raw),
          MachineProfile.millis(SIMPLIFY_MILLIS)).orElse(raw);
      IExpr symmetric = symmetricForm(folded);
      IExpr normalized = TimeLimits.callOrNil(engine, () -> radicalCoefficientForm(folded),
          MachineProfile.millis(SIMPLIFY_MILLIS)).orElse(folded);
      IExpr shorter = normalized.leafCount() < symmetric.leafCount() ? normalized : symmetric;
      // terms over a common polynomial denominator in n are written as one fraction:
      // (1+2^(1+n)*n)/((1+n)*(2+n))
      IExpr combined = TimeLimits.callOrNil(engine, () -> {
        IExpr fraction = engine.evalQuiet(F.Together(shorter));
        IExpr denominator = engine.evalQuiet(F.Denominator(fraction));
        if (denominator.isFree(n) || !denominator.isPolynomial(F.list(n))) {
          return F.NIL;
        }
        return engine.evalQuiet(F.Divide(F.Numerator(fraction), F.Factor(denominator)));
      }, MachineProfile.millis(SIMPLIFY_MILLIS)).orElse(shorter);
      IExpr shortest = combined.leafCount() < shorter.leafCount() ? combined : shorter;
      IExpr result = fibonacciForm(shortest.leafCount() <= raw.leafCount() ? shortest : raw);
      if (Sum.agreesOnSmallBounds(result, term, k, from, to, true, engine)) {
        return result;
      }
      return F.NIL;
    }
    return F.NIL;
  }

  /**
   * <code>result</code> with the powers of <code>(1+Sqrt(5))/2</code> and <code>(1-Sqrt(5))/2</code>
   * written with <code>Fibonacci(n)</code> and <code>LucasL(n)</code>, if that is shorter. The
   * coefficients of the powers are made free of radicals in their denominators first, and
   * <code>a*Fibonacci(n)+b*LucasL(n)</code> with numbers <code>a</code>, <code>b</code> becomes one
   * shifted term if possible.
   */
  private IExpr fibonacciForm(IExpr result) {
    if (result.isFree(x -> x.isSqrt() && x.base().equals(F.C5), false)) {
      return result;
    }
    // the powers with an exponent in n of a base with a radical
    IASTAppendable powers = F.ListAlloc();
    radicalPowers(result, powers);
    IExpr collected = result;
    if (!powers.isEmpty()) {
      collected = engine.evaluate(F.ternaryAST3(org.matheclipse.core.expression.S.Collect,
          F.ExpandAll(result), powers, org.matheclipse.core.expression.S.Together));
    }
    IExpr fibonacci = RSolve.recognizeFibonacciAndLucas(collected, n, engine);
    if (!fibonacci.isPresent() || !fibonacci.isFree(x -> x.isSqrt(), false)) {
      return result;
    }
    fibonacci = shiftedFibonacci(fibonacci);
    return fibonacci.leafCount() < result.leafCount() ? fibonacci : result;
  }

  /**
   * <code>result</code>, whose factors were merged into its powers by {@link #foldPowers(IExpr)},
   * with the conjugate powers of radicals over one common factor, like
   * <code>((1+s)^(1+n)-(1-s)^(1+n))/(2^(1+n)*s)</code>; see {@link #groupOverCommon(IExpr)}.
   *
   * @return <code>result</code> if that isn't shorter
   */
  private IExpr symmetricForm(IExpr result) {
    IExpr grouped = groupOverCommon(result);
    return grouped.leafCount() <= result.leafCount() ? grouped : result;
  }

  /**
   * <code>result</code> with each factor of a term which is a multiple of a power of the base of
   * the term's power of a radical merged into that power: <code>(-1+s) == -(1-s)</code>,
   * <code>1/(8+16*s+8*s^2) == 1/(8*(1+s)^2)</code>. Only multiples without a sum are merged, for
   * the powers <code>base^j</code> with <code>j &lt;= 3</code>.
   */
  private IExpr foldPowers(IExpr result) {
    if (!result.isPlus()) {
      return result;
    }
    IASTAppendable powers = F.ListAlloc();
    radicalPowers(result, powers);
    if (powers.isEmpty()) {
      return result;
    }
    IASTAppendable folded = F.PlusAlloc(result.argSize());
    for (IExpr term : (IAST) result) {
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      int index = factors.indexOf(x -> powers.contains(x));
      if (index < 0) {
        return result;
      }
      IExpr power = factors.get(index);
      IExpr base = power.base();
      IExpr exponent = power.exponent();
      IASTAppendable rest = F.TimesAlloc(factors.argSize());
      for (int i = 1; i < factors.size(); i++) {
        if (i == index) {
          continue;
        }
        IExpr factor = factors.get(i);
        // factor == g^e with an integer e, like 1/(8+16*s+8*a)
        IExpr g = factor;
        int e = 1;
        if (factor.isPower() && factor.exponent().isInteger()) {
          e = factor.exponent().toIntDefault();
          g = factor.base();
        }
        int merged = 0;
        if (e != 0 && e != Integer.MIN_VALUE && g.isFree(n, true)
            && !g.isFree(x -> x.isSqrt(), false)) {
          for (int j = 1; j <= 3 && merged == 0; j++) {
            IExpr multiple = monomialMultiple(g, F.Power(base, F.ZZ(j)));
            if (multiple.isPresent()) {
              rest.append(F.Power(multiple, F.ZZ(e)));
              exponent = F.Plus(exponent, F.ZZ((long) j * e));
              merged = j;
            }
          }
        }
        if (merged == 0) {
          rest.append(factor);
        }
      }
      folded.append(F.Times(rest.oneIdentity1(), F.Power(base, exponent)));
    }
    return engine.evaluate(folded);
  }

  /**
   * <code>g/divisor</code> if it is a product without a sum, like <code>8</code> for
   * <code>(8+16*s+8*a)/(1+s)^2</code> with <code>s = Sqrt(a)</code>.
   *
   * @return {@link F#NIL} otherwise
   */
  private @AllowNIL IExpr monomialMultiple(IExpr g, IExpr divisor) {
    IExpr multiple = engine.evaluate(F.Together(F.Divide(g, divisor)));
    if (!multiple.isFree(x -> x.isPlus(), true)) {
      // Together doesn't rationalize (13+s)/(1+s)
      multiple = engine.evalQuiet(F.Simplify(multiple));
    }
    return multiple.isFree(x -> x.isPlus(), true) && multiple.isFree(x -> x.isComplex(), false)
        ? multiple
        : F.NIL;
  }

  /**
   * <code>result</code> over the factor which its terms share up to rational numbers, like
   * <code>((1+s)^(1+n)-(1-s)^(1+n))/(2^(1+n)*s)</code>.
   *
   * @return <code>result</code> if the terms don't share such a factor
   */
  private IExpr groupOverCommon(IExpr result) {
    if (!result.isPlus()) {
      return result;
    }
    IASTAppendable powers = F.ListAlloc();
    radicalPowers(result, powers);
    if (powers.isEmpty()) {
      return result;
    }
    List<IExpr> powerOfTerm = new ArrayList<>();
    List<IExpr> restOfTerm = new ArrayList<>();
    for (IExpr term : (IAST) result) {
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      int index = factors.indexOf(x -> powers.contains(x));
      if (index < 0) {
        return result;
      }
      powerOfTerm.add(factors.get(index));
      restOfTerm.add(engine.evaluate(factors.removeAtCopy(index).oneIdentity1()));
    }
    IExpr common = restOfTerm.get(0);
    IASTAppendable sum = F.PlusAlloc(powerOfTerm.size());
    for (int i = 0; i < powerOfTerm.size(); i++) {
      IExpr ratio = engine.evaluate(F.Together(F.Divide(restOfTerm.get(i), common)));
      if (!ratio.isRational()) {
        return result;
      }
      sum.append(F.Times(ratio, powerOfTerm.get(i)));
    }
    return engine.evaluate(F.Times(common, sum));
  }

  /**
   * <code>result</code> with the coefficients of its powers in <code>n</code>, like
   * <code>(1+s)^n*2^(-n)</code>, written as <code>alpha+beta*s</code> with factored rational
   * functions <code>alpha</code>, <code>beta</code> of the parameters and <code>n</code>, for the one
   * radical <code>s = Sqrt(d)</code> of <code>result</code>; see
   * {@link RecurrenceHyper#radicalParts(IExpr, EvalEngine)}. The terms whose coefficients are equal
   * up to a rational number are written over that coefficient.
   *
   * @return <code>result</code> if that isn't shorter or <code>result</code> has another form
   */
  private IExpr radicalCoefficientForm(IExpr result) {
    if (!result.isPlus() || !result.isFree(x -> x.isComplex() || x.isComplexNumeric(), false)) {
      return result;
    }
    IASTAppendable powers = F.ListAlloc();
    radicalPowers(result, powers);
    IExpr d = RecurrenceHyper.singleRadicand(result);
    if (powers.isEmpty() || d == null || d == RecurrenceHyper.NO_RADICAND) {
      return result;
    }
    IExpr s = F.Sqrt(d);
    // the coefficient of each power: the other factors of its terms
    List<IExpr> powerList = new ArrayList<>();
    List<IASTAppendable> coefficientSums = new ArrayList<>();
    for (IExpr term : (IAST) result) {
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      if (!factors.exists(x -> powers.contains(x))) {
        return result;
      }
      // the powers with an exponent in n, like (1+s)^n and 2^(-n), and the coefficient
      IASTAppendable power = F.TimesAlloc(2);
      IASTAppendable coefficient = F.TimesAlloc(factors.argSize());
      for (IExpr factor : factors) {
        if (factor.isPower() && !factor.exponent().isFree(n, true)) {
          power.append(factor);
        } else {
          coefficient.append(factor);
        }
      }
      IExpr key = engine.evaluate(power.oneIdentity1());
      int known = powerList.indexOf(key);
      if (known < 0) {
        powerList.add(key);
        coefficientSums.add(F.PlusAlloc(2));
        known = powerList.size() - 1;
      }
      coefficientSums.get(known).append(coefficient.oneIdentity1());
    }
    List<IExpr> coefficients = new ArrayList<>();
    List<IExpr> parts = new ArrayList<>();
    for (int p = 0; p < powerList.size(); p++) {
      IExpr power = powerList.get(p);
      IExpr coefficient = engine.evaluate(coefficientSums.get(p).oneIdentity0());
      IExpr[] alphaBeta = conjugateNormalForm(coefficient, d);
      if (alphaBeta == null) {
        return result;
      }
      if (!alphaBeta[0].isZero()) {
        coefficients.add(alphaBeta[0]);
        parts.add(power);
      }
      if (!alphaBeta[1].isZero()) {
        coefficients.add(alphaBeta[1]);
        parts.add(F.Times(s, power));
      }
    }
    // group the terms whose coefficients are equal up to a rational number
    List<IExpr> groupCoefficient = new ArrayList<>();
    List<IASTAppendable> groupSum = new ArrayList<>();
    for (int i = 0; i < coefficients.size(); i++) {
      IExpr coefficient = coefficients.get(i);
      boolean added = false;
      for (int g = 0; g < groupCoefficient.size() && !added; g++) {
        IExpr ratio = together(F.Divide(coefficient, groupCoefficient.get(g)));
        if (ratio.isRational()) {
          groupSum.get(g).append(F.Times(ratio, parts.get(i)));
          added = true;
        }
      }
      if (!added) {
        groupCoefficient.add(coefficient);
        IASTAppendable sum = F.PlusAlloc(4);
        sum.append(parts.get(i));
        groupSum.add(sum);
      }
    }
    IASTAppendable normalized = F.PlusAlloc(groupCoefficient.size());
    for (int g = 0; g < groupCoefficient.size(); g++) {
      normalized.append(F.Times(groupCoefficient.get(g), groupSum.get(g).oneIdentity0()));
    }
    IExpr candidate = engine.evaluate(normalized.oneIdentity0());
    return candidate.leafCount() < result.leafCount() ? candidate : result;
  }

  /**
   * <code>{alpha, beta}</code> with <code>x == alpha+beta*Sqrt(d)</code> and factored
   * <code>alpha</code>, <code>beta</code> free of <code>Sqrt(d)</code>.
   *
   * @return <code>null</code> if <code>x</code> doesn't have this form
   */
  private IExpr[] conjugateNormalForm(IExpr x, IExpr d) {
    IExpr[] parts = RecurrenceHyper.radicalParts(x, engine);
    if (parts == null || (parts[2] != null && !parts[2].equals(d))) {
      return null;
    }
    IExpr beta = parts[1] == null ? F.C0 : parts[1];
    return new IExpr[] {factor(parts[0]), factor(beta)};
  }

  /** The factored <code>x</code>, or its <code>Together</code> form if Factor takes too long. */
  private IExpr factor(IExpr x) {
    IExpr together = together(x);
    IExpr factored = TimeLimits.callOrNil(engine, () -> engine.evaluate(F.Factor(together)),
        MachineProfile.millis(200));
    return factored.isPresent() && factored.leafCount() <= together.leafCount() ? factored
        : together;
  }

  /** Append the powers in <code>expr</code> with an exponent in n of a base with a radical. */
  private void radicalPowers(IExpr expr, IASTAppendable powers) {
    if (expr.isPower() && !expr.exponent().isFree(n, true)
        && !expr.base().isFree(x -> x.isSqrt(), false)) {
      if (!powers.contains(expr)) {
        powers.append(expr);
      }
      return;
    }
    if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        radicalPowers(arg, powers);
      }
    }
  }

  /**
   * <code>c*Fibonacci(n+j)</code> or <code>c*LucasL(n+j)</code> for
   * <code>a*Fibonacci(n)+b*LucasL(n)</code> with numbers <code>a</code>, <code>b</code>, by
   * <code>2*Fibonacci(n+j) == Fibonacci(j)*LucasL(n)+LucasL(j)*Fibonacci(n)</code> and
   * <code>2*LucasL(n+j) == LucasL(j)*LucasL(n)+5*Fibonacci(j)*Fibonacci(n)</code>.
   */
  private IExpr shiftedFibonacci(IExpr expr) {
    IExpr fib = F.Fibonacci(n);
    IExpr lucas = F.LucasL(n);
    IExpr expanded = engine.evaluate(F.Expand(expr));
    IExpr a = engine.evaluate(F.Coefficient(expanded, fib, F.C1));
    IExpr b = engine.evaluate(F.Coefficient(expanded, lucas, F.C1));
    if (!a.isNumber() || !b.isNumber() || !engine
        .evaluate(F.Expand(F.Subtract(expanded, F.Plus(F.Times(a, fib), F.Times(b, lucas)))))
        .isZero()) {
      return expr;
    }
    for (int j : new int[] {0, 1, -1, 2, -2, 3, -3}) {
      IExpr fj = F.ZZ(j == 0 ? 0 : fibonacci(j));
      IExpr lj = F.ZZ(lucas(j));
      if (engine.evaluate(F.Subtract(F.Times(a, fj), F.Times(b, lj))).isZero()) {
        // a == c*L(j)/2, b == c*F(j)/2
        IExpr c = engine.evaluate(F.Divide(F.Times(F.C2, a), lj));
        return engine.evaluate(F.Times(c, F.Fibonacci(F.Plus(n, F.ZZ(j)))));
      }
      if (engine.evaluate(F.Subtract(F.Times(a, lj), F.Times(F.C5, b, fj))).isZero()) {
        // b == c*L(j)/2, a == 5*c*F(j)/2
        IExpr c = engine.evaluate(F.Divide(F.Times(F.C2, b), lj));
        return engine.evaluate(F.Times(c, F.LucasL(F.Plus(n, F.ZZ(j)))));
      }
    }
    return expr;
  }

  /** <code>Fibonacci(j)</code> for a small integer <code>j</code>. */
  private static int fibonacci(int j) {
    int[] values = {2, -1, 1, 0, 1, 1, 2};
    return j == 0 ? 0 : values[j + 3];
  }

  /** <code>LucasL(j)</code> for a small integer <code>j</code>. */
  private static int lucas(int j) {
    int[] values = {-4, 3, -1, 2, 1, 3, 4};
    return values[j + 3];
  }

  /**
   * The coefficients <code>sigma_j</code> multiplied by their common denominator and divided by
   * the greatest common divisor of the products.
   */
  private IExpr[] polynomialCoefficients(IExpr[] sigma) {
    IExpr common = commonDenominator(sigma);
    IExpr[] p = new IExpr[sigma.length];
    IExpr gcd = F.C0;
    for (int j = 0; j < sigma.length; j++) {
      p[j] = engine.evaluate(F.Expand(together(F.Times(sigma[j], common))));
      gcd = p[j].isZero() ? gcd
          : gcd.isZero() ? p[j] : engine.evaluate(F.PolynomialGCD(gcd, p[j]));
    }
    if (!gcd.isZero() && !gcd.isFree(n, true)) {
      for (int j = 0; j < sigma.length; j++) {
        p[j] = engine.evaluate(F.Expand(F.Cancel(F.Divide(p[j], gcd))));
      }
    }
    return p;
  }

  /**
   * The coefficients <code>sigma_0(n), ..., sigma_J(n)</code> of a recurrence of order
   * <code>J</code> found by creative telescoping.
   *
   * @return <code>null</code> if there is none
   */
  private IExpr[] recurrence(int order) {
    // F(n+1,k)/F(n,k)
    IExpr[] shiftN = Sum.hypergeometricRatio(term, n, engine);
    // F(n,k+1)/F(n,k)
    IExpr[] shiftK = Sum.hypergeometricRatio(term, k, engine);
    if (shiftN == null || shiftK == null) {
      return null;
    }
    // F(n+j,k)/F(n,k) = numerator[j]/denominator[j]
    IExpr[] numerator = new IExpr[order + 1];
    IExpr[] denominator = new IExpr[order + 1];
    numerator[0] = F.C1;
    denominator[0] = F.C1;
    for (int j = 1; j <= order; j++) {
      IExpr shift = F.Plus(n, F.ZZ(j - 1));
      IExpr ratio = engine.evaluate(F.Cancel(F.Times(numerator[j - 1],
          F.xreplace(shiftN[0], n, shift), F.Power(denominator[j - 1], F.CN1),
          F.Power(F.xreplace(shiftN[1], n, shift), F.CN1))));
      numerator[j] = engine.evaluate(F.Numerator(ratio));
      denominator[j] = engine.evaluate(F.Denominator(ratio));
    }
    // the common denominator Q(k) of the ratios
    IExpr q = F.C1;
    for (int j = 1; j <= order; j++) {
      IExpr gcd = engine.evaluate(F.PolynomialGCD(q, denominator[j]));
      q = engine.evaluate(F.Cancel(F.Times(q, denominator[j], F.Power(gcd, F.CN1))));
    }
    // P(k) = Sum(sigma_j*numerator[j]*Q/denominator[j])
    ISymbol[] sigma = new ISymbol[order + 1];
    IASTAppendable p = F.PlusAlloc(order + 1);
    for (int j = 0; j <= order; j++) {
      sigma[j] = F.Dummy("zbS$" + j);
      p.append(F.Times(sigma[j], engine.evaluate(
          F.Cancel(F.Times(numerator[j], q, F.Power(denominator[j], F.CN1))))));
    }
    // the ratio of Fbar(k) = F(n,k)/Q(k)
    IExpr qShift = F.xreplace(q, k, F.Plus(k, F.C1));
    IExpr baseRatio = engine.evaluate(F.Cancel(
        F.Times(shiftK[0], q, F.Power(F.Times(shiftK[1], qShift), F.CN1))));
    IExpr[] normalForm = Sum.gosperNormalForm(engine.evaluate(F.Numerator(baseRatio)),
        engine.evaluate(F.Denominator(baseRatio)), k, engine);
    if (normalForm == null) {
      return null;
    }
    IExpr a = normalForm[0];
    IExpr bShift = engine.evaluate(F.xreplace(normalForm[1], k, F.Plus(k, F.CN1)));
    IExpr c = engine.evaluate(F.Expand(F.Times(normalForm[2], p)));
    int degreeA = Sum.degreeOf(a, k, engine);
    int degreeB = Sum.degreeOf(normalForm[1], k, engine);
    int degreeC = Sum.degreeOf(c, k, engine);
    if (degreeA < 0 || degreeB < 0 || degreeC < 0) {
      return null;
    }
    // the degree bound of Gosper's algorithm, one more for leading terms which cancel
    int degree = Math.max(Math.max(0, degreeC - Math.max(degreeA, degreeB) + 1),
        Sum.gosperDegreeBound(a, bShift, c, k, engine));
    if (degree > MAX_DEGREE) {
      return null;
    }
    ISymbol[] xi = new ISymbol[degree + 1];
    IASTAppendable x = F.PlusAlloc(degree + 1);
    for (int i = 0; i <= degree; i++) {
      xi[i] = F.Dummy("zbX$" + i);
      x.append(F.Times(xi[i], F.Power(k, F.ZZ(i))));
    }
    IExpr xShift = F.xreplace(x, k, F.Plus(k, F.C1));
    IExpr keyEquation = engine.evaluate(
        F.Expand(F.Subtract(F.Subtract(F.Times(a, xShift), F.Times(bShift, x)), c)));
    // the unknowns: the sigma_j last, so that a free column is one of them if possible
    List<ISymbol> unknowns = new ArrayList<>();
    for (ISymbol s : xi) {
      unknowns.add(s);
    }
    for (ISymbol s : sigma) {
      unknowns.add(s);
    }
    IExpr[] solution = solveKeyEquation(keyEquation, unknowns, xi.length);
    if (solution == null) {
      return null;
    }
    IExpr[] result = new IExpr[order + 1];
    System.arraycopy(solution, xi.length, result, 0, order + 1);
    if (holdsForSmallBounds(result)) {
      return result;
    }
    if (!n.equals(bound)) {
      return null;
    }
    // the sum doesn't end where the summand does: the terms at the bounds are no longer zero
    IASTAppendable xPolynomial = F.PlusAlloc(xi.length);
    for (int i = 0; i < xi.length; i++) {
      xPolynomial.append(F.Times(solution[i], F.Power(k, F.ZZ(i))));
    }
    IExpr certificate =
        together(F.Divide(F.Times(bShift, xPolynomial), F.Times(q, normalForm[2])));
    IExpr[] annihilator = boundaryAnnihilator(result, certificate, shiftN, shiftK);
    return annihilator != null && holdsForSmallBounds(annihilator) ? annihilator : null;
  }

  /**
   * The recurrence for the sum to the bound <code>u(n) = to</code>, if the summand doesn't vanish
   * past it. With <code>G(n,k) = certificate(k)*F(n,k)</code> and
   * <code>Sum(sigma_j*F(n+j,k), {j,0,J}) == G(n,k+1)-G(n,k)</code> the sum satisfies
   * <code>Sum(sigma_j*S(n+j)) == G(n,u+1) - G(n,from) + Sum(sigma_j*F(n+j,k), {k, u(n)+1, u(n+j)})</code>.
   * The terms on the right are a multiple of <code>F(n,u+1)</code> and a multiple of
   * <code>F(n,from)</code>, hypergeometric terms in <code>n</code> with rational ratios
   * <code>r(n)</code>: each is annihilated by the operator <code>E-r(n)</code>, which raises the
   * order by one.
   *
   * @return <code>null</code> if a term isn't finite or the order would exceed
   *         {@link #MAX_ORDER}+2
   */
  private IExpr[] boundaryAnnihilator(IExpr[] sigma, IExpr certificate, IExpr[] shiftN,
      IExpr[] shiftK) {
    int step = engine.evaluate(F.Subtract(F.xreplace(to, n, F.Plus(n, F.C1)), to)).toIntDefault();
    if (step < 1) {
      return null;
    }
    int order = sigma.length - 1;
    IExpr rhoN = F.Divide(shiftN[0], shiftN[1]);
    IExpr rhoK = F.Divide(shiftK[0], shiftK[1]);
    List<IExpr> ratios = new ArrayList<>();
    // the terms at the upper bound as multiples of the last term F(n,u) of the range: the rational
    // factors are cancelled as functions of k before k == u, so that 0*Infinity at the end of the
    // summand cancels
    IExpr lastTerm = engine.evalQuiet(F.xreplace(term, k, to));
    if (lastTerm.isZero() || !isFinite(lastTerm)) {
      return null;
    }
    IASTAppendable a = F.PlusAlloc(order * step + 2);
    // G(n,u+1)/F(n,u)
    a.append(F.Times(F.xreplace(certificate, k, F.Plus(k, F.C1)), rhoK));
    for (int j = 1; j <= order; j++) {
      for (int m = 0; m < step * j; m++) {
        // sigma_j*F(n+j,u+1+m)/F(n,u)
        IASTAppendable rho = F.TimesAlloc(m + j + 2);
        rho.append(sigma[j]);
        for (int i = 0; i <= m; i++) {
          rho.append(F.xreplace(rhoK, k, F.Plus(k, F.ZZ(i))));
        }
        for (int i = 0; i < j; i++) {
          rho.append(F.xreplace(F.xreplace(rhoN, n, F.Plus(n, F.ZZ(i))), k,
              F.Plus(k, F.ZZ(m + 1))));
        }
        a.append(rho);
      }
    }
    IExpr multiple = together(F.xreplace(together(a), k, to));
    if (!isFinite(multiple)) {
      return null;
    }
    if (!multiple.isZero()) {
      // F(n+1,u(n+1))/F(n,u(n)) with u(n+1) == u(n)+step
      IASTAppendable baseRatio = F.TimesAlloc(step + 1);
      baseRatio.append(rhoN);
      for (int i = 0; i < step; i++) {
        baseRatio.append(F.xreplace(F.xreplace(rhoK, n, F.Plus(n, F.C1)), k,
            F.Plus(k, F.ZZ(i))));
      }
      IExpr ratio = together(F.Times(F.xreplace(together(baseRatio), k, to),
          F.xreplace(multiple, n, F.Plus(n, F.C1)), F.Power(multiple, F.CN1)));
      ratios.add(ratio);
    }
    IExpr lowerTerm = engine.evalQuiet(F.xreplace(term, k, from));
    if (!lowerTerm.isZero()) {
      // G(n,from) == certificate(from)*F(n,from)
      IExpr lowerMultiple = together(F.xreplace(certificate, k, from));
      if (!isFinite(lowerMultiple)) {
        return null;
      }
      if (!lowerMultiple.isZero()) {
        ratios.add(together(F.Times(F.xreplace(rhoN, k, from),
            F.xreplace(lowerMultiple, n, F.Plus(n, F.C1)), F.Power(lowerMultiple, F.CN1))));
      }
    }
    if (ratios.isEmpty() || order + ratios.size() > MAX_ORDER + 2) {
      return null;
    }
    IExpr[] operator = sigma;
    for (int i = 0; i < ratios.size(); i++) {
      IExpr r = ratios.get(i);
      if (!isFinite(r) || r.isZero()) {
        return null;
      }
      IExpr rn = engine.evaluate(F.Numerator(r));
      IExpr rd = engine.evaluate(F.Denominator(r));
      // (E - r(n)) applied to the operator, times the denominator of r(n)
      IExpr[] next = new IExpr[operator.length + 1];
      for (int j = 0; j < next.length; j++) {
        IExpr shifted = j > 0
            ? F.Times(rd, F.xreplace(operator[j - 1], n, F.Plus(n, F.C1)))
            : F.C0;
        IExpr same = j < operator.length ? F.Times(rn, operator[j]) : F.C0;
        next[j] = together(F.Subtract(shifted, same));
      }
      operator = next;
      // the operator applied to the terms which are left multiplies each by rd*(r_m - r)
      for (int m = i + 1; m < ratios.size(); m++) {
        IExpr rm = ratios.get(m);
        IExpr w = together(F.Times(rd, F.Subtract(rm, r)));
        if (w.isZero()) {
          ratios.remove(m--);
          continue;
        }
        ratios.set(m, together(F.Times(rm, F.xreplace(w, n, F.Plus(n, F.C1)), F.Power(w,
            F.CN1))));
      }
    }
    return operator;
  }

  private static boolean isFinite(IExpr x) {
    return x.isFree(y -> y.isIndeterminate() || y.isComplexInfinity() || y.isDirectedInfinity(),
        true);
  }

  /**
   * A vector of the null space of the matrix <code>rows</code> whose components from
   * <code>first</code> on aren't all zero.
   *
   * @return <code>null</code> if there is none
   */
  /**
   * A solution of the homogeneous linear system of the coefficients of <code>k</code> in
   * <code>keyEquation</code> whose components from <code>first</code> on aren't all zero.
   *
   * @return <code>null</code> if there is none
   */
  private IExpr[] solveKeyEquation(IExpr keyEquation, List<ISymbol> unknowns, int first) {
    List<IExpr[]> basis = RecurrenceHyper.linearNullSpace(keyEquation, k, unknowns, engine);
    if (basis != null) {
      return firstWithTail(basis, unknowns.size(), first);
    }
    IExpr coefficients = engine.evaluate(F.CoefficientList(keyEquation, k));
    if (!coefficients.isList()) {
      return null;
    }
    List<IExpr[]> rows = new ArrayList<>();
    for (IExpr equation : (IAST) coefficients) {
      IExpr[] row = new IExpr[unknowns.size()];
      for (int j = 0; j < row.length; j++) {
        row[j] = together(F.Coefficient(equation, unknowns.get(j), F.C1));
      }
      rows.add(row);
    }
    return nullVector(rows, unknowns.size(), first);
  }

  /** The first of the <code>vectors</code> whose components from <code>first</code> on aren't all zero. */
  private static IExpr[] firstWithTail(List<IExpr[]> vectors, int columns, int first) {
    for (IExpr[] vector : vectors) {
      for (int j = first; j < columns; j++) {
        if (!vector[j].isZero()) {
          return vector;
        }
      }
    }
    return null;
  }

  private IExpr[] nullVector(List<IExpr[]> rows, int columns, int first) {
    for (IExpr[] vector : RecurrenceHyper.nullSpace(rows, columns, engine)) {
      for (int j = first; j < columns; j++) {
        if (!vector[j].isZero()) {
          return vector;
        }
      }
    }
    return null;
  }

  /** The least common multiple of the denominators of the <code>sigma_j</code>. */
  private IExpr commonDenominator(IExpr[] sigma) {
    IExpr common = F.C1;
    for (IExpr s : sigma) {
      IExpr d = engine.evaluate(F.Denominator(s));
      IExpr gcd = engine.evaluate(F.PolynomialGCD(common, d));
      common = engine.evaluate(F.Cancel(F.Times(common, d, F.Power(gcd, F.CN1))));
    }
    return common;
  }

  /**
   * Whether <code>Sum(sigma_j(n)*S(n+j), {j, 0, J}) == 0</code> holds for the sums written out at
   * the first values of <code>n</code>, with rational values for the free parameters.
   */
  private boolean holdsForSmallBounds(IExpr[] sigma) {
    IAST variables = new VariablesSet(F.List(term, F.List(sigma))).getVarList();
    IAST values = checkValues(variables);
    if (values == null) {
      return false;
    }
    // the coefficients without their common denominator, so that no value is a pole
    IExpr common = commonDenominator(sigma);
    IExpr[] polynomial = new IExpr[sigma.length];
    for (int j = 0; j < sigma.length; j++) {
      // not Together of the product, which factors it: that took most of the time of the search
      IExpr cofactor =
          engine.evaluate(F.Cancel(F.Divide(common, engine.evaluate(F.Denominator(sigma[j])))));
      polynomial[j] = engine.evaluate(
          F.ReplaceAll(F.Times(engine.evaluate(F.Numerator(sigma[j])), cofactor), values));
    }
    // a parameter starts at 0
    int first = n.equals(bound) ? firstValue() : 0;
    if (first == Integer.MIN_VALUE) {
      return false;
    }
    int order = sigma.length - 1;
    IExpr[] sums = new IExpr[CHECK_POINTS + order];
    for (int i = 0; i < sums.length; i++) {
      sums[i] = checkSum(values, first + i);
      if (!sums[i].isNumber()) {
        return false;
      }
    }
    for (int i = 0; i < CHECK_POINTS; i++) {
      IInteger m = F.ZZ(first + i);
      IASTAppendable residual = F.PlusAlloc(sigma.length);
      for (int j = 0; j <= order; j++) {
        residual.append(F.Times(F.subst(polynomial[j], n, m), sums[i + j]));
      }
      if (!engine.evaluate(residual).isZero()) {
        return false;
      }
    }
    return true;
  }

  /**
   * A hypergeometric term <code>T(n) = Product(ratio(i), {i, start, n-1})</code> with
   * <code>T(start) == 1</code>, written with Pochhammer symbols and factorials.
   */
  private static final class Term {
    final IExpr ratio;
    final IExpr form;
    final int start;

    Term(IExpr ratio, IExpr form, int start) {
      this.ratio = ratio;
      this.form = form;
      this.start = start;
    }
  }

  /**
   * <code>S(n0)*Product(ratio(i), {i, n0, n-1})</code> for the recurrence
   * <code>S(n+1) == ratio(n)*S(n)</code>.
   *
   * @return {@link F#NIL} if <code>ratio</code> doesn't split into linear factors or the result
   *         disagrees with the sums written out for small bounds
   */
  private @AllowNIL IExpr productForm(IExpr ratio) {
    Term t = hypergeometricTerm(ratio);
    if (t == null) {
      return F.NIL;
    }
    IExpr initial = explicitSum(t.start);
    if (initial.isNIL()) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(F.Times(initial, t.form));
    if (!Sum.agreesOnSmallBounds(result, term, k, from, to, true, engine)) {
      return F.NIL;
    }
    return result;
  }

  /**
   * The hypergeometric term with the ratio <code>ratio(n)</code>, starting at the first value of
   * <code>n</code> past the integer zeros and poles of <code>ratio</code>.
   *
   * @return <code>null</code> if <code>ratio</code> doesn't split into linear factors
   */
  private Term hypergeometricTerm(IExpr ratio) {
    int first = firstValue();
    return first == Integer.MIN_VALUE ? null : hypergeometricTerm(ratio, n, first);
  }

  /**
   * The hypergeometric term in <code>var</code> with the ratio <code>ratio(var)</code>, starting at
   * the first value from <code>first</code> on past the integer zeros and poles of
   * <code>ratio</code>.
   *
   * @return <code>null</code> if <code>ratio</code> doesn't split into linear factors
   */
  private Term hypergeometricTerm(IExpr ratio, ISymbol var, int first) {
    IExpr num = engine.evaluate(F.Numerator(ratio));
    IExpr den = engine.evaluate(F.Denominator(ratio));
    List<IExpr> upper = Sum.linearFactorRoots(num, var, engine);
    List<IExpr> lower = upper == null ? null : Sum.linearFactorRoots(den, var, engine);
    if (lower == null) {
      return null;
    }
    int n0 = first;
    // n+alpha vanishes at n == -alpha
    for (List<IExpr> alphas : List.of(upper, lower)) {
      for (IExpr alpha : alphas) {
        int root = alpha.isInteger() ? -alpha.toIntDefault() : Integer.MIN_VALUE;
        if (root != Integer.MIN_VALUE && root >= n0) {
          n0 = root + 1;
        }
      }
    }
    IExpr constant = engine.evaluate(F.Together(F.Divide(
        F.Divide(num, linearProduct(upper, var)), F.Divide(den, linearProduct(lower, var)))));
    if (!constant.isFree(var, true)) {
      return null;
    }
    IInteger start = F.ZZ(n0);
    IExpr count = F.Subtract(var, start);
    IASTAppendable product = F.TimesAlloc(upper.size() + lower.size() + 2);
    product.append(F.Power(constant, count));
    pairFactors(upper, lower, var, start, product);
    for (IExpr alpha : upper) {
      product.append(pochhammer(F.Plus(start, alpha), count));
    }
    for (IExpr beta : lower) {
      product.append(F.Power(pochhammer(F.Plus(start, beta), count), F.CN1));
    }
    return new Term(ratio, engine.evaluate(product), n0);
  }

  /**
   * The sum written out for <code>n == m</code>.
   *
   * @return {@link F#NIL} if it stays unevaluated
   */
  private @AllowNIL IExpr explicitSum(int m) {
    IInteger value = F.ZZ(m);
    IExpr sum = engine.evalQuiet(
        F.Sum(F.subst(term, n, value), F.List(k, from, engine.evaluate(F.subst(to, n, value)))));
    return sum.isFreeAST(org.matheclipse.core.expression.S.Sum) ? sum : F.NIL;
  }

  /**
   * Remove the pairs of an upper <code>alpha</code> and a lower <code>beta</code> with an integer
   * difference <code>d = alpha-beta</code> and append their product
   * <code>Product((i+alpha)/(i+beta), {i, n0, n-1})</code>, a rational function of <code>n</code>:
   * <code>Product((n+beta+t)/(n0+beta+t), {t, 0, d-1})</code> for <code>d &gt; 0</code>.
   */
  private void pairFactors(List<IExpr> upper, List<IExpr> lower, ISymbol var, IInteger n0,
      IASTAppendable product) {
    for (int i = upper.size() - 1; i >= 0; i--) {
      IExpr alpha = upper.get(i);
      for (int j = 0; j < lower.size(); j++) {
        IExpr beta = lower.get(j);
        int d = engine.evaluate(F.Subtract(alpha, beta)).toIntDefault();
        if (d == Integer.MIN_VALUE || Math.abs(d) > MAX_PAIR_SHIFT) {
          continue;
        }
        // for d < 0 the reciprocal of the pair (beta, alpha)
        IExpr low = d >= 0 ? beta : alpha;
        IExpr exponent = d >= 0 ? F.C1 : F.CN1;
        for (int t = 0; t < Math.abs(d); t++) {
          IExpr shift = F.ZZ(t);
          product.append(F.Power(F.Divide(F.Plus(var, low, shift), F.Plus(n0, low, shift)),
              exponent));
        }
        upper.remove(i);
        lower.remove(j);
        break;
      }
    }
  }

  /** <code>Product(var+alpha)</code> over the <code>alphas</code>. */
  private static IExpr linearProduct(List<IExpr> alphas, ISymbol var) {
    IASTAppendable product = F.TimesAlloc(alphas.size());
    for (IExpr alpha : alphas) {
      product.append(F.Plus(var, alpha));
    }
    return product.oneIdentity1();
  }

  /**
   * <code>(x)_m</code>, as <code>(x+m-1)!/(x-1)!</code> for a positive integer <code>x</code> and
   * as <code>(2*j+2*m)!*j!/(4^m*(j+m)!*(2*j)!)</code> for <code>x = j+1/2</code> with an integer
   * <code>j &gt;= 0</code>.
   */
  private IExpr pochhammer(IExpr x, IExpr m) {
    IExpr base = engine.evaluate(x);
    if (base.isInteger() && base.isPositive()) {
      IExpr shift = engine.evaluate(F.Subtract(base, F.C1));
      return F.Times(F.Factorial(F.Plus(shift, m)), F.Power(F.Factorial(shift), F.CN1));
    }
    IExpr j = engine.evaluate(F.Subtract(base, F.C1D2));
    if (j.isInteger() && !j.isNegative()) {
      IExpr jm = F.Plus(j, m);
      return F.Times(F.Factorial(F.Times(F.C2, jm)), F.Factorial(j),
          F.Power(F.Times(F.Power(F.C4, m), F.Factorial(jm), F.Factorial(F.Times(F.C2, j))),
              F.CN1));
    }
    return F.Pochhammer(base, m);
  }

  /**
   * The first value of <code>n</code> from 0 on at which the range of the sum isn't empty: a closed
   * form holds for the nonnegative values of the bound, <code>Sum(Binomial(n,k),{k,0,n+1})</code>
   * at <code>n == -1</code> sums <code>Binomial(-1,k)</code>.
   */
  private int firstValue() {
    IExpr[] linear = to.linear(n);
    IExpr first = engine.evaluate(F.Ceiling(F.Divide(F.Subtract(from, linear[0]), linear[1])));
    int value = first.toIntDefault();
    return value == Integer.MIN_VALUE ? value : Math.max(0, value);
  }

  private IExpr together(IExpr x) {
    engine.checkTimeLimit();
    return engine.evaluate(F.Together(x));
  }
}
