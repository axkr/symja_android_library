package org.matheclipse.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ASTFunctionDataExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModelFactory.Smoothness;

/**
 * The surrogate <code>SystemModelSurrogate(...)</code> of a model: each output is a sum of
 * polynomials of the parameters whose coefficients are tables of the time.
 */
public final class SurrogateDataExpr extends ASTFunctionDataExpr {

  private static final long serialVersionUID = 1L;

  private static final int NAME = 1, OUTPUTS = 2, KEYS = 3, DEGREES = 4, TIMES = 5,
      COEFFICIENTS = 6, ERRORS = 7;

  /** The measures of the error, in the order of the part {@link #ERRORS}. */
  static final List<String> ERROR_NAMES = List.of("MAE", "RMSE", "RRMSE");

  private static final String[] PROPERTIES = {"InputModelName", "MAE", "MAEPlot", "Outputs",
      "ParameterRanges", "ParametricFunction", "Properties", "RMSE", "RMSEPlot", "RRMSE",
      "RRMSEPlot", "SimulationInterval", "SystemModel"};

  /** For the deserialization. */
  public SurrogateDataExpr() {
    super(S.SystemModelSurrogate, F.CEmptyList);
  }

  /**
   * @param name the name of the model
   * @param outputs the names of the outputs
   * @param keys for each parameter <code>{kind, key, min, max}</code>
   * @param degrees for each polynomial the degrees of the parameters
   * @param coefficients for each output the coefficients of the polynomials at the times
   * @param errors for each measure the errors of the outputs
   */
  SurrogateDataExpr(IStringX name, IAST outputs, IAST keys, IAST degrees, IAST times,
      IAST coefficients, IAST errors) {
    super(S.SystemModelSurrogate,
        F.List(name, outputs, keys, degrees, times, coefficients, errors));
  }

  private SurrogateDataExpr(IAST data) {
    super(S.SystemModelSurrogate, data);
  }

  private IAST part(int position) {
    return (IAST) toData().get(position);
  }

  IAST interval() {
    return F.List(part(TIMES).arg1(), part(TIMES).last());
  }

  /** The polynomial number <code>i</code> as an expression of the parameters. */
  private IExpr polynomial(int i, List<IExpr> parameters, EvalEngine engine) {
    IASTAppendable product = F.TimesAlloc(parameters.size());
    IAST degrees = (IAST) part(DEGREES).get(i);
    for (int k = 1; k < degrees.size(); k++) {
      if (!degrees.get(k).isZero()) {
        IAST key = (IAST) part(KEYS).get(k);
        double min = key.arg3().evalf();
        double max = key.arg4().evalf();
        IExpr x = F.Times(F.num(2 / (max - min)),
            F.Plus(parameters.get(k - 1), F.num(-(min + max) / 2)));
        product.append(engine.evaluate(F.ChebyshevT(degrees.get(k), x)));
      }
    }
    return product.isEmpty() ? F.C1 : product.oneIdentity1();
  }

  /** An output as a function of the time for numerical values of the parameters. */
  private IExpr output(int number, double[] parameters) {
    IAST coefficients = (IAST) part(COEFFICIENTS).get(number);
    double[] basis = Surrogate.basis(parameters, degrees());
    double[][] rows = new double[part(TIMES).argSize()][2];
    for (int j = 0; j < rows.length; j++) {
      rows[j][0] = part(TIMES).get(j + 1).evalf();
      for (int i = 0; i < basis.length; i++) {
        rows[j][1] += basis[i] * ((IAST) coefficients.get(i + 1)).get(j + 1).evalf();
      }
    }
    IExpr t = FlatModel.newSymbol("t");
    return F.Function(F.List(t),
        new TableSignal(Smoothness.ContinuousDerivative, rows).signal(0, t));
  }

