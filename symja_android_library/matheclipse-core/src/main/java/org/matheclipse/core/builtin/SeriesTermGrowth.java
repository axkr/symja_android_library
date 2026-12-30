package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.series.Lead;
import org.matheclipse.core.series.LeadTerm;

/**
 * The growth of the term of a series, which decides whether the series converges: a product of
 * powers of polynomials, exponentials, logarithms, factorials and binomials of <code>n</code>
 * behaves for large <code>n</code> as a constant times
 *
 * <pre>
 * n^(k*n) * E^(c1*n^e1+c2*n^e2+...) * r^n * n^s * Log(n)^l * Log(Log(n))^m
 * </pre>
 *
 * with exponents <code>e</code> other than <code>1</code>, and times a periodic factor. The factors
 * <code>Gamma(a*n+b)</code> are replaced by Stirling's formula. The numbers <code>c</code>,
 * <code>r</code>, <code>s</code>, <code>l</code> and <code>m</code> may have parameters.
 *
 * <p>
 * The levels are compared from left to right: the first one which grows or decreases decides. If
 * all levels before <code>n^s</code> have the absolute value 1,
 * <ul>
 * <li>the terms with a direction <code>E^(I*t*n)</code>, <code>t</code> no multiple of
 * <code>2*Pi</code>, have bounded sums, and the series converges if the rest tends to 0 (Dirichlet),
 * <li>with a slow phase <code>E^(I*c*n^e)</code>, <code>0&lt;e&lt;1</code>, the series and the
 * integral converge together (van der Corput), which is for <code>Re(s)&lt;e-1</code>,
 * <li>with a fast phase, <code>e&gt;1</code>, only estimates are known,
 * <li>without a phase the series converges for <code>Re(s)&lt;-1</code>; at <code>Re(s)==-1</code>
 * the logarithms decide.
 * </ul>
 */
final class SeriesTermGrowth {

  private final EvalEngine engine;
  private final ISymbol n;

  /** The number <code>k</code>. */
  private IExpr factorialRate = F.C0;
  /** The numeric factor of <code>r</code>. */
  private IExpr ratio = F.C1;
  /** The factor <code>base^ratioPower</code> of <code>r</code> which contains a parameter. */
  private IExpr ratioBase = F.NIL;
  private IExpr ratioPower = F.C0;
  /** The exponent <code>s</code>. */
  private IExpr power = F.C0;
  /** The exponent <code>l</code>. */
  private IExpr logPower = F.C0;
  /** The exponent <code>m</code>. */
  private IExpr logLogPower = F.C0;
  /** The product of the factors with a parameter which are free of <code>n</code>. */
  private IExpr parameter = F.C1;

  /** The divisors of the term whose leading coefficient has a parameter. */
  private final List<IExpr> parametricDivisors = new ArrayList<IExpr>();
  /** Is there a factor which is only known to be bounded, as <code>Sin(n^2)^3</code>? */
  private boolean bounded = false;
  /** The factors which are periodic or almost periodic, as <code>Sin(n)</code>. */
  private PeriodicFactor waves = null;
  /** The factor <code>Sin(x*n+b)</code> or <code>Cos(x*n+b)</code> with a parameter in x. */
  private IExpr symbolicWave = F.NIL;
  /** The factors <code>base^(c*n^e)</code>, <code>e!=1</code>, as <code>{e, base, c}</code>. */
  private final List<IExpr[]> exponentials = new ArrayList<IExpr[]>();
  /** The highest exponent of <code>n</code> in the phase of a factor <code>Sin(n^e+...)</code>. */
  private IExpr phase = F.NIL;
  /** The exponent <code>j</code> of the factors which are at most <code>1/Abs(Sin(q*n))^j</code>. */
  private IExpr smallDivisor = F.C0;
  /** Are the factors with a small divisor positive and not smaller than 1? */
  private boolean divisorAboveOne = true;
  /** Is there a factor which doesn't change monotonically, as the primes? */
  private boolean rough = false;
  /** Is there a factor between two numbers of the same sign, as <code>2+Sin(n)</code>? */
  private boolean enclosed = false;
  /** Is there a factor which is 0 for every large <code>n</code>, as <code>Pochhammer(-2,n)</code>? */
  private boolean terminates = false;
  /** The parameter <code>a</code> of a factor <code>Pochhammer(a,n)</code>. */
  private IExpr pochhammer = F.NIL;
  /** The parameter <code>b</code> of a factor <code>Binomial(b,n)</code>. */
  private IExpr binomial = F.NIL;
  /** Is there a factor which has a pole for every large <code>n</code>, as <code>Gamma(-n)</code>? */
  private boolean hasPoles = false;
  /** The logarithm of the factor of <code>r</code> with a symbolic exponent, as (1/4)^(n*p). */
  private IExpr ratioLogarithm = F.C0;
  /** The factor <code>E^(c*n^p)</code> with a parameter in <code>p</code>, as <code>{p, c}</code>. */
  private IExpr[] symbolicExponential = null;

  private SeriesTermGrowth(ISymbol n, EvalEngine engine) {
    this.n = n;
    this.engine = engine;
  }

