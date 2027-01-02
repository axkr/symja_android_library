package org.matheclipse.core.reflection.system;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntPredicate;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ReduceVariableIntervalSet;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ArgumentTypeStopException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.InverseFunctionExpander;
import org.matheclipse.core.eval.util.TrigEqualFamilies;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.Symbol;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.PolynomialHomogenization;
import org.hipparchus.util.ArithmeticUtils;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.polynomials.PolynomialsUtils;
import org.matheclipse.core.reduce.AnalyticZeros;
import org.matheclipse.core.reduce.PeriodicRegion;
import org.matheclipse.core.reduce.BivariateReduce;
import org.matheclipse.core.reduce.CylindricalAlgebraicDecomposition;
import org.matheclipse.core.reduce.FactoredEquationBox;
import org.matheclipse.core.reduce.GroebnerTriangularSolver;
import org.matheclipse.core.reduce.PowerSubstitution;
import org.matheclipse.core.reduce.Formula;
import org.matheclipse.core.reduce.IntegerEquation;
import org.matheclipse.core.reduce.IntegerReduceEngine;
import org.matheclipse.core.reduce.FloorRelation;
import org.matheclipse.core.reduce.LambertEquation;
import org.matheclipse.core.reduce.LogarithmicEquation;
import org.matheclipse.core.reduce.RadicalEquation;
import org.matheclipse.core.reduce.IntegerSystem;
import org.matheclipse.core.reduce.Lowering;
import org.matheclipse.core.reduce.LinearFactors;
import org.matheclipse.core.reduce.PellFamilies;
import org.matheclipse.core.reduce.PolynomialBox;
import org.matheclipse.core.reduce.QuadraticDiophantine;
import org.matheclipse.core.reduce.ThueEquation;
import org.matheclipse.core.reduce.RationalQE;
import org.matheclipse.core.reduce.Variable;

public class Reduce extends AbstractFunctionOptionEvaluator {
  // Internal signal to indicate successful absorption into the variable interval
  private static final ISymbol REDUCE_CONTINUE = F.Dummy("$Continue");

  static class ReduceComparison {

    final IExpr variable;
    final Map<IExpr, IExpr> domainMap;
    final SolveOptions options;
    final EvalEngine engine;

    /**
     * Implements value interval for <code>variable</code> as the interval: <code>
     * xMin (minType) variable (maxType) xMax</code>.
     *
     * <p>
     * <code>minType</code> and <code>maxType</code> are {@link S#Less} for an open and
     * {@link S#LessEqual} for a closed end of the interval.
     */
    private class VariableInterval {

      final IExpr variable;

      IAST intervalData;

      /**
       * Empty interval. * @param variable
       */
      public VariableInterval(IExpr variable) {
        this.variable = variable;
        this.intervalData = F.IntervalData();
      }

      public VariableInterval(IExpr min, IBuiltInSymbol minType, IExpr variable,
          IBuiltInSymbol maxType, IExpr max) {
        this.variable = variable;
        this.intervalData = F.IntervalData(F.List(min, minType, maxType, max));
      }

      public boolean reduceOr(final VariableInterval cd) {
        return reduceOr(cd.intervalData);
      }

      /**
       * Unite the interval of the variable with the given interval set.
       *
       * @return <code>false</code> if the union couldn't be computed
       */
      public boolean reduceOr(final IAST otherIntervalData) {
        IAST union = IntervalDataSym.union(intervalData, otherIntervalData, engine);
        if (union.isPresent()) {
          this.intervalData = union;
          return true;
        }
        return false;
      }

      private IExpr toExpr() {
        return IntervalDataSym.intervalToOr(intervalData, variable);
      }

      @Override
      public String toString() {
        return variable + "|" + intervalData.toString() + "|";
      }

      /**
       * Intersect the interval of the variable with the given interval set.
       *
       * @return <code>false</code> if the intersection couldn't be computed
       */
      public boolean reduceAnd(IAST otherIntervalData) {
        IAST intersection =
            IntervalDataSym.intersection(intervalData, otherIntervalData, engine, true);
        if (intersection.isPresent()) {
          this.intervalData = intersection;
          return true;
        }
        return false;
      }

      public IExpr reduceAnd(int headID, IExpr lhs, IExpr rhs) throws ArgumentTypeException {
        if (!isRelationID(headID)) {
          // `g(x, 2)` has the shape `variable OP value` too, but no interval
          return F.NIL;
        }
        if (!rhs.isFree(variable, true)) {
          // `x > x + Sin(x)` isn't a bound of `x`; the relation has to be kept as a condition
          return F.NIL;
        }
        try {
          IExpr domain = domainMap.get(lhs);
          if (domain == S.Reals) {
            Complex c = rhs.evalfc();
            if (c != null && !F.isZero(c.getImaginary())) {
              // complex values are not allowed in intervals
              return S.False;
            }
          }
        } catch (ArgumentTypeException ate) {
          // fall through
        }
        if (isComplexNonReal(rhs)) {
          // `x == 2*I` is no point of an interval
          return F.NIL;
        }

        IAST newIntervalData = IntervalDataSym.relationToIntervalSet(headID, rhs);
        IAST intersection =
            IntervalDataSym.intersection(intervalData, newIntervalData, engine, true);
        if (intersection.isPresent()) {
          if (intersection.isAST0()) {
            return S.False;
          }
          this.intervalData = intersection;
          return REDUCE_CONTINUE;
        }
        return F.NIL;
      }
    }

    public ReduceComparison(IExpr variable, Map<IExpr, IExpr> domainMap, SolveOptions options,
        EvalEngine engine) {
      this.variable = variable;
      this.engine = engine;
      this.domainMap = domainMap;
      this.options = options;
    }

    protected IExpr evaluate(IExpr logicalExpand) throws ArgumentTypeException {
      return reduceAndOr(logicalExpand);
    }

    private IExpr reduceAndOr(IExpr expr) throws ArgumentTypeException {
      if (expr.isAST(S.And)) {
        VariableInterval cd =
            new VariableInterval(F.CNInfinity, S.Less, variable, S.Less, F.CInfinity);
        IExpr temp = reduceAnd((IAST) expr, cd);
        if (temp.isPresent()) {
          if (temp == REDUCE_CONTINUE) {
            return cd.toExpr();
          }
          return temp;
        }
        return F.NIL;
      } else if (expr.isAST(S.Or)) {
        VariableInterval cd = new VariableInterval(variable);
        IExpr temp = reduceOr((IAST) expr, cd);
        if (temp.isPresent()) {
          if (temp == REDUCE_CONTINUE) {
            return cd.toExpr();
          }
          return temp;
        }
        return F.NIL;
      }

      return F.NIL;
    }

    private IExpr reduceOr(IAST orAST, VariableInterval cd) throws ArgumentTypeException {
      if (orAST.isAST0()) {
        throw new ArgumentTypeException("Or: size == 0");
      }
      if (orAST.isAST1()) {
        return orAST.arg1();
      }
      IASTAppendable orResult = F.ast(S.Or, orAST.argSize());
      // the equalities which are in the Or result and in the interval as well
      List<IExpr> mergedEqualities = new ArrayList<IExpr>();
      boolean orEvaled = false;
      boolean cdEvaled = false;
      for (int i = 1; i < orAST.size(); i++) {
        final IExpr arg = orAST.get(i);
        if (arg.isAST(S.And)) {
          VariableInterval andCD =
              new VariableInterval(F.CNInfinity, S.Less, variable, S.Less, F.CInfinity);
          IExpr temp = reduceAnd((IAST) arg, andCD);
          if (temp.isPresent()) {
            if (temp == REDUCE_CONTINUE) {
              if (!cd.reduceOr(andCD)) {
                return F.NIL;
              }
              cdEvaled = true;
              continue;
            }
            orEvaled = true;
            orResult.append(temp);
            continue;
          }
          orResult.append(arg);
        } else {
          IExpr rewritten = rewriteVariableValue(cd, arg);
          if (rewritten.isTrue()) {
            // one alternative which always holds decides the whole disjunction
            return S.True;
          }
          if (rewritten.isFalse()) {
            // an alternative which never holds adds nothing to the disjunction
            orEvaled = true;
            continue;
          }
          if (!rewritten.equals(arg)) {
            // a solved boolean combination like `(x>-1&&x<0)||x>1` is united with the interval of
            // the other alternatives instead of being kept beside it
            IAST intervals = solvedFormToIntervals(rewritten, variable);
            if (intervals.isPresent() && cd.reduceOr(intervals)) {
              cdEvaled = true;
              continue;
            }
          }
          IExpr temp = rewritten;
          if (!temp.isAST2() || !temp.first().equals(variable)) {
            temp = engine.evalQuiet(F.Simplify(arg));
          }
          if (temp.isAST2() && temp.first().equals(variable)) {
            IExpr rhs = temp.second();
            if (!(domainMap.get(variable) == S.Reals && isComplexNonReal(rhs))
                && !rhs.isRealResult()) {
              // a complex (non-real) value cannot be merged into a real interval; keep the
              // term unchanged in the Or result
              orEvaled = true;
              orResult.append(arg);
              continue;
            }
            VariableInterval comparatorCD =
                new VariableInterval(F.CNInfinity, S.Less, variable, S.Less, F.CInfinity);
            temp = comparatorCD.reduceAnd(temp.headID(), temp.first(), temp.second());
            if (temp != REDUCE_CONTINUE) {
              if (temp.isTrue()) {
                continue;
              }
              if (temp.isFalse()) {
                // an alternative which never holds adds nothing to the disjunction
                orEvaled = true;
                continue;
              }
              return temp;
            } else {
              if (!cd.reduceOr(comparatorCD)) {
                return F.NIL;
              }
              cdEvaled = true;
            }
            if (arg.isEqual()) {
              orEvaled = true;
              orResult.append(arg);
              mergedEqualities.add(arg);
            }
          } else {
            // the term is no relation of the variable and cannot be merged into the interval;
            // keeping it in the Or result avoids silently dropping it from the disjunction
            orEvaled = true;
            orResult.append(arg);
          }
        }
      }
      if (!orEvaled && orResult.argSize() > 0) {
        // alternatives like 1<E^x<2 aren't in the interval
        if (!cdEvaled) {
          return F.NIL;
        }
        orEvaled = true;
      }
      if (orEvaled) {
        if (cdEvaled && cd.intervalData.argSize() > 0) {
          // don't lose the interval data accumulated from other Or terms, but avoid
          // duplicating equalities which were already appended to the Or result
          IExpr intervalExpr = engine.evaluate(cd.toExpr());
          for (IExpr equality : mergedEqualities) {
            // a point at the end of an interval of the other alternatives is a part of the
            // closed interval: x==0||x<0 is x<=0
            if (!intervalExpr.equals(equality)
                && !(intervalExpr.isOr() && ((IAST) intervalExpr).contains(equality))) {
              int position = orResult.indexOf(equality);
              if (position > 0) {
                orResult.remove(position);
              }
            }
          }
          if (orResult.isAST0()) {
            return intervalExpr;
          }
          if (intervalExpr.isOr()) {
            IAST intervalOr = (IAST) intervalExpr;
            for (int j = 1; j < intervalOr.size(); j++) {
              IExpr term = intervalOr.get(j);
              if (!orResult.contains(term)) {
                orResult.append(term);
              }
            }
          } else if (!intervalExpr.isFalse() && !orResult.contains(intervalExpr)) {
            orResult.append(intervalExpr);
          }
        }
        return orResult;
      }

      return REDUCE_CONTINUE;
    }

    /**
     * Try to reduce an {@link S#And} AST.
     *
     * @param andExpr the {@link S#And} AST
     * @param variableInterval
     * @return {@link #REDUCE_CONTINUE}, if all condition terms could be reduced (evaluated) in
     *         <code>
     * variableInterval
     * </code>, an {@link S#And} AST if some parts could be evaluated, {@link F#NIL} otherwise
     * @throws ArgumentTypeException
     */
    public IExpr reduceAnd(IAST andExpr, VariableInterval variableInterval)
        throws ArgumentTypeException {
      if (andExpr.isAST0()) {
        throw new ArgumentTypeException("And: size == 0");
      }

      boolean andEvaled = false;
      boolean variableInternalContinued = true;
      boolean prePassChanged = false;

      // Pre-pass: rewrite and perfectly flatten nested Ands generated from rewritten bounds
      IASTAppendable flatAnd = F.ast(S.And, andExpr.argSize());
      boolean prePassAbsorbed = false;
      for (int i = 1; i < andExpr.size(); i++) {
        IExpr rewritten = rewriteVariableValue(variableInterval, andExpr.get(i));
        if (rewritten.isFalse()) {
          // a condition which no value fulfills falsifies the whole conjunction
          return S.False;
        }
        if (rewritten.isTrue()) {
          // a condition which every value fulfills doesn't constrain the variable
          prePassChanged = true;
          continue;
        }
        if (rewritten.isAnd() || rewritten.isOr()) {
          // a solved boolean combination like `(x>-1&&x<0)||x>1` is intersected into the interval
          // of the variable as a whole instead of being kept beside it
          IAST intervals = solvedFormToIntervals(rewritten, variableInterval.variable);
          if (intervals.isPresent() && variableInterval.reduceAnd(intervals)) {
            if (variableInterval.intervalData.isAST0()) {
              return S.False;
            }
            prePassChanged = true;
            prePassAbsorbed = true;
            continue;
          }
        }
        if (rewritten.isAnd()) {
          flatAnd.appendArgs((IAST) rewritten);
          prePassChanged = true;
        } else {
          if (!rewritten.equals(andExpr.get(i))) {
            prePassChanged = true;
          }
          flatAnd.append(rewritten);
        }
      }

      IASTMutable andAST = flatAnd;

      if (andAST.isAST0()) {
        // everything was absorbed into the interval of the variable
        return prePassAbsorbed ? REDUCE_CONTINUE : S.True;
      }

      // conditions which are completely absorbed into the interval of the variable; every other
      // condition has to be kept in the result, otherwise the reduction silently drops it
      boolean[] absorbed = new boolean[andAST.size()];
      boolean absorbedAny = prePassAbsorbed;

      IExpr lastArg = andAST.arg1();
      int lastIndex = 1;
      IExpr temp = F.NIL;

      if (lastArg.isAST2() && lastArg.first().equals(variableInterval.variable)) {
        temp = variableInterval.reduceAnd(lastArg.headID(), lastArg.first(), lastArg.second());
        if (temp.isPresent()) {
          if (temp.isFalse()) {
            return S.False;
          }
          if (temp != REDUCE_CONTINUE) {
            andAST.set(1, temp);
            andEvaled = true;
            lastArg = temp;
          } else {
            absorbed[1] = true;
            absorbedAny = true;
          }
        }
      }
      if (temp != REDUCE_CONTINUE) {
        variableInternalContinued = false;
      }

      for (int i = 2; i < andAST.size(); i++) {
        IExpr arg = andAST.get(i);
        IExpr reducedArg = F.NIL;
        if (arg.isAST2() && arg.first().equals(variableInterval.variable)) {
          reducedArg = variableInterval.reduceAnd(arg.headID(), arg.first(), arg.second());
          if (reducedArg.isPresent()) {
            if (reducedArg.isFalse()) {
              return S.False;
            }
            if (reducedArg != REDUCE_CONTINUE) {
              andAST.set(i, reducedArg);
              andEvaled = true;
              arg = reducedArg;
            } else {
              absorbed[i] = true;
              absorbedAny = true;
            }
          }
          if (reducedArg != REDUCE_CONTINUE) {
            variableInternalContinued = false;
          }

          IASTMutable orAST = F.NIL;
          boolean evaled = false;
          if (arg.isComparatorFunction() && lastArg.isAST(S.Or)) {
            orAST = ((IAST) lastArg).copy();
            evaled = mapOrReduced(arg, orAST);
          } else if (lastArg.isComparatorFunction() && arg.isAST(S.Or)) {
            orAST = ((IAST) arg).copy();
            evaled = mapOrReduced(lastArg, orAST);
          }

          if (evaled) {
            temp = engine.evaluate(orAST);
            andAST.set(lastIndex, S.True);
            lastArg = temp;
            lastIndex = i;
            andAST.set(i, lastArg);
            andEvaled = true;
            // the merged disjunction replaces this position, so it is no longer represented by the
            // interval alone
            absorbed[i] = false;
          }
        } else {
          // a condition which isn't a relation `variable OP value` cannot be absorbed into the
          // interval of the variable - it has to be kept in the result
          variableInternalContinued = false;
        }
      }

      // If everything cleanly absorbed into the VariableInterval, signal CONTINUE
      // so reduceAndOr will substitute the accumulated interval bounds.
      if (variableInternalContinued) {
        return REDUCE_CONTINUE;
      }

      if (absorbedAny) {
        // combine the interval which the absorbed conditions describe with the conditions which
        // weren't absorbed into it
        IExpr intervalExpr = engine.evaluate(variableInterval.toExpr());
        if (intervalExpr.isFalse()) {
          return S.False;
        }
        IASTAppendable result = F.ast(S.And, andAST.argSize() + 1);
        if (!intervalExpr.isTrue()) {
          result.append(intervalExpr);
        }
        for (int i = 1; i < andAST.size(); i++) {
          if (absorbed[i]) {
            continue;
          }
          IExpr arg = andAST.get(i);
          if (arg.isTrue()) {
            continue;
          }
          if (arg.isFalse()) {
            return S.False;
          }
          result.append(arg);
        }
        if (result.isAST0()) {
          return S.True;
        }
        return result.isAST1() ? result.arg1() : result;
      }

      // If some terms didn't absorb completely, but we modified elements (either in pre-pass or
      // Or-distribution),
      // return the modified AST.
      if (andEvaled || prePassChanged) {
        return andAST.isAST1() ? andAST.arg1() : andAST;
      }

      return F.NIL;
    }

    private boolean mapOrReduced(IExpr arg, IASTMutable orAST) {
      boolean evaled = false;
      for (int j = 1; j < orAST.size(); j++) {
        IExpr r = reduceAndBinary(arg, orAST.get(j));
        if (r.isPresent()) {
          orAST.set(j, r);
          evaled = true;
        }
      }
      return evaled;
    }

    /**
     * Rewrite a relation of the reduced variable into the solved form
     * <code>variable OP value</code> (or a boolean combination of such relations), which
     * {@link VariableInterval#reduceAnd(int, IExpr, IExpr)} can absorb into the interval of the
     * variable.
     *
     * <p>
     * A relation which cannot be solved is returned unchanged; the caller keeps it in the result
     * instead of dropping it.
     *
     * @param cd the interval of the reduced variable
     * @param lastArg the relation to rewrite
     */
    private IExpr rewriteVariableValue(VariableInterval cd, IExpr lastArg) {
      if (!lastArg.isAST2() || !lastArg.isComparatorFunction()) {
        return lastArg;
      }
      if (lastArg.first().equals(cd.variable) && lastArg.second().isFree(cd.variable, true)) {
        // already in the solved form `variable OP value`
        return lastArg;
      }
      if (lastArg.isFree(cd.variable, true)) {
        return lastArg;
      }
      final boolean isEquation = lastArg.isEqual() || lastArg.isAST(S.Unequal, 3);
      if (!isEquation || domainMap.get(cd.variable) == S.Reals) {
        // An ordering relation is real valued in every domain, so its sign analysis always
        // applies. An equation is only equivalent to a set of real intervals if the variable is
        // real - over the complexes `x^2==-1` has the solutions `-I` and `I`.
        IAST intervals = realAtomToIntervals(lastArg, cd.variable, options, engine);
        if (intervals.isPresent()) {
          IExpr solved = intervalsToExpr(intervals, cd.variable, engine);
          if (solved.isAST(S.Element) && domainMap.get(cd.variable) == S.Reals) {
            // the whole real line: no restriction for a real variable
            return S.True;
          }
          return solved;
        }
      }
      if (lastArg.isEqual()) {
        // over the complexes all roots of a polynomial equation are solutions
        IExpr difference = engine.evaluate(F.Subtract(lastArg.first(), lastArg.second()));
        if (difference.isPolynomial(cd.variable)) {
          if (domainMap.get(cd.variable) == S.Reals) {
            IExpr realRootsOnly = realRootsOfHighDegree(difference, cd.variable, engine);
            if (realRootsOnly.isPresent()) {
              return realRootsOnly;
            }
          }
          IExpr roots = rootsOf(F.Equal(difference, F.C0), cd.variable, options, engine);
          if (roots.isPresent() && roots.isFree(S.Roots)) {
            if (domainMap.get(cd.variable) != S.Reals) {
              return roots;
            }
            // over the reals a root which isn't real is no solution, and one whose reality depends
            // on the parameters must not be asserted - the relation is kept unreduced instead
            IExpr realRoots = keepRealRoots(roots, cd.variable);
            if (realRoots.isPresent()) {
              return realRoots;
            }
          }
        }
      }
      return lastArg;
    }

    private IExpr reduceAndBinary(IExpr arg, IExpr orArg) {
      ReduceComparison rcAnd = new ReduceComparison(variable, domainMap, options, engine);
      IExpr reduced = rcAnd.evaluate(F.And(arg, orArg));
      if (reduced.isPresent()) {
        if (reduced == REDUCE_CONTINUE || reduced.isAST(S.And)) {
          return F.NIL;
        }
        return reduced;
      }
      return F.NIL;
    }
  }

  /**
   * Drop the roots which are provably non-real from a solved form.
   *
   * @param roots the solved form <code>variable==value</code> or a disjunction of those
   * @param variable the reduced variable
   * @return the real roots, {@link S#False} if none is real, or {@link F#NIL} if the reality of one
   *         of them isn't decided - asserting it over the reals would answer a statement which only
   *         holds for some values of the parameters
   */
  private static IExpr keepRealRoots(IExpr roots, IExpr variable) {
    boolean[] allReal = {true};
    IExpr realRoots = dropNonRealRoots(roots, variable, allReal);
    return allReal[0] ? realRoots : F.NIL;
  }

  /**
   * Drop the roots which are provably non-real from a solved form.
   *
   * @param roots the solved form <code>variable==value</code> or a disjunction of those
   * @param variable the reduced variable
   * @param allReal <code>allReal[0]</code> is set to <code>false</code> if the reality of one of
   *        the kept roots isn't decided
   * @return the remaining roots, {@link S#False} if none is left, or {@link F#NIL} if
   *         <code>roots</code> isn't a solved form for <code>variable</code>
   */
  private static IExpr dropNonRealRoots(IExpr roots, IExpr variable, boolean[] allReal) {
    IAST disjuncts = roots.isOr() ? (IAST) roots : F.list(roots);
    IASTAppendable realRoots = F.OrAlloc(disjuncts.size());
    for (int i = 1; i < disjuncts.size(); i++) {
      IExpr disjunct = disjuncts.get(i);
      if (!disjunct.isEqual() || !disjunct.first().equals(variable)) {
        return F.NIL;
      }
      IExpr value = disjunct.second();
      if (isComplexNonReal(value)) {
        continue;
      }
      if (!value.isRealResult()) {
        allReal[0] = false;
      }
      realRoots.append(disjunct);
    }
    if (realRoots.isAST0()) {
      return S.False;
    }
    return realRoots.isAST1() ? realRoots.arg1() : realRoots;
  }

  /**
   * Solve the polynomial with the given coefficients, truncated at <code>degree</code>.
   *
   * @return the solved form, or {@link F#NIL} if it isn't found or contains <code>Roots</code>
   */
  private static IExpr rootsOfDegree(IAST coefficientList, int degree, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    IASTAppendable poly = F.PlusAlloc(degree + 1);
    for (int i = 0; i <= degree; i++) {
      poly.append(F.Times(coefficientList.get(i + 1), F.Power(variable, F.ZZ(i))));
    }
    IExpr roots = rootsOf(F.Equal(engine.evaluate(poly), F.C0), variable, options, engine);
    if (roots.isNIL() || !roots.isFree(S.Roots)) {
      return F.NIL;
    }
    return roots;
  }

  /**
   * Test if the expression evaluates numerically to a complex number with non-zero imaginary part.
   * Such values cannot be represented in a real {@link S#IntervalData} set.
   *
   * @param expr the expression to test
   * @return <code>true</code> if the value is complex and not real
   */
  private static boolean isComplexNonReal(IExpr expr) {
    try {
      Complex c = expr.evalfc();
      return c != null && !F.isZero(c.getImaginary());
    } catch (ArgumentTypeException ate) {
      // not numerically evaluable - assume symbolic/real handling as before
      return false;
    }
  }

  /**
   * Generate a case analysis for a univariate polynomial equation with parametric (symbolic)
   * coefficients. For example <code>a*x^2+b*x+c==0</code> is reduced to
   * <code>(a!=0&&(x==(-b-Sqrt(b^2-4*a*c))/(2*a)||x==(-b+Sqrt(b^2-4*a*c))/(2*a)))
   * ||(a==0&&b!=0&&x==-c/b)||(a==0&&b==0&&c==0)</code>.
   *
   * @return the case analysis or {@link F#NIL} if the leading coefficient cannot vanish
   *         symbolically (then the standard reduction applies)
   */
  private static IExpr reduceParametricPolynomialEquation(IAST equation, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    IExpr f = engine.evaluate(F.ExpandAll(F.Subtract(equation.arg1(), equation.arg2())));
    if (f.isFree(variable) || !f.isPolynomial(variable)) {
      return F.NIL;
    }
    IExpr coefficients = cancelledCoefficientList(f, variable, engine);
    if (!coefficients.isList()) {
      return coefficients;
    }
    IAST coefficientList = (IAST) coefficients;
    int degree = coefficientList.argSize() - 1;
    IExpr leading = coefficientList.get(degree + 1);
    if (leading.isNumericFunction()) {
      // leading coefficient cannot vanish symbolically - no case analysis necessary
      return F.NIL;
    }
    final IExpr denominator = reciprocalDenominator(leading, engine);
    if (denominator.isPresent()) {
      // x/a == 1: the coefficient 1/a never vanishes, but isn't defined for a == 0
      final IExpr multiplied = engine.evaluate(F.ExpandAll(F.Times(denominator, f)));
      final IExpr reduced =
          reduceRecursive(F.Equal(multiplied, F.C0), variable, S.Complexes, options, engine);
      return reduced.isPresent() && reduced.isFree(S.Reduce)
          ? distributeAnd(nonZeroCondition(denominator), reduced, engine)
          : F.NIL;
    }
    return parametricCases(coefficientList, degree, variable, options, engine);
  }

  /** <code>d</code> for <code>c/d</code> with a number <code>c</code> and a polynomial <code>d</code>. */
  private static @AllowNIL IExpr reciprocalDenominator(IExpr coefficient, EvalEngine engine) {
    final IExpr together = engine.evaluate(F.Together(coefficient));
    final IExpr denominator = engine.evaluate(F.Denominator(together));
    return !denominator.isNumericFunction(true)
        && engine.evaluate(F.Numerator(together)).isNumericFunction(true)
        && denominator.isPolynomial(new VariablesSet(denominator).getVarList()) ? denominator
            : F.NIL;
  }

  /** <code>condition &amp;&amp; relation</code>, distributed over an {@link S#Or}. */
  private static IExpr distributeAnd(IExpr condition, IExpr relation, EvalEngine engine) {
    return engine.evaluate(relation.isOr()
        ? ((IAST) relation).map(branch -> F.And(condition, branch), 1)
        : F.And(condition, relation));
  }

  /** The conjunctions of <code>expr</code> with its disjunctions multiplied out. */
  private static List<IASTAppendable> conjunctions(IExpr expr) {
    final List<IASTAppendable> result = new ArrayList<>();
    if (expr.isOr()) {
      for (IExpr branch : (IAST) expr) {
        result.addAll(conjunctions(branch));
      }
      return result;
    }
    result.add(F.AndAlloc(4));
    if (!expr.isAnd()) {
      if (!expr.isTrue()) {
        result.get(0).append(expr);
      }
      return result;
    }
    for (IExpr factor : (IAST) expr) {
      final List<IASTAppendable> parts = conjunctions(factor);
      final List<IASTAppendable> product = new ArrayList<>();
      for (IASTAppendable left : result) {
        for (IASTAppendable right : parts) {
          final IASTAppendable and = left.copyAppendable(right.argSize());
          and.appendArgs(right);
          product.add(and);
        }
      }
      result.clear();
      result.addAll(product);
    }
    return result;
  }

  /**
   * Reduce the conjunction of one polynomial equation in the variable and of inequations, over the
   * reals also inequalities, with parameters in them: each branch of the reduced equation which
   * has a value of the variable gives conditions on the parameters, so that <code>a*x==b</code> with
   * <code>x!=0</code> is <code>a!=0&amp;&amp;b!=0&amp;&amp;x==b/a</code>, or
   * <code>x!=0</code> for <code>a==0&amp;&amp;b==0</code>.
   *
   * @return {@link F#NIL} if the conjunction has other relations or the equation isn't reduced
   */
  private static @AllowNIL IExpr reduceEquationWithRelations(IExpr expr, IExpr variable,
      ISymbol domain, SolveOptions options, EvalEngine engine) {
    if (!expr.isAnd() && !expr.isList()) {
      return F.NIL;
    }
    IExpr equation = F.NIL;
    final IASTAppendable others = F.AndAlloc(expr.argSize());
    for (IExpr relation : (IAST) expr) {
      if (relation.isAST(S.Equal, 3) && equation.isNIL()) {
        equation = relation;
      } else if (relation.isAST(S.Unequal, 3) || domain == S.Reals && relation.isAST2()
          && relation.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual)) {
        others.append(relation);
      } else {
        return F.NIL;
      }
    }
    if (equation.isNIL() || others.isEmpty() || !equation.isFree(S.C, true)) {
      return F.NIL;
    }
    final boolean isPolynomial =
        equation.first().isPolynomial(variable) && equation.second().isPolynomial(variable);
    if (isPolynomial ? new VariablesSet(expr).isSize(1)
        : !others.forAll(x -> x.isAST(S.Unequal, 3))) {
      return F.NIL;
    }
    final IExpr reduced = reduceRecursive(equation, variable, domain, options, engine);
    if (reduced.isNIL() || !reduced.isFree(S.Reduce, true)) {
      return F.NIL;
    }
    if (reduced.isTrue() || reduced.isFalse()) {
      return F.NIL;
    }
    if (!isPolynomial && !reduced.has(x -> x.isAST(S.Equal, 3) && x.first().equals(variable)
        && !x.second().isNumericFunction(true), true)) {
      // points without parameters
      return F.NIL;
    }
    final IASTAppendable result = F.OrAlloc(4);
    for (IASTAppendable branch : conjunctions(reduced)) {
      engine.checkTimeLimit();
      final int position = branch
          .indexOf(x -> x.isAST(S.Equal, 3) && x.first().equals(variable)
              && x.second().isFree(variable, true));
      if (position <= 0) {
        if (!branch.isFree(variable, true)) {
          return F.NIL;
        }
        // every value of the variable solves the equation
        final IExpr rest = reduceRecursive(others.oneIdentity1(), variable, domain, options, engine);
        result.append(F.And(branch.oneIdentity(S.True),
            rest.isPresent() && rest.isFree(S.Reduce, true) ? rest : others.oneIdentity1()));
        continue;
      }
      final IExpr value = branch.get(position).second();
      final IASTAppendable conditions = branch.removeAtClone(position);
      boolean isEmpty = false;
      for (IExpr relation : others) {
        final IExpr atValue = F.subst(relation, variable, value);
        IExpr condition = familyCondition(atValue, engine);
        if (condition.isNIL()) {
          condition = parameterCondition(atValue, options, engine);
        }
        isEmpty |= condition.isFalse();
        if (condition.isAnd()) {
          conditions.appendArgs((IAST) condition);
        } else if (!condition.isTrue()) {
          conditions.append(condition);
        }
      }
      if (isEmpty) {
        continue;
      }
      IExpr condition = engine.evaluate(conditions.oneIdentity(S.True));
      final IAST parameters = new VariablesSet(condition).getVarList();
      if (condition.isAnd() && (parameters.isList1() || domain == S.Reals && !condition.isFree(
          x -> x.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual), true))) {
        IExpr solved = F.NIL;
        if (parameters.isList1()) {
          solved = reduceRecursive(condition, parameters.arg1(), domain, options, engine);
        } else if (parameters.argSize() <= MAX_DECOMPOSITION_VARIABLES) {
          solved = CylindricalAlgebraicDecomposition.reduce(condition, parameters, engine);
        }
        if (solved.isPresent() && solved.isFree(S.Reduce, true)
            && isSolvedFor(solved, parameters)) {
          condition = solved;
        } else if (!others.forAll(x -> x.isAST(S.Unequal, 3))) {
          return F.NIL;
        }
      }
      if (!condition.isFalse()) {
        result.append(distributeAnd(condition, F.Equal(variable, value), engine));
      }
    }
    return engine.evaluate(result.oneIdentity(S.False));
  }

  /**
   * The inequation of a value <code>a*C(1)+b</code> or <code>a*C(1)^2+b*C(1)+c</code> with
   * numbers <code>a</code>, <code>b</code> and <code>c</code>: it excludes the integers
   * <code>C(1)</code> which are roots, at most two. A value <code>E^u</code> with such a real
   * <code>u</code> is compared by its exponent, a value <code>p+q*Sqrt(u)</code> by its radicand.
   *
   * @return {@link F#NIL} for other relations
   */
  static @AllowNIL IExpr familyCondition(IExpr relation, EvalEngine engine) {
    if (!relation.isAST(S.Unequal, 3)) {
      return F.NIL;
    }
    if (relation.first().isPower() && relation.first().base().isE()
        && relation.second().isPositiveResult()) {
      // E^u==c for a real u and c>0 is u==Log(c)
      final IExpr u = relation.first().exponent();
      if (IntStream.range(0, 3).allMatch(i -> engine
          .evaluate(F.subst(u, x -> x.isAST(S.C, 2) ? F.ZZ(i) : F.NIL)).isRealResult())) {
        return familyCondition(F.Unequal(u, F.PowerExpand(F.Log(relation.second()))), engine);
      }
    }
    final IExpr f = engine.evaluate(F.Expand(F.Subtract(relation.first(), relation.second())));
    final IAST constants = F.list(F.C(1), F.C(2));
    final IExpr c =
        !f.isFree(constants.arg1(), true) ? constants.arg1() : constants.arg2();
    if (f.isFree(c, true) || !f.isFree(x -> x.isAST(S.C, 2) && !x.equals(c), true)) {
      return F.NIL;
    }
    final ISymbol n = F.Dummy("n");
    final IExpr ofN = F.subst(f, c, n);
    final IExpr[] linear = ofN.linear(n);
    if (linear == null) {
      final IExpr[] root = {F.NIL};
      f.has(x -> {
        if (root[0].isNIL() && x.isSqrt() && !x.isFree(c, true)) {
          root[0] = x;
        }
        return false;
      }, false);
      if (root[0].isPresent()) {
        // p+q*Sqrt(g)==0 is g==(p/q)^2 if -p/q is a value of the square root, else False
        final IExpr[] inRoot = F.subst(f, root[0], n).linear(n);
        if (inRoot == null || !inRoot[0].isNumericFunction(true)
            || !inRoot[1].isNumericFunction(true)) {
          return F.NIL;
        }
        final IExpr value = engine.evaluate(F.Divide(F.Negate(inRoot[0]), inRoot[1]));
        final Complex z = value.evalfc();
        if (z.getReal() < -1.0e-9) {
          return S.True;
        }
        return value.isZero() || z.getReal() > 1.0e-9
            ? familyCondition(F.Unequal(root[0].base(), F.Sqr(value)), engine)
            : F.NIL;
      }
      return quadraticFamilyCondition(ofN, n, c, engine);
    }
    if ( !linear[0].isNumericFunction(true)
        || !linear[1].isNumericFunction(true)) {
      return F.NIL;
    }
    final IExpr excluded =
        engine.evaluate(F.Simplify(F.Divide(F.Negate(linear[0]), linear[1])));
    if (excluded.isInteger()) {
      return F.Unequal(c, excluded);
    }
    if (excluded.isNumber()) {
      return S.True;
    }
    final IExpr number = engine.evalN(excluded);
    // not next to an integer
    return number.isNumber() && (Math.abs(number.im().evalf()) > 1.0e-6 || Math
        .abs(number.re().evalf() - Math.rint(number.re().evalf())) > 1.0e-6) ? S.True : F.NIL;
  }

  /**
   * <code>f!=0</code> for a quadratic polynomial <code>f</code> of the integer <code>c</code>.
   *
   * @param f the polynomial of <code>n</code>
   * @return {@link F#NIL} for another function
   */
  private static @AllowNIL IExpr quadraticFamilyCondition(IExpr f, ISymbol n, IExpr c,
      EvalEngine engine) {
    if (!f.isPolynomial(n)) {
      return F.NIL;
    }
    final IExpr list = engine.evaluate(F.CoefficientList(f, n));
    if (!list.isList3() || !((IAST) list).forAll(x -> x.isNumericFunction(true))) {
      return F.NIL;
    }
    final IAST coefficients = (IAST) list;
    final Complex c0 = coefficients.arg1().evalfc();
    final Complex c1 = coefficients.arg2().evalfc();
    final Complex c2 = coefficients.arg3().evalfc();
    final Complex root = c1.multiply(c1).subtract(c0.multiply(c2).multiply(4.0)).sqrt();
    final Set<IInteger> excluded = new TreeSet<IInteger>();
    for (int sign = -1; sign <= 1; sign += 2) {
      final Complex z = root.multiply(sign).subtract(c1).divide(c2.multiply(2.0));
      if (!z.isFinite() || Math.abs(z.getReal()) > 1.0e6) {
        return F.NIL;
      }
      final long k = Math.round(z.getReal());
      // a double root has half of the digits
      if (Math.abs(z.getImaginary()) < 1.0e-5 && Math.abs(z.getReal() - k) < 1.0e-5
          && engine.evaluate(F.subst(f, n, F.ZZ(k))).isPossibleZero(false)) {
        excluded.add(F.ZZ(k));
      }
    }
    final IASTAppendable result = F.AndAlloc(2);
    excluded.forEach(k -> result.append(F.Unequal(c, k)));
    return result.isEmpty() ? S.True : result.oneIdentity1();
  }

  /**
   * A relation of parameters without denominators, which aren't 0 where the relation is used: an
   * inequation is the conjunction of those of its factors, and <code>b/a&gt;0</code> is
   * <code>a*b&gt;0</code>.
   */
  private static IExpr parameterCondition(IExpr relation, SolveOptions options,
      EvalEngine engine) {
    final IExpr evaluated = engine.evaluate(relation);
    if (!evaluated.isAST2() || !evaluated.isComparatorFunction()
        && !evaluated.isAST(S.Unequal, 3)) {
      return evaluated;
    }
    final IExpr together =
        engine.evaluate(F.Together(F.Subtract(evaluated.first(), evaluated.second())));
    final IExpr numerator = engine.evaluate(F.Numerator(together));
    final IExpr denominator = engine.evaluate(F.Denominator(together));
    if (!evaluated.isAST(S.Unequal, 3)) {
      if (denominator.isNumericFunction(true)) {
        return evaluated;
      }
      return denominator.isPolynomial(new VariablesSet(denominator).getVarList())
          ? engine.evaluate(F.binaryAST2(evaluated.head(), F.Times(numerator, denominator), F.C0))
          : evaluated;
    }
    if (numerator.isNumericFunction(true)) {
      return numerator.isPossibleZero(false) ? S.False : S.True;
    }
    final IExpr factors = numerator.isPolynomial(new VariablesSet(numerator).getVarList())
        ? engine.evaluate(F.Factor(numerator))
        : numerator;
    final IExpr condition = engine.evaluate(nonZeroCondition(factors));
    final IASTAppendable result = F.AndAlloc(4);
    for (IExpr factor : condition.isAnd() ? (IAST) condition : F.And(condition)) {
      final IAST parameters = new VariablesSet(factor).getVarList();
      IExpr solved = F.NIL;
      if (parameters.isList1() && !factor.first().equals(parameters.arg1())) {
        // Sqrt(a)-1!=0 is a!=1
        solved = reduceRecursive(factor, parameters.arg1(), S.Complexes, options, engine);
      }
      if (solved.isPresent() && solved.isFree(S.Reduce, true)) {
        result.append(solved);
      } else if (factor.first().isPlus2() && factor.second().isZero()
          && factor.first().first().isNegativeSigned() != factor.first().second()
              .isNegativeSigned()) {
        // b-a!=0 is a!=b
        final IExpr x = factor.first().first();
        final IExpr y = factor.first().second();
        result.append(x.isNegativeSigned() ? F.Unequal(F.Negate(x), y)
            : F.Unequal(F.Negate(y), x));
      } else {
        result.append(SolveUtils.tidyRelations(factor));
      }
    }
    return engine.evaluate(result.oneIdentity(S.True));
  }

  /**
   * A conjunction or disjunction whose inequations <code>f(x)!=c</code> without parameters are
   * replaced by the points which they exclude, or over the reals by their intervals.
   *
   * @return {@link F#NIL} if there is no such inequation which is reduced
   */
  private static @AllowNIL IExpr reduceInequationMembers(IExpr expr, IExpr variable,
      ISymbol domain, SolveOptions options, EvalEngine engine) {
    if (!expr.isAnd() && !expr.isOr() && !expr.isList()) {
      return F.NIL;
    }
    final IAST variables = F.list(variable);
    boolean changed = false;
    final IASTMutable result =
        expr.isList() ? ((IAST) expr).setAtCopy(0, S.And) : ((IAST) expr).copy();
    for (int i = 1; i < result.size(); i++) {
      final IExpr member = result.get(i);
      if (!member.isAST(S.Unequal, 3) || member.first().equals(variable)
          || member.first().isPolynomial(variable) && member.second().isPolynomial(variable)
          || !new VariablesSet(member).getVarList().equals(variables)) {
        continue;
      }
      final IExpr reduced = reduceRecursive(member, variable, domain, options, engine);
      if (reduced.isPresent() && !reduced.equals(member) && reduced.isFree(S.Reduce, true)
          && reduced.isFree(x -> x.isAST(S.Unequal, 3) && !x.first().equals(variable), true)
          && isSolvedFor(reduced, variables)) {
        result.set(i, reduced);
        changed = true;
      }
    }
    return changed ? engine.evaluate(result) : F.NIL;
  }

  /** <code>x!=y!=z</code> means that all three are different: the inequations of the pairs. */
  static IExpr withPairsOfInequations(IExpr expr) {
    return expr.replaceAll(x -> {
      if (!x.isAST(S.Unequal) || x.argSize() < 3 || x.argSize() > 10) {
        return F.NIL;
      }
      final IAST unequal = (IAST) x;
      final IASTAppendable and = F.AndAlloc(x.argSize() * 2);
      for (int i = 1; i < unequal.size(); i++) {
        for (int j = i + 1; j < unequal.size(); j++) {
          and.append(F.Unequal(unequal.get(i), unequal.get(j)));
        }
      }
      return and;
    }).orElse(expr);
  }

  /**
   * The coefficients of the polynomial <code>f</code> in the variable, see
   * {@link #cancelledCoefficients(IAST, EvalEngine)}, if it has at least two.
   *
   * @return the list of at least two coefficients, <code>True</code> if <code>f</code> vanishes
   *         identically, the equation of the constant coefficient if every other one cancels, or
   *         {@link F#NIL} if <code>f</code> is a constant
   */
  @AllowNIL
  private static IExpr cancelledCoefficientList(IExpr f, IExpr variable, EvalEngine engine) {
    IExpr temp = S.CoefficientList.ofNIL(engine, f, variable);
    if (temp.isEmptyList()) {
      // the polynomial vanishes identically, like x - (x + a*x)/(1 + a)
      return S.True;
    }
    if (!temp.isList() || ((IAST) temp).argSize() < 2) {
      // a constant is no equation in the variable, so there is nothing to analyze
      return F.NIL;
    }
    IAST coefficientList = cancelledCoefficients((IAST) temp, engine);
    if (coefficientList.argSize() < 2) {
      // every coefficient of the variable vanishes, like in x == (x + a*x)/(1 + a)
      return engine.evaluate(F.Equal(coefficientList.arg1(), F.C0));
    }
    return coefficientList;
  }

  /**
   * The coefficients of a polynomial in the variable, where a coefficient which is a sum of
   * quotients of the parameters is put over a common denominator, and the highest coefficients
   * which vanish then are removed: <code>1-1/(1+a)-a/(1+a)</code> is <code>0</code>.
   *
   * @param coefficientList the coefficients, lowest degree first
   * @param engine the evaluation engine
   * @return a list with at least the constant coefficient
   */
  private static IAST cancelledCoefficients(IAST coefficientList, EvalEngine engine) {
    IASTMutable result = null;
    for (int i = 1; i < coefficientList.size(); i++) {
      IExpr coefficient = coefficientList.get(i);
      if (coefficient.isPlus() && coefficient
          .has(x -> x.isPower() && x.exponent().isNegativeSigned() && !x.base().isNumber(), true)) {
        IExpr together = engine.evaluate(F.Together(coefficient));
        if (!together.equals(coefficient)) {
          if (result == null) {
            result = coefficientList.copy();
          }
          result.set(i, together);
        }
      }
    }
    IAST list = result != null ? result : coefficientList;
    int last = list.argSize();
    while (last > 1 && list.get(last).isZero()) {
      last--;
    }
    return last < list.argSize() ? list.subList(1, last + 1) : list;
  }

  /**
   * Reduce a univariate polynomial equation with parametric coefficients over the {@link S#Reals}.
   *
   * <p>
   * The roots of a parametric equation aren't real for every value of the parameters, so asserting
   * them over the reals would answer a statement which doesn't hold: <code>x^2==a</code> has no
   * real solution for a negative <code>a</code>. Every case of the leading-coefficient analysis is
   * therefore guarded by the condition under which its roots are real - the discriminant of a
   * quadratic, nothing for a linear equation. A degree for which that condition isn't known leaves
   * the equation unevaluated.
   *
   * @param equation an {@link S#Equal} equation
   * @param variable the variable to solve for
   * @param options the options of this {@code Reduce} call
   * @param engine the evaluation engine
   * @return the case analysis, or {@link F#NIL} if the equation has no parameters (the sign
   *         analysis reduces it exactly then) or its real roots aren't known
   */
  private static IExpr reduceRealParametricEquation(IAST equation, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    IExpr f = engine.evaluate(F.ExpandAll(F.Subtract(equation.arg1(), equation.arg2())));
    if (f.isFree(variable) || !f.isPolynomial(variable)) {
      return F.NIL;
    }
    VariablesSet variables = new VariablesSet(f);
    if (variables.size() < 2) {
      // without parameters the sign analysis determines the real roots exactly
      return F.NIL;
    }
    IExpr coefficients = cancelledCoefficientList(f, variable, engine);
    if (!coefficients.isList()) {
      return coefficients;
    }
    IAST coefficientList = (IAST) coefficients;
    // over the reals the parameters are real too, which decides a trivially true discriminant
    IExpr assumptions = realAssumptions(variables, variable);
    IExpr cases = realParametricCases(coefficientList, coefficientList.argSize() - 1, variable,
        assumptions, options, engine);
    if (cases.isNIL()) {
      return F.NIL;
    }
    return tidyParameterConditions(engine.evaluate(cases), variable, engine);
  }

  /**
   * The assumption that every parameter of the reduction is a real number.
   *
   * @param variables the variables of the equation
   * @param variable the reduced variable, which isn't a parameter
   */
  private static IExpr realAssumptions(VariablesSet variables, IExpr variable) {
    IAST variableList = variables.getVarList();
    IASTAppendable result = F.ast(S.And, variableList.size());
    for (int i = 1; i < variableList.size(); i++) {
      IExpr parameter = variableList.get(i);
      if (!parameter.equals(variable)) {
        result.append(F.Element(parameter, S.Reals));
      }
    }
    return result.isAST1() ? result.arg1() : result;
  }

  /**
   * Recursively build <code>(c_k!=0 &amp;&amp; realCondition &amp;&amp; roots) ||
   * (c_k==0 &amp;&amp; lower degree cases)</code> for the polynomial given by
   * <code>coefficientList</code> truncated at <code>degree</code>.
   */
  private static IExpr realParametricCases(IAST coefficientList, int degree, IExpr variable,
      IExpr assumptions, SolveOptions options, EvalEngine engine) {
    IExpr ck = coefficientList.get(degree + 1);
    if (degree == 0) {
      return F.Equal(ck, F.C0);
    }
    if (ck.isZero()) {
      // this coefficient vanishes identically - skip to the lower degree
      return realParametricCases(coefficientList, degree - 1, variable, assumptions, options,
          engine);
    }
    IExpr branch =
        realRootsOfDegree(coefficientList, degree, variable, assumptions, options, engine);
    if (branch.isNIL()) {
      return F.NIL;
    }
    if (ck.isNumericFunction()) {
      // a non-zero numeric leading coefficient - no further case analysis
      return branch;
    }
    IExpr lowerCases =
        realParametricCases(coefficientList, degree - 1, variable, assumptions, options, engine);
    if (lowerCases.isNIL()) {
      return F.NIL;
    }
    return splitOnLeadingCoefficient(ck, branch, lowerCases);
  }

  /**
   * Append <code>ck==0 &amp;&amp; lowerCase</code> without the conditions of <code>lowerCase</code>
   * which <code>ck==0</code> decides.
   */
  private static void appendWhereZero(IASTAppendable result, IExpr zeroCondition,
      IExpr lowerCase) {
    final IExpr ck = zeroCondition.first();
    final IASTAppendable conditions = F.ast(S.And, 4);
    conditions.append(zeroCondition);
    for (IExpr condition : lowerCase.isAnd() ? (IAST) lowerCase : F.list(lowerCase)) {
      if ((condition.isEqual() || condition.isAST(S.Unequal, 3)) && condition.second().isZero()
          && isMultipleOf(condition.first(), ck)) {
        if (condition.isEqual()) {
          continue;
        }
        return;
      }
      conditions.append(condition);
    }
    result.append(conditions.oneIdentity0());
  }

  /** Whether the polynomial <code>factor</code> divides <code>poly</code>. */
  private static boolean isMultipleOf(IExpr poly, IExpr factor) {
    final EvalEngine engine = EvalEngine.get();
    final IAST variables = new VariablesSet(F.list(poly, factor)).getVarList();
    if (!poly.isPolynomial(variables) || !factor.isPolynomial(variables)) {
      return false;
    }
    final IExpr quotient = engine.evalQuiet(F.Together(F.Divide(poly, factor)));
    return engine.evalQuiet(F.Denominator(quotient)).isNumericFunction(true);
  }

  /**
   * <code>(ck!=0 &amp;&amp; branch) || (ck==0 &amp;&amp; lowerCase1) || (ck==0 &amp;&amp;
   * lowerCase2) || ...</code>, where the first case is left out if <code>branch</code> is
   * {@link S#False}.
   *
   * @param ck the leading coefficient
   * @param branch the solution for a non-zero leading coefficient
   * @param lowerCases the solution of the polynomial of lower degree, an {@link S#Or} of its cases
   *        or a single case
   */
  private static IAST splitOnLeadingCoefficient(IExpr ck, IExpr branch, IExpr lowerCases) {
    IASTAppendable result = F.OrAlloc(lowerCases.isOr() ? lowerCases.size() : 2);
    if (!branch.isFalse()) {
      result.append(F.And(F.Unequal(ck, F.C0), branch));
    }
    IExpr zeroCondition = F.Equal(ck, F.C0);
    if (lowerCases.isOr()) {
      // distribute the zero condition over the lower degree cases
      for (IExpr lowerCase : (IAST) lowerCases) {
        appendWhereZero(result, zeroCondition, lowerCase);
      }
    } else {
      appendWhereZero(result, zeroCondition, lowerCases);
    }
    return result;
  }

  /**
   * The roots of the polynomial with the given coefficients, guarded by the condition under which
   * they are real.
   *
   * @return {@link S#False} if the polynomial has no real root at all, or {@link F#NIL} if the
   *         condition isn't known for this degree
   */
  private static IExpr realRootsOfDegree(IAST coefficientList, int degree, IExpr variable,
      IExpr assumptions, SolveOptions options, EvalEngine engine) {
    IExpr roots = rootsOfDegree(coefficientList, degree, variable, options, engine);
    if (roots.isNIL() || roots.isFalse()) {
      return roots;
    }

    // drop the roots which are provably non-real; the others need the condition unless every one of
    // them is provably real
    boolean[] allReal = {true};
    IExpr rootSet = dropNonRealRoots(roots, variable, allReal);
    if (rootSet.isNIL() || rootSet.isFalse() || allReal[0]) {
      return rootSet;
    }

    if (degree == 2) {
      final IExpr doubleRoot =
          doubleRootOfNonPositive(coefficientList, variable, assumptions, engine);
      if (doubleRoot.isPresent()) {
        return doubleRoot;
      }
    }
    IExpr condition = realityCondition(coefficientList, degree, assumptions, engine);
    if (condition.isNIL()) {
      return F.NIL;
    }
    if (condition.isTrue()) {
      return rootSet;
    }
    if (condition.isFalse()) {
      return S.False;
    }
    return F.And(condition, rootSet);
  }

  /** The sample values of the parameters in {@link #doubleRootOfNonPositive}. */
  private static final int[] PARAMETER_SAMPLES = {3, -2, 1, 5, 0, -7, 2};

  /**
   * The real root of a quadratic whose discriminant is positive for no real values of the
   * parameters, like <code>(x-a)^2+b^2</code>: <code>x==a</code> where the discriminant is zero.
   *
   * @return {@link S#False} if it is always negative, or {@link F#NIL} for other quadratics
   */
  private static @AllowNIL IExpr doubleRootOfNonPositive(IAST coefficientList, IExpr variable,
      IExpr assumptions, EvalEngine engine) {
    final IExpr a1 = coefficientList.arg2();
    final IExpr a2 = coefficientList.arg3();
    final IExpr discriminant = engine.evaluate(
        F.Expand(F.Subtract(F.Sqr(a1), F.Times(F.C4, a2, coefficientList.arg1()))));
    final IAST parameters = new VariablesSet(discriminant).getVarList();
    if (parameters.isEmpty()) {
      return discriminant.isNegativeResult() ? S.False : F.NIL;
    }
    if (!discriminant.isPolynomial(parameters)) {
      return F.NIL;
    }
    for (int k = 0; k < PARAMETER_SAMPLES.length; k++) {
      final IASTAppendable rules = F.ListAlloc(parameters.argSize());
      for (int i = 1; i < parameters.size(); i++) {
        rules.append(F.Rule(parameters.get(i),
            F.ZZ(PARAMETER_SAMPLES[(k + 2 * i) % PARAMETER_SAMPLES.length])));
      }
      if (!engine.evalQuiet(F.LessEqual(F.subst(discriminant, rules), F.C0)).isTrue()) {
        return F.NIL;
      }
    }
    final IExpr positive = TimeLimits.evaluateOrNil(
        F.Reduce(F.Greater(discriminant, F.C0), parameters, S.Reals), 2000L);
    if (!positive.isFalse()) {
      return F.NIL;
    }
    final IExpr zero = TimeLimits.evaluateOrNil(
        F.Reduce(F.Equal(discriminant, F.C0), parameters, S.Reals), 2000L);
    if (zero.isNIL() || !zero.isFree(S.Reduce, true)) {
      return F.NIL;
    }
    if (zero.isFalse()) {
      return S.False;
    }
    final IExpr root = F.Together(F.Divide(a1, F.Times(F.CN2, a2)));
    final IExpr value = engine.evaluate(zero.isEqual() && zero.first().isSymbol()
        ? F.subst(root, zero.first(), zero.second())
        : root);
    return zero.isTrue() ? F.Equal(variable, value) : F.And(zero, F.Equal(variable, value));
  }

  /**
   * The condition under which the roots of a polynomial with real coefficients and a non-zero
   * leading coefficient are real:
   *
   * <ul>
   * <li>a linear equation always has a real root</li>
   * <li>the roots of a quadratic are real iff its discriminant is non negative</li>
   * </ul>
   *
   * @param coefficientList the coefficients of the polynomial
   * @param degree the degree at which the polynomial is truncated
   * @param assumptions the assumption that the parameters are real
   * @param engine the evaluation engine
   * @return the condition, or {@link F#NIL} if it isn't known for this degree
   */
  private static IExpr realityCondition(IAST coefficientList, int degree, IExpr assumptions,
      EvalEngine engine) {
    if (degree == 1) {
      return S.True;
    }
    if (degree != 2) {
      return F.NIL;
    }
    IExpr a0 = coefficientList.arg1();
    IExpr a1 = coefficientList.arg2();
    IExpr a2 = coefficientList.arg3();
    IExpr discriminant = F.Subtract(F.Sqr(a1), F.Times(F.C4, a2, a0));
    IExpr condition = engine.evalQuiet(F.Refine(F.GreaterEqual(discriminant, F.C0), assumptions));
    return condition.isNIL() ? engine.evaluate(F.GreaterEqual(discriminant, F.C0)) : condition;
  }

  /**
   * Reduce the conditions on the parameters of every case of a parametric reduction, so that
   * <code>a!=0&amp;&amp;a&gt;=0&amp;&amp;(...)</code> is reported as
   * <code>a&gt;0&amp;&amp;(...)</code>.
   *
   * @param cases the case analysis
   * @param variable the reduced variable
   * @param engine the evaluation engine
   */
  private static IExpr tidyParameterConditions(IExpr cases, IExpr variable, EvalEngine engine) {
    if (cases.isOr()) {
      IAST or = (IAST) cases;
      IASTAppendable result = F.OrAlloc(or.size());
      for (int i = 1; i < or.size(); i++) {
        result.append(tidyParameterConditions(or.get(i), variable, engine));
      }
      return engine.evaluate(result);
    }
    if (!cases.isAnd()) {
      return cases;
    }
    IAST and = (IAST) cases;
    IASTAppendable conditions = F.ast(S.And, and.size());
    IASTAppendable rest = F.ast(S.And, and.size());
    for (int i = 1; i < and.size(); i++) {
      IExpr arg = and.get(i);
      if (arg.isFree(variable, true)) {
        conditions.append(arg);
      } else {
        rest.append(arg);
      }
    }
    if (conditions.argSize() < 2) {
      return cases;
    }
    IExpr simplified = simplifyParameterCondition(conditions, engine);
    if (simplified.isFalse()) {
      return S.False;
    }
    IASTAppendable result = F.ast(S.And, rest.size() + 1);
    if (!simplified.isTrue()) {
      result.append(simplified);
    }
    result.appendArgs(rest);
    return engine.evaluate(result);
  }

  /**
   * Reduce a condition on the parameters of the reduction, so that
   * <code>a!=0&amp;&amp;a&gt;=0</code> is reported as <code>a&gt;0</code>.
   *
   * @param condition the condition on the parameters
   * @param engine the evaluation engine
   */
  private static IExpr simplifyParameterCondition(IExpr condition, EvalEngine engine) {
    if (condition.isTrue() || condition.isFalse()) {
      return condition;
    }
    IAST parameters = new VariablesSet(condition).getVarList();
    if (!parameters.isAST1()) {
      return condition;
    }
    IExpr reduced = reduceRecursive(condition, parameters.arg1(), S.Reals, null, engine);
    return reduced.isPresent() && reduced.isFree(S.Reduce) ? reduced : condition;
  }

  /**
   * Recursively build <code>(c_k!=0 && roots) || (c_k==0 && lower degree cases)</code> for the
   * polynomial given by <code>coefficientList</code> truncated at <code>degree</code>.
   */
  private static IExpr parametricCases(IAST coefficientList, int degree, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    IExpr ck = coefficientList.get(degree + 1);
    if (degree == 0) {
      return F.Equal(ck, F.C0);
    }
    if (ck.isZero()) {
      // this coefficient vanishes identically - skip to the lower degree
      return parametricCases(coefficientList, degree - 1, variable, options, engine);
    }
    IExpr roots = rootsOfDegree(coefficientList, degree, variable, options, engine);
    if (roots.isNIL()) {
      return F.NIL;
    }
    if (ck.isNumericFunction()) {
      // non-zero numeric leading coefficient - no further case analysis
      return roots;
    }
    IExpr lowerCases = parametricCases(coefficientList, degree - 1, variable, options, engine);
    if (lowerCases.isNIL()) {
      return F.NIL;
    }
    return splitOnLeadingCoefficient(ck, roots, lowerCases);
  }


  /**
   * The parsed form of a single periodic term <code>amplitude*head(c1*variable+c0)</code> (or
   * <code>amplitude*base^(c1*variable+c0)</code>) plus the variable free <code>rest</code> of the
   * equation.
   */
  private static final class PeriodicTerm {
    /** the factor in front of the periodic function */
    final IExpr amplitude;
    /** the head of the periodic function, or {@link F#NIL} for a {@link S#Power} term */
    final IExpr head;
    /** the base of a {@link S#Power} term, or {@link F#NIL} for a function term */
    final IExpr base;
    /** the constant part of the (linear) argument of the periodic function */
    final IExpr c0;
    /** the coefficient of the variable in the argument of the periodic function */
    final IExpr c1;
    /** the variable free rest of the equation */
    final IExpr rest;

    PeriodicTerm(IExpr amplitude, IExpr head, IExpr base, IExpr c0, IExpr c1, IExpr rest) {
      this.amplitude = amplitude;
      this.head = head;
      this.base = base;
      this.c0 = c0;
      this.c1 = c1;
      this.rest = rest;
    }

    boolean isPower() {
      return base.isPresent();
    }
  }

  /**
   * Parse <code>f</code> as <code>amplitude*periodicFunction(c1*variable+c0) + rest</code> where
   * <code>amplitude</code>, <code>c0</code>, <code>c1</code> and <code>rest</code> are free of
   * <code>variable</code>. The periodic function is a trigonometric/hyperbolic function or an
   * exponential <code>base^(c1*variable+c0)</code>.
   *
   * @param f the left-hand side of the equation <code>f == 0</code>
   * @param variable the variable to solve for
   * @return the parsed term or <code>null</code> if <code>f</code> doesn't have this shape
   */
  private static PeriodicTerm parsePeriodicTerm(IExpr f, IExpr variable, IntPredicate headFilter) {
    if (f.isFree(variable) || f.isPolynomial(variable)) {
      return null;
    }
    IAST plusAST = f.isPlus() ? (IAST) f : F.Plus(f);

    // split into the single variable-dependent term and the (variable-free) rest
    IExpr variableTerm = F.NIL;
    IASTAppendable restParts = F.PlusAlloc(plusAST.size());
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr term = plusAST.get(i);
      if (term.isFree(variable)) {
        restParts.append(term);
      } else if (variableTerm.isNIL()) {
        variableTerm = term;
      } else {
        // more than one variable-dependent term is not supported here
        return null;
      }
    }
    if (variableTerm.isNIL()) {
      return null;
    }
    IExpr rest = restParts.oneIdentity0();

    // parse variableTerm as amplitude * periodicFunction(innerArg)
    IExpr amplitude = F.C1;
    IExpr periodicFunction = variableTerm;
    if (variableTerm.isTimes()) {
      IAST times = (IAST) variableTerm;
      IASTAppendable constParts = F.TimesAlloc(times.size());
      IExpr functionCandidate = F.NIL;
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isFree(variable)) {
          constParts.append(factor);
        } else if (functionCandidate.isNIL()) {
          functionCandidate = factor;
        } else {
          return null;
        }
      }
      amplitude = constParts.oneIdentity1();
      periodicFunction = functionCandidate;
    }

    IExpr head = F.NIL;
    IExpr base = F.NIL;
    IExpr innerArg;
    if (periodicFunction.isPower() && periodicFunction.base().isFree(variable)) {
      // an exponential base^(c1*variable+c0) has the complex logarithm as its inverse, which
      // generates the same kind of periodic C(k) family as the trigonometric functions
      base = periodicFunction.base();
      if (base.isZero() || base.isOne() || base.isMinusOne()) {
        return null;
      }
      innerArg = periodicFunction.exponent();
    } else if (periodicFunction.isAST1() && periodicFunction.head().isBuiltInSymbol()
        && headFilter.test(((IBuiltInSymbol) periodicFunction.head()).ordinal())) {
      head = periodicFunction.head();
      innerArg = periodicFunction.first();
    } else {
      return null;
    }

    // the inner argument must be linear in the variable: c1*variable + c0
    IExpr[] linear = innerArg.linear(variable);
    if (linear == null) {
      return null;
    }
    if (linear[1].isZero()) {
      return null;
    }
    if (head.isPresent() && linear[1].isNegativeResult()
        && InverseFunctionExpander.isPeriodicFunction(((IBuiltInSymbol) head).ordinal())) {
      // Sin(Pi/4-x) as -Sin(x-Pi/4), so that the families are x == x0+2*Pi*C(1)
      EvalEngine engine = EvalEngine.get();
      if (!InverseFunctionExpander.isEvenPeriodicFunction(((IBuiltInSymbol) head).ordinal())) {
        amplitude = engine.evaluate(F.Negate(amplitude));
      }
      return new PeriodicTerm(amplitude, head, base,
          engine.evaluate(F.Expand(F.Negate(linear[0]))), engine.evaluate(F.Negate(linear[1])),
          rest);
    }
    return new PeriodicTerm(amplitude, head, base, linear[0], linear[1], rest);
  }

  /**
   * The inverse branches of an exponential <code>base^u == value</code>:
   * <code>u == (Log(value) + 2*I*Pi*C(k))/Log(base)</code>.
   *
   * @return a {@link S#List} with the single {@link S#ConditionalExpression} branch,
   *         {@link S#False} if the equation has no solution at all, or {@link F#NIL} if it isn't
   *         supported
   */
  private static IExpr expandExponentialInverse(IExpr base, IExpr value, EvalEngine engine) {
    if (value.isZero()) {
      // a power of a non zero base is never zero
      return S.False;
    }
    IAST cN = F.C(engine.incConstantCounter());
    try {
      IExpr logValue = F.Plus(F.Log(value), F.Times(F.C2, F.CI, S.Pi, cN));
      IExpr inverse = base.isE() ? logValue : F.Divide(logValue, F.Log(base));
      return F.List(F.ConditionalExpression(engine.evaluate(inverse), F.Element(cN, S.Integers)));
    } finally {
      engine.decConstantCounter();
    }
  }

  /**
   * Reduce a single periodic/transcendental equation like <code>Sin(a*x)+b==0</code> to its
   * complete solution set using integer constants <code>C(k)</code>, e.g.
   * <code>(a==0&amp;&amp;b==0)||(C(1)&#8712;Integers&amp;&amp;a!=0&amp;&amp;(x==(-ArcSin(b)+2*Pi*C(1))/a||x==(Pi+ArcSin(b)+2*Pi*C(1))/a))</code>.
   *
   * <p>
   * The equation must consist of a single variable-dependent term
   * <code>amplitude*periodicFunction(c1*variable+c0)</code> where <code>amplitude</code>,
   * <code>c0</code> and <code>c1</code> are free of <code>variable</code>. A generalized parametric
   * case analysis is generated whenever the leading coefficient <code>c1</code> can vanish
   * symbolically.
   *
   * <p>
   * Over the {@link S#Reals} only the real members of the complex solution set are kept: a family
   * with a real period is dropped if its offset isn't real (<code>Sin(x)==2</code> has none), and a
   * family with an imaginary period contributes only its <code>C(k)==0</code> member if that one is
   * real (<code>Sinh(x)==1</code> has the single real solution <code>ArcSinh(1)</code>).
   *
   * @param equation an {@link S#Equal} equation
   * @param variable the variable to solve for
   * @param domain the reduction domain ({@link S#Reals} or {@link S#Complexes})
   * @param engine the evaluation engine
   * @return the reduced expression or {@link F#NIL} if the equation isn't a supported single
   *         periodic-function equation
   */
  /**
   * <code>Sin(A) == Sin(B)</code> or <code>Cos(A) == Cos(B)</code> with <code>A</code>,
   * <code>B</code> linear in the variable, as a family of solutions in <code>C(k)</code>.
   *
   * @return <code>F.NIL</code> if <code>f</code> isn't such a difference
   */
  private static IExpr reduceEqualSinCos(IExpr f, IExpr variable, EvalEngine engine) {
    TrigEqualFamilies families = TrigEqualFamilies.of(f, variable, engine);
    if (families == null) {
      return F.NIL;
    }
    if (families.everyValue) {
      return S.True;
    }
    if (families.roots.isEmpty()) {
      return S.False;
    }
    IASTAppendable roots = F.OrAlloc(families.roots.size());
    for (IExpr root : families.roots) {
      roots.append(F.Equal(variable, root));
    }
    return engine.evaluate(
        F.And(F.Element(families.parameter, S.Integers), roots.oneIdentity0()));
  }

  private static IExpr reducePeriodicEquation(IAST equation, IExpr variable, ISymbol domain,
      EvalEngine engine) {
    IExpr f = engine.evaluate(F.Subtract(equation.arg1(), equation.arg2()));
    // a*Sin(u)+b*Cos(u) is one Sin(), so that the equation has a single periodic term
    f = combineLinearSinCos(f, variable, engine).orElse(f);
    IExpr equalSinCos = reduceEqualSinCos(f, variable, engine);
    if (equalSinCos.isPresent()) {
      return equalSinCos;
    }
    PeriodicTerm term =
        parsePeriodicTerm(f, variable, InverseFunctionExpander::isPeriodicFunction);
    if (term == null) {
      return F.NIL;
    }
    final IExpr c0 = term.c0;
    final IExpr c1 = term.c1;

    // periodicFunction(innerArg) == -rest/amplitude
    IExpr rhsValue = engine.evaluate(F.Divide(F.Negate(term.rest), term.amplitude));
    if (term.isPower() && rhsValue.isZero()) {
      // a power of a non zero base is never zero
      return S.False;
    }
    IAST branchList = periodicBranchList(term, rhsValue, engine);
    if (branchList == null) {
      return F.NIL;
    }
    if (branchList.isAST0()) {
      return S.False;
    }

    final boolean realDomain = domain == S.Reals;
    // a value with parameters: which families are real is decided at sample values of the range
    // in which the function takes real values, and that range becomes a condition of the result
    IExpr rangeCondition = S.True;
    List<IAST> sampleLists = null;
    if (realDomain && !rhsValue.isNumericFunction(true)) {
      RealRange range = realRange(term, rhsValue, engine);
      if (range == null) {
        return F.NIL;
      }
      rangeCondition = range.condition;
      sampleLists = new ArrayList<IAST>(range.samples.length);
      for (IExpr sample : range.samples) {
        IAST sampleList = periodicBranchList(term, sample, engine);
        if (sampleList == null || sampleList.size() != branchList.size()) {
          return F.NIL;
        }
        sampleLists.add(sampleList);
      }
    }
    if (!realDomain && !rhsValue.isNumericFunction(true)) {
      rangeCondition = takenValueCondition(term, rhsValue, engine);
    }
    Set<IExpr> integerConditions = new LinkedHashSet<IExpr>();
    IASTAppendable orEqualities = F.OrAlloc(branchList.size());
    for (int i = 1; i < branchList.size(); i++) {
      IExpr branch = branchList.get(i);
      if (!branch.isConditionalExpression()) {
        return F.NIL;
      }
      IExpr value = branch.first();
      IExpr condition = branch.second();
      Set<IExpr> branchConditions = new LinkedHashSet<IExpr>();
      if (!collectIntegerConditions(condition, branchConditions)) {
        // not a periodic (C(k) integer) branch
        return F.NIL;
      }
      if (sampleLists != null) {
        Long index = sampleMemberIndex(sampleLists, i, engine);
        if (index == null) {
          return F.NIL;
        }
        if (index == NO_REAL_MEMBER) {
          continue;
        }
        if (index == WHOLE_FAMILY) {
          integerConditions.addAll(branchConditions);
        } else {
          if (branchConditions.size() != 1) {
            return F.NIL;
          }
          value = engine.evaluate(
              F.subst(value, branchConditions.iterator().next().first(), F.ZZ(index)));
        }
        IExpr root = engine.evaluate(F.Divide(F.Subtract(value, c0), c1));
        if (c1.isNumber() && !c1.isOne()) {
          root = engine.evaluate(F.Expand(root));
        }
        IExpr equality = F.Equal(variable, root);
        if (!orEqualities.exists(equality::equals)) {
          orEqualities.append(equality);
        }
        continue;
      }
      // solve c1*variable + c0 == value => variable == (value - c0)/c1
      IExpr root = engine.evaluate(F.Divide(F.Subtract(value, c0), c1));
      if (c1.isNumber() && !c1.isOne()) {
        // a numeric coefficient is divided into the offset and the period of the family, so that
        // `(Pi+2*Pi*C(1))/2` reads as `Pi/2+Pi*C(1)`; a symbolic one is kept factored out
        root = engine.evaluate(F.Expand(root));
      }
      if (realDomain) {
        IExpr realValue = realFamilyMember(value, branchConditions, engine);
        if (realValue.isNIL()) {
          // the reality of this family cannot be decided - don't guess
          return F.NIL;
        }
        if (realValue.isFalse()) {
          // this family has no real member
          continue;
        }
        if (realValue.equals(value)) {
          // the whole family is real
          integerConditions.addAll(branchConditions);
        } else {
          root = engine.evaluate(F.Divide(F.Subtract(realValue, c0), c1));
        }
        if (isComplexNonReal(root)) {
          // the coefficients of the argument make the (real) family member non-real
          continue;
        }
      } else {
        integerConditions.addAll(branchConditions);
      }
      IExpr equality = F.Equal(variable, root);
      if (!orEqualities.exists(equality::equals)) {
        // two branches may coincide, e.g. the +/-ArcCosh(1) branches of Cosh(x)==1
        orEqualities.append(equality);
      }
    }
    if (orEqualities.isAST0()) {
      // every solution of the equation is non-real
      return realDomain ? degenerateOrFalse(term, variable, c1, engine) : F.NIL;
    }
    if (!realDomain && integerConditions.isEmpty()) {
      return F.NIL;
    }
    IExpr orExpr = orEqualities.isAST1() ? orEqualities.arg1() : orEqualities;

    boolean c1MayBeZero = !engine.evalTrue(F.Unequal(c1, F.C0));

    IASTAppendable genericAnd = F.ast(S.And, integerConditions.size() + 3);
    if (!rangeCondition.isTrue()) {
      genericAnd.append(rangeCondition);
    }
    for (IExpr condition : integerConditions) {
      genericAnd.append(condition);
    }
    if (c1MayBeZero) {
      genericAnd.append(F.Unequal(c1, F.C0));
    }
    genericAnd.append(orExpr);
    IExpr genericPart = genericAnd.isAST1() ? genericAnd.arg1() : genericAnd;

    if (c1MayBeZero) {
      IExpr degeneratePart = degeneratePart(term, c1, engine);
      if (!degeneratePart.isFalse()) {
        return engine.evaluate(F.Or(degeneratePart, genericPart));
      }
    }
    return engine.evaluate(genericPart);
  }

  /**
   * The condition for a <code>value</code> with parameters which the function takes for a complex
   * argument: a power, <code>Sec</code> or <code>Csc</code> is never <code>0</code>,
   * <code>Tan</code> is never <code>I</code> or <code>-I</code>, <code>Tanh</code> never
   * <code>1</code> or <code>-1</code>.
   */
  private static IExpr takenValueCondition(PeriodicTerm term, IExpr value, EvalEngine engine) {
    IExpr nonzero = value;
    IAST excluded = F.list(F.C0);
    if (!term.isPower()) {
      switch (((IBuiltInSymbol) term.head).ordinal()) {
        case ID.Csc:
        case ID.Sec:
        case ID.Csch:
        case ID.Sech:
          break;
        case ID.Tan:
        case ID.Cot:
          nonzero = F.Plus(F.C1, F.Sqr(value));
          excluded = F.list(F.CI, F.CNI);
          break;
        case ID.Tanh:
        case ID.Coth:
          nonzero = F.Plus(F.CN1, F.Sqr(value));
          excluded = F.list(F.C1, F.CN1);
          break;
        default:
          return S.True;
      }
    }
    return isNeverForIntegers(value, excluded, engine) ? S.True
        : engine.evaluate(F.Unequal(nonzero, F.C0));
  }

  /**
   * Whether a <code>value</code> which is linear in one constant <code>C(k)</code>, a member of the
   * family of another unknown like <code>Log(3)+2*I*Pi*C(1)</code>, is none of the
   * <code>excluded</code> numbers for any integer. A constant of the problem isn't an integer.
   */
  private static boolean isNeverForIntegers(IExpr value, IAST excluded, EvalEngine engine) {
    final Set<IExpr> constants = new LinkedHashSet<IExpr>();
    value.has(x -> {
      if (isConstant(x)) {
        constants.add(x);
      }
      return false;
    }, false);
    if (constants.size() != 1
        || !GeneratedConstants.isGenerated(constants.iterator().next())) {
      return false;
    }
    final IExpr[] linear = value.linear(constants.iterator().next());
    if (linear == null || linear[1].isZero() || !linear[0].isNumericFunction(true)
        || !linear[1].isNumericFunction(true)) {
      return false;
    }
    return excluded.forAll(x -> {
      final IExpr k = engine.evalN(F.Divide(F.Subtract(x, linear[0]), linear[1]));
      final IExpr distance =
          k.isNumber() ? engine.evalN(F.Abs(F.Subtract(k, F.Round(k)))) : F.NIL;
      return distance.isReal() && distance.evalf() > Config.SPECIAL_FUNCTIONS_TOLERANCE;
    });
  }

  /**
   * The inverse branches of <code>term == value</code> as a list of
   * {@link S#ConditionalExpression}s, the principal branch first. A function which never takes
   * <code>value</code> gives an empty list.
   *
   * @return <code>null</code> if the function isn't supported
   */
  private static IAST periodicBranchList(PeriodicTerm term, IExpr value, EvalEngine engine) {
    IExpr branches = term.isPower() //
        ? expandExponentialInverse(term.base, value, engine)
        : InverseFunctionExpander.expandPeriodicInverse((IBuiltInSymbol) term.head, value);
    if (branches.isNIL() || branches.isFalse()) {
      return branches.isFalse() ? F.CEmptyList : null;
    }
    IAST branchList = branches.isList() ? (IAST) branches : F.List(branches);
    if (!term.isPower()) {
      // the function never takes this value: Coth(x) == -1 gives ArcCoth(-1) == -Infinity
      branchList = branchList.select(branch -> InverseFunctionExpander.isFiniteValue(
          engine.evaluate(branch.isConditionalExpression() ? branch.first() : branch)));
    }
    // Reduce lists the principal inverse branch first (e.g. ArcSin before
    // Pi-ArcSin). Symja's shared expander lists the Pi-shifted branch first for these functions,
    // so reverse the two branches here (Solve keeps the expander's original order).
    if (branchList.argSize() == 2 && !term.isPower()
        && isPiShiftedFirstFunction(((IBuiltInSymbol) term.head).ordinal())) {
      branchList = F.List(branchList.arg2(), branchList.arg1());
    }
    return branchList;
  }

  /** The values a function takes for a real argument, and sample values inside them. */
  private static final class RealRange {
    final IExpr condition;
    /** one sample on each side of a range which consists of two parts */
    final IExpr[] samples;

    RealRange(IExpr condition, IExpr... samples) {
      this.condition = condition;
      this.samples = samples;
    }
  }

  /**
   * The condition for <code>value</code> under which <code>term == value</code> has a real
   * solution, e.g. <code>-1&lt;=value&lt;=1</code> for <code>Sin</code>.
   *
   * @return <code>null</code> if the range of the function isn't known
   */
  private static RealRange realRange(PeriodicTerm term, IExpr value, EvalEngine engine) {
    final IExpr inside = F.QQ(3, 7);
    final IExpr outside = F.QQ(7, 3);
    if (term.isPower()) {
      // a positive base to a real power takes every positive value
      if (!engine.evalTrue(F.Greater(term.base, F.C0))) {
        return null;
      }
      return new RealRange(rangeCondition(F.Greater(value, F.C0), engine), outside);
    }
    switch (((IBuiltInSymbol) term.head).ordinal()) {
      case ID.Sin:
      case ID.Cos:
        return new RealRange(
            rangeCondition(F.And(F.LessEqual(F.CN1, value), F.LessEqual(value, F.C1)), engine),
            inside);
      case ID.Tan:
      case ID.Cot:
      case ID.Sinh:
        return new RealRange(S.True, inside);
      case ID.Sec:
      case ID.Csc:
        return new RealRange(
            rangeCondition(F.Or(F.LessEqual(value, F.CN1), F.GreaterEqual(value, F.C1)), engine),
            outside, F.Negate(outside));
      case ID.Cosh:
        return new RealRange(rangeCondition(F.GreaterEqual(value, F.C1), engine), outside);
      case ID.Tanh:
        return new RealRange(
            rangeCondition(F.And(F.Less(F.CN1, value), F.Less(value, F.C1)), engine), inside);
      case ID.Coth:
        return new RealRange(
            rangeCondition(F.Or(F.Less(value, F.CN1), F.Greater(value, F.C1)), engine), outside,
            F.Negate(outside));
      case ID.Sech:
        return new RealRange(
            rangeCondition(F.And(F.Less(F.C0, value), F.LessEqual(value, F.C1)), engine), inside);
      case ID.Csch:
        return new RealRange(rangeCondition(F.Unequal(value, F.C0), engine), outside,
            F.Negate(outside));
      default:
        return null;
    }
  }

  /**
   * The range condition of {@link #realRange(PeriodicTerm, IExpr, EvalEngine)} in the reduced form
   * of its single parameter, e.g. <code>a&gt;0</code> for <code>1/a&gt;0</code>.
   */
  private static IExpr rangeCondition(IExpr condition, EvalEngine engine) {
    IExpr evaluated = engine.evaluate(condition);
    IAST parameters = VariablesSet.getVariables(evaluated);
    if (parameters.argSize() == 1) {
      try {
        IExpr reduced = engine.evalQuiet(F.Reduce(evaluated, parameters.arg1(), S.Reals));
        if (reduced.isFree(S.Reduce)) {
          return reduced;
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
    }
    return evaluated;
  }

  /** {@link #sampleMemberIndex(List, int, EvalEngine)}: the whole family is real */
  private static final long WHOLE_FAMILY = Long.MIN_VALUE;

  /** {@link #sampleMemberIndex(List, int, EvalEngine)}: no member of the family is real */
  private static final long NO_REAL_MEMBER = Long.MAX_VALUE;

  /**
   * Which members of the family number <code>i</code> are real, decided at every sample value.
   *
   * @return {@link #WHOLE_FAMILY}, {@link #NO_REAL_MEMBER}, the integer of the single real member,
   *         or <code>null</code> if it cannot be decided or the samples disagree
   */
  private static Long sampleMemberIndex(List<IAST> sampleLists, int i, EvalEngine engine) {
    Long result = null;
    for (IAST sampleList : sampleLists) {
      IExpr branch = sampleList.get(i);
      if (!branch.isConditionalExpression()) {
        return null;
      }
      Set<IExpr> conditions = new LinkedHashSet<IExpr>();
      if (!collectIntegerConditions(branch.second(), conditions)) {
        return null;
      }
      Long index = realMemberIndex(branch.first(), conditions, engine);
      if (index == null || (result != null && !result.equals(index))) {
        return null;
      }
      result = index;
    }
    return result;
  }

  /**
   * Like {@link #realFamilyMember(IExpr, Set, EvalEngine)} for a numeric family, but answers the
   * integer of the real member instead of the member.
   *
   * @return {@link #WHOLE_FAMILY}, {@link #NO_REAL_MEMBER}, the integer of the single real member,
   *         or <code>null</code> if it cannot be decided
   */
  private static Long realMemberIndex(IExpr value, Set<IExpr> branchConditions,
      EvalEngine engine) {
    if (branchConditions.isEmpty()) {
      return isComplexNonReal(value) ? NO_REAL_MEMBER : WHOLE_FAMILY;
    }
    if (branchConditions.size() != 1) {
      return null;
    }
    IExpr parameter = branchConditions.iterator().next().first();
    IExpr[] linear = engine.evaluate(F.Expand(value)).linear(parameter);
    if (linear == null) {
      return null;
    }
    double periodImaginary = imaginaryPart(linear[1]);
    double offsetImaginary = imaginaryPart(linear[0]);
    if (Double.isNaN(periodImaginary) || Double.isNaN(offsetImaginary)) {
      return null;
    }
    if (periodImaginary == 0.0) {
      return Math.abs(offsetImaginary) > 1.0e-12 ? NO_REAL_MEMBER : WHOLE_FAMILY;
    }
    double k = -offsetImaginary / periodImaginary;
    long rounded = Math.round(k);
    if (Math.abs(k - rounded) > 1.0e-8) {
      return NO_REAL_MEMBER;
    }
    IExpr member = engine.evaluate(F.subst(value, parameter, F.ZZ(rounded)));
    return isComplexNonReal(member) ? NO_REAL_MEMBER : rounded;
  }

  /**
   * Keep the real members of the solution family <code>value</code>, which contains the integer
   * parameters of <code>branchConditions</code>.
   *
   * <ul>
   * <li>a real period and a real offset describe a family of real solutions - the family is
   * returned unchanged</li>
   * <li>a real period and a non-real offset means the family has no real member at all</li>
   * <li>a non-real period leaves at most one real member, the one whose imaginary part cancels</li>
   * </ul>
   *
   * @param value the value of one solution branch, linear in the integer parameters
   * @param branchConditions the {@code Element(C(k), Integers)} conditions of the branch
   * @return the real member (or the unchanged family), {@link S#False} if the family has no real
   *         member, or {@link F#NIL} if the reality of the family cannot be decided
   */
  private static IExpr realFamilyMember(IExpr value, Set<IExpr> branchConditions,
      EvalEngine engine) {
    if (branchConditions.isEmpty()) {
      return realOrFalse(value);
    }
    if (branchConditions.size() != 1) {
      // more than one integer parameter isn't analyzed
      return F.NIL;
    }
    IExpr parameter = branchConditions.iterator().next().first();
    IExpr[] linear = value.linear(parameter);
    if (linear == null) {
      // a quotient like `(Log(8)+2*I*Pi*C(1))/Log(2)` only reads as linear when it is expanded
      linear = engine.evaluate(F.Expand(value)).linear(parameter);
      if (linear == null) {
        return F.NIL;
      }
    }
    IExpr offset = linear[0];
    IExpr period = linear[1];
    double periodImaginary = imaginaryPart(period);
    if (Double.isNaN(periodImaginary)) {
      return F.NIL;
    }
    if (periodImaginary == 0.0) {
      // a real period keeps the whole family iff its offset is real
      return realOrFalse(offset).isFalse() ? S.False : value;
    }
    // a non-real period: `offset + k*period` is real for at most one integer k
    double offsetImaginary = imaginaryPart(offset);
    if (Double.isNaN(offsetImaginary)) {
      return F.NIL;
    }
    double k = -offsetImaginary / periodImaginary;
    long rounded = Math.round(k);
    if (Math.abs(k - rounded) > 1.0e-8) {
      return S.False;
    }
    IExpr member = engine.evaluate(F.subst(value, parameter, F.ZZ(rounded)));
    return realOrFalse(rationalMember(member, engine));
  }

  /**
   * The rational number which a member like <code>(2*I*Pi+Log(9))/(I*Pi+Log(3))</code> of a family
   * with a non-real period is equal to, or the member itself.
   */
  private static IExpr rationalMember(IExpr member, EvalEngine engine) {
    IExpr rational = SolveUtils.exactRational(member, engine);
    return rational.isPresent() ? rational : member;
  }

  /**
   * @return <code>expr</code> if it isn't a non-real complex number, {@link S#False} otherwise
   */
  private static IExpr realOrFalse(IExpr expr) {
    return isComplexNonReal(expr) ? S.False : expr;
  }

  /**
   * The imaginary part of the numerical value of <code>expr</code>.
   *
   * @return {@link Double#NaN} if <code>expr</code> cannot be evaluated numerically
   */
  private static double imaginaryPart(IExpr expr) {
    try {
      Complex c = expr.evalfc();
      return c == null ? Double.NaN : c.getImaginary();
    } catch (RuntimeException rex) {
      return Double.NaN;
    }
  }

  /**
   * The degenerate case <code>c1==0</code> of a periodic equation, in which the argument of the
   * periodic function collapses to the constant <code>c0</code>.
   *
   * @return {@link S#False} if the collapsed equation has no solution
   */
  private static IExpr degeneratePart(PeriodicTerm term, IExpr c1, EvalEngine engine) {
    IExpr collapsed = term.isPower() //
        ? F.Power(term.base, term.c0) //
        : F.unaryAST1(term.head, term.c0);
    IExpr degenerateEquation =
        engine.evaluate(F.Equal(F.Plus(F.Times(term.amplitude, collapsed), term.rest), F.C0));
    if (degenerateEquation.isTrue()) {
      return F.Equal(c1, F.C0);
    }
    if (degenerateEquation.isFalse()) {
      return S.False;
    }
    return F.And(F.Equal(c1, F.C0), degenerateEquation);
  }

  /**
   * The result of a periodic equation whose generic case has no solution in the requested domain:
   * only the degenerate case <code>c1==0</code> can still contribute.
   */
  private static IExpr degenerateOrFalse(PeriodicTerm term, IExpr variable, IExpr c1,
      EvalEngine engine) {
    if (!engine.evalTrue(F.Unequal(c1, F.C0))) {
      IExpr degeneratePart = degeneratePart(term, c1, engine);
      if (!degeneratePart.isFalse()) {
        return engine.evaluate(degeneratePart);
      }
    }
    return S.False;
  }

  /** Maximum number of cases which a {@link S#Piecewise} case split may generate. */
  private static final int MAX_PIECEWISE_CASES = 64;

  /**
   * The heads whose value depends on the region the (real) variable lies in, so that a relation
   * which contains them is reduced by a case split.
   *
   * @param expr the expression to test
   * @param variable the variable of the reduction
   */
  private static boolean containsPiecewiseFunction(IExpr expr, IExpr variable) {
    if (!expr.isAST() || expr.isFree(variable, true)) {
      return false;
    }
    if (isPiecewiseHead(expr)) {
      return true;
    }
    IAST ast = (IAST) expr;
    for (int i = 1; i < ast.size(); i++) {
      if (containsPiecewiseFunction(ast.get(i), variable)) {
        return true;
      }
    }
    return false;
  }

  /**
   * The innermost {@link S#Piecewise} sub-expression of the expression, or {@link F#NIL} if it
   * contains none. The innermost one is split first, so that the conditions of the branches of an
   * outer {@link S#Piecewise} are free of {@link S#Piecewise} when it is split in turn.
   */
  private static IExpr findPiecewise(IExpr expr) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    for (int i = 1; i < ast.size(); i++) {
      IExpr found = findPiecewise(ast.get(i));
      if (found.isPresent()) {
        return found;
      }
    }
    return expr.isPiecewise() != null ? expr : F.NIL;
  }

  /**
   * Rewrite a relation whose sides are {@link S#Piecewise} expressions into the disjunction of its
   * cases: <code>Piecewise({{v,c}}, d) REL r</code> becomes
   * <code>(c &amp;&amp; v REL r) || (!c &amp;&amp; d REL r)</code>. The cases of a
   * {@link S#Piecewise} are tested in order, so the condition of a case excludes the conditions of
   * the cases before it.
   *
   * @param relation the relation to split
   * @param engine the evaluation engine
   * @param budget the remaining number of cases; the split declines when it is exhausted
   * @return the disjunction of the cases or {@link F#NIL} if the relation contains no
   *         {@link S#Piecewise} or the budget is exhausted
   */
  private static IExpr splitPiecewiseRelation(IExpr relation, EvalEngine engine, int[] budget) {
    IExpr piecewise = findPiecewise(relation);
    if (piecewise.isNIL()) {
      return F.NIL;
    }
    IAST piecewiseAST = (IAST) piecewise;
    IAST rows = (IAST) piecewiseAST.arg1();
    IExpr defaultValue = piecewiseAST.isAST2() ? piecewiseAST.arg2() : F.C0;
    budget[0] -= rows.argSize();
    if (budget[0] < 0) {
      return F.NIL;
    }
    IASTAppendable orResult = F.OrAlloc(rows.size());
    IASTAppendable negations = F.ast(S.And, rows.size());
    for (int i = 1; i < rows.size(); i++) {
      IAST row = (IAST) rows.get(i);
      IExpr condition = row.arg2();
      IExpr caseRelation = F.subst(relation, piecewise, row.arg1());
      IExpr split = splitPiecewiseRelation(caseRelation, engine, budget);
      if (split.isNIL() && !findPiecewise(caseRelation).isNIL()) {
        return F.NIL;
      }
      IASTAppendable caseAnd = F.ast(S.And, negations.size() + 2);
      caseAnd.appendArgs(negations);
      caseAnd.append(condition);
      caseAnd.append(split.orElse(caseRelation));
      orResult.append(caseAnd);
      negations.append(engine.evaluate(F.Not(condition)));
    }
    IExpr defaultRelation = F.subst(relation, piecewise, defaultValue);
    IExpr defaultSplit = splitPiecewiseRelation(defaultRelation, engine, budget);
    if (defaultSplit.isNIL() && !findPiecewise(defaultRelation).isNIL()) {
      return F.NIL;
    }
    IASTAppendable defaultAnd = F.ast(S.And, negations.size() + 1);
    defaultAnd.appendArgs(negations);
    defaultAnd.append(defaultSplit.orElse(defaultRelation));
    orResult.append(defaultAnd);
    return orResult;
  }

  /**
   * Rewrite a condition which contains a piecewise defined function of the (real) variable - like
   * {@link S#Abs}, {@link S#Max} or {@link S#UnitStep} - into the disjunction of its cases, so that
   * every case is a relation which the standard reduction can solve. For example
   * <code>Abs(x)==1</code> becomes <code>(x&lt;0&amp;&amp;-x==1)||(x&gt;=0&amp;&amp;x==1)</code>.
   *
   * @param expr the condition of the reduction
   * @param variable the (single, real) variable
   * @param engine the evaluation engine
   * @return the case analysis or {@link F#NIL} if the condition contains no piecewise defined
   *         function of the variable, or if the split doesn't apply
   */
  private static IExpr piecewiseCaseSplit(IExpr expr, IExpr variable, EvalEngine engine) {
    if (!containsPiecewiseFunction(expr, variable)) {
      return F.NIL;
    }
    if (new VariablesSet(expr).size() != 1) {
      // the case conditions of the branches would constrain the other variables too
      return F.NIL;
    }
    int[] budget = new int[] {MAX_PIECEWISE_CASES};
    IExpr result = piecewiseCaseSplitRecursive(expr, variable, engine, budget);
    if (result.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(result);
  }

  /** Apply the piecewise case split to every relation of a boolean combination. */
  private static IExpr piecewiseCaseSplitRecursive(IExpr expr, IExpr variable, EvalEngine engine,
      int[] budget) {
    if (expr.isAnd() || expr.isOr() || expr.isNot() || expr.isList()) {
      IAST booleanAST = (IAST) expr;
      IASTMutable result = F.NIL;
      for (int i = 1; i < booleanAST.size(); i++) {
        IExpr split = piecewiseCaseSplitRecursive(booleanAST.get(i), variable, engine, budget);
        if (split.isPresent()) {
          if (result.isNIL()) {
            result = booleanAST.copy();
          }
          result.set(i, split);
        }
      }
      return result;
    }
    if (!expr.isRelational() || expr.isFree(variable, true)) {
      return F.NIL;
    }
    IAST relation = (IAST) expr;
    IASTMutable expanded = F.NIL;
    for (int i = 1; i < relation.size(); i++) {
      IExpr side = expandPiecewiseFunctions(relation.get(i), variable, engine);
      if (side.isNIL()) {
        continue;
      }
      if (expanded.isNIL()) {
        expanded = relation.copy();
      }
      expanded.set(i, side);
    }
    if (expanded.isNIL()) {
      return F.NIL;
    }
    return splitPiecewiseRelation(expanded, engine, budget);
  }

  /**
   * Rewrite every piecewise defined function of the variable into the {@link S#Piecewise} form of
   * its branches, innermost first, so that a function which doesn't distribute over
   * {@link S#Piecewise} (like <code>Sqrt</code>) keeps the {@link S#Piecewise} as its argument.
   *
   * @param expr the expression to rewrite
   * @param variable the (real) variable of the reduction
   * @param engine the evaluation engine
   * @return the rewritten expression or {@link F#NIL} if it contains no piecewise defined function
   *         of the variable
   */
  private static IExpr expandPiecewiseFunctions(IExpr expr, IExpr variable, EvalEngine engine) {
    if (!expr.isAST() || expr.isFree(variable, true)) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    IASTMutable rewritten = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      IExpr argument = expandPiecewiseFunctions(ast.get(i), variable, engine);
      if (argument.isPresent()) {
        if (rewritten.isNIL()) {
          rewritten = ast.copy();
        }
        rewritten.set(i, argument);
      }
    }
    IExpr current = rewritten.orElse(expr);
    if (isPiecewiseHead(current)) {
      IExpr piecewise = engine.evalQuiet(F.binaryAST2(S.PiecewiseExpand, current, S.Reals));
      if (piecewise.isPresent() && piecewise.isPiecewise() != null) {
        return piecewise;
      }
    }
    return rewritten;
  }

  /** Test whether the head of the expression defines its value branch by branch. */
  private static boolean isPiecewiseHead(IExpr expr) {
    if (!expr.isAST()) {
      return false;
    }
    switch (expr.headID()) {
      case ID.Abs:
      case ID.Boole:
      case ID.Clip:
      case ID.If:
      case ID.Max:
      case ID.Min:
      case ID.Piecewise:
      case ID.Ramp:
      case ID.RealAbs:
      case ID.RealSign:
      case ID.Sign:
      case ID.UnitBox:
      case ID.UnitStep:
      case ID.Unitize:
      case ID.Which:
        return true;
      default:
        return false;
    }
  }

  /**
   * Convert a boolean combination of already solved relations <code>variable OP value</code> into
   * the {@link S#IntervalData} set it describes.
   *
   * @param expr the (rewritten) condition
   * @param variable the reduced variable
   * @return the interval set or {@link F#NIL} if <code>expr</code> isn't such a combination
   */
  private static IAST solvedFormToIntervals(IExpr expr, IExpr variable) {
    if (expr.isTrue()) {
      return IntervalDataSym.reals();
    }
    if (expr.isFalse()) {
      return F.IntervalData();
    }
    if (expr.isAnd() || expr.isOr()) {
      final boolean isAnd = expr.isAnd();
      IAST booleanAST = (IAST) expr;
      IAST result = isAnd ? IntervalDataSym.reals() : F.IntervalData();
      for (int i = 1; i < booleanAST.size(); i++) {
        IAST part = solvedFormToIntervals(booleanAST.get(i), variable);
        if (part.isNIL()) {
          return F.NIL;
        }
        result = isAnd //
            ? IntervalDataSym.intersection(result, part, EvalEngine.get()) //
            : IntervalDataSym.union(result, part, EvalEngine.get());
        if (result.isNIL()) {
          return F.NIL;
        }
      }
      return result;
    }
    if (expr.isAST(S.Element, 3) && expr.first().equals(variable) && expr.second() == S.Reals) {
      return IntervalDataSym.reals();
    }
    if (expr.isRelational() && !expr.isFree(variable, true)) {
      IAST relation = (IAST) expr;
      for (int i = 1; i < relation.size(); i++) {
        IExpr arg = relation.get(i);
        if (arg.equals(variable) || arg.isBuiltInSymbol()) {
          continue;
        }
        if (!arg.isFree(variable, true)) {
          // the relation isn't solved for the variable
          return F.NIL;
        }
        if (!arg.isRealResult() && isComplexNonReal(arg)) {
          // a complex value cannot be represented in a real interval set
          return F.NIL;
        }
      }
      return IntervalDataSym.relationToIntervalSet(relation, variable);
    }
    return F.NIL;
  }

  /** Test whether <code>f</code> vanishes at <code>variable == value</code>. */
  private static boolean valueSolvesEquation(IExpr f, IExpr variable, IExpr value,
      EvalEngine engine) {
    IExpr substituted = engine.evalQuiet(F.subst(f, variable, value));
    if (substituted.isZero()) {
      return true;
    }
    IExpr simplified = engine.evalQuiet(F.PossibleZeroQ(substituted));
    if (simplified.isTrue()) {
      return true;
    }
    if (simplified.isFalse()) {
      return false;
    }
    try {
      org.hipparchus.complex.Complex numeric = substituted.evalfc();
      return numeric != null && numeric.norm() < 1.0e-8;
    } catch (RuntimeException rex) {
      return false;
    }
  }

  /**
   * The equation of the poles of a circular or hyperbolic function of a linear argument.
   *
   * @return <code>False</code> if it has no pole, {@link F#NIL} for another function
   */
  private static @AllowNIL IExpr poleEquation(PeriodicTerm term, IExpr variable) {
    if (isPoleFreeTrigFunction(term.head)) {
      return S.False;
    }
    final IExpr argument = F.Plus(F.Times(term.c1, variable), term.c0);
    if (term.head == S.Tan || term.head == S.Sec) {
      return F.Equal(F.Cos(argument), F.C0);
    }
    if (term.head == S.Cot || term.head == S.Csc) {
      return F.Equal(F.Sin(argument), F.C0);
    }
    return F.NIL;
  }

  /**
   * Test whether the given function head has no poles, so that the sign of
   * <code>head(u) REL c</code> only changes where the two sides are equal.
   *
   * @param head the head of the periodic function
   */
  private static boolean isPoleFreeTrigFunction(IExpr head) {
    if (!head.isBuiltInSymbol()) {
      return false;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.Cos:
      case ID.Cosh:
      case ID.Sech:
      case ID.Sin:
      case ID.Sinh:
      case ID.Tanh:
        return true;
      default:
        return false;
    }
  }

  /**
   * The solution set of a conjunction which bounds the reduced variable, as an interval set.
   *
   * @param bounds the conjuncts which bound the variable
   * @param variable the reduced variable
   * @param options the options of this {@code Reduce} call
   * @param engine the evaluation engine
   * @return the interval set or {@link F#NIL} if one of the bounds isn't a real relation of the
   *         variable
   */
  private static IAST boundsToIntervals(IAST bounds, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    IAST window = IntervalDataSym.reals();
    for (int i = 1; i < bounds.size(); i++) {
      IAST interval = realAtomToIntervals(bounds.get(i), variable, options, engine);
      if (interval.isNIL()) {
        return F.NIL;
      }
      window = IntervalDataSym.intersection(window, interval, engine);
      if (window.isNIL()) {
        return F.NIL;
      }
    }
    return window;
  }

  /**
   * Split the periodic solution family which {@code reducePeriodicEquation} returns into its
   * <code>Element(C(k), Integers)</code> conditions and the values of its branches.
   *
   * @param family the reduced periodic equation
   * @param variable the reduced variable
   * @param conditions collects the integer domain conditions of the family
   * @param values collects the value of every branch
   * @return <code>false</code> if the family doesn't have this shape
   */
  private static boolean splitPeriodicFamily(IExpr family, IExpr variable,
      IASTAppendable conditions, IASTAppendable values) {
    return splitPeriodicFamily(family, variable, conditions, values, null);
  }

  /**
   * Like {@link #splitPeriodicFamily(IExpr, IExpr, IASTAppendable, IASTAppendable)}, and collect
   * the conditions of the parameters into <code>parameterConditions</code>.
   *
   * @param parameterConditions <code>null</code> if a family with parameter conditions isn't
   *        accepted
   */
  private static boolean splitPeriodicFamily(IExpr family, IExpr variable,
      IASTAppendable conditions, IASTAppendable values, IASTAppendable parameterConditions) {
    if (family.isOr() && family.first().isAnd()) {
      // a disjunction of families, e.g. the two families of `Sin(x)^2==1/4`
      IAST or = (IAST) family;
      for (int i = 1; i < or.size(); i++) {
        if (!splitPeriodicFamily(or.get(i), variable, conditions, values, parameterConditions)) {
          return false;
        }
      }
      return values.argSize() > 0;
    }
    IExpr roots = family;
    if (family.isAnd()) {
      IAST and = (IAST) family;
      IExpr rest = F.NIL;
      for (int i = 1; i < and.size(); i++) {
        IExpr arg = and.get(i);
        if (arg.isAST(S.Element, 3) && arg.second() == S.Integers) {
          conditions.append(arg);
        } else if (arg.isFree(variable) && parameterConditions != null) {
          // a condition of the parameters, like `a>=-1` in the family of `Sin(x)==a`
          parameterConditions.append(arg);
        } else if (rest.isNIL()) {
          rest = arg;
        } else {
          return false;
        }
      }
      if (rest.isNIL()) {
        return false;
      }
      roots = rest;
    }
    IAST disjuncts = roots.isOr() ? (IAST) roots : F.list(roots);
    for (int i = 1; i < disjuncts.size(); i++) {
      IExpr disjunct = disjuncts.get(i);
      if (!disjunct.isEqual() || !disjunct.first().equals(variable)) {
        return false;
      }
      values.append(disjunct.second());
    }
    return values.argSize() > 0;
  }

  /**
   * Enumerate the members of the periodic solution family which lie in the given window.
   *
   * @param values the values of the branches of the family
   * @param conditions the <code>Element(C(k), Integers)</code> conditions of the family
   * @param window one bounded sub-interval <code>{min, minType, maxType, max}</code>
   * @param engine the evaluation engine
   * @return the members sorted ascending, or <code>null</code> if the family cannot be enumerated
   */
  private static List<IExpr> periodicMembersInWindow(IAST values, IAST conditions, IAST window,
      EvalEngine engine) {
    IExpr min = window.arg1();
    IExpr max = window.arg4();
    IBuiltInSymbol minType = (IBuiltInSymbol) window.arg2();
    IBuiltInSymbol maxType = (IBuiltInSymbol) window.arg3();
    List<IExpr> exacts = new ArrayList<IExpr>();
    List<Double> numerics = new ArrayList<Double>();
    for (int i = 1; i < values.size(); i++) {
      // the enumeration reads the offset and the period of the family off the value, so a factored
      // form like `(Pi+2*Pi*C(1))/2` has to be expanded into `Pi/2+Pi*C(1)` first
      IExpr value = engine.evaluate(F.Expand(values.get(i)));
      IExpr member = value;
      for (IExpr condition : conditions) {
        member = F.subst(member, condition.first(), F.C0);
      }
      if (!engine.evaluate(member).isNumericFunction(true)) {
        // a family with parameters like `ArcCos(a)+2*Pi*C(1)` cannot be enumerated: finding no
        // member is not the same as having none
        return null;
      }
      IASTAppendable collector = F.ListAlloc(8);
      if (conditions.isAST0()) {
        // a single solution instead of a family
        if (engine.evalTrue(F.And(F.binaryAST2(minType, min, value), //
            F.binaryAST2(maxType, value, max)))) {
          collector.append(value);
        }
      } else {
        IExpr conditionalValue = F.ConditionalExpression(value, //
            conditions.isAST1() ? conditions.arg1() : conditions.setAtCopy(0, S.And));
        if (!SolveUtils.collectConstants(conditionalValue, min, max, minType, maxType, collector,
            engine)) {
          return null;
        }
      }
      for (int k = 1; k < collector.size(); k++) {
        IExpr candidate = engine.evaluate(collector.get(k));
        double d;
        try {
          d = candidate.evalf();
        } catch (RuntimeException rex) {
          return null;
        }
        if (Double.isNaN(d) || Double.isInfinite(d)) {
          return null;
        }
        insertSortedDistinct(exacts, numerics, candidate, d);
      }
      if (exacts.size() > MAX_INTEGER_INTERVAL) {
        return null;
      }
    }
    return exacts;
  }

  /** <code>expr</code> with every integer parameter <code>C(k)</code> of the family set to 0. */
  private static IExpr withoutIntegerParameters(IExpr expr, IAST conditions) {
    for (IExpr condition : conditions) {
      expr = F.subst(expr, condition.first(), F.C0);
    }
    return expr;
  }

  /**
   * The members of a periodic family with a parameter, like <code>-ArcCos(a)+2*Pi*C(1)</code>, in a
   * bounded window, each with the condition on the parameter under which it lies in the window:
   * <code>Cos(x)==a &amp;&amp; 0&lt;x&lt;Pi</code> gives <code>-1&lt;a&lt;1 &amp;&amp;
   * x==ArcCos(a)</code>.
   *
   * <p>
   * The offset of every branch must be a principal inverse of the parameter - its range bounds the
   * integers which can put a member into the window.
   *
   * @return {@link F#NIL} if the family doesn't have this form
   */
  private static IExpr reduceParametricWindow(IAST values, IAST conditions,
      IAST parameterConditions, IAST window, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    IExpr lower = window.arg1();
    IExpr upper = window.arg4();
    IBuiltInSymbol lowerType = (IBuiltInSymbol) window.arg2();
    IBuiltInSymbol upperType = (IBuiltInSymbol) window.arg3();
    if (conditions.argSize() > 1) {
      return F.NIL;
    }
    IAST parameters =
        VariablesSet.getVariables(engine.evaluate(withoutIntegerParameters(values, conditions)));
    if (parameters.argSize() != 1) {
      return F.NIL;
    }
    final IExpr parameter = parameters.arg1();
    IExpr parameterCondition = parameterConditions.isAST0() ? S.True
        : parameterConditions.setAtCopy(0, S.And);
    double lo, hi;
    try {
      lo = lower.evalf();
      hi = upper.evalf();
    } catch (RuntimeException rex) {
      return F.NIL;
    }
    IASTAppendable result = F.ast(S.Or, 4);
    for (int i = 1; i < values.size(); i++) {
      IExpr value = engine.evaluate(F.Expand(values.get(i)));
      IExpr offset = value;
      double period = 0.0;
      IExpr integer = F.NIL;
      if (conditions.argSize() == 1) {
        integer = conditions.arg1().first();
        IExpr[] linear = value.linear(integer);
        if (linear == null) {
          return F.NIL;
        }
        offset = linear[0];
        try {
          period = Math.abs(linear[1].evalf());
        } catch (RuntimeException rex) {
          return F.NIL;
        }
        if (Double.isNaN(period) || period == 0.0) {
          return F.NIL;
        }
      }
      double[] range = principalRange(offset, parameter, engine);
      if (range == null) {
        return F.NIL;
      }
      long kMin = 0;
      long kMax = 0;
      if (integer.isPresent()) {
        kMin = (long) Math.ceil((lo - range[1]) / period - 1.0e-12);
        kMax = (long) Math.floor((hi - range[0]) / period + 1.0e-12);
        if (kMax - kMin > 16) {
          return F.NIL;
        }
      }
      for (long k = kMin; k <= kMax; k++) {
        IExpr member = integer.isPresent()
            ? engine.evaluate(F.subst(value, integer, F.ZZ(k)))
            : value;
        IExpr lowerRelation = engine.evaluate(F.binaryAST2(lowerType, lower, member));
        IExpr upperRelation = engine.evaluate(F.binaryAST2(upperType, member, upper));
        IExpr lowerCondition = parameterRelation(lowerRelation, parameter, options, engine);
        IExpr upperCondition = parameterRelation(upperRelation, parameter, options, engine);
        if (lowerCondition.isNIL() || upperCondition.isNIL()) {
          return F.NIL;
        }
        IExpr condition = reduceRecursive(F.And(parameterCondition, lowerCondition, upperCondition),
            parameter, S.Reals, options, engine);
        if (!condition.isFree(S.Reduce)) {
          return F.NIL;
        }
        if (condition.isFalse()) {
          continue;
        }
        result.append(F.And(condition, F.Equal(variable, member)));
      }
    }
    return engine.evaluate(result);
  }

  /**
   * A relation of the parameter as a condition free of inverse functions, e.g.
   * <code>-1&lt;=a&lt;1</code> for <code>0&lt;ArcCos(a)</code>.
   *
   * @return {@link F#NIL} if the relation cannot be reduced
   */
  private static IExpr parameterRelation(IExpr relation, IExpr parameter, SolveOptions options,
      EvalEngine engine) {
    if (relation.isTrue() || relation.isFalse()) {
      return relation;
    }
    IExpr reduced = reduceMonotoneInequality(relation, parameter, S.Reals, options, engine);
    return reduced.isPresent() && reduced.isFree(S.Reduce) ? reduced : F.NIL;
  }

  /**
   * The values <code>{min, max}</code> which the offset <code>c + s*h(arg)</code> of a periodic
   * family takes, where <code>h</code> is the principal branch of {@link S#ArcSin},
   * {@link S#ArcCos} or {@link S#ArcTan} of an expression of the parameter.
   *
   * @return <code>null</code> if the offset doesn't have this form
   */
  private static double[] principalRange(IExpr offset, IExpr parameter, EvalEngine engine) {
    final IExpr[] inverse = new IExpr[1];
    boolean unique = offset.isFree(x -> {
      if (x.isAST1() && (x.isAST(S.ArcSin, 2) || x.isAST(S.ArcCos, 2) || x.isAST(S.ArcTan, 2))
          && !x.isFree(parameter)) {
        if (inverse[0] != null && !inverse[0].equals(x)) {
          return true;
        }
        inverse[0] = x;
      }
      return false;
    }, false);
    if (!unique || inverse[0] == null) {
      return null;
    }
    IExpr[] linear = offset.linear(inverse[0]);
    if (linear == null || !linear[1].isFree(parameter) || !linear[0].isFree(parameter)) {
      return null;
    }
    double c, s;
    try {
      c = linear[0].evalf();
      s = linear[1].evalf();
    } catch (RuntimeException rex) {
      return null;
    }
    double low = inverse[0].isAST(S.ArcCos, 2) ? 0.0 : -Math.PI / 2;
    double high = inverse[0].isAST(S.ArcCos, 2) ? Math.PI : Math.PI / 2;
    double a = c + s * low;
    double b = c + s * high;
    return new double[] {Math.min(a, b), Math.max(a, b)};
  }

  /**
   * Test if the interval set is a single sub-interval with finite, numerically comparable bounds.
   */
  private static boolean isBoundedWindow(IAST window) {
    return window.isAST1() && isBoundedInterval(window.arg1());
  }

  private static boolean isBoundedInterval(IExpr interval) {
    return interval.argSize() == 4 && isFiniteBound(((IAST) interval).arg1())
        && isFiniteBound(((IAST) interval).arg4());
  }

  /** Test if the interval bound is a finite real value. */
  private static boolean isFiniteBound(IExpr bound) {
    if (bound.isInfinity() || bound.isNegativeInfinity() || bound.isDirectedInfinity()) {
      return false;
    }
    try {
      double d = bound.evalf();
      return !Double.isNaN(d) && !Double.isInfinite(d);
    } catch (RuntimeException rex) {
      return false;
    }
  }

  /**
   * The conjunction with its chained inequalities expanded. <code>And</code> is flat, so evaluating
   * the expansion of a chained inequality flattens it back into a conjunction of binary relations.
   *
   * @return {@link F#NIL} unless the result is an {@link S#And} of binary comparators which all
   *         contain <code>variable</code>
   */
  private static IAST expandedConjunction(IAST conjunction, IExpr variable, EvalEngine engine) {
    IExpr expanded = engine.evaluate(expandComparators(conjunction));
    if (!expanded.isAnd()) {
      return F.NIL;
    }
    IAST and = (IAST) expanded;
    for (int i = 1; i < and.size(); i++) {
      IExpr arg = and.get(i);
      if (!arg.isAST2() || !arg.isComparatorFunction() || arg.isFree(variable, true)) {
        return F.NIL;
      }
    }
    return and;
  }

  /**
   * Reduce a conjunction of one periodic equation and inequalities which bound the variable, e.g.
   * <code>Sin(x)==1/2 &amp;&amp; 0&lt;x&lt;2*Pi</code> to <code>x==Pi/6||x==5/6*Pi</code>.
   *
   * <p>
   * The equation is solved into its periodic families, every family is enumerated over the bounded
   * window, and only the candidates which fulfill the original conjunction exactly are kept. An
   * unbounded window cannot be enumerated - the family is returned beside the bounds instead, which
   * is a sound (if not closed) form.
   *
   * @param conjunction the {@link S#And} of the periodic equation and the bounds
   * @param variable the reduced variable
   * @param options the options of this {@code Reduce} call
   * @param engine the evaluation engine
   * @return the reduced expression or {@link F#NIL} if the conjunction doesn't have this shape
   */
  private static IExpr reducePeriodicRegion(IAST conjunction, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    IAST and = expandedConjunction(conjunction, variable, engine);
    if (and.isNIL()) {
      return F.NIL;
    }
    IExpr equation = F.NIL;
    IASTAppendable bounds = F.ast(S.And, and.argSize());
    for (int i = 1; i < and.size(); i++) {
      IExpr arg = and.get(i);
      IExpr difference = engine.evaluate(F.Subtract(arg.first(), arg.second()));
      if (arg.isEqual() && !difference.isPolynomial(variable)) {
        if (equation.isPresent()) {
          // more than one transcendental equation isn't supported here
          return F.NIL;
        }
        equation = arg;
      } else {
        bounds.append(arg);
      }
    }
    if (equation.isNIL() || bounds.isAST0()) {
      return F.NIL;
    }

    IAST window = boundsToIntervals(bounds, variable, options, engine);
    if (window.isNIL()) {
      return F.NIL;
    }
    if (window.isAST0()) {
      return S.False;
    }
    IExpr family = reducePeriodicEquation((IAST) equation, variable, S.Reals, engine);
    if (family.isNIL()) {
      // the other reductions of a single equation, e.g. a polynomial in one kernel
      family = reduceRecursive(equation, variable, S.Reals, options, engine);
      if (!family.isFree(S.Reduce)) {
        family = F.NIL;
      }
    }
    if (family.isNIL()) {
      return F.NIL;
    }
    if (family.isFalse()) {
      return S.False;
    }
    IASTAppendable conditions = F.ListAlloc(2);
    IASTAppendable values = F.ListAlloc(4);
    IASTAppendable parameterConditions = F.ListAlloc(2);
    if (!splitPeriodicFamily(family, variable, conditions, values, parameterConditions)) {
      return F.NIL;
    }
    if (parameterConditions.argSize() > 0
        || !engine.evaluate(withoutIntegerParameters(values, conditions)).isNumericFunction(true)) {
      if (!isBoundedWindow(window)) {
        return engine.evaluate(F.And(family, IntervalDataSym.intervalToOr(window, variable)));
      }
      return reduceParametricWindow(values, conditions, parameterConditions,
          (IAST) window.arg1(), variable, options, engine);
    }
    List<IExpr> members;
    if (conditions.isAST0()) {
      // the equation has finitely many solutions - every one of them is a candidate
      members = values.asArgsList();
    } else if (window.forAll(interval -> isBoundedInterval(interval))) {
      members = new ArrayList<IExpr>();
      for (IExpr interval : window) {
        final List<IExpr> inInterval =
            periodicMembersInWindow(values, conditions, (IAST) interval, engine);
        if (inInterval == null) {
          return F.NIL;
        }
        members.addAll(inInterval);
      }
    } else {
      // an infinite family cannot be enumerated over an unbounded window - keep it beside the
      // bounds, which is sound although it isn't a closed form
      return engine.evaluate(F.And(family, IntervalDataSym.intervalToOr(window, variable)));
    }
    IASTAppendable result = F.OrAlloc(members.size());
    for (IExpr member : members) {
      IExpr verified = engine.evaluate(F.subst(conjunction, variable, member));
      if (verified.isTrue()) {
        result.append(F.Equal(variable, member));
      } else if (!verified.isFalse()) {
        // the candidate cannot be decided - don't guess
        return F.NIL;
      }
    }
    if (result.isAST0()) {
      return S.False;
    }
    return result.isAST1() ? result.arg1() : result;
  }

  /**
   * Reduce a conjunction of one trigonometric/hyperbolic inequality and inequalities which bound
   * the variable, e.g. <code>Sin(x)&gt;1/2 &amp;&amp; 0&lt;x&lt;2*Pi</code> to
   * <code>x&gt;Pi/6&amp;&amp;x&lt;5/6*Pi</code>.
   *
   * <p>
   * The zeros of <code>lhs-rhs</code> in the bounded window cut it into cells of constant sign;
   * every cell is decided by one sample and every cell boundary by an exact evaluation of the
   * original conjunction. The poles of <code>Tan, Cot, Sec</code> and <code>Csc</code> are cell
   * boundaries too, which aren't solutions.
   *
   * @param conjunction the {@link S#And} of the inequality and the bounds
   * @param variable the reduced variable
   * @param options the options of this {@code Reduce} call
   * @param engine the evaluation engine
   * @return the reduced expression or {@link F#NIL} if the conjunction doesn't have this shape
   */
  private static IExpr reduceTrigInequalityRegion(IAST conjunction, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    IAST and = expandedConjunction(conjunction, variable, engine);
    if (and.isNIL()) {
      return F.NIL;
    }
    IExpr relation = F.NIL;
    IExpr residual = F.NIL;
    IExpr poles = F.NIL;
    IASTAppendable bounds = F.ast(S.And, and.argSize());
    for (int i = 1; i < and.size(); i++) {
      IExpr arg = and.get(i);
      IExpr f = engine.evaluate(F.Subtract(arg.first(), arg.second()));
      PeriodicTerm term =
          parsePeriodicTerm(f, variable, InverseFunctionExpander::isPeriodicFunction);
      if (term != null) {
        if (relation.isPresent() || term.isPower()) {
          return F.NIL;
        }
        poles = poleEquation(term, variable);
        if (poles.isNIL()) {
          return F.NIL;
        }
        relation = arg;
        residual = f;
      } else {
        bounds.append(arg);
      }
    }
    if (relation.isNIL() || relation.isEqual() || bounds.isAST0()) {
      return F.NIL;
    }

    IAST window = boundsToIntervals(bounds, variable, options, engine);
    if (window.isNIL() || !isBoundedWindow(window)) {
      return F.NIL;
    }
    IAST restricted = periodicInequalityIntervals(conjunction, relation, residual, poles, window,
        variable, engine);
    if (restricted.isNIL()) {
      return F.NIL;
    }
    return intervalsToExpr(restricted, variable, engine);
  }

  /**
   * The solutions of a periodic inequality in a bounded window, as {@link S#IntervalData}.
   *
   * @param conjunction the inequality and the bounds of the window, which decide the breakpoints
   * @param relation the inequality
   * @param residual <code>lhs-rhs</code> of the inequality
   * @param poles the equation of the poles of the residual, <code>False</code> without poles
   * @param window the window: one bounded interval
   * @return {@link F#NIL} if a sign or a breakpoint isn't decided
   */
  @AllowNIL
  private static IAST periodicInequalityIntervals(IExpr conjunction, IExpr relation,
      IExpr residual, IExpr poles, IAST window, IExpr variable, EvalEngine engine) {
    IAST windowInterval = (IAST) window.arg1();

    // the zeros of the residual cut the window into cells of constant sign
    IExpr zeros = reducePeriodicEquation(F.Equal(residual, F.C0), variable, S.Reals, engine);
    if (zeros.isNIL()) {
      zeros = reduceSinCosPolynomial(F.Equal(residual, F.C0), variable, S.Reals, engine);
    }
    if (zeros.isNIL() || zeros.isTrue()) {
      return F.NIL;
    }
    List<IExpr> breakPoints = new ArrayList<IExpr>();
    List<Double> breakValues = new ArrayList<Double>();
    if (!zeros.isFalse()) {
      IASTAppendable conditions = F.ListAlloc(2);
      IASTAppendable values = F.ListAlloc(4);
      if (!splitPeriodicFamily(zeros, variable, conditions, values)) {
        return F.NIL;
      }
      // the zeros are collected over the closed window, so that a zero on an edge becomes a
      // breakpoint too
      IAST closedWindow =
          F.List(windowInterval.arg1(), S.LessEqual, S.LessEqual, windowInterval.arg4());
      List<IExpr> members = periodicMembersInWindow(values, conditions, closedWindow, engine);
      if (members == null) {
        return F.NIL;
      }
      for (IExpr member : members) {
        double d;
        try {
          d = member.evalf();
        } catch (RuntimeException rex) {
          return F.NIL;
        }
        insertSortedDistinct(breakPoints, breakValues, member, d);
      }
    }
    List<IExpr> polePoints = List.of();
    if (!poles.isFalse()) {
      IExpr poleFamily = reducePeriodicEquation((IAST) poles, variable, S.Reals, engine);
      IASTAppendable conditions = F.ListAlloc(2);
      IASTAppendable values = F.ListAlloc(4);
      if (poleFamily.isNIL()
          || !splitPeriodicFamily(poleFamily, variable, conditions, values)) {
        return F.NIL;
      }
      polePoints = periodicMembersInWindow(values, conditions,
          F.List(windowInterval.arg1(), S.LessEqual, S.LessEqual, windowInterval.arg4()), engine);
      if (polePoints == null) {
        return F.NIL;
      }
      for (IExpr pole : polePoints) {
        double d = numericValue(pole, engine);
        if (Double.isNaN(d)) {
          return F.NIL;
        }
        insertSortedDistinct(breakPoints, breakValues, pole, d);
      }
    }
    final double[] poleValues =
        polePoints.stream().mapToDouble(pole -> numericValue(pole, engine)).toArray();
    // the edges of the window are breakpoints as well
    double minValue;
    double maxValue;
    try {
      minValue = windowInterval.arg1().evalf();
      maxValue = windowInterval.arg4().evalf();
    } catch (RuntimeException rex) {
      return F.NIL;
    }
    insertSortedDistinct(breakPoints, breakValues, windowInterval.arg1(), minValue);
    insertSortedDistinct(breakPoints, breakValues, windowInterval.arg4(), maxValue);

    final int n = breakPoints.size();
    boolean[] regionInSolution = new boolean[n + 1];
    for (int k = 1; k < n; k++) {
      // only the cells inside the window can contribute
      double sample = (breakValues.get(k - 1).doubleValue() + breakValues.get(k).doubleValue()) / 2;
      int sign = polynomialSignAt(residual, variable, sample, engine);
      if (sign == 0) {
        return F.NIL;
      }
      regionInSolution[k] = relationHolds(relation.headID(), sign);
    }
    boolean[] pointInSolution = new boolean[n];
    for (int k = 0; k < n; k++) {
      final double value = breakValues.get(k).doubleValue();
      if (DoubleStream.of(poleValues).anyMatch(
          pole -> Math.abs(pole - value) <= 1.0e-10 * Math.max(1.0, Math.abs(pole)))) {
        continue;
      }
      IExpr verified = engine.evaluate(F.subst(conjunction, variable, breakPoints.get(k)));
      if (!verified.isTrue() && !verified.isFalse()) {
        return F.NIL;
      }
      pointInSolution[k] = verified.isTrue();
    }
    IAST solution = mergeRegions(breakPoints, regionInSolution, pointInSolution);
    return IntervalDataSym.intersection(solution, window, engine);
  }

  /**
   * Reduce <code>g(p) rel c</code> over the reals, with a strictly increasing <code>g</code> of
   * <code>Log</code>, <code>E^p</code> and <code>ArcTan</code>, and a constant <code>c</code>: the
   * relation <code>p rel g^-1(c)</code> on the domain of <code>g</code>, or a decided relation if
   * <code>c</code> is outside of the range of <code>g</code>.
   *
   * @return {@link F#NIL} if the relation has another form
   */
  @AllowNIL
  private static IExpr reduceMonotoneComposition(IExpr relation, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    if (!relation.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual)
        || relation.argSize() != 2) {
      return F.NIL;
    }
    IExpr g = relation.first();
    IExpr c = relation.second();
    ISymbol head = relation.topHead();
    if (g.isFree(variable)) {
      g = relation.second();
      c = relation.first();
      head = (ISymbol) flippedRelation(head);
    }
    if (!c.isFree(variable) || !c.isRealResult()) {
      return F.NIL;
    }
    boolean greater = head == S.Greater || head == S.GreaterEqual;
    IExpr p;
    if ((g.isLog() && g.argSize() == 1) || g.isAST(S.ArcTan, 2)) {
      p = g.first();
    } else if (g.isExp()) {
      p = g.exponent();
    } else {
      return F.NIL;
    }
    if (p.isFree(variable) || !p.isPolynomial(variable)
        || linearCoefficients(p, variable, engine) != null) {
      // a linear argument is reduced by reduceMonotoneInequality; an argument which isn't a
      // polynomial has a domain of its own, which the decided relations below would ignore
      return F.NIL;
    }
    IExpr condition;
    if (g.isLog()) {
      condition = F.And(F.Greater(p, F.C0), F.binaryAST2(head, p, F.Exp(c)));
    } else if (g.isExp()) {
      IExpr positive = engine.evaluate(F.Greater(c, F.C0));
      if (positive.isFalse()) {
        // E^p is positive
        return greater ? F.Element(variable, S.Reals) : S.False;
      }
      if (!positive.isTrue()) {
        return F.NIL;
      }
      condition = F.binaryAST2(head, p, F.Log(c));
    } else {
      IExpr below = engine.evaluate(F.LessEqual(c, F.Times(F.CN1D2, S.Pi)));
      IExpr above = engine.evaluate(F.GreaterEqual(c, F.Times(F.C1D2, S.Pi)));
      if (below.isTrue()) {
        return greater ? F.Element(variable, S.Reals) : S.False;
      }
      if (above.isTrue()) {
        return greater ? S.False : F.Element(variable, S.Reals);
      }
      if (!below.isFalse() || !above.isFalse()) {
        return F.NIL;
      }
      condition = F.binaryAST2(head, p, F.Tan(c));
    }
    IExpr reduced = reduceRecursive(engine.evaluate(condition), variable, S.Reals, options, engine);
    return reduced.isFree(S.Reduce) ? reduced : F.NIL;
  }

  /**
   * Reduce a relation with one occurrence of the variable over the reals by the values which each
   * function of the chain around it may take: <code>1/Log(x)&gt;2</code> holds for
   * <code>0&lt;Log(x)&lt;1/2</code>, which is <code>1&lt;x&lt;Sqrt(E)</code>.
   *
   * @return {@link F#NIL} if a function has infinitely many monotone branches or the bounds aren't
   *         real numbers
   */
  @AllowNIL
  private static IExpr reduceByPreimage(IExpr relation, IExpr variable, EvalEngine engine) {
    if (!relation.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual, ID.Unequal,
        ID.Equal) || relation.argSize() != 2) {
      return F.NIL;
    }
    final int[] occurrences = {0};
    relation.has(x -> {
      if (x.equals(variable)) {
        occurrences[0]++;
      }
      return false;
    }, false);
    if (occurrences[0] != 1 || new VariablesSet(relation).size() != 1) {
      return F.NIL;
    }
    final IAST intervals =
        ReduceVariableIntervalSet.reduce((IAST) relation, variable, false, engine);
    if (intervals.isNIL() || !intervals.isIntervalData() || !intervals.forAll(
        x -> x.isList4() && isRealOrInfinite(x.first()) && isRealOrInfinite(((IAST) x).arg4()))) {
      return F.NIL;
    }
    return intervalsToExpr(intervals, variable, engine);
  }

  private static boolean isRealOrInfinite(IExpr bound) {
    return bound.isInfinity() || bound.isNegativeInfinity() || bound.isRealResult();
  }

  /**
   * Reduce <code>f == 0</code> over the reals for a product <code>f</code> of powers, exponentials
   * and logarithms: a factor is zero, and <code>f</code> is defined there.
   *
   * @return {@link F#NIL} if <code>f</code> isn't such a product or a factor isn't reduced
   */
  @AllowNIL
  private static IExpr reduceZeroProduct(IAST equation, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    final IExpr f = equation.second().isZero() ? equation.first()
        : equation.first().isZero() ? equation.second() : F.NIL;
    if (!f.isTimes() || new VariablesSet(f).size() != 1 || isRationalFunctionOf(f, variable)) {
      return F.NIL;
    }
    final IASTAppendable domain = F.AndAlloc(4);
    if (!collectMonotoneDomain(f, variable, domain)) {
      return F.NIL;
    }
    final IASTAppendable zeros = F.OrAlloc(f.argSize());
    int factors = 0;
    for (IExpr factor : (IAST) f) {
      if (factor.isFree(variable)) {
        continue;
      }
      factors++;
      if (factor.isPower() && factor.exponent().isRational()) {
        if (factor.exponent().isPositive()) {
          zeros.append(F.Equal(factor.base(), F.C0));
        }
      } else {
        zeros.append(F.Equal(factor, F.C0));
      }
    }
    if (factors < 2) {
      return F.NIL;
    }
    if (zeros.isAST0()) {
      return S.False;
    }
    final IASTAppendable result = F.OrAlloc(zeros.argSize());
    for (IExpr zero : zeros) {
      final IExpr reduced =
          reduceRecursive(engine.evaluate(zero), variable, S.Reals, options, engine);
      for (IExpr root : reduced.makeAST(S.Or)) {
        if (root.isFalse()) {
          continue;
        }
        if (!root.isEqual() || !root.first().equals(variable) || !root.second().isRealResult()) {
          return F.NIL;
        }
        final IExpr defined = engine.evalQuiet(F.subst(domain, variable, root.second()));
        if (defined.isTrue()) {
          if (!result.contains(root)) {
            result.append(root);
          }
        } else if (!defined.isFalse()) {
          return F.NIL;
        }
      }
    }
    return result.isAST0() ? S.False : engine.evaluate(result.oneIdentity1());
  }

  /**
   * An equation in several odd real roots of the variable, like
   * <code>Surd(x,3)+Surd(x,5)==2</code>: <code>x=s^15</code> is a bijection of the real numbers,
   * and gives an equation without roots.
   */
  private static @AllowNIL IExpr reduceOddRoots(IExpr equation, IExpr variable,
      EvalEngine engine) {
    final Set<Integer> indexes = new HashSet<Integer>();
    final boolean[] other = new boolean[1];
    equation.has(e -> {
      if (e.isAST(S.Surd, 3) && !e.isFree(variable)) {
        final int n = e.second().toIntDefault();
        indexes.add(n);
        other[0] |= !e.first().equals(variable) || n < 3 || n > MAX_ODD_ROOT || (n & 1) == 0;
      }
      return false;
    }, false);
    if (indexes.size() < 2 || other[0]) {
      return F.NIL;
    }
    int lcm = 1;
    for (int n : indexes) {
      lcm = ArithmeticUtils.lcm(lcm, n);
      if (lcm > MAX_ODD_ROOT) {
        return F.NIL;
      }
    }
    final int power = lcm;
    // the variable stands for s: the roots of a polynomial in a new symbol would be numeric
    final IExpr withoutRoots = engine.evaluate(F.subst(equation,
        e -> e.isAST(S.Surd, 3) && e.first().equals(variable)
            ? F.Power(variable, F.ZZ(power / e.second().toIntDefault()))
            : e.equals(variable) ? F.Power(variable, F.ZZ(power)) : F.NIL));
    if (!withoutRoots.isEqual()) {
      return withoutRoots.isTrue() || withoutRoots.isFalse() ? withoutRoots : F.NIL;
    }
    final IExpr reduced =
        engine.evalQuiet(F.ternaryAST3(S.Reduce, withoutRoots, variable, S.Reals));
    if (reduced.isFalse()) {
      return reduced;
    }
    final IAST roots = reduced.makeAST(S.Or);
    if (!roots.forAll(root -> root.isEqual() && root.first().equals(variable)
        && root.second().isFree(variable, true))) {
      return F.NIL;
    }
    return engine.evaluate(
        roots.map(root -> F.Equal(variable, F.Power(root.second(), F.ZZ(power))), 1));
  }

  /**
   * Reduce <code>f*g==0</code> to <code>f==0||g==0</code> for functions which are defined
   * everywhere: polynomials, exponentials, circular and hyperbolic functions and their sums and
   * products. The factors may have infinitely many zeros: <code>x*Cos(x)==0</code>.
   *
   * @return {@link F#NIL} if the equation is of another kind or a factor isn't reduced
   */
  private static @AllowNIL IExpr reduceProductOfEntireFunctions(IAST equation, IExpr variable,
      ISymbol domain, SolveOptions options, EvalEngine engine) {
    final IExpr f = equation.second().isZero() ? equation.first()
        : equation.first().isZero() ? equation.second() : F.NIL;
    if (!f.isTimes() || !new VariablesSet(f).getVarList().equals(F.list(variable))
        || f.isPolynomial(variable) || !isEntire(f, variable)) {
      return F.NIL;
    }
    final IAST factors = ((IAST) f).filter(factor -> !factor.isFree(variable))[0];
    if (factors.argSize() < 2) {
      return F.NIL;
    }
    final IASTAppendable result = F.OrAlloc(factors.argSize());
    for (int i = 1; i < factors.size(); i++) {
      final IExpr factor =
          factors.get(i).isPower() && factors.get(i).exponent().isInteger() ? factors.get(i).base()
              : factors.get(i);
      final IExpr reduced =
          reduceRecursive(F.Equal(factor, F.C0), variable, domain, options, engine);
      for (IExpr alternative : reduced.makeAST(S.Or)) {
        if (alternative.isFalse()) {
          continue;
        }
        if (!isSolvedFor(alternative, F.list(variable))) {
          return F.NIL;
        }
        if (alternative.isEqual() && factor.isPolynomial(variable)) {
          // a zero which belongs to the zeros of a factor with functions
          final IExpr root = alternative.second();
          if (factors.exists(g -> !g.isPolynomial(variable)
              && engine.evalQuiet(F.subst(g, variable, root)).isZero())) {
            continue;
          }
        }
        if (!result.contains(alternative)) {
          result.append(alternative);
        }
      }
    }
    return result.isAST0() ? S.False : engine.evaluate(result.oneIdentity1());
  }

  private static boolean isEntire(IExpr f, IExpr variable) {
    if (f.isFree(variable) || f.equals(variable)) {
      return f.isFree(variable) ? f.isNumericFunction(true) : true;
    }
    if (f.isPlus() || f.isTimes()) {
      return ((IAST) f).forAll(e -> isEntire(e, variable));
    }
    if (f.isPower()) {
      return f.exponent().isInteger() && f.exponent().isPositive() && isEntire(f.base(), variable)
          || f.base().isPositiveResult() && isEntire(f.exponent(), variable);
    }
    return (f.isSin() || f.isCos() || f.isAST(S.Sinh, 2) || f.isAST(S.Cosh, 2))
        && isEntire(f.first(), variable);
  }

  /** The nesting of {@link #reduceMonotoneByRoot}, which reduces the sign of a derivative. */
  private static final ThreadLocal<int[]> MONOTONE_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

  /** The largest exponent of the substitution for several odd roots. */
  private static final int MAX_ODD_ROOT = 105;

  /** The candidates for an exact root of a strictly monotone function. */
  private static final IExpr[] MONOTONE_ROOT_CANDIDATES = new IExpr[] {F.C0, F.C1, F.CN1, F.C2,
      F.CN2, F.C1D2, F.CN1D2, F.C3, F.CN3, F.C4, F.CN4, F.QQ(1, 3), F.QQ(-1, 3)};

  /**
   * Reduce <code>f rel 0</code> over the reals for a function <code>f</code> of exponentials,
   * logarithms and powers which is strictly monotone on its domain, an interval: the sign of its
   * derivative there is reduced. A root <code>r</code> which is found exactly among small
   * rationals is the only one, and the relation holds on one side of it.
   * <code>Log(x)&lt;1-x</code> is <code>0&lt;x&lt;1</code>.
   *
   * @return {@link F#NIL} if the function is not of that kind, the derivative has no constant
   *         sign, or no root is found
   */
  @AllowNIL
  private static IExpr reduceMonotoneByRoot(IExpr relation, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    if (relation.argSize() != 2) {
      return F.NIL;
    }
    IExpr f = engine.evaluate(F.Subtract(relation.first(), relation.second()));
    if (f.isFree(variable) || f.isPolynomial(variable) || new VariablesSet(f).size() != 1) {
      return F.NIL;
    }
    IASTAppendable domain = F.AndAlloc(4);
    if (!collectMonotoneDomain(f, variable, domain)) {
      return F.NIL;
    }
    int[] depth = MONOTONE_DEPTH.get();
    if (depth[0] >= 2) {
      return F.NIL;
    }
    depth[0]++;
    try {
      IExpr domainCondition =
          domain.argSize() == 0 ? S.True : engine.evaluate(domain.oneIdentity1());
      IExpr domainSet = S.True;
      if (domain.argSize() > 0) {
        domainSet = reduceRecursive(domainCondition, variable, S.Reals, options, engine);
        if (!isInterval(domainSet, variable)) {
          // continuous on every interval of the domain
          IExpr zeros = relation.isEqual() ? F.NIL
              : reduceZeroProduct(F.Equal(f, F.C0), variable, options, engine);
          return reduceBySignsBetweenRoots(relation, f, domainCondition, domainSet, zeros,
              variable, options, engine);
        }
      }
      if (!relation.isEqual()) {
        // the sign of a product between the zeros of its factors doesn't need its derivative
        final IExpr zeros = reduceZeroProduct(F.Equal(f, F.C0), variable, options, engine);
        if (zeros.isPresent()) {
          final IExpr reduced = reduceBySignsBetweenRoots(relation, f, domainCondition, domainSet,
              zeros, variable, options, engine);
          if (reduced.isPresent()) {
            return reduced;
          }
        }
        final IAST radicalRoots = radicalRoots(f, variable, true, engine);
        if (radicalRoots.isPresent()) {
          final IExpr reduced = reduceBySignsBetweenRoots(relation, f, domainCondition, domainSet,
              radicalRoots.isEmpty() ? S.False
                  : radicalRoots.map(value -> F.Equal(variable, value), 1).setAtCopy(0, S.Or),
              variable, options, engine);
          if (reduced.isPresent()) {
            return reduced;
          }
        }
      }
      IExpr derivative = engine.evaluate(F.D(f, variable));
      int direction;
      if (isPositiveOnReals(derivative, variable)) {
        direction = 1;
      } else if (isPositiveOnReals(engine.evaluate(F.Expand(F.Negate(derivative))), variable)) {
        direction = -1;
      } else if (reduceRecursive(engine.evaluate(F.And(domainCondition, F.LessEqual(derivative, F.C0))),
          variable, S.Reals, options, engine).isFalse()) {
        direction = 1;
      } else if (reduceRecursive(
          engine.evaluate(F.And(domainCondition, F.GreaterEqual(derivative, F.C0))), variable,
          S.Reals, options, engine).isFalse()) {
        direction = -1;
      } else {
        // not monotone: the sign between its roots
        return reduceBySignsBetweenRoots(relation, f, domainCondition, domainSet, F.NIL,
            variable, options, engine);
      }
      IExpr root = F.NIL;
      IExpr equationRoots = F.NIL;
      for (IExpr candidate : MONOTONE_ROOT_CANDIDATES) {
        engine.checkTimeLimit();
        if (!engine.evalQuiet(F.subst(domainCondition, variable, candidate)).isTrue()) {
          continue;
        }
        IExpr value = engine.evalQuiet(F.subst(f, variable, candidate));
        if (value.isZero()) {
          root = candidate;
          break;
        }
      }
      if (root.isNIL() && !relation.isEqual()) {
        // the root of the equation, which is the only one
        equationRoots = reduceRecursive(F.Equal(f, F.C0), variable, S.Reals, options, engine);
        if (equationRoots.isEqual() && equationRoots.first().equals(variable)
            && equationRoots.second().isFree(variable) && equationRoots.second().isRealResult()) {
          root = equationRoots.second();
        }
      }
      if (root.isNIL()) {
        return reduceBySignsBetweenRoots(relation, f, domainCondition, domainSet, equationRoots,
            variable, options, engine);
      }
      ISymbol head = relation.topHead();
      if (direction < 0) {
        head = (ISymbol) flippedRelation(head);
      }
      IExpr side;
      if (head == S.Equal) {
        side = F.Equal(variable, root);
      } else if (head == S.Greater) {
        side = F.Greater(variable, root);
      } else if (head == S.GreaterEqual) {
        side = F.GreaterEqual(variable, root);
      } else if (head == S.Less) {
        side = F.Less(variable, root);
      } else if (head == S.LessEqual) {
        side = F.LessEqual(variable, root);
      } else if (head == S.Unequal) {
        side = F.Or(F.Less(variable, root), F.Greater(variable, root));
      } else {
        return F.NIL;
      }
      IExpr reduced = reduceRecursive(engine.evaluate(F.And(domainCondition, side)), variable,
          S.Reals, options, engine);
      return reduced.isFree(S.Reduce) ? reduced : F.NIL;
    } finally {
      depth[0]--;
    }
  }

  /**
   * Reduce an inequality <code>f rel 0</code> of a function which is continuous on its domain: the
   * real roots of <code>f</code>, which the equation <code>f==0</code> gives exactly, and the edges
   * of the domain cut the real line into intervals of constant sign, which are told by one sample
   * each. <code>E^x&gt;x+2</code> holds left of the root
   * <code>-2-ProductLog(-1/E^2)</code> and right of <code>-2-ProductLog(-1,-1/E^2)</code>.
   *
   * @param f <code>lhs-rhs</code> of the relation
   * @param domainCondition the condition of the domain of <code>f</code>
   * @param domainSet the reduced domain: relations of the variable with constant bounds
   * @param roots the reduced equation <code>f==0</code>, or {@link F#NIL} if it isn't reduced yet
   * @return {@link F#NIL} for an equation, if the roots aren't found as finitely many real numbers,
   *         or a sign isn't decided
   */
  @AllowNIL
  private static IExpr reduceBySignsBetweenRoots(IExpr relation, IExpr f, IExpr domainCondition,
      IExpr domainSet, IExpr roots, IExpr variable, SolveOptions options, EvalEngine engine) {
    if (!relation.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual, ID.Unequal)
        || isRationalFunctionOf(f, variable)) {
      // a rational function cancels its common factors, which the rational reductions do
      return F.NIL;
    }
    List<IExpr> edges = new ArrayList<IExpr>();
    if (!collectDomainEdges(domainSet, variable, edges)) {
      return F.NIL;
    }
    if (roots.isNIL()) {
      roots = reduceRecursive(F.Equal(f, F.C0), variable, S.Reals, options, engine);
    }
    List<IExpr> breakPoints = new ArrayList<IExpr>();
    List<Double> breakValues = new ArrayList<Double>();
    // a breakpoint which is a root of f, whose relation is decided by its kind
    List<Boolean> isRoot = new ArrayList<Boolean>();
    if (!roots.isFalse()) {
      IAST alternatives = roots.isOr() ? (IAST) roots : F.Or(roots);
      for (IExpr root : alternatives) {
        if (!root.isEqual() || !root.first().equals(variable) || !root.second().isFree(variable)
            || !root.second().isRealResult()) {
          return F.NIL;
        }
        double value = numericValue(root.second(), engine);
        if (Double.isNaN(value)) {
          return F.NIL;
        }
        insertSortedDistinct(breakPoints, breakValues, isRoot, root.second(), value, true);
      }
    }
    for (IExpr edge : edges) {
      double value = numericValue(edge, engine);
      if (Double.isNaN(value)) {
        return F.NIL;
      }
      insertSortedDistinct(breakPoints, breakValues, isRoot, edge, value, false);
    }
    final int n = breakPoints.size();
    for (int k = 1; k < n; k++) {
      double low = breakValues.get(k - 1).doubleValue();
      double high = breakValues.get(k).doubleValue();
      if (high - low < 1.0e-8 * (1.0 + Math.abs(low))) {
        // the breakpoints are too close for a sample of machine precision between them
        return F.NIL;
      }
    }
    final int headID = relation.headID();
    boolean[] regionInSolution = new boolean[n + 1];
    for (int k = 0; k <= n; k++) {
      engine.checkTimeLimit();
      double sample;
      if (n == 0) {
        sample = 0.0;
      } else if (k == 0) {
        sample = breakValues.get(0).doubleValue() - 1.0;
      } else if (k == n) {
        sample = breakValues.get(n - 1).doubleValue() + 1.0;
      } else {
        sample = (breakValues.get(k - 1).doubleValue() + breakValues.get(k).doubleValue()) / 2.0;
      }
      // the edges of the domain are breakpoints: a region is in the domain or outside of it
      IExpr inDomain = engine.evaluate(F.subst(domainCondition, variable, F.num(sample)));
      if (inDomain.isFalse()) {
        continue;
      }
      if (!inDomain.isTrue()) {
        return F.NIL;
      }
      int sign = polynomialSignAt(f, variable, sample, engine);
      if (sign == 0) {
        return F.NIL;
      }
      regionInSolution[k] = relationHolds(headID, sign);
    }
    boolean[] pointInSolution = new boolean[n];
    for (int k = 0; k < n; k++) {
      IExpr point = breakPoints.get(k);
      IExpr inDomain = engine.evaluate(F.subst(domainCondition, variable, point));
      if (!inDomain.isTrue() && !inDomain.isFalse()) {
        return F.NIL;
      }
      if (inDomain.isFalse()) {
        continue;
      }
      if (isRoot.get(k).booleanValue()) {
        // f is zero there
        pointInSolution[k] = headID == ID.LessEqual || headID == ID.GreaterEqual;
        continue;
      }
      IExpr verified = engine.evaluate(F.subst(relation, variable, point));
      if (!verified.isTrue() && !verified.isFalse()) {
        return F.NIL;
      }
      pointInSolution[k] = verified.isTrue();
    }
    return intervalsToExpr(mergeRegions(breakPoints, regionInSolution, pointInSolution), variable,
        engine);
  }

  /**
   * Reduce a conjunction with an equation which isn't rational and has finitely many roots: the
   * other relations are tested at each of them, <code>Sqrt(x+1)==x &amp;&amp; x&gt;5</code>.
   *
   * @return {@link F#NIL} if there is no such equation or a relation isn't decided at a root
   */
  @AllowNIL
  private static IExpr reduceAtRoots(IAST and, IExpr variable, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    for (int i = 1; i < and.size(); i++) {
      final IExpr equation = and.get(i);
      if (!equation.isEqual() || !equation.isAST2() || equation.isFree(variable, true)
          || (isRationalFunctionOf(equation.first(), variable)
              && isRationalFunctionOf(equation.second(), variable))) {
        continue;
      }
      final IExpr reduced = reduceRecursive(equation, variable, domain, options, engine);
      if (reduced.isFalse()) {
        return S.False;
      }
      final IAST roots = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
      if (!roots.forAll(root -> root.isEqual() && root.first().equals(variable)
          && root.second().isNumericFunction(true))) {
        continue;
      }
      final IAST others = and.removeAtCopy(i);
      final IASTAppendable result = F.OrAlloc(roots.argSize());
      for (IExpr root : roots) {
        final IExpr holds = engine.evalQuiet(F.subst(others, variable, root.second()));
        if (holds.isTrue()) {
          result.append(root);
        } else if (!holds.isFalse()) {
          return F.NIL;
        }
      }
      return engine.evaluate(result);
    }
    return F.NIL;
  }

  /**
   * Reduce a disjunction with a transcendental equation over the reals case by case:
   * <code>(x&gt;0 &amp;&amp; x+Log(x)==3) || (x&lt;0 &amp;&amp; E^x==x+2)</code>.
   *
   * @return {@link F#NIL} if there is no such equation or one of the cases isn't reduced
   */
  @AllowNIL
  private static IExpr reduceTranscendentalAlternatives(IAST or, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    if (or.isFree(relation -> relation.isEqual() && relation.isAST2()
        && !(isRationalFunctionOf(relation.first(), variable)
            && isRationalFunctionOf(relation.second(), variable)),
        false)) {
      return F.NIL;
    }
    final IASTAppendable result = F.OrAlloc(or.argSize());
    for (IExpr alternative : or) {
      engine.checkTimeLimit();
      final IExpr reduced =
          reduceRecursive(withKnownValue(alternative, engine), variable, S.Reals, options, engine);
      if (!reduced.isFree(S.Reduce, true) || !(reduced.isTrue() || reduced.isFalse()
          || isSolvedFor(reduced, F.list(variable)))) {
        return F.NIL;
      }
      result.append(reduced);
    }
    return engine.evaluate(result);
  }

  /**
   * <code>Cos(x)==1&amp;&amp;Cos(x)&gt;=0</code> is <code>Cos(x)==1</code>: the conjunction with the
   * number which a part of it is equal to instead of this part in the other relations.
   */
  private static IExpr withKnownValue(IExpr condition, EvalEngine engine) {
    if (!condition.isAnd()) {
      return condition;
    }
    final IAST and = (IAST) condition;
    for (IExpr equation : and) {
      if (equation.isEqual() && equation.isAST2() && equation.first().isAST()
          && !equation.first().isNumericFunction(true) && equation.second().isNumericFunction(true)) {
        final IExpr left = equation.first();
        final boolean isMultiple = left.isTimes() && left.first().isNumber();
        final IExpr f = isMultiple ? ((IAST) left).rest().oneIdentity1() : left;
        final IExpr value = isMultiple
            ? engine.evaluate(F.Divide(equation.second(), left.first()))
            : equation.second();
        return engine.evaluate(
            and.map(part -> part.equals(equation) ? F.Equal(f, value) : F.subst(part, f, value), 1));
      }
    }
    return condition;
  }

  /** Is it a combination of relations of the real <code>variable</code> alone? */
  private static boolean isJunctionOfRelations(IExpr part, IExpr variable) {
    if (part.isAnd() || part.isOr()) {
      return ((IAST) part).forAll(x -> isJunctionOfRelations(x, variable));
    }
    if (!part.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual, ID.Unequal)
        || part.argSize() != 2 || part.isFree(variable)) {
      return false;
    }
    final IAST variables = new VariablesSet(part).getVarList();
    return variables.argSize() == 1 && variables.arg1().equals(variable);
  }

  /** Is there a relation of a function which isn't rational? */
  private static boolean hasTranscendentalRelation(IExpr part, IExpr variable) {
    if (part.isAnd() || part.isOr()) {
      return ((IAST) part).exists(x -> hasTranscendentalRelation(x, variable));
    }
    return !isRationalFunctionOf(part.first(), variable)
        || !isRationalFunctionOf(part.second(), variable);
  }

  /**
   * Reduce a conjunction or disjunction of relations of one real variable, one of them with a
   * transcendental function, by the intervals of its parts: <code>E^x&gt;2 &amp;&amp; x&lt;3</code> is
   * <code>x&gt;Log(2) &amp;&amp; x&lt;3</code>.
   *
   * @return {@link F#NIL} if a part has other variables or isn't reduced to intervals
   */
  @AllowNIL
  private static IExpr reduceTranscendentalParts(IAST junction, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    if (!isJunctionOfRelations(junction, variable)
        || !hasTranscendentalRelation(junction, variable)) {
      return F.NIL;
    }
    IAST result = F.NIL;
    for (IExpr part : junction) {
      engine.checkTimeLimit();
      IExpr reduced = reduceRecursive(part, variable, S.Reals, options, engine);
      if (!reduced.isFree(S.Reduce, true)) {
        return F.NIL;
      }
      IAST intervals = solvedFormToIntervals(reduced, variable);
      if (intervals.isNIL() || !intervals.isFree(x -> x.isAST(S.C), false)) {
        return F.NIL;
      }
      if (result.isNIL()) {
        result = intervals;
      } else {
        result = junction.isAnd() ? IntervalDataSym.intersection(result, intervals, engine, true)
            : IntervalDataSym.union(result, intervals, engine);
      }
      if (result.isNIL()) {
        return F.NIL;
      }
    }
    IExpr solution = intervalsToExpr(result, variable, engine);
    return solution.isAST(S.Element) ? S.True : solution;
  }

  /** Whether the expression is built from the variable and constants by integer powers. */
  private static boolean isRationalFunctionOf(IExpr expr, IExpr variable) {
    if (expr.isFree(variable) || expr.equals(variable)) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(arg -> isRationalFunctionOf(arg, variable));
    }
    return expr.isPower() && expr.exponent().isInteger()
        && isRationalFunctionOf(expr.base(), variable);
  }

  /** The value of a real constant in machine precision, or <code>NaN</code>. */
  private static double numericValue(IExpr value, EvalEngine engine) {
    try {
      double d = engine.evalQuiet(F.N(value)).evalf();
      return Double.isInfinite(d) ? Double.NaN : d;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Double.NaN;
    }
  }

  /**
   * Collect the constant bounds of a reduced domain, which is a junction of relations of the
   * variable with constants.
   *
   * @return <code>false</code> for a domain of another shape
   */
  private static boolean collectDomainEdges(IExpr domainSet, IExpr variable, List<IExpr> edges) {
    if (domainSet.isTrue() || domainSet.equals(F.Element(variable, S.Reals))) {
      return true;
    }
    if (domainSet.isAnd() || domainSet.isOr()) {
      for (IExpr arg : (IAST) domainSet) {
        if (!collectDomainEdges(arg, variable, edges)) {
          return false;
        }
      }
      return true;
    }
    if (domainSet.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual, ID.Equal,
        ID.Unequal) || domainSet.isAST(S.Inequality)) {
      boolean hasVariable = false;
      for (IExpr arg : (IAST) domainSet) {
        if (arg.equals(variable)) {
          hasVariable = true;
        } else if (arg.isBuiltInSymbol() && domainSet.isAST(S.Inequality)) {
          // the relation heads of Inequality
          continue;
        } else if (arg.isFree(variable) && arg.isRealResult()) {
          edges.add(arg);
        } else {
          return false;
        }
      }
      return hasVariable;
    }
    return false;
  }

  /**
   * Collect the domain of a function of polynomials, exponentials with a positive base,
   * logarithms, square roots and <code>ArcTan</code>: the arguments of the logarithms are
   * positive, those of the roots non negative.
   *
   * @return <code>false</code> for another function
   */
  private static boolean collectMonotoneDomain(IExpr f, IExpr variable, IASTAppendable domain) {
    if (f.isFree(variable) || f.equals(variable)) {
      return true;
    }
    if (f.isPlus() || f.isTimes()) {
      for (IExpr arg : (IAST) f) {
        if (!collectMonotoneDomain(arg, variable, domain)) {
          return false;
        }
      }
      return true;
    }
    if (f.isPower()) {
      IExpr base = f.base();
      IExpr exponent = f.exponent();
      if (exponent.isFree(variable)) {
        if (exponent.isInteger()) {
          if (exponent.isNegative()) {
            domain.append(F.Unequal(base, F.C0));
          }
          return collectMonotoneDomain(base, variable, domain);
        }
        if (exponent.isRational()) {
          domain.append(exponent.isNegative() ? F.Greater(base, F.C0)
              : F.GreaterEqual(base, F.C0));
          return collectMonotoneDomain(base, variable, domain);
        }
        return false;
      }
      return isPositiveExponential(f, variable)
          && collectMonotoneDomain(exponent, variable, domain);
    }
    if (f.isLog() && f.argSize() == 1) {
      domain.append(F.Greater(f.first(), F.C0));
      return collectMonotoneDomain(f.first(), variable, domain);
    }
    if (f.isAST1() && f.isFunctionID(ID.ArcTan, ID.ArcSinh, ID.Cosh, ID.Sinh, ID.Tanh, ID.Sech)) {
      return collectMonotoneDomain(f.first(), variable, domain);
    }
    return false;
  }

  /**
   * Whether the expression is positive for every real value of the variable: a sum or product of
   * positive constants and exponentials with a positive base and a real exponent.
   */
  private static boolean isPositiveOnReals(IExpr expr, IExpr variable) {
    if (expr.isFree(variable)) {
      return expr.isPositiveResult();
    }
    if (expr.isPlus() || expr.isTimes()) {
      for (IExpr arg : (IAST) expr) {
        if (!isPositiveOnReals(arg, variable)) {
          return false;
        }
      }
      return true;
    }
    return isPositiveExponential(expr, variable) && expr.exponent().isPolynomial(variable);
  }

  /** Whether a reduced condition is one interval of the variable, or the whole line. */
  private static boolean isInterval(IExpr reduced, IExpr variable) {
    if (reduced.isTrue() || reduced.isAST(S.Element)) {
      return true;
    }
    if (reduced.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual)) {
      return true;
    }
    if (reduced.isAST(S.Inequality)) {
      return true;
    }
    if (reduced.isAnd()) {
      for (IExpr arg : (IAST) reduced) {
        if (!arg.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /**
   * Reduce a periodic inequality over all reals, like <code>Sin(x)&gt;1/2</code>: its solutions
   * in one period <code>[0, T)</code>, shifted by the multiples <code>T*C(1)</code> of the period.
   * An interval at the end of the period which continues at its start is written as one interval
   * across 0.
   *
   * @param relation the inequality
   * @return {@link F#NIL} if the inequality isn't a periodic function of the variable
   */
  @AllowNIL
  private static IExpr reducePeriodicInequalityFamily(IExpr relation, IExpr variable,
      EvalEngine engine) {
    if (!relation.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual)
        || relation.argSize() != 2) {
      return F.NIL;
    }
    IExpr residual = engine.evaluate(F.Subtract(relation.first(), relation.second()));
    if (new VariablesSet(residual).size() != 1) {
      return F.NIL;
    }
    PeriodicTerm term =
        parsePeriodicTerm(residual, variable, InverseFunctionExpander::isPeriodicFunction);
    IExpr poles = term == null || term.isPower() ? F.NIL : poleEquation(term, variable);
    if (poles.isNIL()) {
      if (sinCosPolynomial(residual, variable, engine) == null) {
        // neither one periodic term nor a polynomial in Sin(u) and Cos(u), which has no pole
        return F.NIL;
      }
      poles = S.False;
    }
    IExpr period = engine.evalQuiet(F.binaryAST2(S.FunctionPeriod, residual, variable));
    if (!period.isRealResult() || !period.isPositiveResult() || !period.isFree(variable)) {
      return F.NIL;
    }
    IASTAppendable window = F.IntervalDataAlloc(1);
    window.append(F.List(F.C0, S.LessEqual, S.Less, period));
    IAST intervals =
        periodicInequalityIntervals(relation, relation, residual, poles, window, variable, engine);
    if (intervals.isNIL()) {
      return F.NIL;
    }
    if (intervals.isAST0()) {
      return S.False;
    }
    List<IAST> parts = new ArrayList<IAST>();
    for (IExpr interval : intervals) {
      parts.add((IAST) interval);
    }
    IAST first = parts.get(0);
    IAST last = parts.get(parts.size() - 1);
    boolean atStart = first.arg1().isZero() && first.arg2() == S.LessEqual;
    boolean atEnd = last.arg4().equals(period);
    if (atStart && atEnd) {
      if (parts.size() == 1) {
        // the whole period
        return F.Element(variable, S.Reals);
      }
      // the interval at the end continues at the start of the next period
      parts.remove(parts.size() - 1);
      parts.set(0, F.List(engine.evaluate(F.Subtract(last.arg1(), period)), last.arg2(),
          first.arg3(), first.arg4()));
    }
    final IExpr constant = F.C(engine.getConstantCounter());
    IExpr shift = F.Times(period, constant);
    IASTAppendable or = F.OrAlloc(parts.size());
    for (IAST part : parts) {
      IExpr lower = engine.evaluate(F.Plus(part.arg1(), shift));
      IExpr upper = engine.evaluate(F.Plus(part.arg4(), shift));
      if (part.arg1().equals(part.arg4())) {
        or.append(F.Equal(variable, lower));
        continue;
      }
      or.append(F.And(
          part.arg2() == S.LessEqual ? F.GreaterEqual(variable, lower)
              : F.Greater(variable, lower),
          part.arg3() == S.LessEqual ? F.LessEqual(variable, upper) : F.Less(variable, upper)));
    }
    return F.And(F.Element(constant, S.Integers), or.oneIdentity1());
  }

  /**
   * Collect {@code Element(C(k), Integers)} constraints from a {@link S#ConditionalExpression}
   * condition.
   *
   * @param condition the condition of a {@link S#ConditionalExpression}
   * @param collector the set to collect integer-domain constraints into
   * @return <code>false</code> if the condition doesn't contain an integer-domain constraint
   */
  private static boolean collectIntegerConditions(IExpr condition, Set<IExpr> collector) {
    if (condition.isAST(S.Element, 3) && condition.second() == S.Integers) {
      collector.add(condition);
      return true;
    }
    if (condition.isAnd()) {
      IAST and = (IAST) condition;
      boolean found = false;
      for (int i = 1; i < and.size(); i++) {
        if (collectIntegerConditions(and.get(i), collector)) {
          found = true;
        }
      }
      return found;
    }
    return false;
  }

  /**
   * Reduce an equation <code>amplitude*f(c1*variable+c0) + rest == 0</code> whose function
   * <code>f</code> is an inverse function with a restricted range, like {@link S#ArcTan} or
   * {@link S#Log}.
   * <p>
   * {@link InverseFunctionExpander} returns the inverse of such a function together with the
   * condition under which the value lies in the range of its principal branch. If that condition is
   * <code>False</code> the equation has no solution at all: <code>ArcTan(x) == Pi/2</code> would
   * need <code>x == Tan(Pi/2) == ComplexInfinity</code>.
   *
   * @param equation an {@link S#Equal} equation
   * @param variable the variable to solve for
   * @param domain the reduction domain ({@link S#Reals} or {@link S#Complexes})
   * @param engine the evaluation engine
   * @return the reduced expression or {@link F#NIL} if the equation isn't a supported single
   *         inverse-function equation
   */
  private static IExpr reduceInverseFunctionEquation(IAST equation, IExpr variable, ISymbol domain,
      EvalEngine engine) {
    IExpr f = engine.evaluate(F.Subtract(equation.arg1(), equation.arg2()));
    PeriodicTerm term = parsePeriodicTerm(f, variable, Reduce::isRestrictedRangeFunction);
    if (term == null || term.isPower()) {
      return F.NIL;
    }
    // f(c1*variable+c0) == -rest/amplitude
    IExpr rhsValue = engine.evaluate(F.Divide(F.Negate(term.rest), term.amplitude));
    IExpr branch =
        InverseFunctionExpander.expandPeriodicInverse((IBuiltInSymbol) term.head, rhsValue);
    if (branch.isNIL() && term.head == S.ProductLog && domain == S.Reals) {
      // the real values of the principal branch
      branch = F.ConditionalExpression(F.Times(rhsValue, F.Exp(rhsValue)),
          F.GreaterEqual(rhsValue, F.CN1));
    }
    if (branch.isNIL() || !branch.isConditionalExpression()) {
      return F.NIL;
    }
    IExpr condition = engine.evaluate(branch.second());
    if (condition.isFalse()) {
      // the value is outside the range of the principal branch, so no argument gives it
      return S.False;
    }
    IExpr value = engine.evaluate(branch.first());
    if (!InverseFunctionExpander.isFiniteValue(value)) {
      return S.False;
    }
    if (!condition.isTrue()) {
      if (domain == S.Reals) {
        // over the reals the parameters are real: `-Pi<Im(a)<=Pi` holds for every real `a`
        condition = engine.evaluate(F.Refine(condition, realParameters(condition)));
        if (condition.isFalse()) {
          return S.False;
        }
        if (!condition.isTrue()) {
          condition = rangeCondition(condition, engine);
        }
      }
    }
    if (!engine.evalTrue(F.Unequal(term.c1, F.C0))) {
      // a vanishing coefficient needs a parametric case analysis
      return F.NIL;
    }
    // c1*variable + c0 == value => variable == (value-c0)/c1
    IExpr root = engine.evaluate(F.Divide(F.Subtract(value, term.c0), term.c1));
    if (domain == S.Reals && isComplexNonReal(root)) {
      return S.False;
    }
    return engine.evaluate(F.And(condition, F.Equal(variable, root)));
  }

  /** <code>Element(a|b|..., Reals)</code> for the variables of <code>expr</code>. */
  private static IExpr realParameters(IExpr expr) {
    IAST parameters = VariablesSet.getVariables(expr);
    if (parameters.argSize() == 0) {
      return S.True;
    }
    return F.Element(parameters.argSize() == 1 ? parameters.arg1()
        : parameters.setAtCopy(0, S.Alternatives), S.Reals);
  }

  /**
   * A strictly monotone function of one real argument whose range is an interval, so that
   * <code>g(u) &gt; v</code> is <code>u &gt; g<sup>-1</sup>(v)</code> inside the range, holds for
   * every argument below it and for none above it.
   */
  private static final class MonotoneFunction {
    final IExpr lower;
    final IExpr upper;
    /** the range includes its bounds, which the function takes at the ends of its domain */
    boolean closed;
    final boolean increasing;
    final java.util.function.UnaryOperator<IExpr> inverse;
    /** the condition on the argument <code>u</code> for which the function is real */
    final java.util.function.UnaryOperator<IExpr> domain;

    MonotoneFunction(IExpr lower, IExpr upper, boolean increasing,
        java.util.function.UnaryOperator<IExpr> inverse,
        java.util.function.UnaryOperator<IExpr> domain) {
      this.lower = lower;
      this.upper = upper;
      this.increasing = increasing;
      this.inverse = inverse;
      this.domain = domain;
    }
  }

  private static MonotoneFunction monotoneFunction(PeriodicTerm term, EvalEngine engine) {
    java.util.function.UnaryOperator<IExpr> everywhere = u -> S.True;
    if (term.isPower()) {
      final IExpr base = term.base;
      boolean growing = engine.evalTrue(F.Greater(base, F.C1));
      if (!growing && !engine.evalTrue(F.And(F.Greater(base, F.C0), F.Less(base, F.C1)))) {
        return null;
      }
      return new MonotoneFunction(F.C0, F.CInfinity, growing,
          v -> base.isE() ? F.Log(v) : F.Divide(F.Log(v), F.Log(base)), everywhere);
    }
    switch (((IBuiltInSymbol) term.head).ordinal()) {
      case ID.Log:
        return new MonotoneFunction(F.CNInfinity, F.CInfinity, true, v -> F.Exp(v),
            u -> F.Greater(u, F.C0));
      case ID.ArcTan:
        return new MonotoneFunction(F.Times(F.CN1D2, S.Pi), F.Times(F.C1D2, S.Pi), true,
            v -> F.Tan(v), everywhere);
      case ID.ArcSinh:
        return new MonotoneFunction(F.CNInfinity, F.CInfinity, true, v -> F.Sinh(v), everywhere);
      case ID.Sinh:
        return new MonotoneFunction(F.CNInfinity, F.CInfinity, true, v -> F.ArcSinh(v),
            everywhere);
      case ID.Tanh:
        return new MonotoneFunction(F.CN1, F.C1, true, v -> F.ArcTanh(v), everywhere);
      case ID.ArcTanh:
        return new MonotoneFunction(F.CNInfinity, F.CInfinity, true, v -> F.Tanh(v),
            u -> F.And(F.Less(F.CN1, u), F.Less(u, F.C1)));
      case ID.ArcSin: {
        MonotoneFunction g = new MonotoneFunction(F.Times(F.CN1D2, S.Pi),
            F.Times(F.C1D2, S.Pi), true, v -> F.Sin(v),
            u -> F.And(F.LessEqual(F.CN1, u), F.LessEqual(u, F.C1)));
        g.closed = true;
        return g;
      }
      case ID.ArcCos: {
        MonotoneFunction g = new MonotoneFunction(F.C0, S.Pi, false, v -> F.Cos(v),
            u -> F.And(F.LessEqual(F.CN1, u), F.LessEqual(u, F.C1)));
        g.closed = true;
        return g;
      }
      default:
        return null;
    }
  }

  private static boolean isMonotoneFunction(int headID) {
    switch (headID) {
      case ID.Log:
      case ID.ArcTan:
      case ID.ArcSinh:
      case ID.Sinh:
      case ID.Tanh:
      case ID.ArcTanh:
      case ID.ArcSin:
      case ID.ArcCos:
        return true;
      default:
        return false;
    }
  }

  /**
   * Reduce an inequality <code>amplitude*g(c1*variable+c0) + rest &gt; 0</code> over the reals,
   * whose function <code>g</code> is strictly monotone with an open range, like
   * <code>E^x&gt;2</code> or <code>Log(x)&lt;a</code>. A value with parameters is split into the
   * cases below, inside and above the range.
   *
   * @param reduceDomain the domain of the reduction; outside the reals a case which holds for every
   *        argument still restricts the variable to the reals
   * @return the reduced inequality or {@link F#NIL} if it doesn't have this form
   */
  private static IExpr reduceMonotoneInequality(IExpr relation, IExpr variable,
      IExpr reduceDomain, SolveOptions options, EvalEngine engine) {
    final boolean greater;
    final boolean strict;
    if (relation.isAST(S.Greater, 3) || relation.isAST(S.GreaterEqual, 3)) {
      greater = true;
    } else if (relation.isAST(S.Less, 3) || relation.isAST(S.LessEqual, 3)) {
      greater = false;
    } else {
      return F.NIL;
    }
    strict = relation.isAST(S.Greater, 3) || relation.isAST(S.Less, 3);
    IExpr f = engine.evaluate(F.Subtract(relation.first(), relation.second()));
    PeriodicTerm term = parsePeriodicTerm(f, variable, Reduce::isMonotoneFunction);
    if (term == null || !term.c1.isNumber() || term.c1.isZero()) {
      return F.NIL;
    }
    double amplitude;
    try {
      amplitude = term.amplitude.evalf();
    } catch (RuntimeException rex) {
      return F.NIL;
    }
    if (Double.isNaN(amplitude) || amplitude == 0.0) {
      return F.NIL;
    }
    MonotoneFunction g = monotoneFunction(term, engine);
    if (g == null) {
      return F.NIL;
    }
    // g(u) > v, or g(u) < v for a negative amplitude
    final boolean above = greater == (amplitude > 0.0);
    final IExpr v = engine.evaluate(F.Divide(F.Negate(term.rest), term.amplitude));
    if (!v.isFree(variable)) {
      return F.NIL;
    }
    final IExpr u = F.Plus(F.Times(term.c1, variable), term.c0);
    // the argument is on this side of the inverse value
    final boolean argumentAbove = above == g.increasing;
    IExpr inverse = g.inverse.apply(v);
    IExpr uRelation = argumentAbove //
        ? (strict ? F.Greater(u, inverse) : F.GreaterEqual(u, inverse))
        : (strict ? F.Less(u, inverse) : F.LessEqual(u, inverse));
    IExpr domain = g.domain.apply(u);
    // every argument fulfills the relation if v is beyond the bound the function never reaches,
    // none if v is beyond the other one
    IExpr everyBound = above ? g.lower : g.upper;
    IExpr everyCase;
    IExpr inside;
    if (g.closed) {
      // the bounds are taken at the ends of the domain, where the inverse value is exact
      everyCase = above ? F.Less(v, g.lower) : F.Greater(v, g.upper);
      inside = F.And(F.LessEqual(g.lower, v), F.LessEqual(v, g.upper));
    } else {
      everyCase = everyBound.isInfinity() || everyBound.isNegativeInfinity() ? S.False
          : (above ? F.LessEqual(v, everyBound) : F.GreaterEqual(v, everyBound));
      inside = F.And(g.lower.isNegativeInfinity() ? S.True : F.Less(g.lower, v),
          g.upper.isInfinity() ? S.True : F.Less(v, g.upper));
    }
    IExpr everyValue = engine.evaluate(everyCase);
    IExpr insideValue = engine.evaluate(inside);
    IExpr everySolution = reduceRecursive(domain, variable, S.Reals, options, engine);
    if (everySolution.isTrue() && reduceDomain != S.Reals) {
      // without the real domain the inequality still restricts the variable to the reals
      everySolution = F.Element(variable, S.Reals);
    }
    IExpr insideSolution =
        reduceRecursive(F.And(domain, uRelation), variable, S.Reals, options, engine);
    if (!everySolution.isFree(S.Reduce) || !insideSolution.isFree(S.Reduce)) {
      return F.NIL;
    }
    if (v.isNumericFunction(true)) {
      if (everyValue.isTrue()) {
        return everySolution;
      }
      if (insideValue.isTrue()) {
        return insideSolution;
      }
      if (everyValue.isFalse() && insideValue.isFalse()) {
        return S.False;
      }
      return F.NIL;
    }
    IASTAppendable cases = F.ast(S.Or, 2);
    if (!everyValue.isFalse()) {
      cases.append(F.And(rangeCondition(everyValue, engine), everySolution));
    }
    if (!insideValue.isFalse()) {
      cases.append(F.And(rangeCondition(insideValue, engine), insideSolution));
    }
    return engine.evaluate(cases);
  }

  /**
   * Reduce an equation which the inverse of <code>u*E^u</code>, {@link S#ProductLog}, solves:
   * <code>u*Log(u) == z</code> gives <code>u == z/ProductLog(z)</code>. An equation
   * <code>g^h == c</code> whose base and exponent both contain the variable is brought into that
   * form by taking logarithms.
   *
   * @param equation an {@link S#Equal} equation
   * @param variable the variable to solve for
   * @param domain the reduction domain ({@link S#Reals} or {@link S#Complexes})
   * @param engine the evaluation engine
   * @return the reduced expression or {@link F#NIL} if the equation isn't of that form
   */
  private static IExpr reduceLambertWEquation(IAST equation, IExpr variable, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    if (domain != S.Reals) {
      // taking logarithms keeps only the principal branch
      return F.NIL;
    }
    IExpr lhs = equation.arg1();
    IExpr rhs = equation.arg2();
    if (lhs.isFree(variable) && !rhs.isFree(variable)) {
      IExpr swap = lhs;
      lhs = rhs;
      rhs = swap;
    }
    if (!rhs.isFree(variable) || !rhs.isPositiveResult()) {
      return F.NIL;
    }
    if (lhs.isPower() && !lhs.base().isFree(variable) && !lhs.exponent().isFree(variable)) {
      // g^h == c => h*Log(g) == Log(c)
      IExpr logged =
          reduceRecursive(F.Equal(F.Times(lhs.exponent(), F.Log(lhs.base())), F.Log(rhs)), variable,
              domain, options, engine);
      // the power is also a real number for some negative values of the base, whose absolute
      // value isn't above 1: (-2)^(-2) == 1/4
      return logged.isFree(S.Reduce) && isSolvedFor(logged, F.list(variable))
          && engine.evalTrue(F.Greater(rhs, F.C1)) ? logged : F.NIL;
    }
    // u*Log(u) == z => u == z/ProductLog(z)
    if (lhs.isTimes() && lhs.size() == 3) {
      IAST times = (IAST) lhs;
      IExpr u = F.NIL;
      if (times.arg2().isLog() && times.arg2().first().equals(times.arg1())) {
        u = times.arg1();
      } else if (times.arg1().isLog() && times.arg1().first().equals(times.arg2())) {
        u = times.arg2();
      }
      if (u.isPresent() && !u.isFree(variable)) {
        IExpr value = engine.evaluate(F.Divide(rhs, F.ProductLog(rhs)));
        IExpr reduced = reduceRecursive(F.Equal(u, value), variable, domain, options, engine);
        return reduced.isFree(S.Reduce) ? reduced : F.NIL;
      }
    }
    return F.NIL;
  }

  /**
   * The context of the coordinates <code>s == Sin(u)</code>, <code>c == Cos(u)</code> on the unit
   * circle. It is in no context path, so the symbols can't meet a user's symbol.
   */
  private static final Context CIRCLE_CONTEXT = new Context("ReduceCircle`");

  /** The largest number of points of a polynomial in <code>Sin(u)</code>, <code>Cos(u)</code>. */
  private static final int MAX_SIN_COS_POINTS = 32;

  /** The time of the reduction of the polynomial on the unit circle. */
  private static final long MAX_SIN_COS_MILLIS = 5000L;

  /**
   * <code>p(Sin(u), Cos(u)) == 0</code> for a polynomial <code>p</code> with exact numbers as
   * coefficients and <code>u == a*x+b</code> with real numbers <code>a != 0</code> and
   * <code>b</code>, after <code>TrigExpand</code> of multiple angles. The points <code>(s, c)</code>
   * of <code>p(s, c) == 0 &amp;&amp; s^2+c^2 == 1</code> are reduced as a polynomial system, and
   * every point is the family <code>u == ArcTan(c, s) + 2*Pi*C(1)</code>; over the
   * {@link S#Complexes} a complex point is <code>u == -I*Log(c+I*s) + 2*Pi*C(1)</code>, because
   * <code>Cos(u)+I*Sin(u) == E^(I*u)</code>. <code>Sin(x)*Cos(x) == 1/4</code> has four points.
   *
   * @return <code>True</code>, <code>False</code>, the families in the form of
   *         {@link #reducePeriodicEquation(IAST, IExpr, ISymbol, EvalEngine)}, or {@link F#NIL}
   *         if the equation has another form
   */
  @AllowNIL
  private static IExpr reduceSinCosPolynomial(IAST equation, IExpr variable, ISymbol domain,
      EvalEngine engine) {
    if (domain != S.Reals && domain != S.Complexes) {
      return F.NIL;
    }
    IExpr f = engine.evaluate(F.Subtract(equation.arg1(), equation.arg2()));
    IExpr[] substitution = sinCosPolynomial(f, variable, engine);
    if (substitution == null) {
      substitution = sinCosFraction(f, variable, engine);
      if (substitution == null) {
        return F.NIL;
      }
    }
    // the poles of Tan(u), Cot(u), Sec(u), Csc(u)
    final IExpr denominator = substitution.length > 5 ? substitution[5] : F.C1;
    IExpr g = substitution[0];
    IExpr s = substitution[1];
    IExpr c = substitution[2];
    IExpr a = substitution[3];
    IExpr b = substitution[4];
    final boolean reals = domain == S.Reals;
    IExpr points = linearCirclePoints(g, s, c, reals, engine);
    List<IExpr> directAngles = null;
    if (points.isNIL()) {
      // factors of degree 5 and more: the nested reduction would give Root objects only, and
      // may spend its whole time budget on them
      directAngles = highDegreeHalfAngles(g, s, c, reals, engine);
      if (directAngles != null) {
        if (directAngles.isEmpty()) {
          return S.False;
        }
        if (directAngles.size() > MAX_SIN_COS_POINTS) {
          return F.NIL;
        }
        points = S.True;
      }
    }
    if (points.isNIL()) {
      IExpr circle = F.And(F.Equal(g, F.C0), F.Equal(F.Plus(F.Sqr(s), F.Sqr(c)), F.C1));
      points = TimeLimits.callOrNil(engine,
          // c first: the circle and many polynomials give s by a polynomial in c
          () -> engine.evalQuiet(F.Reduce(circle, F.list(c, s), reals ? S.Reals : S.Complexes)),
          MachineProfile.millis(MAX_SIN_COS_MILLIS));
    }
    if (points.isNIL() || !points.isFree(S.Reduce)) {
      return F.NIL;
    }
    if (directAngles == null && points.isTrue()) {
      // p vanishes on the unit circle
      return denominator.isOne() ? S.True : F.NIL;
    }
    if (points.isFalse()) {
      return S.False;
    }
    IAST branches = directAngles != null ? F.CEmptyList
        : points.isOr() ? (IAST) points : F.list(points);
    if (branches.argSize() > MAX_SIN_COS_POINTS) {
      return F.NIL;
    }
    // the angles u of the points, and their numeric values in (-Pi, Pi]
    List<IExpr> angles = new ArrayList<IExpr>(branches.argSize());
    List<Double> angleValues = new ArrayList<Double>(branches.argSize());
    List<Double> angleImaginaryValues = new ArrayList<Double>(branches.argSize());
    // the half-angle roots, factored once for all points
    HalfAngleRoots[] halfAngle = new HalfAngleRoots[1];
    int count = directAngles != null ? directAngles.size() : branches.argSize();
    for (int index = 0; index < count; index++) {
      IExpr angle;
      if (directAngles != null) {
        angle = directAngles.get(index);
      } else {
      IExpr branch = branches.get(index + 1);
      IExpr[] point = circlePoint(branch, s, c, engine);
      if (point == null) {
        return F.NIL;
      }
      IExpr sValue = squareRootRadicals(point[0], engine);
      IExpr cValue = squareRootRadicals(point[1], engine);
      if (isExactReal(sValue, engine) && isExactReal(cValue, engine)) {
        angle = rationalAngle(sValue, cValue, engine);
        if (angle.isNIL() && !(isQuadraticSurd(sValue) && isQuadraticSurd(cValue))) {
          // cube roots or Root objects: the half-angle tangent as a Root object
          angle = halfAngleRoot(halfAngle, g, s, c, sValue, cValue, engine);
        }
        if (angle.isNIL()) {
          angle = inverseAngle(sValue, cValue, engine);
        }
      } else if (reals) {
        return F.NIL;
      } else {
        angle = halfAngleRoot(halfAngle, g, s, c, sValue, cValue, engine).orElseGet(() -> engine
            .evaluate(F.Times(F.CNI, F.Log(F.Plus(cValue, F.Times(F.CI, sValue))))));
      }
      }
      double angleValue;
      double angleImaginary;
      try {
        if (!denominator.isOne()) {
          final IExpr atPoint = F.subst(F.subst(denominator, s, F.Sin(angle)), c, F.Cos(angle));
          final IExpr number = engine.evalN(atPoint);
          if (!number.isNumber()) {
            return F.NIL;
          }
          if (((INumber) number).abs().evalf() < 1.0e-8) {
            if (!engine.evalTrue(F.PossibleZeroQ(atPoint))) {
              return F.NIL;
            }
            continue;
          }
        }
        // the value solves the equation: a numeric check of the whole construction
        IExpr value = engine.evaluate(F.Divide(F.Subtract(angle, b), a));
        IExpr residual = engine.evalN(F.subst(f, variable, value));
        if (!residual.isNumber() || ((INumber) residual).abs().evalf() > 1.0e-8) {
          return F.NIL;
        }
        angleValue = engine.evalN(F.Re(angle)).evalf();
        angleImaginary = engine.evalN(F.Im(angle)).evalf();
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
      angles.add(angle);
      angleValues.add(angleValue);
      angleImaginaryValues.add(angleImaginary);
    }
    if (angles.isEmpty()) {
      return S.False;
    }
    // the smallest period 2*Pi/k under which the points are invariant, e.g. Pi for the points
    // Pi/12, 5*Pi/12, 13*Pi/12 and 17*Pi/12 of `Sin(x)*Cos(x)==1/4`
    final int n = angles.size();
    int k = 1;
    for (int d = n; d >= 2; d--) {
      if (n % d == 0 && isInvariantUnderRotation(angleValues, angleImaginaryValues,
          2 * Math.PI / d)) {
        k = d;
        break;
      }
    }
    double period = 2 * Math.PI / k;
    List<IExpr> values = new ArrayList<IExpr>(n);
    List<Double> sortKeys = new ArrayList<Double>(n);
    for (int i = 0; i < n; i++) {
      double angleValue = angleValues.get(i);
      if (k > 1 && (angleValue <= -period / 2 + 1.0e-12 || angleValue > period / 2 + 1.0e-12)) {
        // a rotation of another point: one representative in the half-open (-period/2, period/2]
        continue;
      }
      IExpr value = engine.evaluate(F.Divide(F.Subtract(angles.get(i), b), a));
      double key;
      try {
        key = engine.evalN(F.Re(value)).evalf();
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
      int index = 0;
      while (index < sortKeys.size() && sortKeys.get(index) < key) {
        index++;
      }
      sortKeys.add(index, key);
      values.add(index, value);
    }
    if (values.size() * k != n) {
      return F.NIL;
    }
    final IExpr constant = F.C(engine.getConstantCounter());
    IExpr shift =
        engine.evaluate(F.Times(F.Divide(F.C2Pi, F.Times(F.ZZ(k), F.Abs(a))), constant));
    IASTAppendable or = F.OrAlloc(values.size());
    for (IExpr value : values) {
      or.append(F.Equal(variable, engine.evaluate(F.Plus(value, shift))));
    }
    return engine.evaluate(F.And(F.Element(constant, S.Integers), or.oneIdentity1()));
  }

  /**
   * The angle in <code>(-Pi, Pi]</code> with the sine <code>s</code> and the cosine <code>c</code>
   * of a point of the unit circle, by the shorter of <code>ArcSin(s)</code> (for <code>c&gt;=0</code>)
   * and <code>ArcCos(c)</code> (with the sign of <code>s</code>).
   */
  private static IExpr inverseAngle(IExpr s, IExpr c, EvalEngine engine) {
    double sValue;
    double cValue;
    try {
      sValue = engine.evalN(s).evalf();
      cValue = engine.evalN(c).evalf();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return engine.evaluate(F.ArcTan(c, s));
    }
    IExpr byCos = F.NIL;
    if (sValue > 1.0e-12 || s.isZero()) {
      byCos = engine.evaluate(F.ArcCos(c));
    } else if (sValue < -1.0e-12) {
      byCos = engine.evaluate(F.Negate(F.ArcCos(c)));
    }
    IExpr bySin = F.NIL;
    if (cValue > 1.0e-12 || c.isZero()) {
      bySin = engine.evaluate(F.ArcSin(s));
    } else if (cValue < -1.0e-12) {
      // Pi-ArcSin(s) in [Pi/2, Pi] for s>=0, -Pi-ArcSin(s) in (-Pi, -Pi/2) for s<0
      bySin = engine.evaluate(F.Subtract(sValue >= 0 || s.isZero() ? S.Pi : F.CNPi, F.ArcSin(s)));
    }
    if (bySin.isPresent() && (byCos.isNIL() || bySin.leafCount() <= byCos.leafCount())) {
      return bySin;
    }
    return byCos.isPresent() ? byCos : engine.evaluate(F.ArcTan(c, s));
  }

  /**
   * Whether the number is built from rational numbers with arithmetic operations and square roots
   * only.
   */
  private static boolean isQuadraticSurd(IExpr x) {
    return x.isFree(e -> e.isAST(S.Root) || (e.isPower() && e.exponent().isRational()
        && !e.exponent().isInteger() && !((IRational) e.exponent()).denominator().equals(F.C2)),
        true);
  }

  /**
   * A value with {@link S#Root} objects in square roots only, e.g.
   * <code>Root(-1+#1^2+#1^4&amp;,2,0)</code> as <code>Sqrt(1/2*(-1+Sqrt(5)))</code>, so that its
   * angle is found exactly; otherwise the value itself.
   */
  private static IExpr squareRootRadicals(IExpr value, EvalEngine engine) {
    if (value.isFree(x -> x.isAST(S.Root), true)) {
      return value;
    }
    IExpr radicals = engine.evalQuiet(F.ToRadicals(value));
    if (radicals.isFree(x -> x.isAST(S.Root) || x.isAST(S.ToRadicals), true)
        && radicals.isFree(x -> x.isInexactNumber(), true) && isQuadraticSurd(radicals)) {
      return radicals;
    }
    return value;
  }

  /**
   * The angles <code>2*ArcTan(Root(h, k))</code> of the points of <code>g == 0</code> on the unit
   * circle, and <code>Pi</code> if <code>(0, -1)</code> is one of them, where every irreducible
   * factor <code>h</code> of the half-angle polynomial of {@link HalfAngleRoots} has a degree of 5
   * or more. Over the reals only the real roots of the factors are taken.
   *
   * @return <code>null</code> if a factor has a degree below 5 or above
   *         {@link #MAX_HALF_ANGLE_DEGREE}, or the polynomial doesn't factor
   */
  private static List<IExpr> highDegreeHalfAngles(IExpr g, IExpr s, IExpr c, boolean reals,
      EvalEngine engine) {
    try {
      ISymbol t = F.Dummy("t");
      IExpr h = halfAnglePolynomial(g, s, c, t, engine);
      if (h.isZero() || h.isFree(t)) {
        return null;
      }
      IExpr factors = engine.evaluate(F.FactorList(h));
      if (!factors.isList()) {
        return null;
      }
      List<IExpr> functions = new ArrayList<IExpr>();
      List<Integer> rootCounts = new ArrayList<Integer>();
      for (IExpr factorPair : (IAST) factors) {
        if (!factorPair.isList2()) {
          return null;
        }
        IExpr factor = factorPair.first();
        int degree = engine.evaluate(F.Exponent(factor, t)).toIntDefault();
        if (degree < 1) {
          continue;
        }
        if (degree < 5 || degree > MAX_HALF_ANGLE_DEGREE) {
          return null;
        }
        int roots = reals ? engine.evaluate(F.binaryAST2(S.CountRoots, factor, t)).toIntDefault() : degree;
        if (roots < 0) {
          return null;
        }
        functions.add(F.Function(F.subst(factor, t, F.Slot1)));
        rootCounts.add(roots);
      }
      List<IExpr> angles = new ArrayList<IExpr>();
      if (engine.evaluate(F.subst(g, F.list(F.Rule(s, F.C0), F.Rule(c, F.CN1)))).isZero()) {
        // the point (0, -1) at the angle Pi has no half-angle tangent
        angles.add(S.Pi);
      }
      for (int i = 0; i < functions.size(); i++) {
        for (int k = 1; k <= rootCounts.get(i); k++) {
          angles.add(engine.evaluate(F.Times(F.C2, F.ArcTan(F.Root(functions.get(i), F.ZZ(k))))));
        }
      }
      return angles;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
  }

  /**
   * The numerator of <code>g(2*t/(1+t^2), (1-t^2)/(1+t^2))</code>: its roots are the tangents
   * <code>t == Tan(u/2)</code> of the points <code>(Sin(u), Cos(u))</code> of <code>g == 0</code>
   * other than <code>(0, -1)</code>.
   */
  private static IExpr halfAnglePolynomial(IExpr g, IExpr s, IExpr c, ISymbol t,
      EvalEngine engine) {
    IExpr square = F.Plus(F.C1, F.Sqr(t));
    IExpr substituted = F.subst(g, F.list(F.Rule(s, F.Divide(F.Times(F.C2, t), square)),
        F.Rule(c, F.Divide(F.Subtract(F.C1, F.Sqr(t)), square))));
    return engine.evaluate(F.Numerator(F.Together(substituted)));
  }

  /** The largest degree of a factor of the half-angle polynomial whose roots are tried. */
  private static final int MAX_HALF_ANGLE_DEGREE = 32;

  /**
   * The roots <code>t</code> of the numerator of <code>g(2*t/(1+t^2), (1-t^2)/(1+t^2))</code> as
   * {@link S#Root} objects of its irreducible factors, with their numeric values. A point
   * <code>(s0, c0)</code> of <code>g == 0</code> on the unit circle other than <code>(0, -1)</code>
   * has <code>t == Tan(u/2) == s0/(1+c0)</code> among them.
   */
  private static final class HalfAngleRoots {
    final List<IExpr> roots = new ArrayList<IExpr>();
    final List<org.hipparchus.complex.Complex> values =
        new ArrayList<org.hipparchus.complex.Complex>();

    /** The roots, or <code>null</code> if a factor is too large or a root has no value. */
    static HalfAngleRoots of(IExpr g, IExpr s, IExpr c, EvalEngine engine) {
      try {
        ISymbol t = F.Dummy("t");
        IExpr h = halfAnglePolynomial(g, s, c, t, engine);
        IExpr factors = engine.evaluate(F.FactorList(h));
        if (!factors.isList()) {
          return null;
        }
        HalfAngleRoots result = new HalfAngleRoots();
        for (IExpr factorPair : (IAST) factors) {
          if (!factorPair.isList2()) {
            return null;
          }
          IExpr factor = factorPair.first();
          int degree = engine.evaluate(F.Exponent(factor, t)).toIntDefault();
          if (degree < 1) {
            continue;
          }
          if (degree > MAX_HALF_ANGLE_DEGREE) {
            return null;
          }
          IExpr function = F.Function(F.subst(factor, t, F.Slot1));
          for (int k = 1; k <= degree; k++) {
            IExpr root = engine.evaluate(F.Root(function, k));
            result.roots.add(root);
            result.values.add(engine.evalN(root).evalfc());
          }
        }
        return result;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return null;
      }
    }
  }

  /**
   * The angle <code>2*ArcTan(Root(h, k))</code> of the point <code>(s0, c0)</code> of the unit
   * circle: the root of {@link HalfAngleRoots} which is numerically equal to
   * <code>t == Tan(u/2) == s0/(1+c0)</code>.
   *
   * @param halfAngle the roots, computed on the first call for the polynomial <code>g</code>
   * @return {@link F#NIL} for the point <code>(0, -1)</code> or if no root is found
   */
  @AllowNIL
  private static IExpr halfAngleRoot(HalfAngleRoots[] halfAngle, IExpr g, IExpr s, IExpr c,
      IExpr sValue, IExpr cValue, EvalEngine engine) {
    try {
      org.hipparchus.complex.Complex s0 = engine.evalN(sValue).evalfc();
      org.hipparchus.complex.Complex c0 = engine.evalN(cValue).evalfc();
      org.hipparchus.complex.Complex denominator = c0.add(1.0);
      if (denominator.norm() < 1.0e-8) {
        return F.NIL;
      }
      org.hipparchus.complex.Complex t0 = s0.divide(denominator);
      if (halfAngle[0] == null) {
        halfAngle[0] = HalfAngleRoots.of(g, s, c, engine);
        if (halfAngle[0] == null) {
          // don't try again for the next point
          halfAngle[0] = new HalfAngleRoots();
        }
      }
      HalfAngleRoots roots = halfAngle[0];
      for (int i = 0; i < roots.roots.size(); i++) {
        if (roots.values.get(i).subtract(t0).norm() < 1.0e-8 * (1.0 + t0.norm())) {
          return engine.evaluate(F.Times(F.C2, F.ArcTan(roots.roots.get(i))));
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  /**
   * Whether the rotation by <code>shift</code> maps the angles onto themselves. A rotation changes
   * the real part of an angle only, so the imaginary parts must agree.
   *
   * @param angles the real parts of the angles
   * @param imaginaryParts the imaginary parts of the angles
   */
  private static boolean isInvariantUnderRotation(List<Double> angles,
      List<Double> imaginaryParts, double shift) {
    for (int i = 0; i < angles.size(); i++) {
      double angle = angles.get(i);
      boolean found = false;
      for (int j = 0; j < angles.size(); j++) {
        double d = Math.IEEEremainder(angle + shift - angles.get(j), 2 * Math.PI);
        if (Math.abs(d) < 1.0e-9
            && Math.abs(imaginaryParts.get(i) - imaginaryParts.get(j)) < 1.0e-9) {
          found = true;
          break;
        }
      }
      if (!found) {
        return false;
      }
    }
    return true;
  }

  /** The largest number of points in one common period which {@link #mergePeriodicFamilies} merges. */
  private static final int MAX_MERGED_POINTS = 64;

  /**
   * An {@link S#Or} of periodic families <code>x == v + r*Pi*C(1)</code> of one variable, each with
   * the condition <code>C(1) &isin; Integers</code> and a positive rational <code>r</code>, as one
   * family with the smallest common period. <code>Sin(x)^4+Cos(x)^4==5/8</code> factors into
   * four families of the period <code>2*Pi</code>, whose eight points per period repeat after
   * <code>Pi/2</code>: <code>x==-Pi/6+Pi/2*C(1)||x==Pi/6+Pi/2*C(1)</code>.
   *
   * @return the merged family, or <code>result</code> if it has another form
   */
  private static IExpr mergePeriodicFamilies(IExpr result, EvalEngine engine) {
    if (!result.isOr()) {
      return result;
    }
    IExpr variable = null;
    IExpr parameter = null;
    List<IExpr> points = new ArrayList<IExpr>();
    List<Double> pointValues = new ArrayList<Double>();
    List<IRational> periods = new ArrayList<IRational>();
    try {
      for (IExpr block : (IAST) result) {
        if (!block.isAnd() || block.argSize() != 2) {
          return result;
        }
        IExpr element = block.first();
        if (!element.isAST(S.Element, 3) || element.second() != S.Integers
            || !element.first().isAST(S.C, 2)) {
          return result;
        }
        if (parameter == null) {
          parameter = element.first();
        } else if (!parameter.equals(element.first())) {
          return result;
        }
        IAST equations = block.second().isOr() ? (IAST) block.second() : F.list(block.second());
        for (IExpr equation : equations) {
          if (!equation.isAST(S.Equal, 3) || !equation.first().isVariable()) {
            return result;
          }
          if (variable == null) {
            variable = equation.first();
          } else if (!variable.equals(equation.first())) {
            return result;
          }
          IExpr family = equation.second();
          IExpr value = engine.evaluate(F.subst(family, parameter, F.C0));
          IExpr slope = engine.evaluate(
              F.Divide(F.Subtract(F.subst(family, parameter, F.C1), value), S.Pi));
          if (!value.isFree(parameter, true) || !slope.isRational() || !slope.isPositive()
              || !engine.evaluate(F.Subtract(family, F.Plus(value, F.Times(slope, S.Pi, parameter))))
                  .isZero()) {
            return result;
          }
          org.hipparchus.complex.Complex z = engine.evalN(value).evalfc();
          if (Math.abs(z.getImaginary()) > 1.0e-12) {
            return result;
          }
          points.add(value);
          pointValues.add(z.getReal());
          periods.add((IRational) slope);
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return result;
    }
    // the common period L*Pi, L the least common multiple of the rational slopes
    BigInteger numerator = BigInteger.ONE;
    BigInteger denominator = BigInteger.ZERO;
    for (IRational period : periods) {
      BigInteger n = period.toBigNumerator();
      BigInteger d = period.toBigDenominator();
      numerator = numerator.divide(numerator.gcd(n)).multiply(n);
      denominator = denominator.gcd(d);
    }
    IRational common = F.QQ(F.ZZ(numerator), F.ZZ(denominator));
    double commonValue = common.doubleValue() * Math.PI;
    List<IExpr> exact = new ArrayList<IExpr>();
    List<Double> numeric = new ArrayList<Double>();
    for (int i = 0; i < points.size(); i++) {
      IRational ratio = common.divideBy(periods.get(i));
      int copies = ratio.toIntDefault();
      if (copies <= 0 || exact.size() + copies > MAX_MERGED_POINTS) {
        return result;
      }
      for (int j = 0; j < copies; j++) {
        double x = pointValues.get(i) + j * periods.get(i).doubleValue() * Math.PI;
        double reduced = x - commonValue * Math.floor(x / commonValue);
        boolean known = false;
        for (double y : numeric) {
          if (Math.abs(Math.IEEEremainder(reduced - y, commonValue)) < 1.0e-9) {
            known = true;
            break;
          }
        }
        if (!known) {
          exact.add(engine.evaluate(F.Plus(points.get(i), F.Times(F.ZZ(j), periods.get(i), S.Pi))));
          numeric.add(reduced);
        }
      }
    }
    final int n = numeric.size();
    int k = 1;
    for (int d = n; d >= 2; d--) {
      if (n % d == 0 && isPeriodic(numeric, commonValue / d, commonValue)) {
        k = d;
        break;
      }
    }
    IRational period = common.divideBy(F.ZZ(k));
    double periodValue = commonValue / k;
    List<IExpr> representatives = new ArrayList<IExpr>();
    List<Double> keys = new ArrayList<Double>();
    for (int i = 0; i < n; i++) {
      double x = numeric.get(i);
      double m = Math.floor((x + periodValue / 2 - 1.0e-12) / periodValue);
      double key = x - m * periodValue;
      if (key <= -periodValue / 2 + 1.0e-12 || key > periodValue / 2 + 1.0e-12) {
        return result;
      }
      boolean known = false;
      for (double y : keys) {
        if (Math.abs(key - y) < 1.0e-9) {
          known = true;
          break;
        }
      }
      if (known) {
        continue;
      }
      // the exact point moved into the window by whole periods, exact and numeric agree mod L*Pi
      double shift = (pointValueOf(exact.get(i), engine) - key) / periodValue;
      long multiple = Math.round(shift);
      if (Math.abs(shift - multiple) > 1.0e-6) {
        return result;
      }
      IExpr representative =
          engine.evaluate(F.Subtract(exact.get(i), F.Times(F.ZZ(multiple), period, S.Pi)));
      int index = 0;
      while (index < keys.size() && keys.get(index) < key) {
        index++;
      }
      keys.add(index, key);
      representatives.add(index, representative);
    }
    if (representatives.size() * k != n) {
      return result;
    }
    IASTAppendable or = F.OrAlloc(representatives.size());
    for (IExpr representative : representatives) {
      or.append(F.Equal(variable,
          engine.evaluate(F.Plus(representative, F.Times(period, S.Pi, parameter)))));
    }
    return engine.evaluate(F.And(F.Element(parameter, S.Integers), or.oneIdentity1()));
  }

  private static double pointValueOf(IExpr point, EvalEngine engine) {
    return engine.evalN(point).evalf();
  }

  /** Whether the points modulo <code>common</code> are invariant under the shift. */
  private static boolean isPeriodic(List<Double> points, double shift, double common) {
    for (double x : points) {
      boolean found = false;
      for (double y : points) {
        if (Math.abs(Math.IEEEremainder(x + shift - y, common)) < 1.0e-9) {
          found = true;
          break;
        }
      }
      if (!found) {
        return false;
      }
    }
    return true;
  }

  /** The largest denominator of a rational multiple of Pi which is tried as an angle. */
  private static final int MAX_ANGLE_DENOMINATOR = 120;

  /**
   * The angle <code>r*Pi</code> in <code>(-Pi, Pi]</code> with a rational <code>r</code> whose
   * sine and cosine are exactly <code>s</code> and <code>c</code>, checked by
   * <code>RootReduce</code>.
   *
   * @return {@link F#NIL} if there is no such angle with a small denominator
   */
  @AllowNIL
  private static IExpr rationalAngle(IExpr s, IExpr c, EvalEngine engine) {
    double ratio;
    try {
      ratio = Math.atan2(engine.evalN(s).evalf(), engine.evalN(c).evalf()) / Math.PI;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
    for (int q = 1; q <= MAX_ANGLE_DENOMINATOR; q++) {
      long p = Math.round(ratio * q);
      if (Math.abs(ratio * q - p) > 1.0e-9 * q) {
        continue;
      }
      IExpr angle = engine.evaluate(F.Times(F.QQ(p, q), S.Pi));
      IExpr sDifference = engine.evalQuiet(F.RootReduce(F.Subtract(F.Sin(angle), s)));
      IExpr cDifference = engine.evalQuiet(F.RootReduce(F.Subtract(F.Cos(angle), c)));
      return sDifference.isZero() && cDifference.isZero() ? angle : F.NIL;
    }
    return F.NIL;
  }

  /**
   * The points of <code>p == 0</code> on the unit circle <code>s^2+c^2 == 1</code> for a
   * polynomial <code>p == a1*v+a0</code> of degree 1 in one of the variables <code>v</code>, with
   * <code>a1</code> and <code>a0</code> polynomials in the other variable <code>w</code>: the
   * values of <code>w</code> are the roots of the resultant <code>a0^2+a1^2*(w^2-1)</code>, and
   * <code>v == -a0/a1</code> at each of them.
   *
   * @return <code>False</code>, the disjunction of the points <code>w==w0 &amp;&amp; v==v0</code>,
   *         or {@link F#NIL} if <code>p</code> isn't of that form or <code>a1</code> vanishes at a
   *         root
   */
  @AllowNIL
  private static IExpr linearCirclePoints(IExpr p, IExpr s, IExpr c, boolean reals,
      EvalEngine engine) {
    IExpr v;
    IExpr w;
    if (engine.evaluate(F.Exponent(p, s)).isOne()) {
      v = s;
      w = c;
    } else if (engine.evaluate(F.Exponent(p, c)).isOne()) {
      v = c;
      w = s;
    } else {
      return F.NIL;
    }
    IExpr a1 = engine.evaluate(F.Coefficient(p, v, F.C1));
    IExpr a0 = engine.evaluate(F.Coefficient(p, v, F.C0));
    IExpr resultant = engine.evaluate(F.Expand(
        F.Plus(F.Sqr(a0), F.Times(F.Sqr(a1), F.Subtract(F.Sqr(w), F.C1)))));
    if (resultant.isZero() || resultant.isFree(w)) {
      return F.NIL;
    }
    IExpr roots = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(
            F.Reduce(F.Equal(resultant, F.C0), w, reals ? S.Reals : S.Complexes)),
        MachineProfile.millis(MAX_SIN_COS_MILLIS));
    if (roots.isNIL() || !roots.isFree(S.Reduce)) {
      return F.NIL;
    }
    if (roots.isFalse()) {
      return S.False;
    }
    IAST disjuncts = roots.isOr() ? (IAST) roots : F.list(roots);
    IASTAppendable points = F.OrAlloc(disjuncts.argSize());
    for (IExpr disjunct : disjuncts) {
      if (!disjunct.isEqual() || !disjunct.first().equals(w)) {
        return F.NIL;
      }
      IExpr w0 = disjunct.second();
      IExpr a1Value = engine.evaluate(F.subst(a1, w, w0));
      IExpr a1Reduced = a1Value.isNumber() ? a1Value : engine.evalQuiet(F.RootReduce(a1Value));
      if (!a1Reduced.isNumber() && !a1Reduced.isAST(S.Root)) {
        // undecided whether a1 vanishes
        return F.NIL;
      }
      if (a1Reduced.isZero()) {
        // v isn't given by the other variable at this root
        return F.NIL;
      }
      IExpr v0 = engine.evaluate(F.Divide(F.Negate(F.subst(a0, w, w0)), a1Value));
      if (!w0.isFree(x -> x.isInexactNumber(), true)
          || !v0.isFree(x -> x.isInexactNumber(), true)) {
        // an approximate root decides neither the point nor whether it is real
        return F.NIL;
      }
      if (reals && !isExactReal(v0, engine)) {
        if (!isNumericallyNonReal(v0, engine)) {
          // undecided whether the point is real
          return F.NIL;
        }
        continue;
      }
      points.append(F.And(F.Equal(w, w0), F.Equal(v, v0)));
    }
    return points.isAST0() ? S.False : points.oneIdentity1();
  }

  /**
   * The polynomial <code>p(s, c)</code> of <code>f == p(Sin(a*x+b), Cos(a*x+b))</code>.
   *
   * @return <code>{p, s, c, a, b}</code>, or <code>null</code> if <code>f</code> isn't of that form
   */
  private static IExpr[] sinCosPolynomial(IExpr f, IExpr variable, EvalEngine engine) {
    return sinCosPolynomial(f, variable, false, engine);
  }

  /**
   * The numerator <code>p(s, c)</code> and the denominator <code>q(s, c)</code> of a polynomial
   * <code>f</code> in <code>Sin(u), Cos(u), Tan(u), Cot(u), Sec(u), Csc(u)</code>.
   *
   * @return <code>{p, s, c, a, b, q}</code>, or <code>null</code> if <code>f</code> isn't of that
   *         form
   */
  private static IExpr[] sinCosFraction(IExpr f, IExpr variable, EvalEngine engine) {
    return f.isFree(x -> isFunctionWithPoles(x), false) ? null
        : sinCosPolynomial(f, variable, true, engine);
  }

  private static boolean isFunctionWithPoles(IExpr x) {
    return x.isTan() || x.isAST(S.Cot, 2) || x.isAST(S.Sec, 2) || x.isAST(S.Csc, 2);
  }

  private static IExpr[] sinCosPolynomial(IExpr f, IExpr variable, boolean poles,
      EvalEngine engine) {
    IExpr[] argument = new IExpr[1];
    if (!collectSinCosArgument(f, variable, argument, poles)) {
      IExpr expanded = engine.evaluate(F.TrigExpand(f));
      argument[0] = null;
      if (!collectSinCosArgument(expanded, variable, argument, poles)) {
        return null;
      }
      f = expanded;
    }
    if (argument[0] == null) {
      return null;
    }
    IExpr u = argument[0];
    IExpr[] linear = linearCoefficients(u, variable, engine);
    if (linear == null) {
      return null;
    }
    IExpr b = linear[0];
    IExpr a = linear[1];
    if (a.isZero() || !isExactReal(a, engine) || !isExactReal(b, engine)) {
      return null;
    }
    // not dummy symbols, whose polynomials get numeric roots instead of Root objects
    ISymbol s = new Symbol("s", CIRCLE_CONTEXT);
    ISymbol c = new Symbol("c", CIRCLE_CONTEXT);
    IExpr g = f.replaceAll(x -> {
      if (x.isSin() && x.first().equals(u)) {
        return s;
      }
      if (x.isCos() && x.first().equals(u)) {
        return c;
      }
      if (poles && isFunctionWithPoles(x) && x.first().equals(u)) {
        return x.isTan() ? F.Divide(s, c)
            : x.isAST(S.Cot, 2) ? F.Divide(c, s) : F.Power(x.isAST(S.Sec, 2) ? c : s, F.CN1);
      }
      return F.NIL;
    }).orElse(f);
    IExpr denominator = F.C1;
    if (poles) {
      final IExpr fraction = engine.evaluate(F.Together(g));
      g = engine.evaluate(F.Numerator(fraction));
      denominator = engine.evaluate(F.Denominator(fraction));
      if (!denominator.isPolynomial(F.list(s, c))) {
        return null;
      }
    }
    g = engine.evaluate(F.Expand(g));
    IAST sc = F.list(s, c);
    if (!g.isFree(variable) || !g.isPolynomial(sc) || (g.isFree(s) && g.isFree(c))) {
      return null;
    }
    for (IExpr symbol : new VariablesSet(g).getVarList()) {
      if (!symbol.equals(s) && !symbol.equals(c)) {
        return null;
      }
    }
    return poles ? new IExpr[] {g, s, c, a, b, denominator} : new IExpr[] {g, s, c, a, b};
  }

  /**
   * Whether every occurrence of <code>variable</code> in <code>expr</code> is the argument of a
   * <code>Sin</code> or <code>Cos</code> in sums, products and powers with non negative integer
   * exponents, and all these arguments are equal: the argument is stored in
   * <code>argument[0]</code>. With <code>poles</code> also <code>Tan, Cot, Sec, Csc</code> are
   * allowed.
   */
  private static boolean collectSinCosArgument(IExpr expr, IExpr variable, IExpr[] argument,
      boolean poles) {
    if (expr.isFree(variable)) {
      return true;
    }
    if (expr.isSin() || expr.isCos() || poles && isFunctionWithPoles(expr)) {
      if (argument[0] == null) {
        argument[0] = expr.first();
        return true;
      }
      return argument[0].equals(expr.first());
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(arg -> collectSinCosArgument(arg, variable, argument, poles));
    }
    if (expr.isPower() && expr.exponent().isInteger() && !expr.exponent().isNegative()) {
      return collectSinCosArgument(expr.base(), variable, argument, poles);
    }
    return false;
  }

  /** The values <code>{s, c}</code> of a point of the unit circle, or <code>null</code>. */
  private static IExpr[] circlePoint(IExpr branch, IExpr s, IExpr c, EvalEngine engine) {
    if (!branch.isAnd() || branch.argSize() != 2) {
      return null;
    }
    IExpr sValue = F.NIL;
    IExpr cValue = F.NIL;
    for (int pass = 0; pass < 2; pass++) {
      for (IExpr equation : (IAST) branch) {
        if (!equation.isEqual()) {
          return null;
        }
        IExpr value = equation.second();
        if (sValue.isPresent()) {
          value = F.subst(value, s, sValue);
        }
        if (cValue.isPresent()) {
          value = F.subst(value, c, cValue);
        }
        value = engine.evaluate(value);
        if (!value.isFree(s) || !value.isFree(c)) {
          continue;
        }
        if (equation.first().equals(s)) {
          sValue = value;
        } else if (equation.first().equals(c)) {
          cValue = value;
        } else {
          return null;
        }
      }
    }
    if (sValue.isNIL() || cValue.isNIL() || !sValue.isNumericFunction(true)
        || !cValue.isNumericFunction(true) || !sValue.isFree(x -> x.isInexactNumber(), true)
        || !cValue.isFree(x -> x.isInexactNumber(), true)) {
      // an approximate point isn't a solution
      return null;
    }
    return new IExpr[] {sValue, cValue};
  }

  /** Whether the numeric value of the exact number has an imaginary part clearly away from 0. */
  private static boolean isNumericallyNonReal(IExpr value, EvalEngine engine) {
    try {
      org.hipparchus.complex.Complex z = engine.evalN(value).evalfc();
      return Math.abs(z.getImaginary()) > 1.0e-8 * (1.0 + z.norm());
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /** Whether the exact number is real: its imaginary part is <code>0</code>. */
  private static boolean isExactReal(IExpr value, EvalEngine engine) {
    if (!value.isNumericFunction(true) || !value.isFree(x -> x.isInexactNumber(), true)) {
      return false;
    }
    if (value.isReal()) {
      return true;
    }
    if (value.isRealResult()) {
      return true;
    }
    return engine.evaluate(F.Im(value)).isZero();
  }

  /**
   * Rewrite <code>a*Sin(u) + b*Cos(u)</code> as the single term
   * <code>Sqrt(a^2+b^2)*Sin(u+ArcTan(a,b))</code>, so that an equation which mixes both functions
   * has one periodic term and can be inverted.
   *
   * @param f the left hand side of the equation <code>f == 0</code>
   * @param variable the variable of the reduction
   * @param engine the evaluation engine
   * @return the rewritten expression or {@link F#NIL} if <code>f</code> has no such pair
   */
  private static IExpr combineLinearSinCos(IExpr f, IExpr variable, EvalEngine engine) {
    if (!f.isPlus()) {
      return F.NIL;
    }
    IAST plusAST = (IAST) f;
    IExpr argument = F.NIL;
    IExpr sinCoefficient = F.NIL;
    IExpr cosCoefficient = F.NIL;
    IASTAppendable rest = F.PlusAlloc(plusAST.size());
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr term = plusAST.get(i);
      if (term.isFree(variable)) {
        rest.append(term);
        continue;
      }
      IExpr coefficient = F.C1;
      IExpr function = term;
      if (term.isTimes()) {
        IAST[] timesFilter = ((IAST) term).filter(x -> x.isFree(variable));
        coefficient = timesFilter[0].oneIdentity1();
        function = timesFilter[1].oneIdentity1();
      }
      if (!function.isSin() && !function.isCos()) {
        return F.NIL;
      }
      if (argument.isNIL()) {
        argument = function.first();
      } else if (!argument.equals(function.first())) {
        return F.NIL;
      }
      if (function.isSin()) {
        if (sinCoefficient.isPresent()) {
          return F.NIL;
        }
        sinCoefficient = coefficient;
      } else {
        if (cosCoefficient.isPresent()) {
          return F.NIL;
        }
        cosCoefficient = coefficient;
      }
    }
    if (sinCoefficient.isNIL() || cosCoefficient.isNIL()) {
      return F.NIL;
    }
    // a*Sin(u)+b*Cos(u) == R*Sin(u+phi) with R*Cos(phi) == a and R*Sin(phi) == b
    IExpr r = engine.evaluate(F.Sqrt(F.Plus(F.Sqr(sinCoefficient), F.Sqr(cosCoefficient))));
    IExpr phi = engine.evaluate(F.ArcTan(sinCoefficient, cosCoefficient));
    if (!r.isFree(variable) || !phi.isFree(variable) || phi.isIndeterminate()) {
      return F.NIL;
    }
    IExpr turns = engine.evaluate(F.Divide(phi, S.Pi));
    if (turns.isRational() && turns.isNegative()) {
      // R*Sin(u+phi) == -R*Cos(u+phi+Pi/2), not evaluated to the normal form of the shift: the
      // zeros are u == -phi-Pi and u == -phi
      return F.Plus(
          F.Times(engine.evaluate(F.Negate(r)),
              F.Cos(engine.evaluate(F.Plus(argument, phi, F.CPiHalf)))),
          engine.evaluate(rest.oneIdentity0()));
    }
    return engine.evaluate(F.Plus(F.Times(r, F.Sin(F.Plus(argument, phi))), rest.oneIdentity0()));
  }

  /** @see RadicalEquation#roots */
  private static @AllowNIL IAST radicalRoots(IExpr f, IExpr variable, boolean reals,
      EvalEngine engine) {
    return RadicalEquation.roots(f, variable, reals, polynomial -> RootsFunctions
        .rootsOfVariable(polynomial, F.C1, F.list(variable), false, engine), engine);
  }

  /**
   * Reduce an equation <code>amplitude*u^(1/q) + rest == 0</code> whose only variable-dependent
   * term is a radical: the equation <code>u^(1/q) == v</code> is inverted as <code>u == v^q</code>
   * and every solution is verified against the equation, because the principal root
   * <code>u^(1/q)</code> takes only one of the <code>q</code> values of <code>v</code>.
   *
   * @param equation an {@link S#Equal} equation
   * @param variable the variable to solve for
   * @param domain the reduction domain ({@link S#Reals} or {@link S#Complexes})
   * @param engine the evaluation engine
   * @return the reduced expression or {@link F#NIL} if the equation isn't a supported radical
   *         equation
   */
  private static IExpr reduceRadicalEquation(IAST equation, IExpr variable, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    IExpr f = engine.evaluate(F.Subtract(equation.arg1(), equation.arg2()));
    if (f.isFree(variable) || f.isPolynomial(variable)) {
      return F.NIL;
    }
    IAST plusAST = f.isPlus() ? (IAST) f : F.Plus(f);
    IExpr radicalTerm = F.NIL;
    IASTAppendable restParts = F.PlusAlloc(plusAST.size());
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr term = plusAST.get(i);
      if (term.isFree(variable)) {
        restParts.append(term);
      } else if (radicalTerm.isNIL()) {
        radicalTerm = term;
      } else {
        return F.NIL;
      }
    }
    if (radicalTerm.isNIL()) {
      return F.NIL;
    }

    // amplitude * u^(1/q)
    IExpr amplitude = F.C1;
    IExpr power = radicalTerm;
    if (radicalTerm.isTimes()) {
      IAST[] timesFilter = ((IAST) radicalTerm).filter(x -> x.isFree(variable));
      amplitude = timesFilter[0].oneIdentity1();
      power = timesFilter[1].oneIdentity1();
    }
    if (!power.isPower() || !power.exponent().isRational()) {
      return F.NIL;
    }
    IRational exponent = (IRational) power.exponent();
    if (!exponent.numerator().isOne()) {
      // only a pure root has a unique inverse
      return F.NIL;
    }
    int q = exponent.denominator().toIntDefault();
    if (F.isNotPresent(q) || q < 2) {
      return F.NIL;
    }

    // u^(1/q) == v => u == v^q
    IExpr v = engine.evaluate(F.Divide(F.Negate(restParts.oneIdentity0()), amplitude));
    IExpr inverted = reduceRecursive(F.Equal(power.base(), engine.evaluate(F.Power(v, F.ZZ(q)))),
        variable, domain, options, engine);
    if (!v.isNumericFunction() || !amplitude.isNumericFunction()) {
      // a value which depends on a parameter can't be verified by substituting it. Over the reals
      // the principal root u^(1/q) is real exactly for u>=0 and then it is >=0, so u^(1/q)==v is
      // v>=0 && u==v^q; over the complexes its argument lies in the sector -Pi/q<Arg(v)<=Pi/q.
      if (!amplitude.isNumericFunction() || inverted.isNIL() || !inverted.isFree(S.Reduce)) {
        return F.NIL;
      }
      if (domain != S.Reals) {
        return inverted.isFalse() ? inverted : F.And(principalRootCondition(v, q), inverted);
      }
      return engine.evaluate(F.And(F.GreaterEqual(v, F.C0), inverted));
    }
    return verifiedSolutions(inverted, f, variable, engine);
  }

  /** The condition for a value <code>v</code> of the principal root <code>u^(1/q)</code>. */
  private static IExpr principalRootCondition(IExpr v, int q) {
    if (v.isTimes() && v.first().isPositive()) {
      // a positive factor doesn't change the argument
      v = v.rest().oneIdentity1();
    }
    if (q == 2) {
      final IExpr w = v.isTimes() && v.first().isMinusOne() ? v.rest().oneIdentity1() : v;
      return F.Or(F.Greater(F.Re(v), F.C0),
          F.And(F.Equal(F.Re(w), F.C0), F.GreaterEqual(F.Im(v), F.C0)));
    }
    final IExpr limit = F.Times(F.QQ(1, q), S.Pi);
    return F.And(F.Less(F.Negate(limit), F.Arg(v)), F.LessEqual(F.Arg(v), limit));
  }

  /**
   * Reduce an equation with several terms which contain the variable, some of them in a radical.
   * Over the reals <code>Sqrt(u)==v</code> is <code>v&gt;=0 &amp;&amp; u==v^2</code> also where the
   * equation has a parameter or holds on an interval: <code>Sqrt(x^2)==x</code> is
   * <code>x&gt;=0</code>.
   *
   * @return {@link F#NIL} if the equation isn't of this kind or isn't solved
   * @see RadicalEquation
   */
  @AllowNIL
  private static IExpr reduceByRadicalElimination(IAST equation, IExpr variable, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    if (domain != S.Reals && domain != S.Complexes) {
      return F.NIL;
    }
    final IExpr f = engine.evaluate(F.Subtract(equation.arg1(), equation.arg2()));
    IAST roots = radicalRoots(f, variable, domain == S.Reals, engine);
    if (roots.isNIL() && domain == S.Complexes) {
      // Log(x)-Log(5-x)==I*Pi
      roots = LogarithmicEquation.roots(f, variable, polynomial -> RootsFunctions
          .rootsOfVariable(polynomial, F.C1, F.list(variable), false, engine), engine);
      if (roots.isNIL()) {
        final IExpr argument = LogarithmicEquation.identity(f, variable, engine);
        if (argument.isPresent()) {
          return reduceRecursive(F.Unequal(argument, F.C0), variable, domain, options, engine);
        }
      }
    }
    if (roots.isPresent()) {
      return engine.evaluate(
          roots.map(root -> F.Equal(variable, root), 1).setAtCopy(0, S.Or));
    }
    if (domain != S.Reals || !f.isPlus()) {
      return F.NIL;
    }
    final IAST sum = (IAST) f;
    final int position = sum.indexOf(term -> !term.isFree(variable, true)
        && !isRationalFunctionOf(term, variable));
    if (position < 1) {
      return F.NIL;
    }
    final IExpr term = sum.get(position);
    IExpr amplitude = F.C1;
    IExpr power = term;
    if (term.isTimes()) {
      final IAST[] parts = ((IAST) term).filter(factor -> factor.isNumericFunction(true));
      amplitude = parts[0].oneIdentity1();
      power = parts[1].oneIdentity1();
    }
    final IExpr rest = engine.evaluate(sum.removeAtCopy(position));
    if (!power.isPower() || !power.exponent().isFraction()
        || !((IRational) power.exponent()).numerator().isOne()
        || !isRationalFunctionOf(power.base(), variable) || !isRationalFunctionOf(rest, variable)) {
      return F.NIL;
    }
    final IExpr value = engine.evaluate(F.Divide(F.Negate(rest), amplitude));
    final IExpr index = ((IRational) power.exponent()).denominator();
    final IExpr condition = engine.evaluate(F.And(F.GreaterEqual(value, F.C0),
        F.Equal(F.Together(F.Subtract(power.base(), F.Power(value, index))), F.C0)));
    if (condition.isTrue() || condition.isFalse()) {
      return condition;
    }
    final IExpr reduced = reduceRecursive(condition, variable, S.Reals, options, engine);
    return isSolvedForParameters(reduced, variable) ? reduced : F.NIL;
  }

  /**
   * Reduce a condition over the reals whose relations contain a root of the variable. Every order
   * relation with a root <code>R</code> - and every equation with a real odd root
   * <code>Surd(u,q)</code> - is rewritten into conditions without <code>R</code>, see
   * {@link #rewriteRadicalRelation(IAST, IExpr, EvalEngine)}, and the result is reduced again,
   * which removes the next root: <code>Sqrt(Sqrt(x)-3)&gt;=0</code> becomes
   * <code>Sqrt(x)-3&gt;=0</code> and then <code>x&gt;=9</code>.
   *
   * @param expr the condition of the reduction
   * @param variable the (single, real) variable
   * @return the reduced condition, or {@link F#NIL} if no relation was rewritten or the rewritten
   *         condition isn't reduced
   */
  private static IExpr reduceRadicalRelations(IExpr expr, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    IExpr rewritten = rewriteRadicalRelations(expr, variable, engine);
    if (rewritten.isNIL()) {
      return F.NIL;
    }
    rewritten = engine.evaluate(rewritten);
    if (rewritten.isTrue() || rewritten.isFalse()) {
      return rewritten;
    }
    IExpr reduced = reduceRecursive(rewritten, variable, S.Reals, options, engine);
    // a Reduce which doesn't get further returns its condition: the rewritten form is no answer
    return isSolvedForParameters(reduced, variable) ? reduced : F.NIL;
  }

  /**
   * Test if <code>expr</code> is <code>True</code>, <code>False</code>, or a boolean combination
   * of relations <code>variable OP value</code> with a <code>value</code> free of the variable and
   * of relations which don't contain the variable - the conditions on the parameters.
   */
  private static boolean isSolvedForParameters(IExpr expr, IExpr variable) {
    if (expr.isTrue() || expr.isFalse()) {
      return true;
    }
    if (expr.isAnd() || expr.isOr()) {
      return ((IAST) expr).forAll(x -> isSolvedForParameters(x, variable));
    }
    if (expr.isAST2() && (expr.isComparatorFunction() || expr.isAST(S.Element))) {
      return expr.isFree(variable, true)
          || (expr.first().equals(variable) && expr.second().isFree(variable, true));
    }
    return false;
  }

  /** Apply {@link #rewriteRadicalRelation} to every relation of a boolean combination. */
  private static IExpr rewriteRadicalRelations(IExpr expr, IExpr variable, EvalEngine engine) {
    if (expr.isAnd() || expr.isOr() || expr.isNot() || expr.isList()) {
      IAST booleanAST = (IAST) expr;
      IASTMutable result = F.NIL;
      for (int i = 1; i < booleanAST.size(); i++) {
        IExpr rewritten = rewriteRadicalRelations(booleanAST.get(i), variable, engine);
        if (rewritten.isPresent()) {
          if (result.isNIL()) {
            result = booleanAST.copy();
          }
          result.set(i, rewritten);
        }
      }
      return result;
    }
    if (expr.isAST2() && !expr.isFree(variable, true)) {
      return rewriteRadicalRelation((IAST) expr, variable, engine);
    }
    return F.NIL;
  }

  /**
   * Rewrite a relation <code>amplitude*R + rest op 0</code> with a root <code>R</code> of the
   * variable and a real number <code>amplitude</code> as <code>R op v</code>,
   * <code>v = -rest/amplitude</code>, and that into conditions without <code>R</code>:
   * <ul>
   * <li>the principal root <code>R = u^e</code> with a positive fraction <code>e</code> is real
   * exactly for <code>u&gt;=0</code>, and then it is <code>&gt;=0</code> and increasing:
   * <code>R&gt;v</code> is <code>(u&gt;=0&amp;&amp;v&lt;0)||(v&gt;=0&amp;&amp;u&gt;v^(1/e))</code>,
   * <code>R&lt;v</code> is <code>u&gt;=0&amp;&amp;v&gt;0&amp;&amp;u&lt;v^(1/e)</code>;</li>
   * <li><code>u^e</code> with a negative fraction <code>e</code> is real exactly for
   * <code>u&gt;0</code>, and then it is positive and decreasing;</li>
   * <li><code>Surd(u,q)</code> with an odd <code>q</code> is real for every real <code>u</code>
   * and increasing: <code>Surd(u,q) op v</code> is <code>u op v^q</code>, also for an
   * equation;</li>
   * <li><code>Surd(u,q)</code> with an even <code>q</code> is <code>u^(1/q)</code>, real for
   * <code>u&gt;=0</code>, and <code>Surd(u,q)==v</code> is
   * <code>v&gt;=0&amp;&amp;u==v^q</code>.</li>
   * </ul>
   * The sign conditions on <code>v</code> stay, so that a parameter is never assumed to have a
   * sign, and they carry the domain of the other roots in <code>v</code>. An equation with a
   * principal root is left to {@link #reduceRadicalEquation}.
   *
   * @return the conditions, or {@link F#NIL} if the relation has no such root, or if the
   *         conditions don't have fewer roots than the relation
   */
  private static IExpr rewriteRadicalRelation(IAST relation, IExpr variable, EvalEngine engine) {
    final boolean isEqual = relation.isEqual();
    if (!isEqual && !relation.isAST(S.Less) && !relation.isAST(S.LessEqual)
        && !relation.isAST(S.Greater) && !relation.isAST(S.GreaterEqual)) {
      return F.NIL;
    }
    final Set<IExpr> before = radicals(relation, variable);
    if (before.isEmpty()) {
      return F.NIL;
    }
    final IExpr f = engine.evaluate(F.Expand(F.Subtract(relation.arg1(), relation.arg2())));
    if (f.has(x -> x.isComplex() || x.isComplexNumeric(), false)) {
      return F.NIL;
    }
    final IAST terms = f.isPlus() ? (IAST) f : F.Plus(f);
    for (int i = 1; i < terms.size(); i++) {
      final IExpr term = terms.get(i);
      if (term.isFree(variable)) {
        continue;
      }
      IExpr amplitude = F.C1;
      IExpr root = term;
      if (term.isTimes()) {
        IAST[] timesFilter = ((IAST) term).filter(x -> x.isFree(variable));
        amplitude = timesFilter[0].oneIdentity1();
        root = timesFilter[1].oneIdentity1();
      }
      // 1/Surd(u,q) == v
      final boolean isReciprocal =
          isEqual && root.isPower() && root.exponent().isMinusOne() && root.base().isAST(S.Surd, 3);
      if (isReciprocal) {
        root = root.base();
      }
      final int index = root.isAST(S.Surd, 3) ? root.second().toIntDefault() : 0;
      final boolean isSurd = index >= 2;
      final boolean isOdd = (index & 1) == 1;
      final boolean isPower = root.isPower() && root.exponent().isFraction();
      if (!(isSurd || isPower) || root.first().isFree(variable) || (isEqual && !isSurd)) {
        continue;
      }
      final boolean negative = amplitude.isNegativeResult();
      if (!amplitude.isNumericFunction() || !(negative || amplitude.isPositiveResult())) {
        continue;
      }
      final IExpr u = root.first();
      final IExpr v =
          engine.evaluate(F.Divide(F.Negate(terms.removeAtCopy(i).oneIdentity0()), amplitude));
      // R op v, with op reversed for a negative amplitude
      final IBuiltInSymbol head = (IBuiltInSymbol) relation.head();
      final IBuiltInSymbol op = negative ? reversedRelation(head) : head;
      IExpr conditions;
      if (isReciprocal) {
        conditions = F.And(isOdd ? F.Unequal(v, F.C0) : F.Greater(v, F.C0),
            F.Equal(u, F.Power(v, F.ZZ(-index))));
      } else if (isSurd && isOdd) {
        conditions = F.binaryAST2(op, u, F.Power(v, root.second()));
      } else if (isSurd) {
        // the principal root of a u>=0
        conditions = isEqual //
            ? F.And(F.GreaterEqual(v, F.C0), F.Equal(u, F.Power(v, root.second())))
            : radicalConditions(op, u, F.QQ(1, index), v);
      } else {
        final IRational e = (IRational) root.exponent();
        if (!e.numerator().abs().isOne() && !v.isFree(variable)) {
          // u^(q/p) of a v with the variable would be a new root
          return F.NIL;
        }
        conditions = radicalConditions(op, u, e, v);
      }
      conditions = engine.evaluate(conditions);
      final Set<IExpr> after = radicals(conditions, variable);
      if (after.contains(root) || after.size() >= before.size()) {
        return F.NIL;
      }
      return conditions;
    }
    return F.NIL;
  }

  /**
   * The conditions without <code>u^e</code> which are equivalent to <code>u^e op v</code> over the
   * reals, for a fraction <code>e</code>.
   */
  private static IExpr radicalConditions(IBuiltInSymbol op, IExpr u, IRational e, IExpr v) {
    final IExpr inverse = F.Power(v, e.inverse());
    if (e.isPositive()) {
      // real for u>=0, then >=0 and increasing
      final IExpr real = F.GreaterEqual(u, F.C0);
      switch (op.ordinal()) {
        case ID.Greater:
          return F.Or(F.And(real, F.Less(v, F.C0)),
              F.And(F.GreaterEqual(v, F.C0), F.Greater(u, inverse)));
        case ID.GreaterEqual:
          return F.Or(F.And(real, F.Less(v, F.C0)),
              F.And(F.GreaterEqual(v, F.C0), F.GreaterEqual(u, inverse)));
        case ID.Less:
          return F.And(real, F.Greater(v, F.C0), F.Less(u, inverse));
        default:
          return F.And(real, F.GreaterEqual(v, F.C0), F.LessEqual(u, inverse));
      }
    }
    // real for u>0, then >0 and decreasing
    final IExpr real = F.Greater(u, F.C0);
    switch (op.ordinal()) {
      case ID.Greater:
        return F.Or(F.And(real, F.LessEqual(v, F.C0)),
            F.And(F.Greater(v, F.C0), real, F.Less(u, inverse)));
      case ID.GreaterEqual:
        return F.Or(F.And(real, F.LessEqual(v, F.C0)),
            F.And(F.Greater(v, F.C0), real, F.LessEqual(u, inverse)));
      case ID.Less:
        return F.And(F.Greater(v, F.C0), F.Greater(u, inverse));
      default:
        return F.And(F.Greater(v, F.C0), F.GreaterEqual(u, inverse));
    }
  }

  /** <code>Less</code> for <code>Greater</code> and so on; <code>Equal</code> stays. */
  private static IBuiltInSymbol reversedRelation(IBuiltInSymbol relation) {
    switch (relation.ordinal()) {
      case ID.Less:
        return S.Greater;
      case ID.LessEqual:
        return S.GreaterEqual;
      case ID.Greater:
        return S.Less;
      case ID.GreaterEqual:
        return S.LessEqual;
      default:
        return relation;
    }
  }

  /** The different roots <code>u^e</code> and <code>Surd(u,q)</code> of the variable. */
  private static Set<IExpr> radicals(IExpr expr, IExpr variable) {
    Set<IExpr> result = new LinkedHashSet<IExpr>();
    collectRadicals(expr, variable, result);
    return result;
  }

  private static void collectRadicals(IExpr expr, IExpr variable, Set<IExpr> result) {
    if (expr.isAST()) {
      if (((expr.isPower() && expr.exponent().isFraction()) || expr.isAST(S.Surd, 3))
          && !expr.first().isFree(variable)) {
        result.add(expr);
      }
      ((IAST) expr).forEach(x -> collectRadicals(x, variable, result));
    }
  }

  /**
   * Reduce an equation which is a polynomial of degree {@literal >=} 2 in a single kernel
   * <code>g(variable)</code>: the roots of that polynomial are determined and every equation
   * <code>g(variable) == root</code> is reduced on its own, as in the <i>Homogenization</i> method
   * of PRESS.
   *
   * @param equation an {@link S#Equal} equation
   * @param variable the variable to solve for
   * @param domain the reduction domain ({@link S#Reals} or {@link S#Complexes})
   * @param engine the evaluation engine
   * @return the reduced expression or {@link F#NIL} if the equation isn't a polynomial in one
   *         kernel
   */
  private static IExpr reduceEquationByKernel(IAST equation, IExpr variable, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    IExpr f = engine.evaluate(F.Subtract(equation.arg1(), equation.arg2()));
    if (f.isFree(variable) || f.isPolynomial(variable)) {
      return F.NIL;
    }
    if (new VariablesSet(f).size() != 1) {
      // a parametric equation needs conditions on the parameters
      return F.NIL;
    }
    PolynomialHomogenization homogenization = new PolynomialHomogenization(engine, true);
    IExpr poly = homogenization.replaceForward(f);
    Set<ISymbol> kernelVariables = homogenization.substitutedVariablesSet();
    if (poly.isNIL() || kernelVariables.size() != 1) {
      return F.NIL;
    }
    ISymbol kernelVariable = kernelVariables.iterator().next();
    IExpr kernel = homogenization.replaceBackward(kernelVariable);
    if (kernel.equals(variable) || !poly.isPolynomial(kernelVariable)) {
      return F.NIL;
    }
    long degree = S.Exponent.of(engine, poly, kernelVariable).toLongDefault();
    if (F.isNotPresent(degree) || degree < 2) {
      // `g(variable) == value` is inverted by the other reductions, not by this one
      return F.NIL;
    }
    IExpr roots = rootsOf(F.Equal(engine.evaluate(poly), F.C0), kernelVariable, options, engine);
    if (roots.isNIL() || !roots.isFree(S.Roots)) {
      return F.NIL;
    }
    IAST rootList = roots.isOr() ? (IAST) roots : F.Or(roots);
    IASTAppendable orResult = F.OrAlloc(rootList.size());
    for (int i = 1; i < rootList.size(); i++) {
      IExpr root = rootList.get(i);
      if (!root.isEqual() || !root.first().equals(kernelVariable)) {
        return F.NIL;
      }
      IExpr reduced =
          reduceRecursive(F.Equal(kernel, root.second()), variable, domain, options, engine);
      if (reduced.isFalse()) {
        continue;
      }
      if (!reduced.isFree(S.Reduce)) {
        // one of the kernel equations isn't reduced, so the solution set stays incomplete
        return F.NIL;
      }
      orResult.append(reduced);
    }
    if (orResult.isAST0()) {
      return S.False;
    }
    return engine.evaluate(orResult.oneIdentity1());
  }

  /**
   * Reduce an equation of exponentials and logarithms of a linear argument:
   * <ul>
   * <li>a factor <code>b^u</code> with a positive base is never zero: <code>(x-1)*E^x==0</code> is
   * <code>x-1==0</code>,</li>
   * <li>negative powers of one exponential are cleared by multiplying with a power of it:
   * <code>E^x-2*E^(-x)==1</code> is <code>E^(2*x)-E^x-2==0</code>,</li>
   * <li>over the reals, a product of powers with positive constant bases on each side is compared
   * by its logarithm: <code>2^x==3^(x-1)</code> is <code>x*Log(2)==(x-1)*Log(3)</code>,</li>
   * <li>over the reals, <code>(a*x+d)*E^(c*x)==r</code> and <code>a*x+b*E^(c*x)+d==0</code> are
   * inverted by <code>ProductLog</code> with its real branches,</li>
   * <li>over the reals, an integer combination of logarithms is exponentiated under the condition
   * that their arguments are positive: <code>Log(x)+Log(x-1)==Log(6)</code>.</li>
   * </ul>
   *
   * @return {@link F#NIL} if the equation has none of these forms
   */
  @AllowNIL
  private static IExpr reduceTranscendentalEquation(IAST equation, IExpr variable, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    if (domain != S.Reals && domain != S.Complexes) {
      return F.NIL;
    }
    IExpr f = engine.evaluate(F.Subtract(equation.arg1(), equation.arg2()));
    if (f.isFree(variable) || f.isPolynomial(variable) || new VariablesSet(f).size() != 1) {
      return F.NIL;
    }
    if (!f.isFree(t -> t.isPower() && t.base().isFree(variable) && !t.exponent().isFree(variable),
        true)) {
      IExpr withoutFactors = withoutExponentialFactors(f, variable, engine);
      if (withoutFactors.isPresent()) {
        return reduceRecursive(F.Equal(withoutFactors, F.C0), variable, domain, options, engine);
      }
      IExpr cleared = clearNegativeExponentials(f, variable, engine);
      if (cleared.isPresent()) {
        return reduceRecursive(F.Equal(cleared, F.C0), variable, domain, options, engine);
      }
      if (domain == S.Reals) {
        IExpr logarithms = equationOfLogarithms(equation, variable, engine);
        if (logarithms.isPresent()) {
          return reduceRecursive(logarithms, variable, domain, options, engine);
        }
        IExpr lambert = lambertExponentialRoots(f, variable, engine);
        if (lambert.isPresent()) {
          return lambert;
        }
      }
    }
    if (domain == S.Reals && !f.isFree(S.Log)) {
      IExpr exponentiated = exponentiatedLogarithms(f, variable, engine);
      if (exponentiated.isPresent()) {
        return reduceRecursive(exponentiated, variable, domain, options, engine);
      }
    }
    return F.NIL;
  }

  /** Whether the expression is <code>b^u</code> with a positive constant base. */
  private static boolean isPositiveExponential(IExpr expr, IExpr variable) {
    return expr.isPower() && expr.base().isFree(variable) && !expr.exponent().isFree(variable)
        && (expr.base().isE() || (expr.base().isReal() && expr.base().isPositive()));
  }

  /**
   * The expression without its factors <code>b^u</code> with a polynomial exponent <code>u</code>,
   * which are never zero, or {@link F#NIL} if there are none.
   */
  @AllowNIL
  private static IExpr withoutExponentialFactors(IExpr f, IExpr variable, EvalEngine engine) {
    IExpr factored = engine.evalQuiet(F.Factor(f));
    if (!factored.isTimes()) {
      return F.NIL;
    }
    IAST times = (IAST) factored;
    IASTAppendable rest = F.TimesAlloc(times.argSize());
    for (IExpr factor : times) {
      // an exponent with a pole or a restricted domain leaves points which the rest would add
      if (!isPositiveExponential(factor, variable)
          || !factor.exponent().isPolynomial(variable)) {
        rest.append(factor);
      }
    }
    if (rest.argSize() == times.argSize() || rest.isFree(variable)) {
      return F.NIL;
    }
    return engine.evaluate(rest.oneIdentity1());
  }

  /**
   * Multiply a sum with negative powers of an exponential <code>b^(c*x)</code> by a power of it,
   * which is never zero, so that all its powers are non negative; {@link F#NIL} if there is no
   * negative power, or more than one base.
   */
  @AllowNIL
  private static IExpr clearNegativeExponentials(IExpr f, IExpr variable, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(f));
    IExpr[] base = new IExpr[1];
    IRational[] minimum = new IRational[] {F.C0};
    boolean[] valid = new boolean[] {true};
    visitExponentials(expanded, variable, base, minimum, valid);
    if (!valid[0] || base[0] == null || !minimum[0].isNegative()) {
      return F.NIL;
    }
    IExpr multiplied = engine.evaluate(F.Expand(
        F.Times(expanded, F.Power(base[0], F.Times(minimum[0].negate(), variable)))));
    return multiplied.isFree(variable) ? F.NIL : multiplied;
  }

  private static void visitExponentials(IExpr expr, IExpr variable, IExpr[] base,
      IRational[] minimum, boolean[] valid) {
    if (!valid[0] || expr.isFree(variable)) {
      return;
    }
    if (isPositiveExponential(expr, variable)) {
      IExpr exponent = expr.exponent();
      IExpr coefficient = exponent.isPlus() ? F.NIL : exponent.isTimes() ? exponent.first() : F.C1;
      if (exponent.isTimes() && exponent.argSize() == 2 && exponent.second().equals(variable)
          && coefficient.isRational()) {
        // c*x
      } else if (exponent.equals(variable)) {
        coefficient = F.C1;
      } else {
        valid[0] = false;
        return;
      }
      if (base[0] == null) {
        base[0] = expr.base();
      } else if (!base[0].equals(expr.base())) {
        valid[0] = false;
        return;
      }
      if (((IRational) coefficient).isLT(minimum[0])) {
        minimum[0] = (IRational) coefficient;
      }
      return;
    }
    if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        visitExponentials(arg, variable, base, minimum, valid);
      }
    }
  }

  /**
   * <code>lhs==rhs</code> with sides which are products of positive constants and powers with
   * positive constant bases, as the equation of their logarithms; {@link F#NIL} otherwise.
   */
  @AllowNIL
  private static IExpr equationOfLogarithms(IAST equation, IExpr variable, EvalEngine engine) {
    IExpr lhs = equation.arg1();
    IExpr rhs = equation.arg2();
    if (!isPositiveProduct(lhs, variable) || !isPositiveProduct(rhs, variable)
        || (lhs.isFree(variable) && rhs.isFree(variable))) {
      return F.NIL;
    }
    IExpr logLhs = engine.evaluate(F.PowerExpand(F.Log(lhs)));
    IExpr logRhs = engine.evaluate(F.PowerExpand(F.Log(rhs)));
    IExpr difference = engine.evaluate(F.Expand(F.Subtract(logLhs, logRhs)));
    if (!difference.isPolynomial(variable)
        || engine.evaluate(F.Exponent(difference, variable)).toIntDefault() != 1) {
      return F.NIL;
    }
    return F.Equal(difference, F.C0);
  }

  private static boolean isPositiveProduct(IExpr expr, IExpr variable) {
    if (expr.isFree(variable)) {
      return expr.isPositiveResult();
    }
    if (isPositiveExponential(expr, variable)) {
      return expr.exponent().isPolynomial(variable);
    }
    if (expr.isTimes()) {
      for (IExpr factor : (IAST) expr) {
        if (!isPositiveProduct(factor, variable)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /**
   * The real roots of <code>(a*x+d)*E^(c*x)-r</code> or <code>a*x+d+b*E^(c*x)</code> with numbers
   * <code>a, b, c, d, r</code>: the branches 0 and -1 of <code>ProductLog</code> at the point
   * <code>z</code>, which are real for <code>z&gt;=-1/E</code>.
   */
  @AllowNIL
  private static IExpr lambertExponentialRoots(IExpr f, IExpr variable, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(f));
    // the coefficients of E^(c*x) and of the rest
    IExpr exponential = F.NIL;
    IExpr[] parts = new IExpr[] {F.C0, F.C0};
    IAST terms = expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
    for (IExpr term : terms) {
      IExpr exp = F.NIL;
      IExpr factor = F.C1;
      if (term.isExp() && !term.isFree(variable)) {
        exp = term;
      } else if (term.isTimes()) {
        IASTAppendable rest = F.TimesAlloc(term.argSize());
        for (IExpr t : (IAST) term) {
          if (t.isExp() && !t.isFree(variable)) {
            if (exp.isPresent()) {
              return F.NIL;
            }
            exp = t;
          } else {
            rest.append(t);
          }
        }
        factor = rest.oneIdentity1();
      } else {
        factor = term;
      }
      if (exp.isPresent()) {
        if (exponential.isPresent() && !exponential.equals(exp)) {
          return F.NIL;
        }
        exponential = exp;
        parts[1] = F.Plus(parts[1], factor);
      } else {
        parts[0] = F.Plus(parts[0], factor);
      }
    }
    if (exponential.isNIL()) {
      return F.NIL;
    }
    IExpr[] cx = linearCoefficients(exponential.exponent(), variable, engine);
    if (cx == null || !cx[1].isRational() || cx[1].isZero()) {
      return F.NIL;
    }
    // E^(c0+c*x) == E^c0 * E^(c*x)
    IExpr c = cx[1];
    IExpr scale = engine.evaluate(F.Exp(cx[0]));
    IExpr outer = engine.evaluate(parts[0]);
    IExpr inner = engine.evaluate(F.Times(scale, parts[1]));
    IExpr[] outerLinear = linearCoefficients(outer, variable, engine);
    IExpr[] innerLinear = linearCoefficients(inner, variable, engine);
    if (outerLinear == null || innerLinear == null) {
      return F.NIL;
    }
    if (innerLinear[1].isZero() && !outerLinear[1].isZero()) {
      // a*x + d + b*E^(c*x) == 0: x == -d/a - W(z)/c with z == c*b/a*E^(-c*d/a)
      IExpr a = outerLinear[1];
      IExpr d = outerLinear[0];
      IExpr z = engine.evaluate(F.Times(c, innerLinear[0], F.Power(a, F.CN1),
          F.Exp(F.Times(F.CN1, c, d, F.Power(a, F.CN1)))));
      return lambertBranches(variable, z, a, d, c, true, engine);
    }
    if (outerLinear[1].isZero() && !innerLinear[1].isZero()) {
      // (a*x + d)*E^(c*x) == r: x == W(z)/c - d/a with z == r*c/a*E^(c*d/a)
      IExpr a = innerLinear[1];
      IExpr d = innerLinear[0];
      IExpr z = engine.evaluate(F.Times(F.Negate(outerLinear[0]), c, F.Power(a, F.CN1),
          F.Exp(F.Times(c, d, F.Power(a, F.CN1)))));
      return lambertBranches(variable, z, a, d, c, false, engine);
    }
    return F.NIL;
  }

  /**
   * <code>x == -d/a + sign*W(k, z)/c</code> for the real branches <code>k</code> of
   * <code>ProductLog</code> at <code>z</code>, with the sign <code>-1</code> if
   * <code>negated</code>.
   */
  @AllowNIL
  private static IExpr lambertBranches(IExpr variable, IExpr z, IExpr a, IExpr d, IExpr c,
      boolean negated, EvalEngine engine) {
    IExpr shift = engine.evaluate(F.Times(F.CN1, d, F.Power(a, F.CN1)));
    IExpr inverseC = engine.evaluate(F.Power(c, F.CN1));
    if (!z.isReal() && !z.isNumericFunction()) {
      return F.NIL;
    }
    double value = z.evalf();
    if (Double.isNaN(value)) {
      return F.NIL;
    }
    IExpr minusInverseE = F.Negate(F.Exp(F.CN1));
    IExpr compared = engine.evaluate(F.Less(z, minusInverseE));
    if (compared.isTrue()) {
      return S.False;
    }
    if (!compared.isFalse()) {
      return F.NIL;
    }
    IASTAppendable roots = F.OrAlloc(2);
    IExpr factor = negated ? engine.evaluate(F.Negate(inverseC)) : inverseC;
    roots.append(F.Equal(variable,
        engine.evaluate(F.Plus(shift, F.Times(factor, F.ProductLog(z))))));
    IExpr zeroBranch = engine.evaluate(F.Equal(z, minusInverseE));
    if (value < 0.0 && !zeroBranch.isTrue()) {
      roots.append(F.Equal(variable,
          engine.evaluate(F.Plus(shift, F.Times(factor, F.ProductLog(F.CN1, z))))));
    }
    return engine.evaluate(roots.oneIdentity1());
  }

  /**
   * The coefficients <code>{c0, c1}</code> of a polynomial <code>c0+c1*x</code> of degree 1 at
   * most, or <code>null</code>.
   */
  private static IExpr[] linearCoefficients(IExpr expr, IExpr variable, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(expr));
    if (!expanded.isPolynomial(variable)) {
      return null;
    }
    IExpr list = engine.evaluate(F.CoefficientList(expanded, variable));
    if (!list.isList() || list.argSize() > 2) {
      return null;
    }
    IAST coefficients = (IAST) list;
    return new IExpr[] {coefficients.argSize() >= 1 ? coefficients.arg1() : F.C0,
        coefficients.argSize() == 2 ? coefficients.arg2() : F.C0};
  }

  /**
   * <code>sum(n_i*Log(p_i)) + c == 0</code> with integer <code>n_i</code> and polynomials
   * <code>p_i</code> over the reals: <code>p_i&gt;0 &amp;&amp; prod(p_i^n_i)==E^(-c)</code>.
   */
  @AllowNIL
  private static IExpr exponentiatedLogarithms(IExpr f, IExpr variable, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(f));
    IAST terms = expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
    IASTAppendable conditions = F.AndAlloc(terms.argSize() + 1);
    IASTAppendable product = F.TimesAlloc(terms.argSize());
    IASTAppendable constant = F.PlusAlloc(terms.argSize());
    int logarithms = 0;
    for (IExpr term : terms) {
      if (term.isFree(variable)) {
        constant.append(term);
        continue;
      }
      IExpr n = F.C1;
      IExpr log = term;
      if (term.isTimes() && term.argSize() == 2 && term.first().isInteger()) {
        n = term.first();
        log = term.second();
      }
      if (!log.isLog() || !log.first().isPolynomial(variable)) {
        return F.NIL;
      }
      conditions.append(F.Greater(log.first(), F.C0));
      product.append(F.Power(log.first(), n));
      logarithms++;
    }
    if (logarithms < 2) {
      // a single logarithm is inverted by the other reductions
      return F.NIL;
    }
    IExpr rhs = engine.evaluate(F.Exp(F.Negate(constant.oneIdentity0())));
    if (!rhs.isFree(S.Log) || !rhs.isFree(variable)) {
      return F.NIL;
    }
    IExpr together = engine.evaluate(F.Together(F.Subtract(product.oneIdentity1(), rhs)));
    conditions.append(F.Equal(engine.evaluate(F.Numerator(together)), F.C0));
    return conditions;
  }

  /**
   * Keep the solutions of <code>reduced</code> which satisfy <code>f == 0</code>.
   *
   * @param reduced the reduction of an equation which may have gained solutions, e.g. by raising
   *        both of its sides to a power
   * @param f the left hand side of the original equation <code>f == 0</code>
   * @param variable the variable of the reduction
   * @param engine the evaluation engine
   * @return the verified reduction, {@link S#False} if no solution survives, or {@link F#NIL} if
   *         <code>reduced</code> isn't a disjunction of <code>variable == value</code> equations
   */
  private static IExpr verifiedSolutions(IExpr reduced, IExpr f, IExpr variable,
      EvalEngine engine) {
    if (reduced.isFalse()) {
      return S.False;
    }
    if (reduced.isNIL() || !reduced.isFree(S.Reduce)) {
      return F.NIL;
    }
    IAST orBranches = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
    IASTAppendable verified = F.OrAlloc(orBranches.size());
    for (int i = 1; i < orBranches.size(); i++) {
      IExpr branch = orBranches.get(i);
      if (!branch.isEqual() || !branch.first().equals(variable)) {
        return F.NIL;
      }
      if (valueSolvesEquation(f, variable, branch.second(), engine)) {
        verified.append(branch);
      }
    }
    if (verified.isAST0()) {
      return S.False;
    }
    return engine.evaluate(verified.oneIdentity1());
  }

  /**
   * Test whether the given function head id refers to an inverse function whose principal branch
   * has a restricted range, so that {@link InverseFunctionExpander} returns its inverse under a
   * condition on the value instead of a periodic family.
   *
   * @param headID the {@link ID} of the function head
   * @return <code>true</code> for {@link S#ArcSin}, {@link S#ArcCos}, {@link S#ArcTan},
   *         {@link S#ArcCot} and {@link S#Log}
   */
  private static boolean isRestrictedRangeFunction(int headID) {
    switch (headID) {
      case ID.ArcCos:
      case ID.ArcCot:
      case ID.ArcSin:
      case ID.ArcTan:
      case ID.Log:
      case ID.ProductLog:
        return true;
      default:
        return false;
    }
  }

  /**
   * Test whether the two-branch inverse expansion of the given function lists the
   * <code>Pi</code>-shifted branch first (as produced by the shared inverse-function expander). For
   * these functions the branches are reversed so that {@link S#Reduce} lists the principal branch
   * first, matching the reference ordering.
   *
   * @param headID the {@link ID} of the function head
   * @return <code>true</code> for {@link S#Sin}, {@link S#Csc}, {@link S#Sinh}, {@link S#Csch}
   */
  private static boolean isPiShiftedFirstFunction(int headID) {
    switch (headID) {
      case ID.Sin:
      case ID.Csc:
      case ID.Sinh:
      case ID.Csch:
        return true;
      default:
        return false;
    }
  }


  public Reduce() {}

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (ast.argSize() >= 2 && ast.arg2().makeList().exists(Reduce::isConstant)) {
      // C(1) as a variable
      return GeneratedConstants.solveWithGiven(ast,
          SolveOptions.of(SolveOptions.REDUCE_KEYS, options).generatedParameters(), engine,
          call -> reduce(call, argSize, options, engine,
              originalAST.setAtCopy(1, call.arg1()).setAtCopy(2, call.arg2())));
    }
    return reduce(ast, argSize, options, engine, originalAST);
  }

  private @AllowNIL IExpr reduce(IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    // in a residue class ring a numeric factor can't be divided out
    final boolean tidy = SolveOptions.of(SolveOptions.REDUCE_KEYS, options).modulus().isZero();
    if (tidy && ast.argSize() >= 1) {
      // 2*x!=4 || x==2 is x!=2 || x==2, which the logical reduction recognizes as True
      IExpr condition = SolveUtils.tidyRelations(ast.arg1());
      final IExpr decided = condition.replaceAll(x -> decidedArgumentBound(x));
      if (decided.isPresent()) {
        condition = engine.evaluate(decided);
      }
      final IExpr onAxis = condition.isAnd() ? ((IAST) condition).map(x -> argumentOnAxis(x))
          : argumentOnAxis(condition);
      if (onAxis != condition) {
        condition = engine.evaluate(onAxis);
      }
      if (condition != ast.arg1()) {
        ast = ast.setAtCopy(1, condition);
      }
    }
    final IAST call = ast;
    final IExpr head = SolveOptions.of(SolveOptions.REDUCE_KEYS, options).generatedParameters();
    return GeneratedConstants.solve(ast.arg1(), ast.argSize() >= 2 ? ast.arg2() : F.NIL, head,
        engine, () -> withRealParameters(
            reduceStatement(call, argSize, options, tidy, engine, originalAST), engine));
  }

  /**
   * A bound of <code>Arg(u)</code> outside of its range <code>-Pi&lt;Arg(u)&lt;=Pi</code>.
   *
   * @return <code>True</code> or <code>False</code>, or {@link F#NIL} if the bound restricts
   *         <code>u</code>
   */
  private static @AllowNIL IExpr decidedArgumentBound(IExpr relation) {
    if (!relation.isAST2()
        || !(isOrderRelation(relation.head()) || relation.head() == S.Equal)) {
      return F.NIL;
    }
    final boolean onRight = relation.second().isAST(S.Arg, 2);
    final IExpr argument = onRight ? relation.second() : relation.first();
    final IExpr bound = onRight ? relation.first() : relation.second();
    if (!argument.isAST(S.Arg, 2) || argument.isNumericFunction(true) || !bound.isRealResult()) {
      return F.NIL;
    }
    final IExpr head =
        onRight ? flippedRelation((ISymbol) relation.head()) : relation.head();
    final boolean above = F.Greater(bound, S.Pi).eval().isTrue();
    final boolean below = F.LessEqual(bound, F.CNPi).eval().isTrue();
    if (head == S.Greater || head == S.GreaterEqual) {
      return above || head == S.Greater && bound.isPi() ? S.False : below ? S.True : F.NIL;
    }
    if (head == S.Less || head == S.LessEqual) {
      return below ? S.False : above || head == S.LessEqual && bound.isPi() ? S.True : F.NIL;
    }
    return above || below ? S.False : F.NIL;
  }

  /**
   * <code>Arg(z)==0</code> is <code>z&gt;=0</code>, and <code>Arg(z)==Pi</code> as well as
   * <code>Arg(z)&gt;=Pi</code> is <code>z&lt;0</code>. The new relation says that <code>z</code>
   * is real, so it may replace a whole statement or a part of a conjunction only.
   *
   * @return <code>relation</code> if it is another one
   */
  private static IExpr argumentOnAxis(IExpr relation) {
    if (relation.isAST2() && relation.first().isAST(S.Arg, 2)
        && relation.first().first().isVariable()) {
      final IExpr z = relation.first().first();
      if (relation.isEqual() && relation.second().isZero()) {
        return F.GreaterEqual(z, F.C0);
      }
      if (relation.second().isPi() && (relation.isEqual() || relation.isAST(S.GreaterEqual))) {
        return F.Less(z, F.C0);
      }
    }
    return relation;
  }

  /**
   * What is compared is real: <code>a&lt;0&amp;&amp;(Re(a)&gt;0||Re(a)==0&amp;&amp;Im(a)&gt;=0)</code>
   * has no solution.
   */
  private static @AllowNIL IExpr withRealParameters(IExpr reduced, EvalEngine engine) {
    if (reduced.isNIL() || !reduced.isAnd()) {
      return reduced;
    }
    final IAST conjunction = (IAST) reduced;
    for (IExpr relation : conjunction) {
      if (!relation.isAST2() || !isOrderRelation(relation.head())) {
        continue;
      }
      final IExpr parameter = relation.first().isVariable() ? relation.first() : relation.second();
      if (!parameter.isVariable() || conjunction.isFree(
          x -> (x.isAST(S.Re, 2) || x.isAST(S.Im, 2) || x.isAST(S.Arg, 2))
              && x.first().equals(parameter),
          false)) {
        continue;
      }
      final IASTAppendable conditions = F.ast(S.And, conjunction.argSize());
      final IASTAppendable others = F.ast(S.And, conjunction.argSize());
      for (IExpr part : conjunction) {
        if (VariablesSet.getVariables(part).equals(F.list(parameter))) {
          final IExpr real = F.subst(part, x -> x.isAST(S.Re, 2) && x.first().equals(parameter)
              ? parameter
              : x.isAST(S.Im, 2) && x.first().equals(parameter) ? F.C0 : F.NIL);
          final IExpr arg = F.Arg(parameter);
          conditions.append(real.isFree(arg) ? real
              : F.Or(F.And(F.GreaterEqual(parameter, F.C0), F.subst(real, arg, F.C0)),
                  F.And(F.Less(parameter, F.C0), F.subst(real, arg, S.Pi))));
        } else {
          others.append(part);
        }
      }
      final IExpr condition = rangeCondition(conditions.oneIdentity(S.True), engine);
      if (condition.isFalse()) {
        return S.False;
      }
      others.append(1, condition);
      return withRealParameters(engine.evaluate(others.oneIdentity(S.True)), engine);
    }
    return reduced;
  }

  /** Whether <code>expr</code> is a constant <code>C(k)</code>. */
  private static boolean isConstant(IExpr expr) {
    return expr.isAST(S.C, 2) && expr.first().toIntDefault() > 0;
  }

  private @AllowNIL IExpr reduceStatement(IAST ast, final int argSize, final IExpr[] options,
      final boolean tidy, final EvalEngine engine, IAST originalAST) {
    IExpr result = withoutNonmembers(ast, argSize, engine, originalAST);
    if (result.isPresent()) {
      return result;
    }
    if (ast.isAST1() && !ast.arg1().isList() && hasInexactBounds(ast.arg1())) {
      // without variables: the statement is reduced for its symbols
      final IAST symbols = new VariablesSet(ast.arg1()).getVarList();
      if (symbols.argSize() > 1) {
        final IAST call = F.binaryAST2(S.Reduce, ast.arg1(), symbols);
        return evaluate(call, 2, options, engine, call);
      }
    }
    if (argSize >= 2 && !ast.arg2().isEmptyList()
        && (argSize == 2 || ast.arg3() == S.Reals || ast.arg3() == S.Complexes)) {
      final IExpr variable = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
      final boolean reals = argSize == 3 && ast.arg3() == S.Reals;
      result = PeriodicRegion.reduce(ast.arg1(), variable, reals, engine);
      if (result.isNIL()) {
        result = PeriodicRegion.reduceWithParameters(ast.arg1(), variable, reals, engine);
      }
      if (result.isPresent()) {
        return result;
      }
    }
    if (argSize == 2 && ast.arg1().isOr()) {
      result = withNonRealAlternatives(ast, options, engine);
      if (result.isPresent()) {
        return result;
      }
    }
    final boolean exactFirst = ast.argSize() >= 2 && ast.arg2().isList()
        && ast.arg2().argSize() >= 2 && !ast.arg1().isFree(x -> isOrderRelation(x), true);
    if (exactFirst) {
      // the bounds of several variables depend on each other: exact ones don't differ by rounding
      // errors
      result = reduceRationalized(ast, argSize, options, engine);
      if (result.isPresent()) {
        return result;
      }
    }
    result = evaluateReduce(ast, argSize, options, engine, originalAST);
    if (!exactFirst && ast.argSize() >= 2
        && (result.isNIL() || (hasInexactBounds(ast.arg1())
            && !isSolvedFor(result, ast.arg2().makeList())))) {
      result = reduceRationalized(ast, argSize, options, engine).orElse(result);
    }
    if (tidy) {
      result = analyticZeros(ast, argSize, result, engine);
    }
    if (result.isNIL() && argSize >= 3 && ast.arg3() == S.Reals) {
      result = isolateLastVariable(ast, engine);
    }
    if (result.isPresent() && !result.isFree(S.NotElement, true)) {
      result = decideMemberships(result, ast, engine);
    }
    if (tidy && result.isPresent()) {
      // the families of the factors of a periodic equation as one family
      return withoutImpliedBounds(pointCells(
          mergePeriodicFamilies(
              SolveUtils.tidyRelations(integerConstants(result, ast, engine)), engine),
          engine), engine);
    }
    return result;
  }

  /** The time for the solutions of a transcendental equation without the conditions on them. */
  private static final long MAX_FAMILY_MILLIS = 3000L;

  /**
   * All solutions of a transcendental equation in a bounded region or in a bounded interval, see
   * {@link AnalyticZeros}. In an interval only, if the <code>result</code> of the other methods
   * isn't solved for the variable or has a parameter <code>C(1)</code>; in a region of the complex
   * plane they may miss solutions.
   *
   * @return <code>result</code> if the statement isn't such an equation
   */
  private @AllowNIL IExpr analyticZeros(IAST ast, int argSize, IExpr result, EvalEngine engine) {
    if (ast.argSize() < 2 || argSize > 3) {
      return result;
    }
    final boolean real = argSize == 3 && ast.arg3() == S.Reals;
    if (argSize == 3 && !real && ast.arg3() != S.Complexes) {
      return result;
    }
    final IExpr x = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
    final AnalyticZeros problem = AnalyticZeros.of(ast.arg1(), x, real, engine);
    if (problem == null || problem.isReal() && result.isPresent() && result.isFree(S.C, true)
        && result.isFree(S.Reduce, true) && isSolvedFor(result, F.list(x))) {
      return result;
    }
    final IASTAppendable values = F.ListAlloc();
    final IExpr families = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Reduce(problem.equation(), x)),
        MachineProfile.millis(MAX_FAMILY_MILLIS));
    for (IExpr solved : new IExpr[] {families, result}) {
      if (solved.isPresent()) {
        solved.has(e -> {
          if (e.isAST(S.Equal, 3) && e.first().equals(x) && e.second().isFree(x, true)) {
            values.append(e.second());
          }
          return false;
        }, true);
      }
    }
    final IAST solutions = problem.exactSolutions(values);
    return solutions.isNIL() ? result
        : solutions.map(value -> F.Equal(x, value)).apply(S.Or).oneIdentity(S.False);
  }

  /**
   * An ordering says that its variable is real, but only in its own alternative: <code>I</code> is
   * a solution of <code>x==I||x&gt;1</code>. The alternatives with equations only are reduced over
   * the complex numbers and their nonreal roots are added to the reduced statement.
   *
   * @return {@link F#NIL} if there is no such root
   */
  private @AllowNIL IExpr withNonRealAlternatives(IAST ast, final IExpr[] options,
      EvalEngine engine) {
    final IExpr variable = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
    if (!variable.isVariable()) {
      return F.NIL;
    }
    final IAST or = (IAST) ast.arg1();
    final IAST equations = or.select(x -> (x.isAnd() ? (IAST) x : F.And(x))
        .forAll(y -> y.isEqual() || y.isAST(S.Unequal, 3)));
    if (equations.isEmpty() || equations.argSize() == or.argSize()) {
      return F.NIL;
    }
    final IAST call = ast.setAtCopy(1, equations.oneIdentity(S.False));
    final IExpr roots = evaluate(call, 2, options, engine, call);
    if (roots.isNIL()) {
      return F.NIL;
    }
    final IAST nonReal = (roots.isOr() ? (IAST) roots : F.Or(roots)).select(x -> x.isEqual()
        && x.first().equals(variable) && isComplexNonReal(x.second()));
    if (nonReal.isEmpty()) {
      return F.NIL;
    }
    final IAST others =
        ast.setAtCopy(1, or.removeIf(x -> nonReal.contains(x)).oneIdentity(S.False));
    final IExpr real = others.arg1().isOr() && !others.equals(ast)
        ? engine.evaluate(others)
        : evaluateReduce(others, 2, options, engine, others);
    return real.isNIL() || !real.isFree(S.Reduce, true) ? F.NIL
        : engine.evalQuiet(F.Or(nonReal.oneIdentity(S.False), real));
  }

  /** The time for the exact statement of one with machine numbers, which has another way on. */
  private static final long MAX_RATIONALIZED_MILLIS = 5000L;

  /**
   * Reduce a statement of polynomial relations with machine numbers for the fractions they stand
   * for: <code>0.5&gt;x&gt;0&amp;&amp;y&gt;x</code> is <code>0&lt;x&lt;0.5&amp;&amp;y&gt;x</code>.
   * Over the integers the result stays exact.
   *
   * @return {@link F#NIL} if the statement has no machine numbers or the exact one isn't reduced
   */
  private @AllowNIL IExpr reduceRationalized(IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine) {
    if (!hasInexactBounds(ast.arg1())) {
      return F.NIL;
    }
    final IExpr exact = Solve.rationalizeMachineNumbers(ast.arg1(), engine);
    if (!exact.isFree(x -> x.isInexactNumber(), true)) {
      return F.NIL;
    }
    final IAST call = ast.setAtCopy(1, exact);
    final IExpr reduced = TimeLimits.callOrNil(engine,
        () -> engine.withQuietMode(() -> evaluate(call, argSize, options, engine, call)),
        MachineProfile.millis(MAX_RATIONALIZED_MILLIS));
    if (reduced.isNIL() || !reduced.isFree(S.Reduce, true)
        || (ast.arg2().isList() && !isSolvedFor(reduced, (IAST) ast.arg2()))) {
      return F.NIL;
    }
    if (argSize >= 3 && (ast.arg3() == S.Integers || ast.arg3() == S.Primes)) {
      return reduced;
    }
    // the bound 0 stays exact
    final long precision = inexactPrecision(ast.arg1());
    final IExpr inexact =
        precision > 0 ? engine.evaluate(F.N(reduced, F.ZZ(precision))) : engine.evalN(reduced);
    final IExpr numeric = engine.evaluate(
        F.subst(inexact, x -> x.isInexactNumber() && x.isZero() ? F.C0 : F.NIL));
    if (!numeric.equals(reduced)) {
      // `1` was unable to solve the system with inexact coefficients. The answer was obtained by
      // solving a corresponding exact system and numericizing the result.
      Errors.printMessage(S.Reduce, "ratnz", F.list(S.Reduce), engine);
    }
    return numeric;
  }

  /** Whether the expression consists of polynomial relations with inexact real numbers. */
  private static boolean hasInexactBounds(IExpr expr) {
    return !expr.isFree(x -> x.isInexactNumber(), true)
        && expr.isFree(x -> x.isInexactNumber() && !x.isReal(), true)
        && isPolynomialStatement(expr);
  }

  /** The least precision of the inexact numbers, or <code>0</code> if one is a machine number. */
  private static long inexactPrecision(IExpr expr) {
    final long[] precision = {Long.MAX_VALUE};
    expr.has(x -> {
      if (x.isInexactNumber()) {
        precision[0] = Math.min(precision[0],
            x.isMachineNumber() ? 0L : ((INum) x).precision());
      }
      return false;
    }, true);
    return precision[0] == Long.MAX_VALUE ? 0L : precision[0];
  }

  /**
   * An inequality which is linear in the last variable with a number as the coefficient, solved
   * for that variable: <code>Sin(u)&gt;v/2</code> is <code>v&lt;2*Sin(u)</code>. The rest has to
   * be real for all real values of the other variables.
   */
  private static @AllowNIL IExpr isolateLastVariable(IAST ast, EvalEngine engine) {
    final IExpr relation = ast.arg1();
    if (!relation.isAST2() || !isOrderRelation(relation.head()) || !ast.arg2().isList()
        || ast.arg2().argSize() < 2 || !((IAST) ast.arg2()).forAll(IExpr::isSymbol)) {
      return F.NIL;
    }
    final IAST variables = (IAST) ast.arg2();
    final IExpr v = variables.last();
    final IExpr difference =
        engine.evaluate(F.Expand(F.Subtract(relation.first(), relation.second())));
    final IExpr coefficient = engine.evaluate(F.Coefficient(difference, v));
    final IExpr rest = engine.evaluate(F.Expand(F.Subtract(difference, F.Times(coefficient, v))));
    if (!coefficient.isReal() || coefficient.isZero() || !rest.isFree(v)
        || !isRealOnReals(rest, variables)) {
      return F.NIL;
    }
    final IExpr bound = engine.evaluate(F.Divide(F.Negate(rest), coefficient));
    IExpr head = relation.head();
    if (coefficient.isNegative()) {
      head = head == S.Less ? S.Greater
          : head == S.LessEqual ? S.GreaterEqual : head == S.Greater ? S.Less : S.LessEqual;
    }
    return F.binaryAST2(head, v, bound);
  }

  /** Whether the expression is built from functions with real values at all real arguments. */
  private static boolean isRealOnReals(IExpr expr, IAST variables) {
    if (expr.isReal() || variables.contains(expr) || expr.isRealConstant()) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes() || expr.isAST(S.Sin, 2) || expr.isAST(S.Cos, 2)
        || expr.isAST(S.Sinh, 2) || expr.isAST(S.Cosh, 2) || expr.isAST(S.Tanh, 2)
        || expr.isAST(S.ArcTan, 2) || expr.isAST(S.Abs, 2)) {
      return ((IAST) expr).forAll(x -> isRealOnReals(x, variables));
    }
    return expr.isPower() && (expr.base() == S.E && isRealOnReals(expr.exponent(), variables)
        || expr.exponent().isInteger() && expr.exponent().isPositive()
            && isRealOnReals(expr.base(), variables));
  }

  /**
   * The result without conjunctions whose numeric bounds of a variable contradict each other, and
   * with <code>y==a</code> for <code>y&gt;=a&amp;&amp;y&lt;=a</code>.
   */
  private static IExpr pointCells(IExpr result, EvalEngine engine) {
    if (result.isOr()) {
      final IExpr cells = ((IAST) result).map(x -> pointCells(x, engine), 1);
      return cells.equals(result) ? result : engine.evaluate(cells);
    }
    if (!result.isAnd()) {
      return result;
    }
    // 1<y is y>1
    IAST conjunction = ((IAST) result).map(x -> x.isAST2() && isOrderRelation(x.head())
        && isNumericBound(
            F.binaryAST2(flippedRelation((ISymbol) x.head()), x.second(), x.first()))
                ? F.binaryAST2(flippedRelation((ISymbol) x.head()), x.second(), x.first())
                : pointCells(x, engine),
        1);
    if (conjunction.exists(IExpr::isFalse)) {
      return S.False;
    }
    for (int i = 1; i <= conjunction.argSize(); i++) {
      final IExpr lower = conjunction.get(i);
      if (!isNumericBound(lower)
          || !(lower.head() == S.Greater || lower.head() == S.GreaterEqual)) {
        continue;
      }
      for (int j = 1; j <= conjunction.argSize(); j++) {
        final IExpr upper = conjunction.get(j);
        if (!isNumericBound(upper) || !upper.first().equals(lower.first())
            || !(upper.head() == S.Less || upper.head() == S.LessEqual)) {
          continue;
        }
        if (engine.evaluate(F.Expand(F.Subtract(lower.second(), upper.second()))).isZero()) {
          if (lower.head() == S.Greater || upper.head() == S.Less) {
            return S.False;
          }
          final IExpr value = lower.second().leafCount() <= upper.second().leafCount()
              ? lower.second()
              : upper.second();
          conjunction = conjunction.setAtCopy(i, F.Equal(lower.first(), value)).removeAtCopy(j);
          return pointCells(conjunction.oneIdentity1(), engine);
        }
        if (engine.evalTrue(F.Greater(lower.second(), upper.second()))) {
          return S.False;
        }
      }
    }
    return conjunction.oneIdentity1();
  }

  private static boolean isPolynomialStatement(IExpr expr) {
    if (expr.isTrue() || expr.isFalse()) {
      return true;
    }
    if (expr.isAnd() || expr.isOr() || expr.isNot() || expr.isList()) {
      return ((IAST) expr).forAll(Reduce::isPolynomialStatement);
    }
    if (!expr.isAST() || expr.argSize() < 2 || !(isOrderRelation(expr.head())
        || expr.head() == S.Equal || expr.head() == S.Unequal || expr.head() == S.Inequality)) {
      return false;
    }
    final IAST symbols = new VariablesSet(expr).getVarList();
    return ((IAST) expr)
        .forAll(x -> isOrderRelation(x) || x == S.Equal || x.isPolynomial(symbols));
  }

  /** The largest number of values of a constant <code>C(1)</code> which are written one by one. */
  private static final int MAX_CONSTANT_VALUES = 20;

  /**
   * The conjunctions with an integer constant <code>C(1)</code>: trigonometric functions of its
   * multiples of <code>Pi</code> are evaluated, and if it has numeric bounds, each value is
   * inserted. A constant of the <code>statement</code> itself is a parameter and stays.
   */
  private static IExpr integerConstants(IExpr result, IAST statement, EvalEngine engine) {
    if (result.isOr()) {
      final IExpr alternatives =
          ((IAST) result).map(x -> integerConstants(x, statement, engine), 1);
      return alternatives.equals(result) ? result : engine.evaluate(alternatives);
    }
    if (!result.isAnd()) {
      return result;
    }
    IAST conjunction = (IAST) result;
    for (int i = 1; i <= conjunction.argSize(); i++) {
      final IExpr element = conjunction.get(i);
      if (!element.isAST(S.Element, 3) || element.second() != S.Integers
          || !isConstant(element.first())) {
        continue;
      }
      final IExpr k = element.first();
      final IExpr refined = conjunction.replaceAll(
          x -> x.isAST1() && x.isTrigFunction() && !x.isFree(k) ? refinedFunction(x, element, engine)
              : F.NIL);
      if (refined.isPresent()) {
        return integerConstants(engine.evaluate(refined), statement, engine);
      }
      if (!statement.isFree(k)) {
        continue;
      }
      double lower = Double.NEGATIVE_INFINITY;
      double upper = Double.POSITIVE_INFINITY;
      for (IExpr bound : conjunction) {
        if (bound.isAST2() && isOrderRelation(bound.head()) && bound.first().equals(k)
            && bound.second().isRealResult()) {
          final double value = bound.second().evalf();
          if (bound.head() == S.Greater || bound.head() == S.GreaterEqual) {
            lower = Math.max(lower, value);
          } else {
            upper = Math.min(upper, value);
          }
        }
      }
      if (!(upper - lower <= MAX_CONSTANT_VALUES) || Math.abs(lower) > Integer.MAX_VALUE) {
        continue;
      }
      // the bounds themselves decide about the first and the last value
      final IASTAppendable alternatives = F.ast(S.Or, MAX_CONSTANT_VALUES);
      for (long value = (long) Math.floor(lower) - 1; value <= upper + 1; value++) {
        alternatives.append(F.subst(conjunction, k, F.ZZ(value)));
      }
      return integerConstants(engine.evaluate(alternatives), statement, engine);
    }
    return result;
  }

  private static @AllowNIL IExpr refinedFunction(IExpr f, IExpr assumption, EvalEngine engine) {
    final IExpr refined = engine.evaluate(F.Refine(f, assumption));
    return refined.equals(f) ? F.NIL : refined;
  }

  /**
   * The result without the numeric bounds of a variable which follow from other conditions of the
   * same conjunction: <code>x&gt;0&amp;&amp;x&gt;=-1&amp;&amp;y==x</code> is
   * <code>x&gt;0&amp;&amp;y==x</code>.
   */
  private static IExpr withoutImpliedBounds(IExpr result, EvalEngine engine) {
    if (result.isOr()) {
      return ((IAST) result).map(x -> withoutImpliedBounds(x, engine), 1);
    }
    if (!result.isAnd()) {
      return result;
    }
    IAST conjunction = ((IAST) result).map(x -> withoutImpliedBounds(x, engine), 1);
    for (int i = 1; i <= conjunction.argSize(); i++) {
      final IExpr bound = conjunction.get(i);
      if (isNumericBound(bound) && isImplied((IAST) bound, i, conjunction, engine)
          || isExcludedByValues(bound, conjunction, engine)) {
        conjunction = conjunction.removeAtCopy(i);
        i--;
      }
    }
    return conjunction.oneIdentity1();
  }

  /**
   * Whether <code>unequal</code> is a condition <code>x!=c</code> or <code>x^2!=c</code> which holds
   * for all the values of <code>x</code> in the conjunction, like
   * <code>x==Log(3)+2*I*Pi*C(1)</code>.
   */
  private static boolean isExcludedByValues(IExpr unequal, IAST conjunction, EvalEngine engine) {
    if (!unequal.isAST(S.Unequal, 3) || !unequal.second().isNumericFunction(true)) {
      return false;
    }
    final IExpr number = unequal.second();
    IExpr variable = unequal.first();
    IAST excluded = F.list(number);
    if (variable.isPower() && variable.exponent().equals(F.C2)) {
      variable = variable.base();
      final IExpr root = engine.evaluate(F.Sqrt(number));
      excluded = F.list(root, engine.evaluate(F.Negate(root)));
    }
    if (!variable.isVariable() && !isConstant(variable)) {
      return false;
    }
    final IExpr unknown = variable;
    final IAST numbers = excluded;
    return conjunction.exists(x -> {
      final IAST values = x.isOr() ? (IAST) x : F.list(x);
      return values.forAll(value -> value.isEqual() && value.first().equals(unknown)
          && isNeverForIntegers(value.second(), numbers, engine));
    });
  }

  /** Whether the expression is an inequality between a symbol and a real number. */
  private static boolean isNumericBound(IExpr expr) {
    return expr.isAST2() && isOrderRelation(expr.head()) && expr.first().isSymbol()
        && !expr.first().isConstantAttribute() && expr.second().isNumericFunction(true)
        && expr.second().isRealResult();
  }

  private static boolean isOrderRelation(IExpr head) {
    return head == S.Less || head == S.LessEqual || head == S.Greater || head == S.GreaterEqual;
  }

  /** Whether another condition of the conjunction gives the bound at position <code>index</code>. */
  private static boolean isImplied(IAST bound, int index, IAST conjunction, EvalEngine engine) {
    final IExpr variable = bound.arg1();
    for (int i = 1; i <= conjunction.argSize(); i++) {
      final IExpr other = conjunction.get(i);
      if (i == index) {
        continue;
      }
      if (isNumericBound(other) && other.first().equals(variable)) {
        final boolean isLower = bound.head() == S.Greater || bound.head() == S.GreaterEqual;
        if (isLower != (other.head() == S.Greater || other.head() == S.GreaterEqual)) {
          continue;
        }
        if (bound.arg2().equals(other.second())) {
          if (bound.head() != other.head()
              && (other.head() == S.Less || other.head() == S.Greater)) {
            return true;
          }
        } else if (engine.evalTrue(F.binaryAST2(isLower ? S.Greater : S.Less, other.second(),
            bound.arg2()))) {
          return true;
        }
      } else {
        final IAST values = other.isOr() ? (IAST) other : F.unaryAST1(S.Or, other);
        if (values.forAll(x -> x.isEqual() && x.first().equals(variable)
            && x.second().isNumericFunction(true) && engine.evalTrue(bound.setAtCopy(1, x.second())))) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Whether the condition consists of polynomial inequalities with a parameter besides the
   * variables. All quantities in an inequality are real.
   */
  private static boolean isParametricOrdering(IExpr condition, IAST variables) {
    return isOrdering(condition)
        && !condition.isFree(x -> x.isVariable() && !variables.contains(x), false);
  }

  private static boolean isOrdering(IExpr condition) {
    if (condition.isAnd() || condition.isOr()) {
      return ((IAST) condition).forAll(x -> isOrdering(x));
    }
    if (!condition.isAST() || !isOrderRelation(condition.head())) {
      return false;
    }
    final IAST symbols = new VariablesSet(condition).getVarList();
    return ((IAST) condition).forAll(x -> x.isPolynomial(symbols));
  }

  /**
   * A conjunction with conditions <code>x&notin;domain</code> on its variables: the other conditions
   * are reduced, and the memberships are decided for every value they leave.
   *
   * @return {@link F#NIL} if there is no such condition or the rest isn't reduced
   */
  private static @AllowNIL IExpr withoutNonmembers(IAST ast, int argSize,
      final EvalEngine engine, IAST originalAST) {
    final int size = argSize > 0 ? argSize : ast.argSize();
    if (size < 2 || !(ast.arg1().isAnd() || ast.arg1().isList())) {
      return F.NIL;
    }
    final IAST variables = ast.arg2().makeList();
    final IAST statement = (IAST) ast.arg1();
    final IAST nonmembers =
        statement.select(x -> x.isAST(S.NotElement, 3) && variables.contains(x.first()));
    final IAST rest = statement.removeIf(x -> nonmembers.contains(x));
    if (nonmembers.isEmpty() || rest.isEmpty()) {
      return F.NIL;
    }
    final IExpr reduced = engine
        .evaluate(originalAST.setAtCopy(1, rest.setAtCopy(0, S.And).oneIdentity(S.True)));
    if (!reduced.isFree(S.Reduce, true)) {
      return F.NIL;
    }
    final IASTAppendable conjunction = F.ast(S.And, statement.argSize());
    conjunction.append(reduced);
    conjunction.appendArgs(nonmembers);
    return decideMemberships(S.LogicalExpand.of(engine, conjunction), ast, engine);
  }

  /**
   * Decide the memberships of a variable in the parts of a disjunction which give its value:
   * <code>x==I&amp;&amp;x&notin;Reals</code> is <code>x==I</code>.
   */
  private static IExpr decideMemberships(IExpr result, IAST ast, EvalEngine engine) {
    if (ast.argSize() < 2) {
      return result;
    }
    final IAST variables = ast.arg2().makeList();
    if (result.isOr()) {
      return engine.evaluate(
          ((IAST) result).map(S.Or, part -> decideMemberships(part, ast, engine)));
    }
    if (!result.isAnd()) {
      return result;
    }
    final IASTAppendable values = F.ListAlloc();
    for (IExpr part : (IAST) result) {
      if (part.isAST(S.Equal, 3) && variables.contains(part.first())
          && part.second().isFree(x -> variables.contains(x), true)) {
        values.append(F.Rule(part.first(), part.second()));
      }
    }
    if (values.isEmpty()) {
      return result;
    }
    return engine.evaluate(((IAST) result).map(S.And, part -> {
      if (SolveConditions.isMembership(part)) {
        final IExpr atValue = F.subst(part, values);
        if (atValue != part) {
          final IExpr decided = SolveConditions.decide(atValue, engine);
          return decided.isTrue() || decided.isFalse() ? decided : part;
        }
      }
      return part;
    }));
  }

  /** The domains a declaration <code>Element(x, domain)</code> in a Reduce statement may name. */
  private static boolean isDeclarationDomain(IExpr domain) {
    return domain == S.Integers || domain == S.Reals || domain == S.Rationals
        || domain == S.Primes || domain == S.Complexes || domain == S.Algebraics;
  }

  /**
   * A statement with domain declarations <code>Element(x, domain)</code> of variables which appear
   * nowhere else: they are their own part of the result, and the rest is reduced for the other
   * variables. <code>Element(x | y, domain)</code> declares each of the variables.
   *
   * @param ast the call without its options
   * @param optionRules the options of the call, passed on to the rewritten calls
   * @return {@link F#NIL} if there are no such declarations or the rest isn't reduced
   */
  @AllowNIL
  private static IExpr withDomainDeclarations(IAST ast, IAST optionRules, EvalEngine engine) {
    IExpr statement = ast.arg1();
    IAST conjuncts = statement.isAnd() ? (IAST) statement : F.And(statement);
    IAST variables = ast.arg2().makeList();
    IASTAppendable expanded = F.ast(S.And, conjuncts.argSize());
    boolean changed = false;
    for (IExpr conjunct : conjuncts) {
      if (conjunct.isAST(S.Element, 3) && conjunct.first().isAlternatives()
          && isDeclarationDomain(conjunct.second())
          && ((IAST) conjunct.first()).forAll(v -> variables.contains(v))) {
        for (IExpr v : (IAST) conjunct.first()) {
          expanded.append(F.Element(v, conjunct.second()));
        }
        changed = true;
      } else {
        expanded.append(conjunct);
      }
    }
    IASTAppendable declarations = F.ast(S.And);
    IASTAppendable rest = F.ast(S.And);
    for (int i = 1; i <= expanded.argSize(); i++) {
      IExpr conjunct = expanded.get(i);
      if (conjunct.isAST(S.Element, 3) && variables.contains(conjunct.first())
          && isDeclarationDomain(conjunct.second())) {
        final IExpr v = conjunct.first();
        boolean elsewhere = false;
        for (int j = 1; j <= expanded.argSize(); j++) {
          if (j != i && !expanded.get(j).isFree(v)) {
            elsewhere = true;
            break;
          }
        }
        if (!elsewhere) {
          declarations.append(conjunct);
          continue;
        }
      }
      rest.append(conjunct);
    }
    if (declarations.argSize() == 0) {
      if (changed) {
        return engine.evaluate(withOptions(ast.setAtCopy(1, expanded.oneIdentity1()), optionRules));
      }
      return F.NIL;
    }
    IExpr reduced = S.True;
    if (rest.argSize() > 0) {
      IAST others = variables.filter(F.ListAlloc(variables.argSize()),
          v -> declarations.forAll(d -> !d.first().equals(v)));
      IASTMutable call = ast.setAtCopy(1, rest.oneIdentity1());
      call.set(2, others);
      reduced = engine.evaluate(withOptions(call, optionRules));
      if (reduced.isAST(S.Reduce)) {
        return F.NIL;
      }
    }
    IASTAppendable result = F.ast(S.And, declarations.argSize() + 1);
    for (IExpr d : declarations) {
      if (d.second() == S.Complexes) {
        // a complex variable takes every value
        continue;
      }
      result.append(d);
      if (d.second() == S.Primes) {
        // the smallest prime is 2
        result.append(F.GreaterEqual(d.first(), F.C2));
      }
    }
    result.append(reduced);
    return engine.evaluate(result);
  }

  /** The call with the option rules appended. */
  private static IAST withOptions(IAST call, IAST optionRules) {
    if (optionRules.argSize() == 0) {
      return call;
    }
    IASTAppendable result = call.copyAppendable(optionRules.argSize());
    result.appendArgs(optionRules);
    return result;
  }

  @AllowNIL
  private IExpr evaluateReduce(IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    IExpr withRenamedVariables =
        SolveUtils.solveWithRenamedBuiltinVariables(originalAST, true, engine);
    if (withRenamedVariables.isPresent()) {
      // solved with the renamed variables, or unsolved there - which isn't tried a second time
      return withRenamedVariables.equals(originalAST) ? F.NIL : withRenamedVariables;
    }
    ast = SolveUtils.expandChainedEqual(ast);
    if (ast.arg1().has(x -> x.isAST()
        && x.head() instanceof org.matheclipse.core.expression.data.InterpolatingFunctionExpr
        && !x.isFree(y -> y.isVariable(), false), false)) {
      // an interpolating function is inexact data, which Reduce can't rationalize
      return Errors.printMessage(S.Reduce, "inex", F.CEmptyList, engine);
    }
    IExpr componentwise = ast.arg1().replaceAll(Reduce::componentEquations);
    if (componentwise.isPresent()) {
      // {a, b} == 0 and {a, b} == {c, d} are the equations of the components
      ast = ast.setAtCopy(1, componentwise);
    }
    if (ast.argSize() >= 2) {
      final IAST variables = ast.arg2().makeList();
      IExpr identities = ast.arg1().replaceAll(x -> identityOverParameters(x, variables, engine));
      if (identities.isPresent()) {
        // p == (p*u^2+p*v^2)/(u^2+v^2) holds for every p; a list of statements is their
        // conjunction, which drops the identities
        ast = ast.setAtCopy(1, engine.evaluate(
            identities.isList() ? ((IAST) identities).apply(S.And) : identities));
      }
    }
    SolveOptions solveOptions = SolveOptions.of(SolveOptions.REDUCE_KEYS, options);
    final boolean withOptions = argSize > 0 && argSize < ast.argSize();
    // the options, which a rewritten call of Reduce passes on
    final IAST optionRules = withOptions ? ast.subList(argSize + 1) : F.CEmptyList;
    if (withOptions) {
      ast = ast.copyUntil(argSize + 1);
    }
    // Reduce(statement) and Reduce(statement, domain): the variables are the symbols of the
    // statement
    final boolean domainOnly = ast.argSize() == 2 && (ast.arg2() == S.Reals
        || ast.arg2() == S.Integers || ast.arg2() == S.Complexes || ast.arg2() == S.Rationals);
    if (domainOnly || (ast.argSize() == 1 && !ast.arg1().isList())) {
      // a domain in Element(x, Integers) is no variable
      IAST symbols = new VariablesSet(ast.arg1()).getVarList()
          .removeIf(v -> v.isBuiltInSymbol());
      if (symbols.argSize() > (domainOnly ? 0 : 1) && ast.arg1().isFree(S.Element, true)) {
        ast = domainOnly ? F.ternaryAST3(S.Reduce, ast.arg1(), symbols, ast.arg2())
            : F.binaryAST2(S.Reduce, ast.arg1(), symbols);
      }
    }
    if (ast.argSize() >= 2) {
      IExpr declared = withDomainDeclarations(ast, optionRules, engine);
      if (declared.isPresent()) {
        return declared;
      }
    }
    if (ast.argSize() >= 3 && ast.arg3() == S.Reals) {
      IExpr nonreal = firstNonrealConstant(ast.arg1());
      if (nonreal.isPresent()) {
        // The system `1` contains a nonreal constant `2`. With the domain `3` specified, all
        // constants should be real.
        return Errors.printMessage(S.Reduce, "nddc", F.list(ast.arg1(), nonreal, S.Reals),
            engine);
      }
    } else if (ast.argSize() <= 2 && hasComplexValuedOrdering(ast.arg1(), engine)) {
      // E^(I*x) > 0 for a complex x holds where Re(x) is a multiple of 2*Pi: the interval and sign
      // methods assume real-valued functions and decided it from its value at one point
      return F.NIL;
    }
    if (ast.argSize() >= 2) {
      // the values of the variables of these domains are real
      final boolean reals = ast.argSize() >= 3 && (ast.arg3() == S.Reals
          || ast.arg3() == S.Integers || ast.arg3() == S.Rationals || ast.arg3() == S.Primes);
      final IAST variables = ast.arg2().makeList();
      IExpr finite = ast.arg1().replaceAll(x -> infiniteComparison(x, variables, reals, engine));
      if (finite.isPresent()) {
        ast = ast.setAtCopy(1, engine.evaluate(finite));
      }
    }
    if (!withOptions && ast.argSize() == 3 && ast.arg3() == S.Reals
        && (ast.arg2().isSymbol() || (ast.arg2().isList1() && ast.arg2().first().isSymbol()))) {
      // a polynomial in x^g: reduced for y = x^g, whose degree is g times smaller. Options such
      // as WorkingPrecision aren't passed on, so that it applies only without them
      ISymbol x = (ISymbol) (ast.arg2().isSymbol() ? ast.arg2() : ast.arg2().first());
      if (new VariablesSet(ast.arg1()).getVarList().argSize() == 1) {
        IExpr substituted = PowerSubstitution.reduce(ast.arg1(), x, engine);
        if (substituted.isPresent()) {
          return substituted;
        }
      }
    }
    if (!withOptions && ast.isAST2() && isParametricOrdering(ast.arg1(), ast.arg2().makeList())) {
      final IAST real = ast.appendClone(S.Reals);
      final IExpr result = evaluateReduce(real, 3, options, engine, real);
      if (result.isPresent() && result.isFree(S.Reduce)
          && isSolvedFor(result, ast.arg2().makeList())) {
        return result;
      }
    }
    // `Infinity` is the default of `Reduce`: the exact result is kept
    long precision =
        solveOptions.workingPrecision().isInfinity() ? SolveUtils.MACHINE_PRECISION_REQUESTED
            : SolveUtils.workingPrecision(ast, solveOptions.workingPrecision(), engine);
    if (precision == SolveUtils.INVALID_PRECISION) {
      return F.NIL;
    }

    // The engine's assumptions are deliberately not extended by `x∈Reals` over the reals: the sub
    // evaluations then decide relations like `x^2+y^2>0` as always true and drop conditions like
    // `a>0` of `a*x^2==1`, which gave wrong answers.
    final boolean twoRealVariables =
        ast.argSize() >= 2 && ast.arg2().isList2() && (ast.argSize() == 2 || ast.arg3() == S.Reals)
            && (ast.argSize() == 3 || !ast.arg1().isFree(t -> t.isAST(S.Less)
                || t.isAST(S.LessEqual) || t.isAST(S.Greater) || t.isAST(S.GreaterEqual), true));
    IExpr result = F.NIL;
    if (twoRealVariables && hasDenominator(ast.arg1(), (IAST) ast.arg2())) {
      // 1/x+1/y==1: the decomposition keeps the poles out, and solves for the second variable
      result = BivariateReduce.reduce(ast.arg1(), ast.arg2().first(), ast.arg2().second(), engine);
    }
    if (result.isNIL()) {
      result = reduce(ast, solveOptions, engine);
      if (result.isNIL() && twoRealVariables) {
        // two real variables: a cylindrical decomposition, if the second one is of degree 1
        result =
            BivariateReduce.reduce(ast.arg1(), ast.arg2().first(), ast.arg2().second(), engine);
      }
    }
    boolean decomposed = false;
    if (result.isNIL() && ast.argSize() >= 2 && ast.arg2().isList() && (twoRealVariables
        || (ast.isAST3() && ast.arg3() == S.Reals))) {
      // any number of real variables, of any degree
      result = CylindricalAlgebraicDecomposition.reduce(ast.arg1(), (IAST) ast.arg2(), engine);
      decomposed = true;
    }
    if (!decomposed && result.isPresent() && ast.isAST3() && ast.arg3() == S.Reals
        && ast.arg2().isList() && ast.arg2().argSize() >= 2
        && hasNestedRadical(result, (IAST) ast.arg2())) {
      // the conditions under which nested roots are real aren't sorted by the first variable, as the
      // cells of a decomposition are
      final IExpr cad =
          CylindricalAlgebraicDecomposition.reduce(ast.arg1(), (IAST) ast.arg2(), engine);
      if (cad.isPresent() && isSolvedFor(cad, (IAST) ast.arg2())) {
        result = cad;
      }
    }
    if (ast.isAST3() && ast.arg3() == S.Reals
        && (result.isNIL() || !isSolvedFor(result, ast.arg2().makeList()))
        && solveOptions.modulus().isZero()
        && !Resolve.hasQuantifier(ast.arg1())) {
      // the parameters are real too: they become the first variables of the decomposition, whose
      // result is then a case analysis on their values, e.g. `a*x>1` gives
      // `(a<0&&x<1/a)||(a>0&&x>1/a)`
      IAST variables = parametersFirst(ast.arg2().makeList(), ast.arg1());
      // without parameters the decomposition above has been tried with the same variables
      if (variables.isPresent() && variables.argSize() <= MAX_DECOMPOSITION_VARIABLES
          && !(decomposed && variables.equals(ast.arg2()))) {
        IExpr cad = CylindricalAlgebraicDecomposition.reduce(ast.arg1(), variables, engine);
        if (cad.isPresent()) {
          result = cad;
        }
      }
    }
    if (result.isNIL()) {
      return F.NIL;
    }
    result = distinctConjuncts(result);
    if (ast.argSize() >= 2) {
      result = withDecidedConjuncts(result, ast.arg2().makeList(), engine);
    }
    result = withParameterDenominators(ast, result, engine);
    if (precision != SolveUtils.MACHINE_PRECISION_REQUESTED) {
      // the reduction itself is exact; the requested precision is applied to its result
      result = engine.evaluate(F.N(result, F.ZZ(precision)));
    }
    return result;
  }

  /** Test for a root of the variables which contains another one: <code>Sqrt(x-Sqrt(x))</code>. */
  private static boolean hasNestedRadical(IExpr expr, IAST variables) {
    final java.util.function.Predicate<IExpr> radical = x -> x.isPower() && x.exponent().isFraction()
        && !isFreeOfAll(x.base(), variables);
    return expr.has(x -> radical.test(x) && x.base().has(radical, true), true);
  }

  /**
   * A comparison with <code>Infinity</code> or <code>-Infinity</code> on one side. A real value is
   * finite: <code>f &gt; Infinity</code>, <code>f &lt;= -Infinity</code> and
   * <code>f == Infinity</code> never hold, <code>f &lt; Infinity</code> and
   * <code>f &gt; -Infinity</code> hold wherever <code>f</code> is real - over the reals in the
   * domain of <code>f</code>, else for a real <code>x</code> if <code>f</code> is linear in its
   * only variable <code>x</code> with real coefficients, and where <code>Im(f) == 0</code> for
   * another polynomial <code>f</code>. A chain with an infinite element is split into its
   * comparisons.
   *
   * @return {@link F#NIL} if <code>expr</code> isn't such a comparison or its condition isn't known
   */
  private static @AllowNIL IExpr infiniteComparison(IExpr expr, IAST variables, boolean reals,
      EvalEngine engine) {
    if (expr.isAST(S.Inequality) && expr.argSize() >= 5 && (expr.argSize() & 1) != 0
        && ((IAST) expr).exists(x -> x.isInfinity() || x.isNegativeInfinity())) {
      final IAST chain = (IAST) expr;
      IASTAppendable and = F.ast(S.And, chain.argSize() / 2);
      for (int i = 1; i + 2 <= chain.argSize(); i += 2) {
        final IAST relation = F.binaryAST2(chain.get(i + 1), chain.get(i), chain.get(i + 2));
        and.append(infiniteComparison(relation, variables, reals, engine).orElse(relation));
      }
      return and;
    }
    if (expr.argSize() >= 3 && swappedComparison(expr.head()).isPresent()
        && ((IAST) expr).exists(x -> x.isInfinity() || x.isNegativeInfinity())) {
      // -Infinity < x < 3
      final IAST chain = (IAST) expr;
      IASTAppendable and = F.ast(S.And, chain.argSize());
      for (int i = 1; i < chain.argSize(); i++) {
        final IAST relation = F.binaryAST2(chain.head(), chain.get(i), chain.get(i + 1));
        and.append(infiniteComparison(relation, variables, reals, engine).orElse(relation));
      }
      return and;
    }
    if (!expr.isAST2() || expr.isFree(x -> x.isInfinity() || x.isNegativeInfinity(), false)) {
      return F.NIL;
    }
    IExpr head = expr.head();
    IExpr lhs = expr.first();
    IExpr rhs = expr.second();
    if (lhs.isInfinity() || lhs.isNegativeInfinity()) {
      final IExpr swapped = swappedComparison(head);
      if (swapped.isNIL()) {
        return F.NIL;
      }
      head = swapped;
      IExpr temp = lhs;
      lhs = rhs;
      rhs = temp;
    }
    if (!(rhs.isInfinity() || rhs.isNegativeInfinity()) || lhs.isInfinity()
        || lhs.isNegativeInfinity() || lhs.isFree(x -> variables.exists(v -> v.equals(x)), true)) {
      return F.NIL;
    }
    final boolean positive = rhs.isInfinity();
    // a real value and the value of a polynomial are finite; Log(0) is -Infinity
    final boolean finite = reals || lhs.isPolynomial(new VariablesSet(lhs).getVarList());
    if (head == S.Equal) {
      return finite ? S.False : F.NIL;
    }
    final boolean upper = head == S.Less || head == S.LessEqual;
    final boolean lower = head == S.Greater || head == S.GreaterEqual;
    if (!upper && !lower) {
      return F.NIL;
    }
    if (upper != positive) {
      // f > Infinity, f < -Infinity; f >= Infinity holds where f is Infinity
      return finite || head == S.Less || head == S.Greater ? S.False : F.NIL;
    }
    if (reals) {
      if (!new VariablesSet(lhs).getVarList().forAll(v -> variables.exists(v::equals))) {
        // the domain gives no conditions on the parameters
        return isPolynomialWithFiniteCoefficients(lhs, variables, engine) ? S.True : F.NIL;
      }
      if (lhs.isPolynomial(variables) && lhs.isFree(x -> x.isNumber() && !x.isReal(), true)) {
        return S.True;
      }
      IExpr domain = engine.evalQuiet(F.FunctionDomain(lhs, variables));
      return domain.isAST(S.FunctionDomain) ? F.NIL : domain;
    }
    IAST lhsVariables = new VariablesSet(lhs).getVarList();
    if (lhsVariables.isAST1() && variables.exists(v -> v.equals(lhsVariables.arg1()))
        && lhs.isPolynomial(lhsVariables)) {
      final IExpr x = lhsVariables.arg1();
      IExpr coefficients = engine.evalQuiet(F.CoefficientList(lhs, x));
      if (coefficients.isList() && coefficients.argSize() == 2
          && ((IAST) coefficients).forAll(c -> c.isRealResult())) {
        return F.Element(x, S.Reals);
      }
    }
    if (lhs.isPolynomial(lhsVariables) && lhsVariables.forAll(v -> variables.exists(v::equals))) {
      // a polynomial is finite: the comparison only requires a real value. The real and imaginary
      // parts of a polynomial of a high degree may not be solvable in time
      final IExpr imaginaryPart = F.Equal(F.Im(lhs), F.C0);
      final IExpr real = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.Reduce(imaginaryPart, variables)),
          MachineProfile.millis(REAL_VALUE_MILLIS));
      return real.isPresent() && real.isFree(S.Reduce, true) ? real : F.NIL;
    }
    return F.NIL;
  }

  /**
   * Whether <code>f</code> is a polynomial of the variables whose coefficients have finite values
   * for all values of their parameters, like <code>y+Sqrt(c)</code>.
   */
  private static boolean isPolynomialWithFiniteCoefficients(IExpr f, IAST variables,
      EvalEngine engine) {
    return f.isPolynomial(variables) && f.isFree(x -> {
      if (x.isNumber()) {
        return !x.isReal();
      }
      if (!x.isAST() || x.isNumericFunction(true) || x.isPlus() || x.isTimes()) {
        return false;
      }
      return !(x.isPower() && x.exponent().isRational() && x.exponent().isPositive());
    }, false);
  }

  /** The time for the condition of a real value of a polynomial, in milliseconds. */
  private static final long REAL_VALUE_MILLIS = 1000L;

  /** The comparison of the swapped sides: <code>a &lt; b</code> is <code>b &gt; a</code>. */
  private static @AllowNIL IExpr swappedComparison(IExpr head) {
    if (head == S.Less) {
      return S.Greater;
    }
    if (head == S.LessEqual) {
      return S.GreaterEqual;
    }
    if (head == S.Greater) {
      return S.Less;
    }
    if (head == S.GreaterEqual) {
      return S.LessEqual;
    }
    if (head == S.Equal) {
      return S.Equal;
    }
    return F.NIL;
  }

  /**
   * <code>True</code> for an equation of the variables whose sides agree as rational functions over
   * a denominator of the parameters only: <code>p == (p*u^2+p*v^2)/(u^2+v^2)</code> holds for
   * every <code>p</code>, as a generic statement about the parameters <code>u, v</code>. A
   * denominator of the variables is kept: <code>x == x^2/x</code> fails at <code>x == 0</code>.
   *
   * @return {@link F#NIL} if <code>expr</code> isn't such an equation
   */
  @AllowNIL
  private static IExpr identityOverParameters(IExpr expr, IAST variables, EvalEngine engine) {
    if (expr.isAST(S.Equal, 3) && expr.first().isList() && expr.second().isList()) {
      // {a, b} == {c, d}: an identity if every component is one
      IExpr components = engine.evalQuiet(F.Thread(expr));
      return components.isList() && ((IAST) components).forAll(
          c -> c.isTrue() || identityOverParameters(c, variables, engine).isTrue()) ? S.True
              : F.NIL;
    }
    if (!expr.isAST(S.Equal, 3) || expr.isFree(x -> variables.contains(x), true)
        || expr.isFree(x -> x.isPower() && x.exponent().isNegative() && !x.base().isNumber(),
            true)) {
      return F.NIL;
    }
    IExpr together = engine.evalQuiet(F.Together(F.Subtract(expr.first(), expr.second())));
    if (!together.isZero()) {
      return F.NIL;
    }
    IExpr denominators = engine.evalQuiet(F.Times(F.Denominator(F.Together(expr.first())),
        F.Denominator(F.Together(expr.second()))));
    return denominators.isFree(x -> variables.contains(x), true) ? S.True : F.NIL;
  }

  /**
   * The equations of the components of an equation between a list and a scalar:
   * <code>{a, b} == 0</code> is <code>a == 0 &amp;&amp; b == 0</code>.
   *
   * @return {@link F#NIL} if <code>expr</code> isn't such an equation
   */
  private static IExpr componentEquations(IExpr expr) {
    if (!expr.isEqual() || expr.argSize() != 2) {
      return F.NIL;
    }
    IExpr lhs = expr.first();
    IExpr rhs = expr.second();
    if (lhs.isList() == rhs.isList()) {
      // an equation between two lists is reduced as it is
      return F.NIL;
    }
    IAST list = (IAST) (lhs.isList() ? lhs : rhs);
    IExpr scalar = lhs.isList() ? rhs : lhs;
    IASTAppendable and = F.ast(S.And, list.argSize());
    for (IExpr component : list) {
      IExpr equation =
          lhs.isList() ? F.Equal(component, scalar) : F.Equal(scalar, component);
      IExpr components = componentEquations(equation);
      if (components.isAnd()) {
        and.appendArgs((IAST) components);
      } else {
        and.append(components.orElse(equation));
      }
    }
    return and;
  }

  /**
   * A single equation <code>lhs == rhs</code> solved as <code>x == value</code> holds only where its
   * denominators in the parameters don't vanish: <code>2*y == a/b + 1</code> gives
   * <code>b != 0 &amp;&amp; y == (a+b)/(2*b)</code>.
   *
   * @return <code>result</code> if the equation has no such denominator
   */
  private static IExpr withParameterDenominators(IAST ast, IExpr result, EvalEngine engine) {
    IExpr solved = result;
    while (solved.isAST(S.Or, 2) || solved.isAST(S.And, 2)) {
      solved = solved.first();
    }
    if (!solved.isEqual() || ast.argSize() < 2 || !ast.arg1().isEqual()) {
      return result;
    }
    result = solved;
    IExpr variable = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
    if (!variable.isSymbol() || !result.first().equals(variable)) {
      return result;
    }
    IExpr equation = ast.arg1();
    IExpr denominator = engine.evalQuiet(
        F.Denominator(F.Together(F.Subtract(equation.first(), equation.second()))));
    if (denominator.isTimes() && denominator.first().isNumber()) {
      denominator = ((IAST) denominator).rest().oneIdentity1();
    }
    if (denominator.isNumber() || !denominator.isFree(variable, true)) {
      return result;
    }
    IExpr condition = engine.evaluate(F.Unequal(denominator, F.C0));
    if (condition.isTrue()) {
      return result;
    }
    return F.And(condition, result);
  }

  /** The first complex number of the system, or {@link F#NIL}. */
  @AllowNIL
  static IExpr firstNonrealConstant(IExpr system) {
    IExpr[] found = {F.NIL};
    system.isFree(x -> {
      if (x.isComplex() || x.isComplexNumeric()) {
        found[0] = x;
        return true;
      }
      return false;
    }, true);
    return found[0];
  }

  /** Whether an ordering relation of the condition compares a complex-valued expression. */
  private static boolean hasComplexValuedOrdering(IExpr condition, EvalEngine engine) {
    return !condition.isFree(relation -> relation.isAST2()
        && (relation.isAST(S.Less) || relation.isAST(S.LessEqual) || relation.isAST(S.Greater)
            || relation.isAST(S.GreaterEqual))
        && isVisiblyComplex(engine.evaluate(F.Subtract(relation.first(), relation.second())),
            condition),
        true);
  }

  /**
   * Whether the expression has a non real number outside of <code>Re</code>, <code>Im</code>,
   * <code>Abs</code> and <code>Arg</code>, whose values are real: <code>Abs(z-2*I)</code> is
   * real-valued for a complex <code>z</code>, which the real and imaginary parts reduce. Inside
   * these functions a non real number counts if their argument has a variable which the condition
   * orders, and so is real: the real case split of <code>Abs(x-2*I)</code> would compare complex
   * values.
   *
   * @param condition the whole condition, which tells the real variables
   */
  private static boolean isVisiblyComplex(IExpr expr, IExpr condition) {
    if (expr.isComplex() || expr.isComplexNumeric()) {
      return true;
    }
    if (!expr.isAST()) {
      return false;
    }
    if (expr.isFunctionID(ID.Re, ID.Im, ID.Abs, ID.Arg)) {
      return !expr.isFree(x -> x.isComplex() || x.isComplexNumeric(), true)
          && new VariablesSet(expr).toSet().stream()
              .anyMatch(variable -> containsOrderRelation(condition, variable));
    }
    for (IExpr arg : (IAST) expr) {
      if (isVisiblyComplex(arg, condition)) {
        return true;
      }
    }
    return false;
  }

  /** Whether a denominator of the expression has one of the variables. */
  private static boolean hasDenominator(IExpr expr, IAST variables) {
    return !expr.isFree(t -> t.isPower() && t.exponent().isInteger() && t.exponent().isNegative()
        && !t.base().isFree(v -> variables.contains(v), true), true);
  }

  /**
   * Determine the roots of an equation with the {@link S#Cubics} and {@link S#Quartics} options of
   * this {@code Reduce} call, so that a general cubic or quartic is represented by inert
   * {@link S#Root} objects unless the caller asked for the explicit radicals.
   *
   * @param equation the equation to solve
   * @param variable the variable to solve for
   * @param options the options of this call
   * @param engine the evaluation engine
   */
  /**
   * The real solutions of <code>polynomial == 0</code> for a polynomial of a high degree, which is
   * not factored for them: <code>x == r1 || x == r2 || ...</code>, or <code>False</code> if there
   * is no real root.
   *
   * @return {@link F#NIL} if the polynomial is none of these, see
   *         {@link RootsFunctions#realRootsOfHighDegree(IExpr, IExpr, EvalEngine)}
   */
  private static IExpr realRootsOfHighDegree(IExpr polynomial, IExpr variable,
      EvalEngine engine) {
    IAST realRoots = realRootsWithoutFactoring(polynomial, variable, engine);
    if (realRoots.isNIL()) {
      return F.NIL;
    }
    if (realRoots.isEmpty()) {
      return S.False;
    }
    // unevaluated equations: evaluating x == Root(...) would compare the two sides numerically
    return F.mapRange(S.Or, 1, realRoots.size(),
        i -> F.binaryAST2(S.Equal, variable, realRoots.get(i))).oneIdentity0();
  }

  /**
   * All real roots, in ascending order, of a polynomial whose roots in radicals don't show which
   * of them are real: one of a high degree with rational coefficients, and one with irrational
   * real coefficients like <code>x^3-E*x+1</code>. The three real roots of such a cubic are sums
   * of cube roots of complex numbers, and one of a higher degree has no roots in radicals.
   *
   * @return {@link F#NIL} if the polynomial is none of these, or it isn't proved which roots are
   *         real
   */
  private static @AllowNIL IAST realRootsWithoutFactoring(IExpr polynomial, IExpr variable,
      EvalEngine engine) {
    final IAST rational = RootsFunctions.realRootsOfHighDegree(polynomial, variable, engine);
    if (rational.isPresent()) {
      return rational;
    }
    if (!polynomial.isPolynomial(variable) || S.Exponent.of(engine, polynomial, variable)
        .toIntDefault() < 3) {
      return F.NIL;
    }
    final double[] real = RootsFunctions.provedRealRoots(polynomial, variable, engine);
    if (real == null) {
      return F.NIL;
    }
    // the radicals of a general quartic are large
    final IExpr radicals = Solve.isGeneralQuartic(polynomial, variable, engine) ? F.NIL
        : S.Roots.ofNIL(engine, F.Equal(polynomial, F.C0), variable,
            F.Rule(S.Multiplicity, F.C0));
    if (radicals.isPresent() && radicals.isFree(S.Roots)) {
      final IAST branches = branchesFromSolvedForm(radicals, variable, F.CEmptyList);
      if (branches.isPresent()) {
        final List<IExpr> exacts = new ArrayList<IExpr>();
        final List<Double> values = new ArrayList<Double>();
        for (IExpr branch : branches) {
          final IExpr root = engine.evaluate(branch.first());
          if (root.isRealResult()) {
            insertSortedDistinct(exacts, values, root, engine.evalQuiet(F.N(root)).evalfNaN());
          }
        }
        if (exacts.size() == real.length) {
          return F.ListAlloc(exacts);
        }
      }
    }
    return RootsFunctions.realRootObjects(polynomial, variable, real.length);
  }

  private static IExpr rootsOf(IExpr equation, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    IExpr[] rootsOptions = options.rootsOptions();
    return S.Roots.ofNIL(engine, equation, variable, rootsOptions[0], rootsOptions[1],
        F.Rule(S.Multiplicity, F.C0));
  }

  /**
   * Reduce a relation in which the variable occurs only inside one integer valued kernel
   * <code>k = Floor(u)</code>, <code>Ceiling(u)</code>, <code>IntegerPart(u)</code> or
   * <code>Round(u)</code>. The relation is reduced for <code>k</code> over the {@link S#Integers},
   * each condition on <code>k</code> becomes an interval of <code>u</code>, and that is reduced for
   * the variable over the {@link S#Reals}: <code>Floor(2*x-1)==3</code> gives
   * <code>x&gt;=2&amp;&amp;x&lt;5/2</code>.
   *
   * @return the reduced relation, or {@link F#NIL} if the relation doesn't have this shape
   */
  private static IExpr reduceIntegerValuedKernel(IExpr expr, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    IExpr rewritten = integerValuedKernelIntervals(expr, variable, options, engine);
    if (rewritten.isNIL() && expr.isAnd()) {
      // `Floor(x)<2 && x>0`: every conjunct which has the shape is rewritten on its own
      IASTMutable and = ((IAST) expr).copy();
      for (int i = 1; i < and.size(); i++) {
        IExpr conjunct = integerValuedKernelIntervals(and.get(i), variable, options, engine);
        if (conjunct.isPresent()) {
          and.set(i, conjunct);
          rewritten = and;
        }
      }
    }
    if (rewritten.isNIL()) {
      rewritten = floorSumIntervals(expr, variable, options, engine);
    }
    if (rewritten.isNIL()) {
      return F.NIL;
    }
    IExpr reduced = reduceRecursive(rewritten, variable, S.Reals, options, engine);
    return reduced.isPresent() && reduced.isFree(S.Reduce) ? reduced : F.NIL;
  }

  /** The least common multiple of the factors of the variable in a sum of floors. */
  private static final int MAX_FLOOR_PERIOD = 12;

  /**
   * The intervals of a relation in which the variable occurs only in <code>Floor(c*x)</code> with
   * positive integer factors <code>c</code>. With <code>m == Floor(x)</code> and the fractional
   * part of <code>x</code> in <code>[i/L, (i+1)/L)</code> for the least common multiple
   * <code>L</code> of the factors, <code>Floor(c*x) == c*m + Floor(c*i/L)</code>, so the relation is
   * one in the integer <code>m</code> for each <code>i</code>. <code>Floor(x)+Floor(2*x)==4</code>
   * is <code>3/2&lt;=x&lt;2</code>.
   *
   * @return {@link F#NIL} if the relation has another shape, or an integer solution set is
   *         infinite
   */
  @AllowNIL
  private static IExpr floorSumIntervals(IExpr expr, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    Set<IExpr> kernels = new LinkedHashSet<IExpr>();
    collectIntegerValuedKernels(expr, variable, kernels);
    if (kernels.size() < 2) {
      return F.NIL;
    }
    int period = 1;
    List<IExpr> factors = new ArrayList<IExpr>();
    for (IExpr kernel : kernels) {
      if (!kernel.isAST(S.Floor, 2)) {
        return F.NIL;
      }
      IExpr[] linear = linearCoefficients(kernel.first(), variable, engine);
      if (linear == null || !linear[0].isZero() || !linear[1].isInteger()
          || !linear[1].isPositive()) {
        return F.NIL;
      }
      int c = linear[1].toIntDefault();
      if (c <= 0 || c > MAX_FLOOR_PERIOD) {
        return F.NIL;
      }
      factors.add(linear[1]);
      period = period / gcd(period, c) * c;
      if (period > MAX_FLOOR_PERIOD) {
        return F.NIL;
      }
    }
    ISymbol m = F.Dummy("m");
    IASTAppendable intervals = F.OrAlloc(period);
    for (int i = 0; i < period; i++) {
      final int index = i;
      final int l = period;
      IExpr inM = F.subst(expr, t -> {
        if (t.isAST(S.Floor, 2) && kernels.contains(t)) {
          IExpr[] linear = linearCoefficients(t.first(), variable, engine);
          int c = linear[1].toIntDefault();
          return F.Plus(F.Times(linear[1], m), F.ZZ((c * index) / l));
        }
        return F.NIL;
      });
      if (!inM.isFree(variable, true)) {
        // the variable occurs outside of the floors
        return F.NIL;
      }
      IExpr solution = reduceRecursive(inM, m, S.Integers, options, engine);
      if (solution.isNIL() || !solution.isFree(S.Reduce)) {
        return F.NIL;
      }
      if (solution.isFalse()) {
        continue;
      }
      IAST values = solution.isOr() ? (IAST) solution : F.Or(solution);
      for (IExpr value : values) {
        if (!value.isEqual() || !value.first().equals(m) || !value.second().isInteger()) {
          // infinitely many values of m
          return F.NIL;
        }
        IExpr lower = engine.evaluate(F.Plus(value.second(), F.QQ(i, period)));
        IExpr upper = engine.evaluate(F.Plus(value.second(), F.QQ(i + 1, period)));
        intervals.append(F.And(F.GreaterEqual(variable, lower), F.Less(variable, upper)));
      }
    }
    return intervals.argSize() == 0 ? S.False : intervals.oneIdentity1();
  }

  private static int gcd(int a, int b) {
    return b == 0 ? a : gcd(b, a % b);
  }

  /**
   * The intervals of the argument <code>u</code> of the only integer valued kernel of the relation,
   * or {@link F#NIL}.
   */
  private static IExpr integerValuedKernelIntervals(IExpr expr, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    Set<IExpr> kernels = new LinkedHashSet<IExpr>();
    collectIntegerValuedKernels(expr, variable, kernels);
    if (kernels.size() != 1) {
      return F.NIL;
    }
    IExpr kernel = kernels.iterator().next();
    ISymbol k = F.Dummy("k");
    IExpr inK = F.subst(expr, x -> x.equals(kernel) ? k : F.NIL);
    if (!inK.isFree(variable, true)) {
      // the variable occurs outside of the kernel too
      return F.NIL;
    }
    IExpr integerSolution = reduceRecursive(inK, k, S.Integers, options, engine);
    if (integerSolution.isNIL() || !integerSolution.isFree(S.Reduce)) {
      return F.NIL;
    }
    return kernelConditionToIntervals(expandComparators(integerSolution), k, kernel.headID(),
        kernel.first());
  }

  private static void collectIntegerValuedKernels(IExpr expr, IExpr variable, Set<IExpr> kernels) {
    if (!expr.isAST() || expr.isFree(variable, true)) {
      return;
    }
    if (expr.isAST1() && expr.isFunctionID(ID.Floor, ID.Ceiling, ID.IntegerPart, ID.Round)) {
      kernels.add(expr);
      return;
    }
    for (IExpr arg : (IAST) expr) {
      collectIntegerValuedKernels(arg, variable, kernels);
    }
  }

  /**
   * Translate a reduced condition on the integer value <code>k</code> of the kernel
   * <code>head(u)</code> into relations of <code>u</code>, e.g. <code>k==3</code> of
   * <code>Floor(u)</code> into <code>u&gt;=3&amp;&amp;u&lt;4</code>.
   *
   * @return {@link F#NIL} if the condition contains anything else than integer bounds of
   *         <code>k</code>
   */
  private static IExpr kernelConditionToIntervals(IExpr condition, IExpr k, int headID, IExpr u) {
    if (condition.isTrue() || condition.isFalse()) {
      return condition;
    }
    if (condition.isAST(S.Element, 3) && condition.first().equals(k)
        && condition.second() == S.Integers) {
      return S.True;
    }
    if (condition.isAnd() || condition.isOr()) {
      IAST ast = (IAST) condition;
      IASTAppendable result = F.ast(ast.head(), ast.argSize());
      for (IExpr arg : ast) {
        IExpr translated = kernelConditionToIntervals(arg, k, headID, u);
        if (translated.isNIL()) {
          return F.NIL;
        }
        result.append(translated);
      }
      return result;
    }
    if (!condition.isAST2() || !condition.first().equals(k) || !condition.second().isInteger()) {
      return F.NIL;
    }
    IInteger n = (IInteger) condition.second();
    switch (condition.headID()) {
      case ID.Equal:
        return F.And(kernelAtLeast(headID, u, n), kernelAtMost(headID, u, n));
      case ID.GreaterEqual:
        return kernelAtLeast(headID, u, n);
      case ID.Greater:
        return kernelAtLeast(headID, u, n.inc());
      case ID.LessEqual:
        return kernelAtMost(headID, u, n);
      case ID.Less:
        return kernelAtMost(headID, u, n.dec());
      default:
        return F.NIL;
    }
  }

  /** The values of <code>u</code> with <code>head(u) &gt;= n</code>. */
  private static IExpr kernelAtLeast(int headID, IExpr u, IInteger n) {
    switch (headID) {
      case ID.Floor:
        return F.GreaterEqual(u, n);
      case ID.Ceiling:
        return F.Greater(u, n.dec());
      case ID.IntegerPart:
        // truncation towards zero: IntegerPart(u) >= 1 is u >= 1, IntegerPart(u) >= 0 is u > -1
        return n.isPositive() ? F.GreaterEqual(u, n) : F.Greater(u, n.dec());
      default:
        // Round rounds half to even, so n-1/2 rounds to n exactly for an even n
        IExpr half = F.Subtract(n, F.C1D2);
        return n.isEven() ? F.GreaterEqual(u, half) : F.Greater(u, half);
    }
  }

  /** The values of <code>u</code> with <code>head(u) &lt;= n</code>. */
  private static IExpr kernelAtMost(int headID, IExpr u, IInteger n) {
    switch (headID) {
      case ID.Floor:
        return F.Less(u, n.inc());
      case ID.Ceiling:
        return F.LessEqual(u, n);
      case ID.IntegerPart:
        // IntegerPart(u) <= 0 is u < 1, IntegerPart(u) <= -1 is u <= -1
        return n.isNegative() ? F.LessEqual(u, n) : F.Less(u, n.inc());
      default:
        IExpr half = F.Plus(n, F.C1D2);
        return n.isEven() ? F.LessEqual(u, half) : F.Less(u, half);
    }
  }

  /**
   * Reduce relations which don't mention the variable of the reduction over their own variables,
   * e.g. <code>a^2&lt;4</code> becomes <code>a&gt;-2&amp;&amp;a&lt;2</code>. A condition which
   * can't be reduced is kept as it is.
   */
  private static IExpr reduceParameterConditions(IExpr conditions, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    IAST parameters = new VariablesSet(conditions).getVarList();
    if (parameters.isEmpty()) {
      return engine.evaluate(conditions);
    }
    IExpr reduced = reduceRecursive(conditions, parameters, domain, options, engine);
    return reduced.isPresent() && reduced.isFree(S.Reduce) ? reduced : engine.evaluate(conditions);
  }

  /**
   * Reduce a sub problem, quietly, with the options of the outer call which change its result.
   *
   * @param options the options of the outer call, or <code>null</code> for the defaults
   */
  /**
   * Over the reals every variable is real, so the parts <code>Re</code>, <code>Im</code> and
   * <code>Conjugate</code> in the sides of the relations are worked out exactly by
   * <code>ComplexExpand</code>: <code>Im(2*I*x)&gt;1</code> is <code>2*x&gt;1</code>.
   */
  private static IExpr complexExpandRealParts(IExpr condition, EvalEngine engine) {
    final java.util.function.Predicate<IExpr> part =
        e -> e.isAST(S.Re, 2) || e.isAST(S.Im, 2) || e.isAST(S.Conjugate, 2);
    if (!condition.has(part, true)) {
      return condition;
    }
    return condition.replaceAll(x -> {
      if ((x.isComparatorFunction() || x.isAST(S.Unequal)) && x.has(part, true)) {
        IASTMutable relation = ((IAST) x).copy();
        for (int i = 1; i < relation.size(); i++) {
          if (relation.get(i).has(part, true)) {
            IExpr expanded = engine.evalQuiet(F.ComplexExpand(relation.get(i)));
            if (expanded.isFree(S.ComplexExpand)) {
              relation.set(i, expanded);
            }
          }
        }
        return engine.evaluate(relation);
      }
      return F.NIL;
    }).orElse(condition);
  }

  private static IExpr reduceRecursive(IExpr condition, IExpr variables, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    IASTAppendable call = F.ast(S.Reduce, 6);
    call.append(condition);
    call.append(variables);
    call.append(domain);
    if (options != null) {
      call.appendArgs(options.reduceRecursionRules());
    }
    if (!call.isFree(S.C)) {
      // the numbers of the constants depend on the whole problem
      return engine.evalQuiet(call);
    }
    return engine.evalPartQuiet(call, MONOTONE_DEPTH.get()[0], x -> x.isFree(S.Reduce),
        x -> x.isFree(S.C));
  }

  /**
   * Reduce a linear condition with {@link RationalQE}: over the {@link S#Rationals}, or over the
   * reals when it contains inequalities which make every one of its variables real.
   *
   * @param rationals <code>true</code> for the {@link S#Rationals}
   * @return {@link F#NIL} if the condition isn't linear or not of this kind
   */
  private static IExpr reduceLinear(IExpr condition, IAST vars, ISymbol domain, EvalEngine engine) {
    final boolean rationals = domain == S.Rationals;
    if (condition.isList()) {
      condition = ((IAST) condition).setAtCopy(0, S.And);
    }
    if (!condition.isFree(S.Element)) {
      // the lowering reads a membership as true, which only holds over a discrete domain
      return F.NIL;
    }
    Formula formula = Lowering.lower(condition);
    if (formula == null || formula.containsDivisibility()) {
      return F.NIL;
    }
    if (domain == S.Reals ? !RationalQE.hasOrdering(formula)
        : !rationals && !RationalQE.isRealFormula(formula)) {
      // over the complexes only an ordering relation makes a variable real
      return F.NIL;
    }
    List<Variable> targets = new ArrayList<Variable>(vars.argSize());
    for (IExpr variable : vars) {
      if (!variable.isSymbol()) {
        return F.NIL;
      }
      targets.add(Variable.free((ISymbol) variable));
    }
    IExpr reduced = RationalQE.reduce(formula, targets, rationals);
    return reduced.isPresent() ? engine.evaluate(reduced) : F.NIL;
  }

  /** Test if <code>domain</code> is one of the domains {@code Reduce} supports. */
  private static boolean isReduceDomain(IExpr domain) {
    return domain == S.Reals || domain == S.Complexes || domain == S.Integers || domain == S.Primes
        || domain == S.Booleans || domain == S.Rationals;
  }

  /** Test if <code>domain</code> is a discrete number domain. */
  private static boolean isDiscreteDomain(IExpr domain) {
    return domain == S.Integers || domain == S.Primes || domain == S.Rationals;
  }

  /**
   * Test if the second argument of {@code Reduce} names the variables of the reduction: a single
   * symbol or a non empty list of symbols.
   *
   * @param variableSpecification the second argument of the {@code Reduce(...)} ast
   */
  private static boolean isVariableSpecification(IExpr variableSpecification) {
    if (variableSpecification.isSymbol()) {
      return !variableSpecification.isBuiltInSymbol();
    }
    if (variableSpecification.isList()) {
      IAST list = (IAST) variableSpecification;
      if (list.isEmpty()) {
        return false;
      }
      return list.forAll(x -> x.isSymbol() && !x.isBuiltInSymbol());
    }
    return false;
  }

  /**
   * A system with a disjunction among its conditions - <code>b != -1 || d != -1</code> next to the
   * equations - reduced one alternative at a time: <code>eqns &amp;&amp; (p || q)</code> is
   * <code>(eqns &amp;&amp; p) || (eqns &amp;&amp; q)</code>. A solution both alternatives admit is
   * given once.
   *
   * @return {@link F#NIL} if there is no such disjunction or an alternative stays unevaluated
   */
  private static IExpr reduceOrBranches(IExpr system, IAST vars, ISymbol domain,
      EvalEngine engine) {
    if (!(system.isAnd() || system.isList())) {
      return F.NIL;
    }
    IAST conjunction = (IAST) system;
    int orIndex = conjunction.indexOf(x -> x.isOr());
    if (orIndex <= 0) {
      return F.NIL;
    }
    IAST or = (IAST) conjunction.get(orIndex);
    java.util.Set<IExpr> seen = new java.util.LinkedHashSet<IExpr>();
    for (IExpr alternative : or) {
      IExpr branch =
          engine.evaluate(F.Reduce(conjunction.setAtCopy(orIndex, alternative), vars, domain));
      if (branch.isAST(S.Reduce)) {
        return F.NIL;
      }
      if (branch.isFalse()) {
        continue;
      }
      if (branch.isTrue()) {
        return S.True;
      }
      if (branch.isOr()) {
        for (IExpr disjunct : (IAST) branch) {
          seen.add(disjunct);
        }
      } else {
        seen.add(branch);
      }
    }
    if (seen.isEmpty()) {
      return S.False;
    }
    IASTAppendable result = F.ast(S.Or, seen.size());
    for (IExpr disjunct : seen) {
      result.append(disjunct);
    }
    return result.oneIdentity1();
  }

  /**
   * The result with a condition that repeats in one conjunction written once, in every branch of an
   * <code>Or</code>: <code>a==0&amp;&amp;b==1/c&amp;&amp;c!=0&amp;&amp;c!=0</code> is
   * <code>a==0&amp;&amp;b==1/c&amp;&amp;c!=0</code>, <code>And</code> drops duplicates.
   */
  private static IExpr distinctConjuncts(IExpr result) {
    if (result.isOr()) {
      return ((IAST) result).map(Reduce::distinctConjuncts, 1);
    }
    if (result.isAnd()) {
      java.util.Set<IExpr> seen = new java.util.HashSet<IExpr>();
      IASTAppendable distinct = F.ast(S.And, result.argSize());
      for (IExpr conjunct : (IAST) result) {
        if (seen.add(conjunct)) {
          distinct.append(conjunct);
        }
      }
      if (distinct.argSize() < result.argSize()) {
        return distinct.oneIdentity1();
      }
    }
    return result;
  }

  /**
   * Reduce the condition of a {@code Reduce(...)} call over the requested domain.
   *
   * @param ast the {@code Reduce(...)} ast without its options
   * @param solveOptions the options of this call
   * @param engine the evaluation engine
   */
  private static IExpr reduce(final IAST ast, SolveOptions solveOptions, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isTrue() || arg1.isFalse()) {
      if (arg1.isTrue() && ast.isAST3() && isDiscreteDomain(ast.arg3())
          && isVariableSpecification(ast.arg2())) {
        // every member of a discrete domain: `x ∈ Integers`
        IAST variables = ast.arg2().makeList();
        IExpr members =
            variables.isAST1() ? variables.arg1() : variables.setAtCopy(0, S.Alternatives);
        return F.Element(members, ast.arg3());
      }
      return arg1;
    }

    // the domain and the variables are validated before any method sees them
    ISymbol domain = S.Complexes;
    if (ast.isAST3()) {
      if (!isReduceDomain(ast.arg3())) {
        return F.NIL;
      }
      domain = (ISymbol) ast.arg3();
    }
    if ((ast.isAST2() || ast.isAST3()) && !isVariableSpecification(ast.arg2())) {
      // `1` is not a valid variable.
      return Errors.printMessage(S.Reduce, "ivar", F.list(ast.arg2()), engine);
    }

    if (Resolve.hasQuantifier(arg1)) {
      if (isDiscreteDomain(domain)) {
        // Cooper elimination decides a quantified integer condition exactly. The `Resolve`
        // strategies reason over a continuum - they answer `Exists(y, x == 2*y + 1)` with True
        // instead of the parity condition on `x` - so they must not see a discrete domain.
        if (domain == S.Integers) {
          IExpr integers = IntegerReduceEngine.reduce(arg1, ast.arg2().makeList(), domain, engine);
          if (integers.isPresent()) {
            return integers;
          }
        } else if (domain == S.Rationals) {
          // a linear statement over an ordered field is decided by Fourier-Motzkin elimination
          return reduceLinear(arg1, ast.arg2().makeList(), domain, engine);
        }
        return F.NIL;
      }
      // quantifier elimination is implemented in `Resolve`
      ISymbol quantifierDomain = ast.isAST3() ? domain : null;
      boolean decomposed = false;
      if ((arg1.isAST(S.ForAll) || arg1.isAST(S.Exists)) && (quantifierDomain == S.Reals
          || (quantifierDomain == null && Resolve.isRealByOrdering(arg1)))) {
        // a polynomial statement: the decomposition with the parameters before the variables
        // writes the condition in cylindrical form
        IAST free = parametersFirst(ast.argSize() >= 2 ? ast.arg2().makeList() : F.CEmptyList,
            arg1);
        // a quantifier inside the matrix is eliminated by Resolve first, whose decompositions
        // haven't been tried then
        if (free.isPresent() && free.argSize() <= MAX_DECOMPOSITION_VARIABLES
            && !Resolve.hasQuantifier(quantifierMatrix(arg1))) {
          decomposed = true;
          IExpr cad = CylindricalAlgebraicDecomposition.eliminate(arg1, free, engine);
          if (cad.isPresent()) {
            return free.isList1() ? withoutChains(cad, free.arg1(), engine) : cad;
          }
        }
      }
      IExpr quantified = Resolve.eliminate(arg1, quantifierDomain, !decomposed, engine);
      if (quantified.isPresent()) {
        if (quantified.isTrue() || quantified.isFalse() || (!ast.isAST2() && !ast.isAST3())) {
          return quantified;
        }
        // the elimination leaves a condition on the free variables, which is reduced in turn:
        // `ForAll(y, x^2+y^2>=1)` becomes `x^2>=1` and then `x<=-1||x>=1`
        IExpr reduced = reduceRecursive(quantified, ast.arg2(), domain, solveOptions, engine);
        return reduced.isFree(S.Reduce) ? reduced : quantified;
      }
    }

    if (domain == S.Reals) {
      arg1 = complexExpandRealParts(arg1, engine);
    }

    final IAST vars;
    // extract Element(var, domain) constraints from the input; a discrete domain
    // (Integers/Primes) overrides the requested domain for those variables
    Map<IExpr, IExpr> elementDomains = new LinkedHashMap<IExpr, IExpr>();
    IExpr strippedArg1 = extractElementDomains(arg1, elementDomains);
    ISymbol promotedDomain = null;
    if (!elementDomains.isEmpty()) {
      ISymbol discreteDomain = null;
      for (IExpr elementDomain : elementDomains.values()) {
        if (elementDomain == S.Integers || elementDomain == S.Primes) {
          if (discreteDomain != null && discreteDomain != elementDomain) {
            // `x ∈ Integers && y ∈ Primes` has no single domain to reduce over
            return F.NIL;
          }
          discreteDomain = (ISymbol) elementDomain;
        }
      }
      if (discreteDomain != null && discreteDomain != domain) {
        promotedDomain = discreteDomain;
        domain = discreteDomain;
      }
      arg1 = strippedArg1;
      if (arg1.isTrue() && domain == S.Complexes
          && elementDomains.values().stream().allMatch(d -> d == S.Reals)) {
        // over the complex numbers `x ∈ Reals` alone is the condition itself
        IASTAppendable conditions = F.ast(S.And, elementDomains.size());
        elementDomains.forEach((variable, d) -> conditions.append(F.Element(variable, d)));
        return conditions.oneIdentity1();
      }
    }

    // rewrite list valued relations like `{x,y}=={1,2}` into their logical form `x==1&&y==2`, so
    // that the following steps reduce a system of scalar relations
    IExpr expandedLists = expandListRelations(arg1, engine);
    if (expandedLists.isPresent()) {
      if (expandedLists.isTrue() || expandedLists.isFalse()) {
        return expandedLists;
      }
      arg1 = expandedLists;
    }

    if (arg1.has(x -> x.isAST(S.Unequal) && x.argSize() > 2, true)) {
      arg1 = engine.evaluate(withPairsOfInequations(arg1));
      if (arg1.isTrue() || arg1.isFalse()) {
        return arg1;
      }
    }

    if (ast.isAST2() || ast.isAST3()) {
      vars = ast.arg2().makeList();
    } else {
      // compute the variables from the (Element-stripped) condition
      VariablesSet eVar = new VariablesSet(arg1);
      vars = eVar.getVarList();
    }
    if (promotedDomain != null) {
      for (IExpr variable : vars) {
        if (elementDomains.get(variable) != promotedDomain) {
          // `x ∈ Integers && x+y<1` with a real `y` mixes two domains
          return F.NIL;
        }
      }
    }

    try {
      IExpr modulus = solveOptions.modulus();
      if (!modulus.isZero()) {
        // a non zero modulus reduces in the residue class ring instead of the requested domain
        return reduceModulus(arg1, vars, modulus, engine);
      }
      if (domain == S.Booleans) {
        return reduceBooleans(arg1, engine);
      }
      if (domain == S.Rationals) {
        IExpr linear = reduceLinear(arg1, vars, domain, engine);
        if (linear.isPresent()) {
          return linear;
        }
      }
      if (domain == S.Integers || domain == S.Primes || domain == S.Rationals) {
        // stays unevaluated (F.NIL) if no integer/rational method applies
        return reduceIntegers(arg1, withDiscreteParameters(arg1, vars, domain), domain, engine);
      }

      // from here on the domain is `Reals` or `Complexes`
      if (domain == S.Complexes && elementDomains.isEmpty()) {
        // Re, Im, Abs or Conjugate of a complex variable: a reduction over the reals in its real
        // and imaginary part
        IExpr parts = reduceByRealAndImaginaryParts(arg1, vars, solveOptions, engine);
        if (parts.isPresent()) {
          return parts;
        }
      }
      if (domain == S.Complexes && elementDomains.isEmpty()) {
        // a variable which occurs in inequalities only inside a non-algebraic function stays
        // complex: the function value is the real quantity
        IExpr standIn = reduceRealStandIns(arg1, vars, engine);
        if (standIn.isPresent()) {
          return standIn;
        }
      }
      IExpr rationalSplit = splitRationalRelations(arg1, vars, engine);
      if (rationalSplit.isPresent()) {
        if (rationalSplit.isTrue() || rationalSplit.isFalse()) {
          return rationalSplit;
        }
        arg1 = rationalSplit;
      }
      if (!vars.isList1() && domain == S.Reals) {
        // Abs, Max, Min, ... of several real variables: the cases of their branches
        IExpr split = arg1;
        for (IExpr variable : vars) {
          if (containsPiecewiseFunction(split, variable)) {
            IExpr cases = piecewiseCaseSplitRecursive(split, variable, engine,
                new int[] {MAX_PIECEWISE_CASES});
            if (cases.isNIL()) {
              split = F.NIL;
              break;
            }
            split = engine.evaluate(cases);
          }
        }
        if (split.isPresent() && split != arg1) {
          if (split.isTrue() || split.isFalse()) {
            return split;
          }
          // one decomposition of all cases merges their cells
          IExpr reduced = CylindricalAlgebraicDecomposition.reduce(split, vars, engine);
          if (reduced.isNIL()) {
            reduced = reduceRecursive(split, vars, domain, solveOptions, engine);
          }
          if (reduced.isPresent() && reduced.isFree(S.Reduce) && isSolvedFor(reduced, vars)) {
            return reduced;
          }
        }
      }
      if (!vars.isList1()) {
        // linear inequalities in several variables: Fourier-Motzkin elimination
        IExpr linear = reduceLinear(arg1, vars, domain, engine);
        if (linear.isPresent()) {
          return linear;
        }
        IExpr multivariate = reduceMultivariate(arg1, vars, domain, solveOptions, engine);
        if (multivariate.isPresent()) {
          return multivariate;
        }
        IExpr defined = reduceDefinedVariable(arg1, vars, domain, engine);
        if (defined.isPresent()) {
          return defined;
        }
        IExpr branches = reduceOrBranches(arg1, vars, domain, engine);
        if (branches.isPresent()) {
          return branches;
        }
        // a multivariate system which none of the strategies reduces stays unevaluated - `Reduce`
        // never answers a statement it cannot justify
        return F.NIL;
      }

      final IExpr variable = vars.arg1();
      IExpr expr = arg1;

      if (arg1.isFree(variable, true)) {
        // nothing constrains the variable, e.g. `Reduce(a^2<4, x)`: the relations are reduced
        // over their own variables
        return reduceParameterConditions(arg1, domain, solveOptions, engine);
      }
      // relations which don't contain the variable are conditions on the parameters of the
      // reduction; they are reduced on their own instead of being folded into the variable's
      // interval
      IExpr withSideConditions =
          reduceWithSideConditions(arg1, variable, domain, solveOptions, engine);
      if (withSideConditions.isPresent()) {
        return withSideConditions;
      }

      if (elementDomains.isEmpty() && (domain == S.Reals || domain == S.Complexes)) {
        final IExpr members =
            reduceInequationMembers(expr, variable, domain, solveOptions, engine);
        if (members.isPresent()) {
          return members.isTrue() || members.isFalse() ? members
              : reduceRecursive(members, variable, domain, solveOptions, engine);
        }
        final IExpr parametric =
            reduceEquationWithRelations(expr, variable, domain, solveOptions, engine);
        if (parametric.isPresent()) {
          return parametric;
        }
      }

      if ((expr.isAnd() || expr.isList())
          && (domain == S.Reals || elementDomains.get(variable) == S.Reals
              || containsOrderRelation(expr, variable))) {
        IAST conjunction = expr.isList() ? ((IAST) expr).setAtCopy(0, S.And) : (IAST) expr;
        // a periodic equation restricted to a bounded window has finitely many solutions, and a
        // periodic inequality restricted to one has a solution set of finitely many intervals.
        // Both have to be reduced before the interval engine sees them: it would keep only the
        // principal branch of the equation and drop the inequality.
        IExpr region = reducePeriodicRegion(conjunction, variable, solveOptions, engine);
        if (region.isNIL()) {
          region = reduceTrigInequalityRegion(conjunction, variable, solveOptions, engine);
        }
        if (region.isPresent()) {
          return region;
        }
      }

      if (countEquations(expr, variable) > 1) {
        // more than one equation in the variable determines the parameters of the reduction too,
        // e.g. `a*x==1 && x==2` gives `x==2 && a==1/2`, so the system is solved for the parameters
        // as well - the reduced variable stays the first one of the solved form
        IExpr system =
            reduceMultivariate(expr, withParameters(vars, expr), domain, solveOptions, engine);
        if (system.isPresent() && system.isFree(S.Reduce)) {
          return system;
        }
      }

      if (domain == S.Reals || elementDomains.get(variable) == S.Reals
          || containsOrderRelation(expr, variable)) {
        // Floor, Ceiling, IntegerPart and Round of a real variable take integer values, so the
        // relation is reduced over the integers first, e.g. `Floor(x)^2>5`
        IExpr integerKernel = reduceIntegerValuedKernel(expr, variable, solveOptions, engine);
        if (integerKernel.isPresent()) {
          return integerKernel;
        }
        IExpr floorRelation = reduceFloorRelation(expr, variable, solveOptions, engine);
        if (floorRelation.isPresent()) {
          return floorRelation;
        }
        // a piecewise defined function of a real variable - Abs, Max, UnitStep, ... - is reduced
        // by the case analysis of its branches
        IExpr caseSplit = piecewiseCaseSplit(expr, variable, engine);
        if (caseSplit.isPresent()) {
          caseSplit = caseSplit.isOr()
              ? engine.evaluate(((IAST) caseSplit).map(x -> withKnownValue(x, engine), 1))
              : withKnownValue(caseSplit, engine);
          if (caseSplit.isTrue() || caseSplit.isFalse()) {
            return caseSplit;
          }
          arg1 = caseSplit;
          expr = caseSplit;
          floorRelation = reduceFloorRelation(expr, variable, solveOptions, engine);
          if (floorRelation.isPresent()) {
            return floorRelation;
          }
        }
      }

      if (domain == S.Reals || elementDomains.get(variable) == S.Reals) {
        // a root is removed by raising both sides of its relation to its power, under the
        // conditions which make that an equivalence, e.g. `Sqrt(x)>=3` is `x>=9`
        IExpr radical = reduceRadicalRelations(expr, variable, solveOptions, engine);
        if (radical.isPresent()) {
          return radical;
        }
      }

      if (domain == S.Reals) {
        // e.g. `E^x^2==-1`
        final IExpr decided = withProvedSigns(expr, variable, solveOptions, engine);
        if (decided.isPresent()) {
          return decided.isTrue() || decided.isFalse() ? decided
              : reduceRecursive(decided, variable, domain, solveOptions, engine);
        }
      }

      if (expr.isEqual() && domain == S.Complexes) {
        // case analysis for univariate polynomial equations with parametric coefficients,
        // e.g. a*x^2+b*x+c==0 for variable x with parameters a,b,c
        IExpr parametric =
            reduceParametricPolynomialEquation((IAST) expr, variable, solveOptions, engine);
        if (parametric.isPresent()) {
          return parametric;
        }
      }

      if (expr.isEqual() && domain == S.Reals) {
        // the same case analysis over the reals, where every case additionally carries the
        // condition under which its roots are real - `x^2==a` has none for a negative `a`
        IExpr parametric =
            reduceRealParametricEquation((IAST) expr, variable, solveOptions, engine);
        if (parametric.isPresent()) {
          return parametric;
        }
      }

      if (expr.isEqual()) {
        // complete solution set for a single periodic/transcendental equation,
        // e.g. Sin(a*x)+b==0 for variable x using integer constants C(k)
        IExpr periodic = reducePeriodicEquation((IAST) expr, variable, domain, engine);
        if (periodic.isPresent()) {
          return periodic;
        }
        // an inverse function has a restricted range, e.g. ArcTan(x)==Pi/2 has no solution
        IExpr inverseRange = reduceInverseFunctionEquation((IAST) expr, variable, domain, engine);
        if (inverseRange.isPresent()) {
          return inverseRange;
        }
        // a radical is inverted by raising the equation to its power, e.g. `Sqrt(x)==2`
        IExpr radical = reduceRadicalEquation((IAST) expr, variable, domain, solveOptions, engine);
        if (radical.isPresent()) {
          return radical;
        }
        // a polynomial in one kernel, e.g. `Log(x)^2==1` in `Log(x)`
        IExpr kernel = reduceEquationByKernel((IAST) expr, variable, domain, solveOptions, engine);
        if (kernel.isPresent()) {
          return kernel;
        }
        // several terms with the variable, e.g. `Sqrt(x+3)+x==3`
        IExpr radicals = reduceByRadicalElimination((IAST) expr, variable, domain, solveOptions,
            engine);
        if (radicals.isPresent()) {
          return radicals;
        }
        // the inverse of u*E^u solves it, e.g. `x^x==4`
        IExpr lambertW =
            reduceLambertWEquation((IAST) expr, variable, domain, solveOptions, engine);
        if (lambertW.isPresent()) {
          return lambertW;
        }
        // exponentials and logarithms which the reductions above don't see in their form
        IExpr transcendental =
            reduceTranscendentalEquation((IAST) expr, variable, domain, solveOptions, engine);
        if (transcendental.isPresent()) {
          return transcendental;
        }
        if (domain == S.Reals) {
          final IExpr oddRoots = reduceOddRoots(expr, variable, engine);
          if (oddRoots.isPresent()) {
            return oddRoots;
          }
          // an exponential or logarithm and a power of the variable, e.g. `2^x+x==5`
          IAST roots = LambertEquation.realRoots(
              F.Subtract(((IAST) expr).arg1(), ((IAST) expr).arg2()), variable, engine);
          if (roots.isPresent()) {
            return engine.evaluate(roots.isEmpty() ? S.False
                : roots.map(root -> F.Equal(variable, root), 1).setAtCopy(0, S.Or));
          }
        }
        // a polynomial in Sin(u) and Cos(u), e.g. `Sin(x)*Cos(x)==1/4`, on the unit circle
        IExpr sinCos = reduceSinCosPolynomial((IAST) expr, variable, domain, engine);
        if (sinCos.isPresent()) {
          return sinCos;
        }
        // a product is zero where a factor is, e.g. `Sqrt(x-2)/(x-5)==0`
        IExpr zeroProduct = domain == S.Reals
            ? reduceZeroProduct((IAST) expr, variable, solveOptions, engine)
            : F.NIL;
        if (zeroProduct.isNIL() && (domain == S.Reals || domain == S.Complexes)) {
          zeroProduct =
              reduceProductOfEntireFunctions((IAST) expr, variable, domain, solveOptions, engine);
        }
        if (zeroProduct.isPresent()) {
          return zeroProduct;
        }
      }

      if (domain == S.Complexes && expr.isAST(S.Unequal, 3) && !expr.first().equals(variable)
          && new VariablesSet(expr).isSize(1)) {
        // different from every root
        IExpr roots = reduceRecursive(F.Equal(expr.first(), expr.second()), variable, domain,
            solveOptions, engine);
        if (roots.isFalse() && expr.isFree(x -> x.isAST() && !x.isFree(variable, true)
            && !x.isAST(S.Unequal, 3) && !x.isPlus() && !x.isTimes()
            && !(x.isPower() && x.exponent().isPositive()), true)) {
          // Sqrt(a)!=-1 is defined for every a
          return S.True;
        }
        IAST points = roots.isOr() ? (IAST) roots : F.Or(roots);
        if (points.forAll(root -> root.isEqual() && root.first().equals(variable)
            && root.second().isNumericFunction(true))) {
          return engine.evaluate(
              points.map(root -> F.Unequal(variable, root.second()), 1).setAtCopy(0, S.And));
        }
      }

      if (expr.isComparatorFunction() && !expr.isEqual() && !expr.isAST(S.Unequal)
          && (domain == S.Reals || domain == S.Complexes)) {
        // an inequality is real anyway: one monotone function of the variable, e.g. `E^x>2`
        IExpr monotone = reduceMonotoneInequality(expr, variable, domain, solveOptions, engine);
        if (monotone.isPresent()) {
          return monotone;
        }
        // a periodic function: the solutions of one period, repeated
        IExpr family = reducePeriodicInequalityFamily(expr, variable, engine);
        if (family.isPresent()) {
          return domain == S.Reals && family.isAST(S.Element) ? S.True : family;
        }
        // a monotone function of a non linear argument, e.g. `Log(x^2-1)>0`
        IExpr composition = reduceMonotoneComposition(expr, variable, solveOptions, engine);
        if (composition.isPresent()) {
          return domain == S.Reals && composition.isAST(S.Element) ? S.True : composition;
        }
      }

      if ((expr.isComparatorFunction() || expr.isAST(S.Unequal, 3)) && (domain == S.Reals
          || (domain == S.Complexes && !expr.isEqual() && !expr.isAST(S.Unequal)))) {
        // a chain of functions with finitely many monotone branches, e.g. `1/Log(x)>2`
        IExpr preimage = domain == S.Reals ? reduceByPreimage(expr, variable, engine) : F.NIL;
        if (preimage.isPresent()) {
          return preimage.isAST(S.Element) ? S.True : preimage;
        }
        // a strictly monotone function with a root found exactly, e.g. `Log(x)<1-x`
        IExpr byRoot = reduceMonotoneByRoot(expr, variable, solveOptions, engine);
        if (byRoot.isPresent()) {
          return domain == S.Reals && byRoot.isAST(S.Element) ? S.True : byRoot;
        }
      }

      if (expr.isAnd() && (domain == S.Reals || domain == S.Complexes)) {
        IExpr points = reduceAtRoots((IAST) expr, variable, domain, solveOptions, engine);
        if (points.isPresent()) {
          return points;
        }
      }

      if (domain == S.Reals && (expr.isAnd() || expr.isOr())) {
        IExpr parts = reduceTranscendentalParts((IAST) expr, variable, solveOptions, engine);
        if (parts.isPresent()) {
          return parts;
        }
        if (expr.isOr()) {
          IExpr alternatives =
              reduceTranscendentalAlternatives((IAST) expr, variable, solveOptions, engine);
          if (alternatives.isPresent()) {
            return alternatives;
          }
        }
      }

      if (arg1.isList()) {
        expr = ((IAST) expr).setAtCopy(0, S.And);
      } else if (!expr.isBooleanFunction()) {
        if (!expr.isComparatorFunction()) {
          expr = F.And(expr);
        }
      }

      expr = expandComparators(expr);

      Map<IExpr, IExpr> domainMap = new VariablesSet(expr).toMap(domain);
      // an `Element(variable, domain)` declaration of the input overrides the requested domain for
      // that variable, e.g. `Element(x, Reals) && x != 1` reduces x over the reals
      domainMap.putAll(elementDomains);
      setInequalityDomainsRecursive(expr, domainMap);

      // Inequalities are inherently real-valued, so the following two reductions are applied
      // independent of the requested domain.

      // try to decide a single univariate (polynomial) inequality globally with the help of the
      // symbolic optimizers Minimize/Maximize (e.g. x^2 + 1 > 0 is always True).
      IExpr decided = decideInequalityByExtrema(arg1, variable, engine);
      if (decided.isPresent()) {
        // `x ∈ Reals` is the whole domain when the reduction is over the reals
        return domain == S.Reals && decided.isAST(S.Element) ? S.True : decided;
      }

      // solve a single univariate polynomial inequality by a sign analysis of the real roots,
      // e.g. 4*x^3-4*x>0 reduces to the interval set (-1<x<0)||x>1
      IExpr solved = reducePolynomialInequalityReals(arg1, variable, solveOptions, engine);
      if (solved.isPresent()) {
        return domain == S.Reals && solved.isAST(S.Element) ? S.True : solved;
      }

      IExpr logicalExpand = S.LogicalExpand.of(engine, expr);
      if (logicalExpand.isTrue() || logicalExpand.isFalse()) {
        return logicalExpand;
      }
      if (!logicalExpand.isBooleanFunction()) {
        logicalExpand = F.And(logicalExpand);
      }

      if (logicalExpand.isAST(S.And) || logicalExpand.isAST(S.Or)) {
        IAST andAST = (IAST) logicalExpand;
        IASTMutable andResult = andAST.copy();
        for (int i = 1; i < andAST.size(); i++) {
          IExpr arg = andAST.get(i);
          // `Roots` returns `False` for every equation it cannot solve - an equation which doesn't
          // contain the variable as well as a non polynomial one like `Sqrt(x)==2`. Only a
          // polynomial equation in the variable is handed to it, so that a `False` really means
          // "no root" and doesn't wrongly falsify the whole conjunction.
          if (arg.isEqual() && arg.isAST2() && !arg.isFree(variable, true)) {
            IExpr difference = engine.evaluate(F.Subtract(arg.first(), arg.second()));
            if (!difference.isFree(variable, true)) {
              IExpr together = engine.evalQuiet(F.Together(F.Expand(difference)));
              if (together.isPresent() && together.isFree(variable, true)) {
                // the variable cancels over a common denominator
                difference = engine.evaluate(F.Numerator(together));
              }
            }
            if (difference.isFree(variable, true)) {
              // the variable cancels: x+y==x is a condition y==0 on the parameters, which Roots
              // would report as an equation without roots
              // the condition is reduced over the requested domain of the parameters
              IExpr equation = F.Equal(difference, F.C0);
              IExpr condition = engine.evaluate(domain == S.Complexes
                  ? F.unaryAST1(S.Reduce, equation)
                  : F.ternaryAST3(S.Reduce, equation, new VariablesSet(difference).getVarList(),
                      domain));
              andResult.set(i, condition.isAST(S.Reduce) ? F.Equal(difference, F.C0) : condition);
              continue;
            }
            if (difference.isPolynomial(variable)) {
              if (domainMap.get(variable) == S.Reals) {
                IExpr realRootsOnly = realRootsOfHighDegree(difference, variable, engine);
                if (realRootsOnly.isPresent()) {
                  andResult.set(i, realRootsOnly);
                  continue;
                }
              }
              IExpr roots = rootsOf(arg, variable, solveOptions, engine);
              if (roots.isPresent()) {
                if (domainMap.get(variable) == S.Reals) {
                  // over the reals a non-real root is no solution, and a root whose reality
                  // depends on the parameters must not be asserted - the equation is then kept
                  // unreduced instead
                  roots = keepRealRoots(roots, variable);
                }
                if (roots.isPresent()) {
                  andResult.set(i, roots);
                }
              }
            }
          }
        }

        logicalExpand = S.LogicalExpand.of(engine, andResult);
        if (logicalExpand.isTrue() || logicalExpand.isFalse()) {
          return logicalExpand;
        }
      }

      // Re-wrap bare comparators in an And AST so ReduceComparison can process them
      if (logicalExpand.isComparatorFunction()) {
        logicalExpand = F.And(logicalExpand);
      }

      if (domainMap.get(variable) != S.Reals) {
        // `x == value` and `x != value` describe a set of points, which the real interval
        // reduction cannot represent if the variable isn't real
        IExpr pointSet = reducePointSet(logicalExpand, variable, engine);
        if (pointSet.isPresent()) {
          return pointSet;
        }
      }

      ReduceComparison rc = new ReduceComparison(variable, domainMap, solveOptions, engine);
      // may throw ArgumentTypeException
      IExpr reduced = rc.evaluate(logicalExpand);
      if (reduced.isPresent() && domainMap.get(variable) != S.Reals
          && containsOrderRelation(reduced, variable)) {
        // `ReduceComparison` reduces with real intervals, so it renders `x != value` as
        // `x < value || x > value`. That ordering is only valid if the variable is real - and a
        // variable which the input compares with `<`/`>` is real by
        // `setInequalityDomainsRecursive`.
        // The interval reasoning itself stays sound, so a decided result (`True`/`False`, or roots
        // without an ordering) is kept and only the ordered rendering is dropped.
        return logicalExpand;
      }
      return reduced.orElse(logicalExpand);
    } catch (ArgumentTypeException | ArgumentTypeStopException ate) {
      // the interval reduction signals a condition it cannot represent - leave the input
      // unevaluated instead of reporting an internal error
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      Errors.printMessage(S.Reduce, rex, engine);
    }
    return F.NIL;
  }

  /** Maximum number of integer points enumerated within a bounded interval. */
  private static final int MAX_INTEGER_INTERVAL = 1000;

  /**
   * Test if a result is solved for the variables, in their order: every relation with a variable
   * isolates the last of the variables it contains, with bounds which are free of it. A relation
   * of the parameters alone, like <code>a^2&gt;=4</code>, is a condition on them and counts as
   * solved.
   */
  static boolean isSolvedFor(IExpr result, IAST vars) {
    if (result.isTrue() || result.isFalse()) {
      return true;
    }
    if (result.isAST(S.And) || result.isAST(S.Or)) {
      for (IExpr arg : (IAST) result) {
        if (!isSolvedFor(arg, vars)) {
          return false;
        }
      }
      return true;
    }
    if (result.isAST(S.Element) || result.isAST(S.Unequal)) {
      // an excluded point set is a side condition, not an unsolved relation
      return true;
    }
    if (result.isNot()) {
      return isSolvedFor(result.first(), vars);
    }
    int last = 0;
    for (int i = vars.argSize(); i >= 1; i--) {
      if (!result.isFree(vars.get(i))) {
        last = i;
        break;
      }
    }
    if (last == 0) {
      return true;
    }
    IExpr variable = vars.get(last);
    if (result.isFunctionID(ID.Equal, ID.Unequal, ID.Less, ID.LessEqual, ID.Greater,
        ID.GreaterEqual)) {
      // x < y < z: one argument is the variable, the others are free of it
      int found = 0;
      for (IExpr arg : (IAST) result) {
        if (arg.equals(variable)) {
          found++;
        } else if (!arg.isFree(variable)) {
          return false;
        }
      }
      return found == 1;
    }
    if (result.isAST(S.Inequality) && result.argSize() == 5) {
      IAST inequality = (IAST) result;
      return inequality.arg3().equals(variable) && inequality.arg1().isFree(variable)
          && inequality.get(5).isFree(variable);
    }
    return false;
  }

  /**
   * Write the chained bounds <code>a&lt;x&lt;b</code> of one variable as
   * <code>x&gt;a&amp;&amp;x&lt;b</code>, the form of the univariate results.
   */
  private static IExpr withoutChains(IExpr expr, IExpr variable, EvalEngine engine) {
    IExpr result = expr.replaceAll(t -> {
      if (t.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual) && t.argSize() == 3
          && t.second().equals(variable)) {
        IAST chain = (IAST) t;
        return F.And(F.binaryAST2(flippedRelation(chain.topHead()), variable, chain.arg1()),
            F.binaryAST2(chain.head(), variable, chain.arg3()));
      }
      if (t.isAST(S.Inequality, 6) && t.getAt(3).equals(variable)) {
        IAST chain = (IAST) t;
        IExpr lower = chain.arg2();
        IExpr upper = chain.get(4);
        if (lower.isBuiltInSymbol() && upper.isBuiltInSymbol()) {
          return F.And(
              F.binaryAST2(flippedRelation((ISymbol) lower), variable, chain.arg1()),
              F.binaryAST2(upper, variable, chain.get(5)));
        }
      }
      return F.NIL;
    }).orElse(expr);
    return engine.evaluate(result);
  }

  /** The relation with exchanged sides: <code>Less</code> for <code>Greater</code>. */
  private static IExpr flippedRelation(ISymbol relation) {
    if (relation == S.Less) {
      return S.Greater;
    }
    if (relation == S.LessEqual) {
      return S.GreaterEqual;
    }
    if (relation == S.Greater) {
      return S.Less;
    }
    if (relation == S.GreaterEqual) {
      return S.LessEqual;
    }
    return relation;
  }

  /**
   * Reduce a condition on complex variables which contains their real or imaginary part, absolute
   * value or conjugate: every variable <code>z</code> is written as <code>x+I*y</code> with real
   * <code>x</code> and <code>y</code>, every equation splits into the equations of its real and
   * imaginary part, and the real system is reduced. In the result <code>x</code> is
   * <code>Re(z)</code> and <code>y</code> is <code>Im(z)</code>; a branch which fixes both is
   * <code>z==x+I*y</code>.
   *
   * @param expr the condition
   * @param vars the complex variables
   * @return {@link F#NIL} if the condition has no such part, has parameters, orders a variable
   *         itself, or the real system isn't reduced
   */
  @AllowNIL
  private static IExpr reduceByRealAndImaginaryParts(IExpr expr, IAST vars, SolveOptions options,
      EvalEngine engine) {
    boolean hasPart = false;
    for (IExpr variable : vars) {
      if (!variable.isVariable() || containsOrderRelation(expr, variable)) {
        // an ordered variable is real
        return F.NIL;
      }
      hasPart |= !expr.isFree(t -> t.isFunctionID(ID.Re, ID.Im, ID.Abs, ID.Conjugate)
          && !t.isFree(variable), true);
    }
    if (!hasPart || !expr.isFree(S.Arg)) {
      return F.NIL;
    }
    for (IExpr symbol : new VariablesSet(expr).getVarList()) {
      if (!vars.contains(symbol)) {
        // a parameter would be complex too
        return F.NIL;
      }
    }
    final IExpr byLastVariable = reduceWithoutLastVariable(expr, vars, options, engine);
    if (byLastVariable.isPresent()) {
      return byLastVariable;
    }
    IASTAppendable realVariables = F.ListAlloc(2 * vars.argSize());
    IASTAppendable toParts = F.ListAlloc(vars.argSize());
    IASTAppendable fromParts = F.ListAlloc(2 * vars.argSize());
    for (IExpr variable : vars) {
      ISymbol re = F.Dummy("re" + variable.toString());
      ISymbol im = F.Dummy("im" + variable.toString());
      realVariables.append(re);
      realVariables.append(im);
      toParts.append(F.Rule(variable, F.Plus(re, F.Times(F.CI, im))));
      fromParts.append(F.Rule(re, F.Re(variable)));
      fromParts.append(F.Rule(im, F.Im(variable)));
    }
    IExpr real = realAndImaginaryRelations(expr, vars, toParts, engine);
    if (real.isNIL()) {
      return F.NIL;
    }
    real = engine.evaluate(real);
    IExpr reduced = real.isTrue() || real.isFalse() ? real
        : reduceRecursive(real, realVariables, S.Reals, options, engine);
    if (reduced.isNIL() || !reduced.isFree(S.Reduce) || !isSolvedFor(reduced, realVariables)) {
      return F.NIL;
    }
    if (reduced.isTrue()) {
      return S.True;
    }
    IExpr result = reduced.replaceAll(fromParts).orElse(reduced);
    return engine.evaluate(joinRealAndImaginaryParts(result, vars, engine));
  }

  /**
   * An equation which gives the last variable as a function of the others is kept for the complex
   * variable: <code>w==z-1</code> and not <code>Re(w)==Re(z)-1&amp;&amp;Im(w)==Im(z)</code>. The
   * other conditions are reduced with this value of it.
   *
   * @return {@link F#NIL} if there is no such equation, or if the others fix a variable
   */
  @AllowNIL
  private static IExpr reduceWithoutLastVariable(IExpr expr, IAST vars, SolveOptions options,
      EvalEngine engine) {
    if (!expr.isAnd() || vars.argSize() < 2) {
      return F.NIL;
    }
    final IAST conjunction = (IAST) expr;
    final IExpr last = vars.last();
    for (int i = 1; i < conjunction.size(); i++) {
      final IExpr equation = conjunction.get(i);
      if (!equation.isEqual() || equation.argSize() != 2) {
        continue;
      }
      final IExpr[] linear = engine
          .evaluate(F.Expand(F.Subtract(equation.first(), equation.second()))).linear(last);
      if (linear == null || !linear[1].isNumber() || linear[1].isZero()
          || !linear[0].isPolynomial(vars)) {
        continue;
      }
      final IExpr value =
          engine.evaluate(F.Expand(F.Divide(F.Negate(linear[0]), linear[1])));
      final IExpr others =
          engine.evaluate(F.subst(conjunction.removeAtCopy(i), last, value));
      if (others.isFalse()) {
        return S.False;
      }
      final IExpr reduced = others.isTrue() ? others
          : reduceRecursive(others, vars.most(), S.Complexes, options, engine);
      if (!reduced.isFree(S.Reduce) || !reduced.isFree(
          e -> e.isEqual() && vars.contains(e.first()), true)) {
        return F.NIL;
      }
      return engine.evaluate(F.And(reduced, F.Equal(last, value)));
    }
    return F.NIL;
  }

  /**
   * The relations of the condition in the real and imaginary parts of the variables.
   *
   * @return {@link F#NIL} for an ordering with a non real side, or a junction of another kind
   */
  @AllowNIL
  private static IExpr realAndImaginaryRelations(IExpr expr, IAST vars, IAST toParts,
      EvalEngine engine) {
    if (expr.isTrue() || expr.isFalse()) {
      return expr;
    }
    if (expr.isAnd() || expr.isOr() || expr.isNot()) {
      IAST junction = (IAST) expr;
      IASTAppendable result = F.ast(junction.head(), junction.argSize());
      for (IExpr arg : junction) {
        IExpr relation = realAndImaginaryRelations(arg, vars, toParts, engine);
        if (relation.isNIL()) {
          return F.NIL;
        }
        result.append(relation);
      }
      return result;
    }
    if (!expr.isFunctionID(ID.Equal, ID.Unequal, ID.Less, ID.LessEqual, ID.Greater,
        ID.GreaterEqual) || expr.argSize() != 2) {
      return F.NIL;
    }
    IAST relation = (IAST) expr;
    IExpr lhs = relation.arg1();
    IExpr rhs = relation.arg2();
    IExpr head = relation.head();
    if (rhs.isAbs() && !lhs.isAbs()) {
      lhs = relation.arg2();
      rhs = relation.arg1();
      head = flippedRelation(relation.topHead());
    }
    if (lhs.isAbs()) {
      // an absolute value is compared by its square
      IExpr a = lhs.first();
      if (rhs.isAbs()) {
        IExpr b = rhs.first();
        lhs = F.Times(a, F.Conjugate(a));
        rhs = F.Times(b, F.Conjugate(b));
      } else if (rhs.isFree(x -> vars.contains(x), true)) {
        IExpr value = engine.evaluate(rhs);
        if (!value.isRealResult()) {
          return F.NIL;
        }
        if (value.isNegativeResult()) {
          // |a| is never negative
          if (head == S.Equal || head == S.Less || head == S.LessEqual) {
            return S.False;
          }
          return S.True;
        }
        if (!value.isNonNegativeResult()) {
          return F.NIL;
        }
        lhs = F.Times(a, F.Conjugate(a));
        rhs = F.Sqr(value);
      }
    }
    IExpr difference =
        engine.evaluate(F.Subtract(lhs, rhs).replaceAll(toParts).orElse(F.Subtract(lhs, rhs)));
    IExpr re = engine.evaluate(F.Expand(F.ComplexExpand(F.Re(difference))));
    IExpr im = engine.evaluate(F.Expand(F.ComplexExpand(F.Im(difference))));
    if (!re.isFree(x -> x.isFunctionID(ID.Re, ID.Im, ID.Conjugate, ID.Abs, ID.Arg), true)
        || !im.isFree(x -> x.isFunctionID(ID.Re, ID.Im, ID.Conjugate, ID.Abs, ID.Arg), true)) {
      // a part which isn't written in the real variables
      return F.NIL;
    }
    if (head == S.Equal) {
      return F.And(F.Equal(re, F.C0), F.Equal(im, F.C0));
    }
    if (head == S.Unequal) {
      return F.Or(F.Unequal(re, F.C0), F.Unequal(im, F.C0));
    }
    if (!im.isZero()) {
      // only a real value is ordered
      return F.NIL;
    }
    return F.binaryAST2(head, re, F.C0);
  }

  /**
   * Write a conjunction which fixes the real and the imaginary part of a variable as one equation
   * <code>z==x+I*y</code>.
   */
  private static IExpr joinRealAndImaginaryParts(IExpr expr, IAST vars, EvalEngine engine) {
    if (expr.isOr()) {
      return ((IAST) expr).map(x -> joinRealAndImaginaryParts(x, vars, engine));
    }
    if (!expr.isAnd()) {
      return expr;
    }
    IAST and = (IAST) expr;
    IASTAppendable result = F.AndAlloc(and.argSize());
    IExpr[] reValues = new IExpr[vars.argSize()];
    IExpr[] imValues = new IExpr[vars.argSize()];
    for (IExpr arg : and) {
      boolean taken = false;
      if (arg.isEqual()) {
        for (int i = 1; i < vars.size(); i++) {
          IExpr variable = vars.get(i);
          if (arg.second().isFree(x -> vars.contains(x), true)) {
            if (arg.first().equals(F.Re(variable))) {
              reValues[i - 1] = arg.second();
              taken = true;
            } else if (arg.first().equals(F.Im(variable))) {
              imValues[i - 1] = arg.second();
              taken = true;
            }
          }
        }
      }
      if (!taken) {
        result.append(arg);
      }
    }
    for (int i = 1; i < vars.size(); i++) {
      IExpr variable = vars.get(i);
      if (reValues[i - 1] != null && imValues[i - 1] != null) {
        result.append(F.Equal(variable,
            engine.evaluate(F.Plus(reValues[i - 1], F.Times(F.CI, imValues[i - 1])))));
      } else if (reValues[i - 1] != null) {
        result.append(F.Equal(F.Re(variable), reValues[i - 1]));
      } else if (imValues[i - 1] != null) {
        result.append(F.Equal(F.Im(variable), imValues[i - 1]));
      }
    }
    return result.oneIdentity1();
  }

  /**
   * A condition <code>lhs == rhs</code> or <code>lhs != rhs</code> on the parameters with
   * <code>lhs-rhs == p/q</code> as <code>p == 0</code> or <code>p != 0</code>, if every factor of the
   * denominator <code>q</code> is a number or one of the guards <code>g != 0</code> of the branch;
   * otherwise the relation itself. <code>d/b == 0</code> with <code>b != 0</code> is
   * <code>d == 0</code>.
   */
  private static IExpr withGuardedDenominator(IExpr relation, Set<IExpr> guards, IAST vars,
      EvalEngine engine) {
    if (!(relation.isAST(S.Equal, 3) || relation.isAST(S.Unequal, 3))
        || !relation.isFree(x -> vars.contains(x), true)) {
      // an equation of a variable is a solution
      return relation;
    }
    IExpr together =
        engine.evaluate(F.Together(F.Subtract(relation.first(), relation.second())));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (denominator.isNumber()) {
      return relation;
    }
    IAST factors = denominator.isTimes() ? (IAST) denominator : F.Times(denominator);
    for (IExpr factor : factors) {
      IExpr base = factor.isPower() && factor.exponent().isInteger() ? factor.base() : factor;
      if (!base.isNumber() && !guards.contains(base)) {
        return relation;
      }
    }
    IExpr numerator = engine.evaluate(F.Expand(F.Numerator(together)));
    return F.binaryAST2(relation.head(), numerator, F.C0);
  }

  /**
   * The expression whose zeros are those of <code>t</code>: the bases of its powers with a positive
   * exponent, without the numbers of a product. <code>x^2*y</code> gives <code>x*y</code>,
   * <code>x^(5/2)</code> gives <code>x</code>; <code>t</code> itself if nothing is dropped.
   */
  private static IExpr nonZeroCore(IExpr t) {
    if (t.isPower() && t.exponent().isRational() && t.exponent().isPositive()
        && !t.base().isNumber()) {
      return nonZeroCore(t.base());
    }
    if (t.isTimes()) {
      IAST times = (IAST) t;
      IASTAppendable factors = F.TimesAlloc(times.argSize());
      boolean changed = false;
      for (IExpr factor : times) {
        if (factor.isNumber() && !factor.isZero()) {
          changed = true;
          continue;
        }
        IExpr core = nonZeroCore(factor);
        changed |= core != factor;
        factors.append(core);
      }
      return changed && factors.argSize() > 0 ? factors.oneIdentity1() : t;
    }
    return t;
  }

  /**
   * Simplify the branches of a result: a conjunct which the equations <code>variable == value</code>
   * of its branch decide is dropped (or falsifies the branch), and <code>u^n*v != 0</code> is
   * written as <code>u*v != 0</code>.
   */
  private static IExpr withDecidedConjuncts(IExpr result, IAST vars, EvalEngine engine) {
    if (result.isOr()) {
      IASTMutable or = ((IAST) result).copy();
      boolean changed = false;
      for (int i = 1; i < or.size(); i++) {
        IExpr branch = withDecidedConjuncts(or.get(i), vars, engine);
        if (branch != or.get(i)) {
          or.set(i, branch);
          changed = true;
        }
      }
      return changed ? engine.evaluate(or) : result;
    }
    if (result.isAST(S.Unequal, 3) && result.second().isZero()) {
      IExpr core = nonZeroCore(result.first());
      if (core != result.first()) {
        return engine.evaluate(F.Unequal(core, F.C0));
      }
    }
    if (!result.isAnd()) {
      return result;
    }
    IAST and = (IAST) result;
    // the guards u != 0 of the branch: an equation or inequation with such a denominator is
    // written by its numerator
    Set<IExpr> guards = new HashSet<IExpr>();
    for (IExpr conjunct : and) {
      if (conjunct.isAST(S.Unequal, 3) && conjunct.second().isZero()) {
        guards.add(conjunct.first());
      }
    }
    IASTAppendable rules = F.ListAlloc(and.argSize());
    for (IExpr conjunct : and) {
      if (conjunct.isEqual() && vars.contains(conjunct.first())
          && conjunct.second().isFree(x -> vars.contains(x), true)) {
        rules.append(F.Rule(conjunct.first(), conjunct.second()));
      }
    }
    IASTAppendable simplified = F.AndAlloc(and.argSize());
    boolean changed = false;
    for (IExpr conjunct : and) {
      IExpr rewritten = withDecidedConjuncts(conjunct, vars, engine);
      if (rewritten == conjunct && !guards.isEmpty()) {
        rewritten = withGuardedDenominator(conjunct, guards, vars, engine);
      }
      if (rewritten != conjunct) {
        changed = true;
      }
      if (rules.argSize() > 0 && !conjunct.isEqual() && conjunct.isComparatorFunction()) {
        IExpr substituted = F.subst(conjunct, rules);
        if (substituted.isFree(x -> vars.contains(x), true)) {
          IExpr value = engine.evalQuiet(substituted);
          if (value.isTrue()) {
            changed = true;
            continue;
          }
          if (value.isFalse()) {
            return S.False;
          }
        }
      }
      simplified.append(rewritten);
    }
    return changed ? engine.evaluate(simplified.oneIdentity1()) : result;
  }

  /** The formula under the leading chain of quantifiers <code>Exists</code> and <code>ForAll</code>. */
  private static IExpr quantifierMatrix(IExpr formula) {
    IExpr matrix = formula;
    while ((matrix.isAST(S.Exists) || matrix.isAST(S.ForAll))
        && (matrix.isAST2() || matrix.isAST3())) {
      IAST quantified = (IAST) matrix;
      matrix = quantified.isAST3() ? F.And(quantified.arg2(), quantified.arg3()) : quantified.arg2();
    }
    return matrix;
  }

  /** The number of free variables of a cylindrical decomposition of the condition. */
  private static final int MAX_DECOMPOSITION_VARIABLES = 4;

  /**
   * The symbols of the condition which are neither variables of the reduction nor bound by a
   * quantifier, followed by the variables: the order of a cylindrical decomposition, in which the
   * parameters have constant bounds.
   *
   * @return {@link F#NIL} if a variable or parameter isn't a symbol
   */
  @AllowNIL
  private static IAST parametersFirst(IAST vars, IExpr expr) {
    Set<IExpr> bound = new HashSet<IExpr>();
    collectBoundVariables(expr, bound);
    IAST allVariables = new VariablesSet(expr).getVarList();
    IASTAppendable result = F.ListAlloc(allVariables.size() + vars.argSize());
    for (IExpr variable : allVariables) {
      if (!vars.contains(variable) && !bound.contains(variable)) {
        if (!variable.isVariable()) {
          return F.NIL;
        }
        result.append(variable);
      }
    }
    for (IExpr variable : vars) {
      if (!variable.isVariable() || bound.contains(variable)) {
        return F.NIL;
      }
      result.append(variable);
    }
    return result;
  }

  /** Collect the variables which a quantifier of the expression binds. */
  static void collectBoundVariables(IExpr expr, Set<IExpr> bound) {
    if (!expr.isAST()) {
      return;
    }
    if ((expr.isAST(S.Exists) || expr.isAST(S.ForAll)) && expr.argSize() >= 2) {
      for (IExpr variable : expr.first().makeList()) {
        bound.add(variable);
      }
    }
    for (IExpr arg : (IAST) expr) {
      collectBoundVariables(arg, bound);
    }
  }

  /**
   * The reduced variables followed by the parameters of the condition, so that a system which
   * determines a parameter solves it too.
   *
   * @param vars the variables of the reduction
   * @param expr the condition of the reduction
   */
  private static IAST withParameters(IAST vars, IExpr expr) {
    IAST allVariables = new VariablesSet(expr).getVarList();
    IASTAppendable result = F.ListAlloc(allVariables.size() + vars.argSize());
    result.appendArgs(vars);
    for (int i = 1; i < allVariables.size(); i++) {
      IExpr variable = allVariables.get(i);
      if (!vars.contains(variable)) {
        result.append(variable);
      }
    }
    return result;
  }

  /**
   * Count the equations of a conjunction which contain the reduced variable.
   *
   * @param expr the condition of the reduction
   * @param variable the reduced variable
   */
  private static int countEquations(IExpr expr, IExpr variable) {
    if (!expr.isAnd() && !expr.isList()) {
      return 0;
    }
    IAST and = (IAST) expr;
    int count = 0;
    for (int i = 1; i < and.size(); i++) {
      IExpr arg = and.get(i);
      if (arg.isEqual() && arg.isAST2() && !arg.isFree(variable, true)) {
        count++;
      }
    }
    return count;
  }

  /**
   * Reduce a boolean combination of <code>variable == value</code> and
   * <code>variable != value</code> relations over a domain in which the variable isn't known to be
   * real. Such a condition describes a set of points and its complement, which the real
   * {@link S#IntervalData} reduction cannot represent - it would order the values.
   *
   * <p>
   * The relations are compared pairwise, which decides the whole fragment: in a conjunction two
   * different values contradict each other, in a disjunction two different excluded values cover
   * every value.
   *
   * @param expr the condition, a boolean combination of relations
   * @param variable the variable to reduce
   * @param engine the evaluation engine
   * @return {@link F#NIL} if the condition isn't such a combination of relations
   */
  private static IExpr reducePointSet(IExpr expr, IExpr variable, EvalEngine engine) {
    if (expr.isAnd()) {
      return reducePointSetAnd((IAST) expr, variable, engine);
    }
    if (expr.isOr()) {
      IAST or = (IAST) expr;
      IASTAppendable relations = F.ast(S.Or, or.argSize());
      for (int i = 1; i < or.size(); i++) {
        IExpr alternative = or.get(i);
        if (alternative.isAnd()) {
          // the conjunctions of the disjunctive normal form are reduced first
          IExpr reduced = reducePointSetAnd((IAST) alternative, variable, engine);
          if (reduced.isNIL() || reduced.isAnd()) {
            return F.NIL;
          }
          if (reduced.isTrue()) {
            return S.True;
          }
          if (reduced.isFalse()) {
            continue;
          }
          alternative = reduced;
        }
        relations.append(alternative);
      }
      if (relations.isAST0()) {
        return S.False;
      }
      return reducePointSetOr(relations, variable, engine);
    }
    return F.NIL;
  }

  /**
   * Reduce a conjunction of <code>variable == value</code> / <code>variable != value</code>
   * relations. The variable cannot have two different values, and a value which is excluded by an
   * inequation cannot be the value of an equation.
   *
   * @return {@link F#NIL} if the conjunction contains another relation
   */
  private static IExpr reducePointSetAnd(IAST and, IExpr variable, EvalEngine engine) {
    IASTAppendable equalValues = F.ListAlloc(and.size());
    IASTAppendable unequalValues = F.ListAlloc(and.size());
    if (!collectPointValues(and, variable, equalValues, unequalValues)) {
      return F.NIL;
    }
    for (int i = 1; i < equalValues.size(); i++) {
      for (int j = i + 1; j < equalValues.size(); j++) {
        if (engine.evalTrue(F.Unequal(equalValues.get(i), equalValues.get(j)))) {
          // the variable cannot be two different values at once
          return S.False;
        }
      }
    }

    IASTAppendable result = F.ast(S.And, and.argSize());
    for (int i = 1; i < equalValues.size(); i++) {
      result.append(F.Equal(variable, equalValues.get(i)));
    }
    for (int i = 1; i < unequalValues.size(); i++) {
      IExpr value = unequalValues.get(i);
      boolean redundant = false;
      for (int j = 1; j < equalValues.size(); j++) {
        if (engine.evalTrue(F.Equal(equalValues.get(j), value))) {
          // the equation requires exactly the excluded value
          return S.False;
        }
        if (engine.evalTrue(F.Unequal(equalValues.get(j), value))) {
          // the equation already excludes the value
          redundant = true;
        }
      }
      if (!redundant) {
        result.append(F.Unequal(variable, value));
      }
    }
    if (result.isAST0()) {
      return S.True;
    }
    return engine.evaluate(result);
  }

  /**
   * Reduce a disjunction of <code>variable == value</code> / <code>variable != value</code>
   * relations. Two different excluded values cover every value of the variable, and a value which
   * an inequation already contains adds nothing to the disjunction.
   *
   * @return {@link F#NIL} if the disjunction contains another relation
   */
  private static IExpr reducePointSetOr(IAST or, IExpr variable, EvalEngine engine) {
    IASTAppendable equalValues = F.ListAlloc(or.size());
    IASTAppendable unequalValues = F.ListAlloc(or.size());
    if (!collectPointValues(or, variable, equalValues, unequalValues)) {
      return F.NIL;
    }
    for (int i = 1; i < unequalValues.size(); i++) {
      for (int j = i + 1; j < unequalValues.size(); j++) {
        if (engine.evalTrue(F.Unequal(unequalValues.get(i), unequalValues.get(j)))) {
          // the variable is different from at least one of two different values
          return S.True;
        }
      }
    }

    IASTAppendable result = F.ast(S.Or, or.argSize());
    for (int i = 1; i < equalValues.size(); i++) {
      IExpr value = equalValues.get(i);
      boolean redundant = false;
      for (int j = 1; j < unequalValues.size(); j++) {
        if (engine.evalTrue(F.Equal(unequalValues.get(j), value))) {
          // the value is either the excluded one or a different one
          return S.True;
        }
        if (engine.evalTrue(F.Unequal(unequalValues.get(j), value))) {
          // the inequation already contains the value
          redundant = true;
        }
      }
      if (!redundant) {
        result.append(F.Equal(variable, value));
      }
    }
    for (int i = 1; i < unequalValues.size(); i++) {
      result.append(F.Unequal(variable, unequalValues.get(i)));
    }
    if (result.isAST0()) {
      return S.False;
    }
    return engine.evaluate(result);
  }

  /**
   * Sort the relations into the values of the <code>variable == value</code> equations and the
   * values of the <code>variable != value</code> inequations.
   *
   * @return <code>false</code> if one of the relations is neither of the two
   */
  private static boolean collectPointValues(IAST relations, IExpr variable,
      IASTAppendable equalValues, IASTAppendable unequalValues) {
    for (int i = 1; i < relations.size(); i++) {
      IExpr relation = relations.get(i);
      boolean isEqual = relation.isEqual();
      if ((!isEqual && !relation.isAST(S.Unequal, 3)) //
          || !relation.first().equals(variable) //
          || !relation.second().isFree(variable, true)) {
        return false;
      }
      if (isEqual) {
        equalValues.append(relation.second());
      } else {
        unequalValues.append(relation.second());
      }
    }
    return true;
  }

  /**
   * Test if the expression orders the given variable with <code>&lt;</code>, <code>&lt;=</code>,
   * <code>&gt;</code> or <code>&gt;=</code>. Such an ordering implies that the variable is real.
   * An occurrence inside <code>Re</code>, <code>Im</code>, <code>Abs</code>, <code>Arg</code> or
   * <code>Conjugate</code> doesn't count: <code>Abs(z)&lt;1</code> orders a real value of a complex
   * <code>z</code>.
   *
   * @param expr the expression to test
   * @param variable the variable of the reduction
   */
  static boolean containsOrderRelation(IExpr expr, IExpr variable) {
    if (expr.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual, ID.Inequality)) {
      return occursAlgebraically(expr, variable);
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      for (int i = 1; i < ast.size(); i++) {
        if (containsOrderRelation(ast.get(i), variable)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Remove {@code Element(var, domain)} constraints from the given expression and collect the
   * variable to domain assignments in <code>elementDomains</code>.
   *
   * @param expr the input expression
   * @param elementDomains a map which will be filled with <code>variable -&gt; domain</code>
   *        assignments
   * @return the expression with all recognized {@code Element(var, domain)} terms removed
   */
  private static IExpr extractElementDomains(IExpr expr, Map<IExpr, IExpr> elementDomains) {
    if (expr.isAST(S.Element, 3)) {
      IExpr var = expr.first();
      IExpr dom = expr.second();
      if (var.isSymbol() && dom.isSymbol()) {
        elementDomains.put(var, dom);
        return S.True;
      }
      return expr;
    }
    if (expr.isAnd()) {
      IAST and = (IAST) expr;
      IASTAppendable rest = F.ast(S.And, and.argSize());
      boolean changed = false;
      for (int i = 1; i < and.size(); i++) {
        IExpr arg = and.get(i);
        if (arg.isAST(S.Element, 3) && arg.first().isSymbol() && arg.second().isSymbol()) {
          elementDomains.put(arg.first(), arg.second());
          changed = true;
        } else {
          rest.append(arg);
        }
      }
      if (!changed) {
        return expr;
      }
      if (rest.isAST0()) {
        return S.True;
      }
      return rest.isAST1() ? rest.arg1() : rest;
    }
    return expr;
  }

  /**
   * Rewrite list valued {@link S#Equal} / {@link S#Unequal} relations into their logical form, so
   * that the following reduction steps see a system of scalar relations. <code>{x,y}=={1,2}</code>
   * becomes <code>x==1&amp;&amp;y==2</code> and <code>{x,y}!={1,2}</code> becomes
   * <code>x!=1||y!=2</code>. Nested lists are expanded recursively.
   *
   * <p>
   * Lists of different lengths are left unchanged, because {@link S#Equal} already evaluates such a
   * relation to {@link S#False}.
   *
   * @param expr the (Element stripped) condition of {@code Reduce}
   * @param engine the evaluation engine
   * @return {@link F#NIL} if <code>expr</code> contains no list valued relation
   */
  private static IExpr expandListRelations(IExpr expr, EvalEngine engine) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    if (ast.isEqual() || ast.isAST(S.Unequal, 3)) {
      IAST components = Validate.splitListRelation(ast);
      if (components.isNIL()) {
        return F.NIL;
      }
      // every component has to hold for `Equal`, one of them for `Unequal`
      IASTAppendable logicalResult =
          ast.isEqual() ? F.AndAlloc(components.size()) : F.OrAlloc(components.size());
      logicalResult.appendArgs(components);
      return engine.evaluate(logicalResult);
    }
    if (ast.isList() || ast.isAnd() || ast.isOr() || ast.isNot()) {
      IASTMutable result = F.NIL;
      for (int i = 1; i < ast.size(); i++) {
        IExpr temp = expandListRelations(ast.get(i), engine);
        if (temp.isPresent()) {
          if (result.isNIL()) {
            result = ast.copy();
          }
          result.set(i, temp);
        }
      }
      if (result.isPresent()) {
        return engine.evaluate(result);
      }
    }
    return F.NIL;
  }

  /**
   * Reduce a condition which mixes relations of the reduced <code>variable</code> with relations
   * that don't contain it. Only the relations of the variable are reduced; the others are
   * conditions on the parameters of the reduction and are kept as they are, e.g.
   * <code>Reduce(x==1&amp;&amp;y==2, x)</code> is <code>x==1&amp;&amp;y==2</code> and not
   * <code>x==1</code>.
   *
   * <p>
   * Without this split the single variable reduction folds every relation into the interval of
   * <code>variable</code> - regardless of which variable the relation actually constrains - and so
   * drops the conditions on the parameters or even falsifies the whole condition.
   *
   * @param arg1 the (Element stripped) condition of {@code Reduce}
   * @param variable the variable to reduce
   * @param domain {@link S#Reals} or {@link S#Complexes}
   * @param engine the evaluation engine
   * @return {@link F#NIL} if every relation contains the variable, so that nothing has to be split
   *         off and the standard reduction applies
   */
  private static IExpr reduceWithSideConditions(IExpr arg1, IExpr variable, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    if (arg1.isAnd() || arg1.isList()) {
      // a list of relations is a conjunction of relations
      IAST and = (IAST) arg1;
      IASTAppendable variableTerms = F.ast(S.And, and.argSize());
      IASTAppendable sideConditions = F.ast(S.And, and.argSize());
      for (int i = 1; i < and.size(); i++) {
        if (and.get(i).isFree(variable, true)) {
          sideConditions.append(and.get(i));
        } else {
          variableTerms.append(and.get(i));
        }
      }
      if (sideConditions.isAST0()) {
        return F.NIL;
      }
      IExpr conditions =
          reduceParameterConditions(sideConditions.oneIdentity1(), domain, options, engine);
      if (variableTerms.isAST0() || conditions.isFalse()) {
        // nothing constrains the variable
        return conditions;
      }
      IExpr reduced = reduceRecursive(variableTerms, variable, domain, options, engine);
      if (!reduced.isFree(S.Reduce)) {
        return F.NIL;
      }
      if (reduced.isFalse()) {
        return S.False;
      }
      // the conditions on the parameters are premises of the solution, so they come first
      return engine.evaluate(F.And(conditions, reduced));
    }

    if (arg1.isOr()) {
      IAST or = (IAST) arg1;
      boolean hasSideCondition = false;
      for (int i = 1; i < or.size(); i++) {
        IExpr alternative = or.get(i);
        if (alternative.isFree(variable, true)) {
          hasSideCondition = true;
          break;
        }
        if (alternative.isAnd()) {
          IAST and = (IAST) alternative;
          for (int j = 1; j < and.size(); j++) {
            if (and.get(j).isFree(variable, true)) {
              hasSideCondition = true;
              break;
            }
          }
        }
      }
      if (!hasSideCondition) {
        // every alternative constrains the variable; the standard reduction can merge their
        // intervals, which this alternative-by-alternative reduction couldn't
        return F.NIL;
      }
      IASTAppendable orResult = F.ast(S.Or, or.argSize());
      for (int i = 1; i < or.size(); i++) {
        IExpr reduced = reduceRecursive(or.get(i), variable, domain, options, engine);
        if (!reduced.isFree(S.Reduce)) {
          return F.NIL;
        }
        orResult.append(reduced);
      }
      return engine.evaluate(orResult);
    }

    return F.NIL;
  }

  /**
   * Reduce a condition in the residue class ring of the {@link S#Modulus} option. The solutions are
   * the residue tuples which fulfill the equations, so the reduced form is the disjunction of the
   * conjunctions <code>variable == residue</code>, e.g. <code>x^2==1</code> with
   * <code>Modulus-&gt;8</code> reduces to <code>x==1||x==3||x==5||x==7</code>.
   *
   * @param arg1 the (Element stripped) condition of {@code Reduce}
   * @param vars the variables to reduce
   * @param modulus the value of the {@link S#Modulus} option
   * @param engine the evaluation engine
   * @return {@link S#False} if no residue fulfills the condition, {@link F#NIL} if the condition
   *         has no meaning in a residue class ring
   */
  private static IExpr reduceModulus(IExpr arg1, IAST vars, IExpr modulus, EvalEngine engine) {
    IAST termsList;
    try {
      termsList = Validate.checkEquationsAndInequations(F.unaryAST1(S.Reduce, arg1), 1);
    } catch (ArgumentTypeException ate) {
      return F.NIL;
    }
    if (vars.forAll(x -> arg1.isFree(x, true))) {
      // a statement about parameters only is reduced for them
      final IAST symbols = new VariablesSet(arg1).getVarList();
      if (!symbols.isEmpty()) {
        vars = symbols;
      }
    }
    IExpr solutions = SolveUtils.solveModulus(termsList, vars, modulus, S.Reduce, engine);
    if (!solutions.isList()) {
      return F.NIL;
    }
    IAST solutionList = (IAST) solutions;
    final IAST names = vars;
    final IASTAppendable parameters = F.ListAlloc();
    for (IExpr solution : solutionList) {
      if (solution.isList()) {
        ((IAST) solution).forEach(r -> {
          if (r.isRuleAST() && !names.contains(r.first()) && !parameters.contains(r.first())) {
            parameters.append(r.first());
          }
        });
      }
    }
    if (!parameters.isEmpty()) {
      parameters.appendArgs(vars);
      vars = parameters;
    }
    IASTAppendable branches = F.ListAlloc(solutionList.argSize());
    boolean hasConditions = false;
    for (int i = 1; i < solutionList.size(); i++) {
      IExpr solution = solutionList.get(i);
      if (!solution.isList()
          || !((IAST) solution).forAll(r -> r.isRuleAST() || r.isAST(S.Unequal, 3))) {
        return F.NIL;
      }
      IAST rules = (IAST) solution;
      hasConditions |= rules.exists(r -> r.isAST(S.Unequal, 3));
      branches.append(
          F.mapList(rules, rule -> rule.isRuleAST() ? F.Equal(rule.first(), rule.second()) : rule));
    }
    if (branches.isList1()) {
      // a single branch names the variables which occur in no equation as free parameters
      branches.set(1, withFreeVariables((IAST) branches.arg1(), vars));
    }
    if (!hasConditions) {
      return branchesToOr(branches, vars, false, engine);
    }
    // the inequations of a parametric branch come first, then the equations in variable order
    IASTAppendable orResult = F.ast(S.Or, branches.argSize());
    for (IExpr branch : branches) {
      IAST relations = (IAST) branch;
      IASTAppendable andResult = F.ast(S.And, relations.argSize());
      relations.filter(andResult, r -> r.isAST(S.Unequal, 3));
      andResult.appendArgs(
          sortByVariables(relations.filter(F.ListAlloc(), r -> !r.isAST(S.Unequal, 3)), vars));
      orResult.append(andResult);
    }
    return engine.evaluate(orResult);
  }

  /**
   * Append <code>v==C(k)</code> for every variable <code>v</code> which has no equation in the
   * branch. The new parameters follow the largest <code>C(k)</code> of the branch and are numbered
   * from the last variable.
   *
   * @param branch the relations of one solution branch
   * @param vars the variables to reduce
   */
  private static IAST withFreeVariables(IAST branch, IAST vars) {
    int[] maxIndex = {0};
    branch.forAll(relation -> {
      relation.isFree(x -> {
        if (x.isAST(S.C, 2)) {
          maxIndex[0] = Math.max(maxIndex[0], x.first().toIntDefault());
        }
        return false;
      }, true);
      return true;
    });
    IASTAppendable result = branch.copyAppendable();
    for (int i = vars.argSize(); i >= 1; i--) {
      IExpr variable = vars.get(i);
      if (!branch.exists(r -> r.isAST(S.Equal, 3) && r.first().equals(variable))) {
        result.append(F.Equal(variable, F.C(++maxIndex[0])));
      }
    }
    return result;
  }

  /**
   * Reduce a boolean formula over the {@link S#Booleans} domain. Tautologies reduce to
   * {@link S#True}, contradictions to {@link S#False}, everything else is minimized with
   * {@link S#BooleanMinimize}.
   *
   * @param expr the boolean formula (or a list of formulas which is treated as {@link S#And})
   * @param engine the evaluation engine
   * @return the reduced boolean formula
   */
  private static IExpr reduceBooleans(IExpr expr, EvalEngine engine) {
    IExpr formula = expr.isList() ? ((IAST) expr).setAtCopy(0, S.And) : expr;
    if (!formula.isBooleanFormula()) {
      // `x^2 == 4` or `1 + x` is no statement about truth values
      return F.NIL;
    }
    IExpr tautology = engine.evalQuiet(F.unaryAST1(S.TautologyQ, formula));
    if (tautology.isTrue()) {
      return S.True;
    }
    IExpr satisfiable = engine.evalQuiet(F.unaryAST1(S.SatisfiableQ, formula));
    if (satisfiable.isFalse()) {
      return S.False;
    }
    IExpr minimized = engine.evalQuiet(F.BooleanMinimize(formula));
    return minimized.isPresent() && minimized.isFree(S.BooleanMinimize) ? minimized : formula;
  }

  /**
   * Reduce equations/inequalities over the {@link S#Integers} or {@link S#Primes} domain.
   *
   * @param arg1 the condition (equation, inequality, list or {@link S#And})
   * @param vars the list of variables
   * @param domain {@link S#Integers} or {@link S#Primes}
   * @param engine the evaluation engine
   * @return the reduced expression, or {@link F#NIL} if no integer method applies
   */
  private static IExpr reduceIntegers(IExpr arg1, IAST vars, ISymbol domain, EvalEngine engine) {
    IExpr expr = arg1.isList() ? ((IAST) arg1).setAtCopy(0, S.And) : arg1;
    final IExpr rationalParts = IntegerSystem.withRationalParts(expr, vars, engine);
    if (rationalParts.isPresent()) {
      if (rationalParts.isTrue() || rationalParts.isFalse()) {
        return rationalParts;
      }
      expr = rationalParts;
    }
    // the exact engine first: it parametrizes a linear system instead of enumerating a prefix of
    // its infinitely many solutions, and it decides congruences and quantifiers
    IExpr exact = IntegerReduceEngine.reduce(expr, vars, domain, engine);
    if (exact.isPresent()) {
      return exact;
    }
    if (vars.isList1()) {
      return reduceIntegersUnivariate(expr, vars.arg1(), domain, engine);
    }
    if (domain != S.Rationals && vars.isList2()) {
      // a quadratic equation with finitely many solutions, possibly with conditions on them
      IExpr[] split = IntegerEquation.equationAndConditions(expr, vars);
      if (split != null) {
        IExpr twoVar =
            reduceIntegersTwoVar((IAST) split[0], (IAST) split[1], vars, domain, engine);
        if (twoVar.isPresent()) {
          return twoVar;
        }
      }
    }
    if (domain == S.Integers && vars.isList2()) {
      // x^2-D*y^2==N: the infinite families of a generalized Pell equation
      IExpr pell = PellFamilies.reduce(expr, vars, engine);
      if (pell.isPresent()) {
        return pell;
      }
    }
    if (domain == S.Integers && vars.isList2()) {
      // F(x,y)==N with a linear factor of the form F: the factor divides N
      IExpr binaryForm = reduceIntegerBinaryForm(expr, vars, engine);
      if (binaryForm.isPresent()) {
        return binaryForm;
      }
      // F(x,y)==N with an irreducible cubic form: Skolem's method on the units of a cubic field
      IExpr thue = ThueEquation.reduce(expr, vars, engine);
      if (thue.isPresent()) {
        return thue;
      }
    }
    if (domain != S.Rationals) {
      // polynomial relations which confine the variables to a small box: its points are tested
      IAST points = PolynomialBox.integerPoints(expr, vars, domain, engine);
      if (points.isPresent()) {
        return branchesToOr(points, vars, engine);
      }
    }
    if (domain == S.Integers && vars.isList2()) {
      // one variable in a short range: for each of its values an equation in the other one
      IExpr bounded = reduceByBoundedVariable(expr, vars, engine);
      if (bounded.isPresent()) {
        return bounded;
      }
    }
    if (domain == S.Integers) {
      // a box too large to list: every factor of an equation is a branch with a parameter range
      IExpr factored = FactoredEquationBox.reduce(expr, vars, engine);
      if (factored.isPresent()) {
        return factored;
      }
      // a product of linear factors: a branch with parameters for each of them
      IExpr lines = LinearFactors.reduce(expr, vars, engine);
      if (lines.isPresent()) {
        return lines;
      }
    }
    if (domain != S.Rationals) {
      // Abs, Max, Min, ...: the cases of their branches
      IExpr cases = expr;
      for (IExpr variable : vars) {
        if (cases.isPresent() && containsPiecewiseFunction(cases, variable)) {
          cases = piecewiseCaseSplitRecursive(cases, variable, engine,
              new int[] {MAX_PIECEWISE_CASES});
        }
      }
      // the values of a variable, or an equation for it, make the system smaller
      final IExpr smaller =
          IntegerSystem.reduce(cases.isPresent() ? engine.evaluate(cases) : expr, vars, domain,
              (system, variables) -> reduceIntegers(system, variables, domain, engine), engine);
      if (smaller.isPresent()) {
        return smaller;
      }
    }
    return reduceIntegerSystem(expr, vars, domain, engine);
  }

  /**
   * The variables of a reduction over {@link S#Integers} or {@link S#Primes}, with the parameters
   * of the condition in front of them: the domain restricts the parameters too, so
   * <code>x^2+y^2==4</code> for <code>x</code> has the integer solutions
   * <code>y==0&amp;&amp;x==2</code> and three others, with the value of the parameter first.
   *
   * @param condition the condition of the reduction
   * @param vars the variables to reduce
   * @param domain the domain of the reduction
   * @return <code>vars</code> if the condition has no parameters, which are symbols
   */
  private static IAST withDiscreteParameters(IExpr condition, IAST vars, ISymbol domain) {
    if (domain != S.Integers && domain != S.Primes) {
      return vars;
    }
    IAST conditionVariables = new VariablesSet(condition).getVarList();
    IAST parameters = conditionVariables.select(v -> !vars.contains(v));
    if (parameters.argSize() == 0 || !parameters.forAll(v -> v.isSymbol())) {
      return vars;
    }
    IASTAppendable all = F.ListAlloc(parameters.argSize() + vars.argSize());
    all.appendArgs(parameters);
    all.appendArgs(vars);
    return all;
  }

  /**
   * Reduce a system of relations over a discrete domain by reducing it over the {@link S#Complexes}
   * first and keeping the solutions whose values belong to the domain.
   *
   * @param expr the condition of the reduction
   * @param vars the variables to reduce
   * @param domain {@link S#Integers}, {@link S#Primes} or {@link S#Rationals}
   * @param engine the evaluation engine
   * @return the disjunction of the solutions, or {@link F#NIL} if the system isn't solved this way
   */
  private static IExpr reduceIntegerSystem(IExpr expr, IAST vars, ISymbol domain,
      EvalEngine engine) {
    // the complex reduction determines the solutions exactly; it never reaches this method again,
    // because the discrete domains are dispatched before it
    IExpr reduced = reduceRecursive(expr, vars, S.Complexes, null, engine);
    if (reduced.isFalse()) {
      return S.False;
    }
    IAST orBranches = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
    IASTAppendable branches = F.ListAlloc(orBranches.argSize());
    for (int i = 1; i < orBranches.size(); i++) {
      IExpr orBranch = orBranches.get(i);
      IAST conjunction = orBranch.isAnd() ? (IAST) orBranch : F.And(orBranch);
      IASTAppendable branch = F.ListAlloc(conjunction.size());
      Set<IExpr> determinedVariables = new LinkedHashSet<IExpr>();
      boolean inDomain = true;
      for (int j = 1; j < conjunction.size(); j++) {
        IExpr relation = conjunction.get(j);
        if (!relation.isEqual() || !vars.contains(relation.first())) {
          // a parametric family or a relation between the variables isn't decided here
          return F.NIL;
        }
        IExpr value = relation.second();
        if (!value.isNumber()) {
          return F.NIL;
        }
        if (!isDomainMember(value, domain)) {
          // this solution doesn't belong to the discrete domain
          inDomain = false;
          break;
        }
        determinedVariables.add(relation.first());
        branch.append(relation);
      }
      if (!inDomain) {
        continue;
      }
      if (determinedVariables.size() != vars.argSize()) {
        // an undetermined variable would range over the whole domain
        return F.NIL;
      }
      branches.append(branch);
    }
    return branchesToOr(branches, vars, engine);
  }

  /**
   * Whether the number <code>value</code> belongs to the discrete <code>domain</code>.
   *
   * @param value a number
   * @param domain {@link S#Integers}, {@link S#Primes} or {@link S#Rationals}
   */
  private static boolean isDomainMember(IExpr value, ISymbol domain) {
    if (domain == S.Rationals) {
      return value.isRational();
    }
    if (domain == S.Primes) {
      return value.isInteger() && value.isPositive() && ((IInteger) value).isProbablePrime();
    }
    return value.isInteger();
  }

  /**
   * Reduce a univariate condition over the integers/primes: polynomial equations are solved for
   * their integer roots, bounded inequalities are enumerated.
   */
  private static IExpr reduceIntegersUnivariate(IExpr expr, IExpr variable, ISymbol domain,
      EvalEngine engine) {
    if (expr.isEqual()) {
      IExpr difference = engine.evaluate(F.Subtract(expr.first(), expr.second()));
      IExpr roots;
      if (difference.isPolynomial(variable)) {
        if (domain != S.Rationals) {
          IExpr integerRoots = integerRoots(difference, variable, domain, engine);
          if (integerRoots.isPresent()) {
            return integerRoots;
          }
        }
        roots = S.Roots.ofNIL(engine, expr, variable, F.Rule(S.Multiplicity, F.C0));
      } else {
        // `Roots` answers `False` for every equation it cannot solve, e.g. `Sqrt(x)==2`; the
        // reduction over the complexes declines instead
        roots = reduceRecursive(expr, variable, S.Complexes, null, engine);
        if (!roots.isFree(S.Reduce)) {
          return F.NIL;
        }
      }
      if (roots.isPresent()) {
        return filterIntegerEqualities(roots, variable, domain, engine);
      }
      return F.NIL;
    }
    if (domain == S.Rationals) {
      // the rational solutions of an inequality are dense, so only equations are reduced
      return F.NIL;
    }
    // inequalities: reduce over the reals first, then enumerate the integer points
    IExpr realReduced = reduceRecursive(expr, variable, S.Reals, null, engine);
    if (realReduced.isFree(S.Reduce)) {
      return enumerateIntegerInterval(realReduced, variable, domain, engine);
    }
    return F.NIL;
  }

  /**
   * The integer (or prime) roots of a polynomial with rational coefficients as an {@link S#Or} of
   * <code>variable == root</code> in ascending order, without computing its complex roots.
   *
   * @return {@link F#NIL} if {@link PolynomialsUtils#integerRoots(IExpr, IExpr, EvalEngine)} declines
   */
  private static IExpr integerRoots(IExpr polynomial, IExpr variable, ISymbol domain,
      EvalEngine engine) {
    List<IInteger> roots = PolynomialsUtils.integerRoots(polynomial, variable, engine);
    if (roots == null) {
      return F.NIL;
    }
    IASTAppendable result = F.OrAlloc(roots.size());
    for (IInteger root : new LinkedHashSet<IInteger>(roots)) {
      if (isDomainMember(root, domain)) {
        result.append(F.Equal(variable, root));
      }
    }
    if (result.isAST0()) {
      return S.False;
    }
    return result.isAST1() ? result.arg1() : result;
  }

  /**
   * From an {@link S#Or} of <code>variable == value</code> equalities (or a single equality) keep
   * only those whose value lies in the requested integer/prime domain.
   */
  private static IExpr filterIntegerEqualities(IExpr rootsExpr, IExpr variable, ISymbol domain,
      EvalEngine engine) {
    if (rootsExpr.isFalse()) {
      return S.False;
    }
    IASTAppendable result = F.OrAlloc(4);
    IAST or = rootsExpr.isOr() ? (IAST) rootsExpr : F.Or(rootsExpr);
    for (int i = 1; i < or.size(); i++) {
      if (!appendIfDomainValue(or.get(i), variable, domain, result, engine)) {
        // a family `x == 2*Pi*C(1)` or a value depending on a parameter isn't decided here
        return F.NIL;
      }
    }
    if (result.isAST0()) {
      return S.False;
    }
    return result.isAST1() ? result.arg1() : result;
  }

  /**
   * Append <code>Equal(variable, value)</code> to <code>result</code> if the equation determines an
   * integer (or prime) value for <code>variable</code>.
   */
  private static boolean appendIfDomainValue(IExpr equation, IExpr variable, ISymbol domain,
      IASTAppendable result, EvalEngine engine) {
    if (!equation.isEqual() || !equation.first().equals(variable)) {
      return false;
    }
    IExpr value = engine.evaluate(equation.second());
    if (!value.isNumericFunction()) {
      // the value depends on a parameter or a generated constant
      return false;
    }
    if (isDomainMember(value, domain)) {
      result.append(F.Equal(variable, value));
    }
    return true;
  }

  /**
   * Enumerate the integer (or prime) points of a real solution set. A bounded interval contributes
   * its points, a one-sided interval the ray of integers beyond its bound, e.g. <code>x&gt;0</code>
   * over the {@link S#Integers} is <code>x&gt;=1</code>.
   *
   * @param realReduced the solution set over the {@link S#Reals}
   * @param variable the reduced variable
   * @param domain {@link S#Integers} or {@link S#Primes}
   * @param engine the evaluation engine
   * @return an {@link S#Or} of equalities and rays, {@link S#False} if empty, or {@link F#NIL} if
   *         the set isn't enumerable
   */
  private static IExpr enumerateIntegerInterval(IExpr realReduced, IExpr variable, ISymbol domain,
      EvalEngine engine) {
    IAST intervals = solvedFormToIntervals(realReduced, variable);
    if (intervals.isNIL()) {
      return F.NIL;
    }
    if (intervals.isAST0()) {
      return S.False;
    }
    IASTAppendable result = F.OrAlloc(intervals.size());
    boolean unbounded = false;
    for (int i = 1; i < intervals.size(); i++) {
      IAST interval = (IAST) intervals.get(i);
      if (interval.argSize() != 4) {
        return F.NIL;
      }
      IExpr min = interval.arg1();
      IExpr max = interval.arg4();
      final boolean lowerStrict = interval.arg2() == S.Less;
      final boolean upperStrict = interval.arg3() == S.Less;
      final boolean lowerInfinite = min.isNegativeInfinity();
      final boolean upperInfinite = max.isInfinity();
      if (lowerInfinite && upperInfinite) {
        // every integer is a solution
        return F.Element(variable, domain);
      }
      if (lowerInfinite || upperInfinite) {
        if (domain == S.Primes) {
          // an unbounded set of primes cannot be described by a ray
          return F.NIL;
        }
        unbounded = true;
        if (upperInfinite) {
          IExpr lo = ceilBound(engine.evaluate(min), lowerStrict, engine);
          if (lo.isNIL()) {
            return F.NIL;
          }
          result.append(F.GreaterEqual(variable, lo));
        } else {
          IExpr hi = floorBound(engine.evaluate(max), upperStrict, engine);
          if (hi.isNIL()) {
            return F.NIL;
          }
          result.append(F.LessEqual(variable, hi));
        }
        continue;
      }
      IExpr lo = ceilBound(engine.evaluate(min), lowerStrict, engine);
      IExpr hi = floorBound(engine.evaluate(max), upperStrict, engine);
      if (lo.isNIL() || hi.isNIL()) {
        return F.NIL;
      }
      long start = lo.toLongDefault();
      long end = hi.toLongDefault();
      if (F.isNotPresent(start) || F.isNotPresent(end)) {
        return F.NIL;
      }
      if (end - start > MAX_INTEGER_INTERVAL) {
        return F.NIL;
      }
      for (long k = start; k <= end; k++) {
        IInteger candidate = F.ZZ(k);
        if (domain == S.Primes && !(candidate.isPositive() && candidate.isProbablePrime())) {
          // a prime is positive by definition, even though the primality test accepts a negative
          continue;
        }
        result.append(F.Equal(variable, candidate));
      }
    }
    if (result.isAST0()) {
      return S.False;
    }
    IExpr solutionSet = result.isAST1() ? result.arg1() : result;
    if (unbounded) {
      // a ray describes integers only together with the domain membership; a finite set names its
      // members and needs none
      return F.And(F.Element(variable, domain), solutionSet);
    }
    return solutionSet;
  }

  /**
   * Smallest integer satisfying the lower bound, or {@link F#NIL} if it isn't determined.
   */
  private static IExpr ceilBound(IExpr value, boolean strict, EvalEngine engine) {
    IExpr ceil = engine.evaluate(F.Ceiling(value));
    if (!ceil.isInteger()) {
      return F.NIL;
    }
    // a strict lower bound `x > a` with an integer `a` excludes `a` itself
    return (strict && value.isInteger()) ? ((IInteger) ceil).inc() : ceil;
  }

  /** Largest integer satisfying the upper bound, or {@link F#NIL} if it isn't determined. */
  private static IExpr floorBound(IExpr value, boolean strict, EvalEngine engine) {
    IExpr floor = engine.evaluate(F.Floor(value));
    if (!floor.isInteger()) {
      return F.NIL;
    }
    // a strict upper bound `x < b` with an integer `b` excludes `b` itself
    return (strict && value.isInteger()) ? ((IInteger) floor).dec() : floor;
  }

  /**
   * Reduce a polynomial equation in two integer variables, one of which has constant bounds with
   * at most {@link #MAX_INTEGER_INTERVAL} integers between them: every value of it leaves an
   * equation in the other variable, with finitely many solutions.
   * <code>x^2-x*y-y^2==1 &amp;&amp; 0&lt;x&lt;100</code> has the points of the Fibonacci numbers.
   *
   * @return the points, <code>False</code>, or {@link F#NIL} if no variable is bounded, or a value
   *         leaves infinitely many solutions
   */
  @AllowNIL
  private static IExpr reduceByBoundedVariable(IExpr expr, IAST vars, EvalEngine engine) {
    IAST parts = expr.isAnd() ? (IAST) expr : F.And(expr);
    IInteger[] lower = new IInteger[3];
    IInteger[] upper = new IInteger[3];
    boolean hasEquation = false;
    for (IExpr part : parts) {
      if (part.isEqual()) {
        if (!engine.evaluate(F.Subtract(part.first(), part.second())).isPolynomial(vars)) {
          return F.NIL;
        }
        hasEquation = true;
        continue;
      }
      if (!part.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual)) {
        return F.NIL;
      }
      IAST chain = (IAST) part;
      for (int i = 1; i < chain.argSize(); i++) {
        IExpr left = chain.get(i);
        IExpr right = chain.get(i + 1);
        ISymbol head = chain.topHead();
        int index = vars.indexOf(left);
        IExpr bound = right;
        if (index <= 0) {
          index = vars.indexOf(right);
          bound = left;
          head = (ISymbol) flippedRelation(head);
        }
        if (index <= 0 || !bound.isRational()) {
          // another relation is tested at the points
          continue;
        }
        IRational value = (IRational) bound;
        if (head == S.Greater || head == S.GreaterEqual) {
          IInteger least = head == S.Greater ? value.floorFraction().add(F.C1)
              : value.ceilFraction();
          if (lower[index] == null || least.isGT(lower[index])) {
            lower[index] = least;
          }
        } else {
          IInteger greatest = head == S.Less ? value.ceilFraction().subtract(F.C1)
              : value.floorFraction();
          if (upper[index] == null || greatest.isLT(upper[index])) {
            upper[index] = greatest;
          }
        }
      }
    }
    if (!hasEquation) {
      return F.NIL;
    }
    int bounded = 0;
    for (int index = 1; index <= 2; index++) {
      if (lower[index] != null && upper[index] != null
          && upper[index].subtract(lower[index]).isLT(F.ZZ(MAX_INTEGER_INTERVAL))) {
        bounded = index;
        break;
      }
    }
    if (bounded == 0) {
      return F.NIL;
    }
    IExpr variable = vars.get(bounded);
    IExpr other = vars.get(3 - bounded);
    Set<IExpr> points = new LinkedHashSet<IExpr>();
    for (IInteger t = lower[bounded]; !t.isGT(upper[bounded]); t = t.add(F.C1)) {
      engine.checkTimeLimit();
      IExpr substituted = engine.evaluate(F.subst(expr, variable, t));
      if (substituted.isFalse()) {
        continue;
      }
      if (substituted.isTrue()) {
        // every value of the other variable
        return F.NIL;
      }
      IExpr reduced = reduceRecursive(substituted, F.List(other), S.Integers, null, engine);
      if (reduced.isFalse()) {
        continue;
      }
      IAST alternatives = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
      for (IExpr alternative : alternatives) {
        if (!alternative.isEqual() || !alternative.first().equals(other)
            || !alternative.second().isInteger()) {
          return F.NIL;
        }
        IExpr xValue = bounded == 1 ? t : alternative.second();
        IExpr yValue = bounded == 1 ? alternative.second() : t;
        points.add(F.And(F.Equal(vars.arg1(), xValue), F.Equal(vars.arg2(), yValue)));
      }
    }
    return IntegerEquation.orderedPoints(points);
  }

  /** The largest absolute value of the right hand side of a binary form, by its divisors. */
  private static final long MAX_BINARY_FORM_VALUE = 1000000000000L;

  /**
   * Reduce <code>F(x,y) == N</code> over the integers, for a homogeneous <code>F</code> of degree 3
   * at least with a linear factor <code>l = x + b*y</code> (or <code>a*x + y</code>) and an integer
   * <code>N != 0</code>, possibly with conditions on <code>x</code> and <code>y</code>. With
   * <code>F == l*Q</code> the value of <code>l</code> is a divisor <code>d</code> of <code>N</code>,
   * and on the line <code>l == d</code> the equation <code>Q == N/d</code> is a polynomial equation
   * in one variable: <code>x^3+y^3==9</code> has <code>x+y</code> in <code>{1, 3, 9, ...}</code>.
   *
   * @return the finitely many solutions, or {@link F#NIL} if the equation has another form
   */
  @AllowNIL
  private static IExpr reduceIntegerBinaryForm(IExpr expr, IAST vars, EvalEngine engine) {
    IExpr x = vars.arg1();
    IExpr y = vars.arg2();
    IExpr[] split = IntegerEquation.equationAndConditions(expr, vars);
    if (split == null) {
      return F.NIL;
    }
    IAST conditions = (IAST) split[1];
    // integer coefficients: then the quotient of the form by its linear factor has integer
    // coefficients too, and the value of the factor divides the right hand side
    IExpr polynomial = IntegerEquation.integerPolynomial(split[0], vars, engine);
    if (polynomial.isNIL()) {
      return F.NIL;
    }
    IExpr constant = engine.evaluate(F.subst(polynomial, F.List(F.Rule(x, F.C0), F.Rule(y, F.C0))));
    if (!constant.isInteger() || constant.isZero()) {
      return F.NIL;
    }
    IExpr form = engine.evaluate(F.Expand(F.Subtract(polynomial, constant)));
    ISymbol t = F.Dummy("t");
    IExpr totalDegree = engine.evaluate(F.Exponent(F.Expand(F.subst(form,
        F.List(F.Rule(x, F.Times(t, x)), F.Rule(y, F.Times(t, y))))), t));
    if (!totalDegree.isInteger() || totalDegree.toIntDefault() < 3) {
      return F.NIL;
    }
    // homogeneous: F(t*x, t*y) == t^m*F(x,y)
    IExpr scaled = engine.evaluate(F.Expand(F.Subtract(
        F.subst(form, F.List(F.Rule(x, F.Times(t, x)), F.Rule(y, F.Times(t, y)))),
        F.Times(F.Power(t, totalDegree), form))));
    if (!scaled.isZero()) {
      return F.NIL;
    }
    IInteger n = (IInteger) engine.evaluate(F.Negate(constant));
    if (n.abs().isGT(F.ZZ(MAX_BINARY_FORM_VALUE))) {
      return F.NIL;
    }
    IExpr factors = engine.evaluate(F.FactorList(form));
    if (!factors.isList()) {
      return F.NIL;
    }
    IExpr linear = F.NIL;
    for (IExpr pair : (IAST) factors) {
      IExpr factor = pair.first();
      IExpr[] inX = linearCoefficients(factor, x, engine);
      IExpr[] inY = linearCoefficients(factor, y, engine);
      // x + b*y or a*x + y with an integer a or b
      if (inX != null && inY != null && inX[1].isInteger() && inY[1].isInteger()
          && !inX[1].isZero() && !inY[1].isZero()
          && (inX[1].isOne() || inX[1].isMinusOne() || inY[1].isOne() || inY[1].isMinusOne())
          && engine.evaluate(F.subst(factor, F.List(F.Rule(x, F.C0), F.Rule(y, F.C0)))).isZero()) {
        linear = factor;
        break;
      }
    }
    if (linear.isNIL()) {
      return F.NIL;
    }
    IExpr quotient = engine.evaluate(F.Together(F.Divide(form, linear)));
    if (!quotient.isPolynomial(vars)) {
      return F.NIL;
    }
    // solve the linear factor for the variable with the coefficient +-1
    IExpr cx = engine.evaluate(F.Coefficient(linear, x, F.C1));
    boolean solveX = cx.isOne() || cx.isMinusOne();
    IExpr solved = solveX ? x : y;
    IExpr other = solveX ? y : x;
    IExpr divisors = engine.evaluate(F.Divisors(n.abs()));
    if (!divisors.isList()) {
      return F.NIL;
    }
    Set<IExpr> points = new LinkedHashSet<IExpr>();
    for (IExpr positive : (IAST) divisors) {
      for (IExpr d : new IExpr[] {positive, positive.negate()}) {
        engine.checkTimeLimit();
        // linear == d solved for one variable
        IExpr coefficient = engine.evaluate(F.Coefficient(linear, solved, F.C1));
        IExpr value = engine.evaluate(F.Expand(F.Divide(
            F.Subtract(d, F.subst(linear, solved, F.C0)), coefficient)));
        IExpr univariate = engine.evaluate(F.Expand(F.Subtract(F.subst(quotient, solved, value),
            F.Divide(n, d))));
        if (univariate.isZero()) {
          // the quotient is constant on the line: infinitely many solutions
          return F.NIL;
        }
        if (univariate.isFree(other)) {
          continue;
        }
        IExpr roots = reduceRecursive(F.Equal(univariate, F.C0), F.List(other), S.Integers, null,
            engine);
        if (roots.isFalse()) {
          continue;
        }
        IAST alternatives = roots.isOr() ? (IAST) roots : F.Or(roots);
        for (IExpr root : alternatives) {
          if (!root.isEqual() || !root.first().equals(other) || !root.second().isInteger()) {
            return F.NIL;
          }
          IExpr solvedValue = engine.evaluate(F.subst(value, other, root.second()));
          if (!solvedValue.isInteger()) {
            continue;
          }
          IExpr xValue = solveX ? solvedValue : root.second();
          IExpr yValue = solveX ? root.second() : solvedValue;
          IAST rules = F.List(F.Rule(x, xValue), F.Rule(y, yValue));
          IExpr holds = engine.evaluate(F.subst(conditions.oneIdentity0(), rules));
          if (conditions.argSize() == 0) {
            holds = S.True;
          }
          if (!holds.isTrue() && !holds.isFalse()) {
            return F.NIL;
          }
          if (holds.isTrue()) {
            points.add(F.And(F.Equal(x, xValue), F.Equal(y, yValue)));
          }
        }
      }
    }
    return IntegerEquation.orderedPoints(points);
  }

  /**
   * Reduce a two-variable quadratic equation over the integers/primes whose solution set is proved
   * finite by {@link QuadraticDiophantine}. Linear equations never get here: the exact engine
   * parametrizes them first.
   */
  private static IExpr reduceIntegersTwoVar(IAST equation, IAST conditions, IAST vars,
      ISymbol domain, EvalEngine engine) {
    IExpr x = vars.arg1();
    IExpr y = vars.arg2();
    IExpr poly = engine.evaluate(F.Expand(F.Subtract(equation.arg1(), equation.arg2())));
    // A quadratic equation in two unknowns has infinitely many solutions unless its shape says
    // otherwise: a Pell equation, a parabola and a pair of lines all carry infinite families. Only
    // a solution set which is proved finite may be reported as a disjunction of its members.
    BigInteger[] coefficients = QuadraticDiophantine.coefficients(poly, x, y, engine);
    if (coefficients == null) {
      return F.NIL;
    }
    List<BigInteger[]> finite =
        QuadraticDiophantine.finiteSolutions(coefficients[0], coefficients[1], coefficients[2],
            coefficients[3], coefficients[4], coefficients[5], MAX_INTEGER_INTERVAL);
    if (finite == null) {
      return F.NIL;
    }
    // the vendored solvers emit in the order their construction reaches the points; report them
    // in a deterministic one
    finite.sort((left, right) -> {
      int byFirst = left[0].compareTo(right[0]);
      return byFirst != 0 ? byFirst : left[1].compareTo(right[1]);
    });
    IASTAppendable solutions = F.ListAlloc(finite.size());
    for (BigInteger[] pair : finite) {
      IAST rules = F.list(F.Rule(x, F.ZZ(pair[0])), F.Rule(y, F.ZZ(pair[1])));
      if (conditions.argSize() > 0) {
        // the conditions decide each of the finitely many points
        IExpr holds = engine.evaluate(F.subst(conditions.oneIdentity0(), rules));
        if (holds.isFalse()) {
          continue;
        }
        if (!holds.isTrue()) {
          return F.NIL;
        }
      }
      solutions.append(rules);
    }
    return diophantineSolutionsToOr(solutions, domain);
  }

  /**
   * Convert a list of solution rule-lists <code>{{x-&gt;v,y-&gt;w},...}</code> into an {@link S#Or}
   * of {@link S#And} of equalities. For the {@link S#Primes} domain only solutions with prime
   * values are kept.
   */
  private static IExpr diophantineSolutionsToOr(IAST solutions, ISymbol domain) {
    if (solutions.isEmptyList()) {
      return S.False;
    }
    IASTAppendable orResult = F.OrAlloc(solutions.argSize());
    for (int i = 1; i < solutions.size(); i++) {
      IExpr sol = solutions.get(i);
      if (!sol.isList()) {
        return F.NIL;
      }
      IAST rules = (IAST) sol;
      IASTAppendable and = F.ast(S.And, rules.argSize());
      boolean ok = true;
      for (int j = 1; j < rules.size(); j++) {
        IExpr rule = rules.get(j);
        if (!rule.isRule()) {
          ok = false;
          break;
        }
        IExpr value = rule.second();
        if (domain == S.Primes //
            && !(value.isInteger() && value.isPositive() && ((IInteger) value).isProbablePrime())) {
          ok = false;
          break;
        }
        and.append(F.Equal(rule.first(), value));
      }
      if (ok && and.argSize() > 0) {
        orResult.append(and.isAST1() ? and.arg1() : and);
      }
    }
    if (orResult.isAST0()) {
      return S.False;
    }
    return orResult.isAST1() ? orResult.arg1() : orResult;
  }

  /**
   * A system with an equation <code>v == expr</code> which defines one of the variables by the
   * others: <code>expr</code> is put in for <code>v</code> in the other conditions, which are
   * reduced in the remaining variables, and <code>v</code> is given its value at each solution, as
   * <code>z == Sin(t) &amp;&amp; Sin(t) == 1/2 &amp;&amp; 0 &lt;= t &lt; 2*Pi &amp;&amp; z &gt; 0</code>.
   *
   * @return <code>F.NIL</code> if there is no such equation or the rest isn't reduced
   */
  private static IExpr reduceDefinedVariable(IExpr arg1, IAST vars, ISymbol domain,
      EvalEngine engine) {
    if (!arg1.isAnd()) {
      return F.NIL;
    }
    IAST conditions = (IAST) arg1;
    for (int i = 1; i < conditions.size(); i++) {
      IExpr condition = conditions.get(i);
      if (!condition.isEqual()) {
        continue;
      }
      for (int side = 1; side <= 2; side++) {
        IExpr variable = condition.getAt(side);
        IExpr definition = condition.getAt(3 - side);
        if (!vars.contains(variable) || !definition.isFree(variable)
            || definition.isFree(x -> vars.contains(x), false)) {
          continue;
        }
        IAST rest = conditions.removeAtCopy(i);
        IAST remaining = vars.removeAtCopy(vars.indexOf(variable));
        // a condition on the defined variable alone (z > 0) is checked at each solution; the
        // others are reduced with the definition put in
        IASTAppendable others = F.ast(S.And, rest.argSize());
        IASTAppendable checks = F.ListAlloc(rest.argSize());
        for (IExpr part : rest) {
          if (!part.isFree(variable) && part.isFree(x -> remaining.contains(x), false)) {
            checks.append(part);
          } else {
            others.append(F.subst(part, variable, definition));
          }
        }
        if (others.isAST0()) {
          return F.NIL;
        }
        IExpr reduced = engine.evaluate(F.Reduce(others.oneIdentity1(), remaining, domain));
        if (reduced.isFalse()) {
          return S.False;
        }
        if (!isSolvedRelation(reduced, remaining)) {
          return F.NIL;
        }
        IAST alternatives = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
        IASTAppendable result = F.OrAlloc(alternatives.argSize());
        for (IExpr alternative : alternatives) {
          IAST parts = alternative.isAnd() ? (IAST) alternative : F.And(alternative);
          IASTAppendable values = F.ListAlloc(parts.argSize());
          for (IExpr part : parts) {
            if (part.isEqual() && remaining.contains(part.first())) {
              values.append(F.Rule(part.first(), part.second()));
            }
          }
          IExpr value = engine.evaluate(F.subst(definition, values));
          IASTAppendable solution = F.ast(S.And, parts.argSize() + checks.argSize() + 1);
          solution.append(F.Equal(variable, value));
          boolean dropped = false;
          for (IExpr check : checks) {
            IExpr checked = engine.evaluate(F.subst(check, variable, value));
            if (checked.isFalse()) {
              dropped = true;
              break;
            }
            if (!checked.isTrue()) {
              solution.append(check);
            }
          }
          if (dropped) {
            continue;
          }
          solution.appendArgs(parts);
          result.append(solution);
        }
        if (result.isAST0()) {
          return S.False;
        }
        return engine.evaluate(result.oneIdentity0());
      }
    }
    return F.NIL;
  }

  /**
   * Reduce a multivariate system of relations over {@link S#Reals}/{@link S#Complexes}. A
   * disjunction is reduced alternative by alternative, a conjunction which contains at least one
   * equation is handed to
   * {@link #reduceEquationSystem(IAST, IAST, ISymbol, SolveOptions, EvalEngine)}. Anything else
   * returns {@link F#NIL} so the caller can leave the expression unevaluated.
   */
  private static IExpr reduceMultivariate(IExpr arg1, IAST vars, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    if (arg1.isOr()) {
      IAST orAST = (IAST) arg1;
      IASTAppendable orResult = F.ast(S.Or, orAST.argSize());
      for (int i = 1; i < orAST.size(); i++) {
        IExpr alternative = orAST.get(i);
        IExpr reduced = reduceMultivariate(alternative, vars, domain, options, engine);
        if (reduced.isNIL()) {
          if (!isSolvedRelation(alternative, vars)) {
            return F.NIL;
          }
          // the alternative is its own reduced form
          reduced = alternative;
        }
        orResult.append(reduced);
      }
      return engine.evaluate(orResult);
    }

    IAST conditions;
    if (arg1.isList()) {
      conditions = (IAST) arg1;
    } else if (arg1.isAnd()) {
      conditions = ((IAST) arg1).setAtCopy(0, S.List);
    } else if (arg1.isAST2() && arg1.isComparatorFunction()) {
      conditions = F.list(arg1);
    } else {
      return F.NIL;
    }

    boolean hasEquation = false;
    for (int i = 1; i < conditions.size(); i++) {
      IExpr condition = conditions.get(i);
      if (condition.isEqual()) {
        hasEquation = true;
      } else if (!condition.isAST2() || !condition.isComparatorFunction()) {
        return F.NIL;
      }
    }
    if (!hasEquation) {
      // without an equation there is nothing to solve for, but a system whose relations each
      // constrain a single variable reduces variable by variable
      IExpr perVariable = reducePerVariable(conditions, vars, domain, options, engine);
      if (perVariable.isPresent()) {
        return perVariable;
      }
      if (domain == S.Reals) {
        final IExpr triangular = reduceLinearInLastVariable(conditions, vars, options, engine);
        if (triangular.isPresent()) {
          return triangular;
        }
      }
      // a system which already is in the solved form `variable OP value` is its own reduced form
      if (isSolvedRelation(arg1, vars)) {
        return arg1;
      }
      if (conditions.argSize() == 1) {
        return conditions.arg1().isAST(S.Unequal, 3)
            ? reduceUnequal((IAST) conditions.arg1(), vars, domain, options, engine)
            : F.NIL;
      }
      if (!conditions.forAll(c -> c.isAST(S.Unequal, 3))) {
        return F.NIL;
      }
      // inequations which are linear in a variable each don't depend on each other
      final IASTAppendable result = F.AndAlloc(conditions.argSize());
      for (IExpr condition : conditions) {
        final IExpr reduced = reduceUnequal((IAST) condition, vars, domain, options, engine);
        if (!reduced.isAST(S.Unequal, 3)) {
          return F.NIL;
        }
        result.append(reduced);
      }
      return engine.evaluate(result);
    }
    return reduceEquationSystem(conditions, vars, domain, options, engine);
  }

  /**
   * Reduce <code>a*y+b != 0</code> for a variable <code>y</code> of which <code>a</code> and
   * <code>b</code> are free: <code>x*y != 1</code> is <code>x==0 || (x!=0 &amp;&amp; y!=1/x)</code>.
   *
   * @return {@link F#NIL} if the relation is linear in no variable or a condition isn't reduced
   */
  @AllowNIL
  private static IExpr reduceUnequal(IAST relation, IAST vars, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    final IExpr f = engine.evaluate(F.Expand(F.Subtract(relation.arg1(), relation.arg2())));
    if (!f.isPolynomial(vars)) {
      return F.NIL;
    }
    for (int i = vars.argSize(); i > 0; i--) {
      final IExpr variable = vars.get(i);
      final IExpr coefficients = engine.evaluate(F.CoefficientList(f, variable));
      if (!coefficients.isList2()) {
        continue;
      }
      final IExpr b = coefficients.first();
      final IExpr a = coefficients.second();
      final IExpr unequal =
          F.Unequal(variable, F.Together(F.Divide(F.Negate(b), a)));
      if (a.isNumber()) {
        return engine.evaluate(unequal);
      }
      final IAST others = vars.removeAtCopy(i);
      if (!others.exists(v -> !a.isFree(v, true))) {
        // a parameter
        return F.NIL;
      }
      final IExpr any = reduceRecursive(F.And(F.Equal(a, F.C0), F.Unequal(b, F.C0)), others,
          domain, options, engine);
      final IExpr other = reduceRecursive(F.Unequal(a, F.C0), others, domain, options, engine);
      if (any.isNIL() || other.isNIL() || !any.isFree(S.Reduce) || !other.isFree(S.Reduce)) {
        return F.NIL;
      }
      return engine.evaluate(F.Or(any, F.And(other, unequal)));
    }
    return F.NIL;
  }

  /**
   * Reduce real inequalities which are linear in the last variable with a constant coefficient, at
   * most one of them a lower and one an upper bound: <code>x^2 &lt; 3*Pi &amp;&amp; y &gt; x</code>
   * is <code>-Sqrt(3*Pi) &lt; x &lt; Sqrt(3*Pi) &amp;&amp; y &gt; x</code>. With both bounds the
   * lower one is below the upper one. The coefficients may be irrational.
   *
   * @return {@link F#NIL} if the inequalities are of another kind, or the remaining ones aren't
   *         reduced
   */
  private static @AllowNIL IExpr reduceLinearInLastVariable(IAST conditions, IAST vars,
      SolveOptions options, EvalEngine engine) {
    IExpr last = F.NIL;
    for (int i = vars.argSize(); i > 0 && last.isNIL(); i--) {
      if (!conditions.isFree(vars.get(i), true)) {
        last = vars.get(i);
      }
    }
    if (last.isNIL()) {
      return F.NIL;
    }
    final IExpr variable = last;
    final IASTAppendable rest = F.ListAlloc(conditions.argSize());
    IExpr lower = F.NIL;
    IExpr upper = F.NIL;
    boolean strict = false;
    final IASTAppendable bounds = F.ListAlloc(2);
    for (IExpr condition : conditions) {
      if (condition.isFree(variable, true)) {
        rest.append(condition);
        continue;
      }
      final int headID = condition.headID();
      if (headID != ID.Less && headID != ID.LessEqual && headID != ID.Greater
          && headID != ID.GreaterEqual) {
        return F.NIL;
      }
      final IExpr f =
          engine.evaluate(F.Expand(F.Subtract(condition.first(), condition.second())));
      if (!f.isPolynomial(vars)) {
        return F.NIL;
      }
      final IExpr coefficient = engine.evaluate(F.Coefficient(f, variable, F.C1));
      final IExpr constant = engine.evaluate(F.subst(f, variable, F.C0));
      final boolean positive = coefficient.isPositiveResult();
      if (!engine.evaluate(F.Exponent(f, variable)).isOne()
          || !(positive || coefficient.isNegativeResult())) {
        return F.NIL;
      }
      final IExpr bound =
          engine.evaluate(F.Expand(F.Divide(F.Negate(constant), coefficient)));
      final boolean less = headID == ID.Less || headID == ID.LessEqual;
      final boolean strictBound = headID == ID.Less || headID == ID.Greater;
      if (less == positive) {
        if (upper.isPresent()) {
          return F.NIL;
        }
        upper = bound;
        bounds.append(strictBound ? F.Less(variable, bound) : F.LessEqual(variable, bound));
      } else {
        if (lower.isPresent()) {
          return F.NIL;
        }
        lower = bound;
        bounds.append(1,
            strictBound ? F.Greater(variable, bound) : F.GreaterEqual(variable, bound));
      }
      strict |= strictBound;
    }
    if (lower.isPresent() && upper.isPresent()) {
      rest.append(strict ? F.Less(lower, upper) : F.LessEqual(lower, upper));
    }
    if (rest.isEmpty()) {
      return F.NIL;
    }
    final IExpr system = engine.evaluate(rest.setAtCopy(0, S.And));
    final IExpr reduced = system.isTrue() || system.isFalse() ? system
        : reduceRecursive(system, vars.select(v -> !v.equals(variable)), S.Reals, options, engine);
    if (reduced.isNIL() || !reduced.isFree(S.Reduce)) {
      return F.NIL;
    }
    if (reduced.isFalse()) {
      return S.False;
    }
    final IAST cells = reduced.isOr() ? (IAST) reduced : F.list(reduced);
    return engine.evaluate(cells.map(cell -> {
      final IASTAppendable and = F.AndAlloc(3);
      if (cell.isAnd()) {
        and.appendArgs((IAST) cell);
      } else if (!cell.isTrue()) {
        and.append(cell);
      }
      and.appendArgs(bounds);
      return and.oneIdentity1();
    }, 1).setAtCopy(0, S.Or).oneIdentity0());
  }

  /**
   * Reduce a system whose relations each constrain a single variable by reducing the relations of
   * every variable on their own. A contradiction in one variable falsifies the whole system.
   *
   * @param conditions the relations of the system
   * @param vars the variables of the reduction
   * @param domain {@link S#Reals} or {@link S#Complexes}
   * @param engine the evaluation engine
   * @return the conjunction of the reduced relations, or {@link F#NIL} if one relation constrains
   *         more than one variable
   */
  private static IExpr reducePerVariable(IAST conditions, IAST vars, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    Map<IExpr, IASTAppendable> relationsOfVariable = new LinkedHashMap<IExpr, IASTAppendable>();
    for (int i = 1; i < conditions.size(); i++) {
      IExpr condition = conditions.get(i);
      IAST variables = new VariablesSet(condition).getVarList();
      if (!variables.isAST1()) {
        return F.NIL;
      }
      IExpr variable = variables.arg1();
      IASTAppendable relations = relationsOfVariable.get(variable);
      if (relations == null) {
        relations = F.ast(S.And, 4);
        relationsOfVariable.put(variable, relations);
      }
      relations.append(condition);
    }
    IASTAppendable result = F.ast(S.And, relationsOfVariable.size() + 1);
    for (Map.Entry<IExpr, IASTAppendable> entry : relationsOfVariable.entrySet()) {
      IASTAppendable relations = entry.getValue();
      IExpr reduced =
          reduceRecursive(relations.oneIdentity1(), entry.getKey(), domain, options, engine);
      if (!reduced.isFree(S.Reduce)) {
        return F.NIL;
      }
      if (reduced.isFalse()) {
        return S.False;
      }
      if (!reduced.isTrue()) {
        result.append(reduced);
      }
    }
    if (result.isAST0()) {
      return S.True;
    }
    return engine.evaluate(result);
  }

  /**
   * Solve a system of relations which contains at least one equation and convert the solution
   * branches into the disjunctive normal form which {@code Reduce} returns, e.g.
   * <code>{x^2==4, y==2}</code> becomes <code>(x==-2&amp;&amp;y==2)||(x==2&amp;&amp;y==2)</code>.
   *
   * @param conditions the equations and inequations of the system
   * @param vars the variables to solve for
   * @param domain {@link S#Reals} or {@link S#Complexes}
   * @param engine the evaluation engine
   * @return {@link S#False} if the system has no solution, {@link F#NIL} if it cannot be solved
   */
  private static IExpr reduceEquationSystem(IAST conditions, IAST vars, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    IASTAppendable equations = F.ListAlloc(conditions.size());
    IASTAppendable constraints = F.ListAlloc(conditions.size());
    for (int i = 1; i < conditions.size(); i++) {
      IExpr condition = conditions.get(i);
      if (condition.isEqual()) {
        equations.append(condition);
      } else {
        constraints.append(condition);
      }
    }

    IAST branches = solveSystemRecursive(equations, constraints, vars, domain, options,
        new int[] {MAX_LEADING_COEFFICIENT_SPLITS}, engine);
    if (branches.isNIL()) {
      if (domain == S.Complexes && constraints.forAll(c -> c.isAST(S.Unequal, 3))) {
        // a coupled polynomial system: the triangular sets of a lexicographic Groebner basis
        IASTAppendable polynomials = F.ListAlloc(equations.argSize());
        for (IExpr equation : equations) {
          polynomials.append(engine.evaluate(F.Expand(F.Subtract(equation.first(),
              equation.second()))));
        }
        IASTAppendable nonzero = F.ListAlloc(constraints.argSize());
        for (IExpr constraint : constraints) {
          nonzero.append(engine.evaluate(F.Expand(F.Subtract(constraint.first(),
              constraint.second()))));
        }
        IExpr groebner = GroebnerTriangularSolver.reduce(polynomials, nonzero, vars, engine);
        if (groebner.isPresent()) {
          return groebner;
        }
      }
      return reduceByLinearSubstitution(equations, constraints, vars, domain, options, engine);
    }
    return branchesToOr(branches, vars, engine);
  }

  /**
   * Reduce a system with a non polynomial equation, which has an equation linear in one variable
   * with a constant coefficient: the variable is substituted by its value in the other relations,
   * which are reduced in the other variables. <code>E^x+E^y==3 &amp;&amp; x+y==0</code> is
   * <code>E^x+E^(-x)==3</code> with <code>y==-x</code>.
   *
   * @return {@link F#NIL} if the system is polynomial, has no such equation, or the rest isn't
   *         reduced
   */
  @AllowNIL
  private static IExpr reduceByLinearSubstitution(IAST equations, IAST constraints, IAST vars,
      ISymbol domain, SolveOptions options, EvalEngine engine) {
    if (vars.argSize() < 2 || equations.forAll(eq -> isPolynomialIn(eq, vars))) {
      return F.NIL;
    }
    // the last variable which is solved linearly, so that the result is cylindrical
    for (int v = vars.argSize(); v >= 1; v--) {
      IExpr variable = vars.get(v);
      for (int i = 1; i < equations.size(); i++) {
        IExpr equation = equations.get(i);
        IExpr f = engine.evaluate(F.Subtract(equation.first(), equation.second()));
        IExpr[] linear = linearCoefficients(f, variable, engine);
        if (linear == null || !linear[1].isNumber() || linear[1].isZero()) {
          continue;
        }
        IExpr value = engine.evaluate(F.Divide(F.Negate(linear[0]), linear[1]));
        IASTAppendable rest = F.AndAlloc(equations.argSize() + constraints.argSize());
        for (int j = 1; j < equations.size(); j++) {
          if (j != i) {
            rest.append(F.subst(equations.get(j), variable, value));
          }
        }
        for (IExpr constraint : constraints) {
          rest.append(F.subst(constraint, variable, value));
        }
        IAST others = vars.removeAtCopy(v);
        IExpr restCondition = engine.evaluate(rest.oneIdentity1());
        if (rest.argSize() == 0) {
          restCondition = S.True;
        }
        IExpr reduced = restCondition.isTrue() || restCondition.isFalse() ? restCondition
            : reduceRecursive(restCondition, others, domain, options, engine);
        if (reduced.isNIL() || !reduced.isFree(S.Reduce) || !isSolvedFor(reduced, others)) {
          // an unsolved relation of the other variables is no reduction
          return F.NIL;
        }
        if (reduced.isFalse()) {
          return S.False;
        }
        // the value of the variable in every branch of the rest
        IAST branches = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
        IASTAppendable result = F.OrAlloc(branches.argSize());
        for (IExpr branch : branches) {
          IExpr branchValue = value;
          IAST conjuncts = branch.isAnd() ? (IAST) branch : F.And(branch);
          for (IExpr conjunct : conjuncts) {
            if (conjunct.isEqual() && others.contains(conjunct.first())) {
              branchValue = F.subst(branchValue, conjunct.first(), conjunct.second());
            }
          }
          result.append(F.And(branch.isTrue() ? S.True : branch,
              F.Equal(variable, engine.evaluate(branchValue))));
        }
        return engine.evaluate(result.oneIdentity1());
      }
    }
    return F.NIL;
  }

  private static boolean isPolynomialIn(IExpr equation, IAST vars) {
    return equation.first().isPolynomial(vars) && equation.second().isPolynomial(vars);
  }

  /**
   * Render the solution branches of a system as the disjunctive normal form which {@code Reduce}
   * returns: one conjunction of relations per branch, each ordered by the requested variables.
   *
   * @param branches the solution branches, each a {@link S#List} of relations
   * @param vars the variables of the reduction
   * @param engine the evaluation engine
   * @return {@link S#False} if there is no branch, i.e. the system is not satisfiable
   */
  private static IExpr branchesToOr(IAST branches, IAST vars, EvalEngine engine) {
    return branchesToOr(branches, vars, true, engine);
  }

  /**
   * @param tidy whether a relation like <code>-2+x!=0</code> is written <code>x!=2</code> before
   *        the relations are sorted by the variables; not in a residue class ring
   */
  private static IExpr branchesToOr(IAST branches, IAST vars, boolean tidy, EvalEngine engine) {
    if (branches.isAST0()) {
      return S.False;
    }
    IASTAppendable orResult = F.ast(S.Or, branches.argSize());
    Set<IExpr> seen = new HashSet<IExpr>();
    for (int i = 1; i < branches.size(); i++) {
      IAST branch = (IAST) branches.get(i);
      if (tidy) {
        branch = (IAST) SolveUtils.tidyRelations(branch);
      }
      IExpr rendered = branch.isAST0() ? S.True : engine.evaluate(sortByVariables(branch, vars));
      // a multiple root gives the same branch more than once
      if (seen.add(rendered)) {
        orResult.append(rendered);
      }
    }
    return engine.evaluate(orResult);
  }

  /**
   * Solve a system of relations by eliminating one variable at a time. One equation is solved for
   * one of the variables and every one of its roots opens a solution branch in which the root is
   * substituted into the remaining relations. Because the choice of the (variable, equation) pair
   * decides whether the remaining system stays solvable, all pairs are tried until one of them
   * reduces the whole system.
   *
   * @param equations the {@link S#Equal} relations of the system
   * @param constraints the remaining relations (inequations) of the system
   * @param vars the variables which are not substituted yet
   * @param domain {@link S#Reals} or {@link S#Complexes}
   * @param engine the evaluation engine
   * @return the list of solution branches - every branch is a {@link S#List} of relations - or
   *         {@link F#NIL} if the system cannot be solved
   */
  private static IAST solveSystemRecursive(IAST equations, IAST constraints, IAST vars,
      ISymbol domain, SolveOptions options, int[] splits, EvalEngine engine) {
    if (!vars.isAST0() && equations.exists(eq -> isFreeOfAll(eq, vars))) {
      // an equation which mentions none of the remaining variables is a condition on the
      // parameters, e.g. the `a==0` of a degenerate branch
      IASTAppendable variableEquations = F.ListAlloc(equations.size());
      IASTAppendable conditions = F.ListAlloc(constraints.size() + equations.size());
      conditions.appendArgs(constraints);
      for (int i = 1; i < equations.size(); i++) {
        IExpr equation = equations.get(i);
        (isFreeOfAll(equation, vars) ? conditions : variableEquations).append(equation);
      }
      equations = variableEquations;
      constraints = conditions;
    }
    if (vars.isAST0() || equations.isAST0()) {
      // every variable is substituted, or the remaining variables are not determined by an equation
      // anymore; the remaining relations are either decided or they are conditions on the free
      // variables and parameters of the system
      IASTAppendable branch = F.ListAlloc(equations.argSize() + constraints.argSize());
      for (int i = 1; i < equations.size(); i++) {
        if (equations.get(i).isFalse()) {
          return F.CEmptyList;
        }
        if (!equations.get(i).isTrue()) {
          branch.append(equations.get(i));
        }
      }
      for (int i = 1; i < constraints.size(); i++) {
        if (constraints.get(i).isFalse()) {
          return F.CEmptyList;
        }
        if (!constraints.get(i).isTrue()) {
          IExpr constraint = constraints.get(i);
          if (domain == S.Reals) {
            // a condition on a single variable, e.g. the `1-y^2>=0` under which `Sqrt(1-y^2)` is
            // real, reads better as the interval `y>=-1&&y<=1`
            constraint = reduceUnivariateCondition(constraint, engine);
            if (constraint.isFalse()) {
              return F.CEmptyList;
            }
            if (constraint.isTrue()) {
              continue;
            }
          }
          branch.append(constraint);
        }
      }
      return F.list(branch);
    }

    // A (variable, equation) pair whose equation is linear in the variable is eliminated first: it
    // has a single root, so it neither multiplies the solution branches nor pushes a radical into
    // the remaining relations - a radical which the back substitution of the other variables would
    // collapse, mapping different branches onto the same one.
    // the last variables are solved for, in terms of the earlier ones: x*y == 2 for {x, y} is
    // y == 2/x. A single equation in several variables is solved for its last one first, also if
    // it isn't linear in it: y^2-x == 0 for {x, y} is y == -Sqrt(x) || y == Sqrt(x), with x free
    final IExpr single = equations.argSize() == 1 ? equations.arg1() : F.NIL;
    final boolean singleEquation =
        single.isPresent() && vars.count(v -> !single.isFree(v, true)) >= 2;
    for (int pass = singleEquation ? 0 : 1; pass <= 3; pass++) {
      for (int v = vars.size() - 1; v >= 1; v--) {
        IExpr variable = vars.get(v);
        if (pass == 0 && equations.arg1().isFree(variable, true)) {
          continue;
        }
        for (int e = 1; e < equations.size(); e++) {
          IExpr equation = equations.get(e);
          if (equation.isFree(variable, true)) {
            continue;
          }
          if (pass >= 1 && pass < 3 && !isLinearEquation(equation, variable, engine)) {
            continue;
          }
          if (pass == 1 && !isParameterFree(equation, vars)) {
            // an equation without parameters determines the variable outright, so eliminating it
            // first keeps the parameters for the equations which really constrain them
            continue;
          }
          IExpr leadingCoefficient = symbolicLeadingCoefficient(equation, variable, vars, engine);
          if (leadingCoefficient.isPresent() && splits[0]-- <= 0) {
            // too many case distinctions
            return F.NIL;
          }
          IAST roots = variableBranches(equation, variable, domain, options, engine);
          if (roots.isNIL()) {
            continue;
          }
          IAST genericConstraints = constraints;
          if (leadingCoefficient.isPresent()) {
            // the roots divide by the leading coefficient, so they hold only where it doesn't
            // vanish
            genericConstraints = constraints.appendClone(nonZeroCondition(leadingCoefficient));
          }
          IAST solved = substituteBranches(roots, variable, equations.removeAtCopy(e),
              genericConstraints, vars.removeAtCopy(v), domain, options, splits, engine);
          if (solved.isNIL()) {
            continue;
          }
          if (leadingCoefficient.isPresent()) {
            IAST degenerate = degenerateBranches(equation, variable, leadingCoefficient, equations,
                e, constraints, vars, domain, options, splits, engine);
            if (degenerate.isNIL()) {
              continue;
            }
            IASTAppendable union = F.ListAlloc(solved.size() + degenerate.size());
            union.appendArgs(solved);
            union.appendArgs(degenerate);
            return union;
          }
          return solved;
        }
        if (pass == 0) {
          // only the last variable of the equation
          break;
        }
      }
    }
    return F.NIL;
  }

  /** Maximum number of leading coefficient case distinctions in one system. */
  private static final int MAX_LEADING_COEFFICIENT_SPLITS = 16;

  /**
   * An equation or inequation of a rational function <code>n/d</code> of the variables holds where
   * the one of the numerator <code>n</code> does and <code>d!=0</code>, so that no solution lies on
   * a pole: <code>(x-y)/(x-2)==0</code> becomes <code>x-y==0&amp;&amp;-2+x!=0</code>. Common
   * factors are cancelled first, as <code>(x^2-1)/(x-1)-x-1==0</code> is <code>True</code>.
   *
   * @return {@link F#NIL} if no relation of <code>expr</code> has a denominator in the variables
   */
  private static IExpr splitRationalRelations(IExpr expr, IAST vars, EvalEngine engine) {
    if (expr.isAnd() || expr.isOr() || expr.isList()) {
      IAST ast = (IAST) expr;
      IASTMutable result = F.NIL;
      for (int i = 1; i < ast.size(); i++) {
        IExpr split = splitRationalRelations(ast.get(i), vars, engine);
        if (split.isPresent()) {
          if (result.isNIL()) {
            result = ast.copy();
          }
          result.set(i, split);
        }
      }
      if (result.isNIL()) {
        return F.NIL;
      }
      // a list of relations is their conjunction, where a relation which became True drops out
      return engine.evaluate(result.isList() ? result.setAtCopy(0, S.And) : result);
    }
    if (!expr.isEqual() && !expr.isAST(S.Unequal, 3)) {
      return F.NIL;
    }
    IExpr difference = engine.evaluate(F.Subtract(expr.first(), expr.second()));
    if (!difference.isAST() || isFreeOfAll(difference, vars) || difference.isPolynomial(vars)) {
      return F.NIL;
    }
    IExpr[] parts = AlgebraUtil.numeratorDenominator((IAST) difference, true, engine);
    IExpr denominator = parts[1];
    // for a unit denominator parts[0] is the uncancelled input
    IExpr numerator = denominator.isOne() ? parts[2] : parts[0];
    if (!numerator.isPolynomial(vars) || !denominator.isPolynomial(vars)) {
      return F.NIL;
    }
    IExpr relation = expr.isEqual() ? F.Equal(numerator, F.C0) : F.Unequal(numerator, F.C0);
    if (!isFreeOfAll(denominator, vars)) {
      relation = F.And(relation, F.Unequal(denominator, F.C0));
    }
    return engine.evaluate(relation);
  }

  /** Test if <code>expr</code> contains none of the <code>vars</code>. */
  private static boolean isFreeOfAll(IExpr expr, IAST vars) {
    return vars.forAll(v -> expr.isFree(v, true));
  }

  /**
   * The leading coefficient of a polynomial equation in <code>variable</code>, if it depends on the
   * other variables or on parameters of the system, e.g. <code>-y^2</code> for
   * <code>x^2-y^2*z==0</code> in <code>z</code>.
   *
   * @return {@link F#NIL} if the equation isn't polynomial in the variable or its leading
   *         coefficient is a number
   */
  private static IExpr symbolicLeadingCoefficient(IExpr equation, IExpr variable, IAST vars,
      EvalEngine engine) {
    if (!equation.isEqual()) {
      return F.NIL;
    }
    IExpr poly = engine.evaluate(F.Subtract(equation.first(), equation.second()));
    if (!poly.isPolynomial(variable)) {
      return F.NIL;
    }
    IExpr degree = engine.evalQuiet(F.Exponent(poly, variable));
    if (!degree.isInteger() || !degree.isPositive()) {
      return F.NIL;
    }
    IExpr coefficient = engine.evalQuiet(F.Coefficient(poly, variable, degree));
    if (coefficient.isNumber() || coefficient.isNumericFunction()) {
      return F.NIL;
    }
    return coefficient;
  }

  /**
   * <code>c!=0</code> for a leading coefficient <code>c</code>, written with its factors:
   * <code>-2*y^2!=0</code> becomes <code>y!=0</code>.
   */
  private static IExpr nonZeroCondition(IExpr coefficient) {
    IAST factors = coefficient.isTimes() ? (IAST) coefficient : F.Times(coefficient);
    IASTAppendable conditions = F.ast(S.And, factors.argSize());
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      if (factor.isNumericFunction()) {
        continue;
      }
      if (factor.isPower() && factor.exponent().isInteger() && factor.exponent().isPositive()) {
        factor = factor.base();
      }
      conditions.append(F.Unequal(factor, F.C0));
    }
    return conditions.isAST0() ? S.True : conditions.oneIdentity1();
  }

  /**
   * The solutions of the system where the leading coefficient <code>c</code> of the equation
   * vanishes: the equation is replaced by <code>c==0</code> and its lower degree remainder.
   */
  private static IAST degenerateBranches(IExpr equation, IExpr variable, IExpr leadingCoefficient,
      IAST equations, int position, IAST constraints, IAST vars, ISymbol domain,
      SolveOptions options, int[] splits, EvalEngine engine) {
    IExpr poly = engine.evaluate(F.Subtract(equation.first(), equation.second()));
    IExpr degree = engine.evalQuiet(F.Exponent(poly, variable));
    IExpr rest = engine.evaluate(
        F.Expand(F.Subtract(poly, F.Times(leadingCoefficient, F.Power(variable, degree)))));
    IExpr lowerEquation = engine.evaluate(F.Equal(rest, F.C0));
    if (lowerEquation.isFalse()) {
      return F.CEmptyList;
    }
    IASTAppendable degenerateEquations = lowerEquation.isTrue() ? equations.removeAtClone(position)
        : equations.setAtCopy(position, lowerEquation).copyAppendable();
    degenerateEquations.append(F.Equal(leadingCoefficient, F.C0));
    return solveSystemRecursive(degenerateEquations, constraints, vars, domain, options, splits,
        engine);
  }

  /** Test if <code>value</code> contains a constant which is not real, like <code>I</code>. */
  private static boolean containsNonRealConstant(IExpr value) {
    return value.has(x -> x.isComplex() || x.isComplexNumeric() //
        || (x.isPower() && x.base().isReal() && x.base().isNegative() && x.exponent().isRational()
            && !x.exponent().isInteger()),
        false);
  }

  /**
   * Append the conditions under which the radicals of <code>value</code> are real:
   * <code>u&gt;=0</code> for every <code>u^(p/q)</code> whose radicand depends on a variable.
   *
   * @return <code>false</code> if one of the conditions is never fulfilled
   */
  private static boolean appendRealityConditions(IExpr value, IASTAppendable constraints,
      EvalEngine engine) {
    Set<IExpr> conditions = new LinkedHashSet<IExpr>();
    collectRadicandConditions(value, conditions);
    for (IExpr condition : conditions) {
      IExpr evaluated = engine.evaluate(condition);
      if (evaluated.isFalse()) {
        return false;
      }
      if (!evaluated.isTrue()) {
        constraints.append(evaluated);
      }
    }
    return true;
  }

  private static void collectRadicandConditions(IExpr expr, Set<IExpr> conditions) {
    if (!expr.isAST()) {
      return;
    }
    if (expr.isPower() && expr.exponent().isRational() && !expr.exponent().isInteger()
        && !expr.base().isNumericFunction()) {
      conditions.add(expr.exponent().isNegative() ? F.Greater(expr.base(), F.C0)
          : F.GreaterEqual(expr.base(), F.C0));
    }
    for (IExpr arg : (IAST) expr) {
      collectRadicandConditions(arg, conditions);
    }
  }

  /**
   * Reduce an inequality in a single variable over the reals, e.g. <code>1-y^2>=0</code> to
   * <code>y>=-1&&y<=1</code>; any other condition is returned unchanged.
   */
  private static IExpr reduceUnivariateCondition(IExpr condition, EvalEngine engine) {
    int headID = condition.headID();
    if (headID != ID.Less && headID != ID.LessEqual && headID != ID.Greater
        && headID != ID.GreaterEqual) {
      return condition;
    }
    IAST variables = new VariablesSet(condition).getVarList();
    if (!variables.isAST1()) {
      return condition;
    }
    IExpr reduced = reduceRecursive(condition, variables.arg1(), S.Reals, null, engine);
    return reduced.isPresent() && reduced.isFree(S.Reduce) ? reduced : condition;
  }

  /**
   * Test if every symbol of the relation is one of the variables of the system, so that it contains
   * no parameters.
   *
   * @param relation the relation to test
   * @param vars the variables of the system
   */
  private static boolean isParameterFree(IExpr relation, IAST vars) {
    IAST variables = new VariablesSet(relation).getVarList();
    for (int i = 1; i < variables.size(); i++) {
      if (!vars.contains(variables.get(i))) {
        return false;
      }
    }
    return true;
  }

  /**
   * Test if the equation is linear in the given variable, so that it determines the variable
   * uniquely.
   *
   * @param equation an {@link S#Equal} relation
   * @param variable the variable to solve for
   * @param engine the evaluation engine
   */
  private static boolean isLinearEquation(IExpr equation, IExpr variable, EvalEngine engine) {
    if (!equation.isAST2()) {
      return false;
    }
    IExpr difference = engine.evaluate(F.Subtract(equation.first(), equation.second()));
    return difference.isPolynomial(variable) && difference.linear(variable) != null;
  }

  /**
   * Refine the relations which contain a parameter <code>C(k)</code> under the side conditions of
   * a root, e.g. <code>C(1) ∈ Integers</code>, and drop the relations which become
   * <code>True</code>. A refined relation is used only if it keeps the head of the relation, so
   * that an equation stays an equation.
   *
   * @return <code>null</code> if a relation becomes <code>False</code>
   */
  private static IASTAppendable refineByParameters(IAST relations, IAST assumptions,
      EvalEngine engine) {
    IASTAppendable result = F.ListAlloc(relations.argSize());
    for (IExpr relation : relations) {
      IExpr refined = relation;
      if (!relation.isFree(x -> x.isAST(S.C, 2), true)) {
        refined = engine.evalQuiet(F.Refine(relation, assumptions.oneIdentity1()));
        if (refined.isFalse()) {
          return null;
        }
        if (refined.isTrue()) {
          continue;
        }
        if (!refined.isFree(S.Refine) || !refined.isAST(relation.head(), 3)) {
          refined = relation;
        }
      }
      result.append(refined);
    }
    return result;
  }

  /**
   * Replace every rational equation by the equation of its numerator, so that a leading coefficient
   * which can vanish is seen: <code>(1+x)*(y+x/y)==0</code> becomes
   * <code>(1+x)*(y^2+x)==0</code>, which holds for <code>x==-1</code> also.
   *
   * @param constraints gets the conditions that the denominators don't vanish
   * @return <code>null</code> if an equation has no solution
   */
  private static IASTAppendable clearDenominators(IASTAppendable equations,
      IASTAppendable constraints, IAST vars, EvalEngine engine) {
    final IASTAppendable result = F.ListAlloc(equations.argSize());
    for (IExpr equation : equations) {
      final IExpr split = splitRationalRelations(equation, vars, engine).orElse(equation);
      if (split.isFalse()) {
        return null;
      }
      final IAST relations = split.isAnd() ? (IAST) split : F.And(split);
      for (IExpr relation : relations) {
        if (relation.isEqual()) {
          result.append(relation);
        } else if (!relation.isTrue() && !constraints.contains(relation)) {
          constraints.append(relation);
        }
      }
    }
    return result;
  }

  /**
   * Substitute every root of one variable into the remaining relations and solve the remaining
   * system in each of the resulting branches.
   *
   * @param roots the branches of the eliminated variable as returned by
   *        {@link #variableBranches(IExpr, IExpr, ISymbol, SolveOptions, EvalEngine)}
   * @param variable the eliminated variable
   * @param equations the equations which are not used for the elimination
   * @param constraints the remaining relations (inequations) of the system
   * @param vars the variables which are not substituted yet
   * @param domain {@link S#Reals} or {@link S#Complexes}
   * @param engine the evaluation engine
   * @return the list of solution branches or {@link F#NIL} if one of the branches leaves a system
   *         which cannot be solved
   */
  private static IAST substituteBranches(IAST roots, IExpr variable, IAST equations,
      IAST constraints, IAST vars, ISymbol domain, SolveOptions options, int[] splits,
      EvalEngine engine) {
    IASTAppendable result = F.ListAlloc(roots.argSize());
    // the dependent form of every emitted branch, in the same order
    List<IExpr> dependentValues = new ArrayList<IExpr>();
    boolean blowsUp = false;
    for (int i = 1; i < roots.size(); i++) {
      IAST root = (IAST) roots.get(i);
      IExpr value = root.arg1();
      if (domain == S.Reals) {
        if (isComplexNonReal(value)) {
          // a non-real root is no solution over the reals
          continue;
        }
        if (containsNonRealConstant(value)) {
          // `-I*y` or `(-1)^(1/3)*(1-y^3)^(1/3)` is real only for some values of the other
          // variables, which this elimination can't describe
          return F.NIL;
        }
      }
      IAST substRule = F.list(F.Rule(variable, value));
      IASTAppendable substEquations = F.ListAlloc(equations.size());
      IASTAppendable substConstraints = F.ListAlloc(constraints.size());
      if (!substituteRelations(equations, substRule, substEquations, substConstraints, engine)
          || !substituteRelations(constraints, substRule, substEquations, substConstraints,
              engine)) {
        // the root contradicts one of the remaining relations
        continue;
      }
      substEquations = clearDenominators(substEquations, substConstraints, vars, engine);
      if (substEquations == null) {
        continue;
      }
      IAST assumptions = root.rest().filter(F.ast(S.And), r -> r.isAST(S.Element, 3));
      if (assumptions.argSize() > 0) {
        // `Cos(2*Pi*C(1))==1` is decided by `C(1) ∈ Integers`
        substEquations = refineByParameters(substEquations, assumptions, engine);
        substConstraints = substEquations == null ? null
            : refineByParameters(substConstraints, assumptions, engine);
        if (substConstraints == null) {
          continue;
        }
      }
      if (domain == S.Reals && !appendRealityConditions(value, substConstraints, engine)) {
        // the root is never real
        continue;
      }

      IAST solved = solveSystemRecursive(substEquations, substConstraints, vars, domain, options,
          splits, engine);
      if (solved.isNIL()) {
        return F.NIL;
      }
      for (int j = 1; j < solved.size(); j++) {
        IAST subBranch = (IAST) solved.get(j);
        // the values of the remaining variables are back substituted into this root
        IAST backSubstitution = equalityRules(subBranch);
        IExpr rootValue = value;
        if (!backSubstitution.isAST0()) {
          IExpr substituted = engine.evaluate(F.subst(value, backSubstitution));
          // the substitution stacks the fractions of the eliminated variables
          substituted = S.Together.of(engine, substituted);
          blowsUp = blowsUp || duplicatesInertRoot(value, substituted);
          rootValue = substituted;
        }
        if (domain == S.Complexes) {
          rootValue = expandedLinearForm(rootValue, engine);
        }
        IASTAppendable branch = F.ListAlloc(subBranch.argSize() + root.argSize() + 1);
        branch.append(F.Equal(variable, rootValue));
        branch.appendArgs(subBranch);
        // the side conditions of the root, e.g. `C(1) ∈ Integers`
        for (int k = 2; k < root.size(); k++) {
          branch.append(root.get(k));
        }
        result.append(branch);
        dependentValues.add(value);
      }
    }

    if (blowsUp && !options.isBacksubstitution()) {
      // one decision for the whole elimination: giving the variable explicitly in one branch of a
      // result and through another variable in the next one would be inconsistent
      for (int i = 1; i < result.size(); i++) {
        ((IASTMutable) result.get(i)).set(1, F.Equal(variable, dependentValues.get(i - 1)));
      }
    }
    return result;
  }

  /**
   * The expanded form of a value which is linear in its variables with rational coefficients:
   * <code>1/3*(-2+x)</code> becomes <code>-2/3+x/3</code> and <code>10-2*(-1+a)-a</code> becomes
   * <code>12-3*a</code>; any other value is returned unchanged.
   */
  private static IExpr expandedLinearForm(IExpr value, EvalEngine engine) {
    if (!value.isPlus() && !value.isTimes()) {
      return value;
    }
    IExpr expanded = engine.evaluate(F.Expand(value));
    IAST terms = expanded.isPlus() ? (IAST) expanded : F.list(expanded);
    boolean hasVariable = false;
    for (IExpr term : terms) {
      if (term.isRational()) {
        continue;
      }
      IExpr variable = term.isTimes() && term.isAST2() && term.first().isRational() ? term.second()
          : term;
      if (!variable.isSymbol() || !variable.isVariable()) {
        return value;
      }
      hasVariable = true;
    }
    return hasVariable ? expanded : value;
  }

  /**
   * Test whether substituting the values of the remaining variables into <code>value</code> pulls
   * an inert {@link S#Root} object into it, so that the {@link S#Backsubstitution} default keeps
   * the dependent form instead.
   *
   * <p>
   * Substituting the value of another variable usually shortens the result - <code>1-y</code> with
   * <code>y==-1</code> becomes <code>2</code> - and then the explicit form is the better answer. A
   * {@link S#Root} object is the case where it doesn't: it has no closed form to collapse into, so
   * substituting only duplicates it into every variable which refers to it, and <code>x==1+y</code>
   * is easier to read than <code>x==1+Root(-1-#1+#1^5&amp;,1,0)</code>.
   *
   * @param value the value of the variable, still referring to the other variables
   * @param substituted the same value after the other variables were substituted
   */
  private static boolean duplicatesInertRoot(IExpr value, IExpr substituted) {
    return !substituted.isFree(S.Root) && value.isFree(S.Root);
  }

  /**
   * Substitute <code>substRule</code> into every relation of <code>relations</code> and sort the
   * evaluated results into <code>equations</code> and <code>constraints</code>. Relations which
   * evaluate to {@link S#True} are dropped.
   *
   * @return <code>false</code> if one of the relations evaluates to {@link S#False}
   */
  private static boolean substituteRelations(IAST relations, IAST substRule,
      IASTAppendable equations, IASTAppendable constraints, EvalEngine engine) {
    for (int i = 1; i < relations.size(); i++) {
      IExpr relation = engine.evaluate(F.subst(relations.get(i), substRule));
      if (relation.isFalse()) {
        return false;
      }
      if (relation.isTrue()) {
        continue;
      }
      if (relation.isEqual()) {
        equations.append(relation);
      } else {
        constraints.append(relation);
      }
    }
    return true;
  }

  /**
   * Determine all values of <code>variable</code> which solve the given equation. {@link S#Roots}
   * covers the polynomial equations; everything else is delegated to the univariate reduction of
   * {@code Reduce} itself, which also solves periodic equations like <code>Sin(x)==0</code>.
   *
   * @param equation the equation to solve
   * @param variable the variable to solve for
   * @param domain {@link S#Reals} or {@link S#Complexes}
   * @param engine the evaluation engine
   * @return a list of <code>{value, sideCondition...}</code> entries or {@link F#NIL} if the
   *         equation cannot be solved for <code>variable</code>
   */
  private static IAST variableBranches(IExpr equation, IExpr variable, ISymbol domain,
      SolveOptions options, EvalEngine engine) {
    if (domain == S.Reals && equation.isEqual()) {
      final IExpr polynomial =
          engine.evaluate(F.Expand(F.Subtract(equation.first(), equation.second())));
      final IAST realRoots = realRootsWithoutFactoring(polynomial, variable, engine);
      if (realRoots.isPresent()) {
        return realRoots.map(root -> F.list(root), 1);
      }
    }
    IExpr roots = rootsOf(equation, variable, options, engine);
    if (roots.isPresent() && roots.isFree(S.Roots)) {
      IAST branches = branchesFromSolvedForm(roots, variable, F.CEmptyList);
      if (branches.isPresent()) {
        return branches;
      }
    }

    // `Roots` only handles polynomial equations - the univariate reduction of `Reduce` also solves
    // e.g. periodic equations. A single variable never reaches the multivariate reduction again.
    IExpr reduced = reduceRecursive(equation, variable, domain, options, engine);
    if (reduced.isFree(S.Reduce)) {
      IExpr solvedForm = reduced;
      IAST sideConditions = F.CEmptyList;
      if (reduced.isAnd()) {
        // split `C(1) ∈ Integers && (x==... || x==...)` into its side conditions and the roots
        IAST and = (IAST) reduced;
        IASTAppendable conditions = F.ListAlloc(and.size());
        IASTAppendable rest = F.ListAlloc(and.size());
        for (int i = 1; i < and.size(); i++) {
          if (and.get(i).isFree(variable, true)) {
            conditions.append(and.get(i));
          } else {
            rest.append(and.get(i));
          }
        }
        if (!rest.isAST1()) {
          return F.NIL;
        }
        solvedForm = rest.arg1();
        sideConditions = conditions;
      }
      IAST branches = branchesFromSolvedForm(solvedForm, variable, sideConditions);
      if (branches.isPresent()) {
        return branches;
      }
    }
    return F.NIL;
  }

  /**
   * Convert a solved form <code>variable==value</code> or
   * <code>variable==value1||variable==value2||...</code> into a list of
   * <code>{value, sideCondition...}</code> entries.
   *
   * @return {@link F#NIL} if the expression isn't a disjunction of <code>variable==value</code>
   *         equations
   */
  private static IAST branchesFromSolvedForm(IExpr solvedForm, IExpr variable,
      IAST sideConditions) {
    IAST disjuncts = solvedForm.isOr() ? (IAST) solvedForm : F.list(solvedForm);
    IASTAppendable branches = F.ListAlloc(disjuncts.argSize());
    for (int i = 1; i < disjuncts.size(); i++) {
      IExpr disjunct = disjuncts.get(i);
      if (!disjunct.isEqual() || !disjunct.first().equals(variable)
          || !disjunct.second().isFree(variable, true)) {
        return F.NIL;
      }
      IASTAppendable branch = F.ListAlloc(sideConditions.argSize() + 1);
      branch.append(disjunct.second());
      branch.appendArgs(sideConditions);
      branches.append(branch);
    }
    return branches;
  }

  /**
   * Collect the <code>variable == value</code> relations of a solution branch as
   * <code>variable -&gt; value</code> rules, so that they can be substituted back into the value of
   * an earlier eliminated variable.
   */
  private static IAST equalityRules(IAST branch) {
    IASTAppendable rules = F.ListAlloc(branch.size());
    for (int i = 1; i < branch.size(); i++) {
      IExpr relation = branch.get(i);
      if (relation.isEqual() && relation.first().isSymbol()) {
        rules.append(F.Rule(relation.first(), relation.second()));
      }
    }
    return rules;
  }

  /**
   * Convert a solution branch into an {@link S#And} expression. Domain conditions like
   * <code>C(1) ∈ Integers</code> are listed first, then the conditions on the parameters of the
   * system, which are premises of the solution, then the relations of the requested variables in
   * the order of the variables; relations between several variables come last.
   *
   * @param branch the relations of one solution branch
   * @param vars the variables of the reduction
   */
  private static IAST sortByVariables(IAST branch, IAST vars) {
    IASTAppendable andResult = F.ast(S.And, branch.argSize());
    boolean[] appended = new boolean[branch.size()];
    for (int i = 1; i < branch.size(); i++) {
      IExpr relation = branch.get(i);
      if (!relation.isComparatorFunction()) {
        appended[i] = true;
        andResult.append(relation);
      }
    }
    for (int i = 1; i < branch.size(); i++) {
      if (!appended[i] && isFreeOfAll(branch.get(i), vars)) {
        appended[i] = true;
        andResult.append(branch.get(i));
      }
    }
    for (int v = 1; v < vars.size(); v++) {
      for (int i = 1; i < branch.size(); i++) {
        if (!appended[i] && branch.get(i).first().equals(vars.get(v))) {
          appended[i] = true;
          andResult.append(branch.get(i));
        }
      }
    }
    for (int i = 1; i < branch.size(); i++) {
      if (!appended[i]) {
        andResult.append(branch.get(i));
      }
    }
    return andResult;
  }

  /**
   * Test if the given expression is already in the reduced form <code>variable OP value</code> (or
   * a boolean {@link S#And}/{@link S#Or} combination of such relations), where
   * <code>variable</code> is one of <code>vars</code> and <code>value</code> is free of all
   * <code>vars</code>.
   *
   * @param expr the expression to test
   * @param vars the variables of the reduction
   */
  private static boolean isSolvedRelation(IExpr expr, IAST vars) {
    if (expr.isAnd() || expr.isOr()) {
      IAST booleanAST = (IAST) expr;
      for (int i = 1; i < booleanAST.size(); i++) {
        if (!isSolvedRelation(booleanAST.get(i), vars)) {
          return false;
        }
      }
      return true;
    }
    if (expr.isAST2() && expr.isComparatorFunction()) {
      return vars.contains(expr.first()) && expr.second().isFree(x -> vars.contains(x), true);
    }
    return false;
  }

  /**
   * Replace the relations which {@link #provedSign(IAST, IExpr, SolveOptions, EvalEngine)} decides
   * by <code>True</code> or <code>False</code>.
   *
   * @return {@link F#NIL} if there is none
   */
  @AllowNIL
  private static IExpr withProvedSigns(IExpr expr, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    final IAST relations = expr.isAnd() || expr.isOr() ? (IAST) expr : F.Or(expr);
    final IASTMutable replaced = relations.copy();
    boolean evaled = false;
    for (int i = 1; i < relations.size(); i++) {
      final IExpr relation = relations.get(i);
      IExpr decided = F.NIL;
      if (relation.isAnd() || relation.isOr()) {
        decided = withProvedSigns(relation, variable, options, engine);
      } else if (relation.isAST2() && relation.isComparatorFunction()) {
        final int sign = provedSign((IAST) relation, variable, options, engine);
        if (sign != 0) {
          decided = F.binaryAST2(relation.head(), F.ZZ(sign), F.C0);
        }
      }
      if (decided.isPresent()) {
        replaced.set(i, decided);
        evaled = true;
      }
    }
    return evaled ? engine.evaluate(replaced) : F.NIL;
  }

  /**
   * The sign of the difference of both sides of a relation with an exponential function, if it is
   * the same for every real value of the variable. The bounds are <code>E^u &gt; 0</code> and
   * <code>E^u &gt;= 1+u</code>, which shows that <code>E^x^2-2*x+6</code> is positive, because
   * <code>x^2-2*x+7</code> is.
   *
   * @return <code>0</code> if there is no such sign or it isn't found
   */
  private static int provedSign(IAST relation, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    final IExpr f =
        engine.evaluate(F.Expand(F.Subtract(relation.arg1(), relation.arg2())));
    if (!f.isPlus() || new VariablesSet(f).size() != 1 || f.isFree(
        x -> x.isPower() && x.base().isFree(variable, true) && !x.exponent().isFree(variable, true),
        false)) {
      return 0;
    }
    for (int i = 0; i < 4; i++) {
      final int sign = i < 2 ? 1 : -1;
      final boolean positivePower = i % 2 == 0;
      final IASTAppendable bound = F.PlusAlloc(((IAST) f).argSize());
      for (IExpr term : (IAST) f) {
        final IExpr lower =
            lowerBound(engine.evaluate(F.Times(F.ZZ(sign), term)), variable, positivePower, engine);
        if (lower.isPresent()) {
          bound.append(lower);
        }
      }
      if (bound.argSize() < ((IAST) f).argSize()) {
        continue;
      }
      final IExpr polynomial = engine.evaluate(F.Expand(bound));
      if (polynomial.isFree(variable, true)) {
        if (polynomial.isPositiveResult() || (positivePower && polynomial.isZero())) {
          return sign;
        }
        continue;
      }
      final IExpr notPositive = positivePower //
          ? F.Less(polynomial, F.C0)
          : F.LessEqual(polynomial, F.C0);
      if (reduceRecursive(notPositive, variable, S.Reals, options, engine).isFalse()) {
        return sign;
      }
    }
    return 0;
  }

  /**
   * <code>term</code> if it is a polynomial, or <code>0</code> or <code>a*(1+u*Log(b))</code> for
   * <code>a*b^u</code> with positive numbers <code>a</code> and <code>b</code>.
   */
  @AllowNIL
  private static IExpr lowerBound(IExpr term, IExpr variable, boolean positivePower,
      EvalEngine engine) {
    if (term.isPolynomial(variable)) {
      return term;
    }
    final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    final IASTAppendable numbers = F.TimesAlloc(factors.argSize());
    IExpr power = F.NIL;
    for (IExpr factor : factors) {
      if (factor.isFree(variable, true)) {
        numbers.append(factor);
      } else if (power.isNIL() && factor.isPower()) {
        power = factor;
      } else {
        return F.NIL;
      }
    }
    final IExpr number = engine.evaluate(numbers.oneIdentity1());
    if (power.isNIL() || !number.isPositiveResult() || !power.base().isPositiveResult()
        || !power.exponent().isPolynomial(variable)
        || !power.exponent().isFree(x -> x.isNumber() && !x.isReal(), true)) {
      return F.NIL;
    }
    return positivePower ? F.C0
        : F.Times(number, F.Plus(F.C1, F.Times(power.exponent(), F.Log(power.base()))));
  }

  /**
   * Reduce a relation with one <code>Floor(u)</code> or <code>Ceiling(u)</code> and the variable
   * also outside of it, see {@link FloorRelation}.
   */
  @AllowNIL
  private static IExpr reduceFloorRelation(IExpr expr, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    final IExpr intervals = FloorRelation.reduce(expr, variable, (condition, k) -> {
      final IExpr values = reduceRecursive(condition, k, S.Integers, options, engine);
      return values.isFree(S.Reduce) ? values : F.NIL;
    }, condition -> {
      final IExpr reduced = reduceRecursive(condition, variable, S.Reals, options, engine);
      return reduced.isFree(S.Reduce) && isSolvedFor(reduced, F.list(variable)) ? reduced : F.NIL;
    }, engine);
    if (!intervals.isOr()) {
      return intervals;
    }
    // the intervals of consecutive integers are joined
    final IExpr joined = reduceRecursive(intervals, variable, S.Reals, options, engine);
    return joined.isPresent() && joined.isFree(S.Reduce) ? joined : intervals;
  }

  /**
   * The sign of a univariate polynomial with rational coefficients on the real line, by the real
   * roots of its square free factors.
   *
   * @return <code>2</code> or <code>-2</code> if the polynomial is positive or negative
   *         everywhere, <code>1</code> or <code>-1</code> if it is zero at some points only and
   *         positive or negative elsewhere, <code>0</code> if it takes both signs, and
   *         {@link Integer#MIN_VALUE} if the coefficients aren't rational
   */
  private static int definiteSign(IExpr f, IExpr variable, EvalEngine engine) {
    if (!f.isFree(t -> t.isNumber() && !t.isRational(), false)) {
      return Integer.MIN_VALUE;
    }
    final IExpr factors = engine.evaluate(F.FactorSquareFreeList(f));
    if (!factors.isListOfLists()) {
      return Integer.MIN_VALUE;
    }
    boolean hasRoot = false;
    for (IExpr factor : (IAST) factors) {
      final IExpr base = factor.first();
      if (base.isRational()) {
        continue;
      }
      final IExpr roots =
          factor.isList2() ? engine.evaluate(F.binaryAST2(S.CountRoots, base, variable)) : F.NIL;
      if (!roots.isInteger()) {
        return Integer.MIN_VALUE;
      }
      if (roots.isPositive()) {
        if (((IInteger) factor.second()).isOdd()) {
          return 0;
        }
        hasRoot = true;
      }
    }
    // the sign of the leading coefficient is the sign far away from all the roots
    final IExpr leading =
        engine.evaluate(F.Coefficient(f, variable, F.Exponent(f, variable)));
    if (!leading.isRational() || leading.isZero()) {
      return Integer.MIN_VALUE;
    }
    return leading.isPositive() ? (hasRoot ? 1 : 2) : (hasRoot ? -1 : -2);
  }

  /** The inequality <code>f OP 0</code> for the {@link #definiteSign} of <code>f</code>. */
  private static @AllowNIL IExpr decideByDefiniteSign(int headID, int sign, IExpr variable) {
    if (sign == 0) {
      return F.NIL;
    }
    // reflect f < 0 and f <= 0 to -f > 0 and -f >= 0
    final boolean strict = headID == ID.Greater || headID == ID.Less;
    final int s = headID == ID.Less || headID == ID.LessEqual ? -sign : sign;
    if (s == 2 || s == 1 && !strict) {
      return F.Element(variable, S.Reals);
    }
    if (s == -2 || s == -1 && strict) {
      return S.False;
    }
    // everywhere except for the roots, or at the roots only
    return F.NIL;
  }

  /**
   * Try to globally decide a single univariate inequality <code>lhs OP rhs</code> in
   * <code>variable</code> over the reals using the symbolic optimizers
   * {@link S#Minimize}/{@link S#Maximize}. For example <code>x^2 + 1 &gt; 0</code> holds for every
   * real <code>x</code> (because <code>Minimize(x^2+1) == 1 &gt; 0</code>), so the solution set is
   * <code>Element(x, Reals)</code>.
   *
   * <p>
   * To avoid deep mutual recursion (the optimizers internally call {@code Solve}, which can call
   * {@code Reduce} again) the delegation only happens at optimizer reentrancy depth <code>0</code>,
   * guarded by {@link EvalEngine#incOptimizeExpressionDepth()}.
   *
   * @param arg1 the first argument of {@code Reduce}
   * @param variable the (single) variable
   * @param engine the evaluation engine
   * @return an <code>Element(variable, Reals)</code> AST if the inequality holds for every real
   *         value, {@link S#False} if it holds for no value, {@link F#NIL} otherwise
   */
  private static IExpr decideInequalityByExtrema(IExpr arg1, IExpr variable, EvalEngine engine) {
    if (engine.getOptimizeExpressionDepth() != 0) {
      return F.NIL;
    }
    int headID = arg1.headID();
    if (headID != ID.Less && headID != ID.LessEqual && headID != ID.Greater
        && headID != ID.GreaterEqual) {
      return F.NIL;
    }
    IAST comparator = (IAST) arg1;
    if (comparator.argSize() != 2) {
      return F.NIL;
    }
    IExpr f = engine.evaluate(F.Subtract(comparator.arg1(), comparator.arg2()));
    if (f.isFree(variable)) {
      return F.NIL;
    }
    if (!f.isPolynomial(variable)) {
      if (isRationalFunction(f, variable, engine)) {
        // The range of a rational function is derived from its local extrema, which ignore its
        // poles and its limits at +/-Infinity. The exact sign analysis decides it instead.
        return F.NIL;
      }
      // the optimizers only handle polynomials; the range of the function decides the rest
      return decideInequalityByRange(headID, f, variable, engine);
    }
    final int sign = definiteSign(f, variable, engine);
    if (sign != Integer.MIN_VALUE) {
      return decideByDefiniteSign(headID, sign, variable);
    }

    final boolean quietMode = engine.isQuietMode();
    engine.setQuietMode(true);
    engine.incOptimizeExpressionDepth();
    try {
      IExpr minValue = extremumValue(S.Minimize.of(engine, f, variable));
      IExpr maxValue = extremumValue(S.Maximize.of(engine, f, variable));
      switch (headID) {
        case ID.Greater: // f > 0
          if (minValue.isPresent() && minValue.isPositiveResult()) {
            return F.Element(variable, S.Reals);
          }
          if (maxValue.isPresent() && maxValue.isNegativeResult()) {
            return S.False;
          }
          break;
        case ID.GreaterEqual: // f >= 0
          // the sign of -a isn't known
          if (minValue.isPresent() && minValue.isNonNegativeResult()) {
            return F.Element(variable, S.Reals);
          }
          if (maxValue.isPresent() && maxValue.isNegativeResult()) {
            return S.False;
          }
          break;
        case ID.Less: // f < 0
          if (maxValue.isPresent() && maxValue.isNegativeResult()) {
            return F.Element(variable, S.Reals);
          }
          if (minValue.isPresent() && minValue.isPositiveResult()) {
            return S.False;
          }
          break;
        case ID.LessEqual: // f <= 0
          if (maxValue.isPresent()
              && engine.evaluate(F.Negate(maxValue)).isNonNegativeResult()) {
            return F.Element(variable, S.Reals);
          }
          if (minValue.isPresent() && minValue.isPositiveResult()) {
            return S.False;
          }
          break;
        default:
          break;
      }
    } finally {
      engine.decOptimizeExpressionDepth();
      engine.setQuietMode(quietMode);
    }
    return F.NIL;
  }

  /** The time to find the range of a function which may decide an inequality. */
  private static final long FUNCTION_RANGE_MILLIS = 2000L;

  /**
   * Try to decide a univariate inequality <code>f REL 0</code> whose left-hand side isn't a
   * polynomial from the range of values which <code>f</code> attains, e.g.
   * <code>Sin(x)&lt;=1</code> holds for every real <code>x</code> because the range of
   * <code>Sin</code> is <code>[-1,1]</code>.
   *
   * <p>
   * The refutation is sound for every function: if no attained value fulfills the relation, no
   * argument does. The universal direction additionally needs a function which is defined for every
   * real argument - <code>1/x^2&gt;0</code> holds for every value the function attains, but not at
   * <code>x==0</code>.
   *
   * @param headID the {@link ID} of the relation
   * @param f the left-hand side of <code>f REL 0</code>
   * @param variable the (single) variable
   * @param engine the evaluation engine
   * @return {@code Element(variable, Reals)}, {@link S#False}, or {@link F#NIL} if the range
   *         doesn't decide the relation
   */
  @AllowNIL
  private static IExpr decideInequalityByRange(int headID, IExpr f, IExpr variable,
      EvalEngine engine) {
    if (new VariablesSet(f).size() != 1) {
      return F.NIL;
    }
    if (!isDecidableByRange(headID, f, variable, engine)) {
      return F.NIL;
    }
    ISymbol rangeVariable = F.Dummy("range");
    IExpr range = TimeLimits.evaluateOrNil(F.FunctionRange(f, variable, rangeVariable),
        FUNCTION_RANGE_MILLIS);
    if (range.isNIL() || !range.isFree(S.FunctionRange, true)) {
      return F.NIL;
    }
    IAST rangeIntervals = solvedFormToIntervals(range, rangeVariable);
    if (rangeIntervals.isNIL() || rangeIntervals.isAST0()) {
      return F.NIL;
    }
    IAST relationIntervals = IntervalDataSym.relationToIntervalSet(headID, F.C0);
    if (relationIntervals.isNIL()) {
      return F.NIL;
    }
    // strict: a bound which can't be compared with 0 must not be kept, or the intersection looks
    // like the whole range
    IAST intersection =
        IntervalDataSym.intersection(rangeIntervals, relationIntervals, engine, true);
    if (intersection.isNIL()) {
      return F.NIL;
    }
    if (intersection.isAST0()) {
      // No attained value fulfills the relation. The range is only trustworthy if the function has
      // no poles: `FunctionRange` is built from local extrema, which don't see the values of
      // `E^x/(x^2-1)` beyond its poles.
      return hasPole(f, variable) ? F.NIL : S.False;
    }
    if (intersection.equals(rangeIntervals) && isTotalRealFunction(f, variable)) {
      // every attained value fulfills the relation, and every real argument is attained
      return F.Element(variable, S.Reals);
    }
    return F.NIL;
  }

  /** Where {@link #isDecidableByRange} looks at the sign of a function. */
  private static final double[] SIGN_SAMPLES = {0.41, -0.37, 1.3, -1.1, 3.7, -2.9, 12.3, -11.9};

  /** The smallest absolute value which is no rounding error of a sample. */
  private static final double MIN_SIGN_SAMPLE = 1.0e-6;

  /**
   * Whether the range of values can decide <code>f REL 0</code> at all. The range takes long to
   * find, and nothing follows from it if the relation holds for one argument and not for another
   * one, or if <code>f</code> has a pole and isn't defined for every real argument.
   */
  private static boolean isDecidableByRange(int headID, IExpr f, IExpr variable,
      EvalEngine engine) {
    boolean mayBeFalse = !hasPole(f, variable);
    boolean mayBeTrue = isTotalRealFunction(f, variable);
    for (double x : SIGN_SAMPLES) {
      if (!mayBeFalse && !mayBeTrue) {
        return false;
      }
      final Complex value = engine.evalQuiet(F.N(F.subst(f, variable, F.num(x)))).evalfcNaN();
      if (value.isFinite() && F.isZero(value.getImaginary())
          && Math.abs(value.getReal()) > MIN_SIGN_SAMPLE) {
        final boolean holds =
            (headID == ID.Greater || headID == ID.GreaterEqual) == (value.getReal() > 0.0);
        if (holds) {
          mayBeFalse = false;
        } else {
          mayBeTrue = false;
        }
      }
    }
    return mayBeFalse || mayBeTrue;
  }

  /**
   * Whether a root of the variable doesn't cancel in <code>f</code>, which then is no rational
   * function. A rational function keeps its value if a root <code>u^(1/q)</code> is replaced by
   * another one of the <code>q</code> roots of <code>u</code> in all places:
   * <code>(x^(3/2)+x+Sqrt(x)+1)/(1+Sqrt(x))</code> is <code>1+x</code> with
   * <code>-Sqrt(x)</code>, too. This is tested at one point, which is much faster than
   * {@link AlgebraUtil#numeratorDenominator(IAST, boolean, EvalEngine)} with nested roots.
   *
   * @return <code>false</code> also if it isn't known
   */
  private static boolean dependsOnRootOf(IExpr f, IExpr variable, EvalEngine engine) {
    final IExpr[] radicand = {F.NIL};
    // a root which isn't nested
    f.has(x -> {
      if (x.isPower() && x.exponent().isFraction() && !x.base().isFree(variable, true)
          && isRationalFunctionOf(x.base(), variable)) {
        radicand[0] = x.base();
        return true;
      }
      return false;
    }, true);
    if (radicand[0].isNIL()) {
      return false;
    }
    // u^(p/q) changes by the factor exp(2*Pi*I*p/q)
    final IExpr conjugated = F.subst(f,
        x -> x.isPower() && x.exponent().isFraction() && x.base().equals(radicand[0])
            ? F.Times(F.Exp(F.Times(F.C2, S.Pi, F.CI, x.exponent())), x)
            : F.NIL);
    final INum point = F.num(0.7390851332);
    final Complex value = engine.evalQuiet(F.N(F.subst(f, variable, point))).evalfcNaN();
    final Complex other = engine.evalQuiet(F.N(F.subst(conjugated, variable, point))).evalfcNaN();
    return value.isFinite() && other.isFinite()
        && value.subtract(other).norm() > 1.0e-6 * Math.max(1.0, value.norm());
  }

  /**
   * Test whether <code>f</code> is a quotient of two polynomials in <code>variable</code>.
   */
  private static boolean isRationalFunction(IExpr f, IExpr variable, EvalEngine engine) {
    if (!f.isAST() || dependsOnRootOf(f, variable, engine)) {
      return false;
    }
    IExpr[] parts = AlgebraUtil.numeratorDenominator((IAST) f, true, engine);
    IExpr numerator = parts[1].isOne() ? parts[2] : parts[0];
    return numerator.isPolynomial(variable) && parts[1].isPolynomial(variable);
  }

  /**
   * Test whether the expression may have a pole for a real value of the variable: it contains a
   * power with a negative exponent or a function like <code>Tan</code>, <code>Log</code> whose
   * argument depends on the variable. Only functions which are known to be finite for every finite
   * argument are accepted.
   */
  static boolean hasPole(IExpr expr, IExpr variable) {
    if (expr.isFree(variable, true) || !expr.isAST()) {
      return false;
    }
    IAST ast = (IAST) expr;
    if (ast.isPower()) {
      IExpr base = ast.base();
      IExpr exponent = ast.exponent();
      if (!exponent.isFree(variable, true)) {
        // `b^u` is finite for a positive constant base `b`
        return !(base.isFree(variable, true) && base.isPositiveResult())
            || hasPole(exponent, variable);
      }
      if (!exponent.isRealResult()) {
        return true;
      }
      if (exponent.isNegativeResult() && !hasNoRealRoot(base, variable)) {
        return true;
      }
      return hasPole(base, variable);
    }
    switch (ast.headID()) {
      case ID.Plus:
      case ID.Times:
      case ID.Abs:
      case ID.ArcSinh:
      case ID.ArcTan:
      case ID.ArcSin:
      case ID.ArcCos:
      case ID.Cos:
      case ID.Cosh:
      case ID.Erf:
      case ID.Exp:
      case ID.Max:
      case ID.Min:
      case ID.Sign:
      case ID.Sin:
      case ID.Sinh:
      case ID.Sqrt:
      case ID.Surd:
      case ID.Tanh:
      case ID.UnitStep:
        break;
      default:
        return true;
    }
    for (int i = 1; i < ast.size(); i++) {
      if (hasPole(ast.get(i), variable)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test whether the expression is built only from functions which are defined and real valued for
   * every real value of the variable, so that its range describes its values on all of
   * <code>Reals</code>.
   *
   * @param expr the expression to test
   * @param variable the variable of the reduction
   */
  /**
   * Test whether <code>polynomial</code> is a polynomial with rational coefficients in
   * <code>variable</code> without a real root, e.g. <code>x^2+1</code>.
   */
  private static boolean hasNoRealRoot(IExpr polynomial, IExpr variable) {
    if (!polynomial.isPolynomial(variable)) {
      return false;
    }
    @SuppressWarnings("unchecked")
    edu.jas.poly.GenPolynomial<edu.jas.arith.BigRational>[] jas = new edu.jas.poly.GenPolynomial[1];
    java.util.List<?> roots = CountRoots.realRoots(polynomial, variable, jas);
    return roots != null && roots.isEmpty();
  }

  static boolean isTotalRealFunction(IExpr expr, IExpr variable) {
    if (expr.equals(variable)) {
      return true;
    }
    if (expr.isFree(variable, true)) {
      return expr.isRealResult();
    }
    if (!expr.isAST()) {
      return false;
    }
    IAST ast = (IAST) expr;
    if (ast.isPower()) {
      IExpr base = ast.base();
      IExpr exponent = ast.exponent();
      if (exponent.isFree(variable, true)) {
        // `u^n` is defined everywhere for a non negative integer `n`
        return exponent.isInteger() && !exponent.isNegativeResult()
            && isTotalRealFunction(base, variable);
      }
      if (base.isFree(variable, true)) {
        // `b^u` is defined everywhere for a positive base `b`
        return base.isPositiveResult() && isTotalRealFunction(exponent, variable);
      }
      return false;
    }
    switch (ast.headID()) {
      case ID.Plus:
      case ID.Times:
      case ID.Abs:
      case ID.ArcSinh:
      case ID.ArcTan:
      case ID.Cos:
      case ID.Cosh:
      case ID.Erf:
      case ID.Exp:
      case ID.Max:
      case ID.Min:
      case ID.Sign:
      case ID.Sin:
      case ID.Sinh:
      case ID.Tanh:
      case ID.UnitStep:
        break;
      default:
        return false;
    }
    for (int i = 1; i < ast.size(); i++) {
      if (!isTotalRealFunction(ast.get(i), variable)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Reduce a single univariate relation <code>lhs OP rhs</code> over the {@link S#Reals} into the
   * set of real values which fulfill it, represented as an {@link S#IntervalData} set.
   *
   * <p>
   * The sign of a real rational function <code>f = (lhs-rhs)</code> can only change at its real
   * roots and at its poles, so the real line is split there and the sign of <code>f</code> is
   * sampled in each open region. The regions which fulfill the relation are merged into a maximal
   * interval set; a root is part of the solution for the non-strict relations and for
   * {@link S#Equal}, a pole never is (<code>f</code> isn't even defined there).
   *
   * @param relation a binary relation ({@link S#Equal}, {@link S#Unequal}, {@link S#Less},
   *        {@link S#LessEqual}, {@link S#Greater}, {@link S#GreaterEqual})
   * @param variable the (single) variable
   * @param options the options of this {@code Reduce} call
   * @param engine the evaluation engine
   * @return the {@link S#IntervalData} set of the solutions (possibly empty), or {@link F#NIL} if
   *         the relation isn't a rational one in <code>variable</code> or its roots couldn't be
   *         determined numerically
   */
  /** The intervals with machine numbers as end points, for a relation of inexact numbers. */
  private static IAST numericEndPoints(IAST intervalData, EvalEngine engine) {
    IASTMutable result = intervalData.copy();
    for (int i = 1; i < result.size(); i++) {
      if (result.get(i).isList() && result.get(i).size() == 5) {
        IASTMutable interval = ((IAST) result.get(i)).copy();
        for (int j : new int[] {1, 4}) {
          IExpr endPoint = interval.get(j);
          if (!endPoint.isInfinity() && !endPoint.isNegativeInfinity()) {
            interval.set(j, engine.evalN(endPoint));
          }
        }
        result.set(i, interval);
      }
    }
    return result;
  }

  private static IAST realAtomToIntervals(IExpr relation, IExpr variable, SolveOptions options,
      EvalEngine engine) {
    final int headID = relation.headID();
    switch (headID) {
      case ID.Equal:
      case ID.Unequal:
      case ID.Less:
      case ID.LessEqual:
      case ID.Greater:
      case ID.GreaterEqual:
        break;
      default:
        return F.NIL;
    }
    IAST comparator = (IAST) relation;
    if (comparator.argSize() != 2) {
      return F.NIL;
    }

    // rewrite `lhs OP rhs` as `f OP 0` with f = lhs - rhs
    IExpr f = engine.evaluate(F.ExpandAll(F.Subtract(comparator.arg1(), comparator.arg2())));
    if (f.isFree(variable)) {
      // the variable cancels between the sides, e.g. `x >= x+1` is `-1 >= 0`
      IExpr decided = engine.evaluate(F.binaryAST2(relation.head(), f, F.C0));
      if (decided.isTrue()) {
        return IntervalDataSym.reals();
      }
      if (decided.isFalse()) {
        return F.IntervalData();
      }
      return F.NIL;
    }
    // the sign analysis samples the function numerically, so it must not contain parameters
    if (new VariablesSet(f).size() != 1) {
      return F.NIL;
    }

    if (!f.isPolynomial(variable) && !f.isFree(t -> t.isInexactNumber(), true)) {
      // An inexact quotient does not cancel: its expanded denominators differ by rounding
      // errors, and the sign is sampled where a common factor of numerator and denominator is
      // zero. The rational form is reduced, and its end points are given back as numbers.
      IExpr rationalized = AbstractFractionSym.rationalize(f, false);
      if (rationalized.isNIL() || !rationalized.isFree(t -> t.isInexactNumber(), true)) {
        return F.NIL;
      }
      IAST exact = realAtomToIntervals(F.binaryAST2(relation.head(), rationalized, F.C0),
          variable, options, engine);
      return exact.isPresent() ? numericEndPoints(exact, engine) : F.NIL;
    }

    IExpr numerator = f;
    IExpr denominator = F.C1;
    if (!f.isPolynomial(variable)) {
      if (!f.isAST() || dependsOnRootOf(f, variable, engine)) {
        return F.NIL;
      }
      IExpr[] parts = AlgebraUtil.numeratorDenominator((IAST) f, true, engine);
      denominator = parts[1];
      // for a unit denominator `parts[0]` is the original expression, `parts[2]` the cancelled one
      numerator = denominator.isOne() ? parts[2] : parts[0];
      if (!numerator.isPolynomial(variable) || !denominator.isPolynomial(variable)) {
        return F.NIL;
      }
    }
    // Common factors of numerator and denominator are cancelled first, e.g.
    // `(x^2-1)/(x-1) < 3` is reduced as `x+1 < 3`. The sign is sampled on the cancelled form, so a
    // sample never hits a removable singularity of the uncancelled `f`.
    final IExpr cancelled = denominator.isOne() ? numerator : F.Divide(numerator, denominator);

    // the breakpoints of the sign: the real roots of the numerator and the poles
    List<IExpr> breakExacts = new ArrayList<IExpr>();
    List<Double> breakValues = new ArrayList<Double>();
    List<Boolean> breakIsPole = new ArrayList<Boolean>();
    if (!collectRealRoots(numerator, variable, false, options, breakExacts, breakValues,
        breakIsPole, engine)) {
      return F.NIL;
    }
    if (!denominator.isFree(variable) //
        && !collectRealRoots(denominator, variable, true, options, breakExacts, breakValues,
            breakIsPole, engine)) {
      return F.NIL;
    }

    final boolean rootInSolution = headID == ID.LessEqual || headID == ID.GreaterEqual //
        || headID == ID.Equal;
    final int n = breakExacts.size();
    // sign of f on each of the n+1 open regions between/around the breakpoints
    boolean[] regionInSolution = new boolean[n + 1];
    for (int k = 0; k <= n; k++) {
      final double sample;
      if (n == 0) {
        sample = 0.0;
      } else if (k == 0) {
        sample = breakValues.get(0) - 1.0;
      } else if (k == n) {
        sample = breakValues.get(n - 1) + 1.0;
      } else {
        sample = (breakValues.get(k - 1) + breakValues.get(k)) / 2.0;
      }
      int sign = polynomialSignAt(cancelled, variable, sample, engine);
      if (sign == 0) {
        return F.NIL;
      }
      regionInSolution[k] = relationHolds(headID, sign);
    }
    boolean[] pointInSolution = new boolean[n];
    for (int k = 0; k < n; k++) {
      // f isn't defined at a pole, so no relation holds there
      pointInSolution[k] = rootInSolution && !breakIsPole.get(k).booleanValue();
    }
    return mergeRegions(breakExacts, regionInSolution, pointInSolution);
  }

  /**
   * Test whether a value with the given sign fulfills the relation <code>f OP 0</code>.
   *
   * @param headID the {@link ID} of the relation
   * @param sign the sign of <code>f</code>
   */
  /** Test if <code>headID</code> is one of the six relations an interval can represent. */
  private static boolean isRelationID(int headID) {
    switch (headID) {
      case ID.Equal:
      case ID.Unequal:
      case ID.Less:
      case ID.LessEqual:
      case ID.Greater:
      case ID.GreaterEqual:
        return true;
      default:
        return false;
    }
  }

  private static boolean relationHolds(int headID, int sign) {
    switch (headID) {
      case ID.Equal:
        return false;
      case ID.Unequal:
        return true;
      case ID.Less:
      case ID.LessEqual:
        return sign < 0;
      default:
        return sign > 0;
    }
  }

  /**
   * Collect the distinct real roots of the polynomial into the parallel lists of exact values,
   * numeric values and pole flags, keeping them sorted ascending.
   *
   * @param polynomial the polynomial whose real roots are the breakpoints
   * @param variable the variable of the reduction
   * @param isPole <code>true</code> if the roots are poles of the reduced function
   * @return <code>false</code> if the real roots couldn't be determined
   */
  private static boolean collectRealRoots(IExpr polynomial, IExpr variable, boolean isPole,
      SolveOptions options, List<IExpr> exacts, List<Double> values, List<Boolean> poles,
      EvalEngine engine) {
    if (polynomial.isFree(variable)) {
      return true;
    }
    // its real roots, without factoring it
    IAST realRoots = realRootsWithoutFactoring(polynomial, variable, engine);
    if (realRoots.isPresent()) {
      for (int i = 1; i < realRoots.size(); i++) {
        IExpr rootValue = realRoots.get(i);
        double d = engine.evalQuiet(F.N(rootValue)).evalfNaN();
        if (Double.isNaN(d) || Double.isInfinite(d)) {
          return false;
        }
        insertSortedDistinct(exacts, values, poles, rootValue, d, isPole);
      }
      return true;
    }
    IExpr roots = rootsOf(F.Equal(polynomial, F.C0), variable, options, engine);
    if (roots.isNIL() || !roots.isFree(S.Roots)) {
      return false;
    }
    if (roots.isFalse()) {
      // the polynomial has no root at all
      return true;
    }
    IAST branches = branchesFromSolvedForm(roots, variable, F.CEmptyList);
    if (branches.isNIL()) {
      return false;
    }
    for (int i = 1; i < branches.size(); i++) {
      IExpr rootValue = engine.evaluate(((IAST) branches.get(i)).arg1());
      if (isComplexNonReal(rootValue)) {
        // `Roots` returns the complex roots too; they don't split the real line
        continue;
      }
      double d;
      try {
        d = rootValue.evalf();
      } catch (ArgumentTypeException aex) {
        return false;
      }
      if (Double.isNaN(d) || Double.isInfinite(d)) {
        return false;
      }
      insertSortedDistinct(exacts, values, poles, rootValue, d, isPole);
    }
    return true;
  }

  /**
   * Merge the regions and breakpoints which fulfill a relation into a maximal
   * {@link S#IntervalData} set. The atoms are traversed left to right: even index <code>t</code> is
   * the region <code>t/2</code>, odd index <code>t</code> is the breakpoint <code>(t-1)/2</code>.
   *
   * @param breakPoints the breakpoints, sorted ascending
   * @param regionInSolution which of the <code>breakPoints.size()+1</code> open regions fulfill the
   *        relation
   * @param pointInSolution which of the breakpoints fulfill the relation
   */
  private static IAST mergeRegions(List<IExpr> breakPoints, boolean[] regionInSolution,
      boolean[] pointInSolution) {
    final int n = breakPoints.size();
    IASTAppendable intervalData = F.IntervalDataAlloc(n + 2);
    boolean open = false;
    IExpr min = F.NIL;
    IExpr minType = S.Less;
    IExpr max = F.NIL;
    IExpr maxType = S.Less;
    for (int t = 0; t <= 2 * n; t++) {
      final boolean isRegion = (t & 1) == 0;
      final int index = t / 2;
      final boolean inSolution = isRegion ? regionInSolution[index] : pointInSolution[index];
      final IExpr leftValue;
      final IExpr rightValue;
      final IBuiltInSymbol edgeType;
      if (isRegion) {
        leftValue = index == 0 ? F.CNInfinity : breakPoints.get(index - 1);
        rightValue = index == n ? F.CInfinity : breakPoints.get(index);
        edgeType = S.Less;
      } else {
        leftValue = breakPoints.get(index);
        rightValue = leftValue;
        edgeType = S.LessEqual;
      }
      if (inSolution) {
        if (!open) {
          open = true;
          min = leftValue;
          minType = edgeType;
        }
        max = rightValue;
        maxType = edgeType;
      } else if (open) {
        intervalData.append(F.List(min, minType, maxType, max));
        open = false;
      }
    }
    if (open) {
      intervalData.append(F.List(min, minType, maxType, max));
    }
    return intervalData;
  }

  /**
   * Render an {@link S#IntervalData} set of the solutions of a univariate reduction as the
   * corresponding logical expression.
   *
   * @param intervalData the solution set
   * @param variable the variable of the reduction
   * @param engine the evaluation engine
   * @return {@link S#False} for the empty set, {@code Element(variable, Reals)} for the whole real
   *         line, otherwise the {@link S#Or} of the comparators of the intervals
   */
  private static IExpr intervalsToExpr(IAST intervalData, IExpr variable, EvalEngine engine) {
    if (intervalData.isAST0()) {
      return S.False;
    }
    if (intervalData.isAST1()) {
      IAST only = (IAST) intervalData.arg1();
      if (only.arg1().isNegativeInfinity() && only.arg4().isInfinity()) {
        return F.Element(variable, S.Reals);
      }
    }
    return engine.evaluate(IntervalDataSym.intervalToOr(intervalData, variable));
  }

  /**
   * Reduce a single univariate inequality <code>lhs OP rhs</code> (with <code>OP</code> one of
   * {@link S#Less}, {@link S#LessEqual}, {@link S#Greater}, {@link S#GreaterEqual}) over the
   * {@link S#Reals} by the sign analysis of
   * {@link #realAtomToIntervals(IExpr, IExpr, SolveOptions, EvalEngine)}. For example
   * <code>4*x^3-4*x&gt;0</code> reduces to <code>(-1&lt;x&lt;0)||x&gt;1</code>.
   *
   * <p>
   * Inequalities are inherently real-valued, so this reduction is applied independent of the
   * requested domain ({@link S#Reals} as well as the default {@link S#Complexes}).
   *
   * @param arg1 the first argument of {@code Reduce}
   * @param variable the (single) variable
   * @param engine the evaluation engine
   * @return the reduced solution set, {@link S#False} if it is empty,
   *         {@code Element(variable, Reals)} if it is the whole real line, or {@link F#NIL} if the
   *         relation couldn't be reduced
   */
  private static IExpr reducePolynomialInequalityReals(IExpr arg1, IExpr variable,
      SolveOptions options, EvalEngine engine) {
    int headID = arg1.headID();
    if (headID != ID.Less && headID != ID.LessEqual && headID != ID.Greater
        && headID != ID.GreaterEqual) {
      return F.NIL;
    }
    IAST intervalData = realAtomToIntervals(arg1, variable, options, engine);
    if (intervalData.isNIL()) {
      return F.NIL;
    }
    return intervalsToExpr(intervalData, variable, engine);
  }

  /**
   * Insert <code>value</code>/<code>numericValue</code> into the parallel lists
   * <code>exacts</code>/<code>values</code> keeping them sorted ascending by numeric value and
   * skipping numeric duplicates.
   */
  private static void insertSortedDistinct(List<IExpr> exacts, List<Double> values, IExpr value,
      double numericValue) {
    insertSortedDistinct(exacts, values, null, value, numericValue, false);
  }

  /**
   * Insert <code>value</code>/<code>numericValue</code> into the parallel lists
   * <code>exacts</code>/<code>values</code>/<code>poles</code> keeping them sorted ascending by
   * numeric value and skipping numeric duplicates. A breakpoint which is a pole stays a pole even
   * if it is a root of the numerator too - the function isn't defined there.
   */
  private static void insertSortedDistinct(List<IExpr> exacts, List<Double> values,
      List<Boolean> poles, IExpr value, double numericValue, boolean isPole) {
    int pos = 0;
    while (pos < values.size() && values.get(pos).doubleValue() < numericValue) {
      pos++;
    }
    if (pos < values.size() && values.get(pos).doubleValue() == numericValue) {
      // duplicate real root - keep the first representation
      if (poles != null && isPole) {
        poles.set(pos, Boolean.TRUE);
      }
      return;
    }
    exacts.add(pos, value);
    values.add(pos, Double.valueOf(numericValue));
    if (poles != null) {
      poles.add(pos, Boolean.valueOf(isPole));
    }
  }

  /**
   * Numerically evaluate the sign of the polynomial <code>f</code> at
   * <code>variable == sample</code> .
   *
   * @return <code>1</code> / <code>-1</code> for a positive / negative value, <code>0</code> if the
   *         value is zero or cannot be evaluated to a real number
   */
  private static int polynomialSignAt(IExpr f, IExpr variable, double sample, EvalEngine engine) {
    IExpr value = engine.evaluate(F.subst(f, variable, F.num(sample)));
    double d;
    try {
      d = value.evalf();
    } catch (ArgumentTypeException aex) {
      return 0;
    }
    if (d > 0.0) {
      return 1;
    }
    if (d < 0.0) {
      return -1;
    }
    return 0;
  }

  /**
   * Expands chained comparator functions (e.g., Less(a, b, c)) and Inequality ASTs into binary And
   * expressions (e.g., And(Less(a, b), Less(b, c))) so they can be processed as AST2 elements by
   * ReduceComparison.
   */
  private static IExpr expandComparators(IExpr expr) {
    if (expr.isAST()) {
      IAST ast = (IAST) expr;

      // Handle mixed inequalities like Inequality(0, Less, x, LessEqual, 2). `Inequality` is a
      // comparator function too, so it has to be recognized before the chained comparators - its
      // arguments alternate between values and relation heads.
      if (ast.isAST(S.Inequality)) {
        if (ast.argSize() < 3 || ast.argSize() % 2 == 0) {
          // not a well formed chain of relations
          return expr;
        }
        IASTAppendable andAST = F.AndAlloc(ast.argSize() / 2);
        for (int i = 1; i < ast.size() - 2; i += 2) {
          andAST.append(F.binaryAST2(ast.get(i + 1), ast.get(i), ast.get(i + 2)));
        }
        return andAST;
      }
      // `Unequal(a, b, c)` means pairwise distinct, not a chain
      else if (ast.isAST(S.Unequal) && ast.argSize() > 2) {
        IASTAppendable andAST = F.AndAlloc(ast.argSize() * (ast.argSize() - 1) / 2);
        for (int i = 1; i < ast.size(); i++) {
          for (int j = i + 1; j < ast.size(); j++) {
            andAST.append(F.Unequal(ast.get(i), ast.get(j)));
          }
        }
        return andAST;
      }
      // Handle chained comparators like Less(0, x, 2)
      else if (ast.isComparatorFunction() && ast.argSize() > 2) {
        return ast.chainToAnd();
      }
      // Recursively process logical wrappers
      else if (ast.isFunctionID(ID.And, ID.Or, ID.Not, ID.List)) {
        IASTAppendable result = F.ast(ast.head(), ast.argSize());
        for (int i = 1; i < ast.size(); i++) {
          result.append(expandComparators(ast.get(i)));
        }
        return result;
      }
    }
    return expr;
  }

  /**
   * Extract the (finite) extremum value from a {@code Minimize}/{@code Maximize} result
   * <code>{value, {var -> p}}</code>. Returns {@link F#NIL} if the value is infinite /
   * indeterminate or the result isn't a determined extremum.
   *
   * @param result the optimizer result
   * @return the extremum value or {@link F#NIL}
   */
  private static IExpr extremumValue(IExpr result) {
    if (!result.isList2()) {
      return F.NIL;
    }
    IExpr value = ((IAST) result).first();
    if (!value.isFree(S.Minimize) || !value.isFree(S.Maximize)) {
      return F.NIL;
    }
    if (value.isIndeterminate() || value.isInfinity() || value.isNegativeInfinity()
        || value.isDirectedInfinity() || value.isAST(S.Piecewise)) {
      return F.NIL;
    }
    return value;
  }

  /**
   * The inverse functions whose value is real only for a real argument: an inequality between
   * their values makes the argument real as well.
   */
  private static final Set<IExpr> REAL_ARGUMENT_FUNCTIONS = Set.of(S.Log, S.ArcTan, S.ArcCot,
      S.ArcSinh, S.ArcSin, S.ArcCos, S.ArcTanh, S.ArcCoth, S.ArcCosh, S.ArcSec, S.ArcCsc);

  /**
   * Test if <code>variable</code> occurs in <code>expr</code> as a real quantity of an inequality:
   * through sums, products and numeric powers, or as the argument of a function in
   * {@link #REAL_ARGUMENT_FUNCTIONS}.
   */
  private static boolean occursAsRealQuantity(IExpr expr, IExpr variable) {
    if (expr.equals(variable)) {
      return true;
    }
    if (expr.isFree(variable) || !expr.isAST()) {
      return false;
    }
    if (expr.isPower()) {
      return expr.exponent().isRational() && occursAsRealQuantity(expr.base(), variable);
    }
    IAST ast = (IAST) expr;
    if (expr.isPlus() || expr.isTimes() || expr.isComparatorFunction()
        || expr.isAST(S.Inequality) || (ast.isAST1() && REAL_ARGUMENT_FUNCTIONS.contains(ast.head()))) {
      return ast.exists(arg -> occursAsRealQuantity(arg, variable));
    }
    return false;
  }

  /**
   * Reduce a condition over the default domain in which some variable occurs only in inequalities,
   * and there only inside non-algebraic subterms such as <code>E^x</code> or <code>Sin(x)</code>:
   * such a variable is complex, and each subterm containing it is a real quantity. The subterms
   * are replaced by real stand-ins, the condition is reduced over the reals, and the subterms are
   * put back. An inequality of the result is a condition on real quantities; a subterm which no
   * inequality of the result contains gets the condition that it is real. <code>Sin(x)&gt;2</code>
   * holds for a complex <code>x</code> like <code>Pi/2+I*ArcCosh(3)</code>.
   *
   * @return {@link F#NIL} if no variable occurs that way, or the reduction over the reals fails
   */
  @AllowNIL
  private static IExpr reduceRealStandIns(IExpr condition, IAST vars, EvalEngine engine) {
    if (!condition.isFree(x -> x.isAST(S.ForAll) || x.isAST(S.Exists) || x.isAST(S.Element)
        || x.isAST(S.NotElement), true)) {
      return F.NIL;
    }
    List<IExpr> inequalities = new ArrayList<IExpr>();
    List<IExpr> others = new ArrayList<IExpr>();
    if (!collectRelations(condition, inequalities, others)) {
      return F.NIL;
    }
    IASTAppendable complexVars = F.ListAlloc(vars.argSize());
    for (IExpr variable : vars) {
      if (!variable.isVariable() || others.stream().anyMatch(r -> !r.isFree(variable))) {
        continue;
      }
      boolean occurs = false;
      boolean real = false;
      for (IExpr inequality : inequalities) {
        if (!inequality.isFree(variable)) {
          occurs = true;
          if (occursAsRealQuantity(inequality, variable)) {
            real = true;
            break;
          }
        }
      }
      if (occurs && !real) {
        complexVars.append(variable);
      }
    }
    if (complexVars.isEmpty()) {
      return F.NIL;
    }
    if (condition.isOr()) {
      // each disjunct needs only its own subterms to be real
      IASTAppendable disjuncts = F.ast(S.Or, condition.argSize());
      for (IExpr disjunct : (IAST) condition) {
        IExpr reducedDisjunct = engine.evaluate(F.Reduce(disjunct, vars));
        if (!reducedDisjunct.isFree(S.Reduce, true)) {
          return F.NIL;
        }
        disjuncts.append(reducedDisjunct);
      }
      return engine.evaluate(disjuncts);
    }
    if (!condition.isFree(x -> x.isFunctionID(ID.Or, ID.Not, ID.Xor, ID.Implies)
        && complexVars.exists(v -> !x.isFree(v)), true)) {
      // the subterms of a nested disjunction or a negation need not all be real
      return F.NIL;
    }
    Map<IExpr, IExpr> standIns = new LinkedHashMap<IExpr, IExpr>();
    IExpr realCondition = replaceStandIns(condition, complexVars, standIns);
    IASTAppendable realVars = F.ListAlloc(vars.argSize() + standIns.size());
    for (IExpr variable : vars) {
      if (!complexVars.exists(v -> v.equals(variable))) {
        realVars.append(variable);
      }
    }
    standIns.values().forEach(realVars::append);
    IExpr reduced = engine.evaluate(F.Reduce(realCondition, realVars, S.Reals));
    if (!reduced.isFree(S.Reduce, true)) {
      return F.NIL;
    }
    if (reduced.isFalse()) {
      return S.False;
    }
    Map<IExpr, IExpr> back = new HashMap<IExpr, IExpr>();
    standIns.forEach((subterm, standIn) -> back.put(standIn, subterm));
    IExpr substituted = reduced.isTrue() ? S.True : F.subst(reduced, back);
    List<IExpr> resultInequalities = new ArrayList<IExpr>();
    collectRelations(substituted, resultInequalities, new ArrayList<IExpr>());
    IASTAppendable result = F.ast(S.And, standIns.size() + 1);
    for (IExpr subterm : standIns.keySet()) {
      // an inequality is a condition on real quantities, so only a subterm which no inequality
      // contains needs its own condition
      if (resultInequalities.stream().allMatch(inequality -> inequality.isFree(subterm))) {
        result.append(F.Element(subterm, S.Reals));
      }
    }
    if (!substituted.isTrue()) {
      result.append(substituted);
    }
    return result.isEmpty() ? S.True : result.oneIdentity1();
  }

  /**
   * Collect the inequalities and the other relations of a logical combination of relations.
   *
   * @return <code>false</code> if a part isn't a relation or a logical combination of them
   */
  private static boolean collectRelations(IExpr expr, List<IExpr> inequalities,
      List<IExpr> others) {
    if (expr.isFunctionID(ID.And, ID.Or, ID.Not, ID.Xor, ID.Implies)) {
      for (IExpr arg : (IAST) expr) {
        if (!collectRelations(arg, inequalities, others)) {
          return false;
        }
      }
      return true;
    }
    if (expr.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual, ID.Inequality)) {
      inequalities.add(expr);
      return true;
    }
    if (expr.isTrue() || expr.isFalse()) {
      return true;
    }
    others.add(expr);
    return true;
  }

  /**
   * Replace every maximal subterm which contains one of <code>complexVars</code> and is no sum,
   * product or numeric power by a real stand-in variable.
   *
   * @param standIns the stand-in of each subterm, updated in place
   */
  private static IExpr replaceStandIns(IExpr expr, IAST complexVars, Map<IExpr, IExpr> standIns) {
    if (!expr.isAST() || complexVars.forAll(v -> expr.isFree(v))) {
      return expr;
    }
    IAST ast = (IAST) expr;
    if (expr.isFunctionID(ID.And, ID.Or, ID.Not, ID.Xor, ID.Implies, ID.Less, ID.LessEqual,
        ID.Greater, ID.GreaterEqual, ID.Inequality) || expr.isPlus() || expr.isTimes()
        || (expr.isPower() && expr.exponent().isRational())) {
      return ast.map(arg -> replaceStandIns(arg, complexVars, standIns), 1);
    }
    return standIns.computeIfAbsent(expr, k -> F.Dummy("u" + standIns.size()));
  }

  /**
   * Test if <code>variable</code> occurs in <code>expr</code> outside of <code>Re</code>,
   * <code>Im</code>, <code>Abs</code>, <code>Arg</code> and <code>Conjugate</code>, which map a
   * complex argument to a real value.
   */
  static boolean occursAlgebraically(IExpr expr, IExpr variable) {
    if (expr.equals(variable)) {
      return true;
    }
    if (!expr.isAST() || expr.isFunctionID(ID.Re, ID.Im, ID.Abs, ID.Arg, ID.Conjugate)) {
      return false;
    }
    IAST ast = (IAST) expr;
    for (int i = 0; i < ast.size(); i++) {
      if (occursAlgebraically(ast.get(i), variable)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Setting the domains of variables appearing in inequalities with head
   * {@link S#Less},{@link S#LessEqual},{@link S#Greater},{@link S#GreaterEqual} to {@link S#Reals}
   * if the variable is currently set to {@link S#Complexes}. The logical expressions with head
   * {@link S#And}, {@link S#Or}, {@link S#Not} call this method recursively for their arguments.
   *
   * @param expr the condition of the reduction
   * @param domainMap the domain of every variable, updated in place
   */
  private static void setInequalityDomainsRecursive(IExpr expr, Map<IExpr, IExpr> domainMap) {
    if (expr.isFunctionID(ID.Less, ID.LessEqual, ID.Greater, ID.GreaterEqual)) {
      VariablesSet vs = new VariablesSet(expr);
      Set<IExpr> set = vs.toSet();
      for (IExpr variable : set) {
        IExpr domain = domainMap.get(variable);
        if (domain == S.Complexes && occursAlgebraically(expr, variable)) {
          domainMap.put(variable, S.Reals);
        }
      }
      return;
    }
    if (expr.isFunctionID(ID.And, ID.Not, ID.Or)) {
      ((IAST) expr).forEach(x -> setInequalityDomainsRecursive(x, domainMap));
    }
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_3;
  }

  /** The third argument is a domain, so a rule there is an option. */
  @Override
  public int ruleOptionPosition() {
    return 3;
  }

  @Override
  public void setUp(ISymbol newSymbol) {
    setOptions(newSymbol, SolveOptions.REDUCE_KEYS, SolveOptions.REDUCE_DEFAULTS);
  }

  /** {@inheritDoc} */

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

}
