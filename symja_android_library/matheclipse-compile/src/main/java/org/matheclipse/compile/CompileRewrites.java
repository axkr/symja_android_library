package org.matheclipse.compile;

import java.util.HashSet;
import java.util.Set;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Rewrites that normalize an expression for the compiler, run once before the analyzer and the
 * code generator see it.
 *
 * <p>
 * <code>Do(body, it1, it2, ..., itN)</code> with two or more iterators becomes
 * <code>Do(Do(...Do(body, itN)..., it2), it1)</code>. {@link F#Do} only has a two-argument
 * factory method (body plus one iterator), so a multi-iterator <code>Do</code> written out by the
 * symbolic fallback is source Janino cannot compile; nesting single-iterator <code>Do</code>s is
 * what a <code>Do</code> with several iterators means anyway, and the native loop generator
 * already knows how to compile one of those into a plain nested <code>for</code>.
 *
 * <p>
 * The rewrite is recursive, bottom-up, and returns the input unchanged when nothing applies, so
 * identity checks (<code>result == input</code>) are safe.
 */
public final class CompileRewrites {

  private CompileRewrites() {}

  /**
   * Rewrite <code>expression</code> for the compiler.
   *
   * @param expression the expression to rewrite
   * @return the rewritten expression, or <code>expression</code> itself if nothing changed
   */
  public static IExpr rewrite(IExpr expression) {
    if (!expression.isAST()) {
      return expression;
    }
    IAST ast = (IAST) expression;

    // rewrite arguments first (bottom-up)
    IASTMutable rewrittenArgs = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      IExpr argument = ast.get(i);
      IExpr rewritten = rewrite(argument);
      if (rewritten != argument) {
        if (rewrittenArgs.isNIL()) {
          rewrittenArgs = ast.copy();
        }
        rewrittenArgs.set(i, rewritten);
      }
    }
    IAST result = rewrittenArgs.isPresent() ? rewrittenArgs : ast;

    IExpr local = applyLocal(result);
    return local != null ? local : result;
  }

  /** A single-step rewrite of <code>ast</code>, or <code>null</code> if none applies. */
  private static IExpr applyLocal(IAST ast) {
    IExpr head = ast.head();
    if (!head.isBuiltInSymbol()) {
      return null;
    }
    if (((IBuiltInSymbol) head).ordinal() == ID.Do) {
      return rewriteDo(ast);
    }
    return null;
  }

  /**
   * <code>Do(body, it1, it2, ..., itN)</code> with two or more iterators &rarr;
   * <code>Do(Do(body, it2, ..., itN), it1)</code>.
   */
  private static IExpr rewriteDo(IAST ast) {
    if (ast.argSize() < 3) {
      return null;
    }
    // build from the innermost (last) iterator outward, so the nesting order matches what
    // Do(body, it1, it2, ..., itN) means: it1 is the outermost loop, itN the innermost
    IExpr inner = ast.arg1();
    for (int i = ast.argSize(); i >= 3; i--) {
      inner = F.Do(inner, ast.get(i));
    }
    return F.Do(inner, ast.arg2());
  }

  /**
   * Whether this is a definition whose right side has to be evaluated whenever the left side is
   * used. A variable which is defined as a constant is the same as one which is set to it.
   */
  public static boolean isDelayed(IExpr expr) {
    return expr.isAST(S.SetDelayed, 3)
        && !(expr.first().isSymbol() && expr.second().isNumericFunction());
  }

  /** Whether an expression has a part {@link #isDelayed(IExpr)} is true for. */
  public static boolean containsDelayed(IExpr expression) {
    return !expression.isFree(CompileRewrites::isDelayed, true);
  }

  /**
   * Rename the local variables whose names a pure function in the list of another local variable
   * uses for something else. The code generators write such a function where it is called:
   * <code>f</code> in <code>Module({y=1, f=(#+y)&}, f(x))</code> means the <code>y</code> outside
   * of the <code>Module</code>.
   *
   * @return <code>expression</code> itself if there is no such name
   */
  public static IExpr renameCaptured(IExpr expression) {
    Set<IExpr> used = new HashSet<>();
    collectFunctionSymbols(expression, used);
    return used.isEmpty() ? expression : renameCaptured(expression, used, new int[] {0});
  }

  private static boolean isLocalList(IAST ast) {
    return ast.argSize() == 2 && ast.arg1().isList()
        && (ast.isAST(S.Module) || ast.isAST(S.With) || ast.isAST(S.Block));
  }

  /** The symbols in the pure functions which are values of local variables. */
  private static void collectFunctionSymbols(IExpr expr, Set<IExpr> symbols) {
    if (!expr.isAST()) {
      return;
    }
    IAST ast = (IAST) expr;
    if (isLocalList(ast)) {
      IAST locals = (IAST) ast.arg1();
      for (int i = 1; i < locals.size(); i++) {
        IExpr local = locals.get(i);
        if (local.isAST(S.Set, 3) && local.second().isFunction()) {
          local.second().isFree(x -> {
            if (x.isSymbol() && !x.isBuiltInSymbol()) {
              symbols.add(x);
            }
            return false;
          }, true);
        }
      }
    }
    collectFunctionSymbols(ast.head(), symbols);
    for (int i = 1; i < ast.size(); i++) {
      collectFunctionSymbols(ast.get(i), symbols);
    }
  }

  private static IExpr renameCaptured(IExpr expr, Set<IExpr> used, int[] counter) {
    if (!expr.isAST()) {
      return expr;
    }
    // the inner scopes first: their variables hide the ones of the same name
    IAST ast = (IAST) expr;
    IExpr head = renameCaptured(ast.head(), used, counter);
    IASTMutable result = head == ast.head() ? ast.copy() : ast.apply(head).copy();
    for (int i = 1; i < ast.size(); i++) {
      result.set(i, renameCaptured(ast.get(i), used, counter));
    }
    if (result.isAST(S.Function, 3)) {
      IAST rules = renamings(result.arg1().makeList(), used, counter);
      return rules.isEmpty() ? result : F.subst(result, rules);
    }
    // Block changes the variable itself, so that a function sees its value
    if (isLocalList(result) && !result.isAST(S.Block)) {
      IAST rules = renamings((IAST) result.arg1(), used, counter);
      if (!rules.isEmpty()) {
        IASTMutable locals = ((IAST) result.arg1()).copy();
        for (int i = 1; i < locals.size(); i++) {
          IExpr local = locals.get(i);
          // the initial values are outside of the scope
          locals.set(i, local.isAST(S.Set, 3) ? F.Set(F.subst(local.first(), rules), local.second())
              : F.subst(local, rules));
        }
        return F.binaryAST2(result.head(), locals, F.subst(result.arg2(), rules));
      }
    }
    return result;
  }

  /** The rules which give the declared symbols in <code>used</code> new names. */
  private static IAST renamings(IAST names, Set<IExpr> used, int[] counter) {
    IASTAppendable rules = F.ListAlloc(names.argSize());
    for (int i = 1; i < names.size(); i++) {
      IExpr name = names.get(i);
      if (name.isAST(S.Set, 3)) {
        name = name.first();
      }
      if (name.isSymbol() && used.contains(name)) {
        rules.append(
            F.Rule(name, F.symbol(((ISymbol) name).getSymbolName() + "$c" + (++counter[0]))));
      }
    }
    return rules;
  }
}
