package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.SingularValueDecomposition;
import org.hipparchus.util.FastMath;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.FlatModel.Relation;
import org.matheclipse.model.FlatModel.Variable;

/**
 * The equations of a model at one point of its states and inputs: the search for a point where the
 * states don't change, and the linear model near a point.
 *
 * <p>
 * The time is the start time, or the time of a simulation the point is taken from. The variables
 * which only events change, and the inputs which aren't real numbers, keep their values.
 */
final class LocalModel {

  private static final int MAX_STEPS = 200;

  /** The largest error of an equation at the solution, relative to the size of its terms. */
  private static final double TOLERANCE = 1.0e-9;

  /** A smaller residual is the rounding error of terms which cancel each other. */
  private static final double ROUNDING = 1.0e-15;

  /** The largest last step of a search which gets nearer to the solution slowly. */
  private static final double CONVERGED = 1.0e-6;

  /** The changes of a start point without a slope there, relative to its size. */
  private static final double[] SHIFTS = {1.0e-3, -1.0e-3, 1.0, -1.0};

  /** Only smaller values may be the rounding of zero. */
  private static final double SMALL = 1.0e-12;

  /** A smaller part of the largest singular value of a matrix counts as zero. */
  private static final double RANK_TOLERANCE = 1.0e-12;

  private final FlatModel model;
  private final Simulation equations;
  private final EvalEngine engine;
  private final Partial partial;

  /** The left minus the right sides of the equations. */
  private final List<IExpr> residuals = new ArrayList<>();
  private final List<Variable> states;
  private final List<Variable> algebraic;
  private final List<Variable> inputs;
  private final Supplier<FlatModel> flat;
  private final Simulation.Settings settings;

  /** The values of <code>x(t)</code>, <code>x'(t)</code> and of the time. */
  private final Map<IExpr, IExpr> point = new HashMap<>();

  /**
   * @param flat gives a new copy of the flat model, whose values the settings change
   */
  LocalModel(Supplier<FlatModel> flat, Simulation.Settings settings, EvalEngine engine) {
    this.engine = engine;
    this.flat = flat;
    this.settings = settings;
    this.model = flat.get();
    this.equations = Simulation.withOpenInputs(model, settings, engine);
    if (equations.hasDelays()) {
      throw FlatModel.unsupported("the model " + model.name + " depends on values at earlier times");
    }
    this.partial = new Partial(model.time, engine);
    this.states = equations.stateVariables();
    this.algebraic = equations.algebraicVariables();
    this.inputs = model.variables.values().stream()
        .filter(v -> v.isInput && !v.isBoolean() && !v.isInteger()).toList();
    for (Relation equation : equations.equations()) {
      residuals.add(engine.evaluate(F.Subtract(equation.lhs(), equation.rhs())));
    }
    startValues();
  }

  /** The values of the parameters of a simulation, also the ones of whole arrays. */
  static Map<IExpr, IExpr> parameterValues(SimulationDataExpr simulation) {
    Map<IExpr, IExpr> values = new LinkedHashMap<>();
    Map<String, IExpr> elements = new LinkedHashMap<>();
    for (IExpr rule : simulation.parameters()) {
      String name = rule.first().toString();
      values.put(rule.first(), rule.second());
      elements.put(name, rule.second());
      if (name.endsWith("[1]") || name.endsWith(",1]")) {
        values.put(F.stringx(name.substring(0, name.lastIndexOf('['))), S.None);
      }
    }
    values.replaceAll(
        (key, value) -> value.equals(S.None) ? array(key + "[", elements) : value);
    return values;
  }

  /** The list of the elements whose names start with <code>k[</code> or <code>k[1,</code>. */
  private static IExpr array(String start, Map<String, IExpr> elements) {
    IASTAppendable list = F.ListAlloc();
    for (int i = 1;; i++) {
      IExpr element = elements.get(start + i + "]");
      String row = start + i + ",";
      if (element == null && elements.keySet().stream().noneMatch(name -> name.startsWith(row))) {
        return list;
      }
      list.append(element == null ? array(row, elements) : element);
    }
  }

  /** The values of the parameters of a simulation, as far as a model has these parameters. */
  static Simulation.Settings settings(Supplier<FlatModel> flat, SimulationDataExpr simulation) {
    Simulation.Settings settings = new Simulation.Settings();
    FlatModel model = flat.get();
    for (IExpr rule : simulation.parameters()) {
      FlatModel.Parameter parameter = model.parameters.get(rule.first().toString());
      if (parameter != null && !parameter.isConstant) {
        settings.parameterValues.put(rule.first(), rule.second());
      }
    }
    return settings;
  }

