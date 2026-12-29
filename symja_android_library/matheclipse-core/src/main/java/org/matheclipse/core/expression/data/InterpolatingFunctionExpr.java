package org.matheclipse.core.expression.data;

import java.util.function.IntFunction;
import org.hipparchus.analysis.interpolation.FieldHermiteInterpolator;
import org.hipparchus.ode.DenseOutputModel;
import org.hipparchus.stat.regression.SimpleRegression;
import org.hipparchus.stat.regression.UpdatingMultipleLinearRegression;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatTaylorModel;

/**
 * Represents an interpolating function stored as data within the expression system.
 * <p>
 * This class wraps various interpolation/regression models (for example
 * {@link FieldHermiteInterpolator}, {@link SimpleRegression}, or an {@link IAST} representing a
 * symbolic interpolator). It provides evaluation and normalization behavior appropriate for the
 * stored model and records the valid input domain via {@code min} and {@code max}.
 * </p>
 *
 * @param <T> the concrete model type stored in this expression
 */
public class InterpolatingFunctionExpr<T> extends DataExpr<T> {
  /**
   * Minimum domain value for which the interpolator is defined (inclusive).
   */
  double min;

  /**
   * Maximum domain value for which the interpolator is defined (inclusive).
   */
  double max;

  /** The degree of the interpolating polynomials. */
  int order = 3;

  /** The value of the property <code>"InterpolationOrder"</code>. */
  int degree() {
    return order;
  }

  /**
   * The domain <code>{min, max}</code> as the exact numbers of the data it was built from, or
   * {@link F#NIL} if the data had inexact or no such numbers.
   */
  IAST exactDomain = F.NIL;

  /**
   * Sets the domain to the exact numbers <code>min</code> and <code>max</code>, which the
   * <code>"Domain"</code> property gives instead of their machine values.
   *
   * @return this function
   */
  public InterpolatingFunctionExpr<T> withExactDomain(IExpr min, IExpr max) {
    this.exactDomain = F.list(min, max);
    return this;
  }

  /**
   * Orders two interpolating functions by their kind, their data and their domain. Functions which
   * aren't equal never compare as <code>0</code>: <code>Union({f', f''})</code> would drop one of
   * them.
   */
  @Override
  public int compareTo(IExpr expr) {
    if (!(expr instanceof InterpolatingFunctionExpr)) {
      return super.compareTo(expr);
    }
    if (equals(expr)) {
      return 0;
    }
    final InterpolatingFunctionExpr<?> other = (InterpolatingFunctionExpr<?>) expr;
    int c = getClass().getName().compareTo(other.getClass().getName());
    if (c == 0 && fData instanceof IExpr && other.fData instanceof IExpr) {
      c = ((IExpr) fData).compareTo((IExpr) other.fData);
    }
    if (c == 0) {
      c = Double.compare(min, other.min);
    }
    if (c == 0) {
      c = Double.compare(max, other.max);
    }
    if (c == 0) {
      c = compareData(other);
    }
    return c != 0 ? c
        : Integer.compare(System.identityHashCode(fData), System.identityHashCode(other.fData));
  }

  /**
   * Orders two functions of the same class and domain by what the class adds to the data.
   *
   * @return <code>0</code> if nothing tells them apart but the identity of their data
   */
  int compareData(InterpolatingFunctionExpr<?> other) {
    return 0;
  }

  /**
   * The points <code>{{x1, y1, ...}, {x2, y2, ...}, ...}</code> in ascending order of their
   * abscissas the function interpolates, or {@link F#NIL} if they aren't kept.
   */
  IAST points = F.NIL;

  /**
   * Keeps the points <code>{{x1, y1, ...}, ...}</code> the function interpolates, for the
   * properties <code>"Coordinates"</code>, <code>"Grid"</code> and <code>"ValuesOnGrid"</code>.
   *
   * @return this function
   */
  public InterpolatingFunctionExpr<T> withPoints(IAST points) {
    this.points = points;
    return this;
  }

  /** Whether the function already keeps the points it interpolates. */
  public boolean hasPoints() {
    return points.isPresent();
  }

  /**
   * Whether <code>f(x)</code> with a symbolic argument stays unevaluated instead of writing out
   * the polynomial pieces.
   */
  boolean numericArgumentsOnly = false;

  /**
   * Leaves <code>f(x)</code> with a symbolic argument unevaluated, as for the solution of a
   * differential equation.
   *
   * @return this function
   */
  public InterpolatingFunctionExpr<T> withNumericArgumentsOnly() {
    this.numericArgumentsOnly = true;
    return this;
  }

  /**
   * Wrapper for an interpolating function represented as an {@link IAST}. This variant returns the
   * original stored AST via {@link #normal(boolean)}.
   */
  private static class ASTFunctionExpr extends InterpolatingFunctionExpr<IAST> {
    private static final long serialVersionUID = 7355009868203033788L;

    /**
     * Return the stored {@link IAST} representation for normalization.
     *
     * @param nilIfUnevaluated ignored for this implementation
     * @return the AST data representing the interpolator
     */
    @Override
    public IAST normal(boolean nilIfUnevaluated) {
      return toData();
    }

    /**
     * Construct an AST-backed interpolating function.
     *
     * @param interpolator the AST representing the interpolator
     * @param min the minimum domain value
     * @param max the maximum domain value
     */
    public ASTFunctionExpr(final IAST interpolator, double min, double max) {
      super(interpolator, min, max);
    }

    @Override
    public IExpr copy() {
      ASTFunctionExpr function = new ASTFunctionExpr(toData(), min, max);
      function.order = order;
      function.derived = derived;
      function.exactDomain = exactDomain;
      function.numericArgumentsOnly = numericArgumentsOnly;
      function.points = points;
      return function;
    }

    /** The order of the derivative which the components of a vector valued function are. */
    private int derived = 0;

    @Override
    int degree() {
      return Math.max(0, order - derived);
    }

    /** The machine number form of the pieces, calculated at the first numeric argument. */
    private transient MachineNewtonPieces machinePieces;
    private transient boolean machinePiecesKnown = false;

    /**
     * The derivative of the order <code>n</code> at a numeric argument from the machine number form
     * of the pieces.
     *
     * @param arg the argument
     * @param x the machine value of <code>arg</code>
     * @return {@link F#NIL} if the points aren't machine numbers, or if they are exact and
     *         <code>arg</code> isn't a machine number
     */
    @AllowNIL
    IExpr machineValue(IExpr arg, double x, int n) {
      if (points.isNIL() || order < 1 || (!numericArgumentsOnly && !(arg instanceof Num))) {
        return F.NIL;
      }
      if (!machinePiecesKnown) {
        machinePieces = MachineNewtonPieces.of(points, order);
        machinePiecesKnown = true;
      }
      if (machinePieces == null) {
        return F.NIL;
      }
      final double value = machinePieces.value(x, n);
      return Double.isFinite(value) ? F.num(value) : F.NIL;
    }

    /**
     * The derivative as an interpolating function of its own: of the polynomial pieces, or of each
     * component of a vector valued function.
     */
    @Override
    public IExpr derivative(int n) {
      if (order == 0) {
        // a step function
        return numericArgumentsOnly ? F.Function(F.CD0) : F.NIL;
      }
      final IExpr body = toData().isFunction() && toData().argSize() == 1 ? toData().arg1() : F.NIL;
      if (body.isList()) {
        IExpr components = componentDerivatives((IAST) body, n);
        if (components.isNIL()) {
          return F.NIL;
        }
        ASTFunctionExpr function = new ASTFunctionExpr((IAST) F.Function(components), min, max);
        function.order = order;
        function.derived = derived + n;
        function.exactDomain = exactDomain;
        function.numericArgumentsOnly = numericArgumentsOnly;
        return function;
      }
      if (points.isNIL() && !numericArgumentsOnly) {
        return F.NIL;
      }
      return new DerivedFunctionExpr(this, n);
    }

