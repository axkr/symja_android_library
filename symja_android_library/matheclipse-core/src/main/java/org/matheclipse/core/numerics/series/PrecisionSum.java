package org.matheclipse.core.numerics.series;

import java.util.HashMap;
import java.util.Map;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApcomplexMath;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatAccuracy;
import org.matheclipse.external.apfloat.ApfloatSeriesAcceleration;
import org.matheclipse.parser.client.ParserConfig;

/**
 * The value of an infinite series <code>Sum(f(k), {k, a, Infinity})</code> with a given number of
 * digits. The terms are evaluated numerically with guard digits and added with a fixed precision.
 * <ul>
 * <li>Terms which decrease at least geometrically are added until they don't change the sum.
 * <li>The sum of real terms with alternating signs is the Cohen-Rodriguez Villegas-Zagier
 * acceleration of their first terms, checked against a longer acceleration.
 * <li>The sum of real terms of one sign is the Euler-Maclaurin formula: the first terms, the
 * integral of the tail and the derivative corrections at the start of the tail.
 * </ul>
 * A series which is none of these, or whose terms don't evaluate to numbers, has no value here.
 */
public final class PrecisionSum {

  /** The result for a series with an infinite term like <code>1/(k-20)^2</code>. */
  public static final Apcomplex INFINITE_TERM = new Apcomplex(Apfloat.ZERO, Apfloat.ZERO);

  /** The number of terms which are evaluated to classify the series. */
  private static final int PROBE = 16;

  /** The largest number of terms which are added one by one. */
  private static final long MAX_TERMS = 200_000L;

  /** A run of this many zero terms ends a sum of terms which decrease geometrically. */
  private static final int MAX_ZERO_RUN = 1000;

  /**
   * Terms which decrease more slowly than <code>k^-SLOW_DECAY</code> have a tail integral which is
   * hard to evaluate numerically.
   */
  private static final double SLOW_DECAY = 1.6;

  /** The index from which on the integral of a tail is scaled. */
  private static final long LARGE_TAIL = 1L << 17;

  /** The time limit of the antiderivative of the tail and of its limit. */
  private static final long SYMBOLIC_SECONDS = 3L;

  /** The digits beyond the ones of the terms for the values of an antiderivative. */
  private static final long TAIL_GUARD = 10L;

  /** The largest leaf count of a rational function whose antiderivative is looked for first. */
  private static final long MAX_RATIONAL_LEAVES = 30L;

  /** The largest number of derivative corrections of the Euler-Maclaurin formula. */
  private static final int MAX_CORRECTIONS = 14;

  /** A derivative which grows beyond this leaf count ends the corrections. */
  private static final long MAX_DERIVATIVE_LEAVES = 4000L;

  /** the summand, see {@link #withWorkingPrecision(IExpr, long)} */
  private IExpr function;
  /** the summand as it was given */
  private final IExpr original;
  private final ISymbol variable;
  /** the digits of the result */
  private final long digits;
  /** the digits of the terms and of the sum */
  private final long work;
  private final EvalEngine engine;
  private final FixedPrecisionApcomplexHelper helper;
  private final FixedPrecisionApfloatHelper realHelper;
  /** the exponent s of terms like k^-s, from {@link #decaysFasterThanHarmonic(long)} */
  private double decay = Double.POSITIVE_INFINITY;
  /** the index from which on the terms decrease regularly: a peak like 1/((k-700)^2+1) is before */
  private long regular = 0L;
  /**
   * the terms with an inner numerical sum, each of which takes long, <code>null</code> for a
   * summand without one
   */
  private final Map<IInteger, Apcomplex> nestedTerms;
  /** whether one of the first terms has no value */
  private boolean missingTerm = false;

  private PrecisionSum(IExpr function, ISymbol variable, long digits, EvalEngine engine) {
    this.variable = variable;
    this.digits = digits;
    this.work = digits + 10L;
    this.original = function;
    this.function = withWorkingPrecision(function, work);
    this.nestedTerms = function.isFree(S.NSum, true) ? null : new HashMap<>();
    this.engine = engine;
    this.helper = new FixedPrecisionApcomplexHelper(work);
    this.realHelper = new FixedPrecisionApfloatHelper(work);
  }

  /** The inner numerical sums of <code>function</code> with the digits of the terms. */
  private static IExpr withWorkingPrecision(IExpr function, long work) {
    if (function.isFree(S.NSum, true)) {
      return function;
    }
    return function.replaceAll(x -> {
      if (x.isAST(S.NSum) && x.argSize() >= 2 && ((IAST) x).forAll(arg -> !arg.isRuleAST())) {
        IASTAppendable sum = ((IAST) x).copyAppendable(1);
        sum.append(F.Rule(S.WorkingPrecision, F.ZZ(work)));
        return sum;
      }
      return F.NIL;
    }).orElse(function);
  }

  /** The behaviour of the terms of a series at large indices. */
  public enum Tail {
    /**
     * The terms have one sign and decrease at most like <code>1/k</code>, or don't decrease: the
     * exponents <code>s</code> of <code>k^-s</code> at far terms are below 1, and change so little
     * that they stay there.
     */
    DIVERGENT,
    /**
     * The terms decrease slowly at first and fast from a large index on, like
     * <code>Exp(-k^2/10^12)</code>.
     */
    FLAT,
    /** The terms rise up to a large index and decrease fast behind it. */
    PEAK,
    /** None of these, or undecided. */
    OTHER
  }

  /** The behaviour of the terms of <code>Sum(function, {variable, lower, Infinity})</code>. */
  public static Tail tail(IExpr function, ISymbol variable, long lower, EvalEngine engine) {
    return new PrecisionSum(function, variable, ParserConfig.MACHINE_PRECISION, engine)
        .tail(lower);
  }

  /** Are the terms of the series {@link Tail#DIVERGENT}. */
  public static boolean diverges(IExpr function, ISymbol variable, long lower, EvalEngine engine) {
    return tail(function, variable, lower, engine) == Tail.DIVERGENT;
  }

