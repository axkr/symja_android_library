package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reflection.system.FourierOptions;

/**
 * Integral transforms and fractional derivatives: <code>FourierTransform</code>,
 * <code>InverseFourierTransform</code>, <code>InverseFourierCosTransform</code>,
 * <code>InverseFourierSinTransform</code>, <code>MellinTransform</code>,
 * <code>InverseMellinTransform</code>, <code>ListZTransform</code>,
 * <code>DiscreteConvolve</code>, <code>CaputoD</code> and <code>FractionalD</code>.
 *
 * <p>
 * The transforms use the rules for sums, constant factors, powers of the variable and shifts, and a
 * table of standard pairs. An integrand which none of them covers is integrated; the result is
 * taken only if it has neither an <code>Integrate</code> nor a condition left.
 */
public final class IntegralTransformFunctions {

  private static class Initializer {

    private static void init() {
      S.FourierTransform.setEvaluator(new FourierTransform(false));
      S.InverseFourierTransform.setEvaluator(new FourierTransform(true));
      S.InverseFourierCosTransform.setEvaluator(new InverseFourierCosSin(S.FourierCosTransform));
      S.InverseFourierSinTransform.setEvaluator(new InverseFourierCosSin(S.FourierSinTransform));
      S.MellinTransform.setEvaluator(new MellinTransform());
      S.InverseMellinTransform.setEvaluator(new InverseMellinTransform());
      S.ListZTransform.setEvaluator(new ListZTransform());
      S.DiscreteConvolve.setEvaluator(new DiscreteConvolve());
      S.CaputoD.setEvaluator(new FractionalDerivative(true));
      S.FractionalD.setEvaluator(new FractionalDerivative(false));
    }
  }

  /** <code>{constant factor, rest}</code> of a product with respect to <code>x</code>. */
  private static IExpr[] splitConstant(IExpr f, IExpr x) {
    if (f.isFree(x)) {
      return new IExpr[] {f, F.C1};
    }
    if (!f.isTimes()) {
      return new IExpr[] {F.C1, f};
    }
    IASTAppendable constant = F.TimesAlloc(f.argSize());
    IASTAppendable rest = F.TimesAlloc(f.argSize());
    for (IExpr factor : (IAST) f) {
      (factor.isFree(x) ? constant : rest).append(factor);
    }
    return new IExpr[] {constant.oneIdentity1(), rest.oneIdentity1()};
  }

  /** The coefficients <code>{c0, c1, ...}</code> of a polynomial in <code>x</code>, or null. */
  private static IAST coefficients(IExpr p, IExpr x, EvalEngine engine) {
    if (!p.isPolynomial(F.list(x))) {
      return null;
    }
    IExpr list = engine.evaluate(F.CoefficientList(p, x));
    return list.isList() ? (IAST) list : null;
  }

  /** An integral which was evaluated without a condition, or {@link F#NIL}. */
  private static @AllowNIL IExpr closedIntegral(IExpr integral, EvalEngine engine) {
    IExpr result = engine.evalQuiet(integral);
    if (result.has(x -> x == S.Integrate || x == S.ConditionalExpression, true)) {
      return F.NIL;
    }
    return result;
  }

  // ---------------------------------------------------------------------------------------------
  // Fourier transform

  /**
   * <code>FourierTransform(f, t, w)</code> -
   * <code>Sqrt(Abs(b)/(2 Pi)^(1-a)) Integrate(f E^(I b w t), {t, -Infinity, Infinity})</code>
   * with the option <code>FourierParameters -&gt; {a, b}</code>, by default <code>{0, 1}</code>.
   *
   * <p>
   * <code>InverseFourierTransform(g, w, t)</code> - the inverse transform, which is the transform
   * with the parameters <code>{-a, -b}</code>.
   */
  private static final class FourierTransform extends AbstractFunctionEvaluator {

    /** The integral of a single term is known not to converge. */
    private static final class Divergent extends RuntimeException {
      private static final long serialVersionUID = 1L;

      Divergent() {
        super(null, null, false, false);
      }
    }

    private static final IExpr ABS_DERIVATIVE = F.unaryAST1(F.Derivative(F.C1), S.Abs);

    private final boolean inverse;

    FourierTransform(boolean inverse) {
      this.inverse = inverse;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList()) {
        return ast.arg1().mapThread(ast, 1);
      }
      final FourierOptions options = FourierOptions.of(ast);
      if (options == null) {
        return F.NIL;
      }
      if (ast.arg2().isList()) {
        return FourierOptions.severalVariables(ast, engine);
      }
      IExpr assuming = options.underAssumptions(ast, engine);
      if (assuming != null) {
        return assuming;
      }
      IExpr a = options.a;
      IExpr b = options.b;
      if (inverse) {
        a = F.Negate(a);
        b = F.Negate(b);
      }
      final IExpr f = ast.arg1();
      final IExpr t = ast.arg2();
      final IExpr w = ast.arg3();
      if (!t.isSymbol() || f.isList()) {
        return F.NIL;
      }
      ISymbol omega = F.Dummy("omega");
      IExpr kernel;
      try {
        kernel = kernel(f, t, omega, engine, 0);
      } catch (Divergent dex) {
        return F.NIL;
      }
      IExpr linear = F.NIL;
      if (kernel.isNIL()) {
        IExpr derivative = derivativeRule(ast, b, engine);
        if (derivative.isPresent()) {
          return derivative;
        }
        linear = linearCombination(ast, engine);
        if (linear.isPresent() && linear.isFree(ast.head(), true)) {
          return linear;
        }
        if (f.isFree(S.DiracDelta) && f.has(x -> x.isAST() && x.head().isSymbol()
            && !x.head().isBuiltInSymbol() && !x.isFree(t, true), true)) {
          // no closed integral of an undefined function, unless a DiracDelta picks out a value
          return linear;
        }
        try {
          kernel = shiftedKernel(f, t, omega, engine);
        } catch (Divergent dex) {
          return linear;
        }
        if (kernel.isNIL()) {
          kernel = integratedKernel(f, t, omega, engine);
        }
        if (kernel.isNIL()) {
          return linear;
        }
      }
      // 2^e and Pi^e as separate factors, so that a Sqrt(Pi) of the table cancels
      IExpr exponent = F.Times(F.C1D2, F.Subtract(a, F.C1));
      IExpr factor =
          F.Times(F.Sqrt(F.Abs(b)), F.Power(F.C2, exponent), F.Power(S.Pi, exponent));
      // the derivatives of a DiracDelta are taken before the frequency is replaced
      IExpr transform = scaledDeltas(engine.evaluate(
          F.Times(factor, F.subst(engine.evaluate(kernel), omega, F.Times(b, w)))), engine);
      // the table gives the pairs in a form which still has to be simplified
      IExpr simplified = engine.evalQuiet(F.Simplify(transform));
      return simplified.leafCount() <= transform.leafCount() ? simplified : transform;
    }

    /** The kernel <code>Integrate(f*E^(I*w*t), {t, -Infinity, Infinity})</code>, if it is closed. */
    private static @AllowNIL IExpr integratedKernel(IExpr f, IExpr t, IExpr w, EvalEngine engine) {
      return closedIntegral(
          F.Integrate(F.Times(f, F.Exp(F.Times(F.CI, w, t))),
              F.list(t, F.CNInfinity, F.CInfinity), F.Rule(S.Assumptions, F.Element(w, S.Reals))),
          engine);
    }

