package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.dsolve.DSolveEngine;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IPattern;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.QuarticSolver;

/**
 * <pre>
 * RSolve(equation, a(n), n)
 * </pre>
 */
public class RSolve extends AbstractFunctionEvaluator {

  // ====================================================================================
  // Canonical Sequences (Fibonacci & LucasL Mapping)
  // Direct Orthogonal Basis Projection for Golden Ratio polynomials
  // ====================================================================================
  static IExpr recognizeFibonacciAndLucas(IExpr expr, IExpr nVar, EvalEngine engine) {
    if (expr.isFree(x -> x.isSqrt() || x == S.GoldenRatio, false)) {
      return F.NIL;
    }

    ISymbol xSym = F.Dummy("x");
    IExpr fibX = F.Fibonacci(xSym);
    IExpr lucasX = F.LucasL(xSym);

    // Identity: phi^n = 1/2 * L_n + Sqrt(5)/2 * F_n
    // Identity: psi^n = 1/2 * L_n - Sqrt(5)/2 * F_n
    IExpr phiSub =
        engine.evaluate(F.Plus(F.Times(F.C1D2, lucasX), F.Times(F.C1D2, F.CSqrt5, fibX)));
    IExpr psiSub =
        engine.evaluate(F.Subtract(F.Times(F.C1D2, lucasX), F.Times(F.C1D2, F.CSqrt5, fibX)));

    // the golden ratio bases, and the structurally different (1/2+Sqrt(5)/2) forms
    IExpr phi = engine.evaluate(F.Times(F.C1D2, F.Plus(F.C1, F.CSqrt5)));
    IExpr psi = engine.evaluate(F.Times(F.C1D2, F.Subtract(F.C1, F.CSqrt5)));
    IExpr phiExp = engine.evaluate(F.Plus(F.C1D2, F.Times(F.C1D2, F.CSqrt5)));
    IExpr psiExp = engine.evaluate(F.Subtract(F.C1D2, F.Times(F.C1D2, F.CSqrt5)));
    // the evaluator may split phi^n into 2^(-n)*(1+Sqrt(5))^n: (1+Sqrt(5))^n == 2^n*phi^n
    IExpr twoPhi = engine.evaluate(F.Plus(F.C1, F.CSqrt5));
    IExpr twoPsi = engine.evaluate(F.Subtract(F.C1, F.CSqrt5));

    // each power gets its own exponent, like 1+n in phi^(1+n)
    IExpr replaced = expr.replaceAll(x -> {
      if (x.isPower()) {
        IExpr base = x.base();
        IExpr exponent = x.exponent();
        if (base.equals(phi) || base.equals(phiExp)) {
          return F.subst(phiSub, xSym, exponent);
        }
        if (base.equals(psi) || base.equals(psiExp)) {
          return F.subst(psiSub, xSym, exponent);
        }
        if (base.equals(twoPhi)) {
          return F.Times(F.Power(F.C2, exponent), F.subst(phiSub, xSym, exponent));
        }
        if (base.equals(twoPsi)) {
          return F.Times(F.Power(F.C2, exponent), F.subst(psiSub, xSym, exponent));
        }
      }
      return F.NIL;
    });

    if (replaced.isPresent()) {
      IExpr mapped = engine.evaluate(replaced);
      mapped = engine.evaluate(F.ExpandAll(mapped));
      mapped = engine.evaluate(F.Simplify(mapped));
      return mapped;
    }

    return F.NIL;
  }

  public RSolve() {}

  // ====================================================================================
  // Arbitrary Constant Rebaser (Canonical C(1), C(2) re-indexing)
  // Automatically absorbs fractional messy constants into fresh C identifiers.
  // Bypass Engine: If no overlapping constants exist, it preserves original AST structure!
  // ====================================================================================
  /**
   * Whether the coefficients of the bases which have constants can be chosen independently: their
   * linear map from the constants has full row rank.
   */
  private static boolean independentCoefficients(Map<IExpr, IASTAppendable> basisMap,
      IAST cVars, EvalEngine engine) {
    IASTAppendable matrix = F.ListAlloc(basisMap.size());
    for (IASTAppendable sumOfTerms : basisMap.values()) {
      IExpr coeffSum = engine.evaluate(sumOfTerms);
      if (coeffSum.isFree(x -> cVars.contains(x), true)) {
        continue;
      }
      IASTAppendable row = F.ListAlloc(cVars.argSize());
      for (int i = 1; i <= cVars.argSize(); i++) {
        IExpr derivative = engine.evaluate(F.D(coeffSum, cVars.get(i)));
        if (!derivative.isFree(x -> cVars.contains(x), true)) {
          // not linear in the constants
          return false;
        }
        row.append(derivative);
      }
      matrix.append(row);
    }
    if (matrix.argSize() > cVars.argSize()) {
      return false;
    }
    IExpr rank = engine.evaluate(F.MatrixRank(matrix));
    return rank.isInteger() && rank.toIntDefault() == matrix.argSize();
  }

  private IExpr absorbArbitraryConstants(IExpr expr, IExpr nVar, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.ExpandAll(expr));
    IAST plus;
    if (expanded.isPlus()) {
      plus = (IAST) expanded;
    } else {
      plus = F.Plus(expanded);
    }

    IASTAppendable cVars = F.ListAlloc();
    DSolveEngine.constantsOf(expanded, cVars);
    if (cVars.argSize() == 0)
      return expr;

    Map<IExpr, IASTAppendable> basisMap = new HashMap<>();

    for (IExpr term : plus) {
      IExpr coeff = F.C1;
      IExpr basis = term;

      if (term.isTimes()) {
        IASTAppendable cTimes = F.TimesAlloc();
        IASTAppendable bTimes = F.TimesAlloc();
        for (IExpr arg : (IAST) term) {
          if (arg.isFree(nVar)) {
            cTimes.append(arg);
          } else {
            bTimes.append(arg);
          }
        }
        coeff = cTimes.argSize() == 1 ? cTimes.arg1() : (cTimes.argSize() == 0 ? F.C1 : cTimes);
        basis = bTimes.argSize() == 1 ? bTimes.arg1() : (bTimes.argSize() == 0 ? F.C1 : bTimes);
      } else if (term.isFree(nVar)) {
        coeff = term;
        basis = F.C1;
      }

      basisMap.putIfAbsent(basis, F.PlusAlloc());
      basisMap.get(basis).append(coeff);
    }

    // Check if any actual constant absorption is required
    boolean collapsed = false;
    for (IASTAppendable sumOfTerms : basisMap.values()) {
      if (sumOfTerms.argSize() > 1) {
        IExpr coeffSum = engine.evaluate(sumOfTerms);
        for (int i = 1; i <= cVars.argSize(); i++) {
          if (!coeffSum.isFree(cVars.get(i))) {
            collapsed = true;
            break;
          }
        }
      }
    }

    if (collapsed && !independentCoefficients(basisMap, cVars, engine)) {
      // the coefficients of the bases are tied together: n*C(2)+n^2*C(2) has one constant, not
      // two, so a fresh constant per basis would be a wrong general solution
      collapsed = false;
    }
    if (!collapsed) {
      // No mathematical basis coefficients were merged.
      // Re-index the constants in the original expression to preserve its exact structure!
      IASTAppendable rules = F.ListAlloc(cVars.argSize());
      int cCount = 1;

      List<IExpr> sortedCVars = new ArrayList<>();
      for (int i = 1; i <= cVars.argSize(); i++)
        sortedCVars.add(cVars.get(i));
      sortedCVars.sort((a, b) -> a.toString().compareTo(b.toString()));

      for (IExpr c : sortedCVars) {
        rules.append(F.Rule(c, F.C(cCount++)));
      }
      return rules.argSize() > 0 ? engine.evaluate(F.subst(expr, rules)) : expr;
    }

    // ... Proceed with destructive collapse if terms overlapped ...
    IASTAppendable result = F.PlusAlloc();
    int cCount = 1;

    List<IExpr> sortedBases = new ArrayList<>(basisMap.keySet());
    sortedBases.sort((a, b) -> a.toString().compareTo(b.toString()));

    for (IExpr basis : sortedBases) {
      IASTAppendable sumOfTerms = basisMap.get(basis);
      IExpr coeffSum = engine.evaluate(sumOfTerms);

      boolean hasC = false;
      for (int i = 1; i <= cVars.argSize(); i++) {
        if (!coeffSum.isFree(cVars.get(i))) {
          hasC = true;
          break;
        }
      }

      if (hasC) {
        if (sumOfTerms.argSize() > 1) {
          result.append(F.Times(F.C(cCount++), basis));
        } else {
          IExpr singleCoeff = sumOfTerms.arg1();
          IExpr freshC = F.C(cCount++);
          for (int i = 1; i <= cVars.argSize(); i++) {
            singleCoeff = engine.evaluate(F.subst(singleCoeff, cVars.get(i), freshC));
          }
          result.append(F.Times(singleCoeff, basis));
        }
      } else {
        result.append(F.Times(coeffSum, basis));
      }
    }

