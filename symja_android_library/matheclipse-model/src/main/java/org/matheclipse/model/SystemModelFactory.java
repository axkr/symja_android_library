package org.matheclipse.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.SystemModel.Connection;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;

/**
 * Creates a {@link SystemModel} from a control system, from data, or from connected components.
 * Input which can't be translated throws an {@link ArgumentTypeException}.
 */
public final class SystemModelFactory {

  private static final String REAL_INPUT = "Modelica.Blocks.Interfaces.RealInput";
  private static final String REAL_OUTPUT = "Modelica.Blocks.Interfaces.RealOutput";
  /** Modelica connects the connectors of a component, but not the ones of its components. */
  static final String INNER_CONNECTOR = "a connector inside of a component can't be connected: ";

  static final String TIME_TABLE = "Modelica.Blocks.Sources.CombiTimeTable";
  static final String ARGUMENT_TABLE = "Modelica.Blocks.Tables.CombiTable1Ds";

  /** A component or a connector, such as <code>resistor.p</code> or <code>pins[2].v</code>. */
  private static final Pattern REFERENCE = Pattern.compile(
      "[A-Za-z_]\\w*(\\[\\d+(,\\s*\\d+)*\\])?(\\.[A-Za-z_]\\w*(\\[\\d+(,\\s*\\d+)*\\])?)*");

  private SystemModelFactory() {}

  /** Whether an expression is a system which {@link #fromControlSystem} accepts. */
  static boolean isControlSystem(IExpr expr) {
    return expr.isAST(S.StateSpaceModel) || expr.isAST(S.TransferFunctionModel)
        || expr.isAST(S.AffineStateSpaceModel) || expr.isAST(S.NonlinearStateSpaceModel);
  }

  /**
   * The model of a continuous-time <code>StateSpaceModel</code>,
   * <code>TransferFunctionModel</code>, <code>AffineStateSpaceModel</code> or
   * <code>NonlinearStateSpaceModel</code>. Its inputs and outputs are the connectors
   * <code>u</code> and <code>y</code>, or <code>u_1, u_2, ...</code> if there are several, and
   * its states <code>x_1, x_2, ...</code> start at <code>0</code> or at the operating values of a
   * nonlinear model, whose inputs have their operating values as start values. In a descriptor system
   * <code>{a, b, c, d, e}</code> that is only a guess.
   *
   * @return the builder, for the values and types of the symbols in the system
   */
  public static SystemModelBuilder fromControlSystem(String name, IExpr system,
      EvalEngine engine) {
    for (IExpr option : system.isAST() ? (IAST) system : F.CEmptyList) {
      if (option.isRuleAST() && option.first().equals(S.SamplingPeriod)
          && !option.second().equals(S.None)) {
        throw new ArgumentTypeException("not a continuous-time system: " + system);
      }
    }
    if (system.isAST(S.AffineStateSpaceModel) || system.isAST(S.NonlinearStateSpaceModel)) {
      return fromNonlinearSystem(name, system, engine);
    }
    IExpr stateSpace = system.isAST(S.TransferFunctionModel)
        ? engine.evaluate(F.unaryAST1(S.StateSpaceModel, system))
        : system;
    if (!stateSpace.isAST(S.StateSpaceModel) || !stateSpace.first().isList()) {
      throw new ArgumentTypeException("not a state-space or transfer-function model: " + system);
    }
    IAST matrices = (IAST) stateSpace.first();
    if (matrices.argSize() < 2 || matrices.argSize() > 5) {
      throw invalid(system);
    }
    boolean isStatic = matrices.argSize() == 4 && matrices.arg1().isEmptyList()
        && matrices.arg2().isEmptyList() && matrices.arg3().isEmptyList();
    int n = isStatic ? 0 : columns(matrices.arg1(), system);
    IAST d = matrices.argSize() >= 4 ? matrix(matrices.arg4(), -1, -1, system) : F.NIL;
    int inputs = columns(isStatic ? d : matrices.arg2(), system);
    IAST a = isStatic ? F.NIL : matrix(matrices.arg1(), n, n, system);
    IAST b = isStatic ? F.NIL : matrix(matrices.arg2(), n, inputs, system);
    IAST c = isStatic || matrices.argSize() < 3 ? F.NIL
        : matrix(matrices.arg3(), -1, n, system);
    IAST e = matrices.argSize() == 5 ? matrix(matrices.get(5), n, n, system) : F.NIL;
    int outputs = c.isPresent() ? c.argSize() : isStatic ? d.argSize() : n;
    if (d.isPresent()) {
      matrix(d, outputs, inputs, system);
    }

    IExpr t = freshSymbol("t", stateSpace);
    IAST x = variables("x", n, true, stateSpace);
    IAST u = variables("u", inputs, inputs > 1, stateSpace);
    IAST y = variables("y", outputs, outputs > 1, stateSpace);
    IASTAppendable equations = F.ListAlloc();
    for (int i = 1; i <= n; i++) {
      final int row = i;
      IExpr lhs = e.isNIL() ? derivative(x.get(i), t)
          : linear(e, row, x.map(v -> derivative(v, t)));
      IExpr rhs = F.Plus(linear(a, row, at(x, t)), linear(b, row, at(u, t)));
      equations.append(F.Equal(engine.evaluate(lhs), engine.evaluate(rhs)));
    }
    for (int i = 1; i <= outputs; i++) {
      IExpr state = c.isPresent() ? linear(c, i, at(x, t)) : isStatic ? F.C0
          : F.unaryAST1(x.get(i), t);
      IExpr direct = d.isPresent() ? linear(d, i, at(u, t)) : F.C0;
      equations.append(
          F.Equal(F.unaryAST1(y.get(i), t), engine.evaluate(F.Plus(state, direct))));
    }
    IASTAppendable initialValues = F.ListAlloc();
    for (IExpr state : x) {
      if (e.isNIL()) {
        equations.append(F.Equal(F.unaryAST1(state, F.C0), F.C0));
      } else {
        // the algebraic equations of a descriptor system may determine this value
        initialValues.append(F.Rule(state, F.C0));
      }
    }
    return new SystemModelBuilder(name, equations, t).types(connectors(u, y))
        .initialValues(initialValues);
  }

