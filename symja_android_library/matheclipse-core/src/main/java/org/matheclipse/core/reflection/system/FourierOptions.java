package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The options <code>f(expr, t, w, options)</code> of the Fourier transforms: the
 * <code>FourierParameters -&gt; {a, b}</code> and the <code>Assumptions</code>. The other options
 * are accepted and have no influence on a symbolic result.
 */
public final class FourierOptions {
  /** <code>{0, 1}</code> by default */
  public final IExpr a;
  public final IExpr b;
  /** {@link F#NIL} if the option isn't given */
  private final IExpr assumptions;

  private FourierOptions(IExpr a, IExpr b, IExpr assumptions) {
    this.a = a;
    this.b = b;
    this.assumptions = assumptions;
  }

  /** The options with their default values. */
  public static IAST defaults() {
    return F.List(F.Rule(S.AccuracyGoal, F.CInfinity),
        F.RuleDelayed(S.Assumptions, S.$Assumptions),
        F.Rule(S.FourierParameters, F.List(F.C0, F.C1)), F.Rule(S.GenerateConditions, S.False),
        F.Rule(S.Method, S.Automatic), F.RuleDelayed(S.PerformanceGoal, S.$PerformanceGoal),
        F.Rule(S.PrecisionGoal, S.Automatic), F.Rule(S.WorkingPrecision, S.Automatic));
  }

  /**
   * The options behind the third argument of <code>ast</code>.
   *
   * @return <code>null</code> if there is an argument which is no option of a Fourier transform
   */
  public static FourierOptions of(IAST ast) {
    IExpr a = F.C0;
    IExpr b = F.C1;
    IExpr assumptions = F.NIL;
    final IAST known = defaults();
    for (int i = ast.argSize(); i > 3; i--) {
      // the first of two rules for an option counts
      IExpr option = ast.get(i);
      if (!option.isRuleAST() || !known.exists(rule -> rule.first().equals(option.first()))) {
        if (option.isRuleAST()) {
          Errors.printUnknownOption(ast.topHead(), option, ast, EvalEngine.get());
        }
        return null;
      }
      if (option.first() == S.FourierParameters) {
        if (!option.second().isList2()) {
          return null;
        }
        a = option.second().first();
        b = option.second().second();
      } else if (option.first() == S.Assumptions) {
        assumptions = option.second();
      }
    }
    return new FourierOptions(a, b, assumptions);
  }

  /** Test for <code>FourierParameters -&gt; {0, 1}</code>. */
  public boolean isDefault() {
    return a.isZero() && b.isOne();
  }

  /**
   * The transform under the assumptions of the option.
   *
   * @return {@link F#NIL} if there is no result, <code>null</code> if there is no option
   *         <code>Assumptions</code>
   */
  public IExpr underAssumptions(IAST ast, EvalEngine engine) {
    return assumptions.isNIL() ? null : assuming(assumptions, ast, engine);
  }

  /**
   * The transform <code>ast</code> without its option <code>Assumptions</code>, under the
   * <code>assumptions</code>.
   *
   * @return {@link F#NIL} if there is no result
   */
  static @AllowNIL IExpr assuming(IExpr assumptions, IAST ast, EvalEngine engine) {
    int position = ast.indexOf(x -> x.isRuleAST() && x.first() == S.Assumptions);
    IAST rest = ast;
    while (position > 0) {
      rest = rest.removeAtCopy(position);
      position = rest.indexOf(x -> x.isRuleAST() && x.first() == S.Assumptions);
    }
    IExpr transform = engine.evaluate(F.binaryAST2(S.Assuming, assumptions, rest));
    return transform.isFree(ast.head(), true) ? transform : F.NIL;
  }

  /**
   * <code>FourierTransform(f, {x, y, ...}, {u, v, ...})</code>, the transforms in one variable after
   * the other. A frequency with the name of a variable which is still to be transformed is
   * replaced by a new symbol until the last transform.
   *
   * @return {@link F#NIL} if one of the transforms isn't known
   */
  public static @AllowNIL IExpr severalVariables(IAST ast, EvalEngine engine) {
    final IExpr variables = ast.arg2();
    final IExpr frequencies = ast.arg3();
    if (!variables.isList() || !frequencies.isList()
        || variables.argSize() != frequencies.argSize() || variables.argSize() == 0) {
      return F.NIL;
    }
    final IASTAppendable names = F.ListAlloc(variables.argSize());
    IExpr f = ast.arg1();
    for (int i = 1; i <= variables.argSize(); i++) {
      engine.checkTimeLimit();
      IExpr frequency = frequencies.getAt(i);
      for (int j = i + 1; j <= variables.argSize(); j++) {
        if (!frequency.isFree(variables.getAt(j))) {
          final ISymbol dummy = F.Dummy("w" + i);
          names.append(F.Rule(dummy, frequency));
          frequency = dummy;
          break;
        }
      }
      f = engine.evaluate(
          ast.setAtCopy(1, f).setAtCopy(2, variables.getAt(i)).setAtCopy(3, frequency));
      if (!f.isFree(ast.head(), true)) {
        return F.NIL;
      }
    }
    return names.isEmpty() ? f : engine.evaluate(F.subst(f, names));
  }

  /**
   * The cosine or sine transform <code>head</code> with the parameters <code>{a, b}</code>:
   * <code>2 Sqrt(Abs(b)/(2 Pi)^(1-a)) Integrate(f(t) Cos(b w t), {t, 0, Infinity})</code>, a
   * multiple of the default transform at <code>b w</code>.
   *
   * @return {@link F#NIL} if the options are the default ones or not valid, or if there is no result
   */
  static @AllowNIL IExpr cosineSineTransform(IAST ast, IBuiltInSymbol head, EvalEngine engine) {
    if (ast.arg1().isList()) {
      return ast.arg1().mapThread(ast, 1);
    }
    if (ast.arg2().isList()) {
      return severalVariables(ast, engine);
    }
    final FourierOptions options = of(ast);
    if (options == null || ast.argSize() == 3) {
      return F.NIL;
    }
    IExpr assuming = options.underAssumptions(ast, engine);
    if (assuming != null) {
      return assuming;
    }
    IExpr transform = engine.evaluate(F.ternaryAST3(head, ast.arg1(), ast.arg2(), ast.arg3()));
    if (transform.isAST(head) || options.isDefault()) {
      return transform.isAST(head) ? F.NIL : transform;
    }
    return scaled(transform, ast.arg3(), F.Negate(options.a), options.b, engine);
  }

  /**
   * <code>2 Sqrt(Abs(b)/(2 Pi)^(1+a)) Sqrt(Pi/2)</code> times the default transform at
   * <code>b x</code>.
   */
  public static IExpr scaled(IExpr transform, IExpr x, IExpr a, IExpr b, EvalEngine engine) {
    // 2^e and Pi^e as separate factors, so that a Sqrt(Pi) of the transform cancels
    IExpr e = F.Times(F.CN1D2, a);
    return engine.evaluate(F.Times(F.Sqrt(F.Abs(b)), F.Power(F.C2, e), F.Power(S.Pi, e),
        F.subst(transform, x, F.Times(b, x))));
  }
}