    /**
     * The kernel of a function of <code>c0+c1*t</code> with a real <code>c0</code>, like
     * <code>Sech(5/2-t)</code>: the one of the function of <code>c1*t</code> times
     * <code>E^(-I*w*c0/c1)</code>.
     *
     * @return {@link F#NIL} if <code>f</code> depends on <code>t</code> in another way, or the
     *         function without the shift has no closed kernel
     */
    private static @AllowNIL IExpr shiftedKernel(IExpr f, IExpr t, IExpr w, EvalEngine engine) {
      final IExpr[] shift = new IExpr[1];
      f.has(x -> {
        if (shift[0] == null && x.isPlus() && !x.isFree(t, true)) {
          final IAST c = coefficients(x, t, engine);
          if (c != null && c.argSize() == 2 && !c.arg1().isZero() && isRealOrSymbolic(c.arg1())
              && c.arg2().isRealResult()) {
            shift[0] = engine.evaluate(F.Times(F.CN1, c.arg1(), F.Power(c.arg2(), F.CN1)));
          }
        }
        return shift[0] != null;
      }, false);
      if (shift[0] == null) {
        return F.NIL;
      }
      final IExpr centered =
          engine.evaluate(F.ExpandAll(F.subst(f, t, F.Plus(t, shift[0]))));
      if (centered.leafCount() >= f.leafCount()) {
        return F.NIL;
      }
      IExpr k = kernel(centered, t, w, engine, 0);
      if (k.isNIL()) {
        k = integratedKernel(centered, t, w, engine);
      }
      return k.isNIL() ? F.NIL : F.Times(F.Exp(F.Times(F.CI, w, shift[0])), k);
    }

    /**
     * The n-th derivative of <code>DiracDelta</code> at <code>c*x</code> for a real number
     * <code>c</code> is the one at <code>x</code> divided by <code>Abs(c)*c^n</code>.
     */
    private static @AllowNIL IExpr scaledDeltas(IExpr expr, EvalEngine engine) {
      IExpr scaled = expr.replaceAll(x -> {
        IAST[] derivative = x.isDerivativeAST1();
        if (derivative == null || !x.isAST1() || derivative[1].arg1() != S.DiracDelta
            || !x.first().isTimes()) {
          return F.NIL;
        }
        IExpr c = F.C1;
        for (IExpr factor : (IAST) x.first()) {
          c = factor.isRealResult() ? engine.evaluate(F.Times(c, factor)) : c;
        }
        return c.isOne() ? F.NIL
            : F.Times(F.Power(F.Times(F.Abs(c), F.Power(c, derivative[0].arg1())), F.CN1),
                ((IAST) x).setAtCopy(1, F.Divide(x.first(), c)));
      });
      return scaled.isPresent() ? engine.evaluate(scaled) : expr;
    }

    /**
     * The transform of the n-th derivative of an undefined function is <code>(-I*b*w)^n</code>
     * times the transform of the function.
     */
    private static @AllowNIL IExpr derivativeRule(IAST ast, IExpr b, EvalEngine engine) {
      IExpr f = ast.arg1();
      IAST[] derivative = f.isDerivativeAST1();
      if (derivative == null || !f.isAST1() || !f.first().equals(ast.arg2())
          || !derivative[0].isAST1() || !derivative[0].arg1().isInteger()
          || !derivative[0].arg1().isPositive() || !derivative[1].arg1().isSymbol()) {
        return F.NIL;
      }
      IExpr n = derivative[0].arg1();
      return engine.evaluate(F.Times(F.Power(F.Times(F.CNI, b, ast.arg3()), n),
          ast.setAtCopy(1, F.unaryAST1(derivative[1].arg1(), ast.arg2()))));
    }

    /**
     * The transform of a sum as the sum of the transforms, and of a multiple as the multiple of the
     * transform.
     *
     * @return {@link F#NIL} if the function is neither a sum nor a multiple
     */
    private static @AllowNIL IExpr linearCombination(IAST ast, EvalEngine engine) {
      IExpr f = ast.arg1();
      IExpr t = ast.arg2();
      if (f.isPlus()) {
        return engine.evaluate(((IAST) f).map(term -> ast.setAtCopy(1, term)));
      }
      IExpr[] split = splitConstant(f, t);
      return split[0].isOne() ? F.NIL
          : engine.evaluate(F.Times(split[0], ast.setAtCopy(1, split[1])));
    }

    /**
     * The kernel of <code>t^(-n)</code> as the derivative
     * <code>(-1)^(n-1)/(n-1)! D(1/t, {t, n-1})</code> of the principal value of <code>1/t</code>:
     * <code>I*Pi*(I*w)^(n-1)/(n-1)!*Sign(w)</code>.
     */
    private static IExpr poleKernel(int n, IExpr w) {
      return poleKernel(n, w, F.Sign(w));
    }

    private static IExpr poleKernel(int n, IExpr w, IExpr sign) {
      return F.Times(F.CI, S.Pi, F.Power(F.Times(F.CI, w), F.ZZ(n - 1)),
          F.Power(F.Factorial(F.ZZ(n - 1)), F.CN1), sign);
    }

    /**
     * The factor <code>s</code> in the kernel <code>I*Pi*E^(I*w*pole)*s</code> of
     * <code>1/(t-pole)</code>: <code>Sign(w)</code> for a real pole (the principal value), and
     * <code>2*Sign(Im(pole))*HeavisideTheta(w*Sign(Im(pole)))</code> for a pole beside the real
     * axis. A symbolic pole gives an expression which covers both cases.
     */
    private static IExpr poleSign(IExpr pole, IExpr w, EvalEngine engine) {
      if (pole.isRealResult()) {
        return F.Sign(w);
      }
      IExpr im = engine.evaluate(F.Refine(F.Im(pole)));
      if (im.isZero()) {
        return F.Sign(w);
      }
      IExpr side = engine.evaluate(F.Refine(F.Sign(im)));
      IExpr beside = F.Times(F.C2, F.HeavisideTheta(F.Times(w, side)), side);
      if (side.isOne() || side.isMinusOne()) {
        return beside;
      }
      return F.Plus(F.Sign(w), F.Times(F.CN1, F.Sign(w), F.Sign(F.Abs(im))), beside);
    }

