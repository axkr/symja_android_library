package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * Bessel's integrals over an angle: a circular, hyperbolic or exponential function of
 * <code>k*Cos(w*x+d)</code> or <code>k*Sin(w*x+d)</code>, times a trigonometric polynomial in
 * <code>w*x+d</code>, over a range of whole quarter periods.
 *
 * <p>
 * With the angle <code>t</code> in which the inner function is <code>Cos(t)</code>, the integrand is
 * a sum of modes <code>c*g(k*Cos(t))*h(n*t)</code>, where <code>g</code> is one of
 * <code>Cos, Sin, Cosh, Sinh</code>, <code>h</code> is <code>Cos</code> or <code>Sin</code> and
 * <code>n</code> is an integer. A mode is even or odd under <code>t -> -t</code> and under
 * <code>t -> Pi-t</code>, so its integral over a quarter period is the one over
 * <code>{t,0,Pi/2}</code> or its negative, and an integral over quarter periods is an integer times
 *
 * <pre>
 * Cos(k*Cos(t))*Cos(n*t)   Pi/2*(-1)^(n/2)*BesselJ(n,k)        n even
 * Sin(k*Cos(t))*Cos(n*t)   Pi/2*(-1)^((n-1)/2)*BesselJ(n,k)    n odd
 * Sin(k*Cos(t))            Pi/2*StruveH(0,k)
 * Cos(k*Cos(t))*Cos(t)     1-Pi/2*StruveH(1,k)
 * </pre>
 *
 * and the same with <code>BesselI</code> and <code>StruveL</code> for the hyperbolic functions. The
 * other values with a Struve function follow by a recurrence in <code>n</code>. All integrals are
 * entire functions of <code>k</code>, so the values hold for every complex <code>k</code> without a
 * condition; at <code>k==0</code> a value with a power of <code>1/k</code> is meant as the limit.
 */
public final class BesselAngleIntegration {

  /** The largest <code>n</code> of a mode. */
  private static final int MAX_HARMONIC = 1000;

  /** The largest <code>n</code> of a mode whose value contains Struve functions. */
  private static final int MAX_STRUVE_HARMONIC = 12;

  private BesselAngleIntegration() {}

  /** A function of <code>k*Cos(t)</code>; {@link #ONE} is the constant <code>1</code>. */
  private enum Kernel {
    ONE, COS, SIN, COSH, SINH;

    boolean isOdd() {
      return this == SIN || this == SINH;
    }

    boolean isHyperbolic() {
      return this == COSH || this == SINH;
    }
  }

  /** <code>coefficient*kernel(k*Cos(t))*Cos(n*t)</code>, or with <code>Sin(n*t)</code>. */
  private record Mode(IExpr coefficient, Kernel kernel, boolean sine, int n) {

    /** The sign under <code>t -> -t</code>. */
    int reflected() {
      return sine ? -1 : 1;
    }

    /** The sign under <code>t -> Pi-t</code>. */
    int mirrored() {
      final int harmonic = (n % 2 == 0) == sine ? -1 : 1;
      return kernel.isOdd() ? -harmonic : harmonic;
    }
  }

  /** The modes of all terms with the same <code>k*Cos(w*x+phase)</code>. */
  private record Group(Argument wave, IExpr k, List<Mode> modes) {

    void add(Mode mode, EvalEngine engine) {
      for (int i = 0; i < modes.size(); i++) {
        final Mode m = modes.get(i);
        if (m.kernel == mode.kernel && m.sine == mode.sine && m.n == mode.n) {
          modes.set(i, new Mode(engine.evaluate(F.Plus(m.coefficient, mode.coefficient)), m.kernel,
              m.sine, m.n));
          return;
        }
      }
      modes.add(new Mode(engine.evaluate(mode.coefficient), mode.kernel, mode.sine, mode.n));
    }
  }

  /**
   * <code>k*Cos(w*x+phase)+slope*x+offset</code>. If <code>anyPhase</code> is set, the phase isn't
   * known, and the value holds for whole periods only.
   */
  private record Argument(IExpr k, IExpr w, IExpr phase, boolean anyPhase, IExpr slope,
      IExpr offset) {

    boolean hasWave() {
      return w != null;
    }
  }

