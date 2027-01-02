package org.matheclipse.core.builtin;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.ControlSystems.Block;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.linalg.DiscreteRiccatiSolver;
import org.matheclipse.core.numerics.linalg.PolePlacement;

/**
 * The design of controllers and estimators for state-space models: the gains of a state feedback by
 * pole placement ({@link S#StateFeedbackGains}) and as the minimum of a quadratic cost
 * ({@link S#LQRegulatorGains}), the gains of an estimator of the states ({@link S#EstimatorGains}),
 * the estimator for noisy measurements ({@link S#KalmanEstimator}), and the controllers which are
 * assembled from them ({@link S#EstimatorRegulator}, {@link S#LQGRegulator}).
 *
 * <p>
 * The feedback is negative: the gains <code>k</code> stand for the control law <code>u = -k.x</code>,
 * and near the operating point <code>x0, u0</code> of a nonlinear model for
 * <code>u = u0 - k.(x - x0)</code>.
 */
final class ControlDesign {

  static void initialize() {
    S.SystemsModelOrder.setEvaluator(new SystemsModelOrder());
    S.SystemsModelDimensions.setEvaluator(new SystemsModelDimensions());
    S.ControllableModelQ.setEvaluator(new ControllableModelQ(true));
    S.ObservableModelQ.setEvaluator(new ControllableModelQ(false));
    S.SystemsModelStateFeedbackConnect.setEvaluator(new StateFeedbackConnect());
    S.StateFeedbackGains.setEvaluator(new StateFeedbackGains(false));
    S.LQRegulatorGains.setEvaluator(new StateFeedbackGains(true));
    S.EstimatorGains.setEvaluator(new EstimatorGains());
    S.KalmanEstimator.setEvaluator(new KalmanEstimator());
    S.EstimatorRegulator.setEvaluator(new EstimatorRegulator(false));
    S.LQGRegulator.setEvaluator(new EstimatorRegulator(true));
    LQDesign.initialize();
    StateSpaceStructure.initialize();
  }

  /** The relative size of a singular value which is 0 except for rounding errors. */
  private static final double SEPARATION = 1.0e-10;

  private static final String AUTOMATIC = "Automatic";
  private static final String ACKERMANN = "Ackermann";
  private static final String KNVD = "KNVD";

  static final String FEEDBACK_INPUTS = "FeedbackInputs";
  static final String EXOGENOUS_INPUTS = "ExogenousInputs";
  static final String MEASURED_OUTPUTS = "MeasuredOutputs";
  private static final String TRACKED_OUTPUTS = "TrackedOutputs";
  private static final String TRACKED_SIGNAL = "TrackedSignal";
  static final String REGULATED_OUTPUTS = "RegulatedOutputs";
  static final String FEEDBACK_GAINS = "FeedbackGains";

  /** The reason why a design isn't possible. */
  static class Failure extends Exception {
    private static final long serialVersionUID = 1L;

    Failure(String message) {
      super(message, null, false, false);
    }
  }

  /** The equations of a descriptor model don't determine its states for given inputs. */
  private static final class UndeterminedStates extends Failure {
    private static final long serialVersionUID = 1L;

    UndeterminedStates() {
      super("the states of the model aren't determined by its inputs");
    }
  }

