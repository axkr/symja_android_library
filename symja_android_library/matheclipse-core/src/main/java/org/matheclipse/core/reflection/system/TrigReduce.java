package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import static org.matheclipse.core.expression.F.Cos;
import static org.matheclipse.core.expression.F.Cosh;
import static org.matheclipse.core.expression.F.Sin;
import static org.matheclipse.core.expression.F.Sinh;
import static org.matheclipse.core.expression.F.x_;
import static org.matheclipse.core.expression.F.y_;
import static org.matheclipse.core.expression.S.x;
import static org.matheclipse.core.expression.S.y;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.hash.HashedOrderlessMatcher;
import org.matheclipse.core.patternmatching.hash.HashedOrderlessMatcherPlus;
import org.matheclipse.core.visit.VisitorExpr;

/**
 *
 *
 * <pre>
 * TrigReduce(expr)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * rewrites products and powers of trigonometric functions in <code>expr</code> in terms of
 * trigonometric functions with combined arguments.
 *
 * </blockquote>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; TrigReduce(2*Sin(x)*Cos(y))
 * Sin(-y+x)+Sin(y+x)
 * </pre>
 */
public class TrigReduce extends AbstractEvaluator {
  // don't use HashedOrderlessMatcherTimes - powers of trig functions are handled separately
  private static final HashedOrderlessMatcher TIMES_MATCHER = new HashedOrderlessMatcher();

  private static final HashedOrderlessMatcher PLUS_MATCHER = new HashedOrderlessMatcherPlus();

  public TrigReduce() {}

  static class TrigReduceVisitor extends VisitorExpr {
    final EvalEngine fEngine;

    /**
     * The head which wraps the products that the rules for sums like <code>Cot(x)+Cot(y)</code>
     * gave: they are final forms, which the later passes of the loop in
     * {@link TrigReduce#trigReduce(IExpr, EvalEngine)} don't rewrite again. Only these products are
     * wrapped, an equal product elsewhere in the expression is reduced as usual.
     */
    final ISymbol fFinal = F.Dummy("TrigReduceFinal");

    public TrigReduceVisitor(EvalEngine engine) {
      super();
      fEngine = engine;
    }

    @Override
    public IExpr visit(IASTMutable ast) {
      if (ast.isPlus()) {
        IAST result = PLUS_MATCHER.evaluate(ast, fEngine);
        if (result.isPresent()) {
          IExpr evaluated = fEngine.evaluate(result);
          if (evaluated.isPlus()) {
            return ((IAST) evaluated).map(this::finalProduct);
          }
          return finalProduct(evaluated);
        }
      } else if (ast.head() == fFinal) {
        return F.NIL;
      } else if (ast.isTimes()) {
        IExpr temp = visitTimes(ast);
        if (temp.isPresent()) {
          return temp;
        }
      } else if (ast.isPower()) {
        if (ast.base().isAST()) {
          IExpr temp = visitPower(ast);
          if (temp.isPresent()) {
            return temp;
          }
        }
      }
      return visitAST(ast);
    }

