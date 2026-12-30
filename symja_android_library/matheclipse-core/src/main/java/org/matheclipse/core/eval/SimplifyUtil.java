package org.matheclipse.core.eval;

import org.hipparchus.complex.Complex;
import org.hipparchus.fraction.Fraction;
import org.matheclipse.core.annotation.AllowNIL;
import static org.matheclipse.core.expression.F.x_;
import static org.matheclipse.core.expression.F.y_;
import static org.matheclipse.core.expression.S.x;
import static org.matheclipse.core.expression.S.y;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.builtin.Algebra;
import org.matheclipse.core.builtin.AssumptionFunctions;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.AbstractAST;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.integrate.IntegrateTimeBudget;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBigNumber;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.numbertheory.KummerDenest;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.hash.HashedOrderlessMatcher;
import org.matheclipse.core.patternmatching.hash.HashedOrderlessMatcherPlus;
import org.matheclipse.core.patternmatching.hash.HashedOrderlessMatcherTimes;
import org.matheclipse.core.patternmatching.hash.HashedPatternRules;
import org.matheclipse.core.patternmatching.hash.HashedPatternRulesTimes;
import org.matheclipse.core.reflection.system.TrigExpand;
import org.matheclipse.core.sympy.simplify.GammaSimp;
import org.matheclipse.core.sympy.simplify.SqrtDenest;
import org.matheclipse.core.visit.AbstractVisitorBoolean;
import org.matheclipse.core.visit.AbstractVisitorLong;
import org.matheclipse.core.visit.VisitorExpr;

public class SimplifyUtil extends VisitorExpr {
  static class IsBasicExpressionVisitor extends AbstractVisitorBoolean {
    public IsBasicExpressionVisitor() {
      super();
    }

    @Override
    public boolean visit(IAST ast) {
      if (ast.isTimes() || ast.isPlus()) {
        // check the arguments
        return ast.forAll(x -> x.accept(this));
      }
      if (ast.isPowerInteger()) {
        // check the arguments
        return ast.base().accept(this);
      }
      return false;
    }

    @Override
    public boolean visit(IComplex element) {
      return true;
    }

    @Override
    public boolean visit(IComplexNum element) {
      return true;
    }

    @Override
    public boolean visit(IFraction element) {
      return true;
    }

    @Override
    public boolean visit(IInteger element) {
      return true;
    }

    @Override
    public boolean visit(INum element) {
      return true;
    }

    @Override
    public boolean visit(ISymbol symbol) {
      return true;
    }
  }
  /** Calculate the number of leaves in an AST */
  public static class LeafCountVisitor extends AbstractVisitorLong {
    int fHeadOffset;

    public LeafCountVisitor() {
      this(1);
    }

    public LeafCountVisitor(int hOffset) {
      fHeadOffset = hOffset;
    }

    @Override
    public long visit(IAST list) {
      long sum = 0;
      IAST ast = list;
      while (true) {
        final int last = ast.size() - 1;
        for (int i = fHeadOffset; i < last; i++) {
          sum += ast.get(i).accept(this);
        }
        if (last < fHeadOffset) {
          return sum;
        }
        final IExpr lastArg = ast.get(last);
        if (lastArg instanceof AbstractAST) {
          // a chain f(f(f(...))) is counted in a loop, not with one Java frame per level
          ast = (IAST) lastArg;
          continue;
        }
        return sum + lastArg.accept(this);
      }
    }

    @Override
    public long visit(IComplex element) {
      return element.leafCount();
    }

    @Override
    public long visit(IComplexNum element) {
      return element.leafCount();
    }

    @Override
    public long visit(IFraction element) {
      return element.leafCount();
    }
  }

  /**
   * Decides whether a candidate replaces the incumbent when both have the <b>same</b> complexity. A
   * candidate with strictly lower complexity always wins, independent of the policy.
   */
  public enum TiePolicy {
    /** Only a strictly lower complexity wins; ties keep the incumbent. */
    STRICT,
    /** Ties go to the candidate (the last equally good candidate offered wins). */
    ACCEPT,
    /**
     * Ties go to the candidate only if its head has the lower operator precedence, i.e. prefer
     * <code>Plus</code> (310) over <code>Times</code> (400) over <code>Power</code> (590).
     */
    HEAD_PRECEDENCE
  }

  public static class SimplifiedResult {
    IExpr result;

    long minCounter;

    final Function<IExpr, Long> complexityFunction;

    public SimplifiedResult(IExpr minExpr, Function<IExpr, Long> complexityFunction) {
      // this(minExpr, minExpr, complexityFunction);
      this.result = minExpr;
      this.complexityFunction = complexityFunction;
      this.minCounter = complexityFunction.apply(minExpr);
    }

    /**
     * Offer <code>candidate</code> as the new &ldquo;most simplified&rdquo; expression. It is
     * accepted if its complexity is lower than the incumbent's, or if the complexities tie and
     * <code>tiePolicy</code> lets the candidate through.
     *
     * @param candidate the rewritten expression to compare against the incumbent
     * @param tiePolicy how to break a complexity tie
     * @return <code>true</code> if <code>candidate</code> became the new result
     */
    public boolean offer(IExpr candidate, TiePolicy tiePolicy) {
      return offer(candidate, complexityFunction.apply(candidate), tiePolicy);
    }

    /**
     * Offer <code>candidate</code> with the complexity <code>counter</code> of the form it stands
     * for, which the evaluation may have rewritten: <code>-(Sqrt(2)*(-3+Sqrt(5)))</code> evaluates
     * to <code>Sqrt(2)*(3-Sqrt(5))</code>.
     *
     * @param candidate the rewritten expression to compare against the incumbent
     * @param counter the complexity to compare
     * @param tiePolicy how to break a complexity tie
     * @return <code>true</code> if <code>candidate</code> became the new result
     */
    public boolean offer(IExpr candidate, long counter, TiePolicy tiePolicy) {
      if (counter > this.minCounter) {
        return false;
      }
      if (counter == this.minCounter) {
        switch (tiePolicy) {
          case STRICT:
            return false;
          case HEAD_PRECEDENCE:
            if (candidate == this.result || !headPrecedenceWins(candidate, this.result)) {
              return false;
            }
            break;
          case ACCEPT:
          default:
            break;
        }
      }
      this.minCounter = counter;
      this.result = candidate;
      return true;
    }

    /**
     * Offer <code>candidate</code> with a tie-break that is only decided — and only computed — when
     * the complexities actually tie. Use this when the tie-break has to inspect the expression, so
     * that a possibly expensive test is not paid for on every offer.
     *
     * @param candidate the rewritten expression to compare against the incumbent
     * @param tieAccepts evaluated <b>only</b> on a complexity tie; <code>true</code> lets the
     *        candidate through
     * @return <code>true</code> if <code>candidate</code> became the new result
     */
    public boolean offerOnTie(IExpr candidate, BooleanSupplier tieAccepts) {
      final long counter = complexityFunction.apply(candidate);
      if (counter > this.minCounter) {
        return false;
      }
      if (counter == this.minCounter && !tieAccepts.getAsBoolean()) {
        return false;
      }
      this.minCounter = counter;
      this.result = candidate;
      return true;
    }

    /**
     * Return <code>true</code> if both expressions are {@link IExpr#isPlusTimesPower()} and
     * <code>candidate</code>'s head binds less tightly than <code>incumbent</code>'s.
     */
    private static boolean headPrecedenceWins(IExpr candidate, IExpr incumbent) {
      if (!candidate.isPlusTimesPower() || !incumbent.isPlusTimesPower()) {
        return false;
      }
      final int candidateID = candidate.headID();
      final int incumbentID = incumbent.headID();
      if (candidateID == incumbentID) {
        return false;
      }
      if (candidateID == ID.Plus && isFactoredPolynomial(incumbent)) {
        // a product of sums keeps a tie against its expansion: (-7+k)*(-5+k), not 35-12*k+k^2
        return false;
      }
      switch (candidateID) {
        case ID.Plus: // precedence 310
          return incumbentID == ID.Times // precedence 400
              || incumbentID == ID.Power; // precedence 590
        case ID.Times: // precedence 400
          return incumbentID == ID.Power; // precedence 590
        default:
          return false;
      }
    }

    /** A product of at least two sums which is a polynomial in one variable. */
    private static boolean isFactoredPolynomial(IExpr expr) {
      return expr.isTimes() && ((IAST) expr).count(IExpr::isPlus) >= 2
          && isUnivariatePolynomial(expr);
    }

    public boolean checkLess(IExpr expr) {
      return offer(expr, TiePolicy.STRICT);
    }

    public boolean checkLessEqual(IExpr expr) {
      return offer(expr, TiePolicy.ACCEPT);
    }

    public boolean checkLessPlusTimesPower(IExpr expr) {
      return offer(expr, TiePolicy.HEAD_PRECEDENCE);
    }

    public IExpr getResult() {
      return result;
    }
  }

  public static HashedOrderlessMatcherPlus PLUS_ORDERLESS_MATCHER =
      new HashedOrderlessMatcherPlus();

  public static final HashedOrderlessMatcherTimes TIMES_ORDERLESS_MATCHER = initTimesHashMatcher();

  static {
    // Cosh(x)+Sinh(x) -> Exp(x)
    PLUS_ORDERLESS_MATCHER.defineHashRule(new HashedPatternRules( //
        F.Cosh(x_), //
        F.Sinh(x_), //
        F.Exp(x), //
        false, //
        null, true));
    // Moved out of Arithmetic.Plus: WMA does not fold these during plain evaluation, only
    // under Simplify/FullSimplify. Unlike the complementary-angle pairs these may fire on part of
    // a larger sum — a+ArcTan(-2)+ArcTan(-1/2)+2/3 becomes 2/3+a-Pi/2 — because the matched terms
    // collapse to a constant, which is ordinary numeric simplification.
    // ArcTan(x)+ArcTan(1/x) == Pi/2 for positive x
    PLUS_ORDERLESS_MATCHER.defineHashRule(F.ArcTan(x_), F.ArcTan(y_), //
        F.CPiHalf, //
        F.And(F.Positive(x), F.Equal(y, F.Power(x, F.CN1))));
    // ArcTan(x) + ArcTan(y) == ArcTan((x+y)/(1-x*y)) for rational x, y with x*y < 1 - on that
    // domain the principal values add without a Pi correction. Subsumes the formerly hardcoded
    // pairs ArcTan(1/2)+ArcTan(1/3) == Pi/4 and ArcTan(1/3)+ArcTan(1/7) == ArcTan(1/2);
    // FullSimplify contracts the general sum the same way:
    // ArcTan(1/7)+ArcTan(1/9) == ArcTan(8/31).
    PLUS_ORDERLESS_MATCHER.defineHashRule(F.ArcTan(x_), F.ArcTan(y_), //
        F.ArcTan(F.Times(F.Plus(x, y), F.Power(F.Subtract(F.C1, F.Times(x, y)), F.CN1))), //
        F.And(F.Element(x, S.Rationals), F.Element(y, S.Rationals), F.Less(F.Times(x, y), F.C1)));
    // ArcTan(x) + ArcTan(y) == Pi + ArcTan((x+y)/(1-x*y)) for positive rational x, y with
    // x*y > 1, e.g. ArcTan(2)+ArcTan(3) == 3*Pi/4. Negative pairs need no rule of their own:
    // ArcTan is odd, so -ArcTan(2)-ArcTan(3) reaches the matcher as the pair (2,3) with a
    // common integer factor -1, which the Plus matcher strips and reapplies.
    PLUS_ORDERLESS_MATCHER.defineHashRule(F.ArcTan(x_), F.ArcTan(y_), //
        F.Plus(S.Pi,
            F.ArcTan(F.Times(F.Plus(x, y), F.Power(F.Subtract(F.C1, F.Times(x, y)), F.CN1)))), //
        F.And(F.Element(x, S.Rationals), F.Element(y, S.Rationals), F.Positive(x),
            F.Less(F.C1, F.Times(x, y))));
    // Erfc(x) + Erfc(-x) == 2
    PLUS_ORDERLESS_MATCHER.defineHashRule(F.Erfc(x_), F.Erfc(y_), //
        F.C2, //
        F.Equal(F.Plus(x, y), F.C0));
  }

  /**
   * The right-hand-side of a Pythagorean identity <code>c + s*f(x)^2 -&gt; +/- g(x)^2</code>: the
   * head <code>g</code> to rewrite the squared function to, and whether that square is negated.
   */
  private static final class PythagoreanIdentity {
    final IBuiltInSymbol resultHead;

    final boolean negate;

    PythagoreanIdentity(IBuiltInSymbol resultHead, boolean negate) {
      this.resultHead = resultHead;
      this.negate = negate;
    }
  }

  /** <code>1 + f(x)^2</code>, keyed by the {@link ID} of <code>f</code>. */
  private static final Map<Integer, PythagoreanIdentity> ONE_PLUS_SQUARE = new HashMap<>();

  /** <code>1 - f(x)^2</code>, keyed by the {@link ID} of <code>f</code>. */
  private static final Map<Integer, PythagoreanIdentity> ONE_MINUS_SQUARE = new HashMap<>();

  /** <code>-1 + f(x)^2</code>, keyed by the {@link ID} of <code>f</code>. */
  private static final Map<Integer, PythagoreanIdentity> MINUS_ONE_PLUS_SQUARE = new HashMap<>();

  /** <code>-1 - f(x)^2</code>, keyed by the {@link ID} of <code>f</code>. */
  private static final Map<Integer, PythagoreanIdentity> MINUS_ONE_MINUS_SQUARE = new HashMap<>();

  static {
    // 1+Cot(x)^2 -> Csc(x)^2 etc.
    ONE_PLUS_SQUARE.put(ID.Cot, new PythagoreanIdentity(S.Csc, false));
    ONE_PLUS_SQUARE.put(ID.Csch, new PythagoreanIdentity(S.Coth, false));
    ONE_PLUS_SQUARE.put(ID.Sinh, new PythagoreanIdentity(S.Cosh, false));
    ONE_PLUS_SQUARE.put(ID.Tan, new PythagoreanIdentity(S.Sec, false));

    // 1-Cos(x)^2 -> Sin(x)^2 etc.
    ONE_MINUS_SQUARE.put(ID.Cos, new PythagoreanIdentity(S.Sin, false));
    ONE_MINUS_SQUARE.put(ID.Cosh, new PythagoreanIdentity(S.Sinh, true));
    ONE_MINUS_SQUARE.put(ID.Coth, new PythagoreanIdentity(S.Csch, true));
    ONE_MINUS_SQUARE.put(ID.Csc, new PythagoreanIdentity(S.Cot, true));
    ONE_MINUS_SQUARE.put(ID.Sec, new PythagoreanIdentity(S.Tan, true));
    ONE_MINUS_SQUARE.put(ID.Sech, new PythagoreanIdentity(S.Tanh, false));
    ONE_MINUS_SQUARE.put(ID.Sin, new PythagoreanIdentity(S.Cos, false));
    ONE_MINUS_SQUARE.put(ID.Tanh, new PythagoreanIdentity(S.Sech, false));

    // -1+Cos(x)^2 -> -Sin(x)^2 etc.
    MINUS_ONE_PLUS_SQUARE.put(ID.Cos, new PythagoreanIdentity(S.Sin, true));
    MINUS_ONE_PLUS_SQUARE.put(ID.Csc, new PythagoreanIdentity(S.Cot, false));
    MINUS_ONE_PLUS_SQUARE.put(ID.Cosh, new PythagoreanIdentity(S.Sinh, false));
    MINUS_ONE_PLUS_SQUARE.put(ID.Coth, new PythagoreanIdentity(S.Csch, false));
    MINUS_ONE_PLUS_SQUARE.put(ID.Sec, new PythagoreanIdentity(S.Tan, false));
    MINUS_ONE_PLUS_SQUARE.put(ID.Sech, new PythagoreanIdentity(S.Tanh, true));
    MINUS_ONE_PLUS_SQUARE.put(ID.Sin, new PythagoreanIdentity(S.Cos, true));
    MINUS_ONE_PLUS_SQUARE.put(ID.Tanh, new PythagoreanIdentity(S.Sech, true));

    // -1-Cot(x)^2 -> -Csc(x)^2 etc.
    MINUS_ONE_MINUS_SQUARE.put(ID.Cot, new PythagoreanIdentity(S.Csc, true));
    MINUS_ONE_MINUS_SQUARE.put(ID.Csch, new PythagoreanIdentity(S.Coth, true));
    MINUS_ONE_MINUS_SQUARE.put(ID.Tan, new PythagoreanIdentity(S.Sec, true));
    MINUS_ONE_MINUS_SQUARE.put(ID.Sinh, new PythagoreanIdentity(S.Cosh, true));
  }

  /**
   * Look up the Pythagorean identity for <code>(+/-1) (+/-) f(x)^2</code>.
   *
   * @param constantIsOne <code>true</code> for a leading <code>1</code>, <code>false</code> for
   *        <code>-1</code>
   * @param sqrType {@link #SQR_ARG} if the square is added, {@link #NEGATIVE_SQR_ARG} if subtracted
   * @param headID the {@link ID} of the squared function
   * @return the matching identity, or <code>null</code> if there is none
   */
  private static PythagoreanIdentity pythagoreanIdentity(boolean constantIsOne, int sqrType,
      int headID) {
    final Map<Integer, PythagoreanIdentity> table;
    if (constantIsOne) {
      table = (sqrType == SQR_ARG) ? ONE_PLUS_SQUARE : ONE_MINUS_SQUARE;
    } else {
      table = (sqrType == SQR_ARG) ? MINUS_ONE_PLUS_SQUARE : MINUS_ONE_MINUS_SQUARE;
    }
    return table.get(headID);
  }

  /** No special function expression was found in the args of the expression */
  private static final int UNDEFINED = -1;
  /** A trigonometric or hyperbolic function <code>trig(x)^2</code> was found. */
  private static final int SQR_ARG = 1;

  /** A trigonometric or hyperbolic function <code>-trig(x)^2</code> was found. */
  private static final int NEGATIVE_SQR_ARG = 2;

  /**
   * Return <code>Arg(x+I*y)</code>. If possible, simplify <code>Arg(Re(z)+I*Im(z))</code> to
   * <code>Arg(z)</code>, or simplify <code>Arg(factor * (Re(z)+I*Im(z)))</code> to
   * <code>Arg( (+/- 1) * z)</code>.
   * 
   * @param realPart the real part
   * @param imaginaryPart the imaginary part
   * @return
   */
  public static IExpr argReXImY(IExpr realPart, IExpr imaginaryPart, EvalEngine engine) {
    // TODO: add this rule to FullSimplify
    IExpr factorTerms = engine.evaluate(F.FactorTerms(F.Plus(realPart, imaginaryPart)));
    boolean negativeFactor = false;
    if (factorTerms.isTimes2() && factorTerms.first().isReal()) {
      // a factor could be determined
      IExpr factor = factorTerms.first();
      if (factor.isNegative()) {
        negativeFactor = true;
      }
      realPart = engine.evaluate(F.Divide(realPart, factor));
      imaginaryPart = engine.evaluate(F.Divide(imaginaryPart, factor));
    }

    final IExpr arg;
    if (realPart.isRe() && realPart.first().isSymbol() //
        && imaginaryPart.isIm() //
        && realPart.first().equals(imaginaryPart.first())) {
      ISymbol symbol = (ISymbol) realPart.first();
      arg = F.Arg(negativeFactor ? F.Times(F.CN1, symbol) : symbol);
    } else {
      final IExpr z;
      if (negativeFactor) {
        z = F.Plus(F.Times(F.CN1, realPart), F.Times(F.CNI, imaginaryPart));
      } else {
        z = F.Plus(realPart, F.Times(F.CI, imaginaryPart));
      }
      arg = F.Arg(z);
    }
    return arg;
  }

  /**
   * Create the complexity function which determines the &quot;more simplified&quot; expression.
   *
   * @param complexityFunctionHead
   * @param engine
   * @return
   */
  public static Function<IExpr, Long> createComplexityFunction(IExpr complexityFunctionHead,
      EvalEngine engine) {
    Function<IExpr, Long> complexityFunction = x -> x.leafCountSimplify();
    if (complexityFunctionHead.isPresent()) {
      final IExpr head = complexityFunctionHead;
      complexityFunction = x -> {
        IExpr temp = engine.evaluate(F.unaryAST1(head, x));
        if (temp.isInteger() && !temp.isNegative()) {
          return ((IInteger) temp).toLong();
        }
        return Long.MAX_VALUE;
      };
    }
    return complexityFunction;
  }


