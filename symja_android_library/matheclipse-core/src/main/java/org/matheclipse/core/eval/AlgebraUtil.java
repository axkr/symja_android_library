package org.matheclipse.core.eval;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.SortedMap;
import java.util.function.Predicate;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.JASIExpr;
import org.matheclipse.core.convert.JASModular;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.steps.StepLevel;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.AlgebraicCoefficientGCD;
import org.matheclipse.core.polynomials.IPartialFractionGenerator;
import org.matheclipse.core.polynomials.PartialFractionGenerator;
import org.matheclipse.core.polynomials.PolynomialHomogenization;
import org.matheclipse.core.polynomials.UnivariateModularGCD;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.polynomials.longexponent.ExprRingFactory;
import org.matheclipse.parser.client.ParserConfig;
import com.google.common.math.LongMath;
import edu.jas.arith.BigInteger;
import edu.jas.arith.BigRational;
import edu.jas.arith.MachinePrime;
import edu.jas.arith.Modular;
import edu.jas.poly.Complex;
import edu.jas.poly.ComplexRing;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;
import edu.jas.poly.PolyUtil;
import edu.jas.poly.TermOrderByName;
import edu.jas.ps.UnivPowerSeries;
import edu.jas.ps.UnivPowerSeriesRing;
import edu.jas.structure.GcdRingElem;
import edu.jas.structure.RingElem;
import edu.jas.ufd.FactorAbstract;
import edu.jas.ufd.FactorComplex;
import edu.jas.ufd.FactorFactory;
import edu.jas.ufd.GCDFactory;
import edu.jas.ufd.GreatestCommonDivisor;
import edu.jas.ufd.SquarefreeAbstract;
import edu.jas.ufd.SquarefreeFactory;

public class AlgebraUtil {
  private static class DistributeAlgorithm {
    final IASTAppendable resultCollector;
    final IExpr head;
    final IAST arg1;
    boolean evaled;

    DistributeAlgorithm(IASTAppendable resultCollector, IExpr head, IAST arg1) {
      this.resultCollector = resultCollector;
      this.head = head;
      this.arg1 = arg1;
      this.evaled = false;
    }

    public boolean distribute(final IAST ast) {
      IASTAppendable stepResult;
      final int stepSize = arg1.size();
      if (ast.size() >= 6) {
        stepResult = F.ast(ast.arg5(), stepSize);
      } else {
        stepResult = F.ast(arg1.head(), stepSize);
      }
      distributePositionRecursive(stepResult, 1);
      return evaled;
    }

    public void distributePositionRecursive(IASTAppendable stepResult, int position) {
      if (arg1.size() == position) {
        resultCollector.append(stepResult);
        return;
      }
      if (arg1.size() < position) {
        return;
      }
      if (arg1.get(position).isAST(head)) {
        IAST temp = (IAST) arg1.get(position);
        temp.forEach((IExpr x) -> distributeStep(x, stepResult, position));
        evaled = true;
      } else {
        IASTAppendable res2 = stepResult;
        res2.append(arg1.get(position));
        distributePositionRecursive(res2, position + 1);
      }
    }

    private void distributeStep(IExpr x, IAST stepResult, int position) {
      IASTAppendable res2 = stepResult.appendClone(x);
      // res2.append(x);
      distributePositionRecursive(res2, position + 1);
    }
  }

  public static class Expander {
    /**
     * The fewest products of terms for which {@link SparsePolynomialProduct} multiplies two sums,
     * and the fewest terms of the multinomial theorem for which it expands a power of a sum.
     */
    private static final int HEAP_PRODUCT_MIN_TERMS = 16;

    private static IExpr binaryFlatTimes(IExpr expr1, IExpr expr2) {
      if (expr1.isIndeterminate() || expr2.isIndeterminate()) {
        return S.Indeterminate;
      }
      if (expr1.isZero() || expr2.isZero()) {
        return F.C0;
      }
      if (expr1.isOne()) {
        return expr2;
      }
      if (expr2.isOne()) {
        return expr1;
      }
      if (expr1.isNumber() && expr2.isNumber()) {
        return expr1.times(expr2);
      }
      TimesOp timesOp = new TimesOp(32);
      timesOp.appendRecursive(expr1);
      timesOp.appendRecursive(expr2);
      return timesOp.getProduct();
    }

    private static @AllowNIL IExpr expandSimpleTimesPlus(final IExpr expr0, final IExpr plusAST1) {
      if (plusAST1.isPlus2()) {
        IExpr p10 = plusAST1.first();
        IExpr p11 = plusAST1.second();
        if (expr0.isPlus2()) {
          IExpr p00 = expr0.first();
          IExpr p01 = expr0.second();

          if (expr0.second().equals(plusAST1.second())) {
            if (p00.equals(p10.negate())) {
              // Multiplication can be transformed into difference of squares
              // (a+b)*(a-b) == a^2 - b^2
              return F.Plus(p01.times(p01), p10.times(p10).negate());
            }
          } else if (p00.equals(p10)) {
            if (p01.equals(p11.negate())) {
              // Multiplication can be transformed into difference of squares
              // (a+b)*(a-b) == a^2 - b^2
              return F.Plus(p00.times(p10), p01.times(p01).negate());
            }
          }
        } else {
          // if (!p10.isAST() && !p11.isAST()) {

          // if (!expr0.isSymbol() && !expr0.isPower()) {
          // return F.Plus(expr0.times(p10), expr0.times(p11));
          // }

          // }
        }
      }
      return F.NIL;
    }

    private static IExpr flattenOneIdentity(IAST result, IExpr defaultValue) {
      return EvalAttributes.flattenDeep(result).orElse(result).oneIdentity(defaultValue);
    }

    /**
     * ASTs which are expanded in this <code>Expander</code> are cached in a set. The expansion is
     * only cached in the set, if the AST doesn t get the {@link IAST#IS_EXPANDED} flag.
     */
    /**
     * ASTs which are expanded in this Expander are cached in a set. The expansion is only cached in
     * the set if the AST doesn't get the IAST.IS_EXPANDED flag. * Optimized: initialized lazily to
     * prevent massive memory allocations during deep tree traversals.
     */
    Set<IAST> expandedASTs = null;

    final boolean expandNegativePowers;
    final boolean distributePlus;
    final boolean evalParts;
    final boolean factorTerms;
    /**
     * With <code>expandNegativePowers</code>: a denominator which is a product of powers of
     * polynomials is kept as it is, only the other denominators are multiplied out
     */
    final boolean keepPolynomialDenominators;

    /** Pattern matcher which may be F.NIL if undefined */
    final Predicate<IExpr> matcher;

    public Expander(Predicate<IExpr> matcher, boolean expandNegativePowers, boolean distributePlus,
        boolean evalParts, boolean factorTerms) {
      this(matcher, expandNegativePowers, distributePlus, evalParts, factorTerms, false);
    }

    public Expander(Predicate<IExpr> matcher, boolean expandNegativePowers, boolean distributePlus,
        boolean evalParts, boolean factorTerms, boolean keepPolynomialDenominators) {
      this.matcher = matcher;
      this.expandNegativePowers = expandNegativePowers;
      this.distributePlus = distributePlus;
      this.evalParts = evalParts;
      this.factorTerms = factorTerms;
      this.keepPolynomialDenominators = keepPolynomialDenominators;
    }

    private IExpr addExpanded(IExpr expr) {
      if (expr.isAST()) {
        if (expandNegativePowers && evalParts && !distributePlus && !factorTerms && matcher == null
            && !keepPolynomialDenominators) {
          ((IAST) expr).addFlag(Flag.IS_EXPANDED);
        } else {
          // Lazy initialization to save memory for nodes that don't require map caching
          if (expandedASTs == null) {
            expandedASTs = Collections.newSetFromMap(new IdentityHashMap<>());
          }
          expandedASTs.add((IAST) expr);
        }
      }
      return expr;
    }

    /**
     * Evaluate <code>expr1 * expr2</code> and expand the resulting expression, if it's an <code>
     * IAST</code>.
     *
     * @param expr1
     * @param expr1Eval
     * @param expr2
     * @param expr2Eval
     * @param engine
     * @return
     */
    private IExpr binaryFlatTimesExpr(IExpr expr1, boolean expr1Eval, IExpr expr2,
        boolean expr2Eval, EvalEngine engine) {
      if (expr1.isIndeterminate() || expr2.isIndeterminate()) {
        return S.Indeterminate;
      }
      if (expr1.isZero() || expr2.isZero()) {
        return F.C0;
      }
      if (expr1.isOne()) {
        if (expr2Eval && expr2.isPlusTimesPower()) {
          expr2 = expandAST((IAST) expr2).orElse(expr2);
        }
        return expr2;
      }
      if (expr2.isOne()) {
        if (expr1Eval && expr1.isPlusTimesPower()) {
          expr1 = expandAST((IAST) expr1).orElse(expr1);
        }
        return expr1;
      }
      if (expr1Eval && expr1.isPlusTimesPower()) {
        expr1 = expandAST((IAST) expr1).orElse(expr1);
      }
      if (expr2Eval && expr2.isPlusTimesPower()) {
        expr2 = expandAST((IAST) expr2).orElse(expr2);
      }
      if (expr1.isNumber() && expr2.isNumber()) {
        return expr1.times(expr2);
      }
      int size = expr1.isTimes() ? expr1.size() : 1;
      size += expr2.isTimes() ? expr2.size() : 1;
      TimesOp timesOp = new TimesOp(size);
      timesOp.appendRecursive(expr1);
      timesOp.appendRecursive(expr2);
      return timesOp.getProduct();
      // IASTAppendable timesAST = F.TimesAlloc(size);
      // if (expr1.isTimes()) {
      // timesAST.appendAll((IAST) expr1, 1, expr1.size());
      // } else {
      // timesAST.append(expr1);
      // }
      // if (expr2.isTimes()) {
      // timesAST.appendAll((IAST) expr2, 1, expr2.size());
      // } else {
      // timesAST.append(expr2);
      // }
      // return TimesOp.getProduct(timesAST, engine);
    }

    /**
     * Evaluate <code>expr1 * expr2</code> and expand the resulting expression, if it's an <code>
     * IAST</code>. After that add the resulting expression to the <code>PlusOp</code>
     *
     * @param expr1
     * @param expr1Eval
     * @param expr2
     * @param expr2Eval
     * @param plusOp
     * @param engine
     */
    private void evalAndExpandAST(IExpr expr1, boolean expr1Eval, IExpr expr2, boolean expr2Eval,
        PlusOp plusOp, EvalEngine engine) {
      IExpr timesExpr = binaryFlatTimesExpr(expr1, expr1Eval, expr2, expr2Eval, engine);
      plusOp.plus(timesExpr);
    }

    /**
     * @param ast
     * @return F.NIL if no evaluation is possible
     */
    public IExpr expandAST(final IAST ast) {
      return expandAST(ast, false);
    }

    /**
     * @param termOfSum <code>ast</code> is a term of a sum, see
     *        {@link #expandPowerNIL(IAST, boolean)}
     * @return F.NIL if no evaluation is possible
     */
    private @AllowNIL IExpr expandAST(final IAST ast, boolean termOfSum) {
      if (isPatternFree(ast)) {
        return F.NIL;
      }
      if (ast.isExpanded() && expandNegativePowers && !distributePlus) {
        return F.NIL;
      }
      // Check the lazily initialized map safely
      if (expandedASTs != null && expandedASTs.contains(ast)) {
        return F.NIL;
      }

      if (ast.isPower()) {
        return expandPowerNIL(ast, termOfSum);
      } else if (ast.isTimes()) {
        // (a+b)*(c+d)...
        EvalEngine engine = EvalEngine.get();

        Optional<IExpr[]> temp = fractionalPartsTimesPower(ast, false,
            expandNegativePowers && distributePlus, false, evalParts, true, true);
        IExpr tempExpr;
        if (temp.isEmpty()) {
          return expandTimes(ast, engine);
        }
        IExpr[] parts = temp.get();
        if (parts[0].isOne()) {
          if (keepPolynomialDenominators && isProductOfPolynomialPowers(parts[1])) {
            addExpanded(ast);
            return F.NIL;
          }
          if (parts[1].isTimes()) {
            tempExpr = expandTimes((IAST) parts[1], engine);
            if (tempExpr.isPresent()) {
              return F.Power(tempExpr, F.CN1);
            }
            addExpanded(ast);
            return F.NIL;
          }
          if (parts[1].isPower() || parts[1].isPlus()) {
            IExpr denom = expandAST((IAST) parts[1]);
            if (denom.isPresent()) {
              return F.Power(denom, F.CN1);
            }
          }
          addExpanded(ast);
          return F.NIL;
        }

        if (parts[1].isOne()) {
          return expandTimes(ast, engine);
        }

        boolean evaled = false;
        if (parts[0].isTimes()) {
          tempExpr = expandTimes((IAST) parts[0], engine);
          if (tempExpr.isPresent()) {
            parts[0] = tempExpr;
            evaled = true;
          }
        } else if (parts[0].isPower() || parts[0].isPlus()) {
          // for example the numerator (x+y)^2 in ((x+y)/z)^2
          tempExpr = expandAST((IAST) parts[0]);
          if (tempExpr.isPresent()) {
            parts[0] = tempExpr;
            evaled = true;
          }
        }
        if (expandNegativePowers
            && !(keepPolynomialDenominators && isProductOfPolynomialPowers(parts[1]))) {
          if (parts[1].isTimes()) {
            tempExpr = expandTimes((IAST) parts[1], engine);
            if (tempExpr.isPresent()) {
              parts[1] = tempExpr;
              evaled = true;
            }
          } else {
            if (parts[1].isPower() || parts[1].isPlus()) {
              IExpr denom = expandAST((IAST) parts[1]);
              if (denom.isPresent()) {
                parts[1] = denom;
                evaled = true;
              }
            }
          }
        }
        IExpr powerAST = F.Power(parts[1], F.CN1);
        if (evaled && keepPolynomialDenominators && (parts[1].isPower()
            || (parts[1].isTimes() && parts[1].exists(x -> x.isPower() && x.base().isPlus())))) {
          // ((x-y)^3)^(-1) is (x-y)^(-3), whose base isn't multiplied out later
          powerAST = engine.evaluate(powerAST);
        }
        if (distributePlus && parts[0].isPlus()) {
          IAST mappedAST =
              ((IAST) parts[0]).mapThreadEvaled(EvalEngine.get(), F.Times(null, powerAST), 1);
          IExpr flattened = flattenOneIdentity(mappedAST, F.C0);
          return addExpanded(flattened);
        }
        if (evaled) {
          return addExpanded(binaryFlatTimes(parts[0], powerAST));
        }
        addExpanded(ast);
        return F.NIL;
      } else if (ast.isPlus()) {
        return expandPlus(ast);
      }

      addExpanded(ast);
      return F.NIL;
    }

    /**
     * <code>expr*(a+b+c) -> expr*a+expr*b+expr*c</code>
     *
     * @param expr1
     * @param plusAST
     * @return
     */
    private IExpr expandExprTimesPlus(final IExpr expr1, final IAST plusAST, EvalEngine engine) {
      PlusOp plusOp = new PlusOp(plusAST.argSize());
      final IExpr t = expr1.isPlusTimesPower() ? expandAST((IAST) expr1).orElse(expr1) : expr1;
      plusAST.forEach(x -> {
        // evaluate to flatten out Times() exprs
        evalAndExpandAST(t, false, x, true, plusOp, engine);
      });
      return plusOp.getSum();
    }

    /**
     * @param ast
     * @return {@link F#NIL} if no evaluation is possible
     */
    private @AllowNIL IExpr expandPlus(final IAST ast) {
      IASTAppendable result = F.NIL;
      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = ast.get(i);
        if (arg.isAST()) {
          IExpr temp = expandAST((IAST) arg, true);
          if (temp.isPresent()) {
            if (result.isNIL()) {
              result = ast.copyUntil(ast.size(), i);
            }
            result.append(temp);
            continue;
          }
        }
        result.ifAppendable(r -> r.append(arg));
      }
      if (result.isPresent()) {
        // return result;
        return addExpanded(flattenOneIdentity(result, F.C0));
        // return PlusOp.plus(result);
      }
      addExpanded(ast);
      return F.NIL;
    }

    /**
     * <code>(a+b)*(c+d) -> a*c+a*d+b*c+b*d</code>
     *
     * @param plusAST0
     * @param plusAST1
     * @return
     */
    private @AllowNIL IExpr expandPlusTimesPlus(final IAST plusAST0, final IAST plusAST1) {
      final EvalEngine engine = EvalEngine.get();
      if (isPatternFree(plusAST0)) {
        if (isPatternFree(plusAST1)) {
          return F.NIL;
        }
        PlusOp plusOp = new PlusOp(plusAST1.argSize());
        final IExpr t =
            plusAST0.isPlusTimesPower() ? expandAST(plusAST0).orElse(plusAST0) : plusAST0;
        plusAST1.forEach(x -> evalAndExpandAST(t, false, x, true, plusOp, engine));
        return plusOp.getSum();
      } else if (isPatternFree(plusAST1)) {
        PlusOp plusOp = new PlusOp(plusAST0.argSize());
        final IExpr t =
            plusAST1.isPlusTimesPower() ? expandAST(plusAST1).orElse(plusAST1) : plusAST1;
        plusAST0.forEach(x -> {
          engine.checkTimeLimit();
          evalAndExpandAST(x, true, t, false, plusOp, engine);
        });
        return plusOp.getSum();
      }
      IExpr expanded = expandSimpleTimesPlus(plusAST0, plusAST1);
      if (expanded.isPresent()) {
        return expanded;
      }
      long numberOfTerms = (long) (plusAST0.argSize()) * (long) (plusAST1.argSize());
      if (numberOfTerms > Config.MAX_AST_SIZE) {
        throw new ASTElementLimitExceeded(numberOfTerms);
      }
      if (Config.EXPAND_HEAP_PRODUCT && numberOfTerms >= HEAP_PRODUCT_MIN_TERMS) {
        // two sums of monomials in symbols: multiplied on packed exponent vectors
        IExpr product = SparsePolynomialProduct.multiply(plusAST0, plusAST1, engine);
        if (product.isPresent()) {
          return product;
        }
      }
      PlusOp plusOp = new PlusOp((int) numberOfTerms);
      plusAST0.forEach(x -> {
        final IExpr t = x.isPlusTimesPower() ? expandAST((IAST) x).orElse(x) : x;
        plusAST1.forEach(y -> {
          // the product of two large sums runs without the evaluation loop, which would see a
          // time limit
          engine.checkTimeLimit();
          // evaluate to flatten out Times() expressions
          evalAndExpandAST(t, false, y, true, plusOp, engine);
        });
      });
      return plusOp.getSum();
    }

    /**
     * Expand a polynomial power with the multinomial theorem. See
     * <a href= "http://en.wikipedia.org/wiki/Multinomial_theorem">Wikipedia - Multinomial
     * theorem</a>
     *
     * @param plusAST the base of the power
     * @param n <code>n &ge; 0</code> the exponent of the power
     * @return
     */
    private @AllowNIL IExpr expandPower(final IAST plusAST, final int n) {
      if (n == 1) {
        return expandPlus(plusAST).orElseGet(() -> addExpanded(plusAST));
      }
      if (n == 0) {
        return F.C1;
      }

      if (isPatternFree(plusAST)) {
        addExpanded(plusAST);
        return F.NIL;
      }

      final boolean radicalOfSum = hasRadicalOfSum(plusAST);
      if (plusAST.isPlus2() && n == 2) {
        IExpr a = plusAST.arg1();
        IExpr b = plusAST.arg2();
        // Use binomial theorem (a+b)^2 = a^2 + 2 * a * b + b^2
        IAST square = F.Plus(a.times(a), F.C2.times(a).times(b), b.times(b));
        return radicalOfSum ? expandCollapsedRadicals(square) : square;
      }

      int k = plusAST.argSize();
      if (Integer.MAX_VALUE - n - k < 0) {
        throw new ASTElementLimitExceeded(n + k);
      }
      long numberOfTerms = LongMath.binomial(n + k - 1, k - 1);
      if (Config.EXPAND_HEAP_PRODUCT && numberOfTerms >= HEAP_PRODUCT_MIN_TERMS) {
        // a sum of monomials in symbols: expanded on packed exponent vectors
        IExpr power = SparsePolynomialProduct.power(plusAST, n, EvalEngine.get());
        if (power.isPresent()) {
          return addExpanded(power);
        }
      }
      if (numberOfTerms >= Integer.MAX_VALUE || numberOfTerms > Config.MAX_AST_SIZE) {
        throw new ASTElementLimitExceeded(numberOfTerms);
      }
      final IASTAppendable expandedResult =
          ExpandMultinomialTheorem.expand(plusAST, n, (int) numberOfTerms);
      if (radicalOfSum) {
        return expandCollapsedRadicals(flattenOneIdentity(expandedResult, F.C0));
      }
      return addExpanded(flattenOneIdentity(expandedResult, F.C0));
    }

    /**
     * A radical of a sum, like <code>Sqrt(1-4*a)</code>, whose powers in the terms of an expanded
     * power evaluate to the sum or a power of it again.
     */
    private static boolean hasRadicalOfSum(IExpr expr) {
      return expr.has(e -> e.isPower() && e.exponent().isFraction() && e.base().isPlus(), true);
    }

    /**
     * The terms of an expanded power with a radical of a sum once more expanded:
     * <code>6*Sqrt(1-4*a)^2</code> evaluates to <code>6*(1-4*a)</code>, a product with a sum. The
     * monomials are kept as they are.
     */
    private IExpr expandCollapsedRadicals(IExpr expanded) {
      final EvalEngine engine = EvalEngine.get();
      if (!expanded.isPlus()) {
        IExpr evaluated = engine.evaluate(expanded);
        if (evaluated.isAST()) {
          return expandAST((IAST) evaluated).orElseGet(() -> addExpanded(evaluated));
        }
        return evaluated;
      }
      IAST plus = (IAST) expanded;
      IASTAppendable result = F.PlusAlloc(plus.argSize());
      for (IExpr term : plus) {
        if (term.isFree(S.Plus, true)) {
          // a monomial: no power of a sum to collapse
          result.append(term);
          continue;
        }
        IExpr evaluated = engine.evaluate(term);
        if (evaluated.isTimes() || evaluated.isPower()) {
          evaluated = expandAST((IAST) evaluated).orElse(evaluated);
        }
        if (evaluated.isPlus()) {
          result.appendArgs((IAST) evaluated);
        } else {
          result.append(evaluated);
        }
      }
      return addExpanded(result.oneIdentity0());
    }

    /**
     * Expand <code>(a+b)^i</code> with <code>i</code> an integer number in the range
     * Integer.MIN_VALUE+1 to Integer.MAX_VALUE.
     *
     * @param powerAST
     * @return
     */
    private IExpr expandPowerNIL(final IAST powerAST) {
      return expandPowerNIL(powerAST, false);
    }

    /**
     * @param termOfSum <code>powerAST</code> is a term of a sum. For <code>Together</code>
     *        (<code>keepPolynomialDenominators</code>) only such a positive fractional power of a
     *        sum is split into <code>Sqrt(1+x/r)*(1+x/r)^2</code>, which lets it combine with the
     *        other powers of <code>1+x/r</code> in the sum. A factor or a whole expression
     *        <code>(1+x/r)^(5/2)</code> stays a power: multiplied out with the other factors the
     *        split form grows into a big sum, and <code>Together</code> puts the base over one
     *        denominator on its own.
     */
    private @AllowNIL IExpr expandPowerNIL(final IAST powerAST, boolean termOfSum) {
      IExpr base = powerAST.arg1();
      IExpr exponent = powerAST.arg2();
      IExpr temp = F.NIL;
      if (base.isPlusTimesPower()) {
        temp = expandAST((IAST) base);
        if (temp.isPresent()) {
          base = temp;
        }
      }
      if ((base.isPlus())) {
        if (exponent.isFraction() && (termOfSum || !keepPolynomialDenominators)) {
          IFraction fraction = (IFraction) exponent;
          if (fraction.isPositive()) {
            INumber floorPart = fraction.floorFraction().normalize();
            if (!floorPart.isZero()) {
              IFraction fractionalPart = fraction.fractionalPart();
              return expandAST(F.Times(F.Power(base, fractionalPart), F.Power(base, floorPart)));
            }
          }
        }

        int exp = exponent.toIntDefault();
        if (exp == Config.INVALID_INT) {
          addExpanded(powerAST);
          return F.NIL;
        }
        IAST plusAST = (IAST) base;
        if (exp < 0) {
          if (expandNegativePowers
              && !(keepPolynomialDenominators
                  && (isPolynomialInItsVariables(plusAST) || isPolynomialInFunctions(plusAST)))) {
            IExpr expanded = expandPower(plusAST, -exp);
            if (expanded.isPresent()) {
              return F.Power(expanded, F.CN1);
            }
          }
          addExpanded(powerAST);
          return F.NIL;
        }
        return expandPower(plusAST, exp);
      }
      if (temp.isPresent()) {
        temp = F.Power(base, exponent);
        addExpanded(temp);
        return temp;
      }
      addExpanded(powerAST);
      return F.NIL;
    }

    private @AllowNIL IExpr expandTimes(final IAST timesAST, EvalEngine engine) {
      IExpr result = timesAST.arg1();
      if (result.isPlusTimesPower()) {
        result = expandAST((IAST) result).orElse(result);
      }
      IExpr temp;
      boolean evaled = false;
      if (!isPatternFree(result)) {
        if (result.isPower()) {
          temp = expandPowerNIL((IAST) result);
          if (temp.isPresent()) {
            result = temp;
            evaled = true;
          }

        } else if (result.isPlus()) {
          temp = expandPlus((IAST) result);
          if (temp.isPresent()) {
            result = temp;
            evaled = true;
          }
        }
      }

      for (int i = 2; i < timesAST.size(); i++) {
        IExpr arg = timesAST.get(i);
        if (!isPatternFree(arg)) {
          if (arg.isPower()) {
            arg = expandPowerNIL((IAST) arg);
            if (arg.isNIL()) {
              arg = timesAST.get(i);
            } else {
              evaled = true;
            }
          } else if (arg.isPlus()) {
            arg = expandPlus((IAST) arg);
            if (arg.isNIL()) {
              arg = timesAST.get(i);
            } else {
              evaled = true;
            }
          }
        }
        result = expandTimesBinary(result, arg, engine);
      }
      if (!timesAST.equals(result)) {
        temp = EvalEngine.get().evaluateNIL(result);
        if (temp.isPresent()) {
          result = temp;
          evaled = true;
        }
      }
      if (!evaled && timesAST.equals(result)) {
        addExpanded(timesAST);
        return F.NIL;
      }
      return addExpanded(result);
    }

    private IExpr expandTimesBinary(final IExpr arg1, IExpr arg2, EvalEngine engine) {
      if ((arg1.isPlus() && !arg2.isPlus() && isPatternFree(arg1))
          || (arg2.isPlus() && !arg1.isPlus() && isPatternFree(arg2))) {
        // a sum free of the pattern stays a factor: Expand(a*(c+d), a) is a*(c+d)
        return binaryFlatTimes(arg1, arg2);
      }
      if (arg1.isPlus()) {
        if (!arg2.isPlus()) {
          return expandExprTimesPlus(arg2, (IAST) arg1, engine);
        }
        // assure Plus(...)
        final IAST ast1 = arg2.isPlus() ? (IAST) arg2 : F.Plus(arg2);
        // two sums free of the pattern stay an unexpanded product
        return expandPlusTimesPlus((IAST) arg1, ast1).orElseGet(() -> binaryFlatTimes(arg1, arg2));
      }
      if (arg2.isPlus()) {
        // the content of a sum is kept as a factor; a sign alone isn't: -1*(b+c)*d kept as a
        // factor doesn't cancel against the terms b*d and c*d of the same sum
        if (factorTerms && arg1.isExactNumber() && !arg1.isMinusOne() && !arg1.isOne()) {
          IExpr temp = S.FactorTerms.ofNIL(EvalEngine.get(), arg2);
          if (temp.isPresent()) {
            return F.Times(arg1, temp);
          }
        }
        return expandExprTimesPlus(arg1, (IAST) arg2, engine);
      }
      if (arg1.equals(arg2)) {
        return F.Power(arg1, F.C2);
      }
      // return binaryFlatTimesExpr(arg1, arg2, engine);
      return binaryFlatTimes(arg1, arg2);
    }

