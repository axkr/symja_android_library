package org.matheclipse.core.eval;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.sympy.core.traversal.Traversal;

/**
 * The values of the symbols in the held parts of an expression which is sampled numerically.
 *
 * <p>
 * An algorithm which substitutes numbers for a variable misses the occurrences of the variable in
 * the value of another symbol: <code>Module({g = x^2}, If(x &gt; 0, g, -g))</code> evaluates to
 * <code>If(x &gt; 0, g$1, -g$1)</code> for a symbolic <code>x</code>, where <code>g$1</code> has
 * the value <code>x^2</code>.
 */
public final class AssignedSymbols {

  /** The values of so many symbols may be nested in each other. */
  private static final int MAX_DEPTH = 16;

  private AssignedSymbols() {}

  /**
   * Replace every symbol whose assigned value depends on one of the <code>variables</code> by that
   * value. Inside of a function with a local variable of the same name, like the <code>k</code> of
   * <code>Sum(k*x, {k,1,3})</code>, the symbol stays.
   *
   * @param expr the expression
   * @param variables the variables for which numbers are substituted, which are never replaced
   * @return <code>expr</code> itself if there is no such symbol
   */
  public static IExpr replaceIn(IExpr expr, IAST variables) {
    final IExpr replaced = replaceIn(expr, expr, x -> variables.exists(x::equals), null, 0);
    // a part with local variables is returned as a new expression, even if nothing is replaced
    return replaced.equals(expr) ? expr : replaced;
  }

  /** Whether <code>expr</code> gives <code>symbol</code> a new value when it is evaluated. */
  private static boolean isAssignedIn(IExpr expr, IExpr symbol) {
    return !expr.isFree(x -> {
      if (x.isAST() && x.argSize() > 0 && x.first().equals(symbol)) {
        switch (x.headID()) {
          case ID.AddTo:
          case ID.AppendTo:
          case ID.Decrement:
          case ID.DivideBy:
          case ID.Increment:
          case ID.PreDecrement:
          case ID.PreIncrement:
          case ID.PrependTo:
          case ID.Set:
          case ID.SetDelayed:
          case ID.SubtractFrom:
          case ID.TimesBy:
          case ID.Unset:
            return true;
          default:
            return false;
        }
      }
      return false;
    }, false);
  }

  /** The local variables of a part of an expression, and the ones around it. */
  private static final class Scope {
    final Scope outer;
    final List<IExpr> variables;
    /** The variables are renamed or replaced in the body, not given values while it is evaluated. */
    final boolean lexical;

    Scope(Scope outer, List<IExpr> variables, boolean lexical) {
      this.outer = outer;
      this.variables = variables;
      this.lexical = lexical;
    }

    static boolean contains(Scope scope, IExpr x) {
      for (Scope s = scope; s != null; s = s.outer) {
        if (s.variables.contains(x)) {
          return true;
        }
      }
      return false;
    }

    /** Whether a value would get another meaning in the scope: one of the names in it is local. */
    static boolean captures(Scope scope, IExpr value) {
      for (Scope s = scope; s != null; s = s.outer) {
        if (s.lexical && !value.isFree(s.variables::contains, true)) {
          return true;
        }
      }
      return false;
    }
  }

  /**
   * @param expr the part in which the symbols are replaced
   * @param whole the expression or value with this part
   * @param scope the local variables around the part, or <code>null</code>
   */
  private static IExpr replaceIn(IExpr expr, IExpr whole, Predicate<IExpr> isVariable,
      Scope scope, int depth) {
    if (depth > MAX_DEPTH) {
      return expr;
    }
    return expr.replaceAll(x -> {
      if (x.isSymbol() && !x.isBuiltInSymbol() && ((ISymbol) x).hasAssignedSymbolValue()
          && !isVariable.test(x) && !Scope.contains(scope, x) && !isAssignedIn(whole, x)) {
        IExpr value = ((ISymbol) x).assignedValue();
        if (value != null && !value.equals(x)) {
          IExpr resolved = replaceIn(value, value, isVariable, scope, depth + 1);
          if (!resolved.isFree(isVariable, true) && !Scope.captures(scope, resolved)) {
            return resolved;
          }
        }
      } else if (x.isAST()) {
        final List<IExpr> local = localVariables((IAST) x);
        if (local.stream().anyMatch(v -> v.isSymbol() && !v.isBuiltInSymbol()
            && ((ISymbol) v).hasAssignedSymbolValue() && !Scope.contains(scope, v))) {
          return replaceInBinder((IAST) x, local, whole, isVariable, scope, depth);
        }
      }
      return F.NIL;
    }).orElse(expr);
  }

  /** {@link #replaceIn} for a function with the variables <code>local</code>. */
  private static IExpr replaceInBinder(IAST ast, List<IExpr> local, IExpr whole,
      Predicate<IExpr> isVariable, Scope scope, int depth) {
    final boolean lexical =
        ast.isAST(S.Module) || ast.isAST(S.With) || ast.isAST(S.Function);
    final Scope inner = new Scope(scope, local, lexical);
    return ast.map(arg -> {
      if (arg == ast.arg1() && arg.isList() && (lexical || ast.isAST(S.Block))) {
        // the start values belong to the outer scope: With({k = k}, ...)
        return ((IAST) arg).map(x -> x.isAST(S.Set, 3) //
            ? F.Set(x.first(), replaceIn(x.second(), whole, isVariable, scope, depth))
            : x);
      }
      return replaceIn(arg, whole, isVariable, inner, depth);
    });
  }

  /**
   * The variables which have values of their own in <code>ast</code>: the ones of iterators, of
   * scoping constructs and of the numerical searches.
   */
  private static List<IExpr> localVariables(IAST ast) {
    switch (ast.headID()) {
      case ID.FindArgMax:
      case ID.FindArgMin:
      case ID.FindMaximum:
      case ID.FindMaxValue:
      case ID.FindMinimum:
      case ID.FindMinValue:
      case ID.FindRoot:
      case ID.ParallelTable:
        final List<IExpr> variables = new ArrayList<>();
        for (int i = 2; i < ast.size(); i++) {
          final IExpr arg = ast.get(i);
          if (arg.isListOfLists()) {
            ((IAST) arg).forEach(spec -> variables.add(spec.first()));
          } else if (arg.isList() && arg.argSize() > 0) {
            variables.add(arg.first());
          } else if (arg.isSymbol()) {
            variables.add(arg);
          }
        }
        return variables;
      default:
        return Traversal.boundVariables(ast);
    }
  }
}