  private static HashedOrderlessMatcherTimes initTimesHashMatcher() {
    HashedOrderlessMatcherTimes timesMatcher = new HashedOrderlessMatcherTimes();
    // Abs(x_)*Sign(x_) := x
    timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
        F.Abs(x_), //
        F.Sign(x_), //
        F.x));
    // Abs(x_)*Abs(y_) := Abs(x*y). HashedPatternRulesTimes combines the two factors only when their
    // exponents are equal, so Abs(a)*Abs(b) and Abs(a)^-1*Abs(b)^-1 contract while a mixed pair
    // such as Abs(a)/Abs(b) is left alone instead of being folded into a wrong Abs(a*b).
    timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
        F.Abs(x_), //
        F.Abs(y_), //
        F.Abs(F.Times(x, y))));
    // Gamma(x)*Gamma(-x) == -Pi*Csc(Pi*x)/x - the reflection formula at the mirrored argument.
    // The eager matcher only handles Gamma(x)*Gamma(1-x); this variant stays until FullSimplify.
    timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
        F.Gamma(x_), //
        F.Gamma(y_), //
        F.Times(F.CN1, S.Pi, F.Power(x, F.CN1), F.Csc(F.Times(S.Pi, x))), //
        F.Equal(F.Plus(x, y), F.C0), true));
    return timesMatcher;
  }

  public static AbstractVisitorLong leafCountVisitor() {
    return new LeafCountVisitor(0);
  }

  /**
   * Return a value > 0 at index <code>0</code>, if a power trig- or hyperbolicfunction was found.
   * The determined type <code>SQR_ARG,NEGATIVE_SQR_ARG</code> of the expression at index
   * <code>1</code>.
   *
   * @param plusAST the <code>Plus( ... )</code> expression
   * @param fromPosition start searching at this index inclusive.
   * @return a value > 0 at index <code>0</code>, if a power trig- or hyperbolicfunction was found.
   *         The type of expression found at index <code>1</code>.
   */
  private static int[] plusASTIndexOf(IASTMutable plusAST, int fromPosition) {
    for (int i = fromPosition; i < plusAST.size(); i++) {
      IExpr x = plusAST.get(i);
      if (x.isPower() && x.exponent().isNumEqualInteger(F.C2) && x.base().size() == 2 && //
          (x.base().isTrigFunction() || x.base().isHyperbolicFunction())) {
        return new int[] {i, SQR_ARG};
      } else if (x.isTimes2() && x.first().isMinusOne() && x.second().isPower() && //
          x.second().exponent().isNumEqualInteger(F.C2) && x.second().base().size() == 2 && //
          (x.second().base().isTrigFunction() || x.second().base().isHyperbolicFunction())) {
        return new int[] {i, NEGATIVE_SQR_ARG};
      }
    }
    return new int[] {-1, UNDEFINED};
  }

  public static @AllowNIL IExpr simplifyStep(IExpr arg1, IExpr defaultResult, boolean fullSimplify,
      boolean noApart, EvalEngine engine) {
    Function<IExpr, Long> complexityFunction = createComplexityFunction(F.NIL, engine);
    long minCounter = complexityFunction.apply(arg1);
    return simplifyStep(arg1, defaultResult, complexityFunction, minCounter, fullSimplify, noApart,
        engine);
  }

  public static IExpr simplifyStep(IExpr arg1, IExpr defaultResult,
      Function<IExpr, Long> complexityFunction, long minCounter, boolean fullSimplify,
      boolean noApart, EvalEngine engine) {
    return simplifyStep(arg1, defaultResult, complexityFunction, minCounter, fullSimplify,
        fullSimplify, noApart, engine);
  }

  /**
   * @param fullSimplify the rewrites of FullSimplify are tried
   * @param fullSimplifyFunction the function FullSimplify is running, not Simplify with the
   *        rewrites of FullSimplify for a variable free number
   */
  public static IExpr simplifyStep(IExpr arg1, IExpr defaultResult,
      Function<IExpr, Long> complexityFunction, long minCounter, boolean fullSimplify,
      boolean fullSimplifyFunction, boolean noApart, EvalEngine engine) {
    long count;
    IExpr temp;
    // One cache for the whole fixpoint loop below. Every pass walks the expression again, and most
    // of its subexpressions are the ones the previous pass already saw, so the pipeline is asked
    // the same question over and over. Everything tryTransformations() depends on — the complexity
    // function, the two mode flags, the engine's assumptions — is fixed for this call, so a hit is
    // the same answer and not merely a similar one.
    Map<IExpr, IExpr> transformationCache = new HashMap<>();
    // Every entry into the simplifier passes through here, so this is where the reentrancy depth is
    // maintained. Builtins that the pipeline calls as a rewrite candidate — Apart, PossibleZeroQ —
    // consult it to skip their own internal simplification while we are already running.
    engine.incSimplifyDepth();
    try {
      final Supplier<SimplifyUtil> visitor = () -> new SimplifyUtil(complexityFunction,
          fullSimplify, fullSimplifyFunction, engine, noApart, transformationCache);
      IExpr source = arg1;
      temp = runPass(source, visitor.get());
      while (temp.isPresent()) {
        // No early exit on an atom: leafCountSimplify() charges an integer by its number of digits,
        // so an atom is not automatically the cheapest result. Returning one unconditionally made
        // Integrate(Sin(x)^3,x) come back unevaluated, where the loop used to keep defaultResult
        // because the atom weighed more.
        count = complexityFunction.apply(temp);
        if (count > minCounter) {
          return defaultResult;
        }
        if (count == minCounter) {
          // another form of the same weight can be the way to a lighter one: 1/(1-Sqrt(2))^2 is
          // 1/(3-2*Sqrt(2)), which is 3+2*Sqrt(2)
          IExpr next = temp.equals(source) ? F.NIL : runPass(temp, visitor.get());
          if (next.isNIL() || complexityFunction.apply(next) >= minCounter) {
            return temp;
          }
          temp = next;
          count = complexityFunction.apply(next);
        }
        minCounter = count;
        defaultResult = temp;
        source = temp;
        temp = runPass(source, visitor.get());
      }
      return defaultResult;
    } finally {
      engine.decSimplifyDepth();
    }
  }

  /**
   * One pass of the fixpoint loop in {@link #simplifyStep}. A pass that runs into an evaluation
   * limit — typically an intermediate that grows past the AST size limit — is abandoned, so that
   * the caller keeps the best result found so far instead of failing the whole
   * <code>Simplify</code>. {@link #tryTransformations(IExpr)} treats a limit inside the rewrite
   * pipeline the same way; this covers the rewrites that run outside of it.
   *
   * @param expr the expression to simplify
   * @param visitor the visitor of this pass
   * @return the simplified expression, or {@link F#NIL} if nothing was found or the pass was
   *         abandoned
   */
  private static @AllowNIL IExpr runPass(IExpr expr, SimplifyUtil visitor) {
    try {
      return expr.accept(visitor);
    } catch (LimitException le) {
      return F.NIL;
    }
  }

  /**
   * Test whether the given denominators share no factor, so that putting each group over its own
   * denominator does not throw away a cancellation.
   *
   * @param denominators the distinct denominators of the groups
   * @return <code>true</code> if every pair has a constant greatest common divisor
   */
  private boolean areCoprime(Collection<IExpr> denominators) {
    IExpr[] values = denominators.toArray(new IExpr[0]);
    for (int i = 0; i < values.length; i++) {
      for (int j = i + 1; j < values.length; j++) {
        try {
          IExpr gcd = eval(F.PolynomialGCD(values[i], values[j]));
          if (!gcd.isNumber()) {
            return false;
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // PolynomialGCD does not handle every denominator; be conservative
          return false;
        }
      }
    }
    return true;
  }

  /** The complementary-angle pairs: <code>f(u) + g(u) == Pi/2</code>. */
  private static final IBuiltInSymbol[][] COMPLEMENTARY_PAIRS = { //
      {S.ArcSin, S.ArcCos}, //
      {S.ArcTan, S.ArcCot}, //
      {S.ArcSec, S.ArcCsc}};

  /**
   * Combine a sum that is built <b>only</b> from one complementary pair applied to one common
   * argument, using <code>f(u) == Pi/2 - g(u)</code>: <code>ArcSin(x)+ArcCos(x)</code> becomes
   * <code>Pi/2</code> and <code>-3*ArcSin(x)-2*ArcCos(x)</code> becomes
   * <code>-3*Pi/2+ArcCos(x)</code>. Both eliminations are offered and the complexity function
   * picks.
   *
   * <p>
   * Every summand has to be a multiple of <code>f(u)</code> or <code>g(u)</code> with the
   * <b>same</b> <code>u</code>. That restriction cannot come from the complexity function, because
   * all of these weigh exactly the same: <code>ArcSin(x)+ArcCos(x)+z</code> and <code>Pi/2+z</code>
   * are both 7, <code>ArcSin(x)+ArcCos(x)+ArcSin(y)</code> and <code>Pi/2+ArcSin(y)</code> are both
   * 8, and WMA leaves both alone — while <code>-3*ArcSin(x)-2*ArcCos(x)</code>, also a tie, it does
   * combine.
   *
   * <p>
   * <code>ArcTan(u)+ArcCot(u) == Pi/2</code> only holds for <code>Re(u) &gt; 0</code> — at
   * <code>u = -1</code> both terms are <code>-Pi/4</code> — so that pair needs a positive argument.
   *
   * @param plusAST the sum to combine
   * @param sResult collects the two candidate eliminations
   */
  private void complementaryAngleCombination(IAST plusAST, SimplifiedResult sResult) {
    for (IBuiltInSymbol[] pair : COMPLEMENTARY_PAIRS) {
      IExpr argument = F.NIL;
      IExpr[] coefficient = {F.C0, F.C0};
      boolean matched = true;
      for (int i = 1; i < plusAST.size(); i++) {
        IExpr summand = plusAST.get(i);
        IExpr factor = F.C1;
        IExpr angle = summand;
        if (summand.isTimes()) {
          IAST times = (IAST) summand;
          int index = times.indexOf(x -> x.isAST(pair[0], 2) || x.isAST(pair[1], 2));
          if (index <= 0) {
            matched = false;
            break;
          }
          angle = times.get(index);
          factor = times.removePositionsAtCopy(new int[] {index}, 1).oneIdentity1();
        }
        int slot = angle.isAST(pair[0], 2) ? 0 : (angle.isAST(pair[1], 2) ? 1 : -1);
        if (slot < 0) {
          matched = false;
          break;
        }
        if (argument.isNIL()) {
          argument = angle.first();
        } else if (!argument.equals(angle.first())) {
          matched = false;
          break;
        }
        coefficient[slot] = coefficient[slot].plus(factor);
      }
      if (!matched || argument.isNIL() || coefficient[0].isZero() || coefficient[1].isZero()) {
        continue;
      }
      if (pair[0] == S.ArcTan && !argument.isPositiveResult()) {
        continue;
      }
      // f(u) = Pi/2 - g(u), so c0*f(u)+c1*g(u) == c0*Pi/2 + (c1-c0)*g(u), and symmetrically
      for (int keep = 0; keep < 2; keep++) {
        int drop = 1 - keep;
        sResult.checkLessEqual(eval(F.Plus( //
            F.Times(coefficient[drop], F.CPiHalf), //
            F.Times(coefficient[keep].subtract(coefficient[drop]),
                F.unaryAST1(pair[keep], argument)))));
      }
      return;
    }
  }

  /**
   * Put each group of summands that share a denominator over that denominator, instead of putting
   * the whole sum over one common denominator: <code>a/x+b/x+c/y</code> becomes
   * <code>(a+b)/x+c/y</code>, where {@link S#Together} on the whole sum would give the heavier
   * <code>(c*x+a*y+b*y)/(x*y)</code>.
   *
   * @param plusAST the sum to regroup
   * @return the regrouped sum, or {@link F#NIL} if there is nothing to group
   */
  private @AllowNIL IExpr tryGroupwiseTogether(IAST plusAST) {
    if (plusAST.argSize() < 3) {
      // with two summands the grouping is what Together() already does
      return F.NIL;
    }
    Map<IExpr, IASTAppendable> groups = new LinkedHashMap<>();
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr summand = plusAST.get(i);
      IExpr denominator = eval(F.Denominator(summand));
      groups.computeIfAbsent(denominator, key -> F.PlusAlloc(plusAST.size())).append(summand);
    }
    if (groups.size() < 2 || groups.size() == plusAST.argSize()) {
      // a single group is plain Together(), all-distinct denominators have nothing to combine
      return F.NIL;
    }
    if (!areCoprime(groups.keySet())) {
      // When one denominator divides another — (d+e*x^2) and (d+e*x^2)^2 — the whole sum belongs
      // over one common denominator and splitting it into groups is a step backwards.
      return F.NIL;
    }
    IASTAppendable result = F.PlusAlloc(groups.size());
    for (IASTAppendable group : groups.values()) {
      result.append(group.isAST1() ? group.arg1() : eval(AlgebraUtil.togetherExpr(group, fEngine)));
    }
    return eval(result);
  }

  /** The most tangent terms of a sum whose pairs are tried. */
  private static final int MAX_TANGENT_TERMS = 8;

  /**
   * Rewrite a difference <code>c*Tan(a)-c*Tan(b)</code> inside a sum as
   * <code>c*Sec(a)*Sec(b)*Sin(a-b)</code>, and <code>c*Tanh(a)-c*Tanh(b)</code> as
   * <code>c*Sech(a)*Sech(b)*Sinh(a-b)</code>, if the product weighs less than the difference:
   * <code>Tan(x+y)-Tan(x)</code> is <code>Sec(x)*Sec(x+y)*Sin(y)</code>, but
   * <code>Tan(a)-Tan(b)</code> stays.
   *
   * @param plusAST the sum
   * @return the sum with the first such pair rewritten, or {@link F#NIL}
   */
  private @AllowNIL IExpr tryTangentDifference(IAST plusAST) {
    int tangents = 0;
    for (int i = 1; i < plusAST.size(); i++) {
      if (tangentTerm(plusAST.get(i)) != null) {
        tangents++;
      }
    }
    if (tangents < 2 || tangents > MAX_TANGENT_TERMS) {
      return F.NIL;
    }
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr[] first = tangentTerm(plusAST.get(i));
      if (first == null) {
        continue;
      }
      for (int j = i + 1; j < plusAST.size(); j++) {
        IExpr[] second = tangentTerm(plusAST.get(j));
        if (second == null || first[1] != second[1]
            || !eval(F.Plus(first[0], second[0])).isZero()) {
          continue;
        }
        // c*Tan(a)-c*Tan(b) == c*Sin(a-b)/(Cos(a)*Cos(b))
        final boolean circular = first[1] == S.Tan;
        IExpr a = first[2];
        IExpr b = second[2];
        IExpr pair = eval(F.Times(first[0], circular ? F.Sec(a) : F.Sech(a),
            circular ? F.Sec(b) : F.Sech(b),
            circular ? F.Sin(F.Subtract(a, b)) : F.Sinh(F.Subtract(a, b))));
        IExpr difference = F.Plus(plusAST.get(i), plusAST.get(j));
        if (fComplexityFunction.apply(pair) < fComplexityFunction.apply(difference)) {
          IASTAppendable result = plusAST.removePositionsAtCopy(new int[] {i, j}, 2);
          result.append(pair);
          return eval(result);
        }
      }
    }
    return F.NIL;
  }

  /**
   * Split <code>c*Tan(a)</code> or <code>c*Tanh(a)</code> with a number <code>c</code>.
   *
   * @return <code>{c, head, a}</code> or <code>null</code>
   */
  private static IExpr[] tangentTerm(IExpr term) {
    IExpr coefficient = F.C1;
    if (term.isTimes2() && term.first().isNumber()) {
      coefficient = term.first();
      term = term.second();
    }
    if (term.isAST1() && (term.head() == S.Tan || term.head() == S.Tanh)) {
      return new IExpr[] {coefficient, term.head(), term.first()};
    }
    return null;
  }

  /**
   * Recognize a perfect power hidden among the summands: the variable-dependent part of
   * <code>1+c^2+2*c*d+d^2</code> factors to <code>(c+d)^2</code>, giving <code>1+(c+d)^2</code>.
   * {@link S#Factor} on the whole sum cannot find this, because the sum including the constant is
   * irreducible.
   *
   * <p>
   * Only a perfect power is accepted. Factoring the variable part of any sum is far too eager —
   * <code>2+3*x+x^2</code> would become <code>2+x*(3+x)</code>, which is one leaf lighter but not
   * what WMA returns.
   *
   * @param plusAST the sum to inspect
   * @return the sum with its variable part replaced by a power, or {@link F#NIL}
   */
  private @AllowNIL IExpr tryFactorConstantPlusPower(IAST plusAST) {
    IASTAppendable constants = F.PlusAlloc(plusAST.size());
    IASTAppendable rest = F.PlusAlloc(plusAST.size());
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr summand = plusAST.get(i);
      if (summand.isNumber()) {
        constants.append(summand);
      } else {
        rest.append(summand);
      }
    }
    if (constants.argSize() == 0 || rest.argSize() < 2) {
      return F.NIL;
    }
    if (fComplexityFunction.apply(rest) >= Config.MAX_SIMPLIFY_FACTOR_LEAFCOUNT) {
      // Factor() puts the summands over a common denominator, which grows without bound for a long
      // sum of fractions with different denominators
      return F.NIL;
    }
    IExpr factored = eval(F.Factor(rest.oneIdentity0()));
    if (!factored.isPower() || !factored.exponent().isInteger()) {
      return F.NIL;
    }
    IInteger exponent = (IInteger) factored.exponent();
    if (!exponent.isPositive() || exponent.isOne()) {
      return F.NIL;
    }
    constants.append(factored);
    return eval(constants);
  }

  /**
   * Collect the sum in each of its variables, simplifying the coefficients:
   * <code>a^2+2*a*b+b^2+2*a*x+2*b*x+x^2+c^2*x^2+2*c*d*x^2+d^2*x^2</code> becomes
   * <code>(a+b)^2+2*(a+b)*x+(1+(c+d)^2)*x^2</code>.
   *
   * <p>
   * {@link S#Factor} cannot reach this — the sum is irreducible as a whole, and the structure only
   * shows up per power of <code>x</code>.
   *
   * <p>
   * The coefficients are factored directly, with {@link #tryFactorConstantPlusPower(IAST)} and
   * {@link S#Factor}, and not by {@link S#Simplify}: re-entering the whole simplifier for every
   * coefficient multiplies the work until an integral which calls it gives up.
   *
   * @param plusAST the sum to collect
   * @param sResult collects the candidates, one per variable
   */
  private void tryCollectVariables(IAST plusAST, SimplifiedResult sResult) {
    if (!fFullSimplify || plusAST.argSize() < 4
        || sResult.minCounter >= Config.MAX_SIMPLIFY_FACTOR_LEAFCOUNT) {
      return;
    }
    VariablesSet variables = new VariablesSet(plusAST);
    List<IExpr> vars = variables.getArrayList();
    if (vars.size() < 2 || vars.size() > 6) {
      return;
    }
    for (int i = 0; i < vars.size(); i++) {
      // Each variable is tried on its own: Factor() can throw, and without this the first failure
      // would abort the loop and the variable that actually pays off — x in
      // a^2+2*a*b+b^2+2*a*x+...+d^2*x^2 — would never be reached.
      try {
        sResult.checkLess(collectOnVariable(plusAST, vars.get(i)));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
    }
  }

  /**
   * Group the summands by their power of <code>variable</code> and factor each group's coefficient:
   * <code>a^2+2*a*b+b^2+2*a*x+2*b*x+x^2+c^2*x^2+2*c*d*x^2+d^2*x^2</code> becomes
   * <code>(a+b)^2+2*(a+b)*x+(1+(c+d)^2)*x^2</code>.
   *
   * <p>
   * The grouping is done here rather than by {@link S#Collect}, whose result keeps the
   * <code>x^0</code> part as separate summands — <code>a^2+2*a*b+b^2+(2*a+2*b)*x+...</code> — so
   * that <code>a^2+2*a*b+b^2</code> never reaches {@link S#Factor} as one expression.
   *
   * @param plusAST the sum to collect
   * @param variable the variable to collect on
   * @return the collected and factored sum
   */
  private IExpr collectOnVariable(IAST plusAST, IExpr variable) {
    Map<IExpr, IASTAppendable> byPower = new LinkedHashMap<>();
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr summand = plusAST.get(i);
      IASTAppendable coefficient = F.TimesAlloc(4);
      IASTAppendable variablePart = F.TimesAlloc(4);
      if (summand.isTimes()) {
        ((IAST) summand).forEach(factor -> {
          if (factor.isFree(variable, true)) {
            coefficient.append(factor);
          } else {
            variablePart.append(factor);
          }
        });
      } else if (summand.isFree(variable, true)) {
        coefficient.append(summand);
      } else {
        variablePart.append(summand);
      }
      byPower.computeIfAbsent(variablePart.oneIdentity1(), key -> F.PlusAlloc(plusAST.size()))
          .append(coefficient.oneIdentity1());
    }
    if (byPower.size() < 2) {
      return plusAST;
    }
    IASTAppendable result = F.PlusAlloc(byPower.size());
    for (Map.Entry<IExpr, IASTAppendable> entry : byPower.entrySet()) {
      IExpr coefficient = bestCoefficientForm(entry.getValue().oneIdentity0());
      IExpr power = entry.getKey();
      result.append(power.isOne() ? coefficient : F.Times(coefficient, power));
    }
    return eval(result);
  }

  /**
   * Pick the cheapest form of one collected coefficient: as it stands, factored, or with a perfect
   * power pulled out of its variable part.
   *
   * @param coefficient the summed coefficient of one power
   * @return the cheapest of the three forms
   */
  private IExpr bestCoefficientForm(IExpr coefficient) {
    if (!coefficient.isPlus()) {
      return coefficient;
    }
    SimplifiedResult best = new SimplifiedResult(coefficient, fComplexityFunction);
    best.checkLess(eval(F.Factor(coefficient)));
    IExpr constantPlusPower = tryFactorConstantPlusPower((IAST) coefficient);
    if (constantPlusPower.isPresent()) {
      best.checkLess(constantPlusPower);
    }
    return best.result;
  }

  /**
   * Rewrite a sum of logarithms that all carry the same integer factor by pulling that factor out:
   * <code>4*Log(2)+4*Log(3)</code> becomes <code>4*Log(6)</code>.
   *
   * <p>
   * {@link #tryPlusLog(IAST)} folds the whole sum into a single logarithm, which is only an
   * improvement while the resulting integer stays short: <code>Log(1296)</code> weighs 5 against
   * the 4 of <code>4*Log(6)</code>. The candidate is offered with a strict comparison, so a tie
   * keeps the single logarithm — <code>3*Log(2)+3*Log(3)</code> stays <code>Log(216)</code>, where
   * both forms weigh 4.
   *
   * <p>
   * Reducing an already collapsed <code>Log(n)</code> by its perfect powers would be the more
   * general rule, but a wrong one: it turns <code>2*Log(100)</code> into <code>4*Log(10)</code> (5)
   * instead of the expected <code>Log(10000)</code> (6). Only a factor the input itself shares is
   * pulled out.
   *
   * @param plusAST a sum whose summands are all logarithms or integer multiples of logarithms
   * @return the factored sum, or {@link F#NIL} if there is no common factor greater than 1
   */
  private @AllowNIL IExpr tryPlusLogCommonFactor(IAST plusAST) {
    if (plusAST.size() <= 2) {
      return F.NIL;
    }
    IInteger gcd = null;
    int nonPositive = 0;
    IInteger[] coefficients = new IInteger[plusAST.size()];
    IExpr[] arguments = new IExpr[plusAST.size()];
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr summand = plusAST.get(i);
      if (summand.isTimes2() && summand.first().isInteger() //
          && summand.second().isLog() && summand.second().first().isRealResult()) {
        coefficients[i] = (IInteger) summand.first();
        arguments[i] = summand.second().first();
      } else if (summand.isLog() && summand.first().isRealResult()) {
        coefficients[i] = F.C1;
        arguments[i] = summand.first();
      } else {
        // every summand has to be a logarithm, otherwise there is nothing to pull out
        return F.NIL;
      }
      // A summand may already have absorbed its factor: the children of the sum are simplified
      // first, and 4*Log(2) collapses to the cheaper Log(16) before this runs. Split such an
      // argument back into base^exponent so that Log(16) counts as 4*Log(2) again.
      IInteger[] power =
          arguments[i].isInteger() ? ((IInteger) arguments[i]).perfectPower() : null;
      if (power != null) {
        coefficients[i] = coefficients[i].multiply(power[1]);
        arguments[i] = power[0];
      }
      if (!arguments[i].isPositiveResult()) {
        // c*Log(a)+c*Log(b) == c*Log(a*b) needs all arguments but one positive, and that one
        // with the factor c itself
        if (nonPositive > 0) {
          return F.NIL;
        }
        nonPositive = i;
      }
      IInteger magnitude = coefficients[i].abs();
      gcd = (gcd == null) ? magnitude : gcd.gcd(magnitude);
      if (gcd.isOne()) {
        return F.NIL;
      }
    }
    if (gcd == null || gcd.isOne()
        || (nonPositive > 0 && !coefficients[nonPositive].equals(gcd))) {
      return F.NIL;
    }
    IExpr product = F.C1;
    for (int i = 1; i < plusAST.size(); i++) {
      final IInteger power = coefficients[i].div(gcd);
      if (power.abs().isGT(MAX_LOG_POWER)) {
        return F.NIL;
      }
      product = product.multiply(S.Power.of(arguments[i], power));
    }
    return F.Times(gcd, F.Log(eval(product)));
  }

  /**
   * Fold the logarithms in a sum into a single logarithm: <code>Log(x)+Log(y)+p*Log(z)</code>
   * becomes <code>Log(x*y*z^p)</code> for an integer <code>p</code> and a numeric <code>z</code>
   * (a symbolic <code>z</code> keeps <code>p*Log(z)</code> unless it cancels), and a common rational
   * factor
   * is pulled out, <code>1/2*Log(1-x)+1/2*Log((1+x)/(1-x))</code> is <code>1/2*Log(1+x)</code> for
   * <code>0&lt;x&lt;1</code>. Summands that are not logarithms are kept.
   *
   * <p>
   * <code>c*Log(a)+c*Log(b) == c*Log(a*b)</code> holds when <code>Arg(a)+Arg(b)</code> stays in
   * <code>(-Pi, Pi]</code>. That is certain when every argument but one is positive, so an argument
   * which is not provably positive is folded only with coefficient <code>1</code> (relative to the
   * common factor), and only one of them, or a pair that
   * {@link #foldsToLogOfProduct(IExpr, IExpr)} proves - a complex conjugate pair of eigenvalues, as
   * <code>MatrixLog</code> needs it. <code>Log(x)+Log(1/x)</code> is not <code>0</code>: both
   * arguments may be negative reals. A positive constant factor is split off first,
   * <code>Log(2*x)-Log(x)</code> is <code>Log(2)</code>.
   *
   * @param plusAST the sum to fold
   * @return the folded sum, or {@link F#NIL} if fewer than two summands are logarithms
   */
  private @AllowNIL IExpr tryPlusLog(IAST plusAST) {
    if (plusAST.size() <= 2) {
      return F.NIL;
    }
    IAST split = splitPositiveFactorLogs(plusAST);
    if (split != plusAST) {
      IExpr evaluated = eval(split);
      if (!evaluated.isPlus()) {
        return evaluated;
      }
      plusAST = (IAST) evaluated;
      if (plusAST.size() <= 2) {
        return plusAST;
      }
    }
    IExpr result = foldLogs(plusAST, true);
    return result != null ? result : foldLogs(plusAST, false);
  }

  /**
   * The largest power <code>p</code> for which <code>p*Log(z)</code> joins another logarithm as
   * <code>z^p</code>: the number is written with all its digits, and it is beyond the range of the
   * integers for a large <code>p</code>.
   */
  private static final IInteger MAX_LOG_POWER = F.ZZ(1000);

  /**
   * The fold of {@link #tryPlusLog(IAST)} after the positive factors are split off.
   *
   * @param symbolicPowers whether an integer multiple <code>p*Log(z)</code> of a symbolic
   *        <code>z</code> may join as <code>z^p</code>. It is only kept if <code>z</code> cancels
   *        from the folded product: <code>Log(8*c^2)-2*Log(c)</code> is <code>Log(8)</code> for
   *        <code>c&gt;0</code>, but <code>2*Log(x)+Log(y)</code> stays a sum.
   * @return the folded sum, {@link F#NIL} if fewer than two summands fold, or <code>null</code> if
   *         a symbolic power did not cancel
   */
  private @AllowNIL IExpr foldLogs(IAST plusAST, boolean symbolicPowers) {
    IRational[] coefficients = new IRational[plusAST.size()];
    IExpr[] arguments = new IExpr[plusAST.size()];
    IRational unit = null;
    boolean allIntegers = true;
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr summand = plusAST.get(i);
      if (summand.isLog()) {
        coefficients[i] = F.C1;
        arguments[i] = summand.first();
      } else if (summand.isTimes2() && summand.first().isRational() && summand.second().isLog()) {
        coefficients[i] = (IRational) summand.first();
        arguments[i] = summand.second().first();
      } else {
        continue;
      }
      allIntegers &= coefficients[i].isInteger();
      IRational magnitude = coefficients[i].abs();
      if (unit == null || magnitude.isLT(unit)) {
        unit = magnitude;
      }
    }
    if (unit == null) {
      return F.NIL;
    }
    if (allIntegers) {
      unit = F.C1;
    }
    IASTAppendable rest = F.PlusAlloc(plusAST.size());
    IExpr product = F.NIL;
    IExpr free = F.NIL;
    // logarithms whose argument is not provably positive: they may join `product` one at a time
    // only, or as a pair whose product is proven
    IASTAppendable pending = F.ListAlloc(plusAST.size());
    IASTAppendable powered = F.ListAlloc();
    int folded = 0;
    for (int i = 1; i < plusAST.size(); i++) {
      if (coefficients[i] == null) {
        rest.append(plusAST.get(i));
        continue;
      }
      IRational ratio = coefficients[i].divideBy(unit).normalize();
      if (!ratio.isInteger() || ratio.abs().isGT(MAX_LOG_POWER)) {
        rest.append(plusAST.get(i));
        continue;
      }
      boolean symbolicPower =
          !ratio.isOne() && !ratio.isMinusOne() && !arguments[i].isNumericFunction(true);
      if (symbolicPower && !symbolicPowers) {
        rest.append(plusAST.get(i));
      } else if (isProvablyPositive(arguments[i])) {
        if (symbolicPower) {
          powered.append(arguments[i]);
        }
        IExpr factor = S.Power.of(arguments[i], ratio);
        product = product.isPresent() ? product.multiply(factor) : factor;
        folded++;
      } else if (ratio.isOne()) {
        pending.append(arguments[i]);
      } else {
        rest.append(plusAST.get(i));
      }
    }
    for (int i = 1; i < pending.size(); i++) {
      IExpr argI = pending.get(i);
      if (argI.isNIL()) {
        continue;
      }
      for (int j = i + 1; j < pending.size(); j++) {
        IExpr argJ = pending.get(j);
        if (argJ.isNIL()) {
          continue;
        }
        IExpr pair = foldsToLogOfProduct(argI, argJ);
        if (pair.isPresent()) {
          product = product.isPresent() ? product.multiply(pair) : pair;
          folded += 2;
          pending.set(i, F.NIL);
          pending.set(j, F.NIL);
          break;
        }
      }
    }
    for (int i = 1; i < pending.size(); i++) {
      IExpr argI = pending.get(i);
      if (argI.isNIL()) {
        continue;
      }
      if (free.isNIL()) {
        free = argI;
        folded++;
      } else {
        rest.append(F.Times(unit, F.Log(argI)));
      }
    }
    if (folded < 2) {
      return F.NIL;
    }
    if (free.isPresent()) {
      product = product.isPresent() ? product.multiply(free) : free;
    }
    product = eval(product);
    if (!product.isNumber()) {
      product = eval(F.Cancel(product));
    }
    for (int i = 1; i < powered.size(); i++) {
      if (!product.isFree(powered.get(i))) {
        return null;
      }
    }
    rest.append(F.Times(unit, F.Log(product)));
    return eval(rest.oneIdentity0());
  }

  /**
   * Split <code>c*Log(p*u)</code> with a positive factor <code>p</code> into
   * <code>c*Log(p)+c*Log(u)</code>, which holds for every <code>u</code>.
   *
   * @return the rewritten (unevaluated) sum, or <code>plusAST</code> itself if nothing was split
   */
  private @AllowNIL IAST splitPositiveFactorLogs(IAST plusAST) {
    IASTAppendable result = F.NIL;
    for (int i = 1; i < plusAST.size(); i++) {
      IExpr summand = plusAST.get(i);
      IExpr coefficient = F.C1;
      IExpr log = summand;
      if (summand.isTimes2() && summand.first().isRational() && summand.second().isLog()) {
        coefficient = summand.first();
        log = summand.second();
      }
      if (!log.isLog() || !log.first().isTimes()) {
        continue;
      }
      IAST times = (IAST) log.first();
      IASTAppendable positive = F.TimesAlloc(times.size());
      IASTAppendable other = F.TimesAlloc(times.size());
      for (int j = 1; j < times.size(); j++) {
        IExpr factor = times.get(j);
        if (!factor.isOne() && isProvablyPositive(factor)) {
          positive.append(factor);
        } else {
          other.append(factor);
        }
      }
      if (positive.isEmpty() || other.isEmpty()) {
        continue;
      }
      if (result.isNIL()) {
        result = plusAST.copyAppendable();
      }
      IASTAppendable split = F.PlusAlloc(positive.size() + 1);
      for (int j = 1; j < positive.size(); j++) {
        split.append(F.Times(coefficient, F.Log(positive.get(j))));
      }
      split.append(F.Times(coefficient, F.Log(other.oneIdentity1())));
      result.set(i, split);
    }
    return result.isPresent() ? result : plusAST;
  }

  /**
   * Test if <code>expr</code> is positive, by its sign or by the assumptions of the evaluation. The
   * answers are cached for this simplification, whose assumptions don't change.
   */
  private boolean isProvablyPositive(IExpr expr) {
    if (expr.isPositiveResult()) {
      return true;
    }
    if (fEngine.getAssumptions() == null || expr.isNumber() || expr.isNumericFunction(true)) {
      return false;
    }
    return fPositiveCache.computeIfAbsent(expr,
        e -> fEngine.evalTrue(F.Refine(F.Greater(e, F.C0))));
  }

  /**
   * Test if <code>expr</code> is real, by itself or under the assumptions of the evaluation. A
   * numeric expression counts only if it is real by itself.
   */
  private boolean isProvablyReal(IExpr expr) {
    if (expr.isRealResult()) {
      return true;
    }
    if (fEngine.getAssumptions() == null || expr.isNumericFunction(true)) {
      return false;
    }
    return fRealCache.computeIfAbsent(expr,
        e -> fEngine.evalTrue(F.Refine(F.Element(e, S.Reals))));
  }

  /**
   * Decide whether <code>Log(z) + Log(w) == Log(z*w)</code> holds, and return the evaluated product
   * if it does.
   *
   * <p>
   * The identity holds exactly when <code>Arg(z)+Arg(w)</code> stays inside <code>(-Pi, Pi]</code>.
   * If <code>z*w</code> is a positive real then that sum is a multiple of <code>2*Pi</code>; since
   * each argument lies in <code>(-Pi, Pi]</code> their sum lies in <code>(-2*Pi, 2*Pi]</code>, so
   * it is either <code>0</code> or <code>2*Pi</code>, and it can only be <code>2*Pi</code> when
   * both arguments equal <code>Pi</code>, that is when <code>z</code> and <code>w</code> are both
   * negative reals. The fold is therefore sound when one of them is proven not to be a negative
   * real.
   *
   * <p>
   * The excluded case is not academic: <code>Log(-5)+Log(-5)</code> is
   * <code>I*2*Pi+2*Log(5)</code>, and <code>Log(x)+Log(1/x)</code> is <code>I*2*Pi</code> for a
   * negative <code>x</code>.
   *
   * @param z the argument of the first logarithm
   * @param w the argument of the second logarithm
   * @return the evaluated product <code>z*w</code>, or {@link F#NIL} if the fold is not allowed
   */
  private @AllowNIL IExpr foldsToLogOfProduct(IExpr z, IExpr w) {
    if (!isNotNegativeReal(z) && !isNotNegativeReal(w)) {
      return F.NIL;
    }
    IExpr product = eval(F.Times(z, w));
    return product.isPositiveResult() ? product : F.NIL;
  }

  /**
   * Test if <code>z</code> is proven not to be a negative real number. An imaginary part of a
   * numeric <code>z</code> counts only if it is clearly more than roundoff of a real value; a value
   * which is real within that bound and negative is a negative real.
   */
  private boolean isNotNegativeReal(IExpr z) {
    if (z.isPositiveResult()) {
      return true;
    }
    if (z.isPower() && z.exponent().isInteger() && ((IInteger) z.exponent()).isEven()
        && isProvablyReal(z.base())) {
      // an even power of a real number is not negative: Log(Sec(u)^2) + Log(Cos(u)^2) folds for a
      // real u only; for Re(u) == Pi/2 and Im(u) != 0 the square Cos(u)^2 is a negative real
      return true;
    }
    if (!z.isNumericFunction(true)) {
      return false;
    }
    double re = z.re().evalfNaN();
    double im = z.im().evalfNaN();
    if (Double.isNaN(re) || Double.isNaN(im)) {
      return false;
    }
    if (Math.abs(im) > 1.0e-10 * Math.max(1.0, Math.abs(re))) {
      return true;
    }
    return re >= 0.0;
  }

  /**
   * The most bits the power <code>r^n</code> of {@link #tryTimesLog} may have: a larger one is no
   * simpler than <code>n*Log(r)</code>, and its squarings can't be interrupted by a time limit.
   */
  private static final long MAX_TIMES_LOG_BITS = 4096L;

  /**
   * Fold a numeric coefficient into the logarithm of a real number: <code>3*Log(2)</code> is
   * <code>Log(8)</code>. A fraction is folded if the argument has an exact root:
   * <code>3/2*Log(4)</code> is <code>Log(8)</code>.
   */
  private static @AllowNIL IExpr tryTimesLog(IAST timesAST) {
    if (timesAST.size() > 2 && timesAST.first().isFraction()) {
      return tryFractionTimesLog(timesAST);
    }
    if (timesAST.size() > 2 && timesAST.first().isInteger() && !timesAST.first().isMinusOne()) {
      long n = ((IInteger) timesAST.first()).toLongDefault(Long.MAX_VALUE);
      if (n == Long.MAX_VALUE || n == Long.MIN_VALUE) {
        return F.NIL;
      }
      long exponent = Math.abs(n);
      for (int i = 2; i < timesAST.size(); i++) {
        IExpr temp = timesAST.get(i);
        if (temp.isLog() && temp.first().isRational()) {
          IRational r = (IRational) temp.first();
          long bits = Math.max(r.numerator().bitLength(), r.denominator().bitLength());
          if (bits > 0 && exponent > MAX_TIMES_LOG_BITS / bits) {
            return F.NIL;
          }
        }
        if (temp.isLog() && temp.first().isReal()) {
          IAST result = timesAST.splice(i, 1, F.Log(S.Power.of(temp.first(), timesAST.first())));
          return result.splice(1).oneIdentity0();
        }
      }
    }
    return F.NIL;
  }

  /**
   * Fold <code>p/q*Log(r)</code> into <code>Log(s^p)</code> for a positive rational number
   * <code>r == s^q</code> with a rational <code>s</code>.
   *
   * @param timesAST a product with a fraction as the first factor
   * @return {@link F#NIL} if no logarithm has an argument with an exact <code>q</code>-th root
   */
  private static @AllowNIL IExpr tryFractionTimesLog(IAST timesAST) {
    IRational coefficient = (IRational) timesAST.first();
    for (int i = 2; i < timesAST.size(); i++) {
      IExpr log = timesAST.get(i);
      if (log.isLog() && log.first().isRational() && log.first().isPositive()) {
        IRational r = (IRational) log.first();
        IInteger numerator = exactRoot(r.numerator(), coefficient.denominator());
        IInteger denominator =
            numerator == null ? null : exactRoot(r.denominator(), coefficient.denominator());
        if (denominator != null) {
          long n = coefficient.numerator().abs().toLongDefault(Long.MAX_VALUE);
          long bits = Math.max(numerator.bitLength(), denominator.bitLength());
          if (n <= MAX_TIMES_LOG_BITS / bits) {
            IRational root = F.QQ(numerator, denominator).normalize();
            IExpr power = S.Power.of(root, coefficient.numerator());
            return timesAST.splice(i, 1, F.Log(power)).splice(1).oneIdentity0();
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * The integer <code>s</code> with <code>s^q == n</code>.
   *
   * @param n a positive integer
   * @param q an integer greater than <code>1</code>
   * @return <code>null</code> if there is no such integer
   */
  private static IInteger exactRoot(IInteger n, IInteger q) {
    if (n.isOne()) {
      return n;
    }
    IInteger[] power = n.perfectPower();
    if (power == null || !power[1].mod(q).isZero()) {
      return null;
    }
    return power[0].powerRational(power[1].div(q).toLongDefault());
  }

  final IsBasicExpressionVisitor isBasicAST = new IsBasicExpressionVisitor();

  /**
   * This function is used to determine the “weight” of an expression. For example by counting the
   * leafs of an expression with the <code>IExpr#leafCountSimplify()</code> method.
   */
  final Function<IExpr, Long> fComplexityFunction;

  /** If <code>true</code> we are in full simplify mode (i.e. function FullSimplify) */
  final boolean fFullSimplify;

  /**
   * If <code>true</code> the function FullSimplify is running; {@link #fFullSimplify} is also set
   * for the plain Simplify of a variable free number.
   */
  final boolean fFullSimplifyFunction;

  final boolean fNoApart;

  /** <code>true</code> inside of {@link #logarithmicArcTanh(IAST)} */
  private boolean fInLogarithmicForm = false;

  /** The current evaluation engine */
  final EvalEngine fEngine;

  /**
   * Memoizes {@link #tryTransformations(IExpr)}, shared with the visitors of the other passes of
   * the {@link #simplifyStep} fixpoint loop. See {@link #MAX_TRANSFORMATION_CACHE_SIZE}.
   */
  final Map<IExpr, IExpr> fTransformationCache;

  /**
   * The number of enclosing expressions whose arguments are rewritten: <code>0</code> while the
   * expression of the pass itself is rewritten.
   */
  private int fDepth = 0;

  /**
   * Memoizes {@link #tryTransformations(IExpr)} for the subexpressions in FullSimplify, whose
   * nested square roots don't win a tie. See {@link #offerNestedRadicalSum}.
   */
  private final Map<IExpr, IExpr> fInnerTransformationCache = new HashMap<>();

  public SimplifyUtil(Function<IExpr, Long> complexityFunction, boolean fullSimplify,
      EvalEngine engine, boolean noApart) {
    this(complexityFunction, fullSimplify, engine, noApart, new HashMap<>());
  }

  public SimplifyUtil(Function<IExpr, Long> complexityFunction, boolean fullSimplify,
      EvalEngine engine, boolean noApart, Map<IExpr, IExpr> transformationCache) {
    this(complexityFunction, fullSimplify, fullSimplify, engine, noApart, transformationCache);
  }

  public SimplifyUtil(Function<IExpr, Long> complexityFunction, boolean fullSimplify,
      boolean fullSimplifyFunction, EvalEngine engine, boolean noApart,
      Map<IExpr, IExpr> transformationCache) {
    super();
    fEngine = engine;
    fComplexityFunction = complexityFunction;
    fFullSimplify = fullSimplify;
    fFullSimplifyFunction = fullSimplifyFunction;
    fNoApart = noApart;
    fTransformationCache = transformationCache;
  }

  /** The results of {@link #isProvablyPositive(IExpr)} under the assumptions of this call. */
  private final Map<IExpr, Boolean> fPositiveCache = new HashMap<>();

  /** Memoizes {@link #isProvablyReal(IExpr)} under the assumptions of the evaluation. */
  private final Map<IExpr, Boolean> fRealCache = new HashMap<>();

  private IExpr eval(IExpr a) {
    return fEngine.evaluate(a);
  }

  /**
   * The logarithm of a trigonometric or hyperbolic quotient which is an inverse hyperbolic function
   * where the quotient is positive, e.g. <code>Log(Sec(u)+Tan(u)) == ArcTanh(Sin(u))</code> for
   * <code>Cos(u)&gt;0</code>. The condition must follow from the assumptions; a positive constant
   * factor of the quotient becomes a <code>Log</code> of its own.
   *
   * @return {@link F#NIL} if no rule applies
   */
  private @AllowNIL IExpr logOfTrigQuotient(IExpr log) {
    if (fEngine.getAssumptions() == null) {
      // every rule needs a sign which only assumptions can give
      return F.NIL;
    }
    IExpr arg = log.first();
    IExpr constant = F.C1;
    if (arg.isPlus()) {
      IExpr factored = eval(F.FactorTerms(arg));
      if (factored.isTimes() && factored.first().isRational() && factored.first().isPositive()) {
        constant = factored.first();
        arg = ((IAST) factored).rest().oneIdentity1();
      }
    } else if (arg.isTimes() && arg.first().isRational() && arg.first().isPositive()) {
      constant = arg.first();
      arg = ((IAST) arg).rest().oneIdentity1();
    }
    IExpr inner = firstTrigArgument(arg);
    if (inner.isNIL()) {
      return F.NIL;
    }
    final boolean small = arg.leafCount() <= 30;
    for (IExpr u : new IExpr[] {inner, eval(F.Times(F.C2, inner))}) {
      // the three signs the rules need, each decided once
      final boolean cosPositive = isAssumedTrue(F.Greater(F.Cos(u), F.C0));
      final boolean sinPositive = isAssumedTrue(F.Greater(F.Sin(u), F.C0));
      final boolean uPositive = isAssumedTrue(F.Greater(u, F.C0));
      if (!cosPositive && !sinPositive && !uPositive) {
        continue;
      }
      // {quotient, inverse hyperbolic function, sign it needs, whether it has a half angle}
      Object[][] rules = { //
          {F.Plus(F.Sec(u), F.Tan(u)), F.ArcTanh(F.Sin(u)), cosPositive, false},
          {F.Subtract(F.Sec(u), F.Tan(u)), F.Negate(F.ArcTanh(F.Sin(u))), cosPositive, false},
          {F.Plus(F.Csc(u), F.Cot(u)), F.ArcTanh(F.Cos(u)), sinPositive, false},
          {F.Subtract(F.Csc(u), F.Cot(u)), F.Negate(F.ArcTanh(F.Cos(u))), sinPositive, false},
          {F.Tan(F.Times(F.C1D2, u)), F.Negate(F.ArcTanh(F.Cos(u))), sinPositive, true},
          {F.Cot(F.Times(F.C1D2, u)), F.ArcTanh(F.Cos(u)), sinPositive, true},
          {F.Plus(F.Coth(u), F.Csch(u)), F.ArcCoth(F.Cosh(u)), uPositive, false},
          {F.Subtract(F.Coth(u), F.Csch(u)), F.Negate(F.ArcCoth(F.Cosh(u))), uPositive, false},
          {F.Tanh(F.Times(F.C1D2, u)), F.Negate(F.ArcCoth(F.Cosh(u))), uPositive, true},
          {F.Coth(F.Times(F.C1D2, u)), F.ArcCoth(F.Cosh(u)), uPositive, true}};
      for (Object[] rule : rules) {
        if (!(Boolean) rule[2]) {
          continue;
        }
        IExpr quotient = (IExpr) rule[0];
        // the argument may already be simplified into another form of the same quotient, like
        // 2*(-1+Cosh(x))*Csch(x) for 2*Coth(x)-2*Csch(x): then the exponential forms agree
        if (eval(quotient).equals(arg) || (small && !(Boolean) rule[3]
            && eval(F.Together(F.TrigToExp(F.Subtract(arg, quotient)))).isZero())) {
          return F.Plus(F.Log(constant), (IExpr) rule[1]);
        }
      }
    }
    return F.NIL;
  }

  /** The argument of the first trigonometric or hyperbolic function in <code>expr</code>. */
  private static @AllowNIL IExpr firstTrigArgument(IExpr expr) {
    IExpr[] found = {F.NIL};
    expr.isFree(x -> {
      if (found[0].isNIL() && x.isAST1() && (x.isTrigFunction() || x.isHyperbolicFunction())) {
        found[0] = x.first();
        return true;
      }
      return false;
    }, false);
    return found[0];
  }

  /** Whether <code>condition</code> follows from the assumptions of this simplification. */
  private boolean isAssumedTrue(IExpr condition) {
    IAssumptions assumptions = fEngine.getAssumptions();
    if (assumptions == null) {
      return false;
    }
    IExpr refined =
        AssumptionFunctions.refineAssumptions(condition, assumptions, fEngine);
    return eval(refined).isTrue();
  }

  /**
   * Apply a rewrite which offers its candidates to the result. An expression which the rewrite can
   * not handle is left as it is.
   *
   * @param rewrite returns the expression to go on with
   */
  private static IExpr rewriteOrSelf(IExpr expr, UnaryOperator<IExpr> rewrite) {
    try {
      return rewrite.apply(expr);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return expr;
    }
  }

  private void functionExpand(IExpr expr, SimplifiedResult sResult) {
    if (expr.isBooleanFunction()) {
      rewriteOrSelf(expr, x -> {
        sResult.checkLessPlusTimesPower(eval(F.BooleanMinimize(x)));
        return x;
      });
      return;
    }
    if (!fFullSimplify) {
      if (expr.isLog() || (expr.isPower() && expr.first().isAbs())) {
        rewriteOrSelf(expr, x -> {
          sResult.checkLessEqual(eval(F.FunctionExpand(x)));
          return x;
        });
      }
      return;
    }
    if (expr.isLog()) {
      rewriteOrSelf(expr, x -> {
        IExpr temp = logOfTrigQuotient(x);
        if (temp.isPresent()) {
          sResult.checkLessEqual(eval(temp));
        }
        return x;
      });
    }
    expr = rewriteOrSelf(expr, x -> functionExpanded(x, sResult));
    if (expr.isPower() && SqrtDenest.isSqrt(expr) && SqrtDenest.sqrtDepth(expr) >= 2
        && SqrtDenest.isAlgebraic(expr)) {
      // nested square roots, which aren't denested by FunctionExpand
      expr = rewriteOrSelf(expr, x -> {
        IExpr temp = SqrtDenest.sqrtdenest(x);
        return !temp.equals(x) && !denestsInSimplify(x, temp) && offerDenested(temp, sResult) //
            ? temp
            : x;
      });
    }
    if ((expr.isTimes() || expr.isPlus()) && GammaSimp.isCandidate(expr)) {
      // ratios and products of Gamma, Factorial, Binomial, Pochhammer and Beta functions
      expr = rewriteOrSelf(expr, x -> {
        IExpr temp = GammaSimp.combsimp(x);
        return !temp.equals(x) && sResult.checkLessPlusTimesPower(temp) ? temp : x;
      });
    }
    if (expr.isAST(S.Arg, 2)) {
      rewriteOrSelf(expr, x -> {
        sResult.checkLessPlusTimesPower(argReXImY(x.first().re(), x.first().im(), fEngine));
        return x;
      });
    } else if (expr.isAST(S.Mod, 3) && expr.first().isPlus()) {
      IExpr temp = modOfSum((IAST) expr.first(), expr.second());
      if (temp.isPresent()) {
        sResult.checkLessPlusTimesPower(temp);
      }
    } else if (expr.isTimes()) {
      rewriteOrSelf(expr, x -> contractFactors(x, sResult));
    }
  }

  /**
   * Offer a candidate which can have a nested square root denested; see
   * {@link #denestedLoses(IExpr)} for a tie.
   */
  private boolean offerDenested(IExpr candidate, SimplifiedResult sResult) {
    return denestedLoses(candidate) ? sResult.checkLess(candidate)
        : sResult.checkLessPlusTimesPower(candidate);
  }

  /** Offer <code>FunctionExpand(expr)</code>, and expanded if it isn't lighter. */
  private IExpr functionExpanded(IExpr expr, SimplifiedResult sResult) {
    IExpr temp = eval(F.FunctionExpand(expr));
    if (denestsInSimplify(expr, temp)) {
      // keep the nested root
      return expr;
    }
    if (offerDenested(temp, sResult)) {
      return temp;
    }
    if (!temp.equals(expr)) {
      // FunctionExpand can return a larger intermediate expression which only collapses after
      // the surrounding factors are expanded. Example: denesting Sqrt(3-Sqrt(5)) in
      // Sqrt(3-Sqrt(5))*(3+Sqrt(5))*(-Sqrt(2)+Sqrt(10)) grows the expression, but expanding the
      // denested product reduces it to 8.
      // Only expand: the full tryTransformations() pipeline would call Apart(), which for a
      // variable-free Times re-enters simplifyStep() in fullSimplify mode and comes back here,
      // recursing on an ever larger expression.
      IExpr expanded = F.evalExpandAll(temp, fEngine);
      if (offerDenested(expanded, sResult)) {
        return expanded;
      }
    }
    return expr;
  }

  /**
   * <code>Mod(Mod(a, m)+Mod(b, m)+x, m)</code> is <code>Mod(a+b+x, m)</code>.
   *
   * @return {@link F#NIL} if <code>sum</code> has no summand <code>Mod(a, m)</code>
   */
  private @AllowNIL IExpr modOfSum(IAST sum, IExpr m) {
    if (!sum.exists(x -> x.isAST(S.Mod, 3) && x.second().equals(m))) {
      return F.NIL;
    }
    IExpr terms = sum.map(x -> x.isAST(S.Mod, 3) && x.second().equals(m) ? x.first() : x, 1);
    return eval(F.Mod(terms, m));
  }

  /**
   * Split <code>Abs(x*y)</code> in a quotient of {@link S#Abs}, where the parts can cancel:
   * <code>Abs(x*y)/Abs(x)^2</code> is <code>Abs(y)/Abs(x)</code>.
   *
   * @return {@link F#NIL} if there are no such factors
   */
  private @AllowNIL IExpr splitAbsOfProduct(IAST timesAST) {
    if (!timesAST.exists(x -> x.isPower() && x.base().isAbs() && x.exponent().isNegative())) {
      return F.NIL;
    }
    IExpr split = timesAST.map(x -> {
      IExpr abs = x.isPower() && x.exponent().isInteger() ? x.base() : x;
      if (!abs.isAbs() || !abs.first().isTimes()) {
        return x;
      }
      IExpr product = ((IAST) abs.first()).mapThread(F.Abs(F.Slot1), 1);
      return abs == x ? product : F.Power(product, x.exponent());
    }, 1);
    return split.equals(timesAST) ? F.NIL : eval(split);
  }

  /** Offer the product with a factor <code>u</code> and a function of <code>u</code> contracted. */
  private IExpr contractFactors(IExpr expr, SimplifiedResult sResult) {
    // These rules cannot go into TIMES_ORDERLESS_MATCHER: one side is a bare pattern, and
    // that matcher indexes its rules by the head of each factor, so it has nothing to hash.
    // x_ * Conjugate(x_) := Abs(x)^2
    if (contractArgumentFactor(expr, S.Conjugate, u -> F.Sqr(F.Abs(u)), sResult)) {
      expr = sResult.result;
    }
    // x_ * Gamma(x_) := Gamma(1+x)
    if (contractArgumentFactor(expr, S.Gamma, u -> F.Gamma(F.Plus(F.C1, u)), sResult)) {
      expr = sResult.result;
    }
    if (expr.isTimes()) {
      IAST temp = TIMES_ORDERLESS_MATCHER.evaluateRepeatedNoCache((IAST) expr, fEngine);
      if (temp.isPresent()) {
        // The matcher hands back an unevaluated result — Abs(a)*Abs(b) comes out as
        // Times(Abs(a*b)^1), still carrying the Power(..,1) wrapper and the one-element
        // Times. Weighing that against the input makes a correct contraction lose on leaf
        // count, so evaluate it first, exactly as visitPlus() does for the Plus matcher.
        sResult.checkLessPlusTimesPower(eval(temp));
      }
    }
    return expr;
  }

  /**
   * A denested sum of two square roots doesn't win a tie with the nested root in Simplify, and in
   * FullSimplify not if {@link #offerNestedRadicalSum} prefers a nested root for that sum:
   * <code>Sqrt(62+24*Sqrt(3))</code> stays and isn't rewritten to <code>2*Sqrt(2)+3*Sqrt(6)</code>.
   */
  private boolean denestedLoses(IExpr denested) {
    return fFullSimplifyFunction && nestedRadicalWinsTie(denested, this);
  }

  /**
   * Plain Simplify doesn't denest square roots, even where that is cheaper:
   * <code>Sqrt(28-10*Sqrt(3))</code> stays and doesn't become <code>5-Sqrt(3)</code>.
   *
   * @param expr the expression
   * @param rewritten its rewritten form
   * @return <code>true</code> if <code>rewritten</code> has to be dropped
   */
  private boolean denestsInSimplify(IExpr expr, IExpr rewritten) {
    return !fFullSimplifyFunction && hasNestedSquareRoot(expr) && !hasNestedSquareRoot(rewritten);
  }

  /** The time for the proof that a sum of radicals is zero. */
  private static final long ALGEBRAIC_ZERO_MILLIS = 1000L;

  /** The largest sum of radicals which is tested for zero. */
  private static final int ALGEBRAIC_ZERO_LEAFCOUNT = 120;

  /** The precision in which a sum of radicals is compared with a rational number. */
  private static final int ALGEBRAIC_ZERO_DIGITS = 40;

  /** The largest difference in that precision, relative to the size of the summands. */
  private static final double ALGEBRAIC_ZERO_TOLERANCE = 1.0e-30;

  /** The largest denominator of a rational number a sum of radicals is tested for. */
  private static final int ALGEBRAIC_RATIONAL_DENOMINATOR = 10000;

  /**
   * The sum with its summands which are radicals of rational numbers replaced by the rational
   * number they add up to: <code>Sqrt(1+Sqrt(2))-(3+2*Sqrt(2))^(1/4)</code> is <code>0</code> in
   * <code>x+5+Sqrt(1+Sqrt(2))-(3+2*Sqrt(2))^(1/4)</code>, which is <code>x+5</code>.
   *
   * @return {@link F#NIL} if there are no such summands
   */
  private @AllowNIL IExpr withoutAlgebraicZero(IAST plusAST) {
    IASTAppendable radicals = F.PlusAlloc(plusAST.size());
    IASTAppendable rest = F.PlusAlloc(plusAST.size());
    plusAST.forEach(
        x -> (!x.isRational() && isAlgebraicConstant(x) ? radicals : rest).append(x));
    if (radicals.argSize() < 2) {
      return F.NIL;
    }
    IExpr value = algebraicRationalValue(radicals);
    if (value.isNIL()) {
      return F.NIL;
    }
    if (!value.isZero()) {
      rest.append(value);
    }
    return rest.isAST0() ? F.C0 : eval(rest.oneIdentity0());
  }

  /**
   * The rational number which a variable free sum of radicals of rational numbers is. A sum which
   * is near a rational number with a small denominator is proved to be it by its minimal
   * polynomial (<code>RootReduce</code>), under a time limit.
   *
   * @return {@link F#NIL} if the sum isn't shown to be rational
   */
  private @AllowNIL IExpr algebraicRationalValue(IAST plusAST) {
    if (plusAST.leafCount() > ALGEBRAIC_ZERO_LEAFCOUNT
        || !plusAST.has(x -> x.isPower() && !x.exponent().isInteger(), false)) {
      return F.NIL;
    }
    try {
      Complex value = plusAST.evalfc();
      double scale = 0.0;
      for (int i = 1; i < plusAST.size(); i++) {
        scale += plusAST.get(i).evalfc().norm();
      }
      double tolerance = 1.0e-10 * scale;
      if (!(Math.abs(value.getImaginary()) <= tolerance)) {
        return F.NIL;
      }
      double real = value.getReal();
      IExpr candidate = F.C0;
      if (!(Math.abs(real) <= tolerance)) {
        Fraction nearest =
            new Fraction(real, ALGEBRAIC_RATIONAL_DENOMINATOR);
        if (!(Math.abs(nearest.doubleValue() - real) <= tolerance)) {
          return F.NIL;
        }
        candidate = F.QQ(nearest.getNumerator(), nearest.getDenominator());
      }
      // most sums larger than 100 are that near to a fraction, the proof runs for the few which
      // agree with it in a higher precision too
      IExpr difference = fEngine.evaluate(F.Quiet(
          F.N(F.Subtract(plusAST, candidate), F.ZZ(ALGEBRAIC_ZERO_DIGITS))));
      if (!difference.isNumber()
          || !(difference.evalfc().norm() <= ALGEBRAIC_ZERO_TOLERANCE * scale)) {
        return F.NIL;
      }
      IExpr reduced =
          TimeLimits.evaluateOrNil(F.Quiet(F.RootReduce(plusAST)), ALGEBRAIC_ZERO_MILLIS);
      return reduced.isPresent() && reduced.isRational() ? reduced : F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * A root of a positive sum of radicals of rational numbers, other than a square root, written
   * with square roots only: <code>(7+5*Sqrt(2))^(1/3) == 1+Sqrt(2)</code>,
   * <code>(3+2*Sqrt(2))^(1/4) == Sqrt(1+Sqrt(2))</code>. The root of a negative radicand, and a
   * root which needs a cube or higher root, like <code>(8+6*3^(1/3)+6*3^(2/3))^(1/3)</code>, stay.
   *
   * @return {@link F#NIL} if the root isn't denested
   */
  private @AllowNIL IExpr denestedHigherRoot(IAST powerAST) {
    IExpr base = powerAST.base();
    if (!base.isAST() || powerAST.leafCount() > ALGEBRAIC_ZERO_LEAFCOUNT
        || !isAlgebraicConstant(base) || !isInQuadraticField(base)) {
      // only a radicand a+b*Sqrt(d) goes through RootReduce: the root of another radicand is
      // seldom written with square roots, and RootReduce of it may take long
      return F.NIL;
    }
    try {
      Complex radicand = base.evalfc();
      if (radicand.getImaginary() != 0.0 || !(radicand.getReal() > 0.0)) {
        return F.NIL;
      }
      IExpr denested = TimeLimits
          .evaluateOrNil(F.Quiet(F.ToRadicals(F.RootReduce(powerAST))), ALGEBRAIC_ZERO_MILLIS);
      if (denested.isNIL() || denested.equals(powerAST)
          || denested.has(SimplifyUtil::isRootAboveSquareRoot, true)) {
        return F.NIL;
      }
      Complex value = powerAST.evalfc();
      if (!(denested.evalfc().subtract(value).norm() <= 1.0e-10 * value.norm())) {
        return F.NIL;
      }
      return denested;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Is the variable free expression a number of a quadratic field: all its radicals are square
   * roots <code>d^(k/2)</code> of one rational number <code>d</code>?
   */
  private static boolean isInQuadraticField(IExpr expr) {
    Set<IExpr> radicands = new HashSet<IExpr>();
    boolean otherRadical = expr.has(x -> {
      if (!x.isPower()) {
        return false;
      }
      if (x.base().isRational() && x.exponent().isFraction()
          && ((IFraction) x.exponent()).denominator().equals(F.C2)) {
        radicands.add(x.base());
        return radicands.size() > 1;
      }
      return true;
    }, false);
    return !otherRadical && radicands.size() == 1;
  }

  /** A <code>Root</code> object or a power whose exponent isn't an integer or a half integer. */
  private static boolean isRootAboveSquareRoot(IExpr expr) {
    if (expr == S.Root || expr == S.RootSum) {
      return true;
    }
    if (expr.isPower() && expr.exponent().isFraction()) {
      return !((IFraction) expr.exponent()).denominator().equals(F.C2);
    }
    return expr.isPower() && !expr.exponent().isRational();
  }

  /** Rational numbers, also complex ones, and their sums, products and rational powers. */
  private static boolean isAlgebraicConstant(IExpr expr) {
    if (expr.isNumber()) {
      return expr.isRational() || (expr.isComplex() && expr.isExactNumber());
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(SimplifyUtil::isAlgebraicConstant);
    }
    if (expr.isPower()) {
      return expr.exponent().isRational() && isAlgebraicConstant(expr.base());
    }
    return false;
  }

  /** A square root whose radicand has a square root. */
  private static boolean hasNestedSquareRoot(IExpr expr) {
    return expr.has(
        x -> x.isHalfIntegerPower() && x.base().has(IExpr::isHalfIntegerPower, true), true);
  }

  /**
   * Can <code>a^c*b^c</code> be written as <code>(a*b)^c</code>? For an integer <code>c</code>, or
   * if <code>a</code> or <code>b</code> is a nonnegative real, or if <code>a+b</code> is: then the
   * arguments of <code>a</code> and <code>b</code> add up to an argument in <code>(-Pi, Pi]</code>.
   * Without that <code>Sqrt(x-1)*Sqrt(x+1)</code> is <code>-Sqrt(x^2-1)</code> at <code>x=-2</code>,
   * and <code>Sqrt(-2-x)*Sqrt(-2+x)</code> is <code>-Sqrt(4-x^2)</code> at <code>x=0</code>.
   */
  private boolean powersMerge(IExpr a, IExpr b, IExpr exponent) {
    if (exponent.isInteger() || a.isNonNegativeResult() || b.isNonNegativeResult()) {
      return true;
    }
    return eval(F.Plus(a, b)).isNonNegativeResult();
  }

  /**
   * Merge the factors with the same exponent, which don't have to be neighbours:
   * <code>a^c*u*b^c</code> is <code>(a*b)^c*u</code>. For <code>x>=-1</code> the product
   * <code>Sqrt(x-1)*Sqrt(x+1)/x</code> is <code>Sqrt(x^2-1)/x</code>.
   *
   * @return the evaluated product or {@link F#NIL} if no two factors are merged
   */
  private @AllowNIL IExpr mergePowers(IAST timesAST) {
    IASTAppendable result = F.NIL;
    IAST times = timesAST;
    for (int i = 1; i < times.argSize(); i++) {
      if (!times.get(i).isPower()) {
        continue;
      }
      final IExpr exponent = times.get(i).exponent();
      int j = i + 1;
      while (j < times.size()) {
        final IExpr factor = times.get(j);
        final IExpr base = factor.isPower() && factor.exponent().equals(exponent) //
            ? mergeBases(times.get(i).base(), factor.base(), exponent)
            : F.NIL;
        if (base.isPresent()) {
          if (result.isNIL()) {
            result = timesAST.copyAppendable();
            times = result;
          }
          result.set(i, F.Power(base, exponent));
          result.remove(j);
        } else {
          j++;
        }
      }
    }
    return result.isPresent() ? eval(result.oneIdentity1()) : F.NIL;
  }

  /**
   * The expanded product <code>a*b</code>, if <code>a^c*b^c</code> is <code>(a*b)^c</code> and the
   * product isn't much larger than its factors. A numeric constant isn't multiplied into a symbolic
   * base: <code>Sqrt(1+Sqrt(2))*Sqrt(u)</code> is simpler than <code>Sqrt(u+Sqrt(2)*u)</code>.
   *
   * @return {@link F#NIL} if the powers shouldn't be merged
   */
  private @AllowNIL IExpr mergeBases(IExpr a, IExpr b, IExpr exponent) {
    if (a.isNumericFunction() != b.isNumericFunction()) {
      return F.NIL;
    }
    final long maxLeafCount = a.leafCountSimplify() + b.leafCountSimplify() + 4;
    if (maxLeafCount >= Config.MAX_SIMPLIFY_FACTOR_LEAFCOUNT) {
      return F.NIL;
    }
    // an integer power or a symbolic power is merged only for a nonnegative sum of the bases
    final boolean merge = exponent.isFraction() //
        ? powersMerge(a, b, exponent)
        : eval(F.Plus(a, b)).isNonNegativeResult();
    if (!merge) {
      return F.NIL;
    }
    final IExpr product = F.evalExpand(F.Times(a, b));
    return product.leafCountSimplify() <= maxLeafCount ? product : F.NIL;
  }

  /**
   * Try reducing for {@link S#Plus} expressions in the denominators of the {@link S#Times} function
   * by creating a conjugate expression and use the rule <code>(a+b)*(a-b) == a^2 - b^2</code>
   * 
   * @param timesAST
   * @param sResult
   */
  private @AllowNIL IExpr reduceConjugateFactors(IASTMutable timesAST, SimplifiedResult sResult) {
    IExpr temp;
    IASTAppendable newTimes = F.NIL;
    int i = 1;
    int lastIndex = -1;
    int lastPosition = -1;
    // the factors of timesAST which a pair has merged into one factor of newTimes: the factor
    // i of timesAST is the factor i - removed of newTimes
    int removed = 0;
    INumber numberFactors = F.C1;
    IExpr exprFactors = F.C1;
    while (i < timesAST.size()) {
      IExpr timesArg = timesAST.get(i);
      if (timesArg.isPower()) {
        IExpr base = timesArg.base();
        IExpr exponent = timesArg.exponent();
        if (timesArg.isPowerReciprocal()) {
          if (base.isPlus() && base.argSize() >= 2 && base.argSize() <= 10) {
            // try multiplying the conjugate
            // example plusDenominator(5+Sqrt(17)) => plusConjugate(5-Sqrt(17))
            IAST plusDenominator = (IAST) base;
            // search for prefered Sqrt() expressions
            int index = plusDenominator.lastIndexOf(x -> (x.isSqrt() && x.first().isNumber()) //
                || (x.isTimes() && x.last().isSqrt() && x.last().first().isNumber()));
            if (index == -1) {
              index = plusDenominator.lastIndexOf(x -> x.isSqrt() //
                  || (x.isTimes() && x.last().isSqrt()));
              if (index == -1) {
                // fall back to default
                index = plusDenominator.argSize();
              }
            }
            IAST plusConjugate =
                plusDenominator.setAtCopy(index, plusDenominator.get(index).negate());
            // example (5+Sqrt(17)) * (5-Sqrt(17))
            IExpr newDenominator = eval(F.Expand(F.Times(plusDenominator, plusConjugate)));
            if (!newDenominator.isZero()
                && newDenominator.leafCount() < plusDenominator.leafCount()) {
              IExpr inversedDenominator = newDenominator.inverse();
              if (inversedDenominator.isNumber()) {
                numberFactors = numberFactors.times((INumber) inversedDenominator);
              } else {
                exprFactors = exprFactors.times(inversedDenominator);
              }
              // replace the reciprocal Power in the timesAST[i] with the plusConjugate
              if (newTimes.isPresent()) {
                newTimes.set(i - removed, plusConjugate);
              } else {
                newTimes = timesAST.setAtClone(i, plusConjugate);
              }
              i++;
              continue; // while
            }
          }
        }
        if ((i + 1 < timesAST.size())
            && ((fFullSimplify && base.isAST()) || (base.isPlus() && base.first().isReal()))) {
          IExpr rhs = timesAST.get(i + 1);
          if (rhs.isPower() && rhs.exponent().equals(exponent) //
              && ((fFullSimplify && rhs.base().isAST())
                  || (rhs.base().isPlus() && rhs.base().first().equals(base.first())))
              && powersMerge(base, rhs.base(), exponent)) {
            if (fFullSimplify) {
              IAST test = F.Times(base, rhs.base());
              long minCounter = fComplexityFunction.apply(test);
              temp = simplifyStep(test, F.NIL, fComplexityFunction, minCounter, fFullSimplify,
                  false, fEngine);
              if (temp.isPresent()) {
                IExpr powerSimplified = F.Power(temp, rhs.exponent());
                if (newTimes.isPresent()) {
                  newTimes.set(i - removed, powerSimplified);
                } else {
                  newTimes = timesAST.setAtClone(i, powerSimplified);
                }
                // the factor rhs is in the merged one: it is removed, and it isn't the first
                // factor of the next pair - that would put it into the product a second time
                newTimes.remove(i - removed + 1);
                removed++;
                i += 2;
                continue; // while
              }
            } else {
              IExpr lhsRest = base.rest();
              IExpr rhsRest = rhs.base().rest();
              IExpr zeroCandidate = eval(F.Plus(lhsRest, rhsRest));
              if (zeroCandidate.isZero()) {
                // found something like: (2-rest)^(z) * (2+rest)^(z) ==> (4-rest^2)^(z)
                IExpr powerSimplified =
                    F.Power(F.Subtract(F.Sqr(rhs.base().first()), F.Sqr(lhsRest)), rhs.exponent());
                if (newTimes.isPresent()) {
                  newTimes.set(i - removed, powerSimplified);
                } else {
                  newTimes = timesAST.setAtClone(i, powerSimplified);
                }
                newTimes.remove(i - removed + 1);
                removed++;
                i += 2;
                continue; // while
              }
            }
          }
        }
      }

      if (timesArg.isPlus()) {
        IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(timesArg.first());
        if (negExpr.isPresent()) {
          // try avoiding negative expressions in the first arg of Plus()
          if (lastIndex < 0) {
            lastIndex = i;
            lastPosition = i - removed;
          } else {

            if (newTimes.isNIL()) {
              newTimes = timesAST.copyAppendable();
            }
            newTimes.set(lastPosition, timesAST.get(lastIndex).negate());
            newTimes.set(i - removed, timesArg.negate());
            lastIndex = -1;
            i++;
            continue; // while
          }
        }
      }
      i++;
    }
    if (newTimes.isPresent()) {
      sResult.result = timesAST;
      try {
        if (exprFactors.isOne()) {
          temp = eval(newTimes);
          IExpr temp2 = numberFactors.times(temp);
          // a quotient of radicals of rationals keeps its form on a tie: Sqrt(5)/(2+Sqrt(3)),
          // not Sqrt(5)*(2-Sqrt(3))
          if (timesAST.isFree(x -> x.isAtom() && !x.isRational(), false)
              ? sResult.checkLess(temp2)
              : sResult.checkLessEqual(temp2)) {
            if (temp2.isAtom()) {
              return temp2;
            }
          }
        } else {
          // the number factors follow after the expansion, once
          temp = F.Times(exprFactors, newTimes);
        }
        temp = eval(F.Expand(temp));
        temp = numberFactors.times(temp);
        if (sResult.checkLessPlusTimesPower(temp)) {
          if (temp.isAtom()) {
            return temp;
          }
        }
        if (temp.isTimes()) {
          temp = eval(F.Expand(temp));
          if (sResult.checkLessPlusTimesPower(temp)) {
            if (temp.isAtom()) {
              return temp;
            }
          }
        }

      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(fFullSimplify ? S.FullSimplify : S.Simplify, rex, EvalEngine.get());
      }
    }
    return F.NIL;
  }

  private @AllowNIL IExpr reduceNumberFactor(IASTMutable timesAST) {
    IExpr temp;
    IASTAppendable basicTimes = F.TimesAlloc(timesAST.size());
    IASTAppendable restTimes = F.TimesAlloc(timesAST.size());
    INumber number = null;
    IExpr arg1 = timesAST.arg1();

    if (arg1.isNumber()) {
      if (!arg1.isZero()) {
        number = (INumber) arg1;
      }
    } else if (arg1.isPlus()) { // && arg1.first().isNumber()) {
      long minCounter = fComplexityFunction.apply(arg1);
      IExpr imPart = AbstractFunctionEvaluator.getComplexExpr(arg1.first(), F.CI);
      if (imPart.isPresent()) {
        IExpr negativeAST = eval(F.Distribute(F.Times(F.CI, arg1)));
        long count = fComplexityFunction.apply(negativeAST);
        if (count <= minCounter) {
          return eval(F.Times(negativeAST, F.Distribute(F.Times(F.CNI, timesAST.rest()))));
        }
      } else {
        IExpr negativeAST = eval(F.Distribute(F.Times(F.CN1, arg1)));
        long count = fComplexityFunction.apply(negativeAST);
        if (count <= minCounter) {
          IASTAppendable result = F.TimesAlloc(timesAST.size());
          result.append(F.CN1);
          result.append(negativeAST);
          result.appendAll(timesAST, 2, timesAST.size());
          return result;
        }
      }
    }
    IExpr reduced = F.NIL;
    for (int i = 1; i < timesAST.size(); i++) {
      temp = timesAST.get(i);
      if (temp.accept(isBasicAST)) {
        if (i != 1 && number != null) {
          if (temp.isPlus()) {
            // <number> * Plus[.....]
            reduced = tryExpand(timesAST, (IAST) temp, number, i, false);
          } else if (temp.isPowerReciprocal() && temp.base().isPlus()) {
            // <number> * Power[Plus[...], -1 ]
            reduced = tryExpand(timesAST, (IAST) temp.base(), number.inverse(), i, true);
          }
          if (reduced.isPresent()) {
            return reduced;
          }
        }
        basicTimes.append(temp);
      } else {
        restTimes.append(temp);
      }
    }

    if (basicTimes.size() > 1) {
      temp = tryTransformations(basicTimes.oneIdentity0());
      if (temp.isPresent()) {
        if (restTimes.isAST0()) {
          return temp;
        }
        // evaluated, so that the product is flat: F.Times(temp, restTimes) nested a one-element
        // Times(...) into the tree, which then fooled every leaf count downstream
        restTimes.append(temp);
        return eval(restTimes);
      }
    }
    return F.NIL;
  }

  /**
   * Check if <code>plusAST</code> has the form <code>+/- 1 + ... + ... </code>. Try to find a
   * trigonometric or hyperbolic function <code>+/- trig(x)^2</code> in the rest of the <code>
   * plusAST</code> and simplify if possible.
   *
   * @param plusAST
   * @return <code>F.NIL</code> if no simplification was found
   */
  private @AllowNIL IExpr tryArg1IsOnePlus(IASTMutable plusAST, SimplifiedResult sResult) {
    IExpr plusArg1 = plusAST.arg1();
    if (plusArg1.isOne() || plusArg1.isMinusOne()) {
      int iterIndx = 2;
      while (iterIndx > 0) {
        int[] indx = plusASTIndexOf(plusAST, iterIndx);
        if (indx[0] > 0) {
          IExpr transformResult = F.NIL;
          boolean negate = false;
          // for SQR_ARG the summand is the Power itself, for NEGATIVE_SQR_ARG it is
          // Times(-1, Power(...))
          IExpr summand = plusAST.get(indx[0]);
          IAST power = (IAST) (indx[1] == SQR_ARG ? summand : summand.second());
          IAST trigFunction = (IAST) power.base();
          PythagoreanIdentity identity =
              pythagoreanIdentity(plusArg1.isOne(), indx[1], trigFunction.headID());
          if (identity != null) {
            transformResult = F.unaryAST1(identity.resultHead, trigFunction.arg1());
            negate = identity.negate;
          }

          if (transformResult.isPresent()) {
            // remove -1 or +1 from first position
            IASTMutable result = plusAST.removeAtCopy(1);
            if (negate) {
              result.set(indx[0] - 1, F.Power(transformResult, F.C2).negate());
            } else {
              result.set(indx[0] - 1, F.Power(transformResult, F.C2));
            }
            // evaluated: the rewritten summand can merge with another one, and an unevaluated
            // Sin(y)^2+Sin(y)^2 would be weighed and returned as it is
            IExpr temp = eval(result.oneIdentity0());
            if (temp.isPlus()) {
              sResult.checkLessPlusTimesPower(temp);
              return F.NIL;
            }
            return temp;
          }
          iterIndx = indx[0] + 1;
          continue;
        }
        return F.NIL;
      }
    }
    return F.NIL;
  }

  private @AllowNIL IExpr tryExpand(IAST timesAST, IAST plusAST, INumber arg1, int i,
      boolean isPowerReciprocal) {
    IExpr expandedAst = tryExpandTransformation(plusAST, F.Times(arg1, plusAST));
    if (expandedAst.isPresent()) {
      IASTAppendable result = F.TimesAlloc(timesAST.size());
      // ast.range(2, ast.size()).toList(result.args());
      result.appendAll(timesAST, 2, timesAST.size());
      if (isPowerReciprocal) {
        result.set(i - 1, F.Power(expandedAst, F.CN1));
      } else {
        result.set(i - 1, expandedAst);
      }
      return result;
    }
    return F.NIL;
  }

  private @AllowNIL IExpr tryExpandTransformation(IExpr original, IExpr test) {
    long minCounter = fComplexityFunction.apply(original);
    IExpr temp;
    long count;

    try {
      temp = F.evalExpand(test);
      if (temp != test) {
        IExpr simplified = temp.accept(this);
        // Fallback to temp if the visitor yields NIL (e.g., for atomic integers like 1)
        IExpr result = simplified.isPresent() ? simplified : temp;
        count = fComplexityFunction.apply(result);
        if (count < minCounter) {
          return result;
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }

    return F.NIL;
  }

  /**
   * Try <code>F.PolynomialQuotientRemainder(numerator, denominator, variable)</code> for different
   * variables and numerator, denominator combinations.
   *
   * @param numerator
   * @param denominator
   * @param sResult
   */
  private void tryPolynomialQuotientRemainder(IExpr numerator, IExpr denominator,
      SimplifiedResult sResult) {
    VariablesSet variables = new VariablesSet(numerator);
    variables.addVarList(denominator);
    IAST varList = variables.getVarList();
    for (int i = 1; i < varList.size(); i++) {
      IExpr quotient = polynomialQuotient(numerator, denominator, varList.get(i));
      if (quotient.isPresent() && sResult.checkLessPlusTimesPower(quotient)) {
        return;
      }
    }
    for (int i = 1; i < varList.size(); i++) {
      IExpr quotient = polynomialQuotient(denominator, numerator, varList.get(i));
      if (quotient.isPresent() && sResult.checkLessPlusTimesPower(quotient.reciprocal())) {
        return;
      }
    }
  }

  /**
   * Divide <code>dividend</code> by <code>divisor</code> as polynomials in <code>variable</code>.
   *
   * <p>
   * A quotient with a sum in a denominator is rejected. The division works over rational functions
   * in the other variables, so a divisor that does not divide the dividend can still come back with
   * a zero remainder and a quotient that merely rearranges the fraction: dividing
   * <code>-c*e*g+b*f*g+c*d*h-a*f*h-b*d*i+a*e*i</code> by <code>-f*h+e*i</code> in <code>a</code>
   * gives <code>a+(-c*e*g+b*f*g+c*d*h-b*d*i)/(-f*h+e*i)</code>, and the reciprocal of that nested
   * fraction weighed one leaf less than the matrix inverse entry it replaced. A quotient like
   * <code>b+c*Tanh(x)</code> — from <code>Cosh(x)/(b*Cosh(x)+c*Sinh(x))</code> divided in
   * <code>Cosh(x)</code> — is still accepted.
   *
   * @param dividend the dividend
   * @param divisor the divisor
   * @param variable the variable to divide in
   * @return the quotient, or {@link F#NIL} if the division leaves a remainder or a quotient with a
   *         sum in a denominator
   */
  private static @AllowNIL IExpr polynomialQuotient(IExpr dividend, IExpr divisor, IExpr variable) {
    // quiet: the parts of the simplified expression needn't be polynomials
    IExpr temp =
        EvalEngine.get().evalQuiet(F.PolynomialQuotientRemainder(dividend, divisor, variable));
    if (temp.isList2() && temp.second().isZero() && !temp.first()
        .has(x -> x.isPower() && x.base().isPlus() && isNegativeExponent(x.exponent()), true)) {
      return temp.first();
    }
    return F.NIL;
  }

  /**
   * Move a leading minus sign out of the denominator of a fraction, e.g. rewrite
   * <code>(I*2*x)/(-1-x^2)</code> as <code>(-2*I*x)/(1+x^2)</code>. Both denote the same value, but
   * the negated denominator weighs less.
   *
   * @param expr a fraction to normalize
   * @param util the visitor whose evaluation engine to use
   * @return the normalized fraction, or {@link F#NIL} if the denominator does not lead with a
   *         negative term
   */
  private static @AllowNIL IExpr normalizeDenominatorSign(IExpr expr, SimplifyUtil util) {
    if (!expr.isTimes() && !expr.isPower()) {
      return F.NIL;
    }
    IExpr denominator = util.eval(F.Denominator(expr));
    if (denominator.isPlus() && denominator.first().isNegative()) {
      IExpr numerator = util.eval(F.Numerator(expr));
      return util.eval(F.Divide(numerator.negate(), denominator.negate()));
    }
    return F.NIL;
  }

  /**
   * Tie-break for pulling a common factor out of a {@link S#Plus}. The factored form and the sum
   * usually weigh the same, so the complexity function cannot decide between them.
   *
   * <p>
   * Take the factored form when the sum is a polynomial in its variables, or — for a non-polynomial
   * sum — when the factor pulled out is a plain number and no reciprocal power of a variable
   * remains behind:
   *
   * <pre>
   * 3*x+6                            -&gt; 3*(2+x)               polynomial
   * Pi*x+6*x^7                       -&gt; x*(Pi+6*x^6)          polynomial, symbolic factor
   * z+11*z^2+11*z^3+z^4              -&gt; z*(1+11*z+11*z^2+z^3) polynomial, symbolic factor
   * 1/2-(-1)^n/2                     -&gt; 1/2*(1-(-1)^n)        numeric factor, no 1/x left
   * 4*Cos(u)-4*x^2*Sin(u)-...        -&gt; 4*(Cos(u)-...)        numeric factor, no 1/x left
   * 4+2/x                            -&gt; 4+2/x                 remainder 2+1/x has 1/x
   * -4/5+6/(5*x)                     -&gt; -4/5+6/(5*x)          remainder has 1/x
   * n*C(1)/E^2+n*Log(Log(n))/Log(2)  -&gt; stays a sum           not polynomial, factor n symbolic
   * </pre>
   *
   * @param original the sum a common factor was pulled out of
   * @param factored the result of factoring that common term out
   * @return <code>true</code> if the factored form should win a complexity tie
   */
  private static boolean prefersFactoredPlus(IExpr original, IExpr factored) {
    if (!factored.isTimes()) {
      return false;
    }
    if (original.isPlus()) {
      VariablesSet variables = new VariablesSet(original);
      if (original.isPolynomial(variables.getVarList())) {
        return true;
      }
    }
    IAST times = (IAST) factored;
    if (!times.arg1().isNumber()) {
      return false;
    }
    // a reciprocal power of a variable, e.g. x^(-1); E^(-2) does not count, its base is a constant
    return times.rest().oneIdentity1().isFree(
        x -> x.isPower() && x.exponent().isNegative() && !x.base().isNumericFunction(), true);
  }

  /** The largest sum of square roots whose common factor is searched. */
  private static final int MAX_RADICAL_SUM_TERMS = 16;

  /** The number <code>coefficient*Sqrt(radicand)</code> with a positive integer radicand. */
  private record SquareRootTerm(IRational coefficient, IInteger radicand) {

    SquareRootTerm {
      // equal numbers have to be equal terms: an integer and not a fraction n/1
      coefficient = coefficient.normalize();
    }

    /**
     * @return <code>null</code> if <code>term</code> is neither a rational number nor a rational
     *         multiple of the square root of one
     */
    static SquareRootTerm of(IExpr term) {
      IRational coefficient = F.C1;
      IExpr radical = term;
      if (term.isTimes2() && term.first().isRational()) {
        coefficient = (IRational) term.first();
        radical = term.second();
      }
      if (radical.isRational()) {
        return new SquareRootTerm(coefficient.multiply((IRational) radical), F.C1);
      }
      if (radical.isPower() && radical.exponent().equals(F.C1D2) && radical.base().isRational()
          && ((IRational) radical.base()).isPositive()) {
        // c*Sqrt(p/q) == c/q*Sqrt(p*q)
        IRational radicand = (IRational) radical.base();
        IInteger denominator = radicand.denominator();
        return new SquareRootTerm(coefficient.divideBy(denominator),
            radicand.numerator().multiply(denominator));
      }
      return null;
    }

    /** The product, with the common divisor of the radicands taken out of the root. */
    SquareRootTerm times(SquareRootTerm other) {
      IInteger gcd = radicand.gcd(other.radicand);
      return new SquareRootTerm(coefficient.multiply(other.coefficient).multiply(gcd),
          radicand.div(gcd).multiply(other.radicand.div(gcd)));
    }

    /** <code>1/(c*Sqrt(n))</code> is <code>1/(c*n)*Sqrt(n)</code>. */
    SquareRootTerm inverse() {
      return new SquareRootTerm(coefficient.multiply(radicand).inverse(), radicand);
    }

    IExpr toExpr() {
      return F.Times(coefficient, F.Sqrt(radicand));
    }
  }

  /**
   * Factor a sum of square roots with a rational term, whose terms are the products of the terms of
   * two shorter sums: <code>2+2*Sqrt(2)+Sqrt(3)+Sqrt(6)</code> is
   * <code>(1+Sqrt(2))*(2+Sqrt(3))</code>. {@link S#Factor} takes the roots for constants.
   *
   * @return {@link F#NIL} if the sum is no such product
   */
  private static @AllowNIL IExpr factorSquareRootSum(IAST plusAST, EvalEngine engine) {
    final int n = plusAST.argSize();
    if (n < 4 || (n & 1) == 1 || n > MAX_RADICAL_SUM_TERMS || !plusAST.arg1().isRational()) {
      return F.NIL;
    }
    List<SquareRootTerm> terms = new ArrayList<>(n);
    for (IExpr term : plusAST) {
      SquareRootTerm rootTerm = SquareRootTerm.of(term);
      if (rootTerm == null) {
        return F.NIL;
      }
      terms.add(rootTerm);
    }
    SquareRootTerm inverse = terms.get(0).inverse();
    for (int i = 1; i < n; i++) {
      // sum == cofactor*(1+ratio), if the terms are pairs {t, t*ratio}
      SquareRootTerm ratio = terms.get(i).times(inverse);
      List<SquareRootTerm> cofactor = halfOfPairs(terms, ratio);
      if (cofactor != null) {
        IASTAppendable rest = F.PlusAlloc(n / 2);
        IRational content = F.C0;
        for (SquareRootTerm term : cofactor) {
          content = content.gcd(term.coefficient.abs());
        }
        for (SquareRootTerm term : cofactor) {
          rest.append(
              new SquareRootTerm(term.coefficient.divideBy(content), term.radicand).toExpr());
        }
        IExpr first = engine.evaluate(rest);
        IExpr second = engine.evaluate(F.Plus(content, F.Times(content, ratio.toExpr())));
        IExpr factored = first.isPlus() ? factorSquareRootSum((IAST) first, engine) : F.NIL;
        return engine.evaluate(F.Times(factored.orElse(first), second));
      }
    }
    return F.NIL;
  }

  /**
   * Split the terms into pairs <code>{t, t*ratio}</code>.
   *
   * @return the first members of the pairs or <code>null</code>
   */
  private static List<SquareRootTerm> halfOfPairs(List<SquareRootTerm> terms,
      SquareRootTerm ratio) {
    List<SquareRootTerm> unused = new ArrayList<>(terms);
    List<SquareRootTerm> result = new ArrayList<>(terms.size() / 2);
    SquareRootTerm inverse = ratio.inverse();
    while (!unused.isEmpty()) {
      SquareRootTerm term = unused.remove(0);
      if (unused.remove(term.times(ratio))) {
        result.add(term);
      } else {
        SquareRootTerm first = term.times(inverse);
        if (!unused.remove(first)) {
          return null;
        }
        result.add(first);
      }
    }
    return result;
  }

  /**
   * Offer the sum of rational multiples of square roots of rationals with its common square root
   * factor and its rational content pulled out: <code>-12*Sqrt(2)-4*Sqrt(6)</code> is
   * <code>-4*Sqrt(2)*(3+Sqrt(3))</code> and <code>Sqrt(2/5)+3/5*Sqrt(2)</code> is
   * <code>1/5*Sqrt(2)*(3+Sqrt(5))</code>. A sum with rational terms only gives its content:
   * <code>16-2*Sqrt(2)</code> is <code>-2*(-8+Sqrt(2))</code>.
   *
   * <p>
   * The sign of the content is chosen so that the last term of the remaining sum is positive, and
   * this form wins a tie. Its complexity is the one of the product as written:
   * <code>-Sqrt(2)*(-3+8*Sqrt(3))</code> evaluates to <code>Sqrt(2)*(3-8*Sqrt(3))</code>, which
   * weighs as much as <code>3*Sqrt(2)-8*Sqrt(6)</code>, but the product as written weighs more, so
   * the sum stays. <code>-Sqrt(3)*(-2+Sqrt(14))</code> weighs as much as
   * <code>2*Sqrt(3)-Sqrt(42)</code> and wins; it evaluates to <code>Sqrt(3)*(2-Sqrt(14))</code>.
   *
   * <p>
   * The content keeps its sign when that is strictly cheaper: <code>5*Sqrt(3)-7*Sqrt(15)</code> is
   * <code>Sqrt(3)*(5-7*Sqrt(5))</code> and <code>2*Sqrt(2)-3*Sqrt(23/2)</code> is
   * <code>(4-3*Sqrt(23))/Sqrt(2)</code>.
   *
   * @param plusAST the sum
   * @param util the simplifier
   * @param result the candidates
   */
  private static void offerCommonSquareRootFactor(IAST plusAST, SimplifyUtil util,
      SimplifiedResult result) {
    if (plusAST.argSize() > MAX_RADICAL_SUM_TERMS) {
      return;
    }
    final int n = plusAST.argSize();
    IRational[] coefficients = new IRational[n];
    IInteger[] radicands = new IInteger[n];
    IInteger radicandGCD = F.C0;
    IRational content = F.C0;
    boolean hasRationalTerm = false;
    for (int i = 0; i < n; i++) {
      IExpr term = plusAST.get(i + 1);
      SquareRootTerm rootTerm = SquareRootTerm.of(term);
      if (rootTerm == null) {
        return;
      }
      hasRationalTerm |= term.isRational();
      coefficients[i] = rootTerm.coefficient;
      radicands[i] = rootTerm.radicand;
      radicandGCD = radicandGCD.gcd(radicands[i]);
      content = content.gcd(coefficients[i].abs());
    }
    if (content.isZero()) {
      return;
    }
    if (radicandGCD.isOne() && (!hasRationalTerm || content.isOne())) {
      // without a common square root only the content of a sum with a rational term is pulled out
      return;
    }
    IASTAppendable rest = F.PlusAlloc(n);
    for (int i = 0; i < n; i++) {
      rest.append(F.Times(coefficients[i].divideBy(content),
          F.Sqrt(radicands[i].div(radicandGCD))));
    }
    IExpr sum = util.eval(rest);
    if (!sum.isPlus()) {
      return;
    }
    IExpr factor = util.eval(F.Times(content, F.Sqrt(radicandGCD)));
    if (((IAST) sum).last().isNegativeSigned()) {
      result.offer(util.eval(F.Times(factor, sum)), TiePolicy.STRICT);
      factor = util.eval(F.Negate(factor));
      sum = util.eval(F.Negate(sum));
    }
    // weighed as written: the evaluation may multiply a factor -1 back into the sum
    IASTAppendable written = F.TimesAlloc(4);
    if (factor.isTimes()) {
      written.appendArgs((IAST) factor);
    } else {
      written.append(factor);
    }
    written.append(sum);
    result.offer(util.eval(F.Times(factor, sum)), util.fComplexityFunction.apply(written),
        TiePolicy.ACCEPT);
  }

  /**
   * Offer the two square roots of a sum with rational terms and two rational multiples of square
   * roots as one nested root of their square: <code>-7-3*Sqrt(2)-3*Sqrt(14)</code> is
   * <code>-7-6*Sqrt(4+Sqrt(7))</code> because <code>(3*Sqrt(2)+3*Sqrt(14))^2</code> is
   * <code>36*(4+Sqrt(7))</code>.
   *
   * <p>
   * The square root of the square content goes in front of the nested root. The rest of the
   * content stays a factor of the radicand, as a second candidate which wins a tie with the
   * expanded radicand: <code>2*Sqrt(3)-Sqrt(6)</code> is <code>Sqrt(6*(3-2*Sqrt(2)))</code>.
   *
   * <p>
   * The nested root wins a tie if both square roots have the same sign:
   * <code>2*Sqrt(2)+3*Sqrt(6)</code> is <code>Sqrt(62+24*Sqrt(3))</code>. If their sum is positive
   * and the square has a content, the radicand with the content as a factor wins a tie, and the
   * expanded radicand wins one with a factored form of the sum but not with the sum itself:
   * <code>3*Sqrt(2)-2*Sqrt(3)</code> is <code>Sqrt(6*(5-2*Sqrt(6)))</code>,
   * <code>2*Sqrt(5)-Sqrt(10)</code> is <code>Sqrt(30-20*Sqrt(2))</code> rather than
   * <code>Sqrt(5)*(2-Sqrt(2))</code>, but <code>3*Sqrt(5)-Sqrt(3)</code> and
   * <code>3*Sqrt(2)-Sqrt(7)</code> stay. Only the sum to
   * simplify itself takes a tie, not a sum inside it or the expansion of a product, so that the
   * expression around it can still cancel: <code>(2*Sqrt(6)-Sqrt(3))/(Sqrt(2)-4)</code> is
   * <code>-Sqrt(3/2)</code> and <code>Sqrt(3)/(1+Sqrt(2))</code> is
   * <code>Sqrt(3)*(-1+Sqrt(2))</code>, not <code>Sqrt(9-6*Sqrt(2))</code>.
   *
   * @param plusAST the sum
   * @param topLevel <code>plusAST</code> is the sum to simplify, not a part of it
   * @param util the simplifier
   * @param result the candidates
   */
  private static void offerNestedRadicalSum(IAST plusAST, boolean topLevel, SimplifyUtil util,
      SimplifiedResult result) {
    IExpr[] nested = nestedRadicalSum(plusAST, util);
    if (nested != null) {
      for (int i = 0; i < nested.length; i += 2) {
        final IExpr tie = nested[i];
        // S.Null: a tie with the factored sum, but not with the sum itself
        result.offerOnTie(nested[i + 1], () -> topLevel
            && (tie.isTrue() || (tie == S.Null && !result.getResult().equals(plusAST))));
      }
    }
  }

  /**
   * Test if the nested root of {@link #offerNestedRadicalSum} wins a tie with the sum
   * <code>plusAST</code>.
   */
  private static boolean nestedRadicalWinsTie(IExpr plusAST, SimplifyUtil util) {
    if (!plusAST.isPlus()) {
      return false;
    }
    IExpr[] nested = nestedRadicalSum((IAST) plusAST, util);
    if (nested != null) {
      for (int i = 0; i < nested.length; i += 2) {
        if (nested[i].isTrue()) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * The nested root candidates of {@link #offerNestedRadicalSum}.
   *
   * @return pairs of a tie rule and a candidate, or <code>null</code>. The tie rule is
   *         {@link S#True} if the candidate wins a tie, {@link S#Null} if it wins a tie except
   *         with the sum itself, and {@link S#False} if it needs to be cheaper.
   */
  private static IExpr[] nestedRadicalSum(IAST plusAST, SimplifyUtil util) {
    if (plusAST.argSize() > MAX_RADICAL_SUM_TERMS) {
      return null;
    }
    IASTAppendable rest = F.PlusAlloc(plusAST.argSize());
    IRational[] coefficients = new IRational[2];
    IInteger[] radicands = new IInteger[2];
    int count = 0;
    for (IExpr term : plusAST) {
      if (term.isRational()) {
        rest.append(term);
        continue;
      }
      IRational coefficient = F.C1;
      IExpr radical = term;
      if (term.isTimes2() && term.first().isRational()) {
        coefficient = (IRational) term.first();
        radical = term.second();
      }
      if (count == 2 || !radical.isPower() || !radical.exponent().equals(F.C1D2)
          || !radical.base().isInteger() || !((IInteger) radical.base()).isPositive()) {
        return null;
      }
      coefficients[count] = coefficient;
      radicands[count++] = (IInteger) radical.base();
    }
    if (count != 2) {
      return null;
    }
    IRational a = coefficients[0];
    IRational b = coefficients[1];
    final boolean sameSign = a.isNegative() == b.isNegative();
    IRational aSquare = a.multiply(a).multiply(radicands[0]);
    IRational bSquare = b.multiply(b).multiply(radicands[1]);
    final boolean negative;
    if (sameSign) {
      negative = a.isNegative();
    } else {
      // the sign of the term with the larger square
      int comparison = aSquare.compareTo(bSquare);
      if (comparison == 0) {
        return null;
      }
      negative = comparison > 0 ? a.isNegative() : b.isNegative();
    }
    // (a*Sqrt(p)+b*Sqrt(q))^2 == a^2*p+b^2*q+2*a*b*Sqrt(p*q)
    IRational constant = aSquare.add(bSquare);
    IExpr root = util.eval(F.Sqrt(radicands[0].multiply(radicands[1])));
    IExpr rootFactor = F.C1;
    if (root.isTimes2() && root.first().isRational()) {
      rootFactor = root.first();
      root = root.second();
    }
    if (!root.isPower() || !rootFactor.isRational()) {
      return null;
    }
    IRational linear = a.multiply(b).multiply(F.C2).multiply((IRational) rootFactor);
    IRational content = constant.gcd(linear.abs());
    IInteger outerNumerator = squareFactor(content.numerator());
    IInteger outerDenominator = squareFactor(content.denominator());
    IRational outer = F.QQ(outerNumerator, outerDenominator).normalize();
    IRational square = outer.multiply(outer);
    IRational sign = negative ? outer.negate() : outer;
    IExpr inner = F.Plus(constant.divideBy(square), F.Times(linear.divideBy(square), root));
    IASTAppendable expanded = rest.copyAppendable();
    expanded.append(F.Times(sign, F.Sqrt(inner)));
    // the content which is not a square, stays inside the root
    IRational nonSquare = content.divideBy(square);
    final boolean squareContent = nonSquare.numerator().equals(nonSquare.denominator());
    final IExpr expandedTie = sameSign ? S.True
        : !negative && content.compareTo(F.C1) > 0 ? S.Null : S.False;
    if (squareContent || !nonSquare.denominator().isOne()) {
      return new IExpr[] {expandedTie, util.eval(expanded)};
    }
    IExpr reduced = F.Plus(constant.divideBy(content), F.Times(linear.divideBy(content), root));
    rest.append(F.Times(sign, F.Sqrt(F.Times(nonSquare.numerator(), reduced))));
    return new IExpr[] {expandedTie, util.eval(expanded), F.booleSymbol(sameSign || !negative),
        util.eval(rest)};
  }

  /**
   * Write <code>c+c*Cos(2*a)</code> as <code>2*c*Cos(a)^2</code> and <code>c-c*Cos(2*a)</code> as
   * <code>2*c*Sin(a)^2</code>, and the same for {@link S#Cosh} with <code>Cosh(a)^2</code> and
   * <code>-Sinh(a)^2</code>.
   *
   * @param plusAST the sum
   * @param engine the evaluation engine
   * @return the square, or {@link F#NIL}
   */
  public static @AllowNIL IExpr halfAngleSquare(IAST plusAST, EvalEngine engine) {
    if (plusAST.argSize() != 2 || !plusAST.arg1().isRational() || plusAST.arg1().isZero()) {
      return F.NIL;
    }
    IRational c = (IRational) plusAST.arg1();
    IExpr term = plusAST.arg2();
    IRational d = F.C1;
    IExpr function = term;
    if (term.isTimes2() && term.first().isRational()) {
      d = (IRational) term.first();
      function = term.second();
    }
    if (!(function.isCos() || function.isCosh())) {
      return F.NIL;
    }
    boolean sameSign = c.equals(d);
    if (!sameSign && !c.equals(d.negate())) {
      return F.NIL;
    }
    IExpr half = engine.evaluate(F.Times(F.C1D2, function.first()));
    IExpr square;
    if (function.isCos()) {
      square = F.Sqr(sameSign ? F.Cos(half) : F.Sin(half));
    } else {
      // c-c*Cosh(2*a) == -2*c*Sinh(a)^2
      square = sameSign ? F.Sqr(F.Cosh(half)) : F.Negate(F.Sqr(F.Sinh(half)));
    }
    return engine.evaluate(F.Times(c.multiply(F.C2), square));
  }

  /**
   * The largest <code>s</code> found with <code>s^2</code> dividing the positive integer
   * <code>n</code>: the square part of its small prime factors, and the whole root if the remaining
   * cofactor is a perfect square.
   */
  public static IInteger squareFactor(IInteger n) {
    if (n.isOne()) {
      return F.C1;
    }
    IInteger[] split = n.nthRootSplit(2);
    IInteger root = split[0];
    IInteger rest = split[1];
    if (!rest.isOne()) {
      IInteger[] sqrtAndRemainder = rest.sqrtAndRemainder();
      if (sqrtAndRemainder[1].isZero()) {
        root = root.multiply(sqrtAndRemainder[0]);
      }
    }
    return root;
  }

  /**
   * Contract a pair of factors <code>u</code> and <code>head(u)</code> inside a {@link S#Times}
   * into a single factor, e.g. <code>x*Gamma(x)</code> to <code>Gamma(1+x)</code> and
   * <code>x*Conjugate(x)</code> to <code>Abs(x)^2</code>.
   *
   * <p>
   * Such a rule cannot live in {@link #TIMES_ORDERLESS_MATCHER}: one of its two left-hand-sides is
   * a bare pattern <code>x_</code>, and that matcher indexes rules by the head of each factor, so a
   * bare pattern gives it nothing to hash. (Verified — a bare-pattern rule there never matches.)
   *
   * <p>
   * The contraction wins a complexity tie only when it consumes the <b>whole</b> product, the same
   * rule the {@link S#Plus} hash-rule offer uses. <code>x*Gamma(x)</code> and
   * <code>Gamma(1+x)</code> both weigh 4 and WMA contracts them, while <code>2*x*Gamma(x)</code> —
   * where a factor is left over — stays as it is.
   *
   * @param expr the {@link S#Times} expression to search
   * @param head the head to look for, applied to a single argument
   * @param combiner builds the replacement factor from that argument
   * @param sResult collects the candidate
   * @return <code>true</code> if the contracted form became the new result
   */
  private boolean contractArgumentFactor(IExpr expr, ISymbol head, Function<IExpr, IExpr> combiner,
      SimplifiedResult sResult) {
    if (!expr.isTimes()) {
      return false;
    }
    IAST times = (IAST) expr;
    int index1 = times.indexOf(x -> x.isAST(head, 2));
    if (index1 <= 0) {
      return false;
    }
    final IExpr argument = times.get(index1).first();
    int index2 = times.indexOf(x -> x.equals(argument));
    if (index2 <= 0) {
      return false;
    }
    final IASTAppendable rest = times.removePositionsAtCopy(new int[] {index1, index2}, 2);
    rest.append(combiner.apply(argument));
    final IExpr contracted = eval(rest.oneIdentity1());
    // consumed the whole product if nothing but the combined factor is left
    final boolean consumedWholeProduct = rest.argSize() == 1;
    return consumedWholeProduct ? sResult.checkLessEqual(contracted)
        : sResult.checkLessPlusTimesPower(contracted);
  }

  /** How a {@link Step} deals with exceptions thrown by its action. */
  private enum CatchPolicy {
    /**
     * Let everything propagate. Only the {@link LimitException} handler around the whole pipeline
     * applies.
     */
    NONE,
    /**
     * Swallow {@link ValidateException}. Every other {@link RuntimeException} — including
     * {@link LimitException} — propagates.
     */
    VALIDATE,
    /** Swallow every {@link RuntimeException} after re-throwing interrupts. */
    RUNTIME
  }

  /**
   * The mutable state threaded through {@link #TRANSFORMATION_STEPS}. Steps read {@link #expr},
   * offer candidates to {@link #result}, and a few of them publish a value that a later step reads
   * ({@link #expandAllCounter}, {@link #together}).
   */
  private static final class RewriteContext {
    final SimplifyUtil util;

    final SimplifiedResult result;

    /** The expression the steps rewrite. Only a {@code rebase} step reassigns it. */
    IExpr expr;

    /** The expression before any {@code rebase}. */
    final IExpr input;

    /** Complexity of the {@code ExpandAll} result; gates the factorization step. */
    long expandAllCounter;

    /** The {@code Together} result; read by the numerator/denominator split. */
    IExpr together;

    RewriteContext(SimplifyUtil util, IExpr expr) {
      this.util = util;
      this.expr = expr;
      this.input = expr;
      this.result = new SimplifiedResult(expr, util.fComplexityFunction);
      this.together = expr;
    }

    /** Adopt the current best as the expression the following steps rewrite. */
    void rebase() {
      if (result.result.isAST()) {
        expr = result.result;
      }
    }

    /** The working expression is an {@link IAST} by construction of {@link #rebase()}. */
    IAST ast() {
      return (IAST) expr;
    }
  }

  /*
   * The gates below decide, from the shape of an expression alone, whether a rewrite of the
   * pipeline can change it at all. They exist because the pipeline runs on every node of the
   * expression tree in every pass of the fixpoint loop, and measured over the Simplify tests most
   * of the rewrites come back with their input unchanged: 82% of the Together calls and 84% of the
   * ExpandAll calls were no-ops. Each gate was checked against the candidates that actually won in
   * those tests; none of them cuts a winning candidate.
   */

  /**
   * Test whether <code>expr</code> contains a denominator: a reciprocal power or a fraction.
   * Without one, {@link S#Together} has nothing to put over a common denominator and
   * {@link S#Apart} has nothing to split.
   */
  private static boolean hasDenominator(IExpr expr) {
    return expr.has(
        x -> x.isFraction() || x.isComplex() || (x.isPower() && isNegativeExponent(x.exponent())),
        true);
  }

  private static boolean isNegativeExponent(IExpr exponent) {
    return exponent.isNegative() || exponent.isNegativeResult()
        || (exponent.isTimes() && exponent.first().isNegative());
  }

  /** The largest sum whose common powers are taken out, a step which is linear in its size. */
  private static final int MAX_COMMON_POWERS_LEAFCOUNT = 250;

  /** The largest sum which is tested for being identically 0 by one common denominator. */
  private static final int MAX_ZERO_SUM_LEAFCOUNT = 1000;

  /** The time the common denominator of such a sum may take. */
  private static final long ZERO_SUM_MILLIS = 1500L;

  /**
   * Test if the expression has the same value at two sample points of its variables. This says
   * nothing about the expression; it only decides whether an exact test is worth its time.
   */
  private static boolean isNumericallyConstant(IExpr expr, EvalEngine engine) {
    VariablesSet variables = new VariablesSet(expr);
    List<IExpr> list = variables.getArrayList();
    if (list.isEmpty() || list.size() > 8) {
      return false;
    }
    final double[] start = {1.3, 0.37};
    Complex first = null;
    for (int sample = 0; sample < start.length; sample++) {
      IASTAppendable rules = F.ListAlloc(list.size());
      for (int i = 0; i < list.size(); i++) {
        rules.append(F.Rule(list.get(i), F.num(start[sample] + 0.617 * i)));
      }
      IExpr value;
      try {
        value = engine.evalQuiet(F.N(F.ReplaceAll(expr, rules)));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return false;
      }
      if (!value.isNumber() || !value.isSpecialsFree()) {
        return false;
      }
      Complex number = ((INumber) value).evalfc();
      if (first == null) {
        first = number;
      } else if (!(number.subtract(first).norm() < 1.0e-8 * Math.max(1.0, first.norm()))) {
        return false;
      }
    }
    return true;
  }

  /**
   * {@link S#Together} needs a denominator to combine, and for a product it also needs a sum among
   * the factors: <code>(x^2+x)/x</code> cancels to <code>1+x</code>, but a product of atoms and
   * functions is already canonical.
   */
  private static boolean isTogetherCandidate(IExpr expr) {
    if (!hasDenominator(expr)) {
      return false;
    }
    if (expr.isTimes()) {
      return ((IAST) expr)
          .exists(factor -> factor.isPlus() || (factor.isPower() && factor.base().isPlus()));
    }
    return true;
  }

  /**
   * {@link S#Apart} is only offered for a fraction in <b>one</b> variable. With several symbols it
   * picks an arbitrary main variable and, because it makes the denominator monic in that variable,
   * trades a flat quotient for nested ones: the matrix inverse entry
   * <code>(-f*h+e*i)/(-c*e*g+b*f*g+c*d*h-a*f*h-b*d*i+a*e*i)</code> came back as
   * <code>1/(a+(-c*e*g+b*f*g+c*d*h-b*d*i)/(-f*h+e*i))</code>, one leaf lighter and much harder to
   * read. No multivariate Apart candidate has ever won in the Simplify tests.
   */
  private static boolean isApartCandidate(IExpr expr) {
    return hasDenominator(expr) && new VariablesSet(expr).size() == 1;
  }

  /**
   * A sum of a polynomial part and a single fraction with a sum in its denominator and a variable
   * in its numerator, the result of dividing a quotient by its denominator rather than a split into
   * partial fractions: <code>-4+(19-15*x)/(5-3*x+x^2)</code>. A constant numerator, as in
   * <code>2-4/(1+y^2)</code>, doesn't count.
   */
  private static boolean isPolynomialDivision(IExpr apart) {
    if (!apart.isPlus()) {
      return false;
    }
    int fractions = 0;
    boolean variableNumerator = false;
    for (IExpr term : (IAST) apart) {
      if (term.has(x -> x.isPower() && x.base().isPlus() && isNegativeExponent(x.exponent()),
          true)) {
        fractions++;
        // a factor of the numerator with a variable
        variableNumerator = term.isTimes() && ((IAST) term).exists(
            x -> !(x.isPower() && isNegativeExponent(x.exponent())) && !x.isNumericFunction());
      }
    }
    return fractions == 1 && variableNumerator;
  }

  /**
   * {@link S#ExpandAll} can only change a product with a sum among its factors or an integer power
   * of a sum.
   */
  private static boolean isExpandable(IExpr expr) {
    return expr.has(x -> (x.isTimes() && ((IAST) x).exists(y -> y.isPlus()))
        || (x.isPower() && x.base().isPlus() && x.exponent().isInteger() && !x.exponent().isOne()),
        true);
  }

  /**
   * {@link S#Factor} and {@link S#FactorSquareFree} can only change an expression with a sum in it.
   * A variable-free sum still counts: <code>Factor</code> is what collapses a constant like
   * <code>(1/3+1/3*(-2)^(-1/3)*2^(-2/3)*(1+I*Sqrt(3))+...)^2</code> to <code>1</code>.
   */
  private static boolean isFactorable(IExpr expr) {
    return expr.has(x -> x.isPlus(), true);
  }

  /**
   * Offer a factored form of <code>input</code>. On a complexity tie it wins over an exact
   * polynomial product without radicals or denominators whose numeric content it changes,
   * <code>u*(6-6*v)</code> becomes <code>-6*u*(-1+v)</code>; other products keep the head
   * precedence tie-break.
   */
  private static void offerFactored(IExpr input, IExpr factored, SimplifiedResult result) {
    if (input.isTimes() && factored.isTimes() && result.result.equals(input)
        && isIntegerPowerPolynomial(input)) {
      result.offerOnTie(factored,
          () -> !numericContent((IAST) input).equals(numericContent((IAST) factored)));
    } else if (input.isTimes() && factored.isTimes() && result.result.isPlus()
        && isUnivariatePolynomial(input)) {
      // a product stays a product on a tie with its expansion: (5-k)*(7-k) is (-7+k)*(-5+k)
      result.offerOnTie(factored, () -> true);
    } else {
      result.checkLessPlusTimesPower(factored);
    }
  }

  /**
   * A polynomial in one variable whose powers all have positive integer exponents. Only its
   * factored form keeps a tie against the expansion: <code>(c-d)*(c+d)</code> doesn't displace
   * <code>c^2-d^2</code>.
   */
  private static boolean isUnivariatePolynomial(IExpr expr) {
    return isIntegerPowerPolynomial(expr) && VariablesSet.getVariables(expr).argSize() == 1;
  }

  /** A product with a factor in its denominator: <code>(2+u)/(2-u)</code>. */
  private static boolean isQuotient(IExpr expr) {
    return expr.isTimes() && ((IAST) expr).exists(
        x -> x.isPower() && x.exponent().isReal() && ((IReal) x.exponent()).isNegative());
  }

  /** A polynomial structure whose powers all have positive integer exponents. */
  private static boolean isIntegerPowerPolynomial(IExpr expr) {
    return expr.isPolynomialStruct()
        && expr.isFree(
            x -> x.isPower() && !(x.exponent().isInteger() && x.exponent().isPositive()), false);
  }

  /** The absolute value of the product of the numeric factors of <code>product</code>. */
  private static IExpr numericContent(IAST product) {
    IExpr content = F.C1;
    for (IExpr factor : product) {
      if (factor.isNumber()) {
        content = content.times(factor);
      }
    }
    return content.abs();
  }

  /**
   * A power of a single circular or hyperbolic function, optionally times a number:
   * <code>2*Cos(x)^2</code>, <code>-2*Sinh(x)^2</code>.
   */
  private static boolean isNumberTimesTrigPower(IExpr expr) {
    if (expr.isTimes2() && expr.first().isNumber()) {
      expr = expr.second();
    }
    return expr.isPower() && expr.exponent().isInteger() && expr.base().isAST1()
        && (expr.base().isTrigFunction() || expr.base().isHyperbolicFunction());
  }

  private static boolean isCircularHead(IExpr head) {
    return head == S.Sin || head == S.Cos || head == S.Tan || head == S.Cot || head == S.Sec
        || head == S.Csc;
  }

  /** Collect the rational multiples <code>c</code> of the arguments <code>c*w</code>. */
  private static void collectAngles(IExpr expr, IExpr[] angle, Set<IExpr> multiples,
      boolean[] failed) {
    if (failed[0] || !expr.isAST()) {
      return;
    }
    if (expr.isAST1() && isCircularHead(expr.head())) {
      IExpr arg = expr.first();
      IExpr c = F.C1;
      IExpr w = arg;
      if (arg.isTimes() && arg.first().isRational()) {
        c = arg.first();
        w = ((IAST) arg).rest().oneIdentity1();
      }
      if (w.isNumber() || (angle[0].isPresent() && !angle[0].equals(w))) {
        failed[0] = true;
        return;
      }
      angle[0] = w;
      multiples.add(c);
      return;
    }
    for (IExpr arg : (IAST) expr) {
      collectAngles(arg, angle, multiples, failed);
    }
  }

  /**
   * Trigonometric functions of rational multiples <code>c*w</code> of one angle <code>w</code>
   * written in the largest common part <code>g*w</code> of these angles and expanded:
   * <code>Csc(a*Pi)*Sin(a*Pi/2)</code> becomes <code>Csc(2*v)*Sin(v)</code> with
   * <code>v == a*Pi/2</code>, whose expansion is <code>Sec(a*Pi/2)/2</code>.
   *
   * @return {@link F#NIL} if the arguments are not rational multiples of one angle
   */
  private static @AllowNIL IExpr commonAngleTrigExpand(IExpr expr, SimplifyUtil util) {
    final IExpr[] angle = new IExpr[] {F.NIL};
    final Set<IExpr> multiples = new HashSet<IExpr>();
    final boolean[] failed = new boolean[] {false};
    collectAngles(expr, angle, multiples, failed);
    if (failed[0] || angle[0].isNIL() || multiples.size() < 2) {
      return F.NIL;
    }
    // the largest rational g with all c/g integers: gcd of the numerators / lcm of the denominators
    java.math.BigInteger numeratorGcd = java.math.BigInteger.ZERO;
    java.math.BigInteger denominatorLcm = java.math.BigInteger.ONE;
    for (IExpr c : multiples) {
      IRational r = (IRational) c;
      java.math.BigInteger num = r.numerator().toBigNumerator().abs();
      java.math.BigInteger den = r.denominator().toBigNumerator();
      numeratorGcd = numeratorGcd.gcd(num);
      denominatorLcm = denominatorLcm.divide(denominatorLcm.gcd(den)).multiply(den);
    }
    IRational g = F.QQ(F.ZZ(numeratorGcd), F.ZZ(denominatorLcm));
    for (IExpr c : multiples) {
      IExpr k = c.divide(g);
      if (!k.isInteger() || ((IInteger) k).abs().isGT(F.C6)) {
        return F.NIL;
      }
    }
    final IExpr w = angle[0];
    ISymbol v = F.Dummy("v");
    IExpr inCommonAngle = expr.replaceAll(y -> {
      if (y.isAST1() && isCircularHead(y.head())) {
        IExpr arg = y.first();
        IExpr c = arg.isTimes() && arg.first().isRational() ? arg.first() : F.C1;
        return F.unaryAST1(y.head(), F.Times(c.divide(g), v));
      }
      return F.NIL;
    });
    if (inCommonAngle.isNIL()) {
      return F.NIL;
    }
    IExpr expanded = util.eval(TrigExpand.expandAngles(inCommonAngle, EvalEngine.get()));
    return util.eval(F.subst(expanded, v, F.Times(g, w)));
  }

  /**
   * {@link S#TrigExpand} only rewrites a trigonometric or hyperbolic function of a sum or of a
   * multiple angle.
   */
  private static boolean isTrigExpandable(IExpr expr) {
    return expr.has(x -> (x.isTrigFunction() || x.isHyperbolicFunction()) && x.isAST1()
        && (x.first().isPlus() || (x.first().isTimes() && x.first().first().isNumber()
            && !x.first().first().isMinusOne())),
        true);
  }

  /**
   * {@link S#TrigToExp} of a lone trigonometric function is never lighter than the function. The
   * rewrite pays off when two of them, or one and an exponential, cancel or combine — or when the
   * expression is a constant that collapses to a number, like <code>Sinh(Log(3)/2)</code>.
   */
  private static boolean isTrigToExpCandidate(IExpr expr) {
    return expr.isNumericFunction() || countTrigOrExp(expr) > 1;
  }

  /**
   * Count the trigonometric functions, hyperbolic functions and powers of <code>E</code> in
   * <code>expr</code>.
   */
  private static int countTrigOrExp(IExpr expr) {
    if (!expr.isAST()) {
      return 0;
    }
    IAST ast = (IAST) expr;
    int count =
        (ast.isTrigFunction() || ast.isHyperbolicFunction() || (ast.isPower() && ast.base().isE()))
            ? 1
            : 0;
    for (int i = 1; i < ast.size(); i++) {
      count += countTrigOrExp(ast.get(i));
    }
    return count;
  }

  /** One named entry of the ordered rewrite pipeline. */
  private static final class Step {
    final String name;

    final CatchPolicy catchPolicy;

    final Consumer<RewriteContext> action;

    Step(String name, CatchPolicy catchPolicy, Consumer<RewriteContext> action) {
      this.name = name;
      this.catchPolicy = catchPolicy;
      this.action = action;
    }

    void run(RewriteContext ctx) {
      if (catchPolicy == CatchPolicy.NONE) {
        action.accept(ctx);
        return;
      }
      try {
        action.accept(ctx);
      } catch (RuntimeException rex) {
        if (catchPolicy == CatchPolicy.RUNTIME) {
          Errors.rethrowsInterruptException(rex);
          return;
        }
        if (!(rex instanceof ValidateException)) {
          throw rex;
        }
      }
    }

    @Override
    public String toString() {
      return name;
    }
  }

  /**
   * The ordered rewrite pipeline used by {@link #tryTransformations(IExpr)}: try {@code ExpandAll},
   * {@code Together}, {@code Apart}, {@code Factor}, … and keep whichever result the complexity
   * function rates lowest.
   */
  private static final Step[] TRANSFORMATION_STEPS = { //
      new Step("CollectLogAndTerms", CatchPolicy.NONE, ctx -> {
        if (ctx.expr.isTimes()) {
          IExpr temp = tryTimesLog(ctx.ast());
          if (temp.isPresent()) {
            ctx.result.checkLessEqual(ctx.util.eval(temp));
          }
        } else if (ctx.expr.isPlus()) {
          IExpr temp = AlgebraUtil.factorTermsPlus(ctx.ast(), EvalEngine.get());
          if (temp.isPresent()) {
            final IExpr source = ctx.expr;
            final IExpr factored = temp;
            ctx.result.offerOnTie(temp, () -> prefersFactoredPlus(source, factored));
          }
        }
      }), //
      new Step("Rebase", CatchPolicy.NONE, RewriteContext::rebase), //
      new Step("ExpandAll", CatchPolicy.RUNTIME, ctx -> {
        if (!isExpandable(ctx.expr)) {
          ctx.expandAllCounter = ctx.util.fComplexityFunction.apply(ctx.expr);
          return;
        }
        IExpr temp = F.evalExpandAll(ctx.expr);
        ctx.expandAllCounter = ctx.util.fComplexityFunction.apply(temp);
        ctx.result.checkLessPlusTimesPower(temp);
      }), //
      new Step("Rebase", CatchPolicy.NONE, RewriteContext::rebase), //
      new Step("TrigExpand", CatchPolicy.VALIDATE, ctx -> {
        if (ctx.ast().hasTrigonometricFunction() && isTrigExpandable(ctx.expr)) {
          ctx.result.checkLessPlusTimesPower(
              ctx.util.eval(TrigExpand.expandAngles(ctx.expr, EvalEngine.get())));
        }
      }), //
      new Step("TrigCommonAngle", CatchPolicy.VALIDATE, ctx -> {
        if (ctx.ast().hasTrigonometricFunction()) {
          IExpr temp = commonAngleTrigExpand(ctx.expr, ctx.util);
          if (temp.isPresent()) {
            ctx.result.checkLessPlusTimesPower(temp);
          }
        }
      }), //
      new Step("TrigToExp", CatchPolicy.VALIDATE, ctx -> {
        if (ctx.ast().hasTrigonometricFunction() && isTrigToExpCandidate(ctx.expr)) {
          IExpr temp = ctx.util.eval(F.TrigToExp(ctx.expr));
          if (!ctx.result.checkLessPlusTimesPower(temp) && ctx.util.fFullSimplify
          // Same bound the Factorization step below applies, and for the same reason: nested
          // trigonometry explodes when it is rewritten to exponentials — TrigToExp turns the
          // 28 leaves of 2*Cos(Pi/180*(60+3*Tan(Pi/180*(45-2*Sin(Pi/60))))) into 405 — and
          // factoring something that big costs far more than the chance of it collapsing is
          // worth. The cases this does pay for stay well inside the bound.
              && ctx.util.fComplexityFunction.apply(temp) < Config.MAX_SIMPLIFY_FACTOR_LEAFCOUNT) {
            ctx.result.checkLessPlusTimesPower(ctx.util.eval(F.Factor(temp)));
          }
        }
      }), //
      new Step("TrigReduce", CatchPolicy.VALIDATE, ctx -> {
        if (ctx.ast().hasTrigonometricFunction()) {
          IExpr reduced = ctx.util.eval(F.TrigReduce(ctx.expr));
          if (isNumberTimesTrigPower(ctx.result.result)) {
            // a product keeps a tie with its reduced form: 2*Cos(x)^2, not 1+Cos(2*x)
            ctx.result.checkLess(reduced);
          } else {
            ctx.result.checkLessPlusTimesPower(reduced);
          }
        }
      }), //
      new Step("TrigFactor", CatchPolicy.VALIDATE, ctx -> {
        // Not gated on the number of trigonometric functions, although the identities want two:
        // TrigFactor's pipeline also runs Together and Factor over the whole expression, and that
        // is what turns (-4+x)*(Sqrt(4+x)/Sqrt(4-x)-ArcTan(u)-(4+x)*ArcTan(u)/(4-x)) into
        // -Sqrt(16-x^2)+8*ArcTan(u). Skipping it there left a fraction that Limit could not
        // resolve, and Limit((-4+x)*(...),x->4) ran forever.
        if (ctx.ast().hasTrigonometricFunction()) {
          // contracts a trigonometric sum into a product, which neither TrigReduce nor TrigExpand
          // reaches: 3*Cos(x)^2*Sin(x)^2+Sin(x)^4 becomes (2+Cos(2*x))*Sin(x)^2.
          // STRICT for the same reason as the fraction candidates above.
          ctx.result.checkLess(ctx.util.eval(F.TrigFactor(ctx.expr)));
        }
      }), //
      new Step("TogetherAndFractionParts", CatchPolicy.VALIDATE, ctx -> {
        ctx.together = ctx.expr;
        if (ctx.expr.isPlus() && ctx.expr.leafCount() < MAX_COMMON_POWERS_LEAFCOUNT) {
          // powers which every term has: 2^n+2^(n+1) is 3*2^n
          IExpr factored =
              Algebra.Together.commonPowers(ctx.expr, ctx.util.fEngine);
          if (factored != ctx.expr) {
            ctx.result.checkLess(factored);
          }
        }
        if (ctx.expr.isPlus() && ctx.expr.isNumericFunction(true)) {
          final IExpr multiple = Algebra.Together.isSumOfRadicals((IAST) ctx.expr)
              ? Algebra.Together.multipleOfRadical((IAST) ctx.expr, ctx.util.fEngine)
              : F.NIL;
          if (multiple.isPresent()) {
            ctx.result.checkLess(multiple);
          }
          final IExpr quotients =
              Algebra.Together.sameNumericDenominators((IAST) ctx.expr, ctx.util.fEngine);
          if (quotients.isPresent()) {
            ctx.result.checkLess(quotients);
          }
        }
        // the bound is on the size of the expression: the complexity counts the digits of the
        // numbers too, and the 56 leaves of (2*(a+b*x)*(1+((-5*a+3*b)*(7+11*x))/(2*(a+b*x))))/
        // ((-55*a^2+68*a*b-21*b^2)*(3+5*x)) weigh more than the bound, so the quotient was never
        // reduced to 1/(5*a-3*b)
        if ((ctx.result.minCounter < Config.MAX_SIMPLIFY_TOGETHER_LEAFCOUNT
            || ctx.expr.leafCount() < Config.MAX_SIMPLIFY_TOGETHER_LEAFCOUNT)
            && isTogetherCandidate(ctx.expr)) {
          // the form with the denominator multiplied out, which the steps after this one cancel
          // in: not the form of the function Together, which keeps a factored denominator
          ctx.together = ctx.expr.isAST() //
              ? ctx.util.eval(AlgebraUtil.togetherExpr(ctx.expr, ctx.util.fEngine)) //
              : ctx.expr;
          ctx.result.checkLessPlusTimesPower(ctx.together);
        } else if (ctx.expr.isPlus() && ctx.result.minCounter < MAX_ZERO_SUM_LEAFCOUNT
            && isTogetherCandidate(ctx.expr)
            && isNumericallyConstant(ctx.expr, ctx.util.fEngine)) {
          // a sum of fractions too large for the search, which is constant at sample points: the one
          // common denominator is tried for this result only, as in the difference of the
          // derivative of an antiderivative and its integrand
          final IExpr sum = ctx.expr;
          final SimplifyUtil util = ctx.util;
          IExpr zero = IntegrateTimeBudget.runWithin(
              () -> util.eval(AlgebraUtil.togetherExpr(sum, util.fEngine)), ZERO_SUM_MILLIS);
          if (zero.isPresent() && zero.isNumber()) {
            ctx.result.checkLess(zero);
          }
        }
        if (ctx.util.fFullSimplify) {
          if (ctx.together.isTimes()) {
            IExpr[] fractionParts =
                AlgebraUtil.numeratorDenominator((IAST) ctx.together, true, EvalEngine.get());
            IExpr numerator = fractionParts[0];
            IExpr denominator = fractionParts[1];
            // common factors in numerator, denominator may be canceled here, so check if we have
            // a new minimal expression
            // evaluated: 1/(4*a) is the product of 1/4 and 1/a, which weighs more than the
            // unevaluated quotient
            ctx.result
                .checkLessPlusTimesPower(ctx.util.eval(F.Divide(numerator, denominator)));

            if (!numerator.isOne() && //
                !denominator.isOne()) {
              ctx.util.tryPolynomialQuotientRemainder(numerator, denominator, ctx.result);
            }
          }
        }
      }), //
      // a sum with a square root in a denominator, rationalized by conjugates and cancelled:
      // -1/Sqrt(a)-y/(a*Sqrt(a+y)-Sqrt(a)*(a+y)) is 1/Sqrt(a+y)
      new Step("RadicalNormalForm", CatchPolicy.RUNTIME, ctx -> {
        IExpr form = RadicalNormalForm.of(ctx.expr, ctx.util.fEngine);
        if (form.isPresent()) {
          ctx.result.checkLess(form);
        }
      }), //
      // In FullSimplify mode this is offered for every expression, as it always was — it reaches
      // further than powers of E, and rewriting -I/2*Log(4-I*4)+I/2*Log(4+I*4) is what gives the
      // -Pi/4 in a MatrixLog. Plain Simplify only offers it for an expression that has a power in
      // it, and only takes a rewrite that contracts the exponentials into a single term: WMA
      // turns E^(I*x)+E^(-I*x) into 2*Cos(x) and (E^x-E^(-x))/2 into Sinh(x), but leaves
      // 3*E^(-x)+7*E^x alone although 10*Cosh(x)+4*Sinh(x) weighs less — that form is
      // FullSimplify's.
      new Step("ExpToTrig", CatchPolicy.VALIDATE, ctx -> {
        if (ctx.util.fFullSimplify) {
          ctx.result.checkLessPlusTimesPower(ctx.util.eval(F.ExpToTrig(ctx.expr)));
        } else if (ctx.expr.has(x -> x.isPower() && (x.base().isE() || x.base().isNumber()),
            true)) {
          IExpr temp = ctx.util.eval(F.ExpToTrig(ctx.expr));
          if (!temp.isPlus()) {
            ctx.result.checkLessPlusTimesPower(temp);
          }
        }
      }), //
      // Runs in its own step with CatchPolicy.RUNTIME on purpose. Folded into
      // TogetherAndFractionParts (CatchPolicy.VALIDATE) any non-ValidateException thrown here
      // escapes tryTransformations(), whose only handler is for LimitException, and aborts the
      // whole Simplify — the caller then sees the untouched input. That is how this step first
      // turned ZTransform(n*a^n,n,z) back into z*(1/(a-z)+z/(-a+z)^2).
      new Step("ExpandFractionParts", CatchPolicy.RUNTIME, ctx -> {
        if (ctx.result.minCounter >= Config.MAX_SIMPLIFY_TOGETHER_LEAFCOUNT
            || ctx.together == ctx.expr) {
          return;
        }
        // Only worth trying when the denominator is a product of sums, which is the shape whose
        // expansion actually collapses something: (a-I*x)*(a+I*x) becomes a^2+x^2. When Together
        // already produced a single sum (or a power of one) expanding is a no-op that only
        // perturbs which candidate the pipeline settles on.
        IExpr togetherDenominator = ctx.util.eval(F.Denominator(ctx.together));
        if (!togetherDenominator.isTimes()
            || !((IAST) togetherDenominator).exists(factor -> factor.isPlus())) {
          return;
        }
        // Together leaves the denominator factored, so its result can weigh as much as the input
        // and never win: 3*(1/(a-I*x)+1/(a+I*x)) becomes (6*a)/((a-I*x)*(a+I*x)). Expanding the
        // denominator turns that into (6*a)/(a^2+x^2).
        //
        // Both candidates are offered STRICT on purpose: an equally heavy fraction is no gain, and
        // simplifyStep() returns as soon as a pass comes back with an unchanged complexity, so
        // swapping in an equally heavy result would end the fixpoint loop a pass early.
        IExpr expandedDenominator = ctx.util.eval(F.ExpandDenominator(ctx.together));
        ctx.result.checkLess(expandedDenominator);

        // ... and a denominator that leads with a negative term hides a cheaper form:
        // (I*2*x)/(-1-x^2) is the same value as (-2*I*x)/(1+x^2) but weighs more.
        IExpr signNormalized = normalizeDenominatorSign(expandedDenominator, ctx.util);
        if (signNormalized.isPresent()) {
          ctx.result.checkLess(signNormalized);
        }
      }), //
      new Step("Factorization", CatchPolicy.VALIDATE, ctx -> {
        if (!isFactorable(ctx.expr)) {
          return;
        }
        // TODO: Factor is not fast enough for large expressions!
        // Maybe restricting factoring to smaller expressions is necessary here
        if (ctx.util.fFullSimplify && ctx.expandAllCounter < 50) {
          offerFactored(ctx.expr, ctx.util.eval(F.Factor(ctx.expr)), ctx.result);
        } else if (ctx.expandAllCounter < 50 && ctx.expr.isPlus()) {
          // the square free factorization doesn't combine Sqrt(5/3)*x+Sqrt(3/5)*y, and a full
          // factorization takes long for high degrees
          IExpr combined =
              Algebra.Factor.commonPrimeRadicals((IAST) ctx.expr, ctx.util.fEngine);
          if (combined.isPresent()) {
            ctx.result.checkLess(combined);
          }
        }
        if (ctx.expandAllCounter < Config.MAX_SIMPLIFY_FACTOR_LEAFCOUNT) {
          offerFactored(ctx.expr, ctx.util.eval(F.FactorSquareFree(ctx.expr)), ctx.result);
          if (ctx.input != ctx.expr && ctx.input.isTimes() && ctx.result.result.isPlus()
              && isUnivariatePolynomial(ctx.input)) {
            // the input product was rebased to its expansion, whose square free factorization may
            // be trivial: the factored input competes with the expansion
            offerFactored(ctx.input, ctx.util.eval(F.FactorSquareFree(ctx.input)), ctx.result);
          }
        }
      }), //
      new Step("Apart", CatchPolicy.VALIDATE, ctx -> {
        if (!ctx.util.fNoApart //
            && ctx.result.minCounter < Config.MAX_SIMPLIFY_APART_LEAFCOUNT
            && isApartCandidate(ctx.expr)) {
          IExpr apart = ctx.util.eval(F.Apart(ctx.expr));
          if (!ctx.util.fFullSimplify && isPolynomialDivision(apart)) {
            // only FullSimplify divides a quotient by its denominator: (1+3*x+4*x^2)/(-5+3*x-x^2)
            // stays a quotient and doesn't become -4+(19-15*x)/(5-3*x+x^2)
            return;
          }
          if (ctx.util.fFullSimplify) {
            IExpr absorbed = absorbReciprocalFactors(apart, ctx.util);
            if (absorbed.isPresent()) {
              apart = absorbed;
            }
          }
          if (isQuotient(ctx.result.result)) {
            // a quotient keeps its form on a tie: (2+u)/(2-u) stays
            ctx.result.checkLess(apart);
          } else {
            ctx.result.checkLessPlusTimesPower(apart);
          }
        }
      }), //
      new Step("PlusFactorTermsAndLog", CatchPolicy.NONE, ctx -> {
        // the input sum, which a numeric content may have been factored out of already, or the
        // expanded input product
        final IExpr radicalSum = ctx.input.isPlus() ? ctx.input : ctx.expr;
        if (radicalSum.isPlus()) {
          // a tie goes to the product: 3*Sqrt(2)+8*Sqrt(6) is Sqrt(2)*(3+8*Sqrt(3))
          offerCommonSquareRootFactor((IAST) radicalSum, ctx.util, ctx.result);
        }
        if (ctx.util.fFullSimplify && radicalSum.isPlus()) {
          IExpr factored = factorSquareRootSum((IAST) radicalSum, ctx.util.fEngine);
          if (factored.isPresent()) {
            ctx.result.checkLess(factored);
          }
        }
        if (ctx.input.isPlus()) {
          IExpr square = halfAngleSquare((IAST) ctx.input, ctx.util.fEngine);
          if (square.isPresent()) {
            // a tie goes to the square: 1+Cos(2*x) is 2*Cos(x)^2
            ctx.result.checkLessEqual(square);
          }
        }
        if (ctx.expr.isPlus()) {
          IExpr temp = AlgebraUtil.factorTermsPlus(ctx.ast(), EvalEngine.get());
          if (temp.isPresent()) {
            final IExpr source = ctx.expr;
            final IExpr factored = temp;
            // a tie beats the sum, not a product which the factorization found:
            // -4*(-1+eps)*y stays, 4*(1-eps)*y would evaluate back to (4-4*eps)*y
            ctx.result.offerOnTie(temp,
                () -> !ctx.result.result.isTimes() && prefersFactoredPlus(source, factored));
          }

          Optional<IExpr[]> commonFactors = AlgebraUtil.findCommonFactors(ctx.ast(), true);
          if (commonFactors.isPresent()) {
            final IExpr combined =
                ctx.util.eval(F.Times(commonFactors.get()[0], commonFactors.get()[1]));
            ctx.result.offerOnTie(combined,
                () -> !ctx.result.result.isTimes() && prefersFactoredPlus(ctx.expr, combined));
          }
        }
        if (ctx.util.fFullSimplifyFunction && radicalSum.isPlus()) {
          // after the factored forms, which would take a tie from a nested root:
          // 2*Sqrt(6)+2*Sqrt(22) is 4*Sqrt(7+Sqrt(33)), 2*Sqrt(3)-Sqrt(6) is Sqrt(6*(3-2*Sqrt(2)))
          offerNestedRadicalSum((IAST) radicalSum, ctx.util.fDepth == 0 && radicalSum == ctx.input,
              ctx.util, ctx.result);
        }
        if (!ctx.expr.isPlus()) {
          return;
        }

        final IAST logSource = ctx.result.result.isPlus() //
            ? (IAST) ctx.result.result
            : ctx.ast();
        IExpr temp = ctx.util.tryPlusLog(logSource);
        if (temp.isPresent()) {
          ctx.result.checkLessEqual(temp);
        }
        // offered after tryPlusLog() so it competes against the single collapsed logarithm
        temp = ctx.util.tryPlusLogCommonFactor(logSource);
        if (temp.isPresent()) {
          ctx.result.checkLess(temp);
        }

      }), //
      // Own step with CatchPolicy.RUNTIME: these call Factor() and PolynomialGCD(), and in
      // PlusFactorTermsAndLog (CatchPolicy.NONE) anything they throw escapes tryTransformations,
      // whose only handler is for LimitException. That aborts the whole Simplify, and because Rubi
      // calls Simplify from inside Integrate the integral silently comes back unevaluated —
      // Integrate(x^2/(x^2+Sqrt(1-x^2)),x) did exactly that.
      new Step("GroupwisePlus", CatchPolicy.RUNTIME, ctx -> {
        if (!ctx.expr.isPlus()) {
          return;
        }
        // both rewrites are only worth taking when they are strictly cheaper
        IExpr temp = ctx.util.tryGroupwiseTogether(ctx.ast());
        if (temp.isPresent()) {
          ctx.result.checkLess(temp);
        }
        temp = ctx.util.tryFactorConstantPlusPower(ctx.ast());
        if (temp.isPresent()) {
          ctx.result.checkLess(temp);
        }
        ctx.util.tryCollectVariables(ctx.ast(), ctx.result);
        temp = ctx.util.tryTangentDifference(ctx.ast());
        if (temp.isPresent()) {
          // the pair itself got cheaper, so the sum wins a tie
          ctx.result.checkLessEqual(temp);
        }
      }), //
      // The forms of a univariate integer polynomial are searched as a whole: the search decides
      // between the expanded form, factorizations and nested forms with its own tie rules, so its
      // result wins a tie with the candidates of the steps above.
      new Step("UnivariatePolynomial", CatchPolicy.RUNTIME, ctx -> {
        if (!ctx.util.fFullSimplify) {
          return;
        }
        if (ctx.input.isPlus()) {
          IExpr form = UnivariatePolynomialForms.bestForm(ctx.input,
              ctx.util.fComplexityFunction, EvalEngine.get());
          if (form.isPresent()) {
            // a tie goes to the search, which has its own tie rules
            ctx.result.checkLessEqual(form);
          }
        } else {
          IExpr form = UnivariatePolynomialForms.bestQuotientForm(ctx.result.result,
              ctx.util.fComplexityFunction, EvalEngine.get());
          if (form.isPresent()) {
            // weighed as it is written, with a numeric factor of the denominator inside of it:
            // (-6+y*(-6+7*y))/(3*(-1+y)*(1+y^2)) is lighter than its evaluated form with 1/3
            IExpr evaluated = ctx.util.eval(form);
            SimplifiedResult expanded =
                new SimplifiedResult(evaluated, ctx.util.fComplexityFunction);
            if (evaluated.isTimes()
                && ctx.util.offerExpandedDenominators((IAST) evaluated, expanded)) {
              form = expanded.result;
            }
            ctx.result.checkLess(form);
          }
        }
      }), //
      new Step("DenominatorMonomial", CatchPolicy.RUNTIME, ctx -> {
        IExpr quotient = ctx.result.result;
        if (quotient.isTimes() || quotient.isPower()) {
          // a denominator leading with a negative term takes the sign of the numerator:
          // -(1+x+3*x^2)/(-3+5*x) is (1+x+3*x^2)/(3-5*x) and -2/((-1+x)*x) is 2/(x-x^2)
          IExpr expanded = ctx.util.eval(F.ExpandDenominator(quotient));
          ctx.result.checkLess(expanded);
          IExpr signNormalized = flipDenominatorSign(expanded, ctx.util);
          if (signNormalized.isPresent()) {
            // a tie goes to the flipped sign if the numerator is a negative number:
            // -1/(-3+9*x+x^2) is 1/(3-9*x-x^2)
            final IExpr flipped = signNormalized;
            ctx.result.offerOnTie(signNormalized,
                () -> flipped.isPower() || (flipped.isTimes() && flipped.first().isRational()
                    && flipped.first().isPositive() && flipped.argSize() == 2));
          }
        }
        if (ctx.util.fFullSimplify) {
          return;
        }
        final IExpr current = ctx.result.result;
        IExpr split = splitDenominatorMonomial(current, ctx.util);
        if (split.isPresent()) {
          ctx.result.offerOnTie(split, () -> prefersSplitDenominator(current));
        }
      }) //
  };

  /**
   * Divide numerator and denominator of a quotient of sums of square roots by the square root which
   * is common to all terms of the denominator: <code>(3*Sqrt(2)-2*Sqrt(5))/(Sqrt(2)+Sqrt(26))</code>
   * is <code>(3-Sqrt(10))/(1+Sqrt(13))</code>.
   *
   * @param quotient a product with one reciprocal sum
   * @param util the simplifier
   * @return the scaled quotient, or {@link F#NIL}
   */
  private static @AllowNIL IExpr cancelDenominatorRadical(IExpr quotient, SimplifyUtil util) {
    if (!quotient.isTimes() || !quotient.isNumericFunction()) {
      return F.NIL;
    }
    IAST factors = (IAST) quotient;
    int index = factors.indexOf(
        x -> x.isPower() && x.exponent().isMinusOne() && x.base().isPlus());
    if (index <= 0) {
      return F.NIL;
    }
    IAST denominator = (IAST) factors.get(index).base();
    if (denominator.argSize() > MAX_RADICAL_SUM_TERMS) {
      return F.NIL;
    }
    IInteger radicandGCD = F.C0;
    for (IExpr term : denominator) {
      IExpr radical = term.isTimes2() && term.first().isRational() ? term.second() : term;
      if (!radical.isPower() || !radical.exponent().equals(F.C1D2)
          || !radical.base().isInteger() || !((IInteger) radical.base()).isPositive()) {
        return F.NIL;
      }
      radicandGCD = radicandGCD.gcd((IInteger) radical.base());
    }
    if (radicandGCD.isOne()) {
      return F.NIL;
    }
    // multiply both by Sqrt(g)/g
    IExpr scale = F.Times(F.QQ(F.C1, radicandGCD), F.Sqrt(radicandGCD));
    IExpr numerator = util.eval(F.Expand(F.Times(scale, factors.removeAtCopy(index).oneIdentity1())));
    IExpr scaledDenominator = util.eval(F.Expand(F.Times(scale, denominator)));
    return util.eval(F.Times(numerator, F.Power(scaledDenominator, F.CN1)));
  }

  /**
   * Pull the factor <code>-1</code> out of a sum whose terms are all negative in a numeric product:
   * <code>(-1-Sqrt(5))/Sqrt(30)</code> is <code>-(1+Sqrt(5))/Sqrt(30)</code>.
   *
   * @param timesAST the product
   * @param util the simplifier
   * @return the product with the negated sum, or {@link F#NIL}
   */
  private static @AllowNIL IExpr negateNegativeSum(IAST timesAST, SimplifyUtil util) {
    if (!timesAST.isNumericFunction()) {
      return F.NIL;
    }
    int index = timesAST.indexOf(x -> x.isPlus() && ((IAST) x).forAll(IExpr::isNegativeSigned));
    if (index <= 0) {
      return F.NIL;
    }
    IExpr sum = util.eval(F.Negate(timesAST.get(index)));
    return util.eval(F.Times(F.CN1, timesAST.setAtCopy(index, sum)));
  }

  /**
   * Negate the numerator and the single reciprocal sum of a quotient if that sum leads with a
   * negative term: <code>-1/(-3+9*x)</code> is <code>1/(3-9*x)</code>.
   *
   * @param quotient a product or a power
   * @param util the simplifier
   * @return the quotient with negated numerator and denominator, or {@link F#NIL}
   */
  private static @AllowNIL IExpr flipDenominatorSign(IExpr quotient, SimplifyUtil util) {
    IAST factors = quotient.isTimes() ? (IAST) quotient : F.Times(quotient);
    int index = -1;
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      if (factor.isPower() && factor.exponent().isMinusOne() && factor.base().isPlus()) {
        if (index > 0) {
          return F.NIL;
        }
        index = i;
      }
    }
    if (index < 0 || !factors.get(index).base().first().isNegativeSigned()) {
      return F.NIL;
    }
    IExpr numerator = factors.removeAtCopy(index).oneIdentity1();
    IExpr denominator = factors.get(index).base().negate();
    return util.eval(F.Times(numerator.negate(), F.Power(denominator, F.CN1)));
  }

  /**
   * Pull the power of the variable out of the expanded denominator of a quotient:
   * <code>(-2+4*x)/(5*x+2*x^2)</code> is <code>(-2+4*x)/(x*(5+2*x))</code>.
   *
   * @param quotient a product with one reciprocal sum, a polynomial in one variable without a
   *        constant term
   * @param util the simplifier
   * @return the quotient with the factored denominator, or {@link F#NIL}
   */
  private static @AllowNIL IExpr splitDenominatorMonomial(IExpr quotient, SimplifyUtil util) {
    if (!quotient.isTimes() && !quotient.isPower()) {
      return F.NIL;
    }
    IAST factors = quotient.isTimes() ? (IAST) quotient : F.Times(quotient);
    int index = -1;
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      if (factor.isPower() && factor.base().isPlus() && factor.exponent().isMinusOne()) {
        if (index > 0) {
          return F.NIL;
        }
        index = i;
      } else if (factor.isPower() && isNegativeExponent(factor.exponent())) {
        return F.NIL;
      }
    }
    if (index < 0) {
      return F.NIL;
    }
    IAST denominator = (IAST) factors.get(index).base();
    IAST variables = VariablesSet.getVariables(quotient);
    if (variables.argSize() != 1 || !quotient.isFree(x -> x.isFraction() || x.isComplex(), true)) {
      return F.NIL;
    }
    IExpr x = variables.arg1();
    if (!denominator.isPolynomial(variables)) {
      return F.NIL;
    }
    IExpr lowest = util.eval(F.Exponent(denominator, x, S.Min));
    if (!lowest.isInteger() || !((IInteger) lowest).isPositive()) {
      return F.NIL;
    }
    IExpr monomial = F.Power(x, lowest);
    IExpr cofactor = util.eval(F.Expand(F.Divide(denominator, monomial)));
    if (!cofactor.isPlus()) {
      return F.NIL;
    }
    IASTMutable result = factors.setAtCopy(index, F.Power(cofactor, F.CN1));
    return util.eval(F.Times(result.oneIdentity1(), F.Power(monomial, F.CN1)));
  }

  /**
   * The factored denominator wins a tie with the expanded one if the numerator or the expanded
   * denominator leads with a negative term, or if the numerator is a power of a sum:
   * <code>(2+3*x)/(x*(-4+3*x))</code> and <code>(1+x)^2/(x*(2+3*x))</code>, but
   * <code>(2+4*x)/(5*x+2*x^2)</code>.
   */
  private static boolean prefersSplitDenominator(IExpr quotient) {
    IAST factors = quotient.isTimes() ? (IAST) quotient : F.Times(quotient);
    if (factors.count(x -> x.isPlus()) > 1) {
      // a factored numerator: ((1+x)*(2+x))/(x*(3+5*x))
      return true;
    }
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.base().isPlus()) {
        if (factor.exponent().isMinusOne()) {
          if (factor.base().first().isNegativeSigned()) {
            return true;
          }
        } else if (factor.exponent().isInteger() && ((IInteger) factor.exponent()).isPositive()) {
          return true;
        }
      } else if (factor.isPlus() && factor.first().isNegativeSigned()) {
        return true;
      }
    }
    return false;
  }

  /**
   * Upper bound on {@link #fTransformationCache}. The cache only has to hold the subexpressions of
   * one expression, so this is a runaway guard, not a tuning knob.
   */
  private static final int MAX_TRANSFORMATION_CACHE_SIZE = 4096;

  /**
   * Multiply the numeric factor <code>1/n</code> of a partial fraction into its denominator where
   * that is cheaper: <code>-1/(2*(-1+y))</code> becomes <code>1/(2-2*y)</code>.
   *
   * @param sum the partial fractions
   * @param util the simplifier
   * @return the sum with every such factor absorbed, or {@link F#NIL} if there was none
   */
  private static @AllowNIL IExpr absorbReciprocalFactors(IExpr sum, SimplifyUtil util) {
    if (!sum.isPlus()) {
      return F.NIL;
    }
    IASTMutable result = ((IAST) sum).copy();
    boolean changed = false;
    for (int i = 1; i < result.size(); i++) {
      IExpr summand = result.get(i);
      if (summand.isTimes2() && summand.first().isRational() && summand.second().isPower()
          && summand.second().exponent().isMinusOne() && summand.second().base().isPlus()) {
        IRational coefficient = (IRational) summand.first();
        IExpr absorbed;
        if (coefficient.numerator().abs().isOne()) {
          IExpr factor = coefficient.inverse();
          IExpr base = util.eval(F.Expand(F.Times(factor, summand.second().base())));
          absorbed = F.Power(base, F.CN1);
        } else if (!coefficient.denominator().isOne()) {
          // 8/(3*(-1+3*x)) is 8/(-3+9*x)
          IExpr base =
              util.eval(F.Expand(F.Times(coefficient.denominator(), summand.second().base())));
          absorbed = F.Times(coefficient.numerator(), F.Power(base, F.CN1));
        } else {
          continue;
        }
        // only where it pays: -1/(1+x^2) is cheaper than 1/(-1-x^2)
        if (util.fComplexityFunction.apply(absorbed) < util.fComplexityFunction.apply(summand)) {
          result.set(i, absorbed);
          changed = true;
        }
      }
    }
    return changed ? util.eval(result) : F.NIL;
  }

  private @AllowNIL IExpr tryTransformations(IExpr expr) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    final Map<IExpr, IExpr> cache =
        fFullSimplifyFunction && fDepth > 0 ? fInnerTransformationCache : fTransformationCache;
    IExpr cached = cache.get(expr);
    if (cached != null) {
      return cached;
    }
    IExpr result;
    try {
      RewriteContext ctx = new RewriteContext(this, expr);
      for (int i = 0; i < TRANSFORMATION_STEPS.length; i++) {
        TRANSFORMATION_STEPS[i].run(ctx);
      }
      result = ctx.result.result;
    } catch (LimitException aele) {
      // Not cached: whether a limit is hit depends on how deep the evaluation already was when we
      // got here, so this says nothing about the expression itself.
      return F.NIL;
    }
    if (cache.size() < MAX_TRANSFORMATION_CACHE_SIZE) {
      cache.put(expr, result);
    }
    return result;
  }

  /**
   * Rewrite the arguments, except those a hold attribute of the head keeps from evaluation. The
   * simplifier only offers rewrites that evaluation would apply anyway, so
   * <code>Simplify(Hold(x+x))</code> stays <code>Hold(x+x)</code> and the body of a
   * <code>Function</code> or the right-hand side of a <code>RuleDelayed</code> is left alone.
   */
  @Override
  protected @AllowNIL IExpr visitAST(IAST ast) {
    final IExpr head = ast.head();
    if (head.isSymbol()) {
      final int attributes = ((ISymbol) head).getAttributes();
      if ((attributes & ISymbol.HOLDALL) == ISymbol.HOLDALL
          || (attributes & ISymbol.HOLDALLCOMPLETE) == ISymbol.HOLDALLCOMPLETE) {
        return F.NIL;
      }
      if ((attributes & ISymbol.HOLDFIRST) == ISymbol.HOLDFIRST) {
        return visitArguments(ast, 2, ast.size());
      }
      if ((attributes & ISymbol.HOLDREST) == ISymbol.HOLDREST) {
        return visitArguments(ast, 1, Math.min(2, ast.size()));
      }
    }
    return super.visitAST(ast);
  }

  /**
   * Rewrite the arguments at the indices <code>[from, to)</code>.
   *
   * @return the rewritten expression, or {@link F#NIL} if no argument changed
   */
  private @AllowNIL IExpr visitArguments(IAST ast, int from, int to) {
    IASTMutable result = F.NIL;
    for (int i = from; i < to; i++) {
      IExpr temp = ast.get(i).accept(this);
      if (temp.isPresent()) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        result.set(i, temp);
      }
    }
    return result;
  }

  @Override
  public IExpr visit(IASTMutable ast) {
    SimplifiedResult sResult = new SimplifiedResult(ast, fComplexityFunction);

    if (ast.isPlus()) {
      // Has to run before the children are rewritten. In FullSimplify mode visitAST() below
      // FunctionExpand()s every summand, turning ArcSin(x) into a logarithmic form, after which the
      // complementary pair is no longer recognizable. Runs in both modes: WMA's plain
      // Simplify combines ArcSin(x)+ArcCos(x) as well.
      SimplifiedResult angleResult = new SimplifiedResult(ast, fComplexityFunction);
      complementaryAngleCombination(ast, angleResult);
      if (!angleResult.result.equals(ast)) {
        return angleResult.result;
      }
    }

    IExpr temp;
    fDepth++;
    try {
      temp = visitAST(ast);
    } finally {
      fDepth--;
    }
    if (temp.isPresent()) {
      temp = eval(temp);
      if (sResult.checkLessEqual(temp)) {
        if (temp.isAST()) {
          ast = (IASTMutable) temp;
        } else {
          return temp;
        }
      }
    }
    if (fFullSimplify && (ast.isPlus() || ast.isTimes())
        && SpecialFunctionIdentities.isCandidate(ast)) {
      // recurrences, Casoratians and transformations of special functions; Simplify leaves them
      try {
        temp = SpecialFunctionIdentities.simplify(ast, fEngine);
        // the identities answer only a form with fewer special function calls or fewer leaves,
        // so a tie of the leaf counts is accepted
        if (temp.isPresent() && sResult.checkLessEqual(temp)) {
          if (temp.isPlus() || temp.isTimes()) {
            ast = (IASTMutable) temp;
          } else {
            return temp;
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
    }
    if ((ast.isPlus() || ast.isTimes()) && ast.isNumericFunction(true)) {
      // an algebraic constant which is a rational number, like Cos(Pi/7)-Cos(2*Pi/7)+Cos(3*Pi/7)
      temp = rationalAlgebraicConstant(ast);
      if (temp.isPresent()) {
        return temp;
      }
    }
    if (!fFullSimplify && (ast.isPlus() || ast.isTimes()) && GammaSimp.isCandidate(ast)) {
      // a quotient of Gamma values of a variable-free factor, like Gamma(2/3)/Gamma(5/3); a
      // variable-free expression as a whole gets these rewrites from Simplify itself
      try {
        temp = gammaQuotientOfConstants(ast);
        if (temp.isPresent() && !temp.equals(ast) && sResult.checkLess(temp)) {
          if (temp.isPlus() || temp.isTimes()) {
            ast = (IASTMutable) temp;
          } else {
            return temp;
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
    }
    if ((ast.isPlus() || ast.isTimes()) && Hypergeometric2F1BetaFamily.isCandidate(ast, fEngine)) {
      // F(a,b;b+1;z) beside its derivative F(a+1,b+1;b+2;z): one first order relation joins them
      temp = hypergeometricBetaFamily(ast, sResult);
      if (temp.isPresent()) {
        if (temp.isPlus() || temp.isTimes()) {
          ast = (IASTMutable) temp;
        } else {
          return temp;
        }
      }
    }
    if (ast.isPower() || ast.isTimes()) {
      temp = negativeBaseExponentSplit(ast);
      // ties are taken: (-1)^(1+x)*a and -(-1)^x*a cost the same, the number goes out front
      if (temp.isPresent() && sResult.checkLessEqual(temp)) {
        if (temp.isPower() || temp.isTimes()) {
          ast = (IASTMutable) temp;
        } else {
          return temp;
        }
      }
    }
    if (ast.isPower()) {
      temp = visitPower(ast, sResult);
      if (temp.isPresent()) {
        return temp;
      }
    } else if (ast.isTimes()) {
      temp = visitTimes(ast, sResult);
      if (temp.isPresent()) {
        return temp;
      }
    } else if (ast.isPlus()) {
      temp = visitPlus(ast, sResult);
      if (temp.isPresent()) {
        return temp;
      }
    }

    temp = sResult.result;
    if (temp.isPresent()) {
      if (temp.isAST()) {
        ast = (IASTMutable) temp;
      } else {
        return temp;
      }
    }
    functionExpand(ast, sResult);
    return sResult.result;
  }

  /**
   * The value of an algebraic constant if it is a rational number: a constant of trigonometric
   * functions of rational multiples of <code>Pi</code>, see {@link RationalAngleConstants}, or one
   * with <code>Root</code> objects, whose minimal polynomial is linear. Both decisions are exact.
   *
   * @return the rational value or {@link F#NIL}
   */
  private @AllowNIL IExpr rationalAlgebraicConstant(IAST ast) {
    final boolean trigonometric = RationalAngleConstants.isCandidate(ast);
    if (!trigonometric
        && (ast.leafCount() > 400 || ast.isFree(x -> x.isAST(S.Root), true))) {
      return F.NIL;
    }
    // a step on the way: a constant which takes too long keeps its form
    return TimeLimits.callOrNil(fEngine, () -> {
      try {
        if (trigonometric) {
          return RationalAngleConstants.rationalValue(ast, fEngine);
        }
        IExpr reduced = eval(F.Quiet(F.RootReduce(ast)));
        return reduced.isRational() ? reduced : F.NIL;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
    }, ALGEBRAIC_ZERO_MILLIS);
  }

  /**
   * The Gamma quotients of a variable-free sum or product, or of the variable-free factors of a
   * product, combined: <code>5/4*Gamma(5/4)/Gamma(9/4)</code> is <code>1</code>.
   *
   * @return the evaluated result or {@link F#NIL} if there are no such factors
   */
  private @AllowNIL IExpr gammaQuotientOfConstants(IAST ast) {
    if (ast.isNumericFunction(true)) {
      return eval(GammaSimp.combsimp(ast));
    }
    if (!ast.isTimes()) {
      return F.NIL;
    }
    IASTAppendable constants = F.TimesAlloc(ast.argSize());
    IASTAppendable rest = F.TimesAlloc(ast.argSize());
    for (IExpr factor : ast) {
      (factor.isNumericFunction(true) ? constants : rest).append(factor);
    }
    if (constants.argSize() < 2 || !GammaSimp.isCandidate(constants)) {
      return F.NIL;
    }
    IExpr combined = eval(GammaSimp.combsimp(constants));
    if (combined.equals(constants)) {
      return F.NIL;
    }
    return eval(F.Times(combined, rest));
  }

  /**
   * A sum with <code>Sinc(u)</code> beside a trigonometric function of the same <code>u</code>, or
   * with an inverse hyperbolic function beside a <code>Log</code>, or with a root of a sum with a
   * rational content: the first written as <code>Sin(u)/u</code>, the second as the logarithm which
   * it is for every complex argument (<code>ArcSinh(u) == Log(u + Sqrt(1 + u^2))</code>), the third
   * with the content taken out, so that the terms can cancel.
   *
   * @return <code>0</code> or a smaller sum, otherwise {@link F#NIL}
   */
  private @AllowNIL IExpr elementaryForms(IASTMutable plusAST, SimplifiedResult sResult) {
    if (plusAST.leafCount() > 1000) {
      return F.NIL;
    }
    final Set<IExpr> trigArguments = new HashSet<IExpr>();
    final boolean[] found = new boolean[4];
    final Set<IExpr> radicands = new HashSet<IExpr>();
    plusAST.isFree(e -> {
      if (e.isPower() && e.exponent().isFraction() && e.base().isPlus()) {
        radicands.add(e.base());
      } else if (e.isAST1()) {
        IExpr h = e.head();
        if (h == S.Sinc) {
          found[0] = true;
        } else if (h == S.Sin || h == S.Cos || h == S.Tan || h == S.Cot || h == S.Csc
            || h == S.Sec) {
          trigArguments.add(e.first());
        } else if (h == S.ArcSinh || h == S.ArcCosh || h == S.ArcTanh || h == S.ArcCoth) {
          found[1] = true;
        } else if (h == S.Log) {
          found[2] = true;
        }
      }
      return false;
    }, true);
    final boolean sinc = found[0] && !trigArguments.isEmpty();
    final boolean arcHyperbolic = found[1] && found[2];
    // a root whose radicand without its content is the radicand of another root of the sum
    final Map<IExpr, IExpr> contents = new HashMap<IExpr, IExpr>();
    // every radicand without its content, computed once
    final Map<IExpr, IExpr> primitives = new HashMap<IExpr, IExpr>();
    if (radicands.size() >= 2) {
      final Map<IExpr, IExpr> radicandContents = new HashMap<IExpr, IExpr>();
      for (IExpr base : radicands) {
        IExpr c = radicandContent(base);
        if (c.isPresent()) {
          radicandContents.put(base, c);
          primitives.put(base, eval(F.Expand(F.Divide(base, c))));
        } else {
          primitives.put(base, base);
        }
      }
      for (Map.Entry<IExpr, IExpr> entry : radicandContents.entrySet()) {
        final IExpr base = entry.getKey();
        final IExpr primitive = primitives.get(base);
        if (radicands.contains(primitive) || primitives.entrySet().stream()
            .anyMatch(other -> other.getKey() != base && primitive.equals(other.getValue()))) {
          contents.put(base, entry.getValue());
        }
      }
    }
    final boolean content = !contents.isEmpty();
    if (!sinc && !arcHyperbolic && !content) {
      return F.NIL;
    }
    try {
      IExpr rewritten = plusAST.replaceAll(e -> {
        if (sinc && e.isAST(S.Sinc, 2) && trigArguments.contains(e.first())) {
          return F.Times(F.Sin(e.first()), F.Power(e.first(), F.CN1));
        }
        if (arcHyperbolic && e.isAST1() && (e.isAST(S.ArcSinh, 2) || e.isAST(S.ArcCosh, 2)
            || e.isAST(S.ArcTanh, 2) || e.isAST(S.ArcCoth, 2))) {
          IExpr log = eval(F.TrigToExp(e));
          return log.isFree(e.head(), true) ? log : F.NIL;
        }
        if (content && e.isPower() && e.exponent().isFraction()) {
          IExpr c = contents.get(e.base());
          if (c != null) {
            return F.Times(F.Power(c, e.exponent()),
                F.Power(primitives.get(e.base()), e.exponent()));
          }
        }
        return F.NIL;
      });
      if (rewritten.isNIL()) {
        return F.NIL;
      }
      IExpr evaluated = eval(rewritten);
      for (IExpr candidate : new IExpr[] {evaluated, eval(F.Together(evaluated))}) {
        if (candidate.isZero()) {
          return candidate;
        }
        if (sResult.checkLess(candidate)) {
          return sResult.result;
        }
      }
      if (!arcHyperbolic && !sinc) {
        return F.NIL;
      }
      // Log(1+u/2) beside Log(2+u): the logarithms cancel only over their content; Sin(u)*Cos(u)/u
      // beside Sin(2*u)/u: the trigonometric functions cancel only after an expansion. The
      // rewritten sum has no inverse hyperbolic function and no rewritten Sinc left for this step
      IExpr simplified = simplifyWithTheseSettings(evaluated);
      if (simplified.isZero() || sResult.checkLess(simplified)) {
        return simplified.isZero() ? simplified : sResult.result;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  /**
   * A complete simplification of <code>expr</code> with the complexity function and the mode of
   * this run; the assumptions are the engine's.
   *
   * @return the simplified expression, or <code>expr</code> itself if nothing is simpler
   */
  private IExpr simplifyWithTheseSettings(IExpr expr) {
    // Not nested: the simplification can bring back the form which started it, as FullSimplify
    // turns Log(5)+Log((1+Cos(x))/(1-Cos(x)))/2 back into Log(5)+ArcTanh(Cos(x)) for 0<x<Pi
    if (IN_SIMPLIFY_WITH_THESE_SETTINGS.get()) {
      return expr;
    }
    IN_SIMPLIFY_WITH_THESE_SETTINGS.set(Boolean.TRUE);
    try {
      IExpr simplified = simplifyStep(expr, F.NIL, fComplexityFunction,
          fComplexityFunction.apply(expr), fFullSimplify, fFullSimplifyFunction, fNoApart,
          fEngine);
      return simplified.orElse(expr);
    } finally {
      IN_SIMPLIFY_WITH_THESE_SETTINGS.set(Boolean.FALSE);
    }
  }

  /** Set while {@link #simplifyWithTheseSettings(IExpr)} runs on this thread. */
  private static final ThreadLocal<Boolean> IN_SIMPLIFY_WITH_THESE_SETTINGS =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * The positive rational content of a sum, the gcd of the numbers of its terms, if it isn't
   * <code>1</code>: <code>(5+5*y^3)^(1/3) == 5^(1/3)*(1+y^3)^(1/3)</code> for every complex
   * <code>y</code>.
   *
   * @return {@link F#NIL} for content <code>1</code> or a base which isn't a sum
   */
  private static @AllowNIL IExpr radicandContent(IExpr base) {
    if (!base.isPlus() || base.argSize() > 32) {
      return F.NIL;
    }
    IInteger numerator = F.C0;
    IInteger denominator = F.C1;
    for (IExpr term : (IAST) base) {
      IExpr number = term.isRational() ? term
          : term.isTimes() && term.first().isRational() ? term.first() : F.C1;
      IRational r = ((IRational) number).abs();
      numerator = numerator.gcd(r.numerator());
      denominator = denominator.lcm(r.denominator());
    }
    IRational c = F.QQ(numerator, denominator);
    return c.isOne() || c.isZero() ? F.NIL : c;
  }

  /**
   * The calls <code>Hypergeometric2F1(a, b, b+1, z)</code> of <code>ast</code> written through
   * one of them, see {@link Hypergeometric2F1BetaFamily}; as it evaluates, expanded or over a
   * common denominator.
   *
   * @return the simplest of these forms if it is not larger than <code>ast</code>, otherwise
   *         {@link F#NIL}
   */
  private @AllowNIL IExpr hypergeometricBetaFamily(IASTMutable ast, SimplifiedResult sResult) {
    try {
      IExpr rewritten = Hypergeometric2F1BetaFamily.rewrite(ast, fEngine);
      if (rewritten.isNIL()) {
        return F.NIL;
      }
      IExpr evaluated = eval(rewritten);
      boolean found = false;
      for (IExpr candidate : new IExpr[] {evaluated, eval(F.Expand(evaluated)),
          eval(F.Together(evaluated))}) {
        if (candidate.isZero()) {
          return candidate;
        }
        found |= sResult.checkLessEqual(candidate);
      }
      // the relations bring Gamma quotients and powers together which only the rewrites of the
      // whole expression simplify; the joined calls leave no second member for this step
      IExpr simplified = simplifyWithTheseSettings(evaluated);
      if (simplified.isZero()) {
        return simplified;
      }
      found |= sResult.checkLessEqual(simplified);
      return found ? sResult.result : F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * A number out of the exponent of a negative rational base, <code>c^(k+r) = c^k*c^r</code> for
   * an exact number <code>k</code>: it holds for the principal values because
   * <code>Log(c)</code> is a single fixed number. <code>(-1)^(2+n)*a</code> is
   * <code>(-1)^n*a</code>, <code>-(-4)^(-1+x)*3^x</code> is <code>(-4)^x*3^x/4</code>.
   *
   * @param ast a power or a product
   * @return the evaluated product or {@link F#NIL} if no factor has such a power
   */
  private @AllowNIL IExpr negativeBaseExponentSplit(IAST ast) {
    IAST factors = ast.isTimes() ? ast : F.list(ast);
    IASTAppendable result = F.TimesAlloc(factors.argSize() + 1);
    boolean changed = false;
    for (IExpr factor : factors) {
      if (factor.isPower() && factor.base().isRational() && factor.base().isNegative()
          && factor.exponent().isPlus() && factor.exponent().first().isRational()) {
        IExpr base = factor.base();
        IAST exponent = (IAST) factor.exponent();
        result.append(F.Power(base, exponent.first()));
        result.append(F.Power(base, exponent.rest().oneIdentity0()));
        changed = true;
      } else {
        result.append(factor);
      }
    }
    if (!changed) {
      return F.NIL;
    }
    IExpr split = eval(result);
    // the number has to go into the rest: -8*(-2)^n*b is not taken for (-2)^(3+n)*b, nor
    // I*(-1)^m*b for (-1)^(1/2+m)*b; a sign is
    IExpr before = constantFactor(ast);
    IExpr after = constantFactor(split);
    return eval(F.Subtract(after, before)).isZero() || eval(F.Plus(after, before)).isZero()
        ? split
        : F.NIL;
  }

  /** The product of the factors of <code>expr</code> which contain no variable. */
  private static IExpr constantFactor(IExpr expr) {
    if (expr.isTimes()) {
      IASTAppendable constant = F.TimesAlloc(2);
      for (IExpr factor : (IAST) expr) {
        if (factor.isNumericFunction(true)) {
          constant.append(factor);
        }
      }
      return constant.oneIdentity1();
    }
    return expr.isNumericFunction(true) ? expr : F.C1;
  }

  private IExpr visitPlus(IASTMutable plusAST, SimplifiedResult sResult) {
    if (fFullSimplifyFunction) {
      IExpr withoutZero = withoutAlgebraicZero(plusAST);
      if (withoutZero.isPresent()) {
        return withoutZero;
      }
    }
    IExpr temp = elementaryForms(plusAST, sResult);
    if (temp.isPresent()) {
      return temp;
    }
    temp = tryArg1IsOnePlus(plusAST, sResult);
    if (temp.isPresent()) {
      return temp;
    }
    temp = sResult.result;
    if (temp.isPlus()) {
      plusAST = (IASTMutable) sResult.result;
    }

    IASTAppendable basicPlus = F.PlusAlloc(plusAST.size());
    IASTAppendable restPlus = F.PlusAlloc(plusAST.size());
    plusAST.forEach(x -> {
      if (x.accept(isBasicAST)) {
        basicPlus.append(x);
      } else {
        restPlus.append(x);
      }
    });
    if (basicPlus.size() > 1) {
      temp = tryTransformations(basicPlus.oneIdentity0());
      if (temp.isPresent()) {
        if (!restPlus.isAST0()) {
          temp = eval(F.Plus(temp, restPlus));
        }
        if (!temp.isPlus()) {
          return temp;
        }
        if (sResult.checkLessPlusTimesPower(temp)) {
          temp = sResult.result;
          if (temp.isPlus()) {
            plusAST = (IASTMutable) sResult.result;
          }
        }
      }
    }

    temp = tryTransformations(plusAST);
    if (temp.isPresent()) {
      if (sResult.checkLessEqual(temp)) {
        temp = sResult.result;
        if (temp.isPlus()) {
          plusAST = (IASTMutable) sResult.result;
        } else {
          return temp;
        }
      }
    }

    HashedOrderlessMatcher plusRuleMap = PLUS_ORDERLESS_MATCHER;
    if (plusRuleMap != null) {
      // clear, don't toggle - HashedOrderlessMatcher#evaluateRepeated() returns NIL when the
      // flag is set, so toggling it silently skipped the matcher whenever it was not set yet
      plusAST.clearFlag(Flag.IS_HASH_EVALED);
      temp = plusRuleMap.evaluateRepeated(plusAST, fEngine);
      if (temp.isPresent()) {
        temp = eval(temp);
        // a rule that consumes the whole sum wins a tie; a partial one must not — the matcher
        // splits coefficients, so Cosh+Sinh -> E^x would turn 10*Cosh(x)+4*Sinh(x) into the
        // equally heavy 4*E^x+6*Cosh(x)
        final boolean consumedWholeSum = !temp.isPlus();
        if (consumedWholeSum ? sResult.checkLessEqual(temp)
            : sResult.checkLessPlusTimesPower(temp)) {
          return temp;
        }
      }
    }

    if (fFullSimplify) {
      functionExpand(plusAST, sResult);
    }

    return sResult.result;
  }

  private @AllowNIL IExpr visitPower(IAST powerAST, SimplifiedResult sResult) {
    if (fFullSimplifyFunction && powerAST.exponent().isFraction()
        && !powerAST.exponent().equals(F.C1D2)) {
      // other roots are denested only into square roots, see denestedHigherRoot()
      IExpr denested = denestedHigherRoot(powerAST);
      if (denested.isPresent() && sResult.checkLessPlusTimesPower(denested)) {
        return denested;
      }
    }
    if (fFullSimplify && powerAST.exponent().equals(F.C1D2) && !powerAST.base().isRational()
        && powerAST.base().isAST()) {
      // a nested square root of a field of radicals: Sqrt(c)*A/B with A, B in that field
      IExpr denested = KummerDenest.denest(powerAST.base(), 2, fEngine);
      if (denested.isPresent() && !denestsInSimplify(powerAST, denested)
          && (denestedLoses(denested) ? sResult.checkLess(denested)
              : sResult.checkLessPlusTimesPower(denested))) {
        return denested;
      }
    }
    if (fFullSimplify && powerAST.exponent().isComplex() && (powerAST.base().isExactNumber())) {
      IExpr powerSimplified = ArithmeticUtil.powerComplexComplex((IBigNumber) powerAST.base(),
          (IComplex) powerAST.exponent(), fEngine);
      if (powerSimplified.isPresent() && sResult.checkLessPlusTimesPower(powerSimplified)) {
        return powerSimplified;
      }
    }
    if (powerAST.base().isPlus2()) {

      if (fFullSimplify && powerAST.exponent().isFraction()) {
        IFraction expFrac = (IFraction) powerAST.exponent();
        if (expFrac.isNegative()) {
          IAST plus1 = (IAST) powerAST.base();
          IAST plus2 = plus1.setAtCopy(2, plus1.arg2().negate());
          IExpr product = eval(F.Expand(F.Times(plus1, plus2)));
          if (product.isRational() && !product.isZero()) {
            // (plus1)^(-p/q) = (plus2 / product)^(p/q)
            // = (plus2)^(p/q) * product^(-p/q)
            IFraction posExp = expFrac.negate();
            // Only handle 1/3 for now
            if (posExp.equals(F.C1D3)) {
              // plus2 = arg1 + arg2, where we expect arg1 = rational a, arg2 = b*Sqrt(c)
              IExpr arg1 = plus2.arg1(); // rational a
              IExpr arg2 = plus2.arg2(); // b*Sqrt(c) or -b*Sqrt(c)

              // Extract b and c from arg2
              IExpr b, c;
              if (arg2.isSqrt()) { // Sqrt(c)
                b = F.C1;
                c = arg2.first();
              } else if (arg2.isTimes() && arg2.last().isSqrt()) { // b*Sqrt(c)
                b = ((IAST) arg2).removeAtCopy(arg2.argSize()).oneIdentity1(); // all factors except
                                                                               // last
                c = arg2.last().first();
              } else {
                b = F.NIL;
                c = F.NIL;
              }

              if (b.isPresent() && c.isPresent() && arg1.isRational()) {
                IExpr denested = denestCubeRootPlusSqrt(arg1, b, c, fEngine);
                if (denested.isPresent()) {
                  // result = denested * product^(-1/3)
                  // use real cube root here
                  IExpr powerSimplified = eval(F.Times(denested, F.CubeRoot(product)));
                  if (powerSimplified.isPresent()
                      && sResult.checkLessPlusTimesPower(powerSimplified)) {
                    return powerSimplified;
                  }
                }
              }
            }
          }
        }
      }

      if (powerAST.isPowerReciprocal()) {
        // example 1/(5+Sqrt(17)) => 1/8*(5-Sqrt(17))
        IAST plus1 = (IAST) powerAST.base();
        IAST plus2 = plus1.setAtCopy(2, plus1.arg2().negate());
        // example (5+Sqrt(17)) * (5-Sqrt(17))
        IExpr expr = eval(F.Expand(F.Times(plus1, plus2)));
        if (expr.isNumber() && !expr.isZero()) {
          // only where it pays: 1/(2+Sqrt(3)) and 2-Sqrt(3) weigh the same, and a product with it
          // like Sqrt(5)/(2+Sqrt(3)) keeps its quotient form
          IExpr powerSimplified = S.Times.of(expr.inverse(), plus2);
          if (sResult.checkLess(powerSimplified)) {
            return powerSimplified;
          }
          // 1/(2+2*Sqrt(2)) is -1/2+1/Sqrt(2), not -1/4*(2-2*Sqrt(2))
          powerSimplified = eval(F.Expand(powerSimplified));
          if (sResult.checkLess(powerSimplified)) {
            return powerSimplified;
          }
        }
      } else {
        int n = powerAST.exponent().toIntDefault();
        if (F.isPresent(n) && Math.abs(n) < Config.MAX_SIMPLIFY_EXPAND_PLUS_EXPONENT) {
          if (n < 0) {
            powerAST = F.Power(powerAST.base(), F.ZZ(-n));
          }
          IExpr powerSimplified = tryExpandTransformation(powerAST, powerAST);
          if (powerSimplified.isPresent()) {
            if (n < 0) {
              return F.Power(powerSimplified, -1);
            }
            return powerSimplified;
          }
          if (n > 0 && powerAST.isFree(x -> x.isAtom() && !x.isRational(), false)) {
            // a power of a sum of radicals of rationals is expanded on a tie: (1+Sqrt(2))^2 is
            // 3+2*Sqrt(2)
            powerSimplified = eval(F.Expand(powerAST));
            if (sResult.checkLessPlusTimesPower(powerSimplified)) {
              return powerSimplified;
            }
          }
        }
      }
    }
    if (powerAST.base().isE() && powerAST.exponent().isPlus()) {
      // E^(a*Log(f)+b+Log(g)) ==> E^(b) * f^a * g
      IAST plusAST = (IAST) powerAST.exponent();
      IASTAppendable plusResult = F.NIL;
      IASTAppendable logFactor = F.NIL;
      for (int i = 1; i < plusAST.size(); i++) {
        IExpr plusArg = plusAST.get(i);
        if (plusArg.isTimes()) {
          IAST timesAST = (IAST) plusArg;
          int indx1 = timesAST.indexOf(x -> x.isLog());
          if (indx1 > 0) {
            int indx2 = timesAST.indexOf(x -> x.isLog(), indx1 + 1);
            if (indx2 < 0) {
              if (plusResult.isNIL()) {
                plusResult = plusAST.copyUntil(plusAST.argSize(), i);
                logFactor = F.TimesAlloc(10);
              }
              logFactor.append(F.Power(timesAST.get(indx1).first(), timesAST.removeAtCopy(indx1)));
              continue;
            }
          }
        } else if (plusArg.isLog()) {
          if (plusResult.isNIL()) {
            plusResult = plusAST.copyUntil(plusAST.argSize(), i);
            logFactor = F.TimesAlloc(10);
          }
          logFactor.append(plusArg.first());
          continue;
        }
        if (plusResult.isPresent()) {
          plusResult.append(plusArg);
        }
      }

      if (plusResult.isPresent()) {
        logFactor.append(F.Power(S.E, plusResult));
        IExpr temp = eval(logFactor);
        sResult.checkLessEqual(temp);
      }
    }
    return F.NIL;
  }

  // Solve: u^3 + 15*u*v^2 = -2 AND 3*u^2*v + 5*v^3 = 1
  // Try denominators 1,2,3,4... for u = p/d, v = q/d
  private static @AllowNIL IExpr denestCubeRootPlusSqrt(IExpr a, IExpr b, IExpr c, EvalEngine engine) {
    // (a + b*Sqrt(c))^(1/3) = u + v*Sqrt(c)?
    // u^3 + 3*u*v^2*c = a
    // 3*u^2*v + v^3*c = b
    // Try rational u,v with small denominators
    for (int den = 1; den <= 12; den++) {
      for (int pn = -den * 4; pn <= den * 4; pn++) {
        for (int qn = -den * 4; qn <= den * 4; qn++) {
          IRational u = F.QQ(pn, den).normalize();
          IRational v = F.QQ(qn, den).normalize();
          // Check: u^3 + 3*u*v^2*c == a and 3*u^2*v + v^3*c == b
          IExpr rationalPart =
              engine.evaluate(F.Plus(F.Power(u, 3), F.Times(F.C3, u, F.Power(v, 2), c)));
          if (rationalPart.equals(a)) {
            IExpr irrationalPart =
                engine.evaluate(F.Plus(F.Times(F.C3, F.Power(u, 2), v), F.Times(F.Power(v, 3), c)));
            if (irrationalPart.equals(b)) {
              return F.Times(F.QQ(1, den), F.Plus(pn, F.Times(qn, F.Sqrt(c))));
            }
          }
        }
      }
    }
    return F.NIL;
  }


  /**
   * Test whether <code>numerator/denominator</code> is <code>1</code> although the two are written
   * differently. Both are expanded first. For two polynomials the expanded forms are canonical, so
   * they are equal exactly when they are structurally equal; only a quotient with a radical or a
   * function in it — like <code>(x^2*Sqrt(-4+x^2)-...)/((4-5*x^2+x^4)*(x/Sqrt(-4+x^2)+...))</code>
   * — needs the numeric test of {@link S#PossibleZeroQ}, which is the expensive part.
   *
   * @param numerator the numerator of the fraction
   * @param denominator the denominator of the fraction
   * @return <code>true</code> if the fraction is <code>1</code>
   */
  private static boolean isQuotientOne(IExpr numerator, IExpr denominator) {
    try {
      IExpr numer = F.evalExpandAll(numerator);
      IExpr denom = F.evalExpandAll(denominator);
      if (numer.equals(denom)) {
        return true;
      }
      VariablesSet variables = new VariablesSet(numer);
      variables.addVarList(denom);
      IAST varList = variables.getVarList();
      if (numer.isPolynomial(varList) && denom.isPolynomial(varList)) {
        return false;
      }
      return S.PossibleZeroQ.ofQ(F.Subtract(numer, denom));
    } catch (LimitException le) {
      return false;
    }
  }

  /** The largest product of two sums in a denominator which is expanded. */
  private static final int MAX_DENOMINATOR_PAIR_LEAFCOUNT = 60;

  /**
   * Offer the product with two sums of the denominator multiplied out: the expanded product can
   * weigh less than two reciprocals, <code>(-2+y^2)/((2+x)*(-1+x+3*x^2))</code> is
   * <code>(-2+y^2)/(-2+x+7*x^2+3*x^3)</code>.
   *
   * @return <code>true</code> if a candidate won
   */
  private boolean offerExpandedDenominators(IAST timesAST, SimplifiedResult sResult) {
    boolean won = false;
    for (int i = 1; i < timesAST.size(); i++) {
      if (!isReciprocalOfPrimitiveSum(timesAST.get(i))) {
        continue;
      }
      for (int j = i + 1; j < timesAST.size(); j++) {
        if (!isReciprocalOfPrimitiveSum(timesAST.get(j))) {
          continue;
        }
        IExpr pair = F.Times(timesAST.get(i).base(), timesAST.get(j).base());
        if (pair.leafCount() <= MAX_DENOMINATOR_PAIR_LEAFCOUNT) {
          IASTAppendable rest = timesAST.removePositionsAtCopy(new int[] {i, j}, 2);
          rest.append(F.Power(F.evalExpand(pair), F.CN1));
          won |= sResult.checkLess(eval(rest));
        }
      }
    }
    return won;
  }

  /**
   * Test for <code>1/sum</code> whose terms have no common numeric factor. With one,
   * <code>1/((4+2*x)*(5-3*x))</code> has a form with smaller numbers.
   */
  private boolean isReciprocalOfPrimitiveSum(IExpr factor) {
    return factor.isPower() && factor.exponent().isMinusOne() && factor.base().isPlus()
        && AlgebraUtil.factorTermsPlus((IAST) factor.base(), fEngine).isNIL();
  }

  /**
   * Write the factors <code>ArcTanh(q)</code> and <code>ArcCoth(q)</code> of a rational
   * <code>q</code> as logarithms, which take up a number of the product and join its other
   * logarithms: <code>1/(4*ArcTanh(1/2)*Log(6))</code> is <code>1/(Log(6)*Log(9))</code>.
   *
   * @return the simplified product or {@link F#NIL}
   */
  private @AllowNIL IExpr logarithmicArcTanh(IAST timesAST) {
    if (fInLogarithmicForm) {
      return F.NIL;
    }
    IExpr logarithms = timesAST.map(x -> {
      IExpr function = x.isPower() && x.exponent().isInteger() ? x.base() : x;
      if ((function.isArcTanh() || function.isAST(S.ArcCoth, 2)) && function.first().isRational()) {
        IRational q = (IRational) function.first();
        if (function.isArcTanh() ? q.abs().isLT(F.C1) : F.C1.isLT(q.abs())) {
          IExpr log = F.Times(F.C1D2,
              F.Log(F.Divide(F.Plus(q, F.C1), function.isArcTanh() ? F.Subtract(F.C1, q)
                  : F.Subtract(q, F.C1))));
          return function == x ? log : F.Power(log, x.exponent());
        }
      }
      return x;
    }, 1);
    if (logarithms.equals(timesAST)) {
      return F.NIL;
    }
    fInLogarithmicForm = true;
    try {
      // one denominator: the factor 2 of 1/(Log(3)/2) and a fraction in a sum have to meet
      IExpr product = eval(AlgebraUtil.togetherExpr(eval(logarithms), fEngine));
      return product.accept(this).orElse(product);
    } finally {
      fInLogarithmicForm = false;
    }
  }

  private @AllowNIL IExpr visitTimes(IASTMutable timesAST, SimplifiedResult sResult) {
    final IExpr denominator = eval(F.Denominator(timesAST));
    if (!denominator.isNumber()) {
      final IExpr numerator = eval(F.Numerator(timesAST));
      if (numerator.isAST(S.RealAbs, 2) && numerator.first().equals(denominator)
          && denominator.isPlus() && denominator.first().isRational()) {
        IRational n = (IRational) denominator.first();
        IExpr rest = denominator.rest().oneIdentity0();
        // Piecewise({{-1,rest<(-n)}},1)
        return F.Piecewise(F.list(F.list(F.CN1, F.Less(rest, n.negate()))), F.C1);
      } else if (denominator.isAST(S.RealAbs, 2) && denominator.first().equals(numerator)
          && numerator.isPlus() && numerator.first().isRational()) {
        IRational n = (IRational) numerator.first();
        IExpr rest = numerator.rest().oneIdentity0();
        // Piecewise({{-1,rest<(-n)}},1)
        return F.Piecewise(F.list(F.list(F.CN1, F.Less(rest, n.negate()))), F.C1);
      }
      if ((fFullSimplify || numerator.isTimes() || denominator.isTimes())
          && isQuotientOne(numerator, denominator)) {
        return F.C1;
      }
    }

    IExpr temp = reduceNumberFactor(timesAST);
    if (temp.isPresent()) {
      sResult.result = temp;
      sResult.minCounter = fComplexityFunction.apply(temp);
    }

    if (fFullSimplify) {
      temp = splitAbsOfProduct(timesAST);
      if (temp.isPresent() && sResult.checkLess(temp)) {
        return temp;
      }
    }
    if (fFullSimplify && denominator.isTimes() && !denominator.equals(timesAST)) {
      // the factors of the denominator as one product: 1/(x*Conjugate(x)) is 1/Abs(x)^2
      temp = denominator.accept(this);
      if (temp.isPresent() && !temp.equals(denominator)) {
        temp = eval(F.Divide(F.Numerator(timesAST), temp));
        if (sResult.checkLess(temp)) {
          return temp;
        }
      }
    }

    if (fFullSimplify) {
      if (offerExpandedDenominators(timesAST, sResult)) {
        return sResult.result;
      }
      temp = logarithmicArcTanh(timesAST);
      if (temp.isPresent() && sResult.checkLess(temp)) {
        return temp;
      }
    }

    // before the denominator is rationalized: (3-Sqrt(10))/(1+Sqrt(13)) weighs less than its
    // rationalized form
    temp = cancelDenominatorRadical(timesAST, this);
    if (temp.isPresent() && sResult.checkLess(temp)) {
      return temp;
    }
    temp = negateNegativeSum(timesAST, this);
    if (temp.isPresent() && sResult.checkLess(temp)) {
      return temp;
    }

    temp = reduceConjugateFactors(timesAST, sResult);
    if (temp.isPresent()) {
      return temp;
    }

    temp = mergePowers(timesAST);
    if (temp.isPresent() && sResult.checkLess(temp)) {
      return temp;
    }
    temp = tryTransformations(sResult.result.orElse(timesAST));
    if (temp.isPresent()) {
      sResult.result = temp;
    }
    temp = sResult.result.orElse(timesAST);
    sResult.minCounter = fComplexityFunction.apply(temp);
    functionExpand(temp, sResult);
    // the number factor was moved without a comparison
    SimplifiedResult original = new SimplifiedResult(timesAST, fComplexityFunction);
    if (sResult.minCounter > original.minCounter) {
      sResult.result = timesAST;
      sResult.minCounter = original.minCounter;
    }
    return F.NIL;
  }
}