  /**
   * The integral of <code>f</code> over <code>{x,a,b}</code>.
   *
   * @return {@link F#NIL} if the integrand or the range is of another kind
   */
  public static @AllowNIL IExpr integrate(IExpr f, IExpr x, IExpr a, IExpr b, EvalEngine engine) {
    if (!x.isVariable() || a.isDirectedInfinity() || b.isDirectedInfinity()
        || !a.isFree(x, true) || !b.isFree(x, true)) {
      return F.NIL;
    }
    if (f.isFree(y -> isOuter(y, x), false)) {
      return integrateChord(f, x, a, b, engine);
    }
    final IExpr reduced = engine.evalQuiet(F.Expand(F.TrigReduce(f)));
    final IAST terms = reduced.isPlus() ? (IAST) reduced : F.Plus(reduced);
    final List<Group> groups = new ArrayList<>();
    final IASTAppendable rest = F.PlusAlloc(terms.argSize());
    for (int i = 1; i < terms.size(); i++) {
      final IExpr term = terms.get(i);
      if (term.isFree(y -> isOuter(y, x), false)) {
        rest.append(term);
      } else if (!addTerm(groups, term, x, engine)) {
        return F.NIL;
      }
    }
    final IASTAppendable sum = F.PlusAlloc(groups.size() + 1);
    for (Group group : groups) {
      final IExpr value = integrateModes(group, a, b, engine);
      if (value.isNIL()) {
        return F.NIL;
      }
      sum.append(value);
    }
    if (rest.argSize() > 0) {
      final IExpr value =
          engine.evalQuiet(F.Integrate(rest.oneIdentity0(), F.List(x, a, b)));
      if (!value.isFreeAST(S.Integrate) || !value.isSpecialsFree()) {
        return F.NIL;
      }
      sum.append(value);
    }
    return engine.evaluate(sum.oneIdentity0());
  }

  /** The largest exponent of a radicand in {@link #integrateChord}. */
  private static final int MAX_CHORD_POWER = 20;

  /**
   * A circular, hyperbolic or exponential function of a linear argument, times a polynomial, times
   * half-integer powers of polynomials with the product <code>-h*((x-c)^2-r^2)</code>, like
   * <code>E^x/Sqrt(1-x^2)</code> or <code>Cos(x)*Sqrt(x)/Sqrt(2-x)</code>, over a range between two
   * of the points <code>c-r, c, c+r</code>. With <code>x == c+r*Cos(t)</code> it is an integral over
   * the angle <code>t</code>.
   */
  private static @AllowNIL IExpr integrateChord(IExpr f, IExpr x, IExpr a, IExpr b,
      EvalEngine engine) {
    if (!f.isTimes() || f.isFree(y -> isKernel(y, x), false)) {
      return F.NIL;
    }
    final IASTAppendable rest = F.TimesAlloc(f.argSize() + 1);
    final List<IExpr> radicands = new ArrayList<>(2);
    for (IExpr factor : splitQuotients((IAST) f, x)) {
      if (factor.isPower() && factor.exponent().isFraction() && !factor.base().isFree(x, true)) {
        // the power with the exponent -1/2 is the one of the substitution
        final IRational exponent = ((IRational) factor.exponent()).add(F.C1D2);
        final int n = exponent.toIntDefault();
        if (F.isNotPresent(n) || n < 0 || n > MAX_CHORD_POWER
            || !factor.base().isPolynomialOfMaxDegree(x, 2)) {
          return F.NIL;
        }
        radicands.add(factor.base());
        rest.append(F.Power(factor.base(), exponent));
      } else if (factor.isFree(y -> y.isPower() && !y.isFree(x, true)
          && !(y.isExp() || y.exponent().isInteger() && y.exponent().isPositive()), false)) {
        rest.append(factor);
      } else {
        return F.NIL;
      }
    }
    if (radicands.isEmpty() || radicands.size() > 2) {
      return F.NIL;
    }
    final IExpr product =
        engine.evaluate(F.Expand(radicands.size() == 1 ? radicands.get(0)
            : F.Times(radicands.get(0), radicands.get(1))));
    final IExpr q = product.isPolynomialOfMaxDegree(x, 2)
        ? engine.evaluate(F.CoefficientList(product, x))
        : F.NIL;
    if (q.isNIL() || !q.isList3()) {
      return F.NIL;
    }
    final IAST coefficients = (IAST) q;
    final IExpr h = engine.evaluate(F.Negate(coefficients.arg3()));
    if (!isPositive(h, engine)) {
      return F.NIL;
    }
    final IExpr center = engine.evaluate(F.Divide(coefficients.arg2(), F.Times(F.C2, h)));
    final IExpr r = engine.evalQuiet(
        F.Refine(F.Sqrt(F.Together(F.Plus(F.Sqr(center), F.Divide(coefficients.arg1(), h))))));
    if (!isPositive(r, engine)) {
      return F.NIL;
    }
    final IExpr from = angle(b, center, r, engine);
    final IExpr to = angle(a, center, r, engine);
    if (from.isNIL() || to.isNIL() || !engine.evalTrue(F.Less(from, to))) {
      return F.NIL;
    }
    final IExpr middle = F.Times(F.C1D2, F.Plus(a, b));
    for (IExpr radicand : radicands) {
      if (!isPositive(engine.evaluate(F.subst(radicand, x, middle)), engine)) {
        return F.NIL;
      }
    }
    rest.append(F.Power(h, F.CN1D2));
    final IExpr t = F.Dummy("t");
    return integrate(
        engine.evaluate(F.subst(rest, x, F.Plus(center, F.Times(r, F.Cos(t))))), t, from, to,
        engine);
  }