  /** The functions of this class: a {@link Failure} becomes a message. */
  abstract static class Design extends AbstractFunctionEvaluator {
    abstract @AllowNIL IExpr design(IAST ast, EvalEngine engine) throws Failure;

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      try {
        return design(ast, engine);
      } catch (Failure failure) {
        return Errors.printMessage(ast.topHead(), "error",
            F.List(F.stringx(failure.getMessage())), engine);
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  // ----------------------------------------------------------------------------- matrices

  static Block dot(EvalEngine engine, Block... factors) throws Failure {
    for (Block factor : factors) {
      if (factor.rows == 0 || factor.cols == 0) {
        Block product = factors[0];
        for (int i = 1; i < factors.length; i++) {
          product = product.times(factors[i], engine);
        }
        return product;
      }
    }
    IExpr[] lists = Arrays.stream(factors).map(Block::toList).toArray(IExpr[]::new);
    return block(LinearAlgebraUtil.dotTogether(engine, lists), "the product of the matrices");
  }

  static Block block(IExpr matrix, String name) throws Failure {
    Block result = Block.of(matrix);
    if (result == null) {
      throw new Failure(name + " isn't a matrix");
    }
    return result;
  }

  static Block block(RealMatrix m) {
    Block result = Block.zero(m.getRowDimension(), m.getColumnDimension());
    for (int i = 0; i < result.rows; i++) {
      for (int j = 0; j < result.cols; j++) {
        result.e[i][j] = F.num(m.getEntry(i, j));
      }
    }
    return result;
  }

  /**
   * A product of inexact matrices, where an element which is very small compared with the terms it
   * is the sum of becomes 0. The size of the other elements doesn't matter, because the states, the
   * inputs and the outputs can have units of their own.
   */
  static Block withoutRoundingErrors(Block product, double limit, Block... factors) {
    return isInexact(product) ? withoutRoundingErrors(product, limit, terms(factors)) : product;
  }

  /** The sizes of the terms of a product, <code>null</code> if they aren't machine numbers. */
  private static RealMatrix terms(Block... factors) {
    RealMatrix terms = null;
    for (Block factor : factors) {
      RealMatrix sizes = real(factor);
      if (sizes == null) {
        return null;
      }
      sizes = absolute(sizes);
      terms = terms == null ? sizes : terms.multiply(sizes);
    }
    return terms;
  }

  private static Block withoutRoundingErrors(Block product, double limit, RealMatrix terms) {
    RealMatrix numbers = terms == null ? null : real(product);
    if (numbers == null) {
      return product;
    }
    Block result = Block.zero(product.rows, product.cols);
    for (int i = 0; i < product.rows; i++) {
      for (int j = 0; j < product.cols; j++) {
        result.e[i][j] = Math.abs(numbers.getEntry(i, j)) > limit * terms.getEntry(i, j)
            ? product.e[i][j]
            : F.C0;
      }
    }
    return result;
  }

  static RealMatrix absolute(RealMatrix m) {
    RealMatrix result = m.copy();
    for (int i = 0; i < m.getRowDimension(); i++) {
      for (int j = 0; j < m.getColumnDimension(); j++) {
        result.setEntry(i, j, Math.abs(m.getEntry(i, j)));
      }
    }
    return result;
  }

  static Block minus(Block a, Block b, EvalEngine engine) {
    return a.plus(b.negate(engine), engine);
  }

  static Block row(Block... blocks) {
    Block result = blocks[0];
    for (int i = 1; i < blocks.length; i++) {
      result = Block.join(result, blocks[i], Block.zero(0, result.cols),
          Block.zero(0, blocks[i].cols));
    }
    return result;
  }

  static Block column(Block... blocks) {
    Block[] transposed = Arrays.stream(blocks).map(Block::transpose).toArray(Block[]::new);
    return row(transposed).transpose();
  }

  static Block diagonal(Block a, Block b) {
    return Block.join(a, Block.zero(a.rows, b.cols), Block.zero(b.rows, a.cols), b);
  }

  /** The matrix with simplified square roots of numbers. */
  private static Block tidy(Block m, EvalEngine engine) {
    return m.map(x -> x.isAtom() || !x.isNumericFunction(true) || !x.isFree(S.Root, true) ? x
        : engine.evaluate(F.Simplify(x)));
  }

  static Block together(Block m, EvalEngine engine) {
    return m.map(x -> engine.evaluate(F.Together(x)));
  }

  static boolean any(Predicate<IExpr> predicate, Block... blocks) {
    return Arrays.stream(blocks).anyMatch(b -> b != null && b.has(predicate));
  }

  static boolean isInexact(Block... blocks) {
    return any(IExpr::isInexactNumber, blocks);
  }

  static boolean isNumeric(Block... blocks) {
    return Arrays.stream(blocks).allMatch(b -> b == null || Arrays.stream(b.e)
        .allMatch(row -> Arrays.stream(row).allMatch(x -> x.isNumericFunction(true))));
  }

  /** The matrix of real machine numbers, <code>null</code> if it has other elements. */
  static RealMatrix real(Block m) {
    if (m.rows == 0 || m.cols == 0 || !isNumeric(m)) {
      return null;
    }
    RealMatrix result = m.toList().toRealMatrix();
    if (result == null) {
      return null;
    }
    double norm = result.getNorm1();
    return Double.isFinite(norm) ? result : null;
  }

  static boolean isSingular(Block m, EvalEngine engine) {
    if (isInexact(m)) {
      RealMatrix numbers = real(m);
      if (numbers != null) {
        return numbers.getNorm1() == 0.0 || PolePlacement.rank(numbers) < m.rows;
      }
    }
    return engine.evaluate(F.PossibleZeroQ(F.Det(m.toList()))).isTrue();
  }

  static Block inverse(Block m, String name, EvalEngine engine) throws Failure {
    if (isSingular(m, engine)) {
      throw new Failure(name + " is singular");
    }
    return block(engine.evaluate(F.Inverse(m.toList())), "the inverse of " + name);
  }

  /** A basis of the vectors <code>x</code> with <code>m.x == 0</code> as rows. */
  private static Block nullSpace(Block m, EvalEngine engine) throws Failure {
    IExpr result = engine.evaluate(F.NullSpace(m.toList()));
    return result.isEmptyList() ? Block.zero(0, m.cols) : block(result, "the null space");
  }

  static int[] all(int count) {
    return IntStream.rangeClosed(1, count).toArray();
  }

  static int[] without(int count, int[]... numbers) {
    return IntStream.rangeClosed(1, count).filter(
        i -> Arrays.stream(numbers).noneMatch(list -> Arrays.stream(list).anyMatch(k -> k == i)))
        .toArray();
  }

  static IAST list(int[] numbers) {
    return F.mapRange(0, numbers.length, i -> F.ZZ(numbers[i]));
  }

  /** A state-space model from its matrices; <code>e</code> may be <code>null</code>. */
  static IExpr model(Block a, Block b, Block c, Block d, Block e, IAST options) {
    final EvalEngine engine = EvalEngine.get();
    a = tidy(a, engine);
    b = tidy(b, engine);
    c = tidy(c, engine);
    d = tidy(d, engine);
    IASTAppendable matrices = F.ListAlloc(5);
    if (a.rows == 0) {
      matrices.appendArgs(F.List(F.CEmptyList, F.CEmptyList, F.CEmptyList, d.toList()));
    } else {
      matrices.appendArgs(F.List(a.toList(), b.toList(), c.toList(), d.toList()));
      if (e != null) {
        matrices.append(e.toList());
      }
    }
    IASTAppendable result = F.ast(S.StateSpaceModel);
    result.append(matrices);
    result.appendArgs(options);
    return result;
  }

  /** The model for which the gains are determined: without its outputs, which they don't use. */
  static IExpr designModel(Linear model, IAST options) {
    if (model.e != null) {
      return model(model.a, model.b, model.c, model.d, model.e, options);
    }
    final EvalEngine engine = EvalEngine.get();
    IASTAppendable result = F.ast(S.StateSpaceModel);
    result.append(
        F.List(tidy(model.a, engine).toList(), tidy(model.b, engine).toList()));
    result.appendArgs(options);
    return result;
  }

  // ------------------------------------------------------------------------------- models

  /** The matrices of a linear model; <code>e</code> is <code>null</code> for the identity. */
  static final class Linear {
    final Block a;
    final Block b;
    final Block c;
    final Block d;
    final Block e;

    Linear(Block a, Block b, Block c, Block d, Block e) {
      this.a = a;
      this.b = b;
      this.c = c;
      this.d = d;
      this.e = e;
    }

    /** The matrices of a <code>StateSpaceModel</code>, <code>null</code> for another expression. */
    static Linear of(IExpr model) {
      IAST[] m = ControlSystems.matrices(model);
      if (m == null) {
        return null;
      }
      Block d = Block.of(m[3]);
      if (m[0].isEmptyList()) {
        return new Linear(Block.zero(0, 0), Block.zero(0, d.cols), Block.zero(d.rows, 0), d, null);
      }
      return new Linear(Block.of(m[0]), Block.of(m[1]), Block.of(m[2]), d,
          m[4] == null ? null : Block.of(m[4]));
    }

    int states() {
      return a.rows;
    }

    /** The model with the inverse of <code>e</code> multiplied into <code>a</code> and <code>b</code>. */
    Linear standard(EvalEngine engine) throws Failure {
      if (e == null) {
        return this;
      }
      Block inverse = inverse(e, "the descriptor matrix", engine);
      return new Linear(dot(engine, inverse, a), dot(engine, inverse, b), c, d, null);
    }
  }

  /**
   * The parts of a model <code>e.x' = a.x + b.u</code> with a singular matrix <code>e</code>: the slow
   * part <code>xs' = as.xs + bs.u</code>, whose states are <code>xs = ps.x</code>, and the fast part
   * <code>n.xf' = xf + bf.u</code> with a nilpotent matrix <code>n</code>.
   */
  static final class Parts {
    Block as;
    Block bs;
    Block ps;
    Block n;
    Block bf;
    /** The states are <code>x = t.{xs, xf}</code>. */
    Block t;
    /** A number for which <code>shift*e - a</code> is regular, <code>null</code> if not needed. */
    IExpr shift;

    static Parts of(Block a, Block b, Block e, EvalEngine engine) throws Failure {
      final int n = a.rows;
      Parts parts = new Parts();
      if (e == null || !isSingular(e, engine)) {
        parts.as = a;
        parts.bs = b;
        if (e != null) {
          Block inverse = inverse(e, "the descriptor matrix", engine);
          parts.as = dot(engine, inverse, a);
          parts.bs = dot(engine, inverse, b);
        }
        parts.ps = Block.identity(n);
        parts.n = Block.zero(0, 0);
        parts.bf = Block.zero(0, b.cols);
        parts.t = parts.ps;
        return parts;
      }
      // with r = Inverse(mu*e - a) both r.e and r.a = mu*r.e - 1 leave the same subspaces unchanged
      Block regular = null;
      IExpr mu = F.C0;
      double best = Double.POSITIVE_INFINITY;
      for (int k = 0; k <= 2 * n && (regular == null || best > 1); k++) {
        final IExpr factor = F.ZZ(k % 2 == 0 ? -k / 2 : (k + 1) / 2);
        Block pencil = minus(e.map(x -> engine.evaluate(F.Times(factor, x))), a, engine);
        if (!isSingular(pencil, engine)) {
          // for inexact numbers the pencil which is farthest from a singular one
          RealMatrix numbers = isInexact(pencil) ? real(pencil) : null;
          double condition = numbers == null ? 1 : PolePlacement.condition(numbers);
          if (condition < best) {
            best = condition;
            regular = pencil;
            mu = factor;
          }
        }
      }
      if (regular == null) {
        throw new UndeterminedStates();
      }
      Block r = inverse(regular, "the pencil of the model", engine);
      Block re = dot(engine, r, e);
      Block rb = dot(engine, r, b);
      // the vectors which a power of r.e maps to 0, and those which are images of each power
      Block fast;
      Block slow;
      RealMatrix numbers = isInexact(re) ? real(re) : null;
      if (numbers != null) {
        fast = rows(generalizedNullSpace(numbers), n);
        slow = rows(complement(generalizedNullSpace(numbers.transpose()), n), n);
      } else {
        Block power = re;
        for (int k = 1; k < n; k++) {
          power = dot(engine, power, re);
        }
        fast = nullSpace(power, engine);
        slow = nullSpace(nullSpace(power.transpose(), engine), engine);
      }
      if (fast.rows + slow.rows != n) {
        throw new Failure("the slow and the fast part of the model can't be separated");
      }
      Block t = column(slow, fast).transpose();
      Block inverse = inverse(t, "the transformation of the states", engine);
      int[] slowRows = all(slow.rows);
      int[] fastRows = without(n, slowRows);
      Block transformed = dot(engine, inverse, re, t);
      Block inputs = withoutRoundingErrors(dot(engine, inverse, rb), SEPARATION, inverse, r, b);
      final IExpr shift = mu;
      if (slow.rows > 0) {
        Block ms = transformed.rows(slowRows).columns(slowRows);
        Block es = inverse(ms, "the slow part", engine);
        parts.as = minus(Block.identity(slow.rows).map(x -> engine.evaluate(F.Times(shift, x))), es,
            engine);
        if (isInexact(es)) {
          RealMatrix terms =
              terms(es, inverse.rows(slowRows), r, e, t.columns(slowRows), es);
          for (int i = 0; terms != null && i < slow.rows; i++) {
            terms.addToEntry(i, i, Math.abs(shift.evalf()));
          }
          parts.as = withoutRoundingErrors(parts.as, SEPARATION, terms);
        }
        parts.bs = withoutRoundingErrors(dot(engine, es, inputs.rows(slowRows)), SEPARATION, es,
            inverse.rows(slowRows), r, b);
      } else {
        parts.as = Block.zero(0, 0);
        parts.bs = Block.zero(0, b.cols);
      }
      parts.ps = inverse.rows(slowRows);
      parts.t = t;
      parts.shift = mu;
      Block nf = transformed.rows(fastRows).columns(fastRows);
      Block m = inverse(minus(nf.map(x -> engine.evaluate(F.Times(shift, x))),
          Block.identity(fast.rows), engine), "the fast part", engine);
      Block fastRow = inverse.rows(fastRows);
      parts.n = withoutRoundingErrors(dot(engine, m, nf), SEPARATION, m, fastRow, r, e,
          t.columns(fastRows));
      parts.bf = withoutRoundingErrors(dot(engine, m, inputs.rows(fastRows)), SEPARATION, m, fastRow,
          r, b);
      return parts;
    }

    /**
     * An orthonormal basis of the vectors which a power of <code>m</code> maps to 0,
     * <code>null</code> if there are none. It grows by the vectors which <code>m</code> maps into it,
     * because the small numbers of a power can't be told from its rounding errors.
     */
    private static RealMatrix generalizedNullSpace(RealMatrix m) {
      final int n = m.getRowDimension();
      final double limit = SEPARATION * new SingularValueDecomposition(m).getNorm();
      RealMatrix basis = null;
      int size = 0;
      while (size < n) {
        SingularValueDecomposition svd = new SingularValueDecomposition(
            basis == null ? m : complementProjector(basis).multiply(m));
        int rank = (int) Arrays.stream(svd.getSingularValues()).filter(x -> x > limit).count();
        if (n - rank <= size) {
          break;
        }
        size = n - rank;
        basis = svd.getV().getSubMatrix(0, n - 1, rank, n - 1);
      }
      return basis;
    }

    /** An orthonormal basis of the vectors orthogonal to the columns of an orthonormal one. */
    private static RealMatrix complement(RealMatrix basis, int n) {
      if (basis == null) {
        return MatrixUtils.createRealIdentityMatrix(n);
      }
      final int size = n - basis.getColumnDimension();
      return size == 0 ? null
          : new SingularValueDecomposition(complementProjector(basis)).getU().getSubMatrix(0, n - 1,
              0, size - 1);
    }

    private static RealMatrix complementProjector(RealMatrix basis) {
      return MatrixUtils.createRealIdentityMatrix(basis.getRowDimension())
          .subtract(basis.multiplyTransposed(basis));
    }

    private static Block rows(RealMatrix basis, int n) {
      return basis == null ? Block.zero(0, n) : block(basis.transpose());
    }
  }

  /**
   * A model with the roles of its inputs and outputs, from the model alone, a list
   * <code>{model, numbers...}</code> or an association with the keys <code>"InputModel",
   * "FeedbackInputs", "ExogenousInputs", "MeasuredOutputs", "TrackedOutputs", "TrackedSignal"</code>.
   */
  static final class Plant {
    IExpr model;
    /** The model, or its linear approximation at the operating point. */
    Linear linear;
    IAST options;
    boolean isDiscrete;
    int[] feedback;
    int[] exogenous;
    int[] measured;
    int[] tracked;
    int[] regulated;
    IExpr signal = S.Automatic;

    /** @param keys the roles of the elements of a list after the model */
    static Plant of(IExpr specification, EvalEngine engine, String... keys) throws Failure {
      Plant plant = new Plant();
      Map<String, IExpr> roles = new LinkedHashMap<>();
      plant.model = specification;
      if (specification.isAssociation()) {
        IAssociation association = (IAssociation) specification;
        plant.model = association.getValue(F.stringx("InputModel"), () -> F.NIL);
        if (plant.model.isNIL()) {
          throw new Failure("the specification has no value for \"InputModel\"");
        }
        for (String key : new String[] {FEEDBACK_INPUTS, EXOGENOUS_INPUTS, MEASURED_OUTPUTS,
            TRACKED_OUTPUTS, TRACKED_SIGNAL, REGULATED_OUTPUTS}) {
          IExpr value = association.getValue(F.stringx(key), () -> F.NIL);
          if (value.isPresent()) {
            roles.put(key, value);
          }
        }
      } else if (specification.isList() && specification.argSize() > 0) {
        plant.model = specification.first();
        for (int i = 2; i <= specification.argSize(); i++) {
          if (i - 2 >= keys.length) {
            throw new Failure("the specification " + specification + " has too many elements");
          }
          roles.put(keys[i - 2], ((IAST) specification).get(i));
        }
      }
      plant.linear = linear(plant.model, engine);
      if (plant.linear == null) {
        throw new Failure("not a state-space model: " + plant.model);
      }
      if (any(x -> x.isAST(S.SystemsModelDelay), plant.linear.a, plant.linear.b, plant.linear.c,
          plant.linear.d)) {
        throw new Failure("models with delays aren't supported");
      }
      IExpr period = plant.model.isAST() ? ControlSystems.samplingPeriodOf((IAST) plant.model)
          : S.None;
      plant.isDiscrete = !period.equals(S.None);
      plant.options =
          plant.isDiscrete ? F.List(F.Rule(S.SamplingPeriod, period)) : F.CEmptyList;
      int inputs = plant.linear.d.cols;
      int outputs = plant.linear.d.rows;
      plant.feedback = numbers(roles.getOrDefault(FEEDBACK_INPUTS, S.All), inputs, "input");
      plant.exogenous = numbers(roles.getOrDefault(EXOGENOUS_INPUTS, S.None), inputs, "input");
      plant.measured = numbers(roles.getOrDefault(MEASURED_OUTPUTS, S.All), outputs, "output");
      plant.tracked = numbers(roles.getOrDefault(TRACKED_OUTPUTS, S.None), outputs, "output");
      plant.regulated =
          numbers(roles.getOrDefault(REGULATED_OUTPUTS, S.All), outputs, "output");
      plant.signal = roles.getOrDefault(TRACKED_SIGNAL, S.Automatic);
      return plant;
    }

    /** The matrices of a model or of its linear approximation. */
    private static Linear linear(IExpr model, EvalEngine engine) {
      if (NonlinearStateSpace.isModel(model)) {
        return Linear.of(engine.evaluate(F.unaryAST1(S.StateSpaceModel, model)));
      }
      if (model.isAST(S.SystemModel)) {
        return Linear.of(engine.evaluate(F.unaryAST1(S.SystemModelLinearize, model)));
      }
      return Linear.of(model);
    }

    static int[] numbers(IExpr specification, int count, String name) throws Failure {
      if (specification.equals(S.All)) {
        return all(count);
      }
      if (specification.equals(S.None)) {
        return new int[0];
      }
      IAST list = specification.makeList();
      int[] result = new int[list.argSize()];
      for (int i = 0; i < result.length; i++) {
        int number = list.get(i + 1).toIntDefault();
        if (number < 1 || number > count
            || Arrays.stream(result, 0, i).anyMatch(k -> k == number)) {
          throw new Failure("not the number of an " + name + " of the model: " + list.get(i + 1));
        }
        result[i] = number;
      }
      return result;
    }

    boolean isNonlinear() {
      return NonlinearStateSpace.isModel(model);
    }

    boolean isTracking() {
      return tracked.length > 0;
    }

    /**
     * The coefficients <code>c0, ..., c(m-1)</code> of the dynamics
     * <code>r^(m) + c(m-1)*r^(m-1) + ... + c0*r == 0</code> of a tracked signal, with
     * <code>r(t+k)</code> in place of the derivatives for a discrete-time model.
     */
    private IExpr[] dynamics(EvalEngine engine) throws Failure {
      if (signal.equals(S.Automatic)) {
        return new IExpr[] {isDiscrete ? F.CN1 : F.C0};
      }
      ISymbol r = F.Dummy("r");
      ISymbol t = F.Dummy("t");
      IExpr expr = engine.evaluate(F.binaryAST2(signal, r, t));
      IASTAppendable coefficients = F.ListAlloc();
      final int limit = 20;
      int order = -1;
      for (int k = 0; k <= limit; k++) {
        IExpr term = engine.evaluate(isDiscrete ? F.unaryAST1(r, F.Plus(t, F.ZZ(k)))
            : k == 0 ? F.unaryAST1(r, t)
                : F.unaryAST1(F.unaryAST1(F.Derivative(F.ZZ(k)), r), t));
        IExpr coefficient = engine.evaluate(F.Coefficient(expr, term));
        coefficients.append(coefficient);
        expr = engine.evaluate(F.Expand(F.Subtract(expr, F.Times(coefficient, term))));
        if (!coefficient.isZero()) {
          order = k;
        }
      }
      if (order < 1 || !expr.isZero() || !coefficients.isFree(t) || !coefficients.isFree(r)) {
        throw new Failure("not the linear dynamics of a signal: " + signal);
      }
      IExpr[] result = new IExpr[order];
      for (int k = 0; k < order; k++) {
        result[k] = engine
            .evaluate(F.Divide(coefficients.get(k + 1), coefficients.get(order + 1)));
      }
      return result;
    }

    /**
     * The model of the tracking errors: each tracked output has states
     * <code>z1' = z2, ..., zm' = -c0*z1 - ... - c(m-1)*zm + r - y</code> with the dynamics of the
     * signal <code>r</code>, so the error <code>r - y</code> vanishes in a stable closed loop.
     *
     * @return the matrices <code>a</code> of these states and <code>b</code> of the errors
     */
    Block[] errors(EvalEngine engine) throws Failure {
      if (!isTracking()) {
        return new Block[] {Block.zero(0, 0), Block.zero(0, 0)};
      }
      IExpr[] c = dynamics(engine);
      final int m = c.length;
      final int q = tracked.length;
      Block a = Block.zero(m * q, m * q);
      Block b = Block.zero(m * q, q);
      for (int i = 0; i < q; i++) {
        for (int k = 0; k < m; k++) {
          if (k < m - 1) {
            a.e[i * m + k][i * m + k + 1] = F.C1;
          }
          a.e[i * m + m - 1][i * m + k] = engine.evaluate(F.Negate(c[k]));
        }
        b.e[i * m + m - 1][i] = F.C1;
      }
      return new Block[] {a, b};
    }

    /**
     * The model from the feedback inputs to the states and tracking errors, for which the feedback
     * gains are designed.
     */
    Linear designModel(EvalEngine engine) throws Failure {
      Block b = linear.b.columns(feedback);
      if (!isTracking()) {
        return new Linear(linear.a, b, linear.c, linear.d.columns(feedback), linear.e);
      }
      Block[] errors = errors(engine);
      Block c = linear.c.rows(tracked);
      Block d = linear.d.rows(tracked).columns(feedback);
      Block input = errors[1].negate(engine);
      int n = linear.states();
      int m = errors[0].rows;
      return new Linear(
          Block.join(linear.a, Block.zero(n, m), dot(engine, input, c), errors[0]),
          column(b, dot(engine, input, d)), diagonal(linear.c, Block.identity(m)),
          column(linear.d.columns(feedback), Block.zero(m, feedback.length)),
          linear.e == null ? null : diagonal(linear.e, Block.identity(m)));
    }

    /** The values which don't depend on the design. */
    void putProperties(Map<String, Property> properties, EvalEngine engine) {
      properties.put("ExogenousInputs", () -> list(exogenous));
      properties.put(FEEDBACK_INPUTS, () -> list(feedback));
      properties.put("InputCount", () -> F.ZZ(linear.d.cols));
      properties.put("InputModel", () -> model);
      properties.put("MeasuredOutputs", () -> list(measured));
      properties.put("OpenLoopPoles", () -> poles(linear, engine));
      properties.put("OutputCount", () -> F.ZZ(linear.d.rows));
      properties.put("SamplingPeriod", () -> isDiscrete ? options.arg1().second() : S.None);
      properties.put("StateCount", () -> F.ZZ(linear.states()));
      properties.put(TRACKED_OUTPUTS, () -> list(tracked));
      properties.put(TRACKED_SIGNAL, () -> signal);
    }
  }

  static IExpr poles(Linear model, EvalEngine engine) throws Failure {
    Block a = Parts.of(model.a, model.b, model.e, engine).as;
    return a.rows == 0 ? F.CEmptyList : engine.evaluate(F.Eigenvalues(a.toList()));
  }

  // --------------------------------------------------------------------------- properties

  /** A value which is computed when it is asked for. */
  @FunctionalInterface
  interface Property {
    IExpr value() throws Failure;
  }

  /**
   * The value for the arguments of a function after its first ones: nothing for the default property,
   * the name of a property, a list of names or <code>"Data"</code> for the object with all of them.
   */
  static IExpr property(IExpr name, Map<String, Property> properties) throws Failure {
    if (name.isList()) {
      IASTAppendable result = F.ListAlloc(name.argSize());
      for (IExpr element : (IAST) name) {
        result.append(property(element, properties));
      }
      return result;
    }
    if (name.isString("Properties")) {
      return F.mapRange(0, properties.size(),
          i -> F.stringx(properties.keySet().toArray(String[]::new)[i]));
    }
    if (name.isString("Data")) {
      IASTAppendable rules = F.ListAlloc(properties.size());
      for (Map.Entry<String, Property> entry : properties.entrySet()) {
        rules.append(F.Rule(F.stringx(entry.getKey()), entry.getValue().value()));
      }
      return F.unaryAST1(S.SystemsModelControllerData, F.assoc(rules));
    }
    Property property = name.isString() ? properties.get(name.toString()) : null;
    if (property == null) {
      throw new Failure("not a property: " + name);
    }
    return property.value();
  }

  /** The value of the option <code>Method</code> among the arguments from <code>from</code> on. */
  static String method(IAST ast, int from, String... names) throws Failure {
    for (int i = from; i < ast.size(); i++) {
      IExpr option = ast.get(i);
      if (option.isRuleAST() && option.first().equals(S.Method)) {
        String name = option.second().toString();
        if (!name.equals(AUTOMATIC) && !Arrays.asList(names).contains(name)) {
          throw new Failure("not a method of " + ast.topHead() + ": " + name);
        }
        return name;
      }
    }
    return AUTOMATIC;
  }

  /** The number of arguments before the options. */
  static int positional(IAST ast) {
    int count = ast.argSize();
    while (count > 0 && ast.get(count).isRuleAST()) {
      count--;
    }
    return count;
  }

  // ----------------------------------------------------------------------- pole placement

  /**
   * The gains <code>k</code> for which <code>a - b.k</code> has the eigenvalues <code>poles</code>.
   */
  private static Block placePoles(Block a, Block b, IAST poles, String method, EvalEngine engine)
      throws Failure {
    final int n = a.rows;
    if (poles.argSize() != n) {
      throw new Failure(
          "the number of given poles is " + poles.argSize() + ", but the model has " + n);
    }
    Block p = Block.zero(1, n);
    for (int i = 0; i < n; i++) {
      p.e[0][i] = poles.get(i + 1);
    }
    if (b.cols == 0) {
      throw new Failure("the model has no feedback inputs");
    }
    if (method.equals(AUTOMATIC) && b.cols > n) {
      Block k = moreInputsThanStates(a, b, p, engine);
      if (k != null) {
        return k;
      }
    }
    boolean isMachine = isNumeric(a, b, p)
        && !any(x -> x.isInexactNumber() && !x.isMachineNumber(), a, b, p);
    if (isMachine && (method.equals(KNVD) || method.equals(AUTOMATIC) && isInexact(a, b, p))) {
      Block k = robustGains(a, b, p);
      if (k != null) {
        return k;
      }
    }
    if (method.equals(KNVD)) {
      throw new Failure("the method \"KNVD\" can't place these poles");
    }
    Block k = singleInputGains(a, b, p, engine);
    if (k == null && b.cols >= n) {
      k = moreInputsThanStates(a, b, p, engine);
    }
    if (k == null && isMachine) {
      k = robustGains(a, b, p);
    }
    if (k == null) {
      throw new Failure("the poles can't be placed: the model isn't controllable");
    }
    return k;
  }

  /** The solution of <code>b.k == a - m</code>, where <code>m</code> has the poles. */
  private static Block moreInputsThanStates(Block a, Block b, Block p, EvalEngine engine) {
    final int n = a.rows;
    Block m = Block.zero(n, n);
    int[] order = conjugatePairs(p);
    for (int i = 0; i < n; i++) {
      IExpr pole = p.e[0][order == null ? i : order[i]];
      m.e[i][i] = pole;
      if (order != null && pole.evalfc().getImaginary() != 0.0) {
        IExpr re = engine.evaluate(F.Re(pole));
        IExpr im = engine.evaluate(F.Im(pole));
        m.e[i][i] = re;
        m.e[i + 1][i + 1] = re;
        m.e[i][i + 1] = im;
        m.e[i + 1][i] = engine.evaluate(F.Negate(im));
        i++;
      }
    }
    if (engine.evaluate(F.MatrixRank(b.toList())).toIntDefault() != n) {
      return null;
    }
    Block k = Block
        .of(engine.evaluate(F.LinearSolve(b.toList(), minus(a, m, engine).toList())));
    return k == null ? null : together(k, engine);
  }

  /**
   * The order of numeric poles in which a complex one stands before its conjugate.
   *
   * @return <code>null</code> if there are other complex poles, or if they aren't numbers
   */
  private static int[] conjugatePairs(Block p) {
    if (!isNumeric(p)) {
      return null;
    }
    final int n = p.cols;
    Complex[] values = new Complex[n];
    for (int i = 0; i < n; i++) {
      values[i] = p.e[0][i].evalfc();
      if (values[i] == null || !Double.isFinite(values[i].norm())) {
        return null;
      }
    }
    int[] order = new int[n];
    boolean[] isUsed = new boolean[n];
    int count = 0;
    for (int i = 0; i < n; i++) {
      if (isUsed[i]) {
        continue;
      }
      isUsed[i] = true;
      order[count++] = i;
      if (values[i].getImaginary() != 0.0) {
        int partner = -1;
        for (int j = i + 1; j < n && partner < 0; j++) {
          if (!isUsed[j] && values[j].subtract(values[i].conjugate())
              .norm() <= 1.0e-10 * values[i].norm()) {
            partner = j;
          }
        }
        if (partner < 0) {
          return null;
        }
        isUsed[partner] = true;
        order[count++] = partner;
      }
    }
    return order;
  }

  /** The gains with all the inputs in machine precision, <code>null</code> if there are none. */
  private static Block robustGains(Block a, Block b, Block p) {
    RealMatrix ra = real(a);
    RealMatrix rb = real(b);
    int[] order = conjugatePairs(p);
    if (ra == null || rb == null || order == null) {
      return null;
    }
    Complex[] poles = new Complex[p.cols];
    for (int i = 0; i < poles.length; i++) {
      poles[i] = p.e[0][order[i]].evalfc();
      if (poles[i].getImaginary() != 0.0) {
        // the partner follows
        poles[i + 1] = poles[i].conjugate();
        i++;
      }
    }
    double[][] gains = PolePlacement.gains(ra, rb, poles);
    if (gains == null) {
      return null;
    }
    Block result = Block.zero(b.cols, a.rows);
    for (int i = 0; i < result.rows; i++) {
      for (int j = 0; j < result.cols; j++) {
        if (!Double.isFinite(gains[i][j])) {
          return null;
        }
        result.e[i][j] = F.num(gains[i][j]);
      }
    }
    return result;
  }

  /**
   * The gains by the formula of Ackermann for one input: the last row of the inverse of the
   * controllability matrix times the characteristic polynomial with the given poles at
   * <code>a</code>. Of several inputs the one with the smallest condition number of this matrix is
   * used; if none of them controls all the states, a combination of them.
   */
  private static Block singleInputGains(Block a, Block b, Block p, EvalEngine engine)
      throws Failure {
    final int n = a.rows;
    Block direction = null;
    Block controllability = null;
    double best = Double.POSITIVE_INFINITY;
    int candidates = b.cols == 1 ? 1 : b.cols + 2 * n + 2;
    for (int j = 0; j < candidates; j++) {
      engine.checkTimeLimit();
      if (j == b.cols && direction != null) {
        break;
      }
      Block g = Block.zero(b.cols, 1);
      for (int i = 0; i < b.cols; i++) {
        g.e[i][0] = j < b.cols ? (i == j ? F.C1 : F.C0) : F.ZZ(j - b.cols + 1L).pow(i);
      }
      Block matrix = powers(a, dot(engine, b, g), engine);
      if (isSingular(matrix, engine)) {
        continue;
      }
      RealMatrix numbers = real(matrix);
      double condition = numbers == null ? Double.MAX_VALUE : PolePlacement.condition(numbers);
      if (direction == null || condition < best) {
        best = condition;
        direction = g;
        controllability = matrix;
      }
      if (j >= b.cols) {
        break;
      }
    }
    if (direction == null) {
      return null;
    }
    Block last = Block.zero(n, 1);
    last.e[n - 1][0] = F.C1;
    Block row = block(engine.evaluate(
        F.LinearSolve(controllability.transpose().toList(), last.toList())), "the solution")
            .transpose();
    IExpr[] coefficients = {F.C1};
    for (IExpr pole : p.e[0]) {
      IExpr[] next = new IExpr[coefficients.length + 1];
      Arrays.fill(next, F.C0);
      for (int i = 0; i < coefficients.length; i++) {
        next[i + 1] = engine.evaluate(F.Plus(next[i + 1], coefficients[i]));
        next[i] = engine
            .evaluate(F.Expand(F.Subtract(next[i], F.Times(pole, coefficients[i]))));
      }
      coefficients = next;
    }
    Block gains = Block.zero(1, n);
    for (IExpr coefficient : coefficients) {
      gains = gains.plus(row.map(x -> engine.evaluate(F.Times(coefficient, x))), engine);
      row = dot(engine, row, a);
    }
    return dot(engine, direction, together(gains, engine));
  }

  /** The matrix <code>{b, a.b, ..., a^(n-1).b}</code>. */
  private static Block powers(Block a, Block b, EvalEngine engine) throws Failure {
    Block[] columns = new Block[a.rows];
    columns[0] = b;
    for (int k = 1; k < columns.length; k++) {
      columns[k] = dot(engine, a, columns[k - 1]);
    }
    return row(columns);
  }

  // ---------------------------------------------------------------- linear quadratic design

  /**
   * The matrices <code>{q, r}</code> or <code>{q, r, p}</code> of a quadratic form. The form depends
   * only on the symmetric parts of <code>q</code> and <code>r</code>, which take their place.
   *
   * @param n the dimension of <code>q</code>, for which an empty matrix stands if it is 0
   */
  static Block[] weights(IExpr list, int n, int m, EvalEngine engine)
      throws Failure {
    if (!list.isList() || list.argSize() < 2 || list.argSize() > 3) {
      throw new Failure("not a list of two or three matrices: " + list);
    }
    int[][] dimensions = {{n, n}, {m, m}, {n, m}};
    Block[] result = {null, null, null};
    for (int i = 0; i < list.argSize(); i++) {
      IExpr matrix = ((IAST) list).get(i + 1);
      Block w = dimensions[i][0] == 0 && matrix.isList()
          && ((IAST) matrix).forAll(IExpr::isEmptyList)
          ? Block.zero(0, dimensions[i][1])
          : Block.of(matrix);
      if (w == null || w.rows != dimensions[i][0] || w.cols != dimensions[i][1]) {
        throw new Failure("not a matrix with the dimensions " + dimensions[i][0] + " x "
            + dimensions[i][1] + ": " + matrix);
      }
      result[i] = i < 2 ? symmetric(w, engine) : w;
    }
    return result;
  }

  static Block symmetric(Block m, EvalEngine engine) {
    Block result = Block.zero(m.rows, m.cols);
    for (int i = 0; i < m.rows; i++) {
      for (int j = 0; j < m.cols; j++) {
        IExpr x = m.e[i][j];
        IExpr y = m.e[j][i];
        result.e[i][j] =
            x.equals(y) ? x : engine.evaluate(F.Times(F.C1D2, F.Plus(x, y)));
      }
    }
    return result;
  }

  /**
   * The gains <code>k</code> of the feedback <code>u = -k.x</code> which minimizes the integral or sum
   * of <code>x.q.x + u.r.u + 2*x.p.u</code>.
   *
   * @param w the weights <code>q, r, p</code>; <code>p</code> may be <code>null</code>
   * @return the gains and the solution of the Riccati equation, which may be <code>null</code>
   */
  static Block[] optimalGains(Block a, Block b, Block[] w, boolean isDiscrete,
      EvalEngine engine) throws Failure {
    if (b.cols == 0) {
      throw new Failure("the model has no feedback inputs");
    }
    if (any(x -> x.isInexactNumber() && !x.isMachineNumber(), a, b, w[0], w[1], w[2])
        && !isDiscrete) {
      // the equation is solved in machine precision
      return optimalGains(numbers(a, engine), numbers(b, engine),
          Arrays.stream(w).map(m -> m == null ? null : numbers(m, engine)).toArray(Block[]::new),
          false, engine);
    }
    Block cross = w[2] == null ? Block.zero(b.cols, a.rows) : w[2].transpose();
    Block x;
    Block k;
    if (isDiscrete) {
      IASTAppendable weights = F.List(w[0].toList(), w[1].toList()).copyAppendable(1);
      if (w[2] != null) {
        weights.append(w[2].toList());
      }
      x = riccati(S.DiscreteRiccatiSolve, a, b, weights, engine);
      if (x == null) {
        throw new Failure("the Riccati equation of the model has no solution");
      }
      Block bx = dot(engine, b.transpose(), x);
      Block s = inverse(dot(engine, bx, b).plus(w[1], engine), "the weight of the inputs", engine);
      k = dot(engine, s, dot(engine, bx, a).plus(cross, engine));
    } else {
      Block r = inverse(w[1], "the weight of the inputs", engine);
      // the terms with x.p.u vanish for u = v - Inverse(r).Transpose(p).x
      Block shift = dot(engine, r, cross);
      Block a1 = minus(a, dot(engine, b, shift), engine);
      Block q1 = w[2] == null ? w[0] : minus(w[0], dot(engine, w[2], shift), engine);
      if (a.rows == 1 && b.cols == 1 && !isNumeric(a, b, w[0], w[1], w[2])) {
        IExpr root = F.Sqrt(F.Plus(F.Sqr(a1.e[0][0]),
            F.Times(F.Sqr(b.e[0][0]), q1.e[0][0], r.e[0][0])));
        k = Block.zero(1, 1);
        k.e[0][0] = engine.evaluate(
            F.Plus(F.Divide(F.Plus(a1.e[0][0], root), b.e[0][0]), shift.e[0][0]));
        return new Block[] {k, null};
      }
      x = riccati(S.RiccatiSolve, a1, b, F.List(q1.toList(), w[1].toList()), engine);
      if (x == null) {
        throw new Failure("the Riccati equation of the model has no solution");
      }
      k = dot(engine, r, b.transpose(), x).plus(shift, engine);
    }
    if (!isStable(minus(a, dot(engine, b, k), engine), isDiscrete, engine)) {
      throw new Failure("there are no optimal gains which stabilize the model");
    }
    return new Block[] {tidy(k, engine), x};
  }

  static Block numbers(Block m, EvalEngine engine) {
    return m.map(x -> F.num(engine.evalN(x).evalf()));
  }

  /** The solution of a Riccati equation, in machine numbers if there is no exact one. */
  private static Block riccati(ISymbol solver, Block a, Block b, IAST weights, EvalEngine engine) {
    IAST system = F.List(a.toList(), b.toList());
    Block x = Block.of(engine.evaluate(F.binaryAST2(solver, system, weights)));
    if (x == null && isNumeric(a, b) && !isInexact(a, b)) {
      x = Block.of(engine
          .evaluate(F.binaryAST2(solver, engine.evalN(system), engine.evalN(weights))));
    }
    return x;
  }

  /** Whether all the eigenvalues belong to decaying modes; true if they aren't numbers. */
  static boolean isStable(Block a, boolean isDiscrete, EvalEngine engine) {
    RealMatrix numbers = real(a);
    if (numbers == null) {
      numbers = realForm(a);
    }
    if (numbers == null) {
      return true;
    }
    Complex[] poles = DiscreteRiccatiSolver.eigenvalues(numbers);
    return poles == null || Arrays.stream(poles).noneMatch(z -> isUnstable(z, isDiscrete));
  }

  /**
   * The matrix <code>{{re, -im}, {im, re}}</code> of a complex one, which has its eigenvalues and
   * their conjugates, <code>null</code> if it has other elements than numbers.
   */
  private static RealMatrix realForm(Block m) {
    if (m.rows == 0 || m.cols == 0 || !isNumeric(m)) {
      return null;
    }
    double[][] result = new double[2 * m.rows][2 * m.cols];
    for (int i = 0; i < m.rows; i++) {
      for (int j = 0; j < m.cols; j++) {
        Complex z = m.e[i][j].evalfc();
        if (z == null || !Double.isFinite(z.getReal()) || !Double.isFinite(z.getImaginary())) {
          return null;
        }
        result[i][j] = z.getReal();
        result[i][m.cols + j] = -z.getImaginary();
        result[m.rows + i][j] = z.getImaginary();
        result[m.rows + i][m.cols + j] = z.getReal();
      }
    }
    return MatrixUtils.createRealMatrix(result);
  }

  private static boolean isUnstable(Complex pole, boolean isDiscrete) {
    return isDiscrete ? pole.norm() >= 1.0 : pole.getReal() >= 0.0;
  }

  /**
   * The gains <code>l</code> of the estimator with the smallest variance of the errors.
   *
   * @param w the covariance matrices <code>w, v, h</code> of the process noise and the measurement
   *        noise; <code>h</code> may be <code>null</code>
   * @return the gains of the estimator <code>x' = a.x + l.(y - c.x)</code> and those which correct
   *         the estimate by the present measurement, which are <code>null</code> for a
   *         continuous-time model. In a discrete-time model <code>h</code> is the covariance of the
   *         process noise of a step and the measurement noise after it.
   */
  static Block[] noiseGains(Linear model, int[] measured, int[] noisy, Block[] w,
      boolean isDiscrete, EvalEngine engine) throws Failure {
    Block c = model.c.rows(measured);
    Block b = model.b.columns(noisy);
    Block d = model.d.rows(measured).columns(noisy);
    Block q = Block.zero(model.states(), model.states());
    Block r = w[1];
    Block cross = Block.zero(model.states(), measured.length);
    Block past = cross;
    if (noisy.length > 0) {
      Block bw = dot(engine, b, w[0]);
      q = dot(engine, bw, b.transpose());
      cross = dot(engine, bw, d.transpose());
      r = r.plus(dot(engine, d, w[0], d.transpose()), engine);
      if (w[2] != null) {
        Block bh = dot(engine, b, w[2]);
        if (isDiscrete) {
          past = bh;
        } else {
          Block dh = dot(engine, d, w[2]);
          r = r.plus(dh, engine).plus(dh.transpose(), engine);
          cross = cross.plus(bh, engine);
        }
      }
    }
    return isDiscrete ? sampledNoiseGains(model.a, c, q, r, cross, past, engine)
        : new Block[] {optimalGains(model.a.transpose(), c.transpose(),
            new Block[] {q, r, nonZero(cross)}, false, engine)[0].transpose(), null};
  }

  /**
   * The gains of {@link #noiseGains} for a discrete-time model.
   *
   * @param q the covariance of the noise of the states in a step
   * @param r the covariance of the noise of the measurements
   * @param cross the covariance of the noise of a step and the measurements before it
   * @param past the covariance of the noise of a step and the measurements after it
   */
  static Block[] sampledNoiseGains(Block a, Block c, Block q, Block r, Block cross, Block past,
      EvalEngine engine) throws Failure {
    Block noise = dot(engine, c, past);
    r = r.plus(noise, engine).plus(noise.transpose(), engine);
    cross = cross.plus(dot(engine, a, past), engine);
    Block[] dual = optimalGains(a.transpose(), c.transpose(), new Block[] {q, r, nonZero(cross)},
        true, engine);
    Block xc = dot(engine, dual[1], c.transpose());
    Block current = dot(engine, xc.plus(past, engine),
        inverse(dot(engine, c, xc).plus(r, engine), "the covariance of the measurements", engine));
    return new Block[] {dual[0].transpose(), current};
  }

  /** The matrix, or <code>null</code> if it is zero. */
  static Block nonZero(Block m) {
    return m.has(x -> !x.isZero()) ? m : null;
  }

  // ------------------------------------------------------------------------ the functions

  /** <code>SystemsModelOrder(sys)</code> - the number of states with a dynamics of their own. */
  private static final class SystemsModelOrder extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      IExpr sys = ast.arg1();
      if (NonlinearStateSpace.isModel(sys)) {
        int[] dimensions = NonlinearStateSpace.dimensions(sys, engine);
        return dimensions == null ? F.NIL : F.ZZ(dimensions[0]);
      }
      Linear model = Linear.of(sys);
      if (model == null || any(x -> x.isAST(S.SystemsModelDelay), model.a, model.b, model.c,
          model.d, model.e)) {
        return F.NIL;
      }
      if (model.e == null || !isSingular(model.e, engine)) {
        return F.ZZ(model.states());
      }
      return F.ZZ(Parts.of(model.a, model.b, model.e, engine).as.rows);
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>SystemsModelDimensions(sys)</code> - the numbers of inputs and of outputs. */
  private static final class SystemsModelDimensions extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) {
      IExpr sys = ast.arg1();
      if (NonlinearStateSpace.isModel(sys)) {
        int[] dimensions = NonlinearStateSpace.dimensions(sys, engine);
        return dimensions == null ? F.NIL : F.List(dimensions[1], dimensions[2]);
      }
      Linear model = Linear.of(sys);
      if (model != null) {
        return F.List(model.d.cols, model.d.rows);
      }
      if (sys.isAST(S.TransferFunctionModel) && sys.first().isList2()) {
        int[] dimensions = sys.first().first().isMatrix(false);
        return dimensions == null ? F.NIL : F.List(dimensions[1], dimensions[0]);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>ControllableModelQ(sys)</code> - whether the inputs can move the states to any values;
   * <code>ObservableModelQ(sys)</code> - whether the states follow from the outputs, which is the
   * controllability of the transposed model. <code>{sys, part}</code> tests the part <code>"Slow",
   * "Fast", "Unstable"</code> or <code>{lambda1, ...}</code>.
   */
  private static final class ControllableModelQ extends Design {
    /** The size of the rounding errors, relative to the norm of a matrix. */
    private static final double TOLERANCE = 1.0e-13;

    private final boolean isControllability;

    ControllableModelQ(boolean isControllability) {
      this.isControllability = isControllability;
    }

    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      IExpr sys = ast.arg1();
      IExpr part = S.All;
      if (sys.isList2()) {
        part = sys.second();
        sys = sys.first();
      }
      // the tests differ only in their numerical properties
      method(ast, 2, "Distribution", "Gramian", "Matrix", "PBH");
      if (sys.isAST(S.AffineStateSpaceModel) && part.equals(S.All)) {
        return NonlinearStateSpace.hasFullRank(sys, isControllability, engine);
      }
      Linear model = Linear.of(sys);
      if (model == null) {
        return sys.isAST(S.StateSpaceModel) || !sys.isAST()
            // `1` is not a valid StateSpaceModel object.
            ? Errors.printMessage(ast.topHead(), "invss", F.list(sys), engine)
            : F.NIL;
      }
      if (any(x -> x.isAST(S.SystemsModelDelay), model.a, model.b, model.c)) {
        throw new Failure("models with delays aren't supported");
      }
      Block a = isControllability ? model.a : model.a.transpose();
      Block b = isControllability ? model.b : model.c.transpose();
      Block e = model.e == null || isControllability ? model.e : model.e.transpose();
      Parts parts;
      try {
        parts = Parts.of(a, b, e, engine);
      } catch (UndeterminedStates failure) {
        if (isControllability) {
          return S.False;
        }
        throw failure;
      }
      boolean isSlow = part.isString("Slow");
      if (part.equals(S.All) || isSlow || part.isString("Fast")) {
        return F.booleSymbol((part.isString("Fast") || controls(parts.as, parts.bs, engine))
            && (isSlow || controls(parts.n, parts.bf, engine)));
      }
      IAST modes;
      if (part.isString("Unstable")) {
        IExpr values = poles(new Linear(parts.as, parts.bs, null, null, null), engine);
        boolean isDiscrete = !ControlSystems.samplingPeriodOf((IAST) sys).equals(S.None);
        if (!values.isList() || !((IAST) values).forAll(x -> x.isNumericFunction(true))) {
          return F.NIL;
        }
        modes = ((IAST) values).select(x -> isUnstable(engine.evalN(x).evalfc(), isDiscrete));
      } else if (part.isList()) {
        modes = (IAST) part;
      } else {
        throw new Failure("not a part of a model: " + part);
      }
      if (controls(parts.as, parts.bs, engine)) {
        return S.True;
      }
      for (IExpr mode : modes) {
        if (!controls(parts.as, parts.bs, mode, engine)) {
          return S.False;
        }
      }
      return S.True;
    }

    private static boolean controls(Block a, Block b, EvalEngine engine) throws Failure {
      final int n = a.rows;
      if (n == 0) {
        return true;
      }
      if (b.cols == 0) {
        return false;
      }
      if (isInexact(a, b)) {
        RealMatrix ra = real(a);
        RealMatrix rb = real(b);
        if (ra != null && rb != null) {
          return uncontrolled(ra, rb) == null;
        }
      }
      return engine.evaluate(F.MatrixRank(powers(a, b, engine).toList())).toIntDefault() == n;
    }

    /**
     * The state matrix of the part of a model which the inputs don't reach, by orthogonal
     * transformations: the states which the inputs reach directly are the inputs of the others.
     *
     * @return <code>null</code> if the inputs reach all the states
     */
    private static RealMatrix uncontrolled(RealMatrix a, RealMatrix b) {
      double tolerance = TOLERANCE * (a.getRowDimension() + 1);
      double limit = tolerance * b.getFrobeniusNorm();
      while (true) {
        final int n = a.getRowDimension();
        SingularValueDecomposition svd = new SingularValueDecomposition(
            b.getColumnDimension() >= n ? b : b.multiply(new Array2DRowRealMatrix(
                wide(b.getColumnDimension(), n))));
        double[] values = svd.getSingularValues();
        int rank = 0;
        while (rank < values.length && values[rank] > limit) {
          rank++;
        }
        if (rank == 0 || rank == n) {
          return rank == n ? null : a;
        }
        limit = tolerance * a.getFrobeniusNorm();
        RealMatrix u = svd.getU();
        RealMatrix transformed = u.transpose().multiply(a).multiply(u);
        a = transformed.getSubMatrix(rank, n - 1, rank, n - 1);
        b = transformed.getSubMatrix(rank, n - 1, 0, rank - 1);
      }
    }

    /** The <code>m x n</code> matrix with ones on the diagonal, which adds columns of zeros. */
    private static double[][] wide(int m, int n) {
      double[][] result = new double[m][n];
      for (int i = 0; i < m; i++) {
        result[i][i] = 1.0;
      }
      return result;
    }

    /** Whether <code>{mode - a, b}</code> has full rank. */
    private static boolean controls(Block a, Block b, IExpr mode, EvalEngine engine) {
      RealMatrix ra = real(a);
      if (ra != null && mode.isNumericFunction(true)
          && (isInexact(a, b) || !mode.isNumber() || mode.isInexactNumber())) {
        RealMatrix rb = b.cols == 0 ? new Array2DRowRealMatrix(a.rows, 1) : real(b);
        if (rb != null) {
          RealMatrix rest = uncontrolled(ra, rb);
          return rest == null || !isEigenvalue(rest, engine.evalN(mode).evalfc());
        }
      }
      Block shifted =
          minus(Block.identity(a.rows).map(x -> engine.evaluate(F.Times(mode, x))), a, engine);
      return engine.evaluate(F.MatrixRank(row(shifted, b).toList())).toIntDefault() == a.rows;
    }

    private static boolean isEigenvalue(RealMatrix a, Complex value) {
      final int n = a.getRowDimension();
      // a complex number x + I*y as the matrix {{x, -y}, {y, x}}
      double[][] numbers = new double[2 * n][2 * n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          numbers[i][j] = -a.getEntry(i, j);
          numbers[i + n][j + n] = -a.getEntry(i, j);
        }
        numbers[i][i] += value.getReal();
        numbers[i + n][i + n] += value.getReal();
        numbers[i][i + n] = -value.getImaginary();
        numbers[i + n][i] = value.getImaginary();
      }
      double[] values =
          new SingularValueDecomposition(new Array2DRowRealMatrix(numbers)).getSingularValues();
      return values[2 * n - 1] <= TOLERANCE * (n + 1) * (a.getFrobeniusNorm() + value.norm());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>SystemsModelStateFeedbackConnect(sys, con)</code> - the closed loop in which the states of
   * <code>sys</code> are the inputs of <code>con</code>, and the outputs of <code>con</code> are
   * subtracted from the inputs of <code>sys</code>.
   * <code>SystemsModelStateFeedbackConnect(sys, con, {x1, ...}, {u1, ...})</code> connects only the
   * states and inputs with these numbers.
   */
  private static final class StateFeedbackConnect extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      int count = ast.argSize();
      boolean isNegative = true;
      if (ast.get(count).isString()) {
        isNegative = ast.get(count).isString("Negative");
        if (!isNegative && !ast.get(count).isString("Positive")) {
          throw new Failure("not a type of feedback: " + ast.get(count));
        }
        count--;
      }
      if (count != 2 && count != 4) {
        return F.NIL;
      }
      IExpr sys = ast.arg1();
      IExpr con = ast.arg2();
      Linear plant = Linear.of(sys);
      int[] dimensions = plant == null ? NonlinearStateSpace.dimensions(sys, engine)
          : new int[] {plant.states(), plant.d.cols};
      if (dimensions == null) {
        throw new Failure("not a state-space model: " + sys);
      }
      int[] states = Plant.numbers(count == 4 ? ast.arg3() : S.All, dimensions[0], "state");
      int[] inputs = Plant.numbers(count == 4 ? ast.arg4() : S.All, dimensions[1], "input");
      if (con.isAST() && !con.isList() && !samePeriod((IAST) sys, (IAST) con)) {
        throw new Failure("the models have different sampling periods");
      }
      if (plant == null || NonlinearStateSpace.isModel(con)) {
        IExpr result =
            NonlinearStateSpace.stateFeedback((IAST) sys, con, states, inputs, isNegative, engine);
        if (result.isNIL()) {
          throw new Failure("not a controller for the model: " + con);
        }
        return result;
      }
      return connect(plant, controller(con, states.length, inputs.length, engine), states, inputs,
          isNegative, options((IAST) sys), engine);
    }

