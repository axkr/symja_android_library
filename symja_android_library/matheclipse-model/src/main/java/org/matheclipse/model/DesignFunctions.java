package org.matheclipse.model;

import java.util.Locale;
import java.util.Map;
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

/**
 * The functions which fit, approximate and control models, or show the influence of uncertain
 * values.
 */
final class DesignFunctions {

  static void initialize() {
    S.ConnectSystemModelController.setEvaluator(new ConnectSystemModelController());
    S.SystemModelCalibrate.setEvaluator(new SystemModelCalibrate());
    S.SystemModelExamples.setEvaluator(new SystemModelExamples());
    S.SystemModelReliability.setEvaluator(new SystemModelReliability());
    S.SystemModelSurrogate.setEvaluator(new SystemModelSurrogate());
    S.SystemModelSurrogateTrain.setEvaluator(new SystemModelSurrogateTrain());
    S.SystemModelUncertaintyPlot.setEvaluator(new SystemModelUncertaintyPlot());
  }

  private abstract static class Evaluator extends AbstractFunctionEvaluator {
    private final int[] argumentSize;

    Evaluator(int[] argumentSize) {
      this.argumentSize = argumentSize;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return argumentSize;
    }
  }

  /** The number of arguments before the options at the end. */
  private static int argumentCount(IAST ast) {
    int count = ast.argSize();
    while (count > 1 && ast.get(count).isRuleAST()) {
      count--;
    }
    return count;
  }

  private static boolean isProgress(IExpr option) {
    return option.equals(S.ProgressReporting) || option.equals(S.SystemModelProgressReporting);
  }

  private static void checkCount(IAST ast, int count, int most) {
    if (count > most) {
      throw new ArgumentTypeException("unexpected argument: " + ast.get(most + 1));
    }
  }

  /** The value of a property, or the list of the values of several ones. */
  private interface Properties {
    @AllowNIL
    IExpr get(String name);
  }

  private static IExpr properties(IExpr key, Properties properties) {
    if (key.isList()) {
      return ((IAST) key).map(k -> properties(k, properties));
    }
    IExpr value = key.isString() ? properties.get(key.toString()) : F.NIL;
    if (value.isNIL()) {
      throw new ArgumentTypeException("not a property: " + key);
    }
    return value;
  }

  // -------------------------------------------------------------------------- the functions

  /** <code>ConnectSystemModelController("name", model, controller)</code>. */
  private static final class ConnectSystemModelController extends Evaluator {
    ConnectSystemModelController() {
      super(ARGS_2_3);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      boolean hasName = ast.argSize() == 3;
      if (hasName && !ast.arg1().isString()) {
        return F.NIL;
      }
      IExpr plant = hasName ? ast.arg2() : ast.arg1();
      if (!SimulationFunctions.isModel(plant)) {
        return F.NIL;
      }
      SystemModelRegistry registry = SystemModelRegistry.of(engine);
      SystemModel model = SimulationFunctions.model(plant, engine);
      String name = hasName ? SystemModelBuilder.checkModelName(ast.arg1().toString())
          : registry.generateName();
      boolean isNew = plant.isAST(S.StateSpaceModel) || plant.isAST(S.TransferFunctionModel);
      if (isNew) {
        SystemModel.Parts parts = new SystemModel.Parts(model);
        parts.name = name + "_plant";
        model = parts.build();
      }
      return SystemModelProperties
          .reference(new Controller(name, model, isNew, ast.last(), engine).connect());
    }
  }

  /** <code>SystemModelCalibrate(data, model, parameters, specification, "property")</code>. */
  private static final class SystemModelCalibrate extends Evaluator {
    SystemModelCalibrate() {
      super(ARGS_3_INFINITY);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr system = ast.arg2();
      if (!SimulationFunctions.isModel(system.isList2() ? system.first() : system)) {
        return F.NIL;
      }
      int count = argumentCount(ast);
      IExpr specification = F.CEmptyList;
      int position = 4;
      if (count >= position && ast.get(position).isAssociation()) {
        specification = ast.get(position++);
      }
      checkCount(ast, count, position);
      IASTAppendable options = F.ListAlloc();
      for (int i = count + 1; i < ast.size(); i++) {
        options.append(ast.get(i));
      }
      Calibration calibration =
          new Calibration(ast.arg1(), system, ast.arg3(), specification, options, engine).run();
      return count == position ? properties(ast.get(position), calibration::property)
          : calibration.calibratedModel();
    }
  }

