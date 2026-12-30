package org.matheclipse.core.reflection.system;

import java.util.function.Function;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.series.EulerProduct;
import org.matheclipse.core.numerics.series.dp.complex.EnsembleComplex;
import org.matheclipse.core.numerics.series.dp.complex.SeriesAlgorithmComplex;
import org.matheclipse.core.numerics.series.dp.complex.SeriesAlgorithmComplex.SeriesSolutionComplex;
import org.matheclipse.core.numerics.utils.Sequences;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.core.eval.TimeLimits;

/**
 * <pre>
 * <code>NProduct(expr, {i, imin, imax})
 * </code>
 * </pre>
 *
 * <blockquote>
 * <p>
 * evaluates the product of <code>expr</code> numerically for <code>i</code> ranging from
 * <code>imin</code> to <code>imax</code>.
 * </p>
 * </blockquote>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * <code>&gt;&gt; NProduct(1+1/k^2, {k, 1, Infinity})
 * 3.67608
 * </code>
 * </pre>
 */
public class NProduct extends AbstractFunctionEvaluator {

  /** The time budget of the closed form of the product. */
  private static final long SYMBOLIC_MILLIS = 3000L;

  /** The maximum number of factors which are multiplied directly. */
  private static final long MAX_DIRECT_RANGE = 100000L;