  /**
   * <code>(p/q)^r</code> as the factors <code>p^r</code> and <code>q^(-r)</code>, the same number for
   * <code>p &gt; 0</code> and <code>q &gt; 0</code>.
   */
  private static IAST splitQuotients(IAST product, IExpr x) {
    final IASTAppendable factors = F.TimesAlloc(product.argSize() + 1);
    for (IExpr factor : product) {
      final int position = factor.isPower() && factor.exponent().isFraction()
          && factor.base().isTimes()
              ? ((IAST) factor.base())
                  .indexOf(y -> y.isPower() && y.exponent().isMinusOne() && !y.isFree(x, true))
              : -1;
      if (position > 0) {
        final IAST quotient = (IAST) factor.base();
        final IExpr exponent = factor.exponent();
        factors.append(F.Power(quotient.removeAtCopy(position).oneIdentity1(), exponent));
        factors.append(F.Power(quotient.get(position).base(), exponent.negate()));
      } else {
        factors.append(factor);
      }
    }
    return factors;
  }

  /** The <code>t</code> in <code>{0,Pi/2,Pi}</code> with <code>x == center+r*Cos(t)</code>. */
  private static @AllowNIL IExpr angle(IExpr x, IExpr center, IExpr r, EvalEngine engine) {
    final IExpr cos = engine.evalQuiet(F.Together(F.Divide(F.Subtract(x, center), r)));
    return cos.isOne() ? F.C0 : cos.isZero() ? F.CPiHalf : cos.isMinusOne() ? S.Pi : F.NIL;
  }

  private static boolean isPositive(IExpr e, EvalEngine engine) {
    return e.isPositiveResult() || !e.isNumber() && engine.evalTrue(F.Greater(e, F.C0));
  }

  /** A function <code>E^y, Cos(y), Sin(y), Cosh(y), Sinh(y)</code> of a linear <code>y</code>. */
  private static boolean isKernel(IExpr y, IExpr x) {
    final IExpr argument = y.isExp() ? y.exponent() : isTrig(y) ? y.first() : F.NIL;
    return argument.isPresent() && !argument.isFree(x, true) && argument.linear(x) != null;
  }

  /** A function whose argument contains a <code>Cos</code> or <code>Sin</code> of <code>x</code>. */
  private static boolean isOuter(IExpr y, IExpr x) {
    final IExpr argument = y.isExp() ? y.exponent() : isTrig(y) ? y.first() : F.NIL;
    return argument.isPresent() && !argument.isFree(
        z -> (z.isCos() || z.isSin()) && !z.first().isFree(x, true), true);
  }

  private static boolean isTrig(IExpr y) {
    return y.isCos() || y.isSin() || y.isCosh() || y.isSinh();
  }

