package org.matheclipse.core.builtin;

import org.apfloat.Apfloat;
import java.util.function.Function;
import org.hipparchus.special.Beta;
import org.hipparchus.special.Gamma;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.ICDF;
import org.matheclipse.core.interfaces.statistics.ICovariance;
import org.matheclipse.core.interfaces.statistics.IContinuousDistribution;
import org.matheclipse.core.interfaces.statistics.IDiscreteDistribution;
import org.matheclipse.core.interfaces.statistics.IIntegerDistribution;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.core.interfaces.statistics.IPDF;
import org.matheclipse.core.interfaces.statistics.IStatistics;
import org.matheclipse.core.parser.ExprParser;
import org.matheclipse.core.parser.ExprParserFactory;
import org.matheclipse.parser.client.ParserConfig;

/**
 * Distributions whose properties have closed forms, each given by formula templates.
 *
 * <p>
 * A template is an expression in relaxed syntax in the parameters <code>#1, #2, ...</code> of the
 * distribution and the variable <code>x</code>: the value in <code>PDF</code> and
 * <code>CDF</code>, the probability in <code>InverseCDF</code>. <code>RandomVariate</code> samples
 * through the <code>InverseCDF</code>.
 */
public final class ClosedFormDistributions {

  private ClosedFormDistributions() {}

  // ---------------------------------------------------------------- templates

  /** A formula template, parsed on first use. */
  static final class Template {
    private final String source;
    private IExpr body;
    private ISymbol variable;

    Template(String source) {
      this.source = source;
    }

    /**
     * The template with the parameters <code>#i</code> replaced by <code>parameters[i-1]</code> and
     * <code>x</code> by <code>value</code>.
     */
    IExpr instantiate(IExpr[] parameters, IExpr value) {
      parse();
      IExpr withParameters =
          body.replaceAll(e -> parameterOf(e, parameters)).orElse(body);
      return F.subst(withParameters, variable, value);
    }

    /** The parameter a slot <code>#i</code> stands for, or {@link F#NIL} for anything else. */
    @AllowNIL
    private static IExpr parameterOf(IExpr e, IExpr[] parameters) {
      if (e.isAST(S.Slot, 2)) {
        int i = e.first().toIntDefault(0);
        if (i >= 1 && i <= parameters.length) {
          return parameters[i - 1];
        }
      }
      return F.NIL;
    }

    /** The built-in symbol of a lower case name, or {@link F#NIL}. */
    @AllowNIL
    private static IExpr systemSymbol(IExpr e) {
      if (e.isSymbol() && !e.isBuiltInSymbol()) {
        String name = AST2Expr.PREDEFINED_SYMBOLS_MAP.get(((ISymbol) e).getSymbolName());
        if (name != null) {
          ISymbol symbol = Context.SYSTEM.get(name);
          if (symbol != null) {
            return symbol;
          }
        }
      }
      return F.NIL;
    }

    private synchronized void parse() {
      if (body == null) {
        // {x, k, j, template}: the symbols are read in the same parse as the template
        EvalEngine engine = EvalEngine.get();
        ExprParser parser =
            new ExprParser(engine, ExprParserFactory.RELAXED_STYLE_FACTORY, true, false, true);
        // the names which aren't built-in, such as the lower case names without lower case
        // symbols, are created in a context of their own instead of the user's context
        org.matheclipse.core.expression.ContextPath userPath = engine.getContextPath();
        IAST parsed;
        try {
          engine.setContextPath(new org.matheclipse.core.expression.ContextPath(
              new Context("ClosedFormTemplate`"), userPath));
          parsed = (IAST) parser.parse("{x,k,j," + source + "}");
        } finally {
          engine.setContextPath(userPath);
        }
        if (!ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
          // the relaxed parser reads the names in lower case; without lower case symbols the
          // system context knows them only under their own spelling
          parsed = (IAST) parsed.replaceAll(Template::systemSymbol).orElse(parsed);
        }
        // symbols of their own for the variable x and the indices k, j of sums and products, so
        // that a parameter with one of these names stays a parameter
        ISymbol dummy = F.Dummy("x");
        IExpr template = F.subst(parsed.arg4(), parsed.arg1(), dummy);
        template = F.subst(template, parsed.arg2(), F.Dummy("k"));
        body = F.subst(template, parsed.arg3(), F.Dummy("j"));
        variable = dummy;
      }
    }
  }

  /** The formulas of a distribution; a missing one leaves its property unevaluated. */
  static final class Formulas {
    /** The parameters of a call, or {@code null} if it is no distribution of this kind. */
    Function<IAST, IExpr[]> parameters;
    int minArgs;
    int maxArgs;
    /** Two allowed numbers of arguments with others between them, or {@code null}. */
    int[] argumentCounts;
    /** The distribution with its default parameters written out, or {@code null}. */
    Function<IAST, IExpr> fullForm;
    /**
     * Whether a value of the variable is put into the templates before they are evaluated, for
     * templates whose sums are only worth evaluating for a number.
     */
    boolean substituteFirst;
    /** Whether the moment formulas apply to the parameters; by default always. */
    java.util.function.Predicate<IExpr[]> momentsApply = p -> true;
    Template assumptions;
    Template pdf;
    /** The density if the last parameter is the probability 1, or {@code null}. */
    Template certainPdf;
    Template cdf;
    Template quantile;
    Template mean;
    Template median;
    Template variance;
    Template skewness;
    /** The probability generating function <code>E(x^X)</code> of a discrete distribution. */
    Template generatingFunction;

    Formulas(int minArgs, int maxArgs) {
      this.minArgs = minArgs;
      this.maxArgs = maxArgs;
      this.parameters = ast -> ast.argSize() == minArgs ? arguments(ast) : null;
    }

    Formulas substituteFirst() {
      substituteFirst = true;
      return this;
    }

    Formulas momentsApply(java.util.function.Predicate<IExpr[]> condition) {
      momentsApply = condition;
      return this;
    }

    /** The canonical form of a distribution whose default parameters are written out. */
    Formulas fullForm(Function<IAST, IExpr> form) {
      fullForm = form;
      return this;
    }

    Formulas argumentCounts(int first, int second) {
      argumentCounts = new int[] {first, second};
      return this;
    }

    Formulas parameters(Function<IAST, IExpr[]> extractor) {
      this.parameters = extractor;
      return this;
    }

    Formulas assumptions(String s) {
      assumptions = new Template(s);
      return this;
    }

    Formulas pdf(String s) {
      pdf = new Template(s);
      return this;
    }

    /** The density if the last parameter is the probability 1: <code>pdf</code> has 0^0 there. */
    Formulas certainPdf(String s) {
      certainPdf = new Template(s);
      return this;
    }

    Formulas cdf(String s) {
      cdf = new Template(s);
      return this;
    }

    Formulas quantile(String s) {
      quantile = new Template(s);
      return this;
    }

    Formulas mean(String s) {
      mean = new Template(s);
      return this;
    }

    Formulas median(String s) {
      median = new Template(s);
      return this;
    }

    Formulas variance(String s) {
      variance = new Template(s);
      return this;
    }

    Formulas skewness(String s) {
      skewness = new Template(s);
      return this;
    }

    Formulas generatingFunction(String s) {
      generatingFunction = new Template(s);
      return this;
    }
  }

  /**
   * Whether the assumptions on the parameters of <code>dist</code> are <code>False</code>; then
   * the message <code>bprm</code> is printed.
   */
  private static boolean invalidParameters(IAST dist, IExpr assumptions) {
    if (assumptionsFail(assumptions)) {
      // The parameters of distribution `1` are not valid. Use DistributionParameterAssumptions to
      // obtain the parameter assumptions.
      Errors.printMessage(dist.topHead(), "bprm", F.list(dist), EvalEngine.get());
      return true;
    }
    return false;
  }

  /** Whether the assumptions on the parameters of a distribution are <code>False</code>. */
  private static boolean assumptionsFail(IExpr assumptions) {
    return assumptions.isPresent() && EvalEngine.get().evaluate(assumptions).isFalse();
  }