    private static boolean samePeriod(IAST sys, IAST con) {
      Linear model = Linear.of(con);
      if (model != null && model.states() == 0) {
        return true;
      }
      return ControlSystems.samplingPeriodOf(sys).equals(ControlSystems.samplingPeriodOf(con));
    }

    private static IAST options(IAST sys) {
      return sys.select(IExpr::isRuleAST).apply(S.List);
    }

    private static Linear controller(IExpr con, int inputs, int outputs, EvalEngine engine)
        throws Failure {
      Linear result = null;
      if (con.isList()) {
        Block gains = Block.of(con);
        if (gains == null && outputs == 1 && con.argSize() == inputs) {
          gains = Block.of(F.List(con));
        }
        if (gains != null) {
          result = new Linear(Block.zero(0, 0), Block.zero(0, gains.cols),
              Block.zero(gains.rows, 0), gains, null);
        }
      } else {
        result = Linear.of(con.isAST(S.TransferFunctionModel)
            ? engine.evaluate(F.unaryAST1(S.StateSpaceModel, con))
            : con);
      }
      if (result == null || result.d.rows != outputs || result.d.cols != inputs) {
        throw new Failure("not a controller with " + inputs + " inputs and " + outputs
            + " outputs: " + con);
      }
      return result;
    }