  public NProduct() {}

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    // the limits and sums of the factors set the significant figures of the output
    final int significantFigures = engine.getSignificantFigures();
    try {
      return numericProduct(ast, engine);
    } finally {
      engine.setSignificantFigures(significantFigures);
    }
  }

  @org.matheclipse.core.annotation.AllowNIL
  private IExpr numericProduct(IAST ast, EvalEngine engine) {
    if (ast.argSize() >= 3 && !ast.arg3().isRuleAST()) {
      return severalIterators(ast, engine);
    }
    if (ast.argSize() >= 3) {
      return workingPrecisionProduct(ast, engine);
    }
    final IExpr function = ast.arg1();
    return withLocalIndex(ast,
        () -> productOverLimits(function, evaluateBounds(ast.arg2(), engine), engine), engine);
  }

  /**
   * The iterator with its bounds evaluated. The index keeps its name: a global value of it doesn't
   * leak into the iterator.
   */
  private static IExpr evaluateBounds(IExpr limitList, EvalEngine engine) {
    limitList = NSum.fromOne(limitList);
    if (limitList.isList() && limitList.argSize() >= 2 && limitList.first().isSymbol()) {
      IASTMutable bounds = ((IAST) limitList).copy();
      for (int i = 2; i < bounds.size(); i++) {
        bounds.set(i, engine.evaluate(bounds.get(i)));
      }
      return bounds;
    }
    return engine.evaluate(limitList);
  }

  /**
   * Run <code>product</code> with the indices of <code>ast</code> local: an outer value of an index
   * is seen neither by the factor nor by the bounds, <code>k = 3; NProduct(1 + 1/k, {k, 1, k})</code>
   * has the bound <code>k</code>, which is no number. The limits and sums which decide the
   * convergence evaluate the factor at a symbolic index.
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr withLocalIndex(IAST ast, java.util.function.Supplier<IExpr> product,
      EvalEngine engine) {
    final IAST locals = NSum.iteratorVariables(ast);
    if (locals.argSize() > 0) {
      return engine.evalBlock(product, locals);
    }
    return product.get();
  }

  @org.matheclipse.core.annotation.AllowNIL
  private IExpr productOverLimits(IExpr function, IExpr limitList, EvalEngine engine) {
    if (limitList.isList1()) {
      // a count is an iterator of Product, not of a numerical product
      // Raw object `1` cannot be used as an iterator.
      return Errors.printMessage(S.NProduct, "itraw", F.List(limitList.first()));
    }
    if (!limitList.isList3() && !limitList.isList4()) {
      return F.NIL;
    }
    IAST limits = (IAST) limitList;
    IExpr variable = limits.arg1();
    if (!variable.isVariable()) {
      // Raw object `1` cannot be used as an iterator.
      return Errors.printMessage(S.NProduct, "itraw", F.List(variable));
    }
    IExpr lowerLimit = limits.arg2();
    IExpr upperLimit = limits.arg3();
    if (!NSum.isNumericLimit(lowerLimit)) {
      // Limit of product `1` is not a number.
      return Errors.printMessage(S.NProduct, "nplim", F.List(lowerLimit));
    }
    if (!NSum.isNumericLimit(upperLimit)) {
      // Limit of product `1` is not a number.
      return Errors.printMessage(S.NProduct, "nplim", F.List(upperLimit));
    }
    long start = lowerLimit.toLongDefault();
    long end = upperLimit.toLongDefault();
    final long step = limits.isList4() ? limits.arg4().toLongDefault() : 1L;
    if (!F.isPresent(step) || step <= 0L) {
      return F.NIL;
    }
    final boolean finite = F.isPresent(start) && F.isPresent(end);
    if (finite) {
      if (end < start) {
        // empty product
        return F.CD1;
      }
      if ((end - start) / step < MAX_DIRECT_RANGE) {
        IExpr temp = directProduct(function, variable, start, end, step);
        if (temp.isPresent()) {
          return temp;
        }
      }
    }

    if (!finite && step == 1L && F.isPresent(start) && upperLimit.isInfinity()
        && variable.isSymbol()) {
      final IExpr exact = NSum.exactValue(function, engine);
      if (NSum.hasArithmeticFunction(function) || NSum.hasArithmeticFunction(exact)) {
        // an arithmetic function isn't smooth in the index: no extrapolation of the partial
        // products is reliable
        org.apfloat.Apfloat euler = EulerProduct.product(exact, (ISymbol) variable, start,
            ParserConfig.MACHINE_PRECISION + 4, engine);
        if (euler != null) {
          return F.num(euler.doubleValue());
        }
        IExpr divergent =
            EulerProduct.divergentProduct(exact, (ISymbol) variable, start, engine);
        if (divergent.isPresent()) {
          return divergent;
        }
        return dominatedProduct(engine.evalQuiet(function), (ISymbol) variable, start, engine);
      }
      switch (convergence(function, (ISymbol) variable, start, engine)) {
        case TO_ZERO:
          return F.CD0;
        case TO_INFINITY:
          return vanishesFarOut(function, (ISymbol) variable, start, engine) ? F.CD0
              : F.CComplexInfinity;
        case OSCILLATES:
          return vanishesFarOut(function, (ISymbol) variable, start, engine) ? F.CD0 : F.NIL;
        default:
          break;
      }
    }

    // try a symbolic evaluation
    // quietly: the search for a closed form compares the complex roots of the factor
    // with a time budget, and an iteration or size limit of a Factorial of the bounds is no
    // answer: the numerical product follows
    final IExpr symbolic = F.Product(function, limits);
    IExpr product = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(symbolic),
        org.matheclipse.core.basic.MachineProfile.millis(SYMBOLIC_MILLIS));
    if (product.isPresent() && product.isFree(S.Product, true)
        && product.isNumericFunction(true)) {
      IExpr temp = engine.evalN(product);
      if (temp.isNumber()) {
        return temp;
      }
    }

    if (!finite && step == 1L && F.isPresent(start) && upperLimit.isInfinity()) {
      // Product(f(k)) == Exp(Sum(Log(f(k))))
      try {
        final IExpr logFunction = logOfFactor(function, variable, start, engine);
        if (start > 1000L) {
          // far out the terms of the sum of the logarithms are tiny, and an extrapolation of its
          // partial sums sees too few of them: the numerical sum has the tail of 1/k^2 right
          ISymbol j = F.Dummy("j");
          IExpr logSum = engine.evalQuiet(F.NSum(F.subst(logFunction, variable, j),
              F.List(j, F.ZZ(start), F.CInfinity)));
          if (logSum.isNumber()) {
            return engine.evalN(F.Exp(logSum));
          }
        }
        Function<Long, Complex> logTerms = k -> {
          try {
            final IExpr value = F.ZZ(k);
            return logFunction.evalfc(x -> x.equals(variable) ? value : F.NIL);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Complex.NaN;
          }
        };
        Complex richardson = richardsonSum(logTerms, start);
        if (richardson != null) {
          return F.inexactNum(richardson.exp());
        }
        Iterable<Complex> seq = Sequences.toIterable(logTerms, start);
        SeriesAlgorithmComplex alg = new EnsembleComplex(1e-13, 2000, 5);
        SeriesSolutionComplex limit = alg.limit(seq, true);
        Complex sum = limit.limit;
        if (sum != null && !sum.isNaN() && !sum.isInfinite()) {
          return F.inexactNum(sum.exp());
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
    }
    return F.NIL;
  }

  /** What is known about the partial products of an infinite product. */
  private enum Convergence {
    /** nothing which keeps the product from having a value */
    OPEN,
    /** the partial products tend to 0 */
    TO_ZERO,
    /** the partial products grow without bound */
    TO_INFINITY,
    /** the factors don't tend to 1 and the partial products neither vanish nor grow */
    OSCILLATES
  }

  /** The time budget of each limit of {@link #convergence}. */
  private static final long LIMIT_MILLIS = 2000L;

  /** The number of factors which are looked at for a zero or a pole. */
  private static final long FIRST_FACTORS = 1000L;

  /** The number of factors which are looked at with an exact index. */
  private static final long EXACT_FACTORS = 64L;

  /** Indices at which factors without a limit are sampled. */
  private static final long[] SAMPLES = {10_000L, 10_001L, 100_002L, 100_003L, 1_000_004L};

  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr limitAtInfinity(IExpr function, ISymbol k) {
    return TimeLimits.evaluateOrNil(F.Limit(function, F.Rule(k, F.CInfinity)),
        org.matheclipse.core.basic.MachineProfile.millis(LIMIT_MILLIS));
  }

  /**
   * Whether a factor beyond the ones which are looked at is 0: <code>k-2000</code> has an integer
   * root, so the product is 0 however the later factors grow. Only a numerator which is a
   * polynomial in the index is examined.
   */
  private static boolean vanishesFarOut(IExpr function, ISymbol k, long start,
      EvalEngine engine) {
    final IExpr numerator = engine.evalQuiet(F.Numerator(F.Together(function)));
    if (numerator.isFree(k) || !numerator.isPolynomial(k)) {
      return false;
    }
    final IExpr equation = F.Solve(F.Equal(numerator, F.C0), k);
    final IExpr solutions = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(equation),
        org.matheclipse.core.basic.MachineProfile.millis(LIMIT_MILLIS));
    if (solutions.isNIL() || !solutions.isListOfLists()) {
      return false;
    }
    return ((IAST) solutions).exists(rules -> rules.isList1() && rules.first().isRuleAST()
        && rules.first().second().isInteger()
        && !rules.first().second().subtract(F.ZZ(start)).isNegative());
  }

  /** A numeric limit, with an infinite real part for <code>+-Infinity</code>, else null. */
  private static Complex numericLimit(IExpr limit, EvalEngine engine) {
    if (limit.isNIL()) {
      return null;
    }
    if (limit.isInfinity()) {
      return new Complex(Double.POSITIVE_INFINITY, 0.0);
    }
    if (limit.isNegativeInfinity()) {
      return new Complex(Double.NEGATIVE_INFINITY, 0.0);
    }
    if (!limit.isNumericFunction(true) || limit.isDirectedInfinity()) {
      return null;
    }
    IExpr value = engine.evalN(limit);
    return value.isNumber() ? value.evalfc() : null;
  }

  /**
   * Decide whether the infinite product of <code>function</code> diverges. Factors of a size other
   * than 1 at infinity decide it alone. For factors <code>1 + g(k)</code> with <code>g -&gt; 0</code>
   * the product has a value iff the sum of the <code>Log(1 + g)</code> has one: a limit of
   * <code>k*g</code> other than 0 shows the divergence of the sum of <code>g</code>, and for an
   * alternating <code>g</code> a limit of <code>k*g^2</code> other than 0 that of the sum of
   * <code>-g^2/2</code>.
   */
  private static Convergence convergence(IExpr function, ISymbol k, long start,
      EvalEngine engine) {
    // a factor 0 or a pole among the first factors decides the product, not the far ones
    boolean zeroFactor = false;
    for (long n = start; n < start + FIRST_FACTORS; n++) {
      if ((n & 63L) == 0L) {
        engine.checkTimeLimit();
      }
      // an exact zero like Sin(Pi*k) needs an exact index, (1+1/k^2)^(k^2) of a large one is a
      // number of millions of digits
      final IExpr index = n < start + EXACT_FACTORS ? F.ZZ(n) : F.num(n);
      try {
        Complex factor = function.evalfc(x -> x.equals(k) ? index : F.NIL);
        if (factor == null || factor.isNaN() || factor.isInfinite()) {
          return Convergence.OPEN;
        }
        zeroFactor |= factor.getReal() == 0.0 && factor.getImaginary() == 0.0;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Convergence.OPEN;
      }
    }
    if (zeroFactor) {
      return Convergence.OPEN;
    }
    final IExpr limit = limitAtInfinity(function, k);
    boolean tendsToOne = false;
    if (limit.isPresent() && !limit.isIndeterminate() && limit.isDirectedInfinity()) {
      return Convergence.TO_INFINITY;
    }
    if (limit.isPresent() && !limit.isIndeterminate() && limit.isNumericFunction(true)) {
      IExpr value = engine.evalN(limit);
      if (!value.isNumber()) {
        return Convergence.OPEN;
      }
      Complex z = value.evalfc();
      double size = z.norm();
      if (size > 1.0 + 1e-10) {
        return Convergence.TO_INFINITY;
      }
      if (size < 1.0 - 1e-10) {
        return Convergence.TO_ZERO;
      }
      if (z.subtract(Complex.ONE).norm() > 1e-10) {
        return Convergence.OSCILLATES;
      }
      tendsToOne = true;
    }
    if (!tendsToOne) {
      // without a limit the factors far out decide: they are evaluated exactly first, which is
      // why they are taken only here, 1 + 3^-k is a number of a million digits there
      Complex[] samples = new Complex[SAMPLES.length];
      for (int i = 0; i < SAMPLES.length; i++) {
        final IExpr index = F.ZZ(Math.max(start, 0L) + SAMPLES[i]);
        try {
          samples[i] = function.evalfc(x -> x.equals(k) ? index : F.NIL);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Convergence.OPEN;
        }
        if (samples[i] == null || samples[i].isNaN()) {
          return Convergence.OPEN;
        }
      }
      boolean large = true;
      boolean small = true;
      boolean awayFromOne = false;
      for (Complex z : samples) {
        large &= z.norm() > 1.5;
        small &= z.norm() < 0.5;
        awayFromOne |= z.subtract(Complex.ONE).norm() > 0.5;
      }
      if (large) {
        return Convergence.TO_INFINITY;
      }
      if (small) {
        return Convergence.TO_ZERO;
      }
      if (awayFromOne) {
        return Convergence.OSCILLATES;
      }
    }

    final IExpr g = engine.evalQuiet(F.Subtract(function, F.C1));
    if (g.isZero()) {
      return Convergence.OPEN;
    }
    Complex c = numericLimit(limitAtInfinity(F.Times(k, g), k), engine);
    if (c != null) {
      if (c.getReal() > 1e-10) {
        return Convergence.TO_INFINITY;
      }
      if (c.getReal() < -1e-10) {
        return Convergence.TO_ZERO;
      }
      // g like I/k: the argument of the partial products grows without bound
      return Math.abs(c.getImaginary()) > 1e-10 ? Convergence.OSCILLATES : Convergence.OPEN;
    }
    IExpr magnitude = alternatingMagnitude(g, k);
    if (magnitude.isPresent()) {
      Complex term = numericLimit(limitAtInfinity(magnitude, k), engine);
      Complex square = numericLimit(limitAtInfinity(F.Times(k, F.Sqr(magnitude)), k), engine);
      if (term != null && term.norm() == 0.0 && square != null && square.getReal() > 1e-10) {
        return Convergence.TO_ZERO;
      }
    }
    return Convergence.OPEN;
  }

  /**
   * <code>h</code> for a term <code>(-1)^k * h</code>, <code>F.NIL</code> if <code>g</code> is not
   * of this form with a real <code>h</code> free of other oscillating factors.
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr alternatingMagnitude(IExpr g, ISymbol k) {
    if (!g.isTimes()) {
      return F.NIL;
    }
    IAST times = (IAST) g;
    int sign = times.indexOf(x -> x.isPower() && x.base().isMinusOne() && x.exponent().equals(k));
    if (sign < 0) {
      return F.NIL;
    }
    IExpr rest = times.splice(sign).oneIdentity1();
    boolean smooth = rest.isFree(x -> x.isNumber() && !x.isReal(), true) && rest.isFree(
        x -> x.isAST() && !(x.isPower() || x.isTimes() || x.isPlus() || x.isLog()), true)
        && rest.isFree(x -> x.isPower() && !x.exponent().isFree(k), true);
    return smooth ? rest : F.NIL;
  }

  /**
   * The product of factors with an arithmetic function of the index whose distance from 1 is
   * bounded by a geometrically decreasing majorant.
   *
   * @return {@link F#NIL} if there is no such majorant
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr dominatedProduct(IExpr function, ISymbol k, long start,
      EvalEngine engine) {
    IExpr g = engine.evalQuiet(F.Subtract(function, F.C1));
    IExpr majorant = NSum.majorant(g, k);
    if (majorant.isNIL()) {
      return F.NIL;
    }
    org.apfloat.Apcomplex sum = org.matheclipse.core.numerics.series.PrecisionSum.sumDominated(
        F.Log(function), F.Times(F.C2, F.Abs(majorant)), k, start, ParserConfig.MACHINE_PRECISION,
        engine);
    if (sum == null) {
      return F.NIL;
    }
    Complex value =
        new Complex(sum.real().doubleValue(), sum.imag().doubleValue()).exp();
    return F.inexactNum(value);
  }

  /**
   * The logarithm of the factor <code>f == 1 + g</code> as <code>2*ArcTanh(g/(2 + g))</code>, with
   * <code>g</code> formed symbolically: <code>Log(1.0 + g)</code> keeps only the digits of a small
   * <code>g</code> which survive the addition, and is 0 from <code>g &lt; 10^-16</code> on, so the
   * far terms of the sum of the logarithms, <code>1 + 1/k^2</code> at <code>k == 10^6</code>, are
   * lost. A factor which is -1 at the start has no such form: <code>Log(f)</code> then.
   */
  private static IExpr logOfFactor(IExpr function, IExpr variable, long start,
      EvalEngine engine) {
    if (function.isPower() && !function.exponent().isFree(variable)) {
      // the exact value of (1+1/k^3)^k is a fraction of thousands of digits
      return F.Times(function.exponent(),
          logOfFactor(function.base(), variable, start, engine));
    }
    final IExpr log = F.Log(function);
    try {
      IExpr g = engine.evalBlock(() -> engine.evaluate(F.Together(F.Subtract(function, F.C1))),
          F.list(variable));
      if (g.isZero()) {
        return log;
      }
      IExpr form = F.Times(F.C2, F.ArcTanh(F.Divide(g, F.Plus(F.C2, g))));
      final IExpr first = F.ZZ(start);
      Complex value = form.evalfc(x -> x.equals(variable) ? first : F.NIL);
      if (value.isNaN() || value.isInfinite()) {
        return log;
      }
      return form;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return log;
    }
  }

  /**
   * <code>NProduct(f, {i, ...}, {j, ...}, ...)</code>: the product over the first iterator of the
   * products over the others.
   *
   * @return {@link F#NIL} if the product has no value
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr severalIterators(IAST ast, EvalEngine engine) {
    int iterators = 1;
    while (iterators + 2 <= ast.argSize() && !ast.get(iterators + 2).isRuleAST()) {
      iterators++;
    }
    final IAST checked = NSum.listIterators(ast, iterators + 1, S.NProduct, engine);
    if (checked.isNIL() || !NSum.isOptionSequence(checked, iterators + 2, S.NProduct,
        "NProductFactors", "NProductExtraFactors")) {
      return F.NIL;
    }
    ast = checked;
    IExpr lastIterator = engine.evaluate(ast.get(iterators + 1));
    if (lastIterator.isList1()) {
      // Raw object `1` cannot be used as an iterator.
      return Errors.printMessage(S.NProduct, "itraw", F.List(lastIterator.first()));
    }
    IASTAppendable inner = F.ast(S.NProduct, ast.argSize());
    inner.append(ast.arg1());
    for (int i = 3; i <= ast.argSize(); i++) {
      inner.append(ast.get(i));
    }
    IASTAppendable outer = F.ast(S.NProduct, ast.argSize());
    outer.append(inner);
    outer.append(ast.arg2());
    for (int i = iterators + 2; i <= ast.argSize(); i++) {
      outer.append(ast.get(i));
    }
    IExpr result = engine.evaluate(outer);
    return result.isAST(S.NProduct) ? F.NIL : result;
  }

  /**
   * <code>NProduct(f, {k, a, b}, options)</code>: with <code>WorkingPrecision -> p</code> above a
   * machine precision the product of the factors with <code>p</code> digits, or for
   * <code>b = Infinity</code> <code>Exp(NSum(Log(f), {k, a, Infinity}, WorkingPrecision -> p))</code>;
   * else the product without the options. Other options, like the number of factors to multiply
   * out, don't change the value.
   *
   * @return {@link F#NIL} if the product has no value with <code>p</code> digits
   */
  @org.matheclipse.core.annotation.AllowNIL
  private IExpr workingPrecisionProduct(IAST ast, EvalEngine engine) {
    final IAST checked = NSum.listIterators(ast, 2, S.NProduct, engine);
    if (checked.isNIL() || !NSum.isOptionSequence(checked, 3, S.NProduct, "NProductFactors",
        "NProductExtraFactors")) {
      return F.NIL;
    }
    int digits = 0;
    for (int i = 3; i <= checked.argSize(); i++) {
      IExpr option = checked.get(i);
      if (NSum.isOption(option.first(), S.WorkingPrecision)) {
        digits = FindRoot.workingPrecision(engine.evaluate(option.second()));
      }
    }
    final int precision = digits;
    if (precision <= ParserConfig.MACHINE_PRECISION) {
      return numericProduct(F.binaryAST2(S.NProduct, checked.arg1(), checked.arg2()), engine);
    }
    return withLocalIndex(checked,
        () -> precisionProduct(checked.arg1(), evaluateBounds(checked.arg2(), engine), precision,
            engine),
        engine);
  }

  /**
   * The product of <code>function</code> over the evaluated iterator <code>limitList</code> with
   * <code>precision</code> digits.
   *
   * @return {@link F#NIL} if the product has no value with <code>precision</code> digits
   */
  @org.matheclipse.core.annotation.AllowNIL
  private static IExpr precisionProduct(IExpr function, IExpr limitList, int precision,
      EvalEngine engine) {
    if (!(limitList.isList3() || limitList.isList4()) || !limitList.first().isSymbol()) {
      return F.NIL;
    }
    IAST limits = (IAST) limitList;
    for (int i = 2; i <= 3; i++) {
      if (!NSum.isNumericLimit(limits.get(i))) {
        // Limit of product `1` is not a number.
        return Errors.printMessage(S.NProduct, "nplim", F.List(limits.get(i)));
      }
    }
    long start = limits.arg2().toLongDefault();
    long end = limits.arg3().toLongDefault();
    long step = limits.isList4() ? limits.arg4().toLongDefault() : 1L;
    if (F.isNotPresent(step) || step <= 0L) {
      return F.NIL;
    }
    if (F.isPresent(start) && F.isPresent(end)) {
      if (step == 1L && end - start < MAX_DIRECT_RANGE) {
        IExpr product = engine.evalN(F.Product(function, limits), precision);
        if (product.isNumber()) {
          return product;
        }
      }
      return factorProduct(function, limits.arg1(), start, end, step, precision, engine);
    }
    if (step != 1L || !F.isPresent(start) || !limits.arg3().isInfinity()) {
      return F.NIL;
    }
    final IExpr exact = NSum.exactValue(function, engine);
    org.apfloat.Apfloat euler =
        EulerProduct.product(exact, (ISymbol) limits.arg1(), start, precision, engine);
    if (euler != null) {
      return F.num(euler);
    }
    IExpr divergent =
        EulerProduct.divergentProduct(exact, (ISymbol) limits.arg1(), start, engine);
    if (divergent.isPresent()) {
      return divergent;
    }
    IExpr sum = engine.evaluate(F.ternaryAST3(S.NSum, F.Log(function), limits,
        F.Rule(S.WorkingPrecision, F.ZZ(precision))));
    if (!sum.isNumber()) {
      return F.NIL;
    }
    IExpr product = engine.evaluate(F.Exp(sum));
    return product.isNumber() ? product : F.NIL;
  }

  /** The largest number of factors which are multiplied with a working precision. */
  private static final long MAX_PRECISION_FACTORS = 10_000_000L;

  /**
   * The product of the factors for <code>k = start, start + step, ..., end</code>, each with
   * <code>precision</code> digits and guard digits.
   *
   * @return {@link F#NIL} if a factor isn't a number or there are too many
   */
  private static IExpr factorProduct(IExpr function, IExpr variable, long start, long end,
      long step, int precision, EvalEngine engine) {
    if (end < start) {
      return F.num(new org.apfloat.Apfloat(1, precision));
    }
    if ((end - start) / step >= MAX_PRECISION_FACTORS) {
      return F.NIL;
    }
    // the rounding errors of n factors add up to about Log10(n) digits
    long digits = precision + 10L + (long) Math.ceil(Math.log10((end - start) / step + 1.0));
    org.apfloat.FixedPrecisionApcomplexHelper h =
        new org.apfloat.FixedPrecisionApcomplexHelper(digits);
    org.apfloat.Apcomplex product = new org.apfloat.Apfloat(1, digits);
    long count = 0L;
    for (long k = start; k <= end; k += step) {
      if ((++count & 255L) == 0L) {
        engine.checkTimeLimit();
      }
      final IExpr value = F.ZZ(k);
      IExpr factor =
          engine.evalN(F.subst(function, x -> x.equals(variable) ? value : F.NIL), digits);
      if (!factor.isNumber()) {
        return F.NIL;
      }
      product = h.multiply(product, ((org.matheclipse.core.interfaces.INumber) factor)
          .apcomplexValue());
    }
    product = product.precision(precision);
    return product.imag().signum() == 0 ? F.num(product.real()) : F.complexNum(product);
  }

  /**
   * Sum the terms from <code>start</code> to infinity by Richardson extrapolation of the partial
   * sums of <code>8, 16, 32,...</code> terms. The extrapolation assumes that the partial sums have
   * an asymptotic expansion in powers of <code>1/n</code>, which is true for terms with an
   * algebraic decay. For faster decaying terms the partial sums are already constant.
   *
   * @return <code>null</code> if the extrapolated values don't converge
   */
  private static Complex richardsonSum(Function<Long, Complex> terms, long start) {
    final int levels = 11;
    Complex[][] table = new Complex[levels][levels];
    Complex sum = Complex.ZERO;
    long k = start;
    long count = 0;
    long n = 8;
    Complex best = null;
    double bestError = Double.MAX_VALUE;
    for (int j = 0; j < levels; j++) {
      while (count < n) {
        Complex term = terms.apply(k++);
        if (term == null || term.isNaN() || term.isInfinite()) {
          return null;
        }
        sum = sum.add(term);
        count++;
      }
      n *= 2;
      table[j][0] = sum;
      double factor = 1.0;
      for (int m = 1; m <= j; m++) {
        factor *= 2.0;
        table[j][m] = table[j][m - 1]
            .add(table[j][m - 1].subtract(table[j - 1][m - 1]).divide(factor - 1.0));
      }
      if (j > 0) {
        double error = table[j][j].subtract(table[j - 1][j - 1]).norm();
        if (error < bestError) {
          bestError = error;
          best = table[j][j];
        }
      }
    }
    if (best != null && bestError <= 1e-12 * (1.0 + best.norm())) {
      return best;
    }
    return null;
  }

  private static IExpr directProduct(IExpr function, IExpr variable, long start, long end,
      long step) {
    try {
      Complex result = Complex.ONE;
      for (long i = start; i <= end; i += step) {
        final IExpr value = F.ZZ(i);
        Complex factor = function.evalfc(x -> x.equals(variable) ? value : F.NIL);
        if (factor == null || factor.isNaN()) {
          return F.NIL;
        }
        result = result.multiply(factor);
      }
      return F.inexactNum(result);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_INFINITY;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDALL);
  }
}