    /** The list <code>{f1(#), f2(#), ...}</code> with the derivatives of the functions. */
    @AllowNIL
    private static IExpr componentDerivatives(IAST list, int n) {
      IASTAppendable result = F.ListAlloc(list.argSize());
      for (IExpr component : list) {
        IExpr derived = F.NIL;
        if (component.isList()) {
          derived = componentDerivatives((IAST) component, n);
        } else if (component.isAST1() && component.head() instanceof InterpolatingFunctionExpr) {
          IExpr function = ((InterpolatingFunctionExpr<?>) component.head()).derivative(n);
          if (function.isPresent()) {
            derived = F.unaryAST1(function, component.first());
          }
        }
        if (derived.isNIL()) {
          return F.NIL;
        }
        result.append(derived);
      }
      return result;
    }

    /**
     * The pure function of the derivatives of the polynomial pieces, which has the value of the
     * left piece where two of them meet.
     */
    @AllowNIL
    IExpr derivedPieces(int n) {
      EvalEngine engine = EvalEngine.get();
      ISymbol x = F.Dummy("x");
      IExpr pieces = engine.evaluate(F.unaryAST1(toData(), x));
      IAST order = F.list(x, F.ZZ(n));
      if (!pieces.isAST(S.Piecewise) || !pieces.first().isList()) {
        IExpr derived = engine.evaluate(F.D(pieces, order));
        return derived.isFree(e -> e.isAST(S.D) || e.isAST(S.Derivative), true)
            ? F.Function(F.subst(derived, x, F.Slot1))
            : F.NIL;
      }
      // piece by piece: the derivative of the Piecewise itself is undefined at the knots
      IAST derivedPieces = F.mapList((IAST) pieces.first(),
          piece -> F.list(engine.evaluate(F.D(piece.first(), order)), piece.second()));
      IExpr rest = pieces.argSize() < 2 ? F.C0 : engine.evaluate(F.D(pieces.second(), order));
      return F.Function(F.subst(F.Piecewise(derivedPieces, rest), x, F.Slot1));
    }
  }

  /** The derivative of the order {@link #n} of an interpolating function of polynomial pieces. */
  private static class DerivedFunctionExpr extends InterpolatingFunctionExpr<ASTFunctionExpr> {
    private static final long serialVersionUID = -8190360410923512391L;

    private final int n;

    /** The pieces as a pure function, built only if the machine number form doesn't apply. */
    private transient IExpr pieces = null;

    DerivedFunctionExpr(ASTFunctionExpr function, int n) {
      super(function, function.min, function.max);
      this.n = n;
      this.order = function.order;
      this.exactDomain = function.exactDomain;
      this.points = function.points;
      this.numericArgumentsOnly = function.numericArgumentsOnly;
    }

    @Override
    public IExpr derivative(int k) {
      return new DerivedFunctionExpr(toData(), n + k);
    }

    @Override
    int degree() {
      return Math.max(0, order - n);
    }

    /**
     * The value at <code>arg</code>.
     *
     * @param x the machine value of <code>arg</code>, {@link Double#NaN} if it isn't numeric
     */
    @AllowNIL
    IExpr valueAt(IExpr arg, double x) {
      if (!Double.isNaN(x)) {
        IExpr value = toData().machineValue(arg, x, n);
        if (value.isPresent()) {
          return value;
        }
      } else if (numericArgumentsOnly) {
        return F.NIL;
      }
      if (pieces == null) {
        pieces = toData().derivedPieces(n);
      }
      return pieces.isPresent() ? F.unaryAST1(pieces, arg) : F.NIL;
    }

    @Override
    public IExpr copy() {
      return new DerivedFunctionExpr(toData(), n);
    }

    @Override
    public boolean equals(final Object obj) {
      return this == obj || (obj instanceof DerivedFunctionExpr
          && n == ((DerivedFunctionExpr) obj).n && fData.equals(((DerivedFunctionExpr) obj).fData));
    }

    @Override
    public int hashCode() {
      return 31 * fData.hashCode() + n;
    }

    @Override
    int compareData(InterpolatingFunctionExpr<?> other) {
      return Integer.compare(n, ((DerivedFunctionExpr) other).n);
    }

    @Override
    public String toString() {
      return "InterpolatingFunction({{" + min + "," + max + "}},<>)";
    }

    @Override
    public String fullFormString() {
      return toString();
    }

    @Override
    public String toHTML() {
      return toString();
    }
  }

  /**
   * Wrapper for a Hermite interpolator model ({@link FieldHermiteInterpolator})
   */
  private static class HermiteFunctionExpr
      extends InterpolatingFunctionExpr<FieldHermiteInterpolator<IExpr>> {
    private static final long serialVersionUID = 5139557783149167160L;

    public HermiteFunctionExpr(final FieldHermiteInterpolator<IExpr> interpolator, double min,
        double max) {
      super(interpolator, min, max);
    }

    /** The interpolator is opaque: shown as its domain and a placeholder for the data. */
    @Override
    public String toString() {
      return "InterpolatingFunction({{" + min + "," + max + "}},<>)";
    }

    @Override
    public String fullFormString() {
      return toString();
    }

    @Override
    public String toHTML() {
      return toString();
    }
  }

  /**
   * How the components of the solution of an ordinary differential equation lie in the state
   * vector of numbers the integrator works with, when they are not simply one real number each at
   * the index of the component: a component may be a vector of numbers, and a complex state holds
   * the imaginary parts of all its numbers after the real parts.
   */
  public static final class StateLayout implements java.io.Serializable {
    private static final long serialVersionUID = -2405913370123598471L;

    /**
     * Where the numbers of every component start, and one past the last one, or <code>null</code>
     * if every component is one number at its own index.
     */
    private final int[] start;

    /**
     * <code>true</code> for a component which is a vector of numbers, or <code>null</code> if none
     * is.
     */
    private final boolean[] vector;

    /**
     * The dimensions of a component which is a matrix, whose numbers lie row by row, and
     * <code>null</code> for the others; <code>null</code> if none is.
     */
    private final int[][] dimensions;

    /** The number of real parts, <code>0</code> if the state is real. */
    private final int imaginaryOffset;

    /**
     * @param start where the numbers of every component start, and one past the last one, or
     *        <code>null</code> if every component is one number
     * @param vector <code>true</code> for a component which is a vector, or <code>null</code>
     * @param components the number of components
     * @param complex <code>true</code> if the numbers are complex
     */
    public StateLayout(int[] start, boolean[] vector, int components, boolean complex) {
      this(start, vector, null, components, complex);
    }

    /**
     * @param start where the numbers of every component start, and one past the last one, or
     *        <code>null</code> if every component is one number
     * @param vector <code>true</code> for a component which is a vector or a matrix, or
     *        <code>null</code>
     * @param dimensions the dimensions of every component which is a matrix, or <code>null</code>
     * @param components the number of components
     * @param complex <code>true</code> if the numbers are complex
     */
    public StateLayout(int[] start, boolean[] vector, int[][] dimensions, int components,
        boolean complex) {
      this.start = start;
      this.vector = vector;
      this.dimensions = dimensions;
      this.imaginaryOffset = complex ? (start == null ? components : start[components]) : 0;
    }

    /** <code>true</code> if the numbers are complex. */
    public boolean isComplex() {
      return imaginaryOffset > 0;
    }

