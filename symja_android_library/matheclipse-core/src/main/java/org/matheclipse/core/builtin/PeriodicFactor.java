package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * A sum <code>c1*E^(2*Pi*I*q1*n)+c2*E^(2*Pi*I*q2*n)+...</code> with numbers <code>c</code> and real
 * numbers <code>q</code>, which are different modulo <code>1</code>: a product of circular
 * functions of <code>a*n+b</code> or a factor with a period, as <code>Mod(n,3)-1</code>.
 */
final class PeriodicFactor {

  /** The largest number of different frequencies. */
  private static final int MAX_WAVES = 64;

  /** The largest period of a factor with <code>Mod</code>. */
  private static final int MAX_PERIOD = 24;

  private final EvalEngine engine;
  private final List<IExpr> turns = new ArrayList<IExpr>();
  private final List<IExpr> coefficients = new ArrayList<IExpr>();

  private PeriodicFactor(EvalEngine engine) {
    this.engine = engine;
  }

  /**
   * The factor <code>f</code> as a sum of waves.
   *
   * @return <code>null</code> if <code>f</code> isn't such a sum or two of its frequencies can't be
   *         distinguished
   */
  static PeriodicFactor of(IExpr f, ISymbol n, EvalEngine engine) {
    if (f.isFree(n)) {
      return f.isNumericFunction(true) ? wave(F.C0, f, engine) : null;
    }
    if (f.isPlus() || f.isTimes()) {
      PeriodicFactor result = null;
      for (IExpr x : (IAST) f) {
        final PeriodicFactor next = of(x, n, engine);
        if (next == null) {
          return null;
        }
        result = result == null ? next : f.isPlus() ? result.plus(next) : result.times(next);
        if (result == null) {
          return null;
        }
      }
      return result;
    }
    if (f.isPower() && f.exponent().isFree(n)) {
      final int power = f.exponent().toIntDefault();
      final PeriodicFactor base = power >= 1 && power <= 12 ? of(f.base(), n, engine) : null;
      PeriodicFactor result = base;
      for (int i = 1; i < power && result != null; i++) {
        result = result.times(base);
      }
      return result;
    }
    if (f.isPower() && f.base().isFree(n)) {
      return ofPower(f, n, engine);
    }
    if (f.isSin() || f.isCos()) {
      final IExpr[] line = f.first().linear(n);
      if (line == null) {
        final int period = periodOfPhase(f.first(), n, engine);
        return period < 1 || period > MAX_PERIOD ? null : ofPeriod(f, period, n, engine);
      }
      if (!isRealNumber(line[0]) || !isRealNumber(line[1])) {
        return null;
      }
      final IExpr turn = F.Divide(line[1], F.C2Pi);
      final IExpr phase = F.Exp(F.Times(F.CI, line[0]));
      final IExpr c = f.isCos() ? F.C1D2 : F.Divide(F.CNI, F.C2);
      final IExpr d = f.isCos() ? F.C1D2 : F.Divide(F.CI, F.C2);
      return wave(turn, F.Times(c, phase), engine)
          .plus(wave(F.Negate(turn), F.Times(d, F.Power(phase, F.CN1)), engine));
    }
    return f.isAST(S.Mod, 3) ? ofMod(f, n, engine) : null;
  }

  private static boolean isRealNumber(IExpr x) {
    return x.isNumericFunction(true) && x.isRealResult();
  }

  /** <code>b^(k*n+c)</code> for a number <code>b^k</code> with the absolute value 1. */
  private static PeriodicFactor ofPower(IExpr f, ISymbol n, EvalEngine engine) {
    final IExpr[] line = f.exponent().linear(n);
    if (line == null || !f.base().isNumericFunction(true) || f.base().isZero()
        || !line[0].isNumericFunction(true) || !line[1].isNumericFunction(true)) {
      return null;
    }
    final IExpr ratio = engine.evaluate(F.Power(f.base(), line[1]));
    if (!engine.evalQuiet(F.PossibleZeroQ(F.Subtract(F.Abs(ratio), F.C1))).isTrue()) {
      return null;
    }
    return wave(turn(ratio, engine), F.Power(f.base(), line[0]), engine);
  }

  /** The number <code>q</code> with <code>ratio == E^(2*Pi*I*q)</code>. */
  private static IExpr turn(IExpr ratio, EvalEngine engine) {
    return engine.evaluate(F.Divide(F.Arg(ratio), F.C2Pi));
  }

  /** <code>Mod(a*n+b, m)</code> for integers. */
  private static PeriodicFactor ofMod(IExpr f, ISymbol n, EvalEngine engine) {
    final IExpr[] line = f.first().linear(n);
    final int period = f.second().toIntDefault();
    if (line == null || !line[0].isInteger() || !line[1].isInteger() || period < 2
        || period > MAX_PERIOD) {
      return null;
    }
    return ofPeriod(f, period, n, engine);
  }

  /**
   * Is <code>phase</code> a polynomial in <code>n</code> whose coefficients are rational multiples
   * of <code>Pi</code>, apart from the constant one, so that <code>Sin(phase)</code> is periodic?
   */
  static boolean isPeriodicPhase(IExpr phase, ISymbol n, EvalEngine engine) {
    return periodOfPhase(phase, n, engine) != 0;
  }