  private Tail tail(long lower) {
    if (!function.isFree(S.NSum, true) || lower > MAX_LOWER) {
      return Tail.OTHER;
    }
    int sign = 0;
    double previousSize = 0.0;
    double[] exponents = new double[3];
    for (int i = -4; i < 4; i++) {
      // neighbouring terms too: the far terms of an oscillating series may have one sign by chance
      IInteger n = i < 0 ? F.ZZ(lower + PROBE + i)
          : F.ZZ(Math.max(lower, 1L) + FAR_TERM).shiftLeft(i);
      Apcomplex t = term(n);
      if (t == null || t.imag().signum() != 0 || t.real().signum() == 0
          || (sign != 0 && t.real().signum() != sign)) {
        return Tail.OTHER;
      }
      sign = t.real().signum();
      double size = ApfloatMath.log(ApfloatMath.abs(t.real()).precision(20L)).doubleValue();
      if (i > 0) {
        exponents[i - 1] = (previousSize - size) / Math.log(2.0);
      }
      previousSize = size;
    }
    if (exponents[0] <= 0.0 && exponents[1] <= 0.0 && exponents[2] <= 0.0) {
      return decreasesFar(lower, sign) ? Tail.PEAK : Tail.DIVERGENT;
    }
    double change = Math.max(Math.abs(exponents[1] - exponents[0]),
        Math.abs(exponents[2] - exponents[1]));
    final boolean slow = (change < 0.02 && exponents[2] + 8.0 * change < 0.97)
        // the harmonic series
        || (change < 5.0e-4 && exponents[2] < MAX_DIVERGENT);
    final boolean flat = exponents[0] >= 0.0 && exponents[0] < 0.97
        && exponents[1] >= exponents[0] && exponents[2] >= exponents[1];
    if (slow || flat) {
      if (decreasesFar(lower, sign)) {
        return flat ? Tail.FLAT : Tail.PEAK;
      }
      return slow ? Tail.DIVERGENT : Tail.OTHER;
    }
    return Tail.OTHER;
  }

  /** The largest lower limit: the indices next to it are <code>long</code> values. */
  private static final long MAX_LOWER = Long.MAX_VALUE - (1L << 40);

  /**
   * The exponent of the harmonic series with a tolerance for the terms with a small index. Whether
   * a smaller exponent is above <code>1</code> is decided by {@link #farExcess(IExpr, long)}.
   */
  private static final double MAX_DIVERGENT = 1.0005;

  /** The smallest difference to the exponent <code>1</code> which isn't a rounding error. */
  private static final double MIN_EXCESS = 1.0e-9;

  /** The indices <code>2^i</code> of the terms in {@link #decreasesFar(long, int)}. */
  private static final int FIRST_FAR_POWER = 20;
  private static final int LAST_FAR_POWER = 140;

  /** The time in milliseconds for the terms in {@link #decreasesFar(long, int)}. */
  private static final long FAR_MILLIS = 300L;

  /**
   * Whether the terms decrease faster than <code>1/k</code> or change their sign at a much larger
   * index. Terms without a value there, or with one which takes too long, decide nothing.
   */
  private boolean decreasesFar(long lower, int sign) {
    // machine numbers in the summand would lose all digits of a difference
    final IExpr exact = AbstractFractionSym.rationalize(function, false).orElse(function);
    IExpr decreases = TimeLimits.callOrNil(engine, () -> {
      IInteger start = F.ZZ(Math.max(lower, 1L));
      for (int i = FIRST_FAR_POWER; i <= LAST_FAR_POWER; i += 5) {
        Apcomplex a = farTerm(exact, start.shiftLeft(i));
        Apcomplex b = farTerm(exact, start.shiftLeft(i + 1));
        if (a == null || b == null) {
          return S.False;
        }
        if (b.imag().signum() != 0 || b.real().signum() != sign || a.real().signum() != sign) {
          return S.True;
        }
        double ratio = ApfloatMath.log(a.real().divide(b.real()).precision(20L)).doubleValue();
        if (ratio > MAX_DIVERGENT * Math.log(2.0)) {
          return S.True;
        }
      }
      return farExcess(exact, lower) > MIN_EXCESS ? S.True : S.False;
    }, MachineProfile.millis(FAR_MILLIS));
    return decreases.isTrue();
  }

  /**
   * How much the exponent <code>s</code> of terms which decrease like the power <code>k^-s</code>
   * is above <code>1</code>, measured at so large indices that terms of a lower order, as in
   * <code>1/(k^s+1)</code>, don't change it.
   *
   * @return <code>0</code> if the exponent still changes there, like the one of
   *         <code>1/(k*Log(k))</code>, or if the terms have no value there
   */
  private double farExcess(IExpr exact, long lower) {
    IInteger start = F.ZZ(Math.max(lower, 1L));
    double[] excess = new double[2];
    for (int i = 0; i < 2; i++) {
      final int power = i == 0 ? LAST_FAR_POWER / 2 : LAST_FAR_POWER;
      Apcomplex a = farTerm(exact, start.shiftLeft(power));
      Apcomplex b = farTerm(exact, start.shiftLeft(power + 1));
      if (a == null || b == null || a.imag().signum() != 0 || b.imag().signum() != 0
          || a.real().signum() == 0 || a.real().signum() != b.real().signum()) {
        return 0.0;
      }
      excess[i] = ApfloatMath.log(a.real().divide(b.real()).precision(20L)).doubleValue()
          / Math.log(2.0) - 1.0;
    }
    return Math.abs(excess[1] - excess[0]) <= 0.01 * Math.abs(excess[1]) + MIN_EXCESS ? excess[1]
        : 0.0;
  }

  /** The value of <code>summand</code> at <code>n</code>, <code>null</code> if it has none. */
  private Apcomplex farTerm(IExpr summand, IInteger n) {
    // a difference of neighbouring terms loses about twice the digits of the index
    long precision = work + (long) (0.7 * n.bitLength());
    try {
      IExpr value =
          engine.evalN(F.subst(summand, x -> x.equals(variable) ? n : F.NIL), precision);
      return value.isNumber() ? ((INumber) value).apcomplexValue() : null;
    } catch (ApfloatRuntimeException | ArithmeticException ex) {
      return null;
    }
  }

  /** The index of the first of the terms whose decrease {@link #diverges(long)} looks at. */
  private static final long FAR_TERM = 1L << 14;