    /** The length of the state vector of <code>components</code> components. */
    public int length(int components) {
      int real = start == null ? components : start[components];
      return isComplex() ? 2 * real : real;
    }

    /**
     * The dimensions of component <code>component</code>, or <code>null</code> if it isn't a matrix.
     */
    public int[] dimensions(int component) {
      return dimensions == null ? null : dimensions[component];
    }

    /** The dimensions of the value of component <code>component</code>, empty for a number. */
    private int[] outputDimensions(int component) {
      return isVector(component) ? shape(component, start(component + 1) - start(component))
          : new int[0];
    }

    private int start(int component) {
      return start == null ? component : start[component];
    }

    private boolean isVector(int component) {
      return vector != null && vector[component];
    }

    /** The value of component <code>component</code> of <code>state</code>. */
    public IExpr read(double[] state, int component) {
      return read(index -> number(state, index), component);
    }

    /** The component <code>component</code> with the elements <code>elements</code>. */
    public IExpr read(IExpr[] elements, int component) {
      return read(index -> elements[index], component);
    }

    private IExpr read(IntFunction<IExpr> element, int component) {
      final int first = start(component);
      if (!isVector(component)) {
        return element.apply(first);
      }
      final int width = start(component + 1) - first;
      final int[] shape = shape(component, width);
      return read(element, first, width, shape, 0);
    }

    private static IExpr read(IntFunction<IExpr> element, int first, int width, int[] shape,
        int level) {
      final int length = shape[level];
      final int part = width / length;
      final IASTAppendable list = F.ListAlloc(length);
      for (int k = 0; k < length; k++) {
        list.append(level + 1 == shape.length ? element.apply(first + k)
            : read(element, first + k * part, part, shape, level + 1));
      }
      return list;
    }

    private int[] shape(int component, int width) {
      return dimensions != null && dimensions[component] != null ? dimensions[component]
          : new int[] {width};
    }

    private IExpr number(double[] state, int index) {
      return isComplex() ? F.complexNum(state[index], state[imaginaryOffset + index])
          : F.num(state[index]);
    }

    /**
     * Store the numeric value <code>value</code> as component <code>component</code> of
     * <code>state</code>.
     *
     * @return <code>false</code> if it has not the shape of the component, or isn't numeric; the
     *         numbers of the component are then {@link Double#NaN}
     */
    public boolean write(IExpr value, double[] state, int component) {
      return write(value, (number, index) -> writeNumber(number, state, index), component);
    }

    /**
     * Store the elements of <code>value</code> as component <code>component</code> of
     * <code>elements</code>.
     *
     * @return <code>false</code> if it has not the shape of the component
     */
    public boolean write(IExpr value, IExpr[] elements, int component) {
      return write(value, (element, index) -> {
        elements[index] = element;
        return element.isPresent() && !element.isList();
      }, component);
    }

    private boolean write(IExpr value, ObjIntPredicate<IExpr> element, int component) {
      final int first = start(component);
      if (!isVector(component)) {
        return element.test(value, first);
      }
      final int width = start(component + 1) - first;
      return write(value, element, first, width, shape(component, width), 0);
    }

    private static boolean write(IExpr value, ObjIntPredicate<IExpr> element, int first,
        int width, int[] shape, int level) {
      if (value.isSparseArray()) {
        value = value.normal(false);
      }
      final int length = shape[level];
      final int part = width / length;
      final boolean isList = value.isList() && value.argSize() == length;
      boolean written = isList;
      for (int k = 0; k < length; k++) {
        final IExpr entry = isList ? value.getAt(k + 1) : F.NIL;
        written &= level + 1 == shape.length ? element.test(entry, first + k)
            : write(entry, element, first + k * part, part, shape, level + 1);
      }
      return written;
    }

    /** Stores a value at an index. */
    private interface ObjIntPredicate<T> {
      boolean test(T value, int index);
    }

    private boolean writeNumber(IExpr value, double[] state, int index) {
      double re = Double.NaN;
      double im = Double.NaN;
      if (value.isPresent()) {
        if (value.isReal()) {
          re = value.evalf();
          im = 0.0;
        } else if (isComplex() && value.isNumber()) {
          org.hipparchus.complex.Complex c = value.evalfc();
          re = c.getReal();
          im = c.getImaginary();
        } else if (!isComplex()) {
          re = value.evalfNaN();
        }
      }
      state[index] = re;
      if (isComplex()) {
        state[imaginaryOffset + index] = im;
      }
      return !Double.isNaN(re) && !Double.isNaN(im);
    }
  }

  /**
   * Wrapper for the solution of an ordinary differential equation, held as the continuous extension
   * the integrator built while it stepped.
   *
   * <p>
   * Sampling the integrator's own dense output is both more accurate and cheaper than laying the
   * solution on a grid and fitting it a second time: the fit would add its own error - for
   * <code>E^x</code> on a grid of <code>0.1</code> roughly <code>10^-5</code>, against the
   * <code>10^-12</code> the integrator was asked for - and would need one stored row per grid
   * point, where the model stores one interpolator per step it actually took.
   *
   * <p>
   * Initial conditions given at an interior point are integrated once in each direction, so up to
   * two models are held and the one covering the requested point is asked for the value. They
   * cannot be joined into one: {@link DenseOutputModel#append} rejects a model running the other
   * way with a propagation direction mismatch.
   */
  private static class ODEFunctionExpr extends InterpolatingFunctionExpr<DenseOutputModel[]> {
    private static final long serialVersionUID = 8127358036442621281L;

    /** The component of the state vector this function reads. */
    private final int component;

    /**
     * The last component of the block holding <code>y, y', ..., y^(n-1)</code> of the function this
     * one belongs to: the derivative of a component before it is the next component.
     */
    private final int blockEnd;

    /** <code>true</code> for the derivative of the state component, not its value. */
    private final boolean stateDerivative;

    /** The number of derivatives of the derivative of the state component. */
    private int higherDerivatives = 0;

    /** The step used last by {@link #higherDerivative(StepTimesOutputModel, double)}. */
    private transient volatile StepDerivative lastStep = null;

    /** The point the initial conditions were given at, separating the two directions. */
    private final double t0;

    /** The state at <code>t0</code>: the value on a domain of the single point <code>t0</code>. */
    private double[] initialState = null;

    /**
     * Where the components lie in the state, or <code>null</code> if each is one real number at
     * its own index.
     */
    private StateLayout layout = null;

    /**
     * The state after a <code>WhenEvent</code> action at <code>max</code>, the end of the forward
     * model, or <code>null</code>. No step follows such an action, so the model doesn't hold it.
     */
    private double[] finalState = null;

    /**
     * @param forward the model covering <code>[t0, max]</code>, or <code>null</code>
     * @param backward the model covering <code>[min, t0]</code>, or <code>null</code>
     * @param t0 the point the initial conditions were given at
     * @param component the component of the state vector this function reads
     * @param min the minimum domain value
     * @param max the maximum domain value
     */
    public ODEFunctionExpr(final DenseOutputModel forward, final DenseOutputModel backward,
        double t0, int component, double min, double max) {
      this(forward, backward, t0, component, component, false, min, max);
    }

    private ODEFunctionExpr(final DenseOutputModel forward, final DenseOutputModel backward,
        double t0, int component, int blockEnd, boolean stateDerivative, double min,
        double max) {
      super(new DenseOutputModel[] {forward, backward}, min, max);
      this.t0 = t0;
      this.component = component;
      this.blockEnd = blockEnd;
      this.stateDerivative = stateDerivative;
    }