  /**
   * Append the modes of a term to the group of its wave.
   *
   * @return <code>false</code> if the term isn't a sum of modes
   */
  private static boolean addTerm(List<Group> groups, IExpr term, IExpr x, EvalEngine engine) {
    final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    final IASTAppendable constant = F.TimesAlloc(factors.argSize());
    final List<IExpr> functions = new ArrayList<>(2);
    final List<Argument> arguments = new ArrayList<>(2);
    Argument wave = null;
    for (int i = 1; i < factors.size(); i++) {
      final IExpr factor = factors.get(i);
      if (factor.isFree(x, true)) {
        constant.append(factor);
        continue;
      }
      if (functions.size() == 2 || !(factor.isExp() || isTrig(factor))) {
        return false;
      }
      final Argument argument =
          argument(factor.isExp() ? factor.exponent() : factor.first(), x, engine);
      if (argument == null || (argument.hasWave() && wave != null)) {
        return false;
      }
      if (argument.hasWave()) {
        wave = argument;
      }
      functions.add(factor);
      arguments.add(argument);
    }
    if (wave == null) {
      return false;
    }

    List<Mode> modes = List.of(new Mode(F.C1, Kernel.ONE, false, 0));
    IExpr k = wave.k;
    for (int i = 0; i < functions.size(); i++) {
      final IExpr function = functions.get(i);
      final Argument argument = arguments.get(i);
      boolean turning = false;
      if (argument.hasWave()) {
        final IExpr turned = engine.evaluate(F.Times(F.CNI, k));
        if (turned.isFree(IExpr::isComplex, true) && !k.isFree(IExpr::isComplex, true)) {
          // E^(I*m*Cos(t)) is Cos(m*Cos(t))+I*Sin(m*Cos(t)), Cos(I*m*Cos(t)) is Cosh(m*Cos(t))
          turning = true;
          k = turned;
        }
      }
      final List<Mode> factor = modes(function, argument, turning, wave, engine);
      if (factor == null) {
        return false;
      }
      modes = product(modes, factor);
    }
    final boolean negative = k.isNegativeSigned();
    if (negative) {
      k = engine.evaluate(F.Negate(k));
    }
    Group group = null;
    for (Group g : groups) {
      if (g.k.equals(k) && g.wave.w.equals(wave.w) && g.wave.phase.equals(wave.phase)
          && g.wave.anyPhase == wave.anyPhase) {
        group = g;
      }
    }
    if (group == null) {
      group = new Group(wave, k, new ArrayList<>());
      groups.add(group);
    }
    for (Mode mode : modes) {
      final IExpr c = F.Times(constant, mode.coefficient);
      group.add(new Mode(negative && mode.kernel.isOdd() ? F.Negate(c) : c, mode.kernel,
          mode.sine, mode.n), engine);
    }
    return true;
  }

  /** The argument as a wave plus a linear function, <code>null</code> if it isn't one. */
  private static Argument argument(IExpr expr, IExpr x, EvalEngine engine) {
    final Argument argument = waveArgument(expr, x, engine);
    if (argument != null) {
      return argument;
    }
    // Sin(x)^2 is 1/2-Cos(2*x)/2
    final IExpr reduced = engine.evalQuiet(F.Expand(F.TrigReduce(expr)));
    return reduced.equals(expr) ? null : waveArgument(reduced, x, engine);
  }

  private static Argument waveArgument(IExpr expr, IExpr x, EvalEngine engine) {
    IExpr k = F.C0;
    IExpr quadrature = F.C0;
    IExpr w = null;
    IExpr phase = F.C0;
    final IASTAppendable linear = F.PlusAlloc(4);
    final IAST terms = expr.isPlus() ? (IAST) expr : F.Plus(expr);
    for (int i = 1; i < terms.size(); i++) {
      final IExpr term = terms.get(i);
      if (term.isFree(y -> y.isCos() || y.isSin(), true)) {
        linear.append(term);
        continue;
      }
      final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      final IASTAppendable constant = F.TimesAlloc(factors.argSize());
      IExpr trig = F.NIL;
      for (int j = 1; j < factors.size(); j++) {
        final IExpr factor = factors.get(j);
        if (factor.isFree(x, true)) {
          constant.append(factor);
        } else if (trig.isNIL() && (factor.isCos() || factor.isSin())) {
          trig = factor;
        } else {
          return null;
        }
      }
      if (trig.isNIL()) {
        linear.append(term);
        continue;
      }
      final IExpr[] angle = trig.first().linear(x);
      if (angle == null || !angle[0].isFree(x, true) || !angle[1].isFree(x, true)) {
        return null;
      }
      final IExpr shift =
          trig.isSin() ? engine.evaluate(F.Subtract(angle[0], F.CPiHalf)) : angle[0];
      final IExpr amplitude = constant.oneIdentity1();
      if (w == null) {
        w = angle[1];
        phase = shift;
        k = amplitude;
        continue;
      }
      if (!w.equals(angle[1])) {
        return null;
      }
      final Integer quarters = quarters(F.Subtract(shift, phase), engine);
      if (quarters == null) {
        return null;
      }
      switch (Math.floorMod(quarters, 4)) {
        case 0 -> k = F.Plus(k, amplitude);
        case 2 -> k = F.Subtract(k, amplitude);
        case 1 -> quadrature = F.Subtract(quadrature, amplitude);
        default -> quadrature = F.Plus(quadrature, amplitude);
      }
    }
    final IExpr[] rest = engine.evaluate(linear.oneIdentity0()).linear(x);
    final IExpr offset;
    final IExpr slope;
    if (rest == null) {
      final IExpr constant = engine.evaluate(linear.oneIdentity0());
      if (!constant.isFree(x, true)) {
        return null;
      }
      offset = constant;
      slope = F.C0;
    } else {
      offset = rest[0];
      slope = rest[1];
    }
    if (!offset.isFree(x, true) || !slope.isFree(x, true)) {
      return null;
    }
    k = engine.evaluate(k);
    quadrature = engine.evaluate(quadrature);
    if (quadrature.isZero()) {
      return new Argument(k, w, phase, false, slope, offset);
    }
    // a*Cos(t)+b*Sin(t) is Sqrt(a^2+b^2)*Cos(t-t0)
    final IExpr imaginary = engine.evaluate(F.Times(F.CNI, F.List(k, quadrature)));
    final boolean turned = imaginary.isFree(IExpr::isComplex, true)
        && !k.isFree(IExpr::isComplex, true) && !quadrature.isFree(IExpr::isComplex, true);
    final IExpr a = turned ? imaginary.first() : k;
    final IExpr b = turned ? imaginary.second() : quadrature;
    final IExpr root = engine.evaluate(F.Sqrt(F.Plus(F.Sqr(a), F.Sqr(b))));
    return new Argument(turned ? engine.evaluate(F.Times(F.CI, root)) : root, w, phase, true,
        slope, offset);
  }

