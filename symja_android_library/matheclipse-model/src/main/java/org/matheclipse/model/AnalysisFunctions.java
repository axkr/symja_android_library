package org.matheclipse.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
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
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.SimulationFunctions.Arguments;

/** The functions which analyze models: equilibria, linear models, sensitivities, measurements. */
final class AnalysisFunctions {

  static void initialize() {
    S.FindSystemModelEquilibrium.setEvaluator(new FindSystemModelEquilibrium());
    S.SystemModelLinearize.setEvaluator(new SystemModelLinearize());
    S.SystemModelMeasurements.setEvaluator(new SystemModelMeasurements());
    S.SystemModelSimulateSensitivity.setEvaluator(new SystemModelSimulateSensitivity());
    S.SystemModelValidate.setEvaluator(new SystemModelValidate());
    S.SystemModelValidationData.setEvaluator(new SystemModelValidationData());
  }

  /** Gives new copies of the flat model, because the settings are written into it. */
  static Supplier<FlatModel> flat(SystemModel model, EvalEngine engine) {
    return flat(model, Map.of(), List.of(), engine);
  }

  /**
   * @param given the values of parameters on which the equations may depend
   * @param varied the parameters which should stay symbols in the equations
   */
  private static Supplier<FlatModel> flat(SystemModel model, Map<IExpr, IExpr> given,
      List<IExpr> varied, EvalEngine engine) {
    SystemModelRegistry registry = SystemModelRegistry.of(engine);
    return () -> new FlatModel(model, registry, given, varied, engine);
  }

  /** The arguments without the options at the end, which may only be the given ones. */
  static IAST withoutOptions(IAST ast, ISymbol... known) {
    int size = ast.size();
    while (size > 2 && ast.get(size - 1).isRuleAST()) {
      IExpr option = ast.get(size - 1).first();
      if (!List.of(known).contains(option)) {
        throw new ArgumentTypeException("not a known option: " + ast.get(size - 1));
      }
      size--;
    }
    return ast.copyUntil(size);
  }

