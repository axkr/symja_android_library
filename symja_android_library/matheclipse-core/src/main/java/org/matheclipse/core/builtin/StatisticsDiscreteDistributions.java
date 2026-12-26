package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;
import java.util.function.LongToDoubleFunction;
import java.util.function.Supplier;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.hipparchus.special.Beta;
import org.hipparchus.special.Gamma;
import org.hipparchus.random.RandomDataGenerator;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.TimeoutException;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.util.CompensatedSum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.ICDF;
import org.matheclipse.core.interfaces.statistics.ICentralMoment;
import org.matheclipse.core.interfaces.statistics.ICovariance;
import org.matheclipse.core.interfaces.statistics.IDiscreteDistribution;
import org.matheclipse.core.interfaces.statistics.IIntegerDistribution;
import org.matheclipse.core.interfaces.statistics.IGeneratingFunction;
import org.matheclipse.core.interfaces.statistics.IPDF;
import org.matheclipse.core.interfaces.statistics.IRandomVariate;
import org.matheclipse.core.interfaces.statistics.IStatistics;

public class StatisticsDiscreteDistributions {

  /** The tolerance of {@link #discreteQuantile} in units in the last place of the probability. */
  private static final double QUANTILE_TIE_ULPS = 64.0;

  /**
   * The smallest <code>k</code> with <code>cdf(k) >= q</code> by exact comparisons, starting from
   * the quantile <code>k</code> of the machine CDF, which is at most a step off.
   *
   * @param cdf the exact cumulative distribution function
   */
  private static long exactQuantile(long k, long lo, long hi, IExpr q,
      java.util.function.LongFunction<IExpr> cdf, EvalEngine engine) {
    for (int step = 0; step < 4 && k > lo; step++) {
      IExpr below = cdf.apply(k - 1);
      if (below.isNIL() || !engine.evalTrue(F.GreaterEqual(below, q))) {
        break;
      }
      k--;
    }
    for (int step = 0; step < 4 && k < hi; step++) {
      IExpr at = cdf.apply(k);
      if (at.isNIL() || !engine.evalTrue(F.Less(at, q))) {
        break;
      }
      k++;
    }
    return k;
  }

  /** The relative distance of a machine CDF value and the probability where it may be a tie. */
  private static final double EXACT_TIE = 1.0e-9;

  /** The time limit of the exact comparisons of {@link #exactProbabilityQuantile}. */
  private static final long EXACT_QUANTILE_MILLIS = 1000L;

  /**
   * The quantile of a discrete distribution at an exact probability <code>k</code> strictly
   * between 0 and 1. A probability above <code>1/2</code> is searched with the survival function
   * and <code>1-k</code>, which keeps the digits of a probability like <code>1-1/10^20</code>.
   * Where the machine function at the result is a tie with the probability, the neighbours are
   * compared with the exact CDF under a time limit.
   *
   * @param guess a start of the search for a machine probability
   * @param cdf the machine CDF
   * @param survival the machine survival function <code>1-cdf</code>
   * @param exactCdf the exact CDF, or <code>null</code> if the parameters are inexact
   * @return {@link F#NIL} if the probability isn't representable
   */
  private static @AllowNIL IExpr exactProbabilityQuantile(IExpr k, long lo, long hi,
      java.util.function.DoubleToLongFunction guess, LongToDoubleFunction cdf,
      LongToDoubleFunction survival, java.util.function.LongFunction<IExpr> exactCdf,
      EvalEngine engine) {
    final double q = k.evalfNaN();
    final double t = engine.evalQuiet(F.Subtract(F.C1, k)).evalfNaN();
    if (!(q >= 0.0) || !(t >= 0.0)) {
      return F.NIL;
    }
    final long quantile;
    final boolean tie;
    if (q <= 0.5) {
      if (q == 0.0) {
        // a probability below the machine range: the CDF at the lowest value is above it
        return cdf.applyAsDouble(lo) > 0.0 ? F.ZZ(lo) : F.NIL;
      }
      quantile = discreteQuantile(q, guess.applyAsLong(q), lo, hi, cdf);
      tie = isTie(cdf.applyAsDouble(quantile), q)
          || (quantile > lo && isTie(cdf.applyAsDouble(quantile - 1), q));
    } else {
      if (t == 0.0) {
        return F.NIL;
      }
      // the smallest j with survival(j) <= 1-k
      quantile = discreteQuantile(-t, guess.applyAsLong(Math.min(q, 1.0 - 1.0e-16)), lo, hi,
          j -> -survival.applyAsDouble(j));
      tie = isTie(survival.applyAsDouble(quantile), t)
          || (quantile > lo && isTie(survival.applyAsDouble(quantile - 1), t));
    }
    if (tie && exactCdf != null) {
      IExpr exact = TimeLimits.callOrNil(engine,
          () -> F.ZZ(exactQuantile(quantile, lo, hi, k, exactCdf, engine)), EXACT_QUANTILE_MILLIS);
      if (exact.isPresent()) {
        return exact;
      }
    }
    return F.ZZ(quantile);
  }

  /** Test if the machine probability <code>value</code> may be a tie with <code>p</code>. */
  private static boolean isTie(double value, double p) {
    return Math.abs(value - p) <= EXACT_TIE * p;
  }

  /**
   * The quantile of a discrete distribution: the smallest integer <code>k</code> in
   * <code>[lo, hi]</code> whose cumulative distribution function reaches <code>q</code>.
   *
   * <p>
   * The caller supplies an initial guess from a continuous approximation; from there the bracket
   * is widened by doubling and then bisected, so a guess which is off by a few units costs a
   * handful of CDF evaluations and a badly wrong one still terminates in <code>O(log)</code>
   * steps. The search is exact at a tie, which is what makes
   * <code>Quantile(BinomialDistribution(10, 1/2), 1/2)</code> come out as <code>5</code>.
   * </p>
   *
   * <p>
   * A probability within {@link #QUANTILE_TIE_ULPS} units in the last place above a CDF value is
   * taken for that value: the machine CDF rounds a tie to either side.
   * </p>
   *
   * @param probability the probability, strictly between <code>0</code> and <code>1</code>, or for
   *        a negated survival function <code>cdf</code> the negated probability of the tail
   * @param guess a starting point, not required to be inside <code>[lo, hi]</code>
   * @param lo the lowest value of the support
   * @param hi the highest value of the support
   * @param cdf the cumulative distribution function of the distribution
   * @return the smallest <code>k</code> with <code>cdf(k) >= q</code>
   */
  private static long discreteQuantile(double probability, long guess, long lo, long hi,
      LongToDoubleFunction cdf) {
    // a machine probability which is a CDF value up to rounding, like 0.65625 of
    // BinomialDistribution(6, 0.5) at 3, belongs to that value
    final double q = probability - QUANTILE_TIE_ULPS * Math.ulp(probability);
    // invariant: cdf(lower) < q <= cdf(upper), with lo-1 and hi as the virtual end points
    long lower = lo - 1;
    long upper = hi;
    long k = Math.max(lo, Math.min(hi, guess));
    long step = 1;
    if (cdf.applyAsDouble(k) >= q) {
      upper = k;
      while (upper > lo) {
        long next = Math.max(lo, upper - step);
        if (cdf.applyAsDouble(next) < q) {
          lower = next;
          break;
        }
        upper = next;
        step <<= 1;
      }
    } else {
      lower = k;
      while (lower < hi) {
        long next = Math.min(hi, lower + step);
        if (cdf.applyAsDouble(next) >= q) {
          upper = next;
          break;
        }
        lower = next;
        step <<= 1;
      }
    }
    while (upper - lower > 1) {
      long mid = lower + (upper - lower) / 2;
      if (cdf.applyAsDouble(mid) >= q) {
        upper = mid;
      } else {
        lower = mid;
      }
    }
    return upper;
  }

  /**
   * Cornish-Fisher expansion of the quantile of a distribution with the given first three moments,
   * used only as the starting point of {@link #discreteQuantile}.
   */
  /**
   * Upper end of the {@link #discreteQuantile} search for the unbounded Poisson support. The
   * bracket is found by doubling from the Cornish-Fisher guess, so this only bounds the runtime of
   * a pathological input.
   */
  private static final long POISSON_QUANTILE_LIMIT = 1L << 62;

  private static long cornishFisherGuess(double q, double mean, double sd, double skewness) {
    double z = org.hipparchus.util.FastMath.sqrt(2.0) * org.hipparchus.special.Erf.erfInv(2.0 * q - 1.0);
    double x = mean + sd * z + skewness * (z * z - 1.0) / 6.0;
    if (!Double.isFinite(x)) {
      return Math.round(mean);
    }
    return (long) org.hipparchus.util.FastMath.floor(x + 0.5);
  }

  /** Upper end of the inverse CDF search of {@link Survival} for an unbounded support. */
  private static final long SAMPLE_SEARCH_LIMIT = 1L << 62;

  /** Largest support which {@link #sampleBySurvival} callers tabulate. */
  private static final int SAMPLE_TABLE_LIMIT = 1 << 22;

  /** Number of terms of the Zipf zeta sum which are summed explicitly before Euler-Maclaurin. */
  private static final int ZIPF_TABLE_SIZE = 1024;

  /**
   * A discrete distribution with numeric parameters, described by its support <code>[lo, hi]</code>
   * and its survival function <code>P(X > k)</code>. Used for inverse transform sampling and for
   * the numeric <code>InverseCDF</code>.
   *
   * <p>
   * Quantiles test <code>S(k) <= 1 - q</code>, where <code>1 - q</code> is exact. Computing
   * <code>CDF(k) = 1 - S(k)</code> instead would round every tail probability below
   * <code>2^-53</code> away, which matters for the heavy tails of <code>ZipfDistribution</code>
   * and <code>WaringYuleDistribution</code>. {@link #discreteQuantile} does the search on
   * <code>-S(k) >= q - 1</code>, which is the same condition.
   * </p>
   */
  private static final class Survival {
    final long lo;
    /** the highest value of the support, or {@link #SAMPLE_SEARCH_LIMIT} if unbounded */
    final long hi;
    /** <code>P(X > k)</code> for <code>k</code> in <code>[lo, hi]</code> */
    final LongToDoubleFunction survival;
    /**
     * for an unbounded support, maps <code>1 - q</code> to the logarithm of the quantile beyond
     * {@link #SAMPLE_SEARCH_LIMIT}; <code>null</code> for a bounded one
     */
    final DoubleUnaryOperator logQuantileAsymptote;

    Survival(long lo, long hi, LongToDoubleFunction survival,
        DoubleUnaryOperator logQuantileAsymptote) {
      this.lo = lo;
      this.hi = hi;
      this.survival = survival;
      this.logQuantileAsymptote = logQuantileAsymptote;
    }

    boolean isBounded() {
      return hi < SAMPLE_SEARCH_LIMIT;
    }

    boolean isNumeric() {
      return !Double.isNaN(survival.applyAsDouble(lo));
    }

    /**
     * @param q a probability in <code>[0,1)</code>
     * @return the smallest <code>k</code> with <code>CDF(k) >= q</code>, or {@link F#NIL} if it is
     *         too large to represent
     */
    IExpr quantile(double q) {
      long k = discreteQuantile(q - 1.0, lo, lo, hi, x -> -survival.applyAsDouble(x));
      if (k == hi && logQuantileAsymptote != null && !(survival.applyAsDouble(hi) <= 1.0 - q)) {
        // the quantile is beyond the search limit
        return integerFromLog(logQuantileAsymptote.applyAsDouble(1.0 - q));
      }
      return F.ZZ(k);
    }
  }

  /**
   * Inverse transform sampling: for each draw <code>q</code> uniform in <code>[0,1)</code> take the
   * smallest <code>k</code> with <code>CDF(k) >= q</code>.
   *
   * @param random the engine's generator, so that <code>SeedRandom</code> reproduces the sample
   * @param size the number of values
   * @param distribution <code>null</code> if the parameters are not valid numbers
   */
  private static @AllowNIL IExpr sampleBySurvival(Random random, int size, Survival distribution) {
    if (distribution == null || !distribution.isNumeric()) {
      return F.NIL;
    }
    IASTAppendable list = F.ListAlloc(size);
    for (int i = 0; i < size; i++) {
      IExpr k = distribution.quantile(random.nextDouble());
      if (k.isNIL()) {
        return F.NIL;
      }
      list.append(k);
    }
    return list;
  }

  /** Largest quantile whose tie with an exact probability is decided by the exact CDF. */
  private static final long EXACT_TIE_LIMIT = 1000L;

  /** Largest number of terms which {@link #quantileBySummation} and {@link #cdfBySummation} add. */
  private static final long SUMMATION_LIMIT = 1L << 30;

  /**
   * A tail probability small enough to stop a summation: below the resolution <code>2^-53</code>
   * of a probability <code>q</code>, with room for a tail bound which is not tight.
   */
  private static final double NEGLIGIBLE_TAIL = 0x1.0p-60;

  /** Largest number of <code>PDF</code> terms which an exact <code>CDF</code> sums. */
  private static final int EXACT_CDF_TERMS = 200;

