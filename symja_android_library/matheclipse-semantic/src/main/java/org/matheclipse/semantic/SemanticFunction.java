package org.matheclipse.semantic;

import org.eclipse.rdf4j.common.exception.RDF4JException;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.interfaces.IOperatorEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The evaluator of a function of this module.
 *
 * <p>
 * The functions have no symbol ID, and the engine calls only a core function evaluator for such a
 * symbol. This class checks the number of its evaluated arguments, and turns the exceptions of the
 * RDF library into messages. By itself it is the evaluator of a head which only holds data, such as
 * <code>RDFTriple</code>.
 */
class SemanticFunction extends AbstractCoreFunctionEvaluator
    implements IOperatorEvaluator, IEvaluatedArguments {
  private final int minArgs;

  private final int maxArgs;

  SemanticFunction(int minArgs, int maxArgs) {
    this.minArgs = minArgs;
    this.maxArgs = maxArgs;
  }

  @Override
  public final @AllowNIL IExpr evaluate(final IAST ast, final EvalEngine engine) {
    IExpr head = ast.head();
    if (head.isAST()) {
      // f(a)[x]
      return ast.isAST1() && head.head().isSymbol()
          ? guarded(ast, (ISymbol) head.head(),
              x -> applyTo((IAST) head, x.arg1(), engine), engine)
          : F.NIL;
    }
    int argSize = ast.argSize();
    if (argSize < minArgs || argSize > maxArgs) {
      return Errors.printArgMessage(ast, new int[] {minArgs, maxArgs}, engine);
    }
    return guarded(ast, (ISymbol) head, x -> evaluateArgs(x, engine), engine);
  }

  private interface Body {
    @AllowNIL
    IExpr apply(IAST ast);
  }

  private static @AllowNIL IExpr guarded(IAST ast, ISymbol symbol, Body body, EvalEngine engine) {
    try {
      return body.apply(ast);
    } catch (SemanticException ex) {
      return ex.print(symbol, engine);
    } catch (RDF4JException ex) {
      // The query cannot be evaluated: `1`
      return Errors.printMessage(symbol, "sparqlerr",
          F.list(F.stringx(String.valueOf(ex.getMessage()))), engine);
    }
  }

  /**
   * Evaluate the function for its evaluated arguments.
   *
   * @return {@link F#NIL} if the function stays as it is
   */
  protected @AllowNIL IExpr evaluateArgs(IAST ast, EvalEngine engine) {
    return F.NIL;
  }

  /**
   * The value of <code>operator[argument]</code>.
   *
   * @param operator the function with its arguments
   * @return {@link F#NIL} if the function is no operator, or none for this argument
   */
  protected @AllowNIL IExpr applyTo(IAST operator, IExpr argument, EvalEngine engine) {
    return F.NIL;
  }
}
