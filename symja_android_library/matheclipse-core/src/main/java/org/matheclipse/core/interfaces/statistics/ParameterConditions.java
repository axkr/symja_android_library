package org.matheclipse.core.interfaces.statistics;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The conditions on the parameters of the distributions which don't state their own, see
 * {@link IDistribution#parameterAssumptions(IAST)}.
 */
public final class ParameterConditions {

  private ParameterConditions() {}

  /**
   * The conditions which make the parameters of <code>dist</code> valid.
   *
   * @return {@link F#NIL} if none are known for the distribution or its number of parameters
   */
  public static @AllowNIL IExpr of(IAST dist) {
    final int n = dist.argSize();
    switch (dist.headID()) {
      case ID.BetaDistribution:
      case ID.WeibullDistribution:
        if (n == 3 && dist.isAST(S.WeibullDistribution)) {
          return F.And(positive(dist.arg1()), positive(dist.arg2()), real(dist.arg3()));
        }
        return n == 2 ? allPositive(dist) : F.NIL;
      case ID.ChiSquareDistribution:
        return n == 1 ? positive(dist.arg1()) : F.NIL;
      case ID.FrechetDistribution:
        return n == 2 ? allPositive(dist) : F.NIL;
      case ID.CauchyDistribution:
      case ID.GumbelDistribution:
      case ID.LandauDistribution:
      case ID.LogNormalDistribution:
        return n == 2 ? F.And(real(dist.arg1()), positive(dist.arg2())) : F.NIL;
      case ID.VonMisesDistribution:
        return n == 2 ? F.And(real(dist.arg1()), nonNegative(dist.arg2())) : F.NIL;
      case ID.ErlangDistribution:
        return n == 2
            ? F.And(integer(dist.arg1()), positive(dist.arg1()), positive(dist.arg2()))
            : F.NIL;
      case ID.InverseGammaDistribution:
      case ID.GammaDistribution:
      case ID.ParetoDistribution:
        return shapesAndLocation(dist);
      case ID.InverseGaussianDistribution:
        return n == 3 ? F.And(positive(dist.arg1()), positive(dist.arg2()), real(dist.arg3()))
            : F.NIL;
      case ID.GompertzMakehamDistribution:
        if (n == 4) {
          return F.And(positive(dist.arg1()), positive(dist.arg2()), nonNegative(dist.arg3()),
              nonNegative(dist.arg4()));
        }
        return n == 2 ? allPositive(dist) : F.NIL;
      case ID.NoncentralBetaDistribution:
        return n == 3 ? allPositive(dist) : F.NIL;
      case ID.BeckmannDistribution:
        return n == 4 ? F.And(real(dist.arg1()), real(dist.arg2()), positive(dist.arg3()),
            positive(dist.arg4())) : F.NIL;
      case ID.BinormalDistribution:
        return binormal(dist);
      case ID.DiscreteUniformDistribution:
        return n == 1 ? intervals(dist.arg1(), true) : F.NIL;
      case ID.UniformDistribution:
        return n == 1 ? intervals(dist.arg1(), false) : F.NIL;
      case ID.HypergeometricDistribution:
        return n == 3 ? hypergeometric(dist.arg1(), dist.arg2(), dist.arg3()) : F.NIL;
      case ID.MultivariateHypergeometricDistribution:
        return n == 2 && dist.arg2().isList() ? multivariateHypergeometric(dist) : F.NIL;
      case ID.MultivariatePoissonDistribution:
        return n == 2 && dist.arg2().isList()
            ? F.And(positive(dist.arg1()), allPositive((IAST) dist.arg2()))
            : F.NIL;
      case ID.MultinormalDistribution:
        if (n == 2 && dist.arg1().isList() && dist.arg1().argSize() > 0) {
          return F.And(elements((IAST) dist.arg1(), S.Reals), positiveDefinite(dist.arg2()));
        }
        return n == 1 || n == 2 ? positiveDefinite(dist.last()) : F.NIL;
      case ID.MultivariateTDistribution:
        return n == 2 || n == 3 ? F.And(positiveDefinite(dist.get(n - 1)), positive(dist.last()))
            : F.NIL;
      default:
        return F.NIL;
    }
  }

  private static IExpr positive(IExpr x) {
    return F.Greater(x, F.C0);
  }

  private static IExpr nonNegative(IExpr x) {
    return F.GreaterEqual(x, F.C0);
  }

  private static IExpr real(IExpr x) {
    return F.Element(x, S.Reals);
  }

  private static IExpr integer(IExpr x) {
    return F.Element(x, S.Integers);
  }

  /** All elements of <code>list</code> belong to <code>domain</code>. */
  private static IExpr elements(IAST list, IExpr domain) {
    return F.Element(list.argSize() == 1 ? list.arg1() : list.apply(S.Alternatives), domain);
  }

  private static IExpr allPositive(IAST list) {
    final IASTAppendable and = F.ast(S.And, list.argSize());
    for (int i = 1; i < list.size(); i++) {
      and.append(positive(list.get(i)));
    }
    return and;
  }

  /** Two positive parameters, and for three or four parameters a real location at the end. */
  private static @AllowNIL IExpr shapesAndLocation(IAST dist) {
    if (dist.argSize() == 2) {
      return allPositive(dist);
    }
    if (dist.argSize() == 4 || (dist.argSize() == 3 && dist.isAST(S.ParetoDistribution))) {
      return F.And(allPositive(dist.removeFromEnd(dist.argSize())), real(dist.last()));
    }
    return F.NIL;
  }

  private static @AllowNIL IExpr binormal(IAST dist) {
    final IExpr correlation = F.Less(F.CN1, dist.last(), F.C1);
    switch (dist.argSize()) {
      case 1:
        return correlation;
      case 2:
        return dist.arg1().isList2() ? F.And(allPositive((IAST) dist.arg1()), correlation) : F.NIL;
      case 3:
        return dist.arg1().isList2() && dist.arg2().isList2()
            ? F.And(elements((IAST) dist.arg1(), S.Reals), allPositive((IAST) dist.arg2()),
                correlation)
            : F.NIL;
      default:
        return F.NIL;
    }
  }

  /** <code>{a,b}</code> or a list of such pairs, with <code>a&lt;b</code> in each of them. */
  private static @AllowNIL IExpr intervals(IExpr bounds, boolean integers) {
    if (bounds.isListOfLists()) {
      final IASTAppendable ends = F.ListAlloc(2 * bounds.argSize());
      final IASTAppendable and = F.ast(S.And, bounds.argSize() + 1);
      and.append(S.True);
      for (IExpr pair : (IAST) bounds) {
        if (!pair.isList2() || pair.first().isList()) {
          return F.NIL;
        }
        ends.appendArgs((IAST) pair);
        and.append(increasing(pair, integers));
      }
      and.set(1, elements(ends, integers ? S.Integers : S.Reals));
      return and;
    }
    if (!bounds.isList2()) {
      return F.NIL;
    }
    final IExpr a = bounds.first();
    final IExpr b = bounds.second();
    return integers ? F.And(integer(a), integer(b), increasing(bounds, true))
        : F.And(real(a), real(b), increasing(bounds, false));
  }

  private static IExpr increasing(IExpr pair, boolean orEqual) {
    return orEqual ? F.GreaterEqual(pair.second(), pair.first())
        : F.Greater(pair.second(), pair.first());
  }

  /** <code>n</code> draws from <code>total</code> elements with <code>k</code> successes. */
  private static IExpr hypergeometric(IExpr n, IExpr k, IExpr total) {
    return F.And(F.And(integer(n), nonNegative(n)), F.And(integer(k), nonNegative(k)),
        F.And(integer(total), positive(total)), F.GreaterEqual(total, n),
        F.GreaterEqual(total, k));
  }

  private static IExpr multivariateHypergeometric(IAST dist) {
    final IExpr n = dist.arg1();
    final IAST counts = (IAST) dist.arg2();
    if (counts.isEmpty()) {
      return S.False;
    }
    final IASTAppendable and = F.ast(S.And, counts.argSize() + 4);
    and.append(integer(n));
    and.append(positive(n));
    and.append(elements(counts, S.Integers));
    counts.forEach(k -> and.append(nonNegative(k)));
    and.append(F.GreaterEqual(counts.apply(S.Plus), n));
    return and;
  }

  /**
   * The covariance matrix has to be a matrix: a symbol is none. More than two symbolic rows are
   * assumed to be valid.
   */
  private static IExpr positiveDefinite(IExpr matrix) {
    if (matrix.isMatrix() == null) {
      return S.False;
    }
    final int[] dimension = matrix.isMatrix();
    final IExpr list = matrix.normal(false);
    if (dimension[0] == 2 && dimension[1] == 2 && list.isList2()
        && (!((IAST) list).forAll(row -> ((IAST) row).forAll(x -> x.isNumericFunction(true)))
            || ((IAST) list).forAll(row -> ((IAST) row).forAll(IExpr::isReal)))) {
      final IExpr p = list.first().first();
      final IExpr q = list.first().second();
      final IExpr r = list.second().second();
      return F.And(F.SymmetricMatrixQ(matrix), positive(p), positive(r), real(q),
          positive(F.Subtract(F.Times(p, r), F.Sqr(q))));
    }
    return F.Or(F.Not(F.binaryAST2(S.MatrixQ, matrix, S.NumericQ)),
        F.And(F.SymmetricMatrixQ(matrix), F.unaryAST1(S.PositiveDefiniteMatrixQ, matrix)));
  }
}