    /**
     * The <code>n</code>-th derivative: the next components of the block, after the last one the
     * derivative the integrator computed for it, and from there on the derivatives of the
     * polynomial which continues that one between the steps of the integrator.
     */
    @Override
    public IExpr derivative(int n) {
      int c = component;
      boolean derivativeOfState = stateDerivative;
      int higher = higherDerivatives;
      for (int i = 0; i < n; i++) {
        if (derivativeOfState) {
          higher++;
        } else if (c < blockEnd) {
          c++;
        } else {
          derivativeOfState = true;
        }
      }
      DenseOutputModel[] models = toData();
      if (higher > 0) {
        if (models[0] == null && models[1] == null) {
          return F.NIL;
        }
        for (DenseOutputModel model : models) {
          if (model != null && !(model instanceof StepTimesOutputModel)) {
            // the steps aren't known
            return F.NIL;
          }
        }
      }
      ODEFunctionExpr function = new ODEFunctionExpr(models[0], models[1], t0, c, blockEnd,
          derivativeOfState, min, max);
      function.higherDerivatives = higher;
      function.initialState = initialState;
      function.layout = layout;
      function.finalState = derivativeOfState ? null : finalState;
      return function;
    }

    /**
     * The derivative of the order {@link #higherDerivatives} of the state derivative at
     * <code>t</code>: between two steps of the integrator it is a polynomial, whose Chebyshev
     * expansion is differentiated.
     */
    private double[] higherDerivative(StepTimesOutputModel model, double t) {
      final double[] times = model.getTimes();
      final boolean forward = times[times.length - 1] >= times[0];
      int low = 0;
      int high = times.length - 2;
      while (low < high) {
        final int middle = (low + high + 1) >>> 1;
        if (forward ? times[middle] <= t : times[middle] >= t) {
          low = middle;
        } else {
          high = middle - 1;
        }
      }
      StepDerivative step = lastStep;
      if (step == null || step.model != model || step.index != low) {
        step = new StepDerivative(model, low, times[low], times[Math.min(low + 1, times.length - 1)],
            higherDerivatives);
        lastStep = step;
      }
      return step.valueAt(t);
    }

    /**
     * The value of the solution at <code>t</code>, taken from whichever direction covers it.
     *
     * @param t the point to sample at
     * @return the value of this function's state component
     */
    public IExpr valueAt(double t) {
      DenseOutputModel[] models = toData();
      DenseOutputModel model = (t < t0 && models[1] != null) ? models[1] : models[0];
      if (model == null) {
        // the requested range lies entirely on the other side of t0
        model = models[1];
      }
      if (model == null) {
        // nothing was integrated: the domain is t0 alone
        return stateDerivative ? F.NIL : read(initialState);
      }
      if (finalState != null && !stateDerivative && model == models[0] && t >= max) {
        return read(finalState);
      }
      // at the time of a WhenEvent action two steps meet, the state before the action and the
      // state after it; the solution takes the value after it, which the step beyond t holds
      double end = model.getFinalTime();
      if (end > model.getInitialTime()) {
        t = t > model.getInitialTime() && t < end ? Math.nextUp(t) : t;
      } else {
        t = t < model.getInitialTime() && t > end ? Math.nextDown(t) : t;
      }
      if (higherDerivatives > 0) {
        return read(higherDerivative((StepTimesOutputModel) model, t));
      }
      return read(stateDerivative ? model.getInterpolatedState(t).getPrimaryDerivative()
          : model.getInterpolatedState(t).getPrimaryState());
    }

    /**
     * The times the integrator stepped to, ascending, as <code>{{t1}, {t2}, ...}</code>, or
     * {@link F#NIL} if the models didn't record them.
     */
    IExpr grid() {
      DenseOutputModel[] models = toData();
      java.util.TreeSet<Double> times = new java.util.TreeSet<Double>();
      for (DenseOutputModel model : models) {
        if (model == null) {
          continue;
        }
        if (!(model instanceof StepTimesOutputModel)) {
          return F.NIL;
        }
        for (double t : ((StepTimesOutputModel) model).getTimes()) {
          if (t >= min && t <= max) {
            times.add(t);
          }
        }
      }
      if (times.isEmpty()) {
        times.add(t0);
      }
      IASTAppendable grid = F.ListAlloc(times.size());
      for (double t : times) {
        grid.append(F.list(F.num(t)));
      }
      return grid;
    }

    /** This function's component of the state vector <code>state</code>. */
    private IExpr read(double[] state) {
      return layout == null ? F.num(state[component]) : layout.read(state, component);
    }

    /** The same solution component of the same integration, or its same derivative. */
    @Override
    public boolean equals(final Object obj) {
      if (this == obj) {
        return true;
      }
      if (obj == null || obj.getClass() != getClass()) {
        return false;
      }
      ODEFunctionExpr other = (ODEFunctionExpr) obj;
      DenseOutputModel[] models = toData();
      DenseOutputModel[] otherModels = other.toData();
      return models[0] == otherModels[0] && models[1] == otherModels[1]
          && component == other.component && stateDerivative == other.stateDerivative
          && higherDerivatives == other.higherDerivatives
          && t0 == other.t0 && min == other.min && max == other.max
          && initialState == other.initialState && layout == other.layout;
    }

    @Override
    public int hashCode() {
      DenseOutputModel[] models = toData();
      return java.util.Objects.hash(System.identityHashCode(models[0]),
          System.identityHashCode(models[1]), component, stateDerivative, higherDerivatives, t0);
    }

    @Override
    int compareData(InterpolatingFunctionExpr<?> other) {
      final ODEFunctionExpr function = (ODEFunctionExpr) other;
      // the models first: the functions of one integration stay together, in the order of their
      // derivatives
      for (int i = 0; i < 2; i++) {
        int c = Integer.compare(System.identityHashCode(toData()[i]),
            System.identityHashCode(function.toData()[i]));
        if (c != 0) {
          return c;
        }
      }
      int c = Integer.compare(component, function.component);
      if (c == 0) {
        c = Boolean.compare(stateDerivative, function.stateDerivative);
      }
      return c != 0 ? c : Integer.compare(higherDerivatives, function.higherDerivatives);
    }

    @Override
    public IExpr copy() {
      DenseOutputModel[] models = toData();
      ODEFunctionExpr function = new ODEFunctionExpr(models[0], models[1], t0, component,
          blockEnd, stateDerivative, min, max);
      function.higherDerivatives = higherDerivatives;
      function.initialState = initialState;
      function.layout = layout;
      function.finalState = finalState;
      return function;
    }

    /**
     * The model is opaque, so it is shown as the domain it is defined on, followed by a placeholder
     * for the data.
     */
    @Override
    public String toString() {
      return "InterpolatingFunction({{" + min + "," + max + "}},<>)";
    }

    /**
     * The stored data is an array of integrator models, whose own <code>toString</code> is the bare
     * Java identity. Show the same opaque form the other outputs use instead of leaking it.
     */
    @Override
    public String fullFormString() {
      return toString();
    }

    @Override
    public String toHTML() {
      return toString();
    }
  }

  /** A component of the solution of differential equations in more than machine precision. */
  private static final class TaylorFunctionExpr extends InterpolatingFunctionExpr<ApfloatTaylorModel> {
    private static final long serialVersionUID = 1408735630924410837L;

    private final int component;
    private final int derivativeOrder;

    TaylorFunctionExpr(ApfloatTaylorModel model, int component, int derivativeOrder, double min,
        double max) {
      super(model, min, max);
      this.component = component;
      this.derivativeOrder = derivativeOrder;
    }

