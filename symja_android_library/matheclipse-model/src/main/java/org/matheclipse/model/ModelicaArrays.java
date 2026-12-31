package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The arrays of the Modelica language as nested lists of scalar expressions. The operators are
 * applied at once, so that an expression for the simulation contains no list.
 */
final class ModelicaArrays {

  /** The most elements of an array. */
  static final int MAX_ELEMENTS = 100_000;

  /** The head of the elements of an array, with a subscript that isn't known as the first one. */
  private static final ISymbol SELECTION = F.Dummy("selection");

  /** The functions which make an array or have one as argument. */
  static final Set<String> FUNCTIONS = Set.of("array", "size", "ndims", "zeros", "ones", "fill",
      "identity", "diagonal", "linspace", "sum", "product", "max", "min", "transpose", "cross",
      "scalar", "vector", "outerProduct", "symmetric", "skew");

  private ModelicaArrays() {}

  /** A subscript is outside of an array. */
  static final class NoElementException extends ArgumentTypeException {
    private static final long serialVersionUID = 1L;

    NoElementException(String message) {
      super(message);
    }
  }

  private static ArgumentTypeException sizes(IExpr a, IExpr b) {
    return new ArgumentTypeException("not arrays with matching sizes: " + a + " and " + b);
  }

  private static void checkSize(long size) {
    if (size > MAX_ELEMENTS) {
      throw new ArgumentTypeException("an array with " + size + " elements is too large");
    }
    EvalEngine.get().checkTimeLimit();
  }

  /** The numbers from 1 to n. */
  static IAST numbers(int n) {
    checkSize(n);
    return F.mapRange(1, n + 1, i -> F.ZZ(i));
  }

  static IAST range(IExpr from, IExpr step, IExpr to) {
    double a = from.evalfNaN();
    double h = step.evalfNaN();
    double b = to.evalfNaN();
    if (Double.isNaN(a) || Double.isNaN(h) || Double.isNaN(b) || h == 0) {
      throw new ArgumentTypeException("not a range of numbers: " + F.List(from, to, step));
    }
    // the last number may be missed by a rounding error only
    long n = (long) Math.floor((b - a) / h + 1.0e-10);
    checkSize(n + 1);
    return F.mapRange(0, (int) Math.max(0, n + 1),
        i -> EvalEngine.get().evaluate(F.Plus(from, F.Times(F.ZZ(i), step))));
  }

  // -------------------------------------------------------------------------------- elements

  /** The size of an array, <code>null</code> for a scalar expression. */
  static int[] dimensions(IExpr value) {
    List<Integer> dimensions = new ArrayList<>();
    for (IExpr x = value; x.isList(); x = x.first()) {
      dimensions.add(x.argSize());
      if (x.argSize() == 0) {
        break;
      }
    }
    return dimensions.isEmpty() ? null : dimensions.stream().mapToInt(Integer::intValue).toArray();
  }

  /** The size of an array in a message, such as <code>2 x 3</code>. */
  static String sizeText(int[] dimensions) {
    return String.join(" x ", Arrays.stream(dimensions).mapToObj(Integer::toString).toList());
  }

  /** Whether each list of an array has the given size. */
  static boolean hasDimensions(IExpr value, int[] dimensions, int level) {
    if (level == dimensions.length) {
      return !value.isList();
    }
    return value.isList() && value.argSize() == dimensions[level]
        && ((IAST) value).forAll(x -> hasDimensions(x, dimensions, level + 1));
  }

  /** Whether a value is an array with the given size, whose elements may be records. */
  static boolean isArray(IExpr value, int[] dimensions, int level) {
    return level == dimensions.length || value.isList() && value.argSize() == dimensions[level]
        && ((IAST) value).forAll(x -> isArray(x, dimensions, level + 1));
  }