  /**
   * The value of <code>Sum(function, {variable, lower, Infinity})</code> with <code>digits</code>
   * correct digits.
   *
   * @return <code>null</code> if the series isn't of a kind which is summed here,
   *         {@link #INFINITE_TERM} if a term is infinite
   */
  public static Apcomplex sum(IExpr function, ISymbol variable, long lower, long digits,
      EvalEngine engine) {
    return new PrecisionSum(function, variable, digits, engine).sum(lower);
  }

  /**
   * The value of <code>Sum(function, {variable, lower, Infinity})</code> for terms which don't
   * follow a smooth law of their own (an arithmetic function of the index), but are bounded in
   * size by the terms of <code>majorant</code>, which decrease geometrically: the terms are added
   * until those of the majorant don't change the sum.
   *
   * @return <code>null</code> if the majorant doesn't decrease geometrically
   */
  public static Apcomplex sumDominated(IExpr function, IExpr majorant, ISymbol variable,
      long lower, long digits, EvalEngine engine) {
    PrecisionSum bound = new PrecisionSum(majorant, variable, digits, engine);
    Apcomplex[] probe = new Apcomplex[PROBE];
    for (int i = 0; i < PROBE; i++) {
      probe[i] = bound.term(lower + i);
      if (probe[i] == null) {
        return null;
      }
    }
    if (!bound.decreasesGeometrically(probe) || !bound.decreasesGeometricallyFar(lower, probe)) {
      return null;
    }
    return new PrecisionSum(function, variable, digits, engine).directDominated(lower, bound);
  }

  /** The terms added until three terms in a row of <code>bound</code> don't change the sum. */
  private Apcomplex directDominated(long lower, PrecisionSum bound) {
    Apcomplex sum = Apcomplex.ZERO;
    // the sum of the majorant: where the terms cancel to 0, the tail is small against it
    Apcomplex boundSum = Apcomplex.ZERO;
    int small = 0;
    for (long n = lower; n < lower + MAX_TERMS; n++) {
      if ((n & 63L) == 0L) {
        engine.checkTimeLimit();
      }
      Apcomplex t = term(n);
      Apcomplex b = bound.term(n);
      if (t == null || b == null) {
        return null;
      }
      sum = helper.add(sum, t);
      boundSum = helper.add(boundSum, b);
      if ((b.real().signum() == 0 && b.imag().signum() == 0) || negligible(b, sum)
          || (sum.real().signum() == 0 && sum.imag().signum() == 0
              && negligible(b, boundSum))) {
        if (++small >= 3) {
          return sum;
        }
      } else {
        small = 0;
      }
    }
    return null;
  }

  /** The numeric value of the term with index <code>n</code>, <code>null</code> if it has none. */
  private Apcomplex term(long n) {
    return term(F.ZZ(n));
  }

  private Apcomplex term(IInteger n) {
    if (nestedTerms == null) {
      return calculateTerm(n);
    }
    Apcomplex known = nestedTerms.get(n);
    if (known == null) {
      known = calculateTerm(n);
      if (known != null) {
        nestedTerms.put(n, known);
      }
    }
    return known;
  }

  private Apcomplex calculateTerm(IInteger n) {
    IExpr value = engine.evalN(F.subst(function, x -> x.equals(variable) ? n : F.NIL), work);
    if (value.isNumber()) {
      return helper.valueOf(((INumber) value).apcomplexValue());
    }
    return null;
  }

  private Apcomplex sum(long lower) {
    if (lower > MAX_LOWER) {
      return null;
    }
    Apcomplex rational = rationalWithFarPoles(lower);
    if (rational != null) {
      return rational;
    }
    if (digits > ParserConfig.MACHINE_PRECISION || function.equals(original)) {
      return sumOfTerms(lower);
    }
    final Apcomplex[] sum = new Apcomplex[1];
    if (sumInTime(lower, sum) && !missingTerm) {
      return sum[0];
    }
    // the inner sums take too long or have no value with the digits of the terms: their values
    // with the digits of a machine number
    function = original;
    nestedTerms.clear();
    decay = Double.POSITIVE_INFINITY;
    regular = 0L;
    return sumInTime(lower, sum) ? sum[0] : null;
  }

  /** The time in milliseconds for the sum of a summand with an inner numerical sum. */
  private static final long NESTED_MILLIS = 40_000L;

  /**
   * {@link #sumOfTerms(long)} with a time limit.
   *
   * @param sum gets the sum as its element <code>0</code>
   * @return <code>false</code> if the limit ran out
   */
  private boolean sumInTime(long lower, Apcomplex[] sum) {
    return TimeLimits.callOrNil(engine, () -> {
      sum[0] = sumOfTerms(lower);
      return S.True;
    }, MachineProfile.millis(NESTED_MILLIS)).isPresent();
  }

  private Apcomplex sumOfTerms(long lower) {
    Apcomplex[] probe = new Apcomplex[PROBE];
    boolean real = true;
    for (int i = 0; i < PROBE; i++) {
      probe[i] = term(lower + i);
      if (probe[i] == null) {
        missingTerm = true;
        return null;
      }
      real &= probe[i].imag().signum() == 0;
    }
    if (probe[0].equals(Apcomplex.ZERO) && !probe[1].equals(Apcomplex.ZERO)) {
      // Log(1) in the first term has no sign
      return sumOfTerms(lower + 1L);
    }
    if (decreasesGeometrically(probe) && decreasesGeometricallyFar(lower, probe)) {
      return direct(lower);
    }
    if (!real) {
      // the Euler-Maclaurin formula holds for a smooth complex function too
      return withLevinFallback(eulerMaclaurin(lower), lower);
    }
    int signs = ApfloatSeriesAcceleration.signPattern(probe);
    if (signs == 0) {
      return alternating(lower);
    }
    if (signs == 1) {
      return withLevinFallback(eulerMaclaurin(lower), lower);
    }
    return null;
  }

  /** The guard digits of the poles and residues in {@link #rationalWithFarPoles(long)}. */
  private static final long POLE_GUARD = 20L;