    /**
     * Check if the given expression doesn't contain the pattern. Heads count, as in
     * <code>FreeQ</code>: <code>Expand(expr, h)</code> expands the parts that contain an
     * <code>h(...)</code>.
     *
     * @param expression
     * @return
     */
    private boolean isPatternFree(IExpr expression) {
      return (matcher != null && expression.isFree(matcher, true));
    }

  }

  public static final IBuiltInSymbol reduceConstantTerm =
      F.localFunction("reduceConstantTerm", (c) -> {
        if (c.isNumber()) {
          return F.list(c, F.C1);
        }
        if (c.isTimes() && c.first().isNumber()) {
          return F.list(c.first(), c.rest().oneIdentity1());
        }
        return F.list(F.C1, c);
      });

  /** <code>q^exponent</code> for a negative exponent as well (a factor of a denominator). */
  private static IRational signedPower(IRational q, long exponent) {
    return exponent < 0 ? q.inverse().powerRational(-exponent) : q.powerRational(exponent);
  }

  /**
   * Append every symbol with the <code>Constant</code> attribute in <code>expr</code>, such as
   * <code>Pi</code>.
   */
  private static void collectConstantSymbols(IExpr expr, IASTAppendable symbols) {
    if (expr.isSymbol()) {
      if (((ISymbol) expr).isConstantAttribute() && !symbols.contains(expr)) {
        symbols.append(expr);
      }
    } else if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        collectConstantSymbols(arg, symbols);
      }
    }
  }

  private static void addSquareFreeFactor(Map<IExpr, Long> factorMap, IExpr factor, long exponent) {
    factorMap.merge(factor, exponent, Long::sum);
  }

  private static boolean appendPlus(IASTAppendable ast, IExpr expr) {
    if (ast.head() == S.Plus && expr.head() == S.Plus) {
      return ast.appendArgs((IAST) expr);
    }
    return ast.append(expr);
  }


  public static void calculateNumeratorGCD(IExpr arg, int position, IASTAppendable numeratorPlus,
      IInteger gcd, boolean[] error) {
    if (!error[0]) {
      if (arg.isInteger()) {
        numeratorPlus.set(position, ((IInteger) arg).div(gcd));
        return;
      } else if (arg.isTimes()) {
        IExpr arg1 = arg.first();
        if (arg1.isInteger()) {
          IInteger factor = ((IInteger) arg1).div(gcd);
          if (factor.isOne()) {
            IASTMutable times = ((IAST) arg).removeAtCopy(1);
            numeratorPlus.set(position, times.oneIdentity1());
            return;
          } else {
            IASTMutable times = ((IAST) arg).copy();
            times.set(1, factor);
            numeratorPlus.set(position, times);
            return;
          }
        } else if (arg1.isComplex()) {
          IComplex cmp = ((IComplex) arg1);
          if (cmp.re().isInteger() && cmp.im().isInteger()) {
            IInteger factorRe = ((IInteger) cmp.re()).div(gcd);
            IInteger factorIm = ((IInteger) cmp.im()).div(gcd);
            IASTMutable times = ((IAST) arg).copy();
            times.set(1, F.CC(factorRe, factorIm));
            numeratorPlus.set(position, times);
            return;
          }
        }
      }
      error[0] = true;
    }
  }

  /**
   * Return the result divided by the gcd value.
   *
   * @param numeratorPlus a <code>Plus[...]</code> expression as the numerator
   * @param denominatorInt an integer value for the denominator
   * @param gcd the integer gcd value
   * @return {@link Optional#empty()} if evaluation wasn't possible
   */
  public static Optional<IExpr[]> calculatePlusIntegerGCD(IASTAppendable numeratorPlus,
      IInteger denominatorInt, IInteger gcd) {
    boolean[] error = new boolean[] {false};
    numeratorPlus
        .forEach((IExpr x, int i) -> calculateNumeratorGCD(x, i, numeratorPlus, gcd, error));
    if (error[0]) {
      return Optional.empty();
    }
    IExpr[] result = new IExpr[3];
    result[0] = F.C1;
    result[1] = numeratorPlus;
    result[2] = denominatorInt.div(gcd);
    return Optional.of(result);
  }

  /**
   * A factored power of a product as the product of the powers: <code>x^2*(5+5*x-x^2)^2</code> for
   * <code>(x*(5+5*x-x^2))^2</code>, so that each factor can cancel.
   */
  private static IExpr powerOfProductFactors(IExpr factored) {
    IAST factors = factored.isTimes() ? (IAST) factored : F.Times(factored);
    if (!factors.exists(x -> x.isPower() && x.base().isTimes() && x.exponent().isInteger())) {
      return factored;
    }
    IASTAppendable result = F.TimesAlloc(factors.argSize() + 4);
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.base().isTimes() && factor.exponent().isInteger()) {
        for (IExpr base : (IAST) factor.base()) {
          result.append(F.Power(base, factor.exponent()));
        }
      } else {
        result.append(factor);
      }
    }
    return EvalEngine.get().evaluate(result);
  }

  /**
   * Whether <code>expr</code> has no radical of a rational number. <code>Factor</code> takes such a
   * radical for a generator, so its factors miss the ones the radical's minimal polynomial gives;
   * the GCD over the number field finds those.
   */
  private static boolean isRadicalFree(IExpr expr) {
    return expr.isFree(x -> x.isRationalRadical(), false) || new VariablesSet(expr).size() == 0;
  }

  private static boolean isSumOrPowerOfSum(IExpr expr) {
    return expr.isPlus() || (expr.isPower() && expr.base().isPlus());
  }

  /** A sum, or a product with a sum: {@link #cancelCommonFactors(IExpr, IExpr)} factors it. */
  private static boolean isFactorCandidate(IExpr expr) {
    return isSumOrPowerOfSum(expr)
        || (expr.isTimes() && expr.exists(AlgebraUtil::isSumOrPowerOfSum));
  }

  /**
   * The degree from which a numerator and a denominator with rational coefficients are divided by
   * their greatest common divisor instead of being factored: factoring a dense polynomial of degree
   * 400 did not end in two minutes, its modular GCD takes milliseconds.
   */
  public static final int CANCEL_FACTOR_DEGREE = 32;

  /** Numerator and denominator over the integers, see {@link #rationalQuotients(IExpr, IExpr)}. */
  private static final class RationalQuotients {
    /** <code>true</code> if nothing cancels, neither a polynomial nor a number */
    final boolean coprime;
    /** <code>true</code> if a polynomial has a degree of {@link #CANCEL_FACTOR_DEGREE} or more */
    final boolean large;
    private final JASConvert<BigRational> jas;
    private final IRational content;
    private final GenPolynomial<BigRational> numeratorQuotient;
    private final GenPolynomial<BigRational> denominatorQuotient;

    RationalQuotients(boolean coprime, boolean large, JASConvert<BigRational> jas,
        IRational content, GenPolynomial<BigRational> numeratorQuotient,
        GenPolynomial<BigRational> denominatorQuotient) {
      this.coprime = coprime;
      this.large = large;
      this.jas = jas;
      this.content = content;
      this.numeratorQuotient = numeratorQuotient;
      this.denominatorQuotient = denominatorQuotient;
    }

    /** The numerator divided by the GCD, built only when it is used. */
    IExpr numerator() {
      return EvalEngine.get()
          .evaluate(F.Times(content.numerator(), jas.rationalPoly2Expr(numeratorQuotient, false)));
    }

    /** The denominator divided by the GCD, built only when it is used. */
    IExpr denominator() {
      return EvalEngine.get().evaluate(
          F.Times(content.denominator(), jas.rationalPoly2Expr(denominatorQuotient, false)));
    }
  }

  /** {@link #rationalQuotients(IExpr, IExpr)} if both sides are factored in a cancellation. */
  private static RationalQuotients candidateQuotients(IExpr numerator, IExpr denominator) {
    return isFactorCandidate(numerator) && isFactorCandidate(denominator)
        ? rationalQuotients(numerator, denominator)
        : null;
  }

  /**
   * Numerator and denominator of a fraction of polynomials with rational coefficients divided by
   * their greatest common divisor, without a factorization.
   *
   * @return <code>null</code> if they are no polynomials with rational coefficients, an empty array
   *         if nothing cancels, otherwise the two quotients
   */
  public static IExpr[] cancelByGCD(IExpr numerator, IExpr denominator) {
    RationalQuotients quotients = rationalQuotients(numerator, denominator);
    if (quotients == null) {
      return null;
    }
    return quotients.coprime ? new IExpr[0]
        : new IExpr[] {quotients.numerator(), quotients.denominator()};
  }

  /** The largest exponent of a sum which is multiplied out in {@link #rationalQuotients}. */
  private static final int MAX_EXPANDED_EXPONENT = 20000;

  /** Whether the expression has a power like <code>(1+x)^1000000</code>. */
  private static boolean hasLargePowerOfSum(IExpr expr) {
    return expr.has(x -> x.isPower() && x.base().isPlus() && x.exponent().isInteger()
        && ((IInteger) x.exponent()).abs().isGT(F.ZZ(MAX_EXPANDED_EXPONENT)), false);
  }

  /**
   * Numerator and denominator divided by their greatest common divisor, taken by the modular GCD
   * over the integers.
   *
   * @return <code>null</code> if one of them is no polynomial with rational coefficients
   */
  private static RationalQuotients rationalQuotients(IExpr numerator, IExpr denominator) {
    if (hasLargePowerOfSum(numerator) || hasLargePowerOfSum(denominator)) {
      return null;
    }
    if (!numerator.isFree(x -> x instanceof IComplex || x.isInexactNumber(), false)
        || !denominator.isFree(x -> x instanceof IComplex || x.isInexactNumber(), false)) {
      return null;
    }
    VariablesSet eVar = new VariablesSet(numerator);
    eVar.addVarList(denominator);
    if (eVar.size() == 0) {
      return null;
    }
    try {
      JASConvert<BigRational> jas =
          new JASConvert<BigRational>(eVar.getVarList(), BigRational.ZERO, TermOrderByName.INVLEX);
      GenPolynomial<BigRational> p1 = jas.expr2JAS(numerator, false);
      GenPolynomial<BigRational> p2 = p1 == null ? null : jas.expr2JAS(denominator, false);
      if (p2 == null || p1.isZERO() || p2.isZERO()) {
        return null;
      }
      Object[] terms1 = jas.factorTerms(p1);
      Object[] terms2 = jas.factorTerms(p2);
      @SuppressWarnings("unchecked")
      GenPolynomial<BigInteger> q1 = (GenPolynomial<BigInteger>) terms1[2];
      @SuppressWarnings("unchecked")
      GenPolynomial<BigInteger> q2 = (GenPolynomial<BigInteger>) terms2[2];
      // p_i = (gcd_i/lcm_i)*q_i with primitive integer polynomials q_i
      java.math.BigInteger gcd1 = (java.math.BigInteger) terms1[0];
      java.math.BigInteger lcm1 = (java.math.BigInteger) terms1[1];
      java.math.BigInteger gcd2 = (java.math.BigInteger) terms2[0];
      java.math.BigInteger lcm2 = (java.math.BigInteger) terms2[1];
      IRational content = F.fraction(gcd1, lcm1).divideBy(F.fraction(gcd2, lcm2)).normalize();
      boolean large = p1.degree() >= CANCEL_FACTOR_DEGREE || p2.degree() >= CANCEL_FACTOR_DEGREE;
      GenPolynomial<BigInteger> gcd = UnivariateModularGCD.gcd(q1, q2, EvalEngine.get());
      if (gcd == null) {
        if (p1.degree() > UnivariateModularGCD.DENSE_DEGREE_LIMIT
            || p2.degree() > UnivariateModularGCD.DENSE_DEGREE_LIMIT) {
          return null;
        }
        gcd = GCDFactory.getImplementation(BigInteger.ONE).gcd(q1, q2);
      }
      if (gcd.isConstant()) {
        if (lcm1.equals(java.math.BigInteger.ONE) && lcm2.equals(java.math.BigInteger.ONE)
            && gcd1.gcd(gcd2).equals(java.math.BigInteger.ONE)) {
          return new RationalQuotients(true, large, jas, content, null, null);
        }
      }
      // the primitive gcd divides the primitive q_i over the integers, but JAS divides exactly over
      // the rationals only: a leading coefficient 2 of the gcd is no unit of the integers
      GenPolynomial<BigRational> g = PolyUtil.<BigRational>fromIntegerCoefficients(p1.ring, gcd);
      GenPolynomial<BigRational> r1 = PolyUtil.<BigRational>fromIntegerCoefficients(p1.ring, q1);
      GenPolynomial<BigRational> r2 = PolyUtil.<BigRational>fromIntegerCoefficients(p1.ring, q2);
      if (p1.ring.nvar == 1 && (p1.degree() > UnivariateModularGCD.DENSE_DEGREE_LIMIT
          || p2.degree() > UnivariateModularGCD.DENSE_DEGREE_LIMIT)) {
        // a division which takes a step for every degree would not end
        r1 = UnivariateModularGCD.sparseQuotient(r1, g, EvalEngine.get());
        r2 = UnivariateModularGCD.sparseQuotient(r2, g, EvalEngine.get());
      } else {
        r1 = r1.divide(g);
        r2 = r2.divide(g);
      }
      if (gcd.isConstant() && gcd1.signum() < 0 && gcd2.signum() < 0) {
        // only numbers cancel: both signs as written, (2-4*x)/(2-2*x) is (1-2*x)/(1-x)
        r1 = r1.negate();
        r2 = r2.negate();
      }
      return new RationalQuotients(false, large, jas, content, r1, r2);
    } catch (JASConversionException | ArithmeticException e) {
      return null;
    }
  }

  /** A factor <code>form^exponent</code> of a product, with its polynomial. */
  private static final class BasisPiece {
    GenPolynomial<BigRational> polynomial;
    IExpr form;
    long exponent;

    BasisPiece(GenPolynomial<BigRational> polynomial, IExpr form, long exponent) {
      this.polynomial = polynomial;
      this.form = form;
      this.exponent = exponent;
    }
  }

  /**
   * Cancel the common factors of two products of polynomials with rational coefficients without a
   * factorization into irreducibles: a factor of one side which has a GCD with a factor of the
   * other side is split into the GCD and the quotient, until the factors of the two sides are equal
   * or coprime. A factor which shares nothing keeps its form:
   * <code>(4*x^4+2*x^3)/((3*x-x^3+2*x^2)^2*(2*x+1)^2)</code> is
   * <code>(2*x)/((1+2*x)*(-3-2*x+x^2)^2)</code>.
   *
   * @return the pair <code>{numerator, denominator}</code>, {@link F#NIL} if nothing cancels, or
   *         <code>null</code> if a factor is no polynomial with rational coefficients
   */
  private static @AllowNIL IAST cancelOverCoprimeBasis(IExpr numerator, IExpr denominator) {
    VariablesSet eVar = new VariablesSet(numerator);
    eVar.addVarList(denominator);
    try {
      JASConvert<BigRational> jas =
          new JASConvert<BigRational>(eVar.getVarList(), BigRational.ZERO, TermOrderByName.INVLEX);
      BigRational[] content = {BigRational.ONE, BigRational.ONE};
      List<List<BasisPiece>> sides = new ArrayList<List<BasisPiece>>(2);
      IExpr[] products = {numerator, denominator};
      for (int k = 0; k < 2; k++) {
        List<BasisPiece> pieces = new ArrayList<BasisPiece>();
        IAST factors = products[k].isTimes() ? (IAST) products[k] : F.Times(products[k]);
        for (IExpr factor : factors) {
          IExpr base = factor;
          long exponent = 1L;
          if (factor.isPower() && factor.exponent().isInteger()) {
            exponent = factor.exponent().toLongDefault(-1L);
            base = factor.base();
          }
          GenPolynomial<BigRational> p = exponent < 1L ? null : jas.expr2JAS(base, false);
          if (p == null) {
            return null;
          }
          if (p.isConstant()) {
            content[k] = content[k].multiply(p.leadingBaseCoefficient().power(exponent));
          } else {
            // a sum with a numeric content is written as its primitive part: 4+2*s^2 is
            // 2*(2+s^2), so that the content can cancel
            GenPolynomial<BigRational> primitive = primitivePart(jas, p);
            if (primitive.equals(p)) {
              pieces.add(new BasisPiece(p, base, exponent));
            } else {
              content[k] = content[k].multiply(p.leadingBaseCoefficient()
                  .divide(primitive.leadingBaseCoefficient()).power(exponent));
              pieces.add(new BasisPiece(primitive,
                  EvalEngine.get().evaluate(jas.rationalPoly2Expr(primitive, false)), exponent));
            }
          }
        }
        sides.add(pieces);
      }
      GreatestCommonDivisor<BigRational> gcdEngine = GCDFactory.getImplementation(BigRational.ONE);
      boolean split = true;
      while (split) {
        split = false;
        search: for (int i = 0; i < sides.get(0).size(); i++) {
          for (int j = 0; j < sides.get(1).size(); j++) {
            EvalEngine.get().checkTimeLimit();
            BasisPiece a = sides.get(0).get(i);
            BasisPiece b = sides.get(1).get(j);
            if (a.polynomial.equals(b.polynomial)) {
              continue;
            }
            GenPolynomial<BigRational> g = gcdEngine.gcd(a.polynomial, b.polynomial);
            if (g.isConstant()) {
              continue;
            }
            g = primitivePart(jas, g);
            splitPiece(jas, sides.get(0), i, g, content, 0);
            splitPiece(jas, sides.get(1), j, g, content, 1);
            split = true;
            break search;
          }
        }
      }
      boolean cancelled = false;
      for (BasisPiece a : sides.get(0)) {
        for (BasisPiece b : sides.get(1)) {
          if (a.exponent > 0 && b.exponent > 0 && a.polynomial.equals(b.polynomial)) {
            long common = Math.min(a.exponent, b.exponent);
            a.exponent -= common;
            b.exponent -= common;
            cancelled = true;
          }
        }
      }
      if (!cancelled && (content[0].isONE() || content[1].isONE())) {
        return F.NIL;
      }
      // the numbers of both sides in front of the numerator
      content[0] = content[0].divide(content[1]);
      content[1] = BigRational.ONE;
      IExpr[] result = new IExpr[2];
      for (int k = 0; k < 2; k++) {
        IASTAppendable product = F.TimesAlloc(sides.get(k).size() + 1);
        if (!content[k].isONE()) {
          product.append(F.QQ(content[k].numerator(), content[k].denominator()));
        }
        for (BasisPiece piece : sides.get(k)) {
          if (piece.exponent > 0) {
            product.append(
                piece.exponent == 1L ? piece.form : F.Power(piece.form, F.ZZ(piece.exponent)));
          }
        }
        result[k] = product.oneIdentity1();
      }
      return F.pair(result[0], result[1]);
    } catch (JASConversionException | ArithmeticException e) {
      return null;
    }
  }

  /**
   * Replace <code>pieces[i]</code>, which the primitive polynomial <code>g</code> divides, by
   * <code>g</code> and the primitive quotient; their constant goes to <code>content[k]</code>.
   */
  private static void splitPiece(JASConvert<BigRational> jas, List<BasisPiece> pieces, int i,
      GenPolynomial<BigRational> g, BigRational[] content, int k) {
    BasisPiece piece = pieces.get(i);
    FactorSplit split = new FactorSplit(jas, piece.polynomial, g);
    content[k] = content[k].multiply(split.content.power(piece.exponent));
    EvalEngine engine = EvalEngine.get();
    pieces.set(i, new BasisPiece(split.divisor,
        engine.evaluate(jas.rationalPoly2Expr(split.divisor, false)), piece.exponent));
    if (!split.rest.isConstant()) {
      pieces.add(new BasisPiece(split.rest,
          engine.evaluate(jas.rationalPoly2Expr(split.rest, false)), piece.exponent));
    }
  }

  /**
   * A polynomial <code>b</code> as <code>content*divisor*rest</code> with the primitive part of a
   * divisor <code>g</code> and the primitive quotient, so that the factors are exactly the
   * polynomials their forms show and the constant is kept.
   */
  static final class FactorSplit {
    final GenPolynomial<BigRational> divisor;
    final GenPolynomial<BigRational> rest;
    final BigRational content;

    FactorSplit(JASConvert<BigRational> jas, GenPolynomial<BigRational> b,
        GenPolynomial<BigRational> g) {
      divisor = primitivePart(jas, g);
      rest = primitivePart(jas, b.divide(divisor));
      content = b.leadingBaseCoefficient().divide(divisor.multiply(rest).leadingBaseCoefficient());
    }
  }

  /** <code>p</code> with coprime integer coefficients and a positive leading coefficient. */
  static GenPolynomial<BigRational> primitivePart(JASConvert<BigRational> jas,
      GenPolynomial<BigRational> p) {
    Object[] terms = jas.factorTerms(p);
    // p = (gcd/lcm)*q with the primitive integer polynomial q
    GenPolynomial<BigRational> q = p.multiply(
        BigRational.reduction((java.math.BigInteger) terms[1], (java.math.BigInteger) terms[0]));
    return q.leadingBaseCoefficient().signum() < 0 ? q.negate() : q;
  }

  /**
   * Evaluate <code>ast</code> with a symbol in place of every string which is a term, factor or
   * base in one of its arguments: <code>"a"</code> is a generator of a polynomial like any symbol.
   * The arguments of other functions keep their strings: <code>f("a")</code> is a generator of its
   * own.
   *
   * @return {@link F#NIL} if no argument has such a string, or if nothing was evaluated
   */
  public static @AllowNIL IExpr evaluateWithStringGenerators(IAST ast, EvalEngine engine) {
    final Map<IExpr, IExpr> generators = new LinkedHashMap<IExpr, IExpr>();
    for (IExpr arg : ast) {
      collectStringGenerators(arg, generators);
    }
    if (generators.isEmpty()) {
      return F.NIL;
    }
    final Map<IExpr, IExpr> strings = new HashMap<IExpr, IExpr>();
    generators.forEach((string, symbol) -> strings.put(symbol, string));
    IExpr result =
        engine.evaluate(ast.map(arg -> replaceStringGenerators(arg, generators)));
    result = engine.evaluate(F.subst(result, x -> strings.getOrDefault(x, F.NIL)));
    return result.equals(ast) || result.head().equals(ast.head()) ? F.NIL : result;
  }

  private static boolean isPolynomialOperation(IExpr expr) {
    return expr.isPlus() || expr.isTimes() || expr.isPower();
  }

  /** Give every string which is an operand of a sum, product or power a symbol. */
  private static void collectStringGenerators(IExpr expr, Map<IExpr, IExpr> generators) {
    final boolean operation = isPolynomialOperation(expr);
    if (operation || expr.isList()) {
      for (IExpr arg : (IAST) expr) {
        if (operation && arg.isString()) {
          generators.computeIfAbsent(arg, s -> F.Dummy("s" + (generators.size() + 1)));
        } else {
          collectStringGenerators(arg, generators);
        }
      }
    }
  }

  /** Replace the strings outside of the arguments of other functions. */
  private static IExpr replaceStringGenerators(IExpr expr, Map<IExpr, IExpr> generators) {
    if (expr.isString()) {
      return generators.getOrDefault(expr, expr);
    }
    return isPolynomialOperation(expr) || expr.isList()
        ? ((IAST) expr).map(arg -> replaceStringGenerators(arg, generators))
        : expr;
  }

  /**
   * Cancel common factors in numerator and denominator.
   * 
   * @param numerator
   * @param denominator
   * @return a {@link IAST} list <code>{numerator, denominator}</code> with common factors canceled
   *         out or {@link F#NIL} if no cmmon factors were found
   */
  public static IAST cancelCommonFactors(IExpr numerator, IExpr denominator) {
    return cancelCommonFactors(numerator, denominator, candidateQuotients(numerator, denominator));
  }

  /**
   * @param quotients the {@link #candidateQuotients(IExpr, IExpr)} of the two sides, computed once
   *        by the caller
   */
  private static @AllowNIL IAST cancelCommonFactors(IExpr numerator, IExpr denominator,
      RationalQuotients quotients) {
    // one GCD tells whether anything cancels, before both sides are factored
    if (quotients != null) {
      if (quotients.coprime) {
        return F.NIL;
      }
      if (quotients.large) {
        return F.pair(quotients.numerator(), quotients.denominator());
      }
      // products keep their factors, split only as far as GCDs require
      if (!numerator.isPlus() || !denominator.isPlus()) {
        IAST cancelled = cancelOverCoprimeBasis(numerator, denominator);
        if (cancelled != null) {
          return cancelled;
        }
      }
    }
    IExpr numer = numerator;
    // a power of a sum hides its factors as well: (5*x+5*x^2-x^3)^2 has the factor x^2
    if (isFactorCandidate(numerator)) {
      if (VariablesSet.isMultivariate(numerator, 3) && isRadicalFree(numerator)) {
        numer = powerOfProductFactors(S.Factor.of(numerator));
      }
    } else if (numerator.isSymbol() //
        || (numerator.isPower() && numerator.first().isSymbol())) {
      numer = F.Times(numerator);
    }

    IExpr denom = denominator;
    if (isFactorCandidate(denominator)) {
      if (VariablesSet.isMultivariate(denominator, 3) && isRadicalFree(denominator)) {
        denom = powerOfProductFactors(S.Factor.of(denominator));
      }
    } else if (denominator.isSymbol() //
        || (denominator.isPower() && denominator.first().isSymbol())) {
      denom = F.Times(denominator);
    }

    if (numer.isTimes() || denom.isTimes()) {
      IAST p0Times = AbstractFunctionEvaluator.getNegativePlusInTimes(numer);
      IAST p1Times = AbstractFunctionEvaluator.getNegativePlusInTimes(denom);

      // Optimized: Avoid IASTAppendable.remove() which causes O(N^2) array shifting overhead.
      // Use local arrays to track remaining terms.
      int p0ArgSize = p0Times.argSize();
      int p1ArgSize = p1Times.argSize();

      IExpr[] t0Args = new IExpr[p0ArgSize + 1];
      for (int i = 1; i <= p0ArgSize; i++) {
        t0Args[i] = p0Times.get(i);
      }

      IExpr[] t1Args = new IExpr[p1ArgSize + 1];
      for (int i = 1; i <= p1ArgSize; i++) {
        t1Args[i] = p1Times.get(i);
      }

      boolean evaled = false;
      IASTAppendable commonFactors = F.NIL;

      for (int i = 1; i <= p0ArgSize; i++) {
        if (t0Args[i] == null)
          continue;

        for (int j = 1; j <= p1ArgSize; j++) {
          if (t1Args[j] == null)
            continue;

          if (t0Args[i].equals(t1Args[j])) {
            if (EvalEngine.get().isTraceLevel(StepLevel.ALGEBRA)) {
              if (commonFactors.isNIL()) {
                commonFactors = F.TimesAlloc(p0ArgSize + 1);
              }
              commonFactors.append(t0Args[i]);
            }

            // equal numbers alone are no cancellation: they combine in the product anyway, and the
            // factored sides would replace the forms of the fraction. A sign on both sides comes
            // from the normal form of their sums.
            if (!t0Args[i].isNumber() || (t0Args[i].isReal() && !t0Args[i].isMinusOne())) {
              evaled = true;
            }
            t0Args[i] = null;
            t1Args[j] = null;
            break; // completely cancelled, move to next numerator term
          } else if (t0Args[i].isPower() || t1Args[j].isPower()) {
            final IExpr t0Base = t0Args[i].isPower() ? t0Args[i].base() : t0Args[i];
            final IExpr t0Exponent = t0Args[i].isPower() ? t0Args[i].exponent() : F.C1;

            final IExpr t1Base = t1Args[j].isPower() ? t1Args[j].base() : t1Args[j];
            final IExpr t1Exponent = t1Args[j].isPower() ? t1Args[j].exponent() : F.C1;

            if (t0Exponent.isReal() && t1Exponent.isReal() && t0Base.equals(t1Base)) {
              IReal exp0 = (IReal) t0Exponent;
              IReal exp1 = (IReal) t1Exponent;

              if (exp0.isGE(exp1)) {
                IReal subtracted = exp0.subtractFrom(exp1);
                if (subtracted.isZero()) {
                  t0Args[i] = null;
                } else {
                  t0Args[i] = F.Power(t0Base, subtracted);
                }
                t1Args[j] = null;

                if (EvalEngine.get().isTraceLevel(StepLevel.ALGEBRA)) {
                  if (commonFactors.isNIL()) {
                    commonFactors = F.TimesAlloc(p0ArgSize + 1);
                  }
                  commonFactors.append(F.Power(t0Base, exp1));
                }
              } else {
                IReal subtracted = exp1.subtractFrom(exp0);
                t0Args[i] = null;
                t1Args[j] = F.Power(t1Base, subtracted);

                if (EvalEngine.get().isTraceLevel(StepLevel.ALGEBRA)) {
                  if (commonFactors.isNIL()) {
                    commonFactors = F.TimesAlloc(p0ArgSize + 1);
                  }
                  commonFactors.append(F.Power(t0Base, exp0));
                }
              }
              evaled = true;
              if (t0Args[i] == null) {
                break; // move to next numerator term if this one is fully cancelled
              }
            }
          }
        }
      }

      if (evaled) {
        // Collect surviving factors into appropriately sized buffers
        IASTAppendable t0Final = F.TimesAlloc(p0ArgSize + 1);
        for (int i = 1; i <= p0ArgSize; i++) {
          if (t0Args[i] != null)
            t0Final.append(t0Args[i]);
        }

        IASTAppendable t1Final = F.TimesAlloc(p1ArgSize + 1);
        for (int j = 1; j <= p1ArgSize; j++) {
          if (t1Args[j] != null)
            t1Final.append(t1Args[j]);
        }

        IExpr p0Result = t0Final.oneIdentity1();
        IExpr p1Result = t1Final.oneIdentity1();

        if (EvalEngine.get().isTraceLevel(StepLevel.ALGEBRA)) {
          if (!numer.equals(numerator)) {
            EvalEngine.get().addTraceStep(StepLevel.ALGEBRA, F.Divide(numerator, denominator),
                F.Divide(numer, denominator), F.List(S.Cancel, F.$str("Factor"), numerator, numer));
          }
          if (!denom.equals(denominator)) {
            EvalEngine.get().addTraceStep(StepLevel.ALGEBRA, F.Divide(numer, denominator),
                F.Divide(numer, denom), F.List(S.Cancel, F.$str("Factor"), denominator, denom));
          }
          EvalEngine.get().addTraceStep(StepLevel.ALGEBRA, F.Divide(numer, denom),
              F.Divide(p0Result, p1Result),
              F.List(S.Cancel, F.$str("CancelCommonFactors"), commonFactors));
        }
        return F.pair(p0Result, p1Result);
      }
    }
    return F.NIL;
  }

  /**
   * @param powerTimesAST an <code>Times[...] or Power[...]</code> AST, where common factors should
   *        be canceled out.
   * @return {@link F#NIL} is no evaluation was possible
   * @throws JASConversionException
   */
  public static @AllowNIL IExpr cancelFractionalParts(IExpr powerTimesAST) throws JASConversionException {
    Optional<IExpr[]> parts = fractionalParts(powerTimesAST, false);
    IExpr cancelResult = F.NIL;
    if (parts.isPresent()) {
      IExpr numerator = parts.get()[0];
      IExpr denominator = parts.get()[1];
      // the GCD of two polynomials with rational coefficients is taken once: if nothing cancels or
      // the quotients by it are taken, no GCD below is computed again
      RationalQuotients quotients = candidateQuotients(numerator, denominator);
      if (numerator.isPlus() || numerator.isTimes() || denominator.isPlus()
          || denominator.isTimes()) {
        IAST temp = cancelCommonFactors(numerator, denominator, quotients);
        if (temp.isPresent()) {
          numerator = temp.first();
          denominator = temp.second();
          cancelResult = F.Divide(temp.first(), temp.second());
        }
      }
      if (quotients != null && (quotients.coprime || quotients.large)) {
        return cancelResult;
      }

      if (numerator.isPlus() && denominator.isPlus()) {
        // VariablesSet eVar = new VariablesSet(powerTimesAST);
        // IASTAppendable variables = eVar.getVarList();
        IAST numParts = numerator.partitionPlus(x -> isPolynomial(x), F.C0, F.C1, S.List);
        IAST denParts = denominator.partitionPlus(x -> isPolynomial(x), F.C0, F.C1, S.List);
        if (denParts.isPresent() && !denParts.arg1().isOne()) {
          Optional<IExpr[]> result = cancelGCD(numParts.arg1(), denParts.arg1());
          if (result.isPresent()) {
            IExpr[] elements = result.get();
            return F.Times(elements[0], elements[1], numParts.arg2(),
                F.Power(F.Times(elements[2], denParts.arg2()), F.CN1));
          }
        }
      } else if (numerator.isPlus()
          && (denominator.isTimes() || denominator.isPower() || denominator.isSymbol())) {
        // Cancel a common polynomial factor between a Plus numerator and a Times/Power/Symbol
        // denominator, e.g. Together(x*(1/x + 1/y)) -> (x^2 + x*y)/(x*y) -> (x + y)/y.
        // A bare symbol denominator has to be included here: cancelCommonFactors() above only
        // factors the numerator for up to 3 variables, so e.g. (b*x+c*x^2+d*x^3)/x would
        // otherwise not cancel at all.
        IAST numParts = numerator.partitionPlus(x -> isPolynomial(x), F.C0, F.C1, S.List);
        if (numParts.arg1().isPlus()) {
          Optional<IExpr[]> result = cancelGCD(numParts.arg1(), denominator);
          if (result.isPresent()) {
            IExpr[] elements = result.get();
            return F.Times(elements[0], elements[1], numParts.arg2(), F.Power(elements[2], F.CN1));
          }
        }
      }
    }
    return cancelResult;
  }

  /**
   * Calculate the 3 elements result array
   *
   * <pre>
   * [
   *   commonFactor,
   *   numeratorPolynomial.divide(gcd(numeratorPolynomial, denominatorPolynomial)),
   *   denominatorPolynomial.divide(gcd(numeratorPolynomial, denominatorPolynomial))
   * ]
   * </pre>
   *
   * for the given expressions <code>numeratorPolynomial</code> and <code>denominatorPolynomial
   * </code>.
   *
   * @param numerator an expression which should be converted to JAS polynomial (using
   *        substitutions)
   * @param denominator a expression which could be converted to JAS polynomial (using
   *        substitutions)
   * @return {@link Optional#empty()} if the expressions couldn't be converted to JAS polynomials,
   *         gcd equals 1 or an argument is larger than {@link Config#MAX_CANCEL_GCD_LEAFCOUNT}
   * @throws JASConversionException
   */
  public static Optional<IExpr[]> cancelGCD(final IExpr numerator, final IExpr denominator)
      throws JASConversionException {
    final EvalEngine engine = EvalEngine.get();
    final boolean expandCoefficientsMode = engine.isExpandCoefficientsMode();
    try {
      // Every pseudo-remainder step of the JAS subresultant loop multiplies a polynomial
      // coefficient by a Plus expression. Ordinary evaluation does not distribute Times over Plus -
      // that is Expand's job - so without this mode a coefficient such as
      // 11+10*Sqrt(2)-2*Sqrt(2)*(6+2*Sqrt(2)), which is 3-2*Sqrt(2), grows syntactically once per
      // iteration and never collapses, and the cancelled fraction comes back as a page of nested
      // fractions. See IExpr#multiply(IExpr).
      engine.setExpandCoefficientsMode(true);
      return cancelGCDPolynomials(numerator, denominator);
    } finally {
      engine.setExpandCoefficientsMode(expandCoefficientsMode);
    }
  }

  /**
   * The greatest common divisor of two polynomials one of which is a single term: the smallest
   * exponent of each variable. The coefficients are inexact, so that they have no common content.
   *
   * @return <code>null</code> if both polynomials have more than one term
   */
  private static GenPolynomial<IExpr> monomialGCD(GenPolynomial<IExpr> p1,
      GenPolynomial<IExpr> p2) {
    if (p1.length() != 1 && p2.length() != 1) {
      return null;
    }
    if (p1.isZERO() || p2.isZERO()) {
      return null;
    }
    ExpVector exponents = p1.leadingExpVector();
    for (ExpVector e : p1.getMap().keySet()) {
      exponents = exponents.gcd(e);
    }
    for (ExpVector e : p2.getMap().keySet()) {
      exponents = exponents.gcd(e);
    }
    return new GenPolynomial<IExpr>(p1.ring, p1.ring.coFac.getONE(), exponents);
  }

  /**
   * The greatest common divisor over inexact coefficients, where the terms of a remainder sequence
   * swell with the number of variables, by way of the common variables: a divisor of
   * <code>p2</code> has no other variables than <code>p2</code>, so that it divides <code>p1</code>
   * only if it divides each coefficient of <code>p1</code> as a polynomial in its remaining
   * variables. The coefficients are much smaller than <code>p1</code>, and the first one coprime to
   * <code>p2</code> ends the loop.
   */
  private static GenPolynomial<IExpr> inexactCoefficientGCD(GenPolynomial<IExpr> p1,
      GenPolynomial<IExpr> p2, GreatestCommonDivisor<IExpr> gcdEngine) {
    if (p1.isZERO() || p2.isZERO()) {
      return gcdEngine.gcd(p1, p2);
    }
    final GenPolynomial<IExpr> common = monomialGCD(p1, p2);
    if (common != null) {
      return common;
    }
    final List<GenPolynomial<IExpr>> parts = new ArrayList<GenPolynomial<IExpr>>();
    coefficients(p1, usedVariables(p2), parts);
    coefficients(p2, usedVariables(p1), parts);
    if (parts.size() == 2) {
      return remainderSequenceGCD(p1, p2, gcdEngine);
    }
    parts.sort((a, b) -> Integer.compare(a.length(), b.length()));
    GenPolynomial<IExpr> gcd = parts.get(0).monic();
    final EvalEngine engine = EvalEngine.get();
    for (int i = 1; i < parts.size() && !gcd.isConstant(); i++) {
      engine.checkTimeLimit();
      if (gcd.length() > 1 && inexactQuotient(parts.get(i), gcd) != null) {
        // a remainder sequence would take the rounding error for a remainder
        continue;
      }
      final GenPolynomial<IExpr> monomial = monomialGCD(gcd, parts.get(i));
      gcd = monomial != null ? monomial : remainderSequenceGCD(gcd, parts.get(i), gcdEngine);
    }
    return gcd.isConstant() ? p1.ring.getONE() : gcd;
  }

  /** The decimal logarithm of coefficients whose products stay in the range of machine numbers. */
  private static final double MAX_COEFFICIENT_MAGNITUDE = 30.0;

  /**
   * The greatest common divisor from the remainder sequence. The products of very large or very
   * small coefficients are beyond the range of machine numbers, so these polynomials are divided by
   * their leading coefficients.
   */
  private static GenPolynomial<IExpr> remainderSequenceGCD(GenPolynomial<IExpr> p1,
      GenPolynomial<IExpr> p2, GreatestCommonDivisor<IExpr> gcdEngine) {
    final int variables = countVariables(p1, p2);
    if (variables == 1) {
      return univariateGCD(p1, p2);
    }
    if (variables > 1 && isCoprimeAtPoint(p1, p2)) {
      return p1.ring.getONE();
    }
    return isExtreme(p1) || isExtreme(p2) ? gcdEngine.gcd(p1.monic(), p2.monic())
        : gcdEngine.gcd(p1, p2);
  }

  private static int countVariables(GenPolynomial<IExpr> p1, GenPolynomial<IExpr> p2) {
    final boolean[] used1 = usedVariables(p1);
    final boolean[] used2 = usedVariables(p2);
    int count = 0;
    for (int i = 0; i < used1.length; i++) {
      count += used1[i] || used2[i] ? 1 : 0;
    }
    return count;
  }

  /**
   * The greatest common divisor of two polynomials in the same single variable. Each division removes
   * the leading term, whose inexact coefficient wouldn't cancel in a remainder sequence, so that the
   * degree becomes smaller in each step.
   */
  private static GenPolynomial<IExpr> univariateGCD(GenPolynomial<IExpr> p1,
      GenPolynomial<IExpr> p2) {
    final boolean isSmaller =
        p1.leadingExpVector().totalDeg() < p2.leadingExpVector().totalDeg();
    GenPolynomial<IExpr> a = (isSmaller ? p2 : p1).monic();
    GenPolynomial<IExpr> b = (isSmaller ? p1 : p2).monic();
    while (!b.isConstant()) {
      final GenPolynomial<IExpr> rest =
          inexactRemainder(a, b, new GenPolynomial<IExpr>(p1.ring));
      if (rest == null) {
        break;
      }
      if (rest.isZERO()) {
        // the rounding errors of all divisions may have become too large
        return inexactQuotient(p1, b) != null && inexactQuotient(p2, b) != null ? b
            : p1.ring.getONE();
      }
      a = b;
      b = rest.monic();
    }
    return p1.ring.getONE();
  }

  /** The largest sum of the degrees for which the matrix of a resultant is decomposed. */
  private static final int MAX_RESULTANT_SIZE = 60;

  /** The smallest singular value of a regular matrix, in relation to the largest one. */
  private static final double MIN_SINGULAR_VALUE = 1.0e-9;

  /**
   * Whether two polynomials in several variables have no common divisor, because they have none in
   * any variable if the other ones have some numeric values. The terms of their remainder sequence
   * would grow without end, as inexact coefficients seldom cancel.
   *
   * @return <code>false</code> if they may have a common divisor
   */
  private static boolean isCoprimeAtPoint(GenPolynomial<IExpr> p1, GenPolynomial<IExpr> p2) {
    final boolean[] used1 = usedVariables(p1);
    final boolean[] used2 = usedVariables(p2);
    for (int i = 0; i < used1.length; i++) {
      if (used1[i] && used2[i]) {
        final double[] a = atPoint(p1, i);
        final double[] b = atPoint(p2, i);
        if (a == null || b == null || !isCoprime(a, b)) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * The coefficients of a polynomial in one variable, where the other ones have numeric values.
   *
   * @return <code>null</code> if they aren't real numbers of a normal size, or the degree is smaller
   *         there
   */
  private static double[] atPoint(GenPolynomial<IExpr> p, int variable) {
    final int degree = (int) Math.min(MAX_RESULTANT_SIZE,
        p.getMap().keySet().stream().mapToLong(e -> e.getVal(variable)).max().orElse(0L));
    final double[] coefficients = new double[degree + 1];
    for (Map.Entry<ExpVector, IExpr> term : p.getMap().entrySet()) {
      final ExpVector exponents = term.getKey();
      double value = term.getValue().isReal() ? term.getValue().evalfNaN() : Double.NaN;
      for (int i = 0; i < p.ring.nvar; i++) {
        if (i != variable && exponents.getVal(i) > 0L) {
          // numbers near 1 without a relation between them
          value *= Math.pow(0.75 + Math.sqrt(0.37 * (i + 1)) % 0.5, exponents.getVal(i));
        }
      }
      if (exponents.getVal(variable) > degree) {
        return null;
      }
      coefficients[(int) exponents.getVal(variable)] += value;
    }
    double size = 0.0;
    for (double coefficient : coefficients) {
      size = Math.max(size, Math.abs(coefficient));
      if (Double.isNaN(coefficient)) {
        return null;
      }
    }
    if (!(size > Double.MIN_NORMAL && size < Double.MAX_VALUE)
        || Math.abs(coefficients[degree]) < MIN_SINGULAR_VALUE * size) {
      return null;
    }
    for (int i = 0; i <= degree; i++) {
      coefficients[i] /= size;
    }
    return coefficients;
  }

  /** Whether the matrix of the resultant of two polynomials in one variable is clearly regular. */
  private static boolean isCoprime(double[] a, double[] b) {
    final int n = a.length - 1;
    final int m = b.length - 1;
    if (n + m > MAX_RESULTANT_SIZE) {
      return false;
    }
    final double[][] matrix = new double[n + m][n + m];
    for (int row = 0; row < n + m; row++) {
      final double[] polynomial = row < m ? a : b;
      final int shift = row < m ? row : row - m;
      System.arraycopy(polynomial, 0, matrix[row], shift, polynomial.length);
    }
    return new SingularValueDecomposition(new Array2DRowRealMatrix(matrix, false))
        .getInverseConditionNumber() > MIN_SINGULAR_VALUE;
  }

  private static boolean isExtreme(GenPolynomial<IExpr> p) {
    for (IExpr coefficient : p.getMap().values()) {
      if (!coefficient.isZero()
          && Math.abs(magnitude(coefficient)) > MAX_COEFFICIENT_MAGNITUDE) {
        return true;
      }
    }
    return false;
  }

  /**
   * The quotient of polynomials with inexact coefficients. A coefficient which cancels up to the
   * rounding error is <code>0</code>: the division of JAS stops at the first leading term which is
   * no multiple of the one of the divisor, and would lose the terms after such a residue.
   *
   * @return <code>null</code> if <code>divisor</code> is no divisor of <code>p</code>
   */
  private static GenPolynomial<IExpr> inexactQuotient(GenPolynomial<IExpr> p,
      GenPolynomial<IExpr> divisor) {
    final GenPolynomial<IExpr> quotient = new GenPolynomial<IExpr>(p.ring);
    final GenPolynomial<IExpr> remainder = inexactRemainder(p, divisor, quotient);
    return remainder != null && remainder.isZERO() ? quotient : null;
  }

  /**
   * Divide polynomials with inexact coefficients up to the first leading term which is no multiple of
   * the one of the divisor.
   *
   * @param quotient gets the terms of the quotient
   * @return the rest of <code>p</code>, <code>null</code> if a number is out of range
   */
  private static GenPolynomial<IExpr> inexactRemainder(GenPolynomial<IExpr> p,
      GenPolynomial<IExpr> divisor, GenPolynomial<IExpr> quotient) {
    final ExpVector leading = divisor.leadingExpVector();
    final IExpr leadingCoefficient = divisor.leadingBaseCoefficient();
    final double epsilon = Math.max(roundingError(p), roundingError(divisor));
    final TreeMap<ExpVector, IExpr> remainder =
        new TreeMap<ExpVector, IExpr>(p.ring.tord.getDescendComparator());
    remainder.putAll(p.getMap());
    // the decimal logarithm of the largest number which was added to a coefficient
    final Map<ExpVector, Double> sizes = new HashMap<ExpVector, Double>();
    p.getMap().forEach((e, c) -> sizes.put(e, magnitude(c)));
    final EvalEngine engine = EvalEngine.get();
    while (!remainder.isEmpty()) {
      engine.checkTimeLimit();
      final Map.Entry<ExpVector, IExpr> term = remainder.firstEntry();
      if (!term.getKey().multipleOf(leading)) {
        break;
      }
      final ExpVector exponents = term.getKey().subtract(leading);
      final IExpr factor = term.getValue().divide(leadingCoefficient);
      quotient.doPutToMap(exponents, factor);
      remainder.remove(term.getKey());
      for (Map.Entry<ExpVector, IExpr> other : divisor.getMap().entrySet()) {
        if (other.getKey().equals(leading)) {
          continue;
        }
        final ExpVector e = other.getKey().sum(exponents);
        final IExpr product = other.getValue().times(factor);
        final double size =
            Math.max(sizes.getOrDefault(e, Double.NEGATIVE_INFINITY), magnitude(product));
        if (size == Double.POSITIVE_INFINITY || Double.isNaN(size)) {
          // the product is beyond the range of its numbers
          return null;
        }
        final IExpr difference = remainder.getOrDefault(e, F.C0).subtract(product);
        sizes.put(e, size);
        if (magnitude(difference) <= epsilon + size) {
          remainder.remove(e);
        } else {
          remainder.put(e, difference);
        }
      }
    }
    final GenPolynomial<IExpr> rest = new GenPolynomial<IExpr>(p.ring);
    remainder.forEach(rest::doPutToMap);
    return rest;
  }

  /**
   * The decimal logarithm of the absolute value, which is finite for every number except
   * <code>0</code>: a coefficient like <code>10.0`30^400</code> is beyond the range of machine
   * numbers.
   */
  private static double magnitude(IExpr number) {
    if (number.isZero()) {
      return Double.NEGATIVE_INFINITY;
    }
    final double value = ((INumber) number).complexNumValue().dabs();
    if ((value >= Double.MIN_NORMAL && value <= Double.MAX_VALUE) || number instanceof Num
        || number instanceof ComplexNum) {
      return Math.log10(value);
    }
    final Apfloat size =
        ApcomplexMath.abs(((INumber) number).apcomplexNumValue().apcomplexValue());
    if (size.signum() == 0) {
      return Double.NEGATIVE_INFINITY;
    }
    // the mantissa is between 0.1 and 1
    return size.scale() + Math.log10(ApfloatMath.scale(size, -size.scale()).doubleValue());
  }

  /**
   * The decimal logarithm of the relative error a coefficient of <code>p</code> may have after some
   * operations.
   */
  private static double roundingError(GenPolynomial<IExpr> p) {
    long digits = Long.MAX_VALUE;
    for (IExpr coefficient : p.getMap().values()) {
      if (coefficient.isInexactNumber()) {
        digits = Math.min(digits, coefficient instanceof INum ? ((INum) coefficient).precision()
            : ((INumber) coefficient).determinePrecision(false));
      }
    }
    return digits == Long.MAX_VALUE ? Double.NEGATIVE_INFINITY
        : digits <= ParserConfig.MACHINE_PRECISION ? -14.0 : 3.0 - digits;
  }

  /** Whether a coefficient of <code>p</code> is an inexact number. */
  private static boolean hasInexactCoefficient(GenPolynomial<IExpr> p) {
    for (IExpr coefficient : p.getMap().values()) {
      if (coefficient.isInexactNumber()) {
        return true;
      }
    }
    return false;
  }

  /** Whether the position of an exponent vector is the one of a variable of <code>p</code>. */
  private static boolean[] usedVariables(GenPolynomial<IExpr> p) {
    final boolean[] used = new boolean[p.ring.nvar];
    for (ExpVector e : p.getMap().keySet()) {
      for (int i = 0; i < used.length; i++) {
        used[i] |= e.getVal(i) > 0L;
      }
    }
    return used;
  }

  /**
   * Add the coefficients of <code>p</code> as a polynomial in the variables which are not
   * <code>kept</code>.
   */
  private static void coefficients(GenPolynomial<IExpr> p, boolean[] kept,
      List<GenPolynomial<IExpr>> parts) {
    final Map<ExpVector, GenPolynomial<IExpr>> result =
        new LinkedHashMap<ExpVector, GenPolynomial<IExpr>>();
    for (Map.Entry<ExpVector, IExpr> term : p.getMap().entrySet()) {
      ExpVector inner = term.getKey();
      ExpVector outer = term.getKey();
      for (int i = 0; i < kept.length; i++) {
        if (kept[i]) {
          outer = outer.subst(i, 0L);
        } else {
          inner = inner.subst(i, 0L);
        }
      }
      final ExpVector exponents = inner;
      result.merge(outer, new GenPolynomial<IExpr>(p.ring, term.getValue(), exponents),
          (a, b) -> a.sum(b));
    }
    parts.addAll(result.values());
  }

  /**
   * The polynomial part of {@link #cancelGCD(IExpr, IExpr)}, which must run with
   * {@link EvalEngine#isExpandCoefficientsMode()} enabled.
   *
   * @param numerator an expression which should be converted to JAS polynomial (using
   *        substitutions)
   * @param denominator a expression which could be converted to JAS polynomial (using
   *        substitutions)
   * @return {@link Optional#empty()} if the expressions couldn't be converted to JAS polynomials,
   *         gcd equals 1 or an argument is larger than {@link Config#MAX_CANCEL_GCD_LEAFCOUNT}
   */
  private static Optional<IExpr[]> cancelGCDPolynomials(final IExpr numerator,
      final IExpr denominator) throws JASConversionException {
    try {
      if (denominator.isInteger() && numerator.isPlus()) {
        Optional<IExpr[]> result = cancelPlusIntegerGCD((IAST) numerator, (IInteger) denominator);
        if (result.isPresent()) {
          return result;
        }
      }

      // The polynomial GCD below can suffer unbounded intermediate coefficient swell and cannot be
      // interrupted once it is running, so it is only attempted for arguments of a tractable size.
      if (numerator.leafCount() > Config.MAX_CANCEL_GCD_LEAFCOUNT
          || denominator.leafCount() > Config.MAX_CANCEL_GCD_LEAFCOUNT) {
        return Optional.empty();
      }
      if (numerator.isPlus() && denominator.isPlus()) {
        // large polynomials with rational coefficients: the modular GCD over the integers
        RationalQuotients quotients = rationalQuotients(numerator, denominator);
        if (quotients != null && quotients.large) {
          return quotients.coprime ? Optional.empty()
              : Optional.of(new IExpr[] {F.C1, quotients.numerator(), quotients.denominator()});
        }
      }

      VariablesSet eVar = new VariablesSet(numerator);
      eVar.addVarList(denominator);

      IAST vars = eVar.getVarList();
      PolynomialHomogenization substitutions = new PolynomialHomogenization(EvalEngine.get());
      IExpr[] subst = substitutions.replaceForward(numerator, denominator);
      IExpr numeratorPolynomial = subst[0];
      IExpr denominatorPolynomial = subst[1];
      if (substitutions.size() > 0) {
        eVar.clear();
        eVar.addAll(substitutions.substitutedVariablesSet());
        vars = eVar.getVarList();
      }
      // The homogenization mints a dummy variable for every non-polynomial kernel, so a fraction
      // built purely from constants becomes a polynomial in those dummies: for example
      // (2+2*E^(2*Sqrt(3)))/(4*E^Sqrt(3)) - where E carries the CONSTANT attribute and Sqrt(3) is a
      // numeric Power, so VariablesSet finds nothing - turns into (2+2*t^2)/(4*t) with t=E^Sqrt(3).
      // Testing the variable set before the substitution therefore gave up on exactly the inputs
      // the substitution was written to handle. Only when neither a variable nor a substituted
      // kernel exists is there nothing to build a polynomial ring over.
      if (eVar.size() == 0) {
        return Optional.empty();
      }
      try {
        ExprPolynomialRing ring = new ExprPolynomialRing(vars);
        ExprPolynomial pol1 = ring.create(numeratorPolynomial);
        ExprPolynomial pol2 = ring.create(denominatorPolynomial);
        JASIExpr jas = new JASIExpr(vars.asArgsList(), true);
        GenPolynomial<IExpr> p1 = jas.expr2IExprJAS(pol1);
        GenPolynomial<IExpr> p2 = jas.expr2IExprJAS(pol2);

        final boolean numberCoefficients = hasNumberCoefficients(p1) && hasNumberCoefficients(p2);
        if (!numberCoefficients || hasComplexCoefficient(p1) || hasComplexCoefficient(p2)) {
          // Radical coefficients such as 3-2*Sqrt(2): take the GCD in the number field they
          // generate. Over IExpr coefficients the same GCD has no normal form - every product is a
          // full evaluation, every quotient a nested fraction - and it swells at every step.
          //
          // Gaussian rationals are numbers, but they take this way too, through Q(I). The IExpr GCD
          // below does not get them right: (I*(a-b-c+d)*(1+x)^2)/(u^2*(1+x)^3), expanded, came back
          // as ComplexInfinity, and with (1+x)^10 over (1+x)^12 its remainder sequence swelled to
          // coefficients of thousands of digits and did not end (issue #1528).
          AlgebraicCoefficientGCD.Quotients quotients =
              AlgebraicCoefficientGCD.cancel(p1, p2, EvalEngine.get());
          if (quotients == AlgebraicCoefficientGCD.COPRIME) {
            return Optional.empty();
          }
          if (quotients != null) {
            IExpr[] result = new IExpr[3];
            result[0] = F.C1;
            result[1] =
                substitutions.replaceBackward(F.eval(jas.exprPoly2Expr(quotients.numerator)));
            result[2] =
                substitutions.replaceBackward(F.eval(jas.exprPoly2Expr(quotients.denominator)));
            return Optional.of(result);
          }
          // No number field for these coefficients: the IExpr GCD below is the only way left, and
          // its cost grows with the term counts, so it is only attempted for small polynomials.
          if (!numberCoefficients
              && (long) p1.length() * (long) p2.length() > Config.MAX_CANCEL_GCD_TERM_PRODUCT) {
            return Optional.empty();
          }
        }

        if (p1.degree() > UnivariateModularGCD.DENSE_DEGREE_LIMIT
            || p2.degree() > UnivariateModularGCD.DENSE_DEGREE_LIMIT) {
          // the remainder sequence takes a step for every degree, without a check of the time limit
          return Optional.empty();
        }
        GenPolynomial<IExpr> gcd = rationalCoefficientGCD(p1, p2);
        if (gcd == null) {
          GreatestCommonDivisor<IExpr> engine =
              GCDFactory.getImplementation(ExprRingFactory.CONST);
          if (numberCoefficients && (hasInexactCoefficient(p1) || hasInexactCoefficient(p2))) {
            gcd = inexactCoefficientGCD(p1, p2, engine);
            if (gcd.isONE()) {
              return Optional.empty();
            }
            final GenPolynomial<IExpr> q1 = inexactQuotient(p1, gcd);
            final GenPolynomial<IExpr> q2 = q1 == null ? null : inexactQuotient(p2, gcd);
            if (q2 == null) {
              return Optional.empty();
            }
            return Optional
                .of(new IExpr[] {F.C1, substitutions.replaceBackward(F.eval(jas.exprPoly2Expr(q1))),
                    substitutions.replaceBackward(F.eval(jas.exprPoly2Expr(q2)))});
          }
          gcd = engine.gcd(p1, p2);
        }
        IExpr[] result = new IExpr[3];
        if (gcd.isONE()) {
          return Optional.empty();
          // result[0] = jas.exprPoly2Expr(gcd);
          // result[1] = jas.exprPoly2Expr(p1);
          // result[2] = jas.exprPoly2Expr(p2);
        } else {
          result[0] = F.C1;
          result[1] = F.eval(jas.exprPoly2Expr(p1.divide(gcd)));
          result[2] = F.eval(jas.exprPoly2Expr(p2.divide(gcd)));
        }
        result[0] = substitutions.replaceBackward(result[0]);
        result[1] = substitutions.replaceBackward(result[1]);
        result[2] = substitutions.replaceBackward(result[2]);
        return Optional.of(result);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      } catch (AssertionError ae) {
        // JAS asserts that the dividend of GenPolynomial.divide is in descending leading-exponent
        // order and throws on some multivariate symbolic-coefficient polynomials (e.g. cancelling a
        // Together sub-expression of 1/(1+x+x^5)). AssertionError is an Error, so the catch above
        // does not cover it and it would abort the whole evaluation. Fall through to the
        // Complex<BigRational> GCD path below, which rebuilds the polynomials in a different
        // representation.
      }
      // List<IExpr> varList = eVar.getVarList().copyTo();
      ComplexRing<BigRational> cfac = new ComplexRing<BigRational>(BigRational.ZERO);
      JASConvert<Complex<BigRational>> jas =
          new JASConvert<Complex<BigRational>>(eVar.getVarList(), cfac);
      GenPolynomial<Complex<BigRational>> p1 = jas.expr2JAS(numeratorPolynomial, false);
      if (p1 == null) {
        return Optional.empty();
      }
      GenPolynomial<Complex<BigRational>> p2 = jas.expr2JAS(denominatorPolynomial, false);
      if (p2 == null) {
        return Optional.empty();
      }
      GenPolynomial<Complex<BigRational>> gcd = realCoefficientGCD(p1, p2, cfac);
      if (gcd == null) {
        gcd = GCDFactory.getImplementation(cfac).gcd(p1, p2);
      }
      IExpr[] result = new IExpr[3];
      if (gcd.isONE()) {
        return Optional.empty();
        // result[0] = jas.complexPoly2Expr(gcd);
        // result[1] = jas.complexPoly2Expr(p1);
        // result[2] = jas.complexPoly2Expr(p2);
      } else {
        result[0] = F.C1;
        result[1] = F.eval(jas.complexPoly2Expr(p1.divide(gcd)));
        result[2] = F.eval(jas.complexPoly2Expr(p2.divide(gcd)));
      }
      result[0] = substitutions.replaceBackward(result[0]);
      result[1] = substitutions.replaceBackward(result[1]);
      result[2] = substitutions.replaceBackward(result[2]);
      return Optional.of(result);
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      if (Config.DEBUG) {
        e.printStackTrace();
      }
    } catch (AssertionError ae) {
      // see above: a JAS ordering assertion in the Complex path too - give up on cancelling and
      // let the caller keep the fraction un-cancelled rather than aborting the evaluation
      if (Config.DEBUG) {
        ae.printStackTrace();
      }
    }
    return Optional.empty();
  }

  /**
   * The greatest common divisor of two multivariate polynomials with rational coefficients, with
   * the common divisor of integer contents, taken by the modular algorithm over the integers. The
   * subresultant remainder sequence over the {@link IExpr} coefficients evaluates every product of
   * two numbers, and its coefficients swell with every step: a pair of 100 terms in 4 variables ran
   * for minutes.
   *
   * @return <code>null</code> if a coefficient is no rational number or the polynomials have only
   *         one variable
   */
  private static GenPolynomial<IExpr> rationalCoefficientGCD(GenPolynomial<IExpr> p1,
      GenPolynomial<IExpr> p2) {
    if (p1.ring.nvar < 2 || p1.isZERO() || p2.isZERO()) {
      return null;
    }
    java.math.BigInteger lcm1 = coefficientDenominator(p1);
    java.math.BigInteger lcm2 = lcm1 == null ? null : coefficientDenominator(p2);
    if (lcm2 == null) {
      return null;
    }
    GenPolynomialRing<BigInteger> ring =
        new GenPolynomialRing<BigInteger>(BigInteger.ONE, p1.ring.nvar, p1.ring.tord);
    java.math.BigInteger lcm = lcm1.multiply(lcm2.divide(lcm1.gcd(lcm2)));
    GenPolynomial<BigInteger> gcd = GCDFactory.getImplementation(BigInteger.ONE)
        .gcd(timesInteger(p1, lcm, ring), timesInteger(p2, lcm, ring)).abs();
    GenPolynomial<IExpr> result = new GenPolynomial<IExpr>(p1.ring);
    for (Map.Entry<ExpVector, BigInteger> term : gcd.getMap().entrySet()) {
      // the quotients by this multiple of the gcd have integer coefficients
      result.doPutToMap(term.getKey(), F.fraction(term.getValue().val, lcm).normalize());
    }
    return result;
  }

  /**
   * The same as {@link #rationalCoefficientGCD(GenPolynomial, GenPolynomial)} for polynomials over
   * the complex rational numbers all of whose coefficients are real.
   *
   * @return <code>null</code> if a coefficient isn't real or the polynomials have only one variable
   */
  private static GenPolynomial<Complex<BigRational>> realCoefficientGCD(
      GenPolynomial<Complex<BigRational>> p1, GenPolynomial<Complex<BigRational>> p2,
      ComplexRing<BigRational> complexRing) {
    if (p1.ring.nvar < 2 || p1.isZERO() || p2.isZERO()) {
      return null;
    }
    java.math.BigInteger lcm = java.math.BigInteger.ONE;
    for (GenPolynomial<Complex<BigRational>> p : List.of(p1, p2)) {
      for (Complex<BigRational> coefficient : p.getMap().values()) {
        if (!coefficient.getIm().isZERO()) {
          return null;
        }
        java.math.BigInteger den = coefficient.getRe().denominator();
        lcm = lcm.multiply(den.divide(lcm.gcd(den)));
      }
    }
    GenPolynomialRing<BigInteger> ring =
        new GenPolynomialRing<BigInteger>(BigInteger.ONE, p1.ring.nvar, p1.ring.tord);
    GenPolynomial<BigInteger> gcd = GCDFactory.getImplementation(BigInteger.ONE)
        .gcd(realTimesInteger(p1, lcm, ring), realTimesInteger(p2, lcm, ring)).abs();
    BigInteger denominator = new BigInteger(lcm);
    GenPolynomial<Complex<BigRational>> result = new GenPolynomial<>(p1.ring);
    for (Map.Entry<ExpVector, BigInteger> term : gcd.getMap().entrySet()) {
      result.doPutToMap(term.getKey(),
          new Complex<BigRational>(complexRing, new BigRational(term.getValue(), denominator)));
    }
    return result;
  }

  /** The integer polynomial <code>lcm*p</code> of the real parts of the coefficients. */
  private static GenPolynomial<BigInteger> realTimesInteger(GenPolynomial<Complex<BigRational>> p,
      java.math.BigInteger lcm, GenPolynomialRing<BigInteger> ring) {
    GenPolynomial<BigInteger> result = new GenPolynomial<BigInteger>(ring);
    for (Map.Entry<ExpVector, Complex<BigRational>> term : p.getMap().entrySet()) {
      BigRational coefficient = term.getValue().getRe();
      result.doPutToMap(term.getKey(), new BigInteger(
          coefficient.numerator().multiply(lcm.divide(coefficient.denominator()))));
    }
    return result;
  }

  /**
   * @return the least common denominator of the coefficients of <code>p</code>, or
   *         <code>null</code> if a coefficient is no rational number
   */
  private static java.math.BigInteger coefficientDenominator(GenPolynomial<IExpr> p) {
    java.math.BigInteger lcm = java.math.BigInteger.ONE;
    for (IExpr coefficient : p.getMap().values()) {
      if (!coefficient.isRational()) {
        return null;
      }
      java.math.BigInteger denominator = ((IRational) coefficient).toBigDenominator();
      lcm = lcm.multiply(denominator.divide(lcm.gcd(denominator)));
    }
    return lcm;
  }

  /** The integer polynomial <code>lcm*p</code>. */
  private static GenPolynomial<BigInteger> timesInteger(GenPolynomial<IExpr> p,
      java.math.BigInteger lcm, GenPolynomialRing<BigInteger> ring) {
    GenPolynomial<BigInteger> result = new GenPolynomial<BigInteger>(ring);
    for (Map.Entry<ExpVector, IExpr> term : p.getMap().entrySet()) {
      IRational coefficient = (IRational) term.getValue();
      result.doPutToMap(term.getKey(), new BigInteger(coefficient.toBigNumerator()
          .multiply(lcm.divide(coefficient.toBigDenominator()))));
    }
    return result;
  }

  /** Are all coefficients of <code>p</code> numbers (rational, complex or inexact)? */
  private static boolean hasNumberCoefficients(GenPolynomial<IExpr> p) {
    for (IExpr c : p.getMap().values()) {
      if (!c.isNumber()) {
        return false;
      }
    }
    return true;
  }

  /** Is a coefficient of <code>p</code> an exact complex number which is not real? */
  private static boolean hasComplexCoefficient(GenPolynomial<IExpr> p) {
    for (IExpr c : p.getMap().values()) {
      if (c instanceof IComplex) {
        return true;
      }
    }
    return false;
  }

  /**
   * Calculate the GCD[] of the integer factors in each element of the <code>numeratorPlus</code>
   * expression with the <code>denominator</code>. After that return the result divided by the gcd
   * value, if possible.
   *
   * @param numeratorPlus a <code>Plus[...]</code> expression as the numerator
   * @param denominator an integer value for the denominator
   * @return {@link Optional#empty()} if no gcd value was found
   */
  public static Optional<IExpr[]> cancelPlusIntegerGCD(IAST numeratorPlus, IInteger denominator) {
    IASTAppendable gcd = F.ast(S.GCD, numeratorPlus.size() + 1);
    gcd.append(denominator);
    boolean evaled = !numeratorPlus.exists((IExpr x) -> collectGCDFactors(x, gcd));
    if (evaled) {
      // GCD() has attribute Orderless, so the arguments will
      // be sorted by evaluation!
      IExpr igcd = F.eval(gcd);
      if (igcd.isInteger() && !igcd.isOne()) {
        IASTAppendable plus = numeratorPlus.copyAppendable();
        return calculatePlusIntegerGCD(plus, denominator, (IInteger) igcd);
      }
    }
    return Optional.empty();
  }

  /**
   * Append the gcd factors from <code>expr</code> in <code>gcdFactors</code>
   * 
   * @param expr
   * @param gcdFactors
   * @return <code>false</code> if a gcd factor could be collected; <code>true</code> otherwise.
   */
  public static boolean collectGCDFactors(IExpr expr, IASTAppendable gcdFactors) {
    if (expr.isInteger()) {
      gcdFactors.append(expr);
      return false;
    } else {
      if (expr.isTimes()) {
        IExpr arg1 = expr.first();
        if (arg1.isInteger()) {
          gcdFactors.append(arg1);
          return false;
        } else if (arg1.isComplex()) {
          IComplex cmp = (IComplex) arg1;
          if (cmp.re().isInteger() && cmp.im().isInteger()) {
            gcdFactors.append(cmp.re());
            gcdFactors.append(cmp.im());
            return false;
          }
        }
      }
    }
    return true;
  }

  /**
   * Recursively walk the multiplicative structure of <code>expr</code> and collect its square-free
   * polynomial factors into <code>factorMap</code> (factor to exponent) and the numeric content
   * into <code>content</code>.
   *
   * @param multiplier the product of all enclosing integer exponents
   * @return <code>false</code> if a fatal conversion problem occurred; otherwise <code>true</code>
   */
  private static boolean collectSquareFreeFactors(IExpr expr, long multiplier, VariablesSet eVar,
      Map<IExpr, Long> factorMap, IRational[] content, boolean[] anyPolynomial, EvalEngine engine) {
    if (expr.isTimes()) {
      boolean result = true;
      IAST times = (IAST) expr;
      for (int i = 1; i < times.size(); i++) {
        result &= collectSquareFreeFactors(times.get(i), multiplier, eVar, factorMap, content,
            anyPolynomial, engine);
      }
      return result;
    }
    if (expr.isPower()) {
      int exponent = expr.exponent().toIntDefault();
      if (exponent > 0 || (exponent < 0 && exponent != Integer.MIN_VALUE && expr.base().isPlus())) {
        // a denominator (x+1)^(-3) contributes negative multiplicities, which cancel against the
        // numerator in the refinement: (x^2-1)^2/(x+1)^3 is (-1+x)^2/(1+x)
        return collectSquareFreeFactors(expr.base(), multiplier * exponent, eVar, factorMap,
            content, anyPolynomial, engine);
      }
      // a non-integer exponent (e.g. a root): keep as an opaque factor
      addSquareFreeFactor(factorMap, expr, multiplier);
      return true;
    }
    if (expr.isRational()) {
      content[0] = content[0].multiply(signedPower((IRational) expr, multiplier));
      return true;
    }
    if (expr.isPlus()) {
      return squareFreeLeaf((IAST) expr, multiplier, eVar, factorMap, content, anyPolynomial,
          engine);
    }
    // a symbol or a non-polynomial sub-expression like Sin(x): treat it as an opaque factor
    addSquareFreeFactor(factorMap, expr, multiplier);
    return true;
  }


  /**
   * Get the &quot;denominator form&quot; of the given function. Example: <code>Csc[x]</code> gives
   * <code>Sin[x]</code>.
   *
   * @param function the function which should be transformed to &quot;denominator form&quot;
   *        determine the denominator by splitting up functions like <code>Tan[],Cot[], Csc[],...
   *     </code>
   * @param trig
   * @return {@link F#NIL} if <code>trig</code> is false or no form is found; may return
   *         <code>1</code> if no denominator form is available (Example Cos[]).
   */
  public static @AllowNIL IExpr denominatorTrigForm(IAST function, boolean trig) {
    if (trig) {
      if (function.isAST1()) {
        for (int i = 0; i < F.DENOMINATOR_NUMERATOR_SYMBOLS.size(); i++) {
          final ISymbol symbol = F.DENOMINATOR_NUMERATOR_SYMBOLS.get(i);
          if (function.head().equals(symbol)) {
            IExpr result = F.DENOMINATOR_TRIG_TRUE_EXPRS.get(i);
            if (result.isSymbol()) {
              return F.unaryAST1(result, function.arg1());
            }
            return result;
          }
        }
      }
    }
    return F.NIL;
  }


  /**
   * Builds a holonomic-sequence {@code DifferenceRoot} object with the recurrence and initial
   * conditions embedded as equations:
   *
   * <pre>
   * DifferenceRoot(Function({y, k}, {recurrence, y(0) == v0, y(1) == v1, ...}))[n]
   * </pre>
   *
   * <p>
   * This is the shared representation used by both {@code RSolve} and {@code SeriesCoefficient} so
   * that both functions emit identical objects for non-closed-form linear recurrences.
   *
   * @param recurrence the recurrence equation expressed in terms of {@code y} and {@code k}
   * @param y the sequence function symbol used in {@code recurrence}
   * @param k the index symbol used in {@code recurrence}
   * @param initialConditions the values {@code v0, v1, ...} for {@code y(0), y(1), ...}
   * @param n the index at which the sequence is evaluated
   * @return the {@code DifferenceRoot(...)[n]} expression
   */
  public static IExpr differenceRoot(IExpr recurrence, ISymbol y, ISymbol k,
      List<IExpr> initialConditions, IExpr n) {
    IASTAppendable equations = F.ListAlloc(initialConditions.size() + 1);
    equations.append(recurrence);
    for (int i = 0; i < initialConditions.size(); i++) {
      equations.append(F.Equal(F.unaryAST1(y, F.ZZ(i)), initialConditions.get(i)));
    }
    IAST diffRootFunc = F.Function(F.List(y, k), equations);
    return F.unaryAST1(F.DifferenceRoot(diffRootFunc), n);
  }

  /**
   * Call the distribute algorithm <code>F.Distribute(expr, head)</code>
   * 
   * @param ast
   * @param head
   */
  public static IExpr distribute(final IAST ast, IExpr head) {
    IAST list = (IAST) ast.arg1();
    IASTAppendable resultCollector;
    // one term for each combination of the arguments of the inner expressions
    long combinations = 1;
    for (int i = 1; i < list.size() && combinations < Config.MIN_LIMIT_PERSISTENT_LIST; i++) {
      if (list.get(i).isAST(head)) {
        combinations *= Math.max(1, list.get(i).argSize());
      }
    }
    final int resultSize = F.allocAtMost(combinations);
    if (ast.size() >= 5) {
      resultCollector = F.ast(ast.arg4(), resultSize);
    } else {
      resultCollector = F.ast(head, resultSize);
    }
    DistributeAlgorithm algorithm = new DistributeAlgorithm(resultCollector, head, list);
    if (algorithm.distribute(ast)) {
      return resultCollector;
    }
    return list;
  }

  /**
   * Call the distribute algorithm for a <code>Times(...)</code> {@link IAST}, which contains
   * <code>Plus(...)</code> terms. If <code>expr.isTimes() == false</code> return <code>expr</code>
   * 
   * @param expr should have the structure <code>Times(a,b,...)</code> with at least 2 arguments;
   *        otherwise the <code>expr</code> will be returned
   */
  public static IExpr distributeTimes(final IExpr expr) {
    if (expr.isTimes()) {
      return distribute(F.Distribute(expr), S.Plus);
    }
    return expr;
  }

  /**
   * Expand the given <code>ast</code> expression.
   *
   * @param ast
   * @param patt
   * @param distributePlus TODO
   * @param evalParts evaluate the determined numerator and denominator parts
   * @return {@link F#NIL} if the expression couldn't be expanded.
   */
  public static IExpr expand(final IAST ast, Predicate<IExpr> patt, boolean expandNegativePowers,
      boolean distributePlus, boolean evalParts) {

    return expand(ast, patt, expandNegativePowers, distributePlus, evalParts, false);
  }

  /**
   * Expand the given <code>ast</code> expression.
   *
   * @param ast
   * @param patt
   * @param evalParts evaluate the determined numerator and denominator parts
   * @param distributePlus
   * @param factorTerms
   * @return {@link F#NIL} if the expression couldn't be expanded.
   */
  public static IExpr expand(final IAST ast, Predicate<IExpr> patt, boolean expandNegativePowers,
      boolean distributePlus, boolean evalParts, boolean factorTerms) {
    return expand(ast, patt, expandNegativePowers, distributePlus, evalParts, factorTerms, false);
  }

  /**
   * Expand the given <code>ast</code> expression.
   *
   * @param keepPolynomialDenominators with <code>expandNegativePowers</code>: a denominator which
   *        is a product of powers of polynomials stays as it is
   * @return {@link F#NIL} if the expression couldn't be expanded.
   */
  private static IExpr expand(final IAST ast, Predicate<IExpr> patt, boolean expandNegativePowers,
      boolean distributePlus, boolean evalParts, boolean factorTerms,
      boolean keepPolynomialDenominators) {
    Expander expander = new Expander(patt, expandNegativePowers, distributePlus, evalParts,
        factorTerms, keepPolynomialDenominators);
    return expander.expandAST(ast);
  }

  /**
   * Expand the given <code>ast</code> expression.
   *
   * @param ast
   * @param distributePlus
   * @return {@link F#NIL} if the expression couldn't be expanded.
   */
  public static IExpr expandAll(final IAST ast, Predicate<IExpr> patt, boolean expandNegativePowers,
      boolean distributePlus, boolean factorTerms, EvalEngine engine) {
    return expandAll(ast, patt, expandNegativePowers, distributePlus, factorTerms, false, engine);
  }

  /**
   * Expand the given <code>ast</code> expression.
   *
   * @param keepPolynomialDenominators with <code>expandNegativePowers</code>: a denominator which
   *        is a product of powers of polynomials stays as it is; the result is then not marked as
   *        expanded in all its parts
   * @return {@link F#NIL} if the expression couldn't be expanded.
   */
  private static @AllowNIL IExpr expandAll(final IAST ast, Predicate<IExpr> patt,
      boolean expandNegativePowers, boolean distributePlus, boolean factorTerms,
      boolean keepPolynomialDenominators, EvalEngine engine) {
    // the flag for an expression expanded in all its parts means that its denominators are too
    final boolean markAllExpanded = expandNegativePowers && !keepPolynomialDenominators;
    if (patt != null && ast.isFree(patt, true)) {
      return F.NIL;
    }
    IAST localAST = ast;
    IAST tempAST = F.NIL;
    if (localAST.hasNoFlag(Flag.IS_SORTED)) {
      tempAST = engine.evalFlatOrderlessAttrsRecursive(localAST);
      if (tempAST.isPresent()) {
        localAST = tempAST;
      }
    }
    if (localAST.isAllExpanded() && expandNegativePowers && !distributePlus) {
      if (localAST != ast) {
        return localAST;
      }
      return F.NIL;
    }
    IASTAppendable[] result = new IASTAppendable[1];
    result[0] = F.NIL;
    IExpr temp = F.NIL;

    int localASTSize = localAST.size();
    IExpr head = localAST.head();
    if (head.isAST()) {
      temp = expandAll((IAST) head, patt, expandNegativePowers, distributePlus, factorTerms,
          keepPolynomialDenominators, engine);
      temp.ifPresent(x -> result[0] = F.ast(x, localASTSize));
    }
    final IAST localASTFinal = localAST;
    // Together splits a fractional power of a sum only as a term of a sum, see
    // Expander#expandPowerNIL(IAST, boolean): expanded on its own it would stay a power, so only
    // its base is expanded here and the sum splits it
    final boolean termsOfSum = keepPolynomialDenominators && localAST.isPlus();
    localAST.forEach((x, i) -> {
      if (x.isAST()) {
        IExpr t;
        if (termsOfSum && isFractionalPowerOfSum(x)) {
          t = expandAll((IAST) x.base(), patt, expandNegativePowers, distributePlus, factorTerms,
              keepPolynomialDenominators, engine);
          if (t.isPresent()) {
            t = F.Power(t, x.exponent());
          }
        } else {
          t = expandAll((IAST) x, patt, expandNegativePowers, distributePlus, factorTerms,
              keepPolynomialDenominators, engine);
        }
        if (t.isPresent()) {
          if (result[0].isNIL()) {
            int size = localASTFinal.size() + 4; // 4 -> empirically determined value in JUnit tests
            if (t.isAST()) {
              size += ((IAST) t).size();
            }
            result[0] = F.ast(head, size);
            result[0].appendArgs(localASTFinal, i);
          }
          appendPlus(result[0], t);
          return;
        }
      }
      result[0].ifAppendable(r -> r.append(x));
    });

    if (result[0].isNIL()) {
      temp = expand(localAST, patt, expandNegativePowers, distributePlus, true, factorTerms,
          keepPolynomialDenominators);
      if (temp.isPresent()) {
        setAllExpanded(temp, markAllExpanded, distributePlus);
        return temp;
      } else {
        if (localAST != ast) {
          setAllExpanded(localAST, markAllExpanded, distributePlus);
          return localAST;
        }
      }
      setAllExpanded(ast, markAllExpanded, distributePlus);
      return F.NIL;
    }
    temp = expand(result[0], patt, expandNegativePowers, distributePlus, true, factorTerms,
        keepPolynomialDenominators);
    if (temp.isPresent()) {
      return setAllExpanded(temp, markAllExpanded, distributePlus);
    }
    return setAllExpanded(result[0], markAllExpanded, distributePlus);
  }

  /**
   * Helper to extract coefficient, base, and exponent from a fractional power term. Returns
   * [coefficient, base, exponent] or null.
   */
  private static IExpr[] extractFractionalPower(IExpr expr) {
    if (expr.isPower() && expr.exponent().isFraction()) {
      return new IExpr[] {F.C1, expr.base(), expr.exponent()};
    }
    if (expr.isTimes()) {
      IAST times = (IAST) expr;
      int powerIndex = times.indexOf(x -> x.isPower() && x.exponent().isFraction());
      if (powerIndex > 0) {
        IExpr power = times.get(powerIndex);
        IExpr coeff = times.removeAtCopy(powerIndex).oneIdentity1();
        return new IExpr[] {coeff, power.base(), power.exponent()};
      }
    }
    return null;
  }

  /**
   * Writes nothing to the engine cache: the built-in <code>Factor</code> caches the result it
   * returns itself, and the other callers factor with other settings under the same key.
   */
  public static IExpr factor(IAST ast, IExpr arg1, VariablesSet eVar, boolean squareFree,
      boolean withHomogenization, boolean togetherMode, boolean trig, EvalEngine engine) {
    IExpr expr = arg1;
    if (!arg1.isTimes() && !arg1.isPower()) {
      if (togetherMode) {
        expr = S.Together.of(engine, arg1);
      }
      if (expr.isAST()) {
        IExpr[] fractionParts = numeratorDenominator((IAST) expr, true, engine);
        if (!fractionParts[1].isOne()) {
          try {
            IExpr numerator = factorExpr(F.Factor(fractionParts[0]), fractionParts[0], eVar,
                squareFree, withHomogenization, trig, engine);
            IExpr denominator = factorExpr(F.Factor(fractionParts[1]), fractionParts[1], eVar,
                squareFree, withHomogenization, trig, engine);
            if (numerator.isPresent() && denominator.isPresent()) {
              return engine.evaluate(F.Divide(numerator, denominator));
            }
          } catch (JASConversionException e) {
            //
          }
          return arg1;
        }
      }
    }
    try {
      IExpr temp = factorExpr(ast, expr, eVar, squareFree, withHomogenization, trig, engine);
      if (temp.isPresent()) {
        if (arg1.isTimes()) {
          // the factors are factored one by one: a factor of one may be the negative of a factor
          // of another, (1-x)^2/(-1+x) is -1+x
          IExpr evaluated = engine.evaluate(temp);
          if (evaluated.isTimes()) {
            IAST merged = mergeEqualBases((IAST) evaluated, engine);
            if (merged != evaluated) {
              return engine.evaluate(merged);
            }
          }
        }
        return temp;
      }
    } catch (JASConversionException e) {
    }
    return arg1;
  }

  public static @AllowNIL IExpr factor(IAST expr, VariablesSet eVar, boolean squareFree,
      boolean withHomogenization, boolean trig, EvalEngine engine) throws JASConversionException {
    if (expr.leafCount() > Config.MAX_FACTOR_LEAFCOUNT && !isLargeRationalPolynomial(expr, eVar)) {
      if (!squareFree && withHomogenization && new PolynomialHomogenization(engine, true)
          .replaceForward(expr).leafCount() <= Config.MAX_FACTOR_LEAFCOUNT) {
        // large unknowns such as f(g(a), g(b)): the polynomial in them is small
        return factorWithPolynomialHomogenization(expr, eVar, trig, engine);
      }
      return expr;
    }

    // use TermOrderByName.INVLEX here!
    // See https://github.com/kredel/java-algebra-system/issues/8
    Object[] objects = null;
    JASConvert<BigRational> jas =
        new JASConvert<BigRational>(eVar.getVarList(), BigRational.ZERO, TermOrderByName.INVLEX);
    try {
      GenPolynomial<BigRational> polyRat = jas.expr2JAS(expr, false);
      if (polyRat == null) {
        if (!squareFree && withHomogenization) {
          return factorWithPolynomialHomogenization(expr, eVar, trig, engine);
        }
        return F.NIL;
      }
      if (polyRat.length() <= 1) {
        return expr;
      }
      objects = jas.factorTerms(polyRat);
    } catch (JASConversionException e) {
      if (!squareFree && withHomogenization) {
        return factorWithPolynomialHomogenization(expr, eVar, trig, engine);
      }
      return F.NIL;
    }

    if (objects != null) {

      SortedMap<GenPolynomial<edu.jas.arith.BigInteger>, Long> map = null;
      try {
        GenPolynomial<edu.jas.arith.BigInteger> poly =
            (GenPolynomial<edu.jas.arith.BigInteger>) objects[2];
        if (eVar.size() == 1) {
          IExpr temp = heuristicXP2XPOne(poly, expr, eVar.getArrayList().get(0), engine);
          if (temp.isPresent()) {
            return temp;
          }
        }
        if (poly.degree() > UnivariateModularGCD.DENSE_DEGREE_LIMIT) {
          // the factorization takes a step for every degree, like the cyclotomic factors of
          // x^2147483647-1, without a check of the time limit
          return F.NIL;
        }

        FactorAbstract<edu.jas.arith.BigInteger> factorAbstract =
            FactorFactory.getImplementation(edu.jas.arith.BigInteger.ONE);
        map = factorsWithMergedVariables(poly,
            squareFree ? factorAbstract::squarefreeFactors : factorAbstract::factors);
        if (map == null) {
          map = squareFree ? factorAbstract.squarefreeFactors(poly) : factorAbstract.factors(poly);
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return expr;
      }
      if (map != null) {
        IASTAppendable result = F.TimesAlloc(map.size() + 1);
        java.math.BigInteger gcd = (java.math.BigInteger) objects[0];
        java.math.BigInteger lcm = (java.math.BigInteger) objects[1];
        IRational f = F.C1;
        if (!gcd.equals(java.math.BigInteger.ONE) || !lcm.equals(java.math.BigInteger.ONE)) {
          f = F.fraction(gcd, lcm).normalize();
        }
        for (SortedMap.Entry<GenPolynomial<edu.jas.arith.BigInteger>, Long> entry : map
            .entrySet()) {
          if (entry.getKey().isONE() && entry.getValue().equals(1L)) {
            continue;
          }
          IExpr base = jas.integerPoly2Expr(entry.getKey());
          if (entry.getValue() == 1L) {
            if (f.isMinusOne() && base.isPlus()) {
              base = ((IAST) base).map(x -> x.negate(), 1);
              f = F.C1;
            }
            result.append(base);
          } else {
            result.append(F.Power(base, F.ZZ(entry.getValue())));
          }
        }
        if (!f.isOne()) {
          result.append(f);
        }
        return engine.evaluate(result);
      }
    }
    return F.NIL;
  }

  /**
   * Whether a sum above {@link Config#MAX_FACTOR_LEAFCOUNT} is still a polynomial in the variables
   * with rational coefficients and at most {@link Config#MAX_FACTOR_POLYNOMIAL_TERMS} terms, which
   * the polynomial factorization handles quickly.
   */
  private static boolean isLargeRationalPolynomial(IAST expr, VariablesSet eVar) {
    return expr.isPlus() && expr.argSize() <= Config.MAX_FACTOR_POLYNOMIAL_TERMS
        && expr.isFree(x -> x.isInexactNumber() || x.isComplex(), false)
        && expr.isPolynomial(eVar.getVarList());
  }

  public static IExpr factor(IExpr arg1, EvalEngine engine) {
    VariablesSet eVar = new VariablesSet(arg1);
    return factor(F.Factor(arg1), arg1, eVar, false, false, true, false, engine);
  }

  /**
   * @param polynomial the complex-rational polynomial which should be factored
   * @param jas
   * @param head the head of the factorization result AST (typically <code>F.Times</code> or <code>
   *     F.List</code>)
   * @param cfac
   * @param original the original expression
   * @return
   */
  public static IExpr factorComplex(GenPolynomial<Complex<BigRational>> polynomial,
      JASConvert<? extends RingElem<?>> jas, ISymbol head, ComplexRing<BigRational> cfac,
      IExpr original) {
    if (polynomial.degree() > Config.MAX_POLYNOMIAL_DEGREE) {
      // Exponent is out of bounds for function `1`.
      return Errors.printMessage(S.Factor, "lrgexp", F.List(S.Factor));
    }
    if (polynomial.isZERO()) {
      // no factors: the empty product would be 1
      return F.C0;
    }
    FactorComplex<BigRational> factorAbstract = new FactorComplex<BigRational>(cfac);
    SortedMap<GenPolynomial<Complex<BigRational>>, Long> map =
        factorsWithMergedVariables(polynomial, factorAbstract::factors);
    if (map == null) {
      map = factorAbstract.factors(polynomial);
    }

    IASTAppendable result = F.ast(head, map.size());
    for (SortedMap.Entry<GenPolynomial<Complex<BigRational>>, Long> entry : map.entrySet()) {
      if (entry.getKey().isONE() && entry.getValue().equals(1L)) {
        continue;
      }
      final IExpr key = jas.complexPoly2Expr(entry.getKey());
      if (entry.getValue().equals(1L) && map.size() <= 2
          && (key.equals(F.CNI) || key.equals(F.CI))) {
        // hack: factoring -I and I out of an expression should give no new factorized expression
        return original;
      }
      result.append(F.Power(jas.complexPoly2Expr(entry.getKey()), F.ZZ(entry.getValue())));
    }
    return result;
  }

  /**
   * Factor the <code>expr</code> in the domain of GaussianIntegers.
   *
   * @param expr the (polynomial) expression which should be factored
   * @param varList the list of variables
   * @param head the head of the factorization result AST (typically <code>F.Times</code> or <code>
   *     F.List</code>)
   * @param numeric2Rational transform numerical values to symbolic rational numbers
   * @param gaussianIntegers if <code>true</code> use Gaussian integers
   * @param engine
   * @return factorization result AST (typically with head <code>F.Times</code> or <code>
   *     F.List</code>)
   * @throws JASConversionException
   */
  public static IExpr factorComplex(IExpr expr, IAST varList, ISymbol head,
      boolean numeric2Rational, boolean gaussianIntegers, EvalEngine engine) {
    try {
      if (gaussianIntegers) {
        ComplexRing<BigRational> cfac = new ComplexRing<BigRational>(BigRational.ZERO);
        JASConvert<Complex<BigRational>> jas = new JASConvert<Complex<BigRational>>(varList, cfac);
        GenPolynomial<Complex<BigRational>> polyRat = jas.expr2JAS(expr, numeric2Rational);
        if (polyRat == null) {
          return expr;
        }
        return factorComplex(polyRat, jas, head, cfac, expr).eval(engine);
      } else {
        JASConvert<BigRational> jas = new JASConvert<BigRational>(varList, BigRational.ZERO);
        GenPolynomial<BigRational> polyRat = jas.expr2JAS(expr, numeric2Rational);
        if (polyRat == null) {
          return expr;
        }
        return AlgebraUtil.factorRational(polyRat, jas, head);
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return expr;
  }

  /**
   * Factor the <code>expr</code> in the domain of GaussianIntegers.
   *
   * @param expr the (polynomial) expression which should be factored
   * @param varList the list of variables
   * @param head the head of the factorization result AST (typically <code>F.Times</code> or <code>
   *     F.List</code>)
   * @param gaussianIntegers if <code>true</code> use Gaussian integers
   * @param engine the evaluation engine
   * @return factorization result AST (typically with head <code>F.Times</code> or <code>
   *     F.List</code>)
   * @throws JASConversionException
   */
  public static IExpr factorComplex(IExpr expr, IAST varList, ISymbol head,
      boolean gaussianIntegers, EvalEngine engine) {
    return factorComplex(expr, varList, head, false, gaussianIntegers, engine);
  }

  public static @AllowNIL IExpr factorExpr(final IAST ast, IExpr expr, VariablesSet eVar, boolean squareFree,
      boolean withHomogenization, boolean trig, EvalEngine engine) {
    if (expr.isAST()) {
      IExpr temp;
      // if (expr.isPower()&&expr.base().isPlus()) {
      // temp = factorExpr(ast, expr.base(), varList);
      // temp = F.Power(temp, expr.exponent());
      // } else
      if (expr.isPower()) {
        IExpr p = factorExpr((IAST) expr, expr.base(), eVar, squareFree, withHomogenization, trig,
            engine);
        if (p.isPresent() && !p.equals(expr.base())) {
          return F.Power(p, expr.exponent());
        }
        return expr;
      } else if (expr.isTimes()) {
        temp = ((IAST) expr).map(x -> {
          if (x.isPlus()) {
            return factorExpr(ast, x, eVar, squareFree, withHomogenization, trig, engine);
          }
          if (x.isPower() && x.base().isPlus()) {
            IExpr p = factorExpr(ast, x.base(), eVar, squareFree, withHomogenization, trig, engine);
            if (p.isPresent() && !p.equals(x.base())) {
              return F.Power(p, x.exponent());
            }
          }
          return F.NIL;
        }, 1);
        return temp;
      } else {
        return factor((IAST) expr, eVar, squareFree, withHomogenization, trig, engine);
      }
    }
    return expr;
  }

  public static @AllowNIL IAST factorModulus(IExpr expr, IAST varList, boolean factorSquareFree,
      IExpr option) throws JASConversionException {
    if (!JASModular.isPrimeModulus(option)) {
      // only a prime gives a field, and the factorization isn't defined over anything else
      return F.NIL;
    }
    return factorModulus(JASModular.of((IInteger) option, varList), expr, factorSquareFree);
  }

  private static <C extends GcdRingElem<C> & Modular> IAST factorModulus(JASModular<C> jas,
      IExpr expr, boolean factorSquareFree) throws JASConversionException {
    return factorModulus(jas, jas.expr2JAS(expr), factorSquareFree);
  }

  /**
   * @param jas
   * @param modIntegerRing
   * @param poly
   * @param factorSquareFree
   * @return {@link F#NIL} if evaluation is impossible.
   */
  @AllowNIL
  public static <C extends GcdRingElem<C> & Modular> IAST factorModulus(JASModular<C> jas,
      GenPolynomial<C> poly, boolean factorSquareFree) {
    if (poly.isZERO()) {
      // 4*x^2+4 modulo 2 has no factors: the empty product would be 1
      return F.unaryAST1(S.Times, F.C0);
    }
    SortedMap<GenPolynomial<C>, Long> map;
    try {
      map = jas.factors(poly, factorSquareFree);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      // JAS may throw RuntimeExceptions
      return F.NIL;
    }
    IASTAppendable result = F.TimesAlloc(map.size());
    for (SortedMap.Entry<GenPolynomial<C>, Long> entry : map.entrySet()) {
      final GenPolynomial<C> singleFactor = entry.getKey();
      final Long val = entry.getValue();
      result.append(F.Power(jas.poly2Expr(singleFactor), F.ZZ(val)));
    }
    return result;
  }


  /**
   * The factors of <code>poly</code> if some of its variables occur in every term with the same
   * exponent, as <code>b</code>, <code>c</code> and <code>L</code> in
   * <code>9*e^4+10*e^2*(b*c*L)^2+(b*c*L)^4</code>: the polynomial is one in their product, which is
   * factored with each such group of variables as one variable. The multivariate factorization
   * gives up on the four variables (its Kronecker substitution has too high a degree), and on the
   * two it is immediate.
   *
   * <p>
   * A factor in the merged variable is a factor of the polynomial, and it is irreducible: the
   * factors of a polynomial which depends on <code>b</code> and <code>c</code> through
   * <code>b*c</code> only are of the same kind, up to monomials, which the merged factorization has
   * as well and which are split into the single variables here.
   *
   * @return <code>null</code> if no two variables can be merged
   */
  private static <C extends GcdRingElem<C>> SortedMap<GenPolynomial<C>, Long> factorsWithMergedVariables(
      GenPolynomial<C> poly,
      java.util.function.Function<GenPolynomial<C>, SortedMap<GenPolynomial<C>, Long>> factorizer) {
    final GenPolynomialRing<C> ring = poly.ring;
    final int n = ring.nvar;
    if (n < 3 || poly.length() < 2) {
      return null;
    }
    final List<ExpVector> exponents = new ArrayList<ExpVector>(poly.getMap().keySet());
    // representative[i]: the first variable with the exponents of variable i in every term
    final int[] representative = new int[n];
    final int[] slot = new int[n];
    int merged = 0;
    for (int i = 0; i < n; i++) {
      representative[i] = i;
      if (occursIn(exponents, i)) {
        for (int j = 0; j < i; j++) {
          if (representative[j] == j && occursIn(exponents, j) && sameExponents(exponents, i, j)) {
            representative[i] = j;
            break;
          }
        }
      }
      if (representative[i] == i) {
        slot[i] = merged++;
      }
    }
    if (merged == n) {
      return null;
    }
    final GenPolynomialRing<C> smallRing = new GenPolynomialRing<C>(ring.coFac, merged, ring.tord);
    final GenPolynomial<C> small = new GenPolynomial<C>(smallRing);
    for (Map.Entry<ExpVector, C> term : poly.getMap().entrySet()) {
      long[] v = new long[merged];
      for (int i = 0; i < n; i++) {
        if (representative[i] == i) {
          v[slot[i]] = term.getKey().getVal(i);
        }
      }
      small.doPutToMap(ExpVector.create(v), term.getValue());
    }
    final SortedMap<GenPolynomial<C>, Long> result =
        new java.util.TreeMap<GenPolynomial<C>, Long>();
    // the coefficients of the monomial factors, multiplied out
    C constant = ring.coFac.getONE();
    for (Map.Entry<GenPolynomial<C>, Long> factor : factorizer.apply(small).entrySet()) {
      final GenPolynomial<C> f = factor.getKey();
      final long multiplicity = factor.getValue();
      if (f.length() == 1 && !f.isConstant()) {
        // a power of a merged variable is the product of the powers of its variables
        final ExpVector e = f.leadingExpVector();
        for (long k = 0; k < multiplicity; k++) {
          constant = constant.multiply(f.leadingBaseCoefficient());
        }
        for (int i = 0; i < n; i++) {
          long k = e.getVal(slot[representative[i]]);
          if (k > 0) {
            long[] v = new long[n];
            v[i] = 1;
            GenPolynomial<C> variable = new GenPolynomial<C>(ring);
            variable.doPutToMap(ExpVector.create(v), ring.coFac.getONE());
            result.merge(variable, k * multiplicity, Long::sum);
          }
        }
        continue;
      }
      final GenPolynomial<C> lifted = new GenPolynomial<C>(ring);
      for (Map.Entry<ExpVector, C> term : f.getMap().entrySet()) {
        long[] v = new long[n];
        for (int i = 0; i < n; i++) {
          v[i] = term.getKey().getVal(slot[representative[i]]);
        }
        lifted.doPutToMap(ExpVector.create(v), term.getValue());
      }
      result.merge(lifted, multiplicity, Long::sum);
    }
    if (!constant.isONE()) {
      result.merge(ring.getONE().multiply(constant), 1L, Long::sum);
    }
    return result;
  }

  private static boolean occursIn(List<ExpVector> exponents, int i) {
    for (ExpVector e : exponents) {
      if (e.getVal(i) != 0) {
        return true;
      }
    }
    return false;
  }

  private static boolean sameExponents(List<ExpVector> exponents, int i, int j) {
    for (ExpVector e : exponents) {
      if (e.getVal(i) != e.getVal(j)) {
        return false;
      }
    }
    return true;
  }

  public static IAST factorRational(GenPolynomial<BigRational> polyRat, JASConvert<BigRational> jas,
      ISymbol head) {
    return factorRational(polyRat, jas, head, false);
  }

  /**
   * @param squareFree if <code>true</code>, only the factors of different multiplicity are
   *        separated: enough for a numerical root finder and fast for a high degree
   */
  public static IAST factorRational(GenPolynomial<BigRational> polyRat, JASConvert<BigRational> jas,
      ISymbol head, boolean squareFree) {
    if (polyRat.degree() > Config.MAX_POLYNOMIAL_DEGREE) {
      // Exponent is out of bounds for function `1`.
      return Errors.printMessage(S.Factor, "lrgexp", F.List(S.Factor));
    }
    Object[] objects = jas.factorTerms(polyRat);
    GenPolynomial<edu.jas.arith.BigInteger> poly =
        (GenPolynomial<edu.jas.arith.BigInteger>) objects[2];
    FactorAbstract<edu.jas.arith.BigInteger> factorAbstract =
        FactorFactory.getImplementation(edu.jas.arith.BigInteger.ONE);
    SortedMap<GenPolynomial<edu.jas.arith.BigInteger>, Long> map = squareFree //
        ? factorAbstract.squarefreeFactors(poly)
        : factorsWithMergedVariables(poly, factorAbstract::factors);
    if (map == null) {
      map = factorAbstract.factors(poly);
    }
    // if (map.size() == 1 && original != null) {
    // return F.unaryAST1(head, original);
    // }
    IASTAppendable result = F.ast(head, map.size() + 1);
    java.math.BigInteger gcd = (java.math.BigInteger) objects[0];
    java.math.BigInteger lcm = (java.math.BigInteger) objects[1];
    if (!gcd.equals(java.math.BigInteger.ONE) || !lcm.equals(java.math.BigInteger.ONE)) {
      result.append(F.fraction(gcd, lcm));
    }
    for (SortedMap.Entry<GenPolynomial<edu.jas.arith.BigInteger>, Long> entry : map.entrySet()) {
      final GenPolynomial<BigInteger> key = entry.getKey();
      final Long value = entry.getValue();
      if (key.isONE() && value.equals(1L)) {
        continue;
      }
      if (value == 1L) {
        result.append(jas.integerPoly2Expr(key));
      } else {
        result.append(F.Power(jas.integerPoly2Expr(key), F.ZZ(value)));
      }
    }
    return result;
  }

  /**
   * Square-free factorization for the <code>FactorSquareFree</code> built-in. In contrast to
   * {@link #factor(IAST, VariablesSet, boolean, boolean, boolean, EvalEngine)} this method
   * preserves the multiplicative structure of the input (it does not expand a product of coprime
   * factors), normalizes every square-free polynomial factor to a positive leading coefficient and
   * collects the overall numeric content and sign into a single leading factor.
   *
   * <p>
   * The result is a regular (evaluated) expression. Symja normalizes an even power of a polynomial
   * with a negative constant term to a positive constant term (e.g. <code>(-1+x)^2</code> becomes
   * <code>(1-x)^2</code>); that canonical form is kept so the result stays usable by other
   * functions.
   *
   * @param arg1 the (already evaluated) argument of <code>FactorSquareFree</code>
   * @param eVar the variables contained in <code>arg1</code>
   * @param engine the evaluation engine
   * @return the factored expression or {@link F#NIL} if nothing polynomial could be factored
   */
  public static @AllowNIL IExpr factorSquareFree(IExpr arg1, VariablesSet eVar, EvalEngine engine) {
    IRational[] content = new IRational[] {F.C1};
    Map<IExpr, Long> factorMap = squareFreeFactorMap(arg1, eVar, content, engine);
    if (factorMap == null) {
      return F.NIL;
    }

    IASTAppendable times = F.TimesAlloc(factorMap.size() + 1);
    if (!content[0].isOne()) {
      times.append(content[0]);
    }
    for (Map.Entry<IExpr, Long> entry : factorMap.entrySet()) {
      long exponent = entry.getValue();
      times.append(exponent == 1L ? entry.getKey() : F.Power(entry.getKey(), F.ZZ(exponent)));
    }
    return engine.evaluate(times);
  }

  /**
   * The square-free factors of an expression with their exponents, as
   * <code>{{content, 1}, {f1, e1}, ...}</code> with the factors in the canonical order. The numeric
   * content is always the first entry, also where it is <code>1</code>. The coefficients of a factor
   * with complex numbers are Gaussian integers without a common divisor.
   *
   * @return {@link F#NIL} if nothing polynomial could be factored
   */
  public static @AllowNIL IAST factorSquareFreeList(IExpr arg1, VariablesSet eVar,
      EvalEngine engine) {
    IRational[] content = new IRational[] {F.C1};
    Map<IExpr, Long> factorMap = squareFreeFactorMap(arg1, eVar, content, engine);
    if (factorMap == null) {
      return F.NIL;
    }
    // in the order Sort gives the factors
    IExpr constant = content[0];
    IASTAppendable unsorted = F.ListAlloc(factorMap.size());
    for (Map.Entry<IExpr, Long> entry : factorMap.entrySet()) {
      IExpr factor = entry.getKey();
      IInteger exponent = F.ZZ(entry.getValue());
      if (factor.isPlus() && !factor.isFree(x -> x.isComplex(), false)) {
        IExpr primitive = primitiveGaussian((IAST) factor, eVar, engine);
        if (primitive.isPresent()) {
          constant = engine.evaluate(F.Times(constant, F.Power(primitive.first(), exponent)));
          factor = primitive.second();
        }
      }
      if (factor.isNumber()) {
        constant = engine.evaluate(F.Times(constant, F.Power(factor, exponent)));
      } else if (factor.isPower() && factor.exponent().isInteger()) {
        // y^(-1) is the factor y with the exponent -1
        unsorted.append(
            F.list(factor.base(), ((IInteger) factor.exponent()).multiply(exponent)));
      } else {
        unsorted.append(F.list(factor, exponent));
      }
    }
    IExpr sorted = S.Sort.of(engine, unsorted);
    IAST factors = sorted.isList() ? (IAST) sorted : unsorted;
    IASTAppendable result = F.ListAlloc(factors.argSize() + 1);
    result.append(F.list(constant, F.C1));
    result.appendArgs(factors);
    return result;
  }

  /**
   * The list <code>{c, p}</code> of a constant and a polynomial with coprime Gaussian integers as
   * coefficients and the product <code>sum</code>.
   *
   * @return {@link F#NIL} if <code>sum</code> is no polynomial in the variables
   */
  private static @AllowNIL IExpr primitiveGaussian(IAST sum, VariablesSet eVar,
      EvalEngine engine) {
    JASConvert<Complex<BigRational>> jas = new JASConvert<Complex<BigRational>>(eVar.getVarList(),
        new ComplexRing<BigRational>(BigRational.ZERO), TermOrderByName.INVLEX);
    GenPolynomial<Complex<BigRational>> poly;
    try {
      poly = jas.expr2JAS(sum, false);
    } catch (JASConversionException e) {
      return F.NIL;
    }
    if (poly == null || poly.isZERO()) {
      return F.NIL;
    }
    GenPolynomial<Complex<BigRational>> primitive = primitiveGaussian(poly);
    Complex<BigRational> c =
        poly.leadingBaseCoefficient().divide(primitive.leadingBaseCoefficient());
    return F.list(toNumber(c), engine.evaluate(jas.complexPoly2Expr(primitive)));
  }

  /**
   * The square-free factors of an expression and their exponents. The factors of a product which is
   * written out are kept apart, but a factor which two of them share is taken out of both:
   * <code>(x^2-1)*(x+1)</code> is <code>(x-1)*(x+1)^2</code>.
   *
   * @param content receives the numeric content and the sign at index 0
   * @return <code>null</code> if nothing polynomial could be factored
   */
  private static Map<IExpr, Long> squareFreeFactorMap(IExpr arg1, VariablesSet eVar,
      IRational[] content, EvalEngine engine) {
    LinkedHashMap<IExpr, Long> factorMap = new LinkedHashMap<IExpr, Long>();
    boolean[] anyPolynomial = new boolean[] {false};
    if (!collectSquareFreeFactors(arg1, 1L, eVar, factorMap, content, anyPolynomial, engine)
        || !anyPolynomial[0]) {
      return null;
    }
    // every step replaces two factors by three of lower degree, so this ends
    boolean refined = true;
    for (int guard = 0; refined && guard < 64; guard++) {
      refined = false;
      List<IExpr> sums = new ArrayList<IExpr>();
      for (IExpr factor : factorMap.keySet()) {
        if (factor.isPlus()) {
          sums.add(factor);
        }
      }
      search: for (int i = 0; i < sums.size(); i++) {
        for (int j = i + 1; j < sums.size(); j++) {
          IExpr f = sums.get(i);
          IExpr g = sums.get(j);
          IExpr common = S.PolynomialGCD.of(engine, f, g);
          if (!common.isPlus()) {
            continue;
          }
          IExpr fRest = engine.evaluate(F.Expand(F.Cancel(F.Divide(f, common))));
          IExpr gRest = engine.evaluate(F.Expand(F.Cancel(F.Divide(g, common))));
          if (!fRest.isFree(x -> x.isPower() && x.exponent().isNegative(), false)
              || !gRest.isFree(x -> x.isPower() && x.exponent().isNegative(), false)) {
            continue;
          }
          long fPower = factorMap.remove(f);
          long gPower = factorMap.remove(g);
          addSignedFactor(factorMap, common, fPower + gPower, content, engine);
          addSignedFactor(factorMap, fRest, fPower, content, engine);
          addSignedFactor(factorMap, gRest, gPower, content, engine);
          refined = true;
          break search;
        }
      }
    }
    // every sum with the sign of its lexicographically leading term positive
    LinkedHashMap<IExpr, Long> signed = new LinkedHashMap<IExpr, Long>();
    for (Map.Entry<IExpr, Long> entry : factorMap.entrySet()) {
      addSignedFactor(signed, entry.getKey(), entry.getValue(), content, engine);
    }
    // a numerator factor which cancelled a denominator one
    signed.values().removeIf(exponent -> exponent == 0L);
    return signed;
  }

  /**
   * Add <code>factor^exponent</code> to the factors: a number goes into the content, and a sum
   * whose leading term is negative is negated, with its sign in the content.
   */
  private static void addSignedFactor(Map<IExpr, Long> factorMap, IExpr factor, long exponent,
      IRational[] content, EvalEngine engine) {
    if (factor.isRational()) {
      content[0] = content[0].multiply(signedPower((IRational) factor, exponent));
      return;
    }
    if (factor.isPlus() && hasNegativeLeadingTerm((IAST) factor, engine)) {
      factor = engine.evaluate(F.Distribute(F.Times(F.CN1, factor)));
      if ((exponent & 1L) == 1L) {
        content[0] = content[0].negate();
      }
    }
    addSquareFreeFactor(factorMap, factor, exponent);
  }

  public static Optional<IRational> factorTermsGCD(IAST plusAST, EvalEngine engine) {
    IRational gcd1 = null;
    if (plusAST.arg1().isRational()) {
      gcd1 = (IRational) plusAST.arg1();
    } else if (plusAST.arg1().isTimes() && plusAST.arg1().first().isRational()) {
      gcd1 = (IRational) plusAST.arg1().first();
    }
    if (gcd1 == null) {
      return Optional.empty();
    }
    for (int i = 2; i < plusAST.size(); i++) {
      IRational gcd2 = null;
      if (plusAST.get(i).isRational()) {
        gcd2 = (IRational) plusAST.get(i);
      } else if (plusAST.get(i).isTimes() && plusAST.get(i).first().isRational()) {
        gcd2 = (IRational) plusAST.get(i).first();
      }
      if (gcd2 == null) {
        return Optional.empty();
      }

      final IExpr gcd12 = gcd1.gcd(gcd2); // engine.evaluate(F.GCD(gcd1, gcd2));
      if (gcd12.isRational() && !gcd12.isOne()) {
        if (gcd1.isNegative() && gcd2.isNegative()) {
          gcd1 = ((IRational) gcd12).negate();
        } else {
          gcd1 = (IRational) gcd12;
        }
      } else {
        return Optional.empty();
      }
    }
    if (gcd1.isMinusOne()) {
      return Optional.empty();
    }
    return Optional.of(gcd1);
  }

  /**
   * Factor out a rational number which may be a factor in every sub-expression of <code>plus
   * </code>.
   *
   * @param plusAST
   * @param engine
   * @return {@link F#NIL} if the factor couldn't be found
   */
  /* package private */ public static @AllowNIL IExpr factorTermsPlus(IAST plusAST, EvalEngine engine) {
    Optional<IRational> gcd1 = factorTermsGCD(plusAST, engine);
    if (gcd1.isPresent()) {
      IRational rationalGCD = gcd1.get();
      return F.Times(rationalGCD, F.Expand(F.Times(rationalGCD.inverse(), plusAST))).eval(engine);
    }
    return F.NIL;
  }

  /**
   * The signs of the factors of a factorization, see {@link #factorSigns(IExpr, EvalEngine)}. For a
   * polynomial they are determined until they don't change, so that the factorization of a
   * factorization is the same expression: the evaluation of <code>(-6*(-x+y))^2</code> gives
   * <code>36*(-x+y)^2</code>, which is <code>36*(x-y)^2</code>. A quotient keeps the signs of the
   * first pass.
   */
  public static IExpr stableFactorSigns(IExpr factorization, EvalEngine engine) {
    IExpr result = factorSigns(factorization, engine);
    for (int i = 0; i < 4; i++) {
      IExpr evaluated = engine.evaluate(result);
      if (!hasNoNegativePower(evaluated)) {
        return result;
      }
      IExpr signed = factorSigns(evaluated, engine);
      signed = signed.isTimes()
          ? ((IAST) signed).map(factor -> positiveEvenPower(factor, engine), 1)
          : positiveEvenPower(signed, engine);
      if (signed.equals(evaluated)) {
        return result;
      }
      result = signed;
    }
    return result;
  }

  /** Whether the expression contains no power with a negative exponent. */
  public static boolean hasNoNegativePower(IExpr expr) {
    return expr.isFree(x -> x.isPower() && x.exponent().isNegative(), false);
  }

  /** An even power of a sum with a positive first term, which doesn't change the other factors. */
  private static IExpr positiveEvenPower(IExpr factor, EvalEngine engine) {
    if (factor.isPower() && factor.base().isPlus() && factor.exponent().isInteger()
        && factor.exponent().isPositive() && ((IInteger) factor.exponent()).isEven()
        && hasNegativeLeadingTerm((IAST) factor.base(), engine)) {
      IExpr negated = engine.evaluate(F.Distribute(F.Times(F.CN1, factor.base())));
      if (negated.isPlus()) {
        return F.Power(negated, factor.exponent());
      }
    }
    return factor;
  }

  /**
   * The factors of a factorization with the sign they are written with: in every factor which is a
   * sum, the term which comes first in the lexicographic order of the generators - the first
   * generator in its highest power - has a positive coefficient. The signs which are taken out of
   * the factors are one factor <code>-1</code> in front: <code>(-a+b)^3</code> is
   * <code>-(a-b)^3</code>, <code>(-x+y)*(x+2*y)</code> is <code>-(x-y)*(x+2*y)</code>.
   *
   * @param factorization the result of a factorization
   * @return <code>factorization</code> itself if it is no product or power of sums
   */
  public static IExpr factorSigns(IExpr factorization, EvalEngine engine) {
    IAST factors;
    if (factorization.isTimes()) {
      factors = (IAST) factorization;
    } else if (factorization.isPower() && factorization.base().isPlus()
        && factorization.exponent().isInteger()) {
      factors = F.Times(factorization);
    } else {
      return factorization;
    }
    // a factored denominator (a*b)^(-1) is a^(-1)*b^(-1): each of its factors gets its sign
    IExpr signed = factorSigns(factorization, flatten(factors, false), engine);
    if (factors.exists(x -> x.isTimes())) {
      // a factored numerator a*b inside the product: its factors only if that cancels one, as in
      // (1-x)*(1+x)/(-1+x), which is -1-x
      IExpr flat = factorSigns(factorization, flatten(factors, true), engine);
      if (countFactors(flat) < countFactors(engine.evaluate(signed))) {
        return flat;
      }
    }
    return signed;
  }

  /**
   * The factors of the powers of products (with a negative exponent only, unless
   * <code>numerators</code>) and, if <code>numerators</code>, of the nested products.
   */
  private static IAST flatten(IAST factors, boolean numerators) {
    if (!factors.exists(x -> (numerators && x.isTimes()) || (x.isPower() && x.base().isTimes()
        && x.exponent().isInteger() && (numerators || x.exponent().isNegative())))) {
      return factors;
    }
    IASTAppendable flat = F.TimesAlloc(factors.argSize() + 4);
    for (IExpr factor : factors) {
      if (numerators && factor.isTimes()) {
        flat.appendArgs((IAST) factor);
      } else if (factor.isPower() && factor.base().isTimes() && factor.exponent().isInteger()
          && (numerators || factor.exponent().isNegative())) {
        for (IExpr base : (IAST) factor.base()) {
          flat.append(F.Power(base, factor.exponent()));
        }
      } else {
        flat.append(factor);
      }
    }
    return flat;
  }

  private static IExpr factorSigns(IExpr factorization, IAST factors, EvalEngine engine) {
    final boolean polynomial = hasNoNegativePower(factorization);
    boolean negative = false;
    boolean changed = false;
    IASTAppendable result = F.TimesAlloc(factors.argSize() + 1);
    for (int i = 1; i <= factors.argSize(); i++) {
      IExpr factor = factors.get(i);
      IExpr sum = factor.isPower() && factor.exponent().isInteger() ? factor.base() : factor;
      if (!sum.isPlus() || !hasNegativeLeadingTerm((IAST) sum, engine)) {
        result.append(factor);
        continue;
      }
      IExpr negated = engine.evaluate(F.Distribute(F.Times(F.CN1, sum)));
      if (!negated.isPlus()) {
        result.append(factor);
        continue;
      }
      changed = true;
      if (factor.isPower()) {
        negative ^= ((IInteger) factor.exponent()).isOdd();
        result.append(F.Power(negated, factor.exponent()));
      } else {
        negative = !negative;
        result.append(negated);
      }
    }
    if (!changed) {
      return factorization;
    }
    if (negative) {
      // a negative coefficient takes the factor -1: -y*(1-x)^3*(x+y) is y*(-1+x)^3*(x+y)
      final boolean absorbed = polynomial && factors.arg1().isReal() && factors.arg1().isNegative();
      result.append(1, F.CN1);
      if (!absorbed && result.exists(x -> x.isPlus())) {
        // a factor -1 in front of a sum is multiplied into the sum when the product is evaluated,
        // -(x-y)*(x+2*y) is (-x+y)*(x+2*y): such a product keeps the signs it had - unless the
        // equal signs let a numerator factor cancel a denominator one: (1-x)*(1+x)/(-1+x) is -1-x
        IExpr evaluated = engine.evaluate(mergeEqualBases(result, engine));
        return countFactors(evaluated) < countFactors(factors) ? evaluated : factorization;
      }
    }
    return engine.evaluate(mergeEqualBases(result, engine));
  }

  /**
   * The product with the exponents of equal bases added: <code>(-1+x)*(-1+x)^(-2)</code> is
   * <code>(-1+x)^(-1)</code>. An even power of a sum is written with the other sign,
   * <code>(-1+x)^(-2)</code> is <code>(1-x)^(-2)</code>, so the factors would not cancel when the
   * product is evaluated. A sum and its negative are one base too:
   * <code>(1-x)^2*(-1+x)^(-3)</code> is <code>(-1+x)^(-1)</code>, with the factor
   * <code>(-1)^k</code> of the odd exponents <code>k</code> of the negative. A base with an exponent
   * which is no integer keeps its sign: <code>Sqrt(-2+x)*(2-x)^(-2)</code> is
   * <code>(-2+x)^(-3/2)</code>, while <code>Sqrt(-2+x)*Sqrt(2-x)</code> stays as it is.
   */
  private static IAST mergeEqualBases(IAST product, EvalEngine engine) {
    java.util.LinkedHashMap<IExpr, IExpr> exponents = new java.util.LinkedHashMap<IExpr, IExpr>();
    // the bases with an exponent which is no integer: their sign can't be changed
    java.util.Set<IExpr> fixedSign = new java.util.HashSet<IExpr>();
    IASTAppendable rest = F.TimesAlloc(product.argSize());
    boolean negative = false;
    for (IExpr factor : product) {
      IExpr base;
      IExpr exponent;
      if (factor.isPower() && factor.base().isPlus() && factor.exponent().isRational()) {
        base = factor.base();
        exponent = factor.exponent();
      } else if (factor.isPlus()) {
        base = factor;
        exponent = F.C1;
      } else {
        rest.append(factor);
        continue;
      }
      boolean fixed = !exponent.isInteger();
      if (!exponents.containsKey(base)) {
        IExpr negated = engine.evaluate(F.Times(F.CN1, base));
        if (exponents.containsKey(negated)) {
          if (fixed && fixedSign.contains(negated)) {
            // Sqrt(-2+x)*Sqrt(2-x) isn't Sqrt(-1)*(-2+x)
            rest.append(factor);
            continue;
          }
          if (fixed || (!fixedSign.contains(negated) && negated.isPlus()
              && hasNegativeLeadingTerm((IAST) negated, engine)
              && !hasNegativeLeadingTerm((IAST) base, engine))) {
            // keep the sum with the positive leading term: (1-x)^2/(-1+x)^3 is 1/(-1+x)
            IExpr previous = exponents.remove(negated);
            negative ^= ((IInteger) previous).isOdd();
            exponent = exponent.plus(previous);
          } else {
            negative ^= ((IInteger) exponent).isOdd();
            base = negated;
          }
        }
      }
      if (fixed) {
        fixedSign.add(base);
      }
      exponents.merge(base, exponent, IExpr::plus);
    }
    if (exponents.size() + rest.argSize() == product.argSize()) {
      return product;
    }
    if (negative) {
      rest.append(F.CN1);
    }
    exponents.forEach((base, exponent) -> rest.append(F.Power(base, exponent)));
    return rest;
  }

  /** The number of non-numeric factors of a product. */
  private static int countFactors(IExpr product) {
    return product.isTimes() ? ((IAST) product).count(x -> !x.isNumber())
        : (product.isNumber() ? 0 : 1);
  }

  /** Whether the lexicographically first term of the sum has a negative coefficient. */
  public static boolean hasNegativeLeadingTerm(IAST sum, EvalEngine engine) {
    IExpr generators = S.Variables.of(engine, sum);
    if (!generators.isList() || generators.argSize() == 0) {
      return false;
    }
    return hasNegativeLeadingTerm(sum, (IAST) generators, engine);
  }

  /**
   * Whether the lexicographically first term of the sum, with the variables ranked in the given
   * order, has a negative coefficient.
   */
  public static boolean hasNegativeLeadingTerm(IAST sum, IAST variables, EvalEngine engine) {
    IExpr leading = F.NIL;
    int[] best = null;
    for (int i = 1; i <= sum.argSize(); i++) {
      IExpr term = sum.get(i);
      int[] exponents = new int[variables.argSize()];
      for (int k = 1; k <= variables.argSize(); k++) {
        IExpr variable = variables.get(k);
        int e = term.isFree(variable) ? 0
            : S.Exponent.of(engine, term, variable).toIntDefault(Integer.MIN_VALUE);
        if (e == Integer.MIN_VALUE) {
          return false;
        }
        exponents[k - 1] = e;
      }
      if (best == null || java.util.Arrays.compare(exponents, best) > 0) {
        best = exponents;
        leading = term;
      }
    }
    return leading.isPresent()
        && (leading.isNegative() || (leading.isTimes() && leading.first().isNegative()));
  }

  public static IExpr factorWithPolynomialHomogenization(IAST expr, VariablesSet eVar, boolean trig,
      EvalEngine engine) {
    if (!expr.isFree(x -> x.isCos(), false) && !expr.isFree(x -> x.isSin(), false)) {
      // Sin(x)^2-Cos(x)^2 factors with Sin(x) and Cos(x) as two unknowns. The rewriting below
      // would turn it into -1+2*Sin(x)^2 first, which does not factor - so the factorization
      // over the functions as they stand is taken where there is one.
      IExpr plain = factorHomogenized(expr, new VariablesSet(expr), false, engine);
      if ((plain.isTimes() && ((IAST) plain).count(x -> !x.isNumber()) >= 2)
          || (plain.isPower() && plain.base().isPlus() && plain.exponent().isInteger())) {
        return plain;
      }
    }
    // The trigonometric rewriting (TrigExpand, Cos(x)^2 -> 1-Sin(x)^2, ...) doesn't depend on the
    // Trig option: Simplify() and TrigFactor() call Factor() without it and rely on the rewriting
    // to cancel trigonometric expressions.
    PolynomialHomogenization substitutions = new PolynomialHomogenization(engine, true);
    IExpr polynomial = substitutions.replaceForward(expr);
    if (!trig && polynomial.leafCount() > MIN_LARGE_TRIG_REWRITING
        && polynomial.leafCount() > MAX_TRIG_REWRITING_GROWTH * expr.leafCount()) {
      return factorHomogenized(expr, eVar, false, engine);
    }
    return factorHomogenized(expr, eVar, substitutions, polynomial, engine);
  }

  /**
   * The factorization over the trigonometric functions as they stand is used, if their rewriting
   * makes the expression larger than this factor. The functions of several multiple angles or of
   * sums of angles give polynomials with thousands of leaves, whose factorization is never a
   * simpler form of the expression: <code>Cot(2*x)+Cot(x-y)</code> in a denominator is enough.
   */
  private static final int MAX_TRIG_REWRITING_GROWTH = 3;

  /** A trigonometric rewriting up to this leaf count is never taken as too large. */
  private static final int MIN_LARGE_TRIG_REWRITING = 100;

  private static @AllowNIL IExpr factorHomogenized(IAST expr, VariablesSet eVar, boolean trigRewriting,
      EvalEngine engine) {
    PolynomialHomogenization substitutions = new PolynomialHomogenization(engine, trigRewriting);
    return factorHomogenized(expr, eVar, substitutions, substitutions.replaceForward(expr), engine);
  }

  /**
   * @param substitutions the substitutions which made <code>subsPolynomial</code> of
   *        <code>expr</code>
   */
  private static @AllowNIL IExpr factorHomogenized(IAST expr, VariablesSet eVar,
      PolynomialHomogenization substitutions, IExpr subsPolynomial, EvalEngine engine) {
    boolean originalHasComplex = !expr.isFree(x -> x.isComplex() || x.isComplexNumeric(), false);

    // Update gaussianIntegers based on the homogenized polynomial to support TrigToExp complex
    // numbers
    boolean gaussianIntegers = originalHasComplex;
    if (!gaussianIntegers) {
      gaussianIntegers = !subsPolynomial.isFree(x -> x.isComplex() || x.isComplexNumeric(), false);
    }

    IExpr factorization = F.NIL;

    if (subsPolynomial.isAST()) {
      eVar.addAll(substitutions.substitutedVariablesSet());

      // Support Laurent polynomials (negative exponents) by converting them to a rational
      // expression first
      IExpr[] fractionParts = numeratorDenominator((IAST) subsPolynomial, true, engine);
      if (fractionParts[1].isOne()) {
        // Together cancelled every denominator: its result, not the sum of fractions, is the
        // polynomial - 1/(1+x)+x/(1+x) is 1
        fractionParts[0] = fractionParts[2];
      }

      IExpr numeratorFact =
          factorComplex(fractionParts[0], eVar.getVarList(), S.Times, gaussianIntegers, engine);
      if (!fractionParts[1].isOne()) {
        if (numeratorFact.isPresent()) {
          IExpr denominatorFact =
              factorComplex(fractionParts[1], eVar.getVarList(), S.Times, gaussianIntegers, engine);
          IExpr denom = denominatorFact.isPresent() ? denominatorFact : fractionParts[1];
          factorization = engine.evaluate(F.Divide(numeratorFact, denom));
        }
      } else {
        factorization = numeratorFact.isPresent() ? numeratorFact : fractionParts[0];
      }
    } else {
      factorization =
          factorComplex(subsPolynomial, eVar.getVarList(), S.Times, gaussianIntegers, engine);
    }

    if (factorization.isPresent()) {
      IExpr result = substitutions.replaceBackward(factorization);
      // Safety net: avoid generating complex numbers in the final result if they weren't present
      // originally
      // if (!originalHasComplex
      // && !result.isFree(x -> x.isComplex() || x.isComplexNumeric(), false)) {
      // return expr;
      // }
      return result;
    }

    return expr;
  }

  /**
   * Determine common factors in a <code>Plus(...)</code> expression. Index <code>[0]</code>
   * contains the common factor. Index <code>[1]</code> contains the rest <code>Plus(...)</code>
   * factor;
   *
   * @param list a <code>List(...)</code> or <code>Plus(...)</code> AST of terms
   * @param reduceOneIdentityRest reduce the rest expression if only 1 argument is assigned
   * @return {@link Optional#empty()} if no common factor was found.
   */
  public static Optional<IExpr[]> findCommonFactors(IAST list, boolean reduceOneIdentityRest) {
    if (list.size() > 2) {
      HashMap<IExpr, IInteger> map = new HashMap<IExpr, IInteger>();
      splitTimesArg1(list.arg1(), map);
      if (map.size() != 0) {
        for (int i = 2; i < list.size(); i++) {
          if (!splitTimesRest(list.get(i), map)) {
            // fail fast
            return Optional.empty();
          }
        }

        IASTAppendable commonFactor = F.TimesAlloc(map.size());
        for (Map.Entry<IExpr, IInteger> entry : map.entrySet()) {
          final IExpr key = entry.getKey();
          IInteger exponent = entry.getValue();
          if (exponent.isOne()) {
            commonFactor.append(key);
          } else {
            commonFactor.append(F.Power(key, exponent));
          }
        }

        final IExpr[] result = new IExpr[2];
        result[0] = commonFactor.oneIdentity1();
        if (!result[0].isOne()) {
          IExpr inverse = result[0].inverse();

          IASTAppendable commonPlus = F.PlusAlloc(list.argSize());
          list.forEach(x -> commonPlus.append(F.Times(inverse, x)));
          if (reduceOneIdentityRest) {
            result[1] = commonPlus.oneIdentity1();
          } else {
            result[1] = commonPlus;
          }
          return Optional.of(result);
        }
      }
    }
    return Optional.empty();
  }

  /**
   * Split the expression into numerator and denominator parts, by separating positive and negative
   * powers and afterwards evaluate the numerator and denominator separately.
   *
   * @param arg
   * @param trig determine the denominator by splitting up functions like <code>
   *     Tan[],Cot[], Csc[],...</code>
   * @return the numerator and denominator expression or {@link Optional#empty()} if no denominator
   *         was found.
   */
  public static Optional<IExpr[]> fractionalParts(final IExpr arg, boolean trig) {
    return fractionalParts(arg, trig, true);
  }

  /**
   * Split the expression into numerator and denominator parts, by separating positive and negative
   * powers.
   *
   * @param arg
   * @param trig determine the denominator by splitting up functions like <code>
   *     Tan[],Cot[], Csc[],...</code>
   * @param evalParts evaluate the numerator and denominator separately
   * @return the numerator and denominator expression or {@link Optional#empty()} if no denominator
   *         was found.
   */
  public static Optional<IExpr[]> fractionalParts(final IExpr arg, boolean trig,
      boolean evalParts) {
    if (arg.isAST()) {
      IAST ast = (IAST) arg;
      if (arg.isTimes()) {
        return fractionalPartsTimesPower(ast, false, true, trig, evalParts, true, true);
      } else if (arg.isPower()) {
        return fractionalPartsPower(ast, trig, true);
      } else {
        IExpr numerForm = numeratorTrigForm(ast, trig);
        if (numerForm.isPresent()) {
          IExpr denomForm = denominatorTrigForm(ast, trig);
          if (denomForm.isPresent()) {
            IExpr[] parts = new IExpr[2];
            parts[0] = numerForm;
            parts[1] = denomForm;
            return Optional.of(parts);
          }
        }
      }
    }
    return Optional.empty();
  }

  /**
   * Return the denominator for the given <code>Power[...]</code> {@link IAST} by separating
   * positive and negative powers.
   *
   * @param powerAST a power expression (a^b)
   * @param trig if <code>true</code> get the "trigonometric form" of the given function. Example:
   *        Csc[x] gives Sin[x].
   * @param splitPowerPlusExponents split <code>Power()</code> expressions with <code>Plus()
   *     </code> exponents like <code>a^(-x+y)</code> into numerator <code>a^y</code> and
   *        denominator <code>a^x</code>
   * @return the numerator and denominator expression or {@link Optional#empty()}
   */
  public static Optional<IExpr[]> fractionalPartsPower(final IAST powerAST, boolean trig,
      boolean splitPowerPlusExponents) {
    IExpr[] parts = new IExpr[2];
    parts[0] = F.C1;

    IExpr base = powerAST.base();
    IExpr exponent = powerAST.exponent();
    if (base.isZero() && !exponent.isNumber()) {
      // 0^(1-a) is no quotient 0^1/0^a == 0: the exponent decides between 0, 1 and infinity
      return Optional.empty();
    }
    if (exponent.isReal()) {
      IReal sn = (IReal) exponent;
      if (sn.isMinusOne()) {
        parts[1] = base;
        return Optional.of(parts);
      } else if (sn.isNegative()) {
        parts[1] = F.Power(base, sn.negate());
        return Optional.of(parts);
      } else {
        if (sn.isInteger() && base.isAST()) {
          // positive integer
          IAST function = (IAST) base;
          // if (function.isTimes()) {
          // IExpr[] partsArg1 = fractionalPartsTimesPower(function, true, true, trig,
          // true);
          // if (partsArg1 != null) {
          // parts[0] = F.Power(partsArg1[0], sn);
          // parts[1] = F.Power(partsArg1[1], sn);
          // return parts;
          // }
          // }
          IExpr numerForm = numeratorTrigForm(function, trig);
          if (numerForm.isPresent()) {
            IExpr denomForm = denominatorTrigForm(function, trig);
            if (denomForm.isPresent()) {
              parts[0] = F.Power(numerForm, sn);
              parts[1] = F.Power(denomForm, sn);
              return Optional.of(parts);
            }
          }
        }
      }
    } else if (splitPowerPlusExponents && exponent.isPlus()) {
      // base ^ (a+b+c...)
      IAST plusAST = (IAST) exponent;
      IAST[] result = plusAST.filterNIL(AbstractFunctionEvaluator::getNormalizedNegativeExpression);
      IAST plus = result[0];
      if (plus.argSize() > 0) {
        parts[1] = base.power(plus.oneIdentity0());
        parts[0] = base.power(result[1].oneIdentity0());
        return Optional.of(parts);
      }
      return Optional.empty();
    }
    IExpr positiveExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(exponent);
    if (positiveExpr.isPresent()) {
      parts[1] = F.Power(base, positiveExpr);
      return Optional.of(parts);
    }
    return Optional.empty();
  }

  /**
   * Split the expression into numerator and denominator parts, by separating positive and negative
   * powers. Or split a number by numerator and denominator part.
   *
   * @param arg
   * @param trig determine the denominator by splitting up functions like <code>
   *     Tan[],Cot[], Csc[],...</code>
   * @param evalParts evaluate the numerator and denominator separately
   * @return the numerator and denominator expression or {@link Optional#empty()}
   */
  public static Optional<IExpr[]> fractionalPartsRational(final IExpr arg, boolean trig,
      boolean evalParts) {
    if (arg.isFraction()) {
      IFraction fr = (IFraction) arg;
      IExpr[] parts = new IExpr[2];
      parts[0] = fr.numerator();
      parts[1] = fr.denominator();
      return Optional.of(parts);
    } else if (arg.isComplex()) {
      IRational re = ((IComplex) arg).getRealPart();
      IRational im = ((IComplex) arg).getImaginaryPart();
      if (re.isFraction() || im.isFraction()) {
        IExpr[] parts = new IExpr[2];
        parts[0] = re.numerator().times(im.denominator())
            .plus(im.numerator().times(re.denominator()).times(F.CI));
        parts[1] = re.denominator().times(im.denominator());
        return Optional.of(parts);
      }
      return Optional.empty();
    }
    return fractionalParts(arg, trig, evalParts);
  }

  /**
   * Return the numerator and denominator for the given <code>Times[...]</code> or <code>Power[a, b]
   * </code> AST, by separating positive and negative powers.
   *
   * @param timesPower a Times[] or Power[] expression (a*b*c....) or a^b
   * @param splitNumeratorOne split a fractional number into numerator and denominator, only if the
   *        numerator is 1, if <code>true</code>, ignore <code>splitFractionalNumbers</code>
   *        parameter.
   * @param splitFractionalNumbers split a fractional number into numerator and denominator
   * @param trig try to find a trigonometric numerator/denominator form (Example: <code>Csc[x]
   *     </code> gives <code>1 / Sin[x]</code>)
   * @param evalParts evaluate the determined numerator and denominator parts
   * @param negateNumerDenom negate numerator and denominator, if they are both negative
   * @param splitPowerPlusExponents split <code>Power()</code> expressions with <code>Plus()</code>
   *        exponents like <code>a^(-x+y)</code> into numerator <code>a^y</code> and denominator
   *        <code>
   *     a^x</code>
   * @return the numerator and denominator expression and an optional fractional number (maybe
   *         <code>null</code>), if splitNumeratorOne is <code>true</code>
   */
  public static Optional<IExpr[]> fractionalPartsTimesPower(final IAST timesPower,
      boolean splitNumeratorOne, boolean splitFractionalNumbers, boolean trig, boolean evalParts,
      boolean negateNumerDenom, boolean splitPowerPlusExponents) {
    if (timesPower.isPower()) {
      return fractionalPartsPower(timesPower, trig, splitPowerPlusExponents);
    }

    IAST timesAST = timesPower;
    IExpr[] result = new IExpr[3];
    result[2] = null;
    IASTAppendable numerator = F.TimesAlloc(timesAST.size());
    IASTAppendable denominator = F.TimesAlloc(timesAST.size());

    IAST argAST;
    boolean evaled = false;
    boolean splitFractionEvaled = false;
    for (int i = 1; i < timesAST.size(); i++) {
      final IExpr arg = timesAST.get(i);
      if (arg.isAST()) {
        argAST = (IAST) arg;
        if (trig && argAST.isAST1()) {
          IExpr numerForm = numeratorTrigForm(argAST, trig);
          if (numerForm.isPresent()) {
            IExpr denomForm = denominatorTrigForm(argAST, trig);
            if (denomForm.isPresent()) {
              if (!numerForm.isOne()) {
                numerator.append(numerForm);
              }
              if (!denomForm.isOne()) {
                denominator.append(denomForm);
              }
              evaled = true;
              continue;
            }
          }
        } else if (arg.isPower()) {
          Optional<IExpr[]> parts = fractionalPartsPower((IAST) arg, trig, splitPowerPlusExponents);
          if (parts.isPresent()) {
            IExpr[] elements = parts.get();
            if (!elements[0].isOne()) {
              numerator.append(elements[0]);
            }
            if (!elements[1].isOne()) {
              denominator.append(elements[1]);
            }
            evaled = true;
            continue;
          }
        }
      } else if (i == 1) {
        if (arg.isFraction()) {
          if (splitNumeratorOne) {
            IFraction fr = (IFraction) arg;
            if (fr.numerator().isOne()) {
              denominator.append(fr.denominator());
              splitFractionEvaled = true;
              continue;
            }
            if (fr.numerator().isMinusOne()) {
              numerator.append(fr.numerator());
              denominator.append(fr.denominator());
              splitFractionEvaled = true;
              continue;
            }
            result[2] = fr;
            continue;
          } else if (splitFractionalNumbers) {
            IFraction fr = (IFraction) arg;
            if (!fr.numerator().isOne()) {
              numerator.append(fr.numerator());
            }
            denominator.append(fr.denominator());
            evaled = true;
            continue;
          }
        } else if (arg.isComplex()) {
          IComplex cmp = (IComplex) arg;
          if (splitFractionalNumbers) {
            IRational re = cmp.getRealPart();
            IRational im = cmp.getImaginaryPart();
            if (re.isFraction() || im.isFraction()) {
              numerator.append(re.numerator().times(im.denominator())
                  .plus(im.numerator().times(re.denominator()).times(F.CI)));
              denominator.append(re.denominator().times(im.denominator()));
              evaled = true;
              continue;
            }
          }

          // if (cmp.re().isZero() && cmp.im().isFraction()) {
          // IFraction fr = (IFraction) cmp.im();
          // if (splitNumeratorOne) {
          // if (fr.numerator().isOne()) {
          // numerator.append(F.CI);
          // denominator.append(fr.denominator());
          // splitFractionEvaled = true;
          // continue;
          // }
          // if (fr.numerator().isMinusOne()) {
          // numerator.append(F.CNI);
          // denominator.append(fr.denominator());
          // splitFractionEvaled = true;
          // continue;
          // }
          // } else
          // if (splitFractionalNumbers) {
          // numerator.append(F.CC(F.C0, fr.numerator()));
          // denominator.append(fr.denominator());
          // evaled = true;
          // continue;
          // }
          // }
        }
      }
      numerator.append(arg);
    }
    if (evaled) {
      if (evalParts) {
        result[0] = F.eval(numerator);
        result[1] = F.eval(denominator);
      } else {
        result[0] = numerator.oneIdentity1();
        result[1] = denominator.oneIdentity1();
      }
      if (negateNumerDenom && result[0].isNumber() && result[0].isNegative() && result[1].isPlus()
          && result[1].isAST2()) {
        // negate numerator and denominator:
        result[0] = result[0].negate();
        result[1] = result[1].negate();
      }
      return Optional.of(result);
    }
    if (splitFractionEvaled) {
      result[0] = numerator.oneIdentity1();
      if (!result[0].isTimes() && !result[0].isPlus()) {
        result[1] = denominator.oneIdentity1();
        return Optional.of(result);
      }
      if (result[0].isTimes() && result[0].isAST2() && ((IAST) result[0]).arg1().isMinusOne()) {
        result[1] = denominator.oneIdentity1();
        return Optional.of(result);
      }
    }
    return Optional.empty();
  }

  /**
   * Generates the optimal closed-form expression for the linear recurrence y_n = a * y_{n-1} - b *
   * y_{n-2} with initial conditions y_0 = 0, y_1 = 1. (Note: For generating functions 1/(1 - ax +
   * bx^2), pass n = n + 1).
   *
   * <p>
   * By default the canonical sequence identities (Fibonacci, ChebyshevU) are used when they match.
   */
  public static IExpr generalizedBinet(IExpr a, IExpr b, IExpr n, EvalEngine engine) {
    return generalizedBinet(a, b, n, engine, true);
  }

  /**
   * Generates the optimal closed-form expression for the linear recurrence y_n = a * y_{n-1} - b *
   * y_{n-2} with initial conditions y_0 = 0, y_1 = 1. (Note: For generating functions 1/(1 - ax +
   * bx^2), pass n = n + 1).
   *
   * @param useCanonicalForms if {@code true} the canonical sequence identities (Fibonacci,
   *        ChebyshevU) are returned when they match; if {@code false} the explicit universal Binet
   *        formula is always returned (used by {@code RSolve}, which canonicalizes special
   *        sequences in a later pass).
   */
  public static @AllowNIL IExpr generalizedBinet(IExpr a, IExpr b, IExpr n, EvalEngine engine,
      boolean useCanonicalForms) {
    if (a == null || b == null || n == null) {
      return F.NIL;
    }

    // 1. Canonical Sequence Identities
    if (useCanonicalForms) {
      if (b.equals(F.CN1) && a.isOne()) {
        return F.Fibonacci(n);
      }
      if (b.isOne()) {
        IExpr t = engine.evaluate(F.Times(a, F.C1D2));
        return F.ChebyshevU(F.Subtract(n, F.C1), t);
      }
    }

    // 2. Universal Binet Formula for Generic Roots
    IExpr delta = engine.evaluate(F.Sqrt(F.Subtract(F.Sqr(a), F.Times(F.C4, b))));

    // r1 = a + delta, r2 = a - delta
    IExpr r1 = engine.evaluate(F.Plus(a, delta));
    IExpr r2 = engine.evaluate(F.Subtract(a, delta));

    // (r1^n - r2^n) / (2^n * delta)
    IExpr term1 = engine.evaluate(F.Power(r1, n));
    IExpr term2 = engine.evaluate(F.Power(r2, n));

    IExpr numBinet = engine.evaluate(F.Subtract(term1, term2));
    IExpr denBinet = engine.evaluate(F.Times(F.Power(F.C2, n), delta));

    return engine.evaluate(F.Together(F.Divide(numBinet, denBinet)));
  }

  /**
   * Polynomials of the form <code>x^(2*p) + x^p + 1</code> have exactly two factors for all primes
   * <code>p != 3</code>. One is <code>x^2 + x + 1</code>, and its cofactor is a polynomial whose
   * coefficients are all <code>1, 0, or −1</code>.
   *
   * @param poly
   * @param expr
   * @param variable
   * @param engine
   * @return
   */
  public static @AllowNIL IExpr heuristicXP2XPOne(GenPolynomial<edu.jas.arith.BigInteger> poly, IAST expr,
      IExpr variable, EvalEngine engine) {
    if (poly.length() == 3 && poly.ring.tord == TermOrderByName.INVLEX && poly.ring.nvar == 1) {
      edu.jas.arith.BigInteger a = edu.jas.arith.BigInteger.ZERO;
      edu.jas.arith.BigInteger b = edu.jas.arith.BigInteger.ZERO;
      edu.jas.arith.BigInteger c = edu.jas.arith.BigInteger.ZERO;
      edu.jas.arith.BigInteger one = edu.jas.arith.BigInteger.ONE;
      long expA = 0;
      long p = 0;
      long expC = 0;
      int i = 0;
      for (Monomial<edu.jas.arith.BigInteger> monomial : poly) {
        final edu.jas.arith.BigInteger coeff = monomial.coefficient();
        long lExp = monomial.exponent().getVal(0);
        i++;
        if (i == 1) {
          a = coeff;
          expA = lExp;
        } else if (i == 2) {
          b = coeff;
          p = lExp;
        } else if (i == 3) {
          c = coeff;
          expC = lExp;
        }
      }
      if (a.equals(one) && b.equals(one) && c.equals(one)) {
        if (expC == 0L && (p != 3L) && (expA == p * 2) && MachinePrime.isPrime(p)) {
          // polynomials of the form x^(2*p) + x^p + 1 have exactly two factors for
          // all primes p != 3. One is x^2 + x + 1, and its cofactor is a polynomial whose
          // coefficients are all 1, 0, or −1.
          IExpr x = variable;
          IExpr p1 = F.Plus(F.Power(x, F.C2), x, F.C1);
          IExpr p2 = engine.evaluate(F.PolynomialQuotient(expr, p1, x));
          return F.Times(p1, p2);
        }
      }
    }
    return F.NIL;
  }

  public static boolean isPolynomial(IExpr expr) {
    if (expr.isPlus() || expr.isTimes() || expr.isPower()) {
      IExpr expanded = F.evalExpand(expr);
      ExprPolynomialRing ring = new ExprPolynomialRing(F.CEmptyList);
      return ring.isPolynomial(expanded);
    }
    return expr.isPolynomial(F.CEmptyList);
  }

  /**
   * Solve <code>numerator/denominator == rhs</code> when numerator and denominator are both linear
   * in <code>variable</code>: <code>(a0 + a1*x)/(b0 + b1*x) == c</code> gives
   * <code>x = (b0*c - a0)/(a1 - b1*c)</code>.
   *
   * @param numerDenom the numerator and the denominator
   * @param rhs the right-hand side, free of <code>variable</code>
   * @param variable the variable to solve for
   * @return the solution, or {@link F#NIL} if a part is not linear or <code>a1 == b1*c</code>
   */
  public static @AllowNIL IExpr linearFractionSolve(IExpr[] numerDenom, IExpr rhs, IExpr variable) {
    IExpr[] numerLinear = numerDenom[0].linear(variable);
    if (numerLinear != null) {
      IExpr[] denomLinear = numerDenom[1].linear(variable);
      if (denomLinear != null) {
        IExpr temp = EvalEngine.get().evaluate(numerLinear[1].subtract(denomLinear[1].times(rhs)));
        if (!temp.isZero()) {
          return numerLinear[0].negate().plus(denomLinear[0].times(rhs)).times(temp.power(-1L));
        }
      }
    }
    return F.NIL;
  }

  /**
   * Split the {@link IAST} expression into numerator and denominator parts, by calling the
   * <code>Numerator(ast)</code> and <code>Denominator(ast)</code> functions and return the result
   * at index <code>0</code> (numerator) and index <code>1</code> (denominator).
   *
   * @param ast
   * @param together if <code>true</code> the evaluated <code>Together(ast)</code> result, will be
   *        appended at index <code>2</code> in the result array
   * @return an array with the numerator, denominator and the evaluated <code>Together(ast)</code>
   *         if requested.
   */
  public static IExpr[] numeratorDenominator(IAST ast, boolean together, EvalEngine engine) {
    if (together) {
      boolean noSimplifyMode = engine.isNoSimplifyMode();
      try {
        engine.setNoSimplifyMode(true);
        IExpr[] result = new IExpr[3];
        result[2] = together(ast, engine);
        // result[2] = engine.evaluate(F.Together(ast));
        return splitNumeratorDenominator(ast, result[2], result, engine);
      } finally {
        engine.setNoSimplifyMode(noSimplifyMode);
      }
    }

    IExpr[] result = new IExpr[2];
    return splitNumeratorDenominator(ast, ast, result, engine);
  }

  /**
   * Get the &quot;numerator form&quot; of the given function. Example: <code>Csc[x]</code> gives
   * <code>1</code>.
   *
   * @param function the function which should be transformed to &quot;denominator form&quot;
   *        determine the denominator by splitting up functions like <code>Tan[9,Cot[], Csc[],...
   *     </code>
   * @param trig
   */
  public static @AllowNIL IExpr numeratorTrigForm(IAST function, boolean trig) {
    if (trig) {
      if (function.isAST1()) {
        for (int i = 0; i < F.DENOMINATOR_NUMERATOR_SYMBOLS.size(); i++) {
          final ISymbol symbol = F.DENOMINATOR_NUMERATOR_SYMBOLS.get(i);
          if (function.head().equals(symbol)) {
            final IExpr result = F.NUMERATOR_TRIG_TRUE_EXPRS.get(i);
            if (result.isSymbol()) {
              return F.unaryAST1(result, function.arg1());
            }
            return result;
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * Create an iterative partial fraction decomposition of the expression numerator / Times( ... )
   * for the given variable. * Example: Apart(1 / ((x - 1) * (x - 2)))
   *
   * @param numerator the numerator of the fraction expression
   * @param denominatorTimes the Times( ... ) expression of the denominator of the fraction
   *        expression
   * @param variable the variable to decompose over
   * @param engine the evaluation engine
   * @return the partial fraction decomposition if possible, otherwise F.NIL
   */
  public static @AllowNIL IExpr partialFractionDecomposition(IExpr numerator, IExpr denominatorTimes,
      IExpr variable, EvalEngine engine) {
    if (!denominatorTimes.isTimes()) {
      return S.Times.of(engine, numerator, F.Power(denominatorTimes, -1));
    }

    IAST denomAST = (IAST) denominatorTimes;
    int argSize = denomAST.argSize();

    // Allocate a flat Plus buffer to collect the decomposed terms
    IASTAppendable resultPlus = F.PlusAlloc(argSize + 1);

    IExpr currentNumerator = numerator;
    IExpr currentFirst = denomAST.arg1();
    IExpr currentRest = denomAST.splice(1).oneIdentity0();

    for (int i = 1; i <= argSize; i++) {
      if (currentFirst.isFree(variable)) {
        // Factor is constant with respect to the variable, pull it into the numerator
        currentNumerator = S.Times.of(engine, currentNumerator, F.Power(currentFirst, -1));
      } else {
        IExpr v1 = S.Expand.of(engine, currentFirst);
        IExpr v2 = S.Expand.of(engine, currentRest);
        IExpr peGCD = S.PolynomialExtendedGCD.of(engine, v1, v2, variable);

        if (peGCD.isList() && peGCD.second().isList()) {
          // PolynomialExtendedGCD returns {g, {A, B}} with A*v1 + B*v2 == g. Splitting
          // n/(v1*v2) into n*B/v1 + n*A/v2 needs g to be a unit; when g still contains the
          // variable, v1 and v2 share a root and that split denotes n*g/(v1*v2) instead.
          IExpr gcd = peGCD.first();
          if (!gcd.isFree(variable) || gcd.isZero()) {
            return F.NIL;
          }
          IAST s = (IAST) peGCD.second();
          IExpr A = s.arg1();
          IExpr B = s.arg2();
          // dividing by the constant g makes the cofactors satisfy A*v1 + B*v2 == 1
          IExpr n = gcd.isOne() ? currentNumerator
              : S.Times.of(engine, currentNumerator, F.Power(gcd, -1));

          IExpr qr1 =
              S.PolynomialQuotientRemainder.ofNIL(engine, F.Expand(F.Times(B, n)), v1, variable);
          if (qr1.isList2()) {
            IExpr qr2 =
                S.PolynomialQuotientRemainder.ofNIL(engine, F.Expand(F.Times(A, n)), v2, variable);
            if (qr2.isList2()) {
              // n*B/v1 == q1 + u1/v1 and n*A/v2 == q2 + u2/v2. The quotients carry the polynomial
              // part of an improper fraction and cancel each other for a proper one, so keeping
              // them is what makes Apart(x^3/((1-Sqrt(2)*x)*(2+x))) keep its polynomial part.
              resultPlus.append(qr1.first());
              resultPlus.append(qr2.first());
              // Append the resolved partial fraction term
              resultPlus.append(S.Times.of(engine, qr1.second(), F.Power(currentFirst, -1)));
              // Carry the remaining numerator forward
              currentNumerator = qr2.second();
            } else {
              return F.NIL;
            }
          } else {
            return F.NIL;
          }
        } else {
          return F.NIL;
        }
      }

      // Advance to the next factor in the denominator
      if (!currentRest.isTimes()) {
        // Base case: we have reached the last factor.
        // Append the final term and terminate the loop.
        resultPlus.append(S.Times.of(engine, currentNumerator, F.Power(currentRest, -1)));
        break;
      } else {
        IAST restAST = (IAST) currentRest;
        currentFirst = restAST.arg1();
        currentRest = restAST.splice(1).oneIdentity0();
      }
    }

    return engine.evaluate(resultPlus);
  }

  /**
   * Returns an AST with head <code>Plus</code>, which contains the partial fraction decomposition
   * of the numerator and denominator parts.
   *
   * @param pf partial fraction generator
   * @param parts
   * @param variableList a list of variable
   * @return {@link F#NIL} if the partial fraction decomposition wasn't constructed
   */
  public static @AllowNIL IExpr partialFractionDecompositionRational(IPartialFractionGenerator pf,
      IExpr[] parts, IAST variableList) {
    try {
      IExpr exprNumerator = F.evalExpandAll(parts[0]);
      IExpr exprDenominator = F.evalExpandAll(parts[1]);
      JASConvert<BigRational> jas = new JASConvert<BigRational>(variableList, BigRational.ZERO);
      GenPolynomial<BigRational> numerator = jas.expr2JAS(exprNumerator, false);
      if (numerator == null) {
        return F.NIL;
      }
      GenPolynomial<BigRational> denominator = jas.expr2JAS(exprDenominator, false);
      if (denominator == null) {
        return F.NIL;
      }
      // get factors
      FactorAbstract<BigRational> factorAbstract =
          FactorFactory.getImplementation(BigRational.ZERO);
      SortedMap<GenPolynomial<BigRational>, Long> sfactors =
          factorsOfProduct(parts[1], jas, denominator, factorAbstract);
      if (sfactors == null) {
        sfactors = factorAbstract.baseFactors(denominator);
      } else {
        // the product of the monic factors differs from the denominator by a constant
        GenPolynomial<BigRational> product = denominator.ring.getONE();
        for (Map.Entry<GenPolynomial<BigRational>, Long> entry : sfactors.entrySet()) {
          product = product.multiply(entry.getKey().power(entry.getValue()));
        }
        numerator = numerator
            .divide(denominator.leadingBaseCoefficient().divide(product.leadingBaseCoefficient()));
      }

      List<GenPolynomial<BigRational>> D =
          new ArrayList<GenPolynomial<BigRational>>(sfactors.keySet());

      SquarefreeAbstract<BigRational> sqf = SquarefreeFactory.getImplementation(BigRational.ZERO);
      List<List<GenPolynomial<BigRational>>> Ai = sqf.basePartialFraction(numerator, sfactors);
      // returns [ [Ai0, Ai1,..., Aie_i], i=0,...,k ] with A/prod(D) =
      // A0 + sum( sum ( Aij/di^j ) ) with deg(Aij) < deg(di).

      if (Ai.size() > 0) {
        // IAST result = F.Plus();
        pf.allocPlus(Ai.size() * 2);
        pf.setJAS(jas);
        if (!Ai.get(0).get(0).isZERO()) {
          pf.addNonFractionalPart(Ai.get(0).get(0));
        }
        for (int i = 1; i < Ai.size(); i++) {
          final List<GenPolynomial<BigRational>> list = Ai.get(i);
          int j = 0;
          for (GenPolynomial<BigRational> genPolynomial : list) {
            if (!genPolynomial.isZERO()) {
              final GenPolynomial<BigRational> Di_1 = D.get(i - 1);
              pf.addSinglePartialFraction(genPolynomial, Di_1, j);
            }
            j++;
          }
        }
        return pf.getResult();
      }
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // JAS may throw JASConversionException and RuntimeExceptions
      // LOGGER.debug("Algebra.partialFractionDecompositionRational() failed", e);
    }
    return F.NIL;
  }

  /**
   * The irreducible monic factors of a denominator which is written as a product, each factor of
   * the product factored on its own: <code>(x-1)*(x-2)*...*(x-40)</code> needs no factorization of
   * the expanded polynomial of degree 40.
   *
   * @return <code>null</code> if <code>denominator</code> is no product of two polynomial factors
   *         at least
   */
  private static SortedMap<GenPolynomial<BigRational>, Long> factorsOfProduct(IExpr denominator,
      JASConvert<BigRational> jas, GenPolynomial<BigRational> expanded,
      FactorAbstract<BigRational> factorAbstract) {
    if (!denominator.isTimes()) {
      return null;
    }
    SortedMap<GenPolynomial<BigRational>, Long> result =
        new java.util.TreeMap<GenPolynomial<BigRational>, Long>();
    int polynomials = 0;
    for (IExpr factor : (IAST) denominator) {
      IExpr base = factor;
      long exponent = 1L;
      if (factor.isPower() && factor.exponent().isInteger()) {
        exponent = factor.exponent().toLongDefault(-1L);
        if (exponent < 1L) {
          return null;
        }
        base = factor.base();
      }
      GenPolynomial<BigRational> p = jas.expr2JAS(F.evalExpandAll(base), false);
      if (p == null || p.ring.nvar != expanded.ring.nvar) {
        return null;
      }
      if (p.isConstant()) {
        continue;
      }
      polynomials++;
      if (p.degree() == 1) {
        result.merge(p.monic(), exponent, Long::sum);
        continue;
      }
      for (Map.Entry<GenPolynomial<BigRational>, Long> entry : factorAbstract.baseFactors(p)
          .entrySet()) {
        if (!entry.getKey().isConstant()) {
          result.merge(entry.getKey().monic(), entry.getValue() * exponent, Long::sum);
        }
      }
    }
    return polynomials < 2 ? null : result;
  }

  /**
   * Returns an AST with head <code>Plus</code>, which contains the partial fraction decomposition
   * of the numerator and denominator parts.
   *
   * @param pf partial fraction generator
   * @param parts
   * @param variable a variable
   * @return {@link F#NIL} if the partial fraction decomposition wasn't constructed
   */
  public static IExpr partialFractionDecompositionRational(IPartialFractionGenerator pf,
      IExpr[] parts, IExpr variable) {
    return partialFractionDecompositionRational(pf, parts, F.list(variable));
  }

  /**
   * Returns an AST with head <code>Plus</code>, which contains the partial fraction decomposition
   * of the numerator and denominator parts over the Gaussian rationals.
   *
   * <p>
   * {@link #partialFractionDecompositionRational(IPartialFractionGenerator, IExpr[], IAST)} works
   * over {@link BigRational} only and {@link JASConvert} cannot represent a Gaussian integer in
   * that ring, so every fraction carrying an <code>I</code> fell through to the pairwise Bezout
   * iteration of {@link #partialFractionDecomposition(IExpr, IExpr, IExpr, EvalEngine)} - which
   * cannot express a repeated denominator factor at all. Running the same JAS algorithm over
   * <code>ComplexRing&lt;BigRational&gt;</code> decomposes those completely, which is what
   * <code>Apart(1/((1-I*x)*(1+x^2)))</code> needs: its denominator is
   * <code>-I*(x-I)*(x+I)^2</code>.
   *
   * <p>
   * Only call this after the rational decomposition declined. A real irreducible quadratic must not
   * be split into complex linear factors, because <code>Apart(1/(1+x^2))</code> stays
   * <code>1/(1+x^2)</code>.
   *
   * @param parts numerator and denominator parts
   * @param variableList a list of variable
   * @return {@link F#NIL} if the partial fraction decomposition wasn't constructed
   */
  public static @AllowNIL IExpr partialFractionDecompositionComplexRational(IExpr[] parts,
      IAST variableList) {
    try {
      IExpr exprNumerator = F.evalExpandAll(parts[0]);
      IExpr exprDenominator = F.evalExpandAll(parts[1]);
      ComplexRing<BigRational> cfac = new ComplexRing<BigRational>(BigRational.ZERO);
      JASConvert<Complex<BigRational>> jas =
          new JASConvert<Complex<BigRational>>(variableList, cfac);
      GenPolynomial<Complex<BigRational>> numerator = jas.expr2JAS(exprNumerator, false);
      if (numerator == null) {
        return F.NIL;
      }
      GenPolynomial<Complex<BigRational>> denominator = jas.expr2JAS(exprDenominator, false);
      if (denominator == null) {
        return F.NIL;
      }
      // get factors
      FactorAbstract<Complex<BigRational>> factorAbstract = FactorFactory.getImplementation(cfac);
      SortedMap<GenPolynomial<Complex<BigRational>>, Long> sfactors =
          factorAbstract.baseFactors(denominator);

      List<GenPolynomial<Complex<BigRational>>> D =
          new ArrayList<GenPolynomial<Complex<BigRational>>>(sfactors.keySet());

      SquarefreeAbstract<Complex<BigRational>> sqf =
          SquarefreeFactory.<Complex<BigRational>>getImplementation(cfac);
      List<List<GenPolynomial<Complex<BigRational>>>> Ai =
          sqf.basePartialFraction(numerator, sfactors);
      // returns [ [Ai0, Ai1,..., Aie_i], i=0,...,k ] with A/prod(D) =
      // A0 + sum( sum ( Aij/di^j ) ) with deg(Aij) < deg(di).

      if (Ai.size() > 0) {
        IASTAppendable result = F.PlusAlloc(Ai.size() * 2);
        if (!Ai.get(0).get(0).isZERO()) {
          appendPartialFraction(result, F.eval(jas.complexPoly2Expr(Ai.get(0).get(0))));
        }
        for (int i = 1; i < Ai.size(); i++) {
          final List<GenPolynomial<Complex<BigRational>>> list = Ai.get(i);
          int j = 0;
          for (GenPolynomial<Complex<BigRational>> genPolynomial : list) {
            if (!genPolynomial.isZERO()) {
              // the leading coefficient of the denominator shows up as a degree 0 factor, its
              // numerator is 0 and gets skipped here
              final GenPolynomial<Complex<BigRational>> Di_1 = D.get(i - 1);
              IExpr numeratorExpr = jas.complexPoly2Expr(genPolynomial);
              IExpr temp = (j == 0) //
                  ? F.eval(numeratorExpr)
                  : F.eval(
                      F.Times(numeratorExpr, F.Power(jas.complexPoly2Expr(Di_1), F.ZZ(j * (-1L)))));
              appendPartialFraction(result, temp);
            }
            j++;
          }
        }
        return result;
      }
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // JAS may throw JASConversionException and RuntimeExceptions
      // LOGGER.debug("Algebra.partialFractionDecompositionComplexRational() failed", e);
    }
    return F.NIL;
  }

  /**
   * Append one term of a partial fraction decomposition and mark it as decomposed, so that
   * <code>Integrate</code> doesn't run the decomposition again on its own result.
   *
   * @param result the <code>Plus(...)</code> collector
   * @param term a single term of the decomposition
   */
  private static void appendPartialFraction(IASTAppendable result, IExpr term) {
    if (term.isZERO()) {
      return;
    }
    if (term.isAST()) {
      ((IAST) term).addFlag(Flag.IS_DECOMPOSED_PARTIAL_FRACTION);
    }
    result.append(term);
  }

  /** The largest exponent of a denominator factor which is decomposed into partial fractions. */
  private static final int MAX_APART_EXPONENT = 100_000;

  /**
   * Test if the denominator has a factor in the variable whose exponent is above
   * {@link #MAX_APART_EXPONENT}. The decomposition runs through one numerator for each power
   * <code>1,2,...,n</code> of a factor <code>p^n</code>.
   */
  private static boolean hasHugePower(IExpr denominator, IExpr variable) {
    if (denominator.isTimes()) {
      return ((IAST) denominator).exists(x -> hasHugePower(x, variable));
    }
    if (denominator.isPower() && denominator.exponent().isInteger()
        && !denominator.base().isFree(variable)) {
      int exponent = denominator.exponent().toIntDefault();
      return F.isNotPresent(exponent) || Math.abs(exponent) > MAX_APART_EXPONENT;
    }
    return false;
  }

  /**
   * If possible returns an AST with head Plus, which contains the partial fraction decomposition of
   * the numerator and denominator parts.
   *
   * @param parts numerator and denominator parts
   * @param variable
   * @param engine
   * @return an AST with head Plus, which contains the partial fraction decomposition of the
   *         numerator and denominator parts. Otherwise return F.NIL
   */
  public static @AllowNIL IExpr partsApart(IExpr[] parts, IExpr variable, EvalEngine engine) {
    if (hasHugePower(parts[1], variable)) {
      return F.NIL;
    }
    IExpr temp = AlgebraUtil.partialFractionDecompositionRational(new PartialFractionGenerator(),
        parts, variable);
    if (temp.isPresent()) {
      return temp;
    }
    // the rational ring declined - for a Gaussian integer coefficient that's only because
    // JASConvert cannot represent it there, so retry over the Gaussian rationals before falling
    // back to the Bezout iteration, which cannot handle a repeated denominator factor
    temp = AlgebraUtil.partialFractionDecompositionComplexRational(parts, F.list(variable));
    if (temp.isPresent()) {
      return temp;
    }
    temp = S.Factor.of(engine, parts[1]);
    if (temp.isTimes()) {
      temp = mergeProportionalFactors((IAST) temp, variable, engine);
    }
    temp = temp.isTimes() ? ((IAST) temp).map(t -> evenPowerInVariable(t, variable, engine), 1)
        : evenPowerInVariable(temp, variable, engine);
    if (temp.isTimes()) {
      IExpr linear = linearFactorsApart(parts[0], (IAST) temp, variable, engine);
      if (linear.isPresent()) {
        return linear;
      }
      IAST[] split = ((IAST) temp).filter(t -> t.isFree(variable));
      final IExpr constant = split[0].oneIdentity1();
      if (split[1].argSize() == 1 && constant.isRational()) {
        // -(x-a)^3: the number goes into the numerator, one factor is left
        return collectPartialFractions(
            singleFactorApart(engine.evaluate(F.Times(((IRational) constant).inverse(), parts[0])),
                split[1].arg1(), variable, engine),
            variable, engine);
      }
      if (split[1].argSize() == 1 && !constant.isNumber()) {
        // b*(x-a)^2: the constant divides every term of the decomposition
        IExpr single = collectPartialFractions(
            singleFactorApart(parts[0], split[1].arg1(), variable, engine), variable, engine);
        if (single.isPlus()) {
          final IExpr inverse = F.Power(constant, F.CN1);
          return engine.evaluate(((IAST) single).map(t -> F.Times(inverse, t)));
        }
      }
      // The iterative method no longer requires a 'count' recursion tracker.
      return collectPartialFractions(splitRepeatedFactors(
          AlgebraUtil.partialFractionDecomposition(parts[0], temp, variable, engine), variable,
          engine), variable, engine);
    }
    return collectPartialFractions(singleFactorApart(parts[0], temp, variable, engine), variable,
        engine);
  }

  /**
   * An even power of a polynomial whose leading coefficient in the variable is a negative number
   * gets the other sign: <code>(a-x)^2</code> is <code>(-a+x)^2</code> for the variable
   * <code>x</code>, so that the partial fractions have the denominators <code>-a+x</code>.
   * A function like <code>Cos(x)</code> in the place of the variable keeps the sign.
   *
   * @return the factor with the other sign, or <code>factor</code>
   */
  private static IExpr evenPowerInVariable(IExpr factor, IExpr variable, EvalEngine engine) {
    if (variable.isSymbol() && factor.isPower() && factor.exponent().isInteger()
        && ((IInteger) factor.exponent()).isEven() && factor.base().isPlus()
        && factor.base().isPolynomial(variable)) {
      IExpr base = factor.base();
      IExpr leading = engine.evaluate(
          F.Coefficient(base, variable, engine.evaluate(F.Exponent(base, variable))));
      if (leading.isReal() && leading.isNegative()) {
        return F.Power(engine.evaluate(F.Distribute(F.Times(F.CN1, base))), factor.exponent());
      }
    }
    return factor;
  }

  /**
   * Factors of the denominator which are constant multiples of each other become one power of a
   * factor. With radical coefficients <code>Factor</code> may return such factors separately:
   * <code>x+y-Sqrt(10)</code> and <code>Sqrt(2)*x+Sqrt(2)*y-2*Sqrt(5)</code> differ by the factor
   * <code>Sqrt(2)</code>. The decompositions take the factors for coprime and divide by zero for
   * them.
   *
   * @param denominator the factored denominator
   * @return the denominator with merged factors, or <code>denominator</code> if no two factors are
   *         proportional
   */
  private static IExpr mergeProportionalFactors(IAST denominator, IExpr variable,
      EvalEngine engine) {
    java.util.List<IExpr> bases = new java.util.ArrayList<IExpr>();
    java.util.List<IExpr> exponents = new java.util.ArrayList<IExpr>();
    IASTAppendable constants = F.TimesAlloc(denominator.argSize());
    for (IExpr factor : denominator) {
      IExpr base = factor.isPower() ? factor.base() : factor;
      IExpr exponent = factor.isPower() ? factor.exponent() : F.C1;
      if (factor.isFree(variable) || !exponent.isInteger() || !base.isPolynomial(variable)) {
        constants.append(factor);
        continue;
      }
      bases.add(base);
      exponents.add(exponent);
    }
    boolean merged = false;
    for (int i = 0; i < bases.size(); i++) {
      for (int j = i + 1; j < bases.size(); j++) {
        IExpr ratio = proportionalityFactor(bases.get(j), bases.get(i), variable, engine);
        if (ratio.isPresent()) {
          // bases[j] == ratio*bases[i]
          constants.append(F.Power(ratio, exponents.get(j)));
          exponents.set(i, engine.evaluate(F.Plus(exponents.get(i), exponents.get(j))));
          bases.remove(j);
          exponents.remove(j);
          j--;
          merged = true;
        }
      }
    }
    if (!merged) {
      return denominator;
    }
    for (int i = 0; i < bases.size(); i++) {
      constants.append(F.Power(bases.get(i), exponents.get(i)));
    }
    return engine.evaluate(constants);
  }

  /**
   * The constant <code>c</code> with <code>p == c*q</code> for two polynomials of the same degree in
   * the variable.
   *
   * @return {@link F#NIL} if the polynomials are not proportional
   */
  private static @AllowNIL IExpr proportionalityFactor(IExpr p, IExpr q, IExpr variable,
      EvalEngine engine) {
    IExpr pCoefficients = engine.evaluate(F.CoefficientList(p, variable));
    IExpr qCoefficients = engine.evaluate(F.CoefficientList(q, variable));
    if (!pCoefficients.isList() || !qCoefficients.isList()
        || pCoefficients.argSize() != qCoefficients.argSize() || pCoefficients.argSize() < 2) {
      return F.NIL;
    }
    IExpr pLeading = pCoefficients.last();
    IExpr qLeading = qCoefficients.last();
    if (pLeading.isZero() || qLeading.isZero()) {
      return F.NIL;
    }
    for (int k = 1; k < pCoefficients.size(); k++) {
      // q_lc*p_k - p_lc*q_k == 0 for every coefficient
      IExpr difference = engine.evaluate(F.Expand(F.Subtract(
          F.Times(qLeading, pCoefficients.getAt(k)), F.Times(pLeading, qCoefficients.getAt(k)))));
      if (!difference.isZero() && !S.PossibleZeroQ.ofQ(engine, difference)) {
        return F.NIL;
      }
    }
    return engine.evaluate(F.Together(F.Divide(pLeading, qLeading)));
  }

  /** The highest multiplicity of a linear factor which {@link #linearFactorsApart} takes. */
  private static final int MAX_LINEAR_FACTOR_MULTIPLICITY = 8;

  /**
   * The partial fractions of <code>numerator/denominator</code> when the denominator is a product
   * of powers of factors linear in the variable, from the Laurent expansions at their roots.
   *
   * <p>
   * For a factor <code>L == a + b*x</code> of multiplicity <code>k</code> with the root
   * <code>r == -a/b</code>, <code>g == numerator*L^k/denominator</code> has no pole at
   * <code>r</code>, and the coefficient of <code>1/L^j</code> is
   * <code>D(g, {x, k-j})(r)/((k-j)!*b^(k-j))</code>. With symbolic coefficients this is a few
   * derivatives where the iteration over the factors divides polynomials again and again:
   * <code>1/((a+b*x)^3*(c+d*x)^3*(e+f*x)^3)</code> took more than a minute.
   *
   * @return {@link F#NIL} if a factor is not linear or a power of one, or the fraction is not
   *         proper
   */
  private static @AllowNIL IExpr linearFactorsApart(IExpr numerator, IAST denominator, IExpr variable,
      EvalEngine engine) {
    if (!numerator.isPolynomial(variable)) {
      return F.NIL;
    }
    IASTAppendable constants = F.TimesAlloc(2);
    java.util.List<IExpr> bases = new java.util.ArrayList<IExpr>();
    java.util.List<Integer> multiplicities = new java.util.ArrayList<Integer>();
    int degree = 0;
    for (IExpr factor : denominator) {
      if (factor.isFree(variable)) {
        constants.append(factor);
        continue;
      }
      IExpr base = factor;
      int k = 1;
      if (factor.isPower()) {
        base = factor.base();
        k = factor.exponent().toIntDefault();
        if (k < 1 || k > MAX_LINEAR_FACTOR_MULTIPLICITY) {
          return F.NIL;
        }
      }
      if (!base.isPolynomial(variable)
          || engine.evaluate(F.Exponent(base, variable)).toIntDefault() != 1) {
        return F.NIL;
      }
      bases.add(base);
      multiplicities.add(k);
      degree += k;
    }
    if (bases.size() < 2) {
      return F.NIL;
    }
    int numeratorDegree = numerator.isFree(variable) ? 0
        : engine.evaluate(F.Exponent(numerator, variable)).toIntDefault(-1);
    if (numeratorDegree < 0 || numeratorDegree >= degree) {
      return F.NIL;
    }
    IExpr constant = engine.evaluate(constants.oneIdentity1());
    IASTAppendable result = F.PlusAlloc(degree);
    for (int i = 0; i < bases.size(); i++) {
      IExpr base = bases.get(i);
      int k = multiplicities.get(i);
      IExpr b = engine.evaluate(F.Coefficient(base, variable, F.C1));
      IExpr root = engine.evaluate(F.Negate(F.Divide(F.Coefficient(base, variable, F.C0), b)));
      // g = numerator / (constant * the other factors)
      IASTAppendable others = F.TimesAlloc(bases.size());
      others.append(constant);
      for (int j = 0; j < bases.size(); j++) {
        if (j != i) {
          others.append(F.Power(bases.get(j), F.ZZ(multiplicities.get(j))));
        }
      }
      IExpr g = engine.evaluate(F.Divide(numerator, others));
      IExpr derivative = g;
      IExpr factorial = F.C1;
      for (int m = 0; m < k; m++) {
        if (m > 0) {
          derivative = engine.evaluate(F.D(derivative, variable));
          factorial = engine.evaluate(F.Times(factorial, F.ZZ(m)));
        }
        IExpr atRoot = engine.evaluate(F.subst(derivative, variable, root));
        IExpr coefficient = engine.evaluate(F.Divide(atRoot, F.Times(factorial, F.Power(b, m))));
        if (!coefficient.isZero()) {
          // the coefficient of 1/base^(k-m)
          IExpr fraction = F.Times(coefficient, F.Power(base, F.ZZ(m - k)));
          appendPartialFraction(result, engine.evaluate(fraction));
        }
      }
    }
    return collectPartialFractions(engine.evaluate(result.oneIdentity0()), variable, engine);
  }

  /**
   * Combine the terms of a partial fraction decomposition with the same part in the variable and
   * factor their coefficients: <code>(-b/(a^2*c^2)-2*d/(a*c^3))/x</code> is
   * <code>(-b*c-2*a*d)/(a^2*c^3*x)</code> and
   * <code>b^4/((a^2*b^2*c^2-2*a^3*b*c*d+a^4*d^2)*(a+b*x))</code> is
   * <code>b^4/(a^2*(b*c-a*d)^2*(a+b*x))</code>. The quotients of the iterative decomposition, which
   * cancel each other for a proper fraction, are dropped.
   */
  private static IExpr collectPartialFractions(IExpr decomposition, IExpr variable,
      EvalEngine engine) {
    if (!decomposition.isPlus()) {
      return decomposition;
    }
    Map<IExpr, IASTAppendable> coefficients = new LinkedHashMap<IExpr, IASTAppendable>();
    for (IExpr term : (IAST) decomposition) {
      IExpr[] split = term.splitFreeFactors(variable);
      coefficients.computeIfAbsent(split[1], k -> F.PlusAlloc(4)).append(split[0]);
    }
    IASTAppendable result = F.PlusAlloc(coefficients.size());
    for (Map.Entry<IExpr, IASTAppendable> entry : coefficients.entrySet()) {
      IExpr coefficient = partialFractionCoefficient(entry.getValue(), engine);
      if (!coefficient.isZero()) {
        result.append(F.Times(coefficient, entry.getKey()));
      }
    }
    return engine.evaluate(result.oneIdentity0());
  }

  /**
   * The sum of the coefficients of one partial fraction. A rational function of its symbols is
   * factored. A sum of numbers like <code>Sqrt(2)</code> is reduced to one algebraic number. Any
   * other sum, or one which is too large to factor, is only brought over a common denominator,
   * which recognizes coefficients cancelling to <code>0</code>.
   */
  private static IExpr partialFractionCoefficient(IAST coefficients, EvalEngine engine) {
    IExpr sum = engine.evaluate(coefficients.oneIdentity0());
    if (sum.isNumber() || sum.isSymbol()) {
      return sum;
    }
    if (sum.leafCount() <= Config.MAX_FACTOR_LEAFCOUNT && isRationalFunctionOfSymbols(sum)) {
      IExpr factored = S.Factor.of(engine, sum);
      return evenPowerSigns(reducedFraction(factored, engine).orElse(factored), engine);
    }
    if (coefficients.argSize() == 1) {
      return sum;
    }
    IExpr together = engine.evaluate(togetherExpr(sum, engine));
    if (together.isNumericFunction() && together.leafCount() <= Config.MAX_FACTOR_LEAFCOUNT) {
      IExpr reduced = engine.evalQuiet(F.RootReduce(together));
      if (reduced.isNumericFunction() && reduced.leafCount() < together.leafCount()) {
        return reduced;
      }
    }
    return together;
  }

  /**
   * The evaluator writes an even power of a sum with one sign, <code>(-b*c+a*d)^2</code> is
   * <code>(b*c-a*d)^2</code>. An odd power of a sum in the denominator gets the same sign, so that
   * one result does not show <code>(-b*c+a*d)^9</code> next to <code>(b*c-a*d)^10</code>.
   */
  private static IExpr evenPowerSigns(IExpr coefficient, EvalEngine engine) {
    if (!coefficient.isTimes() && !coefficient.isPower()) {
      return coefficient;
    }
    IAST factors = coefficient.isTimes() ? (IAST) coefficient : F.Times(coefficient);
    IASTAppendable result = F.TimesAlloc(factors.argSize() + 1);
    boolean changed = false;
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.base().isPlus() && factor.exponent().isInteger()
          && factor.exponent().isNegative() && factor.exponent().isOdd()) {
        IExpr square = engine.evaluate(F.Power(factor.base(), F.C2));
        if (square.isPower() && square.base().isPlus() && !square.base().equals(factor.base())
            && engine.evaluate(F.Expand(F.Plus(square.base(), factor.base()))).isZero()) {
          result.append(F.CN1);
          result.append(F.Power(square.base(), factor.exponent()));
          changed = true;
          continue;
        }
      }
      result.append(factor);
    }
    return changed ? engine.evaluate(result) : coefficient;
  }

  /**
   * Test if <code>expr</code> is built from variables and rational numbers with
   * <code>Plus, Times</code> and integer powers only, so that <code>Factor</code> can normalize it.
   */
  private static boolean isRationalFunctionOfSymbols(IExpr expr) {
    return expr.isRationalFunctionShape(x -> x.isRational() || x.isSymbol() && x.isVariable());
  }

  /**
   * The iterative decomposition gives one term <code>p(x)/d^k</code> for a repeated factor of the
   * denominator. Each such term is written in the powers of <code>d</code>:
   * <code>(c0+c1*x)/x^2</code> is <code>c0/x^2+c1/x</code>.
   */
  private static @AllowNIL IExpr splitRepeatedFactors(IExpr decomposition, IExpr variable,
      EvalEngine engine) {
    if (!decomposition.isPlus()) {
      return decomposition;
    }
    IAST terms = (IAST) decomposition;
    IASTAppendable result = F.PlusAlloc(terms.argSize() + 8);
    boolean changed = false;
    for (int i = 1; i <= terms.argSize(); i++) {
      IExpr term = terms.get(i);
      IExpr split = F.NIL;
      Optional<IExpr[]> fraction = fractionalParts(term, false);
      if (fraction.isPresent()) {
        IExpr numerator = fraction.get()[0];
        IExpr denominator = fraction.get()[1];
        if (denominator.isTimes()) {
          // the factors without the variable belong to the coefficients
          IExpr[] factors = denominator.splitFreeFactors(variable);
          numerator = engine.evaluate(F.Divide(numerator, factors[0]));
          denominator = factors[1];
        }
        if (denominator.isPower() && !denominator.isFree(variable)) {
          split = singleFactorApart(numerator, denominator, variable, engine);
        }
      }
      if (split.isPresent()) {
        changed = true;
        result.append(split);
      } else {
        result.append(term);
      }
    }
    if (!changed) {
      return decomposition;
    }
    IExpr sum = engine.evaluate(result);
    if (sum.isPlus()) {
      // the polynomial parts of the single terms: their constants are combined
      IASTAppendable free = F.PlusAlloc(sum.argSize());
      IASTAppendable rest = F.PlusAlloc(sum.argSize());
      ((IAST) sum).forEach(t -> (t.isFree(variable) ? free : rest).append(t));
      if (free.argSize() > 1) {
        rest.append(engine.evaluate(togetherExpr(free, engine)));
        return engine.evaluate(rest);
      }
    }
    return sum;
  }

  /**
   * The partial fractions of <code>numerator/d^k</code> for a denominator which is one factor
   * <code>d</code> or a power of it, with coefficients which are symbols: <code>x^2/(a+b*x)</code>
   * is <code>-a/b^2+x/b+a^2/(b^2*(a+b*x))</code>. The numerator is divided by <code>d</code> again
   * and again; the remainders are the numerators of <code>1/d^k, 1/d^(k-1), ...</code> and the last
   * quotient is the polynomial part.
   *
   * @return {@link F#NIL} if the fraction is one such term already
   */
  private static @AllowNIL IExpr singleFactorApart(IExpr numerator, IExpr denominator, IExpr variable,
      EvalEngine engine) {
    IExpr d = denominator;
    int k = 1;
    if (denominator.isPower() && denominator.exponent().isInteger()
        && denominator.exponent().isPositive()) {
      d = denominator.base();
      k = denominator.exponent().toIntDefault();
    }
    IExpr quotient = F.evalExpandAll(numerator, engine);
    if (k < 1 || k > 64 || d.isFree(variable) || !d.isPolynomial(variable)
        || !quotient.isPolynomial(variable)) {
      return F.NIL;
    }
    final IExpr divisor = F.evalExpandAll(d, engine);
    IASTAppendable result = F.PlusAlloc(k + 1);
    for (int j = k; j >= 1 && !quotient.isZero(); j--) {
      IExpr division = engine.evalQuiet(F.PolynomialQuotientRemainder(quotient, divisor, variable));
      if (!division.isList2()) {
        return F.NIL;
      }
      IExpr remainder = division.second();
      quotient = division.first();
      if (!remainder.isZero()) {
        result.append(F.Times(remainder, F.Power(d, F.ZZ(-j))));
      }
    }
    if (quotient.isZero() && result.argSize() <= 1) {
      // one term: the fraction as it was given
      return F.NIL;
    }
    result.append(quotient);
    IExpr sum = engine.evaluate(result);
    return sum.isIndeterminate() || !sum.isSpecialsFree() ? F.NIL : sum;
  }

  public static @AllowNIL IExpr polynomialTaylorSeries(IExpr[] parts, IExpr x, IExpr x0, int n,
      int expDenominator) {
    try {
      // the JAS conversion multiplies the factors of a product itself; Expand of a product like
      // (1-x)*(1-x^2)*...*(1-x^40) is much slower
      UnivPowerSeries<BigRational> quotient = null;
      try {
        quotient = AlgebraUtil.quotientPS(parts[0], parts[1], x);
      } catch (JASConversionException | ArithmeticException e) {
        // the unexpanded form isn't convertible: try the expanded one
      }
      final UnivPowerSeries<BigRational> ps = quotient != null ? quotient
          : AlgebraUtil.quotientPS(F.evalExpandAll(parts[0]), F.evalExpandAll(parts[1]), x);
      if (ps != null && !ps.isZERO()) {
        ASTSeriesData seriesData = new ASTSeriesData(x, x0, 0, n + expDenominator, expDenominator);
        // reversed order seems to be a bit faster
        for (int i = n; i >= 0; i--) {
          BigRational coefficient = ps.coefficient(i);
          // an integer as IInteger: the coefficients are compared structurally
          seriesData.setCoeff(i,
              F.fraction(coefficient.numerator(), coefficient.denominator()).normalize());
        }
        return seriesData;
      }
    } catch (RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      // JAS may throw JASConversionException and RuntimeExceptions
      // LOGGER.debug("Algebra.polynomialTaylorSeries() failed", e);
    }
    return F.NIL;
  }

  public static UnivPowerSeries<BigRational> quotientPS(IExpr exprNumerator, IExpr exprDenominator,
      IExpr x) {
    JASConvert<BigRational> jas = new JASConvert<BigRational>(x.makeList(), BigRational.ZERO);
    GenPolynomial<BigRational> numerator = jas.expr2JAS(exprNumerator, false);
    if (numerator == null) {
      return null;
    }
    final UnivPowerSeries<BigRational> ps;
    BigRational cfac = BigRational.ONE;
    UnivPowerSeriesRing<BigRational> fac = new UnivPowerSeriesRing<BigRational>(cfac);
    // the series of a polynomial at 0 are its coefficients; the Taylor expansion would divide by
    // factorials in a long, which overflows from the degree 21 on
    if (exprNumerator.isOne()) {
      GenPolynomial<BigRational> denominator = jas.expr2JAS(exprDenominator, false);
      if (denominator == null) {
        return null;
      }
      ps = fac.fromPolynomial(denominator).inverse();
    } else {
      if (exprDenominator.isOne()) {
        ps = fac.fromPolynomial(numerator);
      } else {
        GenPolynomial<BigRational> denominator = jas.expr2JAS(exprDenominator, false);
        if (denominator == null) {
          return null;
        }
        ps = fac.fromPolynomial(numerator).divide(fac.fromPolynomial(denominator));
      }
    }
    return ps;
  }

  /**
   * The GCD of rationalized coefficients is found with the tolerance of a machine number. For
   * coefficients of a higher precision it is only a common divisor, if every quotient is an integer
   * at that precision. Otherwise the same extraction finds another number in the quotients again
   * and again.
   */
  private static boolean isCommonDivisor(IExpr rationalGcd, IAST coefficients, EvalEngine engine) {
    long precision = coefficients.determinePrecision(false);
    if (precision <= ParserConfig.MACHINE_PRECISION || !rationalGcd.isNumber()
        || rationalGcd.isZero()) {
      return true;
    }
    double tolerance = Math.pow(10.0, -Math.min(precision - 4, 300));
    for (int i = 1; i < coefficients.size(); i++) {
      IExpr quotient = engine.evaluate(F.Divide(coefficients.get(i), rationalGcd));
      if (!quotient.isNumber() || quotient.isZero()) {
        continue;
      }
      IExpr distance =
          engine.evaluate(F.Abs(F.Divide(F.Subtract(quotient, F.Round(quotient)), quotient)));
      if (!(distance.evalf() <= tolerance)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The greatest common divisor of complex numbers is only determined up to a factor <code>1</code>,
   * <code>-1</code>, <code>I</code> or <code>-I</code>. This is the one which divides the most
   * coefficients with a real, if possible positive, quotient: <code>c*x-c*y</code> is
   * <code>c*(x-y)</code> and not <code>(I*c)*(-I*x+I*y)</code>, where terms which cancel wouldn't be
   * recognized.
   */
  private static INumber associateWithRealQuotients(IComplex gcd, IAST coefficients) {
    INumber best = gcd;
    int bestScore = -1;
    IExpr associate = gcd;
    for (int k = 0; k < 4; k++) {
      int score = 0;
      for (int i = 1; i < coefficients.size(); i++) {
        final IExpr quotient = coefficients.get(i).divide(associate);
        if (quotient.isReal()) {
          score += quotient.isPositive() ? 2 : 1;
        }
      }
      if (score > bestScore
          || (score == bestScore && best.re().isNegative() && !associate.re().isNegative())) {
        best = (INumber) associate;
        bestScore = score;
      }
      associate = associate.times(F.CI);
    }
    return best;
  }

  public static IExpr reduceFactorConstant(IExpr p, EvalEngine engine) {

    if (!engine.isNumericMode() && p.isPlus() && !engine.isTogetherMode()) {
      IAST plusAST = (IAST) p;
      // ((reduceConstantTerm /@ (List @@ plusAST)) // Transpose)[[1]]
      IExpr terms = engine.evaluate(
          F.Map(F.Function(F.unaryAST1(reduceConstantTerm, F.Slot1)), F.Apply(S.List, plusAST)));
      if (!terms.isList()) {
        // evaluating plusAST collapsed it to a non-list (for example the terms cancelled to 0),
        // so there is no matrix of {constant, term} pairs to transpose
        return p;
      }
      IExpr cTerms = S.Transpose.of(engine, terms).first();
      if (cTerms.isList()) {
        // GCD @@ cTerms
        IExpr c = S.Apply.of(engine, S.GCD, cTerms);
        if (((IAST) cTerms).forAll(x -> x.isNegative())) {
          // a sum with a positive term keeps its signs: 2*(-1+x) and not -2*(1-x)
          c = c.negate();
        }
        IExpr gcd;
        if (!c.isFree(IExpr::isInexactNumber, false)) {
          gcd = AbstractFractionSym.rationalize(c, false);
          // gcd = engine.evaluate(F.Rationalize(c));
          if (!isCommonDivisor(engine.evaluate(gcd), (IAST) cTerms, engine)) {
            return p;
          }
          gcd = engine.evalN(gcd);
        } else {
          gcd = engine.evaluate(c);
        }
        if (gcd.isFree(S.GCD)) {
          if (!gcd.isNumber() || ((INumber) gcd).isFuzzyZero()) {
            // the GCD of rationalized inexact coefficients can collapse, to zero or to a rounding
            // error: dividing by it gave Indeterminate for Together(q^2-0.9978377499999949)
            return p;
          }
          if (gcd.isComplex()) {
            gcd = associateWithRealQuotients((IComplex) gcd, (IAST) cTerms);
          }
          return F.Times(gcd, S.Distribute.of(engine, F.Divide(plusAST, gcd)));
        }
      }
    }

    return p;
  }

  /**
   * Expand the given <code>ast</code> expression.
   *
   * @param ast
   * @param distributePlus
   * @return {@link F#NIL} if the expression couldn't be expanded.
   */
  // public static IExpr expandAll(final IAST ast, Predicate<IExpr> patt, boolean
  // expandNegativePowers,
  // boolean distributePlus, boolean factorTerms, EvalEngine engine) {
  // if (patt != null && ast.isFree(patt, true)) {
  // return F.NIL;
  // }
  // IAST localAST = ast;
  // IAST tempAST = F.NIL;
  // if (localAST.hasNoFlag(Flag.IS_SORTED)) {
  // tempAST = engine.evalFlatOrderlessAttrsRecursive(localAST);
  // if (tempAST.isPresent()) {
  // localAST = tempAST;
  // }
  // }
  // if (localAST.isAllExpanded() && expandNegativePowers && !distributePlus) {
  // if (localAST != ast) {
  // return localAST;
  // }
  // return F.NIL;
  // }
  // IASTAppendable[] result = new IASTAppendable[1];
  // result[0] = F.NIL;
  // IExpr temp = F.NIL;
  //
  // int localASTSize = localAST.size();
  // IExpr head = localAST.head();
  // if (head.isAST()) {
  // temp =
  // expandAll((IAST) head, patt, expandNegativePowers, distributePlus, factorTerms, engine);
  // temp.ifPresent(x -> result[0] = F.ast(x, localASTSize));
  // }
  // final IAST localASTFinal = localAST;
  // localAST.forEach((x, i) -> {
  // if (x.isAST()) {
  // IExpr t =
  // expandAll((IAST) x, patt, expandNegativePowers, distributePlus, factorTerms, engine);
  // if (t.isPresent()) {
  // if (result[0].isNIL()) {
  // int size = localASTFinal.size() + 4; // 4 -> empirically determined value in JUnit tests
  // if (t.isAST()) {
  // size += ((IAST) t).size();
  // }
  // result[0] = F.ast(head, size);
  // result[0].appendArgs(localASTFinal, i);
  // }
  // Algebra.appendPlus(result[0], t);
  // return;
  // }
  // }
  // result[0].ifAppendable(r -> r.append(x));
  // });
  //
  // if (result[0].isNIL()) {
  // temp = expand(localAST, patt, expandNegativePowers, distributePlus, true, factorTerms);
  // if (temp.isPresent()) {
  // setAllExpanded(temp, expandNegativePowers, distributePlus);
  // return temp;
  // } else {
  // if (localAST != ast) {
  // setAllExpanded(localAST, expandNegativePowers, distributePlus);
  // return localAST;
  // }
  // }
  // setAllExpanded(ast, expandNegativePowers, distributePlus);
  // return F.NIL;
  // }
  // temp = expand(result[0], patt, expandNegativePowers, distributePlus, true, factorTerms);
  // if (temp.isPresent()) {
  // return setAllExpanded(temp, expandNegativePowers, distributePlus);
  // }
  // return setAllExpanded(result[0], expandNegativePowers, distributePlus);
  // }

  public static IExpr setAllExpanded(IExpr expr, boolean expandNegativePowers,
      boolean distributePlus) {
    if (expr != null && expandNegativePowers && !distributePlus && expr.isAST()) {
      ((IAST) expr).addFlag(Flag.IS_ALL_EXPANDED);
    }
    return expr;
  }

  /**
   * Split <code>rewrittenAST</code> into numerator and denominator.
   * 
   * @param originalAST the original {@link IAST} expression
   * @param rewrittenAST the rewritten AST (for example by {@link S#Together}
   * @param result the allocated result array
   * @param engine the evaluation engine
   * 
   * @return the <code>result</code> array of expressions <code>[numerator, denominator]</code>.
   */
  private static IExpr[] splitNumeratorDenominator(final IAST originalAST, final IExpr rewrittenAST,
      IExpr[] result, EvalEngine engine) {
    result[1] = engine.evaluate(F.Denominator(rewrittenAST));
    if (!result[1].isOne()) {
      result[0] = engine.evaluate(F.Numerator(rewrittenAST));
    } else {
      result[0] = originalAST;
    }
    return result;
  }

  private static void splitTimesArg1(IExpr expr, HashMap<IExpr, IInteger> map) {
    if (expr.isTimes()) {
      IAST timesAST = (IAST) expr;
      for (int i = 1; i < timesAST.size(); i++) {
        final IExpr arg = timesAST.get(i);
        if (arg.isPowerInteger()) {
          if (!arg.base().isNumber()) {
            map.put(arg.base(), (IInteger) arg.exponent());
          }
        } else {
          if (!arg.isNumber()) {
            map.put(arg, F.C1);
          }
        }
      }
    } else if (expr.isPowerInteger()) {
      if (!expr.base().isNumber()) {
        map.put(expr.base(), (IInteger) expr.exponent());
      }
    } else {
      if (!expr.isNumber()) {
        map.put(expr, F.C1);
      }
    }
  }

  private static boolean splitTimesRest(IExpr expr, HashMap<IExpr, IInteger> map) {
    if (map.size() > 0) {
      if (expr.isTimes()) {
        IAST timesAST = (IAST) expr;
        Iterator<Entry<IExpr, IInteger>> iter = map.entrySet().iterator();
        // for (Map.Entry<IExpr, IInteger> entry : map.entrySet()) {
        while (iter.hasNext()) {
          Map.Entry<IExpr, IInteger> entry = iter.next();
          final IExpr key = entry.getKey();
          boolean foundValue = false;
          for (int i = 1; i < timesAST.size(); i++) {
            final IExpr arg = timesAST.get(i);
            if (arg.isPowerInteger()) {
              if (arg.base().equals(key)) {
                IInteger value = entry.getValue();
                IInteger exponent = (IInteger) arg.exponent();
                if (value.equals(exponent.negate())) {
                  return false;
                }
                if (exponent.isNegative()) {
                  if (value.isLT(exponent)) {
                    entry.setValue(exponent);
                  }
                } else {
                  if (value.isGT(exponent)) {
                    entry.setValue(exponent);
                  }
                }
                foundValue = true;
                break;
              }
            } else {
              if (arg.equals(key)) {
                IInteger value = entry.getValue();
                if (value.isMinusOne()) {
                  return false;
                }
                if (value.isGT(F.C1)) {
                  entry.setValue(F.C1);
                }
                foundValue = true;
                break;
              }
            }
          }
          if (!foundValue) {
            iter.remove();
            if (map.size() == 0) {
              return false;
            }
          }
        }
      } else {
        Iterator<Entry<IExpr, IInteger>> iter = map.entrySet().iterator();
        // for (Map.Entry<IExpr, IInteger> entry : map.entrySet()) {
        while (iter.hasNext()) {
          Map.Entry<IExpr, IInteger> entry = iter.next();
          final IExpr key = entry.getKey();
          if (expr.isPowerInteger()) {
            if (!expr.base().equals(key)) {
              iter.remove();
              if (map.size() == 0) {
                return false;
              }
            } else {
              IInteger value = entry.getValue();
              IInteger exponent = (IInteger) expr.exponent();
              if (value.equals(exponent.negate())) {
                return false;
              }
              if (exponent.isNegative()) {
                if (value.isLT(exponent)) {
                  entry.setValue(exponent);
                }
              } else {
                if (value.isGT(exponent)) {
                  entry.setValue(exponent);
                }
              }
            }
          } else {
            if (!expr.equals(key)) {
              iter.remove();
              if (map.size() == 0) {
                return false;
              }
            } else {
              IInteger value = entry.getValue();
              if (value.isMinusOne()) {
                return false;
              }
              if (value.isGT(F.C1)) {
                entry.setValue(F.C1);
              }
            }
          }
        }
      }
    }
    return map.size() != 0;
  }

  /** The time limit of a square-free factorization over the Gaussian rationals in milliseconds. */
  private static final long GAUSSIAN_SQUARE_FREE_MILLIS = 2000;

  /**
   * Square-free factorization of a sum with complex numbers as coefficients. Only greatest common
   * divisors are computed, the polynomial isn't factored. A polynomial without a multiple factor
   * stays as it is.
   */
  private static boolean squareFreeGaussianLeaf(IAST plus, long multiplier, VariablesSet eVar,
      Map<IExpr, Long> factorMap, boolean[] anyPolynomial, EvalEngine engine) {
    ComplexRing<BigRational> cfac = new ComplexRing<BigRational>(BigRational.ZERO);
    JASConvert<Complex<BigRational>> jas =
        new JASConvert<Complex<BigRational>>(eVar.getVarList(), cfac, TermOrderByName.INVLEX);
    GenPolynomial<Complex<BigRational>> poly;
    try {
      poly = jas.expr2JAS(plus, false);
    } catch (JASConversionException e) {
      poly = null;
    }
    if (poly == null || poly.length() <= 1) {
      addSquareFreeFactor(factorMap, plus, multiplier);
      return true;
    }
    final GenPolynomial<Complex<BigRational>> polynomial = poly;
    final Map<IExpr, Long> factors = new LinkedHashMap<IExpr, Long>();
    IExpr constant = isSquareFreeModular(polynomial) ? F.NIL
        : TimeLimits.callOrNil(engine, () -> {
          SortedMap<GenPolynomial<Complex<BigRational>>, Long> map =
              SquarefreeFactory.<Complex<BigRational>>getImplementation(cfac)
                  .squarefreeFactors(polynomial);
          if (map.values().stream().allMatch(k -> k == 1L)) {
            return F.NIL;
          }
          Complex<BigRational> lc = polynomial.leadingBaseCoefficient();
          for (Map.Entry<GenPolynomial<Complex<BigRational>>, Long> entry : map.entrySet()) {
            GenPolynomial<Complex<BigRational>> factor = entry.getKey();
            if (factor.isConstant()) {
              continue;
            }
            factor = primitiveGaussian(factor);
            lc = lc.divide(factor.leadingBaseCoefficient().power(entry.getValue()));
            factors.merge(engine.evaluate(jas.complexPoly2Expr(factor)), entry.getValue(),
                Long::sum);
          }
          return toNumber(lc);
        }, GAUSSIAN_SQUARE_FREE_MILLIS);
    if (constant.isNIL()) {
      anyPolynomial[0] = true;
      addSquareFreeFactor(factorMap, plus, multiplier);
      return true;
    }
    anyPolynomial[0] = true;
    if (!constant.isOne()) {
      addSquareFreeFactor(factorMap, constant, multiplier);
    }
    for (Map.Entry<IExpr, Long> entry : factors.entrySet()) {
      addSquareFreeFactor(factorMap, entry.getKey(), entry.getValue() * multiplier);
    }
    return true;
  }

  /**
   * The multiple of a polynomial with coprime Gaussian integers as coefficients whose leading
   * coefficient has a positive real part and a non-negative imaginary part.
   */
  private static GenPolynomial<Complex<BigRational>> primitiveGaussian(
      GenPolynomial<Complex<BigRational>> poly) {
    java.math.BigInteger lcm = java.math.BigInteger.ONE;
    for (Complex<BigRational> c : poly.getMap().values()) {
      for (BigRational part : new BigRational[] {c.getRe(), c.getIm()}) {
        java.math.BigInteger d = part.denominator();
        lcm = lcm.divide(lcm.gcd(d)).multiply(d);
      }
    }
    GenPolynomial<Complex<BigRational>> result = poly.multiply(
        new Complex<BigRational>((ComplexRing<BigRational>) poly.ring.coFac, new BigRational(lcm)));
    IExpr gcd = F.C0;
    for (Complex<BigRational> c : result.getMap().values()) {
      IExpr number = toNumber(c);
      gcd = gcd.isZero() ? number : EvalEngine.get().evaluate(F.GCD(gcd, number));
    }
    if (gcd.isNumber() && !gcd.isZero()) {
      INumber number = (INumber) gcd;
      result = result.divide(new Complex<BigRational>((ComplexRing<BigRational>) poly.ring.coFac,
          toBigRational(number.re()), toBigRational(number.im())));
    }
    Complex<BigRational> lc = result.leadingBaseCoefficient();
    Complex<BigRational> i = ((ComplexRing<BigRational>) poly.ring.coFac).getIMAG();
    for (int k = 0; k < 3 && (lc.getRe().signum() <= 0 || lc.getIm().signum() < 0); k++) {
      result = result.multiply(i);
      lc = result.leadingBaseCoefficient();
    }
    return result;
  }

  private static BigRational toBigRational(IReal number) {
    IRational rational = (IRational) number;
    return new BigRational(new edu.jas.arith.BigInteger(rational.toBigNumerator()),
        new edu.jas.arith.BigInteger(rational.toBigDenominator()));
  }

  private static INumber toNumber(Complex<BigRational> c) {
    return F.CC(F.fraction(c.getRe().numerator(), c.getRe().denominator()),
        F.fraction(c.getIm().numerator(), c.getIm().denominator())).normalize();
  }

  /** A prime number with a square root of <code>-1</code>, <code>2^31-19</code>. */
  private static final long GAUSSIAN_PRIME = 2147483629L;

  /**
   * A proof that a polynomial over the Gaussian rationals has no multiple factor: for each variable
   * the image modulo a prime number with numbers in place of the other variables has the same
   * degree and no common factor with its derivative.
   *
   * @return <code>false</code> if this isn't shown
   */
  private static boolean isSquareFreeModular(GenPolynomial<Complex<BigRational>> poly) {
    final long p = GAUSSIAN_PRIME;
    final java.math.BigInteger prime = java.math.BigInteger.valueOf(p);
    final long imaginaryUnit = sqrtOfMinusOne(p);
    final int n = poly.ring.nvar;
    long[] values = new long[n];
    for (int i = 0; i < n; i++) {
      values[i] = (1_000_003L * (i + 3) + 17L * i * i) % p;
    }
    for (int v = 0; v < n; v++) {
      long degree = poly.degree(v);
      if (degree == 0) {
        continue;
      }
      if (degree > Config.MAX_POLYNOMIAL_DEGREE || degree >= p) {
        return false;
      }
      long[] image = new long[(int) degree + 1];
      for (Map.Entry<ExpVector, Complex<BigRational>> term : poly.getMap().entrySet()) {
        BigRational re = term.getValue().getRe();
        BigRational im = term.getValue().getIm();
        if (re.denominator().mod(prime).signum() == 0
            || im.denominator().mod(prime).signum() == 0) {
          return false;
        }
        long c = (modular(re, prime) + modular(im, prime) * imaginaryUnit) % p;
        ExpVector e = term.getKey();
        // the variable v of the method degree(v) has the index nvar-1-v of the exponents
        for (int i = 0; i < n; i++) {
          if (i != n - 1 - v) {
            c = c * modPow(values[i], e.getVal(i), p) % p;
          }
        }
        int k = (int) e.getVal(n - 1 - v);
        image[k] = (image[k] + c) % p;
      }
      if (image[(int) degree] == 0L || !isCoprimeToDerivative(image, p)) {
        return false;
      }
    }
    return true;
  }

  private static long modular(BigRational r, java.math.BigInteger prime) {
    return r.numerator().multiply(r.denominator().modInverse(prime)).mod(prime).longValue();
  }

  private static long modPow(long base, long exponent, long p) {
    long result = 1L;
    long b = base % p;
    for (long e = exponent; e > 0; e >>= 1) {
      if ((e & 1L) == 1L) {
        result = result * b % p;
      }
      b = b * b % p;
    }
    return result;
  }

  /** A square root of <code>-1</code> modulo a prime number <code>4*k+1</code>. */
  private static long sqrtOfMinusOne(long p) {
    for (long a = 2;; a++) {
      long r = modPow(a, (p - 1) / 4, p);
      if (r * r % p == p - 1) {
        return r;
      }
    }
  }

  /** The greatest common divisor of <code>f</code> and <code>f'</code> modulo p is constant. */
  private static boolean isCoprimeToDerivative(long[] f, long p) {
    long[] a = f;
    long[] b = new long[f.length - 1];
    for (int i = 1; i < f.length; i++) {
      b[i - 1] = f[i] * i % p;
    }
    int da = f.length - 1;
    int db = degree(b, b.length - 1);
    while (db > 0) {
      long inverse = modPow(b[db], p - 2, p);
      long[] r = a.clone();
      for (int i = da; i >= db; i--) {
        long q = r[i] * inverse % p;
        if (q != 0L) {
          for (int j = 0; j <= db; j++) {
            r[i - db + j] = (r[i - db + j] + (p - q) * b[j]) % p;
          }
        }
      }
      a = b;
      da = db;
      b = r;
      db = degree(r, db - 1);
    }
    // a constant remainder: 0 if the last divisor is a common factor
    return db == 0;
  }

  private static int degree(long[] f, int start) {
    int d = start;
    while (d >= 0 && f[d] == 0L) {
      d--;
    }
    return d;
  }

  /**
   * Replace each power of a positive rational number with a fractional exponent by a power of a new
   * symbol.
   *
   * @param backward receives the rules from the symbols to the radicals
   * @return {@link F#NIL} if there is none
   */
  private static @AllowNIL IExpr maskRadicals(IExpr expr, IASTAppendable backward) {
    Map<IExpr, IExpr> forward = new HashMap<IExpr, IExpr>();
    return expr.replaceAll(x -> {
      if (x.isRationalRadical() && x.base().isPositive()) {
        return forward.computeIfAbsent(x, r -> {
          IExpr dummy = F.Dummy("$r" + (forward.size() + 1));
          backward.append(F.Rule(dummy, r));
          return dummy;
        });
      }
      return F.NIL;
    });
  }

  /**
   * Square-free factorization of a sum with the radicals of its coefficients as generators:
   * <code>-4+2*x-4*Sqrt(2)*x-2*x^2+2*Sqrt(2)*x^2+x^3</code> is
   * <code>(-2+x)*(2+2*Sqrt(2)*x+x^2)</code>. A sum which doesn't split stays as it is.
   */
  private static boolean squareFreeRadicalLeaf(IAST plus, IAST masked, IAST radicals,
      long multiplier, VariablesSet eVar, Map<IExpr, Long> factorMap, IRational[] content,
      boolean[] anyPolynomial, EvalEngine engine) {
    IExpr common = commonPolynomialOfRadicals(masked, radicals, engine);
    if (common.isPlus() && !common.equals(masked)) {
      IExpr rest =
          engine.evaluate(F.ReplaceAll(F.Expand(F.Cancel(F.Divide(masked, common))), radicals));
      if (rest.isPlus() && rest.isFree(x -> x.isPower() && x.exponent().isNegative(), false)) {
        return squareFreeLeaf((IAST) common, multiplier, eVar, factorMap, content, anyPolynomial,
            engine)
            & squareFreeLeaf((IAST) rest, multiplier, eVar, factorMap, content, anyPolynomial,
                engine);
      }
    }
    VariablesSet variables = new VariablesSet(eVar.getVarList());
    for (IExpr rule : radicals) {
      variables.add(rule.first());
    }
    Map<IExpr, Long> factors = new LinkedHashMap<IExpr, Long>();
    IRational[] factor = new IRational[] {F.C1};
    boolean[] polynomial = new boolean[] {false};
    squareFreeLeaf(masked, 1L, variables, factors, factor, polynomial, engine);
    if (!polynomial[0]) {
      addSquareFreeFactor(factorMap, plus, multiplier);
      return true;
    }
    anyPolynomial[0] = true;
    if (factors.size() == 1 && factors.values().iterator().next() == 1L) {
      addSquareFreeFactor(factorMap, plus, multiplier);
      return true;
    }
    content[0] = content[0].multiply(signedPower(factor[0], multiplier));
    for (Map.Entry<IExpr, Long> entry : factors.entrySet()) {
      addSquareFreeFactor(factorMap, engine.evaluate(F.ReplaceAll(entry.getKey(), radicals)),
          entry.getValue() * multiplier);
    }
    return true;
  }

  /**
   * The greatest common divisor of the polynomials with rational coefficients which are the factors
   * of the different products of radicals in <code>masked</code>.
   */
  private static IExpr commonPolynomialOfRadicals(IAST masked, IAST radicals, EvalEngine engine) {
    Map<IExpr, IASTAppendable> parts = new LinkedHashMap<IExpr, IASTAppendable>();
    for (IExpr term : masked) {
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      IASTAppendable radical = F.TimesAlloc(2);
      IASTAppendable polynomial = F.TimesAlloc(factors.argSize());
      for (IExpr factor : factors) {
        (radicals.exists(rule -> !factor.isFree(rule.first())) ? radical : polynomial)
            .append(factor);
      }
      parts.computeIfAbsent(radical, key -> F.PlusAlloc(4)).append(polynomial.oneIdentity1());
    }
    IExpr gcd = F.C0;
    for (IASTAppendable part : parts.values()) {
      gcd = engine.evaluate(F.PolynomialGCD(gcd, part.oneIdentity0()));
      if (!gcd.isPlus() && !gcd.isTimes() && !gcd.isPower() && !gcd.isSymbol()) {
        return F.C1;
      }
    }
    return gcd;
  }

  /**
   * Compute the square-free factorization of a single polynomial (a {@link S#Plus} expression) with
   * JAS, normalize each factor to a positive leading coefficient and accumulate the result into
   * <code>factorMap</code> / <code>content</code>.
   */
  @SuppressWarnings("unchecked")
  private static boolean squareFreeLeaf(IAST plus, long multiplier, VariablesSet eVar,
      Map<IExpr, Long> factorMap, IRational[] content, boolean[] anyPolynomial, EvalEngine engine) {
    JASConvert<BigRational> jas =
        new JASConvert<BigRational>(eVar.getVarList(), BigRational.ZERO, TermOrderByName.INVLEX);
    GenPolynomial<BigRational> polyRat;
    try {
      polyRat = jas.expr2JAS(plus, false);
    } catch (JASConversionException e) {
      polyRat = null;
    }
    if (polyRat == null) {
      // a constant such as Pi in the coefficients is a generator of its own:
      // Pi+2*Pi*x+Pi*x^2 is Pi*(1+x)^2
      IASTAppendable generators = eVar.getVarList().copyAppendable(2);
      collectConstantSymbols(plus, generators);
      if (generators.argSize() > eVar.getVarList().argSize()) {
        jas = new JASConvert<BigRational>(generators, BigRational.ZERO, TermOrderByName.INVLEX);
        try {
          polyRat = jas.expr2JAS(plus, false);
        } catch (JASConversionException e2) {
          polyRat = null;
        }
      }
    }
    if (polyRat == null) {
      if (!plus.isFree(x -> x.isComplex(), false)) {
        return squareFreeGaussianLeaf(plus, multiplier, eVar, factorMap, anyPolynomial, engine);
      }
      IASTAppendable radicals = F.ListAlloc(4);
      IExpr masked = maskRadicals(plus, radicals);
      if (masked.isPlus()) {
        return squareFreeRadicalLeaf(plus, (IAST) masked, radicals, multiplier, eVar, factorMap,
            content, anyPolynomial, engine);
      }
    }
    if (polyRat == null || polyRat.length() <= 1) {
      addSquareFreeFactor(factorMap, plus, multiplier);
      return true;
    }
    Object[] objects = jas.factorTerms(polyRat);
    // CPD-OFF integer factor setup with different catch paths
    SortedMap<GenPolynomial<edu.jas.arith.BigInteger>, Long> map;
    try {
      GenPolynomial<edu.jas.arith.BigInteger> poly =
          (GenPolynomial<edu.jas.arith.BigInteger>) objects[2];
      FactorAbstract<edu.jas.arith.BigInteger> factorAbstract =
          FactorFactory.getImplementation(edu.jas.arith.BigInteger.ONE);
      // CPD-ON
      map = factorAbstract.squarefreeFactors(poly);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      addSquareFreeFactor(factorMap, plus, multiplier);
      return true;
    }
    java.math.BigInteger gcd = (java.math.BigInteger) objects[0];
    java.math.BigInteger lcm = (java.math.BigInteger) objects[1];
    IRational leafContent = F.C1;
    if (!gcd.equals(java.math.BigInteger.ONE) || !lcm.equals(java.math.BigInteger.ONE)) {
      leafContent = F.fraction(gcd, lcm).normalize();
    }
    anyPolynomial[0] = true;
    for (Map.Entry<GenPolynomial<edu.jas.arith.BigInteger>, Long> entry : map.entrySet()) {
      GenPolynomial<edu.jas.arith.BigInteger> poly = entry.getKey();
      long exponent = entry.getValue();
      if (poly.isONE() && exponent == 1L) {
        continue;
      }
      if (poly.leadingBaseCoefficient().signum() < 0) {
        // normalize to a positive leading coefficient; fold the sign into the numeric content
        poly = poly.negate();
        if ((exponent & 1L) == 1L) {
          leafContent = leafContent.negate();
        }
      }
      addSquareFreeFactor(factorMap, jas.integerPoly2Expr(poly), exponent * multiplier);
    }
    content[0] = content[0].multiply(signedPower(leafContent, multiplier));
    return true;
  }

  public static IExpr together(IAST ast, EvalEngine engine) {
    IExpr result = togetherExpr(ast, engine);
    if (result.isPresent()) {
      return engine.evaluate(result);
    }
    return ast;
  }

  public static IExpr togetherExpr(final IExpr arg1, EvalEngine engine) {
    if (arg1.isPlusTimesPower()) {
      if (arg1.isPower()) {
        if (arg1.base().isAtom() && arg1.exponent().isAtom()) {
          return arg1;
        }
        if (!arg1.exponent().isMinusOne()) {
          if (arg1.base().isPlusTimesPower()) {
            // b^n == (1/b)^(-n) needs integer n, or a b that's known to be positive: for
            // fractional n the principal branches differ by Exp(-2*Pi*I*n) whenever b is a
            // negative real, so e.g. 1/Sqrt(-e/d) must not be rewritten to Sqrt(-d/e).
            if (arg1.exponent().isNegative()
                && (arg1.exponent().isInteger() || arg1.base().isPositiveResult())) {
              return F.Power(togetherExpr(arg1.base().inverse(), engine), arg1.exponent().negate());
            }
            return F.Power(togetherExpr(arg1.base(), engine), arg1.exponent());
          }
        }
      } else if (arg1.isTimes()) {
        if (arg1.first().isAtom()) {
          IExpr times = ((IAST) arg1).splice(1).oneIdentity0();
          if (times.isPower()) {
            return F.Times(arg1.first(), togetherExpr(times, engine));
          }
        }
        // } else if (arg1.isPlus()) {
        // IExpr[] result = InternalFindCommonFactorPlus.findCommonFactors((IAST) arg1, true);
        // if (result != null && !result[0].isOne()) {
        // IExpr temp = togetherNull((IAST) result[1], engine).orElse(result[1]);
        // if (temp.isPresent()) {
        // temp = engine.evaluate(F.Times(result[0], reduceFactorConstant(temp, engine)));
        // }
        // if (temp.isTimes() || temp.isPower()) {
        // return F.Cancel(temp);
        // }
        // return temp;
        // }
      }
      IExpr temp = togetherNull((IAST) arg1, engine).orElse(arg1);
      if (temp.isPresent()) {
        return reduceFactorConstant(temp, engine);
      }
    }
    return reduceFactorConstant(arg1, engine);
  }

  /**
   * <code>Together</code> of a product which is one fraction of two polynomial expressions already
   * - no fraction inside of its numerator or its denominator - and has nothing to cancel. The
   * factors of the denominator stay as they are: multiplying <code>b^4*(a+b*x)</code> out would
   * only make the expression larger. Each factor which is a sum gets its numeric content taken out
   * and the sign of its leading term made positive, <code>1/((-1-n)*n)</code> is
   * <code>-1/(n*(1+n))</code>; the sign goes to a factor of the numerator whose leading term is
   * negative, if there is one.
   *
   * <p>
   * This is the form of the function <code>Together</code>.
   * {@link #togetherExpr(IExpr, EvalEngine)}, which the simplifier works with, multiplies the
   * denominator out as before.
   *
   * @return {@link F#NIL} if the product is no such fraction
   */
  public static @AllowNIL IExpr reducedFraction(IExpr times, EvalEngine engine) {
    boolean negative = false;
    if (times.isTimes() && times.first().isMinusOne()) {
      // the factor -1 is treated like the sign of a denominator factor: -(1+x)/(-2+x) gets the
      // form of (1+x)/(2-x)
      negative = true;
      times = ((IAST) times).rest().oneIdentity1();
    }
    Optional<IExpr[]> fraction = fractionalParts(times, false);
    if (!fraction.isPresent()) {
      return F.NIL;
    }
    final IExpr numerator = fraction.get()[0];
    final IExpr denominator = fraction.get()[1];
    if (denominator.isNumber() || !numerator.isPolynomialShape(FRACTION_FREE_ATOM)
        || !denominator.isPolynomialShape(FRACTION_FREE_ATOM)) {
      return F.NIL;
    }
    IASTAppendable result = F.TimesAlloc(8);
    // the numeric contents of all factors, which cancel against each other
    IExpr content = F.C1;
    IAST denominatorFactors = denominator.isTimes() ? (IAST) denominator : F.Times(denominator);
    for (int i = 1; i <= denominatorFactors.argSize(); i++) {
      IExpr factor = denominatorFactors.get(i);
      IExpr base = multiplyOutTerms(factor.isPower() ? factor.base() : factor);
      IExpr exponent = factor.isPower() ? factor.exponent() : F.C1;
      if (!base.isPlus()) {
        result.append(F.Power(factor, F.CN1));
        continue;
      }
      IExpr[] normal = primitiveWithPositiveLead((IAST) base, engine);
      if (normal == null) {
        return F.NIL;
      }
      if (normal[0].isNegative()) {
        if (exponent.isOdd()) {
          negative = !negative;
        } else if (!exponent.isEven()) {
          return F.NIL;
        }
        normal[0] = normal[0].negate();
      }
      content = content.times(normal[0].power(exponent.negate()));
      result.append(F.Power(normal[1], exponent.negate()));
    }
    IAST numeratorFactors = numerator.isTimes() ? (IAST) numerator : F.Times(numerator);
    for (int i = 1; i <= numeratorFactors.argSize(); i++) {
      IExpr factor = multiplyOutTerms(numeratorFactors.get(i));
      if (factor.isPlus()) {
        IExpr[] normal = primitiveWithPositiveLead((IAST) factor, engine);
        if (normal != null) {
          if (normal[0].isNegative() && negative) {
            // the sign of the denominator goes into this factor
            normal[0] = normal[0].negate();
            negative = false;
          } else if (normal[0].isNegative()) {
            // a sum in the numerator keeps its own signs
            normal[0] = normal[0].negate();
            normal[1] = engine.evaluate(F.Distribute(F.Times(F.CN1, normal[1])));
          }
          content = content.times(normal[0]);
          result.append(normal[1]);
          continue;
        }
      }
      result.append(factor);
    }
    if (negative) {
      content = content.negate();
    }
    if (content.isMinusOne() && numeratorFactors.argSize() == 1 && result.last().isPlus()) {
      // the sign goes into a numerator which is one sum: (1+x^2)/(2-x) is (-1-x^2)/(-2+x)
      result.set(result.argSize(),
          engine.evaluate(F.Distribute(F.Times(F.CN1, result.last()))));
      content = F.C1;
    }
    // a number times a sum is multiplied out by the evaluator: the content of the numerator
    // which is left goes back into one of its sums
    IExpr value = engine.evaluate(result);
    return content.isOne() ? value : engine.evaluate(F.Times(content, value));
  }

  /**
   * Multiply out the terms of a sum: <code>1+4*(x^2-2*x*y+y^2)</code> is
   * <code>1+4*x^2-8*x*y+4*y^2</code>. Every other expression is returned as it is.
   */
  private static IExpr multiplyOutTerms(IExpr factor) {
    if (factor.isPlus() && ((IAST) factor).exists(term -> term.isTimes()
        ? ((IAST) term).exists(x -> x.isPlus() || (x.isPower() && x.base().isPlus()))
        : term.isPower() && term.base().isPlus())) {
      return F.evalExpand(factor);
    }
    return factor;
  }

  /**
   * Test if the multiplied out denominators of two fractions differ by a numeric factor only. For a
   * fraction and its {@link #togetherExpr(IExpr, EvalEngine)} form this means that nothing was
   * cancelled, without computing a greatest common divisor again.
   */
  public static boolean isSameDenominator(IExpr fraction1, IExpr fraction2, EvalEngine engine) {
    IExpr d1 = engine.evaluate(F.Expand(F.Denominator(fraction1)));
    IExpr d2 = engine.evaluate(F.Expand(F.Denominator(fraction2)));
    if (d1.equals(d2)) {
      return true;
    }
    if (!d1.isPlus() || !d2.isPlus() || d1.argSize() != d2.argSize()) {
      return d1.equals(d2.negate());
    }
    IExpr[] p1 = primitiveWithPositiveLead((IAST) d1, engine);
    IExpr[] p2 = primitiveWithPositiveLead((IAST) d2, engine);
    return p1 != null && p2 != null && p1[1].equals(p2[1]);
  }

  /**
   * <code>{c, q}</code> with <code>sum == c*q</code> for the numeric content <code>c</code>, with
   * the sign of the leading term of <code>sum</code>: the term of the highest total degree, and of
   * several of them the lexicographically greatest one.
   *
   * @return <code>null</code> if the content is not found
   */
  private static IExpr[] primitiveWithPositiveLead(IAST sum, EvalEngine engine) {
    IExpr list = engine.evalQuiet(F.unaryAST1(S.FactorTermsList, sum));
    if (!list.isList2() || !list.first().isRational() || list.first().isZero()) {
      return null;
    }
    IExpr content = list.first();
    IExpr primitive = list.second();
    if (!primitive.isPlus()) {
      return null;
    }
    IInteger lcm = gaussianDenominatorLCM((IAST) primitive);
    if (!lcm.isOne()) {
      // the content of 3/5+I/5+x is 1/5: (-1-I)/(3/5+I/5+x) is (-5-5*I)/(3+I+5*x)
      content = content.divide(lcm);
      primitive = engine.evaluate(F.Expand(F.Times(lcm, primitive)));
      if (!primitive.isPlus()) {
        return null;
      }
    }
    IAST terms = (IAST) primitive;
    int best = -1;
    java.util.TreeMap<IExpr, Integer> bestExponents = null;
    boolean leadNegative = false;
    for (int i = 1; i <= terms.argSize(); i++) {
      IExpr term = terms.get(i);
      int degree = totalDegree(term);
      if (degree < best) {
        continue;
      }
      java.util.TreeMap<IExpr, Integer> exponents = new java.util.TreeMap<>();
      collectExponents(term, 1, exponents);
      if (degree > best || isLexicographicallyGreater(exponents, bestExponents)) {
        best = degree;
        bestExponents = exponents;
        leadNegative = term.isNegative() || (term.isTimes() && term.first().isNegative());
      }
    }
    // the content with the sign of the leading term of the sum itself; a sum with Gaussian
    // coefficients keeps its signs: (I*x+x^2)/(1-I*x-x^2)
    boolean contentNegative = content.isNegative();
    if (leadNegative && terms.isFree(x -> x instanceof IComplex, false)) {
      primitive = engine.evaluate(F.Distribute(F.Times(F.CN1, primitive)));
      contentNegative = !contentNegative;
    }
    IExpr magnitude = content.isNegative() ? content.negate() : content;
    return new IExpr[] {contentNegative ? magnitude.negate() : magnitude, primitive};
  }

  /**
   * The least common multiple of the denominators of the real and imaginary parts of the Gaussian
   * rational coefficients of <code>sum</code>, <code>1</code> if no coefficient is complex.
   */
  private static IInteger gaussianDenominatorLCM(IAST sum) {
    IInteger lcm = F.C1;
    boolean complex = false;
    for (IExpr term : sum) {
      IExpr coefficient = term.isTimes() ? term.first() : term;
      if (coefficient instanceof IComplex) {
        IComplex z = (IComplex) coefficient;
        complex = true;
        lcm = lcm.lcm(z.getRealPart().denominator()).lcm(z.getImaginaryPart().denominator());
      } else if (coefficient.isRational()) {
        lcm = lcm.lcm(((IRational) coefficient).denominator());
      }
    }
    return complex ? lcm : F.C1;
  }

  /** The exponent of every non-numeric factor of a product. */
  private static void collectExponents(IExpr term, int power, java.util.Map<IExpr, Integer> map) {
    if (term.isNumber()) {
      return;
    }
    if (term.isTimes()) {
      for (int i = 1; i <= ((IAST) term).argSize(); i++) {
        collectExponents(((IAST) term).get(i), power, map);
      }
      return;
    }
    if (term.isPower() && term.exponent().isInteger() && term.exponent().isPositive()) {
      int n = term.exponent().toIntDefault();
      if (n > 0) {
        collectExponents(term.base(), power * n, map);
        return;
      }
    }
    map.merge(term, power, Integer::sum);
  }

  /**
   * Compare two terms of the same total degree: the higher exponent of the first factor, in
   * canonical order, in which the terms differ.
   */
  private static boolean isLexicographicallyGreater(java.util.TreeMap<IExpr, Integer> a,
      java.util.TreeMap<IExpr, Integer> b) {
    java.util.TreeSet<IExpr> keys = new java.util.TreeSet<>(a.keySet());
    keys.addAll(b.keySet());
    for (IExpr key : keys) {
      int x = a.getOrDefault(key, 0);
      int y = b.getOrDefault(key, 0);
      if (x != y) {
        return x > y;
      }
    }
    return false;
  }

  /** The sum of the exponents of the symbols of a product. */
  private static int totalDegree(IExpr term) {
    if (term.isNumber()) {
      return 0;
    }
    if (term.isTimes()) {
      int degree = 0;
      for (int i = 1; i <= ((IAST) term).argSize(); i++) {
        degree += totalDegree(((IAST) term).get(i));
      }
      return degree;
    }
    if (term.isPower() && term.exponent().isInteger() && term.exponent().isPositive()) {
      int n = term.exponent().toIntDefault();
      return n > 0 ? n * totalDegree(term.base()) : 1;
    }
    return 1;
  }

  /**
   * The atoms of a fraction free expression: no negative power and nothing but sums, products and
   * positive integer powers of these. A Gaussian rational content is taken out like a rational one:
   * <code>(-1-I)/(3/5+I/5+x)</code>.
   */
  private static final Predicate<IExpr> FRACTION_FREE_ATOM =
      x -> x.isSymbol() || x.isInteger() || x.isComplex();

  /**
   * The atoms of a denominator which isn't multiplied out: the ones of a fraction free expression
   * and the values of functions like <code>Log(x)</code>, roots like <code>Sqrt(x)</code> and
   * exponentials like <code>2^x</code>.
   */
  private static final Predicate<IExpr> DENOMINATOR_ATOM = x -> FRACTION_FREE_ATOM.test(x)
      || (x.isAST() && x.head().isSymbol() && !x.isPlusTimesPower() && !x.isList()
          && x.isFree(IExpr::isInexactNumber, false))
      || isRadicalOrExponential(x);

  /**
   * Calls <code>Together</code> for each argument of the <code>ast</code>.
   *
   * @param ast
   * @return {@link F#NIL} if the <code>ast</code> couldn't be evaluated.
   */
  public static IASTMutable togetherForEach(final IAST ast, EvalEngine engine) {
    IASTMutable result = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      // the recursion over the arguments runs without the evaluation loop, which would see a
      // time limit
      engine.checkTimeLimit();
      final IExpr arg = ast.get(i);
      if (arg.isAST()) {
        final IExpr temp = togetherNull((IAST) arg, engine);
        if (temp.isPresent()) {
          if (result.isNIL()) {
            result = ast.copy();
          }
          result.set(i, temp);
        }
      }
    }
    return result;
  }

  /**
   * Do a ExpandAll(ast) and call togetherAST afterwards with the result. Optimized to skip
   * redundant expansions for performance.
   *
   * @param ast
   * @return F.NIL couldn't be transformed by ExpandAll() or togetherAST()
   */
  public static @AllowNIL IExpr togetherNull(IAST ast, EvalEngine engine) {
    engine.checkTimeLimit();
    boolean evaled = false;
    IExpr temp = F.NIL;
    if (ast.isPlus()) {
      temp = togetherUnexpanded(ast, engine);
      if (temp.isPresent()) {
        return engine.evaluate(temp);
      }
    }

    // Skip expensive deep expansions if the expression is already marked as expanded. A
    // denominator which is a product of powers of polynomials is not multiplied out: its powers
    // are factors of the common denominator, which stays a product of such factors.
    if (!ast.isAllExpanded()) {
      temp = expandAll(ast, null, true, false, true, true, engine);
    }

    if (temp.isNIL()) {
      temp = ast;
    } else {
      evaled = true;
    }

    if (temp.isAST()) {
      IExpr result = togetherPlusTimesPower((IAST) temp, engine);
      if (result.isPresent()) {
        return engine.evaluate(result);
      }
    }

    if (evaled) {
      return temp;
    }
    return F.NIL;
  }

  /**
   * Combine the terms of a Plus(...) expression into a single fractional expression, if possible.
   * * @param plusAST a Plus(...) expression
   * 
   * @return F.NIL if together couldn't be performed
   */
  /**
   * A sum free of inexact numbers, of heads other than <code>Plus, Times, Power</code> and of
   * non-integer powers.
   */
  private static boolean isUnivariateRationalSum(IAST plusAST) {
    return plusAST.isFree(
        x -> x.isInexactNumber()
            || (x.isAST() && (!x.isPlusTimesPower() || (x.isPower() && !x.exponent().isInteger()))),
        false);
  }

  private static void fractionalParts(IAST plusAST, IASTAppendable numerators,
      IASTAppendable denominators) {
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr arg = plusAST.get(i);
      Optional<IExpr[]> fractionalParts = fractionalPartsRational(arg, false, false);
      if (fractionalParts.isPresent()) {
        IExpr[] parts = fractionalParts.get();
        numerators.append(parts[0]);
        denominators.append(parts[1]);
      } else {
        numerators.append(arg);
        denominators.append(F.C1);
      }
    }
  }

  /**
   * <code>Together</code> of a univariate sum with the denominators as the terms have them, before
   * <code>ExpandAll</code> multiplies them out: WMA keeps <code>(-1+x)*(2+x)</code> in
   * <code>Together(1/((x-1)*(x+2))+1/(x^2+x-2))</code>.
   */
  private static @AllowNIL IExpr togetherUnexpanded(IAST plusAST, EvalEngine engine) {
    if (plusAST.argSize() < 2 || !isUnivariateRationalSum(plusAST)
        || plusAST.isFree(x -> x.isFraction() || x.isPower() && x.exponent().isNegative(), false)) {
      return F.NIL;
    }
    VariablesSet eVar = new VariablesSet(plusAST);
    if (eVar.size() != 1) {
      return F.NIL;
    }
    IASTAppendable numerators = F.ListAlloc(plusAST.argSize());
    IASTAppendable denominators = F.ListAlloc(plusAST.argSize());
    fractionalParts(plusAST, numerators, denominators);
    if (!denominators.exists(a -> !a.isOne())) {
      return F.NIL;
    }
    try {
      return CoprimeDenominators.together(numerators, denominators, eVar.firstVariable(), engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  public static @AllowNIL IExpr togetherPlus(final IAST plusAST, EvalEngine engine) {
    if (plusAST.argSize() <= 1) {
      return F.NIL;
    }

    IExpr mergedRoots = tryMergeFractionalRoots(plusAST, engine);
    if (mergedRoots.isPresent()) {
      return mergedRoots;
    }

    if (isUnivariateRationalSum(plusAST)) {
      if (plusAST.isFree(x -> x.isFraction() || x.isPower() && x.exponent().isNegative(), false)) {
        return F.NIL;
      }
      VariablesSet eVar = new VariablesSet(plusAST);
      if (eVar.size() == 1) {
        try {
          IExpr variable = eVar.firstVariable();
          IASTAppendable numerators = F.ListAlloc(plusAST.argSize());
          IASTAppendable denominators = F.ListAlloc(plusAST.argSize());
          fractionalParts(plusAST, numerators, denominators);

          if (denominators.exists(a -> !a.isOne())) {
            IExpr coprime =
                CoprimeDenominators.together(numerators, denominators, variable, engine);
            if (coprime.isPresent()) {
              return coprime;
            }
            IExpr commonDenominator = engine.evaluate(denominators.setAtCopy(0, S.PolynomialLCM));
            IASTAppendable sum = F.PlusAlloc(numerators.argSize()); // 2025-12-05]

            boolean evaled = true;
            for (int i = 1; i <= numerators.argSize(); i++) {
              IExpr numer = numerators.get(i);
              IExpr denom = denominators.get(i);

              // Fast path: avoid symbolic quotient calculation if denominator is 1
              IExpr polynomialQuotient = denom.isOne() ? commonDenominator
                  : engine.evaluateNIL(F.PolynomialQuotient(commonDenominator, denom, variable));

              if (polynomialQuotient.isNIL()) {
                evaled = false;
                break;
              }
              sum.append(numer.times(polynomialQuotient));
            }
            if (evaled) {
              IExpr newNumerator = engine.evaluate(sum);
              IExpr expandedNumerator = F.evalExpand(newNumerator);
              IExpr gcd = engine.evaluate(F.PolynomialGCD(expandedNumerator, commonDenominator));
              IExpr finalNumerator =
                  engine.evaluateNIL(F.PolynomialQuotient(expandedNumerator, gcd, variable));
              if (finalNumerator.isPresent()) {
                IExpr finalDenominator =
                    engine.evaluate(F.PolynomialQuotient(commonDenominator, gcd, variable));
                IExpr factored = factor(F.Factor(finalDenominator), finalDenominator, eVar, false,
                    true, true, true, engine);
                if (finalNumerator.isNegative()) {
                  return F.Divide(finalNumerator.negate(), factored.negate());
                }
                return F.Divide(finalNumerator, factored);
              }
            }
          } else {
            return F.NIL;
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
        }
      }
    }

    int plusArgSize = plusAST.argSize();
    IASTAppendable numerator = F.PlusAlloc(plusArgSize);
    IASTAppendable denominatorList = F.TimesAlloc(plusArgSize);
    boolean[] evaled = new boolean[1];

    plusAST.forEach((IExpr x, int i) -> {
      engine.checkTimeLimit();
      togetherPlusArg(x, i, numerator, denominatorList, evaled);
    });
    if (!evaled[0]) {
      return F.NIL;
    }

    // The common denominator of polynomial denominators is the product of their distinct factors
    // with the largest exponents, not the product of all denominators: 1/(b*c-a*d)^10+b/(b*c-a*d)^9
    // is (1+b^2*c-a*b*d)/(b*c-a*d)^10, and a sum of eleven fractions with the same expanded
    // denominator of degree 20 does not get a numerator of degree 200 (it ran for minutes).
    IExpr overCommonDenominator = togetherOverCommonDenominator(numerator, denominatorList, engine);
    if (overCommonDenominator.isPresent()) {
      return overCommonDenominator;
    }

    // every numerator times all other denominators: quadratic in the number of terms
    numerator.forEach((IExpr x, int i) -> {
      engine.checkTimeLimit();
      togetherPlusNumeratorArg(x, i, numerator, denominatorList, plusAST);
    });

    int i = 1;
    while (denominatorList.size() > i) {
      if (denominatorList.get(i).isOne()) {
        denominatorList.remove(i);
        continue;
      }
      i++;
    }
    if (denominatorList.isAST0()) {
      return F.NIL;
    }

    IExpr numOneId = numerator.oneIdentity0();
    IExpr denom = denominatorList.oneIdentity1();

    // Avoid double expansions if already expanded
    IExpr exprNumerator = numOneId.isExpanded() ? numOneId : F.evalExpand(numOneId);
    final IExpr exprDenominator = denom.isExpanded() ? denom : F.evalExpand(denom);

    if (exprNumerator.isNumber()) {
      if (exprNumerator.isZero()) {
        if (exprDenominator.isZero()) {
          // let the standard evaluation handle the division by zero 0^0
          return F.Times(exprNumerator, F.Power(exprDenominator, F.CN1));
        }
        return F.C0;
      } else if (exprDenominator.isZero()) {
        return ArithmeticUtil.printInfy(S.Power, exprNumerator, exprDenominator);
      }
    }

    if (!exprDenominator.isOne()) {
      try {
        Optional<IExpr[]> result = cancelGCD(exprNumerator, exprDenominator);
        if (result.isPresent()) {
          IExpr[] parts = result.get();
          IExpr pInv = parts[2].inverse();
          if (parts[0].isOne()) {
            return F.Times(pInv, parts[1]);
          }
          return F.Times(parts[0], parts[1], pInv);
        }
      } catch (JASConversionException jce) {
        // Handled silently
      }
      if (exprDenominator.isNumber()) {
        return exprDenominator.inverse().times(exprNumerator);
      }
      return F.Times(exprNumerator, F.Power(denom, -1));
    }
    return exprNumerator;
  }


  /** A factor <code>base^exponent</code> of a common denominator. */
  private static final class DenominatorFactor {
    /** the key the factor is recognized by: a primitive polynomial with a positive leading term */
    final IExpr key;
    /** the factor as it was written in the first fraction which has it */
    IExpr base;
    /** <code>true</code> if every fraction writes the factor as <code>base</code> */
    boolean sameForm = true;
    int exponent;

    DenominatorFactor(IExpr key, IExpr base, int exponent) {
      this.key = key;
      this.base = base;
      this.exponent = exponent;
    }
  }

  /**
   * Test if <code>expr</code> is a polynomial in its variables and has at least one: a sum of
   * algebraic numbers like <code>2*Sqrt(2)+Sqrt(7)</code> is not one, nor is
   * <code>a-b^(1/3)</code>. Polynomial division and factorization are reliable for these only.
   */
  private static boolean isPolynomialInItsVariables(IExpr expr) {
    // a denominator or a root of a non-constant is found before the whole expression is walked:
    // the nested denominators of a continued fraction are tested once per level
    if (expr.isNumber()
        || !expr.isFree(x -> x.isPower() && !(x.exponent().isInteger() && x.exponent().isPositive())
            && !x.isNumericFunction(true), false)
        || !expr.isPolynomialStruct()) {
      return false;
    }
    IAST variables = new VariablesSet(expr).getVarList();
    return variables.argSize() > 0 && expr.isPolynomial(variables);
  }

  /** Is <code>expr</code> a sum raised to a positive fraction, like <code>(1+x/r)^(5/2)</code>? */
  private static boolean isFractionalPowerOfSum(IExpr expr) {
    return expr.isPower() && expr.exponent().isFraction() && expr.exponent().isPositive()
        && expr.base().isPlus();
  }

  /**
   * Test if a denominator is a product of positive integer powers of polynomials in their variables
   * (and numbers): the common denominator of such fractions is built from these factors, so the
   * denominator is not multiplied out. A positive fractional power of a sum is such a factor too:
   * <code>(1+x/r)^(5/2)</code> stays a power whose base <code>Together</code> handles on its own,
   * where its expansion <code>Sqrt(1+x/r)*(1+x/r)^2</code> multiplied by the other factors grows
   * into a large sum.
   */
  private static boolean isProductOfPolynomialPowers(IExpr denominator) {
    IAST factors = denominator.isTimes() ? (IAST) denominator : F.Times(denominator);
    for (int i = 1; i <= factors.argSize(); i++) {
      IExpr factor = factors.get(i);
      if (factor.isNumber() || factor.isSymbol()) {
        continue;
      }
      IExpr base = factor;
      if (isFractionalPowerOfSum(factor)) {
        continue;
      }
      if (factor.isPower()) {
        if (factor.base().isInteger() || factor.base() == S.E) {
          // 2^x and E^x can't be multiplied out
          continue;
        }
        if (!factor.exponent().isInteger() || !factor.exponent().isPositive()) {
          return false;
        }
        base = factor.base();
      }
      if (!base.isSymbol() && !isPolynomialInItsVariables(base) && !isPolynomialInFunctions(base)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Test if <code>expr</code> is a sum which is a polynomial in symbols and in the values of
   * functions, like <code>1+x*Sin(x)</code>.
   */
  private static boolean isPolynomialInFunctions(IExpr expr) {
    return expr.isPlus() && !expr.isNumericFunction(true) && expr.isPolynomialShape(DENOMINATOR_ATOM);
  }

  /** Is <code>x</code> a root of a symbol or an exponential with a numeric base? */
  private static boolean isRadicalOrExponential(IExpr x) {
    return x.isPower() && ((x.base().isSymbol() && x.exponent().isFraction() && x.exponent().isPositive())
        || ((x.base().isInteger() || x.base() == S.E) && !x.exponent().isNumericFunction(true)));
  }

  /**
   * The content <code>c</code> and the primitive polynomial <code>q</code> with
   * <code>base == c*q</code>; for anything but a sum <code>c == 1</code> and
   * <code>q == base</code>.
   *
   * @return <code>null</code> if the content of a sum is not found
   */
  private static IExpr[] contentAndPrimitive(IExpr base, EvalEngine engine) {
    if (base.isPlus()) {
      return primitiveWithPositiveLead((IAST) base, engine);
    }
    return new IExpr[] {F.C1, base};
  }

  /**
   * <code>Expand(expr)</code>, multiplied out with polynomials over the rationals if
   * <code>expr</code> is a polynomial with rational coefficients: the products of many polynomial
   * factors of a common denominator are expanded without an evaluation of every partial product.
   */
  private static IExpr expandRational(IExpr expr, EvalEngine engine) {
    if (expr.isAST() && expr.isFree(x -> x instanceof IComplex || x.isInexactNumber(), false)) {
      VariablesSet eVar = new VariablesSet(expr);
      if (eVar.size() > 0) {
        try {
          JASConvert<BigRational> jas = new JASConvert<BigRational>(eVar.getVarList(),
              BigRational.ZERO, TermOrderByName.INVLEX);
          GenPolynomial<BigRational> p = jas.expr2JAS(expr, false);
          if (p != null) {
            return engine.evaluate(jas.rationalPoly2Expr(p, false));
          }
        } catch (JASConversionException | ArithmeticException e) {
          // not a polynomial with rational coefficients
        }
      }
    }
    return F.evalExpand(expr);
  }

  /**
   * Bring the fractions <code>numerators(i)/denominators(i)</code> over their common denominator,
   * which is the product of the distinct factors of the denominators with their largest exponents.
   * The factors are recognized up to a numeric content, which goes into the numeric part of the
   * denominator. The common denominator stays a product of powers; what the numerator and the
   * denominator have in common is cancelled and taken out of these powers.
   *
   * @param numerators the numerators of the fractions, in the positions <code>1..n</code>
   * @param denominators the denominators of the fractions, <code>1</code> for a term which is no
   *        fraction
   * @return {@link F#NIL} if a denominator has a factor which is not a polynomial or a positive
   *         integer power of one, or no denominator has a non-numeric factor
   */
  private static @AllowNIL IExpr togetherOverCommonDenominator(IAST numerators, IAST denominators,
      EvalEngine engine) {
    final int n = denominators.argSize();
    java.util.List<DenominatorFactor> factors = new java.util.ArrayList<DenominatorFactor>();
    // for every fraction: the exponents of the factors of its denominator and its numeric part
    int[][] exponents = new int[n + 1][];
    IRational[] numericParts = new IRational[n + 1];
    boolean nonNumeric = false;
    for (int i = 1; i <= n; i++) {
      IExpr denominator = denominators.get(i);
      IRational numericPart = F.C1;
      int[] exps = new int[64];
      IAST denominatorFactors = denominator.isTimes() ? (IAST) denominator : F.Times(denominator);
      for (int j = 1; j <= denominatorFactors.argSize(); j++) {
        IExpr factor = denominatorFactors.get(j);
        if (factor.isRational()) {
          numericPart = numericPart.multiply((IRational) factor);
          continue;
        }
        if (factor.isNumber() || factor.isInexactNumber()) {
          return F.NIL;
        }
        IExpr base = factor;
        int exponent = 1;
        if (factor.isPower()) {
          if (!factor.exponent().isInteger()) {
            return F.NIL;
          }
          exponent = factor.exponent().toIntDefault();
          if (exponent <= 0) {
            return F.NIL;
          }
          base = factor.base();
        }
        if (!isPolynomialInItsVariables(base)) {
          return F.NIL;
        }
        IExpr[] contentPrimitive = contentAndPrimitive(base, engine);
        if (contentPrimitive == null) {
          return F.NIL;
        }
        nonNumeric = true;
        IRational content = (IRational) contentPrimitive[0];
        if (!content.isOne()) {
          numericPart = numericPart.multiply(content.powerRational(exponent));
        }
        IExpr key = contentPrimitive[1];
        int k = 0;
        while (k < factors.size() && !factors.get(k).key.equals(key)) {
          k++;
        }
        if (k == factors.size()) {
          if (k >= exps.length) {
            return F.NIL;
          }
          factors.add(new DenominatorFactor(key, base, exponent));
        } else {
          DenominatorFactor known = factors.get(k);
          if (!known.base.equals(base)) {
            known.sameForm = false;
          }
        }
        // a factor may occur more than once in one denominator: (x+y)*(2*x+2*y) has (x+y)^2
        exps[k] += exponent;
        if (exps[k] > factors.get(k).exponent) {
          factors.get(k).exponent = exps[k];
        }
      }
      exponents[i] = exps;
      numericParts[i] = numericPart;
    }
    if (!nonNumeric) {
      return F.NIL;
    }
    // every factor of a fraction's denominator which was written with a content: the content was
    // counted in the numeric part, so the factor has to be written by its primitive key
    for (DenominatorFactor factor : factors) {
      if (factor.sameForm) {
        IExpr[] contentPrimitive = contentAndPrimitive(factor.base, engine);
        if (contentPrimitive == null || !contentPrimitive[0].isOne()) {
          factor.sameForm = false;
        }
      }
    }
    // the numeric part of the common denominator: the smallest positive rational which every
    // numeric part divides
    IInteger lcmOfNumerators = F.C1;
    IInteger gcdOfDenominators = F.C0;
    for (int i = 1; i <= n; i++) {
      IRational part = numericParts[i];
      lcmOfNumerators = lcmOfNumerators.lcm(part.numerator().abs());
      gcdOfDenominators = gcdOfDenominators.gcd(part.denominator());
    }
    IRational numericDenominator = F.QQ(lcmOfNumerators, gcdOfDenominators);

    IASTAppendable sum = F.PlusAlloc(n);
    for (int i = 1; i <= n; i++) {
      IASTAppendable term = F.TimesAlloc(factors.size() + 2);
      term.append(numerators.get(i));
      term.append(numericDenominator.divideBy(numericParts[i]));
      for (int k = 0; k < factors.size(); k++) {
        DenominatorFactor factor = factors.get(k);
        int missing = factor.exponent - exponents[i][k];
        if (missing > 0) {
          IExpr base = factor.sameForm ? factor.base : factor.key;
          term.append(F.Power(base, F.ZZ(missing)));
        }
      }
      sum.append(term.oneIdentity1());
    }
    IExpr expandedNumerator = expandRational(sum.oneIdentity0(), engine);
    if (expandedNumerator.isZero()) {
      return F.C0;
    }
    IExpr denominator = commonDenominator(factors, numericDenominator);
    IExpr expandedDenominator = expandRational(denominator, engine);
    try {
      Optional<IExpr[]> cancelled = cancelGCD(expandedNumerator, expandedDenominator);
      if (cancelled.isPresent()) {
        IExpr[] parts = cancelled.get();
        IExpr content = parts[0];
        IExpr reducedDenominator =
            attributeToFactors(parts[2], expandedDenominator, factors, numericDenominator, engine);
        if (reducedDenominator.isNIL()) {
          // what is left in the denominator is not a product of the known factors; a sum gets a
          // positive leading term, its sign goes into the content: 1/(Sqrt(a)+Sqrt(b)) and not
          // -1/(-Sqrt(a)-Sqrt(b))
          reducedDenominator = parts[2];
          if (reducedDenominator.isPlus()) {
            IExpr[] normal = primitiveWithPositiveLead((IAST) reducedDenominator, engine);
            if (normal != null && normal[0].isNegative()) {
              reducedDenominator = engine.evaluate(F.Times(normal[0].negate(), normal[1]));
              content = content.negate();
            }
          }
        }
        if (content.isOne()) {
          return F.Times(parts[1], F.Power(reducedDenominator, F.CN1));
        }
        return F.Times(content, parts[1], F.Power(reducedDenominator, F.CN1));
      }
    } catch (JASConversionException jce) {
      // nothing to cancel in a form the polynomial arithmetic does not know
    }
    return F.Times(expandedNumerator, F.Power(denominator, F.CN1));
  }

  /** The product of the factors with their exponents, times the numeric part. */
  private static IExpr commonDenominator(java.util.List<DenominatorFactor> factors,
      IRational numericPart) {
    IASTAppendable denominator = F.TimesAlloc(factors.size() + 1);
    if (!numericPart.isOne()) {
      denominator.append(numericPart);
    }
    for (DenominatorFactor factor : factors) {
      if (factor.exponent > 0) {
        IExpr base = factor.sameForm ? factor.base : factor.key;
        denominator.append(factor.exponent == 1 ? base : F.Power(base, F.ZZ(factor.exponent)));
      }
    }
    return denominator.oneIdentity1();
  }

  /**
   * Write the reduced denominator <code>reduced == denominator/g</code> as a product of the known
   * factors: the cancelled polynomial <code>g</code> is divided by the factors as often as it goes,
   * which lowers their exponents. A factor which does not divide what is left of <code>g</code> is
   * factored once (it may be a power or a product itself).
   *
   * @return {@link F#NIL} if something of <code>g</code> is left which is not a number
   */
  private static @AllowNIL IExpr attributeToFactors(IExpr reduced, IExpr denominator,
      java.util.List<DenominatorFactor> factors, IRational numericPart, EvalEngine engine) {
    if (reduced.isNumber()) {
      IRational numeric = reduced.isRational() ? (IRational) reduced : null;
      if (numeric == null) {
        return F.NIL;
      }
      for (DenominatorFactor factor : factors) {
        factor.exponent = 0;
      }
      return commonDenominator(factors, numeric);
    }
    IExpr g = exactQuotient(denominator, reduced, engine);
    if (g.isNIL()) {
      return F.NIL;
    }
    java.util.List<DenominatorFactor> remaining =
        new java.util.ArrayList<DenominatorFactor>(factors);
    boolean factoredOnce = false;
    while (!g.isNumber()) {
      boolean divided = false;
      for (DenominatorFactor factor : remaining) {
        IExpr base = factor.sameForm ? factor.base : factor.key;
        while (factor.exponent > 0) {
          IExpr quotient = exactQuotient(g, base, engine);
          if (quotient.isNIL()) {
            break;
          }
          g = quotient;
          factor.exponent--;
          divided = true;
        }
      }
      if (!divided) {
        if (factoredOnce) {
          return F.NIL;
        }
        factoredOnce = true;
        // a factor may be a product or a power, which the cancelled polynomial shares only in part
        java.util.List<DenominatorFactor> split = new java.util.ArrayList<DenominatorFactor>();
        for (DenominatorFactor factor : remaining) {
          IExpr base = factor.sameForm ? factor.base : factor.key;
          if (factor.exponent == 0 || !base.isPlus() || base.leafCount() > 400) {
            split.add(factor);
            continue;
          }
          IExpr factored = engine.evalQuiet(F.Factor(base));
          if (factored.equals(base) || !(factored.isTimes() || factored.isPower())) {
            split.add(factor);
            continue;
          }
          IAST product = factored.isTimes() ? (IAST) factored : F.Times(factored);
          for (int j = 1; j <= product.argSize(); j++) {
            IExpr part = product.get(j);
            if (part.isRational()) {
              numericPart = numericPart.multiply(((IRational) part).powerRational(factor.exponent));
              continue;
            }
            IExpr partBase = part.isPower() ? part.base() : part;
            int partExponent = part.isPower() ? part.exponent().toIntDefault() : 1;
            if (partExponent <= 0 || !isPolynomialInItsVariables(partBase)) {
              return F.NIL;
            }
            split.add(new DenominatorFactor(partBase, partBase, partExponent * factor.exponent));
          }
        }
        remaining = split;
        if (remaining.size() == factors.size() && remaining.containsAll(factors)) {
          return F.NIL;
        }
      }
    }
    if (!g.isRational()) {
      return F.NIL;
    }
    return commonDenominator(remaining, numericPart.divideBy((IRational) g));
  }

  /**
   * The quotient of the polynomials <code>p</code> and <code>q</code> if <code>q</code> divides
   * <code>p</code>, else {@link F#NIL}.
   */
  private static @AllowNIL IExpr exactQuotient(IExpr p, IExpr q, EvalEngine engine) {
    if (q.isNumber()) {
      return q.isZero() ? F.NIL : engine.evaluate(F.Divide(p, q));
    }
    IAST variables = new VariablesSet(q).getVarList();
    if (variables.argSize() == 0) {
      return F.NIL;
    }
    IExpr quotientRemainder =
        engine.evalQuiet(F.PolynomialQuotientRemainder(p, q, variables.arg1()));
    if (quotientRemainder.isList2() && quotientRemainder.second().isZero()) {
      IExpr quotient = quotientRemainder.first();
      // a quotient like x+1/y is no polynomial although its structure is one
      return quotient.isNumber() || isPolynomialInItsVariables(quotient) ? quotient : F.NIL;
    }
    return F.NIL;
  }

  public static void togetherPlusArg(IExpr x, int i, IASTAppendable numerator,
      IASTAppendable denominator, boolean[] evaled) {
    if (x.isFraction()) {
      numerator.append(i, ((IFraction) x).numerator());
      denominator.append(i, ((IFraction) x).denominator());
    } else if (x.isComplex()) {
      IRational re = ((IComplex) x).getRealPart();
      IRational im = ((IComplex) x).getImaginaryPart();
      if (re.isFraction() || im.isFraction()) {
        numerator.append(i, re.numerator().times(im.denominator())
            .plus(im.numerator().times(re.denominator()).times(F.CI)));
        denominator.append(i, re.denominator().times(im.denominator()));
      } else {
        numerator.append(i, x);
        denominator.append(i, F.C1);
      }
    } else {
      Optional<IExpr[]> fractionalParts = fractionalParts(x, false);
      if (fractionalParts.isPresent()) {
        IExpr numer = fractionalParts.get()[0];
        IExpr denom = fractionalParts.get()[1];
        numerator.append(i, numer);
        if (!denom.isOne()) {
          evaled[0] = true;
        }
        denominator.append(i, denom);
      } else {
        numerator.append(i, x);
        denominator.append(i, F.C1);
      }
    }
  }

  public static void togetherPlusNumeratorArg(IExpr xarg, int position, IASTAppendable numerator,
      IASTAppendable denominator, IAST plusAST) {
    // most denominators are 1
    IASTAppendable ni = F.TimesAlloc(F.allocMin32(plusAST));
    ni.append(xarg);
    for (int j = 1; j < plusAST.size(); j++) {
      if (position == j) {
        continue;
      }
      final IExpr arg = denominator.get(j);
      if (!arg.isOne()) {
        ni.append(arg);
      }
    }
    numerator.set(position, ni.oneIdentity1());
  }

  public static @AllowNIL IExpr togetherPlusTimesPower(final IAST ast, EvalEngine engine) {
    if (ast.isPlus()) {
      IAST result = togetherForEach(ast, engine);
      if (result.isPresent()) {
        IExpr together = togetherPlus(result, engine);
        if (together.isPresent()) {
          return together;
        }
        // a fraction whose denominator cancelled is a product of polynomials now; the sum was
        // expanded before, so this term is multiplied out too: a+2*(x-1)*(x-y+1)/(2*x-2*y+2) is
        // -1+a+x and not a+(-1+x)
        IASTMutable expanded = F.NIL;
        for (int i = 1; i < result.size(); i++) {
          IExpr term = result.get(i);
          if (term.isTimes() && term.exists(IExpr::isPlus)
              && !term.exists(f -> f.isPower() && f.exponent().isNegative())) {
            if (expanded.isNIL()) {
              expanded = result.copy();
            }
            expanded.set(i, F.evalExpand(term));
          }
        }
        return expanded.isPresent() ? engine.evaluate(expanded) : result;
      }
      return togetherPlus(ast, engine);
    } else if (ast.isTimes() || ast.isPower()) {
      try {
        IASTMutable result = F.NIL;
        if (ast.isTimes()) {
          result = togetherForEach(ast, engine);
        } else {
          // Power
          result = togetherPower(ast, result, engine);
        }
        if (result.isPresent()) {
          IExpr temp = engine.evaluate(result);
          if (temp.isTimes() || temp.isPower()) {
            return cancelFractionalParts(temp).orElse(temp);
          }
          return temp;
        }
        return cancelFractionalParts(ast);
      } catch (JASConversionException jce) {
        // could not convert to polynomial
        if (Config.DEBUG) {
          jce.printStackTrace();
        }
      }
    }
    return F.NIL;
  }

  public static IASTMutable togetherPower(final IAST ast, IASTMutable result, EvalEngine engine) {
    if (ast.arg1().isAST()) {
      IExpr temp = togetherNull((IAST) ast.arg1(), engine);
      if (temp.isPresent()) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        // (p/q)^n == (q/p)^(-n) needs integer n, or a p/q that's known to be positive: for
        // fractional n the principal branches differ by Exp(-2*Pi*I*n) whenever p/q is a
        // negative real, so e.g. 1/Sqrt(-e/d) must not be rewritten to Sqrt(-d/e).
        if (ast.arg2().isNegative() && temp.isTimes()
            && (ast.arg2().isInteger() || temp.isPositiveResult())) {
          Optional<IExpr[]> fractionalParts = fractionalPartsRational(temp, false, true);
          if (fractionalParts.isPresent()) {
            IExpr[] parts = fractionalParts.get();
            result.set(1, F.Divide(parts[1], parts[0]));
            result.set(2, ast.arg2().negate());
          } else {
            result.set(1, temp);
          }
        } else {
          result.set(1, temp);
        }
      }
    }
    return result;
  }

  /**
   * Proactively find and merge fractional roots like c1*X^p + c2*Y^p where X * Y == 1. Rewrites to:
   * (c1 * X^(2p) + c2) / X^p
   */
  private static @AllowNIL IExpr tryMergeFractionalRoots(IAST plusAST, EvalEngine engine) {
    int size = plusAST.argSize();
    if (size < 2)
      return F.NIL;

    // the parts of each term once, not once for each pair
    IExpr[][] parts = new IExpr[size + 1][];
    for (int i = 1; i <= size; i++) {
      parts[i] = extractFractionalPower(plusAST.get(i));
    }
    for (int i = 1; i <= size; i++) {
      // quadratic in the number of terms, and without the evaluation loop which would see a time
      // limit
      engine.checkTimeLimit();
      IExpr[] part1 = parts[i];
      if (part1 == null) {
        continue;
      }
      for (int j = i + 1; j <= size; j++) {
        IExpr[] part2 = parts[j];
        if (part2 == null)
          continue;

        IExpr c1 = part1[0];
        IExpr x = part1[1];
        IExpr p = part1[2];

        IExpr c2 = part2[0];
        IExpr y = part2[1];
        IExpr q = part2[2];

        // Ensure the fractional powers match
        if (!p.equals(q))
          continue;
        if (x.isNumber()) {
          // a merged numeric radical evaluates back: (7/3*a+b)/Sqrt(7/3) is Sqrt(3/7)*(7/3*a+b),
          // which expands to the sum again
          continue;
        }

        // Check if X and Y are reciprocals (X * Y == 1)
        IExpr product = engine.evaluate(F.Cancel(F.Times(x, y)));
        if (product.isOne()) {
          // The merge below replaces c2*Y^p by c2/X^p, so Y^p and X^(-p) have to be the same
          // number. X*Y == 1 does not say that: on the principal branch (1/X)^p and X^(-p) differ
          // by Exp(-2*Pi*I*p) whenever X is a negative real. X == Y == -1 is such a case, and it
          // is not an exotic one - it is what the cube roots in an Airy solution look like - so
          // c1*(-1)^(1/3) + c2*(-1)^(1/3) used to come back with the second coefficient replaced
          // by its complex conjugate, a wrong value rather than a wrong form.
          IExpr difference = engine.evaluate(F.Subtract(F.Power(y, p), F.Power(x, F.Negate(p))));
          if (!difference.isZero()) {
            continue;
          }
          // Merge: (c1 * X^(2p) + c2) / X^p
          IExpr x2p = engine.evaluate(F.Power(x, F.Times(F.C2, p)));
          IExpr mergedNumerator = engine.evaluate(F.Plus(F.Times(c1, x2p), c2));
          IExpr mergedDenominator = engine.evaluate(F.Power(x, p));

          IExpr mergedTerm = F.Times(mergedNumerator, F.Power(mergedDenominator, F.CN1));

          // Replace the two terms in the Plus AST
          IASTAppendable newPlus = plusAST.removePositionsAtCopy(new int[] {i, j}, 2);
          newPlus.append(engine.evaluate(mergedTerm));

          // Return the evaluated AST, triggering further Together passes if needed
          return S.Together.of(engine, newPlus.oneIdentity0());
        }
      }
    }
    return F.NIL;
  }

  private AlgebraUtil() {
    // private constructor to avoid instantiation
  }

}
