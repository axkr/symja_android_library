package org.matheclipse.core.eval;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The built-in functions whose algorithms call other built-in functions on expressions of their
 * own. The options <code>SetOptions</code> gave to a function are meant for the calls of the user:
 * after <code>SetOptions(Factor, Modulus-&gt;3)</code> a <code>Factor</code> inside of
 * <code>Solve</code> still factors over the integers.
 *
 * <p>
 * Functions which evaluate expressions or functions given by the user, like <code>Table</code>,
 * <code>Map</code>, <code>Select</code> or <code>FindRoot</code>, are no such functions.
 *
 * @see EvalEngine#getBuiltinOptions(ISymbol)
 */
final class LibraryFunctions {

  private static final Set<ISymbol> FUNCTIONS =
      Collections.newSetFromMap(new IdentityHashMap<ISymbol, Boolean>());

  static {
    Collections.addAll(FUNCTIONS, S.Solve, S.SolveValues, S.NSolve, S.Reduce, S.Resolve,
        S.FindInstance, S.Roots, S.NRoots, S.Eliminate, S.Minimize, S.Maximize, S.MinValue,
        S.MaxValue, S.ArgMin, S.ArgMax, S.Integrate, S.D, S.Dt, S.DSolve, S.DSolveValue, S.RSolve, S.RSolveValue, S.Limit, S.Series, S.SeriesCoefficient, S.Residue,
        S.Simplify, S.FullSimplify, S.Refine, S.FunctionExpand, S.Together, S.Apart, S.Cancel,
        S.Factor, S.FactorList, S.FactorSquareFree, S.FactorSquareFreeList, S.FactorTerms,
        S.PolynomialGCD, S.PolynomialLCM, S.PolynomialQuotient, S.PolynomialRemainder,
        S.PolynomialReduce, S.GroebnerBasis, S.Resultant, S.Discriminant, S.RootReduce,
        S.ToRadicals, S.MinimalPolynomial, S.LaplaceTransform, S.InverseLaplaceTransform,
        S.FourierTransform, S.InverseFourierTransform, S.ZTransform, S.InverseZTransform,
        S.MellinTransform, S.Det, S.Inverse, S.LinearSolve, S.NullSpace, S.RowReduce, S.MatrixRank,
        S.Eigenvalues, S.Eigenvectors, S.Eigensystem, S.JordanDecomposition, S.MatrixExp,
        S.MatrixLog, S.MatrixPower, S.MatrixFunction, S.CharacteristicPolynomial, S.TrigExpand,
        S.TrigReduce, S.TrigFactor, S.TrigToExp, S.ExpToTrig, S.PowerExpand, S.ComplexExpand,
        S.Mean, S.Variance, S.Expectation, S.Probability, S.CDF, S.PDF);
  }

  private LibraryFunctions() {}

  /** Whether the evaluation of <code>ast</code> runs an algorithm on expressions of its own. */
  static boolean isLibraryCall(ISymbol symbol, IAST ast) {
    if (FUNCTIONS.contains(symbol)) {
      return true;
    }
    // the terms of a finite sum are expressions of the user
    return (symbol == S.Sum || symbol == S.Product)
        && !ast.isFree(x -> x == S.Infinity || x.isDirectedInfinity(), false);
  }
}