  /** The point at the start of a simulation. */
  private void startValues() {
    Map<String, IExpr> initial = new HashMap<>();
    try {
      new Simulation(flat.get(), settings, List.of(), engine).initialPoint()
          .forEach((v, value) -> initial.put(v.name, value));
    } catch (ArgumentTypeException noInitialValues) {
      // the start values of the variables are only guesses
    }
    for (Variable variable : model.variables.values()) {
      IExpr value = initial.getOrDefault(variable.name,
          variable.start != null ? variable.start : F.C0);
      if (states.contains(variable) || algebraic.contains(variable) || variable.isInput
          || equations.discreteVariables().contains(variable)) {
        point.put(model.valueOf(variable), value);
      }
    }
    states.forEach(v -> point.put(derivativeOf(v), F.C0));
    point.put(model.time, equations.startTime());
    // the names of the inputs in the settings may be the numbers of all inputs
    List<Variable> numbered =
        model.variables.values().stream().filter(v -> v.isInput).toList();
    settings.inputs.forEach((key, value) -> {
      int number = key.isInteger() ? key.toIntDefault() : 0;
      Variable input =
          number >= 1 && number <= numbered.size() ? numbered.get(number - 1) : variable(key);
      boolean isConstant = value.isRealResult() || value.isTrue() || value.isFalse();
      IExpr signal = isConstant ? value : F.unaryAST1(value, equations.startTime());
      point.put(model.valueOf(input), FlatModel.zeroOrOne(engine.evaluate(signal)));
    });
  }

  private IExpr derivativeOf(Variable variable) {
    return equations.derivative(model.valueOf(variable));
  }

  private Variable variable(IExpr key) {
    String name = Simulation.nameOf(key, model.variables.keySet(), engine);
    if (name == null) {
      throw FlatModel.unsupported("the model " + model.name + " has no variable " + key);
    }
    return model.variables.get(name);
  }

  private List<Variable> outputs() {
    return model.variables.values().stream()
        .filter(v -> v.isOutput && v.name.indexOf('.') < 0).toList();
  }

  // ----------------------------------------------------------------------- the point

  /** The value of an expression at the point. */
  private IExpr at(IExpr expr) {
    return engine.evaluate(F.subst(expr, x -> point.getOrDefault(x, F.NIL)));
  }

  /** The value of a variable. */
  IExpr value(IExpr name) {
    return at(equations.definition(variable(name)));
  }

  /** The derivative of a state. */
  IExpr rate(String name) {
    return point.get(derivativeOf(model.variables.get(name)));
  }

  private double number(IExpr expr) {
    // a search passes points at which an expression has no value
    IExpr value = engine.withQuietMode(() -> engine.evalN(at(expr)));
    return value.isReal() ? value.evalf() : Double.NaN;
  }

  /** Take the values at a time of a simulation. */
  void take(SimulationDataExpr simulation, IExpr time) {
    point.put(model.time, time);
    for (Variable variable : model.variables.values()) {
      IExpr value = model.valueOf(variable);
      if (point.containsKey(value)) {
        IExpr function = simulation.value(F.stringx(variable.name), engine);
        if (function.isNIL()) {
          throw FlatModel.unsupported("the simulation has no variable " + variable.name);
        }
        point.put(value, engine.evaluate(F.unaryAST1(function, time)));
      }
    }
    for (Variable state : states) {
      // where the equations have several solutions, this is near the one of the simulation
      IExpr rate = engine.evalQuiet(F.unaryAST1(
          simulation.value(F.unaryAST1(F.Derivative(F.C1), F.stringx(state.name)), engine), time));
      if (rate.isRealResult() && Double.isFinite(rate.evalf())) {
        point.put(derivativeOf(state), rate);
      }
    }
  }

  /**
   * Move to the point at the start of a simulation, with the derivatives and algebraic variables
   * there. If the equations have several solutions, it is the one which a simulation follows.
   */
  void atStart() {
    if (!algebraic.isEmpty() || equations.rates().argSize() < states.size()) {
      SimulationDataExpr simulation = shortSimulation(flat, settings, equations, engine);
      if (simulation != null) {
        take(simulation, equations.startTime());
      }
    }
    derivatives();
  }