  /** <code>SystemModelExamples("Models", pattern)</code>. */
  private static final class SystemModelExamples extends Evaluator {
    SystemModelExamples() {
      super(ARGS_0_2);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.argSize() > 0 && !ast.arg1().toString().equals("Models")) {
        return F.NIL;
      }
      SystemModelRegistry registry = SystemModelRegistry.of(engine);
      IASTAppendable result = F.ListAlloc();
      for (String name : ExampleModels.names()) {
        if (ast.argSize() < 2 || SystemModelProperties.matches(name, ast.arg2(), engine)) {
          result.append(SystemModelProperties.reference(registry.find(name)));
        }
      }
      return result;
    }
  }

  /** <code>SystemModelReliability(model, "Components")</code>. */
  private static final class SystemModelReliability extends Evaluator {
    SystemModelReliability() {
      super(ARGS_1_2);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!SimulationFunctions.isModel(ast.arg1())) {
        return F.NIL;
      }
      SystemModel model = SimulationFunctions.model(ast.arg1(), engine);
      Reliability reliability = new Reliability(SystemModelRegistry.of(engine), engine);
      if (ast.argSize() == 1) {
        IExpr distribution = reliability.distribution(model);
        return distribution.isPresent() ? distribution : F.Missing("NotAvailable");
      }
      String property = ast.arg2().toString();
      boolean hasRules = property.equals("ComponentRules");
      if (!hasRules && !property.equals("Components")) {
        throw new ArgumentTypeException("not a property: " + ast.arg2());
      }
      IASTAppendable result = F.ListAlloc();
      Map<String, IExpr> components = reliability.components(model);
      components.forEach((name, lifetime) -> result
          .append(hasRules ? F.Rule(F.stringx(name), lifetime) : F.stringx(name)));
      return result;
    }
  }

  /**
   * The properties <code>surrogate("property")</code>, and the function of the time
   * <code>surrogate({p1, ...})</code> for values of the parameters.
   */
  private static final class SystemModelSurrogate extends Evaluator {
    SystemModelSurrogate() {
      super(null);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!(ast.head() instanceof SurrogateDataExpr surrogate) || ast.argSize() != 1) {
        return F.NIL;
      }
      IExpr key = ast.arg1();
      if (key.isNonEmptyList() && ((IAST) key).forAll(IExpr::isRealResult)) {
        return surrogate.functions((IAST) key);
      }
      IExpr result = surrogate.apply(key, engine);
      if (result.isNIL()) {
        throw new ArgumentTypeException("not a property of the surrogate: " + key);
      }
      return result;
    }
  }

  /** <code>SystemModelSurrogateTrain(model, specification, "property")</code>. */
  private static final class SystemModelSurrogateTrain extends Evaluator {
    SystemModelSurrogateTrain() {
      super(ARGS_2_INFINITY);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!SimulationFunctions.isModel(ast.arg1()) || !ast.arg2().isAssociation()) {
        return F.NIL;
      }
      int count = argumentCount(ast);
      checkCount(ast, count, 3);
      IExpr method = S.Automatic;
      IExpr validation = S.Automatic;
      for (int i = count + 1; i < ast.size(); i++) {
        IExpr value = ast.get(i).second();
        // some of the options have no built-in symbol
        switch (ast.get(i).first().toString().toLowerCase(Locale.ROOT)) {
          case "method" -> method = value;
          case "validationset" -> validation = value;
          case "progressreporting", "systemmodelprogressreporting" -> {
            // there is nothing to show
          }
          default -> throw new ArgumentTypeException("not a known option: " + ast.get(i));
        }
      }
      SurrogateDataExpr result = new Surrogate(ast.arg2(), validation,
          new Sampling(method, S.Automatic, engine), engine).train(ast.arg1());
      return count == 3 ? properties(ast.arg3(), name -> result.apply(F.stringx(name), engine))
          : result;
    }
  }

  /** <code>SystemModelUncertaintyPlot(model, specification, options)</code>. */
  private static final class SystemModelUncertaintyPlot extends Evaluator {
    SystemModelUncertaintyPlot() {
      super(ARGS_2_INFINITY);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!SimulationFunctions.isSimulated(ast.arg1()) || !ast.arg2().isAssociation()) {
        return F.NIL;
      }
      checkCount(ast, argumentCount(ast), 2);
      IExpr method = S.Automatic;
      IExpr period = S.Automatic;
      boolean isAssociation = false;
      IASTAppendable options = F.ListAlloc();
      for (int i = 3; i < ast.size(); i++) {
        IExpr key = ast.get(i).first();
        IExpr value = ast.get(i).second();
        if (key.equals(S.SamplingPeriod)) {
          period = value;
        } else if (key.equals(S.PlotLayout)) {
          isAssociation = value.toString().equals("Association");
          if (!isAssociation && !value.equals(S.Automatic)) {
            throw new ArgumentTypeException("not a supported layout: " + value);
          }
        } else if (key.equals(S.Method)) {
          IExpr[] simulation = {value.isAssociation() ? S.Automatic : value};
          if (value.isAssociation()) {
            SystemModelBuilder.forEachRule(value, (name, m) -> {
              switch (name.toString()) {
                case "SimulationMethod" -> simulation[0] = m;
                case "PlotMethod" -> options.append(F.Rule(S.Method, m));
                default -> throw new ArgumentTypeException("not a known method: " + name);
              }
            });
          }
          method = simulation[0];
        } else if (key.equals(S.TargetUnits)) {
          throw new ArgumentTypeException("units aren't supported: " + ast.get(i));
        } else if (!isProgress(key)) {
          options.append(ast.get(i));
        }
      }
      Map<String, IExpr> plots =
          new UncertaintyPlot(ast.arg2(), new Sampling(method, period, engine), engine)
              .plot(ast.arg1(), options);
      if (isAssociation) {
        IASTAppendable rules = F.ListAlloc();
        plots.forEach((name, plot) -> rules.append(F.Rule(F.stringx(name), plot)));
        return F.assoc(rules);
      }
      IASTAppendable list = F.ListAlloc();
      plots.values().forEach(list::append);
      return list.isAST1() ? list.arg1() : F.unaryAST1(S.Column, list);
    }
  }

  private static final int[] ARGS_3_INFINITY = {3, Integer.MAX_VALUE};

  private DesignFunctions() {}
}
