package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.LUDecomposition;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.hipparchus.ode.AbstractIntegrator;
import org.hipparchus.ode.EquationsMapper;
import org.hipparchus.ode.ExpandableODE;
import org.hipparchus.ode.LocalizedODEFormats;
import org.hipparchus.ode.ODEState;
import org.hipparchus.ode.ODEStateAndDerivative;
import org.hipparchus.ode.nonstiff.ButcherArrayProvider;
import org.hipparchus.ode.nonstiff.ClassicalRungeKuttaIntegrator;
import org.hipparchus.ode.nonstiff.DormandPrince54Integrator;
import org.hipparchus.ode.nonstiff.DormandPrince853Integrator;
import org.hipparchus.ode.nonstiff.EulerIntegrator;
import org.hipparchus.ode.nonstiff.MidpointIntegrator;
import org.hipparchus.ode.sampling.AbstractODEStateInterpolator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reflection.system.NDSolve.FirstODE;
import org.matheclipse.core.reflection.system.NDSolve.FirstOrderSystem;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * One-step methods which are built of simpler ones, and which keep a property of the solution that
 * other methods lose slowly: the symplectic form of a Hamiltonian system, given invariants, or the
 * orthogonality of a matrix.
 *
 * <p>
 * A method is a {@link StepMap}, the numerical flow over one step. The step size is constant if
 * <code>StartingStepSize</code> is given. Otherwise it is controlled by comparing a step with two
 * steps of half its size; a symplectic method, which needs steps of one size, takes the size this
 * gives at the start.
 */
final class NDSolveOneStep {

  /** The numerical flow of a one-step method. */
  abstract static class StepMap {
    /** The order of the method. */
    final int order;

    StepMap(int order) {
      this.order = order;
    }

    /** The state at <code>t+h</code> for the state <code>y</code> at <code>t</code>. */
    abstract double[] step(Field f, double t, double[] y, double h);
  }

  /** The right hand sides. */
  interface Field {
    double[] at(double t, double[] y);
  }

  private NDSolveOneStep() {}

  // ---- the methods ------------------------------------------------------------------------------

  /** An explicit Runge-Kutta method. */
  private static final class RungeKutta extends StepMap {
    private final double[][] fA;
    private final double[] fB, fC;

    RungeKutta(ButcherArrayProvider arrays, int order) {
      super(order);
      fA = arrays.getA();
      fB = arrays.getB();
      fC = arrays.getC();
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      final double[][] k = new double[fB.length][];
      k[0] = f.at(t, y);
      for (int s = 1; s < k.length; s++) {
        final double[] stage = y.clone();
        for (int l = 0; l < s; l++) {
          add(stage, h * fA[s - 1][l], k[l]);
        }
        k[s] = f.at(t + fC[s - 1] * h, stage);
      }
      final double[] result = y.clone();
      for (int s = 0; s < k.length; s++) {
        add(result, h * fB[s], k[s]);
      }
      return result;
    }
  }

  private static StepMap rungeKutta(int order) {
    if (order == 1) {
      return new RungeKutta(new EulerIntegrator(1.0), 1);
    }
    if (order == 2) {
      return new RungeKutta(new MidpointIntegrator(1.0), 2);
    }
    if (order == 3 || order == 4) {
      return new RungeKutta(new ClassicalRungeKuttaIntegrator(1.0), 4);
    }
    if (order == 5) {
      return new RungeKutta(new DormandPrince54Integrator(1.0, 1.0, 1.0, 1.0), 5);
    }
    return new RungeKutta(new DormandPrince853Integrator(1.0, 1.0, 1.0, 1.0), 8);
  }

  /** Two half steps of the midpoint rule after a half step of Euler, and the smoothing step. */
  private static final class ModifiedMidpoint extends StepMap {
    ModifiedMidpoint() {
      super(2);
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      final double[] middle = y.clone();
      add(middle, 0.5 * h, f.at(t, y));
      final double[] end = y.clone();
      add(end, h, f.at(t + 0.5 * h, middle));
      final double[] slope = f.at(t + h, end);
      final double[] result = new double[y.length];
      for (int i = 0; i < y.length; i++) {
        result[i] = 0.5 * (middle[i] + end[i] + 0.5 * h * slope[i]);
      }
      return result;
    }
  }

  /**
   * A symplectic partitioned Runge-Kutta method: the momenta and the positions are advanced in
   * turn, each with the rates at the current values of the others.
   */
  private static final class Symplectic extends StepMap {
    private final boolean[] fPosition;
    private final double[] fKicks, fDrifts;

    Symplectic(boolean[] position, double[] kicks, double[] drifts, int order) {
      super(order);
      fPosition = position;
      fKicks = kicks;
      fDrifts = drifts;
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      final double[] result = y.clone();
      double time = t;
      for (int s = 0; s < fKicks.length; s++) {
        advance(result, f.at(time, result), fKicks[s] * h, false);
        if (fDrifts[s] != 0.0) {
          advance(result, f.at(time, result), fDrifts[s] * h, true);
          time += fDrifts[s] * h;
        }
      }
      return result;
    }