  /**
   * The numeric <code>InverseCDF(dist, q)</code> of a discrete distribution: the smallest
   * <code>k</code> in the support with <code>CDF(k) >= q</code>, the lowest value of the support
   * for <code>q == 0</code> and the highest, possibly <code>Infinity</code>, for <code>q == 1</code>.
   *
   * @param dist the distribution
   * @param probability <code>q</code>; anything but a real number in <code>[0,1]</code> stays
   *        unevaluated
   * @param factory the survival function of <code>dist</code>, <code>null</code> for invalid
   *        parameters; only built once the probability is known to be numeric
   * @param icdf the distribution's evaluator, whose exact <code>CDF</code> decides ties
   * @param engine the evaluation engine
   */
  private static @AllowNIL IExpr inverseCDFBySurvival(IAST dist, IExpr probability,
      Supplier<Survival> factory, ICDF icdf, EvalEngine engine) {
    if (!probability.isReal()) {
      return F.NIL;
    }
    double q = ((IReal) probability).doubleValue();
    if (!(q >= 0.0 && q <= 1.0)) {
      return F.NIL;
    }
    Survival distribution = factory.get();
    if (distribution == null || !distribution.isNumeric()) {
      return F.NIL;
    }
    if (q == 0.0) {
      return F.ZZ(distribution.lo);
    }
    if (q == 1.0) {
      return distribution.isBounded() ? F.ZZ(distribution.hi) : F.CInfinity;
    }
    return refineAtTie(distribution.quantile(q), distribution.lo, probability, dist, icdf,
        engine);
  }

  /**
   * A quantile found with double precision can be one off where <code>CDF(k)</code> equals an exact
   * probability <code>q</code>, as <code>q = 2/5</code> does at <code>k = 1</code> for
   * <code>BetaBinomialDistribution(1, 1, 4)</code>. For exact parameters and an exact
   * <code>q</code> the neighbours are decided with the distribution's exact <code>CDF</code>;
   * whatever that cannot decide keeps the double result.
   */
  static IExpr refineAtTie(IExpr quantile, long lo, IExpr probability, IAST dist,
      ICDF icdf, EvalEngine engine) {
    if (!probability.isRational() || !dist.forAll(IExpr::isRational) || !quantile.isInteger()) {
      return quantile;
    }
    long k = quantile.toLongDefault();
    if (k < lo || k > EXACT_TIE_LIMIT) {
      return quantile;
    }
    if (k > lo && cdfAtLeast(icdf, dist, k - 1, probability, engine).isTrue()) {
      return F.ZZ(k - 1);
    }
    if (cdfAtLeast(icdf, dist, k, probability, engine).isFalse()) {
      return F.ZZ(k + 1);
    }
    return quantile;
  }

  /** <code>CDF(dist, k) >= q</code>, evaluated exactly; neither true nor false if undecided. */
  private static @AllowNIL IExpr cdfAtLeast(ICDF icdf, IAST dist, long k, IExpr probability,
      EvalEngine engine) {
    IExpr cdf = icdf.cdf(dist, F.ZZ(k), engine);
    if (cdf.isNIL()) {
      return F.NIL;
    }
    return engine.evaluate(F.GreaterEqual(cdf, probability));
  }

  /**
   * The quantile of a discrete distribution without a closed-form survival function, by adding the
   * probabilities from the lowest value of the support on until they reach <code>q</code>.
   *
   * <p>
   * Once the probabilities decrease, the rest of the tail after a term <code>p</code> is at most
   * <code>p*r/(1-r)</code>, where <code>r</code> bounds every later ratio of consecutive terms.
   * That is the current ratio if the ratios decrease, as for a Poisson distribution, or the limit
   * <code>tailRatio</code> they increase towards, as for the Borel-Tanner distribution. When it is
   * negligible the sum has stopped short of <code>q</code> only by rounding, so the current value
   * is the quantile.
   * </p>
   *
   * @param q a probability in <code>(0,1)</code>
   * @param lo the lowest value of the support
   * @param logProbability <code>Log(P(X == x))</code> for <code>x >= lo</code>
   * @param tailRatio the limit, below <code>1</code>, of <code>P(X == x+1)/P(X == x)</code>
   * @return {@link F#NIL} after {@link #SUMMATION_LIMIT} terms
   */
  static @AllowNIL IExpr quantileBySummation(double q, long lo, LongToDoubleFunction logProbability,
      double tailRatio) {
    long last = sumProbabilities(lo, SUMMATION_LIMIT, logProbability, tailRatio, q, null);
    return last < 0L ? F.NIL : F.ZZ(last);
  }

  /**
   * <code>CDF(k)</code> as a double, by adding the probabilities from the lowest value of the
   * support on, see {@link #quantileBySummation}.
   *
   * @return <code>NaN</code> after {@link #SUMMATION_LIMIT} terms
   */
  private static double cdfBySummation(long k, long lo, LongToDoubleFunction logProbability,
      double tailRatio) {
    if (k < lo) {
      return 0.0;
    }
    double[] sum = new double[1];
    long count = Math.min(k - lo + 1, SUMMATION_LIMIT);
    long last = sumProbabilities(lo, count, logProbability, tailRatio, 2.0, sum);
    if (last < 0L && k - lo + 1 > SUMMATION_LIMIT) {
      return Double.NaN;
    }
    return Math.min(1.0, sum[0]);
  }

  /**
   * Adds <code>P(X == x)</code> for <code>x = lo, lo+1, ...</code> with Neumaier's compensated
   * summation.
   *
   * @param count the largest number of terms
   * @param q stop at the first <code>x</code> whose partial sum reaches <code>q</code>
   * @param result if not <code>null</code>, receives the partial sum
   * @return the <code>x</code> where the sum reached <code>q</code> or the rest of the tail became
   *         negligible, or <code>-1</code> if <code>count</code> terms did neither
   */
  private static long sumProbabilities(long lo, long count, LongToDoubleFunction logProbability,
      double tailRatio, double q, double[] result) {
    final CompensatedSum sum = new CompensatedSum();
    double previous = 0.0;
    for (long i = 0; i < count; i++) {
      if ((i & 0xFFFFL) == 0xFFFFL && Thread.currentThread().isInterrupted()) {
        throw TimeoutException.TIMED_OUT;
      }
      long x = lo + i;
      double term = Math.exp(logProbability.applyAsDouble(x));
      if (Double.isNaN(term)) {
        return -1L;
      }
      sum.add(term);
      if (result != null) {
        result[0] = sum.value();
      }
      if (sum.value() >= q) {
        return x;
      }
      if (i > 0 && term < previous) {
        double ratio = Math.max(term / previous, tailRatio);
        if (term == 0.0 || (ratio < 1.0 && term * ratio / (1.0 - ratio) < NEGLIGIBLE_TAIL)) {
          if (result != null) {
            result[0] = 1.0;
          }
          return x;
        }
      }
      previous = term;
    }
    return -1L;
  }

  /**
   * The <code>CDF</code> of a discrete distribution without a closed form, for numeric arguments:
   * the exact sum of its <code>PDF</code> for exact parameters and an exact <code>k</code> (up to
   * {@link #EXACT_CDF_TERMS} terms), otherwise a double by {@link #cdfBySummation}.
   *
   * @param lo the lowest value of the support, or <code>-1</code> if the parameters are invalid
   * @param logProbability <code>null</code> if the parameters are not valid numbers, which leaves
   *        the <code>CDF</code> unevaluated
   */
  private static @AllowNIL IExpr cdfOfNumericArguments(IAST dist, IExpr k, IPDF ipdf, long lo,
      LongToDoubleFunction logProbability, double tailRatio, EvalEngine engine) {
    if (k.isInfinity()) {
      return F.C1;
    }
    if (k.isNegativeInfinity()) {
      return F.C0;
    }
    if (!k.isReal() || lo < 0L || logProbability == null) {
      return F.NIL;
    }
    double x = ((IReal) k).doubleValue();
    if (x < lo) {
      return F.C0;
    }
    long last = (long) Math.floor(Math.min(x, (double) Long.MAX_VALUE / 2));
    if (k.isRational() && dist.forAll(IExpr::isRational)) {
      if (last - lo >= EXACT_CDF_TERMS) {
        return F.NIL;
      }
      final long first = lo;
      return engine
          .evaluate(F.intSum(i -> ipdf.pdf(dist, F.ZZ(first + i), engine), 0, (int) (last - lo),
              false));
    }
    double cdf = cdfBySummation(last, lo, logProbability, tailRatio);
    return Double.isNaN(cdf) ? F.NIL : F.num(cdf);
  }

  /** Largest mean of a single hipparchus Poisson draw, whose result is an <code>int</code>. */
  private static final double POISSON_CHUNK_MEAN = 1.0e9;

  /** Largest total progeny of {@link #progeny}, so that the Poisson means stay exact doubles. */
  private static final long PROGENY_LIMIT = 1L << 53;

  /**
   * A Poisson deviate of any mean up to {@link #PROGENY_LIMIT}, as a sum of independent Poisson
   * deviates whose means fit the <code>int</code> result of
   * {@link RandomDataGenerator#nextPoisson(double)}.
   */
  private static long poisson(RandomDataGenerator rdg, double mean) {
    final long chunks = (long) (mean / POISSON_CHUNK_MEAN);
    final double rest = mean - chunks * POISSON_CHUNK_MEAN;
    long sum = 0L;
    for (long i = 0; i < chunks; i++) {
      sum += rdg.nextPoisson(POISSON_CHUNK_MEAN);
    }
    return rest > 0.0 ? sum + rdg.nextPoisson(rest) : sum;
  }

  /**
   * The total progeny, ancestors included, of a Galton-Watson branching process which starts with
   * <code>ancestors</code> individuals, each of which has a Poisson distributed number of children
   * with mean <code>rate < 1</code>. This is <code>BorelTannerDistribution(rate, ancestors)</code>:
   * the children of a whole generation of size <code>g</code> are one Poisson deviate of mean
   * <code>rate*g</code>.
   *
   * @return <code>-1</code> if the progeny exceeds {@link #PROGENY_LIMIT}
   */
  private static long progeny(RandomDataGenerator rdg, double rate, long ancestors) {
    long total = ancestors;
    long generation = ancestors;
    while (generation > 0L) {
      if (Thread.currentThread().isInterrupted()) {
        throw TimeoutException.TIMED_OUT;
      }
      generation = poisson(rdg, rate * generation);
      total += generation;
      if (total > PROGENY_LIMIT) {
        return -1L;
      }
    }
    return total;
  }

  /** <code>Floor(Exp(logValue))</code> for a value too large for a <code>long</code>. */
  private static @AllowNIL IExpr integerFromLog(double logValue) {
    if (!Double.isFinite(logValue)) {
      return F.NIL;
    }
    Apfloat value = ApfloatMath.exp(new Apfloat(logValue, 30));
    return F.ZZ(value.floor().toBigInteger());
  }

  /**
   * The tail <code>Sum(j^(-s), {j, x, Infinity}) == HurwitzZeta(s, x)</code> for <code>s > 1</code>
   * and <code>x >= </code>{@link #ZIPF_TABLE_SIZE} by Euler-Maclaurin summation with the Bernoulli
   * terms up to <code>B6</code>.
   */
  private static double zetaTail(double s, double x) {
    double xs = Math.pow(x, -s);
    if (xs == 0.0) {
      return 0.0;
    }
    double ix2 = 1.0 / (x * x);
    double correction = s / (12.0 * x)
        * (1.0 - (s + 1.0) * (s + 2.0) * ix2 / 60.0 * (1.0 - (s + 3.0) * (s + 4.0) * ix2 / 42.0));
    return xs * (x / (s - 1.0) + 0.5 + correction);
  }

  /**
   *
   *
   * <pre>
   * BernoulliDistribution(p)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the Bernoulli distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Bernoulli_distribution">Wikipedia - Bernoulli
   * distribution</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * The probability density function of the Bernoulli distribution is
   *
   * <pre>
   * &gt;&gt; PDF(BernoulliDistribution(p), x)
   * Piecewise({{1-p,x==0},{p,x==1}},0)
   * </pre>
   *
   * <p>
   * The cumulative distribution function of the Bernoulli distribution is
   *
   * <pre>
   * &gt;&gt; CDF(BernoulliDistribution(p), x)
   * Piecewise({{0,x&lt;0},{1-p,0&lt;=x&amp;&amp;x&lt;1}},1)
   * </pre>
   *
   * <p>
   * The mean of the Bernoulli distribution is
   *
   * <pre>
   * &gt;&gt; Mean(BernoulliDistribution(p))
   * p
   * </pre>
   *
   * <p>
   * The standard deviation of the Bernoulli distribution is
   *
   * <pre>
   * &gt;&gt; StandardDeviation(BernoulliDistribution(p))
   * Sqrt((1-p)*p)
   * </pre>
   *
   * <p>
   * The variance of the Bernoulli distribution is
   *
   * <pre>
   * &gt;&gt; Variance(BernoulliDistribution(p))
   * (1-p)*p
   * </pre>
   *
   * <p>
   * The random variates of a Bernoulli distribution can be generated with function <code>
   * RandomVariate</code>
   *
   * <pre>
   * &gt;&gt; RandomVariate(BernoulliDistribution(0.25), 10^1)
   * {1,0,0,0,1,1,0,0,0,0}
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class BernoulliDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment,
      IGeneratingFunction {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        // 1 - p + p*z
        return F.Plus(F.C1, F.Negate(p), F.Times(p, z));
      }
      return F.NIL;
    }

    @Override
    public int getSupportUpperBound(IExpr discreteDistribution) {
      // Bernoulli random variables only take the values 0 and 1
      return 1;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      if (dist.isAST1() && n.isInteger() && n.isPositive()) {
        // E[X^n] == p for every n >= 1, because X only takes the values 0 and 1
        return dist.arg1();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1()) {
        return F.LessEqual(F.C0, dist.arg1(), F.C1);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        IExpr function =
            // [$ (Piecewise({{0, # < 0}, {1 - p, 0<=#<1 }}, 1)) & $]
            F.Function(
                F.Piecewise(F.list(F.list(F.C0, F.Less(F.Slot1, F.C0)), F.list(F.Subtract(F.C1, p),
                    F.And(F.LessEqual(F.C0, F.Slot1), F.Less(F.Slot1, F.C1)))), F.C1)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        // Piecewise({{1,m==0},{((1-n)^(-1+m)-1/(-n)^(1-m))*(1-n)*n,m>0}},0);
        IExpr v1 = F.Plus(F.CN1, m);
        IExpr v2 = F.Subtract(F.C1, n);
        IExpr v3 = F.Negate(n);
        return F.Piecewise(
            F.list(F.list(F.C1, F.Equal(m, F.C0)), F.list(
                F.Times(n, v2, F.Subtract(F.Power(v2, v1), F.Power(v3, v1))), F.Greater(m, F.C0))),
            F.C0);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{1, # > 1 - p}}, 0), 0 <= # <= 1)& ) $]
            F.Function(F.ConditionalExpression(
                F.Piecewise(F.list(F.list(F.C1, F.Greater(F.Slot1, F.Subtract(F.C1, p)))), F.C0),
                F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr a = dist.arg1();
        // 3+(1-6*(1-a)*a)/((1-a)*a);
        IExpr v1 = F.Subtract(F.C1, a);
        return F.Plus(F.C3,
            F.Times(F.Power(a, F.CN1), F.Power(v1, F.CN1), F.Plus(F.C1, F.Times(F.CN6, a, v1))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        return dist.arg1();
      }
      return F.NIL;
    }


    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST1()) {
        // (p) => Piecewise({{1, p > 1/2}}, 0)
        return F.Piecewise(F.list(F.list(F.C1, F.Greater(dist.arg1(), F.C1D2))), F.C0);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        //
        IExpr function =
            // [$ Piecewise({{1 - p, # == 0}, {p, # == 1}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(F.Subtract(F.C1, p), F.Equal(F.Slot1, F.C0)),
                F.list(p, F.Equal(F.Slot1, F.C1))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST1()) {
        // see exception handling in RandonmVariate() function
        double p = dist.arg1().evalfNaN();
        if (0 <= p && p <= 1) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          int[] vector = rdg.nextDeviates(
              new org.hipparchus.distribution.discrete.BinomialDistribution(1, p), size);
          return F.List(vector);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST1()) {
        IExpr s = dist.arg1();
        // (1 - 2*s)/Sqrt((1 - s)*s)
        return F.Divide(F.Subtract(F.C1, F.Times(F.C2, s)),
            F.Sqrt(F.Times(F.Subtract(F.C1, s), s)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        IExpr N = dist.arg1();
        return F.Times(N, F.Subtract(F.C1, N));
      }
      return F.NIL;
    }

  }


  /**
   * The density of a distribution with the single value <code>value</code>. The formulas with powers
   * of a probability <code>0</code> or <code>1</code> have <code>0^0</code> there.
   *
   * @param value
   * @param one the probability of <code>value</code>, an exact or a machine number <code>1</code>
   */
  private static IExpr pointMass(IExpr value, IExpr one) {
    // Piecewise({{one, # == value}}, 0) &
    return F.Function(F.Piecewise(F.list(F.list(one, F.Equal(F.Slot1, value))), F.C0));
  }

