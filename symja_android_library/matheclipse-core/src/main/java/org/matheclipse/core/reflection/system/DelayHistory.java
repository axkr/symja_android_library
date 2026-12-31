package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import org.hipparchus.ode.ODEStateAndDerivative;
import org.hipparchus.ode.sampling.ODEStateInterpolator;
import org.hipparchus.ode.sampling.ODEStepHandler;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DelayedValueExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The values of functions at earlier times, <code>y(t - tau)</code>, for a system with algebraic
 * equations, discrete variables and events. The part of the solution which is known is kept as
 * polynomials between the steps. Before the start a function has the value it starts with. The delay
 * may depend on the time and on the functions.
 *
 * <p>
 * Where <code>y</code> has jumped at the time <code>s</code>, the delayed value jumps at the time
 * <code>t</code> with <code>t - tau == s</code>. A step beyond this time sees the values before the
 * jump continued as a line, so that the right hand sides are smooth in it; the integration then finds
 * the time as an event, and goes on with the values after the jump. The same is done where only the
 * slope jumps, as at the start.
 *
 * <p>
 * A step longer than the delay reads values which it only computes itself. Then {@link #tryStep} keeps
 * its solution, and the integrator repeats it with these values until they don't change any more. The
 * delay may so be as short as 0.
 */
final class DelayHistory implements ODEStepHandler {
  /** The number of coefficients of the polynomial for a step. */
  private static final int SIZE = 8;

  /** The points in the interval from -1 to 1 where a step is read. */
  private static final double[] NODES = new double[SIZE];
  static {
    Arrays.setAll(NODES, i -> -Math.cos(Math.PI * i / (SIZE - 1)));
  }

  /** The relative difference of two values which counts as a jump. */
  private static final double JUMP = 1.0e-9;

  /**
   * The relative difference between a step and its continuation by another slope which counts as a
   * jump. A step can't store a value which changes its slope within the step, and an equation like
   * <code>y(t) == 2*x(t-1) - y(t-2)</code> hands the errors on for ever.
   */
  private static final double KINK = 1.0e-7;

  /** The relative difference of the times on both sides of a jump by rounding. */
  private static final double SAME_TIME = 1.0e-9;

  /** The relative error of a time by rounding. */
  private static final double ROUNDING = 1.0e-13;

  /** The most times a step is repeated before a shorter one is taken. */
  private static final int MAX_ROUNDS = 30;

  /** What an integrator does with a step which may have read values of its own. */
  enum Reading {
    /** The step is finished. */
    SETTLED,
    /** Repeat the step, now with the values which it led to. */
    AGAIN,
    /** The values don't settle, a shorter step is needed. */
    FAILED
  }

  /** One delayed value <code>y(time)</code> in the equations. */
  final class Use {
    private final ISymbol function;
    /** The time at which the function is read, an expression in the time and the functions. */
    final IExpr time;
    /** The place of the function among the ones which are kept. */
    private int index = -1;
    /** The time since then if it is constant, otherwise not a positive number. */
    private double delay = Double.NaN;
    /** The number of the jumps which the delayed value has passed. */
    private int passed = 0;

    private Use(ISymbol function, IExpr time) {
      this.function = function;
      this.time = time;
    }

    /** Whether the time since then is a known number. */
    boolean isConstant() {
      return delay > 0.0;
    }

    /** The time of the next jump of the function, which the delayed value hasn't passed. */
    double nextJump() {
      while (passed < jumps.size() && !jumps.get(passed).jumps[index]) {
        passed++;
      }
      return passed < jumps.size() ? jumps.get(passed).time : Double.POSITIVE_INFINITY;
    }

    /** Go on with the values after the next jump. */
    void pass() {
      passed++;
    }

    private double value(double s, int order) {
      if (index < 0 || start == null) {
        return Double.NaN;
      }
      if (s < startTime && passed > 0
          && startTime - s <= SAME_TIME * Math.max(timeSize, Math.abs(s))) {
        s = startTime;
      }
      if (s < startTime || s == startTime && passed == 0) {
        return order == 0 ? start[index] : 0.0;
      }
      final double next = nextJump();
      if (s >= next) {
        if (jumps.get(passed).piece == 0) {
          return order == 0 ? start[index] : 0.0;
        }
        return pieces.get(jumps.get(passed).piece - 1).line(index, s, order);
      }
      int first = 0;
      for (int i = passed - 1; i >= 0; i--) {
        final Jump jump = jumps.get(i);
        if (jump.jumps[index]) {
          if (s < jump.time && jump.time - s <= SAME_TIME * Math.max(timeSize, Math.abs(s))) {
            s = jump.time;
          }
          first = s >= jump.time ? jump.piece : 0;
          break;
        }
      }
      final boolean isAfterJump = first >= pieces.size();
      if (isAfterJump || s > lastTime()) {
        // a rounding error isn't read again
        isReadAhead |= s > lastTime() + ROUNDING * Math.max(timeSize, Math.abs(s));
        return trial != null ? trial.value(index, s, order) : predicted(index, s, order);
      }
      return find(first, s).value(index, s, order);
    }
  }

  /** A time at which functions have jumped, and the number of the first step after it. */
  private record Jump(double time, int piece, boolean[] jumps) {
  }

  /** The polynomials of the functions in one step. */
  private record Piece(double from, double to, double[][] coefficients) {
    /** The time at which the step is read for the number <code>j</code> of {@link #NODES}. */
    double node(int j) {
      return j == SIZE - 1 ? to : from + 0.5 * (1.0 + NODES[j]) * (to - from);
    }

    double value(int index, double s, int order) {
      if (s > to + 0.5 * (to - from)) {
        return line(index, s, order);
      }
      // a sum of Chebyshev polynomials
      final double[] c = coefficients[index];
      final double x = (2.0 * s - from - to) / (to - from);
      double t0 = 1.0;
      double t1 = x;
      double d0 = 0.0;
      double d1 = 1.0;
      double value = c[0] + c[1] * x;
      double slope = c[1];
      for (int k = 2; k < SIZE; k++) {
        final double t2 = 2.0 * x * t1 - t0;
        final double d2 = 2.0 * t1 + 2.0 * x * d1 - d0;
        value += c[k] * t2;
        slope += c[k] * d2;
        t0 = t1;
        t1 = t2;
        d0 = d1;
        d1 = d2;
      }
      return order == 0 ? value : slope * 2.0 / (to - from);
    }

    /** The value on the line which goes on from the end of the step. */
    double line(int index, double s, int order) {
      final double slope = value(index, to, 1);
      return order == 0 ? value(index, to, 0) + slope * (s - to) : slope;
    }
  }

  private final List<Use> uses = new ArrayList<>();
  /** The functions which are read, and their components of the state. */
  private final List<ISymbol> functions = new ArrayList<>();
  private int[] components = new int[0];
  /** Gives the algebraic functions of an interpolated state their values. */
  private UnaryOperator<ODEStateAndDerivative> projection = UnaryOperator.identity();

  /** The least size of a time in a comparison, less than 1 for a short range. */
  private double timeSize = 1.0;
  private double startTime = Double.NaN;
  private double[] start = null;
  /** The values where the next step starts. */
  private double[] current = null;
  private double[] currentSlopes = null;
  private final List<Piece> pieces = new ArrayList<>();
  private final List<Jump> jumps = new ArrayList<>();

  /** The step which is tried, as the last round led to it, or <code>null</code>. */
  private Piece trial = null;
  /** Whether a value was read which isn't known before the end of the step. */
  private boolean isReadAhead = false;
  /** The number of times the step was tried, and the change in the last one. */
  private int rounds = 0;
  private double change = Double.POSITIVE_INFINITY;
  /** The relative difference of two values which are the same for the integrator. */
  private double tolerance = 1.0e-12;
  /** Called where the values which are read ahead change. */
  private Runnable whenChanged = () -> {
  };

  /** Whether some of the functions aren't differentiated in the equations. */
  static boolean isAlgebraic(IAST equations, ISymbol[] functions) {
    return Arrays.stream(functions).anyMatch(function -> equations.isFree(
        x -> x.isAST1() && x.head().isAST(S.Derivative) && x.first().equals(function), true));
  }

  /**
   * The equation with an object of this class in place of each delayed value.
   *
   * @return {@link F#NIL} if a derivative is delayed
   */
  @AllowNIL
  IExpr replace(IExpr equation, List<ISymbol> unknowns, ISymbol timeVar, EvalEngine engine) {
    IExpr result = F.subst(equation, x -> {
      if (!x.isAST1() || !unknowns.contains(x.head()) || x.first().equals(timeVar)
          || x.first().isFree(timeVar)) {
        return F.NIL;
      }
      // the time may itself contain delayed values
      IExpr time = replace(x.first(), unknowns, timeVar, engine);
      if (time.isNIL()) {
        return F.NIL;
      }
      Use use = new Use((ISymbol) x.head(), time);
      if (!functions.contains(use.function)) {
        functions.add(use.function);
      }
      use.index = functions.indexOf(use.function);
      uses.add(use);
      use.delay = engine.evalN(F.Subtract(timeVar, time)).evalfNaN();
      return F.unaryAST1(new DelayedValueExpr(use.function, use::value), time);
    });
    boolean isDelayedRate = !result.isFree(x -> x.isAST1() && !x.first().equals(timeVar)
        && !x.first().isFree(timeVar) && x.head().isAST1()
        && x.head().head().isAST(S.Derivative) && unknowns.contains(x.head().first()), true);
    return isDelayedRate ? F.NIL : result;
  }

  List<Use> uses() {
    return uses;
  }

  /** Whether <code>expr</code> has the value of one of the functions at another time. */
  static boolean isDelayed(IExpr expr, List<ISymbol> unknowns, ISymbol timeVar) {
    return !expr.isFree(x -> x.isAST1() && unknowns.contains(x.head())
        && !x.first().equals(timeVar) && !x.first().isFree(timeVar), true);
  }

  /** Whether a function with the given property is read after a delay which isn't constant. */
  boolean hasVariableDelay(Predicate<ISymbol> isCounted) {
    return uses.stream().anyMatch(use -> !use.isConstant() && isCounted.test(use.function));
  }

  /** The smallest delay which is constant of a function with the given property. */
  double leastDelay(Predicate<ISymbol> isCounted) {
    return uses.stream().filter(use -> use.delay > 0.0 && isCounted.test(use.function))
        .mapToDouble(use -> use.delay).min().orElse(Double.POSITIVE_INFINITY);
  }

  /**
   * Set where the functions which are read lie in the state.
   *
   * @param timeSize the least size of a time in a comparison
   * @param tolerance the relative error which the integrator allows
   */
  void setComponents(ToIntFunction<ISymbol> component, double timeSize, double tolerance) {
    this.timeSize = timeSize;
    this.tolerance = Math.max(1.0e-13, tolerance);
    this.components = functions.stream().mapToInt(component).toArray();
  }

  /**
   * Set what gives the algebraic functions of an interpolated state their values in the next part of
   * the solution.
   *
   * @param whenChanged called where the same state may get other values than before
   */
  void setProjection(UnaryOperator<ODEStateAndDerivative> projection, Runnable whenChanged) {
    this.projection = projection;
    this.whenChanged = whenChanged;
  }

  /** The time until which the functions are known. */
  private double lastTime() {
    return pieces.isEmpty() ? startTime : pieces.get(pieces.size() - 1).to;
  }

  /** The value of a function in the next step, going on from the last one. */
  private double predicted(int index, double s, int order) {
    final Jump jump = jumps.get(jumps.size() - 1);
    if (jump.piece == pieces.size() && jump.jumps[index]) {
      return order == 0 ? current[index] + currentSlopes[index] * (s - jump.time)
          : currentSlopes[index];
    }
    return pieces.get(pieces.size() - 1).value(index, s, order);
  }

  /**
   * Look at a step which is as exact as the integrator needs it, apart from the values which it has
   * read ahead.
   */
  Reading tryStep(ODEStateInterpolator step) {
    if (!isReadAhead) {
      return Reading.SETTLED;
    }
    final Piece next = piece(step);
    double largest = 0.0;
    for (int i = 0; i < components.length; i++) {
      for (int j = 0; j < SIZE; j++) {
        final double t = next.node(j);
        final double value = next.value(i, t, 0);
        final double before = trial != null ? trial.value(i, t, 0) : predicted(i, t, 0);
        final double difference = Math.abs(value - before) / Math.max(1.0, Math.abs(value));
        // not a number counts as the largest change
        largest = difference <= largest ? largest : difference;
      }
    }
    if (trial == null || trial.from != next.from || trial.to != next.to) {
      rounds = 0;
      change = Double.POSITIVE_INFINITY;
    }
    rounds++;
    final double lastChange = change;
    change = largest / tolerance;
    trial = next;
    isReadAhead = false;
    whenChanged.run();
    if (change <= 0.1) {
      return Reading.SETTLED;
    }
    if (rounds >= 3 && !(change <= 0.5 * lastChange) || rounds >= MAX_ROUNDS) {
      if (change <= 10.0) {
        // only the last digits move
        return Reading.SETTLED;
      }
      forgetTrial();
      return Reading.FAILED;
    }
    return Reading.AGAIN;
  }

  /** Whether the last step needed so many rounds that a longer one wouldn't settle. */
  boolean isSlow() {
    return rounds > MAX_ROUNDS / 3;
  }

  private void forgetTrial() {
    trial = null;
    isReadAhead = false;
    whenChanged.run();
  }

  /**
   * Set the values before the start.
   *
   * @return whether they are other ones than before
   */
  boolean setStart(double t, double[] state) {
    if (!pieces.isEmpty()) {
      return false;
    }
    final double[] values = values(state);
    final boolean isChanged = start == null || !Arrays.equals(values, start);
    startTime = t;
    start = values;
    current = values;
    currentSlopes = new double[values.length];
    if (jumps.isEmpty()) {
      // the functions don't change before the start
      final boolean[] isJump = new boolean[values.length];
      Arrays.fill(isJump, true);
      jumps.add(new Jump(t, 0, isJump));
    }
    return isChanged;
  }

  private double[] values(double[] state) {
    return Arrays.stream(components).mapToDouble(i -> state[i]).toArray();
  }

  /** Notice where the integration goes on from another state than the one the last step led to. */
  void restart(ODEStateAndDerivative newState) {
    final double t = newState.getTime();
    forgetTrial();
    final ODEStateAndDerivative projected = projection.apply(newState);
    final double[] values = values(projected.getPrimaryState());
    final double[] slopes = values(projected.getPrimaryDerivative());
    if (pieces.isEmpty()) {
      setStart(t, projected.getPrimaryState());
      setSlopes(slopes);
      return;
    }
    final Piece piece = pieces.get(pieces.size() - 1);
    final boolean[] isJump = new boolean[values.length];
    boolean isAny = false;
    for (int i = 0; i < values.length; i++) {
      final double last = piece.value(i, t, 0);
      final double size = Math.max(1.0, Math.abs(last));
      isJump[i] = Math.abs(values[i] - last) > JUMP * size
          || Math.abs(slopes[i] - piece.value(i, t, 1)) * (piece.to - piece.from) > KINK * size;
      isAny |= isJump[i];
    }
    current = values;
    setSlopes(slopes);
    if (isAny) {
      jumps.add(new Jump(t, pieces.size(), isJump));
    }
  }

  private void setSlopes(double[] slopes) {
    currentSlopes =
        Arrays.stream(slopes).map(slope -> Double.isFinite(slope) ? slope : 0.0).toArray();
  }

  @Override
  public void init(ODEStateAndDerivative initialState, double finalTime) {
    restart(initialState);
  }

  @Override
  public void handleStep(ODEStateInterpolator interpolator) {
    final double from = interpolator.getPreviousState().getTime();
    final double to = interpolator.getCurrentState().getTime();
    if (!(to - from > 1.0e-15 * Math.max(timeSize, Math.abs(to)))) {
      return;
    }
    pieces.add(piece(interpolator));
    forgetTrial();
  }

  /** The polynomials of the functions in a step. */
  private Piece piece(ODEStateInterpolator interpolator) {
    final double[][] values = new double[components.length][SIZE];
    final Piece piece = new Piece(interpolator.getPreviousState().getTime(),
        interpolator.getCurrentState().getTime(), values);
    for (int j = 0; j < SIZE; j++) {
      final double[] state =
          projection.apply(interpolator.getInterpolatedState(piece.node(j))).getPrimaryState();
      for (int i = 0; i < components.length; i++) {
        values[i][j] = state[components[i]];
      }
    }
    for (int i = 0; i < values.length; i++) {
      values[i] = coefficients(values[i]);
    }
    return piece;
  }

  /** The coefficients of the Chebyshev polynomials from the values at {@link #NODES}. */
  private static double[] coefficients(double[] values) {
    final int n = SIZE - 1;
    final double[] result = new double[SIZE];
    if (Arrays.stream(values).allMatch(value -> value == values[0])) {
      // a discrete function keeps its value without rounding errors
      result[0] = values[0];
      return result;
    }
    for (int k = 0; k <= n; k++) {
      double sum = 0.0;
      for (int j = 0; j <= n; j++) {
        // the node j is -Cos(j*Pi/n)
        final double weight = j == 0 || j == n ? 0.5 : 1.0;
        sum += weight * values[j] * Math.cos(Math.PI * k * (n - j) / n);
      }
      result[k] = sum * (k == 0 || k == n ? 1.0 : 2.0) / n;
    }
    return result;
  }

  /** The step which contains a time, one from the number <code>first</code> on. */
  private Piece find(int first, double s) {
    int low = first;
    int high = pieces.size() - 1;
    while (low < high) {
      final int middle = (low + high) >>> 1;
      if (pieces.get(middle).to() <= s) {
        low = middle + 1;
      } else {
        high = middle;
      }
    }
    return pieces.get(low);
  }
}