    private IExpr visitPower(IASTMutable ast) {
      int n = ast.exponent().toIntDefault();
      if (n > 1) {
        IAST base = (IAST) ast.base();
        if (base.isCos()) {
          return powerCos(base.arg1(), n);
        } else if (base.isCosh()) {
          return powerCosh(base.arg1(), n);
        } else if (base.isSinh()) {
          return powerSinh(base.arg1(), n);
        } else if (base.isSin()) {
          return powerSin(base.arg1(), n);
        } else if (base.isAST(S.Cot, 2)) {
          IExpr trigReduceSinPower = powerSin(base.arg1(), n);
          IExpr trigReduceCosPower = powerCos(base.arg1(), n);
          return F.Times(trigReduceCosPower, F.Power(trigReduceSinPower, F.CN1));
        } else if (base.isTan()) {
          IExpr trigReduceSinPower = powerSin(base.arg1(), n);
          IExpr trigReduceCosPower = powerCos(base.arg1(), n);
          return F.Times(trigReduceSinPower, F.Power(trigReduceCosPower, F.CN1));
        } else if (base.isAST(S.Csc, 2)) {
          IExpr trigReduceSinPower = powerSin(base.arg1(), n);
          return F.Power(trigReduceSinPower, F.CN1);
        } else if (base.isAST(S.Sec, 2)) {
          IExpr trigReduceCosPower = powerCos(base.arg1(), n);
          return F.Power(trigReduceCosPower, F.CN1);
        } else if (base.isAST(S.Coth, 2)) {
          IExpr trigReduceSinhPower = powerSinh(base.arg1(), n);
          IExpr trigReduceCoshPower = powerCosh(base.arg1(), n);
          return F.Times(trigReduceCoshPower, F.Power(trigReduceSinhPower, F.CN1));
        } else if (base.isAST(S.Csch, 2)) {
          IExpr trigReduceSinhPower = powerSinh(base.arg1(), n);
          return F.Power(trigReduceSinhPower, F.CN1);
        } else if (base.isAST(S.Sech, 2)) {
          IExpr trigReduceCoshPower = powerCosh(base.arg1(), n);
          return F.Power(trigReduceCoshPower, F.CN1);
        } else if (base.isTanh()) {
          IExpr trigReduceSinhPower = powerSinh(base.arg1(), n);
          IExpr trigReduceCoshPower = powerCosh(base.arg1(), n);
          return F.Times(trigReduceSinhPower, F.Power(trigReduceCoshPower, F.CN1));
        }
      }
      return F.NIL;
    }

    private IExpr visitTimes(IASTMutable ast) {
      if (ast.arg1().isFraction() && ast.argSize() > 2) {
        // reduce the product without its fractional factor
        IExpr temp = visitTimes(ast.removeAtCopy(1));
        if (temp.isPresent()) {
          return F.evalExpand(F.Times(ast.arg1(), temp));
        }
        return F.NIL;
      }
      IExpr reciprocal = reduceReciprocalProduct(ast);
      if (reciprocal.isPresent()) {
        return reciprocal;
      }
      IExpr quotient = reduceQuotientPair(ast);
      if (quotient.isPresent()) {
        return quotient;
      }
      IBuiltInSymbol head = S.Times;
      IAST flattened = TrigExpand.rewriteCircularHyperbolicOrderless(ast, head);
      if (flattened.isTimes()) {
        IExpr[] fractionParts = AlgebraUtil.numeratorDenominator(flattened, false, fEngine);
        if (fractionParts != null) {
          boolean evaled = false;
          IExpr p0 = fractionParts[0];
          if (fractionParts[0].isTimes()) {
            IExpr temp = timesMatcherEvalLoop((IAST) fractionParts[0]);
            if (temp.isPresent()) {
              p0 = temp;
              evaled = true;
            }
          }
          IExpr p1 = fractionParts[1];
          if (fractionParts[1].isTimes()) {
            IExpr temp = timesMatcherEvalLoop((IAST) fractionParts[1]);
            if (temp.isPresent()) {
              p1 = temp;
              evaled = true;
            }
          }
          if (evaled) {
            return F.Divide(p0, p1);
          }
        }
      }
      return F.NIL;
    }

    /**
     * Reduce a product of two quotient functions <code>Tan, Cot, Tanh, Coth</code> to a quotient of
     * reduced numerators and denominators: <code>Tan(x)*Tan(y)</code> becomes
     * <code>(Cos(x-y)-Cos(x+y))/(Cos(x-y)+Cos(x+y))</code>.
     *
     * @param ast a {@link S#Times} expression
     * @return {@link F#NIL} if the product contains less than two quotient functions
     */
    private IExpr reduceQuotientPair(IAST ast) {
      int first = -1;
      for (int i = 1; i < ast.size(); i++) {
        if (ast.get(i).isAST1()
            && ast.get(i).isFunctionID(ID.Tan, ID.Cot, ID.Tanh, ID.Coth)) {
          if (first < 0) {
            first = i;
          } else {
            IAST a = (IAST) ast.get(first);
            IAST b = (IAST) ast.get(i);
            IExpr numerator = TIMES_MATCHER.evaluate(
                F.Times(quotientPart(a, true), quotientPart(b, true)), fEngine);
            IExpr denominator = TIMES_MATCHER.evaluate(
                F.Times(quotientPart(a, false), quotientPart(b, false)), fEngine);
            if (numerator.isPresent() && denominator.isPresent()) {
              IASTMutable result = ast.copy();
              result.set(first, numerator);
              result.set(i, F.Power(denominator, F.CN1));
              return result;
            }
            return F.NIL;
          }
        }
      }
      return F.NIL;
    }

