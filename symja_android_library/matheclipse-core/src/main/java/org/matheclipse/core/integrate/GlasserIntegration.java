package org.matheclipse.core.integrate;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.builtin.AssumptionFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Glasser's master theorem for integrals over the whole real line. If the integrand depends on
 * <code>x</code> only through
 *
 * <pre>
 * u(x) = k*x + a + Sum(r_j/(x - b_j)) + Sum(c_m*Tan(w_m*x + d_m)) + Sum(e_n*Cot(v_n*x + g_n))
 * </pre>
 *
 * with real constants, <code>k != 0</code>, simple real poles <code>b_j</code> and every pole
 * residue of <code>u</code> of the sign opposite to <code>k</code> (<code>k*r_j &lt; 0</code>,
 * <code>k*c_m*w_m &gt; 0</code>, <code>k*e_n*v_n &lt; 0</code>), then for an absolutely integrable
 * <code>F</code>
 *
 * <pre>
 * Integrate(F(u(x)), {x, -Infinity, Infinity}) == Integrate(F(y), {y, -Infinity, Infinity})/Abs(k)
 * </pre>
 *
 * <p>
 * With these signs every equation <code>u(x) == y</code> has only real and simple roots, and the
 * sum of <code>1/Abs(u'(x_i))</code> over them is <code>1/Abs(k)</code>. With the opposite sign
 * of a residue (<code>x + 1/x</code>, <code>x - Tan(x)</code>) roots leave the real line and the
 * identity fails, so such a kernel is declined. Every sign must be proved, from the numbers or
 * the assumptions; otherwise the stage declines.
 */
public final class GlasserIntegration {

  /** Depth of nested Glasser stages: the integral of <code>F</code> may use the stage again. */
  private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

  private static final int MAX_DEPTH = 2;

  /** Time limit of a Solve or Simplify step on the kernel. */
  private static final long STEP_MILLIS = 2000L;

  /** Time limit of the integral of <code>F</code> over the real line. */
  private static final long INTEGRAL_MILLIS = 10000L;

  private GlasserIntegration() {}

  /**
   * The integral of <code>f</code> over <code>{x, -Infinity, Infinity}</code> by Glasser's master
   * theorem.
   *
   * @return {@link F#NIL} if the integrand has no kernel of Glasser's form, a sign isn't proved,
   *         or the integral of <code>F</code> isn't found as an absolutely convergent closed form
   */
  public static @AllowNIL IExpr integrate(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || !lower.isNegativeInfinity() || !upper.isInfinity() || f.isFree(x)
        || !hasPoleOrTangentKernel(f, x)) {
      return F.NIL;
    }
    int[] depth = DEPTH.get();
    if (depth[0] >= MAX_DEPTH) {
      return F.NIL;
    }
    depth[0]++;
    try {
      java.util.Set<IExpr> candidates = new java.util.LinkedHashSet<>();
      f.has(e -> {
        if (e.isPlus() && !e.isFree(x) && hasPoleOrTangentTerm(e, x)) {
          candidates.add(e);
        }
        return false;
      }, true);
      // depth-first collection: the inner sums come first, the kernel is usually the outer one
      IExpr[] array = candidates.toArray(new IExpr[0]);
      for (int i = array.length - 1; i >= 0; i--) {
        engine.checkTimeLimit();
        IExpr value = tryKernel(f, (IAST) array[i], (ISymbol) x, engine);
        if (value.isPresent()) {
          return value;
        }
      }
      return F.NIL;
    } finally {
      depth[0]--;
    }
  }

  private static @AllowNIL IExpr tryKernel(IExpr f, IAST u, ISymbol x, EvalEngine engine) {
    final ISymbol y = F.Dummy("y");
    final IExpr negU = engine.evaluate(F.Expand(F.Negate(u)));
    IExpr outer = f.replaceAll(e -> e.equals(u) ? y : e.equals(negU) ? F.Negate(y) : F.NIL)
        .orElse(f);
    if (!outer.isFree(x)) {
      return F.NIL;
    }
    IExpr k = kernelSlope(u, x, engine);
    if (k.isNIL()) {
      return F.NIL;
    }
    outer = engine.evaluate(outer);
    if (!isAbsolutelyIntegrable(outer, y, engine)) {
      return F.NIL;
    }
    final IExpr integrand = outer;
    IExpr integral = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Integrate(integrand, F.List(y, F.CNInfinity, F.CInfinity))),
        MachineProfile.millis(INTEGRAL_MILLIS));
    if (integral.isNIL() || !integral.isFree(h -> h == S.Integrate || h == S.ConditionalExpression
        || h == S.Piecewise, true) || !integral.isSpecialsFree()) {
      return F.NIL;
    }
    return engine.evaluate(F.Divide(integral, F.Abs(k)));
  }

  /**
   * The slope <code>k</code> of a kernel of Glasser's form, after every sign condition was proved.
   *
   * @return {@link F#NIL} if <code>u</code> isn't of that form or a condition isn't proved
   */
  private static @AllowNIL IExpr kernelSlope(IAST u, ISymbol x, EvalEngine engine) {
    IASTAppendable rational = F.PlusAlloc(u.argSize());
    // {c, w} of c*Tan(w*x+d) and {-e, v} of e*Cot(v*x+g): each pole of c*Tan(w*x+d) has the
    // residue -c/w, each pole of e*Cot(v*x+g) the residue e/v
    java.util.List<IExpr[]> tangents = new java.util.ArrayList<>();
    for (IExpr term : u) {
      if (term.isFree(x)) {
        rational.append(term);
        continue;
      }
      IExpr[] trig = trigTerm(term, x);
      if (trig != null) {
        tangents.add(trig);
        continue;
      }
      if (!isRationalIn(term, x)) {
        return F.NIL;
      }
      rational.append(term);
    }
    IExpr together = engine.evaluate(F.Together(rational.oneIdentity0()));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (!numerator.isPolynomial(F.list(x)) || !denominator.isPolynomial(F.list(x))) {
      return F.NIL;
    }
    IExpr qr = engine.evaluate(F.PolynomialQuotientRemainder(numerator, denominator, x));
    if (!qr.isList2()) {
      return F.NIL;
    }
    IExpr quotient = qr.first();
    IExpr remainder = qr.second();
    IExpr[] linear = quotient.linear(x);
    if (linear == null) {
      return F.NIL;
    }
    IExpr k = linear[1];
    if (k.isZero() || !isReal(k, engine) || !isReal(linear[0], engine)) {
      return F.NIL;
    }
    boolean hasPole = false;
    if (!denominator.isFree(x)) {
      IExpr derivative = engine.evaluate(F.D(denominator, x));
      IExpr degree = engine.evaluate(F.Exponent(denominator, x));
      IExpr solved = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.Solve(F.Equal(denominator, F.C0), x)),
          MachineProfile.millis(STEP_MILLIS));
      if (!solved.isListOfLists() || !degree.isInteger()
          || solved.argSize() != degree.toIntDefault()) {
        return F.NIL;
      }
      for (IExpr solution : (IAST) solved) {
        if (!solution.isList1() || !solution.first().isRuleAST()) {
          return F.NIL;
        }
        IExpr b = solution.first().second();
        if (!b.isFree(x) || !isReal(b, engine)) {
          return F.NIL;
        }
        IExpr slope = engine.evaluate(F.subst(derivative, x, b));
        if (S.PossibleZeroQ.ofQ(engine, slope)) {
          // a multiple pole
          return F.NIL;
        }
        IExpr residue = engine.evaluate(F.Together(F.Divide(F.subst(remainder, x, b), slope)));
        if (!isNegative(F.Times(k, residue), engine)) {
          return F.NIL;
        }
        hasPole = true;
      }
    }
    for (IExpr[] trig : tangents) {
      // trig = {c, w, d, sign}: sign*c*w*k > 0 is needed
      if (!isReal(trig[0], engine) || !isReal(trig[1], engine) || !isReal(trig[2], engine)
          || !isNegative(F.Times(trig[3], trig[0], trig[1], k), engine)) {
        return F.NIL;
      }
      hasPole = true;
    }
    return hasPole ? k : F.NIL;
  }

  /**
   * <code>{c, w, d, s}</code> for <code>c*Tan(w*x+d)</code> (<code>s == -1</code>) or
   * <code>c*Cot(w*x+d)</code> (<code>s == 1</code>): the residues are <code>-c/w</code> and
   * <code>c/w</code>, so the condition of opposite sign is <code>s*c*w*k &lt; 0</code>.
   */
  private static IExpr[] trigTerm(IExpr term, ISymbol x) {
    IExpr c = F.C1;
    IExpr trig = term;
    if (term.isTimes()) {
      IAST times = (IAST) term;
      IExpr found = F.NIL;
      IASTAppendable factors = F.TimesAlloc(times.argSize());
      for (IExpr factor : times) {
        if (factor.isFree(x)) {
          factors.append(factor);
        } else if (found.isNIL()) {
          found = factor;
        } else {
          return null;
        }
      }
      if (found.isNIL()) {
        return null;
      }
      c = factors.oneIdentity1();
      trig = found;
    }
    boolean tan = trig.isAST(S.Tan, 2);
    if (!tan && !trig.isAST(S.Cot, 2)) {
      return null;
    }
    IExpr[] linear = trig.first().linear(x);
    if (linear == null || linear[1].isZero()) {
      return null;
    }
    return new IExpr[] {c, linear[1], linear[0], tan ? F.CN1 : F.C1};
  }

  private static boolean isRationalIn(IExpr term, IExpr x) {
    return term.isFree(e -> e.isAST() && !e.isPlus() && !e.isTimes() && !e.isPower()
        && !e.isFree(x), true)
        && term.isFree(e -> e.isPower() && !e.isFree(x) && !e.exponent().isInteger(), true);
  }

  /** A sum in <code>x</code> with a negative power of an expression in <code>x</code>. */
  private static boolean hasPoleOrTangentTerm(IExpr sum, IExpr x) {
    for (IExpr term : (IAST) sum) {
      if (term.has(e -> isPoleOrTangent(e, x), true)) {
        return true;
      }
    }
    return false;
  }

  private static boolean hasPoleOrTangentKernel(IExpr f, IExpr x) {
    return f.has(e -> e.isPlus() && !e.isFree(x) && hasPoleOrTangentTerm(e, x), true);
  }

  private static boolean isPoleOrTangent(IExpr e, IExpr x) {
    if ((e.isAST(S.Tan, 2) || e.isAST(S.Cot, 2)) && !e.first().isFree(x)) {
      return true;
    }
    return e.isPower() && e.exponent().isNegativeResult() && e.exponent().isInteger()
        && !e.base().isFree(x);
  }

  /**
   * The tails of <code>F</code> decay faster than <code>Abs(y)^(-3/2)</code>: a merely
   * conditionally convergent <code>Sin(y)/y</code> is declined. Only the tails are tested here; a
   * singularity of <code>F</code> on the real line that isn't integrable is left to the integral of
   * <code>F</code>, which then isn't found as a closed form.
   */
  private static boolean isAbsolutelyIntegrable(IExpr outer, IExpr y, EvalEngine engine) {
    IExpr weighted = F.Times(F.Power(F.Plus(F.C1, F.Sqr(y)), F.QQ(3, 4)), outer);
    for (IExpr direction : new IExpr[] {F.CInfinity, F.CNInfinity}) {
      IExpr limit = engine.evalQuiet(F.Limit(weighted, F.Rule(y, direction)));
      if (!limit.isZero()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Whether <code>value</code> is proved real. The structural test alone isn't enough: it counts a
   * root like <code>Sqrt(1-c)</code> as real for every real <code>c</code>.
   */
  private static boolean isReal(IExpr value, EvalEngine engine) {
    if (value.isRealResult() && !AssumptionFunctions.hasRootOfUnknownSign(value)) {
      return true;
    }
    return engine.evalQuiet(F.Refine(F.Element(value, S.Reals))).isTrue();
  }

  /** Whether <code>value</code> is proved negative, by its numbers or the assumptions. */
  private static boolean isNegative(IExpr value, EvalEngine engine) {
    IExpr v = engine.evaluate(F.Together(value));
    if (v.isNegativeResult()) {
      return true;
    }
    if (engine.evalQuiet(F.Refine(F.Less(v, F.C0))).isTrue()) {
      return true;
    }
    if (v.isNumericFunction(true)) {
      return false;
    }
    IExpr simplified = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.Simplify(v)),
        MachineProfile.millis(STEP_MILLIS));
    return simplified.isPresent() && simplified.isNegativeResult()
        || engine.evalQuiet(F.Refine(F.Less(simplified, F.C0))).isTrue();
  }
}