    /**
     * The value at the real number <code>x</code>: with the precision of the solution for an exact
     * number, with no more than its own precision for an inexact one.
     */
    IExpr valueAt(IExpr x) {
      final ApfloatTaylorModel model = toData();
      if (x.isMachineNumber()) {
        return F.num(model.valueAt(x.evalf(), component, derivativeOrder));
      }
      final IExpr number = EvalEngine.get().evalN(x, model.workingDigits());
      if (!(number instanceof IReal)) {
        return F.NIL;
      }
      long digits = model.precision();
      if (x instanceof INum) {
        digits = Math.min(digits, ((INum) x).precision());
      }
      return F.num(
          model.valueAt(((IReal) number).apfloatValue(), component, derivativeOrder, digits));
    }

    @Override
    public IExpr derivative(int n) {
      return withDomainOf(
          new TaylorFunctionExpr(toData(), component, derivativeOrder + n, min, max));
    }

    private IExpr withDomainOf(TaylorFunctionExpr function) {
      function.exactDomain = exactDomain;
      return function;
    }

    /** The ends of the steps as <code>{{t1}, {t2}, ...}</code>. */
    IAST grid() {
      final double[] stepTimes = toData().stepTimes();
      IASTAppendable grid = F.ListAlloc(stepTimes.length + 1);
      for (double t : stepTimes) {
        grid.append(F.list(F.num(t)));
      }
      grid.append(F.list(F.num(max)));
      return grid;
    }

    @Override
    public boolean equals(final Object obj) {
      if (this == obj) {
        return true;
      }
      if (obj == null || obj.getClass() != getClass()) {
        return false;
      }
      TaylorFunctionExpr other = (TaylorFunctionExpr) obj;
      return toData() == other.toData() && component == other.component
          && derivativeOrder == other.derivativeOrder && min == other.min && max == other.max;
    }

    @Override
    public int hashCode() {
      return java.util.Objects.hash(System.identityHashCode(toData()), component,
          derivativeOrder);
    }

    @Override
    int compareData(InterpolatingFunctionExpr<?> other) {
      final TaylorFunctionExpr function = (TaylorFunctionExpr) other;
      int c = Integer.compare(System.identityHashCode(toData()),
          System.identityHashCode(function.toData()));
      if (c == 0) {
        c = Integer.compare(component, function.component);
      }
      return c != 0 ? c : Integer.compare(derivativeOrder, function.derivativeOrder);
    }

    @Override
    public IExpr copy() {
      return withDomainOf(
          new TaylorFunctionExpr(toData(), component, derivativeOrder, min, max));
    }

    @Override
    public String toString() {
      return "InterpolatingFunction({{" + min + "," + max + "}},<>)";
    }

    @Override
    public String fullFormString() {
      return toString();
    }

    @Override
    public String toHTML() {
      return toString();
    }
  }

  /** The component <code>component</code> of a solution in more than machine precision. */
  public static InterpolatingFunctionExpr<?> newInstance(ApfloatTaylorModel model, int component,
      double min, double max) {
    return new TaylorFunctionExpr(model, component, 0, min, max);
  }

  /**
   * A derivative of the derivative of the state between the start and the end of one step of an
   * integrator, as a Chebyshev expansion for every number of the state.
   */
  private static final class StepDerivative {
    /**
     * At least {@link #NOISE_COEFFICIENTS} more nodes than the interpolation polynomials of any
     * integrator have coefficients.
     */
    private static final int NODES = 24;

    /** The number of the last coefficients, which are nothing but rounding errors. */
    private static final int NOISE_COEFFICIENTS = 4;

    private final DenseOutputModel model;
    private final int index;
    private final double middle;
    private final double half;
    private final double[][] coefficients;

    StepDerivative(DenseOutputModel model, int index, double start, double end, int order) {
      this.model = model;
      this.index = index;
      this.middle = 0.5 * (start + end);
      this.half = 0.5 * (end - start);
      final double[][] samples = new double[NODES][];
      for (int j = 0; j < NODES; j++) {
        samples[j] =
            model.getInterpolatedState(middle + half * Math.cos(Math.PI * (j + 0.5) / NODES))
                .getPrimaryDerivative();
      }
      this.coefficients = new double[samples[0].length][];
      for (int i = 0; i < coefficients.length; i++) {
        double[] c = new double[NODES];
        double largest = 0.0;
        for (int k = 0; k < NODES; k++) {
          double sum = 0.0;
          for (int j = 0; j < NODES; j++) {
            sum += samples[j][i] * Math.cos(Math.PI * k * (j + 0.5) / NODES);
          }
          c[k] = (k == 0 ? sum : 2.0 * sum) / NODES;
          largest = Math.max(largest, Math.abs(c[k]));
        }
        // the coefficients above the degree of the polynomial are rounding errors, which every
        // differentiation would enlarge, and which outside of the step grow like T(k,x). Their size
        // depends on the integrator; the last ones show it
        double noise = 4.0e-15 * largest;
        for (int k = NODES - NOISE_COEFFICIENTS; k < NODES; k++) {
          noise = Math.max(noise, 10.0 * Math.abs(c[k]));
        }
        int length = NODES;
        while (length > 1 && Math.abs(c[length - 1]) <= noise) {
          length--;
        }
        c = java.util.Arrays.copyOf(c, length);
        for (int n = 0; n < order; n++) {
          c = differentiate(c);
        }
        coefficients[i] = c;
      }
    }

    private double[] differentiate(double[] c) {
      final int n = c.length;
      if (n < 2 || half == 0.0) {
        return new double[1];
      }
      final double[] d = new double[n + 1];
      for (int k = n - 1; k >= 1; k--) {
        d[k - 1] = d[k + 1] + 2.0 * k * c[k] / half;
      }
      d[0] *= 0.5;
      return java.util.Arrays.copyOf(d, n - 1);
    }

    double[] valueAt(double t) {
      final double x = half == 0.0 ? 0.0 : (t - middle) / half;
      final double[] result = new double[coefficients.length];
      for (int i = 0; i < result.length; i++) {
        final double[] c = coefficients[i];
        double b1 = 0.0;
        double b2 = 0.0;
        for (int k = c.length - 1; k >= 1; k--) {
          final double b = 2.0 * x * b1 - b2 + c[k];
          b2 = b1;
          b1 = b;
        }
        result[i] = x * b1 - b2 + c[0];
      }
      return result;
    }
  }

  /**
   * A function of two variables known on a grid - what <code>ListInterpolation</code> of a matrix
   * and <code>NDSolve</code> of a partial differential equation hand back - interpolated by a
   * Hipparchus bicubic spline (<code>InterpolationOrder</code> 3, at least 5 points along each
   * axis) or bilinearly.
   */
  private static class GridFunctionExpr
      extends InterpolatingFunctionExpr<org.hipparchus.analysis.BivariateFunction> {
    private static final long serialVersionUID = -4418066101223771830L;

    /** The domain of the second variable; the first one's is {@link #min} .. {@link #max}. */
    private final double yMin;
    private final double yMax;

    /** The grid points along each axis, or <code>null</code> if they aren't known. */
    private double[] xs = null;
    private double[] ys = null;

    /**
     * The exact grid <code>{{x1, x2, ...}, {y1, y2, ...}}</code> and the exact values on it, or
     * <code>F.NIL</code> if the function was built from inexact data.
     */
    private IAST exactCoordinates = F.NIL;
    private IAST exactValues = F.NIL;

    /**
     * <code>true</code> for scattered points, whose function continues beyond their bounding box,
     * <code>false</code> for a grid, whose function is constant there along the edge.
     */
    private boolean extrapolates = false;

    public GridFunctionExpr(final org.hipparchus.analysis.BivariateFunction function,
        double xMin, double xMax, double yMin, double yMax) {
      super(function, xMin, xMax);
      this.yMin = yMin;
      this.yMax = yMax;
    }

    /**
     * The value at <code>(x, y)</code>; a point outside a grid is taken from its edge, the function
     * of scattered points extrapolates.
     */
    public IExpr valueAt(double x, double y) {
      if (extrapolates) {
        return F.num(toData().value(x, y));
      }
      double cx = Math.max(min, Math.min(max, x));
      double cy = Math.max(yMin, Math.min(yMax, y));
      return F.num(toData().value(cx, cy));
    }

    @Override
    public IExpr copy() {
      GridFunctionExpr function = new GridFunctionExpr(toData(), min, max, yMin, yMax);
      function.xs = xs;
      function.ys = ys;
      function.exactCoordinates = exactCoordinates;
      function.exactValues = exactValues;
      function.extrapolates = extrapolates;
      function.points = points;
      return function;
    }

    @Override
    public String toString() {
      return "InterpolatingFunction({{" + min + "," + max + "},{" + yMin + "," + yMax + "}},<>)";
    }

    @Override
    public String fullFormString() {
      return toString();
    }

    @Override
    public String toHTML() {
      return toString();
    }
  }