  /**
   * A simulation of the first part of the time range, to see how it starts.
   *
   * @param range gives the time range
   * @return <code>null</code> if there is no solution
   */
  static SimulationDataExpr shortSimulation(Supplier<FlatModel> flat,
      Simulation.Settings settings, Simulation range, EvalEngine engine) {
    Simulation.Settings few = new Simulation.Settings();
    few.parameterValues.putAll(settings.parameterValues);
    few.initialValues.putAll(settings.initialValues);
    few.inputs.putAll(settings.inputs);
    few.options = settings.options;
    few.from = range.startTime();
    few.to = engine.evalN(F.Plus(range.startTime(),
        F.Times(F.QQ(1, 1000), F.Subtract(range.endTime(), range.startTime()))));
    try {
      return new Simulation(flat.get(), few, List.of(), engine)
          .run(F.NIL) instanceof SimulationDataExpr simulation ? simulation : null;
    } catch (ArgumentTypeException noSimulation) {
      return null;
    }
  }

  /** Find the derivatives and algebraic variables for the values of the states and inputs. */
  void derivatives() {
    List<IExpr> unknowns = new ArrayList<>();
    states.forEach(v -> unknowns.add(derivativeOf(v)));
    algebraic.forEach(v -> unknowns.add(model.valueOf(v)));
    if (!solveNear(residuals, unknowns)) {
      throw FlatModel.unsupported(
          "the equations of " + model.name + " don't determine the derivatives at this point");
    }
  }

  /**
   * Start the search from other values.
   *
   * @param guesses lists <code>{variable, value}</code>
   */
  void startFrom(IAST guesses) {
    List<IExpr> targets = new ArrayList<>();
    for (IExpr guess : guesses) {
      if (!guess.isList2()) {
        throw FlatModel.unsupported("not a variable and its value: " + guess);
      }
      Variable variable = variable(guess.first());
      IExpr value = real(guess.second());
      if (point.containsKey(model.valueOf(variable))) {
        point.put(model.valueOf(variable), value);
      } else {
        targets.add(F.Subtract(equations.definition(variable), value));
      }
    }
    if (!targets.isEmpty()) {
      // near these values of other variables, if there is such a point
      Map<IExpr, IExpr> before = new HashMap<>(point);
      if (!solveNear(targets, unknowns())) {
        point.putAll(before);
      }
    }
  }

  private static IExpr real(IExpr value) {
    if (!value.isRealResult()) {
      throw FlatModel.unsupported("not a real number: " + value);
    }
    return value;
  }

  private List<IExpr> unknowns() {
    List<IExpr> unknowns = new ArrayList<>();
    for (List<Variable> variables : List.of(states, algebraic, inputs)) {
      variables.forEach(v -> unknowns.add(model.valueOf(v)));
    }
    return unknowns;
  }

  /**
   * Move to the nearest point found at which the derivatives of all states are zero.
   *
   * @param constraints the values which some variables have to have
   */
  void equilibrium(Map<IExpr, IExpr> constraints) {
    states.forEach(v -> point.put(derivativeOf(v), F.C0));
    List<IExpr> system = new ArrayList<>(residuals);
    constraints.forEach((key, value) -> {
      Variable variable = variable(key);
      if (point.containsKey(model.valueOf(variable))) {
        point.put(model.valueOf(variable), real(value));
      }
      system.add(F.Subtract(equations.definition(variable), real(value)));
    });
    if (!solveNear(system, unknowns())) {
      throw FlatModel.unsupported("no equilibrium of " + model.name + " was found");
    }
  }

  /**
   * Use given values for the states and inputs. If some have no value, the point is an equilibrium
   * with the given ones.
   */
  void given(IAST values) {
    Map<IExpr, IExpr> constraints = new LinkedHashMap<>();
    for (IExpr group : values) {
      for (IExpr pair : group.isList() ? (IAST) group : F.List(group)) {
        if (!pair.isList2()) {
          throw FlatModel.unsupported("not a variable and its value: " + pair);
        }
        constraints.put(F.stringx(variable(pair.first()).name), real(pair.second()));
      }
    }
    boolean isComplete = Stream.concat(states.stream(), inputs.stream())
        .allMatch(v -> constraints.containsKey(F.stringx(v.name)));
    if (isComplete) {
      constraints.forEach((key, value) -> {
        IExpr variable = model.valueOf(variable(key));
        if (point.containsKey(variable)) {
          point.put(variable, value);
        }
      });
      derivatives();
    } else {
      equilibrium(constraints);
    }
  }