  private static IAST connectors(IAST u, IAST y) {
    IASTAppendable types = F.ListAlloc();
    u.forEach(v -> types.append(F.Element(v, F.stringx(REAL_INPUT))));
    y.forEach(v -> types.append(F.Element(v, F.stringx(REAL_OUTPUT))));
    return types;
  }

  /** The model of <code>x' = f(x, u), y = g(x, u)</code>. */
  private static SystemModelBuilder fromNonlinearSystem(String name, IExpr system,
      EvalEngine engine) {
    IExpr model = system.isAST(S.NonlinearStateSpaceModel) ? system
        : engine.evaluate(F.unaryAST1(S.NonlinearStateSpaceModel, system));
    if (!model.isAST(S.NonlinearStateSpaceModel) || model.argSize() < 3
        || !model.first().isList2()) {
      throw invalid(system);
    }
    IExpr f = model.first().first();
    IExpr g = model.first().second();
    IAST states = model.second().makeList();
    IAST inputs = ((IAST) model).arg3().makeList();
    if (!f.isList() || !g.isList() || f.argSize() != states.argSize()) {
      throw invalid(system);
    }
    // the names of the variables of the system are free, because they are replaced
    IASTAppendable rest = F.ListAlloc();
    Map<IExpr, IExpr> removed = new LinkedHashMap<>();
    for (IAST list : new IAST[] {states, inputs}) {
      for (IExpr variable : list) {
        removed.put(variable.isList2() ? variable.first() : variable, F.C0);
        rest.append(variable.isList2() ? variable.second() : F.C0);
      }
    }
    rest.append(F.subst(model.first(), removed));
    int outputs = g.argSize();
    IExpr t = freshSymbol("t", rest);
    IAST x = variables("x", states.argSize(), true, rest);
    IAST u = variables("u", inputs.argSize(), inputs.argSize() > 1, rest);
    IAST y = variables("y", outputs, outputs > 1, rest);
    Map<IExpr, IExpr> variables = new LinkedHashMap<>();
    IASTAppendable equations = F.ListAlloc();
    for (int i = 1; i <= x.argSize(); i++) {
      IExpr state = states.get(i);
      variables.put(state.isList2() ? state.first() : state, F.unaryAST1(x.get(i), t));
    }
    IASTAppendable initialValues = F.ListAlloc();
    for (int i = 1; i <= u.argSize(); i++) {
      IExpr input = inputs.get(i);
      if (input.isList2()) {
        initialValues.append(F.Rule(u.get(i), input.second()));
      }
      variables.put(input.isList2() ? input.first() : input, F.unaryAST1(u.get(i), t));
    }
    if (variables.size() != x.argSize() + u.argSize()) {
      throw invalid(system);
    }
    IAST rates = (IAST) F.subst(f, variables);
    IAST values = (IAST) F.subst(g, variables);
    for (int i = 1; i <= x.argSize(); i++) {
      IExpr state = states.get(i);
      equations.append(F.Equal(derivative(x.get(i), t), rates.get(i)));
      equations.append(
          F.Equal(F.unaryAST1(x.get(i), F.C0), state.isList2() ? state.second() : F.C0));
    }
    for (int i = 1; i <= outputs; i++) {
      equations.append(F.Equal(F.unaryAST1(y.get(i), t), values.get(i)));
    }
    return new SystemModelBuilder(name, equations, t).types(connectors(u, y))
        .initialValues(initialValues);
  }

