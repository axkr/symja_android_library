package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

public class FourierCosTransform extends AbstractFunctionEvaluator {

  public FourierCosTransform() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() > 3 || ast.arg1().isList() || ast.arg2().isList()) {
      return FourierOptions.cosineSineTransform(ast, S.FourierCosTransform, engine);
    }
    IExpr f = ast.arg1();
    IExpr t = ast.arg2();
    IExpr omega = ast.arg3();

    IExpr result = linear(f, t, omega, S.FourierCosTransform, engine);
    if (result.isPresent()) {
      return result;
    }
    // Try lookup table before falling back to integration
    result = lookupFCT(f, t, omega, engine);
    if (result.isPresent()) {
      return result;
    }

    return halfLineTransform(F.Times(f, F.Cos(F.Times(omega, t))), t, omega, engine);
  }

  /**
   * The transform is linear: a sum is transformed term by term and a factor free of
   * <code>t</code> is pulled out. The sum of the integrals of the terms is much cheaper than the
   * integral of the sum.
   *
   * @param head {@link S#FourierCosTransform} or {@link S#FourierSinTransform}
   * @return {@link F#NIL} if <code>f</code> is neither a sum nor has a constant factor, or if a term
   *         has no transform
   */
  static @AllowNIL IExpr linear(IExpr f, IExpr t, IExpr omega, IBuiltInSymbol head,
      EvalEngine engine) {
    if (f.isFree(t, true) && omega.isVariable()) {
      // the integral doesn't converge, but the transform of a constant is a distribution
      return engine.evaluate(head == S.FourierCosTransform
          ? F.Times(f, F.Sqrt(F.Times(F.C2, S.Pi)), F.DiracDelta(omega))
          : F.Times(f, F.Sqrt(F.Divide(F.C2, S.Pi)), F.Power(omega, F.CN1)));
    }
    if (f.isPlus()) {
      IASTAppendable sum = F.PlusAlloc(f.argSize());
      for (IExpr term : (IAST) f) {
        IExpr transform = engine.evaluate(F.ternaryAST3(head, term, t, omega));
        if (!transform.isFree(x -> x == head, true)) {
          return F.NIL;
        }
        sum.append(transform);
      }
      return engine.evaluate(sum);
    }
    if (f.isTimes()) {
      IASTAppendable constant = F.TimesAlloc(f.argSize());
      IASTAppendable rest = F.TimesAlloc(f.argSize());
      for (IExpr factor : (IAST) f) {
        (factor.isFree(t) ? constant : rest).append(factor);
      }
      if (constant.argSize() > 0 && rest.argSize() > 0) {
        IExpr transform =
            engine.evaluate(F.ternaryAST3(head, rest.oneIdentity1(), t, omega));
        if (!transform.isFree(x -> x == head, true)) {
          return F.NIL;
        }
        return engine.evaluate(F.Times(constant.oneIdentity1(), transform));
      }
    }
    return F.NIL;
  }

  /**
   * <code>Sqrt(2/Pi) * Integrate(integrand, {t, 0, Infinity}, Assumptions -> omega > 0)</code>.
   *
   * @return {@link F#NIL} if the integral cannot be evaluated
   */
  static IExpr halfLineTransform(IExpr integrand, IExpr t, IExpr omega, EvalEngine engine) {
    try {
      IExpr assumptions = F.Rule(S.Assumptions, F.Greater(omega, F.C0));
      IAST integral = //
          F.Times(F.Sqrt(F.Divide(F.C2, S.Pi)), //
              F.Integrate(integrand, //
                  F.List(t, F.C0, F.CInfinity), //
                  assumptions));
      IExpr transform = engine.evaluate(integral);
      if (transform.isFree(x -> x == S.Integrate, true)) {
        return transform;
      }
    } catch (ArgumentTypeException e) {
      if (Config.SHOW_STACKTRACE) {
        e.printStackTrace();
      }
      // Integration failed, return unevaluated
    }
    return F.NIL;
  }

  /** <code>c * Sqrt(Pi/2) * (1 + Sign(difference)) / 2</code>, evaluated. */
  static IExpr halfStep(IExpr c, IExpr difference, EvalEngine engine) {
    return engine.evaluate(
        F.Times(c, F.Sqrt(F.Divide(S.Pi, F.C2)), F.C1D2, F.Plus(F.C1, F.Sign(difference))));
  }

  /**
   * Lookup table for known Fourier cosine transform pairs. Checked before falling back to symbolic
   * integration. Convention: FCT[f] = Sqrt(2/Pi) * Integrate(f(t) * Cos(w*t), {t, 0, Infinity})
   *
   * <p>
   * Supported patterns:
   *
   * <ul>
   * <li>FCT[c * Sin(a*t) / t] = c * Sqrt(Pi/2) * HeavisideTheta(a - w)
   * </ul>
   */
  private IExpr lookupFCT(IExpr f, IExpr t, IExpr omega, EvalEngine engine) {
    // FCT[ c * Sin(a*t) / t ] = c * Sqrt(Pi/2) * (1 + Sign(a-omega)) / 2
    //
    // Derivation: ∫₀^∞ Sin(at)*Cos(wt)/t dt = (π/4)*(1+Sign(a-w)) = (π/2)*HeavisideTheta(a-w)
    // Multiplied by Sqrt(2/Pi): Sqrt(2/Pi)*(π/2)*(1 + Sign(a-w)) / 2 =
    // Sqrt(Pi/2)*(1 + Sign(a-w)) / 2
    IExpr[] match = matchConstTimesTrigOverT(f, t, S.Sin);
    if (match != null) {
      return halfStep(match[0], F.Subtract(match[1], omega), engine);
    }
    return F.NIL;
  }

  /**
   * Tries to match {@code f} against the pattern {@code c * TrigHead(a*t) / t}, where {@code c} and
   * {@code a} are free of {@code t}.
   *
   * @param f the expression to match
   * @param t the integration variable
   * @param trigHead {@link S#Sin} or {@link S#Cos}
   * @return a 2-element array {@code {c, a}} on success, or {@code null} on failure
   */
  static IExpr[] matchConstTimesTrigOverT(IExpr f, IExpr t, IBuiltInSymbol trigHead) {
    if (!f.isTimes()) {
      return null;
    }
    IAST times = (IAST) f;
    boolean foundInvT = false;
    IExpr trigFactor = null;
    IASTAppendable constFactors = F.TimesAlloc(times.size());

    for (int i = 1; i < times.size(); i++) {
      IExpr factor = times.get(i);
      if (!foundInvT && factor.isPower() && factor.base().equals(t)
          && factor.exponent().isMinusOne()) {
        foundInvT = true;
      } else if (trigFactor == null && factor.isAST(trigHead, 2)) {
        trigFactor = factor;
      } else if (factor.isFree(t)) {
        constFactors.append(factor);
      } else {
        return null; // unexpected t-dependent factor — bail out
      }
    }

    if (foundInvT && trigFactor != null) {
      IExpr arg = trigFactor.first();
      IExpr a = linearCoefficientInT(arg, t);
      if (a.isPresent()) {
        return new IExpr[] {constFactors.oneIdentity1(), a};
      }
    }
    return null;
  }

  /**
   * If {@code arg} is of the form {@code a*t} (linear in {@code t} with a constant coefficient),
   * returns the coefficient {@code a}. Returns {@link F#NIL} otherwise.
   *
   * <p>
   * Examples: {@code t} → {@code 1}, {@code 3*t} → {@code 3}, {@code a*t} → {@code a}, {@code t^2}
   * → {@link F#NIL}.
   */
  static IExpr linearCoefficientInT(IExpr arg, IExpr t) {
    if (arg.equals(t)) {
      return F.C1;
    }
    if (arg.isTimes()) {
      IAST times = (IAST) arg;
      IASTAppendable coeff = F.TimesAlloc(times.size());
      boolean foundT = false;
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.equals(t)) {
          foundT = true;
        } else if (factor.isFree(t)) {
          coeff.append(factor);
        } else {
          return F.NIL; // non-linear in t
        }
      }
      if (foundT) {
        return coeff.oneIdentity1();
      }
    }
    return F.NIL;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_3_INFINITY;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, FourierOptions.defaults());
  }
}
