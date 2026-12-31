package org.matheclipse.core.sympy.calculus;

import java.util.Optional;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.ITrigonometricFunction;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.Pair;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IExpr.COMPARE_TERNARY;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.sympy.core.Expr;

public class Util {

  /**
   * Determines the convexity of the function in the given domain.
   *
   * @param f the function
   * @param x the variable
   * @param domain a condition like <code>0&lt;x&lt;1</code>, use {@link S#True} for all real
   *        numbers
   * @return {@link S#True} if the function is convex, {@link S#False} if the function isn't
   *         convex or {@link F#NIL} if the convexity can't be decided
   */
  public static IExpr isConvex(IExpr f, ISymbol x, IExpr domain, EvalEngine engine) {
    // >>> is_convex(exp(x), x)
    // True
    // >>> is_convex(x**3, x, domain = Interval(-1, oo))
    // False
    // >>> is_convex(1/x**2, x, domain=Interval.open(0, oo))
    // True

    // if any(s in domain for s in singularities(f, var)):
    // return False
    if (Singularities.hasSingularity(f, domain, x, engine).isTrue()) {
      return S.False;
    }
    // condition = f.diff(var, 2) < 0
    // if solve_univariate_inequality(condition, var, False, domain):
    // return False
    IExpr derivative = engine.evaluate(F.D(f, F.List(x, F.C2)));
    if (!derivative.isFree(S.D, true) || !derivative.isFree(S.Derivative, true)) {
      return F.NIL;
    }
    IExpr satisfiable = Singularities.isSatisfiable(F.Less(derivative, F.C0), domain, x, engine);
    if (satisfiable.isNIL()) {
      return F.NIL;
    }
    return satisfiable.isFalse() ? S.True : S.False;
  }

  /**
   * Returns the stationary points of a function (where derivative of the function is 0) in the
   * given domain.
   *
   * @param f the function
   * @param x the variable
   * @param domain a condition like <code>0&lt;x&lt;1</code>, use {@link S#True} for all real
   *        numbers
   * @return the reduced condition for the stationary points, for example
   *         <code>x==-1||x==1</code>; {@link S#False} if there are no stationary points or
   *         {@link F#NIL} if the stationary points can't be determined
   */
  public static IExpr stationaryPoints(IExpr f, ISymbol x, IExpr domain, EvalEngine engine) {
    // >>> stationary_points(1/x, x, S.Reals)
    // EmptySet
    // >>> stationary_points(sin(x),x, Interval(0, 4*pi))
    // {pi/2, 3*pi/2, 5*pi/2, 7*pi/2}
    IExpr derivative = engine.evaluate(F.D(f, x));
    if (!derivative.isFree(S.D, true) || !derivative.isFree(S.Derivative, true)) {
      return F.NIL;
    }
    if (derivative.isZero()) {
      return domain;
    }
    return Singularities.reduce(F.Equal(derivative, F.C0), domain, x, engine);
  }
  /**
   * Return the checked period or raise an error.
   * 
   * @param orig_f
   * @param period
   * @return
   */
  private static IExpr _check(IExpr orig_f, IExpr period, ISymbol symbol) {
    IExpr new_f = orig_f.subs(symbol, F.Plus(symbol, period));
    new_f = F.eval(new_f);
    if (new_f.equals(orig_f)) {
      return period;
    } else {
      throw new UnsupportedOperationException("The period of the given function cannot be verified."
          + "When `%s` was replaced with `%s + %s` in `%s`, the result"
          + "was `%s` which was not recognized as being the same as" + "the original function."
          + "So either the period was wrong or the two forms were"
          + "not recognized as being equal." + "Set check=False to obtain the value. "
          + "(symbol, symbol, period, orig_f, new_f))");
    }
  }

  public static IExpr periodicity(IExpr f, ISymbol symbol) {
    return periodicity(f, symbol, false);
  }