  /** <code>angle/(Pi/2)</code> if that is an integer, <code>null</code> otherwise. */
  private static Integer quarters(IExpr angle, EvalEngine engine) {
    final IExpr quotient =
        engine.evalQuiet(F.Together(F.Divide(F.Times(F.C2, angle), S.Pi)));
    final int n = quotient.isInteger() ? quotient.toIntDefault() : Config.INVALID_INT;
    return F.isNotPresent(n) ? null : Integer.valueOf(n);
  }

  /**
   * The modes of a function of the <code>argument</code>, <code>null</code> if it isn't a finite
   * sum of modes.
   *
   * @param turning the argument is <code>I*k*Cos(t)+...</code> instead of
   *        <code>k*Cos(t)+...</code>
   */
  private static List<Mode> modes(IExpr function, Argument argument, boolean turning,
      Argument wave, EvalEngine engine) {
    final boolean exponential = function.isExp();
    IExpr slope = argument.slope;
    if (exponential) {
      slope = F.Times(F.CNI, slope);
    }
    final IExpr quotient = engine.evalQuiet(F.Together(F.Divide(slope, wave.w)));
    final int n = quotient.isInteger() ? quotient.toIntDefault() : Config.INVALID_INT;
    if (F.isNotPresent(n) || Math.abs(n) > MAX_HARMONIC) {
      return null;
    }
    // the part n*t of the argument, and what is left of it
    final IExpr turn = F.Times(F.ZZ(n), wave.phase);
    final List<Mode> result = new ArrayList<>(4);
    if (exponential) {
      final IExpr factor =
          engine.evaluate(F.Exp(F.Subtract(argument.offset, F.Times(F.CI, turn))));
      final List<Mode> kernel = new ArrayList<>(2);
      if (argument.hasWave()) {
        kernel.add(new Mode(factor, turning ? Kernel.COS : Kernel.COSH, false, 0));
        kernel.add(new Mode(turning ? F.Times(F.CI, factor) : factor,
            turning ? Kernel.SIN : Kernel.SINH, false, 0));
      } else {
        kernel.add(new Mode(factor, Kernel.ONE, false, 0));
      }
      final List<Mode> harmonics = new ArrayList<>(2);
      addHarmonic(harmonics, F.C1, Kernel.ONE, false, n);
      addHarmonic(harmonics, F.CI, Kernel.ONE, true, n);
      return product(kernel, harmonics);
    }
    if (function.isCosh() || function.isSinh()) {
      if (n != 0 || !argument.hasWave()) {
        return null;
      }
      final IExpr cosh = engine.evaluate(F.Cosh(argument.offset));
      final IExpr sinh = engine.evaluate(F.Sinh(argument.offset));
      final IExpr odd = function.isCosh() ? sinh : cosh;
      addHarmonic(result, function.isCosh() ? cosh : sinh, turning ? Kernel.COS : Kernel.COSH,
          false, 0);
      addHarmonic(result, turning ? F.Times(F.CI, odd) : odd,
          turning ? Kernel.SIN : Kernel.SINH, false, 0);
      return result;
    }
    final IExpr shift = engine.evaluate(F.Subtract(argument.offset, turn));
    final IExpr cos = engine.evaluate(F.Cos(shift));
    final IExpr sin = engine.evaluate(F.Sin(shift));
    final Kernel even =
        !argument.hasWave() ? Kernel.ONE : turning ? Kernel.COSH : Kernel.COS;
    final Kernel odd = turning ? Kernel.SINH : Kernel.SIN;
    final IExpr factor = turning ? F.CI : F.C1;
    // Cos(u+v) == Cos(u)*Cos(v)-Sin(u)*Sin(v) with u == k*Cos(t) and v == n*t+shift
    if (function.isCos()) {
      addHarmonic(result, cos, even, false, n);
      addHarmonic(result, F.Negate(sin), even, true, n);
      if (argument.hasWave()) {
        addHarmonic(result, F.Times(F.CN1, factor, cos), odd, true, n);
        addHarmonic(result, F.Times(F.CN1, factor, sin), odd, false, n);
      }
    } else {
      addHarmonic(result, cos, even, true, n);
      addHarmonic(result, sin, even, false, n);
      if (argument.hasWave()) {
        addHarmonic(result, F.Times(factor, cos), odd, false, n);
        addHarmonic(result, F.Times(F.CN1, factor, sin), odd, true, n);
      }
    }
    return result;
  }

