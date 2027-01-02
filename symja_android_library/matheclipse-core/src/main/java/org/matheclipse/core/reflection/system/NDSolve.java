package org.matheclipse.core.reflection.system;

import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.apfloat.Apfloat;
import org.hipparchus.analysis.UnivariateFunction;
import org.hipparchus.analysis.solvers.BracketedUnivariateSolver;
import org.hipparchus.analysis.solvers.BracketingNthOrderBrentSolver;
import org.hipparchus.analysis.solvers.RegulaFalsiSolver;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.ode.AbstractIntegrator;
import org.hipparchus.ode.DenseOutputModel;
import org.hipparchus.ode.ODEState;
import org.hipparchus.ode.LocalizedODEFormats;
import org.hipparchus.ode.ODEStateAndDerivative;
import org.hipparchus.ode.OrdinaryDifferentialEquation;
import org.hipparchus.ode.events.Action;
import org.hipparchus.ode.events.AdaptableInterval;
import org.hipparchus.ode.events.EventSlopeFilter;
import org.hipparchus.ode.events.FilterType;
import org.hipparchus.ode.events.ODEEventDetector;
import org.hipparchus.ode.events.ODEEventHandler;
import org.hipparchus.ode.nonstiff.AdamsMoultonIntegrator;
import org.hipparchus.ode.nonstiff.AdaptiveStepsizeIntegrator;
import org.hipparchus.ode.nonstiff.ClassicalRungeKuttaIntegrator;
import org.hipparchus.ode.nonstiff.DormandPrince54Integrator;
import org.hipparchus.ode.nonstiff.DormandPrince853Integrator;
import org.hipparchus.ode.nonstiff.EulerIntegrator;
import org.hipparchus.ode.nonstiff.ExplicitRungeKuttaIntegrator;
import org.hipparchus.ode.nonstiff.GraggBulirschStoerIntegrator;
import org.hipparchus.ode.nonstiff.LutherIntegrator;
import org.hipparchus.ode.nonstiff.MidpointIntegrator;
import org.hipparchus.ode.sampling.ODEStateInterpolator;
import org.hipparchus.ode.sampling.ODEStepHandler;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.AssignedSymbols;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.ThrowException;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.MachineExpression;
import org.matheclipse.core.eval.util.MinimumNormNewton;
import org.matheclipse.core.eval.util.ODEUtils;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.OptionsPattern;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DelayedValueExpr;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.expression.data.StepTimesOutputModel;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.optimization.ProblemPrecision;
import org.matheclipse.external.apfloat.ApfloatTaylorModel;
import org.matheclipse.parser.client.ParserConfig;

/**
 * See: <a href="https://en.wikipedia.org/wiki/Ordinary_differential_equation">Wikipedia:Ordinary
 * differential equation</a>
 */
public class NDSolve extends AbstractFunctionOptionEvaluator {

  /**
   * The highest derivative order which is searched for when the equations are reduced to an
   * explicit first order system. Mirrors the bound {@link DSolve} places on itself and keeps the
   * search for the order of each dependent function finite.
   */
  private static final int MAX_DERIVATIVE_ORDER = 10;

  /**
   * The relative and absolute tolerance the integrator is asked for.
   *
   * <p>
   * Tighter than {@link Config#SPECIAL_FUNCTIONS_TOLERANCE}, which the shared special function code
   * uses. The accuracy of the solution - and of any point located on it, such as the time an event
   * is reached - is bounded by this value, and <code>10^-10</code> leaves a located event roughly
   * <code>10^-10</code> away from where it really is. Tightening the shared constant instead would
   * slow unrelated code for no benefit.
   */
  private static final double TOLERANCE = 1.0e-12;

  /**
   * The largest number of right hand side evaluations a single integration may use.
   *
   * <p>
   * Hipparchus defaults to {@link Integer#MAX_VALUE} and its guide recommends choosing a value
   * suited to the problem. The recommendation binds harder here than for a typical caller: every
   * evaluation substitutes into a symbolic expression and evaluates it numerically, so an equation
   * whose error control collapses into ever smaller steps - approaching a singularity, say - would
   * otherwise run until the engine's own timeout with nothing to show for it.
   */
  private static final int MAX_EVALUATIONS = 100_000;

  /**
   * The largest number of right hand side evaluations a single integration may use when all right
   * hand sides are evaluated by their machine number operations, which take a small fraction of
   * the time of a symbolic evaluation: the budget is about as long in time as
   * {@link #MAX_EVALUATIONS} symbolic evaluations.
   */
  private static final int MAX_MACHINE_EVALUATIONS = 2_000_000;

  /** The smallest step the adaptive integrators may take before they give up. */
  private static final double MIN_STEP = 1.0e-10;

  /**
   * The largest system whose Jacobian is evaluated from its symbolic derivatives. Each entry is a
   * symbolic evaluation, so a larger system takes the finite differences of its right-hand sides,
   * which cost one evaluation of the system per component.
   */
  private static final int SYMBOLIC_JACOBIAN_MAX_DIMENSION = 8;

  /**
   * The largest system whose Jacobian is evaluated from its symbolic derivatives if all of them are
   * translated to machine number operations. The rounding errors of finite differences keep the
   * steps of a very stiff system small.
   */
  private static final int MACHINE_JACOBIAN_MAX_DIMENSION = 50;

  /**
   * The smallest step of the stiff integrator, relative to the size of the times. The fast
   * transients of a stiff system are resolved with steps far below {@link #MIN_STEP}.
   */
  private static final double STIFF_MIN_STEP = 1.0e-14;

  /** The tolerance of functions which algebraic equations determine from the integrated ones. */
  private static final double FOLLOWING_TOLERANCE = 1.0e-3;

  /** The tightest default tolerance of the stiff integrator. */
  private static final double STIFF_TOLERANCE = 1.0e-8;

  /** The number of explicit steps between two checks whether the system has become stiff. */
  private static final int STIFFNESS_CHECK_STEPS = 500;

  /** The first step relative to the way, if the derivatives near the start give no size for it. */
  static final double SMALL_START = 1.0e-9;

  /** The number of explicit steps before the first of these checks. */
  private static final int FIRST_STIFFNESS_CHECK = 50;

  /**
   * The explicit integration only switches when it would still need more than this many steps of
   * the current size to reach its target.
   */
  private static final double STIFFNESS_REMAINING_STEPS = 500.0;

  /** The same at the first check, whose steps may still be small because of a short transient. */
  private static final double FIRST_REMAINING_STEPS = 1.0e5;

  /**
   * The step size times the most negative real part of an eigenvalue of the Jacobian above which a
   * step is bounded by stability rather than accuracy. An explicit Runge-Kutta method is stable up
   * to a few units along the negative real axis, while a step of one unit along a component which
   * has not yet decayed already makes a local error far above the tolerances.
   */
  private static final double STIFFNESS_RATIO = 1.0;

  /** The accuracy an event time is located to, once its step has been bracketed. */
  private static final double EVENT_THRESHOLD = 1.0e-14;

  /**
   * An <code>"Event"</code> function this close to zero where the integration starts, relative to
   * the size of the initial state, starts at zero: it has to move away from it before reaching
   * zero is an event.
   */
  private static final double START_ZERO_TOLERANCE = 1.0e-8;

  /** The least number of points of the range an event function is evaluated at. */
  private static final double EVENT_CHECKS = 1000.0;

  /** The <code>Throw</code> tag which stops the integration at an event. */
  private static final String STOP_INTEGRATION = "StopIntegration";

  /**
   * An explicit first order system <code>s'(t) = f(t, s(t))</code>, reduced from the equations the
   * user wrote.
   *
   * <p>
   * A dependent function <code>y</code> of order <code>n</code> contributes <code>n</code>
   * components to the state vector <code>s</code>, holding <code>y, y', ..., y^(n-1)</code>. The
   * first <code>n-1</code> rows of <code>f</code> are then simply the next component, and only the
   * last row is the equation solved for <code>y^(n)</code>.
   *
   * <p>
   * Every component belongs to the primary state, never to a Hipparchus
   * {@link org.hipparchus.ode.SecondaryODE}: an adaptive integrator controls its step size on the
   * primary state alone, so moving the derivative components into a secondary equation would look
   * tidier while quietly removing them from the error control.
   */
  static final class FirstOrderSystem {
    /** The independent variable. */
    final ISymbol timeVar;

    /** The dependent function symbols, e.g. <code>{u, v}</code>. */
    final ISymbol[] functions;

    /** <code>true</code> where the user wrote <code>y(x)</code> rather than <code>y</code>. */
    final boolean[] appliedForm;

    /** The index in the state vector at which the components of each function start. */
    final int[] offset;

    /** Component <code>i</code> of the state vector, as the expression <code>y^(k)(t)</code>. */
    final IExpr[] stateExpressions;

    /** The right hand side of component <code>i</code> of the state vector. */
    final IExpr[] derivatives;

    /** The point at which the initial conditions are given. */
    final double t0;

    /**
     * The state vector at {@link #t0}, laid out as {@link #layout} says: one number per component
     * if it is <code>null</code>.
     */
    final double[] initialState;

    /**
     * Where the components lie in the state vector the integrator works with, or
     * <code>null</code> if every component is one real number at its own index. A function whose
     * initial value is a list is a vector of numbers, and a complex valued system is integrated as
     * the real system of the real and imaginary parts.
     */
    InterpolatingFunctionExpr.StateLayout layout = null;

    FirstOrderSystem(ISymbol timeVar, ISymbol[] functions, boolean[] appliedForm, int[] offset,
        IExpr[] stateExpressions, IExpr[] derivatives, double t0, double[] initialState) {
      this.timeVar = timeVar;
      this.functions = functions;
      this.appliedForm = appliedForm;
      this.offset = offset;
      this.stateExpressions = stateExpressions;
      this.derivatives = derivatives;
      this.t0 = t0;
      this.initialState = initialState;
    }

    /**
     * The point {@link #t0} and the state there without rounding, <code>null</code> unless every
     * component is given at that point.
     */
    IExpr exactStart = null;
    IExpr[] exactState = null;

    /**
     * The conditions of a boundary value problem without rounding, or <code>null</code>: the
     * component, the point and the value of each.
     */
    int[] boundaryComponents = null;
    IExpr[] boundaryPoints = null;
    IExpr[] boundaryValues = null;

    /**
     * The solution for the function <code>j</code> as it was asked for: <code>y(x)</code> as the
     * second argument asks for the applied form.
     */
    IExpr result(int j, IExpr interpolation, boolean ruleForm) {
      IExpr solution = appliedForm[j] ? F.unaryAST1(interpolation, timeVar) : interpolation;
      return ruleForm //
          ? F.Rule(appliedForm[j] ? F.unaryAST1(functions[j], timeVar) : functions[j], solution)
          : solution;
    }

    /**
     * The factored constant matrix <code>M</code> of equations <code>M.h == f</code> which are
     * linear in the highest derivatives <code>h</code>, or <code>null</code> if the highest
     * derivatives are given explicitly. Row <code>j</code> belongs to equation <code>j</code>,
     * column <code>k</code> to function <code>k</code>. When it is set, the right hand side at the
     * highest derivative of function <code>j</code> holds <code>f</code> of equation
     * <code>j</code>, and the derivatives are found by solving with the matrix.
     */
    org.hipparchus.linear.DecompositionSolver massMatrix = null;

    /** The state component of the highest derivative of every function. */
    int[] highestComponents = null;

    /**
     * The components whose derivative is zero in a system with a {@link #massMatrix}, whose right
     * hand sides don't tell this.
     */
    java.util.BitSet constantComponents = null;

    /** The rules <code>d(t) -> 0</code> of the discrete variables, once they were asked for. */
    private IAST discreteRules = null;

    /**
     * <code>true</code> if <code>expr</code> depends on discrete variables and on nothing else:
     * functions with the derivative zero, which only the actions of events change. The value of
     * such an expression jumps at events and doesn't change between them.
     */
    boolean isDiscrete(IExpr expr) {
      if (discreteRules == null) {
        final IASTAppendable rules = F.ListAlloc();
        for (int i = 0; curve == null && i < derivatives.length; i++) {
          final boolean isConstant = massMatrix == null ? derivatives[i].isZero()
              : constantComponents != null && constantComponents.get(i);
          if (isConstant
              && (constraints == null || !constraints.isAlgebraic(stateExpressions[i]))) {
            rules.append(F.Rule(stateExpressions[i], F.C0));
          }
        }
        if (constraints != null) {
          // such a function at an earlier time only changes in the event which passes its jump
          final java.util.Set<IExpr> discrete = new java.util.HashSet<IExpr>();
          rules.forEach(rule -> discrete.add(rule.first().head()));
          for (IExpr delayed : stateExpressions) {
            if (constraints.isDelayed(delayed, discrete)) {
              rules.append(F.Rule(delayed, F.C0));
            }
          }
        }
        discreteRules = rules;
      }
      return !discreteRules.isEmpty() && !isConstant(expr)
          && isConstant(F.subst(expr, discreteRules));
    }

    /** <code>true</code> if <code>expr</code> depends neither on the time nor on the state. */
    boolean isConstant(IExpr expr) {
      if (!expr.isFree(timeVar)) {
        return false;
      }
      for (ISymbol function : functions) {
        if (!expr.isFree(function)) {
          return false;
        }
      }
      return true;
    }

    /**
     * The curve which algebraic equations leave, when the derivatives follow its tangent rather
     * than the right hand sides, or <code>null</code>.
     */
    ImplicitCurve curve = null;

    /**
     * The algebraic equations which determine the functions that are never differentiated, or
     * <code>null</code>.
     */
    AlgebraicConstraints constraints = null;

    /** The state before the algebraic functions jumped at the start, or <code>null</code>. */
    double[] stateBefore = null;

    /**
     * Ascending times whose states {@link #nodeStates} are known, the solution of a boundary value
     * problem: the trajectory starts anew at each of them. <code>null</code> for an initial value
     * problem.
     */
    double[] nodes = null;

    double[][] nodeStates = null;

    /**
     * The derivatives of a state at a time, if the right hand sides aren't expressions of the state
     * only; <code>null</code> otherwise.
     */
    java.util.function.BiFunction<Double, double[], double[]> rates = null;

    /**
     * Whether the solution may slide along a jump of the right hand sides. Then its slope lies between
     * the values on the two sides.
     */
    boolean isSwitching = false;

    /**
     * This system started at <code>start</code> from <code>state</code>, with the right hand
     * sides <code>derivatives</code>.
     */
    FirstOrderSystem restart(IExpr[] derivatives, double start, double[] state) {
      FirstOrderSystem system = new FirstOrderSystem(timeVar, functions, appliedForm, offset,
          stateExpressions, derivatives, start, state);
      system.massMatrix = massMatrix;
      system.highestComponents = highestComponents;
      system.constantComponents = constantComponents;
      system.curve = curve;
      system.layout = layout;
      system.constraints = constraints;
      return system;
    }

    /**
     * The right hand sides translated to machine number operations of the state components and the
     * time, which are numbers <code>0, ..., dimension()</code> of the point they are evaluated at;
     * an entry is <code>null</code> where a right hand side couldn't be translated.
     */
    MachineExpression[] machineDerivatives(EvalEngine engine) {
      MachineExpression[] result = new MachineExpression[dimension()];
      for (int i = 0; i < result.length; i++) {
        result[i] = machineExpression(derivatives[i], engine);
      }
      return result;
    }

    /** One expression translated like {@link #machineDerivatives(EvalEngine)}. */
    MachineExpression machineExpression(IExpr expr, EvalEngine engine) {
      IExpr[] variables = java.util.Arrays.copyOf(stateExpressions, dimension() + 1);
      variables[dimension()] = timeVar;
      return MachineExpression.compile(expr, variables, engine);
    }

    /** The number of components, each the value of one of the functions or of a derivative. */
    int dimension() {
      return derivatives.length;
    }

    /** The length of the state vector of numbers the integrator works with. */
    int stateDimension() {
      return layout == null ? dimension() : layout.length(dimension());
    }

    /** Component <code>i</code> of the state vector <code>state</code>, as an expression. */
    IExpr value(double[] state, int i) {
      return layout == null ? F.num(state[i]) : layout.read(state, i);
    }

    /**
     * Store the numeric value <code>value</code> as component <code>i</code> of
     * <code>state</code>.
     *
     * @return <code>false</code> if it isn't a value of the component
     */
    boolean store(IExpr value, double[] state, int i) {
      if (layout == null) {
        state[i] = value.evalfNaN();
        return !Double.isNaN(state[i]);
      }
      return layout.write(value, state, i);
    }

    /**
     * The rules which turn an expression written in terms of the dependent functions into one in
     * numbers, e.g. <code>y'(t)-1</code> into <code>3.5-1</code>.
     *
     * <p>
     * The rule for the time variable comes last on purpose: the replacement rewrites the outermost
     * match, so <code>y'(t)</code> is replaced as a whole and the <code>t</code> it contains is
     * never seen on its own.
     *
     * @param t the time to substitute
     * @param state the state vector to substitute
     */
    IAST substitutions(double t, double[] state) {
      IASTAppendable rules = F.ListAlloc(dimension() + 1);
      for (int i = 0; i < dimension(); i++) {
        rules.append(F.Rule(stateExpressions[i], value(state, i)));
      }
      rules.append(F.Rule(timeVar, F.num(t)));
      return rules;
    }

    /**
     * The rules of {@link #substitutions(double, double[])}, together with one for the highest
     * derivative of every function, <code>x'(t)</code> of a first order equation, which is not a
     * component of the state but its derivative.
     *
     * @param t the time to substitute
     * @param state the state vector to substitute
     * @param stateDot the derivative of the state vector at <code>t</code>
     */
    IAST substitutions(double t, double[] state, double[] stateDot) {
      IASTAppendable rules = F.ListAlloc(dimension() + functions.length + 1);
      for (int j = 0; j < functions.length; j++) {
        int blockEnd = (j + 1 < functions.length ? offset[j + 1] : dimension()) - 1;
        rules.append(F.Rule(ODEUtils.derivative(functions[j], blockEnd - offset[j] + 1, timeVar),
            value(stateDot, blockEnd)));
      }
      rules.appendArgs(substitutions(t, state));
      return rules;
    }

    /**
     * Replace the highest derivatives in <code>expr</code>, <code>x'(t)</code> of a first order
     * equation, by their right hand sides. Between the steps the integrator only knows the slope of
     * an interpolation, whose zeros differ from the ones of the right hand side. The derivatives stay
     * where there is no explicit right hand side, or where the solution doesn't always follow it.
     */
    IExpr withExplicitRates(IExpr expr) {
      if (curve != null || massMatrix != null || rates != null || layout != null || isSwitching
          || expr.isFree(S.Derivative, true)) {
        return expr;
      }
      final IASTAppendable rules = F.ListAlloc(functions.length);
      for (int j = 0; j < functions.length; j++) {
        final int blockEnd = (j + 1 < functions.length ? offset[j + 1] : dimension()) - 1;
        if (constraints == null || !constraints.isAlgebraic(stateExpressions[blockEnd])) {
          rules.append(F.Rule(ODEUtils.derivative(functions[j], blockEnd - offset[j] + 1, timeVar),
              derivatives[blockEnd]));
        }
      }
      return F.subst(expr, rules);
    }

    /** The index of the state component <code>expr</code>, e.g. <code>y'(t)</code>, or -1. */
    int componentIndex(IExpr expr) {
      for (int i = 0; i < stateExpressions.length; i++) {
        if (stateExpressions[i].equals(expr)) {
          return i;
        }
      }
      return -1;
    }
  }

  static class FirstODE implements OrdinaryDifferentialEquation {
    private final EvalEngine fEngine;
    private final FirstOrderSystem fSystem;

    /**
     * The speed along the tangent of {@link FirstOrderSystem#curve} at the last evaluation, where
     * the search for the next one starts.
     */
    private double fSpeed;

    /**
     * The right hand sides translated to machine number operations, a <code>null</code> entry for
     * one which couldn't be translated; <code>null</code> if the state isn't one real number per
     * component.
     */
    private final MachineExpression[] fMachine;

    public FirstODE(EvalEngine engine, FirstOrderSystem system) {
      this.fEngine = engine;
      this.fSystem = system;
      this.fSpeed = system.curve != null ? system.curve.initialSpeed : 0.0;
      this.fMachine = system.curve == null && system.layout == null //
          ? system.machineDerivatives(engine)
          : null;
    }

    @Override
    public int getDimension() {
      return fSystem.stateDimension();
    }

    @Override
    public double[] computeDerivatives(double t, double[] state) {
      if (fSystem.curve != null) {
        double[] speed = {fSpeed};
        double[] stateDot = fSystem.curve.derivatives(t, state, speed, fEngine);
        fSpeed = speed[0];
        return stateDot;
      }
      final int dimension = fSystem.dimension();
      final AlgebraicConstraints constraints = fSystem.constraints;
      if (constraints != null) {
        // the algebraic functions take the values which solve their equations, found from the
        // values the state carries
        state = state.clone();
        constraints.solve(t, state);
        double[] stateDot = fMachine != null ? evaluate(t, state)
            : evaluate(fSystem.substitutions(t, state));
        constraints.derivatives(t, state, stateDot);
        return stateDot;
      }
      if (fMachine != null) {
        return evaluate(t, state);
      }
      IAST rules = fSystem.substitutions(t, state);
      if (fSystem.layout == null) {
        return evaluate(rules);
      }
      double[] stateDot = new double[fSystem.stateDimension()];
      for (int i = 0; i < dimension; i++) {
        // a vector right hand side is evaluated once, not once per element
        fSystem.store(fEngine.evalN(F.subst(fSystem.derivatives[i], rules)), stateDot, i);
      }
      if (fSystem.massMatrix != null) {
        // the real and the imaginary parts of the scalar components
        solveMassMatrix(stateDot, 0);
        solveMassMatrix(stateDot, dimension);
      }
      return stateDot;
    }

    /**
     * The derivative of a state of one real number per component, whose numbers the rules
     * <code>rules</code> substitute.
     */
    double[] evaluate(IAST rules) {
      final int dimension = fSystem.dimension();
      double[] stateDot = new double[dimension];
      for (int i = 0; i < dimension; i++) {
        stateDot[i] = fEngine.evalN(F.subst(fSystem.derivatives[i], rules)).evalfNaN();
      }
      solveMassMatrix(stateDot, 0);
      return stateDot;
    }

    private static boolean isFinite(double[] point) {
      for (double value : point) {
        if (!Double.isFinite(value)) {
          return false;
        }
      }
      return true;
    }

    /** <code>true</code> if every right hand side is evaluated by its machine number operations. */
    boolean isMachine() {
      if (fMachine == null) {
        return false;
      }
      for (MachineExpression machine : fMachine) {
        if (machine == null) {
          return false;
        }
      }
      return true;
    }

    /**
     * The derivative of a state of one real number per component at the time <code>t</code>, from
     * the right hand sides in machine numbers. A right hand side which couldn't be translated, or
     * whose value isn't a finite real number, is evaluated symbolically.
     */
    private double[] evaluate(double t, double[] state) {
      // the time limit is checked here, because the machine number evaluation doesn't reach the
      // evaluation engine
      fEngine.checkTimeLimit();
      final int dimension = fSystem.dimension();
      double[] point = java.util.Arrays.copyOf(state, dimension + 1);
      point[dimension] = t;
      double[] stateDot = new double[dimension];
      IAST rules = F.NIL;
      for (int i = 0; i < dimension; i++) {
        double value = fMachine[i] != null ? fMachine[i].value(point) : Double.NaN;
        if (Double.isNaN(value) && isFinite(point)) {
          if (rules.isNIL()) {
            rules = fSystem.substitutions(t, state);
          }
          value = fEngine.evalN(F.subst(fSystem.derivatives[i], rules)).evalfNaN();
        }
        stateDot[i] = value;
      }
      solveMassMatrix(stateDot, 0);
      return stateDot;
    }

    /**
     * Replace the right hand sides <code>f</code> of the highest derivatives in
     * <code>stateDot</code>, starting at <code>shift</code>, by the solution <code>h</code> of
     * <code>M.h == f</code>.
     */
    private void solveMassMatrix(double[] stateDot, int shift) {
      if (fSystem.massMatrix != null) {
        final int[] highest = fSystem.highestComponents;
        double[] force = new double[highest.length];
        for (int j = 0; j < highest.length; j++) {
          force[j] = stateDot[shift + highest[j]];
        }
        double[] solved = fSystem.massMatrix
            .solve(new org.hipparchus.linear.ArrayRealVector(force, false)).toArray();
        for (int j = 0; j < highest.length; j++) {
          stateDot[shift + highest[j]] = solved[j];
        }
      }
    }
  }

  /**
   * The algebraic equations <code>g(t, x, y) == 0</code> of a semi-explicit system of index 1, like
   * <code>y(t)+y(t)^3 == x(t)</code> beside <code>x'(t) == -y(t)</code>, which determine the
   * functions <code>y</code> that are never differentiated.
   *
   * <p>
   * The functions <code>y</code> are components of the state like the others, so that they get
   * an interpolating function of their own; the system is reduced with <code>y'(t) == 0</code> in
   * place of the algebraic equations. At every evaluation of the right hand sides the values of
   * <code>y</code> are found from the algebraic equations by Newton's method, started from the
   * values the state carries, and their derivatives from the derivatives of the equations,
   * <code>g_y.y' == -(g_t + g_x.x')</code>.
   */
  private static final class AlgebraicConstraints {
    /** The most Newton steps for the values of the algebraic functions. */
    private static final int MAX_NEWTON_STEPS = 50;

    /** The same if they are shortened. */
    private static final int MAX_DAMPED_STEPS = 100;

    /** The largest Newton step relative to the largest value which is still taken as converged. */
    private static final double NEWTON_TOLERANCE = 1.0e-10;

    /** The largest relative step which may come from rounding errors. */
    private static final double ROUNDING_LIMIT = 1.0e-6;

    /**
     * The same for the first solution. The steps of the integration get tiny if the values are less
     * exact than this, and the equations may be solved in another way as long as it didn't begin.
     */
    private static final double START_ROUNDING_LIMIT = 1.0e-8;

    /** The number of such steps after which a smaller one isn't expected. */
    private static final int MAX_SMALL_STEPS = 8;

    /** The guess for an algebraic function at the initial point without a condition of its own. */
    private static final double INITIAL_GUESS = 1.0;

    private final EvalEngine fEngine;
    private final ISymbol fTimeVar;
    /** The algebraic functions. */
    private final ISymbol[] fFunctions;
    /** The expressions <code>g</code> of the equations <code>g == 0</code>, in the calls f(t). */
    private final IExpr[] fEquations;
    /** The equations with the algebraic ones replaced, which are reduced to a first order system. */
    final IAST reduced;

    /** The state components of the algebraic functions. */
    private int[] fComponents;
    /** The symbols in place of the state components. */
    private ISymbol[] fVariables;
    /** <code>g</code> in {@link #fVariables}. */
    private IExpr[] fValues;
    /** <code>dg_j/du_i</code> of the state components <code>u_i</code>. */
    private IExpr[][] fStateDerivatives;
    /** <code>dg_j/dt</code>. */
    private IExpr[] fTimeDerivatives;
    private MachineExpression[] fMachineValues;
    private MachineExpression[][] fMachineState;
    private MachineExpression[] fMachineTime;

    /**
     * Whether the algebraic functions weren't integrated but follow from the other components, so
     * that an interpolated state needs {@link #project(ODEStateAndDerivative)}; shared with the
     * equations of the stretches.
     */
    private boolean[] fIsFollowing = new boolean[1];

    /** The last state which was asked for, and what it became. */
    private ODEStateAndDerivative fProjectedFrom = null;
    private ODEStateAndDerivative fProjected = null;

    /**
     * Whether the equations may leave some of the functions open, like the torques of two brakes
     * which hold the same shaft. These functions change as little as possible then.
     */
    private final boolean fIsOpen;

    /** Whether an algebraic function is this component of the state. */
    boolean contains(int component) {
      for (int own : fComponents) {
        if (own == component) {
          return true;
        }
      }
      return false;
    }

    /** Whether <code>call</code> is the value of an algebraic function, whose equation is here. */
    boolean isAlgebraic(IExpr call) {
      return java.util.Arrays.asList(fFunctions).contains(call.head());
    }

    /** Whether an equation says that <code>value</code> is one of the functions some time ago. */
    boolean isDelayed(IExpr value, java.util.Set<IExpr> functions) {
      for (IExpr equation : fEquations) {
        if (!equation.isFree(value)) {
          final boolean[] isOther = new boolean[1];
          final IExpr rest = F.subst(equation, x -> {
            if (x.isAST1() && x.head() instanceof DelayedValueExpr delayed) {
              isOther[0] |= !functions.contains(delayed.function());
              return F.C0;
            }
            return x.equals(value) ? F.C0 : F.NIL;
          });
          if (rest != equation && !isOther[0] && !equation.isFree(DelayedValueExpr.class::isInstance,
              true) && fEngine.evaluate(rest).isZero()) {
            return true;
          }
        }
      }
      return false;
    }

    private AlgebraicConstraints(EvalEngine engine, ISymbol timeVar, ISymbol[] functions,
        IExpr[] equations, IAST reduced, boolean isOpen) {
      this.fIsOpen = isOpen;
      this.fEngine = engine;
      this.fTimeVar = timeVar;
      this.fFunctions = functions;
      this.fEquations = equations;
      this.reduced = reduced;
    }

    /**
     * The algebraic equations of the functions in <code>ast</code> which are never differentiated,
     * and the equations to reduce in their place: <code>y'(t) == 0</code> for each of them and the
     * initial value <code>y(t0)</code> which solves its equation where the other functions have
     * their initial values.
     *
     * @param isOpen whether the equations may leave some of the functions open
     * @return <code>null</code> if every function or none is differentiated, an algebraic function
     *         has no equation of its own, or the initial values can't be found
     */
    static AlgebraicConstraints create(IAST ast, ISymbol timeVar, boolean isOpen,
        EvalEngine engine) {
      ISymbol[] functions = functionSymbols(ast.arg2().makeList(), timeVar);
      if (functions == null) {
        return null;
      }
      IASTAppendable equations = F.ListAlloc();
      IASTAppendable conditions = F.ListAlloc();
      for (IExpr equation : SolveUtils.toEquationList(ast.arg1()).makeList()) {
        if (!equation.isEqual() || equation.argSize() != 2) {
          return null;
        }
        (equation.isFree(timeVar) ? conditions : equations).append(equation);
      }
      java.util.List<ISymbol> algebraic = new java.util.ArrayList<ISymbol>();
      java.util.List<IExpr> algebraicEquations = new java.util.ArrayList<IExpr>();
      boolean[] used = new boolean[equations.size()];
      for (ISymbol function : functions) {
        IExpr call = F.unaryAST1(function, timeVar);
        if (equations.isFree(call) || !equations.isFree(
            x -> x.isAST1() && x.head().isAST(S.Derivative) && x.first().equals(function), true)) {
          continue;
        }
        algebraic.add(function);
      }
      // each function gets an equation of its own, which another function may have to give up
      int[] owner = new int[equations.size()];
      java.util.Arrays.fill(owner, -1);
      for (int k = 0; k < algebraic.size(); k++) {
        if (!assign(k, algebraic, equations, functions, timeVar, owner,
            new boolean[equations.size()])) {
          return null;
        }
      }
      for (int k = 0; k < algebraic.size(); k++) {
        for (int i = 1; i < owner.length; i++) {
          if (owner[i] == k) {
            used[i] = true;
            algebraicEquations.add(engine.evaluate(
                F.Subtract(equations.get(i).first(), equations.get(i).second())));
          }
        }
      }
      if (algebraic.isEmpty() || algebraic.size() == functions.length) {
        return null;
      }
      final int m = algebraic.size();
      // the initial values of the other functions, and guesses for the algebraic ones
      IExpr point = F.NIL;
      IASTAppendable valueRules = F.ListAlloc();
      double[] guesses = new double[m];
      java.util.Arrays.fill(guesses, INITIAL_GUESS);
      IASTAppendable reducedEquations = F.ListAlloc(equations.argSize() + conditions.argSize());
      for (IExpr condition : conditions) {
        IExpr lhs = condition.first();
        IExpr rhs = condition.second();
        int index = lhs.isAST1() ? algebraic.indexOf(lhs.head()) : -1;
        if (index >= 0 && rhs.isNumber()) {
          guesses[index] = rhs.evalfNaN();
          continue;
        }
        if (lhs.isAST1() && (lhs.head().isSymbol() || lhs.isDerivative() != null)
            && lhs.first().isNumber()) {
          if (point.isNIL()) {
            point = lhs.first();
          }
          valueRules.append(F.Rule(lhs, rhs));
        }
        reducedEquations.append(condition);
      }
      if (point.isNIL()) {
        return null;
      }
      ISymbol[] unknowns = new ISymbol[m];
      IASTAppendable toUnknowns = F.ListAlloc(m);
      IASTAppendable starts = F.ListAlloc(m);
      for (int k = 0; k < m; k++) {
        unknowns[k] = F.Dummy("NDSolve$" + algebraic.get(k).getSymbolName());
        toUnknowns.append(F.Rule(F.unaryAST1(algebraic.get(k), point), unknowns[k]));
        starts.append(F.list(unknowns[k], F.num(guesses[k])));
      }
      IASTAppendable initialEquations = F.ListAlloc(m);
      for (IExpr equation : algebraicEquations) {
        // before the start a delayed function has the value it starts with
        IExpr g = F.subst(equation, x -> x.isAST1() && x.head() instanceof DelayedValueExpr delayed
            ? F.unaryAST1(delayed.function(), timeVar) : F.NIL);
        IExpr atStart = F.subst(F.subst(F.subst(g, F.Rule(timeVar, point)), valueRules), toUnknowns);
        initialEquations.append(F.Equal(atStart, F.C0));
      }
      IExpr roots =
          FindRoot.rootsOnly(() -> engine.evalQuiet(F.FindRoot(initialEquations, starts)));
      if (!roots.isList() || roots.argSize() != m) {
        // the equations may have no slope at the given values
        IAST others = starts.map(start -> F.list(start.first(), F.num(INITIAL_GUESS)));
        roots = FindRoot.rootsOnly(() -> engine.evalQuiet(F.FindRoot(initialEquations, others)));
      }
      if (isOpen && (!roots.isList() || roots.argSize() != m)) {
        IExpr[] differences = new IExpr[m];
        java.util.Arrays.setAll(differences, i -> initialEquations.get(i + 1).first());
        final double[] values =
            MinimumNormNewton.solve(differences, unknowns, guesses, engine);
        if (values != null) {
          roots = F.mapRange(0, m, i -> F.Rule(unknowns[i], F.num(values[i])));
        }
      }
      if (!roots.isList() || roots.argSize() != m) {
        return null;
      }
      for (int k = 0; k < m; k++) {
        IExpr rule = roots.get(k + 1);
        if (!rule.isRuleAST() || !rule.first().equals(unknowns[k]) || !rule.second().isReal()) {
          return null;
        }
        reducedEquations.append(F.Equal(F.unaryAST1(algebraic.get(k), point), rule.second()));
      }
      for (int i = 1; i < equations.size(); i++) {
        if (!used[i]) {
          reducedEquations.append(equations.get(i));
        }
      }
      for (ISymbol function : algebraic) {
        reducedEquations.append(F.Equal(ODEUtils.derivative(function, 1, timeVar), F.C0));
      }
      return new AlgebraicConstraints(engine, timeVar, algebraic.toArray(new ISymbol[m]),
          algebraicEquations.toArray(new IExpr[m]), ast.setAtCopy(1, reducedEquations), isOpen);
    }

    /**
     * Find an equation free of the highest derivatives for the function <code>k</code>.
     *
     * @param owner the functions which the equations are assigned to, <code>-1</code> for none
     * @param visited the equations which were tried
     */
    private static boolean assign(int k, java.util.List<ISymbol> algebraic, IAST equations,
        ISymbol[] functions, ISymbol timeVar, int[] owner, boolean[] visited) {
      IExpr call = F.unaryAST1(algebraic.get(k), timeVar);
      for (int i = 1; i < equations.size(); i++) {
        if (visited[i] || equations.get(i).isFree(call)
            || !isFreeOfHighestDerivatives(equations.get(i), equations, functions, timeVar)) {
          continue;
        }
        visited[i] = true;
        if (owner[i] < 0
            || assign(owner[i], algebraic, equations, functions, timeVar, owner, visited)) {
          owner[i] = k;
          return true;
        }
      }
      return false;
    }

    /**
     * Attach the equations to the system reduced from {@link #reduced}.
     *
     * @return <code>false</code> if the equations can't be written in the components of its state
     *         and differentiated
     */
    boolean attach(FirstOrderSystem system) {
      if (system.layout != null || system.curve != null) {
        return false;
      }
      final int n = system.dimension();
      final int m = fFunctions.length;
      int[] components = new int[m];
      for (int k = 0; k < m; k++) {
        components[k] = system.componentIndex(F.unaryAST1(fFunctions[k], fTimeVar));
        if (components[k] < 0) {
          return false;
        }
      }
      ISymbol[] variables = new ISymbol[n];
      IASTAppendable rules = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        variables[i] = F.Dummy();
        rules.append(F.Rule(system.stateExpressions[i], variables[i]));
      }
      IExpr[] values = new IExpr[m];
      IExpr[][] stateDerivatives = new IExpr[m][n];
      IExpr[] timeDerivatives = new IExpr[m];
      for (int j = 0; j < m; j++) {
        values[j] = F.subst(fEquations[j], rules);
        for (ISymbol function : system.functions) {
          if (!values[j].isFree(function)) {
            return false;
          }
        }
        for (int i = 0; i < n; i++) {
          stateDerivatives[j][i] =
              SymbolicJacobian.differentiate(values[j], variables[i], system, fEngine);
          if (stateDerivatives[j][i].isNIL()) {
            return false;
          }
        }
        timeDerivatives[j] =
            SymbolicJacobian.differentiate(values[j], fTimeVar, system, fEngine);
        if (timeDerivatives[j].isNIL()) {
          return false;
        }
      }
      fComponents = components;
      fVariables = variables;
      set(values, stateDerivatives, timeDerivatives);
      system.constraints = this;
      return true;
    }

    private void set(IExpr[] values, IExpr[][] stateDerivatives, IExpr[] timeDerivatives) {
      fValues = values;
      fStateDerivatives = stateDerivatives;
      fTimeDerivatives = timeDerivatives;
      final int m = values.length;
      final int n = fVariables.length;
      IExpr[] point = java.util.Arrays.copyOf(fVariables, n + 1, IExpr[].class);
      point[n] = fTimeVar;
      fMachineValues = new MachineExpression[m];
      fMachineState = new MachineExpression[m][n];
      fMachineTime = new MachineExpression[m];
      for (int j = 0; j < m; j++) {
        fMachineValues[j] = MachineExpression.compile(values[j], point, fEngine);
        for (int i = 0; i < n; i++) {
          fMachineState[j][i] = MachineExpression.compile(stateDerivatives[j][i], point, fEngine);
        }
        fMachineTime[j] = MachineExpression.compile(timeDerivatives[j], point, fEngine);
      }
    }

    /** The equations, in the symbols of the state components, which may hold jumping terms. */
    IExpr[] values() {
      return fValues;
    }

    /**
     * These equations with the jumping terms of a stretch replaced by their values there.
     *
     * @param frozen the rules of the jumping terms
     */
    AlgebraicConstraints freeze(IAST frozen) {
      final int m = fValues.length;
      final int n = fVariables.length;
      IExpr[] values = new IExpr[m];
      IExpr[][] stateDerivatives = new IExpr[m][n];
      IExpr[] timeDerivatives = new IExpr[m];
      for (int j = 0; j < m; j++) {
        values[j] = fEngine.evaluate(F.subst(fValues[j], frozen));
        for (int i = 0; i < n; i++) {
          stateDerivatives[j][i] = fEngine.evaluate(F.subst(fStateDerivatives[j][i], frozen));
        }
        timeDerivatives[j] = fEngine.evaluate(F.subst(fTimeDerivatives[j], frozen));
      }
      AlgebraicConstraints result =
          new AlgebraicConstraints(fEngine, fTimeVar, fFunctions, fEquations, reduced, fIsOpen);
      result.fComponents = fComponents;
      result.fIsFollowing = fIsFollowing;
      result.fVariables = fVariables;
      result.set(values, stateDerivatives, timeDerivatives);
      return result;
    }

    /** <code>dg_j/dy_k</code> at <code>point</code>. */
    private double[][] jacobian(double[] point, IAST[] rules) {
      final int m = fComponents.length;
      double[][] jacobian = new double[m][m];
      for (int j = 0; j < m; j++) {
        for (int k = 0; k < m; k++) {
          int i = fComponents[k];
          jacobian[j][k] =
              value(fMachineState[j][i], fStateDerivatives[j][i], point, rules);
        }
      }
      return jacobian;
    }

    private double value(MachineExpression machine, IExpr expr, double[] point, IAST[] rules) {
      return machineValue(machine, expr, point, rules, fVariables, fTimeVar, fEngine);
    }

    /**
     * The solution <code>x</code> of <code>a.x == b</code>, overwriting <code>b</code>.
     *
     * @throws MathRuntimeException if <code>a</code> is singular or the solution isn't finite,
     *         which ends the integration at the last step like a collapsing step size
     */
    private double[] linearSolve(double[][] a, double[] b) {
      if (!fIsOpen) {
        return regularSolve(a, b);
      }
      try {
        return regularSolve(a, b.clone());
      } catch (MathRuntimeException mre) {
        final double[] x = MinimumNormNewton.linearSolve(a, b);
        if (x == null) {
          throw mre;
        }
        return x;
      }
    }

    private static double[] regularSolve(double[][] a, double[] b) {
      double[] x;
      if (b.length == 1) {
        b[0] /= a[0][0];
        x = b;
      } else {
        x = new org.hipparchus.linear.LUDecomposition(
            new org.hipparchus.linear.Array2DRowRealMatrix(a, false)).getSolver()
                .solve(new org.hipparchus.linear.ArrayRealVector(b, false)).toArray();
      }
      for (double value : x) {
        if (!Double.isFinite(value)) {
          throw new MathIllegalStateException(LocalizedCoreFormats.SINGULAR_MATRIX);
        }
      }
      return x;
    }

    /**
     * Replace the values of the algebraic functions in <code>state</code> by the solution of
     * their equations at <code>t</code>, found by Newton's method from the values there. Where a
     * limiter makes the equations flat on both sides of a steep part, its steps jump from one side
     * to the other; shorter steps are used if it doesn't converge.
     *
     * @throws MathRuntimeException if the equations can't be solved there, where the derivative
     *         of an equation by its function vanishes or Newton's method doesn't converge
     */
    void solve(double t, double[] state) {
      final int n = fVariables.length;
      double[] point = java.util.Arrays.copyOf(state, n + 1);
      point[n] = t;
      double[] solved;
      try {
        solved = newton(point.clone(), false);
      } catch (MathRuntimeException mre) {
        // a step went to where the equations are flat or have no value
        solved = null;
      }
      if (solved == null) {
        solved = newton(point, true);
      }
      if (solved == null) {
        throw new MathIllegalStateException(LocalizedCoreFormats.CONVERGENCE_FAILED);
      }
      fIsSolved = true;
      for (int component : fComponents) {
        state[component] = solved[component];
      }
    }

    /** Whether there was a solution before. */
    private boolean fIsSolved = false;

    /**
     * Newton's method.
     *
     * @param point the state and the time to start from, which is changed
     * @param isDamped whether a step is shortened until it comes nearer to the solution
     * @return <code>null</code> if it doesn't converge
     */
    private double[] newton(double[] point, boolean isDamped) {
      final int m = fComponents.length;
      // the largest step of the last iteration relative to the values
      double lastStep = Double.POSITIVE_INFINITY;
      boolean isSolved = false;
      int smallSteps = 0;
      for (int step = 0; step < (isDamped ? MAX_DAMPED_STEPS : MAX_NEWTON_STEPS); step++) {
        if (isDamped) {
          fEngine.checkTimeLimit();
        }
        IAST[] rules = new IAST[] {F.NIL};
        double[][] jacobian = jacobian(point, rules);
        double[] delta = linearSolve(jacobian, residual(point, rules));
        if (isDamped) {
          point = shortened(point, jacobian, delta);
          if (point == null) {
            return null;
          }
        }
        final double previousStep = lastStep;
        lastStep = 0.0;
        double largestStep = 0.0;
        double largestValue = 1.0;
        for (int k = 0; k < m; k++) {
          int i = fComponents[k];
          if (!isDamped) {
            point[i] -= delta[k];
          }
          lastStep = Math.max(lastStep, Math.abs(delta[k]) / Math.max(1.0, Math.abs(point[i])));
          largestStep = Math.max(largestStep, Math.abs(delta[k]));
          largestValue = Math.max(largestValue, Math.abs(point[i]));
        }
        // a large value leaves its rounding error in the small ones
        isSolved = largestStep <= NEWTON_TOLERANCE * largestValue;
        if (lastStep <= 1.0e-15 || (isSolved && lastStep >= 0.5 * previousStep)) {
          // the last steps only change rounding errors
          break;
        }
        final double limit = fIsSolved ? ROUNDING_LIMIT : START_ROUNDING_LIMIT;
        smallSteps = lastStep <= limit ? smallSteps + 1 : 0;
        if (smallSteps >= MAX_SMALL_STEPS) {
          // near the solution each step is much smaller than the one before; these are the rounding
          // errors where the slopes of a circuit with switches differ by many orders of magnitude
          return point;
        }
      }
      // rounding may keep the last digits moving, but no more than that
      return isSolved ? point : null;
    }

    private double[] residual(double[] point, IAST[] rules) {
      double[] residual = new double[fComponents.length];
      for (int j = 0; j < residual.length; j++) {
        residual[j] = value(fMachineValues[j], fValues[j], point, rules);
      }
      return residual;
    }

    /**
     * The point after the longest part <code>1, 1/2, 1/4, ...</code> of a Newton step which makes
     * the next step with the same slopes smaller.
     *
     * @return <code>null</code> if there is none
     */
    private double[] shortened(double[] point, double[][] jacobian, double[] delta) {
      final double size = size(delta, point);
      for (double part = 1.0; part >= 0x1p-50; part *= 0.5) {
        double[] next = point.clone();
        for (int k = 0; k < delta.length; k++) {
          next[fComponents[k]] -= part * delta[k];
        }
        if (size <= NEWTON_TOLERANCE) {
          return next;
        }
        double[] left = residual(next, new IAST[] {F.NIL});
        if (java.util.Arrays.stream(left).allMatch(Double::isFinite)
            && size(linearSolve(jacobian, left), point) <= (1.0 - 0.25 * part) * size) {
          return next;
        }
      }
      return null;
    }

    /** The largest part of a step relative to the values of the algebraic functions. */
    private double size(double[] delta, double[] point) {
      double size = 0.0;
      for (int k = 0; k < delta.length; k++) {
        size = Math.max(size, Math.abs(delta[k]) / Math.max(1.0, Math.abs(point[fComponents[k]])));
      }
      return size;
    }

    /**
     * The state with the algebraic functions at the solution of their equations. The steps of the
     * integrator follow their derivatives, whose errors add up.
     *
     * @return the given state if the equations have no solution near it
     */
    ODEStateAndDerivative project(ODEStateAndDerivative state) {
      // the events look at the same states one after the other
      if (fProjected != null && fProjectedFrom.getTime() == state.getTime()
          && java.util.Arrays.equals(fProjectedFrom.getPrimaryState(), state.getPrimaryState())
          && java.util.Arrays.equals(fProjectedFrom.getPrimaryDerivative(),
              state.getPrimaryDerivative())) {
        return fProjected;
      }
      final ODEStateAndDerivative result = projected(state);
      fProjectedFrom = state;
      fProjected = result;
      return result;
    }

    /** The equations have changed, as a delayed value in them has. */
    void forgetProjection() {
      fProjected = null;
    }

    private ODEStateAndDerivative projected(ODEStateAndDerivative state) {
      double[] projected = state.getPrimaryState().clone();
      double[] rates = state.getPrimaryDerivative().clone();
      try {
        solve(state.getTime(), projected);
        derivatives(state.getTime(), projected, rates);
      } catch (MathRuntimeException mre) {
        return state;
      }
      return new ODEStateAndDerivative(state.getTime(), projected, rates);
    }

    /** Whether the equations are evaluated without the evaluation engine. */
    boolean isMachine() {
      return !java.util.Arrays.asList(fMachineValues).contains(null)
          && !java.util.Arrays.asList(fMachineTime).contains(null)
          && java.util.Arrays.stream(fMachineState)
              .noneMatch(row -> java.util.Arrays.asList(row).contains(null));
    }

    /**
     * Store the derivatives of the algebraic functions in <code>stateDot</code>, which holds those
     * of the other components, at a state which solves the equations.
     */
    void derivatives(double t, double[] state, double[] stateDot) {
      final int m = fComponents.length;
      final int n = fVariables.length;
      double[] point = java.util.Arrays.copyOf(state, n + 1);
      point[n] = t;
      IAST[] rules = new IAST[] {F.NIL};
      for (int k = 0; k < m; k++) {
        stateDot[fComponents[k]] = 0.0;
      }
      double[] rates = new double[m];
      for (int j = 0; j < m; j++) {
        double rate = value(fMachineTime[j], fTimeDerivatives[j], point, rules);
        for (int i = 0; i < n; i++) {
          if (stateDot[i] != 0.0) {
            rate += value(fMachineState[j][i], fStateDerivatives[j][i], point, rules) * stateDot[i];
          }
        }
        rates[j] = -rate;
      }
      double[] solved;
      try {
        solved = linearSolve(jacobian(point, rules), rates);
      } catch (MathRuntimeException mre) {
        if (!fIsOpen) {
          throw mre;
        }
        // a function which is open here and determined just after it, like the temperature of a
        // fluid which begins to flow, jumps: its next value is found from the equations
        solved = new double[m];
      }
      for (int k = 0; k < m; k++) {
        stateDot[fComponents[k]] = solved[k];
      }
    }

    /** Whether the equations leave some of the functions open at a state. */
    boolean isUndetermined(double t, double[] state) {
      if (!fIsOpen) {
        return false;
      }
      double[] point = java.util.Arrays.copyOf(state, state.length + 1);
      point[state.length] = t;
      try {
        regularSolve(jacobian(point, new IAST[] {F.NIL}), new double[fComponents.length]);
        return false;
      } catch (MathRuntimeException mre) {
        return true;
      }
    }

    /**
     * Turn the derivatives of the right hand sides into those of the system without the algebraic
     * functions, which are functions of the other components and the time themselves. The rows and
     * columns of the algebraic functions become zero.
     *
     * @param state a state which solves the equations
     * @param dfdy the derivatives by the components of the state
     * @param dfdt the derivatives by the time
     * @return the derivatives of the algebraic functions by the components of the state
     */
    double[][] eliminate(double t, double[] state, double[][] dfdy, double[] dfdt) {
      final int m = fComponents.length;
      final int n = fVariables.length;
      boolean[] isAlgebraic = new boolean[n];
      for (int component : fComponents) {
        isAlgebraic[component] = true;
      }
      double[] point = java.util.Arrays.copyOf(state, n + 1);
      point[n] = t;
      IAST[] rules = new IAST[] {F.NIL};
      // the derivatives of the algebraic functions by the other components and, last, by the time
      double[][] slopes = new double[m][n + 1];
      double[][] jacobian = jacobian(point, rules);
      for (int j = 0; j <= n; j++) {
        if (j < n && isAlgebraic[j]) {
          continue;
        }
        double[] column = new double[m];
        for (int k = 0; k < m; k++) {
          column[k] = j < n ? -value(fMachineState[k][j], fStateDerivatives[k][j], point, rules)
              : -value(fMachineTime[k], fTimeDerivatives[k], point, rules);
        }
        column = linearSolve(jacobian, column);
        for (int k = 0; k < m; k++) {
          slopes[k][j] = column[k];
        }
      }
      for (int i = 0; i < n; i++) {
        if (isAlgebraic[i]) {
          continue;
        }
        for (int k = 0; k < m; k++) {
          final double slope = dfdy[i][fComponents[k]];
          dfdy[i][fComponents[k]] = 0.0;
          if (slope != 0.0) {
            for (int j = 0; j < n; j++) {
              dfdy[i][j] += slope * slopes[k][j];
            }
            dfdt[i] += slope * slopes[k][n];
          }
        }
      }
      for (int component : fComponents) {
        java.util.Arrays.fill(dfdy[component], 0.0);
        dfdt[component] = 0.0;
      }
      return slopes;
    }

    /**
     * Replace the entries of the algebraic functions in <code>change</code>, a small change of the
     * state, by the ones which follow from the others.
     *
     * @param slopes the result of {@link #eliminate(double, double[], double[][], double[])}
     */
    void follow(double[][] slopes, double[] change) {
      final double[] others = change.clone();
      for (int k = 0; k < fComponents.length; k++) {
        double sum = 0.0;
        for (int i = 0; i < others.length; i++) {
          // the slope by another algebraic function is zero
          if (slopes[k][i] != 0.0) {
            sum += slopes[k][i] * others[i];
          }
        }
        change[fComponents[k]] = sum;
      }
    }
  }

  /**
   * The dependent functions <code>y</code> or <code>y(t)</code> of a list as symbols.
   *
   * @return <code>null</code> if one is neither
   */
  private static ISymbol[] functionSymbols(IAST functionList, ISymbol timeVar) {
    ISymbol[] functions = new ISymbol[functionList.argSize()];
    for (int j = 0; j < functions.length; j++) {
      IExpr function = functionList.get(j + 1);
      if (function.isSymbol()) {
        functions[j] = (ISymbol) function;
      } else if (function.isAST1() && function.head().isSymbol()
          && function.first().equals(timeVar)) {
        functions[j] = (ISymbol) function.head();
      } else {
        return null;
      }
    }
    return functions;
  }

  /**
   * The partial derivatives of the right hand sides of a {@link FirstOrderSystem}, found
   * symbolically once and evaluated numerically at every step of the stiff integrator.
   */
  private static final class SymbolicJacobian implements StiffIntegrator.Jacobian {
    private final EvalEngine fEngine;
    private final FirstOrderSystem fSystem;
    /** The symbols which stand for the state components in the derivatives. */
    private final ISymbol[] fVariables;
    /** <code>df_i/dy_j</code>. */
    private final IExpr[][] fStateDerivatives;
    /** <code>df_i/dt</code>. */
    private final IExpr[] fTimeDerivatives;
    /**
     * The entries translated to machine number operations of the state variables and the time, or
     * <code>null</code> where they couldn't be translated.
     */
    private final MachineExpression[][] fMachineState;
    private final MachineExpression[] fMachineTime;

    /** The derivatives of the algebraic functions at the last step by the other components. */
    private double[][] fSlopes;

    private SymbolicJacobian(EvalEngine engine, FirstOrderSystem system, ISymbol[] variables,
        IExpr[][] stateDerivatives, IExpr[] timeDerivatives) {
      fEngine = engine;
      fSystem = system;
      fVariables = variables;
      fStateDerivatives = stateDerivatives;
      fTimeDerivatives = timeDerivatives;
      final int n = variables.length;
      IExpr[] point = java.util.Arrays.copyOf(variables, n + 1, IExpr[].class);
      point[n] = system.timeVar;
      fMachineState = new MachineExpression[n][n];
      fMachineTime = new MachineExpression[n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          fMachineState[i][j] = MachineExpression.compile(stateDerivatives[i][j], point, engine);
        }
        fMachineTime[i] = MachineExpression.compile(timeDerivatives[i], point, engine);
      }
    }

    /**
     * The Jacobian of a system of one real number per component, or <code>null</code> if it can't
     * be found symbolically or the system is too large for that; the integrator then uses finite
     * differences.
     */
    static SymbolicJacobian create(FirstOrderSystem system, EvalEngine engine) {
      final AlgebraicConstraints constraints = system.constraints;
      final boolean isLarge = system.dimension() > SYMBOLIC_JACOBIAN_MAX_DIMENSION;
      if (system.layout != null || system.curve != null
          || system.dimension() > MACHINE_JACOBIAN_MAX_DIMENSION
          || (isLarge && constraints != null && !constraints.isMachine())) {
        return null;
      }
      final int n = system.dimension();
      ISymbol[] variables = new ISymbol[n];
      IASTAppendable rules = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        variables[i] = F.Dummy();
        rules.append(F.Rule(system.stateExpressions[i], variables[i]));
      }
      IExpr[][] stateDerivatives = new IExpr[n][n];
      IExpr[] timeDerivatives = new IExpr[n];
      try {
        for (int i = 0; i < n; i++) {
          IExpr rhs = F.subst(system.derivatives[i], rules);
          for (int j = 0; j < n; j++) {
            stateDerivatives[i][j] = differentiate(rhs, variables[j], system, engine);
            if (stateDerivatives[i][j].isNIL()) {
              return null;
            }
          }
          timeDerivatives[i] = differentiate(rhs, system.timeVar, system, engine);
          if (timeDerivatives[i].isNIL()) {
            return null;
          }
        }
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return null;
      }
      SymbolicJacobian jacobian =
          new SymbolicJacobian(engine, system, variables, stateDerivatives, timeDerivatives);
      return isLarge && !jacobian.isMachine() ? null : jacobian;
    }

    /** Whether all derivatives are evaluated without the evaluation engine. */
    private boolean isMachine() {
      return !java.util.Arrays.asList(fMachineTime).contains(null)
          && java.util.Arrays.stream(fMachineState)
              .noneMatch(row -> java.util.Arrays.asList(row).contains(null));
    }

    /**
     * The derivative of <code>rhs</code> with respect to <code>variable</code>, or {@link F#NIL} if
     * it still holds unevaluated derivatives or the dependent functions.
     */
    private static IExpr differentiate(IExpr rhs, ISymbol variable, FirstOrderSystem system,
        EvalEngine engine) {
      if (rhs.isFree(variable)) {
        return F.C0;
      }
      IASTAppendable steps = F.ListAlloc();
      IExpr smooth = withoutSteps(withoutAbs(rhs, variable), variable, steps);
      IExpr derivative = differentiate(smooth, variable, engine);
      if (!steps.isEmpty()) {
        derivative = engine.evaluate(F.subst(derivative, steps));
      }
      if (!derivative.isFree(S.Derivative) || !derivative.isFree(S.D)) {
        return F.NIL;
      }
      for (ISymbol function : system.functions) {
        if (!derivative.isFree(function)) {
          return F.NIL;
        }
      }
      return derivative;
    }

    /**
     * The derivative in which each branch of a <code>Piecewise</code> is differentiated on its own,
     * so that it has a value at the points where two branches meet, too.
     */
    private static IExpr differentiate(IExpr expr, ISymbol variable, EvalEngine engine) {
      java.util.Map<IExpr, ISymbol> parts = new java.util.LinkedHashMap<>();
      IExpr outer = F.subst(expr, x -> x.isAST(S.Piecewise, 3) && x.first().isListOfLists()
          && !x.isFree(variable) ? parts.computeIfAbsent(x, y -> F.Dummy()) : F.NIL);
      if (parts.isEmpty()) {
        return engine.evaluate(F.D(expr, variable));
      }
      IASTAppendable sum = F.PlusAlloc(parts.size() + 1);
      sum.append(engine.evaluate(F.D(outer, variable)));
      IASTAppendable toParts = F.ListAlloc(parts.size());
      parts.forEach((part, symbol) -> {
        toParts.append(F.Rule(symbol, part));
        IAST cases = ((IAST) part.first()).map(branch -> F.list(
            differentiate(branch.first(), variable, engine), branch.second()));
        sum.append(F.Times(engine.evaluate(F.D(outer, symbol)), F.Piecewise(cases,
            differentiate(part.second(), variable, engine))));
      });
      return engine.evaluate(F.subst(sum, toParts));
    }

    /** Write <code>Abs(u)</code> with a conditional, as the components of the state are real. */
    private static IExpr withoutAbs(IExpr expr, ISymbol variable) {
      return F.subst(expr, x -> {
        if (!x.isAbs() || x.isFree(variable)) {
          return F.NIL;
        }
        IExpr u = withoutAbs(x.first(), variable);
        return F.If(F.Less(u, F.C0), F.Negate(u), u);
      });
    }

    /**
     * Replace the functions which are constant between their jumps by symbols.
     *
     * @param steps gets the rules from the symbols to these functions
     */
    private static IExpr withoutSteps(IExpr expr, ISymbol variable, IASTAppendable steps) {
      return F.subst(expr, x -> {
        if (!x.isAST() || x.isFree(variable)) {
          return F.NIL;
        }
        if (x.isAST(S.Mod, 3) && x.second().isFree(variable)) {
          // u-v*Floor(u/v)
          IExpr step = withoutSteps(F.Floor(F.Divide(x.first(), x.second())), variable, steps);
          return F.Subtract(withoutSteps(x.first(), variable, steps),
              F.Times(x.second(), step));
        }
        if (!x.isAST(S.Sign, 2) && !x.isAST(S.UnitStep, 2) && !x.isAST(S.HeavisideTheta, 2)
            && !x.isAST(S.Boole, 2) && !x.isAST(S.Floor, 2) && !x.isAST(S.Ceiling, 2)
            && !x.isAST(S.Round, 2) && !x.isAST(S.IntegerPart, 2)) {
          return F.NIL;
        }
        ISymbol step = F.Dummy();
        steps.append(F.Rule(step, x));
        return step;
      });
    }

    @Override
    public boolean compute(double t, double[] y, double[][] dfdy, double[] dfdt) {
      final int n = fVariables.length;
      if (fSystem.constraints != null) {
        y = y.clone();
        fSystem.constraints.solve(t, y);
      }
      double[] point = java.util.Arrays.copyOf(y, n + 1);
      point[n] = t;
      IAST[] rules = new IAST[] {F.NIL};
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          dfdy[i][j] = value(fMachineState[i][j], fStateDerivatives[i][j], point, rules);
        }
        dfdt[i] = value(fMachineTime[i], fTimeDerivatives[i], point, rules);
      }
      if (fSystem.massMatrix != null) {
        // the rows of the highest derivatives hold the derivatives of the right hand sides f of
        // M.h == f: those of h are found by solving with M, column by column
        final int[] highest = fSystem.highestComponents;
        double[] column = new double[highest.length];
        for (int j = 0; j <= n; j++) {
          for (int k = 0; k < highest.length; k++) {
            column[k] = j < n ? dfdy[highest[k]][j] : dfdt[highest[k]];
          }
          double[] solved = fSystem.massMatrix
              .solve(new org.hipparchus.linear.ArrayRealVector(column, false)).toArray();
          for (int k = 0; k < highest.length; k++) {
            if (j < n) {
              dfdy[highest[k]][j] = solved[k];
            } else {
              dfdt[highest[k]] = solved[k];
            }
          }
        }
      }
      if (fSystem.constraints != null) {
        fSystem.constraints.fIsFollowing[0] = true;
        fSlopes = fSystem.constraints.eliminate(t, y, dfdy, dfdt);
      }
      return true;
    }

    @Override
    public boolean isDerived(int component) {
      return fSystem.constraints != null && fSystem.constraints.contains(component);
    }

    @Override
    public void derive(double t, double[] y) {
      if (fSystem.constraints != null) {
        fSystem.constraints.solve(t, y);
      }
    }

    @Override
    public void deriveChange(double[] change) {
      if (fSystem.constraints != null) {
        fSystem.constraints.follow(fSlopes, change);
      }
    }

    private double value(MachineExpression machine, IExpr derivative, double[] point,
        IAST[] rules) {
      return machineValue(machine, derivative, point, rules, fVariables, fSystem.timeVar, fEngine);
    }
  }

  /**
   * The value of <code>expr</code>, an expression in the symbols <code>variables</code> and the
   * time <code>timeVar</code>, at <code>point</code>, which holds their numbers in this order. It
   * is taken from the machine number operations <code>machine</code> if they give a finite real
   * number.
   *
   * @param machine the translation of <code>expr</code> or <code>null</code>
   * @param rules holds the substitution rules of the point at index 0 once they were needed
   */
  private static double machineValue(MachineExpression machine, IExpr expr, double[] point,
      IAST[] rules, ISymbol[] variables, ISymbol timeVar, EvalEngine engine) {
    if (expr.isZero()) {
      return 0.0;
    }
    if (expr.isNumber()) {
      return expr.evalfNaN();
    }
    if (machine != null) {
      double value = machine.value(point);
      if (!Double.isNaN(value)) {
        return value;
      }
    }
    if (rules[0].isNIL()) {
      final int n = variables.length;
      IASTAppendable substitutions = F.ListAlloc(n + 1);
      for (int i = 0; i < n; i++) {
        substitutions.append(F.Rule(variables[i], F.num(point[i])));
      }
      substitutions.append(F.Rule(timeVar, F.num(point[n])));
      rules[0] = substitutions;
    }
    return engine.evalN(F.subst(expr, rules[0])).evalfNaN();
  }

  /**
   * <code>WhenEvent(cond, action)</code> stays as it is: it only has a meaning among the equations
   * of {@link NDSolve}, which reads it. Its arguments are held, so that the action runs at an event
   * rather than when the equations are evaluated.
   */
  public static final class WhenEvent extends AbstractEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, final EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(ISymbol.HOLDALL);
    }
  }

  public NDSolve() {}

  /** The index of each option of {@link #setUp(ISymbol)} in the option array. */
  static final int METHOD = 0, ACCURACY_GOAL = 1, PRECISION_GOAL = 2;

  @Override
  public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    return solve(withSetOptions(ast), options, engine, true);
  }

  /** The names of the options; the first ones are read from the option array. */
  static final IBuiltInSymbol[] OPTION_NAMES = {S.Method, S.AccuracyGoal, S.PrecisionGoal,
      S.DiscreteVariables, S.DependentVariables, S.EvaluationMonitor, S.InterpolationOrder,
      S.MaxSteps, S.MaxStepSize, S.StepMonitor, S.WorkingPrecision};

  /** The value of each of the {@link #OPTION_NAMES} which isn't changed by <code>SetOptions</code>. */
  static final IExpr[] OPTION_DEFAULTS = {S.Automatic, S.Automatic, S.Automatic, F.CEmptyList,
      S.Automatic, S.None, S.Automatic, S.Automatic, S.Automatic, S.None, S.MachinePrecision};

  /**
   * The call with a rule for every option which has another value than its default by
   * <code>SetOptions</code> and which isn't given in the call.
   */
  public static IAST withSetOptions(IAST ast) {
    final IAST values = OptionsPattern.optionsList(ast.topHead(), false);
    IASTAppendable result = F.NIL;
    for (int i = 0; i < OPTION_NAMES.length; i++) {
      final IBuiltInSymbol name = OPTION_NAMES[i];
      final int position = values.indexOf(x -> x.isRuleAST() && x.first() == name);
      if (position <= 0 || values.get(position).second().equals(OPTION_DEFAULTS[i])
          || ast.exists(x -> x.isRuleAST()
              && (x.first() == name || x.first().isString(name.toString())))) {
        continue;
      }
      if (result.isNIL()) {
        result = ast.copyAppendable();
      }
      result.append(values.get(position));
    }
    return result.isPresent() ? result : ast;
  }

  /** The rules <code>{Method -> Automatic, ...}</code> of the default values. */
  public static IAST optionRules() {
    return F.mapRange(0, OPTION_NAMES.length, i -> F.Rule(OPTION_NAMES[i], OPTION_DEFAULTS[i]));
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, OPTION_NAMES, OPTION_DEFAULTS);
    putMessages(newSymbol);
  }

  /** Define the messages whose texts are the ones of a differential equation solver. */
  static void putMessages(ISymbol symbol) {
    symbol.putMessage(IPatternMatcher.SET, "accg", F.stringx(Errors.NDSOLVE_ACCG));
    symbol.putMessage(IPatternMatcher.SET, "bdmtd", F.stringx(
        "The value of the option `1` is not a known built-in method, a symbol that could be a user-defined method or a list with a name followed by method options."));
    symbol.putMessage(IPatternMatcher.SET, "underdet", F.stringx(
        "There are more dependent variables, `1`, than equations, so the system is underdetermined."));
    symbol.putMessage(IPatternMatcher.SET, "overdet", F.stringx(
        "There are fewer dependent variables, `1`, than equations, so the system is overdetermined."));
    symbol.putMessage(IPatternMatcher.SET, "precw", F.stringx(
        "The precision of the differential equation (`1`) is less than WorkingPrecision (`2`)."));
  }

  /** The calls <code>{y(t), z(t)}</code> of <code>functions</code>. */
  private static IAST calls(IAST functions, ISymbol timeVar) {
    return functions.map(f -> f.isSymbol() ? F.unaryAST1(f, timeVar) : f);
  }

  /** Report that the equations have no solution for the highest derivatives. */
  private static void notSolved(IAST ast, ISymbol timeVar, EvalEngine engine) {
    // The equations could not be solved for the highest derivatives of `1`.
    Errors.printMessage(ast.topHead(), "ndsolve",
        F.list(calls(ast.arg2().makeList(), timeVar)), engine);
  }

  /**
   * Solve the system numerically.
   *
   * <p>
   * Shared by {@link NDSolve} and {@link NDSolveValue}, which differ only in how they hand the
   * solution back: as rules for the dependent functions, or as the functions themselves.
   *
   * @param ast the whole <code>NDSolve(...)</code> or <code>NDSolveValue(...)</code> expression
   * @param options the evaluated values of {@link S#Method}, {@link S#AccuracyGoal} and
   *        {@link S#PrecisionGoal}
   * @param engine the evaluation engine
   * @param ruleForm <code>true</code> to return <code>{{y->InterpolatingFunction(...)}}</code>,
   *        <code>false</code> to return the interpolating function itself
   * @return the solution, or {@link F#NIL} if the equations could not be solved
   */
  /**
   * Whether <code>variable</code> is a call <code>x(...)</code> of one of the functions
   * <code>x</code> to solve for, given like <code>x</code>, <code>x(t)</code> or a list of them.
   */
  private static boolean isDependentFunctionCall(IExpr variable, IExpr dependentVariables) {
    IExpr head = variable.head();
    if (dependentVariables.isList()) {
      return ((IAST) dependentVariables).exists(v -> v.equals(head) || v.head().equals(head));
    }
    return dependentVariables.equals(head) || dependentVariables.head().equals(head);
  }

  /** A partial differential equation, the time range given third and the space range fourth. */
  private static IExpr solvePDE(IAST ast, EvalEngine engine, boolean ruleForm) {
    if (ast.arg2().isList1()) {
      // the solution for {u} is the one for u, in a list if it isn't a rule
      IExpr solution = solvePDE(ast.setAtCopy(2, ast.arg2().first()), engine, ruleForm);
      return solution.isNIL() || ruleForm ? solution : F.list(solution);
    }
    IExpr solution = NDSolvePDE.solve(ast, engine, ruleForm);
    if (solution.isPresent()) {
      return solution;
    }
    // a system, the unknowns written u(x, t), or ends with a flux
    solution = NDSolvePDESystem.solve(ast, engine, ruleForm);
    if (solution.isPresent()) {
      return solution;
    }
    // nonlinear equations, or other ends
    return NDSolveLines.solve(ast, engine, ruleForm);
  }

  /**
   * Take the <code>WhenEvent(cond, action)</code> entries out of the equations, and thread an
   * equation between two lists, <code>{x(0), y(0)} == {0, 1}</code>, into the equations of their
   * elements.
   *
   * @param ast the whole <code>NDSolve(...)</code> expression
   * @param whenEvents receives the <code>WhenEvent</code> entries
   * @return <code>ast</code> with the remaining equations, or <code>ast</code> itself if there was
   *         nothing to take out or to thread
   */
  private static IAST separateEquations(IAST ast, java.util.List<IAST> whenEvents) {
    IExpr equations = ast.arg1();
    if (!(equations.isList() || equations.isAnd() || isWhenEvent(equations)
        || equations.isEqual())) {
      return ast;
    }
    IASTAppendable result = F.ListAlloc();
    boolean[] changed = new boolean[1];
    separateEquations(equations, result, whenEvents, changed);
    return changed[0] ? ast.setAtCopy(1, result) : ast;
  }

  /**
   * <code>WhenEvent(cond, action)</code>, or one of several alternative events
   * <code>WhenEvent(cond, action, "Alternative" -> {group, rank})</code>, or an event
   * <code>"Alternative" -> {group, rank, 1}</code> which other events at the same time precede. A
   * fourth element <code>{s -> x(t), ...}</code> lists the symbols for values before the events, and
   * a fifth one the states which get their new values after all events at the same time. The sixth and
   * the seventh one are the condition with such symbols, and their list.
   */
  private static boolean isWhenEvent(IExpr expr) {
    return expr.isAST(S.WhenEvent, 3) || (expr.isAST(S.WhenEvent, 4)
        && ((IAST) expr).arg3().isRuleAST() && ((IAST) expr).arg3().first().isString("Alternative")
        && ((IAST) expr).arg3().second().isList() && ((IAST) expr).arg3().second().argSize() >= 2
        && ((IAST) expr).arg3().second().argSize() <= 7);
  }

  private static boolean isInequality(IExpr expr) {
    return expr.isAST(S.Less) || expr.isAST(S.LessEqual) || expr.isAST(S.Greater)
        || expr.isAST(S.GreaterEqual);
  }

  /** Whether other events at the same time precede this one. */
  private static boolean isLateEvent(IAST whenEvent) {
    return whenEvent.argSize() == 3 && whenEvent.arg3().second().argSize() > 2
        && ((IAST) whenEvent.arg3().second()).arg3().isOne();
  }

  private static void separateEquations(IExpr expr, IASTAppendable result,
      java.util.List<IAST> whenEvents, boolean[] changed) {
    if (expr.isList() || expr.isAnd()) {
      if (expr.isAnd()) {
        // {y'(x) == y(x) && y(0) == 1} lists the equations of the conjunction
        changed[0] = true;
      }
      for (IExpr arg : (IAST) expr) {
        separateEquations(arg, result, whenEvents, changed);
      }
      return;
    }
    if (isWhenEvent(expr)) {
      whenEvents.add((IAST) expr);
      changed[0] = true;
      return;
    }
    if (expr.isEqual() && expr.first().isList() && expr.second().isList()
        && expr.first().argSize() == expr.second().argSize()) {
      IAST lhs = (IAST) expr.first();
      IAST rhs = (IAST) expr.second();
      for (int i = 1; i < lhs.size(); i++) {
        separateEquations(F.Equal(lhs.get(i), rhs.get(i)), result, whenEvents, changed);
      }
      changed[0] = true;
      return;
    }
    result.append(expr);
  }

  /** The position of the option <code>DiscreteVariables -&gt; ...</code> in the call, or 0. */
  private static int discreteVariablesOption(IAST ast) {
    for (int i = 4; i < ast.size(); i++) {
      if (ast.get(i).isRuleAST() && ast.get(i).first() == S.DiscreteVariables) {
        return i;
      }
    }
    return 0;
  }

  /**
   * <code>DiscreteVariables -&gt; {d1, d2, ...}</code>: each <code>d</code> (or <code>d(t)</code>)
   * keeps its value between the actions of the <code>WhenEvent</code> entries, so it is integrated
   * as one more function with <code>d'(t) == 0</code>. A discrete variable which isn't asked for is
   * solved for and left out of the result, like any other function of the equations.
   *
   * @param ast the whole call
   * @param position the position of the option in <code>ast</code>
   * @return the call with the equations <code>d'(t) == 0</code> and without the option, or
   *         {@link F#NIL} if a discrete variable is neither a symbol nor a call <code>d(t)</code>
   *         or has no initial value
   */
  private static @AllowNIL IAST withDiscreteVariables(IAST ast, int position,
      EvalEngine engine) {
    IExpr timeVar = ast.arg3().first();
    IAST variables = ast.get(position).second().makeList();
    IASTAppendable equations;
    if (ast.arg1().isList()) {
      equations = ((IAST) ast.arg1()).copyAppendable();
    } else {
      equations = F.ListAlloc();
      equations.append(ast.arg1());
    }
    int initialValues = 0;
    for (IExpr equation : equations) {
      if (equation.isEqual() && isInitialValue(equation.first())) {
        initialValues++;
      }
    }
    int missing = 0;
    for (IExpr variable : variables) {
      IExpr d = variable;
      if (variable.isAST() && variable.argSize() == 1 && variable.first().equals(timeVar)) {
        d = variable.head();
      }
      if (!d.isSymbol() || d.isBuiltInSymbol()) {
        // `1` is not a valid variable.
        return Errors.printMessage(ast.topHead(), "ivar", F.list(d), engine);
      }
      final IExpr function = d;
      if (!equations.exists(e -> e.isEqual() && e.first().isAST(function, 2)
          && e.first().first().isNumericFunction(true))) {
        missing++;
      }
      IExpr derivative =
          F.unaryAST1(F.unaryAST1(F.unaryAST1(S.Derivative, F.C1), d), timeVar);
      equations.append(F.Equal(derivative, F.C0));
    }
    if (missing > 0) {
      // The number of constraints (`1`) (initial conditions) is not equal to the total
      // differential order of the system plus the number of discrete variables (`2`).
      return Errors.printMessage(ast.topHead(), "ndnco",
          F.list(F.ZZ(initialValues), F.ZZ(initialValues + missing)), engine);
    }
    return ast.removeAtCopy(position).setAtCopy(1, equations);
  }

  /** Whether <code>lhs</code> is <code>f(t0)</code> or a derivative <code>f'(t0)</code>. */
  private static boolean isInitialValue(IExpr lhs) {
    return lhs.isAST() && lhs.argSize() == 1 && lhs.first().isNumericFunction(true)
        && (lhs.head().isSymbol() && !lhs.head().isBuiltInSymbol() || lhs.isDerivative() != null);
  }

  /**
   * The functions which are differentiated in the equations but not asked for, if all the functions
   * asked for are among the differentiated ones; an empty list otherwise. A function which is never
   * differentiated belongs to them if the equations are as many as the functions with it, like the
   * tension <code>l(t)</code> of a pendulum.
   */
  private static IAST unrequestedFunctions(IAST ast) {
    IAST differentiated = NDSolveValue.unknownFunctions(ast.arg1());
    final IExpr variable = ast.arg3().first();
    if (variable.isSymbol()) {
      IAST all = NDSolveValue.unknownFunctions(ast.arg1(), variable);
      if (all.argSize() > differentiated.argSize()
          && SolveUtils.toEquationList(ast.arg1()).makeList()
              .count(e -> e.isEqual() && !e.isFree(variable)) == all.argSize()) {
        differentiated = all;
      }
    }
    final IAST unknowns = differentiated;
    IAST requested = ast.arg2().makeList();
    if (requested.argSize() == 0 || unknowns.argSize() <= requested.argSize()
        || !requested.forAll(f -> unknowns.indexOf(f.isAST() ? f.head() : f) > 0)) {
      return F.CEmptyList;
    }
    IASTAppendable others = F.ListAlloc(unknowns.argSize());
    for (IExpr unknown : unknowns) {
      if (!requested.exists(f -> unknown.equals(f.isAST() ? f.head() : f))) {
        others.append(unknown);
      }
    }
    return others;
  }

  /**
   * Solve a system in which only some of the dependent functions are asked for: solve for all of
   * them and hand back the requested ones.
   */
  private static @AllowNIL IExpr solveSubset(IAST ast, IAST others, final IExpr[] options,
      EvalEngine engine, boolean ruleForm) {
    IAST requested = ast.arg2().makeList();
    IASTAppendable all = requested.copyAppendable();
    all.appendArgs(others);
    IExpr solution = solve(ast.setAtCopy(2, all), options, engine, true);
    if (!solution.isListOfLists() || solution.argSize() < 1) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(solution.argSize());
    for (IExpr rules : (IAST) solution) {
      IASTAppendable kept = F.ListAlloc(requested.argSize());
      for (IExpr rule : (IAST) rules) {
        if (rule.isRuleAST() && requested.indexOf(rule.first()) > 0) {
          kept.append(rule);
        }
      }
      result.append(kept);
    }
    if (ruleForm) {
      return result;
    }
    return engine.evaluate(F.ReplaceAll(ast.arg2(), result.arg1()));
  }

  /**
   * A problem on a region of one dimension, <code>x &isin; Line({{a}, {b}})</code>, as one on the
   * range <code>{x, a, b}</code>, with a <code>DirichletCondition(u(x) == c, pred)</code> as the
   * values <code>u(a) == c</code> or <code>u(b) == c</code> of the ends where <code>pred</code>
   * holds, and a term <code>NeumannValue(g, pred)</code> as the slope at these ends. An end
   * without a condition has the slope zero, if there is a condition of these forms at all.
   */
  static IAST withoutRegion(IAST ast, EvalEngine engine) {
    IExpr domain = ast.arg3();
    if (domain.isAST(S.Element, 3)) {
      IExpr variable = domain.first().isList1() ? domain.first().first() : domain.first();
      IExpr region = domain.second();
      IExpr a = F.NIL;
      IExpr b = F.NIL;
      if (region.isAST(S.Line, 2) && region.first().isList2() && region.first().first().isList1()
          && region.first().second().isList1()) {
        a = region.first().first().first();
        b = region.first().second().first();
      } else if ((region.isAST(S.Interval, 2) || region.isAST(S.Line, 2))
          && region.first().isList2()) {
        a = region.first().first();
        b = region.first().second();
      }
      if (!variable.isSymbol() || a.isNIL() || !a.isNumericFunction(true)
          || !b.isNumericFunction(true)) {
        return ast;
      }
      ast = ast.setAtCopy(3,
          a.evalfNaN() <= b.evalfNaN() ? F.List(variable, a, b) : F.List(variable, b, a));
    }
    if (!ast.arg3().isList3() || !ast.arg3().first().isSymbol()
        || (ast.argSize() >= 4 && ast.arg4().isList())
        || ast.arg1().isFree(e -> e.isAST(S.DirichletCondition) || e.isAST(S.NeumannValue),
            true)) {
      return ast;
    }
    final IAST range = (IAST) ast.arg3();
    final IExpr x = range.arg1();
    IASTAppendable equations = F.ListAlloc();
    boolean[] hasCondition = new boolean[2];
    for (IExpr equation : ast.arg1().makeList()) {
      if (equation.isAST(S.DirichletCondition, 3) && equation.first().isEqual()) {
        for (int end = 0; end < 2; end++) {
          IAST rule = F.Rule(x, range.get(end + 2));
          if (engine.evaluate(F.subst(equation.second(), rule)).isTrue()) {
            for (IExpr value : F.subst(equation.first(), rule).makeList()) {
              equations.append(value);
            }
            hasCondition[end] = true;
          }
        }
        continue;
      }
      equations.append(equation);
    }
    for (int i = 1; i < equations.size(); i++) {
      IExpr equation = equations.get(i);
      IAST functions = NDSolveValue.unknownFunctions(equation);
      if (!equation.isEqual() || functions.argSize() != 1 || equation.isFree(x)) {
        continue;
      }
      IExpr function = functions.arg1();
      ISymbol highest = F.Dummy();
      java.util.List<IAST> fluxes = new java.util.ArrayList<IAST>();
      java.util.List<ISymbol> markers = new java.util.ArrayList<ISymbol>();
      java.util.function.Function<IExpr, IExpr> toMarkers = e -> {
        if (e.isAST(S.NeumannValue, 3)) {
          fluxes.add((IAST) e);
          markers.add(F.Dummy());
          return markers.get(markers.size() - 1);
        }
        return F.NIL;
      };
      IExpr difference = F.subst(
          F.subst(F.Subtract(equation.first(), equation.second()), toMarkers),
          F.Rule(ODEUtils.derivative((ISymbol) function, 2, x), highest));
      IExpr diffusion = engine.evaluate(F.D(difference, highest));
      if (diffusion.isZero() || !diffusion.isFree(highest) || !diffusion.isFree(function)) {
        continue;
      }
      IExpr[] slope = {F.C0, F.C0};
      IASTAppendable withoutMarkers = F.ListAlloc(markers.size());
      for (int k = 0; k < markers.size(); k++) {
        withoutMarkers.append(F.Rule(markers.get(k), F.C0));
        IExpr factor = engine.evaluate(F.D(difference, markers.get(k)));
        for (int end = 0; end < 2; end++) {
          IAST rule = F.Rule(x, range.get(end + 2));
          if (engine.evaluate(F.subst(fluxes.get(k).arg2(), rule)).isTrue()) {
            // the derivative along the outward normal
            slope[end] = F.Plus(slope[end], F.subst(
                F.Times(end == 0 ? F.CN1 : F.C1, fluxes.get(k).arg1(), factor,
                    F.Power(diffusion, F.CN1)),
                rule));
          }
        }
      }
      equations.set(i, F.Equal(
          F.subst(F.subst(difference, withoutMarkers),
              F.Rule(highest, ODEUtils.derivative((ISymbol) function, 2, x))),
          F.C0));
      for (int end = 0; end < 2; end++) {
        final IExpr at = range.get(end + 2);
        if (!hasCondition[end] && equations.isFree(e -> e.isAST1() && e.first().equals(at)
            && !e.isFree(function), true)) {
          equations.append(
              F.Equal(F.unaryAST1(F.unaryAST1(F.unaryAST1(S.Derivative, F.C1), function), at),
                  engine.evaluate(slope[end])));
        }
      }
    }
    return ast.setAtCopy(1, equations);
  }

  static IExpr solve(IAST ast, final IExpr[] options, EvalEngine engine, boolean ruleForm) {
    ast = withoutRegion(ast, engine);
    if (!ast.arg3().isList()) {
      return F.NIL;
    }
    int discreteOption = discreteVariablesOption(ast);
    if (discreteOption > 0) {
      IAST withDiscrete = withDiscreteVariables(ast, discreteOption, engine);
      return withDiscrete.isPresent() ? solve(withDiscrete, options, engine, ruleForm) : F.NIL;
    }
    IExpr withIndexArguments = solveIndexArguments(ast, options, engine, ruleForm);
    if (withIndexArguments != null) {
      return withIndexArguments;
    }
    IAST indexed = indexedFunctions(ast);
    if (indexed.argSize() > 0) {
      // functions written a(1), u(i): solved for symbols in their place
      IASTAppendable toSymbols = F.ListAlloc(indexed.argSize());
      IASTAppendable fromSymbols = F.ListAlloc(indexed.argSize());
      for (int i = 1; i < indexed.size(); i++) {
        // distinct names, which the solver tells the unknowns apart by
        ISymbol dummy = F.Dummy("NDSolve$f" + i);
        toSymbols.append(F.Rule(indexed.get(i), dummy));
        fromSymbols.append(F.Rule(dummy, indexed.get(i)));
      }
      IExpr solution = solve((IAST) F.subst(ast, toSymbols), options, engine, ruleForm);
      return solution.isPresent() ? F.subst(solution, fromSymbols) : F.NIL;
    }
    if (ast.arg2().makeList().exists(NDSolve::isDerivativeCall)) {
      // solved for the functions, whose derivatives are asked for; not tried a second time
      return solveForDerivatives(ast, options, engine, ruleForm);
    }
    if (!(ast.argSize() >= 4 && ast.arg4().isList())) {
      IAST others = unrequestedFunctions(ast);
      if (others.argSize() > 0) {
        return solveSubset(ast, others, options, engine, ruleForm);
      }
    }
    IExpr equations = AssignedSymbols.replaceIn(ast.arg1(), F.list(ast.arg3().first()));
    if (equations != ast.arg1()) {
      ast = ast.setAtCopy(1, equations);
    }
    final int digits = workingPrecision(ast, engine);
    if (digits < 0) {
      return F.NIL;
    }
    if (digits > 0) {
      IExpr precise = solvePrecisely(ast, digits, options, engine, ruleForm);
      if (precise.isPresent()) {
        return precise;
      }
    }
    // the equations are integrated in machine numbers: a number of arbitrary precision, like a
    // literal of 17 or more digits, would only make every evaluation of a right hand side slow
    IExpr machineEquations = ast.arg1().replaceAll(NDSolve::machineNumber);
    if (machineEquations.isPresent()) {
      ast = ast.setAtCopy(1, machineEquations);
    }
    java.util.List<IAST> whenEvents = new java.util.ArrayList<IAST>();
    ast = separateEquations(ast, whenEvents);
    if (ast.argSize() >= 4 && ast.arg4().isList3()) {
      if (whenEvents.isEmpty()) {
        // a second variable which is never differentiated: a family of ordinary differential
        // equations with a parameter
        IExpr family = NDSolveFamily.solve(ast, engine, ruleForm);
        if (family.isPresent()) {
          return family;
        }
      }
      // a second range: a partial differential equation in one space variable
      IExpr solution = solvePDE(ast, engine, ruleForm);
      if (solution.isNIL() && ast.arg3().isList3()) {
        // the ranges may be given space first: {x, x0, x1}, {t, t0, t1}
        IASTAppendable swapped = ast.copyAppendable();
        swapped.set(3, ast.arg4());
        swapped.set(4, ast.arg3());
        solution = solvePDE(swapped, engine, ruleForm);
      }
      final IExpr time = ast.arg3().first();
      final IExpr space = ast.arg4().first();
      if (solution.isPresent() || !ast.arg1().isFree(x -> x.isAST2()
          && ((x.first().equals(time) && x.second().equals(space))
              || (x.first().equals(space) && x.second().equals(time))),
          true)) {
        // the functions of both variables have no solution as functions of one
        return solution;
      }
    }
    final IAST tRangeList = (IAST) ast.arg3();
    if (!(tRangeList.isAST2() || tRangeList.isAST3())) {
      return F.NIL;
    }
    try {
      if (tRangeList.arg1().isAST() && !tRangeList.arg1().isNumericFunction(true)
          && !isDependentFunctionCall(tRangeList.arg1(), ast.arg2())) {
        // an independent variable like Subscript(a, m): solve for a symbol in its place
        final IExpr variable = tRangeList.arg1();
        final ISymbol dummy = F.Dummy();
        IExpr solution =
            solve((IAST) F.subst(ast, F.Rule(variable, dummy)), options, engine, ruleForm);
        return solution.isPresent() ? F.subst(solution, F.Rule(dummy, variable)) : F.NIL;
      }
      if (!tRangeList.arg1().isSymbol()) {
        // `1` cannot be used as a variable.
        return Errors.printMessage(ast.topHead(), "dsvar", F.list(tRangeList.arg1()), engine);
      }
      final ISymbol timeVar = (ISymbol) tRangeList.arg1();
      IExpr tMinExpr = F.C0;
      IExpr tMaxExpr = tRangeList.arg2();
      if (tRangeList.isAST3()) {
        tMinExpr = tRangeList.arg2();
        tMaxExpr = tRangeList.arg3();
      }
      final double tStart = tMinExpr.evalfNaN();
      final double tEnd = tMaxExpr.evalfNaN();
      if (Double.isNaN(tStart) || Double.isNaN(tEnd)) {
        return F.NIL;
      }
      // a range like {t, 0, -2} is the interval from -2 to 0
      final double tMin = Math.min(tStart, tEnd);
      final double tMax = Math.max(tStart, tEnd);

      final IAST undetermined = undeterminedFunctions(ast, timeVar);
      if (undetermined.isPresent()) {
        // There are more dependent variables, `1`, than equations, so the system is underdetermined.
        return Errors.printMessage(ast.topHead(), "underdet", F.list(undetermined), engine);
      }
      // y(t - tau), y(t /; t <= t0) == h(t): a delay differential equation with its history
      final NDSolveDelay.Kind delay = NDSolveDelay.kind(ast, timeVar, engine);
      DelayHistory history = null;
      final ISymbol[] delayedFunctions = functionSymbols(ast.arg2().makeList(), timeVar);
      final boolean isDelayedEvent = delayedFunctions != null && whenEvents.stream()
          .anyMatch(event -> DelayHistory.isDelayed(event,
              java.util.Arrays.asList(delayedFunctions), timeVar));
      if (delayedFunctions != null && (isDelayedEvent || delay != NDSolveDelay.Kind.NONE)) {
        final IAST delayedEquations = SolveUtils.toEquationList(ast.arg1()).makeList();
        if (isDelayedEvent && delayedEquations.exists(NDSolveDelay::isHistoryCondition)) {
          return Errors.printMessage(ast.topHead(), "error", F.list(F.$str(
              "WhenEvent can't use earlier values of a function which is given before the start.")),
              engine);
        }
        if (!delayedEquations.exists(NDSolveDelay::isHistoryCondition)
            && (isDelayedEvent || whenEvents.stream().anyMatch(IAST::isAST3)
                || DelayHistory.isAlgebraic(delayedEquations, delayedFunctions))) {
          history = new DelayHistory();
          final java.util.List<ISymbol> unknowns = java.util.Arrays.asList(delayedFunctions);
          final IASTAppendable replaced = F.ListAlloc(delayedEquations.argSize());
          for (IExpr equation : delayedEquations) {
            replaced.append(history.replace(equation, unknowns, timeVar, engine));
          }
          for (int i = 0; i < whenEvents.size(); i++) {
            final IExpr event = history.replace(whenEvents.get(i), unknowns, timeVar, engine);
            if (event.isNIL()) {
              return F.NIL;
            }
            whenEvents.set(i, (IAST) event);
          }
          if (replaced.exists(IExpr::isNIL)) {
            return F.NIL;
          }
          ast = ast.setAtCopy(1, replaced);
        }
      }
      if (history == null && delay == NDSolveDelay.Kind.VARIABLE) {
        // The method currently implemented for delay differential equations does not support
        // delays that depend directly on the time variable or dependent variables.
        return Errors.printMessage(ast.topHead(), "cdelay", F.CEmptyList, engine);
      }
      if (history == null && delay == NDSolveDelay.Kind.CONSTANT) {
        MethodSettings settings = MethodSettings.parse(options, ast, tMax - tMin, engine);
        if (settings == null) {
          return F.NIL;
        }
        settings.whenEvents = whenEvents;
        return NDSolveDelay.solve(ast, timeVar, tMin, tMax, settings, engine, ruleForm);
      }
      if (history == null) {
        IAST lowerIndex = reduceIndex(ast, timeVar, engine);
        if (lowerIndex.isPresent()) {
          ast = lowerIndex;
        }
        IExpr eliminated =
            eliminateAlgebraicFunctions(ast, whenEvents, timeVar, options, engine, ruleForm);
        if (eliminated.isPresent()) {
          return eliminated;
        }
      }
      // algebraic equations which can't be solved for their functions in closed form are solved
      // numerically while integrating
      final boolean isOpen = whenEvents.stream().anyMatch(NDSolve::isLateEvent);
      AlgebraicConstraints constraints =
          AlgebraicConstraints.create(ast, timeVar, isOpen, engine);
      final Reduction reduction = new Reduction();
      final IAST reducible = constraints != null ? constraints.reduced : ast;
      FirstOrderSystem system = reduceToFirstOrder(reducible, timeVar, reduction, engine);
      if (system == null) {
        if (reduction.implicit) {
          // Cannot solve to find an explicit formula for the derivatives. `1` will try solving the
          // system as differential-algebraic equations.
          Errors.printMessage(ast.topHead(), "ntdvdae", F.list(S.NDSolve), engine);
          IExpr implicit =
              solveImplicit(ast, whenEvents, timeVar, options, engine, ruleForm);
          if (implicit.isPresent()) {
            return implicit;
          }
          notSolved(ast, timeVar, engine);
        }
        return F.NIL;
      }
      if (constraints != null && !constraints.attach(system)) {
        notSolved(ast, timeVar, engine);
        return F.NIL;
      }
      MethodSettings method = MethodSettings.parse(options, ast, tMax - tMin, engine);
      if (method == null) {
        return F.NIL;
      }
      method.whenEvents = whenEvents;
      if (history != null) {
        if (tMin < system.t0) {
          // there is no history to integrate backwards
          return F.NIL;
        }
        method.setHistory(history, system);
      }
      IExpr solution = integrate(ast, system, tMin, tMax, method, engine, ruleForm);
      if (!ruleForm && reduction.solutions > 1 && constraints == null) {
        warnSeveralSolutions(ast, engine);
      }
      if (!ruleForm || reduction.solutions == 1 || constraints != null
          || !solution.isListOfLists()) {
        return solution;
      }
      // y'(t)^2+y(t)^2 == 1 is solved by the two solutions of y'(t) == Sqrt(1-y(t)^2) and
      // y'(t) == -Sqrt(1-y(t)^2)
      IASTAppendable solutions = ((IAST) solution).copyAppendable();
      final int last = Math.min(reduction.solutions, MAX_DERIVATIVE_SOLUTIONS);
      for (reduction.solution = 2; reduction.solution <= last; reduction.solution++) {
        FirstOrderSystem next = reduceToFirstOrder(reducible, timeVar, reduction, engine);
        if (next != null) {
          IExpr nextSolution = integrate(ast, next, tMin, tMax, method, engine, ruleForm);
          if (nextSolution.isListOfLists()) {
            solutions.appendArgs((IAST) nextSolution);
          }
        }
      }
      return solutions;
    } catch (LimitException le) {
      throw le;
    } catch (NonNumericDerivative nnd) {
      // Encountered non-numerical value for a derivative at `1` == `2`.
      return Errors.printMessage(ast.topHead(), "ndnum",
          F.List(tRangeList.arg1(), F.num(nnd.time)), engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(ast.topHead(), rex, engine);
    }
  }

  /** Report the number of conditions, which isn't the one the equations need. */
  private static void printConstraintCount(IAST ast, int conditions, int dimension,
      EvalEngine engine) {
    // The number of constraints (`1`) (initial conditions) is not equal to the total differential
    // order of the system plus the number of discrete variables (`2`).
    Errors.printMessage(ast.topHead(), "ndnco", F.List(F.ZZ(conditions), F.ZZ(dimension)), engine);
  }

  /** Report that only the first solution branch is given. */
  static void warnSeveralSolutions(IAST ast, EvalEngine engine) {
    // There are multiple solution branches for the equations, but `1` will return only one. Use `2`
    // to get all of the solution branches.
    Errors.printMessage(ast.topHead(), "ndsvb", F.list(ast.topHead(), S.NDSolve), engine);
  }

  /**
   * The calls of all functions of <code>timeVar</code>, if undefined functions which aren't asked
   * for make them more than the equations.
   *
   * @return {@link F#NIL} if there are enough equations
   */
  private static @AllowNIL IAST undeterminedFunctions(IAST ast, ISymbol timeVar) {
    IASTAppendable functions = F.ListAlloc();
    for (IExpr function : ast.arg2().makeList()) {
      functions.append(function.isAST1() ? function.head() : function);
    }
    final int requested = functions.argSize();
    for (IExpr function : NDSolveValue.unknownFunctions(ast.arg1(), timeVar)) {
      if (functions.indexOf(function) <= 0) {
        functions.append(function);
      }
    }
    if (functions.argSize() == requested || functions.argSize() <= SolveUtils
        .toEquationList(ast.arg1()).makeList().count(e -> !e.isFree(timeVar))) {
      return F.NIL;
    }
    return calls(functions, timeVar);
  }

  /**
   * The value of the option <code>WorkingPrecision</code>.
   *
   * @return <code>0</code> for no more digits than a machine number has, <code>-1</code> after a
   *         message about an invalid value
   */
  private static int workingPrecision(IAST ast, EvalEngine engine) {
    for (int i = 4; i < ast.size(); i++) {
      IExpr entry = ast.get(i);
      if (entry.isRuleAST() && entry.first() == S.WorkingPrecision) {
        IExpr value = engine.evaluate(entry.second());
        if (!ProblemPrecision.isValidWorkingPrecision((ISymbol) ast.topHead(), value, engine)) {
          return -1;
        }
        final double digits = value.evalfNaN();
        return digits > ParserConfig.MACHINE_PRECISION ? (int) Math.ceil(digits) : 0;
      }
    }
    return 0;
  }

  /** The most steps of an integration in more than machine precision. */
  private static final int MAX_PRECISE_STEPS = 10000;

  /**
   * Solve an initial value problem with <code>digits</code> digits.
   *
   * @return {@link F#NIL} for a problem which is solved in machine numbers only: with events,
   *         monitors, boundary conditions, complex values, algebraic equations or functions without
   *         a recurrence for their Taylor coefficients
   */
  private static @AllowNIL IExpr solvePrecisely(IAST ast, int digits, IExpr[] options,
      EvalEngine engine, boolean ruleForm) {
    IExpr rangeExpr = ast.arg3();
    if ((ast.argSize() >= 4 && ast.arg4().isList()) || !(rangeExpr.isList2() || rangeExpr.isList3())
        || !rangeExpr.first().isSymbol() || !ast.arg1().isFree(S.WhenEvent)) {
      return F.NIL;
    }
    final IAST range = (IAST) ProblemPrecision.exact(rangeExpr, digits, engine);
    final IAST exact = separateEquations(
        ast.setAtCopy(1, ProblemPrecision.exact(ast.arg1(), digits, engine)),
        new java.util.ArrayList<IAST>());
    final ISymbol timeVar = (ISymbol) range.arg1();
    final IExpr start = range.isAST3() ? range.arg2() : F.C0;
    final IExpr end = range.last();
    if (!Double.isFinite(start.evalfNaN()) || !Double.isFinite(end.evalfNaN())) {
      return F.NIL;
    }
    final boolean ascending = start.evalfNaN() <= end.evalfNaN();
    final IExpr tMin = ascending ? start : end;
    final IExpr tMax = ascending ? end : start;
    final Reduction reduction = new Reduction();
    IASTAppendable solutions = F.ListAlloc();
    for (reduction.solution = 1; reduction.solution <= Math.min(reduction.solutions,
        MAX_DERIVATIVE_SOLUTIONS); reduction.solution++) {
      // the problem is solved in machine numbers if this fails, which prints the messages
      final boolean quiet = engine.isQuietMode();
      FirstOrderSystem system;
      MethodSettings method;
      try {
        engine.setQuietMode(true);
        method = MethodSettings.parse(options, ast, tMax.evalf() - tMin.evalf(), engine);
        system = method == null || method.stepMonitor.isPresent()
            || method.evaluationMonitor.isPresent() ? null
                : reduceToFirstOrder(exact, timeVar, reduction, engine);
      } finally {
        engine.setQuietMode(quiet);
      }
      if (system == null || (system.exactState == null && system.boundaryPoints == null)
          || system.massMatrix != null || system.curve != null || system.layout != null) {
        return F.NIL;
      }
      final Apfloat[] reached = new Apfloat[2];
      final int maxSteps = method.maxStepsGiven ? method.maxEvaluations / 16 : MAX_PRECISE_STEPS;
      if (system.exactState == null) {
        system.exactState = NDSolveTaylor.shoot(timeVar, system, digits, maxSteps, engine);
        if (system.exactState == null) {
          return F.NIL;
        }
      }
      ApfloatTaylorModel model = method.discontinuityProcessing
          ? NDSolveSwitching.solvePrecisely(system, tMin, tMax, digits, maxSteps, engine)
          : null;
      if (model == null) {
        model = NDSolveTaylor.solve(timeVar, system.stateExpressions, system.derivatives,
            system.exactStart, system.exactState, tMin, tMax, digits, maxSteps, reached, engine);
      }
      if (model == null) {
        return F.NIL;
      }
      if (reduction.solution == 1) {
        ProblemPrecision.warn((ISymbol) ast.topHead(), ast.arg1(), digits, engine);
        if (!ruleForm && reduction.solutions > 1) {
          warnSeveralSolutions(ast, engine);
        }
      }
      // null for an end which was reached
      final IExpr domainMin =
          reached[0] == null ? engine.evalN(tMin, digits) : F.num(reached[0].precision(digits));
      final IExpr domainMax =
          reached[1] == null ? engine.evalN(tMax, digits) : F.num(reached[1].precision(digits));
      if (reached[0] != null) {
        Errors.printMessage(ast.topHead(), "ndsz", F.list(timeVar, F.num(domainMin.evalf())), engine);
      }
      if (reached[1] != null) {
        Errors.printMessage(ast.topHead(), "ndsz", F.list(timeVar, F.num(domainMax.evalf())), engine);
      }
      IASTAppendable functions = F.ListAlloc(system.functions.length);
      for (int j = 0; j < system.functions.length; j++) {
        functions.append(system.result(j, InterpolatingFunctionExpr
            .newInstance(model, system.offset[j], domainMin.evalf(), domainMax.evalf())
            .withExactDomain(domainMin, domainMax), ruleForm));
      }
      if (!ruleForm) {
        return asRequested(ast, functions);
      }
      solutions.append(functions);
    }
    return solutions;
  }

  /**
   * How {@link #reduceToFirstOrder} solves equations which are not linear in the highest
   * derivatives.
   */
  private static final class Reduction {
    /** Which of the solutions for the highest derivatives is taken. */
    int solution = 1;

    /** The number of solutions for the highest derivatives. */
    int solutions = 1;

    /** Set if the equations have no solution in closed form for the highest derivatives. */
    boolean implicit = false;
  }

  /** The most solutions for the highest derivatives which are integrated. */
  private static final int MAX_DERIVATIVE_SOLUTIONS = 16;

  /**
   * The highest derivatives of all functions in <code>equations</code>, which are walked through once. A
   * function which is never differentiated has no entry.
   */
  private static java.util.Map<IExpr, Integer> derivativeOrders(IAST equations, ISymbol timeVar) {
    java.util.Map<IExpr, Integer> orders = new java.util.HashMap<>();
    equations.has(x -> {
      if (x.isAST1() && x.first().equals(timeVar) && x.head().isAST1()
          && x.head().head().isAST(S.Derivative, 2)) {
        int order = x.head().head().first().toIntDefault();
        if (order >= 1 && order <= MAX_DERIVATIVE_ORDER) {
          orders.merge(x.head().first(), order, Math::max);
        }
      }
      return false;
    }, true);
    return orders;
  }

  /**
   * Solve equations which can't be solved for the highest derivatives in closed form, like
   * <code>y'(t)+Sin(y'(t)) == y(t)</code>: with a new function <code>p(t)</code> for
   * <code>y'(t)</code> they are the algebraic equation <code>p(t)+Sin(p(t)) == y(t)</code> beside
   * <code>y'(t) == p(t)</code>, which is solved numerically while integrating.
   */
  private static @AllowNIL IExpr solveImplicit(IAST ast, java.util.List<IAST> whenEvents,
      ISymbol timeVar, final IExpr[] options, EvalEngine engine, boolean ruleForm) {
    ISymbol[] functions = functionSymbols(ast.arg2().makeList(), timeVar);
    if (functions == null) {
      return F.NIL;
    }
    IAST equations = SolveUtils.toEquationList(ast.arg1()).makeList();
    IASTAppendable speeds = F.ListAlloc(functions.length);
    IASTAppendable definitions = F.ListAlloc(functions.length);
    IExpr replaced = equations;
    java.util.Map<IExpr, Integer> orders = derivativeOrders(equations, timeVar);
    for (ISymbol function : functions) {
      final int order = orders.getOrDefault(function, 0);
      if (order == 0) {
        return F.NIL;
      }
      final ISymbol speed = F.Dummy("NDSolve$" + function.getSymbolName() + "$speed");
      final IExpr derivativeHead = ODEUtils.derivative(function, order, timeVar).head();
      replaced = F.subst(replaced, x -> x.isAST1() && x.head().equals(derivativeHead)
          ? F.unaryAST1(speed, x.first())
          : F.NIL);
      speeds.append(speed);
      definitions.append(F.Equal(ODEUtils.derivative(function, order, timeVar),
          F.unaryAST1(speed, timeVar)));
    }
    IASTAppendable allEquations = ((IAST) replaced).copyAppendable();
    allEquations.appendArgs(definitions);
    allEquations.appendAll(whenEvents);
    return solveSubset(ast.setAtCopy(1, allEquations), speeds, options, engine, ruleForm);
  }

  /** The most differentiations of an algebraic equation in {@link #reduceIndex}. */
  private static final int MAX_INDEX = 8;

  /**
   * Lower the index of a system with an algebraic equation <code>g == 0</code> which is free of
   * the functions that are never differentiated, like the pendulum
   * <code>x''(t) == -l(t)*x(t), y''(t) == -l(t)*y(t)-1, x(t)^2+y(t)^2 == 1</code>: <code>g</code>
   * is differentiated, with the highest derivatives replaced by their equations, until such a
   * function appears, which the equation then determines.
   *
   * @return <code>ast</code> with the differentiated equations, or {@link F#NIL} if there is none
   */
  private static @AllowNIL IAST reduceIndex(IAST ast, ISymbol timeVar, EvalEngine engine) {
    ISymbol[] functions = functionSymbols(ast.arg2().makeList(), timeVar);
    if (functions == null) {
      return F.NIL;
    }
    IASTAppendable differential = F.ListAlloc();
    IASTAppendable algebraic = F.ListAlloc();
    IASTAppendable result = F.ListAlloc();
    for (IExpr equation : SolveUtils.toEquationList(ast.arg1()).makeList()) {
      if (!equation.isEqual() || equation.argSize() != 2) {
        return F.NIL;
      }
      if (equation.isFree(timeVar)) {
        result.append(equation);
      } else if (equation.isFree(x -> x.isAST(S.Derivative), true)) {
        algebraic.append(equation);
      } else {
        differential.append(equation);
      }
    }
    IASTAppendable highestRules = F.ListAlloc();
    IASTAppendable highest = F.ListAlloc();
    IASTAppendable undifferentiated = F.ListAlloc();
    java.util.Map<IExpr, Integer> orders = derivativeOrders(differential, timeVar);
    for (ISymbol function : functions) {
      int order = orders.getOrDefault(function, 0);
      if (order == 0) {
        undifferentiated.append(function);
      } else {
        ISymbol dummy = F.Dummy("NDSolve$" + function.getSymbolName());
        highest.append(dummy);
        highestRules.append(F.Rule(ODEUtils.derivative(function, order, timeVar), dummy));
      }
    }
    if (undifferentiated.argSize() == 0 || highest.argSize() == 0
        || differential.argSize() != highest.argSize()
        || !algebraic.exists(g -> isFreeOfAll(g, undifferentiated))) {
      return F.NIL;
    }
    IExpr solution = engine
        .evalQuiet(F.SolveDistinct(F.subst(differential, highestRules), highest));
    IAST solutionRules = SolveUtils.firstSolutionRules(solution);
    if (solutionRules.isNIL() || solution.argSize() != 1
        || solutionRules.argSize() != highest.argSize()) {
      return F.NIL;
    }
    for (IExpr equation : algebraic) {
      if (!isFreeOfAll(equation, undifferentiated)) {
        result.append(equation);
        continue;
      }
      IExpr g = F.Subtract(equation.first(), equation.second());
      for (int k = 0; k < MAX_INDEX && isFreeOfAll(g, undifferentiated); k++) {
        IExpr derivative = engine.evaluate(F.D(g, timeVar));
        g = engine.evaluate(
            F.Expand(F.subst(F.subst(derivative, highestRules), solutionRules)));
      }
      if (isFreeOfAll(g, undifferentiated)) {
        return F.NIL;
      }
      result.append(F.Equal(g, F.C0));
    }
    result.appendArgs(differential);
    return ast.setAtCopy(1, result);
  }

  /**
   * Whether <code>equation</code> has derivatives of the functions only below their highest order
   * in <code>equations</code>, which are components of the state like the functions themselves.
   */
  private static boolean isFreeOfHighestDerivatives(IExpr equation, IAST equations,
      ISymbol[] functions, ISymbol timeVar) {
    if (equation.isFree(x -> x.isAST(S.Derivative), true)) {
      return true;
    }
    java.util.Map<IExpr, Integer> orders = derivativeOrders(equations, timeVar);
    for (ISymbol function : functions) {
      int order = orders.getOrDefault(function, 0);
      if (order > 0 && !equation.isFree(ODEUtils.derivative(function, order, timeVar))) {
        return false;
      }
    }
    return true;
  }

  private static boolean isFreeOfAll(IExpr expr, IAST functions) {
    return functions.forAll(f -> expr.isFree(f, true));
  }

  /** The time limit of the algebraic solution in {@link #separateAlgebraicFunctions}. */
  private static final long SEPARATE_SOLVE_MILLIS = 3000L;

  /**
   * A function which the equations never differentiate, but which only appears in equations with
   * derivatives, like <code>y(t)</code> in <code>y(t)*q'(t)+2*q(t)==0</code> and
   * <code>y(t)*(q'(t)+4*q(t))==3*(1+t)*q(t)</code>: the equations are solved together for the
   * highest derivatives and the functions which are never differentiated, and replaced by the
   * solution, <code>q'(t)==...</code> and <code>y(t)==...</code>. Of several solutions the one is
   * taken whose value of such a function is nearest to its initial value, or without one to the
   * guess which the algebraic functions start from.
   *
   * @return the explicit equations, or {@link F#NIL} if every function which is never
   *         differentiated has an equation free of derivatives, or the equations have no single
   *         solution
   */
  private static @AllowNIL IAST separateAlgebraicFunctions(IAST equations, IAST conditions,
      ISymbol[] functions, ISymbol timeVar, EvalEngine engine) {
    final int n = functions.length;
    if (equations.argSize() != n) {
      return F.NIL;
    }
    IExpr[] unknownCalls = new IExpr[n];
    ISymbol[] unknowns = new ISymbol[n];
    IASTAppendable toUnknowns = F.ListAlloc(n);
    boolean needed = false;
    java.util.Map<IExpr, Integer> orders = derivativeOrders(equations, timeVar);
    for (int j = 0; j < n; j++) {
      int order = orders.getOrDefault(functions[j], 0);
      unknownCalls[j] = order > 0 ? ODEUtils.derivative(functions[j], order, timeVar)
          : F.unaryAST1(functions[j], timeVar);
      if (order == 0) {
        final IExpr call = unknownCalls[j];
        if (!equations.isFree(call) && !equations.exists(equation -> !equation.isFree(call)
            && equation.isFree(x -> x.isAST(S.Derivative), true))) {
          // no equation free of derivatives determines the function
          needed = true;
        }
      }
      unknowns[j] = F.Dummy("NDSolve$" + functions[j].getSymbolName());
      toUnknowns.append(F.Rule(unknownCalls[j], unknowns[j]));
    }
    if (!needed) {
      return F.NIL;
    }
    IAST system = F.mapList(equations, equation -> F.subst(equation, toUnknowns));
    // a hard algebraic system leaves the equations to the other ways of the solver
    IExpr solutions = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Solve(system, F.List(unknowns))), SEPARATE_SOLVE_MILLIS);
    if (!solutions.isListOfLists()) {
      return F.NIL;
    }
    IAST chosen = F.NIL;
    double distance = Double.POSITIVE_INFINITY;
    int candidates = 0;
    // a solution without a distance, which can't be told apart from others
    boolean undecided = false;
    for (IExpr solution : (IAST) solutions) {
      IExpr[] values = new IExpr[n];
      for (IExpr rule : (IAST) solution) {
        for (int j = 0; j < n; j++) {
          if (rule.isRuleAST() && rule.first().equals(unknowns[j])
              && rule.second().isFree(x -> x.isSymbol() && contains(unknowns, x), true)) {
            values[j] = rule.second();
          }
        }
      }
      if (java.util.Arrays.asList(values).contains(null)) {
        continue;
      }
      candidates++;
      double d = initialValueDistance(values, unknownCalls, conditions, functions, timeVar, engine);
      if (Double.isNaN(d)) {
        undecided = true;
      }
      if (chosen.isNIL() || d < distance) {
        IASTAppendable explicit = F.ListAlloc(n);
        for (int j = 0; j < n; j++) {
          explicit.append(F.Equal(unknownCalls[j], values[j]));
        }
        chosen = explicit;
        distance = Double.isNaN(d) ? Double.POSITIVE_INFINITY : d;
      }
    }
    // several solutions and no initial point which tells them all apart, in whatever order the
    // solutions come
    return candidates > 1 && undecided ? F.NIL : chosen;
  }

  private static boolean contains(ISymbol[] symbols, IExpr x) {
    for (ISymbol symbol : symbols) {
      if (symbol == x) {
        return true;
      }
    }
    return false;
  }

  /**
   * How far the values of a solution for the functions which are never differentiated,
   * <code>y(t)==g(t, q(t))</code>, are from their initial values <code>y(t0)==c</code>, where the
   * other functions have their initial values; a function without an initial value is compared
   * with {@link AlgebraicConstraints#INITIAL_GUESS}.
   *
   * @return {@link Double#NaN} if there is no initial point or no value is numeric
   */
  private static double initialValueDistance(IExpr[] values, IExpr[] unknownCalls,
      IAST conditions, ISymbol[] functions, ISymbol timeVar, EvalEngine engine) {
    double distance = Double.NaN;
    for (int j = 0; j < values.length; j++) {
      if (!unknownCalls[j].isAST1() || !unknownCalls[j].head().equals(functions[j])) {
        continue;
      }
      // the initial value of the function, or the guess for it at the initial point of the others
      IExpr t0 = F.NIL;
      IExpr given = F.num(AlgebraicConstraints.INITIAL_GUESS);
      for (IExpr condition : conditions) {
        if (condition.isEqual() && condition.first().isAST1()
            && condition.first().head().isSymbol() && condition.first().first().isNumber()) {
          if (condition.first().head().equals(functions[j])) {
            t0 = condition.first().first();
            given = condition.second();
            break;
          }
          if (t0.isNIL()) {
            t0 = condition.first().first();
          }
        }
      }
      if (t0.isNIL()) {
        continue;
      }
      IASTAppendable rules = F.ListAlloc();
      for (IExpr other : conditions) {
        if (other.isEqual() && other.first().isAST1() && other.first().first().equals(t0)
            && other.first().head().isSymbol()) {
          rules.append(F.Rule(other.first(), other.second()));
        }
      }
      IExpr atStart = F.subst(F.subst(values[j], F.Rule(timeVar, t0)), rules);
      double value = engine.evalQuiet(F.N(atStart)).evalfNaN();
      double target = engine.evalQuiet(F.N(given)).evalfNaN();
      if (Double.isFinite(value) && Double.isFinite(target)) {
        double d = Math.abs(value - target);
        distance = Double.isNaN(distance) ? d : distance + d;
      }
    }
    return distance;
  }

  /**
   * Whether an event sets a function in an algebraic equation, and the equation also contains a
   * further function which is never differentiated or has the function in the factor of its unknown.
   * This factor may vanish for some of the values which the events set, although all equations
   * together determine the functions: they aren't solved one after the other.
   *
   * @param unknown stands for the function which the equation would be solved for
   * @param j the index of this function
   */
  private static boolean isSwitched(IExpr equation, ISymbol unknown, IAST equations,
      java.util.List<IAST> whenEvents, ISymbol[] functions, int j, ISymbol timeVar,
      EvalEngine engine) {
    boolean isCoupled = false;
    java.util.List<IExpr> switches = new java.util.ArrayList<>();
    for (int k = 0; k < functions.length; k++) {
      final ISymbol other = functions[k];
      final IExpr call = F.unaryAST1(other, timeVar);
      if (k == j || equation.isFree(call)) {
        continue;
      }
      if (whenEvents.stream().anyMatch(event -> event.argSize() >= 2 && !event.second()
          .isFree(x -> x.isRuleAST() && x.first().equals(call), false))) {
        switches.add(call);
      } else if (equations.isFree(
          x -> x.isAST1() && x.head().isAST(S.Derivative) && x.first().equals(other), true)) {
        isCoupled = true;
      }
    }
    if (switches.isEmpty() || isCoupled || !equation.isEqual()) {
      return !switches.isEmpty() && isCoupled;
    }
    final IExpr factor =
        engine.evalQuiet(F.D(F.Subtract(equation.first(), equation.second()), unknown));
    return switches.stream().anyMatch(call -> !factor.isFree(call));
  }

  /**
   * A function which the equations never differentiate is fixed by an algebraic equation alone,
   * like <code>z(t)==2*x(t)</code> beside <code>x'(t)==-x(t)+z(t)</code>. The equation is solved
   * for it and the solution substituted into the other equations; the smaller system is integrated
   * and the function follows from its solution. The conditions on the function, like
   * <code>z(0)==2</code>, are implied by the others and dropped.
   *
   * @param ast the <code>NDSolve(...)</code> expression with the equations as a list
   * @param whenEvents the <code>WhenEvent(...)</code> entries taken out of the equations
   * @return {@link F#NIL} if every function is differentiated, or if a function which is not
   *         could not be solved for uniquely
   */
  private static IExpr eliminateAlgebraicFunctions(IAST ast, java.util.List<IAST> whenEvents,
      ISymbol timeVar, IExpr[] options, EvalEngine engine, boolean ruleForm) {
    IAST functionList = ast.arg2().makeList();
    int numberOfFunctions = functionList.argSize();
    ISymbol[] functions = functionSymbols(functionList, timeVar);
    if (functions == null) {
      return F.NIL;
    }
    IASTAppendable equations = F.ListAlloc();
    IASTAppendable conditions = F.ListAlloc();
    for (IExpr equation : SolveUtils.toEquationList(ast.arg1()).makeList()) {
      (equation.isFree(timeVar) ? conditions : equations).append(equation);
    }
    IAST separated = separateAlgebraicFunctions(equations, conditions, functions, timeVar, engine);
    if (separated.isPresent()) {
      equations = separated.copyAppendable();
    }
    IExpr[] values = new IExpr[numberOfFunctions];
    int eliminatedCount = 0;
    for (int j = 0; j < numberOfFunctions; j++) {
      final ISymbol function = functions[j];
      IExpr call = F.unaryAST1(function, timeVar);
      if (equations.isFree(call) || !equations.isFree(
          x -> x.isAST1() && x.head().isAST(S.Derivative) && x.first().equals(function), true)) {
        continue;
      }
      ISymbol dummy = F.Dummy("NDSolve$" + function.getSymbolName());
      int solved = -1;
      for (int i = 1; i < equations.size(); i++) {
        // an algebraic equation, free of the highest derivative of every function
        IExpr equation = F.subst(equations.get(i), F.Rule(call, dummy));
        if (!equation.isFree(dummy) && equation.isFree(function)
            && isFreeOfHighestDerivatives(equation, equations, functions, timeVar)) {
          if (isSwitched(equation, dummy, equations, whenEvents, functions, j, timeVar, engine)) {
            return F.NIL;
          }
          IExpr solution = engine.evalQuiet(F.SolveDistinct(equation, dummy));
          if (solution.isListOfLists() && solution.argSize() == 1
              && solution.first().argSize() == 1 && solution.first().first().isRuleAST()
              && solution.first().first().first().equals(dummy)
              && solution.first().first().second().isFree(dummy)) {
            values[j] = solution.first().first().second();
            solved = i;
            break;
          }
        }
      }
      if (solved < 0) {
        return F.NIL;
      }
      IAST rule = F.Rule(call, values[j]);
      equations.remove(solved);
      for (int i = 1; i < equations.size(); i++) {
        equations.set(i, engine.evaluate(F.subst(equations.get(i), rule)));
      }
      for (int k = 0; k < j; k++) {
        if (values[k] != null) {
          values[k] = F.subst(values[k], rule);
        }
      }
      eliminatedCount++;
    }
    if (eliminatedCount == 0 || eliminatedCount == numberOfFunctions) {
      return F.NIL;
    }
    IASTAppendable reducedEquations = equations.copyAppendable();
    for (IExpr condition : conditions) {
      boolean onEliminated = false;
      for (int j = 0; j < numberOfFunctions; j++) {
        onEliminated |= values[j] != null && !condition.isFree(functions[j]);
      }
      if (!onEliminated && !isImpliedDerivativeCondition(condition, equations, conditions,
          functions, values, timeVar, engine)) {
        reducedEquations.append(condition);
      }
    }
    IASTAppendable functionValues = F.ListAlloc(eliminatedCount);
    for (int j = 0; j < numberOfFunctions; j++) {
      if (values[j] != null) {
        functionValues.append(F.Rule(F.unaryAST1(functions[j], timeVar), values[j]));
      }
    }
    for (IAST whenEvent : whenEvents) {
      if (!whenEvent.second().isFree(x -> x.isRuleAST()
          && functionValues.exists(rule -> rule.first().equals(x.first())), false)) {
        // an event can't set a function which follows from the other ones
        return F.NIL;
      }
      reducedEquations.append(F.subst(whenEvent, functionValues));
    }
    IASTAppendable reducedFunctions = F.ListAlloc(numberOfFunctions - eliminatedCount);
    for (int j = 0; j < numberOfFunctions; j++) {
      if (values[j] == null) {
        reducedFunctions.append(functionList.get(j + 1));
      }
    }
    IASTMutable reducedAST = ast.setAtCopy(1, reducedEquations);
    reducedAST.set(2, reducedFunctions);
    IExpr solution = solve(reducedAST, options, engine, true);
    if (!solution.isListOfLists() || solution.argSize() != 1) {
      return F.NIL;
    }
    IAST rules = (IAST) solution.first();
    // x(t)->f(t) of an applied form is substituted as x->f
    IAST functionRules = F.mapList(rules,
        rule -> rule.first().isAST1() && rule.second().isAST1()
            && rule.first().first().equals(timeVar) && rule.second().first().equals(timeVar)
                ? F.Rule(rule.first().head(), rule.second().head())
                : rule);
    IASTAppendable result = F.ListAlloc(numberOfFunctions);
    int next = 1;
    for (int j = 0; j < numberOfFunctions; j++) {
      IExpr function = functionList.get(j + 1);
      if (values[j] == null) {
        IExpr rule = rules.get(next++);
        result.append(ruleForm ? rule : rule.second());
        continue;
      }
      IExpr value = engine.evaluate(F.subst(values[j], functionRules));
      if (function.isSymbol()) {
        // the applied form z(t) keeps the expression of the solutions, like 2*f(t)
        IExpr interpolation = interpolationOfValue(value, timeVar, rules, engine);
        value = interpolation.isPresent() ? interpolation
            : F.Function(F.subst(value, F.Rule(timeVar, F.Slot1)));
      }
      result.append(ruleForm ? F.Rule(function, value) : value);
    }
    if (ruleForm) {
      return F.list(result);
    }
    return asRequested(ast, result);
  }

  /**
   * Test if <code>condition</code> is a value <code>Derivative(k)[x](t0) == c</code> of a remaining
   * function <code>x</code> whose order <code>k</code> is not below the highest derivative of
   * <code>x</code> in the reduced equations: like <code>y'(0) == 1</code> beside
   * <code>y'(t) == x(t), x(t) == y(t)</code>, which only states a value the equations already
   * give. It is dropped if substituting it and the other initial values into the equations at
   * <code>t0</code> doesn't give a contradiction.
   */
  private static boolean isImpliedDerivativeCondition(IExpr condition, IAST equations,
      IAST conditions, ISymbol[] functions, IExpr[] values, ISymbol timeVar, EvalEngine engine) {
    if (!condition.isEqual() || !condition.first().isAST1()
        || !condition.first().head().isAST1()
        || !condition.first().head().head().isAST(S.Derivative, 2)
        || !condition.first().head().head().first().isInteger()) {
      return false;
    }
    final IExpr function = condition.first().head().first();
    final int order = condition.first().head().head().first().toIntDefault();
    final IExpr point = condition.first().first();
    boolean remaining = false;
    for (int j = 0; j < functions.length; j++) {
      remaining |= values[j] == null && functions[j].equals(function);
    }
    if (!remaining || order <= 0 || !point.isNumericFunction(true)) {
      return false;
    }
    int[] highestOrder = new int[1];
    equations.isFree(x -> {
      if (x.isAST() && x.head().isAST1() && x.head().head().isAST(S.Derivative, 2)
          && x.head().first().equals(function) && x.head().head().first().isInteger()) {
        highestOrder[0] = Math.max(highestOrder[0], x.head().head().first().toIntDefault());
      }
      return false;
    }, true);
    if (order < highestOrder[0]) {
      return false;
    }
    IASTAppendable initialValues = F.ListAlloc(conditions.argSize());
    for (IExpr c : conditions) {
      if (c.isEqual() && c.first().isAST1() && c.first().first().equals(point)) {
        initialValues.append(F.Rule(c.first(), c.second()));
      }
    }
    for (IExpr equation : equations) {
      IExpr atPoint = engine.evaluate(
          F.ReplaceAll(F.subst(equation, F.Rule(timeVar, point)), initialValues));
      if (atPoint.isFalse()) {
        return false;
      }
    }
    return true;
  }

  /** The number of intervals at which an eliminated function is sampled for its interpolation. */
  private static final int ELIMINATED_SAMPLES = 1024;

  /**
   * An eliminated function as an interpolating function like the others: its values, a function
   * of the solutions, are sampled on the domain of the solutions and interpolated.
   *
   * @param value the eliminated function as an expression in <code>timeVar</code>
   * @param rules the solutions of the reduced system
   * @return {@link F#NIL} if there is no domain or a sample is no real number
   */
  private static IExpr interpolationOfValue(IExpr value, ISymbol timeVar, IAST rules,
      EvalEngine engine) {
    IExpr solution = F.NIL;
    for (IExpr rule : rules) {
      IExpr candidate = rule.second().isAST1() ? rule.second().head() : rule.second();
      if (candidate instanceof InterpolatingFunctionExpr) {
        solution = candidate;
        break;
      }
    }
    if (solution.isNIL()) {
      return F.NIL;
    }
    IExpr domain = engine.evaluate(F.unaryAST1(solution, F.stringx("Domain")));
    if (!domain.isList() || domain.argSize() != 1 || !domain.first().isList2()) {
      return F.NIL;
    }
    double t0 = domain.first().first().evalfNaN();
    double t1 = domain.first().second().evalfNaN();
    if (!(t0 < t1) || !Double.isFinite(t1 - t0)) {
      return F.NIL;
    }
    IASTAppendable points = F.ListAlloc(ELIMINATED_SAMPLES + 1);
    for (int k = 0; k <= ELIMINATED_SAMPLES; k++) {
      double t = k == ELIMINATED_SAMPLES ? t1 : t0 + k * (t1 - t0) / ELIMINATED_SAMPLES;
      IExpr sample = engine.evalN(F.subst(value, F.Rule(timeVar, F.num(t))));
      if (!sample.isReal()) {
        return F.NIL;
      }
      points.append(F.list(F.num(t), sample));
    }
    IExpr interpolation = engine.evaluate(F.Interpolation(points));
    return interpolation instanceof InterpolatingFunctionExpr ? interpolation : F.NIL;
  }

  /**
   * The machine number of a number of arbitrary precision, or {@link F#NIL} for any other
   * expression.
   */
  private static IExpr machineNumber(IExpr expr) {
    if (expr.isInexactNumber() && !expr.isMachineNumber()) {
      // a number beyond the range of machine numbers, which would overflow or underflow, keeps
      // its precision
      final boolean zero = expr.isZero();
      if (expr.isReal()) {
        double value = expr.evalf();
        return Double.isFinite(value) && (value != 0.0 || zero) ? F.num(value) : F.NIL;
      }
      org.hipparchus.complex.Complex value = expr.evalfc();
      return Double.isFinite(value.getReal()) && Double.isFinite(value.getImaginary())
          && (zero || value.getReal() != 0.0 || value.getImaginary() != 0.0)
              ? F.complexNum(value)
              : F.NIL;
    }
    return F.NIL;
  }

  /**
   * <code>NDSolve(eqns, {y''(t), y'(t), y(t)}, ...)</code>: the equations are solved for the
   * functions whose derivatives are asked for, and each of the requested expressions is the
   * derivative of the solution.
   *
   * @return {@link F#NIL} if the functions could not be solved for
   */
  private static IExpr solveForDerivatives(final IAST ast, final IExpr[] options,
      EvalEngine engine, boolean ruleForm) {
    IAST requested = ast.arg2().makeList();
    IASTAppendable functions = F.ListAlloc(requested.argSize());
    for (IExpr variable : requested) {
      IExpr function = isDerivativeCall(variable) ? variable.head().first()
          : variable.isAST1() ? variable.head() : variable;
      if (!function.isSymbol()) {
        return F.NIL;
      }
      if (!functions.contains(function)) {
        functions.append(function);
      }
    }
    IExpr solution = solve(ast.setAtCopy(2, functions), options, engine, true);
    if (!solution.isListOfLists() || solution.argSize() != 1) {
      return F.NIL;
    }
    IAST rules = (IAST) solution.first();
    IAST values = F.mapList(requested, variable -> engine.evaluate(F.subst(variable, rules)));
    if (ruleForm) {
      return F.list(F.mapRange(1, requested.size(),
          i -> F.Rule(requested.get(i), values.get(i))));
    }
    return asRequested(ast, values);
  }

  /**
   * <code>NDSolve(eqns, {u(1, t), u(2, t), Derivative(0, 1)[u][1, t]}, {t, t0, t1})</code>: the
   * unknowns are a function <code>u</code> whose leading arguments are numeric indices and whose
   * last argument is the independent variable. Each index tuple is solved for as a function
   * <code>f(t)</code> of its own, <code>Derivative(0, 1)[u][1, t]</code> standing for
   * <code>f'(t)</code>.
   *
   * @return <code>null</code> if the unknowns are not of that form, otherwise the solution or
   *         {@link F#NIL}
   */
  private static IExpr solveIndexArguments(IAST ast, final IExpr[] options, EvalEngine engine,
      boolean ruleForm) {
    if (ast.argSize() < 3 || !ast.arg3().isList() || ast.arg3().argSize() < 2
        || !ast.arg3().first().isSymbol()) {
      return null;
    }
    final IExpr timeVar = ast.arg3().first();
    // the unknowns u(i1, ..., t) as u(i1, ...) with their dummy symbol
    final java.util.Map<IAST, ISymbol> dummies = new java.util.LinkedHashMap<IAST, ISymbol>();
    for (IExpr variable : ast.arg2().makeList()) {
      IExpr call = variable;
      if (variable.isAST() && variable.head().isAST1()
          && variable.head().head().isAST(S.Derivative)) {
        // Derivative(0, k)[u][i, t]
        call = ((IAST) variable).setAtCopy(0, variable.head().first());
      }
      IAST key = indexArguments(call, timeVar);
      if (key == null) {
        return null;
      }
      if (!dummies.containsKey(key)) {
        dummies.put(key, F.Dummy("NDSolve$f" + (dummies.size() + 1)));
      }
    }
    // u(1, x) -> f1(x) and Derivative(0, k)[u][1, x] -> Derivative(k)[f1][x]
    java.util.function.Function<IExpr, IExpr> toDummies = x -> {
      if (!x.isAST() || x.argSize() < 2) {
        return F.NIL;
      }
      IAST call = (IAST) x;
      IExpr head = call.head();
      int order = 0;
      if (head.isAST1() && head.head().isAST(S.Derivative, call.size())) {
        IAST orders = (IAST) head.head();
        for (int i = 1; i < orders.argSize(); i++) {
          if (!orders.get(i).isZero()) {
            return F.NIL;
          }
        }
        if (!orders.last().isInteger()) {
          return F.NIL;
        }
        order = orders.last().toIntDefault();
        head = head.first();
      }
      ISymbol dummy = dummies.get(call.setAtCopy(0, head).removeAtCopy(call.argSize()));
      if (dummy == null) {
        return F.NIL;
      }
      IExpr function = order == 0 ? dummy : F.unaryAST1(F.Derivative(F.ZZ(order)), dummy);
      return F.unaryAST1(function, call.last());
    };
    IASTMutable dummyAST = ast.copy();
    dummyAST.set(1, ast.arg1().replaceAll(toDummies).orElse(ast.arg1()));
    dummyAST.set(2, ast.arg2().replaceAll(toDummies).orElse(ast.arg2()));
    IExpr solution = solve(dummyAST, options, engine, ruleForm);
    if (solution.isNIL()) {
      return F.NIL;
    }
    // f1 back to u(1, #)&, whose derivative Derivative(k)[f1][t] is Derivative(0, k)[u][1, t]
    java.util.function.Function<IExpr, IExpr> fromDummies = x -> {
      if (!x.isAST1()) {
        return F.NIL;
      }
      IExpr head = x.head();
      int order = 0;
      if (head.isAST1() && head.head().isAST(S.Derivative, 2) && head.head().first().isInteger()) {
        order = head.head().first().toIntDefault();
        head = head.first();
      }
      for (java.util.Map.Entry<IAST, ISymbol> entry : dummies.entrySet()) {
        if (entry.getValue().equals(head)) {
          IASTAppendable call = entry.getKey().copyAppendable();
          call.append(x.first());
          if (order == 0) {
            return call;
          }
          IASTAppendable orders = F.ast(S.Derivative, call.argSize());
          for (int i = 1; i < call.argSize(); i++) {
            orders.append(F.C0);
          }
          orders.append(F.ZZ(order));
          return call.apply(F.unaryAST1(orders, entry.getKey().head()));
        }
      }
      return F.NIL;
    };
    return solution.replaceAll(fromDummies).orElse(solution);
  }

  /**
   * <code>u(i1, ...)</code> of a call <code>u(i1, ..., t)</code> with numeric indices
   * <code>i1, ...</code>, or <code>null</code> for another expression.
   */
  private static IAST indexArguments(IExpr call, IExpr timeVar) {
    if (!call.isAST() || call.argSize() < 2 || !call.head().isSymbol()
        || ((ISymbol) call.head()).isBuiltInSymbol() || !call.last().equals(timeVar)) {
      return null;
    }
    IAST ast = (IAST) call;
    for (int i = 1; i < ast.argSize(); i++) {
      if (!ast.get(i).isNumericFunction(true)) {
        return null;
      }
    }
    return ast.removeAtCopy(ast.argSize());
  }

  /**
   * The functions to solve for which are not symbols but indexed, like <code>a(1)</code> given as
   * <code>a(1)</code>, <code>a(1)(t)</code> or <code>a(1)'(t)</code>.
   *
   * @return the distinct indexed functions, possibly none
   */
  private static IAST indexedFunctions(IAST ast) {
    IAST range = (IAST) ast.arg3();
    if (range.argSize() < 1) {
      return F.CEmptyList;
    }
    IExpr timeVar = range.arg1();
    IASTAppendable result = F.ListAlloc();
    for (IExpr variable : ast.arg2().makeList()) {
      IExpr function = variable;
      if (variable.isAST1() && variable.head().isAST1()
          && variable.head().head().isAST(S.Derivative, 2)) {
        // a(1)'(t)
        function = variable.head().first();
      } else if (variable.isAST1() && variable.head().isAST()
          && variable.first().equals(timeVar)) {
        // a(1)(t)
        function = variable.head();
      }
      if (function.isAST() && !function.isList() && function.head().isSymbol()
          && !function.isAST(S.Derivative) && function.isFree(timeVar)
          && !function.isNumericFunction(true) && !result.contains(function)) {
        result.append(function);
      }
    }
    return result;
  }

  /** <code>Derivative(k)[y][t]</code> */
  private static boolean isDerivativeCall(IExpr variable) {
    return variable.isAST1() && variable.head().isAST1()
        && variable.head().head().isAST(S.Derivative, 2) && variable.head().first().isSymbol();
  }

  /**
   * Reduce the equations of <code>ast</code> to an explicit first order system.
   *
   * @param ast the whole <code>NDSolve(...)</code> expression
   * @param timeVar the independent variable
   * @param reduction which solution for the highest derivatives is taken; receives their number
   * @param engine the evaluation engine
   * @return the reduced system, or <code>null</code> if the equations could not be reduced, in
   *         which case a message has been printed or {@link Reduction#implicit} is set
   */
  private static FirstOrderSystem reduceToFirstOrder(IAST ast, ISymbol timeVar,
      Reduction reduction, EvalEngine engine) {
    // --- the dependent functions, written either as y or as y(t) ---
    final IAST functionList = ast.arg2().makeList();
    final int numberOfFunctions = functionList.argSize();
    if (numberOfFunctions == 0) {
      return null;
    }
    ISymbol[] functions = new ISymbol[numberOfFunctions];
    boolean[] appliedForm = new boolean[numberOfFunctions];
    for (int i = 0; i < numberOfFunctions; i++) {
      IExpr function = functionList.get(i + 1);
      if (function.isSymbol()) {
        functions[i] = (ISymbol) function;
      } else if (function.isAST1() && function.head().isSymbol()
          && function.first().equals(timeVar)) {
        functions[i] = (ISymbol) function.head();
        appliedForm[i] = true;
      } else {
        // `1` is not a valid variable.
        Errors.printMessage(S.NDSolve, "ivar", F.list(function), engine);
        return null;
      }
    }

    // --- a function whose initial value is a list of numbers is a vector ---
    IAST rawEquations = SolveUtils.toEquationList(ast.arg1()).makeList();
    int[][] dimensions = new int[functions.length][];
    int[] widths = vectorWidths(rawEquations, functions, timeVar, dimensions);
    if (widths != null) {
      boolean matrix = false;
      for (int[] shape : dimensions) {
        matrix |= shape != null;
      }
      IAST scalarEquations =
          matrix ? F.NIL : withoutUnitLists(rawEquations, widths, timeVar);
      if (scalarEquations.isNIL()) {
        return reduceVectorSystem(ast, rawEquations, functions, appliedForm, widths, dimensions,
            timeVar, engine);
      }
      rawEquations = scalarEquations;
    }

    // --- the equations, rewritten as expressions which should be zero ---
    // an `And(...)` of equations is equivalent to a `List(...)` of equations
    IASTAppendable equations = DSolve.checkDSolveEquations(rawEquations);
    if (equations.isNIL()) {
      return null;
    }
    // An initial condition names the independent variable only through a fixed point - y(0), y'(0)
    // - so the conditions are exactly the equations which are free of it.
    IASTAppendable initialConditions = F.ListAlloc(equations.argSize());
    int i = 1;
    while (i < equations.size()) {
      IExpr equation = equations.get(i);
      if (equation.isFree(timeVar)) {
        initialConditions.append(equation);
        equations.remove(i);
      } else {
        i++;
      }
    }
    if (equations.argSize() != numberOfFunctions) {
      // There are more/fewer dependent variables, `1`, than equations, so the system is ...
      Errors.printMessage(ast.topHead(),
          equations.argSize() < numberOfFunctions ? "underdet" : "overdet",
          F.list(calls(functionList, timeVar)), engine);
      return null;
    }

    // --- the order of each function, and with it the layout of the state vector ---
    int[] order = new int[numberOfFunctions];
    int[] offset = new int[numberOfFunctions];
    int dimension = 0;
    for (int j = 0; j < numberOfFunctions; j++) {
      offset[j] = dimension;
      for (int k = MAX_DERIVATIVE_ORDER; k >= 1; k--) {
        if (!equations.isFree(ODEUtils.derivative(functions[j], k, timeVar))) {
          order[j] = k;
          break;
        }
      }
      if (order[j] == 0) {
        // the function is never differentiated
        notSolved(ast, timeVar, engine);
        return null;
      }
      dimension += order[j];
    }

    IExpr[] stateExpressions = new IExpr[dimension];
    for (int j = 0; j < numberOfFunctions; j++) {
      for (int k = 0; k < order[j]; k++) {
        stateExpressions[offset[j] + k] = ODEUtils.derivative(functions[j], k, timeVar);
      }
    }

    // --- solve the equations for the highest derivatives ---
    // Every y^(n)(t) is replaced by a dummy symbol and the resulting algebraic system is handed to
    // Solve. The one mechanism covers y'(x)==y(x) and y''(x)+y(x)==0, which isolate directly, as
    // well as a pair such as u''+v''==-(u+v), u''-v''==-(u-v), which is only solvable for u'' and
    // v'' by treating the two equations as a system.
    ISymbol[] highest = new ISymbol[numberOfFunctions];
    IASTAppendable highestRules = F.ListAlloc(numberOfFunctions);
    for (int j = 0; j < numberOfFunctions; j++) {
      highest[j] = F.Dummy("NDSolve$" + functions[j].getSymbolName() + "$" + order[j]);
      highestRules.append(F.Rule(ODEUtils.derivative(functions[j], order[j], timeVar), highest[j]));
    }
    IExpr[] reduced = new IExpr[numberOfFunctions];
    int algebraic = 0;
    boolean firstOrder = true;
    for (int j = 0; j < numberOfFunctions; j++) {
      reduced[j] = F.subst(equations.get(j + 1), highestRules);
      if (isExplicit(reduced[j], highest)) {
        // an algebraic equation: free of every highest derivative
        algebraic++;
      }
      firstOrder &= order[j] == 1;
    }

    IExpr[] derivatives = new IExpr[dimension];
    org.hipparchus.linear.DecompositionSolver massMatrix = null;
    final java.util.BitSet constantComponents = new java.util.BitSet();
    ImplicitCurve curve = null;
    if (algebraic > 0) {
      // Algebraic equations which leave a curve, and one differential equation which says how fast
      // it is followed - a unit speed x'(t)^2+y'(t)^2==1 on the circle x(t)^2+y(t)^2==1, say.
      if (firstOrder && algebraic == numberOfFunctions - 1) {
        curve = ImplicitCurve.create(reduced, functions, highest, timeVar, engine);
      }
      if (curve == null) {
        notSolved(ast, timeVar, engine);
        return null;
      }
      java.util.Arrays.fill(derivatives, F.C0);
    } else {
      IExpr[] rhs = new IExpr[numberOfFunctions];
      useKnownDerivatives(reduced, highest, engine);
      IExpr[][] coefficients = linearCoefficients(reduced, highest, engine);
      int[] pivots = coefficients == null ? null : pivots(coefficients);
      if (pivots != null) {
        // every equation names one highest derivative, linearly with a constant coefficient: it
        // is isolated directly
        for (int j = 0; j < numberOfFunctions; j++) {
          IExpr force = engine.evaluate(F.subst(reduced[j], zeroRules(highest)));
          rhs[pivots[j]] =
              engine.evaluate(F.Divide(F.Negate(force), coefficients[j][pivots[j]]));
        }
      } else {
        IAST solutionRules = F.NIL;
        if (coefficients == null || numberOfFunctions <= MAX_SOLVED_MASS_MATRIX) {
          IASTAppendable solveEquations = F.ListAlloc(numberOfFunctions);
          for (int j = 0; j < numberOfFunctions; j++) {
            solveEquations.append(F.Equal(reduced[j], F.C0));
          }
          IExpr solution = engine.evalQuiet(F.SolveDistinct(solveEquations, F.List(highest)));
          solutionRules = SolveUtils.firstSolutionRules(solution);
          if (solutionRules.isPresent()) {
            reduction.solutions = solution.argSize();
            if (reduction.solution > 1) {
              solutionRules =
                  SolveUtils.firstSolutionRules(F.List(((IAST) solution).get(reduction.solution)));
            }
          }
        }
        if (solutionRules.isPresent()) {
          for (int j = 0; j < numberOfFunctions; j++) {
            rhs[j] = F.subst(highest[j], solutionRules);
          }
        } else if (coefficients != null) {
          // M.h == f with a constant matrix M: factored once, and solved with at every step
          massMatrix = factorMassMatrix(coefficients);
          if (massMatrix != null) {
            for (int j = 0; j < numberOfFunctions; j++) {
              rhs[j] = engine.evaluate(F.Negate(F.subst(reduced[j], zeroRules(highest))));
              final int only = onlyCoefficient(coefficients[j]);
              if (rhs[j].isZero() && only >= 0 && order[only] == 1) {
                constantComponents.set(offset[only]);
              }
            }
          }
        }
        if (solutionRules.isNIL() && massMatrix == null) {
          reduction.implicit = true;
          return null;
        }
      }
      for (int j = 0; j < numberOfFunctions; j++) {
        if (!isExplicit(rhs[j], highest)) {
          // the equations could not be solved for this highest derivative
          reduction.implicit = true;
          return null;
        }
        // y^(k)' is the next component of the state vector, for every k below the highest order
        for (int k = 0; k < order[j] - 1; k++) {
          derivatives[offset[j] + k] = stateExpressions[offset[j] + k + 1];
        }
        derivatives[offset[j] + order[j] - 1] = rhs[j];
      }
    }

    // --- the conditions: the value of a component of the state at a point ---
    initialConditions = decoupleConditions(initialConditions, functions, engine);
    int conditionCount = initialConditions.argSize();
    double[] points = new double[conditionCount];
    int[] components = new int[conditionCount];
    IExpr[] values = new IExpr[conditionCount];
    IExpr[] exactPoints = new IExpr[conditionCount];
    IExpr[] exactValues = new IExpr[conditionCount];
    // the derivatives a curve is started with, at their points: they choose its direction
    double[] curvePoints = new double[numberOfFunctions];
    double[] curveDerivatives = new double[numberOfFunctions];
    java.util.Arrays.fill(curveDerivatives, Double.NaN);
    int skipped = 0;
    // conditions which relate several values, y(1)+y'(1) == 2 or f(0) == f(1)
    java.util.List<CoupledCondition> coupled = new java.util.ArrayList<CoupledCondition>();
    for (int j = 1; j < initialConditions.size(); j++) {
      IExpr condition = initialConditions.get(j);
      IExpr application = findApplication(condition, functions);
      if (application.isNIL() && curve == null) {
        CoupledCondition coupledCondition =
            CoupledCondition.create(condition, functions, order, offset);
        if (coupledCondition != null) {
          coupled.add(coupledCondition);
          skipped++;
          continue;
        }
      }
      if (application.isNIL()) {
        // Equation or list of equations expected instead of `1` in the first argument `2`.
        Errors.printMessage(S.NDSolve, "deqn", F.List(condition, ast.arg1()), engine);
        return null;
      }
      int[] derivativeOrder = new int[1];
      int index = applicationIndex(application, functions, derivativeOrder);
      if (curve != null && derivativeOrder[0] == 1) {
        double point = ((IAST) application).arg1().evalfNaN();
        double value = conditionValue(condition, application, engine);
        if (Double.isNaN(point) || Double.isNaN(value)) {
          return null;
        }
        curvePoints[index] = point;
        curveDerivatives[index] = value;
        skipped++;
        continue;
      }
      if (derivativeOrder[0] >= order[index]) {
        // a condition on a derivative the reduced system does not carry, e.g. y''(0) for a first
        // order equation
        printConstraintCount(ast, conditionCount, dimension, engine);
        return null;
      }
      double point = ((IAST) application).arg1().evalfNaN();
      if (Double.isNaN(point)) {
        return null;
      }
      IExpr exactValue = conditionExpression(condition, application, engine);
      IExpr value = finiteNumber(exactValue, engine);
      if (value.isNIL()) {
        return null;
      }
      exactPoints[j - 1 - skipped] = ((IAST) application).arg1();
      exactValues[j - 1 - skipped] = exactValue;
      points[j - 1 - skipped] = point;
      components[j - 1 - skipped] = offset[index] + derivativeOrder[0];
      values[j - 1 - skipped] = value;
    }
    if (skipped > 0) {
      conditionCount -= skipped;
      points = java.util.Arrays.copyOf(points, conditionCount);
      components = java.util.Arrays.copyOf(components, conditionCount);
      values = java.util.Arrays.copyOf(values, conditionCount);
    }

    // --- the initial state at the point with the most conditions ---
    // conditions at one point are an initial value problem; at more points a boundary value
    // problem, whose missing initial values are found by shooting
    double t0 = Double.NaN;
    int mostConditions = 0;
    for (int j = 0; j < conditionCount; j++) {
      int count = 0;
      for (int k = 0; k < conditionCount; k++) {
        if (points[k] == points[j]) {
          count++;
        }
      }
      if (count > mostConditions || (count == mostConditions && points[j] < t0)) {
        mostConditions = count;
        t0 = points[j];
      }
    }
    if (Double.isNaN(t0)) {
      // only conditions relating several values: shoot from the first point they name
      for (CoupledCondition coupledCondition : coupled) {
        for (double point : coupledCondition.points) {
          if (Double.isNaN(t0) || point < t0) {
            t0 = point;
          }
        }
      }
    }
    // a complex initial value or a complex number in the right hand sides: the system is
    // integrated as the real system of the real and the imaginary parts
    boolean complex = false;
    for (int j = 0; j < conditionCount; j++) {
      complex |= !values[j].isReal();
    }
    for (IExpr derivative : derivatives) {
      complex |= isComplexValued(derivative);
    }
    InterpolatingFunctionExpr.StateLayout layout =
        complex ? new InterpolatingFunctionExpr.StateLayout(null, null, dimension, true) : null;
    double[] initialState = new double[complex ? 2 * dimension : dimension];
    boolean[] isGiven = new boolean[dimension];
    IExpr[] givenValues = new IExpr[dimension];
    IExpr[] exactState = new IExpr[dimension];
    IExpr exactStart = F.NIL;
    int boundaryConditions = 0;
    for (int j = 0; j < conditionCount; j++) {
      if (points[j] == t0) {
        if (isGiven[components[j]] && !values[j].equals(givenValues[components[j]])) {
          printConstraintCount(ast, conditionCount + coupled.size(), dimension, engine);
          return null;
        }
        givenValues[components[j]] = values[j];
        exactState[components[j]] = exactValues[j];
        exactStart = exactPoints[j];
        if (layout == null) {
          initialState[components[j]] = values[j].evalf();
        } else {
          layout.write(values[j], initialState, components[j]);
        }
        isGiven[components[j]] = true;
      } else {
        boundaryConditions++;
      }
    }
    int unknowns = 0;
    for (int j = 0; j < dimension; j++) {
      if (!isGiven[j]) {
        unknowns++;
      }
    }
    boundaryConditions += coupled.size();
    if (unknowns != boundaryConditions || Double.isNaN(t0)
        || (complex && (boundaryConditions > 0 || curve != null))) {
      if (unknowns != boundaryConditions || Double.isNaN(t0)) {
        printConstraintCount(ast, conditionCount + coupled.size(), dimension, engine);
      } else {
        // The boundary value problem could not be solved by shooting from `1`.
        Errors.printMessage(ast.topHead(), "bvnc", F.list(F.num(t0)), engine);
      }
      return null;
    }
    FirstOrderSystem system = new FirstOrderSystem(timeVar, functions, appliedForm, offset,
        stateExpressions, derivatives, t0, initialState);
    system.layout = layout;
    if (unknowns == 0) {
      system.exactStart = exactStart;
      system.exactState = exactState;
    } else if (coupled.isEmpty() && curve == null) {
      system.exactStart = exactStart;
      system.boundaryComponents = components;
      system.boundaryPoints = java.util.Arrays.copyOf(exactPoints, conditionCount);
      system.boundaryValues = java.util.Arrays.copyOf(exactValues, conditionCount);
    }
    if (massMatrix != null) {
      system.massMatrix = massMatrix;
      system.constantComponents = constantComponents;
      system.highestComponents = new int[numberOfFunctions];
      for (int j = 0; j < numberOfFunctions; j++) {
        system.highestComponents[j] = offset[j] + order[j] - 1;
      }
    }
    if (curve != null) {
      for (int j = 0; j < numberOfFunctions; j++) {
        if (curvePoints[j] != t0) {
          // only a derivative where the curve starts tells which way it is followed
          curveDerivatives[j] = Double.NaN;
        }
      }
      if (boundaryConditions > 0 || !curve.start(t0, initialState, curveDerivatives, engine)) {
        notSolved(ast, timeVar, engine);
        return null;
      }
      system.curve = curve;
    }
    if (boundaryConditions > 0) {
      double[] numbers = new double[conditionCount];
      for (int j = 0; j < conditionCount; j++) {
        numbers[j] = values[j].evalf();
      }
      startingInitialConditions(ast, system, isGiven, engine);
      final double[] start = system.initialState.clone();
      double[] sensitivity = new double[1];
      int shot = shoot(system, isGiven, points, components, numbers, coupled, sensitivity, engine);
      if (shot == SHOOTING_SOLVED && sensitivity[0] > MAX_SHOOTING_SENSITIVITY) {
        // the trajectory meets the conditions, but the errors of its initial values and of its
        // first steps grow along it
        final double[] shotState = system.initialState.clone();
        System.arraycopy(start, 0, system.initialState, 0, start.length);
        if (shootFromNodes(system, points, components, numbers, coupled,
            engine) != SHOOTING_SOLVED) {
          System.arraycopy(shotState, 0, system.initialState, 0, start.length);
        }
      }
      if (shot == SHOOTING_FAILED) {
        // the trajectory from one end is too sensitive to the initial values or doesn't reach the
        // other end
        System.arraycopy(start, 0, system.initialState, 0, start.length);
        shot = shootFromNodes(system, points, components, numbers, coupled, engine);
      }
      if (shot == SHOOTING_SINGULAR) {
        // Unable to resolve the conditions derived from the given boundary conditions. ...
        Errors.printMessage(S.NDSolve, "bvls", F.CEmptyList, engine);
        return null;
      }
      if (shot != SHOOTING_SOLVED) {
        // The boundary value problem could not be solved by shooting from `1`.
        Errors.printMessage(S.NDSolve, "bvnc", F.list(F.num(t0)), engine);
        return null;
      }
    }
    if (curve == null && layout == null) {
      // a right hand side which only has a value as a complex number, Sqrt(y(t)) at a negative
      // y(t) say, makes the solution complex valued
      system = complexIfNotReal(system, engine);
    }
    return system;
  }

  /**
   * The number of elements of every function which is a vector: one with an initial condition
   * whose value is a list, like <code>y(0) == {1, 1, 1}</code> or a matrix, and <code>0</code> for
   * the others.
   *
   * @param dimensions receives the dimensions of every function which is a matrix
   * @return <code>null</code> if no function is a vector
   */
  private static int[] vectorWidths(IAST equations, ISymbol[] functions, ISymbol timeVar,
      int[][] dimensions) {
    int[] widths = null;
    for (IExpr equation : equations) {
      if (!equation.isEqual() || equation.argSize() != 2 || !equation.isFree(timeVar)) {
        continue;
      }
      for (int side = 1; side <= 2; side++) {
        int index = applicationIndex(equation.getAt(side), functions, new int[1]);
        if (index >= 0) {
          IExpr value = equation.getAt(3 - side);
          if (value.isSparseArray()) {
            value = value.normal(false);
          }
          if (value.isList() && value.argSize() > 0) {
            if (widths == null) {
              widths = new int[functions.length];
            }
            widths[index] = value.argSize();
            final int[] shape = LinearAlgebraUtil.dimensions((IAST) value).toIntArray();
            int numbers = 1;
            for (int length : shape) {
              numbers *= length;
            }
            if (shape.length > 1 && numbers > 0) {
              dimensions[index] = shape;
              widths[index] = numbers;
            }
          }
          break;
        }
      }
    }
    return widths;
  }

  /**
   * The equations with the one element lists of the initial conditions replaced by their element,
   * if all these lists have one element and the differential equations are free of lists, so that
   * nothing else makes a function a vector.
   *
   * @return {@link F#NIL} if there is a real vector among the functions
   */
  private static IAST withoutUnitLists(IAST equations, int[] widths, ISymbol timeVar) {
    for (int width : widths) {
      if (width > 1) {
        return F.NIL;
      }
    }
    IASTAppendable result = F.ListAlloc(equations.argSize());
    for (IExpr equation : equations) {
      if (equation.isFree(timeVar) && equation.isEqual() && equation.argSize() == 2) {
        result.append(F.Equal(unitElement(equation.first()), unitElement(equation.second())));
      } else if (equation.isFree(x -> x.isList() || x.isAST(S.Dot) || x.isSparseArray(), true)) {
        result.append(equation);
      } else {
        return F.NIL;
      }
    }
    return result;
  }

  private static IExpr unitElement(IExpr value) {
    IExpr list = value.isSparseArray() ? value.normal(false) : value;
    return list.isList() && list.argSize() == 1 ? list.first() : value;
  }

  /**
   * Reduce equations which are solved for the highest derivative of every function, some of the
   * functions vectors - <code>y'(t) == A.y(t)</code> with <code>y(0) == {1, 1}</code> - to an
   * explicit first order system. The right hand side of a vector is evaluated as a whole, once for
   * all its elements, rather than once per element.
   *
   * @param widths the number of elements of every function which is a vector, <code>0</code> for
   *        the others
   * @param dimensions the dimensions of every function which is a matrix, <code>null</code> for the
   *        others
   * @return <code>null</code> if the equations could not be reduced, in which case a message has
   *         been printed
   */
  private static FirstOrderSystem reduceVectorSystem(IAST ast, IAST equations,
      ISymbol[] functions, boolean[] appliedForm, int[] widths, int[][] dimensions,
      ISymbol timeVar, EvalEngine engine) {
    final int numberOfFunctions = functions.length;
    int[] order = new int[numberOfFunctions];
    IExpr[] rhs = new IExpr[numberOfFunctions];
    java.util.List<IExpr> conditions = new java.util.ArrayList<IExpr>();
    for (IExpr equation : equations) {
      if (!equation.isEqual() || equation.argSize() != 2) {
        // Equation or list of equations expected instead of `1` in the first argument `2`.
        Errors.printMessage(S.NDSolve, "deqn", F.List(equation, equations), engine);
        return null;
      }
      if (equation.isFree(timeVar)) {
        conditions.add(equation);
        continue;
      }
      int[] derivativeOrder = new int[1];
      IExpr right = equation.second();
      int index = solvedFunction(equation.first(), functions, timeVar, derivativeOrder);
      if (index < 0) {
        index = solvedFunction(equation.second(), functions, timeVar, derivativeOrder);
        right = equation.first();
      }
      if (index < 0 || order[index] != 0) {
        notSolved(ast, timeVar, engine);
        return null;
      }
      order[index] = derivativeOrder[0];
      rhs[index] = right;
    }
    // every function has its equation, whose right side is free of the highest derivatives
    boolean explicit = true;
    for (int j = 0; j < numberOfFunctions && explicit; j++) {
      explicit = order[j] > 0;
    }
    for (int i = 0; i < numberOfFunctions && explicit; i++) {
      for (int k = 0; k < numberOfFunctions && explicit; k++) {
        for (int m = order[k]; m <= MAX_DERIVATIVE_ORDER && explicit; m++) {
          explicit = rhs[i].isFree(ODEUtils.derivative(functions[k], m, timeVar));
        }
      }
    }
    if (!explicit) {
      notSolved(ast, timeVar, engine);
      return null;
    }

    // --- the layout of the state: the components of a vector take one number per element ---
    int dimension = 0;
    int[] offset = new int[numberOfFunctions];
    for (int j = 0; j < numberOfFunctions; j++) {
      offset[j] = dimension;
      dimension += order[j];
    }
    IExpr[] stateExpressions = new IExpr[dimension];
    IExpr[] derivatives = new IExpr[dimension];
    int[] start = new int[dimension + 1];
    boolean[] vector = new boolean[dimension];
    int[][] shapes = new int[dimension][];
    int length = 0;
    for (int j = 0; j < numberOfFunctions; j++) {
      for (int k = 0; k < order[j]; k++) {
        final int i = offset[j] + k;
        stateExpressions[i] = ODEUtils.derivative(functions[j], k, timeVar);
        start[i] = length;
        vector[i] = widths[j] > 0;
        shapes[i] = dimensions[j];
        length += Math.max(1, widths[j]);
      }
      for (int k = 0; k < order[j] - 1; k++) {
        derivatives[offset[j] + k] = stateExpressions[offset[j] + k + 1];
      }
      derivatives[offset[j] + order[j] - 1] = rhs[j];
    }
    start[dimension] = length;

    // --- the conditions, all at one point: the value of every component there ---
    IExpr[] given = new IExpr[dimension];
    double t0 = Double.NaN;
    boolean complex = false;
    for (IExpr condition : conditions) {
      int[] derivativeOrder = new int[1];
      int side = applicationIndex(condition.first(), functions, derivativeOrder) >= 0 ? 1 : 2;
      IExpr application = condition.getAt(side);
      int index = applicationIndex(application, functions, derivativeOrder);
      if (index < 0) {
        // Equation or list of equations expected instead of `1` in the first argument `2`.
        Errors.printMessage(S.NDSolve, "deqn", F.List(condition, equations), engine);
        return null;
      }
      double point = application.first().evalfNaN();
      if (derivativeOrder[0] >= order[index] || Double.isNaN(point)
          || (!Double.isNaN(t0) && point != t0)) {
        // a condition at a second point: a boundary value problem, which isn't solved for vectors
        // The boundary value problem could not be solved by shooting from `1`.
        Errors.printMessage(ast.topHead(), "bvnc",
            F.list(Double.isNaN(t0) ? application.first() : F.num(t0)), engine);
        return null;
      }
      t0 = point;
      IExpr value = engine.evalN(condition.getAt(3 - side));
      complex |= isComplexValued(value);
      given[offset[index] + derivativeOrder[0]] = value;
    }
    for (int i = 0; i < dimension; i++) {
      if (given[i] == null) {
        printConstraintCount(ast, conditions.size(), dimension, engine);
        return null;
      }
      complex |= isComplexValued(derivatives[i]);
    }
    FirstOrderSystem system = null;
    for (int attempt = 0; attempt < 2 && system == null; attempt++, complex = true) {
      InterpolatingFunctionExpr.StateLayout layout =
          new InterpolatingFunctionExpr.StateLayout(start, vector, shapes, dimension, complex);
      double[] initialState = new double[layout.length(dimension)];
      boolean numeric = true;
      for (int i = 0; i < dimension; i++) {
        numeric &= layout.write(given[i], initialState, i);
      }
      if (!numeric) {
        continue;
      }
      FirstOrderSystem candidate = new FirstOrderSystem(timeVar, functions, appliedForm, offset,
          stateExpressions, derivatives, t0, initialState);
      candidate.layout = layout;
      // the right hand sides at the start have the shape of their components
      IAST rules = candidate.substitutions(t0, initialState);
      double[] stateDot = new double[initialState.length];
      for (int i = 0; i < dimension && numeric; i++) {
        numeric = candidate.store(engine.evalN(F.subst(derivatives[i], rules)), stateDot, i);
      }
      if (numeric) {
        system = candidate;
      }
    }
    if (system == null) {
      // Encountered non-numerical value for a derivative at `1` == `2`.
      Errors.printMessage(S.NDSolve, "ndnum", F.list(timeVar, F.num(t0)), engine);
    }
    return system;
  }

  /**
   * The index of the function whose derivative <code>expr</code> is, like <code>y''(t)</code>.
   *
   * @param derivativeOrder receives the order of the derivative
   * @return <code>-1</code> if it isn't a derivative of one of the functions at
   *         <code>timeVar</code>
   */
  private static int solvedFunction(IExpr expr, ISymbol[] functions, ISymbol timeVar,
      int[] derivativeOrder) {
    derivativeOrder[0] = 0;
    if (!expr.isAST1() || !expr.first().equals(timeVar)) {
      return -1;
    }
    int index = applicationIndex(expr, functions, derivativeOrder);
    return derivativeOrder[0] > 0 ? index : -1;
  }

  /** <code>true</code> if <code>expr</code> contains a complex number. */
  private static boolean isComplexValued(IExpr expr) {
    return expr.has(x -> x.isComplex() || x.isComplexNumeric(), false);
  }

  /**
   * The system <code>system</code> integrated as a complex valued one, if its right hand sides
   * are not real numbers at the initial state but complex ones.
   *
   * @return <code>system</code> itself if they are real
   */
  private static FirstOrderSystem complexIfNotReal(FirstOrderSystem system, EvalEngine engine) {
    final int dimension = system.dimension();
    IAST rules = system.substitutions(system.t0, system.initialState);
    boolean real = true;
    for (int i = 0; i < dimension && real; i++) {
      real = !Double.isNaN(engine.evalN(F.subst(system.derivatives[i], rules)).evalfNaN());
    }
    if (real) {
      return system;
    }
    InterpolatingFunctionExpr.StateLayout layout =
        new InterpolatingFunctionExpr.StateLayout(null, null, dimension, true);
    double[] initialState = new double[2 * dimension];
    System.arraycopy(system.initialState, 0, initialState, 0, dimension);
    FirstOrderSystem complex = system.restart(system.derivatives, system.t0, initialState);
    complex.layout = layout;
    rules = complex.substitutions(complex.t0, initialState);
    double[] stateDot = new double[2 * dimension];
    for (int i = 0; i < dimension; i++) {
      if (!complex.store(engine.evalN(F.subst(complex.derivatives[i], rules)), stateDot, i)) {
        // not a number either way
        return system;
      }
    }
    return complex;
  }

  /** The most Newton steps of the shooting method. */
  private static final int MAX_SHOOTING_STEPS = 30;

  /** How often a Newton step which doesn't reduce the differences is halved. */
  private static final int MAX_STEP_HALVINGS = 10;

  /**
   * The smallest pivot of the Jacobian of the shooting differences on an interval of length
   * <code>1</code>: below it the conditions do not depend on the unknown initial values, but only on
   * rounding errors. On a shorter interval a value depends on an initial derivative of order
   * <code>k</code> by a factor of the length to the power <code>k</code>, and the pivot is scaled
   * accordingly.
   */
  private static final double SHOOTING_SINGULARITY = 1.0e-8;

  /** The results of {@link #shoot}. */
  private static final int SHOOTING_SOLVED = 0, SHOOTING_FAILED = 1, SHOOTING_SINGULAR = 2;

  /**
   * A condition which relates several values of the functions, <code>y(1)+y'(1) == 2</code>, as
   * the expression which should be zero.
   */
  private static final class CoupledCondition {
    final IExpr condition;

    /** The values the condition relates, <code>y(1)</code> and <code>y'(1)</code>. */
    final IExpr[] applications;

    /** The point of each value. */
    final double[] points;

    /** The component of the state of each value. */
    final int[] components;

    private CoupledCondition(IExpr condition, IExpr[] applications, double[] points,
        int[] components) {
      this.condition = condition;
      this.applications = applications;
      this.points = points;
      this.components = components;
    }

    /**
     * @return <code>null</code> if the condition relates fewer than two values, or a value which is
     *         not at a numeric point or not a component of the state
     */
    static CoupledCondition create(IExpr condition, ISymbol[] functions, int[] order,
        int[] offset) {
      java.util.Set<IExpr> found = new java.util.LinkedHashSet<IExpr>();
      collectApplications(condition, functions, found);
      if (found.size() < 2) {
        return null;
      }
      IExpr[] applications = found.toArray(new IExpr[found.size()]);
      double[] points = new double[applications.length];
      int[] components = new int[applications.length];
      for (int k = 0; k < applications.length; k++) {
        int[] derivativeOrder = new int[1];
        int index = applicationIndex(applications[k], functions, derivativeOrder);
        points[k] = ((IAST) applications[k]).arg1().evalfNaN();
        if (index < 0 || derivativeOrder[0] >= order[index] || Double.isNaN(points[k])) {
          return null;
        }
        components[k] = offset[index] + derivativeOrder[0];
      }
      return new CoupledCondition(condition, applications, points, components);
    }
  }

  /**
   * Find the initial values at <code>system.t0</code> which aren't given, so that the trajectory
   * from there meets the conditions at the other points: Newton's method on the differences at
   * those points, with a Jacobian of finite differences. A step which doesn't reduce the
   * differences is halved. A linear problem is solved by the first step, up to the error of the
   * finite differences, which further steps remove; differences of a <code>10^-9</code>th of the
   * values are accepted once no step reduces them.
   *
   * @param system the system whose initial state is completed in place
   * @param isGiven the components of the initial state which are given
   * @param points the points of all conditions
   * @param components the component of the state each condition is about
   * @param values the value of the component each condition requires
   * @param coupled the conditions which relate several values
   * @param sensitivity receives the largest change of a condition by a change of an initial value
   * @return {@link #SHOOTING_SOLVED}, {@link #SHOOTING_SINGULAR} if the conditions do not depend
   *         on the unknown initial values, or {@link #SHOOTING_FAILED}
   */
  private static int shoot(FirstOrderSystem system, boolean[] isGiven, double[] points,
      int[] components, double[] values, java.util.List<CoupledCondition> coupled,
      double[] sensitivity, EvalEngine engine) {
    final double[] state = system.initialState;
    final int dimension = state.length;
    int[] free = new int[dimension];
    int n = 0;
    for (int j = 0; j < dimension; j++) {
      if (!isGiven[j]) {
        free[n++] = j;
      }
    }
    double scale = 1.0;
    double length = 0.0;
    for (int j = 0; j < points.length; j++) {
      scale = Math.max(scale, Math.abs(values[j]));
      length = Math.max(length, Math.abs(points[j] - system.t0));
    }
    for (CoupledCondition condition : coupled) {
      for (double point : condition.points) {
        length = Math.max(length, Math.abs(point - system.t0));
      }
    }
    // the highest derivative order of a state component is below the dimension
    final double singularity = length >= 1.0 || length == 0.0 ? SHOOTING_SINGULARITY
        : SHOOTING_SINGULARITY * Math.pow(length, dimension);
    double[] residual = boundaryResiduals(system, points, components, values, coupled, engine);
    if (residual == null) {
      return SHOOTING_FAILED;
    }
    double norm = maxNorm(residual);
    for (int step = 0; step < MAX_SHOOTING_STEPS; step++) {
      if (norm <= 1.0e-13 * scale) {
        return SHOOTING_SOLVED;
      }
      double[][] jacobian = new double[n][n];
      for (int j = 0; j < n; j++) {
        final double saved = state[free[j]];
        final double h = 1.0e-6 * Math.max(1.0, Math.abs(saved));
        state[free[j]] = saved + h;
        double[] shifted =
            boundaryResiduals(system, points, components, values, coupled, engine);
        state[free[j]] = saved;
        if (shifted == null) {
          return SHOOTING_FAILED;
        }
        for (int i = 0; i < n; i++) {
          jacobian[i][j] = (shifted[i] - residual[i]) / h;
          sensitivity[0] = Math.max(sensitivity[0], Math.abs(jacobian[i][j]));
        }
      }
      double[] delta;
      try {
        org.hipparchus.linear.DecompositionSolver solver =
            new org.hipparchus.linear.LUDecomposition(
                new org.hipparchus.linear.Array2DRowRealMatrix(jacobian, false), singularity)
                .getSolver();
        delta = solver.solve(new org.hipparchus.linear.ArrayRealVector(residual, false))
            .toArray();
      } catch (MathRuntimeException mre) {
        // the conditions don't depend on the unknown initial values
        return SHOOTING_SINGULAR;
      }
      double[] start = state.clone();
      double factor = 1.0;
      double[] next = null;
      for (int halving = 0; halving <= MAX_STEP_HALVINGS; halving++) {
        for (int j = 0; j < n; j++) {
          state[free[j]] = start[free[j]] - factor * delta[j];
        }
        next = boundaryResiduals(system, points, components, values, coupled, engine);
        if (next != null && maxNorm(next) < norm) {
          break;
        }
        next = null;
        factor /= 2.0;
      }
      if (next == null) {
        // no step along the Newton direction gets closer to the conditions
        System.arraycopy(start, 0, state, 0, dimension);
        return norm <= 1.0e-9 * scale ? SHOOTING_SOLVED : SHOOTING_FAILED;
      }
      residual = next;
      norm = maxNorm(residual);
    }
    return norm <= 1.0e-9 * scale ? SHOOTING_SOLVED : SHOOTING_FAILED;
  }

  /**
   * The values which a method <code>{"Shooting", "StartingInitialConditions" -&gt; {y'(0) == 10}}
   * </code> starts from, stored in the initial state for the components which aren't given.
   */
  private static void startingInitialConditions(IAST ast, FirstOrderSystem system,
      boolean[] isGiven, EvalEngine engine) {
    for (int i = 4; i < ast.size(); i++) {
      IExpr option = ast.get(i);
      if (option.isRuleAST() && option.first() == S.Method) {
        option.second().has(entry -> {
          if (entry.isRuleAST() && entry.first().isString()
              && "StartingInitialConditions".equals(entry.first().toString())) {
            for (IExpr condition : entry.second().makeList()) {
              IExpr application = findApplication(condition, system.functions);
              if (application.isPresent()
                  && application.first().evalfNaN() == system.t0) {
                int[] derivativeOrder = new int[1];
                int index = applicationIndex(application, system.functions, derivativeOrder);
                int component = system.offset[index] + derivativeOrder[0];
                double value = condition.isEqual() && condition.argSize() == 2
                    ? conditionValue(
                        engine.evaluate(F.Subtract(condition.first(), condition.second())),
                        application, engine)
                    : Double.NaN;
                if (component < isGiven.length && !isGiven[component] && !Double.isNaN(value)) {
                  system.initialState[component] = value;
                }
              }
            }
          }
          return false;
        }, true);
      }
    }
  }

  /**
   * The largest change of a condition by a unit change of an initial value for which one
   * trajectory from end to end is accurate.
   */
  private static final double MAX_SHOOTING_SENSITIVITY = 1.0e4;

  /** The numbers of intervals which {@link #shootFromNodes} tries. */
  private static final int[] SHOOTING_INTERVALS = {20, 80, 240};

  /** The largest linear system which {@link #shootFromNodes} solves in a Newton step. */
  private static final int MAX_SHOOTING_UNKNOWNS = 600;

  /**
   * Solve a boundary value problem by shooting from many points at once: the states at the nodes
   * of a grid are unknowns, which the trajectories from one node to the next and the conditions
   * determine. The trajectories are short, so that they stay sensible where one from end to end
   * grows by many orders of magnitude, <code>y''(t) == 400*y(t)</code> on <code>0 &lt;= t &lt;=
   * 10</code> say.
   *
   * @return {@link #SHOOTING_SOLVED}, and the states in {@link FirstOrderSystem#nodeStates}, or
   *         {@link #SHOOTING_FAILED}
   */
  private static int shootFromNodes(FirstOrderSystem system, double[] points, int[] components,
      double[] values, java.util.List<CoupledCondition> coupled, EvalEngine engine) {
    if (system.layout != null || system.curve != null) {
      return SHOOTING_FAILED;
    }
    java.util.TreeSet<Double> conditionPoints = new java.util.TreeSet<Double>();
    conditionPoints.add(system.t0);
    for (double point : points) {
      conditionPoints.add(point);
    }
    for (CoupledCondition condition : coupled) {
      for (double point : condition.points) {
        conditionPoints.add(point);
      }
    }
    final double a = conditionPoints.first();
    final double b = conditionPoints.last();
    for (int intervals : SHOOTING_INTERVALS) {
      java.util.TreeSet<Double> nodes = new java.util.TreeSet<Double>(conditionPoints);
      final double h = (b - a) / intervals;
      for (int k = 1; k < intervals; k++) {
        double node = a + k * h;
        Double near = conditionPoints.ceiling(node - 0.25 * h);
        if (near == null || near > node + 0.25 * h) {
          nodes.add(node);
        }
      }
      if (nodes.size() * system.dimension() > MAX_SHOOTING_UNKNOWNS) {
        return SHOOTING_FAILED;
      }
      double[] times = new double[nodes.size()];
      int n = 0;
      for (double node : nodes) {
        times[n++] = node;
      }
      double[][] states = shootFromNodes(system, times, points, components, values, coupled, engine);
      if (states != null) {
        system.nodes = times;
        system.nodeStates = states;
        System.arraycopy(states[java.util.Arrays.binarySearch(times, system.t0)], 0,
            system.initialState, 0, system.dimension());
        return SHOOTING_SOLVED;
      }
    }
    return SHOOTING_FAILED;
  }

  /**
   * Newton's method for the states at the nodes <code>times</code>.
   *
   * @return <code>null</code> if it doesn't converge
   */
  private static double[][] shootFromNodes(FirstOrderSystem system, double[] times,
      double[] points, int[] components, double[] values,
      java.util.List<CoupledCondition> coupled, EvalEngine engine) {
    final int d = system.dimension();
    final int n = times.length;
    final int size = n * d;
    // a component with several conditions starts on the line through them
    double[] x = new double[size];
    double scale = 1.0;
    for (int c = 0; c < d; c++) {
      double first = Double.NaN;
      double firstValue = system.initialState[c];
      double last = Double.NaN;
      double lastValue = firstValue;
      for (int j = 0; j < points.length; j++) {
        if (components[j] == c) {
          scale = Math.max(scale, Math.abs(values[j]));
          if (Double.isNaN(first) || points[j] < first) {
            first = points[j];
            firstValue = values[j];
          }
          if (Double.isNaN(last) || points[j] > last) {
            last = points[j];
            lastValue = values[j];
          }
        }
      }
      for (int k = 0; k < n; k++) {
        double part = last > first ? (times[k] - first) / (last - first) : 0.0;
        x[k * d + c] = firstValue + part * (lastValue - firstValue);
      }
    }
    final FirstODE ode = new FirstODE(engine, system);
    double[][] ends = new double[n - 1][];
    double[] residual =
        nodeResiduals(system, ode, times, x, ends, points, components, values, coupled, engine);
    if (residual == null) {
      return null;
    }
    double norm = maxNorm(residual);
    for (int step = 0; step < MAX_SHOOTING_STEPS; step++) {
      double[][] jacobian = new double[size][size];
      for (int k = 0; k < n - 1; k++) {
        for (int c = 0; c < d; c++) {
          double[] state = java.util.Arrays.copyOfRange(x, k * d, (k + 1) * d);
          final double h = 1.0e-7 * Math.max(1.0e-3, Math.abs(state[c]));
          state[c] += h;
          double[] end = trajectoryEnd(ode, times[k], state, times[k + 1], engine);
          if (end == null) {
            return null;
          }
          for (int i = 0; i < d; i++) {
            jacobian[k * d + i][k * d + c] = (end[i] - ends[k][i]) / h;
          }
          jacobian[k * d + c][(k + 1) * d + c] = -1.0;
        }
      }
      int row = (n - 1) * d;
      for (int j = 0; j < points.length; j++) {
        jacobian[row++][java.util.Arrays.binarySearch(times, points[j]) * d + components[j]] = 1.0;
      }
      for (CoupledCondition condition : coupled) {
        double value = residual[row];
        for (int k = 0; k < condition.points.length; k++) {
          int column = java.util.Arrays.binarySearch(times, condition.points[k]) * d
              + condition.components[k];
          final double saved = x[column];
          final double h = 1.0e-7 * Math.max(1.0e-3, Math.abs(saved));
          x[column] = saved + h;
          jacobian[row][column] = (nodeCondition(condition, times, x, d, engine) - value) / h;
          x[column] = saved;
        }
        row++;
      }
      double[] delta;
      try {
        delta = new org.hipparchus.linear.LUDecomposition(
            new org.hipparchus.linear.Array2DRowRealMatrix(jacobian, false), 1.0e-14).getSolver()
                .solve(new org.hipparchus.linear.ArrayRealVector(residual, false)).toArray();
      } catch (MathRuntimeException mre) {
        return null;
      }
      double factor = 1.0;
      double[] nextResidual = null;
      double[] next = null;
      double[][] nextEnds = new double[n - 1][];
      for (int halving = 0; halving <= MAX_STEP_HALVINGS; halving++) {
        next = x.clone();
        for (int i = 0; i < size; i++) {
          next[i] -= factor * delta[i];
        }
        nextResidual = nodeResiduals(system, ode, times, next, nextEnds, points, components, values,
            coupled, engine);
        if (nextResidual != null && maxNorm(nextResidual) < norm) {
          break;
        }
        nextResidual = null;
        factor /= 2.0;
      }
      if (nextResidual == null) {
        // no step gets closer
        break;
      }
      x = next;
      residual = nextResidual;
      ends = nextEnds;
      norm = maxNorm(residual);
      if (norm <= 1.0e-13 * scale) {
        break;
      }
    }
    if (!(norm <= 1.0e-9 * scale)) {
      return null;
    }
    double[][] states = new double[n][];
    for (int k = 0; k < n; k++) {
      states[k] = java.util.Arrays.copyOfRange(x, k * d, (k + 1) * d);
    }
    return states;
  }

  /**
   * The gaps between the trajectories from the nodes and the states at the next nodes, followed by
   * the differences to the conditions.
   *
   * @param ends receives the ends of the trajectories
   * @return <code>null</code> if a trajectory doesn't reach the next node
   */
  private static double[] nodeResiduals(FirstOrderSystem system, FirstODE ode, double[] times,
      double[] x, double[][] ends, double[] points, int[] components, double[] values,
      java.util.List<CoupledCondition> coupled, EvalEngine engine) {
    final int d = system.dimension();
    final int n = times.length;
    double[] residual = new double[x.length];
    for (int k = 0; k < n - 1; k++) {
      ends[k] = trajectoryEnd(ode, times[k], java.util.Arrays.copyOfRange(x, k * d, (k + 1) * d),
          times[k + 1], engine);
      if (ends[k] == null) {
        return null;
      }
      for (int c = 0; c < d; c++) {
        residual[k * d + c] = ends[k][c] - x[(k + 1) * d + c];
      }
    }
    int row = (n - 1) * d;
    for (int j = 0; j < points.length; j++) {
      residual[row++] =
          x[java.util.Arrays.binarySearch(times, points[j]) * d + components[j]] - values[j];
    }
    for (CoupledCondition condition : coupled) {
      double value = nodeCondition(condition, times, x, d, engine);
      if (!Double.isFinite(value)) {
        return null;
      }
      residual[row++] = value;
    }
    return residual;
  }

  /** The value of the coupled condition for the states <code>x</code> at the nodes. */
  private static double nodeCondition(CoupledCondition condition, double[] times, double[] x,
      int d, EvalEngine engine) {
    IASTAppendable rules = F.ListAlloc(condition.applications.length);
    for (int k = 0; k < condition.applications.length; k++) {
      rules.append(F.Rule(condition.applications[k],
          F.num(x[java.util.Arrays.binarySearch(times, condition.points[k]) * d
              + condition.components[k]])));
    }
    return engine.evalN(F.subst(condition.condition, rules)).evalfNaN();
  }

  /** The state at <code>to</code> of the trajectory from <code>state</code>, or <code>null</code>. */
  private static double[] trajectoryEnd(FirstODE ode, double from, double[] state, double to,
      EvalEngine engine) {
    engine.checkTimeLimit();
    try {
      double distance = Math.abs(to - from);
      DormandPrince853Integrator integrator =
          new DormandPrince853Integrator(MIN_STEP * distance, distance, 1.0e-13, 1.0e-13);
      integrator.setMaxEvaluations(MAX_EVALUATIONS);
      double[] end =
          integrator.integrate(ode, new ODEState(from, state), to).getPrimaryState();
      for (double value : end) {
        if (!Double.isFinite(value)) {
          return null;
        }
      }
      return end;
    } catch (MathRuntimeException mre) {
      return null;
    }
  }

  static double maxNorm(double[] vector) {
    double norm = 0.0;
    for (double v : vector) {
      norm = Math.max(norm, Math.abs(v));
    }
    return norm;
  }

  /**
   * The differences between the components of the trajectory from the initial state of
   * <code>system</code> and the values the conditions at the points other than
   * <code>system.t0</code> require, followed by the values of the coupled conditions. The
   * trajectory is integrated once to each such point.
   *
   * @return <code>null</code> if the integration failed
   */
  private static double[] boundaryResiduals(FirstOrderSystem system, double[] points,
      int[] components, double[] values, java.util.List<CoupledCondition> coupled,
      EvalEngine engine) {
    int count = coupled.size();
    for (double point : points) {
      if (point != system.t0) {
        count++;
      }
    }
    double[] residual = new double[count];
    java.util.Map<Double, double[]> states = new java.util.HashMap<Double, double[]>();
    states.put(system.t0, system.initialState);
    FirstODE ode = new FirstODE(engine, system);
    int i = 0;
    for (int j = 0; j < points.length; j++) {
      if (points[j] == system.t0) {
        continue;
      }
      double[] state = stateAt(ode, system, points[j], states, engine);
      if (state == null) {
        return null;
      }
      residual[i++] = state[components[j]] - values[j];
    }
    for (CoupledCondition condition : coupled) {
      IASTAppendable rules = F.ListAlloc(condition.applications.length);
      for (int k = 0; k < condition.applications.length; k++) {
        double[] state = stateAt(ode, system, condition.points[k], states, engine);
        if (state == null) {
          return null;
        }
        rules.append(F.Rule(condition.applications[k], F.num(state[condition.components[k]])));
      }
      IExpr value = engine.evalN(F.subst(condition.condition, rules));
      if (!value.isReal() || !Double.isFinite(value.evalf())) {
        return null;
      }
      residual[i++] = value.evalf();
    }
    return residual;
  }

  /**
   * The state of the trajectory from the initial state of <code>system</code> at
   * <code>point</code>, integrated once per point.
   *
   * @param states the states which are already known, by their points
   * @return <code>null</code> if the integration failed
   */
  private static double[] stateAt(FirstODE ode, FirstOrderSystem system, double point,
      java.util.Map<Double, double[]> states, EvalEngine engine) {
    double[] state = states.get(point);
    if (state == null) {
      engine.checkTimeLimit();
      double distance = Math.abs(point - system.t0);
      try {
        DormandPrince853Integrator integrator =
            new DormandPrince853Integrator(MIN_STEP * distance, distance, 1.0e-12, 1.0e-12);
        integrator.setMaxEvaluations(MAX_EVALUATIONS);
        state = integrator
            .integrate(ode, new ODEState(system.t0, system.initialState.clone()), point)
            .getPrimaryState();
      } catch (MathRuntimeException mre) {
        return null;
      }
      states.put(point, state);
    }
    return state;
  }

  /**
   * The solutions <code>functions</code> as the second argument of <code>NDSolveValue</code> asks
   * for them: a list for <code>{y}</code>, the function itself for <code>y</code>.
   */
  static IExpr asRequested(IAST ast, IAST functions) {
    return ast.arg2().isList() ? functions : functions.arg1();
  }

  /**
   * Integrate the system and assemble the solution.
   *
   * @param ast the whole <code>NDSolve(...)</code> or <code>NDSolveValue(...)</code> expression
   * @param system the reduced first order system
   * @param tMin the start of the requested range
   * @param tMax the end of the requested range
   * @param engine the evaluation engine
   * @param ruleForm <code>true</code> for <code>{{y->InterpolatingFunction(...)}}</code>,
   *        <code>false</code> for the interpolating function itself
   * @return the solution
   */
  private static IExpr integrate(IAST ast, FirstOrderSystem system, double tMin, double tMax,
      MethodSettings method, EvalEngine engine, boolean ruleForm) {
    final ISymbol head = ast.topHead();
    // The initial conditions are given at t0, which need not be the start of the requested range.
    // An interior t0 is propagated twice, once in each direction, because a dense output model runs
    // in one direction only - DenseOutputModel.append rejects a model of the opposite direction
    // with a propagation direction mismatch. The way back is integrated first, so that the events
    // on it are acted on first.
    method.eventStopTime = Double.NaN;
    method.stateAtStop = null;
    DenseOutputModel backward =
        (tMin < system.t0) ? propagate(head, system, tMin, method, engine) : null;
    final double backwardStop = method.eventStopTime;
    method.eventStopTime = Double.NaN;
    final double[] backwardState = method.stateAtStop;
    method.stateAtStop = null;
    method.lastEventTime = Double.NaN;
    method.lastResetTime = Double.NaN;
    method.lastResetState = null;
    DenseOutputModel forward =
        (tMax > system.t0) ? propagate(head, system, tMax, method, engine) : null;
    // an event may stop the integration before its first step: only the values at t0 are left
    final double[] startState = forward == null && method.stateAtStop != null ? method.stateAtStop
        : backward == null && backwardState != null ? backwardState : system.initialState;
    if (forward == null && backward == null && startState == system.initialState
        && (tMin != system.t0 || tMax != system.t0)) {
      return F.NIL;
    }
    // Read the domain back from the models rather than from the requested range: an event which
    // stopped the integration leaves the model ending where the event was found, and that shorter
    // interval is the one the solution is actually defined on.
    double domainMin =
        (backward != null) ? stoppedEnd(reachedEnd(backward, tMin), backwardStop) : system.t0;
    double domainMax = (forward != null)
        ? stoppedEnd(reachedEnd(forward, tMax), method.eventStopTime)
        : system.t0;
    // an action at the end of the range: no step follows it, so the model doesn't hold its state
    double[] finalState = forward != null ? method.stateAtStop : null;
    if (forward != null && !Double.isFinite(method.eventStopTime)) {
      double near = 1.0e-9 * method.timeSize(domainMax);
      if (Math.abs(method.lastEventTime - domainMax) <= near) {
        // the integrator acted at the end already
        finalState = Math.abs(method.lastResetTime - domainMax) <= near //
            ? method.lastResetState
            : null;
      } else {
        finalState = actionsAtEnd(system, forward, domainMax, method, engine);
      }
    }

    if (system.constraints != null
        && (system.constraints.isMachine() || system.constraints.fIsFollowing[0])) {
      for (DenseOutputModel model : new DenseOutputModel[] {forward, backward}) {
        if (model instanceof StepTimesOutputModel steps) {
          steps.setProjection(system.constraints::project);
        }
      }
    }
    final int numberOfFunctions = system.functions.length;
    IASTAppendable solutions = F.ListAlloc(numberOfFunctions);
    for (int j = 0; j < numberOfFunctions; j++) {
      // the solution of function j is state component offset[j], the one holding y rather than one
      // of the derivatives the reduction introduced
      // the range of the single point t0 has the initial value only
      // the components up to blockEnd are y, y', ..., the derivatives of the function
      int blockEnd =
          (j + 1 < numberOfFunctions ? system.offset[j + 1] : system.dimension()) - 1;
      IExpr interpolation = forward == null && backward == null
          ? InterpolatingFunctionExpr.newInstance(startState, system.t0, system.offset[j],
              system.layout)
          : InterpolatingFunctionExpr.newInstance(forward, backward, system.t0, system.offset[j],
              blockEnd, domainMin, domainMax, system.layout, finalState);
      solutions.append(system.result(j, interpolation, ruleForm));
    }
    // NDSolve wraps the rules in the outer list a Solve style result has, so that Part(s,1) picks
    // one solution. NDSolveValue hands back the function itself, and a list of them if a list was
    // asked for.
    if (ruleForm) {
      return F.list(solutions);
    }
    return asRequested(ast, solutions);
  }

  /**
   * Run the actions of the <code>WhenEvent</code> equations which hold at the end of the range. The
   * integrator acts on a zero inside a step, but not on one at the last point it steps to, where
   * no sign change follows.
   *
   * @return the state after the actions, or <code>null</code> if none of them changed it
   */
  private static double[] actionsAtEnd(FirstOrderSystem system, DenseOutputModel forward,
      double end, MethodSettings method, EvalEngine engine) {
    if (method.whenEvents.isEmpty()) {
      return null;
    }
    ODEStateAndDerivative state = forward.getInterpolatedState(end);
    double[] result = null;
    for (ODEEventDetector detector : method.eventDetectors(system, true, engine)) {
      if (detector instanceof WhenEventDetector) {
        WhenEventDetector whenEvent = (WhenEventDetector) detector;
        if (whenEvent.fBecomesTrue || !whenEvent.reachesZero(state)) {
          continue;
        }
        if (whenEvent.act(state, true) == Action.RESET_STATE) {
          result = method.lastResetState;
          state = new ODEStateAndDerivative(end, result.clone(),
              state.getPrimaryDerivative());
        }
      }
    }
    return result;
  }

  /**
   * Run the actions of the events at the point <code>end</code> where one piece of an integration
   * ends and the next one starts, which neither of them acts on.
   *
   * @param last <code>true</code> if no piece follows
   * @return the state after the actions, or <code>null</code> if none of them changed it
   */
  static double[] actionsBetweenPieces(java.util.List<ODEEventDetector> detectors,
      DenseOutputModel model, double end, boolean last, MethodSettings method) {
    double[] result = null;
    for (ODEEventDetector detector : detectors) {
      if (!(detector instanceof WhenEventDetector)) {
        continue;
      }
      final WhenEventDetector whenEvent = (WhenEventDetector) detector;
      final ODEStateAndDerivative state = model.getInterpolatedState(end);
      if (!whenEvent.fBecomesTrue) {
        if (!whenEvent.reachesZero(state)) {
          continue;
        }
      } else if (whenEvent.fIsEquation || last || whenEvent.value(state) != 0.0
          || !(whenEvent.value(model.getInterpolatedState(end - 1.0e-6)) < 0.0)) {
        // the function goes on to positive values from an exact zero
        continue;
      }
      if (whenEvent.act(state, true) == Action.RESET_STATE) {
        result = method.lastResetState;
      }
    }
    return result;
  }

  /**
   * The end of the domain: the time of the event which stopped the integration, if the model ends
   * just after it.
   *
   * @param end the final time of the model
   * @param stop the time of the stopping event, or {@link Double#NaN}
   */
  private static double stoppedEnd(double end, double stop) {
    return Double.isFinite(stop) && Math.abs(end - stop) <= 1.0e-9 * Math.max(1.0, Math.abs(stop))
        ? stop
        : end;
  }

  /**
   * Where a propagation ended: the point an event stopped it at, or the requested bound when it ran
   * the whole way.
   *
   * <p>
   * The model's own final time is not used as-is for the second case. Accumulating steps can leave
   * it an ulp short of the target - <code>0.9999999999999999</code> for a range ending at
   * <code>1</code> - which would put the endpoint the caller asked about just outside the domain
   * and make sampling it report an extrapolation. Anything that close means the whole range was
   * covered, and the requested bound is the exact one to report.
   *
   * @param model the model a propagation produced
   * @param requested the time the propagation was asked to reach
   */
  private static double reachedEnd(DenseOutputModel model, double requested) {
    double actual = model.getFinalTime();
    if (Double.isInfinite(requested)) {
      // a range like {t, 0, Infinity} ends where an event stopped it or the stepping gave up
      return actual;
    }
    double slack = 1.0e-9 * Math.max(1.0, Math.abs(requested));
    return (Math.abs(actual - requested) <= slack) ? requested : actual;
  }

  /**
   * Integrate the system from its initial point to <code>target</code>, keeping the continuous
   * extension the integrator builds as it steps.
   *
   * @param head <code>NDSolve</code> or <code>NDSolveValue</code>, for the messages
   * @param system the reduced first order system
   * @param target the time to integrate to, which may lie below <code>system.t0</code>
   * @param engine the evaluation engine
   * @return the dense output model covering the interval between the two times, which is the
   *         stretch which could be integrated when the stepping gave up before
   *         <code>target</code>
   */
  private static DenseOutputModel propagate(ISymbol head, FirstOrderSystem system, double target,
      MethodSettings method, EvalEngine engine) {
    method.occurrences.clear();
    method.isSwitching = false;
    if (method.discontinuityProcessing && system.nodes == null) {
      final IExpr[] floors = new IExpr[system.derivatives.length];
      boolean changed = false;
      for (int i = 0; i < floors.length; i++) {
        floors[i] = NDSolveSwitching.floorForm(system.derivatives[i], system);
        changed |= floors[i] != system.derivatives[i];
      }
      if (changed) {
        system = system.restart(floors, system.t0, system.initialState);
      }
    }
    java.util.List<IExpr> jumps = new java.util.ArrayList<>();
    double[] breaks = breakPoints(system, system.t0, target, jumps, engine);
    if (!method.discontinuityProcessing && !jumps.isEmpty()) {
      // only the impulses stay
      jumps.removeIf(jump -> !jump.isAST(S.DiracDelta, 2));
      if (jumps.isEmpty()) {
        breaks = new double[0];
      }
    }
    final boolean hasDelta = jumps.stream().anyMatch(jump -> jump.isAST(S.DiracDelta, 2));
    if (system.nodes != null) {
      return propagateFromNodes(head, system, target, method, engine);
    }
    if (breaks.length == 0 && !hasDelta) {
      return propagateSmooth(head, system, target, method, engine, null);
    }
    // The right hand side jumps at the break points - HeavisideTheta(t-1) at t == 1 - where a step
    // size control would shrink its step for ever. Between two of them it is smooth: every
    // stretch is integrated on its own, with the jumping terms held at the value they have inside
    // it, and started from the state the stretch before ended in.
    DenseOutputModel whole = null;
    double from = system.t0;
    double[] state = system.initialState.clone();
    for (int k = 0; k <= breaks.length; k++) {
      double to = k < breaks.length ? breaks[k] : target;
      double middle = 0.5 * (from + to);
      IASTAppendable frozen = F.ListAlloc(jumps.size());
      for (IExpr jump : jumps) {
        frozen.append(F.Rule(jump,
            engine.evalN(F.subst(jump, F.Rule(system.timeVar, F.num(middle))))));
      }
      IExpr[] derivatives = new IExpr[system.derivatives.length];
      for (int i = 0; i < derivatives.length; i++) {
        // If(True, a, b) and Piecewise({{a, False}}, b) with a frozen condition are evaluated to
        // their branch, so that the machine number translation sees the branch alone
        derivatives[i] = F.subst(system.derivatives[i], frozen);
        if (derivatives[i] != system.derivatives[i]) {
          derivatives[i] = engine.evaluate(derivatives[i]);
        }
      }
      FirstOrderSystem stretch = system.restart(derivatives, from, state);
      if (system.constraints != null) {
        stretch.constraints = system.constraints.freeze(frozen);
        // where the algebraic equations jump, their functions jump with them
        try {
          stretch.stateBefore = state.clone();
          stretch.constraints.solve(from, state);
        } catch (MathRuntimeException mre) {
          if (whole == null) {
            throw mre;
          }
          // At `1` == `2`, step size is effectively zero; singularity or stiff system suspected.
          Errors.printMessage(head, "ndsz", F.list(system.timeVar, F.num(from)), engine);
          break;
        }
      }
      double[][] end = new double[1][];
      DenseOutputModel model;
      try {
        model = propagateSmooth(head, stretch, to, method, engine, end);
      } catch (MathRuntimeException mre) {
        if (whole == null) {
          throw mre;
        }
        // the solution ends before the stretch which can't begin
        // At `1` == `2`, step size is effectively zero; singularity or stiff system suspected.
        Errors.printMessage(head, "ndsz", F.list(system.timeVar, F.num(from)), engine);
        break;
      }
      whole = join(whole, model);
      if (end[0] == null) {
        // the stepping gave up inside this stretch, or an event stopped it: the solution ends there
        break;
      }
      from = to;
      state = end[0];
      if (hasDelta && k < breaks.length) {
        state = afterImpulses(system, jumps, to, state, target >= system.t0, engine);
      }
    }
    return whole;
  }

  /**
   * Integrate the solution of a boundary value problem from {@link FirstOrderSystem#t0} to
   * <code>target</code>, starting anew from the known state at every node.
   */
  private static DenseOutputModel propagateFromNodes(ISymbol head, FirstOrderSystem system,
      double target, MethodSettings method, EvalEngine engine) {
    final double[] nodes = system.nodes;
    final int direction = target >= system.t0 ? 1 : -1;
    DenseOutputModel whole = null;
    for (int k = java.util.Arrays.binarySearch(nodes, system.t0);; k += direction) {
      final int next = k + direction;
      final boolean isLast = next < 0 || next >= nodes.length - (direction > 0 ? 1 : 0)
          || direction * (nodes[next] - target) >= 0.0 || (direction < 0 && next == 0);
      double[][] end = new double[1][];
      FirstOrderSystem stretch = system.restart(system.derivatives, nodes[k], system.nodeStates[k]);
      whole = join(whole,
          propagateSmooth(head, stretch, isLast ? target : nodes[next], method, engine, end));
      if (isLast || end[0] == null) {
        return whole;
      }
    }
  }

  /**
   * The state after the terms <code>c(t, y)*DiracDelta(a*t+b)</code> of the right hand sides which
   * act at the time <code>t</code>: every component changes by <code>c(t, y)/Abs(a)</code>, with
   * the state <code>y</code> before all of these changes.
   *
   * @param state the state which the integration reached at <code>t</code>
   * @param forward <code>false</code> if the integration runs towards smaller times
   * @return the new state
   */
  private static double[] afterImpulses(FirstOrderSystem system, java.util.List<IExpr> jumps,
      double t, double[] state, boolean forward, EvalEngine engine) {
    double[] result = state.clone();
    if (system.layout != null) {
      return result;
    }
    IAST rules = system.substitutions(t, state);
    double[] change = new double[state.length];
    for (IExpr jump : jumps) {
      if (!jump.isAST(S.DiracDelta, 2)
          || Math.abs(jumpZero(jump.first(), system, engine) - t) > 1.0e-12 * Math.max(1.0,
              Math.abs(t))) {
        continue;
      }
      double weight =
          1.0 / Math.abs(engine.evalN(F.D(jump.first(), system.timeVar)).evalfNaN());
      ISymbol delta = F.Dummy("delta");
      for (int i = 0; i < change.length; i++) {
        IExpr term = F.subst(system.derivatives[i], jump, delta);
        IExpr coefficient = engine.evaluate(F.D(term, delta));
        if (coefficient.isFree(delta)) {
          double value = engine.evalN(F.subst(coefficient, rules)).evalfNaN();
          if (!Double.isNaN(value)) {
            change[i] += weight * value;
          }
        }
      }
    }
    if (system.massMatrix != null) {
      // the right hand sides of the highest derivatives are those of M.h == f
      final int[] highest = system.highestComponents;
      double[] force = new double[highest.length];
      for (int j = 0; j < highest.length; j++) {
        force[j] = change[highest[j]];
      }
      double[] solved = system.massMatrix
          .solve(new org.hipparchus.linear.ArrayRealVector(force, false)).toArray();
      for (int j = 0; j < highest.length; j++) {
        change[highest[j]] = solved[j];
      }
    }
    for (int i = 0; i < change.length; i++) {
      result[i] += forward ? change[i] : -change[i];
    }
    return result;
  }

  /**
   * The times strictly between <code>from</code> and <code>to</code> at which the right hand side
   * jumps: the zeros of the arguments of <code>HeavisideTheta</code>, <code>UnitStep</code>,
   * <code>Sign</code> and <code>DiracDelta</code> which are linear in the independent variable and
   * free of the unknown functions. They are sorted in the direction of the integration.
   *
   * @param jumps receives the jumping terms
   */
  private static double[] breakPoints(FirstOrderSystem system, double from, double to,
      java.util.List<IExpr> jumps, EvalEngine engine) {
    java.util.TreeSet<Double> times = new java.util.TreeSet<>();
    for (IExpr derivative : system.derivatives) {
      collectJumps(derivative, system, from, to, jumps, times, engine);
    }
    if (system.constraints != null) {
      for (IExpr equation : system.constraints.values()) {
        collectJumps(equation, system, from, to, jumps, times, engine);
      }
    }
    // the same time, found from two terms or at an end of the interval, can differ by rounding
    double[] result = new double[times.size()];
    int size = 0;
    double last = from;
    for (double t : (to >= from ? times : times.descendingSet())) {
      if (!isSameTime(t, last) && !isSameTime(t, to)) {
        result[size++] = t;
        last = t;
      }
    }
    return java.util.Arrays.copyOf(result, size);
  }

  /** Whether two times are too close to each other for an integration between them. */
  private static boolean isSameTime(double s, double t) {
    return Math.abs(s - t) <= 4096.0 * Math.max(Math.ulp(s), Math.ulp(t));
  }

  private static void collectJumps(IExpr expr, FirstOrderSystem system, double from, double to,
      java.util.List<IExpr> jumps, java.util.Set<Double> times, EvalEngine engine) {
    if (!expr.isAST()) {
      return;
    }
    IAST ast = (IAST) expr;
    if ((ast.isAST(S.HeavisideTheta, 2) || ast.isAST(S.UnitStep, 2) || ast.isAST(S.Sign, 2)
        || ast.isAST(S.DiracDelta, 2)) && !ast.arg1().isFree(system.timeVar)) {
      if (addJump(ast, F.List(ast.arg1()), system, from, to, jumps, times, engine)) {
        return;
      }
    }
    if (ast.isAST(S.Floor, 2) && !ast.arg1().isFree(system.timeVar)
        && addFloorJumps(ast, system, from, to, jumps, times, engine)) {
      return;
    }
    if ((ast.isAST(S.Less) || ast.isAST(S.LessEqual) || ast.isAST(S.Greater)
        || ast.isAST(S.GreaterEqual)) && ast.argSize() >= 2 && !ast.isFree(system.timeVar)) {
      // the condition t < 1 of If(t < 1, a, b) or Piecewise({{a, t < 1}}, b) changes its value
      // where the difference of two neighbouring sides changes its sign; it is frozen to True or
      // False inside a stretch, which makes the If or Piecewise evaluate to one branch
      if (addJump(ast, F.ListAlloc(ast.argSize() - 1).appendArgs(1, ast.argSize(),
          i -> F.Subtract(ast.get(i), ast.get(i + 1))), system, from, to, jumps, times, engine)) {
        return;
      }
    }
    for (int i = 0; i < ast.size(); i++) {
      collectJumps(ast.get(i), system, from, to, jumps, times, engine);
    }
  }

  /** The most integers at which <code>Floor</code> of the independent variable jumps. */
  private static final int MAX_FLOOR_JUMPS = 1000;

  /**
   * Add <code>Floor(a*t+b)</code> to the jumping terms and the points between <code>from</code> and
   * <code>to</code> where its argument is an integer to the break points.
   *
   * @return <code>false</code> if the argument isn't linear in the independent variable alone, or
   *         there are too many of these points
   */
  private static boolean addFloorJumps(IAST floor, FirstOrderSystem system, double from, double to,
      java.util.List<IExpr> jumps, java.util.Set<Double> times, EvalEngine engine) {
    if (Double.isInfinite(to) || Double.isNaN(jumpZero(floor.arg1(), system, engine))) {
      return false;
    }
    final double u =
        engine.evalN(F.subst(floor.arg1(), F.Rule(system.timeVar, F.num(from)))).evalfNaN();
    final double v =
        engine.evalN(F.subst(floor.arg1(), F.Rule(system.timeVar, F.num(to)))).evalfNaN();
    if (!(Math.abs(u - v) <= MAX_FLOOR_JUMPS)) {
      return false;
    }
    for (double n = Math.ceil(Math.min(u, v)); n <= Math.max(u, v); n++) {
      final double t = jumpZero(F.Subtract(floor.arg1(), F.ZZ((long) n)), system, engine);
      if (t > Math.min(from, to) && t < Math.max(from, to)) {
        times.add(t);
      }
    }
    if (!jumps.contains(floor)) {
      jumps.add(floor);
    }
    return true;
  }

  /**
   * Add <code>jump</code> to the jumping terms and the zeros of the <code>arguments</code> to the
   * break points, if every one of them is free of the unknown functions and linear in the
   * independent variable. Nothing is added unless all of them are.
   *
   * @param arguments the argument of a step function, or the list of the differences of the
   *        neighbouring sides of a comparison
   * @return <code>false</code> if an argument doesn't have this form
   */
  private static boolean addJump(IAST jump, IAST arguments, FirstOrderSystem system, double from,
      double to, java.util.List<IExpr> jumps, java.util.Set<Double> times, EvalEngine engine) {
    double[] zeros = new double[arguments.argSize()];
    for (int i = 1; i <= zeros.length; i++) {
      zeros[i - 1] = jumpZero(arguments.get(i), system, engine);
      if (Double.isNaN(zeros[i - 1])) {
        return false;
      }
    }
    if (!jumps.contains(jump)) {
      jumps.add(jump);
    }
    for (double zero : zeros) {
      if (zero > Math.min(from, to) && zero < Math.max(from, to)) {
        times.add(zero);
      }
    }
    return true;
  }

  /**
   * The zero of <code>argument</code> in the independent variable.
   *
   * @return {@link Double#NaN} if <code>argument</code> isn't free of the unknown functions and
   *         linear in the independent variable, {@link Double#POSITIVE_INFINITY} if it is a
   *         constant
   */
  private static double jumpZero(IExpr argument, FirstOrderSystem system, EvalEngine engine) {
    for (ISymbol function : system.functions) {
      if (!argument.isFree(function)) {
        return Double.NaN;
      }
    }
    argument = engine.evaluate(argument);
    if (!argument.isPolynomialOfMaxDegree(system.timeVar, 1)) {
      return Double.NaN;
    }
    double a = engine.evalN(F.subst(argument, F.Rule(system.timeVar, F.C0))).evalfNaN();
    double b = engine.evalN(F.subst(argument, F.Rule(system.timeVar, F.C1))).evalfNaN() - a;
    double zero = -a / b;
    if (!Double.isFinite(zero)) {
      return Double.isFinite(a) && b == 0.0 ? Double.POSITIVE_INFINITY : Double.NaN;
    }
    return zero;
  }

  /**
   * Integrate a system whose right hand side is smooth. Unless an explicit method was named, a
   * {@link StiffnessMonitor} watches the explicit steps, and once they are bounded by stability
   * rather than accuracy a {@link StiffIntegrator} goes on from the last of them.
   *
   * @param end receives the state the integration ended in at index 0, or <code>null</code> there
   *        if the stepping gave up before <code>target</code>; may be <code>null</code>
   * @return <code>null</code> if an event at the start stops the integration
   */
  private static DenseOutputModel propagateSmooth(ISymbol head, FirstOrderSystem system,
      double target, MethodSettings method, EvalEngine engine, double[][] end) {
    if (system.constraints != null) {
      final double[] state = WhenEventDetector.afterStart(
          method.eventDetectors(system, target >= system.t0, engine), system.t0, 0.0,
          system.stateBefore != null ? system.stateBefore : system.initialState,
          system.initialState, system, method, engine);
      if (method.stateAtStop != null) {
        return null;
      }
      if (state != system.initialState) {
        system = system.restart(system.derivatives, system.t0, state);
      }
      if (method.history != null) {
        for (int i = 0; i < MAX_START_ROUNDS && method.history.setStart(system.t0, state); i++) {
          system.constraints.solve(system.t0, state);
        }
      }
    }
    if (method.discontinuityProcessing) {
      final NDSolveSwitching switching =
          NDSolveSwitching.create(system, target >= system.t0, engine);
      method.isSwitching = switching != null;
      if (switching != null) {
        return switching.propagate(head, system, target, method, end);
      }
    }
    final FirstODE ode = new FirstODE(engine, system);
    final Stretch stretch = new Stretch();
    // the events are created once, so that the stiff integrator which takes over goes on with the
    // same ones
    final DenseOutputModel model = propagateStretch(head, system, system, ode, true, target, method,
        method.evaluationBudget(ode), method.eventDetectors(system, target >= system.t0, engine),
        stretch, engine);
    if (end != null && stretch.last != null && Math.abs(stretch.last.getTime() - target) <= 1.0e-9
        * Math.max(1.0, Math.abs(target))) {
      // an event which stopped the integration before the target ends the solution there
      end[0] = stretch.last.getPrimaryState().clone();
    }
    return model;
  }

  /** The most values which are tried for functions which depend on their own delayed values. */
  private static final int MAX_START_ROUNDS = 50;

  /** How the integration of a stretch of a solution ended. */
  static final class Stretch {
    /** The state at the end, <code>null</code> if the stepping gave up before. */
    ODEStateAndDerivative last = null;

    /** The number of evaluations of the right hand sides. */
    int evaluations = 0;
  }

  /**
   * Integrate a system whose right hand sides are smooth until <code>target</code> or an event.
   *
   * @param system the system, whose symbolic right hand sides a stiff integrator differentiates
   * @param given the system as it was given, whose names the monitors use
   * @param ode the right hand sides of <code>system</code>
   * @param stiffCapable <code>false</code> if <code>ode</code> isn't given by the symbolic right
   *        hand sides
   * @param budget the most evaluations of the right hand sides
   * @param stretch receives how the integration ended
   */
  static DenseOutputModel propagateStretch(ISymbol head, FirstOrderSystem system,
      FirstOrderSystem given, OrdinaryDifferentialEquation ode, boolean stiffCapable,
      double target, MethodSettings method, int budget,
      java.util.List<ODEEventDetector> detectors, Stretch stretch, EvalEngine engine) {
    final boolean forward = target >= system.t0;
    // the curve of algebraic equations is followed by its own tangent, which a linearly implicit
    // method cannot differentiate
    stiffCapable = stiffCapable && system.curve == null;
    boolean stiff = stiffCapable && method.stiffMethod && !method.stiffnessSwitching;
    AbstractIntegrator integrator =
        stiff ? method.createStiffIntegrator(system, target, true, engine)
            : method.createIntegrator(system, engine);
    boolean iterates = true;
    StiffnessMonitor monitor = !stiff && stiffCapable && method.switchesToStiff() //
        ? new StiffnessMonitor(ode, target)
        : null;
    DenseOutputModel whole = null;
    // clone, so that the two directions both start from the initial conditions
    ODEState start = new ODEState(system.t0, system.initialState.clone());
    if (system.curve == null) {
      for (double derivative : ode.computeDerivatives(system.t0, system.initialState.clone())) {
        if (Double.isNaN(derivative)) {
          throw new NonNumericDerivative(system.t0);
        }
      }
    }
    final java.util.List<DelayedJumpDetector> jumps =
        new java.util.ArrayList<DelayedJumpDetector>();
    if (method.history != null) {
      method.history.setProjection(
          system.constraints != null ? system.constraints::project : state -> state,
          system.constraints != null ? system.constraints::forgetProjection : () -> {
          });
      final java.util.List<ODEEventDetector> events = detectors;
      for (DelayHistory.Use use : method.history.uses()) {
        jumps.add(new DelayedJumpDetector(use, system, method, events, jumps, engine));
      }
      detectors = new java.util.ArrayList<ODEEventDetector>(events);
      detectors.addAll(jumps);
    }
    int evaluations = 0;
    boolean oneStep = false;
    final FailingTime failing = new FailingTime(method.monitored(ode, given, engine));
    int shorterSteps = 0;
    while (true) {
      integrator.setMaxEvaluations(Math.max(1, budget - evaluations));
      if (!jumps.isEmpty()) {
        // before the step becomes a part of the solution
        integrator.addStepHandler(step -> {
          for (DelayedJumpDetector jump : jumps) {
            if (jump.isNegative(step.getCurrentState())) {
              // shorter steps lead to the time where this begins
              failing.fTime = step.getCurrentState().getTime();
              throw new MathIllegalStateException(LocalizedCoreFormats.SIMPLE_MESSAGE,
                  "the delay is negative");
            }
          }
        });
      }
      DenseOutputModel model = new StepTimesOutputModel();
      integrator.addStepHandler(model);
      LastStepRecorder recorder = new LastStepRecorder();
      integrator.addStepHandler(recorder);
      if (monitor != null) {
        integrator.addStepHandler(monitor);
      }
      if (method.history != null) {
        integrator.addStepHandler(method.history);
      }
      method.addStepMonitor(integrator, given, engine);
      for (ODEEventDetector detector : detectors) {
        integrator.addEventDetector(detector);
      }
      ODEStateAndDerivative last;
      try {
        try {
          last = integrator.integrate(failing, start, target);
        } catch (MathRuntimeException mre) {
          if (monitor != null && monitor.isStiffAt(recorder.lastState != null //
              ? recorder.lastState
              : new ODEStateAndDerivative(start.getTime(), start.getPrimaryState(),
                  ode.computeDerivatives(start.getTime(), start.getPrimaryState())),
              forward)) {
            // a step ran into the fast decaying direction of a very stiff system, where the
            // state overflowed
            throw new StiffnessDetected();
          }
          throw mre;
        }
      } catch (StiffnessDetected sd) {
        // The explicit steps are bounded by stability rather than accuracy: the stiff integrator
        // goes on from the end of the last step, which the model already holds.
        if (recorder.lastState != null) {
          model.finish(recorder.lastState);
          whole = join(whole, model);
          start = method.restart(recorder.lastState);
        }
        evaluations += integrator.getEvaluations();
        integrator = method.createStiffIntegrator(system, target, true, engine);
        stiff = true;
        monitor = null;
        continue;
      } catch (RadauIntegrator.NoConvergence nc) {
        model.finish(recorder.lastState);
        whole = join(whole, model);
        start = method.restart(recorder.lastState);
        evaluations += integrator.getEvaluations();
        iterates = false;
        integrator = method.createStiffIntegrator(system, target, false, engine);
        continue;
      } catch (MathRuntimeException mre) {
        final ODEState reachedState = recorder.lastState != null ? recorder.lastState : start;
        final double shorter = failing.shorterStep(reachedState.getTime(), target);
        if (integrator instanceof AdaptiveStepsizeIntegrator && shorter > method.minStep
            && shorterSteps < MAX_SHORTER_STEPS
            && (method.lastResetTime != reachedState.getTime() || method.lastResetState != null)) {
          // a trial step led to a state where the equations have no solution
          if (recorder.lastState != null) {
            model.finish(recorder.lastState);
            whole = join(whole, model);
            shorterSteps = 0;
          }
          shorterSteps++;
          start = method.restart(reachedState);
          evaluations += integrator.getEvaluations();
          integrator = stiff ? method.createStiffIntegrator(system, target, iterates, engine)
              : method.createIntegrator(system, engine);
          ((AdaptiveStepsizeIntegrator) integrator)
              .setInitialStepSize(Math.min(shorter, method.maxStep));
          continue;
        }
        if (monitor != null && Math.abs(reachedState.getTime() - system.t0) //
            <= SMALL_START * Math.abs(target - system.t0)) {
          // no explicit step leads away from the start; the stiff integrator evaluates the
          // derivatives only within its small first steps
          evaluations += integrator.getEvaluations();
          integrator = method.createStiffIntegrator(system, target, true, engine);
          stiff = true;
          monitor = null;
          shorterSteps = 0;
          if (recorder.lastState != null) {
            model.finish(recorder.lastState);
            whole = join(whole, model);
            start = method.restart(recorder.lastState);
          }
          continue;
        }
        if (mre.getSpecifier() == LocalizedODEFormats.MULTISTEP_STARTER_STOPPED_EARLY
            && !oneStep) {
          // the range left is too short for the first steps of a multistep method, which a
          // one-step method takes
          if (recorder.lastState != null) {
            model.finish(recorder.lastState);
            whole = join(whole, model);
            start = method.restart(recorder.lastState);
          }
          evaluations += integrator.getEvaluations();
          integrator = method.createOneStepIntegrator();
          oneStep = true;
          continue;
        }
        // The stepping gave up before the requested time was reached - the step size collapsed
        // at a singularity, the state went to NaN, or the evaluation budget ran out. That is the
        // ordinary outcome of a shooting method whose current guess sends the trajectory to
        // infinity well short of the endpoint, so the stretch which was integrated is thrown away
        // only if there is none: `integrate` reads the domain of the solution back off the model
        // rather than from the requested range, so a model which stops early becomes a solution
        // defined on the shorter interval instead of no solution at all.
        if (recorder.lastState != null) {
          // `DenseOutputModel` learns its final time and the index it interpolates from in
          // `finish`, which only a completed integration calls - `init` left the final time at the
          // target which was never reached. Close the model here with the last state which was
          // actually stepped to.
          model.finish(recorder.lastState);
          whole = join(whole, model);
        }
        if (whole == null) {
          // not one step was taken, so there is nothing to hand back
          throw mre;
        }
        final double reached = whole.getFinalTime();
        if (Math.abs(reached - target) <= 1.0e-10 * Math.max(1.0, Math.abs(target))) {
          // an event changed the state at the target, and no step fits into the rest of the way
          stretch.evaluations = evaluations + integrator.getEvaluations();
          final ODEStateAndDerivative end = recorder.lastState;
          if (end != null) {
            stretch.last = method.lastResetTime == end.getTime() && method.lastResetState != null
                ? new ODEStateAndDerivative(end.getTime(), method.lastResetState.clone(),
                    end.getPrimaryDerivative())
                : end;
          }
          return whole;
        }
        // At `1` == `2`, step size is effectively zero; singularity or stiff system suspected.
        Errors.printMessage(head, "ndsz", F.list(system.timeVar, F.num(reached)), engine);
        return whole;
      }
      whole = join(whole, model);
      stretch.evaluations = evaluations + integrator.getEvaluations();
      stretch.last = recorder.lastState != null ? recorder.lastState : last;
      return whole;
    }
  }

  /** <code>model</code> appended to <code>whole</code>, which may be <code>null</code>. */
  static DenseOutputModel join(DenseOutputModel whole, DenseOutputModel model) {
    if (whole == null || model == null) {
      return whole == null ? model : whole;
    }
    whole.append(model);
    return whole;
  }

  /** The number of times a step which left the domain of the equations is made shorter. */
  private static final int MAX_SHORTER_STEPS = 40;

  /** Remembers the time at which the right hand sides can't be evaluated. */
  private static final class FailingTime implements OrdinaryDifferentialEquation {
    private final OrdinaryDifferentialEquation fEquation;
    private double fTime = Double.NaN;
    /** Whether the integrator found no size for its first step. */
    private boolean fIsLost = false;

    FailingTime(OrdinaryDifferentialEquation equation) {
      fEquation = equation;
    }

    /**
     * The next step to try from <code>t</code>, <code>NaN</code> if nothing else has failed.
     *
     * @param target the time at the end of the integration
     */
    double shorterStep(double t, double target) {
      final double step = fIsLost ? SMALL_START * Math.abs(target - t) : 0.25 * Math.abs(fTime - t);
      fTime = Double.NaN;
      fIsLost = false;
      return step;
    }

    @Override
    public int getDimension() {
      return fEquation.getDimension();
    }

    @Override
    public double[] computeDerivatives(double t, double[] state) {
      if (Double.isNaN(t)) {
        fIsLost = true;
      }
      try {
        final double[] derivatives = fEquation.computeDerivatives(t, state);
        for (double derivative : derivatives) {
          if (Double.isNaN(derivative)) {
            // the integrator may stop because of it
            fTime = t;
            break;
          }
        }
        return derivatives;
      } catch (MathRuntimeException mre) {
        fTime = t;
        throw mre;
      }
    }
  }

  /** Thrown where the right hand sides have no numeric value at the start of an integration. */
  static final class NonNumericDerivative extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final double time;

    NonNumericDerivative(double time) {
      super("non-numeric derivative", null, false, false);
      this.time = time;
    }
  }

  /** Thrown by a {@link StiffnessMonitor} to stop the explicit integration of a stiff system. */
  private static final class StiffnessDetected extends RuntimeException {
    private static final long serialVersionUID = 1L;

    StiffnessDetected() {
      super("stiff system", null, false, false);
    }
  }

  /**
   * Watches the steps of an explicit integrator for the sign of a stiff system: steps which are
   * kept small by the stability of the method along a fast decaying direction rather than by its
   * accuracy. After {@link #FIRST_STIFFNESS_CHECK} and then every {@link #STIFFNESS_CHECK_STEPS}
   * steps, while the target is still more than {@link #FIRST_REMAINING_STEPS} or
   * {@link #STIFFNESS_REMAINING_STEPS} steps away, it compares the largest step of the last ones
   * with the most negative real part of the eigenvalues of the Jacobian, approximated by finite
   * differences. A stability bounded step size keeps hitting the bound and falling back, so the
   * largest step rather than the current one estimates it.
   */
  private static final class StiffnessMonitor implements ODEStepHandler {
    private final OrdinaryDifferentialEquation fODE;
    private final double fTarget;
    /** The number of steps since the last check. */
    private int fSteps = STIFFNESS_CHECK_STEPS - FIRST_STIFFNESS_CHECK;
    /** The number of steps to the target which have to remain at the next check. */
    private double fRemaining = FIRST_REMAINING_STEPS;
    /** The largest step since the last check. */
    private double fMaxStep = 0.0;
    /** The state at the end of the last completed step. */
    private ODEStateAndDerivative fLastState = null;

    StiffnessMonitor(OrdinaryDifferentialEquation ode, double target) {
      fODE = ode;
      fTarget = target;
    }

    /**
     * The check is made here, before the events of the step are looked for, and not in
     * {@link #handleStep(ODEStateInterpolator)}: that is also called for the parts of a step which
     * an event ends. An exception there would lose the action of the event, and the stiff
     * integrator would go on from a state beyond it, where the event doesn't happen again.
     */
    @Override
    public void updateOnStep(ODEStateInterpolator interpolator) {
      final ODEStateAndDerivative start = interpolator.getPreviousState();
      fMaxStep = Math.max(fMaxStep,
          Math.abs(interpolator.getCurrentState().getTime() - start.getTime()));
      if (++fSteps < STIFFNESS_CHECK_STEPS
          || start != fLastState && fSteps < STIFFNESS_CHECK_STEPS + FIRST_STIFFNESS_CHECK) {
        // too early, or an event has just changed the state. The check waits for a step after
        // another one, but there is none if a value near zero changes its sign all the time.
        return;
      }
      final double step = fMaxStep;
      final double remaining = fRemaining;
      fSteps = 0;
      fMaxStep = 0.0;
      fRemaining = STIFFNESS_REMAINING_STEPS;
      if (!(step > 0.0) || Math.abs(fTarget - start.getTime()) < remaining * step) {
        return;
      }
      if (step * decayRate(start, interpolator.isForward()) > STIFFNESS_RATIO) {
        throw new StiffnessDetected();
      }
    }

    @Override
    public void handleStep(ODEStateInterpolator interpolator) {
      fLastState = interpolator.getCurrentState();
    }

    /**
     * Whether a component of the solution decays at <code>state</code> so fast that explicit steps
     * to the target aren't feasible.
     */
    boolean isStiffAt(ODEStateAndDerivative state, boolean forward) {
      return Math.abs(fTarget - state.getTime())
          * decayRate(state, forward) > STIFFNESS_REMAINING_STEPS;
    }

    /**
     * The largest <code>-Re(lambda)</code> of the eigenvalues <code>lambda</code> of the Jacobian
     * at <code>state</code>, or 0 if it can't be determined. Integrating towards smaller times, the
     * components which decay are those with <code>Re(lambda) &gt; 0</code>.
     */
    private double decayRate(ODEStateAndDerivative state, boolean forward) {
      final double t = state.getTime();
      final double[] y = state.getPrimaryState();
      final double[] f0 = state.getPrimaryDerivative();
      final int n = y.length;
      final double root = Math.sqrt(Math.ulp(1.0));
      final double[][] jacobian = new double[n][n];
      boolean isZero = true;
      for (int j = 0; j < n; j++) {
        double[] shifted = y.clone();
        double delta = root * Math.max(1.0e-5, Math.abs(y[j]));
        shifted[j] += delta;
        double[] f = fODE.computeDerivatives(t, shifted);
        for (int i = 0; i < n; i++) {
          jacobian[i][j] = (f[i] - f0[i]) / delta;
          if (!Double.isFinite(jacobian[i][j])) {
            return 0.0;
          }
          isZero &= jacobian[i][j] == 0.0;
        }
      }
      if (isZero) {
        // constant rates; the decomposition of the zero matrix fails
        return 0.0;
      }
      final double[][] matrix = withoutZeroRows(jacobian);
      if (matrix.length == 0) {
        return 0.0;
      }
      final double[][] balanced = balanced(matrix);
      double rate = decayRate(balanced, forward);
      if (Double.isNaN(rate)) {
        rate = decayRate(matrix, forward);
      }
      if (Double.isNaN(rate)) {
        final double largest = largestEigenvalue(balanced);
        rate = forward ? -largest : largest;
        if (rate < 0.0) {
          // the one at the other end is the largest one after a shift
          for (int i = 0; i < balanced.length; i++) {
            balanced[i][i] -= largest;
          }
          final double other = largestEigenvalue(balanced) + largest;
          rate = forward ? -other : other;
        }
      }
      return Math.max(0.0, rate);
    }

    /** The rate for a matrix, <code>NaN</code> if its eigenvalues aren't found. */
    private static double decayRate(double[][] matrix, boolean forward) {
      try {
        double rate = 0.0;
        for (org.hipparchus.complex.Complex lambda : new org.hipparchus.linear.EigenDecompositionNonSymmetric(
            new org.hipparchus.linear.Array2DRowRealMatrix(matrix, true)).getEigenvalues()) {
          rate = Math.max(rate, forward ? -lambda.getReal() : lambda.getReal());
        }
        return rate;
      } catch (MathRuntimeException mre) {
        return Double.NaN;
      }
    }

    /**
     * A matrix with the same eigenvalues except for zeros. The components which only events change
     * have rows of zeros.
     */
    private static double[][] withoutZeroRows(double[][] matrix) {
      double[][] result = matrix;
      while (true) {
        final double[][] a = result;
        final int[] kept = java.util.stream.IntStream.range(0, a.length)
            .filter(i -> java.util.Arrays.stream(a[i]).anyMatch(x -> x != 0.0)).toArray();
        if (kept.length == a.length) {
          return a;
        }
        result = java.util.Arrays.stream(kept)
            .mapToObj(i -> java.util.Arrays.stream(kept).mapToDouble(j -> a[i][j]).toArray())
            .toArray(double[][]::new);
      }
    }

    /**
     * A matrix with the same eigenvalues whose rows have about the size of its columns. The states
     * may have units as different as the ones of a mass fraction and an energy.
     */
    private static double[][] balanced(double[][] matrix) {
      final int n = matrix.length;
      final double[][] a =
          java.util.Arrays.stream(matrix).map(double[]::clone).toArray(double[][]::new);
      boolean isDone = false;
      for (int round = 0; round < MAX_BALANCING && !isDone; round++) {
        isDone = true;
        for (int i = 0; i < n; i++) {
          double row = 0.0;
          double column = 0.0;
          for (int j = 0; j < n; j++) {
            if (j != i) {
              row += Math.abs(a[i][j]);
              column += Math.abs(a[j][i]);
            }
          }
          if (row == 0.0 || column == 0.0) {
            continue;
          }
          // a power of two changes no digits
          final double factor = Math.scalb(1.0, Math.getExponent(Math.sqrt(row / column)));
          if (factor != 1.0) {
            isDone = false;
            for (int j = 0; j < n; j++) {
              a[i][j] /= factor;
              a[j][i] *= factor;
            }
          }
        }
      }
      return a;
    }

    private static final int MAX_BALANCING = 20;

    /** The steps of the power iteration. */
    private static final int MAX_POWER = 100;

    /** The real eigenvalue with the largest absolute value, approximated by a power iteration. */
    private static double largestEigenvalue(double[][] matrix) {
      final int n = matrix.length;
      double[] x = new double[n];
      for (int i = 0; i < n; i++) {
        x[i] = 1.0 / (i + 1);
      }
      double eigenvalue = 0.0;
      for (int step = 0; step < MAX_POWER; step++) {
        final double[] next = new double[n];
        double product = 0.0;
        double squares = 0.0;
        double largest = 0.0;
        for (int i = 0; i < n; i++) {
          for (int j = 0; j < n; j++) {
            next[i] += matrix[i][j] * x[j];
          }
          product += next[i] * x[i];
          squares += x[i] * x[i];
          largest = Math.max(largest, Math.abs(next[i]));
        }
        eigenvalue = product / squares;
        if (!(largest > 0.0) || Double.isInfinite(largest)) {
          break;
        }
        for (int i = 0; i < n; i++) {
          x[i] = next[i] / largest;
        }
      }
      return Double.isFinite(eigenvalue) ? eigenvalue : 0.0;
    }
  }

  /**
   * The Jacobian of a system, <code>null</code> if it can't be found symbolically.
   */
  static StiffIntegrator.Jacobian jacobian(FirstOrderSystem system, EvalEngine engine) {
    return SymbolicJacobian.create(system, engine);
  }

  /**
   * Remembers the last step an integrator completed.
   *
   * <p>
   * A {@link DenseOutputModel} keeps every step, but does not say where the stepping stopped until
   * it is closed, and it is only closed by an integration which reached its target. This records
   * the state to close it with when one does not.
   */
  private static final class LastStepRecorder implements ODEStepHandler {
    /** The state at the end of the last completed step, or <code>null</code> if there was none. */
    private ODEStateAndDerivative lastState = null;

    @Override
    public void handleStep(ODEStateInterpolator interpolator) {
      lastState = interpolator.getCurrentState();
    }
  }

  /**
   * The settings of the <code>Method</code>, <code>AccuracyGoal</code> and
   * <code>PrecisionGoal</code> options.
   *
   * <pre>
   * Method -&gt; m                              (* a time integration method *)
   * Method -&gt; {"name", "sub" -&gt; value, ...}  (* a method with sub-options *)
   * Method -&gt; {"TimeIntegration" -&gt; m}       (* a named solution stage *)
   * Method -&gt; {"controller", Method -&gt; m}    (* a controller wrapping a submethod *)
   * </pre>
   */
  static final class MethodSettings {
    /** The time integration method, one of the names {@link #createIntegrator} knows. */
    String timeIntegration = "ExplicitRungeKutta";

    /** The absolute local error the integrator is asked for. */
    double absoluteTolerance = TOLERANCE;

    /** The relative local error the integrator is asked for. */
    double relativeTolerance = TOLERANCE;

    /** The largest step the integrator may take, and the interval events are checked over. */
    double maxStep = 100.0;

    /**
     * The largest distance of two points an event function is evaluated at: a function which
     * changes its sign twice between two such points has no event there.
     */
    double eventCheckInterval = 100.0;

    /** <code>StepMonitor</code>, evaluated after every step, or {@link F#NIL}. */
    IExpr stepMonitor = F.NIL;

    /** <code>EvaluationMonitor</code>, evaluated with the right hand sides, or {@link F#NIL}. */
    IExpr evaluationMonitor = F.NIL;

    /**
     * <code>MaxStepFraction</code>, the largest step as a part of the requested range.
     */
    double maxStepFraction = 0.1;

    /** <code>false</code> if the value of an option was not understood. */
    private boolean valid = true;

    /**
     * The length of the integration range where it is shorter than one, otherwise one: the
     * smallest steps the integrators may take shrink with it, so that a range much shorter than
     * {@link #MIN_STEP} can still be integrated.
     */
    double shortRangeFactor = 1.0;

    /** The smallest step the adaptive integrators may take. */
    double minStep = MIN_STEP;

    /**
     * <code>MaxStepSize</code>, or {@link Double#NaN} for the default, a tenth of the requested
     * range.
     */
    double maxStepSize = Double.NaN;

    /**
     * <code>StartingStepSize</code>, or {@link Double#NaN} to let the integrator choose. For a fixed
     * step method it is the step.
     */
    double startingStepSize = Double.NaN;

    /** The most right hand side evaluations, from <code>MaxSteps</code>. */
    int maxEvaluations = MAX_EVALUATIONS;

    /**
     * The time of the event whose action stopped the last integration, or {@link Double#NaN}. The
     * integrator ends its last step a little after the root of the event function, where the sign
     * has certainly changed; the solution ends at the root, the time the action was given.
     */
    double eventStopTime = Double.NaN;

    /**
     * The state after an event which stopped the integration where a stretch of it starts, or
     * <code>null</code>. No step of the stretch holds this state.
     */
    double[] stateAtStop = null;

    /** The time of the last action of a <code>WhenEvent</code>. */
    double lastEventTime = Double.NaN;

    /** The time of the last action of a <code>WhenEvent</code> which changed the state. */
    double lastResetTime = Double.NaN;

    /** The times of all these actions. */
    final java.util.List<Double> resetTimes = new java.util.ArrayList<Double>();

    /** The state after that action, or <code>null</code>. */
    double[] lastResetState = null;

    /** The state from which another integration goes on after the last step ended in this one. */
    ODEState restart(ODEState reached) {
      final boolean isReset = lastResetState != null && lastResetTime == reached.getTime();
      return new ODEState(reached.getTime(),
          (isReset ? lastResetState : reached.getPrimaryState()).clone());
    }

    /**
     * <code>"DiscontinuityProcessing"</code>: whether the right hand sides are split where a step
     * function in them jumps.
     */
    boolean discontinuityProcessing = true;

    /** <code>true</code> if <code>MaxSteps</code> was given. */
    boolean maxStepsGiven = false;

    /**
     * The most right hand side evaluations of an integration: without <code>MaxSteps</code> the
     * larger budget {@link #MAX_MACHINE_EVALUATIONS} if every right hand side is evaluated in
     * machine numbers.
     */
    int evaluationBudget(FirstODE ode) {
      return !maxStepsGiven && ode.isMachine() ? MAX_MACHINE_EVALUATIONS : maxEvaluations;
    }

    /** <code>true</code> if the steps have a fixed size, the <code>"FixedStep"</code> controller. */
    boolean fixedStep = false;

    /** The method of {@link NDSolveOneStep} which was named, or <code>null</code>. */
    IExpr oneStepMethod = null;

    /** The <code>"DifferenceOrder"</code> of a Runge-Kutta method, or 0 for the default. */
    int differenceOrder = 0;

    /** One entry per <code>"Event"</code> expression; empty when no events were asked for. */
    IExpr[] events = new IExpr[0];

    /** The held right hand side of <code>"EventAction"</code>. */
    IExpr eventAction = F.binaryAST2(S.Throw, S.Null, F.$str(STOP_INTEGRATION));

    /** <code>"Direction"</code>: <code>1</code>, <code>-1</code> or <code>0</code> for All. */
    int direction = 0;

    /** <code>"EventCondition"</code>, or {@link F#NIL} when the event is unconditional. */
    IExpr eventCondition = F.NIL;

    /**
     * <code>"EventLocationMethod"</code>, one of <code>Brent</code>,
     * <code>LinearInterpolation</code>.
     */
    String eventLocationMethod = "Brent";

    /** The <code>"MaxIterations"</code> sub-option of the event location method. */
    int eventMaxIterations = 100;

    /** The <code>WhenEvent(cond, action)</code> entries of the equations. */
    java.util.List<IAST> whenEvents = java.util.Collections.emptyList();
    /** The values of the functions at earlier times, <code>null</code> if no equation uses them. */
    DelayHistory history = null;

    /**
     * Whether a step may be longer than a delay. It is repeated then until the values agree which it
     * reads and which it leads to, with the methods which can do that.
     */
    private boolean repeatsSteps = false;

    /** Keep the values which the equations of <code>system</code> read at earlier times. */
    void setHistory(DelayHistory history, FirstOrderSystem system) {
      this.history = history;
      history.setComponents(f -> system.componentIndex(F.unaryAST1(f, system.timeVar)),
          shortRangeFactor, Math.max(absoluteTolerance, relativeTolerance));
      history.setStart(system.t0, system.initialState);
      // a function which only changes in events has the same value in the whole step
      final java.util.function.Predicate<ISymbol> isChanging = f -> {
        final int i = system.componentIndex(F.unaryAST1(f, system.timeVar));
        return i < 0 || !system.derivatives[i].isZero()
            || system.constraints != null && system.constraints.contains(i);
      };
      final double delay = history.leastDelay(isChanging);
      final boolean isShort = delay < eventCheckInterval;
      repeatsSteps = isShort || history.hasVariableDelay(isChanging);
      if (!isShort) {
        // a step only reads the values in the steps before it
        maxStep = Math.min(maxStep, delay);
      }
      minStep = Math.min(minStep, 1.0e-10 * maxStep);
      eventCheckInterval = Math.min(eventCheckInterval, maxStep);
    }

    /** <code>true</code> if a time integration method was named, which is then used throughout. */
    boolean methodNamed = false;

    /** <code>true</code> if <code>"StiffnessSwitching"</code> was asked for. */
    boolean stiffnessSwitching = false;

    /** <code>true</code> if a stiff method was named: the stiff integrator is used throughout. */
    boolean stiffMethod = false;

    /** <code>true</code> if <code>AccuracyGoal</code> or <code>PrecisionGoal</code> was given. */
    boolean goalsGiven = false;

    /**
     * The tightest tolerance of the stiff integrator where the explicit one has given goals: a
     * sub-option of the callers which solve a part of the system numerically. {@link Double#NaN}
     * without it.
     */
    double stiffTolerance = Double.NaN;

    /**
     * Whether the explicit integration switches to the stiff integrator once its steps are bounded
     * by stability rather than by accuracy: the default when no method was named, or when
     * <code>"StiffnessSwitching"</code> was.
     */
    boolean switchesToStiff() {
      return stiffnessSwitching || (!methodNamed && !stiffMethod);
    }

    /**
     * Read the options.
     *
     * @param options the evaluated option values, indexed by {@link NDSolve#METHOD} and friends
     * @param ast the whole call, for messages
     * @param range the width of the requested range, used to bound the event check interval
     * @param engine the evaluation engine
     * @return the settings, or <code>null</code> if an option was not understood
     */
    static MethodSettings parse(IExpr[] options, IAST ast, double range, EvalEngine engine) {
      MethodSettings settings = new MethodSettings();
      if (options != null && options.length > PRECISION_GOAL) {
        // the given options, not the evaluated defaults
        options = options.clone();
        for (int i = 4; i < ast.size(); i++) {
          // an option given before one of the step options, which the generic option reading
          // stops at
          IExpr entry = ast.get(i);
          if (entry.isRuleAST()) {
            if (entry.first() == S.Method) {
              options[METHOD] = entry.second();
            } else if (entry.first() == S.AccuracyGoal) {
              options[ACCURACY_GOAL] = entry.second();
            } else if (entry.first() == S.PrecisionGoal) {
              options[PRECISION_GOAL] = entry.second();
            }
          }
        }
        // AccuracyGoal is the absolute local error, PrecisionGoal the relative one, both given as
        // a number of digits. Automatic keeps the default, which is tighter than the roughly eight
        // digits which are used at machine precision, because the accuracy of a located event is
        // bounded by it.
        if (!isGoal(S.AccuracyGoal, options[ACCURACY_GOAL], ast, engine)
            || !isGoal(S.PrecisionGoal, options[PRECISION_GOAL], ast, engine)) {
          return null;
        }
        if (options[ACCURACY_GOAL] != null && options[ACCURACY_GOAL].isInfinity()
            && options[PRECISION_GOAL] != null && options[PRECISION_GOAL].isInfinity()) {
          // Both Accuracy and Precision goals are sufficiently large to allow effectively zero
          // tolerance.
          Errors.printMessage(ast.topHead(), "agpginf", F.CEmptyList, engine);
          return null;
        }
        double accuracy = digitsToTolerance(options[ACCURACY_GOAL]);
        if (!Double.isNaN(accuracy)) {
          settings.absoluteTolerance = accuracy;
          settings.goalsGiven = true;
        }
        double precision = digitsToTolerance(options[PRECISION_GOAL]);
        if (!Double.isNaN(precision)) {
          settings.relativeTolerance = precision;
          settings.goalsGiven = true;
        }
        if (!settings.parseMethod(options[METHOD], ast, engine)) {
          return null;
        }
      }
      settings.parseStepOptions(ast, engine);
      if (!settings.valid) {
        return null;
      }
      if (!Double.isNaN(settings.maxStepSize)) {
        settings.maxStep = settings.maxStepSize;
      } else if (range > 0.0) {
        settings.maxStep = settings.maxStepFraction == 0.1 //
            ? Math.min(settings.maxStep, range / 10.0)
            : settings.maxStepFraction * range;
      }
      settings.eventCheckInterval = range > 0.0 && Double.isFinite(range) //
          ? Math.min(settings.maxStep, range / EVENT_CHECKS)
          : settings.maxStep;
      if (range > 0.0 && range < 1.0) {
        settings.shortRangeFactor = range;
        settings.minStep = MIN_STEP * range;
      }
      return settings;
    }

    /**
     * Whether <code>value</code> is a number of digits, <code>Infinity</code> or
     * <code>Automatic</code>; anything else is reported.
     */
    private static boolean isGoal(ISymbol option, IExpr value, IAST ast, EvalEngine engine) {
      if (value == null || value.isAutomatic() || value.isInfinity()
          || Double.isFinite(value.evalfNaN())) {
        return true;
      }
      // The value of the option `1` is not Automatic, Infinity or a positive machine-sized integer
      // or real.
      Errors.printMessage(ast.topHead(), option == S.PrecisionGoal ? "precg" : "accg",
          F.List(F.Rule(option, value)), engine);
      return false;
    }

    /** Report the value of the option <code>entry</code>, which can't be used. */
    private void invalid(IExpr entry, IAST ast, EvalEngine engine) {
      Errors.printUnknownOptionSetting(ast.topHead(), entry, ast, engine);
      valid = false;
    }

    /**
     * <code>equation</code> which evaluates the <code>EvaluationMonitor</code> with every
     * evaluation of its right hand sides.
     */
    OrdinaryDifferentialEquation monitored(OrdinaryDifferentialEquation equation,
        FirstOrderSystem system, EvalEngine engine) {
      if (evaluationMonitor.isNIL()) {
        return equation;
      }
      return new OrdinaryDifferentialEquation() {
        @Override
        public int getDimension() {
          return equation.getDimension();
        }

        @Override
        public double[] computeDerivatives(double t, double[] state) {
          double[] stateDot = equation.computeDerivatives(t, state);
          engine.evaluate(F.subst(evaluationMonitor, system.substitutions(t, state, stateDot)));
          return stateDot;
        }
      };
    }

    /** Evaluate the <code>StepMonitor</code> after every step of <code>integrator</code>. */
    void addStepMonitor(AbstractIntegrator integrator, FirstOrderSystem system,
        EvalEngine engine) {
      if (stepMonitor.isPresent()) {
        integrator.addStepHandler(interpolator -> {
          ODEStateAndDerivative state = interpolator.getCurrentState();
          engine.evaluate(F.subst(stepMonitor, system.substitutions(state.getTime(),
              state.getPrimaryState(), state.getPrimaryDerivative())));
        });
      }
    }

    /**
     * Read the options <code>StartingStepSize</code>, <code>MaxStepSize</code>,
     * <code>MaxStepFraction</code>, <code>MaxSteps</code>, <code>StepMonitor</code> and
     * <code>EvaluationMonitor</code> from the trailing rules of the call. They are recognized by
     * name, so that they are read however the symbols were entered.
     */
    private void parseStepOptions(IAST ast, EvalEngine engine) {
      for (int i = 4; i < ast.size(); i++) {
        IExpr entry = ast.get(i);
        if (!entry.isRuleAST() || !entry.first().isSymbol()) {
          continue;
        }
        String name = ((ISymbol) entry.first()).getSymbolName();
        IExpr value = entry.second();
        if ("StepMonitor".equalsIgnoreCase(name)) {
          stepMonitor = value.isNone() ? F.NIL : value;
        } else if ("EvaluationMonitor".equalsIgnoreCase(name)) {
          evaluationMonitor = value.isNone() ? F.NIL : value;
        } else if (value.isAutomatic()) {
          continue;
        } else if ("StartingStepSize".equalsIgnoreCase(name)) {
          double step = value.evalfNaN();
          if (step > 0.0 && Double.isFinite(step)) {
            startingStepSize = step;
          } else {
            // Value of StartingStepSize -> `1` is not a positive real number or Automatic.
            Errors.printMessage(ast.topHead(), "ndsss", F.list(value), engine);
            valid = false;
          }
        } else if ("MaxStepFraction".equalsIgnoreCase(name)) {
          double fraction = value.evalfNaN();
          if (fraction > 0.0 && Double.isFinite(fraction)) {
            maxStepFraction = fraction;
          } else {
            invalid(entry, ast, engine);
          }
        } else if (entry.first() == S.MaxStepSize || "MaxStepSize".equalsIgnoreCase(name)) {
          double step = value.evalfNaN();
          if (step > 0.0 && !Double.isNaN(step)) {
            maxStepSize = Double.isInfinite(step) ? Double.MAX_VALUE : step;
          } else if (value.isInfinity()) {
            maxStepSize = Double.MAX_VALUE;
          } else {
            invalid(entry, ast, engine);
          }
        } else if ("MaxSteps".equalsIgnoreCase(name)) {
          maxStepsGiven = true;
          if (value.isInfinity()) {
            maxEvaluations = Integer.MAX_VALUE;
          } else {
            int steps = value.toIntDefault();
            if (steps > 0) {
              // a step of the eighth order method takes a dozen evaluations, and some are rejected
              maxEvaluations = steps > Integer.MAX_VALUE / 16 ? Integer.MAX_VALUE : 16 * steps;
            } else {
              // The value of the option `1` should be a positive integer or Infinity.
              Errors.printMessage(ast.topHead(), "ioppf", F.list(entry), engine);
              valid = false;
            }
          }
        }
      }
    }

    /** Turn a number of digits into a tolerance, e.g. <code>8</code> into <code>10^-8</code>. */
    private static double digitsToTolerance(IExpr goal) {
      if (goal == null || !goal.isReal()) {
        return Double.NaN;
      }
      double digits = goal.evalfNaN();
      return Double.isNaN(digits) ? Double.NaN : Math.pow(10.0, -digits);
    }

    private static void printUnknownMethod(IExpr method, IAST ast, EvalEngine engine) {
      // The value of the option `1` is not a known built-in method, ...
      Errors.printMessage(ast.topHead(), "bdmtd", F.list(F.Rule(S.Method, method)), engine);
    }

    /** Read one <code>Method</code> value, which may nest. */
    private boolean parseMethod(IExpr method, IAST ast, EvalEngine engine) {
      if (method == null || method.isAutomatic()) {
        return true;
      }
      if (NDSolveOneStep.isMethod(NDSolveOneStep.name(method))) {
        final IExpr unknown = NDSolveOneStep.unknownPart(method);
        if (unknown.isPresent()) {
          if (unknown.isRuleAST()) {
            Errors.printUnknownOptionSetting(ast.topHead(), unknown, ast, engine);
          } else {
            printUnknownMethod(unknown, ast, engine);
          }
          return false;
        }
        oneStepMethod = method;
        methodNamed = true;
        return true;
      }
      if (method.isString()) {
        return setTimeIntegration(method.toString(), ast, engine);
      }
      if (!method.isList()) {
        printUnknownMethod(method, ast, engine);
        return false;
      }
      IAST list = (IAST) method;
      for (int i = 1; i < list.size(); i++) {
        IExpr entry = list.get(i);
        if (entry.isString()) {
          // the leading name of a method or of a controller such as "EventLocator"
          if ("FixedStep".equals(entry.toString())) {
            // a controller: the method of its "Method" sub-option takes the fixed steps
            fixedStep = true;
            methodNamed = true;
          } else if (!"EventLocator".equals(entry.toString())
              && !setTimeIntegration(entry.toString(), ast, engine)) {
            return false;
          }
          continue;
        }
        if (entry.isAutomatic()) {
          // a submethod left to the default, e.g. {"ExplicitRungeKutta", Automatic}
          continue;
        }
        if (!entry.isRuleAST()) {
          Errors.printUnknownOptionSetting(ast.topHead(), entry, ast, engine);
          return false;
        }
        IExpr lhs = entry.first();
        IExpr rhs = entry.second();
        String name = lhs.isString() ? lhs.toString() : lhs.toString();
        switch (name) {
          case "TimeIntegration":
          case "Method":
            if ("Extrapolation".equals(timeIntegration)
                && NDSolveOneStep.name(rhs).startsWith("Explicit")) {
              // the steps which are extrapolated: any of them gives the same accuracy
              break;
            }
            if (!parseMethod(rhs, ast, engine)) {
              return false;
            }
            break;
          case "Event":
            events = rhs.isList() ? ((IAST) rhs).toArray(1) : new IExpr[] {rhs};
            break;
          case "EventAction":
            eventAction = rhs;
            break;
          case "Direction":
            direction = rhs == S.All ? 0 : rhs.toIntDefault();
            if (direction != 0 && direction != 1 && direction != -1) {
              Errors.printUnknownOptionSetting(ast.topHead(), entry, ast, engine);
              return false;
            }
            break;
          case "EventCondition":
            eventCondition = rhs;
            break;
          case "EventLocationMethod":
            if (!setEventLocationMethod(rhs, ast, engine)) {
              return false;
            }
            break;
          case "StartingInitialConditions":
            // the start of a shooting method, read where the boundary conditions are
          case "IndexReduction":
          case "EquationSimplification":
          case "DAEInitialization":
          case "PDEDiscretization":
          case "SpatialDiscretization":
          case "ParametricSensitivity":
          case "ImplicitSolver":
          case "Coefficients":
          case "MaxDifferenceOrder":
          case "StiffnessTest":
          case "MaxIterations":
            // settings of details which are chosen automatically here
            break;
          case "DiscontinuityProcessing":
            if (!rhs.isTrue() && !rhs.isFalse() && !rhs.isAutomatic()) {
              // Method `1` for solution stage `2` is not one of `3`.
              Errors.printMessage(ast.topHead(), "bdsmtd",
                  F.list(rhs, lhs, F.list(S.Automatic, S.True, S.False)), engine);
              return false;
            }
            discontinuityProcessing = !rhs.isFalse();
            break;
          case "StiffGoal":
            stiffTolerance = digitsToTolerance(rhs);
            break;
          case "DifferenceOrder":
            differenceOrder = rhs.isAutomatic() ? 0 : rhs.toIntDefault();
            if (differenceOrder < 0) {
              Errors.printUnknownOptionSetting(ast.topHead(), entry, ast, engine);
              return false;
            }
            break;
          default:
            // Unknown option `1` in `2`.
            Errors.printUnknownOptionSetting(ast.topHead(), entry, ast, engine);
            return false;
        }
      }
      return true;
    }

    private boolean setEventLocationMethod(IExpr value, IAST ast, EvalEngine engine) {
      IExpr name = value;
      if (value.isList() && value.size() > 1) {
        name = value.first();
        for (int i = 2; i < value.size(); i++) {
          IExpr entry = ((IAST) value).get(i);
          if (entry.isRuleAST() && "MaxIterations".equals(entry.first().toString())) {
            int iterations = entry.second().toIntDefault();
            if (iterations > 0) {
              eventMaxIterations = iterations;
            }
          }
        }
      }
      if (name.isAutomatic()) {
        return true;
      }
      String method = name.toString();
      if ("Brent".equals(method) || "LinearInterpolation".equals(method)) {
        eventLocationMethod = method;
        return true;
      }
      // "StepBegin" and "StepEnd" report the event at a step boundary rather than solving for it,
      // which the integrator does not offer a hook for.
      Errors.printUnknownOptionSetting(ast.topHead(),
          F.Rule(F.$str("EventLocationMethod"), value), ast, engine);
      return false;
    }

    private boolean setTimeIntegration(String name, IAST ast, EvalEngine engine) {
      switch (name) {
        case "ExplicitRungeKutta":
        case "Adams":
        case "Extrapolation":
          timeIntegration = name;
          methodNamed = true;
          return true;
        case "FixedStep":
          fixedStep = true;
          methodNamed = true;
          return true;
        case "ExplicitEuler":
          // the Runge-Kutta formulas of order one and two, which take steps of a fixed size
          fixedStep = true;
          differenceOrder = 1;
          methodNamed = true;
          return true;
        case "ExplicitMidpoint":
          fixedStep = true;
          differenceOrder = 2;
          methodNamed = true;
          return true;
        case "StiffnessSwitching":
          // explicit steps until they are bounded by stability, then the stiff integrator; the
          // methods of its "Method" sub-option are read like any other
          stiffnessSwitching = true;
          return true;
        case "LSODA":
          // switches between an explicit and a stiff method by itself
          stiffnessSwitching = true;
          return true;
        case "BDF":
        case "IDA":
        case "ImplicitRungeKutta":
        case "LinearlyImplicitEuler":
        case "LinearlyImplicitMidpoint":
        case "LinearlyImplicitModifiedMidpoint":
          // a stiff method throughout, served by the linearly implicit Rosenbrock integrator
          stiffMethod = true;
          return true;
        case "Shooting":
        case "Chasing":
        case "MethodOfLines":
          // these name how a boundary value problem or the space of a partial differential
          // equation is solved, not how to step
          return true;
        default:
          printUnknownMethod(F.$str(name), ast, engine);
          return false;
      }
    }

    /** Build the integrator the time integration method asks for. */
    AbstractIntegrator createIntegrator(FirstOrderSystem system, EvalEngine engine) {
      if (oneStepMethod != null && !repeatsSteps) {
        double step = startingStepSize;
        if (Double.isNaN(step) && fixedStep) {
          step = maxStep / 100.0;
        }
        return new NDSolveOneStep.Integrator(NDSolveOneStep.create(oneStepMethod, system, engine),
            step, fixedStep, minStep, maxStep, absoluteTolerance, relativeTolerance, engine::checkTimeLimit);
      }
      if (fixedStep && !repeatsSteps) {
        double step = Double.isNaN(startingStepSize) ? maxStep / 100.0 : startingStepSize;
        // the Runge-Kutta formula of the requested order; the classical one of order four is the
        // default, and stands in for the orders which have no formula of their own
        switch (differenceOrder) {
          case 1:
            return new EulerIntegrator(step);
          case 2:
            return new MidpointIntegrator(step);
          case 6:
          case 7:
          case 8:
            return new LutherIntegrator(step);
          default:
            return new ClassicalRungeKuttaIntegrator(step);
        }
      }
      AdaptiveStepsizeIntegrator integrator;
      switch (repeatsSteps ? "ExplicitRungeKutta" : timeIntegration) {
        case "Adams":
          integrator = new AdamsMoultonIntegrator(4, minStep, maxStep, absoluteTolerance,
              relativeTolerance);
          break;
        case "Extrapolation":
          integrator = new GraggBulirschStoerIntegrator(minStep, maxStep, absoluteTolerance,
              relativeTolerance);
          break;
        default:
          integrator = createOneStepIntegrator();
      }
      if (system.constraints != null && system.constraints.isMachine()) {
        // The algebraic functions follow from the other ones, whose errors determine the steps. They
        // are only the start of the search here: a jump of their derivative needs no small steps.
        final double[] absolute = new double[system.dimension()];
        final double[] relative = new double[system.dimension()];
        for (int i = 0; i < absolute.length; i++) {
          final boolean isAlgebraic = system.constraints.contains(i);
          absolute[i] = isAlgebraic ? Math.max(FOLLOWING_TOLERANCE, absoluteTolerance) : absoluteTolerance;
          relative[i] = isAlgebraic ? Math.max(FOLLOWING_TOLERANCE, relativeTolerance) : relativeTolerance;
        }
        integrator.setStepSizeControl(minStep, maxStep, absolute, relative);
      }
      if (!Double.isNaN(startingStepSize)) {
        integrator.setInitialStepSize(Math.min(startingStepSize, maxStep));
      }
      return integrator;
    }

    /** The explicit Runge-Kutta method with an adaptive step size. */
    private AdaptiveStepsizeIntegrator createOneStepIntegrator() {
      if (repeatsSteps) {
        return new RepeatingIntegrator(history, minStep, maxStep, absoluteTolerance,
            relativeTolerance);
      }
      return differenceOrder > 0 && differenceOrder <= 5
          ? new DormandPrince54Integrator(minStep, maxStep, absoluteTolerance, relativeTolerance)
          : new DormandPrince853Integrator(minStep, maxStep, absoluteTolerance, relativeTolerance);
    }

    /**
     * Build the integrator for a stiff system.
     *
     * <p>
     * Without <code>AccuracyGoal</code> and <code>PrecisionGoal</code> its tolerances are no tighter
     * than {@link #STIFF_TOLERANCE}: every step solves linear systems whose condition grows with the
     * stiffness, so that the tighter default of the explicit methods would only be reached with
     * steps much smaller than the solution needs.
     *
     * @param system the system to integrate
     * @param target the time to integrate to, which scales the smallest step
     * @param iterates whether the steps may solve their equations with an iteration, which takes
     *        fewer steps for a very stiff system
     * @param engine the evaluation engine, whose time limit every step checks
     */
    StiffIntegrator createStiffIntegrator(FirstOrderSystem system, double target,
        boolean iterates, EvalEngine engine) {
      double tightest =
          !Double.isNaN(stiffTolerance) ? stiffTolerance : goalsGiven ? 0.0 : STIFF_TOLERANCE;
      double absolute = Math.max(absoluteTolerance, tightest);
      double relative = Math.max(relativeTolerance, tightest);
      double stiffMinStep = STIFF_MIN_STEP * shortRangeFactor
          * Math.max(1.0, Math.max(Math.abs(system.t0), Math.abs(target)));
      final StiffIntegrator.Jacobian jacobian = SymbolicJacobian.create(system, engine);
      final StiffIntegrator integrator = repeatsSteps || !iterates
          ? new RosenbrockIntegrator(stiffMinStep, maxStep, absolute, relative, jacobian,
              engine::checkTimeLimit, repeatsSteps ? history : null)
          : new RadauIntegrator(stiffMinStep, maxStep, absolute, relative, jacobian,
              engine::checkTimeLimit);
      if (system.derivatives != null && system.layout == null) {
        final boolean[] constant = new boolean[system.derivatives.length];
        for (int i = 0; i < constant.length; i++) {
          constant[i] = system.derivatives[i].isZero() && (system.constraints == null
              || !system.constraints.isAlgebraic(system.stateExpressions[i]));
        }
        integrator.setConstant(constant);
      }
      if (!Double.isNaN(startingStepSize)) {
        integrator.setInitialStepSize(Math.min(startingStepSize, maxStep));
      }
      return integrator;
    }

    /** The translated expressions of the events, which each stretch of the solution needs. */
    private final java.util.Map<IExpr, java.util.Optional<MachineExpression>> machineExpressions =
        new java.util.HashMap<>();
    /** The state expressions which they were translated for. */
    private IExpr[] machineVariables = null;

    /** The translation of an expression in the functions of <code>system</code>, or null. */
    MachineExpression machineExpression(IExpr expr, FirstOrderSystem system, EvalEngine engine) {
      if (!java.util.Arrays.equals(machineVariables, system.stateExpressions)) {
        machineExpressions.clear();
        machineVariables = system.stateExpressions;
      }
      return machineExpressions.computeIfAbsent(expr,
          x -> java.util.Optional.ofNullable(system.machineExpression(x, engine))).orElse(null);
    }

    /** The last rules which were asked for, and the state and the time in them. */
    private IAST pointRules = F.NIL;
    private double[] point = null;

    /** The values of the state and the time in the rules for them. */
    double[] point(IAST rules, FirstOrderSystem system) {
      if (rules != pointRules) {
        final java.util.Map<IExpr, IExpr> values = new java.util.HashMap<>();
        rules.forEach(rule -> values.putIfAbsent(rule.first(), rule.second()));
        final int n = system.dimension();
        point = new double[n + 1];
        for (int i = 0; i <= n; i++) {
          final IExpr value = values.get(i < n ? system.stateExpressions[i] : system.timeVar);
          point[i] = value == null ? Double.NaN : value.evalfNaN();
        }
        pointRules = rules;
      }
      return point;
    }

    /**
     * What the detectors of the <code>WhenEvent</code> entries remember of their events, in the
     * order in which the detectors are created. The ones of the next stretch of an integration go on
     * with it: an event at the end of a stretch doesn't happen again at the start of the next one.
     */
    private final java.util.List<WhenEventDetector.Occurrence> occurrences =
        new java.util.ArrayList<>();

    /** The {@link FirstOrderSystem#isSwitching} of the current stretch. */
    private boolean isSwitching = false;

    /** The number of {@link #occurrences} which the detectors created last use. */
    private int usedOccurrences = 0;

    private WhenEventDetector.Occurrence nextOccurrence() {
      if (usedOccurrences == occurrences.size()) {
        occurrences.add(new WhenEventDetector.Occurrence());
      }
      return occurrences.get(usedOccurrences++);
    }

    /**
     * One detector per <code>"Event"</code> expression, and the detectors of the
     * <code>WhenEvent</code> entries. They remember the events they acted on, so an integration
     * which is restarted keeps adding the same ones.
     *
     * @param forward <code>true</code> if the integration runs towards larger times
     */
    java.util.List<ODEEventDetector> eventDetectors(FirstOrderSystem system, boolean forward,
        EvalEngine engine) {
      java.util.List<ODEEventDetector> result = new java.util.ArrayList<ODEEventDetector>();
      final java.util.List<WhenEventDetector> whenEventDetectors =
          new java.util.ArrayList<WhenEventDetector>();
      usedOccurrences = 0;
      system.isSwitching = isSwitching;
      for (IAST whenEvent : whenEvents) {
        // the condition is evaluated, which expands a form like Or @@ (x(t) > # &) /@ {1, 2};
        // the action stays held until an event
        IExpr condition = evaluateCondition(whenEvent.arg1(), system, engine);
        final int first = whenEventDetectors.size();
        WhenEventDetector.collect(condition, F.NIL, whenEvent.arg2(), system, engine, forward,
            this, whenEventDetectors);
        for (int i = first; i < whenEventDetectors.size(); i++) {
          whenEventDetectors.get(i).setAlternative(whenEvent);
        }
      }
      for (WhenEventDetector detector : whenEventDetectors) {
        detector.fAll = whenEventDetectors;
      }
      WhenEventDetector.completeLoops(whenEventDetectors);
      result.addAll(whenEventDetectors);
      for (int i = 0; i < events.length; i++) {
        IExpr event = events[i];
        IExpr logical = F.NIL;
        if (event.isAST() && !event.isFree(x -> x.equals(system.timeVar)
            || (x.isSymbol() && java.util.Arrays.asList(system.functions).contains(x)), true)
            && !WhenEventDetector.isRealValued(event, system)) {
          // a logical event, x(t) > 2 || x(t) < -1, happens wherever its truth value changes: a
          // function which is positive exactly where it holds changes its sign there; an equation
          // x(t) == 3 is the difference of its sides
          IExpr function = event.isEqual() && event.argSize() == 2
              ? WhenEventDetector.equationFunction(event.first(), event.second(), system.timeVar)
              : WhenEventDetector.inequalityFunction(event);
          logical = event.isEqual() ? F.NIL : event;
          event = function.isPresent() ? function : F.If(event, F.C1, F.CN1);
        }
        ODEEventDetector detector = new EventLocator(system, engine, event, logical,
            eventCondition, eventAction, this);
        if (direction != 0) {
          detector = new EventSlopeFilter<>(detector, direction > 0 //
              ? FilterType.TRIGGER_ONLY_INCREASING_EVENTS
              : FilterType.TRIGGER_ONLY_DECREASING_EVENTS);
        }
        result.add(detector);
      }
      return result;
    }

    /**
     * Evaluate an event condition with its unknown function values <code>x(t)</code> held as
     * symbols: <code>First(x(t))</code> of a vector valued <code>x</code> is the first component
     * at the event, not the argument <code>t</code>.
     */
    private static IExpr evaluateCondition(IExpr condition, FirstOrderSystem system,
        EvalEngine engine) {
      java.util.Map<IExpr, IExpr> held = new java.util.HashMap<IExpr, IExpr>();
      IExpr replaced = F.subst(condition, e -> {
        if (e.isAST1() && e.first().equals(system.timeVar)) {
          IExpr head = e.head();
          IExpr function = head.isAST() && head.head().isAST(S.Derivative) ? head.first() : head;
          for (ISymbol f : system.functions) {
            if (f.equals(function)) {
              return held.computeIfAbsent(e, k -> F.Dummy("event"));
            }
          }
        }
        return F.NIL;
      });
      if (held.isEmpty()) {
        return engine.evaluate(condition);
      }
      IExpr evaluated = engine.evalQuiet(replaced);
      if (system.layout == null) {
        // every function is a number in the state: a one element vector y(0) == {1.0} has been
        // reduced to its element, which First(y(t)) or y(t)[[1]] then means
        evaluated = F.subst(evaluated, e -> (e.isAST(S.First, 2) || e.isAST(S.Last, 2)
            || (e.isAST(S.Part, 3) && (e.second().isOne() || e.second().isMinusOne())))
            && held.containsValue(e.first()) ? e.first() : F.NIL);
        evaluated = engine.evalQuiet(evaluated);
      }
      java.util.Map<IExpr, IExpr> back = new java.util.HashMap<IExpr, IExpr>();
      held.forEach((call, symbol) -> back.put(symbol, call));
      return F.subst(evaluated, back);
    }

    /**
     * The size of the times near <code>t</code>, which the tolerances of the events are relative to:
     * at least 1, or the length of a shorter range.
     */
    double timeSize(double t) {
      return Math.max(shortRangeFactor, Math.abs(t));
    }

    BracketedUnivariateSolver<UnivariateFunction> createSolver() {
      if ("LinearInterpolation".equals(eventLocationMethod)) {
        return new RegulaFalsiSolver(0, EVENT_THRESHOLD * shortRangeFactor, 0);
      }
      return new EventSolver(EVENT_THRESHOLD * shortRangeFactor);
    }
  }

  /**
   * Finds the zero of an event function. The interpolation converges slowly where the function jumps
   * over its zero, as a condition does which depends on several others: then bisection goes on.
   */
  private static final class EventSolver extends BracketingNthOrderBrentSolver {
    /** The evaluations left for the bisection. */
    private static final int BISECTIONS = 50;

    /** The accuracy of the time. */
    private final double fThreshold;

    EventSolver(double threshold) {
      super(0, threshold, 0, 5);
      fThreshold = threshold;
    }

    /**
     * The smallest absolute value of the function which the solver sees: it finds the changes of the
     * sign by products of two values, and the product of smaller ones is zero.
     */
    private static final double SMALLEST_VALUE = 1.0e-150;

    private static double withoutUnderflow(double value) {
      return value != 0.0 && Math.abs(value) < SMALLEST_VALUE
          ? Math.copySign(SMALLEST_VALUE, value)
          : value;
    }

    @Override
    public Interval solveInterval(int maxEval, UnivariateFunction function, double min, double max,
        double startValue) {
      final UnivariateFunction f = x -> withoutUnderflow(function.value(x));
      if (maxEval <= BISECTIONS) {
        return super.solveInterval(maxEval, f, min, max, startValue);
      }
      final double[] a = {min, f.value(min)};
      final double[] b = {max, f.value(max)};
      if (a[1] * b[1] > 0.0) {
        // one of the values is a rounding error, whose sign isn't the one which the integrator saw:
        // the function doesn't cross zero in this interval
        return new Interval(min, a[1], max, b[1]);
      }
      if (!(a[1] * b[1] < 0.0)) {
        return super.solveInterval(maxEval, f, min, max, startValue);
      }
      try {
        return super.solveInterval(maxEval - BISECTIONS, x -> {
          final double value = x == min ? a[1] : x == max ? b[1] : f.value(x);
          if (x > a[0] && x < b[0]) {
            final double[] side = value > 0.0 == a[1] > 0.0 ? a : b;
            side[0] = x;
            side[1] = value;
          }
          return value;
        }, min, max, startValue);
      } catch (MathIllegalStateException mise) {
        if (mise.getSpecifier() != LocalizedCoreFormats.MAX_COUNT_EXCEEDED) {
          throw mise;
        }
      }
      for (int i = 0; i < BISECTIONS && b[0] - a[0] > fThreshold; i++) {
        final double middle = 0.5 * (a[0] + b[0]);
        if (middle <= a[0] || middle >= b[0]) {
          break;
        }
        final double value = f.value(middle);
        final double[] side = value > 0.0 == a[1] > 0.0 ? a : b;
        side[0] = middle;
        side[1] = value;
      }
      return new Interval(a[0], a[1], b[0], b[1]);
    }
  }

  /**
   * Locates the points where an <code>"Event"</code> expression crosses zero and runs the
   * <code>"EventAction"</code> there.
   */
  private static final class EventLocator implements ODEEventDetector {
    private final FirstOrderSystem fSystem;
    private final EvalEngine fEngine;
    private final IExpr fEvent;
    /** The inequality or other logical event the function is made of, or {@link F#NIL}. */
    private final IExpr fLogical;
    private final IExpr fCondition;
    private final IExpr fAction;
    private final BracketedUnivariateSolver<UnivariateFunction> fSolver;
    private final MethodSettings fSettings;

    /**
     * The values of the event function closer to zero than this count as zero where the
     * integration starts: relative to the size of the initial state, the precision a value
     * computed from it has.
     */
    private final double fZeroThreshold;

    /**
     * The smallest distance from the start at which the event function was seen away from zero.
     * An event closer to the start than that is the function leaving the zero it started at,
     * rather than reaching one, and does not count.
     */
    private double fAwayFromZero = Double.POSITIVE_INFINITY;

    /** Closer to the start, a function which is zero may only have rounding errors. */
    private static final double START_DISTANCE = 1.0e-6;

    EventLocator(FirstOrderSystem system, EvalEngine engine, IExpr event, IExpr logical,
        IExpr condition, IExpr action, MethodSettings settings) {
      this.fSystem = system;
      this.fEngine = engine;
      this.fEvent = event;
      this.fLogical = logical;
      this.fCondition = condition;
      this.fAction = action;
      this.fSolver = settings.createSolver();
      this.fSettings = settings;
      double scale = 1.0;
      for (double value : system.initialState) {
        scale = Math.max(scale, Math.abs(value));
      }
      this.fZeroThreshold = START_ZERO_TOLERANCE * scale;
    }

    @Override
    public double g(ODEStateAndDerivative state) {
      final double value = value(state);
      final double distance = Math.abs(state.getTime() - fSystem.t0);
      if (Math.abs(value) > fZeroThreshold) {
        fAwayFromZero = Math.min(fAwayFromZero, distance);
      }
      if (value != 0.0) {
        return value;
      }
      final double h =
          WhenEventDetector.SAME_CROSSING * fSettings.timeSize(state.getTime());
      if (value(WhenEventDetector.shifted(state, -h)) != 0.0
          && value(WhenEventDetector.shifted(state, h)) != 0.0) {
        return value;
      }
      // the integrator goes past a zero in tiny steps, so a function which stays there needs a sign
      if (fLogical.isNIL()) {
        return -WhenEventDetector.NEARLY_ZERO;
      }
      if (distance > START_DISTANCE * fSettings.shortRangeFactor) {
        // the truth value is known, so the event is where it changes
        fAwayFromZero = Math.min(fAwayFromZero, distance);
      }
      return substituted(fLogical, state).isTrue() ? WhenEventDetector.NEARLY_ZERO
          : -WhenEventDetector.NEARLY_ZERO;
    }

    private double value(ODEStateAndDerivative state) {
      return substituted(fEvent, state).evalfNaN();
    }

    @Override
    public AdaptableInterval getMaxCheckInterval() {
      return AdaptableInterval.of(fSettings.eventCheckInterval);
    }

    @Override
    public int getMaxIterationCount() {
      return fSettings.eventMaxIterations;
    }

    @Override
    public BracketedUnivariateSolver<UnivariateFunction> getSolver() {
      return fSolver;
    }

    @Override
    public ODEEventHandler getHandler() {
      return (state, detector, increasing) -> {
        if (!(fAwayFromZero < Math.abs(state.getTime() - fSystem.t0))) {
          // the function started at zero and has not moved away from it yet
          return Action.CONTINUE;
        }
        if (fCondition.isPresent() && !substituted(fCondition, state).isTrue()) {
          return Action.CONTINUE;
        }
        try {
          // the action is held, so that t and the dependent functions in it are the numbers of the
          // event rather than whatever they happened to be when NDSolve was called
          fEngine.evaluate(substituted(fAction, state));
        } catch (ThrowException tex) {
          if (F.$str(STOP_INTEGRATION).equals(tex.getTag())) {
            return Action.STOP;
          }
          throw tex;
        }
        return Action.CONTINUE;
      };
    }

    /** Evaluate an expression with the numbers of this event substituted into it. */
    private IExpr substituted(IExpr expr, ODEStateAndDerivative state) {
      return fEngine
          .evaluate(F.subst(expr, fSystem.substitutions(state.getTime(), state.getPrimaryState())));
    }
  }

  /** Repeats a step which is longer than a delay with the values which it led to. */
  private static final class RepeatingIntegrator extends DormandPrince853Integrator {
    /** An error for which the next step is as short as it may be. */
    private static final double FAILED = 1.0e6;
    /** The number of the stage at the end of the step. */
    private static final int END_STAGE = 12;
    /** An error for which the next step isn't longer. */
    private static final double NOT_LONGER = 0.5;

    private final DelayHistory fHistory;

    RepeatingIntegrator(DelayHistory history, double minStep, double maxStep,
        double absoluteTolerance, double relativeTolerance) {
      super(minStep, maxStep, absoluteTolerance, relativeTolerance);
      fHistory = history;
    }

    /** The integrator calls this with the finished stages, and then goes on with their values. */
    @Override
    protected double estimateError(double[][] yDotK, double[] y0, double[] y1, double h) {
      final ODEStateAndDerivative start = getStepStart();
      while (true) {
        final double error = super.estimateError(yDotK, y0, y1, h);
        if (!(error < 1.0)) {
          return error;
        }
        final ODEStateAndDerivative end = getEquations().getMapper()
            .mapStateAndDerivative(start.getTime() + h, y1, yDotK[END_STAGE]);
        switch (fHistory.tryStep(createInterpolator(h > 0.0, yDotK, start, end,
            getEquations().getMapper()))) {
          case SETTLED:
            return fHistory.isSlow() ? Math.max(error, NOT_LONGER) : error;
          case FAILED:
            return FAILED;
          default:
            ExplicitRungeKuttaIntegrator.applyInternalButcherWeights(getEquations(),
                start.getTime(), y0, h, getA(), getC(), yDotK);
            System.arraycopy(
                ExplicitRungeKuttaIntegrator.applyExternalButcherWeights(y0, yDotK, h, getB()), 0,
                y1, 0, y1.length);
            incrementEvaluations(yDotK.length - 1);
        }
      }
    }
  }

  /**
   * Finds the time at which a delayed value passes a jump of its function. The other events see the
   * new value then.
   */
  private static final class DelayedJumpDetector implements ODEEventDetector {
    private final DelayHistory.Use fUse;
    private final FirstOrderSystem fSystem;
    private final MethodSettings fSettings;
    /** The events of the equations. */
    private final java.util.List<ODEEventDetector> fEvents;
    /** The detectors of all delayed values. */
    private final java.util.List<DelayedJumpDetector> fJumps;
    private final EvalEngine fEngine;
    /** The time at which the function is read, <code>null</code> if it isn't translated. */
    private final MachineExpression fTime;
    /** Whether the integrator sees the function with the opposite sign, after every other jump. */
    private boolean fIsNegated = false;
    private double[] fNewState = null;
    /** The time at which a jump is due which another event at the same time went past, or NaN. */
    private double fDue = Double.NaN;

    DelayedJumpDetector(DelayHistory.Use use, FirstOrderSystem system, MethodSettings settings,
        java.util.List<ODEEventDetector> events, java.util.List<DelayedJumpDetector> jumps,
        EvalEngine engine) {
      fJumps = jumps;
      fUse = use;
      fSystem = system;
      fSettings = settings;
      fEvents = events;
      fEngine = engine;
      fTime = system.machineExpression(use.time, engine);
    }

    private double time(ODEStateAndDerivative state) {
      if (fSystem.constraints != null
          && !fUse.time.isFree(x -> fSystem.constraints.isAlgebraic(x), false)) {
        state = fSystem.constraints.project(state);
      }
      final double[] point =
          java.util.Arrays.copyOf(state.getPrimaryState(), fSystem.dimension() + 1);
      point[fSystem.dimension()] = state.getTime();
      final double time = fTime != null ? fTime.value(point) : Double.NaN;
      return Double.isNaN(time)
          ? fEngine.evalN(F.subst(fUse.time,
              fSystem.substitutions(state.getTime(), state.getPrimaryState()))).evalfNaN()
          : time;
    }

    @Override
    public double g(ODEStateAndDerivative state) {
      final double value = Double.isNaN(fDue) ? value(state) : state.getTime() - fDue;
      return fIsNegated ? -value : value;
    }

    private double value(ODEStateAndDerivative state) {
      final double next = fUse.nextJump();
      if (Double.isInfinite(next) && fUse.isConstant()) {
        return -1.0;
      }
      return Double.isInfinite(next) ? -1.0 : time(state) - next;
    }

    /**
     * Whether a value is read before its time. This may also happen in the part of a step after an
     * event, which is thrown away.
     */
    boolean isNegative(ODEStateAndDerivative state) {
      final double t = state.getTime();
      return !fUse.isConstant()
          && time(state) - t > WhenEventDetector.SAME_CROSSING * fSettings.timeSize(t);
    }

    /** The first of these detectors also notices the jumps of the solution. */
    @Override
    public void reset(ODEStateAndDerivative newState, double finalTime) {
      if (fUse == fSettings.history.uses().get(0)) {
        fSettings.history.restart(newState);
      }
      noticeDue(newState);
    }

    @Override
    public void init(ODEStateAndDerivative initialState, double finalTime) {
      ODEEventDetector.super.init(initialState, finalTime);
      // a delay of 0 at the start, as in y(t/2)
      noticeDue(initialState);
    }

    private void noticeDue(ODEStateAndDerivative newState) {
      if (value(newState) < 0.0) {
        // another detector may have passed the jump
        fDue = Double.NaN;
      } else if (Double.isNaN(fDue)) {
        final double t = newState.getTime();
        fDue = t + WhenEventDetector.SAME_CROSSING * fSettings.timeSize(t);
      }
    }

    @Override
    public AdaptableInterval getMaxCheckInterval() {
      return (state, isForward) -> fSettings.eventCheckInterval;
    }

    @Override
    public int getMaxIterationCount() {
      return fSettings.eventMaxIterations;
    }

    @Override
    public BracketedUnivariateSolver<UnivariateFunction> getSolver() {
      return fSettings.createSolver();
    }

    @Override
    public ODEEventHandler getHandler() {
      return new ODEEventHandler() {
        @Override
        public Action eventOccurred(ODEStateAndDerivative state, ODEEventDetector detector,
            boolean increasing) {
          if (increasing == fIsNegated) {
            return Action.CONTINUE;
          }
          final double t = state.getTime();
          final ODEStateAndDerivative before =
              fSystem.constraints != null ? fSystem.constraints.project(state) : state;
          fDue = Double.NaN;
          fUse.pass();
          for (DelayedJumpDetector jump : fJumps) {
            // several values may pass their jumps at the same time
            final double time =
                jump.time(before) + WhenEventDetector.SAME_CROSSING * fSettings.timeSize(t);
            while (jump.fUse.nextJump() <= time) {
              jump.fUse.pass();
            }
          }
          if (fSystem.constraints != null) {
            fSystem.constraints.forgetProjection();
          }
          // the function begins with its old sign again
          fIsNegated = !fIsNegated;
          double[] newState = before.getPrimaryState().clone();
          if (fSystem.constraints != null) {
            fSystem.constraints.solve(t, newState);
          }
          // an event at the same time wouldn't be found after the jump
          fNewState = WhenEventDetector.afterStart(fEvents, t,
              WhenEventDetector.SAME_CROSSING * fSettings.timeSize(t), before.getPrimaryState(),
              newState, fSystem, fSettings, fEngine);
          return fSettings.stateAtStop != null ? Action.STOP : Action.RESET_STATE;
        }

        @Override
        public ODEState resetState(ODEEventDetector detector, ODEStateAndDerivative oldState) {
          return new ODEState(oldState.getTime(), fNewState);
        }
      };
    }
  }

  /**
   * One detector of a <code>WhenEvent(cond, action)</code> entry of the equations.
   *
   * <p>
   * The condition is turned into a function which crosses zero where the event is:
   * <code>f - g</code> for an equation <code>f == g</code>, which triggers in either direction, and
   * for an inequality <code>f &gt; g</code> the same difference, which triggers only when it
   * becomes positive, that is when the inequality becomes true. An equation has a second detector,
   * which triggers where the difference becomes zero and stays there. <code>Or</code> and
   * <code>And</code> of inequalities are the maximum and the minimum of the differences. An
   * <code>Or</code> of anything else is one detector per alternative, an <code>And</code> with
   * equations one detector per equation which acts only if the rest of the condition holds there.
   *
   * <p>
   * The action may be the string <code>"StopIntegration"</code>, <code>"RemoveEvent"</code>, rules
   * <code>y'(t) -&gt; -0.9*y'(t)</code> which restart the integration from the event with a new
   * state, or any other expression - <code>Sow(t)</code>, <code>tm = t</code> - which is evaluated
   * with the time and the state at the event substituted. <code>CompoundExpression</code> and lists
   * combine them.
   */
  private static final class WhenEventDetector implements ODEEventDetector {
    /**
     * Two events of one detector closer than this, relative to the time, are one: after a reset
     * the state starts on the far side of the zero it was found at, and the function can cross
     * back over it at once.
     */
    private static final double SAME_EVENT = 1.0e-10;

    /**
     * The time, relative to the size of the time, before and after an event in which another
     * function changes its sign at the same event.
     */
    private static final double SAME_CROSSING = 1.0e-9;

    /** The largest relative change of the state just after a jump. */
    private static final double MAX_SHIFT = 1.0e-6;

    /** The right hand sides after a jump, <code>null</code> until they are needed. */
    private FirstODE fOde = null;

    /**
     * The time, relative to its size, in which more than {@link #MAX_CHATTER} zeros of one function
     * are the rounding errors of a function which stays at zero.
     */
    private static final double CHATTER_TIME = 1.0e-6;

    private static final int MAX_CHATTER = 10_000;

    /**
     * The most values which are zero at the start of an integration, before the function counts as
     * constant there.
     */
    private static final int MAX_ZEROS = 1000;

    /**
     * The value which stands for a zero with a sign. The root search compares signs by a product, so
     * its square may not underflow.
     */
    private static final double NEARLY_ZERO = 1.0e-100;

    /** The most rounds of events which set off each other at one point of time. */
    private static final int MAX_EVENT_ROUNDS = 1000;

    private final FirstOrderSystem fSystem;
    private final EvalEngine fEngine;
    /** The function whose zero is the event. */
    private final IExpr fFunction;
    /** That function in machine number operations, or <code>null</code>. */
    private final MachineExpression fMachine;
    /** <code>true</code> if the event is only the zero where the function becomes positive. */
    private final boolean fBecomesTrue;
    /**
     * <code>true</code> if the event is a zero of the function. The detector which finds the zeros
     * where the function stays has {@link #fBecomesTrue}, too.
     */
    private final boolean fIsEquation;
    /** The condition the function is made of. */
    private final IExpr fCondition;
    /** The condition and {@link #fGuard} with the right hand sides of the derivatives. */
    private final IExpr fExplicitCondition;
    private final IExpr fExplicitGuard;
    /**
     * <code>true</code> if the condition depends on discrete variables only: then there is no zero
     * to look for, it changes only at other events.
     */
    private final boolean fIsDiscrete;
    /** Whether the function depends on algebraic functions. */
    private final boolean fIsAlgebraic;
    /** The condition as 0 or 1, translated, or <code>null</code>. */
    private final MachineExpression fMachineCondition;
    /** The part of the condition which has to hold at the event, or {@link F#NIL}. */
    private final IExpr fGuard;
    private final IExpr fAction;
    private final boolean fForward;
    private final MethodSettings fSettings;
    private final BracketedUnivariateSolver<UnivariateFunction> fSolver;

    /** What the two detectors of an equation have in common. */
    private static final class Occurrence {
      /** The time of the last event the detector acted on. */
      double fTime = Double.NaN;
      /** Set by the action <code>"RemoveEvent"</code>. */
      boolean fRemoved = false;
      /** The time of the last event which ran the action together with its own one. */
      double fTimeOfOther = Double.NaN;
      /** Whether the function stays at the zero which it reached last. */
      boolean fIsZero = false;
    }

    private final Occurrence fLast;
    /** The longest time between two looks at the function. */
    private final double fCheckInterval;
    /**
     * The functions whose signs decide the comparisons in a condition of several ones, otherwise
     * empty. The condition may hold for less than {@link #fCheckInterval} between the zeros of two
     * of them.
     */
    private final java.util.List<MachineExpression> fParts;
    /**
     * Those of these functions which are linear in the time between two events, such as
     * <code>t - t0(t) - 0.1</code> with a discrete <code>t0</code>: their next zero is known, however
     * short the time until another one is.
     */
    private final java.util.List<MachineExpression> fTimedParts;

    /** The number of looks at the function instead of one, if a part changes its sign. */
    private static final int CLOSER_LOOKS = 16;
    /** The start of the time in which the zeros are counted, and their number since then. */
    private double fChatterStart = Double.NaN;
    private int fChatter = 0;
    /** The number of the values of the function at the start of the integration which were zero. */
    private int fZeros = 0;
    /** Whether the function has left the zero at the start of the integration. */
    private boolean fIsStarted = false;
    /** The state the integration restarts from after a reset. */
    private double[] fResetState = null;
    /**
     * Whether the integrator takes the function for positive, and whether it knows a sign at all. It
     * looks at the sign only where it starts, and after an event of this detector.
     */
    private boolean fIsPositive = false;
    private boolean fIsSignKnown = false;
    /** Whether the integrator sees the function with the opposite sign. */
    private boolean fIsNegated = false;
    /**
     * The value which the function of a late event has to pass, although its condition holds. The
     * events at one time may end with a state which contradicts the condition by a rounding error:
     * then the event has to happen as soon as the contradiction grows.
     */
    private double fLevel = 0.0;
    /**
     * The time until which the condition of a late event counts as false although it holds, or
     * <code>NaN</code>. A zero just after the start or after an event would count as the event
     * there. No {@link #fLevel} helps if the condition holds clearly so soon: a function like
     * <code>Min(1/2-off(t), s(t))</code> never gets larger than <code>1/2</code>.
     */
    private double fQuietUntil = Double.NaN;
    /** The length of that time. */
    private double fQuietTime = 0.0;
    /** The end of the last such time, or <code>NaN</code>. */
    private double fQuietEnd = Double.NaN;
    /**
     * The largest absolute value of the terms in the comparisons of a late event until now, but at
     * most 1: a rounding error of a small quantity is small, too.
     */
    private double fScale = 0.0;
    /** The terms for {@link #fScale}, translated; empty if that isn't possible for all of them. */
    private java.util.List<MachineExpression> fTerms = java.util.Collections.emptyList();
    /** The smallest value of {@link #fLevel} which isn't 0, relative to {@link #fScale}. */
    private static final double SMALLEST_LEVEL = 1.0e-6;
    /** A function with a larger value than this doesn't differ from zero by rounding errors. */
    private static final double LARGEST_LEVEL = 1.0e-3;
    /** All detectors of the equations. */
    private java.util.List<WhenEventDetector> fAll = java.util.Collections.singletonList(this);
    /** The alternative events this one belongs to, or {@link F#NIL}. */
    private IExpr fAlternatives = F.NIL;
    /** Whether the other events which a jump of the state sets off come before this one. */
    private boolean fIsLate = false;
    /**
     * Whether this is a late event whose condition depends on algebraic functions or on rates,
     * directly or through the variables of other such events.
     */
    private boolean fIsInLoop = false;
    /** The last round of events at one point of time in which the action was run. */
    private int fRound = -1;
    /** The position among the alternative events, the first one of which wins. */
    private int fRank = 0;
    /** The symbols in the action which stand for values before the events, or {@link F#NIL}. */
    private IExpr fBefore = F.NIL;

    /** The states which get their new values after all events at the same time, or {@link F#NIL}. */
    private IExpr fResets = F.NIL;

    /** The condition with symbols for values before the events, or {@link F#NIL}. */
    private IExpr fMarkedCondition = F.NIL;

    /** The rules for these symbols. */
    private IExpr fMarks = F.NIL;

    /** Whether the condition or the action contains a derivative. */
    private final boolean fUsesRates;

    /** The translated new values in the action, by the expressions themselves. */
    private final java.util.Map<IExpr, MachineExpression> fMachineValues =
        new java.util.IdentityHashMap<>();

    private WhenEventDetector(FirstOrderSystem system, EvalEngine engine, IExpr condition,
        IExpr function, boolean becomesTrue, boolean isEquation, Occurrence last, IExpr guard,
        IExpr action, boolean forward, MethodSettings settings) {
      this.fSystem = system;
      this.fEngine = engine;
      this.fCondition = condition;
      this.fExplicitCondition = system.withExplicitRates(condition);
      this.fExplicitGuard = guard.isPresent() ? system.withExplicitRates(guard) : guard;
      this.fIsDiscrete = system.isDiscrete(condition);
      this.fFunction = system.withExplicitRates(function);
      this.fIsAlgebraic = system.constraints != null
          && !fFunction.isFree(x -> system.constraints.isAlgebraic(x), false);
      this.fBecomesTrue = becomesTrue;
      this.fIsEquation = isEquation;
      this.fLast = last;
      this.fGuard = guard;
      this.fAction = action;
      this.fForward = forward;
      this.fSettings = settings;
      this.fSolver = settings.createSolver();
      this.fMachine =
          system.layout == null ? settings.machineExpression(fFunction, system, engine) : null;
      this.fMachineCondition = system.layout == null
          ? settings.machineExpression(F.If(explicitCondition(), F.C1, F.C0), system, engine)
          : null;
      this.fUsesRates =
          !F.List(condition, guard.orElse(F.C0), action).isFree(S.Derivative, true);
      if (system.layout == null) {
        translate(action);
      }
      // a discrete function only changes in the events, which look at it themselves
      double interval = fIsDiscrete ? Double.POSITIVE_INFINITY : settings.eventCheckInterval;
      if (condition.isEqual() && condition.first().isAST(S.Mod, 3)
          && condition.first().first().equals(system.timeVar)) {
        // two zeros between two looks would cancel each other
        final double period = engine.evalN(condition.first().second()).evalfNaN();
        if (period > 0.0) {
          interval = Math.min(interval, 0.5 * period);
        }
      }
      this.fCheckInterval = interval;
      final java.util.Set<IExpr> comparisons = !isEquation && !fIsDiscrete && system.layout == null
          ? comparisons(condition)
          : java.util.Collections.emptySet();
      final boolean isSingle = comparisons.size() < 2;
      this.fParts = isSingle ? java.util.Collections.emptyList()
          : machineExpressions(comparisons.stream());
      this.fTimedParts = isSingle ? java.util.Collections.emptyList()
          : machineExpressions(comparisons.stream().filter(this::isLinearInTime));
    }

    /** Translate the new values which the rules in an action give to the state. */
    private void translate(IExpr action) {
      if (action.isList() || action.isAST(S.CompoundExpression)) {
        ((IAST) action).forEach(part -> translate(part));
      } else if (action.isRuleAST()) {
        final IExpr value = action.second();
        if (value.isList()) {
          ((IAST) value).forEach(part -> translate(F.Rule(action.first(), part)));
        } else {
          final MachineExpression machine = fSettings.machineExpression(value, fSystem, fEngine);
          if (machine != null) {
            fMachineValues.put(value, machine);
          }
        }
      }
    }

    /** The new value of a component of the state. */
    private IExpr newValue(IExpr expr, IAST rules) {
      final MachineExpression machine = fMachineValues.get(expr);
      if (machine != null) {
        final double value = machine.value(fSettings.point(rules, fSystem));
        if (Double.isFinite(value)) {
          return F.num(value);
        }
      }
      return fEngine.evalN(F.subst(expr, rules));
    }

    private java.util.List<MachineExpression> machineExpressions(
        java.util.stream.Stream<IExpr> expressions) {
      return expressions.map(x -> fSettings.machineExpression(x, fSystem, fEngine))
          .filter(java.util.Objects::nonNull).toList();
    }

    /** Whether a function only depends on the time and on discrete variables, linear in the time. */
    private boolean isLinearInTime(IExpr expr) {
      final ISymbol time = F.Dummy("time");
      final IExpr marked = F.subst(expr,
          x -> x.equals(fSystem.timeVar) ? time : fSystem.isDiscrete(x) ? F.C1 : F.NIL);
      return fEngine.evaluate(marked).isPolynomialOfMaxDegree(time, 1);
    }

    /** The differences of the sides of the comparisons which depend on continuous functions. */
    private java.util.Set<IExpr> comparisons(IExpr condition) {
      final java.util.Set<IExpr> comparisons = new java.util.LinkedHashSet<IExpr>();
      condition.has(x -> {
        if (x.isAST2() && (x.isAST(S.Greater) || x.isAST(S.GreaterEqual) || x.isAST(S.Less)
            || x.isAST(S.LessEqual)) && !fSystem.isDiscrete(x)) {
          comparisons.add(F.Subtract(x.first(), x.second()));
        }
        return false;
      }, false);
      return comparisons;
    }

    /** The longest time to the next look at the function after a state. */
    private double checkInterval(ODEStateAndDerivative state) {
      updateScale(state);
      if (fParts.isEmpty()) {
        return fCheckInterval;
      }
      final double[] now = point(state);
      final double[] next = point(shifted(state, fForward ? fCheckInterval : -fCheckInterval));
      final double step = 4.0 * SAME_CROSSING * fSettings.timeSize(state.getTime());
      double first = Double.POSITIVE_INFINITY;
      for (MachineExpression part : fTimedParts) {
        final double before = part.value(now);
        final double after = part.value(next);
        if (before * after < 0.0) {
          // an event may be located just before the zero, which is ahead again then
          first = Math.min(first, fCheckInterval * before / (before - after) + step);
        }
      }
      if (first < fCheckInterval / CLOSER_LOOKS) {
        return first;
      }
      for (MachineExpression part : fParts) {
        final double before = part.value(now);
        final double after = part.value(next);
        // the sides of a comparison which stay equal don't change their order
        if (before * after <= 0.0 && before != after) {
          return fCheckInterval / CLOSER_LOOKS;
        }
      }
      return fCheckInterval;
    }

    /** The values of the state, and the time. */
    private double[] point(ODEStateAndDerivative state) {
      final double[] point =
          java.util.Arrays.copyOf(state.getPrimaryState(), fSystem.dimension() + 1);
      point[fSystem.dimension()] = state.getTime();
      return point;
    }

    /**
     * Create the detectors of the condition <code>condition</code>.
     *
     * @param guard what else has to hold at the event, or {@link F#NIL}
     * @param detectors receives the detectors
     */
    static void collect(IExpr condition, IExpr guard, IExpr action, FirstOrderSystem system,
        EvalEngine engine, boolean forward, MethodSettings settings,
        java.util.List<WhenEventDetector> detectors) {
      if (condition.isEqual() && condition.argSize() == 2) {
        addEquation(condition,
            equationFunction(condition.first(), condition.second(), system.timeVar), guard, action,
            system, engine, forward, settings, detectors);
        return;
      }
      IExpr function = inequalityFunction(condition);
      if (function.isPresent()) {
        detectors.add(new WhenEventDetector(system, engine, condition, function, true, false,
            settings.nextOccurrence(), guard, action, forward, settings));
        return;
      }
      if (condition.isOr() || condition.isList()) {
        for (IExpr alternative : (IAST) condition) {
          collect(alternative, guard, action, system, engine, forward, settings, detectors);
        }
        return;
      }
      if (condition.isAnd() && ((IAST) condition).exists(IExpr::isEqual)) {
        IAST and = (IAST) condition;
        for (int i = 1; i < and.size(); i++) {
          if (and.get(i).isEqual()) {
            IAST rest = and.removeAtCopy(i);
            IExpr restGuard = guard.isPresent() ? F.And(guard, rest) : rest;
            collect(and.get(i), restGuard, action, system, engine, forward, settings, detectors);
          }
        }
        return;
      }
      if (isRealValued(condition, system)) {
        // a real valued expression: the event is where it changes its sign, in either direction
        addEquation(condition, condition, guard, action, system, engine, forward, settings,
            detectors);
        return;
      }
      // any other condition: the event is where its truth value turns from false to true
      detectors.add(new WhenEventDetector(system, engine, condition,
          F.If(condition, F.C1, F.CN1), true, false, settings.nextOccurrence(), guard, action,
          forward, settings));
    }

    /** Add the detectors of the zeros which a function crosses, and of the ones where it stays. */
    private static void addEquation(IExpr condition, IExpr function, IExpr guard, IExpr action,
        FirstOrderSystem system, EvalEngine engine, boolean forward, MethodSettings settings,
        java.util.List<WhenEventDetector> detectors) {
      final Occurrence last = settings.nextOccurrence();
      detectors.add(new WhenEventDetector(system, engine, condition, function, false, true, last,
          guard, action, forward, settings));
      detectors.add(new WhenEventDetector(system, engine, condition, function, true, true, last,
          guard, action, forward, settings));
    }

    /**
     * Whether the event <code>condition</code> is an expression of the time or the unknown
     * functions with a real value, like <code>x(t)+1/2</code>, and no condition with a truth value.
     */
    private static boolean isRealValued(IExpr condition, FirstOrderSystem system) {
      if (!condition.isAST() || condition.isBooleanFunction() || condition.isBooleanFormula()
          || condition.isComparatorFunction() || condition.isAST(S.Inequality)
          || condition.isAST(S.Element) || condition.isAST(S.NotElement)
          || condition.isAST(S.SameQ) || condition.isAST(S.UnsameQ)
          || condition.head().isPredicateFunctionSymbol() || condition.isList()) {
        return false;
      }
      return !condition.isFree(x -> x.equals(system.timeVar) || (x.isSymbol()
          && java.util.Arrays.asList(system.functions).contains(x)), true);
    }

    /**
     * The function with a zero of changing sign where <code>lhs == rhs</code>. The sawtooth
     * <code>Mod(t, p)</code> jumps over its zero, so <code>Mod(t, p) == c</code> is the sine of the
     * same period.
     */
    private static IExpr equationFunction(IExpr lhs, IExpr rhs, ISymbol timeVar) {
      if (lhs.isAST(S.Mod, 3) && lhs.first().equals(timeVar) && lhs.second().isPositive()
          && rhs.isReal()) {
        if (rhs.isNegative() || S.Greater.ofQ(rhs, lhs.second())) {
          // Mod(t, p) takes only the values 0 <= Mod(t, p) < p: the event never happens. At c == p
          // the sawtooth jumps from p back to 0, which is an event at the multiples of p.
          return F.C1;
        }
        return F.Sin(F.Times(S.Pi, F.Subtract(timeVar, rhs), F.Power(lhs.second(), F.CN1)));
      }
      return F.Subtract(lhs, rhs);
    }

    /**
     * A function which is positive exactly where the inequalities <code>condition</code> combines
     * hold, or {@link F#NIL} if it isn't made of inequalities.
     */
    private static IExpr inequalityFunction(IExpr condition) {
      if (condition.isAST() && condition.argSize() >= 2
          && (condition.isAST(S.Greater) || condition.isAST(S.GreaterEqual)
              || condition.isAST(S.Less) || condition.isAST(S.LessEqual))) {
        // a > b > c holds where both a - b and b - c are positive
        IAST inequality = (IAST) condition;
        boolean greater = condition.isAST(S.Greater) || condition.isAST(S.GreaterEqual);
        IASTAppendable min = F.ast(S.Min, inequality.argSize() - 1);
        for (int i = 1; i < inequality.argSize(); i++) {
          IExpr a = inequality.get(i);
          IExpr b = inequality.get(i + 1);
          min.append(greater ? F.Subtract(a, b) : F.Subtract(b, a));
        }
        return min.argSize() == 1 ? min.arg1() : min;
      }
      if (condition.isNot()) {
        IExpr function = inequalityFunction(condition.first());
        return function.isPresent() ? F.Negate(function) : F.NIL;
      }
      if (condition.isOr() || condition.isAnd()) {
        IAST ast = (IAST) condition;
        IASTAppendable result = F.ast(condition.isOr() ? S.Max : S.Min, ast.argSize());
        for (IExpr arg : ast) {
          IExpr function = inequalityFunction(arg);
          if (function.isNIL()) {
            return F.NIL;
          }
          result.append(function);
        }
        return result;
      }
      return F.NIL;
    }

    /**
     * Read the third argument <code>"Alternative" -> {group, rank}</code> of a
     * <code>WhenEvent</code>: of the events with the same <code>group</code> which happen at the
     * same time, only the one with the lowest rank runs its action. The events of different groups
     * which happen at the same time act in the order of the list of equations, and each one sees the
     * changes of the ones before it.
     *
     * <p>
     * With <code>{group, rank, 1}</code> the condition holds only until the action has run, and after
     * a jump of the state it is looked at when no other event is left. In
     * <code>{group, rank, late, {s -> x(t), ...}}</code> each symbol <code>s</code> stands for the
     * value of <code>x(t)</code> before all the events at this time. A fifth element lists the
     * states which get their new values after these events: an event which such a new value sets off
     * comes later, and has this value before it. A late event has the condition <code>cond</code>
     * of <code>{group, rank, 1, ..., ..., cond, {s -> x(t), ...}}</code> if others happen at the same
     * time, where a symbol <code>s</code> stands for the value of <code>x(t)</code> before them.
     */
    private void setAlternative(IAST whenEvent) {
      if (whenEvent.argSize() == 3) {
        IAST alternative = (IAST) whenEvent.arg3().second();
        fAlternatives = alternative.arg1();
        fRank = alternative.arg2().toIntDefault(0);
        fIsLate = isLateEvent(whenEvent);
        fTerms = fIsLate && fSystem.layout == null ? terms() : fTerms;
        fIsInLoop = fIsLate && fSystem.constraints != null
            && (!fCondition.isFree(x -> fSystem.constraints.isAlgebraic(x), false)
                || !fCondition.isFree(S.Derivative, true));
        fBefore = alternative.argSize() > 3 ? alternative.arg4() : F.NIL;
        fResets = alternative.argSize() > 4 ? alternative.get(5) : F.NIL;
        if (alternative.argSize() == 7) {
          fMarkedCondition = alternative.get(6);
          fMarks = alternative.get(7);
        }
      }
    }

    /** Add the late events whose condition depends on a variable which such an event sets. */
    private static void completeLoops(java.util.List<WhenEventDetector> detectors) {
      final java.util.Set<IExpr> variables = new java.util.HashSet<IExpr>();
      boolean isChanged = true;
      while (isChanged) {
        for (WhenEventDetector detector : detectors) {
          if (detector.fIsInLoop) {
            detector.fAction.makeList().stream().filter(IExpr::isRule)
                .forEach(rule -> variables.add(rule.first()));
          }
        }
        isChanged = false;
        for (WhenEventDetector detector : detectors) {
          if (detector.fIsLate && !detector.fIsInLoop
              && !detector.fCondition.isFree(variables::contains, false)) {
            detector.fIsInLoop = true;
            isChanged = true;
          }
        }
      }
    }

    /** Whether this is the event <code>detector</code>, or has acted together with it. */
    private boolean happenedWith(WhenEventDetector detector, double t) {
      return fLast == detector.fLast || fLast.fTimeOfOther == t;
    }

    /** Whether the detector belongs to an alternative which wins over this one. */
    private boolean isBefore(WhenEventDetector detector) {
      return fAlternatives.isPresent() && fAlternatives.equals(detector.fAlternatives)
          && fRank < detector.fRank;
    }

    /** Whether both detectors belong to the parts of one condition <code>a || b</code>. */
    private boolean isPartOf(WhenEventDetector detector) {
      return detector != this && fAlternatives.isPresent()
          && fAlternatives.equals(detector.fAlternatives) && fRank == detector.fRank;
    }

    /** Whether an alternative which wins over this one happens at the same time. */
    private boolean isBeaten(ODEStateAndDerivative state) {
      if (fAlternatives.isNIL()) {
        return false;
      }
      final double t = state.getTime();
      for (WhenEventDetector detector : fAll) {
        if (detector.isBefore(this) && !detector.fLast.fRemoved
            && (detector.isLastEvent(t) || detector.crosses(state))
            || detector.isPartOf(this) && detector.isLastEvent(t)) {
          return true;
        }
      }
      return false;
    }

    /** Whether the action sets a function which the condition of the other event contains. */
    private boolean changesConditionOf(WhenEventDetector other) {
      return !fAction.isFree(x -> x.isRuleAST() && x.first().isAST1()
          && !F.List(other.fCondition, other.fGuard.orElse(F.C0)).isFree(x.first().head(), true),
          false);
    }

    /** Whether an alternative which wins over this one becomes true because the state changes. */
    private boolean isBeatenAfter(IAST rulesBefore, IAST rules) {
      return fAlternatives.isPresent() && fAll.stream().anyMatch(detector -> detector.isBefore(this)
          && !detector.fLast.fRemoved && detector.becomesTrue(rulesBefore, rules));
    }

    private boolean isLastEvent(double t) {
      return Math.abs(t - fLast.fTime) <= SAME_CROSSING * fSettings.timeSize(t);
    }

    /** Whether the event happens at this state, on the line the state moves on. */
    private boolean crosses(ODEStateAndDerivative state) {
      if (fIsDiscrete) {
        return false;
      }
      final double h = SAME_CROSSING * fSettings.timeSize(state.getTime());
      final double before = signedValue(shifted(state, -h));
      final double after = signedValue(shifted(state, h));
      final boolean increasing = before < 0.0 && after > 0.0;
      final boolean decreasing = before > 0.0 && after < 0.0;
      return (fBecomesTrue ? (fForward ? increasing : decreasing) : increasing || decreasing)
          && isGuardTrue(substitutions(state));
    }

    private static ODEStateAndDerivative shifted(ODEStateAndDerivative state, double h) {
      final double[] y = state.getPrimaryState().clone();
      final double[] rates = state.getPrimaryDerivative();
      for (int i = 0; i < y.length; i++) {
        y[i] += h * rates[i];
      }
      return new ODEStateAndDerivative(state.getTime() + h, y, rates);
    }

    private boolean isGuardTrue(IAST rules) {
      return !fGuard.isPresent() || fEngine.evaluate(F.subst(fExplicitGuard, rules)).isTrue();
    }

    private IAST substitutions(ODEStateAndDerivative state) {
      return fSystem.substitutions(state.getTime(), state.getPrimaryState(),
          state.getPrimaryDerivative());
    }

    @Override
    public void init(ODEStateAndDerivative initialState, double finalTime) {
      fZeros = 0;
      fIsStarted = false;
      fLevel = fBecomesTrue && !fIsEquation && !fIsDiscrete
          ? level(value(initialState), initialState)
          : 0.0;
      fLast.fIsZero = false;
      fIsSignKnown = false;
      fIsNegated = false;
      ODEEventDetector.super.init(initialState, finalTime);
    }

    /**
     * The value for {@link #fLevel} where the function of the event has this value. A zero just
     * after the state would count as the event there, so the level is above the values until then.
     * If these are large, {@link #fQuietUntil} is set instead.
     */
    private double level(double value, ODEStateAndDerivative state) {
      fQuietUntil = Double.NaN;
      if (!fIsLate || !(2.0 * value < LARGEST_LEVEL)) {
        return 0.0;
      }
      updateScale(state);
      final double smallest = SMALLEST_LEVEL * fScale;
      final double next = value(justAfter(state));
      final double least = value >= -smallest ? Math.max(smallest, 2.0 * value) : 0.0;
      if (!(next > 0.0 && next < HUGE_VALUE)) {
        return least;
      }
      if (4.0 * next <= LARGEST_LEVEL * fScale) {
        return Math.max(least, 4.0 * next);
      }
      keepQuiet(state.getTime());
      return least;
    }

    /**
     * Let the condition count as false for a short time, which ends later than another zero counts
     * as the same event. If the event comes back right after that, the discrete variables contradict
     * each other for a while, whatever values they have. Then the time grows, so that the
     * integration doesn't stop there.
     */
    private void keepQuiet(double t) {
      final double same = SAME_CROSSING * fSettings.timeSize(t);
      final double elapsed = fForward ? t - fQuietEnd : fQuietEnd - t;
      if (!(elapsed < -1.5 * same)) {
        fQuietTime = Math.max(2.0 * same,
            elapsed <= 4.0 * fQuietTime ? 4.0 * fQuietTime : 0.0);
        fQuietEnd = fForward ? t + fQuietTime : t - fQuietTime;
      }
      fQuietUntil = fQuietEnd;
    }

    /** Whether the condition of the event counts as false at a time, see {@link #fQuietUntil}. */
    private boolean isQuiet(double t) {
      return fForward ? t < fQuietUntil : t > fQuietUntil;
    }

    /** The state at the end of the time in which another zero counts as the same event. */
    private ODEStateAndDerivative justAfter(ODEStateAndDerivative state) {
      return shifted(state,
          (fForward ? SAME_CROSSING : -SAME_CROSSING) * fSettings.timeSize(state.getTime()));
    }

    /** Take the size of the terms at a state into account. */
    private void updateScale(ODEStateAndDerivative state) {
      if (!fIsLate || fScale >= 1.0) {
        return;
      }
      if (fTerms.isEmpty()) {
        fScale = 1.0;
        return;
      }
      final double[] point =
          point(fIsAlgebraic ? fSystem.constraints.project(state) : state);
      for (MachineExpression term : fTerms) {
        final double size = Math.abs(term.value(point));
        if (size > fScale) {
          fScale = Math.min(1.0, size);
        }
      }
    }

    /** The terms of the sides of the comparisons in the condition. */
    private java.util.List<MachineExpression> terms() {
      final java.util.Set<IExpr> terms = new java.util.LinkedHashSet<IExpr>();
      comparisons(fCondition).forEach(difference -> {
        for (IExpr side : (IAST) difference) {
          final IExpr sum = side.isTimes() && side.first().isMinusOne() ? side.second() : side;
          if (sum.isPlus()) {
            ((IAST) sum).forEach(term -> terms.add(term));
          } else {
            terms.add(sum);
          }
        }
      });
      final java.util.List<MachineExpression> machines = new java.util.ArrayList<>();
      for (IExpr term : terms) {
        final MachineExpression machine = fSettings.machineExpression(term, fSystem, fEngine);
        if (machine == null) {
          return java.util.Collections.emptyList();
        }
        machines.add(machine);
      }
      return machines;
    }

    /**
     * After an event changed the state, a condition may no longer hold which the integrator takes for
     * true. It wouldn't notice that the condition becomes true again within the next step, so it
     * gets the function with the opposite sign.
     */
    @Override
    public void reset(ODEStateAndDerivative newState, double finalTime) {
      if (fBecomesTrue && !fIsEquation && !fIsDiscrete) {
        final double value = value(newState);
        final double lastLevel = isLastEvent(newState.getTime()) ? fLevel : 0.0;
        // a zero just after this event would count as the same event
        fLevel = level(value, newState);
        if (fLevel > 0.0) {
          fLevel = Math.max(fLevel, Math.min(4.0 * lastLevel, LARGEST_LEVEL * fScale));
        }
        if (fIsSignKnown) {
          final boolean isFalse = isQuiet(newState.getTime())
              || value < fLevel && value(justAfter(newState)) < fLevel;
          // the opposite sign has to stay after another event while the condition still holds
          fIsNegated = fIsPositive ? isFalse : fIsNegated && !isFalse;
        }
      }
      ODEEventDetector.super.reset(newState, finalTime);
    }

    /**
     * The value of the function. The integrator goes past a zero in tiny steps, so a function which
     * stays at zero gets a sign there: the one which it has where the condition holds or doesn't
     * hold, and a negative one for an equation. At the start the function may leave its zero
     * without an event.
     */
    @Override
    public double g(ODEStateAndDerivative state) {
      final double difference = signedValue(state) - fLevel;
      final double value =
          difference > 0.0 && isQuiet(state.getTime()) ? -difference : difference;
      if (!fIsSignKnown && value != 0.0) {
        fIsSignKnown = true;
        fIsPositive = value > 0.0;
      }
      return fIsNegated ? -value : value;
    }

    private double signedValue(ODEStateAndDerivative state) {
      if (fIsDiscrete) {
        return 1.0;
      }
      final double value = value(state);
      if (fIsEquation && fBecomesTrue) {
        return value == 0.0 && staysAtZero(state) ? 1.0 : -1.0;
      }
      if (value != 0.0) {
        fIsStarted = true;
        return value;
      }
      if (!fIsStarted) {
        if (++fZeros < MAX_ZEROS) {
          return value;
        }
        fIsStarted = true;
        fLast.fIsZero = true;
      }
      if (!staysAtZero(state)) {
        return value;
      }
      final boolean holds = !fIsEquation
          && fEngine.evalN(F.subst(fExplicitCondition, substitutions(state))).isTrue();
      return holds ? NEARLY_ZERO : -NEARLY_ZERO;
    }

    /** Whether the function is zero just before or just after a zero, too. */
    private boolean staysAtZero(ODEStateAndDerivative state) {
      return isZeroBeside(state, -1.0) || isZeroBeside(state, 1.0);
    }

    /** Whether the function is zero just before a state, or just after it. */
    private boolean isZeroBeside(ODEStateAndDerivative state, double direction) {
      return value(shifted(state,
          direction * SAME_CROSSING * fSettings.timeSize(state.getTime()))) == 0.0;
    }

    /** Whether the function is zero at a state, but not already before it. */
    private boolean reachesZero(ODEStateAndDerivative state) {
      return Math.abs(value(state)) <= SAME_EVENT && !isZeroBeside(state, fForward ? -1.0 : 1.0);
    }

    private double value(ODEStateAndDerivative state) {
      if (fIsAlgebraic) {
        state = fSystem.constraints.project(state);
      }
      if (fMachine != null) {
        double value = fMachine.value(point(state));
        if (Double.isFinite(value)) {
          return value;
        }
      }
      return fEngine.evalN(F.subst(fFunction, substitutions(state))).evalfNaN();
    }

    @Override
    public AdaptableInterval getMaxCheckInterval() {
      return (state, isForward) -> checkInterval(state);
    }

    @Override
    public int getMaxIterationCount() {
      return fSettings.eventMaxIterations;
    }

    @Override
    public BracketedUnivariateSolver<UnivariateFunction> getSolver() {
      return fSolver;
    }

    @Override
    public ODEEventHandler getHandler() {
      return new ODEEventHandler() {
        @Override
        public Action eventOccurred(ODEStateAndDerivative state, ODEEventDetector detector,
            boolean increasing) {
          fIsPositive = increasing == fForward;
          return act(fSystem.constraints != null ? fSystem.constraints.project(state) : state,
              increasing != fIsNegated);
        }

        @Override
        public ODEState resetState(ODEEventDetector detector, ODEStateAndDerivative oldState) {
          return new ODEState(oldState.getTime(), fResetState);
        }
      };
    }

    /**
     * Run the action at an event.
     *
     * @param increasing <code>true</code> if the function increases at the event
     */
    private Action act(ODEStateAndDerivative state, boolean increasing) {
      final double t = state.getTime();
      checkChatter(t);
      if (fBecomesTrue && increasing != fForward) {
        return Action.CONTINUE;
      }
      if (fIsEquation) {
        if (fLast.fIsZero && !fBecomesTrue && isZeroBeside(state, fForward ? -1.0 : 1.0)) {
          // the function leaves the zero
          fLast.fIsZero = false;
          return Action.CONTINUE;
        }
        fLast.fIsZero = isZeroBeside(state, fForward ? 1.0 : -1.0);
      }
      if (fLast.fRemoved
          || Math.abs(t - fLast.fTime) <= SAME_EVENT * fSettings.timeSize(t)
          || Math.abs(t - fLast.fTimeOfOther) <= SAME_CROSSING * fSettings.timeSize(t)) {
        return Action.CONTINUE;
      }
      IAST rules = substitutions(state);
      if (!isGuardTrue(rules) || isBeaten(state)) {
        return Action.CONTINUE;
      }
      fLast.fTime = t;
      fSettings.lastEventTime = t;
      double[] newState = state.getPrimaryState().clone();
      boolean[] stop = new boolean[1];
      boolean reset;
      if (fAlternatives.isPresent()) {
        reset = runSimultaneous(state, rules, newState, stop);
      } else {
        reset = run(withDecisions(fAction, rules, state, state.getPrimaryState()), rules,
            state.getPrimaryState(), newState, stop);
        if (reset) {
          runSimultaneous(state, rules, newState, stop);
        }
      }
      if (reset) {
        setOff(state, 0.0, newState, stop, false);
      }
      if (stop[0]) {
        fSettings.eventStopTime = t;
        return Action.STOP;
      }
      if (reset) {
        fResetState = newState;
        fSettings.lastResetTime = t;
        fSettings.resetTimes.add(t);
        fSettings.lastResetState = newState.clone();
        return Action.RESET_STATE;
      }
      return Action.CONTINUE;
    }

    /**
     * Run the actions of the other events at the same time. After this event has changed the state,
     * the integration starts anew behind their zeros, so nobody would find them. An event sees the
     * changes of the ones before it.
     *
     * <p>
     * With an <code>"Alternative"</code> this event is one of them: all of them act in their order in
     * the list. The late ones are the last ones if the others change their conditions, and the first
     * ones otherwise.
     *
     * @param before the state before this event
     * @param rules the time and that state
     * @param newState the state after this event; receives the new values
     * @param stop receives <code>true</code> at index 0 if the integration should stop
     * @return <code>true</code> if <code>newState</code> was changed
     */
    private boolean runSimultaneous(ODEStateAndDerivative before, IAST rules, double[] newState,
        boolean[] stop) {
      final double t = before.getTime();
      final java.util.List<WhenEventDetector> events = new java.util.ArrayList<WhenEventDetector>();
      for (WhenEventDetector detector : fAll) {
        if (detector == this) {
          if (fAlternatives.isPresent()) {
            events.add(this);
          }
        } else if (detector.fLast != fLast && !detector.fLast.fRemoved && !detector.isLastEvent(t)
            && (fIsLate || !detector.fIsLate) && detector.crosses(before)
            && !detector.isBeaten(before)) {
          events.add(detector);
        }
      }
      // a late event is the last one if the others may change its condition; otherwise its variable
      // follows from the time or the state, and the others see the new value
      final java.util.List<WhenEventDetector> others =
          events.stream().filter(detector -> !detector.fIsLate).toList();
      final java.util.Set<WhenEventDetector> last = events.stream()
          .filter(detector -> detector.fIsLate
              && others.stream().anyMatch(other -> other.changesConditionOf(detector)))
          .collect(java.util.stream.Collectors.toSet());
      events.sort(java.util.Comparator
          .comparing(detector -> !detector.fIsLate ? 1 : last.contains(detector) ? 2 : 0));
      boolean reset = false;
      boolean isLateReset = false;
      IAST afterOthers = F.NIL;
      for (WhenEventDetector detector : events) {
        if (stop[0]) {
          break;
        }
        if (last.contains(detector) && reset && afterOthers.isNIL()) {
          // the late events happen together, after the other ones may have changed their conditions
          afterOthers = isLateReset ? F.CEmptyList : nextRules(before, newState);
        }
        isLateReset |= last.contains(detector);
        if (afterOthers.argSize() > 0 && !detector.holdsAfter(rules, afterOthers)) {
          continue;
        }
        if (!detector.fIsLate && reset && detector.isBeatenAfter(rules,
            fSystem.substitutions(t, newState.clone(), rates(before, newState)))) {
          detector.fLast.fTimeOfOther = t;
          continue;
        }
        if (detector != this) {
          detector.fLast.fTime = t;
          detector.fLast.fTimeOfOther = t;
        }
        reset |= detector.runAfterOthers(before, before.getPrimaryState(), rules, rules, newState,
            stop, true);
      }
      return reset;
    }

    /**
     * Run the action after the ones of other events at the same time.
     *
     * @param state the state before all these events, and <code>rules</code> the time and that state
     * @param rulesBefore gives the values which the action calls the ones before the events
     * @param newState the state after the other events; receives the new values
     * @param isCrossing whether the integrator found the event at the zero of a function
     */
    private boolean runAfterOthers(ODEStateAndDerivative before, double[] state, IAST rules,
        IAST rulesBefore, double[] newState, boolean[] stop, boolean isCrossing) {
      final double[] current = newState.clone();
      final IAST currentRules = java.util.Arrays.equals(state, current) ? rules
          : fSystem.substitutions(before.getTime(), current, rates(before, current));
      final IExpr action =
          fBefore.isPresent() ? F.subst(fAction, (IAST) F.subst(fBefore, rulesBefore)) : fAction;
      return run(isCrossing ? withDecisions(action, currentRules, before, current) : action,
          currentRules, current, newState, stop);
    }

    /**
     * The action with the values which its comparisons have just after the event, if the condition of
     * the event isn't true yet. The time of the event may be a rounding error before the zero of its
     * function: the action <code>v(t) -> If(x(t) >= 1, 0, v(t))</code> of the condition
     * <code>x(t) >= 1</code> has to find it true. The same is true for an integer function like
     * <code>Floor</code> which the condition contains. Another one that jumps at the same time gets its
     * value at the jump.
     *
     * @param rules the time and the state
     */
    private IExpr withDecisions(IExpr action, IAST rules, ODEStateAndDerivative before,
        double[] state) {
      if (!fBecomesTrue || fIsEquation || fIsDiscrete || holds(rules)
          || action.isFree(x -> isInequality(x) || isStep(x), false)) {
        return action;
      }
      final double t = before.getTime();
      final ODEStateAndDerivative now =
          new ODEStateAndDerivative(t, state.clone(), rates(before, state));
      final double step = (fForward ? SAME_CROSSING : -SAME_CROSSING) * fSettings.timeSize(t);
      final IAST next = substitutions(shifted(now, step));
      return F.subst(action, x -> {
        if (isStep(x)) {
          final IExpr value = fEngine.evaluate(F.subst(x, next));
          return !value.isInteger() ? F.NIL
              : !guardedCondition().isFree(y -> y.equals(x), false) ? value
                  : valueAtJump(x, fEngine.evaluate(F.subst(x, substitutions(shifted(now, -step)))),
                      value);
        }
        if (!isInequality(x)) {
          return F.NIL;
        }
        final IExpr holds = fEngine.evalN(F.subst(x, next));
        return holds.isTrue() || holds.isFalse() ? holds : F.NIL;
      });
    }

    /**
     * The value of an integer function where its argument is an integer.
     *
     * @param before its value just before this time, and <code>after</code> the one just after it
     */
    @AllowNIL
    private static IExpr valueAtJump(IExpr step, IExpr before, IExpr after) {
      if (!before.isInteger() || before.equals(after) || step.isAST(S.Round)) {
        return F.NIL;
      }
      final boolean isLess = before.less(after).isTrue();
      final boolean isLarger = step.isAST(S.Floor)
          || step.isAST(S.IntegerPart) && !before.isNegative() && !after.isNegative();
      return isLess == isLarger ? after : before;
    }

    /** Whether the values of a function are integers, between which it jumps. */
    private static boolean isStep(IExpr expr) {
      return expr.isAST1() && (expr.isAST(S.Floor) || expr.isAST(S.Ceiling)
          || expr.isAST(S.IntegerPart) || expr.isAST(S.Round));
    }

    /**
     * Give up if the function has one zero after the other and the time doesn't go on. The
     * integrator looks for all of them inside of one step, where it evaluates no right hand side.
     */
    private void checkChatter(double t) {
      fEngine.checkTimeLimit();
      if (!(Math.abs(t - fChatterStart) <= CHATTER_TIME * fSettings.timeSize(t))) {
        fChatterStart = t;
        fChatter = 0;
      } else if (++fChatter > MAX_CHATTER) {
        throw new MathIllegalStateException(LocalizedCoreFormats.MAX_COUNT_EXCEEDED, MAX_CHATTER);
      }
    }

    /**
     * Run the actions of the events whose condition becomes true because the state jumps, like
     * <code>n(t) >= 3</code> where the action of another event counts <code>n</code>. No function
     * passes a zero there. The new values may set off further events.
     *
     * @param before the state before the jump
     * @param lag the time before the jump at which a condition mustn't have held
     * @param newState the state after it; receives the new values
     * @param stop receives <code>true</code> at index 0 if the integration should stop
     * @param isStart whether the state jumps without an event. Then <code>newState</code> is the last
     *        state if the integration should stop, and the late events still bring it into order
     */
    private void setOff(ODEStateAndDerivative before, double lag, double[] newState,
        boolean[] stop, boolean isStart) {
      final double t = before.getTime();
      IAST previousRules = substitutions(lag == 0.0 ? before : shifted(before, -lag));
      // the state before the events which happen together, and its rules
      double[] stateBefore = before.getPrimaryState();
      IAST rulesBefore = previousRules;
      IAST previousNext = previousRules;
      MathRuntimeException[] failure = new MathRuntimeException[1];
      for (int round = 0; round < MAX_EVENT_ROUNDS && (isStart || !stop[0]); round++) {
        fEngine.checkTimeLimit();
        final boolean isStopped = stop[0];
        final IAST nextRules = settle(before, newState, stop, failure);
        final double[] current = newState.clone();
        final IAST currentRules = fSystem.substitutions(t, current, rates(before, current));
        final java.util.List<WhenEventDetector> triggered =
            new java.util.ArrayList<WhenEventDetector>();
        for (WhenEventDetector detector : fAll) {
          // the condition of the event which causes the jump holds already, although its function
          // may be a rounding error away from its zero; the same is true for an alternative which
          // this event wins over
          final boolean happened = round == 0 && (isStart ? detector.isLastEvent(t)
              : detector.happenedWith(this, t) || fAll.stream().anyMatch(
                      other -> other.happenedWith(this, t) && (other.isPartOf(detector)
                          || other.isBefore(detector) && detector.crosses(before))));
          if (!happened && !isStopped && !detector.fIsLate && !detector.fLast.fRemoved
              && (detector.fAlternatives.isPresent()
                  ? detector.becomesTrue(previousNext, nextRules)
                  : detector.becomesTrue(previousRules, currentRules))) {
            triggered.add(detector);
          }
        }
        if (triggered.isEmpty()) {
          triggered.addAll(withoutHugeValues(
              fAll.stream().filter(detector -> detector.fIsLate && !detector.fIsInLoop
                  && !detector.fLast.fRemoved && detector.holds(nextRules)).toList(),
              nextRules));
        }
        boolean changed = false;
        boolean isNext = false;
        for (WhenEventDetector detector : triggered) {
          boolean beaten = false;
          for (WhenEventDetector other : triggered) {
            beaten |= other.isBefore(detector)
                || other.isPartOf(detector) && other.fLast.fTime == t && other.fRound == round;
          }
          if (!beaten && !detector.fLast.fRemoved) {
            detector.fLast.fTime = t;
            detector.fRound = round;
            if (detector.fAlternatives.isPresent()) {
              final boolean isAfterReset = detector.isAfterReset(before, stateBefore, current);
              isNext |= isAfterReset;
              changed |= detector.runAfterOthers(before, current, currentRules,
                  isAfterReset ? currentRules : rulesBefore, newState, stop, true);
            } else {
              changed |= detector.run(detector.fAction, currentRules, current, newState, stop);
            }
          }
        }
        if (!changed && isStopped == stop[0]) {
          break;
        }
        previousRules = currentRules;
        previousNext = nextRules;
        if (isNext) {
          stateBefore = current;
          rulesBefore = currentRules;
        }
      }
      if (failure[0] != null) {
        throw failure[0];
      }
      determine(before, newState);
    }

    /**
     * Give the algebraic functions which the equations leave open at an event, but not just after
     * it, their values after it: the temperature where several flows meet, once they begin to flow.
     */
    private void determine(ODEStateAndDerivative before, double[] newState) {
      final double t = before.getTime();
      final AlgebraicConstraints constraints = fSystem.constraints;
      if (constraints == null || !constraints.isUndetermined(t, newState)) {
        return;
      }
      final double h = (fForward ? SAME_CROSSING : -SAME_CROSSING) * fSettings.timeSize(t);
      try {
        final double[] next = shifted(
            new ODEStateAndDerivative(t, newState, ratesAfter(before, newState)), h)
                .getPrimaryState().clone();
        constraints.solve(t + h, next);
        for (int i = 0; i < next.length; i++) {
          if (!constraints.contains(i)) {
            next[i] = newState[i];
          }
        }
        constraints.solve(t, next);
        System.arraycopy(next, 0, newState, 0, next.length);
      } catch (MathRuntimeException mre) {
        // the functions keep their values
      }
    }

    /**
     * Solve the equations of the algebraic functions, which jump with the values they contain, and
     * bring the late events of these functions into order: their variables hold the truth values of
     * comparisons of the algebraic functions, and these depend on the variables again. At first all
     * variables change
     * whose comparison has another value. If this comes back to the same values, the variables
     * change one at a time, until a state is found where no late event is left. There is none where a
     * comparison stays between two values, as for the torque of a slipping brake at rest, which
     * equals its limit: then the state wins which contradicts its comparisons the least.
     *
     * @param before the state before the jump
     * @param newState the state after it; receives the new values
     * @param failure receives at index 0 the exception if the equations have no solution, or
     *        <code>null</code>
     * @return the rules for the time and the state just after the jump
     */
    private IAST settle(ODEStateAndDerivative before, double[] newState, boolean[] stop,
        MathRuntimeException[] failure) {
      final java.util.List<WhenEventDetector> late =
          fAll.stream().filter(detector -> detector.fIsInLoop && !detector.fLast.fRemoved).toList();
      final java.util.Set<String> visited = new java.util.HashSet<String>();
      final java.util.Deque<double[]> single = new java.util.ArrayDeque<double[]>();
      double[] state = newState;
      IAST nextRules = F.NIL;
      double[] best = null;
      IAST bestRules = F.NIL;
      double bestDepth = Double.POSITIVE_INFINITY;
      for (int i = 0; i < MAX_EVENT_ROUNDS; i++) {
        fEngine.checkTimeLimit();
        state = state.clone();
        failure[0] = null;
        if (fSystem.constraints != null) {
          try {
            fSystem.constraints.solve(before.getTime(), state);
          } catch (MathRuntimeException mre) {
            // while only some of the discrete variables have changed there may be no solution
            failure[0] = mre;
          }
        }
        final double[] current = state;
        nextRules = nextRules(before, current);
        final IAST rules = nextRules;
        final java.util.List<WhenEventDetector> open =
            withoutHugeValues(late.stream().filter(detector -> detector.holds(rules)).toList(),
                rules);
        if (open.isEmpty() && (failure[0] == null || single.isEmpty())) {
          break;
        }
        visited.add(discreteValues(late, current));
        if (failure[0] == null) {
          double depth = 0.0;
          for (WhenEventDetector detector : open) {
            depth = Math.max(depth, fEngine.evalN(F.subst(detector.fFunction, rules)).evalfNaN());
          }
          if (depth < bestDepth) {
            bestDepth = depth;
            best = current;
            bestRules = rules;
          }
        }
        if (open.size() > 1) {
          for (WhenEventDetector detector : open) {
            single.add(detector.changed(before, current, stop));
          }
        }
        double[] next = current;
        for (WhenEventDetector detector : open) {
          next = detector.changed(before, next, stop);
        }
        while (next != null && visited.contains(discreteValues(late, next))) {
          next = single.poll();
        }
        if (next == null) {
          if (best != null) {
            state = best;
            nextRules = bestRules;
            failure[0] = null;
          }
          break;
        }
        state = next;
      }
      System.arraycopy(state, 0, newState, 0, state.length);
      return nextRules;
    }

    /** A function with a greater value has no meaningful one in the current state. */
    private static final double HUGE_VALUE = 1.0e40;

    /**
     * The events which decide first. While the variables contradict each other, a function may only
     * give a huge number in place of a value; its comparison counts after the other ones.
     */
    private static java.util.List<WhenEventDetector> withoutHugeValues(
        java.util.List<WhenEventDetector> open, IAST rules) {
      if (open.size() < 2) {
        return open;
      }
      final java.util.List<WhenEventDetector> others =
          open.stream().filter(detector -> !detector.hasHugeValue(rules)).toList();
      return others.isEmpty() ? open : others;
    }

    private boolean hasHugeValue(IAST rules) {
      // the condition may be a || b, whose parts aren't numbers
      return fCondition.has(part -> part.isAST2() && isInequality(part) && !(Math.abs(
          fEngine.evalN(F.subst(F.Subtract(part.first(), part.second()), rules)).evalfNaN())
          < HUGE_VALUE), false);
    }

    /** The state after the action of this late event. */
    private double[] changed(ODEStateAndDerivative before, double[] state, boolean[] stop) {
      final double[] result = state.clone();
      final IAST rules =
          fSystem.substitutions(before.getTime(), state, before.getPrimaryDerivative());
      fLast.fTime = before.getTime();
      run(fAction, rules, state, result, stop);
      return result;
    }

    /** The values of the variables which the actions of late events set. */
    private String discreteValues(java.util.List<WhenEventDetector> late, double[] state) {
      final StringBuilder result = new StringBuilder();
      for (WhenEventDetector detector : late) {
        for (IExpr part : detector.fAction.makeList()) {
          final int i = part.isRule() ? fSystem.componentIndex(part.first()) : -1;
          if (i >= 0) {
            result.append(state[i]).append(' ');
          }
        }
      }
      return result.toString();
    }

    /**
     * Whether this event happens only because of a reset of a state, which comes after the events
     * that set discrete variables.
     *
     * @param stateBefore the state before the events
     * @param current the state after them
     */
    private boolean isAfterReset(ODEStateAndDerivative before, double[] stateBefore,
        double[] current) {
      if (fResets.isNIL() || fBefore.argSize() == 0) {
        return false;
      }
      final double[] discrete = current.clone();
      for (IExpr reset : (IAST) fResets) {
        final int i = fSystem.componentIndex(reset);
        if (i >= 0) {
          discrete[i] = stateBefore[i];
        }
      }
      if (java.util.Arrays.equals(discrete, current)) {
        return false;
      }
      if (fSystem.constraints != null) {
        fSystem.constraints.solve(before.getTime(), discrete);
      }
      return !holds(fSystem.substitutions(before.getTime(), discrete, rates(before, discrete)));
    }

    /**
     * The derivatives of the state after a jump. They are calculated only if a condition or an
     * action uses a derivative.
     *
     * @param before the state before the jump, whose derivatives are used if the ones after it
     *        aren't numbers
     */
    private double[] rates(ODEStateAndDerivative before, double[] state) {
      boolean isUsed = false;
      for (WhenEventDetector detector : fAll) {
        isUsed |= detector.fUsesRates;
      }
      return !isUsed || staysSliding(before, state) ? before.getPrimaryDerivative()
          : ratesAfter(before, state);
    }

    /** The slope of a solution which slides along a jump differs at least by this from both sides. */
    private static final double SLIDING = 1.0e-3;

    /**
     * Whether the solution slides along a jump of the right hand sides, and still does so with the
     * state after an event. Then the right hand sides have the value of one of the sides, but not the
     * slope of the solution.
     */
    private boolean staysSliding(ODEStateAndDerivative before, double[] state) {
      if (!fSystem.isSwitching) {
        return false;
      }
      final double[] slope = before.getPrimaryDerivative();
      final double[] rates = ratesAfter(before, before.getPrimaryState());
      if (!isOtherSlope(slope, rates)) {
        return false;
      }
      // the right hand sides may also jump at this time, and the solution followed them until now
      final ODEStateAndDerivative earlier = shifted(before,
          (fForward ? -SAME_CROSSING : SAME_CROSSING) * fSettings.timeSize(before.getTime()));
      return isOtherSlope(slope, ratesAfter(earlier, earlier.getPrimaryState()))
          && java.util.Arrays.equals(rates, ratesAfter(before, state));
    }

    private static boolean isOtherSlope(double[] slope, double[] rates) {
      for (int i = 0; i < rates.length; i++) {
        if (Math.abs(rates[i] - slope[i]) > SLIDING * Math.max(1.0, Math.abs(rates[i]))) {
          return true;
        }
      }
      return false;
    }

    /**
     * The time and the state just after a jump to <code>state</code>. The time of the event may be a
     * rounding error before the zero of its function. The state is calculated to the second order,
     * as a function may leave its zero with a slope of zero.
     */
    private IAST nextRules(ODEStateAndDerivative before, double[] state) {
      final double t = before.getTime();
      final double h = (fForward ? SAME_CROSSING : -SAME_CROSSING) * fSettings.timeSize(t);
      final double[] current = state.clone();
      if (fSystem.constraints != null) {
        try {
          fSystem.constraints.solve(t, current);
        } catch (MathRuntimeException mre) {
          return fSystem.substitutions(t, current, rates(before, current));
        }
      }
      final boolean isSliding = staysSliding(before, current);
      final double[] rates =
          isSliding ? before.getPrimaryDerivative().clone() : ratesAfter(before, current);
      limitShift(rates, current, h);
      final ODEStateAndDerivative first =
          shifted(new ODEStateAndDerivative(t, current, rates), h);
      if (isSliding) {
        return substitutions(first);
      }
      try {
        final double[] nextRates = ratesAfter(first, first.getPrimaryState());
        limitShift(nextRates, current, h);
        final double[] next = current.clone();
        for (int i = 0; i < next.length; i++) {
          next[i] += 0.5 * h * (rates[i] + nextRates[i]);
        }
        if (fSystem.constraints != null) {
          fSystem.constraints.solve(t + h, next);
        }
        return substitutions(new ODEStateAndDerivative(t + h, next, nextRates));
      } catch (MathRuntimeException mre) {
        return substitutions(first);
      }
    }

    /** A function which isn't zero keeps its sign just after a jump, however fast it changes. */
    private static void limitShift(double[] rates, double[] state, double h) {
      for (int i = 0; i < rates.length; i++) {
        final double most = MAX_SHIFT * Math.max(1.0, Math.abs(state[i])) / Math.abs(h);
        rates[i] = Math.max(-most, Math.min(most, rates[i]));
      }
    }

    /** The derivatives of the state after a jump, or the ones before it if these aren't numbers. */
    private double[] ratesAfter(ODEStateAndDerivative before, double[] state) {
      if (fSystem.rates == null && fOde == null) {
        fOde = new FirstODE(fEngine, fSystem);
      }
      final double[] rates;
      try {
        rates = fSystem.rates != null //
            ? fSystem.rates.apply(before.getTime(), state)
            : fOde.computeDerivatives(before.getTime(), state);
      } catch (MathRuntimeException mre) {
        return before.getPrimaryDerivative().clone();
      }
      return FirstODE.isFinite(rates) ? rates : before.getPrimaryDerivative().clone();
    }

    /**
     * The state after the events which a start sets off. There no function crosses a zero, but it
     * may leave it into the direction where a late condition holds, or have jumped over it.
     *
     * @param before the state before the start
     * @param lag the time before the start at which a condition mustn't have held
     * @param before the values before the start
     * @param state the state at the start
     * @param method receives the time and the state if an event stops the integration
     */
    static double[] afterStart(java.util.List<ODEEventDetector> detectors, double t, double lag,
        double[] before, double[] state, FirstOrderSystem system, MethodSettings method,
        EvalEngine engine) {
      for (ODEEventDetector event : detectors) {
        if (event instanceof WhenEventDetector detector && detector.fAlternatives.isPresent()) {
          final double[] rates = new FirstODE(engine, system).computeDerivatives(t, state);
          final double[] newState = state.clone();
          final boolean[] stop = new boolean[1];
          detector.setOff(new ODEStateAndDerivative(t, before, rates), lag, newState, stop, true);
          if (stop[0]) {
            system.constraints.solve(t, newState);
            method.eventStopTime = t;
            method.stateAtStop = newState;
          }
          return newState;
        }
      }
      return state;
    }

    /** Whether the condition holds with the second rules, but not with the first ones. */
    private boolean becomesTrue(IAST previousRules, IAST currentRules) {
      if (fIsEquation && !(fIsDiscrete && fCondition.isEqual() && !fBecomesTrue)) {
        // only one of the two detectors of an equation acts
        return false;
      }
      return holds(currentRules) && truth(previousRules) == 0;
    }

    private boolean holds(IAST rules) {
      return truth(rules) == 1;
    }

    /**
     * Whether the condition holds after other events at the same time.
     *
     * @param rulesBefore gives the values which the condition calls the ones before the events
     */
    private boolean holdsAfter(IAST rulesBefore, IAST rules) {
      return fMarkedCondition.isPresent()
          ? fEngine.evalN(F.subst(F.subst(fMarkedCondition, (IAST) F.subst(fMarks, rulesBefore)),
              rules)).isTrue() && isGuardTrue(rules)
          : holds(rules);
    }

    /** <code>1</code> if the condition is true, <code>0</code> if it is false, otherwise -1. */
    private int truth(IAST rules) {
      if (fMachineCondition != null) {
        final double value = fMachineCondition.value(fSettings.point(rules, fSystem));
        if (!Double.isNaN(value)) {
          return value == 1.0 ? 1 : 0;
        }
      }
      // a state may give a complex number, which can't be compared: then the answer is unknown
      final IExpr value =
          fEngine.withQuietMode(() -> fEngine.evalN(F.subst(explicitCondition(), rules)));
      return value.isTrue() ? 1 : value.isFalse() ? 0 : -1;
    }

    private IExpr guardedCondition() {
      return fGuard.isPresent() ? F.And(fGuard, fCondition) : fCondition;
    }

    private IExpr explicitCondition() {
      return fGuard.isPresent() ? F.And(fExplicitGuard, fExplicitCondition) : fExplicitCondition;
    }

    /**
     * Run one part of an action.
     *
     * @param rules the time and the state at the event
     * @param state the state at the event, which the new values of a reset are computed from
     * @param newState receives the new values of a reset
     * @param stop receives <code>true</code> at index 0 if the integration should stop
     * @return <code>true</code> if <code>newState</code> was changed
     */
    private boolean run(IExpr action, IAST rules, double[] state, double[] newState,
        boolean[] stop) {
      if (action.isList() || action.isAST(S.CompoundExpression)) {
        boolean reset = false;
        for (IExpr part : (IAST) action) {
          reset |= run(part, rules, state, newState, stop);
        }
        return reset;
      }
      if (action.isString()) {
        String name = action.toString();
        if (STOP_INTEGRATION.equals(name)) {
          stop[0] = true;
        } else if ("RemoveEvent".equals(name)) {
          fLast.fRemoved = true;
        }
        return false;
      }
      if (action.isRuleAST()) {
        IExpr lhs = action.first();
        IExpr rhs = action.second();
        if (lhs.isList() && rhs.isList() && lhs.argSize() == rhs.argSize()) {
          boolean reset = false;
          for (int i = 1; i < lhs.size(); i++) {
            reset |= run(F.Rule(((IAST) lhs).get(i), ((IAST) rhs).get(i)), rules, state, newState,
                stop);
          }
          return reset;
        }
        int component = fSystem.componentIndex(lhs);
        if (component >= 0) {
          double[] trial = newState.clone();
          if (fSystem.store(newValue(rhs, rules), trial, component)) {
            System.arraycopy(trial, 0, newState, 0, trial.length);
            return true;
          }
        }
        return false;
      }
      try {
        fEngine.evaluate(F.subst(action, rules));
      } catch (ThrowException tex) {
        if (F.$str(STOP_INTEGRATION).equals(tex.getTag())) {
          stop[0] = true;
        } else {
          throw tex;
        }
      }
      return false;
    }
  }

  /**
   * <code>true</code> if <code>rhs</code> is an explicit expression for a highest derivative, that
   * is if the solver returned something which no longer mentions any of the unknowns.
   */
  private static boolean isExplicit(IExpr rhs, ISymbol[] highest) {
    for (int i = 0; i < highest.length; i++) {
      if (!rhs.isFree(highest[i])) {
        return false;
      }
    }
    return true;
  }

  /**
   * The largest number of equations, linear in the highest derivatives with a constant matrix,
   * which are still solved symbolically. The solution of a larger system grows with the square of
   * its size, so it is solved numerically with the factored matrix instead.
   */
  private static final int MAX_SOLVED_MASS_MATRIX = 4;

  /**
   * The constant coefficients <code>M(j,k)</code> of the highest derivative <code>k</code> in
   * equation <code>j</code>, if every equation is linear in the highest derivatives.
   *
   * @param reduced the equations, as expressions which should be zero, with the highest derivatives
   *        replaced by the symbols <code>highest</code>
   * @return <code>null</code> if an equation isn't linear in them, or a coefficient isn't a
   *         constant
   */
  private static IExpr[][] linearCoefficients(IExpr[] reduced, ISymbol[] highest,
      EvalEngine engine) {
    final int n = highest.length;
    IExpr[][] coefficients = new IExpr[n][n];
    for (int j = 0; j < n; j++) {
      for (int k = 0; k < n; k++) {
        if (reduced[j].isFree(highest[k])) {
          coefficients[j][k] = F.C0;
          continue;
        }
        // the slope of If(x'(t)>1,1,0) is 0, too
        IExpr coefficient = isInSum(reduced[j], highest[k])
            ? engine.evaluate(F.D(reduced[j], highest[k]))
            : F.NIL;
        if (!coefficient.isNumericFunction(true)) {
          return null;
        }
        coefficients[j][k] = coefficient;
      }
    }
    return coefficients;
  }

  /** Whether <code>symbol</code> is only in sums and products, not in a condition or a function. */
  private static boolean isInSum(IExpr expr, ISymbol symbol) {
    return expr.equals(symbol) || expr.isFree(symbol)
        || (expr.isPlus() || expr.isTimes() || expr.isAST(S.Subtract, 3))
            && ((IAST) expr).forAll(x -> isInSum(x, symbol));
  }

  /**
   * Where a highest derivative is in a condition or a function, like <code>x'(t)</code> in
   * <code>y'(t)==If(x'(t)>1,1,0)</code>, replace it by its value if another equation like
   * <code>x'(t)==-x(t)</code> gives it.
   *
   * @param reduced the equations, as expressions which should be zero, with the highest derivatives
   *        replaced by the symbols <code>highest</code>
   */
  private static void useKnownDerivatives(IExpr[] reduced, ISymbol[] highest, EvalEngine engine) {
    final int n = highest.length;
    boolean isChanged = true;
    while (isChanged) {
      isChanged = false;
      for (int k = 0; k < n; k++) {
        final ISymbol symbol = highest[k];
        if (java.util.Arrays.stream(reduced).allMatch(x -> isInSum(x, symbol))) {
          continue;
        }
        IExpr value = F.NIL;
        for (int j = 0; j < n && value.isNIL(); j++) {
          value = onlyDerivative(reduced[j], symbol, highest, engine);
        }
        for (int j = 0; j < n && value.isPresent(); j++) {
          if (!isInSum(reduced[j], symbol)) {
            reduced[j] = F.subst(reduced[j], F.Rule(symbol, value));
            isChanged = true;
          }
        }
      }
    }
  }

  /**
   * The value of a highest derivative which is the only one in an equation, with a number as its
   * factor.
   */
  private static @AllowNIL IExpr onlyDerivative(IExpr reduced, ISymbol symbol, ISymbol[] highest,
      EvalEngine engine) {
    if (reduced.isFree(symbol) || !isInSum(reduced, symbol)
        || java.util.Arrays.stream(highest).anyMatch(x -> x != symbol && !reduced.isFree(x))) {
      return F.NIL;
    }
    IExpr factor = engine.evaluate(F.D(reduced, symbol));
    if (!factor.isNumericFunction(true) || factor.isZero()) {
      return F.NIL;
    }
    IExpr rest = F.subst(reduced, F.Rule(symbol, F.C0));
    return engine.evaluate(F.Divide(F.Negate(rest), factor));
  }

  /**
   * The highest derivative each equation names, if every equation names exactly one and no two
   * the same one.
   *
   * @return the column of the non-zero coefficient of every row, or <code>null</code>
   */
  private static int[] pivots(IExpr[][] coefficients) {
    final int n = coefficients.length;
    int[] pivots = new int[n];
    boolean[] used = new boolean[n];
    for (int j = 0; j < n; j++) {
      pivots[j] = -1;
      for (int k = 0; k < n; k++) {
        if (!coefficients[j][k].isZero()) {
          if (pivots[j] >= 0 || used[k]) {
            return null;
          }
          pivots[j] = k;
        }
      }
      if (pivots[j] < 0) {
        return null;
      }
      used[pivots[j]] = true;
    }
    return pivots;
  }

  /** The index of the only coefficient which isn't zero, or <code>-1</code>. */
  private static int onlyCoefficient(IExpr[] row) {
    int only = -1;
    for (int k = 0; k < row.length; k++) {
      if (!row[k].isZero()) {
        if (only >= 0) {
          return -1;
        }
        only = k;
      }
    }
    return only;
  }

  /** The rules which replace every one of <code>symbols</code> by zero. */
  private static IAST zeroRules(ISymbol[] symbols) {
    return F.mapRange(0, symbols.length, i -> F.Rule(symbols[i], F.C0));
  }

  /**
   * The LU decomposition of the matrix of numbers <code>coefficients</code>.
   *
   * @return <code>null</code> if it is singular, or not a matrix of real numbers
   */
  private static org.hipparchus.linear.DecompositionSolver factorMassMatrix(
      IExpr[][] coefficients) {
    final int n = coefficients.length;
    double[][] matrix = new double[n][n];
    for (int j = 0; j < n; j++) {
      for (int k = 0; k < n; k++) {
        matrix[j][k] = coefficients[j][k].evalfNaN();
        if (!Double.isFinite(matrix[j][k])) {
          return null;
        }
      }
    }
    org.hipparchus.linear.DecompositionSolver solver = new org.hipparchus.linear.LUDecomposition(
        new org.hipparchus.linear.Array2DRowRealMatrix(matrix, false)).getSolver();
    return solver.isNonSingular() ? solver : null;
  }

  /**
   * A curve which <code>n-1</code> algebraic equations <code>g(x)==0</code> leave in the space of
   * the <code>n</code> unknown functions <code>x</code>, together with one differential equation
   * <code>F(x, x')==0</code> which says how fast it is followed.
   *
   * <p>
   * The derivative is a multiple of the tangent <code>T(x)</code> of the curve, the generalized
   * cross product of the gradients of the algebraic equations, whose component <code>i</code> is
   * the determinant of the Jacobian of <code>g</code> with the unit row <code>e_i</code> appended.
   * Unlike a null space vector picked by a decomposition it is a smooth function of the point, so
   * that following <code>s*T(x)</code> with a fixed sign <code>s</code> never turns back. The sign
   * is the one of the derivatives the curve is started with, and the multiple is the root of the
   * differential equation along the tangent closest to the one at the last evaluation.
   */
  private static final class ImplicitCurve {
    /** The number of functions. */
    private final int fDimension;
    /**
     * The symbols which stand for the values of the functions, those for their derivatives and the
     * independent variable, in the order of the numbers of a point.
     */
    private final ISymbol[] fVariables;
    /** The algebraic equations, as expressions in the values which should be zero. */
    private final PointFunction[] fConstraints;
    /** The partial derivatives of the constraints by the values. */
    private final PointFunction[][] fGradients;
    /** The differential equation, as an expression which should be zero. */
    private final PointFunction fSpeedEquation;

    /** The direction the tangent is followed in, <code>1</code> or <code>-1</code>. */
    private double fSign = 1.0;
    /** The multiple of the tangent at the start, where each integration begins its search. */
    double initialSpeed = 0.0;

    private ImplicitCurve(ISymbol timeVar, ISymbol[] values, ISymbol[] derivatives,
        IExpr[] constraints, IExpr[][] gradients, IExpr speedEquation, EvalEngine engine) {
      final int n = values.length;
      this.fDimension = n;
      this.fVariables = java.util.Arrays.copyOf(values, 2 * n + 1);
      System.arraycopy(derivatives, 0, fVariables, n, n);
      fVariables[2 * n] = timeVar;
      this.fConstraints = new PointFunction[constraints.length];
      this.fGradients = new PointFunction[constraints.length][n];
      for (int k = 0; k < constraints.length; k++) {
        fConstraints[k] = new PointFunction(constraints[k], engine);
        for (int j = 0; j < n; j++) {
          fGradients[k][j] = new PointFunction(gradients[k][j], engine);
        }
      }
      this.fSpeedEquation = new PointFunction(speedEquation, engine);
    }

    /**
     * An expression in {@link #fVariables}, evaluated in machine number operations where it can be
     * translated into them and has a finite real value, and by the evaluation engine elsewhere.
     */
    private final class PointFunction {
      private final IExpr fExpr;
      /** <code>null</code> if the expression couldn't be translated */
      private final MachineExpression fMachine;

      PointFunction(IExpr expr, EvalEngine engine) {
        fExpr = expr;
        fMachine = MachineExpression.compile(expr, fVariables, engine);
      }

      double value(double[] point, EvalEngine engine) {
        final double value = fMachine != null ? fMachine.value(point) : Double.NaN;
        if (!Double.isNaN(value)) {
          return value;
        }
        IASTAppendable rules = F.ListAlloc(point.length);
        for (int i = 0; i < point.length; i++) {
          rules.append(F.Rule(fVariables[i], F.num(point[i])));
        }
        return engine.evalN(F.subst(fExpr, rules)).evalfNaN();
      }
    }

    /**
     * @param reduced the first order equations, with the derivatives replaced by the symbols
     *        <code>highest</code>; all but one are algebraic
     * @return <code>null</code> if the algebraic equations depend on the independent variable
     */
    static ImplicitCurve create(IExpr[] reduced, ISymbol[] functions, ISymbol[] highest,
        ISymbol timeVar, EvalEngine engine) {
      final int n = functions.length;
      ISymbol[] values = new ISymbol[n];
      IASTAppendable valueRules = F.ListAlloc(n);
      for (int j = 0; j < n; j++) {
        values[j] = F.Dummy("NDSolve$" + functions[j].getSymbolName() + "$0");
        valueRules.append(F.Rule(F.unaryAST1(functions[j], timeVar), values[j]));
      }
      IExpr[] constraints = new IExpr[n - 1];
      IExpr speedEquation = F.NIL;
      int i = 0;
      for (IExpr equation : reduced) {
        IExpr expr = F.subst(equation, valueRules);
        if (isExplicit(expr, highest)) {
          if (!expr.isFree(timeVar)) {
            // a moving curve: its tangent alone doesn't give the derivative
            return null;
          }
          constraints[i++] = expr;
        } else {
          speedEquation = expr;
        }
      }
      for (IExpr expr : constraints) {
        for (ISymbol function : functions) {
          if (!expr.isFree(function)) {
            // a function which isn't evaluated at the independent variable
            return null;
          }
        }
      }
      IExpr[][] gradients = new IExpr[n - 1][n];
      for (int k = 0; k < n - 1; k++) {
        for (int j = 0; j < n; j++) {
          gradients[k][j] = engine.evaluate(F.D(constraints[k], values[j]));
        }
      }
      return new ImplicitCurve(timeVar, values, highest, constraints, gradients, speedEquation,
          engine);
    }

    /**
     * Prepare the curve to be followed from <code>state</code>, which is moved onto it if it is
     * slightly off.
     *
     * @param derivatives the derivatives the curve starts with, {@link Double#NaN} where they are
     *        not given
     * @return <code>false</code> if the curve has no tangent at the start, or the differential
     *         equation no root along it
     */
    boolean start(double t, double[] state, double[] derivatives, EvalEngine engine) {
      if (!project(state, engine)) {
        return false;
      }
      double[] tangent = tangent(t, state, engine);
      double along = 0.0;
      double norm = 0.0;
      double givenNorm = 0.0;
      for (int j = 0; j < tangent.length; j++) {
        norm += tangent[j] * tangent[j];
        if (!Double.isNaN(derivatives[j])) {
          along += derivatives[j] * tangent[j];
          givenNorm += tangent[j] * tangent[j];
        }
      }
      if (!(norm > 0.0)) {
        return false;
      }
      fSign = along < 0.0 ? -1.0 : 1.0;
      double guess = (along != 0.0 && givenNorm > 0.0) ? Math.abs(along) / givenNorm
          : 1.0 / Math.sqrt(norm);
      try {
        initialSpeed = speed(t, state, tangent, guess, engine);
      } catch (MathRuntimeException mre) {
        return false;
      }
      return true;
    }

    /**
     * The derivative of the state at <code>t</code>.
     *
     * @param speed the multiple of the tangent at the last evaluation, where the search starts;
     *        receives the new one
     */
    double[] derivatives(double t, double[] state, double[] speed, EvalEngine engine) {
      // the machine number evaluation doesn't reach the evaluation engine
      engine.checkTimeLimit();
      double[] tangent = tangent(t, state, engine);
      speed[0] = speed(t, state, tangent, speed[0], engine);
      double[] result = new double[tangent.length];
      for (int j = 0; j < result.length; j++) {
        result[j] = speed[0] * fSign * tangent[j];
      }
      return result;
    }

    /** The numbers for {@link #fVariables}, with derivatives of zero. */
    private double[] point(double t, double[] state) {
      double[] point = java.util.Arrays.copyOf(state, 2 * fDimension + 1);
      java.util.Arrays.fill(point, fDimension, 2 * fDimension, 0.0);
      point[2 * fDimension] = t;
      return point;
    }

    private double[][] jacobian(double[] point, EvalEngine engine) {
      double[][] jacobian = new double[fGradients.length][fDimension];
      for (int k = 0; k < jacobian.length; k++) {
        for (int j = 0; j < fDimension; j++) {
          jacobian[k][j] = fGradients[k][j].value(point, engine);
        }
      }
      return jacobian;
    }

    /** The generalized cross product of the gradients of the constraints. */
    private double[] tangent(double t, double[] state, EvalEngine engine) {
      final int n = fDimension;
      double[][] jacobian = jacobian(point(t, state), engine);
      double[] tangent = new double[n];
      double[][] square = new double[n][];
      for (int k = 0; k < n - 1; k++) {
        square[k] = jacobian[k];
      }
      for (int i = 0; i < n; i++) {
        double[] unit = new double[n];
        unit[i] = 1.0;
        square[n - 1] = unit;
        tangent[i] = new org.hipparchus.linear.LUDecomposition(
            new org.hipparchus.linear.Array2DRowRealMatrix(square, true)).getDeterminant();
      }
      return tangent;
    }

    /**
     * The root <code>c</code> of the differential equation with the derivatives
     * <code>c*sign*tangent</code> closest to <code>guess</code>, by Newton's method.
     */
    private double speed(double t, double[] state, double[] tangent, double guess,
        EvalEngine engine) {
      double c = guess;
      final double[] point = point(t, state);
      double residual = speedResidual(point, tangent, c, engine);
      for (int iteration = 0; iteration < 50; iteration++) {
        if (residual == 0.0) {
          return c;
        }
        final double h = 1.0e-7 * Math.max(1.0, Math.abs(c));
        final double slope = (speedResidual(point, tangent, c + h, engine) - residual) / h;
        final double step = residual / slope;
        if (!Double.isFinite(step)) {
          break;
        }
        c -= step;
        residual = speedResidual(point, tangent, c, engine);
        if (Math.abs(step) <= 1.0e-14 * Math.max(1.0, Math.abs(c))) {
          return c;
        }
      }
      throw new org.hipparchus.exception.MathIllegalStateException(
          org.hipparchus.exception.LocalizedCoreFormats.CONVERGENCE_FAILED);
    }

    /** @param point receives the derivatives <code>c*sign*tangent</code> */
    private double speedResidual(double[] point, double[] tangent, double c, EvalEngine engine) {
      for (int j = 0; j < tangent.length; j++) {
        point[fDimension + j] = c * fSign * tangent[j];
      }
      return fSpeedEquation.value(point, engine);
    }

    /**
     * Move <code>state</code> onto the curve by Gauss-Newton steps, the shortest steps which make
     * the linearized constraints hold.
     *
     * @return <code>false</code> if it could not be moved onto it
     */
    private boolean project(double[] state, EvalEngine engine) {
      final int m = fConstraints.length;
      double scale = 1.0;
      for (double value : state) {
        scale = Math.max(scale, Math.abs(value));
      }
      for (int iteration = 0; iteration < 20; iteration++) {
        final double[] point = point(0.0, state);
        double[] residual = new double[m];
        double norm = 0.0;
        for (int k = 0; k < m; k++) {
          residual[k] = fConstraints[k].value(point, engine);
          norm = Math.max(norm, Math.abs(residual[k]));
        }
        if (!Double.isFinite(norm)) {
          return false;
        }
        if (norm <= 1.0e-14 * scale) {
          return true;
        }
        org.hipparchus.linear.RealMatrix jacobian =
            new org.hipparchus.linear.Array2DRowRealMatrix(jacobian(point, engine), false);
        try {
          double[] multipliers = new org.hipparchus.linear.LUDecomposition(
              jacobian.multiplyTransposed(jacobian)).getSolver()
                  .solve(new org.hipparchus.linear.ArrayRealVector(residual, false)).toArray();
          double[] step = jacobian.transpose().operate(multipliers);
          for (int j = 0; j < state.length; j++) {
            state[j] -= step[j];
          }
        } catch (MathRuntimeException mre) {
          return false;
        }
      }
      return false;
    }
  }

  /**
   * Locate the application of a dependent function in an initial condition, e.g. <code>y'(0)</code>
   * in <code>-1+y'(0)</code>.
   *
   * @param expr the initial condition
   * @param functions the dependent function symbols
   * @return the application, or {@link F#NIL} if the condition does not contain exactly one
   */
  private static IExpr findApplication(IExpr expr, ISymbol[] functions) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    if (applicationIndex(expr, functions, new int[1]) >= 0) {
      return expr;
    }
    IAST ast = (IAST) expr;
    IExpr found = F.NIL;
    for (int i = 0; i < ast.size(); i++) {
      IExpr temp = findApplication(ast.get(i), functions);
      if (temp.isPresent()) {
        if (found.isPresent() && !found.equals(temp)) {
          // more than one unknown - not an initial condition this solver can read
          return F.NIL;
        }
        found = temp;
      }
    }
    return found;
  }

  /**
   * Conditions which refer to more than one value, <code>PD(0) == 1 - PB(0)</code>, are solved
   * together with the others as one algebraic system for all the values they mention, and are
   * replaced by one condition per value.
   *
   * @param conditions the conditions, as expressions which should be zero
   * @param functions the dependent function symbols
   * @return <code>conditions</code> itself if every condition names a single value or the system
   *         has no numeric solution
   */
  private static IASTAppendable decoupleConditions(IASTAppendable conditions, ISymbol[] functions,
      EvalEngine engine) {
    java.util.Set<IExpr> applications = new java.util.LinkedHashSet<IExpr>();
    boolean coupled = false;
    for (IExpr condition : conditions) {
      java.util.Set<IExpr> found = new java.util.LinkedHashSet<IExpr>();
      collectApplications(condition, functions, found);
      coupled |= found.size() > 1;
      applications.addAll(found);
    }
    if (!coupled) {
      return conditions;
    }
    IASTAppendable unknowns = F.ListAlloc(applications.size());
    IASTAppendable toUnknowns = F.ListAlloc(applications.size());
    for (IExpr application : applications) {
      // distinct names: the solver tells the unknowns apart by them
      ISymbol unknown = F.Dummy("NDSolve$value" + unknowns.size());
      unknowns.append(unknown);
      toUnknowns.append(F.Rule(application, unknown));
    }
    IASTAppendable system = F.ListAlloc(conditions.argSize());
    for (IExpr condition : conditions) {
      system.append(F.Equal(F.subst(condition, toUnknowns), F.C0));
    }
    IAST rules = SolveUtils.firstSolutionRules(engine.evalQuiet(F.SolveDistinct(system, unknowns)));
    if (rules.isNIL()) {
      return conditions;
    }
    IASTAppendable result = F.ListAlloc(applications.size());
    int i = 1;
    for (IExpr application : applications) {
      IExpr value = engine.evalN(F.subst(unknowns.get(i++), rules));
      if (!value.isReal()) {
        // not determined by the conditions
        return conditions;
      }
      result.append(F.Subtract(application, value));
    }
    return result;
  }

  /** Collect the distinct applications of the dependent functions in <code>expr</code>. */
  private static void collectApplications(IExpr expr, ISymbol[] functions,
      java.util.Set<IExpr> applications) {
    if (!expr.isAST()) {
      return;
    }
    if (applicationIndex(expr, functions, new int[1]) >= 0) {
      applications.add(expr);
      return;
    }
    for (IExpr arg : (IAST) expr) {
      collectApplications(arg, functions, applications);
    }
  }

  /**
   * The index of the dependent function applied in <code>expr</code>.
   *
   * @param expr the candidate expression, e.g. <code>y'(0)</code>
   * @param functions the dependent function symbols
   * @param derivativeOrder receives the derivative order of the application
   * @return the index in <code>functions</code>, or <code>-1</code> if this is not an application
   *         of one of them
   */
  private static int applicationIndex(IExpr expr, ISymbol[] functions, int[] derivativeOrder) {
    if (!expr.isAST1()) {
      return -1;
    }
    IAST[] deriveExpr = expr.isDerivativeAST1();
    if (deriveExpr != null) {
      int order = ODEUtils.derivativeOrder(deriveExpr);
      if (order < 0) {
        return -1;
      }
      IExpr function = deriveExpr[1].arg1();
      for (int i = 0; i < functions.length; i++) {
        if (functions[i].equals(function)) {
          derivativeOrder[0] = order;
          return i;
        }
      }
      return -1;
    }
    for (int i = 0; i < functions.length; i++) {
      if (functions[i].equals(expr.head())) {
        derivativeOrder[0] = 0;
        return i;
      }
    }
    return -1;
  }

  /**
   * Solve an initial condition for the value of the function application it constrains. Going
   * through the solver rather than reading off a term keeps conditions such as
   * <code>y(0)==-ArcCos(31/40)</code>, whose value is only a number after a numeric evaluation, on
   * the same path as <code>y(0)==1</code>.
   *
   * @param condition the initial condition, as an expression which should be zero
   * @param application the function application it constrains, e.g. <code>y(0)</code>
   * @param engine the evaluation engine
   * @return the value, or {@link Double#NaN} if it is not a number
   */
  private static double conditionValue(IExpr condition, IExpr application, EvalEngine engine) {
    IExpr value = conditionNumber(condition, application, engine);
    return value.isReal() ? value.evalf() : Double.NaN;
  }

  /**
   * The value of {@link #conditionValue(IExpr, IExpr, EvalEngine)}, which may be a complex number.
   *
   * @return the numeric value, or {@link F#NIL} if it is not a number
   */
  private static IExpr conditionNumber(IExpr condition, IExpr application, EvalEngine engine) {
    return finiteNumber(conditionExpression(condition, application, engine), engine);
  }

  /** The value of {@link #conditionNumber} before it is made a number, or {@link F#NIL}. */
  private static @AllowNIL IExpr conditionExpression(IExpr condition, IExpr application,
      EvalEngine engine) {
    ISymbol unknown = F.Dummy("NDSolve$value");
    IExpr solution = engine.evaluate(
        F.SolveDistinct(F.List(F.Equal(F.subst(condition, F.List(F.Rule(application, unknown))), F.C0)),
            F.List(unknown)));
    IAST rules = SolveUtils.firstSolutionRules(solution);
    return rules.isNIL() ? F.NIL : F.subst(unknown, rules);
  }

  /** The numeric value of <code>expr</code>, or {@link F#NIL} if it isn't a finite number. */
  private static @AllowNIL IExpr finiteNumber(IExpr expr, EvalEngine engine) {
    if (expr.isNIL()) {
      return F.NIL;
    }
    IExpr value = engine.evalN(expr);
    if (value.isReal() || value.isNumber()) {
      double re = value.isReal() ? value.evalf() : value.evalfc().getReal();
      double im = value.isReal() ? 0.0 : value.evalfc().getImaginary();
      return Double.isFinite(re) && Double.isFinite(im) ? value : F.NIL;
    }
    return F.NIL;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // three arguments plus any trailing options
    return IFunctionEvaluator.ARGS_3_INFINITY;
  }
}
