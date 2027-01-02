package org.matheclipse.core.builtin;

import java.util.LinkedHashMap;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.ControlDesign.Design;
import org.matheclipse.core.builtin.ControlDesign.Failure;
import org.matheclipse.core.builtin.ControlDesign.KalmanEstimator;
import org.matheclipse.core.builtin.ControlDesign.Linear;
import org.matheclipse.core.builtin.ControlDesign.Plant;
import org.matheclipse.core.builtin.ControlDesign.Property;
import org.matheclipse.core.builtin.ControlDesign.StateFeedbackGains;
import org.matheclipse.core.builtin.ControlSystems.Block;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Optimal gains next to those of {@link ControlDesign}: {@link S#LQOutputRegulatorGains} with a cost
 * of the outputs, {@link S#DiscreteLQRegulatorGains} and {@link S#DiscreteLQEstimatorGains} for a
 * continuous-time model with a sampled controller, {@link S#LQEstimatorGains} and the estimator
 * {@link S#StateOutputEstimator} with given gains.
 */
final class LQDesign {

  static void initialize() {
    S.LQEstimatorGains.setEvaluator(new LQEstimatorGains(false));
    S.DiscreteLQEstimatorGains.setEvaluator(new LQEstimatorGains(true));
    S.DiscreteLQRegulatorGains.setEvaluator(new DiscreteLQRegulatorGains());
    S.LQOutputRegulatorGains.setEvaluator(new LQOutputRegulatorGains());
    S.StateOutputEstimator.setEvaluator(new StateOutputEstimator());
  }

  private static Block dot(EvalEngine engine, Block... factors) throws Failure {
    return ControlDesign.dot(engine, factors);
  }

  // ------------------------------------------------------------------------------- sampling

  /**
   * The exponential <code>E^(a*period)</code> and the integral of
   * <code>E^(a**t).w.E^(a*t)</code> over a period.
   *
   * <p>
   * Both are blocks of the exponential of <code>{{-a*, w}, {0, a}}</code>. Its growing and its
   * decaying part would cancel badly for a long period, so numeric matrices are integrated over a
   * short time, which is then doubled.
   */
  private static Block[] integral(Block a, Block w, IExpr period, EvalEngine engine)
      throws Failure {
    final int n = a.rows;
    int doublings = 0;
    IExpr step = period;
    if (ControlDesign.isNumeric(a, w) && period.isNumericFunction(true)) {
      double norm = 0.0;
      a = ControlDesign.numbers(a, engine);
      w = ControlDesign.numbers(w, engine);
      for (IExpr[] row : a.e) {
        double sum = 0.0;
        for (IExpr x : row) {
          sum += Math.abs(x.evalf());
        }
        norm = Math.max(norm, sum);
      }
      double length = period.evalf();
      if (!Double.isFinite(norm * length)) {
        throw new Failure("the matrices of the model are too large");
      }
      while (norm * length > 0.5) {
        length /= 2;
        doublings++;
      }
      step = F.num(length);
    }
    final IExpr time = step;
    Block exponent = Block.join(a.transpose().negate(engine), w, Block.zero(n, n), a)
        .map(x -> engine.evaluate(F.Times(time, x)));
    Block exp = ControlDesign.block(engine.evaluate(F.MatrixExp(exponent.toList())),
        "the exponential of the matrices");
    int[] upper = ControlDesign.all(n);
    int[] lower = ControlDesign.without(2 * n, upper);
    Block f = exp.rows(lower).columns(lower);
    Block sum = dot(engine, f.transpose(), exp.rows(upper).columns(lower));
    for (int k = 0; k < doublings; k++) {
      sum = sum.plus(dot(engine, f.transpose(), sum, f), engine);
      f = dot(engine, f, f);
    }
    return new Block[] {f, ControlDesign.symmetric(sum, engine)};
  }

  private static IExpr period(Plant plant, IExpr period) throws Failure {
    if (plant.isDiscrete) {
      throw new Failure("the model has a sampling period already");
    }
    if (plant.isNonlinear()) {
      throw new Failure("nonlinear models aren't supported");
    }
    if (period.isNumericFunction(true) ? !period.isPositiveResult() : period.isList()
        || period.isString() || period.equals(S.None) || period.equals(S.Automatic)) {
      throw new Failure("not a sampling period: " + period);
    }
    return period;
  }

  /**
   * <code>DiscreteLQRegulatorGains(sys, {q, r, p}, period)</code> - the gains <code>k</code> of the
   * feedback <code>u = -k.x</code> of the samples, constant between them, which minimizes the integral
   * of <code>x.q.x + u.r.u + 2*x.p.u</code> of the continuous-time model.
   */
  private static final class DiscreteLQRegulatorGains extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      int count = ControlDesign.positional(ast);
      if (count < 3) {
        return F.NIL;
      }
      Plant plant = Plant.of(ast.arg1(), engine, ControlDesign.FEEDBACK_INPUTS);
      final IExpr period = period(plant, ast.arg3());
      if (plant.isTracking()) {
        throw new Failure("tracking isn't supported");
      }
      final Linear model = plant.linear.standard(engine);
      final int n = model.states();
      final int m = model.b.cols;
      final int k = plant.feedback.length;
      if (n == 0) {
        throw new Failure("the model has no states");
      }
      Block[] w = ControlDesign.weights(ast.arg2(), n, k, engine);
      Block cross = w[2] == null ? Block.zero(n, k) : w[2];
      // the inputs are states which don't change during a period; only the feedback has a weight
      Block select = Block.identity(m).columns(plant.feedback);
      Block p = dot(engine, cross, select.transpose());
      Block a = Block.join(model.a, model.b, Block.zero(m, n), Block.zero(m, m));
      Block[] sampled = integral(a, Block.join(w[0], p, p.transpose(),
          dot(engine, select, w[1], select.transpose())), period, engine);
      int[] states = ControlDesign.all(n);
      int[] inputs = ControlDesign.without(n + m, states);
      Block f = sampled[0].rows(states);
      IAST options = F.List(F.Rule(S.SamplingPeriod, period));
      final IExpr discrete = ControlDesign.model(f.columns(states), f.columns(inputs), model.c,
          model.d, null, options);
      Plant design = Plant.of(F.List(discrete, ControlDesign.list(plant.feedback)), engine,
          ControlDesign.FEEDBACK_INPUTS);
      Block mixed = sampled[1].columns(inputs).columns(plant.feedback);
      final Block[] weights = {sampled[1].rows(states).columns(states),
          mixed.rows(inputs).rows(plant.feedback), mixed.rows(states)};
      Linear designModel = design.designModel(engine);
      IExpr name = count >= 4 ? ast.arg4() : F.stringx(ControlDesign.FEEDBACK_GAINS);
      // the values which don't need the gains
      Map<String, Property> sampling = new LinkedHashMap<>();
      sampling.put("DiscreteTimeDesignModel", () -> ControlDesign.designModel(designModel, options));
      sampling.put("DiscreteTimeOpenLoopPoles",
          () -> ControlDesign.poles(Linear.of(discrete), engine));
      sampling.put("DiscreteTimeWeights",
          () -> F.List(weights[0].toList(), weights[1].toList(), weights[2].toList()));
      if (name.isString() && sampling.containsKey(name.toString())) {
        return ControlDesign.property(name, sampling);
      }
      Block gains = ControlDesign.optimalGains(designModel.a, designModel.b, weights.clone(), true,
          engine)[0];
      Map<String, Property> properties = StateFeedbackGains.properties(design, designModel, gains,
          "DiscreteTimeLinearQuadratic", engine);
      plant.putProperties(properties, engine);
      properties.remove("ExogenousInputs");
      properties.remove("MeasuredOutputs");
      properties.put("SamplingPeriod", () -> period);
      properties.put("DiscreteTimeClosedLoopPoles", properties.remove("ClosedLoopPoles"));
      properties.putAll(sampling);
      properties.put("DesignModel", () -> ControlDesign.designModel(
          new Linear(model.a, model.b.columns(plant.feedback), model.c, model.d, null),
          F.CEmptyList));
      return ControlDesign.property(name, properties);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_4;
    }
  }

  /**
   * <code>LQOutputRegulatorGains(sys, {q, r, p})</code> - the gains which minimize the integral or sum
   * of <code>y.q.y + u.r.u + 2*y.p.u</code> with the regulated outputs <code>y = c.x + d.u</code>.
   */
  private static final class LQOutputRegulatorGains extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      int count = ControlDesign.positional(ast);
      if (count < 2) {
        return F.NIL;
      }
      Plant plant = Plant.of(ast.arg1(), engine, ControlDesign.FEEDBACK_INPUTS,
          ControlDesign.REGULATED_OUTPUTS);
      if (plant.isTracking()) {
        throw new Failure("tracking isn't supported");
      }
      final int[] regulated = plant.regulated;
      Linear model = plant.designModel(engine);
      Linear standard = model.standard(engine);
      Block c = standard.c.rows(regulated);
      Block d = standard.d.rows(regulated);
      Block[] w =
          ControlDesign.weights(ast.arg2(), regulated.length, standard.b.cols, engine);
      Block qd = dot(engine, w[0], d);
      Block r = w[1].plus(dot(engine, d.transpose(), qd), engine);
      if (w[2] != null) {
        Block pd = dot(engine, w[2].transpose(), d);
        r = r.plus(pd, engine).plus(pd.transpose(), engine);
        qd = qd.plus(w[2], engine);
      }
      Block cross = dot(engine, c.transpose(), qd);
      Block q = ControlDesign.symmetric(dot(engine, c.transpose(), w[0], c), engine);
      Block gains = ControlDesign.optimalGains(standard.a, standard.b,
          new Block[] {q, r, ControlDesign.nonZero(cross)}, plant.isDiscrete, engine)[0];
      Map<String, Property> properties = StateFeedbackGains.properties(plant, model, gains,
          "LinearQuadraticOutput", engine);
      properties.put(ControlDesign.REGULATED_OUTPUTS, () -> ControlDesign.list(regulated));
      // the weights belong to the outputs
      properties.put("DesignModel", () -> ControlDesign.model(model.a, model.b, model.c, model.d,
          model.e, plant.options));
      return ControlDesign.property(
          count >= 3 ? ast.arg3() : F.stringx(ControlDesign.FEEDBACK_GAINS), properties);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  // ------------------------------------------------------------------------------ estimators

  /**
   * <code>LQEstimatorGains(sys, {w, v, h})</code> - the gains of the estimator with the smallest
   * variance of its errors for the covariances <code>w</code> of the process noise, <code>v</code> of
   * the measurement noise and <code>h</code> of both;
   * <code>DiscreteLQEstimatorGains(sys, {w, v, h}, period)</code> - those of a sampled estimator of
   * a continuous-time model. The list <code>{sys, sensors, inputs}</code> names the measured outputs
   * and the inputs without noise.
   */
  private static final class LQEstimatorGains extends Design {
    private final boolean isSampling;

    LQEstimatorGains(boolean isSampling) {
      this.isSampling = isSampling;
    }

    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      if (ControlDesign.positional(ast) != (isSampling ? 3 : 2)) {
        return F.NIL;
      }
      Plant plant = Plant.of(ast.arg1(), engine, ControlDesign.MEASURED_OUTPUTS,
          ControlDesign.EXOGENOUS_INPUTS);
      if (isSampling) {
        period(plant, ast.arg3());
      }
      boolean isCurrent = KalmanEstimator.isCurrent(ast);
      Linear model = plant.linear.standard(engine);
      int[] noisy = ControlDesign.without(model.d.cols, plant.exogenous);
      Block[] w =
          ControlDesign.weights(ast.arg2(), noisy.length, plant.measured.length, engine);
      Block[] gains = isSampling ? sampledGains(model, plant.measured, noisy, w, ast.arg3(), engine)
          : ControlDesign.noiseGains(model, plant.measured, noisy, w, plant.isDiscrete, engine);
      if (gains[1] != null && isCurrent) {
        return gains[1].toList();
      }
      // as in EstimatorGains the gains belong to the equations e.x' = a.x + b.u + l.(y - c.x - d.u)
      return (plant.linear.e == null || isSampling ? gains[0]
          : dot(engine, plant.linear.e, gains[0])).toList();
    }

    /**
     * The gains for the noise which a sampled model sees: the process noise which reaches the states
     * during a period and the mean of the measurement noise in this period, at whose end the
     * measurement is made.
     */
    private static Block[] sampledGains(Linear model, int[] measured, int[] noisy, Block[] w,
        IExpr period, EvalEngine engine) throws Failure {
      final int n = model.states();
      Block b = model.b.columns(noisy);
      Block c = model.c.rows(measured);
      Block d = model.d.rows(measured).columns(noisy);
      Block r = w[1];
      Block q = Block.zero(n, n);
      Block cross = Block.zero(n, measured.length);
      if (noisy.length > 0) {
        Block wd = dot(engine, w[0], d.transpose());
        if (w[2] != null) {
          Block dh = dot(engine, d, w[2]);
          r = r.plus(dh, engine).plus(dh.transpose(), engine);
          wd = wd.plus(w[2], engine);
        }
        r = r.plus(dot(engine, d, w[0], d.transpose()), engine);
        q = dot(engine, b, w[0], b.transpose());
        cross = dot(engine, b, wd);
      }
      Block[] sampled = integral(model.a.transpose(), q, period, engine);
      Block past = Block.zero(n, measured.length);
      if (ControlDesign.nonZero(cross) != null) {
        // the integral of E^(a*t).cross
        int m = measured.length;
        Block extended =
            Block.join(model.a, cross, Block.zero(m, n), Block.zero(m, m));
        Block exp = integral(extended, Block.zero(n + m, n + m), period, engine)[0];
        past = quotient(exp.rows(ControlDesign.all(n))
            .columns(ControlDesign.without(n + m, ControlDesign.all(n))), period, engine);
      }
      return ControlDesign.sampledNoiseGains(sampled[0].transpose(), c, sampled[1],
          quotient(r, period, engine), Block.zero(n, measured.length), past, engine);
    }

    private static Block quotient(Block m, IExpr period, EvalEngine engine) {
      return m.map(x -> engine.evaluate(F.Divide(x, period)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return isSampling ? ARGS_3_4 : ARGS_2_3;
    }
  }

  /**
   * <code>StateOutputEstimator(sys, l)</code> - the model which estimates the states and the measured
   * outputs of a model from its inputs and measured outputs with the gains <code>l</code>. The list
   * <code>{sys, sensors, inputs}</code> names the measured outputs and the known inputs, which are all
   * of them if they aren't given.
   */
  private static final class StateOutputEstimator extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      if (ControlDesign.positional(ast) != 2) {
        return F.NIL;
      }
      final IExpr spec = ast.arg1();
      Plant plant = Plant.of(spec, engine, ControlDesign.MEASURED_OUTPUTS,
          ControlDesign.EXOGENOUS_INPUTS);
      boolean hasInputs = spec.isAssociation()
          ? ((IAssociation) spec).getValue(F.stringx(ControlDesign.EXOGENOUS_INPUTS), () -> F.NIL)
              .isPresent()
          : spec.isList() && spec.argSize() >= 3;
      if (!hasInputs) {
        plant.exogenous = ControlDesign.all(plant.linear.d.cols);
      }
      boolean isCurrent = KalmanEstimator.isCurrent(ast) && plant.isDiscrete;
      Linear model = plant.linear.standard(engine);
      Block l = ControlDesign.block(ast.arg2(), "the second argument");
      if (l.rows != model.states() || l.cols != plant.measured.length) {
        throw new Failure("the estimator gains have the dimensions " + l.rows + " x " + l.cols
            + " instead of " + model.states() + " x " + plant.measured.length);
      }
      if (plant.isNonlinear()) {
        if (isCurrent) {
          throw new Failure("the method \"CurrentEstimator\" isn't supported for nonlinear models");
        }
        return NonlinearStateSpace.estimator(plant.model, l, Block.zero(0, model.states()),
            new int[0], plant.exogenous, plant.measured, "StateOutputEstimator", engine);
      }
      if (isCurrent) {
        return KalmanEstimator.estimator(model, plant.measured, plant.exogenous,
            dot(engine, model.a, l), l, plant.options, engine);
      }
      if (plant.linear.e != null) {
        // the gains belong to the equations e.x' = a.x + b.u + l.(y - c.x - d.u)
        l = dot(engine, ControlDesign.inverse(plant.linear.e, "the descriptor matrix", engine), l);
      }
      return KalmanEstimator.estimator(model, plant.measured, plant.exogenous, l, null,
          plant.options, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  private LQDesign() {}
}