  /** Whether two arrays or records have the same sizes. */
  private static boolean hasSameSizes(IExpr value, IExpr other) {
    if (!value.isList() || !other.isList()) {
      return value.isList() == other.isList();
    }
    if (value.argSize() != other.argSize()) {
      return false;
    }
    for (int i = 1; i < value.size(); i++) {
      if (!hasSameSizes(((IAST) value).get(i), ((IAST) other).get(i))) {
        return false;
      }
    }
    return true;
  }

  /** Whether a value is a complex number, or an array with one. */
  static boolean hasComplexElements(IExpr value) {
    return value.isList() ? ((IAST) value).exists(ModelicaArrays::hasComplexElements)
        : ModelicaComplex.isComplex(value);
  }

  /** The scalar elements in the order of the subscripts, the last one changes first. */
  static List<IExpr> flat(IExpr value) {
    List<IExpr> list = new ArrayList<>();
    addTo(list, value);
    return list;
  }

  private static void addTo(List<IExpr> list, IExpr value) {
    if (value.isList()) {
      ((IAST) value).forEach(x -> addTo(list, x));
    } else {
      list.add(value);
    }
  }

  static String first(IExpr elements) {
    IExpr x = elements;
    while (x.isList() || isSelection(x)) {
      if (x.argSize() == 0) {
        return null;
      }
      x = isSelection(x) ? x.second() : x.first();
    }
    return x.toString();
  }

  static IExpr part(IExpr value, List<IExpr> subscripts) {
    if (subscripts.isEmpty()) {
      return value;
    }
    if (!value.isList() && !ModelicaComplex.isComplex(value)) {
      throw new ArgumentTypeException("not an array: " + value);
    }
    List<IExpr> rest = subscripts.subList(1, subscripts.size());
    if (isUnknown(subscripts.get(0))) {
      return selection(subscripts.get(0), value.argSize(),
          k -> part(((IAST) value).get(k), rest));
    }
    return map(subscripts.get(0), i -> {
      int k = i.toIntDefault();
      if (k < 1 || k > value.argSize()) {
        throw new NoElementException("the array " + value + " has no element " + i);
      }
      return part(((IAST) value).get(k), rest);
    });
  }

  /**
   * The array with other values of the elements which the subscripts mean. An element which is a
   * complex number stays one.
   */
  static IExpr withPart(IExpr value, List<IExpr> subscripts, IExpr newValue) {
    return withPart(value, subscripts, newValue, null);
  }

  /** Gives the value of an element which only changes if a condition is true. */
  interface Joined {
    IExpr apply(IExpr condition, IExpr newValue, IExpr oldValue);
  }

  /**
   * The array with other values of the elements which the subscripts mean.
   *
   * @param joined gives the elements for a subscript which changes during the simulation
   */
  static IExpr withPart(IExpr value, List<IExpr> subscripts, IExpr newValue, Joined joined) {
    if (subscripts.isEmpty()) {
      if (!hasSameSizes(value, newValue)) {
        throw sizes(value, newValue);
      }
      return hasComplexElements(value)
          ? map(value, newValue,
              (old, x) -> ModelicaComplex.isComplex(old) ? ModelicaComplex.complex(x) : x)
          : newValue;
    }
    IExpr subscript = subscripts.get(0);
    if (subscript.isList() && (!newValue.isList() || newValue.argSize() != subscript.argSize())) {
      throw sizes(subscript, newValue);
    }
    IASTAppendable result = ((IAST) value).copyAppendable();
    if (joined != null && isUnknown(subscript)) {
      for (int k = 1; k < result.size(); k++) {
        IExpr condition = F.Equal(subscript, F.ZZ(k));
        IExpr old = result.get(k);
        result.set(k, map(withPart(old, subscripts.subList(1, subscripts.size()), newValue, joined),
            old, (x, y) -> joined.apply(condition, x, y)));
      }
      return result;
    }
    IAST indices = subscript.makeList();
    for (int i = 1; i < indices.size(); i++) {
      int k = indices.get(i).toIntDefault();
      result.set(k, withPart(result.get(k), subscripts.subList(1, subscripts.size()),
          subscript.isList() ? ((IAST) newValue).get(i) : newValue, joined));
    }
    return result;
  }