  public static IExpr periodicity(IExpr f, ISymbol symbol, boolean check) {

    if (f.isFree(symbol)) {
      return F.C0;
    }

    // the method periodicity is called recursively, so we need to make sure that the dummy symbols
    // are unique
    ISymbol temp = F.Dummy("x" + EvalEngine.incModuleCounter(), F.Element(F.Slot1, F.Reals));
    f = f.subs(symbol, temp);
    symbol = temp;

    IExpr orig_f = f;
    IExpr period = F.NIL;

    if (f.isRelationalBinary()) {
      f = f.first().subtract(f.second());
    }
    final EvalEngine engine = EvalEngine.get();
    f = engine.evaluate(F.Simplify(f));

    if (f.isAST()) {
      Optional<IEvaluator> trigFunction = f.isInstance(ITrigonometricFunction.class);
      if (trigFunction.isPresent()) {
        try {
          period = ((ITrigonometricFunction) trigFunction.get()).period((IAST) f, period, symbol);
        } catch (UnsupportedOperationException uoe) {

        }
      }

      if (f.isAbs()) {
      }

      final IExpr sawtooth = sawtoothPeriod((IAST) f, symbol, engine);
      if (sawtooth.isPresent()) {
        return sawtooth;
      }

      if (f.isPower() && f.base().isFree(symbol)) {
        final IExpr exponential = exponentialPeriod(f.base(), f.exponent(), symbol, engine);
        if (exponential.isPresent()) {
          return exponential;
        }
      }

      if (f.isExp()) {
        f = engine.evaluate(F.Power(S.E, F.Expand(f.exponent())));
        IExpr imF = f.im();
        if (!imF.isZero()) {
          IExpr period_real = periodicity(f.re(), symbol);
          if (period_real.isPresent()) {
            IExpr period_imag = periodicity(imF, symbol);
            if (period_imag.isPresent()) {
              period = lcim(F.List(period_real, period_imag));
            }
          }
        }
        // f = Pow(S.Exp1, expand_mul(f.exp))
        // if im(f) != 0:
        // period_real = periodicity(re(f), symbol)
        // period_imag = periodicity(im(f), symbol)
        // if period_real is not None and period_imag is not None:
        // period = lcim([period_real, period_imag])
      }

      if (f.isPower() && f.base() != S.E) {
        IExpr base = f.base();
        IExpr expo = f.exponent();
        boolean base_has_sym = base.has(symbol);
        boolean expo_has_sym = expo.has(symbol);
        if (base_has_sym && !expo_has_sym) {
          period = periodicity(base, symbol);
        } else if (expo_has_sym && !base_has_sym) {
          period = periodicity(expo, symbol);
        } else {
          period = _periodicity((IAST) f, symbol);
        }
        // base, expo = f.args
        // base_has_sym = base.has(symbol)
        // expo_has_sym = expo.has(symbol)
        //
        // if base_has_sym and not expo_has_sym:
        // period = periodicity(base, symbol)
        //
        // elif expo_has_sym and not base_has_sym:
        // period = periodicity(expo, symbol)
        //
        // else:
        // period = _periodicity(f.args, symbol)


      } else if (f.isTimes()) {
        Pair pair = Expr.asIndependent(f, F.List(symbol));
        IExpr coeff = pair.first();
        IExpr g = pair.second();
        trigFunction = g.isInstance(ITrigonometricFunction.class);
        if (!coeff.equalTo(F.C1).isTrue() || trigFunction.isPresent()) {
          period = periodicity(g, symbol);
        } else {
          if (g.isAST()) {
            period = _periodicity((IAST) g, symbol);
          }
        }
        // elif f.is_Mul:
        // coeff, g = f.as_independent(symbol, as_Add=False)
        // if isinstance(g, TrigonometricFunction) or not equal_valued(coeff, 1):
        // period = periodicity(g, symbol)
        // else:
        // period = _periodicity(g.args, symbol)
      } else if (f.isPlus()) {
        Pair pair = Expr.asIndependent(f, F.List(symbol));
        IExpr k = pair.first();
        IExpr g = pair.second();
        if (!k.isZero()) {
          return periodicity(g, symbol);
        }
        if (g.isAST()) {
          period = _periodicity((IAST) g, symbol);
        }
        // k, g = f.as_independent(symbol)
        // if k is not S.Zero:
        // return periodicity(g, symbol)
        //
        // period = _periodicity(g.args, symbol)
      } else if (period.isNIL()) {
        if (trigFunction.isPresent()) {
          period = shiftedPeriod((IAST) f, trigFunction.get(), symbol, engine);
        }
        if (period.isNIL() && (f.isNumericFunctionAST() || !f.head().isBuiltInSymbol())) {
          // a function of periodic arguments
          period = _periodicity((IAST) f, symbol);
        }
      }
    }
    if (period.isPresent()) {
      if (check) {
        return _check(orig_f, period, symbol);
      }
      return period;
    }
    return F.NIL;
  }



