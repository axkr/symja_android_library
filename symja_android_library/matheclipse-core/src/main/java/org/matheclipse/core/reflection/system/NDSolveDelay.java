package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.ode.DenseOutputModel;
import org.hipparchus.ode.ODEState;
import org.hipparchus.ode.ODEStateAndDerivative;
import org.hipparchus.ode.OrdinaryDifferentialEquation;
import org.hipparchus.ode.events.ODEEventDetector;
import org.hipparchus.ode.nonstiff.DormandPrince853Integrator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.ODEUtils;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.expression.data.StepTimesOutputModel;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>NDSolve</code> of delay differential equations with constant delays,
 * <code>{y'(t) == f(t, y(t), y(t - tau1), ...), y(t /; t &lt;= t0) == h(t)}</code>: the history
 * <code>h</code> gives the values before <code>t0</code> - a mere value <code>y(t0) == c</code>
 * the constant history <code>c</code> - and the equations are integrated by the method of steps.
 * They may be of a higher order, and hold delayed derivatives, the highest one included. The
 * interval is cut into pieces no longer than the smallest delay, so that every delayed value in a
 * piece lies in the history or in a piece already integrated, which makes each piece an ordinary
 * differential equation.
 */
final class NDSolveDelay {

  /** The tolerances of the integration. */
  private static final double TOLERANCE = 1.0e-11;

  /** The highest order of an equation. */
  private static final int MAX_ORDER = 6;

  /** The number of delays in a row after which a jump of a derivative is smooth enough. */
  private static final int JUMP_LEVELS = 8;

  private static final int MAX_JUMP_TIMES = 1000;

  /** The functions, their right hand sides and histories, and the start of the integration. */
  private final ISymbol timeVar;
  private final ISymbol[] functions;
  private final boolean[] appliedForm;
  /** The right hand sides of the highest derivatives. */
  private final IExpr[] derivatives;
  /** The history of every component of the state and of the highest derivatives. */
  private final IExpr[][] histories;
  /** The orders of the equations, and where the components of a function start in the state. */
  private final int[] order;
  private final int[] offset;
  private final int dimension;
  private final double t0;
  /**
   * The delayed applications <code>y(t - tau)</code> and <code>y'(t - tau)</code>, their delays,
   * function indices and derivative orders.
   */
  private final List<IExpr> delayed = new ArrayList<IExpr>();
  private final List<Double> delays = new ArrayList<Double>();
  private final List<int[]> delayedFunction = new ArrayList<int[]>();
  private final EvalEngine engine;
  /** The values of the histories which are constants, <code>NaN</code> for the others. */
  private double[][] constantHistories;
  /** The values at <code>t0</code> which are given, by their component. */
  private final Map<Integer, Double> startValues = new HashMap<Integer, Double>();
  /** The middle of the piece which is integrated. */
  private double middle;
  /** The pieces integrated so far, joined in one model. */
  private DenseOutputModel model = null;
  /** The options and the events. */
  private final NDSolve.MethodSettings settings;
  /** The state after an action at the end of the range, or <code>null</code>. */
  private double[] finalState = null;

  private NDSolveDelay(ISymbol timeVar, ISymbol[] functions, boolean[] appliedForm,
      int[] order, IExpr[] derivatives, IExpr[][] histories, double t0,
      NDSolve.MethodSettings settings, EvalEngine engine) {
    this.settings = settings;
    this.timeVar = timeVar;
    this.functions = functions;
    this.appliedForm = appliedForm;
    this.derivatives = derivatives;
    this.histories = histories;
    this.order = order;
    this.offset = new int[order.length];
    int size = 0;
    for (int i = 0; i < order.length; i++) {
      offset[i] = size;
      size += order[i];
    }
    this.dimension = size;
    this.t0 = t0;
    this.engine = engine;
  }

  /** Whether equations have delays. */
  enum Kind {
    /** No function is applied to another time than <code>t</code>. */
    NONE,
    /** The delays are constants, or a history is given. */
    CONSTANT,
    /** A delay depends on the time or on the functions, like <code>y(t/2)</code>. */
    VARIABLE
  }

  /** Whether the equations <code>ast.arg1()</code> have delays. */
  static Kind kind(IAST ast, ISymbol timeVar, EvalEngine engine) {
    IAST functionList = ast.arg2().makeList();
    ISymbol[] functions = new ISymbol[functionList.argSize()];
    for (int i = 0; i < functions.length; i++) {
      IExpr function = functionList.get(i + 1);
      if (function.isAST1() && function.first() == timeVar) {
        function = function.head();
      }
      if (!function.isSymbol()) {
        return Kind.NONE;
      }
      functions[i] = (ISymbol) function;
    }
    final Kind[] kind = {Kind.NONE};
    for (IExpr equation : SolveUtils.toEquationList(ast.arg1()).makeList()) {
      if (isHistoryCondition(equation)) {
        if (kind[0] == Kind.NONE) {
          kind[0] = Kind.CONSTANT;
        }
        continue;
      }
      equation.has(e -> {
        if (e.isAST1() && e.first() != timeVar && !e.first().isFree(timeVar)) {
          IExpr head = e.head();
          if (head.isAST1() && head.head().isAST(S.Derivative, 2)) {
            head = head.first();
          }
          if (indexOf(functions, head) >= 0) {
            final double shift = engine.evalN(F.Subtract(e.first(), timeVar)).evalfNaN();
            if (Double.isNaN(shift)) {
              kind[0] = Kind.VARIABLE;
              return true;
            }
            if (shift < 0.0) {
              kind[0] = Kind.CONSTANT;
            }
          }
        }
        return false;
      }, true);
      if (kind[0] == Kind.VARIABLE) {
        break;
      }
    }
    return kind[0];
  }

  /**
   * The solution of a delay differential equation system.
   *
   * @param settings the options and the <code>WhenEvent</code> entries of the equations
   * @return <code>F.NIL</code> if the equations are no delay system of this form
   */
  static @AllowNIL IExpr solve(IAST ast, ISymbol timeVar, double tMin, double tMax,
      NDSolve.MethodSettings settings, EvalEngine engine, boolean ruleForm) {
    IAST equations = SolveUtils.toEquationList(ast.arg1()).makeList();
    IAST functionList = ast.arg2().makeList();
    final int n = functionList.argSize();
    ISymbol[] functions = new ISymbol[n];
    boolean[] appliedForm = new boolean[n];
    for (int i = 0; i < n; i++) {
      IExpr function = functionList.get(i + 1);
      if (function.isSymbol()) {
        functions[i] = (ISymbol) function;
      } else if (function.isAST1() && function.head().isSymbol() && function.first() == timeVar) {
        functions[i] = (ISymbol) function.head();
        appliedForm[i] = true;
      } else {
        return F.NIL;
      }
    }
    IASTAppendable evolution = F.ListAlloc(n);
    IExpr[] given = new IExpr[n];
    IExpr[][] initialValues = new IExpr[n][MAX_ORDER];
    double t0 = Double.NaN;
    for (IExpr equation : equations) {
      if (!equation.isEqual() || equation.argSize() != 2) {
        return F.NIL;
      }
      IExpr lhs = equation.first();
      IExpr rhs = equation.second();
      double start;
      if (isHistoryCondition(equation)) {
        // y(t /; t <= t0) == h(t)
        IExpr condition = lhs.first();
        if (condition.first() != timeVar || !condition.second().isAST(S.LessEqual, 3)
            || condition.second().first() != timeVar) {
          return F.NIL;
        }
        int index = indexOf(functions, lhs.head());
        start = condition.second().second().evalfNaN();
        if (index < 0 || given[index] != null) {
          return F.NIL;
        }
        given[index] = rhs;
      } else if (equation.isFree(timeVar)) {
        // y(t0) == c: the function is this constant before t0
        IExpr head = lhs.isAST1() ? lhs.head() : F.NIL;
        int k = 0;
        if (head.isAST1() && head.head().isAST(S.Derivative, 2)) {
          k = head.head().first().toIntDefault();
          head = head.first();
        }
        int index = head.isPresent() ? indexOf(functions, head) : -1;
        if (index < 0 || k < 0 || k >= MAX_ORDER || !rhs.isNumericFunction(true)
            || initialValues[index][k] != null) {
          return F.NIL;
        }
        start = lhs.first().evalfNaN();
        initialValues[index][k] = rhs;
      } else {
        evolution.append(equation);
        continue;
      }
      if (Double.isNaN(start) || (!Double.isNaN(t0) && start != t0)) {
        return F.NIL;
      }
      t0 = start;
    }
    if (evolution.argSize() != n) {
      return F.NIL;
    }
    int[] order = new int[n];
    IASTAppendable highest = F.ListAlloc(n);
    IASTAppendable toSymbols = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      for (int k = MAX_ORDER; k >= 1 && order[i] == 0; k--) {
        if (!evolution.isFree(ODEUtils.derivative(functions[i], k, timeVar))) {
          order[i] = k;
        }
      }
      if (order[i] == 0) {
        return F.NIL;
      }
      ISymbol dummy = F.Dummy("NDSolve$" + functions[i].getSymbolName());
      highest.append(dummy);
      toSymbols.append(F.Rule(ODEUtils.derivative(functions[i], order[i], timeVar), dummy));
    }
    IExpr[] derivatives = new IExpr[n];
    IExpr solved = engine.evalQuiet(F.SolveDistinct(F.subst(evolution, toSymbols), highest));
    IAST solutionRules = SolveUtils.firstSolutionRules(solved);
    if (solutionRules.isNIL() || solved.argSize() != 1) {
      return F.NIL;
    }
    IExpr[][] histories = new IExpr[n][];
    for (int i = 0; i < n; i++) {
      derivatives[i] = F.subst(highest.get(i + 1), solutionRules);
      if (!derivatives[i].isFree(e -> highest.indexOf(e) > 0, true)) {
        return F.NIL;
      }
      histories[i] = new IExpr[order[i] + 1];
      for (int k = 0; k <= order[i]; k++) {
        if (given[i] != null) {
          histories[i][k] = k == 0 ? given[i] : engine.evaluate(F.D(histories[i][k - 1], timeVar));
        } else if (k < order[i]) {
          if (initialValues[i][k] == null) {
            return F.NIL;
          }
          histories[i][k] = k == 0 ? initialValues[i][k] : F.C0;
        } else {
          histories[i][k] = F.C0;
        }
      }
    }
    if (Double.isNaN(t0) || !(tMax > t0)) {
      return F.NIL;
    }
    final double tolerance = 1.0e-12 * Math.max(1.0, Math.abs(t0));
    if (tMin < t0 - tolerance) {
      // the history gives the values before t0; integrating backwards from it isn't done here
      return F.NIL;
    }
    // a range which starts after t0 is integrated from t0, and the solution is given on the range
    final double domainMin = Math.max(t0, Math.min(tMin, tMax));
    NDSolveDelay system =
        new NDSolveDelay(timeVar, functions, appliedForm, order, derivatives, histories, t0,
            settings, engine);
    for (int i = 0; i < n; i++) {
      for (int k = 0; k < order[i]; k++) {
        if (initialValues[i][k] != null) {
          system.startValues.put(system.offset[i] + k, initialValues[i][k].evalfNaN());
        }
      }
    }
    if (!system.collectDelays() || system.delays.isEmpty()) {
      return F.NIL;
    }
    for (IAST whenEvent : settings.whenEvents) {
      if (!whenEvent.isFree(system.delayed::contains, true)) {
        // an event of a delayed value isn't located
        return F.NIL;
      }
    }
    for (int i = 0; i < n; i++) {
      if (given[i] == null) {
        // Conditions given at `1` = `2` will be interpreted as initial history functions for
        // `1`/;`1`<=`2`.
        Errors.printMessage(ast.topHead(), "ihist", F.list(timeVar, F.num(t0)), engine);
        break;
      }
    }
    if (!system.integrate(tMax)) {
      return F.NIL;
    }
    final double domainMax =
        Double.isNaN(settings.eventStopTime) ? tMax : settings.eventStopTime;
    IASTAppendable solutions = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      IExpr interpolation =
          InterpolatingFunctionExpr.newInstance(system.model, null, t0, system.offset[i],
              system.offset[i] + order[i] - 1, Math.min(domainMin, domainMax), domainMax, null,
              system.finalState);
      IExpr solution = appliedForm[i] ? F.unaryAST1(interpolation, timeVar) : interpolation;
      solutions.append(ruleForm
          ? F.Rule(appliedForm[i] ? F.unaryAST1(functions[i], timeVar) : functions[i], solution)
          : solution);
    }
    if (ruleForm) {
      return F.list(solutions);
    }
    return NDSolve.asRequested(ast, solutions);
  }

  /** Whether the equation is a history <code>y(t /; t &lt;= t0) == h(t)</code>. */
  private static boolean isHistoryCondition(IExpr equation) {
    return equation.isEqual() && equation.first().isAST1()
        && equation.first().first().isAST(S.Condition, 3);
  }

  private static int indexOf(ISymbol[] functions, IExpr head) {
    for (int i = 0; i < functions.length; i++) {
      if (functions[i] == head) {
        return i;
      }
    }
    return -1;
  }

  /**
   * The applications <code>y(t - tau)</code> with a positive constant delay in the right hand
   * sides.
   *
   * @return <code>false</code> if a function is applied to something else than <code>t</code> or
   *         <code>t - tau</code>
   */
  private boolean collectDelays() {
    for (IExpr derivative : derivatives) {
      boolean[] valid = {true};
      collect(derivative, valid);
      if (!valid[0]) {
        return false;
      }
    }
    return true;
  }

  private void collect(IExpr expr, boolean[] valid) {
    if (!expr.isAST()) {
      return;
    }
    IExpr head = expr.head();
    int k = 0;
    if (head.isAST1() && head.head().isAST(S.Derivative, 2)) {
      k = head.head().first().toIntDefault();
      head = head.first();
    }
    int index = expr.isAST1() ? indexOf(functions, head) : -1;
    if (index >= 0) {
      IExpr argument = expr.first();
      if (k < 0 || k > order[index]) {
        valid[0] = false;
        return;
      }
      if (argument == timeVar && k < order[index]) {
        return;
      }
      double shift = engine.evalN(F.Subtract(argument, timeVar)).evalfNaN();
      if (Double.isNaN(shift) || !(shift < 0.0)) {
        valid[0] = false;
        return;
      }
      if (!delayed.contains(expr)) {
        delayed.add(expr);
        delays.add(-shift);
        delayedFunction.add(new int[] {index, k});
      }
      return;
    }
    for (IExpr arg : (IAST) expr) {
      collect(arg, valid);
    }
  }

  /**
   * The value of the derivative <code>k</code> of function <code>i</code> at <code>s</code>, from
   * the history or the pieces.
   */
  private double valueAt(int i, int k, double s) {
    if (s <= t0 || model == null) {
      return !Double.isNaN(constantHistories[i][k]) ? constantHistories[i][k]
          : engine.evalN(F.subst(histories[i][k], F.Rule(timeVar, F.num(Math.min(s, t0)))))
              .evalfNaN();
    }
    ODEStateAndDerivative state = model.getInterpolatedState(Math.min(s, model.getFinalTime()));
    return k < order[i] ? state.getPrimaryState()[offset[i] + k]
        : state.getPrimaryDerivative()[offset[i] + k - 1];
  }

  private double[] derivativesAt(double t, double[] y) {
    engine.checkTimeLimit();
    IASTAppendable rules = F.ListAlloc(dimension + delayed.size() + 1);
    for (int j = 0; j < delayed.size(); j++) {
      final int[] function = delayedFunction.get(j);
      double s = t - delays.get(j);
      // the highest derivative may jump where two pieces meet: the side of this piece counts
      s += (t < middle ? 4.0 : -4.0) * Math.ulp(Math.max(1.0, Math.abs(t)));
      rules.append(F.Rule(delayed.get(j), F.num(valueAt(function[0], function[1], s))));
    }
    for (int i = 0; i < functions.length; i++) {
      for (int k = 0; k < order[i]; k++) {
        rules.append(
            F.Rule(ODEUtils.derivative(functions[i], k, timeVar), F.num(y[offset[i] + k])));
      }
    }
    rules.append(F.Rule(timeVar, F.num(t)));
    double[] result = new double[dimension];
    for (int i = 0; i < functions.length; i++) {
      final int last = offset[i] + order[i] - 1;
      for (int c = offset[i]; c < last; c++) {
        result[c] = y[c + 1];
      }
      result[last] = engine.evalN(F.subst(derivatives[i], rules)).evalfNaN();
      if (Double.isNaN(result[last])) {
        throw new ArithmeticException("NDSolve: the right hand side is not a number");
      }
    }
    return result;
  }

  /**
   * The times after <code>start</code> where a derivative of the solution jumps: the start, moved by
   * the delays any number of times. The jumps lose an order with every delay, so only sums of a
   * few delays matter.
   */
  private TreeSet<Double> jumpTimes(double start, double tMax) {
    TreeSet<Double> times = new TreeSet<Double>();
    List<Double> last = List.of(start);
    for (int level = 0; level < JUMP_LEVELS && times.size() < MAX_JUMP_TIMES; level++) {
      List<Double> next = new ArrayList<Double>();
      for (double time : last) {
        for (double delay : delays) {
          final double jump = time + delay;
          final Double near = times.ceiling(jump - 1.0e-12 * Math.max(1.0, Math.abs(jump)));
          if (jump < tMax
              && (near == null || near > jump + 1.0e-12 * Math.max(1.0, Math.abs(jump)))) {
            times.add(jump);
            next.add(jump);
          }
        }
      }
      last = next;
    }
    return times;
  }

  /** The equations as a system of the first order, which the events and monitors read. */
  private NDSolve.FirstOrderSystem firstOrderSystem(double[] state) {
    IExpr[] stateExpressions = new IExpr[dimension];
    IExpr[] rates = new IExpr[dimension];
    for (int i = 0; i < functions.length; i++) {
      for (int k = 0; k < order[i]; k++) {
        stateExpressions[offset[i] + k] = ODEUtils.derivative(functions[i], k, timeVar);
        rates[offset[i] + k] = k == order[i] - 1 ? derivatives[i]
            : ODEUtils.derivative(functions[i], k + 1, timeVar);
      }
    }
    return new NDSolve.FirstOrderSystem(timeVar, functions, appliedForm, offset, stateExpressions,
        rates, t0, state);
  }

  /** Integrate piece by piece up to <code>tMax</code>. */
  private boolean integrate(double tMax) {
    constantHistories = new double[functions.length][];
    double[] state = new double[dimension];
    for (int i = 0; i < functions.length; i++) {
      constantHistories[i] = new double[order[i] + 1];
      for (int k = 0; k <= order[i]; k++) {
        // a constant history is evaluated once, not at every delayed value
        constantHistories[i][k] = histories[i][k].isFree(timeVar)
            ? engine.evalN(histories[i][k]).evalfNaN()
            : Double.NaN;
        if (k < order[i]) {
          final Double given = startValues.get(offset[i] + k);
          state[offset[i] + k] = given != null ? given : valueAt(i, k, t0);
          if (Double.isNaN(state[offset[i] + k])) {
            return false;
          }
        }
      }
    }
    double piece = Double.MAX_VALUE;
    for (double delay : delays) {
      piece = Math.min(piece, delay);
    }
    final TreeSet<Double> jumps = jumpTimes(t0, tMax);
    final NDSolve.FirstOrderSystem system = firstOrderSystem(state);
    system.rates = this::derivativesAt;
    // created once, so that they go on with the same events in every piece
    final List<ODEEventDetector> detectors = settings.eventDetectors(system, true, engine);
    double from = t0;
    try {
      while (from < tMax) {
        double to = Math.min(tMax, from + piece);
        final Double jump = jumps.higher(from + 1.0e-12 * Math.max(1.0, Math.abs(from)));
        if (jump != null && jump < to + 1.0e-12 * Math.max(1.0, Math.abs(to))) {
          to = jump;
        }
        if (tMax - to < 1.0e-12 * Math.max(1.0, Math.abs(tMax))) {
          to = tMax;
        }
        middle = 0.5 * (from + to);
        final double length = to - from;
        DormandPrince853Integrator integrator = new DormandPrince853Integrator(
            Math.min(1.0e-12, 1.0e-6 * length), length, TOLERANCE, TOLERANCE);
        DenseOutputModel pieceModel = new StepTimesOutputModel();
        integrator.addStepHandler(pieceModel);
        settings.addStepMonitor(integrator, system, engine);
        for (ODEEventDetector detector : detectors) {
          integrator.addEventDetector(detector);
        }
        OrdinaryDifferentialEquation ode = new OrdinaryDifferentialEquation() {
          @Override
          public int getDimension() {
            return dimension;
          }

          @Override
          public double[] computeDerivatives(double t, double[] y) {
            return derivativesAt(t, y);
          }
        };
        settings.resetTimes.clear();
        state = integrator.integrate(settings.monitored(ode, system, engine),
            new ODEState(from, state), to).getPrimaryState();
        if (model == null) {
          model = pieceModel;
        } else {
          // append() measures the gap from the step a lookup last went to, so the lookups of the
          // delayed values are taken back to the end of the model first
          model.getInterpolatedState(model.getFinalTime());
          model.append(pieceModel);
        }
        if (!detectors.isEmpty()) {
          final double near = 1.0e-9 * Math.max(1.0, Math.abs(to));
          if (Double.isNaN(settings.eventStopTime)) {
            double[] changed = Math.abs(settings.lastResetTime - to) <= near //
                ? settings.lastResetState
                : NDSolve.actionsBetweenPieces(detectors, model, to, to == tMax, settings);
            if (changed != null) {
              state = changed.clone();
              if (to == tMax) {
                finalState = state;
              }
            }
          }
          if (!Double.isNaN(settings.eventStopTime)) {
            return true;
          }
          // a new state is a jump of the solution, which the delays repeat
          for (double reset : settings.resetTimes) {
            jumps.addAll(jumpTimes(reset, tMax));
          }
        }
        from = to;
      }
    } catch (MathRuntimeException | ArithmeticException ex) {
      return false;
    }
    return model != null;
  }
}