  /**
   * The grid of a function: <code>"Coordinates"</code> gives the list of the grid points along
   * each axis, <code>"Grid"</code> the array of the points <code>{x1, x2, ...}</code> and
   * <code>"ValuesOnGrid"</code> the array of the function's values there.
   *
   * @return {@link F#NIL} if the function doesn't know its grid
   */
  private static IExpr gridProperty(InterpolatingFunctionExpr<?> function, String property,
      EvalEngine engine) {
    if (function instanceof GridFunctionExpr) {
      GridFunctionExpr grid = (GridFunctionExpr) function;
      if (grid.exactCoordinates.isPresent()) {
        IAST xs = (IAST) grid.exactCoordinates.arg1();
        IAST ys = (IAST) grid.exactCoordinates.arg2();
        switch (property) {
          case "Coordinates":
            return grid.exactCoordinates;
          case "Grid":
            return xs.map(x -> ys.map(y -> F.list(x, y)));
          default:
            return grid.exactValues;
        }
      }
      if (grid.xs == null || grid.ys == null) {
        if (grid.points.isPresent() && !property.equals("Coordinates")) {
          // scattered points {x, y, f}: no axes, but the list of the points and their values
          return grid.points.map(point -> property.equals("Grid")
              ? F.list(point.first(), point.second())
              : point.last());
        }
        return F.NIL;
      }
      if (property.equals("Coordinates")) {
        return F.list(F.List(grid.xs), F.List(grid.ys));
      }
      IASTAppendable array = F.ListAlloc(grid.xs.length);
      for (double x : grid.xs) {
        IASTAppendable row = F.ListAlloc(grid.ys.length);
        for (double y : grid.ys) {
          row.append(property.equals("Grid") ? F.list(F.num(x), F.num(y)) : grid.valueAt(x, y));
        }
        array.append(row);
      }
      return array;
    }
    if (function instanceof ODEFunctionExpr || function instanceof TaylorFunctionExpr) {
      IExpr grid = function instanceof ODEFunctionExpr ? ((ODEFunctionExpr) function).grid()
          : ((TaylorFunctionExpr) function).grid();
      if (!grid.isList() || property.equals("Grid")) {
        return grid;
      }
      IAST times = ((IAST) grid).map(point -> point.first());
      if (property.equals("Coordinates")) {
        return F.list(times);
      }
      return times.map(t -> engine.evaluate(F.unaryAST1(function, t)));
    }
    if (function.points.isPresent()) {
      switch (property) {
        case "Coordinates":
          return F.list(function.points.map(point -> point.first()));
        case "Grid":
          return function.points.map(point -> F.list(point.first()));
        default:
          if (function instanceof DerivedFunctionExpr) {
            return function.points
                .map(point -> engine.evaluate(F.unaryAST1(function, point.first())));
          }
          // a point {x, y1, y2, ...} has the vector value {y1, y2, ...}
          return function.points
              .map(point -> point.argSize() == 2 ? point.second() : ((IAST) point).rest());
      }
    }
    return F.NIL;
  }

  /**
   * A function of two variables from its values on a grid.
   *
   * @param xs the grid's first axis, strictly increasing
   * @param ys the grid's second axis, strictly increasing
   * @param values <code>values[i][j]</code> at <code>(xs[i], ys[j])</code>
   * @param order the interpolation order: 3 or more asks for a bicubic spline where the grid has
   *        the 5 points along each axis it needs, anything else is bilinear
   */
  public static InterpolatingFunctionExpr newGrid(double[] xs, double[] ys, double[][] values,
      int order) {
    org.hipparchus.analysis.BivariateFunction function;
    if (order >= 3 && xs.length >= 5 && ys.length >= 5) {
      function = new org.hipparchus.analysis.interpolation.PiecewiseBicubicSplineInterpolator()
          .interpolate(xs, ys, values);
    } else {
      function = new org.hipparchus.analysis.interpolation.BilinearInterpolator().interpolate(xs,
          ys, values);
    }
    GridFunctionExpr result =
        new GridFunctionExpr(function, xs[0], xs[xs.length - 1], ys[0], ys[ys.length - 1]);
    result.xs = xs;
    result.ys = ys;
    return result;
  }

  /**
   * A function of two variables from its values at scattered points.
   *
   * @param function the interpolation between the points
   * @param min the lower left corner <code>{xMin, yMin}</code> of the points' bounding box
   * @param max the upper right corner
   * @param points the machine-number points <code>{{x1, y1, f1}, ...}</code>, for the properties
   *        <code>"Grid"</code> and <code>"ValuesOnGrid"</code>
   */
  public static InterpolatingFunctionExpr newScattered(
      org.hipparchus.analysis.BivariateFunction function, double[] min, double[] max,
      IAST points) {
    GridFunctionExpr result = new GridFunctionExpr(function, min[0], max[0], min[1], max[1]);
    result.extrapolates = true;
    result.points = points;
    return result;
  }

  /**
   * Like {@link #newGrid(double[], double[], double[][], int)}, and keeps the exact grid for the
   * properties <code>"Coordinates"</code>, <code>"Grid"</code> and <code>"ValuesOnGrid"</code>.
   *
   * @param coordinates the exact axes <code>{{x1, x2, ...}, {y1, y2, ...}}</code>
   * @param exactValues the exact matrix of the values on the grid
   */
  public static InterpolatingFunctionExpr newGrid(double[] xs, double[] ys, double[][] values,
      int order, IAST coordinates, IAST exactValues) {
    GridFunctionExpr result = (GridFunctionExpr) newGrid(xs, ys, values, order);
    result.exactCoordinates = coordinates;
    result.exactValues = exactValues;
    return result;
  }

  /**
   * A function of one variable known at sample points, interpolated by a Hipparchus Akima spline.
   * Only a numeric argument gives a value; a symbolic one leaves <code>f(x)</code> standing.
   */
  private static class SampledFunctionExpr
      extends InterpolatingFunctionExpr<org.hipparchus.analysis.UnivariateFunction> {
    private static final long serialVersionUID = 2470558337467213207L;

    public SampledFunctionExpr(final org.hipparchus.analysis.UnivariateFunction function,
        double min, double max) {
      super(function, min, max);
    }

    /** The value at <code>x</code>, a point outside the samples taken from their edge. */
    public IExpr valueAt(double x) {
      return F.num(toData().value(Math.max(min, Math.min(max, x))));
    }

    @Override
    public IExpr copy() {
      return new SampledFunctionExpr(toData(), min, max);
    }

    /** The spline is opaque: shown as its domain and a placeholder for the data. */
    @Override
    public String toString() {
      return "InterpolatingFunction({{" + min + "," + max + "}},<>)";
    }

    @Override
    public String fullFormString() {
      return toString();
    }

    @Override
    public String toHTML() {
      return toString();
    }
  }