    /**
     * Reduce a product with reciprocal factors <code>Sec, Csc, Sech, Csch</code>: the numerator and
     * the denominator are reduced on their own. A denominator which reduces to a multiple of one
     * function goes back into the numerator as the reciprocal function:
     * <code>Sec(x)*Csc(x)</code> becomes <code>2*Csc(2*x)</code>, <code>Sec(x)^2*Sin(x)</code>
     * becomes <code>2*Sin(x)/(1+Cos(2*x))</code>.
     *
     * @param ast a {@link S#Times} expression
     * @return {@link F#NIL} if the product has no reciprocal factor or doesn't change
     */
    private @AllowNIL IExpr reduceReciprocalProduct(IAST ast) {
      IASTAppendable numerator = F.TimesAlloc(ast.argSize());
      IASTAppendable denominator = F.TimesAlloc(ast.argSize());
      boolean hasReciprocal = false;
      for (int i = 1; i < ast.size(); i++) {
        IExpr factor = ast.get(i);
        IExpr base = factor;
        IExpr exponent = F.C1;
        if (factor.isPower()) {
          base = factor.base();
          exponent = factor.exponent();
        }
        if (base.isAST1() && exponent.isInteger() && exponent.isPositive()) {
          IExpr arg = base.first();
          switch (base.headID()) {
            case ID.Sec:
              hasReciprocal = true;
              denominator.append(F.Power(F.Cos(arg), exponent));
              continue;
            case ID.Csc:
              hasReciprocal = true;
              denominator.append(F.Power(F.Sin(arg), exponent));
              continue;
            case ID.Sech:
              hasReciprocal = true;
              denominator.append(F.Power(F.Cosh(arg), exponent));
              continue;
            case ID.Csch:
              hasReciprocal = true;
              denominator.append(F.Power(F.Sinh(arg), exponent));
              continue;
            case ID.Tan:
            case ID.Cot:
            case ID.Tanh:
            case ID.Coth:
              numerator.append(F.Power(quotientPart((IAST) base, true), exponent));
              denominator.append(F.Power(quotientPart((IAST) base, false), exponent));
              continue;
            default:
              break;
          }
        }
        numerator.append(factor);
      }
      if (!hasReciprocal) {
        return F.NIL;
      }
      IExpr numeratorExpr = fEngine.evaluate(numerator.oneIdentity1());
      IExpr denominatorExpr = fEngine.evaluate(denominator.oneIdentity1());
      IExpr num = trigReduce(numeratorExpr, fEngine);
      IExpr den = trigReduce(denominatorExpr, fEngine);
      if (num.equals(numeratorExpr) && den.equals(denominatorExpr)) {
        // neither side reduces: Cos(y)*Sec(x) stays as it is
        return F.NIL;
      }
      IExpr result = singleFunctionQuotient(num, den);
      if (result.isNIL()) {
        // clear the fractions of both sides; a common denominator by Together would rewrite the
        // reduced functions again
        IExpr[] n = clearDenominators(num);
        IExpr[] d = clearDenominators(den);
        result = fEngine.evaluate(F.Times(n[0], d[1], F.Power(F.Times(d[0], n[1]), F.CN1)));
      }
      return result.equals(ast) ? F.NIL : result;
    }