  /** Append <code>c*kernel*Cos(n*t)</code> or <code>c*kernel*Sin(n*t)</code> for any sign of n. */
  private static void addHarmonic(List<Mode> modes, IExpr c, Kernel kernel, boolean sine, int n) {
    if (c.isZero() || (sine && n == 0)) {
      return;
    }
    modes.add(new Mode(sine && n < 0 ? F.Negate(c) : c, kernel, sine, Math.abs(n)));
  }

  /** The product of two sums of modes, at most one of which has a kernel in each pair. */
  private static List<Mode> product(List<Mode> left, List<Mode> right) {
    final List<Mode> result = new ArrayList<>(2 * left.size() * right.size());
    for (Mode l : left) {
      for (Mode r : right) {
        final Kernel kernel = l.kernel == Kernel.ONE ? r.kernel : l.kernel;
        if (l.n == 0 || r.n == 0) {
          final Mode harmonic = l.n == 0 ? r : l;
          result.add(new Mode(F.Times(l.coefficient, r.coefficient), kernel, harmonic.sine,
              harmonic.n));
          continue;
        }
        final IExpr half = F.Times(F.C1D2, l.coefficient, r.coefficient);
        final Mode s = l.sine ? l : r;
        final Mode c = l.sine ? r : l;
        if (l.sine != r.sine) {
          addHarmonic(result, half, kernel, true, s.n + c.n);
          addHarmonic(result, half, kernel, true, s.n - c.n);
        } else {
          addHarmonic(result, half, kernel, false, l.n - r.n);
          addHarmonic(result, l.sine ? F.Negate(half) : half, kernel, false, l.n + r.n);
        }
      }
    }
    return result;
  }

  private static @AllowNIL IExpr integrateModes(Group group, IExpr a, IExpr b,
      EvalEngine engine) {
    final Argument wave = group.wave;
    final IExpr k = group.k;
    final Integer length = quarters(F.Times(wave.w, F.Subtract(b, a)), engine);
    if (length == null) {
      return F.NIL;
    }
    final Integer start =
        wave.anyPhase ? null : quarters(F.Plus(F.Times(wave.w, a), wave.phase), engine);
    // terms with a factor Pi/2, and the others
    final Map<IExpr, IExpr> values = new LinkedHashMap<>();
    final IASTAppendable others = F.PlusAlloc(2);
    // Sin(t)*Cos(k*Cos(t)) is the derivative of -Sin(k*Cos(t))/k
    final IASTAppendable elementary = F.PlusAlloc(2);
    for (Mode mode : group.modes) {
      if (mode.coefficient.isZero()) {
        continue;
      }
      if (wave.anyPhase && mode.n != 0) {
        return F.NIL;
      }
      final Long count = count(mode, start, length);
      if (count == null) {
        return F.NIL;
      }
      final IExpr coefficient =
          engine.evaluate(F.Times(F.ZZ(count.longValue()), mode.coefficient));
      if (coefficient.isZero()) {
        continue;
      }
      if (mode.sine) {
        if (mode.n != 1) {
          return F.NIL;
        }
        elementary.append(F.Times(coefficient, F.Power(k, F.CN1), switch (mode.kernel) {
          case COS -> F.Sin(k);
          case SIN -> F.Subtract(F.C1, F.Cos(k));
          case COSH -> F.Sinh(k);
          default -> F.Subtract(F.Cosh(k), F.C1);
        }));
        continue;
      }
      final boolean hyperbolic = mode.kernel.isHyperbolic();
      final IExpr order = F.ZZ(mode.n);
      if (mode.kernel.isOdd() == (mode.n % 2 != 0)) {
        final boolean negative = !hyperbolic && mode.n % 4 >= 2;
        add(values, hyperbolic ? F.BesselI(order, k) : F.BesselJ(order, k),
            negative ? F.Negate(coefficient) : coefficient, engine);
      } else {
        final IExpr[] struve = struveParts(mode.n, k, hyperbolic, engine);
        if (struve == null) {
          return F.NIL;
        }
        for (int i = 0; i < 2; i++) {
          if (!struve[i].isZero()) {
            add(values, hyperbolic ? F.StruveL(F.ZZ(i), k) : F.StruveH(F.ZZ(i), k),
                F.Times(coefficient, struve[i]), engine);
          }
        }
        others.append(F.Times(coefficient, struve[2]));
      }
    }
    if (elementary.argSize() > 0 && values.isEmpty()) {
      // an elementary integral has an antiderivative
      return F.NIL;
    }
    values.values().removeIf(IExpr::isZero);
    final List<IExpr> functions = new ArrayList<>(values.keySet());
    final List<IExpr> coefficients = new ArrayList<>(values.values());
    contract(coefficients, functions, k, engine);
    final IExpr common = commonFactor(coefficients, engine);
    final IASTAppendable sum = F.PlusAlloc(functions.size());
    for (int i = 0; i < functions.size(); i++) {
      sum.append(F.Times(F.Divide(coefficients.get(i), common), functions.get(i)));
    }
    final IExpr scale = F.Power(wave.w, F.CN1);
    return engine.evaluate(F.Plus(F.Times(common, scale, F.CPiHalf, sum.oneIdentity0()),
        F.Times(scale, others.oneIdentity0()), F.Times(scale, elementary.oneIdentity0())));
  }