  /** How the values between the samples of a data model are found. */
  enum Smoothness {
    ConstantSegments, LinearSegments, ContinuousDerivative;

    static List<String> names() {
      return java.util.Arrays.stream(values()).map(Enum::name).toList();
    }
  }

  /**
   * The model of a signal which is interpolated between samples and keeps its last value.
   *
   * @param data a matrix <code>{{t1, v1}, {t2, v2}, ...}</code>, where a row may have several
   *        values
   * @param isTime <code>true</code> if the first column is the time, <code>false</code> if it is
   *        the value of an input <code>u</code>
   */
  static SystemModel fromData(String name, IExpr data, Smoothness smoothness, boolean isTime) {
    int[] dimensions = data.isMatrix(false);
    if (dimensions == null || dimensions[0] == 0 || dimensions[1] < 2) {
      throw new ArgumentTypeException("not a table of samples: " + data);
    }
    List<String> rows = new ArrayList<>();
    double previous = Double.NEGATIVE_INFINITY;
    for (IExpr row : (IAST) data.normal(false)) {
      List<String> cells = new ArrayList<>();
      for (IExpr value : (IAST) row) {
        double number = value.isRealResult() ? value.evalf() : Double.NaN;
        if (!Double.isFinite(number)) {
          throw new ArgumentTypeException("not a real number: " + value);
        }
        cells.add(Double.toString(number));
      }
      double instant = row.first().evalf();
      // a time may occur twice, where the signal jumps
      if (instant < previous || !isTime && instant == previous) {
        throw new ArgumentTypeException("the arguments have to increase: " + row);
      }
      previous = instant;
      rows.add(String.join(", ", cells));
    }
    int signals = dimensions[1] - 1;
    Map<String, String> table = new LinkedHashMap<>();
    table.put("table", "[" + String.join("; ", rows) + "]");
    table.put("smoothness", "Modelica.Blocks.Types.Smoothness." + smoothness);
    table.put("extrapolation", "Modelica.Blocks.Types.Extrapolation.HoldLastPoint");
    SystemModel.Parts model = new SystemModel.Parts(SystemModelBuilder.checkModelName(name));
    if (!isTime) {
      model.variables.add(new Declaration("", REAL_INPUT, "u", Map.of(), null));
      model.equations.add(new Equation("data.u", "u"));
    }
    // an array of length one can't be connected with a single signal
    boolean isSingle = signals == 1;
    model.variables
        .add(new Declaration("", REAL_OUTPUT, isSingle ? "y" : "y[" + signals + "]", Map.of(),
            null));
    model.components
        .add(new Declaration("", isTime ? TIME_TABLE : ARGUMENT_TABLE, "data", table, null));
    model.equations.add(new Equation("y", isSingle ? "data.y[1]" : "data.y"));
    return model.build();
  }