    /**
     * <code>{e*l, l}</code> for the least common multiple <code>l</code> of the denominators of the
     * rational coefficients of the terms of <code>e</code>.
     */
    private IExpr[] clearDenominators(IExpr e) {
      IInteger lcm = F.C1;
      IAST terms = e.isPlus() ? (IAST) e : F.list(e);
      for (IExpr term : terms) {
        IExpr coefficient = term.isTimes() ? term.first() : term;
        if (coefficient.isRational()) {
          lcm = lcm.lcm(((IRational) coefficient).denominator());
        }
      }
      if (lcm.isOne()) {
        return new IExpr[] {e, F.C1};
      }
      return new IExpr[] {fEngine.evaluate(F.Expand(F.Times(lcm, e))), lcm};
    }

    /**
     * <code>num/(c*f(a))</code> as <code>num*g(a)/c</code> for one function <code>f</code> of
     * <code>Cos, Sin, Cosh, Sinh</code> and its reciprocal <code>g</code>.
     *
     * @return {@link F#NIL} if the denominator isn't such a multiple
     */
    private @AllowNIL IExpr singleFunctionQuotient(IExpr num, IExpr den) {
      IExpr constant = F.C1;
      IExpr function = den;
      if (den.isTimes() && den.first().isNumber() && den.argSize() == 2) {
        constant = den.first();
        function = den.second();
      }
      if (!function.isAST1()) {
        return F.NIL;
      }
      IExpr arg = function.first();
      IExpr reciprocal;
      switch (function.headID()) {
        case ID.Cos:
          reciprocal = F.Sec(arg);
          break;
        case ID.Sin:
          reciprocal = F.Csc(arg);
          break;
        case ID.Cosh:
          reciprocal = F.Sech(arg);
          break;
        case ID.Sinh:
          reciprocal = F.Csch(arg);
          break;
        default:
          return F.NIL;
      }
      return fEngine.evaluate(F.Divide(F.Times(num, reciprocal), constant));
    }

    /** A product of a sum rule's result, wrapped as a final form; other terms as they are. */
    private IExpr finalProduct(IExpr term) {
      return term.isTimes() ? F.unaryAST1(fFinal, term) : term;
    }

    /** The numerator or denominator function of <code>Tan, Cot, Tanh, Coth</code>. */
    private static IExpr quotientPart(IAST quotient, boolean numerator) {
      IExpr arg = quotient.arg1();
      switch (quotient.headID()) {
        case ID.Tan:
          return numerator ? F.Sin(arg) : F.Cos(arg);
        case ID.Cot:
          return numerator ? F.Cos(arg) : F.Sin(arg);
        case ID.Tanh:
          return numerator ? F.Sinh(arg) : F.Cosh(arg);
        default:
          return numerator ? F.Cosh(arg) : F.Sinh(arg);
      }
    }

    private IExpr timesMatcherEvalLoop(IAST ast) {
      IExpr temp = TIMES_MATCHER.evaluate(ast, fEngine);
      if (temp.isNIL()) {
        return F.NIL;
      }
      if (!temp.isTimes()) {
        return temp;
      }

      IAST result = (IAST) temp;
      while (result.isPresent()) {
        temp = TIMES_MATCHER.evaluate(result, fEngine);
        if (temp.isNIL()) {
          return result;
        }
        if (temp.isTimes()) {
          result = (IAST) temp;
        } else {
          return temp;
        }
      }
      return F.NIL;
    }

    private IExpr powerCos(IExpr x, int i) {
      return powerCosLike(S.Cos, x, i);
    }

    private IExpr powerCosh(IExpr x, int i) {
      return powerCosLike(S.Cosh, x, i);
    }