  /**
   * A period of <code>Sin(phase)</code> for a polynomial <code>phase</code> whose coefficients are
   * rational multiples of <code>Pi</code>: twice their common denominator.
   *
   * @return <code>0</code> for another phase, or <code>-1</code> if the period is too long
   */
  private static int periodOfPhase(IExpr phase, ISymbol n, EvalEngine engine) {
    if (!phase.isPolynomial(F.list(n))) {
      return 0;
    }
    final IExpr coefficients = engine.evalQuiet(F.CoefficientList(phase, n));
    if (!coefficients.isList() || coefficients.argSize() < 2
        || !isRealNumber(coefficients.first())) {
      return 0;
    }
    IInteger denominator = F.C1;
    for (int i = 2; i <= coefficients.argSize(); i++) {
      final IExpr multiple = engine.evaluate(F.Divide(((IAST) coefficients).get(i), S.Pi));
      if (!multiple.isRational()) {
        return 0;
      }
      denominator = denominator.lcm(((IRational) multiple).denominator());
    }
    final int period = denominator.multiply(F.C2).toIntDefault();
    return period < 1 ? -1 : period;
  }

  /** A factor which has the given period. */
  private static PeriodicFactor ofPeriod(IExpr f, int period, ISymbol n, EvalEngine engine) {
    PeriodicFactor result = new PeriodicFactor(engine);
    for (int k = 0; k < period; k++) {
      final IASTAppendable mean = F.PlusAlloc(period);
      for (int j = 0; j < period; j++) {
        mean.append(F.Times(F.subst(f, n, F.ZZ(j)), F.QQ(1, period),
            F.Exp(F.Times(F.CN2, F.QQ((long) j * k, period), F.Pi, F.CI))));
      }
      if (!result.add(F.QQ(k, period), mean)) {
        return null;
      }
    }
    return result;
  }

  private static PeriodicFactor wave(IExpr turn, IExpr coefficient, EvalEngine engine) {
    final PeriodicFactor result = new PeriodicFactor(engine);
    result.add(turn, coefficient);
    return result;
  }

  /**
   * Whether <code>x</code> is an integer: 1, 0 if it is not, or -1 if that can't be decided.
   */
  private static int isInteger(IExpr x, EvalEngine engine) {
    if (x.isRational()) {
      return x.isInteger() ? 1 : 0;
    }
    final IExpr simplified = engine.evalQuiet(F.Simplify(x));
    if (simplified.isRational()) {
      return simplified.isInteger() ? 1 : 0;
    }
    final double value = simplified.evalfNaN();
    return Double.isNaN(value) || Math.abs(value - Math.rint(value)) < 1.0e-9 ? -1 : 0;
  }

  /** @return <code>false</code> if two frequencies can't be distinguished */
  private boolean add(IExpr turn, IExpr coefficient) {
    IExpr q = engine.evaluate(turn);
    if (q.isRational()) {
      q = q.subtract(((IRational) q).floor());
    }
    for (int i = 0; i < turns.size(); i++) {
      final int same = isInteger(engine.evaluate(F.Subtract(turns.get(i), q)), engine);
      if (same < 0) {
        return false;
      }
      if (same > 0) {
        coefficients.set(i, engine.evaluate(F.Plus(coefficients.get(i), coefficient)));
        return true;
      }
    }
    turns.add(q);
    coefficients.add(engine.evaluate(coefficient));
    return turns.size() <= MAX_WAVES;
  }

  private PeriodicFactor plus(PeriodicFactor other) {
    final PeriodicFactor result = new PeriodicFactor(engine);
    result.turns.addAll(turns);
    result.coefficients.addAll(coefficients);
    for (int i = 0; i < other.turns.size(); i++) {
      if (!result.add(other.turns.get(i), other.coefficients.get(i))) {
        return null;
      }
    }
    return result;
  }

  /** The product with another factor, or <code>null</code>. */
  PeriodicFactor times(PeriodicFactor other) {
    final PeriodicFactor result = new PeriodicFactor(engine);
    for (int i = 0; i < turns.size(); i++) {
      for (int j = 0; j < other.turns.size(); j++) {
        if (!result.add(F.Plus(turns.get(i), other.turns.get(j)),
            F.Times(coefficients.get(i), other.coefficients.get(j)))) {
          return null;
        }
      }
    }
    return result;
  }

  /**
   * The product with <code>ratio^n</code> for a number with the absolute value 1.
   */
  PeriodicFactor times(IExpr ratio) {
    return times(wave(turn(ratio, engine), F.C1, engine));
  }

  /** Whether <code>c</code> is 0: 1, 0 if it is not, or -1 if that can't be decided. */
  private int isZero(IExpr c) {
    if (c.isZero()) {
      return 1;
    }
    final double size = engine.evaluate(F.Abs(c)).evalfNaN();
    if (size > 1.0e-10) {
      return 0;
    }
    return engine.evalQuiet(F.PossibleZeroQ(c)).isTrue() ? 1 : -1;
  }

  /** The factor is 0 for every <code>n</code>. */
  static final int VANISHES = 0;
  /** The sums of the factor over <code>n</code> are bounded. */
  static final int BOUNDED_SUMS = 1;
  /** The mean value of the factor isn't 0. */
  static final int HAS_MEAN = 2;
  static final int UNDECIDED = -1;

  /** One of {@link #VANISHES}, {@link #BOUNDED_SUMS}, {@link #HAS_MEAN}, {@link #UNDECIDED}. */
  int kind() {
    int kind = VANISHES;
    for (int i = 0; i < turns.size(); i++) {
      final int zero = isZero(coefficients.get(i));
      final int constant = isInteger(turns.get(i), engine);
      if (zero < 0 || constant < 0 && zero == 0) {
        return UNDECIDED;
      }
      if (zero == 0) {
        kind = Math.max(kind, constant > 0 ? HAS_MEAN : BOUNDED_SUMS);
      }
    }
    return kind;
  }
}
