package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.util.ArithmeticUtils;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.builtin.Algebra;
import org.matheclipse.core.builtin.BooleanFunctions;
import org.matheclipse.core.builtin.LinearAlgebra;
import org.matheclipse.core.builtin.NumberTheory;
import org.matheclipse.core.builtin.PolynomialFunctions;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.convert.ChocoConvert;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.NoEvalException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.Assumptions;
import org.matheclipse.core.eval.util.DataPrecision;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.InverseFunctionExpander;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.eval.util.TrigEqualFamilies;
import org.matheclipse.core.eval.util.TrigOfRootFamilies;
import org.matheclipse.core.expression.ExprAnalyzer;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Comparators;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPair;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.optimization.IIntegerConstraintSolver;
import org.matheclipse.core.optimization.OptimizationMethod;
import org.matheclipse.core.polynomials.PolynomialHomogenization;
import org.matheclipse.core.polynomials.PolynomialsUtils;
import org.matheclipse.core.polynomials.QuarticSolver;
import org.matheclipse.core.reduce.AnalyticZeros;
import org.matheclipse.core.reduce.PeriodicRegion;
import org.matheclipse.core.reduce.Emitter;
import org.matheclipse.core.reduce.IntegerDomain;
import org.matheclipse.core.reduce.IntegerReduceEngine;
import org.matheclipse.core.reduce.IntegerSolveResult;
import org.matheclipse.core.reduce.IntegerSystem;
import org.matheclipse.core.reduce.LinearFactors;
import org.matheclipse.core.reduce.LambertEquation;
import org.matheclipse.core.reduce.LogarithmicEquation;
import org.matheclipse.core.reduce.QuadraticDiophantine;
import org.matheclipse.core.sympy.core.traversal.Traversal;

/**
 *
 *
 * <pre>
 * Solve(equations, vars)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * attempts to solve <code>equations</code> for the variables <code>vars</code>.
 *
 * </blockquote>
 *
 * <pre>
 * Solve(equations, vars, domain)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * attempts to solve <code>equations</code> for the variables <code>vars</code> in the given
 * <code>domain</code>.
 *
 * </blockquote>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; Solve({x^2==4,x+y^2==6}, {x,y})
 * {{x-&gt;2,y-&gt;2},{x-&gt;2,y-&gt;-2},{x-&gt;-2,y-&gt;2*2^(1/2)},{x-&gt;-2,y-&gt;(-2)*2^(1/2)}}
 *
 * &gt;&gt; Solve({2 x + 3*y == 4, 3*x - 4*y &lt;= 5,x - 2*y &gt; -21}, {x,  y}, Integers)
 * {{x-&gt;-7,y-&gt;6},{x-&gt;-4,y-&gt;4},{x-&gt;-1,y-&gt;2}}
 *
 * &gt;&gt; Solve(Xor(a, b, c, d) &amp;&amp; (a || b) &amp;&amp; ! (c || d), {a, b, c, d}, Booleans)
 * {{a-&gt;False,b-&gt;True,c-&gt;False,d-&gt;False},{a-&gt;True,b-&gt;False,c-&gt;False,d-&gt;False}}
 * </pre>
 *
 * <h3>Related terms</h3>
 *
 * <p>
 * <a href="DSolve.md">DSolve</a>, <a href="Eliminate.md">Eliminate</a>,
 * <a href="GroebnerBasis.md">GroebnerBasis</a>, <a href="FindRoot.md">FindRoot</a>,
 * <a href="NRoots.md">NRoots</a>
 */
public class Solve extends AbstractFunctionOptionEvaluator {

  /** Check an expression, if it's an allowed object. */
  protected static final class IsWrongSolveExpression implements Predicate<IExpr> {
    IExpr wrongExpr;

    public IsWrongSolveExpression() {
      wrongExpr = null;
    }

    public IExpr getWrongExpr() {
      return wrongExpr;
    }

    @Override
    public boolean test(IExpr input) {
      if (input.isDirectedInfinity() || input.isIndeterminate()) {
        // input is representing a DirectedInfinity() or Indeterminate
        // object
        wrongExpr = input;
        return true;
      }
      return false;
    }
  }

  protected static class NoSolution extends Exception {
    private static final long serialVersionUID = -8578380756971796776L;

    /** Solution couldn't be found. */
    public static final int NO_SOLUTION_FOUND = 1;

    /** Definitely wrong solution. */
    public static final int WRONG_SOLUTION = 0;

    final int solType;

    public NoSolution(int solType) {
      super();
      this.solType = solType;
    }

    public int getType() {
      return solType;
    }
  }

  /**
   * Wraps the options set to {@link S#Solve}
   */
  public static class SolveData {
    final SolveOptions options;
    final Map<IExpr, IAST> intervalDataMap;
    final IASTAppendable intervalInequations;

    /**
     * Whether an underdetermined system is solved for its last variables, the earlier ones staying
     * free parameters, as <code>Solve</code> does. <code>NSolve</code> solves a linear one for its
     * first variables.
     */
    private boolean preferLastVariables = true;

    /**
     * Whether the last result of {@link #of(IAST, boolean, boolean, EvalEngine)} has all the
     * solutions of a system with finitely many solutions, so that they need not be completed.
     */
    private boolean completeSolutions = false;

    /**
     * May the roots of a polynomial of degree 5 or more with parameters be written as
     * <code>Root</code> objects? Their domain and inequalities for them can't be decided.
     */
    private boolean parametricRootObjects = false;

    /**
     * A factor of a product is a polynomial with parameters whose roots can't be given: the
     * solutions of the other factors aren't all of the solutions.
     */
    private boolean unsolvedFactor = false;

    /**
     * The variables of a system which are real, because of the domain or because an inequality
     * bounds them: only their real values are put into the other equations. Empty for one
     * equation, whose real roots are completed afterwards.
     */
    private IAST realVariables = F.CEmptyList;

    /**
     * The equations for one factor of a product couldn't be solved: the solutions of the other
     * factors may not be all of the solutions.
     */
    private boolean unsolvedBranch = false;

    /**
     * An internal solving step which doesn't come from a user written option, for example a step of
     * {@link S#Eliminate}.
     */
    public SolveData() {
      this(SolveOptions.defaults());
    }

    /**
     * @param options the options of the calling function, read by name rather than by the position
     *        in which that function declared them
     */
    public SolveData(SolveOptions options) {
      this.options = options;
      this.intervalDataMap = new HashMap<IExpr, IAST>();
      this.intervalInequations = F.ListAlloc();
    }

    /**
     * Whether the last result of {@link #of(IAST, boolean, boolean, EvalEngine)} has all the
     * solutions of a system with finitely many solutions.
     */
    public boolean isCompleteSolutions() {
      return completeSolutions;
    }

    /** Get the value for the option {@link S#GenerateConditions}. */
    protected IExpr generateConditions() {
      return options.generateConditions();
    }

    public boolean isGenerateConditions() {
      return options.isGenerateConditions();
    }

    /**
     * Get the value for the option {@link S#Modulus}. Callers which don't define the
     * {@link S#Modulus} option (for example {@link NSolve} or {@link FindInstance}) get the default
     * value <code>0</code>, i.e. &quot;no modulus&quot;.
     *
     * @return the modulus or {@link F#C0} if no {@link S#Modulus} option is defined
     */
    protected IExpr modulus() {
      return options.modulus();
    }

    /**
     * Test whether the solution <code>list</code> is parametric with respect to the active
     * constraints, i.e. some solved value still depends on a constraint variable that itself isn't
     * solved (a free parameter).
     */
    private boolean isParametricSolution(IAST list, IAST inequationsList,
        IAST intervalInequations) {
      Set<IExpr> solvedVars = new TreeSet<>();
      for (int i = 1; i < list.size(); i++) {
        solvedVars.add(((IAST) list.get(i)).first());
      }
      Set<IExpr> constraintVars = new TreeSet<>(intervalDataMap.keySet());
      if (inequationsList != null && inequationsList.isPresent()) {
        addVariables(inequationsList, constraintVars);
      }
      if (intervalInequations != null && intervalInequations.isPresent()) {
        addVariables(intervalInequations, constraintVars);
      }
      if (constraintVars.isEmpty()) {
        return false;
      }
      for (int i = 1; i < list.size(); i++) {
        IExpr value = ((IAST) list.get(i)).second();
        for (IExpr cv : constraintVars) {
          if (!solvedVars.contains(cv) && !value.isFree(cv)) {
            return true;
          }
        }
      }
      return false;
    }

    private static void addVariables(IAST expr, Set<IExpr> collector) {
      IAST varList = new VariablesSet(expr).getVarList();
      for (int i = 1; i < varList.size(); i++) {
        collector.add(varList.get(i));
      }
    }

    /**
     * Build a {@link S#ConditionalExpression} solution for a constrained parametric solution. All
     * constraints (reconstructed from the interval-data map with
     * {@link IntervalDataSym#intervalToOr(IAST, IExpr)} and the remaining inequations) are
     * substituted with the solution rules, projected onto the single free variable using
     * {@link S#Reduce}, and attached as the condition of every solved value.
     *
     * @return a "list of solution lists" like <code>{{x -> ConditionalExpression(.., ..)}}</code>,
     *         {@link F#CEmptyList} if the constraints are unsatisfiable, or {@link F#NIL} if no
     *         constrained condition could be derived
     */
    private IExpr conditionalParametricSolution(IAST list, IAST inequationsList,
        IAST intervalInequations, EvalEngine engine) {
      IASTAppendable conditions = F.ListAlloc();
      for (Map.Entry<IExpr, IAST> entry : intervalDataMap.entrySet()) {
        IExpr logic = IntervalDataSym.intervalToOr(entry.getValue(), entry.getKey());
        if (logic.isPresent()) {
          conditions.append(logic);
        }
      }
      if (inequationsList != null && inequationsList.isPresent()) {
        conditions.appendArgs(inequationsList);
      }
      if (intervalInequations != null && intervalInequations.isPresent()) {
        conditions.appendArgs(intervalInequations);
      }
      if (conditions.isEmpty()) {
        return F.NIL;
      }
      IExpr condition = conditions.argSize() == 1 //
          ? conditions.arg1() //
          : conditions.setAtCopy(0, S.And);
      condition = engine.evaluate(F.subst(condition, list));

      IAST freeVars = new VariablesSet(condition).getVarList();
      if (freeVars.argSize() == 1) {
        IExpr reduced = engine.evaluate(F.Reduce(condition, freeVars.arg1()));
        if (reduced.isPresent() && reduced.isFree(S.Reduce)) {
          condition = reduced;
        }
      }
      if (condition.isFalse()) {
        return F.CEmptyList;
      }
      IASTAppendable wrapped = F.ListAlloc(list.argSize());
      for (int i = 1; i < list.size(); i++) {
        IAST rule = (IAST) list.get(i);
        if (condition.isTrue()) {
          wrapped.append(rule);
        } else {
          wrapped.append(F.Rule(rule.arg1(), F.ConditionalExpression(rule.arg2(), condition)));
        }
      }
      return F.list(wrapped);
    }

    /**
     * Recursively solve the list of analyzers.
     *
     * @param analyzerList list of analyzers, which determine, if an expression has linear,
     *        polynomial or other form
     * @param variables the list of variables
     * @param resultList the list of result values as rules assigned to each variable
     * @param maximumNumberOfResults the maximum number of results in <code>resultList</code>:
     *        <code>0</code> gives all results.
     * @param matrix
     * @param vector
     * @param engine
     * @return throws NoSolution
     */
    protected IASTAppendable analyzeSublistRecursive(ArrayList<ExprAnalyzer> analyzerList,
        IAST variables, IASTAppendable resultList, int maximumNumberOfResults,
        IASTAppendable matrix, IASTAppendable vector, boolean numericFlag, EvalEngine engine)
        throws NoSolution {
      ExprAnalyzer exprAnalyzer;
      Collections.sort(analyzerList);
      int[] currEquation = new int[] {0};
      while (currEquation[0] < analyzerList.size()) {
        exprAnalyzer = analyzerList.get(currEquation[0]);
        if (exprAnalyzer.getNumberOfVars() == 0) {
          checkNoVariableEquation(exprAnalyzer, engine);
        } else if (exprAnalyzer.getNumberOfVars() == 1) {
          IAST listOfRules = solveOneVariableEquation(exprAnalyzer, numericFlag, engine);
          if (listOfRules.isPresent()) {
            IASTAppendable temp = substituteNumericResults(analyzerList, variables, resultList,
                matrix, vector, maximumNumberOfResults, exprAnalyzer, currEquation, listOfRules,
                numericFlag, engine);
            if (temp.isPresent()) {
              if (temp.isEmpty()) {
                // no value of the variable leaves a solvable system: an empty list here is no
                // solution, and not "every equation holds", which a caller reads from an empty
                // list of a system without equations
                throw new NoSolution(NoSolution.WRONG_SOLUTION);
              }
              return temp;
            }
          }
          throw new NoSolution(NoSolution.NO_SOLUTION_FOUND);
        } else if (exprAnalyzer.isLinear()) {
          appendLinearEquation(exprAnalyzer, matrix, vector, engine);
        } else {
          throw new NoSolution(NoSolution.NO_SOLUTION_FOUND);
        }
        currEquation[0]++;
      }
      return resultList;
    }

    private IAST solveOneVariableEquation(ExprAnalyzer exprAnalyzer, boolean numericFlag,
        EvalEngine engine) {
      final IExpr original = exprAnalyzer.getOriginalExpr();
      final Set<IExpr> unknowns = exprAnalyzer.getVariableSet();
      final IAST listOfRules = unknowns.size() == 1
          ? GeneratedConstants.forUnknown(unknowns.iterator().next(), exprAnalyzer.getNumerator(),
              engine, () -> rulesOfOneVariableEquation(exprAnalyzer, numericFlag, engine))
          : rulesOfOneVariableEquation(exprAnalyzer, numericFlag, engine);
      if (!numericFlag && listOfRules.isListOfRules(false) && original != null
          && exprAnalyzer.getVariableSet().size() == 1) {
        final IExpr variable = exprAnalyzer.getVariableSet().iterator().next();
        if (realVariables.contains(variable)) {
          return withRealRoots(listOfRules, original, variable, engine);
        }
      }
      return listOfRules;
    }

    /**
     * Whether the numeric value of a solution is real, but one of its values isn't recognized as
     * real, as it is written with roots of complex numbers.
     */
    private static boolean hasUnrecognizedRealSolution(IExpr solutions, EvalEngine engine) {
      return solutions.isListOfLists() && ((IAST) solutions).exists(solution -> {
        if (!solution.isListOfRules(false) || !isComplex(solution)) {
          return false;
        }
        return ((IAST) solution).forAll(rule -> {
          if (rule.second().isRealResult()) {
            return true;
          }
          final IExpr value = engine.evalQuiet(F.N(rule.second()));
          if (!value.isNumber()) {
            return false;
          }
          final org.hipparchus.complex.Complex z = value.evalfc();
          return Math.abs(z.getImaginary()) <= 1.0e-8 * (1.0 + z.norm());
        });
      });
    }

    /**
     * The solutions of a polynomial equation of a real variable, if a real root is written with
     * roots of complex numbers, <code>x^3-3*x+1</code>: such a value and every value calculated
     * from it is not recognized as real. The real roots are given then as numbers or
     * <code>Root</code> objects and the complex ones, which are no solutions, are left out.
     *
     * @return <code>rules</code> if all real roots are recognized
     */
    private static IAST withRealRoots(IAST rules, IExpr term, IExpr variable, EvalEngine engine) {
      if (rules.forAll(rule -> rule.second().isRealResult())) {
        return rules;
      }
      final IAST recognized = rules.select(rule -> rule.second().isRealResult()).map(F::list, 1);
      final IExpr real =
          withAllRealRoots(recognized, term, variable, Integer.MAX_VALUE, engine);
      return real == recognized ? rules : ((IAST) real).map(solution -> solution.first(), 1);
    }

    private IAST rulesOfOneVariableEquation(ExprAnalyzer exprAnalyzer, boolean numericFlag,
        EvalEngine engine) {
      IAST listOfRules = F.NIL;

      // 1. Intercept high-degree polynomials or nested transcendental functions via Decompose
      if (exprAnalyzer.getVariableSet().size() == 1) {
        IExpr variable = exprAnalyzer.getVariableSet().iterator().next();
        if (!numericFlag && exprAnalyzer.getDenominator().isOne()) {
          // roots of unity before the decomposition writes them as nested radicals
          IAST unityRoots =
              rootsOfCyclotomicFactors(exprAnalyzer.getNumerator(), variable, engine);
          if (unityRoots.isPresent()) {
            return unityRoots;
          }
          // a binomial in x+s, whose layers the decomposition would solve one by one
          IAST shiftedRoots =
              RootsFunctions.shiftedBinomialRoots(exprAnalyzer.getNumerator(), variable);
          if (shiftedRoots.isPresent()) {
            IASTAppendable rules = F.ListAlloc(shiftedRoots.argSize());
            shiftedRoots.forEach(root -> rules.append(F.Rule(variable, root)));
            return QuarticSolver.sortASTArguments(rules);
          }
        }
        IAST decompRules =
            solveViaDecomposition(exprAnalyzer.getNumerator(), variable, numericFlag, engine);

        // If decomposition was non-trivial and succeeded, return immediately
        if (decompRules.isPresent()) {
          return decompRules;
        }
      }

      // 2. Fallback to standard linear/polynomial or numeric root finding
      if (exprAnalyzer.isLinearOrPolynomial()) {
        listOfRules = rootsOfUnivariatePolynomial(exprAnalyzer, numericFlag, engine);
        if (listOfRules.isNIL() && !numericFlag && parametricRootObjects
            && exprAnalyzer.getVariableSet().size() == 1
            && exprAnalyzer.getDenominator().isOne()) {
          IExpr variable = exprAnalyzer.getVariableSet().iterator().next();
          if (isFactoredWithParameters(exprAnalyzer.getNumerator(), variable)) {
            listOfRules = parametricRootRules(exprAnalyzer.getNumerator(), variable, engine);
          }
        }
        if (listOfRules.isPresent()) {
          listOfRules =
              exprAnalyzer.mapOnOriginal(exprAnalyzer.getPowerRewrittenExpr(), listOfRules);
        }
      } else {
        listOfRules = solveByKernel(exprAnalyzer, numericFlag, engine);
        if (listOfRules.isNIL() && numericFlag) {
          listOfRules = findRoot(exprAnalyzer, engine);
          if (listOfRules.isPresent()) {
            listOfRules = exprAnalyzer.mapOnOriginal(exprAnalyzer.getOriginalExpr(), listOfRules);
          }
        }
      }
      return listOfRules;
    }

    /**
     * An equation which is a polynomial in one radical kernel of the variable, as
     * <code>(2+y)^(1/3) + 3/(2+y)^(1/3) == 6</code> is in <code>(2+y)^(1/3)</code>: the roots of
     * the polynomial are the values of the kernel, which is then inverted. Isolating one of the
     * powers instead, as the rewriting of the analyzer does, only creates other powers of it.
     *
     * @return the rules which solve the original equation, or {@link F#NIL}
     */
    private static IAST solveByKernel(ExprAnalyzer exprAnalyzer, boolean numericFlag,
        EvalEngine engine) {
      if (exprAnalyzer.getVariableSet().size() != 1) {
        return F.NIL;
      }
      IExpr variable = exprAnalyzer.getVariableSet().iterator().next();
      IExpr original = exprAnalyzer.getOriginalExpr();
      if (original == null || original.isFree(x -> x.isPower() && x.exponent().isFraction()
          && !x.base().isFree(variable) && !x.base().equals(variable), false)) {
        return F.NIL;
      }
      // a variable like C(1) is no symbol, which the kernel substitution needs
      ISymbol symbol = variable.isSymbol() ? (ISymbol) variable : F.Dummy("v");
      IExpr values = Eliminate.solveByKernel(
          variable.isSymbol() ? original : F.subst(original, variable, symbol), symbol, true,
          engine);
      if (!values.isList() || values.argSize() == 0) {
        return F.NIL;
      }
      IAST rules = F.mapList((IAST) values, value -> {
        if (!value.isFree(symbol)) {
          return F.NIL;
        }
        IExpr expanded = engine.evaluate(F.Expand(value));
        return F.Rule(variable, numericFlag ? engine.evalN(expanded) : expanded);
      });
      // a value of the kernel which the root does not take, as a negative one of a square root,
      // gives no solution. The check is numeric where the radicals do not simplify:
      // ((3-Sqrt(6))^3)^(1/3) is 3-Sqrt(6)
      IAST checked = rules.select(rule -> {
        IExpr value = engine.evaluate(F.Chop(F.subst(original, variable, rule.second())));
        return value.isZero() || (value.isNumericFunction(true)
            && value.isPossibleZero(true, Config.DEFAULT_ROOTS_CHOP_DELTA));
      });
      return checked.argSize() == 0 ? F.NIL : checked;
    }

    /**
     * Solves a univariate equation f(x) == 0 by decomposing it into p1(p2(...(x))) == 0.
     * Iteratively solves from the outermost layer to the innermost layer.
     */
    private IAST solveViaDecomposition(IExpr equationLHS, IExpr x, boolean numericFlag,
        EvalEngine engine) {
      // Guard against deep mutual recursion (Solve -> Decompose -> NSolve -> Solve...)
      if (engine.getOptimizeExpressionDepth() > 3) {
        return F.NIL;
      }

      try {
        engine.incOptimizeExpressionDepth();

        // 1. Attempt to decompose the left-hand side
        IExpr decompEval = engine.evaluate(F.Decompose(equationLHS, x));
        if (!decompEval.isList()) {
          return F.NIL;
        }

        IAST decomposed = (IAST) decompEval;
        // If decomposition failed or is trivial (only 1 layer), fallback
        if (decomposed.argSize() <= 1) {
          return F.NIL;
        }
        final IExpr coefficients = engine.evaluate(F.CoefficientList(decomposed.arg1(), x));
        if (!coefficients.isList() || !((IAST) coefficients).forAll(c -> c.isRational())) {
          // with parameters the roots of the whole equation have the simpler form
          return F.NIL;
        }

        // 2. Initialize target roots for the outermost polynomial (starts with f(x) = 0)
        IASTAppendable roots = F.ListAlloc(1);
        roots.append(F.C0);

        // 3. Process from outer (index 1) to inner (end of list)
        for (int i = 1; i < decomposed.size(); i++) {
          IExpr layer = decomposed.get(i);
          ISymbol dummyY = F.Dummy("y");

          // Sub-in the dummy variable so the solver doesn't collide with the target variable x
          IExpr layerEq = F.subst(layer, x, dummyY);
          IASTAppendable nextRoots = F.ListAlloc();

          // For each known root from the previous layer, solve: layerEq == previousRoot
          for (int j = 1; j < roots.size(); j++) {
            IExpr targetValue = roots.get(j);
            if (targetValue.isNumericFunction(true)
                && isSquareLayer(layer, x, decomposed.argSize(), i)) {
              // y^2 == t has the solutions -Sqrt(t), Sqrt(t), so that
              // Sqrt((5-Sqrt(17))/2) keeps its form
              IExpr root = engine.evaluate(F.Sqrt(targetValue));
              nextRoots.append(engine.evaluate(F.Negate(root)));
              if (!root.isZero()) {
                nextRoots.append(root);
              }
              continue;
            }
            IExpr subEquation = F.Equal(layerEq, targetValue);

            // Invoke the internal solver on the reduced-degree/simplified equation layer
            IExpr solver = numericFlag ? F.SolveDistinct(subEquation, F.List(dummyY))
                : F.SolveDistinct(subEquation, F.List(dummyY));
            IExpr subSolutionsEval = engine.evaluate(solver);

            // Extract the roots from the rules (e.g. {{y -> r1}, {y -> r2}})
            if (subSolutionsEval.isListOfLists()) {
              IAST subSolutions = (IAST) subSolutionsEval;
              for (int k = 1; k < subSolutions.size(); k++) {
                IAST ruleList = (IAST) subSolutions.get(k);
                if (ruleList.argSize() >= 1 && ruleList.arg1().isRule()) {
                  nextRoots.append(ruleList.arg1().second());
                }
              }
            }
          }

          // If no roots were found at this layer, the equation has no solution on this branch
          if (nextRoots.isEmpty()) {
            return F.NIL;
          }
          if (!numericFlag && nextRoots.has(IExpr::isInexactNumber, false)
              && hasRationalCoefficients(equationLHS, x)) {
            // an exact layer whose roots are only numbers: the layer's variable is a dummy, which
            // takes no Root objects, and the numbers lose roots and digits after the outer layers
            // (an ill-conditioned polynomial). The undecomposed polynomial with rational
            // coefficients gets Root objects.
            return F.NIL;
          }
          // Push found roots down to act as targets for the next inner layer
          roots = nextRoots;
        }

        // 4. Format as a flat list of rules: {x -> r1, x -> r2, ...}
        // This explicitly matches the return contract expected by solveOneVariableEquation.
        IASTAppendable finalRules = F.ListAlloc(roots.size());
        for (int i = 1; i < roots.size(); i++) {
          finalRules.append(F.Rule(x, roots.get(i)));
        }
        return QuarticSolver.sortASTArguments(finalRules);

      } finally {
        engine.decOptimizeExpressionDepth();
      }
    }

    /** Test if <code>polynomial</code> is a polynomial in <code>x</code> with rational coefficients. */
    private static boolean hasRationalCoefficients(IExpr polynomial, IExpr x) {
      if (!polynomial.isPolynomial(F.list(x))) {
        return false;
      }
      try {
        IAST coefficients = new org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing(
            F.list(x)).create(polynomial).coefficientList();
        return coefficients.forAll(IExpr::isRational);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return false;
      }
    }

    /**
     * Test if the layer at position <code>i</code> of a decomposition into <code>layers</code>
     * polynomials is the innermost one of two and is <code>x^2</code>.
     */
    private static boolean isSquareLayer(IExpr layer, IExpr x, int layers, int i) {
      return layers == 2 && i == 2 && layer.isPower() && layer.base().equals(x)
          && layer.exponent().equals(F.C2);
    }

    private void appendLinearEquation(ExprAnalyzer exprAnalyzer, IASTAppendable matrix,
        IASTAppendable vector, EvalEngine engine) {
      matrix.append(engine.evaluate(exprAnalyzer.getRow()));
      vector.append(engine.evaluate(F.Negate(exprAnalyzer.getValue())));
    }

    private static void checkNoVariableEquation(ExprAnalyzer exprAnalyzer, EvalEngine engine)
        throws NoSolution {
      // check if the equation equals zero.
      IExpr expr = exprAnalyzer.getNumerator();
      if (!expr.isZero()) {
        if (expr.isNumber() || expr.isInfinity() || expr.isNegativeInfinity()) {
          throw new NoSolution(NoSolution.WRONG_SOLUTION);
        }
        if (!S.PossibleZeroQ.ofQ(engine, expr)) {
          throw new NoSolution(NoSolution.NO_SOLUTION_FOUND);
        }
      }
    }

    private IASTAppendable substituteNumericResults(ArrayList<ExprAnalyzer> analyzerList,
        IAST variables, IASTAppendable resultList, IASTAppendable matrix, IASTAppendable vector,
        int maximumNumberOfResults, ExprAnalyzer exprAnalyzer, int[] currEquation, IAST listOfRules,
        boolean numericFlag, EvalEngine engine) throws NoSolution {
      IAST inverseResults = substituteInverseResults(listOfRules, engine);
      // every branch of the inverse function is unattainable, so this equation has no solution:
      // Coth(x) == -1 gives the single branch ArcCoth(-1) + I*Pi*C(1) == -Infinity + I*Pi*C(1)
      boolean evaled = listOfRules.argSize() > 0 && inverseResults.argSize() == 0;
      listOfRules = inverseResults;
      ++currEquation[0];
      for (int k = 1; k < listOfRules.size(); k++) {
        if (currEquation[0] >= analyzerList.size()) {
          resultList.append(F.list(listOfRules.getAST(k)));
          if (maximumNumberOfResults > 0 && maximumNumberOfResults <= resultList.argSize()) {
            return resultList;
          }
          evaled = true;
        } else {
          // collect linear and univariate polynomial equations:
          IAST substitutionRule = listOfRules.getAST(k);
          IExpr substitutionVariable = substitutionRule.arg1();
          IAST subVariables = variables.remove(x -> x.equals(substitutionVariable));
          if (subVariables.isPresent()) {
            ArrayList<ExprAnalyzer> subAnalyzerList = substituteRulesInAnalyzerList(analyzerList,
                currEquation[0], substitutionRule, subVariables, engine);
            try {
              IASTAppendable subMatrix = F.ListAlloc();
              IASTAppendable subVector = F.ListAlloc();
              IAST subResultList = analyzeSublistRecursive(subAnalyzerList, subVariables,
                  F.ListAlloc(), maximumNumberOfResults, subMatrix, subVector, numericFlag, engine);
              if (subResultList.isPresent()) {
                evaled = true;
                if (subResultList.isEmpty() && subVector.size() <= 1) {
                  // Every equation which was left holds once the rule is put in, so the rule is
                  // the solution: Solve({a+b==2, a+b==2}, a) is {{a->2-b}}. There is no sub-result
                  // to attach it to, and it used to be dropped for that reason.
                  resultList.append(F.list(substitutionRule));
                  if (maximumNumberOfResults > 0
                      && maximumNumberOfResults <= resultList.argSize()) {
                    return resultList;
                  }
                  continue;
                }
                IASTAppendable tempResult = addSubResultsToResultsList(resultList, subResultList,
                    substitutionRule, maximumNumberOfResults);
                if (tempResult.isPresent()) {
                  return tempResult;
                }
                if (subVector.size() > 1) {
                  // the solutions for this value of the variable, none if the linear equations
                  // contradict each other for it. The other values give solutions of their own,
                  // and the inequalities are applied to all of them afterwards
                  IASTAppendable linearSolutions =
                      linearSolutions(subMatrix, subVector, subVariables, substitutionRule, engine);
                  if (linearSolutions.isPresent() && !linearSolutions.isEmpty()) {
                    matrix.clear();
                    vector.clear();
                    resultList.appendArgs(linearSolutions);
                    if (maximumNumberOfResults > 0
                        && maximumNumberOfResults <= resultList.argSize()) {
                      return resultList;
                    }
                  }
                }
              }
            } catch (NoSolution e) {
              if (e.getType() == NoSolution.WRONG_SOLUTION) {
                evaled = true;
              }
            }
          }
        }
      }
      if (evaled) {
        return resultList;
      }
      return F.NIL;
    }

    /**
     * Substitute possible dummy {@link Solve#$InverseFunction(IBuiltInSymbol, IExpr)} objects in
     * the <code>listOfRules</code> with the inverse functions. * @param listOfRules
     * 
     * @param engine
     * @return
     */
    private static IASTAppendable substituteInverseResults(IAST listOfRules, EvalEngine engine) {
      IASTAppendable newListOfRules = F.ListAlloc(listOfRules.size() + 4);
      for (int i = 1; i < listOfRules.size(); i++) {
        IAST rule = (IAST) listOfRules.get(i);
        IExpr rhs = GeneratedConstants.forUnknown(rule.arg1(), rule.arg2(), engine,
            () -> F.subst(rule.arg2(), SolveUtils::substitute$InverseFunction));
        rhs = engine.evaluate(rhs);
        if (rhs.isList()) {
          IAST rhsList = (IAST) rhs;
          for (int j = 1; j < rhsList.size(); j++) {
            if (InverseFunctionExpander.isFiniteValue(rhsList.get(j))) {
              newListOfRules.append(rule.setAtCopy(2, rhsList.get(j)));
            }
          }
        } else if (InverseFunctionExpander.isFiniteValue(rhs)) {
          newListOfRules.append(rule.setAtCopy(2, rhs));
        }
      }
      return newListOfRules;
    }

    /**
     * Add the sub-results to the results list. If <code>maximumNumberOfResults</code> is reached
     * return the resultList, otherwise return <code>F#NIL</code>.
     *
     * @param resultList
     * @param subResultList
     * @param kListOfSolveRules
     * @param maximumNumberOfResults
     * @return if <code>maximumNumberOfResults</code> is reached return the resultList, otherwiaw
     *         return <code>F#NIL</code>.
     */
    private static IASTAppendable addSubResultsToResultsList(IASTAppendable resultList,
        IAST subResultList, IAST kListOfSolveRules, int maximumNumberOfResults) {
      for (IExpr expr : subResultList) {
        if (expr.isList()) {
          IASTAppendable list;
          if (expr instanceof IASTAppendable) {
            list = (IASTAppendable) expr;
          } else {
            list = ((IAST) expr).copyAppendable(1);
          }
          list.append(1, kListOfSolveRules);
          resultList.append(list);
          if (maximumNumberOfResults > 0 && maximumNumberOfResults <= resultList.argSize()) {
            return resultList;
          }
        } else {
          resultList.append(expr);
          if (maximumNumberOfResults > 0 && maximumNumberOfResults <= resultList.argSize()) {
            return resultList;
          }
        }
      }
      return F.NIL;
    }

    /**
     * For all analyzers in <code>analyzerList</code> from position to the last element substitute
     * the variables by the rules in <code>kListOfSolveRules</code> and create a new (sub-)analyzer
     * list. * @param analyzerList
     * 
     * @param analyzerListStartPosition
     * @param substitutionRule
     * @param variablesList
     * @param engine
     *
     * @return
     */
    private ArrayList<ExprAnalyzer> substituteRulesInAnalyzerList(
        ArrayList<ExprAnalyzer> analyzerList, int analyzerListStartPosition, IAST substitutionRule,
        IAST variablesList, EvalEngine engine) {
      ExprAnalyzer exprAnalyzer;
      ArrayList<ExprAnalyzer> subAnalyzerList = new ArrayList<ExprAnalyzer>();
      for (int i = analyzerListStartPosition; i < analyzerList.size(); i++) {
        IExpr expr = analyzerList.get(i).getTogetherExpr();
        IExpr temp = expr.replaceAll(substitutionRule);
        if (temp.isPresent()) {
          expr = engine.evaluate(temp);
        }
        // reusing old analyzer not possible; we've removed 1 variable in variablesList
        exprAnalyzer = new ExprAnalyzer(expr, variablesList, isGenerateConditions(), engine);
        exprAnalyzer.simplifyAndAnalyze();
        subAnalyzerList.add(exprAnalyzer);
      }
      return subAnalyzerList;
    }

    /**
     * Evaluate the roots of a univariate polynomial with the Roots() function.
     *
     * @param exprAnalyzer
     * @param engine
     * @return
     */
    private static IAST rootsOfUnivariatePolynomial(ExprAnalyzer exprAnalyzer, boolean numericFlag,
        EvalEngine engine) {
      IExpr numerator = exprAnalyzer.getNumerator();
      IExpr denominator = exprAnalyzer.getDenominator();
      // try to solve the expr for one of the variables in the symbol set
      for (IExpr variable : exprAnalyzer.getVariableSet()) {
        IAST temp =
            rootsOfUnivariatePolynomial(numerator, denominator, variable, numericFlag, engine);
        if (temp.isPresent()) {
          return temp;
        }
      }
      return F.NIL;
    }

    /**
     * Evaluate the roots of a univariate polynomial with the Roots() function.
     *
     * @param exprAnalyzer
     * @param engine
     * @return
     */
    private static IAST findRoot(ExprAnalyzer exprAnalyzer, EvalEngine engine) {
      // try to solve the original expr for one of the variables in the symbol set
      IExpr originalExpr = exprAnalyzer.getOriginalExpr();
      if (originalExpr != null) {
        Comparators.EqualToComparator comparator = new Comparators.EqualToComparator(engine);
        for (IExpr variable : exprAnalyzer.getVariableSet()) {
          IAST powerSumRoots = powerSumRoots(originalExpr, variable, engine);
          if (powerSumRoots.isPresent()) {
            return powerSumRoots;
          }

          if (hasOtherParameters(originalExpr, variable, engine)) {
            // no numeric search can evaluate the expression
            continue;
          }

          // heuristic to find roots: find maximum/minimum and search for roots around these values.
          // Guard against deep mutual recursion: the (N)Maximize/(N)Minimize optimizers may call
          // Solve again, which would re-enter this heuristic. Only run it at optimizer reentrancy
          // depth 0 (see EvalEngine#incOptimizeExpressionDepth()).
          if (engine.getOptimizeExpressionDepth() == 0) {
            engine.incOptimizeExpressionDepth();
            try {
              Set<IExpr> solutionSet = new TreeSet<>(comparator);
              TimeLimits.callOrNil(engine, () -> {
                rootsNextToExtrema(originalExpr, variable, solutionSet, engine);
                return F.NIL;
              }, EXTREMA_MILLIS);
              if (!solutionSet.isEmpty()) {
                return F.ListAlloc(solutionSet);
              }
            } finally {
              engine.decOptimizeExpressionDepth();
            }
          }

          IExpr temp = FindRoot.rootsOnly(() -> engine.evaluate( //
              F.FindRoot(originalExpr, //
                  F.List(variable, F.C1))));
          if (temp.isList()) {
            return (IAST) temp;
          }
        }
      }
      return F.NIL;
    }

    /**
     * The time for the searches of extrema, which only give starting points: they may evaluate a
     * function like <code>StruveH</code> thousands of times at large arguments.
     */
    private static final long EXTREMA_MILLIS = 3000L;

    /** Add the roots which are found from the largest and the smallest value of the function. */
    private static void rootsNextToExtrema(IExpr function, IExpr variable, Set<IExpr> solutionSet,
        EvalEngine engine) {
      // prefer the exact symbolic optimizers Maximize/Minimize (they may yield exact roots),
      // fall back to the numeric NMaximize/NMinimize only if nothing was found.
      IExpr maximum = engine.evalQuiet(F.Maximize(function, variable));
      findRootsFromExtremum(maximum, function, variable, solutionSet, engine);
      IExpr minimum = engine.evalQuiet(F.Minimize(function, variable));
      findRootsFromExtremum(minimum, function, variable, solutionSet, engine);
      if (solutionSet.isEmpty()) {
        maximum = engine.evalQuiet(F.NMaximize(function, variable));
        findRootsFromExtremum(maximum, function, variable, solutionSet, engine);
        minimum = engine.evalQuiet(F.NMinimize(function, variable));
        findRootsFromExtremum(minimum, function, variable, solutionSet, engine);
      }
    }

    /**
     * Whether <code>expr</code> has no numeric value for a number in place of
     * <code>variable</code>, as another symbol or a value <code>g(1)</code> is left.
     */
    private static boolean hasOtherParameters(IExpr expr, IExpr variable, EvalEngine engine) {
      return engine.evalQuiet(F.N(F.subst(expr, variable, F.num(0.7390851332151607))))
          .has(x -> x.isVariable() || (x.isAST() && x.head().isSymbol()
              && (x.head() == S.C || !x.head().isBuiltInSymbol())), true);
    }

    /** The largest degree of the polynomial in {@link #powerSumRoots}. */
    private static final int MAX_POWER_SUM_DEGREE = 200;

    /**
     * All roots of a sum of rational powers <code>c1*x^r1+c2*x^r2+...</code> with numeric
     * coefficients, like <code>x^2.5+x^0.5-100</code>. With the common denominator <code>q</code>
     * of the exponents and <code>x == y^q</code> it is a polynomial in <code>y</code>, and the
     * principal value <code>x^(1/q)</code> is <code>y</code> for
     * <code>-Pi/q &lt; Arg(y) &lt;= Pi/q</code>.
     *
     * @return the list of the rules <code>x -&gt; root</code> or {@link F#NIL} if the expression is
     *         not of this form
     */
    private static @AllowNIL IAST powerSumRoots(IExpr expr, IExpr x, EvalEngine engine) {
      final IExpr f = engine.evaluate(
          F.Expand(expr.isEqual() ? F.Subtract(expr.first(), expr.second()) : expr));
      if (!f.isPlus() || !x.isSymbol()) {
        return F.NIL;
      }
      final IAST terms = (IAST) f;
      final IExpr[] coefficients = new IExpr[terms.argSize()];
      final IRational[] exponents = new IRational[terms.argSize()];
      IInteger q = F.C1;
      IRational least = null;
      IRational largest = null;
      for (int i = 0; i < coefficients.length; i++) {
        final IExpr term = terms.get(i + 1);
        IExpr exponent = F.C0;
        coefficients[i] = term;
        if (!term.isFree(x)) {
          final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
          final int index = factors.indexOf(t -> !t.isFree(x));
          final IExpr power = factors.get(index);
          coefficients[i] = factors.removeAtCopy(index).oneIdentity1();
          exponent = power.equals(x) ? F.C1
              : power.isPower() && power.base().equals(x) ? power.exponent() : F.NIL;
          if (exponent.isInexactNumber() && exponent.isMachineNumber()) {
            exponent = faithfulFraction((INumber) exponent, engine);
          }
        }
        coefficients[i] = engine.evalN(coefficients[i]);
        if (!exponent.isRational() || !coefficients[i].isNumber()) {
          return F.NIL;
        }
        exponents[i] = (IRational) exponent;
        q = q.lcm(exponents[i].denominator());
        least = least == null || exponents[i].isLT(least) ? exponents[i] : least;
        largest = largest == null || largest.isLT(exponents[i]) ? exponents[i] : largest;
      }
      final int index = q.toIntDefault();
      if (index < 2 || index > MAX_POWER_SUM_DEGREE || largest.subtract(least).multiply(q)
          .compareInt(MAX_POWER_SUM_DEGREE) > 0) {
        return F.NIL;
      }
      final ISymbol y = F.Dummy("y");
      final IASTAppendable polynomial = F.PlusAlloc(coefficients.length);
      for (int i = 0; i < coefficients.length; i++) {
        polynomial.append(
            F.Times(coefficients[i], F.Power(y, exponents[i].subtract(least).multiply(q))));
      }
      final IAST roots = RootsFunctions.allNumericRoots(engine.evaluate(polynomial), y, engine);
      if (!roots.isList()) {
        return F.NIL;
      }
      final Set<IExpr> solutionSet = new TreeSet<>(new Comparators.EqualToComparator(engine));
      if (least.isPositive()) {
        solutionSet.add(F.Rule(x, F.C0));
      }
      final double sector = Math.PI / index;
      for (IExpr root : roots) {
        final org.hipparchus.complex.Complex value = root.evalfc();
        if (value.isNaN()) {
          return F.NIL;
        }
        final double argument = value.getArgument();
        if (argument > -sector + 1.0e-12 && argument <= sector + 1.0e-12) {
          solutionSet.add(F.Rule(x, engine.evalN(F.Power(root, q))));
        }
      }
      return F.ListAlloc(solutionSet);
    }

    private static void findRootsFromExtremum(IExpr valueList, IExpr originalExpr, IExpr variable,
        Set<IExpr> solutionSet, EvalEngine engine) {
      if (valueList.isList2() && valueList.second().isList1()
          && valueList.second().first().isRule()) {
        IExpr extremumValue = valueList.first();
        IAST rule = (IAST) valueList.second().first();
        IExpr location = rule.second();
        if (location.isIndeterminate() || location.isDirectedInfinity()
            || !location.isFree(variable)) {
          return;
        }

        // exact tangent root: if the extremum value is exactly 0, the (exact, symbolic) extremum
        // location is itself an exact root of "originalExpr == 0".
        if (extremumValue.isZero()) {
          solutionSet.add(F.Rule(variable, location));
          return;
        }

        // otherwise use a real (possibly numerically evaluated) extremum location as a seed for
        // FindRoot. Symbolic locations such as Pi/2 are evaluated to a number first.
        IReal value = null;
        if (location.isReal()) {
          value = (IReal) location;
        } else {
          IExpr num = engine.evalN(location);
          if (num.isReal()) {
            value = (IReal) num;
          }
        }
        if (value != null) {
          final IReal seed = value;
          IExpr list1Root = FindRoot.rootsOnly(() -> engine.evaluate( //
              F.FindRoot(originalExpr, //
                  F.List(variable, seed.add(Config.DEFAULT_ROOTS_CHOP_DELTA)))));
          if (!list1Root.isList1()) {
            list1Root = rootBeside(originalExpr, variable, seed.doubleValue(), 1.0, engine);
          }
          if (list1Root.isList1()) {
            addWithConjugate(list1Root.first(), originalExpr, solutionSet, engine);
          }
          list1Root = FindRoot.rootsOnly(() -> engine.evaluate( //
              F.FindRoot(originalExpr, //
                  F.List(variable, seed.subtract(Config.DEFAULT_ROOTS_CHOP_DELTA)))));
          if (!list1Root.isList1()) {
            list1Root = rootBeside(originalExpr, variable, seed.doubleValue(), -1.0, engine);
          }
          if (list1Root.isList1()) {
            addWithConjugate(list1Root.first(), originalExpr, solutionSet, engine);
          }
        }
      }
    }

    /** The most steps of {@link #rootBeside}. */
    private static final int MAX_BRACKET_STEPS = 40;

    /**
     * The root of <code>expr</code> between the extremum at <code>start</code> and the first point
     * of growing distance in the given direction where the sign is another one. Next to the
     * extremum the slope is almost 0, so that Newton's first step can lead too far away. The steps
     * get twice as long each time, and half as long towards the end of the real domain.
     *
     * @param direction <code>1.0</code> or <code>-1.0</code>
     * @return the rules of <code>FindRoot</code>, or {@link F#NIL} if there is no change of the sign
     */
    private static @AllowNIL IExpr rootBeside(IExpr expr, IExpr variable, double start,
        double direction, EvalEngine engine) {
      final IExpr f = expr.isEqual() ? F.Subtract(expr.first(), expr.second()) : expr;
      final double atStart =
          engine.evalQuiet(F.N(F.subst(f, variable, F.num(start)))).evalfNaN();
      if (!Double.isFinite(atStart) || atStart == 0.0) {
        return F.NIL;
      }
      double inner = start;
      double step = 1.0e-3 * Math.max(1.0, Math.abs(start));
      double factor = 2.0;
      for (int i = 0; i < MAX_BRACKET_STEPS; i++) {
        final double outer = inner + direction * step;
        final double value =
            engine.evalQuiet(F.N(F.subst(f, variable, F.num(outer)))).evalfNaN();
        if (!Double.isFinite(value)) {
          factor = 0.5;
        } else if (value * atStart < 0.0) {
          final IExpr bracket =
              F.List(variable, F.num(Math.min(inner, outer)), F.num(Math.max(inner, outer)));
          return FindRoot.rootsOnly(() -> engine.evalQuiet(
              F.FindRoot(f, bracket, F.Rule(S.Method, F.stringx("Brent")))));
        } else {
          inner = outer;
        }
        step *= factor;
      }
      return F.NIL;
    }

    /**
     * Add the rule <code>x->root</code>, and for a complex root also the one for its conjugate if
     * that is a root of <code>expr</code> too.
     */
    private static void addWithConjugate(IExpr rule, IExpr expr, Set<IExpr> solutionSet,
        EvalEngine engine) {
      final IExpr root = rule.second();
      if (hasNearRoot(solutionSet, root)) {
        return;
      }
      solutionSet.add(rule);
      if (root.isNumber() && !root.isReal()) {
        IExpr conjugate = ((INumber) root).conjugate();
        IExpr f = expr.isEqual() ? F.Subtract(expr.first(), expr.second()) : expr;
        double atRoot = engine.evalN(F.Abs(F.subst(f, rule.first(), root))).evalfNaN();
        double atConjugate = engine.evalN(F.Abs(F.subst(f, rule.first(), conjugate))).evalfNaN();
        if (atConjugate <= 1.0e-8 + 10.0 * atRoot && !hasNearRoot(solutionSet, conjugate)) {
          solutionSet.add(F.Rule(rule.first(), conjugate));
        }
      }
    }

    /** Whether the solutions have a number which differs from <code>root</code> by rounding only. */
    private static boolean hasNearRoot(Set<IExpr> solutionSet, IExpr root) {
      if (!root.isNumber()) {
        return false;
      }
      final org.hipparchus.complex.Complex z = root.evalfc();
      for (IExpr rule : solutionSet) {
        if (rule.second().isInexactNumber()
            && rule.second().evalfc().subtract(z).norm() <= 1.0e-10 * Math.max(1.0, z.norm())) {
          return true;
        }
      }
      return false;
    }

    /**
     * Checks if the inequation is a simple bound strictly defining the given variable.
     */
    private static boolean isSimpleVarBound(IExpr ineq, IExpr var) {
      if (ineq.isAST(S.Between, 3) && ineq.first().equals(var)) {
        return true;
      }
      if (ineq.isRelationalBinary() && !ineq.isAST(S.Equal) && !ineq.isAST(S.Unequal)) {
        boolean containsVar = false;
        boolean complexVar = false;
        for (int i = 1; i < ineq.size(); i++) {
          if (ineq.get(i).equals(var)) {
            containsVar = true;
          } else if (!ineq.get(i).isFree(var)) {
            complexVar = true;
          }
        }
        return containsVar && !complexVar;
      }
      return false;
    }

    public static IAST rootsOfUnivariatePolynomial(IExpr numerator, IExpr denominator,
        IExpr variable, EvalEngine engine) {
      return rootsOfUnivariatePolynomial(numerator, denominator, variable, false, engine);
    }

    /**
     * @param numericFlag if <code>true</code> the caller ({@link S#NSolve}) asked for a numerical
     *        solution. Note that this is not the same as {@link IExpr#isNumericMode()} of
     *        <code>numerator</code>: <code>NSolve</code> is regularly handed an <em>exact</em>
     *        polynomial like <code>x^5+2*x^3+x-7</code>, and without this flag the polynomial would
     *        be answered with inert {@link S#Root} objects which are only evaluated to numbers
     *        afterwards - in a different order, and running the numerical root finder once per
     *        root.
     */
    public static IAST rootsOfUnivariatePolynomial(IExpr numerator, IExpr denominator,
        IExpr variable, boolean numericFlag, EvalEngine engine) {
      IExpr temp = F.NIL;

      if (!numericFlag && denominator.isOne()) {
        IAST unityRoots = rootsOfCyclotomicFactors(numerator, variable, engine);
        if (unityRoots.isPresent()) {
          return unityRoots;
        }
      }
      if (!numericFlag) {
        IAST factorRoots = rootsOfSymbolicFactors(numerator, denominator, variable, engine);
        if (factorRoots.isPresent()) {
          return factorRoots;
        }
      }
      if (numerator.isNumericMode() && denominator.isOne()) {
        temp = RootsFunctions.complexRoots(numerator, F.list(variable), engine);
      }
      if (temp.isNIL()) {
        temp = RootsFunctions.rootsOfVariable(numerator, denominator, F.list(variable),
            numerator.isNumericMode(), !numericFlag, engine);
      }
      if (temp.isPresent()) {
        if (temp.isSameHeadSizeGE(S.List, 2)) {
          IAST rootsList = (IAST) temp;
          IASTAppendable resultList = F.mapList(rootsList, root -> F.Rule(variable, root));
          return QuarticSolver.sortASTArguments(resultList);
        }
      }
      return F.NIL;
    }

    /**
     * The solutions of a polynomial with rational coefficients which has a cyclotomic factor: its
     * roots are written as roots of unity, <code>(-1)^(2*k/d)</code>, the roots of the other factors
     * as usual, each root once.
     *
     * @return {@link F#NIL} if no factor of an index greater than 2 is cyclotomic
     */
    private static IAST rootsOfCyclotomicFactors(IExpr polynomial, IExpr variable,
        EvalEngine engine) {
      if (!polynomial.isPolynomial(F.list(variable))
          || !polynomial.isFree(y -> y.isSymbol() && !y.equals(variable), false)
          || !polynomial.isFree(y -> y.isInexactNumber() || y.isComplex(), true)) {
        return F.NIL;
      }
      IExpr factors = engine.evalQuiet(F.FactorList(polynomial));
      if (!factors.isList() || !((IAST) factors).exists(
          factor -> QuarticSolver.cyclotomicRoots(factor.first(), variable).isPresent())) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(8);
      for (IExpr factor : (IAST) factors) {
        int exponent = factor.second().toIntDefault();
        if (factor.first().isFree(variable)) {
          continue;
        }
        if (exponent < 1) {
          return F.NIL;
        }
        IAST roots = QuarticSolver.cyclotomicRoots(factor.first(), variable);
        if (roots.isNIL()) {
          IAST rules = rootsOfUnivariatePolynomial(factor.first(), F.C1, variable, false, engine);
          if (rules.isNIL()) {
            return F.NIL;
          }
          roots = rules.map(rule -> rule.isRuleAST() ? rule.second() : F.NIL);
        }
        // each root once: the solutions are repeated by their multiplicities afterwards
        roots.forEach(root -> result.append(F.Rule(variable, root)));
      }
      return QuarticSolver.sortASTArguments(result);
    }

    /**
     * The two opposite solutions of one variable are given with the negative one first, also if
     * the sign is one factor of a product:
     * <code>{{x->-Sqrt(a)/Sqrt(b)}, {x->Sqrt(a)/Sqrt(b)}}</code>.
     */
    private static IASTMutable withNegativeSolutionFirst(IASTMutable solutions,
        EvalEngine engine) {
      if (solutions.argSize() == 2 && solutions.arg2().isList1()
          && solutions.arg2().first().isRuleAST()
          && solutions.arg2().first().second().isNegativeSigned()
          && hasOppositeValues(solutions, engine)) {
        IASTMutable swapped = solutions.copy();
        swapped.set(1, solutions.arg2());
        swapped.set(2, solutions.arg1());
        return swapped;
      }
      return solutions;
    }

    /** The largest number of terms of a polynomial which {@link #rootsOfSymbolicFactors} factors. */
    private static final int MAX_FACTORED_TERMS = 64;

    /**
     * A polynomial with symbolic coefficients is solved factor by factor if it splits over the
     * rational functions of its parameters: <code>x^2-(a+b)*x+a*b</code> has the roots
     * <code>a</code> and <code>b</code> and not the radicals of the formula of a quadratic, whose
     * discriminant is a perfect square. A binomial like <code>x^3-a^3</code> is left to the roots
     * of unity.
     *
     * @return the rules of the roots, or {@link F#NIL} if the polynomial isn't of this kind or
     *         doesn't split
     */
    private static IAST rootsOfSymbolicFactors(IExpr numerator, IExpr denominator, IExpr variable,
        EvalEngine engine) {
      if (!isFactoredWithParameters(numerator, variable)) {
        return F.NIL;
      }
      IAST powers = engine.evaluate(F.Exponent(numerator, variable, S.List)).makeList();
      if (powers.argSize() < 3) {
        return F.NIL;
      }
      IExpr factored = engine.evalQuiet(F.Factor(numerator));
      IAST factors = factored.isTimes() ? (IAST) factored : F.list(factored);
      int splits = 0;
      for (IExpr factor : factors) {
        if (!factor.isFree(variable)) {
          splits += factor.isPower() ? 2 : 1;
        }
      }
      if (splits < 2) {
        return F.NIL;
      }
      IASTAppendable rules = F.ListAlloc();
      for (IExpr factor : factors) {
        final IExpr base = factor.isPower() ? factor.base() : factor;
        if (base.isFree(variable)) {
          continue;
        }
        IAST roots = rootsOfUnivariatePolynomial(engine.evaluate(F.Expand(base)), F.C1, variable,
            false, engine);
        if (roots.isNIL()) {
          return F.NIL;
        }
        for (IExpr rule : roots) {
          if (!rules.contains(rule)
              && !engine.evaluate(F.subst(denominator, (IAST) rule)).isZero()) {
            rules.append(rule);
          }
        }
      }
      return QuarticSolver.sortASTArguments(rules);
    }

    /** Does {@link #rootsOfSymbolicFactors} factor this polynomial with parameters? */
    private static boolean isFactoredWithParameters(IExpr polynomial, IExpr variable) {
      if (!variable.isSymbol() || !polynomial.isPlus() || polynomial.argSize() < 3
          || polynomial.argSize() > MAX_FACTORED_TERMS || polynomial.isNumericMode()
          || polynomial.has(x -> x.isInexactNumber() || x.isComplex(), false)) {
        return false;
      }
      final IAST parameters = new VariablesSet(polynomial).getVarList();
      return parameters.argSize() >= 2 && parameters.contains(variable)
          && polynomial.isPolynomial(parameters);
    }

    /**
     * The roots of a polynomial with parameters, factor by factor. A factor of degree 5 or more
     * without a formula for its roots gives <code>Root</code> objects.
     *
     * @return {@link F#NIL} if the roots of a factor can't be given
     */
    private static @AllowNIL IAST parametricRootRules(IExpr polynomial, IExpr variable,
        EvalEngine engine) {
      IExpr factored = engine.evalQuiet(F.Factor(polynomial));
      IAST factors = factored.isTimes() ? (IAST) factored : F.list(factored);
      IASTAppendable rules = F.ListAlloc();
      for (IExpr factor : factors) {
        final IExpr base =
            factor.isPower() && factor.exponent().isInteger() ? factor.base() : factor;
        if (base.isFree(variable)) {
          continue;
        }
        IAST roots = rootsOfUnivariatePolynomial(engine.evaluate(F.Expand(base)), F.C1, variable,
            false, engine);
        if (roots.isNIL()) {
          IExpr solutions = parametricRoots(base, variable, Integer.MAX_VALUE, engine);
          if (!solutions.isList()) {
            return F.NIL;
          }
          roots = ((IAST) solutions).map(solution -> solution.first());
        }
        for (IExpr rule : roots) {
          if (!rules.contains(rule)) {
            rules.append(rule);
          }
        }
      }
      // Root objects stay in the order of their numbers
      return rules;
    }

    /**
     * Is <code>factor</code> a polynomial with parameters in exactly one of the variables, whose
     * roots can only be given as <code>Root</code> objects?
     */
    private static boolean isParametricFactor(IExpr factor, IAST variables, EvalEngine engine) {
      final IAST dependent = variables.select(v -> !factor.isFree(v));
      return dependent.argSize() == 1
          && parametricRoots(factor, dependent.arg1(), 1, engine).isPresent();
    }

    /**
     * Solve the list of equations recursively. Return a list of rules <code>
     * {var1->expr1, var1->expr2, ...}</code> (typically for NSolve function) or return a &quot;list
     * of list of rules&quot; (typically for Solve function) <code>
     * {{var1->expr11, var1->expr12,...}, {var1->expr21, var1->expr22,...}, ...}</code>. The method
     * solves for the first variable from the <code>variables</code> list and inserts the solution
     * back in the remaining equations and calls the method recursively again with this new system.
     *
     * @param termsEqualZeroList the list of expressions, which should equal <code>0</code>
     * @param inequationsList a list of inequality constraints
     * @param numericFlag if <code>true</code>, try to find a numeric solution
     * @param variables the variables for which the equations should be solved
     * @param engine
     * @return a list of rules (typically NSolve) or a list of list of rules (typically Solve) of
     *         the solutions, <code>F.NIL</code> otherwise.
     */
    public IExpr solveRecursive(IASTMutable termsEqualZeroList, IAST inequationsList,
        boolean numericFlag, IAST variables, EvalEngine engine) {
      IASTMutable temp = solveTimesEquationsRecursively(termsEqualZeroList, inequationsList,
          numericFlag, variables, true, engine);
      if (temp.isPresent()) {
        if (!numericFlag) {
          temp = simplifyRadicands(temp, engine);
        }
        return solveNumeric(withNegativeSolutionFirst(QuarticSolver.sortASTArguments(temp), engine),
            numericFlag, engine);
      }

      // Kernel homogenization for systems in which every variable occurs only under a single
      // invertible kernel - radicals (fractional powers), trigonometric or hyperbolic functions, or
      // a mix of these. It declines every other system cheaply and runs first, because it inverts
      // each kernel on its own and therefore finds all solution families; the elimination below
      // only finds the principal branch of the eliminated variable.
      IExpr result = F.NIL;
      if (variables.argSize() >= 2) {
        result = solveViaKernelHomogenization(termsEqualZeroList, inequationsList, numericFlag,
            variables, engine);
        if (result.isPresent()) {
          return result;
        }
      }

      if (termsEqualZeroList.size() == 2 && variables.size() == 2 && inequationsList.isEmpty()) {
        result = solveTwoVariableSystem(termsEqualZeroList, numericFlag, variables.arg1(), engine);
        if (!numericFlag && result.isListOfLists()) {
          IASTMutable simplified = simplifyRadicands((IASTMutable) result, engine);
          if (simplified != result || hasOppositeValues((IAST) result, engine)) {
            // the negative root -Sqrt(...) before the positive one
            result = QuarticSolver.sortASTArguments(simplified);
          }
        }
      } else if (termsEqualZeroList.size() > 2 && variables.size() >= 3) {
        result = solveMultiVariableSystem(termsEqualZeroList, inequationsList, numericFlag,
            variables, engine);
      }
      return result;
    }

    /**
     * Whether two of the solutions of one variable are the negatives of each other, as
     * <code>y -> Sqrt(4-x^2)</code> and <code>y -> -Sqrt(4-x^2)</code>.
     */
    private static boolean hasOppositeValues(IAST solutions, EvalEngine engine) {
      for (int i = 1; i < solutions.size(); i++) {
        IExpr first = solutions.get(i);
        if (first.argSize() != 1 || !first.first().isRuleAST()) {
          return false;
        }
        for (int j = i + 1; j < solutions.size(); j++) {
          IExpr second = solutions.get(j);
          if (second.argSize() == 1 && second.first().isRuleAST()
              && engine.evaluate(F.Plus(first.first().second(), second.first().second()))
                  .isZero()) {
            return true;
          }
        }
      }
      return false;
    }

    /**
     * The solutions with every square root of a polynomial radicand, whose expanded form is
     * shorter, written with the expanded radicand as one fraction:
     * <code>Sqrt(-4+(9-2*x)^2/9+4*x-x^2)</code> is <code>Sqrt(45-5*x^2)/3</code>.
     */
    private static IASTMutable simplifyRadicands(IASTMutable solutions, EvalEngine engine) {
      IExpr result = solutions.replaceAll(x -> {
        if (x.isPower() && x.exponent().equals(F.C1D2) && x.base().isAST()
            && !x.base().isNumericFunction(true)) {
          IExpr radicand = x.base();
          IAST variables = new VariablesSet(radicand).getVarList();
          if (variables.argSize() > 0 && radicand.isPolynomial(variables)) {
            IExpr expanded = engine.evaluate(F.Together(F.Expand(radicand)));
            if (expanded.leafCount() < radicand.leafCount()) {
              return engine.evaluate(F.Sqrt(expanded));
            }
          }
        }
        return F.NIL;
      });
      if (result.isPresent() && result.isList()) {
        return (IASTMutable) engine.evaluate(result);
      }
      return solutions;
    }

    /** The largest system in which an equation is also compared as a multiple of another. */
    private static final int MAX_MULTIPLE_TEST_EQUATIONS = 6;

    /** The largest term which is compared as a multiple of another. */
    private static final int MAX_MULTIPLE_TEST_LEAVES = 120;

    /**
     * The equations without the ones which say what an earlier one already said: the same term, or
     * a numeric multiple of it.
     *
     * <p>
     * A repeated equation changes nothing about the solutions and a good deal about how they are
     * looked for: <code>{x^2+y==2, x^2+y==2}</code> in <code>{x, y}</code> counts as two equations
     * for two variables, so it was not read as the underdetermined system it is.
     */
    /**
     * Drop the terms which are sums of quotients of the variables cancelling to <code>0</code>,
     * like <code>x-(x+a*x)/(1+a)</code>: their equation holds for every value of the variables.
     *
     * @param termsEqualZeroList the expressions which should equal <code>0</code>
     * @param variables the variables to solve for
     * @param engine the evaluation engine
     * @return the remaining terms, or <code>termsEqualZeroList</code> itself if none vanishes
     */
    private static IASTMutable dropVanishingQuotients(IASTMutable termsEqualZeroList,
        IAST variables, EvalEngine engine) {
      IASTAppendable kept = null;
      for (int i = 1; i < termsEqualZeroList.size(); i++) {
        IExpr term = termsEqualZeroList.get(i);
        boolean vanishes = term.isPlus() && !term.isFree(Predicates.in(variables), true)
            && term.has(x -> x.isPower() && x.exponent().isNegativeSigned()
                && !x.base().isNumber(), true)
            && engine.evalQuiet(F.Together(term)).isZero();
        if (vanishes && kept == null) {
          kept = F.ListAlloc(termsEqualZeroList.argSize());
          kept.appendArgs(termsEqualZeroList, i);
        } else if (!vanishes && kept != null) {
          kept.append(term);
        }
      }
      return kept != null ? kept : termsEqualZeroList;
    }

    private static IASTMutable dropRepeatedEquations(IASTMutable termsEqualZeroList,
        EvalEngine engine) {
      int size = termsEqualZeroList.argSize();
      if (size < 2) {
        return termsEqualZeroList;
      }
      IASTAppendable kept = F.ListAlloc(size);
      for (int i = 1; i <= size; i++) {
        IExpr term = termsEqualZeroList.get(i);
        boolean repeated = false;
        for (int k = 1; k <= kept.argSize() && !repeated; k++) {
          IExpr earlier = kept.get(k);
          if (term.equals(earlier)) {
            repeated = true;
          } else if (size <= MAX_MULTIPLE_TEST_EQUATIONS && !term.isNumber() && !earlier.isNumber()
              && term.leafCount() <= MAX_MULTIPLE_TEST_LEAVES
              && earlier.leafCount() <= MAX_MULTIPLE_TEST_LEAVES) {
            IExpr quotient = engine.evaluate(F.Cancel(F.Divide(term, earlier)));
            repeated = quotient.isNumber() && !quotient.isZero();
          }
        }
        if (!repeated) {
          kept.append(term);
        }
      }
      return kept.argSize() == size ? termsEqualZeroList : kept;
    }

    /**
     * Solve an underdetermined system, i.e. a system with fewer equations than variables. Such a
     * system has no isolated solutions; the variables that cannot be determined stay free
     * parameters and the remaining ones are expressed in terms of them, e.g.
     * <code>Solve(x^2 - y^3 == 1, {x, y})</code> gives
     * <code>{{x -> -Sqrt(1 + y^3)}, {x -> Sqrt(1 + y^3)}}</code> with <code>y</code> free.
     *
     * <p>
     * Currently restricted to a single equation: the variable of lowest (positive) polynomial
     * degree is solved for - it yields the algebraically simplest radical - and every other
     * variable is left as a parameter. Ties are broken by the order in the variable list.
     *
     * @param termsEqualZeroList the equations as expressions which should be <code>== 0</code>
     * @param inequationsList inequality constraints; underdetermined solving is only attempted when
     *        this is empty
     * @param numericFlag if <code>true</code> evaluate the solutions numerically
     * @param variables the variables to solve for
     * @param engine the evaluation engine
     * @return a "list of solution lists", or {@link F#NIL} if the system isn't underdetermined or
     *         no solve variable could be determined
     */
    private IExpr solveUnderdetermined(IASTMutable termsEqualZeroList, IAST inequationsList,
        boolean numericFlag, IAST variables, EvalEngine engine) {
      if (termsEqualZeroList.argSize() >= variables.argSize() || variables.argSize() < 2
          || !inequationsList.isEmpty()) {
        return F.NIL;
      }
      if (termsEqualZeroList.argSize() > 1) {
        // several equations: solve for as many variables as there are equations, the others stay
        // free; the sets of later variables are tried first, and the first which gives solutions
        // is taken - Solve({a*c==0, b*c==1}, {a, b, c}) is {{a->0, c->1/b}}
        int n = variables.argSize();
        int k = termsEqualZeroList.argSize();
        if (n > 8) {
          return F.NIL;
        }
        java.util.List<int[]> subsets = new java.util.ArrayList<int[]>();
        collectSubsets(n, k, 0, new int[k], 0, subsets);
        subsets.sort((p, q) -> {
          int sumP = java.util.Arrays.stream(p).sum();
          int sumQ = java.util.Arrays.stream(q).sum();
          if (sumP != sumQ) {
            return Integer.compare(sumQ, sumP);
          }
          for (int i = k - 1; i >= 0; i--) {
            if (p[i] != q[i]) {
              return Integer.compare(q[i], p[i]);
            }
          }
          return 0;
        });
        for (int[] subset : subsets) {
          IASTAppendable solveVariables = F.ListAlloc(k);
          for (int index : subset) {
            solveVariables.append(variables.get(index + 1));
          }
          IExpr result = solveRecursive(termsEqualZeroList.copy(), inequationsList, numericFlag,
              solveVariables, engine);
          if (result.isListOfLists() && result.argSize() > 0) {
            return result;
          }
        }
        return F.NIL;
      }
      IExpr equation = termsEqualZeroList.arg1();
      IExpr byFactors =
          solveUnderdeterminedFactors(equation, inequationsList, numericFlag, variables, engine);
      if (byFactors.isPresent()) {
        return byFactors;
      }
      // a variable which occurs only as a linear term with a numeric coefficient comes first -
      // b in a*x + b == 0 - the last such one when there are several
      IExpr solveVariable = F.NIL;
      for (int i = variables.argSize(); i >= 1; i--) {
        IExpr variable = variables.get(i);
        if (variable.isSymbol() && !equation.isFree(variable)
            && equation.isPolynomial(F.list(variable))
            && S.Exponent.of(engine, equation, variable).isOne()
            && S.Coefficient.of(engine, equation, variable).isNumber()) {
          solveVariable = variable;
          break;
        }
      }
      if (solveVariable.isPresent()) {
        return solveRecursive(termsEqualZeroList, inequationsList, numericFlag,
            F.list(solveVariable), engine);
      }
      // choose the variable with the lowest positive degree in the (polynomial) equation
      long minDegree = Long.MAX_VALUE;
      for (int i = 1; i < variables.size(); i++) {
        IExpr variable = variables.get(i);
        if (!variable.isSymbol() || equation.isFree(variable)
            || !equation.isPolynomial(F.list(variable))) {
          // a variable the equation isn't polynomial in (e.g. x in Sin(x) + y == 1) can't be
          // ranked by degree; leave it as a free parameter and try the remaining ones
          continue;
        }
        long degree = S.Exponent.of(engine, equation, variable).toLongDefault();
        // "<=" so that on equal degree the LAST such variable wins: the earlier variables stay
        // the free parameters, e.g. Solve({x*y == 1}, {x, y}) -> {{y -> 1/x}}
        if (degree > 0 && degree <= minDegree) {
          minDegree = degree;
          solveVariable = variable;
        }
      }
      if (solveVariable.isNIL()) {
        return F.NIL;
      }
      return solveRecursive(termsEqualZeroList, inequationsList, numericFlag, F.list(solveVariable),
          engine);
    }

    /** The largest polynomial whose factors are solved one by one. */
    private static final int MAX_FACTOR_SPLIT_LEAVES = 300;

    /** The time for factoring an underdetermined equation, in milliseconds. */
    private static final long FACTOR_SPLIT_MILLIS = 1000L;

    /**
     * Solve an underdetermined equation which is a product of several factors in the variables
     * factor by factor: every factor gives its own family of solutions, and the union is the
     * solution of the product - <code>(x-2)*(y^2-x)==0</code> holds for <code>x==2</code> and for
     * <code>x==y^2</code>.
     *
     * @return {@link F#NIL} if the equation has less than two distinct factors in the variables, or
     *         a factor can't be solved
     */
    private @AllowNIL IExpr solveUnderdeterminedFactors(IExpr equation, IAST inequationsList,
        boolean numericFlag, IAST variables, EvalEngine engine) {
      if (equation.leafCount() > MAX_FACTOR_SPLIT_LEAVES || !equation.isPolynomial(variables)) {
        return F.NIL;
      }
      IExpr factorList = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.FactorList(equation)), FACTOR_SPLIT_MILLIS);
      if (!factorList.isListOfLists()) {
        return F.NIL;
      }
      IASTAppendable factors = F.ListAlloc(((IAST) factorList).argSize());
      for (IExpr pair : (IAST) factorList) {
        IExpr factor = pair.first();
        if (!factor.isFree(x -> variables.exists(v -> v.equals(x)), true)
            && !factors.exists(f -> f.equals(factor))) {
          factors.append(factor);
        }
      }
      if (factors.argSize() < 2) {
        return F.NIL;
      }
      IASTAppendable solutions = F.ListAlloc(factors.argSize());
      for (IExpr factor : factors) {
        IExpr result = solveUnderdetermined(F.list(factor).copy(), inequationsList, numericFlag,
            variables, engine);
        if (!result.isList()) {
          return F.NIL;
        }
        solutions.appendArgs((IAST) result);
      }
      return engine.evaluate(F.Union(solutions));
    }

    /**
     * The solutions of a polynomial system with infinitely many solutions one of whose equations is
     * a product: those of the systems with each of its factors instead,
     * <code>x==-1 &amp;&amp; y*z==x</code> and <code>y+z==0 &amp;&amp; y*z==x</code> for
     * <code>(x+1)*(y+z)==0 &amp;&amp; y*z==x</code>.
     *
     * @return {@link F#NIL} if the system isn't of this kind or a case isn't solved
     */
    private @AllowNIL IExpr solveCasesOfFactors(IAST termsEqualZero, IAST variables,
        EvalEngine engine) {
      if (termsEqualZero.argSize() < 2 || variables.argSize() < 2
          || !variables.forAll(IExpr::isSymbol)
          || !termsEqualZero.forAll(term -> PolynomialsUtils.isRationalPolynomial(term, variables))
          || !PolynomialSystem.hasInfinitelyManySolutions(termsEqualZero, variables, engine)) {
        return F.NIL;
      }
      for (int i = 1; i < termsEqualZero.size(); i++) {
        final IExpr term = termsEqualZero.get(i);
        if (term.isFree(x -> variables.contains(x), true)
            || term.leafCount() > MAX_FACTOR_SPLIT_LEAVES) {
          continue;
        }
        final IExpr factorList = TimeLimits.callOrNil(engine,
            () -> engine.evalQuiet(F.FactorList(term)), FACTOR_SPLIT_MILLIS);
        if (!factorList.isListOfLists()) {
          continue;
        }
        final IAST factors = ((IAST) factorList).map(pair -> pair.first(), 1)
            .select(factor -> !factor.isFree(x -> variables.contains(x), true));
        if (factors.argSize() < 2) {
          continue;
        }
        final IAST rest = termsEqualZero.removeAtCopy(i);
        final Set<IExpr> solutions = new TreeSet<IExpr>();
        for (IExpr factor : factors) {
          engine.checkTimeLimit();
          final IAST system =
              rest.appendClone(factor).map(polynomial -> F.Equal(polynomial, F.C0), 1);
          final IExpr solved = engine.evalQuiet(F.Solve(system, variables));
          if (solved.isEmptyList()) {
            continue;
          }
          if (!solved.isListOfLists()) {
            return F.NIL;
          }
          ((IAST) solved).forEach(solution -> solutions.add(solution));
        }
        return withoutSpecialCases(F.ListAlloc(solutions), engine);
      }
      return F.NIL;
    }

    /**
     * Without the solutions which are contained in another one: <code>{x->0,y->0}</code> in
     * <code>{x->0}</code>, where <code>y</code> has any value.
     */
    private static IAST withoutSpecialCases(IAST solutions, EvalEngine engine) {
      final IASTAppendable result = F.ListAlloc(solutions.argSize());
      for (int i = 1; i < solutions.size(); i++) {
        final IAST special = (IAST) solutions.get(i);
        boolean contained = false;
        for (int j = 1; j < solutions.size() && !contained; j++) {
          final IAST general = (IAST) solutions.get(j);
          contained = i != j && general.argSize() < special.argSize()
              && general.forAll(rule -> engine.evalQuiet(F.Together(F.Subtract(
                  F.subst(rule.first(), special), F.subst(rule.second(), special)))).isZero());
        }
        if (!contained) {
          result.append(special);
        }
      }
      return result;
    }

    /** All sets of <code>k</code> of the positions <code>0..n-1</code>, in increasing order. */
    private static void collectSubsets(int n, int k, int start, int[] current, int size,
        java.util.List<int[]> subsets) {
      if (size == k) {
        subsets.add(current.clone());
        return;
      }
      for (int i = start; i < n; i++) {
        current[size] = i;
        collectSubsets(n, k, i + 1, current, size + 1, subsets);
      }
    }

    private static IAST reversed(IAST list) {
      IASTAppendable result = F.ListAlloc(list.argSize());
      for (int i = list.argSize(); i >= 1; i--) {
        result.append(list.get(i));
      }
      return result;
    }

    /** The rules of <code>solution</code> in the order of <code>variables</code>. */
    private static IAST sortByVariables(IAST solution, IAST variables) {
      IASTAppendable sorted = F.ListAlloc(solution.argSize());
      for (IExpr variable : variables) {
        for (IExpr rule : solution) {
          if (rule.isRuleAST() && rule.first().equals(variable)) {
            sorted.append(rule);
          }
        }
      }
      for (IExpr rule : solution) {
        // a rule for a variable which was eliminated before, which is not among these
        if (!rule.isRuleAST() || !variables.exists(v -> v.equals(rule.first()))) {
          sorted.append(rule);
        }
      }
      return sorted.argSize() == solution.argSize() ? sorted : solution;
    }

    /**
     * Whether a solution leaves one of the requested variables without a rule, which makes it a
     * parametric family rather than a solution for all of them.
     */
    private static boolean leavesVariablesFree(IExpr result, IAST variables) {
      if (!result.isListOfLists() || result.argSize() == 0) {
        return false;
      }
      IAST first = (IAST) result.first();
      if (first.argSize() == 0) {
        return false;
      }
      for (IExpr variable : variables) {
        if (!first.exists(rule -> rule.isRuleAST() && rule.first().equals(variable))) {
          return true;
        }
      }
      return false;
    }

    /**
     * Put a polynomial equation in which one of the variables has degree 1 first. The elimination
     * below takes the first equation, and a variable of a higher degree is eliminated by its
     * principal root only: <code>x -&gt; (1/y)^(1/3)</code> from <code>x^3*y == 1</code> drops two
     * of the three branches, while <code>x -&gt; 1/y^3</code> from <code>x*y^3 == 1</code> drops
     * none.
     */
    private static IASTMutable linearEquationFirst(IASTMutable termsEqualZeroList, IAST vars) {
      if (termsEqualZeroList.argSize() < 2 || !termsEqualZeroList.arg1().isPolynomial(vars)
          || hasVariableOfDegreeOne(termsEqualZeroList.arg1(), vars)) {
        // the principal root is the trouble of polynomial systems only
        return termsEqualZeroList;
      }
      for (int i = 2; i < termsEqualZeroList.size(); i++) {
        if (hasVariableOfDegreeOne(termsEqualZeroList.get(i), vars)) {
          IASTMutable reordered = termsEqualZeroList.copy();
          reordered.set(1, termsEqualZeroList.get(i));
          reordered.set(i, termsEqualZeroList.arg1());
          return reordered;
        }
      }
      return termsEqualZeroList;
    }

    /** Test if <code>term</code> is a polynomial in which one of the variables has degree 1. */
    private static boolean hasVariableOfDegreeOne(IExpr term, IAST vars) {
      if (!term.isPolynomial(vars)) {
        return false;
      }
      for (int i = 1; i < vars.size(); i++) {
        if (hasDegreeOne(term, vars.get(i))) {
          return true;
        }
      }
      return false;
    }

    private static boolean hasDegreeOne(IExpr polynomial, IExpr variable) {
      return !polynomial.isFree(variable) && EvalEngine.get()
          .evalQuiet(F.Exponent(F.Expand(polynomial), variable)).toIntDefault() == 1;
    }

    /**
     * The indices of <code>vars</code>, those of the variables which have degree 1 in the
     * polynomial <code>equation</code> first: they are eliminated without dropping a branch.
     */
    private static int[] degreeOneVariablesFirst(IExpr equation, IAST vars) {
      int[] order = new int[vars.size()];
      int k = 1;
      boolean polynomial = equation.isPolynomial(vars);
      if (polynomial) {
        // a later variable first: the earlier ones stay free in an underdetermined system
        for (int i = vars.size() - 1; i >= 1; i--) {
          if (hasDegreeOne(equation, vars.get(i))) {
            order[k++] = i;
          }
        }
      }
      for (int i = 1; i < vars.size(); i++) {
        if (!polynomial || !hasDegreeOne(equation, vars.get(i))) {
          order[k++] = i;
        }
      }
      return order;
    }

    private IExpr solveMultiVariableSystem(IASTMutable termsEqualZeroList, IAST inequationsList,
        boolean numericFlag, final IAST vars, EvalEngine engine) {
      termsEqualZeroList = linearEquationFirst(termsEqualZeroList, vars);
      // expensive recursion try
      IExpr firstEquation = termsEqualZeroList.arg1();

      // the other equations, which every attempt below starts from: an attempt that fails must
      // not take an equation away from the next one
      final IASTMutable reducedEqualZeroList = termsEqualZeroList.removeAtCopy(1);
      // the last elimination with several branches, for the last resort below
      IAST branchRules = null;
      int branchIndex = -1;
      final int[] order = degreeOneVariablesFirst(firstEquation, vars);
      for (int k = 1; k < vars.size(); k++) {
        final int i = order[k];
        IExpr variable = vars.get(i);

        IAST[] reduced = Eliminate.eliminateOneVariable(F.list(F.Equal(firstEquation, F.C0)),
            variable, true, engine);
        if (reduced != null) {
          // oneVariableRule = ( firstVariable -> reducedExpression )
          final IAST oneVariableRule = reduced[1];
          if (oneVariableRule != null && oneVariableRule.isListOfRules(false)) {
            // the last variable with several branches: the earlier ones stay free
            branchRules = oneVariableRule;
            branchIndex = i;
          }
          // Eliminate.eliminateOneVariable() returns a *list* of rules when the variable has
          // several branches (e.g. x -> +/-Sqrt(y) from x^2 - y == 0). Substituting such a
          // multi-branch elimination as if it were a single ( variable -> value ) rule both drops
          // solution branches and builds a malformed nested rule ( variable -> ( variable ->
          // value ) ), so skip it (before removing the first equation) and prefer a different
          // variable whose elimination yields a single rule (e.g. y -> x^2 from the same
          // equation). A pure polynomial system always has such a variable; anything else is left
          // to the fall-through strategies (solveViaKernelHomogenization, ...).
          if (oneVariableRule != null && oneVariableRule.isListOfRules(false)) {
            continue;
          }
          final IAST variables = vars.splice(i);
          IExpr replaced = reducedEqualZeroList.replaceAll(oneVariableRule);
          if (replaced.isNIL() && inequationsList.isEmpty() && intervalDataMap.isEmpty()) {
            // the other equations don't have the variable, as x^3-2==0 for y -> x+x^2: they stay as
            // they are. An inequality for the variable would be applied before its value is known
            replaced = reducedEqualZeroList.copy();
          }
          if (replaced.isList()) {
            // y*(-y) is no product with two factors
            replaced = ((IAST) replaced).map(term -> engine.evaluate(term), 1);
          }
          if (replaced.isList() && hasContradiction((IAST) replaced, engine)) {
            // c -> 0 from a*c==0 turns b*c==1 into -1==0: no solution with this value, but the
            // generic elimination drops the branch a==0, so the system is left to the others
            continue;
          }
          if (replaced.isList()) {
            IExpr subResult = solveRecursive((IASTMutable) replaced, inequationsList, numericFlag,
                variables, engine);
            if (subResult.isListOfLists()) {
              IExpr value = oneVariableRule.second();
              IASTMutable result = F.mapList((IAST) subResult, t -> {
                final IAST listOfRules = (IAST) t;
                IExpr replaceAllExpr = value.replaceAll(listOfRules);
                if (replaceAllExpr.isPresent()) {
                  replaceAllExpr = S.Simplify.of(engine, replaceAllExpr);
                  if (numericFlag) {
                    // the substituted value of NSolve has numeric coefficients like the others
                    replaceAllExpr = engine.evalN(replaceAllExpr);
                  }
                  return listOfRules.appendClone(F.Rule(variable, replaceAllExpr));
                }
                if (value.isFree(f -> vars.contains(f), true)
                    || isFreeOfBoundVariables(value, variable, listOfRules)) {
                  return listOfRules.appendClone(F.Rule(variable, value));
                }
                return F.NIL;
              });
              return crossChecking(termsEqualZeroList, result, engine);
            } else if (subResult.isEmptyList()) {
              // no solution with this value of the variable, which may be one branch of several:
              // the system is left to the next variable and the methods after this one
              continue;
            } else if (subResult.isList()) { // important for NSolve
              IExpr value = oneVariableRule.second();
              replaced = value.replaceAll((IAST) subResult);
              if (replaced.isPresent()) {
                IASTAppendable result = ((IAST) subResult).copyAppendable();
                result.append(F.Rule(variable, replaced));
                return crossChecking(termsEqualZeroList, result, engine);
              }
              if (value.isFree(f -> vars.contains(f), true)) {
                IASTAppendable result = ((IAST) subResult).copyAppendable();
                result.append(F.Rule(variable, value));
                return crossChecking(termsEqualZeroList, result, engine);
              }
            }
          }
        }
      }
      if (branchRules != null) {
        return solveBranches(termsEqualZeroList, inequationsList, numericFlag, vars, branchIndex,
            branchRules, engine);
      }
      return F.NIL;
    }

    /**
     * Test if <code>value</code> of the eliminated <code>variable</code> depends only on variables
     * which the <code>rules</code> leave free: in an underdetermined system they are parameters,
     * like <code>d</code> in <code>b -&gt; d</code> with <code>{c -&gt; Sqrt(1-d^2)}</code>.
     */
    private static boolean isFreeOfBoundVariables(IExpr value, IExpr variable, IAST rules) {
      return value.isFree(variable, true)
          && !rules.exists(rule -> rule.isRuleAST() && !value.isFree(rule.first(), true));
    }

    /** Whether one of the expressions which have to be zero evaluates to a nonzero number. */
    private static boolean hasContradiction(IAST termsEqualZero, EvalEngine engine) {
      for (IExpr term : termsEqualZero) {
        IExpr value = engine.evaluate(term);
        if (value.isNumber() && !value.isZero()) {
          return true;
        }
      }
      return false;
    }

    /**
     * Solve the system once for every branch of the elimination of the first equation, when no
     * variable has an elimination with a single branch: in
     * <code>{E^x==3*x, y==x+1}</code> the first equation has the two solutions
     * <code>x -> -ProductLog(-1/3)</code> and <code>x -> -ProductLog(-1,-1/3)</code>, and each one
     * gives its own <code>y</code>.
     *
     * @param branchIndex the index in <code>vars</code> of the variable which was eliminated
     * @param branchRules the rules <code>variable -> value</code> of the branches
     * @return {@link F#NIL} if the system isn't solved for every branch
     */
    private IExpr solveBranches(IASTMutable termsEqualZeroList, IAST inequationsList,
        boolean numericFlag, final IAST vars, int branchIndex, IAST branchRules,
        EvalEngine engine) {
      final IExpr variable = vars.get(branchIndex);
      final IAST variables = vars.splice(branchIndex);
      final IAST rest = termsEqualZeroList.removeAtCopy(1);
      IASTAppendable solutions = F.ListAlloc(branchRules.argSize());
      for (IExpr branch : branchRules) {
        IExpr replaced = rest.replaceAll((IAST) branch);
        if (!replaced.isList()) {
          return F.NIL;
        }
        replaced = ((IAST) replaced).map(term -> engine.evaluate(term), 1);
        if (hasContradiction((IAST) replaced, engine)) {
          // no solution in this branch
          continue;
        }
        if (((IAST) replaced).forAll(term -> engine.evaluate(F.Expand(term)).isZero())) {
          // the other equations hold for every value of the remaining variables, like a second
          // copy of c^2+d^2==1 for c -> Sqrt(1-d^2): the branch itself is the solution
          solutions.append(F.list(branch));
          continue;
        }
        IExpr subResult =
            solveRecursive((IASTMutable) replaced, inequationsList, numericFlag, variables, engine);
        if (subResult.isList() && subResult.argSize() == 0) {
          // no solution in this branch
          continue;
        }
        if (!subResult.isListOfLists()) {
          return F.NIL;
        }
        IExpr value = branch.second();
        for (IExpr solution : (IAST) subResult) {
          IAST listOfRules = (IAST) solution;
          IExpr branchValue = value.replaceAll(listOfRules);
          if (branchValue.isPresent()) {
            branchValue = S.Simplify.of(engine, branchValue);
          } else if (value.isFree(f -> vars.contains(f), true)
              || isFreeOfBoundVariables(value, variable, listOfRules)) {
            branchValue = value;
          } else {
            return F.NIL;
          }
          solutions.append(listOfRules.appendClone(F.Rule(variable, branchValue)));
        }
      }
      return crossChecking(termsEqualZeroList, solutions, engine);
    }

    /**
     * Solve a multi-variable system in which every solve variable occurs only under a single
     * invertible kernel: a radical (fractional power of the variable), or a trigonometric /
     * hyperbolic function of the bare variable, or a mix of these. Examples:
     * <code>{3*Sqrt(x)+2*Sqrt(y)==16, 2*Sqrt(x)-3*Sqrt(y)==-11}</code>,
     * <code>{3*Sin(x)+2*Sin(y)==7/2, 2*Sin(x)-3*Sin(y)==-2}</code>,
     * <code>{3*Sqrt(x)+2*Sin(y)==7, 2*Sqrt(x)-2*Sin(y)==3}</code>.
     *
     * <p>
     * Reuses {@link PolynomialHomogenization}: a single shared instance substitutes each kernel
     * sub-expression with a fresh dummy variable (consistently across all equations), yielding a
     * polynomial system in the dummies. That system is solved for the kernel <em>values</em>. Each
     * kernel value then produces a decoupled equation <code>kernel(variable) == value</code> (via
     * {@link PolynomialHomogenization#replaceBackward(IExpr)}); handing the decoupled system back
     * to {@link S#Solve} lets the ordinary single-variable machinery invert every kernel -
     * including the periodic {@code ConditionalExpression} branches of the trig/hyperbolic inverses
     * and the cross-product across variables. Finally the candidates are cross-checked against the
     * original equations, which discards branches inconsistent with the principal root (e.g. a
     * negative square root).
     *
     * @param termsEqualZeroList the equations as expressions which should be <code>== 0</code>
     * @param inequationsList inequality constraints; kernel homogenization is only attempted when
     *        this is empty
     * @param numericFlag if <code>true</code> evaluate the sub-solutions numerically
     * @param variables the variables to solve for
     * @param engine the evaluation engine
     * @return a list-of-lists of solution rules, {@link F#CEmptyList} if the system is solvable but
     *         has no consistent solution, or {@link F#NIL} to fall through to the other strategies
     */
    private IExpr solveViaKernelHomogenization(IASTMutable termsEqualZeroList, IAST inequationsList,
        boolean numericFlag, IAST variables, EvalEngine engine) {
      if (variables.argSize() < 2 || !inequationsList.isEmpty()) {
        // need at least two variables; kernel homogenization ignores inequality constraints
        return F.NIL;
      }
      // All variables must be plain symbols.
      for (int i = 1; i < variables.size(); i++) {
        if (!variables.get(i).isSymbol()) {
          return F.NIL;
        }
      }
      // Cheap structural pre-check (before any homogenization): every trigonometric / hyperbolic
      // sub-expression that involves a solve variable must be a function of a *bare* solve variable
      // (e.g. Sin(x), not Sin(2*x+1) or Sin(c0/z+..)). This restricts us to invertible kernels and
      // prevents heavyweight / non-terminating trig homogenization on unrelated systems (e.g. the
      // internal systems built by RSolve / AsymptoticRSolveValue).
      for (int i = 1; i < termsEqualZeroList.size(); i++) {
        if (hasNonKernelTrig(termsEqualZeroList.get(i), variables)) {
          return F.NIL;
        }
      }
      if (isDecoupled(termsEqualZeroList, variables)) {
        return solveDecoupled(termsEqualZeroList, numericFlag, variables, engine);
      }
      try {
        // 1. Forward-substitute every equation with ONE shared instance so that identical kernels
        // map to the same dummy variable across all equations.
        // All equations are analysed before the first one is rewritten, so that a kernel like
        // x^(1/6) is the same in an equation with Sqrt(x) and in another one with x^(1/3).
        PolynomialHomogenization homogenization = new PolynomialHomogenization(engine, true);
        IAST polyTerms = homogenization.replaceForwardList(termsEqualZeroList);
        if (polyTerms.exists(poly -> !poly.isFree(v -> variables.contains(v), true))) {
          // a solve variable survived un-substituted -> not a clean kernel system
          return F.NIL;
        }

        // 2. Validate: a bijection between dummies and solve variables, where each kernel base is a
        // fractional power of a bare variable (radical) or an invertible unary trig/hyperbolic
        // function of a bare variable, and at least one kernel is non-trivial (so plain polynomial
        // systems are not intercepted here).
        Set<ISymbol> dummies = homogenization.substitutedVariablesSet();
        if (dummies.size() != variables.argSize()) {
          return F.NIL;
        }
        Map<ISymbol, IExpr> dummyToBase = homogenization.substitutedVariables();
        IASTAppendable dummyVarList = F.ListAlloc(dummies.size());
        Set<IExpr> underlyingVariables = new HashSet<IExpr>();
        boolean hasNonTrivialKernel = false;
        for (ISymbol dummy : dummies) {
          IExpr base = dummyToBase.get(dummy);
          IExpr underlying;
          if (base != null && base.isSymbol() && variables.contains(base)) {
            // radical / plain kernel: base is the variable itself, kernel = base^(1/LCM)
            underlying = base;
            if (!homogenization.getLCM(dummy).isOne()) {
              hasNonTrivialKernel = true; // genuine fractional power
            }
          } else if (base != null && base.isAST1() && isInvertibleKernelHead(base.head())
              && base.first().isSymbol() && variables.contains(base.first())) {
            // trigonometric / hyperbolic kernel g(variable)
            underlying = base.first();
            hasNonTrivialKernel = true;
          } else {
            return F.NIL;
          }
          if (!underlyingVariables.add(underlying)) {
            return F.NIL; // two kernels of the same variable (coupled) -> out of scope
          }
          dummyVarList.append(dummy);
        }
        if (!hasNonTrivialKernel || underlyingVariables.size() != variables.argSize()) {
          return F.NIL;
        }

        // 3. Solve the polynomial system for the kernel dummies. This cannot re-enter this method
        // because the dummy system contains neither radicals nor trig/hyperbolic kernels.
        IAST kernelEquations = polyTerms.mapThread(F.Equal(F.Slot1, F.C0), 1);
        IExpr kernelSolution = engine.evalQuiet(F.SolveDistinct(kernelEquations, dummyVarList));
        if (!kernelSolution.isListOfLists()) {
          return F.NIL;
        }

        // 4. For each kernel solution build the decoupled system {kernel(variable) == value} and
        // let the ordinary solver invert it (inverse-function branches / periodic families and the
        // cross-product across variables). The decoupled equations are single-variable, and such a
        // system is solved equation by equation.
        IASTAppendable results = F.ListAlloc();
        Set<IExpr> seenSolutions = new HashSet<IExpr>();
        boolean anyDecoupledPresent = false;
        for (int i = 1; i < kernelSolution.size(); i++) {
          IAST kernelRules = (IAST) kernelSolution.get(i);
          IASTAppendable decoupled = F.ListAlloc(kernelRules.size());
          boolean valid = true;
          for (int j = 1; j < kernelRules.size(); j++) {
            IExpr rule = kernelRules.get(j);
            if (!rule.isRuleAST() || !rule.first().isSymbol()) {
              valid = false;
              break;
            }
            IExpr kernelExpr = homogenization.replaceBackward(rule.first());
            if (kernelExpr.isNIL()) {
              valid = false;
              break;
            }
            decoupled.append(F.Equal(kernelExpr, rule.second()));
          }
          if (!valid || decoupled.argSize() != variables.argSize()) {
            continue;
          }
          IExpr decoupledSolution = engine.evalQuiet(F.SolveDistinct(decoupled, variables));
          if (decoupledSolution.isList()) {
            anyDecoupledPresent = true;
            if (decoupledSolution.isListOfLists()) {
              IAST decoupledList = (IAST) decoupledSolution;
              for (int k = 1; k < decoupledList.size(); k++) {
                IExpr candidate = decoupledList.get(k);
                // a degenerate branch (e.g. Sin(y)==1 -> two identical Pi/2 families) can produce
                // duplicate solutions in the cross-product; keep only distinct ones
                if (seenSolutions.add(candidate)) {
                  results.append(candidate);
                }
              }
            }
          }
        }

        if (results.argSize() > 0) {
          // Discard branches inconsistent with the original (principal-root) equations.
          IASTMutable crossChecked = crossChecking(termsEqualZeroList, results, engine);
          return solveNumeric(crossChecked, numericFlag, engine);
        }
        if (anyDecoupledPresent) {
          // homogenized and solved, but no consistent (principal-branch) solution exists
          return F.CEmptyList;
        }
        return F.NIL;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
    }

    /** Whether every equation contains exactly one variable, each of them another one. */
    private static boolean isDecoupled(IAST termsEqualZeroList, IAST variables) {
      if (termsEqualZeroList.argSize() != variables.argSize()) {
        return false;
      }
      final Set<IExpr> found = new HashSet<IExpr>();
      for (IExpr term : termsEqualZeroList) {
        final IAST inTerm = variables.select(variable -> !term.isFree(variable, true));
        if (inTerm.argSize() != 1 || !found.add(inTerm.arg1())) {
          return false;
        }
      }
      return true;
    }

    /**
     * Solve a system with one equation for each variable: every combination of the solutions of the
     * equations.
     *
     * @return {@link F#NIL} if one of the equations isn't solved
     */
    private @AllowNIL IExpr solveDecoupled(IAST termsEqualZeroList, boolean numericFlag,
        IAST variables, EvalEngine engine) {
      IAST combinations = F.list(F.CEmptyList);
      for (IExpr variable : variables) {
        final IExpr term = termsEqualZeroList
            .get(termsEqualZeroList.indexOf(x -> !x.isFree(variable, true)));
        final IExpr values =
            engine.evalQuiet(F.SolveDistinct(F.list(F.Equal(term, F.C0)), F.list(variable)));
        if (!values.isListOfLists() && !values.isEmptyList()) {
          return F.NIL;
        }
        final IASTAppendable next =
            F.ListAlloc(combinations.argSize() * Math.max(1, values.argSize()));
        for (IExpr combination : combinations) {
          for (IExpr value : (IAST) values) {
            if (value.argSize() != 1) {
              return F.NIL;
            }
            next.append(((IAST) combination).appendClone(value.first()));
          }
        }
        combinations = next;
      }
      return solveNumeric(combinations, numericFlag, engine);
    }

    /**
     * Solve a system in which one equation has a single variable, and this variable in an
     * exponential, trigonometric or hyperbolic function: the family of its values is inserted in
     * the other equations. In <code>{E^x==3, E^y==x}</code> the elimination of <code>x</code> would
     * have to invert <code>E^x</code> while <code>x</code> is also a variable of a polynomial.
     *
     * @return {@link F#NIL} if there is no such equation, or if a part of the system isn't solved
     */
    private static @AllowNIL IExpr solveFamilyFirst(IAST termsEqualZeroList, IAST variables,
        EvalEngine engine) {
      if (variables.argSize() < 2 || termsEqualZeroList.argSize() != variables.argSize()
          || isDecoupled(termsEqualZeroList, variables)) {
        return F.NIL;
      }
      for (int i = 1; i < termsEqualZeroList.size(); i++) {
        final IExpr term = termsEqualZeroList.get(i);
        final IAST inTerm = variables.select(v -> !term.isFree(v, true));
        final IExpr exponent = inTerm.argSize() < 2 ? F.NIL : onlyExponent(term, variables);
        if (exponent.isPresent()) {
          final IExpr result = solveExponentFirst(term, exponent, termsEqualZeroList.removeAtCopy(i),
              variables, engine);
          if (result.isPresent()) {
            return result;
          }
          continue;
        }
        if (inTerm.argSize() != 1 || !hasPeriodicFunction(term, inTerm.arg1())) {
          continue;
        }
        final IExpr variable = inTerm.arg1();
        final IExpr values =
            engine.evalQuiet(F.SolveDistinct(F.list(F.Equal(term, F.C0)), F.list(variable)));
        if (values.isEmptyList()) {
          return values;
        }
        if (!values.isListOfLists()) {
          return F.NIL;
        }
        final IAST others = termsEqualZeroList.removeAtCopy(i);
        final IAST otherVariables = variables.select(v -> !v.equals(variable));
        if (!others.forAll(other -> !other.isFree(v -> otherVariables.indexOf(v) > 0, true))) {
          // a second equation for the same variable
          return F.NIL;
        }
        final IASTAppendable result = F.ListAlloc();
        for (IExpr value : (IAST) values) {
          if (value.argSize() != 1 || !value.first().isRuleAST()
              || !insertFamily((IAST) value.first(), others, otherVariables, variables, result,
                  engine)) {
            return F.NIL;
          }
        }
        return result;
      }
      return F.NIL;
    }

    /**
     * The exponent <code>x+y</code> of a term like <code>E^(x+y)-2</code>, which has the variables
     * only there.
     */
    private static @AllowNIL IExpr onlyExponent(IExpr term, IAST variables) {
      final Predicate<IExpr> hasVariables = x -> !x.isFree(v -> variables.indexOf(v) > 0, true);
      final Set<IExpr> exponents = new HashSet<IExpr>();
      term.has(x -> {
        if (x.isPower() && hasVariables.test(x.exponent())) {
          exponents.add(x.exponent());
        }
        return false;
      }, false);
      if (exponents.size() != 1) {
        return F.NIL;
      }
      final IExpr exponent = exponents.iterator().next();
      // a variable in the base, as in x^y, stays
      final IExpr rest = F.subst(term,
          x -> x.isPower() && x.exponent().equals(exponent) && !hasVariables.test(x.base()) ? F.C1
              : F.NIL);
      return hasVariables.test(rest) ? F.NIL : exponent;
    }

    /**
     * Solve a system with an equation for the exponent of a power: <code>E^(x+y)==2</code> is
     * <code>x+y==Log(2)+2*I*Pi*C(1)</code>.
     *
     * @return {@link F#NIL} if a part of the system isn't solved
     */
    private static @AllowNIL IExpr solveExponentFirst(IExpr term, IExpr exponent, IAST others,
        IAST variables, EvalEngine engine) {
      final ISymbol unknown = F.Dummy(EvalEngine.uniqueOrderedName("u$"));
      final IExpr values = engine.evalQuiet(F.SolveDistinct(
          F.list(F.Equal(F.subst(term,
              x -> x.isPower() && x.exponent().equals(exponent) ? F.Power(x.base(), unknown)
                  : F.NIL),
              F.C0)),
          F.list(unknown)));
      if (values.isEmptyList()) {
        return values;
      }
      if (!values.isListOfLists()) {
        return F.NIL;
      }
      final IASTAppendable result = F.ListAlloc();
      for (IExpr value : (IAST) values) {
        if (value.argSize() != 1 || !value.first().isRuleAST()
            || !insertFamily((IAST) value.first(),
                others.appendClone(F.Subtract(exponent, unknown)), variables, variables, result,
                engine)) {
          return F.NIL;
        }
      }
      return result;
    }

    /**
     * Appends the solutions of the <code>equations</code> for one family of values of a variable,
     * and those which exist only for single members of the family: <code>x*y==0</code> has the
     * solution <code>y->0</code> for <code>x->2*I*Pi*C(1)</code>, and every <code>y</code> for
     * <code>x->0</code>.
     *
     * @param rule <code>variable -> value</code> or
     *        <code>variable -> ConditionalExpression(value, condition)</code>
     * @return <code>false</code> if the equations aren't solved
     */
    private static boolean insertFamily(IAST rule, IAST equations, IAST otherVariables,
        IAST variables, IASTAppendable result, EvalEngine engine) {
      final IExpr variable = rule.first();
      final boolean conditional = rule.second().isConditionalExpression();
      final IExpr value = conditional ? rule.second().first() : rule.second();
      final IExpr condition = conditional ? rule.second().second() : S.True;
      // E^(2*I*Pi*C(1)) is 1
      final IAST inserted = equations.map(
          term -> engine.evaluate(F.Refine(F.subst(term, F.Rule(variable, value)), condition)), 1);
      final IExpr rest = solveTerms(inserted, otherVariables, engine);
      final boolean solved = rest.isListOfLists();
      final Set<IExpr> constants = new HashSet<IExpr>();
      condition.has(x -> {
        if (x.isAST(S.C, 2)) {
          constants.add(x);
        }
        return false;
      }, false);
      for (IExpr solution : solved ? (IAST) rest : F.CEmptyList) {
        final IASTAppendable rules = F.ListAlloc(variables.argSize());
        if (variables.contains(variable)) {
          rules.append(rule);
        }
        for (IExpr other : (IAST) solution) {
          rules.append(other.second().has(constants::contains, false)
              ? F.Rule(other.first(),
                  engine.evaluate(F.ConditionalExpression(other.second(), condition)))
              : other);
        }
        result.append(sortByVariables(rules, variables));
      }
      final Set<IExpr> used = new HashSet<IExpr>();
      for (IExpr constant : constants) {
        if (!inserted.isFree(constant, true)) {
          used.add(constant);
        }
      }
      if (used.size() != 1) {
        return solved || (used.isEmpty() && rest.isEmptyList());
      }
      final IExpr constant = used.iterator().next();
      final Set<IExpr> members =
          singleMembers(inserted, constant, otherVariables, !solved, engine);
      if (members == null) {
        return false;
      }
      for (IExpr member : members) {
        final IExpr memberValue = engine.evaluate(F.subst(value, F.Rule(constant, member)));
        final IExpr solutions = solveTerms(
            equations.map(
                term -> engine.evaluate(F.subst(term, F.Rule(variable, memberValue))), 1),
            otherVariables, engine);
        if (!solutions.isListOfLists() && !solutions.isEmptyList()) {
          return false;
        }
        for (IExpr solution : (IAST) solutions) {
          final IASTAppendable rules = F.ListAlloc(variables.argSize());
          if (variables.contains(variable)) {
            rules.append(F.Rule(variable, memberValue));
          }
          rules.appendArgs((IAST) solution);
          final IExpr sorted = sortByVariables(rules, variables);
          if (result.indexOf(sorted) <= 0) {
            result.append(sorted);
          }
        }
      }
      return true;
    }

    /** Solves the equations <code>term==0</code> without messages. */
    private static IExpr solveTerms(IAST terms, IAST variables, EvalEngine engine) {
      return engine
          .evalQuiet(F.SolveDistinct(terms.map(term -> F.Equal(term, F.C0), 1), variables));
    }

    /** The limit in milliseconds for the factors of an equation with an inserted family. */
    private static final long FAMILY_FACTOR_LIMIT = 1000L;

    /**
     * The integers for the constant <code>C(k)</code> of a family for which the equations have more
     * solutions than for a general <code>C(k)</code>.
     *
     * @param terms the terms which are zero, with the family inserted
     * @param unsolvable whether no solution is found for a general <code>C(k)</code>; then these
     *        are all the integers with a solution
     * @return <code>null</code> if no solution is found for a general <code>C(k)</code>, and it
     *         isn't known whether there is one for an integer
     */
    private static Set<IExpr> singleMembers(IAST terms, IExpr constant, IAST variables,
        boolean unsolvable, EvalEngine engine) {
      final ISymbol k = F.Dummy(EvalEngine.uniqueOrderedName("k$"));
      final IAST equations = (IAST) F.subst(terms, F.Rule(constant, k));
      final Set<IExpr> result = new LinkedHashSet<IExpr>();
      for (IExpr equation : equations) {
        // a factor without another variable: every value of the others solves the equation
        final IExpr product =
            TimeLimits.evaluateOrNil(F.Factor(equation), FAMILY_FACTOR_LIMIT).orElse(equation);
        for (IExpr factor : product.isTimes() ? (IAST) product : F.list(product)) {
          if (!factor.isFree(k, true)
              && factor.isFree(v -> variables.indexOf(v) > 0, true)
              && !addIntegers(solveTerms(F.list(factor), F.list(k), engine), k, result, engine)
              && unsolvable) {
            return null;
          }
        }
      }
      return !unsolvable
          || addIntegers(solveTerms(equations, variables.appendClone(k), engine), k, result, engine)
              ? result
              : null;
    }

    /**
     * Adds the integers which the <code>solutions</code> have for <code>k</code>.
     *
     * @return <code>false</code> if it isn't known for a value whether it is an integer
     */
    private static boolean addIntegers(IExpr solutions, IExpr k, Set<IExpr> integers,
        EvalEngine engine) {
      if (!solutions.isListOfLists() && !solutions.isEmptyList()) {
        return false;
      }
      for (IExpr solution : (IAST) solutions) {
        final int index = ((IAST) solution).indexOf(rule -> rule.first().equals(k));
        if (index <= 0) {
          return false;
        }
        final IExpr value = engine.evalQuiet(F.Simplify(solution.getAt(index).second()));
        if (value.isInteger()) {
          integers.add(value);
          continue;
        }
        final IExpr number = value.isNumericFunction(true) ? engine.evalN(value) : F.NIL;
        if (!number.isNumber()) {
          return false;
        }
        final double re = ((INumber) number).reDoubleValue();
        final double im = ((INumber) number).imDoubleValue();
        if (!(Math.abs(im) + Math.abs(re - Math.rint(re)) > Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
          return false;
        }
      }
      return true;
    }

    /** Whether <code>variable</code> is in an exponent, or in the argument of such a function. */
    private static boolean hasPeriodicFunction(IExpr term, IExpr variable) {
      return term.has(x -> (x.isPower() && !x.exponent().isFree(variable, true))
          || (x.isAST1() && (x.isTrigFunction() || x.isHyperbolicFunction())
              && !x.first().isFree(variable, true)),
          false);
    }

    /**
     * Whether {@code term} contains a trigonometric / hyperbolic sub-expression that involves a
     * solve variable but is <em>not</em> a function of a bare solve variable (e.g. {@code Sin(2*x)}
     * or {@code Sin(c0/z+..)}). Used to restrict {@link #solveViaKernelHomogenization} to
     * invertible kernels and to keep it away from heavyweight trig homogenization on unrelated
     * systems.
     */
    private static boolean hasNonKernelTrig(IExpr term, IAST variables) {
      return !term.isFree(sub -> sub.isAST1() //
          && (sub.isTrigFunction() || sub.isHyperbolicFunction()) //
          && !sub.first().isFree(v -> variables.contains(v), true) //
          && !(sub.first().isSymbol() && variables.contains(sub.first())), true);
    }

    /**
     * Whether {@code head} is a (forward) trigonometric or hyperbolic function that
     * {@link #solveViaKernelHomogenization} knows how to invert. Inverse functions are
     * intentionally excluded.
     */
    private static boolean isInvertibleKernelHead(IExpr head) {
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Sin:
          case ID.Cos:
          case ID.Tan:
          case ID.Cot:
          case ID.Sec:
          case ID.Csc:
          case ID.Sinh:
          case ID.Cosh:
          case ID.Tanh:
          case ID.Coth:
          case ID.Sech:
          case ID.Csch:
            return true;
          default:
            return false;
        }
      }
      return false;
    }

    private IExpr solveTwoVariableSystem(IASTMutable termsEqualZeroList, boolean numericFlag,
        IExpr firstVariable, EvalEngine engine) {
      IExpr res =
          eliminateOneVariable(termsEqualZeroList, firstVariable, true, numericFlag, engine);
      if (res.isNIL()) {
        if (numericFlag) {
          IExpr termEqualZero = termsEqualZeroList.arg1();
          // find numerically with start value 0
          res = rootNearZero(termEqualZero, firstVariable, engine);
        }
      }
      if (!res.isList() || !res.isFreeOfInfinityOrIndeterminate()) {
        return F.NIL;
      }
      if (res.isListOfLists()) {
        // check every solution with all of its rules; the elimination squares equations and
        // inverts even functions, which gives roots of the wrong sign
        IASTMutable checkedSolutions =
            crossChecking(termsEqualZeroList, ((IAST) res).copy(), engine);
        if (checkedSolutions.isEmptyList()) {
          return F.CEmptyList;
        }
        return solveNumeric(checkedSolutions, numericFlag, engine);
      }
      IASTAppendable resultList = F.ListAlloc(1);
      resultList.append(res);

      IASTMutable crossChecking = crossChecking(termsEqualZeroList, resultList, engine);
      if (crossChecking.argSize() != 1) {
        return F.CEmptyList;
      }

      return solveNumeric(res, numericFlag, engine);
    }

    /**
     * Search a root of <code>expr</code> numerically with the start value <code>0</code>.
     *
     * @return the list of the rule <code>x->root</code>, or {@link F#NIL} if there is no root, or
     *         only a point where the values have become small, like the ones of
     *         <code>1/(1+Abs(x))</code> for a large <code>x</code>
     */
    private static @AllowNIL IExpr rootNearZero(IExpr expr, IExpr x, EvalEngine engine) {
      IExpr roots = FindRoot
          .rootsOnly(() -> engine.evalQuiet(F.FindRoot(expr, F.list(x, F.C0))));
      if (!roots.isList1() || !roots.first().isRuleAST()) {
        return F.NIL;
      }
      final IExpr root = roots.first().second();
      final double atRoot = distanceToZero(expr, x, root, engine);
      if (!(atRoot > 0.0)) {
        return roots;
      }
      // the values on both sides of a root are larger than the rounding error which is left there
      final double step = 1.0e-3 * Math.max(1.0, engine.evalN(F.Abs(root)).evalfNaN());
      final double above = distanceToZero(expr, x, F.Plus(root, F.num(step)), engine);
      final double below = distanceToZero(expr, x, F.Subtract(root, F.num(step)), engine);
      return above <= 10.0 * atRoot || below <= 10.0 * atRoot ? F.NIL : roots;
    }

    private static double distanceToZero(IExpr expr, IExpr x, IExpr value, EvalEngine engine) {
      final IExpr f = expr.isEqual() ? F.Subtract(expr.first(), expr.second()) : expr;
      return engine.evalQuiet(F.N(F.Abs(F.subst(f, x, value)))).evalfNaN();
    }

    /**
     * if <code>isNumeric == true</code> do a numeric calculation
     *
     * @param expr
     * @param isNumeric
     * @param engine
     * @return
     */
    private static IExpr solveNumeric(IExpr expr, boolean isNumeric, EvalEngine engine) {
      if (expr.isNIL()) {
        return F.NIL;
      }
      return isNumeric ? withNumericValues(expr, engine::evalN) : expr;
    }

    /**
     * Use the <code>Eliminate()</code> function to extract one variable.
     *
     * @param termsEqualZeroList a list of expressions which equals zero.
     * @param variable the variable which should be eliminated in the term
     * @param multipleValues if <code>true</code> multiple results are returned as list of values
     * @param numeric evaluate in numericMode
     * @param engine
     * @return
     */
    private static IAST eliminateOneVariable(IAST termsEqualZeroList, IExpr variable,
        boolean multipleValues, boolean numeric, EvalEngine engine) {
      if (!termsEqualZeroList.arg1().isFree(t -> t.isIndeterminate() || t.isDirectedInfinity(),
          true)) {
        return F.NIL;
      }
      // copy the termsEqualZeroList back to a list of F.Equal(...) expressions
      // because Eliminate() operates on equations.
      IAST equalsASTList = termsEqualZeroList.mapThread(F.Equal(F.Slot1, F.C0), 1);
      IAST[] tempAST =
          Eliminate.eliminateOneVariable(equalsASTList, variable, multipleValues, engine);
      if (tempAST != null) {
        IAST lastRuleUsedForVariableElimination = tempAST[1];
        if (lastRuleUsedForVariableElimination != null) {
          if (lastRuleUsedForVariableElimination.isRule()
              && lastRuleUsedForVariableElimination.second().isTrue()) {
            return F.CEmptyList;
          }
          if (numeric && lastRuleUsedForVariableElimination.arg2().isConditionalExpression()) {
            // evaluate numerically
            IAST conditionalExpression = (IAST) lastRuleUsedForVariableElimination.arg2();
            if (conditionalExpression.arg2().isAST(S.Element, 3)) {
              IAST element = (IAST) conditionalExpression.arg2();
              IExpr constantSymbol = element.arg1();
              IExpr domain = element.arg2();
              if (constantSymbol.isAST(S.C, 2) //
                  && (domain == S.Integers || domain == S.Reals || domain == S.Complexes)) {
                // try constant value = 0.0
                IAST temp = substituteConstantSymbolByValue(conditionalExpression.arg1(),
                    constantSymbol, F.CD0, lastRuleUsedForVariableElimination, engine);
                if (temp.isPresent()) {
                  lastRuleUsedForVariableElimination = temp;
                } else {
                  // try constant value = 1.0
                  lastRuleUsedForVariableElimination =
                      substituteConstantSymbolByValue(conditionalExpression.arg1(), constantSymbol,
                          F.CD1, lastRuleUsedForVariableElimination, engine)
                              .orElse(lastRuleUsedForVariableElimination);
                }
              }
            }

          }

          if (lastRuleUsedForVariableElimination.isList()) {
            IAST list = lastRuleUsedForVariableElimination;
            return F.mapList(list, x -> F.list(x));
          }
          return F.list(F.list(lastRuleUsedForVariableElimination));
        }
      }
      return F.NIL;
    }

    /**
     * Substitute all (sub-) expressions <code>constantSymbol</code> in <code>expr</code> with
     * <code>numericValue</code>. If the substitution result is no number, the method returns
     * {@link F#NIL} * @param expr
     * 
     * @param constantSymbol
     * @param numericValue
     * @param lastRuleUsedForVariableElimination
     * @param engine
     * @return {@link F#NIL} if the substitution result is no number
     */
    private static IAST substituteConstantSymbolByValue(IExpr expr, IExpr constantSymbol,
        IExpr numericValue, IAST lastRuleUsedForVariableElimination, EvalEngine engine) {
      IExpr numericResult = engine.evalN(F.xreplace(expr, constantSymbol, numericValue));
      if (numericResult.isNumber()) {
        // Inverse functions are being used. Values may be lost for multivalued inverses.
        if (!Errors.allowInverseFunctions(S.Solve, engine)) {
          return F.NIL;
        }
        return lastRuleUsedForVariableElimination.setAtCopy(2, numericResult);
      }
      return F.NIL;
    }

    /**
     * @param termsEqualZeroList the list of expressions, which should equal <code>0</code>
     * @param variables the variables for which the equations should be solved
     * @param maximumNumberOfResults the maximum number of results which should be returned
     * @param numericFlag
     * @param engine the evaluation engine
     * @return a &quot;list of rules list&quot; which solves the equations, or an empty list if no
     *         solution exists, or <code>F.NIL</code> if the equations are not solvable by this
     *         algorithm.
     */
    protected IASTMutable solveEquations(IASTMutable termsEqualZeroList, IAST inequationsList,
        IAST variables, int maximumNumberOfResults, boolean numericFlag, EvalEngine engine) {
      try {
        // a variable with an equation of its own, like y^2 == 2, is solved first
        final IAST order = variables.argSize() < 2 ? variables
            : PolynomialSystem.solvingOrder(termsEqualZeroList, variables, F.CEmptyList);
        IASTMutable list = PolynomialFunctions.solveGroebnerBasis(termsEqualZeroList, order);
        if (list.isPresent()) {
          termsEqualZeroList = list;
        } else {
          IASTMutable linear = linearParametricBasis(termsEqualZeroList, variables, engine);
          if (linear.isPresent()) {
            termsEqualZeroList = linear;
          }
        }
      } catch (JASConversionException e) {
        // LOGGER.debug("Solve.solveEquations() failed", e);
      }

      // rewrite some special expressions
      IASTMutable unsquaredTerms = F.NIL;
      for (int i = 1; i < termsEqualZeroList.size(); i++) {
        IExpr equationTerm = termsEqualZeroList.get(i);
        if (equationTerm.isPlus()) {
          // c + Sqrt(a) + Sqrt(b) == 0 as Sqrt(a) + Sqrt(b) == -c, for every c free of the
          // variables
          IASTAppendable roots = F.PlusAlloc(2 * equationTerm.argSize());
          IASTAppendable rest = F.PlusAlloc(equationTerm.argSize());
          for (IExpr term : (IAST) equationTerm) {
            if (term.isFree(x -> variables.contains(x), true)) {
              rest.append(term);
            } else if (term.isSqrtExpr().isPresent()) {
              roots.append(term);
            } else {
              roots.append(term);
              roots.append(term);
            }
          }
          if (roots.argSize() == 2) {
            IAST eq = F.Equal(roots, engine.evaluate(F.Negate(rest.oneIdentity0())));
            IExpr arg1 = eq.first();
            if (arg1.isPlus2()) {
              IPair p1 = arg1.first().isSqrtExpr();
              IPair p2 = arg1.second().isSqrtExpr();
              if (p1.isPresent() && p2.isPresent()) {
                // +/- Sqrt(...) +/- Sqrt() == constant
                IExpr squared = S.Expand.of(engine, F.Sqr(arg1.second()));
                IExpr expandFirstAndSqr =
                    S.Expand.of(engine, F.Sqr(F.Subtract(eq.second(), arg1.first())));
                IExpr subtractFirstAndSqr = S.Subtract.of(engine, squared, //
                    expandFirstAndSqr);
                if (unsquaredTerms.isNIL()) {
                  unsquaredTerms = termsEqualZeroList.copy();
                  if (variables.argSize() > 1) {
                    // the caller checks the solutions of a system with its own list, which keeps
                    // the equations as they were given. For one variable the caller goes on with
                    // the squared equation, and the extraneous roots are removed at the end
                    termsEqualZeroList = termsEqualZeroList.copy();
                  }
                }
                termsEqualZeroList.set(i, //
                    subtractFirstAndSqr);
              }
            }
          }
        }
      }

      int start = 1;
      ArrayList<ExprAnalyzer> analyzerList = new ArrayList<ExprAnalyzer>();

      IASTMutable result = solveEquationsMultiple(termsEqualZeroList, start, inequationsList,
          variables, maximumNumberOfResults, numericFlag, analyzerList, engine);
      if (unsquaredTerms.isPresent() && result.isListOfLists()) {
        // squaring Sqrt(a) + Sqrt(b) == c gains the solutions of Sqrt(a) - Sqrt(b) == c and of
        // -Sqrt(a) + Sqrt(b) == c: only those of the equation as it was given are kept
        return crossChecking(unsquaredTerms, result.copy(), engine);
      }
      return result;
    }

    private IASTMutable solveEquationsMultiple(IASTMutable termsEqualZeroList, int start,
        IAST inequationsList, IAST variables, int maximumNumberOfResults, boolean numericFlag,
        ArrayList<ExprAnalyzer> analyzerList, EvalEngine engine) {
      ExprAnalyzer exprAnalyzer;
      IsWrongSolveExpression IS_WRONG_SOLVE_EXPRESSION = new IsWrongSolveExpression();
      // collect linear and univariate polynomial equations:
      for (int i = start; i < termsEqualZeroList.size(); i++) {
        IExpr expr = termsEqualZeroList.get(i);
        if (expr.has(IS_WRONG_SOLVE_EXPRESSION, true)) {
          // LOGGER.log(engine.getLogLevel(), "Solve: the system contains the wrong object: {}",
          // IS_WRONG_SOLVE_EXPRESSION.getWrongExpr());
          throw new NoEvalException();
        }
        exprAnalyzer = new ExprAnalyzer(expr, variables, isGenerateConditions(), engine);
        IExpr rewrittenNumerator = exprAnalyzer.rewriteNumerator();
        if (rewrittenNumerator.isPresent()) {
          if (rewrittenNumerator.isList()) {
            IAST list = (IAST) rewrittenNumerator;
            IASTAppendable result = F.ListAlloc(list.argSize());
            for (int j = 1; j < list.size(); j++) {
              IASTMutable copy = termsEqualZeroList.copy();
              ArrayList<ExprAnalyzer> analyzersCopy =
                  (ArrayList<ExprAnalyzer>) analyzerList.clone();
              copy.set(i, list.get(j));
              IASTMutable solveEquationsMultiple = solveEquationsMultiple(copy, i, inequationsList,
                  variables, maximumNumberOfResults, numericFlag, analyzersCopy, engine);
              if (solveEquationsMultiple.isPresent()) {
                result.appendArgs(solveEquationsMultiple);
              }
            }
            if (result.size() > 1) {
              return result;
            }
            return F.NIL;
          }
        }
        exprAnalyzer.exprAnalyze(rewrittenNumerator);
        analyzerList.add(exprAnalyzer);
      }
      // at most one row for each equation
      IASTAppendable matrix = F.ListAlloc(analyzerList.size());
      IASTAppendable vector = F.ListAlloc(analyzerList.size());
      try {
        IASTAppendable resultList = F.ListAlloc();
        resultList = analyzeSublistRecursive(analyzerList, variables, resultList,
            maximumNumberOfResults, matrix, vector, numericFlag, engine);
        if (vector.size() > 1) {
          return solveRowReducedMatrix(matrix, vector, variables, inequationsList,
              this.intervalInequations, F.NIL, resultList, engine);
        }
        return solveInequations(resultList, inequationsList, variables, this.intervalInequations,
            engine);
        // return sortASTArguments(resultList);
      } catch (NoSolution e) {
        if (e.getType() == NoSolution.WRONG_SOLUTION) {
          return F.ListAlloc();
        }
        return F.NIL;
      }
    }

    /**
     * Solve a linear equation <code>matrix.x == vector</code>. * @param matrix
     * 
     * @param vector
     * @param variables
     * @param inequationsList a list of inequations; maybe {@link F#NIL}
     * @param additionalRule an additional rule which will be appended to the result; maybe
     *        {@link F#NIL}
     * @param resultList
     * @param engine
     * @return {@link F#NIL} if no solution was found
     */
    private IASTAppendable solveRowReducedMatrix(IASTAppendable matrix, IASTAppendable vector,
        IAST variables, IAST inequationsList, IAST intervalInequations, IAST additionalRule,
        IASTAppendable resultList, EvalEngine engine) {
      final IASTAppendable solutions =
          linearSolutions(matrix, vector, variables, additionalRule, engine);
      if (solutions.isNIL()) {
        return F.NIL;
      }
      IASTAppendable subSolutionList = solutions;
      if (!solutions.isEmpty()) {
        resultList.appendArgs(solutions);
        subSolutionList = resultList;
      }
      if (inequationsList.isPresent() || !intervalDataMap.isEmpty()) {
        return solveInequations(subSolutionList, inequationsList, variables, intervalInequations,
            engine);
      }
      return subSolutionList;
    }

    /**
     * The solutions of the linear equation <code>matrix.x == vector</code>, an empty list if there
     * are none. The inequalities aren't applied to them.
     *
     * @param additionalRule a rule which will be appended to each solution; maybe {@link F#NIL}
     * @return {@link F#NIL} if <code>matrix</code> isn't a matrix
     */
    private IASTAppendable linearSolutions(IASTAppendable matrix, IASTAppendable vector,
        IAST variables, IAST additionalRule, EvalEngine engine) {
      FieldMatrix<IExpr> augmentedMatrix = Convert.list2Matrix(matrix, vector);
      if (augmentedMatrix != null) {
        IASTAppendable solutions = LinearAlgebra.rowReduced2RulesList(augmentedMatrix, variables,
            additionalRule, F.ListAlloc(1), engine);
        if (preferLastVariables && solutions.argSize() == 1 && solutions.arg1().isList()
            && leavesVariablesFree(solutions, variables)) {
          // underdetermined: the columns are reduced from the last variable on, so that the
          // pivots - the variables solved for - are the last ones and the earlier ones stay free
          // parameters
          IASTAppendable reversedMatrix = F.ListAlloc(matrix.argSize());
          for (IExpr row : matrix) {
            reversedMatrix.append(row.isList() ? reversed((IAST) row) : row);
          }
          FieldMatrix<IExpr> reversedAugmented = Convert.list2Matrix(reversedMatrix, vector);
          if (reversedAugmented != null) {
            IASTAppendable fromLast = LinearAlgebra.rowReduced2RulesList(reversedAugmented,
                reversed(variables), additionalRule, F.ListAlloc(1), engine);
            if (fromLast.argSize() == 1 && fromLast.arg1().isList()) {
              solutions = F.ListAlloc(1);
              solutions.append(sortByVariables((IAST) fromLast.arg1(), variables));
            }
          }
        }
        for (int i = 1; i < solutions.size(); i++) {
          if (solutions.get(i).isList()) {
            solutions.set(i, ((IAST) solutions.get(i)).map(
                rule -> rule.isRuleAST()
                    ? F.Rule(rule.first(), negativeDenominator(expandedNumerator(rule.second())))
                    : rule));
          }
        }
        return solutions;
      }
      return F.NIL;
    }

    /**
     * Keep the solutions of a single variable which lie in its interval of the inequalities, and
     * write a periodic family <code>ConditionalExpression(a+b*C(1), C(1)∈Integers)</code> as its
     * members in the interval. A numeric value is chopped first, so that the imaginary rounding
     * error of a root doesn't hide a real solution.
     *
     * @param solutions the list of solutions <code>{{x->value1}, ...}</code>
     * @param variable the variable whose interval is in {@link #intervalDataMap}
     * @param families <code>true</code> if the conditions of the families don't have the interval
     *        yet
     * @return the solutions in the interval
     */
    private IAST inInterval(IAST solutions, IExpr variable, boolean families, EvalEngine engine) {
      IAST intervalData = intervalDataMap.get(variable);
      if (intervalData == null) {
        return solutions;
      }
      final List<IExpr> excluded =
          families && intervalData.argSize() > 1 ? excludedPoints(intervalData) : null;
      final boolean withoutBounds = excluded != null && isWithoutBounds(intervalData);
      if (excluded != null) {
        // one interval without some points
        final IAST lowest = (IAST) intervalData.arg1();
        final IAST highest = (IAST) intervalData.last();
        intervalData = intervalData.setAtCopy(1, F.List(lowest.arg1(), lowest.arg2(),
            highest.arg3(), highest.arg4())).copyUntil(2);
      }
      IASTAppendable result = F.ListAlloc(solutions.argSize());
      for (IExpr solution : solutions) {
        if (!solution.isList1() || !solution.first().isRuleAST()
            || !solution.first().first().equals(variable)) {
          result.append(solution);
          continue;
        }
        IExpr value = solution.first().second();
        if (excluded != null && value.isConditionalExpression()) {
          value = withoutPoints(value, excluded, engine);
          solution = F.list(F.Rule(variable, value));
          if (withoutBounds) {
            result.append(solution);
            continue;
          }
        }
        IExpr real = realFamilyMember(value, engine);
        if (real.isFalse()) {
          continue;
        }
        if (real != value) {
          value = real;
          solution = F.list(F.Rule(variable, real));
        }
        if (value.isConditionalExpression()) {
          IExpr family = value.isFree(IExpr::isInexactNumber, true) ? value
              : engine.evaluate(F.Chop(value));
          if (families && intervalData.argSize() > 1
              && intervalData.forAll(x -> x.isList4() && isRealBound(((IAST) x).arg1())
                  && isRealBound(((IAST) x).arg4()))) {
            for (IExpr part : intervalData) {
              appendMembers(family, (IAST) part, variable, result, engine);
            }
            continue;
          }
          IASTAppendable members = F.ListAlloc();
          boolean decided = true;
          for (int j = 1; j < intervalData.size(); j++) {
            if (!intervalData.get(j).isList4()) {
              decided = false;
              break;
            }
            IAST interval = (IAST) intervalData.get(j);
            if (!(interval.arg1().isNumericFunction() || interval.arg1().isNegativeInfinity())
                || !(interval.arg4().isNumericFunction() || interval.arg4().isInfinity())) {
              decided = false;
              break;
            }
            IExpr min = interval.arg1();
            IExpr max = interval.arg4();
            IBuiltInSymbol minSymbol = (IBuiltInSymbol) interval.arg2();
            IBuiltInSymbol maxSymbol = (IBuiltInSymbol) interval.arg3();
            if (min.isNegativeInfinity() || max.isInfinity()) {
              // a family without an end has no list of members: the interval is its condition
              decided = false;
              if (intervalData.argSize() == 1) {
                family = boundedFamily(family, min, minSymbol, maxSymbol, max, engine);
              }
              break;
            }
            if (!SolveUtils.collectConstants(family, min, max, minSymbol, maxSymbol, members,
                engine)) {
              decided = false;
              if (intervalData.argSize() == 1) {
                family = boundedFamily(family, min, minSymbol, maxSymbol, max, engine);
              }
              break;
            }
          }
          if (!decided || members.exists(m -> m.isList())
              || !members.forAll(m -> m.isFree(x -> x.isAST(S.C, 2), true))) {
            result.append(family == value ? solution : F.list(F.Rule(variable, family)));
            continue;
          }
          for (IExpr member : members) {
            result.append(F.list(F.Rule(variable, member)));
          }
          continue;
        }
        if (value.isNumericFunction()) {
          IExpr chopped = value.isFree(IExpr::isInexactNumber, true) ? value
              : engine.evaluate(F.Chop(value));
          IExpr member = engine.evaluate(F.IntervalMemberQ(intervalData, chopped));
          if (member.isFalse()) {
            continue;
          }
          if (!member.isTrue() && chopped.isNumber() && !chopped.isReal()) {
            // a non-real number isn't in an interval of real numbers
            continue;
          }
          result.append(chopped == value ? solution : F.list(F.Rule(variable, chopped)));
          continue;
        }
        result.append(solution);
      }
      return result;
    }

    private static boolean isRealBound(IExpr x) {
      return x.isNumericFunction() || x.isInfinity() || x.isNegativeInfinity();
    }

    /**
     * Append the solutions for the members of the family in one of several intervals, or for the
     * family with the interval as its condition.
     */
    private static void appendMembers(IExpr family, IAST interval, IExpr variable,
        IASTAppendable result, EvalEngine engine) {
      final IExpr min = interval.arg1();
      final IExpr max = interval.arg4();
      final IBuiltInSymbol minSymbol = (IBuiltInSymbol) interval.arg2();
      final IBuiltInSymbol maxSymbol = (IBuiltInSymbol) interval.arg3();
      final IASTAppendable members = F.ListAlloc();
      if (min.isNegativeInfinity() || max.isInfinity() || !SolveUtils.collectConstants(family, min,
          max, minSymbol, maxSymbol, members, engine)) {
        result.append(F.list(F.Rule(variable,
            boundedFamily(family, min, minSymbol, maxSymbol, max, engine))));
        return;
      }
      for (IExpr member : members) {
        result.append(F.list(F.Rule(variable, member)));
      }
    }

    /**
     * The points <code>c1, c2, ...</code> which are missing in an interval, as it is written for
     * <code>x!=c1&amp;&amp;x!=c2</code>.
     *
     * @return <code>null</code> if the parts of the interval have a gap
     */
    private static List<IExpr> excludedPoints(IAST intervalData) {
      final List<IExpr> points = new ArrayList<IExpr>();
      for (int i = 1; i < intervalData.size(); i++) {
        if (!intervalData.get(i).isList4()) {
          return null;
        }
        if (i > 1) {
          final IAST left = (IAST) intervalData.get(i - 1);
          final IAST right = (IAST) intervalData.get(i);
          if (!left.arg4().equals(right.arg1()) || left.arg3() != S.Less
              || right.arg2() != S.Less) {
            return null;
          }
          points.add(right.arg1());
        }
      }
      return points;
    }

    /** All real numbers without some points: <code>x!=c</code> doesn't say that x is real. */
    private static boolean isWithoutBounds(IAST intervalData) {
      return intervalData.argSize() > 1 && excludedPoints(intervalData) != null
          && intervalData.arg1().first().isNegativeInfinity()
          && ((IAST) intervalData.last()).arg4().isInfinity();
    }

    /** The family with the condition that its value isn't one of the points. */
    private static IExpr withoutPoints(IExpr family, List<IExpr> points, EvalEngine engine) {
      final IExpr value = family.first();
      final IASTAppendable condition = F.ast(S.And);
      if (family.second().isAnd()) {
        condition.appendArgs((IAST) family.second());
      } else {
        condition.append(family.second());
      }
      final IExpr[] ab = familyCoefficients(
          F.ConditionalExpression(value, condition.arg1()), engine);
      for (IExpr point : points) {
        if (ab != null && !ab[1].isZero()) {
          // a+b*C(1) == point
          final IExpr k = engine.evaluate(F.Simplify(F.Divide(F.Subtract(point, ab[0]), ab[1])));
          if (k.isInteger()) {
            condition.append(F.Unequal(condition.arg1().first(), k));
          } else if (!k.isRational()) {
            condition.append(F.Unequal(value, point));
          }
          continue;
        }
        final IASTAppendable members = F.ListAlloc();
        if (!SolveUtils.collectConstants(family, point, point, S.LessEqual, S.LessEqual, members,
            engine) || members.argSize() > 0) {
          condition.append(F.Unequal(value, point));
        }
      }
      return engine.evaluate(F.ConditionalExpression(value, condition));
    }

    /**
     * The solution with the real member of each family of a variable which has an interval or
     * occurs in an ordering <code>x &gt; 0</code>, <code>a &lt;= x</code> or an
     * <code>Inequality</code>, as an ordering says that the variable is real.
     *
     * @param list a list of rules <code>{x->value1, ...}</code>
     * @param inequationsList the inequalities of the system
     * @param intervalInequations more inequalities, may be <code>null</code>
     * @return the changed list, or {@link F#NIL} if a family has no real member
     */
    private IAST realMembersOfOrderedVariables(IAST list, IAST inequationsList,
        IAST intervalInequations, EvalEngine engine) {
      IASTMutable result = F.NIL;
      for (int i = 1; i < list.size(); i++) {
        IExpr rule = list.get(i);
        if (!rule.isRuleAST() || !rule.second().isConditionalExpression()) {
          continue;
        }
        IExpr variable = rule.first();
        if (!intervalDataMap.containsKey(variable)
            && !isInOrdering(variable, inequationsList)
            && !isInOrdering(variable, intervalInequations)) {
          continue;
        }
        IExpr member = realFamilyMember(rule.second(), engine);
        if (member.isFalse()) {
          return F.NIL;
        }
        if (member != rule.second()) {
          if (result.isNIL()) {
            result = list.copy();
          }
          result.set(i, F.Rule(variable, member));
        }
      }
      return result.isPresent() ? result : list;
    }

    /**
     * Whether <code>variable</code> occurs algebraically in one of the orderings of
     * <code>inequalities</code>: <code>x^2 &lt; 1</code> says that x is real,
     * <code>Abs(x) &lt; 1</code> doesn't.
     */
    private static boolean isInOrdering(IExpr variable, IAST inequalities) {
      return inequalities != null && inequalities.isPresent()
          && inequalities.exists(x -> isOrdering(x) && !x.isFree(variable, true) && ((IAST) x)
              .forAll(side -> side.isBuiltInSymbol() || isAlgebraicOccurrence(side, variable)));
    }

    /**
     * A quotient by a sum, combined over the common denominator with the common factors cancelled
     * and the numerator expanded: <code>(-1+a+(-1+a)*(2+2*a))/(-1-a+a^2)</code> is
     * <code>(-3+a+2*a^2)/(-1-a+a^2)</code>, <code>(6+2*b)/(3+b)</code> is <code>2</code>.
     */
    private static IExpr expandedNumerator(IExpr value) {
      if (!value.isTimes() || !((IAST) value).exists(x -> x.isPower() && x.exponent().isMinusOne()
          && x.base().isPlus())) {
        return value;
      }
      return EvalEngine.get().evaluate(F.Together(value));
    }

    /**
     * A quotient whose denominator is a sum of negative terms only with numerator and denominator
     * negated: <code>(-b-a*e)/(-1-a*c)</code> is <code>(b+a*e)/(1+a*c)</code>.
     */
    private static IExpr negativeDenominator(IExpr value) {
      if (!value.isTimes()) {
        return value;
      }
      int index = ((IAST) value).indexOf(x -> x.isPower() && x.exponent().isMinusOne()
          && x.base().isPlus() && ((IAST) x.base()).forAll(y -> y.isNegativeSigned()));
      if (index < 0) {
        return value;
      }
      IExpr denominator = value.getAt(index).base();
      IExpr numerator = ((IAST) value).splice(index).oneIdentity1();
      // Together cancels a common factor which the negation brings out
      return EvalEngine.get().evaluate(F.Together(
          F.Times(F.Expand(F.Negate(numerator)), F.Power(F.Expand(F.Negate(denominator)), F.CN1))));
    }

    protected IASTAppendable solveInequations(IASTMutable subSolutionList, IAST inequationsList,
        IAST variables, IAST intervalInequations, EvalEngine engine) {
      if (inequationsList.isEmpty() && intervalDataMap.isEmpty()) {
        return (IASTAppendable) QuarticSolver.sortASTArguments(subSolutionList);
      }
      if (subSolutionList.isListOfLists()) {
        final boolean[] isNumeric = new boolean[] {false};
        IASTAppendable resultList = F.ListAlloc();
        for (int i = 1; i < subSolutionList.size(); i++) {
          IExpr t = filterSingleSolution((IAST) subSolutionList.get(i), inequationsList,
              intervalInequations, isNumeric, engine);
          if (t.isList()) {
            resultList.appendArgs((IAST) t);
          }
        }
        return resultList;
      }

      // TODO solve inequations here?
      return F.NIL;
    }

    private IExpr filterSingleSolution(IAST list, IAST inequationsList, IAST intervalInequations,
        final boolean[] isNumeric, EvalEngine engine) {
      list = realMembersOfOrderedVariables(list, inequationsList, intervalInequations, engine);
      if (list.isNIL()) {
        return F.NIL;
      }

      // Constrained parametric solutions: if a solved value still depends on a free (unsolved)
      // constraint variable, project every constraint onto the free variable(s) with Reduce and
      // return a ConditionalExpression, e.g.
      // Solve({x + y == 4, 1 <= x <= 3 && 0 <= y <= 2}, {x, y})
      // -> {{x -> ConditionalExpression(4 - y, 1 <= y <= 2)}}
      if (isParametricSolution(list, inequationsList, intervalInequations)) {
        IExpr conditional =
            conditionalParametricSolution(list, inequationsList, intervalInequations, engine);
        if (conditional.isPresent()) {
          return conditional;
        }
      }

      // Merge the inequalities so that Conditional checks can still be processed properly.
      IASTAppendable fullInequationsList = inequationsList.copyAppendable();
      if (intervalInequations != null && !intervalInequations.isEmpty()) {
        fullInequationsList.appendArgs(intervalInequations);
      }

      if (!intervalDataMap.isEmpty()) {
        return filterSingleSolutionValue(F.CEmptyList, list, isNumeric, engine);
      }
      if (!fullInequationsList.isEmpty()) {
        IExpr temp = F.subst(fullInequationsList, list);
        temp = engine.evalQuiet(temp);
        if (temp.isAST()) {
          return filterSingleSolutionValue(temp, list, isNumeric, engine);
        }
      }
      return F.NIL;
    }

    private IExpr filterSingleSolutionValue(IExpr temp, IAST list, final boolean[] isNumeric,
        EvalEngine engine) {
      IASTMutable[] lists = SolveUtils.filterSolveLists((IAST) temp, list, isNumeric);
      if (lists[2].isPresent() && intervalDataMap.isEmpty()) {
        if (!lists[2].isEmptyList()) {
          // the rules of one solution
          return F.list(lists[2]);
        }
      } else {
        if (lists[1].argSize() > 0 || !intervalDataMap.isEmpty()) {
          IASTAppendable resultList = F.ListAlloc();
          IASTAppendable singleList = F.ListAlloc();
          if (filterSingleSolutionRecursive(list, 1, singleList, resultList, engine)) {
            if (lists[1].argSize() > 0) {
              IExpr condition;
              if (lists[1].argSize() == 1) {
                condition = lists[1].arg1();
              } else {
                IASTAppendable andAST = F.ast(S.And);
                andAST.appendArgs(lists[1]);
                condition = andAST;
              }

              IASTAppendable newResultList = F.ListAlloc(resultList.argSize());
              for (int j = 1; j < resultList.size(); j++) {
                IAST solList = (IAST) resultList.get(j);
                IASTAppendable wrappedList = F.ListAlloc(solList.argSize());
                for (int i = 1; i < solList.size(); i++) {
                  IAST rule = (IAST) solList.get(i);
                  IExpr value = rule.arg2();
                  if (!value.isConditionalExpression()) {
                    wrappedList
                        .append(F.Rule(rule.arg1(), F.ConditionalExpression(value, condition)));
                  } else {
                    IAST condExpr = (IAST) value;
                    IExpr newCond = F.And(condExpr.arg2(), condition);
                    wrappedList.append(
                        F.Rule(rule.arg1(), F.ConditionalExpression(condExpr.arg1(), newCond)));
                  }
                }
                newResultList.append(wrappedList);
              }
              return newResultList;
            }
            return resultList;
          }
        }
      }
      return F.NIL;
    }

    private boolean filterSingleSolutionRecursive(IAST oldResultList, int oldIndex,
        IASTAppendable subResultList, IASTAppendable newResultList, EvalEngine engine) {
      if (oldIndex >= oldResultList.size()) {
        newResultList.append(subResultList);
        return true;
      }
      IAST rule = (IAST) oldResultList.get(oldIndex);
      IExpr variable = rule.arg1();
      IAST intervalData = intervalDataMap.get(variable);
      if (intervalData == null) {
        subResultList.append(rule);
        return filterSingleSolutionRecursive(oldResultList, oldIndex + 1, subResultList,
            newResultList, engine);
      } else {
        IExpr val = rule.arg2();
        if (!val.isConditionalExpression()) {
          // a complex candidate of the polynomial, like (-1)^(2/3)*5^(1/3), has no order
          IExpr eval = engine.evalQuiet(F.IntervalMemberQ(intervalData, val));
          if (eval.isTrue()) {
            subResultList.append(rule);
            return filterSingleSolutionRecursive(oldResultList, oldIndex + 1, subResultList,
                newResultList, engine);
          } else if (eval.isFalse()) {
            return false;
          }
        } else {
          IAST condExpr = (IAST) val;
          IExpr condition = condExpr.arg2();
          if (condition.isAST(S.Element, 3) && condition.second() == S.Integers) {
            return filterIntegerIntervalRecursive(oldResultList, oldIndex, intervalData,
                subResultList, newResultList, rule, val, engine);
          }
        }
      }

      return true;
    }

    /**
     * The family <code>ConditionalExpression(value, cond)</code> restricted to an interval with an
     * infinite end: its finite end is added to the condition.
     */
    private static IExpr boundedFamily(IExpr family, IExpr min, IBuiltInSymbol minSymbol,
        IBuiltInSymbol maxSymbol, IExpr max, EvalEngine engine) {
      IExpr value = family.first();
      IASTAppendable condition = F.ast(S.And);
      if (family.second().isAnd()) {
        condition.appendArgs((IAST) family.second());
      } else {
        condition.append(family.second());
      }
      final IExpr aboveMin = engine.evaluate(F.binaryAST2(minSymbol, min, value));
      if (!min.isNegativeInfinity() && !condition.contains(aboveMin)) {
        condition.append(aboveMin);
      }
      final IExpr belowMax = engine.evaluate(F.binaryAST2(maxSymbol, value, max));
      if (!max.isInfinity() && !condition.contains(belowMax)) {
        condition.append(belowMax);
      }
      return engine.evaluate(F.ConditionalExpression(value, condition));
    }

    private boolean filterIntegerIntervalRecursive(IAST oldResultList, int oldIndex,
        IAST intervalData, IASTAppendable subResultList, IASTAppendable newResultList, IAST rule,
        IExpr val, EvalEngine engine) {
      for (int j = 1; j < intervalData.size(); j++) {
        if (!intervalData.get(j).isList4()) {
          return false;
        }
        IAST interval = (IAST) intervalData.get(j);
        IExpr min = interval.arg1();
        IBuiltInSymbol minSymbol = (IBuiltInSymbol) interval.arg2();
        IBuiltInSymbol maxSymbol = (IBuiltInSymbol) interval.arg3();
        IExpr max = interval.arg4();
        if (min.isNegativeInfinity() || max.isInfinity()) {
          // a family without an end has no list of members: the interval is its condition
          IASTAppendable newSingleList = subResultList.copyAppendable();
          newSingleList.append(
              F.Rule(rule.first(), boundedFamily(val, min, minSymbol, maxSymbol, max, engine)));
          filterSingleSolutionRecursive(oldResultList, oldIndex + 1, newSingleList, newResultList,
              engine);
          continue;
        }
        if (min.isNumericFunction() && max.isNumericFunction()) {
          try {
            IASTAppendable collector = F.ListAlloc();
            if (!SolveUtils.collectConstants(val, min, max, minSymbol, maxSymbol, collector,
                engine)) {
              // the members aren't known: the interval is the condition of the family
              collector = F.ListAlloc(boundedFamily(val, min, minSymbol, maxSymbol, max, engine));
            }
            if (collector.size() > 1) {
              for (int k = 1; k < collector.size(); k++) {
                IExpr element = collector.get(k);
                if (!element.isList()) {
                  IASTAppendable newSingleList = subResultList.copyAppendable();
                  newSingleList.append(F.Rule(rule.first(), element));
                  if (!filterSingleSolutionRecursive(oldResultList, oldIndex + 1, newSingleList,
                      newResultList, engine)) {
                    continue;
                  }
                } else if (element.isList()) {
                  IAST elementList = (IAST) element;
                  for (int l = 1; l < elementList.size(); l++) {
                    IASTAppendable newSingleList = subResultList.copyAppendable();
                    newSingleList.append(F.Rule(rule.first(), elementList.get(l)));
                    if (!filterSingleSolutionRecursive(oldResultList, oldIndex + 1, newSingleList,
                        newResultList, engine)) {
                      continue;
                    }
                  }
                }
              }
            }
          } catch (RuntimeException rex) {
            if (Config.SHOW_STACKTRACE) {
              rex.printStackTrace();
            }
            return false;
          }
        }
      }
      return true;
    }

    /**
     * Analyze the <code>termsEqualZeroList</code> if it contains a <code>Times[..., ,...]</code>
     * expression. If true, set the factors equal to <code>0</code> and solve the equations
     * recursively.
     *
     * @param termsEqualZero the list of expressions, which should equal <code>0</code>
     * @param numericFlag
     * @param variables the variables for which the equations should be solved
     * @param engine the evaluation engine
     * @return
     */
    /**
     * A system with parameters doesn't reach the Groebner basis, which would keep every branch, and
     * <code>u*v==0</code> would be read as linear in <code>u</code> and lose <code>v==0</code>. Each
     * factor of such a product with two factors in the variables is solved as a branch of its own.
     *
     * @return the solutions of all branches, or {@link F#NIL} if the system isn't of this kind or
     *         no branch has a solution
     */
    private IASTMutable solveProductBranches(IASTMutable termsEqualZero, IAST inequationsList,
        boolean numericFlag, IAST variables, boolean multipleValues, EvalEngine engine) {
      if (termsEqualZero.argSize() < 2 || !hasParameters(termsEqualZero, variables)) {
        return F.NIL;
      }
      java.util.function.Predicate<IExpr> dependent =
          factor -> !factor.isFree(Predicates.in(variables), true);
      for (int i = 1; i < termsEqualZero.size(); i++) {
        IExpr term = termsEqualZero.get(i);
        if (term.isTimes() && ((IAST) term).count(dependent) >= 2) {
          Set<IExpr> solutions = new TreeSet<IExpr>();
          IAST factors = (IAST) term;
          for (int j = 1; j < factors.size(); j++) {
            IExpr factor = factors.get(j);
            if (dependent.test(factor)) {
              IExpr base = factor.isPower() && factor.exponent().isPositive() ? factor.base() : factor;
              IAST branch = base.isVariable() && variables.exists(base::equals)
                  && inequationsList.isEmpty()
                      ? solveWithZeroVariable(base, i, termsEqualZero, numericFlag, variables,
                          engine)
                      : solveTimesEquationsRecursively(termsEqualZero.setAtCopy(i, factor),
                          inequationsList, numericFlag, variables, multipleValues, engine);
              if (branch.isListOfLists()) {
                branch.forEach(solutions::add);
              } else if (!branch.isList()) {
                unsolvedFactor |= !numericFlag && isParametricFactor(factor, variables, engine);
              }
            }
          }
          return solutions.isEmpty() ? F.NIL : crossChecking(termsEqualZero, solutions, engine);
        }
      }
      return F.NIL;
    }

    /**
     * The branch <code>variable==0</code> of the product at <code>position</code>: the zero goes into
     * the other equations, because a term like <code>v*w</code> would otherwise divide by it.
     *
     * @return the solutions, with their rules in the order of <code>variables</code>
     */
    private IAST solveWithZeroVariable(IExpr variable, int position, IAST termsEqualZero,
        boolean numericFlag, IAST variables, EvalEngine engine) {
      IExpr zeroRule = F.Rule(variable, F.C0);
      IASTAppendable rest = F.ListAlloc(termsEqualZero.argSize());
      for (int i = 1; i < termsEqualZero.size(); i++) {
        if (i != position) {
          IExpr term = engine.evaluate(F.subst(termsEqualZero.get(i), variable, F.C0));
          if (term.isFree(Predicates.in(variables), true)) {
            if (!term.isZero()) {
              return F.NIL;
            }
          } else {
            rest.append(term);
          }
        }
      }
      if (rest.isEmpty()) {
        return F.list(F.list(zeroRule));
      }
      IASTMutable restVariables = variables.removeIf(variable::equals).copy();
      IExpr solved = solveRecursive(rest, F.CEmptyList, numericFlag, restVariables, engine);
      if (!solved.isListOfLists()) {
        return F.NIL;
      }
      IAST solutions = (IAST) solved;
      IASTAppendable result = F.ListAlloc(solutions.argSize());
      for (int i = 1; i < solutions.size(); i++) {
        IAST solution = (IAST) solutions.get(i);
        IASTAppendable rules = F.ListAlloc(variables.argSize());
        for (int j = 1; j < variables.size(); j++) {
          IExpr current = variables.get(j);
          if (current.equals(variable)) {
            rules.append(zeroRule);
          } else {
            solution.forEach(rule -> {
              if (rule.isRuleAST() && rule.first().equals(current)) {
                rules.append(rule);
              }
            });
          }
        }
        result.append(rules);
      }
      return result;
    }

    /**
     * Replace a term <code>f^n</code>, or a factor <code>f^n</code> of a term, by <code>f</code>, if
     * the exponent <code>n</code> is positive and <code>f</code> isn't a polynomial in the
     * variables: <code>Sin(x)^2==0</code> has the solutions of <code>Sin(x)==0</code>, which are
     * families of solutions an inverse of the power would lose. A polynomial base keeps its power,
     * which gives the multiplicity of its roots.
     *
     * @param termsEqualZero the expressions which should equal <code>0</code>
     * @param variables the variables to solve for
     * @return the rewritten terms, or <code>termsEqualZero</code> itself if nothing changed
     */
    private static IASTMutable basesOfVanishingPowers(IASTMutable termsEqualZero,
        IAST variables) {
      IASTMutable result = null;
      for (int i = 1; i < termsEqualZero.size(); i++) {
        IExpr term = termsEqualZero.get(i);
        IExpr rewritten = term.isTimes()
            ? ((IAST) term).map(factor -> baseOfVanishingPower(factor, variables), 1)
            : baseOfVanishingPower(term, variables);
        if (rewritten.isPresent() && !rewritten.equals(term)) {
          if (result == null) {
            result = termsEqualZero.copy();
          }
          result.set(i, rewritten);
        }
      }
      return result != null ? result : termsEqualZero;
    }

    /**
     * The base <code>f</code> of a power <code>f^n</code> with a positive number <code>n</code>,
     * where <code>f</code> depends on the variables, but isn't a polynomial in them.
     *
     * @return {@link F#NIL} if <code>expr</code> isn't such a power
     */
    @AllowNIL
    private static IExpr baseOfVanishingPower(IExpr expr, IAST variables) {
      if (expr.isPower() && expr.exponent().isReal() && expr.exponent().isPositive()
          && !expr.base().isFree(Predicates.in(variables), true)
          && !expr.base().isPolynomial(variables)) {
        return expr.base();
      }
      return F.NIL;
    }

    /** The time for the Groebner basis of a polynomial system with parameters. */
    private static final long PARAMETRIC_BASIS_MILLIS = 2_000L;

    /**
     * The Groebner basis of a nonlinear polynomial system with parameters, if all its polynomials
     * are linear in the variables: in <code>{a==x+y+z, b==x-y-z, c==x^3+y-z}</code> the first two
     * equations determine <code>x</code>, and the rest is linear then.
     *
     * @param termsEqualZero the polynomials which should equal <code>0</code>
     * @param variables the variables to solve for
     * @param engine the evaluation engine
     * @return the basis, or {@link F#NIL} if the system isn't of this kind
     */
    @AllowNIL
    private static IASTMutable linearParametricBasis(IAST termsEqualZero, IAST variables,
        EvalEngine engine) {
      if (termsEqualZero.argSize() < 2 || !hasParameters(termsEqualZero, variables)
          || !termsEqualZero.forAll(term -> term.isPolynomial(variables))
          || termsEqualZero.forAll(term -> isLinearIn(term, variables, engine))) {
        return F.NIL;
      }
      IExpr basis = TimeLimits.evaluateOrNil(F.GroebnerBasis(termsEqualZero, variables),
          MachineProfile.millis(PARAMETRIC_BASIS_MILLIS));
      if (!basis.isList() || basis.argSize() == 0
          || !((IAST) basis).forAll(p -> !p.isNumber() && isLinearIn(p, variables, engine))) {
        return F.NIL;
      }
      return ((IAST) basis).copy();
    }

    /** Is <code>polynomial</code> of total degree at most 1 in the variables? */
    private static boolean isLinearIn(IExpr polynomial, IAST variables, EvalEngine engine) {
      for (IExpr variable : variables) {
        if (!engine.evaluate(F.D(polynomial, variable)).isFree(Predicates.in(variables), true)) {
          return false;
        }
      }
      return true;
    }

    /** <code>true</code> if the terms have a symbol which isn't one of the variables. */
    private static boolean hasParameters(IAST termsEqualZero, IAST variables) {
      IAST symbols = new VariablesSet(termsEqualZero).getVarList();
      return symbols.exists(symbol -> !variables.exists(symbol::equals));
    }

    private IASTMutable solveTimesEquationsRecursively(IASTMutable termsEqualZero,
        IAST inequationsList, boolean numericFlag, IAST variables, boolean multipleValues,
        EvalEngine engine) {
      IASTMutable originalTermsEqualZero = termsEqualZero.copy();
      termsEqualZero = basesOfVanishingPowers(termsEqualZero, variables);
      try {
        if (termsEqualZero.isAST1() && variables.argSize() >= 2 && inequationsList.isEmpty()) {
          IExpr byFactors = solveUnderdeterminedFactors(termsEqualZero.arg1(), inequationsList,
              numericFlag, variables, engine);
          if (byFactors.isListOfLists()) {
            return (IASTMutable) byFactors;
          }
        }
        IASTMutable branches = solveProductBranches(termsEqualZero, inequationsList, numericFlag,
            variables, multipleValues, engine);
        if (branches.isPresent()) {
          return branches;
        }
        IASTMutable resultList =
            solveEquations(termsEqualZero, inequationsList, variables, 0, numericFlag, engine);
        if (resultList.isPresent() && !resultList.isEmpty()) {
          return resultList;
        }
        Set<IExpr> subSolutionSet = new TreeSet<IExpr>();
        // every factor of a single equation was solved, and each candidate it gave was rejected by
        // the cross check: `x*Csc(x)==0` has no solution
        boolean candidatesRejected = false;
        for (int i = 1; i < termsEqualZero.size(); i++) {
          IExpr termEQZero = termsEqualZero.get(i);
          if (termEQZero.isTimes()) {
            int candidates = solveTimesAST((IAST) termEQZero, termsEqualZero, inequationsList,
                numericFlag, variables, multipleValues, subSolutionSet, i, engine);
            candidatesRejected = candidates > 0 && termsEqualZero.isAST1();
          } else {
            if (termEQZero.isAST()) {
              // try factoring
              if (variables.argSize() == 1) {
                IExpr variable = variables.arg1();
                if (!termEQZero.isFree(variable)) {
                  IExpr temp = Algebra.Factor.evaluateSolve(termEQZero, this, engine);
                  if (temp.isList()) {
                    IAST listOfValues = (IAST) temp;
                    IASTAppendable listOfLists = F.ListAlloc(listOfValues.argSize());
                    listOfValues.forEach(x -> listOfLists.append(F.List(F.Rule(variable, x))));
                    solveInequations(listOfLists, inequationsList, variables,
                        this.intervalInequations, engine).forEach(x -> subSolutionSet.add(x));
                    continue;
                  }
                }
              }
              if (termEQZero.leafCount() < Config.MAX_SIMPLIFY_FACTOR_LEAFCOUNT / 2) {
                termEQZero = S.Factor.of(engine, termEQZero);
                if (termEQZero.isTimes()) {
                  solveTimesAST((IAST) termEQZero, termsEqualZero, inequationsList, numericFlag,
                      variables, multipleValues, subSolutionSet, i, engine);
                }
              }
            }
          }
        }
        if (subSolutionSet.size() > 0) {
          return crossChecking(originalTermsEqualZero, subSolutionSet, engine);
        }
        if (candidatesRejected) {
          return F.ListAlloc();
        }
        return resultList;
      } catch (LimitException le) {
        // LOGGER.debug("Solve.solveTimesEquationsRecursively() failed", le);
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // LOGGER.debug("Solve.solveTimesEquationsRecursively() failed", rex);
        if (Config.SHOW_STACKTRACE) {
          rex.printStackTrace();
        }
      }
      return F.NIL;
    }

    /**
     * After finding a possible solution, the process of cross-checking involves substituting the
     * values of the variables into each equation in the system and checking to see if both sides of
     * each equation are equal. * @param termsEqualZero terms which should be equal to
     * <code>0</code>
     * 
     * @param subSolutionSet a set of rules which should solve the terms
     * @param engine
     * @return
     */
    private static IASTMutable crossChecking(IASTMutable termsEqualZero, Set<IExpr> subSolutionSet,
        EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(subSolutionSet);
      return crossChecking(termsEqualZero, result, engine);
    }

    /**
     * After finding a possible solution, the process of cross-checking involves substituting the
     * values of the variables into each equation in the system and checking to see if both sides of
     * each equation are equal. * @param termsEqualZero terms which should be equal to
     * <code>0</code>
     * 
     * @param engine
     * @param result list of result values which should be cross checked
     * @return
     */
    private static IASTMutable crossChecking(IASTMutable termsEqualZero, IASTMutable result,
        EvalEngine engine) {
      int[] removedPositions = new int[result.size()];
      int untilPosition = 0;
      for (int j = 1; j < result.size(); j++) {
        IExpr expr = result.get(j);
        if (expr.isListOfLists()) {
          IASTMutable list = (IASTMutable) expr;
          for (int i = 1; i < list.size(); i++) {
            IASTMutable subList = ((IAST) list.get(i)).copy();
            IASTMutable crossChecked = crossChecking(termsEqualZero, subList, engine);
            if (crossChecked.isEmptyList()) {
              list.set(i, S.Nothing);
            } else {
              list.set(i, crossChecked);
            }
          }
          continue;
        }
        // if (expr.isFree(S.ConditionalExpression, true)) {
        // TODO cross checking for ConditionalExpression
        for (int i = 1; i < termsEqualZero.size(); i++) {
          IExpr termEQZero = termsEqualZero.get(i);
          IExpr replaceAll = termEQZero.replaceAll((IAST) expr);
          if (replaceAll.isNumericFunction()) {
            IExpr possibleZero = engine.evaluate(replaceAll);
            if (possibleZero.isNumber()) {
              if (!((INumber) possibleZero).isZero(Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
                removedPositions[untilPosition++] = j;
                break;
              }
            } else {
              if (possibleZero.isIndeterminate()) {
                if (isRemovableZero(termEQZero, (IAST) expr, engine)) {
                  continue;
                }
                removedPositions[untilPosition++] = j;
                break;
              }

              if (!replaceAll.isPossibleZero(true, Config.DEFAULT_ROOTS_CHOP_DELTA)) {
                // if (!engine.evalTrue(F.PossibleZeroQ(replaceAll))) {
                removedPositions[untilPosition++] = j;
                break;
              }
            }
          } else if (!replaceAll.isFree(S.ConditionalExpression, true)) {
            // A periodic family of solutions ConditionalExpression(f(C(1)), C(1)∈Integers) has to
            // solve the equations for every integer, so it has to solve them for C(1) == 0.
            IExpr member = F.subst(replaceAll, x -> x.isAST(S.C, 2) ? F.C0 : F.NIL);
            member = F.subst(member, x -> x.isConditionalExpression() ? x.first() : F.NIL);
            if (member.isNumericFunction()) {
              IExpr possibleZero = engine.evalQuiet(F.N(member));
              if (possibleZero.isNumber()
                  && !((INumber) possibleZero).isZero(Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
                removedPositions[untilPosition++] = j;
                break;
              }
            }
          }
        }
      }
      if (untilPosition > 0) {
        return result.removePositionsAtCopy(removedPositions, untilPosition);
      }

      return result;
    }

    /**
     * Whether a factor has no zero: a nonzero number, a power with such a base, or a negative power
     * of a polynomial.
     */
    private static boolean isNeverZero(IExpr factor, IAST variables) {
      if (factor.isNumber()) {
        return !factor.isZero();
      }
      if (!factor.isPower()) {
        return false;
      }
      final IExpr base = factor.base();
      return base.isPositiveResult()
          || (factor.exponent().isNegativeResult() && base.isPolynomial(variables));
    }

    /**
     * Analyze the <code>Time(..., ...)</code> expression in the given list of equations. If the
     * expression is of the form <code>Times(..., ...) == 0</code>, set each factor equal to
     * <code>0</code> and solve the resulting equations recursively. * @param times the
     * <code>Times(..., ...)</code> expression
     * 
     * @param termsEqualZeroList the list of expressions, which should equal <code>0</code>
     * @param inequationsList a list of inequality constraints
     * @param numericFlag if <code>true</code>, try to find a numeric solution
     * @param variables the variables for which the equations should be solved
     * @param multipleValues if <code>true</code> multiple results are returned as list of values
     * @param subSolutionSet a set of rules which should solve the terms
     * @param i the index of the current equation in the list
     * @param engine the evaluation engine
     */
    private int solveTimesAST(IAST times, IAST termsEqualZeroList, IAST inequationsList,
        boolean numericFlag, IAST variables, boolean multipleValues, Set<IExpr> subSolutionSet,
        int i, EvalEngine engine) {
      IAST temp;
      if (times.forAll(factor -> isNeverZero(factor, variables))) {
        // E^(1/x)/x^2: no value solves a factor
        return 1;
      }
      int candidates = 0;
      for (int j = 1; j < times.size(); j++) {
        if (!times.get(j).isFree(Predicates.in(variables), true)
            && !isNeverZero(times.get(j), variables)) {
          // try to get a solution from this Times() factor
          IASTMutable clonedEqualZeroList = termsEqualZeroList.setAtCopy(i, times.get(j));
          temp = solveEquations(clonedEqualZeroList, inequationsList, variables, 0, numericFlag,
              engine);
          if (!temp.isList() && times.get(j).isPower()
              && times.get(j).exponent().isInteger() && times.get(j).exponent().isPositive()) {
            // a repeated factor has the solutions of its base
            clonedEqualZeroList.set(i, times.get(j).base());
            temp = solveEquations(clonedEqualZeroList, inequationsList, variables, 0, numericFlag,
                engine);
          }
          if (!temp.isList()) {
            candidates = -1;
            unsolvedBranch = true;
            unsolvedFactor |= !numericFlag && isParametricFactor(times.get(j), variables, engine);
          } else if (candidates >= 0) {
            candidates += temp.argSize();
          }
          if (temp.size() > 1) {
            for (int k = 1; k < temp.size(); k++) {
              IExpr solution = temp.get(k);
              IExpr replaceAll = engine.evalQuiet(F.ReplaceAll(times, solution));
              IExpr zeroCrossCheck = engine.evalN(replaceAll);
              if (zeroCrossCheck.isZero()) {
                subSolutionSet.add(solution);
              } else {
                if (replaceAll.isPlusTimesPower() && //
                    !CompareUtil.isNonzero((IAST) replaceAll, engine)) {
                  subSolutionSet.add(solution);
                } else if (!solution.isFree(S.ConditionalExpression)) {
                  // TODO create some cross-check for C(1),... variables?
                  subSolutionSet.add(solution);
                } else if (!numericFlag && replaceAll.isIndeterminate() && solution.isListOfRules()
                    && isRemovableZero(times, (IAST) solution, engine)) {
                  // (1-x)^2/(-1+x) has a removable singularity with the value 0 at x == 1
                  subSolutionSet.add(solution);
                }
              }
            }
          } else {

            if (clonedEqualZeroList.size() == 2 && variables.size() == 2) {
              IExpr firstVariable = variables.arg1();
              IExpr res = eliminateOneVariable(clonedEqualZeroList, firstVariable, multipleValues,
                  numericFlag, engine);
              if (res.isNIL()) {
                if (numericFlag) {
                  // find numerically with start value 0
                  final IExpr equation = clonedEqualZeroList.arg1();
                  res = rootNearZero(equation, firstVariable, engine);
                }
              }
              if (!res.isList()
                  || !res.isFreeOfInfinityOrIndeterminate()) {
                continue;
              }
              IAST subResult = (IAST) res;
              for (int k = 1; k < subResult.size(); k++) {
                subSolutionSet.add(solveNumeric(subResult.get(k), numericFlag, engine));
              }
              candidates = -1;
            }
          }
        }
      }
      return candidates;
    }

    /**
     * @param ast the <code>Solve(...)</code> ast
     * @param numeric if true, try to find a numerically solution
     * @param engine
     */
    public IExpr of(final IAST ast, final boolean numeric, EvalEngine engine) {
      return of(ast, numeric, false, engine);
    }

    /**
     * @param ast the <code>Solve(...)</code> ast
     * @param numeric if true, try to find a numerically solution
     * @param bareExpressionsAreEquations if <code>true</code> a term which isn't a relation is read
     *        as the equation <code>expr == 0</code>, as the polynomial solvers {@link S#NSolve} and
     *        {@link S#NSolveValues} do
     * @param engine the evaluation engine
     */
    public IExpr of(IAST ast, final boolean numeric, final boolean bareExpressionsAreEquations,
        EvalEngine engine) {
      return GeneratedConstants.solve(ast.arg1(), ast.argSize() >= 2 ? ast.arg2() : F.NIL,
          options.generatedParameters(), engine, () -> {
            final Map<IExpr, IExpr> symbols = realParameterSymbols(ast, engine);
            if (symbols.isEmpty()) {
              return solveSystem(ast, numeric, bareExpressionsAreEquations, engine);
            }
            final IExpr solutions =
                solveSystem((IAST) GeneratedConstants.replaceAll(ast, symbols), numeric,
                    bareExpressionsAreEquations, engine);
            final Map<IExpr, IExpr> parameters = new HashMap<IExpr, IExpr>();
            symbols.forEach((parameter, symbol) -> parameters.put(symbol, parameter));
            return solutions.isPresent()
                ? engine.evaluate(GeneratedConstants.replaceAll(solutions, parameters))
                : solutions;
          });
    }

    /**
     * New symbols for the parameters <code>g(1)</code> or <code>C(1)</code> of a problem over the
     * {@link S#Reals}. The conditions for real solutions, like <code>a&gt;0</code> for
     * <code>E^x==a</code>, are derived for parameters which are symbols.
     *
     * @return an empty map if there are no such parameters, or if an assumption is about one
     */
    private Map<IExpr, IExpr> realParameterSymbols(IAST ast, EvalEngine engine) {
      if (ast.argSize() != 3 || ast.arg3() != S.Reals) {
        return Collections.emptyMap();
      }
      final IAST unknowns = ast.arg2().makeList();
      final Map<IExpr, IExpr> symbols = new HashMap<IExpr, IExpr>();
      final Set<IExpr> scoped = new HashSet<IExpr>();
      collectParameters(ast.arg1(), unknowns, symbols, scoped);
      // f(t) in Integrate(f(t),{t,0,1}) isn't one value
      symbols.keySet().removeIf(parameter -> parameter.has(scoped::contains, true));
      if (!symbols.isEmpty()) {
        final Predicate<IExpr> isParameter = symbols::containsKey;
        final IExpr assumptions = engine.evaluate(S.$Assumptions);
        if (assumptions.has(isParameter, true) || options.assumptions().has(isParameter, true)) {
          return Collections.emptyMap();
        }
      }
      return symbols;
    }

    /**
     * Collects the calls <code>g(1)</code> without an unknown.
     *
     * @param scoped gets the variables which a function like {@link S#Integrate} or {@link S#Limit}
     *        may bind in its arguments
     */
    private static void collectParameters(IExpr expr, IAST unknowns, Map<IExpr, IExpr> symbols,
        Set<IExpr> scoped) {
      if (!expr.isAST() || symbols.containsKey(expr) || unknowns.contains(expr)) {
        return;
      }
      final IAST ast = (IAST) expr;
      if (ast.argSize() > 0 && ast.head().isSymbol()
          && (ast.head() == S.C || !ast.head().isBuiltInSymbol())
          && ast.isFree(x -> unknowns.indexOf(x) > 0, true)) {
        symbols.put(ast, F.Dummy(EvalEngine.uniqueOrderedName("p$")));
        return;
      }
      if (ast.head().isBuiltInSymbol() && !isFreeOfScopes((IBuiltInSymbol) ast.head())) {
        if (ast.isFunctionID(ID.Integrate, ID.Sum, ID.Product, ID.Limit)
            && ast.isFree(x -> unknowns.indexOf(x) > 0, true)) {
          // the value is one parameter
          symbols.put(ast, F.Dummy(EvalEngine.uniqueOrderedName("p$")));
          return;
        }
        final List<IExpr> bound = Traversal.boundVariables(ast);
        if (bound.isEmpty()) {
          // it isn't known which variables are bound
          ast.has(x -> {
            if (x.isVariable()) {
              scoped.add(x);
            }
            return false;
          }, true);
          return;
        }
        scoped.addAll(bound);
      }
      ast.forEach(x -> collectParameters(x, unknowns, symbols, scoped));
    }

    /** Whether a call of the function binds none of the variables in its arguments. */
    private static boolean isFreeOfScopes(IBuiltInSymbol head) {
      return head.hasNumericFunctionAttribute() || head == S.List || head == S.And
          || head == S.Or || head == S.Not || head == S.Element || head == S.NotElement
          || head == S.Inequality || head == S.Equal || head == S.Unequal || head == S.Less
          || head == S.LessEqual || head == S.Greater || head == S.GreaterEqual || head == S.C
          || head == S.Subscript;
    }

    /**
     * The solutions with the inverse functions which a system in kernels like
     * <code>Sin(x+y)</code> has left in the values. Every kernel gets all of its branches, the same
     * one in all values of a solution, and constants of its own.
     *
     * @return <code>solutions</code> if they have no such inverse functions
     */
    private static IExpr withInverseFunctions(IExpr solutions, EvalEngine engine) {
      final Predicate<IExpr> isKernel =
          x -> x.isAST2() && x.head() == ExprAnalyzer.$InverseFunction;
      if (!solutions.isListOfLists() || solutions.isFree(isKernel, true)) {
        return solutions;
      }
      final IASTAppendable result = F.ListAlloc(solutions.argSize());
      for (IExpr solution : (IAST) solutions) {
        final Set<IExpr> kernels = new LinkedHashSet<IExpr>();
        solution.has(x -> {
          if (isKernel.test(x)) {
            kernels.add(x);
          }
          return false;
        }, true);
        IAST branches = F.list(solution);
        for (IExpr kernel : kernels) {
          final IExpr inverse = engine.evaluate(GeneratedConstants.forUnknown(kernel, kernel,
              engine, () -> SolveUtils.substitute$InverseFunction(kernel)));
          if (inverse.isNIL()) {
            return solutions;
          }
          final IASTAppendable next = F.ListAlloc();
          for (IExpr branch : branches) {
            for (IExpr value : inverse.makeList()) {
              if (InverseFunctionExpander.isFiniteValue(value)) {
                next.append(F.subst(branch, x -> x.equals(kernel) ? value : F.NIL));
              }
            }
          }
          branches = next;
        }
        branches.forEach(branch -> result.append(engine.evaluate(branch)));
      }
      return result;
    }

    private IExpr solveSystem(IAST ast, final boolean numeric,
        final boolean bareExpressionsAreEquations, EvalEngine engine) {
      ast = withDomainOnly(ast);
      // Solve with machine numbers solves for the last variables as with exact numbers; only the
      // numerical solver NSolve, which reads bare expressions as equations, keeps the first ones
      preferLastVariables = !numeric || !bareExpressionsAreEquations;
      completeSolutions = false;
      if (!bareExpressionsAreEquations && !isQuantifiedSystem(ast.arg1())) {
        // `1` is not a quantified system of equations and inequalities.
        return Errors.printMessage(ast.topHead(), "naqs", F.List(ast.arg1()), engine);
      }
      boolean[] isNumeric = new boolean[] {numeric};
      IExpr maxRootsOption = options.maxRoots();
      int maxRoots = maxRootsOption.toIntDefault();
      if (maxRoots < 1) {
        if (maxRootsOption.isInfinity()) {
          maxRoots = Integer.MAX_VALUE;
        } else if (maxRootsOption.isAutomatic()) {
          maxRoots = Integer.MAX_VALUE;
        } else {
          // The value `1` of the `2` options is not a positive integer, Infinity or Automatic
          return Errors.printMessage(ast.topHead(), "maxrts", F.List(maxRootsOption, S.MaxRoots));
        }
      }
      try {
        if (ast.arg1().isEmptyList()) {
          return F.list(F.CEmptyList);
        }
        IAST equationVariables = VariablesSet.getAlgebraicVariables(ast.arg1(), false);
        IAST variables = F.NIL;
        if (ast.argSize() > 1 && !ast.arg2().isNIL() && !ast.arg2().isEmptyList()) {
          variables = Validate.checkIsAlgebraicVariableOrAlgebraicVariableList(ast, 2,
              ast.topHead(), engine);
        } else {
          variables = equationVariables;
        }

        IExpr modulus = modulus();
        if (!modulus.isZero() && variables.isPresent()) {
          IAST modulusTerms = Validate.checkEquationsAndInequations(ast, 1);
          IExpr modulusResult =
              SolveUtils.solveModulus(modulusTerms, variables, modulus, ast.topHead(), engine);
          if (modulusResult.isListOfLists() && maxRoots < modulusResult.argSize()) {
            return ((IAST) modulusResult).subList(1, maxRoots + 1);
          }
          return modulusResult;
        }

        ISymbol domain = S.Complexes;
        if (ast.isAST3()) {
          if (!ast.arg3().isSymbol()) {
            // Warning: `1` is not a valid domain specification.
            Errors.printMessage(ast.topHead(), "bdomv", F.List(ast.arg3()), engine);
          } else {
            domain = (ISymbol) ast.arg3();
            if (domain == S.Booleans) {
              return BooleanFunctions.solveInstances(ast.arg1(), variables, maxRoots);
            }
            if (domain == S.Integers || domain == S.Primes) {
              // a domain does not change a tautology or a contradiction. Without this the
              // constraint solver is handed a model with no constraint at all.
              if (ast.arg1().isTrue()) {
                return F.list(F.CEmptyList);
              }
              if (ast.arg1().isFalse()) {
                return F.CEmptyList;
              }
              // An infinite solution family may only be answered in closed form when the caller
              // didn't ask for a specific finite number of individual solutions: MaxRoots->10 is a
              // request to enumerate ten of them. S#Primes is always enumerated - the parametric
              // family is over the integers and its members aren't generally prime.
              boolean allowParametricSolution = domain == S.Integers //
                  && (maxRootsOption.isAutomatic() || maxRootsOption.isInfinity());
              IExpr integersResult = solveIntegers(ast, equationVariables, variables, maxRoots,
                  domain, allowParametricSolution, options.method(), engine);
              if (integersResult.isNIL() && domain == S.Integers) {
                integersResult = integerRealSolutions(ast.arg1(), variables, engine);
              }
              if (integersResult.isNIL() && ast.arg1().isAnd() && variables.isPresent()) {
                integersResult = filteredSolutions((IAST) ast.arg1(), variables, domain, maxRoots,
                    options.method(), engine);
              }
              if (domain == S.Primes) {
                return checkDomain(integersResult, domain, maxRoots);
              }
              return integersResult;
            }

            if (domain != S.Reals && domain != S.Complexes && domain != S.Rationals) {
              // Warning: `1` is not a valid domain specification.
              Errors.printMessage(ast.topHead(), "bdomv", F.List(ast.arg3()), engine);
            }
            if (domain == S.Reals) {
              IAST squares = sumOfSquaresSystem(ast.arg1(), variables, engine);
              if (squares.isPresent()) {
                // over the complexes the solutions form a family with a single real member
                return engine.evaluate(F.Solve(squares, variables, S.Reals));
              }
              IExpr piecewise = piecewiseSystemSolutions(ast.arg1(), variables, engine);
              if (piecewise.isPresent()) {
                return maxRoots < piecewise.argSize() ? ((IAST) piecewise).subList(1, maxRoots + 1)
                    : piecewise;
              }
            }
          }

        }

        IAssumptions oldAssumptions = engine.getAssumptions();
        // the sites which apply an inverse function sit several layers below this call, so the
        // `InverseFunctions` mode travels with the engine for its dynamic extent
        int oldInverseFunctions = engine.setInverseFunctions(options.inverseFunctionsMode());
        try {
          IAssumptions assum =
              solveAssumptions(variables, domain, options.assumptions(), oldAssumptions, engine);
          engine.setAssumptions(assum);
          IAST termsList =
              Validate.checkEquationsAndInequations(ast, 1, bareExpressionsAreEquations);
          IASTMutable[] lists = SolveUtils.filterSolveLists(termsList, F.NIL, isNumeric);

          // Early extraction of IntervalData
          IASTMutable termsEqualZeroList =
              dropRepeatedEquations(dropVanishingQuotients(lists[0], variables, engine), engine);
          IASTMutable inequationsList = lists[1];
          if (termsEqualZeroList.argSize() == 0 && lists[0].argSize() > 0
              && inequationsList.argSize() == 0 && intervalDataMap.isEmpty()) {
            // every equation holds identically, so every value of the variables is a solution
            return F.list(F.CEmptyList);
          }
          if ((domain == S.Reals || domain == S.Complexes) && inequationsList.argSize() > 0) {
            // an interval of x says that x is real, which Abs(x) < 10 doesn't: such an ordering
            // stays a condition of the solutions
            IASTAppendable remainingInequations = F.ListAlloc(inequationsList.argSize());
            IASTAppendable nonAlgebraic = F.ListAlloc();
            final IAST solveVariables = variables;
            // the families of a trigonometric equation leave out the points of x != c themselves
            final boolean isComplex = domain == S.Complexes
                && termsEqualZeroList.isFree(x -> x.isTrigFunction(), false);
            for (IExpr inequation : inequationsList) {
              if (inequation.isAST() && (!((IAST) inequation).forAll(side -> side.isBuiltInSymbol()
                  || solveVariables.forAll(v -> isAlgebraicOccurrence(side, v)))
                  || isComplex
                      && isInequationOfComplexVariable(inequation, lists[1], solveVariables))) {
                nonAlgebraic.append(inequation);
              } else {
                remainingInequations.append(inequation);
              }
            }
            IntervalDataSym.extractIntervalData(remainingInequations, variables, intervalDataMap,
                engine, true);
            remainingInequations.appendArgs(nonAlgebraic);
            lists[1] = remainingInequations;
            inequationsList = remainingInequations;
          }

          // A pure-inequality system (no equations that could produce solution rules) is
          // decided directly: it is unsatisfiable iff the IntervalData intersection collapsed to
          // the empty set, or Reduce proves the whole condition False. In that case return the
          // empty solution set {} (consistent with Solve(False, ...) -> {}), covering numeric and
          // pure symbolic inequalities alike. Satisfiable pure-inequality systems are left
          // unevaluated on purpose.
          if (termsEqualZeroList.argSize() == 0
              && (inequationsList.argSize() > 0 || !intervalDataMap.isEmpty())) {
            for (IAST interval : intervalDataMap.values()) {
              if (IntervalDataSym.isEmptySet(interval)) {
                return F.CEmptyList;
              }
            }
            IExpr reduced = engine.evaluate(F.Reduce(ast.arg1(), equationVariables));
            if (reduced.isFalse()) {
              return F.CEmptyList;
            }
          }

          if (lists[1].argSize() > 0 && lists[1].isList()) {
            IExpr evaluate = engine.evaluate(F.Reduce(inequationsList, equationVariables));
            if (evaluate.isFalse()) {
              return F.CEmptyList;
            }
          }
          boolean numericFlag = isNumeric[0] || numeric;
          if (lists[2].isPresent()) {
            IExpr result = solveNumeric(lists[2], numericFlag, engine);
            if (result.isNIL()) {
              // The system cannot be solved with the methods available to Solve.
              return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
            }
            return checkDomain(result, domain, maxRoots, variables);
          }

          if (!numericFlag && termsEqualZeroList.argSize() == 1 && variables.argSize() == 1
              && inequationsList.isEmpty() && !intervalDataMap.isEmpty()) {
            // one polynomial equation with inequalities for its variable
            IExpr realRoots = realRootsInRegion(termsEqualZeroList.arg1(), variables.arg1(),
                ast.arg1(), maxRoots, engine);
            if (realRoots.isPresent()) {
              return realRoots;
            }
          }
          if (!numericFlag && termsEqualZeroList.argSize() > 1 && inequationsList.isEmpty()
              && intervalDataMap.isEmpty()) {
            IExpr split =
                solveSharedFactor(ast, termsEqualZeroList, variables, oldAssumptions, engine);
            if (split.isPresent()) {
              return split;
            }
          }

          if (numericFlag && inequationsList.isEmpty() && intervalDataMap.isEmpty()) {
            IExpr linearResult =
                solveLinearMachineSystem(termsEqualZeroList, variables, domain, engine);
            if (linearResult.isPresent()) {
              completeSolutions = true;
              return linearResult;
            }
            IExpr numericResult =
                solveNumericPolynomial(termsEqualZeroList, variables, domain, maxRoots, engine);
            if (numericResult.isPresent()) {
              return numericResult;
            }
            if (numeric) {
              numericResult = solveNumericPolynomialSystem(termsEqualZeroList, variables, domain,
                  maxRoots, engine);
              if (numericResult.isPresent()) {
                completeSolutions = true;
                return numericResult;
              }
            }
            if (domain == S.Complexes && variables.argSize() >= 2) {
              // a system with square roots, which the elimination of one variable after the
              // other squares into equations of a high degree
              numericResult = RadicalEquations.solve(termsEqualZeroList, variables, true, engine);
              if (numericResult.isPresent()) {
                completeSolutions = true;
                return numericResult;
              }
            }
          }

          if (!numericFlag && termsEqualZeroList.argSize() == 1 && variables.argSize() == 1
              && inequationsList.isEmpty() && intervalDataMap.isEmpty()) {
            // a polynomial in one exponential of the variable
            IExpr exponential = solveOneExponential(termsEqualZeroList.arg1(), variables.arg1(),
                domain, maxRoots, engine);
            if (exponential.isPresent()) {
              return exponential;
            }
            IExpr equation = ast.arg1().isList() && ast.arg1().argSize() == 1
                ? ast.arg1().first()
                : ast.arg1();
            if (domain == S.Complexes && maxRoots >= 4 && equation.isEqual()) {
              // the equation as it is given, not its expanded form
              IExpr isolated = solvePowerIsolation(
                  engine.evaluate(F.Subtract(equation.first(), equation.second())),
                  variables.arg1(), engine);
              if (isolated.isPresent()) {
                return isolated;
              }
              IExpr cubic = symbolicCubicSolutions(
                  engine.evaluate(F.Subtract(equation.first(), equation.second())),
                  variables.arg1(), engine);
              if (cubic.isPresent()) {
                return cubic;
              }
            }
          }
          if (!numericFlag && domain == S.Reals && termsEqualZeroList.argSize() == 1
              && variables.argSize() == 1 && inequationsList.isEmpty()
              && intervalDataMap.isEmpty()) {
            final IExpr assumed = OptionArgs.determineAssumptions(options.assumptions());
            final IExpr absolute = withAssumptionsOn(variables.arg1(), assumed,
                realSolutionsOfAbs(ast.arg1(), variables.arg1(), engine), engine);
            if (absolute.isPresent()) {
              return maxRoots < absolute.argSize()
                  ? ((IAST) absolute).subList(1, maxRoots + 1)
                  : absolute;
            }
            final IExpr parametric = withAssumptionsOn(variables.arg1(), assumed,
                realRootsWithParameters(termsEqualZeroList.arg1(), variables.arg1(), engine),
                engine);
            if (parametric.isPresent()) {
              return maxRoots < parametric.argSize()
                  ? ((IAST) parametric).subList(1, maxRoots + 1)
                  : parametric;
            }
            // a polynomial of a high degree: its real roots, without factoring it
            IAST realRoots = RootsFunctions.realRootsOfHighDegree(termsEqualZeroList.arg1(),
                variables.arg1(), engine);
            if (realRoots.isPresent()) {
              final IExpr variable = variables.arg1();
              return F.mapRange(1, (int) Math.min((long) realRoots.size(), (long) maxRoots + 1),
                  i -> F.list(F.Rule(variable, realRoots.get(i))));
            }
          }

          if (!numericFlag && domain == S.Reals && termsEqualZeroList.argSize() == 1
              && variables.argSize() == 1 && inequationsList.isEmpty()
              && intervalDataMap.isEmpty()) {
            // x^4-E*x+1: the roots of a general quartic in radicals of E are large
            final IExpr term = termsEqualZeroList.arg1();
            final IExpr variable = variables.arg1();
            final IExpr terms = engine.evaluate(F.Expand(term));
            if (terms.isPlus() && terms.argSize() > 2 && variable.isSymbol()
                && terms.isPolynomial(variables) && isGeneralQuartic(terms, variable, engine)) {
              final double[] real = RootsFunctions.provedRealRoots(terms, variable, engine);
              if (real != null) {
                final IAST roots = RootsFunctions.realRootObjects(terms, variable, real.length);
                return F.mapRange(1, (int) Math.min((long) roots.size(), (long) maxRoots + 1),
                    i -> F.list(F.Rule(variable, roots.get(i))));
              }
            }
          }

          realVariables = numericFlag || variables.argSize() < 2 ? F.CEmptyList
              : domain == S.Reals ? variables : variables.select(intervalDataMap::containsKey);
          parametricRootObjects = domain == S.Complexes && inequationsList.isEmpty()
              && intervalDataMap.isEmpty();
          unsolvedFactor = false;
          unsolvedBranch = false;
          IExpr result = F.NIL;
          // the result has families which don't know the interval of the variable yet
          boolean families = false;
          if (!numericFlag && variables.argSize() > 1) {
            final IExpr statement = ast.arg1();
            final IAST roots = PolynomialSystem.solveWithRootObjects(termsEqualZeroList, variables,
                domain == S.Complexes ? variables.select(v -> isInInequality(v, statement))
                    : variables,
                engine);
            result = roots.isPresent() ? withoutViolatedInequalities(roots, statement, engine)
                : F.NIL;
          }
          if (result.isNIL() && !numericFlag && inequationsList.isEmpty()
              && intervalDataMap.isEmpty()) {
            result = solveCasesOfFactors(termsEqualZeroList, variables, engine);
          }
          if (result.isNIL() && !numericFlag && termsEqualZeroList.argSize() == 1
              && variables.argSize() == 1 && inequationsList.isEmpty()
              && (domain == S.Complexes || domain == S.Reals)) {
            // Sin(Sqrt(x)) == 0: the inverse function gives a single solution
            final IExpr variable = variables.arg1();
            final IAST interval = intervalDataMap.get(variable);
            final IAST values = TrigOfRootFamilies
                .solve(engine.evaluate(termsEqualZeroList.arg1()), variable, domain == S.Reals
                    || interval != null && !isWithoutBounds(interval), engine);
            if (values.isPresent()) {
              result = values.map(value -> F.list(F.Rule(variable, value)), 1);
            }
            if (result.isNIL()
                && termsEqualZeroList.arg1().isFree(x -> x == S.Sin || x == S.Cos, true)
                && !termsEqualZeroList.arg1().isFree(x -> x == S.Tan || x == S.Cot, true)) {
              // Tan(2*x) == Tan(6*x): the polynomial in Tan(x) loses the solutions Pi/2+Pi*C(1),
              // where Tan(x) has a pole
              result = equalSinCosFamilies(termsEqualZeroList.arg1(), variable, engine);
            }
            families = result.isPresent();
          }
          if (result.isNIL() && !numericFlag && domain == S.Complexes && inequationsList.isEmpty()
              && intervalDataMap.isEmpty()) {
            result = solveFamilyFirst(termsEqualZeroList, variables, engine);
          }
          if (result.isNIL()) {
            result = withInverseFunctions(
                solveRecursive(termsEqualZeroList, lists[1], numericFlag, variables, engine),
                engine);
          }
          if (unsolvedFactor) {
            // The system cannot be solved with the methods available to Solve.
            return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
          }
          if (result.isNIL()) {
            result =
                solveUnderdetermined(termsEqualZeroList, lists[1], numericFlag, variables, engine);
          }
          if (result.isNIL() && !numericFlag && termsEqualZeroList.argSize() == 1
              && variables.argSize() == 1 && inequationsList.isEmpty()) {
            // Sin(A) == Sin(B), Cos(A) == Cos(B): the families A - B and A + B are polynomials
            result = equalSinCosFamilies(termsEqualZeroList.arg1(), variables.arg1(), engine);
            families = result.isPresent();
          }
          if (result.isNIL() && !numericFlag && domain == S.Reals
              && termsEqualZeroList.argSize() == 1 && variables.argSize() == 1
              && inequationsList.isEmpty() && intervalDataMap.isEmpty()) {
            // a Root({f, x0}) is real, which the domain check below cannot tell
            IExpr realRoots = ExponentialPolynomialRoots.solve(termsEqualZeroList.arg1(),
                variables.arg1(), engine);
            if (realRoots.isPresent()) {
              return realRoots;
            }
            // x^5-Sqrt(2)*x-1 has no roots in radicals
            final IExpr polynomial =
                polynomialNumerator(termsEqualZeroList.arg1(), variables.arg1(), engine);
            final double[] real = polynomial.isNIL() ? null :
                RootsFunctions.provedRealRoots(polynomial, variables.arg1(), engine);
            if (real != null) {
              final IExpr variable = variables.arg1();
              result = RootsFunctions.realRootObjects(polynomial, variable, real.length)
                  .map(root -> F.list(F.Rule(variable, root)), 1);
            }
          }
          if (result.isNIL() && !numericFlag && domain == S.Complexes
              && termsEqualZeroList.argSize() == 1 && variables.argSize() == 1
              && inequationsList.isEmpty() && intervalDataMap.isEmpty()) {
            result = parametricRoots(termsEqualZeroList.arg1(), variables.arg1(), maxRoots, engine);
          }
          if (result.isNIL() && domain == S.Complexes && inequationsList.isEmpty()
              && intervalDataMap.isEmpty()) {
            // nested square roots, as Sqrt(1 + Sqrt(x)) + Sqrt(x) == 3
            result = RadicalEquations.solve(termsEqualZeroList, variables, numericFlag,
                RadicalEquations.FALLBACK_SOLVE_MILLIS, engine);
          }
          if (!numericFlag && variables.argSize() > 1) {
            // rules which aren't grouped by solutions
            final boolean ungrouped =
                result.isList() && !result.isEmptyList() && !result.isListOfLists();
            final boolean unsolved = result.isNIL() || ungrouped || unsolvedBranch;
            // a branch of the elimination may have been lost
            if (unsolved || (result.isListOfLists() && inequationsList.isEmpty()
                && intervalDataMap.isEmpty() && PolynomialSystem.hasMoreSolutions(
                    termsEqualZeroList, variables, result.argSize(), engine))) {
              // the values of a domain are real, and those of a variable in an inequality
              final IExpr statement = ast.arg1();
              final IAST real = domain == S.Complexes //
                  ? variables.select(v -> isInInequality(v, statement))
                  : variables;
              final IAST solutions =
                  PolynomialSystem.solve(termsEqualZeroList, variables, real, engine);
              if (solutions.isPresent()) {
                final IExpr allowed = withoutViolatedInequalities(solutions, statement, engine);
                if (result.isNIL() || ungrouped || (unsolved && domain != S.Complexes)
                    || allowed.argSize() > result.argSize()) {
                  result = allowed;
                }
              }
            }
          }
          if (result.isNIL() && inequationsList.isEmpty() && intervalDataMap.isEmpty()
              && hasNoSolutionInTime(termsEqualZeroList, variables, engine)) {
            return F.CEmptyList;
          }
          if (result.isNIL()) {
            // The system cannot be solved with the methods available to Solve.
            return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
          }
          IExpr inDomain = checkDomain(result, domain, maxRoots, variables);
          if (!numericFlag && variables.argSize() > 1) {
            if (domain == S.Reals) {
              final boolean lost = hasUnrecognizedRealSolution(result, engine);
              if (lost || inDomain.isEmptyList()) {
                // the elimination doesn't show the real solutions
                IAST real = PolynomialSystem.solve(termsEqualZeroList, variables, variables, engine);
                if (real.isPresent()) {
                  inDomain = maxRoots < real.argSize() ? real.subList(1, maxRoots + 1) : real;
                } else if (lost) {
                  // The system cannot be solved with the methods available to Solve.
                  return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()),
                      engine);
                }
              }
            }
            inDomain = withoutViolatedInequalities(inDomain, ast.arg1(), engine);
          }
          if (variables.argSize() == 1 && ast.arg1().isEqual()) {
            inDomain = withoutSingularMembers(inDomain, ast.arg1(), variables.arg1(), engine);
            inDomain = withoutExtraneousRoots(inDomain, ast.arg1(), variables.arg1(), engine);
          }
          if (!numericFlag && domain == S.Reals && termsEqualZeroList.argSize() == 1
              && variables.argSize() == 1 && inequationsList.isEmpty()
              && intervalDataMap.isEmpty()) {
            inDomain = withAllRealRoots(inDomain, termsEqualZeroList.arg1(), variables.arg1(),
                maxRoots, engine);
            inDomain = ExponentialPolynomialRoots.withLowerProductLogBranch(inDomain,
                termsEqualZeroList.arg1(), variables.arg1(), engine);
          }
          result = appendExtraConditionSolutions(inDomain, ast, variables,
              options.maxExtraConditions(), engine);
          if (variables.argSize() == 1 && intervalDataMap.size() == 1
              && result.isListOfLists()) {
            result = inInterval((IAST) result, variables.arg1(), families, engine);
          }
          if (variables.argSize() == 1 && result.isListOfLists()
              && !ast.arg1().isFree(x -> x.isTrigFunction(), false)) {
            // Sin(x)==1 is a member of both families of Sin(x)==a
            final Set<IExpr> distinct = new LinkedHashSet<IExpr>();
            ((IAST) result).forEach(solution -> {
              distinct.add(solution);
            });
            result = F.ListAlloc(distinct);
          }
          if (!numeric && ast.argSize() > 1 && !ast.arg2().isNIL() && !ast.arg2().isEmptyList()
              && leavesVariablesFree(result, variables)) {
            // Equations may not give solutions for all "solve" variables.
            Errors.printMessage(ast.topHead(), "svars", F.CEmptyList, engine);
          }
          return result;
        } finally {
          engine.setAssumptions(oldAssumptions);
          engine.setInverseFunctions(oldInverseFunctions);
        }


      } catch (ValidateException ve) {
        return Errors.printMessage(S.Solve, ve, engine);
      } catch (LimitException e) {
        // LOGGER.log(engine.getLogLevel(), S.Solve, e);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // LOGGER.debug("Solve.of() failed() failed", rex);
      }
      return F.NIL;
    }

  }

  /**
   * Replace the memberships <code>{x, y, ...}∈region</code> in the system of <code>ast</code> by
   * the conditions of the region's points.
   *
   * @return <code>ast</code> if the system has no such membership
   */
  static IAST withRegionConditions(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 1) {
      return ast;
    }
    IExpr regionConditions = ast.arg1().replaceAll(x -> regionMemberCondition(x, engine));
    return regionConditions.isPresent() ? ast.setAtCopy(1, regionConditions) : ast;
  }

  /**
   * The condition <code>RegionMember(region, {x, y, ...})</code> for the membership
   * <code>{x, y, ...}∈region</code> of a point with symbolic coordinates in a geometric region.
   *
   * @return {@link F#NIL} if <code>expr</code> isn't such a membership or the region has no
   *         condition
   */
  private static IExpr regionMemberCondition(IExpr expr, EvalEngine engine) {
    if (!expr.isAST(S.Element, 3) || !expr.first().isList() || expr.first().isListOfLists()
        || !expr.second().isAST() || expr.second().isList()) {
      return F.NIL;
    }
    IExpr region = expr.second();
    if (!(region.head() instanceof IBuiltInSymbol) || region.isAST(S.Interval)) {
      return F.NIL;
    }
    IExpr condition = engine.evalQuiet(F.RegionMember(region, expr.first()));
    if (condition.isAST(S.RegionMember) || condition.isAST(S.Element)) {
      return F.NIL;
    }
    return condition;
  }

  /**
   * The solutions of an irreducible cubic with symbolic coefficients by Cardano's formula, whose
   * order of the roots is kept.
   *
   * @return the list of solutions or {@link F#NIL} if the equation isn't of this form
   */
  private static IExpr symbolicCubicSolutions(IExpr term, IExpr variable, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(term));
    if (!variable.isSymbol() || !expanded.isPolynomial(F.list(variable))) {
      return F.NIL;
    }
    IExpr coefficients = engine.evaluate(F.CoefficientList(expanded, variable));
    if (!coefficients.isList() || coefficients.argSize() != 4 || !coefficients.isFree(variable)) {
      return F.NIL;
    }
    IExpr a = coefficients.getAt(4);
    IExpr b = coefficients.getAt(3);
    IExpr c = coefficients.getAt(2);
    IExpr d = coefficients.getAt(1);
    if (d.isZero() || !QuarticSolver.isSymbolicCubic(a, b, c, d)) {
      return F.NIL;
    }
    IExpr factors = engine.evalQuiet(F.FactorList(expanded));
    if (!factors.isList() || ((IAST) factors)
        .exists(factor -> !factor.first().equals(expanded) && !factor.first().isFree(variable))) {
      return F.NIL;
    }
    return QuarticSolver.symbolicCubicRoots(a, b, c, d).map(S.List,
        root -> F.list(F.Rule(variable, root)));
  }

  /**
   * An equation <code>a*(p + q*x)^n + r == 0</code> of degree <code>n == 3</code> or
   * <code>n == 4</code>, in which the variable occurs only once: the power is isolated and its base
   * is one of the <code>n</code> roots of <code>-r/a</code>, as <code>(1 + y)^3 == c</code> gives
   * <code>y == -1 + c^(1/3)</code>, <code>y == -1 - (-1)^(1/3)*c^(1/3)</code> and
   * <code>y == -1 + (-1)^(2/3)*c^(1/3)</code>. The general formulas of the cubic and the quartic
   * would hide these roots in nested radicals.
   *
   * @return the list of solutions or {@link F#NIL} if the equation isn't of this form
   */
  private static IExpr solvePowerIsolation(IExpr term, IExpr variable, EvalEngine engine) {
    if (!term.isPlus()) {
      return F.NIL;
    }
    IAST plus = (IAST) term;
    int position = -1;
    for (int i = 1; i < plus.size(); i++) {
      if (!plus.get(i).isFree(variable)) {
        if (position > 0) {
          return F.NIL;
        }
        position = i;
      }
    }
    if (position < 0) {
      return F.NIL;
    }
    IExpr addend = plus.get(position);
    IExpr coefficient = F.C1;
    IExpr power = addend;
    if (addend.isTimes()) {
      IAST times = (IAST) addend;
      int powerPosition = -1;
      for (int i = 1; i < times.size(); i++) {
        if (!times.get(i).isFree(variable)) {
          if (powerPosition > 0) {
            return F.NIL;
          }
          powerPosition = i;
        }
      }
      power = times.get(powerPosition);
      coefficient = times.splice(powerPosition).oneIdentity1();
    }
    if (!power.isPower() || !(power.exponent().equals(F.C3) || power.exponent().equals(F.C4))) {
      return F.NIL;
    }
    IExpr base = power.base();
    if (base.equals(variable) || !base.isPolynomial(F.list(variable))) {
      return F.NIL;
    }
    IExpr slope = engine.evaluate(F.D(base, variable));
    if (slope.isZero() || !slope.isFree(variable)) {
      return F.NIL;
    }
    IExpr offset = engine.evaluate(F.Expand(F.Subtract(base, F.Times(slope, variable))));
    if (!offset.isFree(variable)) {
      return F.NIL;
    }
    IExpr rest = plus.splice(position).oneIdentity0();
    // the roots of variable^n == -rest/coefficient are the values of the base
    IExpr roots = engine.evalQuiet(F.SolveDistinct(
        F.Equal(F.Power(variable, power.exponent()), F.Divide(F.Negate(rest), coefficient)),
        variable));
    if (!roots.isListOfLists()) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(roots.argSize());
    for (IExpr solution : (IAST) roots) {
      if (solution.argSize() != 1 || !solution.first().isRuleAST()) {
        return F.NIL;
      }
      IExpr value = solution.first().second();
      result.append(F.list(F.Rule(variable,
          engine.evaluate(F.Divide(F.Subtract(value, offset), slope)))));
    }
    return result;
  }

  /**
   * The roots of a polynomial of degree 5 or more with symbolic coefficients, which have no
   * general formula, as <code>Root</code> objects: <code>(2 + y)^5 == c</code> gives
   * <code>y -> Root(32 - c + 80*#1 + 80*#1^2 + 40*#1^3 + 10*#1^4 + #1^5 &amp;, k)</code> for
   * <code>k = 1, ..., 5</code>.
   *
   * @return {@link F#NIL} if the term isn't such a polynomial
   */
  private static IExpr parametricRoots(IExpr term, IExpr variable, int maxRoots,
      EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(term));
    IExpr numerator = engine.evaluate(F.Expand(F.Numerator(together)));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (!denominator.isFree(variable) || !numerator.isPolynomial(F.list(variable))
        || numerator.isFree(x -> x.isSymbol() && !x.equals(variable) && !x.isConstantAttribute(),
            false)
        || !numerator.isFree(x -> x.isInexactNumber(), false)) {
      return F.NIL;
    }
    int degree = engine.evaluate(F.Exponent(numerator, variable)).toIntDefault();
    if (degree < 5 || degree > 100) {
      return F.NIL;
    }
    // the polynomial with a leading coefficient 1, if it is a number
    IExpr leading = engine.evaluate(F.Coefficient(numerator, variable, F.ZZ(degree)));
    if (leading.isNumber()) {
      numerator = engine.evaluate(F.Expand(F.Divide(numerator, leading)));
    }
    final IAST function = F.Function(F.subst(numerator, variable, F.Slot1));
    return F.mapRange(1, Math.min(degree, maxRoots) + 1,
        k -> F.list(F.Rule(variable, F.binaryAST2(S.Root, function, F.ZZ(k)))));
  }

  /**
   * The largest denominator of the ratio of two exponents which is recognized from its numerical
   * value, as <code>Log(4)/Log(2) == 2</code> in <code>2^b + 4^b == 6</code>.
   */
  private static final int MAX_EXPONENT_RATIO_DENOMINATOR = 1000;

  /**
   * An equation which is a polynomial in one exponential of the variable, as
   * <code>E^(5*b) + E^(10*b) == 2</code> is in <code>u = E^(5*b)</code> or
   * <code>2^b + 4^b == 6</code> is in <code>u = 2^b</code>: every exponential is an integer power
   * of <code>u = E^(w*b)</code>, where <code>w</code> is the greatest common divisor of their
   * exponents. Every root <code>r</code> of the polynomial gives the family
   * <code>b == (Log(r) + 2*I*Pi*C(1)) / w</code>, over the reals only a positive root gives a
   * solution <code>b == Log(r) / w</code>.
   *
   * @param term the expression which equals <code>0</code>
   * @param variable the variable
   * @param domain {@link S#Complexes} or {@link S#Reals}
   * @return the list of solutions or {@link F#NIL} if <code>term</code> isn't a polynomial with
   *         at least two different powers of one exponential of the variable
   */
  private static IExpr solveOneExponential(IExpr term, IExpr variable, ISymbol domain,
      int maxRoots, EvalEngine engine) {
    if (term.isFree(variable) || !(domain == S.Complexes || domain == S.Reals)
        || !term.isFree(x -> x.isInexactNumber(), false)) {
      return F.NIL;
    }
    // the exponentials base^(r*b + d) with base E or a positive rational number
    java.util.List<IExpr> kernels = new ArrayList<IExpr>();
    java.util.List<IExpr> slopes = new ArrayList<IExpr>();
    java.util.List<IExpr> offsets = new ArrayList<IExpr>();
    boolean[] failed = new boolean[] {false};
    // every exponential of the variable
    term.isFree(x -> {
      if (failed[0] || x.isFree(variable) || !x.isPower() || !x.base().isFree(variable)
          || kernels.contains(x)) {
        return false;
      }
      IExpr base = x.base();
      if (!(base == S.E || (base.isRational() && base.isPositive() && !base.isOne()))) {
        return false;
      }
      IExpr exponent = x.exponent();
      IExpr slope = engine.evaluate(F.D(exponent, variable));
      if (!slope.isRational() || slope.isZero()) {
        failed[0] = true;
        return false;
      }
      IExpr offset = engine.evaluate(F.Expand(F.Subtract(exponent, F.Times(slope, variable))));
      if (!offset.isFree(variable)) {
        failed[0] = true;
        return false;
      }
      kernels.add(x);
      // the exponent in base E
      slopes.add(base == S.E ? slope : engine.evaluate(F.Times(slope, F.Log(base))));
      offsets.add(base == S.E ? offset : engine.evaluate(F.Times(offset, F.Log(base))));
      return false;
    }, true);
    if (failed[0] || kernels.size() < 2) {
      return F.NIL;
    }
    // the exponents as rational multiples of the first one
    final IExpr first = slopes.get(0);
    IRational[] ratios = new IRational[kernels.size()];
    IRational gcd = null;
    for (int i = 0; i < kernels.size(); i++) {
      IExpr ratio = engine.evaluate(F.Divide(slopes.get(i), first));
      if (!ratio.isRational()) {
        double value = ratio.evalf();
        if (!Double.isFinite(value)) {
          return F.NIL;
        }
        IRational candidate = rationalOf(value);
        if (candidate == null || !engine
            .evalTrue(F.PossibleZeroQ(F.Subtract(slopes.get(i), F.Times(candidate, first))))) {
          return F.NIL;
        }
        ratio = candidate;
      }
      ratios[i] = (IRational) ratio;
      gcd = gcd == null ? ratios[i].abs() : gcd.gcd(ratios[i]).abs();
    }
    if (engine.evalTrue(F.Less(first, F.C0))) {
      // u == E^(w*b) with a positive w
      gcd = gcd.negate();
    }
    final ISymbol u = F.Dummy("u");
    final IExpr w = engine.evaluate(F.Times(gcd, first));
    java.util.Map<IExpr, IExpr> substitution = new HashMap<IExpr, IExpr>();
    int lowest = 0;
    java.util.Set<Integer> powers = new TreeSet<Integer>();
    for (int i = 0; i < kernels.size(); i++) {
      IExpr n = ratios[i].divideBy(gcd);
      int power = n.toIntDefault();
      if (!F.isPresent(power) || Math.abs(power) > 1000) {
        return F.NIL;
      }
      lowest = Math.min(lowest, power);
      powers.add(power);
      substitution.put(kernels.get(i),
          F.Times(F.Power(S.E, offsets.get(i)), F.Power(u, F.ZZ(power))));
    }
    if (powers.size() < 2) {
      return F.NIL;
    }
    IExpr inU = F.subst(term, substitution);
    if (!inU.isFree(variable)) {
      return F.NIL;
    }
    // the polynomial is solved for the variable itself in place of u: the roots of a polynomial
    // of a dummy variable are only given numerically
    IExpr polynomial = engine.evaluate(F.Numerator(F.Together(
        F.Expand(F.subst(F.Times(inU, F.Power(u, F.ZZ(-lowest))), u, variable)))));
    IExpr roots;
    if (polynomial.isPolynomial(F.list(variable)) && !polynomial.isFree(variable)) {
      roots = engine.evalQuiet(domain == S.Reals //
          ? F.SolveDistinct(F.Equal(polynomial, F.C0), variable, S.Reals)
          : F.SolveDistinct(F.Equal(polynomial, F.C0), variable));
    } else {
      // an algebraic equation in u, with radicals: the roots of the equation squared out are
      // checked in the equation itself, which keeps only those of the principal branches
      IExpr algebraic = engine.evaluate(F.subst(inU, u, variable));
      if (!isAlgebraicIn(algebraic, variable)) {
        return F.NIL;
      }
      IExpr candidates = engine.evalQuiet(F.SolveDistinct(F.Equal(algebraic, F.C0), variable));
      if (!candidates.isList() || !(candidates.isEmptyList() || candidates.isListOfLists())) {
        return F.NIL;
      }
      IASTAppendable verified = F.ListAlloc(candidates.argSize());
      for (IExpr solution : (IAST) candidates) {
        if (solution.argSize() != 1 || !solution.first().isRuleAST()) {
          return F.NIL;
        }
        IExpr residual = engine.evalQuiet(F.subst(algebraic, variable, solution.first().second()));
        if (residual.isZero()) {
          verified.append(solution);
        } else if (residual.isNumericFunction(true)) {
          // a number: the sampled zero test decides it
          if (engine.evalTrue(F.PossibleZeroQ(residual))) {
            verified.append(solution);
          }
        } else if (engine.evalQuiet(F.Simplify(residual)).isZero()) {
          verified.append(solution);
        } else {
          // with parameters, whether the root is on the principal branch depends on their
          // values, which a sampled zero test does not see
          return F.NIL;
        }
      }
      roots = verified;
    }
    if (!roots.isList() || !(roots.isEmptyList() || roots.isListOfLists())) {
      return F.NIL;
    }
    java.util.List<IExpr> values = new ArrayList<IExpr>();
    for (IExpr solution : (IAST) roots) {
      if (solution.argSize() != 1 || !solution.first().isRuleAST()) {
        return F.NIL;
      }
      IExpr root = solution.first().second();
      if (root.isZero() || !InverseFunctionExpander.isFiniteValue(root) || values.contains(root)) {
        continue;
      }
      if (domain == S.Reals && !engine.evalTrue(F.Greater(root, F.C0))) {
        continue;
      }
      values.add(root);
    }
    // the families in the order of the size of the roots, which is the order of the real parts
    // of the solutions
    values.sort((a, b) -> {
      try {
        org.hipparchus.complex.Complex za = a.evalfc();
        org.hipparchus.complex.Complex zb = b.evalfc();
        int c = Double.compare(za.norm(), zb.norm());
        return c != 0 ? c : Double.compare(za.getArgument(), zb.getArgument());
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return 0;
      }
    });
    final boolean baseE = w.isRational();
    IAST c1 = F.C(engine.incConstantCounter());
    // the counter goes back once the families are built, as for a single exponential
    engine.decConstantCounter();
    IASTAppendable result = F.ListAlloc(values.size());
    for (IExpr root : values) {
      if (result.argSize() >= maxRoots) {
        break;
      }
      IExpr value;
      if (domain == S.Reals) {
        value = F.Divide(F.Log(root), w);
      } else {
        IExpr period = F.Times(F.CC(0, 2), S.Pi, c1);
        value = F.ConditionalExpression(baseE //
            ? F.Times(F.Power(w, F.CN1), F.Plus(F.Log(root), period))
            : F.Plus(F.Divide(F.Log(root), w), F.Divide(period, w)), //
            F.Element(c1, S.Integers));
      }
      result.append(F.list(F.Rule(variable, engine.evaluate(value))));
    }
    return result;
  }

  /**
   * Whether the variable occurs in the expression only through sums, products and rational powers,
   * with at least one power which is not an integer.
   */
  private static boolean isAlgebraicIn(IExpr expr, IExpr variable) {
    boolean[] radical = new boolean[] {false};
    boolean algebraic = isAlgebraicIn(expr, variable, radical);
    return algebraic && radical[0];
  }

  /**
   * Whether the variable occurs in the expression only through sums, products and rational powers:
   * <code>x^2 &lt; 1</code> says that x is real, <code>Abs(x) &lt; 1</code> doesn't.
   */
  private static boolean isAlgebraicOccurrence(IExpr expr, IExpr variable) {
    return isAlgebraicIn(expr, variable, new boolean[] {false});
  }

  private static boolean isAlgebraicIn(IExpr expr, IExpr variable, boolean[] radical) {
    if (expr.isFree(variable)) {
      return true;
    }
    if (expr.equals(variable)) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      for (IExpr arg : (IAST) expr) {
        if (!isAlgebraicIn(arg, variable, radical)) {
          return false;
        }
      }
      return true;
    }
    if (expr.isPower() && expr.exponent().isRational()) {
      if (!expr.exponent().isInteger()) {
        radical[0] = true;
      }
      return isAlgebraicIn(expr.base(), variable, radical);
    }
    return false;
  }

  /** The rational number with a small denominator which is <code>value</code>, or null. */
  private static IRational rationalOf(double value) {
    for (int denominator = 1; denominator <= MAX_EXPONENT_RATIO_DENOMINATOR; denominator++) {
      double numerator = Math.rint(value * denominator);
      if (Math.abs(numerator - value * denominator) <= 1.0e-10 * Math.max(1.0, Math.abs(value))
          * denominator && Math.abs(numerator) < Integer.MAX_VALUE) {
        return F.QQ((long) numerator, denominator);
      }
    }
    return null;
  }

  /** The most combinations of roots {@link #hasNoSolution} puts into the equations. */
  private static final int MAX_ROOT_COMBINATIONS = 64;

  /** How long {@link #hasNoSolution} may look for a contradiction before Solve gives up. */
  private static final long NO_SOLUTION_MILLIS = 2000;

  /** {@link #hasNoSolution}, <code>false</code> if it takes longer than its time limit. */
  private static boolean hasNoSolutionInTime(IAST termsEqualZeroList, IAST variables,
      EvalEngine engine) {
    if (termsEqualZeroList.argSize() < 2) {
      return false;
    }
    return TimeLimits.call(engine, () -> hasNoSolution(termsEqualZeroList, variables, engine),
        NO_SOLUTION_MILLIS, () -> Boolean.FALSE);
  }

  /**
   * Whether a system of equations <code>term == 0</code> which no method solved has no solution:
   * one of its equations has none on its own, as <code>E^x == 0</code>, or each combination of the
   * roots of its polynomial equations in one variable makes another equation a false one between
   * constants, as <code>y == 3</code> makes <code>Log(y) == 2</code>.
   */
  private static boolean hasNoSolution(IAST termsEqualZeroList, IAST variables,
      EvalEngine engine) {
    if (termsEqualZeroList.argSize() < 2) {
      return false;
    }
    // the roots of the polynomial equations in one variable, by variable
    java.util.Map<IExpr, IAST> roots = new java.util.LinkedHashMap<>();
    for (IExpr term : termsEqualZeroList) {
      engine.checkTimeLimit();
      IASTAppendable own = F.ListAlloc(variables.argSize());
      for (IExpr v : variables) {
        if (!term.isFree(v)) {
          own.append(v);
        }
      }
      if (own.argSize() == 0) {
        continue;
      }
      IExpr alone = engine.evalQuiet(F.Solve(F.Equal(term, F.C0), own));
      if (alone.isEmptyList()) {
        return true;
      }
      if (own.argSize() == 1 && term.isPolynomial(own) && alone.isListOfLists()
          && !roots.containsKey(own.arg1())) {
        roots.put(own.arg1(), (IAST) alone);
      }
    }
    if (roots.isEmpty()) {
      return false;
    }
    // the combinations of one root of each variable, as lists of rules
    java.util.List<IAST> combinations = new java.util.ArrayList<>();
    combinations.add(F.CEmptyList);
    for (IAST solutions : roots.values()) {
      java.util.List<IAST> next = new java.util.ArrayList<>();
      for (IAST combination : combinations) {
        for (IExpr rules : solutions) {
          IASTAppendable joined = combination.copyAppendable();
          joined.appendArgs((IAST) rules);
          next.add(joined);
        }
      }
      if (next.size() > MAX_ROOT_COMBINATIONS) {
        return false;
      }
      combinations = next;
    }
    for (IAST combination : combinations) {
      engine.checkTimeLimit();
      boolean contradicted = false;
      for (IExpr term : termsEqualZeroList) {
        IExpr value = engine.evalQuiet(F.ReplaceAll(term, combination));
        if (value.isNumericFunction(true)
            && engine.evalQuiet(F.PossibleZeroQ(value)).isFalse()) {
          contradicted = true;
          break;
        }
      }
      if (!contradicted) {
        return false;
      }
    }
    return true;
  }

  /**
   * A system of polynomial equations which all have a common factor <code>g</code>: its
   * solutions are the solutions of <code>g == 0</code>, a curve or a surface, and the solutions
   * of the system without that factor. The search for single points does not find the first
   * part.
   *
   * @return {@link F#NIL} if the equations have no common factor or a part is not solved
   */
  private static IExpr solveSharedFactor(IAST ast, IAST termsEqualZeroList, IAST variables,
      IAssumptions outerAssumptions, EvalEngine engine) {
    for (IExpr variable : variables) {
      if (!variable.isSymbol()) {
        return F.NIL;
      }
    }
    IExpr gcd = F.NIL;
    for (IExpr term : termsEqualZeroList) {
      if (!term.isPolynomial(variables)) {
        return F.NIL;
      }
      gcd = gcd.isNIL() ? term : engine.evalQuiet(F.PolynomialGCD(gcd, term));
      if (gcd.isNumber() || !gcd.isPolynomial(variables)) {
        return F.NIL;
      }
    }
    if (gcd.isNIL() || gcd.isNumber() || gcd.isFree(x -> variables.contains(x), true)) {
      return F.NIL;
    }
    final IExpr factor = gcd;
    IASTAppendable rest = F.ListAlloc(termsEqualZeroList.argSize());
    for (IExpr term : termsEqualZeroList) {
      IExpr quotient = engine.evalQuiet(F.Cancel(F.Divide(term, factor)));
      if (!quotient.isPolynomial(variables)) {
        return F.NIL;
      }
      if (!quotient.isZero()) {
        rest.append(F.Equal(quotient, F.C0));
      }
    }
    // the two parts are solved as statements of their own: with the assumptions of this call
    // in force a solution like v->5/u of the first part is not accepted as a real one
    final IAssumptions inner = engine.getAssumptions();
    IExpr onFactor;
    IExpr others = F.CEmptyList;
    engine.setAssumptions(outerAssumptions);
    try {
      onFactor = engine.evaluate(ast.setAtCopy(1, F.Equal(factor, F.C0)));
      if (onFactor.isList() && rest.argSize() > 0) {
        others = engine.evalQuiet(ast.setAtCopy(1, rest));
      }
    } finally {
      engine.setAssumptions(inner);
    }
    if (!onFactor.isList() || !others.isList()) {
      return F.NIL;
    }
    if (rest.argSize() == 0) {
      return onFactor;
    }
    IASTAppendable result = ((IAST) onFactor).copyAppendable();
    for (IExpr solution : (IAST) others) {
      // a point of the first part is not listed again
      if (!engine.evalQuiet(F.ReplaceAll(factor, solution)).isZero()
          && !result.contains(solution)) {
        result.append(solution);
      }
    }
    return result;
  }

  /**
   * The solutions of one polynomial equation with rational coefficients which satisfy the
   * inequalities of the statement, for a polynomial with real roots whose radical form is not
   * recognized as real (the three real roots of a cubic). The roots are isolated and returned as numbers or <code>Root</code> objects; comparing their radical
   * forms with a number does not come back.
   *
   * @return {@link F#NIL} if the polynomial is not of this kind or an inequality is not decided
   */
  /**
   * The solutions <code>{{x -> ConditionalExpression(root, C(k) \u2208 Integers)}, ...}</code> of
   * <code>f(A) == f(B)</code> for <code>Sin, Cos, Tan, Cot</code> with <code>A</code>,
   * <code>B</code> of degree 1 or 2 in <code>x</code>.
   *
   * @return <code>F.NIL</code> if the equation isn't of that form
   */
  private static IExpr equalSinCosFamilies(IExpr f, IExpr variable, EvalEngine engine) {
    TrigEqualFamilies families = TrigEqualFamilies.ofQuadratic(engine.evaluate(f), variable, engine);
    if (families == null) {
      return F.NIL;
    }
    if (families.everyValue) {
      return F.list(F.CEmptyList);
    }
    IASTAppendable result = F.ListAlloc(families.roots.size());
    for (IExpr root : families.roots) {
      result.append(F.list(F.Rule(variable,
          F.ConditionalExpression(root, families.condition(root)))));
    }
    return result;
  }

  /** A polynomial of degree 4 which isn't one of degree 2 in <code>variable^2</code>. */
  static boolean isGeneralQuartic(IExpr polynomial, IExpr variable, EvalEngine engine) {
    return engine.evaluate(F.Exponent(polynomial, variable)).equals(F.C4)
        && !(engine.evaluate(F.Coefficient(polynomial, variable, F.C1)).isZero()
            && engine.evaluate(F.Coefficient(polynomial, variable, F.C3)).isZero());
  }

  /** Whether an inequality <code>&lt;, &lt;=, &gt;, &gt;=</code> of the statement has the variable. */
  private static boolean isInInequality(IExpr variable, IExpr statement) {
    return !statement.isFree(x -> x.isComparatorFunction() && !x.isEqual()
        && !x.isAST(S.Unequal) && !x.isFree(variable, true), false);
  }

  /**
   * The solutions of a system without those for which an inequality of the statement is false:
   * <code>x->1/Root(f,1,0)</code> can be negative although the statement says <code>x&gt;0</code>.
   */
  private static IExpr withoutViolatedInequalities(IExpr solutions, IExpr statement,
      EvalEngine engine) {
    if (!solutions.isListOfLists()) {
      return solutions;
    }
    final IAST conditions =
        (statement.isAnd() || statement.isList() ? (IAST) statement : F.List(statement))
            .select(condition -> condition.isComparatorFunction() && !condition.isEqual());
    if (conditions.isEmpty()) {
      return solutions;
    }
    final IAST kept = ((IAST) solutions).select(solution -> {
      if (!solution.isListOfRules(false)) {
        return true;
      }
      // a condition which has another variable stays undecided
      final IAST values =
          ((IAST) solution).select(rule -> rule.second().isNumericFunction(true)).map(
              rule -> F.Rule(rule.first(), CompareUtil.evalPrecise(rule.second(), 30, engine)), 1);
      if (values.isEmpty()) {
        return true;
      }
      // numbers with 30 digits set the digits which are displayed
      final int significantFigures = engine.getSignificantFigures();
      try {
        return !conditions
            .exists(condition -> engine.evalQuiet(F.subst(condition, values)).isFalse());
      } finally {
        engine.setSignificantFigures(significantFigures);
      }
    });
    return kept.argSize() == solutions.argSize() ? solutions : kept;
  }

  /**
   * The polynomial which is zero where <code>term</code> is: <code>term</code> itself, or the
   * numerator <code>1-3*x+x^3</code> of <code>x^2-3+1/x</code>.
   *
   * @return {@link F#NIL} if <code>term</code> is no rational function of the variable, or the
   *         numerator and the denominator can have a common root
   */
  private static @AllowNIL IExpr polynomialNumerator(IExpr term, IExpr variable,
      EvalEngine engine) {
    if (!variable.isSymbol()) {
      return F.NIL;
    }
    final IAST variables = F.list(variable);
    if (term.isPolynomial(variables)) {
      return term;
    }
    final IExpr together = engine.evalQuiet(F.Together(term));
    final IExpr numerator = engine.evalQuiet(F.Expand(F.Numerator(together)));
    final IExpr denominator = engine.evalQuiet(F.Expand(F.Denominator(together)));
    if (!numerator.isPolynomial(variables) || numerator.isFree(variable)
        || !denominator.isPolynomial(variables)) {
      return F.NIL;
    }
    if (!denominator.isFree(variable)) {
      final IExpr common = TimeLimits.evaluateOrNil(
          F.PossibleZeroQ(F.Resultant(numerator, denominator, variable)), 2000L);
      if (!common.isFalse()) {
        return F.NIL;
      }
    }
    return numerator;
  }

  private static IExpr realRootsInRegion(IExpr term, IExpr variable, IExpr statement,
      int maxRoots, EvalEngine engine) {
    final IExpr polynomial = polynomialNumerator(term, variable, engine);
    if (polynomial.isNIL()) {
      return F.NIL;
    }
    double[] real = RootsFunctions.isolatedRealRoots(polynomial, (ISymbol) variable, engine);
    final boolean rational = real != null;
    if (!rational) {
      real = RootsFunctions.provedRealRoots(polynomial, variable, engine);
      if (real == null) {
        return F.NIL;
      }
    }
    // the solutions in radicals which are recognized as real
    IExpr radicals = engine.evalQuiet(F.SolveDistinct(F.Equal(polynomial, F.C0), variable));
    if (radicals.isListOfLists()) {
      int recognized = 0;
      for (IExpr rules : (IAST) radicals) {
        if (rules.isList1() && rules.first().isRule() && rules.first().second().isRealResult()) {
          recognized++;
        }
      }
      if (recognized >= real.length) {
        // nothing is hidden: the usual way keeps the radicals
        return F.NIL;
      }
    }
    IAST roots = rational ? RootsFunctions.realRootsExact(polynomial, variable, engine)
        : RootsFunctions.realRootObjects(polynomial, variable, real.length);
    if (roots.isNIL()) {
      return F.NIL;
    }
    IAST conditions = statement.isAnd() ? (IAST) statement
        : statement.isList() ? (IAST) statement : F.List(statement);
    IASTAppendable result = F.ListAlloc(roots.argSize());
    for (IExpr root : roots) {
      IExpr value = CompareUtil.evalPrecise(root, 30, engine);
      boolean inside = true;
      for (IExpr condition : conditions) {
        if (condition.isEqual()) {
          continue;
        }
        IExpr holds = engine.evalQuiet(F.xreplace(condition, variable, value));
        if (holds.isFalse()) {
          inside = false;
          break;
        }
        if (!holds.isTrue()) {
          return F.NIL;
        }
      }
      if (inside && result.argSize() < maxRoots) {
        result.append(F.list(F.Rule(variable, root)));
      }
    }
    return result;
  }

  /**
   * The real solutions of one polynomial equation with exact real coefficients, if the solutions
   * in radicals do not show all of them: a root which is real but written with roots of complex
   * numbers is not recognized as real and was dropped. The number of real roots is known from
   * their isolation; if fewer solutions are left, the missing real roots are appended as
   * <code>Root</code> objects in increasing order, after the solutions found.
   */
  private static IExpr withAllRealRoots(IExpr solutions, IExpr term, IExpr variable,
      int maxRoots, EvalEngine engine) {
    final IExpr polynomial =
        solutions.isList() ? polynomialNumerator(term, variable, engine) : F.NIL;
    if (polynomial.isNIL()) {
      return solutions;
    }
    // the distinct roots are the roots of the square-free part; a repeated root may already be
    // listed more than once in the solutions, and is repeated by its multiplicity afterwards
    IExpr squareFree = engine.evalQuiet(F.Together(F.Expand(F.PolynomialQuotient(polynomial,
        F.PolynomialGCD(polynomial, F.D(polynomial, variable)), variable))));
    if (!squareFree.isPolynomial(F.list(variable))) {
      // Root objects in the coefficients: a multiple root is found below
      squareFree = polynomial;
    }
    double[] real = RootsFunctions.isolatedRealRoots(squareFree, (ISymbol) variable, engine);
    final boolean rational = real != null;
    if (!rational) {
      real = RootsFunctions.provedRealRoots(squareFree, variable, engine);
    }
    Set<IExpr> distinct = new HashSet<IExpr>();
    ((IAST) solutions).forEach(solution -> distinct.add(solution));
    if (real == null || real.length <= distinct.size()) {
      return solutions;
    }
    IAST roots = rational ? RootsFunctions.realRootsExact(squareFree, variable, engine)
        : RootsFunctions.realRootObjects(squareFree, variable, real.length);
    if (roots.isNIL() || roots.argSize() != real.length) {
      return solutions;
    }
    // a solution found stands for the isolated root nearest to its value
    boolean[] found = new boolean[real.length];
    for (IExpr solution : (IAST) solutions) {
      if (!solution.isList1() || !solution.first().isRuleAST()) {
        return solutions;
      }
      IExpr value = engine.evalN(solution.first().second());
      if (!value.isReal()) {
        return solutions;
      }
      double x = value.evalf();
      int nearest = 0;
      for (int i = 1; i < real.length; i++) {
        if (Math.abs(real[i] - x) < Math.abs(real[nearest] - x)) {
          nearest = i;
        }
      }
      found[nearest] = true;
    }
    IASTAppendable result = F.ListAlloc(real.length);
    result.appendArgs((IAST) solutions);
    for (int i = 0; i < real.length && result.argSize() < maxRoots; i++) {
      if (!found[i]) {
        result.append(F.list(F.Rule(variable, roots.get(i + 1))));
      }
    }
    return result;
  }

  /**
   * Check if all rules in the list return a real result.
   *
   * @param listOfRules a list of rules <code>Rule(variable, value)</code>
   * @return
   */
  private static boolean isComplex(IExpr listOfRules) {
    if (listOfRules.isListOfRules(false)) {
      return listOfRules.exists(x -> !isRealValue(x.second()));
    }
    return false;
  }

  /**
   * Test if a solution value is real. A periodic family
   * <code>ConditionalExpression(Pi/2+2*Pi*C(1), C(1)∈Integers)</code> is real, if its members for
   * two integers are.
   */
  private static boolean isRealValue(IExpr value) {
    if (value.isRealResult()) {
      return true;
    }
    if (value.isConditionalExpression() && isIntegerParameterCondition(value.second())) {
      EvalEngine engine = EvalEngine.get();
      for (IExpr integer : new IExpr[] {F.C0, F.C1, F.CN1}) {
        IExpr member = F.subst(value.first(), x -> x.isAST(S.C, 2) ? integer : F.NIL);
        if (!engine.evalQuiet(member).isRealResult()) {
          return false;
        }
      }
      return true;
    }
    if (value.isConditionalExpression() && value.second().isAnd()
        && isIntegerParameterCondition(value.second().first())) {
      // (Pi+2*Pi*C(1))^2 for C(1)>=0 is real for all integers
      final List<IExpr> relations = new ArrayList<IExpr>();
      if (realConditions(value.first(), relations) > 0 && relations.isEmpty()) {
        return true;
      }
      // Log(Pi+2*Pi*C(1)) is real for C(1)>=0
      final EvalEngine engine = EvalEngine.get();
      boolean satisfied = false;
      for (int n : new int[] {-1000, -3, -2, -1, 0, 1, 2, 3, 1000}) {
        final IExpr integer = F.ZZ(n);
        final java.util.function.Function<IExpr, IExpr> sample =
            x -> x.isAST(S.C, 2) ? integer : F.NIL;
        if (engine.evalQuiet(F.subst(value.second(), sample)).isTrue()) {
          if (!engine.evalQuiet(F.subst(value.first(), sample)).isRealResult()) {
            return false;
          }
          satisfied = true;
        }
      }
      return satisfied;
    }
    if (value.isConditionalExpression() && value.isFree(x -> x.isAST(S.C, 2), true)) {
      return isRealUnderCondition(value.first(), value.second());
    }
    return false;
  }

  /** Values tried for a parameter of a condition. */
  private static final IExpr[] PARAMETER_SAMPLES = {F.ZZ(-1000), F.CN3, F.CN1, F.CN1D2, F.C1D3,
      F.C1, F.C2, F.C5, F.C10, F.ZZ(1000)};

  /**
   * Test if a value is real under a condition on one or two parameters: it is real for all the
   * sample values of the parameters which satisfy the condition, and at least one of them does.
   */
  private static boolean isRealUnderCondition(IExpr value, IExpr condition) {
    IAST parameters = VariablesSet.getVariables(condition);
    int size = parameters.argSize();
    if (size < 1 || size > 2) {
      return false;
    }
    EvalEngine engine = EvalEngine.get();
    boolean satisfied = false;
    for (IExpr first : PARAMETER_SAMPLES) {
      for (IExpr second : size == 2 ? PARAMETER_SAMPLES : new IExpr[] {F.NIL}) {
        IExpr p1 = parameters.arg1();
        IExpr p2 = size == 2 ? parameters.arg2() : F.NIL;
        java.util.function.Function<IExpr, IExpr> sample =
            x -> x.equals(p1) ? first : (p2.isPresent() && x.equals(p2) ? second : F.NIL);
        if (engine.evalQuiet(F.subst(condition, sample)).isTrue()) {
          if (!engine.evalQuiet(F.subst(value, sample)).isRealResult()) {
            return false;
          }
          satisfied = true;
        }
      }
    }
    return satisfied;
  }

  /**
   * Replace a periodic family <code>ConditionalExpression(a+b*C(1), C(1)∈Integers)</code> whose
   * members are not all real by its only real member, or drop it if it has none:
   * <code>Sinh(x)==0</code> gives <code>2*I*Pi*C(1)</code>, of which <code>C(1)==0</code> is real.
   *
   * @param list a list of solutions, or a list of rules
   * @return the changed list or {@link F#NIL} if no family was changed
   */
  @AllowNIL
  private static IAST realMembers(IAST list, EvalEngine engine) {
    return mapRules(list, rule -> {
      if (!rule.second().isConditionalExpression() || isRealValue(rule.second())) {
        return F.NIL;
      }
      IExpr member = realMember(rule.second(), engine);
      return member.isPresent() && !member.isFalse() ? F.Rule(rule.first(), member) : member;
    });
  }

  /**
   * Map the rules of every solution: the function returns a new rule, {@link S#False} to drop the
   * solution, or {@link F#NIL} to keep the rule.
   *
   * @return {@link F#NIL} if no rule was changed
   */
  @AllowNIL
  private static IAST mapRules(IAST list, java.util.function.Function<IExpr, IExpr> function) {
    if (!list.isListOfLists()) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(list.argSize());
    boolean changed = false;
    for (IExpr solution : list) {
      IAST rules = (IAST) solution;
      IASTMutable newRules = rules.copy();
      boolean drop = false;
      for (int i = 1; i < rules.size(); i++) {
        IExpr rule = rules.get(i);
        if (!rule.isRuleAST()) {
          continue;
        }
        IExpr newRule = function.apply(rule);
        if (newRule.isNIL()) {
          continue;
        }
        changed = true;
        if (newRule.isFalse()) {
          drop = true;
          break;
        }
        newRules.set(i, newRule);
      }
      if (!drop) {
        result.append(newRules);
      }
    }
    return changed ? result : F.NIL;
  }

  /**
   * The values with parameters of real solutions, with the condition under which they are real:
   * the parameters are real, so <code>x->a^2</code> and <code>x->2/a</code> stay, and
   * <code>x->Sqrt(a)</code> becomes <code>x->ConditionalExpression(Sqrt(a), a&gt;=0)</code>. A
   * solution whose value is real for no real parameter, or for single values of the parameters
   * only like <code>x->I*a</code>, is dropped. The real member of a family
   * <code>Log(a)+2*I*Pi*C(1)</code> is <code>Log(a)</code> for <code>a&gt;0</code>.
   *
   * @param conditioned collects the new rules, which aren't checked for a complex value again
   * @param variables the variables to solve for: a value which is real for single values of one of
   *        them stays with its condition, see {@link #withRealPoints}
   * @return {@link F#NIL} if no value has parameters
   */
  @AllowNIL
  private static IAST parametricRealValues(IAST list, Set<IExpr> conditioned, IAST variables,
      EvalEngine engine) {
    IAST result = mapRules(list, rule -> {
      IExpr value = rule.second();
      if (isRealValue(value)) {
        if (value.isConditionalExpression() && value.isFree(x -> x.isAST(S.C, 2), true)) {
          // the condition of the solution itself, with real parameters: Log(x)==a has the
          // solution E^a for -Pi<Im(a)<=Pi
          IAST parameters = parametersOf(value);
          if (parameters.argSize() > 0) {
            IExpr refined = engine.evaluate(
                F.Refine(value.second(), parameters.map(S.And, p -> F.Element(p, S.Reals))));
            if (refined.isFalse()) {
              return S.False;
            }
            if (refined.isTrue() || (!refined.equals(value.second())
                && refined.isFree(x -> x.isAST(S.Re, 2) || x.isAST(S.Im, 2), true))) {
              IExpr newRule = F.Rule(rule.first(), refined.isTrue() ? value.first()
                  : F.ConditionalExpression(value.first(), refined));
              conditioned.add(newRule);
              return newRule;
            }
          }
        }
        return F.NIL;
      }
      IExpr given = S.True;
      if (value.isConditionalExpression()) {
        IExpr candidate = realFamilyCandidate(value, engine);
        if (candidate.isPresent()) {
          value = candidate;
        } else if (value.second().has(x -> x.isAST(S.C, 2), true)) {
          return realPeriodFamily((IAST) rule, conditioned, engine);
        } else {
          given = value.second();
          value = value.first();
        }
      }
      IAST parameters = parametersOf(value);
      if (parameters.isEmpty()) {
        return F.NIL;
      }
      final boolean isParametric = !parameters.exists(p -> variables.contains(p));
      if (isParametric && isNonZero(imaginaryPolynomial(value, parameters, engine))) {
        return S.False;
      }
      IExpr condition = realCondition(value, parameters, engine);
      if (isParametric && condition.isAST(S.Equal, 3)) {
        // real for single values of the parameters only
        return S.False;
      }
      if (!given.isTrue() && !condition.isFalse()) {
        // the condition of the solution itself, with real parameters
        condition = engine.evaluate(F.Refine(F.And(given, condition),
            parameters.map(S.And, p -> F.Element(p, S.Reals))));
      }
      if (condition.isFalse()) {
        return S.False;
      }
      value = realBranchForm(value, engine);
      IExpr newRule = F.Rule(rule.first(),
          condition.isTrue() ? value : F.ConditionalExpression(value, condition));
      conditioned.add(newRule);
      return newRule;
    });
    return result.isPresent()
        ? withRealOddRoots(withoutPointSolutions(result, engine), conditioned, engine)
        : F.NIL;
  }

  /**
   * The rule <code>x->ConditionalExpression(a+b*C(k), C(k)&isin;Integers)</code> of a family with
   * a real period <code>b</code> and parameters in <code>a</code>: all its members are real where
   * <code>a</code> is, so the condition of <code>a</code> joins the family's condition.
   * <code>ArcSin(a)+2*Pi*C(1)</code> is real for <code>-1&lt;=a&lt;=1</code>.
   *
   * @return {@link F#NIL} if the family isn't of this kind, {@link S#False} if it is real for no
   *         real parameter
   */
  @AllowNIL
  private static IExpr realPeriodFamily(IAST rule, Set<IExpr> conditioned, EvalEngine engine) {
    IExpr family = rule.second();
    IExpr[] ab = familyCoefficients(family, engine);
    if (ab == null) {
      return realIntegerFamily(rule, conditioned, engine);
    }
    if (ab[1].isZero() || !ab[1].isRealResult()) {
      return F.NIL;
    }
    IAST parameters = parametersOf(ab[0]);
    if (parameters.isEmpty()) {
      return F.NIL;
    }
    IExpr condition = realCondition(ab[0], parameters, engine);
    if (condition.isFalse()) {
      return S.False;
    }
    if (condition.isAST(S.Element, 3)) {
      // a form whose condition isn't derived
      return F.NIL;
    }
    IExpr newRule = F.Rule(rule.first(), condition.isTrue() ? family
        : F.ConditionalExpression(family.first(), F.And(condition, family.second())));
    conditioned.add(newRule);
    return newRule;
  }

  /**
   * The rule <code>x->ConditionalExpression(f(C(k)), C(k)&isin;Integers)</code> of a family which
   * isn't linear in <code>C(k)</code> and has no other parameter, restricted to its real members:
   * <code>Sqrt(Pi/2+2*Pi*C(1))</code> is real for <code>C(1)&gt;=0</code>.
   *
   * @return {@link F#NIL} if the family isn't of this kind or the condition isn't found,
   *         {@link S#False} if no member is real
   */
  @AllowNIL
  private static IExpr realIntegerFamily(IAST rule, Set<IExpr> conditioned, EvalEngine engine) {
    IExpr family = rule.second();
    final IAST given = family.second().isAnd() ? (IAST) family.second() : F.And(family.second());
    IExpr condition = given.arg1();
    if (!condition.isAST(S.Element, 3) || !condition.first().isAST(S.C, 2)
        || condition.second() != S.Integers || !parametersOf(family.first()).isEmpty()) {
      return F.NIL;
    }
    List<IExpr> relations = new ArrayList<IExpr>();
    int found = realConditions(family.first(), relations);
    if (found == 0) {
      return S.False;
    }
    if (found < 0 || relations.isEmpty()) {
      return F.NIL;
    }
    IExpr c = condition.first();
    // the other conditions of the parameter
    final List<IExpr> excluded = new ArrayList<IExpr>();
    for (int i = 2; i < given.size(); i++) {
      final IExpr other = given.get(i);
      if (!other.isFree(x -> x.isAST(S.C, 2) && !x.equals(c), true)) {
        return F.NIL;
      }
      if (other.isAST(S.Unequal, 3) && other.first().equals(c) && other.second().isInteger()) {
        excluded.add(other.second());
      } else {
        relations.add(other);
      }
    }
    ISymbol k = F.Dummy("k");
    IExpr conjunction =
        F.subst(F.And(relations.toArray(new IExpr[0])), x -> x.equals(c) ? k : F.NIL);
    IExpr reduced = TimeLimits.evaluateOrNil(F.Reduce(conjunction, k, S.Integers), 2000L);
    if (reduced.isFalse()) {
      return S.False;
    }
    if (reduced.isNIL() || !reduced.isFree(S.Reduce, true) || reduced.isTrue()) {
      return F.NIL;
    }
    if (reduced.isAnd()) {
      reduced = ((IAST) reduced).select(x -> !x.isAST(S.Element, 3)).oneIdentity1();
    } else if (reduced.isAST(S.Element, 3)) {
      return F.NIL;
    }
    for (IExpr n : excluded) {
      final boolean below = reduced.isAST(S.LessEqual, 3) && reduced.first() == k;
      if ((below || reduced.isAST(S.GreaterEqual, 3) && reduced.first() == k)
          && reduced.second().equals(n)) {
        // C(1)<=0 without 0
        reduced = ((IAST) reduced).setAtCopy(2, below ? n.dec() : n.inc());
      } else if (!engine.evalQuiet(F.subst(reduced, k, n)).isFalse()) {
        reduced = F.And(reduced, F.Unequal(k, n));
      }
    }
    reduced = F.subst(reduced, x -> x.equals(k) ? c : F.NIL);
    IExpr newRule = F.Rule(rule.first(), F.ConditionalExpression(family.first(),
        engine.evaluate(F.And(condition, reduced))));
    conditioned.add(newRule);
    return newRule;
  }

  /**
   * The factors <code>{c, b^r, rest}</code> of a product with a numeric <code>c</code> and one
   * root <code>b^r</code> of a non numeric <code>b</code> with a rational non-integer
   * <code>r</code>.
   *
   * @return <code>null</code> if the product has no such root or more than one
   */
  private static IExpr[] rootFactors(IAST times) {
    IExpr c = F.C1;
    IExpr root = null;
    IASTAppendable rest = F.TimesAlloc(times.argSize());
    for (IExpr factor : times) {
      if (factor.isNumericFunction()) {
        c = F.Times(c, factor);
      } else if (factor.isPower() && factor.exponent().isRational()
          && !factor.exponent().isInteger() && !factor.base().isNumericFunction()) {
        if (root != null) {
          return null;
        }
        root = factor;
      } else {
        rest.append(factor);
      }
    }
    return root == null ? null : new IExpr[] {c, root, rest};
  }

  /**
   * The argument of a number divided by <code>Pi</code>, up to a multiple of 2: the sum of the
   * arguments of its factors, <code>(-1)^q</code> has <code>q</code>.
   *
   * @return a rational number, or an expression which isn't rational if the argument isn't found
   */
  private static IExpr argOverPi(IExpr c, EvalEngine engine) {
    c = engine.evalQuiet(c);
    if (c.isTimes()) {
      IRational sum = F.C0;
      for (IExpr factor : (IAST) c) {
        IExpr t = argOverPi(factor, engine);
        if (!t.isRational()) {
          return t;
        }
        sum = sum.add((IRational) t);
      }
      return sum;
    }
    if (c.isPower() && c.base().isMinusOne() && c.exponent().isRational()) {
      return c.exponent();
    }
    return engine.evalQuiet(F.Divide(F.Arg(c), S.Pi));
  }

  /**
   * A real value <code>c*b^r</code> which needs <code>b&lt;=0</code> as
   * <code>c*(-1)^r*(-b)^r</code> with a real coefficient: <code>I*Sqrt(1-a)</code> is
   * <code>-Sqrt(-1+a)</code> for <code>a&gt;=1</code>.
   */
  private static IExpr realBranchForm(IExpr value, EvalEngine engine) {
    IExpr result = value.replaceAll(x -> {
      if (!x.isTimes()) {
        return F.NIL;
      }
      IExpr[] factors = rootFactors((IAST) x);
      if (factors == null) {
        return F.NIL;
      }
      IExpr t = argOverPi(factors[0], engine);
      IExpr exponent = factors[1].exponent();
      if (!t.isRational() || t.isInteger() || !((IRational) t).add((IRational) exponent).isInteger()) {
        return F.NIL;
      }
      IExpr coefficient = engine.evalQuiet(F.Times(factors[0], F.Power(F.CN1, exponent)));
      if (!coefficient.isRealResult()) {
        return F.NIL;
      }
      IASTAppendable rest = (IASTAppendable) factors[2];
      rest.append(coefficient);
      rest.append(F.Power(F.Negate(factors[1].base()), exponent));
      return rest;
    });
    return result.isPresent() ? engine.evaluate(result) : value;
  }

  /**
   * Replace <code>Abs(u)</code>, the only absolute value in <code>expr</code> which depends on
   * <code>x</code>, by <code>t</code>.
   *
   * @param absolute its first element is set to <code>Abs(u)</code>
   * @return {@link F#NIL} if there is no such <code>Abs(u)</code> or <code>x</code> occurs outside
   *         of it
   */
  private static @AllowNIL IExpr withoutAbs(IExpr expr, IExpr x, ISymbol t, IExpr[] absolute) {
    final IExpr inAbs = F.subst(expr, e -> {
      if (e.isAST(S.Abs, 2) && !e.isFree(x, true)
          && (absolute[0] == null || absolute[0].equals(e))) {
        absolute[0] = e;
        return t;
      }
      return F.NIL;
    });
    return absolute[0] != null && inAbs.isFree(x, true) ? inAbs : F.NIL;
  }

  /**
   * The real solutions of <code>Abs(u) == v</code> for a value <code>v</code> with parameters:
   * <code>u == -v</code> and <code>u == v</code> under the condition <code>v &gt;= 0</code>.
   *
   * @return {@link F#NIL} if the equation has another form, or the sign of <code>v</code> is known
   */
  private static @AllowNIL IExpr realSolutionsOfAbs(IExpr equations, IExpr x,
      EvalEngine engine) {
    final IExpr equation = equations.isList1() ? equations.first() : equations;
    if (!equation.isEqual() || !x.isSymbol()) {
      return F.NIL;
    }
    final IExpr[] absolute = new IExpr[1];
    final ISymbol t = F.Dummy("t");
    final IExpr inAbs = withoutAbs(F.Subtract(equation.first(), equation.second()), x, t, absolute);
    if (inAbs.isNIL()) {
      return F.NIL;
    }
    final IExpr[] linear = engine.evaluate(F.Expand(inAbs)).linear(t);
    if (linear == null || linear[1].isZero() || !linear[1].isRational()) {
      return F.NIL;
    }
    final IExpr v = engine.evaluate(F.Expand(F.Divide(F.Negate(linear[0]), linear[1])));
    final IAST parameters = parametersOf(v);
    if (parameters.isEmpty() || !v.isPolynomial(parameters)
        || !v.isFree(e -> e.isComplex() || e.isComplexNumeric(), true)) {
      return F.NIL;
    }
    IExpr condition = TimeLimits.evaluateOrNil(
        F.Reduce(F.GreaterEqual(v, F.C0), parameters, S.Reals), 2000L);
    if (condition.isNIL() || !condition.isFreeAST(S.Reduce)) {
      condition = F.GreaterEqual(v, F.C0);
    }
    condition = engine.evaluate(F.Refine(condition));
    if (condition.isTrue()) {
      return F.NIL;
    }
    if (condition.isFalse()) {
      return F.CEmptyList;
    }
    final IExpr u = absolute[0].first();
    final IASTAppendable result = F.ListAlloc();
    for (IExpr value : new IExpr[] {F.Negate(v), v}) {
      final IExpr solutions = engine.evaluate(F.Solve(F.Equal(u, value), x, S.Reals));
      if (!solutions.isListOfLists() && !solutions.isEmptyList()) {
        return F.NIL;
      }
      for (IExpr solution : (IAST) solutions) {
        if (!solution.isList1() || !solution.first().isRuleAST()) {
          return F.NIL;
        }
        result.append(F.list(F.Rule(x, withCondition(solution.first().second(), condition))));
      }
    }
    return engine.evaluate(result);
  }

  /**
   * The solutions under the assumptions about the variable <code>x</code>: for <code>x&gt;0</code>
   * the solution <code>-c</code> with the condition <code>c&gt;=0</code> is left out, and
   * <code>c</code> gets the condition <code>c&gt;0</code>.
   *
   * @param assumptions the assumptions of the call, or {@link F#NIL}
   * @param solutions a list of solutions for <code>x</code>, or {@link F#NIL}
   * @return {@link F#NIL} if there are no <code>solutions</code>
   */
  private static @AllowNIL IExpr withAssumptionsOn(IExpr x, IExpr assumptions, IExpr solutions,
      EvalEngine engine) {
    if (solutions.isNIL() || !assumptions.isAST() || assumptions.isFree(x, true)) {
      return solutions;
    }
    // the solutions are real already
    final IAST aboutX = (assumptions.isAnd() || assumptions.isList() ? (IAST) assumptions
        : F.List(assumptions)).select(assumption -> !assumption.isFree(x, true)
            && !(assumption.isAST(S.Element, 3) && (assumption.second() == S.Reals
                || assumption.second() == S.Complexes)));
    if (aboutX.isEmpty()) {
      return solutions;
    }
    final IASTAppendable result = F.ListAlloc(solutions.argSize());
    for (IExpr solution : (IAST) solutions) {
      final IExpr conditional = solution.first().second();
      final boolean hasCondition = conditional.isConditionalExpression();
      final IExpr value = hasCondition ? conditional.first() : conditional;
      final IExpr condition = hasCondition ? conditional.second() : S.True;
      final IExpr assumed =
          F.subst(aboutX.isAST1() ? aboutX.arg1() : aboutX.setAtCopy(0, S.And), x, value);
      IExpr refined = value.isAST(S.Root) ? relationsOfRoot(value, x, aboutX, engine) : F.NIL;
      if (refined.isNIL()) {
        refined = engine.evalQuiet(F.Refine(assumed, condition));
      }
      if (refined.isFalse()) {
        continue;
      }
      if (refined.isTrue()) {
        result.append(solution);
        continue;
      }
      IExpr both = engine.evalQuiet(F.And(condition, refined));
      final IAST parameters = parametersOf(both);
      if (!parameters.isEmpty() && both.isFree(
          e -> e.isAST(S.Element) || e.isAST(S.NotElement) || e.isAST(S.Root), true)) {
        final IExpr reduced =
            TimeLimits.evaluateOrNil(F.Quiet(F.Reduce(both, parameters, S.Reals)), 2000L);
        if (reduced.isPresent() && reduced.isFreeAST(S.Reduce)) {
          both = engine.evalQuiet(F.Refine(reduced));
        }
      }
      if (!both.isFalse()) {
        result.append(F.list(F.Rule(x, withCondition(value, both))));
      }
    }
    return result;
  }

  /** <code>value</code> with one more condition. */
  private static IExpr withCondition(IExpr value, IExpr condition) {
    return condition.isTrue() ? value
        : value.isConditionalExpression()
            ? F.ConditionalExpression(value.first(), F.And(condition, value.second()))
            : F.ConditionalExpression(value, condition);
  }

  /** The largest degree of a polynomial in {@link #realRootsWithParameters}. */
  private static final int MAX_PARAMETRIC_DEGREE = 12;

  /**
   * The real roots of a polynomial with real parameters which has no real form in radicals, like
   * <code>x^3-3*x+c</code>, as <code>Root(f, k)</code>, where the real roots are the first ones in
   * ascending order. The <code>k</code>-th one is real where the polynomial has at least
   * <code>k</code> real roots: for a cubic this is the sign of the discriminant, and for one
   * parameter the number is constant between the real zeros of the discriminant.
   *
   * @return {@link F#NIL} if the polynomial has another form
   */
  private static @AllowNIL IExpr realRootsWithParameters(IExpr term, IExpr x, EvalEngine engine) {
    if (!x.isSymbol() || !term.isFree(e -> e.isInexactNumber() || e.isComplex(), true)) {
      return F.NIL;
    }
    final IExpr polynomial = engine.evaluate(F.Expand(term, x));
    final IAST parameters = new VariablesSet(polynomial).getVarList().select(v -> !v.equals(x));
    if (parameters.isEmpty() || !polynomial.isPlus() || !parameters.forAll(IExpr::isSymbol)
        || !polynomial.isPolynomial(parameters.appendClone(x))) {
      return F.NIL;
    }
    final IExpr powers = engine.evaluate(F.Exponent(polynomial, x, S.List));
    if (!powers.isList()) {
      return F.NIL;
    }
    int degree = 0;
    int step = 0;
    for (IExpr power : (IAST) powers) {
      final int k = power.toIntDefault();
      if (k < 0 || k > MAX_PARAMETRIC_DEGREE) {
        return F.NIL;
      }
      degree = Math.max(degree, k);
      step = ArithmeticUtils.gcd(step, k);
    }
    if (degree < 3 || degree / step < 3) {
      // a quadratic in x^step, or a binomial
      return F.NIL;
    }
    if (!engine.evaluate(F.Coefficient(polynomial, x, F.ZZ(degree))).isRational()) {
      return F.NIL;
    }
    final IExpr factored = engine.evalQuiet(F.Factor(polynomial));
    if (factored.isTimes()) {
      return realRootsOfFactors((IAST) factored, x, engine);
    }
    final IExpr discriminant = engine.evalQuiet(F.Factor(F.Discriminant(polynomial, x)));
    if (discriminant.isZero() || !discriminant.isPolynomial(parameters)) {
      return F.NIL;
    }
    final IExpr[] conditions;
    if (parameters.argSize() == 1) {
      conditions = realRootConditions(polynomial, x, parameters.arg1(), discriminant, engine);
    } else if (degree == 3) {
      final IExpr isReal = engine.evaluate(F.GreaterEqual(discriminant, F.C0));
      conditions = new IExpr[] {S.True, isReal, isReal};
    } else {
      return F.NIL;
    }
    if (conditions == null) {
      return F.NIL;
    }
    final IAST function = F.Function(F.subst(polynomial, x, F.Slot1));
    final IASTAppendable result = F.ListAlloc(conditions.length);
    for (int k = 1; k <= conditions.length; k++) {
      final IExpr condition = engine.evaluate(F.Refine(conditions[k - 1]));
      if (!condition.isFalse()) {
        result.append(F.list(F.Rule(x,
            withCondition(F.binaryAST2(S.Root, function, F.ZZ(k)), condition))));
      }
    }
    return result;
  }

  /**
   * The real roots of a product with a factor for {@link #realRootsWithParameters}: the union of
   * the real roots of the factors.
   *
   * @return {@link F#NIL} if there is no such factor, or the roots of another one aren't found
   */
  private static @AllowNIL IExpr realRootsOfFactors(IAST product, IExpr x, EvalEngine engine) {
    final IASTAppendable others = F.ListAlloc(product.argSize());
    final IASTAppendable result = F.ListAlloc();
    for (IExpr factor : product) {
      final IExpr base = factor.isPower() ? factor.base() : factor;
      if (base.isFree(x)) {
        if (!base.isRational()) {
          return F.NIL;
        }
        continue;
      }
      final IExpr roots = realRootsWithParameters(base, x, engine);
      if (roots.isPresent()) {
        result.appendArgs((IAST) roots);
      } else {
        others.append(base);
      }
    }
    if (result.isEmpty()) {
      return F.NIL;
    }
    final IASTAppendable all = F.ListAlloc();
    for (IExpr factor : others) {
      final IExpr roots = engine.evalQuiet(F.Solve(F.Equal(factor, F.C0), x, S.Reals));
      if (!roots.isListOfLists() && !roots.isEmptyList()) {
        return F.NIL;
      }
      all.appendArgs((IAST) roots);
    }
    all.appendArgs(result);
    return all;
  }

  /**
   * The conditions on the parameter <code>p</code> under which the polynomial in <code>x</code>
   * has at least <code>1, 2, ...</code> real roots. A double root at a zero of the discriminant
   * counts twice, so the intervals between the zeros are closed.
   *
   * @return <code>null</code> if the zeros of the discriminant or the numbers aren't found
   */
  private static IExpr[] realRootConditions(IExpr polynomial, IExpr x, IExpr p,
      IExpr discriminant, EvalEngine engine) {
    final IAST zeros = discriminant.isFree(p) ? F.CEmptyList
        : RootsFunctions.realRootsExact(discriminant, p, engine);
    if (zeros.isNIL()) {
      return null;
    }
    final int size = zeros.argSize();
    final IExpr[] points = pointsBetween(zeros, engine);
    if (points == null) {
      return null;
    }
    final int[] count = new int[size + 1];
    int most = 0;
    for (int i = 0; i <= size; i++) {
      count[i] = engine.evaluate(F.binaryAST2(S.CountRoots, F.subst(polynomial, p, points[i]), x))
          .toIntDefault();
      if (count[i] < 0) {
        return null;
      }
      most = Math.max(most, count[i]);
    }
    final IExpr[] conditions = new IExpr[most];
    for (int k = 1; k <= most; k++) {
      final IASTAppendable intervals = F.ast(S.Or, size + 1);
      for (int i = 0; i <= size; i++) {
        if (count[i] < k) {
          continue;
        }
        int j = i;
        while (j < size && count[j + 1] >= k) {
          j++;
        }
        final IExpr from = i == 0 ? F.NIL : zeros.get(i);
        final IExpr to = j == size ? F.NIL : zeros.get(j + 1);
        intervals.append(from.isNIL() ? to.isNIL() ? S.True : F.LessEqual(p, to)
            : to.isNIL() ? F.GreaterEqual(p, from) : F.LessEqual(from, p, to));
        i = j;
      }
      conditions[k - 1] = engine.evaluate(intervals);
    }
    return conditions;
  }

  /**
   * A rational number below, between and above the numbers <code>zeros</code>.
   *
   * @return <code>null</code> if they aren't in ascending order
   */
  private static IExpr[] pointsBetween(IAST zeros, EvalEngine engine) {
    final int size = zeros.argSize();
    final double[] at = new double[size];
    for (int i = 0; i < size; i++) {
      at[i] = zeros.get(i + 1).evalf();
      if (!Double.isFinite(at[i]) || i > 0 && !(at[i] > at[i - 1])) {
        return null;
      }
    }
    final IExpr[] points = new IExpr[size + 1];
    for (int i = 0; i <= size; i++) {
      final double inside = size == 0 ? 1.0
          : i == 0 ? at[0] - 1.0 : i == size ? at[size - 1] + 1.0 : 0.5 * (at[i - 1] + at[i]);
      points[i] = engine.evaluate(F.Rationalize(F.num(inside), F.C0));
    }
    return points;
  }

  /**
   * Decide relations like <code>x&gt;0</code> for a root of {@link #realRootsWithParameters} with
   * one parameter <code>p</code>. If the polynomial is not zero at the bound for any <code>p</code>,
   * no root crosses it, and one value of <code>p</code> decides for each interval between the
   * zeros of the discriminant: the first real root of <code>x^5-p*x+1</code> is negative for every
   * <code>p</code>.
   *
   * @return <code>True</code> or <code>False</code> if the relations are the same for all
   *         <code>p</code> which have this root, else {@link F#NIL}
   */
  private static @AllowNIL IExpr relationsOfRoot(IExpr root, IExpr x, IAST relations,
      EvalEngine engine) {
    final IAST parameters = parametersOf(root);
    final int k = root.second().toIntDefault();
    if (parameters.argSize() != 1 || k < 1 || !root.first().isAST(S.Function, 2)) {
      return F.NIL;
    }
    final IExpr p = parameters.arg1();
    final IExpr polynomial = F.subst(root.first().first(), F.Slot1, x);
    for (IExpr relation : relations) {
      if (!relation.isAST(S.Less) && !relation.isAST(S.LessEqual) && !relation.isAST(S.Greater)
          && !relation.isAST(S.GreaterEqual)) {
        return F.NIL;
      }
      for (IExpr bound : (IAST) relation) {
        if (bound.equals(x)) {
          continue;
        }
        if (!bound.isRational()) {
          return F.NIL;
        }
        final IExpr atBound = engine.evaluate(F.Expand(F.subst(polynomial, x, bound)));
        if (atBound.isZero() || !atBound.isFree(p)
            && !RootsFunctions.realRootsExact(atBound, p, engine).isEmptyList()) {
          return F.NIL;
        }
      }
    }
    final IExpr discriminant = engine.evalQuiet(F.Factor(F.Discriminant(polynomial, x)));
    final IAST zeros = discriminant.isFree(p) ? F.CEmptyList
        : RootsFunctions.realRootsExact(discriminant, p, engine);
    final IExpr[] points = zeros.isNIL() ? null : pointsBetween(zeros, engine);
    if (points == null) {
      return F.NIL;
    }
    IExpr decided = F.NIL;
    for (IExpr point : points) {
      final IAST roots =
          RootsFunctions.realRootsExact(F.subst(polynomial, p, point), x, engine);
      if (roots.isNIL()) {
        return F.NIL;
      }
      if (roots.argSize() < k) {
        continue;
      }
      final IExpr value = engine.evalQuiet(F.N(roots.get(k)));
      final IExpr holds = engine.evalQuiet(F.subst(relations.setAtCopy(0, S.And), x, value));
      if (!holds.isTrue() && !holds.isFalse() || decided.isPresent() && !decided.equals(holds)) {
        return F.NIL;
      }
      decided = holds;
    }
    return decided;
  }

  /**
   * Merge the two real branches of an odd root into the real root <code>Surd</code>:
   * <code>x^3==a</code> has the roots <code>a^(1/3)</code> for <code>a&gt;=0</code> and
   * <code>-(-a)^(1/3)</code> for <code>a&lt;=0</code>, which are <code>Surd(a,3)</code>.
   */
  private static IAST withRealOddRoots(IAST solutions, Set<IExpr> conditioned,
      EvalEngine engine) {
    for (int i = 1; i < solutions.size(); i++) {
      IExpr first = conditionalRule(solutions.get(i));
      if (first == null) {
        continue;
      }
      IExpr value = first.second().first();
      IExpr[] root = {null};
      value.isFree(x -> {
        if (x.isPower() && x.exponent().isFraction() && !x.base().isNumericFunction()
            && !((IFraction) x.exponent()).denominator().isEven()) {
          root[0] = x;
          return true;
        }
        return false;
      }, true);
      if (root[0] == null) {
        continue;
      }
      IExpr base = root[0].base();
      IFraction exponent = (IFraction) root[0].exponent();
      IExpr odd = exponent.numerator().isOdd() ? F.CN1 : F.C1;
      IExpr otherBranch = engine.evalQuiet(F.subst(value, root[0],
          F.Times(odd, F.Power(F.Negate(base), exponent))));
      for (int j = 1; j < solutions.size(); j++) {
        IExpr second = conditionalRule(solutions.get(j));
        if (j == i || second == null || !second.first().equals(first.first())
            || !engine.evalQuiet(second.second().first()).equals(otherBranch)) {
          continue;
        }
        IExpr condition = F.Or(F.And(first.second().second(), F.GreaterEqual(base, F.C0)),
            F.And(second.second().second(), F.LessEqual(base, F.C0)));
        IAST parameters = parametersOf(value);
        IExpr reduced =
            TimeLimits.evaluateOrNil(F.Reduce(condition, parameters, S.Reals), 2000L);
        if (reduced.isNIL() || reduced.has(x -> x.isAST(S.Reduce), true)) {
          continue;
        }
        IExpr surd = engine.evaluate(F.subst(value, root[0],
            F.Power(F.Surd(base, exponent.denominator()), exponent.numerator())));
        IExpr newRule =
            F.Rule(first.first(), reduced.isTrue() ? surd : F.ConditionalExpression(surd, reduced));
        conditioned.add(newRule);
        IASTAppendable result = F.ListAlloc(solutions.argSize() - 1);
        for (int k = 1; k < solutions.size(); k++) {
          if (k == i) {
            result.append(F.list(newRule));
          } else if (k != j) {
            result.append(solutions.get(k));
          }
        }
        return withRealOddRoots(result, conditioned, engine);
      }
    }
    return solutions;
  }

  /** The rule of a solution with one rule whose value is conditional, or <code>null</code>. */
  private static IExpr conditionalRule(IExpr solution) {
    if (solution.isList() && solution.argSize() == 1 && solution.first().isRuleAST()
        && solution.first().second().isConditionalExpression()) {
      return solution.first();
    }
    return null;
  }

  /**
   * Drop a solution which is real only at one value of a parameter, if another solution has the
   * same values there: <code>x^3==a</code> has the root <code>-(-1)^(1/3)*a^(1/3)</code> for
   * <code>a==0</code> only, where it is the root <code>a^(1/3)</code> for <code>a&gt;=0</code>.
   */
  private static IAST withoutPointSolutions(IAST solutions, EvalEngine engine) {
    IASTAppendable result = F.ListAlloc(solutions.argSize());
    for (int i = 1; i < solutions.size(); i++) {
      IAST rules = (IAST) solutions.get(i);
      IExpr point = pointCondition(rules);
      boolean covered = false;
      if (point != null) {
        IAST at = F.list(F.Rule(point.first(), point.second()));
        IExpr values = engine.evalQuiet(F.subst(valuesOf(rules), at));
        for (int j = 1; j < solutions.size() && !covered; j++) {
          if (j == i) {
            continue;
          }
          IAST other = (IAST) solutions.get(j);
          if (pointCondition(other) != null) {
            continue;
          }
          IExpr otherValues = engine.evalQuiet(F.subst(valuesOf(other), at));
          IExpr holds = engine.evalQuiet(F.subst(conditionsOf(other), at));
          covered = holds.isTrue() && values.equals(otherValues);
        }
      }
      if (!covered && !result.contains(rules)) {
        result.append(rules);
      }
    }
    return result;
  }

  /** The common condition <code>p == v</code> of the conditional values, or <code>null</code>. */
  private static IExpr pointCondition(IAST rules) {
    IExpr point = null;
    for (IExpr rule : rules) {
      if (rule.isRuleAST() && rule.second().isConditionalExpression()) {
        IExpr condition = rule.second().second();
        if (!condition.isAST(S.Equal, 3) || !condition.first().isSymbol()
            || (point != null && !point.equals(condition))) {
          return null;
        }
        point = condition;
      }
    }
    return point;
  }

  private static IAST valuesOf(IAST rules) {
    return rules.map(S.List, rule -> rule.isRuleAST() && rule.second().isConditionalExpression()
        ? rule.second().first()
        : rule.isRuleAST() ? rule.second() : rule);
  }

  private static IExpr conditionsOf(IAST rules) {
    IASTAppendable and = F.And();
    for (IExpr rule : rules) {
      if (rule.isRuleAST() && rule.second().isConditionalExpression()) {
        and.append(rule.second().second());
      }
    }
    return and.oneIdentity(S.True);
  }

  /**
   * The member <code>a</code> of the family <code>ConditionalExpression(a+b*C(k), C(k)&isin;Integers)</code>
   * with a nonzero imaginary number <code>b</code>: for real parameters it is the only member which
   * can be real.
   */
  @AllowNIL
  private static IExpr realFamilyCandidate(IExpr family, EvalEngine engine) {
    IExpr[] ab = familyCoefficients(family, engine);
    if (ab == null || !ab[1].isNumericFunction(true) || ab[1].isZero()
        || !engine.evalQuiet(F.Re(ab[1])).isZero()) {
      return F.NIL;
    }
    IExpr a = ab[0];
    if (a.isPlus()) {
      // a numeric imaginary part of a is cancelled by the member with C(k)==-Im(a)/Im(b), if
      // that is an integer: 2*I*Pi+Log(a)+2*I*Pi*C(1) has the member Log(a)
      IExpr constant = ((IAST) a).select(arg -> arg.isNumericFunction(true)).oneIdentity0();
      IExpr shift = engine.evalQuiet(F.Divide(F.Im(constant), F.Im(ab[1])));
      if (shift.isInteger() && !shift.isZero()) {
        a = engine.evalQuiet(F.Subtract(a, F.Times(shift, ab[1])));
      }
    }
    return a;
  }

  /**
   * Remove the numeric solutions which do not solve the equation as it was given. Squaring out a
   * root of the variable, as in <code>2*x == Sqrt(1+x^2)</code>, adds the roots of
   * <code>-2*x == Sqrt(1+x^2)</code>; such a root leaves a residual far from 0 in the original
   * equation.
   */
  private static IExpr withoutExtraneousRoots(IExpr solutions, IExpr equation, IExpr x,
      EvalEngine engine) {
    if (!solutions.isListOfLists() || !equation.isEqual() || !equation.isAST2()) {
      return solutions;
    }
    IExpr difference = F.Subtract(equation.first(), equation.second());
    if (difference.isFree(e -> ((e.isPower() && !e.exponent().isInteger())
        || isInverseFunctionWithRange(e)) && !e.isFree(x, true), true)) {
      return solutions;
    }
    IASTAppendable result = F.ListAlloc(solutions.size());
    for (IExpr solution : (IAST) solutions) {
      if (solution.isList1() && solution.first().isRuleAST()
          && solution.first().first().equals(x) && isExtraneousRoot(equation, difference, x,
              solution.first().second(), engine)) {
        continue;
      }
      result.append(solution);
    }
    return result;
  }

  /**
   * Test if <code>expr</code> is a call of an inverse function whose values cover a strip of the
   * complex plane only: <code>ArcCosh(z) == -2</code> has no solution, although the inverse
   * <code>Cosh(-2)</code> exists.
   */
  private static boolean isInverseFunctionWithRange(IExpr expr) {
    return expr.isAST1() && expr.isFunctionID(ID.ArcSin, ID.ArcCos, ID.ArcTan, ID.ArcCot,
        ID.ArcSec, ID.ArcCsc, ID.ArcSinh, ID.ArcCosh, ID.ArcTanh, ID.ArcCoth, ID.ArcSech,
        ID.ArcCsch, ID.ArcSinDegrees, ID.ArcCosDegrees, ID.ArcTanDegrees, ID.ArcCotDegrees,
        ID.ArcSecDegrees, ID.ArcCscDegrees, ID.Log);
  }

  /** Test if the numeric <code>value</code> leaves a residual clearly not 0 in the equation. */
  private static boolean isExtraneousRoot(IExpr equation, IExpr difference, IExpr x, IExpr value,
      EvalEngine engine) {
    if (!value.isNumericFunction(true)) {
      return false;
    }
    // N with 30 digits sets the digits printed
    final int figures = engine.getSignificantFigures();
    try {
      IExpr residual = engine.evalQuiet(F.N(F.subst(difference, x, value), F.ZZ(30)));
      IExpr scale = engine.evalQuiet(F.N(F.Plus(F.C1, F.Abs(F.subst(equation.first(), x, value)),
          F.Abs(F.subst(equation.second(), x, value))), F.ZZ(30)));
      if (!residual.isNumber() || !scale.isReal()) {
        return false;
      }
      double size = ((INumber) residual).complexNumValue().dabs();
      return Double.isFinite(size) && size > residualTolerance(difference, x, value, engine)
          * scale.evalf();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    } finally {
      engine.setSignificantFigures(figures);
    }
  }

  /**
   * The relative residual which an exact root is allowed to leave: an exact equation and value are
   * evaluated with 30 digits, an inexact one has the accuracy of half of its precision.
   */
  private static double residualTolerance(IExpr difference, IExpr x, IExpr value,
      EvalEngine engine) {
    IExpr precision = engine.evalQuiet(F.unaryAST1(S.Precision, F.List(difference, value)));
    if (precision.isInfinity()) {
      return 1.0e-20;
    }
    if (precision.isReal()) {
      return Math.max(1.0e-20, Math.pow(10.0, -precision.evalf() / 2.0));
    }
    // machine precision
    return 1.0e-6;
  }

  /**
   * The families <code>ConditionalExpression(a+b*C(k), C(k)&isin;Integers)</code> of solutions of
   * <code>equation</code> without the members at which a denominator of the equation vanishes:
   * <code>(x-3)*Sin(x)/x==0</code> has the family <code>2*Pi*C(1)</code> with
   * <code>C(1)!=0</code>.
   */
  private static IExpr withoutSingularMembers(IExpr solutions, IExpr equation, IExpr x,
      EvalEngine engine) {
    if (!solutions.isListOfLists() || !x.isSymbol()
        || !solutions.has(e -> e.isAST(S.C, 2), true)) {
      return solutions;
    }
    IExpr denominator = engine.evalQuiet(
        F.Denominator(F.Together(F.Subtract(equation.first(), equation.second()))));
    if (denominator.isFree(x)) {
      return solutions;
    }
    // the poles of a periodic denominator, like 1+Cos(y), come as families
    IExpr singular = denominator.isPolynomial(x)
        ? engine.evalQuiet(F.Solve(F.Equal(denominator, F.C0), x))
        : TimeLimits.callOrNil(engine,
            () -> engine.evalQuiet(F.Solve(F.Equal(denominator, F.C0), x)), 2000L);
    if (!singular.isListOfLists()) {
      return solutions;
    }
    IASTAppendable result = ((IAST) solutions).copyAppendable();
    for (int i = 1; i < result.size(); i++) {
      IExpr solution = result.get(i);
      if (!solution.isList1() || !solution.first().isRuleAST()
          || !solution.first().first().equals(x)
          || !solution.first().second().isConditionalExpression()) {
        continue;
      }
      IExpr family = solution.first().second();
      IExpr[] ab = familyCoefficients(family, engine);
      if (ab == null) {
        continue;
      }
      IExpr parameter = family.second().first();
      IASTAppendable condition = F.And();
      condition.append(family.second());
      boolean singularFamily = false;
      for (IExpr point : (IAST) singular) {
        IExpr x0 = point.first().second();
        if (x0.isConditionalExpression()) {
          // a family of poles: a solution family with the same period and an offset by a multiple
          // of it is singular as a whole, like Pi+2*Pi*C(1) for Sin(y)/(1+Cos(y)) == 1
          IExpr[] pole = familyCoefficients(x0, engine);
          if (pole != null && engine.evalQuiet(F.Subtract(pole[1], ab[1])).isZero()
              && engine.evalQuiet(F.Divide(F.Subtract(pole[0], ab[0]), ab[1])).isInteger()) {
            singularFamily = true;
            break;
          }
          continue;
        }
        IExpr m = engine.evalQuiet(F.Divide(F.Subtract(x0, ab[0]), ab[1]));
        if (m.isInteger()) {
          condition.append(F.Unequal(parameter, m));
        }
      }
      if (singularFamily) {
        result.remove(i--);
        continue;
      }
      if (condition.argSize() > 1) {
        result.set(i, F.list(
            F.Rule(x, F.ConditionalExpression(family.first(), condition))));
      }
    }
    return result;
  }

  /**
   * The values <code>a</code> and <code>b</code> of the family
   * <code>ConditionalExpression(a+b*C(k), C(k)&isin;Integers)</code>.
   *
   * @return <code>null</code> if the family isn't linear in a single integer parameter
   */
  private static IExpr[] familyCoefficients(IExpr family, EvalEngine engine) {
    IExpr condition = family.second();
    if (!condition.isAST(S.Element, 3) || !condition.first().isAST(S.C, 2)
        || condition.second() != S.Integers) {
      return null;
    }
    IExpr c = condition.first();
    ISymbol k = F.Dummy("k");
    IExpr value = F.subst(family.first(), x -> x.equals(c) ? k : F.NIL);
    if (!value.isFree(S.C, true)) {
      return null;
    }
    IExpr a = engine.evalQuiet(F.subst(value, k, F.C0));
    IExpr b = engine.evalQuiet(F.D(value, k));
    if (!b.isFree(k)) {
      return null;
    }
    return new IExpr[] {a, b};
  }

  /**
   * The symbols of a value other than the integer parameters <code>C(k)</code> and the variables
   * which a function like {@link S#Sum} binds.
   */
  private static IAST parametersOf(IExpr value) {
    final Set<IExpr> free = new HashSet<IExpr>();
    free.add(value);
    for (IExpr x : Traversal.iterFreeArgs(value)) {
      free.add(x);
    }
    VariablesSet set = new VariablesSet(value);
    return (IAST) set.getVarList().select(v -> v.isSymbol() && free.contains(v));
  }

  /**
   * The imaginary part of <code>value</code> if it is a polynomial in the real parameters, as for
   * <code>I*a</code> or <code>-(-1)^(1/3)*a</code>.
   *
   * @return {@link F#NIL} if <code>value</code> has another form or no complex coefficient
   */
  @AllowNIL
  private static IExpr imaginaryPolynomial(IExpr value, IAST parameters, EvalEngine engine) {
    if (!value.isPolynomial(parameters) || value.isFree(e -> e.isComplex() || e.isComplexNumeric()
        || e.isPower() && e.base().isMinusOne() && e.exponent().isFraction(), true)) {
      return F.NIL;
    }
    final IExpr im = engine.evalQuiet(F.Expand(F.ComplexExpand(F.Im(value))));
    return im.isPolynomial(parameters) ? im : F.NIL;
  }

  private static boolean isNonZero(IExpr expr) {
    return expr.isPresent() && !expr.isZero();
  }

  /**
   * The real solutions with a value which is real at single points of a free variable only, taken
   * at these points: the system <code>x^2+y^2==0, z==x+1</code> has the solution
   * <code>y->I*x, z->1+x</code>, which is real for <code>x->0</code> only and gives
   * <code>x->0, y->0, z->1</code>.
   *
   * @param variables the variables to solve for
   * @return {@link F#NIL} if there is no such solution
   */
  @AllowNIL
  private static IAST withRealPoints(IAST solutions, IAST variables, EvalEngine engine) {
    if (variables.argSize() < 2 || !solutions.isListOfLists()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(solutions.argSize());
    final Set<IExpr> allPoints = new LinkedHashSet<IExpr>();
    boolean changed = false;
    for (IExpr solution : solutions) {
      final IAST points = realPointsOf((IAST) solution, variables, engine);
      if (points.isNIL()) {
        result.append(solution);
        continue;
      }
      changed = true;
      points.forEach(point -> {
        allPoints.add(point);
      });
    }
    if (!changed) {
      return F.NIL;
    }
    // the point x->0, y->0 of the solution y->(-1)^(1/3)*x lies on the solution y->-x, too
    final IAST others = result.copy();
    for (IExpr point : allPoints) {
      if (!others.exists(other -> ((IAST) other).forAll(rule -> rule.isRuleAST() && engine
          .evalQuiet(F.Subtract(F.subst(rule.first(), (IAST) point),
              F.subst(rule.second(), (IAST) point)))
          .isZero()))) {
        result.append(point);
      }
    }
    return result;
  }

  /** Whether the condition is an equation, or equations combined with And and Or. */
  private static boolean isPointCondition(IExpr condition) {
    return condition.isAST(S.Equal, 3) || (condition.isAnd() || condition.isOr())
        && ((IAST) condition).forAll(arg -> isPointCondition(arg));
  }

  /**
   * The list of the solutions which {@link #withRealPoints} puts in the place of
   * <code>rules</code>.
   *
   * @return {@link F#NIL} if <code>rules</code> stays as it is
   */
  @AllowNIL
  private static IAST realPointsOf(IAST rules, IAST variables, EvalEngine engine) {
    if (!rules.forAll(rule -> rule.isRuleAST())) {
      return F.NIL;
    }
    final IAST free = variables
        .select(v -> v.isSymbol() && !rules.exists(rule -> rule.first().equals(v)));
    for (IExpr rule : rules) {
      final IExpr value = rule.second();
      if (free.isEmpty() || value.isConditionalExpression()
          || !value.has(e -> free.contains(e), true)) {
        continue;
      }
      final IAST parameters = parametersOf(value);
      final IExpr im = imaginaryPolynomial(value, parameters, engine);
      final IExpr condition =
          isNonZero(im) ? F.Equal(im, F.C0) : realCondition(value, parameters, engine);
      final IAST unknowns = free.select(v -> !condition.isFree(v, true));
      if (!isPointCondition(condition) || unknowns.isEmpty()) {
        continue;
      }
      final IExpr points = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.Solve(condition, unknowns, S.Reals)), 2000L);
      if (!points.isListOfLists() && !points.isEmptyList()) {
        return F.NIL;
      }
      final IASTAppendable result = F.ListAlloc();
      for (IExpr point : (IAST) points) {
        final IAST all = atPoint(rules, (IAST) point, variables, engine);
        if (all.isNIL()) {
          // no solution at a pole of a value
          continue;
        }
        // another value may need another variable
        final IAST next = realPointsOf(all, variables, engine);
        if (next.isPresent()) {
          result.appendArgs(next);
        } else {
          result.append(all);
        }
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * The rules with the values at <code>point</code> and the rules of the point itself, in the
   * order of the variables.
   *
   * @return {@link F#NIL} if a value isn't defined there
   */
  @AllowNIL
  private static IAST atPoint(IAST rules, IAST point, IAST variables, EvalEngine engine) {
    final IASTAppendable result = F.ListAlloc(variables.argSize());
    for (IExpr variable : variables) {
      final int own = point.indexOf(rule -> rule.first().equals(variable));
      final int other = rules.indexOf(rule -> rule.first().equals(variable));
      if (own > 0) {
        result.append(point.get(own));
      } else if (other > 0) {
        final IExpr value = engine.evalQuiet(F.subst(rules.get(other).second(), point));
        if (!value.isSpecialsFree()) {
          return F.NIL;
        }
        result.append(F.Rule(variable, value));
      }
    }
    return result;
  }

  /**
   * The condition on the real parameters under which <code>value</code> is real: the reduced
   * inequalities, or {@link S#True}.
   *
   * @return {@link S#False} if the value is real for no real parameter; <code>value&isin;Reals</code>
   *         if the value has a form whose condition isn't derived
   */
  private static IExpr realCondition(IExpr value, IAST parameters, EvalEngine engine) {
    List<IExpr> relations = new ArrayList<IExpr>();
    int found = realConditions(value, relations);
    if (found < 0) {
      return F.Element(value, S.Reals);
    }
    if (found == 0) {
      return S.False;
    }
    IExpr reduced = S.True;
    if (!relations.isEmpty()) {
      IExpr conjunction = F.And(relations.toArray(new IExpr[0]));
      reduced = TimeLimits.evaluateOrNil(
          F.Reduce(conjunction, parameters, S.Reals), 2000L);
      if (reduced.isNIL() || reduced.isAST(S.Reduce)) {
        reduced = engine.evaluate(conjunction);
      }
      if (reduced.isFalse()) {
        return S.False;
      }
    }
    return engine.evaluate(reduced);
  }

  /**
   * The relation under which <code>c*b^r</code> is real, for a numeric <code>c</code>, a rational
   * non-integer <code>r</code> and real <code>b</code>: with <code>t = Arg(c)/Pi</code> it is real
   * for <code>b&gt;=0</code> if <code>t</code> is an integer, for <code>b&lt;=0</code> if
   * <code>t+r</code> is an integer, and else only at <code>b==0</code>. <code>I*Sqrt(1-a)</code>
   * is real for <code>1-a&lt;=0</code>.
   *
   * @return 1 if collected, 0 if never real, -1 if the product has another form
   */
  private static int rootProductConditions(IAST times, List<IExpr> relations) {
    IExpr[] factors = rootFactors(times);
    if (factors == null) {
      return -1;
    }
    IExpr c = factors[0];
    IExpr root = factors[1];
    IAST rest = (IAST) factors[2];
    IExpr t = argOverPi(c, EvalEngine.get());
    if (!t.isRational()) {
      return -1;
    }
    List<IExpr> collected = new ArrayList<IExpr>();
    for (IExpr factor : rest) {
      if (realConditions(factor, collected) <= 0) {
        return -1;
      }
    }
    IExpr base = root.base();
    IRational exponent = (IRational) root.exponent();
    if (realConditions(base, collected) <= 0) {
      return -1;
    }
    boolean nonnegative = t.isInteger();
    boolean nonpositive = ((IRational) t).add(exponent).isInteger();
    if (nonnegative && nonpositive) {
      if (exponent.isNegative()) {
        collected.add(F.Unequal(base, F.C0));
      }
    } else if (nonnegative) {
      collected.add(exponent.isNegative() ? F.Greater(base, F.C0) : F.GreaterEqual(base, F.C0));
    } else if (nonpositive) {
      collected.add(exponent.isNegative() ? F.Less(base, F.C0) : F.LessEqual(base, F.C0));
    } else if (exponent.isPositive()) {
      collected.add(F.Equal(base, F.C0));
    } else {
      return 0;
    }
    relations.addAll(collected);
    return 1;
  }

  /**
   * Collect the relations on real parameters under which <code>expr</code> is real.
   *
   * @return 1 if collected, 0 if the expression is never real, -1 if the form isn't handled
   */
  private static int realConditions(IExpr expr, List<IExpr> relations) {
    if (expr.isNumber()) {
      return expr.isRealResult() ? 1 : -1;
    }
    if (expr.isRealResult() || expr.isSymbol() || expr.isAST(S.C, 2)) {
      return 1;
    }
    if (expr.isPlus()) {
      // a numeric term with an imaginary part and terms which are real under conditions: the sum
      // is never real, I*Pi-ArcSinh(a)
      IExpr constant = ((IAST) expr).select(arg -> arg.isNumericFunction(true)).oneIdentity0();
      IExpr imaginary = EvalEngine.get().evalQuiet(F.Im(constant));
      if (imaginary.isNumericFunction(true) && !imaginary.isZero()
          && imaginary.isRealResult()) {
        List<IExpr> collected = new ArrayList<IExpr>();
        if (((IAST) expr).forAll(
            arg -> arg.isNumericFunction(true) || realConditions(arg, collected) > 0)) {
          return 0;
        }
      }
    }
    if (expr.isTimes()) {
      int found = rootProductConditions((IAST) expr, relations);
      if (found >= 0) {
        return found;
      }
    }
    if (expr.isPlus() || expr.isTimes()) {
      for (IExpr arg : (IAST) expr) {
        int found = realConditions(arg, relations);
        if (found <= 0) {
          return -1;
        }
      }
      return 1;
    }
    if (expr.isPower()) {
      IExpr base = expr.base();
      IExpr exponent = expr.exponent();
      if (base.isE()) {
        return realConditions(exponent, relations) > 0 ? 1 : -1;
      }
      if (realConditions(base, relations) <= 0) {
        return -1;
      }
      if (exponent.isInteger()) {
        // a pole at a value of the parameters is a generic exception, as without a domain
        return 1;
      }
      if (exponent.isRational()) {
        // the principal root of a negative number isn't real
        if (base.isNumber()) {
          return base.isNegative() ? 0 : 1;
        }
        relations.add(exponent.isNegative() ? F.Greater(base, F.C0)
            : F.GreaterEqual(base, F.C0));
        return 1;
      }
      return -1;
    }
    if (expr.isAST(S.Log, 2)) {
      if (realConditions(expr.first(), relations) <= 0) {
        return -1;
      }
      relations.add(F.Greater(expr.first(), F.C0));
      return 1;
    }
    if (expr.isAST(S.ArcSin, 2) || expr.isAST(S.ArcCos, 2)) {
      if (realConditions(expr.first(), relations) <= 0) {
        return -1;
      }
      relations.add(F.LessEqual(F.CN1, expr.first()));
      relations.add(F.LessEqual(expr.first(), F.C1));
      return 1;
    }
    if (expr.isAST(S.ArcCosh, 2)) {
      if (realConditions(expr.first(), relations) <= 0) {
        return -1;
      }
      relations.add(F.GreaterEqual(expr.first(), F.C1));
      return 1;
    }
    if (expr.isAST(S.ArcTanh, 2)) {
      if (realConditions(expr.first(), relations) <= 0) {
        return -1;
      }
      relations.add(F.Less(F.CN1, expr.first()));
      relations.add(F.Less(expr.first(), F.C1));
      return 1;
    }
    if (expr.isAST1() && (expr.isAST(S.ArcSinh, 2) || expr.isAST(S.ArcTan, 2))) {
      return realConditions(expr.first(), relations) > 0 ? 1 : -1;
    }
    if (expr.isAST1() && (expr.isAST(S.Abs, 2) || expr.isAST(S.Sin, 2) || expr.isAST(S.Cos, 2)
        || expr.isAST(S.ArcTan, 2) || expr.isAST(S.Sinh, 2) || expr.isAST(S.Cosh, 2)
        || expr.isAST(S.Tanh, 2) || expr.isAST(S.Exp, 2))) {
      return realConditions(expr.first(), relations) > 0 ? 1 : -1;
    }
    return -1;
  }

  /**
   * The value of a real variable: the real member of a family which isn't real, like
   * <code>3</code> of <code>3+(2*I*Pi*C(1))/Log(2)</code>.
   *
   * @return the real member, {@link S#False} if the family has none, or <code>value</code> itself
   */
  private static IExpr realFamilyMember(IExpr value, EvalEngine engine) {
    if (!value.isConditionalExpression()) {
      return value;
    }
    // a machine number family has imaginary parts like 1.0E-17*I, which don't make it non-real
    IExpr family =
        value.isFree(IExpr::isInexactNumber, true) ? value : engine.evaluate(F.Chop(value));
    if (!isRealValue(family)) {
      IExpr member = realMember(family, engine);
      if (member.isPresent()) {
        return member;
      }
    }
    return value;
  }

  /**
   * The real member of the family <code>ConditionalExpression(a+b*C(k), C(k)∈Integers)</code>:
   * <code>a+b*c</code> for the integer <code>c = -Im(a)/Im(b)</code>.
   *
   * @return the real member, {@link S#False} if there is none, or {@link F#NIL} if the family isn't
   *         linear in a single integer parameter
   */
  private static IExpr realMember(IExpr family, EvalEngine engine) {
    IExpr[] ab = familyCoefficients(family, engine);
    if (ab == null || !ab[0].isNumericFunction() || !ab[1].isNumericFunction()) {
      return F.NIL;
    }
    IExpr a = ab[0];
    IExpr b = ab[1];
    IExpr imA = engine.evalQuiet(F.Im(a));
    IExpr imB = engine.evalQuiet(F.Im(b));
    if (!imA.isNumericFunction() || !imB.isNumericFunction()) {
      return F.NIL;
    }
    if (imB.isZero()) {
      if (engine.evalQuiet(F.PossibleZeroQ(imA)).isTrue()) {
        // every member is real, but isn't written as a real number
        return F.NIL;
      }
      // every member has the imaginary part of a, which isn't zero
      return S.False;
    }
    IExpr integer = engine.evalQuiet(F.Negate(F.Divide(imA, imB)));
    if (!integer.isInteger()) {
      return S.False;
    }
    IExpr member = engine.evalQuiet(F.Plus(a, F.Times(b, integer)));
    IExpr rational = SolveUtils.exactRational(member, engine);
    if (rational.isPresent()) {
      return rational;
    }
    return member.isRealResult() ? member : S.False;
  }

  /** <code>C(1)∈Integers</code>, or a conjunction of those. */
  private static boolean isIntegerParameterCondition(IExpr condition) {
    if (condition.isAnd()) {
      return ((IAST) condition).forAll(Solve::isIntegerParameterCondition);
    }
    return condition.isAST(S.Element, 3) && condition.first().isAST(S.C, 2)
        && condition.second() == S.Integers;
  }

  private static boolean isPrime(IExpr listOfRules) {
    if (listOfRules.isListOfRules(false)) {
      return listOfRules.exists(x -> !x.second().isInteger() //
          || !x.second().isPositive() //
          || !((IInteger) x.second()).isProbablePrime());
    }
    return false;
  }

  /**
   * Check if some rule in the list has a value which isn't a rational number, i.e. whether the
   * solution has to be rejected for the {@link S#Rationals} domain. Integers and fractions are
   * rational; radicals like <code>Sqrt(2)</code> and complex values like <code>I</code> are not.
   *
   * @param listOfRules a list of rules <code>Rule(variable, value)</code>
   * @return <code>true</code> if the solution contains a non-rational value
   */
  private static boolean isNotRational(IExpr listOfRules) {
    if (listOfRules.isListOfRules(false)) {
      return listOfRules.exists(x -> !x.second().isRational());
    }
    return false;
  }


  /**
   * Drop a solution which repeats an earlier one and is a periodic family: the two branches of an
   * inverse function meet at <code>Sin(x) == 1</code>, where WMA gives the family
   * <code>Pi/2+2*Pi*C(1)</code> once. A repeated root like <code>x^2 == 0</code> stays repeated,
   * and so does, for <code>realOnly</code>, a family with non-real members: WMA gives
   * <code>{{x->0},{x->0}}</code> for <code>Solve(Cosh(x) == 1, x, Reals)</code>.
   */
  private static IAST distinctFamilies(IAST solutions, boolean realOnly) {
    java.util.Set<IExpr> seen = new java.util.HashSet<IExpr>();
    IASTAppendable result = F.ListAlloc(solutions.argSize());
    for (IExpr solution : solutions) {
      IAST rules = (IAST) solution;
      boolean family = rules.exists(r -> r.isRuleAST() && r.second().isConditionalExpression()
          && (!realOnly || isRealValue(r.second())));
      if (family && !seen.add(solution)) {
        continue;
      }
      result.append(solution);
    }
    return result.argSize() == solutions.argSize() ? solutions : result;
  }

  /** The time for the real solutions of a system with piecewise functions. */
  private static final long PIECEWISE_REDUCE_MILLIS = 5000L;

  /**
   * The real solutions of a system with a piecewise function of the variables, like
   * <code>Abs</code>, <code>Max</code>, <code>Min</code>, <code>Sign</code>, <code>UnitStep</code>,
   * <code>Clip</code>, <code>Floor</code>, <code>Ceiling</code> or <code>Piecewise</code>, read
   * from its reduced form when that is a finite set of points: <code>Abs(x)+Abs(y)==4 &amp;&amp; x==y</code> has the solutions
   * <code>(-2,-2)</code> and <code>(2,2)</code>. Inverting such a function on one branch loses the
   * others.
   *
   * @return {@link F#NIL} if the system has no such function or the reduced form isn't a finite set
   *         of points
   */
  @AllowNIL
  private static IExpr piecewiseSystemSolutions(IExpr system, IAST variables, EvalEngine engine) {
    if (variables.isNIL() || variables.isEmpty() || !variables.forAll(IExpr::isSymbol)) {
      return F.NIL;
    }
    if (!system.has(x -> (x.isAST(S.Abs, 2) || x.isAST(S.Max) || x.isAST(S.Min)
        || x.isAST(S.Sign, 2) || x.isAST(S.UnitStep) || x.isAST(S.Clip) || x.isAST(S.Piecewise)
        || x.isAST(S.Floor, 2) || x.isAST(S.Ceiling, 2))
        && !x.isFree(v -> variables.contains(v), true), true)) {
      return F.NIL;
    }
    return realPointsOfReducedForm(system, variables, engine);
  }

  /**
   * The real solutions of a system, read from its reduced form when that is a finite set of points.
   *
   * @return {@link F#NIL} if the reduced form isn't a finite set of points
   */
  @AllowNIL
  private static IExpr realPointsOfReducedForm(IExpr system, IAST variables, EvalEngine engine) {
    IExpr conjunction = system.isList() ? ((IAST) system).setAtCopy(0, S.And) : system;
    IExpr reduced =
        TimeLimits.evaluateOrNil(F.Reduce(conjunction, variables, S.Reals), PIECEWISE_REDUCE_MILLIS);
    if (reduced.isNIL() || reduced.isAST(S.Reduce)) {
      return F.NIL;
    }
    if (reduced.isFalse()) {
      return F.CEmptyList;
    }
    IAST disjuncts = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
    IASTAppendable result = F.ListAlloc(disjuncts.argSize());
    for (IExpr disjunct : disjuncts) {
      IAST equations = disjunct.isAnd() ? (IAST) disjunct : F.And(disjunct);
      IASTAppendable rules = F.ListAlloc(variables.argSize());
      for (IExpr variable : variables) {
        IExpr value = F.NIL;
        for (IExpr equation : equations) {
          if (equation.isEqual() && equation.first().equals(variable)) {
            value = equation.second();
          }
        }
        if (value.isNIL() || !value.isFree(v -> variables.contains(v), true)
            || !value.isNumericFunction(true)) {
          return F.NIL;
        }
        rules.append(F.Rule(variable, value));
      }
      if (equations.argSize() != variables.argSize()) {
        // a condition besides the values of the variables
        return F.NIL;
      }
      result.append(rules);
    }
    EvalAttributes.sort(result);
    return result;
  }

  /**
   * A real equation <code>c1*b1^(2*k1) + c2*b2^(2*k2) + ... == 0</code> with positive constants
   * <code>ci</code> holds exactly where every <code>bi == 0</code>.
   *
   * @param equations an equation or a list of one equation
   * @param variables the variables to solve for, which have to be all the variables of the
   *        equation
   * @return the equations <code>{b1 == 0, b2 == 0, ...}</code> or {@link F#NIL}
   */
  private static @AllowNIL IAST sumOfSquaresSystem(IExpr equations, IAST variables, EvalEngine engine) {
    IExpr equation = equations.isList1() ? equations.first() : equations;
    if (!equation.isEqual()) {
      return F.NIL;
    }
    IExpr sum = equation.second().isZero() ? equation.first()
        : engine.evaluate(F.Subtract(equation.first(), equation.second()));
    if (!sum.isPlus()) {
      return F.NIL;
    }
    IExpr symbols = engine.evaluate(F.Variables(sum));
    if (!symbols.isList() || !((IAST) symbols).forAll(v -> variables.contains(v))) {
      // a parameter decides whether the squares can vanish together
      return F.NIL;
    }
    IASTAppendable bases = F.ListAlloc(sum.argSize());
    for (IExpr term : (IAST) sum) {
      IExpr factor = F.C1;
      IExpr power = term;
      if (term.isTimes() && term.argSize() == 2 && term.first().isRational()) {
        factor = term.first();
        power = term.second();
      }
      if (!factor.isPositive() || !power.isPower() || !power.exponent().isInteger()
          || !((IInteger) power.exponent()).isEven() || !power.exponent().isPositive()
          || power.base().isNumber() || !power.base().isPolynomialStruct()
          // a base with a non-real coefficient like x+I*y has no real square
          || !power.base().isFree(x -> x.isNumber() && !x.isReal(), true)) {
        return F.NIL;
      }
      bases.append(F.Equal(power.base(), F.C0));
    }
    return bases;
  }

  /**
   * Check if all solutions are in the given domain (currently {@link S#Reals}, {@link S#Rationals}
   * and {@link S#Primes} are checked).
   *
   * @param expr
   * @param domain
   * @return
   */
  private static IExpr checkDomain(IExpr expr, ISymbol domain, int maxRoots) {
    return checkDomain(expr, domain, maxRoots, F.CEmptyList);
  }

  /**
   * Check if all solutions are in the given domain (currently {@link S#Reals}, {@link S#Rationals}
   * and {@link S#Primes} are checked).
   *
   * @param variables the variables to solve for; the ones without a rule in a solution are free
   *        and no parameters
   */
  private static IExpr checkDomain(IExpr expr, ISymbol domain, int maxRoots, IAST variables) {
    if (expr.isListOfRules() && expr.argSize() > 0) {
      expr = F.list(expr);
    }
    if (expr.isListOfLists()) {
      expr = distinctFamilies((IAST) expr, domain == S.Reals);
      expr = expandedFamilies((IAST) expr, EvalEngine.get());
    }
    IExpr result = expr;
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (domain == S.Reals) {
        IAST members = realMembers(list, EvalEngine.get());
        if (members.isPresent()) {
          list = members;
          result = members;
        }
        IAST atPoints = withRealPoints(list, variables, EvalEngine.get());
        if (atPoints.isPresent()) {
          list = atPoints;
          result = atPoints;
        }
        Set<IExpr> conditioned = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        IAST parametric = parametricRealValues(list, conditioned, variables, EvalEngine.get());
        if (parametric.isPresent()) {
          list = parametric;
          result = parametric;
        }
        result = checkDomain(list, result,
            rules -> isComplex(rules) && !rules.exists(rule -> conditioned.contains(rule)));
      } else if (domain == S.Primes) {
        result = checkDomain(list, result, Solve::isPrime);
      } else if (domain == S.Rationals) {
        // the real member of a family, Log(4)/Log(8) for 8^x == 4, and its exact value 2/3
        IAST members = realMembers(list, EvalEngine.get());
        if (members.isPresent()) {
          list = members;
        }
        list = simplifiedValues(list, EvalEngine.get());
        result = checkDomain(list, list, Solve::isNotRational);
      }
    }
    if (result.isListOfLists() && maxRoots < result.argSize()) {
      return ((IAST) expr).subList(1, maxRoots + 1);
    }
    return result;
  }

  /**
   * The integer solutions of an equation in one variable, which isn't a polynomial equation, among
   * its finitely many real solutions: <code>16^x == 8</code> has the real solution
   * <code>3/4</code> and no integer one.
   *
   * @return {@link F#NIL} if the real solutions aren't finitely many numbers, or a value close to
   *         an integer isn't decided
   */
  private static IExpr integerRealSolutions(IExpr system, IAST variables, EvalEngine engine) {
    if (variables.argSize() != 1 || !system.isEqual()) {
      return F.NIL;
    }
    IExpr variable = variables.arg1();
    IExpr difference = engine.evalQuiet(F.Subtract(system.first(), system.second()));
    if (difference.isPolynomial(variables)) {
      return F.NIL;
    }
    final IExpr zeros = zerosOfAlgebraicArgument(difference, variable, engine);
    if (zeros.isPresent()) {
      return zeros;
    }
    // a message like the one of inverse functions says that solutions may be lost
    IExpr real = engine
        .evalQuiet(F.binaryAST2(S.Check, F.Solve(system, variable, S.Reals), S.$Failed));
    if (!real.isListOfLists()) {
      return F.NIL;
    }
    IAST solutions = simplifiedValues((IAST) real, engine);
    IASTAppendable result = F.ListAlloc(solutions.argSize());
    for (IExpr solution : solutions) {
      IExpr value = solution.isList1() && solution.first().isRuleAST() //
          ? solution.first().second()
          : F.NIL;
      if (value.isConditionalExpression()) {
        final IAST members = integerMembers(value, engine);
        if (members.isNIL()) {
          return F.NIL;
        }
        for (IExpr member : members) {
          final IExpr rules = F.list(F.Rule(variable, member));
          if (!result.contains(rules)) {
            result.append(rules);
          }
        }
        continue;
      }
      if (value.isInteger()) {
        result.append(solution);
        continue;
      }
      if (value.isRational()) {
        continue;
      }
      if (value.isNIL() || !value.isNumericFunction(true)) {
        return F.NIL;
      }
      try {
        double d = value.evalf();
        if (Math.abs(d - Math.rint(d)) > 1.0e-6) {
          continue;
        }
      } catch (RuntimeException rex) {
        // not a real number
      }
      return F.NIL;
    }
    return result;
  }

  /**
   * The integer solutions of <code>a*f(g(x))+b==0</code> for <code>f</code> one of <code>Sin, Cos,
   * Tan</code>, algebraic numbers <code>a, b</code> and an algebraic function <code>g</code>:
   * <code>f(u)</code> is transcendental for an algebraic <code>u!=0</code>, so that
   * <code>g(x)==0</code> is left.
   *
   * @return {@link F#NIL} if the equation has another form or <code>g(x)==0</code> isn't solved
   */
  private static @AllowNIL IExpr zerosOfAlgebraicArgument(IExpr difference, IExpr variable,
      EvalEngine engine) {
    final IExpr[] function = new IExpr[] {F.NIL};
    difference.isFree(x -> {
      if (function[0].isNIL() && (x.isSin() || x.isCos() || x.isTan())
          && !x.isFree(variable)) {
        function[0] = x;
      }
      return false;
    }, false);
    if (function[0].isNIL() || !isAlgebraicFunction(function[0].first(), variable)) {
      return F.NIL;
    }
    final ISymbol w = F.Dummy("w");
    final IExpr[] linear = F.subst(difference, function[0], w).linear(w);
    if (linear == null || linear[1].isZero() || !isAlgebraicFunction(linear[0], w)
        || !isAlgebraicFunction(linear[1], w)) {
      return F.NIL;
    }
    final IExpr atZero = engine.evaluate(
        F.PossibleZeroQ(F.Plus(linear[0], function[0].isCos() ? linear[1] : F.C0)));
    if (atZero.isFalse()) {
      return F.CEmptyList;
    }
    final IExpr zeros = engine
        .evalQuiet(F.Solve(F.Equal(function[0].first(), F.C0), variable, S.Integers));
    if (zeros.isListOfLists()) {
      // Sin(x^2) has a double root
      final Set<IExpr> distinct = new LinkedHashSet<IExpr>(((IAST) zeros).asArgsList());
      return F.ListAlloc(distinct);
    }
    return zeros.isEmptyList() ? zeros : F.NIL;
  }

  /** Sums, products and rational powers of rational numbers and of the variable. */
  private static boolean isAlgebraicFunction(IExpr x, IExpr variable) {
    if (x.isRational() || x.equals(variable)) {
      return true;
    }
    if (x.isPower()) {
      return x.exponent().isRational() && isAlgebraicFunction(x.base(), variable);
    }
    return (x.isPlus() || x.isTimes())
        && ((IAST) x).forAll(y -> isAlgebraicFunction(y, variable));
  }

  /**
   * The integers in a family <code>ConditionalExpression(f(C(k)), C(k)&isin;Integers&&...)</code>.
   * <code>f</code> is a polynomial in <code>C(k)</code> and <code>Pi</code> with rational
   * coefficients, and all coefficients of the powers of <code>Pi</code> have to be 0 since
   * <code>Pi</code> is transcendental: <code>4*Pi^2*C(1)^2</code> is an integer only for
   * <code>C(1)==0</code>. <code>E^(r*Pi)</code> is transcendental for a rational <code>r!=0</code>.
   *
   * @return the list of the integers; the family itself, if all its members are integers;
   *         {@link F#NIL} for another form
   */
  private static @AllowNIL IAST integerMembers(IExpr family, EvalEngine engine) {
    final IAST given = family.second().isAnd() ? (IAST) family.second() : F.And(family.second());
    if (!given.arg1().isAST(S.Element, 3) || !given.arg1().first().isAST(S.C, 2)
        || given.arg1().second() != S.Integers) {
      return F.NIL;
    }
    final IExpr c = given.arg1().first();
    final ISymbol k = F.Dummy("k");
    final ISymbol pi = F.Dummy("pi");
    IExpr value = engine.evaluate(
        F.subst(family.first(), x -> x.equals(c) ? k : x == S.Pi ? pi : F.NIL));
    final boolean exponential = value.isExp();
    if (exponential) {
      value = value.exponent();
    }
    final IExpr list = engine.evaluate(F.Expand(value)).isPolynomial(F.list(pi, k))
        ? engine.evaluate(F.CoefficientList(value, pi))
        : F.NIL;
    if (!list.isList() || list.argSize() == 0) {
      return F.NIL;
    }
    final IAST coefficients = (IAST) list;
    if (exponential && !coefficients.arg1().isZero()) {
      return F.NIL;
    }
    List<IInteger> candidates = null;
    for (int i = 2; i < coefficients.size() && candidates == null; i++) {
      final IExpr coefficient = coefficients.get(i);
      if (coefficient.isRational()) {
        if (!coefficient.isZero()) {
          return F.CEmptyList;
        }
      } else {
        candidates = PolynomialsUtils.integerRoots(coefficient, k, engine);
        if (candidates == null) {
          return F.NIL;
        }
      }
    }
    if (candidates == null) {
      final IExpr inK = engine.evaluate(F.CoefficientList(coefficients.arg1(), k));
      return !exponential && inK.isList() && ((IAST) inK).forAll(IExpr::isInteger)
          ? F.list(family)
          : F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(candidates.size());
    for (IInteger candidate : candidates) {
      final IExpr member =
          engine.evalQuiet(F.subst(family, x -> x.equals(c) ? candidate : F.NIL));
      if (member.isInteger()) {
        result.append(member);
      }
    }
    return result;
  }

  /**
   * The values of the solutions which are numbers but not rational ones as written, simplified:
   * <code>Log(4)/Log(8)</code> is <code>2/3</code>.
   */
  private static IAST simplifiedValues(IAST list, EvalEngine engine) {
    if (!list.isListOfLists()) {
      return list;
    }
    return F.mapList(list, solution -> {
      IAST rules = (IAST) solution;
      IASTMutable newRules = rules.copy();
      for (int i = 1; i < rules.size(); i++) {
        IExpr rule = rules.get(i);
        if (rule.isRuleAST() && !rule.second().isRational()
            && rule.second().isNumericFunction(true)) {
          IExpr rational = SolveUtils.exactRational(rule.second(), engine);
          if (rational.isNIL()) {
            IExpr simplified = engine.evalQuiet(F.Simplify(rule.second()));
            rational = simplified.isRational() ? simplified : F.NIL;
          }
          if (rational.isPresent()) {
            newRules.set(i, F.Rule(rule.first(), rational));
          }
        }
      }
      return newRules;
    });
  }

  /**
   * The value <code>ConditionalExpression((u + v*C(1))/w, ...)</code> of a family written as
   * <code>u/w + v/w*C(1)</code>, if that isn't larger: <code>Log(3^51)/Log(9)</code> of
   * <code>9^x == 3^51</code> is then <code>51/2</code>.
   */
  private static IAST expandedFamilies(IAST solutions, EvalEngine engine) {
    return F.mapList(solutions, solution -> {
      if (!solution.isList()) {
        return solution;
      }
      IAST rules = (IAST) solution;
      IASTMutable newRules = rules.copy();
      for (int i = 1; i < rules.size(); i++) {
        IExpr rule = rules.get(i);
        if (rule.isRuleAST() && rule.second().isConditionalExpression()
            && rule.second().first().isTimes()) {
          IExpr value = rule.second().first();
          IExpr expanded = engine.evalQuiet(F.Expand(value));
          if (expanded.leafCount() <= value.leafCount()) {
            newRules.set(i, F.Rule(rule.first(),
                F.ConditionalExpression(expanded, rule.second().second())));
          }
        }
      }
      return newRules;
    });
  }

  /**
   * Check if all solutions in the list or "list of lists" satisfy the given predicate. If not,
   * return an empty list.
   * 
   * @param list
   * @param result
   * @param predicate
   * @return
   */
  private static IExpr checkDomain(IAST list, IExpr result, Predicate<IExpr> predicate) {
    if (list.isListOfLists()) {
      result = F.mapList(list, x -> {
        final IAST listOfRules = (IAST) x;
        if (!predicate.test(listOfRules)) {
          return listOfRules;
        }
        return F.NIL;
      });
    } else {
      if (!predicate.test((list))) {
        result = list;
      } else {
        return F.CEmptyList;
      }
    }
    return result;
  }

  /**
   * Test if <code>expr</code> is a quantified system of equations and inequalities, i.e. a
   * relation, a logical combination or a list of those.
   *
   * <p>
   * {@link S#Solve} requires the relations to be written down: <code>Solve(-4+3*x+x^2, x)</code>
   * reports the message <code>naqs</code> and stays unevaluated, the equation has to be written as
   * <code>Solve(-4+3*x+x^2==0, x)</code>. Only the polynomial solvers {@link S#NSolve} and
   * {@link S#NSolveValues} read a bare expression as <code>expr == 0</code>.
   *
   * @param expr the first argument of the <code>Solve(...)</code> ast
   * @return <code>true</code> if <code>expr</code> is built from relations
   */
  private static boolean isQuantifiedSystem(IExpr expr) {
    return isQuantifiedSystem(expr, false);
  }

  /** The domains <code>Solve</code> accepts as its last argument. */
  static boolean isDomain(IExpr expr) {
    return expr == S.Reals || expr == S.Integers || expr == S.Complexes || expr == S.Rationals
        || expr == S.Primes || expr == S.Booleans;
  }

  /**
   * <code>Solve(eqns, dom)</code> with the domain in place of the variables, as the same call with
   * the variables left to be found: <code>Solve(eqns, {}, dom)</code>, the form the rest of the
   * solver reads. An <code>Element(x, dom)</code> among the equations which only repeats the domain
   * being solved over says nothing more, and is dropped rather than rejected as no equation; one
   * naming another domain is a real restriction, and stays.
   */
  private static IAST withDomainOnly(IAST ast) {
    IAST result = ast;
    if (ast.argSize() == 2 && isDomain(ast.arg2())) {
      result = F.ternaryAST3(ast.head(), ast.arg1(), F.CEmptyList, ast.arg2());
    } else if (ast.argSize() == 2) {
      final IExpr domain = domainOfAllVariables(ast.arg1(), ast.arg2());
      if (domain.isPresent()) {
        result = F.ternaryAST3(ast.head(), ast.arg1(), ast.arg2(), domain);
      }
    }
    if (result.argSize() != 3 || !isDomain(result.arg3())) {
      return result;
    }
    IExpr domain = result.arg3();
    IExpr system = result.arg1();
    if (!system.isList() && !system.isAnd()) {
      return result;
    }
    IAST parts = (IAST) system;
    IAST kept = parts.select(part -> !(part.isAST(S.Element, 3) && part.second() == domain
        && (part.first().isSymbol() || part.first().isList() || part.first().isAlternatives())));
    if (kept.size() == parts.size()) {
      return result;
    }
    IExpr remaining = system.isList() ? kept : (kept.argSize() == 1 ? kept.arg1() : kept);
    return result.setAtCopy(1, remaining);
  }

  /**
   * The domain which conditions <code>Element(x, dom)</code> among the equations give to every
   * variable to be solved for: <code>Solve({x^2 == 4, Element(x, Integers)}, x)</code> is solved
   * over the integers.
   *
   * @param system the equations, a list or a conjunction
   * @param variablesExpr the variable or the list of variables
   * @return {@link F#NIL} if the conditions don't name one domain for all variables
   */
  static IExpr domainOfAllVariables(IExpr system, IExpr variablesExpr) {
    if (!system.isList() && !system.isAnd()) {
      return F.NIL;
    }
    final IAST variables = variablesExpr.isList() ? (IAST) variablesExpr : F.list(variablesExpr);
    if (variables.isEmpty() || !variables.forAll(x -> x.isVariable())) {
      return F.NIL;
    }
    IExpr domain = F.NIL;
    final Set<IExpr> covered = new HashSet<IExpr>();
    for (IExpr part : (IAST) system) {
      if (!part.isAST(S.Element, 3)) {
        continue;
      }
      final IExpr partDomain = part.second();
      if (!isDomain(partDomain) || (domain.isPresent() && !domain.equals(partDomain))) {
        return F.NIL;
      }
      domain = partDomain;
      final IExpr first = part.first();
      final IAST named = first.isList() || first.isAlternatives() ? (IAST) first : F.list(first);
      for (IExpr variable : named) {
        if (!variables.contains(variable)) {
          // a condition on a parameter
          return F.NIL;
        }
        covered.add(variable);
      }
    }
    if (domain.isNIL() || !variables.forAll(x -> covered.contains(x))) {
      return F.NIL;
    }
    return domain;
  }

  /**
   * @param expr a term of the system
   * @param booleanArgument <code>true</code> if <code>expr</code> is an argument of a logical
   *        operator, where a symbol is a boolean proposition - <code>Xor(a,b,c,d) &amp;&amp; (a ||
   *        b)</code> is a system for the {@link S#Booleans} domain, a bare <code>x</code> is not
   */
  private static boolean isQuantifiedSystem(IExpr expr, boolean booleanArgument) {
    if (booleanArgument && expr.isSymbol()) {
      return true;
    }
    if (expr.isAST(S.Inequality)) {
      // a chain whose relations are all comparisons
      for (int i = 2; i < expr.size(); i += 2) {
        final IExpr relation = ((IAST) expr).get(i);
        if (relation != S.Less && relation != S.LessEqual && relation != S.Greater
            && relation != S.GreaterEqual && relation != S.Equal && relation != S.Unequal) {
          return false;
        }
      }
      return true;
    }
    if (expr.isTrue() || expr.isFalse() || expr.isRelationalBinary() || expr.isEqual()
        || expr.isAST(S.Unequal) || expr.isAST(S.Element) || expr.isAST(S.NotElement)
        || expr.isAST(S.Less) || expr.isAST(S.LessEqual) || expr.isAST(S.Greater)
        || expr.isAST(S.GreaterEqual)) {
      return true;
    }
    if (expr.isAST(S.ForAll) || expr.isAST(S.Exists)) {
      // the quantified condition is the last argument
      return expr.argSize() >= 1 && isQuantifiedSystem(((IAST) expr).last(), booleanArgument);
    }
    if (expr.isList()) {
      return ((IAST) expr).forAll(arg -> isQuantifiedSystem(arg, booleanArgument));
    }
    if (expr.isAnd() || expr.isOr() || expr.isNot() || expr.isAST(S.Xor) || expr.isAST(S.Nand)
        || expr.isAST(S.Nor) || expr.isAST(S.Implies) || expr.isAST(S.Equivalent)) {
      return ((IAST) expr).forAll(arg -> isQuantifiedSystem(arg, true));
    }
    return false;
  }

  /**
   * The solutions with numerical values: only the right-hand sides of the rules are evaluated
   * numerically, so that a variable like <code>v(1)</code> or <code>Subscript(z, 2)</code> keeps
   * its exact index and stays the variable the rule is for.
   *
   * @param solutions a rule, a list of rules or a list of solution lists
   * @param numeric the numerical evaluation of a value
   */
  static IExpr withNumericValues(IExpr solutions,
      java.util.function.UnaryOperator<IExpr> numeric) {
    if (solutions.isRuleAST()) {
      return F.Rule(solutions.first(), numericValue(solutions.second(), numeric));
    }
    if (solutions.isList()) {
      return ((IAST) solutions).map(x -> withNumericValues(x, numeric));
    }
    return numericValue(solutions, numeric);
  }

  /**
   * The numerical value of a solution: the calls of functions without a definition of the system,
   * like <code>y(1+n)</code> or <code>f(1/3)</code>, stand for unknowns and keep their arguments.
   */
  private static IExpr numericValue(IExpr value, java.util.function.UnaryOperator<IExpr> numeric) {
    final java.util.Map<IExpr, IExpr> unknowns = new java.util.HashMap<>();
    final IExpr masked = value.replaceAll(x -> x.isAST() && x.head().isSymbol()
        && !x.head().isBuiltInSymbol() ? unknowns.computeIfAbsent(x, k -> F.Dummy("u")) : F.NIL)
        .orElse(value);
    if (unknowns.isEmpty()) {
      return numeric.apply(value);
    }
    final java.util.Map<IExpr, IExpr> calls = new java.util.HashMap<>();
    unknowns.forEach((call, symbol) -> calls.put(symbol, call));
    return F.subst(numeric.apply(masked), x -> {
      final IExpr call = calls.get(x);
      return call == null ? F.NIL : call;
    });
  }

  /**
   * Convert the "list of solution lists" which {@link S#Solve} and {@link S#NSolve} return into the
   * "list of values" which {@link S#SolveValues} and {@link S#NSolveValues} return.
   *
   * <p>
   * The shape of the result follows the shape of the <code>variables</code> argument the caller
   * wrote down, not the number of variables: a single variable <code>x</code> gives a flat list of
   * values, a list <code>{x}</code> gives a list of one-element lists. The values are ordered by
   * the variables of the <code>variables</code> argument, which is not necessarily the order of the
   * rules in a solution - <code>Solve({x+y==2,x-y==0},{y,x})</code> returns the rules canonically
   * sorted as <code>{x-&gt;1,y-&gt;1}</code>.
   *
   * @param solveResult the result of {@link SolveData#of(IAST, boolean, EvalEngine)}
   * @param variables the variables argument of the <code>SolveValues(...)</code> ast
   * @return the list of solution values or {@link F#NIL} if <code>solveResult</code> isn't a list
   *         of solutions
   */
  public static IExpr solutionValues(IExpr solveResult, IExpr variables) {
    if (!solveResult.isList()) {
      return F.NIL;
    }
    IAST solutions = (IAST) solveResult;
    if (solutions.argSize() > 0 && solutions.isListOfRules(false)) {
      solutions = F.list(solutions);
    }
    if (variables.isList()) {
      IAST variableList = (IAST) variables;
      return F.mapList(solutions, solution -> solution.isList() //
          ? F.mapList(variableList, variable -> F.subst(variable, (IAST) solution)) //
          : F.NIL);
    }
    return F.mapList(solutions, solution -> solution.isList() //
        ? F.subst(variables, (IAST) solution) //
        : F.NIL);
  }

  /**
   * Sort solutions for several variables whose values are inexact numbers by the real and the
   * imaginary part of the first value, then of the next one.
   */
  private static IExpr sortNumericPoints(IExpr solutions) {
    if (!solutions.isListOfLists() || !((IAST) solutions).forAll(point -> point.argSize() >= 2
        && ((IAST) point).forAll(rule -> rule.isRuleAST() && rule.second().isInexactNumber()))) {
      return solutions;
    }
    final IASTMutable result = ((IAST) solutions).copy();
    EvalAttributes.sort(result, (IExpr o1, IExpr o2) -> {
      final int size = Math.min(o1.argSize(), o2.argSize());
      for (int i = 1; i <= size; i++) {
        final INumber value1 = (INumber) ((IAST) o1).get(i).second();
        final INumber value2 = (INumber) ((IAST) o2).get(i).second();
        int comparison = Double.compare(value1.reDoubleValue(), value2.reDoubleValue());
        if (comparison == 0) {
          comparison = Double.compare(value1.imDoubleValue(), value2.imDoubleValue());
        }
        if (comparison != 0) {
          return comparison;
        }
      }
      return 0;
    });
    return result;
  }

  /**
   * Order the solutions of a single variable by their real part and, for equal real parts, by their
   * imaginary part, the same way {@link #solveNumericPolynomial} orders the machine precision
   * solutions.
   *
   * @param solutions a "list of solution lists"
   * @return the ordered solutions or <code>solutions</code> itself if they aren't solutions of a
   *         single variable with numeric values
   */
  public static IExpr sortNumericSolutions(IExpr solutions) {
    if (!solutions.isListOfLists()) {
      return solutions;
    }
    IAST list = (IAST) solutions;
    for (int i = 1; i < list.size(); i++) {
      IAST solution = (IAST) list.get(i);
      if (solution.argSize() != 1 || !solution.arg1().isRule()
          || !solution.arg1().second().isNumber()) {
        return solutions;
      }
    }
    IASTMutable result = list.copy();
    EvalAttributes.sort(result, (IExpr o1, IExpr o2) -> {
      INumber value1 = (INumber) o1.first().second();
      INumber value2 = (INumber) o2.first().second();
      int comparison = Double.compare(value1.reDoubleValue(), value2.reDoubleValue());
      return comparison != 0 //
          ? comparison //
          : Double.compare(value1.imDoubleValue(), value2.imDoubleValue());
    });
    return result;
  }


  /** The most variables of a system which {@link #withRationalizedSolutions} solves exactly. */
  private static final int MAX_RATIONALIZED_VARIABLES = 3;

  /**
   * The largest product of the total degrees of the equations - the bound of the number of their
   * isolated solutions - which {@link #withRationalizedSolutions} solves exactly.
   */
  private static final long MAX_RATIONALIZED_BEZOUT_BOUND = 16L;

  /** The time the exact solution of {@link #withRationalizedSolutions} may take, in milliseconds. */
  private static final long RATIONALIZED_SOLVE_MILLIS = 1000L;

  /** The relative distance below which a solution of the exact system is a numerical one. */
  private static final double RATIONALIZED_SAME = 1.0e-8;

  /**
   * The numerical solutions of a small system of polynomial or rational equations with machine
   * number coefficients, completed by the solutions of the system with the rationalized
   * coefficients: elimination with machine numbers loses a solution whenever a factor of an
   * equation only vanishes up to rounding, as <code>(x2/(2*(1+x2))-0.25)*x1</code> does for
   * <code>x1 == 0</code>. The numerators of the rationalized equations are solved exactly, the
   * solutions at a pole are dropped, and the others are numericized and appended unless they are
   * among the numerical ones already.
   *
   * <p>
   * Only coefficients which rationalize to small fractions are taken, and only systems of a few
   * variables with few solutions, under a time limit. Without <code>exactFirst</code> nothing is
   * solved again when the numerical solutions are as many as the system can have.
   *
   * @param ast the <code>Solve(eqns, vars)</code> or <code>NSolve(eqns, vars)</code> call
   * @param result the numerical solutions, or {@link F#NIL} if the numerical solver failed
   * @param bareExpressionsAreEquations whether a term which isn't a relation is an equation
   *        <code>expr == 0</code>
   * @param exactFirst whether the solutions of the exact system come first, in their order, as
   *        <code>Solve</code> gives them; otherwise they are appended to the numerical ones, as
   *        <code>NSolve</code> gives them
   * @return the completed solutions, or <code>result</code> if the system isn't of this kind or
   *         the exact solution doesn't succeed
   */
  static IExpr withRationalizedSolutions(IAST ast, IExpr result,
      boolean bareExpressionsAreEquations, boolean exactFirst, EvalEngine engine) {
    return numeratorSolutions(ast, result, bareExpressionsAreEquations, exactFirst, true, false,
        engine);
  }

  /**
   * A system of two or more exact rational equations, with variables in a denominator, is solved
   * by its numerators: the solutions at which a denominator vanishes are dropped. A system with
   * machine numbers is rationalized, solved the same way, and the solutions are numericized.
   * Elimination with the fractions themselves gets stuck on them.
   *
   * @return {@link F#NIL} if the system has no variable in a denominator, isn't of this kind or
   *         its numerators aren't solved
   */
  private static IExpr solveRationalSystem(IAST ast, boolean isNumericArgument,
      EvalEngine engine) {
    if (ast.argSize() != 2 || !ast.arg2().isList()) {
      return F.NIL;
    }
    final IAST variables = (IAST) ast.arg2();
    try {
      IAST terms = Validate.checkEquationsAndInequations(ast, 1, false);
      boolean denominator = false;
      for (IExpr term : terms) {
        if (!term.isEqual()) {
          return F.NIL;
        }
        IExpr difference = engine.evaluate(F.Subtract(term.first(), term.second()));
        IExpr together = S.Together.of(engine, difference);
        denominator |=
            !S.Denominator.of(engine, together).isFree(x -> variables.contains(x), true);
      }
      if (!denominator) {
        return F.NIL;
      }
    } catch (LimitException le) {
      throw le;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
    IExpr result =
        numeratorSolutions(ast, F.NIL, false, true, isNumericArgument, true, engine);
    return result.isListOfLists() && result.argSize() > 0 ? result : F.NIL;
  }

  /**
   * See {@link #withRationalizedSolutions(IAST, IExpr, boolean, boolean, EvalEngine)}.
   *
   * @param numericize <code>false</code> if the exact solutions of the numerators are the
   *        solutions
   * @param arbitraryPrecision <code>true</code> if numbers with more digits than machine numbers are
   *        rationalized too, and the solutions numericized with their precision
   */
  private static IExpr numeratorSolutions(IAST ast, IExpr result,
      boolean bareExpressionsAreEquations, boolean exactFirst, boolean numericize,
      boolean arbitraryPrecision, EvalEngine engine) {
    if (ast.argSize() < 2 || ast.argSize() > 3 || !ast.arg2().isList()
        || (engine.isArbitraryMode() && !arbitraryPrecision)) {
      return result;
    }
    if (result.isPresent() && !result.isEmptyList() && !result.isListOfLists()) {
      return result;
    }
    final IAST variables = (IAST) ast.arg2();
    final int n = variables.argSize();
    ISymbol domain = S.Complexes;
    if (ast.isAST3()) {
      if (ast.arg3() != S.Reals && ast.arg3() != S.Complexes) {
        return result;
      }
      domain = (ISymbol) ast.arg3();
    }
    if (n < 2 || n > MAX_RATIONALIZED_VARIABLES || !variables.forAll(x -> x.isSymbol())) {
      return result;
    }
    try {
      IAST terms =
          Validate.checkEquationsAndInequations(ast, 1, bareExpressionsAreEquations);
      if (terms.argSize() < 2 || terms.exists(x -> !x.isEqual() || !x.second().isZero())) {
        return result;
      }
      IExpr rationalized = rationalizeFaithfully(terms.map(x -> x.first()), engine);
      if (!rationalized.isList() || !rationalized.isFree(x -> x.isInexactNumber(), false)) {
        return result;
      }
      // the total degree of a polynomial is its degree in t, with t*v for every variable v
      final ISymbol t = F.Dummy("t");
      IASTAppendable scaling = F.ListAlloc(n);
      for (IExpr v : variables) {
        scaling.append(F.Rule(v, F.Times(t, v)));
      }
      long bezoutBound = 1L;
      IASTAppendable numerators = F.ListAlloc(rationalized.argSize());
      IASTAppendable denominators = F.ListAlloc(rationalized.argSize());
      for (IExpr term : (IAST) rationalized) {
        IExpr together = S.Together.of(engine, term);
        IExpr numerator = S.Numerator.of(engine, together);
        if (!numerator.isPolynomial(variables)
            || !VariablesSet.getVariables(together).forAll(x -> variables.contains(x))) {
          return result;
        }
        int degree = engine
            .evaluate(F.Exponent(numerator.replaceAll(scaling).orElse(numerator), t))
            .toIntDefault();
        if (degree < 1) {
          return result;
        }
        bezoutBound *= degree;
        if (bezoutBound > MAX_RATIONALIZED_BEZOUT_BOUND) {
          return result;
        }
        numerators.append(F.Equal(numerator, F.C0));
        IExpr denominator = S.Denominator.of(engine, together);
        if (!denominator.isFree(x -> variables.contains(x), true)) {
          denominators.append(denominator);
        }
      }
      if (!exactFirst && result.isListOfLists() && result.argSize() >= bezoutBound) {
        // as many solutions as the system can have
        return result;
      }
      IAST solve = domain == S.Reals ? F.SolveDistinct(numerators, variables, S.Reals)
          : F.SolveDistinct(numerators, variables);
      IExpr exact = TimeLimits.call(engine, () -> engine.evalQuiet(solve),
          MachineProfile.millis(RATIONALIZED_SOLVE_MILLIS), () -> F.NIL);
      if (!exact.isList() || !(exact.isEmptyList() || exact.isListOfLists())) {
        return result;
      }
      IASTAppendable completed = F.ListAlloc(exact.argSize() + result.argSize());
      if (!exactFirst && result.isListOfLists()) {
        completed.appendArgs((IAST) result);
      }
      for (IExpr solution : (IAST) exact) {
        if (solution.argSize() != n) {
          return result;
        }
        IAST ordered = NSolve.inVariableOrder((IAST) solution, variables);
        boolean pole = false;
        for (IExpr denominator : denominators) {
          IExpr value = denominator.replaceAll(ordered).orElse(denominator);
          if (engine.evalQuiet(F.PossibleZeroQ(value)).isTrue()) {
            pole = true;
            break;
          }
        }
        if (pole) {
          continue;
        }
        if (!numericize) {
          if (!completed.contains(ordered)) {
            completed.append(ordered);
          }
          continue;
        }
        IASTAppendable numeric = F.ListAlloc(n);
        for (int i = 1; i <= n; i++) {
          IExpr rule = ordered.get(i);
          if (!rule.isRuleAST() || !rule.first().equals(variables.get(i))) {
            return result;
          }
          IExpr value = engine.evalN(rule.second());
          if (!value.isNumber()) {
            return result;
          }
          numeric.append(F.Rule(rule.first(), value));
        }
        IAST candidate = NSolve.withoutImaginaryNoise(numeric);
        if (!completed.exists(other -> isSameNumericSolution((IAST) other, candidate))) {
          completed.append(candidate);
        }
      }
      if (exactFirst && result.isListOfLists()) {
        for (IExpr solution : (IAST) result) {
          if (!completed.exists(other -> isSameNumericSolution((IAST) other, (IAST) solution))) {
            completed.append(solution);
          }
        }
      }
      return completed;
    } catch (LimitException le) {
      throw le;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return result;
    }
  }

  /**
   * The relative distance within which a machine number which isn't a small fraction is replaced
   * by the simplest fraction, in {@link #withRationalizedParameters}.
   */
  private static final double RATIONALIZED_PARAMETER_TOLERANCE = 1.0e-15;

  /**
   * A system with machine number coefficients and symbolic parameters besides its variables is
   * solved with its machine numbers rationalized, and the solutions are numericized:
   * <code>Solve({(x-a)^2+y^2==1, y==0.5*x}, {x,y})</code>. The elimination with machine numbers
   * leaves such a system unsolved, answers with spurious imaginary parts of rounding size, or loses
   * a branch of a square root. The exact system is solved only then: when the machine solutions
   * failed, carry such imaginary parts, or are fewer than the product of the degrees of the
   * polynomial equations allows; and its solutions replace the machine ones only if they are more.
   *
   * @param ast the <code>Solve(eqns, vars)</code> or <code>NSolve(eqns, vars)</code> call
   * @param result the solutions of the elimination with machine numbers, or {@link F#NIL}
   * @return <code>result</code> unless the system is of this kind and its exact solution succeeds
   */
  static IExpr withRationalizedParameters(IAST ast, IExpr result, EvalEngine engine) {
    if (ast.argSize() < 2 || ast.argSize() > 3 || !ast.arg2().isList()
        || engine.isArbitraryMode()) {
      return result;
    }
    final IExpr equations = ast.arg1();
    boolean failed = !result.isList() || !(result.isEmptyList() || result.isListOfLists());
    boolean noise = !failed && result.has(x -> x.isInexactNumber() && x.isComplexNumeric(), false)
        && equations.isFree(x -> x.isComplex() || x.isComplexNumeric() || x == S.I, false);
    final IAST variables = (IAST) ast.arg2();
    if (!variables.forAll(x -> x.isSymbol())
        || new VariablesSet(equations).getVarList().forAll(x -> variables.contains(x))) {
      // no parameter
      return result;
    }
    if (!failed && !noise) {
      long bound = bezoutBound(equations, variables, engine);
      if (bound < 0 || result.argSize() >= bound) {
        // as many solutions as the system can have, or no polynomial system to count them for
        return result;
      }
    }
    try {
      // a number which isn't a small fraction becomes the simplest fraction within a relative
      // rounding error, rather than its exact binary value with a denominator of 2^52, which
      // would blow up the coefficients of the solutions
      IExpr exactEquations = equations.replaceAll(x -> {
        if (!x.isInexactNumber() || !x.isMachineNumber() || !x.isReal()) {
          return F.NIL;
        }
        IExpr fraction = faithfulFraction((INumber) x, engine);
        if (fraction.isPresent()) {
          return fraction;
        }
        double tolerance = Math.abs(((INumber) x).reDoubleValue()) * RATIONALIZED_PARAMETER_TOLERANCE;
        return engine.evalQuiet(F.Rationalize(x, F.num(tolerance)));
      }).orElse(equations);
      if (!exactEquations.isFree(x -> x.isInexactNumber(), false)) {
        return result;
      }
      IAST solve = ast.apply(S.Solve).setAtCopy(1, exactEquations);
      IExpr exact = TimeLimits.call(engine, () -> engine.evalQuiet(solve),
          MachineProfile.millis(RATIONALIZED_SOLVE_MILLIS), () -> F.NIL);
      if (!exact.isList() || !(exact.isEmptyList() || exact.isListOfLists())) {
        return result;
      }
      if (!failed && !noise && exact.argSize() <= result.argSize()) {
        return result;
      }
      IExpr numeric = engine.evalN(exact);
      // Solve was unable to solve the system with inexact coefficients. The answer was obtained by
      // solving a corresponding exact system and numericizing the result.
      Errors.printMessage(S.Solve, "ratnz", F.list(S.Solve), engine);
      return numeric;
    } catch (LimitException le) {
      throw le;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return result;
    }
  }

  /**
   * The product of the total degrees in <code>variables</code> of the polynomial equations, the
   * most isolated solutions they can have.
   *
   * @return <code>-1</code> if an equation isn't a polynomial equation in the variables
   */
  private static long bezoutBound(IExpr equations, IAST variables, EvalEngine engine) {
    IAST list = equations.isList() ? (IAST) equations : F.list(equations);
    final ISymbol t = F.Dummy("t");
    IASTAppendable scaling = F.ListAlloc(variables.argSize());
    for (IExpr v : variables) {
      scaling.append(F.Rule(v, F.Times(t, v)));
    }
    long bound = 1L;
    for (IExpr equation : list) {
      if (!equation.isEqual()) {
        return -1L;
      }
      IExpr difference = engine.evalQuiet(F.Subtract(equation.first(), equation.second()));
      if (!difference.isPolynomial(variables)) {
        return -1L;
      }
      int degree = engine
          .evalQuiet(F.Exponent(difference.replaceAll(scaling).orElse(difference), t))
          .toIntDefault();
      if (degree < 1) {
        return -1L;
      }
      bound *= degree;
      if (bound > Integer.MAX_VALUE) {
        return -1L;
      }
    }
    return bound;
  }

  /**
   * The units in the last place by which a machine number may differ from the fraction it is
   * rationalized to, for the fraction to stand for it.
   */
  private static final double RATIONALIZED_ULPS = 4.0;

  /**
   * Rationalize the <code>terms</code>, but only if every machine number is the nearest double of
   * its fraction up to {@link #RATIONALIZED_ULPS}, like <code>0.25</code> or <code>0.1</code>.
   * Rationalizing within a tolerance changes the system: <code>1000.0000001</code> becomes
   * <code>1000</code>, and the exact solution of the changed system replaces the numerical one -
   * a solution <code>1.*10^-11</code> became <code>0.0</code>.
   *
   * @return {@link F#NIL} if a machine number isn't such a fraction
   */
  private static @AllowNIL IExpr rationalizeFaithfully(IAST terms, EvalEngine engine) {
    boolean faithful = terms.forAllLeaves(x -> !x.isInexactNumber() || !x.isMachineNumber()
        || faithfulFraction((INumber) x, engine).isPresent(), 1);
    if (!faithful) {
      return F.NIL;
    }
    IExpr fractions = terms.replaceAll(x -> x.isInexactNumber() && x.isMachineNumber()
        ? faithfulFraction((INumber) x, engine)
        : F.NIL);
    return engine.evalQuiet(F.Rationalize(fractions.orElse(terms)));
  }

  /**
   * Replace every machine number of <code>expr</code> by the small fraction it stands for, like
   * <code>1/10</code> for <code>0.1</code>, or else by the exact binary fraction it represents -
   * never by a fraction close to it, which would change the equations: <code>1000.0000001</code>
   * is no <code>1000</code>. Other inexact numbers are rationalized with
   * {@link S#Rationalize}.
   *
   * @return the expression, which still has inexact numbers if they couldn't be rationalized
   */
  static IExpr rationalizeMachineNumbers(IExpr expr, EvalEngine engine) {
    IExpr result = expr.replaceAll(x -> {
      if (!x.isInexactNumber() || !x.isMachineNumber()) {
        return F.NIL;
      }
      IExpr fraction = faithfulFraction((INumber) x, engine);
      return fraction.isPresent() ? fraction : engine.evalQuiet(F.Rationalize(x, F.C0));
    }).orElse(expr);
    if (result.isFree(x -> x.isInexactNumber(), false)) {
      return result;
    }
    IExpr rationalized = engine.evalQuiet(F.Rationalize(result));
    return rationalized.isFree(x -> x.isInexactNumber(), false) ? rationalized
        : engine.evalQuiet(F.Rationalize(result, F.C0));
  }

  /**
   * The small fraction which the machine number is the nearest double of, up to
   * {@link #RATIONALIZED_ULPS}.
   *
   * @return {@link F#NIL} if there is none
   */
  private static @AllowNIL IExpr faithfulFraction(INumber number, EvalEngine engine) {
    // the last convergent within the machine precision, whether or not the number is near enough
    // to it for Rationalize(number) to answer it
    IExpr fraction;
    try {
      fraction = AbstractFractionSym.rationalize(number, Config.DOUBLE_EPSILON, true, true)
          .orElse(number);
    } catch (java.util.NoSuchElementException nsee) {
      return F.NIL;
    }
    return fraction.isNumber() && !fraction.isInexactNumber()
        && isNearestDouble(((INumber) fraction).reDoubleValue(), number.reDoubleValue())
        && isNearestDouble(((INumber) fraction).imDoubleValue(), number.imDoubleValue())
            ? fraction
            : F.NIL;
  }

  private static boolean isNearestDouble(double fraction, double value) {
    return Math.abs(fraction - value) <= RATIONALIZED_ULPS * Math.ulp(value);
  }

  /**
   * Whether the numerical solution <code>a</code> has the values of <code>b</code> up to
   * {@link #RATIONALIZED_SAME}.
   */
  private static boolean isSameNumericSolution(IAST a, IAST b) {
    for (IExpr rule : b) {
      IExpr other = F.NIL;
      for (IExpr r : a) {
        if (r.isRuleAST() && r.first().equals(rule.first())) {
          other = r.second();
          break;
        }
      }
      if (!other.isNumber() || !rule.second().isNumber()) {
        return false;
      }
      INumber x = (INumber) other;
      INumber y = (INumber) rule.second();
      double distance = Math.hypot(x.reDoubleValue() - y.reDoubleValue(),
          x.imDoubleValue() - y.imDoubleValue());
      double size = Math.max(1.0, Math.hypot(y.reDoubleValue(), y.imDoubleValue()));
      if (!(distance <= RATIONALIZED_SAME * size)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The largest distance between a numerically determined root and a rational number which still
   * lets the root be tested as a member of the {@link S#Rationals} domain.
   */
  private static final double RATIONALIZE_TOLERANCE = 1.0e-10;

  /**
   * Whether <code>expr</code> is built as a polynomial of degree at most 1 in the
   * <code>variables</code>: sums of terms which are free of the variables, a variable, or a
   * product of such a term with factors free of the variables. Functions of a variable, like
   * <code>Round(x)</code> or <code>Abs(x)</code>, are not affine, even if their derivative is a
   * number.
   */
  static boolean isAffine(IExpr expr, IAST variables) {
    if (expr.isFree(x -> variables.indexOf(x) > 0, true)) {
      return true;
    }
    if (variables.indexOf(expr) > 0) {
      return true;
    }
    if (expr.isPlus()) {
      return ((IAST) expr).forAll(x -> isAffine(x, variables));
    }
    if (expr.isTimes()) {
      int dependent = 0;
      for (IExpr factor : (IAST) expr) {
        if (!factor.isFree(x -> variables.indexOf(x) > 0, true)) {
          if (++dependent > 1 || !isAffine(factor, variables)) {
            return false;
          }
        }
      }
      return true;
    }
    return false;
  }

  /** The smallest square linear system with machine coefficients which is solved by LU. */
  private static final int MIN_LU_VARIABLES = 4;

  /**
   * A square linear system with machine number coefficients and a unique solution, solved
   * directly by the LU decomposition with partial pivoting of its matrix. The elimination of one
   * variable after the other loses the pivots of a larger system to rounding errors.
   *
   * @return the list with the single solution, or {@link F#NIL} if the system isn't linear and
   *         square with real coefficients, or its matrix is singular
   */
  private static IExpr solveLinearMachineSystem(IAST termsEqualZeroList, IAST variables,
      ISymbol domain, EvalEngine engine) {
    final int n = variables.argSize();
    if (n < MIN_LU_VARIABLES || termsEqualZeroList.argSize() != n || engine.isArbitraryMode()
        || (domain != S.Complexes && domain != S.Reals)) {
      return F.NIL;
    }
    final IAST zeros = F.mapList(variables, v -> F.Rule(v, F.C0));
    double[][] matrix = new double[n][n];
    double[] vector = new double[n];
    double largest = 0.0;
    try {
      for (int i = 0; i < n; i++) {
        IExpr term = termsEqualZeroList.get(i + 1);
        if (!isAffine(term, variables)) {
          return F.NIL;
        }
        IExpr constant = engine.evalN(F.subst(term, zeros));
        if (!constant.isReal()) {
          return F.NIL;
        }
        vector[i] = -constant.evalf();
        for (int j = 0; j < n; j++) {
          IExpr coefficient = engine.evalN(F.D(term, variables.get(j + 1)));
          if (!coefficient.isReal()) {
            // a complex or symbolic coefficient
            return F.NIL;
          }
          matrix[i][j] = coefficient.evalf();
          largest = Math.max(largest, Math.abs(matrix[i][j]));
        }
      }
      if (largest == 0.0) {
        return F.NIL;
      }
      // a pivot which is only rounding noise of the size of the coefficients means a singular
      // matrix, whose system has no or infinitely many solutions
      org.hipparchus.linear.DecompositionSolver solver =
          new org.hipparchus.linear.LUDecomposition(
              new org.hipparchus.linear.Array2DRowRealMatrix(matrix, false), 1.0e-12 * largest)
                  .getSolver();
      if (!solver.isNonSingular()) {
        return F.NIL;
      }
      org.hipparchus.linear.RealVector solution =
          solver.solve(new org.hipparchus.linear.ArrayRealVector(vector, false));
      IASTAppendable rules = F.ListAlloc(n);
      for (int j = 0; j < n; j++) {
        double value = solution.getEntry(j);
        if (!Double.isFinite(value)) {
          return F.NIL;
        }
        rules.append(F.Rule(variables.get(j + 1), F.num(value)));
      }
      return F.list(rules);
    } catch (org.hipparchus.exception.MathRuntimeException | ArgumentTypeException e) {
      return F.NIL;
    }
  }

  /**
   * Solve a single univariate polynomial equation numerically.
   *
   * <p>
   * This is the path <code>NSolve</code> takes - and <code>Solve</code> for an equation which
   * already contains machine numbers. Determining the roots numerically rather than solving exactly
   * and applying <code>N</code> afterwards is what makes the result a machine number for every
   * degree (a symbolic solution of degree 5 or higher stays an inert <code>Root</code> object),
   * keeps a root of multiplicity <code>k</code> present <code>k</code> times, and orders the
   * solutions by real and then imaginary part.
   *
   * @param termsEqualZeroList the equations, as expressions which have to become <code>0</code>
   * @param variables the variables to solve for
   * @param domain {@link S#Complexes}, {@link S#Reals} or {@link S#Rationals}
   * @param maxRoots the maximum number of roots to return
   * @param engine the evaluation engine
   * @return the list of solution lists or {@link F#NIL} if this isn't a single univariate
   *         polynomial equation with numeric coefficients
   */
  private static IExpr solveNumericPolynomial(IAST termsEqualZeroList, IAST variables,
      ISymbol domain, int maxRoots, EvalEngine engine) {
    if (termsEqualZeroList.argSize() != 1 || variables.argSize() != 1
        || !variables.arg1().isSymbol()) {
      return F.NIL;
    }
    if (domain != S.Complexes && domain != S.Reals && domain != S.Rationals) {
      return F.NIL;
    }
    if (engine.isArbitraryMode()) {
      // a working precision beyond machine precision can only be reached by evaluating an exact
      // solution numerically
      return F.NIL;
    }
    final ISymbol variable = (ISymbol) variables.arg1();
    final IExpr term = termsEqualZeroList.arg1();
    IExpr numerator = term;
    IExpr denominator = F.C1;
    if (!term.isPolynomial(F.list(variable))) {
      // a fraction is zero exactly where its numerator is zero. A polynomial is taken as it is:
      // the common denominator of machine numbers factors out a number, -0.1*(3.0-10.0*x) for
      // x-0.3, and the coefficients multiplied back are off in their last digit
      IExpr together = S.Together.of(engine, term);
      numerator = S.Numerator.of(engine, together);
      denominator = S.Denominator.of(engine, together);
    }
    if (!numerator.isPolynomial(F.list(variable))) {
      // an equation like Sin(x)==0 or 3^x==2*x has to be solved symbolically
      return F.NIL;
    }
    IAST roots = F.NIL;
    if (domain == S.Reals) {
      // the real roots of a polynomial with rational coefficients are isolated exactly: a numeric
      // root finder has to guess from a small imaginary part whether a root is real
      double[] real = RootsFunctions.isolatedRealRoots(numerator, variable, engine);
      if (real != null) {
        roots = F.mapRange(0, real.length, i -> F.num(real[i]));
      }
    }
    if (roots.isNIL()) {
      roots = RootsFunctions.allNumericRoots(numerator, variable, engine);
    }
    if (roots.isNIL()) {
      return F.NIL;
    }
    boolean checkDenominator = !denominator.isFree(variable);
    IASTAppendable result = F.ListAlloc(roots.argSize());
    for (int i = 1; i < roots.size(); i++) {
      IExpr root = roots.get(i);
      if (checkDenominator) {
        IExpr value = engine.evalN(F.subst(denominator, F.Rule(variable, root)));
        if (!value.isNumber() || value.isZero()) {
          // the "root" is a pole of the original equation
          continue;
        }
      }
      if (domain == S.Reals && !root.isReal()) {
        continue;
      }
      if (domain == S.Rationals && !isRationalRoot(root, term, variable, engine)) {
        continue;
      }
      result.append(F.list(F.Rule(variable, root)));
      if (result.argSize() >= maxRoots) {
        break;
      }
    }
    return result;
  }

  /** The most variables of a system which {@link #solveNumericPolynomialSystem} solves. */
  private static final int MAX_POLYNOMIAL_SYSTEM_VARIABLES = 6;

  /** The highest degree of a univariate polynomial in {@link #solveNumericPolynomialSystem}. */
  private static final int MAX_POLYNOMIAL_SYSTEM_DEGREE = 64;

  /** The time the lexicographic Groebner basis of {@link #solveNumericPolynomialSystem} may take. */
  private static final long POLYNOMIAL_SYSTEM_GROEBNER_MILLIS = 2000L;

  /**
   * The relative size below which a coefficient or the value of a polynomial is rounding noise in
   * {@link #solveNumericPolynomialSystem}.
   */
  private static final double POLYNOMIAL_SYSTEM_NOISE = 1.0e-7;

  /**
   * The relative value of a polynomial at a numerical root of another one below which the root is
   * one of both in {@link #solveNumericPolynomialSystem}.
   */
  private static final double POLYNOMIAL_SYSTEM_RESIDUAL = 1.0e-6;

  /**
   * Solve a system of polynomial equations with rational coefficients numerically, which has
   * finitely many solutions.
   *
   * <p>
   * The lexicographic Groebner basis, with the first variable smallest, is triangular: its
   * polynomials in the first <code>k</code> variables only generate all polynomials of the
   * equations in these variables. The roots of the polynomials in the first variable are
   * determined numerically, and every partial solution is extended by the roots of the polynomials
   * of the next variable, once the values found so far are put in. Of these polynomials the one of
   * the lowest degree is solved, whose leading coefficient doesn't vanish at the partial solution,
   * and the other ones decide which of its roots extend it. Each solution of the system is found
   * this way, also the complex ones, which the elimination of a variable by an inverse function
   * doesn't give: <code>x^3-y == 1/5</code> has three values of <code>x</code> for each value of
   * <code>y</code>.
   *
   * <p>
   * A machine number coefficient is taken as the small fraction it stands for, or else as the exact
   * binary fraction it represents.
   *
   * @param termsEqualZeroList the equations, as expressions which have to become <code>0</code>
   * @param variables the variables to solve for
   * @param domain {@link S#Complexes} or {@link S#Reals}
   * @param maxRoots the maximum number of solutions to return
   * @param engine the evaluation engine
   * @return the list of solution lists or {@link F#NIL} if this isn't a system of polynomial
   *         equations with rational coefficients and finitely many solutions
   */
  /** The precision up to which a numeric polynomial system is solved with machine numbers. */
  private static final long MACHINE_LIKE_DIGITS = 20;

  private static IExpr solveNumericPolynomialSystem(IAST termsEqualZeroList, IAST variables,
      ISymbol domain, int maxRoots, EvalEngine engine) {
    final int n = variables.argSize();
    if (n < 2 || n > MAX_POLYNOMIAL_SYSTEM_VARIABLES || termsEqualZeroList.argSize() < n
        || !variables.forAll(x -> x.isSymbol())) {
      return F.NIL;
    }
    if ((domain != S.Complexes && domain != S.Reals)
        || (engine.isArbitraryMode() && engine.getNumericPrecision() > MACHINE_LIKE_DIGITS)) {
      // the roots are found with machine numbers, which is enough for an input of a few more
      // digits than a machine number has
      return F.NIL;
    }
    IASTAppendable numerators = F.ListAlloc(termsEqualZeroList.argSize());
    IASTAppendable denominators = F.ListAlloc();
    for (IExpr term : termsEqualZeroList) {
      if (term.has(x -> x.isInexactNumber(), false)) {
        term = rationalizeMachineNumbers(term, engine);
        if (term.has(x -> x.isInexactNumber(), false)) {
          return F.NIL;
        }
      }
      IExpr together = S.Together.of(engine, term);
      IExpr numerator = S.Numerator.of(engine, together);
      if (!PolynomialsUtils.isRationalPolynomial(numerator, variables)) {
        return F.NIL;
      }
      if (!numerator.isZero()) {
        numerators.append(numerator);
      }
      IExpr denominator = S.Denominator.of(engine, together);
      if (!PolynomialsUtils.isRationalPolynomial(denominator, variables)) {
        return F.NIL;
      }
      if (!denominator.isFree(x -> variables.contains(x), true)) {
        denominators.append(denominator);
      }
    }
    if (numerators.argSize() < n) {
      return F.NIL;
    }
    // lexicographic with the first variable smallest: its polynomials come first
    final IAST order = F.mapRange(1, n + 1, i -> variables.get(n + 1 - i));
    IExpr basis = TimeLimits.call(engine,
        () -> engine.evalQuiet(F.GroebnerBasis(numerators, order)),
        MachineProfile.millis(POLYNOMIAL_SYSTEM_GROEBNER_MILLIS), () -> F.NIL);
    if (!basis.isList()) {
      return F.NIL;
    }
    IAST groebnerBasis = (IAST) basis;
    if (groebnerBasis.exists(p -> p.isNumber() && !p.isZero())) {
      // the equations contradict each other
      return F.CEmptyList;
    }
    // the coefficient lists of the polynomials of the basis in the last of the variables they
    // contain, by that variable
    java.util.List<java.util.List<IAST>> levels = new ArrayList<>(n);
    for (int k = 0; k < n; k++) {
      levels.add(new ArrayList<>());
    }
    for (IExpr p : groebnerBasis) {
      // the basis of a system with large rational coefficients may come back with machine
      // number coefficients, which the numeric root finding below takes as well
      if (!PolynomialsUtils.isRationalPolynomial(p, variables)
          && !isRealNumberPolynomial(p, variables)) {
        return F.NIL;
      }
      int level = -1;
      for (int k = n; k >= 1; k--) {
        if (!p.isFree(variables.get(k))) {
          level = k - 1;
          break;
        }
      }
      if (level >= 0) {
        IExpr coefficientList = engine.evaluate(F.CoefficientList(p, variables.get(level + 1)));
        if (!coefficientList.isList()) {
          return F.NIL;
        }
        levels.get(level).add(((IAST) coefficientList).map(c -> F.evalExpandAll(c)));
      }
    }
    for (java.util.List<IAST> level : levels) {
      if (level.isEmpty()) {
        // a variable is free: the solutions aren't finitely many
        return F.NIL;
      }
    }
    // The polynomials of the equations themselves are candidates at their level too: at a large
    // partial solution the coefficients of a polynomial of the basis may cancel down to rounding
    // noise, where an equation still gives the values of the next variable.
    for (IExpr p : numerators) {
      if (!PolynomialsUtils.isRationalPolynomial(p, variables)) {
        continue;
      }
      for (int k = n; k >= 1; k--) {
        if (!p.isFree(variables.get(k))) {
          IExpr coefficientList = engine.evaluate(F.CoefficientList(p, variables.get(k)));
          if (coefficientList.isList()) {
            levels.get(k - 1).add(((IAST) coefficientList).map(c -> F.evalExpandAll(c)));
          }
          break;
        }
      }
    }
    java.util.List<IASTAppendable> partials = new ArrayList<>();
    partials.add(F.ListAlloc(n));
    for (int k = 1; k <= n; k++) {
      final ISymbol variable = (ISymbol) variables.get(k);
      java.util.List<IASTAppendable> extended = new ArrayList<>();
      for (IASTAppendable partial : partials) {
        java.util.List<NumericPolynomial> univariates = new ArrayList<>();
        for (IAST coefficientList : levels.get(k - 1)) {
          NumericPolynomial univariate = numericCoefficients(coefficientList, partial, engine);
          if (univariate == null) {
            return F.NIL;
          }
          if (univariate.coefficients.length > 0) {
            univariates.add(univariate);
          }
        }
        if (univariates.isEmpty()) {
          // every polynomial vanishes: the variable is free at this partial solution
          return F.NIL;
        }
        // the polynomial of the lowest degree is solved, preferably one whose coefficients don't
        // cancel down to rounding noise
        NumericPolynomial lowestPolynomial = null;
        for (NumericPolynomial univariate : univariates) {
          if (lowestPolynomial == null || (lowestPolynomial.noisy && !univariate.noisy)
              || (lowestPolynomial.noisy == univariate.noisy
                  && univariate.coefficients.length < lowestPolynomial.coefficients.length)) {
            lowestPolynomial = univariate;
          }
        }
        final org.hipparchus.complex.Complex[] lowest = lowestPolynomial.coefficients;
        if (lowest.length == 1) {
          // a nonzero constant: the partial solution doesn't extend
          continue;
        }
        if (lowest.length - 1 > MAX_POLYNOMIAL_SYSTEM_DEGREE) {
          return F.NIL;
        }
        IASTAppendable polynomial = F.PlusAlloc(lowest.length);
        for (int i = 0; i < lowest.length; i++) {
          IExpr c = lowest[i].getImaginary() == 0.0 ? F.num(lowest[i].getReal())
              : F.complexNum(lowest[i]);
          polynomial.append(F.Times(c, F.Power(variable, F.ZZ(i))));
        }
        IAST roots = RootsFunctions.allNumericRoots(polynomial, variable, engine);
        if (roots.isNIL()) {
          return F.NIL;
        }
        for (IExpr root : roots) {
          if (!root.isNumber()) {
            return F.NIL;
          }
          org.hipparchus.complex.Complex z = complexValue((INumber) root);
          boolean isExtension = true;
          for (NumericPolynomial univariate : univariates) {
            if (univariate != lowestPolynomial && !isNumericRoot(univariate, z)) {
              isExtension = false;
              break;
            }
          }
          if (isExtension) {
            IASTAppendable next = partial.copyAppendable();
            next.append(F.Rule(variable, root));
            extended.add(next);
          }
        }
      }
      partials = extended;
      if (partials.isEmpty()) {
        // a consistent system has a complex solution: the numbers were not accurate enough
        return F.NIL;
      }
    }
    IASTAppendable result = F.ListAlloc(partials.size());
    for (IASTAppendable solution : partials) {
      boolean pole = false;
      for (IExpr denominator : denominators) {
        if (isPole(denominator, solution, engine)) {
          pole = true;
          break;
        }
      }
      if (pole) {
        continue;
      }
      IAST cleaned = NSolve.withoutImaginaryNoise(solution);
      if (domain == S.Reals && cleaned.exists(rule -> !rule.second().isReal())) {
        continue;
      }
      result.append(cleaned);
      if (result.argSize() >= maxRoots) {
        break;
      }
    }
    return result;
  }

  /**
   * Whether <code>expr</code> is a polynomial in <code>variables</code> with real number
   * coefficients.
   */
  private static boolean isRealNumberPolynomial(IExpr expr, IAST variables) {
    if (!expr.isPolynomial(variables)) {
      return false;
    }
    return expr.isFree(x -> {
      if (x.isNumber()) {
        return !x.isReal();
      }
      if (x.isPower()) {
        return !x.exponent().isInteger();
      }
      return x.isAtom() && !variables.contains(x);
    }, false);
  }

  /**
   * The machine number coefficients of a polynomial in one variable, once the values of the
   * <code>partial</code> solution are put into its <code>coefficientList</code>. A coefficient is
   * <code>0</code> if its value is only the rounding noise of the sizes of its terms; the leading
   * ones of these are left out.
   *
   * @param coefficientList the expanded coefficients in the earlier variables
   * @param partial the rules of the values of the earlier variables
   * @return <code>null</code> if a coefficient has no numeric value, and no coefficients if every
   *         coefficient is <code>0</code>
   */
  private static NumericPolynomial numericCoefficients(IAST coefficientList, IAST partial,
      EvalEngine engine) {
    org.hipparchus.complex.Complex[] coefficients =
        new org.hipparchus.complex.Complex[coefficientList.argSize()];
    double[] scales = new double[coefficientList.argSize()];
    // the position of the highest coefficient which is rounding noise of nonzero terms
    int noise = -1;
    int length = 0;
    for (int i = 0; i < coefficients.length; i++) {
      IExpr coefficient = coefficientList.get(i + 1);
      IAST terms = coefficient.isPlus() ? (IAST) coefficient : F.list(coefficient);
      org.hipparchus.complex.Complex value = org.hipparchus.complex.Complex.ZERO;
      double scale = 0.0;
      for (int j = 1; j < terms.size(); j++) {
        IExpr term = terms.get(j);
        IExpr number = engine.evalN(partial.argSize() == 0 ? term : F.subst(term, partial));
        if (!number.isNumber()) {
          return null;
        }
        org.hipparchus.complex.Complex z = complexValue((INumber) number);
        value = value.add(z);
        scale += z.norm();
      }
      if (value.norm() <= POLYNOMIAL_SYSTEM_NOISE * scale) {
        value = org.hipparchus.complex.Complex.ZERO;
        if (scale > 0.0) {
          noise = i;
        }
      } else {
        length = i + 1;
      }
      coefficients[i] = value;
      scales[i] = scale;
    }
    // a vanishing leading coefficient lowers the degree; one below it which is lost in rounding
    // noise leaves the polynomial undetermined
    return new NumericPolynomial(java.util.Arrays.copyOf(coefficients, length),
        java.util.Arrays.copyOf(scales, length), noise >= 0 && noise < length);
  }

  /**
   * A polynomial in one variable with machine number coefficients, the sizes of the terms each
   * coefficient was summed from, and whether a coefficient below the leading one was lost in the
   * rounding noise of its terms.
   */
  private static final class NumericPolynomial {
    final org.hipparchus.complex.Complex[] coefficients;
    final double[] scales;
    final boolean noisy;

    NumericPolynomial(org.hipparchus.complex.Complex[] coefficients, double[] scales,
        boolean noisy) {
      this.coefficients = coefficients;
      this.scales = scales;
      this.noisy = noisy;
    }
  }

  /**
   * Whether the <code>denominator</code> vanishes at the <code>solution</code>, up to the rounding
   * noise of the sizes of its terms: a small denominator of small coefficients is no pole.
   */
  private static boolean isPole(IExpr denominator, IAST solution, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(denominator));
    IAST terms = expanded.isPlus() ? (IAST) expanded : F.list(expanded);
    org.hipparchus.complex.Complex value = org.hipparchus.complex.Complex.ZERO;
    double scale = 0.0;
    for (int j = 1; j < terms.size(); j++) {
      IExpr number = engine.evalN(F.subst(terms.get(j), solution));
      if (!number.isNumber()) {
        return true;
      }
      org.hipparchus.complex.Complex z = complexValue((INumber) number);
      value = value.add(z);
      scale += z.norm();
    }
    return value.norm() <= POLYNOMIAL_SYSTEM_NOISE * scale;
  }

  /** The value of a number as a complex machine number. */
  private static org.hipparchus.complex.Complex complexValue(INumber number) {
    return new org.hipparchus.complex.Complex(number.reDoubleValue(), number.imDoubleValue());
  }

  /**
   * Whether <code>z</code> is a root of the <code>polynomial</code>, up to the rounding noise of
   * the sizes of its terms, also of the terms its coefficients were summed from.
   */
  private static boolean isNumericRoot(NumericPolynomial polynomial,
      org.hipparchus.complex.Complex z) {
    final org.hipparchus.complex.Complex[] coefficients = polynomial.coefficients;
    org.hipparchus.complex.Complex value = org.hipparchus.complex.Complex.ZERO;
    double scale = 0.0;
    double power = 1.0;
    double absZ = z.norm();
    for (int i = coefficients.length - 1; i >= 0; i--) {
      value = value.multiply(z).add(coefficients[i]);
    }
    for (int i = 0; i < coefficients.length; i++) {
      scale += Math.max(coefficients[i].norm(), polynomial.scales[i]) * power;
      power *= absZ;
    }
    return value.norm() <= POLYNOMIAL_SYSTEM_RESIDUAL * scale;
  }

  /**
   * Test if a numerically determined root is a rational number, i.e. if the root is a member of the
   * {@link S#Rationals} domain.
   *
   * <p>
   * The test cannot be made on the machine number itself - every machine number <i>is</i> a
   * rational number - so the root is rationalized within {@link #RATIONALIZE_TOLERANCE} and the
   * resulting candidate is substituted into the equation: <code>2.0</code> becomes <code>2</code>,
   * which solves <code>x^2-4 == 0</code> exactly, while <code>1.4142135623730951</code> becomes a
   * fraction which doesn't solve <code>x^2-2 == 0</code>.
   *
   * @param root a numerically determined root
   * @param term the expression which has to become <code>0</code>
   * @param variable the variable of the equation
   * @param engine the evaluation engine
   * @return <code>true</code> if the root is a rational number
   */
  private static boolean isRationalRoot(IExpr root, IExpr term, ISymbol variable,
      EvalEngine engine) {
    if (!root.isReal()) {
      return false;
    }
    IExpr rationalized = engine.evaluate(F.Rationalize(root, F.num(RATIONALIZE_TOLERANCE)));
    if (!rationalized.isRational()) {
      return false;
    }
    IExpr substituted = engine.evaluate(F.subst(term, F.Rule(variable, rationalized)));
    return engine.evaluate(F.PossibleZeroQ(substituted)).isTrue();
  }

  /**
   * The maximum number of solutions of the other conditions which {@link #filteredSolutions} filters.
   */
  private static final int FILTERED_SOLUTIONS_LIMIT = 10000;

  /**
   * Solve a conjunction whose conditions with a function of the variables, which isn't a sum,
   * product or power, can't be solved: the other conditions are solved, and those of their finitely
   * many solutions are kept which fulfill the set aside conditions, like <code>GCD(r, s) == 1</code>.
   *
   * <p>
   * The other conditions are solved with at most {@link #FILTERED_SOLUTIONS_LIMIT} solutions; if
   * they have more, the filtered list would be incomplete and the call is left unevaluated.
   *
   * @param maxRoots the maximum number of returned solutions
   * @param method the value of the <code>Method</code> option
   * @return {@link F#NIL} if there are no such conditions, the other conditions have no finite list
   *         of at most {@link #FILTERED_SOLUTIONS_LIMIT} solutions, or a set aside condition is
   *         undecided for a solution
   */
  private static @AllowNIL IExpr filteredSolutions(IAST and, IAST variables, ISymbol domain,
      int maxRoots, IExpr method, EvalEngine engine) {
    IASTAppendable rest = F.ast(S.And, and.argSize());
    IASTAppendable filters = F.ast(S.And, and.argSize());
    for (IExpr condition : and) {
      if (isFilterCondition(condition, variables)) {
        filters.append(condition);
      } else {
        rest.append(condition);
      }
    }
    if (filters.argSize() == 0 || rest.argSize() == 0) {
      return F.NIL;
    }
    IASTAppendable restSolve = F.ast(S.Solve, 5);
    restSolve.append(rest.oneIdentity1());
    restSolve.append(variables);
    restSolve.append(domain);
    restSolve.append(F.Rule(S.MaxRoots, F.ZZ(FILTERED_SOLUTIONS_LIMIT + 1)));
    if (!method.isAutomatic()) {
      restSolve.append(F.Rule(S.Method, method));
    }
    IExpr solutions = engine.evaluate(restSolve);
    if (!solutions.isList() || solutions.argSize() > FILTERED_SOLUTIONS_LIMIT
        || !((IAST) solutions).forAll(e -> e.isListOfRules())) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(Math.min(solutions.argSize(), maxRoots));
    for (IExpr solution : (IAST) solutions) {
      engine.checkTimeLimit();
      IExpr value = engine.evalQuiet(F.ReplaceAll(filters, solution));
      if (value.isTrue()) {
        result.append(solution);
      } else if (!value.isFalse()) {
        return F.NIL;
      }
    }
    return result.argSize() > maxRoots ? result.subList(1, maxRoots + 1) : result;
  }

  /**
   * <code>true</code> if <code>condition</code> contains a function of the <code>variables</code>
   * which is no sum, product, power, relation or logical connective.
   */
  private static boolean isFilterCondition(IExpr condition, IAST variables) {
    return !condition.isFree(e -> {
      if (!e.isAST() || e.isPlus() || e.isTimes() || e.isPower() || e.isList()) {
        return false;
      }
      IExpr head = e.head();
      if (head == S.Equal || head == S.Unequal || head == S.Less || head == S.LessEqual
          || head == S.Greater || head == S.GreaterEqual || head == S.Inequality
          || head == S.And || head == S.Or || head == S.Not || head == S.Element) {
        return false;
      }
      return !e.isFree(v -> variables.contains(v), false);
    }, false);
  }

  /**
   * Solve the given equations and inequations for {@link S#Integers} or {@link S#Primes} domains.
   *
   * @param ast
   * @param equationVariables
   * @param userDefinedVariables
   * @param maximumNumberOfResults
   * @param domain {@link S#Integers} or {@link S#Primes}
   * @param engine
   * @return
   */
  /**
   * Solve a single univariate polynomial equation over the integers <em>exactly</em>.
   *
   * <p>
   * Every integer root of a polynomial with integer coefficients divides its constant term
   * (rational root theorem), so the candidates can be enumerated exactly and the result is
   * complete. A finite-domain constraint solver, by contrast, is only complete inside the box it
   * happens to search: outside that box it can neither find a root nor prove that none exists, so
   * it may report the empty set for a system that does have integer solutions - which is what
   * <code>Solve(-4-4*x+x^4+x^5==0, x, Integers)</code> used to do even though <code>x == -1</code>
   * is a root.
   *
   * <p>
   * A zero constant term is handled by treating the factored-out <code>x^k</code> separately, which
   * contributes the root <code>0</code>. Additional inequality constraints are applied as a filter
   * afterwards.
   *
   * @param equationsAndInequations the equations and inequality constraints
   * @param equationVariables the variables occurring in the equations
   * @param userDefinedVariables the variables the user asked to solve for
   * @param maximumNumberOfResults the maximum number of results to return
   * @param engine the evaluation engine
   * @return the (possibly empty) list of solution lists, or {@link F#NIL} if this isn't a single
   *         univariate polynomial equation with rational coefficients
   */
  private static IExpr solveIntegersPolynomial(IAST equationsAndInequations, IAST equationVariables,
      IAST userDefinedVariables, int maximumNumberOfResults, boolean multiplicities,
      EvalEngine engine) {
    if (userDefinedVariables.argSize() != 1 || equationVariables.argSize() != 1
        || !equationVariables.arg1().isSymbol()
        || !userDefinedVariables.arg1().equals(equationVariables.arg1())) {
      return F.NIL;
    }
    final IExpr variable = equationVariables.arg1();
    IExpr equation = F.NIL;
    IASTAppendable constraints = F.ListAlloc();
    for (int i = 1; i < equationsAndInequations.size(); i++) {
      IExpr expr = equationsAndInequations.get(i);
      if (expr.isEqual() && expr.isAST2()) {
        if (equation.isPresent()) {
          return F.NIL; // more than one equation is not handled here
        }
        equation = F.Subtract(expr.first(), expr.second());
      } else if (expr.isRelationalBinary()) {
        constraints.append(expr);
      } else {
        return F.NIL;
      }
    }
    if (equation.isNIL()) {
      return F.NIL;
    }
    java.util.List<IInteger> roots = PolynomialsUtils.integerRoots(equation, variable, engine);
    if (roots == null) {
      return F.NIL;
    }
    if (!multiplicities) {
      // a root of multiplicity k is listed k times, also if it is filtered by constraints
      roots = new ArrayList<IInteger>(new TreeSet<IInteger>(roots));
    }
    IASTAppendable result = F.ListAlloc(roots.size());
    for (IExpr root : roots) {
      boolean satisfiesConstraints = true;
      for (int i = 1; i < constraints.size(); i++) {
        if (!engine.evaluate(F.subst(constraints.get(i), variable, root)).isTrue()) {
          satisfiesConstraints = false;
          break;
        }
      }
      if (satisfiesConstraints) {
        result.append(F.list(F.Rule(variable, root)));
        if (maximumNumberOfResults > 0 && result.argSize() >= maximumNumberOfResults) {
          break;
        }
      }
    }
    return result;
  }

  /**
   * Test whether a two variable equation has finitely many integer solutions, and few enough of
   * them to report.
   *
   * @param polynomial the left hand side of an equation whose right hand side is zero
   * @param variables the two unknowns
   * @param limit the largest number of solutions to accept
   */
  private static boolean isFiniteQuadratic(IExpr polynomial, IAST variables, int limit,
      EvalEngine engine) {
    java.math.BigInteger[] coefficients =
        QuadraticDiophantine.coefficients(polynomial, variables.arg1(), variables.arg2(), engine);
    if (coefficients == null) {
      return false;
    }
    return QuadraticDiophantine.finiteSolutions(coefficients[0], coefficients[1], coefficients[2],
        coefficients[3], coefficients[4], coefficients[5], limit) != null;
  }

  /**
   * The integer solutions of one quadratic equation in two unknowns and at least one condition on
   * them, if the equation has finitely many solutions: each of them is tested against the
   * conditions.
   *
   * @param equationsAndInequations the equation and the conditions
   * @param equationVariables the variables occurring in them
   * @param userDefinedVariables the variables to solve for
   * @param maximumNumberOfResults the largest number of solutions to report
   * @param primes if <code>true</code> only solutions in prime numbers are reported
   * @return the sorted list of solutions, possibly empty, or {@link F#NIL} if the system has
   *         another form, the equation has infinitely many solutions or a condition isn't decided
   */
  @AllowNIL
  private static IAST finiteQuadraticSolutions(IAST equationsAndInequations,
      IAST equationVariables, IAST userDefinedVariables, int maximumNumberOfResults,
      boolean primes, EvalEngine engine) {
    if (equationVariables.argSize() != 2 || userDefinedVariables.argSize() != 2
        || !equationVariables.forAll(v -> userDefinedVariables.contains(v))) {
      return F.NIL;
    }
    IExpr equation = F.NIL;
    IASTAppendable conditions = F.ListAlloc();
    for (IExpr part : equationsAndInequations) {
      if (part.isEqual() && equation.isNIL()) {
        equation = part;
      } else if (part.isComparatorFunction() && !part.isEqual()) {
        conditions.append(part);
      } else {
        return F.NIL;
      }
    }
    if (equation.isNIL() || conditions.argSize() == 0) {
      // a single equation is enumerated by the Diophantine solvers
      return F.NIL;
    }
    IExpr x = equationVariables.arg1();
    IExpr y = equationVariables.arg2();
    IExpr polynomial =
        engine.evaluate(F.Expand(F.Subtract(equation.first(), equation.second())));
    java.math.BigInteger[] c = QuadraticDiophantine.coefficients(polynomial, x, y, engine);
    if (c == null) {
      return F.NIL;
    }
    java.util.List<java.math.BigInteger[]> points =
        QuadraticDiophantine.finiteSolutions(c[0], c[1], c[2], c[3], c[4], c[5], 10000);
    if (points == null) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(points.size());
    for (java.math.BigInteger[] point : points) {
      engine.checkTimeLimit();
      if (primes && !(point[0].signum() > 0 && point[0].isProbablePrime(32)
          && point[1].signum() > 0 && point[1].isProbablePrime(32))) {
        continue;
      }
      IAST rules = F.list(F.Rule(x, F.ZZ(point[0])), F.Rule(y, F.ZZ(point[1])));
      boolean holds = true;
      for (IExpr condition : conditions) {
        IExpr value = engine.evaluate(F.subst(condition, rules));
        if (value.isFalse()) {
          holds = false;
          break;
        }
        if (!value.isTrue()) {
          return F.NIL;
        }
      }
      if (holds) {
        result.append(rules);
      }
    }
    EvalAttributes.sort(result);
    if (maximumNumberOfResults > 0 && result.argSize() > maximumNumberOfResults) {
      return result.copyUntil(maximumNumberOfResults + 1);
    }
    return result;
  }

  public static IExpr solveIntegers(final IAST ast, IAST equationVariables,
      IAST userDefinedVariables, int maximumNumberOfResults, ISymbol domain, EvalEngine engine) {
    return solveIntegers(ast, equationVariables, userDefinedVariables, maximumNumberOfResults,
        domain, false, S.Automatic, engine);
  }

  public static IExpr solveIntegers(final IAST ast, IAST equationVariables,
      IAST userDefinedVariables, int maximumNumberOfResults, ISymbol domain,
      boolean allowParametricSolution, EvalEngine engine) {
    return solveIntegers(ast, equationVariables, userDefinedVariables, maximumNumberOfResults,
        domain, allowParametricSolution, S.Automatic, engine);
  }

  /**
   * @param allowParametricSolution if <code>true</code>, an unbounded linear Diophantine equation
   *        may be answered with its closed-form solution family instead of enumerated solutions.
   *        Callers that need concrete instances - {@link S#FindInstance}, or a {@link S#Solve} call
   *        which asked for a specific finite number of results via {@link S#MaxRoots} - pass
   *        <code>false</code> and get the enumeration.
   * @param method the value of the {@link S#Method} option: <code>"ORTools"</code> searches with
   *        the CP-SAT solver of the <code>matheclipse-or-tools</code> module where the choco-solver
   *        search is used otherwise
   */
  public static IExpr solveIntegers(final IAST ast, IAST equationVariables,
      IAST userDefinedVariables, int maximumNumberOfResults, ISymbol domain,
      boolean allowParametricSolution, IExpr method, EvalEngine engine) {
    final IExpr solutions = solveIntegersBySearch(ast, equationVariables, userDefinedVariables,
        maximumNumberOfResults, domain, allowParametricSolution, method, engine);
    if (solutions.isNIL() && allowParametricSolution && domain == S.Integers
        && (ast.topHead() == S.Solve || ast.topHead() == S.SolveValues)
        && userDefinedVariables.forAll(v -> v.isVariable())) {
      final IExpr statement = ast.arg1().isList() //
          ? ((IAST) ast.arg1()).setAtCopy(0, S.And)
          : ast.arg1();
      if (!equationVariables.forAll(v -> !v.isVariable() || userDefinedVariables.contains(v))) {
        return parametricLatticeRules(statement, equationVariables, userDefinedVariables, engine);
      }
      final IExpr reduced = TimeLimits.evaluateOrNil(
          F.Reduce(statement, userDefinedVariables, S.Integers), INTEGER_REDUCE_LIMIT);
      if (reduced.isPresent() && reduced.isFree(S.Reduce)) {
        return IntegerSystem.toRules(reduced, userDefinedVariables, engine);
      }
    }
    return solutions;
  }

  /**
   * The integer solutions of linear equations with parameters. The condition of a solution also has
   * the values of the parameters: <code>4*x+7*y==c</code> has the solutions
   * <code>x -> 2*C(1)+7*C(2), y -> -C(1)-4*C(2)</code> for <code>c==C(1)</code>.
   *
   * @return {@link F#NIL} if the system isn't of this kind
   */
  private static @AllowNIL IExpr parametricLatticeRules(IExpr statement, IAST equationVariables,
      IAST variables, EvalEngine engine) {
    final IAST equations = statement.isAnd() ? (IAST) statement : F.list(statement);
    if (!equations.forAll(equation -> equation.isEqual()
        && equation.isAST2()
        && isRationalLinear(F.Subtract(equation.first(), equation.second()), equationVariables,
            engine))) {
      return F.NIL;
    }
    return GeneratedConstants.solveWithGiven(F.binaryAST2(S.Solve, statement, variables), S.C,
        engine, problem -> {
          final IExpr reduced = TimeLimits.evaluateOrNil(
              F.Reduce(problem.arg1(), problem.arg2(), S.Integers), INTEGER_REDUCE_LIMIT);
          return reduced.isPresent() && reduced.isFree(S.Reduce)
              ? IntegerSystem.toRules(reduced, (IAST) problem.arg2(), engine)
              : F.NIL;
        });
  }

  /** Whether <code>expr</code> is linear in the variables, with rational coefficients. */
  private static boolean isRationalLinear(IExpr expr, IAST variables, EvalEngine engine) {
    final IExpr sum = engine.evaluate(F.Expand(expr));
    return (sum.isPlus() ? (IAST) sum : F.list(sum)).forAll(term -> {
      final IExpr monomial = term.isTimes() && term.first().isRational() //
          ? ((IAST) term).rest().oneIdentity1()
          : term;
      return monomial.isRational() || variables.contains(monomial);
    });
  }

  /** The limit in milliseconds for the reduction of a system over the integers. */
  private static final long INTEGER_REDUCE_LIMIT = 8000L;

  /**
   * The solutions which are found by the methods for polynomials, and by a search in a box.
   *
   * @return {@link F#NIL} if there is no solution in the box and it isn't proved that there is
   *         none, or if all the solutions were asked for and they aren't known to lie in the box
   */
  private static @AllowNIL IExpr solveIntegersBySearch(final IAST ast, IAST equationVariables,
      IAST userDefinedVariables, int maximumNumberOfResults, ISymbol domain,
      boolean allowParametricSolution, IExpr method, EvalEngine engine) {
    if (!userDefinedVariables.isEmpty()) {
      // a condition which evaluated to True or False is no unknown
      equationVariables = equationVariables.select(x -> !x.isTrue() && !x.isFalse());
      // the constraint solver at the end also takes Not, Xor and Implies terms
      IAST equationsAndInequations = Validate.checkEquationsAndInequations(ast, 1, false, true);
      if (equationsAndInequations.isEmpty()) {
        return F.NIL;
      }
      if (equationsAndInequations.exists(x -> x.isFalse())) {
        // a condition which never holds
        return F.CEmptyList;
      }
      try {
        // Exact path first: a single univariate polynomial equation has a finite, exactly
        // computable set of integer roots, so it never needs a (necessarily bounded, and therefore
        // incomplete) constraint-solver search.
        // a Solve call lists a root of multiplicity k k times, FindInstance lists distinct values
        IExpr exactResult = solveIntegersPolynomial(equationsAndInequations, equationVariables,
            userDefinedVariables, maximumNumberOfResults, allowParametricSolution, engine);
        if (exactResult.isPresent()) {
          return exactResult;
        }

        if (allowParametricSolution && domain == S.Integers
            && equationsAndInequations.argSize() == 1 && equationsAndInequations.arg1().isEqual()
            && equationVariables.forAll(v -> userDefinedVariables.contains(v))) {
          // a product of linear factors like x^2-4*y^2==0: a family of solutions for each of them
          IAST lines =
              LinearFactors.solve(equationsAndInequations.arg1(), userDefinedVariables, engine);
          if (lines.isPresent()) {
            if (lines.exists(rules -> rules.argSize() < userDefinedVariables.argSize()
                && rules.isFree(S.ConditionalExpression))) {
              // Equations may not give solutions for all "solve" variables.
              Errors.printMessage(ast.topHead(), "svars", F.CEmptyList, engine);
            }
            return lines;
          }
        }

        // A system of linear equations has a lattice of solutions, which is infinite whenever
        // there are more unknowns than independent equations. Enumerating a prefix of it out of a
        // default search box is an arbitrary answer, so the family is returned in closed form.
        // The engine also proves the absence of a solution from the coefficients themselves,
        // which the constraint solver can only do by exhausting its box.
        // true if an empty result of the box search below proves nothing
        boolean emptyUnproved = false;
        IntegerSolveResult exact =
            IntegerReduceEngine.solve(equationsAndInequations, userDefinedVariables, domain);
        switch (exact.kind()) {
          case INFEASIBLE:
            return F.CEmptyList;
          case FINITE:
            return checkDomain(Emitter.tuplesToRules(exact, IntegerDomain.of((ISymbol) domain)),
                domain, maximumNumberOfResults);
          case PARAMETRIC:
            if (allowParametricSolution) {
              return Emitter.latticeSolveRules(exact.family(), exact.untouched(),
                  IntegerDomain.INTEGERS);
            }
            // the caller asked for a specific number of individual solutions, so fall through to
            // the enumeration below
            break;
          case UNSUPPORTED:
            if (ast.topHead() == S.FindInstance) {
              // instances need not be all the solutions: the search below may find some, but
              // finding none in its box doesn't prove that there are none
              emptyUnproved = true;
              break;
            }
            // the condition is integer arithmetic whose solution set was not proved finite.
            // Enumerating a search box would answer a different question, and answering the empty
            // set would be plainly wrong, so the expression stays unevaluated.
            return F.NIL;
          default:
            break;
        }

        if (domain == S.Integers || domain == S.Primes) {
          // a quadratic equation in two unknowns with finitely many solutions, which the
          // conditions filter; a box search can't prove that none of them is left
          IAST finite = finiteQuadraticSolutions(equationsAndInequations, equationVariables,
              userDefinedVariables, maximumNumberOfResults, domain == S.Primes, engine);
          if (finite.isPresent()) {
            return finite;
          }
        }

        if (ast.topHead() == S.Solve
            && equationVariables.exists(v -> !userDefinedVariables.contains(v))) {
          // a free parameter like a in a*x+b==0 isn't an unknown: a search over a box of its
          // values would answer a different question and cut off an infinite set
          return F.NIL;
        }

        if (ToggleFeature.SOLVE_DIOPHANTINE) {
          if (equationsAndInequations.argSize() == 1) {
            IExpr eq1 = equationsAndInequations.arg1();
            if (eq1.isEqual() && eq1.second().isZero() && equationVariables.argSize() == 2) {
              // A quadratic equation in two unknowns usually has infinitely many solutions: a Pell
              // equation, a parabola and a pair of lines all carry infinite families. Unless the
              // caller asked for a specific number of individual solutions, only a solution set
              // proved finite may be reported.
              if (allowParametricSolution && !isFiniteQuadratic(eq1.first(), equationVariables,
                  maximumNumberOfResults, engine)) {
                return F.NIL;
              }
              IAST diophantineResult = NumberTheory.diophantinePolynomial(eq1.first(),
                  equationVariables, maximumNumberOfResults);
              if (diophantineResult.isPresent()) {
                return diophantineResult;
              }
            }
          }
        }

        if (OptimizationMethod.useORTools(ast.topHead(), method,
            IIntegerConstraintSolver.isAvailable(), engine)) {
          // the CP-SAT search isn't proved to be complete: all the solutions aren't enumerated
          IAST resultList = IIntegerConstraintSolver.get().solve(equationsAndInequations,
              equationVariables, userDefinedVariables,
              maximumNumberOfResults == Integer.MAX_VALUE ? ChocoConvert.UNPROVED_RESULT_LIMIT
                  : maximumNumberOfResults,
              domain,
              ChocoConvert.CHOCO_MIN_VALUE, ChocoConvert.CHOCO_MAX_VALUE, engine);
          if (resultList.isPresent()) {
            if (resultList.isEmpty()) {
              return emptyUnproved ? F.NIL : resultList;
            }
            resultList = resultList.copy();
            EvalAttributes.sort((IASTMutable) resultList);
            return resultList;
          }
          // a system the CP-SAT model can't express: the choco-solver search below
        }
        try {
          IAST resultList = ChocoConvert.integerSolve(equationsAndInequations, equationVariables,
              userDefinedVariables, maximumNumberOfResults, domain, engine);
          if (resultList.isPresent()) {
            if (resultList.isEmpty() && emptyUnproved) {
              return F.NIL;
            }
            EvalAttributes.sort((IASTMutable) resultList);
            return resultList;
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // the constraint solver could not build a model for this system; fall through
          // rather than report a stack trace
        }
        final IntegerDomain integerDomain = IntegerDomain.of(domain);
        if (integerDomain == IntegerDomain.INTEGERS || integerDomain == IntegerDomain.PRIMES) {
          // the search found no solution in its box, which doesn't prove that there is none
          IAST exactSolutions = PolynomialSystem.solveIntegers(equationsAndInequations,
              userDefinedVariables, integerDomain, engine);
          if (exactSolutions.isPresent()) {
            return maximumNumberOfResults > 0
                && exactSolutions.argSize() > maximumNumberOfResults
                    ? exactSolutions.subList(1, maximumNumberOfResults + 1)
                    : exactSolutions;
          }
        }
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
    }
    return F.NIL;
  }

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    final IExpr head =
        SolveOptions.of(SolveOptions.SOLVE_KEYS, options).generatedParameters();
    final IExpr result = OptionArgs.withOptionAsGlobal(options[0],
        () -> GeneratedConstants.solve(ast.arg1(), ast.argSize() >= 2 ? ast.arg2() : F.NIL, head,
            engine, () -> solutions(ast, argSize, options, engine, originalAST)));
    if (!result.isListOfLists()) {
      return result;
    }
    final IExpr assumptions = OptionArgs.determineAssumptions(options[0]);
    return assumptions.isAST() ? withoutViolatedAssumptions((IAST) result, assumptions, engine)
        : result;
  }

  /**
   * The <code>solutions</code> without the ones which contradict the option
   * <code>Assumptions</code> or <code>$Assumptions</code>: <code>x-&gt;-2</code> is no solution
   * for <code>x&gt;0</code>.
   */
  private static IExpr withoutViolatedAssumptions(IAST solutions, IExpr assumptions,
      EvalEngine engine) {
    return solutions.removeIf(solution -> solution.forAll(x -> x.isRule())
        && engine.evalQuiet(F.subst(assumptions, (IAST) solution)).isFalse());
  }

  private @AllowNIL IExpr solutions(IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    final boolean isModular =
        !SolveOptions.of(SolveOptions.SOLVE_KEYS, options).modulus().isZero();
    if (ast.argSize() < 2 || argSize == 1) {
      if (argSize == 1 && !isModular) {
        final IAST variables = VariablesSet.getAlgebraicVariables(ast.arg1(), false);
        if (variables.isNonEmptyList()) {
          final IExpr everywhere = solveWithoutEquations(ast.arg1(), variables, false, engine);
          if (everywhere.isPresent()) {
            return everywhere;
          }
        }
      }
      return evaluateSolve(ast, argSize, options, engine, originalAST);
    }
    if (argSize <= 3 && isRestrictingParameters(ast.arg1(), ast.arg2())) {
      final IExpr modulus = SolveOptions.of(SolveOptions.SOLVE_KEYS, options).modulus();
      final boolean hasOrdering = !ast.arg1().isFree(x -> SolveConditions.isOrdering(x), true);
      if (!modulus.isZero() && (hasOrdering || !modulus.isInteger() || modulus.isNegative())) {
        return evaluateSolve(ast, argSize, options, engine, originalAST);
      }
      if (hasOrdering || !modulus.isZero()) {
        // When parameter values satisfy the condition `1`, the solution set contains a
        // full-dimensional component; use Reduce for complete solution information.
        Errors.printMessage(S.Solve, "fdimc", F.list(ast.arg1()), engine);
      }
      return F.CEmptyList;
    }
    if (argSize >= 3 && (ast.arg2().isVariable() || ast.arg2().isNonEmptyList()
        && ((IAST) ast.arg2()).forAll(v -> v.isVariable()))) {
      final IExpr sign = signOfDomain(ast.arg3(), ast.arg2());
      if (sign.isPresent()) {
        // the integers of one sign
        final IExpr system =
            ast.arg1().isList() ? ((IAST) ast.arg1()).apply(S.And) : ast.arg1();
        return engine.evaluate(
            originalAST.setAtCopy(1, F.And(system, sign)).setAtCopy(3, S.Integers));
      }
    }
    if (argSize == 2 || argSize == 3 && ast.arg3() == S.Reals) {
      final IExpr absolute = solveInAbs(ast, options, originalAST, engine);
      if (absolute.isPresent()) {
        return absolute;
      }
      if (argSize == 2) {
        final IExpr radicand = radicandEquation(ast.arg1(), ast.arg2(), engine);
        if (radicand.isPresent()) {
          return engine.evaluate(originalAST.setAtCopy(1, radicand));
        }
      }
    }
    final IExpr system = withoutNestedConjunctions(ast.arg1());
    if (system.isPresent()) {
      return engine.evaluateNIL(originalAST.setAtCopy(1, system));
    }
    final IExpr variable = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
    final boolean everyRoot =
        isEveryRootWanted(SolveOptions.of(SolveOptions.SOLVE_KEYS, options));
    final boolean complexOrReal =
        argSize == 2 || argSize == 3 && (ast.arg3() == S.Reals || ast.arg3() == S.Complexes);
    if (!ast.arg1().isFree(x -> x.isAST(S.Unequal) && x.argSize() > 2, true)) {
      return engine.evaluateNIL(
          originalAST.setAtCopy(1, Reduce.withPairsOfInequations(ast.arg1())));
    }
    if (complexOrReal && !isModular) {
      final IExpr everywhere = solveWithoutEquations(ast.arg1(), ast.arg2().makeList(),
          argSize == 3 && ast.arg3() == S.Reals, engine);
      if (everywhere.isPresent()) {
        return everywhere;
      }
    }
    if (complexOrReal && everyRoot) {
      final IExpr different = solveWithInequations(ast, originalAST,
          argSize == 3 && ast.arg3() == S.Reals, engine);
      if (different.isPresent()) {
        return different;
      }
    }
    if (complexOrReal && everyRoot && variable.isVariable()) {
      final boolean reals = argSize == 3 && ast.arg3() == S.Reals;
      final IExpr members =
          rulesOf(PeriodicRegion.reduceWithConditions(ast.arg1(), variable, reals, engine),
              variable);
      if (members.isPresent()) {
        return members;
      }
      final IExpr equation = ast.arg1().isList1() ? ast.arg1().first() : ast.arg1();
      if (!reals && equation.isEqual() && equation.argSize() == 2) {
        // Log(x)-Log(5-x)==I*Pi
        final IExpr f = F.Subtract(equation.first(), equation.second());
        final IAST roots = LogarithmicEquation.roots(f, variable, polynomial -> RootsFunctions
            .rootsOfVariable(polynomial, F.C1, F.list(variable), false, engine), engine);
        if (roots.isPresent()) {
          return roots.map(root -> F.list(F.Rule(variable, root)));
        }
        if (LogarithmicEquation.identity(f, variable, engine).isPresent()) {
          return F.list(F.CEmptyList);
        }
      }
      if (isSystemWithFunctions(ast.arg1(), variable)) {
        // the common solutions of equations with infinitely many solutions
        final IExpr conjunction =
            ast.arg1().isList() ? ((IAST) ast.arg1()).apply(S.And) : ast.arg1();
        final IExpr common = rulesOf(TimeLimits.callOrNil(engine,
            () -> engine.evalQuiet(
                F.ternaryAST3(S.Reduce, conjunction, variable, reals ? S.Reals : S.Complexes)),
            PIECEWISE_REDUCE_MILLIS), variable);
        if (common.isPresent()) {
          return common;
        }
      }
      if ((argSize == 2 || ast.arg3() == S.Reals) && ast.arg1().isFree(IExpr::isInexactNumber, true)
          && !ast.arg1().isFree(x -> x.isAST(S.Surd, 3) && !x.isFree(variable), false)) {
        // a real root exists for real numbers only
        final IExpr real = reducedRealSolutions(ast.arg1(), variable, true, engine);
        if (real.isPresent()) {
          return real;
        }
      }
    }
    if (!ast.arg1().isFree(Solve::isSeriesEquation, true)) {
      // two power series are equal if their coefficients are
      final IExpr coefficients = engine.evaluate(F.unaryAST1(S.LogicalExpand,
          ast.arg1().isList() ? ((IAST) ast.arg1()).apply(S.And) : ast.arg1()));
      return coefficients.isFree(Solve::isSeriesEquation, true)
          ? engine.evaluateNIL(originalAST.setAtCopy(1, coefficients))
          : F.NIL;
    }
    if (everyRoot) {
      final IExpr factors = DataPrecision.solveFactors(ast.arg1(), ast.arg2(), engine,
          equation -> engine.evaluate(originalAST.setAtCopy(1, equation)));
      if (factors.isPresent()) {
        return factors;
      }
    }
    if (complexOrReal && variable.isVariable()
        && isAllRootsWanted(SolveOptions.of(SolveOptions.SOLVE_KEYS, options))) {
      final IExpr real = realLambertSolutions(ast.arg1(), variable,
          argSize == 3 && ast.arg3() == S.Reals,
          () -> withSignedRoots(evaluateSolve(ast, argSize, options, engine, originalAST), engine),
          engine);
      if (real.isPresent()) {
        return real;
      }
    }
    final Supplier<IExpr> general =
        () -> withSignedRoots(DataPrecision.solve(ast.arg1(), ast.arg2(), engine,
            () -> evaluateSolve(ast, argSize, options, engine, originalAST)), engine);
    if (complexOrReal && everyRoot && !isModular && variable.isVariable()) {
      final IExpr inexact = NSolve.solveInexact(SolveOptions.of(SolveOptions.SOLVE_KEYS, options),
          argSize < ast.argSize() ? ast.copyUntil(argSize + 1) : ast, general, engine);
      if (inexact == S.$Failed) {
        // The system cannot be solved with the methods available to Solve.
        return Errors.printMessage(ast.topHead(), "nsmet", F.list(ast.topHead()), engine);
      }
      if (inexact.isPresent()) {
        return inexact;
      }
    }
    final IExpr solutions = general.get();
    if (complexOrReal && everyRoot && variable.isVariable()
        && isDoubtfulTrigonometricResult(solutions, ast.arg1(), variable)) {
      final IExpr real = reducedRealSolutions(ast.arg1(), variable,
          argSize == 3 && ast.arg3() == S.Reals, engine);
      if (real.isPresent()) {
        return real;
      }
    }
    return solutions;
  }

  /**
   * The real solutions of an equation with a power of the variable and an exponential or a logarithm
   * of it, if the rules for inverse functions see only some of them:
   * <code>E^(-x^2)==x^2</code> has two real solutions, <code>(3-x)*E^x==3</code> has
   * <code>0</code> and <code>3+ProductLog(-3/E^3)</code>. Inequalities of the variable select among
   * them.
   *
   * @param real the domain is <code>Reals</code>
   * @param evaluation the solutions from the general methods
   * @return the solutions of the general methods for the domain <code>Reals</code>, or
   *         {@link F#NIL} for other domains, if the general methods have as many solutions;
   *         {@link F#NIL} if the system isn't of this form
   */
  static @AllowNIL IExpr realLambertSolutions(IExpr system, IExpr variable, boolean real,
      Supplier<IExpr> evaluation, EvalEngine engine) {
    final IAST relations =
        system.isAnd() || system.isList() ? (IAST) system : F.List(system);
    if (relations.count(x -> x.isAST(S.Equal, 3)) != 1
        || !relations.forAll(x -> x.isAST(S.Equal, 3) || SolveConditions.isOrdering(x))
        || !system.isFree(x -> x.isInexactNumber(), true)
        || system.isFree(x -> x.isLog() || x.isPower() && !x.exponent().isFree(variable), false)) {
      return F.NIL;
    }
    final IAST equation = (IAST) relations.select(x -> x.isAST(S.Equal, 3)).first();
    final IAST roots = LambertEquation
        .realRoots(F.Subtract(equation.arg1(), equation.arg2()), variable, engine);
    if (roots.isNIL()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(roots.argSize());
    for (IExpr root : roots) {
      boolean valid = true;
      for (IExpr relation : relations) {
        if (relation != equation) {
          final IExpr value = engine.evalQuiet(F.subst(relation, variable, root));
          if (!value.isTrue() && !value.isFalse()) {
            return F.NIL;
          }
          valid &= value.isTrue();
        }
      }
      if (valid) {
        result.append(F.list(F.Rule(variable, root)));
      }
    }
    if (result.isEmpty()) {
      return real || relations.argSize() > 1 ? result : F.NIL;
    }
    final IExpr solutions = engine.withQuietMode(evaluation);
    if (solutions.isListOfLists() && (((IAST) solutions).argSize() >= result.argSize()
        || !solutions.isFree(S.ConditionalExpression, true))) {
      // real solutions need no message about lost ones
      return real ? solutions : F.NIL;
    }
    if (!real && relations.argSize() == 1) {
      // there may be complex solutions, too
      Errors.printMessage(S.InverseFunction, "ifun", F.CEmptyList, engine);
    }
    return result;
  }

  /**
   * The solutions of a system of equations and inequations <code>u!=v</code>: the solutions of the
   * equations, each under the condition that it fulfills the inequations. The values of a family
   * lose one integer <code>C(1)</code> at most. Systems of polynomials with as many equations as
   * variables are left to the elimination.
   *
   * @return {@link F#NIL} if the system has other relations or its equations aren't solved
   */
  private static @AllowNIL IExpr solveWithInequations(IAST ast, IAST originalAST, boolean reals,
      EvalEngine engine) {
    final IExpr system = ast.arg1();
    if (!system.isAnd() && !system.isList() || system.isFree(S.Unequal, true)) {
      return F.NIL;
    }
    final IAST variables = ast.arg2().makeList();
    final IASTAppendable equations = F.AndAlloc(system.argSize());
    final IASTAppendable inequations = F.ListAlloc(system.argSize());
    for (IExpr relation : (IAST) system) {
      if (relation.isAST(S.Equal, 3)) {
        equations.append(relation);
      } else if (relation.isAST(S.Unequal, 3)) {
        inequations.append(relation);
      } else {
        return F.NIL;
      }
    }
    if (equations.isEmpty() || inequations.isEmpty()
        || !variables.forAll(x -> x.isVariable() && !equations.isFree(x, true))) {
      return F.NIL;
    }
    final boolean isPolynomial = equations.forAll(
        x -> x.first().isPolynomial(variables) && x.second().isPolynomial(variables));
    if (isPolynomial && equations.argSize() >= variables.argSize()
        && !(reals && inequations.has(x -> x.isComplex() || x.isComplexNumeric(), false))) {
      return F.NIL;
    }
    final IExpr solutions =
        engine.evalQuiet(originalAST.setAtCopy(1, equations.oneIdentity1()));
    if (solutions.isEmptyList()) {
      return solutions;
    }
    if (!solutions.isListOfLists()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(solutions.argSize());
    for (IExpr solution : (IAST) solutions) {
      final IAST rules = (IAST) solution;
      if (rules.isEmpty() || !rules.forAll(x -> x.isRule())) {
        return F.NIL;
      }
      final IAST values = F.mapList(rules, rule -> rule.second().isConditionalExpression()
          ? F.Rule(rule.first(), rule.second().first())
          : rule);
      final IASTAppendable conditions = F.AndAlloc(inequations.argSize());
      for (IExpr inequation : inequations) {
        engine.checkTimeLimit();
        final IExpr atSolution = F.subst(inequation, values);
        IExpr condition = Reduce.familyCondition(atSolution, engine);
        if (condition.isNIL()) {
          condition = engine.evaluate(atSolution);
          if (condition.isAST(S.Unequal, 3) && condition.first().isNumericFunction(true)
              && condition.second().isNumericFunction(true)) {
            condition = F.booleSymbol(!F.Subtract(condition.first(), condition.second())
                .eval(engine).isPossibleZero(false));
          }
        }
        if (condition.isAnd()) {
          conditions.appendArgs((IAST) condition);
        } else if (!condition.isTrue()) {
          conditions.append(condition);
        }
      }
      if (conditions.isEmpty()) {
        result.append(rules);
      } else if (!conditions.exists(x -> x.isFalse())) {
        result.append(F.mapList(rules, rule -> {
          final IExpr value = rule.second();
          if (!value.isConditionalExpression()) {
            return F.Rule(rule.first(),
                F.ConditionalExpression(value, conditions.oneIdentity1()));
          }
          final IASTAppendable all = F.AndAlloc(conditions.size());
          all.append(value.second());
          for (IExpr condition : conditions) {
            // C(1)!=0 beside C(1)>=1 says nothing new
            if (!condition.isAST(S.Unequal, 3) || !condition.first().isAST(S.C, 2)
                || !engine.evaluate(
                    F.subst(value.second(), condition.first(), condition.second())).isFalse()) {
              all.append(condition);
            }
          }
          return F.Rule(rule.first(), F.ConditionalExpression(value.first(), all.oneIdentity1()));
        }));
      }
    }
    return engine.evaluate(result);
  }

  /**
   * The solution <code>{{}}</code> of a system without equations, whose solutions near a solution
   * are all the points there: inequations <code>u!=v</code>, and inequalities between polynomials.
   * No variable has values which can be listed then. The inequality <code>t&gt;s</code> needs a
   * real parameter <code>s</code>, so it has no solution for general values of <code>s</code>.
   *
   * @param variables the variables; other symbols are parameters
   * @return {@link F#NIL} for other systems, and for systems which hold for no point or for single
   *         points only
   */
  static @AllowNIL IExpr solveWithoutEquations(IExpr system, IAST variables, boolean reals,
      EvalEngine engine) {
    final IAST relations = system.isAnd() || system.isList() ? (IAST) system : F.list(system);
    if (relations.isEmpty() || !variables.forAll(x -> x.isVariable())
        || !relations.forAll(x -> x.isAST(S.Unequal, 3) || SolveConditions.isOrdering(x))) {
      return F.NIL;
    }
    final IAST symbols = new VariablesSet(system).getVarList();
    final boolean isPolynomial = relations.forAll(relation -> ((IAST) relation)
        .forAll(side -> side.isBuiltInSymbol() && relation.isAST(S.Inequality)
            || side.isPolynomial(symbols)));
    if (!relations.exists(x -> SolveConditions.isOrdering(x))) {
      if (!isPolynomial
          && (reals || !relations.forAll(x -> ((IAST) x)
              .forAll(side -> isAnalytic(side, relations.argSize() > 1))))) {
        return F.NIL;
      }
      // the zeros of an analytic function are isolated or the function is 0
      return relations.exists(x -> F.Subtract(x.first(), x.second()).isPossibleZero(true))
          ? F.NIL
          : fullDimensionalSolution(engine);
    }
    if (!isPolynomial) {
      return F.NIL;
    }
    if (!symbols.forAll(x -> variables.contains(x))) {
      final IAST parameters = symbols.select(x -> !variables.contains(x));
      if (reals || relations.argSize() > 1 || relations.first().argSize() != 2
          || !variables.exists(x -> {
            final IAST relation = (IAST) relations.first();
            final IExpr slope =
                engine.evaluate(F.D(F.Subtract(relation.arg1(), relation.arg2()), x));
            return slope.isNumericFunction(true) && !slope.isPossibleZero(false);
          })) {
        return F.NIL;
      }
      // When parameter values satisfy the condition `1`, the solution set contains a
      // full-dimensional component; use Reduce for complete solution information.
      Errors.printMessage(S.Solve, "fdimc",
          F.list(F.mapList(parameters, x -> F.Element(x, S.Reals)).apply(S.And)
              .oneIdentity(S.True)),
          engine);
      return F.CEmptyList;
    }
    // the points inside t^2<=4, and none for t^2<=0
    final IExpr interior = F.subst(relations.apply(S.And),
        x -> x == S.LessEqual ? S.Less : x == S.GreaterEqual ? S.Greater : F.NIL);
    final IExpr reduced = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(
            F.ternaryAST3(S.Reduce, interior, variables, reals ? S.Reals : S.Complexes)),
        PIECEWISE_REDUCE_MILLIS);
    return reduced.isPresent() && !reduced.isFalse() && reduced.isFree(S.Reduce, true)
        ? fullDimensionalSolution(engine)
        : F.NIL;
  }

  private static IExpr fullDimensionalSolution(EvalEngine engine) {
    // The solution set contains a full-dimensional component; use Reduce for complete solution
    // information.
    Errors.printMessage(S.Solve, "fulldim", F.CEmptyList, engine);
    return F.list(F.CEmptyList);
  }

  /**
   * Whether the expression has only sums, products, powers and elementary functions.
   *
   * @param singleValued without branches: one of <code>Sqrt(t^2)-t</code> and
   *        <code>Sqrt(t^2)+t</code> is 0 at each point, though none of them is 0 everywhere
   */
  private static boolean isAnalytic(IExpr expr, boolean singleValued) {
    if (!expr.isAST()) {
      return true;
    }
    final boolean isElementary = expr.isPlus() || expr.isTimes() || expr.isHyperbolicFunction()
        || expr.isPower()
            && (!singleValued || expr.exponent().isInteger() || expr.base().isNumericFunction(true))
        || expr.isLog() && !singleValued
        || expr.isTrigFunction() && (!singleValued || expr.isSin() || expr.isCos() || expr.isTan());
    return isElementary && ((IAST) expr).forAll(x -> isAnalytic(x, singleValued));
  }

  /**
   * The system as one list without lists and conjunctions inside.
   *
   * @return {@link F#NIL} if there are none
   */
  private static @AllowNIL IExpr withoutNestedConjunctions(IExpr system) {
    if (!system.isList() || !((IAST) system).exists(x -> x.isAnd() || x.isList())
        || !((IAST) system).forAll(x -> x.isAnd() || x.isNonEmptyList() || x.isRelational())) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(system.argSize() + 4);
    appendConjunction((IAST) system, result);
    return result;
  }

  private static void appendConjunction(IAST conjunction, IASTAppendable result) {
    for (IExpr x : conjunction) {
      if (x.isAnd() || x.isList()) {
        appendConjunction((IAST) x, result);
      } else {
        result.append(x);
      }
    }
  }

  /**
   * Whether the exponential form of an equation with circular functions of a real variable has lost
   * its real solutions: there are none, or they are written as <code>-I*Log(...)</code> or with the
   * machine numbers of the roots of a polynomial.
   */
  private static boolean isDoubtfulTrigonometricResult(IExpr solutions, IExpr system,
      IExpr variable) {
    return solutions.isList()
        && (solutions.isEmpty() || !solutions.isFree(IExpr::isInexactNumber, true)
            || !solutions.isFree(x -> x.isLog(), false)
                && !solutions.isFree(x -> x.isComplex() || x.isImaginaryUnit(), false))
        && system.isFree(IExpr::isInexactNumber, true)
        && !system.isFree(x -> x.isAST1() && !x.isFree(variable) && x.isTrigFunction(), false)
        && new VariablesSet(system).getVarList().equals(F.list(variable));
  }

  /**
   * The solutions of an equation of a real variable from its reduced form, which is a finite set of
   * points or the families <code>x==a+b*C(1)</code>.
   *
   * @param real the domain is <code>Reals</code>
   * @return {@link F#NIL} if the variable isn't real or the reduced form is another one
   */
  private static @AllowNIL IExpr reducedRealSolutions(IExpr system, IExpr variable,
      boolean real, EvalEngine engine) {
    final IExpr conjunction = system.isList() ? ((IAST) system).apply(S.And) : system;
    if (!real && (!conjunction.isAnd()
        || !((IAST) conjunction).exists(x -> SolveConditions.isOrdering(x)
            && ((IAST) x).exists(y -> y.equals(variable))))) {
      return F.NIL;
    }
    final IExpr reduced = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.ternaryAST3(S.Reduce, conjunction, variable, S.Reals)),
        PIECEWISE_REDUCE_MILLIS);
    return rulesOf(reduced, variable);
  }

  /**
   * Whether the system has at least two equations in <code>variable</code> alone, and one of them
   * contains a function or an exponential of the variable, like
   * <code>Sin(x)==0&amp;&amp;Cos(x)==1</code> or <code>Abs(x-1)==2&amp;&amp;Im(x)==0</code>.
   */
  private static boolean isSystemWithFunctions(IExpr system, IExpr variable) {
    if (!(system.isAnd() || system.isList())
        || ((IAST) system).count(x -> x.isEqual() && !x.isFree(variable)) < 2) {
      return false;
    }
    return !system.isFree(x -> !x.isFree(variable)
        && (x.isAST1() && ((IAST) x).topHead().hasNumericFunctionAttribute()
            && !x.isAST(S.Re, 2) && !x.isAST(S.Im, 2)
            || x.isPower() && x.base().isFree(variable)),
        false) && system.isFree(IExpr::isInexactNumber, true)
        && new VariablesSet(system).getVarList().equals(F.list(variable));
  }

  /**
   * The rules <code>{{x-&gt;a}, {x-&gt;b+c*C(1)}, ...}</code> of a reduced equation.
   *
   * @return {@link F#NIL} if the reduced form isn't a finite set of points or of families
   */
  static @AllowNIL IExpr rulesOf(IExpr reduced, IExpr variable) {
    if (reduced.isNIL()) {
      return F.NIL;
    }
    final IAST points = PeriodicRegion.pointsOf(reduced, variable);
    if (points.isPresent()) {
      return F.mapList(points, value -> F.list(F.Rule(variable, value)));
    }
    final IASTAppendable result = F.ListAlloc();
    for (IExpr alternative : reduced.isOr() ? (IAST) reduced : F.Or(reduced)) {
      if (alternative.isEqual() && alternative.first().equals(variable)
          && alternative.second().isFree(variable)) {
        result.append(F.list(F.Rule(variable, alternative.second())));
        continue;
      }
      if (!alternative.isAnd()) {
        return F.NIL;
      }
      final int index = ((IAST) alternative).indexOf(x -> (x.isOr() ? (IAST) x : F.Or(x))
          .forAll(y -> y.isEqual() && y.first().equals(variable) && y.second().isFree(variable)));
      if (index <= 0) {
        return F.NIL;
      }
      final IExpr values = ((IAST) alternative).get(index);
      final IExpr condition = ((IAST) alternative).removeAtCopy(index).oneIdentity(S.True);
      for (IExpr value : values.isOr() ? (IAST) values : F.Or(values)) {
        result.append(F.list(F.Rule(variable, F.ConditionalExpression(value.second(),
            F.subst(condition, variable, value.second())))));
      }
    }
    return result;
  }

  /**
   * The solutions <code>-Sqrt(a^2)</code> and <code>Sqrt(a^2)</code> of <code>x</code> as
   * <code>-a</code> and <code>a</code>: they are the same two values for each <code>a</code>.
   */
  private static IExpr withSignedRoots(IExpr solutions, EvalEngine engine) {
    if (!solutions.isList2() || !((IAST) solutions).forAll(x -> x.isList1() && x.first().isRule())
        || !solutions.first().first().first().equals(solutions.second().first().first())) {
      return solutions;
    }
    final IExpr low = solutions.first().first().second();
    final IExpr high = solutions.second().first().second();
    final IExpr[] root = new IExpr[1];
    low.has(x -> {
      if (root[0] == null && x.isSqrt() && x.base().isPower()
          && x.base().exponent().isNumEqualInteger(F.C2) && !x.isNumericFunction(true)) {
        root[0] = x;
      }
      return root[0] != null;
    }, true);
    if (root[0] == null
        || !engine.evaluate(F.subst(low, root[0], F.Negate(root[0]))).equals(high)) {
      return solutions;
    }
    return engine.evaluate(F.subst(solutions, root[0], root[0].base().base()));
  }

  /**
   * Whether the system consists of equations and inequalities between parameters only, like
   * <code>a==b</code> or <code>a&gt;0</code> for the variable <code>x</code>: there is no solution
   * for general values of the parameters.
   */
  private static boolean isRestrictingParameters(IExpr system, IExpr variables) {
    if (system.isAnd() || system.isNonEmptyList()) {
      return ((IAST) system).forAll(x -> isRestrictingParameters(x, variables));
    }
    if (!system.isAST(S.Equal) && !SolveConditions.isOrdering(system)
        || !variables.isSymbol() && !variables.isNonEmptyList()) {
      return false;
    }
    final IAST list = variables.makeList();
    return list.forAll(x -> x.isVariable() && !x.isBuiltInSymbol() && system.isFree(x, true))
        && !new VariablesSet(system).isEmpty();
  }

  /**
   * <code>p==b^2</code> for <code>Sqrt(p)==b</code> with a parameter <code>b</code> and a quadratic
   * polynomial <code>p</code> of <code>x</code> with a linear term, for general values of the
   * parameters.
   */
  private static @AllowNIL IExpr radicandEquation(IExpr equation, IExpr x,
      EvalEngine engine) {
    if (equation.isList1()) {
      equation = equation.first();
    }
    if (!equation.isAST(S.Equal, 3) || !x.isVariable()) {
      return F.NIL;
    }
    final boolean isLeft = equation.first().isSqrt();
    final IExpr root = isLeft ? equation.first() : equation.second();
    final IExpr value = isLeft ? equation.second() : equation.first();
    if (!root.isSqrt() || !value.isFree(x, true) || value.isNumericFunction(true)
        || !root.base().isPolynomial(F.list(x)) || root.base().isPolynomialOfMaxDegree(x, 1)
        || !root.base().isPolynomialOfMaxDegree(x, 2)
        || engine.evaluate(F.Coefficient(root.base(), x)).isZero()) {
      return F.NIL;
    }
    return F.Equal(root.base(), F.Sqr(value));
  }

  /** The condition which <code>domain</code> adds to an integer <code>x</code>. */
  private static @AllowNIL IExpr signOfDomain(IExpr domain, IExpr x) {
    if (x.isList()) {
      return signOfDomain(domain, x.first()).isNIL() ? F.NIL
          : ((IAST) x).map(variable -> signOfDomain(domain, variable)).apply(S.And);
    }
    if (domain == S.PositiveIntegers) {
      return F.Greater(x, F.C0);
    }
    if (domain == S.NonNegativeIntegers) {
      return F.GreaterEqual(x, F.C0);
    }
    if (domain == S.NegativeIntegers) {
      return F.Less(x, F.C0);
    }
    return F.NIL;
  }

  /**
   * Solve a polynomial equation of degree 2 or more in <code>Abs(u)</code> for the absolute value
   * first: only its real roots which aren't negative are values of <code>Abs(u)</code>.
   */
  private static @AllowNIL IExpr solveInAbs(IAST ast, IExpr[] options, IAST originalAST,
      EvalEngine engine) {
    final IExpr x = ast.arg2();
    IExpr equation = ast.arg1();
    if (equation.isList1()) {
      equation = equation.first();
    }
    if (!x.isSymbol() || !equation.isAST(S.Equal, 3)) {
      return F.NIL;
    }
    final IExpr[] absolute = new IExpr[1];
    final ISymbol t = F.Dummy("t");
    final IExpr inAbs = withoutAbs(equation, x, t, absolute);
    if (inAbs.isNIL()) {
      return F.NIL;
    }
    final IExpr polynomial = engine.evaluate(F.Subtract(inAbs.first(), inAbs.second()));
    if (!polynomial.isPolynomial(t) || !polynomial.isFree(IExpr::isInexactNumber, true)
        || !VariablesSet.getAlgebraicVariables(polynomial).equals(F.list(t))
        || engine.evaluate(F.Exponent(polynomial, t)).toIntDefault() < 2) {
      return F.NIL;
    }
    final IExpr roots = engine.evaluate(F.Solve(F.Equal(polynomial, F.C0), t, S.Reals));
    if (!roots.isList()) {
      return F.NIL;
    }
    final TreeSet<IExpr> solutions = new TreeSet<IExpr>();
    for (IExpr root : (IAST) roots) {
      if (!root.isList1() || !root.first().isRuleAST()) {
        return F.NIL;
      }
      final IExpr value = root.first().second();
      if (engine.evalTrue(F.Less(value, F.C0))) {
        continue;
      }
      final IExpr solution =
          engine.evaluate(originalAST.setAtCopy(1, F.Equal(absolute[0], value)));
      if (!solution.isListOfLists() && !solution.isEmptyList()) {
        return F.NIL;
      }
      for (IExpr rules : (IAST) solution) {
        solutions.add(rules);
      }
    }
    final IAST result = F.List(solutions.toArray(new IExpr[0]));
    // every root has up to maxRoots solutions of its own
    final int maxRoots =
        SolveOptions.of(SolveOptions.SOLVE_KEYS, options).maxRoots().toIntDefault();
    return maxRoots >= 1 && maxRoots < result.argSize() ? result.subList(1, maxRoots + 1) : result;
  }

  /**
   * Whether <code>inequation</code> is <code>u != v</code> and no ordering in
   * <code>inequations</code> has a variable in common with it, so that these variables needn't be
   * real.
   */
  private static boolean isInequationOfComplexVariable(IExpr inequation, IAST inequations,
      IAST variables) {
    return inequation.isAST(S.Unequal) && variables.forAll(v -> inequation.isFree(v, true)
        || inequations.forAll(x -> x.isAST(S.Unequal) || x.isFree(v, true)));
  }

  private static boolean isSeriesEquation(IExpr x) {
    return x.isEqual() && (x.first() instanceof ASTSeriesData || x.second() instanceof ASTSeriesData);
  }

  /**
   * Whether the options ask for all roots of a product, each one as often as its multiplicity says:
   * these are the roots of the factors together.
   */
  static boolean isEveryRootWanted(SolveOptions options) {
    return isAllRootsWanted(options) && !options.method().isString(DISTINCT_ROOTS);
  }

  /** Whether the options ask for all roots over the complex numbers, repeated or not. */
  static boolean isAllRootsWanted(SolveOptions options) {
    final IExpr maxRoots = options.maxRoots();
    return (maxRoots.isAutomatic() || maxRoots.isInfinity()) && options.modulus().isZero();
  }

  private static IExpr evaluateSolve(IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    final IAST withVariables = withCallVariables(ast, argSize);
    if (withVariables.isPresent()) {
      return withVariables;
    }
    if (ast.argSize() >= 1
        && SolveOptions.of(SolveOptions.SOLVE_KEYS, options).modulus().isZero()) {
      // the solvers expect a number on one side moved and divided out, -Sqrt(-c)*c==1 as
      // c*Sqrt(-c)==-1; in a residue class ring a numeric factor can't be divided out
      IExpr condition = SolveUtils.tidyRelations(ast.arg1(), false);
      if (condition != ast.arg1()) {
        ast = ast.setAtCopy(1, condition);
      }
    }
    if (ast.argSize() >= 3 && ast.arg3() == S.Reals) {
      IExpr nonreal = Reduce.firstNonrealConstant(ast.arg1());
      if (nonreal.isPresent()) {
        // (x+2*I*y)^2+(x-2*I*y)^2 has real coefficients
        nonreal = Reduce.firstNonrealConstant(engine.evalQuiet(F.ExpandAll(ast.arg1())));
      }
      if (nonreal.isPresent()) {
        // The system `1` contains a nonreal constant `2`. With the domain `3` specified, all
        // constants should be real.
        return Errors.printMessage(S.Solve, "nddc", F.list(ast.arg1(), nonreal, S.Reals),
            engine);
      }
    }
    final IAST unsolved = UNSOLVED_CALL.get();
    if (unsolved != null) {
      UNSOLVED_CALL.remove();
      if (unsolved.equals(originalAST)) {
        return F.NIL;
      }
    }
    final SolveOptions solveOptions = SolveOptions.of(SolveOptions.SOLVE_KEYS, options);
    if (solveOptions.method().isString(DISTINCT_ROOTS)) {
      IExpr[] automaticMethod = options.clone();
      automaticMethod[Arrays.asList(SolveOptions.SOLVE_KEYS).indexOf(S.Method)] = S.Automatic;
      IExpr solved = solve(ast, argSize, automaticMethod, engine, originalAST);
      if (solved.isPresent()) {
        return solved;
      }
      IAST plainCall = originalAST.removeIf(
          x -> x.isRuleAST() && x.first() == S.Method && x.second().isString(DISTINCT_ROOTS));
      UNSOLVED_CALL.set(plainCall);
      return plainCall;
    }
    IAST call = argSize > 0 && argSize < ast.argSize() ? ast.copyUntil(argSize + 1) : ast;
    final AnalyticZeros analytic =
        isEveryRootWanted(solveOptions) ? analyticProblem(call, engine) : null;
    IExpr solutions = F.NIL;
    if (analytic != null && analytic.isReal()) {
      final IAST system = ast;
      final List<Runnable> messages = new ArrayList<>();
      solutions = Errors.deferMessages(messages,
          () -> solve(system, argSize, options, engine, originalAST));
      if (!solutions.isListOfLists() && !solutions.isEmptyList()) {
        final IExpr zeros = analyticZeros(analytic, call.arg2(), engine);
        if (zeros.isPresent()) {
          // the messages say why the first attempt failed
          return zeros;
        }
      }
      messages.forEach(Runnable::run);
    } else {
      if (analytic != null) {
        solutions = analyticZeros(analytic, call.arg2(), engine);
        if (solutions.isPresent()) {
          return solutions;
        }
      }
      solutions = solve(ast, argSize, options, engine, originalAST);
    }
    if (solutions.isNIL() && call.argSize() == 3 && call.arg3() == S.Reals
        && isEveryRootWanted(solveOptions) && isQuantifiedSystem(call.arg1())
        && call.arg1().isFree(x -> x.isInexactNumber(), true)) {
      // e.g. an equation with several radicals
      final IAST variables = call.arg2().makeList();
      if (!variables.isEmpty() && variables.forAll(IExpr::isSymbol)) {
        solutions = realPointsOfReducedForm(call.arg1(), variables, engine);
      }
    }
    if (call.argSize() >= 2 && call.arg2().argSize() >= 2 && !call.arg1().isFree(
        x -> x.isInexactNumber(), true)) {
      solutions = sortNumericPoints(solutions);
    }
    return withRootMultiplicities(call, solutions, solveOptions, engine);
  }

  /** The variable of a call for a single one, or {@link F#NIL}. */
  private static @AllowNIL IExpr singleVariable(IExpr variables) {
    final IExpr x = variables.isList1() ? variables.first() : variables;
    return x.isVariable() ? x : F.NIL;
  }

  /**
   * The transcendental equation in a bounded region or interval which the <code>call</code> asks
   * to solve, or <code>null</code> for another system.
   */
  static AnalyticZeros analyticProblem(IAST call, EvalEngine engine) {
    if (call.argSize() < 2 || call.argSize() > 3 || call.argSize() == 3
        && call.arg3() != S.Reals && call.arg3() != S.Complexes) {
      return null;
    }
    final IExpr x = singleVariable(call.arg2());
    return x.isNIL() ? null
        : AnalyticZeros.of(call.arg1(), x, call.argSize() == 3 && call.arg3() == S.Reals, engine);
  }

  /** The time for the solutions of a transcendental equation without the conditions on them. */
  private static final long MAX_FAMILY_MILLIS = 3000L;

  /** All solutions of the <code>problem</code>, or {@link F#NIL}. */
  private static @AllowNIL IExpr analyticZeros(AnalyticZeros problem, IExpr variables,
      EvalEngine engine) {
    final IExpr x = singleVariable(variables);
    final IAST solutions = problem.exactSolutions(solutionsOfEquation(problem, x, engine));
    return solutions.isNIL() ? F.NIL : solutions.map(value -> F.list(F.Rule(x, value)));
  }

  /**
   * The solutions of the equation of the <code>problem</code> without the conditions on them, which
   * may depend on <code>C(1)</code>; an empty list if they aren't known.
   */
  static IAST solutionsOfEquation(AnalyticZeros problem, IExpr x, EvalEngine engine) {
    final IASTAppendable values = F.ListAlloc();
    final IExpr families = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Solve(problem.equation(), x)),
        MachineProfile.millis(MAX_FAMILY_MILLIS));
    if (families.isListOfLists()) {
      for (IExpr solution : (IAST) families) {
        if (solution.isList1() && solution.first().isRuleAST()) {
          final IExpr value = solution.first().second();
          values.append(value.isConditionalExpression() ? value.first() : value);
        }
      }
    }
    return values;
  }

  /**
   * A call which names no variables and whose equations have an unknown with a compound head, like
   * the value <code>Derivative(2)[f][0]</code>: the methods which collect the variables on their
   * own only see the symbols of such an unknown, so the call gets the variables of its equations.
   *
   * @param ast the call of {@link S#Solve} or {@link S#NSolve}
   * @param argSize the number of arguments without options
   * @return {@link F#NIL} if the call needs no variables
   */
  static IAST withCallVariables(IAST ast, int argSize) {
    if ((argSize > 0 ? argSize : ast.argSize()) != 1) {
      return F.NIL;
    }
    IAST variables = VariablesSet.getAlgebraicVariables(ast.arg1(), false);
    if (!variables.exists(x -> x.isAST() && !x.head().isSymbol())) {
      return F.NIL;
    }
    IASTAppendable result = ast.copyAppendable();
    result.append(2, variables);
    return result;
  }

  /**
   * The call without its internal option which was just left unsolved. The evaluator takes it up
   * again at once, also as a copy, and that step must not solve the equations a second time. The
   * next <code>Solve</code> on this thread clears it in any case.
   */
  private static final ThreadLocal<IAST> UNSOLVED_CALL = new ThreadLocal<IAST>();

  /** The value of the {@link S#Method} option of {@link F#SolveDistinct(IExpr, IExpr)}. */
  private static final String DISTINCT_ROOTS = "DistinctRoots";

  /** The largest degree of a polynomial whose roots {@link #withRootMultiplicities} repeats. */
  private static final int MAX_MULTIPLICITY_DEGREE = 256;

  /**
   * Repeat a solution by the multiplicity of its values as roots of the polynomial equations in one
   * variable with exact coefficients: <code>Solve((x-2)^2 == 0, x)</code> gives
   * <code>{{x->2},{x->2}}</code>, and <code>Solve({(x-1)^2 == 0, y == 2}, {x, y})</code> gives
   * <code>{{x->1,y->2},{x->1,y->2}}</code>. A rational equation counts with its numerator.
   *
   * <p>
   * The multiplicity of a root is the order of the first derivative which doesn't vanish there.
   * Nothing is repeated if a requested variable has no value in a solution. The multiplicities of
   * the roots of one equation may add up to the degree of its polynomial at most, and for a single
   * equation over the complex numbers to exactly that degree; otherwise the <code>solutions</code>
   * are returned as they are.
   *
   * @param ast the <code>Solve(...)</code> call without its options
   * @param solutions the solutions, every root once
   * @param options the options of the call
   * @param engine the evaluation engine
   * @return the solutions with the repeated roots
   */
  static IExpr withRootMultiplicities(IAST ast, IExpr solutions, SolveOptions options,
      EvalEngine engine) {
    if (!solutions.isListOfLists() || solutions.isEmptyList() || !options.modulus().isZero()
        || !options.maxRoots().equals(SolveOptions.DEFAULT_MAX_ROOTS) || ast.argSize() > 3
        || (ast.argSize() == 3 && ast.arg3() != S.Complexes && ast.arg3() != S.Reals)) {
      return solutions;
    }
    final IAST list = (IAST) solutions;
    final IAST variables = solvedVariables(ast, list);
    final IExpr system = ast.arg1();
    final IAST relations = system.isList() || system.isAnd() ? (IAST) system : F.list(system);
    if (variables.isNIL() || !relations.forAll(Solve::isEquationOrInequality)) {
      return solutions;
    }
    final boolean allRoots =
        relations.argSize() == 1 && (ast.argSize() < 3 || ast.arg3() == S.Complexes);
    int[] copies = new int[list.size()];
    Arrays.fill(copies, 1);
    Set<IExpr> solved = new HashSet<IExpr>();
    for (IExpr relation : relations) {
      if (!relation.isEqual()) {
        continue;
      }
      IExpr function = engine.evaluate(F.Subtract(relation.first(), relation.second()));
      IAST inFunction = variables.select(v -> !function.isFree(v, true));
      if (inFunction.argSize() != 1) {
        continue;
      }
      final IExpr variable = inFunction.arg1();
      if (relations.count(x -> x.isEqual() && !x.isFree(variable, true)) > 1) {
        // the value of a variable in a coupled system is listed once
        continue;
      }
      IExpr polynomial = exactNumerator(function, variable, engine);
      if (polynomial.isNIL()) {
        continue;
      }
      if (!solved.add(variable)) {
        // the multiplicities of two equations for one variable aren't compared
        return solutions;
      }
      final int degree = engine.evaluate(F.Exponent(polynomial, variable)).toIntDefault();
      if (hasOnlySimpleRoots(polynomial, variable, list, degree, engine)) {
        // the values of the derivatives at roots with nested radicals take long
        continue;
      }
      Map<IExpr, Integer> multiplicities = new HashMap<IExpr, Integer>();
      int total = 0;
      for (int i = 1; i < list.size(); i++) {
        final IExpr root = variable.replaceAll((IAST) list.get(i)).orElse(variable);
        Integer multiplicity = multiplicities.get(root);
        if (multiplicity == null) {
          multiplicity = rootMultiplicity(polynomial, variable, root, degree, engine);
          multiplicities.put(root, multiplicity);
          total += multiplicity;
        }
        copies[i] *= multiplicity;
      }
      if (total > degree || (allRoots && total != degree)) {
        return solutions;
      }
    }
    IASTAppendable result = F.ListAlloc(list.size());
    for (int i = 1; i < list.size(); i++) {
      if (result.argSize() + copies[i] > MAX_MULTIPLICITY_DEGREE) {
        return solutions;
      }
      for (int k = 0; k < copies[i]; k++) {
        result.append(list.get(i));
      }
    }
    return result;
  }

  /**
   * The variables of the call, or the ones of the first solution if it names none.
   *
   * @return {@link F#NIL} if a solution has a variable without a value, or a value which depends on
   *         a variable or on a condition
   */
  private static IAST solvedVariables(IAST ast, IAST solutions) {
    final IAST first = (IAST) solutions.arg1();
    final IAST variables =
        ast.argSize() >= 2 ? ast.arg2().makeList() : first.map(r -> r.first(), 1);
    for (IExpr solution : solutions) {
      if (solution.argSize() != variables.argSize()) {
        return F.NIL;
      }
      for (IExpr rule : (IAST) solution) {
        if (!rule.isRuleAST() || !variables.contains(rule.first()) || !rule.first().isSymbol()
            || !rule.second().isFree(x -> x.isAST(S.ConditionalExpression) || variables.contains(x),
                true)) {
          return F.NIL;
        }
      }
    }
    return variables;
  }

  private static boolean isEquationOrInequality(IExpr relation) {
    return (relation.isEqual() && relation.argSize() == 2) || relation.isAST(S.Unequal)
        || isOrdering(relation);
  }

  /**
   * <code>a &lt; b</code>, <code>a &lt;= b</code>, <code>a &gt; b</code>, <code>a &gt;= b</code> or an
   * <code>Inequality</code>.
   */
  private static boolean isOrdering(IExpr relation) {
    return relation.isAST(S.Less) || relation.isAST(S.LessEqual) || relation.isAST(S.Greater)
        || relation.isAST(S.GreaterEqual) || relation.isAST(S.Inequality);
  }

  /**
   * The expanded polynomial in <code>variable</code> with exact coefficients of a polynomial or the
   * numerator of a rational function, or {@link F#NIL} for any other function.
   */
  private static IExpr exactNumerator(IExpr function, IExpr variable, EvalEngine engine) {
    final IAST variableList = F.list(variable);
    IExpr polynomial = function.isPolynomial(variableList) ? function
        : engine.evaluate(F.Numerator(F.Together(function)));
    if (polynomial.isFree(variable, true) || !polynomial.isPolynomial(variableList)
        || !polynomial.isPolynomialOfMaxDegree(variable, MAX_MULTIPLICITY_DEGREE)
        || polynomial.has(x -> x.isInexactNumber(), false)) {
      return F.NIL;
    }
    return engine.evaluate(F.Expand(polynomial));
  }

  /**
   * The polynomial has as many different roots in the solutions as its degree, or rational
   * coefficients and no common factor with its derivative.
   */
  private static boolean hasOnlySimpleRoots(IExpr polynomial, IExpr variable, IAST solutions,
      int degree, EvalEngine engine) {
    Set<IExpr> roots = new HashSet<IExpr>();
    for (IExpr solution : solutions) {
      roots.add(variable.replaceAll((IAST) solution).orElse(variable));
    }
    if (roots.size() == degree) {
      return true;
    }
    return polynomial.isFree(x -> x.isAtom() && !x.isRational() && !x.equals(variable), false)
        && engine.evaluate(F.PolynomialGCD(polynomial, F.D(polynomial, variable))).isFree(variable);
  }

  /** The order of the first derivative of <code>polynomial</code> which isn't 0 at the root. */
  private static int rootMultiplicity(IExpr polynomial, IExpr variable, IExpr root, int degree,
      EvalEngine engine) {
    IExpr derivative = polynomial;
    int multiplicity = 0;
    do {
      engine.checkTimeLimit();
      derivative = engine.evaluate(F.D(derivative, variable));
      multiplicity++;
    } while (multiplicity < degree && isZeroAt(derivative, variable, root, engine));
    return multiplicity;
  }

  /** Whether <code>function</code> vanishes at <code>variable == value</code>. */
  private static boolean isZeroAt(IExpr function, IExpr variable, IExpr value, EvalEngine engine) {
    IExpr atValue = engine.evalQuiet(F.subst(function, variable, value));
    return atValue.isZero() || engine.evalTrue(F.PossibleZeroQ(atValue));
  }

  /**
   * The solutions of the equations of a <code>Solve(...)</code> call, every root of a polynomial
   * once.
   */
  private static IExpr solve(IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    IExpr inverted = NSolve.firstRootOfInterpolatingFunction(ast, engine);
    if (inverted.isPresent()) {
      return inverted;
    }
    IExpr withRenamedVariables = SolveUtils.solveWithRenamedBuiltinVariables(originalAST, engine);
    if (withRenamedVariables.isPresent()) {
      // solved with the renamed variables, or unsolved there - which isn't tried a second time
      return withRenamedVariables.equals(originalAST) ? F.NIL : withRenamedVariables;
    }
    ast = SolveUtils.expandChainedEqual(ast);
    ast = withRegionConditions(ast, engine);
    boolean isNumericArgument = !ast.arg1().isFree(x -> x.isInexactNumber(), false);
    // the call with its options, which the parts of the system are solved with
    final IAST withOptions = ast;
    if (argSize > 0 && argSize < ast.argSize()) {
      ast = ast.copyUntil(argSize + 1);
    }
    IExpr eliminated = solveEliminating(ast, withOptions, engine);
    if (eliminated.isPresent()) {
      return eliminated;
    }
    IExpr disjunction = solveDisjunction(ast, withOptions, engine);
    if (disjunction.isPresent()) {
      return disjunction;
    }
    if (hasUnsatisfiedParameterEquation(ast, engine)) {
      return F.CEmptyList;
    }
    IExpr selected = SolveConditions.solve(ast, withOptions, maxRootsOf(withOptions), engine);
    if (selected.isPresent()) {
      return selected;
    }
    IExpr withoutSquaredAbs = solveSquaredAbs(ast, engine);
    if (withoutSquaredAbs.isPresent()) {
      // solved without the Abs, or unsolved there - which isn't tried a second time
      return withoutSquaredAbs == ast ? F.NIL : withoutSquaredAbs;
    }
    IExpr withoutMaxMin = solveCases(ast, isNumericArgument, false, engine);
    if (withoutMaxMin.isPresent()) {
      return withoutMaxMin;
    }
    IExpr byPieces = solveCases(ast, isNumericArgument, true, engine);
    if (byPieces.isPresent()) {
      return byPieces;
    }
    if (isNumericArgument
        && ast.arg1().isFree(x -> x.isInexactNumber() && !x.isMachineNumber(), false)) {
      // machine numbers only
      IExpr byComponents = solveByComponents(ast, engine);
      if (byComponents.isPresent()) {
        return byComponents;
      }
      IExpr principal = solveByPrincipalValues(ast, engine);
      if (principal.isPresent()) {
        return principal;
      }
    }
    SolveData sd = new SolveData(SolveOptions.of(SolveOptions.SOLVE_KEYS, options));
    IAST withoutIdentities = dropRationalIdentities(ast, engine);
    if (withoutIdentities.isPresent()) {
      if (withoutIdentities.isList()) {
        return withoutIdentities;
      }
      ast = withoutIdentities;
    }
    IExpr rationalSystem = solveRationalSystem(ast, isNumericArgument, engine);
    if (rationalSystem.isPresent()) {
      return dropIndeterminateSolutions(ast.arg1(), inVariableOrder(rationalSystem, ast), engine);
    }
    IExpr result = dropNonFiniteSolutions(sd.of(ast, isNumericArgument, engine));
    if (isNumericArgument) {
      result = withRationalizedSolutions(ast, result, false, true, engine);
      result = withRationalizedParameters(ast, result, engine);
      if (ast.arg1().isFree(x -> x.isInexactNumber() && !x.isMachineNumber(), false)) {
        result = dropSolutionsWithLargeResiduals(ast, result, engine);
      }
      if (ast.arg2().isList() && SolveData.leavesVariablesFree(result, (IAST) ast.arg2())) {
        // inexact coefficients give the message of exact ones; the numeric solving doesn't
        // Equations may not give solutions for all "solve" variables.
        Errors.printMessage(ast.topHead(), "svars", F.CEmptyList, engine);
      }
    }
    // the rules of every solution in the order of the variables, which the elimination of the
    // radicals or the numerical methods do not keep
    result = inVariableOrder(result, ast);
    result = dropExtraneousRadicalSolutions(ast.arg1(), result, engine);
    if (ast.argSize() >= 3 && ast.arg3() == S.Reals) {
      result = withRealRadicalConditions(ast.arg1(), result, engine);
    }
    return dropIndeterminateSolutions(ast.arg1(), result, engine);
  }

  /**
   * Squaring a radical equation adds the solutions of the other branch. Over the reals the
   * condition of a solution with parameters is reduced together with the equations at the
   * solution: <code>Sqrt(x)==a</code> has the solution <code>x->a^2</code> for
   * <code>a&gt;=0</code> only.
   */
  private static IExpr withRealRadicalConditions(IExpr system, IExpr result, EvalEngine engine) {
    if (!result.isListOfLists() || result.argSize() == 0
        || !system.has(Solve::isSquareRoot, true)) {
      return result;
    }
    IAST equations = equationsOf(system);
    if (equations.isEmpty()) {
      return result;
    }
    IASTAppendable solutions = F.ListAlloc(result.argSize());
    for (IExpr solution : (IAST) result) {
      IAST rules = (IAST) solution;
      IExpr condition = null;
      boolean valid = true;
      IASTAppendable values = F.ListAlloc(rules.argSize());
      for (IExpr rule : rules) {
        if (!rule.isRuleAST()) {
          valid = false;
          break;
        }
        IExpr value = rule.second();
        if (value.isConditionalExpression()) {
          if (value.second().has(x -> x.isAST(S.C, 2), true)
              || (condition != null && !condition.equals(value.second()))) {
            valid = false;
            break;
          }
          condition = value.second();
          value = value.first();
        }
        values.append(F.Rule(rule.first(), value));
      }
      IAST parameters = parametersOf(values.map(S.List, rule -> rule.second()));
      if (!valid || parameters.isEmpty()) {
        solutions.append(solution);
        continue;
      }
      if (condition == null) {
        condition = S.True;
      }
      IExpr atSolution = engine.evalQuiet(F.subst(equations, values));
      // a square root of a square at the solution as an absolute value: Sqrt(a^2) is Abs(a)
      IAST reals = parameters.map(S.And, p -> F.Element(p, S.Reals));
      atSolution = engine.evalQuiet(F.Refine(factoredSquareRoots(atSolution), reals));
      if (!atSolution.isList()) {
        solutions.append(solution);
        continue;
      }
      IASTAppendable conjunction = F.And();
      conjunction.append(condition);
      conjunction.appendArgs((IAST) atSolution);
      IExpr reduced = TimeLimits.evaluateOrNil(F.Reduce(conjunction, parameters, S.Reals), 2000L);
      if (reduced.isFalse()) {
        continue;
      }
      if (reduced.isNIL() || reduced.has(x -> x.isAST(S.Reduce), true)
          || reduced.has(x -> x.isAST(S.Equal, 3) && x.has(Solve::isSquareRoot, true), true)) {
        // the reduction kept an equation of nested roots
        reduced = radicalParameterCondition(conjunction, values, parameters, engine);
        if (reduced.isFalse()) {
          continue;
        }
        if (reduced.isNIL()) {
          reduced = engine.evaluate(conjunction);
        }
      }
      if (reduced.isTrue()) {
        solutions.append(values);
        continue;
      }
      final IExpr newCondition = reduced;
      solutions.append(values.map(S.List,
          rule -> F.Rule(rule.first(), F.ConditionalExpression(rule.second(), newCondition))));
    }
    return solutions;
  }

  /**
   * Eliminating a square root squares the equation and adds the roots of the other branch. Drop a
   * solution which is proven to need a value outside of the principal branch: solving
   * <code>x+Sqrt(x)==2*a</code> for the root and inserting <code>x->(1+4*a+Sqrt(1+8*a))/2</code>
   * gives <code>Sqrt(x) == -1/2-Sqrt(1+8*a)/2</code>, which has a negative real part for every
   * <code>a</code>. A root which is valid for some values of the parameters, even only on a branch
   * cut, is kept.
   */
  private static IExpr dropExtraneousRadicalSolutions(IExpr system, IExpr result,
      EvalEngine engine) {
    if (!result.isListOfLists() || result.argSize() == 0) {
      return result;
    }
    IAST equations = equationsOf(system);
    if (equations.isEmpty() || !system.has(Solve::isSquareRoot, true)) {
      return result;
    }
    IAST solutions = (IAST) result;
    // a single solution is left to the conditions under which it was found
    if (solutions.argSize() > 1) {
      solutions =
          (IAST) solutions.select(solution -> !isExtraneous(equations, (IAST) solution, engine));
    }
    return solutions.map(S.List, solution -> expandSumsInSums(solution, engine));
  }

  /**
   * The values of a solution with a number times a sum multiplied out:
   * <code>(1-2*(-100-a)+Sqrt(401+4*a))/2</code> is <code>(201+2*a+Sqrt(401+4*a))/2</code>.
   */
  private static IExpr expandSumsInSums(IExpr solution, EvalEngine engine) {
    if (!solution.isList()) {
      return solution;
    }
    return ((IAST) solution).map(S.List, rule -> {
      if (!rule.isRuleAST()) {
        return rule;
      }
      final IExpr value = rule.second();
      if (!value.has(Solve::isSquareRoot, true)) {
        // only the root formula of the squared equation
        return rule;
      }
      final IExpr expanded = engine.evaluate(F.subst(value,
          x -> x.isPlus() && ((IAST) x).exists(t -> t.isAST(S.Times, 3) && t.first().isRational()
              && t.second().isPlus()) ? F.evalExpand(x) : F.NIL));
      // Together cancels a common factor of the terms with the denominator
      return expanded.equals(value) ? rule
          : F.Rule(rule.first(), engine.evaluate(F.Together(expanded)));
    });
  }

  /** Factor the radicands of the square roots: <code>Sqrt(a^2-2*a+1)</code> is <code>Sqrt((a-1)^2)</code>. */
  private static IExpr factoredSquareRoots(IExpr expr) {
    return F.subst(expr, x -> x.isPower() && x.exponent().equals(F.C1D2) && x.base().isAST()
        ? F.Sqrt(F.Factor(x.base()))
        : F.NIL);
  }

  /**
   * The condition on one real parameter <code>a</code> whose square root <code>Sqrt(alpha*a+beta)</code>
   * is in the solution values: with <code>t = Sqrt(alpha*a+beta) &gt;= 0</code> the nested roots of
   * the conjunction become square roots of squares, which are absolute values. The solution
   * <code>(1+2*a-Sqrt(1+4*a))/2</code> of <code>Sqrt(x)+x==a</code> is
   * <code>(t-1)^2/4</code>, valid for <code>t&gt;=1</code>, which is <code>a&gt;=0</code>.
   *
   * @return {@link F#NIL} if the values have no such root or the reduction fails
   */
  @AllowNIL
  private static IExpr radicalParameterCondition(IExpr conjunction, IAST values,
      IAST parameters, EvalEngine engine) {
    if (parameters.argSize() != 1) {
      return F.NIL;
    }
    IExpr parameter = parameters.arg1();
    IExpr[] radicand = {F.NIL};
    values.isFree(x -> {
      if (x.isPower() && x.exponent().equals(F.C1D2) && x.base().isPlus()) {
        IExpr alpha = engine.evalQuiet(F.D(x.base(), parameter));
        if (alpha.isRational() && !alpha.isZero()) {
          radicand[0] = x.base();
          return true;
        }
      }
      return false;
    }, true);
    if (radicand[0].isNIL()) {
      return F.NIL;
    }
    IExpr alpha = engine.evalQuiet(F.D(radicand[0], parameter));
    IExpr beta = engine.evalQuiet(F.subst(radicand[0], parameter, F.C0));
    ISymbol t = F.Dummy("t");
    IExpr nonnegative = F.GreaterEqual(t, F.C0);
    // Sqrt(t^2) is t, then the radicands which contain t are factored
    IExpr inT = engine.evalQuiet(F.Refine(F.subst(conjunction, parameter,
        F.Divide(F.Subtract(F.Sqr(t), beta), alpha)), nonnegative));
    inT = engine.evalQuiet(F.Refine(factoredSquareRoots(inT), nonnegative));
    IExpr reduced = TimeLimits.evaluateOrNil(
        F.Reduce(F.And(inT, nonnegative), F.list(t), S.Reals), 2000L);
    if (reduced.isNIL() || reduced.has(x -> x.isAST(S.Reduce), true) || !reduced.isFree(parameter)) {
      return F.NIL;
    }
    if (reduced.isFalse()) {
      return S.False;
    }
    reduced = TimeLimits.evaluateOrNil(F.Reduce(F.And(F.GreaterEqual(radicand[0], F.C0),
        F.subst(reduced, t, F.Sqrt(radicand[0]))), parameters, S.Reals), 2000L);
    if (reduced.isNIL() || reduced.has(x -> x.isAST(S.Reduce), true)) {
      return F.NIL;
    }
    return reduced;
  }

  private static boolean isSquareRoot(IExpr expr) {
    return expr.isPower() && (expr.exponent().equals(F.C1D2) || expr.exponent().equals(F.CN1D2));
  }

  /**
   * Whether an equation which is linear in its only square root of the variables gives this root a
   * value with a negative real part at the <code>solution</code>.
   */
  private static boolean isExtraneous(IAST equations, IAST solution, EvalEngine engine) {
    if (!solution.isList() || !solution.forAll(x -> x.isRuleAST())) {
      return false;
    }
    for (IExpr equation : equations) {
      engine.checkTimeLimit();
      final IExpr difference = F.Subtract(equation.first(), equation.second());
      final java.util.Set<IExpr> radicals = new java.util.HashSet<IExpr>();
      difference.has(x -> {
        if (isSquareRoot(x) && solution.exists(rule -> x.base().has(rule.first(), true))) {
          radicals.add(x);
        }
        return false;
      }, true);
      if (radicals.size() != 1) {
        continue;
      }
      final IExpr radical = radicals.iterator().next();
      final IExpr dummy = F.Dummy("r$");
      final IExpr linear = F.subst(difference, x -> x.equals(radical) ? dummy : F.NIL);
      final IExpr factor = engine.evaluate(F.D(linear, dummy));
      if (factor.isZero() || factor.has(dummy, true)) {
        continue;
      }
      final IExpr rest =
          engine.evaluate(F.subst(linear, x -> x.equals(dummy) ? F.C0 : F.NIL));
      IExpr value = F.Divide(F.Negate(rest), factor);
      value = engine.evaluate(F.Expand(value.replaceAll(solution).orElse(value)));
      if (hasNegativeRealPart(value)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether every term is a negative number, or a negative multiple of a square root (which has a
   * non-negative real part), and at least one term is a negative number.
   */
  private static boolean hasNegativeRealPart(IExpr sum) {
    final IAST terms = sum.isPlus() ? (IAST) sum : F.Plus(sum);
    boolean negativeNumber = false;
    for (int i = 1; i <= terms.argSize(); i++) {
      final IExpr term = terms.get(i);
      if (term.isRational() && ((IRational) term).isNegative()) {
        negativeNumber = true;
      } else if (!(term.isAST(S.Times, 3) && term.first().isRational()
          && ((IRational) term.first()).isNegative() && isSquareRoot(term.second()))) {
        return false;
      }
    }
    return negativeNumber;
  }

  /** The largest number of branches of a disjunction which are solved one by one. */
  private static final int MAX_DISJUNCTION_BRANCHES = 64;

  /** The largest number of solutions which {@link #solveByComponents} combines. */
  private static final int MAX_COMPONENT_SOLUTIONS = 1000;

  /**
   * A system of equations with machine numbers, which falls apart into subsystems without common
   * variables, is solved subsystem by subsystem: the values of a subsystem without machine numbers
   * stay exact. <code>Solve({x == 0, 3.0*y == 2}, {x, y})</code> is <code>{{x->0, y->0.666667}}
   * </code>.
   *
   * @return {@link F#NIL} if the system has no exact subsystem of its own
   */
  private static IExpr solveByComponents(IAST ast, EvalEngine engine) {
    if (ast.argSize() != 2 || !ast.arg2().isList() || !(ast.arg1().isList() || ast.arg1().isAnd())) {
      return F.NIL;
    }
    final IAST variables = (IAST) ast.arg2();
    final IAST equations = (IAST) ast.arg1();
    final int n = equations.argSize();
    if (variables.argSize() < 2 || n < 2 || !variables.forAll(x -> x.isSymbol())
        || !equations.forAll(x -> x.isEqual())) {
      return F.NIL;
    }
    // the variables of each equation, and the equations joined by a common variable
    java.util.List<Set<IExpr>> variablesOf = new ArrayList<Set<IExpr>>(n);
    int[] component = new int[n];
    for (int i = 0; i < n; i++) {
      IExpr equation = equations.get(i + 1);
      Set<IExpr> set = new HashSet<IExpr>();
      for (IExpr v : variables) {
        if (!equation.isFree(v)) {
          set.add(v);
        }
      }
      if (set.isEmpty()) {
        return F.NIL;
      }
      variablesOf.add(set);
      component[i] = i;
    }
    for (int i = 0; i < n; i++) {
      for (int j = i + 1; j < n; j++) {
        if (component[j] != component[i]
            && !Collections.disjoint(variablesOf.get(i), variablesOf.get(j))) {
          int from = component[j];
          int to = component[i];
          for (int k = 0; k < n; k++) {
            if (component[k] == from) {
              component[k] = to;
            }
          }
        }
      }
    }
    java.util.TreeMap<Integer, IASTAppendable> groups = new java.util.TreeMap<Integer, IASTAppendable>();
    for (int i = 0; i < n; i++) {
      groups.computeIfAbsent(component[i], k -> F.ListAlloc()).append(equations.get(i + 1));
    }
    if (groups.size() < 2 || groups.values().stream()
        .allMatch(group -> !group.isFree(x -> x.isInexactNumber(), false))) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc();
    result.append(F.CEmptyList);
    Set<IExpr> covered = new HashSet<IExpr>();
    for (IASTAppendable group : groups.values()) {
      IASTAppendable groupVariables = F.ListAlloc();
      for (IExpr v : variables) {
        if (!group.isFree(v)) {
          groupVariables.append(v);
          covered.add(v);
        }
      }
      IExpr solved = engine.evaluate(F.SolveDistinct(group, groupVariables));
      if (solved.isEmptyList()) {
        return F.CEmptyList;
      }
      if (!solved.isListOfLists()
          || result.argSize() * solved.argSize() > MAX_COMPONENT_SOLUTIONS) {
        return F.NIL;
      }
      IASTAppendable combined = F.ListAlloc(result.argSize() * solved.argSize());
      for (IExpr partial : result) {
        for (IExpr solution : (IAST) solved) {
          IASTAppendable merged = ((IAST) partial).copyAppendable();
          merged.appendArgs((IAST) solution);
          combined.append(merged);
        }
      }
      result = combined;
    }
    if (covered.size() != variables.argSize()) {
      return F.NIL;
    }
    return inVariableOrder(result, ast);
  }

  /**
   * One equation with machine numbers, which has families of solutions like
   * <code>Log(2)+2*I*Pi*C(1)</code>, is solved with its rationalized numbers, and the values of the
   * families for <code>C(1) == 0</code> are numericized: <code>Solve(E^(2*x)-5.0*E^x+6 == 0, x)
   * </code> is <code>{{x->0.693147}, {x->1.09861}}</code>. The values are evaluated with more
   * digits than a machine number has, so that <code>Solve(5^(x+1) == 12.0, x)</code> is the machine
   * number nearest to <code>Log(12)/Log(5)-1</code>.
   *
   * @return {@link F#NIL} if the equation has no such families of solutions
   */
  private static IExpr solveByPrincipalValues(IAST ast, EvalEngine engine) {
    if (ast.argSize() != 2) {
      return F.NIL;
    }
    IAST variables = ast.arg2().makeList();
    IExpr equation = ast.arg1().isList() && ast.arg1().argSize() == 1 ? ast.arg1().first() : ast.arg1();
    if (variables.argSize() != 1 || !variables.arg1().isSymbol() || !equation.isEqual()) {
      return F.NIL;
    }
    final IExpr variable = variables.arg1();
    if (!equation.hasVariableExponent(variable)) {
      // an algebraic equation has no families of solutions
      return F.NIL;
    }
    if (!equation.isFree(x -> !x.isFree(variable) && x.isAST() && !x.isPlus() && !x.isTimes()
        && !x.isPower() && !x.isEqual(), true)) {
      // the variable inside another function, like Sin(x) == 0.0, keeps its families of solutions
      return F.NIL;
    }
    IExpr rationalized = rationalizeMachineNumbers(equation, engine);
    if (!rationalized.isEqual() || !rationalized.isFree(x -> x.isInexactNumber(), false)) {
      return F.NIL;
    }
    final IAST solve = F.SolveDistinct(rationalized, variable);
    // the exact solution may evaluate numbers with more digits, which sets the digits printed
    final int figures = engine.getSignificantFigures();
    IExpr exact;
    try {
      exact = TimeLimits.call(engine, () -> engine.evalQuiet(solve),
          MachineProfile.millis(RATIONALIZED_SOLVE_MILLIS), () -> F.NIL);
    } finally {
      engine.setSignificantFigures(figures);
    }
    if (!exact.isListOfLists() || exact.argSize() == 0
        || exact.isFree(x -> x.isAST(S.C, 2), true)) {
      return F.NIL;
    }
    IASTAppendable solutions = F.ListAlloc(exact.argSize());
    for (IExpr solution : (IAST) exact) {
      if (solution.argSize() != 1 || !solution.first().isRuleAST()
          || !solution.first().first().equals(variable)) {
        return F.NIL;
      }
      IExpr value = solution.first().second();
      value = engine.evalQuiet(value.replaceAll(x -> x.isAST(S.C, 2) ? F.C0 : F.NIL).orElse(value));
      if (value.isConditionalExpression()) {
        // the condition isn't decided for C(1) == 0
        return F.NIL;
      }
      IExpr numeric = principalMachineValue(value, engine);
      if (!numeric.isNumber()) {
        return F.NIL;
      }
      IAST rules = NSolve.withoutImaginaryNoise(F.list(F.Rule(variable, numeric)));
      if (!solutions.contains(rules)) {
        solutions.append(rules);
      }
    }
    Errors.printIfunMessage(S.Solve);
    return solutions;
  }

  /**
   * The machine number of an exact solution <code>value</code> of an equation with machine numbers.
   * A quotient like <code>Log(7)/Log(3)</code>, which inverts <code>3^x == 7.0</code>, is the
   * quotient of the machine numbers of its numerator and denominator, as the inverse function of
   * the power gives it, and <code>k+Log(a)/Log(b)</code> is <code>Log(a*b^k)/Log(b)</code> with
   * the machine number <code>a*b^k</code> there.
   * Every other value is evaluated with more digits than a machine number has.
   */
  private static IExpr principalMachineValue(IExpr value, EvalEngine engine) {
    if (value.isPlus() && value.argSize() == 2 && value.first().isInteger()) {
      IExpr term = value.second();
      IExpr numerator = engine.evalQuiet(F.Numerator(term));
      IExpr denominator = engine.evalQuiet(F.Denominator(term));
      if (numerator.isAST(S.Log, 2) && numerator.first().isRational()
          && numerator.first().isPositive() && denominator.isAST(S.Log, 2)
          && denominator.first().isRational() && denominator.first().isPositive()) {
        // b^(x-k) == a is b^x == a*b^k, whose right-hand-side is a machine number
        int k = value.first().toIntDefault();
        IExpr divisor = roundedMachineValue(denominator, engine);
        if (F.isPresent(k) && Math.abs(k) < 64 && divisor.isReal() && !divisor.isZero()) {
          double a = numerator.first().evalf();
          double bk = Math.pow(denominator.first().evalf(), Math.abs(k));
          double argument = k < 0 ? a / bk : a * bk;
          return F.num(Math.log(argument) / ((IReal) divisor).doubleValue());
        }
      }
    }
    IExpr denominator = engine.evalQuiet(F.Denominator(value));
    if (!denominator.isRational() && denominator.isNumericFunction(true)) {
      IExpr numerator = roundedMachineValue(engine.evalQuiet(F.Numerator(value)), engine);
      IExpr divisor = roundedMachineValue(denominator, engine);
      if (numerator.isReal() && divisor.isReal() && !divisor.isZero()) {
        return F.num(((IReal) numerator).doubleValue() / ((IReal) divisor).doubleValue());
      }
    }
    return roundedMachineValue(value, engine);
  }

  /** The machine number nearest to the numeric <code>value</code>. */
  private static IExpr roundedMachineValue(IExpr value, EvalEngine engine) {
    IExpr number = CompareUtil.evalPrecise(value, 30, engine);
    if (number.isNumber() && number.isInexactNumber()) {
      double re = nearestDouble(((INumber) number).re());
      double im = nearestDouble(((INumber) number).im());
      return im == 0.0 && number.isReal() ? F.num(re) : F.complexNum(re, im);
    }
    return engine.evalQuiet(F.N(number));
  }

  /** The machine number nearest to <code>x</code>, through its decimal digits. */
  private static double nearestDouble(IReal x) {
    return new java.math.BigDecimal(x.apfloatValue().toString(true)).doubleValue();
  }

  /**
   * <code>Solve(eqns, vars, elims)</code>: the unknowns <code>elims</code> are eliminated from the
   * equations first, the remaining system is solved for <code>vars</code>.
   *
   * @param withOptions the <code>Solve(...)</code> call with its options
   * @return {@link F#NIL} if the third argument isn't a list of unknowns or the elimination
   *         doesn't succeed
   */
  private static IExpr solveEliminating(IAST ast, IAST withOptions, EvalEngine engine) {
    if (ast.isAST3() && ast.arg3().isSymbol() && !ast.arg3().isBuiltInSymbol()
        && ast.arg3().isVariable()) {
      // Solve(eqns, vars, t): a single unknown to eliminate, not a domain
      ast = ast.setAtCopy(3, F.list(ast.arg3()));
      withOptions = withOptions.setAtCopy(3, ast.arg3());
    }
    if (!ast.isAST3() || !ast.arg3().isList() || ast.arg3().isEmptyList()
        || !((IAST) ast.arg3()).forAll(x -> x.isVariable() || x.isAST())) {
      return F.NIL;
    }
    IExpr system = ast.arg1();
    if (!isQuantifiedSystem(system)) {
      return F.NIL;
    }
    IExpr eliminated = engine.evaluate(F.Eliminate(system, ast.arg3()));
    if (eliminated.isAST(S.Eliminate) || !isQuantifiedSystem(eliminated)) {
      return F.NIL;
    }
    IAST solve = withOptions.removeAtCopy(3).setAtCopy(1, eliminated);
    // the rules in the order of the variables
    return inVariableOrder(engine.evaluate(solve), solve);
  }

  /**
   * A system with a disjunction, as <code>x == 1 || x == 2</code> or
   * <code>(x == -1 || x == 2) &amp;&amp; x != -1</code>: every branch of its disjunctive normal
   * form is solved on its own, and the solutions are joined.
   *
   * @param withOptions the <code>Solve(...)</code> call with its options
   * @return {@link F#NIL} if the system has no disjunction or a branch isn't solved
   */
  static IExpr solveDisjunction(IAST ast, IAST withOptions, EvalEngine engine) {
    IExpr system = ast.arg1();
    if (!hasDisjunction(system) || !isQuantifiedSystem(system)) {
      return F.NIL;
    }
    if (withOptions.argSize() >= 3 && withOptions.arg3() == S.Booleans) {
      // a Boolean system is solved as a whole, in the order of SatisfiabilityInstances
      return F.NIL;
    }
    IExpr expanded =
        S.LogicalExpand.of(engine, system.isList() ? ((IAST) system).apply(S.And) : system);
    if (expanded.isFalse()) {
      return F.CEmptyList;
    }
    IAST branches = expanded.isOr() ? (IAST) expanded : F.list(expanded);
    if (branches.argSize() > MAX_DISJUNCTION_BRANCHES || branches.exists(x -> hasDisjunction(x))) {
      return F.NIL;
    }
    IASTAppendable solutions = F.ListAlloc(branches.argSize());
    final IASTAppendable unrestricted = F.ListAlloc();
    for (IExpr branch : branches) {
      IExpr solved = engine.evaluate(withOptions.setAtCopy(1, branch));
      if (!solved.isList() || !(solved.isEmptyList() || solved.isListOfLists())) {
        return F.NIL;
      }
      if (((IAST) solved).contains(F.CEmptyList)) {
        // almost every value of the variables near a solution fulfills this branch
        unrestricted.append(branch);
        continue;
      }
      for (IExpr solution : (IAST) solved) {
        if (!solutions.contains(solution)) {
          solutions.append(solution);
        }
      }
    }
    if (!unrestricted.isEmpty()) {
      solutions = (IASTAppendable) solutions.removeIf(solution -> unrestricted.exists(
          branch -> engine.evalQuiet(F.subst(branch, (IAST) solution)).isTrue()))
          .copyAppendable();
    }
    EvalAttributes.sort(solutions);
    if (!unrestricted.isEmpty()) {
      solutions.append(F.CEmptyList);
    }
    // MaxRoots limits the number of all the solutions, not the one of each branch
    int maxRoots = maxRootsOf(withOptions);
    if (maxRoots > 0 && solutions.argSize() > maxRoots) {
      return solutions.subList(1, maxRoots + 1);
    }
    return solutions;
  }

  /**
   * The positive integer value of the {@link S#MaxRoots} option of the call, or <code>-1</code>.
   */
  static int maxRootsOf(IAST withOptions) {
    for (int i = withOptions.argSize(); i > 1; i--) {
      IExpr option = withOptions.get(i);
      if (option.isRuleAST() && option.first() == S.MaxRoots) {
        int value = option.second().toIntDefault();
        return value > 0 ? value : -1;
      }
    }
    return -1;
  }

  /**
   * Whether the system of equations has a disjunction of conditions, or another logical combination
   * like <code>Implies(x&gt;0, x&gt;5)</code> which is one.
   */
  static boolean hasDisjunction(IExpr system) {
    if (system.isOr()) {
      return true;
    }
    if (system.isNot() || system.isAST(S.Implies) || system.isAST(S.Xor) || system.isAST(S.Nand)
        || system.isAST(S.Nor) || system.isAST(S.Equivalent)) {
      // a proposition is no relation: such a system is one for the Booleans
      return system.isFree(x -> isLogical(x) && ((IAST) x).exists(arg -> arg.isSymbol()), true);
    }
    return (system.isAnd() || system.isList()) && ((IAST) system).exists(x -> hasDisjunction(x));
  }

  private static boolean isLogical(IExpr expr) {
    return expr.isNot() || expr.isAnd() || expr.isOr() || expr.isAST(S.Implies)
        || expr.isAST(S.Xor) || expr.isAST(S.Nand) || expr.isAST(S.Nor)
        || expr.isAST(S.Equivalent);
  }

  /**
   * The solutions with their rules in the order of the variables of <code>Solve(eqns, vars)</code>.
   */
  private static IExpr inVariableOrder(IExpr result, IAST ast) {
    if (!result.isListOfLists() || ast.argSize() < 2 || !ast.arg2().isList()) {
      return result;
    }
    IAST variables = (IAST) ast.arg2();
    if (variables.argSize() < 2) {
      return result;
    }
    return ((IAST) result).map(solution -> NSolve.inVariableOrder((IAST) solution, variables));
  }

  /**
   * An equation without any of the variables, which does not hold identically, is a condition on
   * the parameters: <code>Solve({a == b, b == c}, a)</code> has no solution for generic
   * <code>b</code> and <code>c</code>, so it is <code>{}</code>.
   */
  private static boolean hasUnsatisfiedParameterEquation(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 2 || !(ast.arg1().isList() || ast.arg1().isAnd())) {
      return false;
    }
    IAST variables = ast.arg2().makeList();
    // Solve(eqns, Reals) names a domain in place of the variables
    if (variables.isEmpty()
        || !variables.forAll(x -> (x.isVariable() || x.isAST()) && !SolveUtils.isDomain(x))) {
      return false;
    }
    for (IExpr relation : (IAST) ast.arg1()) {
      if (relation.isEqual() && relation.isFree(x -> variables.contains(x), true)) {
        IExpr difference = engine.evalQuiet(F.Subtract(relation.first(), relation.second()));
        if (!difference.isNumber() && !engine.evalQuiet(F.Together(difference)).isZero()) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Solve with every even power of <code>Abs(u)</code> written as the power of <code>u</code>
   * itself, which is what it is for a real <code>u</code>:
   * <code>Solve(Abs(x-1)^2 + Abs(y-1)^2 == 4 &amp;&amp; ..., {x, y})</code>. The solutions are
   * checked with the original equations, so that <code>Abs(x)^2 == -4</code> has none.
   *
   * <p>
   * Over the reals, the integers, the rationals and the primes the rewritten system is equivalent
   * to the original one, so its empty solution set proves that the original system has no solution
   * either: <code>Solve(x &gt; Abs(x)^2, x, Integers)</code> is <code>{}</code>.
   *
   * @return the solutions, <code>ast</code> itself if the rewritten system stays unsolved, or
   *         {@link F#NIL} if there is no such power
   */
  private static IExpr solveSquaredAbs(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 2) {
      return F.NIL;
    }
    IAST variables = ast.arg2().makeList();
    IExpr system = ast.arg1();
    IExpr rewritten = system.replaceAll(x -> {
      if (x.isEvenIntegerPower() && x.base().isAbs()
          && !x.base().first().isFree(v -> variables.contains(v), true)) {
        return F.Power(x.base().first(), x.exponent());
      }
      return F.NIL;
    });
    if (rewritten.isNIL()) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(ast.setAtCopy(1, rewritten));
    final boolean realDomain = ast.argSize() >= 3 && (ast.arg3() == S.Reals
        || ast.arg3() == S.Integers || ast.arg3() == S.Rationals || ast.arg3() == S.Primes);
    if (realDomain && result.isEmptyList()) {
      return result;
    }
    if (!result.isListOfLists()) {
      return ast;
    }
    if (!realDomain) {
      Errors.printIfunMessage(S.Solve);
    }
    IAST equations = equationsOf(system);
    // a root of the rewritten polynomial is listed once: its multiplicity there isn't one of the
    // original equations
    IASTAppendable distinct = F.ListAlloc(result.argSize());
    for (IExpr solution : (IAST) result) {
      if (distinct.contains(solution)) {
        continue;
      }
      boolean holds = true;
      for (IExpr equation : equations) {
        if (engine.evalQuiet(equation.replaceAll((IAST) solution).orElse(equation)).isFalse()) {
          holds = false;
          break;
        }
      }
      if (holds) {
        distinct.append(solution);
      }
    }
    return distinct;
  }

  /** The number of choices of the extremal arguments which {@link #solveCases} tries. */
  private static final int MAX_EXTREMUM_CASES = 64;

  /**
   * Solve a system with <code>Max(a1, a2, ...)</code> or <code>Min(a1, a2, ...)</code> of the
   * variables: for each choice of the argument <code>ai</code> which is the extremum the system
   * with <code>ai</code> in place of the <code>Max</code> is solved, and its solutions are kept if
   * <code>ai</code> is not less (for <code>Min</code> not greater) than every other argument there.
   * <code>Solve(x == Max(x/2, 1), x)</code> is <code>{{x->1}}</code>. A system with machine numbers
   * is solved with their rational values, and the solutions are numericized.
   *
   * <p>
   * With <code>piecewise == true</code> the same is done for the pieces of a
   * <code>Piecewise(...)</code> of the variables: every value is solved under its condition and
   * the negations of the conditions before it, the default value under the negations of all
   * conditions. A solution is kept only if its conditions are decided <code>True</code>, so
   * <code>Solve(Piecewise({{x, x &lt; 1}}, 2*x) == y, x)</code> is <code>{}</code>.
   *
   * @param piecewise split the <code>Piecewise</code> functions instead of the <code>Max</code>
   *        and <code>Min</code>
   * @return the solutions, or {@link F#NIL} if there is no such <code>Max</code> or
   *         <code>Min</code> or a case isn't decided
   */
  private static IExpr solveCases(IAST ast, boolean isNumeric, boolean piecewise,
      EvalEngine engine) {
    if (ast.argSize() < 2 || (ast.argSize() >= 3 && ast.arg3() != S.Reals)) {
      return F.NIL;
    }
    if (piecewise ? ast.arg1().isFree(S.Piecewise)
        : (ast.arg1().isFree(S.Max) && ast.arg1().isFree(S.Min))) {
      return F.NIL;
    }
    IAST variables = ast.arg2().makeList();
    if (variables.isEmpty() || !variables
        .forAll(x -> (x.isVariable() || (x.isAST() && !x.isList())) && !SolveUtils.isDomain(x))) {
      return F.NIL;
    }
    IExpr system = ast.arg1();
    if (innermostCase(system, variables, piecewise).isNIL()) {
      return F.NIL;
    }
    try {
      if (isNumeric) {
        system = rationalizeMachineNumbers(system, engine);
        if (!system.isFree(x -> x.isInexactNumber(), false)) {
          return F.NIL;
        }
      }
      java.util.List<IExpr[]> cases = new ArrayList<IExpr[]>();
      if (!extremumCases(system, F.CEmptyList, variables, piecewise, cases)) {
        return F.NIL;
      }
      IASTAppendable solutions = F.ListAlloc(cases.size());
      Set<IExpr> keys = new HashSet<IExpr>();
      for (IExpr[] c : cases) {
        IExpr result = engine.evalQuiet(ast.setAtCopy(1, c[0]));
        if (!result.isList()) {
          return F.NIL;
        }
        IAST conditions = (IAST) c[1];
        for (IExpr solution : (IAST) result) {
          if (!solution.isListOfRules()
              || !solution.isFree(x -> x.isConditionalExpression() || x.isAST(S.C, 2), true)) {
            return F.NIL;
          }
          boolean holds = true;
          for (IExpr condition : conditions) {
            IExpr value =
                engine.evalQuiet(condition.replaceAll((IAST) solution).orElse(condition));
            if (value.isFalse() || (piecewise && !value.isTrue())) {
              holds = false;
              break;
            }
            if (!value.isTrue()) {
              return F.NIL;
            }
          }
          if (holds && keys.add(EvalAttributes.copySort((IAST) solution))) {
            solutions.append(solution);
          }
        }
      }
      IExpr result = isNumeric ? withNumericValues(solutions, engine::evalN) : solutions;
      if (result.isList()) {
        result = ((IAST) result).copy();
        EvalAttributes.sort((IASTMutable) result);
      }
      return result;
    } catch (LimitException le) {
      throw le;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Collect the systems <code>{system', conditions}</code> of all choices of the extremal arguments
   * of the <code>Max</code> and <code>Min</code> of the variables in <code>system</code>.
   *
   * @return <code>false</code> if there are too many choices or a <code>Max</code> of a list
   */
  private static boolean extremumCases(IExpr system, IAST conditions, IAST variables,
      boolean piecewise, java.util.List<IExpr[]> cases) {
    IAST occurrence = innermostCase(system, variables, piecewise);
    if (occurrence.isNIL()) {
      cases.add(new IExpr[] {system, conditions});
      return cases.size() <= MAX_EXTREMUM_CASES;
    }
    if (piecewise) {
      return piecewiseCases(system, conditions, variables, occurrence, cases);
    }
    final boolean isMax = occurrence.isAST(S.Max);
    for (int i = 1; i < occurrence.size(); i++) {
      IExpr chosen = occurrence.get(i);
      if (chosen.isList()) {
        return false;
      }
      IAST rule = F.Rule(occurrence, chosen);
      IASTAppendable next = F.ListAlloc(conditions.argSize() + occurrence.argSize());
      for (IExpr condition : conditions) {
        next.append(condition.replaceAll(rule).orElse(condition));
      }
      for (int j = 1; j < occurrence.size(); j++) {
        if (j != i) {
          next.append(isMax ? F.GreaterEqual(chosen, occurrence.get(j))
              : F.LessEqual(chosen, occurrence.get(j)));
        }
      }
      if (!extremumCases(system.replaceAll(rule).orElse(system), next, variables, false,
          cases)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The systems <code>{system', conditions}</code> of the pieces of the
   * <code>Piecewise(...)</code> <code>occurrence</code>.
   *
   * @return <code>false</code> if there are too many choices or the <code>Piecewise</code> has no
   *         list of pieces
   */
  private static boolean piecewiseCases(IExpr system, IAST conditions, IAST variables,
      IAST occurrence, java.util.List<IExpr[]> cases) {
    if (!occurrence.arg1().isListOfLists()) {
      return false;
    }
    IAST pieces = (IAST) occurrence.arg1();
    IExpr defaultValue = occurrence.argSize() >= 2 ? occurrence.arg2() : F.C0;
    IASTAppendable negations = F.ListAlloc(pieces.argSize());
    for (int i = 1; i <= pieces.argSize() + 1; i++) {
      IExpr value = defaultValue;
      IASTAppendable next = F.ListAlloc(conditions.argSize() + negations.argSize() + 1);
      next.appendArgs(conditions);
      next.appendArgs(negations);
      if (i <= pieces.argSize()) {
        IExpr piece = pieces.get(i);
        if (piece.argSize() != 2) {
          return false;
        }
        value = piece.first();
        next.append(piece.second());
        negations.append(F.Not(piece.second()));
      }
      IAST rule = F.Rule(occurrence, value);
      if (!extremumCases(system.replaceAll(rule).orElse(system), next, variables, true, cases)) {
        return false;
      }
    }
    return true;
  }

  /**
   * A <code>Max</code> or <code>Min</code> of two or more arguments with a variable, or with
   * <code>piecewise == true</code> a <code>Piecewise</code> with a variable, which has no such
   * function in its arguments; {@link F#NIL} if there is none.
   */
  private static IAST innermostCase(IExpr expr, IAST variables, boolean piecewise) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    for (int i = 1; i < ast.size(); i++) {
      IAST inner = innermostCase(ast.get(i), variables, piecewise);
      if (inner.isPresent()) {
        return inner;
      }
    }
    boolean isCase = piecewise ? ast.isAST(S.Piecewise) && ast.argSize() >= 1
        : (ast.isAST(S.Max) || ast.isAST(S.Min)) && ast.argSize() >= 2;
    if (isCase && !ast.isFree(x -> variables.contains(x), false)) {
      return ast;
    }
    return F.NIL;
  }

  /**
   * The equations of a {@code Solve(...)} call: a single equation, or the equations of a list or
   * conjunction.
   */
  private static IAST equationsOf(IExpr system) {
    if (system.isEqual()) {
      return F.list(system);
    }
    if (system.isList() || system.isAnd()) {
      IAST relations = (IAST) system;
      IASTAppendable equations = F.ListAlloc(relations.argSize());
      for (IExpr relation : relations) {
        if (relation.isEqual()) {
          equations.append(relation);
        }
      }
      return equations;
    }
    return F.CEmptyList;
  }

  /**
   * An equation of rational functions which holds identically once the common factors are cancelled
   * constrains nothing: <code>(x^2-1)/(x-1)-x-1==0</code> is solved by every <code>x</code>, so
   * <code>Solve</code> gives <code>{{}}</code> for it and drops it from a system. The same holds
   * for an identity of trigonometric functions like <code>2.5*Cos(t)^2+2.5*Sin(t)^2==2.5</code>,
   * while one whose sides differ by a nonzero constant has no solution.
   *
   * @return the <code>Solve(...)</code> ast without these equations, <code>{{}}</code> if no other
   *         relation remains, <code>{}</code> if an equation has no solution, or {@link F#NIL} if
   *         there is no such equation
   */
  private static IAST dropRationalIdentities(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 2) {
      return F.NIL;
    }
    IExpr system = ast.arg1();
    IAST variables = ast.arg2().makeList();
    IAST relations = system.isEqual() ? F.list(system)
        : system.isList() || system.isAnd() ? (IAST) system : F.CEmptyList;
    IASTAppendable remaining = F.ListAlloc(relations.argSize());
    boolean dropped = false;
    for (IExpr relation : relations) {
      if (relation.isEqual()) {
        IExpr difference = engine.evaluate(F.Subtract(relation.first(), relation.second()));
        if (difference.isAST() && !difference.isFree(x -> variables.contains(x), true)
            && !difference.isPolynomial(variables) && !hasTwoValues(difference, engine)) {
          IExpr reduced = reducedDifference(difference, variables, engine);
          if (reduced.isNumber() && ((INumber) reduced).isZero(Config.DEFAULT_ROOTS_CHOP_DELTA)) {
            dropped = true;
            continue;
          }
          if (reduced.isNumber() && reduced.isReal()) {
            // the sides differ by a nonzero constant: Cos(t)^2+Sin(t)^2==2.5
            return F.CEmptyList;
          }
        }
      }
      remaining.append(relation);
    }
    if (!dropped) {
      return F.NIL;
    }
    if (remaining.isEmpty()) {
      return F.list(F.CEmptyList);
    }
    return ast.setAtCopy(1, remaining.isAST1() ? remaining.arg1() : remaining);
  }

  /** The time for the value at one of the points of {@link #hasTwoValues(IExpr, EvalEngine)}. */
  private static final long SAMPLE_VALUE_MILLIS = 500L;

  /**
   * Whether an exact expression has different values at two rational points of its variables, so
   * that it is no constant and a common denominator needn't be calculated to see that. Rounding
   * errors would make a sum of large machine numbers look like that: with an inexact number the
   * answer is <code>false</code>.
   */
  private static boolean hasTwoValues(IExpr expr, EvalEngine engine) {
    final IAST symbols = new VariablesSet(expr).getVarList();
    if (symbols.isEmpty() || !expr.isFree(x -> x.isInexactNumber(), true)) {
      return false;
    }
    final IExpr[] values = new IExpr[2];
    for (int point = 0; point < values.length; point++) {
      final IASTAppendable rules = F.ListAlloc(symbols.argSize());
      for (int i = 1; i <= symbols.argSize(); i++) {
        rules.append(F.Rule(symbols.get(i), F.QQ(13 + 11 * i + 17 * point, 19)));
      }
      values[point] = TimeLimits.callOrNil(engine,
          () -> CompareUtil.evalPrecise(F.subst(expr, rules), 40, engine), SAMPLE_VALUE_MILLIS);
      if (!values[point].isNumber() || !values[point].isSpecialsFree()) {
        return false;
      }
    }
    final double size = 1.0 + ((INumber) values[0]).evalfc().norm();
    return ((INumber) values[1].subtract(values[0])).evalfc().norm() > 1.0e-8 * size;
  }

  /**
   * The difference of the sides of an equation brought over a common denominator, with
   * trigonometric and hyperbolic functions of the variables rewritten as exponentials first if
   * that alone doesn't reduce it to a number: <code>6.25*Cos(t)^2+6.25*Sin(t)^2-6.25</code> is
   * <code>0</code>.
   */
  private static IExpr reducedDifference(IExpr difference, IAST variables, EvalEngine engine) {
    IExpr together = engine.evalQuiet(F.Together(difference));
    if (together.isNumber() || !together.has(x -> x.isAST1()
        && (x.isTrigFunction() || x.isHyperbolicFunction())
        && !x.first().isFree(y -> variables.contains(y), true), false)) {
      return together;
    }
    return engine.evalQuiet(F.Together(F.TrigToExp(difference)));
  }

  /**
   * Whether <code>term</code>, which is indeterminate at <code>solution</code>, has a removable
   * singularity there with the value <code>0</code>: brought over a common denominator with the
   * common factors cancelled it vanishes, as <code>(x^3-1)/(x-1)-3</code> does at <code>x==1</code>.
   */
  private static boolean isRemovableZero(IExpr term, IAST solution, EvalEngine engine) {
    IExpr together = engine.evalQuiet(F.Together(term));
    IExpr value = engine.evalQuiet(together.replaceAll(solution).orElse(together));
    return value.isNumber() && ((INumber) value).isZero(Config.SPECIAL_FUNCTIONS_TOLERANCE);
  }

  /**
   * Whether a denominator contains a root of one of the variables of the <code>solution</code>:
   * <code>(x-4)/(Sqrt(x)-2)</code> is not defined at <code>x==4</code>, and this is not cancelled
   * as a common factor of polynomials would be. A constant root like <code>1+Sqrt(2)</code> is a
   * coefficient.
   */
  private static boolean hasRadicalDenominator(IExpr expr, IAST solution) {
    return expr.has(x -> x.isPower() && x.exponent().isNegativeSigned()
        && x.base().has(y -> y.isPower() && y.exponent().isFraction()
            && solution.exists(rule -> rule.isRuleAST() && y.base().has(rule.first(), true)),
            true),
        true);
  }

  /**
   * Drop a solution for which an equation evaluates to <code>Indeterminate</code> or an infinity:
   * <code>x/E^(1/x)==0</code> has no solution <code>x-&gt;0</code>, because <code>0*E^(-1/0)</code>
   * is not <code>0</code>. <code>x/Log(x)==0</code> keeps it, as <code>0/-Infinity</code> is
   * <code>0</code>.
   */
  private static IExpr dropIndeterminateSolutions(IExpr system, IExpr result, EvalEngine engine) {
    return dropIndeterminateSolutions(system, result, true, engine);
  }

  /**
   * The solutions of a numerical solver without those at which an equation is not defined: the
   * numerical value of <code>(x^3-8)/(x-2)</code> at <code>x == 2.0</code> is
   * <code>Indeterminate</code>, removable or not.
   */
  static IExpr dropSingularSolutions(IExpr system, IExpr result, EvalEngine engine) {
    return dropIndeterminateSolutions(system, result, false, engine);
  }

  /**
   * @param keepRemovable keep a solution at which the equation has a removable singularity with
   *        the value <code>0</code>
   */
  private static IExpr dropIndeterminateSolutions(IExpr system, IExpr result,
      boolean keepRemovable, EvalEngine engine) {
    if (!result.isListOfLists() || result.argSize() == 0) {
      return result;
    }
    IAST equations = equationsOf(system);
    if (equations.isEmpty()) {
      return result;
    }
    return ((IAST) result).select(solution -> {
      if (!solution.isFree(x -> x.isConditionalExpression() || x.isAST(S.C, 2), true)) {
        return true;
      }
      for (IExpr equation : equations) {
        IExpr difference = F.Subtract(equation.first(), equation.second());
        IExpr value = engine.evalQuiet(difference.replaceAll((IAST) solution).orElse(difference));
        if ((value.isIndeterminate() || value.isDirectedInfinity())
            && !(keepRemovable && !hasRadicalDenominator(difference, (IAST) solution)
                && isRemovableZero(difference, (IAST) solution, engine))) {
          return false;
        }
      }
      return true;
    });
  }

  /**
   * The relative residual above which a numerical solution of a system with machine number
   * coefficients doesn't satisfy its equations.
   */
  private static final double MAX_RELATIVE_RESIDUAL = 1.0e-6;

  /**
   * Drop the numerical solutions of a system with machine number coefficients which don't satisfy
   * an equation: a coefficient which should vanish but is left over as rounding noise (like
   * <code>5.6*10^-17*y^4</code>) gives the eliminated system roots near infinity, whose residual is
   * a sizeable part of the terms of the equation, where the residual of a solution is rounding
   * noise.
   *
   * @param ast the <code>Solve(eqns, vars, ...)</code> call
   * @param result the solutions
   * @return the solutions which satisfy every equation, or <code>result</code> if a residual
   *         can't be determined
   */
  static IExpr dropSolutionsWithLargeResiduals(IAST ast, IExpr result,
      EvalEngine engine) {
    if (!result.isListOfLists() || result.argSize() == 0) {
      return result;
    }
    IAST equations = equationsOf(ast.arg1());
    // a call without variables solves for the variables of its equations
    final IExpr unknowns =
        ast.argSize() >= 2 ? ast.arg2() : VariablesSet.getAlgebraicVariables(ast.arg1(), false);
    if (equations.isEmpty() || !unknowns.isList()) {
      return result;
    }
    final IAST variables = (IAST) unknowns;
    // the terms of lhs-rhs of every equation, expanded once for all solutions
    IASTAppendable termsOfEquations = F.ListAlloc(equations.argSize());
    for (IExpr equation : equations) {
      IExpr difference =
          engine.evaluate(F.Expand(F.Subtract(equation.first(), equation.second())));
      termsOfEquations.append(difference.isPlus() ? difference : F.list(difference));
    }
    IASTAppendable kept = F.ListAlloc(result.argSize());
    for (IExpr solution : (IAST) result) {
      IAST rules = (IAST) solution;
      if (rules.argSize() != variables.argSize() || !rules.forAll(
          r -> r.isRuleAST() && r.first().isSymbol() && r.second().isNumber())) {
        return result;
      }
      boolean satisfied = true;
      for (IExpr terms : termsOfEquations) {
        double relative = relativeResidual((IAST) terms, rules, engine);
        if (Double.isNaN(relative)) {
          return result;
        }
        if (relative > MAX_RELATIVE_RESIDUAL) {
          satisfied = false;
          break;
        }
      }
      if (satisfied) {
        kept.append(solution);
      }
    }
    return kept;
  }

  /**
   * The absolute value of <code>lhs-rhs</code> at a solution relative to the sum of the absolute
   * values of the terms of both sides, or to <code>1</code> if that sum is smaller.
   *
   * @param terms the terms of the expanded <code>lhs-rhs</code>
   * @return the relative residual, <code>0.0</code> if every term vanishes, or
   *         {@link Double#NaN} if it isn't a number
   */
  private static double relativeResidual(IAST terms, IAST rules, EvalEngine engine) {
    double real = 0.0;
    double imaginary = 0.0;
    double size = 0.0;
    IASTAppendable values = F.ListAlloc(terms.argSize());
    for (IExpr term : terms) {
      values.append(term.replaceAll(rules).orElse(term));
    }
    IExpr numeric = engine.evalQuiet(F.N(values));
    if (!numeric.isList() || numeric.argSize() != terms.argSize()) {
      return Double.NaN;
    }
    for (IExpr value : (IAST) numeric) {
      if (!value.isNumber()) {
        return Double.NaN;
      }
      org.hipparchus.complex.Complex c = ((org.matheclipse.core.interfaces.INumber) value)
          .evalfc();
      real += c.getReal();
      imaginary += c.getImaginary();
      size += c.norm();
    }
    double residual = Math.hypot(real, imaginary);
    if (!Double.isFinite(residual) || !Double.isFinite(size)) {
      return Double.NaN;
    }
    // terms which are rounding noise themselves, like Sin(Pi) evaluated in machine precision,
    // say nothing about the root: a sum below 1 is measured against 1
    return residual / Math.max(size, 1.0);
  }

  /**
   * Inverting a function for a value it cannot take gives a solution which is not finite:
   * <code>E^(I*x) == 0</code> gives <code>x -> ComplexInfinity</code> and
   * <code>Coth(x) == -1</code> gives <code>x -> -Infinity</code>. Drop these solutions.
   * <p>
   * An empty list is returned, if no finite solution remains: every value which solves the equation
   * is unattainable, so the equation has no solution. An equation whose solutions were merely not
   * found stays unevaluated instead, because no solution at all was created for it.
   * 
   * @see #isFiniteValue(IExpr)
   */
  private static IExpr dropNonFiniteSolutions(IExpr result) {
    if (result.isListOfLists() && result.argSize() > 0) {
      return ((IAST) result).select(InverseFunctionExpander::isFiniteValue);
    }
    return result;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_3;
  }

  /**
   * Append the solutions which hold only under equations on the parameters of the system, as far as
   * the {@link S#MaxExtraConditions} option allows them.
   *
   * <p>
   * {@code Solve} returns the generic solutions: the ones which need no equation on a parameter.
   * <code>a*x^2+b*x+c==0</code> is generically quadratic, so its two roots are returned and the
   * degenerate case <code>a==0</code>, in which the equation is linear, isn't. {@link S#Reduce}
   * computes that case analysis in full, so the extra solutions are read off its branches: a branch
   * whose conditions contain <code>n</code> equations on parameters is a solution which needs
   * <code>n</code> extra conditions, and it is returned as a {@link S#ConditionalExpression}.
   *
   * @param result the generic solutions
   * @param ast the {@code Solve(...)} ast
   * @param variables the variables to solve for
   * @param maxExtraConditions the value of the {@link S#MaxExtraConditions} option
   * @param engine the evaluation engine
   * @return <code>result</code> with the additional conditional solutions appended
   */
  private static IExpr appendExtraConditionSolutions(IExpr result, IAST ast, IAST variables,
      int maxExtraConditions, EvalEngine engine) {
    if (maxExtraConditions <= 0 || !variables.isList1() || !result.isListOfLists()) {
      return result;
    }
    IExpr variable = variables.arg1();
    IExpr reduced = engine.evalQuiet(F.Reduce(ast.arg1(), variable));
    if (reduced.isNIL() || !reduced.isFree(S.Reduce) || reduced.isTrue() || reduced.isFalse()) {
      return result;
    }

    IAST branches = reduced.isOr() ? (IAST) reduced : F.list(reduced);
    IASTAppendable extraSolutions = F.ListAlloc(branches.argSize());
    for (int i = 1; i < branches.size(); i++) {
      IExpr branch = branches.get(i);
      IAST relations = branch.isAnd() ? (IAST) branch : F.list(branch);
      IASTAppendable conditions = F.ast(S.And, relations.size());
      IASTAppendable values = F.ListAlloc(relations.size());
      int equationsOnParameters = 0;
      for (int j = 1; j < relations.size(); j++) {
        IExpr relation = relations.get(j);
        if (!collectSolvedValues(relation, variable, values)) {
          conditions.append(relation);
          if (relation.isEqual()) {
            equationsOnParameters++;
          }
        }
      }
      if (equationsOnParameters == 0 || equationsOnParameters > maxExtraConditions) {
        // no extra condition means the generic solution, which `result` already holds
        continue;
      }
      IExpr condition = engine.evaluate(conditions.isAST1() ? conditions.arg1() : conditions);
      for (int v = 1; v < values.size(); v++) {
        extraSolutions
            .append(F.list(F.Rule(variable, F.ConditionalExpression(values.get(v), condition))));
      }
    }
    if (extraSolutions.isAST0()) {
      return result;
    }
    IASTAppendable withExtras = ((IAST) result).copyAppendable();
    withExtras.appendArgs(extraSolutions);
    return withExtras;
  }

  /**
   * Collect the values which a relation assigns to <code>variable</code>, i.e.
   * <code>variable == value</code> or a disjunction of those.
   *
   * @return <code>false</code> if the relation assigns no value, so that it is a condition on the
   *         parameters instead
   */
  private static boolean collectSolvedValues(IExpr relation, IExpr variable,
      IASTAppendable values) {
    if (relation.isOr()) {
      IAST or = (IAST) relation;
      IASTAppendable collected = F.ListAlloc(or.argSize());
      for (int i = 1; i < or.size(); i++) {
        if (!collectSolvedValues(or.get(i), variable, collected)) {
          return false;
        }
      }
      values.appendArgs(collected);
      return true;
    }
    if (relation.isEqual() && relation.first().equals(variable)
        && relation.second().isFree(variable, true)) {
      values.append(relation.second());
      return true;
    }
    return false;
  }

  /**
   * Build the assumptions which apply while the equations are solved: the {@link S#Reals} domain
   * assumption for the solved variables, combined with the conditions of the {@link S#Assumptions}
   * option.
   *
   * <p>
   * The option replaces <code>$Assumptions</code>, its default, and adds to the assumptions which
   * the engine carries because another function like <code>Refine</code> evaluates the call.
   *
   * @param userDefinedVariables the variables to solve for
   * @param domain the domain of the solution
   * @param assumptionsOption the value of the {@link S#Assumptions} option, {@link S#Automatic} if
   *        the caller didn't write one down
   * @param currentAssumptions the assumptions the engine carries, may be <code>null</code>
   * @param engine the evaluation engine
   * @return the assumptions to solve under, or <code>null</code> if there are none
   */
  private static IAssumptions solveAssumptions(IAST userDefinedVariables, ISymbol domain,
      IExpr assumptionsOption, IAssumptions currentAssumptions, EvalEngine engine) {
    IAssumptions assumptions = currentAssumptions;
    if (domain == S.Reals) {
      assumptions = IAssumptions.extend(assumptions,
          F.mapList(userDefinedVariables, t -> F.Element(t, domain)));
    }
    return IAssumptions.extend(assumptions, OptionArgs.determineAssumptions(assumptionsOption));
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, SolveOptions.SOLVE_KEYS, SolveOptions.SOLVE_DEFAULTS);
  }
}