    static IExpr connect(Linear plant, Linear con, int[] states, int[] inputs, boolean isNegative,
        IAST options, EvalEngine engine) throws Failure {
      final int n = plant.states();
      final int m = con.states();
      // u = v + f.x + g.z
      Block select = Block.identity(n).rows(states);
      Block back = Block.identity(plant.d.cols).columns(inputs);
      Block f = dot(engine, back, con.d, select);
      Block g = dot(engine, back, con.c);
      if (isNegative) {
        f = f.negate(engine);
        g = g.negate(engine);
      }
      Block a = Block.join(plant.a.plus(dot(engine, plant.b, f), engine),
          dot(engine, plant.b, g), dot(engine, con.b, select), con.a);
      Block c = row(plant.c.plus(dot(engine, plant.d, f), engine), dot(engine, plant.d, g));
      Block e = plant.e == null && con.e == null ? null
          : diagonal(plant.e == null ? Block.identity(n) : plant.e,
              con.e == null ? Block.identity(m) : con.e);
      return model(together(a, engine), column(plant.b, Block.zero(m, plant.b.cols)),
          together(c, engine), plant.d, e, options);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_5;
    }
  }

  /**
   * The gains of a state feedback: <code>StateFeedbackGains(sys, {p1, ...})</code> gives the closed
   * loop the poles <code>p1, ...</code>, <code>LQRegulatorGains(sys, {q, r})</code> minimizes the
   * integral or sum of <code>x.q.x + u.r.u</code>.
   */
  static final class StateFeedbackGains extends Design {
    private final boolean isOptimal;