    // Final polish to ensure any freshly combined coefficients are neatly factored together
    IExpr evaluatedResult = engine.evaluate(result);
    IExpr factored = engine.evaluate(F.Factor(evaluatedResult));
    if (factored.leafCountSimplify() < evaluatedResult.leafCountSimplify()) {
      return factored;
    }
    return evaluatedResult;
  }

  // ====================================================================================
  // Hypergeometric Integration Constant Absorption
  // ====================================================================================
  private IExpr absorbIntegrationConstants(IExpr expr, IExpr cVar, EvalEngine engine) {
    if (expr.isFree(cVar))
      return expr;

    IExpr coeff = engine.evaluate(F.Coefficient(expr, cVar));
    if (coeff.isZero())
      return expr;

    IExpr rest = engine.evaluate(F.ExpandAll(F.Subtract(expr, F.Times(coeff, cVar))));

    if (coeff.isFreeAST(S.Pochhammer) && coeff.isFreeAST(S.Gamma)) {
      return expr;
    }

    IASTAppendable newCoeff = F.TimesAlloc();
    if (coeff.isTimes()) {
      for (IExpr arg : (IAST) coeff) {
        if (arg.isNumericFunction(true))
          continue;

        if (arg.isPower() && arg.exponent().isPlus()) {
          newCoeff.append(dropNumericExponent(arg));
          continue;
        }
        newCoeff.append(pochhammerFromOne(arg));
      }
    } else if (coeff.isPower() && coeff.exponent().isPlus()) {
      newCoeff.append(dropNumericExponent(coeff));
    } else {
      newCoeff.append(pochhammerFromOne(coeff));
    }

    IExpr simplifiedCoeff = newCoeff.argSize() == 1 ? newCoeff.arg1() : newCoeff;
    if (newCoeff.argSize() == 0)
      simplifiedCoeff = F.C1;

    return engine.evaluate(F.Plus(rest, F.Times(cVar, simplifiedCoeff)));
  }

  /**
   * <code>b^(e+1)</code> for the power <code>b^(c+e)</code> with a sum exponent: the numeric terms
   * <code>c</code> of the exponent are absorbed into the integration constant.
   */
  private static IExpr dropNumericExponent(IExpr power) {
    IAST plus = (IAST) power.exponent();
    IASTAppendable newPlus = F.PlusAlloc();
    for (IExpr pArg : plus) {
      if (!pArg.isNumericFunction(true)) {
        newPlus.append(pArg);
      }
    }
    newPlus.append(F.C1);
    IExpr cleanPower = newPlus.argSize() == 1 ? newPlus.arg1() : newPlus;
    return F.Power(power.base(), cleanPower);
  }

  /**
   * The boundary conditions as equations <code>u(k) == value</code>. A condition which links
   * values of the function, like <code>a(0) == a(1)</code> from the chained condition
   * <code>a(0) == a(1) == 1</code>, is solved together with the others for the values it names.
   *
   * @param boundaryConditions the equations which are free of the recurrence variable
   * @param head the head of the unknown function
   * @param engine the evaluation engine
   * @return the conditions as values, or <code>boundaryConditions</code> itself if they already
   *         are or aren't solved uniquely
   */
  private static IASTAppendable valuesOfBoundaryConditions(IASTAppendable boundaryConditions,
      IExpr head, EvalEngine engine) {
    if (boundaryConditions.forAll(bc -> !bc.isEqual() || bc.second().isFree(head, true))) {
      return boundaryConditions;
    }
    IASTAppendable values = F.ListAlloc();
    collectValues(boundaryConditions, head, values);
    IExpr solved = engine.evalQuiet(F.Solve(boundaryConditions, values));
    if (!solved.isListOfLists() || solved.argSize() != 1) {
      return boundaryConditions;
    }
    IASTAppendable result = F.ListAlloc(solved.first().argSize());
    for (IExpr rule : (IAST) solved.first()) {
      result.append(F.Equal(rule.first(), rule.second()));
    }
    return result;
  }

  /**
   * Append the values <code>u(k)</code> of the function with the <code>head</code> in
   * <code>expr</code>.
   */
  private static void collectValues(IExpr expr, IExpr head, IASTAppendable values) {
    if (expr.isAST(head)) {
      if (!values.contains(expr)) {
        values.append(expr);
      }
    } else if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        collectValues(arg, head, values);
      }
    }
  }

  /**
   * The rules <code>lhs -&gt; rhs</code> of the equations <code>lhs == rhs</code> in
   * <code>boundaryConditions</code>.
   */
  private static IAST boundaryRules(IAST boundaryConditions) {
    IASTAppendable bcRules = F.ListAlloc();
    for (int i = 1; i <= boundaryConditions.argSize(); i++) {
      IExpr bc = boundaryConditions.get(i);
      if (bc.isEqual()) {
        bcRules.append(F.Rule(bc.first(), bc.second()));
      }
    }
    return bcRules;
  }

  /**
   * <code>Pochhammer(m, e) == Pochhammer(1, e+m-1)/(m-1)!</code> for an integer <code>m &gt; 1</code>;
   * the constant factor is absorbed into the integration constant like WMA does:
   * <code>RSolve(a(n+1) == 3*(n+2)*a(n), a(n), n)</code> gives
   * <code>3^(1+n)*C(1)*Pochhammer(1,1+n)</code>.
   */
  private static IExpr pochhammerFromOne(IExpr factor) {
    if (factor.isAST(S.Pochhammer, 3) && factor.first().isInteger()
        && ((IInteger) factor.first()).isGT(F.C1)) {
      return F.Pochhammer(F.C1,
          F.Plus(factor.second(), ((IInteger) factor.first()).subtract(F.C1)));
    }
    return factor;
  }

  // ====================================================================================
  // Helper to trigger the global SimplifyUtil Fibonacci identifier
  // ====================================================================================
  private IExpr applyFibonacciLucas(IExpr root, IExpr nVar, EvalEngine engine) {
    IExpr mapped = RSolve.recognizeFibonacciAndLucas(root, nVar, engine);
    return mapped.isPresent() ? mapped : root;
  }

  /**
   * Applies the boundary conditions to a candidate solution, acting as the single
   * general-solution-first gateway. When there are no boundary conditions the candidate is returned
   * unchanged; otherwise {@link #applyUnaryBCs} solves the arbitrary constants (or validates a
   * constant-free candidate) and returns {@link F#NIL} if the conditions cannot be satisfied, so
   * the caller can fall back to the next solver.
   */
  private IExpr acceptCandidate(IExpr candidate, IAST uFunction1Arg, IExpr nVar,
      IAST boundaryConditions, boolean hasBCs, EvalEngine engine) {
    if (candidate.isNIL()) {
      return F.NIL;
    }
    if (!hasBCs) {
      return candidate;
    }
    return applyUnaryBCs(candidate, uFunction1Arg, nVar, boundaryConditions, engine);
  }

  private IExpr applyUnaryBCs(IExpr root, IAST uFunction1Arg, IExpr nVar, IAST boundaryConditions,
      EvalEngine engine) {
    if (root.isNIL() || boundaryConditions.argSize() == 0)
      return root;

    IExpr head = uFunction1Arg.head();
    IAST headRules = F.List(F.Rule(head, F.Function(F.List(nVar), root)));

    IASTAppendable evaluatedBCs = F.ListAlloc(boundaryConditions.argSize());
    for (int k = 1; k <= boundaryConditions.argSize(); k++) {
      evaluatedBCs.append(engine.evaluate(F.subst(boundaryConditions.get(k), headRules)));
    }

    IASTAppendable cVars = F.ListAlloc();
    DSolveEngine.constantsOf(evaluatedBCs, cVars);

    if (cVars.argSize() == 0) {
      return DSolveEngine.conditionsHold(evaluatedBCs, engine) ? root : F.NIL;
    }

    // Safely filter out Tautologies (like 0 == 0) ensuring Solve doesn't choke
    IASTAppendable cleanBCs = F.ListAlloc(evaluatedBCs.argSize());
    for (int k = 1; k <= evaluatedBCs.argSize(); k++) {
      IExpr bc = evaluatedBCs.get(k);
      IExpr evalBC = engine.evaluate(bc);
      if (evalBC.isTrue())
        continue;
      if (evalBC.isFalse())
        return F.NIL; // Direct mathematical contradiction
      cleanBCs.append(evalBC.isEqual() ? evalBC : F.Equal(evalBC, F.C0));
    }

    if (cleanBCs.argSize() == 0)
      return root;

    IExpr cSols = engine.evaluate(F.SolveDistinct(cleanBCs, cVars));

    if (cSols.isList() && ((IAST) cSols).argSize() > 0) {
      IAST cSol = (IAST) ((IAST) cSols).arg1();
      return engine.evaluate(F.subst(root, cSol));
    }
    return F.NIL;
  }

  // ====================================================================================
  // Main Evaluate Method
  // ====================================================================================
  /** The nesting depth of RSolve calls of the current thread. */
  private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    final int[] depth = DEPTH.get();
    if (depth[0] > 0) {
      return evaluateEquations(ast, engine);
    }
    depth[0]++;
    try {
      return GeneratedConstants.solveWithGiven(ast, S.C, engine, x -> evaluateEquations(x, engine));
    } finally {
      depth[0]--;
    }
  }

  private IExpr evaluateEquations(final IAST ast, EvalEngine engine) {

    // an `And(...)` of equations is equivalent to a `List(...)` of equations
    final IExpr equations = SolveUtils.toEquationList(ast.arg1());

    if (equations.isList() && ast.arg2().isList()) {
      if (ast.arg2().argSize() == 1) {
        // RSolve(eqns, {y(n)}, n) is RSolve(eqns, y(n), n)
        return evaluateEquations(ast.setAtCopy(2, ast.arg2().first()), engine);
      }
      return solveSystem((IAST) equations, (IAST) ast.arg2(), ast.arg3(), engine);
    }

    final IAST arg1 = equations.makeList();
    final IExpr arg2 = ast.arg2();
    final IExpr nVar = ast.arg3();

    if (!nVar.isSymbol())
      return F.NIL;

    IAST uFunction1Arg = arg2.isAST1() ? (IAST) arg2 : F.unaryAST1(arg2, nVar);
    IExpr head = uFunction1Arg.head();

    IASTAppendable listOfEquations = F.ListAlloc(arg1.argSize());
    for (int i = 1; i <= arg1.argSize(); i++) {
      IExpr eq = arg1.get(i);
      listOfEquations.append(eq.isEqual() ? eq : F.Equal(eq, F.C0));
    }

    IASTAppendable boundaryConditions = F.ListAlloc();
    int idx = 1;
    while (idx <= listOfEquations.argSize()) {
      IExpr equation = listOfEquations.get(idx);
      if (equation.isFree(nVar)) {
        boundaryConditions.append(equation);
        listOfEquations.remove(idx);
      } else {
        idx++;
      }
    }

    boundaryConditions = valuesOfBoundaryConditions(boundaryConditions, head, engine);

    if (listOfEquations.argSize() == 1) {
      IExpr equation = listOfEquations.arg1();
      IExpr lhs = equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation;
      lhs = expandTrigsInVar(lhs, engine);
      boolean hasBCs = boundaryConditions.argSize() > 0;

      // ================================================================================
      // STRICT LINEARITY VALIDATION
      // ================================================================================
      Map<Integer, IExpr> shiftMap = new HashMap<>();
      findShifts(lhs, head, nVar, shiftMap, engine);

      boolean isNonLinear = shiftMap.isEmpty();
      IExpr rest = lhs;
      Map<Integer, IExpr> coeffs = new HashMap<>();

      if (!isNonLinear) {
        for (Map.Entry<Integer, IExpr> entry : shiftMap.entrySet()) {
          IExpr c_k = engine.evaluate(F.D(rest, entry.getValue()));
          coeffs.put(entry.getKey(), c_k);
          rest = engine.evaluate(F.Simplify(F.Subtract(rest, F.Times(c_k, entry.getValue()))));
        }

        if (!rest.isFree(head)) {
          isNonLinear = true;
        } else {
          for (IExpr c : coeffs.values()) {
            if (!c.isFree(head)) {
              isNonLinear = true;
              break;
            }
          }
        }
      }

      if (isNonLinear) {
        IExpr riccati =
            solveRiccati(lhs, uFunction1Arg, nVar, shiftMap, boundaryConditions, engine);
        if (riccati.isPresent()) {
          return formatResult(arg2, nVar, riccati);
        }
        IExpr logTransformSol = methodLogarithmicTransform(lhs, uFunction1Arg, nVar, engine);
        if (logTransformSol.isPresent()) {
          logTransformSol = applyFibonacciLucas(logTransformSol, nVar, engine);
          if (!hasBCs) {
            logTransformSol = absorbArbitraryConstants(logTransformSol, nVar, engine);
          } else {
            IExpr bcSol =
                applyUnaryBCs(logTransformSol, uFunction1Arg, nVar, boundaryConditions, engine);
            if (bcSol.isPresent())
              logTransformSol = bcSol;
            else
              return F.NIL;
          }
          return formatResult(arg2, nVar, logTransformSol);
        }
        return F.NIL;
      }

      IExpr f_n = engine.evaluate(F.Negate(rest));
      boolean isConstant = coeffs.values().stream().allMatch(c -> c.isFree(nVar));
      int startC = engine.incConstantCounter();
      IExpr root = F.NIL;

      IExpr affine =
          solveFirstOrderAffine(coeffs, f_n, head, nVar, boundaryConditions, engine, startC);
      if (affine.isPresent()) {
        return formatResult(arg2, nVar, affine);
      }

      if (hasBCs && f_n.isZero()) {
        IExpr quotient = solveHypergeometricTerm(coeffs, head, nVar, boundaryConditions, engine);
        if (quotient.isPresent()) {
          return formatResult(arg2, nVar, quotient);
        }
      }

      IExpr factored = solveLinearFactors(coeffs, f_n, head, nVar, uFunction1Arg,
          boundaryConditions, engine, startC);
      if (factored.isPresent()) {
        return formatResult(arg2, nVar, factored);
      }

      if (isConstant && f_n.isZero()) {
        IExpr exact =
            solveHighOrder(coeffs, nVar, uFunction1Arg, boundaryConditions, engine, startC);
        if (exact.isPresent()) {
          return formatResult(arg2, nVar, exact);
        }
      }

      // the characteristic roots below give the simpler form for these backward recurrences
      final boolean characteristic = isConstant && f_n.isZero()
          && shiftMap.keySet().stream().anyMatch(shift -> shift < 0);
      if (hasBCs) {
        IExpr gfSol = characteristic ? F.NIL
            : methodGF(F.Equal(lhs, F.C0), uFunction1Arg, nVar, boundaryConditions, engine);
        if (gfSol.isPresent()) {
          gfSol = applyUnaryBCs(gfSol, uFunction1Arg, nVar, boundaryConditions, engine);
          if (gfSol.isPresent()) {
            gfSol = replaceUnboundInitialConditions(gfSol, head, engine);
            gfSol = applyFibonacciLucas(gfSol, nVar, engine);
            return formatResult(arg2, nVar, gfSol);
          }
        }

        IExpr egfSol =
            methodEGF(F.Equal(lhs, F.C0), uFunction1Arg, nVar, boundaryConditions, engine);
        if (egfSol.isPresent()) {
          egfSol = applyUnaryBCs(egfSol, uFunction1Arg, nVar, boundaryConditions, engine);
          if (egfSol.isPresent()) {
            egfSol = replaceUnboundInitialConditions(egfSol, head, engine);
            egfSol = applyFibonacciLucas(egfSol, nVar, engine);
            return formatResult(arg2, nVar, egfSol);
          }
        }

        // the general solution, with its constants solved from the boundary conditions
        int constantCounter = engine.getConstantCounter();
        IExpr general =
            characteristic ? F.NIL : generalSolutionByGF(lhs, uFunction1Arg, nVar, engine);
        if (general.isPresent()) {
          general = applyUnaryBCs(general, uFunction1Arg, nVar, boundaryConditions, engine);
          if (general.isPresent()) {
            return formatResult(arg2, nVar, applyFibonacciLucas(general, nVar, engine));
          }
        }
        // the methods below number their constants from the same counter
        engine.setConstantCounter(constantCounter);
      }

      if (isConstant && f_n.isZero()) {
        if (hasBCs) {
          // Try the explicit Binet closed form first; accept it only if it satisfies the boundary
          // conditions (it is anchored at y(0)=0, y(1)=1).
          IExpr binetRoot = solveConstantCoefficientsBinet(coeffs, nVar, engine);
          root = acceptCandidate(binetRoot, uFunction1Arg, nVar, boundaryConditions, true, engine);
          if (root.isNIL()) {
            // Fall back to the general solution and solve the arbitrary constants from the BCs.
            IExpr general = solveConstantCoefficientsGeneric(coeffs, nVar, engine, startC);
            root = acceptCandidate(general, uFunction1Arg, nVar, boundaryConditions, true, engine);
          }
        } else {
          // No boundary conditions: return the general solution with arbitrary constants C(k).
          root = solveConstantCoefficientsGeneric(coeffs, nVar, engine, startC);
        }
      }

      if (root.isNIL() && coeffs.size() == 2) {
        IExpr candidate = solveFirstOrderLinear(coeffs, f_n, nVar, engine, startC);
        root = acceptCandidate(candidate, uFunction1Arg, nVar, boundaryConditions, hasBCs, engine);
      }

      if (root.isNIL() && coeffs.size() == 3) {
        IExpr candidate = solveReductionOfOrderDiscrete(coeffs, f_n, nVar, engine, startC);
        root = acceptCandidate(candidate, uFunction1Arg, nVar, boundaryConditions, hasBCs, engine);
      }

      if (root.isPresent()) {
        root = applyFibonacciLucas(root, nVar, engine);
        if (!hasBCs) {
          root = absorbArbitraryConstants(root, nVar, engine);
        }
        return formatResult(arg2, nVar, root);
      }

      if (!hasBCs) {
        IExpr gfSol = generalSolutionByGF(lhs, uFunction1Arg, nVar, engine);
        if (gfSol.isPresent()) {
          gfSol = applyFibonacciLucas(gfSol, nVar, engine);
          gfSol = absorbArbitraryConstants(gfSol, nVar, engine);
          return formatResult(arg2, nVar, gfSol);
        }

        IExpr egfSol =
            methodEGF(F.Equal(lhs, F.C0), uFunction1Arg, nVar, boundaryConditions, engine);
        if (egfSol.isPresent()) {
          egfSol = replaceUnboundInitialConditions(egfSol, head, engine);
          egfSol = consistentGeneralSolution(egfSol, lhs, head, nVar, engine);
          if (egfSol.isPresent()) {
            egfSol = applyFibonacciLucas(egfSol, nVar, engine);
            egfSol = absorbArbitraryConstants(egfSol, nVar, engine);
            return formatResult(arg2, nVar, egfSol);
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * The general solution of the recurrence <code>lhs == 0</code> from its generating function, the
   * initial values replaced by the constants <code>C(k)</code>.
   *
   * @return {@link F#NIL} if the generating function method fails or its solution doesn't solve
   *         the recurrence
   */
  private @AllowNIL IExpr generalSolutionByGF(IExpr lhs, IAST uFunction1Arg, IExpr nVar,
      EvalEngine engine) {
    IExpr gfSol = methodGF(F.Equal(lhs, F.C0), uFunction1Arg, nVar, F.CEmptyList, engine);
    if (gfSol.isNIL()) {
      return F.NIL;
    }
    IExpr head = uFunction1Arg.head();
    gfSol = replaceUnboundInitialConditions(gfSol, head, engine);
    return consistentGeneralSolution(gfSol, lhs, head, nVar, engine);
  }

  /**
   * The first order Riccati recurrence <code>y(n+1) == (a*y(n)+b)/(c*y(n)+d)</code> with constants
   * <code>a, b, c != 0, d</code>, given as <code>A*y(n)*y(n+1) + B*y(n+1) + C*y(n) + D == 0</code>.
   * With <code>c*y(n)+d == u(n+1)/u(n)</code> it is the linear recurrence
   * <code>u(n+2) - (a+d)*u(n+1) + (a*d-b*c)*u(n) == 0</code> with <code>u(0) == 1</code> and
   * <code>u(1) == c*y(0)+d</code>. The coefficients don't depend on <code>n</code>, so any two
   * consecutive values like <code>y(n-1)</code> and <code>y(n)</code> give the same recurrence, and
   * an initial value <code>y(k)</code> shifts the solution from <code>y(0)</code> by <code>k</code>.
   *
   * @return the solution <code>y(n)</code>, or {@link F#NIL} if the recurrence has another form
   */
  private IExpr solveRiccati(IExpr lhs, IAST uFunction1Arg, IExpr nVar,
      Map<Integer, IExpr> shiftMap, IAST boundaryConditions, EvalEngine engine) {
    if (shiftMap.size() != 2) {
      return F.NIL;
    }
    final int first = java.util.Collections.min(shiftMap.keySet());
    if (!shiftMap.containsKey(first + 1)) {
      return F.NIL;
    }
    final IExpr head = uFunction1Arg.head();
    // y(n) is v and y(n+1) is w in the polynomial A*v*w + B*w + C*v + D
    final ISymbol v = F.Dummy("v");
    final ISymbol w = F.Dummy("w");
    IExpr poly = F.subst(lhs, x -> {
      if (x.equals(shiftMap.get(first))) {
        return v;
      }
      return x.equals(shiftMap.get(first + 1)) ? w : F.NIL;
    });
    poly = engine.evaluate(F.Expand(F.Numerator(F.Together(poly))));
    if (!poly.isFree(head) || !poly.isFree(nVar) || !poly.isPolynomial(F.list(v, w))) {
      return F.NIL;
    }
    IExpr pq = engine.evaluate(F.Coefficient(poly, F.Times(v, w)));
    IExpr qTerm = engine.evaluate(F.ReplaceAll(F.Coefficient(poly, w, F.C1), F.Rule(v, F.C0)));
    IExpr pTerm = engine.evaluate(F.ReplaceAll(F.Coefficient(poly, v, F.C1), F.Rule(w, F.C0)));
    IExpr absolute =
        engine.evaluate(F.ReplaceAll(poly, F.list(F.Rule(v, F.C0), F.Rule(w, F.C0))));
    IExpr remainder = engine.evaluate(F.Expand(F.Subtract(poly, F.Plus(F.Times(pq, v, w),
        F.Times(qTerm, w), F.Times(pTerm, v), absolute))));
    if (pq.isZero() || !remainder.isZero()) {
      return F.NIL;
    }
    final IExpr a = engine.evaluate(F.Negate(pTerm));
    final IExpr b = engine.evaluate(F.Negate(absolute));
    final IExpr c = pq;
    final IExpr d = qTerm;
    IExpr determinant = engine.evaluate(F.Subtract(F.Times(a, d), F.Times(b, c)));
    if (determinant.isZero()) {
      return F.NIL;
    }
    // the initial value y(k), or a constant which the conditions determine
    IExpr y0 = F.NIL;
    IExpr start = F.C0;
    if (boundaryConditions.argSize() == 1 && boundaryConditions.arg1().isEqual()
        && boundaryConditions.arg1().first().isAST(head, 2)
        && boundaryConditions.arg1().first().first().isInteger()
        && boundaryConditions.arg1().second().isFree(head)) {
      y0 = boundaryConditions.arg1().second();
      start = boundaryConditions.arg1().first().first();
    }
    final boolean constantStart = y0.isNIL();
    final IExpr constant = constantStart ? F.C(engine.incConstantCounter()) : F.NIL;
    // u(1)/u(0) with u(0) == 1
    final IExpr u1 = constantStart ? F.NIL : engine.evaluate(F.Plus(F.Times(c, y0), d));
    final IExpr sum = engine.evaluate(F.Plus(a, d));
    final IExpr discriminant =
        engine.evaluate(F.Subtract(F.Sqr(sum), F.Times(F.C4, determinant)));
    IExpr root;
    if (discriminant.isZero()) {
      // u(n) == (1 + k*n)*r^n for the double root r of the characteristic polynomial
      IExpr r = engine.evaluate(F.Times(F.C1D2, sum));
      IExpr k = constantStart ? constant : engine.evaluate(F.Subtract(F.Divide(u1, r), F.C1));
      root = engine.evaluate(F.Together(F.Divide(F.Subtract(
          F.Divide(F.Times(r, F.Plus(F.C1, F.Times(k, F.Plus(nVar, F.C1)))),
              F.Plus(F.C1, F.Times(k, nVar))),
          d), c)));
    } else {
      // u(n) == p*r1^n + q*r2^n for the two roots of the characteristic polynomial; without an
      // initial value it is r1^(n+1) + C(1)*r2^(n+1)
      IExpr sqrt = engine.evaluate(F.Sqrt(discriminant));
      IExpr r1 = engine.evaluate(F.Times(F.C1D2, F.Plus(sum, sqrt)));
      IExpr r2 = engine.evaluate(F.Times(F.C1D2, F.Subtract(sum, sqrt)));
      IExpr p = constantStart ? r1 : engine.evaluate(F.Divide(F.Subtract(u1, r2), sqrt));
      IExpr q = constantStart ? engine.evaluate(F.Times(constant, r2))
          : engine.evaluate(F.Divide(F.Subtract(r1, u1), sqrt));
      // (u(n+1)/u(n) - d)/c as one quotient
      IExpr numerator =
          F.Plus(F.Times(engine.evaluate(F.Simplify(F.Times(p, F.Subtract(r1, d)))),
              F.Power(r1, nVar)),
              F.Times(engine.evaluate(F.Simplify(F.Times(q, F.Subtract(r2, d)))),
                  F.Power(r2, nVar)));
      IExpr denominator = F.Times(c,
          F.Plus(F.Times(engine.evaluate(F.Simplify(p)), F.Power(r1, nVar)),
              F.Times(engine.evaluate(F.Simplify(q)), F.Power(r2, nVar))));
      root = engine.evaluate(F.Divide(numerator, denominator));
    }
    if (constantStart && boundaryConditions.argSize() > 0) {
      return applyUnaryBCs(root, uFunction1Arg, nVar, boundaryConditions, engine);
    }
    if (!start.isZero()) {
      root = engine.evaluate(F.subst(root, nVar, F.Subtract(nVar, start)));
    }
    return root;
  }

  private IExpr expandTrigsInVar(IExpr expr, EvalEngine engine) {
    if (!expr.isFreeAST(x -> x.isTrigFunction())) {
      return engine.evaluate(F.TrigToExp(expr));
    }
    return expr;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_3_3;
  }

  private void extractInitialValues(IExpr expr, IExpr head, IASTAppendable initVals) {
    if (expr.isAST(head, 2) && expr.first().isInteger()) {
      boolean found = false;
      for (int i = 1; i <= initVals.argSize(); i++) {
        if (initVals.get(i).equals(expr)) {
          found = true;
          break;
        }
      }
      if (!found) {
        initVals.append(expr);
      }
    } else if (expr.isAST()) {
      ((IAST) expr).forEach(arg -> extractInitialValues(arg, head, initVals));
    }
  }

  private void findShifts(IExpr expr, IExpr aHead, IExpr nVar, Map<Integer, IExpr> shiftMap,
      EvalEngine engine) {
    if (expr.isAST(aHead, 2)) {
      IExpr diff = engine.evaluate(F.Simplify(F.Subtract(expr.first(), nVar)));
      if (diff.isInteger())
        shiftMap.put(diff.toIntDefault(), expr);
    } else if (expr.isAST()) {
      for (IExpr child : (IAST) expr)
        findShifts(child, aHead, nVar, shiftMap, engine);
    }
  }

  /**
   * Write an equation which holds for all <code>n</code> without a negative shift like
   * <code>a(n-2)</code>, so that its Z transform contains the initial values <code>a(0),
   * a(1), ...</code> and not the values before them.
   */
  private IExpr forwardShifts(IExpr equation, IAST functionHeads, IExpr nVar, EvalEngine engine) {
    Map<Integer, IExpr> shiftMap = new HashMap<>();
    for (IExpr head : functionHeads) {
      findShifts(equation, head, nVar, shiftMap, engine);
    }
    int min = 0;
    for (int shift : shiftMap.keySet()) {
      min = Math.min(min, shift);
    }
    return min == 0 ? equation : F.subst(equation, nVar, F.Subtract(nVar, F.ZZ(min)));
  }

  private IExpr formatResult(IExpr targetVar, IExpr nVar, IExpr root) {
    IASTAppendable resultList = F.ListAlloc();
    if (targetVar.isSymbol()) {
      resultList.append(F.List(F.Rule(targetVar, F.Function(F.List(nVar), root))));
    } else {
      resultList.append(F.List(F.Rule(targetVar, root)));
    }
    return resultList;
  }

  private IExpr methodEGF(IExpr equation, IAST uFunction1Arg, IExpr nVar, IAST boundaryConditions,
      EvalEngine engine) {
    IExpr xDummy = F.Dummy("xEGF");
    IExpr eFunc = F.unaryAST1(uFunction1Arg.head(), xDummy);

    IExpr eLhs = engine
        .evaluate(F.ternaryAST3(S.ExponentialGeneratingFunction, equation.first(), nVar, xDummy));
    IExpr eRhs = engine
        .evaluate(F.ternaryAST3(S.ExponentialGeneratingFunction, equation.second(), nVar, xDummy));

    if (!eLhs.isFreeAST(S.ExponentialGeneratingFunction)
        || !eRhs.isFreeAST(S.ExponentialGeneratingFunction)) {
      return F.NIL;
    }
    IExpr eEq = F.Equal(eLhs, eRhs);

    IExpr dsolveRes = engine.evaluate(F.DSolve(eEq, eFunc, xDummy));
    if (dsolveRes.isList() && ((IAST) dsolveRes).argSize() > 0 && !dsolveRes.isAST(S.DSolve)) {
      IExpr ySol = F.NIL;
      IAST firstSol = (IAST) ((IAST) dsolveRes).arg1();
      for (int i = 1; i <= firstSol.argSize(); i++) {
        if (firstSol.get(i).isRule() && firstSol.get(i).first().equals(eFunc)) {
          ySol = firstSol.get(i).second();
        }
      }

      if (ySol.isPresent()) {
        IExpr coeff = engine.evaluate(
            F.Times(F.Factorial(nVar), F.SeriesCoefficient(ySol, F.List(xDummy, F.C0, nVar))));
        if (coeff.isFree(S.SeriesCoefficient, true)) {
          // Allow `evaluate` wrapper to apply boundary conditions globally instead of duplicating
          // here
          return coeff;
        }
      }
    }
    return F.NIL;
  }

  // ====================================================================================
  // Generates and evaluates the ODE proxy system from Z-Transform differential properties
  // ====================================================================================
  private IExpr methodGF(IExpr equation, IAST uFunction1Arg, IExpr nVar, IAST boundaryConditions,
      EvalEngine engine) {
    equation = forwardShifts(equation, F.list(uFunction1Arg.head()), nVar, engine);
    IExpr zDummy = F.Dummy("zGF");
    IExpr gFunc = F.ZTransform(uFunction1Arg, nVar, zDummy);
    IExpr gDummyFunc = F.Dummy("G");
    IExpr gDummy = F.unaryAST1(gDummyFunc, zDummy);

    IExpr zLhs = engine.evaluate(F.ZTransform(equation.first(), nVar, zDummy));
    IExpr zRhs = engine.evaluate(F.ZTransform(equation.second(), nVar, zDummy));
    IExpr zEq = F.Equal(zLhs, zRhs);

    if (boundaryConditions.argSize() > 0) {
      zEq = engine.evaluate(F.subst(zEq, boundaryRules(boundaryConditions)));
    }

    // Intercept abstract derivatives spawned by ZTransform(n*a(n)) and map directly to G(z)
    IASTAppendable gRules = F.ListAlloc();
    gRules.append(F.Rule(gFunc, gDummy));
    for (int i = 1; i <= 5; i++) {
      IExpr diG = engine.evaluate(F.D(gDummy, F.List(zDummy, F.ZZ(i))));
      IExpr diZ = F.ternaryAST3(F.Derivative(F.C0, F.C0, F.ZZ(i)).apply(S.ZTransform),
          uFunction1Arg, nVar, zDummy);
      gRules.append(F.Rule(diZ, diG));
    }

    zEq = engine.evaluate(F.subst(zEq, gRules));

    IExpr gVal = F.NIL;
    boolean isODE = !zEq.isFree(S.Derivative) || !zEq.isFree(S.D);

    if (isODE) {
      int savedCounter = engine.getConstantCounter();
      try {
        IExpr dsolveRes = engine.evaluate(F.DSolve(F.List(zEq), F.List(gDummyFunc), zDummy));
        if (dsolveRes.isList() && ((IAST) dsolveRes).argSize() > 0 && !dsolveRes.isAST(S.DSolve)) {
          IAST firstSol = (IAST) ((IAST) dsolveRes).arg1();
          for (int j = 1; j <= firstSol.argSize(); j++) {
            IExpr rule = firstSol.get(j);
            if (rule.isRule() && rule.first().equals(gDummyFunc)) {
              gVal = rule.second();
              if (gVal.isAST(S.Function)) {
                gVal = engine.evaluate(F.unaryAST1(gVal, zDummy));
              }
              break;
            }
          }
        }
      } finally {
        engine.setConstantCounter(savedCounter);
      }
    } else {
      IExpr gSolList = engine.evaluate(F.SolveDistinct(zEq, F.List(gDummy)));
      if (gSolList.isList() && ((IAST) gSolList).argSize() > 0) {
        IAST firstSol = (IAST) ((IAST) gSolList).arg1();
        for (int j = 1; j <= firstSol.argSize(); j++) {
          IExpr rule = firstSol.get(j);
          if (rule.isRule() && rule.first().equals(gDummy)) {
            gVal = rule.second();
            break;
          }
        }
      }
    }

    if (gVal.isPresent()) {
      IExpr a_n = engine.evaluate(F.InverseZTransform(gVal, zDummy, nVar));
      if (!a_n.isFree(S.InverseZTransform) || !a_n.isFree(S.ZTransform)) {
        // Maclaurin Series Coefficient Fallback: Z^-1{G(z)} = [x^n] G(1/x)
        IExpr xSC = F.Dummy("xSC");
        IExpr gValX = engine.evalQuiet(F.subst(gVal, zDummy, F.Power(xSC, F.CN1)));
        IExpr sc = engine.evalQuiet(F.SeriesCoefficient(gValX, F.List(xSC, F.C0, nVar)));
        if (sc.isPresent() && sc.isFree(S.SeriesCoefficient, true)) {
          a_n = sc;
        } else {
          return F.NIL;
        }
      }
      IExpr simplified = engine.evaluate(F.Simplify(a_n));
      if (simplified.isFree(uFunction1Arg)) {
        return simplified;
      }
    }
    return F.NIL;
  }

  private IExpr methodLogarithmicTransform(IExpr equation, IAST uFunction1Arg, IExpr nVar,
      EvalEngine engine) {
    IExpr head = uFunction1Arg.head();
    IExpr[] shiftPower = new IExpr[] {F.NIL};

    equation.accept(new org.matheclipse.core.visit.VisitorExpr() {
      @Override
      public IExpr visitAST(IAST ast) {
        if (ast.isAST(head, 2)) {
          IExpr arg = ast.arg1();
          if (arg.isPower() && arg.first().equals(nVar)) {
            shiftPower[0] = arg.second();
          } else if (arg.isSqrt() && arg.first().equals(nVar)) {
            shiftPower[0] = F.C1D2;
          }
        }
        return super.visitAST(ast);
      }
    });

    if (!shiftPower[0].isPresent() || !shiftPower[0].isNumericFunction(true)) {
      return F.NIL;
    }

    IExpr q = shiftPower[0];
    IExpr b = engine.evaluate(F.Power(q, F.CN1));

    IExpr mDummy = F.Dummy("m");
    IExpr dDummy = F.Dummy("d");

    IExpr nSub = engine.evaluate(F.Power(S.E, F.Power(b, mDummy)));
    IExpr transformedLhs = engine.evaluate(F.subst(equation, nVar, nSub));
    transformedLhs = engine.evaluate(F.PowerExpand(transformedLhs));

    IASTAppendable dRules = F.ListAlloc();
    transformedLhs.accept(new org.matheclipse.core.visit.VisitorExpr() {
      @Override
      public IExpr visitAST(IAST ast) {
        if (ast.isAST(head, 2)) {
          IExpr arg = ast.arg1();
          IExpr indexCalculation = F.Divide(F.Log(F.Log(arg)), F.Log(b));
          IExpr cleanIndex = engine.evaluate(F.Simplify(F.PowerExpand(indexCalculation)));
          dRules.append(F.Rule(ast, F.unaryAST1(dDummy, cleanIndex)));
        }
        return super.visitAST(ast);
      }
    });

    if (dRules.argSize() == 0)
      return F.NIL;

    IExpr linearLhs = engine.evaluate(F.subst(transformedLhs, dRules));
    IExpr linearSolution =
        engine.evaluate(F.RSolve(F.Equal(linearLhs, F.C0), F.unaryAST1(dDummy, mDummy), mDummy));

    if (linearSolution.isList() && ((IAST) linearSolution).argSize() > 0) {
      IAST firstSol = (IAST) ((IAST) linearSolution).arg1();
      if (firstSol.argSize() > 0 && firstSol.arg1().isRule()) {
        IExpr dResult = firstSol.arg1().second();

        // Rejects non-closed-form solutions for logarithmic transformations.
        // This avoids returning mathematically ill-defined continuous sums (e.g., upper bounds like
        // Log(Log(n)))
        if (!dResult.isFreeAST(S.Sum) || !dResult.isFreeAST(S.Product)) {
          return F.NIL;
        }

        IExpr mResub = engine.evaluate(F.Divide(F.Log(F.Log(nVar)), F.Log(b)));
        return engine.evaluate(F.Simplify(F.subst(dResult, mDummy, mResub)));
      }
    }
    return F.NIL;
  }

  /** The first value of n at which a general solution is checked against its recurrence. */
  private static final int FIRST_CHECK = 3;

  /**
   * The general solution <code>candidate</code> with free constants <code>C(k)</code>, if it
   * satisfies the recurrence <code>lhs == 0</code>. The initial values which a generating function
   * leaves free aren't always independent: then the residuals at several <code>n</code> are linear
   * equations in the constants, whose solution ties them together.
   *
   * @return {@link F#NIL} if no choice of the constants satisfies the recurrence
   */
  @AllowNIL
  private static IExpr consistentGeneralSolution(IExpr candidate, IExpr lhs, IExpr head,
      IExpr nVar, EvalEngine engine) {
    IASTAppendable constants = F.ListAlloc();
    DSolveEngine.constantsOf(candidate, constants);
    if (constants.isEmpty()) {
      return candidate;
    }
    // the constants as symbols, for D and Solve
    IASTAppendable toSymbols = F.ListAlloc(constants.argSize());
    IASTAppendable toConstants = F.ListAlloc(constants.argSize());
    IASTAppendable symbols = F.ListAlloc(constants.argSize());
    for (IExpr c : constants) {
      ISymbol symbol = F.Dummy("c" + symbols.argSize());
      symbols.append(symbol);
      toSymbols.append(F.Rule(c, symbol));
      toConstants.append(F.Rule(symbol, c));
    }
    IExpr general = F.subst(candidate, toSymbols);
    IAST equations = residualEquations(general, lhs, head, nVar, constants.argSize() + 2, engine);
    if (equations == null || !equations.forAll(e -> isLinearIn(e.first(), symbols, engine))) {
      // residuals which aren't numbers or linear in the constants aren't decided here
      return candidate;
    }
    if (equations.isEmpty()) {
      return candidate;
    }
    IExpr solved = engine.evalQuiet(F.Solve(equations, symbols));
    if (!solved.isListOfLists() || solved.argSize() != 1) {
      return F.NIL;
    }
    IExpr tied = engine.evaluate(F.ExpandAll(F.subst(general, (IAST) solved.first())));
    IAST rest = residualEquations(tied, lhs, head, nVar, constants.argSize() + 4, engine);
    if (rest == null || !rest.isEmpty()) {
      return F.NIL;
    }
    return engine.evaluate(F.subst(tied, toConstants));
  }

  /** Whether <code>r</code> is a numeric linear expression in the <code>symbols</code>. */
  private static boolean isLinearIn(IExpr r, IAST symbols, EvalEngine engine) {
    IExpr rest = engine.evalQuiet(F.subst(r, x -> symbols.contains(x) ? F.C0 : F.NIL));
    if (!rest.isNumericFunction(true)) {
      return false;
    }
    for (IExpr symbol : symbols) {
      IExpr derivative = engine.evalQuiet(F.D(r, symbol));
      if (!derivative.isNumericFunction(true)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The equations <code>residual(m) == 0</code>, <code>m = FIRST_CHECK, ...</code>, of the
   * recurrence <code>lhs == 0</code> at <code>a = candidate</code> which don't hold identically.
   *
   * @return <code>null</code> if a residual is no number or linear expression in the constants
   */
  private static IAST residualEquations(IExpr candidate, IExpr lhs, IExpr head, IExpr nVar,
      int count, EvalEngine engine) {
    // applied before n is replaced by numbers, which would also replace the parameter of the
    // Function
    IExpr substituted = engine.evalQuiet(
        F.subst(lhs, F.List(F.Rule(head, F.Function(F.List(nVar), candidate)))));
    IASTAppendable equations = F.ListAlloc(count);
    for (int m = FIRST_CHECK; m < FIRST_CHECK + count; m++) {
      engine.checkTimeLimit();
      IExpr residual =
          engine.evalQuiet(F.Together(F.ExpandAll(F.subst(substituted, nVar, F.ZZ(m)))));
      if (residual.isZero()) {
        continue;
      }
      if (residual.isFree(x -> x.isIndeterminate() || x.isDirectedInfinity(), true)
          && engine.evalQuiet(F.PossibleZeroQ(residual)).isTrue()) {
        // a zero which Together doesn't reduce, like a sum of radicals or circular functions
        continue;
      }
      if (!residual.isFree(x -> x.isIndeterminate() || x.isDirectedInfinity(), true)
          || !residual.isFree(head, true)) {
        return null;
      }
      equations.append(F.Equal(residual, F.C0));
    }
    return equations;
  }

  private IExpr replaceUnboundInitialConditions(IExpr expr, IExpr head, EvalEngine engine) {
    IASTAppendable initVals = F.ListAlloc();
    extractInitialValues(expr, head, initVals);

    if (initVals.argSize() == 0)
      return expr;

    IASTAppendable rules = F.ListAlloc(initVals.argSize());
    int cIndex = engine.incConstantCounter();
    for (int i = 1; i <= initVals.argSize(); i++) {
      rules.append(F.Rule(initVals.get(i), F.C(cIndex++)));
    }

    IExpr res = engine.evaluate(F.subst(expr, rules));
    res = engine.evaluate(F.ExpandAll(res));
    IExpr cPattern = F.C(F.$b());
    res = engine.evaluate(F.Collect(res, cPattern));

    return res;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    super.setUp(newSymbol);
  }

  /**
   * The solution <code>v*Product(p(k), {k, i, n-1})</code> of <code>a(n+1) == p(n)*a(n)</code> with
   * the single initial value <code>a(i) == v</code>, for a rational function <code>p</code> which
   * isn't a polynomial and has no zero or pole at the integers <code>&gt;= i</code>.
   *
   * @return {@link F#NIL} for any other recurrence, or if the product has no closed form
   */
  private static @AllowNIL IExpr solveHypergeometricTerm(Map<Integer, IExpr> coeffs, IExpr head,
      IExpr nVar, IAST boundaryConditions, EvalEngine engine) {
    if (coeffs.size() != 2 || boundaryConditions.argSize() != 1) {
      return F.NIL;
    }
    final int max = Collections.max(coeffs.keySet());
    final int min = Collections.min(coeffs.keySet());
    final IExpr condition = boundaryConditions.arg1();
    if (max - min != 1 || !condition.isEqual() || !condition.first().isAST(head, 2)
        || !condition.first().first().isInteger() || !condition.second().isFree(head)) {
      return F.NIL;
    }
    final IInteger start = (IInteger) condition.first().first();
    final IExpr ratio = engine.evaluate(F.Factor(F.Together(F.subst(
        F.Negate(F.Divide(coeffs.get(min), coeffs.get(max))), nVar,
        F.Subtract(nVar, F.ZZ(min))))));
    final IExpr numerator = engine.evaluate(F.Numerator(ratio));
    final IExpr denominator = engine.evaluate(F.Denominator(ratio));
    if (denominator.isFree(nVar)
        || !ratio.isRationalFunctionShape(x -> x.equals(nVar) || x.isRational())) {
      return F.NIL;
    }
    for (IExpr polynomial : new IExpr[] {numerator, denominator}) {
      final int root = largestIntegerRoot(engine.evaluate(F.Expand(polynomial)), nVar, engine);
      if (root != Integer.MIN_VALUE && start.isLE(F.ZZ(root))) {
        return F.NIL;
      }
    }
    final IExpr k = F.Dummy("k");
    final IExpr product = engine.evalQuiet(
        F.Product(F.subst(ratio, nVar, k), F.list(k, start, F.Subtract(nVar, F.C1))));
    if (!product.isFree(x -> x == S.Product || x.equals(k), true) || !product.isSpecialsFree()) {
      return F.NIL;
    }
    return engine.evaluate(F.Times(condition.second(), product));
  }

  private IExpr solveFirstOrderLinear(Map<Integer, IExpr> coeffs, IExpr f_n, IExpr nVar,
      EvalEngine engine, int startC) {
    int max = Collections.max(coeffs.keySet());
    int min = Collections.min(coeffs.keySet());
    if (max - min != 1)
      return F.NIL;

    IExpr c0 = coeffs.get(min);
    IExpr c1 = coeffs.get(max);
    IExpr shiftExpr = engine.evaluate(F.Subtract(F.Plus(nVar, F.C1), F.ZZ(max)));
    IExpr c1_sh = engine.evaluate(F.subst(c1, nVar, shiftExpr));
    IExpr c0_sh = engine.evaluate(F.subst(c0, nVar, shiftExpr));
    IExpr f_sh = engine.evaluate(F.subst(f_n, nVar, shiftExpr));

    IExpr p_n = engine.evaluate(F.Simplify(F.Divide(F.Negate(c0_sh), c1_sh)));
    IExpr q_n = engine.evaluate(F.Simplify(F.Divide(f_sh, c1_sh)));

    IExpr K = F.Dummy("K");
    IExpr p_K = engine.evaluate(F.subst(p_n, nVar, K));
    // the product starts past the integer zeros and poles of p and the poles of q: a factor 0
    // would make the homogeneous solution vanish for all larger n
    int lower = 1;
    for (IExpr polynomial : new IExpr[] {F.Numerator(p_n), F.Denominator(p_n)}) {
      int root = largestIntegerRoot(engine.evaluate(polynomial), nVar, engine);
      if (root != Integer.MIN_VALUE) {
        lower = Math.max(lower, root + 1);
      }
    }
    int qRoot = largestIntegerRoot(engine.evaluate(F.Denominator(q_n)), nVar, engine);
    if (qRoot != Integer.MIN_VALUE) {
      lower = Math.max(lower, qRoot + 2);
    }
    IInteger lowerLimit = F.ZZ(lower);

    IExpr prod = org.matheclipse.core.reflection.system.Product.tryClosedFormReduction(p_K, K,
        lowerLimit, F.Subtract(nVar, F.C1), true, engine);
    if (!prod.isPresent()) {
      prod = F.Product(p_K, F.List(K, lowerLimit, F.Subtract(nVar, F.C1)));
    }

    IExpr C1 = F.C(startC);
    IExpr a_h_raw = engine.evaluate(F.Times(C1, prod));

    if (q_n.isZero()) {
      IExpr a_h_clean = absorbIntegrationConstants(a_h_raw, C1, engine);
      return engine.evaluate(F.ExpandAll(a_h_clean));
    } else {
      IExpr a_h_noC = engine.evaluate(F.subst(a_h_raw, C1, F.C1));
      IExpr a_h_Kp1 = engine.evaluate(F.subst(a_h_noC, nVar, F.Plus(K, F.C1)));
      IExpr q_K = engine.evaluate(F.subst(q_n, nVar, K));

      IExpr sumTerm = engine.evaluate(F.Simplify(F.PowerExpand(F.Divide(q_K, a_h_Kp1))));
      IExpr sum = engine.evaluate(
          F.Sum(sumTerm, F.List(K, F.ZZ(lower - 1), F.Subtract(nVar, F.C1))));
      IExpr a_p = engine.evaluate(F.Times(a_h_noC, sum));

      IExpr a_h_clean = absorbIntegrationConstants(a_h_raw, C1, engine);
      return engine.evaluate(F.ExpandAll(F.Plus(a_h_clean, a_p)));
    }
  }

  /**
   * The largest integer root of a polynomial in <code>n</code> with rational coefficients.
   *
   * @return {@link Integer#MIN_VALUE} if it has no integer root or its roots aren't decided, like
   *         for symbolic coefficients
   */
  private static int largestIntegerRoot(IExpr polynomial, IExpr n, EvalEngine engine) {
    if (polynomial.isFree(n)) {
      return Integer.MIN_VALUE;
    }
    if (!polynomial.isPolynomial(F.list(n))) {
      return Integer.MIN_VALUE;
    }
    IExpr coefficients = engine.evalQuiet(F.CoefficientList(polynomial, n));
    if (!coefficients.isList() || !((IAST) coefficients).forAll(IExpr::isRational)) {
      return Integer.MIN_VALUE;
    }
    IExpr roots = engine.evalQuiet(F.Solve(F.Equal(polynomial, F.C0), n));
    if (!roots.isList()) {
      return Integer.MIN_VALUE;
    }
    int largest = Integer.MIN_VALUE;
    for (IExpr solution : (IAST) roots) {
      IExpr value = solution.isList1() && solution.first().isRuleAST() ? solution.first().second()
          : F.NIL;
      int k = value.isInteger() ? value.toIntDefault() : Integer.MIN_VALUE;
      if (k != Integer.MIN_VALUE && k > largest) {
        largest = k;
      }
    }
    return largest;
  }

  /**
   * The recurrence <code>a(n+1) == c*a(n) + d</code> with constants <code>c != 0, 1</code> and
   * <code>d</code>. Without conditions the solution is
   * <code>d*c^n*(1-c^(-n))/(c-1) + c^(n-1)*C(1)</code>; with one condition
   * <code>a(n0) == v</code> it is <code>v*c^(n-n0) + d*(c^(n-n0)-1)/(c-1)</code> over one common
   * denominator.
   *
   * @return {@link F#NIL} if the recurrence or the conditions have another form
   */
  private IExpr solveFirstOrderAffine(Map<Integer, IExpr> coeffs, IExpr f_n, IExpr head,
      IExpr nVar, IAST boundaryConditions, EvalEngine engine, int startC) {
    if (coeffs.size() != 2 || boundaryConditions.argSize() > 1 || !f_n.isFree(nVar)
        || !f_n.isFree(head)) {
      return F.NIL;
    }
    int max = Collections.max(coeffs.keySet());
    int min = Collections.min(coeffs.keySet());
    IExpr c0 = coeffs.get(min);
    IExpr c1 = coeffs.get(max);
    if (max - min != 1 || !c0.isFree(nVar) || !c1.isFree(nVar) || c0.isZero() || c1.isZero()) {
      return F.NIL;
    }
    IExpr c = engine.evaluate(F.Negate(F.Divide(c0, c1)));
    IExpr d = engine.evaluate(F.Divide(f_n, c1));
    if (c.isOne() || c.isZero() || d.isZero()) {
      return F.NIL;
    }
    IExpr cMinus1 = F.Plus(F.CN1, c);
    if (boundaryConditions.argSize() == 0) {
      IExpr particular =
          F.Times(d, F.Power(c, nVar), F.Plus(F.C1, F.Negate(F.Power(c, F.Negate(nVar)))),
              F.Power(cMinus1, F.CN1));
      return absorbArbitraryConstants(engine.evaluate(
          F.Plus(particular, F.Times(F.Power(c, F.Plus(F.CN1, nVar)), F.C(startC)))), nVar,
          engine);
    }
    IExpr bc = boundaryConditions.arg1();
    IExpr n0 = F.NIL;
    IExpr value = F.NIL;
    if (bc.isEqual()) {
      if (bc.first().isAST(head, 2) && bc.second().isFree(head)) {
        n0 = bc.first().first();
        value = bc.second();
      } else if (bc.second().isAST(head, 2) && bc.first().isFree(head)) {
        n0 = bc.second().first();
        value = bc.first();
      }
    }
    if (n0.isNIL() || !n0.isInteger()) {
      return F.NIL;
    }
    // (v + d/(c-1))*c^(n-n0) - d/(c-1), with the coefficient of the power combined first
    IExpr dOver = engine.evaluate(F.Together(F.Divide(d, cMinus1)));
    IExpr coefficient = engine.evaluate(F.Together(F.Plus(value, dOver)));
    IExpr power = F.Power(c, F.Subtract(nVar, n0));
    IExpr solution = engine
        .evaluate(F.Together(F.Plus(F.Times(coefficient, power), F.Negate(dOver))));
    IExpr denominator = engine.evaluate(F.Denominator(solution));
    if (denominator.isOne()) {
      return engine.evaluate(F.Expand(solution));
    }
    if (!denominator.isNumber()) {
      // Together may leave the denominator expanded: -r+r^2 is (-1+r)*r
      solution = engine.evaluate(F.Divide(F.Numerator(solution), F.Factor(denominator)));
    }
    return solution;
  }

  /**
   * The roots of <code>characteristic</code> from its factors, which all have to be linear in
   * <code>x</code>: a factorization keeps the roots of a polynomial with symbolic coefficients
   * rational, where the quadratic formula leaves the square root of a perfect square. The last
   * factor comes first.
   *
   * @return the distinct roots with their multiplicities or <code>null</code> if a factor has a
   *         higher degree or a root is <code>0</code>
   */
  private static Map<IExpr, Integer> linearFactorRoots(IExpr characteristic, ISymbol x,
      EvalEngine engine) {
    IExpr factored = engine.evaluate(F.Factor(characteristic));
    IAST factors = factored.isTimes() ? (IAST) factored : F.Times(factored);
    Map<IExpr, Integer> roots = new LinkedHashMap<>();
    for (int i = factors.argSize(); i >= 1; i--) {
      IExpr factor = factors.get(i);
      int multiplicity = 1;
      if (factor.isPower() && factor.exponent().isInteger()) {
        multiplicity = factor.exponent().toIntDefault();
        factor = factor.base();
      }
      if (factor.isFree(x)) {
        continue;
      }
      if (multiplicity <= 0 || !engine.evaluate(F.Exponent(factor, x)).isOne()) {
        return null;
      }
      IExpr c1 = engine.evaluate(F.Coefficient(factor, x, F.C1));
      IExpr c0 = engine.evaluate(F.Coefficient(factor, x, F.C0));
      if (c0.isZero()) {
        return null;
      }
      IExpr root = engine.evaluate(F.Together(F.Divide(F.Negate(c0), c1)));
      roots.merge(root, multiplicity, Integer::sum);
    }
    return roots;
  }

  /**
   * One quotient with a factored denominator for an expression in powers with symbolic exponents.
   * Every power <code>r^e</code> becomes a symbol for the combination, so <code>r^k</code> and
   * <code>r^n</code> don't merge into <code>r^(k+n)</code>, which hides a common factor.
   *
   * @param backSubstitution the rules from these symbols to the powers are appended
   */
  private static IExpr togetherOverPowers(IExpr expr, IASTAppendable backSubstitution,
      EvalEngine engine) {
    Map<IExpr, IExpr> symbols = new HashMap<>();
    IExpr polynomial = F.subst(expr, x -> {
      if (!x.isPower() || x.exponent().isNumber()) {
        return F.NIL;
      }
      boolean inverse = x.exponent().isTimes() && x.exponent().first().isMinusOne();
      IExpr power = inverse ? F.Power(x.base(), engine.evaluate(F.Negate(x.exponent()))) : x;
      IExpr symbol = symbols.computeIfAbsent(power, p -> F.Dummy("p"));
      return inverse ? F.Power(symbol, F.CN1) : symbol;
    });
    IExpr together = engine.evaluate(F.Together(polynomial));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (!denominator.isNumber()) {
      together = engine.evaluate(F.Divide(F.Numerator(together), F.Factor(denominator)));
    }
    symbols.forEach((power, symbol) -> backSubstitution.append(F.Rule(symbol, power)));
    return together;
  }

  /**
   * Constant coefficients and a constant right-hand side <code>f</code>, with a characteristic
   * polynomial <code>p(x)</code> which splits into linear factors and either has symbolic
   * coefficients or belongs to an inhomogeneous equation. The general solution is the sum of the
   * terms <code>C(j)*n^m*r^n</code> for the roots <code>r</code> and, for a root <code>1</code> of
   * multiplicity <code>m</code>, the particular solution <code>f*n^m/p^(m)(1)</code>. Boundary
   * values are solved with the symbolic roots replaced by symbols, which keeps their powers apart
   * in the common denominator.
   *
   * @return {@link F#NIL} if the recurrence has another form or the conditions can't be met
   */
  private IExpr solveLinearFactors(Map<Integer, IExpr> coeffs, IExpr f_n, IExpr head, IExpr nVar,
      IAST uFunction1Arg, IAST boundaryConditions, EvalEngine engine, int startC) {
    final int minShift = Collections.min(coeffs.keySet());
    final int order = Collections.max(coeffs.keySet()) - minShift;
    if (order < 2 || !f_n.isFree(nVar) || !f_n.isFree(head)) {
      return F.NIL;
    }
    boolean numeric = true;
    for (IExpr c : coeffs.values()) {
      if (!c.isFree(nVar)) {
        return F.NIL;
      }
      numeric &= c.isNumber();
    }
    if (numeric && f_n.isZero()) {
      return F.NIL;
    }
    final ISymbol x = F.Dummy("x");
    IASTAppendable poly = F.PlusAlloc(coeffs.size());
    for (Map.Entry<Integer, IExpr> entry : coeffs.entrySet()) {
      poly.append(F.Times(entry.getValue(), F.Power(x, F.ZZ(entry.getKey() - minShift))));
    }
    IExpr characteristic = engine.evaluate(poly);
    Map<IExpr, Integer> roots =
        linearFactorRoots(engine.evaluate(F.Numerator(F.Together(characteristic))), x, engine);
    final boolean split =
        roots != null && roots.values().stream().mapToInt(Integer::intValue).sum() == order;
    if (!split && (f_n.isZero() || boundaryConditions.argSize() > 0)) {
      return F.NIL;
    }
    IASTAppendable backSubstitution = F.ListAlloc();
    IASTAppendable general = F.PlusAlloc();
    if (split) {
      int cIndex = startC;
      for (Map.Entry<IExpr, Integer> entry : roots.entrySet()) {
        IExpr root = entry.getKey();
        IExpr base = root;
        if (!root.isNumber() && !root.isSymbol()) {
          base = F.Dummy("r");
          backSubstitution.append(F.Rule(base, root));
        }
        for (int m = 0; m < entry.getValue(); m++) {
          general.append(F.Times(F.C(cIndex++), F.Power(nVar, F.ZZ(m)), F.Power(base, nVar)));
        }
      }
    } else {
      IExpr homogeneous = solveConstantCoefficientsGeneric(coeffs, nVar, engine, startC);
      if (homogeneous.isNIL()) {
        return F.NIL;
      }
      general.append(homogeneous);
    }
    if (!f_n.isZero()) {
      // the multiplicity m of the root 1 and p^(m)(1)
      int m = 0;
      IExpr derivative = characteristic;
      IExpr value = engine.evaluate(F.Together(F.subst(derivative, x, F.C1)));
      while (value.isZero() && m < order) {
        m++;
        derivative = engine.evaluate(F.D(derivative, x));
        value = engine.evaluate(F.Together(F.subst(derivative, x, F.C1)));
      }
      if (value.isZero()) {
        return F.NIL;
      }
      general.append(F.Times(f_n, F.Power(value, F.CN1), F.Power(nVar, F.ZZ(m))));
    }
    IExpr solution = engine.evaluate(general);
    if (boundaryConditions.argSize() > 0) {
      solution = applyUnaryBCs(solution, uFunction1Arg, nVar, boundaryConditions, engine);
      if (solution.isNIL()) {
        return F.NIL;
      }
      solution = togetherOverPowers(solution, backSubstitution, engine);
    }
    solution = engine.evaluate(F.subst(F.subst(solution, backSubstitution), backSubstitution));
    return boundaryConditions.argSize() > 0 ? solution
        : absorbArbitraryConstants(solution, nVar, engine);
  }

  /**
   * Order-2 constant-coefficient closed form via the shared generalized Binet formula. Returns the
   * specific solution anchored at {@code y(0)=0, y(1)=1} (no arbitrary constants), or {@link F#NIL}
   * if the recurrence is not a homogeneous order-2 constant-coefficient equation.
   */
  private IExpr solveConstantCoefficientsBinet(Map<Integer, IExpr> coeffs, IExpr nVar,
      EvalEngine engine) {
    if (coeffs.size() != 3) {
      return F.NIL;
    }
    int minShift = Collections.min(coeffs.keySet());
    int maxShift = Collections.max(coeffs.keySet());
    if (maxShift - minShift != 2) {
      return F.NIL;
    }

    // Equation: c0*y(n) + c1*y(n+1) + c2*y(n+2) = 0
    // Normalized: y(n+2) = -c1/c2 * y(n+1) - c0/c2 * y(n)
    IExpr c0 = coeffs.get(minShift);
    IExpr c1 = coeffs.get(minShift + 1);
    IExpr c2 = coeffs.get(maxShift);

    IExpr a = engine.evaluate(F.Negate(F.Divide(c1, c2)));
    // generalizedBinet uses the convention y(n+2) = a*y(n+1) - b*y(n) (delta = a^2 - 4b),
    // so pass b = c0/c2 (not negated) to match the normalized recurrence.
    IExpr b = engine.evaluate(F.Divide(c0, c2));

    // Use the shared Binet formula. Bypass the canonical Fibonacci/ChebyshevU identities here
    // (useCanonicalForms=false) so the explicit Binet form is produced; RSolve canonicalizes
    // special sequences (Fibonacci/LucasL) in a later applyFibonacciLucas pass.
    return AlgebraUtil.generalizedBinet(a, b, nVar, engine, false);
  }

  /** The order from which on the characteristic polynomial may have no roots in radicals. */
  private static final int ROOT_OBJECT_DEGREE = 5;

  /** The time limit for the constants of a solution with {@link S#Root} objects. */
  private static final long ROOT_CONDITIONS_MILLIS = 5000;

  /**
   * A homogeneous recurrence of an order of at least five with rational coefficients. The general
   * solution is the sum of the terms <code>C(j)*n^m*r^n</code>, where the roots <code>r</code> of an
   * irreducible factor without roots in radicals are {@link S#Root} objects. With the values
   * <code>a(k), ..., a(k+order-1)</code> the solution is the sum of <code>c(r)*r^n</code>: the
   * polynomial <code>c</code> comes from the partial fractions of the generating function, so there
   * is no system of linear equations with the roots as coefficients.
   *
   * @return {@link F#NIL} if the recurrence has another form or its characteristic polynomial has
   *         only roots which the general method handles as well
   */
  private @AllowNIL IExpr solveHighOrder(Map<Integer, IExpr> coeffs, IExpr nVar,
      IAST uFunction1Arg, IAST boundaryConditions, EvalEngine engine, int startC) {
    final int minShift = Collections.min(coeffs.keySet());
    final int order = Collections.max(coeffs.keySet()) - minShift;
    if (order < ROOT_OBJECT_DEGREE || !coeffs.values().stream().allMatch(IExpr::isRational)
        || coeffs.get(minShift).isZero()) {
      return F.NIL;
    }
    final ISymbol x = F.Dummy("x");
    final IASTAppendable sum = F.PlusAlloc(coeffs.size());
    coeffs.forEach((shift, c) -> sum.append(F.Times(c, F.Power(x, F.ZZ(shift - minShift)))));
    final IExpr characteristic = engine.evaluate(sum);
    final IExpr factorList = engine.evaluate(F.FactorList(characteristic));
    if (!factorList.isListOfLists()) {
      return F.NIL;
    }
    final IAST factors = ((IAST) factorList).select(factor -> !factor.first().isFree(x));
    final IExpr[] values = boundaryConditions.isEmpty() ? null
        : consecutiveValues(boundaryConditions, uFunction1Arg.head(), order);
    final boolean isSquareFree = factors.forAll(factor -> factor.second().isOne());
    final boolean isInitialValueProblem = values != null && isSquareFree;
    if (!factors.exists(factor -> isInitialValueProblem ? degree(factor.first(), x, engine) > 2
        : hasRootObjects(factor.first(), x, engine))) {
      return F.NIL;
    }

    final IASTAppendable solution = F.PlusAlloc(order);
    int cIndex = startC;
    for (IExpr entry : factors) {
      engine.checkTimeLimit();
      final IExpr factor = entry.first();
      final IAST roots = factorRoots(factor, x, engine);
      if (roots.argSize() != degree(factor, x, engine)) {
        return F.NIL;
      }
      final IExpr coefficient = isInitialValueProblem
          ? partialFractionCoefficient(characteristic, factor, values, order, x, engine)
          : F.NIL;
      if (isInitialValueProblem && coefficient.isNIL()) {
        return F.NIL;
      }
      final int multiplicity = entry.second().toIntDefault();
      for (IExpr root : roots) {
        if (isInitialValueProblem) {
          solution.append(F.Times(F.subst(coefficient, x, root), F.Power(root, nVar)));
          continue;
        }
        for (int m = 0; m < multiplicity; m++) {
          solution.append(F.Times(F.C(cIndex++), F.Power(nVar, F.ZZ(m)), F.Power(root, nVar)));
        }
      }
    }
    if (boundaryConditions.isEmpty() || isInitialValueProblem) {
      return engine.evaluate(solution);
    }
    return TimeLimits.callOrNil(engine, () -> applyUnaryBCs(engine.evaluate(solution),
        uFunction1Arg, nVar, boundaryConditions, engine), ROOT_CONDITIONS_MILLIS);
  }

  private static int degree(IExpr polynomial, IExpr x, EvalEngine engine) {
    return engine.evaluate(F.Exponent(polynomial, x)).toIntDefault();
  }

  /**
   * Whether the roots of the irreducible <code>factor</code> are written as {@link S#Root} objects:
   * it is neither a binomial nor cyclotomic, and its degree is at least five.
   */
  private static boolean hasRootObjects(IExpr factor, ISymbol x, EvalEngine engine) {
    return degree(factor, x, engine) >= ROOT_OBJECT_DEGREE && factor.argSize() > 2
        && QuarticSolver.cyclotomicRoots(factor, x).isNIL();
  }

  /** The roots of an irreducible polynomial with rational coefficients. */
  private static IAST factorRoots(IExpr factor, ISymbol x, EvalEngine engine) {
    if (hasRootObjects(factor, x, engine)) {
      return RootsFunctions.realRootObjects(factor, x, degree(factor, x, engine));
    }
    final IAST roots = QuarticSolver.cyclotomicRoots(factor, x);
    if (roots.isPresent()) {
      return roots;
    }
    final IExpr rules = engine.evaluate(F.SolveDistinct(F.Equal(factor, F.C0), F.List(x)));
    return rules.isListOfLists() ? F.mapList((IAST) rules, rule -> rule.first().second())
        : F.CEmptyList;
  }

  /**
   * The values <code>v(0), ..., v(order-1)</code> of the conditions
   * <code>a(k)==v(0), ..., a(k+order-1)==v(order-1)</code> followed by the integer <code>k</code>.
   *
   * @return <code>null</code> if the conditions are other ones
   */
  private static IExpr[] consecutiveValues(IAST conditions, IExpr head, int order) {
    if (conditions.argSize() != order) {
      return null;
    }
    final TreeMap<Integer, IExpr> values = new TreeMap<>();
    for (IExpr condition : conditions) {
      if (!condition.isAST(S.Equal, 3)) {
        return null;
      }
      final boolean left = condition.first().isAST(head, 2);
      final IExpr a = left ? condition.first() : condition.second();
      final IExpr value = left ? condition.second() : condition.first();
      final int index = a.isAST(head, 2) ? a.first().toIntDefault() : Config.INVALID_INT;
      if (F.isNotPresent(index) || !value.isFree(head, true)
          || !value.isFree(IExpr::isInexactNumber, true) || values.put(index, value) != null) {
        return null;
      }
    }
    if (values.lastKey() - values.firstKey() != order - 1) {
      return null;
    }
    final IExpr[] result = new IExpr[order + 1];
    values.values().toArray(result);
    result[order] = F.ZZ(values.firstKey());
    return result;
  }

  /**
   * The polynomial <code>c</code> for which the roots <code>r</code> of <code>factor</code> give the
   * terms <code>c(r)*r^n</code> of the solution. For the first value at <code>0</code> it is
   * <code>q/p'</code> modulo the factor, where <code>p</code> is the characteristic polynomial and
   * <code>q</code> the polynomial part of <code>p(x)*(v(0)/x+v(1)/x^2+...)</code>.
   *
   * @param values see {@link #consecutiveValues(IAST, IExpr, int)}
   */
  private static @AllowNIL IExpr partialFractionCoefficient(IExpr characteristic, IExpr factor,
      IExpr[] values, int order, ISymbol x, EvalEngine engine) {
    final IASTAppendable q = F.PlusAlloc(order * order);
    for (int i = 1; i <= order; i++) {
      final IExpr c = engine.evaluate(F.Coefficient(characteristic, x, F.ZZ(i)));
      if (!c.isZero()) {
        for (int j = 0; j < i; j++) {
          q.append(F.Times(c, values[j], F.Power(x, F.ZZ(i - 1 - j))));
        }
      }
    }
    final int first = values[order].toIntDefault();
    final IExpr power = F.PolynomialMod(F.Power(x, F.ZZ(Math.abs(first))), factor);
    final IExpr derivative = F.D(characteristic, x);
    final IExpr denominator = first > 0 ? F.Times(power, derivative) : derivative;
    final IExpr gcd = engine.evaluate(F.ternaryAST3(S.PolynomialExtendedGCD,
        F.PolynomialRemainder(F.Expand(denominator), factor, x), factor, x));
    if (!gcd.isList2() || !gcd.first().isOne() || !gcd.second().isList2()) {
      return F.NIL;
    }
    final IExpr inverse = gcd.second().first();
    final IExpr numerator = first < 0 ? F.Times(q, power) : q;
    return engine.evaluate(F.Collect(F.PolynomialRemainder(
        F.Expand(F.Times(F.PolynomialRemainder(F.Expand(numerator), factor, x), inverse)), factor,
        x), x));
  }

  /**
   * General solution of a homogeneous linear constant-coefficient recurrence via the characteristic
   * polynomial roots. Returns a combination of {@code C(startC + i) * n^m * root^n} terms carrying
   * arbitrary constants.
   */
  private IExpr solveConstantCoefficientsGeneric(Map<Integer, IExpr> coeffs, IExpr nVar,
      EvalEngine engine, int startC) {
    int minShift = Collections.min(coeffs.keySet());

    // Generic Solver Path ---
    IExpr xDummy = F.Dummy("x");
    IASTAppendable poly = F.PlusAlloc(coeffs.size());

    for (Map.Entry<Integer, IExpr> entry : coeffs.entrySet()) {
      int p = entry.getKey() - minShift;
      IExpr term = p == 0 ? entry.getValue() : F.Times(entry.getValue(), F.Power(xDummy, F.ZZ(p)));
      poly.append(term);
    }

    IExpr rootsList = engine.evaluate(F.SolveDistinct(F.Equal(poly, F.C0), F.List(xDummy)));
    if (!rootsList.isList()) {
      return F.NIL;
    }

    IAST roots = (IAST) rootsList;
    // Solve reports every root once, so counting how often one appears records a repeated root as
    // a simple one and loses the solutions n^m*root^n which belong to it: the general solution of
    // y(n+2) - 2*y(n+1) + y(n) == 0 came back as C(1) instead of C(1) + n*C(2). The multiplicities
    // are recovered by dividing the characteristic polynomial through instead. A LinkedHashMap
    // keeps the order of the terms reproducible.
    Map<IExpr, Integer> rootMults = new LinkedHashMap<>();
    List<IExpr> distinct = new ArrayList<>();
    for (int i = 1; i <= roots.argSize(); i++) {
      IExpr sol = roots.get(i);
      if (sol.isList() && ((IAST) sol).argSize() > 0) {
        IExpr rule = ((IAST) sol).arg1();
        if (rule.isRule() && !distinct.contains(rule.second())) {
          distinct.add(rule.second());
        }
      }
    }
    int order = Collections.max(coeffs.keySet()) - minShift;
    IExpr characteristic = engine.evaluate(poly);
    IExpr remaining = characteristic;
    int total = 0;
    for (IExpr root : distinct) {
      int multiplicity = 0;
      IExpr divisor = engine.evaluate(F.Subtract(xDummy, root));
      while (total < order) {
        IExpr rest = engine.evaluate(F.PolynomialRemainder(remaining, divisor, xDummy));
        if (!DSolveEngine.isVanishing(rest, engine)) {
          break;
        }
        remaining = engine.evaluate(F.PolynomialQuotient(remaining, divisor, xDummy));
        multiplicity++;
        total++;
      }
      rootMults.put(root, multiplicity);
    }
    if (total != order) {
      // The division did not account for the whole polynomial, so fall back to one solution per
      // root, which is what this did before.
      rootMults.clear();
      for (IExpr root : distinct) {
        rootMults.put(root, 1);
      }
    }

    IASTAppendable result = F.PlusAlloc();
    int cIndex = startC;
    for (Map.Entry<IExpr, Integer> entry : rootMults.entrySet()) {
      IExpr root = entry.getKey();
      int mult = entry.getValue();
      for (int m = 0; m < mult; m++) {
        IExpr constTerm = F.C(cIndex++);
        IExpr nPower = m == 0 ? F.C1 : F.Power(nVar, F.ZZ(m));
        IExpr rPower = engine.evaluate(F.Power(root, nVar));
        result.append(F.Times(constTerm, nPower, rPower));
      }
    }

    return engine.evaluate(result);
  }

  private IExpr solveReductionOfOrderDiscrete(Map<Integer, IExpr> coeffs, IExpr f_n, IExpr nVar,
      EvalEngine engine, int startC) {
    int max = Collections.max(coeffs.keySet());
    int min = Collections.min(coeffs.keySet());
    if (max - min != 2 || coeffs.size() != 3) {
      return F.NIL;
    }

    IExpr c2 = coeffs.get(max);
    IExpr c1 = coeffs.get(min + 1);
    IExpr c0 = coeffs.get(min);

    IExpr shiftExpr = engine.evaluate(F.Subtract(F.Plus(nVar, F.C2), F.ZZ(max)));
    IExpr P = engine.evaluate(F.subst(c2, nVar, shiftExpr));
    IExpr Q = engine.evaluate(F.subst(c1, nVar, shiftExpr));
    IExpr R = engine.evaluate(F.subst(c0, nVar, shiftExpr));
    IExpr fn_sh = engine.evaluate(F.subst(f_n, nVar, shiftExpr));

    IExpr y1 = F.NIL;

    if (engine.evaluate(F.PossibleZeroQ(F.Plus(P, Q, R))).isTrue()) {
      y1 = F.C1;
    } else if (engine.evaluate(F.PossibleZeroQ(F.Plus(P, F.Negate(Q), R))).isTrue()) {
      y1 = engine.evaluate(F.Power(F.CN1, nVar));
    } else if (engine.evaluate(F.PossibleZeroQ(
        F.Plus(F.Times(P, F.Plus(nVar, F.C2)), F.Times(Q, F.Plus(nVar, F.C1)), F.Times(R, nVar))))
        .isTrue()) {
      y1 = nVar;
    } else if (engine
        .evaluate(F.PossibleZeroQ(F.Plus(F.Times(P, F.Plus(nVar, F.C2), F.Plus(nVar, F.C1)),
            F.Times(Q, F.Plus(nVar, F.C1)), R)))
        .isTrue()) {
      y1 = engine.evaluate(F.Factorial(nVar));
    } else {
      IExpr cDummy = F.Dummy("c");
      IExpr charEq = F.Plus(F.Times(P, F.Sqr(cDummy)), F.Times(Q, cDummy), R);
      IExpr cSols = engine.evaluate(F.SolveDistinct(F.Equal(charEq, F.C0), F.List(cDummy)));
      if (cSols.isList() && ((IAST) cSols).argSize() > 0) {
        IAST firstSol = (IAST) ((IAST) cSols).arg1();
        if (firstSol.argSize() > 0 && firstSol.arg1().isRule()) {
          IExpr cVal = firstSol.arg1().second();
          if (cVal.isFree(nVar)) {
            y1 = engine.evaluate(F.Power(cVal, nVar));
          }
        }
      }
    }

    if (!y1.isPresent()) {
      return F.NIL;
    }

    IExpr y1_np1 = engine.evaluate(F.subst(y1, nVar, F.Plus(nVar, F.C1)));
    IExpr y1_np2 = engine.evaluate(F.subst(y1, nVar, F.Plus(nVar, F.C2)));

    IExpr A_v = F.Times(P, y1_np2);
    IExpr B_v = F.Plus(A_v, F.Times(Q, y1_np1));

    IExpr ratio = engine.evaluate(F.Simplify(F.Divide(F.Negate(B_v), A_v)));

    IExpr K = F.Dummy("$K");
    IExpr ratio_K = engine.evaluate(F.subst(ratio, nVar, K));

    IExpr v_n;
    IExpr sum_v;

    // --- ExpIntegralE Identity Fast-Path ---
    // Mathematically resolves the alternating factorial sum: Sum((-1)^(j-1) * Gamma(j))
    if (engine.evaluate(F.PossibleZeroQ(F.Plus(ratio, nVar))).isTrue()) {
      v_n = engine.evaluate(F.Times(F.Power(F.CN1, F.Subtract(nVar, F.C1)), F.Gamma(nVar)));

      IExpr term1 = F.Times(S.E, F.ExpIntegralE(F.C1, F.C1));
      IExpr term2 = F.Times(F.Power(F.CN1, nVar), S.E, F.ExpIntegralE(nVar, F.C1), F.Gamma(nVar));
      sum_v = engine.evaluate(F.Plus(term1, term2));
    } else {
      v_n = engine.evaluate(F.Product(ratio_K, F.List(K, F.C1, F.Subtract(nVar, F.C1))));

      IExpr j = F.Dummy("$j");
      IExpr v_j = engine.evaluate(F.subst(v_n, nVar, j));
      sum_v = engine.evaluate(F.Sum(v_j, F.List(j, F.C1, F.Subtract(nVar, F.C1))));
    }

    IExpr y2 = engine.evaluate(F.Times(y1, sum_v));

    IExpr C1 = F.C(startC);
    IExpr C2 = F.C(startC + 1);

    IExpr a_h = engine.evaluate(F.Plus(F.Times(C1, y1), F.Times(C2, y2)));

    if (fn_sh.isZero()) {
      IExpr a_h_clean = absorbIntegrationConstants(a_h, C1, engine);
      a_h_clean = absorbIntegrationConstants(a_h_clean, C2, engine);
      return engine.evaluate(F.ExpandAll(a_h_clean));
    } else {
      IExpr y2_np1 = engine.evaluate(F.subst(y2, nVar, F.Plus(nVar, F.C1)));
      IExpr y2_np2 = engine.evaluate(F.subst(y2, nVar, F.Plus(nVar, F.C2)));

      IExpr W =
          engine.evaluate(F.Simplify(F.Subtract(F.Times(y1_np1, y2_np2), F.Times(y2_np1, y1_np2))));
      IExpr F_n = engine.evaluate(F.Divide(fn_sh, P));

      IExpr cas_K = engine.evaluate(F.subst(W, nVar, K));
      IExpr F_K = engine.evaluate(F.subst(F_n, nVar, K));
      IExpr y1_Kp1 = engine.evaluate(F.subst(y1_np1, nVar, K));
      IExpr y2_Kp1 = engine.evaluate(F.subst(y2_np1, nVar, K));

      IExpr term1 = engine.evaluate(F.Simplify(F.Divide(F.Times(F.CN1, y2_Kp1, F_K), cas_K)));
      IExpr term2 = engine.evaluate(F.Simplify(F.Divide(F.Times(y1_Kp1, F_K), cas_K)));

      IExpr sum1 = engine.evaluate(F.Sum(term1, F.List(K, F.C0, F.Subtract(nVar, F.C1))));
      IExpr sum2 = engine.evaluate(F.Sum(term2, F.List(K, F.C0, F.Subtract(nVar, F.C1))));

      IExpr a_p = engine.evaluate(F.Plus(F.Times(y1, sum1), F.Times(y2, sum2)));

      IExpr a_h_clean = absorbIntegrationConstants(a_h, C1, engine);
      a_h_clean = absorbIntegrationConstants(a_h_clean, C2, engine);

      return engine.evaluate(F.ExpandAll(F.Plus(a_h_clean, a_p)));
    }
  }

  private IExpr solveSystem(IAST eqns, IAST funcs, IExpr nVar, EvalEngine engine) {
    IASTAppendable listOfEquations = F.ListAlloc();
    IASTAppendable boundaryConditions = F.ListAlloc();
    for (int i = 1; i <= eqns.argSize(); i++) {
      IExpr eq = eqns.get(i);
      IExpr nEq = eq.isEqual() ? eq : F.Equal(eq, F.C0);
      if (nEq.isFree(nVar)) {
        boundaryConditions.append(nEq);
      } else {
        listOfEquations.append(nEq);
      }
    }

    IAST functionHeads = funcs.map(x -> x.isAST1() ? x.head() : x);
    IExpr zDummy = F.Dummy("zSys");
    IASTAppendable zEqns = F.ListAlloc(listOfEquations.argSize());
    for (int i = 1; i <= listOfEquations.argSize(); i++) {
      IExpr eq = forwardShifts(listOfEquations.get(i), functionHeads, nVar, engine);
      IExpr zLhs = engine.evaluate(F.ZTransform(eq.first(), nVar, zDummy));
      IExpr zRhs = engine.evaluate(F.ZTransform(eq.second(), nVar, zDummy));
      zEqns.append(F.Equal(zLhs, zRhs));
    }

    IExpr evalZEqns = zEqns;
    if (boundaryConditions.argSize() > 0) {
      evalZEqns = engine.evaluate(F.subst(evalZEqns, boundaryRules(boundaryConditions)));
    }

    IASTAppendable dummyVars = F.ListAlloc(funcs.argSize());
    IASTAppendable subRules = F.ListAlloc(funcs.argSize());
    for (int i = 1; i <= funcs.argSize(); i++) {
      IExpr target = funcs.get(i);
      IExpr uFunc = target.isAST1() ? target : F.unaryAST1(target, nVar);

      IExpr gDummy = F.Dummy("gSys" + i);
      dummyVars.append(gDummy);

      IExpr zTransFunc = engine.evaluate(F.ZTransform(uFunc, nVar, zDummy));
      subRules.append(F.Rule(zTransFunc, gDummy));
    }

    IExpr algebraicSystem = engine.evaluate(F.subst(evalZEqns, subRules));
    // the Z transform makes an algebraic system of a system with constant coefficients only: a
    // coefficient n*y(n) leaves a derivative of the transform
    if (!algebraicSystem.isFree(
        x -> x.isAST(S.ZTransform) || x.isAST(S.D) || x.isDerivative() != null, true)) {
      return F.NIL;
    }
    IExpr gSols = engine.evaluate(F.SolveDistinct(algebraicSystem, dummyVars));

    if (gSols.isList() && ((IAST) gSols).argSize() > 0) {
      IAST firstSol = (IAST) ((IAST) gSols).arg1();
      IASTAppendable resultSystem = F.ListAlloc(funcs.argSize());
      IExpr[] cleanInverses = new IExpr[funcs.argSize()];

      for (int i = 1; i <= funcs.argSize(); i++) {
        IExpr gDummy = dummyVars.get(i);
        IExpr solvedValue = F.NIL;

        for (int j = 1; j <= firstSol.argSize(); j++) {
          IExpr rule = firstSol.get(j);
          if (rule.isRule() && rule.first().equals(gDummy)) {
            solvedValue = rule.second();
            break;
          }
        }

        if (solvedValue.isPresent()) {
          IExpr inverseZ = engine.evaluate(F.InverseZTransform(solvedValue, zDummy, nVar));
          IExpr cleanInverse = inverseZ.isAST(S.InverseZTransform) ? inverseZ
              : engine.evaluate(F.Simplify(inverseZ));

          if (!cleanInverse.isFree(S.ZTransform) || !cleanInverse.isFree(S.InverseZTransform)) {
            return F.NIL;
          }

          for (int h = 1; h <= funcs.argSize(); h++) {
            IExpr tFunc = funcs.get(h).isAST1() ? funcs.get(h) : F.unaryAST1(funcs.get(h), nVar);
            if (!cleanInverse.isFree(tFunc)) {
              return F.NIL;
            }
          }
          cleanInverses[i - 1] = cleanInverse;
        } else {
          return F.NIL;
        }
      }

      IASTAppendable initVals = F.ListAlloc();
      for (int i = 1; i <= funcs.argSize(); i++) {
        for (int h = 1; h <= funcs.argSize(); h++) {
          IExpr tFunc = funcs.get(h).isAST1() ? funcs.get(h) : F.unaryAST1(funcs.get(h), nVar);
          extractInitialValues(cleanInverses[i - 1], tFunc.head(), initVals);
        }
      }

      IASTAppendable rules = F.ListAlloc(initVals.argSize());
      int cIndex = engine.incConstantCounter();
      for (int i = 1; i <= initVals.argSize(); i++) {
        rules.append(F.Rule(initVals.get(i), F.C(cIndex++)));
      }

      for (int i = 1; i <= funcs.argSize(); i++) {
        IExpr cleanInverse = cleanInverses[i - 1];
        if (rules.argSize() > 0) {
          cleanInverse = engine.evaluate(F.subst(cleanInverse, rules));
        }

        cleanInverse = applyFibonacciLucas(cleanInverse, nVar, engine);

        if (rules.argSize() > 0) {
          cleanInverse = engine.evaluate(F.ExpandAll(cleanInverse));
          IExpr cPattern = F.C(F.$b());
          cleanInverse = engine.evaluate(F.Collect(cleanInverse, cPattern));
        }

        IExpr originalTarget = funcs.get(i);
        if (originalTarget.isSymbol()) {
          resultSystem.append(F.Rule(originalTarget, F.Function(F.List(nVar), cleanInverse)));
        } else {
          resultSystem.append(F.Rule(originalTarget, cleanInverse));
        }
      }
      return F.List(resultSystem);
    }
    return F.NIL;
  }
}