  /** Whether a subscript changes during the simulation. */
  static boolean isUnknown(IExpr subscript) {
    return !subscript.isList() && !subscript.isInteger();
  }

  private static boolean isSelection(IExpr expr) {
    return expr.isAST(SELECTION);
  }

  private static IExpr selection(IExpr index, int size, IntFunction<IExpr> element) {
    checkSize(size);
    IASTAppendable selection = F.ast(SELECTION, size + 1);
    selection.append(index);
    for (int k = 1; k <= size; k++) {
      selection.append(element.apply(k));
    }
    return selection;
  }

  /**
   * Replace the elements whose subscript changes during the simulation by an expression
   * <code>Piecewise(...)</code> of the subscript.
   */
  static IExpr selected(IExpr value) {
    if (value.isList()) {
      return ((IAST) value).map(ModelicaArrays::selected);
    }
    if (!isSelection(value)) {
      return value;
    }
    IASTAppendable cases = F.ListAlloc(value.argSize());
    for (int k = 2; k < value.size(); k++) {
      cases.append(F.List(selected(((IAST) value).get(k)), F.Equal(value.first(), F.ZZ(k - 1))));
    }
    if (cases.isEmpty()) {
      throw new ArgumentTypeException("an empty array has no element " + value.first());
    }
    return choice(cases, map(cases.first().first(),
        element -> ModelicaComplex.mapParts(element, x -> S.Indeterminate)));
  }

  /**
   * The names <code>x[1, 2]</code> of elements.
   *
   * @param sizes the sizes of the dimensions, <code>null</code> if they aren't known
   */
  static IExpr elementNames(IExpr array, List<IExpr> subscripts, int[] sizes) {
    return elementNames(array + "[", subscripts, sizes, 0);
  }

  private static IExpr elementNames(String text, List<IExpr> subscripts, int[] sizes,
      int index) {
    if (index == subscripts.size()) {
      return F.stringx(text + "]");
    }
    if (isUnknown(subscripts.get(index))) {
      return selection(subscripts.get(index), sizes[index],
          k -> elementNames(text + (index == 0 ? "" : ",") + k, subscripts, sizes, index + 1));
    }
    return map(subscripts.get(index),
        i -> elementNames(text + (index == 0 ? "" : ",") + i, subscripts, sizes, index + 1));
  }

  /** An array with this value in each element. */
  static IExpr fill(IExpr value, int... dimensions) {
    IExpr result = value;
    long size = 1;
    for (int i = dimensions.length - 1; i >= 0; i--) {
      if (dimensions[i] < 0) {
        throw new ArgumentTypeException("not the size of an array: " + dimensions[i]);
      }
      size *= dimensions[i];
      checkSize(size);
      IExpr element = result;
      result = F.mapRange(0, dimensions[i], k -> element);
    }
    return result;
  }

  // ------------------------------------------------------------------------------- operators

  static IExpr map(IExpr value, UnaryOperator<IExpr> f) {
    if (isSelection(value)) {
      return selection(value.first(), value.argSize() - 1,
          k -> map(((IAST) value).get(k + 1), f));
    }
    return value.isList() ? ((IAST) value).map(x -> map(x, f)) : f.apply(value);
  }

  /** Combine the elements of two arrays, or of an array with a scalar. */
  static IExpr map(IExpr a, IExpr b, BinaryOperator<IExpr> f) {
    if (!a.isList()) {
      return map(b, y -> f.apply(a, y));
    }
    if (!b.isList()) {
      return map(a, x -> f.apply(x, b));
    }
    if (a.argSize() != b.argSize()) {
      throw sizes(a, b);
    }
    return F.mapRange(1, a.size(), i -> map(((IAST) a).get(i), ((IAST) b).get(i), f));
  }