  /** Add <code>coefficient*function</code> to the sum. */
  private static void add(Map<IExpr, IExpr> values, IExpr function, IExpr coefficient,
      EvalEngine engine) {
    final IExpr old = values.get(function);
    values.put(function,
        engine.evaluate(old == null ? coefficient : F.Together(F.Plus(old, coefficient))));
  }

  /**
   * The integral <code>X(n)</code> of <code>Sin(k*Cos(t))*Cos(n*t)</code> for even <code>n</code>,
   * or of <code>Cos(k*Cos(t))*Cos(n*t)</code> for odd <code>n</code>, over
   * <code>{t,0,Pi/2}</code>. Integration by parts gives
   *
   * <pre>
   * X(n+1) = X(n-1)-2*n/k*X(n)                 n even
   * X(n+1) = X(n-1)+2/k*(n*X(n)-Sin(n*Pi/2))   n odd
   * </pre>
   *
   * with <code>-2/k</code> in both cases for the hyperbolic functions.
   *
   * @return the coefficients of <code>Pi/2*StruveH(0,k)</code> and <code>Pi/2*StruveH(1,k)</code>
   *         (<code>StruveL</code> for the hyperbolic functions) and the rest, or <code>null</code>
   *         if <code>n</code> is too large
   */
  private static IExpr[] struveParts(int n, IExpr k, boolean hyperbolic, EvalEngine engine) {
    if (n > MAX_STRUVE_HARMONIC
        || (n > 3 && k.isInexactNumber() && k.abs().evalf() < n)) {
      // for n>k the recurrence loses the digits of an inexact k
      return null;
    }
    IExpr[] previous = {F.C1, F.C0, F.C0};
    if (n == 0) {
      return previous;
    }
    IExpr[] current = {F.C0, hyperbolic ? F.C1 : F.CN1, F.C1};
    for (int i = 1; i < n; i++) {
      final boolean odd = i % 2 != 0;
      final IExpr factor = F.Divide(odd && !hyperbolic ? F.C2 : F.CN2, k);
      final IExpr boundary = odd ? (i % 4 == 1 ? F.C1 : F.CN1) : F.C0;
      final IExpr[] next = new IExpr[3];
      for (int j = 0; j < 3; j++) {
        IExpr part = F.Times(F.ZZ(i), current[j]);
        if (j == 2) {
          part = F.Subtract(part, boundary);
        }
        next[j] = engine.evaluate(F.Together(F.Plus(previous[j], F.Times(factor, part))));
      }
      previous = current;
      current = next;
    }
    return current;
  }

