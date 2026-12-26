package org.matheclipse.core.eval.interfaces;

import org.matheclipse.core.interfaces.IAST;

/**
 * An evaluator which is also called for an application <code>f(a, ...)[x, ...]</code> of its
 * function, with the whole expression, although the function has no symbol ID. The arguments
 * <code>x, ...</code> are evaluated already.
 *
 * <p>
 * For a function with a symbol ID the engine calls every evaluator with such an expression, see
 * {@link IFunctionEvaluator#expectedArgSize(IAST)}.
 */
public interface IOperatorEvaluator extends ICoreFunctionEvaluator {
}