    private void advance(double[] y, double[] rate, double h, boolean position) {
      for (int i = 0; i < y.length; i++) {
        if (fPosition[i] == position) {
          y[i] += h * rate[i];
        }
      }
    }
  }

  /** Methods one after the other, each over a part of the step. */
  private static final class Composition extends StepMap {
    private final StepMap[] fMaps;
    private final double[] fParts;

    Composition(StepMap[] maps, double[] parts, int order) {
      super(order);
      fMaps = maps;
      fParts = parts;
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      double[] result = y;
      double time = t;
      for (int s = 0; s < fParts.length; s++) {
        result = fMaps[s % fMaps.length].step(f, time, result, fParts[s] * h);
        time += fParts[s] * h;
      }
      return result;
    }
  }

  /**
   * The flows of the parts of the right hand sides one after the other. The time of every part runs
   * on its own.
   */
  private static final class Splitting extends StepMap {
    private final StepMap[] fMaps;
    private final Field[] fFields;
    private final double[] fParts;

    Splitting(StepMap[] maps, Field[] fields, double[] parts, int order) {
      super(order);
      fMaps = maps;
      fFields = fields;
      fParts = parts;
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      double[] result = y;
      final double[] times = new double[fFields.length];
      Arrays.fill(times, t);
      for (int s = 0; s < fParts.length; s++) {
        final int k = s % fFields.length;
        result = fMaps[k].step(fFields[k], times[k], result, fParts[s] * h);
        times[k] += fParts[s] * h;
      }
      return result;
    }
  }

  /** A step and two steps of half its size, extrapolated to a step size of zero. */
  private static final class DoubleStep extends StepMap {
    private final StepMap fMap;
    private final boolean fExtrapolate;

    DoubleStep(StepMap map, boolean extrapolate) {
      super(extrapolate ? map.order + 1 : map.order);
      fMap = map;
      fExtrapolate = extrapolate;
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      final double[] half = fMap.step(f, t, y, 0.5 * h);
      final double[] result = fMap.step(f, t + 0.5 * h, half, 0.5 * h);
      if (fExtrapolate) {
        final double[] whole = fMap.step(f, t, y, h);
        final double factor = 1.0 / (Math.pow(2.0, fMap.order) - 1.0);
        for (int i = 0; i < y.length; i++) {
          result[i] += factor * (result[i] - whole[i]);
        }
      }
      return result;
    }
  }

  /** The exact flow of the system linearised at the start of the step. */
  private static final class LocallyExact extends StepMap {
    private final RosenbrockIntegrator.Jacobian fJacobian;

