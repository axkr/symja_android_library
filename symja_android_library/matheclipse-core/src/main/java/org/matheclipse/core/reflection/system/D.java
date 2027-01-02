package org.matheclipse.core.reflection.system;

import org.matheclipse.core.convert.VariablesSet;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.DLeibnitzRule;
import org.matheclipse.core.eval.DSymbolicOrder;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.ArrayDerivative;
import org.matheclipse.core.eval.SymbolicArrayUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.data.DifferenceRootExpr;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.expression.data.ParametricFunctionExpr;
import org.matheclipse.core.generic.BinaryBindIth1st;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IArraySymbol;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.ISymbolicArray;
import com.google.common.math.LongMath;

/**
 *
 *
 * <pre>
 * D(f, x)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * gives the partial derivative of <code>f</code> with respect to <code>x</code>.
 *
 * </p>
 *
 * </blockquote>
 *
 * <pre>
 * D(f, x, y, ...)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * differentiates successively with respect to <code>x</code>, <code>y</code>, etc.
 *
 * </p>
 *
 * </blockquote>
 *
 * <pre>
 * D(f, {x,n})
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * gives the multiple derivative of order <code>n</code>.<br>
 *
 * </p>
 *
 * </blockquote>
 *
 * <pre>
 * D(f, {{x1, x2, ...}})
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * gives the vector derivative of <code>f</code> with respect to <code>x1</code>, <code>x2</code> ,
 * etc.
 *
 * </p>
 *
 * </blockquote>
 *
 * <pre>
 * D(f, x, NonConstants -&gt; {u1, ...})
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * specifies that <code>ui</code> depends on <code>x</code> and therefore does not have zero partial
 * derivative.
 *
 * </p>
 *
 * </blockquote>
 *
 * <p>
 * <strong>Note</strong>: the upper case identifier <code>D</code> is different from the lower case
 * identifier <code>d</code>.
 *
 * <h3>Examples</h3>
 *
 * <p>
 * First-order derivative of a polynomial:<br>
 *
 * <pre>
 * &gt;&gt; D(x^3 + x^2, x)
 * 2*x+3*x^2
 * </pre>
 *
 * <p>
 * Second-order derivative:
 *
 * <pre>
 * &gt;&gt; D(x^3 + x^2, {x, 2})
 * 2+6*x
 * </pre>
 *
 * <p>
 * Trigonometric derivatives:<br>
 *
 * <pre>
 * &gt;&gt; D(Sin(Cos(x)), x)
 * -Cos(Cos(x))*Sin(x)
 *
 * &gt;&gt; D(Sin(x), {x, 2})
 * -Sin(x)
 *
 * &gt;&gt; D(Cos(t), {t, 2})
 * -Cos(t)
 * </pre>
 *
 * <p>
 * Unknown variables are treated as constant:
 *
 * <pre>
 * &gt;&gt; D(y, x)
 * 0
 *
 * &gt;&gt; D(x, x)
 * 1
 *
 * &gt;&gt; D(x + y, x)
 * 1
 * </pre>
 *
 * <p>
 * Derivatives of unknown functions are represented using 'Derivative':<br>
 *
 * <pre>
 * &gt;&gt; D(f(x), x)
 * f'(x)
 *
 * &gt;&gt; D(f(x, x), x)
 * Derivative(0,1)[f][x,x]+Derivative(1,0)[f][x,x]
 * </pre>
 *
 * <p>
 * Chain rule:<br>
 *
 * <pre>
 * &gt;&gt; D(f(2*x+1, 2*y, x+y),x)
 * 2*Derivative(1,0,0)[f][1+2*x,2*y,x+y]+Derivative(0,0,1)[f][1+2*x,2*y,x+y]
 *
 * &gt;&gt; D(f(x^2, x, 2*y), {x,2}, y) // Expand
 * 2*Derivative(0,2,1)[f][x^2,x,2*y]+4*Derivative(1,0,1)[f][x^2,x,2*y]+8*x*Derivative(
 * 1,1,1)[f][x^2,x,2*y]+8*x^2*Derivative(2,0,1)[f][x^2,x,2*y]
 * </pre>
 *
 * <p>
 * Compute the gradient vector of a function:<br>
 *
 * <pre>
 * &gt;&gt; D(x ^ 3 * Cos(y), {{x, y}})
 * {3*x^2*Cos(y),-x^3*Sin(y)}
 * </pre>
 *
 * <p>
 * Hesse matrix:<br>
 *
 * <pre>
 * &gt;&gt; D(Sin(x) * Cos(y), {{x,y}, 2})
 * {{-Cos(y)*Sin(x),-Cos(x)*Sin(y)},{-Cos(x)*Sin(y),-Cos(y)*Sin(x)}}
 *
 * &gt;&gt; D(2/3*Cos(x) - 1/3*x*Cos(x)*Sin(x) ^ 2,x)//Expand
 * 1/3*x*Sin(x)^3-1/3*Sin(x)^2*Cos(x)-2/3*Sin(x)-2/3*x*Cos(x)^2*Sin(x)
 *
 * &gt;&gt; D(f(#1), {#1,2})
 * f''(#1)
 *
 * &gt;&gt; D((#1&amp;)(t),{t,4})
 * 0
 *
 * &gt;&gt; Attributes(f) = {HoldAll}; Apart(f''(x + x))
 * f''(2*x)
 *
 * &gt;&gt; Attributes(f) = {}; Apart(f''(x + x))
 * f''(2*x)
 *
 * &gt;&gt; D({#^2}, #)
 * {2*#1}
 * </pre>
 *
 * <p>
 * With <code>NonConstants</code> the symbol <code>a</code> is assumed to depend on <code>x</code>:
 *
 * <pre>
 * &gt;&gt; D(a*x^2, x, NonConstants -&gt; {a})
 * 2*a*x+x^2*D(a,x,NonConstants-&gt;{a})
 * </pre>
 */
public class D extends AbstractFunctionOptionEvaluator {

  @Override
  public boolean isResultRemembered() {
    return true;
  }

  private static final IStringX FUNCTION_RULE_STR = F.$str("FunctionRule");

  public D() {}

  /**
   * Search for one of the <code>Derivative[a1][head]</code> rules.
   * 
   * @param functionArg1
   * @param x
   * @param engine
   *
   * @return
   */
  private static IExpr chainRuleArg1(final IAST functionArg1, IExpr x, EvalEngine engine) {
    final IExpr header = functionArg1.head();
    IExpr arg1 = functionArg1.arg1();
    IAST fDerivParam = Derivative.createDerivative(1, header, arg1);
    IAST dDxArgFunction = F.D(functionArg1, x);
    IAST derivative = Derivative.withBuiltinRule(fDerivParam);
    if (x.equals(arg1)) {
      IExpr evaluated = engine.evaluate(derivative);
      return engine.addTraceStep(dDxArgFunction, evaluated, S.D, FUNCTION_RULE_STR, header,
          fDerivParam.head().first());
    }
    IExpr formula = F.Times(F.D(arg1, x), derivative);
    return engine.addEvaluatedTraceStep(dDxArgFunction, formula, "ChainRule");
  }

  /**
   * Search for one of the <code>Derivative[a1, a2][head]</code> rules.
   *
   * @param x
   * @param ast
   * @param head
   * @return
   */
  private static IExpr getDerivativeArgN(IExpr x, final IAST ast, final IExpr head,
      EvalEngine engine) {
    if (head instanceof IBuiltInSymbol) {
      int id = ((IBuiltInSymbol) head).ordinal();
      if (id == ID.LaplaceTransform //
          || id == ID.InverseLaplaceTransform //
          || id == ID.ZTransform //
          || id == ID.InverseZTransform) {
        return F.NIL;
      }
      if (id == ID.D && ast.isAST2() && ast.arg1().isFree(y -> y.isAST(S.D), true)) {
        // a derivative which stays, like D(LaplaceTransform(f(t),t,s),s): the orders add
        IExpr spec = ast.arg2();
        if (spec.equals(x)) {
          return F.D(ast.arg1(), F.list(x, F.C2));
        }
        if (spec.isList2() && spec.first().equals(x) && spec.second().isInteger()) {
          return F.D(ast.arg1(), F.list(x, spec.second().inc()));
        }
      }
      if ((id == ID.WeierstrassP || id == ID.WeierstrassPPrime || id == ID.WeierstrassSigma
          || id == ID.WeierstrassZeta) && ast.isAST2() && ast.arg2().isList()
          && ast.arg2().isFree(x)) {
        // the invariants are constants
        return F.Times(F.D(ast.arg1(), x),
            Derivative.withBuiltinRule(createDerivative(1, head, ast)));
      }
      if (ast.exists(arg -> arg.isList())) {
        // an iterator or option list like in Table(f, {k, 1, n}) has no partial derivative
        return F.NIL;
      }
    }
    IAST[] deriv = ast.isDerivative();
    int size = ast.size();
    if (deriv != null) {
      if (deriv[2] == null) {
        // the operator Derivative(n)[f] applied to nothing
        return F.NIL;
      }
      IASTAppendable plus = F.PlusAlloc(size);
      ast.forEach(size, (expr, i) -> {
        if (!expr.isFree(x)) { // Cut off AST explosion for constant terms
          plus.append(F.Times(F.D(expr, x), addDerivative(i, deriv[0], deriv[1].arg1(), ast)));
        }
      });
      return engine.addTraceStep(ast, plus, "ChainRule");
    }
    if (isFunctionHead(head, x)) {
      IASTAppendable plus = F.PlusAlloc(size);
      ast.forEach(size, (expr, i) -> {
        if (!expr.isFree(x)) {
          // a constant argument adds nothing; its partial derivative may be infinite there, like
          // the one of GammaRegularized(a, 0, z) at 0
          IAST derivative = Derivative.withBuiltinRule(createDerivative(i, head, ast));
          plus.append(F.Times(F.D(expr, x), derivative));
        }
      });
      return engine.addTraceStep(ast, plus, "ChainRule");
    }
    return F.NIL;
  }

  /**
   * The chain rule for a function symbol <code>f</code> with a list as an argument: the orders of
   * the derivative have the structure of the arguments, <code>D(f({x,1}), x)</code> is
   * <code>Derivative({1,0})[f][{x,1}]</code>.
   *
   * @return {@link F#NIL} if no argument is a list or <code>f</code> is a built-in function
   */
  private static @AllowNIL IExpr listArgumentsD(IAST function, IExpr x, EvalEngine engine) {
    final IAST[] derivative = function.isDerivative();
    if (derivative != null && (derivative[2] == null || !derivative[1].isAST1())) {
      return F.NIL;
    }
    final IExpr f = derivative == null ? function.head() : derivative[1].arg1();
    if (!f.isSymbol() || f.isBuiltInSymbol() || !function.exists(arg -> arg.isList())) {
      return F.NIL;
    }
    final IASTAppendable orders = F.ast(S.Derivative, function.argSize());
    for (int i = 1; i < function.size(); i++) {
      orders.append(
          structuredOrders(derivative == null ? F.C0 : derivative[0].get(i), function.get(i)));
    }
    final IASTAppendable plus = F.PlusAlloc(function.argSize());
    appendPartialDerivatives(function, orders, x,
        (inner, partial) -> plus.append(F.Times(inner,
            function.apply(F.unaryAST1(partial, f)))));
    return engine.addTraceStep(function, plus, "ChainRule");
  }

