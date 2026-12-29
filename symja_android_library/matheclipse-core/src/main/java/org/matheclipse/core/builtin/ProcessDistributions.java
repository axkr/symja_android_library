package org.matheclipse.core.builtin;

import java.util.Random;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.ICDF;
import org.matheclipse.core.interfaces.statistics.IDiscreteDistribution;
import org.matheclipse.core.interfaces.statistics.IPDF;
import org.matheclipse.core.interfaces.statistics.IRandomVariate;
import org.matheclipse.core.interfaces.statistics.IStatistics;

/**
 * Distributions derived from random processes and random graphs:
 * <code>GeometricBrownianMotionProcess</code>, <code>SliceDistribution</code>,
 * <code>StationaryDistribution</code>, <code>FirstPassageTimeDistribution</code> and
 * <code>GraphPropertyDistribution</code>.
 */
public final class ProcessDistributions {

  private ProcessDistributions() {}

  /** The largest number of steps of a Markov chain which a probability is computed for. */
  private static final int MAX_STEPS = 100_000;

  // ---------------------------------------------------------------- Markov chains

  /** <code>DiscreteMarkovProcess(i0, m)</code> with a numeric square matrix <code>m</code>. */
  static final class Markov {
    /** The start distribution. */
    final IAST alpha;
    final IAST matrix;
    final int n;

    private Markov(IAST alpha, IAST matrix) {
      this.alpha = alpha;
      this.matrix = matrix;
      this.n = matrix.argSize();
    }

    /** The chain of a <code>DiscreteMarkovProcess</code>, or {@code null}. */
    static Markov of(IExpr process) {
      if (!process.isAST(S.DiscreteMarkovProcess, 3)) {
        return null;
      }
      int[] dimensions = process.second().isMatrix();
      if (dimensions == null || dimensions[0] != dimensions[1] || dimensions[0] == 0
          || !((IAST) process.second()).forAll(row -> isProbabilityVector(row))) {
        return null;
      }
      IAST matrix = (IAST) process.second();
      int n = dimensions[0];
      IExpr start = process.first();
      if (start.isInteger()) {
        int i0 = start.toIntDefault();
        if (i0 < 1 || i0 > n) {
          return null;
        }
        IASTAppendable alpha = F.ListAlloc(n);
        for (int i = 1; i <= n; i++) {
          alpha.append(i == i0 ? F.C1 : F.C0);
        }
        return new Markov(alpha, matrix);
      }
      if (start.isList() && start.argSize() == n && isProbabilityVector(start)) {
        return new Markov((IAST) start, matrix);
      }
      return null;
    }

    IExpr entry(int i, int j) {
      return matrix.getPart(i + 1, j + 1);
    }

    /** The matrix of the rows and columns (counted from 0). */
    IAST submatrix(int[] rows, int[] columns) {
      IASTAppendable result = F.ListAlloc(rows.length);
      for (int i : rows) {
        IASTAppendable row = F.ListAlloc(columns.length);
        for (int j : columns) {
          row.append(entry(i, j));
        }
        result.append(row);
      }
      return result;
    }

    /** <code>Total(m[[rows, columns]], {2})</code>: the probabilities to move into columns. */
    IAST rowSums(int[] rows, int[] columns) {
      IASTAppendable result = F.ListAlloc(rows.length);
      for (int i : rows) {
        IASTAppendable sum = F.PlusAlloc(columns.length);
        for (int j : columns) {
          sum.append(entry(i, j));
        }
        result.append(sum.oneIdentity0());
      }
      return result;
    }
  }

  /** Whether the entries are numbers <code>&gt;= 0</code> with the sum 1. */
  private static boolean isProbabilityVector(IExpr vector) {
    if (!vector.isList()) {
      return false;
    }
    double sum = 0.0;
    for (IExpr entry : (IAST) vector) {
      double value = entry.evalfNaN();
      if (!(value >= 0.0)) {
        return false;
      }
      sum += value;
    }
    return Math.abs(sum - 1.0) <= 1.0e-10;
  }

  private static IAST part(IAST vector, int[] indices) {
    IASTAppendable result = F.ListAlloc(indices.length);
    for (int i : indices) {
      result.append(vector.get(i + 1));
    }
    return result;
  }

