package org.matheclipse.core.eval.util;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * The solutions of <code>Sin(a+b*(c+d*x)^r) == v</code> and <code>Sin(a+b*Log(c+d*x)) == v</code>,
 * also for <code>Cos, Tan, Cot, Sec</code> and <code>Csc</code>, with real numbers and a rational
 * <code>r</code> between <code>-1</code> and <code>1</code>. The argument <code>u</code> of the
 * periodic function takes the values <code>u0+p*C(k)</code>. The root is one of them only if it
 * isn't negative, <code>Sqrt(x) == -Pi</code> has no solution, which restricts <code>C(k)</code>.
 * The argument can also be <code>a+b*g^(c+d*x)</code> with a positive <code>g</code>.
 */
public final class TrigOfRootFamilies {

  private TrigOfRootFamilies() {}

  /**
   * The solutions of <code>f == 0</code>.
   *
   * @param real the variable is real, so that <code>g^x == u</code> has the only solution
   *        <code>Log(u)/Log(g)</code> for positive numbers <code>g, u</code>; otherwise
   *        <code>(Log(u)+2*I*Pi*C(2))/Log(g)</code> for <code>u != 0</code>
   * @return a list of the values <code>ConditionalExpression(value, condition)</code> of the
   *         variable, or {@link F#NIL} if the equation has another form
   */
  public static @AllowNIL IAST solve(IExpr f, IExpr variable, boolean real, EvalEngine engine) {
    final IASTAppendable constants = F.PlusAlloc(4);
    IExpr term = F.NIL;
    for (IExpr x : f.isPlus() ? (IAST) f : F.Plus(f)) {
      if (x.isFree(variable)) {
        constants.append(x);
      } else if (term.isNIL()) {
        term = x;
      } else {
        return F.NIL;
      }
    }
    if (term.isNIL()) {
      return F.NIL;
    }
    IExpr amplitude = F.C1;
    if (term.isTimes() && term.argSize() == 2 && term.first().isFree(variable)) {
      amplitude = term.first();
      term = term.second();
    }
    if (!term.isAST1() || !isTrigFunction(term.head())) {
      return F.NIL;
    }
    final IExpr value =
        engine.evaluate(F.Negate(F.Divide(constants.oneIdentity0(), amplitude)));
    if (!value.isRealResult()) {
      return F.NIL;
    }

    // the argument a+b*g(c+d*x)
    final IExpr[] kernel = new IExpr[] {F.NIL};
    term.first().isFree(x -> {
      if (kernel[0].isNIL() && isKernel(x, variable)) {
        kernel[0] = x;
      }
      return false;
    }, false);
    if (kernel[0].isNIL()) {
      return F.NIL;
    }
    final IExpr w = F.Dummy("w");
    final IExpr inW = F.subst(term.first(), kernel[0], w);
    final IExpr[] outer = inW.isFree(variable) ? inW.linear(w) : null;
    if (outer == null || !outer[0].isRealResult() || !outer[1].isRealResult()
        || outer[1].isZero()) {
      return F.NIL;
    }
    final IExpr branches =
        InverseFunctionExpander.expandPeriodicInverse((IBuiltInSymbol) term.head(), value);
    if (branches.isNIL()) {
      return F.NIL;
    }
    final IAST list = branches.isList() ? (IAST) branches : F.list(branches);
    final IASTAppendable result = F.ListAlloc(list.argSize());
    for (IExpr branch : list) {
      if (!branch.isConditionalExpression() || !branch.second().isAST(S.Element, 3)) {
        return F.NIL;
      }
      final IExpr k = branch.second().first();
      final IExpr t = engine.evaluate(
          F.Expand(F.Divide(F.Subtract(branch.first(), outer[0]), outer[1])));
      final IExpr[] family = t.linear(k);
      if (family == null || !family[0].isRealResult() || !family[1].isRealResult()) {
        // ArcSin(2) isn't real
        return F.NIL;
      }
      final IExpr offset = family[0];
      IExpr period = family[1];
      if (period.isNegativeResult()) {
        // C(k) runs over all integers, so -C(k) is written as C(k)
        period = engine.evaluate(F.Negate(period));
      }
      final IExpr member = F.Plus(offset, F.Times(period, k));
      final IExpr solution = solveKernel(kernel[0], member, offset, period, k, variable,
          real, engine);
      if (solution.isNIL()) {
        return F.NIL;
      }
      if (!result.contains(solution)) {
        result.append(solution);
      }
    }
    return result;
  }

  private static boolean isTrigFunction(IExpr head) {
    return head == S.Sin || head == S.Cos || head == S.Tan || head == S.Cot || head == S.Sec
        || head == S.Csc;
  }

  private static boolean isKernel(IExpr x, IExpr variable) {
    final IExpr argument;
    if (x.isPower() && x.exponent().isFraction() && ((IRational) x.exponent()).abs().isLT(F.C1)) {
      argument = x.base();
    } else if (x.isLog()) {
      argument = x.first();
    } else if (isExponential(x, variable)) {
      argument = x.exponent();
    } else {
      return false;
    }
    final IExpr[] linear = argument.isFree(variable) ? null : argument.linear(variable);
    return linear != null && linear[0].isRealResult() && linear[1].isRealResult()
        && !linear[1].isZero();
  }

  private static boolean isExponential(IExpr x, IExpr variable) {
    return x.isPower() && x.base().isFree(variable) && x.base().isPositiveResult()
        && !x.base().isOne();
  }

  /** The solution of <code>kernel == member</code> with the condition for the integer. */
  private static @AllowNIL IExpr solveKernel(IExpr kernel, IExpr member, IExpr offset,
      IExpr period, IExpr k, IExpr variable, boolean real, EvalEngine engine) {
    IExpr condition = F.Element(k, S.Integers);
    final boolean exponential = isExponential(kernel, variable);
    final IExpr argument;
    if (kernel.isLog()) {
      argument = F.Exp(member);
    } else {
      // offset+period*k >= 0, or > 0 for a negative exponent
      final IExpr quotient = engine.evaluate(F.Divide(F.Negate(offset), period));
      if (exponential && !real) {
        final IExpr turn = F.C(k.first().toIntDefault(1) + 1);
        condition = F.And(condition, F.Element(turn, S.Integers));
        if (quotient.isInteger()) {
          // g^x is never 0
          condition = F.And(condition, F.Unequal(k, quotient));
        }
        final IExpr[] linear = kernel.exponent().linear(variable);
        final IExpr power = F.Divide(F.Plus(F.Log(member), F.Times(F.C2, F.CI, S.Pi, turn)),
            F.Log(kernel.base()));
        return engine.evaluate(F.ConditionalExpression(
            F.Divide(F.Subtract(power, linear[0]), linear[1]), condition));
      }
      final IExpr lowest = engine.evaluate(exponential || kernel.exponent().isNegative()
          ? F.Plus(F.Floor(quotient), F.C1)
          : F.Ceiling(quotient));
      if (!(lowest instanceof IInteger)) {
        return F.NIL;
      }
      condition = F.And(condition, F.GreaterEqual(k, lowest));
      argument = exponential ? F.Divide(F.Log(member), F.Log(kernel.base()))
          : F.Power(member, kernel.exponent().inverse());
    }
    final IExpr[] linear = (kernel.isLog() ? kernel.first()
        : exponential ? kernel.exponent() : kernel.base()).linear(variable);
    return engine.evaluate(F.ConditionalExpression(
        F.Divide(F.Subtract(argument, linear[0]), linear[1]), condition));
  }
}