  /**
   * The sum of a rational function <code>p(k)/q(k)</code> with a pole near the real axis behind the
   * first terms, like <code>1/((k-5000)^2+1)</code>, whose peak a few sampled terms don't show:
   * <code>-Sum(c(j)*PolyGamma(0, lower - r(j)), {j, 1, n})</code> for the simple zeros
   * <code>r(j)</code> of <code>q</code> and the residues <code>c(j)</code>, or the closed form of the
   * exact sum if <code>q</code> has multiple zeros.
   *
   * @return <code>null</code> if the summand is no such function, {@link #INFINITE_TERM} if an
   *         index is a zero of <code>q</code>
   */
  private Apcomplex rationalWithFarPoles(long lower) {
    if (function.isPolynomial(variable) || !function.isFree(S.NSum, true)) {
      return null;
    }
    final IExpr exact = AbstractFractionSym.rationalize(function, false).orElse(function);
    if (!isRationalFunction(exact)) {
      return null;
    }
    IExpr together = engine.evaluate(F.Together(exact));
    IExpr p = engine.evaluate(F.Numerator(together));
    IExpr q = engine.evaluate(F.Denominator(together));
    if (!p.isPolynomial(variable) || !q.isPolynomial(variable)) {
      return null;
    }
    IExpr degree = engine
        .evaluate(F.Subtract(F.Exponent(q, variable), F.Exponent(p, variable)));
    if (degree.toIntDefault() < 2) {
      return null;
    }
    // Sum(c(j), {j, 1, n}) == 0: the digits of the size of the poles cancel too
    final long precision = work + POLE_GUARD;
    IExpr roots = TimeLimits.evaluateOrNil(F.ast(new IExpr[] {F.Equal(q, F.C0), variable,
        F.Rule(S.WorkingPrecision, F.ZZ(precision))}, S.NSolve), MachineProfile.millis(POLE_MILLIS));
    if (!roots.isListOfLists() || roots.argSize() < 1) {
      return null;
    }
    IASTAppendable poles = F.ListAlloc(roots.argSize());
    boolean far = false;
    boolean simple = true;
    for (IExpr rule : (IAST) roots) {
      IExpr pole = rule.first().second();
      if (!pole.isNumber()) {
        return null;
      }
      final double re = pole.re().evalf();
      if (re > lower - 0.5 && re < Long.MAX_VALUE / 2 && Math.abs(re - Math.rint(re)) < 1.0e-6
          && engine.evaluate(F.subst(q, x -> x.equals(variable) ? F.ZZ(Math.round(re)) : F.NIL))
              .isZero()) {
        return INFINITE_TERM;
      }
      far |= re > lower + PROBE / 2;
      for (IExpr other : poles) {
        simple &= F.Abs(F.Subtract(pole, other)).evalf() > 1.0e-8 * (1.0 + F.Abs(pole).evalf());
      }
      poles.append(pole);
    }
    if (!far) {
      return null;
    }
    if (!simple) {
      IExpr closed =
          TimeLimits.evaluateOrNil(F.Sum(exact, F.List(variable, F.ZZ(lower), F.CInfinity)),
              MachineProfile.millis(1000L * SYMBOLIC_SECONDS));
      if (closed.isNIL() || !closed.isNumericFunction(true) || !closed.isFreeAST(S.Sum)) {
        return null;
      }
      IExpr value = engine.evalN(closed, precision);
      return value.isNumber() ? realPart(((INumber) value).apcomplexValue()) : null;
    }
    IExpr residue = F.Divide(p, engine.evaluate(F.D(q, variable)));
    Apcomplex sum = Apcomplex.ZERO;
    double largest = 0.0;
    for (IExpr pole : poles) {
      engine.checkTimeLimit();
      IExpr value = engine.evalQuiet(F.N(
          F.Times(F.CN1, F.subst(residue, x -> x.equals(variable) ? pole : F.NIL),
              F.PolyGamma(F.C0, F.Subtract(F.ZZ(lower), pole))),
          F.ZZ(precision)));
      if (!value.isNumber()) {
        return null;
      }
      Apcomplex part = ((INumber) value).apcomplexValue();
      largest = Math.max(largest, ApcomplexMath.abs(part).doubleValue());
      sum = sum.add(part);
    }
    final double size = ApcomplexMath.abs(sum).doubleValue();
    if (!(size > largest * Math.pow(10.0, -0.5 * POLE_GUARD))) {
      // too many digits cancel
      return null;
    }
    return realPart(sum);
  }

  /** The time in milliseconds for the zeros of the denominator of a rational function. */
  private static final long POLE_MILLIS = 1000L;