    LocallyExact(RosenbrockIntegrator.Jacobian jacobian) {
      super(2);
      fJacobian = jacobian;
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      final int n = y.length;
      final double[][] dfdy = new double[n][n];
      final double[] dfdt = new double[n];
      final double[] f0 = f.at(t, y);
      if (fJacobian == null || !fJacobian.compute(t, y, dfdy, dfdt)) {
        differences(f, t, y, f0, dfdy, dfdt);
      }
      // u' == J.u+dfdt*s+f0, s' == 1 from zero, as a linear homogeneous system
      final double[][] matrix = new double[n + 2][n + 2];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          matrix[i][j] = h * dfdy[i][j];
        }
        matrix[i][n] = h * h * dfdt[i];
        matrix[i][n + 1] = h * f0[i];
      }
      matrix[n][n + 1] = 1.0;
      final RealMatrix flow =
          MatrixUtils.matrixExponential(new Array2DRowRealMatrix(matrix, false));
      final double[] result = y.clone();
      for (int i = 0; i < n; i++) {
        result[i] += flow.getEntry(i, n + 1);
      }
      return result;
    }

    private static void differences(Field f, double t, double[] y, double[] f0, double[][] dfdy,
        double[] dfdt) {
      final double root = Math.cbrt(Math.ulp(1.0));
      for (int j = 0; j <= y.length; j++) {
        final boolean time = j == y.length;
        final double delta = root * Math.max(1.0, Math.abs(time ? t : y[j]));
        final double[] up = y.clone();
        final double[] down = y.clone();
        if (!time) {
          up[j] += delta;
          down[j] -= delta;
        }
        final double[] fUp = f.at(time ? t + delta : t, up);
        final double[] fDown = f.at(time ? t - delta : t, down);
        for (int i = 0; i < y.length; i++) {
          final double slope = (fUp[i] - fDown[i]) / (2.0 * delta);
          if (time) {
            dfdt[i] = slope;
          } else {
            dfdy[i][j] = slope;
          }
        }
      }
    }
  }

  /** A method whose steps are followed by the projection to the given invariants. */
  private static final class Projection extends StepMap {
    private final StepMap fMap;
    private final FirstOrderSystem fSystem;
    private final EvalEngine fEngine;
    private final IExpr[] fInvariants;
    private final IExpr[][] fGradients;
    private final double[] fValues;
    private final int fMaxIterations;

    Projection(StepMap map, IAST invariants, int maxIterations, FirstOrderSystem system,
        EvalEngine engine) {
      super(map.order);
      fMap = map;
      fSystem = system;
      fEngine = engine;
      fMaxIterations = maxIterations;
      final int n = system.dimension();
      final IASTAppendable toValues = F.ListAlloc(n);
      final IASTAppendable fromValues = F.ListAlloc(n);
      final ISymbol[] symbols = new ISymbol[n];
      for (int i = 0; i < n; i++) {
        symbols[i] = F.Dummy("NDSolve$v" + i);
        toValues.append(F.Rule(system.stateExpressions[i], symbols[i]));
        fromValues.append(F.Rule(symbols[i], system.stateExpressions[i]));
      }
      fInvariants = invariants.toArray(1);
      fGradients = new IExpr[fInvariants.length][n];
      for (int k = 0; k < fInvariants.length; k++) {
        final IExpr invariant = F.subst(fInvariants[k], toValues);
        for (int i = 0; i < n; i++) {
          fGradients[k][i] = F.subst(engine.evaluate(F.D(invariant, symbols[i])), fromValues);
        }
      }
      fValues = values(system.t0, system.initialState);
      for (double value : fValues) {
        if (!Double.isFinite(value)) {
          throw new ArgumentTypeException(
              "the \"Invariants\" " + invariants + " have no numeric values");
        }
      }
    }

    private double[] values(double t, double[] y) {
      final IAST rules = fSystem.substitutions(t, y);
      final double[] result = new double[fInvariants.length];
      for (int k = 0; k < result.length; k++) {
        result[k] = fEngine.evalN(F.subst(fInvariants[k], rules)).evalfNaN();
      }
      return result;
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      final double[] result = fMap.step(f, t, y, h);
      final int m = fInvariants.length;
      final int n = y.length;
      double[][] gradient = null;
      LUDecomposition normal = null;
      for (int iteration = 0; iteration < fMaxIterations; iteration++) {
        final double[] residual = values(t + h, result);
        double norm = 0.0;
        for (int k = 0; k < m; k++) {
          residual[k] -= fValues[k];
          norm = Math.max(norm, Math.abs(residual[k]) / Math.max(1.0, Math.abs(fValues[k])));
        }
        if (!(norm > 1.0e-15)) {
          break;
        }
        if (gradient == null) {
          final IAST rules = fSystem.substitutions(t + h, result);
          gradient = new double[m][n];
          for (int k = 0; k < m; k++) {
            for (int i = 0; i < n; i++) {
              gradient[k][i] = fEngine.evalN(F.subst(fGradients[k][i], rules)).evalfNaN();
            }
          }
          final RealMatrix g = new Array2DRowRealMatrix(gradient, false);
          normal = new LUDecomposition(g.multiplyTransposed(g));
          if (!normal.getSolver().isNonSingular()) {
            // the invariants don't depend on the state here
            break;
          }
        }
        final double[] multipliers =
            normal.getSolver().solve(new ArrayRealVector(residual, false)).toArray();
        for (int k = 0; k < m; k++) {
          add(result, -multipliers[k], gradient[k]);
        }
      }
      return result;
    }
  }

  /** A method whose steps are followed by the projection to the nearest orthonormal matrices. */
  private static final class OrthogonalProjection extends StepMap {
    private final StepMap fMap;
    /** Where the matrices start in the state, and their numbers of rows and columns. */
    private final List<int[]> fMatrices;

    OrthogonalProjection(StepMap map, List<int[]> matrices) {
      super(map.order);
      fMap = map;
      fMatrices = matrices;
    }

    @Override
    double[] step(Field f, double t, double[] y, double h) {
      final double[] result = fMap.step(f, t, y, h);
      for (int[] matrix : fMatrices) {
        final int rows = matrix[1];
        final int columns = matrix[2];
        final double[][] entries = new double[rows][columns];
        for (int i = 0; i < rows; i++) {
          System.arraycopy(result, matrix[0] + i * columns, entries[i], 0, columns);
        }
        final SingularValueDecomposition svd =
            new SingularValueDecomposition(new Array2DRowRealMatrix(entries, false));
        final RealMatrix polar = svd.getU().multiply(svd.getVT());
        for (int i = 0; i < rows; i++) {
          System.arraycopy(polar.getRow(i), 0, result, matrix[0] + i * columns, columns);
        }
      }
      return result;
    }
  }

  private static void add(double[] y, double factor, double[] x) {
    for (int i = 0; i < y.length; i++) {
      y[i] += factor * x[i];
    }
  }

  // ---- the coefficients -------------------------------------------------------------------------

  /**
   * The first half, up to the middle one, of the parts of a step with which a symmetric method of
   * order 2 is composed to a method of order 6, 8 and 10; M. Sofroniou and G. Spaletta, Derivation
   * of symmetric composition constants for symmetric integrators, 2005.
   */
  private static final double[] COMPOSITION_6 = { //
      0.2137558394587825455, 0.1832938140742571391, 0.1769281947309894379,
      -0.443290826811702158, 0.1172856043286593538, 0.5040547484380273640};
  private static final double[] COMPOSITION_8 = { //
      0.1023699769191967721, 0.1519371954212415004, -0.257585007988004197,
      0.2220728090735962774, 0.1442807910927285716, 0.4590241279145425304,
      -0.350879810350093462, 0.1263296938892367436, 0.1495114356872198860,
      -0.494122423319329244};
  private static final double[] COMPOSITION_10 = { //
      0.0787957225216864192, 0.3130961034151085277, 0.0279183832350780661,
      -0.229592841593907094, 0.1309620610771648631, -0.269733405654510714,
      0.0749733431558914356, 0.1119934239998102048, 0.3661334495462267511,
      -0.399105630136035897, 0.1030873985274710773, 0.4114308739558902378,
      -0.004866360583135261, -0.392033353708639906, 0.0519425029624496470,
      0.0506650907599244963, 0.0496743706397298790, 0.0493177357595945379};

  /** The coefficients of the method of order 3 by R. D. Ruth, 1983. */
  private static final double[] KICKS_3 =
      {0.26833009578175992496, -0.18799161879915978201, 0.91966152301739985705};
  private static final double[] DRIFTS_3 =
      {0.91966152301739985705, -0.18799161879915978201, 0.26833009578175992496};

  /**
   * The parts of a step with which a symmetric method of order 2 is composed to one of order
   * <code>order</code>.
   *
   * @return <code>null</code> if there are none
   */
  private static double[] compositionParts(int order) {
    switch (order) {
      case 2:
        return new double[] {1.0};
      case 4:
        final double g = 1.0 / (4.0 - Math.cbrt(4.0));
        return new double[] {g, g, 1.0 - 4.0 * g, g, g};
      case 6:
        return mirrored(COMPOSITION_6);
      case 8:
        return mirrored(COMPOSITION_8);
      case 10:
        return mirrored(COMPOSITION_10);
      default:
        return null;
    }
  }

  private static double[] mirrored(double[] half) {
    final double[] result = new double[2 * half.length - 1];
    for (int i = 0; i < half.length; i++) {
      result[i] = half[i];
      result[result.length - 1 - i] = half[i];
    }
    return result;
  }

  private static StepMap symplectic(boolean[] position, int order) {
    if (order == 1) {
      return new Symplectic(position, new double[] {1.0}, new double[] {1.0}, 1);
    }
    if (order == 3) {
      return new Symplectic(position, KICKS_3, DRIFTS_3, 3);
    }
    final double[] parts = compositionParts(order);
    if (parts == null) {
      throw new ArgumentTypeException(
          "the \"DifferenceOrder\" of \"SymplecticPartitionedRungeKutta\" is 1, 2, 3, 4, 6, 8 or 10");
    }
    // the half kicks at the end of one part and at the start of the next one are one kick
    final double[] kicks = new double[parts.length + 1];
    for (int i = 0; i < parts.length; i++) {
      kicks[i] += 0.5 * parts[i];
      kicks[i + 1] += 0.5 * parts[i];
    }
    return new Symplectic(position, kicks, Arrays.copyOf(parts, kicks.length), order);
  }

  // ---- the Method option ------------------------------------------------------------------------

  /** The names of the methods which are built here. */
  static boolean isMethod(String name) {
    return allowedOptions(name) != null && !isRungeKutta(name);
  }

  /** The methods which are named here only as a part of another one. */
  private static boolean isRungeKutta(String name) {
    return "ExplicitRungeKutta".equals(name) || "ExplicitEuler".equals(name)
        || "ExplicitMidpoint".equals(name);
  }

  private static List<String> allowedOptions(String name) {
    switch (name) {
      case "ExplicitEuler":
      case "ExplicitMidpoint":
      case "ExplicitModifiedMidpoint":
      case "LocallyExact":
        return List.of();
      case "ExplicitRungeKutta":
        return List.of("DifferenceOrder");
      case "SymplecticPartitionedRungeKutta":
        return List.of("DifferenceOrder", "PositionVariables");
      case "DoubleStep":
        return List.of("Method", "LocalExtrapolation");
      case "Composition":
        return List.of("Method", "DifferenceOrder", "Coefficients");
      case "Splitting":
        return List.of("Method", "DifferenceOrder", "Coefficients", "Equations");
      case "Projection":
        return List.of("Method", "Invariants", "MaxIterations");
      case "OrthogonalProjection":
        return List.of("Method", "Dimensions", "MaxIterations", "IterationSafetyFactor");
      default:
        return null;
    }
  }

  /** The name of a method given as a string or as a list which starts with one. */
  static String name(IExpr method) {
    final IExpr name = method.isList() && method.argSize() > 0 ? method.first() : method;
    return name.isString() ? name.toString() : "";
  }

  private static IExpr option(IExpr method, String name) {
    if (method.isList()) {
      for (IExpr entry : (IAST) method) {
        if (entry.isRuleAST() && name.equals(entry.first().toString())) {
          return entry.second().isAutomatic() ? F.NIL : entry.second();
        }
      }
    }
    return F.NIL;
  }

  /**
   * The part of <code>method</code> which isn't a known method or option.
   *
   * @return {@link F#NIL} if there is none
   */
  static @org.matheclipse.core.annotation.AllowNIL IExpr unknownPart(IExpr method) {
    final List<String> allowed = allowedOptions(name(method));
    if (allowed == null) {
      return method;
    }
    if (method.isList()) {
      for (int i = 2; i < method.size(); i++) {
        final IExpr entry = ((IAST) method).get(i);
        if (!entry.isRuleAST() || !allowed.contains(entry.first().toString())) {
          return entry;
        }
      }
    }
    for (IExpr part : methods(method)) {
      final IExpr unknown = unknownPart(part);
      if (unknown.isPresent()) {
        return unknown;
      }
    }
    return F.NIL;
  }

  /** The values of the option <code>"Method"</code>: one method, or a list of them. */
  private static List<IExpr> methods(IExpr method) {
    final List<IExpr> result = new ArrayList<IExpr>();
    final IExpr value = option(method, "Method");
    if (value.isPresent()) {
      final boolean several =
          value.isList() && ("Composition".equals(name(method)) || "Splitting".equals(name(method)))
              && (value.argSize() < 2 || !((IAST) value).get(2).isRuleAST());
      if (several) {
        for (IExpr entry : (IAST) value) {
          result.add(entry);
        }
      } else {
        result.add(value);
      }
    }
    return result;
  }

  /** The method <code>method</code> for a system. */
  static StepMap create(IExpr method, FirstOrderSystem system, EvalEngine engine) {
    final IExpr given = option(method, "DifferenceOrder");
    final int order = given.isPresent() ? given.toIntDefault() : 0;
    if (order < 0) {
      throw new ArgumentTypeException("\"DifferenceOrder\" should be a positive integer");
    }
    switch (name(method)) {
      case "ExplicitEuler":
        return rungeKutta(1);
      case "ExplicitMidpoint":
        return rungeKutta(2);
      case "ExplicitModifiedMidpoint":
        return new ModifiedMidpoint();
      case "LocallyExact":
        return new LocallyExact(NDSolve.jacobian(system, engine));
      case "SymplecticPartitionedRungeKutta":
        return symplectic(positions(option(method, "PositionVariables"), system),
            order == 0 ? 8 : order);
      case "DoubleStep":
        return new DoubleStep(part(method, system, engine),
            !option(method, "LocalExtrapolation").isFalse());
      case "Composition":
        return composition(method, order, system, engine);
      case "Splitting":
        return splitting(method, order, system, engine);
      case "Projection": {
        final IExpr invariants = option(method, "Invariants");
        if (invariants.isNIL() || invariants.isNone()) {
          throw new ArgumentTypeException(
              "\"Projection\" needs the \"Invariants\" of the solution");
        }
        final StepMap map = part(method, system, engine);
        if (invariants.isEmptyList()) {
          return map;
        }
        final IExpr iterations = option(method, "MaxIterations");
        return new Projection(map, invariants.isList() ? (IAST) invariants : F.list(invariants),
            iterations.isPresent() ? iterations.toIntDefault() : 10, system, engine);
      }
      case "OrthogonalProjection":
        return new OrthogonalProjection(part(method, system, engine),
            matrices(option(method, "Dimensions"), system));
      default:
        return rungeKutta(order);
    }
  }

  private static StepMap part(IExpr method, FirstOrderSystem system, EvalEngine engine) {
    final List<IExpr> parts = methods(method);
    return parts.isEmpty() ? rungeKutta(0) : create(parts.get(0), system, engine);
  }

  private static double[] coefficients(IExpr method, EvalEngine engine) {
    final IExpr given = option(method, "Coefficients");
    if (given.isNIL()) {
      return null;
    }
    final double[] result = engine.evaluate(given).toDoubleVector();
    if (result == null) {
      throw new ArgumentTypeException("\"Coefficients\" should be a list of numbers");
    }
    return result;
  }

  private static StepMap composition(IExpr method, int order, FirstOrderSystem system,
      EvalEngine engine) {
    final List<IExpr> parts = methods(method);
    if (parts.isEmpty()) {
      parts.add(F.$str("ExplicitMidpoint"));
    }
    final StepMap[] maps = new StepMap[parts.size()];
    int least = Integer.MAX_VALUE;
    for (int i = 0; i < maps.length; i++) {
      maps[i] = create(parts.get(i), system, engine);
      least = Math.min(least, maps[i].order);
    }
    double[] coefficients = coefficients(method, engine);
    if (coefficients != null) {
      return new Composition(maps, coefficients, order > 0 ? order : least);
    }
    if (order > least) {
      final boolean symmetric = maps.length == 1 && (maps[0] instanceof Symplectic) && least == 2;
      coefficients = symmetric ? compositionParts(order) : null;
      if (coefficients == null) {
        throw new ArgumentTypeException("only one symmetric method of order 2 is composed to"
            + " \"DifferenceOrder\" 4, 6, 8 or 10 without \"Coefficients\"");
      }
      return new Composition(maps, coefficients, order);
    }
    coefficients = new double[maps.length];
    Arrays.fill(coefficients, 1.0 / maps.length);
    return new Composition(maps, coefficients, maps.length == 1 ? least : 1);
  }

  private static StepMap splitting(IExpr method, int order, FirstOrderSystem system,
      EvalEngine engine) {
    final IExpr equations = option(method, "Equations");
    if (!equations.isList() || equations.argSize() < 2) {
      throw new ArgumentTypeException(
          "\"Splitting\" needs the \"Equations\" of two or more parts of the system");
    }
    final int parts = equations.argSize();
    final List<IExpr> given = methods(method);
    final StepMap[] maps = new StepMap[parts];
    final Field[] fields = new Field[parts];
    boolean symmetricEnds = true;
    for (int k = 0; k < parts; k++) {
      final FirstOrderSystem part = partialSystem(((IAST) equations).get(k + 1), system, engine);
      final IExpr sub =
          given.isEmpty() ? F.$str("LocallyExact") : given.get(Math.min(k, given.size() - 1));
      maps[k] = create(sub, part, engine);
      fields[k] = new FirstODE(engine, part)::computeDerivatives;
      symmetricEnds &= ((IAST) equations).get(k + 1).equals(((IAST) equations).get(parts - k));
    }
    double[] coefficients = coefficients(method, engine);
    if (coefficients != null) {
      return new Splitting(maps, fields, coefficients, order > 0 ? order : 1);
    }
    if (parts == 3 && symmetricEnds) {
      // half steps of the same part around the other one
      final StepMap strang = new Splitting(maps, fields, new double[] {0.5, 1.0, 0.5}, 2);
      return order <= 2 ? strang : raised(strang, order);
    }
    if (parts == 2 && order >= 2) {
      final StepMap strang = new Splitting(new StepMap[] {maps[0], maps[1], maps[0]},
          new Field[] {fields[0], fields[1], fields[0]}, new double[] {0.5, 1.0, 0.5}, 2);
      return order == 2 ? strang : raised(strang, order);
    }
    coefficients = new double[parts];
    Arrays.fill(coefficients, 1.0);
    return new Splitting(maps, fields, coefficients, 1);
  }

  private static StepMap raised(StepMap symmetric, int order) {
    final double[] parts = compositionParts(order);
    if (parts == null) {
      throw new ArgumentTypeException("the \"DifferenceOrder\" of \"Splitting\" is 1, 2, 4, 6, 8 or 10");
    }
    return new Composition(new StepMap[] {symmetric}, parts, order);
  }

  /** The system in which only the derivatives given by <code>equations</code> aren't zero. */
  private static FirstOrderSystem partialSystem(IExpr equations, FirstOrderSystem system,
      EvalEngine engine) {
    final IExpr[] derivatives = new IExpr[system.dimension()];
    Arrays.fill(derivatives, F.C0);
    for (IExpr equation : equations.makeList()) {
      boolean found = false;
      if (equation.isEqual() && equation.argSize() == 2) {
        for (int i = 0; i < derivatives.length && !found; i++) {
          final IExpr rate = engine.evaluate(F.D(system.stateExpressions[i], system.timeVar));
          if (rate.equals(equation.first())) {
            derivatives[i] = equation.second();
            found = true;
          }
        }
      }
      if (!found) {
        throw new ArgumentTypeException(
            equation + " isn't solved for the derivative of a function of the system");
      }
    }
    return system.restart(derivatives, system.t0, system.initialState);
  }

  /** The components of the state which are positions, the other ones are momenta. */
  private static boolean[] positions(IExpr variables, FirstOrderSystem system) {
    final boolean[] position = new boolean[system.dimension()];
    if (variables.isPresent()) {
      for (IExpr variable : variables.makeList()) {
        boolean found = false;
        for (int i = 0; i < position.length; i++) {
          final IExpr expression = system.stateExpressions[i];
          if (expression.equals(variable) || expression.head().equals(variable)) {
            position[i] = true;
            found = true;
          }
        }
        if (!found) {
          throw new ArgumentTypeException(variable + " is not a variable of the system");
        }
      }
    } else {
      // y''(t) == f(y(t)): y(t) is the position and y'(t) the momentum
      for (int j = 0; j < system.offset.length; j++) {
        final int end = j + 1 < system.offset.length ? system.offset[j + 1] : position.length;
        if (end - system.offset[j] != 2) {
          throw new ArgumentTypeException(
              "\"SymplecticPartitionedRungeKutta\" needs the \"PositionVariables\" of this system");
        }
        position[system.offset[j]] = true;
      }
    }
    if (system.layout == null) {
      return position;
    }
    final boolean[] numbers = new boolean[system.initialState.length];
    for (int i = 0; i < position.length; i++) {
      Arrays.fill(numbers, system.layout.length(i), system.layout.length(i + 1), position[i]);
    }
    return numbers;
  }

  /** Where the matrices of the state start, and their dimensions. */
  private static List<int[]> matrices(IExpr dimensions, FirstOrderSystem system) {
    final List<int[]> result = new ArrayList<int[]>();
    if (dimensions.isPresent() && !dimensions.isEmptyList()) {
      final int rows = dimensions.isList2() ? dimensions.first().toIntDefault() : -1;
      final int columns = dimensions.isList2() ? dimensions.second().toIntDefault() : -1;
      if (rows <= 0 || columns <= 0 || rows * columns != system.initialState.length) {
        throw new ArgumentTypeException(
            "the \"Dimensions\" " + dimensions + " aren't those of the solution");
      }
      result.add(new int[] {0, rows, columns});
    } else if (system.layout != null && !system.layout.isComplex()) {
      for (int i = 0; i < system.dimension(); i++) {
        final int[] shape = system.layout.dimensions(i);
        if (shape != null && shape.length == 2) {
          result.add(new int[] {system.layout.length(i), shape[0], shape[1]});
        }
      }
    }
    if (result.isEmpty()) {
      throw new ArgumentTypeException(
          "\"OrthogonalProjection\" needs a matrix as the solution, or its \"Dimensions\"");
    }
    return result;
  }

  // ---- the integration --------------------------------------------------------------------------

  /** Integrates with a {@link StepMap}, between whose steps the solution is a cubic polynomial. */
  static final class Integrator extends AbstractIntegrator {
    private static final double SAFETY = 0.9, MIN_FACTOR = 0.2, MAX_FACTOR = 5.0;

    private final StepMap fMap;
    private final double fStep, fMinStep, fMaxStep, fAbsolute, fRelative;
    private final boolean fConstant;
    private final Runnable fCheck;

    /**
     * @param step the constant step size, or <code>NaN</code> to control it. The error estimate of
     *        <code>"DoubleStep"</code> is there for the step size control, so that <code>step</code>
     *        is the first step of this method
     * @param fixed <code>true</code> to keep the step size for every method
     * @param check called once per step; may throw to stop the integration
     */
    Integrator(StepMap map, double step, boolean fixed, double minStep, double maxStep, double absoluteTolerance,
        double relativeTolerance, Runnable check) {
      super("OneStep");
      fMap = map;
      fStep = step;
      fConstant = isSymplectic(map)
          || (!Double.isNaN(step) && (fixed || !(map instanceof DoubleStep)));
      fMinStep = minStep;
      fMaxStep = maxStep;
      fAbsolute = absoluteTolerance;
      fRelative = relativeTolerance;
      fCheck = check;
    }

    @Override
    @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
        justification = "the range left is stepped over exactly")
    public ODEStateAndDerivative integrate(ExpandableODE equations, ODEState initialState,
        double finalTime) throws MathRuntimeException {
      sanityChecks(initialState, finalTime);
      setStepStart(initIntegration(equations, initialState, finalTime));
      final EquationsMapper mapper = equations.getMapper();
      final boolean forward = finalTime > initialState.getTime();
      final double sign = forward ? 1.0 : -1.0;
      final Field field = this::computeDerivatives;
      double size = fConstant ? fStep : Math.min(fStep, fMaxStep);
      if (Double.isNaN(size)) {
        size = Math.min(fMaxStep, 0.01 * Math.abs(finalTime - initialState.getTime()));
        for (int i = 0; i < 4; i++) {
          // the size the error at the start allows
          final double[] next = new double[1];
          compare(field, getStepStart().getTime(), getStepStart().getCompleteState(), sign * size,
              next);
          size = Math.min(fMaxStep, size * next[0]);
        }
      }
      setIsLastStep(false);
      do {
        fCheck.run();
        final double t = getStepStart().getTime();
        final double[] y = getStepStart().getCompleteState();
        final double left = Math.abs(finalTime - t);
        // the states at the ends of one step, or of the two halves of a controlled one
        double[][] states;
        double h;
        while (true) {
          final boolean last = size >= left * (1.0 - 1.0e-9);
          h = last ? finalTime - t : sign * size;
          if (fConstant) {
            states = new double[][] {fMap.step(field, t, y, h)};
            break;
          }
          final double[] factor = new double[1];
          states = compare(field, t, y, h, factor);
          if (states != null) {
            if (!last) {
              size = Math.min(fMaxStep, size * factor[0]);
            }
            break;
          }
          size = Math.abs(h) * factor[0];
          if (size < fMinStep) {
            throw new MathIllegalStateException(
                LocalizedODEFormats.MINIMAL_STEPSIZE_REACHED_DURING_INTEGRATION, size, fMinStep,
                true);
          }
        }
        setStepSize(h);
        final double wholeEnd = Math.abs(h) == left ? finalTime : t + h;
        for (int k = 0; k < states.length && !isLastStep(); k++) {
          final double end = k == states.length - 1 ? wholeEnd : t + 0.5 * h;
          final double[] state = states[k];
          final double[] slope = computeDerivatives(end, state);
          for (int i = 0; i < state.length; i++) {
            if (!Double.isFinite(state[i]) || !Double.isFinite(slope[i])) {
              throw new MathIllegalStateException(LocalizedCoreFormats.NOT_FINITE_NUMBER, end);
            }
          }
          final ODEStateAndDerivative start = getStepStart();
          final ODEStateAndDerivative stepEnd = mapper.mapStateAndDerivative(end, state, slope);
          final ODEStateAndDerivative accepted = acceptStep(
              new Interpolator(forward, start, stepEnd, start, stepEnd, mapper,
                  start.getCompleteState(), start.getCompleteDerivative(), state, slope),
              finalTime);
          setStepStart(accepted);
          if (accepted != stepEnd) {
            // an event changed the state: the second half would go on from the old one
            break;
          }
        }
      } while (!isLastStep());
      final ODEStateAndDerivative result = getStepStart();
      setStepStart(null);
      return result;
    }

    private static boolean isSymplectic(StepMap map) {
      return map instanceof Symplectic
          || (map instanceof Composition && isSymplectic(((Composition) map).fMaps[0]));
    }

    /**
     * The states after one and two steps of <code>h/2</code>.
     *
     * @param factor receives the factor by which the step size should change
     * @return <code>null</code> if its difference to one step of <code>h</code>, or to the
     *         cubic polynomials over them, is too large
     */
    private double[][] compare(Field f, double t, double[] y, double h, double[] factor) {
      final double[] whole = fMap.step(f, t, y, h);
      final double[] half = fMap.step(f, t, y, 0.5 * h);
      final double[] result = fMap.step(f, t + 0.5 * h, half, 0.5 * h);
      // a method of high order takes steps which the cubic polynomial between them can't follow, so
      // that its error is controlled too; it is 16 times smaller over the half steps
      final double[] slope = f.at(t, y);
      final double[] endSlope = f.at(t + h, result);
      final double scale = 1.0 / (Math.pow(2.0, fMap.order) - 1.0);
      double error = 0.0;
      double dense = 0.0;
      for (int i = 0; i < y.length; i++) {
        final double tolerance =
            fAbsolute + fRelative * Math.max(Math.abs(y[i]), Math.abs(result[i]));
        final double e = scale * Math.abs(result[i] - whole[i]) / tolerance;
        final double d = Math.abs(
            0.5 * (y[i] + result[i]) + 0.125 * h * (slope[i] - endSlope[i]) - half[i])
            / (16.0 * tolerance);
        error = Double.isNaN(e) ? Double.POSITIVE_INFINITY : Math.max(error, e);
        dense = Double.isNaN(d) ? Double.POSITIVE_INFINITY : Math.max(dense, d);
      }
      factor[0] = Math.max(MIN_FACTOR, Math.min(MAX_FACTOR, SAFETY * Math
          .min(Math.pow(error, -1.0 / (fMap.order + 1)), Math.pow(dense, -0.25))));
      return error <= 1.0 && dense <= 1.0 ? new double[][] {half, result} : null;
    }
  }

  /** The cubic polynomial with the values and the derivatives at both ends of a step. */
  private static final class Interpolator extends AbstractODEStateInterpolator {
    private final double[] fY0, fF0, fY1, fF1;

    Interpolator(boolean forward, ODEStateAndDerivative globalPrevious,
        ODEStateAndDerivative globalCurrent, ODEStateAndDerivative softPrevious,
        ODEStateAndDerivative softCurrent, EquationsMapper mapper, double[] y0, double[] f0,
        double[] y1, double[] f1) {
      super(forward, globalPrevious, globalCurrent, softPrevious, softCurrent, mapper);
      fY0 = y0;
      fF0 = f0;
      fY1 = y1;
      fF1 = f1;
    }

    @Override
    protected Interpolator create(boolean newForward, ODEStateAndDerivative newGlobalPreviousState,
        ODEStateAndDerivative newGlobalCurrentState, ODEStateAndDerivative newSoftPreviousState,
        ODEStateAndDerivative newSoftCurrentState, EquationsMapper newMapper) {
      return new Interpolator(newForward, newGlobalPreviousState, newGlobalCurrentState,
          newSoftPreviousState, newSoftCurrentState, newMapper, fY0, fF0, fY1, fF1);
    }

    @Override
    protected ODEStateAndDerivative computeInterpolatedStateAndDerivatives(EquationsMapper mapper,
        double time, double theta, double thetaH, double oneMinusThetaH) {
      final double h = getGlobalCurrentState().getTime() - getGlobalPreviousState().getTime();
      final double s = theta;
      final double r = 1.0 - s;
      final double[] y = new double[fY0.length];
      final double[] yDot = new double[fY0.length];
      for (int i = 0; i < y.length; i++) {
        final double difference = fY1[i] - fY0[i];
        final double a = h * fF0[i] - difference;
        final double b = difference - h * fF1[i];
        y[i] = r * fY0[i] + s * fY1[i] + s * r * (r * a + s * b);
        yDot[i] = (difference + (1.0 - 2.0 * s) * (r * a + s * b) + s * r * (b - a)) / h;
      }
      return mapper.mapStateAndDerivative(time, y, yDot);
    }
  }
}