    StateFeedbackGains(boolean isOptimal) {
      this.isOptimal = isOptimal;
    }

    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      int count = positional(ast);
      if (count < 2 || count > 3 || !ast.arg2().isList()) {
        return F.NIL;
      }
      Plant plant = Plant.of(ast.arg1(), engine, FEEDBACK_INPUTS);
      if (plant.isNonlinear() && plant.isTracking()) {
        throw new Failure("tracking isn't supported for nonlinear models");
      }
      Linear model = plant.designModel(engine);
      Block gains = isOptimal
          ? linearQuadratic(model, ast.arg2(), plant.isDiscrete, engine)
          : placed(model, (IAST) ast.arg2(), method(ast, count + 1, ACKERMANN, KNVD), engine);
      IExpr name = count == 3 ? ast.arg3() : F.stringx(FEEDBACK_GAINS);
      return property(name, properties(plant, model, gains,
          isOptimal ? "LinearQuadratic" : "PolePlacement", engine));
    }

    static Block linearQuadratic(Linear model, IExpr weights, boolean isDiscrete,
        EvalEngine engine) throws Failure {
      Linear standard = model.standard(engine);
      return optimalGains(standard.a, standard.b, weights(weights, model.a.rows, model.b.cols, engine),
          isDiscrete, engine)[0];
    }