  /**
   * A function of one variable from its values at sample points.
   *
   * @param xs the sample points, strictly increasing, at least 5 of them
   * @param ys the values at the sample points
   */
  public static InterpolatingFunctionExpr newSampled(double[] xs, double[] ys) {
    return new SampledFunctionExpr(
        new org.hipparchus.analysis.interpolation.AkimaSplineInterpolator().interpolate(xs, ys),
        xs[0], xs[xs.length - 1]);
  }

  /** */
  private static final long serialVersionUID = -3183236658957651705L;

  /**
   * Create a new instance wrapping a {@link FieldHermiteInterpolator}.
   *
   * @param interpolator the hermite interpolator model
   * @param min the minimum domain value
   * @param max the maximum domain value
   * @return a new {@link InterpolatingFunctionExpr} instance
   */
  public static InterpolatingFunctionExpr newInstance(
      final FieldHermiteInterpolator<IExpr> interpolator, double min, double max) {
    return new HermiteFunctionExpr(interpolator, min, max);
  }

  /**
   * Create a new instance wrapping an {@link IAST} interpolator.
   *
   * @param interpolator the AST representing the interpolator
   * @param min the minimum domain value
   * @param max the maximum domain value
   * @return a new {@link InterpolatingFunctionExpr} instance
   */
  public static InterpolatingFunctionExpr newInstance(final IAST interpolator, double min,
      double max) {
    return new ASTFunctionExpr(interpolator, min, max);
  }

  /**
   * Create a new instance wrapping an {@link IAST} interpolator of polynomials of degree
   * <code>order</code>.
   *
   * @param interpolator the AST representing the interpolator
   * @param min the minimum domain value
   * @param max the maximum domain value
   * @param order the degree of the interpolating polynomials
   * @return a new {@link InterpolatingFunctionExpr} instance
   */
  public static InterpolatingFunctionExpr newInstance(final IAST interpolator, double min,
      double max, int order) {
    ASTFunctionExpr function = new ASTFunctionExpr(interpolator, min, max);
    function.order = order;
    return function;
  }

  /**
   * Create a new instance wrapping an {@link UpdatingMultipleLinearRegression} model.
   *
   * @param value the regression model instance
   * @param min the minimum domain value
   * @param max the maximum domain value
   * @return a new {@link InterpolatingFunctionExpr} instance
   */
  public static InterpolatingFunctionExpr newInstance(final UpdatingMultipleLinearRegression value,
      double min, double max) {
    return new InterpolatingFunctionExpr(value, min, max);
  }

  /**
   * Create a new instance wrapping the continuous extension of an integrated ODE.
   *
   * @param forward the model covering <code>[t0, max]</code>, or <code>null</code> if the requested
   *        range does not extend past <code>t0</code>
   * @param backward the model covering <code>[min, t0]</code>, or <code>null</code> if the
   *        requested range does not extend below <code>t0</code>
   * @param t0 the point the initial conditions were given at
   * @param component the component of the state vector this function reads
   * @param min the minimum domain value
   * @param max the maximum domain value
   * @return a new {@link InterpolatingFunctionExpr} instance
   */
  public static InterpolatingFunctionExpr newInstance(final DenseOutputModel forward,
      final DenseOutputModel backward, double t0, int component, double min, double max) {
    return new ODEFunctionExpr(forward, backward, t0, component, min, max);
  }

  /**
   * Create a new instance for component <code>component</code> of the solution of an ODE, whose
   * derivatives are the components up to <code>blockEnd</code>.
   */
  public static InterpolatingFunctionExpr newInstance(final DenseOutputModel forward,
      final DenseOutputModel backward, double t0, int component, int blockEnd, double min,
      double max) {
    return new ODEFunctionExpr(forward, backward, t0, component, blockEnd, false, min, max);
  }

  /**
   * Create a new instance for component <code>component</code> of the solution of an ODE, whose
   * derivatives are the components up to <code>blockEnd</code>, and whose components lie in the
   * state as <code>layout</code> says.
   *
   * @param layout where the components lie in the state, or <code>null</code> if each is one real
   *        number at its own index
   */
  public static InterpolatingFunctionExpr newInstance(final DenseOutputModel forward,
      final DenseOutputModel backward, double t0, int component, int blockEnd, double min,
      double max, StateLayout layout) {
    return newInstance(forward, backward, t0, component, blockEnd, min, max, layout, null);
  }

  /**
   * Create a new instance for component <code>component</code> of the solution of an ODE, as
   * {@link #newInstance(DenseOutputModel, DenseOutputModel, double, int, int, double, double,
   * StateLayout)} does.
   *
   * @param finalState the state after a <code>WhenEvent</code> action at <code>max</code>, which
   *        the forward model doesn't hold, or <code>null</code>
   */
  public static InterpolatingFunctionExpr newInstance(final DenseOutputModel forward,
      final DenseOutputModel backward, double t0, int component, int blockEnd, double min,
      double max, StateLayout layout, double[] finalState) {
    ODEFunctionExpr function =
        new ODEFunctionExpr(forward, backward, t0, component, blockEnd, false, min, max);
    function.layout = layout;
    function.finalState = forward != null ? finalState : null;
    return function;
  }

  /**
   * The <code>n</code>-th derivative of this function, or {@link F#NIL} if it isn't known.
   *
   * @param n a positive order
   */
  public IExpr derivative(int n) {
    return F.NIL;
  }

  /**
   * The derivative of this function, of the order <code>orders[i]</code> in its
   * <code>i</code>-th variable, as an interpolating function of its own.
   *
   * @param orders the non-negative orders of differentiation, one for each variable
   * @return {@link F#NIL} if the derivative can't be built from the stored model
   */
  public IExpr derivative(int[] orders) {
    return orders.length == 1 && orders[0] > 0 ? derivative(orders[0]) : F.NIL;
  }

  /**
   * Create a new instance for the solution of an ODE on the single point <code>t0</code>, where
   * nothing is integrated and the function is the initial value.
   *
   * @param initialState the state vector at <code>t0</code>
   * @param t0 the point the initial conditions were given at
   * @param component the component of the state vector this function reads
   * @return a new {@link InterpolatingFunctionExpr} instance
   */
  public static InterpolatingFunctionExpr newInstance(final double[] initialState, double t0,
      int component) {
    return newInstance(initialState, t0, component, null);
  }

  /**
   * Create a new instance for the solution of an ODE on the single point <code>t0</code>, whose
   * components lie in the state as <code>layout</code> says.
   *
   * @param layout where the components lie in the state, or <code>null</code> if each is one real
   *        number at its own index
   */
  public static InterpolatingFunctionExpr newInstance(final double[] initialState, double t0,
      int component, StateLayout layout) {
    ODEFunctionExpr function = new ODEFunctionExpr(null, null, t0, component, t0, t0);
    function.initialState = initialState;
    function.layout = layout;
    return function;
  }

  /**
   * Protected constructor used by concrete subclasses and factory methods.
   *
   * @param function the underlying model to store as data
   * @param min the minimum domain value (inclusive)
   * @param max the maximum domain value (inclusive)
   */
  protected InterpolatingFunctionExpr(final T function, double min, double max) {
    super(S.InterpolatingFunction, function);
    this.min = min;
    this.max = max;
  }