    /**
     * The kernel of a function which is zero on one side of a point: of a product with one factor
     * <code>HeavisideTheta(c0 + c1 t)</code> or <code>UnitStep(c0 + c1 t)</code>. It is reduced to
     * the step at <code>0</code> by a substitution, and
     * <code>Integrate(t^n E^(p + q t) E^(I w t), {t, 0, Infinity})</code> is
     * <code>E^p n!/(-q - I w)^(n + 1)</code>.
     *
     * @return <code>null</code> if there is no such factor or the other rules have to be used,
     *         {@link F#NIL} if there is no result
     * @throws Divergent
     */
    private static @AllowNIL IExpr stepKernel(IExpr f, IExpr t, IExpr w, EvalEngine engine, int depth) {
      IAST factors = f.isTimes() ? (IAST) f : F.unaryAST1(S.Times, f);
      int step = factors.indexOf(x -> (x.isAST(S.HeavisideTheta, 2) || x.isAST(S.UnitStep, 2))
          && !x.isFree(t));
      if (step < 1) {
        return null;
      }
      IExpr argument = factors.get(step).first();
      IExpr rest = factors.argSize() == 1 ? F.C1 : factors.removeAtCopy(step).oneIdentity1();
      if (!argument.equals(t)) {
        IAST c = coefficients(argument, t, engine);
        if (c == null || c.argSize() != 2 || !isRealOrSymbolic(c.arg1())
            || !c.arg2().isRealResult()) {
          return null;
        }
        // s = c0 + c1 t
        IExpr inverse = F.Power(c.arg2(), F.CN1);
        IExpr shifted = engine.evaluate(
            F.Expand(F.subst(rest, t, F.Times(inverse, F.Subtract(t, c.arg1())))));
        IExpr k = kernel(engine.evaluate(F.Expand(F.Times(shifted, F.HeavisideTheta(t)))), t, w,
            engine, depth + 1);
        return k.isNIL() ? null
            : F.Times(F.Power(F.Abs(c.arg2()), F.CN1), F.subst(k, w, F.Times(inverse, w)),
                F.Exp(F.Times(F.CNI, w, c.arg1(), inverse)));
      }
      int n = 0;
      IExpr p = F.C0;
      IExpr q = F.C0;
      for (IExpr factor : rest.isTimes() ? (IAST) rest : F.unaryAST1(S.Times, rest)) {
        if (factor.equals(t)) {
          n++;
        } else if (factor.isPower() && factor.base().equals(t) && factor.exponent().isInteger()
            && factor.exponent().isPositive()) {
          n += factor.exponent().toIntDefault(1000);
        } else if (factor.isExp()) {
          IAST c = coefficients(factor.exponent(), t, engine);
          if (c == null || c.argSize() != 2) {
            return null;
          }
          p = F.Plus(p, c.arg1());
          q = F.Plus(q, c.arg2());
        } else if (!factor.isOne()) {
          return factors.get(step).isAST(S.UnitStep, 2) //
              ? kernel(F.Times(rest, F.HeavisideTheta(t)), t, w, engine, depth + 1)
              : null;
        }
      }
      q = engine.evaluate(q);
      IExpr re = engine.evaluate(F.Re(q));
      if (isAssumed(F.Greater(re, F.C0), engine)) {
        throw new Divergent();
      }
      if (n > 100) {
        return F.NIL;
      }
      if (re.isZero()) {
        // the transform has a DiracDelta: the shift of the one of t^n HeavisideTheta(t)
        IExpr k = F.Plus(F.Times(F.CI, F.Power(w, F.CN1)), F.Times(S.Pi, F.DiracDelta(w)));
        if (n > 0) {
          k = F.Times(F.Power(F.CNI, F.ZZ(n)), F.D(k, F.list(w, F.ZZ(n))));
        }
        return F.Times(F.Exp(p),
            F.subst(engine.evaluate(k), w, F.Subtract(w, F.Times(F.CI, q))));
      }
      return F.Times(F.Exp(p), F.Factorial(F.ZZ(n)),
          F.Power(F.Subtract(F.Negate(q), F.Times(F.CI, w)), F.ZZ(-n - 1)));
    }

    /**
     * The kernel of <code>Abs(t)^n E^(-a Abs(t))</code> for <code>n &gt; 0</code>:
     * <code>n!/(a - I w)^(n+1) + n!/(a + I w)^(n+1)</code>, and of <code>Abs(t)^p</code> for a
     * number <code>p &gt; -1</code> which is no integer:
     * <code>-2 Sin(Pi p/2) Gamma(p+1)/Abs(w)^(p+1)</code>.
     *
     * @return {@link F#NIL} if the function is not of this form
     * @throws Divergent
     */
    private static @AllowNIL IExpr absKernel(IExpr f, IExpr t, IExpr w, EvalEngine engine) {
      final IExpr abs = F.Abs(t);
      if (f.isPower() && f.base().equals(abs) && f.exponent().isFraction()
          && F.C1.plus(f.exponent()).isPositive()) {
        final IExpr p = f.exponent();
        final IExpr p1 = F.C1.plus(p);
        return F.Times(F.CN2, F.Sin(F.Times(F.C1D2, S.Pi, p)), F.Gamma(p1),
            F.Power(F.Abs(w), p1.negate()));
      }
      int n = 0;
      IExpr a = F.C0;
      for (IExpr factor : f.isTimes() ? (IAST) f : F.unaryAST1(S.Times, f)) {
        if (factor.equals(abs)) {
          n++;
        } else if (factor.isPower() && factor.base().equals(abs) && factor.exponent().isInteger()
            && factor.exponent().isPositive()) {
          n += factor.exponent().toIntDefault(1000);
        } else if (factor.isExp()) {
          IExpr[] parts = splitConstant(factor.exponent(), t);
          if (!parts[1].equals(abs)) {
            return F.NIL;
          }
          a = F.Subtract(a, parts[0]);
        } else {
          return F.NIL;
        }
      }
      if (n == 0 || n > 100) {
        return F.NIL;
      }
      if (isAssumed(F.Less(F.Re(a), F.C0), engine)) {
        throw new Divergent();
      }
      IExpr exponent = F.ZZ(-n - 1);
      return F.Times(F.Factorial(F.ZZ(n)),
          F.Together(F.Plus(F.Power(F.Subtract(a, F.Times(F.CI, w)), exponent),
              F.Power(F.Plus(a, F.Times(F.CI, w)), exponent))));
    }

    /** Whether the <code>condition</code> holds under <code>$Assumptions</code>. */
    private static boolean isAssumed(IExpr condition, EvalEngine engine) {
      return engine.evaluate(F.Refine(condition)).isTrue();
    }

    /** Whether the numbers in the expression are real, so that it is real for real symbols. */
    private static boolean isRealOrSymbolic(IExpr x) {
      return x.isRealResult() || !x.isNumericFunction()
          && x.isFree(y -> y.isNumericFunction() && !y.isRealResult(), false);
    }

