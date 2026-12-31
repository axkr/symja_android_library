package org.matheclipse.core.eval.util;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SortedMap;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.JASModular;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.ExprAnalyzer;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reduce.ModularSystemSolver;
import org.matheclipse.parser.client.ParserConfig;
import edu.jas.arith.Modular;
import edu.jas.poly.GenPolynomial;
import edu.jas.structure.GcdRingElem;

public class SolveUtils {

  /**
   * Append the numerator and the denominator of every term to the two lists.
   *
   * @return <code>false</code> if a numerator or a denominator isn't a polynomial with rational
   *         coefficients in the variables
   */
  private static boolean splitModulusFractions(IAST terms, IASTAppendable numerators,
      IASTAppendable denominators, IAST varList, EvalEngine engine) {
    for (int i = 1; i < terms.size(); i++) {
      IExpr together = S.Together.of(engine, terms.get(i));
      IExpr numerator = S.Numerator.of(engine, together);
      IExpr denominator = S.Denominator.of(engine, together);
      if (!isModulusPolynomial(numerator, varList, engine)
          || !isModulusPolynomial(denominator, varList, engine)) {
        return false;
      }
      numerators.append(numerator);
      denominators.append(denominator);
    }
    return true;
  }

  /**
   * The equations and inequations of a result with a number on one side in a tidy form: a number
   * in a sum moves to the other side and a numeric factor divides it, so <code>-2+a==0</code>
   * becomes <code>a==2</code> and <code>-b==0</code> becomes <code>b==0</code>. {@link S#Equal}
   * itself keeps both sides as written, because dividing isn't valid in every ring: with
   * <code>Modulus-&gt;7</code> the equation <code>7*x==0</code> holds for every <code>x</code>.
   *
   * @param result a result over a field of characteristic 0
   */
  /**
   * The result of a function which simplifies or solves, with its relations in the tidy form of
   * {@link #tidyRelations(IExpr)}; for an unchanged input (result {@link F#NIL}) the tidy input, or
   * {@link F#NIL} if the input is tidy already.
   */
  @AllowNIL
  public static IExpr tidyResult(IExpr result, IExpr input) {
    if (result.isPresent()) {
      return tidyRelations(result);
    }
    IExpr tidy = tidyRelations(input);
    return tidy == input ? F.NIL : tidy;
  }

  public static IExpr tidyRelations(IExpr result) {
    return tidyRelations(result, true);
  }

  /**
   * @param negateSums whether a sum of negative terms <code>== 0</code> is negated, which only
   *        changes the form of a result
   */
  public static IExpr tidyRelations(IExpr result, boolean negateSums) {
    if (result.isAST(S.Reduce) || result.isAST(S.Eliminate)) {
      // an unevaluated call keeps the input as it was given
      return result;
    }
    return result.replaceAll(x -> {
      if (x.isAST(S.Equal, 3) || x.isAST(S.Unequal, 3)) {
        IExpr tidy = tidyRelation((IAST) x, negateSums);
        return tidy == x ? F.NIL : tidy;
      }
      return F.NIL;
    }).orElse(result);
  }

  /**
   * The relation <code>lhs == rhs</code> or <code>lhs != rhs</code> with a number on one side in
   * the tidy form of {@link #tidyRelations(IExpr)}; otherwise the relation itself.
   *
   * @param relation an {@link S#Equal} or {@link S#Unequal} with two arguments
   */
  public static IExpr tidyRelation(IAST relation) {
    return tidyRelation(relation, true);
  }

  private static IExpr tidyRelation(IAST relation, boolean negateSums) {
    IExpr lhs = relation.arg1();
    IExpr rhs = relation.arg2();
    if (lhs.isNumber() && !rhs.isNumber()) {
      IExpr swap = lhs;
      lhs = rhs;
      rhs = swap;
    } else if (!rhs.isNumber()) {
      return relation;
    }
    INumber number = (INumber) rhs;
    boolean changed = false;
    while (lhs.isAST() && lhs.first().isNumber()) {
      if (lhs.isPlus()) {
        number = number.subtract((INumber) lhs.first());
      } else if (lhs.isTimes() && !lhs.first().isZero()) {
        number = number.divide((INumber) lhs.first());
      } else {
        break;
      }
      lhs = lhs.isPlus() ? ((IAST) lhs).rest().oneIdentity0() : ((IAST) lhs).rest().oneIdentity1();
      changed = true;
    }
    if (negateSums && number.isZero() && lhs.isPlus()
        && ((IAST) lhs).forAll(t -> t.isNegativeSigned())) {
      // -b-2*d==0 as b+2*d==0
      lhs = lhs.negate();
      changed = true;
    }
    return changed ? F.binaryAST2(relation.head(), lhs, number) : relation;
  }