  static IExpr plus(IExpr a, IExpr b) {
    if (a.isList() != b.isList()) {
      throw sizes(a, b);
    }
    return map(a, b, ModelicaComplex::plus);
  }

  /** The product of scalars, vectors and matrices. */
  static IExpr multiply(IExpr a, IExpr b) {
    if (!a.isList() || !b.isList()) {
      return map(a, b, ModelicaComplex::times);
    }
    if (a.argSize() > 0 && a.first().isList()) {
      return ((IAST) a).map(row -> multiply(row, b));
    }
    if (a.argSize() != b.argSize()) {
      throw sizes(a, b);
    }
    // the sum of the elements or rows of b with the elements of a as factors
    IExpr result = null;
    for (int i = 1; i < a.size(); i++) {
      IExpr x = ((IAST) a).get(i);
      IExpr term = map(((IAST) b).get(i), y -> ModelicaComplex.times(x, y));
      result = result == null ? term : plus(result, term);
    }
    return result == null ? F.C0 : result;
  }

  static IExpr power(IExpr matrix, int exponent) {
    int[] dimensions = dimensions(matrix);
    if (exponent < 0 || dimensions.length != 2 || dimensions[0] != dimensions[1]) {
      throw new ArgumentTypeException("not a power of a square matrix: " + matrix);
    }
    IExpr result = identity(dimensions[0]);
    for (int i = 0; i < exponent; i++) {
      EvalEngine.get().checkTimeLimit();
      result = i == 0 ? matrix : map(multiply(result, matrix), EvalEngine.get()::evaluate);
    }
    return result;
  }

  /**
   * The value of an <code>if</code> expression.
   *
   * @param cases the values and conditions of the branches; there may be none
   */
  static IExpr choice(IAST cases, IExpr otherwise) {
    if (cases.argSize() == 0) {
      return otherwise;
    }
    if (otherwise.isList()) {
      return F.mapRange(1, otherwise.size(), i -> choice(cases.map(branch -> {
        if (!branch.first().isList() || branch.first().argSize() != otherwise.argSize()) {
          throw sizes(branch.first(), otherwise);
        }
        return F.List(((IAST) branch.first()).get(i), branch.second());
      }), ((IAST) otherwise).get(i)));
    }
    if (cases.exists(branch -> branch.first().isList())) {
      throw sizes(cases.first().first(), otherwise);
    }
    if (hasComplexElements(otherwise)
        || cases.exists(branch -> hasComplexElements(branch.first()))) {
      IExpr[] parts = new IExpr[2];
      for (int i = 0; i < 2; i++) {
        int k = i + 1;
        parts[i] = choice(cases.map(branch -> F.List(
            ModelicaComplex.complex(branch.first()).get(k), branch.second())),
            ModelicaComplex.complex(otherwise).get(k));
      }
      return ModelicaComplex.of(parts[0], parts[1]);
    }
    return cases.argSize() == 1
        ? F.If(cases.arg1().second(), cases.arg1().first(), otherwise)
        : F.Piecewise(cases, otherwise);
  }

  /** The matrix <code>[a, b; c, d]</code>, where a vector is a column. */
  static IExpr matrix(IAST rows) {
    if (!rows.exists(row -> ((IAST) row).exists(x -> x.isList()))) {
      return rows;
    }
    IASTAppendable result = F.ListAlloc();
    for (IExpr row : rows) {
      List<IASTAppendable> lines = new ArrayList<>();
      for (IExpr block : (IAST) row) {
        IAST part = !block.isList() ? F.List(F.List(block))
            : (IAST) ((IAST) block).map(line -> line.isList() ? line : F.List(line));
        for (int i = 1; i < part.size(); i++) {
          if (lines.size() < i && block.equals(row.first())) {
            lines.add(F.ListAlloc());
          }
          if (lines.size() < i) {
            throw sizes(row.first(), block);
          }
          lines.get(i - 1).appendArgs((IAST) part.get(i));
        }
        if (lines.size() != part.argSize()) {
          throw sizes(row.first(), block);
        }
      }
      lines.forEach(result::append);
    }
    return result;
  }

