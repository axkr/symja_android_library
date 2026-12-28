package org.matheclipse.model;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModelFactory.Smoothness;

/**
 * The functions which create, inspect and change models. An input which has no Modelica form
 * prints a message with the reason and stays unevaluated.
 */
final class SystemModelFunctions {

  static void initialize() {
    S.ConnectSystemModelComponents.setEvaluator(new ConnectSystemModelComponents());
    S.CreateDataSystemModel.setEvaluator(new CreateDataSystemModel());
    S.CreateSystemModel.setEvaluator(new CreateSystemModel());
    S.SetSystemModel.setEvaluator(new SetSystemModel());
    S.SystemModel.setEvaluator(new SystemModelObject());
    S.SystemModels.setEvaluator(new SystemModels());
  }

  /** The loaded model of <code>SystemModel("name")</code> or <code>"name"</code>, or null. */
  static SystemModel find(IExpr expr, EvalEngine engine) {
    IExpr name = expr.isAST(S.SystemModel, 2) ? expr.first() : expr;
    return name.isString() ? SystemModelRegistry.of(engine).find(name.toString()) : null;
  }

  static SystemModel get(IExpr expr, EvalEngine engine) {
    SystemModel model = find(expr, engine);
    if (model == null) {
      throw new ArgumentTypeException("not a loaded model: " + expr);
    }
    return model;
  }

  /**
   * The arguments of a function which creates a model: an optional name in front, and options at
   * the end.
   */
  private static final class Arguments {
    final String name;
    IAST rest;

    /** @param minimum the number of arguments after which a string in front is a name */
    Arguments(IAST ast, int minimum) {
      if (ast.argSize() > minimum && ast.arg1().isString()) {
        name = SystemModelBuilder.checkModelName(ast.arg1().toString());
        rest = ast.rest();
      } else {
        name = null;
        rest = ast;
      }
    }

    /** Remove an option from the end. */
    IExpr option(IExpr symbol, IExpr defaultValue) {
      for (int i = rest.argSize(); i > 1 && rest.get(i).isRuleAST(); i--) {
        if (rest.get(i).first().equals(symbol)) {
          IExpr value = rest.get(i).second();
          rest = rest.removeAtCopy(i);
          return value;
        }
      }
      return defaultValue;
    }

    /** The argument at a position, which must be the last one. */
    void checkEnd(int position) {
      if (rest.argSize() > position) {
        throw new ArgumentTypeException("unexpected argument: " + rest.get(position + 1));
      }
    }
  }

  /** Create a model, load it and give its <code>SystemModel("name")</code> object. */
  private static IExpr load(String name, Function<String, SystemModel> create,
      EvalEngine engine) {
    SystemModelRegistry registry = SystemModelRegistry.of(engine);
    // the name is generated only after the input turned out to be valid
    SystemModel model = create.apply(name == null ? "Model" : name);
    if (name == null) {
      SystemModel.Parts parts = new SystemModel.Parts(model);
      parts.name = registry.generateName();
      model = parts.build();
    }
    registry.put(model);
    return SystemModelProperties.reference(model);
  }

  /** The rules whose left-hand side is a string, or the ones where it isn't. */
  private static IAST rules(IExpr rules, boolean stringKeys) {
    IASTAppendable list = F.ListAlloc();
    SystemModelBuilder.forEachRule(rules, (key, value) -> {
      if (key.isString() == stringKeys) {
        list.append(F.Rule(key, value));
      }
    });
    return list;
  }

  private static void noExtendsModels(IExpr value) {
    if (!value.isEmptyList() && !value.equals(S.None)) {
      throw new ArgumentTypeException(
          "a model which extends another one isn't supported: " + value);
    }
  }

  private static void noAssets(Arguments arguments) {
    IExpr location = arguments.option(S.GeneratedAssetLocation, S.None);
    if (!location.equals(S.None) && !location.equals(S.Automatic)) {
      throw new ArgumentTypeException("the location of assets can't be set: " + location);
    }
  }