  /**
   * Does the series of <code>f</code> over <code>n</code> converge?
   *
   * @return <code>True</code>, <code>False</code>, a condition on the parameter of a power series
   *         or of an exponent, or {@link F#NIL} if the growth of <code>f</code> isn't known
   */
  static @AllowNIL IExpr convergence(IExpr f, ISymbol n, EvalEngine engine) {
    IExpr result = productConvergence(f, n, engine);
    if (result.isPresent()) {
      return result;
    }
    if (f.isPlus() || !f.isFree(IExpr::isPlus, false)) {
      IExpr together = engine.evalQuiet(F.Together(f));
      result = productConvergence(together, n, engine);
      if (result.isPresent()) {
        return result;
      }
      IExpr expanded = engine.evalQuiet(F.Expand(f));
      result = expanded.isPlus() ? sumConvergence((IAST) expanded, n, engine) : F.NIL;
      if (result.isPresent()) {
        return result;
      }
    }
    if (f.has(x -> x.isSin() || x.isCos(), true)) {
      // Sin(Sqrt(n))^2/n is 1/(2*n)-Cos(2*Sqrt(n))/(2*n)
      final IExpr reduced =
          TimeLimits.evaluateOrNil(F.Expand(F.TrigReduce(f)), TRIG_REDUCE_MILLIS);
      if (reduced.isPlus()) {
        result = sumConvergence(joinedPlainTerms((IAST) reduced, engine), n, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      if (f.has(x -> x.isPower() && x.base().isNumericFunction(true) && !x.exponent().isFree(n)
          || (x.isSin() || x.isCos()) && !x.first().isFree(F.Log(n)), true)) {
        // Sin(Sqrt(n))*E^(I*Sqrt(n)) is I/2-I/2*E^(2*I*Sqrt(n)), Cos(Log(n)) is n^I/2+n^(-I)/2
        final IExpr powers =
            TimeLimits.evaluateOrNil(F.Expand(F.TrigToExp(f)), TRIG_REDUCE_MILLIS);
        if (powers.isPlus()) {
          return sumConvergence((IAST) powers, n, engine);
        }
      }
    }
    return F.NIL;
  }

  /**
   * The sum with one common denominator for the terms without circular functions, which may cancel:
   * <code>1/(2*n)-1/(2*n+1)</code>.
   */
  private static IAST joinedPlainTerms(IAST sum, EvalEngine engine) {
    final IAST plain = sum.select(x -> x.isFree(y -> y.isSin() || y.isCos(), true));
    if (plain.argSize() < 2) {
      return sum;
    }
    final IASTAppendable result = F.PlusAlloc(sum.argSize());
    final IExpr together = engine.evalQuiet(F.Together(plain));
    if (!together.isZero()) {
      result.append(together);
    }
    result.appendArgs(sum.select(x -> !x.isFree(y -> y.isSin() || y.isCos(), true)));
    return result;
  }

  /** The time to write a term as a sum of circular functions. */
  private static final long TRIG_REDUCE_MILLIS = 1000L;

  /** The tests which <code>SumConvergence</code> can be asked to use. */
  enum Test {
    RATIO, ROOT, RAABE, INTEGRAL;

    /** @return <code>null</code> for the name of another method */
    static Test of(IExpr name) {
      switch (name.isString() ? name.toString() : "") {
        case "RatioTest":
          return RATIO;
        case "RootTest":
          return ROOT;
        case "RaabeTest":
          return RAABE;
        case "IntegralTest":
          return INTEGRAL;
        default:
          return null;
      }
    }
  }

  /**
   * As {@link #convergence(IExpr, ISymbol, EvalEngine)}, if the <code>test</code> decides the
   * convergence, at least for some values of the parameters.
   *
   * @return {@link F#NIL} if the test isn't applicable to <code>f</code> or decides nothing
   */
  static @AllowNIL IExpr convergence(IExpr f, ISymbol n, Test test, EvalEngine engine) {
    for (IExpr term : new IExpr[] {f, engine.evalQuiet(F.Together(f))}) {
      final SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
      if (growth.multiply(term, F.C1)) {
        return growth.isDecidedBy(term, test) ? growth.withDivisorConditions(term, growth.decide())
            : F.NIL;
      }
    }
    return F.NIL;
  }

  private boolean isDecidedBy(IExpr f, Test test) {
    if (enclosed) {
      return false;
    }
    if (terminates || !factorialRate.isZero()) {
      return test == Test.RATIO || test == Test.ROOT || hasPositiveValues(f);
    }
    // the limit of the ratio of two terms and of the root of a term is Abs(r)
    final boolean isGeometric = exponentials.stream().anyMatch(x -> isAboveOne(x[0]))
        || ratioBase.isPresent() || compareToOne(engine.evaluate(F.Abs(ratio))) != 0;
    switch (test) {
      case RATIO:
      case ROOT:
        return isGeometric && waves == null && symbolicWave.isNIL() && phase.isNIL() && !bounded;
      case RAABE:
        // n*(a(n)/a(n+1)-1) tends to -s
        return hasPositiveValues(f)
            && (isGeometric || !exponentials.isEmpty() || !engine.evaluate(power).isMinusOne()
                || logPower.isZero() && logLogPower.isZero());
      default:
        return hasPositiveValues(f) && !rough;
    }
  }

  private boolean isAboveOne(IExpr e) {
    return engine.evalTrue(F.Greater(e, F.C1));
  }

  /**
   * Is the term known to be a positive number for large <code>n</code>, or a negative one, at least
   * for real parameters in the exponents of <code>n</code> and <code>Log(n)</code>?
   */
  private boolean hasPositiveValues(IExpr f) {
    return !bounded && waves == null && symbolicWave.isNIL() && phase.isNIL()
        && smallDivisor.isZero()
        && (ratioBase.isNIL() || isAssumed(F.Greater(ratioBase, F.C0)))
        && exponentials.stream().allMatch(x -> isReal(F.Times(x[2], F.Log(x[1]))))
        && compareToOne(engine.evaluate(F.Divide(ratio, F.Abs(ratio)))) == 0
        && isRealOrParameter(power) && isRealOrParameter(logPower)
        && isRealOrParameter(logLogPower);
  }

  private boolean isRealOrParameter(IExpr x) {
    return !x.isNumericFunction(true) || isReal(x);
  }

  private boolean isReal(IExpr x) {
    return engine.evalTrue(F.Element(x, S.Reals));
  }

  private static @AllowNIL IExpr productConvergence(IExpr f, ISymbol n, EvalEngine engine) {
    SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
    if (!growth.multiply(f, F.C1)) {
      return F.NIL;
    }
    return growth.withDivisorConditions(f, growth.withTermination(growth.decide()));
  }

  /**
   * The series with a factor <code>Pochhammer(a,n)</code> ends for <code>a==0,-1,-2,...</code>. The
   * condition <code>Re(a)&lt;0</code> leaves out only the first of these numbers.
   */
  private @AllowNIL IExpr withTermination(IExpr converges) {
    if (converges.isNIL() || converges.isTrue()) {
      return converges;
    }
    if (binomial.isPresent()) {
      // the series with a factor Binomial(b,n) ends for b==0,1,2,...
      if (isAssumed(F.And(F.Element(binomial, S.Integers), F.GreaterEqual(binomial, F.C0)))) {
        return S.True;
      }
      if (binomial.isSymbol() && engine.evaluate(F.subst(converges, binomial, F.C0)).isFalse()
          && engine.evaluate(F.subst(converges, binomial, F.C1)).isTrue()
          && engine.evaluate(F.subst(converges, binomial, F.C2)).isTrue()) {
        return engine.evaluate(F.Or(converges, F.Equal(binomial, F.C0)));
      }
    }
    if (pochhammer.isNIL()) {
      return converges;
    }
    if (isAssumed(F.And(F.Element(pochhammer, S.Integers), F.LessEqual(pochhammer, F.C0)))) {
      return S.True;
    }
    if (pochhammer.isSymbol() && engine.evaluate(F.subst(converges, pochhammer, F.C0)).isFalse()
        && engine.evaluate(F.subst(converges, pochhammer, F.CN1)).isTrue()
        && engine.evaluate(F.subst(converges, pochhammer, F.CN2)).isTrue()) {
      return engine.evaluate(F.Or(converges, F.Equal(pochhammer, F.C0)));
    }
    return converges;
  }

  /** Does the condition on the parameters hold under the assumptions? */
  private boolean isAssumed(IExpr condition) {
    return engine.evalQuiet(F.Refine(condition)).isTrue();
  }

  /**
   * The condition under which the series of <code>f</code> converges, if <code>converges</code> is
   * the one for divisors whose leading coefficients aren't 0: <code>c!=0</code> for
   * <code>1/(c*n^3+2)</code>, and <code>True</code> for <code>1/(c*n^3+n^2)</code>. A divisor of a
   * lower degree makes the terms larger, so the series doesn't converge for more values of the
   * other parameters then.
   */
  private @AllowNIL IExpr withDivisorConditions(IExpr f, IExpr converges) {
    if (parametricDivisors.isEmpty() || converges.isNIL() || converges.isFalse()) {
      return converges;
    }
    final IASTAppendable conditions = F.ast(S.And, parametricDivisors.size());
    for (IExpr divisor : parametricDivisors) {
      final IExpr degree = degree(divisor);
      final IExpr coefficient = engine.evalQuiet(F.Coefficient(divisor, n, degree));
      final IExpr rest = engine
          .evalQuiet(F.Expand(F.Subtract(divisor, F.Times(coefficient, F.Power(n, degree)))));
      if (!canVanish(coefficient)) {
        conditions.append(converges);
        continue;
      }
      final IExpr unequal = F.And(F.Unequal(coefficient, F.C0), converges);
      if (rest.isZero()) {
        conditions.append(unequal);
        continue;
      }
      final IExpr otherwise =
          convergence(engine.evalQuiet(F.subst(f, divisor, rest)), n, engine);
      if (otherwise.equals(converges)) {
        conditions.append(converges);
      } else {
        conditions.append(otherwise.isPresent() ? F.Or(unequal, otherwise) : unequal);
      }
    }
    return engine.evaluate(conditions);
  }

  /** Can a factor with a parameter be 0? It can't, if it is <code>1/a</code> or <code>E^a</code>. */
  private static boolean canVanish(IExpr factor) {
    if (factor.isTimes()) {
      return ((IAST) factor).exists(x -> canVanish(x));
    }
    if (factor.isPower()) {
      return !factor.exponent().isNegativeResult() && canVanish(factor.base());
    }
    return !factor.isNumericFunction(true);
  }

  /**
   * A sum of convergent series converges, and one with a single divergent series diverges. If only
   * one series needs a condition, it is the condition for the sum.
   */
  private static @AllowNIL IExpr sumConvergence(IAST sum, ISymbol n, EvalEngine engine) {
    final IExpr conjunction =
        sumOfPositiveMultiples(sum, n, engine).orElseGet(() -> sumOfTwoPowers(sum, n, engine));
    if (conjunction.isPresent()) {
      return conjunction;
    }
    int divergent = 0;
    int vanishing = 0;
    int constant = 0;
    IExpr condition = F.NIL;
    for (IExpr term : sum) {
      SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
      if (!growth.multiply(term, F.C1)) {
        return F.NIL;
      }
      IExpr converges = growth.withDivisorConditions(term, growth.decide());
      if (converges.isTrue() || growth.vanishes()) {
        vanishing++;
      } else if (converges.isFalse() && growth.isAwayFromZero()) {
        constant++;
      }
      if (converges.isFalse()) {
        divergent++;
      } else if (!converges.isTrue()) {
        if (converges.isNIL() || condition.isPresent()) {
          return F.NIL;
        }
        condition = converges;
      }
    }
    if (condition.isPresent()) {
      return divergent == 0 ? condition : F.NIL;
    }
    if (constant == 1 && vanishing == sum.argSize() - 1) {
      // the terms of the series don't tend to 0
      return S.False;
    }
    if (divergent > 1) {
      return F.NIL;
    }
    return F.booleSymbol(divergent == 0);
  }

  /**
   * If the terms are asymptotically positive multiples of <code>n^s*Log(n)^l*...</code>, no two of
   * them cancel, so that all of their series have to converge.
   */
  private static @AllowNIL IExpr sumOfPositiveMultiples(IAST sum, ISymbol n, EvalEngine engine) {
    final IASTAppendable conditions = F.ast(S.And, sum.argSize());
    for (IExpr term : sum) {
      final SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
      if (!growth.multiply(term, F.C1) || growth.bounded || growth.waves != null
          || growth.symbolicWave.isPresent() || growth.phase.isPresent()
          || !growth.smallDivisor.isZero() || growth.terminates
          || !growth.parametricDivisors.isEmpty() || !growth.hasPositiveConstant(term)) {
        return F.NIL;
      }
      final IExpr converges = growth.decide();
      if (converges.isNIL()) {
        return F.NIL;
      }
      if (!conditions.contains(converges)) {
        conditions.append(converges);
      }
    }
    return engine.evaluate(conditions);
  }

  /**
   * The series of <code>c1*n^s1+c2*n^s2</code> with different exponents converges only if both
   * series do. With the same exponent it is <code>(c1+c2)*n^s1</code>.
   */
  private static @AllowNIL IExpr sumOfTwoPowers(IAST sum, ISymbol n, EvalEngine engine) {
    if (sum.argSize() != 2) {
      return F.NIL;
    }
    final IExpr[] exponents = new IExpr[2];
    final IExpr[] coefficients = new IExpr[2];
    final IASTAppendable conditions = F.ast(S.And, 2);
    for (int i = 0; i < 2; i++) {
      final IExpr term = sum.get(i + 1);
      exponents[i] = engine.evaluate(F.Simplify(F.Divide(F.Times(n, F.D(term, n)), term)));
      coefficients[i] = engine.evaluate(F.Divide(term, F.Power(n, exponents[i])));
      if (!exponents[i].isFree(n) || !coefficients[i].isNumericFunction(true)
          || coefficients[i].isZero()) {
        return F.NIL;
      }
      final IExpr converges =
          productConvergence(engine.evaluate(F.Power(n, exponents[i])), n, engine);
      if (converges.isNIL()) {
        return F.NIL;
      }
      if (!conditions.contains(converges)) {
        conditions.append(converges);
      }
    }
    final IExpr total = engine.evaluate(F.Simplify(F.Plus(coefficients[0], coefficients[1])));
    final IExpr both = engine.evaluate(conditions);
    if (!total.isZero()) {
      return engine.evalQuiet(F.PossibleZeroQ(total)).isFalse() ? both : F.NIL;
    }
    if (conditions.exists(x -> x.isTrue())) {
      // 1/n^3-1/n^p converges for p==3 in any case
      return both;
    }
    final boolean isNegative =
        java.util.Arrays.stream(exponents).allMatch(x -> x.isReal() || isNegated(x));
    // p==1
    final IExpr left = exponents[exponents[0].isReal() ? 1 : 0];
    final IExpr right = exponents[exponents[0].isReal() ? 0 : 1];
    final IExpr equal = isNegative ? F.Equal(F.Negate(left), F.Negate(right)) : F.Equal(left, right);
    return engine.evaluate(F.Or(equal, both));
  }

  /** Is <code>C</code> positive in the growth <code>C*r^n*n^s*...</code> of the factor? */
  private boolean hasPositiveConstant(IExpr factor) {
    if (factor.isFree(n)) {
      return factor.isPositive();
    }
    if (factor.isTimes()) {
      return ((IAST) factor).forAll(x -> hasPositiveConstant(x));
    }
    if (factor.isPower()) {
      final IExpr exponent = factor.exponent();
      if (exponent.isFree(n)) {
        return hasPositiveConstant(factor.base());
      }
      final IExpr[] line = line(exponent);
      return factor.base().isFree(n) && line != null
          && (line[1].isZero() || factor.base().isPositive() && line[1].isRealResult());
    }
    if (factor.isLog() || factor.isAST(S.Factorial, 2) || factor.isAST(S.HarmonicNumber, 2)) {
      return leadingTerm(factor.first()) != null && leadingTerm(factor.first())[1].isPositive();
    }
    final IExpr[] leading = leadingTerm(factor);
    return leading != null && leading[1].isPositive();
  }

  /**
   * Multiply the term by <code>factor^exponent</code>.
   *
   * @param exponent a real number, or an expression with a parameter
   * @return <code>false</code> if the growth of the factor isn't known
   */
  private boolean multiply(IExpr factor, IExpr exponent) {
    if (factor.isFree(n)) {
      if (exponent.isPositive()) {
        for (IExpr x : factor.isTimes() ? (IAST) factor : F.Times(factor)) {
          if (canVanish(x)) {
            parameter = engine.evaluate(F.Times(parameter, x));
          }
        }
      }
      return !factor.isZero() && !factor.isDirectedInfinity() && !factor.isIndeterminate();
    }
    if (factor.isTimes()) {
      return ((IAST) factor).forAll(x -> multiply(x, exponent));
    }
    if (factor.isPower()) {
      return multiplyPower(factor.base(), factor.exponent(), exponent);
    }
    if (factor.isAST(S.Factorial, 2) || factor.isAST(S.Gamma, 2)) {
      final IExpr[] line = line(factor.first());
      if (line != null && line[0].isInteger() && line[0].isNegative() && line[1].isInteger()) {
        // Gamma(-n) has a pole for every n, and 1/Gamma(-n) is 0
        if (exponent.isPositive()) {
          hasPoles = true;
        } else if (exponent.isNegative()) {
          terminates = true;
          return true;
        }
      }
    }
    if (factor.isAST(S.Factorial, 2)) {
      return multiplyGamma(F.Plus(factor.first(), F.C1), exponent);
    }
    if (factor.isAST(S.Gamma, 2)) {
      return multiplyGamma(factor.first(), exponent);
    }
    if (factor.isAST(S.Pochhammer, 3)) {
      IExpr x = factor.first();
      if (isNonPositiveInteger(x)) {
        return multiplyVanishing(factor.second(), exponent);
      }
      if (!x.isNumericFunction(true) && exponent.isPositive()) {
        pochhammer = x;
      }
      return multiplyGamma(F.Plus(x, factor.second()), exponent)
          && multiplyGamma(x, F.Negate(exponent));
    }
    if (factor.isAST(S.Binomial, 3)) {
      IExpr upper = factor.first();
      IExpr lower = factor.second();
      if (upper.isInteger() && !upper.isNegative()) {
        return multiplyVanishing(lower, exponent);
      }
      final IExpr[] line = line(lower);
      if (upper.isFree(n) && !upper.isNumericFunction(true) && exponent.isPositive()
          && line != null && line[0].isPositive()) {
        binomial = upper;
      }
      if (upper.isFree(n) && line != null && line[0].isOne() && line[1].isInteger()
          && exponent.isInteger()) {
        // Binomial(a,k) is (-1)^k*Pochhammer(-a,k)/k!
        ratio = engine.evaluate(F.Times(ratio, F.Power(F.CN1, exponent)));
        return multiplyGamma(F.Subtract(lower, upper), exponent)
            && multiplyGamma(F.Plus(lower, F.C1), F.Negate(exponent));
      }
      return multiplyGamma(F.Plus(upper, F.C1), exponent)
          && multiplyGamma(F.Plus(lower, F.C1), F.Negate(exponent))
          && multiplyGamma(F.Plus(F.Subtract(upper, lower), F.C1), F.Negate(exponent));
    }
    if (factor.isAST1() && isIdentityAtZero(factor.head()) && multiplySmall(factor.first(), exponent)) {
      return true;
    }
    if (exponent.isInteger() && exponent.isPositive() && isPeriodicCandidate(factor)) {
      final PeriodicFactor periodic =
          PeriodicFactor.of(exponent.isOne() ? factor : F.Power(factor, exponent), n, engine);
      if (periodic != null) {
        waves = waves == null ? periodic : waves.times(periodic);
        return waves != null;
      }
    }
    if (factor.isSin() || factor.isCos()) {
      if (exponent.isPositive()) {
        return multiplyOscillation((IAST) factor, exponent);
      }
    }
    if (multiplySmallDivisor(factor, exponent)) {
      return true;
    }
    if (factor.isLog() && multiplySmall(F.Subtract(factor.first(), F.C1), exponent)) {
      return true;
    }
    if (factor.isPlus()) {
      if (isEnclosed((IAST) factor)) {
        enclosed = true;
        rough = true;
        return exponent.isReal();
      }
      if (multiplyDistanceToLimit((IAST) factor, exponent)) {
        return true;
      }
    }
    if (factor.isLog() && factor.first().isLog()) {
      IExpr[] leading = leadingTerm(factor.first().first());
      if (leading == null || !leading[1].isPositive()) {
        return false;
      }
      logLogPower = add(logLogPower, exponent);
      return true;
    }
    if (factor.isLog() || factor.isAST(S.HarmonicNumber, 2)) {
      IExpr[] leading = leadingTerm(factor.first());
      if (leading == null || !leading[1].isPositive()) {
        return false;
      }
      logPower = add(logPower, exponent);
      return true;
    }
    // only the degree matters here, also with a parameter in the leading coefficient
    IExpr degree = degree(factor);
    if (degree.isNIL()) {
      return multiplySpecialFunction(factor, exponent) || multiplyLeadingTerm(factor, exponent);
    }
    if (exponent.isNegative() && leadingTerm(factor) == null) {
      parametricDivisors.add(factor);
    }
    power = add(power, F.Times(degree, exponent));
    return true;
  }

  /**
   * Is the sum a number <code>a</code> and multiples of circular functions of real numbers, whose
   * coefficients are together smaller than <code>Abs(a)</code>? Then the sum has the sign of
   * <code>a</code> and stays between two numbers other than 0.
   */
  private boolean isEnclosed(IAST sum) {
    IExpr distance = F.C0;
    for (IExpr term : sum) {
      if (term.isFree(n)) {
        if (!isRealNumber(term)) {
          return false;
        }
        distance = F.Plus(distance, term);
      }
    }
    distance = F.Abs(distance);
    for (IExpr term : sum) {
      if (term.isFree(n)) {
        continue;
      }
      for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
        final IExpr wave =
            factor.isPower() && factor.exponent().isInteger() && factor.exponent().isPositive()
                ? factor.base()
                : factor;
        if (factor.isFree(n) ? !isRealNumber(factor)
            : !wave.isSin() && !wave.isCos() || !isRealForLarge(wave.first())) {
          return false;
        }
      }
      distance = F.Subtract(distance,
          F.Abs(term.isTimes() ? ((IAST) term).select(x -> x.isFree(n)).oneIdentity1() : F.C1));
    }
    return engine.evalTrue(F.Greater(distance, F.C0));
  }

  /**
   * Multiply the term by a power of <code>c*f(x)-c</code> for a function <code>f</code> which tends
   * to 1: <code>Zeta(x)-1</code> behaves as <code>2^(-x)</code>, and <code>Tanh(x)-1</code> and
   * <code>Coth(x)-1</code> as multiples of <code>E^(-2*x)</code>.
   */
  private boolean multiplyDistanceToLimit(IAST sum, IExpr exponent) {
    if (!sum.isPlus2() || !sum.arg1().isFree(n) || !exponent.isReal()) {
      return false;
    }
    final IExpr f = engine.evaluate(F.Divide(sum.arg2(), F.Negate(sum.arg1())));
    if (!f.isAST1() || !f.isFunctionID(ID.Zeta, ID.Tanh, ID.Coth)) {
      return false;
    }
    final IExpr[] line = line(f.first());
    if (line == null || !line[0].isReal() || !line[0].isPositive() || !line[1].isRealResult()) {
      return false;
    }
    final IExpr slope = engine.evaluate(F.Times(F.CN1, line[0], exponent));
    return f.isFunctionID(ID.Zeta) ? multiplyGeometric(F.C2, slope, exponent)
        : multiplyGeometric(S.E, engine.evaluate(F.Times(F.C2, slope)), exponent);
  }

  /** Does the factor depend on <code>n</code> only through functions which may be periodic? */
  private boolean isPeriodicCandidate(IExpr factor) {
    return !factor.isFree(x -> x.isSin() || x.isCos() || x.isAST(S.Mod, 3)
        || x.isPower() && x.base().isFree(n) && !x.exponent().isFree(n), false);
  }

  /** Multiply the term by a power of <code>Sin(p)</code> or <code>Cos(p)</code>. */
  private boolean multiplyOscillation(IAST wave, IExpr exponent) {
    final IExpr argument = engine.evalQuiet(F.Expand(wave.arg1()));
    final IExpr[] line = argument.linear(n);
    if (line != null && !line[1].isNumericFunction(true)) {
      if (!exponent.isOne() || symbolicWave.isPresent() || !isRealNumber(line[0])) {
        return false;
      }
      symbolicWave = F.unaryAST1(wave.head(), argument);
      return true;
    }
    if (PeriodicFactor.isPeriodicPhase(argument, n, engine)) {
      // Sin(Pi*n^2) is 0 for every n, here the period is too long to know the values
      bounded = true;
      return true;
    }
    IExpr highest = F.NIL;
    for (IExpr term : argument.isPlus() ? (IAST) argument : F.Plus(argument)) {
      if (term.isFree(n)) {
        if (!isRealNumber(term)) {
          return false;
        }
        continue;
      }
      final IExpr degree = engine.evaluate(F.Divide(F.Times(n, F.D(term, n)), term));
      if (!degree.isReal() || !degree.isPositive()
          || !isRealNumber(engine.evaluate(F.Divide(term, F.Power(n, degree))))) {
        bounded = true;
        return isRealForLarge(argument);
      }
      if (highest.isNIL() || engine.evalTrue(F.Greater(degree, highest))) {
        highest = degree;
      }
    }
    if (highest.isNIL()) {
      return false;
    }
    if (exponent.isOne() && phase.isNIL() && !highest.isOne()) {
      phase = highest;
    } else {
      bounded = true;
    }
    return true;
  }

  /** Is <code>x</code> a real number for all large <code>n</code>, as <code>Log(n)^2/n</code>? */
  private boolean isRealForLarge(IExpr x) {
    if (x.isFree(n)) {
      return isRealNumber(x);
    }
    if (x.isPlus() || x.isTimes()) {
      return ((IAST) x).forAll(t -> isRealForLarge(t));
    }
    if (x.isPower()) {
      return x.exponent().isInteger() && isRealForLarge(x.base())
          || x.exponent().isReal() && (x.base().equals(n) || x.base().equals(F.Log(n)));
    }
    return x.equals(n) || x.isLog() && (x.first().equals(n) || x.first().equals(F.Log(n)));
  }

  private static boolean isRealNumber(IExpr x) {
    return x.isNumericFunction(true) && x.isRealResult();
  }

  /**
   * Multiply the term by a factor which is large if <code>q*n</code> is close to a multiple of
   * <code>Pi</code> or of <code>Pi/2</code>, for a rational number <code>q</code>.
   */
  private boolean multiplySmallDivisor(IExpr factor, IExpr exponent) {
    final IExpr f = factor.isAbs() ? factor.first() : factor;
    if (!f.isAST1() || !f.first().isTimes() && !f.first().equals(n) || !exponent.isReal()) {
      return false;
    }
    final IExpr[] line = f.first().linear(n);
    if (line == null || !line[0].isZero() || !line[1].isRational() || line[1].isZero()) {
      return false;
    }
    final boolean isReciprocal = f.isFunctionID(ID.Csc, ID.Sec);
    if (isReciprocal && exponent.isNegative()
        || !isReciprocal && f.isFunctionID(ID.Sin, ID.Cos) && exponent.isPositive()) {
      bounded = true;
      return true;
    }
    if (!isReciprocal && !f.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot)) {
      return false;
    }
    smallDivisor = add(smallDivisor, F.Abs(exponent));
    divisorAboveOne &= !f.isFunctionID(ID.Tan, ID.Cot) && (factor.isAbs()
        || exponent.isInteger() && engine.evaluate(F.EvenQ(exponent)).isTrue());
    return true;
  }