  /** A distribution evaluated from its {@link Formulas}. */
  private abstract static class FormulaDistribution extends AbstractEvaluator
      implements ICDF, IPDF, IStatistics {
    final Formulas formulas;

    FormulaDistribution(Formulas formulas) {
      this.formulas = formulas;
    }

    /** The parameters of <code>dist</code>, or {@code null}. */
    IExpr[] parameters(IAST dist) {
      return dist.argSize() >= formulas.minArgs && dist.argSize() <= formulas.maxArgs
          ? formulas.parameters.apply(dist)
          : null;
    }

    /** The parameters of a distribution as finite doubles, or {@code null}. */
    double[] numericParameters(IExpr dist) {
      IExpr[] p = dist.isAST() ? parameters((IAST) dist) : null;
      if (p == null) {
        return null;
      }
      double[] d = new double[p.length];
      for (int i = 0; i < p.length; i++) {
        d[i] = p[i].evalfNaN();
        if (!Double.isFinite(d[i])) {
          return null;
        }
      }
      return d;
    }

    /** A template without the variable, or {@link F#NIL}. */
    @AllowNIL
    IExpr value(Template template, IAST dist) {
      IExpr[] p = parameters(dist);
      return template == null || p == null ? F.NIL : template.instantiate(p, F.NIL);
    }

    /** A template as a function of its variable, applied to <code>x</code>; or {@link F#NIL}. */
    @AllowNIL
    IExpr function(Template template, IAST dist, IExpr x) {
      IExpr[] p = parameters(dist);
      if (template == null || p == null) {
        return F.NIL;
      }
      if (formulas.substituteFirst && x.isPresent()) {
        return x.isList() ? ((IAST) x).map(v -> template.instantiate(p, v))
            : template.instantiate(p, x);
      }
      return callFunction(F.Function(template.instantiate(p, F.Slot1)), x);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int[] counts = formulas.argumentCounts;
      if (counts != null && ast.argSize() != counts[0] && ast.argSize() != counts[1]) {
        // `1` called with `2` arguments; `3` or `4` arguments are expected.
        return Errors.printMessage(ast.topHead(), "argt", F.List(ast.head(),
            F.ZZ(ast.argSize()), F.ZZ(counts[0]), F.ZZ(counts[1])), engine);
      }
      if (formulas.minArgs == 0 && ast.argSize() > 0 && ast.argSize() < formulas.maxArgs) {
        // the defaults or all parameters, as ExtremeValueDistribution() or (alpha, beta)
        return Errors.printArgMessage(ast, new int[] {formulas.maxArgs, formulas.maxArgs},
            engine);
      }
      if (formulas.minArgs > 0
          && (ast.argSize() < formulas.minArgs || ast.argSize() > formulas.maxArgs)) {
        return Errors.printArgMessage(ast, new int[] {formulas.minArgs, formulas.maxArgs},
            engine);
      }
      return formulas.fullForm == null ? F.NIL : formulas.fullForm.apply(ast);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return new int[] {formulas.minArgs, formulas.maxArgs};
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return value(formulas.assumptions, dist);
    }

    /** Parameters whose assumptions are <code>False</code> leave the properties unevaluated. */
    @Override
    public @AllowNIL IAST checkParameters(IAST dist) {
      return invalidParameters(dist, parameterAssumptions(dist)) ? F.NIL : dist;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      final boolean certain = formulas.certainPdf != null && dist.argSize() > 0
          && dist.last().isOne();
      return function(certain ? formulas.certainPdf : formulas.pdf, dist, x);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      return function(formulas.cdf, dist, x);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      return function(formulas.quantile, dist, q);
    }

    /** A moment formula, or {@link F#NIL} where the moment formulas don't apply. */
    @AllowNIL
    IExpr moment(Template template, IAST dist) {
      IExpr[] p = parameters(dist);
      return p != null && formulas.momentsApply.test(p) && checkParameters(dist).isPresent()
          ? value(template, dist)
          : F.NIL;
    }

    /**
     * The mean, or the variance, by <code>NExpectation</code> for inexact parameters without
     * closed moments; or {@link F#NIL}.
     */
    @AllowNIL
    IExpr numericMoment(IAST dist, boolean variance) {
      IExpr[] p = parameters(dist);
      if (p == null || formulas.momentsApply.test(p)) {
        return F.NIL;
      }
      boolean inexact = false;
      for (IExpr parameter : p) {
        if (!parameter.isString() && !parameter.isReal()) {
          return F.NIL;
        }
        inexact |= parameter.isInexactNumber();
      }
      if (!inexact) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      ISymbol x = F.Dummy("x");
      IExpr mean =
          engine.evaluate(F.binaryAST2(S.NExpectation, x, F.binaryAST2(S.Distributed, x, dist)));
      if (!mean.isReal() || !variance) {
        return mean.isReal() ? mean : F.NIL;
      }
      IExpr second = engine.evaluate(F.binaryAST2(S.NExpectation, F.Sqr(F.Subtract(x, mean)),
          F.binaryAST2(S.Distributed, x, dist)));
      return second.isReal() ? second : F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr mean = moment(formulas.mean, dist);
      return mean.isPresent() ? mean : numericMoment(dist, false);
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return value(formulas.median, dist);
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr variance = moment(formulas.variance, dist);
      return variance.isPresent() ? variance : numericMoment(dist, true);
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return moment(formulas.skewness, dist);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * A continuous distribution from its formulas. Without a quantile formula its
   * <code>InverseCDF</code> of a probability is found by bisection of the <code>CDF</code>, for
   * numeric parameters.
   */
  private static final class Continuous extends FormulaDistribution
      implements IContinuousDistribution {
    Continuous(Formulas formulas) {
      super(formulas);
    }

    /** Without a CDF formula the CDF of an inexact number integrates the PDF numerically. */
    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      if (formulas.cdf == null && formulas.pdf != null && x.isReal() && x.isInexactNumber()
          && numericParameters(dist) != null) {
        ISymbol t = F.Dummy("t");
        IExpr density = function(formulas.pdf, dist, t);
        if (density.isNIL()) {
          return F.NIL;
        }
        IExpr value = engine.evaluate(F.NIntegrate(density, F.list(t, F.CNInfinity, x)));
        return value.isReal() ? value : F.NIL;
      }
      return super.cdf(dist, x, engine);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      if (formulas.quantile != null || formulas.cdf == null || !q.isReal()) {
        return super.inverseCDF(dist, q, engine);
      }
      double probability = ((IReal) q).doubleValue();
      // a CDF which is no number fails the bracket below
      if (!(probability > 0.0 && probability < 1.0) || parameters(dist) == null) {
        return F.NIL;
      }
      double quantile = bisectQuantile(t -> {
        IExpr at = function(formulas.cdf, dist, F.num(t));
        return at.isNIL() ? Double.NaN : engine.evaluate(F.N(at)).evalfNaN();
      }, probability, engine);
      return Double.isNaN(quantile) ? F.NIL : F.num(quantile);
    }

    @Override
    public int status() {
      // Quantile and RandomVariate need one of these formulas
      return formulas.cdf == null && formulas.quantile == null //
          ? ImplementationStatus.PARTIAL_SUPPORT
          : ImplementationStatus.FULL_SUPPORT;
    }
  }

  /**
   * The <code>x</code> with <code>cdf(x) == probability</code>: a bracket around it, then bisection.
   *
   * @return {@link Double#NaN} if the CDF has no value or no bracket is found
   */
  static double bisectQuantile(java.util.function.DoubleUnaryOperator cdf, double probability,
      EvalEngine engine) {
    double lo = -1.0;
    double hi = 1.0;
    // a CDF without a value, as with symbolic parameters, has no bracket
    if (Double.isNaN(cdf.applyAsDouble(lo)) && Double.isNaN(cdf.applyAsDouble(hi))) {
      return Double.NaN;
    }
    for (int i = 0; i < 1100 && !(cdf.applyAsDouble(lo) <= probability); i++) {
      lo *= 2.0;
      engine.checkTimeLimit();
    }
    for (int i = 0; i < 1100 && !(cdf.applyAsDouble(hi) >= probability); i++) {
      hi *= 2.0;
      engine.checkTimeLimit();
    }
    if (!(cdf.applyAsDouble(lo) <= probability && cdf.applyAsDouble(hi) >= probability)) {
      return Double.NaN;
    }
    for (int i = 0; i < 200 && hi - lo > 1.0e-15 * Math.max(1.0, Math.abs(lo)); i++) {
      double mid = 0.5 * (lo + hi);
      double at = cdf.applyAsDouble(mid);
      if (Double.isNaN(at)) {
        // symbolic parameters, which only vanish at the ends of the bracket
        return Double.NaN;
      }
      if (at < probability) {
        lo = mid;
      } else {
        hi = mid;
      }
      engine.checkTimeLimit();
    }
    return 0.5 * (lo + hi);
  }

  /** The quantile function <code>Q(p)</code> of a distribution and its derivative, in doubles. */
  interface NumericQuantile {
    double at(double[] parameters, double p);

    double derivative(double[] parameters, double p);
  }

  /**
   * A continuous distribution defined by its quantile function <code>Q</code>. For a number
   * <code>x</code>, <code>CDF</code> is the <code>p</code> with <code>Q(p) == x</code>, found by
   * bisection, and <code>PDF</code> is <code>1/Q'(p)</code>; for a symbol they stay unevaluated.
   */
  private static final class QuantileDefined extends FormulaDistribution
      implements IContinuousDistribution {
    private final NumericQuantile numeric;

    QuantileDefined(Formulas formulas, NumericQuantile numeric) {
      super(formulas);
      this.numeric = numeric;
    }

    /** <code>p</code> with <code>Q(p) == x</code>, <code>0</code> or <code>1</code> outside. */
    private double probability(double[] p, double x) {
      if (!(x > numeric.at(p, 0.0))) {
        return 0.0;
      }
      if (!(x < numeric.at(p, 1.0))) {
        return 1.0;
      }
      double lo = 0.0;
      double hi = 1.0;
      for (int i = 0; i < 200 && hi - lo > 1.0e-17; i++) {
        double mid = 0.5 * (lo + hi);
        if (numeric.at(p, mid) < x) {
          lo = mid;
        } else {
          hi = mid;
        }
      }
      return 0.5 * (lo + hi);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      return at(dist, x, false);
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      return at(dist, x, true);
    }

    /** <code>PDF</code> (<code>density</code>) or <code>CDF</code> at a number or a list of them. */
    @AllowNIL
    private IExpr at(IAST dist, IExpr x, boolean density) {
      if (x.isList()) {
        return ((IAST) x).map(v -> at(dist, v, density)
            .orElse(density ? F.PDF(dist, v) : F.CDF(dist, v)));
      }
      double[] p = numericParameters(dist);
      double value = x.isPresent() ? x.evalfNaN() : Double.NaN;
      if (p == null || !Double.isFinite(value) || !x.isNumber()) {
        return F.NIL;
      }
      double probability = probability(p, value);
      boolean outside = probability <= 0.0 || probability >= 1.0;
      if (density) {
        return outside ? F.CD0 : F.num(1.0 / numeric.derivative(p, probability));
      }
      if (outside && x.isExactNumber()) {
        return probability <= 0.0 ? F.C0 : F.C1;
      }
      return F.num(probability);
    }
  }

  /**
   * A distribution which equals another one for some parameters, as a stable distribution with
   * <code>alpha == 2</code> equals a normal distribution: its properties are the other one's, and
   * stay unevaluated for other parameters except where its own formulas say more.
   */
  private static final class Delegating extends FormulaDistribution
      implements IContinuousDistribution {
    /** The equal distribution, or {@link F#NIL}. */
    private final Function<IExpr[], IExpr> equal;

    Delegating(Formulas formulas, Function<IExpr[], IExpr> equal) {
      super(formulas);
      this.equal = equal;
    }

    /** The evaluator of the equal distribution and the distribution, or {@code null}. */
    private IAST equalDistribution(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return null;
      }
      IExpr other = equal.apply(p);
      return other.isAST() && other.head().isBuiltInSymbol() ? (IAST) other : null;
    }

    private static Object evaluatorOf(IAST dist) {
      return ((org.matheclipse.core.interfaces.IBuiltInSymbol) dist.head()).getEvaluator();
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      IAST other = equalDistribution(dist);
      return other != null && evaluatorOf(other) instanceof IPDF
          ? ((IPDF) evaluatorOf(other)).pdf(other, x, engine)
          : F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      IAST other = equalDistribution(dist);
      return other != null && evaluatorOf(other) instanceof ICDF
          ? ((ICDF) evaluatorOf(other)).cdf(other, x, engine)
          : F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      IAST other = equalDistribution(dist);
      return other != null && evaluatorOf(other) instanceof ICDF
          ? ((ICDF) evaluatorOf(other)).inverseCDF(other, q, engine)
          : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IAST other = equalDistribution(dist);
      return other != null && evaluatorOf(other) instanceof IDistribution
          ? ((IDistribution) evaluatorOf(other)).median(other)
          : F.NIL;
    }

    @Override
    public int status() {
      // only the special cases with an equal distribution have more than the moments
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** <code>Log(P(X == k))</code> of a discrete distribution with numeric parameters. */
  @FunctionalInterface
  interface LogProbability {
    double at(double[] parameters, long k);
  }

  /**
   * A discrete distribution from its formulas. Its <code>InverseCDF</code> adds the probabilities
   * from the lowest value of the support on, for numeric parameters and probabilities.
   */
  private static final class Discrete extends FormulaDistribution implements IIntegerDistribution,
      org.matheclipse.core.interfaces.statistics.IGeneratingFunction {
    /** The lowest value of the support, from the parameters. */
    private final Function<double[], Long> lowest;
    private final LogProbability logProbability;
    /** The limit of <code>P(X == k+1)/P(X == k)</code>; <code>1</code> for a heavy tail. */
    private final Function<double[], Double> tailRatio;

    Discrete(Formulas formulas, Function<double[], Long> lowest, LogProbability logProbability,
        Function<double[], Double> tailRatio) {
      super(formulas);
      this.lowest = lowest;
      this.logProbability = logProbability;
      this.tailRatio = tailRatio;
    }

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      return formulas.generatingFunction == null || p == null || checkParameters(dist).isNIL()
          ? F.NIL
          : formulas.generatingFunction.instantiate(p, z);
    }

    /**
     * The probability of machine numbers whose factors leave the machine range, like
     * <code>Binomial(1999,999)*0.5^1000*0.5^1000</code>, is evaluated with more digits.
     */
    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr value = super.pdf(dist, x, engine);
      double[] p = x.isPresent() && x.isNumber() ? numericParameters(dist) : null;
      if (value.isNIL() || p == null || !dist.exists(IExpr::isInexactNumber)) {
        return value;
      }
      IExpr evaluated = engine.evaluate(value);
      double k = x.evalfNaN();
      double machine = evaluated.isReal() ? evaluated.evalf() : Double.NaN;
      if ((machine > Double.MIN_NORMAL && machine <= 1.0) || k != Math.rint(k)
          || k < lowest.apply(p) || k > Long.MAX_VALUE / 2
          || !(Math.exp(logProbability.at(p, (long) k)) > 0.0)) {
        return evaluated;
      }
      IAST precise = dist.map(parameter -> parameter.isInexactNumber()
          ? F.num(new Apfloat(parameter.evalf(), 40))
          : parameter, 1);
      IExpr result = engine.evaluate(super.pdf(precise, F.ZZ((long) k), engine));
      return result.isReal() ? F.num(result.evalf()) : evaluated;
    }

    @Override
    public int getSupportLowerBound(IExpr discreteDistribution) {
      double[] p = numericParameters(discreteDistribution);
      if (p == null) {
        return 0;
      }
      long lo = lowest.apply(p);
      return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, lo));
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      if (!q.isReal()) {
        return F.NIL;
      }
      double probability = ((IReal) q).doubleValue();
      double[] p = numericParameters(dist);
      if (p == null || !(probability >= 0.0 && probability <= 1.0)) {
        return F.NIL;
      }
      long lo = lowest.apply(p);
      if (probability == 0.0) {
        return F.ZZ(lo);
      }
      if (probability == 1.0) {
        return F.CInfinity;
      }
      IExpr k = StatisticsDiscreteDistributions.quantileBySummation(probability, lo,
          x -> logProbability.at(p, x), tailRatio.apply(p));
      return k.isNIL() ? F.NIL
          : StatisticsDiscreteDistributions.refineAtTie(k, lo, q, dist, this, engine);
    }
  }

  // ---------------------------------------------------------------- parameter forms

  /**
   * For a distribution on integers: the probabilities of the elements of a list, so that one which
   * is no integer gets 0, and 0 for a number which is no integer; otherwise {@link F#NIL}.
   */
  @AllowNIL
  private static IExpr offIntegers(IPDF distribution, IAST dist, IExpr x, EvalEngine engine) {
    if (x.isList()) {
      return ((IAST) x).map(v -> distribution.pdf(dist, v, engine).orElse(F.PDF(dist, v)));
    }
    return x.isPresent() && x.isNumber() && !x.isNumIntValue() ? F.C0 : F.NIL;
  }

  /** The value as a number for an inexact argument. */
  static IExpr numeric(IExpr value, IExpr argument, EvalEngine engine) {
    return argument.isPresent() && argument.isInexactNumber() ? engine.evaluate(F.N(value)) : value;
  }

  /** The arguments of a call, without its head. */
  static IExpr[] arguments(IAST ast) {
    IExpr[] args = new IExpr[ast.argSize()];
    for (int i = 0; i < args.length; i++) {
      args[i] = ast.get(i + 1);
    }
    return args;
  }

  /** No arguments: the given defaults; otherwise the arguments. */
  private static Function<IAST, IExpr[]> withDefaults(IExpr... defaults) {
    return ast -> ast.argSize() == 0 ? defaults.clone()
        : ast.argSize() == defaults.length ? arguments(ast) : null;
  }

  /** <code>dist({a, b})</code>, and <code>dist()</code> for <code>{0, 1}</code>. */
  private static IExpr[] interval(IAST ast) {
    if (ast.argSize() == 0) {
      return new IExpr[] {F.C0, F.C1};
    }
    return ast.argSize() == 1 && ast.arg1().isList2()
        ? new IExpr[] {ast.arg1().first(), ast.arg1().second()}
        : null;
  }

  /** <code>PERTDistribution({a, b}, m)</code> and <code>PERTDistribution({a, b}, m, g)</code>. */
  private static IExpr[] pert(IAST ast) {
    if (ast.argSize() < 2 || !ast.arg1().isList2()) {
      return null;
    }
    return new IExpr[] {ast.arg1().first(), ast.arg1().second(), ast.arg2(),
        ast.argSize() == 3 ? ast.arg3() : F.C4};
  }

  // ---------------------------------------------------------------- formulas

  /** <code>InverseCDF</code> from its values inside, at the start and at the end of the support. */
  private static String quantile(String inside, String atZero, String atOne) {
    return "ConditionalExpression(Piecewise({{" + inside + ",0<x<1},{" + atZero + ",x<=0}},"
        + atOne + "),0<=x<=1)";
  }

  /** <code>ChiDistribution(n)</code>: the length of a vector of n standard normal variables. */
  static Formulas chi() {
    String mean = "(Sqrt(2)*Gamma((#1+1)/2)/Gamma(#1/2))";
    String variance = "(#1-2*Gamma((#1+1)/2)^2/Gamma(#1/2)^2)";
    return new Formulas(1, 1).assumptions("#1>0")
        .pdf("Piecewise({{2^(1-#1/2)*x^(#1-1)/(E^(x^2/2)*Gamma(#1/2)),x>0}},0)")
        .cdf("Piecewise({{GammaRegularized(#1/2,0,x^2/2),x>0}},0)")
        .quantile(quantile("Sqrt(2)*Sqrt(InverseGammaRegularized(#1/2,0,x))", "0", "Infinity"))
        .mean(mean).variance(variance)
        .skewness(mean + "*(1-2*" + variance + ")/" + variance + "^(3/2)");
  }

  /** <code>NegativeBinomialDistribution(n, p)</code>: the failures before the n-th success. */
  static Formulas negativeBinomial() {
    return new Formulas(2, 2).assumptions("#1>=0&&0<#2<=1")
        .pdf("Piecewise({{Binomial(x+#1-1,#1-1)*#2^#1*(1-#2)^x,x>=0}},0)")
        .certainPdf("Piecewise({{#2,x==0}},0)")
        .cdf("Piecewise({{BetaRegularized(#2,#1,1+Floor(x)),x>=0}},0)")
        .mean("#1*(1-#2)/#2").variance("#1*(1-#2)/#2^2")
        .skewness("(2-#2)/Sqrt(#1*(1-#2))").generatingFunction("(#2/(1-(1-#2)*x))^#1");
  }

  /** <code>PascalDistribution(n, p)</code>: the trials up to the n-th success. */
  static Formulas pascal() {
    return new Formulas(2, 2).assumptions("#1>0&&Element(#1,Integers)&&0<#2<=1")
        .pdf("Piecewise({{Binomial(x-1,#1-1)*#2^#1*(1-#2)^(x-#1),x>=#1}},0)")
        .certainPdf("Piecewise({{#2,x==#1}},0)")
        .cdf("Piecewise({{BetaRegularized(#2,#1,1-#1+Floor(x)),x>=#1}},0)")
        .mean("#1/#2").variance("#1*(1-#2)/#2^2").skewness("(2-#2)/Sqrt(#1*(1-#2))")
        .generatingFunction("(#2*x/(1-(1-#2)*x))^#1");
  }

  /**
   * <code>BetaNegativeBinomialDistribution(alpha, beta, n)</code>: a negative binomial
   * distribution whose success probability is Beta distributed.
   */
  static Formulas betaNegativeBinomial() {
    return new Formulas(3, 3).assumptions("#1>0&&#2>0&&#3>0")
        .pdf("Piecewise({{Gamma(#3+x)*Beta(#1+#3,#2+x)/(x!*Gamma(#3)*Beta(#1,#2)),x>=0}},0)")
        .cdf("Piecewise({{Sum(Gamma(#3+k)*Beta(#1+#3,#2+k)/(k!*Gamma(#3)*Beta(#1,#2)),"
            + "{k,0,Floor(x)}),x>=0}},0)")
        .mean("Piecewise({{#3*#2/(#1-1),#1>1}},Infinity)")
        .variance(
            "Piecewise({{#3*#2*(#3+#1-1)*(#2+#1-1)/((#1-2)*(#1-1)^2),#1>2}},Infinity)");
  }

  /** <code>ExtremeValueDistribution(alpha, beta)</code>: the largest extreme value (Gumbel). */
  static Formulas extremeValue() {
    return new Formulas(0, 2).parameters(withDefaults(F.C0, F.C1)).fullForm(ast -> ast.isAST0()
        ? F.binaryAST2(S.ExtremeValueDistribution, F.C0, F.C1)
        : F.NIL).assumptions("Element(#1,Reals)&&#2>0")
        .pdf("E^(-(x-#1)/#2-E^(-(x-#1)/#2))/#2").cdf("E^(-E^(-(x-#1)/#2))")
        .quantile(quantile("#1-#2*Log(-Log(x))", "-Infinity", "Infinity"))
        .mean("#1+#2*EulerGamma").median("#1-#2*Log(Log(2))").variance("Pi^2*#2^2/6")
        .skewness("12*Sqrt(6)*Zeta(3)/Pi^3");
  }

  /** <code>LevyDistribution(mu, sigma)</code>. */
  static Formulas levy() {
    return new Formulas(2, 2).assumptions("#2>0")
        .pdf("Piecewise({{Sqrt(#2/(2*Pi))*E^(-#2/(2*(x-#1)))/(x-#1)^(3/2),x>#1}},0)")
        .cdf("Piecewise({{Erfc(Sqrt(#2/(2*(x-#1)))),x>#1}},0)")
        .quantile(quantile("#1+#2/(2*InverseErfc(x)^2)", "#1", "Infinity"))
        .mean("Infinity").median("#1+#2/(2*InverseErfc(1/2)^2)").variance("Infinity")
        .skewness("Indeterminate");
  }

  /** <code>ArcSinDistribution({a, b})</code>. */
  static Formulas arcSin() {
    return new Formulas(0, 1).parameters(ClosedFormDistributions::interval)
        .assumptions("#1<#2")
        .pdf("Piecewise({{1/(Pi*Sqrt((x-#1)*(#2-x))),#1<x<#2}},0)")
        .cdf("Piecewise({{2*ArcSin(Sqrt((x-#1)/(#2-#1)))/Pi,#1<x<#2},{1,x>=#2}},0)")
        .quantile("ConditionalExpression(#1+(#2-#1)*Sin(Pi*x/2)^2,0<=x<=1)")
        .mean("(#1+#2)/2").median("(#1+#2)/2").variance("(#2-#1)^2/8").skewness("0");
  }

  /** <code>PowerDistribution(k, a)</code> on <code>0 &lt; x &lt;= 1/k</code>. */
  static Formulas power() {
    return new Formulas(2, 2).assumptions("#1>0&&#2>0")
        .pdf("Piecewise({{#2*#1^#2*x^(#2-1),0<x<=1/#1}},0)")
        .cdf("Piecewise({{(#1*x)^#2,0<x<1/#1},{1,x>=1/#1}},0)")
        .quantile("ConditionalExpression(x^(1/#2)/#1,0<=x<=1)").mean("#2/(#1*(#2+1))")
        .median("2^(-1/#2)/#1").variance("#2/(#1^2*(#2+1)^2*(#2+2))")
        .skewness("2*(1-#2)*Sqrt(#2+2)/((#2+3)*Sqrt(#2))");
  }

  /**
   * <code>PERTDistribution({a, b}, m)</code> and <code>PERTDistribution({a, b}, m, g)</code>: a
   * Beta distribution on <code>(a, b)</code> with the mode <code>m</code>; <code>g</code> (default
   * 4) sets how much it gathers around the mode.
   */
  static Formulas pert() {
    String a = "(1+#4*(#3-#1)/(#2-#1))";
    String b = "(1+#4*(#2-#3)/(#2-#1))";
    String mean = "((#1+#4*#3+#2)/(#4+2))";
    return new Formulas(2, 3).parameters(ClosedFormDistributions::pert)
        .assumptions("#1<#3<#2&&#4>0")
        .pdf("Piecewise({{(x-#1)^(" + a + "-1)*(#2-x)^(" + b + "-1)/(Beta(" + a + "," + b
            + ")*(#2-#1)^(#4+1)),#1<x<#2}},0)")
        .cdf("Piecewise({{BetaRegularized((x-#1)/(#2-#1)," + a + "," + b
            + "),#1<x<#2},{1,x>=#2}},0)")
        .quantile("ConditionalExpression(#1+(#2-#1)*InverseBetaRegularized(x," + a + "," + b
            + "),0<=x<=1)")
        .mean(mean).variance("(" + mean + "-#1)*(#2-" + mean + ")/(#4+3)")
        .skewness("2*(" + b + "-" + a + ")*Sqrt(" + a + "+" + b + "+1)/((" + a + "+" + b
            + "+2)*Sqrt(" + a + "*" + b + "))");
  }

  /** <code>BeniniDistribution(alpha, beta, sigma)</code>. */
  static Formulas benini() {
    String exponent = "(-#1*Log(x/#3)-#2*Log(x/#3)^2)";
    String mean = "(#3*(1+Sqrt(Pi/#2)*E^((#1-1)^2/(4*#2))*Erfc((#1-1)/(2*Sqrt(#2)))/2))";
    // the moments and the quantile divide by beta; beta == 0 is the Pareto distribution
    String paretoMean = "Piecewise({{#3*#1/(#1-1),#1>1}},Infinity)";
    String paretoVariance = "Piecewise({{#3^2*#1/((#1-1)^2*(#1-2)),#1>2}},Infinity)";
    String variance = "#3^2*(1+Sqrt(Pi/#2)*E^((#1-2)^2/(4*#2))*Erfc((#1-2)/(2*Sqrt(#2))))-" + mean
        + "^2";
    return new Formulas(3, 3).assumptions("#1>=0&&#2>=0&&#1+#2>0&&#3>0")
        .pdf("Piecewise({{E^" + exponent + "*(#1+2*#2*Log(x/#3))/x,x>=#3}},0)")
        .cdf("Piecewise({{1-E^" + exponent + ",x>=#3}},0)")
        .quantile(quantile("Piecewise({{#3*(1-x)^(-1/#1),#2==0}},"
            + "#3*E^((-#1+Sqrt(#1^2-4*#2*Log(1-x)))/(2*#2)))", "#3", "Infinity"))
        .mean("Piecewise({{" + paretoMean + ",#2==0}}," + mean + ")")
        .variance("Piecewise({{" + paretoVariance + ",#2==0}}," + variance + ")");
  }

  /** <code>LindleyDistribution(delta)</code>. */
  static Formulas lindley() {
    return new Formulas(1, 1).assumptions("#1>0")
        .pdf("Piecewise({{#1^2*(1+x)/((1+#1)*E^(#1*x)),x>0}},0)")
        .cdf("Piecewise({{1-(1+#1+#1*x)/((1+#1)*E^(#1*x)),x>0}},0)")
        .quantile(
            quantile("-1-1/#1-ProductLog(-1,(1+#1)*(x-1)/E^(1+#1))/#1", "0", "Infinity"))
        .mean("(#1+2)/(#1*(#1+1))").variance("(#1^2+4*#1+2)/(#1^2*(#1+1)^2)")
        .skewness("2*(#1^3+6*#1^2+6*#1+2)/(#1^2+4*#1+2)^(3/2)");
  }

  /** <code>BirnbaumSaundersDistribution(alpha, lambda)</code>: the fatigue life distribution. */
  static Formulas birnbaumSaunders() {
    // the standard normal quantile of x
    String z = "(-Sqrt(2)*InverseErfc(2*x))";
    return new Formulas(2, 2).assumptions("#1>0&&#2>0")
        .pdf("Piecewise({{(1+#2*x)/(2*#1*E^((#2*x-1)^2/(2*#1^2*#2*x))*Sqrt(2*Pi)*Sqrt(#2*x^3)),"
            + "x>0}},0)")
        .cdf("Piecewise({{Erfc((1-#2*x)/(#1*Sqrt(2*#2*x)))/2,x>0}},0)")
        .quantile(quantile(
            "(#1*" + z + "/2+Sqrt(#1^2*" + z + "^2/4+1))^2/#2", "0", "Infinity"))
        .mean("(2+#1^2)/(2*#2)").median("1/#2").variance("#1^2*(4+5*#1^2)/(4*#2^2)")
        .skewness("4*#1*(11*#1^2+6)/(5*#1^2+4)^(3/2)");
  }

  /** <code>DagumDistribution(p, a, b)</code>. */
  static Formulas dagum() {
    String m1 = "Gamma(#1+1/#2)*Gamma(1-1/#2)/Gamma(#1)";
    return new Formulas(3, 3).assumptions("#1>0&&#2>0&&#3>0")
        .pdf("Piecewise({{#2*#1*(x/#3)^(#2*#1)/(x*(1+(x/#3)^#2)^(#1+1)),x>0}},0)")
        .cdf("Piecewise({{(1+(x/#3)^(-#2))^(-#1),x>0}},0)")
        .quantile(quantile("#3*(x^(-1/#1)-1)^(-1/#2)", "0", "Infinity"))
        .mean("Piecewise({{#3*" + m1 + ",#2>1}},Indeterminate)")
        .median("#3*(2^(1/#1)-1)^(-1/#2)")
        .variance("Piecewise({{#3^2*(Gamma(#1+2/#2)*Gamma(1-2/#2)/Gamma(#1)-(" + m1
            + ")^2),#2>2}},Indeterminate)");
  }

  /** <code>LogGammaDistribution(alpha, beta, mu)</code>: <code>mu - 1 + E^Y</code> for a Gamma distributed Y. */
  static Formulas logGamma() {
    return new Formulas(3, 3).assumptions("#1>0&&#2>0")
        .pdf("Piecewise({{Log(1-#3+x)^(#1-1)/(#2^#1*(1-#3+x)^((1+#2)/#2)*Gamma(#1)),x>=#3}},0)")
        .cdf("Piecewise({{GammaRegularized(#1,0,Log(1-#3+x)/#2),x>=#3}},0)")
        .quantile("ConditionalExpression(#3-1+E^(#2*InverseGammaRegularized(#1,0,x)),0<=x<=1)")
        .mean("Piecewise({{#3-1+(1-#2)^(-#1),#2<1}},Infinity)")
        .variance("Piecewise({{(1-2*#2)^(-#1)-(1-#2)^(-2*#1),#2<1/2}},Infinity)");
  }

  /** <code>ExpGammaDistribution(kappa, theta, mu)</code>: <code>mu + theta*Log(G)</code> for a Gamma distributed G. */
  static Formulas expGamma() {
    return new Formulas(3, 3).assumptions("#1>0&&#2>0")
        .pdf("E^(#1*(x-#3)/#2-E^((x-#3)/#2))/(#2*Gamma(#1))")
        .cdf("GammaRegularized(#1,0,E^((x-#3)/#2))")
        .quantile(
            quantile("#3+#2*Log(InverseGammaRegularized(#1,0,x))", "-Infinity", "Infinity"))
        .mean("#3+#2*PolyGamma(0,#1)").variance("#2^2*PolyGamma(1,#1)")
        .skewness("PolyGamma(2,#1)/PolyGamma(1,#1)^(3/2)");
  }

  /** <code>HyperbolicDistribution(alpha, beta, delta, mu)</code>. */
  static Formulas hyperbolic() {
    String g = "Sqrt(#1^2-#2^2)";
    String z = "(#3*" + g + ")";
    String k = "BesselK(2," + z + ")/BesselK(1," + z + ")";
    return new Formulas(4, 4)
        .assumptions("#1>0&&Element(#2,Reals)&&-#1<#2<#1&&#3>0&&Element(#4,Reals)")
        .pdf(g + "*E^(#2*(x-#4)-#1*Sqrt(#3^2+(x-#4)^2))/(2*#1*#3*BesselK(1," + z + "))")
        .mean("#4+#3*#2*" + k + "/" + g)
        .variance("#3*" + k + "/" + g + "+#2^2*#3^2/(" + g + ")^2*(BesselK(3," + z
            + ")/BesselK(1," + z + ")-(" + k + ")^2)");
  }

  /** <code>VarianceGammaDistribution(lambda, alpha, beta, mu)</code>. */
  static Formulas varianceGamma() {
    String g2 = "(#2^2-#3^2)";
    return new Formulas(4, 4).assumptions("#1>0&&#2>Abs(#3)")
        .pdf("Piecewise({{" + g2 + "^#1*Abs(x-#4)^(#1-1/2)*BesselK(#1-1/2,#2*Abs(x-#4))"
            + "*E^(#3*(x-#4))/(Sqrt(Pi)*Gamma(#1)*(2*#2)^(#1-1/2)),x<#4||x>#4},{" + g2
            + "^#1*Gamma(#1-1/2)/(2*Sqrt(Pi)*Gamma(#1)*#2^(2*#1-1)),#1>1/2}},Infinity)")
        .mean("#4+2*#3*#1/" + g2)
        .variance("2*#1*(1+2*#3^2/" + g2 + ")/" + g2);
  }

  /**
   * <code>TsallisQGaussianDistribution(mu, sigma, q)</code> for <code>q &lt; 3</code>; <code>q ==
   * 1</code> is <code>NormalDistribution(mu, sigma)</code>.
   */
  static Formulas tsallisQGaussian() {
    // the formulas in beta = 1/(2*sigma^2)
    String b = "(1/(2*#2^2))";
    String below = "2*Sqrt(Pi)*Gamma(1/(1-#3))/((3-#3)*Sqrt(1-#3)*Gamma((3-#3)/(2*(1-#3))))";
    String above = "Sqrt(Pi)*Gamma((3-#3)/(2*(#3-1)))/(Sqrt(#3-1)*Gamma(1/(#3-1)))";
    return new Formulas(1, 3).argumentCounts(1, 3).fullForm(
        ast -> ast.isAST1() ? F.ternaryAST3(S.TsallisQGaussianDistribution, F.C0, F.C1, ast.arg1())
            : F.NIL)
        .parameters(ast -> ast.isAST3() ? arguments(ast) : null).assumptions("#2>0&&#3<3")
        .pdf("Piecewise({{Sqrt(" + b + ")*(1-(1-#3)*" + b + "*(x-#1)^2)^(1/(1-#3))/(" + below
            + "),#3<1&&(1-#3)*" + b + "*(x-#1)^2<1},{0,#3<1},{Sqrt(" + b + "/Pi)*E^(-" + b
            + "*(x-#1)^2),#3==1}},Sqrt(" + b + ")*(1+(#3-1)*" + b + "*(x-#1)^2)^(-1/(#3-1))/("
            + above + "))")
        .mean("Piecewise({{#1,#3<2}},Indeterminate)")
        .variance("Piecewise({{2*#2^2/(5-3*#3),#3<5/3},{Infinity,#3<2}},Indeterminate)");
  }

  /** <code>HoytDistribution(q, omega)</code>: the Nakagami-q distribution. */
  static Formulas hoyt() {
    String mean = "(Sqrt(2*#2/(Pi*(1+#1^2)))*EllipticE(1-#1^2))";
    return new Formulas(2, 2).assumptions("0<#1<=1&&#2>0")
        .pdf("Piecewise({{(1+#1^2)*x*BesselI(0,(1-#1^4)*x^2/(4*#1^2*#2))"
            + "*E^(-(1+#1^2)^2*x^2/(4*#1^2*#2))/(#1*#2),x>0}},0)")
        .mean(mean).variance("#2-" + mean + "^2");
  }

  /** <code>NoncentralFRatioDistribution(n, m, lambda)</code>. */
  static Formulas noncentralFRatio() {
    return new Formulas(3, 3).assumptions("#1>0&&#2>0&&#3>=0")
        .pdf("Piecewise({{#2^(#2/2)*#1^(#1/2)*x^((#1-2)/2)*(#2+#1*x)^(-(#2+#1)/2)"
            + "*Hypergeometric1F1((#2+#1)/2,#1/2,#3*#1*x/(2*(#2+#1*x)))"
            + "/(E^(#3/2)*Beta(#1/2,#2/2)),x>0}},0)")
        .mean("Piecewise({{#2*(#1+#3)/(#1*(#2-2)),#2>2}},Indeterminate)")
        .variance("Piecewise({{2*(#2/#1)^2*((#1+#3)^2+(#1+2*#3)*(#2-2))/((#2-2)^2*(#2-4)),"
            + "#2>4}},Indeterminate)");
  }

  /**
   * <code>HotellingTSquareDistribution(p, m)</code>: <code>c*F</code> for <code>F</code> with
   * <code>FRatioDistribution(p, m-p+1)</code> and <code>c = p*m/(m-p+1)</code>.
   */
  static Formulas hotellingTSquare() {
    String d2 = "(#2-#1+1)";
    String c = "(#1*#2/" + d2 + ")";
    String y = "(x/" + c + ")";
    return new Formulas(2, 2).assumptions("#1>0&&#2>0&&#2-#1+1>0")
        .pdf("Piecewise({{#1^(#1/2)*" + d2 + "^(" + d2 + "/2)*" + y + "^(#1/2-1)*(" + d2 + "+#1*"
            + y + ")^(-(#1+" + d2 + ")/2)/(Beta(#1/2," + d2 + "/2)*" + c + "),x>0}},0)")
        .cdf("Piecewise({{BetaRegularized(#1*" + y + "/(#1*" + y + "+" + d2 + "),#1/2," + d2
            + "/2),x>0}},0)")
        .mean("Piecewise({{" + c + "*" + d2 + "/(" + d2 + "-2)," + d2 + ">2}},Indeterminate)")
        .variance("Piecewise({{" + c + "^2*2*" + d2 + "^2*(#1+" + d2 + "-2)/(#1*(" + d2
            + "-2)^2*(" + d2 + "-4))," + d2 + ">4}},Indeterminate)");
  }

  /**
   * <code>TukeyLambdaDistribution(lambda)</code> and <code>TukeyLambdaDistribution(lambda, mu,
   * sigma)</code>, defined by the quantile <code>mu + sigma*(p^lambda - (1-p)^lambda)/lambda
   * </code>.
   */
  static Formulas tukeyLambda() {
    return new Formulas(1, 3)
        .parameters(ast -> ast.argSize() == 1 ? new IExpr[] {ast.arg1(), F.C0, F.C1}
            : ast.argSize() == 3 ? arguments(ast) : null)
        .assumptions("#3>0")
        .quantile("ConditionalExpression(#2+#3*Piecewise({{Log(x/(1-x)),#1==0}},"
            + "(x^#1-(1-x)^#1)/#1),0<=x<=1)")
        .mean("Piecewise({{#2,#1>-1}},Indeterminate)").median("#2")
        .variance("Piecewise({{#3^2*Pi^2/3,#1==0},{#3^2*2*(1/(1+2*#1)-Gamma(#1+1)^2"
            + "/Gamma(2*#1+2))/#1^2,#1>-1/2}},Indeterminate)")
        .argumentCounts(1, 3);
  }

  /** The quantile of <code>TukeyLambdaDistribution(lambda, mu, sigma)</code> in doubles. */
  static final NumericQuantile TUKEY_LAMBDA = new NumericQuantile() {
    @Override
    public double at(double[] p, double q) {
      double l = p[0];
      double standard = l == 0.0 ? Math.log(q) - Math.log1p(-q)
          : (Math.pow(q, l) - Math.pow(1.0 - q, l)) / l;
      return p[1] + p[2] * standard;
    }

    @Override
    public double derivative(double[] p, double q) {
      return p[2] * (Math.pow(q, p[0] - 1.0) + Math.pow(1.0 - q, p[0] - 1.0));
    }
  };

  /**
   * <code>WakebyDistribution(alpha, beta, gamma, delta, mu)</code>, defined by the quantile
   * <code>mu + alpha*(1-(1-p)^beta)/beta - gamma*(1-(1-p)^(-delta))/delta</code>.
   */
  static Formulas wakeby() {
    return new Formulas(5, 5).assumptions("#1>0&&#3>0")
        .quantile("ConditionalExpression(#5+#1*Piecewise({{-Log(1-x),#2==0}},(1-(1-x)^#2)/#2)"
            + "-#3*Piecewise({{Log(1-x),#4==0}},(1-(1-x)^(-#4))/#4),0<=x<=1)")
        .mean("Piecewise({{#5+#1/(1+#2)+#3/(1-#4),#4<1}},Indeterminate)")
        .variance("Piecewise({{#1^2/((1+#2)^2*(1+2*#2))+2*#1*#3/((1+#2-#4)*(1+#2)*(1-#4))"
            + "+#3^2/((1-#4)^2*(1-2*#4)),#4<1/2}},Indeterminate)");
  }

  /** <code>(1-(1-p)^b)/b</code>, and <code>-Log(1-p)</code> for <code>b == 0</code>. */
  private static double wakebyTerm(double b, double p) {
    return b == 0.0 ? -Math.log1p(-p) : -Math.expm1(b * Math.log1p(-p)) / b;
  }

  /** The quantile of <code>WakebyDistribution</code> in doubles. */
  static final NumericQuantile WAKEBY = new NumericQuantile() {
    @Override
    public double at(double[] p, double q) {
      return p[4] + p[0] * wakebyTerm(p[1], q) + p[2] * wakebyTerm(-p[3], q);
    }

    @Override
    public double derivative(double[] p, double q) {
      return p[0] * Math.pow(1.0 - q, p[1] - 1.0) + p[2] * Math.pow(1.0 - q, -p[3] - 1.0);
    }
  };

  /**
   * <code>StableDistribution(alpha, beta, mu, sigma)</code>: <code>CauchyDistribution(mu,
   * sigma)</code> for <code>alpha == 1, beta == 0</code>, <code>NormalDistribution(mu,
   * Sqrt(2)*sigma)</code> for <code>alpha == 2</code> and <code>LevyDistribution(mu, sigma)</code>
   * for <code>alpha == 1/2, beta == 1</code>; other parameters have no closed forms.
   */
  static Formulas stable() {
    return new Formulas(2, 5).fullForm(ast -> ast.isAST2()
        ? F.ast(new IExpr[] {F.C1, ast.arg1(), ast.arg2(), F.C0, F.C1}, S.StableDistribution)
        : F.NIL).parameters(ClosedFormDistributions::stableParameters)
        .assumptions("0<#1<=2&&-1<=#2<=1&&#4>0")
        .mean("Piecewise({{#3,#1>1}},Indeterminate)")
        .variance("Piecewise({{2*#4^2,#1==2}},Indeterminate)");
  }

  /**
   * <code>StableDistribution(alpha, beta, mu, sigma)</code> and the same in the form
   * <code>StableDistribution(1, alpha, beta, mu, sigma)</code> of type 1.
   */
  static IExpr[] stableParameters(IAST ast) {
    if (ast.argSize() == 4) {
      return arguments(ast);
    }
    if (ast.argSize() == 5 && ast.arg1().isOne()) {
      return new IExpr[] {ast.arg2(), ast.arg3(), ast.arg4(), ast.arg5()};
    }
    return null;
  }

  /** Whether a parameter is the exact number or the same inexact number. */
  private static boolean isValue(IExpr parameter, IExpr exact, double value) {
    return parameter.equals(exact)
        || (parameter.isInexactNumber() && parameter.evalfNaN() == value);
  }

  /** The distribution a <code>StableDistribution</code> equals, or {@link F#NIL}. */
  @AllowNIL
  static IExpr stableEquivalent(IExpr[] p) {
    if (p[0].isOne() && p[1].isZero()) {
      return F.binaryAST2(S.CauchyDistribution, p[2], p[3]);
    }
    if (isValue(p[0], F.C2, 2.0)) {
      return F.binaryAST2(S.NormalDistribution, p[2], F.Times(F.CSqrt2, p[3]));
    }
    if (isValue(p[0], F.C1D2, 0.5) && p[1].isOne()) {
      return F.binaryAST2(S.LevyDistribution, p[2], p[3]);
    }
    return F.NIL;
  }

  /**
   * <code>JohnsonDistribution(type, gamma, delta, mu, sigma)</code>: <code>gamma + delta*g((x -
   * mu)/sigma)</code> has the standard normal distribution, with <code>g(y) = y</code> for
   * <code>"SN"</code>, <code>Log(y)</code> for <code>"SL"</code>, <code>ArcSinh(y)</code> for
   * <code>"SU"</code> and <code>Log(y/(1-y))</code> for <code>"SB"</code>.
   */
  static Formulas johnson() {
    String y = "((x-#4)/#5)";
    String[] types = {"SN", "SL", "SU", "SB"};
    // g(y) and the density factor g'(y)/sigma
    String[] g = {y, "Log(" + y + ")", "ArcSinh(" + y + ")", "Log((x-#4)/(#4+#5-x))"};
    String[] dg = {"1/#5", "1/(x-#4)", "1/Sqrt(#5^2+(x-#4)^2)", "#5/((x-#4)*(#4+#5-x))"};
    String[] support = {"", "&&x>#4", "", "&&#4<x<#4+#5"};
    // the inverse of g at w, the standard normal quantile of the probability, standardized
    String w = "((-Sqrt(2)*InverseErfc(2*x)-#2)/#3)";
    String[] inverse =
        {"#4+#5*" + w, "#4+#5*E^" + w, "#4+#5*Sinh(" + w + ")", "#4+#5/(1+E^(-" + w + "))"};
    StringBuilder pdf = new StringBuilder("Piecewise({");
    StringBuilder cdf = new StringBuilder("Piecewise({");
    StringBuilder quantile = new StringBuilder("ConditionalExpression(Piecewise({");
    for (int i = 0; i < types.length; i++) {
      String type = "#1==\"" + types[i] + "\"";
      String z = "(#2+#3*" + g[i] + ")";
      pdf.append(i > 0 ? "," : "").append("{#3*").append(dg[i]).append("*E^(-").append(z)
          .append("^2/2)/Sqrt(2*Pi),").append(type).append(support[i]).append("}");
      cdf.append(i > 0 ? "," : "").append("{Erfc(-").append(z).append("/Sqrt(2))/2,")
          .append(type).append(support[i]).append("}");
      quantile.append(i > 0 ? "," : "").append("{").append(inverse[i]).append(",").append(type)
          .append("}");
    }
    pdf.append("},0)");
    cdf.append(",{1,#1==\"SB\"&&x>=#4+#5}},0)");
    quantile.append("},Indeterminate),0<=x<=1)");
    return new Formulas(5, 5)
        .assumptions("#3>0&&#5>0&&MemberQ({\"SN\",\"SL\",\"SU\",\"SB\"},#1)").pdf(pdf.toString())
        .cdf(cdf.toString()).quantile(quantile.toString())
        // the bounded type has no closed moments
        .momentsApply(p -> !p[0].isString("SB"))
        .mean("Piecewise({{#4-#5*#2/#3,#1==\"SN\"},{#4+#5*E^((1-2*#2*#3)/(2*#3^2)),#1==\"SL\"}},"
            + "#4-#5*E^(1/(2*#3^2))*Sinh(#2/#3))")
        .variance("Piecewise({{#5^2/#3^2,#1==\"SN\"},{#5^2*E^(1/#3^2-2*#2/#3)*(E^(1/#3^2)-1),"
            + "#1==\"SL\"}},#5^2/2*(E^(1/#3^2)-1)*(E^(1/#3^2)*Cosh(2*#2/#3)+1))");
  }

  /** <code>NoncentralStudentTDistribution(nu, delta)</code>. */
  static Formulas noncentralStudentT() {
    String mean = "(#2*Sqrt(#1/2)*Gamma((#1-1)/2)/Gamma(#1/2))";
    String z = "(#2^2*x^2/(2*(#1+x^2)))";
    return new Formulas(2, 2).assumptions("#1>0")
        .pdf("#1^(#1/2)*Gamma(#1+1)*E^(-#2^2/2)/(2^#1*(#1+x^2)^(#1/2)*Gamma(#1/2))"
            + "*(Sqrt(2)*#2*x*Hypergeometric1F1(#1/2+1,3/2," + z + ")/((#1+x^2)"
            + "*Gamma((#1+1)/2))+Hypergeometric1F1((#1+1)/2,1/2," + z + ")/(Sqrt(#1+x^2)"
            + "*Gamma(#1/2+1)))")
        .mean("Piecewise({{" + mean + ",#1>1}},Indeterminate)")
        .variance("Piecewise({{#1*(1+#2^2)/(#1-2)-" + mean + "^2,#1>2}},Indeterminate)");
  }

  /** <code>PolyaAeppliDistribution(theta, p)</code>: a Poisson sum of geometric variables. */
  static Formulas polyaAeppli() {
    // P(k) for k >= 1, a Laguerre polynomial in theta
    String probability = "#1*(1-#2)*#2^(k-1)*Hypergeometric1F1(1-k,2,-#1*(1-#2)/#2)";
    return new Formulas(2, 2).assumptions("#1>0&&0<#2<1").substituteFirst()
        .pdf("Piecewise({{E^(-#1),x==0},{E^(-#1)*" + probability.replace("k", "x")
            + ",x>0}},0)")
        .cdf("Piecewise({{E^(-#1)*(1+Sum(" + probability + ",{k,1,Floor(x)})),x>=0}},0)")
        .mean("#1/(1-#2)").variance("#1*(1+#2)/(1-#2)^2");
  }

  /**
   * <code>SkellamDistribution(mu1, mu2)</code>: the difference of two independent Poisson variables
   * with the means <code>mu1</code> and <code>mu2</code>. The CDF is
   * <code>1 - MarcumQ(-Floor(x), Sqrt(2*mu1), Sqrt(2*mu2))</code>; for <code>x >= 0</code> the
   * order of <code>MarcumQ</code> is an integer <code>&lt;= 0</code>, which <code>MarcumQ</code>
   * evaluates by its reflection to a positive order.
   */
  static Formulas skellam() {
    return new Formulas(2, 2).assumptions("#1>0&&#2>0")
        .pdf("E^(-#1-#2)*(#1/#2)^(x/2)*BesselI(x,2*Sqrt(#1*#2))")
        .cdf("1-MarcumQ(-Floor(x),Sqrt(2*#1),Sqrt(2*#2))")
        .mean("#1-#2").variance("#1+#2").skewness("(#1-#2)/(#1+#2)^(3/2)");
  }

  /**
   * A distribution on all the integers, given by its formulas. Its <code>InverseCDF</code> of a
   * probability searches the integers around the mean for the smallest one whose CDF reaches it,
   * for numeric parameters; random values are the difference of two Poisson variables.
   */
  private static final class Skellam extends FormulaDistribution
      implements IIntegerDistribution, org.matheclipse.core.interfaces.statistics.IRandomVariate,
      org.matheclipse.core.interfaces.statistics.ICentralMoment,
      org.matheclipse.core.interfaces.statistics.IGeneratingFunction {
    Skellam() {
      super(skellam());
    }

    /** A real parameter which isn't positive prints <code>posprm</code>. */
    @Override
    public @AllowNIL IAST checkParameters(IAST dist) {
      IExpr[] p = parameters(dist);
      if (p != null) {
        for (int i = 0; i < p.length; i++) {
          if (p[i].isReal() && !p[i].isPositive()) {
            // Parameter `1` at position `2` in `3` is expected to be positive.
            return Errors.printMessage(S.SkellamDistribution, "posprm",
                F.list(p[i], F.ZZ(i + 1), dist), EvalEngine.get());
          }
        }
      }
      return super.checkParameters(dist);
    }

    /** The median of numeric parameters is <code>InverseCDF(dist, 1/2)</code>. */
    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return inverseCDF(dist, F.C1D2, EvalEngine.get());
    }

    /**
     * The central moments up to the fourth from the cumulants <code>mu1 + (-1)^n*mu2</code>; higher
     * ones stay unevaluated.
     */
    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null) {
        return F.NIL;
      }
      IExpr sum = F.Plus(p[0], p[1]);
      switch (m.toIntDefault()) {
        case 0:
          return F.C1;
        case 1:
          return F.C0;
        case 2:
          return sum;
        case 3:
          return F.Subtract(p[0], p[1]);
        case 4:
          return F.Plus(sum, F.Times(F.C3, F.Sqr(sum)));
        default:
          return F.NIL;
      }
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      return p == null ? F.NIL : F.Plus(F.C3, F.Power(F.Plus(p[0], p[1]), F.CN1));
    }

    /**
     * The raw moment <code>E[X^n]</code> of a non-negative integer order up to 20, the
     * <code>n</code>-th derivative of the moment generating function at <code>0</code>.
     */
    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      int order = n.toIntDefault();
      if (order <= 3) {
        return order < 0 ? F.NIL : order == 0 ? F.C1 : super.moment(dist, n);
      }
      if (order > 20 || parameters(dist) == null) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      ISymbol t = F.Dummy("t");
      IExpr mgf = pgf(dist, F.Exp(t), engine);
      IExpr derivative = engine.evaluate(F.D(mgf, F.list(t, F.ZZ(order))));
      return engine.evaluate(F.Expand(F.subst(derivative, t, F.C0)));
    }

    /** <code>E[z^X] = E^(mu1*(z-1) + mu2*(1/z-1))</code>. */
    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      return p == null ? F.NIL
          : F.Exp(F.Plus(F.Times(p[0], F.Plus(F.CN1, z)),
              F.Times(p[1], F.Plus(F.CN1, F.Power(z, F.CN1)))));
    }

    @Override
    public int getSupportLowerBound(IExpr discreteDistribution) {
      return Integer.MIN_VALUE;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      if (q.isList()) {
        return ((IAST) q).map(v -> inverseCDF(dist, v, engine).orElse(F.InverseCDF(dist, v)));
      }
      double[] p = numericParameters(dist);
      if (p == null || !q.isReal() || assumptionsFail(parameterAssumptions(dist))) {
        return F.NIL;
      }
      double probability = ((IReal) q).doubleValue();
      if (!(probability >= 0.0 && probability <= 1.0)) {
        return F.NIL;
      }
      if (probability == 0.0) {
        return F.CNInfinity;
      }
      if (probability == 1.0) {
        return F.CInfinity;
      }
      java.util.function.LongToDoubleFunction cdf = k -> {
        IExpr at = function(formulas.cdf, dist, F.ZZ(k));
        return at.isNIL() ? Double.NaN : engine.evaluate(F.N(at)).evalfNaN();
      };
      // a bracket lo < k <= hi with cdf(lo) < probability <= cdf(hi), widened in steps which
      // double from the standard deviation on
      long mean = Math.round(p[0] - p[1]);
      long step = Math.max(1L, (long) Math.ceil(Math.sqrt(p[0] + p[1])));
      long lo = mean;
      long hi = mean;
      boolean bracketed = false;
      double value = cdf.applyAsDouble(mean);
      if (Double.isNaN(value)) {
        return F.NIL;
      }
      if (value >= probability) {
        lo = mean - step;
        for (int i = 0; i < 60; i++, step *= 2, lo = hi - step) {
          value = cdf.applyAsDouble(lo);
          if (Double.isNaN(value)) {
            return F.NIL;
          }
          if (value < probability) {
            bracketed = true;
            break;
          }
          hi = lo;
          engine.checkTimeLimit();
        }
      } else {
        hi = mean + step;
        for (int i = 0; i < 60; i++, step *= 2, hi = lo + step) {
          value = cdf.applyAsDouble(hi);
          if (Double.isNaN(value)) {
            return F.NIL;
          }
          if (value >= probability) {
            bracketed = true;
            break;
          }
          lo = hi;
          engine.checkTimeLimit();
        }
      }
      if (!bracketed) {
        return F.NIL;
      }
      while (hi - lo > 1) {
        long mid = lo + (hi - lo) / 2;
        value = cdf.applyAsDouble(mid);
        if (Double.isNaN(value)) {
          return F.NIL;
        }
        if (value >= probability) {
          hi = mid;
        } else {
          lo = mid;
        }
        engine.checkTimeLimit();
      }
      return F.ZZ(hi);
    }

    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      double[] p = numericParameters(dist);
      if (p == null || !(p[0] > 0.0) || !(p[1] > 0.0)) {
        return F.NIL;
      }
      org.hipparchus.random.RandomDataGenerator generator =
          RandomFunctions.randomDataGenerator(random);
      org.hipparchus.distribution.discrete.PoissonDistribution first =
          new org.hipparchus.distribution.discrete.PoissonDistribution(p[0]);
      org.hipparchus.distribution.discrete.PoissonDistribution second =
          new org.hipparchus.distribution.discrete.PoissonDistribution(p[1]);
      IASTAppendable samples = F.ListAlloc(size);
      for (int s = 0; s < size; s++) {
        samples.append(F.ZZ(generator.nextDeviate(first) - generator.nextDeviate(second)));
      }
      return samples;
    }
  }

  /** <code>Log(P(X == k))</code> of <code>PolyaAeppliDistribution(theta, p)</code>. */
  static double polyaAeppliLog(double[] p, long k) {
    if (k == 0) {
      return -p[0];
    }
    // log-sum-exp of the terms Binomial(k-1, j-1)*theta^j*p^(k-j)*(1-p)^j/j!, 1 <= j <= k. The
    // ratio of the terms j+1 and j is (k-j)*c/(j*(j+1)) and decreases with j, so the terms fall off
    // on both sides of the largest one
    double c = p[0] * (1.0 - p[1]) / p[1];
    double root = 0.5 * (Math.sqrt((1.0 + c) * (1.0 + c) + 4.0 * k * c) - (1.0 + c));
    long mode = Math.max(1L, Math.min(k, (long) Math.ceil(root)));
    double largest = Gamma.logGamma(k) - Gamma.logGamma(mode) - Gamma.logGamma(k - mode + 1.0)
        + mode * Math.log(p[0]) + (k - mode) * Math.log(p[1]) + mode * Math.log1p(-p[1])
        - Gamma.logGamma(mode + 1.0);
    EvalEngine engine = EvalEngine.get();
    // the sum relative to the largest term; terms below E^-40 of it don't change it
    double sum = 1.0;
    double log = 0.0;
    for (long j = mode; j < k && log > -40.0; j++) {
      log += Math.log((k - j) * c / (j * (j + 1.0)));
      sum += Math.exp(log);
      if ((j & 0x3FF) == 0) {
        engine.checkTimeLimit();
      }
    }
    log = 0.0;
    for (long j = mode - 1; j >= 1 && log > -40.0; j--) {
      log -= Math.log((k - j) * c / (j * (j + 1.0)));
      sum += Math.exp(log);
      if ((j & 0x3FF) == 0) {
        engine.checkTimeLimit();
      }
    }
    return -p[0] + largest + Math.log(sum);
  }

  /** <code>(list1, list2)</code> of two lists of the same length. */
  private static IExpr[] twoLists(IAST ast) {
    return ast.argSize() == 2 && ast.arg1().isList() && ast.arg2().isList()
        ? arguments(ast)
        : null;
  }

  /**
   * <code>HyperexponentialDistribution({p1, ...}, {lambda1, ...})</code>: the exponential
   * distribution with the rate <code>lambda_i</code> taken with the probability <code>p_i</code>.
   */
  static Formulas hyperexponential() {
    return new Formulas(2, 2)
        .parameters(ast -> {
          IExpr[] p = twoLists(ast);
          return p != null && p[0].argSize() == p[1].argSize() ? p : null;
        }).assumptions("Total(#1)==1&&Min(#1)>=0&&Min(#2)>0")
        .pdf("Piecewise({{Total(#1*#2*E^(-#2*x)),x>=0}},0)")
        .cdf("Piecewise({{1-Total(#1*E^(-#2*x)),x>=0}},0)").mean("Total(#1/#2)")
        .variance("2*Total(#1/#2^2)-Total(#1/#2)^2");
  }

  /**
   * <code>CoxianDistribution({alpha1, ...}, {lambda1, ...})</code>: the time through phases with
   * the rates <code>lambda_i</code>, going on after phase <code>i</code> with the probability
   * <code>alpha_i</code>; a phase-type distribution with the generator <code>S</code>.
   */
  static Formulas coxian() {
    String s = "(DiagonalMatrix(-#2)+DiagonalMatrix(Most(#2)*#1,1))";
    String mean = "(-Total(First(Inverse(" + s + "))))";
    return new Formulas(2, 2)
        .parameters(ast -> {
          IExpr[] p = twoLists(ast);
          return p != null && p[0].argSize() + 1 == p[1].argSize() ? p : null;
        }).assumptions("Min(#1)>=0&&Max(#1)<=1&&Min(#2)>0")
        .pdf("Piecewise({{Expand(First(MatrixExp(" + s + "*x)).(-" + s
            + ".ConstantArray(1,Length(#2)))),x>=0}},0)")
        .cdf("Piecewise({{Expand(1-Total(First(MatrixExp(" + s + "*x)))),x>=0}},0)").mean(mean)
        .variance("2*Total(First(Inverse(" + s + ").Inverse(" + s + ")))-" + mean + "^2");
  }

  /**
   * <code>OrderDistribution({dist, n}, k)</code>: the k-th smallest of <code>n</code> independent
   * values with the distribution <code>dist</code>. Its <code>CDF</code> is
   * <code>BetaRegularized(CDF(dist, x), k, n-k+1)</code>, its <code>InverseCDF</code> that of
   * <code>dist</code> at <code>InverseBetaRegularized(q, k, n-k+1)</code>; it is continuous,
   * discrete or mixed as <code>dist</code> is.
   */
  private static final class Ordered extends AbstractEvaluator implements IContinuousDistribution,
      IDiscreteDistribution, ICDF, IPDF, IStatistics {

    /** The time limits of the simplification and of the moment integrals. */
    private static final long EXPAND_MILLIS = 2000;

    private static final long INTEGRATE_MILLIS = 4000;

    /**
     * <code>{dist, n, k}</code>, or {@code null}. A count written as a machine number, like
     * <code>4.0</code> in <code>N(Mean(...))</code>, is the integer. Numbers <code>n, k</code> which
     * are not positive integers with <code>k &lt;= n</code> are rejected.
     */
    private static IExpr[] parts(IAST ast) {
      if (ast.argSize() == 2 && ast.arg1().isList2()
          && (ast.arg1().first().isContinuousDistribution()
              || ast.arg1().first().isDiscreteDistribution()
              || ICDF.below(ast.arg1().first(), F.C0, EvalEngine.get()).isPresent())) {
        IExpr n = count(ast.arg1().second());
        IExpr k = count(ast.arg2());
        if (!isCount(n) || !isCount(k)
            || (n.isInteger() && k.isInteger() && ((IInteger) k).compareTo((IInteger) n) > 0)) {
          return null;
        }
        return new IExpr[] {ast.arg1().first(), n, k};
      }
      return null;
    }

    private static IExpr count(IExpr value) {
      return value.isInexactNumber() && value.isNumIntValue() && value.toIntDefault() > 0
          ? F.ZZ(value.toIntDefault())
          : value;
    }

    /** A positive integer or no number at all. */
    private static boolean isCount(IExpr value) {
      return !value.isNumber() || (value.isInteger() && value.isPositive());
    }

    @Override
    public int kind(IAST distribution) {
      IExpr[] p = parts(distribution);
      if (p != null) {
        return IDistribution.commonKind(F.list(p[0]));
      }
      return 0;
    }

    @Override
    public @AllowNIL IExpr cdfBelow(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = parts(dist);
      IExpr below = p == null ? F.NIL : ICDF.below(p[0], x, engine);
      return below.isPresent() ? cumulative(p, below) : F.NIL;
    }

    /** The probability of the order statistic for the probability <code>u</code> of a value. */
    private static IExpr cumulative(IExpr[] p, IExpr u) {
      return F.ternaryAST3(S.BetaRegularized, u, p[2], F.Plus(p[1], F.Negate(p[2]), F.C1));
    }

    private static IExpr cdfFunction(IExpr[] p, IExpr at) {
      return cumulative(p, F.CDF(p[0], at));
    }

    /**
     * The function with the body at <code>t</code>, applied to <code>x</code>; the pieces of a
     * continuous distribution are combined by <code>PiecewiseExpand</code>.
     */
    private IExpr apply(IExpr[] p, IExpr body, ISymbol t, IExpr x, EvalEngine engine) {
      IExpr expanded = p[0].isContinuousDistribution()
          ? TimeLimits.evaluateOrNil(F.PiecewiseExpand(body), EXPAND_MILLIS).orElse(body)
          : body;
      IExpr function = F.Function(F.subst(expanded, t, F.Slot1));
      if (x.isList()) {
        return ((IAST) x).map(v -> numeric(callFunction(function, v), v, engine));
      }
      return numeric(callFunction(function, x), x, engine);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = parts(dist);
      if (p == null) {
        return F.NIL;
      }
      ISymbol t = F.Dummy("t");
      return apply(p, cdfFunction(p, t), t, x, engine);
    }

    /** The density, or the probability, at <code>t</code>. */
    private static IExpr density(IExpr[] p, IExpr t) {
      if (p[0].isDiscreteDistribution()) {
        // the probability of k is the step of the CDF at k
        return F.Subtract(cdfFunction(p, t), cdfFunction(p, F.Plus(t, F.CN1)));
      }
      IExpr n = p[1];
      IExpr k = p[2];
      IExpr coefficient = F.Divide(F.Factorial(n),
          F.Times(F.Factorial(F.Plus(k, F.CN1)), F.Factorial(F.Subtract(n, k))));
      // the power 0 is 1, also where the probability is 0
      IExpr below = k.isOne() ? F.C1 : F.Power(F.CDF(p[0], t), F.Plus(k, F.CN1));
      IExpr above = n.equals(k) ? F.C1
          : F.Power(F.Subtract(F.C1, F.CDF(p[0], t)), F.Subtract(n, k));
      return F.Times(coefficient, below, above, F.PDF(p[0], t));
    }

    /**
     * The density of the order statistic of a mixed distribution at a number <code>x</code>.
     *
     * @return {@link F#NIL} if <code>x</code> is a value with a probability of its own
     */
    private static @AllowNIL IExpr mixedDensity(IExpr[] p, IExpr x, EvalEngine engine) {
      if (!x.isNumericFunction(true)) {
        return F.NIL;
      }
      IExpr below = ICDF.below(p[0], x, engine);
      return below.isPresent()
          && engine.evaluate(F.Subtract(F.CDF(p[0], x), below)).isPossibleZero(true)
              ? density(p, x)
              : F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = parts(dist);
      if (p == null) {
        return F.NIL;
      }
      if (kind(dist) == MIXED) {
        return x.isList() ? ((IAST) x).map(v -> F.PDF(dist, v)) : mixedDensity(p, x, engine);
      }
      if (p[0].isDiscreteDistribution()) {
        // the step of the CDF is only a probability at an integer
        IExpr outside = offIntegers(this, dist, x, engine);
        if (outside.isPresent()) {
          return outside;
        }
      }
      ISymbol t = F.Dummy("t");
      return apply(p, density(p, t), t, x, engine);
    }

    /**
     * The quantile of <code>dist</code> at <code>InverseBetaRegularized(q, k, n-k+1)</code>, under
     * the condition <code>0 &lt;= q &lt;= 1</code>.
     */
    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      IExpr[] p = parts(dist);
      if (p == null) {
        return F.NIL;
      }
      ISymbol u = F.Dummy("u");
      IExpr quantile = engine.evaluate(F.binaryAST2(S.InverseCDF, p[0], u));
      if (quantile.isAST(S.ConditionalExpression, 3)) {
        quantile = quantile.first();
      }
      IExpr beta;
      if (p[2].isOne()) {
        // InverseBetaRegularized(q, 1, n) == 1 - (1-q)^(1/n)
        beta = F.Subtract(F.C1,
            F.Power(F.Subtract(F.C1, F.Slot1), F.Power(p[1], F.CN1)));
      } else if (p[2].equals(p[1])) {
        beta = F.Power(F.Slot1, F.Power(p[1], F.CN1));
      } else {
        beta = F.ternaryAST3(S.InverseBetaRegularized, F.Slot1, p[2],
            F.Plus(p[1], F.Negate(p[2]), F.C1));
      }
      IExpr inner = F.subst(quantile, u, beta);
      return callFunction(F.Function(F.ConditionalExpression(inner,
          F.LessEqual(F.C0, F.Slot1, F.C1))), q);
    }

    /**
     * <code>Integrate(t^k*PDF(dist, t), {t, -Infinity, Infinity})</code> of a continuous
     * distribution, or {@link F#NIL}.
     */
    private static @AllowNIL IExpr rawMoment(IAST dist, int k, EvalEngine engine) {
      IExpr[] p = parts(dist);
      if (p == null || !p[0].isContinuousDistribution()) {
        return F.NIL;
      }
      ISymbol t = F.Dummy("t");
      IExpr density = TimeLimits.evaluateOrNil(F.PiecewiseExpand(density(p, t)), EXPAND_MILLIS);
      if (density.isNIL()) {
        return F.NIL;
      }
      IExpr integral = TimeLimits.evaluateOrNil(F.Integrate(F.Times(F.Power(t, F.ZZ(k)), density),
          F.list(t, F.CNInfinity, F.CInfinity)), INTEGRATE_MILLIS);
      if (integral.isAST(S.ConditionalExpression, 3)) {
        integral = integral.first();
      }
      return integral.isPresent() && integral.isFree(S.Integrate) && integral.isFree(t)
          ? integral
          : F.NIL;
    }

    /** The inner distribution if it is a discrete one, else {@code null}. */
    private static IAST innerDiscrete(IExpr distribution) {
      IExpr[] p = distribution.isAST() ? parts((IAST) distribution) : null;
      return p != null && p[0].isAST()
          && ((IAST) p[0]).headInstanceOf(IDiscreteDistribution.class) != null ? (IAST) p[0]
              : null;
    }

    @Override
    public int getSupportLowerBound(IExpr distribution) {
      IAST inner = innerDiscrete(distribution);
      return inner == null ? 0
          : inner.headInstanceOf(IDiscreteDistribution.class).getSupportLowerBound(inner);
    }

    @Override
    public int getSupportUpperBound(IExpr distribution) {
      IAST inner = innerDiscrete(distribution);
      return inner == null ? Integer.MAX_VALUE
          : inner.headInstanceOf(IDiscreteDistribution.class).getSupportUpperBound(inner);
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.argSize() != 2 || !dist.arg1().isList2()) {
        return F.NIL;
      }
      // of the arguments as given, which may be invalid
      IExpr[] p = {dist.arg1().first(), dist.arg1().second(), dist.arg2()};
      return F.And(F.Element(p[1], S.Integers), F.Element(p[2], S.Integers),
          F.LessEqual(F.C1, p[2]), F.LessEqual(p[2], p[1]));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr normal = normalMean(dist);
      if (normal.isPresent()) {
        return normal;
      }
      final EvalEngine engine = EvalEngine.get();
      final IExpr numeric = numericMean(dist, engine);
      return numeric.isPresent() ? numeric : rawMoment(dist, 1, engine);
    }

    /** The largest error of the numeric integral of the density, which is 1. */
    private static final double DENSITY_TOLERANCE = 1.0e-6;

    /**
     * The mean by numeric integration, if the parameters are numbers and one is inexact. It is
     * finite if the mean of the distribution is. The variable is measured from the median of the
     * order statistic in units of its interquartile range, so that the integration finds a narrow
     * density which is far from 0.
     */
    private static @AllowNIL IExpr numericMean(IAST dist, EvalEngine engine) {
      IExpr[] p = parts(dist);
      if (p == null || !p[0].isContinuousDistribution() || p[0].isFree(IExpr::isInexactNumber, false)
          || !p[0].isAST() || !((IAST) p[0]).forAll(x -> x.isNumericFunction(true))) {
        return F.NIL;
      }
      if (!engine.evalQuiet(F.Mean(p[0])).isReal()) {
        return F.NIL;
      }
      return TimeLimits.callOrNil(engine, () -> scaledMean(p, engine), INTEGRATE_MILLIS);
    }

    private static @AllowNIL IExpr scaledMean(IExpr[] p, EvalEngine engine) {
      final IAST order = F.binaryAST2(S.OrderDistribution, F.list(p[0], p[1]), p[2]);
      final double center = quantile(order, 0.5, engine);
      final double scale = quantile(order, 0.75, engine) - quantile(order, 0.25, engine);
      if (!Double.isFinite(center) || !(scale > 0.0) || Double.isInfinite(scale)) {
        return F.NIL;
      }
      final IExpr domain = engine.evalQuiet(F.unaryAST1(S.DistributionDomain, p[0]));
      double lower = Double.NEGATIVE_INFINITY;
      double upper = Double.POSITIVE_INFINITY;
      if (domain.isAST(S.Interval, 2) && domain.first().isList2()) {
        lower = (engine.evalQuiet(F.N(domain.first().first())).evalf() - center) / scale;
        upper = (engine.evalQuiet(F.N(domain.first().second())).evalf() - center) / scale;
      }
      final ISymbol z = F.Dummy("z");
      final IExpr density = engine.evalQuiet(F.Times(F.num(scale),
          density(p, F.Plus(F.num(center), F.Times(F.num(scale), z)))));
      final double one = integrate(density, z, lower, upper, engine);
      if (!(Math.abs(one - 1.0) < DENSITY_TOLERANCE)) {
        return F.NIL;
      }
      final double mean = integrate(F.Times(z, density), z, lower, upper, engine);
      return Double.isFinite(mean) ? F.num(center + scale * mean) : F.NIL;
    }

    /** The quantile, or NaN if it isn't a number. */
    private static double quantile(IAST dist, double q, EvalEngine engine) {
      final IExpr value = engine.evalQuiet(F.binaryAST2(S.InverseCDF, dist, F.num(q)));
      return value.isReal() ? value.evalf() : Double.NaN;
    }

    /** The integral over both sides of <code>z == 0</code>, or NaN if it isn't a number. */
    private static double integrate(IExpr integrand, ISymbol z, double lower, double upper,
        EvalEngine engine) {
      final IExpr left =
          engine.evalQuiet(F.NIntegrate(integrand, F.list(z, bound(lower), F.C0)));
      final IExpr right =
          engine.evalQuiet(F.NIntegrate(integrand, F.list(z, F.C0, bound(upper))));
      return left.isReal() && right.isReal() ? left.evalf() + right.evalf() : Double.NaN;
    }

    private static IExpr bound(double value) {
      return Double.isInfinite(value) ? (value > 0.0 ? F.CInfinity : F.CNInfinity) : F.num(value);
    }

    /**
     * The mean of an order statistic of up to 3 normal values: <code>mu + c*sigma</code> with
     * <code>c == 1/Sqrt(Pi)</code> for the larger of two and <code>3/(2*Sqrt(Pi))</code> for the
     * largest of three values; <code>-c</code> for the smallest one and <code>0</code> in the
     * middle.
     */
    private static @AllowNIL IExpr normalMean(IAST dist) {
      IExpr[] p = parts(dist);
      if (p == null || !p[0].isAST(S.NormalDistribution)) {
        return F.NIL;
      }
      int n = p[1].toIntDefault();
      int k = p[2].toIntDefault();
      if (n < 1 || n > 3 || k < 1) {
        return F.NIL;
      }
      IAST normal = (IAST) p[0];
      IExpr mu = normal.argSize() == 2 ? normal.arg1() : F.C0;
      IExpr sigma = normal.argSize() == 2 ? normal.arg2() : F.C1;
      int side = Integer.signum(2 * k - n - 1);
      IExpr c = n == 3 ? F.QQ(3 * side, 2) : F.ZZ(side);
      return EvalEngine.get()
          .evaluate(F.Plus(mu, F.Times(c, sigma, F.Power(S.Pi, F.CN1D2))));
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      IExpr mean = rawMoment(dist, 1, engine);
      if (mean.isNIL()) {
        return F.NIL;
      }
      IExpr second = rawMoment(dist, 2, engine);
      return second.isNIL() ? F.NIL
          : engine.evaluate(F.Together(F.Subtract(second, F.Sqr(mean))));
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  // ---------------------------------------------------------------- multivariate

  /** Samples of a distribution with numeric parameters, or {@link F#NIL}. */
  @FunctionalInterface
  interface Sampler {
    @AllowNIL
    IExpr sample(IExpr[] parameters, java.util.Random random, int size, EvalEngine engine);
  }

  /** The formulas of a distribution of points (vectors or matrices). */
  static final class PointFormulas {
    final int minArgs;
    final int maxArgs;
    Function<IAST, IExpr[]> parameters;
    /** Whether a point fits the parameters, such as a vector of the right length. */
    java.util.function.BiPredicate<IExpr[], IExpr> fits;
    /** Whether a point is a vector, so that a matrix is a list of points. */
    boolean vectorPoints;
    /** Whether a point which fits has the density 0, beyond what the template tells. */
    java.util.function.Predicate<IExpr> outside = x -> false;
    Template assumptions;
    Template pdf;
    Template mean;
    Template variance;
    Template covariance;
    Sampler sampler;

    PointFormulas(int minArgs, int maxArgs) {
      this.minArgs = minArgs;
      this.maxArgs = maxArgs;
      this.parameters = ast -> ast.argSize() == minArgs ? arguments(ast) : null;
    }

    PointFormulas parameters(Function<IAST, IExpr[]> extractor) {
      parameters = extractor;
      return this;
    }

    /** Points are vectors of the length <code>length(parameters)</code>. */
    PointFormulas vectors(java.util.function.ToIntFunction<IExpr[]> length) {
      fits = (p, x) -> x.isList() && x.argSize() == length.applyAsInt(p)
          && !((IAST) x).exists(coordinate -> coordinate.isList());
      vectorPoints = true;
      return this;
    }

    PointFormulas fits(java.util.function.BiPredicate<IExpr[], IExpr> test) {
      fits = test;
      return this;
    }

    PointFormulas outside(java.util.function.Predicate<IExpr> test) {
      outside = test;
      return this;
    }

    PointFormulas assumptions(String s) {
      assumptions = new Template(s);
      return this;
    }

    PointFormulas pdf(String s) {
      pdf = new Template(s);
      return this;
    }

    PointFormulas mean(String s) {
      mean = new Template(s);
      return this;
    }

    PointFormulas variance(String s) {
      variance = new Template(s);
      return this;
    }

    PointFormulas covariance(String s) {
      covariance = new Template(s);
      return this;
    }

    PointFormulas sampler(Sampler s) {
      sampler = s;
      return this;
    }
  }

  /**
   * A distribution of points: <code>PDF(dist, point)</code> takes the whole point, and the mean,
   * the variances and the covariance matrix come from formulas in the parameters.
   */
  private abstract static class PointDistribution extends AbstractEvaluator
      implements IPDF, IStatistics, ICovariance, org.matheclipse.core.interfaces.statistics.IRandomVariate {
    final PointFormulas formulas;

    PointDistribution(PointFormulas formulas) {
      this.formulas = formulas;
    }

    IExpr[] parameters(IAST dist) {
      return dist.argSize() >= formulas.minArgs && dist.argSize() <= formulas.maxArgs
          ? formulas.parameters.apply(dist)
          : null;
    }

    @AllowNIL
    private IExpr value(Template template, IAST dist) {
      IExpr[] p = parameters(dist);
      return template == null || p == null ? F.NIL : template.instantiate(p, F.NIL);
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null || formulas.pdf == null || !x.isPresent()) {
        return F.NIL;
      }
      if (formulas.vectorPoints && x.isList() && x.argSize() > 0
          && ((IAST) x).forAll(point -> point.isList())) {
        return ((IAST) x).map(point -> pdf(dist, point, engine).orElse(F.PDF(dist, point)));
      }
      if (!formulas.fits.test(p, x)) {
        return F.NIL;
      }
      return formulas.outside.test(x) ? F.C0 : formulas.pdf.instantiate(p, x);
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return value(formulas.assumptions, dist);
    }

    /** Parameters whose assumptions are <code>False</code> leave the properties unevaluated. */
    @Override
    public @AllowNIL IAST checkParameters(IAST dist) {
      return invalidParameters(dist, parameterAssumptions(dist)) ? F.NIL : dist;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return checkParameters(dist).isPresent() ? value(formulas.mean, dist) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      return checkParameters(dist).isPresent() ? value(formulas.variance, dist) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr covariance(IAST dist, EvalEngine engine) {
      return value(formulas.covariance, dist);
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      IExpr[] p = parameters(dist);
      return p == null || formulas.sampler == null || checkParameters(dist).isNIL() ? F.NIL
          : formulas.sampler.sample(p, random, size, EvalEngine.get());
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return new int[] {formulas.minArgs, formulas.maxArgs};
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class DiscretePoints extends PointDistribution
      implements IDiscreteDistribution, ICDF {
    /** The largest number of points which a CDF adds up. */
    private static final int MAX_POINTS = 100_000;

    DiscretePoints(PointFormulas formulas) {
      super(formulas);
    }

    /**
     * The sum of the probabilities of the integer points <code>0 &lt;= y &lt;= x</code>, for a
     * point <code>x</code> of real numbers.
     */
    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = parameters(dist);
      if (p == null || !x.isList() || !formulas.fits.test(p, x)) {
        return F.NIL;
      }
      int n = x.argSize();
      int[] upper = new int[n];
      long count = 1;
      for (int i = 0; i < n; i++) {
        IExpr coordinate = x.getAt(i + 1);
        if (!coordinate.isReal()) {
          return F.NIL;
        }
        upper[i] = engine.evaluate(F.Floor(coordinate)).toIntDefault(Integer.MIN_VALUE);
        if (upper[i] == Integer.MIN_VALUE) {
          return F.NIL;
        }
        if (upper[i] < 0) {
          return F.C0;
        }
        count *= upper[i] + 1L;
        if (count > MAX_POINTS) {
          return F.NIL;
        }
      }
      int[] point = new int[n];
      IASTAppendable sum = F.PlusAlloc((int) count);
      for (long k = 0; k < count; k++) {
        IASTAppendable y = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          y.append(F.ZZ(point[i]));
        }
        sum.append(engine.evaluate(formulas.pdf.instantiate(p, y)));
        // the next point of the box, the first coordinate counting fastest
        for (int i = 0; i < n && ++point[i] > upper[i]; i++) {
          point[i] = 0;
        }
        engine.checkTimeLimit();
      }
      return engine.evaluate(sum);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      return F.NIL;
    }
  }

  private static final class ContinuousPoints extends PointDistribution
      implements IContinuousDistribution {
    ContinuousPoints(PointFormulas formulas) {
      super(formulas);
    }
  }

  /** A list of doubles, or {@code null} unless every entry is a finite number. */
  static double[] doubles(IExpr list) {
    if (!list.isList()) {
      return null;
    }
    double[] d = new double[list.argSize()];
    for (int i = 0; i < d.length; i++) {
      d[i] = list.getAt(i + 1).evalfNaN();
      if (!Double.isFinite(d[i])) {
        return null;
      }
    }
    return d;
  }

  private static IAST integers(long[] values) {
    IASTAppendable list = F.ListAlloc(values.length);
    for (long v : values) {
      list.append(F.ZZ(v));
    }
    return list;
  }

  static IAST reals(double[] values) {
    IASTAppendable list = F.ListAlloc(values.length);
    for (double v : values) {
      list.append(F.num(v));
    }
    return list;
  }

  /** Whether a coordinate of a point of counts is a number which is no integer. */
  private static boolean hasFraction(IExpr point) {
    return ((IAST) point).exists(v -> v.isNumber() && !v.isNumIntValue());
  }

  /** Whether a numeric matrix is not symmetric positive definite. */
  private static boolean notPositiveDefinite(IExpr matrix) {
    boolean numeric = ((IAST) matrix)
        .forAll(row -> row.isList() && ((IAST) row).forAll(v -> v.isNumericFunction()));
    return numeric && EvalEngine.get()
        .evaluate(F.And(F.unaryAST1(S.SymmetricMatrixQ, matrix),
            F.unaryAST1(S.PositiveDefiniteMatrixQ, matrix)))
        .isFalse();
  }

  /** <code>MultinomialDistribution(n, {p1, ...})</code>. */
  static PointFormulas multinomial() {
    return new PointFormulas(2, 2).vectors(p -> p[1].argSize())
        .outside(ClosedFormDistributions::hasFraction)
        .assumptions("Element(#1,Integers)&&#1>=0&&Min(#2)>=0&&Total(#2)==1")
        .pdf("Piecewise({{#1!*Apply(Times,#2^x/x!),Total(x)==#1&&Min(x)>=0}},0)")
        .mean("#1*#2").variance("#1*#2*(1-#2)")
        .covariance("#1*(DiagonalMatrix(#2)-Outer(Times,#2,#2))")
        // one binomial count after the other, of what is left
        .sampler((p, random, size, engine) -> {
          int n = p[0].toIntDefault(-1);
          double[] q = doubles(p[1]);
          if (n < 0 || q == null) {
            return F.NIL;
          }
          org.hipparchus.random.RandomDataGenerator generator =
              RandomFunctions.randomDataGenerator(random);
          IASTAppendable samples = F.ListAlloc(size);
          for (int s = 0; s < size; s++) {
            long[] counts = new long[q.length];
            int left = n;
            double rest = 1.0;
            for (int i = 0; i < q.length - 1 && left > 0; i++) {
              double share = rest > 0.0 ? Math.min(1.0, Math.max(0.0, q[i] / rest)) : 0.0;
              counts[i] = generator.nextDeviate(
                  new org.hipparchus.distribution.discrete.BinomialDistribution(left, share));
              left -= counts[i];
              rest -= q[i];
            }
            counts[q.length - 1] += left;
            samples.append(integers(counts));
            engine.checkTimeLimit();
          }
          return samples;
        });
  }

  /**
   * <code>NegativeMultinomialDistribution(n, {p1, ...})</code>: the counts of the outcomes with
   * the probabilities <code>p_i</code> before the n-th outcome with the probability <code>1 -
   * Total(p)</code>.
   */
  static PointFormulas negativeMultinomial() {
    String p0 = "(1-Total(#2))";
    return new PointFormulas(2, 2).vectors(p -> p[1].argSize())
        .outside(ClosedFormDistributions::hasFraction)
        .assumptions("#1>0&&Min(#2)>=0&&Total(#2)<1")
        .pdf("Piecewise({{Gamma(#1+Total(x))/(Gamma(#1)*Apply(Times,x!))*" + p0
            + "^#1*Apply(Times,#2^x),Min(x)>=0}},0)")
        .mean("#1*#2/" + p0).variance("#1*#2*(" + p0 + "+#2)/" + p0 + "^2")
        .covariance("#1*(Outer(Times,#2,#2)/" + p0 + "^2+DiagonalMatrix(#2)/" + p0 + ")")
        // a Gamma distributed rate for independent Poisson counts
        .sampler((p, random, size, engine) -> {
          double n = p[0].evalfNaN();
          double[] q = doubles(p[1]);
          if (!(n > 0.0) || q == null) {
            return F.NIL;
          }
          double rest = 1.0;
          for (double v : q) {
            rest -= v;
          }
          org.hipparchus.random.RandomDataGenerator generator =
              RandomFunctions.randomDataGenerator(random);
          IASTAppendable samples = F.ListAlloc(size);
          for (int s = 0; s < size; s++) {
            double g = generator
                .nextDeviate(new org.hipparchus.distribution.continuous.GammaDistribution(n, 1.0));
            long[] counts = new long[q.length];
            for (int i = 0; i < q.length; i++) {
              double rate = g * q[i] / rest;
              counts[i] = rate > 0.0 ? generator.nextDeviate(
                  new org.hipparchus.distribution.discrete.PoissonDistribution(rate)) : 0L;
            }
            samples.append(integers(counts));
            engine.checkTimeLimit();
          }
          return samples;
        });
  }

  /**
   * <code>DirichletDistribution({alpha1, ..., alpha_m})</code>: the points <code>{x1, ...,
   * x_(m-1)}</code> with positive coordinates of a sum below <code>1</code>; the last coordinate
   * is <code>1 - Total(x)</code>.
   */
  static PointFormulas dirichlet() {
    String a0 = "Total(#1)";
    String a = "Most(#1)";
    return new PointFormulas(1, 1).vectors(p -> p[0].argSize() - 1)
        .assumptions("Min(#1)>0&&Length(#1)>=2")
        .pdf("Piecewise({{Gamma(" + a0 + ")/Apply(Times,Gamma(#1))*Apply(Times,x^(" + a
            + "-1))*(1-Total(x))^(Last(#1)-1),Min(x)>0&&Total(x)<1}},0)")
        .mean(a + "/" + a0).variance(a + "*(" + a0 + "-" + a + ")/(" + a0 + "^2*(" + a0 + "+1))")
        .covariance("(" + a0 + "*DiagonalMatrix(" + a + ")-Outer(Times," + a + "," + a + "))/("
            + a0 + "^2*(" + a0 + "+1))")
        // normalized Gamma variables
        .sampler((p, random, size, engine) -> {
          double[] alpha = doubles(p[0]);
          if (alpha == null || alpha.length < 2) {
            return F.NIL;
          }
          org.hipparchus.random.RandomDataGenerator generator =
              RandomFunctions.randomDataGenerator(random);
          IASTAppendable samples = F.ListAlloc(size);
          for (int s = 0; s < size; s++) {
            double[] g = new double[alpha.length];
            double total = 0.0;
            for (int i = 0; i < alpha.length; i++) {
              g[i] = generator.nextDeviate(
                  new org.hipparchus.distribution.continuous.GammaDistribution(alpha[i], 1.0));
              total += g[i];
            }
            double[] point = new double[alpha.length - 1];
            for (int i = 0; i < point.length; i++) {
              point[i] = g[i] / total;
            }
            samples.append(reals(point));
            engine.checkTimeLimit();
          }
          return samples;
        });
  }

  /**
   * <code>WishartMatrixDistribution(nu, sigma)</code>: the distribution of <code>Sum(z_i .
   * z_i^T)</code> for <code>nu</code> normal vectors <code>z_i</code> with the covariance matrix
   * <code>sigma</code>.
   */
  static PointFormulas wishartMatrix() {
    String m = "Length(#2)";
    return new PointFormulas(2, 2)
        .fits((p, x) -> x.isMatrix() != null && p[1].isMatrix() != null
            && x.argSize() == p[1].argSize() && x.first().argSize() == p[1].argSize())
        .outside(ClosedFormDistributions::notPositiveDefinite)
        .assumptions("SymmetricMatrixQ(#2)&&#1>" + m
            + "-1&&If(MatrixQ(#2,NumericQ),PositiveDefiniteMatrixQ(#2),True)")
        .pdf("Det(x)^((#1-" + m + "-1)/2)*E^(-Tr(Inverse(#2).x)/2)/(2^(#1*" + m + "/2)*Det(#2)^(#1/2)"
            + "*Pi^(" + m + "*(" + m + "-1)/4)*Product(Gamma(#1/2+(1-j)/2),{j,1," + m + "}))")
        .mean("#1*#2").variance("#1*(#2^2+Outer(Times,Diagonal(#2),Diagonal(#2)))")
        // Bartlett: L.A.A^T.L^T for the Cholesky factor L of sigma
        .sampler((p, random, size, engine) -> {
          double nu = p[0].evalfNaN();
          org.hipparchus.linear.RealMatrix sigma = p[1].toRealMatrix();
          if (!(nu > 0.0) || sigma == null) {
            return F.NIL;
          }
          int dim = sigma.getRowDimension();
          org.hipparchus.linear.RealMatrix l;
          try {
            l = new org.hipparchus.linear.CholeskyDecomposition(sigma).getL();
          } catch (RuntimeException rex) {
            return F.NIL;
          }
          org.hipparchus.random.RandomDataGenerator generator =
              RandomFunctions.randomDataGenerator(random);
          IASTAppendable samples = F.ListAlloc(size);
          for (int s = 0; s < size; s++) {
            org.hipparchus.linear.RealMatrix a =
                org.hipparchus.linear.MatrixUtils.createRealMatrix(dim, dim);
            for (int i = 0; i < dim; i++) {
              a.setEntry(i, i, Math.sqrt(generator.nextDeviate(
                  new org.hipparchus.distribution.continuous.ChiSquaredDistribution(nu - i))));
              for (int j = 0; j < i; j++) {
                a.setEntry(i, j, generator.nextNormal(0.0, 1.0));
              }
            }
            org.hipparchus.linear.RealMatrix la = l.multiply(a);
            samples.append(new org.matheclipse.core.expression.ASTRealMatrix(
                la.multiply(la.transpose()), false));
            engine.checkTimeLimit();
          }
          return samples;
        });
  }

  /**
   * <code>CompoundPoissonDistribution(lambda, dist)</code>: the sum of a Poisson distributed
   * number, with the mean <code>lambda</code>, of independent values with the distribution
   * <code>dist</code>. For a discrete <code>dist</code> on the non-negative integers the
   * probabilities of an integer come from Panjer's recursion <code>P(k) = lambda/k*Sum(j*f(j)*P(k-j),
   * {j, 1, k})</code>, <code>P(0) = E^(lambda*(f(0)-1))</code>.
   */
  private static final class CompoundPoisson extends AbstractEvaluator
      implements IContinuousDistribution, IDiscreteDistribution, IPDF, ICDF, IStatistics,
      org.matheclipse.core.interfaces.statistics.IRandomVariate {

    /** The largest integer whose probability is computed by the recursion. */
    private static final int MAX_TERMS = 1000;

    @Override
    public int kind(IAST distribution) {
      if (distribution.isAST2()) {
        return distribution.arg2().isDiscreteDistribution() ? DISCRETE : CONTINUOUS;
      }
      return 0;
    }

    private static boolean valid(IAST dist) {
      return dist.isAST2() && !assumptionsFail(F.Greater(dist.arg1(), F.C0))
          && (dist.arg2().isDiscreteDistribution() || dist.arg2().isContinuousDistribution());
    }

    /**
     * Whether the values of the inner distribution are <code>&gt;= 0</code>: only then the sum has
     * no negative values and the recursion is valid.
     */
    private static boolean isCounting(IAST dist, EvalEngine engine) {
      return engine.evaluate(F.CDF(dist.arg2(), F.CN1)).isZero();
    }

    /** <code>P(0), ..., P(k)</code>, or {@code null}. */
    private static IExpr[] probabilities(IAST dist, int k, EvalEngine engine) {
      IExpr lambda = dist.arg1();
      IExpr inner = dist.arg2();
      if (!isCounting(dist, engine)) {
        return null;
      }
      IExpr[] f = new IExpr[k + 1];
      for (int j = 0; j <= k; j++) {
        f[j] = engine.evaluate(F.PDF(inner, F.ZZ(j)));
        if (!f[j].isNumericFunction()) {
          return null;
        }
      }
      IExpr[] probability = new IExpr[k + 1];
      probability[0] = engine.evaluate(F.Exp(F.Times(lambda, F.Subtract(f[0], F.C1))));
      for (int n = 1; n <= k; n++) {
        IASTAppendable sum = F.PlusAlloc(n);
        for (int j = 1; j <= n; j++) {
          sum.append(F.Times(F.ZZ(j), f[j], probability[n - j]));
        }
        probability[n] = engine.evaluate(F.Expand(F.Times(lambda, F.QQ(1, n), sum)));
        engine.checkTimeLimit();
      }
      return probability;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      if (!valid(dist) || !dist.arg2().isDiscreteDistribution() || !x.isPresent()) {
        return F.NIL;
      }
      if (x.isList()) {
        return ((IAST) x).map(v -> pdf(dist, v, engine).orElse(F.PDF(dist, v)));
      }
      if (x.isNumber() && !x.isNumIntValue()) {
        return F.C0;
      }
      if (!x.isNumber() && dist.arg2().isAST(S.GeometricDistribution, 2)) {
        // the non-zero geometric values are a thinned Poisson number: a Polya-Aeppli distribution
        IExpr q = F.Subtract(F.C1, dist.arg2().first());
        return engine.evaluate(F.PDF(
            F.binaryAST2(S.PolyaAeppliDistribution, F.Times(dist.arg1(), q), q), x));
      }
      int k = x.toIntDefault(-1);
      if (x.isNumIntValue() && x.isNegative()) {
        return isCounting(dist, engine) ? F.C0 : F.NIL;
      }
      if (k < 0 || k > MAX_TERMS || !dist.arg1().isNumericFunction()) {
        return F.NIL;
      }
      IExpr[] probability = probabilities(dist, k, engine);
      return probability == null ? F.NIL : numeric(probability[k], x, engine);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      if (!valid(dist) || !dist.arg2().isDiscreteDistribution() || !x.isReal()) {
        return F.NIL;
      }
      int k = engine.evaluate(F.Floor(x)).toIntDefault(Integer.MIN_VALUE);
      if (k < 0) {
        return k == Integer.MIN_VALUE || !isCounting(dist, engine) ? F.NIL : F.C0;
      }
      if (k > MAX_TERMS || !dist.arg1().isNumericFunction()) {
        return F.NIL;
      }
      IExpr[] probability = probabilities(dist, k, engine);
      return probability == null ? F.NIL
          : numeric(engine.evaluate(F.Plus(probability)), x, engine);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return valid(dist) ? F.Times(dist.arg1(), F.Mean(dist.arg2())) : F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      return valid(dist)
          ? F.Times(dist.arg1(), F.Plus(F.Variance(dist.arg2()), F.Sqr(F.Mean(dist.arg2()))))
          : F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      return dist.isAST2() ? F.Greater(dist.arg1(), F.C0) : F.NIL;
    }

    /** A Poisson number of values of the inner distribution, added up. */
    @Override
    public @AllowNIL IExpr randomVariate(java.util.Random random, IAST dist, int size) {
      double lambda = dist.isAST2() ? dist.arg1().evalfNaN() : Double.NaN;
      if (!valid(dist) || !(lambda > 0.0)) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      org.hipparchus.random.RandomDataGenerator generator =
          RandomFunctions.randomDataGenerator(random);
      org.hipparchus.distribution.discrete.PoissonDistribution poisson =
          new org.hipparchus.distribution.discrete.PoissonDistribution(lambda);
      IASTAppendable samples = F.ListAlloc(size);
      for (int s = 0; s < size; s++) {
        int count = generator.nextDeviate(poisson);
        if (count == 0) {
          samples.append(F.C0);
          continue;
        }
        IExpr values = engine.evaluate(F.RandomVariate(dist.arg2(), F.ZZ(count)));
        if (!values.isList()) {
          return F.NIL;
        }
        samples.append(engine.evaluate(F.Total(values)));
        engine.checkTimeLimit();
      }
      return samples;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public int status() {
      // no PDF, CDF and Quantile for a continuous inner distribution
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  // ---------------------------------------------------------------- registration

  private static class Initializer {
    private static void init() {
      S.ChiDistribution.setEvaluator(new Continuous(chi()));
      S.NegativeBinomialDistribution.setEvaluator(new Discrete(negativeBinomial(), p -> 0L,
          (p, k) -> Gamma.logGamma(k + p[0]) - Gamma.logGamma(p[0]) - Gamma.logGamma(k + 1.0)
              + p[0] * Math.log(p[1]) + k * Math.log1p(-p[1]),
          p -> 1.0 - p[1]));
      S.PascalDistribution.setEvaluator(new Discrete(pascal(), p -> (long) Math.ceil(p[0]),
          (p, k) -> Gamma.logGamma(k) - Gamma.logGamma(p[0]) - Gamma.logGamma(k - p[0] + 1.0)
              + p[0] * Math.log(p[1]) + (k - p[0]) * Math.log1p(-p[1]),
          p -> 1.0 - p[1]));
      S.BetaNegativeBinomialDistribution.setEvaluator(new Discrete(betaNegativeBinomial(),
          p -> 0L,
          (p, k) -> Gamma.logGamma(p[2] + k) - Gamma.logGamma(k + 1.0) - Gamma.logGamma(p[2])
              + Beta.logBeta(p[0] + p[2], p[1] + k) - Beta.logBeta(p[0], p[1]),
          p -> 1.0));
      S.ExtremeValueDistribution.setEvaluator(new Continuous(extremeValue()));
      S.LevyDistribution.setEvaluator(new Continuous(levy()));
      S.ArcSinDistribution.setEvaluator(new Continuous(arcSin()));
      S.PowerDistribution.setEvaluator(new Continuous(power()));
      S.PERTDistribution.setEvaluator(new Continuous(pert()));
      S.BeniniDistribution.setEvaluator(new Continuous(benini()));
      S.LindleyDistribution.setEvaluator(new Continuous(lindley()));
      S.BirnbaumSaundersDistribution.setEvaluator(new Continuous(birnbaumSaunders()));
      S.DagumDistribution.setEvaluator(new Continuous(dagum()));
      S.LogGammaDistribution.setEvaluator(new Continuous(logGamma()));
      S.ExpGammaDistribution.setEvaluator(new Continuous(expGamma()));
      S.HyperbolicDistribution.setEvaluator(new Continuous(hyperbolic()));
      S.VarianceGammaDistribution.setEvaluator(new Continuous(varianceGamma()));
      S.TsallisQGaussianDistribution.setEvaluator(new Continuous(tsallisQGaussian()));
      S.HoytDistribution.setEvaluator(new Continuous(hoyt()));
      S.NoncentralFRatioDistribution.setEvaluator(new Continuous(noncentralFRatio()));
      S.HotellingTSquareDistribution.setEvaluator(new Continuous(hotellingTSquare()));
      S.TukeyLambdaDistribution.setEvaluator(new QuantileDefined(tukeyLambda(), TUKEY_LAMBDA));
      S.WakebyDistribution.setEvaluator(new QuantileDefined(wakeby(), WAKEBY));
      S.StableDistribution.setEvaluator(
          new Delegating(stable(), ClosedFormDistributions::stableEquivalent));
      S.JohnsonDistribution.setEvaluator(new Continuous(johnson()));
      S.NoncentralStudentTDistribution.setEvaluator(new Continuous(noncentralStudentT()));
      S.PolyaAeppliDistribution.setEvaluator(new Discrete(polyaAeppli(), p -> 0L,
          ClosedFormDistributions::polyaAeppliLog, p -> p[1]));
      S.SkellamDistribution.setEvaluator(new Skellam());
      S.HyperexponentialDistribution.setEvaluator(new Continuous(hyperexponential()));
      S.CoxianDistribution.setEvaluator(new Continuous(coxian()));
      S.OrderDistribution.setEvaluator(new Ordered());
      S.MultinomialDistribution.setEvaluator(new DiscretePoints(multinomial()));
      S.NegativeMultinomialDistribution.setEvaluator(new DiscretePoints(negativeMultinomial()));
      S.DirichletDistribution.setEvaluator(new ContinuousPoints(dirichlet()));
      S.WishartMatrixDistribution.setEvaluator(new ContinuousPoints(wishartMatrix()));
      S.CompoundPoissonDistribution.setEvaluator(new CompoundPoisson());
    }
  }

  public static void initialize() {
    Initializer.init();
  }
}
