package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <pre>
 * ImplicitD(f == g, y, x)
 *
 * ImplicitD(f == g, y, {x, n})
 *
 * ImplicitD({f1 == g1, f2 == g2, ...}, {y1, y2, ...}, x)
 * </pre>
 *
 * <blockquote>
 * <p>
 * the derivative of the function <code>y(x)</code> defined implicitly by the equation, or the
 * <code>n</code>-th derivative for a positive integer <code>n</code>.
 * </p>
 * </blockquote>
 *
 * <p>
 * With <code>F = f - g</code> the first derivative is <code>-D(F, x)/D(F, y)</code>; a system is
 * solved with the Jacobian of the <code>Fi</code> with respect to the <code>yj</code>. A higher
 * derivative differentiates the previous one totally, with <code>y</code> depending on
 * <code>x</code>.
 * </p>
 */
public class ImplicitD extends AbstractFunctionEvaluator {

  public ImplicitD() {}

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr equations = ast.arg1();
    IExpr dependent = ast.arg2();
    IExpr independent = ast.arg3();
    int order = 1;
    if (independent.isList2()) {
      order = independent.second().toIntDefault();
      independent = independent.first();
      if (order < 1) {
        return F.NIL;
      }
    }
    if (!independent.isVariable()) {
      return F.NIL;
    }
    final boolean system = dependent.isList();
    if (system != equations.isList()) {
      return F.NIL;
    }
    IAST ys = system ? (IAST) dependent : F.list(dependent);
    IAST eqs = system ? (IAST) equations : F.list(equations);
    if (ys.argSize() == 0 || ys.argSize() != eqs.argSize()) {
      return F.NIL;
    }
    for (IExpr y : ys) {
      if (!y.isVariable() || y.equals(independent)) {
        return F.NIL;
      }
    }
    IASTAppendable functions = F.ListAlloc(eqs.argSize());
    for (IExpr eq : eqs) {
      if (!eq.isAST(S.Equal, 3)) {
        return F.NIL;
      }
      functions.append(F.Subtract(eq.first(), eq.second()));
    }

    IExpr first = firstDerivative(functions, ys, independent, engine);
    if (first.isNIL()) {
      return F.NIL;
    }
    if (system && functions.argSize() == 1) {
      // a system of one equation gives a list of one derivative
      first = F.list(first);
    }
    final IExpr x = independent;
    final IAST firstList = system ? (IAST) first : F.list(first);
    IExpr result = first;
    for (int k = 2; k <= order; k++) {
      engine.checkTimeLimit();
      // the total derivative of the previous result, the y's depending on x
      if (system) {
        IAST previous = (IAST) result;
        result = engine.evaluate(F.mapRange(1, previous.size(),
            j -> totalDerivative(previous.get(j), ys, firstList, x)));
      } else {
        result = engine.evaluate(totalDerivative(result, ys, firstList, x));
      }
    }
    return result;
  }

  /** <code>Together(D(e, x) + D(e, y1)*y1' + ...)</code>. */
  private static IExpr totalDerivative(IExpr e, IAST ys, IAST derivatives, IExpr x) {
    IASTAppendable total = F.PlusAlloc(ys.argSize() + 1);
    total.append(F.D(e, x));
    for (int j = 1; j <= ys.argSize(); j++) {
      total.append(F.Times(F.D(e, ys.get(j)), derivatives.get(j)));
    }
    return F.Together(total);
  }

  /**
   * <code>-D(F, x)/D(F, y)</code>, or for a system of several equations
   * <code>LinearSolve(Jacobian, -D(F, x))</code>.
   */
  private static @AllowNIL IExpr firstDerivative(IAST functions, IAST ys, IExpr x,
      EvalEngine engine) {
    if (functions.argSize() == 1) {
      IExpr fy = engine.evaluate(F.D(functions.arg1(), ys.arg1()));
      if (engine.evaluate(F.Together(fy)).isZero()) {
        // The derivative of `1` with respect to the variable `2` is zero.
        IExpr function = engine.evaluate(functions.arg1());
        return Errors.printMessage(S.ImplicitD, "der", F.list(function, ys.arg1()), engine);
      }
      return engine.evaluate(F.Together(F.Negate(F.Divide(F.D(functions.arg1(), x), fy))));
    }
    int n = functions.argSize();
    IASTAppendable jacobian = F.ListAlloc(n);
    IASTAppendable rhs = F.ListAlloc(n);
    for (int i = 1; i <= n; i++) {
      IASTAppendable row = F.ListAlloc(n);
      for (int j = 1; j <= n; j++) {
        row.append(F.D(functions.get(i), ys.get(j)));
      }
      jacobian.append(row);
      rhs.append(F.Negate(F.D(functions.get(i), x)));
    }
    IExpr j = engine.evaluate(jacobian);
    if (engine.evaluate(F.Together(F.Det(j))).isZero()) {
      return F.NIL;
    }
    IExpr solution = engine.evaluate(F.LinearSolve(j, engine.evaluate(rhs)));
    if (!solution.isList() || solution.argSize() != n) {
      return F.NIL;
    }
    return engine.evaluate(F.Map(S.Together, solution));
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_3_3;
  }
}