    static Block placed(Linear model, IAST poles, String method, EvalEngine engine)
        throws Failure {
      Parts parts = Parts.of(model.a, model.b, model.e, engine);
      return dot(engine, placePoles(parts.as, parts.bs, poles, method, engine), parts.ps);
    }

    static Map<String, Property> properties(Plant plant, Linear model, Block gains,
        String design, EvalEngine engine) {
      final int n = plant.linear.states();
      final Block kx = gains.columns(all(n));
      final Block kz = gains.columns(without(gains.cols, all(n)));
      Map<String, Property> result = new LinkedHashMap<>();
      result.put("ClosedLoopPoles", () -> poles(
          Linear.of(StateFeedbackConnect.connect(model, controller(gains), all(gains.cols),
              all(gains.rows), true, F.CEmptyList, engine)),
          engine));
      result.put("ClosedLoopSystem", () -> closedLoop(plant, kx, kz, engine));
      result.put("ControllerModel", () -> {
        if (plant.isNonlinear()) {
          return NonlinearStateSpace.feedbackLaw(plant.model, kx, plant.feedback, true, true,
              engine);
        }
        if (!plant.isTracking()) {
          // the inputs are those of the closed loop and the states
          return gainModel(row(Block.identity(kx.rows), kx.negate(engine)), plant.options);
        }
        // the inputs are the references, the tracked outputs and the states
        Block[] errors = plant.errors(engine);
        int q = plant.tracked.length;
        return model(errors[0],
            row(errors[1], errors[1].negate(engine), Block.zero(errors[0].rows, n)),
            kz.negate(engine), row(Block.zero(kx.rows, 2 * q), kx.negate(engine)), null,
            plant.options);
      });
      result.put("Design", () -> F.stringx(design));
      result.put("DesignModel",
          () -> designModel(model, plant.options));
      result.put(FEEDBACK_GAINS, () -> plant.isNonlinear()
          ? NonlinearStateSpace.feedbackLaw(plant.model, kx, plant.feedback, false, false, engine)
          : gains.toList());
      result.put("FeedbackGainsModel", () -> plant.isNonlinear()
          ? NonlinearStateSpace.feedbackLaw(plant.model, kx, plant.feedback, true, false, engine)
          : plant.isTracking()
              ? F.List(gainModel(kx, plant.options), gainModel(kz, plant.options))
              : gainModel(kx, plant.options));
      plant.putProperties(result, engine);
      result.remove("ExogenousInputs");
      result.remove("MeasuredOutputs");
      return result;
    }