  /**
   * The period of a circular function <code>f</code> of <code>a*x+v(x)</code> with a periodic
   * <code>v</code>: a period of <code>v</code> changes the argument by a multiple of the period of
   * the circular function after some steps, as in <code>Cos(x+Sin(x))</code>.
   */
  private static @AllowNIL IExpr shiftedPeriod(IAST f, IEvaluator circular, ISymbol symbol,
      EvalEngine engine) {
    final IExpr argument = engine.evaluate(F.Expand(f.arg1()));
    if (!argument.isPlus()) {
      return F.NIL;
    }
    final IAST linear = ((IAST) argument).select(term -> !term.isFree(symbol)
        && engine.evaluate(F.D(term, symbol)).isFree(symbol));
    if (linear.isEmpty()) {
      return F.NIL;
    }
    final IExpr rest = periodicity(engine.evaluate(F.Subtract(argument, linear)), symbol);
    if (rest.isNIL() || rest.isZero()) {
      return F.NIL;
    }
    final IExpr full = ((ITrigonometricFunction) circular)
        .period((IAST) f.setAtCopy(1, symbol), F.NIL, symbol);
    final IExpr turns =
        engine.evaluate(F.Divide(F.Times(rest, F.D(linear, symbol)), full));
    return turns.isRational() && !turns.isZero()
        ? engine.evaluate(F.Times(((IRational) turns).denominator(), rest))
        : F.NIL;
  }

  /**
   * The period of <code>Mod(a*x+b, m)</code>, which is <code>m/a</code>, and of the periodic waves
   * <code>SawtoothWave, SquareWave, TriangleWave</code>.
   */
  private static @AllowNIL IExpr sawtoothPeriod(IAST f, ISymbol symbol, EvalEngine engine) {
    final IExpr length;
    if (f.isAST(S.Mod) && (f.isAST2() || f.isAST3()) && f.arg2().isFree(symbol)
        && (f.isAST2() || f.arg3().isFree(symbol))) {
      length = f.arg2();
    } else if (f.isAST1()
        && f.isFunctionID(ID.SawtoothWave, ID.SquareWave, ID.TriangleWave)) {
      length = F.C1;
    } else {
      return F.NIL;
    }
    final IExpr factor = engine.evaluate(F.D(f.arg1(), symbol));
    if (!factor.isFree(symbol) || factor.isZero() || !factor.isRealResult()
        || !length.isRealResult() || length.isZero()) {
      return F.NIL;
    }
    return engine.evaluate(F.Abs(F.Divide(length, factor)));
  }

  /**
   * The period of <code>base^(a*x+b)</code>: <code>2*Pi/Abs(a*Log(base))</code>, if
   * <code>a*Log(base)</code> is imaginary. Parameters are real, as in the period
   * <code>2*Pi/Abs(a)</code> of <code>Sin(a*x)</code>.
   */
  private static @AllowNIL IExpr exponentialPeriod(IExpr base, IExpr exponent, ISymbol symbol,
      EvalEngine engine) {
    final IExpr rate = exponentialRate(base, exponent, symbol, engine);
    if (rate.isNIL() || rate.isPossibleZero(true)) {
      return F.NIL;
    }
    return rate.isRealResult() || !rate.isNumericFunction(true) && isRealProduct(rate)
        ? engine.evaluate(F.Divide(F.Times(F.C2, S.Pi), F.Abs(rate)))
        : F.NIL;
  }

  /** The <code>r</code> of <code>base^exponent==c*E^(I*r*x)</code>. */
  private static @AllowNIL IExpr exponentialRate(IExpr base, IExpr exponent, ISymbol symbol,
      EvalEngine engine) {
    final IExpr factor = engine.evaluate(F.D(exponent, symbol));
    return factor.isFree(symbol) && base.isNumericFunction(true)
        ? engine.evaluate(F.Times(F.CNI, factor, F.Log(base)))
        : F.NIL;
  }