  /**
   * <code>FindSystemModelEquilibrium(model, constraints, {states, inputs, outputs})</code>, where
   * the constraints <code>{x == v, ...}</code> and the start of the search may be left out.
   */
  private static final class FindSystemModelEquilibrium extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr model = engine.evaluate(ast.arg1());
      if (!SimulationFunctions.isModel(model)) {
        return F.NIL;
      }
      IASTAppendable evaluated = F.ast(ast.head());
      evaluated.append(model);
      for (int i = 2; i < ast.size(); i++) {
        evaluated.append(argument(ast.get(i), engine));
      }
      IAST arguments =
          withoutOptions(evaluated, S.ProgressReporting, S.SystemModelProgressReporting);
      LocalModel local =
          new LocalModel(flat(SimulationFunctions.model(model, engine), engine),
              new Simulation.Settings(), engine);
      Map<IExpr, IExpr> constraints = new LinkedHashMap<>();
      int position = 2;
      if (arguments.argSize() >= 2 && isConstraints(arguments.arg2())) {
        for (IExpr constraint : (IAST) arguments.arg2()) {
          constraints.put(constraint.first(), constraint.second());
        }
        position = 3;
      }
      if (arguments.argSize() > position) {
        throw new ArgumentTypeException("unexpected argument: " + arguments.get(position + 1));
      }
      if (arguments.argSize() == position) {
        IExpr start = arguments.get(position);
        if (!start.isList() || !((IAST) start).forAll(x -> x.isList())) {
          throw new ArgumentTypeException("not lists of variables and values: " + start);
        }
        ((IAST) start).forEach(group -> local.startFrom((IAST) group));
      }
      local.equilibrium(constraints);
      return local.values();
    }

    /**
     * An argument whose constraints <code>"x" == v</code> become rules, because a string is never
     * equal to a number.
     */
    private static IExpr argument(IExpr argument, EvalEngine engine) {
      return engine.evaluate(F.subst(argument, x -> x.isAST(S.Equal, 3) && x.first().isString()
          ? F.Rule(x.first(), x.second())
          : F.NIL));
    }

    private static boolean isConstraints(IExpr argument) {
      return argument.isList() && argument.argSize() > 0
          && ((IAST) argument).forAll(x -> x.isAST(S.Equal, 3) || x.isRuleAST());
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.HOLDALL);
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

  /** <code>SystemModelLinearize(model, point)</code>; the default point is an equilibrium. */
  private static final class SystemModelLinearize extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!SimulationFunctions.isModel(ast.arg1())) {
        return F.NIL;
      }
      IAST arguments = withoutOptions(ast, S.Method, S.ProgressReporting,
          S.SystemModelProgressReporting);
      if (arguments.argSize() > 2) {
        throw new ArgumentTypeException("unexpected argument: " + arguments.arg3());
      }
      IExpr point =
          arguments.argSize() == 2 ? arguments.arg2() : F.stringx("EquilibriumValues");
      IExpr first = point.isList() && point.argSize() > 0 ? point.first() : point;
      Supplier<FlatModel> flat = flat(SimulationFunctions.model(ast.arg1(), engine),
          first instanceof SimulationDataExpr simulation ? LocalModel.parameterValues(simulation)
              : Map.of(),
          List.of(), engine);
      LocalModel local = new LocalModel(flat,
          first instanceof SimulationDataExpr simulation ? LocalModel.settings(flat, simulation)
              : new Simulation.Settings(),
          engine);
      if (first instanceof SimulationDataExpr simulation) {
        local.take(simulation, time(point, simulation));
        local.derivatives();
      } else if (point.isString() && point.toString().equals("InitialValues")) {
        local.atStart();
      } else if (point.isString() && point.toString().equals("EquilibriumValues")) {
        local.equilibrium(Map.of());
      } else if (point.isList()) {
        local.given((IAST) point);
      } else {
        throw new ArgumentTypeException("not an operating point: " + point);
      }
      return local.linearize();
    }

    private static IExpr time(IExpr point, SimulationDataExpr simulation) {
      IExpr time = point.isList2() ? point.second() : F.stringx("StopTime");
      if (point.isList() && point.argSize() > 2) {
        throw new ArgumentTypeException("not an operating point: " + point);
      }
      if (time.isString()) {
        switch (time.toString()) {
          case "StartTime":
            return simulation.interval().arg1();
          case "StopTime":
            return simulation.interval().arg2();
          default:
        }
      }
      if (!time.isRealResult() || time.evalf() < simulation.interval().arg1().evalf()
          || time.evalf() > simulation.interval().arg2().evalf()) {
        throw new ArgumentTypeException("not a time of the simulation: " + time);
      }
      return time;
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

  /**
   * <code>SystemModelSimulateSensitivity(model, variables, {tmin, tmax}, {p, ...}, <|...|>)</code>,
   * where the variables, the range and the specification may be left out.
   */
  private static final class SystemModelSimulateSensitivity extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!SimulationFunctions.isModel(ast.arg1())) {
        return F.NIL;
      }
      // the last list are the parameters
      int position = ast.argSize();
      while (position > 1 && (ast.get(position).isRuleAST() || ast.get(position).isAssociation())) {
        position--;
      }
      if (position == 1 || !ast.get(position).isList() || ast.get(position).argSize() == 0
          || SimulationFunctions.isRange(ast.get(position))) {
        throw new ArgumentTypeException("no list of parameters: " + ast.last());
      }
      List<IExpr> parameters = new ArrayList<>();
      ((IAST) ast.get(position)).forEach(p -> parameters.add(p));
      SystemModel model = SimulationFunctions.model(ast.arg1(), engine);
      Arguments arguments = new Arguments(ast.removeAtCopy(position), 2);
      IASTAppendable results = F.ListAlloc();
      for (Simulation.Settings settings : arguments.settings(model, engine)) {
        IExpr result = new SensitivitySimulation(
            flat(model, settings.parameterValues, parameters, engine), settings, parameters, engine).run(arguments.variables);
        if (result.isNIL()) {
          return F.NIL;
        }
        results.append(result);
      }
      return arguments.isSweep(model, engine) ? results : results.arg1();
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }
  }

  /** <code>SystemModelMeasurements(system, property)</code>. */
  private static final class SystemModelMeasurements extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr system = ast.arg1();
      if (!SimulationFunctions.isModel(system) && !system.isAssociation()
          && !(system instanceof SimulationDataExpr)) {
        return F.NIL;
      }
      IAST arguments =
          withoutOptions(ast, S.Method, S.ProgressReporting, S.SystemModelProgressReporting, S.TargetUnits);
      if (arguments.argSize() > 2) {
        throw new ArgumentTypeException("unexpected argument: " + arguments.arg3());
      }
      IExpr method = S.Automatic;
      for (int i = arguments.size(); i < ast.size(); i++) {
        if (ast.get(i).first().equals(S.Method)) {
          method = ast.get(i).second();
        } else if (ast.get(i).first().equals(S.TargetUnits)
            && !ast.get(i).second().equals(S.None)) {
          throw new ArgumentTypeException("units aren't supported: " + ast.get(i));
        }
      }
      return new Measurements(method, engine).measure(system,
          arguments.argSize() == 2 ? arguments.arg2() : S.All);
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

  /** <code>SystemModelValidate(system, requirement, <|...|>, property)</code>. */
  private static final class SystemModelValidate extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr system = ast.arg1();
      if (!SimulationFunctions.isSimulated(system) && !(system instanceof SimulationDataExpr)) {
        return F.NIL;
      }
      IAST arguments =
          withoutOptions(ast, S.Method, S.ProgressReporting, S.SystemModelProgressReporting,
              S.SamplingPeriod);
      if (arguments.argSize() < 2) {
        return F.NIL;
      }
      IExpr method = S.Automatic;
      IExpr period = S.Automatic;
      for (int i = arguments.size(); i < ast.size(); i++) {
        if (ast.get(i).first().equals(S.Method)) {
          method = ast.get(i).second();
        } else if (ast.get(i).first().equals(S.SamplingPeriod)) {
          period = ast.get(i).second();
        }
      }
      IExpr specification = F.CEmptyList;
      int position = 3;
      if (arguments.argSize() >= position && arguments.get(position).isAssociation()) {
        specification = arguments.get(position++);
      }
      if (arguments.argSize() > position) {
        throw new ArgumentTypeException("unexpected argument: " + arguments.get(position + 1));
      }
      ValidationDataExpr result =
          new Validation(arguments.arg2(), specification,
              new Sampling(method, period, engine), engine).run(system);
      return arguments.argSize() == position
          ? property(result, F.List(arguments.get(position)), engine)
          : result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }
  }

  private static IExpr property(ValidationDataExpr data, IAST arguments, EvalEngine engine) {
    IExpr result = data.apply(arguments, engine);
    if (result.isNIL()) {
      throw new ArgumentTypeException("not a property of the validation: " + arguments.arg1());
    }
    return result;
  }

  /** The properties <code>data("property")</code> of a validation. */
  private static final class SystemModelValidationData extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!(ast.head() instanceof ValidationDataExpr data) || ast.argSize() < 1
          || ast.argSize() > 2) {
        return F.NIL;
      }
      return property(data, ast, engine);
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

  private AnalysisFunctions() {}
}