    /**
     * Reduce <code>head(x)^i</code> for <code>head</code> {@link S#Cos} or {@link S#Cosh}, which
     * expand with the same binomial sum.
     */
    private IExpr powerCosLike(IBuiltInSymbol head, IExpr x, int i) {
      IInteger n = F.ZZ(i);
      IExpr result = F.NIL;
      if (n.isEven()) {
        int mi = i / 2;
        IInteger m = F.ZZ(mi);
        // Sum(Binomial(n,k)*head((-2*k+n)*x),{k,0,-1+m})+Binomial(n,m)/2
        IExpr sum = F.sum(k -> F.Times(F.Binomial(n, k),
            // CPD-OFF power-reduction formulas differ in sign
            F.unaryAST1(head, F.Times(F.Plus(F.Times(F.CN2, k), n), x))), 0, mi - 1);
        result = F.Plus(sum, F.Times(F.C1D2, F.Binomial(n, m)));
      } else {
        // odd case
        int mi = (i - 1) / 2;
        // CPD-ON
        // Sum(Binomial(n,k)*head((-2*k+n)*x),{k,0,m})
        result = F.sum(k -> F.Times(F.Binomial(n, k),
            F.unaryAST1(head, F.Times(F.Plus(F.Times(F.CN2, k), n), x))), 0, mi);
      }
      return scaleByPowerOfTwo(result, i);
    }

    /** <code>sum/2^(i-1)</code>, evaluated. */
    private IExpr scaleByPowerOfTwo(IExpr sum, int i) {
      IRational inverse = F.C2.powerRational(i - 1).inverse();
      return fEngine.evaluate(F.Times(inverse, sum));
    }

    private IExpr powerSin(IExpr x, int i) {
      IInteger n = F.ZZ(i);
      IExpr result = F.NIL;
      if (n.isEven()) {
        int mi = i / 2;
        IInteger m = F.ZZ(mi);
        // Sum(Binomial(n,k)/(-1)^(k-m)*Cos((-2*k+n)*x),{k,0,-1+m})+(-1)^m/2*Binomial(n,m)
        IExpr sum = F.sum(k -> F.Times(F.Power(-1, F.Plus(F.Negate(k), m)), F.Binomial(n, k),
            // CPD-OFF power-reduction formulas differ in sign
            F.Cos(F.Times(F.Plus(F.Times(F.CN2, k), n), x))), 0, mi - 1);
        result = F.Plus(sum, F.Times(F.C1D2, F.Binomial(n, m)));
      } else {
        // odd case
        int mi = (i - 1) / 2;
        // CPD-ON
        IInteger m = F.ZZ(mi);
        // Sum(Binomial(n,k)/(-1)^(k-m)*Sin((-2*k+n)*x),{k,0,m})
        result = F.sum(k -> F.Times(F.Power(-1, F.Plus(F.Negate(k), m)), F.Binomial(n, k),
            F.Sin(F.Times(F.Plus(F.Times(F.CN2, k), n), x))), 0, mi);
      }
      return scaleByPowerOfTwo(result, i);
    }

    private IExpr powerSinh(IExpr x, int i) {
      IInteger n = F.ZZ(i);
      IExpr result = F.NIL;
      if (n.isEven()) {
        int mi = i / 2;
        IInteger m = F.ZZ(mi);
        // Sum((-1)^k*Binomial(n,k)*Cosh((-2*k+n)*x),{k,0,-1+m})+(-1)^m/2*Binomial(n,m)
        IExpr sum = F.sum(k -> F.Times(F.Power(-1, k), F.Binomial(n, k),
            F.Cosh(F.Times(F.Plus(F.Times(F.CN2, k), n), x))), 0, mi - 1);
        result = F.Plus(sum, F.Times(F.C1D2, F.Power(-1, m), F.Binomial(n, m)));
      } else {
        // odd case
        int mi = (i - 1) / 2;
        IInteger m = F.ZZ(mi);
        // Sum((-1)^k*Binomial(n,k)*Sinh((-2*k+n)*x),{k,0,m})
        result = F.sum(k -> F.Times(F.Power(-1, k), F.Binomial(n, k),
            F.Sinh(F.Times(F.Plus(F.Times(F.CN2, k), n), x))), 0, mi);
      }
      return scaleByPowerOfTwo(result, i);
    }

  }

  /**
   * Transform products of trigonometric functions into &quot;linear form&quot;.
   *
   * <p>
   * <a href=
   * "http://en.wikipedia.org/wiki/List_of_trigonometric_identities#Product-to-sum_and_sum-to-product_identities"
   * >List of trigonometric identities - Product-to-sum and sum-to-product identities</a>
   */
  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr temp = CompareUtil.threadListLogicEquationOperators(ast.arg1(), ast, 1);
    if (temp.isPresent()) {
      return temp;
    }