  // ------------------------------------------------------------------------------- functions

  /** The array <code>cat(k, a, b, ...)</code>, which joins others along a dimension. */
  static IExpr joined(int dimension, List<IExpr> arrays) {
    if (dimension < 1 || arrays.stream().anyMatch(a -> !a.isList())) {
      throw new ArgumentTypeException("not arrays with a dimension " + dimension);
    }
    if (dimension == 1) {
      IASTAppendable result = F.ListAlloc();
      arrays.forEach(array -> result.appendArgs((IAST) array));
      return result;
    }
    int size = arrays.get(0).argSize();
    if (arrays.stream().anyMatch(a -> a.argSize() != size)) {
      throw sizes(arrays.get(0), arrays.get(1));
    }
    return F.mapRange(1, size + 1, i -> joined(dimension - 1,
        arrays.stream().map(array -> ((IAST) array).get(i)).toList()));
  }

  private static IExpr identity(int n) {
    checkSize((long) n * n);
    return F.mapRange(0, n, i -> F.mapRange(0, n, j -> i == j ? F.C1 : F.C0));
  }

  private static IExpr transpose(IExpr a) {
    int[] d = dimensions(a);
    if (d == null || d.length < 2) {
      throw new ArgumentTypeException("not a matrix: " + a);
    }
    return F.mapRange(1, d[1] + 1,
        j -> F.mapRange(1, d[0] + 1, i -> ((IAST) ((IAST) a).get(i)).get(j)));
  }

  private static IExpr cross(IExpr a, IExpr b) {
    if (a.argSize() != 3 || b.argSize() != 3) {
      throw sizes(a, b);
    }
    return F.mapRange(0, 3, i -> {
      int j = (i + 1) % 3 + 1;
      int k = (i + 2) % 3 + 1;
      return F.Subtract(F.Times(((IAST) a).get(j), ((IAST) b).get(k)),
          F.Times(((IAST) a).get(k), ((IAST) b).get(j)));
    });
  }