  /** The order <code>0</code> of a list argument as a list of the same structure. */
  private static IExpr structuredOrders(IExpr order, IExpr argument) {
    return argument.isList() && !order.isList()
        ? ((IAST) argument).map(x -> structuredOrders(order, x))
        : order;
  }

  /**
   * Call <code>term</code> with the derivative of every element of <code>arguments</code> which
   * isn't a list and depends on <code>x</code> and with the orders increased for this element.
   */
  private static void appendPartialDerivatives(IAST arguments, IAST orders, IExpr x,
      java.util.function.BiConsumer<IExpr, IAST> term) {
    for (int i = 1; i < arguments.size(); i++) {
      final IExpr argument = arguments.get(i);
      if (argument.isFree(x)) {
        continue;
      }
      final int position = i;
      if (argument.isList()) {
        appendPartialDerivatives((IAST) argument, (IAST) orders.get(i), x,
            (inner, partial) -> term.accept(inner, orders.setAtCopy(position, partial)));
      } else {
        term.accept(F.D(argument, x), orders.setAtCopy(position, orders.get(i).inc()));
      }
    }
  }

  /**
   * Create <code>Derivative[...,1,...][header][arg1, arg2, ...]</code>
   *
   * @param pos the position of the <code>1</code>
   * @param header
   * @param args
   * @return
   */
  private static IAST createDerivative(final int pos, final IExpr header, final IAST args) {
    final int size = args.size();
    IASTAppendable derivativeHead1 = F.ast(S.Derivative, size);
    for (int i = 1; i < size; i++) {
      derivativeHead1.append(i == pos ? F.C1 : F.C0);
    }
    IASTAppendable derivativeHead2 = F.ast(derivativeHead1);
    derivativeHead2.append(header);
    IASTAppendable derivativeAST = F.ast(derivativeHead2, size);
    derivativeAST.appendArgs(args);
    // args.forEach(x -> derivativeAST.append(x));
    return derivativeAST;
  }

  /**
   * Create <code>Derivative(0,...,n,...,0)[header][args]</code> for the <code>n</code>-th derivative
   * with respect to <code>x</code>, if <code>x</code> is exactly one of the arguments in
   * <code>args</code> and all other arguments are free of <code>x</code>. Return {@link F#NIL}
   * otherwise - an argument depending on <code>x</code> would need the chain rule, which has no
   * closed form for a symbolic order.
   *
   * @param header
   * @param args
   * @param x
   * @param n the symbolic order
   * @return
   */
  private static IAST createDerivativeN(final IExpr header, final IAST args, IExpr x, IExpr n) {
    final int size = args.size();
    IASTAppendable derivativeHead1 = F.ast(S.Derivative, size);
    boolean evaled = false;
    for (int i = 1; i < size; i++) {
      if (args.get(i).equals(x) && !evaled) {
        derivativeHead1.append(n);
        evaled = true;
      } else if (args.get(i).isFree(x)) {
        derivativeHead1.append(F.C0);
      } else {
        return F.NIL;
      }
    }
    if (evaled) {
      IASTAppendable derivativeHead2 = F.ast(derivativeHead1);
      derivativeHead2.append(header);
      IASTAppendable derivativeAST = F.ast(derivativeHead2, size);
      derivativeAST.appendArgs(args);
      return derivativeAST;
    }
    return F.NIL;
  }

  /**
   * Test if <code>head(args...)</code> is a function whose partial derivatives can be written as
   * <code>Derivative(...)[head][args...]</code>: a symbol, an interpolating function, or a compound
   * head like
   * <code>f(a)</code> which doesn't depend on <code>x</code>.
   *
   * @param head
   * @param x the differentiation variable
   * @return
   */
  private static boolean isFunctionHead(IExpr head, IExpr x) {
    if (head.isSymbol() || head instanceof InterpolatingFunctionExpr
        || head instanceof ParametricFunctionExpr) {
      return true;
    }
    // D(f(a)[x], x) -> Derivative(1)[f(a)][x]; an operator Derivative(n)[f] applied to the wrong
    // number of arguments stays unevaluated
    return head.isAST() && !head.head().isAST(S.Derivative) && head.isFree(x, true);
  }

  /**
   * Test if the <code>n</code>-th derivative of a function with this head can be written as
   * <code>Derivative(..., n, ...)[head][...]</code> for a symbolic order <code>n</code>: a user
   * defined function symbol or a built-in numeric function. Structural built-ins like
   * <code>Piecewise</code> or <code>Integrate</code> are excluded.
   *
   * @param head
   * @return
   */
  private static boolean isSymbolicOrderHead(IExpr head) {
    if (!head.isSymbol() || head == S.Plus || head == S.Times || head == S.Power) {
      return false;
    }
    return !head.isBuiltInSymbol() || ((ISymbol) head).hasNumericFunctionAttribute();
  }

  private static IAST addDerivative(final int pos, IAST deriveHead, final IExpr header,
      final IAST args) {
    IASTMutable derivativeHead1 = deriveHead.copy();
    for (int i = 1; i < derivativeHead1.size(); i++) {
      if (i == pos) {
        derivativeHead1.set(i, derivativeHead1.get(i).inc());
      }
    }
    IASTAppendable derivativeHead2 = F.ast(derivativeHead1);
    derivativeHead2.append(header);
    IASTAppendable derivativeAST = F.ast(derivativeHead2, args.size());
    derivativeAST.appendArgs(args.size(), i -> args.get(i));
    return derivativeAST;
  }

  private static boolean isInequality(IExpr expr) {
    return expr.isAST(S.Greater) || expr.isAST(S.GreaterEqual) || expr.isAST(S.Less)
        || expr.isAST(S.LessEqual) || expr.isAST(S.Unequal) || expr.isAST(S.Inequality);
  }

  @Override
  public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    for (int i = 2; i <= argSize; i++) {
      if (isOptionLike(ast.get(i))) {
        // an unknown option was given - leave the expression unevaluated
        return F.NIL;
      }
    }
    if (argSize == ast.argSize()) {
      // no option rules were stripped from the end of the arguments
      return evaluateD(ast, engine);
    }