  /** The function of the time for all values of the parameters, or a list for several outputs. */
  IExpr functions(IAST values) {
    if (values.argSize() != part(KEYS).argSize()) {
      throw new ArgumentTypeException(
          "not a value for each of the " + part(KEYS).argSize() + " parameters: " + values);
    }
    double[] scaled = scaled(values.toDoubleVector());
    IAST functions = F.mapRange(1, part(OUTPUTS).size(), i -> output(i, scaled));
    return functions.isAST1() ? functions.arg1() : functions;
  }

  private int[][] degrees() {
    int[][] result = new int[part(DEGREES).argSize()][];
    for (int i = 0; i < result.length; i++) {
      result[i] = ((IAST) part(DEGREES).get(i + 1)).toIntVector();
    }
    return result;
  }

  /** The values of the parameters, relative to the ranges <code>-1 .. 1</code>. */
  private double[] scaled(double[] values) {
    double[] result = new double[values.length];
    for (int k = 0; k < values.length; k++) {
      IAST key = (IAST) part(KEYS).get(k + 1);
      double min = key.arg3().evalf();
      double max = key.arg4().evalf();
      double x = (2 * values[k] - min - max) / (max - min);
      // a polynomial grows quickly outside of the range it was fitted in
      if (!(Math.abs(x) <= 1 + 1.0e-9)) {
        throw new ArgumentTypeException("the value " + values[k] + " of " + key.arg2()
            + " is outside of the range " + F.List(key.arg3(), key.arg4()) + " of the surrogate");
      }
      result[k] = x;
    }
    return result;
  }

  // -------------------------------------------------------------------------- the simulation

  /**
   * The values of the outputs for given values of the parameters.
   *
   * @param settings the values of the parameters, the other ones have the middle of their range
   */
  SimulationDataExpr simulate(Simulation.Settings settings, EvalEngine engine) {
    IAST keys = part(KEYS);
    double[] values = new double[keys.argSize()];
    IASTAppendable parameters = F.ListAlloc(values.length);
    for (int k = 0; k < values.length; k++) {
      IAST key = (IAST) keys.get(k + 1);
      values[k] = (key.arg3().evalf() + key.arg4().evalf()) / 2;
    }
    set(settings.parameterValues, "ParameterValues", values, engine);
    set(settings.initialValues, "InitialValues", values, engine);
    if (!settings.inputs.isEmpty()) {
      throw new ArgumentTypeException("a surrogate has no inputs");
    }
    for (int k = 0; k < values.length; k++) {
      parameters.append(F.Rule(keys.get(k + 1).second(), F.num(values[k])));
    }
    IAST whole = interval();
    IAST range = settings.to == null ? whole : F.List(settings.from, settings.to);
    if (range.arg1().evalf() < whole.arg1().evalf()
        || range.arg2().evalf() > whole.arg2().evalf()) {
      throw new ArgumentTypeException(
          "the range of time " + range + " is outside of the one of the surrogate " + whole);
    }
    double[] scaled = scaled(values);
    IAST outputs = part(OUTPUTS);
    IASTAppendable functions = F.ListAlloc(outputs.argSize());
    for (int i = 1; i < outputs.size(); i++) {
      functions.append(F.Rule(outputs.get(i), output(i, scaled)));
    }
    IAST samples = part(TIMES)
        .select(t -> t.evalf() >= range.arg1().evalf() && t.evalf() <= range.arg2().evalf());
    return new SimulationDataExpr((IStringX) toData().get(NAME), range, functions, parameters,
        F.CEmptyList, outputs, F.CEmptyList, samples, F.CEmptyList, F.CEmptyList);
  }