    return factorCommonReciprocal(trigReduceNormalized(ast.arg1(), engine), engine);
  }

  public static IExpr trigReduce(IExpr temp, EvalEngine engine) {
    IExpr result = temp;
    if (result.isAST()) {
      TrigReduceVisitor trigReduceVisitor = new TrigReduceVisitor(engine);
      IExpr lastResult = result;
      while (temp.isPresent()) {
        result = temp;
        if (temp.isPower()) {
          result = F.evalExpand(temp);
        } else if (temp.isPlus()) {
          result = F.evalExpand(temp);
          lastResult = result;
        } else if (temp.isTimes()) {
          if (temp.first().isNumber()) {
            result = F.Times(temp.first(), F.evalExpand(temp.rest()));
          } else {
            result = F.evalExpand(temp);
          }
        }

        temp = result.accept(trigReduceVisitor);
        if (temp.isPresent()) {
          lastResult = temp;
          result = temp;
        }
      }
      final ISymbol finalHead = trigReduceVisitor.fFinal;
      lastResult = lastResult
          .replaceAll(x -> x.isAST(finalHead, 2) ? x.first() : F.NIL).orElse(lastResult);
      return expandDenominator(engine.evaluate(lastResult), engine);
    }
    return result;
  }

  /**
   * Expand multiples of sums in a sum and a sum in the denominator: the loop expands only the top
   * level, a reduced denominator like <code>1/2*(-1+Cos(2*x))+1/2*(1+Cos(2*x))</code> of
   * <code>Tan(2*x)</code> collapses only when expanded.
   */
  /** Whether <code>expr</code> contains a trigonometric or hyperbolic function. */
  private static boolean hasTrig(IExpr expr) {
    return expr.has(x -> x.isTrigFunction() || x.isHyperbolicFunction(), true);
  }

  private static IExpr expandDenominator(IExpr expr, EvalEngine engine) {
    if (expr.isPlus()) {
      // multiples of reduced sums, like 1/2*(-Sin(2*x)+Sin(4*x))+1/2*(Sin(2*x)+Sin(4*x))
      if (((IAST) expr).exists(t -> t.isTimes() && t.first().isNumber() && t.argSize() == 2
          && t.second().isPlus() && hasTrig(t.second()))) {
        return F.evalExpand(expr);
      }
      return expr;
    }
    if (!expr.isTimes() && !expr.isPower()) {
      return expr;
    }
    IExpr denominator = engine.evaluate(F.Denominator(expr));
    if (!denominator.isPlus() || !hasTrig(denominator)) {
      return expr;
    }
    IExpr expanded = F.evalExpand(denominator);
    if (expanded.equals(denominator)) {
      return expr;
    }
    // the expanded products, like Cos(2*x)^2, reduce further
    expanded = trigReduce(expanded, engine);
    return engine.evaluate(F.Divide(F.Numerator(expr), expanded));
  }

  /**
   * {@link #trigReduce(IExpr, EvalEngine)} with distributed rational multiples of sums in the
   * arguments of the resulting functions.
   *
   * @param expr
   * @param engine
   * @return
   */
  static IExpr trigReduceNormalized(IExpr expr, EvalEngine engine) {
    return distributeArguments(trigReduce(expr, engine), engine);
  }

  /**
   * The largest cofactor of a common reciprocal which is written with one denominator: the expanded
   * numerator of a larger one grows without bound.
   */
  private static final int MAX_TOGETHER_LEAFCOUNT = 500;

  /**
   * Pull a reciprocal function like <code>Sec(y)</code> or a power of a sum with negative exponent,
   * which is a factor of all terms of the sum <code>expr</code>, out of the sum:
   * <code>Sec(y)*Sin(x-y)/2+Sec(y)*Sin(x+y)/2</code> becomes
   * <code>1/2*Sec(y)*(Sin(x-y)+Sin(x+y))</code>.
   *
   * @param expr
   * @param engine
   * @return
   */
  private static IExpr factorCommonReciprocal(IExpr expr, EvalEngine engine) {
    if (!expr.isPlus()) {
      return expr;
    }
    IAST plus = (IAST) expr;
    IExpr first = plus.arg1();
    IAST firstFactors = first.isTimes() ? (IAST) first : F.Times(first);
    for (IExpr factor : firstFactors) {
      if (isReciprocalFactor(factor)) {
        IASTAppendable rest = F.PlusAlloc(plus.argSize());
        for (IExpr term : plus) {
          if (term.equals(factor)) {
            rest.append(F.C1);
          } else if (term.isTimes() && ((IAST) term).indexOf(factor) > 0) {
            rest.append(((IAST) term).splice(((IAST) term).indexOf(factor)).oneIdentity1());
          } else {
            rest = F.NIL;
            break;
          }
        }
        if (rest.isPresent()) {
          return engine.evaluate(F.Times(factor,
              rest.leafCount() < MAX_TOGETHER_LEAFCOUNT ? F.Together(rest) : rest));
        }
      }
    }
    return expr;
  }

  private static boolean isReciprocalFactor(IExpr factor) {
    IExpr base = factor;
    if (factor.isPower()) {
      if (factor.base().isPlus()) {
        return factor.exponent().isNegative();
      }
      if (!factor.exponent().isPositive()) {
        return false;
      }
      base = factor.base();
    }
    return base.isAST1() && base.isFunctionID(ID.Sec, ID.Csc, ID.Sech, ID.Csch);
  }

  /**
   * Distribute rational multiples of sums in the arguments of trigonometric and hyperbolic
   * functions: <code>Cos(2*(x+y))</code> becomes <code>Cos(2*x+2*y)</code>. Symbolic multiples like
   * <code>Sin(a*(x+y))</code> are kept.
   *
   * @param expr
   * @param engine
   * @return
   */
  static IExpr distributeArguments(IExpr expr, EvalEngine engine) {
    IExpr result = expr.replaceAll(x -> {
      if (x.isAST1() && x.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot, ID.Sec, ID.Csc, ID.Sinh,
          ID.Cosh, ID.Tanh, ID.Coth, ID.Sech, ID.Csch)) {
        IExpr arg = x.first();
        IExpr distributed = distributeArgument(arg);
        if (distributed != arg) {
          return F.unaryAST1(x.head(), distributed);
        }
      }
      return F.NIL;
    });
    return result.isPresent() ? engine.evaluate(result) : expr;
  }

  private static IExpr distributeArgument(IExpr arg) {
    if (arg.isPlus()) {
      IAST plus = (IAST) arg;
      IASTMutable result = F.NIL;
      for (int i = 1; i < plus.size(); i++) {
        IExpr term = distributeArgument(plus.get(i));
        if (term != plus.get(i)) {
          if (result.isNIL()) {
            result = plus.copy();
          }
          result.set(i, term);
        }
      }
      return result.isPresent() ? result : arg;
    }
    if (arg.isTimes()) {
      IAST times = (IAST) arg;
      int sums = 0;
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        if (factor.isPlus()) {
          sums++;
        } else if (!factor.isRational()) {
          return arg;
        }
      }
      if (sums == 1) {
        return F.evalExpand(arg);
      }
    }
    return arg;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_1;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    PLUS_MATCHER.defineHashRule(F.Cot(x_), F.Cot(y_),
        // Csc(x)*Csc(y)*Sin(x+y)
        F.Times(F.Csc(x), F.Csc(y), F.Sin(F.Plus(x, y))));
    PLUS_MATCHER.defineHashRule(F.Cot(x_), F.Tan(y_),
        // Cos(x-y)*Csc(x)*Sec(y)
        F.Times(F.Cos(F.Subtract(x, y)), F.Csc(x), F.Sec(y)));
    PLUS_MATCHER.defineHashRule(F.Tan(x_), F.Tan(y_),
        // Sec(x)*Sec(y)*Sin(x+y)
        F.Times(F.Sec(x), F.Sec(y), F.Sin(F.Plus(x, y))));

    PLUS_MATCHER.defineHashRule(F.Coth(x_), F.Coth(y_),
        // Csch(x)*Csch(y)*Sinh(x+y)
        F.Times(F.Csch(x), F.Csch(y), F.Sinh(F.Plus(x, y))));
    PLUS_MATCHER.defineHashRule(F.Coth(x_), F.Tanh(y_),
        // Cosh(x+y)*Csch(x)*Sech(y)
        F.Times(F.Cosh(F.Plus(x, y)), F.Csch(x), F.Sech(y)));
    PLUS_MATCHER.defineHashRule(F.Tanh(x_), F.Tanh(y_),
        // Sech(x)*Sech(y)*Sinh(x+y)
        F.Times(F.Sech(x), F.Sech(y), F.Sinh(F.Plus(x, y))));

    TIMES_MATCHER.defineHashRule(Sin(x_), Cos(y_),
        // 1/2 * (Sin(x+y)+Sin(x-y))
        F.Times(F.C1D2, F.Plus(F.Sin(F.Plus(x, y)), F.Sin(F.Subtract(x, y)))));
    TIMES_MATCHER.defineHashRule(Cos(x_), Cos(y_),
        // 1/2 * (Cos(x+y)+Cos(x-y))
        F.Times(F.C1D2, F.Plus(F.Cos(F.Plus(x, y)), F.Cos(F.Subtract(x, y)))));
    TIMES_MATCHER.defineHashRule(Sin(x_), Sin(y_),
        // 1/2 * (Cos(x-y)-Cos(x+y))
        F.Times(F.C1D2, F.Subtract(F.Cos(F.Subtract(x, y)), F.Cos(F.Plus(x, y)))));

    TIMES_MATCHER.defineHashRule(Sinh(x_), Cosh(y_),
        // 1/2*(Sinh(x-y)+Sinh(x+y))
        F.Times(F.C1D2, F.Plus(F.Sinh(F.Subtract(x, y)), F.Sinh(F.Plus(x, y)))));
    TIMES_MATCHER.defineHashRule(Cosh(x_), Cosh(y_),
        // 1/2*(Cosh(x-y)+Cosh(x+y))
        F.Times(F.C1D2, F.Plus(F.Cosh(F.Subtract(x, y)), F.Cosh(F.Plus(x, y)))));
    TIMES_MATCHER.defineHashRule(Sinh(x_), Sinh(y_),
        // 1/2*(-Cosh(x-y)+Cosh(x+y))
        F.Times(F.C1D2, F.Plus(F.Negate(F.Cosh(F.Subtract(x, y))), F.Cosh(F.Plus(x, y)))));

    TIMES_MATCHER.defineHashRule(Sin(x_), Cosh(y_),
        // 1/2*(Sin(x-I*y)+Sin(x+I*y))
        F.Times(F.C1D2,
            F.Plus(F.Sin(F.Plus(x, F.Times(F.CNI, y))), F.Sin(F.Plus(x, F.Times(F.CI, y))))));
    TIMES_MATCHER.defineHashRule(Cos(x_), Cosh(y_),
        // 1/2*(Cos(x-I*y)+Cos(x+I*y))
        F.Times(F.C1D2,
            F.Plus(F.Cos(F.Plus(x, F.Times(F.CNI, y))), F.Cos(F.Plus(x, F.Times(F.CI, y))))));

    TIMES_MATCHER.defineHashRule(Sin(x_), Sinh(y_),
        // (-1/2)*I*(Cos(x-I*y)-Cos(x+I*y))
        F.Times(F.CN1D2, F.CI,
            F.Subtract(F.Cos(F.Plus(x, F.Times(F.CNI, y))), F.Cos(F.Plus(x, F.Times(F.CI, y))))));
    TIMES_MATCHER.defineHashRule(Cos(x_), Sinh(y_),
        // 1/2*I*(Sin(x-I*y)-Sin(x+I*y))
        F.Times(F.C1D2, F.CI,
            F.Subtract(F.Sin(F.Plus(x, F.Times(F.CNI, y))), F.Sin(F.Plus(x, F.Times(F.CI, y))))));
  }
}