  /** Whether <code>expr</code> is built from the index and rational numbers by arithmetic. */
  private boolean isRationalFunction(IExpr expr) {
    if (expr.equals(variable) || expr.isRational()) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(this::isRationalFunction);
    }
    return expr.isPower() && expr.exponent().isInteger() && isRationalFunction(expr.base());
  }

  /** The real part of the sum of real terms, with the digits of the terms. */
  private Apcomplex realPart(Apcomplex value) {
    return helper.valueOf(new Apcomplex(value.real()));
  }

  /**
   * Test if the non-zero terms of the second half of the probe shrink by a factor of at most
   * <code>0.9</code> from one to the next.
   */
  private boolean decreasesGeometrically(Apcomplex[] probe) {
    Apfloat previous = null;
    int ratios = 0;
    for (int i = PROBE / 2; i < PROBE; i++) {
      Apfloat size = ApfloatMath.abs(probe[i].real()).add(ApfloatMath.abs(probe[i].imag()));
      if (size.signum() == 0) {
        continue;
      }
      if (previous != null) {
        if (size.doubleValue() > 0.9 * previous.doubleValue() && !ApfloatAccuracy.tiny(size, previous)) {
          return false;
        }
        ratios++;
      }
      previous = size;
    }
    return ratios >= 3;
  }

  /**
   * Test if the terms shrink by a factor of at most <code>0.9</code> far beyond the probe too: the
   * ratio of the terms of a power <code>k^-s</code> approaches <code>1</code>, a few terms of it
   * shrink as fast as a geometric series.
   */
  private boolean decreasesGeometricallyFar(long lower, Apcomplex[] probe) {
    long far = lower + 16L * PROBE;
    Apfloat largest = Apfloat.ZERO;
    for (Apcomplex t : probe) {
      Apfloat size = ApfloatMath.abs(t.real()).add(ApfloatMath.abs(t.imag()));
      if (size.compareTo(largest) > 0) {
        largest = size;
      }
    }
    Apcomplex a = settledTerm(far, largest);
    Apcomplex b = settledTerm(far + 1L, largest);
    if (a == null || b == null) {
      return false;
    }
    Apfloat sizeA = ApfloatMath.abs(a.real()).add(ApfloatMath.abs(a.imag()));
    Apfloat sizeB = ApfloatMath.abs(b.real()).add(ApfloatMath.abs(b.imag()));
    if (sizeB.signum() == 0) {
      return true;
    }
    if (sizeA.signum() == 0) {
      return false;
    }
    return ApfloatAccuracy.tiny(sizeB, sizeA) || sizeB.doubleValue() <= 0.9 * sizeA.doubleValue();
  }

  /**
   * The value of the term with index <code>n</code>, evaluated with twice the digits, at most with
   * the precision limit, until two
   * evaluations agree in their leading digits: a far term like <code>Log(1 + 3^-k)</code> cancels
   * to noise at the working precision. A term which is far below the <code>largest</code> term of
   * the probe with the precision limit is negligible: <code>0</code>.
   *
   * @return <code>null</code> if the term has no value or doesn't settle below the precision limit
   */
  private Apcomplex settledTerm(long n, Apfloat largest) {
    Apcomplex previous = term(n);
    final long maxDigits = Math.max(work, Config.MAX_PRECISION_APFLOAT);
    if (work >= maxDigits) {
      // no digits beyond the working precision: the term as it is
      return previous;
    }
    long digits = work;
    while (previous != null && digits < maxDigits) {
      // the last evaluation is at the precision limit
      digits = Math.min(2L * digits, maxDigits);
      IExpr value =
          engine.evalN(F.subst(function, x -> x.equals(variable) ? F.ZZ(n) : F.NIL), digits);
      if (!value.isNumber()) {
        return null;
      }
      Apcomplex current = ((INumber) value).apcomplexValue();
      Apfloat size = ApfloatMath.abs(current.real()).add(ApfloatMath.abs(current.imag()));
      Apcomplex difference = current.subtract(previous);
      Apfloat change = ApfloatMath.abs(difference.real()).add(ApfloatMath.abs(difference.imag()));
      if (change.signum() == 0
          || size.signum() != 0 && change.scale() - size.scale() < -SETTLED_DIGITS) {
        return current;
      }
      if (digits == maxDigits && maxDigits >= 2L * work && largest.signum() != 0
          && (size.signum() == 0 || size.scale() < largest.scale() - 2L * work)) {
        // below the noise of the precision limit or far below the terms of the probe: the terms
        // are summed directly before they get there
        return Apcomplex.ZERO;
      }
      previous = current;
    }
    return null;
  }

  /** The leading digits in which two evaluations of a term agree when it has settled. */
  private static final long SETTLED_DIGITS = 8L;

  /** The terms added until three in a row don't change the sum. */
  private Apcomplex direct(long lower) {
    Apcomplex sum = Apcomplex.ZERO;
    int small = 0;
    int zeros = 0;
    for (long n = lower; n < lower + MAX_TERMS; n++) {
      if ((n & 63L) == 0L) {
        engine.checkTimeLimit();
      }
      Apcomplex t = term(n);
      if (t == null) {
        return null;
      }
      sum = helper.add(sum, t);
      if (t.real().signum() == 0 && t.imag().signum() == 0) {
        // a run of zero terms behind a negligible one, or a long run: the terms have ended
        zeros++;
        if ((small > 0 && zeros >= 3) || zeros >= MAX_ZERO_RUN) {
          return sum;
        }
        continue;
      }
      zeros = 0;
      if (negligible(t, sum)) {
        if (++small >= 3) {
          return sum;
        }
      } else {
        small = 0;
      }
    }
    return null;
  }

  /** Test if <code>t</code> is below the last working digit of <code>sum</code>. */
  private boolean negligible(Apcomplex t, Apcomplex sum) {
    long scale = Math.max(sum.real().scale(), sum.imag().scale());
    if (sum.real().signum() == 0 && sum.imag().signum() == 0) {
      return false;
    }
    long termScale = Math.max(t.real().signum() == 0 ? Long.MIN_VALUE : t.real().scale(),
        t.imag().signum() == 0 ? Long.MIN_VALUE : t.imag().scale());
    return termScale < scale - work;
  }

  /**
   * The Cohen-Rodriguez Villegas-Zagier acceleration with <code>n</code> terms of
   * <code>Sum((-1)^k a(k), {k, 0, Infinity})</code>, <code>a(k) = (-1)^k t(lower + k)</code>.
   */
  private Apfloat cvz(Apfloat[] a, int n) {
    FixedPrecisionApfloatHelper h = realHelper;
    Apfloat d = h.pow(h.add(new Apfloat(3, work), h.sqrt(new Apfloat(8, work))), n);
    d = h.divide(h.add(d, h.divide(Apfloat.ONE, d)), new Apfloat(2, work));
    Apfloat b = new Apfloat(-1, work);
    Apfloat c = h.negate(d);
    Apfloat s = Apfloat.ZERO;
    for (int k = 0; k < n; k++) {
      c = h.subtract(b, c);
      s = h.add(s, h.multiply(c, a[k]));
      // b = (k + n) (k - n) b / ((k + 1/2) (k + 1))
      b = h.divide(h.multiply(b, new Apfloat((long) (k + n) * (long) (k - n), work)),
          h.multiply(new Apfloat(2 * k + 1, work), new Apfloat(k + 1, work)));
      b = h.multiply(b, new Apfloat(2, work));
    }
    return h.divide(s, d);
  }

  private Apcomplex alternating(long lower) {
    int n1 = (int) Math.ceil(1.31 * work) + 4;
    int n2 = n1 + 12;
    Apfloat[] a = new Apfloat[n2];
    for (int k = 0; k < n2; k++) {
      if ((k & 63) == 0) {
        engine.checkTimeLimit();
      }
      Apcomplex t = term(lower + k);
      if (t == null || t.imag().signum() != 0) {
        return null;
      }
      a[k] = (k & 1) == 0 ? t.real() : realHelper.negate(t.real());
    }
    Apfloat s1 = cvz(a, n1);
    Apfloat s2 = cvz(a, n2);
    if (!agree(s1, s2)) {
      return null;
    }
    return s2;
  }

  /** Test if two values agree to the digits of the result and two more. */
  private boolean agree(Apfloat s1, Apfloat s2) {
    Apfloat difference = ApfloatMath.abs(realHelper.subtract(s1, s2));
    if (difference.signum() == 0) {
      return true;
    }
    Apfloat size = ApfloatMath.abs(s2);
    if (size.signum() == 0) {
      return false;
    }
    return difference.scale() < size.scale() - digits - 2;
  }

  /**
   * The Euler-Maclaurin formula
   * <code>Sum(f(k), {k, a, N-1}) + Integrate(f(x), {x, N, Infinity}) + f(N)/2 - Sum(B(2j)/(2j)! f^(2j-1)(N), {j, 1, m})</code>,
   * with <code>N</code> large enough that the corrections fall below the digits of the result.
   */
  private Apcomplex eulerMaclaurin(long lower) {
    if (!function.isFree(S.NSum, true)
        || !(decaysFasterThanHarmonic(lower) || isSmoothAndFlat(lower))) {
      // an inner numerical sum has no symbolic derivative
      return null;
    }
    // the odd derivatives f', f''', ... while they stay small
    // fewer corrections for fewer digits: a derivative costs more than the terms it saves
    final int corrections = (int) Math.max(4L, Math.min(MAX_CORRECTIONS, (work + 3L) / 4L));
    IExpr[] derivatives = new IExpr[corrections];
    int m = 0;
    IExpr derivative = engine.evaluate(F.D(function, variable));
    while (m < corrections) {
      if (!derivative.isFree(x -> x.isAST(S.Derivative) || x.isAST(S.D), true)
          || derivative.leafCount() > MAX_DERIVATIVE_LEAVES) {
        break;
      }
      derivatives[m++] = derivative;
      if (m < corrections) {
        engine.checkTimeLimit();
        derivative = engine.evaluate(F.D(derivative, F.list(variable, F.C2)));
      }
    }
    if (m < 2) {
      return null;
    }
    // the j-th correction of a power k^-s at N is about 2 ((2j)/(2 Pi e N))^(2j); it has to fall
    // below the digits of the result, which the last correction is tested against
    double start =
        2.0 * m * Math.pow(10.0, (digits + 3.0) / (2.0 * m)) / (2.0 * Math.PI * Math.E);
    final long first = Math.max(lower + PROBE, (long) Math.ceil(start));
    final long peak = peakIndex(lower);
    if (peak > lower) {
      // the corrections depend on the distance to the peak
      final long behind = peak + Math.max(PROBE, (long) Math.ceil(start));
      if (regular == 0L || behind < regular) {
        Apcomplex sum = eulerMaclaurin(lower, Math.max(first, behind), derivatives, m);
        if (sum != null || regular == 0L) {
          return sum;
        }
      }
    }
    return eulerMaclaurin(lower, Math.max(first, regular), derivatives, m);
  }

  /**
   * The Euler-Maclaurin formula with the first <code>m</code> of the odd <code>derivatives</code>
   * of the summand for the terms from the index <code>tail</code> on.
   */
  private Apcomplex eulerMaclaurin(long lower, long tail, IExpr[] derivatives, int m) {
    if (tail - lower > MAX_TERMS) {
      return null;
    }
    // the integral first: without it the many terms before the tail are summed for nothing
    IExpr integral = tailIntegral(tail);
    if (!integral.isNumber()) {
      return null;
    }
    Apcomplex sum = Apcomplex.ZERO;
    for (long n = lower; n < tail; n++) {
      if ((n & 63L) == 0L) {
        engine.checkTimeLimit();
      }
      Apcomplex t = term(n);
      if (t == null) {
        return null;
      }
      sum = helper.add(sum, t);
    }
    sum = helper.add(sum, helper.valueOf(((INumber) integral).apcomplexValue()));
    Apcomplex atTail = term(tail);
    if (atTail == null) {
      return null;
    }
    sum = helper.add(sum, helper.divide(atTail, new Apfloat(2, work)));
    Apcomplex last = Apcomplex.ZERO;
    for (int j = 1; j <= m; j++) {
      // B(2j)/(2j)!
      IExpr coefficient = engine.evalN(F.Divide(F.BernoulliB(F.ZZ(2 * j)), F.Factorial(F.ZZ(2 * j))), work);
      IExpr value = engine.evalN(F.subst(derivatives[j - 1], x -> x.equals(variable) ? F.ZZ(tail) : F.NIL),
          work);
      if (!coefficient.isNumber() || !value.isNumber()) {
        return null;
      }
      last = helper.multiply(helper.valueOf(((INumber) coefficient).apcomplexValue()),
          helper.valueOf(((INumber) value).apcomplexValue()));
      sum = helper.subtract(sum, last);
    }
    // the last correction bounds the error of the formula
    if (!negligibleCorrection(last, sum)) {
      return null;
    }
    return sum;
  }

  /**
   * <code>Integrate(f(x), {x, tail, Infinity})</code>. A tail which decreases slowly, like
   * <code>1/(x Log(x)^2)</code>, is the limit of an antiderivative at infinity, if it has one which
   * agrees with the numerical integral from <code>tail</code> to <code>2 tail</code>; else, and for
   * a fast decrease, it is the numerical integral. A short rational function has an antiderivative
   * which is found much faster than the numerical integral.
   */
  private IExpr tailIntegral(long tail) {
    if (decay < SLOW_DECAY) {
      IExpr symbolic = symbolicTailIntegral(tail);
      if (symbolic.isPresent()) {
        return symbolic;
      }
      // x == E^t turns a slow algebraic or logarithmic decay, 1/(x Log(x)^2), into a fast one in
      // t, 1/t^2, which the numerical integration to infinity resolves
      ISymbol t = F.Dummy("t");
      IExpr substituted = F.Times(F.subst(function, x -> x.equals(variable) ? F.Exp(t) : F.NIL),
          F.Exp(t));
      IExpr logarithmic = workingPrecisionIntegral(substituted, t, F.Log(F.ZZ(tail)));
      if (logarithmic.isPresent()) {
        return logarithmic;
      }
      return F.NIL;
    }
    final boolean rational =
        function.leafCount() <= MAX_RATIONAL_LEAVES && isRationalFunction(function);
    if (rational) {
      IExpr symbolic = symbolicTailIntegral(tail);
      if (symbolic.isPresent()) {
        return symbolic;
      }
    }
    IExpr numeric;
    if (tail >= LARGE_TAIL) {
      // x == tail*u: the numerical integration to infinity begins with steps of the size 1
      ISymbol u = F.Dummy("u");
      IExpr scaled = F.Times(F.ZZ(tail),
          F.subst(function, x -> x.equals(variable) ? F.Times(F.ZZ(tail), u) : F.NIL));
      numeric = workingPrecisionIntegral(scaled, u, F.C1);
    } else {
      numeric = workingPrecisionIntegral(function, variable, F.ZZ(tail));
    }
    return numeric.isPresent() || rational ? numeric : symbolicTailIntegral(tail);
  }

  /**
   * <code>NIntegrate(integrand, {x, from, Infinity})</code> with the working precision.
   *
   * @return {@link F#NIL} if the integral has no value with the digits of the sum
   */
  private IExpr workingPrecisionIntegral(IExpr integrand, ISymbol x, IExpr from) {
    IExpr numeric = engine.evalQuiet(F.NIntegrate(integrand, F.list(x, from, F.CInfinity),
        F.Rule(S.WorkingPrecision, F.ZZ(work))));
    if (!numeric.isInexactNumber()) {
      return F.NIL;
    }
    // a numerical integral without the working precision is no tail of the digits of the sum; a
    // machine number is enough for a sum with the digits of a machine number
    if (((INumber) numeric).apcomplexValue().precision() >= digits + 2L
        || (digits <= ParserConfig.MACHINE_PRECISION && numeric.isNumber()
            && !((INumber) numeric).isNaN())) {
      return numeric;
    }
    return F.NIL;
  }

  /**
   * The tail integral as the limit of an antiderivative at infinity, if the antiderivative agrees
   * with the numerical integral from <code>tail</code> to <code>2 tail</code>.
   *
   * @return {@link F#NIL} if there is no such antiderivative
   */
  private IExpr symbolicTailIntegral(long tail) {
    final IInteger twice = F.ZZ(tail).shiftLeft(1);
    IExpr antiderivative = engine.evalQuiet(
        F.TimeConstrained(F.Integrate(function, variable), F.ZZ(SYMBOLIC_SECONDS)));
    if (antiderivative.isFree(x -> x.isAST(S.Integrate) || x == S.$Aborted, true)) {
      IExpr limit = engine.evalQuiet(F.TimeConstrained(
          F.Limit(antiderivative, F.Rule(variable, F.CInfinity)), F.ZZ(SYMBOLIC_SECONDS)));
      if (limit.isNumericFunction(true)) {
        IExpr atTail = F.subst(antiderivative, x -> x.equals(variable) ? F.ZZ(tail) : F.NIL);
        IExpr atDouble =
            F.subst(antiderivative, x -> x.equals(variable) ? twice : F.NIL);
        IExpr check = engine.evalQuiet(F.NIntegrate(function,
            F.list(variable, F.ZZ(tail), twice)));
        IExpr difference = engine.evalN(F.Subtract(atDouble, atTail));
        if (check.isNumber() && difference.isNumber()) {
          double c = ((INumber) check).evalf();
          double d = ((INumber) difference).evalf();
          if (Math.abs(c - d) <= 1e-8 * Math.max(Math.abs(c), Double.MIN_NORMAL)) {
            // the limit and the value at the tail may cancel digits: Pi/2-ArcTan(tail)
            IExpr value = engine.evalN(F.Subtract(limit, atTail), work + TAIL_GUARD);
            if (value.isNumber()) {
              return value;
            }
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * The value of the Euler-Maclaurin formula, or, if it has none because the terms have no
   * symbolic derivative (a function defined for numbers only), the Levin u-transform of the
   * partial sums.
   */
  private Apcomplex withLevinFallback(Apcomplex eulerMaclaurin, long lower) {
    if (eulerMaclaurin != null || !decaysFasterThanHarmonic(lower)) {
      return eulerMaclaurin;
    }
    return levin(lower);
  }

  /**
   * The Levin u-transform of the partial sums of the first terms: it accelerates the slow
   * convergence of a series of terms like <code>k^-s</code>, with half-integer powers in the
   * tail too, but it loses digits to cancellation. Two transforms of a different order have to
   * agree to the digits of the result, to 14 for a machine result.
   */
  private Apcomplex levin(long lower) {
    // a machine result shows all its digits: the transforms have to agree to nearly all of them
    final long need = digits <= 16L ? 14L : digits;
    final int order = (int) Math.min(80L, need + 14L);
    final long precision = 2L * work + order;
    final FixedPrecisionApcomplexHelper h = new FixedPrecisionApcomplexHelper(precision);
    Apcomplex[] terms = new Apcomplex[order + 1];
    for (int k = 0; k <= order; k++) {
      engine.checkTimeLimit();
      terms[k] = term(lower + k);
      if (terms[k] == null || (terms[k].real().signum() == 0 && terms[k].imag().signum() == 0)) {
        return null;
      }
    }
    Apcomplex first = ApfloatSeriesAcceleration.levinU(terms, order, 1.0, h, precision);
    Apcomplex second = ApfloatSeriesAcceleration.levinU(terms, order - 4, 1.0, h, precision);
    if (first == null || second == null) {
      return null;
    }
    Apfloat difference = ApcomplexMath.abs(h.subtract(first, second));
    Apfloat size = ApcomplexMath.abs(first);
    if (size.signum() == 0
        || (difference.signum() != 0 && difference.scale() >= size.scale() - need)) {
      return null;
    }
    return helper.valueOf(first);
  }

  /**
   * Test if the terms decrease like a power <code>k^-s</code> with <code>s</code> clearly above
   * <code>1</code>: from the ratios of the terms at <code>N, 2 N, 4 N, 8 N</code>. A series like
   * <code>1/k</code> diverges, and one like <code>1/(k Log(k)^2)</code> converges too slowly for
   * the tail integral. Where the exponent <code>s</code> drops, the terms come down from a peak: the
   * test is repeated from <code>2 N</code> on, and the tail begins behind the peak. An exponent next
   * to <code>1</code> is measured with far terms.
   */
  private boolean decaysFasterThanHarmonic(long lower) {
    // the whole index is doubled: from a large lower limit on too, the terms shrink by 2^-s
    final long first = Math.max(lower, 1L) + 16L * PROBE;
    final int last = function.isFree(S.NSum, true) ? MAX_DOUBLINGS : 3;
    double[] exponents = new double[last];
    double sizeA = size(F.ZZ(first));
    for (int i = 0; i < last; i++) {
      double sizeB = size(F.ZZ(first).shiftLeft(i + 1));
      if (Double.isNaN(sizeA) || Double.isNaN(sizeB)) {
        return false;
      }
      if (sizeB == 0.0) {
        return isRegularFrom(first, i < 3 ? 0 : i);
      }
      if (!(sizeA > 0.0)) {
        return false;
      }
      exponents[i] = Math.log(sizeA / sizeB) / Math.log(2.0);
      sizeA = sizeB;
      if (i >= 2 && exponents[i - 2] > 1.05 && exponents[i - 1] > exponents[i - 2] - MAX_DROP
          && exponents[i] > exponents[i - 1] - MAX_DROP) {
        decay = exponents[i - 2];
        return isRegularFrom(first, i - 2);
      }
      if (i >= 2 && Math.abs(exponents[i]) < 1.05 && Math.abs(exponents[i - 1]) < 1.05
          && Math.abs(exponents[i] - exponents[i - 1]) < 0.02
          && Math.abs(exponents[i - 1] - exponents[i - 2]) < 0.02) {
        // a steady slow decrease
        decay = exponents[i];
        return exponents[i] > 1.0 - 0.02 && isFarPower(lower)
            && isRegularFrom(first, isIncreasing(exponents, i) ? 0 : i - 2);
      }
    }
    return false;
  }

  /**
   * Let the tail begin at <code>first*2^doublings</code>, or at the first terms without a doubling.
   *
   * @return <code>false</code> if this index is too large for a tail
   */
  private boolean isRegularFrom(long first, int doublings) {
    if (doublings > 0 && first > MAX_LOWER >> doublings) {
      return false;
    }
    regular = doublings == 0 ? 0L : first << doublings;
    return true;
  }

  /**
   * Whether the exponents up to the index <code>last</code> show no peak: the terms decrease from
   * the first ones on, like those of <code>1/(k^s+1000)</code>, and at no index more slowly than
   * before.
   */
  private static boolean isIncreasing(double[] exponents, int last) {
    for (int i = 0; i <= last; i++) {
      if (!(exponents[i] >= (i == 0 ? 0.0 : exponents[i - 1] - 0.02))) {
        return false;
      }
    }
    return true;
  }

  /** Whether the far terms decrease like a power <code>k^-s</code> with <code>s &gt; 1</code>. */
  private boolean isFarPower(long lower) {
    if (!function.isFree(S.NSum, true)) {
      return false;
    }
    final IExpr exact = AbstractFractionSym.rationalize(function, false).orElse(function);
    return TimeLimits.callOrNil(engine,
        () -> farExcess(exact, lower) > MIN_EXCESS ? S.True : S.False,
        MachineProfile.millis(FAR_MILLIS)).isTrue();
  }

  /**
   * Test if the terms are {@link Tail#FLAT}. The tail is an integral then which begins at the first
   * terms, so that the summand must have no steps.
   */
  private boolean isSmoothAndFlat(long lower) {
    if (function.isFree(x -> x.isAST(S.Piecewise) || x.isAST(S.Boole) || x.isAST(S.UnitStep)
        || x.isAST(S.HeavisideTheta) || x.isAST(S.Sign) || x.isAST(S.Floor) || x.isAST(S.Ceiling)
        || x.isAST(S.Round) || x.isAST(S.Mod) || x.isAST(S.Clip) || x.isAST(S.UnitBox), true)
        && tail(lower) == Tail.FLAT) {
      // the terms begin with a slow decrease
      decay = 0.0;
      regular = 0L;
      return true;
    }
    return false;
  }

  /** The most doublings of the index in {@link #decaysFasterThanHarmonic(long)}. */
  private static final int MAX_DOUBLINGS = 13;

  /**
   * The index of the largest term if the terms rise at first and decrease behind it, like those of
   * <code>1/((k-700)^2+1)^(3/2)</code>, <code>lower</code> if they don't rise.
   */
  private long peakIndex(long lower) {
    long rising = -1L;
    double previous = size(lower);
    final long last = 32L * PROBE << MAX_DOUBLINGS - 1;
    for (long step = 1L; step <= last; step <<= 1) {
      double next = size(lower + step);
      if (Double.isNaN(next)) {
        return lower;
      }
      if (next > previous) {
        rising = step;
      }
      previous = next;
    }
    if (rising < 0L || rising >= last) {
      return lower;
    }
    // the terms rise before low and decrease from high on
    long low = lower + rising / 2L;
    long high = lower + 2L * rising;
    while (high - low > 1L) {
      long middle = (low + high) >>> 1;
      if (size(middle + 1L) > size(middle)) {
        low = middle;
      } else {
        high = middle;
      }
    }
    return high;
  }

  /** A larger drop of the exponent of the decrease is one behind a peak. */
  private static final double MAX_DROP = 0.3;

  /** The size of the term with index <code>n</code>, {@link Double#NaN} if it has no value. */
  private double size(long n) {
    return size(F.ZZ(n));
  }

  private double size(IInteger n) {
    Apcomplex t = term(n);
    return t == null ? Double.NaN : ApcomplexMath.abs(t).doubleValue();
  }

  /** Test if the last correction is below the digits of the result. */
  private boolean negligibleCorrection(Apcomplex last, Apcomplex sum) {
    if (last.real().signum() == 0 && last.imag().signum() == 0) {
      return true;
    }
    if (sum.real().signum() == 0 && sum.imag().signum() == 0) {
      return false;
    }
    long scale = Math.max(sum.real().scale(), sum.imag().scale());
    long lastScale = Math.max(last.real().signum() == 0 ? Long.MIN_VALUE : last.real().scale(),
        last.imag().signum() == 0 ? Long.MIN_VALUE : last.imag().scale());
    return lastScale < scale - digits - 1;
  }
}