  private void set(Map<IExpr, IExpr> given, String kind, double[] values, EvalEngine engine) {
    IAST keys = part(KEYS);
    given.forEach((name, value) -> {
      Set<String> names = new LinkedHashSet<>();
      keys.forEach(k -> {
        if (k.first().toString().equals(kind)) {
          names.add(k.second().toString());
        }
      });
      String found = Simulation.nameOf(name, names, engine);
      if (found == null) {
        throw new ArgumentTypeException("not a parameter of the surrogate: " + name);
      }
      if (!value.isRealResult()) {
        throw new ArgumentTypeException("not a real number: " + value);
      }
      for (int k = 1; k < keys.size(); k++) {
        if (keys.get(k).first().toString().equals(kind)
            && keys.get(k).second().toString().equals(found)) {
          values[k - 1] = value.evalf();
        }
      }
    });
  }

  // -------------------------------------------------------------------------- the properties

  /** @return {@link F#NIL} if there is no such property */
  @AllowNIL
  IExpr apply(IExpr key, EvalEngine engine) {
    if (key.isList()) {
      IASTAppendable result = F.ListAlloc();
      for (IExpr name : (IAST) key) {
        IExpr value = apply(name, engine);
        if (value.isNIL()) {
          return F.NIL;
        }
        result.append(value);
      }
      return result;
    }
    String name = key.isString() ? key.toString() : "";
    if (ERROR_NAMES.contains(name)) {
      return errors(name);
    }
    return switch (name) {
      case "InputModelName" -> toData().get(NAME);
      case "MAEPlot", "RMSEPlot", "RRMSEPlot" -> engine
          .evaluate(F.ast(new IExpr[] {errors(name.replace("Plot", "")).normal(false) instanceof IAST e
              ? e.map(IExpr::second)
              : F.CEmptyList, F.Rule(S.ChartLabels, part(OUTPUTS)),
              F.Rule(S.PlotLabel, F.stringx(name.replace("Plot", "")))}, S.BarChart));
      case "Outputs" -> part(OUTPUTS);
      case "ParameterRanges" -> part(KEYS)
          .map(k -> F.Rule(k.second(), F.List(((IAST) k).arg3(), ((IAST) k).arg4())));
      case "ParametricFunction" -> parametricFunction(engine);
      case "Properties" -> F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      case "SimulationInterval" -> interval();
      case "SystemModel" -> systemModel(engine);
      default -> F.NIL;
    };
  }

  private IAST errors(String name) {
    IAST errors = (IAST) part(ERRORS).get(ERROR_NAMES.indexOf(name) + 1);
    return (IAST) F
        .assoc(F.mapRange(1, errors.size(), i -> F.Rule(part(OUTPUTS).get(i), errors.get(i))));
  }

  /**
   * A function of the parameters which gives the function of the time, or the list of them if there
   * are several outputs.
   */
  private IExpr parametricFunction(EvalEngine engine) {
    List<IExpr> parameters = new ArrayList<>();
    IASTAppendable variables = F.ListAlloc();
    for (int k = 1; k < part(KEYS).size(); k++) {
      parameters.add(FlatModel.newSymbol("p" + k));
      variables.append(parameters.get(k - 1));
    }
    IExpr t = FlatModel.newSymbol("t");
    IASTAppendable functions = F.ListAlloc();
    for (IExpr coefficients : part(COEFFICIENTS)) {
      IASTAppendable sum = F.PlusAlloc(coefficients.argSize());
      for (int i = 1; i <= coefficients.argSize(); i++) {
        sum.append(F.Times(polynomial(i, parameters, engine),
            table((IAST) ((IAST) coefficients).get(i)).signal(0, t)));
      }
      functions.append(F.Function(F.List(t), sum));
    }
    return F.Function(variables, functions.isAST1() ? functions.arg1() : functions);
  }

  private TableSignal table(IAST values) {
    double[][] rows = new double[values.argSize()][];
    for (int j = 0; j < rows.length; j++) {
      rows[j] = new double[] {part(TIMES).get(j + 1).evalf(), values.get(j + 1).evalf()};
    }
    return new TableSignal(Smoothness.ContinuousDerivative, rows);
  }

