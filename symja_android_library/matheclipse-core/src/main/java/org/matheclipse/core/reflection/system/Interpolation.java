package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import java.util.TreeMap;
import org.hipparchus.analysis.interpolation.FieldHermiteInterpolator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.graphics.ListVectorPlot;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.GridInterpolatingFunctionExpr;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

public class Interpolation extends AbstractFunctionOptionEvaluator {

  public Interpolation() {}

  @Override
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    IExpr result = interpolate(ast, argSize, options, engine, originalAST);
    if (result instanceof InterpolatingFunctionExpr
        && !(result instanceof GridInterpolatingFunctionExpr)) {
      // points at exact abscissae keep them exact in the domain
      IExpr[] domain = exactDomain(ast.arg1());
      if (domain != null) {
        ((InterpolatingFunctionExpr<?>) result).withExactDomain(domain[0], domain[1]);
      }
      if (ast.arg1().has(x -> x.isInexactNumber(), false)) {
        // the pieces of machine numbers are no closed form of the function
        ((InterpolatingFunctionExpr<?>) result).withNumericArgumentsOnly();
      }
      int[] dims = ast.arg1().isMatrix();
      if (dims != null && dims[1] >= 2 && !((InterpolatingFunctionExpr<?>) result).hasPoints()
          && ((IAST) ast.arg1()).forAll(point -> point.first().isReal())) {
        // the points, for the grid properties; one machine number makes all of them machine
        // numbers
        IAST points = sortByAbscissa((IAST) ast.arg1());
        if (points.has(x -> x.isInexactNumber(), false)) {
          IExpr numeric = engine.evalN(points);
          if (numeric.isList()) {
            points = (IAST) numeric;
          }
        }
        ((InterpolatingFunctionExpr<?>) result).withPoints(points);
      }
    }
    return result;
  }

  /**
   * The smallest and the largest abscissa of the points <code>{{x1, ...}, {x2, ...}, ...}</code>,
   * or <code>null</code> unless all of them are rational numbers.
   */
  private static IExpr[] exactDomain(IExpr data) {
    if (!data.isList() || data.argSize() == 0) {
      return null;
    }
    IRational min = null;
    IRational max = null;
    for (IExpr point : (IAST) data) {
      if (!point.isList() || point.argSize() < 2 || !point.first().isRational()) {
        return null;
      }
      IRational x = (IRational) point.first();
      if (min == null || x.isLT(min)) {
        min = x;
      }
      if (max == null || x.isGT(max)) {
        max = x;
      }
    }
    return new IExpr[] {min, max};
  }

  private IExpr interpolate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    if (ast.arg1().isVector() > 0 && ast.arg1().isMatrix() == null) {
      // the values {v1, v2, ...} at the points 1, 2, ...
      IAST values = (IAST) ast.arg1();
      IASTAppendable points = F.ListAlloc(values.argSize());
      for (int i = 1; i <= values.argSize(); i++) {
        points.append(F.List(F.ZZ(i), values.get(i)));
      }
      return evaluate(ast.setAtCopy(1, points), argSize, options, engine, originalAST);
    }
    int[] rowDims = ast.arg1().isMatrix();
    if (rowDims != null && rowDims[1] == 1) {
      // rows {v} of one element are the values themselves
      return evaluate(ast.setAtCopy(1, ((IAST) ast.arg1()).map(row -> row.first())), argSize,
          options, engine, originalAST);
    }
    if (ast.arg1().isList() && ast.arg1().argSize() > 0) {
      IAST data = (IAST) ast.arg1();
      String method = options[0].isAutomatic() ? "" : options[0].toString();
      IExpr orderOption = options.length > 1 ? options[1] : S.Automatic;
      IExpr function = F.NIL;
      if ("Spline".equals(method)) {
        function = spline(data, orderOption, engine);
        if (function.isNIL()) {
          return F.NIL;
        }
      } else if (method.isEmpty() && data.forAll(row -> row.isList() && row.argSize() >= 2
          && row.first().isList())) {
        // points {{x1, x2, ...}, f, f', f'', ...}
        function = localGrid(data, true, orderOption, engine);
        if (function.isNIL()) {
          return F.NIL;
        }
      } else if (method.isEmpty() && data.forAll(row -> row.isList() && row.argSize() >= 3)) {
        // rows {x1, x2, ..., f} of a function of several variables
        function = localGrid(data, false, orderOption, engine);
        if (function.isNIL() && isScatteredData(data)) {
          // rows {x, y, f} are a function of two variables, never a vector-valued one; points
          // given twice or all on a line leave the call unevaluated
          function = scattered(data, orderOption, engine);
          if (function.isNIL()) {
            return F.NIL;
          }
        }
      }
      if (function.isPresent()) {
        return argSize == 2 ? engine.evaluate(F.unaryAST1(function, ast.arg2())) : function;
      }
    }
    IExpr tensorValued = tensorValued(ast, argSize, originalAST, engine);
    if (tensorValued.isPresent()) {
      return tensorValued;
    }
    int[] dims = ast.arg1().isMatrix();
    if (dims != null && dims[0] >= 2 && dims[1] >= 2) {
      // the pieces are built from neighbouring points, which need ascending abscissas
      IAST sortedPoints = sortByAbscissa((IAST) ast.arg1());
      if (sortedPoints != ast.arg1()) {
        ast = ast.setAtCopy(1, sortedPoints);
      }
      String method = "";
      IExpr option = options[0];
      if (!option.isAutomatic()) {
        method = option.toString();
      }
      if ("Hermite".equalsIgnoreCase(method) && dims[1] == 2) {
        // without derivatives given at the points: the local polynomials of the default method,
        // not one polynomial through all points
        method = "";
      }
      int order = options.length > 1 && !options[1].isAutomatic() ? options[1].toIntDefault() : 3;
      if (order == 0 && method.isEmpty()) {
        IExpr steps = stepPieces((IAST) ast.arg1(), engine);
        return argSize == 2 && steps.isPresent() ? F.unaryAST1(steps, ast.arg2()) : steps;
      }
      if (order < 1) {
        return F.NIL;
      }
      if (order > dims[0] - 1 && method.isEmpty()) {
        // Requested order is too high; order has been reduced to `1`.
        order = dims[0] - 1;
        Errors.printMessage(S.Interpolation, "inhr", F.list(F.list(F.ZZ(order))), engine);
        IExpr reduced = polynomialPieces((IAST) ast.arg1(), dims[0], order, engine);
        return argSize == 2 && reduced.isPresent() ? F.unaryAST1(reduced, ast.arg2()) : reduced;
      }
      // the call without its options: Interpolation(data) or Interpolation(data, x)
      IAST call = argSize < ast.argSize() ? ast.copyUntil(argSize + 1) : ast;
      IExpr temp = order == 3 ? interpolation(call, dims, method, engine)
          : method.isEmpty() ? polynomialPieces((IAST) ast.arg1(), dims[0], order, engine)
              : F.NIL;
      if (temp instanceof InterpolatingFunctionExpr) {
        if (argSize == 2) {
          InterpolatingFunctionExpr ipf = (InterpolatingFunctionExpr) temp;
          return F.unaryAST1(ipf, ast.arg2());
        }
      }
      return temp;
    }
    return F.NIL;
  }

  /**
   * The rows <code>{x, f, ...}</code> of <code>points</code> sorted by their real abscissa
   * <code>x</code>.
   *
   * @return <code>points</code> itself if the abscissas are already ascending or aren't all real
   *         numbers
   */
  private static IAST sortByAbscissa(IAST points) {
    double[] abscissas = new double[points.argSize()];
    boolean ascending = true;
    for (int i = 1; i < points.size(); i++) {
      IExpr x = points.get(i).first();
      if (!x.isReal()) {
        return points;
      }
      abscissas[i - 1] = x.evalf();
      if (i > 1 && abscissas[i - 1] < abscissas[i - 2]) {
        ascending = false;
      }
    }
    if (ascending) {
      return points;
    }
    Integer[] order = new Integer[abscissas.length];
    for (int i = 0; i < order.length; i++) {
      order[i] = i;
    }
    java.util.Arrays.sort(order, (i, j) -> Double.compare(abscissas[i], abscissas[j]));
    IASTAppendable sorted = F.ListAlloc(order.length);
    for (int i : order) {
      sorted.append(points.get(i + 1));
    }
    return sorted;
  }

  /**
   * The interpolation orders of the <code>dimension</code> axes from the
   * <code>InterpolationOrder</code> option: <code>3</code> by default, one order for all axes or a
   * list of one order for each.
   *
   * @return <code>null</code> if the option isn't one of these
   */
  private static int[] interpolationOrders(IExpr option, int dimension) {
    int[] orders = new int[dimension];
    if (option.isAutomatic()) {
      Arrays.fill(orders, 3);
      return orders;
    }
    if (option.isList()) {
      if (option.argSize() != dimension) {
        return null;
      }
      for (int i = 0; i < dimension; i++) {
        orders[i] = option.getAt(i + 1).toIntDefault();
        if (orders[i] < 1) {
          return null;
        }
      }
      return orders;
    }
    int order = option.toIntDefault();
    if (order < 1) {
      return null;
    }
    Arrays.fill(orders, order);
    return orders;
  }

  /**
   * The values in <code>data</code> must all be of one shape: numbers, or tensors of the same
   * dimensions.
   */
  private static boolean sameShape(IExpr value, IExpr first, EvalEngine engine) {
    if (!value.isList() && !first.isList()) {
      return true;
    }
    return engine.evaluate(F.Dimensions(value)).equals(engine.evaluate(F.Dimensions(first)));
  }

  /**
   * Local polynomial interpolation of the points of a complete grid, in one variable also through
   * the derivatives given at the points.
   *
   * @param data the points <code>{{x1, x2, ...}, f}</code> or in one variable
   *        <code>{{x}, f, f', f'', ...}</code> if <code>pairs</code>, otherwise the rows
   *        <code>{x1, x2, ..., f}</code>
   * @return {@link F#NIL} if the points don't make up a complete grid
   */
  private static IExpr localGrid(IAST data, boolean pairs, IExpr orderOption,
      EvalEngine engine) {
    final int rows = data.argSize();
    int dimension = -1;
    IAST[] tuples = new IAST[rows];
    IExpr[][] conditions = new IExpr[rows][];
    for (int r = 0; r < rows; r++) {
      IAST row = (IAST) data.get(r + 1);
      IAST tuple = pairs ? (IAST) row.first() : row.copyUntil(row.argSize());
      int valueStart = pairs ? 2 : row.argSize();
      if (dimension < 0) {
        dimension = tuple.argSize();
      }
      if (tuple.argSize() != dimension || dimension == 0 || !tuple.forAll(x -> x.isReal())) {
        return F.NIL;
      }
      IExpr[] values = new IExpr[row.argSize() - valueStart + 1];
      if (dimension > 1 && values.length != 1) {
        // only a function of one variable takes derivatives at its points
        return F.NIL;
      }
      for (int i = 0; i < values.length; i++) {
        values[i] = row.get(valueStart + i);
        if (!sameShape(values[i], r == 0 ? values[0] : conditions[0][0], engine)) {
          return F.NIL;
        }
      }
      tuples[r] = tuple;
      conditions[r] = values;
    }
    // the coordinates along each axis, in increasing order
    IExpr[][] coordinates = new IExpr[dimension][];
    double[][] coordinatesN = new double[dimension][];
    int total = 1;
    for (int axis = 0; axis < dimension; axis++) {
      TreeMap<Double, IExpr> distinct = new TreeMap<Double, IExpr>();
      for (IAST tuple : tuples) {
        distinct.putIfAbsent(tuple.get(axis + 1).evalf(), tuple.get(axis + 1));
      }
      if (distinct.size() < 2) {
        return F.NIL;
      }
      coordinates[axis] = distinct.values().toArray(new IExpr[0]);
      coordinatesN[axis] = new double[distinct.size()];
      int i = 0;
      for (Double x : distinct.keySet()) {
        coordinatesN[axis][i++] = x;
      }
      total *= distinct.size();
      if (total > rows) {
        return F.NIL;
      }
    }
    if (total != rows) {
      // not a complete grid
      return F.NIL;
    }
    IExpr[][] gridData = new IExpr[rows][];
    for (int r = 0; r < rows; r++) {
      int index = 0;
      for (int axis = 0; axis < dimension; axis++) {
        int position =
            Arrays.binarySearch(coordinatesN[axis], tuples[r].get(axis + 1).evalf());
        index = index * coordinatesN[axis].length + position;
      }
      if (gridData[index] != null) {
        // a point given twice
        return F.NIL;
      }
      gridData[index] = conditions[r];
    }
    int[] orders = interpolationOrders(orderOption, dimension);
    if (orders == null) {
      return F.NIL;
    }
    return GridInterpolatingFunctionExpr.newLocal(coordinates, gridData, orders, engine);
  }

  /** Whether all rows of <code>data</code> are three real numbers <code>{x, y, f}</code>. */
  private static boolean isScatteredData(IAST data) {
    return data.forAll(
        row -> row.isList() && row.argSize() == 3 && ((IAST) row).forAll(x -> x.isReal()));
  }

  /**
   * The piecewise linear function of two variables through the scattered points
   * <code>{{x1, y1, f1}, {x2, y2, f2}, ...}</code>, which don't form a complete grid: linear on
   * each triangle of the Delaunay triangulation of the points <code>{x, y}</code>, and continued
   * linearly from the nearest triangle outside of them. Any order other than <code>1</code> or
   * <code>All</code> prints <code>Interpolation::udeg</code>, and data other than machine numbers
   * print <code>Interpolation::umprec</code> and are taken as machine numbers. A value outside
   * the triangles prints <code>InterpolatingFunction::femdmval</code>.
   *
   * @param data rows of three real numbers, see {@link #isScatteredData(IAST)}
   * @return <code>F.NIL</code> unless there are at least three distinct points <code>{x, y}</code>
   *         not all on a line; a point given twice prints <code>Interpolation::indp</code>, points
   *         without triangles <code>Interpolation::umesh</code>
   */
  private static @AllowNIL IExpr scattered(IAST data, IExpr orderOption, EvalEngine engine) {
    int n = data.argSize();
    java.util.List<double[]> points = new java.util.ArrayList<double[]>(n);
    java.util.List<double[]> values = new java.util.ArrayList<double[]>(n);
    java.util.Set<java.util.List<Double>> distinct = new java.util.HashSet<java.util.List<Double>>();
    IASTAppendable machinePoints = F.ListAlloc(n);
    for (IExpr row : data) {
      double x = row.first().evalf();
      double y = row.second().evalf();
      double f = row.getAt(3).evalf();
      if (!distinct.add(java.util.Arrays.asList(x, y))) {
        // There are duplicated abscissa points in `1`.
        return Errors.printMessage(S.Interpolation, "indp",
            F.list(F.mapList(data, r -> F.list(r.first(), r.second()))), engine);
      }
      points.add(new double[] {x, y});
      // the scalar value is the first component of a plane vector field
      values.add(new double[] {f, 0.0});
      machinePoints.append(F.list(F.num(x), F.num(y), F.num(f)));
    }
    double[] min = new double[2];
    double[] max = new double[2];
    java.util.function.Function<double[], double[]> field = n < 3 ? null
        : ListVectorPlot.interpolatedField(points, values, min, max,
            p -> Errors.printMessage(S.InterpolatingFunction, "femdmval",
                F.list(F.list(F.num(p[0]), F.num(p[1]))), EvalEngine.get()));
    if (field == null || !(max[0] > min[0]) || !(max[1] > min[1])) {
      // Unable to find a mesh from the points `1` for interpolation.
      return Errors.printMessage(S.Interpolation, "umesh",
          F.list(F.mapList(machinePoints, row -> F.list(row.first(), row.second()))), engine);
    }
    if (!orderOption.isOne() && orderOption != S.All) {
      // Interpolation on unstructured grids is currently only supported for InterpolationOrder->1
      // or InterpolationOrder->All. Order will be reduced to 1.
      Errors.printMessage(S.Interpolation, "udeg", F.CEmptyList, engine);
    }
    if (!data.forAll(row -> ((IAST) row).forAll(x -> x.isMachineNumber()))) {
      // Interpolation on unstructured grids is currently only supported for machine numbers. The
      // data will be coerced to machine precision.
      Errors.printMessage(S.Interpolation, "umprec", F.CEmptyList, engine);
    }
    return InterpolatingFunctionExpr.newScattered((x, y) -> {
      double[] value = field.apply(new double[] {x, y});
      return value == null ? Double.NaN : value[0];
    }, min, max, machinePoints);
  }

  /**
   * The interpolating B-spline of the degree <code>InterpolationOrder</code> through the points
   * <code>{{x1, f1}, {x2, f2}, ...}</code>.
   */
  private static IExpr spline(IAST data, IExpr orderOption, EvalEngine engine) {
    final int n = data.argSize();
    if (n < 2) {
      return F.NIL;
    }
    int[] orders = interpolationOrders(orderOption, 1);
    if (orders == null) {
      return F.NIL;
    }
    TreeMap<Double, IExpr[]> points = new TreeMap<Double, IExpr[]>();
    IExpr first = null;
    for (IExpr row : data) {
      if (!row.isList2()) {
        return F.NIL;
      }
      IExpr x = row.first();
      if (x.isList1()) {
        x = x.first();
      }
      IExpr y = row.second();
      if (!x.isReal()) {
        return F.NIL;
      }
      if (first == null) {
        first = y;
      } else if (!sameShape(y, first, engine)) {
        return F.NIL;
      }
      if (points.put(x.evalf(), new IExpr[] {x, y}) != null) {
        // an abscissa given twice
        return F.NIL;
      }
    }
    IExpr[] xs = new IExpr[n];
    IExpr[] ys = new IExpr[n];
    int i = 0;
    for (IExpr[] point : points.values()) {
      xs[i] = point[0];
      ys[i] = point[1];
      i++;
    }
    GridInterpolatingFunctionExpr function =
        GridInterpolatingFunctionExpr.newSpline(xs, ys, orders[0], engine);
    return function == null ? F.NIL : function;
  }

  /**
   * <code>Interpolation({{x1, v1}, {x2, v2}, ...})</code> with values which are vectors or
   * matrices of one shape: each component is interpolated on its own, and the result gives the
   * tensor of the component values.
   *
   * @return {@link F#NIL} if the values aren't lists of one shape
   */
  private static IExpr tensorValued(IAST ast, int argSize, IAST originalAST, EvalEngine engine) {
    IExpr data = ast.arg1();
    if (!data.isList() || data.argSize() < 2) {
      return F.NIL;
    }
    IExpr shape = null;
    for (IExpr point : (IAST) data) {
      if (!point.isList2() || !point.second().isList()) {
        return F.NIL;
      }
      IExpr pointShape = F.Dimensions(point.second());
      pointShape = engine.evaluate(pointShape);
      if (shape == null) {
        shape = pointShape;
      } else if (!shape.equals(pointShape)) {
        return F.NIL;
      }
    }
    double min = Double.POSITIVE_INFINITY;
    double max = Double.NEGATIVE_INFINITY;
    for (IExpr point : (IAST) data) {
      double abscissa = point.first().evalfNaN();
      if (Double.isNaN(abscissa)) {
        return F.NIL;
      }
      min = Math.min(min, abscissa);
      max = Math.max(max, abscissa);
    }
    IExpr components =
        componentFunctions((IAST) data, F.CEmptyList, (IAST) shape, originalAST, engine);
    if (components.isNIL()) {
      return F.NIL;
    }
    IExpr function =
        InterpolatingFunctionExpr.newInstance((IAST) F.Function(components), min, max);
    return argSize == 2 ? engine.evaluate(F.unaryAST1(function, ast.arg2())) : function;
  }

  /**
   * The tensor of the interpolations of the components at the positions below
   * <code>position</code>, each applied to <code>#1</code>.
   */
  private static IExpr componentFunctions(IAST data, IAST position, IAST shape, IAST originalAST,
      EvalEngine engine) {
    int depth = position.argSize();
    if (depth == shape.argSize()) {
      int[] indices = new int[depth];
      for (int i = 0; i < depth; i++) {
        indices[i] = position.get(i + 1).toIntDefault();
      }
      IASTAppendable componentData = F.ListAlloc(data.argSize());
      for (IExpr point : data) {
        componentData.append(F.list(point.first(), ((IAST) point.second()).getPart(indices)));
      }
      IASTAppendable call = F.ast(S.Interpolation, originalAST.argSize());
      call.append(componentData);
      for (int i = 2; i < originalAST.size(); i++) {
        if (originalAST.get(i).isRuleAST()) {
          call.append(originalAST.get(i));
        }
      }
      IExpr interpolation = engine.evaluate(call);
      if (interpolation.isAST(S.Interpolation)) {
        return F.NIL;
      }
      return F.unaryAST1(interpolation, F.Slot1);
    }
    int size = shape.get(depth + 1).toIntDefault();
    IASTAppendable result = F.ListAlloc(size);
    for (int i = 1; i <= size; i++) {
      IExpr component =
          componentFunctions(data, position.appendClone(F.ZZ(i)), shape, originalAST, engine);
      if (component.isNIL()) {
        return F.NIL;
      }
      result.append(component);
    }
    return result;
  }

  public IExpr interpolation(IAST ast, int[] dims, String method, EvalEngine engine) {
    if (!method.isEmpty()) {
      if ("Hermite".equalsIgnoreCase(method)) {
        return hermiteInterpolate((IAST) ast.arg1(), dims, engine);
      }
      return Errors.printUnknownOptionSetting(ast.topHead(),
          F.Rule(S.Method, F.stringx(method)), ast, engine);
    }
    if ((ast.argSize() == 1 || ast.argSize() == 2) && dims[1] >= 2 && dims[0] >= 4) {
      // the cubic through the 4 points around each interval, not one polynomial through all
      return polynomialPieces((IAST) ast.arg1(), dims[0], 3, engine);
    }
    return F.NIL;
  }

  /**
   * Interpolation with polynomials of the degree <code>order</code>: one through all points where
   * there are no more than <code>order+1</code>, otherwise between two neighbouring points the
   * polynomial through the <code>order+1</code> points nearest to them. A point where two pieces meet
   * belongs to the left one, which only the derivatives show.
   */
  private static IExpr polynomialPieces(IAST matrix, int rows, int order, EvalEngine engine) {
    final double[] range = abscissaRange(matrix, engine);
    if (range == null) {
      return F.NIL;
    }
    final double min = range[0];
    final double max = range[1];
    // symbolic values are weighted linearly with machine number weights, as an interpolating
    // function evaluates numerically
    final boolean symbolicLinear =
        order == 1 && !matrix.forAll(row -> row.second().isNumericFunction(true));
    if (rows <= order + 1) {
      return InterpolatingFunctionExpr.newInstance(
          F.Function(symbolicLinear ? linearPiece(matrix.getAST(1), matrix.getAST(2))
              : F.InterpolatingPolynomial(matrix, F.Slot1)),
          min, max, order);
    }
    final double[] axis = new double[rows];
    for (int j = 0; j < rows; j++) {
      axis[j] = engine.evalDouble(matrix.getPart(j + 1, 1));
    }
    IASTAppendable pieces = F.ListAlloc(rows);
    for (int j = 1; j < rows; j++) {
      // the interval from point j to point j+1, with the order+1 points nearest to it
      final int first = 1 + GridInterpolatingFunctionExpr.firstPoint(axis, j - 1, order + 1);
      if (j < rows - 1
          && first == 1 + GridInterpolatingFunctionExpr.firstPoint(axis, j, order + 1)) {
        // the next interval uses the same points: one piece for both
        continue;
      }
      IASTAppendable data = F.ListAlloc(order + 1);
      for (int k = first; k <= first + order; k++) {
        data.append(matrix.get(k));
      }
      IExpr condition = j < rows - 1 ? F.LessEqual(F.Slot1, matrix.getPart(j + 1, 1)) : S.True;
      pieces.append(F.list(symbolicLinear ? linearPiece(data.getAST(1), data.getAST(2))
          : F.InterpolatingPolynomial(data, F.Slot1), condition));
    }
    return InterpolatingFunctionExpr.newInstance(F.Function(F.Piecewise(pieces)), min, max, order);
  }

  /**
   * Interpolation of the order <code>0</code>, a step function: between two neighbouring points it
   * has the value of the right one, <code>f(x) = y(i)</code> for <code>x(i-1) &lt; x &lt;= x(i)</code>,
   * and at the first point the value of the second one. Its derivative is <code>0</code>.
   *
   * @param matrix the points <code>{x, y}</code> in ascending order of their abscissas
   */
  private static IExpr stepPieces(IAST matrix, EvalEngine engine) {
    final int rows = matrix.argSize();
    final double[] range = abscissaRange(matrix, engine);
    if (range == null) {
      return F.NIL;
    }
    // inexact abscissas give inexact values
    final boolean inexact = matrix.exists(point -> point.first().isInexactNumber());
    IASTAppendable pieces = F.ListAlloc(rows - 1);
    for (int j = 2; j < rows; j++) {
      pieces.append(F.list(stepValue(matrix.getPart(j, 2), inexact, engine),
          F.LessEqual(F.Slot1, matrix.getPart(j, 1))));
    }
    IExpr last = stepValue(matrix.getPart(rows, 2), inexact, engine);
    return InterpolatingFunctionExpr.newInstance(
        F.Function(pieces.isEmpty() ? last : F.Piecewise(pieces, last)), range[0], range[1], 0);
  }

  private static IExpr stepValue(IExpr value, boolean inexact, EvalEngine engine) {
    return inexact ? engine.evaluate(F.N(value)) : value;
  }

  /**
   * The smallest and the largest abscissa of the points <code>{x, ...}</code>.
   *
   * @return <code>null</code> if they are no real numbers
   */
  private static double[] abscissaRange(IAST matrix, EvalEngine engine) {
    IASTAppendable abscissas = F.ListAlloc(matrix.argSize());
    for (int j = 1; j < matrix.size(); j++) {
      abscissas.append(matrix.get(j).first());
    }
    double min = engine.evaluate(abscissas.apply(S.Min, 1)).evalfNaN();
    double max = engine.evaluate(abscissas.apply(S.Max, 1)).evalfNaN();
    if (Double.isNaN(min) || Double.isNaN(max)) {
      return null;
    }
    return new double[] {min, max};
  }

  /**
   * The line through the points <code>{x1, y1}</code> and <code>{x2, y2}</code> as a function of
   * <code>#</code>: <code>y2 + N((x2 - #)/(x2 - x1))*(y1 - y2)</code>.
   */
  private static IExpr linearPiece(IAST point1, IAST point2) {
    IExpr weight = F.N(F.Divide(F.Subtract(point2.first(), F.Slot1),
        F.Subtract(point2.first(), point1.first())));
    return F.Plus(point2.second(), F.Times(weight, F.Subtract(point1.second(), point2.second())));
  }

  private InterpolatingFunctionExpr hermiteInterpolate(IAST matrixAST, int[] dims,
      EvalEngine engine) {

    int colDim = dims[1];
    FieldHermiteInterpolator<IExpr> interpolator = new FieldHermiteInterpolator<IExpr>();

    IASTAppendable minMaxList = F.mapList(matrixAST, t -> {
      final IAST row = (IAST) t;
      IExpr[] arr = new IExpr[colDim - 1];
      for (int j = 0; j < arr.length; j++) {
        arr[j] = row.get(j + 2);
      }
      IExpr arg1 = row.arg1();
      interpolator.addSamplePoint(arg1, arr);
      return arg1;
    });

    double min = engine.evaluate(minMaxList.apply(S.Min, 1)).evalfNaN();
    double max = engine.evaluate(minMaxList.apply(S.Max, 1)).evalfNaN();
    if (Double.isNaN(min) || Double.isNaN(max)) {
      return null;
    }
    return InterpolatingFunctionExpr.newInstance(interpolator, min, max);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_2;
  }

  /** A rule is no point to evaluate the interpolation at. */
  @Override
  public int ruleOptionPosition() {
    return 2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, //
        new IBuiltInSymbol[] {//
            S.Method, S.InterpolationOrder}, //
        new IExpr[] {//
            S.Automatic, S.Automatic});
  }
}