    IASTAppendable dAST = ast.copyUntil(argSize + 1);
    IExpr nonConstants = options.length > 0 && options[0] != null ? options[0] : F.CEmptyList;
    IAST nonConstantsList = normalizeNonConstants(nonConstants);
    if (nonConstantsList.isEmpty()) {
      // the down rules of D only saw the expression with the options; give them the plain form
      IExpr ruleResult = S.D.evalDownRule(engine, dAST);
      if (ruleResult.isPresent()) {
        return ruleResult;
      }
      return evaluateD(dAST, engine);
    }
    return nonConstantsD(dAST, nonConstantsList, ast, engine);
  }

  /**
   * Test if <code>arg</code> is a rule or a list of rules and therefore can't be a valid
   * differentiation variable specification.
   *
   * @param arg
   * @return
   */
  private static boolean isOptionLike(IExpr arg) {
    return arg.isRuleAST() || (arg.isListOfRules(true) && !arg.isEmptyList());
  }

  /**
   * Test if <code>x</code> can be used as the differentiation variable of <code>D(fx, x)</code>.
   *
   * <p>
   * Besides symbols, a general function expression like <code>x(k)</code> or <code>Sin(x)</code> is
   * accepted and is differentiated as if it were an independent variable. Sums, products and powers
   * are structured arithmetic expressions and are rejected with message <code>General::ivar</code>,
   * so <code>D(y, x^2)</code> or <code>D(y, 2*x)</code> stay unevaluated.
   *
   * @param x the second argument of <code>D</code>
   * @return <code>true</code> if <code>x</code> is a valid differentiation variable
   */
  private static boolean isDerivativeVariable(IExpr x) {
    if (x.isVariable()) {
      return true;
    }
    return x.isAST() && !x.isList() && !x.isPlusTimesPower() && !isOptionLike(x);
  }

  private static IExpr evaluateD(final IAST ast, EvalEngine engine) {
    if (ast.isAST1()) {
      return ast.arg1();
    }
    try {
      final IExpr fx = ast.arg1();
      if (fx.isIndeterminate()) {
        return S.Indeterminate;
      }
      if (ast.size() > 3) {
        // reduce arguments by folding D[fxy, x, y] to D[ D[fxy, x], y] ...; a step which stays,
        // like D(LaplaceTransform(f(t),t,s),s), is differentiated further as it is
        IExpr result = fx;
        boolean changed = false;
        for (int i = 2; i < ast.size(); i++) {
          IAST step = F.D(result, ast.get(i));
          IExpr evaluated = engine.evaluateNIL(step);
          changed |= evaluated.isPresent();
          result = evaluated.orElse(step);
        }
        return changed ? result : F.NIL;
      }
      IExpr x = ast.arg2();
      if (fx.isAST(S.Equal) || fx.isRuleAST()) {
        // differentiate both sides of an equation or a rule; RuleDelayed holds its right side
        return ((IAST) fx).mapThreadEvaled(engine, F.ast(fx.head(), 2), ast, 1);
      }

      if (!(isDerivativeVariable(x) || x.isList())) {
        // `1` is not a valid variable.
        return Errors.printMessage(ast.topHead(), "ivar", F.list(x), engine);
      }

      if (isInequality(fx) && !fx.isFree(x.isList() ? x.first() : x, true)) {
        // the derivative of a truth value isn't defined, only the one of order 0
        return x.isList2() && x.second().isZero() && isDerivativeVariable(x.first()) ? fx : F.NIL;
      }

      if (fx.isInactiveFunction(S.Integrate) && fx.argSize() >= 2 && isDerivativeVariable(x)) {
        return inactiveIntegrate((IAST) fx, x, engine);
      }

      if (fx.isList()) {
        IAST list = (IAST) fx;
        // thread over first list
        return list.mapThreadEvaled(engine, F.ListAlloc(list.size()), ast, 1);
      }

      if (fx.isSparseArray()) {
        if (x.isList() && x.first().isList()) {
          // the gradient adds a dimension
          return F.D(fx.normal(false), x);
        }
        final IExpr variable = x;
        return ((SparseArrayExpr) fx).map(element -> engine.evaluate(F.D(element, variable)));
      }

      if (fx.isAST(S.Indexed, 3) && !fx.first().isList() && isDerivativeVariable(x)
          && !(fx.first() instanceof IArraySymbol) && !fx.first().isFree(x, true)
          && fx.second().isFree(x, true)) {
        // the component of a list valued function: the component of its derivative
        return F.binaryAST2(S.Indexed, F.D(fx.first(), x), fx.second());
      }
      if (x instanceof IArraySymbol) {
        // differentiating by a whole vector, matrix or array; an unsupported case has to stay
        // unevaluated rather than fall through to the scalar rules below
        return ArrayDerivative.arrayD(fx, (IArraySymbol) x, engine);
      }
      if (fx.isAST1() && fx.head() instanceof IArraySymbol && !fx.isFree(x, true)) {
        // a vector, matrix or array valued function like MatrixSymbol("a", {m,n})[x]; its
        // derivative is written with Derivative just as for a function symbol
        IExpr arg1 = fx.first();
        if (!SymbolicArrayUtil.isArrayValued(arg1)) {
          IAST derivative = Derivative.createDerivative(1, fx.head(), arg1);
          return x.equals(arg1) ? derivative : F.Times(F.D(arg1, x), derivative);
        }
      }
      if (fx.isAST() && ArrayDerivative.isArrayHead(fx.head()) && !fx.isFree(x, true)) {
        // an array valued function of a scalar; the product rule of a Dot has to keep the order of
        // its factors, so this must run before the generic Derivative chain rule
        IExpr arrayResult = ArrayDerivative.dArrayValuedInScalar((IAST) fx, x, engine);
        if (arrayResult.isPresent()) {
          return arrayResult;
        }
      }
      if (x.isList()) {
        // D[fx_, {...}]
        IAST xList = (IAST) x;
        if (xList.isEmpty()) {
          // no differentiation at all
          return fx;
        }
        if (xList.isAST1() && xList.arg1().isListOfLists()) {
          IAST subList = (IAST) xList.arg1();
          IASTAppendable result = F.ListAlloc(subList.size());
          result.appendArgs(subList.size(), i -> F.D(fx, F.list(subList.get(i))));
          return result;
        } else if (xList.isAST1() && xList.arg1().isList()) {
          IAST subList = (IAST) xList.arg1();
          return subList.mapLeft(F.ListAlloc(), (a, b) -> engine.evaluateNIL(F.D(a, b)), fx);
        } else if (xList.isAST1() && isDerivativeVariable(xList.arg1())) {
          // D(f, {x}) is the first derivative D(f, {x, 1})
          return engine.evaluateNIL(F.D(fx, xList.arg1()));
        } else if (xList.isAST2()) {
          IExpr xListN = xList.arg2();
          if (xList.arg1().isList()) {
            x = F.list(xList.arg1());
          } else {
            x = xList.arg1();
            if (!isDerivativeVariable(x)) {
              // `1` is not a valid variable.
              return Errors.printMessage(ast.topHead(), "ivar", F.list(x), engine);
            }
            if (fx.isAST()) {
              if (xListN.isNegativeResult()
                  || (!xListN.isInteger() && xListN.isNumericFunction())) {
                // Multiple derivative specifier `1` does not have the form {variable, n} where n is
                // a symbolic expression or a non-negative integer.
                return Errors.printMessage(S.D, "dvar", F.List(xList), engine);
              }
            }
          }
          IExpr arg2 = xListN;
          int n = arg2.toMachineInt();
          if (arg2.isInteger() && arg2.isPositive() && (n < 0 || n > LARGE_ORDER)) {
            // the closed form for a symbolic order: the derivative of order 10^6 of Sin(x) is
            // Sin(x+500000*Pi) without a million steps
            IExpr closedForm = largeOrderDerivative(fx, x, arg2, engine);
            if (closedForm.isPresent()) {
              return closedForm;
            }
            if (n < 0) {
              // an order beyond the machine integers isn't differentiated step by step
              return F.NIL;
            }
          }
          if (n >= 0) {
            if (fx.isTimes() && fx.argSize() >= 2 && x.isVariable()) {
              IAST timesAST = (IAST) fx;
              int k = timesAST.argSize();
              final IExpr v = x;
              IASTAppendable[] filter = timesAST.filter(m -> m.isFree(v));
              if (filter[0].size() > 1) {
                if (n > 0 && filter[1].isEmpty()) {
                  return F.C0;
                }
                IExpr derivative = engine.evaluate(F.D(filter[1], xList));
                // an inexact constant factor keeps the zero exact
                return derivative.isZero() ? derivative : F.Times(filter[0], derivative);
              }
              int binomialArg1 = n + k - 1;
              if (binomialArg1 < 0) {
                throw new ASTElementLimitExceeded(binomialArg1);
              }
              long numberOfTerms = LongMath.binomial(binomialArg1, k - 1);
              if (numberOfTerms > Config.MAX_AST_SIZE || numberOfTerms >= Integer.MAX_VALUE) {
                throw new ASTElementLimitExceeded(numberOfTerms);
              }
              return DLeibnitzRule.nThDerivative(timesAST, x, n, (int) numberOfTerms, engine);
            }
            if (n >= 2 && n <= MAX_FAA_DI_BRUNO_ORDER && fx.isAST1() && fx.head().isSymbol()
                && !fx.first().isList() && !fx.first().isFree(x, true)) {
              IExpr head = fx.head();
              if (head == S.Boole) {
                return F.C0;
              }
              IExpr gx = fx.first();
              IExpr faaDiBrunoResult = faaDiBrunoChainRule(head, gx, x, n, ast, engine);
              if (!faaDiBrunoResult.isNIL()) {
                return faaDiBrunoResult;
              }
            }

            IExpr temp = fx;
            for (int i = 0; i < n; i++) {
              engine.checkTimeLimit();
              temp = S.D.ofNIL(engine, temp, x);
              if (temp.isNIL() || temp.isZero()) {
                return temp;
              }
              // Prune AST explosion by grouping like-terms and expanding products
              // before feeding the AST into the next derivative iteration.
              if (i < n - 1 && temp.isAST() && temp.leafCount() > 64) {
                temp = engine.evaluate(F.Expand(temp));
              }
            }
            return temp;
          }
          if (arg2.isFree(num -> num.isNumber(), false)) {
            if (fx instanceof ASTSeriesData) {
              return F.NIL;
            }
            if (fx.isFree(x, true)) {
              // Piecewise({{fx, arg2 == 0}}, 0)
              return F.Piecewise(F.list(F.list(fx, F.Equal(arg2, F.C0))), F.C0);
            }
            if (fx.equals(x)) {
              // Piecewise({{fx, arg2 == 0}, {1, arg2 == 1}}, 0)
              return F.Piecewise(
                  F.list(F.list(fx, F.Equal(arg2, F.C0)), F.list(F.C1, F.Equal(arg2, F.C1))), F.C0);
            }
            if (fx.isPlus()) {
              // D(a_+b_+c_,x_) -> D(a,x)+D(b,x)+D(c,x)
              return fx.mapThread(F.D(F.Slot1, xList), 1);
            }
            if (fx.isTimes()) {
              IAST timesAST = (IAST) fx;
              final IExpr v = x;
              IASTAppendable[] filter = timesAST.filter(m -> m.isFree(v));
              if (filter[0].argSize() > 0) {
                return F.Times(filter[0], F.D(filter[1].oneIdentity1(), xList));
              }
            }
            if (fx.isPower() && fx.base().isE() && fx.exponent().equals(x)) {
              // D(E^x, x) -> E^x
              return F.Power(S.E, x);
            }
            if (arg2.isSymbol()) {
              // D(Sin(x)*Cos(x), {x, n}) -> 2^(-1+n)*Sin(2*x+1/2*n*Pi)
              IExpr closedForm = DSymbolicOrder.nThDerivative(fx, x, arg2, engine);
              if (closedForm.isPresent()) {
                return closedForm;
              }
            }
            if (fx.isTimes()) {
              return F.NIL;
            }
            if (arg2.isSymbol() && fx.isAST() && isSymbolicOrderHead(fx.head())) {
              // D(f(a, x, b), {x, n}) -> Derivative(0, n, 0)[f][a, x, b]; like in Mathematica a
              // compound order like n-1 stays unevaluated
              return createDerivativeN(fx.head(), (IAST) fx, x, arg2);
            }
            return F.NIL;
          }
          if (!isDerivativeVariable(x)) {
            // `1` is not a valid variable.
            return Errors.printMessage(ast.topHead(), "ivar", F.list(x), engine);
          }
          if (arg2.isAST()) {
            return F.NIL;
          }
          // Multiple derivative specifier `1` does not have the form {variable, n} where n is a
          // symbolic expression or a non-negative integer.
          return Errors.printMessage(ast.topHead(), "dvar", F.list(xList), engine);
        }
        if (xList.argSize() > 2) {
          // a specifier like {x, 1, 2} has too many elements
          return Errors.printMessage(ast.topHead(), "dvar", F.list(xList), engine);
        }
        return F.NIL;
      }

      if (!isDerivativeVariable(x)) {
        // `1` is not a valid variable.
        return Errors.printMessage(ast.topHead(), "ivar", F.list(x), engine);
      }
      return binaryD(fx, x, ast, engine);
    } catch (final ValidateException ve) {
      // int number validation
      return Errors.printMessage(S.D, ve, engine);
    }
  }

  /**
   * Evaluate <code>D(functionOfX, x)</code> for some general cases.
   *
   * @param functionOfX the function of <code>x</code>
   * @param x derive w.r.t this variable
   * @param ast
   * @param engine
   * @return
   */
  /** The order from which a closed form for a symbolic order is tried first. */
  private static final int LARGE_ORDER = 64;

  /** The largest order for the Faa di Bruno formula, which needs all lower derivatives. */
  private static final int MAX_FAA_DI_BRUNO_ORDER = 1000;

  /**
   * The derivative of a large integer order <code>n</code> from the closed form for a symbolic
   * order, or <code>0</code> for a polynomial of a lower degree.
   *
   * @return {@link F#NIL} if there is no closed form
   */
  @AllowNIL
  private static IExpr largeOrderDerivative(IExpr fx, IExpr x, IExpr n, EvalEngine engine) {
    if (x.isSymbol() && fx.isPolynomial(x)) {
      IExpr degree = engine.evaluate(F.Exponent(fx, x));
      return degree.isInteger() && engine.evalTrue(F.Less(degree, n)) ? F.C0 : F.NIL;
    }
    ISymbol k = F.Dummy("k");
    IExpr closedForm = DSymbolicOrder.nThDerivative(fx, x, k, engine);
    if (closedForm.isNIL() || closedForm.has(S.Derivative, true)) {
      return F.NIL;
    }
    return engine.evaluate(F.subst(closedForm, k, n));
  }

  /**
   * The derivative of <code>r(x) = Root(p(#, x)&amp;, k)</code> by implicit differentiation of
   * <code>p(r(x), x) == 0</code>: <code>-p_x/p_t</code> at <code>t = r(x)</code>, where the root is
   * simple.
   *
   * @return {@link F#NIL} if the index of the root depends on <code>x</code> or <code>p</code> has
   *         no root variable
   */
  private static @AllowNIL IExpr dRoot(IAST root, IExpr x, EvalEngine engine) {
    for (int i = 2; i < root.size(); i++) {
      if (!root.get(i).isFree(x, true)) {
        return F.NIL;
      }
    }
    final ISymbol t = F.Dummy("t");
    final IExpr p = engine.evaluate(F.unaryAST1(root.arg1(), t));
    final IExpr pt = engine.evaluate(F.D(p, t));
    if (pt.isZero()) {
      return F.NIL;
    }
    final IExpr px = engine.evaluate(F.D(p, x));
    return engine.evaluate(F.subst(F.Times(F.CN1, px, F.Power(pt, F.CN1)), t, root));
  }

  private static IExpr binaryD(final IExpr functionOfX, IExpr x, final IAST ast,
      EvalEngine engine) {
    int[] dim = functionOfX.isPiecewise();
    if (dim != null) {
      return dPiecewise(dim, (IAST) functionOfX, x, ast, engine);
    }
    if (functionOfX.isAST(S.UnitBox, 2)) {
      // constant, with a jump at both ends
      IExpr u = functionOfX.first();
      IASTMutable innerD = ast.copy();
      innerD.set(1, u);
      return F.Times(innerD, F.Piecewise(F.list(F.list(S.Indeterminate,
          F.Or(F.Equal(u, F.C1D2), F.Equal(u, F.CN1D2)))), F.C0));
    }
    if (functionOfX.isAST(S.Ramp, 2) || functionOfX.isAST(S.Clip, 2)
        || functionOfX.isAST(S.Clip, 3) && functionOfX.second().isList2()
        || functionOfX.isAST(S.Clip, 4) && functionOfX.second().isList2()
            && ((IAST) functionOfX).arg3().isList2()) {
      IExpr u = functionOfX.first();
      IAST pieces;
      IExpr defaultValue = u;
      if (functionOfX.isAST(S.Ramp)) {
        pieces = F.list(F.list(u, F.GreaterEqual(u, F.C0)));
        defaultValue = F.C0;
      } else {
        IExpr min = functionOfX.isAST1() ? F.CN1 : functionOfX.second().first();
        IExpr max = functionOfX.isAST1() ? F.C1 : functionOfX.second().second();
        // Clip(u, {min, max}, {below, above})
        IExpr limits = functionOfX.argSize() == 3 ? ((IAST) functionOfX).arg3() : F.list(min, max);
        pieces = F.list(F.list(limits.first(), F.Less(u, min)),
            F.list(limits.second(), F.Greater(u, max)));
      }
      return dPiecewise(null, F.Piecewise(pieces, defaultValue), x, ast, engine);
    }
    if ((functionOfX.isAST(S.And) || functionOfX.isAST(S.Or)) && functionOfX.argSize() > 0) {
      // a logical function is differentiated argument by argument
      return ((IAST) functionOfX).map(argument -> {
        IASTMutable argumentD = ast.copy();
        argumentD.set(1, argument);
        return argumentD;
      }, 1);
    }
    if ((functionOfX.isAST(S.If, 4, 5) && !functionOfX.first().isFree(x))
        || (functionOfX.isAST(S.Which) && functionOfX.argSize() >= 2
            && (functionOfX.argSize() & 1) == 0)) {
      // every branch is differentiated; the conditions stay. If(c, a, b, u) has the value u where
      // c is neither True nor False
      IASTMutable branchesD = ((IAST) functionOfX).copy();
      int step = functionOfX.isAST(S.If) ? 1 : 2;
      for (int i = 2; i <= functionOfX.argSize(); i += step) {
        IASTMutable branchD = ast.copy();
        branchD.set(1, functionOfX.getAt(i));
        // If and Which hold their branches: the derivatives are evaluated here
        branchesD.set(i, engine.evaluate(branchD));
      }
      return branchesD;
    }
    if (functionOfX.isAST(S.ConditionalExpression, 3)) {
      // the derivative of the expression, valid under the same condition
      IASTMutable conditionalD = ast.copy();
      conditionalD.set(1, functionOfX.first());
      return F.ConditionalExpression(conditionalD, functionOfX.second());
    }
    if ((functionOfX.isAST(S.Max) || functionOfX.isAST(S.Min)) && functionOfX.argSize() > 1
        && functionOfX.isFree(IExpr::isInexactNumber, true)
        && ((IAST) functionOfX).forAll(arg -> {
          IExpr variables = engine.evaluate(F.Variables(arg));
          return variables.isEmpty() || variables.equals(F.list(x));
        })) {
      // the pieces of Max(x, 1-x) and their kinks, where the derivative doesn't exist
      IExpr expanded = engine.evaluate(F.PiecewiseExpand(functionOfX));
      if (expanded.isPiecewise() != null) {
        IASTMutable piecewiseD = ast.copy();
        piecewiseD.set(1, expanded);
        return piecewiseD;
      }
    }

    if (functionOfX instanceof ASTSeriesData) {
      ASTSeriesData series = ((ASTSeriesData) functionOfX);
      if (series.expansionVariable().equals(x)) {
        final IExpr temp = series.derive(x);
        if (temp != null) {
          return temp;
        }
        return F.NIL;
      }
      // x is not the expansion variable.
      // If the entire series (coefficients + expansion point) is free of x, return 0.
      if (series.isFree(x, true)) {
        return F.C0;
      }
      // Otherwise differentiate through the series (chain rule on expansion point and/or
      // coefficient differentiation).
      final IExpr temp = series.derive(x);
      if (temp != null) {
        return temp;
      }
      return F.NIL;
    }
    if (functionOfX.has(e -> e instanceof DifferenceRootExpr
        && !((DifferenceRootExpr) e).toData().isFree(x, true), true)) {
      // the recurrence of a DifferenceRoot depends on x: no derivative, and not 0
      return F.NIL;
    }
    if (functionOfX.isFree(x, true)) {
      return freeOfX(functionOfX, engine);
    }

    if (functionOfX.equals(x)) {
      // D[x_,x_] -> 1
      engine.addTraceStep(() -> F.D(functionOfX, x), F.C1,
          F.List(S.D, F.$str("IdentityRule"), F.C1));
      return F.C1;
    }

    if (functionOfX.isAST()) {
      final IAST function = (IAST) functionOfX;
      IExpr head = function.head();

      // Dispatch using a switch statement on the symbol's ordinal value
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Plus:
            // D(a_+b_+c_,x_) -> D(a,x)+D(b,x)+D(c,x)
            IExpr plusResult = function.mapThread(F.D(F.Slot1, x), 1);
            if (plusResult.isPolynomial(x)) {
              return engine.addEvaluatedTraceStep(ast, plusResult, "PolynomialPowerRule");
            }
            // Apply the sum/difference rule $(f \pm g)' = f' \pm g'$.
            return engine.addEvaluatedTraceStep(ast, plusResult, "PlusRule");

          case ID.Times:
            // the product rule builds n products of n factors, it never expands them
            IExpr result =
                function.map(F.PlusAlloc(16), new BinaryBindIth1st(function, F.D(S.Null, x)));
            return engine.addEvaluatedTraceStep(F.D(function, x), result, S.D, F.$str("MulRule"));

          case ID.Power:
            return power(function, x, engine);

          case ID.Surd:
            // Surd(f,g)
            if (function.argSize() == 2) {
              return surd(function, x, engine);
            }
            break;

          case ID.Log:
            if (function.argSize() == 2) {
              if (function.isFreeAt(1, x)) {
                // D(Log(i_FreeQ(x), x_), z_):= (x*Log(a))^(-1)*D(x,z);
                IExpr res =
                    F.Times(F.Power(F.Times(function.arg2(), F.Log(function.arg1())), F.CN1),
                        F.D(function.arg2(), x));
                return engine.addEvaluatedTraceStep(F.D(function, x), res, "LogRule");
              }
            }
            break;

          case ID.HypergeometricPFQ:
            if (function.argSize() == 3 && function.first().isList()
                && function.second().isList()) {
              return hypergeometricPFQ(function, x);
            }
            break;

          case ID.HypergeometricPFQRegularized:
            if (function.argSize() == 3 && function.first().isList()
                && function.second().isList()) {
              return hypergeometricPFQRegularized(function, x);
            }
            break;

          case ID.MeijerG:
            if (function.argSize() == 3 || function.argSize() == 4) {
              return meijerG(function, x);
            }
            break;

          case ID.Integrate:
            if (function.argSize() >= 2) {
              IExpr integrateResult = integrate(function, x, engine);
              if (integrateResult.isPresent()) {
                return integrateResult;
              }
              return F.NIL;
            }
            break;

          case ID.Sum:
            if (function.argSize() >= 2) {
              return sum(function, x, engine);
            }
            break;

          case ID.Product:
            if (function.argSize() >= 2 && isIterationIndex(function, x)) {
              // the product doesn't depend on its own index
              return F.C0;
            }
            break;

          case ID.Boole:
            if (function.argSize() == 1) {
              return F.C0;
            }
            break;

          case ID.Root:
            if (function.argSize() >= 2 && function.arg1().isFunction()) {
              IExpr rootD = dRoot(function, x, engine);
              if (rootD.isPresent()) {
                return engine.addEvaluatedTraceStep(ast, rootD, "RootRule");
              }
            }
            break;

          case ID.RootSum:
            if (function.argSize() == 2) {
              IExpr f = function.arg1();
              IExpr form = function.arg2();
              // Evaluate derivation of the form inside the RootSum if the polynomial f is free of x
              if (f.isFree(x, true)) {
                ISymbol r = F.Dummy("r");
                IExpr formR = engine.evaluate(F.unaryAST1(form, r));
                IExpr chained = RootSum.derivativeInKernel(f, formR, r, x, engine);
                if (chained.isPresent()) {
                  return engine.addEvaluatedTraceStep(ast, chained, "RootSumRule");
                }
                IExpr dFormR = engine.evaluate(F.D(formR, x));

                // Safely construct a pure function trapping the dummy variable to prevent variable
                // collision
                IExpr newForm = F.Function(r, dFormR);
                // Force evaluation of the new RootSum so we return the resultant-resolved Rational
                // function
                IExpr rootSumResult = engine.evaluate(F.RootSum(f, newForm));
                return engine.addEvaluatedTraceStep(ast, rootSumResult, "RootSumRule");
              }
              IExpr moved = RootSum.derivativeWithRoots(f, form, x, engine);
              if (moved.isPresent()) {
                return engine.addEvaluatedTraceStep(ast, moved, "RootSumRule");
              }
            }
            break;
        }
      }

      if (head == S.Hold || head == S.HoldForm || head == S.HoldComplete
          || head == S.HoldPattern) {
        // a held expression is not a function of its contents
        return F.NIL;
      }
      if (head.isAST() && !head.head().isAST(S.Derivative) && !head.isFree(x, true)) {
        return compoundHeadD(function, x, engine);
      }
      final IExpr structured = listArgumentsD(function, x, engine);
      if (structured.isPresent()) {
        return structured;
      }
      if (function.isAST1() && isFunctionHead(function.head(), x)) {
        return chainRuleArg1(function, x, engine);
      }
      // the chain rule for f(a1, a2, ...) and Derivative(n1, n2, ...)[f][a1, a2, ...]
      return getDerivativeArgN(x, function, function.head(), engine);
    }
    return F.NIL;
  }

  /**
   * The derivative of <code>h(a)(g1, g2, ...)</code> whose head <code>h(a)</code> depends on
   * <code>x</code>: the chain rule through the arguments, as for an unknown function
   * <code>h(a)</code>, plus the derivative of the head applied to the arguments.
   * <code>D(g(x)(x), x) == Derivative(1)[g(x)][x] + Derivative(1)[g][x][x]</code>
   *
   * @return {@link F#NIL} if the head cannot be differentiated
   */
  private static IExpr compoundHeadD(final IAST function, final IExpr x, EvalEngine engine) {
    final IExpr head = function.head();
    IExpr dHead = engine.evaluate(F.D(head, x));
    if (dHead.isAST(S.D)) {
      // no derivative of the head; a DifferenceRoot whose recurrence depends on x is declined
      // before, in the test of the whole function
      return F.NIL;
    }
    IExpr throughArgs;
    if (function.isAST1()) {
      throughArgs = chainRuleArg1(function, x, engine);
      if (throughArgs.isNIL()) {
        return F.NIL;
      }
    } else {
      IASTAppendable plus = F.PlusAlloc(function.size());
      function.forEach(function.size(), (arg, i) -> {
        if (!arg.isFree(x)) {
          plus.append(F.Times(F.D(arg, x), createDerivative(i, head, function)));
        }
      });
      throughArgs = plus.oneIdentity0();
    }
    if (dHead.isZero()) {
      return throughArgs;
    }
    return F.Plus(throughArgs, function.setAtCopy(0, dHead));
  }

  /**
   * Differentiate the inert <code>Inactive(Integrate)(f, ...)</code> by the same rules as the active
   * integral, keeping every integral which is left inert:
   * <code>D(Inactive(Integrate)(f(t), {t, 1, y(x)}), x) == f(y(x))*y'(x)</code> and
   * <code>D(Inactive(Integrate)(f(t, x), {t, a, b}), x) ==
   * Inactive(Integrate)(D(f(t, x), x), {t, a, b})</code>, as in Mathematica. Without this the
   * general rule for a compound head took the iterator list for an argument.
   *
   * @return the derivative, or the unevaluated <code>D</code> ({@link F#NIL}) for an iterator the
   *         rule does not cover
   */
  private static IExpr inactiveIntegrate(final IAST inactive, final IExpr x, EvalEngine engine) {
    if (inactive.isFree(x, true)) {
      return F.C0;
    }
    IExpr active = integrate(inactive.setAtCopy(0, S.Integrate), x, engine);
    if (active.isNIL()) {
      return F.NIL;
    }
    // the integrals the rule builds are active ones; they must not be evaluated
    final IExpr inactiveHead = inactive.head();
    if (active.isAST(S.Integrate)) {
      return ((IAST) active).setAtCopy(0, inactiveHead);
    }
    if (active.isPlus()) {
      return ((IAST) active).map(term -> term.isAST(S.Integrate)
          ? ((IAST) term).setAtCopy(0, inactiveHead)
          : F.NIL);
    }
    return active;
  }

  /**
   * Differentiate <code>Integrate(f, {t, a, b})</code> or <code>Integrate(f, t)</code> with respect
   * to <code>x</code> by the Leibniz integral rule:
   *
   * <pre>
   * D(Integrate(f, {t, a, b}), x) = f(t = b)*D(b, x) - f(t = a)*D(a, x) + Integrate(D(f, x), {t, a, b})
   * </pre>
   *
   * <p>
   * <code>Integrate</code> holds its arguments, so the derivative of the integrand is evaluated
   * before it is put back under the integral sign.
   *
   * @param integrate an <code>Integrate(...)</code> expression which isn't free of <code>x</code>
   * @param x the differentiation variable
   * @param engine the evaluation engine
   * @return {@link F#NIL} for an unsupported iterator
   */
  private static IExpr integrate(final IAST integrate, final IExpr x, EvalEngine engine) {
    final IExpr f = integrate.arg1();
    if (integrate.argSize() > 2) {
      // several iterators: only differentiate under the integral sign
      for (int i = 2; i < integrate.size(); i++) {
        if (!integrate.get(i).isFree(x, true)) {
          return F.NIL;
        }
      }
      return integrate.setAtCopy(1, engine.evaluate(F.D(f, x)));
    }
    final IExpr iterator = integrate.arg2();
    if (iterator.isVariable()) {
      if (iterator.equals(x)) {
        // D(Integrate(f, x), x) -> f
        return f;
      }
      return F.Integrate(engine.evaluate(F.D(f, x)), iterator);
    }
    // the bound variable may be an indexed one like DSolve's K(1)
    if (!iterator.isList3() || !isDerivativeVariable(iterator.first())) {
      return F.NIL;
    }
    final IAST list = (IAST) iterator;
    final IExpr t = list.arg1();
    final IExpr lower = list.arg2();
    final IExpr upper = list.arg3();
    if (t.equals(x)) {
      // the integration variable is bound, the value doesn't depend on it
      return lower.isFree(x, true) && upper.isFree(x, true) ? F.C0 : F.NIL;
    }
    if (!lower.isFree(t, true) || !upper.isFree(t, true)) {
      return F.NIL;
    }
    IASTAppendable plus = F.PlusAlloc(3);
    if (!upper.isFree(x, true)) {
      plus.append(F.Times(F.subst(f, arg -> arg.equals(t) ? upper : F.NIL), F.D(upper, x)));
    }
    if (!lower.isFree(x, true)) {
      plus.append(
          F.Times(F.CN1, F.subst(f, arg -> arg.equals(t) ? lower : F.NIL), F.D(lower, x)));
    }
    if (!f.isFree(x, true)) {
      plus.append(F.Integrate(engine.evaluate(F.D(f, x)), list));
    }
    return plus.oneIdentity0();
  }

  /**
   * Differentiate <code>Sum(f, iterators...)</code> with respect to <code>x</code>, if all
   * iterators are free of <code>x</code>:
   *
   * <pre>
   * D(Sum(f, {k, a, b}), x) = Sum(D(f, x), {k, a, b})
   * </pre>
   *
   * @param sum a <code>Sum(...)</code> expression
   * @param x the differentiation variable
   * @param engine the evaluation engine
   * @return <code>0</code> if <code>x</code> is a summation index, {@link F#NIL} if an iterator
   *         depends on <code>x</code>
   */
  private static @AllowNIL IExpr sum(final IAST sum, final IExpr x, EvalEngine engine) {
    if (isIterationIndex(sum, x)) {
      // x is the index of an iterator: the sum doesn't depend on it
      return F.C0;
    }
    for (int i = 2; i < sum.size(); i++) {
      if (!sum.get(i).isFree(x, true)) {
        return F.NIL;
      }
    }
    // Sum holds its arguments, so the summand is evaluated here
    return sum.setAtCopy(1, engine.evaluate(F.D(sum.arg1(), x)));
  }

  /**
   * Whether <code>x</code> is the index of an iterator of <code>Sum(f, iterators...)</code> or
   * <code>Product(f, iterators...)</code> whose limits, and the iterators before it, are free of
   * <code>x</code>.
   */
  private static boolean isIterationIndex(final IAST sumOrProduct, final IExpr x) {
    for (int i = 2; i < sumOrProduct.size(); i++) {
      IExpr iterator = sumOrProduct.get(i);
      if (!iterator.isFree(x, true)) {
        return iterator.isList() && iterator.argSize() >= 2 && iterator.first().equals(x)
            && ((IAST) iterator).rest().isFree(x, true);
      }
    }
    return false;
  }

  /**
   * Computes the n-th derivative of a composite function f(g(x)) using Faà di Bruno's formula via
   * BellY partial polynomials.
   * 
   * @param head the outer function symbol or expression (f)
   * @param gx the inner function expression (g(x))
   * @param x the variable of differentiation
   * @param n the order of differentiation
   * @param ast the original AST for error tracking
   * @param engine the evaluation engine
   * @return the n-th derivative expression, or F.NIL if not applicable
   */
  private static IExpr faaDiBrunoChainRule(final IExpr head, final IExpr gx, final IExpr x, int n,
      final IAST ast, EvalEngine engine) {
    // We need the derivatives of g(x) from order 1 up to n for the BellY variables
    int varsSize = n;
    IASTAppendable gDerivatives = F.ListAlloc(varsSize);

    for (int m = 1; m <= n; m++) {
      IExpr gDeriv = engine.evaluate(F.D(gx, F.list(x, F.ZZ(m))));
      if (gDeriv.isZero() && m == 1) {
        return F.C0; // If g'(x) is 0, higher derivatives of the composition are 0
      }
      gDerivatives.append(gDeriv);
    }

    IASTAppendable sum = F.PlusAlloc(n);
    IExpr[][] cache = new IExpr[n + 1][n + 1];

    for (int k = 1; k <= n; k++) {
      // Component 1: The k-th derivative of the outer function evaluated at g(x) -> f^(k)(g(x))
      IAST fDerivativeHead = Derivative.createDerivative(k, head, gx);

      // Component 2: BellY(n, k, {g'(x), g''(x), ..., g^(n-k+1)(x)})
      // We pass the list of variables directly to the BellY implementation
      IExpr bellPoly = BellY.bellY(n, k, gDerivatives, ast, engine, cache, false);

      if (!bellPoly.isZero()) {
        sum.append(F.Times(fDerivativeHead, bellPoly));
      }
    }

    return engine.evaluate(sum);
  }

  private static IExpr freeOfX(final IExpr functionOfX, EvalEngine engine) {
    if (functionOfX.isFree(
        t -> (t instanceof IArraySymbol) || t.headInstanceOf(ISymbolicArray.class) != null,
        false)) {
      return F.C0;
    }
    IExpr dimensions = engine.evaluateNIL(F.TensorDimensions(functionOfX));
    if (dimensions.isList()) {
      return F.SymbolicZerosArray(dimensions);
    }
    return F.NIL;
  }

  private static IExpr power(final IAST function, IExpr x, EvalEngine engine) {
    // f ^ g
    final IExpr f = function.base();
    final IExpr g = function.exponent();
    if (g.isFree(x)) {
      if (g.isMinusOne()) {
        // -D(f,x) / (f^2)
        IExpr result = F.Times(F.CN1, F.D(f, x), F.Power(f, F.CN2));
        return engine.addEvaluatedTraceStep(F.D(function, x), result, "ReciprocalRule");
      }
      // g*D(f,y)*f^(g-1)
      IExpr result = F.Times(g, F.D(f, x), F.Power(f, g.dec()));
      return engine.addEvaluatedTraceStep(F.D(function, x), result, "PowerRule");
    }
    if (f.isFree(x)) {
      if (f.isE()) {
        IExpr result = F.Times(F.D(g, x), F.Exp(g));
        return engine.addEvaluatedTraceStep(F.D(function, x), result, "ExpRule");
      }
      // D(g,y)*Log(f)*f^g
      IExpr result = F.Times(F.D(g, x), F.Log(f), F.Power(f, g));
      return engine.addEvaluatedTraceStep(F.D(function, x), result, "LogRule");
    }

    // D[f_^g_,y_]:= f^g*(((g*D[f,y])/f)+Log[f]*D[g,y])
    final IASTAppendable resultList = F.TimesAlloc(2);
    resultList.append(F.Power(f, g));
    resultList
        .append(F.Plus(F.Times(g, F.D(f, x), F.Power(f, F.CN1)), F.Times(F.Log(f), F.D(g, x))));
    return engine.addEvaluatedTraceStep(F.D(function, x), resultList, "PowerRule");
  }

  private static IExpr surd(final IAST function, IExpr x, EvalEngine engine) {
    final IExpr f = function.base();
    if (function.exponent().isInteger()) {
      final IInteger g = (IInteger) function.exponent();
      if (g.isMinusOne()) {
        IExpr result = F.Times(F.CN1, F.D(f, x), F.Power(f, F.CN2));
        return engine.addEvaluatedTraceStep(F.D(function, x), result, "PowerRule");

      }
      final IRational gInverse = g.inverse();
      if (g.isNegative()) {
        if (g.isEven()) {
          IExpr result = F.Times(gInverse, F.D(f, x), F.Power(F.Surd(f, g.negate()), g.dec()));
          return engine.addEvaluatedTraceStep(F.D(function, x), result, "PowerRule");

        }
        IExpr result =
            F.Times(gInverse, F.D(f, x), F.Power(f, F.CN1), F.Power(F.Surd(f, g.negate()), F.CN1));
        return engine.addEvaluatedTraceStep(F.D(function, x), result, "PowerRule");

      }
      return F.Times(gInverse, F.D(f, x), F.Power(F.Surd(f, g), g.dec().negate()));
    }
    return F.NIL;
  }

  /**
   * <code>D(MeijerG({{an},{ap}}, {{bm},{bq}}, z), z)</code> is a G-function with all parameters
   * smaller by <code>1</code> and one more pair: <code>-1</code> in front of <code>an</code> and
   * <code>0</code> in front of <code>bq</code>. For the generalized function
   * <code>MeijerG(..., z, r)</code> all parameters are smaller by <code>r</code>, with
   * <code>-r</code> in front of <code>ap</code>, <code>1-r</code> in front of <code>bm</code> and
   * the factor <code>-1/r</code>.
   */
  private static IExpr meijerG(final IAST function, IExpr x) {
    IExpr a = function.arg1();
    IExpr b = function.arg2();
    if (!a.isList2() || !b.isList2() || !a.first().isList() || !a.second().isList()
        || !b.first().isList() || !b.second().isList()) {
      return F.NIL;
    }
    IExpr r = function.argSize() == 4 ? function.arg4() : F.C1;
    if (!a.isFree(x) || !b.isFree(x) || !r.isFree(x)) {
      return F.NIL;
    }
    IAST an = (IAST) a.first();
    IAST ap = (IAST) a.second();
    IAST bm = (IAST) b.first();
    IAST bq = (IAST) b.second();
    IExpr z = function.arg3();
    IExpr minusR = F.Negate(r);
    IASTAppendable newAn = F.ListAlloc(an.argSize() + 1);
    IASTAppendable newAp = F.ListAlloc(ap.argSize() + 1);
    IASTAppendable newBm = F.ListAlloc(bm.argSize() + 1);
    IASTAppendable newBq = F.ListAlloc(bq.argSize() + 1);
    IExpr factor;
    if (function.argSize() == 3) {
      newAn.append(minusR);
      newBq.append(F.Subtract(F.C1, r));
      factor = F.Power(r, F.CN1);
    } else {
      newAp.append(minusR);
      newBm.append(F.Subtract(F.C1, r));
      factor = F.Negate(F.Power(r, F.CN1));
    }
    newAn.appendArgs(an.map(e -> F.Subtract(e, r)));
    newAp.appendArgs(ap.map(e -> F.Subtract(e, r)));
    newBm.appendArgs(bm.map(e -> F.Subtract(e, r)));
    newBq.appendArgs(bq.map(e -> F.Subtract(e, r)));
    IAST lists1 = F.list(newAn, newAp);
    IAST lists2 = F.list(newBm, newBq);
    IAST derivative = function.argSize() == 4 ? F.MeijerG(lists1, lists2, z, r)
        : F.MeijerG(lists1, lists2, z);
    return F.Times(factor, derivative, F.D(z, x));
  }

  private static IExpr hypergeometricPFQ(final IAST function, IExpr x) {
    IAST list1 = (IAST) function.first();
    IAST list2 = (IAST) function.second();
    if (list1.isFree(x) && list2.isFree(x)) {
      IExpr arg3 = function.arg3();
      if (list1.isEmpty() && list2.isEmpty()) {
        return F.Times(F.Exp(arg3), F.D(arg3, x));
      }
      IExpr timesNumerator = list1.argSize() == 0 ? F.C1 : list1.apply(S.Times, 1);
      IExpr timesDenominator = list2.argSize() == 0 ? F.C1 : list2.apply(S.Times, 1);
      IASTAppendable newList1 = F.ListAlloc(list1.argSize());

      for (int i = 1; i < list1.size(); i++) {
        newList1.append(F.Plus(F.C1, list1.get(i)));
      }
      IASTAppendable newList2 = F.ListAlloc(list2.argSize());
      for (int i = 1; i < list2.size(); i++) {
        newList2.append(F.Plus(F.C1, list2.get(i)));
      }
      return F.Times(timesNumerator, F.Power(timesDenominator, F.CN1), //
          F.HypergeometricPFQ(newList1, newList2, arg3), //
          F.D(arg3, x));
    }
    return F.NIL;
  }

  /**
   * <code>D(HypergeometricPFQRegularized(a, b, z), z)</code> is
   * <code>Times(a)*HypergeometricPFQRegularized(a+1, b+1, z)</code>: the factor
   * <code>1/Times(b)</code> of the unregularized derivative goes into the Gamma functions.
   */
  private static IExpr hypergeometricPFQRegularized(final IAST function, IExpr x) {
    IAST list1 = (IAST) function.first();
    IAST list2 = (IAST) function.second();
    if (!list1.isFree(x) || !list2.isFree(x)) {
      return F.NIL;
    }
    IASTAppendable newList1 = F.ListAlloc(list1.argSize());
    list1.forEach(a -> newList1.append(F.Plus(F.C1, a)));
    IASTAppendable newList2 = F.ListAlloc(list2.argSize());
    list2.forEach(b -> newList2.append(F.Plus(F.C1, b)));
    IExpr timesNumerator = list1.argSize() == 0 ? F.C1 : list1.apply(S.Times, 1);
    return F.Times(timesNumerator,
        F.HypergeometricPFQRegularized(newList1, newList2, function.arg3()),
        F.D(function.arg3(), x));
  }

  /**
   * Open the comparisons of a {@link S#Piecewise} condition which contain the differentiation
   * variable, i.e. rewrite <code>x&gt;=c</code> to <code>x&gt;c</code> and <code>x&lt;=c</code> to
   * <code>x&lt;c</code>.
   *
   * <p>
   * A piece is only differentiable in the interior of its condition - at the boundary the left and
   * the right derivative generally differ - so a closed range of the value becomes an open range of
   * the derivative. Comparisons which are free of the differentiation variable don't describe a
   * transition point and are left unchanged.
   *
   * @param condition the condition of a <code>Piecewise</code> piece
   * @param x the differentiation variable
   * @return the condition with the comparisons containing <code>x</code> opened
   */
  private static IExpr openCondition(IExpr condition, IExpr x) {
    if (condition.isFree(x, true)) {
      return condition;
    }
    if (condition.isAST(S.Equal)) {
      // a point of the differentiation variable has no interior
      return S.False;
    }
    if (condition.isAST(S.LessEqual)) {
      return ((IAST) condition).apply(S.Less);
    }
    if (condition.isAST(S.GreaterEqual)) {
      return ((IAST) condition).apply(S.Greater);
    }
    if (condition.isAST(S.Inequality)) {
      // Inequality(lhs, operator, expr, operator, rhs, ...) - the operators are at even indices
      IAST inequality = (IAST) condition;
      IASTMutable result = inequality.copy();
      for (int i = 2; i < inequality.size(); i += 2) {
        IExpr operator = inequality.get(i);
        if (operator == S.LessEqual) {
          result.set(i, S.Less);
        } else if (operator == S.GreaterEqual) {
          result.set(i, S.Greater);
        }
      }
      return result;
    }
    if (condition.isAnd() || condition.isOr()) {
      // Not() isn't mapped - opening the negated comparison would close the condition
      IAST logical = (IAST) condition;
      IASTMutable result = logical.copy();
      for (int i = 1; i < logical.size(); i++) {
        result.set(i, openCondition(logical.get(i), x));
      }
      return result;
    }
    return condition;
  }

  /** Whether <code>expr</code> is a pure function <code>body&amp;</code> with slots of its own. */
  private static boolean isSlotScope(IExpr expr) {
    return expr.isAST(S.Function) && (expr.argSize() == 1 || expr.first().equals(S.Null));
  }

  /**
   * Replace the <code>slot</code> of the pure function <code>expr</code> is the body of. The slots
   * of a pure function inside of <code>expr</code>, like the one of
   * <code>Root(#^5-#-1&amp;, 1)</code>, belong to that one and stay.
   */
  private static IExpr replaceSlot(IExpr expr, IExpr slot, ISymbol parameter) {
    return F.subst(expr, e -> e.equals(slot) ? parameter : isSlotScope(e) ? e : F.NIL);
  }

  /**
   * The derivative of a <code>Piecewise</code> function whose conditions are comparisons of the
   * differentiation variable <code>x</code> only. A piece holds where its condition is true and the
   * conditions before it are false; these regions are reduced to intervals of <code>x</code>, whose
   * interiors carry the derivatives of the pieces and of the default value. The boundary points get
   * the default <code>Indeterminate</code>.
   *
   * @return {@link F#NIL} if a condition depends on another variable or can't be reduced
   */
  private static IExpr dPiecewiseReduced(IAST list, IExpr defaultValue, IExpr x, IAST ast,
      EvalEngine engine) {
    if (x.isAST(S.Slot, 2)) {
      // the regions are reduced for a symbol, not for the parameter of a pure function
      ISymbol parameter = F.Dummy("x");
      IExpr reduced = dPiecewiseReduced((IAST) replaceSlot(list, x, parameter),
          replaceSlot(defaultValue, x, parameter), parameter,
          (IAST) replaceSlot(ast, x, parameter), engine);
      if (reduced.isNIL()) {
        return F.NIL;
      }
      reduced = engine.evaluate(reduced);
      if (reduced.has(e -> isSlotScope(e) && !e.isFree(parameter, true), true)) {
        // the slot would become the parameter of the inner function
        return F.NIL;
      }
      return F.subst(reduced, parameter, x);
    }
    IAST variableList = F.list(x);
    for (int i = 1; i < list.size(); i++) {
      if (!list.get(i).isList2() || list.get(i).second().has(S.Unequal)
          || !VariablesSet.getAlgebraicVariables(list.get(i).second()).equals(variableList)) {
        return F.NIL;
      }
    }
    List<PiecewiseRange> ranges = new ArrayList<>();
    IASTAppendable pwResult = F.ListAlloc(list.size() + 1);
    IASTAppendable previous = F.ast(S.Or, list.size());
    for (int i = 0; i < list.size(); i++) {
      IExpr value;
      IExpr region;
      if (i < list.size() - 1) {
        IExpr condition = list.get(i + 1).second();
        value = list.get(i + 1).first();
        region = previous.argSize() == 0 ? condition : F.And(condition, F.Not(previous.copy()));
        previous.append(condition);
      } else {
        value = defaultValue;
        region = F.Not(previous);
      }
      IExpr interval = engine.evalQuiet(F.Reduce(region, x, S.Reals));
      if (!interval.isFree(S.Reduce, true) || !interval.isFree(S.Not, true)) {
        return F.NIL;
      }
      if (interval.isFalse()) {
        continue;
      }
      IASTMutable piecewiseD = ast.copy();
      piecewiseD.set(1, value);
      IExpr derivative = engine.evaluate(piecewiseD);
      if (ranges != null && !PiecewiseRange.append(ranges, interval, x, value, derivative)) {
        ranges = null;
      }
      IExpr opened = engine.evaluate(openCondition(interval, x));
      if (!opened.isFalse()) {
        pwResult.append(F.list(derivative, opened));
      }
    }
    if (ranges != null) {
      IExpr joined = PiecewiseRange.join(ranges, x, engine);
      if (joined.isPresent()) {
        return joined;
      }
    }
    return F.Piecewise(pwResult, S.Indeterminate);
  }

  /** A range of <code>x</code> where a piecewise defined function has one of its pieces. */
  private static final class PiecewiseRange {
    /** The ends, <code>null</code> for an infinite one; both are the same for a point. */
    final IExpr lower;
    final IExpr upper;
    final double from;
    final double to;
    final boolean lowerClosed;
    final boolean upperClosed;
    final IExpr value;
    final IExpr derivative;

    PiecewiseRange(IExpr lower, boolean lowerClosed, IExpr upper, boolean upperClosed, IExpr value,
        IExpr derivative) {
      this.lower = lower;
      this.upper = upper;
      this.from = lower == null ? Double.NEGATIVE_INFINITY : lower.evalfNaN();
      this.to = upper == null ? Double.POSITIVE_INFINITY : upper.evalfNaN();
      this.lowerClosed = lowerClosed;
      this.upperClosed = upperClosed;
      this.value = value;
      this.derivative = derivative;
    }

    boolean isPoint() {
      return lower != null && lower.equals(upper);
    }

    boolean contains(double c) {
      return c > from && c < to || lowerClosed && c == from || upperClosed && c == to;
    }

    /**
     * Append the ranges of a reduced condition.
     *
     * @return <code>false</code> if the condition isn't a union of intervals with numeric ends
     */
    static boolean append(List<PiecewiseRange> ranges, IExpr condition, IExpr x, IExpr value,
        IExpr derivative) {
      if (condition.isOr()) {
        for (IExpr part : (IAST) condition) {
          if (!append(ranges, part, x, value, derivative)) {
            return false;
          }
        }
        return true;
      }
      IExpr[] ends = new IExpr[2];
      boolean[] closed = new boolean[2];
      if (!condition.isTrue()) {
        IAST comparisons = condition.isAnd() ? (IAST) condition : F.And(condition);
        for (IExpr comparison : comparisons) {
          if (!appendEnds(comparison, x, ends, closed)) {
            return false;
          }
        }
      }
      PiecewiseRange range =
          new PiecewiseRange(ends[0], closed[0], ends[1], closed[1], value, derivative);
      if (Double.isNaN(range.from) || Double.isNaN(range.to) || range.from > range.to
          || range.from == range.to && !range.isPoint()) {
        return false;
      }
      ranges.add(range);
      return true;
    }

    private static boolean appendEnds(IExpr comparison, IExpr x, IExpr[] ends, boolean[] closed) {
      if (comparison.isAST(S.Inequality) || comparison.isASTSizeGE(comparison.head(), 4)) {
        // a < x <= b
        IAST chain = (IAST) comparison;
        boolean inequality = chain.isAST(S.Inequality);
        int step = inequality ? 2 : 1;
        for (int i = 1; i + step < chain.size(); i += step) {
          IExpr operator = inequality ? chain.get(i + 1) : chain.head();
          if (!appendEnds(F.binaryAST2(operator, chain.get(i), chain.get(i + step)), x, ends,
              closed)) {
            return false;
          }
        }
        return true;
      }
      if (!comparison.isAST2()) {
        return false;
      }
      IExpr head = comparison.head();
      IExpr end = comparison.second();
      boolean swapped = false;
      if (!comparison.first().equals(x)) {
        if (!end.equals(x)) {
          return false;
        }
        end = comparison.first();
        swapped = true;
      }
      if (!end.isNumericFunction(true) || !end.isRealResult()) {
        return false;
      }
      if (head == S.Equal) {
        return setEnd(ends, closed, 0, end, true) && setEnd(ends, closed, 1, end, true);
      }
      if (head == S.Greater || head == S.GreaterEqual) {
        return setEnd(ends, closed, swapped ? 1 : 0, end, head == S.GreaterEqual);
      }
      if (head == S.Less || head == S.LessEqual) {
        return setEnd(ends, closed, swapped ? 0 : 1, end, head == S.LessEqual);
      }
      return false;
    }

    private static boolean setEnd(IExpr[] ends, boolean[] closed, int i, IExpr end,
        boolean isClosed) {
      if (ends[i] != null) {
        return false;
      }
      ends[i] = end;
      closed[i] = isClosed;
      return true;
    }

    private IExpr condition(IExpr x) {
      if (lower == null) {
        return upper == null ? S.True : F.Less(x, upper);
      }
      return upper == null ? F.Greater(x, lower) : F.Less(lower, x, upper);
    }

    /**
     * The derivative at the point <code>c</code> between the ranges <code>left</code> and
     * <code>right</code>, where the function has the value <code>center</code>.
     *
     * @return {@link F#NIL} if the function isn't continuous there, or if the derivatives of the
     *         two sides differ
     */
    private static @AllowNIL IExpr derivativeAt(PiecewiseRange left, IExpr center,
        PiecewiseRange right, IExpr c, IExpr x, EvalEngine engine) {
      IExpr value = at(center, x, c, engine);
      IExpr derivative = at(left.derivative, x, c, engine);
      if (isUndefined(value) || isUndefined(derivative)
          || !isSame(value, at(left.value, x, c, engine), engine)
          || !isSame(value, at(right.value, x, c, engine), engine)
          || !isSame(derivative, at(right.derivative, x, c, engine), engine)) {
        return F.NIL;
      }
      return derivative;
    }

    private static IExpr at(IExpr expr, IExpr x, IExpr c, EvalEngine engine) {
      return engine.evalQuiet(F.subst(expr, x, c));
    }

    private static boolean isUndefined(IExpr expr) {
      return expr.isIndeterminate() || !expr.isFree(e -> e.isDirectedInfinity(), true);
    }

    private static boolean isSame(IExpr a, IExpr b, EvalEngine engine) {
      return a.equals(b) || !isUndefined(b) && engine.evaluate(F.Subtract(a, b)).isPossibleZero(true);
    }

    /**
     * The derivative on the whole line: the ranges in ascending order, with the points between them
     * where the derivative exists. Neighbours with the same derivative are joined.
     *
     * @return {@link F#NIL} if the ranges don't cover the line
     */
    static @AllowNIL IExpr join(List<PiecewiseRange> all, IExpr x, EvalEngine engine) {
      List<PiecewiseRange> ranges = new ArrayList<>();
      for (PiecewiseRange range : all) {
        if (!range.isPoint()) {
          ranges.add(range);
        }
      }
      ranges.sort((a, b) -> Double.compare(a.from, b.from));
      int size = ranges.size();
      if (size == 0 || ranges.get(0).lower != null || ranges.get(size - 1).upper != null) {
        return F.NIL;
      }
      // the derivatives at the points between the ranges
      IExpr[] atPoints = new IExpr[size - 1];
      boolean isDifferentiable = true;
      for (int i = 0; i < size - 1; i++) {
        PiecewiseRange left = ranges.get(i);
        PiecewiseRange right = ranges.get(i + 1);
        if (left.to != right.from) {
          return F.NIL;
        }
        PiecewiseRange center = null;
        for (PiecewiseRange range : all) {
          if (range.contains(left.to)) {
            center = range;
            break;
          }
        }
        if (center == null) {
          return F.NIL;
        }
        atPoints[i] = derivativeAt(left, center.value, right, left.upper, x, engine);
        isDifferentiable &= atPoints[i].isPresent();
      }
      List<IExpr> values = new ArrayList<>();
      List<IASTAppendable> conditions = new ArrayList<>();
      for (int i = 0; i < size; i++) {
        PiecewiseRange range = ranges.get(i);
        addTo(values, conditions, range.derivative, range.condition(x));
        if (i < size - 1 && atPoints[i].isPresent()) {
          addTo(values, conditions, atPoints[i], F.Equal(x, range.upper));
        }
      }
      int pieces = isDifferentiable ? values.size() - 1 : values.size();
      IExpr last = isDifferentiable ? values.get(pieces) : S.Indeterminate;
      if (pieces == 0) {
        return last;
      }
      IASTAppendable result = F.ListAlloc(pieces);
      for (int i = 0; i < pieces; i++) {
        result.append(F.list(values.get(i), conditions.get(i).oneIdentity0()));
      }
      return F.Piecewise(result, last);
    }

    private static void addTo(List<IExpr> values, List<IASTAppendable> conditions, IExpr value,
        IExpr condition) {
      int last = values.size() - 1;
      if (last < 0 || !values.get(last).equals(value)) {
        values.add(value);
        conditions.add(F.ast(S.Or, 2));
        last++;
      }
      conditions.get(last).append(condition);
    }
  }

  private static IExpr dPiecewise(int[] dim, final IAST piecewiseFunction, final IExpr x,
      final IAST ast, EvalEngine engine) {

    IAST list = (IAST) piecewiseFunction.arg1();
    IExpr defaultValue = piecewiseFunction.argSize() > 1 ? piecewiseFunction.arg2() : F.C0;
    if (list.size() > 1 && list.forAll(row -> row.second().isFree(x, true))) {
      // the pieces don't change with x: each piece and the default value are differentiated
      // on their own
      return dPieces(list, defaultValue, ast, engine);
    }
    if (list.size() > 1) {
      IExpr reduced = dPiecewiseReduced(list, defaultValue, x, ast, engine);
      if (reduced.isPresent()) {
        return reduced;
      }
      if (list.isList1()) {
        IExpr punctured = dPunctured((IAST) list.arg1(), defaultValue, x, ast, engine);
        if (punctured.isPresent()) {
          return punctured;
        }
      }
      // the conditions can't be written as intervals
      return dPieces(list, defaultValue, ast, engine);
    }
    return F.NIL;
  }

  /** Whether a limit is a finite single value. */
  private static boolean isValue(IExpr limit) {
    return !PiecewiseRange.isUndefined(limit) && limit.isFree(S.Interval, true);
  }

  /**
   * The derivative of <code>Piecewise({{f, x!=c}}, value)</code>. At <code>c</code> it is the limit
   * of the derivative or of the difference quotient of <code>f</code> if <code>f</code> is
   * continuous there with the given value.
   *
   * @return {@link F#NIL} for other conditions
   */
  private static @AllowNIL IExpr dPunctured(IAST row, IExpr value, IExpr x, IAST ast,
      EvalEngine engine) {
    IExpr condition = row.second();
    if (!condition.isAST(S.Unequal, 3)) {
      return F.NIL;
    }
    boolean swapped = condition.second().equals(x);
    IExpr c = swapped ? condition.first() : condition.second();
    if (!swapped && !condition.first().equals(x) || !c.isFree(x, true)) {
      return F.NIL;
    }
    IASTMutable pieceD = ast.copy();
    pieceD.set(1, row.first());
    IExpr derivative = engine.evaluate(pieceD);
    IExpr atPoint = S.Indeterminate;
    // the default value is used at c only
    IExpr valueAtPoint = engine.evalQuiet(F.subst(value, x, c));
    if (isValue(valueAtPoint)) {
      IExpr limit = engine.evalQuiet(F.Limit(row.first(), F.Rule(x, c)));
      if (limit.isFree(S.Limit, true) && PiecewiseRange.isSame(limit, valueAtPoint, engine)) {
        IExpr slope = engine.evalQuiet(F.Limit(derivative, F.Rule(x, c)));
        if (!slope.isFree(S.Limit, true) || !isValue(slope)) {
          // the derivative may exist where it isn't continuous
          slope = engine.evalQuiet(F.Limit(
              F.Divide(F.Subtract(row.first(), valueAtPoint), F.Subtract(x, c)), F.Rule(x, c)));
        }
        if (slope.isFree(S.Limit, true) && isValue(slope)) {
          atPoint = slope;
        }
      }
    }
    return F.Piecewise(F.list(F.list(derivative, condition)), atPoint);
  }

  /**
   * The derivatives of the pieces and of the default value under the same conditions. Neighbours
   * with the same derivative are joined.
   */
  private static IExpr dPieces(IAST list, IExpr defaultValue, IAST ast, EvalEngine engine) {
    IASTAppendable result = F.ListAlloc(list.size());
    for (int i = 1; i < list.size(); i++) {
      IASTMutable piecewiseD = ast.copy();
      piecewiseD.set(1, list.get(i).first());
      IExpr derivative = engine.evaluate(piecewiseD);
      int last = result.argSize();
      if (last > 0 && result.get(last).first().equals(derivative)) {
        result.set(last, F.list(derivative,
            F.Or(result.get(last).second(), list.get(i).second())));
      } else {
        result.append(F.list(derivative, list.get(i).second()));
      }
    }
    IASTMutable defaultD = ast.copy();
    defaultD.set(1, defaultValue);
    // Piecewise holds its default value
    return F.Piecewise(result, engine.evaluate(defaultD));
  }

  /**
   * Normalize the value of the {@link S#NonConstants} option to a list of expressions.
   *
   * @param nonConstants the option value
   * @return an empty list if no &quot;non constant&quot; expressions were specified
   */
  private static IAST normalizeNonConstants(IExpr nonConstants) {
    if (nonConstants.isList()) {
      return (IAST) nonConstants;
    }
    if (nonConstants == S.None || nonConstants == S.Automatic || nonConstants.isFalse()) {
      return F.CEmptyList;
    }
    return F.list(nonConstants);
  }

  /**
   * Differentiate <code>dAST</code> under the assumption, that all expressions in
   * <code>nonConstantsList</code> depend on the differentiation variables.
   *
   * <p>
   * Every <code>ui</code> from <code>nonConstantsList</code> is temporarily replaced by
   * <code>gi(x1, x2, ...)</code> for a fresh &quot;dummy&quot; symbol <code>gi</code> and the
   * differentiation variables <code>x1, x2, ...</code>. That way the usual derivative rules can be
   * used unchanged. In the result the generated <code>Derivative(...)[gi][x1, x2, ...]</code>
   * expressions are mapped back to unevaluated <code>D(ui, ..., NonConstants-&gt;{...})</code>
   * expressions.
   *
   * @param dAST the <code>D(f, x, ...)</code> expression without the option rules
   * @param nonConstantsList the expressions which depend on the differentiation variables
   * @param originalAST the original <code>D(...)</code> expression including the option rules
   * @param engine the evaluation engine
   * @return {@link F#NIL} if no evaluation was possible
   */
  private static IExpr nonConstantsD(final IAST dAST, final IAST nonConstantsList,
      final IAST originalAST, EvalEngine engine) {
    final IExpr fx = dAST.arg1();
    Set<IExpr> variables = new LinkedHashSet<IExpr>();
    for (int i = 2; i < dAST.size(); i++) {
      collectVariables(dAST.get(i), variables);
    }
    if (variables.isEmpty()) {
      return evaluateD(dAST, engine);
    }

    Map<IExpr, IExpr> forward = new HashMap<IExpr, IExpr>();
    Map<IExpr, IExpr> backward = new HashMap<IExpr, IExpr>();
    for (int i = 1; i < nonConstantsList.size(); i++) {
      IExpr u = nonConstantsList.get(i);
      if (variables.contains(u) || fx.isFree(u, true)) {
        // a differentiation variable can't be a "non constant" expression and an expression which
        // doesn't occur in `fx` doesn't have to be substituted
        continue;
      }
      ISymbol dummy = F.Dummy();
      IASTAppendable dummyFunction = F.ast(dummy, variables.size());
      for (IExpr variable : variables) {
        dummyFunction.append(variable);
      }
      forward.put(u, dummyFunction);
      backward.put(dummy, u);
    }
    if (forward.isEmpty()) {
      return evaluateD(dAST, engine);
    }

    IASTAppendable dCall = F.ast(S.D, dAST.size());
    dCall.append(F.subst(fx, forward));
    for (int i = 2; i < dAST.size(); i++) {
      dCall.append(dAST.get(i));
    }
    IExpr result = engine.evaluate(dCall);
    IExpr backSubstituted = backSubstitute(result, backward, nonConstantsList);
    if (backSubstituted.isNIL() || backSubstituted.equals(originalAST)) {
      return F.NIL;
    }
    return backSubstituted;
  }

  /**
   * Replace the generated &quot;dummy functions&quot; in <code>expr</code> by the original
   * expressions of the {@link S#NonConstants} option.
   *
   * @param expr
   * @param backward maps a generated dummy symbol to the original expression
   * @param nonConstantsList the value of the {@link S#NonConstants} option
   * @return
   */
  private static IExpr backSubstitute(IExpr expr, final Map<IExpr, IExpr> backward,
      final IAST nonConstantsList) {
    return F.subst(expr, node -> {
      IAST[] deriv = node.isDerivative();
      if (deriv != null) {
        if (deriv[2] != null) {
          IExpr original = backward.get(deriv[1].arg1());
          if (original != null) {
            return derivativeAsD(deriv[0], deriv[2], original, nonConstantsList);
          }
        }
        return F.NIL;
      }
      if (node.isAST(S.D) && node.size() > 2 && !node.isFree(x -> backward.containsKey(x), true)) {
        // an unevaluated D(...) expression which still contains a dummy function
        IASTAppendable dResult = F.ast(S.D, node.size() + 1);
        boolean hasOption = false;
        for (int i = 1; i < node.size(); i++) {
          IExpr arg = node.get(i);
          if (i > 1 && arg.isRuleAST() && arg.first() == S.NonConstants) {
            hasOption = true;
            dResult.append(F.Rule(S.NonConstants, nonConstantsList));
          } else {
            dResult.append(backSubstitute(arg, backward, nonConstantsList));
          }
        }
        if (!hasOption) {
          dResult.append(F.Rule(S.NonConstants, nonConstantsList));
        }
        return dResult;
      }
      if (node.isAST() && backward.containsKey(node.head())) {
        return backward.get(node.head());
      }
      IExpr original = backward.get(node);
      return original == null ? F.NIL : original;
    });
  }

  /**
   * Map <code>Derivative(n1, n2, ...)[gi][x1, x2, ...]</code> back to an unevaluated
   * <code>D(ui, ..., NonConstants-&gt;{...})</code> expression.
   *
   * @param orders the <code>Derivative(n1, n2, ...)</code> part
   * @param args the arguments <code>x1, x2, ...</code> of the derivative
   * @param original the original expression <code>ui</code> of the {@link S#NonConstants} option
   * @param nonConstantsList the value of the {@link S#NonConstants} option
   * @return
   */
  private static IExpr derivativeAsD(final IAST orders, final IAST args, final IExpr original,
      final IAST nonConstantsList) {
    IASTAppendable dResult = F.ast(S.D, args.size() + 1);
    dResult.append(original);
    for (int i = 1; i < args.size(); i++) {
      IExpr n = orders.get(i);
      if (n.isZero()) {
        continue;
      }
      if (n.isOne()) {
        dResult.append(args.get(i));
      } else {
        dResult.append(F.list(args.get(i), n));
      }
    }
    if (dResult.argSize() == 1) {
      // all derivative orders are 0
      return original;
    }
    dResult.append(F.Rule(S.NonConstants, nonConstantsList));
    return dResult;
  }

  /**
   * Collect the differentiation variables of a single <code>D(f, spec)</code> variable
   * specification <code>spec</code>.
   *
   * @param spec a variable, <code>{x, n}</code>, <code>{{x1, x2, ...}}</code> or
   *        <code>{{x1, x2, ...}, n}</code>
   * @param variables the resulting set of variables
   */
  private static void collectVariables(IExpr spec, Set<IExpr> variables) {
    if (spec.isList()) {
      IAST list = (IAST) spec;
      if (list.isAST2()) {
        // {x, n} or {{x1, x2, ...}, n}
        collectAllVariables(list.arg1(), variables);
      } else {
        collectAllVariables(list, variables);
      }
    } else if (spec.isVariable()) {
      variables.add(spec);
    }
  }

  private static void collectAllVariables(IExpr expr, Set<IExpr> variables) {
    if (expr.isList()) {
      ((IAST) expr).forEach(x -> collectAllVariables(x, variables));
    } else if (expr.isVariable()) {
      variables.add(expr);
    }
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, S.NonConstants, F.CEmptyList);
  }
}
