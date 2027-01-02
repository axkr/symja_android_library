package org.matheclipse.model;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/** The functions which simulate models and show the results. */
final class SimulationFunctions {

  static void initialize() {
    S.SystemModelParametricSimulate.setEvaluator(new SystemModelParametricSimulate());
    S.SystemModelPlot.setEvaluator(new SystemModelPlot());
    S.SystemModelSimulate.setEvaluator(new SystemModelSimulate());
    S.SystemModelSimulationData.setEvaluator(new SystemModelSimulationData());
  }

  /** The model of <code>SystemModel("name"), "name"</code>, or of a control system. */
  static SystemModel model(IExpr expr, EvalEngine engine) {
    if (SystemModelFactory.isControlSystem(expr)) {
      return SystemModelFactory.fromControlSystem("ControlSystem", expr, engine).build();
    }
    return SystemModelFunctions.get(expr, engine);
  }

  static boolean isModel(IExpr expr) {
    return expr.isString() || expr.isAST(S.SystemModel, 2)
        || SystemModelFactory.isControlSystem(expr);
  }

  /** Whether an expression can be simulated: a model or a surrogate of one. */
  static boolean isSimulated(IExpr expr) {
    return isModel(expr) || expr instanceof SurrogateDataExpr;
  }

  /** Whether an argument is an end time or a range <code>{tmin, tmax}</code>. */
  static boolean isRange(IExpr expr) {
    return expr.isRealResult()
        || expr.isList2() && expr.first().isRealResult() && expr.second().isRealResult();
  }

  /** The arguments after the model. */
  static final class Arguments {
    /** The variables, {@link F#NIL} if they aren't given. */
    IExpr variables = F.NIL;
    IExpr from = null;
    IExpr to = null;
    IExpr specification = F.CEmptyList;
    IExpr method = S.Automatic;

    /** @param position the position of the first argument after the variables */
    Arguments(IAST ast, int position) {
      for (int i = position; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg.isRuleAST()) {
          option(arg);
        } else if (arg.isAssociation()) {
          specification = arg;
        } else if (to == null && arg.isRealResult()) {
          from = F.C0;
          to = arg;
        } else if (to == null && arg.isList2() && arg.first().isRealResult()
            && arg.second().isRealResult()) {
          from = arg.first();
          to = arg.second();
        } else if (variables.isNIL() && to == null
            && (arg.isList() || arg.equals(S.All) || arg.equals(S.Automatic))) {
          variables = arg;
        } else {
          throw new ArgumentTypeException("unexpected argument: " + arg);
        }
      }
    }

    private void option(IExpr rule) {
      if (rule.first().equals(S.Method)) {
        method = rule.second();
      } else if (!rule.first().equals(S.InterpolationOrder)
          && !rule.first().equals(S.ProgressReporting)
          && !rule.first().equals(S.SystemModelProgressReporting)) {
        throw new ArgumentTypeException("not a known option: " + rule);
      }
      // the solutions are always continuous, and there is nothing to show of the progress
    }

    /**
     * The settings, or one for each value of a parameter or start value which is a list. A list for an
     * array is a single value.
     *
     * @param model <code>null</code> for a surrogate, which needs no method
     */
    List<Simulation.Settings> settings(SystemModel model, EvalEngine engine) {
      int[] count = {-1};
      forEachValue((kind, key, value) -> {
        if (isList(kind, key, value, model, engine)) {
          if (count[0] >= 0 && count[0] != value.argSize()) {
            throw new ArgumentTypeException("not lists of the same length: " + specification);
          }
          count[0] = value.argSize();
        }
      });
      IAST options = model == null ? F.CEmptyList : options(method, model, engine);
      List<Simulation.Settings> list = new ArrayList<>();
      for (int i = 1; i <= Math.abs(count[0]); i++) {
        int index = i;
        Simulation.Settings settings = new Simulation.Settings();
        settings.from = from;
        settings.to = to;
        settings.options = options;
        forEachValue((kind, key, value) -> {
          switch (kind) {
            case "ParameterValues" -> settings.parameterValues.put(key,
                isList(kind, key, value, model, engine) ? ((IAST) value).get(index) : value);
            case "InitialValues" -> settings.initialValues.put(key,
                isList(kind, key, value, model, engine) ? ((IAST) value).get(index) : value);
            default -> settings.inputs.put(key, value);
          }
        });
        list.add(settings);
      }
      return list;
    }