  /**
   * Equality checks consider the wrapped model data for equivalence.
   *
   * @param obj the object to compare with
   * @return {@code true} if the underlying data is equal, {@code false} otherwise
   */
  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof ODEFunctionExpr || obj instanceof GridInterpolatingFunctionExpr
        || obj instanceof DerivedFunctionExpr) {
      // they compare more than the model, so they only equal their own kind
      return false;
    }
    if (obj instanceof InterpolatingFunctionExpr) {
      return fData.equals(((InterpolatingFunctionExpr) obj).fData);
    }
    return false;
  }

  @Override
  public int hashCode() {
    return (fData == null) ? 461 : 461 + fData.hashCode();
  }

  /**
   * Returns the expression hierarchy id for interpolated functions.
   *
   * @return the hierarchy id
   */
  @Override
  public int hierarchy() {
    return INTERPOLATEDFUNCTONID;
  }

  /**
   * Evaluate an AST that has this interpolating function as head and a single argument.
   * <p>
   * Behavior:
   * <ul>
   * <li>If the head is an {@link InterpolatingFunctionExpr} and the AST has one argument, attempt
   * to evaluate the argument to a numeric value.</li>
   * <li>If numeric and outside {@code [min, max]} a warning message is emitted via
   * {@link Errors#printMessage} indicating extrapolation will be used.</li>
   * <li>If the head is a {@link HermiteFunctionExpr} and the stored model is a
   * {@link FieldHermiteInterpolator}, the interpolator is invoked and a numeric result (or list) is
   * returned.</li>
   * <li>If the head is an {@link ASTFunctionExpr} and the stored model is an {@link IAST}, the
   * interpolator AST is applied to the argument via {@link F#unaryAST1}.</li>
   * <li>For non-numeric/symbolic arguments or unsupported models {@link F#NIL} is returned.</li>
   * </ul>
   *
   * @param ast the AST to evaluate (expected with this interpolator as head)
   * @param engine the evaluation engine (used for error/warning messages)
   * @return the evaluated expression or {@link F#NIL} if not applicable
   */
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    if (ast.head() instanceof GridFunctionExpr && ast.isAST2()) {
      // f(x, y) of a function of two variables: numbers give its value, anything else stays
      double x = ast.arg1().evalfNaN();
      double y = ast.arg2().evalfNaN();
      if (Double.isNaN(x) || Double.isNaN(y)) {
        return F.NIL;
      }
      return ((GridFunctionExpr) ast.head()).valueAt(x, y);
    }
    if (ast.head() instanceof InterpolatingFunctionExpr && ast.isAST1()) {
      IExpr arg1 = ast.arg1();
      if (arg1.isString()) {
        InterpolatingFunctionExpr<?> function = (InterpolatingFunctionExpr<?>) ast.head();
        String property = arg1.toString();
        if (property.equals("Domain")) {
          if (function instanceof GridFunctionExpr) {
            // a function of two variables has a range for each
            GridFunctionExpr grid = (GridFunctionExpr) function;
            return F.list(F.list(F.num(grid.min), F.num(grid.max)),
                F.list(F.num(grid.yMin), F.num(grid.yMax)));
          }
          if (function.exactDomain.isPresent()) {
            return F.list(function.exactDomain);
          }
          return F.list(F.list(F.num(function.min), F.num(function.max)));
        }
        if (property.equals("OutputDimensions")) {
          if (function instanceof ODEFunctionExpr) {
            final ODEFunctionExpr solution = (ODEFunctionExpr) function;
            return solution.layout == null ? F.CEmptyList
                : F.List(solution.layout.outputDimensions(solution.component));
          }
          return function instanceof TaylorFunctionExpr || function instanceof GridFunctionExpr
              ? F.CEmptyList
              : F.NIL;
        }
        if (property.equals("Coordinates") || property.equals("Grid")
            || property.equals("ValuesOnGrid")) {
          return gridProperty(function, property, engine);
        }
        if (property.equals("InterpolationOrder") && (function instanceof ASTFunctionExpr
            || function instanceof DerivedFunctionExpr)) {
          return F.list(F.ZZ(function.degree()));
        }
        return F.NIL;
      }
      if (arg1.isList() && !(ast.head() instanceof GridFunctionExpr)) {
        // the function of one variable at each point of a list
        final IExpr head = ast.head();
        return F.mapList((IAST) arg1, (IExpr point) -> F.unaryAST1(head, point));
      }
      if (arg1.isComplex() || arg1.isComplexNumeric()) {
        return F.NIL;
      }
      boolean evaled = false;
      double value = arg1.evalfNaN();
      // a non-numeric value falls through for symbolic arguments
      if (!Double.isNaN(value)) {
        evaled = true;
        if (value < min || value > max) {
          // Input value `1` lies outside the range of data in the interpolating function.
          // Extrapolation will be used.
          Errors.printMessage(ast.topHead(), "dmval", F.list(F.list(arg1)), engine);
        }
      }
      final IExpr head = ast.head();
      if (head instanceof ODEFunctionExpr) {
        if (evaled) {
          return ((ODEFunctionExpr) head).valueAt(value);
        }
        // a symbolic argument leaves y(x) -> InterpolatingFunction(...)(x) standing, which is what
        // the caller asked for: the model cannot be written out as an expression
      } else if (head instanceof TaylorFunctionExpr) {
        if (evaled) {
          return ((TaylorFunctionExpr) head).valueAt(arg1);
        }
      } else if (head instanceof SampledFunctionExpr) {
        if (evaled) {
          return ((SampledFunctionExpr) head).valueAt(value);
        }
      } else if (head instanceof DelayedValueExpr delayed) {
        if (evaled) {
          return F.num(delayed.machineValue(value));
        }
      } else if (head instanceof HermiteFunctionExpr) {
        if (evaled) {
          InterpolatingFunctionExpr<IAST> function = (InterpolatingFunctionExpr<IAST>) head;
          Object model = function.toData();
          if (model instanceof FieldHermiteInterpolator) {
            FieldHermiteInterpolator<IExpr> interpolator = (FieldHermiteInterpolator<IExpr>) model;
            IExpr[] arr = interpolator.value(arg1);
            if (arr.length == 1) {
              return arr[0];
            }
            return F.List(arr);
          }
        }
      } else if (head instanceof DerivedFunctionExpr) {
        return ((DerivedFunctionExpr) head).valueAt(arg1, value);
      } else if (head instanceof ASTFunctionExpr) {
        ASTFunctionExpr function = (ASTFunctionExpr) head;
        if (evaled) {
          IExpr machineValue = function.machineValue(arg1, value, 0);
          if (machineValue.isPresent()) {
            return machineValue;
          }
        }
        Object model = function.toData();
        if (model instanceof IAST && (evaled || !function.numericArgumentsOnly)) {
          IAST interpolator = (IAST) model;
          return F.unaryAST1(interpolator, arg1);
        }
      }
    }

    return F.NIL;
  }

  @Override
  public IExpr copy() {
    InterpolatingFunctionExpr<T> function = new InterpolatingFunctionExpr<T>(fData, min, max);
    function.exactDomain = exactDomain;
    return function;
  }

  @Override
  public IAST normal(boolean nilIfUnevaluated) {
    Object model = toData();
    if (model instanceof SimpleRegression) {
      SimpleRegression simpleModel = (SimpleRegression) model;
      return F.Plus(F.num(simpleModel.getIntercept()), F.Times(F.num(simpleModel.getSlope()), S.C));
    }
    return F.NIL;
  }
}
