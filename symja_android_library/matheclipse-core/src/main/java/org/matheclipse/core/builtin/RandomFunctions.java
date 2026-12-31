package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import edu.jas.arith.MachinePrime;
import java.math.BigInteger;
import java.util.Random;
import java.util.function.Supplier;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.OptionTable;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Tensors;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.core.interfaces.statistics.IRandomVariate;
import org.matheclipse.parser.client.ParserConfig;

public final class RandomFunctions {

  protected static int boundedNextInt(Random rng, int origin, int bound) {
    if (origin >= bound) {
      throw new IllegalArgumentException("bound must be greater than origin");
    }
    int r = rng.nextInt();
    // It's not case (1).
    final int n = bound - origin;
    final int m = n - 1;
    if ((n & m) == 0) {
      // It is case (2): length of range is a power of 2.
      r = (r & m) + origin;
    } else if (n > 0) {
      // It is case (3): need to reject over-represented candidates.
      for (int u = r >>> 1; u + m - (r = u % n) < 0; u = rng.nextInt() >>> 1);
      r += origin;
    } else {
      // It is case (4): length of range not representable as long.
      while (r < origin || r >= bound) {
        r = rng.nextInt();
      }
    }
    return r;
  }

  protected static double boundedNextDouble(Random rng, double origin, double bound) {
    if (origin < bound) {
      double r = rng.nextDouble();
      r = r * (bound - origin) + origin;
      if (r >= bound) {
        // may need to correct a rounding problem
        r = Double.longBitsToDouble(Double.doubleToLongBits(bound) - 1);
      }
      return r;
    }
    throw new IllegalArgumentException("bound must be greater than origin");
  }