    /**
     * <code>Integrate(f E^(I w t), {t, -Infinity, Infinity})</code> from the rules and the table,
     * or {@link F#NIL}.
     *
     * @throws Divergent if <code>f</code> is no sum: the parts of a sum may cancel each other
     */
    private static @AllowNIL IExpr kernel(IExpr f, IExpr t, IExpr w, EvalEngine engine, int depth) {
      if (depth > 20) {
        return F.NIL;
      }
      engine.checkTimeLimit();
      if (f.isFree(t)) {
        return F.Times(F.C2, S.Pi, f, F.DiracDelta(w));
      }
      if (f.isPlus()) {
        IASTAppendable sum = F.PlusAlloc(f.argSize());
        for (IExpr term : (IAST) f) {
          IExpr k;
          try {
            k = kernel(term, t, w, engine, depth + 1);
          } catch (Divergent dex) {
            return F.NIL;
          }
          if (k.isNIL()) {
            return F.NIL;
          }
          sum.append(k);
        }
        return sum;
      }
      if (f.equals(t) || (f.isPower() && f.base().equals(t) && f.exponent().isInteger()
          && f.exponent().isPositive())) {
        int n = f.equals(t) ? 1 : f.exponent().toIntDefault();
        if (n < 0 || n > 20) {
          return F.NIL;
        }
        // t^n: (-I)^n 2 Pi D(DiracDelta(w), {w, n})
        return F.Times(F.C2, S.Pi, F.Power(F.CNI, F.ZZ(n)),
            F.D(F.DiracDelta(w), F.list(w, F.ZZ(n))));
      }
      IExpr[] split = splitConstant(f, t);
      if (!split[0].isOne()) {
        IExpr k = kernel(split[1], t, w, engine, depth + 1);
        return k.isNIL() ? F.NIL : F.Times(split[0], k);
      }
      IExpr oneSided = stepKernel(f, t, w, engine, depth);
      if (oneSided != null) {
        return oneSided;
      }
      IExpr even = absKernel(f, t, w, engine);
      if (even.isPresent()) {
        return even;
      }
      if (f.isTimes()) {
        IAST times = (IAST) f;
        for (int i = 1; i < times.size(); i++) {
          IExpr factor = times.get(i);
          IExpr rest = times.removeAtCopy(i).oneIdentity1();
          // t^n f: (-I)^n D(K(f), {w, n})
          if (factor.equals(t) || (factor.isPower() && factor.base().equals(t)
              && factor.exponent().isInteger() && factor.exponent().isPositive())) {
            int n = factor.equals(t) ? 1 : factor.exponent().toIntDefault();
            if (n > 0 && n <= 20 && rest.isPower() && rest.exponent().isMinusOne()) {
              IAST c = coefficients(rest.base(), t, engine);
              if (c != null && c.argSize() > 1 && n >= c.argSize() - 1) {
                // an improper fraction: the polynomial part gives a DiracDelta and its derivatives
                IAST division = (IAST) engine
                    .evaluate(F.PolynomialQuotientRemainder(factor, rest.base(), t));
                if (division.isList2()) {
                  return kernel(engine.evaluate(F.Plus(F.Expand(division.arg1()),
                      F.Expand(F.Times(division.arg2(), rest)))), t, w, engine, depth + 1);
                }
              }
            }
            IExpr k = kernel(rest, t, w, engine, depth + 1);
            if (k.isNIL() || n > 20) {
              return F.NIL;
            }
            // the derivative of a step is a DiracDelta: Sign(u) = 2*HeavisideTheta(u)-1
            IExpr steps = engine.evaluate(k).replaceAll(x -> x.isAST(S.Sign, 2)
                ? F.Subtract(F.Times(F.C2, F.HeavisideTheta(x.first())), F.C1)
                : F.NIL).orElse(k);
            IExpr derivative =
                engine.evaluate(F.D(engine.evaluate(steps), F.list(w, F.ZZ(n))));
            if (n == 1) {
              // the frequency is real
              derivative = derivative.replaceAll(
                  x -> x.isAST1() && x.head().equals(ABS_DERIVATIVE) ? F.Sign(x.first()) : F.NIL)
                  .orElse(derivative);
            }
            return F.Times(F.Power(F.CNI, F.ZZ(n)), derivative);
          }
          if (factor.isPlus() && coefficients(factor, t, engine) != null) {
            // a polynomial factor
            IExpr k = kernel(engine.evaluate(((IAST) factor).map(term -> F.Times(term, rest))), t,
                w, engine, depth + 1);
            if (k.isPresent()) {
              return k;
            }
          }
          // E^(c0 + c1 t) f: the transform of f at w - I c1
          if (factor.isExp()) {
            IAST c = coefficients(factor.exponent(), t, engine);
            if (c != null && c.argSize() == 2) {
              IExpr k = kernel(rest, t, w, engine, depth + 1);
              if (k.isNIL() || !isRealOrSymbolic(engine.evaluate(F.Times(F.CNI, c.arg2())))
                  && k.has(x -> x == S.Abs || x == S.Sign || x == S.DiracDelta
                      || x == S.HeavisideTheta, true)) {
                // these functions are transforms at a real frequency only
                return F.NIL;
              }
              return F.Times(F.Exp(c.arg1()), F.subst(k, w, F.Subtract(w, F.Times(F.CI, c.arg2()))));
            }
          }
          // Sin(a t)/t: Pi*Sign(a) for Abs(w) < Abs(a), Pi/2 at the ends
          if (factor.isPower() && factor.base().equals(t) && factor.exponent().isMinusOne()
              && rest.isSin()) {
            IAST c = coefficients(rest.first(), t, engine);
            if (c != null && c.argSize() == 2 && c.arg1().isZero()) {
              return F.Times(F.C1D2, S.Pi,
                  F.Plus(F.Sign(F.Subtract(c.arg2(), w)), F.Sign(F.Plus(c.arg2(), w))));
            }
          }
        }
      }
      if (f.isExp()) {
        IExpr exponent = f.exponent();
        IAST c = coefficients(exponent, t, engine);
        if (c != null && c.argSize() == 3) {
          // a Gaussian: Sqrt(Pi/(-c2)) E^(c0 - (c1 + I w)^2/(4 c2))
          IExpr c0 = c.arg1();
          IExpr c1 = c.arg2();
          IExpr c2 = c.arg3();
          return F.Times(F.Sqrt(F.Times(S.Pi, F.Power(F.Negate(c2), F.CN1))),
              F.Exp(F.Subtract(c0, F.Times(F.Sqr(F.Plus(c1, F.Times(F.CI, w))),
                  F.Power(F.Times(F.C4, c2), F.CN1)))));
        }
        if (c != null && c.argSize() == 2) {
          // E^(c0 + I a t): 2 Pi E^c0 DiracDelta(w + a)
          IExpr a = engine.evaluate(F.Times(F.CNI, c.arg2()));
          if (a.isRealResult()) {
            return F.Times(F.C2, S.Pi, F.Exp(c.arg1()), F.DiracDelta(F.Plus(w, a)));
          }
          return F.NIL;
        }
        IExpr[] parts = splitConstant(exponent, t);
        if (parts[1].isAST(S.Abs, 2) && parts[1].first().equals(t)) {
          // E^(-a Abs(t)): 2 a/(a^2 + w^2)
          IExpr a = F.Negate(parts[0]);
          if (isAssumed(F.Less(F.Re(a), F.C0), engine)) {
            throw new Divergent();
          }
          return F.Times(F.C2, a, F.Power(F.Plus(F.Sqr(a), F.Sqr(w)), F.CN1));
        }
        return F.NIL;
      }
      if (f.isAST(S.DiracDelta, 2)) {
        IAST c = coefficients(f.first(), t, engine);
        if (c != null && c.argSize() == 2) {
          // DiracDelta(c1 t + c0) = DiracDelta(t + c0/c1)/Abs(c1)
          return F.Times(F.Power(F.Abs(c.arg2()), F.CN1),
              F.Exp(F.Times(F.CNI, w, c.arg1(), F.Power(c.arg2(), F.CN1))));
        }
        return F.NIL;
      }
      if (f.isAST(S.HeavisideTheta, 2) && f.first().equals(t)) {
        return F.Plus(F.Times(F.CI, F.Power(w, F.CN1)), F.Times(S.Pi, F.DiracDelta(w)));
      }
      if (f.isAST(S.Sign, 2) && f.first().equals(t)) {
        return F.Times(F.C2, F.CI, F.Power(w, F.CN1));
      }
      if (f.isAST(S.Sinc, 2)) {
        IAST c = coefficients(f.first(), t, engine);
        if (c != null && c.argSize() == 2 && isRealOrSymbolic(c.arg1())
            && c.arg2().isRealResult()) {
          // Sinc(a t) = Sin(a t)/(a t), and a shift by -c0/a
          return F.Times(F.C1D2, S.Pi, F.Power(c.arg2(), F.CN1),
              F.Plus(F.Sign(F.Subtract(c.arg2(), w)), F.Sign(F.Plus(c.arg2(), w))),
              F.Exp(F.Times(F.CNI, w, c.arg1(), F.Power(c.arg2(), F.CN1))));
        }
      }
      if (f.isAST(S.UnitBox, 2)) {
        IAST c = coefficients(f.first(), t, engine);
        if (c != null && c.argSize() == 2 && isRealOrSymbolic(c.arg1())
            && isRealOrSymbolic(c.arg2())) {
          // UnitBox(c1 t + c0): Sinc(w/(2 c1))/Abs(c1) E^(-I w c0/c1)
          return F.Times(F.Power(F.Abs(c.arg2()), F.CN1),
              F.Sinc(F.Times(F.C1D2, w, F.Power(c.arg2(), F.CN1))),
              F.Exp(F.Times(F.CNI, w, c.arg1(), F.Power(c.arg2(), F.CN1))));
        }
      }
      if (f.isPower() && f.exponent().isMinusOne()) {
        IAST c = coefficients(f.base(), t, engine);
        if (c != null && c.argSize() == 3) {
          IExpr c1 = c.arg2();
          IExpr c2 = c.arg3();
          IExpr c0 = c.arg1();
          IExpr shift = F.C1;
          if (!c1.isZero()) {
            // c0 + c1 t + c2 t^2 = c2 (t + c1/(2 c2))^2 + c0 - c1^2/(4 c2)
            if (!c0.isRealResult() || !c1.isRealResult() || !c2.isRealResult()) {
              return F.NIL;
            }
            c0 = engine.evaluate(
                F.Subtract(c0, F.Times(F.C1D4, F.Sqr(c1), F.Power(c2, F.CN1))));
            shift = F.Exp(F.Times(F.CN1D2, F.CI, w, c1, F.Power(c2, F.CN1)));
          }
          if (c0.isZero()) {
            // a double pole on the real axis
            return F.Times(poleKernel(2, w), F.Power(c2, F.CN1), shift);
          }
          IExpr quotient = engine.evaluate(F.Times(c0, F.Power(c2, F.CN1)));
          if (quotient.isNegativeResult()) {
            // two simple poles on the real axis, with the principal value of the integral:
            // -Pi/(c2 r) Sin(r Abs(w)) for r = Sqrt(-c0/c2)
            IExpr root = F.Sqrt(F.Negate(quotient));
            return F.Times(F.CN1, S.Pi, F.Power(F.Times(c2, root), F.CN1),
                F.Sin(F.Times(root, F.Abs(w))), shift);
          }
          if (!c1.isZero() && !quotient.isPositiveResult()) {
            return F.NIL;
          }
          // 1/(c0 + c2 t^2): Pi/(c2 Sqrt(c0/c2)) E^(-Sqrt(c0/c2) Abs(w))
          return F.Times(S.Pi, F.Power(F.Times(c2, F.Sqrt(quotient)), F.CN1),
              F.Exp(F.Times(F.CN1, F.Sqrt(quotient), F.Abs(w))), shift);
        }
      }
      if (f.isPower() && f.exponent().isInteger() && f.exponent().isNegative()) {
        IAST c = coefficients(f.base(), t, engine);
        int n = f.exponent().negate().toIntDefault();
        if (c != null && c.argSize() == 3 && c.arg2().isZero() && n > 1 && n <= 10) {
          // 1/(c0 + c2 t^2)^n is a derivative of 1/(c0 + c2 t^2) with respect to c0
          IExpr quotient = engine.evaluate(F.Times(c.arg1(), F.Power(c.arg3(), F.CN1)));
          if (isAssumed(F.Less(quotient, F.C0), engine)) {
            // two poles of order n on the real axis
            throw new Divergent();
          }
          if (quotient.isPositiveResult() || !quotient.isNumericFunction(true)) {
            ISymbol c0 = F.Dummy("c0");
            IExpr root = F.Sqrt(F.Times(c0, F.Power(c.arg3(), F.CN1)));
            IExpr simple = F.Times(S.Pi, F.Power(F.Times(c.arg3(), root), F.CN1),
                F.Exp(F.Times(F.CN1, root, F.Abs(w))));
            IExpr derivative = engine.evaluate(F.D(simple, F.list(c0, F.ZZ(n - 1))));
            return F.Times(F.Power(F.CN1, F.ZZ(n - 1)),
                F.Power(F.Factorial(F.ZZ(n - 1)), F.CN1), F.subst(derivative, c0, c.arg1()));
          }
        }
        if (c != null && c.argSize() == 2 && n > 0 && n <= 20) {
          // (c0 + c1 t)^(-n) = c1^(-n) (t - pole)^(-n)
          IExpr pole = engine
              .evaluate(F.Expand(F.Times(F.CN1, c.arg1(), F.Power(c.arg2(), F.CN1))));
          return F.Times(poleKernel(n, w, poleSign(pole, w, engine)),
              F.Power(c.arg2(), F.ZZ(-n)), F.Exp(F.Times(F.CI, w, pole)));
        }
      }
      if (f.has(x -> x.isSin() || x.isCos(), true)) {
        IExpr exponential = engine.evaluate(F.Expand(F.TrigToExp(f)));
        if (!exponential.equals(f) && !exponential.has(x -> x.isSin() || x.isCos(), true)) {
          return kernel(exponential, t, w, engine, depth + 1);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, FourierOptions.defaults());
    }
  }