  /**
   * <code>CreateSystemModel("name", equations, t, types, specification)</code> and
   * <code>CreateSystemModel("name", system, types, specification)</code>.
   */
  private static final class CreateSystemModel extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      Arguments arguments = new Arguments(ast, 1);
      noAssets(arguments);
      IAST args = arguments.rest;
      IExpr system = args.arg1();
      boolean isControlSystem = SystemModelFactory.isControlSystem(system);
      if (!isControlSystem && (args.argSize() < 2 || !isEquations(system))) {
        return F.NIL;
      }
      return load(arguments.name, name -> {
        SystemModelBuilder builder =
            isControlSystem ? SystemModelFactory.fromControlSystem(name, system, engine)
                : new SystemModelBuilder(name, system, args.arg2());
        int position = isControlSystem ? 2 : 3;
        if (position <= args.argSize() && isTypes(args.get(position))) {
          builder.types(args.get(position++));
        }
        IASTAppendable changes = F.ListAlloc();
        if (position <= args.argSize()) {
          SystemModelBuilder.forEachRule(args.get(position), (key, value) -> {
            switch (key.toString()) {
              case "ParameterValues" -> builder.parameterValues(rules(value, false));
              case "InitialValues" -> builder.initialValues(rules(value, false));
              case "DiscreteVariables" -> builder.discreteVariables(value);
              case "SimulationSettings" -> builder.simulationSettings(value);
              case "ExtendsModels" -> noExtendsModels(value);
              default -> throw new ArgumentTypeException("unknown specification: " + key);
            }
            if (key.toString().endsWith("Values")) {
              // a string is the Modelica name, which is known once the model is built
              changes.append(F.Rule(key, rules(value, true)));
            }
          });
          position++;
        }
        arguments.checkEnd(position - 1);
        return SystemModelEditor.change(builder.build(), changes);
      }, engine);
    }

    private static boolean isEquations(IExpr system) {
      return system.isList() || system.isAnd() || system.isAST(S.Equal)
          || system.isAST(S.WhenEvent);
    }

    private static boolean isTypes(IExpr expr) {
      return expr.isAST(S.Element, 3)
          || expr.isList() && ((IAST) expr).forAll(x -> x.isAST(S.Element, 3));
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
   * <code>CreateDataSystemModel("name", data, "specification")</code> and
   * <code>CreateDataSystemModel("name", function, tmin, tmax)</code>.
   */
  private static final class CreateDataSystemModel extends AbstractFunctionEvaluator {

    /** The number of intervals a function is sampled with by default. */
    private static final int INTERVALS = 100;

    /** The most samples of a function. */
    private static final int MAX_SAMPLES = 100_000;

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      Arguments arguments = new Arguments(ast, 1);
      noAssets(arguments);
      IExpr order = arguments.option(S.InterpolationOrder, S.Automatic);
      IExpr period = arguments.option(S.SamplingPeriod, S.Automatic);
      if (!period.equals(S.Automatic) && !(period.isRealResult() && period.evalf() > 0)) {
        throw new ArgumentTypeException("not a sampling period: " + period);
      }
      IAST args = arguments.rest;
      IExpr data = args.arg1();
      if (args.argSize() == 3 && !args.arg2().isString()) {
        IAST samples =
            samples(data, args.arg2(), args.arg3(), period.equals(S.Automatic) ? null : period,
                engine);
        return load(arguments.name, name -> SystemModelFactory.fromData(name, samples,
            smoothness(order, 3), true), engine);
      }
      arguments.checkEnd(2);
      String specification = args.argSize() == 2 ? args.arg2().toString() : "Time";
      if (!specification.equals("Time") && !specification.equals("1D")) {
        throw new ArgumentTypeException("not a supported data specification: " + args.arg2());
      }
      int defaultOrder = 1;
      IExpr table = data;
      if (data.isAST(S.TimeSeries) || data.isAST(S.TemporalData)) {
        table = engine.evaluate(F.Normal(data));
      } else if (data.head().equals(S.InterpolatingFunction)) {
        table = grid(data, engine);
        defaultOrder = 3;
      } else if (!data.isList()) {
        return F.NIL;
      } else if (data.isMatrix(false) == null) {
        IExpr step = period.equals(S.Automatic) ? F.C1 : period;
        IASTAppendable rows = F.ListAlloc(data.argSize());
        for (IExpr value : (IAST) data) {
          rows.append(F.List(engine.evaluate(F.Times(F.ZZ(rows.argSize()), step)), value));
        }
        table = rows;
      }
      final IExpr matrix = table;
      final int automatic = defaultOrder;
      return load(arguments.name, name -> SystemModelFactory.fromData(name, matrix,
          smoothness(order, automatic), specification.equals("Time")), engine);
    }

    private static Smoothness smoothness(IExpr order, int automatic) {
      int n = order.equals(S.Automatic) ? automatic : order.toIntDefault();
      if (n < 0) {
        throw new ArgumentTypeException("not an interpolation order: " + order);
      }
      return n == 0 ? Smoothness.ConstantSegments
          : n == 1 ? Smoothness.LinearSegments : Smoothness.ContinuousDerivative;
    }

    private static IAST samples(IExpr function, IExpr from, IExpr to, IExpr period,
        EvalEngine engine) {
      double start = from.isRealResult() ? from.evalf() : Double.NaN;
      double end = to.isRealResult() ? to.evalf() : Double.NaN;
      double step = period == null ? (end - start) / INTERVALS : period.evalf();
      double intervals = Math.ceil((end - start) / step - 1.0e-9);
      if (!(start < end) || !(intervals < MAX_SAMPLES)) {
        throw new ArgumentTypeException("not a range of samples: " + F.List(from, to));
      }
      IASTAppendable rows = F.ListAlloc((int) intervals + 1);
      for (int i = 0; i <= intervals; i++) {
        engine.checkTimeLimit();
        double t = i == intervals ? end : start + i * step;
        IExpr value = engine.evalN(F.unaryAST1(function, F.num(t)));
        rows.append(F.List(F.num(t), value));
      }
      return rows;
    }

    /** The points and values an interpolating function was made from. */
    private static IExpr grid(IExpr function, EvalEngine engine) {
      IExpr points = engine.evaluate(F.unaryAST1(S.InterpolatingFunctionGrid, function));
      if (!points.isList()) {
        throw new ArgumentTypeException("not an interpolating function of the time");
      }
      return ((IAST) points).map(p -> {
        IExpr point = p.isList1() ? p.first() : p;
        return F.List(point, engine.evaluate(F.unaryAST1(function, point)));
      });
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

  /** <code>ConnectSystemModelComponents("name", components, connections, specification)</code>. */
  private static final class ConnectSystemModelComponents extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      Arguments arguments = new Arguments(ast, 2);
      noAssets(arguments);
      // the layout of the diagram, which has no meaning for the source code
      arguments.option(S.GraphLayout, S.Automatic);
      IAST args = arguments.rest;
      if (args.argSize() < 2 || !args.arg1().isList() || !args.arg2().isList()) {
        return F.NIL;
      }
      arguments.checkEnd(3);
      IAST components = ((IAST) args.arg1()).map(component -> {
        if (!component.isAST(S.Element, 3)) {
          return component;
        }
        SystemModel model = find(component.second(), engine);
        return model == null ? component
            : F.Element(component.first(), F.stringx(model.name()));
      });
      return load(arguments.name, name -> {
        SystemModel model =
            SystemModelFactory.fromComponents(name, components, args.arg2());
        IASTAppendable changes = F.ListAlloc();
        if (args.argSize() == 3) {
          SystemModelBuilder.forEachRule(args.arg3(), (key, value) -> {
            switch (key.toString()) {
              case "ParameterValues", "InitialValues", "SimulationSettings" -> changes
                  .append(F.Rule(key, value));
              case "ExtendsModels" -> noExtendsModels(value);
              default -> throw new ArgumentTypeException("unknown specification: " + key);
            }
          });
        }
        return SystemModelEditor.change(model, changes);
      }, engine);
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

  /**
   * <code>SystemModel("name")</code> is a loaded model,
   * <code>SystemModel("name")("property")</code> and <code>SystemModel("name", "property")</code>
   * a property of it, and <code>SystemModel("name", rules)</code> a changed copy.
   */
  private static final class SystemModelObject extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.head().isAST()) {
        IAST object = (IAST) ast.head();
        return object.isAST(S.SystemModel, 2) && ast.argSize() >= 1
            ? property(object.arg1(), ast.arg1(), ast.argSize() == 2 ? ast.arg2() : F.NIL, ast,
                engine)
            : F.NIL;
      }
      IExpr name = ast.arg1();
      if (ast.isAST1()) {
        if (name.isAST(S.SystemModel, 2)) {
          return name;
        }
        SystemModel model = find(name, engine);
        // a shortened or former name becomes the full name
        return model == null || model.name().equals(name.toString()) ? F.NIL
            : SystemModelProperties.reference(model);
      }
      IExpr specification = ast.arg2();
      if (specification.isAssociation() || specification.isRuleAST()
          || specification.isList() && !specification.isEmptyList()
              && ((IAST) specification).forAll(x -> x.isRuleAST())) {
        SystemModel original = get(name, engine);
        SystemModel copy = SystemModelEditor.change(original, specification);
        SystemModelRegistry registry = SystemModelRegistry.of(engine);
        boolean isNamed = !copy.name().equals(original.name());
        if (isNamed && registry.find(copy.name()) != null
            && registry.find(copy.name()).name().equals(copy.name())) {
          throw new ArgumentTypeException("there is already a model " + copy.name());
        }
        copy = registry.copy(original.name(), copy,
            isNamed ? copy.name() : registry.generateName());
        registry.put(copy);
        return SystemModelProperties.reference(copy);
      }
      return property(name, specification, ast.argSize() == 3 ? ast.arg3() : F.NIL, ast, engine);
    }

    /**
     * @param property the name of a property, or a list of the name and a string pattern
     * @param time the independent variable, <code>F.NIL</code> for the default
     */
    private static @AllowNIL IExpr property(IExpr model, IExpr property, IExpr time, IAST ast,
        EvalEngine engine) {
      boolean hasPattern = property.isList2();
      IExpr name = hasPattern ? property.first() : property;
      if (!name.isString() || time.isPresent() && !time.isVariable()) {
        return F.NIL;
      }
      SystemModelProperties properties = new SystemModelProperties(get(model, engine),
          SystemModelRegistry.of(engine), time, engine);
      IExpr value = hasPattern ? properties.get(name.toString(), property.second())
          : properties.get(name.toString());
      if (value.isNIL()) {
        // `1` is not a known property or size specification for `2`. ...
        return Errors.printMessage(S.SystemModel, "notprop", F.list(name, S.SystemModel), engine);
      }
      return value;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ast.head().isAST() ? null : ARGS_1_3;
    }
  }

  /** <code>SystemModels(pattern, "kind")</code> - the loaded models. */
  private static final class SystemModels extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IASTAppendable result = F.ListAlloc();
      List<SystemModel> models = SystemModelRegistry.of(engine).models();
      if (ast.argSize() > 0 && ast.arg1().toString().startsWith("Modelica")) {
        // the components of the library are only listed if they are asked for
        Set<String> names = new HashSet<>();
        models.forEach(model -> names.add(model.name()));
        LibraryModels.models().stream().filter(model -> !names.contains(model.name()))
            .forEach(models::add);
      }
      for (SystemModel model : models) {
        boolean isKind = ast.argSize() < 2
            || SystemModelProperties.matches(model.specialization(), ast.arg2(), engine);
        if (isKind && (ast.argSize() < 1
            || SystemModelProperties.matches(model.name(), ast.arg1(), engine))) {
          result.append(SystemModelProperties.reference(model));
        }
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  /** <code>SetSystemModel(model, rules)</code> - change a model in place. */
  private static final class SetSystemModel extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      SystemModel model = get(ast.arg1(), engine);
      SystemModel changed = SystemModelEditor.change(model, ast.arg2());
      SystemModelRegistry.of(engine).replace(model.name(), changed);
      return SystemModelProperties.reference(changed);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private SystemModelFunctions() {}
}