  /** A model with the same parameters and outputs, which has no states. */
  private IExpr systemModel(EvalEngine engine) {
    SystemModelRegistry registry = SystemModelRegistry.of(engine);
    SystemModel.Parts model = new SystemModel.Parts("Model");
    model.description = "Surrogate of " + toData().get(NAME);
    Set<String> names = new LinkedHashSet<>();
    List<IExpr> symbols = new ArrayList<>();
    Map<IExpr, String> parameterNames = new LinkedHashMap<>();
    for (IExpr key : part(KEYS)) {
      boolean isStart = key.first().toString().equals("InitialValues");
      String name = fresh(key.second().toString() + (isStart ? "_start" : ""), names);
      double middle =
          (((IAST) key).arg3().evalf() + ((IAST) key).arg4().evalf()) / 2;
      model.parameters.add(
          new Declaration("parameter", "Real", name, Map.of(), Double.toString(middle)));
      IExpr symbol = FlatModel.newSymbol(name);
      symbols.add(symbol);
      parameterNames.put(symbol, name);
    }
    ModelicaExpressionWriter writer = new ModelicaExpressionWriter(S.None, S.None,
        (p, order) -> order == 0 ? parameterNames.get(p) : null);
    int terms = part(DEGREES).argSize();
    for (int o = 1; o < part(OUTPUTS).size(); o++) {
      String output = fresh(part(OUTPUTS).get(o).toString(), names);
      String table = fresh(output + "_table", names);
      model.variables.add(new Declaration("output", "Real", output, Map.of(), null));
      StringBuilder rows = new StringBuilder("[");
      IAST coefficients = (IAST) part(COEFFICIENTS).get(o);
      for (int j = 1; j < part(TIMES).size(); j++) {
        rows.append(j == 1 ? "" : "; ").append(part(TIMES).get(j).evalf());
        for (int i = 1; i <= terms; i++) {
          rows.append(", ").append(((IAST) coefficients.get(i)).get(j).evalf());
        }
      }
      Map<String, String> modifiers = new LinkedHashMap<>();
      modifiers.put("table", rows.append(']').toString());
      modifiers.put("smoothness",
          "Modelica.Blocks.Types.Smoothness." + Smoothness.ContinuousDerivative);
      modifiers.put("extrapolation", "Modelica.Blocks.Types.Extrapolation.HoldLastPoint");
      model.components
          .add(new Declaration("", SystemModelFactory.TIME_TABLE, table, modifiers, null));
      StringBuilder sum = new StringBuilder();
      for (int i = 1; i <= terms; i++) {
        sum.append(i == 1 ? "" : " + ").append(table).append(".y[").append(i).append(']');
        IExpr polynomial = polynomial(i, symbols, engine);
        if (!polynomial.isOne()) {
          sum.append(" * (").append(writer.writeValue(polynomial)).append(')');
        }
      }
      model.equations.add(new Equation(output, sum.toString()));
    }
    model.experiment.put("StartTime", Double.toString(interval().arg1().evalf()));
    model.experiment.put("StopTime", Double.toString(interval().arg2().evalf()));
    model.name = registry.generateName();
    SystemModel result = model.build();
    registry.put(result);
    return SystemModelProperties.reference(result);
  }

  /** An identifier for a name such as <code>"motor.w"</code>, which isn't used yet. */
  private static String fresh(String name, Set<String> names) {
    String identifier = name.replaceAll("\\W", "_");
    while (ModelicaNames.isReserved(identifier) || names.contains(identifier)) {
      identifier += "_";
    }
    names.add(identifier);
    return identifier;
  }

  @Override
  public IExpr copy() {
    return new SurrogateDataExpr(toData());
  }

  /** The tables are left out. */
  @Override
  public String toString() {
    boolean isRelaxed = EvalEngine.get().isRelaxedSyntax();
    return "SystemModelSurrogate" + (isRelaxed ? "(" : "[") + toData().get(NAME) + ","
        + part(OUTPUTS) + ",<>" + (isRelaxed ? ")" : "]");
  }
}