  // ------------------------------------------------------------------------- the search

  /**
   * Search a solution from the point, or from points near to it if the equations have no finite
   * slope or none at all there.
   *
   * @param system expressions which have to be zero
   * @param unknowns the parts of the point to change
   * @return whether there is a solution; otherwise the point is the same as before
   */
  private boolean solveNear(List<IExpr> system, List<IExpr> unknowns) {
    Map<IExpr, IExpr> before = new HashMap<>(point);
    if (solve(system, unknowns)) {
      return true;
    }
    point.putAll(before);
    if (unknowns.isEmpty()) {
      return false;
    }
    boolean[] isShifted = withoutSlope(system, unknowns);
    for (double shift : SHIFTS) {
      boolean isChanged = false;
      for (int j = 0; j < isShifted.length; j++) {
        if (isShifted[j]) {
          double x = number(unknowns.get(j));
          point.put(unknowns.get(j), F.num(x + shift * (1.0 + FastMath.abs(x))));
          isChanged = true;
        }
      }
      if (!isChanged) {
        return false;
      }
      if (solve(system, unknowns)) {
        return true;
      }
      point.putAll(before);
    }
    return false;
  }

  /** The unknowns with a slope at the point which is zero in all equations or isn't finite. */
  private boolean[] withoutSlope(List<IExpr> system, List<IExpr> unknowns) {
    int n = unknowns.size();
    boolean[] isZero = new boolean[n];
    boolean[] isInfinite = new boolean[n];
    Arrays.fill(isZero, true);
    boolean isDefined = Double.isFinite(norm(values(system)));
    for (IExpr equation : system) {
      double[] slopes = values(partial.of(equation, unknowns));
      for (int j = 0; j < n; j++) {
        isZero[j] &= slopes[j] == 0.0;
        isInfinite[j] |= !Double.isFinite(slopes[j]);
      }
    }
    boolean[] result = new boolean[n];
    for (int j = 0; j < n; j++) {
      result[j] = !isDefined || isZero[j] || isInfinite[j];
    }
    return result;
  }

  /**
   * Newton's method with the smallest step which solves the linear equations, so that a system
   * with more unknowns than equations stays near the start.
   *
   * @param system expressions which have to be zero
   * @param unknowns the parts of the point to change
   * @return whether there is a solution
   */
  private boolean solve(List<IExpr> system, List<IExpr> unknowns) {
    int m = system.size();
    int n = unknowns.size();
    if (m == 0) {
      return true;
    }
    if (n == 0) {
      return isSolved(system, values(system), sizes(system));
    }
    List<List<IExpr>> derivatives = system.stream().map(e -> partial.of(e, unknowns)).toList();
    double[] firstSizes = sizes(system);
    double firstSize = norm(values(unknowns));
    double lastStep = Double.POSITIVE_INFINITY;
    for (int step = 0; step < MAX_STEPS; step++) {
      engine.checkTimeLimit();
      double[] values = values(system);
      double norm = norm(values);
      if (norm == 0.0) {
        clearRounding(system, unknowns);
        return true;
      }
      double[][] jacobian = new double[m][];
      double[] x = values(unknowns);
      for (int i = 0; i < m; i++) {
        jacobian[i] = values(derivatives.get(i));
      }
      if (!Double.isFinite(norm) || !isFinite(jacobian)) {
        return false;
      }
      double[] change = smallestSolution(jacobian, values);
      if (step == 0) {
        firstSize = FastMath.max(firstSize, norm(change));
      }
      double factor = 1.0;
      boolean isBetter = false;
      while (!isBetter && factor > 1.0e-6) {
        for (int j = 0; j < n; j++) {
          double next = x[j] - factor * change[j];
          if (next != x[j]) {
            point.put(unknowns.get(j), F.num(next));
          }
        }
        double nextNorm = norm(values(system));
        isBetter = nextNorm < norm;
        lastStep = factor * norm(change);
        factor /= 2;
      }
      if (!isBetter) {
        for (int j = 0; j < n; j++) {
          if (x[j] != number(unknowns.get(j))) {
            point.put(unknowns.get(j), F.num(x[j]));
          }
        }
        // the rest has to be the rounding error of the terms or of the unknowns
        double[] sizes = sizes(system);
        for (int i = 0; i < m; i++) {
          for (int j = 0; j < n; j++) {
            sizes[i] = FastMath.max(sizes[i], FastMath.abs(jacobian[i][j] * x[j]));
          }
        }
        return finished(system, unknowns, sizes);
      }
    }
    // at a multiple zero each step is a fixed part of the one before; where the values grow
    // without an end, the steps don't get small
    return lastStep <= CONVERGED * firstSize && finished(system, unknowns, firstSizes);
  }