  /**
   *
   *
   * <pre>
   * BinomialDistribution(n, p)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the binomial distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Binomial_distribution">Wikipedia - Binomial
   * distribution</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * The probability density function of the binomial distribution is
   *
   * <pre>
   * &gt;&gt; PDF(BinomialDistribution(n, p), x)
   * Piecewise({{(1-p)^(n-x)*p^x*Binomial(n,x),0&lt;=x&lt;=n}},0)
   * </pre>
   *
   * <p>
   * The cumulative distribution function of the binomial distribution is
   *
   * <pre>
   * &gt;&gt; CDF(BinomialDistribution(n, p), x)
   * Piecewise({{BetaRegularized(1-p,n-Floor(x),1+Floor(x)),0&lt;=x&amp;&amp;x&lt;n},{1,x&gt;=n}},0)
   * </pre>
   *
   * <p>
   * The mean of the binomial distribution is
   *
   * <pre>
   * &gt;&gt; Mean(BinomialDistribution(n, p))
   * n*p
   * </pre>
   *
   * <p>
   * The standard deviation of the binomial distribution is
   *
   * <pre>
   * &gt;&gt; StandardDeviation(BinomialDistribution(n, p))
   * Sqrt(n*(1-p)*p)
   * </pre>
   *
   * <p>
   * The variance of the binomial distribution is
   *
   * <pre>
   * &gt;&gt; Variance(BinomialDistribution(n, p))
   * n*(1-p)*p
   * </pre>
   *
   * <p>
   * The random variates of a binomial distribution can be generated with function <code>
   * RandomVariate</code>
   *
   * <pre>
   * &gt;&gt; RandomVariate(BinomialDistribution(10,0.25), 10^1)
   * {1,2,1,1,4,1,1,3,2,5}
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class BinomialDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IRandomVariate, ICentralMoment,
      IGeneratingFunction {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr p = dist.arg2();
        // (1 - p + p*z)^n
        return F.Power(F.Plus(F.C1, F.Negate(p), F.Times(p, z)), n);
      }
      return F.NIL;
    }

    @Override
    public int getSupportUpperBound(IExpr discreteDistribution) {
      if (discreteDistribution.isAST2()) {
        int n = discreteDistribution.first().toIntDefault();
        if (n >= 0) {
          return n;
        }
      }
      return Integer.MAX_VALUE;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Element(dist.arg1(), S.Integers), F.GreaterEqual(dist.arg1(), F.C0),
            F.LessEqual(F.C0, dist.arg2(), F.C1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr standardDeviation(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // Sqrt(n*(1-m)*m)
        return F.Sqrt(F.Times(n, F.Subtract(F.C1, m), m));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        IExpr function =
            // [$ (Piecewise({{BetaRegularized(1 - m, n - Floor(#), 1 + Floor(#)), 0<=#<n}, {1, # >=
            // n}},
            // 0)) & $]
            F.Function(F.Piecewise(F.list(
                F.list(
                    F.BetaRegularized(F.Subtract(F.C1, m), F.Subtract(n, F.Floor(F.Slot1)),
                        F.Plus(F.C1, F.Floor(F.Slot1))),
                    F.And(F.LessEqual(F.C0, F.Slot1), F.Less(F.Slot1, n))),
                F.list(F.C1, F.GreaterEqual(F.Slot1, n))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // the upper tail as a regularized incomplete beta function, not as 1 - CDF:
        // Piecewise({{BetaRegularized(m, 1 + Floor(#), n - Floor(#)), 0 <= # < n}, {1, # < 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(
            F.list(F.BetaRegularized(m, F.Plus(F.C1, F.Floor(F.Slot1)), F.Subtract(n, F.Floor(F.Slot1))),
                F.And(F.LessEqual(F.C0, F.Slot1), F.Less(F.Slot1, n))),
            F.list(F.C1, F.Less(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      // CPD-OFF generated distribution formulas with matching boilerplate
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
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // CPD-ON
        boolean exactProbability =
            !k.isInexactNumber() && (k.isReal() || (k.isNumericFunction(true) && !k.isNumber()));
        if (!n.isReal() || !m.isReal() || !(k.isReal() || exactProbability)) {
          return F.NIL;
        }
        double trials = ((IReal) n).doubleValue();
        double p = ((IReal) m).doubleValue();
        double q = k.evalfNaN();
        if (!(trials >= 0.0) || trials != Math.rint(trials) || !(p >= 0.0) || !(p <= 1.0)
            || !(q >= 0.0) || !(q <= 1.0)) {
          return F.NIL;
        }
        long count = (long) trials;
        if (exactProbability ? k.isZero() : q == 0.0) {
          return F.C0;
        }
        if (exactProbability ? k.isOne() : q == 1.0) {
          return F.ZZ(count);
        }
        double sd = Math.sqrt(trials * p * (1.0 - p));
        double skewness = sd > 0.0 ? (1.0 - 2.0 * p) / sd : 0.0;
        if (exactProbability) {
          // the machine CDF may round across an exact probability like CDF(5) == 319/512 of
          // BinomialDistribution(10, 1/2): the neighbours are compared exactly
          return exactProbabilityQuantile(k, 0L, count,
              x -> cornishFisherGuess(x, trials * p, sd, skewness),
              j -> binomialCDF(j, trials, p), j -> binomialSurvival(j, trials, p),
              m.isRational() ? j -> cdf(dist, F.ZZ(j), engine) : null, engine);
        }
        long guess = cornishFisherGuess(q, trials * p, sd, skewness);
        return F.ZZ(discreteQuantile(q, guess, 0L, count, //
            j -> binomialCDF(j, trials, p)));
      }
      return F.NIL;
    }

    /** <code>BetaRegularized(1-p, n-j, 1+j)</code>, the CDF used by {@link #cdf}. */
    private static double binomialCDF(long j, double trials, double p) {
      if (j < 0) {
        return 0.0;
      }
      if (j >= trials) {
        return 1.0;
      }
      return org.hipparchus.special.Beta.regularizedBeta(1.0 - p, trials - j, 1.0 + j);
    }

