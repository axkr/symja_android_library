package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Statement;
import org.matheclipse.model.SystemModel.StatementBranch;

/**
 * A function which is only called with numbers.
 *
 * <p>
 * {@link Procedure} executes the statements with expressions and reads their source code each time. A
 * simulation calls the properties of a medium thousands of times, so this class translates the
 * statements once into a tree which calculates with machine numbers. A value is a {@link Double},
 * also the one of an integer, a {@link Boolean}, a {@link String}, a {@link Complex}, a
 * {@link FunctionValue}, or an <code>Object[]</code> for an array or another record.
 *
 * <p>
 * A function with something which isn't translated here throws a {@link NotCompiledException}. Then
 * {@link Procedure} is used.
 */
final class NumericProcedure {

  /** The function has something which can't be translated, or its values aren't machine numbers. */
  static final class NotCompiledException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    NotCompiledException(String message) {
      super(message, null, false, false);
    }
  }

  /** The function has no real value for these numbers. */
  static final class NoValueException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    NoValueException() {
      super("no real value", null, false, false);
    }
  }

  /**
   * An element of a function or record.
   *
   * @param scope the names around the declaration
   * @param valueScope the names around the value
   * @param given the value which the definition of the function sets, or <code>null</code>
   */
  record Element(Declaration declaration, ModelicaParser.Names scope,
      ModelicaParser.Names valueScope, IExpr given) {
  }

  /**
   * A function or record of the model.
   *
   * @param key equal keys stand for the same function
   * @param statements <code>null</code> for a record
   * @param scope the names around the statements
   */
  record Source(Object key, List<Element> elements, List<Statement> statements,
      ModelicaParser.Names scope) {
    boolean isRecord() {
      return statements == null;
    }
  }

  /** Finds the functions and records of the model. */
  interface Loader {
    /** The class with this name, <code>null</code> if there is none which can be translated. */
    Source source(String name, ModelicaParser.Names scope);

    /** Whether the class with this name is the one of the complex numbers. */
    boolean isComplexNumber(String name, ModelicaParser.Names scope);

    /** The function which is the value of an argument, and the names of the arguments it has. */
    Map.Entry<Source, List<String>> function(IExpr value);
  }

  /** A function as a value, with the arguments which it already has by their positions. */
  private record FunctionValue(Compiled function, Object[] arguments) {
  }

  /** The variables of a call. */
  private static final class Frame {
    final Object[] values;
    /** The size of the dimension whose subscript is evaluated. */
    int end = 0;

    Frame(int size) {
      values = new Object[size];
    }
  }

  @FunctionalInterface
  private interface Node {
    Object eval(Frame frame);
  }

  private enum End {
    NORMAL, BREAK, RETURN
  }

  @FunctionalInterface
  private interface Step {
    End run(Frame frame);
  }

  private final Loader loader;
  private final EvalEngine engine;
  private final Map<Object, Compiled> functions = new HashMap<>();

  /** The number of the calls inside of other ones. */
  private int depth = 0;

  private static final int MAX_CALLS = 100;
  private static final int MAX_STEPS = 1_000_000;

  NumericProcedure(Loader loader, EvalEngine engine) {
    this.loader = loader;
    this.engine = engine;
  }

  /** A translated function. Its calls may still throw a {@link NotCompiledException}. */
  interface Translated {
    List<IExpr> call(List<IExpr> arguments, Map<String, IExpr> named);

    /**
     * A function of the numbers in the arguments which aren't known yet.
     *
     * @param numbers gets the expressions of these numbers
     * @return <code>null</code> if the function or an argument can't be translated
     */
    NumberFunction ofNumbers(List<IExpr> arguments, Map<String, IExpr> named,
        List<IExpr> numbers);
  }

  /** Gives all numbers in the outputs of a function. */
  @FunctionalInterface
  interface NumberFunction {
    double[] values(double[] numbers);
  }

  synchronized Translated translated(Source source) {
    Compiled function = compiled(source);
    return new Translated() {
      @Override
      public List<IExpr> call(List<IExpr> arguments, Map<String, IExpr> named) {
        synchronized (NumericProcedure.this) {
          return function.expressions(results(function, positions(function, arguments, named,
              NumericProcedure.this::value)));
        }
      }

      @Override
      public NumberFunction ofNumbers(List<IExpr> arguments, Map<String, IExpr> named,
          List<IExpr> numbers) {
        synchronized (NumericProcedure.this) {
          if (function.reason != null) {
            return null;
          }
          try {
            Object[] open = positions(function, arguments, named, x -> open(x, numbers));
            return x -> {
              synchronized (NumericProcedure.this) {
                Object[] values = open.clone();
                for (int i = 0; i < values.length; i++) {
                  values[i] = filled(open[i], x);
                }
                return numbers(results(function, values));
              }
            };
          } catch (NotCompiledException unusual) {
            return null;
          }
        }
      }
    };
  }

  /** The arguments of a call by their positions, where one without a value is <code>null</code>. */
  private static Object[] positions(Compiled function, List<IExpr> arguments,
      Map<String, IExpr> named, Function<IExpr, Object> value) {
    if (function.reason != null) {
      throw new NotCompiledException(function.reason);
    }
    Object[] values = new Object[function.inputs.size()];
    if (arguments.size() > values.length) {
      throw new NotCompiledException("too many arguments");
    }
    for (int i = 0; i < arguments.size(); i++) {
      values[i] = value.apply(arguments.get(i));
    }
    named.forEach((id, x) -> values[function.input(id)] = value.apply(x));
    return values;
  }

  /**
   * The values of the outputs of a function.
   *
   * @throws NotCompiledException if {@link Procedure} has to be used
   */
  private Object[] results(Compiled function, Object[] values) {
    int outer = depth;
    try {
      return function.call(values);
    } catch (ClassCastException | NullPointerException | IndexOutOfBoundsException
        | NegativeArraySizeException unusual) {
      // the other way gives a message
      throw new NotCompiledException("an unusual value");
    } finally {
      depth = outer;
    }
  }

  // --------------------------------------------------------------------------------- values

  /** The place of a number, or of a condition, in an argument which isn't known yet. */
  private record Open(int index, boolean isCondition) {
  }

  /** An argument with the places of the numbers which aren't known yet. */
  private Object open(IExpr expr, List<IExpr> numbers) {
    if (expr.isList()) {
      return ((IAST) expr).stream().map(x -> open(x, numbers)).toArray();
    }
    Map.Entry<Source, List<String>> function = loader.function(expr);
    if (function != null) {
      return functionValue(function, (IAST) expr, x -> open(x, numbers));
    }
    if (expr.isReal() || expr.isTrue() || expr.isFalse() || expr.isString()
        || ModelicaComplex.isComplex(expr)) {
      return value(expr);
    }
    boolean isCondition = expr.isAnd() || expr.isOr() || expr.isNot() || expr.isComparatorFunction()
        || expr.isEqual() || expr.isAST(S.Unequal);
    numbers.add(isCondition ? F.Boole(expr) : expr);
    return new Open(numbers.size() - 1, isCondition);
  }

  /** The argument with the numbers in their places. */
  private static Object filled(Object argument, double[] numbers) {
    if (argument instanceof Open open) {
      double number = numbers[open.index];
      if (Double.isNaN(number)) {
        throw new NoValueException();
      }
      return open.isCondition ? (Object) (number != 0.0) : (Object) number;
    }
    if (argument instanceof Object[] values) {
      return Arrays.stream(values).map(x -> filled(x, numbers)).toArray();
    }
    if (argument instanceof FunctionValue function) {
      return new FunctionValue(function.function,
          (Object[]) filled(function.arguments, numbers));
    }
    return argument;
  }

  /** All numbers in some values, where one which is something else is <code>NaN</code>. */
  private static double[] numbers(Object value) {
    if (value instanceof Object[] values) {
      return Arrays.stream(values).flatMapToDouble(x -> Arrays.stream(numbers(x))).toArray();
    }
    return new double[] {value instanceof Double number ? number : Double.NaN};
  }

  private FunctionValue functionValue(Map.Entry<Source, List<String>> function, IAST expr,
      Function<IExpr, Object> value) {
    Compiled compiled = compiled(function.getKey());
    Object[] arguments = new Object[compiled.inputs.size()];
    int i = 2;
    for (String id : function.getValue()) {
      arguments[compiled.input(id)] = value.apply(expr.get(i++));
    }
    return new FunctionValue(compiled, arguments);
  }

  private Object value(IExpr expr) {
    if (expr instanceof ApfloatNum) {
      throw new NotCompiledException("a number with a higher precision");
    }
    if (expr.isTrue() || expr.isFalse()) {
      return expr.isTrue();
    }
    if (expr.isString()) {
      return expr.toString();
    }
    if (expr.isList()) {
      Object[] values = new Object[expr.argSize()];
      for (int i = 0; i < values.length; i++) {
        values[i] = value(((IAST) expr).get(i + 1));
      }
      return values;
    }
    if (expr.isReal() || expr.isRealResult()) {
      double value = expr.isReal() ? expr.evalf() : engine.evalDouble(expr);
      if (expr.isInteger() && Math.abs(value) > 1.0e15) {
        throw new NotCompiledException("a large integer");
      }
      return value;
    }
    if (ModelicaComplex.isComplex(expr)) {
      return new Complex(number(value(expr.first())), number(value(expr.second())));
    }
    Map.Entry<Source, List<String>> function = loader.function(expr);
    if (function != null) {
      return functionValue(function, (IAST) expr, this::value);
    }
    throw new NotCompiledException("not a number: " + expr);
  }

  /**
   * The expression for a value.
   *
   * @param type the type of the variable
   * @param fields the elements if the variable is a record
   */
  private static IExpr expression(Object value, String type, Fields fields) {
    if (value instanceof Object[] values) {
      // an array of records has the same type as one of them
      boolean isRecord = fields != null && isRecord(values, fields);
      IASTAppendable list = F.ListAlloc(values.length);
      for (int i = 0; i < values.length; i++) {
        list.append(isRecord ? expression(values[i], fields.typeNames.get(i), fields.types.get(i))
            : expression(values[i], type, fields));
      }
      return list;
    }
    if (value instanceof Complex number) {
      return ModelicaComplex.of(expression(number.getReal(), "Real", null),
          expression(number.getImaginary(), "Real", null));
    }
    if (value instanceof Double number) {
      if (!Double.isFinite(number)) {
        // the other outputs may have a value
        return S.Indeterminate;
      }
      return type.equals("Integer") ? F.ZZ(integer(number)) : F.num(number);
    }
    if (value instanceof Boolean truth) {
      return truth ? S.True : S.False;
    }
    if (value instanceof String text) {
      return F.stringx(text);
    }
    throw new NotCompiledException("not a number");
  }

  /** Whether an array has the values of the elements of one record. */
  private static boolean isRecord(Object[] values, Fields fields) {
    if (fields == COMPLEX) {
      return false;
    }
    if (!fields.hasScalar) {
      throw new NotCompiledException("a record or an array of records");
    }
    return values.length == fields.names.size()
        && !Arrays.stream(values).allMatch(value -> value instanceof Object[]);
  }

  private static double number(Object value) {
    return (Double) value;
  }

  private static int integer(Object value) {
    double number = number(value);
    if (number != Math.rint(number) || Math.abs(number) > 1.0e9) {
      throw new NotCompiledException("not an integer");
    }
    return (int) number;
  }

  private static Object map(Object value, DoubleUnaryOperator f) {
    if (value instanceof Object[] values) {
      Object[] result = new Object[values.length];
      for (int i = 0; i < values.length; i++) {
        result[i] = map(values[i], f);
      }
      return result;
    }
    return f.applyAsDouble(number(value));
  }

  private static boolean hasComplex(Object value) {
    return value instanceof Complex
        || value instanceof Object[] values && Arrays.stream(values).anyMatch(v -> hasComplex(v));
  }

  private static Complex complex(Object value) {
    return value instanceof Complex number ? number : new Complex(number(value));
  }

  /**
   * @param isExpanded whether a number may be combined with each element of an array
   * @param g the operation for two numbers one of which is complex
   */
  private static Object map(Object a, Object b, boolean isExpanded, DoubleBinaryOperator f,
      BinaryOperator<Complex> g) {
    if (a instanceof Double x && b instanceof Double y) {
      return f.applyAsDouble(x, y);
    }
    if (!(a instanceof Object[]) && !(b instanceof Object[])) {
      return g.apply(complex(a), complex(b));
    }
    Object[] first = a instanceof Object[] x ? x : null;
    Object[] second = b instanceof Object[] y ? y : null;
    if (!isExpanded && (first == null || second == null)
        || first != null && second != null && first.length != second.length) {
      throw new NotCompiledException("different sizes");
    }
    Object[] result = new Object[first == null ? second.length : first.length];
    for (int i = 0; i < result.length; i++) {
      result[i] =
          map(first == null ? a : first[i], second == null ? b : second[i], isExpanded, f, g);
    }
    return result;
  }

  private static double dot(Object[] a, Object[] b) {
    if (a.length != b.length) {
      throw new NotCompiledException("different sizes");
    }
    double sum = 0.0;
    for (int i = 0; i < a.length; i++) {
      sum += number(a[i]) * number(b[i]);
    }
    return sum;
  }

  private static boolean isMatrix(Object[] a) {
    if (a.length == 0) {
      throw new NotCompiledException("an empty array");
    }
    return a[0] instanceof Object[];
  }

  private static Object times(Object a, Object b) {
    if (a instanceof Double x && b instanceof Double y) {
      return x * y;
    }
    if (!(a instanceof Object[] first) || !(b instanceof Object[] second)) {
      return map(a, b, true, (x, y) -> x * y, Complex::multiply);
    }
    boolean isFirstMatrix = isMatrix(first);
    boolean isSecondMatrix = isMatrix(second);
    if (!isFirstMatrix && !isSecondMatrix) {
      return dot(first, second);
    }
    if (!isSecondMatrix) {
      Object[] result = new Object[first.length];
      for (int i = 0; i < result.length; i++) {
        result[i] = dot((Object[]) first[i], second);
      }
      return result;
    }
    Object[] columns = transposed(second);
    if (!isFirstMatrix) {
      Object[] result = new Object[columns.length];
      for (int i = 0; i < result.length; i++) {
        result[i] = dot(first, (Object[]) columns[i]);
      }
      return result;
    }
    Object[] result = new Object[first.length];
    for (int i = 0; i < result.length; i++) {
      Object[] row = new Object[columns.length];
      for (int k = 0; k < row.length; k++) {
        row[k] = dot((Object[]) first[i], (Object[]) columns[k]);
      }
      result[i] = row;
    }
    return result;
  }

  private static Object[] transposed(Object[] matrix) {
    Object[] result = new Object[((Object[]) matrix[0]).length];
    for (int k = 0; k < result.length; k++) {
      Object[] column = new Object[matrix.length];
      for (int i = 0; i < column.length; i++) {
        column[i] = ((Object[]) matrix[i])[k];
      }
      result[k] = column;
    }
    return result;
  }

  private static double total(Object value) {
    if (value instanceof Object[] values) {
      double sum = 0.0;
      for (Object element : values) {
        sum += total(element);
      }
      return sum;
    }
    return number(value);
  }

  private static double fold(Object value, double start, DoubleBinaryOperator f) {
    if (value instanceof Object[] values) {
      double result = start;
      for (Object element : values) {
        result = fold(element, result, f);
      }
      return result;
    }
    return f.applyAsDouble(start, number(value));
  }

  private static Object filled(Object value, int[] dimensions, int level) {
    if (level == dimensions.length) {
      return value;
    }
    Object[] result = new Object[dimensions[level]];
    for (int i = 0; i < result.length; i++) {
      result[i] = filled(value, dimensions, level + 1);
    }
    return result;
  }

  // ------------------------------------------------------------------------------ functions

  /** The elements of a record: their positions, and the ones of the elements in them. */
  private static final class Fields {
    final List<String> names = new ArrayList<>();
    final List<Fields> types = new ArrayList<>();
    final List<String> typeNames = new ArrayList<>();
    /** Whether one of the elements is a single value, which tells a record from an array. */
    boolean hasScalar = false;
  }

  /** The parts of a complex number, whose value is a {@link Complex}. */
  private static final Fields COMPLEX = new Fields();

  static {
    for (String part : List.of("re", "im")) {
      COMPLEX.names.add(part);
      COMPLEX.types.add(null);
      COMPLEX.typeNames.add("Real");
    }
  }

  /** A variable of a function. */
  private record Slot(int index, Fields fields) {
  }

  /**
   * The translated function. One which can't be translated has a {@link Compiled#reason}, as the
   * function which contains the call perhaps never reaches it.
   */
  private Compiled compiled(Source source) {
    Compiled function = functions.get(source.key());
    if (function == null) {
      function = new Compiled(source);
      // it may call itself
      functions.put(source.key(), function);
      boolean isDone = false;
      try {
        function.compile();
        isDone = true;
      } catch (NotCompiledException | ArgumentTypeException notReadable) {
        function.reason = String.valueOf(notReadable.getMessage());
        isDone = true;
      } finally {
        if (!isDone) {
          functions.remove(source.key());
        }
      }
    }
    return function;
  }

  /** A translated function. */
  private final class Compiled {
    final Source source;
    /** Why the function can't be translated, <code>null</code> if it can. */
    String reason = null;
    final List<Element> inputs = new ArrayList<>();
    /** Whether an input is a single value or record, so that an array means several calls. */
    private final List<Fields> inputTypes = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private final List<Integer> outputs = new ArrayList<>();
    private final List<Fields> outputTypes = new ArrayList<>();
    private final List<String> outputTypeNames = new ArrayList<>();
    private final Map<String, Slot> slots = new HashMap<>();
    private int size = 0;
    private Step body;

    Compiled(Source source) {
      this.source = source;
      for (Element element : source.elements()) {
        if (source.isRecord() || element.declaration().prefix().equals("input")) {
          inputs.add(element);
        }
      }
    }

    int input(String id) {
      for (int i = 0; i < inputs.size(); i++) {
        if (inputs.get(i).declaration().baseName().equals(id)) {
          return i;
        }
      }
      throw new NotCompiledException("no argument " + id);
    }

    private int newSlot() {
      return size++;
    }

    void compile() {
      for (Element input : inputs) {
        Declaration declaration = input.declaration();
        Fields fields = fields(declaration, input.scope(), 0);
        int index = newSlot();
        inputTypes.add(fields);
        Node value = input.given() != null ? constant(input.given())
            : declaration.value() == null ? null
                : new Reader(declaration.value(), input.valueScope(), this).all();
        slots.put(declaration.baseName(), new Slot(index, fields));
        String id = declaration.baseName();
        steps.add(frame -> {
          if (frame.values[index] == null) {
            if (value == null) {
              throw new NotCompiledException("no value of " + id);
            }
            frame.values[index] = copied(value.eval(frame));
          }
          return End.NORMAL;
        });
        if (source.isRecord()) {
          addOutput(index, declaration, fields);
        }
      }
      for (Element element : source.elements()) {
        if (!inputs.contains(element)) {
          compileLocal(element);
        }
      }
      body = source.isRecord() ? frame -> End.NORMAL : steps(source.statements());
    }

    private Node constant(IExpr given) {
      Object value = value(given);
      return frame -> value;
    }

    private void addOutput(int index, Declaration declaration, Fields fields) {
      outputs.add(index);
      outputTypes.add(fields);
      outputTypeNames.add(declaration.type());
    }

    /** The expressions for the results of {@link #call(Object[])}. */
    List<IExpr> expressions(Object[] results) {
      List<IExpr> values = new ArrayList<>();
      if (source.isRecord()) {
        IASTAppendable record = F.ListAlloc();
        Object[] elements = (Object[]) results[0];
        for (int i = 0; i < elements.length; i++) {
          record.append(expression(elements[i], outputTypeNames.get(i), outputTypes.get(i)));
        }
        values.add(record);
        return values;
      }
      for (int i = 0; i < results.length; i++) {
        values.add(expression(results[i], outputTypeNames.get(i), outputTypes.get(i)));
      }
      return values;
    }

    private void compileLocal(Element element) {
      Declaration declaration = element.declaration();
      Fields fields = fields(declaration, element.scope(), 0);
      int index = newSlot();
      Node value = declaration.value() == null ? null
          : new Reader(declaration.value(), element.valueScope(), this).all();
      List<Node> dimensions = declaration.size() == null || value != null ? null
          : new Reader(declaration.size(), element.scope(), this).sizes();
      Map<Integer, Node> modifiers = new HashMap<>();
      if (value == null && fields != null) {
        // the record R r(a = 1)
        declaration.modifiers().forEach((id, text) -> {
          if (FlatModel.isAttribute(id)) {
            return;
          }
          int k = fields.names.indexOf(id);
          if (k < 0 || declaration.size() != null) {
            throw new NotCompiledException("a record with the modifier " + id);
          }
          modifiers.put(k, new Reader(text, element.valueScope(), this).all());
        });
      }
      Node single = value != null ? null : openValue(declaration, fields, element.scope());
      slots.put(declaration.baseName(), new Slot(index, fields));
      if (declaration.prefix().equals("output")) {
        addOutput(index, declaration, fields);
      }
      steps.add(frame -> {
        if (value != null) {
          frame.values[index] = copied(value.eval(frame));
        } else if (dimensions == null) {
          Object open = single.eval(frame);
          modifiers.forEach((k, node) -> ((Object[]) open)[k] = copied(node.eval(frame)));
          frame.values[index] = open;
        } else if (dimensions.stream().allMatch(n -> n != null)) {
          int[] sizes = dimensions.stream().mapToInt(n -> integer(n.eval(frame))).toArray();
          frame.values[index] = elements(single, frame, sizes, 0);
        }
        return End.NORMAL;
      });
    }

    private Object elements(Node single, Frame frame, int[] sizes, int level) {
      if (level == sizes.length) {
        return single.eval(frame);
      }
      Object[] result = new Object[sizes[level]];
      for (int i = 0; i < result.length; i++) {
        result[i] = elements(single, frame, sizes, level + 1);
      }
      return result;
    }

    /** The value before the first statement: nothing, or a record of zeros. */
    private Node openValue(Declaration declaration, Fields fields, ModelicaParser.Names scope) {
      if (fields == null || fields == COMPLEX) {
        return frame -> null;
      }
      Source record = loader.source(declaration.type(), scope);
      List<Node> values = new ArrayList<>();
      for (Element element : record.elements()) {
        Declaration part = element.declaration();
        Fields own = fields(part, element.scope(), 1);
        Node single = part.value() != null
            ? new Reader(part.value(), element.valueScope(), this).all()
            : own == COMPLEX ? frame -> Complex.ZERO //
            : own != null ? openValue(part, own, element.scope())
                : part.type().equals("Boolean") ? frame -> Boolean.FALSE
                    : part.type().equals("String") ? frame -> "" : frame -> 0.0;
        if (part.size() == null || part.value() != null) {
          values.add(single);
        } else {
          List<Node> dimensions = new Reader(part.size(), element.scope(), this).sizes();
          values.add(frame -> elements(single, frame,
              dimensions.stream().mapToInt(n -> integer(n.eval(frame))).toArray(), 0));
        }
      }
      return frame -> values.stream().map(value -> value.eval(frame)).toArray();
    }

    Object[] call(Object[] arguments) {
      if (reason != null) {
        throw new NotCompiledException(reason);
      }
      for (int i = 0; i < arguments.length; i++) {
        if (arguments[i] instanceof Object[] values && isSeveral(i, values)) {
          return elementwise(arguments, values.length);
        }
      }
      if (++depth > MAX_CALLS) {
        throw new NotCompiledException("too many calls inside of each other");
      }
      Frame frame = new Frame(size);
      for (int i = 0; i < arguments.length; i++) {
        frame.values[i] = copied(arguments[i]);
      }
      for (Step step : steps) {
        step.run(frame);
      }
      body.run(frame);
      depth--;
      if (source.isRecord()) {
        return new Object[] {
            outputs.stream().map(index -> frame.values[index]).toArray()};
      }
      Object[] results = new Object[outputs.size()];
      for (int i = 0; i < results.length; i++) {
        results[i] = frame.values[outputs.get(i)];
        if (!isComplete(results[i])) {
          throw new NotCompiledException("an output without a value");
        }
      }
      return results;
    }

    /** Whether an argument is an array of values, and the function needs a single one. */
    private boolean isSeveral(int input, Object[] values) {
      if (inputs.get(input).declaration().size() != null) {
        return false;
      }
      Fields fields = inputTypes.get(input);
      return fields == null || !isRecord(values, fields);
    }

    private Object[] elementwise(Object[] arguments, int count) {
      if (outputs.size() != 1) {
        throw new NotCompiledException("several outputs for arrays");
      }
      Object[] result = new Object[count];
      for (int k = 0; k < count; k++) {
        Object[] single = arguments.clone();
        for (int i = 0; i < single.length; i++) {
          if (arguments[i] instanceof Object[] values && isSeveral(i, values)) {
            if (values.length != count) {
              throw new NotCompiledException("different sizes");
            }
            single[i] = values[k];
          }
        }
        result[k] = call(single)[0];
      }
      return new Object[] {result};
    }

    // -------------------------------------------------------------------------- statements

    private Step steps(List<Statement> statements) {
      Step[] compiled = statements.stream().map(this::step).toArray(Step[]::new);
      return frame -> {
        for (Step step : compiled) {
          End end = step.run(frame);
          if (end != End.NORMAL) {
            return end;
          }
        }
        return End.NORMAL;
      };
    }

    private Reader reader(String text) {
      return new Reader(text, source.scope(), this);
    }

    private Step step(Statement statement) {
      return switch (statement.kind()) {
        case RETURN -> frame -> End.RETURN;
        case BREAK -> frame -> End.BREAK;
        case ASSIGN -> assignment(statement);
        case IF -> choice(statement.branches());
        case FOR -> {
          StatementBranch loop = statement.branches().get(0);
          yield loop(loop.header(), loop.statements());
        }
        case WHILE -> {
          StatementBranch loop = statement.branches().get(0);
          Node condition = reader(loop.header()).all();
          Step body = steps(loop.statements());
          yield frame -> {
            for (int i = 0; (Boolean) condition.eval(frame); i++) {
              checkStep(i);
              End end = body.run(frame);
              if (end != End.NORMAL) {
                return end == End.BREAK ? End.NORMAL : end;
              }
            }
            return End.NORMAL;
          };
        }
        case ASSERT -> {
          Node condition = reader(statement.value()).first();
          String text = statement.value();
          boolean isWarning = text.contains("AssertionLevel.warning");
          yield frame -> {
            if (!isWarning && !(Boolean) condition.eval(frame)) {
              throw FlatModel.unsupported("this assertion is violated: " + text);
            }
            return End.NORMAL;
          };
        }
        case CALL -> {
          boolean isError = statement.value().startsWith(Procedure.ERROR);
          yield frame -> {
            if (isError) {
              throw FlatModel.unsupported("a function can't be used: it ends with an error: "
                  + statement.value().substring(Procedure.ERROR.length()));
            }
            return End.NORMAL;
          };
        }
        case WHEN -> throw new NotCompiledException("a when statement");
      };
    }

    private void checkStep(int i) {
      if ((i & 63) == 63) {
        engine.checkTimeLimit();
        if (i > MAX_STEPS) {
          throw new NotCompiledException("too many steps");
        }
      }
    }

    private Step choice(List<StatementBranch> branches) {
      int count = branches.size();
      Node[] conditions = new Node[count];
      Step[] steps = new Step[count];
      for (int i = 0; i < count; i++) {
        String header = branches.get(i).header();
        conditions[i] = header == null ? null : reader(header).all();
        steps[i] = steps(branches.get(i).statements());
      }
      return frame -> {
        for (int i = 0; i < count; i++) {
          if (conditions[i] == null || (Boolean) conditions[i].eval(frame)) {
            return steps[i].run(frame);
          }
        }
        return End.NORMAL;
      };
    }

    private Step loop(String header, List<Statement> statements) {
      Reader reader = reader(header);
      List<Integer> indices = new ArrayList<>();
      List<Node> ranges = new ArrayList<>();
      Map<String, Slot> hidden = new HashMap<>(slots);
      do {
        String id = reader.identifier();
        reader.expect("in");
        ranges.add(reader.range());
        int index = newSlot();
        indices.add(index);
        slots.put(id, new Slot(index, null));
      } while (reader.accept(","));
      reader.expectEnd();
      Step body = steps(statements);
      slots.clear();
      slots.putAll(hidden);
      Step result = body;
      for (int k = ranges.size() - 1; k >= 0; k--) {
        Step inner = result;
        Node range = ranges.get(k);
        int index = indices.get(k);
        result = frame -> {
          int i = 0;
          for (Object value : (Object[]) range.eval(frame)) {
            checkStep(i++);
            frame.values[index] = value;
            End end = inner.run(frame);
            if (end != End.NORMAL) {
              return end;
            }
          }
          return End.NORMAL;
        };
      }
      Step loop = result;
      return frame -> {
        End end = loop.run(frame);
        return end == End.BREAK ? End.NORMAL : end;
      };
    }

    private Step assignment(Statement statement) {
      List<String> targets = statement.targets();
      if (targets.size() == 1) {
        Node value = reader(statement.value()).all();
        BiFunction<Frame, Object, Object> target = target(targets.get(0));
        return frame -> {
          target.apply(frame, copied(value.eval(frame)));
          return End.NORMAL;
        };
      }
      Reader reader = reader(statement.value());
      Call call = reader.wholeCall();
      List<BiFunction<Frame, Object, Object>> parts =
          targets.stream().map(t -> t.isEmpty() ? null : target(t)).toList();
      return frame -> {
        Object[] results = call.results(frame);
        if (results.length < parts.size()) {
          throw new NotCompiledException("too few results");
        }
        for (int i = 0; i < parts.size(); i++) {
          if (parts.get(i) != null) {
            parts.get(i).apply(frame, copied(results[i]));
          }
        }
        return End.NORMAL;
      };
    }

    /** What sets a variable or a part of it. */
    private BiFunction<Frame, Object, Object> target(String text) {
      Reader reader = reader(text);
      Slot slot = slots.get(reader.identifier());
      if (slot == null) {
        throw new NotCompiledException("not a variable: " + text);
      }
      List<Selector> selectors = reader.selectors(slot.fields());
      reader.expectEnd();
      if (selectors.isEmpty()) {
        return (frame, value) -> frame.values[slot.index()] = value;
      }
      return (frame, value) -> {
        set(frame.values[slot.index()], selectors, 0, frame, value);
        return null;
      };
    }

    private void set(Object container, List<Selector> selectors, int level, Frame frame,
        Object value) {
      Object[] elements = (Object[]) container;
      Object index = selectors.get(level).index(frame, elements.length);
      boolean isLast = level == selectors.size() - 1;
      if (index instanceof int[] several) {
        Object[] values = (Object[]) value;
        if (values.length != several.length) {
          throw new NotCompiledException("different sizes");
        }
        for (int i = 0; i < several.length; i++) {
          if (isLast) {
            elements[several[i]] = values[i];
          } else {
            set(elements[several[i]], selectors, level + 1, frame, values[i]);
          }
        }
      } else if (isLast) {
        elements[(Integer) index] = value;
      } else {
        set(elements[(Integer) index], selectors, level + 1, frame, value);
      }
    }
  }

  /** Whether all elements of a value were set. */
  private static boolean isComplete(Object value) {
    if (value instanceof Object[] values) {
      for (Object element : values) {
        if (!isComplete(element)) {
          return false;
        }
      }
    }
    return value != null;
  }

  /** A value which another variable doesn't change. */
  private static Object copied(Object value) {
    if (value instanceof Object[] values) {
      Object[] result = new Object[values.length];
      for (int i = 0; i < result.length; i++) {
        result[i] = copied(values[i]);
      }
      return result;
    }
    return value;
  }

  /** The elements of the record which a variable is, <code>null</code> for another variable. */
  private Fields fields(Declaration variable, ModelicaParser.Names scope, int level) {
    if (SystemModel.isVariableType(variable.type())) {
      return null;
    }
    if (loader.isComplexNumber(variable.type(), scope)) {
      return COMPLEX;
    }
    Source record = level > 10 ? null : loader.source(variable.type(), scope);
    if (record == null) {
      throw new NotCompiledException("not a type of a variable: " + variable.type());
    }
    if (!record.isRecord()) {
      // the function is an argument
      return null;
    }
    Fields fields = new Fields();
    for (Element element : record.elements()) {
      fields.names.add(element.declaration().baseName());
      fields.typeNames.add(element.declaration().type());
      Fields type = fields(element.declaration(), element.scope(), level + 1);
      fields.types.add(type);
      fields.hasScalar |= type == null && element.declaration().size() == null;
    }
    return fields;
  }

  // ---------------------------------------------------------------------------- expressions

  /** A subscript, or the position of an element of a record. */
  private interface Selector {
    /** An {@link Integer} from zero, or <code>int[]</code> for several elements. */
    Object index(Frame frame, int size);
  }

  /** The call of a function which gives all its outputs. */
  private interface Call {
    Object[] results(Frame frame);
  }

  private static Object part(Object value, Selector[] selectors, int level, Frame frame) {
    if (level == selectors.length) {
      return value;
    }
    if (value instanceof Complex number) {
      return selectors[level].index(frame, 2).equals(0) ? number.getReal()
          : number.getImaginary();
    }
    Object[] elements = (Object[]) value;
    Object index = selectors[level].index(frame, elements.length);
    if (index instanceof int[] several) {
      Object[] result = new Object[several.length];
      for (int i = 0; i < result.length; i++) {
        result[i] = part(elements[several[i]], selectors, level + 1, frame);
      }
      return result;
    }
    return part(elements[(Integer) index], selectors, level + 1, frame);
  }

  private static final Pattern TOKEN = Pattern.compile(
      "\\s*(?:(\\d+(?:\\.\\d*)?(?:[eE][+-]?\\d+)?|\\.\\d+(?:[eE][+-]?\\d+)?)"
          + "|([A-Za-z_]\\w*|'(?:[^'\\\\]|\\\\.)*')|(\"(?:[^\"\\\\]|\\\\.)*\")"
          + "|(<=|>=|==|<>|\\.[-+*/^]|[-+*/^<>()\\[\\]{},;:=.]))");

  /** The relative difference up to which two numbers are the same one with rounding errors. */
  private static final double ROUNDING = 0x1p-45;

  private static boolean isSame(double x, double y) {
    return x == y || Math.abs(x - y) <= ROUNDING * Math.max(Math.abs(x), Math.abs(y))
        && !Double.isInfinite(x) && !Double.isInfinite(y);
  }

  private static final List<String> RELATIONS = List.of("<=", ">=", "==", "<>", "<", ">");

  /** Reads an expression and translates it. */
  private final class Reader {
    private final List<String> tokens = new ArrayList<>();
    private int position = 0;
    private final ModelicaParser.Names scope;
    private final Compiled function;

    Reader(String text, ModelicaParser.Names scope, Compiled function) {
      this.scope = scope;
      this.function = function;
      String source = text.startsWith(Declaration.EACH) ? text.substring(Declaration.EACH.length())
          : text;
      Matcher matcher = TOKEN.matcher(source);
      int start = 0;
      while (matcher.find() && matcher.start() == start) {
        tokens.add(matcher.group().strip());
        start = matcher.end();
      }
      if (!source.substring(start).isBlank()) {
        throw new NotCompiledException("can't be read: " + text);
      }
      tokens.add("");
    }

    private String peek() {
      return tokens.get(position);
    }

    private boolean isNext(int i, String token) {
      return position + i < tokens.size() && tokens.get(position + i).equals(token);
    }

    boolean accept(String token) {
      if (peek().equals(token)) {
        position++;
        return true;
      }
      return false;
    }

    void expect(String token) {
      if (!accept(token)) {
        throw new NotCompiledException(token + " expected, but found " + peek());
      }
    }

    void expectEnd() {
      if (!peek().isEmpty()) {
        throw new NotCompiledException("unexpected: " + peek());
      }
    }

    private static boolean isName(String token) {
      return !token.isEmpty()
          && (Character.isLetter(token.charAt(0)) || "_'".indexOf(token.charAt(0)) >= 0);
    }

    String identifier() {
      String name = peek();
      if (!isName(name)) {
        throw new NotCompiledException("a name expected, but found " + name);
      }
      position++;
      return name;
    }

    Node all() {
      Node node = expression();
      expectEnd();
      return node;
    }

    /** The first of several arguments. */
    Node first() {
      return expression();
    }

    /** The sizes of an array, <code>null</code> for an open one. */
    List<Node> sizes() {
      List<Node> sizes = new ArrayList<>();
      do {
        sizes.add(accept(":") ? null : expression());
      } while (accept(","));
      expectEnd();
      return sizes;
    }

    private Node expression() {
      return accept("if") ? conditional() : range();
    }

    private Node conditional() {
      Node condition = expression();
      expect("then");
      Node first = expression();
      Node second;
      if (accept("elseif")) {
        second = conditional();
      } else {
        expect("else");
        second = expression();
      }
      return frame -> (Boolean) condition.eval(frame) ? first.eval(frame) : second.eval(frame);
    }

    Node range() {
      Node from = or();
      if (!accept(":")) {
        return from;
      }
      Node second = or();
      Node third = accept(":") ? or() : null;
      return frame -> {
        double start = number(from.eval(frame));
        double step = third == null ? 1.0 : number(second.eval(frame));
        double end = number((third == null ? second : third).eval(frame));
        double count = Math.floor((end - start) / step + 1.0e-10) + 1.0;
        if (!(count < MAX_STEPS)) {
          throw new NotCompiledException("too many elements");
        }
        Object[] values = new Object[(int) Math.max(0.0, count)];
        for (int i = 0; i < values.length; i++) {
          values[i] = start + i * step;
        }
        return values;
      };
    }

    private Node or() {
      Node node = and();
      while (accept("or")) {
        Node first = node;
        Node second = and();
        node = frame -> (Boolean) first.eval(frame) || (Boolean) second.eval(frame);
      }
      return node;
    }

    private Node and() {
      Node node = not();
      while (accept("and")) {
        Node first = node;
        Node second = not();
        node = frame -> (Boolean) first.eval(frame) && (Boolean) second.eval(frame);
      }
      return node;
    }

    private Node not() {
      if (accept("not")) {
        Node node = relation();
        return frame -> !(Boolean) node.eval(frame);
      }
      return relation();
    }

    /**
     * A comparison of two values. Numbers which only differ by rounding errors are equal: an
     * argument on the limit of a region, like the enthalpy on the bubble line, was calculated in
     * another way than the limit in the function.
     */
    private Node relation() {
      Node first = sum();
      if (!RELATIONS.contains(peek())) {
        return first;
      }
      String operator = tokens.get(position++);
      Node second = sum();
      return frame -> {
        Object a = first.eval(frame);
        Object b = second.eval(frame);
        if (!(a instanceof Double x) || !(b instanceof Double y)) {
          boolean isEqual = a.equals(b);
          if (a instanceof Object[] || a.getClass() != b.getClass() || operator.length() != 2
              || operator.endsWith("=") && !operator.equals("==")) {
            throw new NotCompiledException("not a comparison of numbers");
          }
          return isEqual == operator.equals("==");
        }
        if (x.isNaN() || y.isNaN()) {
          throw new NoValueException();
        }
        boolean isSame = isSame(x, y);
        return switch (operator) {
          case "<=" -> isSame || x < y;
          case ">=" -> isSame || x > y;
          case "==" -> isSame;
          case "<>" -> !isSame;
          case "<" -> !isSame && x < y;
          default -> !isSame && x > y;
        };
      };
    }

    private Node sum() {
      boolean isNegative = accept("-") || accept(".-");
      if (!isNegative && !accept("+")) {
        accept(".+");
      }
      Node node = term();
      if (isNegative) {
        Node positive = node;
        node = frame -> {
          Object value = positive.eval(frame);
          return value instanceof Complex number ? number.negate() : map(value, x -> -x);
        };
      }
      while (true) {
        boolean isExpanded = peek().startsWith(".");
        boolean isDifference = peek().equals("-") || peek().equals(".-");
        if (!isDifference && !peek().equals("+") && !peek().equals(".+")) {
          return node;
        }
        position++;
        Node first = node;
        Node second = term();
        if (isDifference) {
          node = frame -> map(first.eval(frame), second.eval(frame), isExpanded, (x, y) -> x - y,
              Complex::subtract);
        } else {
          node = frame -> {
            Object a = first.eval(frame);
            Object b = second.eval(frame);
            return a instanceof String text && b instanceof String other ? text + other
                : map(a, b, isExpanded, Double::sum, Complex::add);
          };
        }
      }
    }

    private Node term() {
      Node node = factor();
      while (true) {
        Node first = node;
        if (accept("*")) {
          Node second = factor();
          node = frame -> times(first.eval(frame), second.eval(frame));
        } else if (accept(".*")) {
          Node second = factor();
          node = frame -> map(first.eval(frame), second.eval(frame), true, (x, y) -> x * y,
              Complex::multiply);
        } else if (peek().equals("/") || peek().equals("./")) {
          position++;
          Node second = factor();
          node = frame -> map(first.eval(frame), second.eval(frame), true, (x, y) -> x / y,
              Complex::divide);
        } else {
          return node;
        }
      }
    }

    private Node factor() {
      Node base = primary();
      if (!peek().equals("^") && !peek().equals(".^")) {
        return base;
      }
      boolean isExpanded = tokens.get(position++).equals(".^");
      Node exponent = primary();
      return frame -> {
        Object a = base.eval(frame);
        Object b = exponent.eval(frame);
        if (!isExpanded && a instanceof Object[]) {
          throw new NotCompiledException("the power of a matrix");
        }
        return map(a, b, true, NumericProcedure::power, NumericProcedure::power);
      };
    }

    private Node primary() {
      String token = peek();
      if (token.isEmpty()) {
        throw new NotCompiledException("an expression expected");
      }
      char c = token.charAt(0);
      if (Character.isDigit(c) || c == '.' && token.length() > 1 && Character.isDigit(token.charAt(1))) {
        position++;
        Double value = Double.valueOf(token);
        return frame -> value;
      }
      if (c == '"') {
        if (token.indexOf('\\') >= 0) {
          throw new NotCompiledException("a string with an escape sequence");
        }
        position++;
        String value = token.substring(1, token.length() - 1);
        return frame -> value;
      }
      if (accept("(")) {
        Node node = expression();
        expect(")");
        return node;
      }
      if (accept("{")) {
        return array("}");
      }
      if (accept("end")) {
        return frame -> (double) frame.end;
      }
      if (accept("true")) {
        return frame -> Boolean.TRUE;
      }
      if (accept("false")) {
        return frame -> Boolean.FALSE;
      }
      if (accept("function")) {
        String name = path();
        return functionValue(name, true);
      }
      if (c == '.' && isName(tokens.get(position + 1))) {
        // the name is looked up from the outermost level
        position++;
        return name();
      }
      if (isName(token)) {
        return name();
      }
      throw new NotCompiledException("unexpected: " + token);
    }

    private String path() {
      StringBuilder name = new StringBuilder(identifier());
      while (peek().equals(".") && isName(tokens.get(position + 1))) {
        position++;
        name.append('.').append(identifier());
      }
      return name.toString();
    }

    /** The elements of an array, or the values of an expression for the values of variables. */
    private Node array(String end) {
      if (accept(end)) {
        return frame -> new Object[0];
      }
      Integer loop = iteratorPosition();
      if (loop != null) {
        return iterated(loop, end);
      }
      List<Node> elements = new ArrayList<>();
      do {
        elements.add(expression());
      } while (accept(","));
      expect(end);
      Node[] nodes = elements.toArray(Node[]::new);
      return frame -> {
        Object[] values = new Object[nodes.length];
        for (int i = 0; i < values.length; i++) {
          values[i] = nodes[i].eval(frame);
        }
        return values;
      };
    }

    /** The position of <code>for</code> in the current brackets, <code>null</code> without one. */
    private Integer iteratorPosition() {
      int open = 0;
      for (int i = position; i < tokens.size(); i++) {
        String token = tokens.get(i);
        if (token.equals("(") || token.equals("{") || token.equals("[")) {
          open++;
        } else if (token.equals(")") || token.equals("}") || token.equals("]")) {
          if (--open < 0) {
            return null;
          }
        } else if (open == 0 && token.equals("for")) {
          return i;
        }
      }
      return null;
    }

    private Node iterated(int loop, String end) {
      int start = position;
      position = loop + 1;
      Map<String, Slot> hidden = new HashMap<>(function.slots);
      List<Integer> indices = new ArrayList<>();
      List<Node> ranges = new ArrayList<>();
      do {
        String id = identifier();
        expect("in");
        ranges.add(range());
        int index = function.newSlot();
        indices.add(index);
        function.slots.put(id, new Slot(index, null));
      } while (accept(","));
      expect(end);
      int after = position;
      position = start;
      Node value = expression();
      if (position != loop) {
        throw new NotCompiledException("unexpected: " + peek());
      }
      position = after;
      function.slots.clear();
      function.slots.putAll(hidden);
      Node result = value;
      // the last iterator is the outermost dimension
      for (int k = 0; k < ranges.size(); k++) {
        Node inner = result;
        Node range = ranges.get(k);
        int index = indices.get(k);
        result = frame -> {
          Object[] values = ((Object[]) range.eval(frame)).clone();
          for (int i = 0; i < values.length; i++) {
            frame.values[index] = values[i];
            values[i] = inner.eval(frame);
          }
          return values;
        };
      }
      return result;
    }

    private Node name() {
      int start = position;
      Slot slot = function.slots.get(peek());
      if (slot != null && !isNext(1, "(")) {
        position++;
        int index = slot.index();
        return selected(frame -> {
          Object value = frame.values[index];
          if (value == null) {
            throw new NotCompiledException("a variable without a value");
          }
          return value;
        }, selectors(slot.fields()));
      }
      String name = path();
      if (peek().equals("(")) {
        position = start;
        return call();
      }
      return constant(name);
    }

    private Node selected(Node value, List<Selector> selectors) {
      if (selectors.isEmpty()) {
        return value;
      }
      Selector[] path = selectors.toArray(Selector[]::new);
      return frame -> {
        Object part = part(value.eval(frame), path, 0, frame);
        if (part == null) {
          throw new NotCompiledException("a variable without a value");
        }
        return part;
      };
    }

    /** Read <code>[i, j].x</code> behind a variable or constant. */
    List<Selector> selectors(Fields type) {
      List<Selector> selectors = new ArrayList<>();
      Fields fields = type;
      while (true) {
        if (accept("[")) {
          do {
            selectors.add(subscript());
          } while (accept(","));
          expect("]");
        } else if (peek().equals(".") && isName(tokens.get(position + 1))) {
          position++;
          String id = identifier();
          int k = fields == null ? -1 : fields.names.indexOf(id);
          if (k < 0) {
            throw new NotCompiledException("no element " + id);
          }
          fields = fields.types.get(k);
          Integer index = k;
          selectors.add((frame, size) -> index);
        } else {
          return selectors;
        }
      }
    }

    private Selector subscript() {
      if (peek().equals(":") && (isNext(1, ",") || isNext(1, "]"))) {
        position++;
        return (frame, size) -> {
          int[] all = new int[size];
          Arrays.setAll(all, i -> i);
          return all;
        };
      }
      Node node = expression();
      return (frame, size) -> {
        int outer = frame.end;
        frame.end = size;
        Object value = node.eval(frame);
        frame.end = outer;
        if (value instanceof Object[] several) {
          int[] indices = new int[several.length];
          for (int i = 0; i < indices.length; i++) {
            indices[i] = integer(several[i]) - 1;
          }
          return indices;
        }
        return integer(value) - 1;
      };
    }

    /** The value of a name which isn't a variable of the function. */
    private Node constant(String name) {
      if (peek().equals("[")) {
        // the subscripts may contain variables
        List<Selector> selectors = selectors(null);
        Object array = known(name);
        return selected(frame -> array, selectors);
      }
      Source source = loader.source(name, scope);
      if (source != null && !source.isRecord()) {
        return functionValue(name, false);
      }
      Object value = known(name);
      return frame -> value;
    }

    private Object known(String name) {
      IExpr value = engine.evaluate(
          scope.known(ModelicaParser.parseExpression(name, F.Dummy("time"), scope)));
      return value(value);
    }

    /** @param hasArguments whether the arguments follow which the function already has */
    private Node functionValue(String name, boolean hasArguments) {
      Source source = loader.source(name, scope);
      if (source == null || source.isRecord()) {
        throw new NotCompiledException("not a function: " + name);
      }
      Compiled compiled = compiled(source);
      Node[] arguments = new Node[compiled.inputs.size()];
      if (hasArguments) {
        expect("(");
        if (!accept(")")) {
          do {
            int index = compiled.input(identifier());
            expect("=");
            arguments[index] = expression();
          } while (accept(","));
          expect(")");
        }
      }
      return frame -> new FunctionValue(compiled, values(arguments, frame));
    }

    private Object[] values(Node[] nodes, Frame frame) {
      Object[] values = new Object[nodes.length];
      for (int i = 0; i < nodes.length; i++) {
        values[i] = nodes[i] == null ? null : nodes[i].eval(frame);
      }
      return values;
    }

    /** A call which is the whole expression. */
    Call wholeCall() {
      Call call = userCall(path());
      expectEnd();
      return call;
    }

    private Node call() {
      int start = position;
      String name = path();
      String fullName = name.indexOf('.') < 0 ? name : scope.functionName(name);
      String simpleName = fullName.startsWith(ModelicaParser.MATH)
          ? fullName.substring(ModelicaParser.MATH.length())
          : name;
      Slot slot = function.slots.get(name);
      if (slot == null) {
        int arguments = position;
        Node node = simpleName.indexOf('.') < 0 ? predefined(simpleName) : null;
        if (node != null) {
          return isForComplexNumbers(name) ? realOrComplex(node, name, arguments) : node;
        }
        position = arguments;
      }
      position = start;
      Call call = userCall(path());
      return frame -> call.results(frame)[0];
    }

    /** Whether a package declares a function with a predefined name for complex numbers. */
    private boolean isForComplexNumbers(String name) {
      if (function(name) == null && !SPECIAL.contains(name)) {
        return false;
      }
      Source source = loader.source(name, scope);
      return source != null && source.elements().stream()
          .anyMatch(element -> element.declaration().prefix().equals("input")
              && loader.isComplexNumber(element.declaration().type(), element.scope()));
    }

    /**
     * The call of a predefined function, or for complex numbers the one of the function with the
     * same name.
     *
     * @param start the position of the arguments
     */
    private Node realOrComplex(Node predefined, String name, int start) {
      int end = position;
      List<Node> arguments = new ArrayList<>();
      Call call;
      try {
        position = start + 1;
        do {
          arguments.add(expression());
        } while (accept(","));
        position = start;
        call = userCall(name);
      } catch (NotCompiledException onlyPredefined) {
        return predefined;
      } finally {
        position = end;
      }
      return frame -> arguments.stream().anyMatch(argument -> hasComplex(argument.eval(frame)))
          ? call.results(frame)[0]
          : predefined.eval(frame);
    }

    private Call userCall(String name) {
      expect("(");
      List<Node> arguments = new ArrayList<>();
      Map<String, Node> named = new HashMap<>();
      if (!accept(")")) {
        if (iteratorPosition() != null) {
          throw new NotCompiledException("a reduction");
        }
        do {
          if (isName(peek()) && isNext(1, "=")) {
            String id = identifier();
            position++;
            named.put(id, expression());
          } else {
            arguments.add(expression());
          }
        } while (accept(","));
        expect(")");
      }
      Slot slot = function.slots.get(name);
      if (slot != null) {
        return frame -> {
          FunctionValue value = (FunctionValue) frame.values[slot.index()];
          Object[] all = value.arguments().clone();
          int next = 0;
          for (Node argument : arguments) {
            while (value.arguments()[next] != null) {
              next++;
            }
            all[next++] = argument.eval(frame);
          }
          named.forEach((id, node) -> all[value.function().input(id)] = node.eval(frame));
          return value.function().call(all);
        };
      }
      if (loader.isComplexNumber(name, scope)) {
        Node re = !arguments.isEmpty() ? arguments.get(0) : named.get("re");
        Node im = arguments.size() > 1 ? arguments.get(1) : named.get("im");
        if (re == null || arguments.size() > 2) {
          throw new NotCompiledException("the parts of a complex number");
        }
        return frame -> new Object[] {new Complex(number(re.eval(frame)),
            im == null ? 0.0 : number(im.eval(frame)))};
      }
      Source source = loader.source(name, scope);
      if (source == null) {
        throw new NotCompiledException("not a function: " + name);
      }
      Compiled compiled = compiled(source);
      Node[] nodes = new Node[compiled.inputs.size()];
      if (arguments.size() > nodes.length) {
        throw new NotCompiledException("too many arguments of " + name);
      }
      for (int i = 0; i < arguments.size(); i++) {
        nodes[i] = arguments.get(i);
      }
      named.forEach((id, node) -> nodes[compiled.input(id)] = node);
      return frame -> compiled.call(values(nodes, frame));
    }

    /** The call of a predefined function, <code>null</code> for another one. */
    private Node predefined(String name) {
      DoubleUnaryOperator f = function(name);
      if (f == null && !SPECIAL.contains(name)) {
        return null;
      }
      expect("(");
      if (iteratorPosition() != null) {
        Node values = iterated(iteratorPosition(), ")");
        return switch (name) {
          case "sum" -> frame -> total(values.eval(frame));
          case "product" -> frame -> fold(values.eval(frame), 1.0, (x, y) -> x * y);
          case "max" -> frame -> fold(values.eval(frame), Double.NEGATIVE_INFINITY, Math::max);
          case "min" -> frame -> fold(values.eval(frame), Double.POSITIVE_INFINITY, Math::min);
          default -> throw new NotCompiledException("not a reduction: " + name);
        };
      }
      List<Node> arguments = new ArrayList<>();
      if (!accept(")")) {
        do {
          if (isName(peek()) && isNext(1, "=")) {
            if (!name.equals("homotopy") || !accept("actual") && !accept("simplified")) {
              return null;
            }
            boolean isActual = tokens.get(position - 1).equals("actual");
            expect("=");
            arguments.add(isActual ? 0 : arguments.size(), expression());
          } else {
            arguments.add(expression());
          }
        } while (accept(","));
        expect(")");
      }
      int count = arguments.size();
      if (count == 0) {
        return null;
      }
      Node x = arguments.get(0);
      if (f != null) {
        return count > 1 ? null : frame -> map(x.eval(frame), f);
      }
      Node y = count > 1 ? arguments.get(1) : null;
      return switch (name) {
        case "noEvent" -> x;
        case "smooth" -> y;
        case "homotopy" -> x;
        case "Integer" -> x;
        case "atan2" -> numbers(x, y, Math::atan2);
        case "mod" -> numbers(x, y, (a, b) -> a - Math.floor(a / b) * b);
        case "div" -> numbers(x, y, (a, b) -> towardsZero(a / b));
        case "rem" -> numbers(x, y, (a, b) -> a - towardsZero(a / b) * b);
        case "max" -> count == 2 ? numbers(x, y, Math::max)
            : frame -> fold(x.eval(frame), Double.NEGATIVE_INFINITY, Math::max);
        case "min" -> count == 2 ? numbers(x, y, Math::min)
            : frame -> fold(x.eval(frame), Double.POSITIVE_INFINITY, Math::min);
        case "sum" -> frame -> total(x.eval(frame));
        case "product" -> frame -> fold(x.eval(frame), 1.0, (a, b) -> a * b);
        case "size" -> frame -> {
          Object value = x.eval(frame);
          List<Object> sizes = new ArrayList<>();
          for (Object part = value; part instanceof Object[] array; part = array[0]) {
            sizes.add((double) array.length);
            if (array.length == 0) {
              if (y == null || integer(y.eval(frame)) != sizes.size()) {
                throw new NotCompiledException("the size of an array without elements");
              }
              break;
            }
          }
          int k = y == null ? 1 : integer(y.eval(frame));
          if (k < 1 || k > sizes.size()) {
            throw new NotCompiledException("an array without this dimension");
          }
          return y == null ? sizes.toArray() : sizes.get(k - 1);
        };
        case "fill", "zeros", "ones" -> {
          int first = name.equals("fill") ? 1 : 0;
          Double constant = name.equals("ones") ? 1.0 : 0.0;
          yield frame -> {
            int[] sizes = new int[count - first];
            for (int i = 0; i < sizes.length; i++) {
              sizes[i] = integer(arguments.get(i + first).eval(frame));
            }
            return copied(filled(first == 1 ? x.eval(frame) : constant, sizes, 0));
          };
        }
        case "scalar" -> frame -> {
          Object value = x.eval(frame);
          while (value instanceof Object[] array) {
            if (array.length != 1) {
              throw new NotCompiledException("different sizes");
            }
            value = array[0];
          }
          return value;
        };
        case "vector" -> frame -> {
          List<Object> all = new ArrayList<>();
          fold(x.eval(frame), 0.0, (a, b) -> {
            all.add(b);
            return b;
          });
          return all.toArray();
        };
        case "transpose" -> frame -> transposed((Object[]) x.eval(frame));
        case "semiLinear" -> frame -> {
          double flow = number(x.eval(frame));
          return map(arguments.get(flow >= 0.0 ? 1 : 2).eval(frame), a -> a * flow);
        };
        default -> null;
      };
    }

    private static Node numbers(Node x, Node y, DoubleBinaryOperator f) {
      return y == null ? null : frame -> f.applyAsDouble(number(x.eval(frame)),
          number(y.eval(frame)));
    }
  }

  /** The predefined functions which aren't the ones of a single number. */
  private static final List<String> SPECIAL = List.of("noEvent", "smooth", "homotopy", "Integer",
      "atan2", "mod", "div", "rem", "max", "min", "sum", "product", "size", "fill", "zeros",
      "ones", "scalar", "vector", "transpose", "semiLinear");

  private static double towardsZero(double x) {
    return x < 0.0 ? Math.ceil(x) : Math.floor(x);
  }

  private static double power(double x, double y) {
    return y == 2.0 ? x * x : y == 1.0 ? x : y == 0.5 ? Math.sqrt(x) : Math.pow(x, y);
  }

  /** The power of a complex number, where a small integer means a product. */
  private static Complex power(Complex x, Complex y) {
    double n = y.getReal();
    if (y.getImaginary() != 0.0 || n != Math.rint(n) || Math.abs(n) > 4.0) {
      return x.pow(y);
    }
    Complex result = Complex.ONE;
    for (int i = 0; i < Math.abs(n); i++) {
      result = result.multiply(x);
    }
    return n < 0.0 ? result.reciprocal() : result;
  }

  private static DoubleUnaryOperator function(String name) {
    return switch (name) {
      case "abs" -> Math::abs;
      case "acos" -> Math::acos;
      case "asin" -> Math::asin;
      case "atan" -> Math::atan;
      case "ceil" -> Math::ceil;
      case "cos" -> Math::cos;
      case "cosh" -> Math::cosh;
      case "exp" -> Math::exp;
      case "floor", "integer" -> Math::floor;
      case "log" -> Math::log;
      case "log10" -> Math::log10;
      case "sign" -> Math::signum;
      case "sin" -> Math::sin;
      case "sinh" -> Math::sinh;
      case "sqrt" -> Math::sqrt;
      case "tan" -> Math::tan;
      case "tanh" -> Math::tanh;
      default -> null;
    };
  }
}