  /**
   * The model which connects components of other models.
   *
   * @param components a list of <code>Element("c1", "Library.Model")</code>
   * @param connections a list of rules or edges between connectors,
   *        <code>"c1.a" -> "c2.b"</code>
   */
  public static SystemModel fromComponents(String name, IExpr components, IExpr connections) {
    Map<String, String> componentTypes = new LinkedHashMap<>();
    for (IExpr component : SystemModelBuilder.asList(components)) {
      if (!component.isAST(S.Element, 3) || !component.second().isString()) {
        throw new ArgumentTypeException("not a component: " + component);
      }
      String id = reference(component.first());
      if (ModelicaNames.isReserved(id) || id.indexOf('.') >= 0 || id.indexOf('[') >= 0
          || componentTypes.put(id,
              SystemModelBuilder.checkName(component.second().toString())) != null) {
        throw new ArgumentTypeException("not a new component name: " + component);
      }
    }
    List<Connection> connected = new ArrayList<>();
    for (IExpr connection : SystemModelBuilder.asList(connections)) {
      if (!(connection.isRuleAST() || connection.isAST(S.DirectedEdge, 3)
          || connection.isAST(S.UndirectedEdge, 3))) {
        throw new ArgumentTypeException("not a connection: " + connection);
      }
      String from = reference(connection.first());
      String to = reference(connection.second());
      for (String connector : new String[] {from, to}) {
        String id = connector.split("[.\\[]", 2)[0];
        if (!componentTypes.containsKey(id)) {
          throw new ArgumentTypeException("not a connector of a component: " + connector);
        }
        if (connector.indexOf('.') != connector.lastIndexOf('.')) {
          throw new ArgumentTypeException(INNER_CONNECTOR + connector);
        }
      }
      connected.add(new Connection(from, to));
    }
    SystemModel.Parts model = new SystemModel.Parts(SystemModelBuilder.checkModelName(name));
    componentTypes.forEach(
        (id, type) -> model.components.add(new Declaration("", type, id, Map.of(), null)));
    model.connections.addAll(connected);
    return model.build();
  }

  private static String reference(IExpr expr) {
    if (!expr.isString() || !REFERENCE.matcher(expr.toString()).matches()) {
      throw new ArgumentTypeException("not a component or connector: " + expr);
    }
    return expr.toString();
  }

  // ------------------------------------------------------------------------ control systems

  private static ArgumentTypeException invalid(IExpr system) {
    return new ArgumentTypeException("not a valid model: " + system);
  }

  private static int columns(IExpr matrix, IExpr system) {
    int[] dimensions = matrix.isMatrix(false);
    if (dimensions == null) {
      throw invalid(system);
    }
    return dimensions[1];
  }

  /** Check the dimensions of a matrix; <code>-1</code> stands for any number. */
  private static IAST matrix(IExpr matrix, int rows, int columns, IExpr system) {
    int[] dimensions = matrix.isMatrix(false);
    if (dimensions == null || rows >= 0 && dimensions[0] != rows
        || columns >= 0 && dimensions[1] != columns) {
      throw invalid(system);
    }
    return (IAST) matrix.normal(false);
  }

  /** The scalar product of a row of the matrix with a vector. */
  private static IExpr linear(IAST matrix, int row, IAST vector) {
    IASTAppendable sum = F.PlusAlloc(vector.argSize());
    IAST coefficients = (IAST) matrix.get(row);
    for (int j = 1; j < vector.size(); j++) {
      sum.append(F.Times(coefficients.get(j), vector.get(j)));
    }
    return sum;
  }

  private static IAST at(IAST variables, IExpr t) {
    return variables.map(v -> F.unaryAST1(v, t));
  }

  private static IExpr derivative(IExpr variable, IExpr t) {
    return F.unaryAST1(F.unaryAST1(F.Derivative(F.C1), variable), t);
  }

  private static IAST variables(String name, int count, boolean numbered, IExpr system) {
    IASTAppendable list = F.ListAlloc(count);
    for (int i = 1; i <= count; i++) {
      list.append(freshSymbol(numbered ? name + "_" + i : name, system));
    }
    return list;
  }

  /** A symbol which doesn't occur in the system, whose symbols are parameters of the model. */
  private static IExpr freshSymbol(String name, IExpr system) {
    boolean isFree =
        system.isFree(x -> x.isSymbol() && ((ISymbol) x).getSymbolName().equals(name), true);
    return isFree ? F.Dummy(name) : freshSymbol(name + "_", system);
  }
}