  private boolean finished(List<IExpr> system, List<IExpr> unknowns, double[] sizes) {
    if (!isSolved(system, values(system), sizes)) {
      return false;
    }
    clearRounding(system, unknowns);
    return true;
  }

  private static boolean isSolved(List<IExpr> system, double[] values, double[] sizes) {
    for (int i = 0; i < system.size(); i++) {
      if (!(FastMath.abs(values[i]) <= FastMath.max(ROUNDING, TOLERANCE * sizes[i]))) {
        return false;
      }
    }
    return true;
  }

  private double[] sizes(List<IExpr> system) {
    return system.stream().mapToDouble(this::size).toArray();
  }

  /** The size of the largest term of an expression at the point. */
  private double size(IExpr expr) {
    double size = 0.0;
    if (expr.isPlus()) {
      for (IExpr term : (IAST) expr) {
        size = FastMath.max(size, size(term));
      }
    } else if (expr.isTimes()) {
      size = 1.0;
      for (IExpr factor : (IAST) expr) {
        size *= size(factor);
      }
    } else {
      size = FastMath.abs(number(expr));
    }
    return Double.isFinite(size) ? size : 0.0;
  }

  /** Use zero in place of a value near to it, if the equations hold as well with it. */
  private void clearRounding(List<IExpr> system, List<IExpr> unknowns) {
    for (IExpr unknown : unknowns) {
      IExpr value = point.get(unknown);
      double number = value.evalf();
      if (number != 0.0 && FastMath.abs(number) < SMALL) {
        double norm = norm(values(system));
        point.put(unknown, F.CD0);
        if (!(norm(values(system)) <= norm)) {
          point.put(unknown, value);
        }
      }
    }
  }

  /** The smallest vector which solves the linear equations, or comes nearest to it. */
  private static double[] smallestSolution(double[][] matrix, double[] vector) {
    int m = matrix.length;
    int n = matrix[0].length;
    double[][] rows = new double[m][];
    double[] right = new double[m];
    for (int i = 0; i < m; i++) {
      // equations between quantities of different size
      double size = new ArrayRealVector(matrix[i], false).getLInfNorm();
      double factor = size == 0.0 ? 1.0 : 1.0 / size;
      rows[i] = new ArrayRealVector(matrix[i], false).mapMultiply(factor).toArray();
      right[i] = vector[i] * factor;
    }
    SingularValueDecomposition svd =
        new SingularValueDecomposition(new Array2DRowRealMatrix(rows, false));
    double[] singular = svd.getSingularValues();
    double[] solution = new double[n];
    for (int k = 0; k < singular.length; k++) {
      if (singular[k] > RANK_TOLERANCE * singular[0]) {
        double[] v = svd.getV().getColumn(k);
        double factor =
            svd.getU().getColumnVector(k).dotProduct(new ArrayRealVector(right, false))
                / singular[k];
        for (int j = 0; j < n; j++) {
          solution[j] += factor * v[j];
        }
      }
    }
    return solution;
  }

  private double[] values(List<IExpr> expressions) {
    return expressions.stream().mapToDouble(this::number).toArray();
  }

  private static double norm(double[] values) {
    return new ArrayRealVector(values, false).getNorm();
  }

  private static boolean isFinite(double[][] matrix) {
    for (double[] row : matrix) {
      for (double value : row) {
        if (!Double.isFinite(value)) {
          return false;
        }
      }
    }
    return true;
  }

  // ------------------------------------------------------------------------- the results

  /** The states, inputs and outputs with their values. */
  IExpr values() {
    return F.List(valuesOf(states), valuesOf(inputs), valuesOf(outputs()));
  }

  private IAST valuesOf(List<Variable> variables) {
    IASTAppendable list = F.ListAlloc(variables.size());
    variables.forEach(v -> list.append(F.List(F.stringx(v.name), at(equations.definition(v)))));
    return list;
  }