    private static Linear controller(Block gains) {
      return new Linear(Block.zero(0, 0), Block.zero(0, gains.cols), Block.zero(gains.rows, 0),
          gains, null);
    }

    static IExpr gainModel(Block gains, IAST options) {
      Linear model = controller(gains);
      return model(model.a, model.b, model.c, model.d, null, options);
    }

    /** With tracking the references take the place of the feedback inputs. */
    static IExpr closedLoop(Plant plant, Block kx, Block kz, EvalEngine engine)
        throws Failure {
      if (plant.isNonlinear()) {
        return NonlinearStateSpace.stateFeedback((IAST) plant.model,
            NonlinearStateSpace.feedbackLaw(plant.model, kx, plant.feedback, false, false, engine),
            all(kx.cols), plant.feedback, true, engine);
      }
      Linear p = plant.linear;
      if (!plant.isTracking()) {
        return StateFeedbackConnect.connect(p, controller(kx), all(kx.cols), plant.feedback, true,
            plant.options, engine);
      }
      Block[] errors = plant.errors(engine);
      int m = errors[0].rows;
      int q = plant.tracked.length;
      int[] others = without(p.d.cols, plant.feedback);
      Block bf = p.b.columns(plant.feedback);
      Block df = p.d.columns(plant.feedback);
      Block cx = minus(p.c, dot(engine, df, kx), engine);
      Block cz = dot(engine, df, kz).negate(engine);
      Block dn = p.d.columns(others);
      Block input = errors[1].negate(engine);
      Block a = Block.join(minus(p.a, dot(engine, bf, kx), engine),
          dot(engine, bf, kz).negate(engine), dot(engine, input, cx.rows(plant.tracked)),
          errors[0].plus(dot(engine, input, cz.rows(plant.tracked)), engine));
      Block b = Block.join(Block.zero(p.states(), q), p.b.columns(others), errors[1],
          dot(engine, input, dn.rows(plant.tracked)));
      return model(a, b, row(cx, cz), row(Block.zero(p.d.rows, q), dn),
          p.e == null ? null : diagonal(p.e, Block.identity(m)), plant.options);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }
  }

  /**
   * <code>EstimatorGains(sys, {p1, ...})</code> - the gains <code>l</code> for which the errors of the
   * estimator <code>x' = a.x + b.u + l.(y - c.x - d.u)</code> have the poles <code>p1, ...</code>:
   * the state feedback gains of the transposed model.
   */
  private static final class EstimatorGains extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      if (positional(ast) != 2 || !ast.arg2().isList()) {
        return F.NIL;
      }
      Plant plant = Plant.of(ast.arg1(), engine, MEASURED_OUTPUTS);
      Linear model = plant.linear;
      Linear dual = new Linear(model.a.transpose(), model.c.rows(plant.measured).transpose(), null,
          null, model.e == null ? null : model.e.transpose());
      return StateFeedbackGains
          .placed(dual, (IAST) ast.arg2(), method(ast, 3, ACKERMANN, KNVD), engine).transpose()
          .toList();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * <code>KalmanEstimator({sys, measured, inputs}, {w, v, h})</code> - the model which estimates the
   * states and the measured outputs of <code>sys</code> from its known inputs and the measured
   * outputs. The other inputs are white noise with the covariance matrix <code>w</code>, the
   * measurement noise has the covariance matrix <code>v</code>, and <code>h</code> are the
   * covariances between them.
   */
  static final class KalmanEstimator extends Design {
    private static final String CURRENT = "CurrentEstimator";
    private static final String PREDICTION = "PredictionEstimator";

    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      if (positional(ast) != 2) {
        return F.NIL;
      }
      Plant plant = Plant.of(ast.arg1(), engine, MEASURED_OUTPUTS, EXOGENOUS_INPUTS);
      Linear model = plant.linear.standard(engine);
      int[] known = plant.exogenous;
      int[] noisy = without(model.d.cols, known);
      Block[] w = weights(ast.arg2(), noisy.length, plant.measured.length, engine);
      Block[] gains = noiseGains(model, plant.measured, noisy, w, plant.isDiscrete, engine);
      return estimator(model, plant.measured, known, gains[0],
          plant.isDiscrete && isCurrent(ast) ? gains[1] : null, plant.options, engine);
    }

    /** Whether the method corrects the estimate by the present measurement, as it does by default. */
    static boolean isCurrent(IAST ast) throws Failure {
      return !method(ast, positional(ast) + 1, CURRENT, PREDICTION).equals(PREDICTION);
    }