  private static int[] complement(int n, boolean[] in) {
    int count = 0;
    for (boolean b : in) {
      count += b ? 0 : 1;
    }
    int[] result = new int[count];
    for (int i = 0, k = 0; i < n; i++) {
      if (!in[i]) {
        result[k++] = i;
      }
    }
    return result;
  }

  private static IAST ones(int n) {
    return F.constantArray(F.C1, n);
  }

  /** <code>Inverse(IdentityMatrix(k) - q)</code>, or {@link F#NIL}. */
  private static @AllowNIL IExpr fundamentalMatrix(IAST q, EvalEngine engine) {
    IExpr inverse =
        engine.evaluate(F.Inverse(F.Subtract(F.IdentityMatrix(q.argSize()), q)));
    return inverse.isMatrix() != null ? inverse : F.NIL;
  }

  /**
   * The limit of the averages of the state distributions <code>alpha.m^t</code>. Each closed class
   * of states has a unique stationary distribution; it is weighted with the probability to enter
   * the class from the start distribution.
   */
  static IExpr[] stationary(Markov chain, EvalEngine engine) {
    int n = chain.n;
    boolean[][] reach = new boolean[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        reach[i][j] = i == j || !chain.entry(i, j).isZero();
      }
    }
    for (int k = 0; k < n; k++) {
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          reach[i][j] |= reach[i][k] && reach[k][j];
        }
      }
    }
    boolean[] recurrent = new boolean[n];
    for (int i = 0; i < n; i++) {
      recurrent[i] = true;
      for (int j = 0; j < n; j++) {
        if (reach[i][j] && !reach[j][i]) {
          recurrent[i] = false;
        }
      }
    }
    int[] transients = complement(n, recurrent);
    IExpr fundamental = F.NIL;
    if (transients.length > 0) {
      fundamental = fundamentalMatrix(chain.submatrix(transients, transients), engine);
      if (fundamental.isNIL()) {
        return null;
      }
    }
    IExpr[] pi = new IExpr[n];
    java.util.Arrays.fill(pi, F.C0);
    boolean[] done = new boolean[n];
    for (int i = 0; i < n; i++) {
      if (!recurrent[i] || done[i]) {
        continue;
      }
      boolean[] in = new boolean[n];
      for (int j = 0; j < n; j++) {
        in[j] = !(recurrent[j] && reach[i][j]);
        done[j] |= !in[j];
      }
      int[] states = complement(n, in);
      // pi.(m - 1) == 0 on the class
      IAST sub = chain.submatrix(states, states);
      IExpr nullSpace = engine.evaluate(F.NullSpace(
          F.Transpose(F.Subtract(sub, F.IdentityMatrix(states.length)))));
      if (!nullSpace.isList1() || !nullSpace.first().isList()) {
        return null;
      }
      IExpr vector = nullSpace.first();
      IExpr weight = F.Total(part(chain.alpha, states));
      if (transients.length > 0) {
        weight = F.Plus(weight, LinearAlgebraUtil.dotTogether(engine, part(chain.alpha,
            transients), fundamental,
            chain.rowSums(transients, states)));
      }
      IExpr scale = engine.evaluate(F.Divide(weight, F.Total(vector)));
      for (int k = 0; k < states.length; k++) {
        pi[states[k]] = engine.evaluate(F.Times(scale, vector.getAt(k + 1)));
      }
      engine.checkTimeLimit();
    }
    return pi;
  }

  /** <code>alpha.m^t</code>, or {@code null}. */
  static IExpr[] slice(Markov chain, int t, EvalEngine engine) {
    IExpr distribution = chain.alpha;
    for (int step = 0; step < t; step++) {
      distribution = LinearAlgebraUtil.dotTogether(engine, distribution, chain.matrix);
      engine.checkTimeLimit();
    }
    if (!distribution.isList()) {
      return null;
    }
    IExpr[] p = new IExpr[chain.n];
    for (int i = 0; i < p.length; i++) {
      p[i] = distribution.getAt(i + 1);
    }
    return p;
  }

  /** A state drawn from the probabilities <code>p</code>, counted from <code>1</code>. */
  private static int draw(double[] p, Random random) {
    double u = random.nextDouble();
    double sum = 0.0;
    for (int i = 0; i < p.length; i++) {
      sum += p[i];
      if (u < sum) {
        return i + 1;
      }
    }
    return p.length;
  }

  private static double[] doubles(IExpr[] values) {
    double[] d = new double[values.length];
    for (int i = 0; i < d.length; i++) {
      d[i] = values[i].evalfNaN();
      if (!(d[i] >= 0.0)) {
        return null;
      }
    }
    return d;
  }

  /**
   * A distribution on the states <code>1, ..., n</code> of a Markov chain:
   * <code>SliceDistribution(DiscreteMarkovProcess(...), t)</code> and
   * <code>StationaryDistribution(DiscreteMarkovProcess(...))</code>.
   */
  private abstract static class States extends AbstractEvaluator
      implements IDiscreteDistribution, IPDF, ICDF, IStatistics, IRandomVariate {

    /** The probabilities of the states, or {@code null}. */
    abstract IExpr[] probabilities(IAST dist, EvalEngine engine);

    /** Whether the PDF of a symbol is restricted to the states by a Piecewise. */
    abstract boolean restrictedDensity();

    @Override
    public int getSupportLowerBound(IExpr dist) {
      return 1;
    }

    @Override
    public int getSupportUpperBound(IExpr dist) {
      Markov chain = dist.isAST() && dist.argSize() > 0 ? Markov.of(dist.first()) : null;
      return chain == null ? Integer.MAX_VALUE : chain.n;
    }

    /**
     * The probability of a number <code>x</code>; for a symbol <code>Sum(p_i*Boole(x == i))</code>,
     * for a stationary distribution under the condition <code>1 &lt;= x &lt;= n</code>.
     */
    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = probabilities(dist, engine);
      if (p == null || !x.isPresent()) {
        return F.NIL;
      }
      if (x.isList()) {
        return ((IAST) x).map(v -> pdf(dist, v, engine).orElse(F.PDF(dist, v)));
      }
      if (x.isNumber()) {
        int k = x.isNumIntValue() ? x.toIntDefault() : 0;
        if (k < 1 || k > p.length) {
          return F.C0;
        }
        return ClosedFormDistributions.numeric(p[k - 1], x, engine);
      }
      IASTAppendable sum = F.PlusAlloc(p.length);
      for (int i = 0; i < p.length; i++) {
        sum.append(F.Times(p[i], F.Boole(F.Equal(x, F.ZZ(i + 1)))));
      }
      return restrictedDensity()
          ? F.Piecewise(
              F.list(F.list(sum.oneIdentity0(), F.LessEqual(F.C1, x, F.ZZ(p.length)))), F.C0)
          : sum.oneIdentity0();
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] p = probabilities(dist, engine);
      if (p == null || !x.isPresent()) {
        return F.NIL;
      }
      if (x.isList()) {
        return ((IAST) x).map(v -> cdf(dist, v, engine).orElse(F.CDF(dist, v)));
      }
      if (!x.isReal()) {
        return x.isNumericFunction() ? F.NIL : steps(p, x, engine);
      }
      int k = engine.evaluate(F.Floor(x)).toIntDefault(Integer.MIN_VALUE);
      if (k == Integer.MIN_VALUE) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(p.length);
      for (int i = 0; i < Math.min(k, p.length); i++) {
        sum.append(p[i]);
      }
      return ClosedFormDistributions.numeric(engine.evaluate(sum.oneIdentity0()), x, engine);
    }

    /** The CDF of a symbol, a step function. */
    private static IExpr steps(IExpr[] p, IExpr x, EvalEngine engine) {
      IASTAppendable pieces = F.ListAlloc(p.length);
      IExpr sum = F.C0;
      for (int k = 1; k < p.length; k++) {
        sum = engine.evaluate(F.Plus(sum, p[k - 1]));
        if (!sum.isZero()) {
          pieces.append(F.list(sum, F.function(S.Inequality, F.ZZ(k), S.LessEqual, x, S.Less,
              F.ZZ(k + 1))));
        }
      }
      pieces.append(F.list(F.C1, F.GreaterEqual(x, F.ZZ(p.length))));
      return F.Piecewise(pieces, F.C0);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      return F.NIL;
    }

    /** <code>Sum(i^k*p_i)</code>. */
    private @AllowNIL IExpr moment(IAST dist, int k) {
      EvalEngine engine = EvalEngine.get();
      IExpr[] p = probabilities(dist, engine);
      if (p == null) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(p.length);
      for (int i = 0; i < p.length; i++) {
        sum.append(F.Times(F.ZZ((long) Math.pow(i + 1, k)), p[i]));
      }
      return engine.evaluate(sum.oneIdentity0());
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return moment(dist, 1);
    }

    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      IExpr mean = moment(dist, 1);
      IExpr second = mean.isNIL() ? F.NIL : moment(dist, 2);
      return second.isNIL() ? F.NIL
          : EvalEngine.get().evaluate(F.Subtract(second, F.Sqr(mean)));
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
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      IExpr[] p = probabilities(dist, EvalEngine.get());
      double[] d = p == null ? null : doubles(p);
      if (d == null) {
        return F.NIL;
      }
      IASTAppendable samples = F.ListAlloc(size);
      for (int j = 0; j < size; j++) {
        samples.append(F.ZZ(draw(d, random)));
        EvalEngine.get().checkTimeLimit();
      }
      return samples;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * <code>SliceDistribution(proc, t)</code>: the distribution of the process at the time
   * <code>t</code>, which is <code>proc(t)</code>; of <code>WienerProcess</code> at the times
   * <code>{t1, t2, ...}</code> the multinormal distribution with the covariances
   * <code>sigma^2*Min(ti, tj)</code>. The slice of a <code>DiscreteMarkovProcess</code> at an
   * integer time is the distribution <code>alpha.m^t</code> of its states.
   */
  private static final class Slice extends States {

    @Override
    IExpr[] probabilities(IAST dist, EvalEngine engine) {
      Markov chain = dist.isAST2() ? Markov.of(dist.arg1()) : null;
      int t = chain == null ? -1 : dist.arg2().toIntDefault(-1);
      return t < 0 || t > MAX_STEPS ? null : slice(chain, t, engine);
    }

    @Override
    boolean restrictedDensity() {
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST2() || !ast.arg1().isAST()) {
        return F.NIL;
      }
      IAST process = (IAST) ast.arg1();
      IExpr t = ast.arg2();
      if (t.isList()) {
        if (process.isAST(S.WienerProcess, 1) || process.isAST(S.WienerProcess, 3)) {
          IExpr mu = process.isAST0() ? F.C0 : process.arg1();
          IExpr sigma = process.isAST0() ? F.C1 : process.arg2();
          IAST times = (IAST) t;
          int n = times.argSize();
          if (n == 2) {
            IExpr first = times.arg1();
            IExpr second = times.arg2();
            return F.ternaryAST3(S.BinormalDistribution,
                F.list(F.Times(mu, first), F.Times(mu, second)),
                F.list(F.Times(sigma, F.Sqrt(first)), F.Times(sigma, F.Sqrt(second))),
                F.Divide(F.Min(first, second), F.Sqrt(F.Times(first, second))));
          }
          IASTAppendable covariance = F.ListAlloc(n);
          for (int i = 1; i <= n; i++) {
            IASTAppendable row = F.ListAlloc(n);
            for (int j = 1; j <= n; j++) {
              row.append(F.Times(F.Sqr(sigma), F.Min(times.get(i), times.get(j))));
            }
            covariance.append(row);
          }
          return F.MultinormalDistribution(times.map(ti -> F.Times(mu, ti)), covariance);
        }
        return F.NIL;
      }
      if (process.isAST(S.DiscreteMarkovProcess)) {
        return F.NIL;
      }
      IExpr distribution = engine.evaluate(F.unaryAST1(process, t));
      return distribution.isDistribution() ? distribution : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>StationaryDistribution(proc)</code>: the limit distribution of the process. For a
   * <code>DiscreteMarkovProcess</code> it is the limit of the averages of the state distributions,
   * which depends on the start state if the chain has more than one closed class.
   */
  private static final class Stationary extends States {

    @Override
    IExpr[] probabilities(IAST dist, EvalEngine engine) {
      Markov chain = dist.isAST1() ? Markov.of(dist.arg1()) : null;
      return chain == null ? null : stationary(chain, engine);
    }

    @Override
    boolean restrictedDensity() {
      return true;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST1() || !ast.arg1().isAST() || ast.arg1().isAST(S.DiscreteMarkovProcess)) {
        return F.NIL;
      }
      IAST process = (IAST) ast.arg1();
      if (process.isAST(S.OrnsteinUhlenbeckProcess, 5)) {
        // the start value is forgotten
        process = process.removeAtCopy(4);
      }
      if (process.isAST(S.ARProcess, 3) || process.isAST(S.MAProcess, 3)
          || process.isAST(S.ARMAProcess, 4)) {
        // weakly stationary without a constant: mean 0 and the autocovariance at the lag 0
        IExpr variance = engine.evaluate(F.binaryAST2(S.CovarianceFunction, process, F.C0));
        return variance.isPositiveResult() ? F.NormalDistribution(F.C0, F.Sqrt(variance)) : F.NIL;
      }
      ISymbol t = F.Dummy("t");
      IExpr distribution = engine.evaluate(F.unaryAST1(process, t));
      return distribution.isDistribution() && distribution.isFree(t) ? distribution : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>FirstPassageTimeDistribution(DiscreteMarkovProcess(alpha, m), f)</code>: the first time
   * <code>&gt;= 1</code> at which the chain is in a state of <code>f</code>. With
   * <code>beta = alpha.m</code>, the transients part <code>q</code> of <code>m</code> outside of
   * <code>f</code> and the probabilities <code>r</code> to move into <code>f</code>:
   * <code>P(1) = Total(beta[[f]])</code>, <code>P(k) = beta[[T]].q^(k-2).r</code>. With the
   * fundamental matrix <code>N = Inverse(1 - q)</code> the mean is <code>1 + beta[[T]].N.1</code>.
   */
  private static final class FirstPassage extends AbstractEvaluator
      implements IDiscreteDistribution, IPDF, ICDF, IStatistics, IRandomVariate {

    /** <code>{beta[[T]], q, r, P(1)}</code>, or {@code null}. */
    private static IExpr[] parts(IAST dist, EvalEngine engine) {
      Markov chain = dist.isAST2() ? Markov.of(dist.arg1()) : null;
      boolean[] target = chain == null ? null : targets(dist.arg2(), chain.n);
      if (target == null) {
        return null;
      }
      int n = chain.n;
      IExpr beta = LinearAlgebraUtil.dotTogether(engine, chain.alpha, chain.matrix);
      if (!beta.isList()) {
        return null;
      }
      boolean[] visited = visited(chain, (IAST) beta, target);
      if (visited == null) {
        return null;
      }
      boolean[] notTarget = new boolean[n];
      boolean[] notVisited = new boolean[n];
      for (int i = 0; i < n; i++) {
        notTarget[i] = !target[i];
        notVisited[i] = !visited[i];
      }
      int[] inside = complement(n, notTarget);
      int[] outside = complement(n, notVisited);
      IExpr first = engine.evaluate(F.Total(part((IAST) beta, inside)));
      return new IExpr[] {part((IAST) beta, outside), chain.submatrix(outside, outside),
          chain.rowSums(outside, inside), first};
    }

    /**
     * The states which the chain can be in before it reaches a target.
     *
     * @return <code>null</code> if from one of them no target can be reached: the passage time is
     *         infinite with a positive probability
     */
    private static boolean[] visited(Markov chain, IAST beta, boolean[] target) {
      int n = chain.n;
      boolean[] reaches = target.clone();
      boolean[] visited = new boolean[n];
      for (int i = 0; i < n; i++) {
        visited[i] = !target[i] && !beta.get(i + 1).isZero();
      }
      for (int round = 0; round < n; round++) {
        for (int i = 0; i < n; i++) {
          for (int j = 0; j < n; j++) {
            if (!chain.entry(i, j).isZero()) {
              reaches[i] |= reaches[j];
              visited[j] |= visited[i] && !target[j];
            }
          }
        }
      }
      for (int i = 0; i < n; i++) {
        if (visited[i] && !reaches[i]) {
          return null;
        }
      }
      return visited;
    }

    /** The states of <code>f</code>, a state or a list of states. */
    private static boolean[] targets(IExpr f, int n) {
      IAST list = f.isList() ? (IAST) f : F.list(f);
      if (list.argSize() == 0) {
        return null;
      }
      boolean[] target = new boolean[n];
      for (IExpr state : list) {
        int i = state.toIntDefault();
        if (i < 1 || i > n) {
          return null;
        }
        target[i - 1] = true;
      }
      return target;
    }

    @Override
    public int getSupportLowerBound(IExpr dist) {
      return 1;
    }

    /** <code>beta[[T]].q^steps</code>. */
    private static IExpr power(IExpr[] parts, int steps, EvalEngine engine) {
      IExpr vector = parts[0];
      for (int i = 0; i < steps && vector.argSize() > 0; i++) {
        vector = LinearAlgebraUtil.dotTogether(engine, vector, parts[1]);
        engine.checkTimeLimit();
      }
      return vector;
    }

    @Override
    public @AllowNIL IExpr pdf(IAST dist, IExpr x, EvalEngine engine) {
      if (x.isList()) {
        return ((IAST) x).map(v -> pdf(dist, v, engine).orElse(F.PDF(dist, v)));
      }
      IExpr[] parts = x.isPresent() ? parts(dist, engine) : null;
      if (parts == null) {
        return F.NIL;
      }
      if (!x.isNumber()) {
        return x.isNumericFunction() ? F.NIL : geometricDensity(parts, x, engine);
      }
      int k = x.isNumIntValue() ? x.toIntDefault(0) : 0;
      if (k < 1) {
        return F.C0;
      }
      if (k > MAX_STEPS) {
        return F.NIL;
      }
      IExpr probability = parts[3];
      if (k > 1) {
        IExpr vector = power(parts, k - 2, engine);
        probability = vector.argSize() == 0 ? F.C0 : LinearAlgebraUtil.dotTogether(engine,
            vector, parts[2]);
      }
      return ClosedFormDistributions.numeric(probability, x, engine);
    }

    /** <code>{beta, q, r}</code> as numbers if there is only one state before a target. */
    private static IExpr[] single(IExpr[] parts) {
      if (parts[0].argSize() != 1) {
        return null;
      }
      IExpr q = parts[1].first().first();
      return q.isZero() ? null : new IExpr[] {parts[0].first(), q, parts[2].first()};
    }

    /**
     * The probability <code>beta*r*q^(k-2)</code> of a symbolic time <code>k</code> with one state
     * before a target, or {@link F#NIL}.
     */
    private static @AllowNIL IExpr geometricDensity(IExpr[] parts, IExpr k, EvalEngine engine) {
      IExpr[] s = single(parts);
      if (s == null) {
        return F.NIL;
      }
      IExpr coefficient = engine.evaluate(F.Divide(F.Times(s[0], s[2]), F.Sqr(s[1])));
      IExpr value = engine.evaluate(F.Times(coefficient, F.Power(s[1], k)));
      // whether the formula holds at the time 1 as well
      boolean fromOne = engine
          .evaluate(F.Subtract(F.Times(coefficient, s[1]), parts[3])).isZero();
      return fromOne ? F.Piecewise(F.list(F.list(value, F.Greater(k, F.C0))), F.C0)
          : F.Piecewise(F.list(F.list(parts[3], F.Equal(k, F.C1)),
              F.list(value, F.Greater(k, F.C1))), F.C0);
    }

    /** <code>1 - beta*q^(Floor(k)-1)</code>, or {@link F#NIL}. */
    private static @AllowNIL IExpr geometricDistribution(IExpr[] parts, IExpr k,
        EvalEngine engine) {
      IExpr[] s = single(parts);
      if (s == null) {
        return F.NIL;
      }
      IExpr coefficient = engine.evaluate(F.Divide(s[0], s[1]));
      IExpr floor = F.Floor(k);
      // at Floor(k) == 0 the formula gives 0 if beta == q
      return F.Piecewise(
          F.list(F.list(F.Subtract(F.C1, F.Times(coefficient, F.Power(s[1], floor))),
              F.GreaterEqual(floor, coefficient.isOne() ? F.C0 : F.C1))),
          F.C0);
    }

    @Override
    public @AllowNIL IExpr cdf(IAST dist, IExpr x, EvalEngine engine) {
      IExpr[] parts = x.isPresent() ? parts(dist, engine) : null;
      if (parts == null) {
        return F.NIL;
      }
      if (!x.isReal()) {
        return x.isNumericFunction() ? F.NIL : geometricDistribution(parts, x, engine);
      }
      int k = engine.evaluate(F.Floor(x)).toIntDefault(Integer.MIN_VALUE);
      if (k < 1) {
        return k == Integer.MIN_VALUE ? F.NIL : F.C0;
      }
      if (k > MAX_STEPS) {
        return F.NIL;
      }
      return ClosedFormDistributions.numeric(
          engine.evaluate(F.Subtract(F.C1, F.Total(power(parts, k - 1, engine)))), x, engine);
    }

    @Override
    public @AllowNIL IExpr inverseCDF(IAST dist, IExpr q, EvalEngine engine) {
      return F.NIL;
    }

    /** <code>{beta[[T]].N.1, beta[[T]].N.N.1}</code>, or {@code null}. */
    private static IExpr[] passageMoments(IAST dist, EvalEngine engine) {
      IExpr[] parts = parts(dist, engine);
      if (parts == null) {
        return null;
      }
      if (parts[0].argSize() == 0) {
        return new IExpr[] {F.C0, F.C0};
      }
      IExpr fundamental = fundamentalMatrix((IAST) parts[1], engine);
      if (fundamental.isNIL()) {
        return null;
      }
      IAST ones = ones(parts[0].argSize());
      IExpr times = LinearAlgebraUtil.dotTogether(engine, parts[0], fundamental);
      return new IExpr[] {LinearAlgebraUtil.dotTogether(engine, times, ones),
          LinearAlgebraUtil.dotTogether(engine, times, fundamental, ones)};
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      IExpr[] m = passageMoments(dist, engine);
      return m == null ? F.NIL : engine.evaluate(F.Plus(F.C1, m[0]));
    }

    /** The variance <code>beta.(2*N^2 - N).1 - (beta.N.1)^2</code> of the steps after the first. */
    @Override
    public @AllowNIL IExpr variance(IAST dist) {
      EvalEngine engine = EvalEngine.get();
      IExpr[] m = passageMoments(dist, engine);
      return m == null ? F.NIL
          : engine.evaluate(F.Plus(F.Times(F.C2, m[1]), F.Negate(m[0]), F.Negate(F.Sqr(m[0]))));
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr skewness(IAST dist) {
      return F.NIL;
    }

    /** The chain is run until it enters a target state. */
    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      // parts() rejects a target which is not reached with certainty
      if (parts(dist, EvalEngine.get()) == null) {
        return F.NIL;
      }
      Markov chain = Markov.of(dist.arg1());
      boolean[] target = targets(dist.arg2(), chain.n);
      double[] alpha = new double[chain.n];
      double[][] m = new double[chain.n][chain.n];
      for (int i = 0; i < chain.n; i++) {
        alpha[i] = chain.alpha.get(i + 1).evalfNaN();
        for (int j = 0; j < chain.n; j++) {
          m[i][j] = chain.entry(i, j).evalfNaN();
        }
      }
      EvalEngine engine = EvalEngine.get();
      IASTAppendable samples = F.ListAlloc(size);
      for (int s = 0; s < size; s++) {
        int state = draw(alpha, random);
        int steps = 0;
        do {
          state = draw(m[state - 1], random);
          steps++;
          if ((steps & 0xFFF) == 0) {
            engine.checkTimeLimit();
          }
        } while (!target[state - 1]);
        samples.append(F.ZZ(steps));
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
      // Quantile is missing
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** <code>DiscreteMarkovProcess(i0, m)[t]</code> is the slice at the time <code>t</code>. */
  private static final class DiscreteMarkov extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head().isAST(S.DiscreteMarkovProcess, 3) && ast.isAST1()
          && ast.arg1().toIntDefault(-1) >= 0) {
        return F.binaryAST2(S.SliceDistribution, ast.head(), ast.arg1());
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  // ---------------------------------------------------------------- geometric Brownian motion

  /**
   * <code>GeometricBrownianMotionProcess(mu, sigma, x0)</code>: the process
   * <code>x0*E^((mu-sigma^2/2)*t + sigma*W(t))</code>; its slice at <code>t</code> is
   * <code>LogNormalDistribution(Log(x0) + (mu-sigma^2/2)*t, sigma*Sqrt(t))</code>.
   */
  private static final class GeometricBrownianMotion extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0() && ast.head() == S.GeometricBrownianMotionProcess) {
        // the standard process, drift 0, volatility 1 and start value 1
        return F.ternaryAST3(S.GeometricBrownianMotionProcess, F.C0, F.C1, F.C1);
      }
      if (ast.head().isAST(S.GeometricBrownianMotionProcess, 4) && ast.isAST1()) {
        IAST process = (IAST) ast.head();
        IExpr t = ast.arg1();
        IExpr mu = process.arg1();
        IExpr sigma = process.arg2();
        IExpr x0 = process.arg3();
        return F.LogNormalDistribution(
            F.Plus(F.Log(x0), F.Times(F.Subtract(mu, F.Times(F.C1D2, F.Sqr(sigma))), t)),
            F.Times(sigma, F.Sqrt(t)));
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  // ---------------------------------------------------------------- random graphs

  /**
   * <code>GraphPropertyDistribution(expr, g \[Distributed] gdist)</code>: the distribution of a
   * property of random graphs. The edge count, the vertex count and the degree of a vertex of
   * <code>BernoulliGraphDistribution(n, p)</code> and <code>UniformGraphDistribution(n, m)</code>
   * are binomial, constant and hypergeometric; other properties are sampled from
   * <code>RandomGraph(gdist)</code>.
   */
  private static final class GraphProperty extends AbstractEvaluator
      implements IDiscreteDistribution, IRandomVariate {

    /** <code>{expr, g, gdist}</code>, or {@code null}. */
    private static IExpr[] parts(IAST ast, EvalEngine engine) {
      if (ast.isAST2() && ast.arg2().isAST(S.Distributed, 3) && ast.arg2().first().isSymbol()) {
        return new IExpr[] {ast.arg1(), ast.arg2().first(),
            engine.evaluate(ast.arg2().second())};
      }
      return null;
    }

    /** Whether a number is one of the vertices <code>1, ..., n</code>; a symbol may be one. */
    private static boolean isVertex(IExpr vertex, IExpr n) {
      if (!vertex.isNumber()) {
        return true;
      }
      return vertex.isInteger() && vertex.isPositive()
          && (!n.isInteger() || ((IInteger) vertex).compareTo((IInteger) n) <= 0);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr[] parts = parts(ast, engine);
      if (parts == null) {
        return F.NIL;
      }
      IExpr property = parts[0];
      IExpr g = parts[1];
      IExpr graphs = parts[2];
      if (!(graphs.isAST(S.BernoulliGraphDistribution, 3)
          || graphs.isAST(S.UniformGraphDistribution, 3)) || !property.isAST()
          || !property.first().equals(g)) {
        return F.NIL;
      }
      IExpr n = graphs.first();
      boolean bernoulli = graphs.isAST(S.BernoulliGraphDistribution);
      IExpr pairs = F.Times(F.C1D2, n, F.Plus(n, F.CN1));
      if (property.isAST(S.VertexCount, 2)) {
        return F.DiscreteUniformDistribution(F.list(n, n));
      }
      if (property.isAST(S.EdgeCount, 2)) {
        return bernoulli ? F.BinomialDistribution(pairs, graphs.second())
            : F.DiscreteUniformDistribution(F.list(graphs.second(), graphs.second()));
      }
      if (property.isAST(S.VertexDegree, 3) && isVertex(property.second(), n)) {
        return bernoulli ? F.BinomialDistribution(F.Plus(n, F.CN1), graphs.second())
            : F.ternaryAST3(S.HypergeometricDistribution, graphs.second(), F.Plus(n, F.CN1),
                pairs);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr randomVariate(Random random, IAST dist, int size) {
      EvalEngine engine = EvalEngine.get();
      IExpr[] parts = parts(dist, engine);
      if (parts == null) {
        return F.NIL;
      }
      IASTAppendable samples = F.ListAlloc(size);
      for (int s = 0; s < size; s++) {
        IExpr graph = engine.evaluate(F.unaryAST1(S.RandomGraph, parts[2]));
        IExpr value = engine.evaluate(F.subst(parts[0], parts[1], graph));
        if (!value.isNumber()) {
          return F.NIL;
        }
        samples.append(value);
        engine.checkTimeLimit();
      }
      return samples;
    }

    @Override
    public @AllowNIL IExpr mean(IAST dist) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr median(IAST dist) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.HOLDALL);
    }
  }

  private static class Initializer {
    private static void init() {
      S.DiscreteMarkovProcess.setEvaluator(new DiscreteMarkov());
      S.GeometricBrownianMotionProcess.setEvaluator(new GeometricBrownianMotion());
      S.SliceDistribution.setEvaluator(new Slice());
      S.StationaryDistribution.setEvaluator(new Stationary());
      S.FirstPassageTimeDistribution.setEvaluator(new FirstPassage());
      S.GraphPropertyDistribution.setEvaluator(new GraphProperty());
    }
  }

  public static void initialize() {
    Initializer.init();
  }
}