  /** A product of real numbers and symbols. */
  private static boolean isRealProduct(IExpr rate) {
    return (rate.isTimes() ? (IAST) rate : F.List(rate))
        .forAll(x -> x.isRealResult() || x.isVariable());
  }

  /**
   * The smallest period of a function of a real variable or of an integer.
   *
   * @param domain {@link S#Reals} or {@link S#Integers}
   * @return <code>0</code> for a constant and for a function which is proved to have no period, and
   *         <code>1</code> for a function like <code>Sin(Pi*n)</code> which has the same value at
   *         all integers
   */
  public static @AllowNIL IExpr functionPeriod(IExpr f, ISymbol symbol, IExpr domain,
      EvalEngine engine) {
    final IExpr period = periodicity(f, symbol);
    if (domain == S.Integers) {
      if (f.isFree(symbol)) {
        return F.C0;
      }
      return integerPeriod(f, symbol,
          period.isPresent() ? period : modularPeriod(f, symbol, engine), engine);
    }
    return period.isNIL() && isNotPeriodic(f, symbol, engine) ? F.C0 : period;
  }

  private static final long LIMIT_MILLIS = 1000L;

  /**
   * Whether a real function is proved to have no period: a polynomial, an exponential whose
   * absolute value isn't constant, a circular function of a polynomial like <code>Sin(x^2)</code>,
   * whose oscillation gets faster, and the sums in {@link #isNotPeriodicSum}.
   */
  private static boolean isNotPeriodic(IExpr f, ISymbol symbol, EvalEngine engine) {
    if (f.isFree(symbol)) {
      return false;
    }
    if (f.isPolynomial(symbol) && f.isFree(x -> x.isVariable() && !x.equals(symbol), true)) {
      return true;
    }
    if (isCircular(f)) {
      return f.first().isPolynomial(symbol) && hasRealCoefficients(f.first(), symbol, engine)
          && !engine.evaluate(F.D(f.first(), symbol)).isFree(symbol);
    }
    if (f.isTimes()) {
      final IAST factors = ((IAST) f).select(x -> !x.isFree(symbol));
      return factors.argSize() == 1 && ((IAST) f).forAll(x -> !x.isFree(symbol) || isNonZero(x))
          && isNotPeriodic(factors.arg1(), symbol, engine);
    }
    if (f.isPlus()) {
      final IAST terms = ((IAST) f).select(x -> !x.isFree(symbol));
      return terms.argSize() == 1 ? isNotPeriodic(terms.arg1(), symbol, engine)
          : isNotPeriodicSum(terms, symbol, engine);
    }
    if (!f.isPower() || !f.base().isFree(symbol)) {
      return false;
    }
    final IExpr rate = exponentialRate(f.base(), f.exponent(), symbol, engine);
    return rate.isPresent() && rate.isNumericFunction(true)
        && !engine.evaluate(F.Im(rate)).isPossibleZero(true);
  }

  private static boolean isNonZero(IExpr factor) {
    return factor.isNumericFunction(true) && !factor.isPossibleZero(true);
  }