  /**
   * Shorten a sum of Bessel functions with
   * <code>BesselJ(n-1,k)+BesselJ(n+1,k) == 2*n/k*BesselJ(n,k)</code> or
   * <code>BesselI(n-1,k)-BesselI(n+1,k) == 2*n/k*BesselI(n,k)</code>, as long as the whole sum
   * consists of such pairs.
   */
  private static void contract(List<IExpr> coefficients, List<IExpr> functions, IExpr k,
      EvalEngine engine) {
    if (functions.size() < 2) {
      return;
    }
    final IExpr head = functions.get(0).head();
    final IExpr first = coefficients.get(0);
    int low = Integer.MAX_VALUE;
    int high = 0;
    for (IExpr function : functions) {
      if ((head != S.BesselJ && head != S.BesselI) || function.head() != head) {
        return;
      }
      final int n = function.first().toIntDefault();
      low = Math.min(low, n);
      high = Math.max(high, n);
    }
    // the coefficients of the orders low,low+2,...
    IRational[] sum = new IRational[(high - low) / 2 + 1];
    Arrays.fill(sum, F.C0);
    for (int i = 0; i < functions.size(); i++) {
      final int n = functions.get(i).first().toIntDefault();
      final IExpr ratio = engine.evalQuiet(F.Cancel(F.Divide(coefficients.get(i), first)));
      if ((n - low) % 2 != 0 || !ratio.isRational()) {
        return;
      }
      sum[(n - low) / 2] = (IRational) ratio;
    }
    int steps = 0;
    while (sum.length > 1) {
      final IRational[] shorter = new IRational[sum.length - 1];
      IRational pair = F.C0;
      for (int i = 0; i < shorter.length; i++) {
        pair = head == S.BesselJ ? sum[i].subtract(pair) : sum[i].add(pair);
        shorter[i] = pair;
      }
      final IRational last = sum[sum.length - 1];
      if (!(head == S.BesselJ ? last.subtract(pair) : last.add(pair)).isZero()) {
        break;
      }
      for (int i = 0; i < shorter.length; i++) {
        shorter[i] = shorter[i].multiply(F.ZZ(low + 2 * i + 1));
      }
      sum = shorter;
      low++;
      steps++;
    }
    if (steps == 0) {
      return;
    }
    final IExpr scale = F.Times(first, F.Power(F.Divide(F.C2, k), F.ZZ(steps)));
    coefficients.clear();
    functions.clear();
    for (int i = 0; i < sum.length; i++) {
      if (!sum[i].isZero()) {
        coefficients.add(engine.evaluate(F.Times(sum[i], scale)));
        functions.add(F.binaryAST2(head, F.ZZ(low + 2 * i), k));
      }
    }
  }

  /**
   * The factor <code>c</code> which makes the coefficients coprime integers, or integers times
   * <code>I</code>; <code>1</code> if there is none. It is negative if all coefficients are.
   */
  private static IExpr commonFactor(List<IExpr> coefficients, EvalEngine engine) {
    if (coefficients.isEmpty()) {
      return F.C1;
    }
    final IExpr first = coefficients.get(0);
    IInteger numerators = F.C1;
    IInteger denominators = F.C1;
    boolean positive = !first.isNegativeSigned();
    for (int i = 1; i < coefficients.size(); i++) {
      IExpr ratio = engine.evalQuiet(F.Cancel(F.Divide(coefficients.get(i), first)));
      if (!ratio.isRational()) {
        ratio = engine.evaluate(F.Times(F.CNI, ratio));
      }
      if (!ratio.isRational()) {
        return F.C1;
      }
      positive |= ratio.isNegativeSigned();
      numerators = numerators.gcd(((IRational) ratio).numerator());
      denominators = denominators.lcm(((IRational) ratio).denominator());
    }
    final IExpr common = F.Times(F.QQ(numerators, denominators), first);
    // -3*u-v is -(3*u+v), and -3*u+v stays
    return engine.evaluate(first.isNegativeSigned() && positive ? F.Negate(common) : common);
  }

  /**
   * How often the integral over <code>{t,0,Pi/2}</code> is contained in the one over
   * <code>length</code> quarter periods.
   *
   * @param start the quarter in which the range starts, <code>null</code> if it doesn't start with
   *        a quarter
   * @return <code>null</code> if the integral isn't a multiple of the one over
   *         <code>{t,0,Pi/2}</code>
   */
  private static Long count(Mode mode, Integer start, int length) {
    final int mirrored = mode.mirrored();
    final int reflected = mode.reflected();
    // the sign in the quarters 0,1,2,3 of a period
    final int[] signs = {1, mirrored, mirrored * reflected, reflected};
    if (start == null) {
      if (length % 4 != 0 && (length % 2 != 0 || signs[2] < 0)) {
        return null;
      }
      // the period is Pi, or whole periods are covered
      return signs[2] < 0 ? 0L : (long) (length / 2) * (1 + mirrored);
    }
    final long first = length < 0 ? (long) start + length : start;
    long count = (long) (Math.abs((long) length) / 4)
        * (signs[0] + signs[1] + signs[2] + signs[3]);
    for (int i = 0; i < Math.abs((long) length) % 4; i++) {
      count += signs[(int) Math.floorMod(first + i, 4L)];
    }
    return length < 0 ? -count : count;
  }
}