    /** Whether a value is a list with one value for each simulation, and not the one of an array. */
    private static boolean isList(String kind, IExpr key, IExpr value, SystemModel model,
        EvalEngine engine) {
      if (!value.isList() || kind.equals("Inputs")) {
        return false;
      }
      return model == null || ModelicaArrays.dimensions(value).length > SystemModelRegistry
          .of(engine).countDimensions(model, key, engine);
    }

    /**
     * Whether there is a list of simulations, which may have only one element.
     *
     * @param model <code>null</code> for a surrogate
     */
    boolean isSweep(SystemModel model, EvalEngine engine) {
      boolean[] result = new boolean[1];
      forEachValue(
          (kind, key, value) -> result[0] |= isList(kind, key, value, model, engine));
      return result[0];
    }

    private interface Consumer {
      void accept(String kind, IExpr key, IExpr value);
    }

    private void forEachValue(Consumer consumer) {
      SystemModelBuilder.forEachRule(specification, (kind, values) -> {
        String name = kind.isString() ? kind.toString() : "";
        if (!List.of("ParameterValues", "InitialValues", "Inputs").contains(name)) {
          throw new ArgumentTypeException("unknown specification: " + kind);
        }
        SystemModelBuilder.forEachRule(values, (key, value) -> consumer.accept(name, key, value));
      });
    }
  }

  // -------------------------------------------------------------------------------- methods

  /** The options for <code>NDSolve</code> for the option <code>Method</code> of a simulation. */
  private static IAST options(IExpr method, SystemModel model, EvalEngine engine) {
    IExpr name = method.isList() && method.argSize() > 0 ? method.first() : method;
    IAST suboptions =
        method.isList() && method.argSize() > 0 ? ((IAST) method).rest() : F.CEmptyList;
    if (name.isString() && name.toString().equals("NDSolve")) {
      return suboptions;
    }
    IASTAppendable options = F.ListAlloc();
    IExpr[] tolerance = {F.NIL};
    IExpr[] stepSize = {F.QQ(1, 1000)};
    SystemModelBuilder.forEachRule(suboptions, (key, value) -> {
      switch (key.toString()) {
        case "Tolerance" -> tolerance[0] = value;
        case "StepSize" -> stepSize[0] = value;
        case "InterpolationPoints" -> {
          // the solution isn't stored at given points
        }
        default -> throw new ArgumentTypeException("unknown setting of the method: " + key);
      }
    });
    String fixedStep = switch (name.toString()) {
      case "Automatic", "DASSL", "CVODES" -> null;
      case "Euler" -> "ExplicitEuler";
      case "Heun", "RungeKutta" -> "ExplicitRungeKutta";
      default -> throw new ArgumentTypeException("unknown method: " + method);
    };
    if (fixedStep != null) {
      IASTAppendable kind = F.ListAlloc(F.stringx(fixedStep));
      kind.append(F.Rule(F.stringx("DifferenceOrder"),
          name.toString().equals("Heun") ? F.C2 : F.C4));
      options.append(F.Rule(S.Method, F.List(F.stringx("FixedStep"),
          F.Rule(S.Method, fixedStep.equals("ExplicitEuler") ? kind.arg1() : kind))));
      options.append(F.Rule(F.symbol("StartingStepSize"), stepSize[0]));
      return options;
    }
    double limit = 1.0e-8;
    if (tolerance[0].isNIL() && model.experiment().containsKey("Tolerance")) {
      // a tolerance above the default one of NDSolve needs no change
      double given = Double.parseDouble(model.experiment().get("Tolerance"));
      if (given < limit) {
        tolerance[0] = F.num(given);
        // it is meant for an integration whose order grows with the accuracy
        options.append(Simulation.stiffGoal());
      }
    }
    if (tolerance[0].isPresent()) {
      double digits =
          tolerance[0].isRealResult() ? -Math.log10(tolerance[0].evalf()) : Double.NaN;
      if (!(digits > 0)) {
        throw new ArgumentTypeException("not a tolerance: " + tolerance[0]);
      }
      options.append(F.Rule(S.AccuracyGoal, F.num(digits)));
      options.append(F.Rule(S.PrecisionGoal, F.num(digits)));
    }
    return options;
  }

  // ------------------------------------------------------------------------------ functions

  /** Simulate a model. {@link F#NIL} if there is no solution. */
  static @AllowNIL IExpr simulate(IAST ast, EvalEngine engine) {
    return simulate(ast, false, engine);
  }

  /**
   * Simulate a model until the end of the time range or an event which terminates it. It is an
   * error if the solution breaks off before. {@link F#NIL} if there is no solution.
   */
  static @AllowNIL IExpr simulateWhole(IAST ast, EvalEngine engine) {
    return simulate(ast, true, engine);
  }

  /**
   * Simulate a model once until the end of the time range or an event which terminates it.
   *
   * @param variables the variables to store, {@link F#NIL} for all
   * @param interval the range of time, {@link F#NIL} for the one of the model
   */
  static SimulationDataExpr simulateWhole(IExpr system, @AllowNIL IExpr variables,
      @AllowNIL IExpr interval, IExpr specification, IExpr method, EvalEngine engine) {
    IASTAppendable call = F.ast(S.SystemModelSimulate);
    call.append(system);
    if (variables.isPresent()) {
      call.append(variables);
    }
    if (interval.isPresent()) {
      call.append(interval);
    }
    call.append(specification);
    call.append(F.Rule(S.Method, method));
    if (!(simulateWhole(call, engine) instanceof SimulationDataExpr simulation)) {
      throw new ArgumentTypeException("the model couldn't be simulated: " + specification);
    }
    return simulation;
  }

  /** The range of time of a model. */
  static IAST interval(IExpr system, EvalEngine engine) {
    return system instanceof SurrogateDataExpr surrogate ? surrogate.interval()
        : interval(model(system, engine), engine);
  }

  static IAST interval(SystemModel model, EvalEngine engine) {
    return Simulation.range(model.experiment(), new Simulation.Settings(), engine);
  }

  private static @AllowNIL IExpr simulate(IAST ast, boolean isWhole, EvalEngine engine) {
    Arguments arguments = new Arguments(ast, 2);
    if (ast.arg1() instanceof SurrogateDataExpr surrogate) {
      IASTAppendable simulations = F.ListAlloc();
      for (Simulation.Settings settings : arguments.settings(null, engine)) {
        simulations.append(surrogate.simulate(settings, engine));
      }
      return arguments.isSweep(null, engine) ? simulations : simulations.arg1();
    }
    SystemModel model = model(ast.arg1(), engine);
    SystemModelRegistry registry = SystemModelRegistry.of(engine);
    IASTAppendable results = F.ListAlloc();
    for (Simulation.Settings settings : arguments.settings(model, engine)) {
      // the settings are written into the flat model
      Simulation.Run run = Simulation.run(
          () -> new FlatModel(model, registry, settings.parameterValues, engine), settings,
          simulation -> simulation.run(arguments.variables), engine);
      IExpr result = run.result();
      if (result.isNIL()) {
        return F.NIL;
      }
      if (isWhole) {
        run.simulation().checkEnd(((SimulationDataExpr) result).interval());
      }
      results.append(result);
    }
    return arguments.isSweep(model, engine) ? results : results.arg1();
  }

  /**
   * <code>SystemModelSimulate(model, variables, {tmin, tmax}, <|...|>)</code>, where everything
   * after the model may be left out.
   */
  private static final class SystemModelSimulate extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      return isSimulated(ast.arg1()) ? simulate(ast, engine) : F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /** The properties and values <code>data("property")</code> of a simulation. */
  private static final class SystemModelSimulationData extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!(ast.head() instanceof SimulationDataExpr data)
          || ast.argSize() < 1 || ast.argSize() > 2) {
        return F.NIL;
      }
      IExpr result = data.apply(ast, engine);
      if (result.isNIL()) {
        throw new ArgumentTypeException(
            "not a property, variable or parameter of the simulation: " + ast.arg1());
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return null;
    }
  }

  /** <code>SystemModelParametricSimulate(model, variables, parameters, {tmin, tmax})</code>. */
  private static final class SystemModelParametricSimulate extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!isModel(ast.arg1())) {
        return F.NIL;
      }
      SystemModel model = model(ast.arg1(), engine);
      // the range of time stands before or after the parameters
      boolean isRangeFirst = ast.argSize() > 3 && isRange(ast.arg3());
      IExpr parameters = isRangeFirst ? ast.arg4() : ast.arg3();
      IAST rest = isRangeFirst ? ast.removeAtCopy(4) : ast.removeAtCopy(3);
      Arguments arguments = new Arguments(rest, 3);
      if (arguments.isSweep(model, engine)) {
        throw new ArgumentTypeException("a list of values isn't supported here: " + ast);
      }
      List<IExpr> names = new ArrayList<>();
      for (IExpr parameter : parameters.makeList()) {
        names.add(parameter);
      }
      Simulation.Settings settings = arguments.settings(model, engine).get(0);
      FlatModel flat =
          new FlatModel(model, SystemModelRegistry.of(engine), settings.parameterValues, names,
              engine);
      return new Simulation(flat, settings, names, engine)
          .parametric(ast.arg2());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_INFINITY;
    }

    private static final int[] ARGS_3_INFINITY = {3, Integer.MAX_VALUE};
  }

  /**
   * <code>SystemModelPlot(simulation, variables, {tmin, tmax}, options)</code>, where the first
   * argument may also be a list of simulations, a model, or a list of a model and the other
   * arguments of <code>SystemModelSimulate</code>. The element <code>{v, p, d}</code> of the
   * variables shows <code>v</code> and its bounds if the parameter <code>p</code> changes by the
   * part <code>d</code>.
   */
  private static final class SystemModelPlot extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr simulated = ast.arg1();
      if (isSimulated(simulated)) {
        simulated = simulate(F.unaryAST1(S.SystemModelSimulate, simulated), engine);
      } else if (simulated.isList() && simulated.argSize() > 0 && isSimulated(simulated.first())) {
        simulated = simulate((IAST) ((IAST) simulated).apply(S.SystemModelSimulate), engine);
      }
      if (simulated.isNIL()) {
        return F.NIL;
      }
      IAST simulations = simulated.makeList();
      if (simulations.isEmpty() || !simulations.forAll(s -> s instanceof SimulationDataExpr)) {
        return F.NIL;
      }
      IExpr variables = S.Automatic;
      IExpr range = F.NIL;
      IASTAppendable options = F.ListAlloc();
      for (int i = 2; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (arg.isRuleAST()) {
          options.append(arg);
        } else if (range.isNIL() && arg.isList2() && arg.first().isRealResult()
            && arg.second().isRealResult()) {
          range = arg;
        } else if (i == 2) {
          variables = arg;
        } else {
          throw new ArgumentTypeException("unexpected argument: " + arg);
        }
      }
      return plot(simulations, variables, range, options, engine);
    }

    private static IExpr value(SimulationDataExpr simulation, IExpr name, EvalEngine engine) {
      IExpr function = simulation.value(name, engine);
      if (function.isNIL()) {
        throw new ArgumentTypeException("not a variable of the simulation: " + name);
      }
      return function;
    }

    private static IExpr plot(IAST simulations, IExpr variables, @AllowNIL IExpr range,
        IASTAppendable options, EvalEngine engine) {
      IExpr t = FlatModel.newSymbol("t");
      IASTAppendable curves = F.ListAlloc();
      IASTAppendable legends = F.ListAlloc();
      double from = Double.POSITIVE_INFINITY;
      double to = Double.NEGATIVE_INFINITY;
      for (IExpr object : simulations) {
        SimulationDataExpr simulation = (SimulationDataExpr) object;
        IAST names = variables.equals(S.Automatic) ? simulation.plottedNames()
            : variables.equals(S.All)
                ? (IAST) simulation.apply(F.unaryAST1(simulation, F.stringx("VariableNames")),
                    engine)
                : variables.makeList();
        for (IExpr element : names) {
          boolean hasBounds = element.isList3() && element.last().isRealResult();
          IExpr name = hasBounds ? element.first() : element;
          IExpr function = value(simulation, name, engine);
          curves.append(F.unaryAST1(function, t));
          String label = name.toString();
          if (hasBounds) {
            IExpr parameter = value(simulation, element.second(), engine);
            IExpr slope =
                value(simulation, F.List(name, element.second()), engine);
            IExpr change =
                F.Times(element.last(), parameter, F.unaryAST1(slope, t));
            curves.append(F.Plus(F.unaryAST1(function, t), change));
            curves.append(F.Subtract(F.unaryAST1(function, t), change));
            legends.append(F.stringx(label));
            legends.append(F.stringx(label + " +"));
            legends.append(F.stringx(label + " -"));
            continue;
          }
          legends.append(F.stringx(simulations.isAST1() ? label
              : label + " (" + simulations.indexOf(object) + ")"));
        }
        from = Math.min(from, simulation.interval().arg1().evalf());
        to = Math.max(to, simulation.interval().arg2().evalf());
      }
      IASTAppendable plot = F.ast(S.Plot);
      plot.append(curves);
      plot.append(range.isPresent() ? F.List(t, range.first(), range.second())
          : F.List(t, F.num(from), F.num(to)));
      plot.appendArgs(options);
      if (!options.exists(o -> o.first().equals(S.PlotLegends))) {
        plot.append(F.Rule(S.PlotLegends, legends));
      }
      return engine.evaluate(plot);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private SimulationFunctions() {}
}