    /** <code>BetaRegularized(p, 1+j, n-j)</code>, the probability of a value above <code>j</code>. */
    private static double binomialSurvival(long j, double trials, double p) {
      if (j < 0) {
        return 1.0;
      }
      if (j >= trials) {
        return 0.0;
      }
      return org.hipparchus.special.Beta.regularizedBeta(p, 1.0 + j, trials - j);
    }

    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        // 3+(1-6*(1-b)*b)/(a*(1-b)*b);
        IExpr v1 = F.Subtract(F.C1, b);
        return F.Plus(F.C3, F.Times(F.Power(a, F.CN1), F.Power(b, F.CN1), F.Power(v1, F.CN1),
            F.Plus(F.C1, F.Times(F.CN6, b, v1))));

      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        return F.Times(dist.arg1(), dist.arg2());
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      // CPD-OFF generated distribution formulas with matching boilerplate
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        if (m.isMachineNumber() && m.isReal() && n.isInteger() && k.isInteger()) {
          // the saddle point form has no underflow of m^k*(1-m)^(n-k) for many trials
          int trials = ((IInteger) n).toIntDefault();
          int count = ((IInteger) k).toIntDefault();
          double p = ((IReal) m).doubleValue();
          if (trials >= 0 && count != Integer.MIN_VALUE && p >= 0.0 && p <= 1.0) {
            return F.num(count < 0 || count > trials ? 0.0
                : new org.hipparchus.distribution.discrete.BinomialDistribution(trials, p)
                    .probability(count));
          }
        }
        if ((m.isZero() || m.isOne()) && !n.isNegativeResult()) {
          return callFunction(m.isZero() //
              ? pointMass(F.C0, F.Subtract(F.C1, m))
              : pointMass(n, m), k);
        }
        //
        IExpr function =
            // [$ Piecewise({{(1 - m)^(-# + n)*m^#*Binomial(n, #), 0 <= # <= n}}, 0) & $]
            F.Function(
                F.Piecewise(F.list(F.list(
                    F.Times(F.Power(F.Subtract(F.C1, m), F.Plus(F.Negate(F.Slot1), n)),
                    // CPD-ON
                        F.Power(m, F.Slot1), F.Binomial(n, F.Slot1)),
                    F.LessEqual(F.C0, F.Slot1, n))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        int n = dist.arg1().toIntDefault(-1);
        if (n >= 0) {
          // see exception handling in RandonmVariate() function
          double p = dist.arg2().evalfNaN();
          if (0 <= p && p <= 1) {
            RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
            int[] vector = rdg.nextDeviates(
                new org.hipparchus.distribution.discrete.BinomialDistribution(n, p), size);
            return F.List(vector);
            // return F.ZZ(new BinomialGenerator(n, p, random).nextValue());
          }
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr m = dist.arg2();
        // (1 - 2*m)/Sqrt((1 - m)*m*n)
        return F.Divide(F.Subtract(F.C1, F.Times(F.C2, m)),
            F.Sqrt(F.Times(F.Subtract(F.C1, m), m, n)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        // (1 - m) m n
        return F.Times(dist.arg1(), dist.arg2(), F.Subtract(F.C1, dist.arg2()));
      }
      return F.NIL;
    }

  }


  /**
   *
   *
   * <pre>
   * DiscreteUniformDistribution({min, max})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a discrete uniform distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Discrete_uniform_distribution">Wikipedia - Discrete
   * uniform distribution</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class DiscreteUniformDistribution extends AbstractEvaluator implements
      IIntegerDistribution, IStatistics, ICDF, IPDF, IRandomVariate, IGeneratingFunction {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        // (z^a - z^(b+1)) / ((1 + b - a)*(1 - z))
        return F.Divide(F.Subtract(F.Power(z, a), F.Power(z, F.Plus(b, F.C1))),
            F.Times(F.Plus(F.C1, b, F.Negate(a)), F.Subtract(F.C1, z)));
      }
      return F.NIL;
    }

    @Override
    public int getSupportLowerBound(IExpr discreteDistribution) {
      IExpr[] minMax = minmax((IAST) discreteDistribution);
      if (minMax != null) {
        int min = minMax[0].toIntDefault();
        if (F.isPresent(min)) {
          return min;
        }
      }
      return Integer.MIN_VALUE;
    }

    @Override
    public int getSupportUpperBound(IExpr discreteDistribution) {
      IExpr[] minMax = minmax((IAST) discreteDistribution);
      if (minMax != null) {
        int max = minMax[1].toIntDefault();
        if (F.isPresent(max)) {
          return max;
        }
      }
      return Integer.MAX_VALUE;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        IExpr function =
            // [$ (Piecewise({{(1 - a + Floor(#))/(1 - a + b), a<=#<b}, {1, # >= b}}, 0)) & $]
            F.Function(F.Piecewise(F.list(
                F.list(
                    F.Times(F.Power(F.Plus(F.C1, F.Negate(a), b), F.CN1),
                        F.Plus(F.C1, F.Negate(a), F.Floor(F.Slot1))),
                    F.And(F.LessEqual(a, F.Slot1), F.Less(F.Slot1, b))),
                F.list(F.C1, F.GreaterEqual(F.Slot1, b))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    // CPD-OFF generated distribution formulas with matching boilerplate
    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        IExpr function =
            // [$ ( ConditionalExpression(Piecewise({{-1 + a + Max(1, Ceiling(#*(1 - a + b))), 0 < #
            // < 1},
            // {a, # <= 0}}, b), 0 <= # <= 1)& ) $]
            F.Function(
                F.ConditionalExpression(
                    F.Piecewise(
                        F.list(
                            F.list(
                                F.Plus(F.CN1, a,
                                    F.Max(F.C1,
                                        F.Ceiling(F.Times(F.Slot1, F.Plus(F.C1, F.Negate(a), b))))),
                                F.Less(F.C0, F.Slot1, F.C1)),
                            F.list(a, F.LessEqual(F.Slot1, F.C0))),
                        b),
                    F.LessEqual(F.C0, F.Slot1, F.C1))); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        // (max + min)/2
        return F.Times(F.C1D2, F.Plus(minMax[0], minMax[1]));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr l = minMax[0];
        IExpr r = minMax[1];
        // (l,r) => -1 + l + Max(1, Ceiling((1/2)*(1 - l + r)))
        return F.Plus(F.CN1, l,
            F.Max(F.C1, F.Ceiling(F.Times(F.C1D2, F.Plus(F.C1, F.Negate(l), r)))));
      }
      return F.NIL;
    }
    // CPD-ON

    /** Bounds which are no integers leave the properties unevaluated. */
    @Override
    public @AllowNIL IAST checkParameters(IAST dist) {
      return dist.size() == 2 && dist.arg1().isList2()
          && (isFraction(dist.arg1().first()) || isFraction(dist.arg1().second())) ? F.NIL : dist;
    }

    public IExpr[] minmax(IAST dist) {
      if (dist.size() == 2 && dist.arg1().isList()) {
        IAST list = (IAST) dist.arg1();
        if (list.isAST2()) {
          IExpr min = list.arg1();
          IExpr max = list.arg2();
          // the values are integers, so are the bounds
          if (isFraction(min) || isFraction(max)) {
            return null;
          }
          return new IExpr[] {min, max};
        // CPD-OFF generated distribution formulas with matching boilerplate
        }
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        IExpr a = minMax[0];
        IExpr b = minMax[1];
        IExpr function =
            // [$ ( Piecewise({{1/(1 - a + b), a <= # <= b}}, 0) & ) $]
            F.Function(F.Piecewise(F.list(
                F.list(F.Power(F.Plus(F.C1, F.Negate(a), b), F.CN1), F.LessEqual(a, F.Slot1, b))),
                F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
      // CPD-ON
        int min = minMax[0].toIntDefault();
        int max = minMax[1].toIntDefault();
        if (min < max && F.isPresent(min)) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          int[] vector = rdg.nextDeviates(
              new org.hipparchus.distribution.discrete.UniformIntegerDistribution(min, max), size);
          return F.List(vector);
          // return F.ZZ(new DiscreteUniformGenerator(min, max, random).nextValue());
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        return F.C0;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] minMax = minmax(dist);
      if (minMax != null) {
        // (1/12)*(-1+(1+max-min)^2)
        return F.Times(F.QQ(1L, 12L),
            F.Plus(F.CN1, F.Sqr(F.Plus(F.C1, minMax[1], F.Negate(minMax[0])))));
      }

      return F.NIL;
    }
  }


  private static final class GeometricDistribution extends AbstractEvaluator implements ICDF,
      IIntegerDistribution, IPDF, IStatistics, ICentralMoment, IGeneratingFunction, IRandomVariate {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        // p/(1 - (1-p)*z)
        return F.Divide(p, F.Subtract(F.C1, F.Times(F.Subtract(F.C1, p), z)));
      }
      return F.NIL;
    }
    // IRandomVariate

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1()) {
        return F.LessEqual(F.C0, dist.arg1(), F.C1);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr standardDeviation(IAST dist) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        // Sqrt(1-n)/n
        return F.Divide(F.Sqrt(F.Subtract(F.C1, n)), n);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        // Piecewise({{(1 - n)^(1 + Floor(#)), # >= 0}}, 1) &
        return callFunction(F.Function(
            F.Piecewise(F.list(F.list(F.Power(F.Subtract(F.C1, n), F.Plus(F.C1, F.Floor(F.Slot1))),
                F.GreaterEqual(F.Slot1, F.C0))), F.C1)),
            k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        IExpr function =
            // [$ (Piecewise({{1 - (1 - n)^(1 + Floor(#)), # >= 0}}, 0)) & $]
            F.Function(F.Piecewise(F.list(F.list(
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.Subtract(F.C1, F.Power(F.Subtract(F.C1, n), F.Plus(F.C1, F.Floor(F.Slot1)))),
                F.GreaterEqual(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr centralMoment(IAST dist, IExpr m, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        // Piecewise({{n*HurwitzLerchPhi(1-n,-m,1-1/n),m>=0}},0)
        return F
            .Piecewise(
            // CPD-ON
                F.list(
                    F.list(
                        F.Times(n,
                            F.HurwitzLerchPhi(F.Subtract(F.C1, n), F.Negate(m),
                                F.Subtract(F.C1, F.Power(n, F.CN1)))),
                        F.GreaterEqual(m, F.C0))),
                // CPD-OFF generated distribution formulas with matching boilerplate
                F.C0);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return inverseCDFBySurvival(dist, k, () -> survival(dist), this, engine);
    }

    /** @return <code>null</code> if the parameters are not valid numbers */
    private static Survival survival(IAST dist) {
      if (dist.isAST1()) {
        double p = dist.arg1().evalfNaN();
        // CPD-ON
        if (0.0 < p && p <= 1.0) {
          // P(X > k) = (1-p)^(k+1)
          double log1mp = Math.log1p(-p);
          return new Survival(0L, SAMPLE_SEARCH_LIMIT,
              k -> Math.exp((k + 1.0) * log1mp),
              oneMinusQ -> Math.log(Math.log(oneMinusQ) / log1mp));
        }
      }
      return null;
    }

    @Override
    public IExpr randomVariate(Random random, IAST dist, int size) {
      return sampleBySurvival(random, size, survival(dist));
    }


    @Override
    public @AllowNIL IExpr kurtosis(IAST dist, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        // 3+(6-6*n+n^2)/(1-n)
        return F.Plus(F.C3, F.Times(F.Power(F.Subtract(F.C1, n), F.CN1),
            F.Plus(F.C6, F.Times(F.CN6, n), F.Sqr(n))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        // -1 + 1/n
        IExpr n = dist.arg1();
        return F.Plus(F.CN1, F.Power(n, F.CN1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        if (n.isOne()) {
          return callFunction(pointMass(F.C0, n), k);
        }
        //
        IExpr function =
            // [$ (Piecewise({{(1 - n)^#*n, # >= 0}}, 0)) & $]
            F.Function(F.Piecewise(F.list(F.list(F.Times(F.Power(F.Subtract(F.C1, n), F.Slot1), n),
                F.GreaterEqual(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        return
        // [$ (2 - n)/Sqrt(1 - n) $]
        F.Times(F.Power(F.Subtract(F.C1, n), F.CN1D2), F.Subtract(F.C2, n)); // $$;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        // (1-n) / n^2
        IExpr n = dist.arg1();
        return F.Times(F.Subtract(F.C1, n), F.Power(n, F.CN2));
      }
      return F.NIL;
    }

  }


  /**
   *
   *
   * <pre>
   * <code>HypergeometricDistribution(n, s, t)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a hypergeometric distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Hypergeometric_distribution">Wikipedia -
   * Hypergeometric distribution</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class HypergeometricDistribution extends AbstractEvaluator implements ICDF,
      IIntegerDistribution, IPDF, IStatistics, IRandomVariate, IGeneratingFunction {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr n = dist.arg1();
        IExpr ns = dist.arg2();
        IExpr nt = dist.arg3();
        int nInt = n.toIntDefault();
        int nsInt = ns.toIntDefault();
        int ntInt = nt.toIntDefault();
        if (nInt != Integer.MIN_VALUE && nsInt != Integer.MIN_VALUE && ntInt != Integer.MIN_VALUE
            && nInt + nsInt > ntInt) {
          // the support does not start at 0, the series form below is not valid
          return F.NIL;
        }
        // (Binomial(nt - ns, n)/Binomial(nt, n)) * Hypergeometric2F1(-n, -ns, nt - ns - n + 1, z)
        return F.Times(F.Divide(F.Binomial(F.Subtract(nt, ns), n), F.Binomial(nt, n)),
            F.Hypergeometric2F1(F.Negate(n), F.Negate(ns),
                F.Plus(F.C1, nt, F.Negate(ns), F.Negate(n)), z));
      }
      return F.NIL;
    }

    @Override
    public int getSupportLowerBound(IExpr discreteDistribution) {
      int[] param = parameters((IAST) discreteDistribution);
      if (param != null) {
        return Math.max(0, param[0] + param[1] - param[2]);
      }
      return 0;
    }

    @Override
    public int getSupportUpperBound(IExpr discreteDistribution) {
      int[] param = parameters((IAST) discreteDistribution);
      if (param != null) {
        return Math.min(param[0], param[1]);
      }
      return Integer.MAX_VALUE;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr n = dist.arg1();
        IExpr ns = dist.arg2();
        IExpr nt = dist.arg3();
        //
        IExpr function =
            // [$ Piecewise({{1 - (ns!*(-ns + nt)!*HypergeometricPFQRegularized({1, 1 - n +
            // Floor(#), 1 - ns
            // + Floor(#)}, {2 + Floor(#), 2 - n - ns + nt + Floor(#)}, 1))/(Binomial(nt, n)*(-1 + n
            // -
            // Floor(#))!*(-1 + ns - Floor(#))!), 0 <= # && n + ns - nt <= # && # < n && # < ns},
            // {1, # >= n
            // || # >= ns}}, 0) & $]
            F.Function(F.Piecewise(
                F.list(
                    F.list(
                        F.Plus(F.C1, F.Times(F.CN1, F.Factorial(ns),
                            F.Factorial(F.Plus(F.Negate(ns), nt)),
                            F.Power(
                                F.Times(F.Binomial(nt, n),
                                    F.Factorial(F.Plus(F.CN1, n, F.Negate(F.Floor(F.Slot1)))),
                                    F.Factorial(F.Plus(F.CN1, ns, F.Negate(F.Floor(F.Slot1))))),
                                F.CN1),
                            F.HypergeometricPFQRegularized(
                                F.list(F.C1, F.Plus(F.C1, F.Negate(n), F.Floor(F.Slot1)),
                                    F.Plus(F.C1, F.Negate(ns), F.Floor(F.Slot1))),
                                F.list(F.Plus(F.C2, F.Floor(F.Slot1)),
                                    F.Plus(F.C2, F.Negate(n), F.Negate(ns), nt, F.Floor(F.Slot1))),
                                F.C1))),
                        F.And(F.LessEqual(F.C0, F.Slot1),
                            F.LessEqual(F.Plus(n, ns, F.Negate(nt)), F.Slot1), F.Less(F.Slot1, n),
                            F.Less(F.Slot1, ns))),
                    F.list(F.C1, F.Or(F.GreaterEqual(F.Slot1, n), F.GreaterEqual(F.Slot1, ns)))),
                F.C0)); // $$;
        // CPD-OFF generated distribution formulas with matching boilerplate
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      final int[] param = dist.isAST3() ? parameters(dist) : null;
      if (param == null || param[0] > param[2] || param[1] > param[2] || param[2] == 0) {
        return F.NIL;
      }
      final boolean exactProbability =
          !k.isInexactNumber() && (k.isReal() || (k.isNumericFunction(true) && !k.isNumber()));
      if (!k.isReal() && !exactProbability) {
        return F.NIL;
      }
      final double q = k.evalfNaN();
      if (!(q >= 0.0) || !(q <= 1.0)) {
        return F.NIL;
      }
      final int sample = param[0];
      final int successes = param[1];
      final int total = param[2];
      final long lo = Math.max(0L, (long) sample + successes - total);
      final long hi = Math.min(sample, successes);
      if (lo == hi || (exactProbability ? k.isZero() : q == 0.0)) {
        return F.ZZ(lo);
      }
      if (exactProbability ? k.isOne() : q == 1.0) {
        return F.ZZ(hi);
      }
      if (q == 0.5 && (!exactProbability || k.equals(F.C1D2))
          && (2L * sample == total || 2L * successes == total)) {
        // the distribution is symmetric
        return F.ZZ((lo + hi) / 2);
      }
      final org.hipparchus.distribution.discrete.HypergeometricDistribution machine =
          new org.hipparchus.distribution.discrete.HypergeometricDistribution(total, successes,
              sample);
      final long mean = Math.round((double) sample * successes / total);
      // the tail which doesn't contain the mean is summed, the other one is its complement
      final LongToDoubleFunction cdf = j -> j <= mean ? tail(machine, j, lo, -1, engine)
          : 1.0 - tail(machine, j + 1, hi, 1, engine);
      if (!exactProbability) {
        return F.ZZ(discreteQuantile(q, mean, lo, hi, cdf));
      }
      final LongToDoubleFunction survival = j -> j < mean ? 1.0 - tail(machine, j, lo, -1, engine)
          : tail(machine, j + 1, hi, 1, engine);
      return exactProbabilityQuantile(k, lo, hi, x -> mean, cdf, survival,
          total > MAX_EXACT_POPULATION ? null
              : j -> exactCDF(sample, successes, total, lo, j, engine),
          engine);
    }

    /** The largest population for which the CDF is summed with exact binomial coefficients. */
    private static final int MAX_EXACT_POPULATION = 100000;

    /**
     * The sum of the probabilities from <code>start</code> to <code>end</code>, which decrease in
     * this direction: the sum stops at the first one which doesn't change it.
     *
     * @param step <code>1</code> or <code>-1</code>
     */
    private static double tail(
        org.hipparchus.distribution.discrete.HypergeometricDistribution machine, long start,
        long end, int step, EvalEngine engine) {
      double sum = 0.0;
      for (long j = start; step > 0 ? j <= end : j >= end; j += step) {
        engine.checkTimeLimit();
        final double next = sum + machine.probability((int) j);
        if (next == sum) {
          break;
        }
        sum = next;
      }
      return sum;
    }

    /** The CDF at <code>k</code> as the exact sum of the probabilities from <code>lo</code> on. */
    private static IExpr exactCDF(int sample, int successes, int total, long lo, long k,
        EvalEngine engine) {
      IASTAppendable sum = F.PlusAlloc((int) (k - lo + 1));
      for (long j = lo; j <= k; j++) {
        engine.checkTimeLimit();
        sum.append(engine.evaluate(F.Times(F.Binomial(F.ZZ(successes), F.ZZ(j)),
            F.Binomial(F.ZZ(total - successes), F.ZZ(sample - j)))));
      }
      return engine.evaluate(F.Divide(sum, F.Binomial(F.ZZ(total), F.ZZ(sample))));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST3()) {
      // CPD-ON
        int param[] = parameters(dist);
        if (param != null) {
          // N * (n / m_n)
          return F.ZZ(param[0]).multiply(F.QQ(param[1], param[2]));
        }
        IExpr N = dist.arg1();
        IExpr n = dist.arg2();
        IExpr m_n = dist.arg3();
        return F.Divide(F.Times(N, n), m_n);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    private int[] parameters(IAST hypergeometricDistribution) {
      if (hypergeometricDistribution.size() == 4) {
        int N = hypergeometricDistribution.arg1().toIntDefault(-1);
        int n = hypergeometricDistribution.arg2().toIntDefault(-1);
        int m_n = hypergeometricDistribution.arg3().toIntDefault(-1);
        if (N >= 0 && n >= 0 && m_n >= 0) {
          int param[] = new int[3];
          param[0] = N;
          param[1] = n;
          param[2] = m_n;
          return param;
        }
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr n = dist.arg1();
        IExpr ns = dist.arg2();
        IExpr nt = dist.arg3();
        IExpr function =
            // [$ (Piecewise({{(Binomial(ns, #)*Binomial(-ns + nt, -# + n))/Binomial(nt, n), 0 <= #
            // <= n &&
            // n + ns - nt <= # <= n && 0 <= # <= ns && n + ns - nt <= # <= ns}}, 0)) & $]
            F.Function(F.Piecewise(F.list(F.list(
                F.Times(F.Binomial(ns, F.Slot1), F.Power(F.Binomial(nt, n), F.CN1),
                    F.Binomial(F.Plus(F.Negate(ns), nt), F.Plus(F.Negate(F.Slot1), n))),
                F.And(F.LessEqual(F.C0, F.Slot1, n),
                    F.LessEqual(F.Plus(n, ns, F.Negate(nt)), F.Slot1, n),
                    F.LessEqual(F.C0, F.Slot1, ns),
                    F.LessEqual(F.Plus(n, ns, F.Negate(nt)), F.Slot1, ns)))),
                F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST3()) {
        int param[] = parameters(dist);
        if (param != null) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          int[] vector =
              rdg.nextDeviates(new org.hipparchus.distribution.discrete.HypergeometricDistribution(
                  param[2], param[1], param[0]), size);
          return F.List(vector);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST3()) {
        int param[] = parameters(dist);
        if (param != null) {
          return F.NIL;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST3()) {
        int param[] = parameters(dist);
        if (param != null) {
          int N = param[0];
          int n = param[1];
          int m_n = param[2];
          IFraction rd1 = F.QQ(m_n - n, m_n);
          IFraction rd2 = F.QQ(m_n - N, m_n);
          IFraction rd3 = F.QQ(N, m_n - 1);
          IFraction rd4 = F.QQ(n, 1);
          return rd1.multiply(rd2).multiply(rd3).multiply(rd4);
        }
        IExpr N = dist.arg1();
        IExpr n = dist.arg2();
        IExpr mn = dist.arg3();
        // (n*(1 - n/m_n)*(m_n - N)*N)/((-1 + m_n)*m_n)
        return F.Times(F.Power(F.Plus(F.CN1, mn), -1), F.Power(mn, -1), n,
            F.Plus(F.C1, F.Times(F.CN1, F.Power(mn, -1), n)), F.Plus(mn, F.Negate(N)), N);
      }
      return F.NIL;
    }
  }

  /** Functionality for a discrete probability distribution */
  private interface IExpectationDiscreteDistribution extends IDiscreteDistribution {
    /**
     * @param n
     * @return P(X == n), i.e. probability of random variable X == n
     */
    IExpr p_equals(IAST dist, IExpr n);

    IExpr randomVariate(Random random, IAST dist, int size);
  }

  private static class Initializer {

    private static void init() {
      S.BernoulliDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.BernoulliDistribution());
      S.BinomialDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.BinomialDistribution());
      S.DiscreteUniformDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.DiscreteUniformDistribution());
      S.GeometricDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.GeometricDistribution());
      S.HypergeometricDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.HypergeometricDistribution());
      S.PoissonDistribution.setEvaluator(new StatisticsDiscreteDistributions.PoissonDistribution());
      S.MultivariatePoissonDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.MultivariatePoissonDistribution());
      S.BenfordDistribution.setEvaluator(new StatisticsDiscreteDistributions.BenfordDistribution());
      S.CategoricalDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.CategoricalDistribution());
      S.BetaBinomialDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.BetaBinomialDistribution());
      S.BorelTannerDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.BorelTannerDistribution());
      S.LogSeriesDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.LogSeriesDistribution());
      S.PoissonConsulDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.PoissonConsulDistribution());
      S.WaringYuleDistribution
          .setEvaluator(new StatisticsDiscreteDistributions.WaringYuleDistribution());
      S.ZipfDistribution.setEvaluator(new StatisticsDiscreteDistributions.ZipfDistribution());
    }
  }

  private static final class MultivariatePoissonDistribution extends AbstractEvaluator
      implements IDiscreteDistribution, ICDF, IPDF, IStatistics, IRandomVariate, ICovariance {

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m0 = dist.arg1();
        IExpr lambda = dist.arg2();
        if (lambda.isList1() && k.isList1()) {
          IExpr m1 = lambda.first();
          IExpr x = k.first();
          // Piecewise({{GammaRegularized(1+Floor(x),m0+m1),Floor(x)>=0}},0)
          IExpr v1 = F.Floor(x);
          return F.Piecewise(F.list(F.list(F.GammaRegularized(F.Plus(F.C1, v1), F.Plus(m0, m1)),
              F.GreaterEqual(v1, F.C0))), F.C0);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr covariance(IAST dist, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr theta = dist.arg1();
        IExpr lambda = dist.arg2();
        if (lambda.isList()) {
          final int n = lambda.argSize();
          // Cov(X_i, X_j) = theta if i != j, else theta + lambda_i
          IASTAppendable matrix = F.ListAlloc(n);
          for (int i = 1; i <= n; i++) {
            IASTAppendable row = F.ListAlloc(n);
            for (int j = 1; j <= n; j++) {
              if (i == j) {
                row.append(F.Plus(theta, lambda.get(i)));
              } else {
                row.append(theta);
              }
            }
            matrix.append(row);
          }
          return matrix;
        }
      }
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
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr x, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        IExpr theta = dist.arg1();
        IExpr lambda = dist.arg2();
        // Mean vector: {theta + lambda1, theta + lambda2, ...}
        if (lambda.isList()) {
          return ((IAST) lambda).map(val -> F.Plus(theta, val));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m0 = dist.arg1();
        IExpr lambda = dist.arg2();
        if ((lambda.isList1() && k.isList1() || lambda.isList2() && k.isList2())
            && ((IAST) k).exists(v -> isFraction(v))) {
          return F.C0;
        }
        if (lambda.isList1() && k.isList1()) {
          IExpr m1 = lambda.first();
          IExpr x = k.first();
          // Piecewise({{(m0+m1)^x/(E^(m0+m1)*x!),x>=0}},0)
          return F.Piecewise(
              F.list(F.list(F.Times(F.Exp(F.Subtract(F.Negate(m0), m1)), F.Power(F.Plus(m0, m1), x),
                  F.Power(F.Factorial(x), F.CN1)), F.GreaterEqual(x, F.C0))),
              F.C0);
        }
        if (lambda.isList2() && k.isList2()) {
          IExpr m1 = lambda.first();
          IExpr m2 = lambda.second();
          IExpr x = k.first();
          IExpr y = k.second();
          // Piecewise({{((-m0)^x*HypergeometricU(-x,1-x+y,(-m1*m2)/m0))/(E^(m0+m1+m2)*m2^(x-y)*x!*y!),x>=
          // 0&&y>=0}},0)
          IExpr v2 = F.Negate(m0);
          IExpr v1 = F.Negate(x);
          return F.Piecewise(F.list(F.list(
              F.Times(F.Exp(F.Plus(v2, F.Negate(m1), F.Negate(m2))), F.Power(v2, x),
                  F.Power(m2, F.Plus(v1, y)),
                  F.Power(F.Times(F.Factorial(x), F.Factorial(y)), F.CN1),
                  F.HypergeometricU(v1, F.Plus(F.C1, v1, y),
                      F.Times(F.CN1, F.Power(m0, F.CN1), m1, m2))),
              F.And(F.GreaterEqual(x, F.C0), F.GreaterEqual(y, F.C0)))), F.C0);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        IExpr thetaExpr = dist.arg1();
        IExpr lambdaExpr = dist.arg2();
        if (lambdaExpr.isList()) {
          try {
            double theta = thetaExpr.evalfNaN();
            double[] lambdas = lambdaExpr.toDoubleVector();
            if (lambdas != null && theta > 0) {
              RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);

              // Generate the shared component Y_0 ~ Poisson(theta)
              org.hipparchus.distribution.discrete.PoissonDistribution p0 =
                  new org.hipparchus.distribution.discrete.PoissonDistribution(theta);
              int[] y0_vec = rdg.nextDeviates(p0, size);

              // Generate independent components Y_i ~ Poisson(lambda_i)
              int[][] yi_vecs = new int[lambdas.length][];
              for (int j = 0; j < lambdas.length; j++) {
                org.hipparchus.distribution.discrete.PoissonDistribution pj =
                    new org.hipparchus.distribution.discrete.PoissonDistribution(lambdas[j]);
                yi_vecs[j] = rdg.nextDeviates(pj, size);
              }

              // Combine: X_i = Y_0 + Y_i
              IASTAppendable resultList = F.ListAlloc(size);
              for (int s = 0; s < size; s++) {
                IASTAppendable sampleVec = F.ListAlloc(lambdas.length);
                for (int j = 0; j < lambdas.length; j++) {
                  sampleVec.append(y0_vec[s] + yi_vecs[j][s]);
                }
                resultList.append(sampleVec);
              }
              return resultList;
            }
          } catch (Exception e) {
            // Fallback for symbolic or invalid numeric inputs
          }
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST2()) {
        IExpr theta = dist.arg1();
        IExpr lambda = dist.arg2();
        // Mean vector: {theta + lambda1, theta + lambda2, ...}
        if (lambda.isList()) {
          return ((IAST) lambda).map(val -> F.Power(F.Plus(theta, val), F.CN1D2));
        }
      }
      return F.NIL;
    }

    @Override
    public IExpr variance(IAST dist) {
      // For multivariate Poisson X_i = Y_0 + Y_i, Var(X_i) = Var(Y_0) + Var(Y_i) = theta + lambda_i
      // This is identical to the Mean vector.
      return mean(dist);
    }

  }


  /**
   *
   *
   * <pre>
   * PoissonDistribution(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a Poisson distribution.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Poisson_distribution">Wikipedia - Poisson
   * distribution</a>
   * </ul>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="CDF.md">CDF</a>, <a href="Mean.md">Mean</a>, <a href="Mean.md">Median</a>,
   * <a href="PDF.md">PDF</a>, <a href="Quantile.md">Quantile</a>,
   * <a href="StandardDeviation.md">StandardDeviation</a>, <a href="Variance.md">Variance</a>
   */
  private static final class PoissonDistribution extends AbstractEvaluator implements ICDF,
      IIntegerDistribution, IPDF, IStatistics, IRandomVariate, IGeneratingFunction {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr lambda = dist.arg1();
        // E^(lambda*(z-1))
        return F.Exp(F.Times(lambda, F.Subtract(z, F.C1)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr moment(IAST dist, IExpr n) {
      int order = n.toIntDefault();
      if (dist.isAST1() && order >= 0) {
        // E[X^n] = Sum(StirlingS2(n, k)*lambda^k, {k, 0, n})
        IExpr lambda = dist.arg1();
        IASTAppendable sum = F.PlusAlloc(order + 1);
        for (int k = 0; k <= order; k++) {
          sum.append(F.Times(F.StirlingS2(F.ZZ(order), F.ZZ(k)), F.Power(lambda, F.ZZ(k))));
        }
        return sum;
      }
      return F.NIL;
    }

    /**
     * Print the <code>posprm</code> message if the rate <code>p</code> is a real number which is
     * not positive.
     *
     * @param p the rate parameter of <code>dist</code>
     * @param dist the <code>PoissonDistribution(p)</code>
     * @return <code>true</code> if the message was printed
     */
    private static boolean isNonPositiveParameter(IExpr p, IAST dist) {
      if (p.isReal() && !p.isPositive()) {
        // Parameter `1` at position `2` in `3` is expected to be positive.
        Errors.printMessage(S.PoissonDistribution, "posprm", F.List(p, F.C1, dist));
        return true;
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1()) {
        return F.Greater(dist.arg1(), F.C0);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        if (isNonPositiveParameter(p, dist)) {
          return F.NIL;
        }
        //
        IExpr function =
            // [$ Piecewise({{GammaRegularized(1 + Floor(#), p), # >= 0}}, 0) & $]
            F.Function(
                F.Piecewise(F.list(F.list(F.GammaRegularized(F.Plus(F.C1, F.Floor(F.Slot1)), p),
                    F.GreaterEqual(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr survivalFunction(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        if (isNonPositiveParameter(p, dist)) {
          return F.NIL;
        }
        // the upper tail as a lower incomplete gamma function, not as 1 - CDF:
        // Piecewise({{GammaRegularized(1 + Floor(#), 0, p), # >= 0}}, 1) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(F.GammaRegularized(F.Plus(F.C1, F.Floor(F.Slot1)), F.C0, p),
                F.GreaterEqual(F.Slot1, F.C0))),
            F.C1)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        if (isNonPositiveParameter(p, dist)) {
          return F.NIL;
        }
        // an exact probability like 1-13/E^3 is compared exactly at the end
        if (!p.isReal() || !(k.isReal() || (k.isNumericFunction(true) && !k.isNumber()))) {
          return F.NIL;
        }
        double lambda = ((IReal) p).doubleValue();
        double q = k.evalfNaN();
        if (!(lambda > 0.0) || !(q >= 0.0) || !(q <= 1.0)) {
          return F.NIL;
        }
        if (k.isZero()) {
          return F.C0;
        }
        if (k.isOne() || (q == 1.0 && k.isInexactNumber())) {
          return F.CInfinity;
        }
        double sd = Math.sqrt(lambda);
        if (!k.isInexactNumber()) {
          return exactProbabilityQuantile(k, 0L, POISSON_QUANTILE_LIMIT,
              x -> cornishFisherGuess(x, lambda, sd, 1.0 / sd), j -> poissonCDF(j, lambda),
              j -> poissonSurvival(j, lambda),
              p.isRational() ? j -> cdf(dist, F.ZZ(j), engine) : null, engine);
        }
        long guess = cornishFisherGuess(q, lambda, sd, 1.0 / sd);
        return F.ZZ(discreteQuantile(q, guess, 0L, POISSON_QUANTILE_LIMIT, //
            j -> poissonCDF(j, lambda)));
      }
      return F.NIL;
    }

    /** <code>GammaRegularized(1+j, lambda)</code>, the CDF used by {@link #cdf}. */
    private static double poissonCDF(long j, double lambda) {
      if (j < 0) {
        return 0.0;
      }
      return org.hipparchus.special.Gamma.regularizedGammaQ(1.0 + j, lambda);
    }

    /** <code>1-GammaRegularized(1+j, lambda)</code>, the probability of a value above j. */
    private static double poissonSurvival(long j, double lambda) {
      if (j < 0) {
        return 1.0;
      }
      return org.hipparchus.special.Gamma.regularizedGammaP(1.0 + j, lambda);
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        IExpr arg1 = dist.arg1();
        if (isNonPositiveParameter(arg1, dist)) {
          return F.NIL;
        }
        return arg1;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      if (dist.isAST1()) {
        IExpr arg1 = dist.arg1();
        if (isNonPositiveParameter(arg1, dist)) {
          return F.NIL;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr p = dist.arg1();
        if (isNonPositiveParameter(p, dist)) {
          return F.NIL;
        }
        if (p.isMachineNumber() && p.isReal() && k.isInteger()) {
          // the saddle point form has no overflow of p^k and k! for a large mean
          int count = ((IInteger) k).toIntDefault();
          double mean = ((IReal) p).doubleValue();
          if (count != Integer.MIN_VALUE && mean > 0.0) {
            return F.num(count < 0 ? 0.0
                : new org.hipparchus.distribution.discrete.PoissonDistribution(mean)
                    .probability(count));
          }
        }
        //
        IExpr function =
            // [$ Piecewise({{p^#/(E ^ p * #!), # >= 0}}, 0) & $]
            F.Function(F.Piecewise(F.list(F.list(
                F.Times(F.Power(p, F.Slot1),
                    F.Power(F.Times(F.Exp(p), F.Factorial(F.Slot1)), F.CN1)),
                F.GreaterEqual(F.Slot1, F.C0))), F.C0)); // $$;
        return callFunction(function, k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST1()) {
        // see exception handling in RandonmVariate() function
        IExpr arg1 = dist.arg1();
        if (isNonPositiveParameter(arg1, dist)) {
          return F.NIL;
        }
        double mean = arg1.evalfNaN();
        if (Double.isNaN(mean)) {
          return F.NIL;
        }
        // return F.ZZ(new PoissonGenerator(mean, random).nextValue());
        RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
        int[] vector = rdg
            .nextDeviates(new org.hipparchus.distribution.discrete.PoissonDistribution(mean), size);
        return F.List(vector);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      if (dist.isAST1()) {
        IExpr n = dist.arg1();
        if (isNonPositiveParameter(n, dist)) {
          return F.NIL;
        }
        return n.sqrt().inverse();
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        IExpr arg1 = dist.arg1();
        if (isNonPositiveParameter(arg1, dist)) {
          return F.NIL;
        }
        return arg1;
      }
      return F.NIL;
    }
  }


  public static void initialize() {
    Initializer.init();
  }

  /**
   * <code>BenfordDistribution(b)</code> - Benford's law for the leading digit in base
   * <code>b</code>.
   */
  /**
   * <code>CategoricalDistribution({c1, c2, ...})</code> or
   * <code>CategoricalDistribution({c1, c2, ...}, {w1, w2, ...})</code> - the distribution which
   * draws the category <code>ci</code> with the probability <code>wi/Total(w)</code>; without
   * weights every category is equally likely. The categories are arbitrary expressions.
   */
  private static final class CategoricalDistribution extends AbstractEvaluator
      implements IPDF, IRandomVariate {

    /** @return the categories or <code>null</code> if the arguments don't match */
    private static IAST categories(IAST dist) {
      if ((dist.isAST1() || dist.isAST2()) && dist.arg1().isList() && dist.arg1().argSize() > 0) {
        IAST categories = (IAST) dist.arg1();
        if (dist.isAST1() || (dist.arg2().isList() && dist.arg2().size() == categories.size())) {
          return categories;
        }
      }
      return null;
    }

    /** The probabilities of the categories, the weights divided by their total. */
    private static IAST probabilities(IAST dist, IAST categories, EvalEngine engine) {
      int n = categories.argSize();
      if (dist.isAST1()) {
        return F.constantArray(F.QQ(1, n), n);
      }
      IAST weights = (IAST) dist.arg2();
      IExpr total = engine.evaluate(F.Total(weights));
      return weights.map(w -> engine.evaluate(F.Divide(w, total)), 1);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IAST categories = categories(dist);
      if (categories != null && categories.forAll(IExpr::isNumber)) {
        IAST p = probabilities(dist, categories, EvalEngine.get());
        // Sum(p_i*c_i)
        IASTAppendable sum = F.PlusAlloc(categories.argSize());
        for (int i = 1; i < categories.size(); i++) {
          sum.append(F.Times(p.get(i), categories.get(i)));
        }
        return sum;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    /**
     * The probability of a category; <code>0</code> for an expression which is unequal to all
     * categories and a <code>Piecewise</code> of the equations otherwise.
     */
    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IAST categories = categories(dist);
      if (categories == null || k.isNIL()) {
        return F.NIL;
      }
      if (k.isList() && !categories.exists(x -> x.isList())) {
        // a list of values, not a category
        return ((IAST) k).map(x -> pdf(dist, x, engine), 1);
      }
      IAST p = probabilities(dist, categories, engine);
      // the sum over all categories which equal k
      IASTAppendable sum = F.PlusAlloc(categories.argSize());
      if (categories.exists(x -> x.equals(k))) {
        // the categories are distinct values, so k is just the category it is
        for (int i = 1; i < categories.size(); i++) {
          if (categories.get(i).equals(k)) {
            sum.append(p.get(i));
          }
        }
        return sum.oneIdentity0();
      }
      boolean decided = true;
      for (int i = 1; i < categories.size(); i++) {
        if (categories.get(i).equals(k)) {
          sum.append(p.get(i));
        } else {
          IExpr equal = engine.evaluate(F.Equal(k, categories.get(i)));
          if (equal.isTrue()) {
            sum.append(p.get(i));
          } else if (!equal.isFalse()) {
            decided = false;
          }
        }
      }
      if (decided) {
        return sum.oneIdentity0();
      }
      IASTAppendable pieces = F.ListAlloc(categories.argSize());
      for (int i = 1; i < categories.size(); i++) {
        pieces.append(F.list(p.get(i), F.Equal(k, categories.get(i))));
      }
      return F.Piecewise(pieces, F.C0);
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IAST categories = categories(dist);
      if (categories == null) {
        return F.NIL;
      }
      int n = categories.argSize();
      double[] cumulative = new double[n];
      double total = 0.0;
      for (int i = 0; i < n; i++) {
        double w = dist.isAST1() ? 1.0 : dist.arg2().getAt(i + 1).evalfNaN();
        if (Double.isNaN(w) || w < 0.0 || Double.isInfinite(w)) {
          return F.NIL;
        }
        total += w;
        cumulative[i] = total;
      }
      if (!(total > 0.0)) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(size);
      for (int s = 0; s < size; s++) {
        double u = random.nextDouble() * total;
        int index = n - 1;
        for (int i = 0; i < n; i++) {
          if (u < cumulative[i]) {
            index = i;
            break;
          }
        }
        // skip trailing categories of weight 0 which a rounding u == total would pick
        while (index > 0 && cumulative[index] == cumulative[index - 1]) {
          index--;
        }
        result.append(categories.get(index + 1));
      }
      return result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class BenfordDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IRandomVariate {

    @Override
    public int getSupportLowerBound(IExpr discreteDistribution) {
      return 1;
    }

    @Override
    public int getSupportUpperBound(IExpr discreteDistribution) {
      if (discreteDistribution.isAST1()) {
        int b = discreteDistribution.first().toIntDefault();
        if (b > 1) {
          return b - 1;
        }
      }
      return 9;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr b = dist.arg1();
        if (k.isPresent() && !k.isList()) {
          IExpr floor = engine.evaluate(F.Floor(k));
          if (floor.isReal()) {
            if (floor.isNegativeResult() || floor.isZero()) {
              return F.C0;
            }
            if (b.isReal() && floor.greaterEqual(F.Subtract(b, F.C1)).isTrue()) {
              return F.C1;
            }
            // Log(1 + Floor(k))/Log(b)
            return F.Divide(F.Log(F.Plus(F.C1, floor)), F.Log(b));
          }
        }
        // Piecewise({{Log(1 + Floor(#))/Log(b), 1 <= # < b - 1}, {1, # >= b - 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(F.Divide(F.Log(F.Plus(F.C1, F.Floor(F.Slot1))), F.Log(b)),
                F.And(F.LessEqual(F.C1, F.Slot1), F.Less(F.Slot1, F.Subtract(b, F.C1)))), //
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.list(F.C1, F.GreaterEqual(F.Slot1, F.Subtract(b, F.C1)))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return inverseCDFBySurvival(dist, k, () -> survival(dist), this, engine);
    }

    /** @return <code>null</code> if the parameters are not valid numbers */
    private static Survival survival(IAST dist) {
      if (dist.isAST1()) {
        double b = dist.arg1().evalfNaN();
        // CPD-ON
        if (b > 1.0 && Double.isFinite(b)) {
          // P(X > k) = 1 - Log(1 + k)/Log(b) for 1 <= k < b - 1, and 0 from b - 1 on
          double logB = Math.log(b);
          double last = Math.ceil(b - 1.0);
          long hi = last < SAMPLE_SEARCH_LIMIT ? Math.max(1L, (long) last) : SAMPLE_SEARCH_LIMIT;
          return new Survival(1L, hi,
              k -> k >= b - 1.0 ? 0.0 : Math.max(0.0, 1.0 - Math.log1p(k) / logB),
              oneMinusQ -> (1.0 - oneMinusQ) * logB);
        }
      }
      return null;
    }

    @Override
    public IExpr randomVariate(Random random, IAST dist, int size) {
      return sampleBySurvival(random, size, survival(dist));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        IExpr b = dist.arg1();
        // b - Log(b!)/Log(b)
        return F.Subtract(b, F.Divide(F.Log(F.Factorial(b)), F.Log(b)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1()) {
        return F.GreaterEqual(dist.arg1(), F.C2);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr b = dist.arg1();
        // Piecewise({{Log((1 + #)/#)/Log(b), 1 <= # <= b - 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(F.Divide(F.Log(F.Divide(F.Plus(F.C1, F.Slot1), F.Slot1)), F.Log(b)),
                F.LessEqual(F.C1, F.Slot1, F.Subtract(b, F.C1)))),
            F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      return F.NIL;
    }
  }

  /**
   * <code>BetaBinomialDistribution(a, b, n)</code> - a binomial distribution whose success
   * probability is beta distributed.
   */
  private static final class BetaBinomialDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IGeneratingFunction,
      IRandomVariate {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr n = dist.arg3();
        // Hypergeometric2F1(-n, a, a + b, 1 - z)
        return F.Hypergeometric2F1(F.Negate(n), a, F.Plus(a, b), F.Subtract(F.C1, z));
      }
      return F.NIL;
    }

    @Override
    public int getSupportUpperBound(IExpr discreteDistribution) {
      if (discreteDistribution.isAST3()) {
        int n = ((IAST) discreteDistribution).arg3().toIntDefault();
        if (n >= 0) {
          return n;
        }
      }
      return Integer.MAX_VALUE;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr n = dist.arg3();
        if (k.isPresent() && !k.isList()) {
          IExpr floor = engine.evaluate(F.Floor(k));
          if (floor.isReal()) {
            if (floor.isNegative()) {
              return F.C0;
            }
            if (n.isInteger() && floor.greaterEqual(n).isTrue()) {
              return F.C1;
            }
            if (floor.isInteger() && n.isInteger()) {
              int last = ((IInteger) floor).toIntDefault();
              if (last >= 0 && last < Config.MAX_AST_SIZE) {
                return F.sum(i -> probability(a, b, n, i), 0, last);
              }
            }
          }
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return inverseCDFBySurvival(dist, k, () -> survival(dist), this, engine);
    }

    /** @return <code>null</code> if the parameters are not valid numbers */
    private static Survival survival(IAST dist) {
      if (dist.isAST3()) {
        double a = dist.arg1().evalfNaN();
        double b = dist.arg2().evalfNaN();
        int n = dist.arg3().toIntDefault();
        if (a > 0.0 && b > 0.0 && Double.isFinite(a) && Double.isFinite(b) && n >= 0
            && n <= SAMPLE_TABLE_LIMIT) {
          // the probabilities from P(0) = Beta(a, b+n)/Beta(a, b) and the recurrence
          // P(k)/P(k-1) = ((n-k+1)*(a+k-1))/(k*(b+n-k))
          double[] survival = new double[n + 1];
          double logP = Beta.logBeta(a, b + n) - Beta.logBeta(a, b);
          for (int k = 0; k <= n; k++) {
            if (k > 0) {
              logP += Math.log((n - k + 1.0) * (a + k - 1.0) / (k * (b + n - k)));
            }
            survival[k] = Math.exp(logP);
          }
          // survival[k] = P(X > k), summed from the far end
          double tail = 0.0;
          for (int k = n; k >= 0; k--) {
            double probability = survival[k];
            survival[k] = tail;
            tail += probability;
          }
          // 1 up to rounding
          final double total = tail;
          return new Survival(0L, n, k -> survival[(int) k] / total, null);
        }
      }
      return null;
    }

    @Override
    public IExpr randomVariate(Random random, IAST dist, int size) {
      return sampleBySurvival(random, size, survival(dist));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr n = dist.arg3();
        // (a*n)/(a + b)
        // CPD-OFF generated distribution formulas with matching boilerplate
        return F.Divide(F.Times(a, n), F.Plus(a, b));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST3()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.Greater(dist.arg2(), F.C0),
            F.GreaterEqual(dist.arg3(), F.C0));
            // CPD-ON
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr n = dist.arg3();
        // Piecewise({{(Binomial(n,#)*Pochhammer(a,#)*Pochhammer(b,n-#))/Pochhammer(a+b,n),
        // 0 <= # <= n}}, 0) &
        return callFunction(F.Function(F.Piecewise(
            F.list(F.list(probability(a, b, n, F.Slot1), F.LessEqual(F.C0, F.Slot1, n))), F.C0)),
            k);
      }
      return F.NIL;
    }

    /** <code>(Binomial(n,k)*Pochhammer(a,k)*Pochhammer(b,n-k))/Pochhammer(a+b,n)</code> */
    private static IExpr probability(IExpr a, IExpr b, IExpr n, IExpr k) {
      return F.Divide(
          F.Times(F.Binomial(n, k), F.Pochhammer(a, k), F.Pochhammer(b, F.Subtract(n, k))),
          F.Pochhammer(F.Plus(a, b), n));
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST3()) {
        IExpr a = dist.arg1();
        IExpr b = dist.arg2();
        IExpr n = dist.arg3();
        // (a*b*n*(a + b + n))/((a + b)^2*(1 + a + b))
        return F.Divide(F.Times(a, b, n, F.Plus(a, b, n)),
            F.Times(F.Sqr(F.Plus(a, b)), F.Plus(F.C1, a, b)));
      }
      return F.NIL;
    }
  }

  /**
   * <code>BorelTannerDistribution(alpha, n)</code> - the Borel-Tanner distribution.
   */
  private static final class BorelTannerDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IRandomVariate {

    @Override
    public int getSupportLowerBound(IExpr discreteDistribution) {
      if (discreteDistribution.isAST2()) {
        int n = ((IAST) discreteDistribution).arg2().toIntDefault();
        if (n >= 0) {
          return n;
        }
      }
      return 0;
    }

    /**
     * <code>Log(P(X == x)) = Log(n) - Log(x) - a*x + (x-n)*Log(a*x) - LogGamma(x-n+1)</code>, or
     * <code>null</code> if the parameters are not valid numbers.
     */
    private static LongToDoubleFunction logProbability(IAST dist) {
      double a = dist.arg1().evalfNaN();
      int n = dist.arg2().toIntDefault();
      if (!(0.0 < a && a < 1.0) || n < 1) {
        return null;
      }
      double logN = Math.log(n);
      return x -> logN - Math.log(x) - a * x + (x - n) * Math.log(a * x)
          - Gamma.logGamma(x - n + 1.0);
    }

    /** The limit <code>a*E^(1-a)</code> of the ratio of consecutive probabilities. */
    private static double tailRatio(IAST dist) {
      double a = dist.arg1().evalfNaN();
      return a * Math.exp(1.0 - a);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        int n = dist.arg2().toIntDefault();
        // CPD-OFF generated distribution formulas with matching boilerplate
        return cdfOfNumericArguments(dist, k, this, n >= 1 ? n : -1L, logProbability(dist),
            tailRatio(dist), engine);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2() && k.isReal()) {
        LongToDoubleFunction logProbability = logProbability(dist);
        double q = ((IReal) k).doubleValue();
        if (logProbability != null && q >= 0.0 && q <= 1.0) {
        // CPD-ON
          long n = dist.arg2().toIntDefault();
          if (q == 0.0) {
            return F.ZZ(n);
          }
          if (q == 1.0) {
            return F.CInfinity;
          }
          // CPD-OFF generated distribution formulas with matching boilerplate
          return refineAtTie(quantileBySummation(q, n, logProbability, tailRatio(dist)), n, k,
              dist, this, engine);
        }
      }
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
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        // n/(1 - a)
        return F.Divide(dist.arg2(), F.Subtract(F.C1, dist.arg1()));
        // CPD-ON
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        double a = dist.arg1().evalfNaN();
        int n = dist.arg2().toIntDefault();
        if (0.0 < a && a < 1.0 && n >= 1) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          IASTAppendable list = F.ListAlloc(size);
          for (int i = 0; i < size; i++) {
            long x = progeny(rdg, a, n);
            if (x < 0L) {
              return F.NIL;
            }
            list.append(F.ZZ(x));
          }
          return list;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Less(F.C0, dist.arg1(), F.C1), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr n = dist.arg2();
        // Piecewise({{(n*a^(# - n)*#^(# - n - 1))/(E^(a*#)*(# - n)!), # >= n}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(
                F.Times(n, F.Power(a, F.Subtract(F.Slot1, n)),
                    F.Power(F.Slot1, F.Subtract(F.Subtract(F.Slot1, n), F.C1))),
                F.Times(F.Exp(F.Times(a, F.Slot1)), F.Factorial(F.Subtract(F.Slot1, n)))),
            F.GreaterEqual(F.Slot1, n))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        IExpr a = dist.arg1();
        IExpr n = dist.arg2();
        // (a*n)/(1 - a)^3
        return F.Divide(F.Times(a, n), F.Power(F.Subtract(F.C1, a), F.C3));
      }
      return F.NIL;
    }
  }

  /**
   * <code>LogSeriesDistribution(t)</code> - the logarithmic series distribution.
   */
  private static final class LogSeriesDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IGeneratingFunction,
      IRandomVariate {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr t = dist.arg1();
        // Log(1 - t*z)/Log(1 - t)
        return F.Divide(F.Log(F.Subtract(F.C1, F.Times(t, z))), F.Log(F.Subtract(F.C1, t)));
      }
      return F.NIL;
    }

    @Override
    public int getSupportLowerBound(IExpr discreteDistribution) {
      return 1;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr t = dist.arg1();
        // Piecewise({{1 + Beta(t, 1 + Floor(#), 0)/Log(1 - t), # >= 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Plus(F.C1, F.Divide(F.Beta(t, F.Plus(F.C1, F.Floor(F.Slot1)), F.C0),
                F.Log(F.Subtract(F.C1, t)))),
            F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1() && k.isReal()) {
        double t = dist.arg1().evalfNaN();
        double q = ((IReal) k).doubleValue();
        if (0.0 < t && t < 1.0 && q >= 0.0 && q <= 1.0) {
          if (q == 0.0) {
            return F.C1;
          }
          if (q == 1.0) {
            return F.CInfinity;
          }
          // Log(P(X == x)) = x*Log(t) - Log(x) - Log(-Log(1 - t))
          double logT = Math.log(t);
          double logNormalization = Math.log(-Math.log1p(-t));
          return refineAtTie(quantileBySummation(q, 1L,
              x -> x * logT - Math.log(x) - logNormalization, t), 1L, k, dist, this, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        IExpr t = dist.arg1();
        // -(t/((1 - t)*Log(1 - t)))
        return F.Negate(F.Divide(t, F.Times(F.Subtract(F.C1, t), F.Log(F.Subtract(F.C1, t)))));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    /**
     * Kemp's algorithm LK: <code>1</code> if <code>V >= t</code>, otherwise
     * <code>Floor(1 + Log(V)/Log(q))</code> with <code>q = 1 - (1 - t)^U</code>, for independent
     * uniform <code>U</code> and <code>V</code>. Exact for every <code>0 < t < 1</code>, and a
     * constant number of steps however heavy the tail is as <code>t</code> approaches
     * <code>1</code>.
     */
    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST1()) {
        double t = dist.arg1().evalfNaN();
        if (0.0 < t && t < 1.0) {
          double logOneMinusT = Math.log1p(-t);
          IASTAppendable list = F.ListAlloc(size);
          for (int i = 0; i < size; i++) {
            // uniform in (0,1]
            double v = 1.0 - random.nextDouble();
            if (v >= t) {
              list.append(F.C1);
              continue;
            }
            double q = -Math.expm1(logOneMinusT * (1.0 - random.nextDouble()));
            double x = Math.floor(1.0 + Math.log(v) / Math.log(q));
            if (x < SAMPLE_SEARCH_LIMIT) {
              list.append(F.ZZ((long) x));
            } else {
              IExpr huge = integerFromLog(Math.log(x));
              if (huge.isNIL()) {
                return F.NIL;
              }
              list.append(huge);
            }
          }
          return list;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1()) {
        return F.Less(F.C0, dist.arg1(), F.C1);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr t = dist.arg1();
        // Piecewise({{-(t^#/(#*Log(1 - t))), # >= 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Negate(F.Divide(F.Power(t, F.Slot1), F.Times(F.Slot1, F.Log(F.Subtract(F.C1, t))))),
            F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        IExpr t = dist.arg1();
        // -((t*(t + Log(1 - t)))/((-1 + t)^2*Log(1 - t)^2))
        return F.Negate(F.Divide(F.Times(t, F.Plus(t, F.Log(F.Subtract(F.C1, t)))),
            F.Times(F.Sqr(F.Plus(F.CN1, t)), F.Sqr(F.Log(F.Subtract(F.C1, t))))));
      }
      return F.NIL;
    }
  }

  /**
   * <code>PoissonConsulDistribution(mu, lambda)</code> - the generalized (Consul) Poisson
   * distribution.
   */
  private static final class PoissonConsulDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IRandomVariate {

    /**
     * <code>Log(P(X == x)) = Log(mu) + (x-1)*Log(mu + lambda*x) - mu - lambda*x - LogGamma(x+1)</code>,
     * or <code>null</code> if the parameters are not valid numbers.
     */
    private static LongToDoubleFunction logProbability(IAST dist) {
      double mu = dist.arg1().evalfNaN();
      double lambda = dist.arg2().evalfNaN();
      if (!(0.0 < mu && Double.isFinite(mu)) || !(0.0 <= lambda && lambda < 1.0)) {
        return null;
      }
      double logMu = Math.log(mu);
      return x -> logMu + (x - 1.0) * Math.log(mu + lambda * x) - mu - lambda * x
          - Gamma.logGamma(x + 1.0);
    }

    /** The limit <code>lambda*E^(1-lambda)</code> of the ratio of consecutive probabilities. */
    private static double tailRatio(IAST dist) {
      double lambda = dist.arg2().evalfNaN();
      return lambda * Math.exp(1.0 - lambda);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        // CPD-OFF generated distribution formulas with matching boilerplate
        return cdfOfNumericArguments(dist, k, this, 0L, logProbability(dist), tailRatio(dist),
            engine);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2() && k.isReal()) {
        LongToDoubleFunction logProbability = logProbability(dist);
        double q = ((IReal) k).doubleValue();
        if (logProbability != null && q >= 0.0 && q <= 1.0) {
        // CPD-ON
          if (q == 0.0) {
            return F.C0;
          }
          if (q == 1.0) {
            return F.CInfinity;
          }
          // CPD-OFF generated distribution formulas with matching boilerplate
          return refineAtTie(quantileBySummation(q, 0L, logProbability, tailRatio(dist)), 0L, k,
              dist, this, engine);
        }
      }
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
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST2()) {
        // m/(1 - lambda)
        return F.Divide(dist.arg1(), F.Subtract(F.C1, dist.arg2()));
        // CPD-ON
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    /**
     * The total progeny of a branching process with Poisson distributed children of mean
     * <code>lambda</code>, started by a Poisson distributed number of ancestors of mean
     * <code>mu</code> (Consul and Shenton): a <code>BorelTannerDistribution(lambda, n)</code>
     * deviate for <code>n</code> ancestors, and <code>0</code> without any.
     */
    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      if (dist.isAST2()) {
        double mu = dist.arg1().evalfNaN();
        double lambda = dist.arg2().evalfNaN();
        if (0.0 < mu && mu < PROGENY_LIMIT && 0.0 <= lambda && lambda < 1.0) {
          RandomDataGenerator rdg = RandomFunctions.randomDataGenerator(random);
          IASTAppendable list = F.ListAlloc(size);
          for (int i = 0; i < size; i++) {
            long x = progeny(rdg, lambda, poisson(rdg, mu));
            if (x < 0L) {
              return F.NIL;
            }
            list.append(F.ZZ(x));
          }
          return list;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST2()) {
        return F.And(F.Greater(dist.arg1(), F.C0), F.LessEqual(F.C0, dist.arg2()),
            F.Less(dist.arg2(), F.C1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST2()) {
        IExpr m = dist.arg1();
        IExpr lambda = dist.arg2();
        // Piecewise({{(m*(m + lambda*#)^(# - 1))/(E^(m + lambda*#)*#!), # >= 0}}, 0) &
        IExpr argument = F.Plus(m, F.Times(lambda, F.Slot1));
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(m, F.Power(argument, F.Subtract(F.Slot1, F.C1))),
                F.Times(F.Exp(argument), F.Factorial(F.Slot1))),
            F.GreaterEqual(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST2()) {
        // m/(1 - lambda)^3
        return F.Divide(dist.arg1(), F.Power(F.Subtract(F.C1, dist.arg2()), F.C3));
      }
      return F.NIL;
    }
  }

  /**
   * <code>WaringYuleDistribution(a)</code> or <code>WaringYuleDistribution(a, b)</code> - the
   * Waring-Yule distribution.
   */
  private static final class WaringYuleDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IRandomVariate {

    /** The two shape parameters; the 1-argument form uses <code>b == 1</code>. */
    private static IExpr[] shapes(IAST dist) {
      if (dist.isAST1()) {
        return new IExpr[] {dist.arg1(), F.C1};
      }
      if (dist.isAST2()) {
        return new IExpr[] {dist.arg1(), dist.arg2()};
      }
      return null;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] shapes = shapes(dist);
      if (shapes != null) {
        IExpr a = shapes[0];
        IExpr b = shapes[1];
        // Piecewise({{1 - Pochhammer(b, 1 + Floor(#))/Pochhammer(a + b, 1 + Floor(#)), # >= 0}},
        // 0) &
        IExpr n = F.Plus(F.C1, F.Floor(F.Slot1));
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Subtract(F.C1, F.Divide(F.Pochhammer(b, n), F.Pochhammer(F.Plus(a, b), n))),
            F.GreaterEqual(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      return inverseCDFBySurvival(dist, k, () -> survival(dist), this, engine);
    }

    /** @return <code>null</code> if the parameters are not valid numbers */
    private static Survival survival(IAST dist) {
      IExpr[] shapes = shapes(dist);
      if (shapes != null) {
        double a = shapes[0].evalfNaN();
        double b = shapes[1].evalfNaN();
        if (a > 0.0 && b > 0.0 && Double.isFinite(a) && Double.isFinite(b)) {
          // P(X > k) = Pochhammer(b, k+1)/Pochhammer(a+b, k+1) = Beta(b+k+1, a)/Beta(b, a)
          double logBeta0 = Beta.logBeta(b, a);
          // P(X > k) ~ Gamma(a+b)/Gamma(b)*k^(-a) for large k
          double logConstant = Gamma.logGamma(a + b) - Gamma.logGamma(b);
          return new Survival(0L, SAMPLE_SEARCH_LIMIT,
              k -> Math.exp(Beta.logBeta(b + k + 1.0, a) - logBeta0),
              oneMinusQ -> (logConstant - Math.log(oneMinusQ)) / a);
        }
      }
      return null;
    }

    @Override
    public IExpr randomVariate(Random random, IAST dist, int size) {
      return sampleBySurvival(random, size, survival(dist));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      IExpr[] shapes = shapes(dist);
      if (shapes != null) {
        IExpr a = shapes[0];
        IExpr b = shapes[1];
        // Piecewise({{b/(a - 1), a > 1}}, Infinity)
        return F.Piecewise(F.list(F.list(F.Divide(b, F.Subtract(a, F.C1)), F.Greater(a, F.C1))),
            F.oo);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      IExpr[] shapes = shapes(dist);
      if (shapes != null) {
        return F.And(F.Greater(shapes[0], F.C0), F.Greater(shapes[1], F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      IExpr[] shapes = shapes(dist);
      if (shapes != null) {
        IExpr a = shapes[0];
        IExpr b = shapes[1];
        // Piecewise({{(a*Pochhammer(b, #))/Pochhammer(a + b, 1 + #), # >= 0}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(F.Times(a, F.Pochhammer(b, F.Slot1)),
                F.Pochhammer(F.Plus(a, b), F.Plus(F.C1, F.Slot1))),
            F.GreaterEqual(F.Slot1, F.C0))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr[] shapes = shapes(dist);
      if (shapes != null) {
        IExpr a = shapes[0];
        IExpr b = shapes[1];
        // Piecewise({{(a*b*(a + b - 1))/((a - 2)*(a - 1)^2), a > 2}}, Infinity)
        return F
            .Piecewise(
                F.list(F.list(
                    F.Divide(F.Times(a, b, F.Plus(a, b, F.CN1)),
                        F.Times(F.Subtract(a, F.C2), F.Sqr(F.Subtract(a, F.C1)))),
                    F.Greater(a, F.C2))),
                F.oo);
      }
      return F.NIL;
    }
  }

  /**
   * <code>ZipfDistribution(rho)</code> (zeta distribution) or <code>ZipfDistribution(n, rho)</code>
   * (finite Zipf distribution).
   */
  private static final class ZipfDistribution extends AbstractEvaluator
      implements ICDF, IIntegerDistribution, IPDF, IStatistics, IGeneratingFunction,
      IRandomVariate {

    @Override
    public @AllowNIL IExpr pgf(IAST dist, IExpr z, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr r = dist.arg1();
        // PolyLog(1 + r, z)/Zeta(1 + r)
        return F.Divide(F.PolyLog(F.Plus(F.C1, r), z), F.Zeta(F.Plus(F.C1, r)));
      }
      // the finite 2 argument form is covered by the generic enumeration of the support
      return F.NIL;
    }

    @Override
    public int getSupportLowerBound(IExpr discreteDistribution) {
      return 1;
    }

    @Override
    public int getSupportUpperBound(IExpr discreteDistribution) {
      if (discreteDistribution.isAST2()) {
        int n = ((IAST) discreteDistribution).arg1().toIntDefault();
        if (n >= 1) {
          return n;
        }
      }
      return Integer.MAX_VALUE;
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr r = dist.arg1();
        // Piecewise({{HarmonicNumber(Floor(#), 1 + r)/Zeta(1 + r), # >= 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Divide(F.HarmonicNumber(F.Floor(F.Slot1), F.Plus(F.C1, r)), F.Zeta(F.Plus(F.C1, r))),
            F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
      }
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr r = dist.arg2();
        // CPD-ON
        // Piecewise({{HarmonicNumber(Floor(#), 1 + r)/HarmonicNumber(n, 1 + r), 1 <= # < n},
        // {1, # >= n}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(//
            F.list(
                F.Divide(F.HarmonicNumber(F.Floor(F.Slot1), F.Plus(F.C1, r)),
                    F.HarmonicNumber(n, F.Plus(F.C1, r))),
                F.And(F.LessEqual(F.C1, F.Slot1), F.Less(F.Slot1, n))), //
            F.list(F.C1, F.GreaterEqual(F.Slot1, n))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1() && k.isRational() && !k.isZero() && !k.isOne()) {
        // the CDF of the unbounded distribution is a ratio with a zeta value, which an exact
        // probability can't be compared with exactly
        return F.NIL;
      }
      return inverseCDFBySurvival(dist, k, () -> survival(dist), this, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /** @return <code>null</code> if the parameters are not valid numbers */
    private static Survival survival(IAST dist) {
      double rho;
      // 0 for the unbounded zeta distribution
      int n;
      if (dist.isAST1()) {
        rho = dist.arg1().evalfNaN();
        n = 0;
      } else if (dist.isAST2()) {
        n = dist.arg1().toIntDefault();
        rho = dist.arg2().evalfNaN();
        if (n < 1) {
          return null;
        }
      } else {
        return null;
      }
      if (!(rho > 0.0) || !Double.isFinite(rho)) {
        return null;
      }
      final double s = 1.0 + rho;
      if (n > 0 && n <= SAMPLE_TABLE_LIMIT) {
        // suffix[j] = Sum(i^(-s), {i, j, n}), summed from the smallest term
        double[] suffix = new double[n + 2];
        for (int j = n; j >= 1; j--) {
          suffix[j] = suffix[j + 1] + Math.pow(j, -s);
        }
        final double total = suffix[1];
        return new Survival(1L, n, k -> suffix[(int) k + 1] / total, null);
      }
      // suffix[j] = Sum(i^(-s), {i, j, Infinity}) == HurwitzZeta(s, j)
      double[] suffix = new double[ZIPF_TABLE_SIZE + 2];
      suffix[ZIPF_TABLE_SIZE + 1] = zetaTail(s, ZIPF_TABLE_SIZE + 1.0);
      for (int j = ZIPF_TABLE_SIZE; j >= 1; j--) {
        suffix[j] = suffix[j + 1] + Math.pow(j, -s);
      }
      LongToDoubleFunction tail =
          x -> x <= ZIPF_TABLE_SIZE + 1 ? suffix[(int) x] : zetaTail(s, x);
      if (n == 0) {
        // P(X > k) = HurwitzZeta(s, k+1)/Zeta(s) ~ k^(-rho)/(rho*Zeta(s)) for large k
        final double zeta = suffix[1];
        final double logConstant = -Math.log(rho * zeta);
        return new Survival(1L, SAMPLE_SEARCH_LIMIT,
            k -> tail.applyAsDouble(k + 1) / zeta,
            oneMinusQ -> (logConstant - Math.log(oneMinusQ)) / rho);
      }
      // P(X > k) = (HurwitzZeta(s, k+1) - HurwitzZeta(s, n+1))/HarmonicNumber(n, s)
      final double end = tail.applyAsDouble(n + 1L);
      final double total = suffix[1] - end;
      return new Survival(1L, n,
          k -> Math.max(0.0, tail.applyAsDouble(k + 1) - end) / total, null);
    }

    @Override
    public IExpr randomVariate(Random random, IAST dist, int size) {
      return sampleBySurvival(random, size, survival(dist));
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      if (dist.isAST1()) {
        IExpr r = dist.arg1();
        // Piecewise({{Zeta(r)/Zeta(1 + r), r > 1}}, Infinity)
        return F.Piecewise(
            F.list(F.list(F.Divide(F.Zeta(r), F.Zeta(F.Plus(F.C1, r))), F.Greater(r, F.C1))), F.oo);
      }
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr r = dist.arg2();
        // HarmonicNumber(n, r)/HarmonicNumber(n, 1 + r)
        return F.Divide(F.HarmonicNumber(n, r), F.HarmonicNumber(n, F.Plus(F.C1, r)));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr parameterAssumptions(IAST dist) {
      if (dist.isAST1()) {
        return F.Greater(dist.arg1(), F.C0);
      }
      if (dist.isAST2()) {
        return F.And(F.GreaterEqual(dist.arg1(), F.C1), F.Greater(dist.arg2(), F.C0));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr k, EvalEngine engine) {
      if (dist.isAST1()) {
        IExpr r = dist.arg1();
        // Piecewise({{#^(-1 - r)/Zeta(1 + r), # >= 1}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            // CPD-OFF generated distribution formulas with matching boilerplate
            F.Divide(F.Power(F.Slot1, F.Subtract(F.CN1, r)), F.Zeta(F.Plus(F.C1, r))),
            F.GreaterEqual(F.Slot1, F.C1))), F.C0)), k);
      }
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr r = dist.arg2();
        // CPD-ON
        // Piecewise({{#^(-1 - r)/HarmonicNumber(n, 1 + r), 1 <= # <= n}}, 0) &
        return callFunction(F.Function(F.Piecewise(F.list(F.list(//
            F.Divide(F.Power(F.Slot1, F.Subtract(F.CN1, r)), F.HarmonicNumber(n, F.Plus(F.C1, r))),
            F.LessEqual(F.C1, F.Slot1, n))), F.C0)), k);
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      if (dist.isAST1()) {
        IExpr r = dist.arg1();
        // Piecewise({{-(Zeta(r)^2/Zeta(1 + r)^2) + Zeta(-1 + r)/Zeta(1 + r), r > 2}}, Infinity)
        return F.Piecewise(F.list(F.list(//
            F.Plus(F.Negate(F.Divide(F.Sqr(F.Zeta(r)), F.Sqr(F.Zeta(F.Plus(F.C1, r))))),
                F.Divide(F.Zeta(F.Plus(F.CN1, r)), F.Zeta(F.Plus(F.C1, r)))),
            F.Greater(r, F.C2))), F.oo);
      }
      if (dist.isAST2()) {
        IExpr n = dist.arg1();
        IExpr r = dist.arg2();
        // HarmonicNumber(n,-1+r)/HarmonicNumber(n,1+r)
        // - (HarmonicNumber(n,r)/HarmonicNumber(n,1+r))^2
        IExpr denominator = F.HarmonicNumber(n, F.Plus(F.C1, r));
        return F.Subtract(F.Divide(F.HarmonicNumber(n, F.Plus(F.CN1, r)), denominator),
            F.Sqr(F.Divide(F.HarmonicNumber(n, r), denominator)));
      }
      return F.NIL;
    }
  }

  /** Whether an expression is a number which is no integer, also no machine integer. */
  private static boolean isFraction(IExpr value) {
    return value.isNumber() && !value.isNumIntValue();
  }
}