  protected static double boundedNextDouble(Random rng, double bound) {
    // Specialize boundedNextDouble for origin == 0, bound > 0
    if (!(bound > 0.0 && bound < Double.POSITIVE_INFINITY)) {
      // The specification `1` is not a random distribution recognized by the system..
      throw new ArgumentTypeException("udist", F.List(F.num(bound)));
    }
    double r = rng.nextDouble();
    r = r * bound;
    if (r >= bound) {
      // may need to correct a rounding problem
      r = Double.longBitsToDouble(Double.doubleToLongBits(bound) - 1);
    }
    return r;
  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.SeedRandom.setEvaluator(new SeedRandom());
      S.Random.setEvaluator(new RandomSymbol());
      S.RandomInteger.setEvaluator(new RandomInteger());
      S.RandomPrime.setEvaluator(new RandomPrime());
      S.RandomChoice.setEvaluator(new RandomChoice());
      S.RandomComplex.setEvaluator(new RandomComplex());
      S.RandomPermutation.setEvaluator(new RandomPermutation());
      S.RandomReal.setEvaluator(new RandomReal());
      S.RandomSample.setEvaluator(new RandomSample());
      S.RandomColor.setEvaluator(new RandomColor());
    }
  }

  /**
   * <code>RandomColor()</code> - a random <code>RGBColor</code>; <code>RandomColor(n)</code> and
   * <code>RandomColor({n1, n2, ...})</code> - lists and arrays of random colors;
   * <code>RandomColor(model)</code> and <code>RandomColor(model, spec)</code> - colors like the
   * <code>model</code>, e.g. <code>Hue(_, 1, 1)</code>, whose blanks are filled with uniformly
   * distributed reals from <code>[0, 1]</code>; a color space name like <code>"Hue"</code> stands
   * for the color with a blank for each component.
   */
  /**
   * Throws {@link ASTElementLimitExceeded} if an array of the <code>dimension</code> has more
   * elements than an expression may have.
   */
  private static void checkElementCount(int[] dimension) {
    long count = 1L;
    for (int d : dimension) {
      count *= d;
      if (count > Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(count);
      }
    }
  }

  private static final class RandomColor extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr model = F.RGBColor(F.$b(), F.$b(), F.$b());
      IExpr spec = F.NIL;
      if (ast.isAST1()) {
        if (isSpecification(ast.arg1())) {
          spec = ast.arg1();
        } else {
          model = colorModel(ast.arg1());
        }
      } else if (ast.isAST2()) {
        model = colorModel(ast.arg1());
        spec = ast.arg2();
        if (!isSpecification(spec)) {
          return F.NIL;
        }
      }
      if (model.isNIL()) {
        // `1` is not a valid model specification. Models can be specified through color directive
        // patterns.
        return Errors.printMessage(S.RandomColor, "bdmdl", F.list(ast.arg1()), engine);
      }
      final IAST colorModel = (IAST) model;
      final Random random = engine.getRandom();
      if (spec.isNIL()) {
        return randomColor(colorModel, random);
      }
      if (spec.isList()) {
        int[] dimension = Validate.checkListOfInts(ast, spec, 0, Integer.MAX_VALUE, engine);
        if (dimension == null) {
          return F.NIL;
        }
        checkElementCount(dimension);
        return Tensors.build(() -> randomColor(colorModel, random), dimension);
      }
      int n = spec.toIntDefault();
      checkElementCount(new int[] {n});
      return F.mapRange(0, n, i -> randomColor(colorModel, random));
    }

    /** A non-negative integer or a list of them. */
    private static boolean isSpecification(IExpr spec) {
      if (spec.isList()) {
        return ((IAST) spec).forAll(x -> x.isInteger() && !x.isNegative());
      }
      return spec.isInteger() && !spec.isNegative() && F.isPresent(spec.toIntDefault());
    }

    /**
     * The color expression with blanks for <code>expr</code>, or {@link F#NIL} if it is no color
     * model.
     */
    private static @AllowNIL IExpr colorModel(IExpr expr) {
      if (expr.isString()) {
        switch (expr.toString()) {
          case "RGB":
            return F.RGBColor(F.$b(), F.$b(), F.$b());
          case "Hue":
          case "HSB":
            return F.Hue(F.$b(), F.$b(), F.$b());
          case "Gray":
          case "GrayLevel":
            return F.GrayLevel(F.$b());
          case "CMYK":
            return F.function(S.CMYKColor, F.$b(), F.$b(), F.$b(), F.$b());
          default:
            return F.NIL;
        }
      }
      if (expr.isAST() && expr.argSize() > 0 && expr.head().isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) expr.head()).ordinal()) {
          case ID.RGBColor:
          case ID.Hue:
          case ID.GrayLevel:
          case ID.CMYKColor:
          case ID.LABColor:
          case ID.LCHColor:
          case ID.LUVColor:
          case ID.XYZColor:
            // a template: the blanks are random, the other components fixed real numbers
            return ((IAST) expr).forAll(x -> x.isBlank() || x.isRealResult()) ? expr : F.NIL;
          default:
        }
      }
      return F.NIL;
    }

    private static IExpr randomColor(IAST model, Random random) {
      return model.map(x -> x.isBlank() ? F.num(random.nextDouble()) : F.num(x.evalf()), 1);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  private static final class RandomSymbol extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int argSize = ast.argSize();
      if (argSize == 0) {
        return S.RandomReal.evalBuiltinStep(F.RandomReal(), engine);
      }
      if (argSize == 1) {
        IExpr arg1 = ast.arg1();
        if (arg1.isBuiltInSymbol()) {
          switch (((IBuiltInSymbol) arg1).ordinal()) {
            case ID.Integer:
              return S.RandomInteger.evalBuiltinStep(F.RandomInteger(), engine);
            case ID.Real:
              return S.RandomReal.evalBuiltinStep(F.RandomReal(), engine);
            case ID.Complex:
              return S.RandomComplex.evalBuiltinStep(F.RandomComplex(), engine);
          }
        }
        if (arg1.isAST() && arg1.head().isBuiltInSymbol()
            && ((IBuiltInSymbol) arg1.head()).getEvaluator() instanceof IDistribution) {
          return F.RandomVariate(arg1);
        }
        return F.NIL;
      }
      if (argSize == 3) {
        // the third argument is the precision of the number
        IExpr precision = ast.arg3();
        if (!precision.isReal() || !precision.isPositive()) {
          return F.NIL;
        }
        IAST option = F.Rule(S.WorkingPrecision, precision);
        if (ast.arg1() == S.Real) {
          return F.binaryAST2(S.RandomReal, ast.arg2(), option);
        }
        if (ast.arg1() == S.Complex) {
          return F.binaryAST2(S.RandomComplex, ast.arg2(), option);
        }
        return F.NIL;
      }
      if (argSize == 2) {
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        if (arg1.isBuiltInSymbol()) {
          switch (((IBuiltInSymbol) arg1).ordinal()) {
            case ID.Integer:
              return S.RandomInteger.evalBuiltinStep(F.RandomInteger(integerRange(arg2, engine)),
                  engine);
            case ID.Real:
              return S.RandomReal.evalBuiltinStep(F.RandomReal(arg2), engine);
            case ID.Complex:
              return S.RandomComplex.evalBuiltinStep(F.RandomComplex(arg2), engine);
          }
        }
      }
      return F.NIL;
    }

    /** The integers in a range with real ends, <code>{2,3}</code> for <code>{1.5,3.5}</code>. */
    private static IExpr integerRange(IExpr range, EvalEngine engine) {
      if (range.isList2() && range.first().isReal() && range.second().isReal()) {
        final IExpr min = engine.evaluate(F.Ceiling(range.first()));
        final IExpr max = engine.evaluate(F.Floor(range.second()));
        return min.isInteger() && max.isInteger() && engine.evalTrue(F.LessEqual(min, max)) //
            ? F.list(min, max)
            : range;
      }
      return range.isReal() && !range.isInteger() ? engine.evaluate(F.IntegerPart(range)) : range;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.DEPRECATED;
    }
  }

  /**
   *
   *
   * <pre>
   * RandomChoice({arg1, arg2, arg3,...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * chooses a random <code>arg</code> from the list.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; RandomChoice({1,2,3,4,5,6,7})
   * 5
   * </pre>
   */
  private static final class RandomChoice extends AbstractFunctionEvaluator {

    /**
     * Draws indices with probability proportional to the weights, <b>with replacement</b>: every
     * choice is made from the whole list, which is what tells <code>RandomChoice</code> from
     * <code>RandomSample</code>.
     *
     * <p>
     * Through the generator handed in, which is the engine's. This used to be hipparchus's
     * {@code RandomDataGenerator}, one of its own making that <code>SeedRandom</code> cannot
     * reach - so a weighted choice was the one draw in this file that could not be reproduced,
     * while the unweighted one beside it always could.
     */
    private static final class WeightedSampler {
      /** The running sums of the weights, so a draw is one comparison walk. */
      private final double[] cumulative;
      private final Random random;

      /**
       * @return a sampler, or <code>null</code> when the weights are not usable: each has to be a
       *         number, non-negative and finite, and at least one of them positive
       */
      static WeightedSampler of(IAST weightList, int length, Random random) {
        double[] weights = relativeWeights(weightList);
        if (weights == null || weights.length != length) {
          return null;
        }
        double max = 0.0;
        for (int i = 0; i < length; i++) {
          if (!(weights[i] >= 0.0) || Double.isInfinite(weights[i])) {
            return null;
          }
          max = Math.max(max, weights[i]);
        }
        double[] cumulative = new double[length];
        double sum = 0.0;
        for (int i = 0; i < length; i++) {
          // relative to the largest weight the running sum stays below the number of weights
          sum += max > 0.0 ? weights[i] / max : 0.0;
          cumulative[i] = sum;
        }
        if (!(sum > 0.0)) {
          return null;
        }
        return new WeightedSampler(cumulative, random);
      }

      /**
       * The weights as machine numbers. Exact rational weights are divided by the largest one
       * first, so weights beyond the machine range keep their ratios.
       */
      private static double[] relativeWeights(IAST weightList) {
        if (weightList.argSize() > 0 && weightList.forAll(IExpr::isRational)) {
          IRational max = F.C0;
          for (IExpr w : weightList) {
            if (((IRational) w).isGT(max)) {
              max = (IRational) w;
            }
          }
          if (max.isPositive()) {
            final IRational largest = max;
            return weightList.map(w -> ((IRational) w).divideBy(largest)).toDoubleVector();
          }
        }
        return weightList.toDoubleVector();
      }

      private WeightedSampler(double[] cumulative, Random random) {
        this.cumulative = cumulative;
        this.random = random;
      }

      /** One index, drawn by the weights. */
      int next() {
        double point = random.nextDouble() * cumulative[cumulative.length - 1];
        for (int i = 0; i < cumulative.length; i++) {
          if (point < cumulative[i]) {
            return i;
          }
        }
        // the running sum can fall a rounding short of the total
        return cumulative.length - 1;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.Span) && (arg1.argSize() == 2 || arg1.argSize() == 3)
          && ((IAST) arg1).forAll(x -> x.isInteger())) {
        // the integers of the span m;;n or m;;n;;s
        IExpr range = engine.evaluate(((IAST) arg1).apply(S.Range));
        if (range.isList() && range.argSize() > 0) {
          return ast.setAtCopy(1, range);
        }
        return F.NIL;
      }

      if (arg1.isRuleAST()) {
        if (!arg1.second().isList() || arg1.second().argSize() == 0) {
          // The items for choice `1` should be a nonempty list or a rule weights -> choices.
          return Errors.printMessage(S.RandomChoice, "lrwl", F.list(arg1), engine);
        }
        IAST items = (IAST) arg1.second();
        if (arg1.first().isList() && arg1.first().size() != items.size()) {
          // The weights given on the left-hand side of `1` should have the same length as the data
          // given on the right-hand side.
          return Errors.printMessage(S.RandomChoice, "wghtvl", F.list(arg1), engine);
        }
        WeightedSampler sampler = arg1.first().isList()
            ? WeightedSampler.of((IAST) arg1.first(), items.argSize(), engine.getRandom())
            : null;
        if (sampler == null) {
          // The weights given on the left-hand side of `1` should be a list of positive numerical
          // quantities having the same length as the list given on the right-hand side.
          return Errors.printMessage(S.RandomChoice, "wghtv", F.list(arg1), engine);
        }
        if (ast.isAST1()) {
          return items.get(sampler.next() + 1);
        }
        if (ast.isAST2()) {
          IExpr arg2 = ast.arg2();
          //
          if (arg2.isList()) {
            // n1 x n2 x n3 ... array
            int[] dimension = Validate.checkListOfInts(ast, arg2, 0, Integer.MAX_VALUE, engine);
            if (dimension == null) {
              return F.NIL;
            }
            return Tensors.build(() -> items.get(sampler.next() + 1), dimension);
          }
          int n = arg2.toIntDefault();
          if (n >= 0) {
            return F.mapRange(0, n, i -> items.get(sampler.next() + 1));
          }
        }
      } else if (arg1.isList()) {
        IAST list = (IAST) arg1;
        Random random = engine.getRandom();
        final int listSize = list.argSize();
        if (listSize == 0) {
          // The items for choice `1` should be a nonempty list or a rule weights -> choices.
          return Errors.printMessage(S.RandomChoice, "lrwl", F.list(arg1), engine);
        }
        int randomIndex = random.nextInt(listSize);
        if (ast.isAST1()) {
          return list.get(randomIndex + 1);
        }
        if (ast.isAST2()) {
          IExpr arg2 = ast.arg2();
          //
          if (arg2.isList()) {
            // n1 x n2 x n3 ... array
            int[] dimension = Validate.checkListOfInts(ast, arg2, 0, Integer.MAX_VALUE, engine);
            if (dimension == null) {
              return F.NIL;
            }
            int[] randomValue = new int[1];
            return Tensors.build(() -> {
              randomValue[0] = random.nextInt(listSize);
              return list.get(randomValue[0] + 1);
            }, dimension);
          }
          int n = arg2.toIntDefault();
          if (n >= 0) {
            IASTAppendable result = F.ListAlloc(n);
            for (int i = 0; i < n; i++) {
              result.append(list.get(randomIndex + 1));
              randomIndex = random.nextInt(listSize);
            }
            return result;
          }
        }
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** The largest number of digits of the random numbers. */
  private static final int MAX_RANDOM_DIGITS = 1000000;

  /**
   * The digits requested by the value of a <code>WorkingPrecision</code> option.
   *
   * @return <code>0</code> for machine numbers and <code>-1</code> for an invalid value
   */
  public static int workingPrecisionDigits(IExpr option) {
    if (option == S.Automatic || option == S.MachinePrecision) {
      return 0;
    }
    if (!option.isReal()) {
      return -1;
    }
    double digits = option.evalf();
    if (digits <= 0.0 || digits > MAX_RANDOM_DIGITS) {
      return -1;
    }
    return digits < ParserConfig.MACHINE_PRECISION ? 0 : (int) Math.round(digits);
  }

  /** A fraction in the unit interval with the bits for the digits, from the random generator. */
  private static IExpr randomUnit(int digits, EvalEngine engine) {
    int bits = (int) Math.ceil(digits * 3.33) + 16;
    return F.QQ(new BigInteger(bits, engine.getRandom()), BigInteger.ONE.shiftLeft(bits));
  }

  /** An exact bound of a range, the numbers in it are given with the working precision. */
  private static IExpr exactBound(IExpr bound, EvalEngine engine) {
    IExpr exact = bound.isInexactNumber() ? engine.evaluate(F.Rationalize(bound, F.C0)) : bound;
    if (!engine.evaluate(F.NumericQ(exact)).isTrue()) {
      throw new ArgumentTypeException("number expected instead of " + bound);
    }
    return exact;
  }

  /** The number <code>min+(max-min)*random</code> as an expression. */
  private static IExpr randomBetween(IExpr min, IExpr max, int digits, EvalEngine engine) {
    return F.Plus(min, F.Times(F.Subtract(max, min), randomUnit(digits, engine)));
  }

  /**
   * An array of random numbers.
   *
   * @param spec the number or the list of the dimensions, or {@link F#NIL} for a single number
   * @return {@link F#NIL} if the specification is invalid
   */
  private static @AllowNIL IExpr randomArray(IAST ast, IExpr spec, Supplier<IExpr> number,
      EvalEngine engine) {
    if (spec.isNIL()) {
      return number.get();
    }
    IAST list = spec.isList() ? (IAST) spec : F.list(spec);
    int[] dimension = Validate.checkListOfInts(ast, list, 1, Integer.MAX_VALUE, engine);
    return dimension == null ? F.NIL : Tensors.build(number, dimension);
  }

  private static final class RandomComplex extends AbstractFunctionEvaluator {

    /** A random number in the rectangle of a range, with the given number of digits. */
    private static IExpr randomComplex(IExpr range, int digits, EvalEngine engine) {
      final boolean corners = range.isList2();
      IExpr min = range.isNIL() ? F.C0 : exactBound(corners ? range.first() : F.C0, engine);
      IExpr max = range.isNIL() ? F.CC(1L, 1L, 1L, 1L)
          : exactBound(corners ? range.second() : range, engine);
      IExpr re = randomBetween(F.Re(min), F.Re(max), digits, engine);
      IExpr im = randomBetween(F.Im(min), F.Im(max), digits, engine);
      return engine.evaluate(F.N(F.Plus(re, F.Times(F.CI, im)), F.ZZ(digits)));
    }

    /** The form with a <code>WorkingPrecision</code> option as the last argument. */
    private static @AllowNIL IExpr evaluateWorkingPrecision(IAST ast, EvalEngine engine) {
      int digits = workingPrecisionDigits(ast.last().second());
      if (digits < 0 || ast.argSize() > 3) {
        return F.NIL;
      }
      IAST arguments = ast.removeFromEnd(ast.size() - 1);
      if (digits == 0) {
        return arguments;
      }
      IExpr range = arguments.argSize() >= 1 ? arguments.arg1() : F.NIL;
      IExpr spec = arguments.argSize() == 2 ? arguments.arg2() : F.NIL;
      return randomArray(ast, spec, () -> randomComplex(range, digits, engine), engine);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        if (ast.argSize() >= 2 && ast.arg2().isEmptyList()) {
          // the empty dimensions {} draw one number
          return engine.evaluate(ast.removeAtCopy(2));
        }
        if (ast.argSize() > 0 && ast.last().isRuleAST()
            && ast.last().first() == S.WorkingPrecision) {
          return evaluateWorkingPrecision(ast, engine);
        }
        if (ast.isAST0()) {
          // RandomReal() gives a double value between 0.0 and 1.0
          Random tlr = engine.getRandom();
          double re = tlr.nextDouble();
          double im = tlr.nextDouble();
          return F.complexNum(re, im);
        } else if (ast.isAST1()) {
          final boolean corners = ast.arg1().isList2();
          // a single bound is the corner opposite to 0
          Complex min = corners ? engine.evalComplex(ast.arg1().first()) : Complex.ZERO;
          Complex max = engine.evalComplex(corners ? ast.arg1().second() : ast.arg1());
          double minRe = min.getReal();
          double minIm = min.getImaginary();
          double maxRe = max.getReal();
          double maxIm = max.getImaginary();
          // the two corners span a rectangle in the complex plane
          if (minRe > maxRe) {
            double temp = minRe;
            minRe = maxRe;
            maxRe = temp;
          }
          if (minIm > maxIm) {
            double temp = minIm;
            minIm = maxIm;
            maxIm = temp;
          }
          if (F.isEqual(minIm, maxIm) && F.isEqual(minRe, maxRe)) {
            return F.complexNum(minRe, minIm);
          }
          Random tlr = engine.getRandom();
          // a degenerate rectangle (a line segment) keeps its fixed coordinate
          double re = minRe < maxRe ? boundedNextDouble(tlr, minRe, maxRe) : minRe;
          double im = minIm < maxIm ? boundedNextDouble(tlr, minIm, maxIm) : minIm;
          return F.complexNum(re, im);
        } else if (ast.isAST2()) {
          IExpr spec = ast.arg2();
          if (spec.isInteger() || spec.isReal()) {
            // RandomComplex(range, n) gives a list of n numbers; a whole-valued real n is a count
            int n = spec.toIntDefault();
            if (n < 0) {
              return F.NIL;
            }
            spec = F.list(F.ZZ(n));
          }
          if (spec.isList()) {
            IAST list = (IAST) spec;
            int[] dimension = Validate.checkListOfInts(ast, list, 0, Integer.MAX_VALUE, engine);
            if (dimension == null) {
              return F.NIL;
            }
            IExpr[] arr = new IExpr[list.size()];
            arr[0] = F.RandomComplex(ast.arg1());
            for (int i = 1; i < list.size(); i++) {
              arr[i] = F.list(list.get(i));
            }
            return F.ast(arr, S.Table);
          }
        }
      } catch (ValidateException ve) {
        return Errors.printMessage(ast.topHead(), ve, engine);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        //
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.WorkingPrecision, S.MachinePrecision)));
    }
  }

  /**
   * Test if the head of the distribution <code>dist</code> can generate samples, so that
   * <code>RandomInteger(dist)</code> or <code>RandomReal(dist)</code> can delegate to
   * <code>RandomVariate(dist)</code>.
   */
  private static boolean isRandomVariate(IExpr dist) {
    return dist.isBuiltInFunction()
        && ((IBuiltInSymbol) dist.head()).getEvaluator() instanceof IRandomVariate;
  }

  /**
   * Evaluate <code>RandomVariate(dist)</code> or <code>RandomVariate(dist, spec)</code> for the
   * arguments of <code>ast</code>.
   *
   * @return {@link F#NIL} if <code>RandomVariate</code> stays unevaluated, for example for invalid
   *         parameters, so that <code>ast</code> keeps its own head
   */
  private static @AllowNIL IExpr randomVariate(IAST ast, EvalEngine engine) {
    IExpr result = engine.evaluate(
        ast.isAST1() ? F.RandomVariate(ast.arg1()) : F.RandomVariate(ast.arg1(), ast.arg2()));
    return result.head() == S.RandomVariate ? F.NIL : result;
  }

  /**
   *
   *
   * <pre>
   * RandomInteger(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create a random integer number between <code>0</code> and <code>n</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; RandomInteger(100)
   * 88
   * </pre>
   */
  private static final class RandomInteger extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        Random tlr = engine.getRandom();
        return randomBigInteger(BigInteger.ONE, false, tlr);
      }
      if (ast.isAST2() && ast.arg2().isEmptyList() && !ast.arg1().isEmptyList()) {
        // the empty dimensions {} draw one number
        return engine.evaluate(F.unaryAST1(S.RandomInteger, ast.arg1()));
      }
      if (ast.arg1().isDiscreteDistribution() && isRandomVariate(ast.arg1())) {
        // RandomInteger(dist) and RandomInteger(dist, spec) are the legacy forms of RandomVariate
        return randomVariate(ast, engine);
      }

      if (ast.arg1().isList2()) {
        int min = ast.arg1().first().toIntDefault();
        int max = ast.arg1().second().toIntDefault();
        if (F.isPresent(min) && F.isPresent(max)) {
          if (min >= max) {
            int temp = min;
            min = max;
            max = temp;
            if (min == max) {
              return F.ZZ(min);
            }
          }
          if (max == Integer.MAX_VALUE) {
            return randomBigIntegerRange(ast, engine);
          }
          Random tlr = engine.getRandom();
          if (ast.isAST2()) {
            IExpr arg2 = ast.arg2();
            if (arg2.isList()) {
              // n1 x n2 x n3 ... array
              int[] dimension = Validate.checkListOfInts(ast, arg2, 0, Integer.MAX_VALUE, engine);
              if (dimension == null || dimension.length == 0) {
                return F.NIL;
              }
              final int min2 = min;
              final int max2 = max;
              return Tensors.build(() -> F.ZZ(tlr.nextInt((max2 - min2) + 1) + min2), dimension);
            }
            int size = arg2.toIntDefault();
            if (size >= 0) {
              final int minimum = min;
              final int randomBound = (max - minimum) + 1;
              return F.mapRange(0, size, i -> F.ZZ(tlr.nextInt(randomBound) + minimum));
            }
            return F.NIL;
          }
          return F.ZZ(tlr.nextInt((max - min) + 1) + min);
        }
        return randomBigIntegerRange(ast, engine);
      }
      if (ast.arg1().isInteger()) {
        // RandomInteger(100) gives an integer between 0 and 100
        final Random tlr = engine.getRandom();
        BigInteger upperLimit = ((IInteger) ast.arg1()).toBigNumerator();
        final boolean negative;
        if (upperLimit.signum() < 0) {
          upperLimit = upperLimit.negate();
          negative = true;
        } else {
          negative = false;
        }
        if (ast.isAST2() && !ast.arg2().isEmptyList()) {
          IExpr arg2 = ast.arg2();
          if (arg2.isList()) {
            // n1 x n2 x n3 ... array
            int[] dimension = Validate.checkListOfInts(ast, arg2, 0, Integer.MAX_VALUE, engine);
            if (dimension == null) {
              return F.NIL;
            }
            final BigInteger upperLimit2 = upperLimit;
            final boolean negative2 = negative;
            return Tensors.build(() -> randomBigInteger(upperLimit2, negative2, tlr), dimension);
          }
          int size = arg2.toIntDefault();
          if (size >= 0) {
            BigInteger limit = upperLimit;
            return F.mapRange(0, size, i -> randomBigInteger(limit, negative, tlr));
          }

        } else {
          return randomBigInteger(upperLimit, negative, tlr);
        }
      }

      return F.NIL;
    }

    /**
     * <code>RandomInteger({min, max})</code>, <code>RandomInteger({min, max}, n)</code> and
     * <code>RandomInteger({min, max}, {n1, n2, ...})</code> for bounds which aren't both machine
     * integers.
     */
    private @AllowNIL IExpr randomBigIntegerRange(final IAST ast, EvalEngine engine) {
      IExpr lower = ast.arg1().first();
      IExpr upper = ast.arg1().second();
      if (!lower.isInteger() || !upper.isInteger()) {
        return F.NIL;
      }
      BigInteger min = ((IInteger) lower).toBigNumerator();
      BigInteger max = ((IInteger) upper).toBigNumerator();
      if (min.compareTo(max) > 0) {
        BigInteger temp = min;
        min = max;
        max = temp;
      }
      final BigInteger minimum = min;
      final BigInteger range = max.subtract(min);
      final Random tlr = engine.getRandom();
      if (ast.isAST1()) {
        return F.ZZ(randomBigIntegerValue(range, tlr).add(minimum));
      }
      IExpr arg2 = ast.arg2();
      if (arg2.isList()) {
        // n1 x n2 x n3 ... array
        int[] dimension = Validate.checkListOfInts(ast, arg2, 0, Integer.MAX_VALUE, engine);
        if (dimension == null) {
          return F.NIL;
        }
        checkElementCount(dimension);
        return Tensors.build(() -> F.ZZ(randomBigIntegerValue(range, tlr).add(minimum)),
            dimension);
      }
      int size = arg2.toIntDefault();
      if (size >= 0) {
        checkElementCount(new int[] {size});
        return F.mapRange(0, size, i -> F.ZZ(randomBigIntegerValue(range, tlr).add(minimum)));
      }
      return F.NIL;
    }

    private IExpr randomBigInteger(BigInteger upperLimit, boolean negative, Random tlr) {
      BigInteger r = randomBigIntegerValue(upperLimit, tlr);
      return F.ZZ(negative ? r.negate() : r);
    }

    /** A uniformly distributed random integer from <code>0</code> to <code>upperLimit</code>. */
    private static BigInteger randomBigIntegerValue(BigInteger upperLimit, Random tlr) {
      BigInteger r;
      final int nlen = upperLimit.bitLength();
      do {
        r = new BigInteger(nlen, tlr);
      } while (r.compareTo(upperLimit) > 0);
      return r;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  private static final class RandomPermutation extends AbstractFunctionEvaluator {

    /**
     * Throws {@link ASTElementLimitExceeded} if <code>count</code> is an integer greater than the
     * number of elements an expression may have.
     */
    private static void checkCount(IExpr count) {
      if (count.isInteger() && ((IInteger) count).isGT(F.ZZ(Config.MAX_AST_SIZE))) {
        long requested = count.toLongDefault();
        ASTElementLimitExceeded.throwIt(requested > 0 ? requested : Long.MAX_VALUE);
      }
    }

    /** The cycles of a uniformly distributed random permutation of <code>d</code> points. */
    private static IExpr randomPermutation(int d, EvalEngine engine) {
      engine.checkTimeLimit();
      if (d == 0) {
        return F.Cycles(F.CEmptyList);
      }
      IAST randomVariate = F.RandomVariate(F.UniformDistribution(F.list(F.C0, F.C1)), F.ZZ(d));
      IExpr ordering = S.Ordering.of(engine, randomVariate);
      return S.PermutationCycles.of(engine, ordering);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      if (!(ast.arg1().isInteger() && !ast.arg1().isNegative())
          && !(ast.arg1().isAST() && ast.arg1().head().toString().endsWith("Group"))) {
        // `1` is not a valid group.
        return Errors.printMessage(S.RandomPermutation, "grp", F.list(ast.arg1()), engine);
      }

      checkCount(ast.arg1());
      int d = ast.arg1().toIntDefault();
      if (d >= 0) {
        if (ast.isAST1()) {
          // one permutation
          return randomPermutation(d, engine);
        }
        checkCount(ast.arg2());
        int n = ast.arg2().toIntDefault();
        if (n >= 0) {
          // a list of n independent permutations
          return F.mapRange(0, n, i -> randomPermutation(d, engine));
        }
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class RandomPrime extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      boolean parametersChecked = false;
      BigInteger TWO = BigInteger.valueOf(2L);
      BigInteger lowerLimit = TWO;
      BigInteger upperLimit = BigInteger.ONE;
      if (arg1.isInteger()) {
        upperLimit = ((IInteger) arg1).toBigNumerator();
        if (upperLimit.compareTo(TWO) < 0) {
          // Positive integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "intp", ast, 1, engine);
        }
        if (upperLimit.compareTo(TWO) < 0) {
          // There are no primes in the specified interval.
          return Errors.printMessage(ast.topHead(), "noprime", F.CEmptyList, engine);
        }
        parametersChecked = true;
      } else if (arg1.isList2() && arg1.first().isInteger() && arg1.second().isInteger()) {
        lowerLimit = ((IInteger) arg1.first()).toBigNumerator();
        upperLimit = ((IInteger) arg1.second()).toBigNumerator();
        if (lowerLimit.compareTo(TWO) < 0) {
          // Positive integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "intp", ast, 1, engine);
        }
        if (upperLimit.compareTo(TWO) < 0) {
          // Positive integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "intp", ast, 1, engine);
        }
        if (upperLimit.compareTo(lowerLimit) < 0) {
          // There are no primes in the specified interval.
          return Errors.printMessage(ast.topHead(), "noprime", F.CEmptyList, engine);
        }
        if (!MachinePrime.isProbablePrime(lowerLimit, 32)
            && upperLimit.compareTo(lowerLimit.nextProbablePrime()) < 0) {
          // There are no primes in the specified interval.
          return Errors.printMessage(ast.topHead(), "noprime", F.CEmptyList, engine);
        }
        parametersChecked = true;
      } else {
        // Positive integer expected at position `2` in `1`.
        Errors.printPositionMessage(ast.topHead(), "intp", ast, 1, engine);
        return F.NIL;
      }
      if (parametersChecked) {
        try {
          if (ast.isAST2()) {
            int[] dimension = Validate.checkDimension(ast, ast.arg2(), engine);
            if (dimension == null) {
              return F.NIL;
            }
            final BigInteger lowLimit = lowerLimit;
            final BigInteger highLimit = upperLimit;
            return Tensors.build(() -> randomPrime(lowLimit, highLimit, engine), dimension);
          }
          return randomPrime(lowerLimit, upperLimit, engine);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // There are no primes in the specified interval.
          return Errors.printMessage(ast.topHead(), "noprime", F.CEmptyList, engine);
        }
      }
      return F.NIL;
    }

    private static IExpr randomPrime(BigInteger lowerLimit, BigInteger upperLimit,
        EvalEngine engine) {

      if (MachinePrime.isProbablePrime(lowerLimit, 32)
          && upperLimit.compareTo(lowerLimit.nextProbablePrime()) < 0) {
        return F.ZZ(lowerLimit);
      }

      final int llen = lowerLimit.bitLength();
      final int ulen = upperLimit.bitLength();
      Random tlr = engine.getRandom();
      BigInteger randomNumber;
      long counter = 0;
      do {
        int blen = boundedNextInt(tlr, llen, ulen + 1);
        randomNumber = new BigInteger(blen, 32, tlr);
        if (counter++ > 100000) {
          randomNumber = lowerLimit.nextProbablePrime();
          break;
        }

      } while (randomNumber.compareTo(upperLimit) > 0 || randomNumber.compareTo(lowerLimit) < 0);
      return F.ZZ(randomNumber);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   *
   *
   * <pre>
   * RandomReal()
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create a random number between <code>0.0</code> and <code>1.0</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; RandomReal( )
   * 0.53275
   * </pre>
   */
  private static final class RandomReal extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, IAST originalAST) {
      if (argSize >= 0 && argSize < ast.size()) {
        ast = ast.copyUntil(argSize + 1);
      }
      if (ast.isAST2() && ast.arg2().isEmptyList()) {
        // the empty dimensions {} draw one number
        return engine.evaluate(originalAST.removeAtCopy(2));
      }
      if (ast.argSize() >= 1 && ast.argSize() <= 2 && ast.arg1().isContinuousDistribution()
          && isRandomVariate(ast.arg1())) {
        // RandomReal(dist) and RandomReal(dist, spec) are the legacy forms of RandomVariate
        return randomVariate(ast, engine);
      }
      final int digits = workingPrecisionDigits(options[0]);
      if (digits < 0) {
        return F.NIL;
      }
      if (digits > 0) {
        final IExpr range = ast.argSize() >= 1 ? ast.arg1() : F.C1;
        final IExpr min = exactBound(range.isList2() ? range.first() : F.C0, engine);
        final IExpr max = exactBound(range.isList2() ? range.second() : range, engine);
        return randomArray(ast, ast.isAST2() ? ast.arg2() : F.NIL,
            () -> engine.evaluate(F.N(randomBetween(min, max, digits, engine), F.ZZ(digits))),
            engine);
      }

      if (ast.isAST0()) {
        // RandomReal() gives a double value between 0.0 and 1.0
        Random tlr = engine.getRandom();
        double r = tlr.nextDouble();
        return F.num(r);
      } else {
        IExpr arg1 = ast.arg1();
        if (ast.isAST1()) {
          return randomReal(arg1, engine);
        } else if (ast.isAST2()) {
          if (ast.arg2().isList()) {
            if (ast.arg2().argSize() == 1) {
              int n = ast.arg2().first().toIntDefault();
              if (n < 0) {
                return F.NIL;
              }
              return randomASTRealVector(arg1, n, engine);
            }
            IAST list = (IAST) ast.arg2();
            int[] dimension = Validate.checkListOfInts(ast, list, 0, Integer.MAX_VALUE, engine);
            if (dimension == null) {
              return F.NIL;
            }
            return Tensors.build(() -> randomReal(arg1, engine), dimension);
          }
          int n = ast.arg2().toIntDefault();
          if (n >= 0) {
            return randomASTRealVector(arg1, n, engine);
          }
        }
      }
      return F.NIL;
    }

    private static IExpr randomReal(IExpr arg1, EvalEngine engine) {
      if (arg1.isList2()) {
        double min = engine.evalDouble(arg1.first());
        double max = engine.evalDouble(arg1.second());
        if (min >= max) {
          double temp = min;
          min = max;
          max = temp;
          if (min == max) {
            return F.num(min);
          }
        }

        Random tlr = engine.getRandom();
        return F.num(boundedNextDouble(tlr, min, max));
      } else {
        boolean isNegative = false;
        double max = engine.evalDouble(arg1);
        if (max < 0) {
          isNegative = true;
          max = Math.abs(max);
        }
        if (F.isZero(max)) {
          return F.CD0;
        }
        Random tlr = engine.getRandom();
        double nextDouble = boundedNextDouble(tlr, max);
        if (isNegative) {
          nextDouble *= -1;
        }
        return F.num(nextDouble);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    private static IExpr randomASTRealVector(final IExpr arg1, int n, EvalEngine engine) {

      if (Config.MAX_AST_SIZE < n) {
        ASTElementLimitExceeded.throwIt(n);
      }
      Random tlr = engine.getRandom();
      double[] array = new double[n];
      if (arg1.isList2()) {
        double min = engine.evalDouble(arg1.first());
        double max = engine.evalDouble(arg1.second());
        if (min >= max) {
          double temp = min;
          min = max;
          max = temp;
          if (min == max) {
            return F.num(min);
          }
        }
        for (int i = 0; i < array.length; i++) {
          array[i] = boundedNextDouble(tlr, min, max);
        }

      } else {
        if (arg1.isAST()) {
          IAST dist = (IAST) arg1;
          if (dist.head().isSymbol()) {
            ISymbol head = (ISymbol) dist.head();
            if (head instanceof IBuiltInSymbol) {
              IEvaluator evaluator = ((IBuiltInSymbol) head).getEvaluator();
              if (evaluator instanceof IRandomVariate) {
                // TODO refactor/optimize call
                return S.RandomVariate.ofNIL(engine, arg1, F.ZZ(n));
              }
            }
          }
        }
        boolean isNegative = false;
        double max = engine.evalDouble(arg1);
        if (max < 0) {
          isNegative = true;
          max = Math.abs(max);
        }
        for (int i = 0; i < array.length; i++) {
          if (F.isZero(max)) {
            continue;
          }
          array[i] = boundedNextDouble(tlr, max);
          if (isNegative) {
            array[i] *= -1.0;
          }
        }
      }
      return new ASTRealVector(array, false);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      IBuiltInSymbol[] optionKeys = new IBuiltInSymbol[] {S.WorkingPrecision};
      IExpr[] optionValues = new IExpr[] {S.Automatic};
      setOptions(newSymbol, optionKeys, optionValues);
    }
  }

  /**
   *
   *
   * <pre>
   * RandomSample(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * a random permutation of the elements of <code>list</code>.
   *
   * </blockquote>
   *
   * <pre>
   * RandomSample(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * a sample of <code>n</code> of the elements, drawn <b>without replacement</b>: no element is
   * sampled twice, and each is sampled with equal probability. There is no answer to give when
   * <code>n</code> is larger than the number of elements, so that is reported rather than
   * shortened - use <code>UpTo(n)</code> to ask for as many as are available.
   *
   * </blockquote>
   *
   * <pre>
   * RandomSample(list, UpTo(n))
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * a sample of <code>n</code> of the elements, or of as many as there are.
   *
   * </blockquote>
   *
   * <pre>
   * RandomSample({w1, w2, ...} -&gt; {e1, e2, ...}, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * a sample drawn by the elements' weights: each draw takes an element with probability
   * proportional to its weight among those left, and that element is then gone. An element of
   * weight <code>0</code> is drawn only once nothing with weight remains.
   *
   * </blockquote>
   *
   * <pre>
   * RandomSample(i;;j;;k, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * a sample of the <code>Span</code> from <code>i</code> to <code>j</code> in steps of
   * <code>k</code>.
   *
   * </blockquote>
   *
   * <p>
   * A dataset is sampled by its rows and gives a dataset back. The draw is made through the
   * engine's own generator, so <code>SeedRandom</code> governs it - including the generator
   * <code>SeedRandom</code>'s <code>Method</code> option selects.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SeedRandom(1); RandomSample({a,b,c,d})
   * {d,a,b,c}
   *
   * &gt;&gt; SeedRandom(1); RandomSample({a,b,c,d}, 2)
   * {d,a}
   *
   * &gt;&gt; SeedRandom(1); RandomSample({1,2,3}, UpTo(10))
   * {2,3,1}
   *
   * &gt;&gt; SeedRandom(1); RandomSample(1;;10;;2, 3)
   * {5,7,3}
   *
   * &gt;&gt; SeedRandom(1); RandomSample({1,2,3}-&gt;{a,b,c}, 2)
   * {c,b}
   * </pre>
   */
  private static final class RandomSample extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IAST weights = null;
      if (arg1.isRuleAST()) {
        // "RandomSample[{w1,w2,…}->{e1,e2,…},n]" - the elements with the weights to draw them by
        if (!arg1.first().isList()
            || (!arg1.second().isList() && !arg1.second().isAssociation())
            || arg1.first().argSize() != arg1.second().argSize()) {
          return F.NIL;
        }
        weights = (IAST) arg1.first();
        arg1 = arg1.second();
      } else if (arg1.isAST(S.Span)) {
        // "RandomSample[i;;j;;k, n] may be used to sample the Span from i to j in steps of k"
        arg1 = spanAsList((IAST) arg1, engine);
      }
      if (arg1.isAssociation()) {
        // a sample of the rules of the association is an association again
        IExpr rules = ((IAssociation) arg1).normal(false);
        IExpr sample =
            evaluate(ast.setAtCopy(1, weights == null ? rules : F.Rule(weights, rules)), engine);
        return sample.isList() ? F.assoc((IAST) sample) : F.NIL;
      }
      if (!arg1.isList() && !arg1.isDataset()) {
        return F.NIL;
      }
      final int available =
          arg1.isDataset() ? ((IASTDataset) arg1).rowCount() : ((IAST) arg1).argSize();
      int n = available;
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        // "RandomSample[{e1,e2,…},UpTo[n]] gives a sample of n of the ei, or as many as are
        // available" - so UpTo is the one form that may ask for more than there is
        boolean upTo = arg2.isAST(S.UpTo, 2);
        IExpr count = upTo ? arg2.first() : arg2;
        if (upTo && count.isInfinity()) {
          n = available;
        } else {
          int requested = count.toIntDefault();
          if (requested < 0) {
            return F.NIL;
          }
          if (upTo) {
            n = Math.min(requested, available);
          } else {
            if (requested > available) {
              // The elements of `1` are not compatible with the sample size `2`.
              return Errors.printMessage(ast.topHead(), "smplen", F.List(ast.arg1(), arg2), engine);
            }
            n = requested;
          }
        }
      }
      if (arg1.isDataset()) {
        // the rows of the dataset, and a dataset back - the implementation is in
        // matheclipse-dataset and is reached through the interface core owns
        return ((IASTDataset) arg1).randomSample(n, engine.getRandom());
      }
      if (weights != null) {
        return weightedShuffle(weights, (IAST) arg1, n, engine.getRandom());
      }
      return shuffle((IAST) arg1, n, engine.getRandom());
    }

    /**
     * A sample drawn by the elements' weights and still without replacement: each draw takes an
     * element with probability proportional to its weight <b>among those left</b>, and that element
     * is then gone. Through the engine's own generator, so that <code>SeedRandom</code> governs a
     * weighted draw exactly as it governs a plain one.
     *
     * @return {@link F#NIL} when the weights are not usable - not all numbers, or one of them
     *         negative or not finite
     */
    private static @AllowNIL IExpr weightedShuffle(IAST weightList, IAST items, int n, Random random) {
      final int len = items.argSize();
      double[] weights = RandomChoice.WeightedSampler.relativeWeights(weightList);
      if (weights == null || weights.length != len) {
        return F.NIL;
      }
      double max = 0.0;
      for (int i = 0; i < len; i++) {
        if (!(weights[i] >= 0.0) || Double.isInfinite(weights[i])) {
          return F.NIL;
        }
        max = Math.max(max, weights[i]);
      }
      if (max > 0.0) {
        // relative to the largest weight the totals stay below the number of weights
        for (int i = 0; i < len; i++) {
          weights[i] /= max;
        }
      }
      boolean[] taken = new boolean[len];
      IASTAppendable result = items.copyHead(n);
      for (int draw = 0; draw < n; draw++) {
        double total = 0.0;
        int remaining = 0;
        int last = -1;
        for (int i = 0; i < len; i++) {
          if (!taken[i]) {
            total += weights[i];
            remaining++;
            last = i;
          }
        }
        int chosen = -1;
        if (total > 0.0) {
          double point = random.nextDouble() * total;
          double sum = 0.0;
          for (int i = 0; i < len; i++) {
            if (taken[i]) {
              continue;
            }
            sum += weights[i];
            if (point < sum) {
              chosen = i;
              break;
            }
          }
          if (chosen < 0) {
            // the accumulated sum can fall a rounding short of the total
            chosen = last;
          }
        } else {
          // every weight left is zero, so nothing tells the remaining elements apart and they are
          // drawn evenly - the alternative would be to refuse a sample the caller can still have
          int k = random.nextInt(remaining);
          for (int i = 0; i < len; i++) {
            if (!taken[i] && k-- == 0) {
              chosen = i;
              break;
            }
          }
        }
        taken[chosen] = true;
        result.append(items.get(chosen + 1));
      }
      return result;
    }

    /**
     * The integers a <code>Span</code> runs over, as a list, or {@link F#NIL} when the span is not
     * one of concrete integers - <code>1;;10;;2</code> is <code>{1,3,5,7,9}</code>.
     */
    private static @AllowNIL IExpr spanAsList(IAST span, EvalEngine engine) {
      if (span.size() < 3) {
        return F.NIL;
      }
      IExpr from = span.arg1();
      IExpr to = span.arg2();
      IExpr step = span.size() > 3 ? span.arg3() : F.C1;
      if (!from.isInteger() || !to.isInteger() || !step.isInteger() || step.isZero()) {
        return F.NIL;
      }
      IExpr range = engine.evaluate(F.Range(from, to, step));
      return range.isList() ? range : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    public static IAST shuffle(IAST list, int n, Random random) {
      final int len = list.argSize();

      // Shuffle indices.
      final int[] indexList = shuffledIndices(len, random);

      if (n < len) {
        IASTAppendable result = list.copyHead(n);
        for (int j = 0; j < n; j++) {
          result.append(list.get(indexList[j] + 1));
        }
        return result;
      }
      // Create shuffled list.
      return list.copy().setArgs(1, len + 1, i -> list.get(indexList[i - 1] + 1));
    }
  }

  private static final class SeedRandom extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      long seedValue = ast.arg1().toLongDefault();
      if (seedValue <= 0L) {
        // Non-negative machine-sized integer expected at position `2` in `1`.
        return Errors.printPositionMessage(ast.topHead(), "intnm", ast, 1, engine);
      }
      if (ast.isAST2() && ast.arg2().isEmptyList()) {
        // an empty list of options
        engine.setSeed(seedValue);
        return F.ZZ(seedValue);
      }
      if (ast.isAST2()) {
        // "A Method option to SeedRandom can be given to specify the pseudorandom generator used"
        if (!ast.arg2().isRuleAST() && !ast.arg2().isList1()) {
          // Options expected (instead of `1`) beyond position `2` in `3`. An option must be a
          // rule or a list of rules.
          return Errors.printNonOption(ast.topHead(), ast, 2, 1, engine);
        }
        if (!OptionTable.checkOptions(ast, 2, engine)) {
          return F.NIL;
        }
        IExpr option = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
        Random generator = generatorFor(option.second());
        if (generator != null) {
          engine.setRandom(generator);
        }
        // a method which names a generator there is none of here - "MKL", "ExtendedCA", a list
        // with the settings of one - seeds the generator in use: the call is made for its seed
      }
      // through the engine, which replaces a generator that cannot be reseeded
      engine.setSeed(seedValue);
      return F.ZZ(seedValue);
    }

    /**
     * The generator a <code>Method</code> names, or <code>null</code> when it names none of them.
     *
     * <p>
     * <code>"Legacy"</code> and <code>"Congruential"</code> are the linear congruential generator
     * of {@link Random}, which is what every random built-in draws from unless this says otherwise.
     * The reference lists further methods - <code>"ExtendedCA"</code>, <code>"MKL"</code>,
     * <code>"Rule30CA"</code> - which have no counterpart here; the caller seeds the generator
     * in use for them.
     */
    private static Random generatorFor(IExpr method) {
      if (!method.isString()) {
        return null;
      }
      String name = method.toString();
      if (name.equalsIgnoreCase("MersenneTwister")) {
        return new GeneratorRandom(new org.hipparchus.random.MersenneTwister());
      }
      if (name.equalsIgnoreCase("Legacy") || name.equalsIgnoreCase("Congruential")) {
        return new Random();
      }
      return null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.Method, S.Automatic)));
    }
  }

  /**
   * A {@link Random} that draws from one of hipparchus's generators, so that the built-ins - all of
   * which ask the engine for a <code>Random</code> - can be pointed at a different one.
   *
   * <p>
   * Only {@code next(int)} is overridden, and deliberately: every other method of
   * <code>Random</code> is defined in terms of it, so the distributions stay the ones
   * <code>Random</code> documents and only the stream of bits changes.
   */
  /**
   * The engine's generator as a hipparchus {@link org.hipparchus.random.RandomGenerator}, for
   * samplers built on hipparchus distributions. Those would otherwise draw from a generator of
   * their own making, which <code>SeedRandom</code> cannot reach.
   *
   * @param random the generator of {@link EvalEngine#getRandom()}
   */
  public static org.hipparchus.random.RandomGenerator hipparchusGenerator(Random random) {
    if (random instanceof GeneratorRandom) {
      return ((GeneratorRandom) random).generator;
    }
    return new org.hipparchus.random.JDKRandomGenerator(random);
  }

  /**
   * A hipparchus {@link org.hipparchus.random.RandomDataGenerator} drawing from the engine's
   * generator, so that <code>SeedRandom</code> makes its deviates reproducible.
   *
   * @param random the generator of {@link EvalEngine#getRandom()}
   */
  public static org.hipparchus.random.RandomDataGenerator randomDataGenerator(Random random) {
    return org.hipparchus.random.RandomDataGenerator.of(hipparchusGenerator(random));
  }

  /**
   * A copy of the generator in its current state: the same kind of generator, which draws the
   * same numbers as <code>random</code> would draw next. A generator which cannot be serialized is
   * not copied; a new {@link Random} takes its place.
   *
   * <p>
   * <code>BlockRandom</code> evaluates with such a copy, and <code>ParallelTable</code> gives one to
   * each of its kernels.
   *
   * @param random the generator of {@link EvalEngine#getRandom()}
   */
  public static Random copyGenerator(Random random) {
    try {
      java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
      try (java.io.ObjectOutputStream out = new java.io.ObjectOutputStream(bytes)) {
        out.writeObject(random);
      }
      try (java.io.ObjectInputStream in =
          new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
        return (Random) in.readObject();
      }
    } catch (Exception e) {
      return new Random();
    }
  }

  private static final class GeneratorRandom extends Random {
    private static final long serialVersionUID = 1L;

    private final org.hipparchus.random.RandomGenerator generator;

    GeneratorRandom(org.hipparchus.random.RandomGenerator generator) {
      this.generator = generator;
    }

    @Override
    protected int next(int bits) {
      return generator.nextInt() >>> (32 - bits);
    }

    @Override
    public synchronized void setSeed(long seed) {
      // called by Random's own constructor, before the field is assigned
      if (generator != null) {
        generator.setSeed(seed);
      }
    }
  }

  /**
   * The numbers <code>0..len-1</code> in a random order.
   *
   * <p>
   * Through the engine's own generator, which is what <code>SeedRandom</code> seeds. This used to
   * be <code>MathArrays.shuffle</code>, whose generator is hipparchus's and which
   * <code>SeedRandom</code> therefore did not reach - so <code>RandomSample</code> was the one
   * function in this file that could not be made reproducible, while <code>RandomInteger</code>,
   * <code>RandomReal</code> and the rest could.
   *
   * <p>
   * Shared with <code>matheclipse-dataset</code>, so that sampling the rows of a dataset and
   * sampling a list of the same rows are the same operation rather than two that happen to agree.
   */
  public static int[] shuffledIndices(int len, Random random) {
    final int[] indexList = new int[len];
    for (int i = 0; i < len; i++) {
      indexList[i] = i;
    }
    // Fisher-Yates
    for (int i = len - 1; i > 0; i--) {
      int j = random.nextInt(i + 1);
      int swap = indexList[i];
      indexList[i] = indexList[j];
      indexList[j] = swap;
    }
    return indexList;
  }

  public static void initialize() {
    Initializer.init();
  }

  private RandomFunctions() {}
}
