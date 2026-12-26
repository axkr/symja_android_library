package org.matheclipse.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The partial derivatives of the expressions in the equations of a model with respect to a value
 * <code>x(t)</code> or <code>x'(t)</code>, the time or a parameter. A function with branches has
 * the derivative of the branch, also at the points where the branch changes, and a function such as
 * <code>Floor</code> has the derivative zero.
 */
final class Partial {

  private final IExpr time;
  private final EvalEngine engine;
  /** The symbols which stand for the values <code>x(t)</code> and <code>x'(t)</code>. */
  private final Map<IExpr, ISymbol> symbols = new HashMap<>();
  private final Map<IExpr, IExpr> values = new HashMap<>();

  Partial(IExpr time, EvalEngine engine) {
    this.time = time;
    this.engine = engine;
  }

  /** Whether an expression is the value <code>x(t)</code> or <code>x'(t)</code> of a variable. */
  private boolean isValue(IExpr x) {
    if (!x.isAST1() || !x.first().equals(time)) {
      return false;
    }
    IExpr head = x.head();
    return head.isSymbol() && !head.isBuiltInSymbol()
        || head.isAST1() && head.head().isAST(S.Derivative, 2) && head.first().isSymbol();
  }

  /** The relations between numbers in an expression, which choose its branches. */
  static Set<IExpr> relations(IExpr expr) {
    Set<IExpr> relations = new LinkedHashSet<>();
    collect(expr, relations);
    return relations;
  }

  private static void collect(IExpr expr, Set<IExpr> relations) {
    if (isRelation(expr)) {
      relations.add(expr);
    } else if (expr.isAST()) {
      collect(expr.head(), relations);
      ((IAST) expr).forEach(x -> collect(x, relations));
    }
  }

  static boolean isRelation(IExpr x) {
    return x.isAST(S.Less) || x.isAST(S.LessEqual) || x.isAST(S.Greater)
        || x.isAST(S.GreaterEqual) || x.isAST(S.Equal) || x.isAST(S.Unequal);
  }

  /** Whether an expression is a function which is constant between its jumps. */
  static boolean isStep(IExpr x) {
    return x.isAST(S.Floor) || x.isAST(S.Ceiling) || x.isAST(S.Round) || x.isAST(S.IntegerPart)
        || x.isAST(S.Quotient);
  }

  /** Write the functions with a corner or a jump as branches. */
  static IExpr branches(IExpr expr) {
    return F.subst(expr, x -> branch(x));
  }

  @AllowNIL
  private static IExpr branch(IExpr x) {
    if (!x.isAST() || x.argSize() == 0) {
      return F.NIL;
    }
    IExpr u = branches(x.first());
    if (x.isAST(S.Abs, 2) || x.isAST(S.RealAbs, 2)) {
      return piecewise(u, F.Greater(u, F.C0), F.Negate(u));
    }
    if (x.isAST(S.Sign, 2) || x.isAST(S.RealSign, 2)) {
      return piecewise(F.C1, F.Greater(u, F.C0), piecewise(F.CN1, F.Less(u, F.C0), F.C0));
    }
    if (x.isAST(S.UnitStep, 2)) {
      return piecewise(F.C1, F.GreaterEqual(u, F.C0), F.C0);
    }
    if (x.isAST(S.Max, 3) || x.isAST(S.Min, 3)) {
      IExpr v = branches(x.second());
      return piecewise(u, x.isAST(S.Max) ? F.Greater(u, v) : F.Less(u, v), v);
    }
    return F.NIL;
  }

  private static IExpr piecewise(IExpr value, IExpr condition, IExpr otherwise) {
    return F.Piecewise(F.List(F.List(value, condition)), otherwise);
  }

  /**
   * The derivative of an expression.
   *
   * @param part a value <code>x(t)</code> or <code>x'(t)</code>, a symbol for a parameter, or the
   *        time
   */
  IExpr of(IExpr expr, IExpr part) {
    if (expr.isFree(part)) {
      return F.C0;
    }
    IExpr plain = F.subst(branches(expr), x -> isValue(x) ? symbolOf(x) : F.NIL);
    IExpr variable = isValue(part) ? symbolOf(part) : part;
    Map<IExpr, IExpr> conditions = new HashMap<>();
    Map<IExpr, IExpr> flags = new HashMap<>();
    IExpr smooth = F.subst(plain, x -> {
      if (!isRelation(x) && !isStep(x)) {
        return F.NIL;
      }
      return flags.computeIfAbsent(x, relation -> {
        ISymbol flag = FlatModel.newSymbol("c");
        conditions.put(flag, relation);
        return flag;
      });
    });
    IExpr result = engine.evaluate(F.D(engine.evaluate(smooth), variable));
    if (!result.isFree(x -> x.isAST(S.D) || x.isAST1() && x.head().isAST(S.Derivative)
        && x.first().isSymbol(), true)) {
      throw FlatModel.unsupported("no derivative is known for " + expr);
    }
    return engine.evaluate(F.subst(result, x -> conditions.containsKey(x)
        ? F.subst(conditions.get(x), y -> values.getOrDefault(y, F.NIL))
        : values.getOrDefault(x, F.NIL)));
  }

  private ISymbol symbolOf(IExpr value) {
    return symbols.computeIfAbsent(value, v -> {
      ISymbol symbol = FlatModel.newSymbol("v");
      values.put(symbol, v);
      return symbol;
    });
  }

  List<IExpr> of(IExpr expr, List<IExpr> parts) {
    List<IExpr> list = new ArrayList<>();
    parts.forEach(part -> list.add(of(expr, part)));
    return list;
  }
}