  /**
   * <code>InverseFourierCosTransform(g, w, t)</code> and
   * <code>InverseFourierSinTransform(g, w, t)</code> - the inverse cosine and sine transforms.
   * With the default parameters a transform is its own inverse; with
   * <code>FourierParameters -&gt; {a, b}</code> the inverse is
   * <code>2 Sqrt(Abs(b)/(2 Pi)^(1+a)) Sqrt(Pi/2)</code> times the default transform at
   * <code>b t</code>.
   */
  private static final class InverseFourierCosSin extends AbstractFunctionEvaluator {

    private final IBuiltInSymbol forward;

    InverseFourierCosSin(IBuiltInSymbol forward) {
      this.forward = forward;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList()) {
        return ast.arg1().mapThread(ast, 1);
      }
      if (ast.arg2().isList()) {
        return FourierOptions.severalVariables(ast, engine);
      }
      final FourierOptions options = FourierOptions.of(ast);
      if (options == null) {
        return F.NIL;
      }
      IExpr assuming = options.underAssumptions(ast, engine);
      if (assuming != null) {
        return assuming;
      }
      IExpr transform = engine.evaluate(F.ternaryAST3(forward, ast.arg1(), ast.arg2(), ast.arg3()));
      if (transform.isAST(forward)) {
        return F.NIL;
      }
      return options.isDefault() ? transform
          : FourierOptions.scaled(transform, ast.arg3(), options.a, options.b, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, FourierOptions.defaults());
    }
  }

  // ---------------------------------------------------------------------------------------------
  // Mellin transform

  /**
   * <code>MellinTransform(f, x, s)</code> - <code>Integrate(x^(s-1) f, {x, 0, Infinity})</code>.
   */
  private static final class MellinTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList()) {
        return ast.arg1().mapThread(ast, 1);
      }
      final IExpr f = ast.arg1();
      final IExpr x = ast.arg2();
      final IExpr s = ast.arg3();
      if (!x.isSymbol()) {
        return F.NIL;
      }
      IExpr result = mellin(f, x, s, engine, 0);
      if (result.isNIL()) {
        result = closedIntegral(F.Integrate(F.Times(F.Power(x, F.Subtract(s, F.C1)), f),
            F.list(x, F.C0, F.CInfinity)), engine);
      }
      return result;
    }

    private static @AllowNIL IExpr mellin(IExpr f, IExpr x, IExpr s, EvalEngine engine, int depth) {
      if (depth > 20 || f.isFree(x)) {
        // a constant has no Mellin transform
        return F.NIL;
      }
      engine.checkTimeLimit();
      if (f.isPlus()) {
        IASTAppendable sum = F.PlusAlloc(f.argSize());
        for (IExpr term : (IAST) f) {
          IExpr m = mellin(term, x, s, engine, depth + 1);
          if (m.isNIL()) {
            return F.NIL;
          }
          sum.append(m);
        }
        return sum;
      }
      IExpr[] split = splitConstant(f, x);
      if (!split[0].isOne()) {
        IExpr m = mellin(split[1], x, s, engine, depth + 1);
        return m.isNIL() ? F.NIL : F.Times(split[0], m);
      }
      if (f.isTimes()) {
        IAST times = (IAST) f;
        for (int i = 1; i < times.size(); i++) {
          IExpr factor = times.get(i);
          IExpr exponent = factor.equals(x) ? F.C1
              : factor.isPower() && factor.base().equals(x) && factor.exponent().isFree(x)
                  ? factor.exponent()
                  : F.NIL;
          if (exponent.isPresent()) {
            // x^a f: the transform of f at s + a
            IExpr m = mellin(times.removeAtCopy(i).oneIdentity1(), x, s, engine, depth + 1);
            return m.isNIL() ? F.NIL : F.subst(m, s, F.Plus(s, exponent));
          }
        }
        return F.NIL;
      }
      if (f.isExp()) {
        // E^(-c x^p): Gamma(s/p)/(|p| c^(s/p))
        IExpr[] parts = splitConstant(f.exponent(), x);
        IExpr p = power(parts[1], x);
        if (p.isPresent()) {
          IExpr c = F.Negate(parts[0]);
          IExpr sp = F.Times(s, F.Power(p, F.CN1));
          IExpr absP = p.isNegative() ? p.negate() : p;
          return F.Times(F.Gamma(sp), F.Power(F.Times(absP, F.Power(c, sp)), F.CN1));
        }
        return F.NIL;
      }
      if (f.isSin() || f.isCos()) {
        // Sin(a x), Cos(a x): Gamma(s) Sin(Pi s/2)/a^s, Gamma(s) Cos(Pi s/2)/a^s
        IAST c = coefficients(f.first(), x, engine);
        if (c != null && c.argSize() == 2 && c.arg1().isZero()) {
          IExpr trig = f.isSin() ? F.Sin(F.Times(F.C1D2, S.Pi, s)) : F.Cos(F.Times(F.C1D2, S.Pi, s));
          return F.Times(F.Gamma(s), trig, F.Power(c.arg2(), F.Negate(s)));
        }
        return F.NIL;
      }
      if (f.isPower() && f.exponent().isFree(x)) {
        // (c0 + c1 x^p)^-v: c0^-v (c1/c0)^(-s/p) Gamma(s/p) Gamma(v - s/p)/(p Gamma(v))
        IExpr base = f.base();
        if (base.isPlus() && base.argSize() == 2) {
          IExpr[] parts = splitConstant(base.second(), x);
          IExpr c0 = base.first();
          IExpr p = power(parts[1], x);
          if (c0.isFree(x) && p.isPresent()) {
            IExpr v = F.Negate(f.exponent());
            IExpr sp = F.Times(s, F.Power(p, F.CN1));
            IExpr gammas = v.isOne() ? F.Times(S.Pi, F.Csc(F.Times(S.Pi, sp)))
                : F.Times(F.Gamma(sp), F.Gamma(F.Subtract(v, sp)), F.Power(F.Gamma(v), F.CN1));
            return F.Times(F.Power(c0, F.Negate(v)),
                F.Power(F.Times(parts[0], F.Power(c0, F.CN1)), F.Negate(sp)), gammas,
                F.Power(p, F.CN1));
          }
        }
      }
      return F.NIL;
    }

    /** <code>p</code> if <code>e</code> is <code>x</code> or <code>x^p</code>, else NIL. */
    private static @AllowNIL IExpr power(IExpr e, IExpr x) {
      if (e.equals(x)) {
        return F.C1;
      }
      if (e.isPower() && e.base().equals(x) && e.exponent().isFree(x)) {
        return e.exponent();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }
  }

  /**
   * <code>InverseMellinTransform(g, s, x)</code> - the function whose Mellin transform is
   * <code>g</code>, from the reversed table: <code>Gamma(s)</code>, <code>c^-s Gamma(s)</code>,
   * <code>Gamma(s + a)</code>, <code>Gamma(s/2)</code>, <code>Pi Csc(Pi s)</code>,
   * <code>Beta(s, a - s)</code>, <code>Gamma(s) Sin(Pi s/2)</code> and
   * <code>Gamma(s) Cos(Pi s/2)</code>, with constant factors and sums.
   */
  private static final class InverseMellinTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList()) {
        return ast.arg1().mapThread(ast, 1);
      }
      final IExpr g = ast.arg1();
      final IExpr s = ast.arg2();
      final IExpr x = ast.arg3();
      if (!s.isSymbol()) {
        return F.NIL;
      }
      return inverse(engine.evaluate(g), s, x, engine, 0);
    }

    private static @AllowNIL IExpr inverse(IExpr g, IExpr s, IExpr x, EvalEngine engine, int depth) {
      if (depth > 20 || g.isFree(s)) {
        return F.NIL;
      }
      if (g.isPlus()) {
        IASTAppendable sum = F.PlusAlloc(g.argSize());
        for (IExpr term : (IAST) g) {
          IExpr f = inverse(term, s, x, engine, depth + 1);
          if (f.isNIL()) {
            return F.NIL;
          }
          sum.append(f);
        }
        return sum;
      }
      IExpr[] split = splitConstant(g, s);
      if (!split[0].isOne()) {
        IExpr f = inverse(split[1], s, x, engine, depth + 1);
        return f.isNIL() ? F.NIL : F.Times(split[0], f);
      }
      // the factors of the remaining product; a factor c^(a + b s) is c^a (c^-b)^-s
      IAST factors = g.isTimes() ? (IAST) g : F.list(g);
      IExpr scale = F.C1;
      IExpr constant = F.C1;
      IASTAppendable rest = F.TimesAlloc(factors.argSize());
      for (IExpr factor : factors) {
        if (scale.isOne() && factor.isPower() && factor.base().isFree(s)) {
          IAST c = coefficients(factor.exponent(), s, engine);
          if (c != null && c.argSize() == 2 && !c.arg2().isZero()) {
            IExpr base = engine.evaluate(F.Power(factor.base(), F.Negate(c.arg2())));
            // f(c x) has a transform for a positive c only; a symbolic c is taken as positive
            if (!base.isNumericFunction(true) || base.isPositiveResult()) {
              constant = F.Power(factor.base(), c.arg1());
              scale = base;
              continue;
            }
          }
        }
        rest.append(factor);
      }
      IExpr h = rest.oneIdentity1();
      IExpr f = table(h, s, x, engine);
      if (f.isNIL()) {
        f = linearArgument(h, s, x, engine, depth);
        if (f.isNIL()) {
          return F.NIL;
        }
      }
      // c^-s M(s) is the transform of f(c x)
      f = scale.isOne() ? f : F.subst(f, x, F.Times(scale, x));
      return constant.isOne() ? f : F.Times(constant, f);
    }

    /**
     * <code>H(b s + a)</code> where <code>H(t)</code> is the transform of <code>h(x)</code> is the
     * transform of <code>x^(a/b) h(x^(1/b))/|b|</code>. The linear form is taken from the first
     * argument of a <code>Gamma</code>, <code>Beta</code> or trigonometric function which isn't
     * <code>s</code> itself.
     */
    private static @AllowNIL IExpr linearArgument(IExpr h, IExpr s, IExpr x, EvalEngine engine,
        int depth) {
      IAST form = linearForm(h, s, engine);
      if (form == null) {
        return F.NIL;
      }
      IExpr a = form.arg1();
      IExpr b = form.arg2();
      if (!b.isRational() || (a.isZero() && b.isOne())) {
        return F.NIL;
      }
      ISymbol t = F.Dummy("t");
      // s == (t - a)/b, the arguments expanded so that the table sees t
      IExpr ht = F.subst(h, s, F.Divide(F.Subtract(t, a), b));
      ht = engine.evaluate(ht.replaceAll(e -> e.isAST() && e.argSize() > 0 && e.head().isBuiltInSymbol()
          && !e.isPlus() && !e.isTimes() && !e.isPower() && !e.first().isFree(t)
              ? ((IAST) e).setAtCopy(1, F.Expand(e.first()))
              : F.NIL));
      IExpr inner = inverse(ht, t, x, engine, depth + 1);
      if (inner.isNIL()) {
        return F.NIL;
      }
      IExpr f = F.Times(F.Power(F.Abs(b), F.CN1), F.Power(x, F.Divide(a, b)),
          F.subst(inner, x, F.Power(x, F.Power(b, F.CN1))));
      f = engine.evaluate(f);
      if (b.isInteger() && !b.isOne()) {
        // x^(1/b) leaves nested fractions such as (1 + 1/x)^-3/x
        IExpr r = engine.evaluate(F.Together(f));
        if (engine.evaluate(F.Numerator(r)).isPolynomial(F.list(x))
            && engine.evaluate(F.Denominator(r)).isPolynomial(F.list(x))) {
          return engine.evaluate(F.Factor(r));
        }
        return r;
      }
      return f;
    }

    /** The coefficients <code>{a, b}</code> of the first argument <code>b s + a</code>. */
    private static IAST linearForm(IExpr h, IExpr s, EvalEngine engine) {
      if (!h.isAST()) {
        return null;
      }
      IAST ast = (IAST) h;
      if (ast.isAST(S.Gamma, 2) || ast.isAST(S.Beta, 3) || ast.isAST(S.Csc, 2)
          || ast.isAST(S.Sec, 2) || ast.isAST(S.Sin, 2) || ast.isAST(S.Cos, 2)) {
        IExpr argument = ast.first();
        if (!argument.equals(s) && !argument.isFree(s)) {
          IAST c = coefficients(argument, s, engine);
          if (c != null && c.argSize() == 2 && !c.arg2().isZero()) {
            if (ast.isAST(S.Gamma, 2) || ast.isAST(S.Beta, 3)) {
              return c;
            }
            // Csc(Pi (b s + a)) and friends: the form inside the factor Pi
            IExpr a = engine.evaluate(F.Divide(c.arg1(), S.Pi));
            IExpr b = engine.evaluate(F.Divide(c.arg2(), S.Pi));
            return b.isRational() ? F.list(a, b) : null;
          }
        }
        return null;
      }
      if (ast.isTimes() || ast.isPlus()) {
        for (IExpr arg : ast) {
          IAST c = linearForm(arg, s, engine);
          if (c != null) {
            return c;
          }
        }
      }
      return null;
    }

    private static @AllowNIL IExpr table(IExpr h, IExpr s, IExpr x, EvalEngine engine) {
      if (h.isAST(S.Gamma, 2)) {
        IAST c = coefficients(h.first(), s, engine);
        if (c != null && c.argSize() == 2) {
          // Gamma(s/p + a): |p| x^(a p) E^(-x^p)
          IExpr p = engine.evaluate(F.Power(c.arg2(), F.CN1));
          IExpr a = c.arg1();
          return F.Times(p.isNegative() ? p.negate() : p, F.Power(x, F.Times(a, p)),
              F.Exp(F.Negate(F.Power(x, p))));
        }
        return F.NIL;
      }
      if (h.isTimes() && h.argSize() == 2 && h.first().isAST(S.Gamma, 2)
          && h.second().isAST(S.Gamma, 2)) {
        // Gamma(s) Gamma(a - s): Gamma(a) (1 + x)^-a
        IExpr first = h.first().first();
        IExpr second = h.second().first();
        IExpr a = engine.evaluate(F.Plus(first, second));
        if (a.isFree(s) && (first.equals(s) || second.equals(s))) {
          return F.Times(F.Gamma(a), F.Power(F.Plus(F.C1, x), F.Negate(a)));
        }
      }
      if (h.isAST(S.Beta, 3)) {
        // Beta(s, a - s): (1 + x)^-a
        IExpr a = engine.evaluate(F.Plus(h.first(), h.second()));
        if (h.first().equals(s) && a.isFree(s)) {
          return F.Power(F.Plus(F.C1, x), F.Negate(a));
        }
        return F.NIL;
      }
      if (h.equals(F.Times(S.Pi, F.Csc(F.Times(S.Pi, s))))
          || h.equals(engine.evaluate(F.Times(S.Pi, F.Csc(F.Times(S.Pi, s)))))) {
        return F.Power(F.Plus(F.C1, x), F.CN1);
      }
      if (h.isAST(S.Csc, 2) && h.first().equals(engine.evaluate(F.Times(S.Pi, s)))) {
        return F.Times(F.Power(S.Pi, F.CN1), F.Power(F.Plus(F.C1, x), F.CN1));
      }
      if (h.isTimes() && h.argSize() == 2 && h.first().isAST(S.Gamma, 2)
          && h.first().first().equals(s)) {
        // Gamma(s) Sin(Pi s/2) and Gamma(s) Cos(Pi s/2): Sin(x) and Cos(x)
        IExpr trig = h.second();
        IExpr half = engine.evaluate(F.Times(F.C1D2, S.Pi, s));
        if (trig.isSin() && trig.first().equals(half)) {
          return F.Sin(x);
        }
        if (trig.isCos() && trig.first().equals(half)) {
          return F.Cos(x);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }
  }

  // ---------------------------------------------------------------------------------------------
  // discrete transforms

  /**
   * <code>ListZTransform({a0, a1, ...}, z)</code> - <code>Sum(a_k z^-k)</code>;
   * <code>ListZTransform(list, z, n)</code> - <code>Sum(a_k z^-(k+n))</code>.
   */
  private static final class ListZTransform extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      IAST list = (IAST) ast.arg1();
      if (list.isEmpty()) {
        return F.CEmptyList;
      }
      int shift = 0;
      if (ast.isAST3()) {
        shift = ast.arg3().toIntDefault();
        if (shift == Integer.MIN_VALUE) {
          return F.NIL;
        }
      }
      IASTAppendable sum = F.PlusAlloc(list.argSize());
      for (int k = 0; k < list.argSize(); k++) {
        sum.append(F.Times(list.get(k + 1), F.Power(ast.arg2(), F.ZZ(-k - shift))));
      }
      return sum;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * <code>DiscreteConvolve(f, g, n, m)</code> - <code>Sum(f(k) g(m - k), {k, -Infinity, Infinity})</code>
   * where <code>f(k)</code> is <code>f</code> with <code>n</code> replaced by <code>k</code>. Two
   * sequences which vanish for negative <code>n</code> (a factor <code>UnitStep(n)</code>) give
   * <code>Piecewise({{Sum(f(k) g(m - k), {k, 0, m}), m >= 0}}, 0)</code>.
   */
  private static final class DiscreteConvolve extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr f = ast.arg1();
      final IExpr g = ast.arg2();
      final IExpr n = ast.arg3();
      final IExpr m = ast.arg4();
      if (!n.isSymbol()) {
        return F.NIL;
      }
      if (f.isZero() || g.isZero()) {
        return F.C0;
      }
      IExpr shifted = convolveDeltas(f, g, n, m, engine);
      if (shifted.isNIL()) {
        shifted = convolveDeltas(g, f, n, m, engine);
      }
      if (shifted.isPresent()) {
        return shifted;
      }
      ISymbol k = F.Dummy("k");
      IExpr causalF = withoutUnitStep(f, n);
      IExpr causalG = withoutUnitStep(g, n);
      IExpr sum;
      if (causalF.isPresent() && causalG.isPresent()) {
        // the sum for m >= 0, and 0 for negative m
        IExpr partial = engine.evalQuiet(F.Sum(F.Times(F.subst(causalF, n, k),
            F.subst(causalG, n, F.Subtract(m, k))), F.list(k, F.C0, m)));
        if (partial.has(x -> x == S.Sum, true)) {
          return F.NIL;
        }
        IExpr expanded = engine.evalQuiet(F.Expand(partial));
        if (expanded.leafCount() < partial.leafCount()) {
          partial = expanded;
        }
        return F.Piecewise(F.list(F.list(partial, F.GreaterEqual(m, F.C0))), F.C0);
      } else {
        sum = F.Sum(F.Times(F.subst(f, n, k), F.subst(g, n, F.Subtract(m, k))),
            F.list(k, F.CNInfinity, F.CInfinity));
      }
      IExpr result = engine.evalQuiet(sum);
      return result.has(x -> x == S.Sum, true) ? F.NIL : result;
    }

    /**
     * A <code>DiscreteDelta</code> shifts the other sequence, so a sum of them gives the sum of the
     * shifted sequences.
     *
     * @return {@link F#NIL} if a term of <code>deltas</code> is no multiple of a delta
     */
    private static @AllowNIL IExpr convolveDeltas(IExpr deltas, IExpr sequence, IExpr n, IExpr m,
        EvalEngine engine) {
      final IAST terms = deltas.isPlus() ? (IAST) deltas : F.Plus(deltas);
      final IASTAppendable result = F.PlusAlloc(terms.argSize());
      for (IExpr term : terms) {
        final IExpr shift = deltaShift(term, n, engine);
        if (shift.isNIL()) {
          return F.NIL;
        }
        if (!isNoInteger(shift, engine)) {
          result.append(F.Times(splitConstant(term, n)[0],
              F.subst(sequence, n, F.Subtract(m, shift))));
        }
      }
      return result;
    }

    /** Whether <code>shift</code> is known to be no integer: then no term of the sum is reached. */
    private static boolean isNoInteger(IExpr shift, EvalEngine engine) {
      return shift.isInexactNumber() ? !shift.isNumIntValue()
          : engine.evaluate(F.Element(shift, S.Integers)).isFalse();
    }

    /** <code>c</code> if the sequence is a constant times <code>DiscreteDelta(n - c)</code>. */
    private static @AllowNIL IExpr deltaShift(IExpr f, IExpr n, EvalEngine engine) {
      IExpr rest = splitConstant(f, n)[1];
      IExpr zero = rest.isAST(S.DiscreteDelta, 2) || rest.isAST(S.KroneckerDelta, 2) ? rest.first()
          : rest.isAST(S.KroneckerDelta, 3)
              ? engine.evaluate(F.Subtract(rest.first(), rest.second()))
              : F.NIL;
      if (zero.isPresent()) {
        IAST c = coefficients(zero, n, engine);
        if (c != null && c.argSize() == 2 && c.arg2().isMinusOne()) {
          return c.arg1();
        }
        if (c != null && c.argSize() == 2 && c.arg2().isOne()) {
          return F.Negate(c.arg1());
        }
      }
      return F.NIL;
    }

    /** The sequence without its factor <code>UnitStep(n)</code>, or NIL if it has none. */
    private static @AllowNIL IExpr withoutUnitStep(IExpr f, IExpr n) {
      if (f.isAST(S.UnitStep, 2) && f.first().equals(n)) {
        return F.C1;
      }
      if (f.isTimes()) {
        IAST times = (IAST) f;
        for (int i = 1; i < times.size(); i++) {
          if (times.get(i).isAST(S.UnitStep, 2) && times.get(i).first().equals(n)) {
            return times.removeAtCopy(i).oneIdentity1();
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_4_4;
    }
  }

  // ---------------------------------------------------------------------------------------------
  // fractional derivatives

  /**
   * <code>CaputoD(f, {x, a})</code> - the Caputo fractional derivative of order <code>a</code>;
   * <code>FractionalD(f, {x, a})</code> - the Riemann-Liouville fractional derivative. Both act
   * term by term: <code>x^p</code> gives <code>Gamma(p+1)/Gamma(p+1-a) x^(p-a)</code> -
   * <code>CaputoD</code> of a power with a nonnegative integer exponent below
   * <code>Ceiling(a)</code> is <code>0</code> - and <code>E^(c x)</code> gives a
   * <code>MittagLefflerE</code> function. An integer order is the ordinary derivative.
   */
  private static final class FractionalDerivative extends AbstractFunctionEvaluator {

    private final boolean caputo;

    FractionalDerivative(boolean caputo) {
      this.caputo = caputo;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg2().isList2() || !ast.arg2().first().isSymbol()) {
        return F.NIL;
      }
      final IExpr x = ast.arg2().first();
      final IExpr a = ast.arg2().second();
      if (a.isInteger() && !a.isNegative()) {
        return F.D(ast.arg1(), F.list(x, a));
      }
      if (caputo && !(a.isReal() && a.isPositive())) {
        return F.NIL;
      }
      return derivative(ast.arg1(), x, a, engine, 0);
    }

    private @AllowNIL IExpr derivative(IExpr f, IExpr x, IExpr a, EvalEngine engine, int depth) {
      if (depth > 20) {
        return F.NIL;
      }
      engine.checkTimeLimit();
      if (f.isPlus()) {
        IASTAppendable sum = F.PlusAlloc(f.argSize());
        for (IExpr term : (IAST) f) {
          IExpr d = derivative(term, x, a, engine, depth + 1);
          if (d.isNIL()) {
            return F.NIL;
          }
          sum.append(d);
        }
        return sum;
      }
      if (f.isFree(x)) {
        // a constant is x^0
        return caputo ? F.C0 : F.Times(f, power(F.C0, x, a));
      }
      IExpr[] split = splitConstant(f, x);
      if (!split[0].isOne()) {
        IExpr d = derivative(split[1], x, a, engine, depth + 1);
        return d.isNIL() ? F.NIL : F.Times(split[0], d);
      }
      if (f.equals(x)) {
        return powerTerm(F.C1, x, a);
      }
      if (f.isPower() && f.base().equals(x) && f.exponent().isNumber()) {
        return powerTerm(f.exponent(), x, a);
      }
      if (f.isExp()) {
        IAST c = coefficients(f.exponent(), x, engine);
        if (c != null && c.argSize() == 2 && c.arg1().isZero()) {
          // E^(c x): c^n x^(n-a) MittagLefflerE(1, n-a+1, c x), n = Ceiling(a) for CaputoD and
          // 0 for FractionalD
          IExpr cx = F.Times(c.arg2(), x);
          IExpr n = caputo ? F.Ceiling(a) : F.C0;
          IExpr order = F.Subtract(n, a);
          return F.Times(F.Power(c.arg2(), n), F.Power(x, order),
              F.ternaryAST3(S.MittagLefflerE, F.C1, F.Plus(order, F.C1), cx));
        }
      }
      return F.NIL;
    }

    /** The derivative of <code>x^p</code>. */
    private IExpr powerTerm(IExpr p, IExpr x, IExpr a) {
      if (caputo && p.isInteger() && !p.isNegative()) {
        IExpr ceiling = EvalEngine.get().evaluate(F.Ceiling(a));
        if (p.lessThan(ceiling).isTrue()) {
          return F.C0;
        }
      }
      return power(p, x, a);
    }

    /** <code>Gamma(p+1)/Gamma(p+1-a) x^(p-a)</code>. */
    private static IExpr power(IExpr p, IExpr x, IExpr a) {
      return F.Times(F.Gamma(F.Plus(p, F.C1)), F.Power(F.Gamma(F.Subtract(F.Plus(p, F.C1), a)),
          F.CN1), F.Power(x, F.Subtract(p, a)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private IntegralTransformFunctions() {}
}
