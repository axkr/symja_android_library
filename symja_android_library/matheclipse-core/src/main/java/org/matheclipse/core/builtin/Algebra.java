package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import static org.matheclipse.core.expression.F.Arg;
import static org.matheclipse.core.expression.F.C1D2;
import static org.matheclipse.core.expression.F.C2;
import static org.matheclipse.core.expression.F.Divide;
import static org.matheclipse.core.expression.F.Floor;
import static org.matheclipse.core.expression.F.Log;
import static org.matheclipse.core.expression.F.Negate;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Times;
import static org.matheclipse.core.expression.S.E;
import static org.matheclipse.core.expression.S.I;
import static org.matheclipse.core.expression.S.Pi;
import static org.matheclipse.core.expression.S.Power;
import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.JASIExpr;
import org.matheclipse.core.convert.JASModular;
import org.matheclipse.core.convert.JASQuotient;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.steps.StepLevel;
import org.matheclipse.core.eval.SimplifyUtil;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.expression.DefaultDict;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPatternSequence;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.polynomials.SparsePolynomials;
import org.matheclipse.core.polynomials.AlgebraicCoefficientGCD;
import org.matheclipse.core.polynomials.NumberFieldFactor;
import org.matheclipse.core.polynomials.PolynomialHomogenization;
import org.matheclipse.core.polynomials.QuarticSolver;
import org.matheclipse.core.polynomials.UnivariateModularGCD;
import org.matheclipse.core.polynomials.longexponent.ExprMonomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.reflection.system.ApartSquareFree;
import org.matheclipse.core.reflection.system.Solve.SolveData;
import org.matheclipse.core.reflection.system.TrigExpand;
import org.matheclipse.core.visit.VisitorExpr;
import org.matheclipse.parser.client.ParserConfig;
import edu.jas.arith.BigRational;
import edu.jas.arith.Modular;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.PolyUtil;
import edu.jas.structure.GcdRingElem;
import edu.jas.ufd.FactorAbstract;
import edu.jas.ufd.FactorFactory;
import edu.jas.ufd.GCDFactory;
import edu.jas.ufd.GreatestCommonDivisorAbstract;
import edu.jas.ufd.Quotient;

public class Algebra {
  /**
   *
   *
   * <h2>Apart</h2>
   *
   * <pre>
   * <code>Apart(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * rewrites <code>expr</code> as a sum of individual fractions.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Apart(expr, var)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * treats <code>var</code> as main variable.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Apart((x-1)/(x^2+x))
   * 2/(x+1)-1/x
   *
   * &gt;&gt; Apart(1 / (x^2 + 5x + 6))
   * 1/(2+x)+1/(-3-x)
   * </code>
   * </pre>
   *
   * <p>
   * When several variables are involved, the results can be different depending on the main
   * variable:
   *
   * <pre>
   * <code>&gt;&gt; Apart(1 / (x^2 - y^2), x)
   * -1 / (2 y (x + y)) + 1 / (2 y (x - y))
   * &gt;&gt; Apart(1 / (x^2 - y^2), y)
   * 1 / (2 x (x + y)) + 1 / (2 x (x - y))
   * </code>
   * </pre>
   *
   * <p>
   * 'Apart' is 'Listable':
   *
   * <pre>
   * <code>&gt;&gt; Apart({1 / (x^2 + 5x + 6)})
   * {1/(2+x)+1/(-3-x)}
   * </code>
   * </pre>
   *
   * <p>
   * But it does not touch other expressions:
   *
   * <pre>
   * <code>&gt;&gt; Sin(1 / (x ^ 2 - y ^ 2)) // Apart
   * Sin(1/(x^2-y^2))
   * </code>
   * </pre>
   */
  /**
   * The expression with machine numbers for its numbers, but not for the exponents of its powers:
   * <code>N</code> would give <code>x^2.0</code>, which is no polynomial.
   */
  private static IExpr machineCoefficients(IExpr expr, EvalEngine engine) {
    if (expr.isNumber()) {
      return engine.evalN(expr);
    }
    if (expr.isPower()) {
      return F.Power(machineCoefficients(expr.base(), engine), expr.exponent());
    }
    if (expr.isAST()) {
      return ((IAST) expr).map(x -> machineCoefficients(x, engine), 1);
    }
    return expr;
  }

  private static class Apart extends AbstractFunctionEvaluator {

    @Override
    public boolean isResultRemembered() {
      return true;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 2 && ast.last().isRuleAST()) {
        // the options with their default values change nothing; other settings are not
        // implemented
        IASTAppendable withoutOptions = F.ast(S.Apart);
        for (IExpr arg : ast) {
          if (arg.isRuleAST() && (arg.first() == S.Modulus || arg.first() == S.Trig)) {
            if (!arg.second().isZero() && arg.second() != S.False) {
              if (arg.first() != S.Modulus) {
                return F.NIL;
              }
              return ast.arg1().isRational()
                  ? residue((IRational) ast.arg1(), arg.second(), S.Apart, engine)
                  : ApartSquareFree.apartModulus(ast.arg1(), arg.second(), false, S.Apart, engine);
            }
          } else {
            withoutOptions.append(arg);
          }
        }
        return withoutOptions.argSize() < ast.argSize() ? withoutOptions : F.NIL;
      }
      IExpr arg1 = ast.arg1();
      IAST tempAST = CompareUtil.threadListLogicEquationRuleOperators(arg1, ast, 1);
      if (tempAST.isPresent()) {
        return tempAST;
      }

      IExpr withStrings = AlgebraUtil.evaluateWithStringGenerators(ast, engine);
      if (withStrings.isPresent()) {
        return withStrings;
      }

      VariablesSet eVar = new VariablesSet(arg1);
      if (eVar.isSize(0)) {
        // A variable-free product has no partial fraction decomposition, so this simplifies it
        // instead — as a convenience for a direct Apart(...) call. Not while the simplifier is
        // already running: Simplify() offers Apart() as one rewrite candidate per node and per
        // fixpoint pass, and each of those calls would start a whole nested FullSimplify over an
        // expression the surrounding pipeline is simplifying anyway.
        if (engine.getSimplifyDepth() == 0 && arg1.isTimes() && arg1.isNumericFunction()
            && arg1.leafCount() < Config.MAX_SIMPLIFY_APART_LEAFCOUNT) {
          return SimplifyUtil.simplifyStep(arg1, arg1, true, true, engine);
        }
        return F.evalExpandAll(arg1, engine);
      }
      IAST variableList = null;
      if (ast.isAST2()) {
        if (isKernel(ast.arg2())) {
          return apartInKernel(arg1, ast.arg2(), engine);
        }
        variableList = Validate.checkIsVariableOrVariableList(ast, 2, ast.topHead(), engine);
        if (variableList.isNIL()) {
          return F.NIL;
        }
        if (variableList.argSize() == 1 && variableList.arg1().isSymbol()) {
          IExpr collected = collectedCoefficients(arg1, variableList.arg1(), engine);
          if (collected.isPresent()) {
            return collected;
          }
          IExpr constant = apartWithConstantKernels(arg1, variableList.arg1(), engine);
          if (constant.isPresent()) {
            return constant;
          }
        }
      } else {
        IAST kernels = apartKernels(arg1, engine);
        if (kernels.argSize() > 0) {
          // the last kernel, the symbols ordered before the other kernels like Sin(x) or E^x;
          // the others are constants
          IExpr last = kernels.last();
          if (isKernel(last)) {
            return apartInKernel(arg1, last, engine);
          }
          if (kernels.argSize() > 1) {
            // with more than one kernel the coefficients are factored without a denominator too:
            // (1+x)^2+y
            IExpr collected = collectedCoefficients(arg1, last, false, engine);
            return collected.isPresent() ? collected : apartTermwise(arg1, last, false, engine);
          }
        }
        if (!eVar.isSize(1)) {
          // partial fraction only possible for univariate polynomials
          return F.evalExpandAll(arg1, engine);
        }
        variableList = eVar.getVarList();
      }
      if (variableList.size() != 2) {
        return F.evalExpandAll(arg1, engine);
      }
      return apartTerm(arg1, variableList.arg1(), engine);
    }

    /** A function of <code>Sin(z)</code> or <code>y(3)</code> is decomposed in a symbol for it. */
    private static boolean isKernel(IExpr variable) {
      return variable.isAST() && !variable.isNumericFunction(true);
    }

    /**
     * The kernels of <code>expr</code> Apart can decompose in: the variables, and the powers of a
     * number with a symbolic exponent like <code>E^x</code>; the symbols first, each group in
     * canonical order.
     */
    private static IAST apartKernels(IExpr expr, EvalEngine engine) {
      java.util.Set<IExpr> found = new java.util.TreeSet<>();
      IExpr variables = engine.evaluate(F.Variables(expr));
      if (variables.isList()) {
        for (IExpr v : (IAST) variables) {
          if (!v.isNumericFunction(true)) {
            found.add(v);
          }
        }
      }
      // a traversal of all subexpressions; the predicate collects and never stops it
      expr.isFree(x -> {
        if (x.isPower() && x.base().isNumericFunction(true)
            && !x.exponent().isNumericFunction(true)) {
          found.add(x);
        }
        return false;
      }, false);
      IASTAppendable kernels = F.ListAlloc(found.size());
      found.stream().filter(IExpr::isSymbol).forEach(kernels::append);
      found.stream().filter(k -> !k.isSymbol()).forEach(kernels::append);
      return kernels;
    }

    private static IExpr apartInKernel(IExpr arg1, IExpr kernel, EvalEngine engine) {
      ISymbol t = F.Dummy("ap$t");
      IExpr inT = engine.evaluate(F.subst(arg1, kernel, t));
      // in a function kernel like Cos(x) the coefficients are factored without a denominator too:
      // (1+x)^2+Cos(x)
      IExpr result = collectedCoefficients(inT, t, false, engine);
      if (result.isNIL()) {
        result = apartTermwise(inT, t, true, engine);
      }
      return engine.evaluate(F.subst(result, t, kernel));
    }

    /**
     * A polynomial in <code>variable</code> with fractions in its coefficients has no partial
     * fractions in it: its coefficients, collected by powers of the variable, are each brought
     * over a common denominator in factored form, <code>x/((-1+x)*(1+x))+y</code> for
     * <code>x/(x^2-1)+y</code> in <code>y</code>.
     *
     * @return {@link F#NIL} if <code>expr</code> is no such polynomial
     */
    private static @AllowNIL IExpr collectedCoefficients(IExpr expr, IExpr variable,
        EvalEngine engine) {
      return collectedCoefficients(expr, variable, true, engine);
    }

    /**
     * @param withDenominator only a polynomial with a denominator in a coefficient is collected
     */
    private static @AllowNIL IExpr collectedCoefficients(IExpr expr, IExpr variable,
        boolean withDenominator, EvalEngine engine) {
      if (engine.getSimplifyDepth() > 0 || !expr.isPolynomial(variable)
          || (withDenominator && !hasDenominatorIn(expr, x -> true))
          || hasDenominatorIn(expr, variable)) {
        // not as a rewrite candidate of the simplifier, which compares the decomposed forms
        return F.NIL;
      }
      IExpr coefficients = engine.evaluate(F.CoefficientList(expr, variable));
      if (!coefficients.isList()) {
        return F.NIL;
      }
      IAST list = (IAST) coefficients;
      if (!list.forAll(Apart::isRationalFunction)) {
        // a coefficient with other functions like Log(4)-Log(5) keeps its form
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(list.argSize());
      for (int k = 1; k < list.size(); k++) {
        IExpr coefficient = engine.evaluate(F.Factor(F.Together(list.get(k))));
        sum.append(F.Times(coefficient, F.Power(variable, F.ZZ(k - 1))));
      }
      return engine.evaluate(sum);
    }

    /**
     * Whether <code>expr</code> is a rational function of its variables and kernels: no numeric
     * function like <code>Log(4)</code> or <code>Sqrt(2)</code> stands in it.
     */
    private static boolean isRationalFunction(IExpr expr) {
      return expr.isFree(x -> x.isAST() && !x.isPlus() && !x.isTimes()
          && !(x.isPower() && x.exponent().isInteger()) && x.isNumericFunction(true), true);
    }

    /**
     * Decompose in the symbol <code>variable</code> while the functions of it which are no
     * polynomials, like <code>y(x)</code> or <code>Sin(x)</code>, are constants:
     * <code>(x*y(x))/(x^2-1)</code> is <code>y(x)/(2*(-1+x))+y(x)/(2*(1+x))</code>.
     *
     * @return {@link F#NIL} if there are no such functions
     */
    private static @AllowNIL IExpr apartWithConstantKernels(IExpr expr, IExpr variable,
        EvalEngine engine) {
      IAST kernels = apartKernels(expr, engine);
      IASTAppendable forward = F.ListAlloc();
      IASTAppendable backward = F.ListAlloc();
      for (IExpr kernel : kernels) {
        if (!kernel.isSymbol() && !kernel.isFree(variable)) {
          ISymbol constant = F.Dummy("ap$c" + forward.size());
          forward.append(F.Rule(kernel, constant));
          backward.append(F.Rule(constant, kernel));
        }
      }
      if (forward.isEmpty()) {
        return F.NIL;
      }
      IExpr substituted = engine.evaluate(F.ReplaceAll(expr, forward));
      if (!substituted.isFree(variable) && substituted.isFree(x -> x.isAST() && !x.isFree(variable)
          && !x.isPlus() && !x.isTimes() && !x.isPower(), false)) {
        if (!hasDenominatorIn(substituted, variable)) {
          // nothing to decompose: the kernels in it change nothing
          return F.NIL;
        }
        IExpr result = collectedCoefficients(substituted, variable, engine);
        if (result.isNIL()) {
          result = apartTermwise(substituted, variable, false, engine);
        }
        if (result.isPresent()) {
          return engine.evaluate(F.ReplaceAll(result, backward));
        }
      }
      return F.NIL;
    }

    /**
     * Each term with the variable in a denominator is decomposed. A term with another denominator
     * stays as it is; a polynomial is multiplied out, but not in a kernel, where nothing is to be
     * decomposed.
     */
    private static IExpr apartTermwise(IExpr arg1, IExpr variable, boolean kernel,
        EvalEngine engine) {
      if (arg1.isPlus()) {
        return engine.evaluate(
            ((IAST) arg1).map(term -> apartTermOrKeep(term, variable, kernel, engine)));
      }
      return apartTermOrKeep(arg1, variable, kernel, engine);
    }

    private static IExpr apartTermOrKeep(IExpr term, IExpr variable, boolean kernel,
        EvalEngine engine) {
      if (hasDenominatorIn(term, variable)) {
        return apartTerm(term, variable, engine);
      }
      return kernel || hasDenominatorIn(term, x -> true) ? term : F.evalExpandAll(term, engine);
    }

    private static boolean hasDenominatorIn(IExpr term, IExpr variable) {
      return hasDenominatorIn(term, base -> !base.isFree(variable));
    }

    private static boolean hasDenominatorIn(IExpr term,
        java.util.function.Predicate<IExpr> base) {
      return !term.isFree(
          x -> x.isPower() && x.exponent().isNegativeResult() && base.test(x.base()), true);
    }

    private static @AllowNIL IExpr apartTerm(IExpr arg1, IExpr variable, EvalEngine engine) {
      if ((arg1.isTimes() || arg1.isPower())
          && !arg1.isFree(x -> x instanceof INum || x instanceof IComplexNum, true)
          && arg1.isFree(x -> x.isArbitraryPrecisionNumber(), true)) {
        // Machine numbers: the denominator is not factored, and common factors do not cancel.
        // The rational form is decomposed, and its numbers are given back as machine numbers.
        IExpr rationalized = AbstractFractionSym.rationalize(arg1, false);
        if (rationalized.isPresent() && rationalized.isFree(x -> x.isInexactNumber(), true)) {
          IExpr exact = engine.evaluate(F.Apart(rationalized, variable));
          // a linear factor of a denominator with the coefficient 1 for the variable:
          // 1.33333/(-0.5+x) and not 2.66667/(-1.0+2.0*x)
          exact = exact.replaceAll(x -> {
            if (x.isPower() && x.exponent().isNegativeResult() && x.exponent().isInteger()
                && x.base().isPolynomial(variable)) {
              IExpr coefficients = engine.evaluate(F.CoefficientList(x.base(), variable));
              if (coefficients.isList() && coefficients.argSize() == 2
                  && !coefficients.second().isOne()) {
                IExpr leading = coefficients.second();
                return F.Times(F.Power(leading, x.exponent()),
                    F.Power(F.Plus(F.Divide(coefficients.first(), leading), variable),
                        x.exponent()));
              }
            }
            return F.NIL;
          }).orElse(exact);
          return engine.evaluate(machineCoefficients(engine.evaluate(exact), engine));
        }
      }
      if (arg1.isTimes() || arg1.isPower()) {
        Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(arg1, false);
        if (parts.isPresent()) {
          IExpr denominator = parts.get()[1];
          if (denominator.isTimes()) {
            // factors free of the variable divide every term: x^2/(a*(x-1)) is
            // 1/a+1/(a*(-1+x))+x/a
            IAST[] split = ((IAST) denominator).filter(x -> x.isFree(variable));
            IExpr constant = split[0].oneIdentity1();
            IExpr rest = split[1].oneIdentity1();
            if (!constant.isNumber() && !rest.isOne()) {
              IExpr temp =
                  AlgebraUtil.partsApart(new IExpr[] {parts.get()[0], rest}, variable, engine);
              if (temp.isPresent()) {
                if (!temp.isPlus()) {
                  // one fraction: nothing to decompose, the factored form stays
                  return arg1;
                }
                IExpr inverse = F.Power(constant, F.CN1);
                // the polynomial part is multiplied out; the numerator of a partial fraction
                // stays one sum: (1+x)/((-1+x)*(-1+y)) in y
                return engine.evaluate(((IAST) temp)
                    .map(t -> hasDenominatorIn(t, variable) ? F.Times(inverse, t)
                        : F.Expand(F.Times(inverse, t))));
              }
            }
          }
          IExpr temp = AlgebraUtil.partsApart(parts.get(), variable, engine);
          if (temp.isPresent()) {
            return temp;
          }
        } else if (arg1.isPolynomial(variable)) {
          // a polynomial has no fractions to separate, it is multiplied out
          return F.evalExpandAll(arg1, engine);
        }
        return arg1;
      }
      if (arg1.isPlus() && hasDenominatorIn(arg1, variable)
          && arg1.isFree(x -> x.isInexactNumber() || (x.isAST() && !x.isPlus() && !x.isTimes()
              && !(x.isPower() && x.exponent().isInteger()) && !x.isFree(variable)), true)) {
        // a sum of rational functions is decomposed as one fraction, so that the decomposition of
        // a decomposition is the same: 1/(2*(-1+x))-1/(2*(1+x)) keeps its factored denominators
        IExpr together = engine.evaluate(F.Together(arg1));
        if (together.isTimes() || together.isPower()) {
          return apartTerm(together, variable, engine);
        }
      }
      return F.evalExpandAll(arg1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, F.list(F.Rule(S.Modulus, F.C0), F.Rule(S.Trig, S.False)));
    }
  }

  /**
   *
   *
   * <h2>Cancel</h2>
   *
   * <pre>
   * <code>Cancel(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * cancels out common factors in numerators and denominators.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Cancel(x / x ^ 2)
   * 1/x
   * </code>
   * </pre>
   *
   * <p>
   * 'Cancel' threads over sums:
   *
   * <pre>
   * <code>&gt;&gt; Cancel(x / x ^ 2 + y / y ^ 2)
   * 1/x+1/y
   *
   * &gt;&gt; Cancel(f(x) / x + x * f(x) / x ^ 2)
   * (2*f(x))/x
   * </code>
   * </pre>
   */
  public static class Cancel extends AbstractFunctionEvaluator {

    private static @AllowNIL IExpr cancelPowerTimes(IExpr powerTimesAST, EvalEngine engine)
        throws JASConversionException {
      Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(powerTimesAST, false);
      if (parts.isPresent()) {
        IExpr p00 = parts.get()[0];
        IExpr p01 = F.C1;
        IExpr p10 = parts.get()[1];
        IExpr p11 = F.C1;
        // VariablesSet eVar = new VariablesSet(powerTimesAST);
        // IASTAppendable variables = eVar.getVarList();
        if (p00.isPlus()) {
          IAST numParts = p00.partitionPlus(x -> AlgebraUtil.isPolynomial(x), F.C0, F.C1, S.List);
          if (numParts.isPresent() && !numParts.arg1().isOne()) {
            p00 = numParts.arg1();
            p01 = numParts.arg2();
          }
        }

        if (p10.isPlus()) {
          IAST denParts = p10.partitionPlus(x -> AlgebraUtil.isPolynomial(x), F.C0, F.C1, S.List);
          if (denParts.isPresent() && !denParts.arg1().isOne()) {
            p10 = denParts.arg1();
            p11 = denParts.arg2();
          }
        }
        if (!p10.isOne()) {
          Optional<IExpr[]> result = AlgebraUtil.cancelGCD(p00, p10);
          if (result.isPresent()) {
            IExpr[] elements = result.get();
            IExpr commonFactor = elements[0];
            IExpr numeratorPolynomial = elements[1];
            IExpr denominatorPolynomial = elements[2];
            // (commonFactor * numeratorPolynomial * p01) / (denominatorPolynomial * p11)
            return engine.evaluate(F.Times(commonFactor, numeratorPolynomial, p01,
                F.Power(F.Times(denominatorPolynomial, p11), F.CN1)));
          }
        }
      }
      return F.NIL;
    }

    // private static IExpr[] cancelQuotientRemainder(final IExpr arg1, IExpr arg2, IExpr variable)
    // {
    // IExpr[] result = new IExpr[2];
    // try {
    //
    // JASConvert<BigRational> jas = new JASConvert<BigRational>(variable, BigRational.ZERO);
    // GenPolynomial<BigRational> poly1 = jas.expr2JAS(arg1, false);
    // GenPolynomial<BigRational> poly2 = jas.expr2JAS(arg2, false);
    // if (poly1.degree() > poly2.degree()) {
    // GenPolynomial<BigRational>[] divRem = poly1.quotientRemainder(poly2);
    // if (!divRem[1].isZERO()) {
    // return null;
    // }
    // result[0] = jas.rationalPoly2Expr(divRem[0], false);
    // result[1] = F.C1;
    // } else {
    // GenPolynomial<BigRational>[] divRem = poly2.quotientRemainder(poly1);
    // if (!divRem[1].isZERO()) {
    // return null;
    // }
    // result[0] = F.C1;
    // result[1] = jas.rationalPoly2Expr(divRem[0], false);
    // }
    // return result;
    // } catch (JASConversionException e1) {
    // try {
    // JASIExpr jas = new JASIExpr(variable, ExprRingFactory.CONST);
    // GenPolynomial<IExpr> poly1 = jas.expr2IExprJAS(arg1);
    // GenPolynomial<IExpr> poly2 = jas.expr2IExprJAS(arg2);
    // if (poly1.degree() > poly2.degree()) {
    // GenPolynomial<IExpr>[] divRem = poly1.quotientRemainder(poly2);
    // if (!divRem[1].isZERO()) {
    // return null;
    // }
    // result[0] = jas.exprPoly2Expr(divRem[0], variable);
    // result[1] = F.C1;
    // } else {
    // GenPolynomial<IExpr>[] divRem = poly2.quotientRemainder(poly1);
    // if (!divRem[1].isZERO()) {
    // return null;
    // }
    // result[0] = F.C1;
    // result[1] = jas.exprPoly2Expr(divRem[0]);
    // }
    // return result;
    // } catch (JASConversionException e) {
    // LOGGER.debug("Cancel.cancelQuotientRemainder() failed", e);
    // }
    // }
    // return null;
    // }

    private @AllowNIL IExpr cancelFractionPowers(EvalEngine engine, IExpr arg1) {
      IExpr temp;
      Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(arg1, false);
      if (parts.isPresent()) {
        IExpr numerator = parts.get()[0];
        IExpr denominator = parts.get()[1];
        // use long values see: https://lgtm.com/rules/7900075/
        long numerExponent = 1L;
        long denominatorExponent = 1L;
        if (numerator.isPowerInteger() || denominator.isPowerInteger()) {
          if (numerator.isPower()) {
            numerExponent = numerator.exponent().toIntDefault();
            numerator = numerator.base();
          }
          if (denominator.isPower()) {
            denominatorExponent = denominator.exponent().toIntDefault();
            denominator = denominator.base();
          }
          // a numerator which is no power may share a factor with more than one copy of the
          // denominator's base: 2*x^3/(5*x+5*x^2-x^3)^2 is left to the general cancellation
          if (numerExponent > 0 && denominatorExponent > 0
              && (numerExponent > 1 || denominatorExponent == 1)) {
            temp = cancelNIL(F.Times(numerator, F.Power(denominator, -1)), engine);
            if (temp.isPresent()) {
              if (numerExponent > denominatorExponent) {
                long exp = numerExponent - denominatorExponent;
                // numerator/denominator is n/d without common factors, and the greatest common
                // divisor g is denominator/d:
                // numerator^a/denominator^b is n^a*g^(a-b)/d^b
                IExpr n = engine.evaluate(F.Numerator(temp));
                IExpr d = engine.evaluate(F.Denominator(temp));
                IExpr g = d.isOne() ? denominator
                    : engine.evaluate(F.Cancel(F.Divide(denominator, d)));
                IExpr product = F.Times(F.Power(n, numerExponent), F.Power(g, exp),
                    F.Power(d, -denominatorExponent));
                if (!d.isOne()) {
                  // g and d can still have common factors
                  product = engine.evaluate(product);
                  return cancelNIL(product, engine).orElse(product);
                }
                return product;
              } else if (numerExponent < denominatorExponent) {
                long exp = denominatorExponent - numerExponent;
                // result^numerExponent / denom^exp
                return F.Times(F.Power(temp, numerExponent), F.Power(denominator, -1 * exp));
              }
              return F.Power(temp, numerExponent);
            }
          }
        }
      }
      return F.NIL;
    }

    /**
     * The form of a cancelled fraction of two sums: numerator and denominator multiplied out, the
     * numeric content of the denominator in front: <code>(x^4-16)/(x^6-64)</code> is
     * <code>(4+x^2)/(16+4*x^2+x^4)</code>, <code>(2*x^3+x^2+6*x+3)/(4*x+20)</code> is
     * <code>(3+6*x+x^2+2*x^3)/(4*(5+x))</code>.
     */
    private static IExpr expandedFraction(IExpr numerator, IExpr denominator,
        EvalEngine engine) {
      IExpr expandedNumerator = engine.evaluate(F.Expand(numerator));
      IExpr expandedDenominator = engine.evaluate(F.Expand(denominator));
      if (expandedDenominator.isPlus()) {
        expandedDenominator = engine.evaluate(F.FactorTerms(expandedDenominator));
      }
      return engine.evaluate(F.Divide(expandedNumerator, expandedDenominator));
    }

    /**
     * The form of a fraction of polynomials. The common monomial of the terms of an expanded
     * denominator with rational coefficients is taken out, together with its rational content with
     * the sign of the lexicographically leading term, which goes into the numerator:
     * <code>(1+x)/(2*x+4*x^2)</code> is <code>(1+x)/(2*x*(1+2*x))</code>,
     * <code>(x+y)/(x+x^2*y+x*y^2)</code> is <code>(x+y)/(x*(1+x*y+y^2))</code>,
     * <code>(x-3)/(-x-2*x^2)</code> is <code>(3-x)/(x*(1+2*x))</code> and
     * <code>(1+x)/(1-x)</code> is <code>(-1-x)/(-1+x)</code>. The content of a numerator with
     * rational coefficients, or with rational multiples of <code>I</code>, other than
     * <code>1</code> and <code>-1</code> is taken out with the sign of the leading term:
     * <code>(6-3*x)/(1+2*x)</code> is <code>(-3*(-2+x))/(1+2*x)</code>. A numerator
     * <code>-1</code> over a sum without content goes into the sum: <code>-1/(x^2-x)</code> is
     * <code>1/((1-x)*x)</code> and <code>-1/(1+x)</code> is <code>1/(-1-x)</code>, but
     * <code>-1/(2+2*x)</code> is <code>-1/(2*(1+x))</code>. A reciprocal keeps its denominator:
     * <code>1/(-x+x^2)</code>.
     *
     * @return {@link F#NIL} if the fraction keeps its form
     */
    private static @AllowNIL IExpr contentForm(IExpr fraction, EvalEngine engine) {
      if (!fraction.isTimes() || ((IAST) fraction)
          .forAll(f -> f.isPower() && f.exponent().isInteger() && f.exponent().isNegative())) {
        // a reciprocal keeps its denominator
        return F.NIL;
      }
      Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(fraction, false);
      if (!parts.isPresent()) {
        return F.NIL;
      }
      // the sign of -1/p is the sign of the denominator -p
      IExpr numerator = parts.get()[0];
      IExpr denominator = parts.get()[1];
      if (denominator.isNumber()) {
        return F.NIL;
      }
      IAST variables = new VariablesSet(fraction).getVarList();
      if (variables.argSize() == 0) {
        return F.NIL;
      }
      boolean changed = false;
      if (numerator.isPlus()) {
        IExpr content = numeratorContent(numerator, variables, engine);
        if (content.isPresent()) {
          numerator = F.Times(content,
              engine.evaluate(F.Expand(F.Times(F.Power(content, F.CN1), numerator))));
          changed = true;
        }
      }
      IRational numericFactor = F.C1;
      IExpr polynomial = denominator;
      if (denominator.isTimes() && denominator.argSize() == 2 && denominator.first().isRational()) {
        numericFactor = (IRational) denominator.first();
        polynomial = denominator.second();
      } else if (denominator.isTimes()) {
        IExpr product = productForm((IAST) denominator, numerator, variables, engine);
        if (product.isPresent()) {
          return product;
        }
        return changed ? engine.evaluate(F.Times(numerator, F.Power(denominator, F.CN1)))
            : F.NIL;
      }
      if (polynomial.isPower() && polynomial.base().isPlus() && polynomial.exponent().isInteger()
          && polynomial.exponent().isPositive()) {
        // the content of a power of a sum with the sign of the leading coefficient:
        // x/(2-2*x)^3 is -x/(8*(-1+x)^3), x/(2-2*x)^2 is x/(4*(-1+x)^2), and its common monomial:
        // x/(a*x+a*y)^2 is x/(a^2*(x+y)^2)
        IAST rules = coefficientRules(polynomial.base(), variables, engine);
        int n = polynomial.exponent().toIntDefault();
        IRational content = signedContent(rules, polynomial);
        if (content != null && n > 1) {
          IExpr monomial = commonMonomial(rules, variables).orElse(F.C1);
          if (!content.isOne() || !monomial.isOne()) {
            IExpr primitive = engine.evaluate(F.Expand(
                F.Times(content.inverse(), F.Power(monomial, F.CN1), polynomial.base())));
            IRational power = content.powerRational(n);
            if (power.isNegative()) {
              power = power.negate();
              numerator = engine.evaluate(F.Times(F.CN1, numerator));
            }
            denominator = F.Times(numericFactor.multiply(power), F.Power(monomial, F.ZZ(n)),
                F.Power(primitive, n));
            changed = true;
          }
        }
      }
      IAST rules = polynomial.isPlus() ? coefficientRules(polynomial, variables, engine) : F.NIL;
      IRational content = signedContent(rules, polynomial);
      if (content != null) {
        IExpr monomial = commonMonomial(rules, variables);
        if (monomial.isPresent()) {
          IExpr primitive = polynomial;
          if (!monomial.isOne() || !content.isOne()) {
            primitive = engine.evaluate(
                F.Expand(F.Times(content.inverse(), F.Power(monomial, F.CN1), polynomial)));
            changed = true;
          }
          if (content.isNegative()) {
            content = content.negate();
            numerator = engine.evaluate(F.Times(F.CN1, numerator));
          }
          IRational factor = numericFactor.multiply(content);
          if (numerator.isMinusOne() && factor.isOne() && primitive.isPlus()) {
            // -1/p is 1/(-p)
            numerator = F.C1;
            primitive = engine.evaluate(F.Negate(primitive));
            changed = true;
          } else if (numerator.isOne() && factor.isOne() && primitive.isPlus()) {
            // the numerator -1 of the product went into the sum already: -1/(x+y) is 1/(-x-y)
            changed = true;
          }
          denominator = F.Times(factor, monomial, primitive);
        }
      }
      if (!changed) {
        return F.NIL;
      }
      return engine.evaluate(F.Times(numerator, F.Power(denominator, F.CN1)));
    }

    /**
     * The rational content of the polynomial <code>p</code> given by its coefficient
     * <code>rules</code>, with the sign of the lexicographically leading term.
     *
     * @return <code>null</code> if there are no rules or a coefficient isn't rational
     */
    private static IRational signedContent(IAST rules, IExpr p) {
      if (rules.isNIL() || !rules.forAll(rule -> rule.second().isRational())) {
        return null;
      }
      IASTAppendable values = F.ListAlloc(rules.argSize());
      rules.forEach(rule -> values.append(rule.second()));
      IRational content = rationalContent(values);
      return rules.arg1().second().isNegative() ? content.negate() : content;
    }

    /**
     * The denominator <code>c*p1^n1*p2^n2*...</code> with each sum <code>pi</code> written as its
     * rational content times a sum whose leading term has a positive coefficient; the signs taken
     * out of the factors with odd exponents go into the numerator:
     * <code>(x+2)/(x*(1-x))</code> is <code>(-2-x)/((-1+x)*x)</code>.
     *
     * @return {@link F#NIL} if no factor changes
     */
    private static @AllowNIL IExpr productForm(IAST denominator, IExpr numerator, IAST variables,
        EvalEngine engine) {
      IRational numericFactor = F.C1;
      boolean negative = false;
      boolean changed = false;
      IASTAppendable factors = F.TimesAlloc(denominator.argSize());
      for (IExpr factor : denominator) {
        if (factor.isRational()) {
          numericFactor = numericFactor.multiply((IRational) factor);
          continue;
        }
        IExpr base = factor;
        int n = 1;
        if (factor.isPower() && factor.exponent().isInteger() && factor.exponent().isPositive()) {
          base = factor.base();
          n = factor.exponent().toIntDefault();
        }
        IRational content = base.isPlus() && n > 0
            ? signedContent(coefficientRules(base, variables, engine), base)
            : null;
        if (content == null || content.isOne()) {
          factors.append(factor);
          continue;
        }
        IExpr primitive = engine.evaluate(F.Expand(F.Times(content.inverse(), base)));
        IRational power = content.powerRational(n);
        if (power.isNegative()) {
          power = power.negate();
          negative = !negative;
        }
        numericFactor = numericFactor.multiply(power);
        factors.append(F.Power(primitive, F.ZZ(n)));
        changed = true;
      }
      if (!changed) {
        return F.NIL;
      }
      IExpr signedNumerator = negative ? engine.evaluate(F.Times(F.CN1, numerator)) : numerator;
      return engine.evaluate(F.Times(signedNumerator,
          F.Power(F.Times(numericFactor, factors.oneIdentity1()), F.CN1)));
    }

    /**
     * The content of the polynomial <code>p</code> with the sign of its leading term: a
     * rational number, or a rational number times <code>I</code> if all coefficients are such
     * multiples of <code>I</code>.
     *
     * @return {@link F#NIL} if the content is <code>1</code> or <code>-1</code>, or
     *         <code>p</code> has other coefficients
     */
    private static @AllowNIL IExpr numeratorContent(IExpr p, IAST variables, EvalEngine engine) {
      IAST rules = coefficientRules(p, variables, engine);
      if (rules.isNIL()) {
        return F.NIL;
      }
      boolean imaginary = rules.forAll(rule -> rule.second().isComplex()
          && ((IComplex) rule.second()).getRealPart().isZero());
      if (!imaginary && !rules.forAll(rule -> rule.second().isRational())) {
        return F.NIL;
      }
      IASTAppendable values = F.ListAlloc(rules.argSize());
      rules.forEach(
          rule -> values.append(imaginary ? ((IComplex) rule.second()).getImaginaryPart()
              : rule.second()));
      IRational content = rationalContent(values);
      if (((IRational) values.arg1()).isNegative()) {
        content = content.negate();
      }
      if (imaginary) {
        return F.CC(F.C0, content);
      }
      return content.isOne() || content.isMinusOne() ? F.NIL : content;
    }

    /**
     * The rules <code>{exponents} -&gt; coefficient</code> of the polynomial <code>p</code> in
     * the <code>variables</code>, the leading term first.
     *
     * @return {@link F#NIL} if <code>p</code> is no polynomial in the <code>variables</code>
     */
    private static IAST coefficientRules(IExpr p, IAST variables, EvalEngine engine) {
      if (!p.isPolynomial(variables)) {
        return F.NIL;
      }
      IExpr rules = engine.evaluate(F.CoefficientRules(p, variables));
      if (!rules.isList() || rules.argSize() < 2 || !((IAST) rules).forAll(
          rule -> rule.isRuleAST() && rule.first().isList()
              && rule.first().argSize() == variables.argSize())) {
        return F.NIL;
      }
      return (IAST) rules;
    }

    /**
     * The monomial which divides every term of the polynomial given by its coefficient
     * <code>rules</code>.
     *
     * @return {@link F#NIL} if an exponent is no non-negative integer
     */
    private static @AllowNIL IExpr commonMonomial(IAST rules, IAST variables) {
      int[] lowest = new int[variables.argSize()];
      java.util.Arrays.fill(lowest, Integer.MAX_VALUE);
      for (IExpr rule : rules) {
        for (int i = 0; i < lowest.length; i++) {
          int exponent = rule.first().getAt(i + 1).toIntDefault();
          if (exponent < 0) {
            return F.NIL;
          }
          lowest[i] = Math.min(lowest[i], exponent);
        }
      }
      IASTAppendable monomial = F.TimesAlloc(lowest.length);
      for (int i = 0; i < lowest.length; i++) {
        if (lowest[i] > 0) {
          monomial.append(F.Power(variables.get(i + 1), F.ZZ(lowest[i])));
        }
      }
      return monomial.oneIdentity1();
    }

    /** The positive rational number by which the nonzero rational numbers become coprime integers. */
    private static IRational rationalContent(IAST numbers) {
      IInteger gcd = F.C0;
      IInteger lcm = F.C1;
      for (IExpr c : numbers) {
        IRational r = (IRational) c;
        if (!r.isZero()) {
          gcd = gcd.gcd(r.numerator());
          lcm = lcm.lcm(r.denominator());
        }
      }
      return gcd.isZero() ? F.C1 : F.QQ(gcd, lcm);
    }

    /**
     * @param arg1
     * @param engine
     * @return {@link F#NIL} if no evaluations was possible
     */
    private @AllowNIL IExpr cancelNIL(IExpr arg1, EvalEngine engine) {
      try {
        if ((arg1.isTimes() || arg1.isPower()) && !engine.isTraceLevel(StepLevel.ALGEBRA)) {
          // a fraction of two polynomials with rational coefficients is divided by their GCD,
          // without a factorization; the steps of a trace show the factors
          Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(arg1, false);
          if (parts.isPresent() && parts.get()[0].isPlus() && parts.get()[1].isPlus()) {
            IExpr[] quotients = AlgebraUtil.cancelByGCD(parts.get()[0], parts.get()[1]);
            if (quotients != null) {
              return quotients.length == 2 ? expandedFraction(quotients[0], quotients[1], engine)
                  : F.NIL;
            }
          }
        }
        if (arg1.isTimes() || arg1.isPower()) {
          IExpr result = AlgebraUtil.cancelFractionalParts(arg1);
          if (result.isPresent()) {
            Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(arg1, false);
            if (parts.isPresent() && parts.get()[0].isPlus() && parts.get()[1].isPlus()
                && result.isFree(x -> x instanceof IComplex
                    || (x.isPower() && x.base().isNumber() && !x.exponent().isInteger()), false)) {
              return expandedFraction(engine.evaluate(F.Numerator(result)),
                  engine.evaluate(F.Denominator(result)), engine);
            }
            return result;
          }
        }
        if (arg1.isPlus()) {
          // 'Cancel' threads over a genuine sum of terms; each summand is cancelled on its own
          // (e.g. Cancel(x/x^2 + y/y^2) -> 1/x + 1/y). We must NOT first expand a single fraction
          // into a sum: F.evalExpandAll((3-5*x)/(2-2*x)) is 3/(2-2*x)-(5*x)/(2-2*x), which would
          // then wrongly thread into a partial-fraction-like split instead of one reduced fraction.
          return arg1.mapThread(F.Cancel(F.Slot1), 1);
        } else if (arg1.isTimes() || arg1.isPower()) {
          IExpr result = cancelPowerTimes(arg1, engine);
          if (result.isPresent()) {
            return result;
          }
        }

      } catch (JASConversionException jce) {
        // LOGGER.debug("Cancel failed", jce);
      }
      return F.NIL;
    }

    /**
     * A product or fraction with a sum of fractions as a factor of the numerator, like
     * <code>q*(1-1/q)/(q-1)</code> or <code>x*(1+1/x)</code>, whose common factors only show over
     * one denominator. Factors without a common divisor stay as they are:
     * <code>(a+b)^6*(1+1/x)*x</code> is <code>(a+b)^6*(1+x)</code>.
     *
     * @return {@link F#NIL} if there is no such factor
     */
    private static @AllowNIL IExpr cancelNestedFractions(IExpr arg1, EvalEngine engine) {
      if (!arg1.isTimes()) {
        return F.NIL;
      }
      final Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(arg1, false);
      final IExpr numerator = parts.isPresent() ? parts.get()[0] : arg1;
      final IExpr denominator = parts.isPresent() ? parts.get()[1] : F.C1;
      if (!AlgebraUtil.isPolynomial(denominator)) {
        return F.NIL;
      }
      final IAST factors = numerator.isTimes() ? (IAST) numerator : F.unaryAST1(S.Times, numerator);
      final List<FactorPower> numerators = new ArrayList<>();
      final List<FactorPower> denominators = new ArrayList<>();
      boolean nested = false;
      for (IExpr factor : factors) {
        final int exponent = factor.isPowerInteger() ? factor.exponent().toIntDefault() : 1;
        final IExpr base = factor.isPowerInteger() ? factor.base() : factor;
        if (exponent > 0 && base.isPlus() && ((IAST) base).exists(Cancel::isFractionTerm)) {
          nested = true;
          final IExpr together = engine.evaluate(F.Together(base));
          FactorPower.addAll(numerators, engine.evaluate(F.Numerator(together)), exponent);
          FactorPower.addAll(denominators, engine.evaluate(F.Denominator(together)), exponent);
        } else {
          FactorPower.addAll(numerators, factor, 1);
        }
      }
      if (!nested) {
        // 2*(1/2+x/3) over the denominator of its coefficients
        return arg1.isAST2() && arg1.first().isRational() && arg1.second().isPlus()
            && ((IAST) arg1.second()).exists(x -> x.isFraction()
                || x.isTimes() && x.first().isFraction()) ? engine.evaluate(F.Together(arg1))
                    : F.NIL;
      }
      FactorPower.addAll(denominators, denominator, 1);
      // the quotients which are left of a pair of factors are looked at again
      for (int i = 0; i < numerators.size(); i++) {
        for (int j = 0; j < denominators.size(); j++) {
          cancelPair(numerators, i, denominators, j, engine);
        }
      }
      final IASTAppendable result = F.TimesAlloc(numerators.size() + denominators.size());
      numerators.forEach(f -> result.append(F.Power(f.base, F.ZZ(f.exponent))));
      denominators.forEach(f -> result.append(F.Power(f.base, F.ZZ(-f.exponent))));
      return engine.evaluate(result);
    }

    /** A factor <code>base^exponent</code> of a product. */
    private static final class FactorPower {
      private IExpr base;
      private int exponent;

      private FactorPower(IExpr base, int exponent) {
        this.base = base;
        this.exponent = exponent;
      }

      /** Add the factors of <code>expr^exponent</code> to <code>list</code>. */
      private static void addAll(List<FactorPower> list, IExpr expr, int exponent) {
        if (expr.isTimes()) {
          ((IAST) expr).forEach(x -> addAll(list, x, exponent));
          return;
        }
        final int n = expr.isPowerInteger() ? expr.exponent().toIntDefault() : 0;
        if (n > 0 && (long) n * exponent <= Integer.MAX_VALUE) {
          list.add(new FactorPower(expr.base(), n * exponent));
        } else if (!expr.isOne()) {
          list.add(new FactorPower(expr, exponent));
        }
      }
    }

    /**
     * Divide the factor <code>i</code> of the numerator and the factor <code>j</code> of the
     * denominator by their common divisor, if they have one other than numbers. What is left of
     * them is added to the lists.
     */
    private static void cancelPair(List<FactorPower> numerators, int i,
        List<FactorPower> denominators, int j, EvalEngine engine) {
      final FactorPower p = numerators.get(i);
      final FactorPower q = denominators.get(j);
      if (p.exponent == 0 || q.exponent == 0 || p.base.isNumber() || q.base.isNumber()) {
        return;
      }
      final IAST variables = new VariablesSet(q.base).getVarList();
      if (!variables.exists(x -> !p.base.isFree(x, false))) {
        return;
      }
      final IExpr quotient = engine.evaluate(F.Cancel(F.Divide(p.base, q.base)));
      final IExpr top = engine.evaluate(F.Numerator(quotient));
      final IExpr bottom = engine.evaluate(F.Denominator(quotient));
      if (engine.evaluate(F.Cancel(F.Divide(q.base, bottom))).isNumericFunction(true)) {
        return;
      }
      final int common = Math.min(p.exponent, q.exponent);
      p.exponent -= common;
      q.exponent -= common;
      FactorPower.addAll(numerators, top, common);
      FactorPower.addAll(denominators, bottom, common);
    }

    /**
     * Whether <code>term</code> is a reciprocal, also of a root, or a product with a reciprocal.
     */
    private static boolean isFractionTerm(IExpr term) {
      return isReciprocal(term) || term.isTimes() && ((IAST) term).exists(Cancel::isReciprocal);
    }

    private static boolean isReciprocal(IExpr x) {
      return x.isPowerReciprocal()
          || x.isPower() && x.exponent().isFraction() && x.exponent().isNegative();
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isTimes() || arg1.isPower() || arg1.isPlus()) {
        IExpr withStrings = AlgebraUtil.evaluateWithStringGenerators(ast, engine);
        if (withStrings.isPresent()) {
          return withStrings;
        }
      }
      if (ast.isAST2()) {
        IExpr byOption = trigOrExtension(S.Cancel, arg1, ast.arg2(), engine);
        if (byOption != null) {
          return byOption;
        }
        IExpr modulus = modulusOption(ast, engine);
        if (modulus.isNIL()) {
          return F.NIL;
        }
        if (!modulus.isZero()) {
          if (arg1.isRational()) {
            return residue((IRational) arg1, modulus, S.Cancel, engine);
          }
          // the quotients by the GCD over GF(p), multiplied out: (x^5-x)/(x^2-x) is 1+x+x^2+x^3
          IExpr together = togetherModulus(S.Cancel, arg1, modulus, engine);
          if (together.isPresent()) {
            IExpr numerator = engine
                .evaluate(F.PolynomialMod(F.Expand(F.Numerator(together)), modulus));
            IExpr denominator = engine
                .evaluate(F.PolynomialMod(F.Expand(F.Denominator(together)), modulus));
            return engine.evaluate(
                F.Divide(numerator, modulusBasis(arg1, denominator, modulus, engine)));
          }
          return together;
        }
      }
      if (arg1.isAtom()) {
        return arg1;
      }
      if (arg1.isRuleAST()) {
        return ((IAST) arg1).mapThread(ast, 1);
      }
      IExpr temp = CompareUtil.threadPlusLogicEquationOperators(arg1, ast, 1);
      if (temp.isPresent()) {
        return temp;
      }
      temp = cancelFractionPowers(engine, arg1);
      if (temp.isPresent()) {
        temp = engine.evaluate(temp);
        return contentForm(temp, engine).orElse(temp);
      }
      IExpr result = cancelNIL(arg1, engine);
      if (result.isNIL()) {
        result = cancelNestedFractions(arg1, engine).orElse(arg1);
      }
      result = engine.evaluate(result);
      if (!arg1.isPlus() && !result.equals(arg1) && !arg1
          .isFree(x -> x.isPlus() && ((IAST) x).exists(Cancel::isFractionTerm), false)) {
        // without the inner denominators the numerator and denominator can have a common factor
        result = engine.evaluate(cancelNIL(result, engine).orElse(result));
      }
      return contentForm(result, engine).orElse(result);
      // if (temp.isPresent()) {
      // return temp;
      // }
      // return arg1;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, rationalFunctionOptions());
    }
  }

  /** The options of <code>Cancel</code> and <code>Together</code>. */
  private static IAST rationalFunctionOptions() {
    return F.list(F.Rule(S.Extension, S.None), F.Rule(S.Modulus, F.C0), F.Rule(S.Trig, S.False));
  }

  /**
   *
   *
   * <pre>
   * <code>Collect(expr, variable)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * collect subexpressions in <code>expr</code> which belong to the same <code>variable</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Collect(expr, variable, head)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * collect subexpressions in <code>expr</code> which belong to the same <code>variable</code> and
   * apply <code>head</code> on these subexpressions.
   *
   * </blockquote>
   *
   * <p>
   * Collect additive terms of an expression.
   *
   * <p>
   * This function collects additive terms of an expression with respect to a list of expression up
   * to powers with rational exponents. By the term symbol here are meant arbitrary expressions,
   * which can contain powers, products, sums etc. In other words symbol is a pattern which will be
   * searched for in the expression's terms.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Collect(a*x^2 + b*x^2 + a*x - b*x + c, x)
   * c+(a-b)*x+(a+b)*x^2
   *
   * &gt;&gt; Collect(a*Exp(2*x) + b*Exp(2*x), Exp(2*x))
   * (a+b)*E^(2*x)
   *
   * &gt;&gt; Collect(x^2 + y*x^2 + x*y + y + a*y, {x, y})
   * (1+a)*y+x*y+x^2*(1+y)
   * </code>
   * </pre>
   */
  private static class Collect extends AbstractFunctionEvaluator {

    private static IExpr getRest(IPatternMatcher matcher, IPatternSequence blankNullRest,
        IExpr defaultValue) {
      IExpr rest = matcher.getPatternMap().getValue(blankNullRest);
      if (rest != null) {
        if (rest.isSequence()) {
          // the factors besides the pattern: 3*x*y*z for x*y gives Sequence(3,z), the product 3*z
          return ((IAST) rest).apply(S.Times).oneIdentity1();
        }
        return rest;
      }
      return defaultValue;
    }

    public void addOneIdentityPowerFactor(IExpr key, IAST subAST,
        DefaultDict<IASTAppendable> defaultdict) {
      IASTAppendable resultList = defaultdict.getValue(key);
      resultList.appendOneIdentity(subAST);
    }

    public void addPowerFactor(IExpr key, IExpr value, DefaultDict<IASTAppendable> defaultdict) {
      IASTAppendable resultList = defaultdict.getValue(key);
      resultList.append(value);
    }

    /**
     * Collect terms in <code>expr</code> containing the same power expressions of <code>x</code>.
     *
     * @param expr
     * @param x the current variable from the list of variables which should be collected
     * @param listOfVariables list of variables which should be collected or <code>null</code> if no
     *        list is available
     * @param listPosition position of the next variable in the list after <code>x</code> which
     *        should be collected recursively
     * @param head the head which should be applied to each coefficient or <code>null</code> if no
     *        head should be applied
     * @param engine the evaluation engine
     * @return
     */
    private @AllowNIL IExpr collectSingleVariableRecursive(IExpr expr, IExpr x, final IAST listOfVariables,
        final int listPosition, IExpr head, EvalEngine engine) {
      if (expr.isAST()) {
        DefaultDict<IASTAppendable> defaultdict =
            new DefaultDict<IASTAppendable>(() -> F.PlusAlloc(8));
        IAST poly = (IAST) expr;
        IASTAppendable rest = F.PlusAlloc(poly.size());

        if (x.isTimes()) {
          // append a BlankNullSequence[] to match the parts of an Orderless expression into a
          // "rest" variable
          IPatternSequence blankNullRest =
              F.$ps(F.Dummy("§rest§" + EvalEngine.incModuleCounter()), true);
          IASTAppendable newLHS = ((IAST) x).appendClone(blankNullRest);
          // newLHS.append(blankNullRest);

          final IPatternMatcher matcher = engine.evalPatternMatcher(newLHS);

          collectTimesToMap(x, poly, matcher, F.NIL, defaultdict, rest, blankNullRest, engine);

        } else {
          final IPatternMatcher matcher = engine.evalPatternMatcher(x);

          collectToMap(x, poly, matcher, powerTarget(x), defaultdict, rest, engine);
        }

        if (listOfVariables != null && listPosition < listOfVariables.size()) {
          // collect next pattern in sub-expressions
          IASTAppendable result = F.PlusAlloc(defaultdict.size() + 1);
          if (rest.size() > 1) {
            result.append(collectSingleVariableRecursive(rest.oneIdentity0(),
                listOfVariables.get(listPosition), listOfVariables, listPosition + 1, head,
                engine));
          }
          result.append(defaultdict.getMap(), (key, value) -> {
            IExpr temp = collectSingleVariableRecursive(((IASTAppendable) value).oneIdentity0(),
                listOfVariables.get(listPosition), listOfVariables, listPosition + 1, head, engine);
            return F.Times(key, temp);
          });
          return result;
        }
        if (head != null) {
          IAST simplifyTemplate = F.unaryAST1(head, null);
          rest.forEach((arg, i) -> {
            IExpr temp = simplifyTemplate.setAtCopy(1, arg);
            rest.set(i, engine.evaluate(temp));
          });
          rest.append(defaultdict.getMap(), (key, value) -> {
            IExpr temp = simplifyTemplate.setAtCopy(1, value);
            IExpr coefficient = engine.evaluate(temp);
            if (coefficient.isPlus()) {
              return F.Times(key).appendOneIdentity((IAST) coefficient);
            } else {
              return key.times(coefficient);
            }
          });
        } else {
          rest.append(defaultdict.getMap(), (key, value) -> {
            IASTAppendable times = F.TimesAlloc(2);
            times.append(key);
            times.appendOneIdentity((IASTAppendable) value);
            return times;
          });
        }
        return rest.oneIdentity0();
      }
      return expr;
    }

    public void collectTimesToMap(final IExpr key, IExpr expr, IPatternMatcher matcher,
        IExpr target, DefaultDict<IASTAppendable> defaultdict, IASTAppendable rest,
        IPatternSequence blankNullRest, EvalEngine engine) {
      if (isFreeOfTarget(expr, matcher, target, engine)) {
        rest.append(expr);
        return;
      } else if (matcher.test(expr)) {
        addPowerFactor(expr, getRest(matcher, blankNullRest, F.C1), defaultdict);
        return;
      } else if (blankNullRest == null && isPowerMatched(expr, matcher, target, engine)) {
        addPowerFactor(expr, F.C1, defaultdict);
        return;
      } else if (expr.isPlus()) {
        IAST plusAST = (IAST) expr;
        IASTAppendable clone = plusAST.copyAppendable();
        int i = 1;
        while (i < clone.size()) {
          if (collectTimesToMapPlus(key, clone.get(i), matcher, target, defaultdict,
              blankNullRest, engine)) {
            clone.remove(i);
          } else {
            i++;
          }
        }
        if (clone.size() > 1) {
          rest.appendOneIdentity(clone);
        }
        return;
      } else if (blankNullRest == null && expr.isTimes()) {
        if (collectTimesFactor((IAST) expr, matcher, target, defaultdict, engine)) {
          return;
        }
        rest.append(expr);
        return;
      }
      rest.append(expr);
    }

    /**
     * Add the first factor of <code>timesAST</code> which matches <code>matcher</code> (or is a
     * power of a matching base) as key and the remaining factors as value to
     * <code>defaultdict</code>.
     *
     * @return <code>true</code> if a matching factor was found
     */
    private boolean collectTimesFactor(IAST timesAST, IPatternMatcher matcher, IExpr target,
        DefaultDict<IASTAppendable> defaultdict, EvalEngine engine) {
      return timesAST.exists((x, i) -> {
        if (matcher.test(x) || isPowerMatched(x, matcher, target, engine)) {
          IASTAppendable clone = timesAST.copyAppendable();
          clone.remove(i);
          addOneIdentityPowerFactor(x, clone, defaultdict);
          return true;
        }
        return false;
      }, 1);
    }

    public boolean collectTimesToMapPlus(final IExpr key, IExpr expr, IPatternMatcher matcher,
        IExpr target, DefaultDict<IASTAppendable> defaultdict, IPatternSequence blankNullRest,
        EvalEngine engine) {
      if (isFreeOfTarget(expr, matcher, target, engine)) {
        return false;
      } else if (matcher.test(expr)) {
        addPowerFactor(key, getRest(matcher, blankNullRest, F.C0), defaultdict);
        return true;
      }
      return false;
    }

    public void collectToMap(final IExpr key, IExpr expr, IPatternMatcher matcher, IExpr target,
        DefaultDict<IASTAppendable> defaultdict, IASTAppendable rest, EvalEngine engine) {
      if (isFreeOfTarget(expr, matcher, target, engine)) {
        rest.append(expr);
        return;
      } else if (matcher.test(expr)) {
        addPowerFactor(expr, F.C1, defaultdict);
        return;
      } else if (isPowerMatched(expr, matcher, target, engine)) {
        addPowerFactor(expr, F.C1, defaultdict);
        return;
      } else if (expr.isPlus()) {
        IAST plusAST = (IAST) expr;
        IASTAppendable clone = plusAST.copyAppendable();
        int i = 1;
        while (i < clone.size()) {
          if (collectToMapPlus(key, clone.get(i), matcher, target, defaultdict, engine)) {
            clone.remove(i);
          } else {
            i++;
          }
        }
        if (clone.size() > 1) {
          rest.appendOneIdentity(clone);
        }
        return;
      } else if (expr.isTimes()) {
        if (collectTimesFactor((IAST) expr, matcher, target, defaultdict, engine)) {
          return;
        }
        rest.append(expr);
        return;
      }
      rest.append(expr);
    }

    public boolean collectToMapPlus(final IExpr key, IExpr expr, IPatternMatcher matcher,
        IExpr target, DefaultDict<IASTAppendable> defaultdict, EvalEngine engine) {
      if (isFreeOfTarget(expr, matcher, target, engine)) {
        return false;
      } else if (matcher.test(expr)) {
        addPowerFactor(expr, F.C1, defaultdict);
        return true;
      } else if (isPowerMatched(expr, matcher, target, engine)) {
        addPowerFactor(expr, F.C1, defaultdict);
        return true;
      } else if (expr.isTimes()) {
        IAST timesAST = (IAST) expr;
        return timesAST.exists((x, i) -> {
          if (matcher.test(x) || isPowerMatched(x, matcher, target, engine)) {
            IAST clone = timesAST.splice(i);
            addOneIdentityPowerFactor(x, clone, defaultdict);
            return true;
          }
          return false;
        }, 1);
      }

      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IExpr arg1 = ast.arg1();
        IAST temp = CompareUtil.threadListLogicEquationOperators(arg1, ast, 1);
        if (temp.isPresent()) {
          return temp;
        }
        IExpr arg3Head = null;
        arg1 = F.expandAll(arg1, true, true);
        final IExpr arg2 = engine.evalPattern(ast.arg2());
        if (!arg2.isList()) {
          if (ast.isAST3()) {
            arg3Head = ast.arg3();
          }
          return collectSingleVariableRecursive(arg1, arg2, null, 1, arg3Head, engine);
        }
        IAST list = (IAST) arg2;
        if (list.size() > 1) {
          if (ast.isAST3()) {
            arg3Head = ast.arg3();
          }
          return collectSingleVariableRecursive(arg1, list.arg1(), (IAST) arg2, 2, arg3Head,
              engine);
        }
        return arg1;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // LOGGER.debug("Collect.evaluate() failed", e);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    /**
     * Test if <code>poly</code> is a numeric power of an expression matching <code>matcher</code>
     * or an integer power of the power expression <code>target</code>.
     *
     * @param poly the factor which should be tested
     * @param matcher the matcher for the collected expression
     * @param target the collected expression if it's a power without patterns; {@link F#NIL}
     *        otherwise
     * @param engine the evaluation engine
     */
    public boolean isPowerMatched(IExpr poly, IPatternMatcher matcher, IExpr target,
        EvalEngine engine) {
      if (poly.isPower()) {
        if (poly.exponent().isNumber() && matcher.test(poly.base())) {
          return true;
        }
        return isIntegerPowerOfTarget(poly, target, engine);
      }
      return false;
    }

    /**
     * Test if <code>poly</code> equals <code>target^k</code> for an integer <code>k</code>; for
     * example <code>x^4</code> for the target <code>x^2</code> or <code>E^(-z)</code> for the target
     * <code>E^z</code>.
     */
    private static boolean isIntegerPowerOfTarget(IExpr poly, IExpr target, EvalEngine engine) {
      if (target.isPresent() && poly.isPower() && poly.base().equals(target.base())) {
        IExpr ratio = engine.evaluate(F.Divide(poly.exponent(), target.exponent()));
        return ratio.isInteger() && !ratio.isZero();
      }
      return false;
    }

    private static boolean isFreeOfTarget(IExpr expr, IPatternMatcher matcher, IExpr target,
        EvalEngine engine) {
      if (target.isPresent()) {
        return expr.isFree(x -> matcher.test(x) || isIntegerPowerOfTarget(x, target, engine),
            false);
      }
      return expr.isFree(matcher, false);
    }

    /**
     * Return <code>x</code> if it's a power expression without patterns, whose integer powers
     * should also be collected; {@link F#NIL} otherwise.
     */
    private static @AllowNIL IExpr powerTarget(IExpr x) {
      if (x.isPower() && x.isFreeOfPatterns()) {
        return x;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <h2>Denominator</h2>
   *
   * <pre>
   * <code>Denominator(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the denominator in <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Denominator(a / b)
   * b
   * &gt;&gt; Denominator(2 / 3)
   * 3
   * &gt;&gt; Denominator(a + b)
   * 1
   * </code>
   * </pre>
   */
  private static class Denominator extends AbstractFunctionEvaluator {

    /** The least common denominator of the real and the imaginary part. */
    static IInteger gaussianDenominator(IComplex z) {
      return z.re().denominator().lcm(z.im().denominator());
    }

    public static IExpr fractionalPartsRational(final IExpr expr, boolean trig) {
      if (expr.isRational()) {
        return ((IRational) expr).denominator();
      }
      if (expr instanceof IComplex) {
        // a Gaussian rational (a + b*I)/d
        return gaussianDenominator((IComplex) expr);
      }
      Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(expr, trig);
      if (parts.isPresent()) {
        return parts.get()[1];
      }
      return F.C1;
    }

    @Override
    // CPD-OFF Numerator and Denominator read the Trig option alike
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      boolean trig = false;
      if (ast.isAST2()) {
        final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine);
        if (options.isInvalidPosition(1)) {
          return options.printNonopt(ast, 1, engine);
        }
        trig = options.isTrue(S.Trig);
      }
      // CPD-ON

      return fractionalPartsRational(ast.arg1(), trig);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, //
          F.list(F.Rule(S.Trig, S.False)));
    }


  }

  /**
   *
   *
   * <pre>
   * Distribute(f(x1, x2, x3,...))
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * distributes <code>f</code> over <code>Plus</code> appearing in any of the <code>xi</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Distributive_property">Wikipedia - Distributive
   * property</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Distribute((a+b)*(x+y+z))
   * a*x+a*y+a*z+b*x+b*y+B*z
   * </pre>
   */
  public static final class Distribute extends AbstractFunctionEvaluator {



    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr head = ast.getArg(2, S.Plus);
      if (ast.argSize() >= 3) {
        // only an expression with the head f is distributed
        if (!arg1.head().equals(ast.arg3())) {
          return arg1;
        }
      }

      if (arg1.isAST() && ast.argSize() > 0) {
        IExpr result = AlgebraUtil.distribute(ast, head);
        if (result == arg1 && !arg1.head().equals(head)) {
          // no argument has the head: the expression is the only term, Distribute(a->b, List) is
          // {a->b}
          return F.unaryAST1(ast.size() >= 5 ? ast.arg4() : head, arg1);
        }
        return result;
      }
      return arg1;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_5;
    }
  }

  /**
   * Common argument count, <code>Trig</code> and <code>Modulus</code> options and status of
   * <code>Expand</code> and <code>ExpandAll</code>.
   */
  abstract static class AbstractExpandEvaluator extends AbstractFunctionOptionEvaluator {

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Trig, S.Modulus};
      IExpr[] optionValues = new IExpr[] {S.False, F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   *
   *
   * <pre>
   * Expand(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * expands out positive rational powers and products of sums in <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Expand((x + y) ^ 3)
   * x^3+3*x^2*y+3*x*y^2+y^3
   *
   * &gt;&gt; Expand((a + b) (a + c + d))
   * a^2+a*b+a*c+b*c+a*d+b*d
   *
   * &gt;&gt; Expand((a + b) (a + c + d) (e + f) + e a a)
   * 2*a^2*e+a*b*e+a*c*e+b*c*e+a*d*e+b*d*e+a^2*f+a*b*f+a*c*f+b*c*f+a*d*f+b*d*f
   *
   * &gt;&gt; Expand((a + b) ^ 2 * (c + d))
   * a^2*c+2*a*b*c+b^2*c+a^2*d+2*a*b*d+b^2*d
   *
   * &gt;&gt; Expand((x + y) ^ 2 + x y)
   * x^2+3*x*y+y^2
   *
   * &gt;&gt; Expand(((a + b) (c + d)) ^ 2 + b (1 + a))
   * a^2*c^2+2*a*b*c^2+b^2*c^2+2*a^2*c*d+4*a*b*c*d+2*b^2*c*d+a^2*d^2+2*a*b*d^2+b^2*d^2+b(1+a)
   * </pre>
   *
   * <p>
   * <code>Expand</code> expands out rational powers by expanding the <code>Floor()</code> part of
   * the rational powers number:
   *
   * <pre>
   * &gt;&gt; Expand((x + 3)^(5/2)+(x + 1)^(3/2))
   * Sqrt(1+x)+x*Sqrt(1+x)+9*Sqrt(3+x)+6*x*Sqrt(3+x)+x^2*Sqrt(3+x)
   * </pre>
   *
   * <p>
   * <code>Expand</code> expands items in lists and rules:<br>
   *
   * <pre>
   * &gt;&gt; Expand({4 (x + y), 2 (x + y) -&gt; 4 (x + y)})
   * {4*x+4*y,2*x+2*y-&gt;4*x+4*y}
   * </pre>
   *
   * <p>
   * <code>Expand</code> does not change any other expression.<br>
   *
   * <pre>
   * &gt;&gt; Expand(Sin(x*(1 + y)))
   * Sin(x*(1+y))
   *
   * &gt;&gt; a*(b*(c+d)+e) // Expand
   * a*b*c+a*b*d+a*e
   *
   * &gt;&gt; (y^2)^(1/2)/(2x+2y)//Expand
   * Sqrt(y^2)/(2*x+2*y)
   *
   * &gt;&gt; 2(3+2x)^2/(5+x^2+3x)^3 // Expand
   * 18/(5+3*x+x^2)^3+(24*x)/(5+3*x+x^2)^3+(8*x^2)/(5+3*x+x^2)^3
   * </pre>
   */
  public static class Expand extends AbstractExpandEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();
      // the right hand side of a delayed rule is held
      IAST tempAST = arg1.isRule() //
          ? CompareUtil.threadListLogicEquationRuleOperators(arg1, ast, 1)
          : CompareUtil.threadListLogicEquationOperators(arg1, ast, 1);
      if (tempAST.isPresent()) {
        return tempAST;
      }
      if (arg1.isSparseArray()) {
        return ((ISparseArray) arg1).map(x -> engine.evaluate(originalAST.setAtCopy(1, x)));
      }
      if (arg1.isAST()) {
        IAST ast1 = (IAST) arg1;
        Predicate<IExpr> matcher = null;
        if (argSize > 1) {
          matcher = Predicates.toFreeQ(ast.arg2());
        }
        IExpr result = AlgebraUtil.expand(ast1, matcher, false, true, true).orElse(ast1);
        if (result.isPlus()) {
          result = mergeLikeRadicals((IAST) result, engine);
        }
        // Apply TrigExpand if Trig->True
        if (options[0].isTrue()) {
          result = TrigExpand.trigExpand(result, engine);
        }
        // Apply modular reduction if Modulus->p (p != 0)
        IExpr modulus = options[1];
        if (modulus.isInteger() && !modulus.isZero()) {
          result = expandModReduce(result, (IInteger) modulus, engine);
        }
        return result;
      }
      return ast.arg1();
    }
  }

  /**
   * Merge the terms of a sum which differ only in a rational number and an integer power of the
   * same radical of an integer: <code>Sqrt(3) + 2/Sqrt(3)</code> is <code>5/Sqrt(3)</code> and
   * <code>a*3^(1/3) + a/3^(2/3)</code> is <code>4*a/3^(2/3)</code>. The merged term keeps the
   * lowest power of the radical.
   *
   * @return <code>sum</code> if there are no such terms
   */
  private static @AllowNIL IExpr mergeLikeRadicals(IAST sum, EvalEngine engine) {
    // the key of a term: the base, the exponent modulo 1 and the factors which are no numbers
    java.util.Map<IAST, java.util.List<Integer>> groups = new java.util.LinkedHashMap<>();
    IExpr[] coefficients = new IExpr[sum.size()];
    IRational[] exponents = new IRational[sum.size()];
    for (int i = 1; i < sum.size(); i++) {
      IExpr term = sum.get(i);
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      IExpr coefficient = F.C1;
      IExpr radical = F.NIL;
      IASTAppendable rest = F.TimesAlloc(factors.argSize());
      for (IExpr factor : factors) {
        if (factor.isRational() || (factor.isComplex() && factor.re().isRational())) {
          coefficient = factor;
        } else if (radical.isNIL() && factor.isPower() && factor.base().isInteger()
            && factor.base().greaterThan(F.C1).isTrue() && factor.exponent().isFraction()) {
          radical = factor;
        } else {
          rest.append(factor);
        }
      }
      if (radical.isNIL()) {
        continue;
      }
      IRational exponent = (IRational) radical.exponent();
      IRational fractionalPart = exponent.subtract(exponent.floorFraction());
      IAST key = F.list(radical.base(), fractionalPart, rest);
      coefficients[i] = coefficient;
      exponents[i] = exponent;
      groups.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(i);
    }
    boolean merged = false;
    IASTAppendable result = F.PlusAlloc(sum.argSize());
    java.util.Set<Integer> done = new java.util.HashSet<>();
    for (int i = 1; i < sum.size(); i++) {
      if (done.contains(i)) {
        continue;
      }
      if (exponents[i] == null) {
        result.append(sum.get(i));
        continue;
      }
      IAST key = null;
      for (java.util.Map.Entry<IAST, java.util.List<Integer>> entry : groups.entrySet()) {
        if (entry.getValue().contains(i)) {
          key = entry.getKey();
          break;
        }
      }
      java.util.List<Integer> group = groups.get(key);
      if (group.size() < 2) {
        result.append(sum.get(i));
        continue;
      }
      IRational lowest = exponents[group.get(0)];
      for (int j : group) {
        if (exponents[j].isLT(lowest)) {
          lowest = exponents[j];
        }
      }
      IASTAppendable merge = F.PlusAlloc(group.size());
      for (int j : group) {
        // c*p^r == c*p^(r-lowest)*p^lowest with an integer r-lowest
        merge.append(F.Times(coefficients[j], F.Power(key.arg1(), exponents[j].subtract(lowest))));
        done.add(j);
      }
      result.append(F.Times(engine.evaluate(merge), F.Power(key.arg1(), lowest), key.arg3()));
      merged = true;
    }
    return merged ? engine.evaluate(result) : sum;
  }

  /**
   *
   *
   * <h2>ExpandAll</h2>
   *
   * <pre>
   * <code>ExpandAll(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * expands out all positive integer powers and products of sums in <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; ExpandAll((a + b) ^ 2 / (c + d)^2)
   * (a^2+2*a*b+b^2)/(c^2+2*c*d+d^2)
   * </code>
   * </pre>
   *
   * <p>
   * <code>ExpandAll</code> descends into sub expressions
   *
   * <pre>
   * <code>&gt;&gt; ExpandAll((a + Sin(x*(1 + y)))^2)
   * a^2+Sin(x+x*y)^2+2*a*Sin(x+x*y)
   * </code>
   * </pre>
   *
   * <p>
   * <code>ExpandAll</code> also expands heads
   *
   * <pre>
   * <code>&gt;&gt; ExpandAll(((1 + x)(1 + y))[x])
   * (1+x+y+x*y)[x]
   * </code>
   * </pre>
   */
  public static class ExpandAll extends AbstractExpandEvaluator {

    @Override
    public boolean isResultRemembered() {
      return true;
    }
    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();
      IAST tempAST = CompareUtil.threadListLogicEquationOperators(arg1, ast, 1);
      if (tempAST.isPresent()) {
        return tempAST;
      }
      Predicate<IExpr> matcher = null;
      if (argSize > 1) {
        matcher = Predicates.toFreeQ(ast.arg2());
      }
      IExpr modulus = options[1];
      final boolean useModulus = modulus.isInteger() && !modulus.isZero();
      IExpr result;
      if (arg1.isAST()) {
        result = useModulus //
            ? expandAllQuotient((IAST) arg1, matcher, engine)
            : expandAllOrSelf(arg1, matcher, engine);
      } else {
        result = arg1;
      }
      // Apply TrigExpand if Trig->True
      if (options[0].isTrue()) {
        result = TrigExpand.trigExpand(result, engine);
      }
      // Apply modular reduction if Modulus->p (p != 0)
      if (useModulus) {
        result = expandModReduce(result, (IInteger) modulus, engine);
      }
      return result;

    }

    /**
     * Expand numerator and denominator separately, if the denominator is a sum which
     * <code>ExpandDenominator</code> would expand. Distributing the numerator over such a
     * denominator would hide the expanded denominator again, e.g.
     * <code>ExpandAll((1+a)^6/(x+y)^3, Modulus->3)</code> is <code>(1+2*a^3+a^6)/(x^3+y^3)</code>
     * and not a sum of three fractions. For a denominator which isn't a sum the numerator is
     * distributed as before, so that <code>ExpandAll((a+b)/c, Modulus->3)</code> stays
     * <code>a/c+b/c</code>.
     * <p>
     * Only used for the <code>Modulus</code> option. Returning a quotient instead of a sum of
     * fractions from the general <code>ExpandAll()</code> sends <code>Factor()</code> and
     * <code>Together()</code> into a non-terminating recursion.
     */
    private static IExpr expandAllQuotient(IAST ast, Predicate<IExpr> matcher, EvalEngine engine) {
      Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(ast, false);
      if (parts.isPresent()) {
        IExpr denominator = parts.get()[1];
        if (denominator.isAST() && !denominator.isFree(x -> x.isPlus(), true)) {
          IExpr numerator = parts.get()[0];
          return F.Divide(expandAllOrSelf(numerator, matcher, engine),
              expandAllOrSelf(denominator, matcher, engine));
        }
      }
      return expandAllOrSelf(ast, matcher, engine);
    }

    private static IExpr expandAllOrSelf(IExpr expr, Predicate<IExpr> matcher, EvalEngine engine) {
      if (expr.isAST()) {
        return AlgebraUtil.expandAll((IAST) expr, matcher, true, true, false, engine).orElse(expr);
      }
      return expr;
    }
  }

  /**
   * Expand the numerator (<code>part == 0</code>) or the denominator (<code>part == 1</code>) of
   * <code>ast.arg1()</code>. Sums are threaded with the head of <code>ast</code>.
   */
  private static IExpr expandFractionPart(final IAST ast, int part, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    IAST tempAST = CompareUtil.threadListLogicEquationOperators(arg1, ast, 1);
    if (tempAST.isPresent()) {
      return tempAST;
    }
    if (arg1.isAST()) {
      if (arg1.isPlus()) {
        return ((IAST) arg1).mapThread(ast, 1);
      }
      Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(arg1, false);
      if (parts.isPresent() && parts.get()[part].isAST()) {
        IExpr numerator = parts.get()[0];
        IExpr denominator = parts.get()[1];
        // the options of the call are the options of the expansion
        IAST expand = ast.apply(S.Expand);
        if (part == 0) {
          numerator = engine.evaluate(expand.setAtCopy(1, numerator));
        } else {
          denominator = engine.evaluate(expand.setAtCopy(1, denominator));
        }
        return F.Divide(numerator, denominator);
      }
    }
    return arg1;
  }

  /** The default options of <code>ExpandNumerator</code> and <code>ExpandDenominator</code>. */
  private static IAST expandPartOptions() {
    return F.list(F.Rule(S.Modulus, F.C0), F.Rule(S.Trig, S.False));
  }

  private static class ExpandDenominator extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return expandFractionPart(ast, 1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, expandPartOptions());
    }
  }

  private static class ExpandNumerator extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return expandFractionPart(ast, 0, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, expandPartOptions());
    }
  }

  /**
   *
   *
   * <h2>Factor</h2>
   *
   * <pre>
   * <code>Factor(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * factors the polynomial expression <code>expr</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Factor(1+2*x+x^2, x)
   * (1+x)^2
   * </code>
   * </pre>
   *
   * <pre>
   * <code>```
   * &gt;&gt; Factor(x^4-1, GaussianIntegers-&gt;True)
   * (x-1)*(x+1)*(x-I)*(x+I)
   * </code>
   * </pre>
   */
  public static class Factor extends AbstractFunctionOptionEvaluator {

    private static boolean crossCheckDivByZero(IExpr x, IExpr variable, IExpr denominator,
        EvalEngine engine) {
      IAST expr = F.PossibleZeroQ(F.subst(denominator, variable, x));
      boolean isPossibleZeroQ = engine.evalTrue(expr);

      return isPossibleZeroQ;
    }

    public static @AllowNIL IExpr evaluateSolve(IExpr expr, SolveData solveData, EvalEngine engine) {
      VariablesSet eVar = new VariablesSet(expr);
      if (eVar.size() == 1 && !expr.isTimes() && !expr.isPower()) {
        IExpr variable = eVar.getArrayList().get(0);
        expr = S.Together.of(engine, expr);
        if (expr.isAST()) {
          IExpr[] fractionParts = AlgebraUtil.numeratorDenominator((IAST) expr, true, engine);
          try {
            IExpr numerator = factorExprSolve(F.Factor(fractionParts[0]), fractionParts[0],
                variable, solveData, engine);
            if (numerator.isList() && !fractionParts[1].isOne()) {
              // IExpr denominator = factorExprSolve(F.Factor(parts[1]), parts[1], variable,
              // engine);
              // cross check for zero-values in denominator
              IExpr denominator = fractionParts[1];
              IAST list = (IAST) numerator;
              return list.removePositionsAtCopy(
                  x -> crossCheckDivByZero(x, variable, denominator, engine));
            }
            return numerator;
          } catch (JASConversionException e) {
            // LOGGER.debug("Factor.evaluate() JAS conversion failed", e);
          }

        }
      }

      return F.NIL;
    }

    protected static @AllowNIL IExpr factorExprSolve(final IAST ast, IExpr expr, IExpr variable,
        SolveData solveData, EvalEngine engine) {
      if (expr.isAST()) {
        if (expr.isTimes()) {
          IASTAppendable result = F.ListAlloc();
          for (IExpr x : (IAST) expr) {
            if (x.isFree(variable)) {
              continue;
            }
            if (x.isPower() && x.exponent().isInteger() && x.exponent().isPositive()) {
              x = x.base();
            }
            if (x.equals(variable)) {
              result.append(F.C0);
              continue;
            }
            IExpr subList =
                x.isPlus() ? factorExprSolve(ast, x, variable, solveData, engine) : F.NIL;
            if (!subList.isList()) {
              // the roots of a factor are not found: the roots of the others are not all roots
              return F.NIL;
            }
            result.appendArgs((IAST) subList);
          }
          if (result.size() > 1) {
            return result;
          }
          return F.NIL;
        } else {
          return factorWithPolynomialHomogenizationSolve((IAST) expr, variable, solveData, engine);
        }
      }
      return expr;
    }

    /**
     * Factor the <code>expr</code> with the option given in <code>ast</code>.
     *
     * @param ast
     * @param expr
     * @param varList
     * @param factorSquareFree
     * @throws JASConversionException
     */
    /**
     * Factor over <code>GF(modulus)</code>. A modulus which is no prime number is reported, and a
     * polynomial which can't be factored over the field stays unevaluated: the factorization over
     * the integers is no answer to a question about another domain.
     *
     * @return <code>F.NIL</code> if the function has no result
     */
    private static @AllowNIL IExpr factorModulus(IBuiltInSymbol head, IExpr arg1, VariablesSet eVar,
        boolean factorSquareFree, IExpr modulus, EvalEngine engine) {
      if (JASModular.isModpMessage(head, modulus)) {
        return F.NIL;
      }
      if (!factorSquareFree && (arg1.isTimes()
          || (arg1.isPower() && arg1.exponent().isInteger() && !arg1.base().isNumber()))) {
        return factorModulusProduct(head, arg1, ((IInteger) modulus).abs(), engine);
      }
      try {
        IExpr expr = F.evalExpandAll(arg1, engine);
        if (eVar.size() == 0) {
          return expr.isInteger() ? ((IInteger) expr).mod(((IInteger) modulus).abs()) : F.NIL;
        }
        // the factorization in several variables substitutes powers of one variable for the others,
        // which splits into too many factors modulo a small prime: x^4-y^4 modulo 3
        IExpr homogeneous = factorHomogeneous(expr, eVar.getVarList(),
            (p, vars) -> AlgebraUtil.factorModulus(p, vars, factorSquareFree, modulus), 0,
            engine);
        if (homogeneous.isPresent()) {
          return homogeneous;
        }
        return AlgebraUtil.factorModulus(expr, eVar.getVarList(), factorSquareFree, modulus);
      } catch (JASConversionException e) {
        return F.NIL;
      }
    }

    /**
     * A product or power factored base by base over <code>GF(p)</code>: <code>(x+1)^32768*(x^2+x+1)
     * </code> is not expanded, and a factor with a negative exponent is a denominator. The numbers
     * of all factors are collected into one residue in front.
     *
     * @return {@link F#NIL} if a base can't be factored
     */
    private static @AllowNIL IExpr factorModulusProduct(IBuiltInSymbol head, IExpr arg1, IInteger p,
        EvalEngine engine) {
      IAST product = arg1.isTimes() ? (IAST) arg1 : F.Times(arg1);
      IInteger content = F.C1;
      IASTAppendable result = F.TimesAlloc(product.size() + 1);
      for (IExpr factor : product) {
        IExpr base = factor;
        IInteger exponent = F.C1;
        if (factor.isPower() && factor.exponent().isInteger()) {
          base = factor.base();
          exponent = (IInteger) factor.exponent();
        }
        IExpr factored = base;
        if (!base.isRational()) {
          factored = factorModulus(head, base, new VariablesSet(base), false, p, engine);
          if (factored.isNIL()) {
            return F.NIL;
          }
          factored = engine.evaluate(factored);
        }
        IAST parts = factored.isTimes() ? (IAST) factored : F.Times(factored);
        for (IExpr part : parts) {
          if (part.isRational()) {
            IInteger residue = ((IRational) part).modularResidue(p);
            if (residue == null || (residue.isZero() && exponent.isNegative())) {
              // 1/(5*x) has no residue modulo 5
              return Errors.printMessage(head, "nmod", F.List(part, p));
            }
            IInteger power = residue.modPow(exponent.abs(), p);
            content = (IInteger) content
                .multiply(exponent.isNegative() ? power.modInverse(p) : power).mod(p);
          } else if (part.isPower() && part.exponent().isInteger()) {
            result.append(F.Power(part.base(), part.exponent().times(exponent)));
          } else {
            result.append(F.Power(part, exponent));
          }
        }
      }
      if (content.isZero()) {
        return F.C0;
      }
      result.append(content);
      return engine.evaluate(result);
    }


    public static @AllowNIL IExpr factorWithOption(final IAST ast, IExpr expr, IAST varList,
        boolean factorSquareFree, final IExpr[] options, final EvalEngine engine)
        throws JASConversionException {
      IExpr option = options[MODULUS_OPTION];
      if (!option.isZero()) {
        return JASModular.isPrimeModulus(option)
            ? AlgebraUtil.factorModulus(expr, varList, factorSquareFree, option)
            : F.NIL;
      }
      if (!factorSquareFree) {
        option = options[1];
        if (option.isImaginaryUnit()) {
          // Exptension->I is like gaussian integers
          return AlgebraUtil.factorComplex(expr, varList, S.Times, false, true, engine);
        }

        option = options[2];
        if (option.isTrue()) {
          return AlgebraUtil.factorComplex(expr, varList, S.Times, false, true, engine);
        }
      }
      return F.NIL; // no evaluation
    }

    private static @AllowNIL IExpr factorWithPolynomialHomogenizationSolve(IAST expr, IExpr variable,
        SolveData solveData, EvalEngine engine) {
      if (expr.leafCount() > Config.MAX_FACTOR_LEAFCOUNT) {
        return expr;
      }
      boolean originalHasComplex = !expr.isFree(x -> x.isComplex() || x.isComplexNumeric(), false);
      IASTAppendable originalVarList = F.ListAlloc(2);
      originalVarList.append(variable);
      VariablesSet variablesSet = new VariablesSet();
      variablesSet.add(variable);
      PolynomialHomogenization substitutions = new PolynomialHomogenization(engine, true);
      IExpr subsPolynomial = substitutions.replaceForward(expr);

      // Verify if substitution introduced complex numbers
      boolean gaussianIntegers = originalHasComplex;
      if (!gaussianIntegers) {
        gaussianIntegers =
            !subsPolynomial.isFree(x -> x.isComplex() || x.isComplexNumeric(), false);
      }

      Set<ISymbol> varSet = substitutions.substitutedVariablesSet();
      IASTAppendable varList = F.ListAlloc(varSet.size() + 1);
      varList.append(variable);
      varList.appendAll(varSet);

      if (subsPolynomial.isAST()) {
        // Apply Together to handle negative exponents created by TrigToExp
        IExpr[] fractionParts =
            AlgebraUtil.numeratorDenominator((IAST) subsPolynomial, true, engine);
        subsPolynomial = fractionParts[0]; // For solving, the roots are determined by the numerator
      }
      if (varSet.size() == 1) {
        IAST binomialSolution = solveBinomialExponential(subsPolynomial, varSet.iterator().next(),
            substitutions, variable, solveData, engine);
        if (binomialSolution.isPresent()) {
          return binomialSolution;
        }
      }

      IExpr factorization =
          AlgebraUtil.factorComplex(subsPolynomial, varList, S.Times, gaussianIntegers, engine);

      if (factorization.isNIL() || factorization.size() == 2
          || isConstantTimesLinearFactor(factorization, varList, engine)) {
        VariablesSet newVariables = new VariablesSet(subsPolynomial);
        if (newVariables.size() == 1) {
          IAST resultList = QuarticSolver.solve(subsPolynomial, newVariables.firstVariable());
          if (resultList.size() > 0) {
            return solveEquationListTrig(resultList, originalVarList, substitutions, varSet,
                engine);
          }
          resultList = RootsFunctions.findRoots(subsPolynomial, newVariables.getVarList());
          if (resultList.size() > 0) {
            return solveEquationListTrig(resultList, originalVarList, substitutions, varSet,
                engine);
          }
        }
        return F.NIL;
      }
      return solveEquationTrigRecursive(factorization, originalVarList, substitutions, varSet,
          solveData, engine);
    }

    /**
     * Whether the factorization is a constant times a single factor which is linear in the
     * variables, like <code>2*(-1/2+v)</code>. Solving that factor for the kernel gives the equation
     * which is being solved again.
     */
    private static boolean isConstantTimesLinearFactor(IExpr factorization, IAST varList,
        EvalEngine engine) {
      if (!factorization.isTimes()) {
        return false;
      }
      int dependent = 0;
      for (IExpr factor : (IAST) factorization) {
        boolean free = true;
        for (IExpr variable : varList) {
          free &= factor.isFree(variable);
        }
        if (free) {
          continue;
        }
        if (++dependent > 1 || factor.isPower() || !factor.isPolynomial(varList)) {
          return false;
        }
        for (IExpr variable : varList) {
          if (!factor.isFree(variable)
              && !engine.evaluate(F.Exponent(factor, variable)).isOne()) {
            return false;
          }
        }
      }
      return dependent == 1;
    }

    /**
     * <code>a*t^k + b == 0</code> for an exponential kernel <code>t = base^f(x)</code> is the
     * single power <code>base^(k*f(x)) == -b/a</code>, <code>Solve(3^(-2*x) == 5, x)</code> gives
     * <code>((2*I*Pi*C(1))/Log(3) - Log(5)/Log(3))/2</code> and <code>Solve(E^(3*x) == 8, x)</code>
     * gives <code>(2*I*Pi*C(1) + Log(8))/3</code>. The k roots of <code>t^k == -b/a</code> gave k
     * families which together are the same set.
     *
     * @return the values of the variable or {@link F#NIL}
     */
    private static IAST solveBinomialExponential(IExpr polynomial, ISymbol kernelVariable,
        PolynomialHomogenization substitutions, IExpr variable, SolveData solveData,
        EvalEngine engine) {
      IExpr kernel = substitutions.replaceBackward(kernelVariable);
      if (!kernel.isPower() || !kernel.base().isNumericFunction()
          || !polynomial.isPolynomial(F.list(kernelVariable))) {
        return F.NIL;
      }
      IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, kernelVariable));
      if (!coefficients.isList() || coefficients.argSize() < 3 || coefficients.first().isZero()) {
        return F.NIL;
      }
      IAST list = (IAST) coefficients;
      int k = list.argSize() - 1;
      for (int i = 2; i <= k; i++) {
        if (!list.get(i).isZero()) {
          return F.NIL;
        }
      }
      IExpr value = engine.evaluate(F.Negate(F.Divide(list.first(), list.last())));
      IExpr power = engine.evaluate(F.Power(kernel, F.ZZ(k)));
      // inverted by Eliminate, not Solve: Solve would homogenize the power into the same binomial
      IExpr values = org.matheclipse.core.reflection.system.Eliminate
          .extractVariable(engine.evaluate(F.Subtract(power, value)), variable, true, engine);
      if (values.isNIL() || values.isTrue() || values.isFalse()) {
        return F.NIL;
      }
      IAST valueList = values.isList() ? (IAST) values : F.list(values);
      // a real principal value: Log(4)/2 is Log(2)
      return valueList.map(v -> {
        if (v.isNumericFunction() && v.isRealResult() && !v.isFree(S.Log)) {
          IExpr expanded = engine.evalQuiet(F.PowerExpand(v));
          if (expanded.isRealResult() && expanded.leafCount() <= v.leafCount()) {
            return expanded;
          }
        }
        return v;
      }, 1);
    }

    private static @AllowNIL IExpr getVariableValue(IExpr possibleList1, IExpr variable) {
      if (possibleList1.isList1() && possibleList1.first().isRuleAST()
          && possibleList1.first().first().equals(variable)) {
        return possibleList1.first().second();
      }
      return F.NIL;
    }

    public static IAST listOfRulesToValuesList(IAST listOfRules, IExpr variable) {
      IASTAppendable solveValues =
          F.mapList(listOfRules, possibleList1 -> getVariableValue(possibleList1, variable));
      if (solveValues.size() > 1) {
        return solveValues;
      }
      return F.NIL;
    }

    private static IAST solveEquationListTrig(IExpr factorization, IASTAppendable originalVarList,
        PolynomialHomogenization substitutions, Set<ISymbol> varSet, EvalEngine engine) {
      if (factorization.isList() && factorization.size() > 1 && varSet.size() == 1) {
        IASTAppendable resultList = F.NIL;
        IAST varList = F.ListAlloc(varSet);
        IAST listOfRules = (IAST) factorization;

        for (int i = 1; i < listOfRules.size(); i++) {
          IExpr factor = listOfRules.get(i);
          IExpr replaceBackward =
              substitutions.replaceDenominatorBackwardLCM((ISymbol) varList.arg1(), factor);
          if (replaceBackward.isPresent()) {
            if (resultList.isNIL()) {
              resultList = F.ListAlloc(listOfRules.argSize());
            }
            resultList.append(replaceBackward);
          }
        }
        return resultList;
      }
      return F.NIL;
    }

    /**
     * Test if the polynomial <code>factor</code> in <code>t == x^(1/k)</code> has no root which is
     * a principal root: <code>x^(1/k)</code> has an argument in <code>(-Pi/k, Pi/k]</code>, so a
     * root <code>t</code> of the factor outside of this sector is no value of
     * <code>x^(1/k)</code>, and its factor adds no solution.
     */
    private static boolean hasNoPrincipalRoot(IExpr factor, ISymbol t, IExpr x,
        PolynomialHomogenization substitutions, EvalEngine engine) {
      IExpr kernel = substitutions.replaceBackward(t);
      if (!kernel.isPower() || !kernel.base().equals(x) || !kernel.exponent().isFraction()
          || !((IFraction) kernel.exponent()).numerator().isOne()) {
        return false;
      }
      final double k = ((IFraction) kernel.exponent()).denominator().doubleValue();
      IExpr roots = engine.evalQuiet(F.binaryAST2(S.NSolve, F.Equal(factor, F.C0), t));
      if (!roots.isListOfLists() || roots.argSize() == 0) {
        return false;
      }
      // a root on the boundary of the sector or near it counts as a principal root
      final double bound = Math.PI / k + 1.0e-8;
      for (IExpr root : (IAST) roots) {
        IExpr value = root.first().second();
        if (!value.isNumber()) {
          return false;
        }
        final INumber number = (INumber) value;
        double arg = Math.abs(Math.atan2(number.imDoubleValue(), number.reDoubleValue()));
        if (number.complexNumValue().dabs() < 1.0e-12 || arg <= bound) {
          return false;
        }
      }
      return true;
    }

    private static IAST solveEquationTrigRecursive(IExpr factorization,
        IASTAppendable originalVarList, PolynomialHomogenization substitutions, Set<ISymbol> varSet,
        SolveData solveData, EvalEngine engine) {
      IASTAppendable resultList = F.NIL;
      if ((factorization.isTimes() || factorization.isPower()) && varSet.size() == 1) {
        IAST varList = F.ListAlloc(varSet);
        // a single repeated factor (I-t)^2 is no Times()
        IAST timesAST =
            factorization.isTimes() ? (IAST) factorization : F.unaryAST1(S.Times, factorization);
        resultList = F.ListAlloc(timesAST.size());
        for (int i = 1; i < timesAST.size(); i++) {
          IExpr factor = timesAST.get(i);
          if (factor.isPower() && factor.exponent().isInteger() && factor.exponent().isPositive()) {
            // a repeated factor has the roots of its base
            factor = factor.base();
          }
          IAST subList = RootsFunctions.rootsOfExprPolynomial(factor, varList, true, true);
          if (subList.isNIL() && !factor.isFree(varList.arg1())) {
            if (hasNoPrincipalRoot(factor, (ISymbol) varList.arg1(), originalVarList.arg1(),
                substitutions, engine)) {
              continue;
            }
            // the roots of the other factors are not all roots
            return F.NIL;
          }
          if (subList.isPresent()) {
            for (int j = 1; j < subList.size(); j++) {
              IAST solveFunction = F.SolveDistinct(
                  F.Equal(F.Subtract(substitutions.replaceBackward(varList.arg1()), subList.get(j)),
                      F.C0), //
                  originalVarList.arg1(), //
                  F.Rule(S.GenerateConditions,
                      solveData.isGenerateConditions() ? S.True : S.False));
              IExpr result = engine.evaluate(solveFunction);
              if (result.isListOfLists()) {
                IAST listOfRulesToValuesList =
                    listOfRulesToValuesList((IAST) result, originalVarList.arg1());
                if (listOfRulesToValuesList.isPresent()) {
                  resultList.appendArgs(listOfRulesToValuesList);
                }
              }
            }

          }
        }

      }
      return resultList;
    }

    /**
     * Without an extension a radical such as <code>Sqrt(2)</code> in the coefficients is a
     * generator like a variable: <code>Sqrt(2)*x^2-Sqrt(2)</code> is
     * <code>Sqrt(2)*(-1+x)*(1+x)</code>. Each distinct radical is replaced by a new symbol, the
     * polynomial in them is factored and the radicals are put back. The generators are the roots of
     * prime numbers, see {@link #primeRadicals(IExpr, EvalEngine)}:
     * <code>1/Sqrt(3)+Sqrt(3)*x</code> is <code>(1+3*x)/Sqrt(3)</code> and
     * <code>Sqrt(6)+Sqrt(2)*x</code> is <code>Sqrt(2)*(Sqrt(3)+x)</code>.
     *
     * @param onlyMultiples only combine a sum of multiples of one radical. In a sum without
     *        variables another factor would hide the common factors over <code>Q(Sqrt(2))</code>
     *        from <code>Cancel</code>
     * @return {@link F#NIL} if nothing was factored
     */
    private static @AllowNIL IExpr factorRadicalGenerators(IExpr arg1, boolean trig,
        boolean onlyMultiples, EvalEngine engine) {
      java.util.Map<IExpr, IExpr> forward = new java.util.HashMap<IExpr, IExpr>();
      IASTAppendable backward = F.ListAlloc(4);
      IExpr masked = arg1.replaceAll(x -> {
        if (isPositiveRadical(x)) {
          IAST radicals = primeRadicals(x, engine);
          IASTAppendable product = F.TimesAlloc(radicals.argSize());
          product.append(radicals.arg1());
          for (int i = 2; i < radicals.size(); i++) {
            IExpr generator = forward.computeIfAbsent(radicals.get(i).first(), r -> {
              IExpr d = F.Dummy("$r" + (forward.size() + 1));
              backward.append(F.Rule(d, r));
              return d;
            });
            product.append(F.Power(generator, radicals.get(i).second()));
          }
          return product;
        }
        return F.NIL;
      }).orElse(arg1);
      IExpr combined = F.NIL;
      if (arg1.isPlus()) {
        masked = engine.evaluate(masked);
        if (!masked.isPlus()) {
          // all terms are multiples of the same radical: Sqrt(2/3)+Sqrt(3/2) is 5/Sqrt(6)
          combined = engine.evaluate(F.ReplaceAll(masked, backward));
        }
      }
      if (onlyMultiples) {
        return combined;
      }
      IExpr factored = engine.evaluate(
          trig ? F.binaryAST2(S.Factor, masked, F.Rule(S.Trig, S.True)) : F.Factor(masked));
      if (factored.isAST(S.Factor) || factored.equals(masked)) {
        return combined;
      }
      // a unit taken out of an irreducible polynomial is no factorization: x^2+2*I*Sqrt(2)*x-2
      // stays as it is
      if (arg1.isPlus() && !splits(factored)) {
        return combined;
      }
      return engine.evaluate(F.ReplaceAll(factored, backward));
    }

    /**
     * Take the roots of prime numbers which all terms of <code>sum</code> share and the rational
     * content out of it, without factoring the rest: <code>Sqrt(5/3)*x+Sqrt(3/5)*y</code> is
     * <code>(5*x+3*y)/Sqrt(15)</code>.
     *
     * @return {@link F#NIL} if the terms don't share a root
     */
    public static @AllowNIL IExpr commonPrimeRadicals(IAST sum, EvalEngine engine) {
      java.util.Map<IExpr, IExpr> common = null;
      java.util.List<java.util.Map<IExpr, IExpr>> roots = new ArrayList<java.util.Map<IExpr, IExpr>>();
      java.util.List<IASTAppendable> rests = new ArrayList<IASTAppendable>();
      for (IExpr term : sum) {
        java.util.Map<IExpr, IExpr> exponents = new java.util.LinkedHashMap<IExpr, IExpr>();
        IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
        IASTAppendable rest = F.TimesAlloc(factors.argSize() + 4);
        for (IExpr factor : factors) {
          if (isPositiveRadical(factor)) {
            IAST radicals = primeRadicals(factor, engine);
            rest.append(radicals.arg1());
            for (int i = 2; i < radicals.size(); i++) {
              exponents.merge(radicals.get(i).first(), radicals.get(i).second(), IExpr::plus);
            }
          } else {
            rest.append(factor);
          }
        }
        if (common == null) {
          common = new java.util.LinkedHashMap<IExpr, IExpr>(exponents);
        } else {
          common.keySet().retainAll(exponents.keySet());
          common.replaceAll((root, e) -> e.lessThan(exponents.get(root)).isTrue() ? e
              : exponents.get(root));
        }
        if (common.isEmpty()) {
          return F.NIL;
        }
        roots.add(exponents);
        rests.add(rest);
      }
      if (common == null) {
        return F.NIL;
      }
      IASTAppendable quotient = F.PlusAlloc(rests.size());
      for (int i = 0; i < rests.size(); i++) {
        IASTAppendable rest = rests.get(i);
        for (java.util.Map.Entry<IExpr, IExpr> entry : roots.get(i).entrySet()) {
          IExpr taken = common.getOrDefault(entry.getKey(), F.C0);
          rest.append(F.Power(entry.getKey(), entry.getValue().subtract(taken)));
        }
        quotient.append(rest);
      }
      IASTAppendable result = F.TimesAlloc(common.size() + 1);
      common.forEach((root, e) -> result.append(F.Power(root, e)));
      result.append(engine.evaluate(F.FactorTerms(quotient)));
      return engine.evaluate(result);
    }

    /** The largest bit length of a number under a root which is factored into prime numbers. */
    private static final int MAX_RADICAL_BITS = 64;

    /**
     * A radical <code>(p/q)^r</code> of a positive rational number as a rational number times
     * powers of roots of prime numbers: <code>Sqrt(5/3)</code> is
     * <code>1/3*Sqrt(3)*Sqrt(5)</code> and <code>12^(1/3)</code> is
     * <code>(2^(1/3))^2*3^(1/3)</code>.
     *
     * @return the list of the rational number and of the pairs <code>{root, exponent}</code> with
     *         positive integer exponents. A radical of a large number is its own root.
     */
    public static IAST primeRadicals(IExpr radical, EvalEngine engine) {
      IRational base = (IRational) radical.base();
      IRational r = (IRational) radical.exponent();
      if (base.numerator().bitLength() > MAX_RADICAL_BITS
          || base.denominator().bitLength() > MAX_RADICAL_BITS) {
        return F.list(F.C1, F.list(radical, F.C1));
      }
      IExpr rational = F.C1;
      final IAST factors = base.factorInteger();
      IASTAppendable result = F.ListAlloc(factors.argSize() + 1);
      result.append(F.C1);
      for (IExpr pair : factors) {
        IInteger prime = (IInteger) pair.first();
        if (prime.isOne()) {
          continue;
        }
        IRational exponent = r.multiply((IRational) pair.second());
        IInteger whole = exponent.floor();
        IRational rest = exponent.subtract(whole);
        if (!whole.isZero()) {
          rational = engine.evaluate(F.Times(rational, F.Power(prime, whole)));
        }
        if (!rest.isZero()) {
          result.append(
              F.list(F.Power(prime, F.QQ(F.C1, rest.denominator())), rest.numerator()));
        }
      }
      result.set(1, rational);
      return result;
    }

    /** The total degree from which a homogeneous polynomial is factored through one variable less. */
    private static final int HOMOGENEOUS_DEGREE = 24;

    /**
     * A homogeneous polynomial in several variables is the homogenized factorization of its value
     * where the last variable is <code>1</code>: <code>x^99-y^99</code> is the factorization of
     * <code>x^99-1</code> with each factor <code>f</code> of total degree <code>d</code> replaced by
     * <code>y^d*f(x/y)</code>.
     *
     * @param factor factors a polynomial in the given variables, {@link F#NIL} if it can't
     * @param minDegree the smallest total degree for which this is done
     * @return {@link F#NIL} if <code>expanded</code> is no homogeneous sum of total degree at least
     *         <code>minDegree</code> or if <code>factor</code> fails
     */
    private static @AllowNIL IExpr factorHomogeneous(IExpr expanded, IAST vars,
        java.util.function.BiFunction<IExpr, IAST, IExpr> factor, int minDegree,
        EvalEngine engine) {
      if (vars.argSize() < 2 || !expanded.isPlus()) {
        return F.NIL;
      }
      try {
        ExprPolynomial polynomial = new ExprPolynomialRing(vars).create(expanded);
        long degree = polynomial.totalDegree();
        if (!polynomial.isHomogeneous() || degree < minDegree) {
          return F.NIL;
        }
        IExpr v = vars.last();
        IAST rest = vars.removeAtCopy(vars.argSize());
        IExpr dehomogenized = engine.evaluate(F.Expand(F.subst(expanded, v, F.C1)));
        IExpr factored = factor.apply(dehomogenized, rest);
        if (factored.isNIL()) {
          return F.NIL;
        }
        factored = engine.evaluate(factored);
        IASTAppendable rules = F.ListAlloc(rest.argSize());
        for (IExpr x : rest) {
          rules.append(F.Rule(x, F.Divide(x, v)));
        }
        // the degree of the factors, not of the dehomogenized polynomial: modulo 3 the leading term
        // of 3*x^2+x*y+y^2 vanishes and the factor y remains
        long[] factorDegree = new long[1];
        IExpr homogenized = homogenize(factored, rest, v, rules, 1L, factorDegree, engine);
        if (homogenized.isNIL()) {
          return F.NIL;
        }
        return engine.evaluate(F.Times(homogenized, F.Power(v, F.ZZ(degree - factorDegree[0]))));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return F.NIL;
    }

    /**
     * Each polynomial factor <code>f</code> of total degree <code>d</code> as
     * <code>v^d*f(x/v)</code>.
     *
     * @param multiplicity the exponent of <code>factored</code> in the whole product
     * @param degree receives the total degree of the product at index 0
     */
    private static @AllowNIL IExpr homogenize(IExpr factored, IAST rest, IExpr v, IAST rules,
        long multiplicity, long[] degree, EvalEngine engine) {
      if (factored.isTimes()) {
        IASTAppendable result = F.TimesAlloc(factored.size());
        for (IExpr factor : (IAST) factored) {
          IExpr homogenized = homogenize(factor, rest, v, rules, multiplicity, degree, engine);
          if (homogenized.isNIL()) {
            return F.NIL;
          }
          result.append(homogenized);
        }
        return result;
      }
      if (factored.isPower() && factored.exponent().isInteger()) {
        long exponent = factored.exponent().toLongDefault(Long.MIN_VALUE);
        if (exponent == Long.MIN_VALUE) {
          return F.NIL;
        }
        IExpr base = homogenize(factored.base(), rest, v, rules, multiplicity * exponent, degree,
            engine);
        return base.isNIL() ? F.NIL : F.Power(base, factored.exponent());
      }
      if (factored.isFree(x -> rest.contains(x), false)) {
        return factored;
      }
      long factorDegree = new ExprPolynomialRing(rest).create(factored).totalDegree();
      degree[0] += multiplicity * factorDegree;
      return engine.evaluate(
          F.Expand(F.Times(F.Power(v, F.ZZ(factorDegree)), F.ReplaceAll(factored, rules))));
    }

    /**
     * Factor over the number field generated by the <code>extension</code> elements and the
     * algebraic numbers in the coefficients, the numerator and the denominator of a rational
     * function each on its own - see {@link NumberFieldFactor}.
     *
     * @param onlyGaussian accept no other field than <code>Q(I)</code>
     * @return {@link F#NIL} if the expression is no rational function over such a field
     */
    private static @AllowNIL IExpr factorNumberField(IExpr arg1, IAST extension, boolean onlyGaussian,
        EvalEngine engine) {
      IExpr together = engine.evaluate(F.Together(arg1));
      if (together.isZero()) {
        return F.C0;
      }
      IAST[] parts = factorNumberFieldParts(together, extension, onlyGaussian, engine);
      if (parts == null) {
        return F.NIL;
      }
      IAST numerator = parts[0];
      IAST denominator = parts[1];
      // one product, so that the sign of the content stays in front: -((x-I*y)*(x+I*y))/((-x +
      // Sqrt(2)*y)*(x+Sqrt(2)*y))
      IASTAppendable result = F.TimesAlloc(numerator.size() + denominator.size());
      result.append(F.Divide(numerator.arg1(), denominator.arg1()));
      for (int i = 2; i < numerator.size(); i++) {
        result.append(numerator.get(i));
      }
      for (int i = 2; i < denominator.size(); i++) {
        result.append(F.Power(denominator.get(i), F.CN1));
      }
      return withUnitInFactor(engine.evaluate(result), engine);
    }

    /**
     * The unit <code>I</code> of a content <code>r*I</code> with a rational <code>r</code>
     * multiplied into the first factor which is a sum: <code>I*(-I+y)*(I+y)</code> is
     * <code>(1+I*y)*(I+y)</code>, <code>2*I*(-I+y)*(I+y)</code> is <code>2*(1+I*y)*(I+y)</code>.
     * A real content stays in front, and so does <code>I</code> if it isn't in another factor.
     */
    private static IExpr withUnitInFactor(IExpr product, EvalEngine engine) {
      if (!product.isTimes() || !(product.first() instanceof IComplex)
          || !((IComplex) product.first()).re().isZero()) {
        return product;
      }
      IRational rational = ((IComplex) product.first()).im();
      IAST factors = (IAST) product;
      if (factors.rest().isFree(x -> x instanceof IComplex, false)) {
        // the factors are the ones over the rational numbers: I*(-1+x)*(1+x)
        return product;
      }
      for (int i = 2; i < factors.size(); i++) {
        if (factors.get(i).isPlus()) {
          IASTAppendable result = factors.copyAppendable();
          result.set(1, rational);
          result.set(i, engine.evaluate(F.Expand(F.Times(F.CI, factors.get(i)))));
          return engine.evaluate(result);
        }
      }
      return product;
    }

    /**
     * The <code>FactorList</code> pairs of <code>arg1</code> over the number field of the
     * <code>Extension</code> option and the algebraic coefficients: the content first, then each
     * factor as the field normalizes it, a denominator factor with a negative exponent.
     *
     * @return {@link F#NIL} if the expression is no rational function over such a field
     */
    public static IAST factorListNumberField(IExpr arg1, IExpr extension, boolean gaussianIntegers,
        EvalEngine engine) {
      IExpr together = engine.evaluate(F.Together(arg1));
      if (together.isZero()) {
        return F.NIL;
      }
      IAST[] parts = factorNumberFieldParts(together, extensionList(extension, gaussianIntegers),
          extension == S.None, engine);
      if (parts == null) {
        return F.NIL;
      }
      IAST numerator = parts[0];
      IAST denominator = parts[1];
      IASTAppendable result = F.ListAlloc(numerator.size() + denominator.size());
      IExpr content = engine.evaluate(F.Divide(numerator.arg1(), denominator.arg1()));
      if (content.isRational() && !content.isInteger()) {
        IRational q = (IRational) content;
        result.append(F.list(q.numerator(), F.C1));
        result.append(F.list(q.denominator(), F.CN1));
      } else {
        result.append(F.list(content, F.C1));
      }
      for (int k = 0; k < 2; k++) {
        IAST factors = k == 0 ? numerator : denominator;
        java.util.List<IAST> pairs = new java.util.ArrayList<IAST>();
        for (int i = 2; i < factors.size(); i++) {
          IExpr factor = factors.get(i);
          IExpr exponent = F.C1;
          if (factor.isPower()) {
            exponent = factor.exponent();
            factor = factor.base();
          }
          pairs.add(F.list(engine.evaluate(factor), k == 0 ? exponent : exponent.negate()));
        }
        // the factors in their canonical order
        pairs.sort((p1, p2) -> p1.arg1().compareTo(p2.arg1()));
        for (IAST pair : pairs) {
          result.append(pair);
        }
      }
      return result;
    }

    /**
     * The numerator and the denominator of <code>together</code> factored over one field, the one
     * which the extension and the algebraic coefficients of both parts generate, or without an
     * extension the algebraic numbers in the coefficients each on its own: with
     * <code>Extension-&gt;Automatic</code> the numerator of <code>(x^2-3)/(x+Sqrt(3))</code> is
     * factored over <code>Q(Sqrt(3))</code> as well.
     *
     * @param onlyGaussian accept no other field than <code>Q(I)</code>
     * @return unevaluated products of the content and the factors (the content alone for a
     *         constant part), or <code>null</code>
     */
    private static IAST[] factorNumberFieldParts(IExpr together, IAST extension,
        boolean onlyGaussian, EvalEngine engine) {
      try {
        IExpr[] parts =
            {engine.evaluate(F.Numerator(together)), engine.evaluate(F.Denominator(together))};
        IAST[] result = new IAST[2];
        JASIExpr[] jas = new JASIExpr[2];
        java.util.List<GenPolynomial<IExpr>> polynomials =
            new java.util.ArrayList<GenPolynomial<IExpr>>(2);
        polynomials.add(null);
        polynomials.add(null);
        java.util.TreeSet<IExpr> atoms = new java.util.TreeSet<IExpr>();
        for (int k = 0; k < 2; k++) {
          IExpr expanded = F.evalExpandAll(parts[k], engine);
          // the slots and parameters of a Root object's function are not variables
          VariablesSet eVar = new VariablesSet(expanded
              .replaceAll(x -> x.isAST(S.Root) || x.isAST(S.AlgebraicNumber) ? F.C1 : F.NIL)
              .orElse(expanded));
          if (eVar.size() == 0) {
            result[k] = F.Times(expanded);
            continue;
          }
          IAST vars = eVar.getVarList();
          jas[k] = new JASIExpr(vars.asArgsList(), true);
          GenPolynomial<IExpr> p =
              jas[k].expr2IExprJAS(new ExprPolynomialRing(vars).create(expanded));
          java.util.TreeSet<IExpr> partAtoms = NumberFieldFactor.atoms(p, extension);
          if (partAtoms == null) {
            return null;
          }
          polynomials.set(k, p);
          atoms.addAll(partAtoms);
        }
        if (result[0] != null && result[1] != null) {
          return result;
        }
        if (atoms.isEmpty() || (onlyGaussian && (atoms.size() != 1 || atoms.first() != F.CI))) {
          return null;
        }
        // both parts are factored over the field of the extension and of all coefficients;
        // without an extension (Automatic) each algebraic number in the coefficients generates
        // the field on its own: I*Sqrt(2) gives Q(I, Sqrt(2))
        IASTAppendable generators = F.ListAlloc(extension.argSize() + atoms.size() + 8);
        generators.appendArgs(extension);
        if (extension.isEmpty()) {
          generators.appendAll(atoms);
        }
        for (GenPolynomial<IExpr> p : polynomials) {
          if (p != null && !extension.isEmpty()) {
            for (IExpr c : p.getMap().values()) {
              if (!c.isRational()) {
                generators.append(c);
              }
            }
          }
        }
        for (int k = 0; k < 2; k++) {
          if (result[k] != null) {
            continue;
          }
          NumberFieldFactor.Factorization factorization =
              NumberFieldFactor.factor(polynomials.get(k), atoms, generators, engine);
          if (factorization == null) {
            return null;
          }
          IASTAppendable product = F.TimesAlloc(factorization.factors.size() + 1);
          product.append(factorization.content);
          for (int i = 0; i < factorization.factors.size(); i++) {
            IExpr factor = jas[k].exprPoly2Expr(factorization.factors.get(i));
            long exponent = factorization.exponents.get(i);
            product.append(exponent == 1L ? factor : F.Power(factor, F.ZZ(exponent)));
          }
          result[k] = product;
        }
        return result;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return null;
    }

    /** Whether the product has two non-numeric factors at least, or a power of one. */
    private static boolean splits(IExpr factorization) {
      if (factorization.isPower()) {
        return !factorization.base().isNumber();
      }
      if (!factorization.isTimes()) {
        return false;
      }
      IAST factors = (IAST) factorization;
      return factors.count(x -> !x.isNumber()) >= 2
          || factors.exists(x -> x.isPower() && !x.base().isNumber());
    }

    /**
     * The <code>Extension</code> option as a list of generators, the imaginary unit added for
     * <code>GaussianIntegers-&gt;True</code>.
     */
    private static IAST extensionList(IExpr extension, boolean gaussianIntegers) {
      IASTAppendable list = F.ListAlloc(4);
      if (extension.isList()) {
        list.appendArgs((IAST) extension);
      } else if (extension != S.None && extension != S.Automatic) {
        list.append(extension);
      }
      if (gaussianIntegers) {
        list.append(F.CI);
      }
      return list;
    }

    /**
     * The Gaussian integer content of a sum whose coefficients are Gaussian integers, at least one
     * of them not real: the greatest common divisor of the coefficients, times the unit which
     * leaves the first coefficient divided by it with a positive real part and a non-negative
     * imaginary part.
     *
     * @return {@link F#NIL} if <code>expr</code> is no such sum or the content is <code>1</code>
     */
    private static @AllowNIL IExpr gaussianContent(IExpr expr, EvalEngine engine) {
      if (!expr.isPlus()) {
        return F.NIL;
      }
      IAST plus = (IAST) expr;
      IASTAppendable coefficients = F.ListAlloc(plus.argSize());
      boolean complex = false;
      for (IExpr term : plus) {
        IExpr coefficient = F.C1;
        if (term.isNumber()) {
          coefficient = term;
        } else if (term.isTimes() && term.first().isNumber()) {
          coefficient = term.first();
        }
        if (coefficient instanceof IComplex) {
          IComplex z = (IComplex) coefficient;
          if (!z.getRealPart().isInteger() || !z.getImaginaryPart().isInteger()) {
            return F.NIL;
          }
          complex = true;
        } else if (!coefficient.isInteger()) {
          return F.NIL;
        }
        coefficients.append(coefficient);
      }
      if (!complex) {
        return F.NIL;
      }
      IExpr gcd = engine.evaluate(coefficients.setAtCopy(0, S.GCD));
      if (!gcd.isNumber() || gcd.isZero()) {
        return F.NIL;
      }
      // the leading coefficient in the lexicographic order of the variables decides the unit:
      // (3+3*I)*x^2-(3+3*I) is (3+3*I)*(-1+x)*(1+x)
      IExpr first = coefficients.arg1();
      // Variables may name non-symbols such as Log(a), which CoefficientRules rejects; the first
      // coefficient then stays the one above
      IExpr rules = engine.evalQuiet(F.CoefficientRules(expr, F.Variables(expr)));
      if (rules.isList() && rules.argSize() > 0 && rules.first().isRuleAST()) {
        first = rules.first().second();
      }
      for (IExpr unit : new IExpr[] {F.C1, F.CI, F.CN1, F.CNI}) {
        IExpr content = engine.evaluate(F.Times(gcd, unit));
        IExpr q = engine.evaluate(F.Times(first, F.Power(content, F.CN1)));
        if (q.isNumber()) {
          IExpr re = engine.evaluate(F.Re(q));
          IExpr im = engine.evaluate(F.Im(q));
          if (re.isPositive() && !im.isNegative()) {
            return content.isOne() ? F.NIL : content;
          }
        }
      }
      return F.NIL;
    }

    /**
     * The factors of a sum of trigonometric functions which is no polynomial in them, through the
     * sum-to-product identities: <code>Sin(x)+Sin(y)</code>, <code>1-Cos(2*x)</code>.
     *
     * @return {@link F#NIL} if there is no such product
     */
    protected static @AllowNIL IExpr trigFactored(IExpr arg1, EvalEngine engine) {
      if (!arg1.isPlus()) {
        return F.NIL;
      }
      IExpr factored = engine.evaluate(F.TrigFactor(arg1));
      return factored.isTimes() || factored.isPower() ? factored : F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, IAST originalAST) {
      if (ast.isAST1() && originalAST.isAST1() && ast.head() == S.Factor) {
        IExpr withStrings = AlgebraUtil.evaluateWithStringGenerators(ast, engine);
        if (withStrings.isPresent()) {
          return withStrings;
        }
      }
      IExpr result = factorArgument(ast, options, engine);
      if (options[3].isTrue() && (result.isNIL() || engine.evaluate(result).isPlus())) {
        return trigFactored(ast.arg1(), engine).orElse(result);
      }
      if (options[0].isZero() && options[1] == S.None && ast.head() == S.Factor) {
        // an input which is a product already is no result of its own
        IExpr normalized =
            positiveLeadingCoefficients(result.orElse(ast.arg1()), ast.arg1(), engine);
        if (normalized == ast.arg1()) {
          return result;
        }
        for (int i = 0; i < 3; i++) {
          // the sign which one factor gives to the coefficient may change the other factors
          IExpr evaluated = engine.evaluate(normalized);
          IExpr signed = engine.evaluate(AlgebraUtil.stableFactorSigns(evaluated, engine));
          if (signed.equals(evaluated) || !AlgebraUtil.hasNoNegativePower(evaluated)) {
            break;
          }
          normalized = positiveLeadingCoefficients(signed, ast.arg1(), engine);
        }
        return normalized;
      }
      return result;
    }

    /**
     * A product of two or more factors with a positive leading coefficient in each factor of one
     * variable, the sign going into the numeric content: <code>3-3*x^2</code> is
     * <code>-3*(-1+x)*(1+x)</code>. A single factor keeps its form.
     */
    protected static IExpr positiveLeadingCoefficients(IExpr factors, IExpr input,
        EvalEngine engine) {
      IExpr evaluated = engine.evaluate(factors);
      if (!(evaluated.isTimes() || evaluated.isPower())
          || !evaluated.isFree(x -> x.isComplex() || x.isInexactNumber()
          || x.isComplexNumeric(), false)) {
        return factors;
      }
      IAST product = evaluated.isTimes() ? (IAST) evaluated : F.unaryAST1(S.Times, evaluated);
      java.util.LinkedHashSet<IExpr> order = new java.util.LinkedHashSet<IExpr>();
      collectVariables(input, order);
      IAST variables = F.List(order.toArray(new IExpr[0]));
      if (!input.isPolynomial(variables)) {
        // a polynomial in kernels like Sin(a) keeps its signs, the trigonometric search relies on
        // them
        return factors;
      }
      int count = 0;
      for (IExpr factor : (IAST) product) {
        if (!factor.isNumber()) {
          // (1-x)^2 counts as two factors
          count += factor.isPower() ? 2 : 1;
        }
      }
      if (count < 2) {
        return positiveContent(product, factors, input, engine);
      }
      boolean negate = false;
      boolean changed = false;
      IASTAppendable result = F.TimesAlloc(product.size());
      for (IExpr factor : (IAST) product) {
        IExpr base = factor.isPower() ? factor.base() : factor;
        IExpr exponent = factor.isPower() ? factor.exponent() : F.C1;
        // only a factor in one variable has an unambiguous leading term
        if (base.isPlus() && exponent.isInteger() && exponent.isPositive()
            && new VariablesSet(base).size() == 1
            && isNegativeLeadingCoefficient(base, variables, engine)) {
          base = engine.evaluate(F.Expand(F.Negate(base)));
          if (((IInteger) exponent).isOdd()) {
            negate = !negate;
          }
          changed = true;
          result.append(exponent.isOne() ? base : F.Power(base, exponent));
        } else {
          result.append(factor);
        }
      }
      if (!changed) {
        return factors;
      }
      if (negate) {
        result.append(F.CN1);
      }
      return result;
    }

    /**
     * A negative content times a single sum, of an input with positive and negative terms, with the
     * content made positive: <code>-2*p*q+2*r</code> is <code>2*(r-p*q)</code>.
     */
    private static IExpr positiveContent(IAST product, IExpr factors, IExpr input,
        EvalEngine engine) {
      if (product.isAST2() && product.arg1().isRational() && product.arg1().isNegative()
          && product.arg2().isPlus() && input.isPlus()
          && ((IAST) input).exists(term -> !term.isNegativeSigned())) {
        return F.Times(product.arg1().negate(),
            engine.evaluate(F.Expand(F.Negate(product.arg2()))));
      }
      return factors;
    }

    /** The symbols of <code>expr</code> which aren't constants, in the order they occur. */
    private static void collectVariables(IExpr expr, java.util.Set<IExpr> order) {
      if (expr.isSymbol()) {
        if (expr.isVariable()) {
          order.add(expr);
        }
      } else if (expr.isAST()) {
        ((IAST) expr).forEach(x -> collectVariables(x, order));
      }
    }

    /**
     * Whether the coefficient of the lexicographically first term of the polynomial
     * <code>p</code> in <code>variables</code> is negative.
     */
    private static boolean isNegativeLeadingCoefficient(IExpr p, IAST variables,
        EvalEngine engine) {
      IExpr rules = engine.evaluate(F.CoefficientRules(p, variables));
      if (!rules.isList() || rules.isEmpty() || !rules.first().isRuleAST()) {
        return false;
      }
      IExpr leading = rules.first().second();
      return leading.isRational() && leading.isNegative();
    }

    /**
     * A polynomial in <code>x</code> with inexact real coefficients as its leading coefficient
     * times monic factors: a linear factor <code>x-r</code> for every real root and a quadratic one
     * for every pair of complex roots, <code>2.5*x+1.0</code> is <code>2.5*(0.4+x)</code>.
     *
     * @return {@link F#NIL} if <code>polynomial</code> isn't of that kind
     */
    private static @AllowNIL IExpr factorApproximate(IExpr polynomial, IExpr x, EvalEngine engine) {
      if (!x.isSymbol() || !polynomial.isPolynomial(F.list(x))) {
        return F.NIL;
      }
      java.util.Deque<IExpr> stack = engine.getStack();
      if (stack != null && stack.stream().anyMatch(e -> e.isAST(S.Together) || e.isAST(S.Cancel)
          || e.isAST(S.Apart) || e.isAST(S.Simplify) || e.isAST(S.FullSimplify))) {
        // the rational functions keep their coefficients: Cancel((1.0*^-20*x^2+x)/x) is
        // 1+1.0*^-20*x
        return F.NIL;
      }
      IExpr coefficientList = engine.evaluate(F.CoefficientList(polynomial, x));
      if (!coefficientList.isList() || coefficientList.argSize() < 2
          || !((IAST) coefficientList).forAll(c -> c.isReal())) {
        return F.NIL;
      }
      IAST coefficients = (IAST) coefficientList;
      IExpr leading = coefficients.last();
      if (leading.isZero()) {
        return F.NIL;
      }
      IASTAppendable result = F.TimesAlloc(coefficients.argSize());
      result.append(leading);
      if (coefficients.argSize() == 2) {
        // exact arithmetic keeps the precision of the coefficients
        result.append(F.Plus(engine.evaluate(F.Divide(coefficients.arg1(), leading)), x));
        return engine.evaluate(result);
      }
      // the exact rational roots of the coefficients as binary fractions, then the others. The
      // exact steps run outside of the numeric mode of N(expr, precision), which would turn the
      // exact factors into inexact ones again.
      IExpr exact = engine.evaluateNonNumeric(F.Rationalize(polynomial, F.C0));
      IExpr factorList = engine.evaluateNonNumeric(F.Quiet(F.FactorList(exact)));
      if (!factorList.isList()) {
        return F.NIL;
      }
      IASTAppendable roots = F.ListAlloc(coefficients.argSize());
      for (IExpr factor : (IAST) factorList) {
        IExpr f = factor.first();
        int multiplicity = factor.second().toIntDefault();
        if (f.isFree(x) || multiplicity < 1) {
          continue;
        }
        IAST factorRoots;
        IExpr fCoefficients = engine.evaluateNonNumeric(F.CoefficientList(f, x));
        if (fCoefficients.isList() && fCoefficients.argSize() == 2) {
          factorRoots = F.list(engine.evaluate(F.N(
              F.Negate(F.Divide(fCoefficients.first(), fCoefficients.second())))));
        } else {
          factorRoots = RootsFunctions.allNumericRoots(engine.evaluate(F.N(f)), (ISymbol) x, engine);
          if (factorRoots.isNIL()) {
            return F.NIL;
          }
        }
        for (int i = 0; i < multiplicity; i++) {
          roots.appendArgs(factorRoots);
        }
      }
      if (roots.argSize() != coefficients.argSize() - 1) {
        return F.NIL;
      }
      for (IExpr root : roots) {
        if (root.isReal()) {
          result.append(F.Plus(engine.evaluate(F.Negate(root)), x));
        } else if (root.isNumber() && ((INumber) root).im().isPositive()) {
          // the conjugate root gives the same quadratic factor
          INumber z = (INumber) root;
          result.append(F.Plus(engine.evaluate(F.Sqr(F.Abs(z))),
              F.Times(engine.evaluate(F.Times(F.CN2, z.re())), x), F.Sqr(x)));
        } else if (!root.isNumber()) {
          return F.NIL;
        }
      }
      return engine.evaluate(result);
    }

    private @AllowNIL IExpr factorArgument(final IAST ast, final IExpr[] options, final EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IAST list = CompareUtil.threadListLogicEquationRuleOperators(arg1, ast, 1);
      if (list.isPresent()) {
        return list;
      }

      IExpr result = engine.getCache(ast);
      if (result != null) {
        if (result.isPresent()) {
          return result;
        }
        return arg1;
      }
      VariablesSet eVar = new VariablesSet(arg1);
      IExpr modulus = options[0];
      IExpr extension = options[1];
      IExpr gaussianIntegers = options[2];
      boolean trig = options[3].isTrue();
      if (modulus.isNumber() && !modulus.isInteger()) {
        // Modulus 3.5 must be an integer or an irreducible univariate polynomial.
        return Errors.printMessage(S.Factor, "bmod", F.List(modulus));
      }
      // a symbolic modulus is ignored - Factor(x^2+1, Modulus->a) is 1+x^2
      if (!modulus.isInteger()) {
        modulus = F.C0;
      }
      if (!modulus.isZero()) {
        if (extension != S.None) {
          // Conflicting option setting. If Modulus is not 0, then Extension should be None.
          return Errors.printMessage(S.Factor, "mext", F.CEmptyList);
        }
        if (!arg1.isFree(x -> x instanceof IComplex, false)) {
          // Factoring noninteger polynomials with respect to a modulus is not implemented.
          return Errors.printMessage(S.Factor, "facim", F.CEmptyList);
        }
      }
      if (modulus.isZero() && extension == S.None && gaussianIntegers.isFalse()
          && eVar.size() == 1 && !arg1.isFree(x -> x.isInexactNumber(), false)) {
        IExpr factorization = factorApproximate(arg1, eVar.getVarList().arg1(), engine);
        if (factorization.isPresent()) {
          engine.putCache(ast, factorization);
          return factorization;
        }
      }
      // irreducible over Q(I), so the steps below don't factor it again
      boolean gaussianIrreducible = false;
      if (modulus.isZero() && extension == S.None && gaussianIntegers.isFalse()
          && !arg1.isFree(x -> x instanceof IComplex, false)) {
        // Gaussian coefficients are factored over Q(I): (2+2*I)*x^2+2+2*I is (2+2*I)*(-I+x)*(I+x);
        // an irreducible polynomial keeps the form of its Gaussian content below
        IExpr factorization = factorNumberField(arg1, F.list(F.CI), true, engine);
        if (factorization.isPresent()) {
          if (splits(factorization)) {
            engine.putCache(ast, factorization);
            return factorization;
          }
          gaussianIrreducible = true;
        }
      }
      if (modulus.isZero() && (extension != S.None || gaussianIntegers.isTrue())) {
        IExpr factorization = factorNumberField(arg1,
            extensionList(extension, gaussianIntegers.isTrue()), extension == S.None, engine);
        if (factorization.isPresent()) {
          engine.putCache(ast, factorization);
          return factorization;
        }
      }
      if (modulus.isZero() && extension == S.None && gaussianIntegers.isFalse()
          && (eVar.size() > 0 || arg1.isPlus())
          && !arg1.isFree(x -> isPositiveRadical(x), false)) {
        IExpr factorization = factorRadicalGenerators(arg1, trig, eVar.size() == 0, engine);
        if (factorization.isPresent()) {
          engine.putCache(ast, factorization);
          return factorization;
        }
      }
      if (modulus.isZero() && extension == S.None && gaussianIntegers.isFalse()) {
        IExpr content = gaussianContent(arg1, engine);
        if (content.isPresent()) {
          // (1+I)*a+2*b is (1+I)*(a+(1-I)*b)
          IExpr quotient = engine.evaluate(F.Expand(F.Times(F.Power(content, F.CN1), arg1)));
          IExpr rest = gaussianIrreducible ? quotient : engine.evaluate(F.Factor(quotient));
          if (rest.isTimes() && rest.first().isNumber()) {
            IAST factors = (IAST) rest;
            if (factors.isAST2() && factors.arg2().isPlus()) {
              // an irreducible content-free sum keeps its coefficients: a+(1-I)*b stays as it is
              // instead of (1-I)*((1/2+I/2)*a+b)
              rest = quotient;
            } else {
              // the number factored out of the other factors belongs to the content
              content = engine.evaluate(F.Times(content, factors.first()));
              rest = factors.rest().oneIdentity1();
            }
          }
          IExpr factorization = F.Times(content, rest);
          engine.putCache(ast, factorization);
          return factorization;
        }
        IExpr factorization = trig || gaussianIrreducible ? F.NIL
            : factorHomogeneous(arg1, eVar.getVarList(),
                (p, vars) -> engine.evaluate(F.Factor(p)), HOMOGENEOUS_DEGREE, engine);
        if (factorization.isNIL()) {
          factorization = AlgebraUtil.factor(ast, arg1, eVar, false, true, true, trig, engine);
        }
        if (factorization.isPresent()) {
          factorization = AlgebraUtil.stableFactorSigns(factorization, engine);
          // cache what is returned, so that the cache hit above gives the same form
          engine.putCache(ast, factorization);
        }
        return factorization;
      }
      if (!modulus.isZero()) {
        return factorModulus(S.Factor, arg1, eVar, false, modulus, engine);
      }

      try {
        IExpr temp = factorWithOption(ast, arg1, eVar.getVarList(), false, options, engine);
        if (temp.isPresent()) {
          return temp;
        }

        temp = AlgebraUtil.factorExpr(ast, arg1, eVar, false, true, trig, engine);
        engine.putCache(ast, temp);
        if (temp.isPresent()) {
          return temp;
        }
      } catch (JASConversionException e) {
        // LOGGER.debug("Factor.evaluate() failed", e);
      }
      return arg1;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    /**
     * The option names of <code>Factor</code> and <code>FactorList</code>.
     *
     * @see #factorOptionValues()
     */
    public static IBuiltInSymbol[] factorOptionKeys() {
      return new IBuiltInSymbol[] {S.Modulus, S.Extension, S.GaussianIntegers, S.Trig};
    }

    /**
     * The default option values of <code>Factor</code> and <code>FactorList</code>.
     *
     * @see #factorOptionKeys()
     */
    public static IExpr[] factorOptionValues() {
      return new IExpr[] {F.C0, S.None, S.False, S.False};
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, factorOptionKeys(), factorOptionValues());
    }
  }

  /**
   *
   *
   * <h2>FactorSquareFree</h2>
   *
   * <pre>
   * <code>FactorSquareFree(polynomial)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * factor the polynomial expression <code>polynomial</code> square free.
   *
   * </blockquote>
   */
  private static class FactorSquareFree extends Factor {

    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] squareFreeOptions,
        final EvalEngine engine, IAST originalAST) {
      IExpr arg1 = ast.arg1();
      // the options in the order of Factor. GaussianIntegers is no option here: the square-free
      // factors don't depend on the field
      final IExpr[] options =
          {squareFreeOptions[0], squareFreeOptions[1], S.False, squareFreeOptions[2]};
      IAST list = CompareUtil.threadListLogicEquationOperators(arg1, ast, 1);
      if (list.isPresent()) {
        return list;
      }
      if (options[3].isTrue()) {
        IExpr trig = trigFactored(arg1, engine);
        if (trig.isPresent()) {
          return trig;
        }
      }
      VariablesSet eVar = new VariablesSet(arg1);
      IExpr result = engine.getCache(ast);
      if (result != null) {
        if (result.isPresent()) {
          return result;
        }
        return arg1;
      }
      try {
        if (!options[MODULUS_OPTION].isInteger()) {
          options[MODULUS_OPTION] = F.C0;
        }
        if (options[MODULUS_OPTION].isZero() && options[1] != S.None) {
          IAST pairs = FactorSquareFreeList.squareFreeByExtension(arg1, engine);
          if (pairs.isPresent()) {
            return engine.evaluate(pairs.map(S.Times, x -> F.Power(x.first(), x.second())));
          }
        }
        if (options[MODULUS_OPTION].isZero() && options[1] == S.None && options[2].isFalse()) {
          // structure-preserving square-free factorization (see AlgebraUtil#factorSquareFree)
          IExpr temp = AlgebraUtil.factorSquareFree(arg1, eVar, engine);
          engine.putCache(ast, temp);
          if (temp.isPresent()) {
            return temp;
          }
        } else if (!options[MODULUS_OPTION].isZero()) {
          return Factor.factorModulus(S.FactorSquareFree, arg1, eVar, true, options[MODULUS_OPTION],
              engine);
        } else {
          IExpr expr = F.evalExpandAll(arg1, engine);
          IExpr temp = factorWithOption(ast, expr, eVar.getVarList(), true, options, engine);
          if (temp.isPresent()) {
            return temp;
          }
        }
        return ast.arg1();

      } catch (JASConversionException jce) {
        // LOGGER.debug("FactorSquareFree.evaluate() failed", jce);
      }
      return ast.arg1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /** A rule is always an option. */
    @Override
    public int ruleOptionPosition() {
      return 2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, new IBuiltInSymbol[] {S.Modulus, S.Extension, S.Trig},
          new IExpr[] {F.C0, S.None, S.False});
    }
  }

  /**
   * The square-free factors <code>{{c, 1}, {p1, e1}, ...}</code> of a polynomial over the field of
   * its coefficients: <code>2+2*Sqrt(2)*x+x^2</code> is <code>{{1,1},{Sqrt(2)+x,2}}</code>. In
   * contrast to <code>FactorSquareFreeList</code> a polynomial which can't be read gives no list.
   *
   * @return {@link F#NIL} if the multiplicities aren't known
   */
  static @AllowNIL IAST squareFreeFactors(IExpr polynomial, EvalEngine engine) {
    return polynomial.isFree(x -> x.isPower() && x.isNumericFunction(true), false)
        ? FactorSquareFreeList.squareFreeFactors(polynomial, engine)
        : FactorSquareFreeList.squareFreeByExtension(polynomial, engine);
  }

  /**
   *
   *
   * <h2>FactorSquareFreeList</h2>
   *
   * <pre>
   * <code>FactorSquareFreeList(polynomial)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the square free factors of the polynomial expression <code>polynomial</code>.
   *
   * </blockquote>
   */
  private static class FactorSquareFreeList extends Factor {

    /** The pairs of the base and the exponent of a product, starting with the constant. */
    private static IAST basesAndExponents(IExpr factored) {
      IASTAppendable result = F.ListAlloc(factored.argSize() + 1);
      if (factored.isAST() && factored.head() == S.Times) {
        for (IExpr factor : (IAST) factored) {
          result.append(
              factor.isPower() ? F.list(factor.base(), factor.exponent()) : F.list(factor, F.C1));
        }
      } else if (factored.isPower()) {
        result.append(F.list(factored.base(), factored.exponent()));
      } else {
        result.append(F.list(factored, F.C1));
      }
      if (!result.arg1().first().isNumber()) {
        result.append(1, F.list(F.C1, F.C1));
      }
      return result;
    }

    /**
     * The square-free parts <code>{{c, 1}, {p1, 1}, {p2, 2}, ...}</code> of a polynomial over the
     * field of its algebraic coefficients: the factors of the same multiplicity are multiplied out.
     *
     * @return {@link F#NIL} if the polynomial doesn't factor
     */
    static @AllowNIL IAST squareFreeByExtension(IExpr polynomial, EvalEngine engine) {
      IExpr factored =
          engine.evaluate(F.binaryAST2(S.Factor, polynomial, F.Rule(S.Extension, S.Automatic)));
      if (factored.isAST(S.Factor)) {
        return F.NIL;
      }
      IAST pairs = basesAndExponents(factored);
      java.util.TreeMap<Integer, IASTAppendable> groups = new java.util.TreeMap<>();
      IASTAppendable constant = F.TimesAlloc(2);
      constant.append(F.Power(pairs.arg1().first(), pairs.arg1().second()));
      for (int i = 2; i < pairs.size(); i++) {
        if (pairs.get(i).first().isNumericFunction(true)) {
          // 1/Sqrt(3)
          constant.append(F.Power(pairs.get(i).first(), pairs.get(i).second()));
          continue;
        }
        int k = pairs.get(i).second().toIntDefault();
        if (k <= 0) {
          return F.NIL;
        }
        groups.computeIfAbsent(k, key -> F.TimesAlloc(2)).append(pairs.get(i).first());
      }
      IASTAppendable result = F.ListAlloc(groups.size() + 1);
      result.append(F.list(engine.evaluate(constant), F.C1));
      for (java.util.Map.Entry<Integer, IASTAppendable> group : groups.entrySet()) {
        IASTAppendable product = group.getValue();
        IExpr base = product.isAST1() ? product.arg1() : engine.evaluate(F.Expand(product));
        result.append(F.list(base, F.ZZ(group.getKey())));
      }
      return result;
    }

    /** The list with the constant in front, and then the parts by increasing multiplicity. */
    private static IAST byMultiplicity(IAST factors) {
      java.util.List<IExpr> parts = new java.util.ArrayList<IExpr>();
      for (int i = 2; i < factors.size(); i++) {
        parts.add(factors.get(i));
      }
      parts.sort((a, b) -> a.second().compareTo(b.second()));
      IASTAppendable result = F.ListAlloc(factors.argSize());
      result.append(factors.arg1());
      for (IExpr part : parts) {
        result.append(part);
      }
      return result;
    }

    /** The factor list <code>{{1,1},{expr,1}}</code> of an expression which stays as it is. */
    private static IAST unfactored(IExpr expr) {
      return F.list(F.list(F.C1, F.C1), F.list(expr, F.C1));
    }

    /**
     * The square-free factors <code>{{c, 1}, {p1, e1}, ...}</code> of an expression. The factors of
     * a product which is written out are kept apart. Subexpressions such as <code>Sin(x)</code> or
     * <code>x^n</code> are generators like a variable, and the factors of a denominator have
     * negative exponents.
     *
     * @return {@link F#NIL} if the expression can't be read as such a polynomial
     */
    static @AllowNIL IAST squareFreeFactors(IExpr expr, EvalEngine engine) {
      VariablesSet variables = new VariablesSet(expr);
      if (!expr.isAST() || variables.isSize(0)) {
        return expr.isNumber() ? F.list(F.list(expr, F.C1))
            : expr.isSymbol() ? unfactored(expr) : F.NIL;
      }
      if (!expr.isFree(x -> x.isInexactNumber(), false)) {
        return inexactContent(expr, variables, engine);
      }
      if (expr.isTimes() && expr.first().isNumber() && !expr.first().isReal()) {
        IAST factors = squareFreeFactors(expr.rest().oneIdentity1(), engine);
        return factors.isNIL() ? F.NIL
            : factors.setAtCopy(1, F.list(
                engine.evaluate(F.Times(expr.first(), factors.arg1().first())), F.C1));
      }
      IAST factors = polynomialFactors(expr, variables, engine);
      if (factors.isPresent()) {
        return factors;
      }
      IExpr fraction = expr.isPlus() && !expr.isFree(
          x -> x.isPower() && x.exponent().isNegative() && !x.base().isNumber(), false)
              ? engine.evaluate(F.Together(expr))
              : expr;
      PolynomialHomogenization substitutions = new PolynomialHomogenization(engine, false);
      IExpr polynomial = engine.evaluate(substitutions.replaceForward(fraction));
      if (polynomial.equals(expr)) {
        return F.NIL;
      }
      factors = polynomialFactors(polynomial, new VariablesSet(polynomial), engine);
      if (factors.isNIL()) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(factors.argSize());
      for (IExpr pair : factors) {
        result.append(F.list(engine.evaluate(substitutions.replaceBackward(pair.first())),
            pair.second()));
      }
      return result;
    }

    private static @AllowNIL IAST polynomialFactors(IExpr expr, VariablesSet variables,
        EvalEngine engine) {
      IAST structured = AlgebraUtil.factorSquareFreeList(expr, variables, engine);
      if (structured.isPresent()) {
        return structured;
      }
      try {
        IAST factors = factorList(F.evalExpandAll(expr, engine), variables.getVarList(), true);
        return factors.isPresent() && !factors.isEmpty() && !factors.arg1().first().isNumber()
            ? factors.appendAtClone(1, F.list(F.C1, F.C1))
            : factors;
      } catch (JASConversionException jce) {
        return F.NIL;
      }
    }

    /**
     * A polynomial with inexact coefficients isn't factored: its leading coefficient is taken out,
     * <code>5+2.5*x</code> is <code>{{2.5,1},{2.0+x,1}}</code>.
     */
    private static @AllowNIL IAST inexactContent(IExpr expr, VariablesSet variables,
        EvalEngine engine) {
      IExpr expanded = engine.evaluate(F.Expand(expr));
      IExpr leading = expanded;
      for (IExpr x : variables.getVarList()) {
        IExpr degree = engine.evaluate(F.Exponent(leading, x));
        if (!degree.isInteger() || !leading.isPolynomial(F.list(x))) {
          return F.NIL;
        }
        leading = engine.evaluate(F.Coefficient(leading, x, degree));
      }
      if (!expr.isPlus() || !leading.isNumber() || leading.isZero()) {
        return F.NIL;
      }
      return F.list(F.list(leading, F.C1),
          F.list(engine.evaluate(F.Expand(F.Divide(expanded, leading))), F.C1));
    }

    private static @AllowNIL IAST factorList(IExpr expr, IAST varList, boolean factorSquareFree)
        throws JASConversionException {
      if (!expr.isAST()) {
        return expr.isNumber() ? F.list(F.list(expr, F.C1)) : unfactored(expr);
      }
      JASConvert<BigRational> jas = new JASConvert<BigRational>(varList, BigRational.ZERO);
      GenPolynomial<BigRational> polyRat = jas.expr2JAS(expr, false);
      if (polyRat == null) {
        return F.NIL;
      }
      Object[] objects = jas.factorTerms(polyRat);
      java.math.BigInteger gcd = (java.math.BigInteger) objects[0];
      java.math.BigInteger lcm = (java.math.BigInteger) objects[1];
      // CPD-OFF integer factor setup with different catch paths
      SortedMap<GenPolynomial<edu.jas.arith.BigInteger>, Long> map;
      try {
        GenPolynomial<edu.jas.arith.BigInteger> poly =
            (GenPolynomial<edu.jas.arith.BigInteger>) objects[2];
        FactorAbstract<edu.jas.arith.BigInteger> factorAbstract =
            FactorFactory.getImplementation(edu.jas.arith.BigInteger.ONE);
            // CPD-ON

        if (factorSquareFree) {
          map = factorAbstract.squarefreeFactors(poly);
        } else {
          map = factorAbstract.factors(poly);
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // JAS may throw RuntimeExceptions
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(map.size() + 1);
      if (!gcd.equals(java.math.BigInteger.ONE) || !lcm.equals(java.math.BigInteger.ONE)) {
        result.append(F.list(F.fraction(gcd, lcm).normalize(), F.C1));
      }
      for (SortedMap.Entry<GenPolynomial<edu.jas.arith.BigInteger>, Long> entry : map.entrySet()) {
        if (entry.getKey().isONE() && entry.getValue().equals(1L)) {
          continue;
        }
        result.append(F.list(jas.integerPoly2Expr(entry.getKey()), F.ZZ(entry.getValue())));
      }
      return withLostUnit(expr, result);
    }

    /**
     * The factor list with the constant factor corrected, so that the product of the factors is
     * <code>expr</code> again. The square-free factorization of a monomial loses its unit:
     * <code>-t^2</code> came back as <code>{{t,2}}</code>, which would make it a square.
     */
    private static IAST withLostUnit(IExpr expr, IASTAppendable factors) {
      IASTAppendable product = F.TimesAlloc(factors.argSize());
      for (IExpr entry : factors) {
        product.append(F.Power(entry.first(), entry.second()));
      }
      EvalEngine engine = EvalEngine.get();
      IExpr ratio = engine.evaluate(F.Together(F.Divide(expr, product.oneIdentity1())));
      if (!ratio.isRational() || ratio.isOne()) {
        return factors;
      }
      if (factors.argSize() > 0 && factors.arg1().first().isNumber()
          && factors.arg1().second().isOne()) {
        factors.set(1, F.list(engine.evaluate(F.Times(factors.arg1().first(), ratio)), F.C1));
        return factors;
      }
      IASTAppendable result = F.ListAlloc(factors.argSize() + 1);
      result.append(F.list(ratio, F.C1));
      result.appendArgs(factors);
      return result;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, IAST originalAST) {

      VariablesSet eVar = new VariablesSet(ast.arg1());
      if (options[3].isTrue()) {
        IExpr trig = trigFactored(ast.arg1(), engine);
        if (trig.isPresent()) {
          return byMultiplicity(basesAndExponents(trig));
        }
      }
      if (options[1] != S.None
          && !(options[MODULUS_OPTION].isInteger() && !options[MODULUS_OPTION].isZero())) {
        IAST pairs = squareFreeByExtension(ast.arg1(), engine);
        if (pairs.isPresent()) {
          return pairs;
        }
      }
      if (options[MODULUS_OPTION].isInteger() && !options[MODULUS_OPTION].isZero()) {
        // over GF(p) the list holds the irreducible factors with their multiplicities
        IExpr factored = Factor.factorModulus(S.FactorSquareFreeList, ast.arg1(), eVar, false,
            options[MODULUS_OPTION], engine);
        if (factored.isNIL()) {
          return F.NIL;
        }
        return basesAndExponents(engine.evaluate(factored));
      }
      final IExpr factors = squareFreeFactors(ast.arg1(), engine);
      return factors.isPresent() ? withIntegerConstants((IAST) factors) : unfactored(ast.arg1());
    }

    /**
     * The fraction in front of the factors as its numerator and its denominator:
     * <code>{{5/3,1},...}</code> is <code>{{3,-1},{5,1},...}</code>, by increasing absolute value.
     */
    private static IAST withIntegerConstants(IAST factors) {
      final IExpr first = factors.arg1();
      if (!first.first().isFraction() || !first.second().isOne()) {
        return factors;
      }
      final IRational constant = (IRational) first.first();
      final IInteger numerator = constant.numerator();
      final IInteger denominator = constant.denominator();
      final IAST below = F.list(denominator, F.CN1);
      final IASTAppendable result = F.ListAlloc(factors.argSize() + 1);
      if (numerator.isOne()) {
        result.append(below);
      } else {
        final IAST above = F.list(numerator, F.C1);
        final boolean isLess = numerator.abs().isLT(denominator);
        result.append(isLess ? above : below);
        result.append(isLess ? below : above);
      }
      for (int i = 2; i < factors.size(); i++) {
        result.append(factors.get(i));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <h2>FactorTerms</h2>
   *
   * <pre>
   * <code>FactorTerms(poly)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * pulls out any overall numerical factor in <code>poly</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; FactorTerms(3+3/4*x^3+12/17*x^2, x)
   * 3/68*(17*x^3+16*x^2+68)
   * </code>
   * </pre>
   */
  /**
   * Split the polynomial <code>expr</code> in <code>variableList</code> into its rational content
   * and the primitive integer polynomial.
   *
   * @return <code>{content, primitivePolynomial}</code>, <code>{1, 0}</code> for the zero
   *         polynomial, or {@link F#NIL} if <code>expr</code> is not a polynomial
   */
  @SuppressWarnings("unchecked")
  private static IAST factorTermsPair(IExpr expr, IAST variableList) {
    try {
      JASConvert<BigRational> jas = new JASConvert<BigRational>(variableList, BigRational.ZERO);
      GenPolynomial<BigRational> poly = jas.expr2JAS(expr, false);
      if (poly == null) {
        return F.NIL;
      }
      Object[] objects = jas.factorTerms(poly);
      java.math.BigInteger gcd = (java.math.BigInteger) objects[0];
      java.math.BigInteger lcm = (java.math.BigInteger) objects[1];
      if (lcm.signum() == 0) {
        // zero polynomial
        return F.list(F.C1, F.C0);
      }
      GenPolynomial<edu.jas.arith.BigInteger> iPoly =
          (GenPolynomial<edu.jas.arith.BigInteger>) objects[2];
      return F.list(F.fraction(gcd, lcm), jas.integerPoly2Expr(iPoly));
    } catch (JASConversionException e1) {
      return F.NIL;
    }
  }

  static class FactorTerms extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr temp = CompareUtil.threadListLogicEquationOperators(arg1, ast, 1);
      if (temp.isPresent()) {
        return temp;
      }
      VariablesSet eVar = null;
      IAST variableList = F.NIL;
      if (ast.isAST2() && ast.arg2().isRuleAST() && ast.arg2().first() == S.Modulus
          && ast.arg2().second().isInteger() && !ast.arg2().second().isZero()) {
        // over GF(p) no number is taken out: 3*x+9 modulo 7 is 2+3*x
        return F.PolynomialMod(F.Expand(arg1), ast.arg2().second());
      }
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        if (arg2.isSymbol()) {
          ISymbol variable = (ISymbol) arg2;
          variableList = F.list(variable);
        } else if (arg2.isList()) {
          variableList = (IAST) arg2;
        }
      }

      IExpr expanded = F.evalExpandAll(arg1, engine);
      if (expanded.isPlus()) {
        temp = AlgebraUtil.factorTermsPlus((IAST) expanded, engine);
        if (temp.isPresent()) {
          return temp;
        }
      }
      if (variableList.isNIL()) {
        eVar = new VariablesSet(arg1);
        // if (!eVar.isSize(1)) {
        // // FactorTerms currently only possible for univariate polynomials
        // return arg1;
        // }
        variableList = eVar.getVarList();
      }


      // if (variableList.isNIL() || variableList.size() != 2) {
      // // FactorTerms only possible for univariate polynomials
      // return arg1;
      // }
      IAST pair = factorTermsPair(expanded, variableList);
      if (pair.isPresent()) {
        return F.binaryAST2(S.Times, pair.arg1(), pair.arg2());
      }
      return arg1;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  static class FactorTermsList extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr list = factorTermsList(ast, engine);
      if (list.isList2() && list.second().isPlus() && list.first().isNumber()
          && hasNegativeLeadingTerm((IAST) list.second(), ast, engine)) {
        // the leading term positive: b-a is -(a-b)
        return F.List(list.first().negate(),
            engine.evaluate(F.Expand(F.Negate(list.second()))));
      }
      return list;
    }

    /**
     * Whether the leading term of <code>sum</code> is negative, with the variables of the second
     * argument of <code>ast</code> ranked first: <code>FactorTermsList(y-x, {y,x})</code> leads
     * with <code>y</code>.
     */
    private static boolean hasNegativeLeadingTerm(IAST sum, IAST ast, EvalEngine engine) {
      IExpr generators = S.Variables.of(engine, sum);
      if (!generators.isList() || generators.argSize() == 0) {
        return false;
      }
      if (!ast.isAST2() || !(ast.arg2().isSymbol() || ast.arg2().isList())) {
        return hasNegativeAlgebraicLeadingTerm(sum, (IAST) generators, engine);
      }
      IASTAppendable variables = F.ListAlloc(generators.argSize() + 1);
      if (ast.arg2().isList()) {
        variables.appendArgs((IAST) ast.arg2());
      } else {
        variables.append(ast.arg2());
      }
      for (IExpr generator : (IAST) generators) {
        if (!variables.contains(generator)) {
          variables.append(generator);
        }
      }
      return hasNegativeAlgebraicLeadingTerm(sum, variables, engine);
    }

    /**
     * Whether the lexicographically first term of the sum, with the variables ranked in the given
     * order, has a negative algebraic number as coefficient. Rational exponents count with their
     * value, so <code>x</code> leads <code>Sqrt(x)</code>. A coefficient with a transcendental
     * constant like <code>-E</code> is not pulled out: <code>1-E*x</code> keeps its sign, while
     * <code>x-Sqrt(3)*x^2</code> is <code>-1*(-x+Sqrt(3)*x^2)</code>.
     */
    private static boolean hasNegativeAlgebraicLeadingTerm(IAST sum, IAST variables,
        EvalEngine engine) {
      IExpr leading = F.NIL;
      IRational[] best = null;
      for (int i = 1; i <= sum.argSize(); i++) {
        IExpr term = sum.get(i);
        IRational[] exponents = new IRational[variables.argSize()];
        for (int k = 1; k <= variables.argSize(); k++) {
          IExpr variable = variables.get(k);
          IExpr e = term.isFree(variable) ? F.C0 : S.Exponent.of(engine, term, variable);
          if (!e.isRational()) {
            return false;
          }
          exponents[k - 1] = (IRational) e;
        }
        if (best == null || compareExponents(exponents, best) > 0) {
          best = exponents;
          leading = term;
        }
      }
      if (leading.isNIL()) {
        return false;
      }
      // the factors of the leading term which are free of the variables
      IASTAppendable coefficient = F.TimesAlloc(2);
      for (IExpr factor : leading.isTimes() ? (IAST) leading : F.list(leading)) {
        if (factor.isFree(u -> variables.contains(u), true)) {
          coefficient.append(factor);
        }
      }
      IExpr c = coefficient.oneIdentity1();
      if (c.isRational()) {
        return c.isNegative();
      }
      if (!isAlgebraicNumber(c)) {
        return false;
      }
      IExpr value = engine.evalN(c);
      return value.isReal() && value.isNegative();
    }

    /**
     * Is <code>c</code> a number built from rational numbers with sums, products and powers with
     * rational exponents, like <code>-Sqrt(3)</code>? A transcendental constant like
     * <code>Pi</code> or <code>E</code> isn't.
     */
    private static boolean isAlgebraicNumber(IExpr c) {
      if (c.isRational()) {
        return true;
      }
      if (c.isPower()) {
        return c.exponent().isRational() && isAlgebraicNumber(c.base());
      }
      if (c.isPlus() || c.isTimes()) {
        return ((IAST) c).forAll(Algebra.FactorTermsList::isAlgebraicNumber);
      }
      return false;
    }

    private static int compareExponents(IRational[] a, IRational[] b) {
      for (int i = 0; i < a.length; i++) {
        int c = a[i].compareTo(b[i]);
        if (c != 0) {
          return c;
        }
      }
      return 0;
    }

    private static @AllowNIL IExpr factorTermsList(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isFree(S.List)) {
        // `1` is not a polynomial.
        return Errors.printMessage(ast.topHead(), "poly", F.List(arg1), engine);
      }
      VariablesSet eVar = null;
      IAST variableList = F.NIL;
      if (ast.isAST2()) {
        if (ast.arg2().isSymbol()) {
          ISymbol variable = (ISymbol) ast.arg2();
          variableList = F.list(variable);
        } else if (ast.arg2().isList()) {
          variableList = (IAST) ast.arg2();
        }
      }
      IExpr expanded = F.evalExpandAll(arg1, engine);
      if (expanded.isNumber() && !expanded.isZero()) {
        return F.List(expanded, F.C1);
      }
      if (ast.isAST1() && expanded.isTimes() && expanded.first().isRational()) {
        // a single term: its coefficient with the sign
        return F.List(expanded.first(), ((IAST) expanded).rest().oneIdentity1());
      }
      if (variableList.argSize() > 0 && !expanded.isNumber()) {
        IExpr list = factorTermsListIn(expanded, variableList, 1, engine);
        if (list.isPresent()) {
          return list;
        }
      }
      if (expanded.isPlus()) {
        Optional<IRational> gcd = AlgebraUtil.factorTermsGCD((IAST) expanded, engine);
        if (gcd.isPresent()) {
          IRational rationalGCD = gcd.get();
          return F.List(rationalGCD,
              engine.evaluate(F.Expand(F.Times(rationalGCD.inverse(), expanded))));
        }
        IRational content = rationalContent((IAST) expanded);
        if (content != null && !content.isOne()) {
          return F.List(content,
              engine.evaluate(F.Expand(F.Times(content.inverse(), expanded))));
        }
      }
      if (variableList.isNIL()) {
        eVar = new VariablesSet(arg1);
        if (!eVar.isSize(1)) {
          // FactorTerms only possible for univariate polynomials
          if (eVar.isSize(0)) {
            if (arg1.isTimes() && arg1.first().isNumber()) {
              return F.List(arg1.first(), arg1.rest()).eval(engine);
            }
          }
          return F.List(F.C1, expanded);
        }
        variableList = eVar.getVarList();
      }

      // if (variableList.isNIL() || variableList.size() != 2) {
      // // FactorTerms only possible for univariate polynomials
      // return F.NIL;
      // }

      IAST pair = factorTermsPair(expanded, variableList);
      if (pair.isPresent()) {
        return pair;
      }
      return F.List(F.C1, arg1);
    }

    /**
     * The greatest common divisor of the numerators of the coefficients over the least common
     * multiple of their denominators. A term without a number has the coefficient <code>1</code>:
     * the content of <code>x+2/3*y</code> is <code>1/3</code>.
     *
     * @return <code>null</code> if a coefficient isn't rational
     */
    private static IRational rationalContent(IAST sum) {
      IInteger numerator = F.C0;
      IInteger denominator = F.C1;
      for (IExpr term : sum) {
        IExpr coefficient = term.isTimes() ? term.first() : term;
        if (coefficient.isNumber() && !coefficient.isRational()) {
          return null;
        }
        IRational value = coefficient.isRational() ? (IRational) coefficient : F.C1;
        numerator = numerator.gcd(value.numerator());
        denominator = denominator.lcm(value.denominator());
      }
      return numerator.isZero() ? null : F.QQ(numerator, denominator);
    }

    /**
     * <code>{content, f(n), ..., f(1), rest}</code> for a polynomial in the variables
     * <code>x(1), ..., x(n)</code>: the numeric content, the factor <code>f(n)</code> without any of
     * the variables, then the factors <code>f(k)</code> without <code>x(1), ..., x(k)</code>, which
     * depend on more and more of them: <code>6*x*y-4*x</code> in <code>{x,y}</code> is
     * <code>{2, 1, -2+3*y, x}</code>.
     *
     * @param index the position of the first variable to use in <code>variables</code>
     * @return {@link F#NIL} if the coefficients are not found
     */
    private static @AllowNIL IExpr factorTermsListIn(IExpr poly, IAST variables, int index,
        EvalEngine engine) {
      IExpr list = factorTermsListIn(poly, variables.get(index), engine);
      if (list.isNIL() || index == variables.argSize()) {
        return list;
      }
      IAST terms = (IAST) list;
      IExpr inner = factorTermsListIn(terms.arg2(), variables, index + 1, engine);
      if (inner.isNIL()) {
        return F.NIL;
      }
      IASTAppendable result = ((IAST) inner).copyAppendable(1);
      result.set(1, engine.evaluate(F.Times(terms.arg1(), inner.first())));
      result.append(terms.arg3());
      return result;
    }

    /**
     * <code>{content, factor, rest}</code> for a polynomial in <code>x</code>: the numeric content,
     * the factor which does not depend on <code>x</code> and the rest, whose coefficient of the
     * highest power of <code>x</code> has a positive leading term: <code>-5*x^2*z+10*z</code> is
     * <code>{-5, z, -2+x^2}</code>.
     *
     * @return {@link F#NIL} if the coefficients are not found
     */
    private static @AllowNIL IExpr factorTermsListIn(IExpr poly, IExpr x, EvalEngine engine) {
      IExpr coefficients = engine.evaluate(F.CoefficientList(poly, x));
      if (!coefficients.isList() || coefficients.argSize() < 1) {
        return F.NIL;
      }
      IASTAppendable nonZero = F.ListAlloc(coefficients.argSize());
      ((IAST) coefficients).forEach(c -> {
        if (!c.isZero()) {
          nonZero.append(c);
        }
      });
      IExpr gcd = nonZero.argSize() == 1 ? nonZero.arg1()
          : engine.evaluate(nonZero.setAtCopy(0, S.PolynomialGCD));
      IExpr content = gcd;
      IExpr factor = F.C1;
      if (gcd.isTimes() && gcd.first().isNumber()) {
        // a monomial such as 3*y*z: the number is the content
        content = gcd.first();
        factor = ((IAST) gcd).rest().oneIdentity1();
      } else if (gcd.isPlus()) {
        IExpr list = engine.evaluate(F.unaryAST1(S.FactorTermsList, gcd));
        if (!list.isList2()) {
          return F.NIL;
        }
        content = list.first();
        factor = list.second();
      } else if (!gcd.isNumber()) {
        content = F.C1;
        factor = gcd;
      }
      if (!content.isNumber() || content.isZero()) {
        return F.NIL;
      }
      IExpr top = coefficients.last();
      IExpr scaledTop = engine.evaluate(F.Together(F.Divide(top, F.Times(content, factor))));
      boolean negative = scaledTop.isNegative()
          || (scaledTop.isTimes() && scaledTop.first().isNegative())
          || (scaledTop.isPlus() && AlgebraUtil.hasNegativeLeadingTerm((IAST) scaledTop, engine));
      if (negative) {
        content = content.negate();
      }
      IExpr rest = engine.evaluate(F.Expand(F.Cancel(F.Divide(poly, F.Times(content, factor)))));
      return F.List(content, factor, rest);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.Apart.setEvaluator(new Apart());
      S.Cancel.setEvaluator(new Cancel());
      S.Collect.setEvaluator(new Collect());
      S.Denominator.setEvaluator(new Denominator());
      S.Distribute.setEvaluator(new Distribute());
      S.Expand.setEvaluator(new Expand());
      S.ExpandAll.setEvaluator(new ExpandAll());
      S.ExpandDenominator.setEvaluator(new ExpandDenominator());
      S.ExpandNumerator.setEvaluator(new ExpandNumerator());
      S.NumeratorDenominator.setEvaluator(new NumeratorDenominator());
      S.Factor.setEvaluator(new Factor());
      S.FactorSquareFree.setEvaluator(new FactorSquareFree());
      S.FactorSquareFreeList.setEvaluator(new FactorSquareFreeList());
      S.FactorTerms.setEvaluator(new FactorTerms());
      S.FactorTermsList.setEvaluator(new FactorTermsList());
      S.Numerator.setEvaluator(new Numerator());

      S.PolynomialExtendedGCD.setEvaluator(new PolynomialExtendedGCD());
      S.PolynomialGCD.setEvaluator(new PolynomialGCD());
      S.PolynomialLCM.setEvaluator(new PolynomialLCM());
      S.PolynomialQ.setEvaluator(new PolynomialQ());
      S.PolynomialMod.setEvaluator(new PolynomialMod());
      S.PolynomialQuotient.setEvaluator(new PolynomialQuotient());
      S.PolynomialQuotientRemainder.setEvaluator(new PolynomialQuotientRemainder());
      S.PolynomialRemainder.setEvaluator(new PolynomialRemainder());
      S.PowerExpand.setEvaluator(new PowerExpand());
      S.Together.setEvaluator(new Together());
      S.Variables.setEvaluator(new Variables());
    }
  }

  /**
   *
   *
   * <h2>Numerator</h2>
   *
   * <pre>
   * <code>Numerator(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the numerator in <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Numerator(a / b)
   * a
   * &gt;&gt; Numerator(2 / 3)
   * 2
   * &gt;&gt; Numerator(a + b)
   * a + b
   * </code>
   * </pre>
   */
  private static class Numerator extends AbstractFunctionEvaluator {

    @Override
    // CPD-OFF Numerator and Denominator read the Trig option alike
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      boolean trig = false;
      if (ast.isAST2()) {
        final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine);
        if (options.isInvalidPosition(1)) {
          return options.printNonopt(ast, 1, engine);
        }
        trig = options.isTrue(S.Trig);
      }
      // CPD-ON

      IExpr arg = ast.arg1();
      if (arg.isRational()) {
        return ((IRational) arg).numerator();
      }
      if (arg instanceof IComplex) {
        // a Gaussian rational (a + b*I)/d
        return arg.times(Denominator.gaussianDenominator((IComplex) arg));
      }
      Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(arg, trig);
      if (parts.isPresent()) {
        return parts.get()[0];
      }
      return arg;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, //
          F.list(F.Rule(S.Trig, S.False)));
    }


  }

  /**
   * <code>NumeratorDenominator(expr)</code> gives the list of the numerator and the denominator of
   * <code>expr</code>, the option <code>Trig-&gt;True</code> is the one of these two functions.
   */
  private static class NumeratorDenominator extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.list(ast.apply(S.Numerator), ast.apply(S.Denominator));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, F.list(F.Rule(S.Trig, S.False)));
    }
  }

  /**
   *
   *
   * <h2>PolynomialExtendedGCD</h2>
   *
   * <pre>
   * <code>PolynomialExtendedGCD(p, q, x)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the extended GCD ('greatest common divisor') of the univariate polynomials <code>p
   * </code> and <code>q</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>PolynomialExtendedGCD(p, q, x, Modulus -&gt; prime)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the extended GCD ('greatest common divisor') of the univariate polynomials <code>p
   * </code> and <code>q</code> modulus the <code>prime</code> integer.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href=
   * "https://en.wikipedia.org/wiki/Extended_Euclidean_algorithm#Polynomial_extended_Euclidean_algorithm">Wikipedia:
   * Polynomial extended Euclidean algorithm</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; PolynomialExtendedGCD(x^8 + x^4 + x^3 + x + 1, x^6 + x^4 + x + 1, x, Modulus-&gt;2)
   * {1,{1+x^2+x^3+x^4+x^5,x+x^3+x^6+x^7}}
   * </code>
   * </pre>
   */
  /**
   * Whether <code>expr</code> has the structure of a polynomial, whose coefficients may be inexact
   * numbers: <code>0.5*x^2+x</code> is divided like <code>1/2*x^2+x</code>.
   */
  private static boolean isPolynomialStructure(IExpr expr) {
    // a Root object is a number, the pure function in it is no part of the polynomial
    return expr.replaceAll(x -> x.isInexactNumber() || x.isAST(S.Root) ? F.C1 : F.NIL)
        .orElse(expr).isPolynomialStruct();
  }

  /**
   * Print the &quot;poly&quot; message for the first of <code>p, q</code> which isn't a polynomial.
   *
   * @return <code>true</code> if a message was printed
   */
  private static boolean notPolynomialMessage(IAST ast, IExpr p, IExpr q, EvalEngine engine) {
    IExpr notPolynomial =
        !isPolynomialStructure(p) ? p : !isPolynomialStructure(q) ? q : F.NIL;
    if (notPolynomial.isNIL()) {
      return false;
    }
    // `1` is not a polynomial.
    Errors.printMessage(ast.topHead(), "poly", F.list(notPolynomial), engine);
    return true;
  }

  private static class PolynomialExtendedGCD extends AbstractFunctionOptionEvaluator {

    /**
     * The extended Euclidean algorithm for two univariate polynomials over a coefficient domain
     * which contains free symbols.
     *
     * <p>
     * {@link ExprPolynomial#egcd(ExprPolynomial)} divides by the leading coefficient of the current
     * remainder as it stands. Over a symbolic domain that quotient is a quotient of sums which the
     * structural polynomial arithmetic cannot cancel again - for
     * <code>PolynomialExtendedGCD(r^3-2*r+c, r^5-a*r+b, r)</code> the third division step leaves
     * behind a leading term whose coefficient is zero only after the fractions are multiplied out,
     * and the division reports itself as impossible. Here the divisor is made monic and its
     * coefficients are put over a common denominator and cancelled first, so that the leading term
     * of every division step cancels exactly and the coefficients stay in a normal form.
     *
     * @return <code>[ gcd(a,b), s, t ]</code> with <code>s*a + t*b == gcd(a,b)</code> and a monic
     *         <code>gcd</code>, or <code>null</code> if the remainder degrees do not decrease
     */
    private static ExprPolynomial[] symbolicExtendedGCD(ExprPolynomial a, ExprPolynomial b,
        ExprPolynomialRing ring, EvalEngine engine) {
      Function<IExpr, IExpr> normalize = coefficient -> {
        // the common denominator without rationalizing it, the normal form of the coefficients
        IExpr together = AlgebraUtil.togetherExpr(coefficient, engine);
        IExpr temp = engine.evaluate(F.Cancel(together.orElse(coefficient)));
        return temp.isPresent() ? temp : coefficient;
      };
      // remainder == s*a + t*b holds for the "old" and the "new" triple throughout
      ExprPolynomial remainderOld = a.map(normalize);
      ExprPolynomial remainderNew = b.map(normalize);
      ExprPolynomial sOld = ring.getOne().copy();
      ExprPolynomial sNew = ring.getZero().copy();
      ExprPolynomial tOld = ring.getZero().copy();
      ExprPolynomial tNew = ring.getOne().copy();

      while (!remainderNew.isZERO()) {
        // Rescaling the whole triple by 1/leadingCoefficient keeps the invariant and makes the
        // divisor monic, so that the leading term of the dividend cancels literally.
        IExpr leadingInverse =
            engine.evaluate(F.Power(remainderNew.leadingBaseCoefficient(), F.CN1));
        if (!leadingInverse.isOne()) {
          remainderNew = remainderNew.multiply(leadingInverse).map(normalize);
          sNew = sNew.multiply(leadingInverse).map(normalize);
          tNew = tNew.multiply(leadingInverse).map(normalize);
        }

        ExprPolynomial[] quotientRemainder = remainderOld.quotientRemainder(remainderNew);
        if (quotientRemainder == null) {
          return null;
        }
        ExprPolynomial quotient = quotientRemainder[0].map(normalize);
        ExprPolynomial remainderNext = quotientRemainder[1].map(normalize);
        if (!remainderNext.isZERO() && remainderNext.degree() >= remainderNew.degree()) {
          // the division did not make progress - give up rather than loop forever
          return null;
        }
        ExprPolynomial sNext = sOld.subtract(quotient.multiply(sNew)).map(normalize);
        ExprPolynomial tNext = tOld.subtract(quotient.multiply(tNew)).map(normalize);

        remainderOld = remainderNew;
        sOld = sNew;
        tOld = tNew;
        remainderNew = remainderNext;
        sNew = sNext;
        tNew = tNext;
      }

      IExpr gcdLeadingInverse =
          engine.evaluate(F.Power(remainderOld.leadingBaseCoefficient(), F.CN1));
      if (!gcdLeadingInverse.isOne()) {
        remainderOld = remainderOld.multiply(gcdLeadingInverse).map(normalize);
        sOld = sOld.multiply(gcdLeadingInverse).map(normalize);
        tOld = tOld.multiply(gcdLeadingInverse).map(normalize);
      }
      return new ExprPolynomial[] {remainderOld, sOld, tOld};
    }

    /**
     * Write a polynomial whose coefficients are quotients as a single quotient over the least
     * common multiple of the coefficient denominators.
     *
     * <p>
     * {@link S#Together} is not usable for this: it multiplies the coefficient denominators
     * together rather than taking their least common multiple, and neither it nor {@link S#Cancel}
     * reduces the resulting quotient of multivariate polynomials again. The cofactors of
     * <code>PolynomialExtendedGCD(r^3-2*r+c, r^5-a*r+b, r)</code> - whose five coefficients all
     * carry the same denominator - would come back over its fifth power, with a numerator expanded
     * to match.
     */
    private static IExpr overCommonDenominator(ExprPolynomial poly, EvalEngine engine) {
      IExpr denominator = F.C1;
      for (ExprMonomial monomial : poly) {
        IExpr coefficientDenominator = engine.evaluate(F.Denominator(monomial.coefficient()));
        if (coefficientDenominator.isOne() || coefficientDenominator.equals(denominator)) {
          continue;
        }
        if (denominator.isOne()) {
          denominator = coefficientDenominator;
          continue;
        }
        IExpr lcm = S.PolynomialLCM.of(engine, denominator, coefficientDenominator);
        if (lcm.isAST(S.PolynomialLCM)) {
          // no least common multiple available - leave the assembly to Together
          return S.Together.of(engine, poly.getExpr());
        }
        denominator = lcm;
      }
      if (denominator.isOne()) {
        return poly.getExpr();
      }
      final IExpr commonDenominator = denominator;
      ExprPolynomial numerator = poly
          .map(coefficient -> engine.evaluate(F.Cancel(F.Times(coefficient, commonDenominator))));
      return F.Divide(engine.evaluate(F.Expand(numerator.getExpr())), commonDenominator);
    }

    /**
     * True if {@link S#Together} and {@link S#Cancel} can actually bring the coefficients of
     * <code>expr</code> into a normal form, i.e. the coefficient domain is built from rational
     * functions of the free parameters.
     *
     * <p>
     * {@link #symbolicExtendedGCD} normalizes every coefficient of every division step that way.
     * That pays off over a rational domain, but a coefficient carrying a radical of a symbolic base
     * - <code>(1+6*a^2*x^6*C(1)-2*Sqrt(3)*a*x^3*Sqrt(C(1)+3*a^2*x^6*C(1)^2))^(1/3)</code>, as
     * produced by the Rubi/partial-fraction path of
     * <code>DSolve({a*f'(x)^2+f'''(x)==0, f'(0)==0}, f(x), x)</code> - has no such normal form:
     * every step grows the expression instead of reducing it, and the
     * {@link ExprPolynomial#isZERO()} tests on the result run a full <code>PossibleZeroQ</code>
     * over it. The pair is small (101 and 389 leaves) yet the extended Euclid never returns.
     * Radicals of a plain number such as <code>Sqrt(2)</code> are fine and stay allowed.
     *
     * <p>
     * Rejecting here is not a failure - the caller falls back to
     * {@link ExprPolynomial#egcd(ExprPolynomial)}, the algorithm used before
     * {@link #symbolicExtendedGCD} existed.
     */
    private static boolean isRationalCoefficientDomain(IExpr expr) {
      return expr.isFree(t -> t.isPower() && !t.exponent().isInteger() && !t.base().isNumber(),
          true);
    }

    /** Test for coefficients which are all numbers, but not all of them rational. */
    private static boolean hasRadicalCoefficients(ExprPolynomial... polynomials) {
      boolean radical = false;
      for (ExprPolynomial polynomial : polynomials) {
        for (ExprMonomial monomial : polynomial) {
          IExpr c = monomial.coefficient();
          if (!c.isNumericFunction() || c.isInexactNumber()) {
            return false;
          }
          radical |= !c.isNumber();
        }
      }
      return radical;
    }

    private static @AllowNIL IExpr polynomialExtendedExpr(IExpr expr1, IExpr expr2, IAST variables,
        EvalEngine engine) {
      try {
        ExprPolynomialRing ring = new ExprPolynomialRing(variables);
        ExprPolynomial poly1 = ring.create(expr1);
        ExprPolynomial poly2 = ring.create(expr2);
        if (variables.argSize() == 1 && poly1.degree() >= 2 && poly2.degree() >= 2
            && hasRadicalCoefficients(poly1, poly2)) {
          // with a linear polynomial there is only one division, whose quotients stay small and
          // keep their form; every further one squares the size of coefficients without a normal
          // form
          JASIExpr jas = new JASIExpr(variables.asArgsList(), true);
          List<GenPolynomial<IExpr>> egcd = AlgebraicCoefficientGCD
              .extendedGCD(jas.expr2IExprJAS(poly1), jas.expr2IExprJAS(poly2), engine);
          if (egcd != null) {
            return F.list(jas.exprPoly2Expr(egcd.get(0)),
                F.list(jas.exprPoly2Expr(egcd.get(1)), jas.exprPoly2Expr(egcd.get(2))));
          }
        }
        ExprPolynomial[] result = null;
        if (isRationalCoefficientDomain(expr1) && isRationalCoefficientDomain(expr2)) {
          result = symbolicExtendedGCD(poly1, poly2, ring, engine);
        }
        if (result == null) {
          result = poly1.egcd(poly2);
        }
        if (result != null) {
          IASTAppendable list = F.ListAlloc(2);
          list.append(result[0].getExpr());
          IASTAppendable subList = F.ListAlloc(2);
          subList.append(overCommonDenominator(result[1], engine));
          subList.append(overCommonDenominator(result[2], engine));
          list.append(subList);
          return list;
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // LOGGER.debug("PolynomialExtendedGCD.evaluate() failed", rex);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr polynomialExtendedGCDModulus(IExpr expr1, IExpr expr2, IExpr modulus,
        IAST varList, EvalEngine engine) {
      // the arguments are held, and the modulus may be the value of a variable
      modulus = engine.evaluate(modulus);
      if (JASModular.isModpMessage(S.PolynomialExtendedGCD, modulus)) {
        return F.NIL;
      }
      try {
        return extendedGCDModulus(JASModular.of((IInteger) modulus, varList), expr1, expr2);
      } catch (ArithmeticException aex) {
        // LOGGER.log(engine.getLogLevel(), S.PolynomialExtendedGCD, aex);
      } catch (JASConversionException e) {
        // LOGGER.debug("PolynomialExtendedGCD.evaluate() failed", e);
      }
      return F.NIL;
    }

    /** <code>PolynomialExtendedGCD(p, q)</code> for polynomials in the same single variable. */
    private static @AllowNIL IExpr univariateExtendedGCD(IAST ast, IExpr[] options,
        EvalEngine engine) {
      final IExpr p = engine.evaluate(ast.arg1());
      final IExpr q = engine.evaluate(ast.arg2());
      final IExpr variables = engine.evaluate(F.Variables(F.list(p, q)));
      if (p.isList() || q.isList()) {
        // `1` is not a polynomial.
        return Errors.printMessage(S.PolynomialExtendedGCD, "poly", F.list(p.isList() ? p : q),
            engine);
      }
      if (!variables.isList1() || !p.isPolynomial((IAST) variables)
          || !q.isPolynomial((IAST) variables)) {
        // `1` and `2` are not univariate polynomials in the same variable.
        return Errors.printMessage(S.PolynomialExtendedGCD, "nuniv", F.list(p, q), engine);
      }
      return F.quaternary(S.PolynomialExtendedGCD, p, q, variables.first(),
          F.Rule(S.Modulus, options[MODULUS_OPTION]));
    }

    private static <C extends GcdRingElem<C> & Modular> IExpr extendedGCDModulus(JASModular<C> jas,
        IExpr expr1, IExpr expr2) throws JASConversionException {
      GenPolynomial<C> poly1 = jas.expr2JAS(expr1);
      GenPolynomial<C> poly2 = jas.expr2JAS(expr2);
      GenPolynomial<C>[] result = poly1.egcd(poly2);
      if (!result[0].isZERO()) {
        // the common divisor is monic, also if one of the polynomials is 0 for this modulus
        final C leading = result[0].leadingBaseCoefficient();
        if (!leading.isONE() && leading.isUnit()) {
          final C inverse = leading.inverse();
          for (int i = 0; i < 3; i++) {
            result[i] = result[i].multiply(inverse);
          }
        }
      }
      return F.List(jas.poly2Expr(result[0]),
          F.List(jas.poly2Expr(result[1]), jas.poly2Expr(result[2])));
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      if (argSize == 2) {
        return univariateExtendedGCD(ast, options, engine);
      }
      IAST variables = VariablesSet.getAlgebraicVariables(ast.arg3());
      if (variables.size() != 2) {
        // `1` is not a valid variable.
        return Errors.printMessage(ast.topHead(), "ivar", F.list(ast.arg3()), engine);
      }
      if (!variables.arg1().isSymbol()) {
        // the polynomials in an expression like f(y) are polynomials in a new symbol
        final IExpr variable = variables.arg1();
        final ISymbol dummy = F.Dummy("x");
        IAST polynomialGCD =
            originalAST.map(x -> F.subst(engine.evaluate(x), e -> e.equals(variable) ? dummy : F.NIL));
        IExpr result = engine.evaluate(polynomialGCD);
        return result.isList() ? F.subst(result, dummy, variable) : F.NIL;
      }
      IExpr expr1 = F.evalExpandAll(ast.arg1(), engine);
      IExpr expr2 = F.evalExpandAll(ast.arg2(), engine);
      if (notPolynomialMessage(ast, expr1, expr2, engine)) {
        return F.NIL;
      }

      if (!options[MODULUS_OPTION].isZero()) {
        return polynomialExtendedGCDModulus(expr1, expr2, options[MODULUS_OPTION], variables,
            engine);
      }
      try {
        IExpr variable = variables.get(1);
        // a nonzero constant is a unit: 1 == (1/c)*c + 0*p with the inverse at the constant, at the
        // first one if both are constants
        if (expr1.isFree(variable) && !expr1.isZero()) {
          return F.list(F.C1, F.list(F.Power(expr1, F.CN1), F.C0));
        }
        if (expr2.isFree(variable) && !expr2.isZero()) {
          return F.list(F.C1, F.list(F.C0, F.Power(expr2, F.CN1)));
        }
        if (!expr1.isPolynomial(variables) && !expr2.isPolynomial(variables)) {
          IASTAppendable list = F.ListAlloc(2);
          list.append(expr2);
          IASTAppendable subList = F.ListAlloc(2);
          subList.append(F.C0);
          subList.append(F.C1);
          list.append(subList);
          return list;
        }

        JASConvert<BigRational> jas = new JASConvert<BigRational>(variables, BigRational.ZERO);
        GenPolynomial<BigRational> poly1 = jas.expr2JAS(expr1, false);
        if (poly1 == null) {
          return polynomialExtendedExpr(expr1, expr2, variables, engine);
        }
        GenPolynomial<BigRational> poly2 = jas.expr2JAS(expr2, false);
        if (poly2 == null) {
          return polynomialExtendedExpr(expr1, expr2, variables, engine);
        }
        GenPolynomial<BigRational>[] result = poly1.egcd(poly2);
        if (!result[0].isZERO() && !result[0].leadingBaseCoefficient().isONE()) {
          // a zero argument returns the other one as it stands: make the gcd monic
          BigRational inverse = result[0].leadingBaseCoefficient().inverse();
          for (int i = 0; i < 3; i++) {
            result[i] = result[i].multiply(inverse);
          }
        }
        IASTAppendable list = F.ListAlloc(2);
        list.append(jas.rationalPoly2Expr(result[0], true));
        IASTAppendable subList = F.ListAlloc(2);
        subList.append(jas.rationalPoly2Expr(result[1], true));
        subList.append(jas.rationalPoly2Expr(result[2], true));
        list.append(subList);
        return list;
      } catch (JASConversionException e0) {
        return polynomialExtendedExpr(expr1, expr2, variables, engine);
      }

    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);

      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus};
      IExpr[] optionValues = new IExpr[] {F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
    }

  }

  /**
   * Without <code>Extension</code> an algebraic number in a coefficient is a generator of its own:
   * <code>PolynomialGCD(x^2-2, x-Sqrt(2))</code> is <code>1</code>,
   * <code>PolynomialLCM(x^2-2, x-Sqrt(2))</code> is <code>(-Sqrt(2)+x)*(-2+x^2)</code>, and
   * <code>PolynomialGCD((x+a*y)*(x+1), (x+a*y)*(x+2))</code> is <code>x+a*y</code> for
   * <code>a = AlgebraicNumber(Sqrt(2), {0,1})</code>. Each such number is replaced by a fresh
   * symbol, the function <code>PolynomialGCD</code> or <code>PolynomialLCM</code> of
   * <code>ast</code> is evaluated, and the numbers are put back.
   *
   * <p>
   * Radicals are generators only if some argument has none: when every argument has one, as in the
   * square-free part <code>PolynomialGCD(p, D(p,x))</code> which other functions compute, the
   * arithmetic of the coefficients is kept and <code>(x-Sqrt(2))^2</code> keeps its repeated
   * factor.
   *
   * @param radicals whether a radical like <code>Sqrt(2)</code> or <code>2^(1/3)</code> may be a
   *        generator too, besides an <code>AlgebraicNumber</code>
   * @return {@link F#NIL} if no argument has such a number
   */
  private static @AllowNIL IExpr withAlgebraicGenerators(IAST ast, int argSize, boolean radicals,
      EvalEngine engine) {
    if (radicals) {
      boolean everyArgument = true;
      for (int i = 1; i <= argSize && everyArgument; i++) {
        everyArgument = !ast.get(i).isFree(IExpr::isRationalRadical, true);
      }
      radicals = !everyArgument;
    }
    final boolean maskRadicals = radicals;
    final java.util.Map<IExpr, IExpr> generators = new java.util.HashMap<IExpr, IExpr>();
    IASTAppendable masked = F.ast(ast.topHead(), argSize);
    for (int i = 1; i <= argSize; i++) {
      masked.append(F.subst(ast.get(i), x -> {
        if (x.isAST(S.AlgebraicNumber, 3) || (maskRadicals && x.isRationalRadical())) {
          return generators.computeIfAbsent(x, k -> F.Dummy("algebraic" + generators.size()));
        }
        return F.NIL;
      }));
    }
    if (generators.isEmpty()) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(masked);
    if (result.isAST(ast.topHead())) {
      return F.NIL;
    }
    final java.util.Map<IExpr, IExpr> back = new java.util.HashMap<IExpr, IExpr>();
    generators.forEach((number, symbol) -> back.put(symbol, number));
    return engine.evaluate(F.subst(result, x -> {
      IExpr number = back.get(x);
      return number == null ? F.NIL : number;
    }));
  }

  /**
   * The call of <code>ast</code> for arguments which are polynomials in other expressions than
   * symbols: <code>E^(2*x)-1</code> and <code>E^x-1</code> are polynomials in <code>E^x</code>, and
   * their GCD is <code>-1+E^x</code>.
   *
   * @return {@link F#NIL} if the arguments are polynomials in symbols, or no generators are found
   */
  /**
   * <code>PolynomialGCD(p)</code> or <code>PolynomialLCM(p)</code>: the polynomial <code>p</code>
   * with the sign that the call for <code>p</code> and itself gives, so <code>-2*x</code> gives
   * <code>2*x</code> and <code>1-x</code> gives <code>-1+x</code>; a content like
   * <code>Sqrt(2)</code> or <code>I</code> is kept. With options the call for <code>p</code> and
   * itself is the result, normalized in the coefficient domain of the options.
   *
   * @param head <code>PolynomialGCD</code> or <code>PolynomialLCM</code>
   * @param originalAST the call with one polynomial and its options
   */
  private static IExpr singlePolynomial(IBuiltInSymbol head, IAST originalAST,
      EvalEngine engine) {
    IExpr p = originalAST.arg1();
    IASTAppendable call = F.ast(head, originalAST.argSize() + 1);
    call.append(p);
    call.appendArgs(originalAST);
    IExpr self = engine.evaluate(call);
    if (originalAST.argSize() > 1) {
      return self.isAST(head) ? p : self;
    }
    if (self.isAST(head) || self.isZero() || p.isZero()) {
      return p;
    }
    IExpr ratio = engine.evaluate(F.Cancel(F.Divide(self, p)));
    if (ratio.isRealResult() && ratio.isNegativeResult()) {
      return engine.evaluate(F.Negate(p));
    }
    return p;
  }

  private static @AllowNIL IExpr overGenerators(IAST ast, int argSize, EvalEngine engine) {
    return overGenerators(ast, argSize, false, engine);
  }

  /**
   * @param constants if constants like <code>Pi</code> are generators, so that the GCD of
   *        <code>Pi*x</code> and <code>Pi^2</code> is <code>Pi</code>
   */
  private static @AllowNIL IExpr overGenerators(IAST ast, int argSize, boolean constants,
      EvalEngine engine) {
    IAST arguments = ast.copyUntil(argSize + 1).setAtCopy(0, S.List);
    IAST symbols = new VariablesSet(arguments).getVarList();
    if ((arguments.forAll(x -> x.isPolynomial(symbols))
        && (!constants || arguments.isFree(x -> x.isRealConstant(), false)))
        || !arguments.isFree(x -> x.isInexactNumber(), false)) {
      return F.NIL;
    }
    try {
      // trigonometric functions are generators of their own: Cos(x)^2 stays a power of Cos(x), the
      // common factor of Sin(x)^2-Cos(x)^2 and Sin(x)-Cos(x) is lost in 1-2*Sin(x)^2; a call of a
      // function without definitions like f(x) is a generator as well
      java.util.Map<IExpr, IExpr> functions = new java.util.HashMap<IExpr, IExpr>();
      // a constant like Pi is a generator too, but it doesn't decide the sign of the result
      java.util.Map<IExpr, IExpr> constantGenerators = new java.util.HashMap<IExpr, IExpr>();
      IExpr withoutFunctions = arguments.replaceAll(x -> {
        if (constants && x.isRealConstant()) {
          return constantGenerators.computeIfAbsent(x, key -> F.Dummy());
        }
        if (x.isTrigFunction() || (x.isAST() && x.head().isSymbol()
            && !x.head().isBuiltInSymbol() && !x.isList())) {
          return functions.computeIfAbsent(x, key -> F.Dummy());
        }
        return F.NIL;
      }).orElse(arguments);
      PolynomialHomogenization substitutions = new PolynomialHomogenization(engine);
      IAST forward = substitutions.replaceForwardList((IAST) withoutFunctions);
      if (forward.isNIL() || (substitutions.size() == 0 && functions.isEmpty()
          && constantGenerators.isEmpty())) {
        return F.NIL;
      }
      IAST generators = new VariablesSet(forward).getVarList();
      if (!forward.forAll(x -> x.isPolynomial(generators))) {
        return F.NIL;
      }
      IASTMutable call = ast.copy();
      for (int i = 1; i <= argSize; i++) {
        call.set(i, forward.get(i));
      }
      IExpr result = engine.evaluate(call);
      if (result.isAST(ast.head())) {
        return F.NIL;
      }
      IExpr backward = substitutions.replaceBackward(result);
      for (java.util.Map.Entry<IExpr, IExpr> entry : functions.entrySet()) {
        backward = F.subst(backward, entry.getValue(), entry.getKey());
      }
      for (java.util.Map.Entry<IExpr, IExpr> entry : constantGenerators.entrySet()) {
        backward = F.subst(backward, entry.getValue(), entry.getKey());
      }
      backward = engine.evaluate(backward);
      if (backward.isPlus() && ast.isAST(S.PolynomialGCD) && !functions.isEmpty()) {
        // the leading term in the order of the functions is positive: Cos(x)-Sin(x)
        IASTAppendable order = F.ListAlloc(functions.size());
        functions.keySet().forEach(order::append);
        order.sortInplace(org.matheclipse.core.generic.Comparators.CANONICAL_COMPARATOR);
        if (AlgebraUtil.hasNegativeLeadingTerm((IAST) backward, order, engine)) {
          return engine.evaluate(F.Negate(backward));
        }
      } else if (backward.isPlus() && ast.isAST(S.PolynomialGCD) && !constantGenerators.isEmpty()) {
        // the leading term in the order of the variables is positive, as without the constants:
        // -Pi+x
        IASTAppendable order = F.ListAlloc(symbols.size() + constantGenerators.size());
        order.appendArgs(symbols);
        if (order.isEmpty()) {
          constantGenerators.keySet().forEach(order::append);
          order.sortInplace(org.matheclipse.core.generic.Comparators.CANONICAL_COMPARATOR);
        }
        if (AlgebraUtil.hasNegativeLeadingTerm((IAST) backward, order, engine)) {
          return engine.evaluate(F.Negate(backward));
        }
      }
      return backward;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /** Test if <code>expr</code> is free of the variables ofthe polynomial arguments of ast. */
  private static boolean isConstantIn(IExpr expr, IAST ast, int argSize) {
    VariablesSet eVar = new VariablesSet();
    for (int i = 1; i <= argSize; i++) {
      eVar.addVarList(ast.get(i));
    }
    return eVar.getVarList().forAll(v -> expr.isFree(v));
  }

  /**
   * A radical of a positive rational number, <code>Sqrt(2)</code> or <code>3^(-1/3)</code>, but not
   * <code>(-1)^(1/3)</code>.
   */
  private static boolean isPositiveRadical(IExpr x) {
    return x.isRationalRadical() && x.base().isPositive();
  }

  /**
   * Choose between the result with algebraic numbers as generators (see
   * {@link #withAlgebraicGenerators(IAST, int, boolean, EvalEngine)}) and the one computed over
   * their coefficient domain. They differ when that computation used <code>Sqrt(2)^2 == 2</code>;
   * if they only differ by a constant factor the form of <code>result</code> is kept.
   *
   * @return <code>result</code> if <code>generatorResult</code> is {@link F#NIL} or differs from it
   *         by a factor free of <code>variables</code>, <code>generatorResult</code> otherwise
   */
  private static IExpr preferredForm(IExpr generatorResult, IExpr result, IAST variables,
      EvalEngine engine) {
    if (generatorResult.isNIL() || result.isNIL()) {
      return result.isPresent() ? result : generatorResult;
    }
    IExpr ratio = engine.evaluate(F.Together(F.Divide(generatorResult, result)));
    return variables.exists(v -> !ratio.isFree(v)) ? generatorResult : result;
  }

  /**
   *
   *
   * <h2>PolynomialGCD</h2>
   *
   * <pre>
   * <code>PolynomialGCD(p, q)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the GCD ('greatest common divisor') of the polynomials <code>p</code> and <code>q
   * </code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>PolynomialGCD(p, q, Modulus -&gt; prime)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the GCD ('greatest common divisor') of the polynomials <code>p</code> and <code>q
   * </code> modulus the <code>prime</code> integer.
   *
   * </blockquote>
   */
  private static class PolynomialGCD extends AbstractFunctionOptionEvaluator {

    private static @AllowNIL IExpr polynomialGCD(IAST ast, int argSize, VariablesSet eVar,
        EvalEngine engine) {
      try {
        // CPD-OFF PolynomialGCD and PolynomialLCM fold their arguments with different operations
        ArrayList<GenPolynomial<BigRational>> polyList = new ArrayList<>();
        IASTAppendable exprList = F.TimesAlloc(4);
        JASConvert<BigRational> jas =
            new JASConvert<BigRational>(eVar.getVarList(), BigRational.ZERO).longExponents();
        for (int i = 1; i <= argSize; i++) {
          GenPolynomial<BigRational> temp =
              rationalPolynomial(jas, F.evalExpandAll(ast.get(i), engine));
          // CPD-ON
          if (temp != null) {
            polyList.add(temp);
          } else {
            exprList.append(ast.get(i));
          }
        }
        if (polyList.size() > 0) {
          IExpr polyExpr;
          if (polyList.size() == 1) {
            polyExpr = jas.rationalPoly2Expr(polyList.get(0), false);
          } else {
            GreatestCommonDivisorAbstract<BigRational> factory =
                GCDFactory.getImplementation(BigRational.ZERO);
            GenPolynomial<BigRational> poly = polyList.get(0);
            for (int i = 1; i < polyList.size(); i++) {
              GenPolynomial<BigRational> temp = polyList.get(i);
              poly = poly.isZERO() || temp.isZERO() ? factory.gcd(poly, temp)
                  : integerGCD(jas, poly, temp, engine);
            }
            polyExpr = jas.rationalPoly2Expr(poly, false);
            if (exprList.argSize() == 0) {
              return polyExpr;
            }
          }
          exprList.append(polyExpr);
        }
        if (exprList.argSize() > 1) {
          for (GenPolynomial<BigRational> poly : polyList) {
            checkDenseDegree(poly);
          }
          return polynomialGCDExpr(exprList, eVar, engine);
        }
      } catch (ClassCastException | JASConversionException e) {
        // LOGGER.debug("PolynomialGCD.evaluate() failed", e);
        IExpr result = polynomialGCDExpr(ast, eVar, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      return F.NIL;
    }

    /**
     * The GCD of two polynomials with rational coefficients, not zero: the GCD of the contents
     * times the GCD of the primitive parts over the integers. The modular algorithms for the
     * integers avoid the large coefficients of the remainder sequences over the rational numbers.
     *
     * @throws ArithmeticException if a degree is too large for the GCD algorithms
     */
    @SuppressWarnings("unchecked")
    private static GenPolynomial<BigRational> integerGCD(JASConvert<BigRational> jas,
        GenPolynomial<BigRational> p, GenPolynomial<BigRational> q, EvalEngine engine) {
      Object[] terms1 = jas.factorTerms(p);
      Object[] terms2 = jas.factorTerms(q);
      GenPolynomial<edu.jas.arith.BigInteger> primitive1 =
          (GenPolynomial<edu.jas.arith.BigInteger>) terms1[2];
      GenPolynomial<edu.jas.arith.BigInteger> primitive2 =
          (GenPolynomial<edu.jas.arith.BigInteger>) terms2[2];
      GenPolynomial<edu.jas.arith.BigInteger> gcd =
          p.ring.nvar == 1 ? UnivariateModularGCD.gcd(primitive1, primitive2, engine) : null;
      if (gcd == null) {
        checkDenseDegree(p);
        checkDenseDegree(q);
        gcd = GCDFactory.getImplementation(edu.jas.arith.BigInteger.ONE)
            .gcd(primitive1, primitive2).abs();
      }
      java.math.BigInteger numerator =
          ((java.math.BigInteger) terms1[0]).gcd((java.math.BigInteger) terms2[0]);
      java.math.BigInteger lcm1 = (java.math.BigInteger) terms1[1];
      java.math.BigInteger lcm2 = (java.math.BigInteger) terms2[1];
      java.math.BigInteger denominator = lcm1.multiply(lcm2.divide(lcm1.gcd(lcm2)));
      return PolyUtil.<BigRational>fromIntegerCoefficients(p.ring, gcd)
          .multiply(new BigRational(new edu.jas.arith.BigInteger(numerator),
              new edu.jas.arith.BigInteger(denominator)));
    }

    private static @AllowNIL IExpr polynomialGCDExpr(final IAST ast, VariablesSet eVar, EvalEngine engine) {
      IExpr expr;
      try {
        if (eVar.size() == 0) {
          return F.NIL;
        }
        IAST vars = eVar.getVarList();
        expr = F.evalExpandAll(ast.arg1(), engine);

        ExprPolynomialRing ring = new ExprPolynomialRing(vars);
        ExprPolynomial p1 = ring.create(expr);
        ExprPolynomial p2;
        for (int i = 2; i < ast.size(); i++) {
          expr = F.evalExpandAll(ast.get(i), engine);
          p2 = ring.create(expr);
          p1 = p1.gcd(p2);
        }
        IExpr gcd = p1.getExpr();
        // the coefficients of the gcd are products of the coefficients: with radicals and I they
        // may expand to a number, like (I+I*Sqrt(3))*(-1/2+Sqrt(3)/2) to I
        IExpr expanded = engine.evaluate(F.ExpandAll(gcd));
        return expanded.leafCount() < gcd.leafCount() ? expanded : gcd;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // LOGGER.debug("PolynomialGCD.evaluate() failed", rex);
      }
      return F.NIL;
    }

    /** The largest total multiplicity of the exposed factors of an argument which is used. */
    private static final int MAX_EXPOSED_MULTIPLICITY = 64;

    /**
     * The GCD of univariate polynomials with rational coefficients, some of which are products or
     * powers, keeps the factors exposed in the arguments: <code>PolynomialGCD((x+2)^3*(x-3),
     * (x+2)^2*x)</code> is <code>(2+x)^2</code> and not <code>4+4*x+x^2</code>. The GCD of a
     * product <code>f*r</code> with <code>q</code> is <code>g*PolynomialGCD(r, q/g)</code> with
     * <code>g == PolynomialGCD(f, q)</code>, and dividing <code>q</code> by <code>g</code> counts
     * a repeated factor only as often as it divides <code>q</code>. Expanded arguments keep the
     * expanded GCD.
     *
     * @return {@link F#NIL} if no argument has an exposed factor or the arguments are no such
     *         polynomials
     */
    private static @AllowNIL IExpr exposedFactorsGCD(IAST ast, int argSize, EvalEngine engine) {
      boolean exposed = false;
      for (int i = 1; i <= argSize; i++) {
        IExpr arg = ast.get(i);
        if (arg.isList() || !arg.isFree(x -> x.isInexactNumber(), false)) {
          return F.NIL;
        }
        long multiplicity = exposedMultiplicity(arg);
        if (multiplicity > MAX_EXPOSED_MULTIPLICITY) {
          // (1+x)^2000 isn't expanded here
          return F.NIL;
        }
        exposed |= multiplicity > 0;
      }
      if (!exposed) {
        return F.NIL;
      }
      VariablesSet variableSet = new VariablesSet();
      variableSet.addVarList(ast, 1);
      IAST variables = variableSet.getVarList();
      if (variables.argSize() != 1) {
        return F.NIL;
      }
      IExpr x = variables.arg1();
      IASTAppendable expanded = F.ast(S.PolynomialGCD, argSize);
      for (int i = 1; i <= argSize; i++) {
        IExpr arg = ast.get(i);
        if (!arg.isPolynomial(variables)) {
          return F.NIL;
        }
        IExpr expandedArg = F.evalExpandAll(arg, engine);
        IExpr coefficients = engine.evaluate(F.CoefficientList(expandedArg, x));
        if (!coefficients.isList() || !((IAST) coefficients).forAll(c -> c.isRational())) {
          return F.NIL;
        }
        expanded.append(expandedArg);
      }
      IExpr expandedGCD = engine.evaluate(expanded);
      if (expandedGCD.isAST(S.PolynomialGCD)) {
        return F.NIL;
      }
      IExpr gcd = ast.arg1();
      for (int i = 2; i <= argSize; i++) {
        gcd = exposedGCD(gcd, ast.get(i), x, engine);
        if (gcd.isNIL()) {
          return F.NIL;
        }
      }
      // the factored form has to be the GCD the expanded arguments give, sign and content included
      return F.evalExpandAll(gcd, engine).equals(expandedGCD) ? gcd : F.NIL;
    }

    /**
     * The GCD of the polynomials <code>p</code> and <code>q</code> in <code>x</code>, with the
     * exposed factors of <code>p</code> - or of <code>q</code> if <code>p</code> has none -
     * taken one at a time.
     *
     * @return {@link F#NIL} if a division by a common factor isn't exact
     */
    private static @AllowNIL IExpr exposedGCD(IExpr p, IExpr q, IExpr x, EvalEngine engine) {
      engine.checkTimeLimit();
      IAST factors = exposedFactors(p);
      IExpr remaining = q;
      if (factors.isNIL()) {
        factors = exposedFactors(q);
        remaining = p;
      }
      if (factors.isNIL()) {
        return engine.evaluate(F.PolynomialGCD(p, q));
      }
      IASTAppendable common = F.TimesAlloc(factors.argSize());
      for (IExpr pair : factors) {
        int multiplicity = pair.second().toIntDefault();
        for (int j = 0; j < multiplicity; j++) {
          IExpr part = exposedGCD(pair.first(), remaining, x, engine);
          if (part.isNIL()) {
            return F.NIL;
          }
          if (part.isOne()) {
            break;
          }
          IExpr quotientRemainder =
              engine.evaluate(F.PolynomialQuotientRemainder(remaining, part, x));
          if (!quotientRemainder.isList2() || !quotientRemainder.second().isZero()) {
            return F.NIL;
          }
          remaining = quotientRemainder.first();
          common.append(part);
        }
      }
      return engine.evaluate(common.oneIdentity1());
    }

    /**
     * The total multiplicity of the factors of a product or of a power with a positive integer
     * exponent, if one of the factors is a sum.
     *
     * @return <code>0</code> if <code>p</code> is no such product or power; a monomial like
     *         <code>8*x^2</code> is its own expanded form
     */
    private static long exposedMultiplicity(IExpr p) {
      if (!p.isTimes() && !isPositiveIntegerPower(p)) {
        return 0;
      }
      IAST product = p.isTimes() ? (IAST) p : F.list(p);
      long total = 0;
      boolean sum = false;
      for (IExpr factor : product) {
        if (isPositiveIntegerPower(factor)) {
          int n = factor.exponent().toIntDefault();
          if (n <= 0) {
            return Long.MAX_VALUE;
          }
          total += n;
          sum |= factor.base().isPlus();
        } else {
          total++;
          sum |= factor.isPlus();
        }
      }
      return sum ? total : 0;
    }

    /**
     * The factors of a product or a power with a positive integer exponent as pairs
     * <code>{factor, multiplicity}</code>.
     *
     * @return {@link F#NIL} if <code>p</code> is no such product or power with a sum among its
     *         factors, or the multiplicities add up to more than {@link #MAX_EXPOSED_MULTIPLICITY}
     */
    private static IAST exposedFactors(IExpr p) {
      long multiplicity = exposedMultiplicity(p);
      if (multiplicity <= 0 || multiplicity > MAX_EXPOSED_MULTIPLICITY) {
        return F.NIL;
      }
      IAST product = p.isTimes() ? (IAST) p : F.list(p);
      IASTAppendable factors = F.ListAlloc(product.argSize());
      for (IExpr factor : product) {
        if (isPositiveIntegerPower(factor)) {
          factors.append(F.list(factor.base(), factor.exponent()));
        } else {
          factors.append(F.list(factor, F.C1));
        }
      }
      return factors;
    }

    private static boolean isPositiveIntegerPower(IExpr p) {
      return p.isPower() && p.exponent().isInteger() && p.exponent().isPositive()
          && !p.base().isNumber();
    }

    /** A list argument is threaded over by the other paths. */
    private static boolean hasListArgument(IAST ast, int argSize) {
      for (int i = 1; i <= argSize; i++) {
        if (ast.get(i).isList()) {
          return true;
        }
      }
      return false;
    }

    /**
     * The GCD of polynomials with inexact coefficients: the coefficients are rationalized, the
     * exact GCD is taken, made monic in its leading monomial - lexicographic, the last variable
     * highest - and given back with machine coefficients.
     * <code>PolynomialGCD(x+1.5*y, x^2+1.5*x*y)</code> is <code>0.666667*x+1.0*y</code>, and a
     * coefficient without a rational form leaves the constant <code>1.0</code>.
     *
     * @return {@link F#NIL} if no argument has an inexact number
     */
    private static @AllowNIL IExpr inexactGCD(IAST ast, int argSize, EvalEngine engine) {
      boolean inexact = false;
      for (int i = 1; i <= argSize; i++) {
        if (!ast.get(i).isFree(x -> x.isInexactNumber(), false)) {
          inexact = true;
          break;
        }
      }
      if (!inexact) {
        return F.NIL;
      }
      // only polynomials have a GCD; anything else is left to report "not a polynomial"
      VariablesSet variableSet = new VariablesSet();
      variableSet.addVarList(ast, 1);
      IAST variableList = variableSet.getVarList();
      for (int i = 1; i <= argSize; i++) {
        if (!ast.get(i).isPolynomial(variableList)) {
          return F.NIL;
        }
      }
      // the options of the call - Extension, say - carry over to the exact GCD
      IASTMutable exact = ast.copy();
      for (int i = 1; i <= argSize; i++) {
        // a coefficient without a rational form is an expected outcome, not the user's message
        IExpr rationalized = engine.evalQuiet(F.Rationalize(ast.get(i)));
        if (!rationalized.isFree(x -> x.isInexactNumber(), false)) {
          // a coefficient like 1.2345678 is no small fraction: the simplest one within its
          // precision
          rationalized = engine.evalQuiet(F.Rationalize(ast.get(i), F.C0));
        }
        if (!rationalized.isFree(x -> x.isInexactNumber(), false)) {
          return F.CD1;
        }
        exact.set(i, rationalized);
      }
      IExpr gcd = engine.evaluate(exact);
      if (gcd.isAST(S.PolynomialGCD)) {
        return F.NIL;
      }
      IAST variables = new VariablesSet(gcd).getVarList();
      if (variables.argSize() == 0) {
        return F.CD1;
      }
      IAST reversed = variables.reverse(F.NIL);
      IExpr rules = engine.evaluate(F.CoefficientRules(gcd, reversed));
      if (!rules.isList() || rules.argSize() == 0 || !rules.first().isRuleAST()) {
        return F.NIL;
      }
      IExpr leadingCoefficient = rules.first().second();
      return numericPolynomial((IAST) rules, reversed, leadingCoefficient, ast, engine);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {

      if (argSize == 0) {
        return F.NIL;
      }
      IExpr withStrings = AlgebraUtil.evaluateWithStringGenerators(originalAST, engine);
      if (withStrings.isPresent()) {
        return withStrings;
      }
      if (argSize >= 2 && options[MODULUS_OPTION].isZero() && options[1] == S.None) {
        IExpr result = exposedFactorsGCD(ast, argSize, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      if (argSize >= 2 && options[1] == S.Automatic) {
        // Extension -> Automatic: the GCD over the number field of the algebraic numbers in the
        // coefficients, Root objects included
        IExpr result = extensionGCD(ast, argSize, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      IExpr generatorGCD = F.NIL;
      if (argSize >= 2 && options[MODULUS_OPTION].isZero() && !hasListArgument(ast, argSize)) {
        IExpr result = inexactGCD(ast, argSize, engine);
        if (result.isPresent()) {
          return result;
        }
        if (options[1] != S.Automatic) {
          result = withAlgebraicGenerators(ast, argSize, options[1] == S.None, engine);
          if (result.isPresent()) {
            if (options[1] != S.None || isConstantIn(result, ast, argSize)) {
              // a constant GCD is 1 up to a unit whatever the coefficient domain computes
              return result;
            }
            generatorGCD = result;
          }
        }
        result = overGenerators(ast, argSize, true, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      if (checkPolyStruct(ast, engine)) {
        if (argSize == 1) {
          return singlePolynomial(S.PolynomialGCD, originalAST, engine);
        }
        VariablesSet eVar = new VariablesSet();
        eVar.addVarList(ast, 1);
        if (!options[MODULUS_OPTION].isZero()) {
          return gcdWithOption(ast, argSize, eVar.getVarList(), options[MODULUS_OPTION], engine);
        }

        IExpr result;
        try {
          result = polynomialGCD(ast, argSize, eVar, engine);
        } catch (ArithmeticException ae) {
          // a degree too large for the GCD algorithms, or an exponent beyond long
          return generatorGCD;
        }
        if (result.isNIL()) {
          IAST list = ast.setAtCopy(0, S.List, argSize + 1);
          Optional<IExpr[]> commonFactors = AlgebraUtil.findCommonFactors(list, false);
          result = commonFactors.isPresent() ? commonFactors.get()[0] : F.C1;
        }
        return preferredForm(generatorGCD, result, eVar.getVarList(), engine);
      }
      return generatorGCD;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    /**
     * The GCD over the number field generated by the radicals, <code>AlgebraicNumber</code> and
     * <code>Root</code> objects in the coefficients - see {@link AlgebraicCoefficientGCD#gcd}.
     */
    private static @AllowNIL IExpr extensionGCD(IAST ast, int argSize, EvalEngine engine) {
      try {
        VariablesSet eVar = new VariablesSet();
        for (int i = 1; i <= argSize; i++) {
          // the slots and parameters of a Root object's function are not variables
          eVar.addVarList(ast.get(i)
              .replaceAll(x -> x.isAST(S.Root) || x.isAST(S.AlgebraicNumber) ? F.C1 : F.NIL)
              .orElse(ast.get(i)));
        }
        if (eVar.size() == 0) {
          return F.NIL;
        }
        IAST vars = eVar.getVarList();
        ExprPolynomialRing ring = new ExprPolynomialRing(vars);
        JASIExpr jas = new JASIExpr(vars.asArgsList(), true);
        GenPolynomial<IExpr> gcd = null;
        for (int i = 1; i <= argSize; i++) {
          GenPolynomial<IExpr> p =
              jas.expr2IExprJAS(ring.create(F.evalExpandAll(ast.get(i), engine)));
          if (gcd == null) {
            gcd = p;
          } else {
            gcd = AlgebraicCoefficientGCD.gcd(gcd, p, engine);
            if (gcd == null) {
              return F.NIL;
            }
          }
        }
        return engine.evaluate(jas.exprPoly2Expr(gcd));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return F.NIL;
    }

    private @AllowNIL IExpr gcdWithOption(final IAST ast, int argSize, IAST variables, IExpr option,
        final EvalEngine engine) {
      if (JASModular.isModpMessage(S.PolynomialGCD, option)) {
        return F.NIL;
      }
      try {
        return polynomialGCDModulus(JASModular.of((IInteger) option, variables), ast, argSize);
      } catch (JASConversionException e) {
        // LOGGER.debug("PolynomialGCD.modulusGCD() failed", e);
      } catch (ArithmeticException aex) {
        // a coefficient whose denominator is a multiple of the modulus
      }
      return F.NIL;
    }

    /**
     * An upper bound of the total degree of the polynomial <code>expr</code>, without expanding
     * it.
     */
    private static double degreeBound(IExpr expr) {
      if (expr.isPlus()) {
        double max = 0.0;
        for (IExpr arg : (IAST) expr) {
          max = Math.max(max, degreeBound(arg));
        }
        return max;
      }
      if (expr.isTimes()) {
        double sum = 0.0;
        for (IExpr arg : (IAST) expr) {
          sum += degreeBound(arg);
        }
        return sum;
      }
      if (expr.isPower()) {
        return degreeBound(expr.base()) * expr.exponent().evalfNaN();
      }
      return expr.isNumber() ? 0.0 : 1.0;
    }

    /**
     * The GCD over <code>GF(p)</code>. The arguments aren't expanded over the integers: in one
     * variable the argument of the smallest degree comes first, and every further argument is
     * converted modulo the GCD so far, <code>gcd(a^k, b) = gcd(a^k mod b, b)</code>, which takes its
     * powers by repeated squaring.
     */
    private static <C extends GcdRingElem<C> & Modular> IExpr polynomialGCDModulus(
        JASModular<C> jas, final IAST ast, int argSize) throws JASConversionException {
      boolean univariate = jas.getPolynomialRingFactory().nvar == 1;
      java.util.List<IExpr> args = new ArrayList<IExpr>(argSize);
      for (int i = 1; i <= argSize; i++) {
        args.add(ast.get(i));
      }
      args.sort(java.util.Comparator.comparingDouble(PolynomialGCD::degreeBound));
      GreatestCommonDivisorAbstract<C> factory = jas.gcd();
      GenPolynomial<C> poly = null;
      for (IExpr arg : args) {
        if (poly == null) {
          poly = jas.expr2JAS(arg);
        } else {
          poly = factory.gcd(poly, jas.expr2JAS(arg, univariate ? poly : null));
        }
      }
      // monic and multiplied out, with the residues as coefficients
      return jas.poly2Expr(poly.isZERO() ? poly : poly.monic());
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus, S.Extension};
      IExpr[] optionValues = new IExpr[] {F.C0, S.None};
      setOptions(newSymbol, optionKeys, optionValues);
    }
  }

  /**
   * The polynomial of the given coefficient rules, divided by <code>divisor</code>, with inexact
   * numbers for the coefficients and not for the exponents: <code>x^2.0</code> is no polynomial.
   *
   * @param rules a list of rules <code>{e1, e2, ...} -> c</code>
   * @param input the polynomials whose lowest precision the coefficients get
   */
  private static IExpr numericPolynomial(IAST rules, IAST variables, IExpr divisor, IExpr input,
      EvalEngine engine) {
    final long precision = lowestPrecision(input);
    final IASTAppendable sum = F.PlusAlloc(rules.argSize());
    for (IExpr rule : rules) {
      final IAST exponents = (IAST) rule.first();
      final IASTAppendable term = F.TimesAlloc(exponents.size());
      final IExpr coefficient = F.Divide(rule.second(), divisor);
      term.append(precision > ParserConfig.MACHINE_PRECISION ? engine.evalN(coefficient, precision)
          : engine.evalN(coefficient));
      for (int i = 1; i < exponents.size(); i++) {
        term.append(F.Power(variables.get(i), exponents.get(i)));
      }
      sum.append(term);
    }
    return engine.evaluate(sum);
  }

  /** The lowest precision of the inexact numbers in <code>expr</code>. */
  private static long lowestPrecision(IExpr expr) {
    final long[] precision = {Long.MAX_VALUE};
    expr.isFree(x -> {
      if (x.isInexactNumber()) {
        precision[0] = Math.min(precision[0],
            x.isMachineNumber() ? ParserConfig.MACHINE_PRECISION : x.determinePrecision(false));
      }
      return false;
    }, false);
    return precision[0] == Long.MAX_VALUE ? ParserConfig.MACHINE_PRECISION : precision[0];
  }

  /**
   *
   *
   * <h2>PolynomialLCM</h2>
   *
   * <pre>
   * <code>PolynomialLCM(p, q)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the LCM ('least common multiple') of the polynomials <code>p</code> and <code>q
   * </code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>PolynomialLCM(p, q, Modulus -&gt; prime)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the LCM ('least common multiple') of the polynomials <code>p</code> and <code>q
   * </code> modulus the <code>prime</code> integer.
   *
   * </blockquote>
   *
   * <p>
   * The result is the last argument times the cofactor which completes it to the least common
   * multiple, so that the divisibility of the arguments stays visible. Use <code>Expand</code> to
   * get the multiplied out polynomial.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PolynomialLCM(x^2 + 7*x + 6, x^2-5*x-6)
   * (6+x)*(-6-5*x+x^2)
   *
   * &gt;&gt; Expand(PolynomialLCM(x^2 + 7*x + 6, x^2-5*x-6))
   * -36-36*x+x^2+x^3
   * </pre>
   *
   * <p>
   * An argument which already divides all the others has the cofactor <code>1</code>:
   *
   * <pre>
   * &gt;&gt; PolynomialLCM(x - 1, x^2 - 1)
   * -1+x^2
   * </pre>
   *
   * <p>
   * Modulo a prime the arguments keep their leading coefficients, the result is not normalized to a
   * monic polynomial:
   *
   * <pre>
   * &gt;&gt; PolynomialLCM(2*x^2 + 2, x + 1, Modulus -&gt; 5)
   * (1+x)*(2+2*x^2)
   * </pre>
   */
  private static class PolynomialLCM extends AbstractFunctionOptionEvaluator {

    private static @AllowNIL IExpr polynomialLCM(IAST ast, int argSize, VariablesSet eVar,
        EvalEngine engine) {
      try {
        boolean evaled = false;
        IExpr lcm = F.C1;
        boolean negative = false;
        // CPD-OFF PolynomialGCD and PolynomialLCM fold their arguments with different operations
        ArrayList<GenPolynomial<edu.jas.arith.BigInteger>> polyList = new ArrayList<>();
        IASTAppendable exprList = F.TimesAlloc(4);
        JASConvert<BigRational> jas =
            new JASConvert<BigRational>(eVar.getVarList(), BigRational.ZERO).longExponents();
        for (int i = 1; i <= argSize; i++) {
          GenPolynomial<BigRational> temp =
              rationalPolynomial(jas, F.evalExpandAll(ast.get(i), engine));
          // CPD-ON
          if (temp != null) {
            Object[] objects = jas.factorTerms(temp);
            GenPolynomial<edu.jas.arith.BigInteger> intPoly =
                (GenPolynomial<edu.jas.arith.BigInteger>) objects[2];
            java.math.BigInteger intGCD = (java.math.BigInteger) objects[0];
            java.math.BigInteger intLCM = (java.math.BigInteger) objects[1];
            if (!intGCD.equals(java.math.BigInteger.ONE)
                || !intLCM.equals(java.math.BigInteger.ONE)) {
              lcm = lcm.lcm(F.QQ(intGCD, intLCM));
              // the sign of the LCM is the product of the signs
              negative ^= intGCD.signum() < 0;
              evaled = true;
            }
            polyList.add(intPoly);
          } else {
            exprList.append(ast.get(i));
          }
        }
        if (polyList.size() > 0) {
          IExpr polyExpr;
          if (polyList.size() == 1) {
            polyExpr = jas.integerPoly2Expr(polyList.get(0));
          } else {
            GenPolynomial<edu.jas.arith.BigInteger> gcd;
            GreatestCommonDivisorAbstract<edu.jas.arith.BigInteger> factory =
                GCDFactory.getImplementation(edu.jas.arith.BigInteger.ZERO);

            GenPolynomial<edu.jas.arith.BigInteger> poly = polyList.get(0);
            for (int i = 1; i < polyList.size(); i++) {
              GenPolynomial<edu.jas.arith.BigInteger> temp = polyList.get(i);
              gcd = UnivariateModularGCD.gcd(poly, temp, engine);
              if (gcd == null) {
                checkDenseDegree(poly);
                checkDenseDegree(temp);
                gcd = factory.gcd(poly, temp);
                poly = factory.lcm(poly, temp);
              } else {
                poly = UnivariateModularGCD.lcm(poly, temp, gcd, engine);
              }
              if (!gcd.isONE()) {
                evaled = true;
              }
            }
            polyExpr = jas.integerPoly2Expr(poly);
          }

          if (negative) {
            lcm = lcm.negate();
          }
          if (!lcm.isOne()) {
            polyExpr = F.Times(lcm, polyExpr);
          }
          if (exprList.argSize() == 0) {
            if (!evaled) {
              return ast.setAtCopy(0, S.Times, argSize + 1);
            }
            IExpr lastFactored = timesLastArgument(polyExpr,
                F.evalExpandAll(ast.get(argSize), engine), eVar.getVarList());
            if (lastFactored.isPresent()) {
              return lastFactored;
            }
            return polyExpr;
          }
          exprList.append(polyExpr);
        }
        if (exprList.argSize() > 1) {
          for (GenPolynomial<edu.jas.arith.BigInteger> poly : polyList) {
            checkDenseDegree(poly);
          }
          IExpr result = polynomialLCMExpr(exprList, exprList.argSize(), eVar, engine);
          if (result.isPresent()) {
            return result;
          }
          return ast.setAtCopy(0, S.Times, argSize + 1);
        }
      } catch (ClassCastException | JASConversionException e) {
        // LOGGER.debug("PolynomialLCM.evaluate() failed", e);
        IExpr result = polynomialLCMExpr(ast, argSize, eVar, engine);
        if (result.isPresent()) {
          return result;
        }
      } catch (ArithmeticException ae) {
        // a degree too large for the GCD algorithms, or an exponent beyond long
        return F.NIL;
      }
      return ast.setAtCopy(0, S.Times, argSize + 1);
    }

    /**
     * Present the least common multiple as the product of the last polynomial argument and the
     * cofactor which completes it, rather than as a single expanded polynomial.
     *
     * <p>
     * <code>PolynomialLCM(x^2-1, x-1)</code> returns <code>(-1+x)*(1+x)</code> instead of
     * <code>-1+x^2</code>, which keeps visible how much the last argument had to be extended by.
     * Arguments which already divide the others contribute a cofactor of <code>1</code>, so
     * <code>PolynomialLCM(x-1, x^2-1)</code> stays the plain <code>-1+x^2</code>.
     *
     * @param lcmExpr the expanded least common multiple
     * @param lastArg the last polynomial argument
     * @param varList the variables of the polynomials
     * @return <code>Times(lcmExpr/lastArg, lastArg)</code>, or {@link F#NIL} if the quotient is
     *         <code>1</code> or cannot be determined
     */
    private static @AllowNIL IExpr timesLastArgument(IExpr lcmExpr, IExpr lastArg, IAST varList) {
      if (varList.argSize() == 0 || lastArg.isNumber()) {
        // a numeric last argument would only distribute back into the polynomial
        return F.NIL;
      }
      try {
        JASConvert<BigRational> jas = new JASConvert<BigRational>(varList, BigRational.ZERO);
        GenPolynomial<BigRational> lcmPoly = jas.expr2JAS(lcmExpr, false);
        GenPolynomial<BigRational> lastPoly = jas.expr2JAS(lastArg, false);
        if (lcmPoly == null || lastPoly == null || lastPoly.isZERO()) {
          return F.NIL;
        }
        GenPolynomial<BigRational>[] quotientRemainder = lcmPoly.quotientRemainder(lastPoly);
        if (quotientRemainder == null || !quotientRemainder[1].isZERO()
            || quotientRemainder[0].isONE()) {
          return F.NIL;
        }
        return F.Times(jas.rationalPoly2Expr(quotientRemainder[0], false), lastArg);
      } catch (ClassCastException | JASConversionException e) {
        return F.NIL;
      }
    }

    /**
     * The LCM of more than two arguments whose later arguments have no common factor with the LCM
     * of the ones before: the factors stay as they are, <code>PolynomialLCM(x^2-1, x-1, x+2)</code>
     * is <code>(-1+x)*(1+x)*(2+x)</code>.
     *
     * @return {@link F#NIL} if there aren't that many arguments, or a later one has a common factor
     */
    private static @AllowNIL IExpr productOfCoprimeLCMs(IAST ast, int argSize, EvalEngine engine) {
      if (argSize < 3) {
        return F.NIL;
      }
      IExpr product = engine.evaluate(F.binaryAST2(S.PolynomialLCM, ast.arg1(), ast.arg2()));
      for (int i = 3; i <= argSize; i++) {
        if (product.isAST(S.PolynomialLCM)
            || !engine.evaluate(F.PolynomialGCD(engine.evaluate(F.Expand(product)), ast.get(i)))
                .isOne()) {
          return F.NIL;
        }
        product = engine.evaluate(F.Times(product, ast.get(i)));
      }
      return product;
    }

    private static @AllowNIL IExpr polynomialLCMExpr(final IAST ast, int argSize, VariablesSet eVar,
        EvalEngine engine) {
      IExpr result = polynomialLCMExprPoly(ast, argSize, eVar, engine);
      if (result.isPresent()) {
        return result;
      }
      IAST list = ast.setAtCopy(0, S.List);
      Optional<IExpr[]> commonFactors = AlgebraUtil.findCommonFactors(list, true);
      if (commonFactors.isPresent()) {
        return F.Times(commonFactors.get()[0],
            ((IAST) commonFactors.get()[1]).setAtCopy(0, S.Times, argSize + 1));
      }
      return F.NIL;
    }

    /**
     * Least common multiple over {@link ExprPolynomial}, for arguments whose coefficients the
     * conversion to a JAS polynomial does not accept - <code>Sqrt(2)</code> or <code>Pi</code> for
     * example.
     *
     * <p>
     * Folds with <code>lcm(a, b) == (a / gcd(a, b)) * b</code> and keeps the last two factors
     * apart, exactly as {@link #polynomialLCMModulus(IAST, int, IExpr, IAST)} does.
     *
     * <p>
     * {@link ExprPolynomial#gcd(ExprPolynomial)} normalizes to a leading coefficient of
     * <code>1</code>, so a coefficient factor which both arguments carry is not part of the
     * greatest common divisor and the fold would count it twice - <code>PolynomialLCM(Sqrt(2)*x,
     * Sqrt(2)*x)</code> would become <code>2*x</code>. That is exactly the case of a constant
     * cofactor, which is handled separately below.
     *
     * @return {@link F#NIL} if an argument is not a polynomial over the variables of
     *         <code>eVar</code>, or if an intermediate division is not exact. The caller then falls
     *         back to {@link AlgebraUtil#findCommonFactors(IAST, boolean)}.
     */
    private static @AllowNIL IExpr polynomialLCMExprPoly(final IAST ast, int argSize, VariablesSet eVar,
        EvalEngine engine) {
      if (eVar.size() == 0 || argSize < 2) {
        return F.NIL;
      }
      try {
        ExprPolynomialRing ring = new ExprPolynomialRing(eVar.getVarList());
        ExprPolynomial lcm = ring.create(F.evalExpandAll(ast.arg1(), engine));
        ExprPolynomial last = lcm;
        ExprPolynomial cofactor = ring.getOne();
        for (int i = 2; i <= argSize; i++) {
          last = ring.create(F.evalExpandAll(ast.get(i), engine));
          if (lcm.isZERO() || last.isZERO()) {
            return F.C0;
          }
          if (lcm.isConstant() || last.isConstant()) {
            // a constant argument is a unit of this coefficient domain, so the least common
            // multiple would simply drop it. Leave that to findCommonFactors, which keeps it.
            return F.NIL;
          }
          ExprPolynomial[] quotientRemainder = lcm.quotientRemainder(lcm.gcd(last));
          if (quotientRemainder == null || !quotientRemainder[1].isZERO()) {
            return F.NIL;
          }
          cofactor = quotientRemainder[0];
          if (cofactor.isConstant()) {
            // the multiple accumulated so far divides `last` up to a unit, so one of the two
            // already is the least common multiple. Keep the one which carries the coefficient
            // factor if both are associates, multiplying the constant cofactor in would square it.
            lcm = lcm.monic().equals(last.monic()) ? lcm : last;
            cofactor = ring.getOne();
          } else {
            lcm = cofactor.multiply(last);
          }
        }
        if (lcm.isZERO()) {
          return F.C0;
        }
        if (cofactor.isONE()) {
          return lcm.getExpr();
        }
        return F.Times(cofactor.getExpr(), last.getExpr());
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // not a polynomial over these variables, or no exact division - leave it to the caller
      }
      return F.NIL;
    }

    /**
     * The least common multiple over the number field given by the <code>Extension</code> option:
     * fold with <code>lcm(a, b) == (a / gcd(a, b)) * b</code>, the GCD taken with the same option,
     * and expand. Coprime factors give their expanded product,
     * <code>PolynomialLCM(x+2^(1/3), x+3^(1/3), Extension->Automatic)</code> is
     * <code>6^(1/3)+2^(1/3)*x+3^(1/3)*x+x^2</code>. A univariate GCD is made monic and divided out
     * with <code>PolynomialQuotient</code>, a multivariate one with <code>Cancel</code>.
     *
     * @return {@link F#NIL} if a GCD or a division over the extension is not determined
     */
    private static @AllowNIL IExpr extensionLCM(IAST ast, int argSize, IExpr extension, IAST variables,
        EvalEngine engine) {
      IExpr lcm = F.evalExpandAll(ast.arg1(), engine);
      for (int i = 2; i <= argSize; i++) {
        IExpr poly = F.evalExpandAll(ast.get(i), engine);
        IExpr gcd = engine.evalQuiet(
            F.ternaryAST3(S.PolynomialGCD, lcm, poly, F.Rule(S.Extension, extension)));
        if (!gcd.isFree(S.PolynomialGCD) || gcd.isZero()) {
          return F.NIL;
        }
        if (variables.exists(v -> !gcd.isFree(v))) {
          lcm = divideExactly(lcm, gcd, variables, engine);
          if (lcm.isNIL()) {
            return F.NIL;
          }
        }
        lcm = engine.evaluate(F.Expand(F.Times(lcm, poly)));
      }
      return lcm;
    }

    /**
     * The quotient <code>dividend / divisor</code> of two polynomials over the coefficients'
     * number field, or {@link F#NIL} if the division is not shown to be exact.
     */
    private static @AllowNIL IExpr divideExactly(IExpr dividend, IExpr divisor, IAST variables,
        EvalEngine engine) {
      // a divisor made monic in its leading monomial keeps the sign and leading coefficient of the
      // dividend
      IExpr rules = engine.evalQuiet(F.CoefficientRules(divisor, variables));
      if (!rules.isList() || rules.argSize() == 0 || !rules.first().isRuleAST()) {
        return F.NIL;
      }
      IExpr monic = engine.evaluate(F.Expand(F.Divide(divisor, rules.first().second())));
      if (variables.isAST1()) {
        IExpr variable = variables.arg1();
        IExpr remainder = engine.evalQuiet(F.PolynomialRemainder(dividend, monic, variable));
        if (!remainder.isZero() && !engine.evalTrue(F.PossibleZeroQ(remainder))) {
          return F.NIL;
        }
        IExpr quotient = engine.evalQuiet(F.PolynomialQuotient(dividend, monic, variable));
        return quotient.isFree(S.PolynomialQuotient) ? quotient : F.NIL;
      }
      IExpr quotient = engine.evalQuiet(F.Cancel(F.Divide(dividend, monic)));
      IExpr denominator = engine.evaluate(F.Denominator(quotient));
      return variables.forAll(v -> denominator.isFree(v)) ? quotient : F.NIL;
    }

    private static @AllowNIL IExpr polynomialLCMModulus(IAST ast, int argSize, IExpr modulus, IAST varList) {
      if (JASModular.isModpMessage(S.PolynomialLCM, modulus)) {
        return F.NIL;
      }
      try {
        return polynomialLCMModulus(JASModular.of((IInteger) modulus, varList), ast, argSize);
      } catch (ArithmeticException aex) {
        Errors.printMessage(S.PolynomialLCM, aex);
        return F.NIL;
      } catch (JASConversionException e) {
        if (Config.SHOW_STACKTRACE) {
          e.printStackTrace();
        }
        // no fallback over ExprPolynomial here: its coefficient domain is the symbolic one, so
        // the result would silently ignore the requested modulus
      }
      return F.NIL;
    }

    private static <C extends GcdRingElem<C> & Modular> IExpr polynomialLCMModulus(
        JASModular<C> jas, IAST ast, int argSize) throws JASConversionException {
      GenPolynomial<C> poly = jas.expr2JAS(F.evalExpand(ast.arg1()));
      GenPolynomial<C> temp = poly;
      GreatestCommonDivisorAbstract<C> factory = jas.gcd();
      // Fold with lcm(a, b) == (a / gcd(a, b)) * b and keep the last two factors apart. The
      // cofactor is computed rather than taken from factory.lcm(), because that normalizes the
      // result to a monic polynomial and would drop a leading coefficient the arguments carry.
      GenPolynomial<C> cofactor = poly;
      for (int i = 2; i <= argSize; i++) {
        temp = jas.expr2JAS(F.evalExpandAll(ast.get(i)));
        cofactor = poly.divide(factory.gcd(poly, temp));
        poly = cofactor.multiply(temp);
      }
      if (poly.isZERO()) {
        return F.C0;
      }
      if (cofactor.isONE()) {
        return jas.poly2Expr(poly);
      }
      return F.Times(jas.poly2Expr(cofactor), jas.poly2Expr(temp));
    }

    /**
     * The LCM of polynomials with symbols in a denominator, <code>b/a+x</code>: the LCM of the
     * numerators over the GCD of the denominators.
     *
     * @return {@link F#NIL} if every denominator is a number
     */
    private static @AllowNIL IExpr lcmOfQuotients(IAST ast, int argSize, EvalEngine engine) {
      IASTAppendable numerators = F.ast(S.PolynomialLCM, argSize);
      IASTAppendable denominators = F.ast(S.PolynomialGCD, argSize);
      boolean symbolicDenominator = false;
      for (int i = 1; i <= argSize; i++) {
        IExpr together = engine.evaluate(F.Together(ast.get(i)));
        IExpr denominator = engine.evaluate(F.Denominator(together));
        symbolicDenominator |= !denominator.isNumber();
        numerators.append(engine.evaluate(F.Numerator(together)));
        denominators.append(denominator);
      }
      if (!symbolicDenominator) {
        return F.NIL;
      }
      return engine.evaluate(F.Divide(numerators, denominators));
    }

    /**
     * The LCM of polynomials with inexact coefficients: the one of the polynomials with rational
     * coefficients, multiplied out and with inexact coefficients again. Its leading coefficient is
     * the product of the ones of the arguments, as the one of the product of coprime polynomials.
     *
     * @return {@link F#NIL} if no argument has an inexact number or a coefficient has no rational
     *         form
     */
    private static @AllowNIL IExpr inexactLCM(IAST ast, int argSize, EvalEngine engine) {
      final IAST arguments = ast.copyUntil(argSize + 1);
      if (arguments.isFree(IExpr::isInexactNumber, false)) {
        return F.NIL;
      }
      final IAST variables = new VariablesSet(arguments).getVarList();
      if (variables.isEmpty() || !arguments.forAll(x -> x.isPolynomial(variables))) {
        return F.NIL;
      }
      final IAST exact =
          arguments.map(x -> engine.evalQuiet(F.Rationalize(x, F.C0)), 1);
      if (!exact.isFree(IExpr::isInexactNumber, false)) {
        return F.NIL;
      }
      final IExpr rules = engine.evaluate(F.CoefficientRules(engine.evaluate(exact), variables));
      if (!rules.isListOfRules(false)) {
        return F.NIL;
      }
      IExpr divisor = rules.isEmptyList() ? F.C1 : rules.first().second();
      if (divisor.isZero()) {
        divisor = F.C1;
      }
      for (IExpr polynomial : exact) {
        final IExpr terms = engine.evaluate(F.CoefficientRules(polynomial, variables));
        if (terms.isListOfRules(false) && !terms.isEmptyList() && !terms.first().second().isZero()) {
          divisor = F.Divide(divisor, terms.first().second());
        }
      }
      return numericPolynomial((IAST) rules, variables, engine.evaluate(divisor), arguments,
          engine);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      if (argSize == 0) {
        return F.NIL;
      }
      IExpr withStrings = AlgebraUtil.evaluateWithStringGenerators(originalAST, engine);
      if (withStrings.isPresent()) {
        return withStrings;
      }

      if (argSize >= 2 && options[MODULUS_OPTION].isZero()) {
        IExpr inexact = inexactLCM(ast, argSize, engine);
        if (inexact.isPresent()) {
          return inexact;
        }
      }

      if (checkPolyStruct(ast, engine)) {
        if (argSize == 1) {
          return singlePolynomial(S.PolynomialLCM, originalAST, engine);
        }

        for (int i = 1; i <= argSize; i++) {
          if (ast.get(i).isZero()) {
            // lcm(a, 0) == 0, as for the integer LCM(5, 0). Without this the conversion of the zero
            // polynomial reports a content of 1 over a denominator lcm of 0, and assembling that
            // into a rational number ends up as the infinite expression 1/0.
            return F.C0;
          }
        }

        if (options[MODULUS_OPTION].isZero()) {
          IExpr overDenominators = lcmOfQuotients(ast, argSize, engine);
          if (overDenominators.isPresent()) {
            return overDenominators;
          }
          IExpr coprimeProduct = productOfCoprimeLCMs(ast, argSize, engine);
          if (coprimeProduct.isPresent()) {
            return coprimeProduct;
          }
          // only a factor which the arguments share in their generators changes the result
          IExpr common =
              overGenerators(ast.copyUntil(argSize + 1).setAtCopy(0, S.PolynomialGCD), argSize,
                  engine);
          if (common.isPresent() && !common.isNumber()) {
            IExpr generators = overGenerators(ast, argSize, engine);
            if (generators.isPresent()) {
              return generators;
            }
          }
        }
        VariablesSet eVar = new VariablesSet();
        eVar.addVarList(ast, 1);

        if (!options[MODULUS_OPTION].isZero()) {
          // found "Modulus" option => use ModIntegerRing
          IExpr option = options[MODULUS_OPTION];
          if (eVar.size() == 0) {
            return F.NIL;
          }
          return polynomialLCMModulus(ast, argSize, option, eVar.getVarList());
        }
        if (options[1] == S.None) {
          return preferredForm(withAlgebraicGenerators(ast, argSize, true, engine),
              polynomialLCM(ast, argSize, eVar, engine), eVar.getVarList(), engine);
        }
        if (eVar.size() == 0) {
          return polynomialLCM(ast, argSize, eVar, engine);
        }
        // an extension the LCM can't be determined over stays unevaluated, rather than being
        // ignored
        return extensionLCM(ast, argSize, options[1], eVar.getVarList(), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus, S.Extension};
      IExpr[] optionValues = new IExpr[] {F.C0, S.None};
      setOptions(newSymbol, optionKeys, optionValues);
    }
  }

  private static class PolynomialMod extends AbstractFunctionOptionEvaluator {

    private static boolean isNonIntegerModulus(IExpr m) {
      return m.isReal() && !m.isInteger();
    }

    /**
     * <code>a/b</code> as the integer <code>a * b^-1 mod m</code>, or {@link F#NIL} if
     * <code>b</code> has no inverse modulo <code>m</code>.
     */
    private static @AllowNIL IExpr rationalMod(IRational r, IInteger m) {
      IInteger residue = r.modularResidue(m);
      return residue == null ? F.NIL : residue;
    }

    /**
     * The expanded polynomial <code>expr</code> with rational numbers for its inexact
     * coefficients: <code>7.5</code> is <code>15/2</code>.
     *
     * @return {@link F#NIL} if there is no inexact coefficient, or one which is no short fraction
     */
    private static @AllowNIL IExpr rationalCoefficients(IExpr expr, EvalEngine engine) {
      if (expr.isInexactNumber()) {
        final IExpr rational = engine.evaluate(F.Rationalize(expr));
        return rational.isExactNumber() ? rational : F.NIL;
      }
      if (!expr.isPlus() && !expr.isTimes()) {
        return F.NIL;
      }
      IASTMutable result = F.NIL;
      for (int i = 1; i < expr.size(); i++) {
        final IExpr part = ((IAST) expr).get(i);
        final IExpr rational = rationalCoefficients(part, engine);
        if (rational.isPresent()) {
          result = result.isPresent() ? result : ((IAST) expr).copy();
          result.set(i, rational);
        } else if (hasInexactCoefficient(part)) {
          return F.NIL;
        }
      }
      return result;
    }

    private static boolean hasInexactCoefficient(IExpr expr) {
      return expr.isInexactNumber()
          || (expr.isPlus() || expr.isTimes())
              && ((IAST) expr).exists(x -> hasInexactCoefficient(x));
    }

    /**
     * Test if the coefficients of the expanded polynomial <code>expr</code> have denominators with
     * an inverse modulo <code>m</code>: <code>15/2</code> has no value modulo <code>2</code>. A
     * message is printed for the first one without.
     */
    private static boolean isValidModulo(IExpr expr, IInteger m, EvalEngine engine) {
      if (expr.isPlus() || expr.isTimes()) {
        return ((IAST) expr).forAll(x -> isValidModulo(x, m, engine));
      }
      final IInteger denominator;
      if (expr.isRational()) {
        denominator = ((IRational) expr).denominator();
      } else if (expr instanceof IComplex) {
        final IComplex z = (IComplex) expr;
        denominator = z.re().denominator().lcm(z.im().denominator());
      } else {
        return true;
      }
      if (denominator.gcd(m).isOne()) {
        return true;
      }
      // `1` is not valid modulo `2`.
      Errors.printMessage(S.PolynomialMod, "nmod", F.List(F.QQ(F.C1, denominator), m), engine);
      return false;
    }

    /**
     * A rational or complex rational coefficient modulo <code>m</code>: <code>PolynomialMod(2/3,
     * 7)</code> is <code>3</code>, and <code>PolynomialMod(I+1/3, 7)</code> is the Gaussian
     * <code>Mod(5+I, 7)</code>, <code>-2+I</code>.
     *
     * @return {@link F#NIL} if a denominator has no inverse modulo <code>m</code>
     */
    private static @AllowNIL IExpr numberMod(IExpr c, IInteger m, EvalEngine engine) {
      if (c.isRational()) {
        return rationalMod((IRational) c, m);
      }
      if (c instanceof IComplex) {
        IComplex z = (IComplex) c;
        IExpr re = rationalMod(z.re(), m);
        IExpr im = rationalMod(z.im(), m);
        if (re.isNIL() || im.isNIL()) {
          return F.NIL;
        }
        return engine.evaluate(F.Mod(F.CC((IRational) re, (IRational) im), m));
      }
      return F.NIL;
    }

    /**
     * A complex coefficient of a monomial with a denominator: <code>(1/3+I)*x</code> is
     * <code>(1+3*I)/3*x</code> and its numerator is multiplied by the inverse of the denominator
     * only, <code>(5+15*I)*x</code> modulo 7, without reducing the product.
     *
     * @return {@link F#NIL} if the coefficient has no denominator or it has no inverse
     */
    private static @AllowNIL IExpr complexCoefficientMod(IComplex z, IInteger m) {
      IInteger denominator = z.re().denominator().lcm(z.im().denominator());
      if (denominator.isOne() || !denominator.gcd(m).isOne()) {
        return F.NIL;
      }
      IInteger inverse = denominator.modInverse(m);
      return F.CC(z.re().multiply(denominator).multiply(inverse),
          z.im().multiply(denominator).multiply(inverse));
    }

    private static @AllowNIL IExpr applyModRecursively(IExpr expr, IInteger m, EvalEngine engine) {
      if (expr.isInteger()) {
        return ((IInteger) expr).mod(m);
      }
      if (expr.isRational() || expr instanceof IComplex) {
        IExpr modded = numberMod(expr, m, engine);
        // a denominator without an inverse stays, as in PolynomialMod(1/7 + x, 7)
        return modded.isPresent() ? modded : expr;
      }
      if (expr.isPlus()) {
        IAST plus = (IAST) expr;
        IASTAppendable result = F.PlusAlloc(plus.argSize());
        for (int i = 1; i <= plus.argSize(); i++) {
          IExpr reduced = applyModRecursively(plus.get(i), m, engine);
          if (!reduced.isPresent()) {
            return F.NIL;
          }
          if (!reduced.isZero()) {
            result.append(reduced);
          }
        }
        return engine.evaluate(result);
      }
      if (expr.isTimes()) {
        IAST times = (IAST) expr;
        IASTAppendable result = F.TimesAlloc(times.argSize());
        for (int i = 1; i <= times.argSize(); i++) {
          IExpr factor = times.get(i);
          if (factor instanceof IComplex) {
            IExpr cleared = complexCoefficientMod((IComplex) factor, m);
            if (cleared.isPresent()) {
              result.append(cleared);
              continue;
            }
          }
          if (factor.isNumber()) {
            IExpr reduced = applyModRecursively(factor, m, engine);
            if (!reduced.isPresent()) {
              return F.NIL;
            }
            if (reduced.isZero()) {
              return F.C0;
            }
            result.append(reduced);
          } else {
            result.append(factor);
          }
        }
        return engine.evaluate(result);
      }
      // Power, Symbol, etc.: nothing to reduce.
      return expr;
    }


    /**
     * Reduce all coefficients of <code>expr</code> modulo the positive integer <code>m</code>.
     * First tries a JAS-based conversion (efficient and exact); falls back to a recursive walk of
     * <code>Plus</code>/<code>Times</code>/<code>Power</code> applying {@code Mod} to numeric
     * leaves.
     */
    private static @AllowNIL IExpr polynomialModInteger(IExpr expr, IInteger m, EvalEngine engine) {
      VariablesSet variablesSet = new VariablesSet(expr);
      IAST vars = variablesSet.getVarList();
      if (vars.argSize() == 0) {
        // Constant expression: just take Mod[expr, m]
        if (expr.isInteger()) {
          return ((IInteger) expr).mod(m);
        }
        if (expr.isRational() || expr instanceof IComplex) {
          IExpr modded = numberMod(expr, m, engine);
          return modded.isPresent() ? modded : expr;
        }
        IExpr modded = engine.evaluate(F.Mod(expr, m));
        if (modded.isAST(S.Mod)) {
          return F.NIL;
        }
        return modded;
      }
      try {
        return JASModular.ofRing(m, vars).reduce(expr);
      } catch (JASConversionException e) {
        // LOGGER.debug("PolynomialMod.polynomialModInteger() JAS conversion failed", e);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // LOGGER.debug("PolynomialMod.polynomialModInteger() failed", rex);
      }
      // Fallback: walk the (already expanded) expression and apply Mod to numeric leaves.
      return applyModRecursively(expr, m, engine);
    }

    /**
     * Pseudo-remainder over the integers: iteratively subtract <code>q * x^k * m</code> from
     * <code>poly</code> as long as the leading coefficient of <code>m</code> exactly divides the
     * leading coefficient of the current polynomial. As soon as the division is not exact in
     * <code>Z</code>, the current polynomial is returned unchanged (no divisions are performed).
     */
    private static @AllowNIL IExpr polynomialModIntegerDomain(IExpr poly, IExpr m, IExpr var,
        EvalEngine engine) {
      IExpr current = poly;
      // Safety bound: each iteration strictly decreases the degree of `current`.
      for (int iter = 0; iter < 1024; iter++) {
        if (current.isZero()) {
          return F.C0;
        }
        IExpr dpExpr = engine.evaluate(F.Exponent(current, var));
        IExpr dmExpr = engine.evaluate(F.Exponent(m, var));
        if (!dpExpr.isInteger() || !dmExpr.isInteger()) {
          return F.NIL;
        }
        IInteger dp = (IInteger) dpExpr;
        IInteger dm = (IInteger) dmExpr;
        if (dp.compareTo(dm) < 0) {
          return current;
        }
        IExpr lcPexpr = engine.evaluate(F.Coefficient(current, var, dp));
        IExpr lcMexpr = engine.evaluate(F.Coefficient(m, var, dm));
        if (!lcPexpr.isInteger() || !lcMexpr.isInteger()) {
          return F.NIL;
        }
        IInteger lcP = (IInteger) lcPexpr;
        IInteger lcM = (IInteger) lcMexpr;
        if (lcM.isZero()) {
          return F.NIL;
        }
        java.math.BigInteger[] dr = lcP.toBigNumerator().divideAndRemainder(lcM.toBigNumerator());
        if (dr[1].signum() != 0) {
          // Leading coefficient of m does not exactly divide the current leading coefficient ->
          // no reduction performed at this term; return as-is
          return current;
        }
        IInteger q = F.ZZ(dr[0]);
        IInteger shift = dp.subtract(dm);
        IExpr subtract = engine.evaluate(F.Expand(F.Times(q, F.Power(var, shift), m)));
        current = engine.evaluate(F.Expand(F.Subtract(current, subtract)));
      }
      // Safety net: too many iterations -> bail out unevaluated.
      return F.NIL;
    }

    /**
     * Compute the polynomial remainder of <code>poly</code> divided by <code>m</code> over
     * <code>GF(p)</code>. Both <code>poly</code> and <code>m</code> are first reduced modulo
     * <code>p</code>; <code>m</code> is made monic by multiplying with the modular inverse of its
     * leading coefficient (which exists because <code>p</code> is prime and the leading coefficient
     * is non-zero mod <code>p</code>); the standard polynomial remainder is then computed and
     * reduced mod <code>p</code> a final time.
     */
    private static @AllowNIL IExpr polynomialModPrime(IExpr poly, IExpr m, IExpr var, IInteger p,
        EvalEngine engine) {
      IExpr polyMod = polynomialModInteger(poly, p, engine);
      IExpr mMod = polynomialModInteger(m, p, engine);
      if (!polyMod.isPresent() || !mMod.isPresent() || mMod.isZero()) {
        return F.NIL;
      }
      IExpr degExpr = engine.evaluate(F.Exponent(mMod, var));
      if (!degExpr.isInteger()) {
        return F.NIL;
      }
      IExpr lc =
          polynomialModInteger(engine.evaluate(F.Coefficient(mMod, var, degExpr)), p, engine);
      if (!lc.isInteger() || lc.isZero()) {
        return F.NIL;
      }
      IInteger lcInt = (IInteger) lc;
      if (!lcInt.isOne()) {
        IExpr lcInv = engine.evaluate(F.PowerMod(lcInt, F.CN1, p));
        if (!lcInv.isInteger()) {
          return F.NIL;
        }
        mMod = polynomialModInteger(engine.evaluate(F.Expand(F.Times(lcInv, mMod))), p, engine);
        if (!mMod.isPresent()) {
          return F.NIL;
        }
      }
      Optional<IExpr[]> qr = PolynomialQuotientRemainder.quotientRemainder(polyMod, mMod, var);
      if (!qr.isPresent()) {
        return F.NIL;
      }
      return polynomialModInteger(qr.get()[1], p, engine);
    }

    /**
     * The remainder of <code>poly</code> divided by the univariate polynomial <code>m</code> over
     * <code>GF(p)</code>, without expanding <code>poly</code> over the integers: its powers are
     * taken by repeated squaring modulo <code>m</code>.
     *
     * @param unitLeadingCoefficient if <code>true</code> the leading coefficient of <code>m</code>
     *        must be an integer which isn't a multiple of <code>p</code>
     * @return {@link F#NIL} if the arguments don't have this form
     */
    private static @AllowNIL IExpr remainderModPrime(IExpr poly, IExpr m, IInteger p,
        boolean unitLeadingCoefficient, EvalEngine engine) {
      if (!JASModular.isPrimeModulus(p) || !m.isPolynomialStruct()) {
        return F.NIL;
      }
      IAST vars = new VariablesSet(F.List(poly, m)).getVarList();
      if (vars.argSize() != 1) {
        return F.NIL;
      }
      IExpr var = vars.arg1();
      if (unitLeadingCoefficient) {
        IExpr lc = engine.evaluate(F.Coefficient(m, var, F.Exponent(m, var)));
        if (!lc.isInteger() || ((IInteger) lc).mod(p).isZero()) {
          return F.NIL;
        }
      }
      Optional<IExpr[]> qr =
          PolynomialQuotientRemainder.quotientRemainderModPrime(poly, m, var, p, true);
      return qr.isPresent() ? qr.get()[1] : F.NIL;
    }

    /**
     * <code>PolynomialMod(poly, {m1, m2, ...})</code> with a polynomial modulus in more than one
     * variable, in lexicographic order of <code>Variables({poly, m1, ...})</code>:
     * <ul>
     * <li>polynomials only: the remainder of <code>PolynomialReduce</code>, over the rationals;
     * <li>with integers as well: each polynomial is subtracted with integer multiples only
     * (<code>Quotient</code> of the coefficients), and the coefficients are reduced modulo the
     * integers.
     * </ul>
     *
     * @return {@link F#NIL} if the moduli don't have this form
     */
    private static @AllowNIL IExpr polynomialModList(IExpr poly, IAST moduli, EvalEngine engine) {
      IASTAppendable polynomials = F.ListAlloc(moduli.argSize());
      boolean hasInteger = false;
      for (int i = 1; i <= moduli.argSize(); i++) {
        IExpr modulus = moduli.get(i);
        if (modulus.isInteger()) {
          if (modulus.isZero()) {
            return F.NIL;
          }
          hasInteger = true;
        } else if (modulus.isFree(x -> x.isNumber() && !x.isRational(), true)
            && modulus.isPolynomialStruct()) {
          polynomials.append(modulus);
        } else {
          return F.NIL;
        }
      }
      IAST vars = new VariablesSet(F.List(poly, polynomials)).getVarList();
      if (polynomials.isEmpty() || vars.argSize() < 2) {
        // one variable: the sequential single-modulus path handles it
        return F.NIL;
      }
      IExpr expanded = F.evalExpandAll(poly, engine);
      if (!hasInteger) {
        IExpr reduced =
            engine.evaluate(F.ternaryAST3(S.PolynomialReduce, expanded, polynomials, vars));
        if (reduced.isList() && reduced.argSize() == 2) {
          return reduced.second();
        }
        return F.NIL;
      }
      IExpr current = expanded;
      for (int i = 1; i <= moduli.argSize(); i++) {
        IExpr modulus = moduli.get(i);
        current =
            modulus.isInteger() ? polynomialModInteger(current, ((IInteger) modulus).abs(), engine)
                : reduceOverIntegers(current, modulus, vars, engine);
        if (current.isNIL()) {
          return F.NIL;
        }
      }
      // the polynomials after an integer may have left coefficients which it reduces
      for (int i = 1; i <= moduli.argSize(); i++) {
        if (moduli.get(i).isInteger()) {
          current = polynomialModInteger(current, ((IInteger) moduli.get(i)).abs(), engine);
          if (current.isNIL()) {
            return F.NIL;
          }
        }
      }
      return current;
    }

    /**
     * Subtract integer multiples of the monomial multiples of <code>g</code> from <code>p</code>: a
     * term <code>c*t</code> whose monomial is a multiple of the leading monomial <code>lm</code> of
     * <code>g</code> (leading coefficient <code>lc &gt; 0</code>) loses
     * <code>Quotient(c, lc)*(t/lm)*g</code>, largest term first, until no term changes.
     */
    private static @AllowNIL IExpr reduceOverIntegers(IExpr p, IExpr g, IAST vars, EvalEngine engine) {
      IExpr gRules = engine.evaluate(F.CoefficientRules(F.evalExpandAll(g, engine), vars));
      if (!gRules.isList() || gRules.argSize() == 0) {
        return F.NIL;
      }
      IExpr leading = gRules.first();
      if (!leading.second().isInteger() || !leading.first().isList()) {
        return F.NIL;
      }
      IInteger lc = (IInteger) leading.second();
      IAST lm = (IAST) leading.first();
      IExpr gNormal = g;
      if (lc.isNegative()) {
        lc = lc.negate();
        gNormal = F.Negate(g);
      }
      IExpr current = p;
      // each step lowers a coefficient below lc or moves to a smaller monomial
      for (int iter = 0; iter < 1024; iter++) {
        if (current.isZero()) {
          return F.C0;
        }
        IExpr rules = engine.evaluate(F.CoefficientRules(current, vars));
        if (!rules.isList()) {
          return F.NIL;
        }
        IExpr step = F.NIL;
        for (IExpr rule : (IAST) rules) {
          IExpr c = rule.second();
          IAST exponents = (IAST) rule.first();
          if (!c.isInteger()) {
            continue;
          }
          // Quotient rounds towards minus infinity
          IInteger q = ((IInteger) c).quotient(lc);
          if (q.isZero()) {
            continue;
          }
          IASTAppendable monomial = F.TimesAlloc(vars.argSize() + 1);
          monomial.append(q);
          boolean divisible = true;
          for (int k = 1; k <= vars.argSize(); k++) {
            int e = exponents.get(k).toIntDefault();
            int le = lm.get(k).toIntDefault();
            if (e < le) {
              divisible = false;
              break;
            }
            if (e > le) {
              monomial.append(F.Power(vars.get(k), F.ZZ(e - le)));
            }
          }
          if (divisible) {
            step = F.Times(monomial, gNormal);
            break;
          }
        }
        if (step.isNIL()) {
          return current;
        }
        current = F.evalExpandAll(F.Subtract(current, step), engine);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr poly = ast.arg1();
      IExpr m = ast.arg2();
      // modulus to assume for integers
      IExpr modulus = options[0];
      // domain of the coefficients (e.g. Integers, Rationals, etc.)
      IExpr coefficientDomain = options[1];
      // true - do trig transformations
      IExpr trig = options[2];

      if (poly.isList()) {
        // each polynomial of a list separately
        return ((IAST) poly).map(p -> originalAST.setAtCopy(1, p));
      }

      IExpr number = m.isList() ? ((IAST) m).findFirst(x -> isNonIntegerModulus(x) ? x : F.NIL)
          : isNonIntegerModulus(m) ? m : F.NIL;
      if (number.isPresent()) {
        // Modulus `1` is not a positive integer.
        return Errors.printMessage(S.PolynomialMod, "polym", F.List(number), engine);
      }

      // PolynomialMod[poly, {m1, m2, ...}] -> apply sequentially.
      if (m.isList()) {
        IAST mList = (IAST) m;
        if (modulus.isZero() && mList.argSize() == 2 && mList.arg2().isInteger()
            && !mList.arg1().isNumber()) {
          // {m1, p}: the remainder over the rationals reduced modulo p is the remainder over GF(p)
          // if the leading coefficient of m1 is a unit modulo p
          IInteger p = ((IInteger) mList.arg2()).abs();
          IExpr result = remainderModPrime(poly, mList.arg1(), p, true, engine);
          if (result.isPresent()) {
            return result;
          }
        }
        IExpr multivariate = polynomialModList(poly, mList, engine);
        if (multivariate.isPresent()) {
          return multivariate;
        }
        IExpr result = poly;
        for (int i = 1; i <= mList.argSize(); i++) {
          IExpr next = engine.evaluate(F.PolynomialMod(result, mList.get(i)));
          if (!next.isPresent()) {
            return F.NIL;
          }
          result = next;
        }
        return result;
      }

      // Resolve options.
      boolean useModulus = modulus.isInteger() && !modulus.isZero();
      IInteger pOption = useModulus ? ((IInteger) modulus).abs() : null;
      if (useModulus && pOption.isOne()) {
        return F.C0;
      }
      if (useModulus && !m.isNumber()) {
        IExpr result = remainderModPrime(poly, m, pOption, false, engine);
        if (result.isPresent()) {
          return result;
        }
      }

      IExpr expanded = F.evalExpandAll(poly, engine);
      if (!expanded.isPresent()) {
        expanded = poly;
      }
      boolean integerDomain = coefficientDomain == S.Integers;

      // Integer modulus (second argument): reduce all numeric coefficients modulo m.
      if (m.isInteger()) {
        IInteger mInt = (IInteger) m;
        if (mInt.isZero()) {
          // No integer modulus on the second arg: if Modulus option is set, apply it.
          if (useModulus) {
            return polynomialModInteger(expanded, pOption, engine);
          }
          return expanded;
        }
        IInteger mAbs = mInt.abs();
        if (mAbs.isOne()) {
          return F.C0;
        }
        final IExpr rational = rationalCoefficients(expanded, engine);
        final IExpr exact = rational.orElse(expanded);
        if (!isValidModulo(exact, mAbs, engine)) {
          // `1` is not valid input for `2`.
          return expanded.isNumber() ? F.NIL
              : Errors.printMessage(S.PolynomialMod, "polyi",
                  F.List(originalAST, S.PolynomialMod), engine);
        }
        final IExpr reduced = polynomialModInteger(exact, mAbs, engine);
        // the residues of inexact coefficients are inexact numbers
        return rational.isPresent() && reduced.isPresent() ? engine.evalN(reduced) : reduced;
      }

      // Polynomial modulus: subtract polynomial multiples of m using polynomial division.
      if (m.isPolynomialStruct()) {
        VariablesSet vs = new VariablesSet();
        vs.addVarList(expanded);
        vs.addVarList(m);
        IAST vars = vs.getVarList();
        if (vars.argSize() == 1) {
          IExpr var = vars.arg1();
          try {
            IExpr expandedM = F.evalExpandAll(m, engine);
            if (!expandedM.isPresent()) {
              expandedM = m;
            }
            if (expandedM.isZero()) {
              return useModulus ? polynomialModInteger(expanded, pOption, engine) : expanded;
            }

            if (useModulus) {
              // Reduce poly and m modulo the prime p, make m monic via the modular inverse of
              // its leading coefficient, then take the polynomial remainder over GF(p).
              return polynomialModPrime(expanded, expandedM, var, pOption, engine);
            }
            if (integerDomain) {
              // Pseudo-remainder using only exact integer divisions: stop as soon as the
              // leading coefficient of m does not exactly divide the leading coefficient of the
              // current polynomial.
              return polynomialModIntegerDomain(expanded, expandedM, var, engine);
            }

            IExpr sparse = SparsePolynomials.remainder(expanded, expandedM, var, engine);
            if (sparse.isPresent()) {
              return sparse;
            }
            // Default (rational coefficient domain): full polynomial remainder over Q.
            Optional<IExpr[]> qr =
                PolynomialQuotientRemainder.quotientRemainder(expanded, expandedM, var);
            if (qr.isPresent()) {
              return qr.get()[1];
            }
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            // LOGGER.debug("PolynomialMod.evaluate() failed", rex);
          }
        }
      }

      return poly;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus, S.CoefficientDomain, S.Trig};
      IExpr[] optionValues = new IExpr[] {F.C0, S.Rationals, S.False};
      setOptions(newSymbol, optionKeys, optionValues);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   *
   *
   * <h2>PolynomialQ</h2>
   *
   * <pre>
   * <code>PolynomialQ(p, x)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return <code>True</code> if <code>p</code> is a polynomial for the variable <code>x</code>.
   * Return <code>False</code> in all other cases.
   *
   * </blockquote>
   *
   * <pre>
   * <code>PolynomialQ(p, {x, y, ...})
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return <code>True</code> if <code>p</code> is a polynomial for the variables <code>x, y, ...
   * </code> defined in the list. Return <code>False</code> in all other cases.
   *
   * </blockquote>
   */
  private static class PolynomialQ extends AbstractFunctionEvaluator
      implements BiPredicate<IExpr, IExpr> {

    /**
     * Returns <code>True</code> if the given expression is a polynomial object; <code>False</code>
     * otherwise
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST variablesList = F.NIL;
      IExpr arg1 = ast.arg1();
      if (ast.isAST1()) {
        if (arg1.isList()) {
          // a list is no polynomial, also a list of constants or the empty list
          return S.False;
        }
        // `PolynomialQ(expr)` tests if `expr` is a polynomial in its "generalized variables":
        // every maximal subexpression which isn't built from `Plus`, `Times` or a non-negative
        // integer `Power` counts as a variable of its own. So `Sqrt(x)+6*Sin(x)` is a polynomial
        // in the variables `Sqrt(x)` and `Sin(x)`.
        return F.booleSymbol(isGeneralizedPolynomial(arg1));
      } else {
        variablesList = ast.arg2().makeList();
        Set<IExpr> fVariablesSet = new HashSet<IExpr>();
        VariablesSet.addAlgebraicVariables(fVariablesSet, variablesList, true);
        for (int i = 1; i < variablesList.size(); i++) {
          IExpr variable = variablesList.get(i);
          if (variable.isPlus() || variable.isTimes()) {
            // `1` is not a valid variable.
            Errors.printMessage(S.General, "ivar", F.List(variable));
            return F.NIL;
          }
        }
        if (arg1.isList()) {
          return S.False;
        }
        // if (!fVariablesSet.contains(variable)) {
        // // `1` is not a valid variable.
        // Errors.printMessage(S.General, "ivar", F.List(variable));
        // return F.NIL;
        // }
      }
      IExpr cached = engine.getCache(ast);
      if (cached != null) {
        return cached;
      }
      IAST subst = substituteVariablesInPolynomial(arg1, variablesList, "§PolynomialQ", false);
      if (subst.isPresent()) {
        IExpr result = F.booleSymbol(subst.arg1().isPolynomial((IAST) subst.arg2()));
        engine.putCache(ast, result);
        return result;
      }
      return F.NIL;
    }

    /**
     * Test if <code>expr</code> is a polynomial in its generalized variables, i.e. only
     * <code>Plus</code>, <code>Times</code> and non-negative integer <code>Power</code> combine the
     * variables. A negative exponent on a non-numeric base is the only structural disqualifier;
     * rational number coefficients like <code>1/6</code> are allowed.
     *
     * @param expr
     * @return
     */
    private static boolean isGeneralizedPolynomial(IExpr expr) {
      if (expr.isNumber()) {
        return true;
      }
      if (expr.isPlus() || expr.isTimes()) {
        return ((IAST) expr).forAll(x -> isGeneralizedPolynomial(x));
      }
      if (expr.isPower()) {
        IExpr base = expr.base();
        IExpr exponent = expr.exponent();
        if (exponent.isNegativeSigned()) {
          // a negative exponent - numeric like `x^(-2)` or symbolic like `y^(-w)` - is a
          // reciprocal, so only a numeric base (a rational coefficient like `1/6`) qualifies
          return base.isNumber();
        }
        if (exponent.isInteger()) {
          return isGeneralizedPolynomial(base);
        }
        // a fractional or symbolic exponent makes the whole power a generalized variable
        return true;
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public boolean test(final IExpr firstArg, final IExpr secondArg) {
      return firstArg.isPolynomial(secondArg.makeList());
    }
  }


  /**
   *
   *
   * <h2>PolynomialQuotient</h2>
   *
   * <pre>
   * <code>PolynomialQuotient(p, q, x)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the polynomial quotient of the polynomials <code>p</code> and <code>q</code> for the
   * variable <code>x</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>PolynomialQuotient(p, q, x, Modulus -&gt; prime)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the polynomial quotient of the polynomials <code>p</code> and <code>q</code> for the
   * variable <code>x</code> modulus the <code>prime</code> integer.
   *
   * </blockquote>
   */
  private static class PolynomialQuotient extends PolynomialQuotientRemainder {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr replaced = withSymbols(originalAST, engine);
      if (replaced.isPresent()) {
        return replaced;
      }

      IExpr variable = polynomialVariable(ast, engine);
      if (variable.isNIL()) {
        return F.NIL;
      }
      IExpr quotient = modularPart(ast, variable, options[MODULUS_OPTION], 0);
      if (quotient.isPresent()) {
        return quotient;
      }
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();

      try {
        arg1 = F.ExpandAll.of(engine, arg1);
        arg2 = F.ExpandAll.of(engine, arg2);

        if (!arg2.isZero() && options[MODULUS_OPTION].isZero()) {
          Optional<IExpr[]> rational = rationalDividend(arg1, arg2, variable, engine);
          if (rational.isPresent()) {
            return rational.get()[0];
          }
        }
        if (arg2.isZero() || notPolynomialDivision(ast, arg1, arg2, engine)) {
          return F.NIL;
        }
        IExpr option = options[MODULUS_OPTION];
        if (isModpMessage(S.PolynomialQuotient, option)) {
          return F.NIL;
        }
        if (!option.isZero()) {
          Optional<IExpr[]> result = quotientRemainderModInteger(arg1, arg2, variable, option);
          if (result.isPresent()) {
            return result.get()[0];
          }
          return F.NIL;
        }
        if (arg2.isOne()) {
          return arg1;
        }
        Optional<IExpr[]> result = quotientRemainder(arg1, arg2, variable);
        if (result.isPresent()) {
          return result.get()[0];
        }
      } catch (ArithmeticException aex) {
        // division by zero
        // LOGGER.log(engine.getLogLevel(), S.PolynomialQuotient, aex);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus};
      IExpr[] optionValues = new IExpr[] {F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
    }
  }

  /**
   *
   *
   * <h2>PolynomialQuotientRemainder</h2>
   *
   * <pre>
   * <code>PolynomialQuotientRemainder(p, q, x)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list with the polynomial quotient and remainder of the polynomials <code>p</code> and
   * <code>q</code> for the variable <code>x</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>PolynomialQuotientRemainder(p, q, x, Modulus -&gt; prime)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns list with the polynomial quotient and remainder of the polynomials <code>p</code> and
   * <code>q</code> for the variable <code>x</code> modulus the <code>prime</code> integer.
   *
   * </blockquote>
   */
  private static class PolynomialQuotientRemainder extends AbstractFunctionOptionEvaluator {

    /**
     * The division with symbols in place of a variable like <code>f(y)</code> and of functions like
     * <code>Sin(x)</code> of the variable <code>x</code>, which are coefficients.
     *
     * @return {@link F#NIL} if there is nothing to replace or the division isn't possible
     */
    static @AllowNIL IExpr withSymbols(IAST ast, EvalEngine engine) {
      final IExpr variable = ast.arg3();
      final Map<IExpr, IExpr> symbols = new HashMap<IExpr, IExpr>();
      IExpr dividend = ast.arg1();
      IExpr divisor = ast.arg2();
      if (variable.isAST()) {
        IExpr dummy = F.Dummy("x");
        symbols.put(dummy, variable);
        dividend = F.subst(dividend, variable, dummy);
        divisor = F.subst(divisor, variable, dummy);
      } else if (variable.isSymbol()) {
        final Map<IExpr, IExpr> functions = new HashMap<IExpr, IExpr>();
        final java.util.function.Function<IExpr, IExpr> toSymbol = e -> {
          if (!e.isAST() || !e.head().isSymbol() || e.isPlus() || e.isTimes() || e.isPower()
              || e.isList() || e.isRuleAST() || e.isFree(variable)) {
            return F.NIL;
          }
          return functions.computeIfAbsent(e, f -> {
            IExpr dummy = F.Dummy("c");
            symbols.put(dummy, f);
            return dummy;
          });
        };
        if (dividend.isList() || divisor.isList()) {
          return F.NIL;
        }
        dividend = F.subst(dividend, toSymbol);
        divisor = F.subst(divisor, toSymbol);
      }
      if (symbols.isEmpty()) {
        return F.NIL;
      }
      IASTMutable division = ast.copy();
      division.set(1, dividend);
      division.set(2, divisor);
      if (variable.isAST()) {
        division.set(3, symbols.keySet().iterator().next());
      }
      IExpr result = engine.evaluate(division);
      return result.isFree(ast.head(), true)
          ? F.subst(result, e -> symbols.containsKey(e) ? symbols.get(e) : F.NIL)
          : F.NIL;
    }

    /**
     * Whether <code>p</code> contains a negative integer power of a subexpression which depends on
     * <code>variable</code>, so that it may be a rational function with a denominator in
     * <code>variable</code>.
     */
    private static boolean hasDenominatorIn(IExpr p, IExpr variable) {
      return p.has(e -> e.isPower() && e.exponent().isInteger() && e.exponent().isNegative()
          && !e.base().isFree(variable), true);
    }

    /**
     * Divide the rational function <code>p = N/Q</code> of <code>variable</code> by the polynomial
     * <code>d</code>. The remainder is the residue <code>R = N*Q^(-1) mod d</code> with
     * <code>deg(R) &lt; deg(d)</code> and the quotient is <code>(p-R)/d</code>, so
     * <code>p == quotient*d + remainder</code> holds. If <code>Q</code> and <code>d</code> share the
     * factor <code>g = s*Q + t*d</code>, the residue is taken modulo <code>d/g</code>:
     * <code>R = (N*s mod d/g)/g</code>. Rubi divides <code>(d+e*x)^m*Pq</code> with
     * <code>m&lt;0</code> by a quadratic this way.
     *
     * @return the quotient and the remainder, or {@link Optional#empty()} if <code>p</code> has no
     *         denominator in <code>variable</code>, or if <code>p</code> and <code>d</code> are no
     *         rational function and polynomial; inexact coefficients give an inexact result
     */
    static Optional<IExpr[]> rationalDividend(IExpr p, IExpr d, IExpr variable,
        EvalEngine engine) {
      if (variable.isVariable() && hasDenominatorIn(d, variable)) {
        return rationalDivisor(p, d, variable, engine);
      }
      if (!variable.isVariable() || !hasDenominatorIn(p, variable)) {
        return Optional.empty();
      }
      if (p.has(IExpr::isInexactNumber, false) || d.has(IExpr::isInexactNumber, false)) {
        // the exact division of the exact values of the inexact numbers, made inexact again
        IExpr exactP = engine.evaluate(F.Rationalize(p, F.C0));
        IExpr exactD = engine.evaluate(F.Rationalize(d, F.C0));
        if (exactP.has(IExpr::isInexactNumber, false)
            || exactD.has(IExpr::isInexactNumber, false)) {
          return Optional.empty();
        }
        Optional<IExpr[]> exact = rationalDividend(exactP, exactD, variable, engine);
        return exact.map(result -> new IExpr[] {engine.evaluate(F.N(result[0])),
            engine.evaluate(F.N(result[1]))});
      }
      try {
        IExpr together = engine.evaluate(F.Together(p));
        IExpr numerator = engine.evaluate(F.Expand(F.Numerator(together)));
        IExpr denominator = engine.evaluate(F.Expand(F.Denominator(together)));
        IExpr divisor = engine.evaluate(F.Expand(d));
        IAST variables = F.list(variable);
        if (denominator.isFree(variable) //
            || !numerator.isPolynomial(variables) //
            || !denominator.isPolynomial(variables) //
            || !divisor.isPolynomial(variables)) {
          return Optional.empty();
        }
        IAST parameters =
            JASQuotient.parametersOf(F.list(numerator, denominator, divisor), variables);
        if (parameters.isEmpty()) {
          JASConvert<BigRational> jas = new JASConvert<BigRational>(variables, BigRational.ZERO);
          return rationalDividend(jas.expr2JAS(numerator, false), jas.expr2JAS(denominator, false),
              jas.expr2JAS(divisor, false), poly -> jas.rationalPoly2Expr(poly, false), engine);
        }
        ExprPolynomialRing ring = new ExprPolynomialRing(variables);
        JASQuotient<BigRational> jas = JASQuotient.rational(variables, parameters, null);
        return rationalDividend(jas.expr2JAS(ring.create(numerator)),
            jas.expr2JAS(ring.create(denominator)), jas.expr2JAS(ring.create(divisor)),
            jas::quotientPoly2Expr, engine);
      } catch (JASConversionException jce) {
        // no rational function
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return Optional.empty();
    }

    /**
     * Divide by a rational function <code>d = N/Q</code>: the remainder is the one of the division
     * by <code>N</code>, and the quotient is <code>(p-remainder)/d</code>.
     */
    private static Optional<IExpr[]> rationalDivisor(IExpr p, IExpr d, IExpr variable,
        EvalEngine engine) {
      IExpr numerator = engine.evaluate(F.Numerator(F.Together(d)));
      if (hasDenominatorIn(numerator, variable)) {
        return Optional.empty();
      }
      IExpr remainder = numerator.isFree(variable) ? F.C0
          : engine.evaluate(F.ternaryAST3(S.PolynomialRemainder, p, numerator, variable));
      if (!remainder.isFree(S.PolynomialRemainder, true)) {
        return Optional.empty();
      }
      IExpr quotient = engine.evaluate(F.Together(F.Divide(F.Subtract(p, remainder), d)));
      return Optional.of(new IExpr[] {
          quotient.isPolynomial(F.list(variable)) ? F.evalExpandAll(quotient, engine) : quotient,
          remainder});
    }

    /**
     * The quotient and the remainder of <code>n/q</code> divided by <code>d</code> over the field
     * <code>C</code>, see {@link #rationalDividend(IExpr, IExpr, IExpr, EvalEngine)}.
     */
    private static <C extends GcdRingElem<C>> Optional<IExpr[]> rationalDividend(
        GenPolynomial<C> n, GenPolynomial<C> q, GenPolynomial<C> d,
        Function<GenPolynomial<C>, IExpr> toExpr, EvalEngine engine) {
      if (n == null || q == null || d == null || q.isZERO() || d.isZERO()) {
        return Optional.empty();
      }
      // g == s*q + t*d with g monic
      GenPolynomial<C>[] egcd = q.egcd(d);
      GenPolynomial<C> g = egcd[0];
      GenPolynomial<C> dReduced = d.divide(g);
      GenPolynomial<C> r = n.multiply(egcd[1]).remainder(dReduced);
      // q*s == g modulo d/g, so n*g - r*q is a multiple of d/g and
      // (n/q - r/g)/d == ((n*g - r*q)/(d/g)) / (q*g^2)
      GenPolynomial<C> quotientNumerator = n.multiply(g).subtract(r.multiply(q)).divide(dReduced);
      GenPolynomial<C> quotientDenominator = q.multiply(g).multiply(g);
      IExpr quotient = engine.evaluate(F.Together(
          F.Divide(toExpr.apply(quotientNumerator), toExpr.apply(quotientDenominator))));
      IExpr remainder = g.isConstant() //
          ? toExpr.apply(r.divide(g.leadingBaseCoefficient())) //
          : engine.evaluate(F.Together(F.Divide(toExpr.apply(r), toExpr.apply(g))));
      return Optional.of(new IExpr[] {quotient, remainder});
    }

    private static Optional<IExpr[]> polynomialQuotientRemainderExpr(final IExpr arg1, IExpr arg2,
        IExpr variable) {
      try {
        ExprPolynomialRing ring = new ExprPolynomialRing(F.list(variable));
        ExprPolynomial poly1 = ring.create(arg1);
        ExprPolynomial poly2 = ring.create(arg2);
        ExprPolynomial[] divRem = poly1.quotientRemainder(poly2);
        if (divRem == null) {
          return Optional.empty();
        }
        return Optional.of(expandRadicalNumbers(new IExpr[] { //
            divRem[0].getExpr(), //
            divRem[1].getExpr()}, variable));
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // rex.printStackTrace();
        // LOGGER.debug("PolynomialQuotientRemainder.quotientRemainder() failed", rex);
      }
      return Optional.empty();
    }

    /**
     * Coefficients which are numbers with radicals multiplied out:
     * <code>(1/2+Sqrt(5)/2)*(1/2+Sqrt(5)/2)</code> is <code>3/2+Sqrt(5)/2</code>.
     */
    private static IExpr[] expandRadicalNumbers(IExpr[] polynomials, IExpr variable) {
      for (int i = 0; i < polynomials.length; i++) {
        polynomials[i] = F.subst(polynomials[i],
            c -> (c.isTimes() || c.isPlus() || c.isPower()) && c.isNumericFunction(true)
                && c.isFree(variable)
                && c.has(r -> r.isPower() && r.exponent().isFraction(), true) ? F.evalExpand(c)
                    : F.NIL);
      }
      return polynomials;
    }

    public static Optional<IExpr[]> quotientRemainder(final IExpr arg1, IExpr arg2,
        IExpr variable) {
      if (arg1.isFree(variable) && //
          arg2.isFree(variable)) {
        return Optional.of(new IExpr[] { //
            F.Divide(arg1, arg2), //
            F.C0});
      }
      try {
        JASConvert<BigRational> jas =
            new JASConvert<BigRational>(variable.makeList(), BigRational.ZERO);
        GenPolynomial<BigRational> poly1 = jas.expr2JAS(arg1, false);
        if (poly1 == null) {
          Optional<IExpr[]> rationalFunctionResult =
              quotientRemainderRationalFunction(arg1, arg2, variable);
          return rationalFunctionResult.isPresent() ? rationalFunctionResult
              : polynomialQuotientRemainderExpr(arg1, arg2, variable);
        } else {
          GenPolynomial<BigRational> poly2 = jas.expr2JAS(arg2, false);
          if (poly2 == null) {
            Optional<IExpr[]> rationalFunctionResult =
                quotientRemainderRationalFunction(arg1, arg2, variable);
            return rationalFunctionResult.isPresent() ? rationalFunctionResult
                : polynomialQuotientRemainderExpr(arg1, arg2, variable);
          } else {
            GenPolynomial<BigRational>[] divRem = poly1.quotientRemainder(poly2);
            return Optional.of(new IExpr[] { //
                jas.rationalPoly2Expr(divRem[0], false), //
                jas.rationalPoly2Expr(divRem[1], false)});
          }
        }
      } catch (JASConversionException e1) {
        Optional<IExpr[]> rationalFunctionResult =
            quotientRemainderRationalFunction(arg1, arg2, variable);
        return rationalFunctionResult.isPresent() ? rationalFunctionResult
            : polynomialQuotientRemainderExpr(arg1, arg2, variable);
      }
    }

    /**
     * Divide two polynomials in <code>variable</code> whose coefficients contain other symbols, by
     * computing in <code>Q(parameters)[variable]</code> with JAS: the coefficients are elements of
     * the field of rational functions in the remaining symbols.
     *
     * <p>
     * The alternative {@link #polynomialQuotientRemainderExpr(IExpr, IExpr, IExpr)} divides with
     * {@link IExpr} coefficients, so every coefficient operation is a full evaluation and the
     * intermediate coefficients are never normalized. They grow as nested unsimplified fractions
     * (&quot;intermediate expression swell&quot;), which makes that method unusable from about
     * degree 9 on, while the same division with numeric coefficients takes milliseconds. A
     * {@link Quotient} keeps every coefficient as a normalized numerator/denominator pair instead.
     *
     * @return the quotient and the remainder, or {@link Optional#empty()} if the expressions are no
     *         polynomials in <code>variable</code> with rational function coefficients
     */
    private static Optional<IExpr[]> quotientRemainderRationalFunction(final IExpr arg1,
        final IExpr arg2, final IExpr variable) {
      try {
        IAST variables = F.list(variable);
        IAST parameters = JASQuotient.parametersOf(F.list(arg1, arg2), variables);
        if (parameters.isEmpty()) {
          // no parameters: the caller already tried the faster BigRational coefficients
          return Optional.empty();
        }

        ExprPolynomialRing ring = new ExprPolynomialRing(variables);
        JASQuotient<BigRational> jas = JASQuotient.rational(variables, parameters, null);
        GenPolynomial<Quotient<BigRational>> q1 = jas.expr2JAS(ring.create(arg1));
        GenPolynomial<Quotient<BigRational>> q2 = jas.expr2JAS(ring.create(arg2));
        if (q1 == null || q2 == null || q2.isZERO()) {
          return Optional.empty();
        }

        GenPolynomial<Quotient<BigRational>>[] divRem = q1.quotientRemainder(q2);
        return Optional
            .of(new IExpr[] {jas.quotientPoly2Expr(divRem[0]), jas.quotientPoly2Expr(divRem[1])});
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return Optional.empty();
    }

    /**
     * Print the &quot;poly&quot; message for the first of <code>p, q</code> which isn't a polynomial
     * or has the variable in an exponent.
     *
     * @return <code>true</code> if a message was printed
     */
    static boolean notPolynomialDivision(IAST ast, IExpr p, IExpr q, EvalEngine engine) {
      if (notPolynomialMessage(ast, p, q, engine)) {
        return true;
      }
      final IExpr x = ast.arg3();
      for (IExpr polynomial : F.list(p, q)) {
        if (polynomial.has(e -> e.isPower() && !e.exponent().isFree(x), false)) {
          // `1` is not a polynomial.
          Errors.printMessage(ast.topHead(), "poly", F.list(polynomial), engine);
          return true;
        }
      }
      return false;
    }

    /**
     * The variable argument <code>ast.arg3()</code> of the polynomial division functions.
     *
     * @return {@link F#NIL} (with a message) if <code>ast.arg3()</code> is neither an AST nor a
     *         variable
     */
    static IExpr polynomialVariable(IAST ast, EvalEngine engine) {
      if (ast.arg3().isAST()) {
        return ast.arg3();
      }
      return Validate.checkIsVariable(ast, 3, engine);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr replaced = withSymbols(originalAST, engine);
      if (replaced.isPresent()) {
        return replaced;
      }
      IExpr temp = engine.getCache(ast);
      if (temp != null) {
        return temp;
      }
      IExpr variable = polynomialVariable(ast, engine);
      if (variable.isNIL()) {
        return F.NIL;
      }
      // IExpr arg1 = F.evalExpandAll(ast.arg1(), engine);
      // IExpr arg2 = F.evalExpandAll(ast.arg2(), engine);
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (!arg2.isZero() && options[MODULUS_OPTION].isZero()) {
        Optional<IExpr[]> rational = rationalDividend(arg1, arg2, variable, engine);
        if (rational.isPresent()) {
          IExpr result = F.list(rational.get()[0], rational.get()[1]);
          engine.putCache(ast, result);
          return result;
        }
      }
      if (notPolynomialDivision(ast, arg1, arg2, engine)) {
        return F.NIL;
      }
      Optional<IExpr[]> modular =
          quotientRemainderModPrime(arg1, arg2, variable, options[MODULUS_OPTION], false);
      if (modular.isPresent()) {
        IExpr result = F.list(modular.get()[0], modular.get()[1]);
        engine.putCache(ast, result);
        return result;
      }

      try {
        arg1 = F.ExpandAll.of(engine, arg1);
        arg2 = F.ExpandAll.of(engine, arg2);

        if (arg2.isZero()) {
          return F.NIL;
        }
        IExpr result = F.NIL;
        IExpr option = options[MODULUS_OPTION];
        if (isModpMessage(S.PolynomialQuotientRemainder, option)) {
          return F.NIL;
        }
        if (!option.isZero()) {
          Optional<IExpr[]> quotientRemainderModInteger =
              quotientRemainderModInteger(arg1, arg2, variable, option);
          if (quotientRemainderModInteger.isPresent()) {
            IExpr[] elements = quotientRemainderModInteger.get();
            result = F.list(elements[0], elements[1]);
            engine.putCache(ast, result);
            return result;
          }
          return F.NIL;
        }
        Optional<IExpr[]> quotientRemainder = quotientRemainder(arg1, arg2, variable);
        if (quotientRemainder.isPresent()) {
          result = F.list(quotientRemainder.get()[0], quotientRemainder.get()[1]);
        }
        engine.putCache(ast, result);
        return result;
      } catch (ArithmeticException aex) {
        // division by zero
        // LOGGER.log(engine.getLogLevel(), S.PolynomialQuotientRemainder, aex);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // LOGGER.debug("PolynomialQuotientRemainder.evaluate() failed", rex);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    public Optional<IExpr[]> quotientRemainderModInteger(IExpr arg1, IExpr arg2, IExpr variable,
        IExpr option) {
      return quotientRemainderModPrime(arg1, arg2, variable, option, false);
    }

    /**
     * The quotient (<code>part</code> 0) or the remainder (<code>part</code> 1) of the unexpanded
     * arguments over <code>GF(p)</code> for the prime <code>option</code>.
     *
     * @return {@link F#NIL} if the modulus is no prime or the arguments are no polynomials
     */
    static @AllowNIL IExpr modularPart(IAST ast, IExpr variable, IExpr option, int part) {
      Optional<IExpr[]> modular =
          quotientRemainderModPrime(ast.arg1(), ast.arg2(), variable, option, part == 1);
      return modular.isPresent() ? modular.get()[part] : F.NIL;
    }

    /**
     * The quotient and the remainder over <code>GF(p)</code> for the prime <code>option</code>. The
     * arguments need not be expanded: a power is taken over <code>GF(p)</code>, and for the
     * remainder alone by repeated squaring modulo <code>arg2</code>, so
     * <code>PolynomialRemainder((x^3+x+1)^2047, x^23+1, x, Modulus-&gt;2)</code> never expands the
     * power over the integers.
     *
     * @param remainderOnly if <code>true</code> the quotient isn't computed and is {@link F#NIL}
     * @return {@link Optional#empty()} if the modulus is no prime or the arguments are no
     *         polynomials in <code>variable</code> with rational coefficients
     */
    static Optional<IExpr[]> quotientRemainderModPrime(IExpr arg1, IExpr arg2, IExpr variable,
        IExpr option, boolean remainderOnly) {
      try {
        if (!JASModular.isPrimeModulus(option)) {
          return Optional.empty();
        }
        return quotientRemainder(JASModular.of((IInteger) option, variable.makeList()), arg1, arg2,
            remainderOnly);
      } catch (JASConversionException e) {
        // the coefficients may have other variables
        return quotientRemainderModPrimeWithParameters(arg1, arg2, variable, (IInteger) option);
      }
    }

    /**
     * The quotient and the remainder over the field <code>GF(p)(parameters)</code> of the rational
     * functions in the other symbols: <code>x^2+u</code> divided by <code>x-1</code> modulo
     * <code>7</code> is <code>1+x</code> with the remainder <code>1+u</code>.
     *
     * @return {@link Optional#empty()} if there are no other symbols or the arguments are no
     *         polynomials in <code>variable</code>
     */
    private static Optional<IExpr[]> quotientRemainderModPrimeWithParameters(IExpr arg1,
        IExpr arg2, IExpr variable, IInteger prime) {
      final EvalEngine engine = EvalEngine.get();
      final IAST variables = F.list(variable);
      final IExpr dividend = F.evalExpandAll(arg1, engine);
      final IExpr divisor = F.evalExpandAll(arg2, engine);
      final IAST parameters = JASQuotient.parametersOf(F.list(dividend, divisor), variables);
      if (parameters.isEmpty() || !dividend.isPolynomial(variables)
          || !divisor.isPolynomial(variables)) {
        return Optional.empty();
      }
      try {
        return quotientRemainder(JASQuotient.modular(variables, parameters, null, prime.abs()),
            new ExprPolynomialRing(variables), dividend, divisor);
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return Optional.empty();
    }

    private static <C extends GcdRingElem<C>> Optional<IExpr[]> quotientRemainder(
        JASQuotient<C> jas, ExprPolynomialRing ring, IExpr dividend, IExpr divisor) {
      final GenPolynomial<Quotient<C>> p = jas.expr2JAS(ring.create(dividend));
      final GenPolynomial<Quotient<C>> q = jas.expr2JAS(ring.create(divisor));
      if (p == null || q == null || q.isZERO()) {
        return Optional.empty();
      }
      final GenPolynomial<Quotient<C>>[] divRem = p.quotientRemainder(q);
      return Optional
          .of(new IExpr[] {jas.quotientPoly2Expr(divRem[0]), jas.quotientPoly2Expr(divRem[1])});
    }

    private static <C extends GcdRingElem<C> & Modular> Optional<IExpr[]> quotientRemainder(
        JASModular<C> jas, IExpr arg1, IExpr arg2, boolean remainderOnly)
        throws JASConversionException {
      GenPolynomial<C> poly2 = jas.expr2JAS(arg2);
      if (poly2.isZERO()) {
        return Optional.empty();
      }
      if (remainderOnly) {
        return Optional.of(new IExpr[] {F.NIL, jas.poly2Expr(jas.expr2JAS(arg1, poly2))});
      }
      GenPolynomial<C>[] divRem = jas.expr2JAS(arg1).quotientRemainder(poly2);
      return Optional.of(new IExpr[] {jas.poly2Expr(divRem[0]), jas.poly2Expr(divRem[1])});
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus};
      IExpr[] optionValues = new IExpr[] {F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
    }
  }

  /**
   *
   *
   * <h2>PolynomialQuotient</h2>
   *
   * <pre>
   * <code>PolynomialQuotient(p, q, x)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the polynomial remainder of the polynomials <code>p</code> and <code>q</code> for the
   * variable <code>x</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>PolynomialQuotient(p, q, x, Modulus -&gt; prime)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the polynomial remainder of the polynomials <code>p</code> and <code>q</code> for the
   * variable <code>x</code> modulus the <code>prime</code> integer.
   *
   * </blockquote>
   */
  private static class PolynomialRemainder extends PolynomialQuotientRemainder {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr replaced = withSymbols(originalAST, engine);
      if (replaced.isPresent()) {
        return replaced;
      }
      IExpr variable = polynomialVariable(ast, engine);
      if (variable.isNIL()) {
        return F.NIL;
      }
      IExpr remainder = modularPart(ast, variable, options[MODULUS_OPTION], 1);
      if (remainder.isPresent()) {
        return remainder;
      }
      IExpr arg1 = F.evalExpandAll(ast.arg1(), engine);
      IExpr arg2 = F.evalExpandAll(ast.arg2(), engine);
      if (!arg2.isZero() && options[MODULUS_OPTION].isZero()) {
        Optional<IExpr[]> rational = rationalDividend(arg1, arg2, variable, engine);
        if (rational.isPresent()) {
          return rational.get()[1];
        }
      }
      if (arg2.isZero() || notPolynomialDivision(ast, arg1, arg2, engine)) {
        return F.NIL;
      }
      try {
        IExpr option = options[MODULUS_OPTION];
        if (isModpMessage(S.PolynomialRemainder, option)) {
          return F.NIL;
        }
        if (!option.isZero()) {
          Optional<IExpr[]> result = quotientRemainderModInteger(arg1, arg2, variable, option);
          if (result.isPresent()) {
            return result.get()[1];
          }
          return F.NIL;
        }
        IExpr sparse = SparsePolynomials.remainder(arg1, arg2, variable, engine);
        if (sparse.isPresent()) {
          return sparse;
        }
        Optional<IExpr[]> result = quotientRemainder(arg1, arg2, variable);
        if (result.isPresent()) {
          return result.get()[1];
        }

      } catch (

      ArithmeticException aex) {
        // division by zero
        // LOGGER.log(engine.getLogLevel(), S.PolynomialRemainder, aex);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // LOGGER.debug("PolynomialRemainder.evaluate() failed", rex);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Modulus};
      IExpr[] optionValues = new IExpr[] {F.C0};
      setOptions(newSymbol, optionKeys, optionValues);
    }
  }

  /**
   *
   *
   * <h2>PowerExpand</h2>
   *
   * <pre>
   * <code>PowerExpand(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * expands out powers of the form <code>(x^y)^z</code> and <code>(x*y)^z</code> in <code>expr
   * </code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; PowerExpand((a ^ b) ^ c)
   * a^(b*c)
   *
   * &gt;&gt; PowerExpand((a * b) ^ c)
   * a^c*b^c
   * </code>
   * </pre>
   *
   * <p>
   * <code>PowerExpand</code> is not correct without certain assumptions:
   *
   * <pre>
   * <code>&gt;&gt; PowerExpand((x ^ 2) ^ (1/2))
   * x
   * </code>
   * </pre>
   */
  /**
   *
   * <h2>PowerExpand</h2> ... [Keep existing Javadoc] ...
   */
  private static class PowerExpand extends AbstractFunctionOptionEvaluator {

    private static class PowerExpandVisitor extends VisitorExpr {
      final boolean assumptions;

      public PowerExpandVisitor(boolean assumptions) {
        super();
        this.assumptions = assumptions;
      }

      private IExpr powerOfPower(IExpr x1, IExpr z) {
        // Power(x_ ^ y_, z_) -> x ^(y*z)
        IExpr x = x1.base();
        IExpr y = x1.exponent();
        if (assumptions) {
          // E^(2*I*Pi*z*Floor(1/2-Im(y*Log(x))/(2*Pi)))*x^(y*z)
          final IExpr phase =
              y.isReal() ? F.Times(y, F.Arg(x)) : F.Im(F.Times(y, F.Log(x)));
          return F.Times(
              F.Exp(F.Times(F.C2, F.CI, F.Pi, z,
                  F.Floor(F.Plus(F.C1D2,
                      F.Times(F.CN1, F.Power(F.C2Pi, F.CN1), phase))))),
              F.Power(x, F.Times(y, z)));

        }
        return Power(x, Times(y, z));
      }

      /** {@inheritDoc} */
      @Override
      public @AllowNIL IExpr visit2(IExpr head, IExpr arg1) {
        // the Log rules expand their results again: a deep sum of logarithms grows
        EvalEngine.get().checkTimeLimit();
        boolean evaled = false;
        IExpr result = arg1.accept(this);
        if (result.isPresent()) {
          evaled = true;
          arg1 = result;
        }

        if (head == S.Log) {
          if (arg1.isRational()) {
            return powerExpandLogRational((IRational) arg1);
          }
          if (arg1.isPower()) {
            // Log(x_ ^ y_) -> y * Log(x)
            IAST logResult = Times(arg1.exponent(), powerExpand(Log(arg1.base()), assumptions));
            if (assumptions) {
              IAST floorResult = Floor(Divide(F.Subtract(Pi, F.Im(logResult)), F.C2Pi));
              IAST timesResult = Times(C2, I, Pi, floorResult);
              return Plus(logResult, timesResult);
            }
            return logResult;
          }
          if (arg1.isTimes()) {
            IAST timesAST = (IAST) arg1;
            // Log(x_ * y_ * z_) -> Log(x)+Log(y)+Log(z)
            IASTAppendable logResult = F.PlusAlloc(timesAST.size());
            for (int i = 1; i < timesAST.size(); i++) {
              logResult.append(powerExpand(Log(timesAST.get(i)), assumptions));
            }
            // Add exact complex phase correction if Assumptions -> True
            if (assumptions) {
              IASTAppendable sumArgs = F.PlusAlloc(timesAST.size());
              sumArgs.append(Pi);
              for (int i = 1; i < timesAST.size(); i++) {
                sumArgs.append(Negate(Arg(timesAST.get(i))));
              }
              IAST floorResult = Floor(Divide(sumArgs, F.C2Pi));
              IAST timesResult = Times(C2, I, Pi, floorResult);
              logResult.append(timesResult);
            }
            return logResult;
          }
        } else if (head == S.ProductLog) {
          if (arg1.isTimes()) {
            IAST timesAST = (IAST) arg1;
            // ProductLog(x1 * x2 * ... * Exp(x1 * x2 * ...)) -> x1 * x2 * ...
            for (int i = 1; i <= timesAST.argSize(); i++) {
              IExpr factor = timesAST.get(i);

              if (factor.isPower() && factor.base() == S.E) {
                IExpr exponent = factor.exponent();
                // Create a copy of the Times AST and remove the E^y factor
                // oneIdentity1() safely reduces Times(x) to x if only one factor remains
                IExpr restProduct = timesAST.removeAtCopy(i).oneIdentity1();
                if (exponent.equals(restProduct)) {
                  return restProduct;
                }
              }
            }
          }
        }
        if (evaled) {
          return F.unaryAST1(head, arg1);
        }
        return F.NIL;
      // CPD-OFF visitor prologue of two unrelated visitors with different Power rules
      }

      /** {@inheritDoc} */
      @Override
      public @AllowNIL IExpr visit3(IExpr head, IExpr arg1, IExpr arg2) {
        EvalEngine.get().checkTimeLimit();
        boolean evaled = false;
        IExpr x1 = arg1;
        IExpr result = arg1.accept(this);
        if (result.isPresent()) {
          evaled = true;
          x1 = result;
        }
        IExpr x2 = arg2;
        result = arg2.accept(this);
        if (result.isPresent()) {
          evaled = true;
          x2 = result;
        }

        if (head.equals(Power)) {
          if (x1.isTimes()) {
          // CPD-ON
            // Power(x_ * y_, z_) -> x^z * y^z
            IAST timesAST = (IAST) x1;
            IASTAppendable timesResult = F.TimesAlloc(timesAST.size() + (assumptions ? 1 : 0));
            // Recursively PowerExpand the new split terms!
            for (int i = 1; i < timesAST.size(); i++) {
              timesResult.append(powerExpand(Power(timesAST.get(i), x2), assumptions));
            }
            if (assumptions) {
              IASTAppendable plusResult = F.PlusAlloc(timesAST.size());
              plusResult.append(C1D2);
              for (int i = 1; i < timesAST.size(); i++) {
                plusResult.append(Negate(Divide(Arg(timesAST.get(i)), F.C2Pi)));
              }
              IExpr expResult = Power(E, Times(C2, I, Pi, x2, Floor(plusResult)));
              timesResult.append(expResult);
            }
            return timesResult;
          }
          if (x1.isPower()) {
            return powerOfPower(x1, x2);
          }
        }
        if (evaled) {
          return F.binaryAST2(head, x1, x2);
        }
        return F.NIL;
      }
    }


    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr arg1 = ast.arg1();
      IAST tempAST = CompareUtil.threadListLogicEquationOperators(arg1, ast, 1);
      if (tempAST.isPresent()) {
        return tempAST;
      }
      if (arg1.isAST()) {
        if (options[0].isAST()) {
          // what the assumptions decide, Sqrt(x^2) is Abs(x) for a real x, and then the expansion
          // which holds for all values
          final IExpr refined = engine.evaluate(F.Refine(arg1, options[0]));
          return refined.isAST() ? engine.evaluate(
              F.Refine(powerExpand((IAST) refined, true).orElse(refined), options[0])) : refined;
        }
        return powerExpand((IAST) arg1, options[0].isTrue());
      }
      return arg1;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /** {@inheritDoc} */
    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.Assumptions};
      IExpr[] optionValues = new IExpr[] {S.Automatic};
      setOptions(newSymbol, optionKeys, optionValues);
    }

  }

  /**
   *
   *
   * <h2>Together</h2>
   *
   * <pre>
   * <code>Together(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * writes sums of fractions in <code>expr</code> together.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt;&gt; Together(a/b+x/y)
   * (a*y+b*x)*b^(-1)*y^(-1)
   *
   * &gt;&gt; Together(a / c + b / c)
   * (a+b)/c
   * </code>
   * </pre>
   *
   * <p>
   * <code>Together</code> operates on lists:
   *
   * <pre>
   * <code>&gt;&gt; Together({x / (y+1) + x / (y+1)^2})
   * {x (2 + y) / (1 + y) ^ 2}
   * </code>
   * </pre>
   *
   * <p>
   * But it does not touch other functions:
   *
   * <pre>
   * <code>&gt;&gt; Together(f(a / c + b / c))
   * f(a/c+b/c)
   * &gt;&gt; f(x)/x+f(x)/x^2//Together
   * f(x)/x^2+f(x)/x
   * </code>
   * </pre>
   */
  public static class Together extends AbstractFunctionEvaluator {

    @Override
    public boolean isResultRemembered() {
      return true;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IAST list = CompareUtil.threadListLogicEquationRuleOperators(arg1, ast, 1);
      if (list.isPresent()) {
        return list;
      }
      if (ast.isAST2()) {
        IExpr byOption = trigOrExtension(S.Together, arg1, ast.arg2(), engine);
        if (byOption != null) {
          return byOption;
        }
        IExpr modulus = modulusOption(ast, engine);
        if (modulus.isNIL()) {
          return F.NIL;
        }
        if (!modulus.isZero()) {
          if (arg1.isPower() && arg1.base().isPlus() && arg1.exponent().isInteger()
              && arg1.exponent().isPositive()) {
            // the power of a sum isn't expanded
            return F.Power(ast.setAtCopy(1, arg1.base()), arg1.exponent());
          }
          return arg1.isRational() ? residue((IRational) arg1, modulus, S.Together, engine)
              : togetherModulus(S.Together, arg1, modulus, engine);
        }
      }
      if (arg1.isAST()) {
        IExpr withStrings = AlgebraUtil.evaluateWithStringGenerators(ast, engine);
        if (withStrings.isPresent()) {
          return withStrings;
        }
        IExpr radicals = withoutRadicalContent(arg1, engine);
        if (radicals.isPresent()) {
          arg1 = engine.evaluate(radicals);
          if (!arg1.isAST()) {
            return arg1;
          }
        }
        if (arg1.isPlus()) {
          IExpr multiple = multipleOfRadical((IAST) arg1, engine);
          if (multiple.isPresent()) {
            arg1 = multiple;
            if (!arg1.isAST()) {
              return arg1;
            }
          }
        }
        if (arg1.isPlus()) {
          IExpr quotients = sameNumericDenominators((IAST) arg1, engine);
          if (quotients.isPresent()) {
            arg1 = quotients;
            if (!arg1.isAST()) {
              return arg1;
            }
          }
        }
        if (arg1.isPlus()) {
          IExpr powers = togetherIntegerPowers((IAST) arg1, engine);
          if (powers.isPresent()) {
            arg1 = powers;
            if (!arg1.isAST()) {
              return arg1;
            }
          }
        }
        IExpr together = engine.evaluate(AlgebraUtil.togetherExpr(arg1, engine));
        IExpr shared = cancelSharedRadical(together, engine);
        if (shared.isPresent()) {
          together = shared;
        }
        if ((together.isTimes() || together.isPower())
            && hasUnexpandedSumFactor(together, engine)) {
          // b/(b*(b*e)/(b*(1-e)+b*e)-...) is b/(b*(1-e)+b*e) after one pass, and 1 after two
          together = engine.evaluate(AlgebraUtil.togetherExpr(together, engine));
        }
        if ((arg1.isTimes() || arg1.isPower())
            && AlgebraUtil.isSameDenominator(arg1, together, engine)
            && !hasUnexpandedSumFactor(arg1, engine)) {
          // one fraction with nothing to cancel keeps the factors of its numerator and
          // denominator, with their numeric contents merged
          IExpr reduced = AlgebraUtil.reducedFraction(arg1, engine);
          if (reduced.isPresent()) {
            return commonRadicals(reduced, engine);
          }
        }
        if (arg1.isPlus()) {
          // a sum over a common denominator gets a rational number in place of its radicals
          IExpr rationalized = rationalDenominator(together, engine);
          if (rationalized.isPresent()) {
            return rationalized;
          }
        }
        together = commonPowers(together, engine);
        together = commonRadicals(together, engine);
        if (together.isPlus() && together.leafCount() <= Config.MAX_FACTOR_LEAFCOUNT
            && ((IAST) together).exists(
                x -> x.isTimes() && x.first().isNumber() && ((IAST) x).exists(IExpr::isPlus))) {
          // a numeric content kept as a factor hides terms which cancel: 2*(b+c)*d-2*b*d-2*c*d
          IExpr expanded = F.evalExpand(together);
          if (expanded.leafCount() < together.leafCount()) {
            return expanded;
          }
        }
        // every other fraction gets the same form as a reduced fraction which is given directly
        if (together.isTimes() || together.isPower()) {
          return AlgebraUtil.reducedFraction(together, engine).orElse(together);
        }
        return together;
      }
      return arg1;
    }

    /**
     * The sum of multiples of one radical: <code>Sqrt(2/3)+Sqrt(3/2)</code> is
     * <code>5/Sqrt(6)</code>.
     *
     * @return {@link F#NIL} if <code>sum</code> isn't a number or has several radicals
     */
    public static @AllowNIL IExpr multipleOfRadical(IAST sum, EvalEngine engine) {
      return !sum.isFree(x -> isPositiveRadical(x), false) && sum.isNumericFunction()
          ? Factor.factorRadicalGenerators(sum, false, true, engine)
          : F.NIL;
    }

    /** Whether every term is a rational multiple of radicals of positive rational numbers. */
    public static boolean isSumOfRadicals(IAST sum) {
      return sum.forAll(term -> isPositiveRadical(term) || term.isTimes()
          && ((IAST) term).forAll(x -> x.isRational() || isPositiveRadical(x)));
    }

    /** <code>1/(a+b)^n</code> for a positive integer <code>n</code>. */
    private static boolean isReciprocalOfSum(IExpr factor) {
      return factor.isPower() && factor.base().isPlus() && factor.exponent().isInteger()
          && factor.exponent().isNegative();
    }

    /**
     * Add the quotients of a number whose denominators are rational multiples of the same sum:
     * <code>1/(1/2+Sqrt(2))+1/(1+2*Sqrt(2))</code> is <code>3/(1+2*Sqrt(2))</code>. The common
     * denominator doesn't see it, because the radicals are coefficients and no variables.
     *
     * @return {@link F#NIL} if <code>sum</code> isn't an exact number, has {@link S#Root} objects,
     *         whose products make the numerators large, or no two terms share a denominator
     */
    public static @AllowNIL IExpr sameNumericDenominators(IAST sum, EvalEngine engine) {
      if (sum.count(x -> isReciprocalOfSum(x)
          || x.isTimes() && ((IAST) x).exists(Together::isReciprocalOfSum)) < 2
          || !sum.isNumericFunction(true)
          || !sum.isFree(x -> x.isInexactNumber() || x.isAST(S.Root), false)) {
        return F.NIL;
      }
      final Map<IExpr, IASTAppendable> numerators = new LinkedHashMap<IExpr, IASTAppendable>();
      final IASTAppendable others = F.PlusAlloc(sum.argSize());
      int quotients = 0;
      for (IExpr term : sum) {
        final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
        final int i = factors.indexOf(Together::isReciprocalOfSum);
        final IExpr[] parts = i > 0
            ? AlgebraUtil.primitiveWithPositiveLead((IAST) factors.get(i).base(), engine)
            : null;
        if (parts == null) {
          others.append(term);
          continue;
        }
        final IExpr exponent = factors.get(i).exponent();
        numerators.computeIfAbsent(F.Power(parts[1], exponent), d -> F.PlusAlloc(4)).append(
            F.Times(F.Power(parts[0], exponent), factors.removeAtCopy(i).oneIdentity1()));
        quotients++;
      }
      if (numerators.size() == quotients) {
        return F.NIL;
      }
      for (Map.Entry<IExpr, IASTAppendable> entry : numerators.entrySet()) {
        final IExpr denominator = entry.getKey();
        final IExpr numerator = engine.evaluate(F.Expand(entry.getValue()));
        final IExpr[] parts = numerator.isPlus()
            ? AlgebraUtil.primitiveWithPositiveLead((IAST) numerator, engine)
            : null;
        others.append(parts != null && parts[1].equals(denominator.base())
            ? F.Times(parts[0], F.Power(parts[1], F.Plus(F.C1, denominator.exponent())))
            : F.Times(numerator, denominator));
      }
      return engine.evaluate(others);
    }

    /**
     * Cancel a radical <code>p^r</code> of a sum <code>p</code> which every term of the numerator
     * shares with the power of <code>p</code>, or of a rational multiple of <code>p</code>, in the
     * denominator: <code>(a*Sqrt(1+c)+b*Sqrt(1+c))/(2+2*c)</code> is
     * <code>(a+b)/(2*Sqrt(1+c))</code>.
     *
     * @return {@link F#NIL} if there is no shared radical
     */
    private static @AllowNIL IExpr cancelSharedRadical(IExpr fraction, EvalEngine engine) {
      if (!fraction.isTimes()) {
        return F.NIL;
      }
      IAST factors = (IAST) fraction;
      for (int j = 1; j < factors.size(); j++) {
        if (!factors.get(j).isPlus()) {
          continue;
        }
        IAST sum = (IAST) factors.get(j);
        IExpr radical = radicalFactor(sum.arg1());
        if (radical.isNIL() || !sum.forAll(term -> {
          IExpr other = radicalFactor(term);
          return other.isPresent() && other.equals(radical);
        })) {
          continue;
        }
        final IExpr p = radical.base();
        for (int i = 1; i < factors.size(); i++) {
          IExpr factor = factors.get(i);
          if (!factor.isPower() || !factor.base().isPlus() || !factor.exponent().isInteger()
              || !factor.exponent().isNegative()) {
            continue;
          }
          IExpr multiple = factor.base().equals(p) ? F.C1
              : engine.evaluate(F.Cancel(F.Divide(factor.base(), p)));
          if (!multiple.isRational()) {
            continue;
          }
          IExpr inverse = engine.evaluate(F.Power(radical, F.CN1));
          IASTAppendable result = factors.copyAppendable();
          result.set(j, engine.evaluate(sum.map(term -> F.Times(inverse, term), 1)));
          result.set(i, F.Power(p, F.Plus(factor.exponent(), radical.exponent())));
          if (!multiple.isOne()) {
            result.append(F.Power(multiple, factor.exponent()));
          }
          return engine.evaluate(result);
        }
      }
      return F.NIL;
    }

    /**
     * The first factor <code>p^r</code> of <code>term</code> with a sum <code>p</code> and
     * <code>0 &lt; r &lt; 1</code>.
     */
    private static @AllowNIL IExpr radicalFactor(IExpr term) {
      for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
        if (factor.isPower() && factor.base().isPlus() && factor.exponent().isFraction()
            && factor.exponent().isPositive()
            && ((IRational) factor.exponent()).isLT(F.C1)) {
          return factor;
        }
      }
      return F.NIL;
    }

    /**
     * Take the numeric content of the base of a radical out of the radical:
     * <code>Sqrt(4+4*c)</code> becomes <code>2*Sqrt(1+c)</code> and <code>Sqrt(2+2*c)</code> becomes
     * <code>Sqrt(2)*Sqrt(1+c)</code>, so that radicals of the same sum agree and cancel. The content
     * is positive, which keeps the principal branch. Only the radicals which are reached through
     * sums, products and powers are rewritten, so that held arguments and the arguments of other
     * functions stay as they are.
     *
     * @return {@link F#NIL} if there is no such radical
     */
    private static @AllowNIL IExpr withoutRadicalContent(IExpr expr, EvalEngine engine) {
      if (!expr.isPlus() && !expr.isTimes() && !expr.isPower()) {
        return F.NIL;
      }
      IExpr radical = radicalWithoutContent(expr, engine);
      if (radical.isPresent()) {
        return radical;
      }
      return ((IAST) expr).map(x -> withoutRadicalContent(x, engine), 1);
    }

    /**
     * <code>p^r</code> with the numeric content of the sum <code>p</code> taken out of the radical.
     *
     * @return {@link F#NIL} if <code>x</code> isn't such a radical
     */
    private static @AllowNIL IExpr radicalWithoutContent(IExpr x, EvalEngine engine) {
      if (!x.isPower() || !x.base().isPlus() || !x.exponent().isFraction()
          || x.base().isNumericFunction(true)) {
        // a radical of constants keeps its form
        return F.NIL;
      }
      IAST sum = (IAST) x.base();
      IInteger numerators = F.C0;
      IInteger denominators = F.C1;
      for (IExpr term : sum) {
        IExpr coefficient = term.isRational() ? term
            : term.isTimes() && term.first().isRational() ? term.first() : F.C1;
        IRational value = (IRational) coefficient;
        numerators = numerators.gcd(value.numerator());
        denominators = denominators.lcm(value.denominator());
      }
      IExpr content = engine.evaluate(F.Divide(numerators, denominators));
      if (content.isZero() || content.isOne()) {
        return F.NIL;
      }
      IExpr root = engine.evaluate(F.Power(content, x.exponent()));
      IExpr inverse = engine.evaluate(F.Power(content, F.CN1));
      IExpr reduced = engine.evaluate(sum.map(term -> F.Times(inverse, term), 1));
      return F.Times(root, F.Power(reduced, x.exponent()));
    }

    /**
     * Whether a factor of the numerator or the denominator of <code>fraction</code> is a sum which
     * expands to another form: <code>b*(1-e)+b*e</code> is <code>b</code>, so
     * <code>1/(b*(1-e)+b*e)</code> is not kept as a fraction with nothing to cancel.
     */
    /**
     * Write every integer power <code>b^n</code> in the terms of <code>sum</code>, whose base
     * <code>b</code> is a sum with a symbolic denominator, as <code>Together(b)^n</code>: one
     * fraction, whose denominator is then a factor of the common denominator of the sum.
     * <code>(1+1/x)^2+1</code> becomes <code>(1+x)^2/x^2+1</code>, and
     * <code>Together(1/(1+1/x)^3+x)</code> gets the denominator <code>(1+x)^3</code>.
     *
     * @return {@link F#NIL} if there is no such power
     */
    private static @AllowNIL IExpr togetherIntegerPowers(IAST sum, EvalEngine engine) {
      IASTMutable result = F.NIL;
      for (int i = 1; i < sum.size(); i++) {
        final IExpr term = sum.get(i);
        IExpr newTerm = F.NIL;
        if (term.isTimes()) {
          IASTMutable factors = F.NIL;
          for (int j = 1; j < term.size(); j++) {
            IExpr power = togetherIntegerPower(term.getAt(j), engine);
            if (power.isPresent()) {
              if (factors.isNIL()) {
                factors = ((IAST) term).copy();
              }
              factors.set(j, power);
            }
          }
          newTerm = factors;
        } else {
          newTerm = togetherIntegerPower(term, engine);
        }
        if (newTerm.isPresent()) {
          if (result.isNIL()) {
            result = sum.copy();
          }
          result.set(i, newTerm);
        }
      }
      return result.isPresent() ? engine.evaluate(result) : F.NIL;
    }

    /**
     * <code>Together(b)^n</code> for a power <code>b^n</code> with an integer exponent and a sum
     * <code>b</code> which has a symbolic denominator, see
     * {@link #togetherIntegerPowers(IAST, EvalEngine)}.
     */
    private static @AllowNIL IExpr togetherIntegerPower(IExpr factor, EvalEngine engine) {
      if (factor.isPower() && factor.exponent().isInteger() && factor.base().isPlus()
          && factor.base().has(x -> x.isPower() && x.exponent().isNegativeResult()
              && !x.base().isNumber(), false)) {
        IExpr base = S.Together.of(engine, factor.base());
        if (!base.equals(factor.base())) {
          return F.Power(base, factor.exponent());
        }
      }
      return F.NIL;
    }

    /** Has a term of <code>sum</code> a sum as a factor or as the base of a power? */
    private static boolean hasProductOfSum(IAST sum) {
      return sum.exists(term -> {
        if (term.isPower()) {
          return term.base().isPlus();
        }
        return term.isTimes() && ((IAST) term)
            .exists(factor -> factor.isPlus() || (factor.isPower() && factor.base().isPlus()));
      });
    }

    private static boolean hasUnexpandedSumFactor(IExpr fraction, EvalEngine engine) {
      for (IExpr part : new IExpr[] {engine.evaluate(F.Numerator(fraction)),
          engine.evaluate(F.Denominator(fraction))}) {
        IAST factors = part.isTimes() ? (IAST) part : F.Times(part);
        for (IExpr factor : factors) {
          IExpr base = factor.isPower() ? factor.base() : factor;
          if (base.isPlus() && hasProductOfSum((IAST) base)
              && !engine.evaluate(F.Expand(base)).equals(base)) {
            return true;
          }
        }
      }
      return false;
    }

    /**
     * Takes the powers out of a sum which all its terms have, with exponents which differ by an
     * integer: <code>2^n+2^(n+1)</code> is <code>3*2^n</code>, <code>x^n+x^(n+1)</code> is
     * <code>x^n*(1+x)</code>. A sum which is a factor of a product is treated alike.
     */
    public static @AllowNIL IExpr commonPowers(IExpr expr, EvalEngine engine) {
      if (expr.isPlus()) {
        return commonPowersOfSum((IAST) expr, engine).orElse(expr);
      }
      if (expr.isTimes()) {
        IAST times = (IAST) expr;
        IASTMutable result = F.NIL;
        for (int i = 1; i < times.size(); i++) {
          if (times.get(i).isPlus()) {
            IExpr factored = commonPowersOfSum((IAST) times.get(i), engine);
            if (factored.isPresent()) {
              if (result.isNIL()) {
                result = times.copy();
              }
              result.set(i, factored);
            }
          }
        }
        return result.isPresent() ? engine.evaluate(result) : expr;
      }
      return expr;
    }

    /**
     * Take the radicals of rational numbers which all terms of the numerator have out of it:
     * <code>(Sqrt(3)+Sqrt(3)*x)/x</code> is <code>(Sqrt(3)*(1+x))/x</code>.
     *
     * @return <code>expr</code> if it is no fraction with such a numerator
     */
    private static IExpr commonRadicals(IExpr expr, EvalEngine engine) {
      if (!expr.isTimes() || !((IAST) expr)
          .exists(x -> x.isPower() && x.exponent().isNegative() && !x.base().isNumber())) {
        return expr;
      }
      final IAST times = (IAST) expr;
      for (int i = 1; i < times.size(); i++) {
        if (!times.get(i).isPlus()) {
          continue;
        }
        final IAST sum = (IAST) times.get(i);
        IAST common = radicalsOfTerm(sum.arg1());
        for (int j = 2; j < sum.size() && !common.isEmpty(); j++) {
          final IAST radicals = radicalsOfTerm(sum.get(j));
          common = common.select(x -> radicals.contains(x));
        }
        if (!common.isEmpty()) {
          final IAST radicals = common;
          IExpr rest = engine.evaluate(sum.map(term -> term.isTimes()
              ? ((IAST) term).select(x -> !radicals.contains(x)).oneIdentity1()
              : F.C1));
          rest = engine.evaluate(F.FactorTerms(rest));
          IASTAppendable result = times.removeAtClone(i);
          result.appendArgs(radicals);
          result.append(rest);
          return engine.evaluate(result);
        }
      }
      return expr;
    }

    private static IAST radicalsOfTerm(IExpr term) {
      return (term.isTimes() ? ((IAST) term).setAtCopy(0, S.List) : F.List(term))
          .select(x -> isPositiveRadical(x));
    }

    /**
     * The factor <code>b^e</code> of a term with the exponent expanded, if a multiple of a sum hides
     * the number in it: <code>b^(1/2*(-4+p))</code> is <code>b^(-2+p/2)</code>.
     */
    private static IExpr withExpandedExponent(IExpr factor) {
      if (factor.isPower() && (hasSum(factor.exponent())
          || (factor.exponent().isPlus() && ((IAST) factor.exponent()).exists(Together::hasSum)))) {
        final IExpr exponent = F.evalExpand(factor.exponent());
        if (exponent.isPlus() && exponent.first().isRational()) {
          return F.Power(factor.base(), exponent);
        }
      }
      return factor;
    }

    /** Is this a product with a sum as a factor? */
    private static boolean hasSum(IExpr expr) {
      return expr.isTimes() && ((IAST) expr).exists(IExpr::isPlus);
    }

    private static @AllowNIL IExpr commonPowersOfSum(IAST plusAST, EvalEngine engine) {
      final IAST sum = plusAST.map(term -> term.isTimes()
          ? ((IAST) term).map(Together::withExpandedExponent, 1) : withExpandedExponent(term), 1);
      java.util.Map<IExpr, IRational> common = null;
      final java.util.Set<IExpr> varying = new java.util.HashSet<IExpr>();
      for (IExpr term : sum) {
        java.util.Map<IExpr, IRational> powers = new java.util.HashMap<IExpr, IRational>();
        for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
          if (factor.isPower() && !factor.exponent().isNumber()) {
            IExpr exponent = factor.exponent();
            IRational offset = F.C0;
            IExpr symbolic = exponent;
            if (exponent.isPlus() && exponent.first().isRational()) {
              offset = (IRational) exponent.first();
              symbolic = ((IAST) exponent).rest().oneIdentity0();
            }
            powers.put(F.List(factor.base(), symbolic), offset);
          }
        }
        if (common == null) {
          common = powers;
        } else {
          final java.util.Map<IExpr, IRational> next = powers;
          common.entrySet().removeIf(entry -> {
            IRational other = next.get(entry.getKey());
            return other == null || !entry.getValue().subtract(other).isInteger();
          });
          common.forEach((key, offset) -> {
            if (!next.get(key).equals(offset)) {
              varying.add(key);
            }
          });
          common.replaceAll((key, offset) -> {
            IRational other = next.get(key);
            return other.isLT(offset) ? other : offset;
          });
        }
        if (common.isEmpty()) {
          return F.NIL;
        }
      }
      // with equal exponents in every term it is a common factor, which Together leaves alone
      if (!common.keySet().stream().anyMatch(varying::contains)) {
        return F.NIL;
      }
      IASTAppendable factor = F.TimesAlloc(common.size());
      common.forEach((key, offset) -> factor.append(
          F.Power(key.first(), F.Plus(key.second(), offset))));
      IExpr g = engine.evaluate(factor.oneIdentity1());
      IExpr inverse = engine.evaluate(F.Power(g, F.CN1));
      IExpr rest = engine.evaluate(sum.map(term -> F.Times(term, inverse)));
      return engine.evaluate(F.Times(g, rest));
    }

    /**
     * Multiply numerator and denominator of the fraction by <code>p^(Ceiling(r)-r)</code> for every
     * factor <code>p^r</code> of the denominator with a positive integer <code>p</code> and a
     * rational, non-integer exponent <code>r</code>: <code>(Sqrt(3)*a+b)/Sqrt(3)</code> becomes
     * <code>(3*a+Sqrt(3)*b)/3</code>.
     *
     * @return {@link F#NIL} if the denominator has no such factor
     */
    private static @AllowNIL IExpr rationalDenominator(IExpr fraction, EvalEngine engine) {
      IExpr denominator = engine.evaluate(F.Denominator(fraction));
      IAST factors = denominator.isTimes() ? (IAST) denominator : F.list(denominator);
      IASTAppendable multiplier = F.TimesAlloc(factors.argSize());
      for (IExpr factor : factors) {
        if (factor.isPower() && factor.base().isInteger() && factor.base().isPositive()
            && factor.exponent().isFraction() && factor.exponent().isPositive()) {
          IRational exponent = (IRational) factor.exponent();
          multiplier.append(F.Power(factor.base(),
              F.Subtract(exponent.ceilFraction(), exponent)));
        } else if (!factor.isFree(x -> x.isPower() && x.base().isNumber()
            && x.exponent().isFraction(), true)) {
          // a radical in another factor, like 1+2*Sqrt(2), stays in the denominator anyway
          return F.NIL;
        }
      }
      if (multiplier.argSize() == 0) {
        return F.NIL;
      }
      IExpr numerator =
          engine.evaluate(F.Expand(F.Times(F.Numerator(fraction), multiplier.oneIdentity1())));
      IExpr rationalDenominator =
          engine.evaluate(F.Times(denominator, multiplier.oneIdentity1()));
      return engine.evaluate(F.Times(numerator, F.Power(rationalDenominator, F.CN1)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }



    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, rationalFunctionOptions());
    }
  }

  /**
   *
   *
   * <h2>Variables</h2>
   *
   * <pre>
   * <code>Variables[expr]
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives a list of the variables that appear in the polynomial <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Variables(a x^2 + b x + c)
   * {a,b,c,x}
   *
   * &gt;&gt; Variables({a + b x, c y^2 + x/2})
   * {a,b,c,x,y}
   *
   * &gt;&gt; Variables(x + Sin(y))
   * {x,Sin(y)}
   * </code>
   * </pre>
   */
  private static class Variables extends AbstractFunctionEvaluator {

    /**
     * The expression with the numbers of its polynomial parts reduced modulo <code>modulus</code>,
     * so that a term with a vanishing coefficient doesn't count.
     */
    private static IExpr reduced(IExpr expr, IInteger modulus, EvalEngine engine) {
      if (expr.isList()) {
        return ((IAST) expr).map(x -> reduced(x, modulus, engine));
      }
      try {
        IAST varList = VariablesSet.getAlgebraicVariables(expr);
        if (varList.argSize() > 0) {
          return JASModular.ofRing(modulus.abs(), varList).reduce(F.evalExpandAll(expr, engine));
        }
      } catch (JASConversionException | ArithmeticException e) {
        // not a polynomial in the variables
      }
      return expr;
    }

    /** A relation or a logical function: it has no variables of a polynomial. */
    private static boolean isStatement(IExpr expr) {
      return expr.isAST() && (expr.isRelationalBinary() || expr.isAnd() || expr.isOr()
          || expr.isNot() || expr.isAST(S.Unequal) || expr.isAST(S.Inequality));
    }

    /**
     * Collect the elements of the nested lists of <code>expr</code> which are no polynomials: a
     * string or an association stands for itself, a statement has no variables.
     *
     * @return <code>true</code> if there is no such element
     */
    private static boolean collectAtoms(IExpr expr, java.util.Set<IExpr> set,
        IASTAppendable polynomials) {
      if (expr.isList()) {
        boolean onlyPolynomials = true;
        for (IExpr element : (IAST) expr) {
          onlyPolynomials &= collectAtoms(element, set, polynomials);
        }
        return onlyPolynomials;
      }
      if (expr.isString() || expr.isAssociation()) {
        set.add(expr);
        return false;
      }
      if (isStatement(expr)) {
        return false;
      }
      polynomials.append(expr);
      return true;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST2()) {
        final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine);
        if (options.isInvalidPosition(1)) {
          return options.printNonopt(ast, 1, engine);
        }
        IExpr modulus = options.getOption(S.Modulus);
        if (modulus.isInteger() && !modulus.isZero()) {
          arg1 = reduced(arg1, (IInteger) modulus, engine);
        } else if (!modulus.isZero()) {
          return F.NIL;
        }
      }
      if (arg1.isList() || arg1.isString() || arg1.isAssociation() || isStatement(arg1)) {
        final java.util.TreeSet<IExpr> set = new java.util.TreeSet<IExpr>();
        IASTAppendable polynomials = F.ListAlloc();
        if (!collectAtoms(arg1, set, polynomials)) {
          for (IExpr variable : (IAST) engine.evaluate(F.Variables(polynomials))) {
            set.add(variable);
          }
          return F.List(set.toArray(new IExpr[0]));
        }
      }
      IAST variables = VariablesSet.getAlgebraicVariables(arg1);
      if (!variables.exists(x -> x.isPower() && !x.exponent().isNumber())) {
        return variables;
      }
      // b^(n+k*t) is b^n*(b^t)^k: x^(1+e) has the generators x and x^e
      java.util.TreeSet<IExpr> generators = new java.util.TreeSet<IExpr>();
      for (IExpr variable : variables) {
        if (variable.isPower() && !variable.exponent().isNumber()) {
          IExpr base = variable.base();
          IExpr exponent = variable.exponent();
          IAST terms = exponent.isPlus() ? (IAST) exponent : F.list(exponent);
          for (IExpr term : terms) {
            if (term.isInteger()) {
              for (IExpr x : VariablesSet.getAlgebraicVariables(base)) {
                generators.add(x);
              }
            } else if (term.isTimes() && term.first().isInteger()) {
              generators.add(engine.evaluate(F.Power(base, term.rest().oneIdentity1())));
            } else {
              generators.add(engine.evaluate(F.Power(base, term)));
            }
          }
        } else {
          generators.add(variable);
        }
      }
      return F.List(generators.toArray(new IExpr[0]));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.Modulus, F.C0)));
    }

  }

  private final static int MODULUS_OPTION = 0;

  /**
   * The GCD algorithms other than {@link UnivariateModularGCD} take a step for every degree.
   *
   * @throws ArithmeticException if the polynomial has a degree above
   *         {@link UnivariateModularGCD#DENSE_DEGREE_LIMIT} in a variable
   */
  private static void checkDenseDegree(GenPolynomial<?> polynomial) {
    if (polynomial.degree() > UnivariateModularGCD.DENSE_DEGREE_LIMIT) {
      throw new ArithmeticException("degree too large");
    }
  }

  /**
   * The polynomial with rational coefficients of an expanded argument of <code>PolynomialGCD</code>
   * or <code>PolynomialLCM</code>.
   *
   * @return <code>null</code> if it is no such polynomial
   * @throws ArithmeticException if it has an integer exponent beyond <code>long</code>
   */
  private static GenPolynomial<BigRational> rationalPolynomial(JASConvert<BigRational> jas,
      IExpr expr) {
    try {
      GenPolynomial<BigRational> polynomial = jas.expr2JAS(expr, false);
      if (polynomial != null) {
        return polynomial;
      }
    } catch (ClassCastException | JASConversionException e) {
      // no polynomial with rational coefficients
    }
    checkExponentsAreLong(expr);
    return null;
  }

  /**
   * An integer exponent which isn't a <code>long</code>, like in <code>x^(10^30)</code>, gives no
   * polynomial which the GCD algorithms can work with; the GCD isn't <code>1</code> because of
   * that.
   *
   * @throws ArithmeticException if the expression contains such a power
   */
  private static void checkExponentsAreLong(IExpr expr) {
    if (expr.has(x -> x.isPower() && x.exponent().isInteger()
        && x.exponent().toLongDefault() == Config.INVALID_LONG, false)) {
      throw new ArithmeticException("exponent too large");
    }
  }

  private static boolean checkPolyStruct(final IAST ast, EvalEngine engine) {
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      if (i == ast.argSize()) {
        if (arg.isRuleAST()) {
          // an option rule is used as last arg
          continue;
        }
      }
      if (!arg.isPolynomialStruct()) {
        // `1` is not a polynomial.
        Errors.printMessage(ast.topHead(), "poly", F.list(arg), engine);
        return false;
      }
    }
    return true;
  }

  /**
   * Reduces the integer coefficients of an already-expanded polynomial expression modulo
   * {@code modulus}.
   *
   * <p>
   * First attempts a lossless round-trip through {@link JASModular} (polynomial ring over Z/pZ).
   * Falls back to a simple tree walk that replaces every {@link IInteger} leaf {@code n} with
   * {@code n mod modulus} when JAS conversion is not possible (e.g. non-polynomial expressions).
   *
   * @param expr the expanded expression whose coefficients are to be reduced
   * @param modulus a positive integer modulus (must be &gt; 0)
   * @param engine the evaluation engine used for simplification after substitution
   * @return the expression with all integer coefficients reduced modulo {@code modulus}
   */
  /**
   * Reduces integer coefficients of an already-expanded expression modulo {@code modulus}.
   *
   * <p>
   * First tries a lossless round-trip through {@link JASModular} for pure polynomial expressions.
   * Falls back to {@link #reduceCoefficients} when JAS conversion fails (e.g. the expression
   * contains function calls like {@code Sin}, {@code Cos}).
   *
   * @param expr the expanded expression whose coefficients are to be reduced
   * @param modulus a positive integer modulus (&gt; 0)
   * @param engine the evaluation engine used for simplification
   * @return the expression with all integer coefficients reduced modulo {@code modulus}
   */
  public static IExpr expandModReduce(IExpr expr, IInteger modulus, EvalEngine engine) {
    if (!modulus.isPositive()) {
      // The contract above says positive, and everything below relies on it: IInteger#mod answers
      // an ArithmeticException for a modulus of zero or less rather than a residue. WMA
      // leaves the expression alone for such a Modulus rather than reporting it, so ExpandAll(2,
      // Modulus->-1) is 2.
      return expr;
    }
    VariablesSet varSet = new VariablesSet(expr);
    IAST varList = varSet.getVarList();
    if (varList.argSize() > 0) {
      try {
        return JASModular.ofRing(modulus, varList).reduce(expr);
      } catch (JASConversionException | ArithmeticException e) {
        // fall through to structural reduction
      }
    }
    return reduceCoefficients(expr, modulus, engine);
  }

  public static void initialize() {
    Initializer.init();
  }

  /**
   * Print message <code>The value of the option `1` should be a prime number or zero.</code>, if
   * option is not zero or prime.
   * 
   * @param option
   * @return <code>true</code> if the &quot;modp&quot; message was printed
   */
  private static boolean isModpMessage(IBuiltInSymbol symbol, IExpr option) {
    return JASModular.isModpMessage(symbol, option);
  }

  /** Whether <code>option</code> is the rule <code>Trig-&gt;True</code>. */
  private static boolean isTrigTrue(IExpr option) {
    return option.isRuleAST() && option.first() == S.Trig && option.second().isTrue();
  }

  /**
   * <code>Cancel</code> or <code>Together</code> with <code>Trig-&gt;True</code>: the multiple
   * angles are expanded and the expression is treated as a rational function of the sine and the
   * cosine of each angle, which are symbols during the operation so that <code>1/Sin(x)</code>
   * stays a fraction.
   */
  private static @AllowNIL IExpr trigRationalFunction(IBuiltInSymbol head, IExpr arg1, EvalEngine engine) {
    // the heads with the powers of the sine and the cosine they are; the hyperbolic ones last
    final IExpr[][] powers = {//
        {S.Sin, F.C1, F.C0}, {S.Cos, F.C0, F.C1}, {S.Tan, F.C1, F.CN1}, {S.Cot, F.CN1, F.C1},
        {S.Sec, F.C0, F.CN1}, {S.Csc, F.CN1, F.C0}, //
        {S.Sinh, F.C1, F.C0}, {S.Cosh, F.C0, F.C1}, {S.Tanh, F.C1, F.CN1}, {S.Coth, F.CN1, F.C1},
        {S.Sech, F.C0, F.CN1}, {S.Csch, F.CN1, F.C0}};
    IExpr expanded = TrigExpand.trigExpand(arg1, engine);
    java.util.Map<IExpr, IExpr> forward = new java.util.HashMap<IExpr, IExpr>();
    IASTAppendable backward = F.ListAlloc(4);
    java.util.function.Function<IExpr, IExpr> mask = kernel -> forward.computeIfAbsent(kernel, k -> {
      IExpr dummy = F.Dummy("$t" + (forward.size() + 1));
      backward.append(F.Rule(dummy, k));
      return dummy;
    });
    IExpr masked = expanded.replaceAll(x -> {
      if (x.isAST1()) {
        for (int i = 0; i < powers.length; i++) {
          if (x.head() == powers[i][0]) {
            IExpr sin = mask.apply(F.unaryAST1(i < 6 ? S.Sin : S.Sinh, x.first()));
            IExpr cos = mask.apply(F.unaryAST1(i < 6 ? S.Cos : S.Cosh, x.first()));
            return F.Times(F.Power(sin, powers[i][1]), F.Power(cos, powers[i][2]));
          }
        }
      }
      return F.NIL;
    }).orElse(expanded);
    IExpr rational = engine.evaluate(F.unaryAST1(head, masked));
    return engine.evaluate(F.ReplaceAll(rational, backward));
  }

  /**
   * <code>Cancel</code> or <code>Together</code> with the option <code>Trig -&gt; True</code> or
   * <code>Extension -&gt; ext</code>.
   *
   * @return <code>null</code> if <code>option</code> is neither of them
   */
  private static IExpr trigOrExtension(IBuiltInSymbol head, IExpr expr, IExpr option,
      EvalEngine engine) {
    if (isTrigTrue(option)) {
      return trigRationalFunction(head, expr, engine);
    }
    if (isExtension(option)) {
      return cancelOverExtension(expr, option.second(), engine);
    }
    return null;
  }

  /** An option <code>Extension -&gt; ext</code> with an extension other than None. */
  private static boolean isExtension(IExpr option) {
    return option.isRuleAST() && option.first() == S.Extension && option.second() != S.None
        && !option.second().isFalse();
  }

  /**
   * The fraction with the common factors of numerator and denominator over the field extended by
   * <code>extension</code> cancelled, numerator and denominator multiplied out.
   * <code>(x^2-2)/(x-Sqrt(2))</code> is <code>Sqrt(2)+x</code>.
   */
  private static @AllowNIL IExpr cancelOverExtension(IExpr expr, IExpr extension, EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(expr));
    IExpr factored =
        engine.evaluate(F.binaryAST2(S.Factor, together, F.Rule(S.Extension, extension)));
    if (factored.isAST(S.Factor)) {
      return F.NIL;
    }
    IExpr numerator = engine.evaluate(F.Expand(F.Numerator(factored)));
    IExpr denominator = engine.evaluate(F.Expand(F.Denominator(factored)));
    return engine.evaluate(F.Divide(numerator, denominator));
  }

  /**
   * The value of the <code>Modulus</code> option which is the second argument of
   * <code>Cancel</code> or <code>Together</code>.
   *
   * @return <code>F.NIL</code> if the second argument is something else, which is reported
   */
  private static @AllowNIL IExpr modulusOption(IAST ast, EvalEngine engine) {
    IExpr arg2 = ast.arg2();
    if (arg2.isRuleAST() && arg2.first() == S.Modulus) {
      return arg2.second();
    }
    if (arg2.isRuleAST() && (arg2.first() == S.Trig || arg2.first() == S.Extension)) {
      // the default settings change nothing; other settings are not implemented
      return arg2.second() == S.False || arg2.second() == S.None ? F.C0 : F.NIL;
    }
    // Options expected (instead of `1`) beyond position `2` in `3`. An option must be a rule or
    // a list of rules.
    return Errors.printNonOption(ast.topHead(), ast, 2, 1, engine);
  }

  /**
   * The denominator of a cancelled fraction over <code>GF(p)</code>, when one polynomial was
   * written as denominator and a factor of it cancelled: the factors which the cancelled GCD
   * separates, without multiple factors in them, and no complete factorization.
   * <code>(x+3)/(x^3+7*x^2+15*x+9)</code> modulo 11 has <code>(1+x)*(3+x)</code>.
   *
   * @param fraction the fraction as it was written
   * @param denominator the denominator after the cancellation
   */
  private static IExpr modulusBasis(IExpr fraction, IExpr denominator, IExpr modulus,
      EvalEngine engine) {
    IExpr written = engine.evaluate(F.Denominator(fraction));
    IAST variables = new VariablesSet(written).getVarList();
    if (!written.isPlus() || !denominator.isPlus() || variables.argSize() != 1) {
      return denominator;
    }
    IExpr option = F.Rule(S.Modulus, modulus);
    IExpr full = engine.evaluate(F.PolynomialMod(F.Expand(written), modulus));
    IExpr x = variables.arg1();
    IExpr cancelled = engine.evaluate(F.ternaryAST3(S.PolynomialGCD, full,
        engine.evaluate(F.PolynomialMod(F.Expand(F.Numerator(fraction)), modulus)), option));
    if (cancelled.isNumber()) {
      return denominator;
    }
    IExpr common = engine.evaluate(F.ternaryAST3(S.PolynomialGCD, denominator, cancelled, option));
    IExpr rest = denominator;
    if (!common.isNumber()) {
      rest = engine.evaluate(F.quaternary(S.PolynomialQuotient, denominator, common, x, option));
    }
    IExpr factors = engine.evaluate(F.binaryAST2(S.FactorSquareFree, rest, option));
    return common.isNumber() ? factors : engine.evaluate(F.Times(common, factors));
  }

  /**
   * A rational number as an element of <code>GF(p)</code>: <code>1/3</code> is <code>5</code>
   * modulo 7. A number whose denominator is a multiple of <code>p</code> has no residue and stays
   * as it is.
   *
   * @return {@link F#NIL} if the modulus is no prime number
   */
  private static @AllowNIL IExpr residue(IRational number, IExpr modulus, IBuiltInSymbol head,
      EvalEngine engine) {
    if (JASModular.isModpMessage(head, modulus)) {
      return F.NIL;
    }
    java.math.BigInteger p = ((IInteger) modulus).toBigNumerator();
    java.math.BigInteger denominator = number.toBigDenominator();
    if (denominator.mod(p).signum() == 0) {
      // `1` is not valid modulo `2`.
      Errors.printMessage(S.PolynomialMod, "nmod", F.List(number, modulus), engine);
      return number;
    }
    return F.ZZ(number.toBigNumerator().multiply(denominator.modInverse(p)).mod(p));
  }

  /**
   * <code>Together(expr, Modulus -> p)</code> and <code>Cancel(expr, Modulus -> p)</code>: the
   * expression as one fraction over the field <code>GF(p)</code>, without a common factor of its
   * numerator and denominator, both written as their factors over that field. WMA:
   * <code>Together(1/x + 1/(x+1), Modulus -> 5)</code> is <code>(2*(3+x))/(x*(1+x))</code>.
   *
   * @return <code>F.NIL</code> if the modulus is no prime number, or the expression no rational
   *         function with rational coefficients
   */
  private static @AllowNIL IExpr togetherModulus(IBuiltInSymbol head, IExpr expr, IExpr modulus,
      EvalEngine engine) {
    if (JASModular.isModpMessage(head, modulus)) {
      return F.NIL;
    }
    // a single fraction is taken as it is written, so that a constant which is a unit of GF(p)
    // isn't cancelled; a sum is put over a common denominator first
    IAST variables = new VariablesSet(expr).getVarList();
    final boolean fraction = !expr.isPlus()
        && engine.evaluate(F.Numerator(expr)).isPolynomial(variables)
        && engine.evaluate(F.Denominator(expr)).isPolynomial(variables);
    IExpr together = fraction ? expr : engine.evaluate(F.Together(expr));
    IExpr numerator = F.evalExpandAll(engine.evaluate(F.Numerator(together)), engine);
    IExpr denominator = F.evalExpandAll(engine.evaluate(F.Denominator(together)), engine);
    VariablesSet eVar = new VariablesSet(together);
    try {
      return togetherModulus(JASModular.of((IInteger) modulus, eVar.getVarList()), numerator,
          denominator, fraction ? expr : F.NIL, engine);
    } catch (JASConversionException | ArithmeticException e) {
      // no polynomials over GF(p)
      return F.NIL;
    }
  }

  /**
   * @param fraction the expression if it is a single fraction, which has nothing to be combined;
   *        it stays as it is unless its numerator and denominator have a common factor over
   *        <code>GF(p)</code>
   */
  @AllowNIL
  private static <C extends GcdRingElem<C> & Modular> IExpr togetherModulus(JASModular<C> jas,
      IExpr numerator, IExpr denominator, IExpr fraction, EvalEngine engine)
      throws JASConversionException {
    GenPolynomial<C> num = jas.expr2JAS(numerator);
    GenPolynomial<C> den = jas.expr2JAS(denominator);
    if (den.isZERO()) {
      // the denominator vanishes in GF(p)
      return F.NIL;
    }
    GenPolynomial<C> gcd = jas.gcd().gcd(num, den);
    if (fraction.isPresent() && gcd.isConstant() && !num.isZERO()) {
      // Together(1/(2*x), Modulus -> 7) is 1/(2*x)
      return fraction;
    }
    if (!gcd.isONE()) {
      num = num.divide(gcd);
      den = den.divide(gcd);
    }
    // the denominator is written monic; its leading coefficient goes into the numerator
    C leading = den.leadingBaseCoefficient();
    if (!leading.isONE()) {
      C inverse = leading.inverse();
      num = num.multiply(inverse);
      den = den.multiply(inverse);
    }
    IExpr numeratorFactors = num.isZERO() ? F.C0 : AlgebraUtil.factorModulus(jas, num, false);
    IExpr denominatorFactors = AlgebraUtil.factorModulus(jas, den, false);
    if (numeratorFactors.isNIL() || denominatorFactors.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(numeratorFactors, F.Power(denominatorFactors, F.CN1)));
  }

  /**
   * Expand out powers of the form `(x^y)^z` and `(x*y)^z` in `expr`.
   * 
   * @param ast
   * @param assumptions
   * @return <code>F.NIL</code> if no evaluation was necessary
   */
  public static IExpr powerExpand(final IAST ast, boolean assumptions) {
    return ast.accept(new PowerExpand.PowerExpandVisitor(assumptions)).orElse(ast);
  }

  /**
   * Expand an expression <code>Log(numerator/denominator)</code>, where
   * <code>numerator/denominator</code> is of type {@link IRational}.
   * 
   * @param rationalNumber
   * @return {@link F#NIL} if an expansion of <code>Log(numerator/denominator)</code> isn't
   *         possible.
   */
  private static @AllowNIL IExpr powerExpandLogRational(IRational rationalNumber) {
    IASTAppendable factors = rationalNumber.factorInteger();
    IAST pair = (IAST) factors.first();
    if (pair.second().isOne()) {
      if (factors.argSize() == 1) {
        // no expansion possible
        return F.NIL;
      }
    }

    int startPosition = 1;
    IASTAppendable logIntExpanded = F.PlusAlloc(factors.size());
    if (pair.first().isMinusOne() && pair.second().isOne()) {
      // negative number
      startPosition++;
      logIntExpanded.append(F.Times(F.CI, S.Pi));
    }

    for (int i = startPosition; i < factors.size(); i++) {
      pair = (IAST) factors.get(i);
      IExpr base = pair.arg1();
      IExpr exponent = pair.arg2();
      if (exponent.isOne()) {
        logIntExpanded.append(F.Log(base));
      } else {
        // for denominator part of a rational number the exponent will be negative
        logIntExpanded.append(F.Times(exponent, F.Log(base)));
      }
    }
    return logIntExpanded;
  }

  /**
   * Recursively reduces integer leaves modulo {@code modulus} throughout the expression tree, with
   * one critical exception: the <em>exponent</em> position of a {@code Power[base, exp]} node is
   * never touched — only the base is recursed into.
   *
   * <p>
   * This prevents {@code a^2} from becoming {@code a^(2 mod 2)} = {@code a^0} = {@code 1}.
   */
  private static @AllowNIL IExpr reduceCoefficients(IExpr expr, IInteger modulus, EvalEngine engine) {
    if (expr.isInteger()) {
      return ((IInteger) expr).mod(modulus);
    }
    if (!expr.isAST()) {
      return expr; // Symbol or other atom — nothing to reduce
    }
    IAST ast = (IAST) expr;
    // Power[base, exponent]: recurse into BASE only, never the exponent
    if (ast.isPower()) {
      IExpr base = ast.base();
      IExpr reducedBase = reduceCoefficients(base, modulus, engine);
      if (reducedBase == base) {
        return expr;
      }
      return engine.evaluate(F.Power(reducedBase, ast.exponent()));
    }
    // Plus, Times, Sin, Cos, etc.: recurse into every child
    IASTMutable copy = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      IExpr child = ast.get(i);
      IExpr reduced = reduceCoefficients(child, modulus, engine);
      if (reduced != child) {
        if (copy.isNIL()) {
          copy = ast.copy();
        }
        copy.set(i, reduced);
      }
    }
    if (copy.isNIL()) {
      return expr;
    }
    return engine.evaluate(copy);
  }

  /**
   * Root of a polynomial: <code>a + b*Slot1</code>.
   *
   * @param a coefficient a of the polynomial
   * @param b coefficient b of the polynomial
   * @param nthRoot <code>1 <= nthRoot <= 3</code> otherwise return F.NIL;
   */
  public static IAST root1(IExpr a, IExpr b, int nthRoot) {
    if (nthRoot != 1) {
      return F.NIL;
    }
    return Times(F.CN1, a, Power(b, -1));
  }

  /**
   * Root of a polynomial: <code>a + b*Slot1 + c*Slot1^2</code>.
   *
   * @param a coefficient a of the polynomial
   * @param b coefficient b of the polynomial
   * @param c coefficient c of the polynomial
   * @param nthRoot <code>1 <= nthRoot <= 3</code> otherwise return F.NIL;
   */
  public static IAST root2(IExpr a, IExpr b, IExpr c, int nthRoot) {
    if (nthRoot < 1 || nthRoot > 3) {
      return F.NIL;
    }
    IExpr k = F.ZZ(nthRoot);
    return Plus(
        Times(C1D2, Power(F.CN1, k),
            F.Sqrt(Times(Plus(F.Sqr(b), Times(F.CN4, a, c)), Power(c, -2)))),
        Times(F.CN1D2, b, Power(c, -1)));
  }

  /**
   * Root of a polynomial: a + b*Slot1 + c*Slot1^2 + d*Slot1^3.
   *
   * @param a coefficient a of the polynomial
   * @param b coefficient b of the polynomial
   * @param c coefficient c of the polynomial
   * @param d coefficient d of the polynomial
   * @param nthRoot 1 <= nthRoot <= 3 otherwise return F.NIL;
   * @return IAST result or F.NIL
   */
  public static IAST root3(IExpr a, IExpr b, IExpr c, IExpr d, int nthRoot) {
    if (nthRoot < 1 || nthRoot > 3) {
      return F.NIL;
    }
    // Fallback to quadratic solver if the cubic coefficient d is zero
    if (d.isZero()) {
      return root2(a, b, c, nthRoot);
    }

    IExpr k = F.ZZ(nthRoot);

    // r = 3*b*d - c^2
    IExpr r = Plus(Negate(F.Sqr(c)), Times(F.C3, b, d));
    // q = 9*b*c*d - 2*c^3 - 27*a*d^2
    IExpr q = Plus(Times(F.CN2, Power(c, 3)), Times(F.C9, b, c, d), Times(F.ZZ(-27), a, F.Sqr(d)));
    // p = (q + Sqrt(q^2 + 4 r^3))^(1/3)
    IExpr p = Power(Plus(q, F.Sqrt(Plus(F.Sqr(q), Times(F.C4, Power(r, 3))))), F.C1D3);

    // -(c/(3*d)) + (E^((2*I*Pi*(k - 1))/3)*p)/(3*2^(1/3)*d) - (2^(1/3)*r)/(E^((2*I*Pi*(k -
    // 1))/3)*(3*p*d))
    return Plus(Times(F.CN1D3, c, Power(d, -1)),
        Times(F.CN1D3, Power(S.E, Times(F.CC(0L, 1L, -2L, 3L), Plus(F.CN1, k), S.Pi)), Power(p, -1),
            r, Power(C2, F.C1D3), Power(d, -1)),
        Times(F.C1D3, Power(C2, F.CN1D3),
            Power(S.E, Times(F.CC(0L, 1L, 2L, 3L), Plus(F.CN1, k), S.Pi)), Power(d, -1), p));
  }

  /**
   * Root of a polynomial a + b*Slot1 + c*Slot1^2 + d*Slot1^3 + e*Slot1^4
   *
   * @param a
   * @param b
   * @param c
   * @param d
   * @param e
   * @param nthRoot 1 <= nthRoot <= 4 otherwise return F.NIL;
   * @return IAST result or F.NIL
   */
  public static IAST root4(IExpr a, IExpr b, IExpr c, IExpr d, IExpr e, int nthRoot) {
    if (nthRoot < 1 || nthRoot > 4) {
      return F.NIL;
    }
    // Fallback to cubic solver if the quartic coefficient e is zero
    if (e.isZero()) {
      return root3(a, b, c, d, nthRoot);
    }

    IExpr k = F.ZZ(nthRoot);

    // t = Sqrt(-4*(c^2 - 3*b*d + 12*a*e)^3 + (2*c^3 - 9*c*(b*d + 8*a*e) + 27*(a*d^2 + b^2*e))^2)
    IExpr t = F.Sqrt(
        Plus(Times(F.CN4, Power(Plus(F.Sqr(c), Times(F.CN3, b, d), Times(F.ZZ(12), a, e)), 3)),
            F.Sqr(Plus(Times(F.CN9, c, Plus(Times(b, d), Times(F.C8, a, e))),
                Times(F.ZZ(27), Plus(Times(a, F.Sqr(d)), Times(F.Sqr(b), e))),
                Times(C2, Power(c, 3))))));

    // s = (t + 2*c^3 - 9*c*(b*d + 8*a*e) + 27*(a*d^2 + b^2*e))^(1/3)
    IExpr s =
        Power(Plus(Times(C2, Power(c, 3)), t, Times(F.CN9, c, Plus(Times(b, d), Times(F.C8, a, e))),
            Times(F.ZZ(27), Plus(Times(a, F.Sqr(d)), Times(F.Sqr(b), e)))), F.C1D3);

    // eps1 = (1/2)*Sqrt((2^(1/3)*(c^2 - 3*b*d + 12*a*e))/ (3*s*e) + (3*d^2 + 2*2^(2/3)*s*e -
    // 8*c*e)/ (12 e^2))
    IExpr eps1 = Times(C1D2,
        F.Sqrt(Plus(
            Times(F.QQ(1L, 12L),
                Plus(Times(F.C3, F.Sqr(d)), Times(F.CN8, c, e),
                    Times(C2, e, s, Power(C2, F.QQ(2L, 3L)))),
                Power(e, -2)),
            Times(F.C1D3, Plus(F.Sqr(c), Times(F.CN3, b, d), Times(F.ZZ(12), a, e)),
                Power(C2, F.C1D3), Power(e, -1), Power(s, -1)))));

    // u = -((2^(1/3)*s^2 + 2*c^2 - 6*b*d + 24*a*e)/ (2^(2/3)*s*e)) + 8*eps1^2
    IExpr u = Plus(Times(F.C8, F.Sqr(eps1)),
        Times(F.CN1,
            Plus(Times(C2, F.Sqr(c)), Times(F.CN6, b, d), Times(F.ZZ(24), a, e),
                Times(Power(C2, F.C1D3), F.Sqr(s))),
            Power(C2, F.QQ(-2L, 3L)), Power(e, -1), Power(s, -1)));

    // v = (d^3 - 4*c*d*e + 8*b*e^2)/ (8*e^3*eps1)
    IExpr v =
        Times(F.QQ(1L, 8L), Plus(Power(d, 3), Times(F.CN4, c, d, e), Times(F.C8, b, F.Sqr(e))),
            Power(e, -3), Power(eps1, -1));

    // eps2 = (1/2)*Sqrt(u + v)
    IExpr eps2 = Times(C1D2, F.Sqrt(Plus(u, v)));

    // eps3 = (1/2)*Sqrt(u - v)
    IExpr eps3 = Times(C1D2, F.Sqrt(Plus(u, Negate(v))));

    // -(d/(4*e)) + (2*Floor((k - 1)/2) - 1)*eps1 + (-1)^k*(1 - UnitStep(k - 3))*eps2 -
    // (-1)^k*(UnitStep(2 - k) - 1)*eps3
    return Plus(Times(eps1, Plus(F.CN1, Times(C2, Floor(Times(C1D2, Plus(F.CN1, k)))))),
        Times(eps2, Plus(F.C1, Negate(F.UnitStep(Plus(F.CN3, k)))), Power(F.CN1, k)),
        Times(eps3, Plus(F.CN1, F.UnitStep(Plus(C2, Negate(k)))), Power(F.CN1, Plus(F.C1, k))),
        Times(F.CN1D4, d, Power(e, -1)));
  }

  /**
   * If {@link IAST} structures are available in the {@code variableList} create dummy variables and
   * replace these expressions in polyExpr.
   *
   * @param polyExpr
   * @param variablesList a list of variables, which aren't necessarily symbols
   * @param dummyStr
   * @param polynomialQTest test if the method {@link IExpr#isVariable(boolean)} returns
   *        <code>true</code>; if not return {@link F#NIL}
   * @return <code>F.List(polyExpr, substitutedVariableList)</code> or {@link F#NIL}, if the
   *         variables are invalid and <code>isVariableTest==true</code>
   */
  public static IAST substituteVariablesInPolynomial(IExpr polyExpr, IAST variablesList,
      String dummyStr, boolean polynomialQTest) {
    IASTAppendable substitutedVariableList = F.ListAlloc(variablesList.size());
    for (int i = 1; i < variablesList.size(); i++) {
      final IExpr variable = variablesList.get(i);
      if (!polynomialQTest || variable.isVariable(polynomialQTest)) {
        if (variable.isAST() && !variable.isPower()) {
          ISymbol dummy = F.Dummy(dummyStr + i);
          polyExpr = F.subst(polyExpr, variable, dummy);
          substitutedVariableList.append(dummy);
        } else {
          IExpr powersOfVariable =
              substitutePowersOfVariable(polyExpr, variable, variablesList, dummyStr + i);
          if (powersOfVariable.isPresent()) {
            polyExpr = powersOfVariable.first();
            substitutedVariableList.append(powersOfVariable.second());
          } else {
            substitutedVariableList.append(variable);
          }
        }
      } else {
        // `1` is not a valid variable.
        Errors.printMessage(S.General, "ivar", F.List(variable));
        return F.NIL;
      }

    }
    return F.list(polyExpr, substitutedVariableList);
  }

  /**
   * For a variable <code>x^k</code> with a symbol <code>x</code> and an integer <code>k</code>, not
   * <code>0</code> or <code>1</code>,
   * replace every power <code>x^(j*k)</code> in <code>polyExpr</code> by <code>dummy^j</code>, so
   * that <code>a+b*x^2+c*x^4</code> is the polynomial <code>a+b*dummy+c*dummy^2</code> in
   * <code>x^2</code>.
   *
   * <p>
   * Only the sums, products and integer powers around the powers of <code>x</code> are searched: in
   * <code>Sin(x^4)</code> the <code>x^4</code> is part of a coefficient, and a dummy there would
   * leak into the result.
   *
   * @return <code>{substitutedExpr, dummy}</code>, or {@link F#NIL} if <code>variable</code> is no
   *         such power, another variable contains <code>x</code>, or <code>x</code> also occurs
   *         other than in such powers (<code>x^3</code> is no power of <code>x^2</code>,
   *         <code>Sin(x^4)</code> is no polynomial in it)
   */
  static @AllowNIL IExpr substitutePowersOfVariable(IExpr polyExpr, IExpr variable, IAST variablesList,
      String dummyStr) {
    if (!variable.isPower() || !variable.base().isSymbol() || !variable.exponent().isInteger()) {
      return F.NIL;
    }
    final IExpr base = variable.base();
    final int k = variable.exponent().toIntDefault();
    if (F.isNotPresent(k) || k == 0 || k == 1 || polyExpr.isFree(base, true)
        || variablesList.exists(v -> v != variable && !v.isFree(base, true))) {
      return F.NIL;
    }
    final ISymbol dummy = F.Dummy(dummyStr);
    IExpr substituted = substitutePowers(polyExpr, base, k, dummy).orElse(polyExpr);
    if (!substituted.isFree(base, true)) {
      return F.NIL;
    }
    return F.list(substituted, dummy);
  }

  /**
   * Replace <code>base^(j*k)</code> by <code>dummy^j</code> in the sums, products and integer
   * powers of <code>expr</code>.
   *
   * @return {@link F#NIL} if nothing was replaced
   */
  private static @AllowNIL IExpr substitutePowers(IExpr expr, IExpr base, int k, ISymbol dummy) {
    if (expr.isPower() && expr.base().equals(base)) {
      int j = expr.exponent().toIntDefault();
      if (F.isPresent(j) && j % k == 0 && j / k > 0) {
        return j == k ? dummy : F.Power(dummy, F.ZZ(j / k));
      }
      return F.NIL;
    }
    if (!expr.isPlus() && !expr.isTimes() && !(expr.isPower() && expr.exponent().isInteger())) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    IASTMutable result = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = substitutePowers(ast.get(i), base, k, dummy);
      if (arg.isPresent()) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        result.set(i, arg);
      }
    }
    return result;
  }

  private Algebra() {}
}