  /**
   * The rational number which the numeric value <code>value</code> is equal to, like
   * <code>2</code> of <code>(2*I*Pi+Log(9))/(I*Pi+Log(3))</code> or <code>3/4</code> of
   * <code>Log(8)/Log(16)</code>. A candidate with a small denominator is found at machine precision
   * and confirmed at 50 digits.
   *
   * @return the rational number or {@link F#NIL} if the value isn't a rational number with a small
   *         denominator
   */
  public static IExpr exactRational(IExpr value, EvalEngine engine) {
    if (value.isRational()) {
      return value;
    }
    if (!value.isNumericFunction(true)) {
      return F.NIL;
    }
    try {
      org.hipparchus.complex.Complex c = value.evalfc();
      if (c == null || Math.abs(c.getImaginary()) > 1.0e-10 || Math.abs(c.getReal()) > 1.0e6) {
        return F.NIL;
      }
      IExpr rational = engine.evalQuiet(F.Rationalize(F.num(c.getReal()), F.num(1.0e-10)));
      if (!rational.isRational()
          || ((org.matheclipse.core.interfaces.IRational) rational).denominator()
              .bitLength() >= 20) {
        return F.NIL;
      }
      IExpr difference = engine.evalQuiet(F.N(F.Subtract(value, rational), F.ZZ(50)));
      if (difference.isZero()) {
        return rational;
      }
      org.hipparchus.complex.Complex d = difference.evalfc();
      if (d != null && Math.hypot(d.getReal(), d.getImaginary()) < 1.0e-40) {
        return rational;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  /**
   * Solve or reduce with the built-in symbols named in the variable list - <code>C</code>,
   * <code>D</code>, ... - renamed to fresh symbols, because it takes any symbol listed there as a
   * variable: <code>Reduce({X*C==1}, {X, C})</code> is <code>X != 0 &amp;&amp; C == 1/X</code>.
   * Symja's algorithms take a built-in symbol for a constant, so it is renamed on the way in and
   * back in the result. A numeric constant like <code>Pi</code>, and <code>True, False,
   * Null</code>, are not renamed. A variable which is a call of a call, like <code>c(1)(t)</code>
   * or the derivative value <code>f'(0)</code>, is renamed as well, so that it is one unknown.
   *
   * @param ast <code>Solve(eqns, vars, ...)</code> or <code>Reduce(eqns, vars, ...)</code> with its
   *        options
   * @return the result with the original symbols - the call itself if the renamed call stays
   *         unevaluated, which the caller must not solve a second time - or {@link F#NIL} if no
   *         variable is a built-in symbol or a call of a call
   */
  public static IExpr solveWithRenamedBuiltinVariables(IAST ast, EvalEngine engine) {
    return solveWithRenamedBuiltinVariables(ast, false, engine);
  }

  /**
   * Like {@link #solveWithRenamedBuiltinVariables(IAST, EvalEngine)}, and if
   * <code>indexedVariables</code> is set an indexed variable like <code>m(1)</code>, a call of a
   * symbol which is no built-in function, is renamed to a fresh symbol, too.
   */
  public static IExpr solveWithRenamedBuiltinVariables(IAST ast, boolean indexedVariables,
      EvalEngine engine) {
    if (ast.argSize() < 2) {
      return F.NIL;
    }
    IExpr variables = ast.arg2();
    IAST list = variables.isList() ? (IAST) variables : F.list(variables);
    java.util.Map<IExpr, IExpr> forward = new java.util.HashMap<IExpr, IExpr>();
    java.util.Map<IExpr, IExpr> backward = new java.util.HashMap<IExpr, IExpr>();
    for (IExpr variable : list) {
      if (variable.isBuiltInSymbol() && !variable.isConstantAttribute() && !variable.isTrue()
          && !variable.isFalse() && variable != S.Null && !isDomain(variable)
          && !forward.containsKey(variable)) {
        ISymbol dummy = F.Dummy(((ISymbol) variable).getSymbolName());
        forward.put(variable, dummy);
        backward.put(dummy, variable);
      } else if (variable.isAST() && !forward.containsKey(variable)
          && ((variable.head().isAST() && (!variable.head().head().isAST(S.Derivative)
              || ((IAST) variable).forAll(IExpr::isNumber)))
              || (indexedVariables && variable.head().isSymbol()
                  && !variable.head().isBuiltInSymbol())
              || (variable.isAST(S.Part) && variable.argSize() >= 2
                  && variable.first().isSymbol()))) {
        // a call of a call like c(1)(t), an indexed variable like m(1), or a part like s[[1]] of
        // a symbol without a value, is solved for as one unknown
        ISymbol dummy = F.Dummy("v" + (forward.size() + 1));
        forward.put(variable, dummy);
        backward.put(dummy, variable);
      }
    }
    if (forward.isEmpty()) {
      return F.NIL;
    }
    IAST renamed = (IAST) F.subst(ast, x -> {
      IExpr dummy = forward.get(x);
      return dummy == null ? F.NIL : dummy;
    });
    IExpr result = engine.evaluate(renamed);
    return F.subst(result, x -> {
      IExpr original = backward.get(x);
      return original == null ? F.NIL : original;
    });
  }

  /** A domain like <code>Reals</code>, which Solve(x^2 == 1, Reals) takes in place of variables. */
  public static boolean isDomain(IExpr symbol) {
    return symbol == S.Reals || symbol == S.Complexes || symbol == S.Integers
        || symbol == S.Rationals || symbol == S.Primes || symbol == S.Booleans
        || symbol == S.Algebraics;
  }

  /**
   * Write the chained equalities of the equations argument as single equations:
   * <code>Solve(x == y == 2, {x, y})</code> solves <code>x == y &amp;&amp; y == 2</code>.
   *
   * @param ast <code>Solve(eqns, ...)</code> or <code>Reduce(eqns, ...)</code>
   * @return <code>ast</code> itself if there is no chain in its first argument
   */
  public static IAST expandChainedEqual(IAST ast) {
    if (ast.argSize() < 1) {
      return ast;
    }
    IExpr expanded = expandChainedEqual(ast.arg1());
    return expanded.isPresent() ? ast.setAtCopy(1, expanded) : ast;
  }

  private static IExpr expandChainedEqual(IExpr expr) {
    if (expr.isAST(S.Equal) && expr.argSize() > 2) {
      return ((IAST) expr).chainToAnd();
    }
    if (expr.isList() || expr.isAnd() || expr.isOr()) {
      IAST list = (IAST) expr;
      IASTAppendable result = F.NIL;
      for (int i = 1; i < list.size(); i++) {
        IExpr expanded = expandChainedEqual(list.get(i));
        if (expanded.isPresent()) {
          if (result.isNIL()) {
            result = F.ast(list.head(), list.size() + 2);
            result.appendArgs(list, i);
          }
          if (expr.isOr()) {
            result.append(expanded);
          } else {
            // the single equations take the place of the chain
            result.appendArgs((IAST) expanded);
          }
        } else if (result.isPresent()) {
          result.append(list.get(i));
        }
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Rewrite an <code>And(...)</code> of equations into the equivalent <code>List(...)</code> of
   * equations.
   *
   * <p>
   * The solvers accept their equations either as a list or combined with the
   * <code>&amp;&amp;</code> operator, for example
   * <code>DSolve(y'(x)==y(x) &amp;&amp; y(0)==1, y(x), x)</code>.
   *
   * <p>
   * A chained equation <code>a==b==c</code> stands for the equations <code>a==b</code> and
   * <code>b==c</code>, so an initial condition can be given as <code>y(0)==y(1)==1</code>.
   *
   * @param expr the equations argument of a solver
   * @return the list of equations, or <code>expr</code> unchanged if it wasn't an <code>And(...)
   *     </code> expression and has no chained equation
   */
  public static IExpr toEquationList(IExpr expr) {
    IExpr list = expr.isAnd() ? ((IAST) expr).apply(S.List) : expr;
    if (list.isList() && ((IAST) list).exists(SolveUtils::isChainedEquation)) {
      IASTAppendable result = F.ListAlloc(list.argSize() + 2);
      for (IExpr equation : (IAST) list) {
        appendEquations(equation, result);
      }
      return result;
    }
    if (isChainedEquation(list)) {
      IASTAppendable result = F.ListAlloc(list.argSize() - 1);
      appendEquations(list, result);
      return result;
    }
    return list;
  }

  /** Is <code>expr</code> an equation <code>a==b==c...</code> with more than two sides? */
  private static boolean isChainedEquation(IExpr expr) {
    return expr.isAST(S.Equal) && expr.argSize() > 2;
  }

  /** Append the equations of the neighbouring sides of a chained equation, or the equation. */
  private static void appendEquations(IExpr equation, IASTAppendable result) {
    if (isChainedEquation(equation)) {
      IAST chain = (IAST) equation;
      for (int i = 1; i < chain.argSize(); i++) {
        result.append(F.Equal(chain.get(i), chain.get(i + 1)));
      }
    } else {
      result.append(equation);
    }
  }

  /**
   * The rules of the first solution of a <code>Solve</code> style result.
   *
   * @param solveResult a result of the shape <code>{{x-&gt;1,y-&gt;2},{x-&gt;3,y-&gt;4}}</code>
   * @return the rules of the first solution, or {@link F#NIL} if there is no solution
   */
  public static IAST firstSolutionRules(IExpr solveResult) {
    if (solveResult.isListOfLists() && solveResult.argSize() >= 1) {
      return (IAST) solveResult.first();
    }
    return F.NIL;
  }

  /**
   * The value of the first rule of every solution of a <code>Solve</code> style result.
   *
   * <p>
   * Used where the caller solved for a single unknown and wants the values it can take, so that
   * <code>{{y-&gt;1},{y-&gt;-1}}</code> becomes <code>{1,-1}</code>.
   *
   * @param solveResult a result of the shape <code>{{y-&gt;1},{y-&gt;-1}}</code>
   * @return the values, which is an empty list if the result had no solution of that shape
   */
  public static IAST firstRuleValues(IExpr solveResult) {
    IASTAppendable results = F.ListAlloc();
    if (solveResult.isList()) {
      IAST solutions = (IAST) solveResult;
      for (int i = 1; i <= solutions.argSize(); i++) {
        IExpr solution = solutions.get(i);
        if (solution.isList() && ((IAST) solution).argSize() >= 1
            && ((IAST) solution).arg1().isRule()) {
          results.append(((IAST) solution).arg1().second());
        }
      }
    }
    return results;
  }

  /**
   * <code>result[0]</code> is the list of expressions <code>== 0</code> . <code>result[1]</code>are
   * the <code>Unequal, Less, LessEqual, Greater, GreaterEqual</code> expressions. If <code>
   * result[2].isPresent()</code> return the entry as solution.
   *
   * @param list
   * @param solution
   * @param isNumeric set isNumeric[0] = true, if an expression must be rationalized
   * @return
   */
  /**
   * The rational form of a quotient of polynomials with inexact coefficients. Its denominators,
   * expanded with rounding errors, do not cancel: the numerator of the sum gets the roots of the
   * denominators and a degree which the equation does not have. In the rational form they cancel,
   * and the solutions are numbers again in the end.
   *
   * @return {@link F#NIL} if <code>expr</code> has no inexact number or is no quotient of
   *         polynomials with a denominator which depends on a variable
   */
  private static IExpr rationalQuotient(IExpr expr) {
    if (expr.isFree(x -> x.isInexactNumber(), true) || !expr.isAST()) {
      return F.NIL;
    }
    final IAST variables = new VariablesSet(expr).getVarList();
    if (variables.isEmpty()) {
      return F.NIL;
    }
    final IExpr rationalized = AbstractFractionSym.rationalize(expr, false);
    if (rationalized.isNIL() || !rationalized.isAST()
        || !rationalized.isFree(x -> x.isInexactNumber(), true)) {
      return F.NIL;
    }
    final IExpr[] parts =
        AlgebraUtil.numeratorDenominator((IAST) rationalized, true, EvalEngine.get());
    if (parts[1].isFree(x -> variables.contains(x), true) || !parts[0].isPolynomial(variables)
        || !parts[1].isPolynomial(variables)) {
      return F.NIL;
    }
    return rationalized;
  }

  public static IASTMutable[] filterSolveLists(IAST list, IAST solution, boolean[] isNumeric) {
    // if numeric is true we use NSolve instead of SOlve
    boolean numeric = isNumeric[0];
    IASTMutable[] result = new IASTMutable[3];
    IASTAppendable termsEqualZero = F.ListAlloc(list.size());
    IASTAppendable inequalityTerms = F.ListAlloc(list.size());
    result[0] = termsEqualZero;
    result[1] = inequalityTerms;
    result[2] = F.NIL;
    int i = 1;
    while (i < list.size()) {
      IExpr arg = list.get(i);
      if (arg.isTrue() || (arg.isEqual() && arg.first().isZero() && arg.second().isZero())) {
        // holds for every value of the variables
      } else if (arg.isFalse()) {
        // no solution possible
        result[2] = F.ListAlloc();
        return result;
      } else if (arg.isEqual()) {
        // arg must be Equal(_, 0)
        IExpr arg1 = arg.first();
        if (numeric) {
          // NSolve
          termsEqualZero.append(rationalQuotient(arg1).orElse(arg1));
        } else {
          // Solve
          IExpr temp = AbstractFractionSym.rationalize(arg1, false);
          if (temp.isPresent()) {
            isNumeric[0] = true;
            termsEqualZero.append(temp);
          } else {
            termsEqualZero.append(arg1);
          }
        }
      } else {
        inequalityTerms.append(arg);
      }
      i++;
    }
    EvalAttributes.sort(result[0]);
    EvalAttributes.sort(result[1]);
    if (result[0].isEmpty() && result[1].isEmpty()) {
      if (solution.isPresent()) {
        result[2] = solution.copy();
      } else {
        result[2] = F.unary(S.List, F.List());
      }
      return result;
    }
    return result;
  }

  /**
   * Collect constant values from a conditional expression or a constant value that satisfy the
   * condition
   * <code>lower &quot;lowerSymbol&quot; constantValue &quot;upperSymbol&quot; upper</code>. *
   * 
   * @param valueExpr
   * @param lower
   * @param upper
   * @param lowerSymbol {@link S#Less} or {@link S#LessEqual}
   * @param upperSymbol {@link S#Less} or {@link S#LessEqual}
   * @param collector
   * @param engine
   * @return <code>false</code> if the members of a family aren't known to be collected completely
   */
  public static boolean collectConstants(IExpr valueExpr, IExpr lower, IExpr upper,
      IBuiltInSymbol lowerSymbol, IBuiltInSymbol upperSymbol, IASTAppendable collector,
      EvalEngine engine) {
    if (valueExpr.isConditionalExpression()) {
      IAST ast = (IAST) valueExpr;
      IExpr val = ast.arg1();
      IExpr condition = ast.arg2();
      IExpr integersDomainVariable = F.NIL;
      if (condition.isAST(S.Element, 3) && condition.second() == S.Integers) {
        integersDomainVariable = condition.first();
      } else if (condition.isAnd()) {
        for (int i = 1; i < condition.size(); i++) {
          IExpr arg = condition.get(i);
          if (arg.isAST(S.Element, 3) && arg.second() == S.Integers) {
            integersDomainVariable = arg.first();
            break;
          }
        }
      }

      if (integersDomainVariable.isPresent()) {
        IExpr[] coeffs = val.linear(integersDomainVariable);
        if (coeffs != null) {
          IExpr c0 = coeffs[0];
          IExpr c1 = coeffs[1];
          IExpr minK = F.NIL;
          IExpr maxK = F.NIL;
          if (engine.evalTrue(F.GreaterEqual(c1, F.C0))) {
            minK = F.Ceiling(F.Divide(F.Subtract(lower, c0), c1));
            maxK = F.Floor(F.Divide(F.Subtract(upper, c0), c1));
          } else if (engine.evalTrue(F.LessEqual(c1, F.C0))) {
            minK = F.Ceiling(F.Divide(F.Subtract(upper, c0), c1));
            maxK = F.Floor(F.Divide(F.Subtract(lower, c0), c1));
          } else if (c1.isZero()) {
            return collectConstants(c0, lower, upper, lowerSymbol, upperSymbol, collector, engine);
          }

          if (minK.isPresent() && maxK.isPresent()) {
            IExpr lowerInt = engine.evaluate(minK);
            IExpr upperInt = engine.evaluate(maxK);
            long start = lowerInt.toLongDefault();
            long end = upperInt.toLongDefault();
            if (F.isPresent(start) && F.isPresent(end)) {
              for (long k = start; k <= end; k++) {
                IExpr valK = F.Plus(c0, F.Times(c1, F.ZZ(k)));
                valueExpr = engine.evaluate(valK);
                final IExpr k0 = integersDomainVariable;
                final IInteger n = F.ZZ(k);
                if (engine.evalTrue(F.And(F.subst(condition, x -> x.equals(k0) ? n : F.NIL),
                    F.binaryAST2(lowerSymbol, lower, valueExpr),
                    F.binaryAST2(upperSymbol, valueExpr, upper)))) {
                  collector.append(valueExpr);
                }
              }
              return true;
            }
          }
          return false;
        }
        return collectNonlinearFamily(val, condition, integersDomainVariable, lower, upper,
            lowerSymbol, upperSymbol, collector, engine);
      } else if (engine.evalTrue(condition)) {
        return collectConstants(val, lower, upper, lowerSymbol, upperSymbol, collector, engine);
      }
    }

    if (engine.evalTrue(F.And(//
        F.binaryAST2(lowerSymbol, lower, valueExpr),
        F.binaryAST2(upperSymbol, valueExpr, upper)))) {
      collector.append(valueExpr);
    }
    return true;
  }

  /** The largest number of integers which are tested for the members of a family. */
  private static final int MAX_FAMILY_CANDIDATES = 10000;

  /**
   * Collect the members of a family between two numbers which isn't linear in its integer parameter
   * <code>k</code>, like the solutions <code>Sqrt(Pi/4+Pi*k)</code> of <code>Tan(x^2)==1</code>: a
   * polynomial in <code>k</code>, <code>a+b*(c+d*k)^r</code> with a rational <code>r</code>,
   * <code>a+b*Log(c+d*k)</code> or <code>a+b*g^(c+d*k)</code> with a positive number <code>g</code>.
   *
   * @return <code>false</code> if the family has another form or too many members
   */
  private static boolean collectNonlinearFamily(IExpr value, IExpr condition, IExpr k, IExpr lower,
      IExpr upper, IBuiltInSymbol lowerSymbol, IBuiltInSymbol upperSymbol, IASTAppendable collector,
      EvalEngine engine) {
    final double low = realValue(lower);
    final double high = realValue(upper);
    final double[] range = Double.isFinite(low) && Double.isFinite(high)
        ? parameterRange(value, k, low, high, engine)
        : null;
    if (range == null || !(range[1] - range[0] <= MAX_FAMILY_CANDIDATES)) {
      return false;
    }
    final long last = (long) Math.ceil(range[1]);
    for (long i = (long) Math.floor(range[0]); i <= last; i++) {
      engine.checkTimeLimit();
      final IInteger n = F.ZZ(i);
      IExpr member = engine.evalQuiet(F.subst(value, x -> x.equals(k) ? n : F.NIL));
      final double d = realValue(member);
      if (Double.isNaN(d) || d < low - 1.0 || d > high + 1.0) {
        // not a real number or 1/0
        continue;
      }
      if (!member.isRealResult()) {
        member = withRootsOfMinusOne(member, engine);
      }
      final IExpr inRange =
          engine.evaluate(F.And(F.subst(condition, x -> x.equals(k) ? n : F.NIL),
              F.binaryAST2(lowerSymbol, lower, member), F.binaryAST2(upperSymbol, member, upper)));
      if (inRange.isTrue()) {
        if (!collector.contains(member)) {
          collector.append(member);
        }
      } else if (!inRange.isFalse()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Combine the roots of negative factors in a product, which can be real:
   * <code>(-1)^(2/3)*(-Pi)^(1/3)</code> is <code>-Pi^(1/3)</code>.
   */
  private static IExpr withRootsOfMinusOne(IExpr value, EvalEngine engine) {
    final IExpr products = value.replaceAll(x -> {
      if (!x.isTimes()) {
        return F.NIL;
      }
      final IASTAppendable product = F.TimesAlloc(x.size());
      IExpr exponent = F.C0;
      int roots = 0;
      for (IExpr factor : (IAST) x) {
        if (factor.isPower() && factor.exponent().isFraction()
            && factor.base().isNegativeResult()) {
          exponent = exponent.plus(factor.exponent());
          product.append(F.Power(F.Negate(factor.base()), factor.exponent()));
          roots++;
        } else {
          product.append(factor);
        }
      }
      if (roots < 2 || !exponent.isInteger()) {
        return F.NIL;
      }
      product.append(F.Power(F.CN1, exponent));
      return product;
    });
    return products.isPresent() ? engine.evaluate(products) : value;
  }

  /** The value of a real number, or <code>NaN</code>. */
  private static double realValue(IExpr expr) {
    if (!expr.isNumericFunction(true)) {
      return Double.NaN;
    }
    try {
      final org.hipparchus.complex.Complex z = expr.evalfc();
      return z != null && Math.abs(z.getImaginary()) <= 1.0e-10 * Math.max(1.0, z.norm())
          ? z.getReal()
          : Double.NaN;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Double.NaN;
    }
  }

  /**
   * An interval of the parameter <code>k</code> outside of which no value of the family lies
   * between <code>low</code> and <code>high</code>.
   *
   * @return <code>null</code> if there is no finite one or it isn't known
   */
  private static double[] parameterRange(IExpr value, IExpr k, double low, double high,
      EvalEngine engine) {
    final double largest = Math.max(Math.abs(low), Math.abs(high));
    if (value.isPolynomial(k)) {
      // the bound of Cauchy for the roots of p(k)-x
      final IExpr list = engine.evaluate(F.CoefficientList(value, k));
      if (!list.isList() || list.argSize() < 2) {
        return null;
      }
      final double leading = realValue(list.last());
      double sum = largest;
      for (int i = 1; i < list.argSize(); i++) {
        sum = Math.max(sum, Math.abs(realValue(((IAST) list).get(i))) + (i == 1 ? largest : 0.0));
      }
      final double bound = 1.0 + sum / Math.abs(leading);
      return Double.isFinite(bound) ? new double[] {-bound, bound} : null;
    }
    final IExpr[] power = new IExpr[] {F.NIL};
    value.isFree(x -> {
      if (power[0].isNIL() && x.isLog() && !x.isFree(k) && x.first().linear(k) != null) {
        power[0] = x;
      }
      if (power[0].isNIL() && x.isPower() && !x.isFree(k)
          && (x.exponent().isRational() ? x.base().linear(k) != null
              : x.base().isPositiveResult() && x.exponent().linear(k) != null)) {
        power[0] = x;
      }
      return false;
    }, false);
    if (power[0].isNIL()) {
      return null;
    }
    final ISymbol w = F.Dummy("w");
    final IExpr inW = F.subst(value, power[0], w);
    final IExpr[] outer = inW.isFree(k) ? engine.evaluate(F.Expand(inW)).linear(w) : null;
    if (outer == null) {
      return null;
    }
    if (power[0].isLog()) {
      // Abs(c+d*k) <= E^((x-a)/b)
      final IExpr[] linear = power[0].first().linear(k);
      final double a = realValue(engine.evaluate(outer[0]));
      final double b = realValue(engine.evaluate(outer[1]));
      final double c = realValue(engine.evaluate(linear[0]));
      final double d = realValue(engine.evaluate(linear[1]));
      final double bound = Math.exp(Math.max((low - a) / b, (high - a) / b)) * (1.0 + 1.0e-9)
          / Math.abs(d) + 1.0;
      return Double.isFinite(bound) && Double.isFinite(c / d)
          ? new double[] {-c / d - bound, -c / d + bound}
          : null;
    }
    final boolean exponential = !power[0].exponent().isRational();
    final IExpr[] inner = (exponential ? power[0].exponent() : power[0].base()).linear(k);
    final double exponent = exponential ? -1.0 : realValue(power[0].exponent());
    try {
      final org.hipparchus.complex.Complex a = engine.evaluate(outer[0]).evalfc();
      final double b = engine.evaluate(outer[1]).evalfc().norm();
      final org.hipparchus.complex.Complex center =
          engine.evaluate(F.Negate(F.Divide(inner[0], inner[1]))).evalfc();
      final double d = engine.evaluate(inner[1]).evalfc().norm();
      // Abs(x-a) for low <= x <= high
      final double nearest = Math.max(low, Math.min(high, a.getReal()));
      final double distance = exponent < 0.0 ? a.subtract(nearest).norm()
          : Math.max(a.subtract(low).norm(), a.subtract(high).norm());
      if (exponent < 0.0 && !(distance > 1.0e-10)) {
        // infinitely many values (c+d*k)^r tend to 0
        return null;
      }
      if (exponential) {
        // Log(g)*(c+d*k) == Log(Abs(x-a)/Abs(b)) for a real c+d*k
        final double log = Math.log(realValue(power[0].base()));
        final double farthest = Math.max(a.subtract(low).norm(), a.subtract(high).norm());
        final double k1 = Math.log(distance / b) / log / d;
        final double k2 = Math.log(farthest / b) / log / d;
        final double sign = realValue(engine.evaluate(inner[1])) < 0.0 ? -1.0 : 1.0;
        final double c = center.getReal();
        return Double.isFinite(sign * k1 + c) && Double.isFinite(sign * k2 + c)
            && !Double.isNaN(realValue(engine.evaluate(inner[1])))
                ? new double[] {Math.min(sign * k1, sign * k2) + c - 1.0,
                    Math.max(sign * k1, sign * k2) + c + 1.0}
                : null;
      }
      // Abs(c+d*k) <= (Abs(x-a)/Abs(b))^(1/r)
      final double bound =
          (Math.pow(distance / b, 1.0 / exponent) * (1.0 + 1.0e-9) + 1.0e-9) / d;
      return Double.isFinite(bound) && Double.isFinite(center.getReal())
          ? new double[] {center.getReal() - bound, center.getReal() + bound}
          : null;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
  }

  /**
   * Determine the number of significant digits a numeric evaluation should compute with, either
   * from the optional fourth argument <code>NSolve(equations, vars, domain, precision)</code> or
   * from the {@link S#WorkingPrecision} option.
   *
   * @param ast the <code>NSolve(...)</code> or <code>Reduce(...)</code> ast
   * @param option the value of the {@link S#WorkingPrecision} option
   * @param engine the evaluation engine
   * @return the number of significant digits, {@link #MACHINE_PRECISION_REQUESTED} for machine
   *         precision or {@link #INVALID_PRECISION} if the requested precision isn't a positive
   *         integer
   */
  public static long workingPrecision(IAST ast, IExpr option, EvalEngine engine) {
    IExpr precisionExpr = F.NIL;
    if (ast.size() == 5) {
      precisionExpr = ast.arg4();
    } else if (option.isPresent() && !option.isAutomatic()) {
      precisionExpr = option;
    }
    if (precisionExpr.isNIL() || precisionExpr.isAutomatic()
        || precisionExpr == S.MachinePrecision) {
      return MACHINE_PRECISION_REQUESTED;
    }
    int precision = precisionExpr.toIntDefault();
    if (precision == Integer.MIN_VALUE && precisionExpr.isReal() && precisionExpr.isPositive()) {
      // a fractional number of digits like 2.5 is rounded up to whole digits
      double digits = precisionExpr.evalf();
      precision = digits < Integer.MAX_VALUE ? (int) Math.ceil(digits) : Integer.MIN_VALUE;
    }
    if (precision < 1) {
      // Requested precision `1` is smaller than `2`.
      Errors.printMessage(ast.topHead(), "precsm", F.List(precisionExpr, F.C1), engine);
      return INVALID_PRECISION;
    }
    return precision <= ParserConfig.MACHINE_PRECISION //
        ? MACHINE_PRECISION_REQUESTED //
        : precision;
  }

  /** {@link #workingPrecision(IAST, IExpr, EvalEngine)}: compute with machine numbers. */
  public static final long MACHINE_PRECISION_REQUESTED = -1L;

  /** {@link #workingPrecision(IAST, IExpr, EvalEngine)}: the requested precision is invalid. */
  public static final long INVALID_PRECISION = 0L;

  /**
   * Substitute the dummy {@link ExprAnalyzer#$InverseFunction} in the <code>expr</code> with the
   * inverse function associated with the <code>symbol</code>.
   *
   * <p>
   * Delegates to the neutral {@link InverseFunctionExpander#substitute$InverseFunction(IExpr)}
   * utility.
   *
   * @param expr
   * @return
   */
  public static IExpr substitute$InverseFunction(IExpr expr) {
    return InverseFunctionExpander.substitute$InverseFunction(expr);
  }

  /**
   * Solve the equations in the residue class ring <code>Z / modulus Z</code>, i.e. determine all
   * variable assignments from <code>{0, 1, ..., modulus-1}</code> which fulfill every equation
   * modulo <code>modulus</code>.
   *
   * <p>
   * Equations in one variable are solved modulo the prime powers of the modulus and combined with
   * the Chinese remainder theorem, see
   * {@link #solveModulusUnivariate(IAST, IAST, IExpr, IInteger, EvalEngine)}. Otherwise the
   * complete residue system is enumerated, so the result is exact for arbitrary (also non-prime)
   * moduli, as long as the search space <code>modulus ^ numberOfVariables</code> stays below
   * {@link #MAX_MODULUS_SEARCH_SPACE}. Only polynomial equations with rational coefficients are
   * solved, all other systems are returned unevaluated.
   *
   * @param ast the <code>Solve(...)</code> ast
   * @param userDefinedVariables the variables the user asked to solve for
   * @param modulusOption the value of the {@link S#Modulus} option
   * @param engine the evaluation engine
   * @return the (possibly empty) list of solution lists or {@link F#NIL} if the system cannot be
   *         solved this way
   */
  public static IExpr solveModulus(IAST termsList, IAST userDefinedVariables, IExpr modulusOption,
      ISymbol reportingSymbol, EvalEngine engine) {
    if (!modulusOption.isInteger() || !modulusOption.isPositive()) {
      // The value of the option `1` should be a prime number or zero.
      return Errors.printOptionValue(reportingSymbol, "modp", S.Modulus, modulusOption, engine);
    }
    IInteger modulusValue = (IInteger) modulusOption;
    // Solve multiplies an equation by its denominators
    final IExpr invalid = fractionWithoutResidue(reportingSymbol == S.Reduce ? termsList
        : termsList.select(x -> x.isAST(S.Unequal)), modulusValue);
    if (invalid.isPresent()) {
      // `1` is not valid modulo `2`.
      return Errors.printMessage(reportingSymbol, "nmod", F.list(invalid, modulusValue), engine);
    }

    IASTMutable[] lists = SolveUtils.filterSolveLists(termsList, F.NIL, new boolean[] {false});
    if (lists[2].isPresent()) {
      // either no solution possible or no equations at all
      return lists[2];
    }
    if (!lists[1].forAll(term -> term.isAST(S.Unequal, 3))) {
      // inequalities aren't defined in a residue class ring
      // Cannot use inequalities with option setting `1`.
      return Errors.printMessage(reportingSymbol, "mineq",
          F.list(F.Rule(S.Modulus, modulusValue)), engine);
    }
    IAST termsEqualZeroList = lists[0];
    IAST termsNonzeroList = F.mapList(lists[1], term -> F.Subtract(term.first(), term.second()));

    // only the variables which really occur in the equations are enumerated; the remaining
    // user defined variables are unconstrained and therefore not part of the solution rules
    VariablesSet equationVariables = new VariablesSet(termsEqualZeroList);
    equationVariables.addVarList(termsNonzeroList);
    IAST varList = equationVariables.getVarList();
    for (int i = 1; i < varList.size(); i++) {
      if (!userDefinedVariables.contains(varList.get(i))) {
        // the equations contain a symbol which shouldn't be solved for
        final IExpr linear = termsNonzeroList.isEmpty()
            ? solveModulusLinear(termsEqualZeroList, userDefinedVariables, modulusValue, engine)
            : F.NIL;
        if (linear.isPresent()) {
          return linear;
        }
        if (reportingSymbol == S.Reduce) {
          // the parameters are reduced before the variables
          final IASTAppendable all = varList.select(v -> !userDefinedVariables.contains(v))
              .copyAppendable(userDefinedVariables.argSize());
          all.appendArgs(userDefinedVariables);
          return solveModulus(termsList, all, modulusOption, reportingSymbol, engine);
        }
        return Errors.printMessage(reportingSymbol, "nsmet", F.list(reportingSymbol), engine);
      }
    }
    // A fraction is zero exactly where its numerator is zero. Together() additionally clears the
    // denominators of rational coefficients, so that an equation like x == 3/2 is enumerated as the
    // integer polynomial 2*x-3.
    IASTAppendable numerators = F.ListAlloc(termsEqualZeroList.argSize());
    IASTAppendable denominators = F.ListAlloc(termsEqualZeroList.argSize());
    // an inequation q != 0 holds where the numerator of q isn't 0 and q is defined
    IASTAppendable nonzeroNumerators = F.ListAlloc(termsNonzeroList.argSize());
    IASTAppendable nonzeroDenominators = F.ListAlloc(termsNonzeroList.argSize());
    if (!splitModulusFractions(termsEqualZeroList, numerators, denominators, varList, engine)
        || !splitModulusFractions(termsNonzeroList, nonzeroNumerators, nonzeroDenominators, varList,
            engine)) {
      // only polynomials with rational coefficients have a meaning in a residue class ring
      return Errors.printMessage(reportingSymbol, "nsmet", F.list(reportingSymbol), engine);
    }
    IASTAppendable allDenominators =
        F.ListAlloc(denominators.argSize() + nonzeroDenominators.argSize());
    allDenominators.appendArgs(denominators);
    allDenominators.appendArgs(nonzeroDenominators);

    IASTAppendable searchVariables = F.ListAlloc(userDefinedVariables.argSize());
    for (int i = 1; i < userDefinedVariables.size(); i++) {
      IExpr variable = userDefinedVariables.get(i);
      if (equationVariables.contains(variable)) {
        searchVariables.append(variable);
      }
    }
    if (searchVariables.isList1() && nonzeroNumerators.isEmpty() && numerators.argSize() > 0) {
      IExpr result = solveModulusUnivariate(numerators, denominators, searchVariables.arg1(),
          modulusValue, engine);
      if (result.isPresent()) {
        return result;
      }
    }
    int modulus = modulusValue.toIntDefault();
    long searchSpace = 1L;
    boolean enumerable = modulus > 0;
    for (int i = 1; enumerable && i < searchVariables.size(); i++) {
      searchSpace *= modulus;
      enumerable = searchSpace <= MAX_MODULUS_SEARCH_SPACE;
    }
    if (!modulusValue.isOne() && searchVariables.argSize() > 0) {
      // a Groebner basis over GF(p), lifted to the prime powers of the modulus
      // Reduce writes free variables as parameters C(k) and keeps the inequations
      boolean reduceForm = reportingSymbol == S.Reduce;
      ModularSystemSolver.Solution solution = ModularSystemSolver.solve(numerators,
          allDenominators, nonzeroNumerators, searchVariables, modulusValue, reduceForm, engine);
      // with free variables the enumeration of a small residue system lists every residue
      if (solution != null && (solution.isFinite() || !enumerable || reduceForm)
          && !(enumerable && searchSpace <= MAX_LISTED_RESIDUES
              && hasInequationOfTwo(solution.branches(), searchVariables))) {
        return solution.branches();
      }
    }
    if (!enumerable) {
      // The system cannot be solved with the methods available to Solve.
      return Errors.printMessage(reportingSymbol, "nsmet", F.list(reportingSymbol), engine);
    }

    int numberOfVariables = searchVariables.argSize();
    int[] residues = new int[numberOfVariables];
    IASTAppendable result = F.ListAlloc();
    do {
      IASTAppendable rules = F.ListAlloc(numberOfVariables);
      for (int i = 0; i < numberOfVariables; i++) {
        rules.append(F.Rule(searchVariables.get(i + 1), F.ZZ(residues[i])));
      }
      if (isModulusSolution(numerators, denominators, rules, modulusValue, engine)
          && isModulusNonzero(nonzeroNumerators, allDenominators, rules, modulusValue, engine)) {
        result.append(rules);
      }
    } while (nextResidues(residues, modulus));
    return result;
  }

  /**
   * A rational number in a relation or a coefficient whose denominator has no inverse modulo
   * <code>m</code>: <code>1/5</code> has no value modulo <code>5</code>, nor <code>1/2</code>
   * modulo <code>4</code>.
   *
   * @return {@link F#NIL} if there is none
   */
  private static @AllowNIL IExpr fractionWithoutResidue(IExpr expr, IInteger m) {
    if (expr.isRational()) {
      return ((IRational) expr).denominator().gcd(m).isOne() ? F.NIL : expr;
    }
    if (expr.isPower()) {
      return fractionWithoutResidue(expr.base(), m);
    }
    if (expr.isList() || expr.isRelational() || expr.isPlus() || expr.isTimes()) {
      for (IExpr x : (IAST) expr) {
        final IExpr invalid = fractionWithoutResidue(x, m);
        if (invalid.isPresent()) {
          return invalid;
        }
      }
    }
    return F.NIL;
  }

  /** The most assignments which are tried for the inequation of two variables. */
  private static final long MAX_LISTED_RESIDUES = 1000L;

  /**
   * Whether a branch keeps an inequation of two variables: with the values <code>1+2*C(1)</code>
   * and <code>C(1)</code> of <code>x</code> and <code>y</code>, <code>x-y!=0</code> holds for the
   * integers <code>C(1)==2</code>, though it doesn't in the ring modulo <code>3</code>.
   */
  private static boolean hasInequationOfTwo(IExpr branches, IAST variables) {
    return branches.isList() && ((IAST) branches).exists(branch -> branch.isList()
        && ((IAST) branch).exists(relation -> relation.isAST(S.Unequal, 3)
            && variables.count(v -> !relation.isFree(v, true)) > 1));
  }

  /**
   * The maximum number of variable assignments which are enumerated for the {@link S#Modulus}
   * option, i.e. <code>modulus ^ numberOfVariables</code> must not exceed this limit.
   */
  private static final long MAX_MODULUS_SEARCH_SPACE = 1_000_000L;


  /**
   * Test if <code>expr</code> is a polynomial in the given variables and if all its coefficients
   * are rational numbers. Only such an expression can be mapped into a residue class ring.
   *
   * @param expr the expression to test
   * @param varList the variables of the polynomial
   * @param engine the evaluation engine
   * @return <code>true</code> if <code>expr</code> is a polynomial with rational coefficients
   */
  private static boolean isModulusPolynomial(IExpr expr, IAST varList, EvalEngine engine) {
    if (!expr.isPolynomial(varList)) {
      return false;
    }
    if (varList.isEmpty()) {
      return expr.isRational();
    }
    IExpr coefficientRules = S.CoefficientRules.of(engine, expr, varList);
    if (!coefficientRules.isList()) {
      return false;
    }
    return ((IAST) coefficientRules).forAll(rule -> rule.isRule() && rule.second().isRational());
  }

  /**
   * Test if all numerators are divisible by <code>modulus</code> after substituting the variables
   * with the values of the given <code>rules</code>. A residue for which a denominator becomes
   * divisible by <code>modulus</code> isn't a solution, because the corresponding term isn't
   * defined in the residue class ring.
   *
   * @param numerators the numerators of the expressions which should become <code>0</code>
   * @param denominators the corresponding denominators
   * @param rules the list of <code>variable -> residue</code> rules
   * @param modulus the modulus
   * @param engine the evaluation engine
   * @return <code>true</code> if every term is <code>0</code> modulo <code>modulus</code>
   */
  private static boolean isModulusSolution(IAST numerators, IAST denominators, IAST rules,
      IInteger modulus, EvalEngine engine) {
    for (int i = 1; i < numerators.size(); i++) {
      IExpr denominator = denominators.get(i);
      if (!denominator.isOne()
          && engine.evaluate(F.Mod(F.subst(denominator, rules), modulus)).isZero()) {
        // the term isn't defined for this residue
        return false;
      }
      IExpr numerator = F.subst(numerators.get(i), rules);
      if (!engine.evaluate(F.Mod(numerator, modulus)).isZero()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Test if no numerator of an inequation and no denominator is divisible by <code>modulus</code>
   * after substituting the variables with the values of the given <code>rules</code>.
   */
  private static boolean isModulusNonzero(IAST nonzeroNumerators, IAST denominators, IAST rules,
      IInteger modulus, EvalEngine engine) {
    if (nonzeroNumerators.isEmpty()) {
      return true;
    }
    for (IExpr expr : nonzeroNumerators) {
      if (engine.evaluate(F.Mod(F.subst(expr, rules), modulus)).isZero()) {
        return false;
      }
    }
    for (IExpr denominator : denominators) {
      if (!denominator.isOne()
          && engine.evaluate(F.Mod(F.subst(denominator, rules), modulus)).isZero()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Step to the next tuple of the complete residue system in lexicographical order, i.e. increment
   * the last entry of <code>residues</code> and carry over to the entries on the left.
   *
   * @param residues the current tuple; modified in place
   * @param modulus the modulus
   * @return <code>false</code> if the last tuple was already reached
   */
  private static boolean nextResidues(int[] residues, int modulus) {
    for (int i = residues.length - 1; i >= 0; i--) {
      if (++residues[i] < modulus) {
        return true;
      }
      residues[i] = 0;
    }
    return false;
  }

  /**
   * The maximum number of residues which are determined for a univariate system modulo a large
   * modulus.
   */
  private static final int MAX_MODULAR_ROOTS = 100_000;

  /** The time budget for factoring the modulus of a univariate system. */
  private static final long MODULUS_FACTORIZATION_MILLIS = 2000;

  /**
   * Solve one linear equation <code>c*x+u==0</code> with a unit <code>c</code> of the residue class
   * ring and a polynomial <code>u</code> in the parameters with integer coefficients.
   *
   * @return {@link F#NIL} if the system has another form
   */
  private static @AllowNIL IExpr solveModulusLinear(IAST equations, IAST variables,
      IInteger modulus, EvalEngine engine) {
    if (!equations.isList1() || !variables.isList1() || modulus.isOne()) {
      return F.NIL;
    }
    final IExpr x = variables.arg1();
    final IExpr coefficients = S.CoefficientList.of(engine, equations.arg1(), x);
    if (!coefficients.isList2() || !coefficients.first().isFree(x, true)
        || !coefficients.second().isInteger()
        || !((IInteger) coefficients.second()).gcd(modulus).isOne()) {
      return F.NIL;
    }
    final IExpr rest = coefficients.first();
    final IAST parameters = new VariablesSet(rest).getVarList();
    if (!engine.evalTrue(F.PolynomialQ(rest, parameters))
        || !hasIntegerCoefficients(rest, parameters, engine)) {
      return F.NIL;
    }
    final IExpr inverse = F.PowerMod(coefficients.second(), F.CN1, modulus);
    return engine.evaluate(F.list(
        F.list(F.Rule(x, F.PolynomialMod(F.Times(F.CN1, inverse, rest), modulus)))));
  }

  /** Whether no coefficient is a number like <code>Pi</code>, which has no residue. */
  private static boolean hasIntegerCoefficients(IExpr polynomial, IAST variables,
      EvalEngine engine) {
    if (variables.isEmpty()) {
      return polynomial.isInteger();
    }
    final IExpr rules = engine.evaluate(F.CoefficientRules(polynomial, variables));
    return rules.isList()
        && ((IAST) rules).forAll(rule -> rule.isRuleAST() && rule.second().isInteger());
  }

  /**
   * Solve univariate equations modulo <code>modulus</code> without enumerating the residues: the
   * roots of the first numerator are determined modulo every prime power of the factorization of
   * <code>modulus</code> (the roots modulo the prime by factoring over <code>GF(p)</code>, lifted
   * to the prime power digit by digit) and combined with the Chinese remainder theorem. The other
   * equations and the denominators are checked for each root.
   *
   * @return the list of solution lists in ascending order of the residues or {@link F#NIL} if the
   *         numerator has non integer coefficients or there are too many roots
   */
  private static IExpr solveModulusUnivariate(IAST numerators, IAST denominators,
      IExpr variable, IInteger modulus, EvalEngine engine) {
    IExpr coefficientList = S.CoefficientList.of(engine, numerators.arg1(), variable);
    if (!coefficientList.isList() || !((IAST) coefficientList).forAll(IExpr::isInteger)) {
      return F.NIL;
    }
    IAST coefficientAST = (IAST) coefficientList;
    BigInteger[] coefficients = new BigInteger[coefficientAST.argSize()];
    for (int i = 0; i < coefficients.length; i++) {
      coefficients[i] = ((IInteger) coefficientAST.get(i + 1)).toBigNumerator();
    }
    List<BigInteger> roots = modularRoots(coefficients, numerators.arg1(), variable, modulus,
        engine);
    if (roots == null) {
      return F.NIL;
    }
    boolean verify = numerators.argSize() > 1 || denominators.exists(d -> !d.isOne());
    IASTAppendable result = F.ListAlloc(roots.size());
    for (BigInteger root : roots) {
      IAST rules = F.list(F.Rule(variable, F.ZZ(root)));
      if (!verify || isModulusSolution(numerators, denominators, rules, modulus, engine)) {
        result.append(rules);
      }
    }
    return result;
  }

  /**
   * The roots of the integer polynomial with the <code>coefficients</code> (in ascending order of
   * the degree) modulo <code>modulus</code>, sorted ascending.
   *
   * @param polynomial the polynomial as an expression in <code>variable</code>
   * @return <code>null</code> if there are too many roots or the factorization failed
   */
  private static List<BigInteger> modularRoots(BigInteger[] coefficients, IExpr polynomial,
      IExpr variable, IInteger modulus, EvalEngine engine) {
    List<BigInteger> combined = new ArrayList<BigInteger>();
    combined.add(BigInteger.ZERO);
    if (modulus.isOne()) {
      return combined;
    }
    BigInteger combinedModulus = BigInteger.ONE;
    // a modulus with large prime factors isn't factored within the budget: give up instead of
    // spending the whole time limit of the evaluation
    IExpr factorization = TimeLimits.call(engine, () -> modulus.factorInteger(),
        MachineProfile.millis(MODULUS_FACTORIZATION_MILLIS), () -> F.NIL);
    if (!factorization.isList()) {
      return null;
    }
    IAST factors = (IAST) factorization;
    for (int i = 1; i < factors.size(); i++) {
      IAST primePower = (IAST) factors.get(i);
      BigInteger p = ((IInteger) primePower.arg1()).toBigNumerator();
      int k = primePower.arg2().toIntDefault();
      List<BigInteger> roots = primePowerRoots(coefficients, polynomial, variable, p, k, engine);
      if (roots == null || (long) combined.size() * roots.size() > MAX_MODULAR_ROOTS) {
        return null;
      }
      // Chinese remainder theorem: x == a mod combinedModulus and x == b mod p^k
      BigInteger pk = p.pow(k);
      BigInteger inverse = combinedModulus.modInverse(pk);
      List<BigInteger> next = new ArrayList<BigInteger>(combined.size() * roots.size());
      for (BigInteger a : combined) {
        for (BigInteger b : roots) {
          next.add(a.add(combinedModulus.multiply(b.subtract(a).multiply(inverse).mod(pk))));
        }
      }
      combined = next;
      combinedModulus = combinedModulus.multiply(pk);
    }
    Collections.sort(combined);
    return combined;
  }

  /**
   * The roots of the integer polynomial modulo the prime power <code>p^k</code>. A root
   * <code>r</code> modulo <code>q=p^j</code> lifts to the roots <code>r+t*q</code> modulo
   * <code>q*p</code> with <code>f(r)+t*q*f'(r) == 0</code> modulo <code>q*p</code>: a single one if
   * <code>f'(r)</code> isn't divisible by <code>p</code>, all <code>p</code> of them or none
   * otherwise.
   *
   * @return <code>null</code> if there are too many roots or the factorization failed
   */
  private static List<BigInteger> primePowerRoots(BigInteger[] coefficients, IExpr polynomial,
      IExpr variable, BigInteger p, int k, EvalEngine engine) {
    BigInteger pk = p.pow(k);
    if (isZeroModulo(coefficients, pk)) {
      // every residue is a root
      return pk.compareTo(BigInteger.valueOf(MAX_MODULAR_ROOTS)) > 0 ? null : allResidues(pk);
    }
    List<BigInteger> roots = isZeroModulo(coefficients, p) //
        ? (p.compareTo(BigInteger.valueOf(MAX_MODULAR_ROOTS)) > 0 ? null : allResidues(p)) //
        : primeRoots(polynomial, variable, p);
    if (roots == null) {
      return null;
    }
    BigInteger[] derivative = new BigInteger[Math.max(coefficients.length - 1, 0)];
    for (int i = 0; i < derivative.length; i++) {
      derivative[i] = coefficients[i + 1].multiply(BigInteger.valueOf(i + 1L));
    }
    BigInteger q = p;
    for (int j = 1; j < k; j++) {
      engine.checkTimeLimit();
      BigInteger qp = q.multiply(p);
      List<BigInteger> lifted = new ArrayList<BigInteger>();
      for (BigInteger r : roots) {
        BigInteger value = evaluateModulo(coefficients, r, qp);
        BigInteger slope = evaluateModulo(derivative, r, p);
        if (slope.signum() != 0) {
          BigInteger t = value.divide(q).negate().multiply(slope.modInverse(p)).mod(p);
          lifted.add(r.add(t.multiply(q)));
        } else if (value.signum() == 0) {
          if (lifted.size() + p.longValue() > MAX_MODULAR_ROOTS
              || p.bitLength() > Integer.SIZE - 2) {
            return null;
          }
          for (BigInteger t = BigInteger.ZERO; t.compareTo(p) < 0; t = t.add(BigInteger.ONE)) {
            lifted.add(r.add(t.multiply(q)));
          }
        }
      }
      roots = lifted;
      q = qp;
    }
    return roots;
  }

  /**
   * The roots of the polynomial modulo the prime <code>p</code>, which isn't the zero polynomial
   * modulo <code>p</code>: the linear factors of its factorization over <code>GF(p)</code>.
   *
   * @return <code>null</code> if the factorization failed
   */
  private static List<BigInteger> primeRoots(IExpr polynomial, IExpr variable, BigInteger p) {
    return primeRoots(JASModular.of(F.ZZ(p), F.list(variable)), polynomial);
  }

  /**
   * The roots of a polynomial with integer coefficients in one variable modulo the prime
   * <code>p</code>, in ascending order. Every residue is a root of a polynomial which is
   * <code>0</code> modulo <code>p</code>.
   *
   * @param polynomial a polynomial with integer coefficients in <code>variable</code>
   * @param variable the variable
   * @param p a prime
   * @return <code>null</code> if the polynomial has a non-integer coefficient, there are too many
   *         roots, or the factorization failed
   */
  public static List<BigInteger> primeModularRoots(IExpr polynomial, IExpr variable,
      BigInteger p) {
    EvalEngine engine = EvalEngine.get();
    IExpr coefficientList = S.CoefficientList.of(engine, polynomial, variable);
    if (!coefficientList.isList() || !((IAST) coefficientList).forAll(IExpr::isInteger)) {
      return null;
    }
    IAST coefficientAST = (IAST) coefficientList;
    BigInteger[] coefficients = new BigInteger[coefficientAST.argSize()];
    for (int i = 0; i < coefficients.length; i++) {
      coefficients[i] = ((IInteger) coefficientAST.get(i + 1)).toBigNumerator();
    }
    if (isZeroModulo(coefficients, p)) {
      return p.compareTo(BigInteger.valueOf(MAX_MODULAR_ROOTS)) > 0 ? null : allResidues(p);
    }
    return primeRoots(polynomial, variable, p);
  }

  private static <C extends GcdRingElem<C> & Modular> List<BigInteger> primeRoots(
      JASModular<C> jas, IExpr polynomial) {
    SortedMap<GenPolynomial<C>, Long> factors;
    try {
      factors = jas.factors(jas.expr2JAS(polynomial), false);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
    List<BigInteger> roots = new ArrayList<BigInteger>();
    for (GenPolynomial<C> factor : factors.keySet()) {
      if (factor.degree() == 1) {
        GenPolynomial<C> monic = factor.monic();
        C constant = monic.coefficient(monic.ring.evzero);
        roots.add(constant.negate().getInteger().getVal());
      }
    }
    Collections.sort(roots);
    return roots;
  }

  private static boolean isZeroModulo(BigInteger[] coefficients, BigInteger modulus) {
    for (BigInteger coefficient : coefficients) {
      if (coefficient.mod(modulus).signum() != 0) {
        return false;
      }
    }
    return true;
  }

  private static List<BigInteger> allResidues(BigInteger modulus) {
    int size = modulus.intValue();
    List<BigInteger> residues = new ArrayList<BigInteger>(size);
    for (int i = 0; i < size; i++) {
      residues.add(BigInteger.valueOf(i));
    }
    return residues;
  }

  /** Horner's scheme modulo <code>modulus</code>. */
  private static BigInteger evaluateModulo(BigInteger[] coefficients, BigInteger x,
      BigInteger modulus) {
    BigInteger result = BigInteger.ZERO;
    for (int i = coefficients.length - 1; i >= 0; i--) {
      result = result.multiply(x).add(coefficients[i]).mod(modulus);
    }
    return result;
  }
}