  /** Multiply the term by the power of a function whose asymptotic behaviour is known. */
  private boolean multiplySpecialFunction(IExpr factor, IExpr exponent) {
    if (!factor.isAST()) {
      return false;
    }
    final IAST f = (IAST) factor;
    final IExpr[] line = f.isEmpty() ? null : line(f.last());
    if (line == null || !line[0].isReal() || !line[0].isPositive() || !line[1].isRealResult()) {
      return false;
    }
    if (f.isAST1() && f.isFunctionID(ID.Floor, ID.Ceiling, ID.Round)) {
      rough = true;
      power = add(power, exponent);
      return true;
    }
    if (f.isAST(S.Prime, 2)) {
      if (!line[0].isInteger() || !line[1].isInteger()) {
        return false;
      }
      rough = true;
      power = add(power, exponent);
      logPower = add(logPower, exponent);
      return true;
    }
    if (f.isAST(S.Fibonacci, 2) || f.isAST(S.LucasL, 2)) {
      return exponent.isReal()
          && multiplyGeometric(S.GoldenRatio, engine.evaluate(F.Times(line[0], exponent)), exponent);
    }
    if (f.isAST1() && f.isFunctionID(ID.Sinh, ID.Cosh, ID.Sech, ID.Csch)) {
      final IExpr x = f.isFunctionID(ID.Sinh, ID.Cosh) ? exponent : engine.evaluate(F.Negate(exponent));
      return exponent.isReal()
          && multiplyGeometric(S.E, engine.evaluate(F.Times(line[0], x)), x);
    }
    if (f.isAST(S.CatalanNumber, 2)) {
      power = add(power, F.Times(F.QQ(-3, 2), exponent));
      return exponent.isReal()
          && multiplyGeometric(F.C4, engine.evaluate(F.Times(line[0], exponent)), exponent);
    }
    if (f.isAST(S.PolyGamma, 2) || f.isAST(S.PolyGamma, 3) && f.arg1().isZero()) {
      logPower = add(logPower, exponent);
      return true;
    }
    if (f.isAST(S.PolyGamma, 3) && f.arg1().isInteger() && f.arg1().isPositive()) {
      power = add(power, F.Times(F.Negate(f.arg1()), exponent));
      return true;
    }
    // these tend to a number other than 0
    return f.isAST(S.Zeta, 2) || f.isAST(S.ArcTan, 2) || f.isAST(S.Tanh, 2) || f.isAST(S.Coth, 2)
        || f.isAST(S.Erf, 2);
  }