    /**
     * The model which estimates the states and the measured outputs of a model without a descriptor
     * matrix from the known inputs and the measured outputs.
     *
     * @param l the gains for the estimate before the present measurement
     * @param current the gains which correct it by this measurement, or <code>null</code>
     */
    static IExpr estimator(Linear model, int[] measured, int[] known, Block l, Block current,
        IAST options, EvalEngine engine) throws Failure {
      Block c = model.c.rows(measured);
      Block d = model.d.rows(measured).columns(known);
      Block a = minus(model.a, dot(engine, l, c), engine);
      Block b = row(minus(model.b.columns(known), dot(engine, l, d), engine), l);
      // the estimates of the states before or after the correction by the present measurement
      Block cx = Block.identity(model.states());
      Block dx = Block.zero(cx.rows, b.cols);
      if (current != null) {
        cx = minus(cx, dot(engine, current, c), engine);
        dx = row(dot(engine, current, d).negate(engine), current);
      }
      Block cy = dot(engine, c, cx);
      Block dy = dot(engine, c, dx).plus(row(d, Block.zero(d.rows, l.cols)), engine);
      return model(a, b, column(cx, cy), column(dx, dy), null, options);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * <code>EstimatorRegulator(sys, {l, k})</code> - the controller which feeds back the states
   * estimated with the gains <code>l</code> with the feedback gains <code>k</code>;
   * <code>LQGRegulator(sys, {w, v}, {q, r})</code> - the one with the optimal gains for the
   * covariance matrices <code>w, v</code> of the noise and the weights <code>q, r</code>.
   */
  private static final class EstimatorRegulator extends Design {
    private final boolean isOptimal;

    EstimatorRegulator(boolean isOptimal) {
      this.isOptimal = isOptimal;
    }

    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      final int required = isOptimal ? 3 : 2;
      if (positional(ast) < required) {
        return F.NIL;
      }
      Plant plant =
          Plant.of(ast.arg1(), engine, MEASURED_OUTPUTS, FEEDBACK_INPUTS, EXOGENOUS_INPUTS);
      Block l;
      Block k;
      if (isOptimal) {
        int[] noisy = without(plant.linear.d.cols, plant.feedback, plant.exogenous);
        Block[] w = weights(ast.arg2(), noisy.length, plant.measured.length, engine);
        Linear standard = plant.linear.standard(engine);
        l = noiseGains(standard, plant.measured, noisy, w, plant.isDiscrete, engine)[0];
        if (plant.linear.e != null) {
          l = dot(engine, plant.linear.e, l);
        }
        k = StateFeedbackGains.linearQuadratic(plant.designModel(engine), ast.arg3(),
            plant.isDiscrete, engine);
      } else {
        IExpr gains = ast.arg2();
        if (!gains.isList2()) {
          return F.NIL;
        }
        l = block(gains.first(), "the first element of the gains");
        k = feedbackGains(gains.second(), plant);
      }
      if (plant.isNonlinear() && plant.isTracking()) {
        throw new Failure("tracking isn't supported for nonlinear models");
      }
      int columns = plant.linear.states() + plant.errors(engine)[0].rows;
      check(l, plant.linear.states(), plant.measured.length, "estimator");
      check(k, plant.feedback.length, columns, "feedback");
      IExpr name =
          ast.argSize() > required ? ast.get(required + 1) : F.stringx("EstimatorRegulatorModel");
      return property(name, properties(plant, l, k, engine));
    }

    private static void check(Block gains, int rows, int cols, String name) throws Failure {
      if (gains.rows != rows || gains.cols != cols) {
        throw new Failure("the " + name + " gains have the dimensions " + gains.rows + " x "
            + gains.cols + " instead of " + rows + " x " + cols);
      }
    }

    /** The gains as a matrix, or as an object which also has the dynamics of the tracked signals. */
    private static Block feedbackGains(IExpr gains, Plant plant) throws Failure {
      if (gains.isAST(S.SystemsModelControllerData) && gains.first().isAssociation()) {
        IAssociation data = (IAssociation) gains.first();
        IExpr signal = data.getValue(F.stringx(TRACKED_SIGNAL), () -> F.NIL);
        if (signal.isPresent() && plant.signal.equals(S.Automatic)) {
          plant.signal = signal;
        }
        gains = data.getValue(F.stringx(FEEDBACK_GAINS), () -> F.NIL);
      }
      return block(gains, "the second element of the gains");
    }

    private Map<String, Property> properties(Plant plant, Block l, Block k, EvalEngine engine) {
      Map<String, Property> result = new LinkedHashMap<>();
      result.put("ClosedLoopPoles", () -> {
        Linear loop = plant.isNonlinear()
            ? Plant.linear(assemble(plant, l, k, "ClosedLoopSystem", engine), engine)
            : Linear.of(assemble(plant, l, k, "ClosedLoopSystem", engine));
        return poles(loop, engine);
      });
      for (String name : new String[] {"ClosedLoopSystem", "ControllerModel"}) {
        result.put(name, () -> assemble(plant, l, k, name, engine));
      }
      result.put("Design", () -> F
          .stringx(isOptimal ? "LinearQuadraticGaussian" : "EstimatorRegulator"));
      result.put("EstimatorGains", () -> l.toList());
      for (String name : new String[] {"EstimatorRegulatorFeedbackModel",
          "EstimatorRegulatorModel"}) {
        result.put(name, () -> assemble(plant, l, k, name, engine));
      }
      final int n = plant.linear.states();
      result.put(FEEDBACK_GAINS, () -> plant.isNonlinear()
          ? NonlinearStateSpace.feedbackLaw(plant.model, k, plant.feedback, false, false, engine)
          : k.toList());
      result.put("FeedbackGainsModel", () -> plant.isNonlinear()
          ? NonlinearStateSpace.feedbackLaw(plant.model, k, plant.feedback, true, false, engine)
          : plant.isTracking()
              ? F.List(StateFeedbackGains.gainModel(k.columns(all(n)), plant.options),
                  StateFeedbackGains.gainModel(k.columns(without(k.cols, all(n))), plant.options))
              : StateFeedbackGains.gainModel(k, plant.options));
      result.put("StateEstimatorModel",
          () -> assemble(plant, l, k, "StateEstimatorModel", engine));
      plant.putProperties(result, engine);
      return result;
    }

    /**
     * The estimator, the controller or the closed loop. The controller has the states
     * <code>{x, z}</code>, the estimates and the tracking errors, and the inputs <code>{r, uf, ue,
     * y}</code>: the references, the feedback inputs, the exogenous inputs and the measured outputs.
     */
    private static IExpr assemble(Plant plant, Block l, Block k, String name, EvalEngine engine)
        throws Failure {
      if (plant.isNonlinear()) {
        IExpr result = NonlinearStateSpace.estimator(plant.model, l, k, plant.feedback,
            plant.exogenous, plant.measured, name, engine);
        if (result.isNIL()) {
          throw new Failure("the model has no derivative at the operating values");
        }
        return result;
      }
      final Linear p = plant.linear;
      final int n = p.states();
      final int nu = p.d.cols;
      final int nf = plant.feedback.length;
      final int ne = plant.exogenous.length;
      final int nm = plant.measured.length;
      Block c = p.c.rows(plant.measured);
      Block d = p.d.rows(plant.measured);
      Block a = minus(p.a, dot(engine, l, c), engine);
      Block bf = minus(p.b, dot(engine, l, d), engine).columns(plant.feedback);
      Block be = minus(p.b, dot(engine, l, d), engine).columns(plant.exogenous);
      if (name.equals("StateEstimatorModel")) {
        return model(a, row(bf, be, l), Block.identity(n), Block.zero(n, nf + ne + nm), p.e,
            plant.options);
      }
      Block[] errors = plant.errors(engine);
      final int nz = errors[0].rows;
      final int nr = plant.tracked.length;
      // the measured values of the tracked outputs, or their estimates
      Block t = Block.zero(nr, nm);
      Block cz = p.c.rows(plant.tracked);
      Block dz = p.d.rows(plant.tracked);
      for (int i = 0; i < nr; i++) {
        for (int j = 0; j < nm; j++) {
          if (plant.tracked[i] == plant.measured[j]) {
            t.e[i][j] = F.C1;
            Arrays.fill(cz.e[i], F.C0);
            Arrays.fill(dz.e[i], F.C0);
          }
        }
      }
      Block back = errors[1].negate(engine);
      a = Block.join(a, Block.zero(n, nz), dot(engine, back, cz), errors[0]);
      Block br = column(Block.zero(n, nr), errors[1]);
      bf = column(bf, dot(engine, back, dz.columns(plant.feedback)));
      be = column(be, dot(engine, back, dz.columns(plant.exogenous)));
      Block by = column(l, dot(engine, back, t));
      Block e = p.e == null ? null : nz == 0 ? p.e : diagonal(p.e, Block.identity(nz));
      if (name.equals("EstimatorRegulatorModel")) {
        return model(a, row(br, bf, be, by), k, Block.zero(nf, nr + nf + ne + nm), e,
            plant.options);
      }
      if (!name.equals("ClosedLoopSystem")) {
        // the feedback input uf = -k.{x, z} inside the controller
        Block gains = name.equals("ControllerModel") ? k.negate(engine) : k;
        return model(minus(a, dot(engine, bf, k), engine), row(br, be, by), gains,
            Block.zero(nf, nr + ne + nm), e, plant.options);
      }
      // the inputs of the model are u = v.w + f.{x, z} with the inputs w of the closed loop
      int[] others = without(nu, plant.feedback);
      Block select = Block.identity(nu);
      Block f = dot(engine, select.columns(plant.feedback), k).negate(engine);
      Block v = nr == 0 ? select : row(Block.zero(nu, nr), select.columns(others));
      Block reference =
          nr == 0 ? Block.zero(nz, nu) : row(errors[1], Block.zero(nz, others.length));
      Block bu = row(bf, be).times(
          column(select.rows(plant.feedback), select.rows(plant.exogenous)), engine);
      // the measured outputs y = c.x + d.u
      Block total = bu.plus(dot(engine, by, d), engine);
      Block loop = Block.join(p.a, dot(engine, p.b, f), dot(engine, by, c),
          a.plus(dot(engine, total, f), engine));
      Block b = column(dot(engine, p.b, v), dot(engine, total, v)
          .plus(column(Block.zero(n, v.cols), reference), engine));
      Block output = row(p.c, dot(engine, p.d, f));
      Block descriptor = e == null ? null : diagonal(p.e, e);
      return model(loop, b, output, dot(engine, p.d, v), descriptor, plant.options);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return isOptimal ? ARGS_3_4 : ARGS_2_3;
    }
  }

  private ControlDesign() {}
}