  private static boolean hasRealCoefficients(IExpr polynomial, ISymbol symbol,
      EvalEngine engine) {
    final IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, symbol));
    return coefficients.isList() && ((IAST) coefficients).forAll(IExpr::isRealResult);
  }

  /**
   * Whether a sum of bounded periodic terms and other terms is proved to have no period.
   *
   * <p>
   * If the other terms have a limit at <code>Infinity</code> and aren't constant, the difference
   * from a periodic function would tend to a constant, or an infinite limit would be the one of a
   * periodic function. Without other terms the periods are compared: a sum with a period has
   * frequencies whose ratios are rational, so two parts with an irrational ratio of their periods
   * have no common one.
   */
  private static boolean isNotPeriodicSum(IAST terms, ISymbol symbol, EvalEngine engine) {
    final IASTAppendable others = F.PlusAlloc(terms.argSize());
    // the periods of the parts whose ratios aren't rational, and the parts
    final IASTAppendable periods = F.ListAlloc();
    final IASTAppendable parts = F.ListAlloc();
    for (IExpr term : terms) {
      final IExpr period = periodicity(term, symbol);
      if (period.isNIL()) {
        others.append(term);
        continue;
      }
      if (period.isZero() || !isBoundedPeriodic(term, symbol, engine)) {
        return false;
      }
      boolean isNew = true;
      for (int i = 1; i < periods.size() && isNew; i++) {
        final IExpr ratio = engine.evaluate(F.Divide(period, periods.get(i)));
        if (ratio.isRational()) {
          parts.set(i, F.Plus(parts.get(i), term));
          isNew = false;
        } else if (!engine.evaluate(F.Element(ratio, S.Rationals)).isFalse()) {
          return false;
        }
      }
      if (isNew) {
        periods.append(period);
        parts.append(term);
      }
    }
    if (others.isEmpty()) {
      return parts.argSize() > 1 && parts.forAll(part -> isNotConstant(part, symbol, engine));
    }
    if (!others.isFree(x -> x.isVariable() && !x.equals(symbol), true)
        || !isNotConstant(others, symbol, engine)) {
      return false;
    }
    final IExpr limit = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Limit(others, F.Rule(symbol, F.CInfinity))), LIMIT_MILLIS);
    return limit.isInfinity() || limit.isNegativeInfinity() || limit.isRealResult();
  }

  private static boolean isNotConstant(IExpr f, ISymbol symbol, EvalEngine engine) {
    final IExpr derivative = engine.evaluate(F.D(f, symbol));
    return derivative.isFree(S.D, true) && !derivative.isPossibleZero(true);
  }

  /** A polynomial in <code>Sin</code>, <code>Cos</code> and the waves of real linear arguments. */
  private static boolean isBoundedPeriodic(IExpr f, ISymbol symbol, EvalEngine engine) {
    if (f.isFree(symbol)) {
      return f.isRealResult();
    }
    if (f.isPlus() || f.isTimes()) {
      return ((IAST) f).forAll(x -> isBoundedPeriodic(x, symbol, engine));
    }
    if (f.isPower()) {
      return f.exponent().isInteger() && f.exponent().isPositive()
          && isBoundedPeriodic(f.base(), symbol, engine);
    }
    if (!f.isAST1() || !f.isFunctionID(ID.Sin, ID.Cos, ID.TriangleWave)) {
      return false;
    }
    final IExpr slope = engine.evaluate(F.D(f.first(), symbol));
    return slope.isFree(symbol) && slope.isRealResult()
        && engine.evaluate(F.subst(f.first(), symbol, F.C0)).isRealResult();
  }

  private static final int MAX_INTEGER_PERIOD = 1000;

  /**
   * The smallest period of a function on the integers, whose <code>period</code> on the reals is
   * known: <code>Sin(2*Pi*n/7)</code> has the period 7. With <code>period==p/q</code> the number
   * <code>p</code> is a period, and the smallest one divides it.
   */
  private static @AllowNIL IExpr integerPeriod(IExpr f, ISymbol symbol, IExpr period,
      EvalEngine engine) {
    if (period.isNIL()) {
      return F.NIL;
    }
    if (period.isZero()) {
      return F.C0;
    }
    if (!period.isRational()) {
      return period.isIrrational() == COMPARE_TERNARY.TRUE ? F.C0 : F.NIL;
    }
    final int p = ((IRational) period).numerator().toIntDefault();
    if (p < 1 || p > MAX_INTEGER_PERIOD) {
      return F.NIL;
    }
    final IExpr[] values = new IExpr[p];
    for (int n = 0; n < p; n++) {
      engine.checkTimeLimit();
      values[n] = engine.evaluate(F.xreplace(f, symbol, F.ZZ(n)));
    }
    for (int d = 1; d < p; d++) {
      if (p % d == 0) {
        boolean isPeriod = true;
        for (int n = 0; n < p && isPeriod; n++) {
          engine.checkTimeLimit();
          isPeriod = values[n].equals(values[(n + d) % p])
              || engine.evaluate(F.Subtract(values[n], values[(n + d) % p])).isPossibleZero(true);
        }
        if (isPeriod) {
          return F.ZZ(d);
        }
      }
    }
    return F.ZZ(p);
  }

  /**
   * A period on the integers of a function of terms like <code>Mod(p(n),m)</code>,
   * <code>Sin(Pi*p(n))</code> or <code>(-1)^p(n)</code> with a polynomial <code>p</code>, whose
   * coefficients are rational. If <code>q</code> is a common denominator of the ones of
   * <code>p/m</code>, the difference of <code>p(n+q)/m</code> and <code>p(n)/m</code> is an
   * integer.
   *
   * @return {@link F#NIL} if there is another term which depends on <code>symbol</code>
   */
  private static @AllowNIL IExpr modularPeriod(IExpr f, ISymbol symbol, EvalEngine engine) {
    if (f.isFree(symbol)) {
      return F.C1;
    }
    if (!f.isAST()) {
      return F.NIL;
    }
    IExpr turns = F.NIL;
    if (f.isAST(S.Mod, 3) && f.second().isFree(symbol)) {
      turns = F.Divide(f.first(), f.second());
    } else if (isCircular(f)) {
      turns = F.Divide(f.first(), F.Times(F.C2, S.Pi));
    } else if (f.isPower() && f.base().isMinusOne()) {
      turns = F.Divide(f.exponent(), F.C2);
    } else if (f.isPower() && f.base() == S.E) {
      turns = F.Divide(f.exponent(), F.Times(F.C2, F.CI, S.Pi));
    }
    if (turns.isPresent()) {
      final IExpr polynomial = engine.evaluate(F.Expand(turns));
      if (polynomial.isPolynomial(symbol)) {
        final IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, symbol));
        if (coefficients.isList() && coefficients.argSize() > 1
            && ((IAST) coefficients).rest().forAll(IExpr::isRational)) {
          return engine.evaluate(((IAST) coefficients).rest()
              .map(c -> ((IRational) c).denominator(), 1).apply(S.LCM));
        }
      }
    }
    if (!f.isNumericFunctionAST() && f.head().isBuiltInSymbol()) {
      return F.NIL;
    }
    final IASTAppendable periods = F.ast(S.LCM);
    for (IExpr argument : (IAST) f) {
      final IExpr period = modularPeriod(argument, symbol, engine);
      if (period.isNIL()) {
        return F.NIL;
      }
      periods.append(period);
    }
    return periods.isEmpty() ? F.NIL : engine.evaluate(periods);
  }

  private static boolean isCircular(IExpr f) {
    return f.isAST1() && f.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec, ID.Csc);
  }

  private static IExpr _periodicity(IAST args, ISymbol symbol) {
    IASTAppendable periods = F.ListAlloc();
    for (int i = 1; i < args.size(); i++) {
      IExpr f = args.get(i);
      IExpr period = periodicity(f, symbol);
      if (period.isNIL()) {
        return F.NIL;
      }
      if (!period.isZero()) {
        periods.append(period);
      }
    }
    if (periods.argSize() > 1) {
      return lcim(periods);
    }
    if (periods.argSize() == 1) {
      return periods.arg1();
    }
    return F.NIL;
  }

  static IExpr lcim(IAST numbers) {
    IExpr result = F.NIL;
    if (numbers.forAll(x -> x.isIrrational() == COMPARE_TERNARY.TRUE)) {
      final EvalEngine engine = EvalEngine.get();
      IAST factorized_nums = numbers.map(num -> S.Factor.of(engine, num));
      IAST factors_num = factorized_nums.map(num -> num.asCoeffMul());
      if (factors_num.argSize() > 0) {
        IExpr term = factors_num.getPart(1, 2);
        if (factors_num.forAll(x -> x.second().equals(term))) {
          IExpr common_term = term;
          IAST coeffs = factors_num.map(x -> x.first());
          result = F.Times.of(engine, coeffs.apply(S.PolynomialLCM), common_term);
        }
      }
    } else if (numbers.forAll(x -> x.isRational())) {
      result = EvalEngine.get().evaluate(numbers.apply(S.PolynomialLCM));
    }
    return result;
  }
}