  /**
   * Multiply the term by a power of <code>c*n^s</code>, the leading term of the factor for
   * <code>n -&gt; Infinity</code>: <code>1-Cos(1/n)</code> behaves as <code>1/(2*n^2)</code>.
   */
  private boolean multiplyLeadingTerm(IExpr factor, IExpr exponent) {
    if (!isSmooth(factor)) {
      return false;
    }
    final Lead lead = TimeLimits.call(engine, () -> {
      final ISymbol t = F.Dummy("t");
      final Lead term =
          LeadTerm.leadTerm(engine.evaluate(F.subst(factor, n, F.Power(t, F.CN1))), t, engine);
      return term == null || !term.exponent().isReal() || !term.coefficient().isFree(t)
          || term.coefficientHasLogx() || !term.coefficient().isNumericFunction(true)
          || term.coefficient().isZero() ? null : term;
    }, LEADING_TERM_MILLIS, () -> null);
    if (lead == null) {
      return false;
    }
    power = add(power, F.Times(F.CN1, lead.exponent(), exponent));
    return true;
  }

  /** The time to find the leading term of a factor. */
  private static final long LEADING_TERM_MILLIS = 1000L;

  /** Is the factor made of elementary functions which don't oscillate or jump at Infinity? */
  private boolean isSmooth(IExpr f) {
    if (f.isFree(n) || f.equals(n)) {
      return f.isFree(n) ? f.isNumericFunction(true) : true;
    }
    if (f.isPower()) {
      return f.exponent().isReal() && isSmooth(f.base());
    }
    if (f.isPlus() || f.isTimes()) {
      return ((IAST) f).forAll(x -> isSmooth(x));
    }
    if (!f.isAST1()) {
      return false;
    }
    final IExpr x = f.first();
    if (f.isLog() || f.isFunctionID(ID.ArcTan, ID.ArcCot, ID.Tanh, ID.Coth, ID.ArcSinh)) {
      return isSmooth(x);
    }
    if (f.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Sec, ID.Sinh, ID.Cosh, ID.ArcSin, ID.ArcTanh)) {
      final SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
      return growth.multiply(engine.evalQuiet(F.Together(x)), F.C1) && growth.vanishes();
    }
    return false;
  }

  private static boolean isNonPositiveInteger(IExpr x) {
    return x.isInteger() && !x.isPositive();
  }

  /**
   * Multiply the term by the power of a factor which is 0 as soon as <code>index</code> is large.
   */
  private boolean multiplyVanishing(IExpr index, IExpr exponent) {
    IExpr[] line = line(index);
    terminates = true;
    return exponent.isPositive() && line != null && line[0].isReal() && line[0].isPositive();
  }

  /** Is <code>f(x)/x</code> 1 in the limit for <code>x -&gt; 0</code>? */
  private static boolean isIdentityAtZero(IExpr f) {
    return f == S.Sin || f == S.Tan || f == S.ArcSin || f == S.ArcTan || f == S.Sinh
        || f == S.Tanh || f == S.ArcSinh || f == S.ArcTanh;
  }

  /**
   * Multiply the term by <code>x^exponent</code> if <code>x</code> tends to 0, otherwise return
   * <code>false</code> and leave the term as it is.
   */
  private boolean multiplySmall(IExpr x, IExpr exponent) {
    IExpr together = engine.evalQuiet(F.Together(x));
    SeriesTermGrowth growth = new SeriesTermGrowth(n, engine);
    return !together.isFree(n) && growth.multiply(together, F.C1) && growth.vanishes()
        && multiply(together, exponent);
  }

  /** Is it known that the term tends to 0? */
  private boolean vanishes() {
    if (bounded || waves != null || symbolicWave.isPresent() || phase.isPresent()
        || !smallDivisor.isZero() || !exponentials.isEmpty() || terminates || ratioBase.isPresent()
        || !factorialRate.isReal() || !ratioLogarithm.isZero() || symbolicExponential != null) {
      return false;
    }
    if (!power.isReal() || !logPower.isReal() || !logLogPower.isReal()) {
      // Sin(1/n^p) for p>0
      return factorialRate.isZero() && compareToOne(engine.evaluate(F.Abs(ratio))) == 0
          && isAssumed(tendsToZero().orElse(S.False));
    }
    if (!factorialRate.isZero()) {
      return factorialRate.isNegative();
    }
    int size = compareToOne(engine.evaluate(F.Abs(ratio)));
    return size == 0 ? tendsToZero().isTrue() : size == -1;
  }

  /** Is it known that the term doesn't tend to 0, whatever its oscillating factors are? */
  private boolean isAwayFromZero() {
    if (bounded || !smallDivisor.isZero() || !exponentials.isEmpty() || terminates
        || ratioBase.isPresent() || !factorialRate.isZero() || !ratioLogarithm.isZero()
        || symbolicExponential != null) {
      return false;
    }
    final int size = compareToOne(engine.evaluate(F.Abs(ratio)));
    return size == 1 || size == 0 && tendsToZero().isFalse();
  }

  /** Multiply the term by <code>(base^x)^exponent</code>. */
  private boolean multiplyPower(IExpr base, IExpr x, IExpr exponent) {
    if (x.isFree(n)) {
      return multiply(base, engine.evaluate(F.Times(x, exponent)));
    }
    IExpr[] line = line(x);
    if (!exponent.isReal()) {
      if (line == null || !base.isPositive() || !line[0].isReal()) {
        return false;
      }
      ratioLogarithm = add(ratioLogarithm, F.Times(line[0], exponent, F.Log(base)));
      return true;
    }
    if (line == null) {
      return multiplyExponential(base, x, exponent);
    }
    IExpr slope = engine.evaluate(F.Times(line[0], exponent));
    if (base.isFree(n)) {
      if (base.isTimes() && exponent.isInteger() && line[0].isInteger()) {
        return ((IAST) base).forAll(b -> multiplyGeometric(b, slope, exponent));
      }
      return multiplyGeometric(base, slope, exponent);
    }
    if (!base.isPolynomial(F.list(n))) {
      // (p/q)^x = p^x*q^(-x) for polynomials which are positive for large n
      IExpr together = engine.evalQuiet(F.Together(base));
      IExpr numerator = engine.evaluate(F.Numerator(together));
      IExpr denominator = engine.evaluate(F.Denominator(together));
      return isPositiveQuotient(numerator, denominator) && multiplyPower(numerator, x, exponent)
          && multiplyPower(denominator, engine.evaluate(F.Negate(x)), exponent);
    }
    // (c*n^d + ...)^(a*n+b)
    IExpr[] leading = leadingTerm(base);
    if (leading == null || !leading[1].isPositive() || !line[0].isNumericFunction(true)) {
      return false;
    }
    factorialRate = add(factorialRate, F.Times(leading[0], slope));
    ratio = engine.evaluate(F.Times(ratio, F.Power(leading[1], slope)));
    power = add(power, F.Times(leading[0], line[1], exponent));
    return true;
  }

  /**
   * Multiply the term by <code>(base^x)^exponent</code> for a sum <code>x</code> of terms
   * <code>c*n^e</code>, <code>c*Log(n)</code> and <code>c*n*Log(n)</code>.
   */
  private boolean multiplyExponential(IExpr base, IExpr x, IExpr exponent) {
    if (base.isZero() || !(base.isPositive() || exponent.isInteger())) {
      return false;
    }
    if (!base.isFree(n)) {
      // (1+1/n)^(-n^2) is E^(-n+1/2-1/(3*n)+...)
      final IExpr expansion = exponentAtInfinity(base, x);
      return expansion.isPresent() && multiplyPower(S.E, expansion, exponent);
    }
    final IExpr sum = engine.evalQuiet(F.Expand(x));
    for (IExpr term : sum.isPlus() ? (IAST) sum : F.Plus(sum)) {
      if (term.isFree(n)) {
        continue;
      }
      final IExpr logarithm = F.Log(n);
      final boolean isLogarithmic = !term.isFree(logarithm);
      final IExpr monomial = isLogarithmic ? engine.evaluate(F.Divide(term, logarithm)) : term;
      final IExpr degree = engine.evaluate(F.Divide(F.Times(n, F.D(monomial, n)), monomial));
      if (!degree.isReal()) {
        return !isLogarithmic && multiplySymbolicExponential(degree, base, monomial, exponent);
      }
      final IExpr coefficient =
          engine.evaluate(F.Times(F.Divide(monomial, F.Power(n, degree)), exponent));
      if (!coefficient.isFree(n)) {
        return false;
      }
      if (isLogarithmic) {
        final IExpr rate = engine.evaluate(F.Times(coefficient, F.Log(base)));
        if (degree.isZero()) {
          power = add(power, rate);
        } else if (degree.isOne()) {
          factorialRate = add(factorialRate, rate);
        } else if (degree.isPositive()) {
          return false;
        }
      } else if (degree.isOne()) {
        if (!multiplyGeometric(base, coefficient, exponent)) {
          return false;
        }
      } else if (degree.isPositive() && !addExponential(degree, base, coefficient)) {
        return false;
      }
    }
    return true;
  }

  /** Multiply the term by <code>base^(c*n^p)</code> with a parameter in <code>p</code>. */
  private boolean multiplySymbolicExponential(IExpr p, IExpr base, IExpr monomial,
      IExpr exponent) {
    final IExpr c = engine.evaluate(
        F.Times(F.Divide(monomial, F.Power(n, p)), F.Log(base), exponent));
    if (symbolicExponential != null || !p.isFree(n) || !isRealNumber(c)) {
      return false;
    }
    symbolicExponential = new IExpr[] {p, c};
    return true;
  }

  /**
   * The condition with the factor <code>E^(c*n^p)</code>, which tends to a number other than 0 for
   * <code>p&lt;=0</code>. The values of <code>E^(-n^p)</code> are unbounded for a number
   * <code>p</code> with a positive real part which isn't real.
   */
  private @AllowNIL IExpr symbolicExponential() {
    final IExpr[] entry = symbolicExponential;
    if (!isPlain() || !factorialRate.isZero() || !exponentials.isEmpty() || ratioBase.isPresent()
        || !ratio.isOne()) {
      return F.NIL;
    }
    symbolicExponential = null;
    final boolean diverges = decide().isFalse();
    symbolicExponential = entry;
    return !diverges ? F.NIL
        : entry[1].isNegativeResult() ? engine.evaluate(F.Greater(entry[0], F.C0)) : S.False;
  }

  /** Multiply the term by <code>base^(c*n^e)</code>. */
  private boolean addExponential(IExpr e, IExpr base, IExpr c) {
    final boolean isNumber = base.isNumericFunction(true) && c.isNumericFunction(true);
    if (!isNumber && !base.isPositive() && !c.isReal()) {
      return false;
    }
    final IExpr[] entry = isNumber ? new IExpr[] {e, S.E, engine.evaluate(F.Times(c, F.Log(base)))}
        : new IExpr[] {e, base, c};
    for (int i = 0; i < exponentials.size(); i++) {
      final IExpr[] old = exponentials.get(i);
      if (old[0].equals(e)) {
        if (!old[1].equals(entry[1])) {
          return false;
        }
        final IExpr sum = add(old[2], entry[2]);
        if (sum.isZero()) {
          exponentials.remove(i);
        } else {
          exponentials.set(i, new IExpr[] {e, old[1], sum});
        }
        return true;
      }
      if (engine.evalTrue(F.Greater(e, old[0]))) {
        exponentials.add(i, entry);
        return true;
      }
    }
    exponentials.add(entry);
    return true;
  }

  /**
   * The terms of <code>x*Log(base)</code> which don't tend to 0 for a quotient <code>base</code> of
   * polynomials with a positive limit and a polynomial <code>x</code>.
   */
  private @AllowNIL IExpr exponentAtInfinity(IExpr base, IExpr x) {
    final IExpr together = engine.evalQuiet(F.Together(base));
    final IExpr[] upper = leadingTerm(engine.evaluate(F.Numerator(together)));
    final IExpr[] lower = leadingTerm(engine.evaluate(F.Denominator(together)));
    final int degree = degree(x).orElse(F.C0).toIntDefault();
    if (upper == null || lower == null || !upper[0].equals(lower[0]) || !upper[1].isPositive()
        || !lower[1].isPositive() || degree < 1 || degree > MAX_EXPANSION) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("t");
    final IExpr logarithm = TimeLimits.evaluateOrNil(F.Normal(F.Series(
        F.Log(engine.evaluate(F.Together(F.subst(together, n, F.Power(t, F.CN1))))),
        F.list(t, F.C0, F.ZZ(degree)))), LEADING_TERM_MILLIS);
    if (logarithm.isNIL() || !logarithm.isFreeAST(S.Series)) {
      return F.NIL;
    }
    return engine.evaluate(F.Expand(F.Times(x, F.subst(logarithm, t, F.Power(n, F.CN1)))));
  }

  /** The highest degree of an exponent in {@link #exponentAtInfinity(IExpr, IExpr)}. */
  private static final int MAX_EXPANSION = 8;

  /** Are both polynomials, at least one of them not constant, positive for large <code>n</code>? */
  private boolean isPositiveQuotient(IExpr numerator, IExpr denominator) {
    if (denominator.isFree(n)) {
      return false;
    }
    IExpr[] lower = leadingTerm(denominator);
    if (lower == null || !lower[1].isPositive()) {
      return false;
    }
    if (numerator.isFree(n)) {
      return numerator.isPositive();
    }
    IExpr[] upper = leadingTerm(numerator);
    return upper != null && upper[1].isPositive();
  }

  /** Multiply the term by <code>base^(slope*n)</code>. */
  private boolean multiplyGeometric(IExpr base, IExpr slope, IExpr exponent) {
    if (base.isZero() || !(base.isPositive() || exponent.isInteger())) {
      // (b^n)^(1/2) is only the power (b^(1/2))^n of a positive b
      return false;
    }
    if (base.isNumericFunction(true)) {
      if (!slope.isNumericFunction(true)) {
        return base.isPositive() && multiplyRatioBase(engine.evaluate(F.Power(base, slope)), F.C1);
      }
      ratio = engine.evaluate(F.Times(ratio, F.Power(base, slope)));
      return true;
    }
    return slope.isReal() && multiplyRatioBase(base, slope);
  }

  /** Multiply the term by <code>base^(slope*n)</code> for a <code>base</code> with a parameter. */
  private boolean multiplyRatioBase(IExpr base, IExpr slope) {
    if (ratioBase.isPresent() && !ratioBase.equals(base)) {
      if (!ratioPower.isInteger() || !slope.isInteger()) {
        return false;
      }
      if (slope.equals(ratioPower)) {
        ratioBase = engine.evaluate(F.Times(ratioBase, base));
      } else {
        // a^n/z^n is (a/z)^n
        ratioBase = engine
            .evaluate(F.Times(F.Power(ratioBase, ratioPower), F.Power(base, slope)));
        ratioPower = F.C1;
      }
      return true;
    }
    ratioBase = base;
    ratioPower = add(ratioPower, slope);
    return true;
  }

  /**
   * Multiply the term by <code>Gamma(x)^exponent</code>: <code>Gamma(a*n+b)</code> grows as
   * <code>n^(a*n) * (a/E)^(a*n) * n^(b-1/2)</code>.
   */
  private boolean multiplyGamma(IExpr argument, IExpr exponent) {
    IExpr x = engine.evaluate(argument);
    if (x.isFree(n)) {
      return !isNonPositiveInteger(x);
    }
    IExpr[] line = line(x);
    if (line == null || !line[0].isReal() || !line[0].isPositive() || !exponent.isFree(n)) {
      return false;
    }
    IExpr slope = engine.evaluate(F.Times(line[0], exponent));
    factorialRate = add(factorialRate, slope);
    if (slope.isReal()) {
      ratio = engine
          .evaluate(F.Times(ratio, F.Power(line[0], slope), F.Exp(F.Negate(slope))));
    } else {
      ratioLogarithm = add(ratioLogarithm, F.Times(slope, F.Subtract(F.Log(line[0]), F.C1)));
    }
    power = add(power, F.Times(F.Subtract(line[1], F.C1D2), exponent));
    return true;
  }

  /** The numbers <code>{a, b}</code> of <code>x = a*n+b</code>, or <code>null</code>. */
  private IExpr[] line(IExpr x) {
    IExpr slope = engine.evalQuiet(F.D(x, n));
    if (!slope.isFree(n) || slope.isZero()) {
      return null;
    }
    IExpr constant = engine.evalQuiet(F.Expand(F.Subtract(x, F.Times(slope, n))));
    return constant.isFree(n) ? new IExpr[] {slope, constant} : null;
  }

  /**
   * The degree of a polynomial in <code>n</code> which isn't constant, otherwise {@link F#NIL}. A
   * leading coefficient with a parameter is assumed not to be 0.
   */
  private @AllowNIL IExpr degree(IExpr polynomial) {
    if (!polynomial.isPolynomial(F.list(n))) {
      return F.NIL;
    }
    IExpr degree = engine.evalQuiet(F.Exponent(polynomial, n));
    if (!degree.isInteger() || !degree.isPositive()) {
      return F.NIL;
    }
    IExpr coefficient = engine.evalQuiet(F.Together(F.Coefficient(polynomial, n, degree)));
    return coefficient.isZero() ? F.NIL : degree;
  }

  /**
   * The degree and the leading coefficient of a polynomial in <code>n</code> which isn't constant
   * and has a number for its leading coefficient, otherwise <code>null</code>.
   */
  private IExpr[] leadingTerm(IExpr polynomial) {
    IExpr degree = degree(polynomial);
    if (degree.isNIL()) {
      return null;
    }
    IExpr coefficient = engine.evalQuiet(F.Coefficient(polynomial, n, degree));
    return coefficient.isNumericFunction(true) && !coefficient.isZero()
        ? new IExpr[] {degree, coefficient}
        : null;
  }

  private IExpr add(IExpr x, IExpr y) {
    return engine.evaluate(F.Expand(F.Plus(x, y)));
  }

  private @AllowNIL IExpr decide() {
    if (terminates && hasPoles) {
      // 0*ComplexInfinity
      return F.NIL;
    }
    if (terminates || waves != null && waves.kind() == PeriodicFactor.VANISHES) {
      return S.True;
    }
    if (symbolicExponential != null) {
      return symbolicExponential();
    }
    if (!ratioLogarithm.isZero()
        && !engine.evalQuiet(F.PowerExpand(ratioLogarithm)).isZero()) {
      return F.NIL;
    }
    final int rate = compareRealPart(factorialRate, F.C0);
    if (rate == UNDECIDED) {
      return F.NIL;
    }
    final boolean parametric = ratioBase.isPresent() && !ratioPower.isZero();
    if (rate != 0) {
      if (rate < 0) {
        return S.True;
      }
      if (parametric) {
        // the series converges at its centre only
        return ratioPower.isPositive() ? compareBase(S.Equal, F.C0) : F.NIL;
      }
      return isPlain() ? diverges() : F.NIL;
    }
    // n^(I*k*n) turns faster and faster
    final IExpr converges = beforeGeometric(0, factorialRate.isZero() ? phase : F.C1);
    return converges.isFalse() ? diverges() : converges;
  }

  /** Is there no factor which may be small or large for some <code>n</code>? */
  private boolean isPlain() {
    return !bounded && waves == null && symbolicWave.isNIL() && phase.isNIL()
        && smallDivisor.isZero();
  }

  /** A divergent series converges only if its constant factor is 0. */
  private IExpr diverges() {
    return parameter.isOne() ? S.False : engine.evaluate(F.Equal(parameter, F.C0));
  }

  /**
   * The condition from the factors <code>E^(c*n^e)</code> with <code>e&gt;1</code> on, beginning
   * with the one at the <code>index</code>.
   *
   * @param turning the highest exponent of <code>n</code> in the phase of the terms, or NIL
   */
  private @AllowNIL IExpr beforeGeometric(int index, IExpr turning) {
    if (index < exponentials.size() && isAboveOne(exponentials.get(index)[0])) {
      return exponential(index, turning, x -> beforeGeometric(index + 1, x));
    }
    return geometric(index, turning);
  }

  /** The condition from the factors <code>E^(c*n^e)</code> with <code>e&lt;1</code> on. */
  private @AllowNIL IExpr afterGeometric(int index, IExpr turning, boolean isTurning) {
    if (index < exponentials.size()) {
      return exponential(index, turning, x -> afterGeometric(index + 1, x, isTurning));
    }
    return algebraic(turning, isTurning);
  }

  private @AllowNIL IExpr exponential(int index, IExpr turning, UnaryOperator<IExpr> next) {
    final IExpr[] entry = exponentials.get(index);
    final IExpr highest =
        turning.isNIL() || engine.evalTrue(F.Greater(entry[0], turning)) ? entry[0] : turning;
    if (entry[1].isNumericFunction(true) && entry[2].isNumericFunction(true)) {
      final int sign = compareRealPart(entry[2], F.C0);
      if (sign == 0 && phase.isPresent() && entry[0].equals(phase)) {
        // the product of Sin(Sqrt(n)) and E^(I*Sqrt(n)) has a part without a phase
        return F.NIL;
      }
      return sign == UNDECIDED ? F.NIL
          : sign < 0 ? S.True : sign == 0 ? next.apply(highest) : isPlain() ? S.False : F.NIL;
    }
    if (!isPlain()) {
      return F.NIL;
    }
    final IExpr size = entry[1].isNumericFunction(true)
        ? engine.evaluate(F.Times(entry[2], F.Log(entry[1])))
        : F.NIL;
    final IExpr small = size.isPresent() ? realPart(S.Less, size, F.C0) : absoluteValue(S.Less, entry);
    final IExpr constant = next.apply(turning);
    final IExpr turns = next.apply(highest);
    if (constant.isPresent() && size.isPresent() && !size.isNumericFunction(true)
        && !constant.isTrue() && isAssumed(F.Element(size, S.Reals))) {
      // E^(-c*n^2) has no phase for a real c
      return constant.isFalse() ? small
          : engine.evaluate(F.Or(small, F.And(F.Equal(size, F.C0), constant)));
    }
    if (constant.isNIL() || turns.isNIL()) {
      return F.NIL;
    }
    if (constant.isFalse() && turns.isFalse()) {
      return small;
    }
    if (constant.isTrue() && turns.isTrue()) {
      return size.isPresent() ? realPart(S.LessEqual, size, F.C0)
          : absoluteValue(S.LessEqual, entry);
    }
    final IExpr unit = size.isPresent() ? realPart(S.Equal, size, F.C0) : absoluteValue(S.Equal, entry);
    final IExpr isOne = size.isPresent()
        ? F.Equal(isNegated(size) ? engine.evaluate(F.Expand(F.Negate(size))) : size, F.C0)
        : F.Equal(entry[1], F.C1);
    return engine.evaluate(F.Or(small, F.And(isOne, constant), F.And(unit, F.Not(isOne), turns)));
  }

  /** <code>relation(Abs(base^c), 1)</code> for a real number <code>c</code>. */
  private IExpr absoluteValue(ISymbol relation, IExpr[] entry) {
    final IExpr size = F.Abs(entry[1]);
    return engine.evaluate(entry[2].isPositive() ? F.binaryAST2(relation, size, F.C1)
        : F.binaryAST2(relation, F.C1, size));
  }

  /** The condition from the factor <code>r^n</code> on. */
  private @AllowNIL IExpr geometric(int index, IExpr turning) {
    if (ratioBase.isPresent() && !ratioPower.isZero()) {
      return bounded || symbolicWave.isPresent() || !smallDivisor.isZero() ? F.NIL
          : radiusOfConvergence(index, turning);
    }
    final IExpr modulus = engine.evaluate(F.Abs(ratio));
    final int size = compareToOne(modulus);
    if (size == UNDECIDED) {
      return F.NIL;
    }
    if (symbolicWave.isPresent()) {
      return symbolicFrequency(index, turning, modulus, size);
    }
    if (size < 0) {
      return S.True;
    }
    if (size > 0) {
      return bounded || phase.isPresent() || !smallDivisor.isZero() ? F.NIL : S.False;
    }
    final IExpr direction = engine.evaluate(F.Simplify(ratio));
    if (waves == null) {
      return afterGeometric(index, turning, !direction.isOne());
    }
    switch ((direction.isOne() ? waves : waves.times(direction)).kind()) {
      case PeriodicFactor.VANISHES:
        return S.True;
      case PeriodicFactor.BOUNDED_SUMS:
        return afterGeometric(index, turning, true);
      case PeriodicFactor.HAS_MEAN:
        return afterGeometric(index, turning, false);
      default:
        return F.NIL;
    }
  }

  /**
   * The condition for a factor <code>Sin(x*n+b)</code> or <code>Cos(x*n+b)</code> with a parameter
   * in <code>x</code>: it is bounded for real numbers <code>x</code> only, and all its values are the
   * same if <code>x</code> is a multiple of <code>2*Pi</code>.
   */
  private @AllowNIL IExpr symbolicFrequency(int index, IExpr turning, IExpr modulus, int size) {
    if (waves != null || bounded || phase.isPresent() || !smallDivisor.isZero()
        || !exponentials.isEmpty() || !turning.isNIL()) {
      return F.NIL;
    }
    final IExpr[] line = symbolicWave.first().linear(n);
    final IExpr x = line[1];
    if (size < 0) {
      return tendsToZero().isFalse()
          ? engine.evaluate(F.Less(F.Abs(F.Im(x)), F.Negate(F.Log(modulus))))
          : F.NIL;
    }
    final IExpr direction = engine.evaluate(F.Simplify(ratio));
    if (size > 0 || !direction.isOne() && !direction.isMinusOne()) {
      return F.NIL;
    }
    final IExpr isReal = F.Equal(F.Im(x), F.C0);
    final IExpr oscillating = afterGeometric(index, turning, true);
    final IExpr constant = afterGeometric(index, turning, false);
    if (oscillating.isNIL() || constant.isNIL()) {
      return F.NIL;
    }
    if (constant.isTrue()) {
      return engine.evaluate(isReal);
    }
    // the value where all terms have the same sign
    final IExpr atMultiple = engine.evaluate(F.unaryAST1(symbolicWave.head(), line[0]));
    if (atMultiple.isZero()) {
      return engine.evaluate(oscillating.isTrue() ? isReal
          : F.Or(F.Element(F.Divide(x, S.Pi), S.Integers), F.And(isReal, oscillating)));
    }
    if (!line[0].isZero() && !oscillating.isTrue()) {
      // Sin(x*n+Pi/3) may be 0 for all n if x is a multiple of Pi/3
      return F.NIL;
    }
    final IExpr turn = engine.evaluate(F.Divide(x, F.C2Pi));
    final IExpr isMultiple =
        F.Element(direction.isOne() ? turn : F.Plus(F.C1D2, turn), S.Integers);
    return engine.evaluate(F.Or(F.And(isReal, F.Not(isMultiple), oscillating),
        F.And(isMultiple, constant)));
  }

  /** The condition on the parameter <code>x</code> of a power series, with its boundary. */
  private @AllowNIL IExpr radiusOfConvergence(int index, IExpr turning) {
    IExpr size = engine.evaluate(F.Simplify(F.Abs(ratio)));
    if (!size.isPositive()) {
      return F.NIL;
    }
    if (isPlain() && turning.isNIL() && exponentials.isEmpty() && !power.isReal() && ratio.isOne()
        && ratioPower.isOne() && logPower.isZero() && logLogPower.isZero()) {
      return symbolicPowerOnCircle();
    }
    final IExpr inside = afterGeometric(index, turning, true);
    final IExpr atOne = afterGeometric(index, turning, false);
    if (inside.isNIL() || atOne.isNIL()) {
      return F.NIL;
    }
    IExpr radius = engine.evaluate(F.Power(size, F.Divide(F.CN1, ratioPower)));
    IExpr distance = F.Abs(ratioBase);
    final boolean outside = ratioPower.isNegative();
    final IExpr open = outside ? F.Greater(distance, radius) : F.Less(distance, radius);
    if (inside.isFalse() && atOne.isFalse()) {
      return engine.evaluate(open);
    }
    IExpr closed = outside ? F.GreaterEqual(distance, radius) : F.LessEqual(distance, radius);
    if (inside.isTrue() && atOne.isTrue()) {
      return engine.evaluate(closed);
    }
    if (waves != null) {
      // there are several points where the terms have the same direction
      return F.NIL;
    }
    // all terms have the same direction where r is 1
    IExpr excluded;
    IExpr inverse = engine.evaluate(F.Simplify(F.Power(ratio, F.CN1)));
    if (ratioPower.isMinusOne()) {
      excluded = compareBase(S.Unequal, ratio);
    } else {
      excluded = ratioPower.isOne() ? compareBase(S.Unequal, inverse)
          : F.Unequal(F.Power(ratioBase, ratioPower), inverse);
    }
    if (inside.isTrue() && atOne.isFalse()) {
      return engine.evaluate(F.And(closed, excluded));
    }
    return engine.evaluate(F.Or(open, F.And(F.Equal(distance, radius), excluded, inside),
        F.And(F.Not(excluded), atOne)));
  }

  /**
   * The condition for <code>n^s*x^n</code>: on the circle <code>Abs(x)==1</code> the series
   * converges for <code>Re(s)&lt;0</code>, and for <code>Re(s)&lt;-1</code> at <code>x==1</code>.
   */
  private IExpr symbolicPowerOnCircle() {
    IExpr distance = F.Abs(ratioBase);
    return engine.evaluate(F.Or(F.Less(distance, F.C1), F.And(F.Equal(distance, F.C1),
        F.Less(F.Plus(F.Boole(F.Equal(ratioBase, F.C1)), F.Re(power)), F.C0))));
  }

  /** <code>relation(ratioBase, value)</code>, solved for the variable of <code>x+number</code>. */
  private IExpr compareBase(ISymbol relation, IExpr value) {
    if (ratioBase.isPlus2()) {
      IExpr shift = ratioBase.first();
      IExpr rest = ratioBase.second();
      if (shift.isNumericFunction(true) && rest.isSymbol()) {
        return engine.evaluate(F.binaryAST2(relation, rest, F.Subtract(value, shift)));
      }
    }
    return engine.evaluate(F.binaryAST2(relation, ratioBase, value));
  }

  /**
   * An upper bound for the irrationality measure of <code>Pi</code> (Zeilberger and Zudilin 2020):
   * <code>1/Abs(Sin(q*n))</code> is smaller than <code>n^(mu-1)</code> for large <code>n</code>.
   */
  private static final IExpr IRRATIONALITY_MEASURE_OF_PI = F.QQ(7103205334138L, 1000000000000L);

  /**
   * The condition from <code>n^s</code> on, if all the factors before it have the absolute value 1.
   *
   * @param turning the highest exponent of <code>n</code> in the phase of the terms, or NIL
   * @param isTurning do the terms have a direction <code>E^(I*t*n)</code>, too?
   */
  private @AllowNIL IExpr algebraic(IExpr turning, boolean isTurning) {
    if (!smallDivisor.isZero()) {
      final IExpr bound = F.Plus(F.C1,
          F.Times(smallDivisor, F.Subtract(IRRATIONALITY_MEASURE_OF_PI, F.C1)), power);
      if (power.isRealResult() && engine.evalTrue(F.Less(bound, F.C0))) {
        return S.True;
      }
      final boolean isAbove = divisorAboveOne && isPlainBut(smallDivisor) && turning.isNIL();
      return isAbove && (isTurning ? tendsToZero() : convergesAbsolutely()).isFalse() ? S.False
          : F.NIL;
    }
    if (enclosed && !isReal(power)) {
      // the mean of the product with n^(I*t) isn't known
      return power.isNumericFunction(true) && compareRealPart(power, F.CN1) == -1 ? S.True : F.NIL;
    }
    if (bounded || enclosed && waves != null || rough && (isTurning || turning.isPresent())) {
      return convergesAbsolutely().isTrue() ? S.True : F.NIL;
    }
    if (turning.isPresent() && !engine.evalTrue(F.Less(turning, F.C1))) {
      return fastPhase(turning, isTurning);
    }
    if (isTurning) {
      return tendsToZero();
    }
    return turning.isPresent()
        ? below(power, engine.evaluate(F.Subtract(turning, F.C1)), () -> logarithmTendsToZero())
        : convergesAbsolutely();
  }

  private boolean isPlainBut(IExpr divisor) {
    return !divisor.isZero() && !bounded && waves == null && symbolicWave.isNIL() && phase.isNIL();
  }

  /**
   * The estimates of van der Corput for the sums of <code>E^(I*c*n^e)</code>: they grow at most as
   * <code>n^(e/2)</code> for <code>1&lt;e&lt;2</code>, as <code>n^((e+3)/6)</code> for
   * <code>2&lt;e&lt;3</code>, and as <code>Sqrt(n)</code> for the phase <code>c*n*Log(n)</code>.
   */
  private @AllowNIL IExpr fastPhase(IExpr e, boolean isTurning) {
    if (convergesAbsolutely().isTrue()) {
      return S.True;
    }
    if (waves != null) {
      return F.NIL;
    }
    if (tendsToZero().isFalse()) {
      return S.False;
    }
    if (engine.evalTrue(F.Less(e, F.C2)) && phase.isNIL()
        && below(engine.evaluate(F.Plus(power, F.C1, F.Times(F.CN1D2, e))), F.C0,
            () -> logarithmTendsToZero()).isFalse()) {
      // the terms around a point where the phase is stationary have nearly the same direction,
      // these n^(1-e/2) terms have a sum which doesn't tend to 0
      return S.False;
    }
    IExpr bound = F.NIL;
    if (e.isOne()) {
      bound = F.C1D2;
    } else if (engine.evalTrue(F.Less(e, F.C2))) {
      bound = F.Times(F.C1D2, e);
    } else if (!e.isInteger() && engine.evalTrue(F.Less(e, F.C3))) {
      bound = F.Times(F.QQ(1, 6), F.Plus(e, F.C3));
    }
    return bound.isPresent() && power.isRealResult()
        && engine.evalTrue(F.Less(F.Plus(power, bound), F.C0)) ? S.True : F.NIL;
  }

  /** Does <code>n^s*Log(n)^l*Log(Log(n))^m</code> tend to 0? */
  private @AllowNIL IExpr tendsToZero() {
    return below(power, F.C0, () -> logarithmTendsToZero());
  }

  private @AllowNIL IExpr logarithmTendsToZero() {
    return below(logPower, F.C0, () -> below(logLogPower, F.C0, () -> S.False));
  }

  /** Does the series of <code>n^s*Log(n)^l*Log(Log(n))^m</code> converge? */
  private @AllowNIL IExpr convergesAbsolutely() {
    return critical(power, () -> logarithmTendsToZero(),
        () -> critical(logPower, () -> below(logLogPower, F.C0, () -> S.False),
            () -> below(logLogPower, F.CN1, () -> S.False)));
  }

  /**
   * The condition for the convergence of the integral of <code>x^s*g(x)</code>:
   * <code>Re(s)&lt;-1</code>, or for <code>Re(s)==-1</code> that <code>g</code> tends to 0 if
   * <code>s</code> isn't real, and that the integral of <code>g(x)/x</code> converges if
   * <code>s==-1</code>.
   */
  private @AllowNIL IExpr critical(IExpr s, Supplier<IExpr> vanishes, Supplier<IExpr> converges) {
    return below(s, F.CN1, () -> {
      if (s.isNumericFunction(true)) {
        return s.isRealResult() ? converges.get() : vanishes.get();
      }
      final IExpr real = converges.get();
      final IExpr complex = vanishes.get();
      if (real.isNIL() || complex.isNIL() || real.equals(complex)) {
        return real.isNIL() ? real : complex;
      }
      final boolean isNegative = isNegated(s);
      final IExpr exponent = isNegative ? engine.evaluate(F.Expand(F.Negate(s))) : s;
      return engine.evaluate(F.Or(F.And(F.Equal(exponent, isNegative ? F.C1 : F.CN1), real),
          F.And(F.Unequal(F.Im(exponent), F.C0), complex)));
    });
  }

  /**
   * The condition <code>Re(x)&lt;bound</code>, or <code>Re(x)==bound</code> and the one of
   * <code>atBound</code>.
   */
  private @AllowNIL IExpr below(IExpr x, IExpr bound, Supplier<IExpr> atBound) {
    if (x.isNumericFunction(true)) {
      final int sign = compareRealPart(x, bound);
      return sign == UNDECIDED ? F.NIL
          : sign < 0 ? S.True : sign > 0 ? S.False : atBound.get();
    }
    final IExpr equal = atBound.get();
    if (equal.isNIL()) {
      return F.NIL;
    }
    if (equal.isFalse() || equal.isTrue()) {
      return realPart(equal.isTrue() ? S.LessEqual : S.Less, x, bound);
    }
    return engine.evaluate(
        F.Or(realPart(S.Less, x, bound), F.And(realPart(S.Equal, x, bound), equal)));
  }

  /** Is <code>x</code> written with a minus sign, as <code>-p</code> or <code>-1-p</code>? */
  private static boolean isNegated(IExpr x) {
    return x.isPlus() ? ((IAST) x).forAll(t -> t.isReal() || isNegated(t))
        : x.isTimes() && x.first().isNegative();
  }

  /**
   * <code>relation(Re(x), bound)</code> for one of the relations <code>Less</code>,
   * <code>LessEqual</code> and <code>Equal</code>, solved for the real part of the parameters.
   */
  private IExpr realPart(ISymbol relation, IExpr x, IExpr bound) {
    final IExpr expanded = engine.evaluate(F.Expand(x));
    IExpr number = F.C0;
    IExpr rest = expanded;
    if (expanded.isPlus() && expanded.first().isNumericFunction(true)
        && expanded.first().isRealResult()) {
      number = expanded.first();
      rest = ((IAST) expanded).rest().oneIdentity0();
    }
    IExpr value = F.Subtract(bound, number);
    boolean isNegative = false;
    if (rest.isTimes() && rest.first().isReal()) {
      final IExpr factor = rest.first();
      isNegative = factor.isNegative();
      value = F.Divide(value, factor);
      rest = ((IAST) rest).rest().oneIdentity1();
    } else if (rest.isPlus()) {
      final IAST sum = (IAST) rest;
      final IExpr subtracted = engine
          .evaluate(F.Negate(sum.select(t -> t.isTimes() && t.first().isNegative())));
      if (!subtracted.isZero()) {
        final IExpr added = engine.evaluate(F.Plus(rest, subtracted));
        final IExpr limit = engine.evaluate(value);
        if (!added.isZero() && limit.isZero()) {
          // Re(c)>Re(a+b)
          return engine.evaluate(relation == S.Equal ? F.Equal(F.Re(added), F.Re(subtracted))
              : F.binaryAST2(relation == S.Less ? S.Greater : S.GreaterEqual, F.Re(subtracted),
                  F.Re(added)));
        }
        if (added.isZero()) {
          isNegative = true;
          value = F.Negate(limit);
          rest = subtracted;
        }
      }
    }
    final boolean isLogarithm = rest.isLog();
    final IExpr real = isLogarithm ? F.Abs(rest.first()) : F.Re(rest);
    if (isLogarithm) {
      value = F.Exp(value);
    }
    final ISymbol solved = !isNegative || relation == S.Equal ? relation
        : relation == S.Less ? S.Greater : S.GreaterEqual;
    return engine.evaluate(F.binaryAST2(solved, real, engine.evaluate(value)));
  }

  /** The sign of <code>Re(x)-bound</code> for a number, or {@link #UNDECIDED}. */
  private int compareRealPart(IExpr x, IExpr bound) {
    final IExpr difference = engine.evaluate(F.Subtract(F.Re(x), bound));
    if (difference.isZero()) {
      return 0;
    }
    final double value = difference.evalfNaN();
    if (Double.isNaN(value)) {
      return UNDECIDED;
    }
    if (Math.abs(value) < 1.0e-12) {
      return engine.evalQuiet(F.PossibleZeroQ(difference)).isTrue() ? 0 : UNDECIDED;
    }
    return value < 0.0 ? -1 : 1;
  }

  private static final int UNDECIDED = Integer.MIN_VALUE;

  /**
   * The sign of <code>x - 1</code> for a real number, 1 for a number which isn't real, or
   * {@link #UNDECIDED} if <code>x</code> is too close to 1 to tell.
   */
  private int compareToOne(IExpr x) {
    if (x.isOne() || engine.evaluate(F.Simplify(x)).isOne()) {
      return 0;
    }
    double value = x.evalfNaN();
    if (Double.isNaN(value)) {
      return 1;
    }
    return Math.abs(value - 1.0) < 1.0e-12 ? UNDECIDED : value < 1.0 ? -1 : 1;
  }
}