  /**
   * The derivatives of the states and algebraic variables with respect to the states and inputs,
   * and with them the matrices of the linear model. The outputs of a model without outputs are its
   * states.
   */
  IExpr linearize() {
    List<IExpr> independent = new ArrayList<>();
    states.forEach(v -> independent.add(model.valueOf(v)));
    inputs.forEach(v -> independent.add(model.valueOf(v)));
    List<IExpr> dependent = new ArrayList<>();
    states.forEach(v -> dependent.add(derivativeOf(v)));
    algebraic.forEach(v -> dependent.add(model.valueOf(v)));
    int n = states.size();
    if (independent.isEmpty()) {
      throw FlatModel.unsupported("the model " + model.name + " has no states and no inputs");
    }
    List<Variable> outputs = outputs();
    for (Variable input : inputs) {
      IExpr derivative = derivativeOf(input);
      if (!residuals.stream().allMatch(r -> r.isFree(derivative))
          || !outputs.stream().allMatch(v -> equations.definition(v).isFree(derivative))) {
        throw FlatModel.unsupported("the derivative of the input " + input.name
            + " occurs in the equations of " + model.name);
      }
    }
    IAST slopes = F.CEmptyList;
    if (!dependent.isEmpty()) {
      IAST left = matrix(residuals, dependent);
      IAST right = matrix(residuals, independent);
      IExpr solution = engine.evalQuiet(F.LinearSolve(left, F.Negate(right)));
      int[] dimensions = solution.isMatrix(false);
      if (dimensions == null || dimensions[0] != dependent.size()
          || dimensions[1] != independent.size() || !isNumeric(solution)) {
        throw FlatModel.unsupported(
            "the equations of " + model.name + " don't determine the derivatives at this point");
      }
      slopes = (IAST) solution.normal(false);
    }
    IASTAppendable a = F.ListAlloc();
    IASTAppendable b = F.ListAlloc();
    for (int i = 1; i <= n; i++) {
      split((IAST) slopes.get(i), n, a, b);
    }
    IASTAppendable c = F.ListAlloc();
    IASTAppendable d = F.ListAlloc();
    for (Variable output : outputs) {
      IExpr definition = equations.definition(output);
      IASTAppendable row = F.ListAlloc();
      for (int j = 0; j < independent.size(); j++) {
        IASTAppendable sum = F.PlusAlloc(dependent.size() + 1);
        sum.append(at(partial.of(definition, independent.get(j))));
        for (int k = 0; k < dependent.size(); k++) {
          sum.append(F.Times(at(partial.of(definition, dependent.get(k))),
              ((IAST) slopes.get(k + 1)).get(j + 1)));
        }
        row.append(engine.evaluate(sum));
      }
      if (!isNumeric(row)) {
        throw FlatModel
            .unsupported("the output " + output.name + " has no derivative at this point");
      }
      split(row, n, c, d);
    }
    if (outputs.isEmpty() && n == 0) {
      throw FlatModel.unsupported("the model " + model.name + " has no states and no outputs");
    }
    IAST matrices = n == 0 ? F.List(F.CEmptyList, F.CEmptyList, F.CEmptyList, d)
        : outputs.isEmpty() ? F.List(a, b) : F.List(a, b, c, d);
    IASTAppendable result = F.ast(S.StateSpaceModel);
    result.append(matrices);
    result.append(valuesOf(states));
    result.append(valuesOf(inputs));
    result.append(valuesOf(outputs.isEmpty() ? states : outputs));
    return result;
  }

  private static void split(IAST row, int n, IASTAppendable first, IASTAppendable second) {
    IASTAppendable left = F.ListAlloc(n);
    IASTAppendable right = F.ListAlloc();
    for (int j = 1; j < row.size(); j++) {
      (j <= n ? left : right).append(row.get(j));
    }
    first.append(left);
    second.append(right);
  }

  private IAST matrix(List<IExpr> expressions, List<IExpr> parts) {
    IASTAppendable matrix = F.ListAlloc(expressions.size());
    for (IExpr expression : expressions) {
      IASTAppendable row = F.ListAlloc(parts.size());
      partial.of(expression, parts).forEach(d -> row.append(at(d)));
      matrix.append(row);
    }
    return matrix;
  }

  private static boolean isNumeric(IExpr values) {
    return values.isList() ? ((IAST) values).forAll(LocalModel::isNumeric)
        : values.isRealResult() && Double.isFinite(values.evalf());
  }
}