  /**
   * The value of one of the {@link #FUNCTIONS}.
   *
   * @param integer the value of an argument which has to be known
   * @return <code>null</code> if the function has no value for these arguments
   */
  static IExpr function(String name, List<IExpr> arguments, ToIntFunction<IExpr> integer) {
    int count = arguments.size();
    if (count == 0) {
      return null;
    }
    IExpr x = arguments.get(0);
    boolean isArray = x.isList();
    switch (name) {
      case "array" -> {
        IASTAppendable result = F.ListAlloc(count);
        arguments.forEach(result::append);
        return result;
      }
      case "zeros", "ones" -> {
        return fill(name.equals("zeros") ? F.C0 : F.C1,
            arguments.stream().mapToInt(integer).toArray());
      }
      case "fill" -> {
        return fill(x, arguments.subList(1, count).stream().mapToInt(integer).toArray());
      }
      case "identity" -> {
        return identity(integer.applyAsInt(x));
      }
      case "linspace" -> {
        int n = count == 3 ? integer.applyAsInt(arguments.get(2)) : 0;
        if (n < 2) {
          return null;
        }
        checkSize(n);
        IExpr width = F.Subtract(arguments.get(1), x);
        return F.mapRange(0, n, i -> F.Plus(x, F.Times(F.QQ(i, n - 1), width)));
      }
      case "size", "ndims" -> {
        int[] dimensions = dimensions(x);
        return size(name, dimensions == null ? new int[0] : dimensions, arguments, integer);
      }
      default -> {
      }
    }
    if (count == 2 && isArray && arguments.get(1).isList()) {
      IExpr y = arguments.get(1);
      return switch (name) {
        case "cross" -> cross(x, y);
        case "outerProduct" -> ((IAST) x).map(a -> map(y, b -> F.Times(a, b)));
        default -> null;
      };
    }
    if (count != 1 || !isArray) {
      return null;
    }
    return switch (name) {
      case "sum" -> hasComplexElements(x)
          ? flat(x).stream().reduce(ModelicaComplex::plus).orElse(F.C0)
          : join(flat(x), F.C0, F.PlusAlloc(16));
      case "product" -> hasComplexElements(x)
          ? flat(x).stream().reduce(ModelicaComplex::times).orElse(F.C1)
          : join(flat(x), F.C1, F.TimesAlloc(16));
      case "max" -> join(flat(x), F.CNInfinity, F.ast(greatest(flat(x))));
      case "min" -> join(flat(x), F.CInfinity, F.ast(least(flat(x))));
      case "transpose" -> transpose(x);
      case "symmetric" -> F.mapRange(1, x.size(), i -> F.mapRange(1, x.size(),
          j -> ((IAST) ((IAST) x).get(Math.min(i, j))).get(Math.max(i, j))));
      case "skew" -> {
        if (x.argSize() != 3) {
          throw new ArgumentTypeException("not a vector with three elements: " + x);
        }
        IAST v = (IAST) x;
        yield F.List(F.List(F.C0, F.Negate(v.arg3()), v.arg2()),
            F.List(v.arg3(), F.C0, F.Negate(v.arg1())),
            F.List(F.Negate(v.arg2()), v.arg1(), F.C0));
      }
      case "diagonal" -> F.mapRange(1, x.size(),
          i -> F.mapRange(1, x.size(), j -> i == j ? ((IAST) x).get(i) : F.C0));
      case "vector", "scalar" -> {
        List<IExpr> elements = flat(x);
        if (name.equals("scalar") && elements.size() != 1) {
          throw new ArgumentTypeException("not an array with one element: " + x);
        }
        yield name.equals("scalar") ? elements.get(0)
            : F.mapRange(0, elements.size(), elements::get);
      }
      default -> null;
    };
  }

  /**
   * The value of <code>size</code> or <code>ndims</code>.
   *
   * @param dimensions the size of the array, with the number <code>-1</code> for an unknown one
   * @param arguments the array and the number of the dimension, if it is given
   */
  static IExpr size(String name, int[] dimensions, List<IExpr> arguments,
      ToIntFunction<IExpr> integer) {
    if (name.equals("ndims")) {
      return F.ZZ(dimensions.length);
    }
    int i = arguments.size() == 1 ? 1 : integer.applyAsInt(arguments.get(1));
    if (arguments.size() > 1 && (i < 1 || i > dimensions.length)) {
      throw new ArgumentTypeException(
          "this array has no dimension " + i + ": " + arguments.get(0));
    }
    for (int k = 0; k < dimensions.length; k++) {
      if (dimensions[k] < 0 && (arguments.size() == 1 || k == i - 1)) {
        throw new ArgumentTypeException("the dimension " + (k + 1) + " of an array without "
            + "elements isn't known");
      }
    }
    return arguments.size() == 1 ? F.mapRange(0, dimensions.length, k -> F.ZZ(dimensions[k]))
        : F.ZZ(dimensions[i - 1]);
  }

  /** The head of the greatest element; <code>true</code> is greater than <code>false</code>. */
  static ISymbol greatest(List<IExpr> elements) {
    return elements.stream().anyMatch(FlatModel::isTruthValue) ? S.Or : S.Max;
  }

  static ISymbol least(List<IExpr> elements) {
    return elements.stream().anyMatch(FlatModel::isTruthValue) ? S.And : S.Min;
  }

  private static IExpr join(List<IExpr> elements, IExpr neutral, IASTAppendable result) {
    if (elements.isEmpty()) {
      return neutral;
    }
    elements.forEach(result::append);
    return result.isAST1() ? result.arg1() : result;
  }
}
