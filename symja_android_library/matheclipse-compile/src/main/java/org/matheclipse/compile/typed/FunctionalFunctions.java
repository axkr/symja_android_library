package org.matheclipse.compile.typed;

import static org.matheclipse.compile.typed.TypedCompiler.listOf;
import static org.matheclipse.compile.typed.TypedCompiler.notCompilable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.matheclipse.compile.typed.TypedCompiler.Block;
import org.matheclipse.compile.typed.TypedCompiler.Variable;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/** Functions which apply another function repeatedly; the applied function is expanded in place. */
final class FunctionalFunctions {

  private FunctionalFunctions() {}

  static void register() {
    TypedCompiler.register(S.Table, FunctionalFunctions::table);
    TypedCompiler.register(S.Array, FunctionalFunctions::array);
    TypedCompiler.register(S.Sum, (c, ast, discard) -> accumulate(c, ast, true));
    TypedCompiler.register(S.Product, (c, ast, discard) -> accumulate(c, ast, false));
    TypedCompiler.register(S.Map, FunctionalFunctions::map);
    TypedCompiler.register(S.MapAll, FunctionalFunctions::mapAll);
    TypedCompiler.register(S.MapAt, FunctionalFunctions::mapAt);
    TypedCompiler.register(S.MapIndexed, FunctionalFunctions::mapIndexed);
    TypedCompiler.register(S.MapThread, FunctionalFunctions::mapThread);
    TypedCompiler.register(S.Scan, FunctionalFunctions::scan);
    TypedCompiler.register(S.Apply, FunctionalFunctions::apply);
    TypedCompiler.register(S.MapApply, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      return applyRows(c, ast);
    });
    TypedCompiler.register(S.Fold, (c, ast, discard) -> fold(c, ast, false));
    TypedCompiler.register(S.FoldList, (c, ast, discard) -> fold(c, ast, true));
    TypedCompiler.register(S.Nest, (c, ast, discard) -> nest(c, ast, false));
    TypedCompiler.register(S.NestList, (c, ast, discard) -> nest(c, ast, true));
    TypedCompiler.register(S.NestWhile, (c, ast, discard) -> nestWhile(c, ast, false));
    TypedCompiler.register(S.NestWhileList, (c, ast, discard) -> nestWhile(c, ast, true));
    TypedCompiler.register(S.FixedPoint, (c, ast, discard) -> fixedPoint(c, ast, false));
    TypedCompiler.register(S.FixedPointList, (c, ast, discard) -> fixedPoint(c, ast, true));
    TypedCompiler.register(S.ComposeList, FunctionalFunctions::composeList);
    TypedCompiler.register(S.Outer, FunctionalFunctions::outer);
    TypedCompiler.register(S.Select, FunctionalFunctions::select);
  }

  private static void requireArguments(IAST ast, int min, int max) {
    if (ast.argSize() < min || ast.argSize() > max) {
      throw notCompilable(ast);
    }
  }

  /**
   * An array whose arguments are read in a loop: the function which is applied may assign the
   * variable the array comes from.
   */
  static Operand source(TypedCompiler c, IExpr list, IExpr function) {
    Operand tensor = c.tensor(list);
    return TypedCompiler.hasSideEffects(function) ? c.snapshot(tensor) : tensor;
  }

  /**
   * Collect the values of a loop in a list.
   *
   * @param dims the source of the dimensions of the result in front of the ones of a value, or
   *        <code>null</code> if the number of values isn't known beforehand
   * @param outerRank the number of these dimensions
   * @param loop writes the loop; it gets a function which writes the code to store a value
   */
  private static Operand collect(TypedCompiler c, String dims, int outerRank,
      Consumer<Consumer<Operand>> loop) {
    String result = c.name("list");
    String position = c.name("p");
    CompiledType[] itemType = new CompiledType[1];
    Block block = c.capture(() -> {
      loop.accept(item -> {
        Operand value = item;
        if (!value.type().isValue() || !value.element().isNumber()) {
          throw notCompilable("a list of numbers is needed");
        }
        if (itemType[0] == null) {
          itemType[0] = value.type();
        }
        value = c.convert(value, itemType[0]);
        if (dims != null && value.rank() == 0) {
          c.emit(result + ".data[" + position + "++] = " + value.code() + ";");
        } else {
          c.emit(result + ".add(" + value.code() + ");");
        }
      });
      return Operand.VOID;
    });
    CompiledType item = itemType[0];
    if (item == null) {
      throw notCompilable("a list without values");
    }
    CompiledType type = item.withRank(item.rank() + outerRank);
    if (dims != null && item.rank() == 0) {
      c.emit(type.javaType() + " " + result + " = new " + type.javaType() + "(" + dims + ");");
      c.emit("int " + position + " = 0;");
      c.emitBlock(block.text());
      return Operand.of(type, result);
    }
    c.emit("Bag " + result + " = new Bag(new " + item.element().tensorClass + "(0));");
    c.emitBlock(block.text());
    return c.temporary(Operand.of(type, TypedCompiler.cast(type,
        result + ".toTensor(" + (dims == null ? "" : dims + ", ") + item.rank() + ")")));
  }

  /** Write a loop over the items of a list. */
  private static void forEach(TypedCompiler c, String count, Consumer<String> body) {
    String index = c.name("i");
    Block block = c.capture(() -> {
      c.emitTick();
      body.accept(index);
      return Operand.VOID;
    });
    c.emit("for (int " + index + " = 0; " + index + " < " + count + "; " + index + "++) {");
    c.emitBlock(block.text());
    c.emit("}");
  }

  private static String length(Operand tensor) {
    return tensor.code() + ".length()";
  }

  private static String lengthAsDims(Operand tensor) {
    return "new int[] {" + length(tensor) + "}";
  }

  // --- tables ---

  private static Operand table(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, Integer.MAX_VALUE);
    for (int i = 3; i < ast.size(); i++) {
      for (int k = 2; k < i; k++) {
        IExpr iterator = ast.get(k);
        if (iterator.isList() && iterator.argSize() > 1
            && !ast.get(i).isFree(iterator.first(), true)) {
          // the length of a row depends on its number
          IASTAppendable inner = F.ast(S.Table, ast.argSize());
          inner.append(ast.arg1());
          for (int j = 3; j < ast.size(); j++) {
            inner.append(ast.get(j));
          }
          return table(c, F.Table(inner, ast.arg2()), discard);
        }
      }
    }
    List<Iterator> iterators = new ArrayList<>();
    List<String> counts = new ArrayList<>();
    for (int i = 2; i < ast.size(); i++) {
      Iterator iterator = Iterator.of(c, ast.get(i));
      iterators.add(iterator);
      counts.add(iterator.count());
    }
    return collect(c, "new int[] {" + String.join(", ", counts) + "}", iterators.size(),
        store -> tableLoop(c, iterators, 0, () -> store.accept(c.value(ast.arg1()))));
  }

  private static void tableLoop(TypedCompiler c, List<Iterator> iterators, int i, Runnable body) {
    if (i == iterators.size()) {
      body.run();
    } else {
      iterators.get(i).loop(c, null, index -> tableLoop(c, iterators, i + 1, body));
    }
  }

  /** <code>Array(f, {n1, n2}, {r1, r2})</code> as a table of the values of <code>f</code>. */
  private static Operand array(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 3);
    IAST dimensions = ast.arg2().makeList();
    if (dimensions.argSize() == 0) {
      throw notCompilable(ast);
    }
    IASTAppendable call = F.ast(ast.arg1(), dimensions.argSize());
    IASTAppendable table = F.ast(S.Table, dimensions.argSize() + 1);
    table.append(call);
    for (int i = 1; i < dimensions.size(); i++) {
      ISymbol index = F.Dummy(c.name("index$"));
      call.append(index);
      IExpr origin = F.C1;
      if (ast.argSize() == 3) {
        origin = ast.arg3();
        if (origin.isList() && origin.argSize() == dimensions.argSize()) {
          origin = ((IAST) origin).get(i);
        }
        if (origin.isList()) {
          // a range of values
          throw notCompilable(ast);
        }
      }
      IExpr count = dimensions.get(i);
      table.append(origin.isInteger() && origin.isOne() ? F.list(index, count)
          : F.list(index, origin, F.Plus(origin, count, F.CN1)));
    }
    return table(c, table, discard);
  }

  /** <code>Sum</code> and <code>Product</code>, term by term. */
  private static Operand accumulate(TypedCompiler c, IAST ast, boolean sum) {
    requireArguments(ast, 2, Integer.MAX_VALUE);
    String name = c.name(sum ? "sum" : "product");
    CompiledType[] type = new CompiledType[1];
    Block block = c.capture(() -> {
      accumulate(c, ast, 2, () -> {
        Operand term = c.requireNumeric(c.value(ast.arg1()));
        type[0] = term.type();
        if (term.rank() > 0) {
          c.emit("if (" + name + " == null) {");
          c.emit(name + " = " + term.code() + ".copy();");
          c.emit("} else {");
        }
        List<Operand> operands = listOf(Operand.of(term.type(), name), term);
        Operand next = sum ? ScalarFunctions.plus(c, operands) : ScalarFunctions.product(c, operands);
        c.emit(name + " = " + next.code() + ";");
        if (term.rank() > 0) {
          c.emit("}");
        }
      });
      return Operand.VOID;
    });
    Operand start =
        type[0].rank() > 0 ? null : c.convert(TypedCompiler.integer(sum ? 0 : 1), type[0]);
    c.emit(type[0].javaType() + " " + name + " = " + (start == null ? "null" : start.code()) + ";");
    c.emitBlock(block.text());
    if (start == null) {
      c.emit("if (" + name + " == null) {");
      c.emit("CompiledMath.noValue();");
      c.emit("}");
    }
    return Operand.of(type[0], name);
  }

  private static void accumulate(TypedCompiler c, IAST ast, int i, Runnable body) {
    if (i > ast.argSize()) {
      body.run();
    } else {
      Iterator.of(c, ast.get(i)).loop(c, null, index -> accumulate(c, ast, i + 1, body));
    }
  }

  // --- the map family ---

  /** Apply a function to the parts of a list at a level. */
  private static Operand map(TypedCompiler c, IExpr function, Operand tensor, int level) {
    if (level < 1 || level > tensor.rank()) {
      throw notCompilable(function);
    }
    String count = tensor.code() + ".count(" + level + ")";
    String dims = "Tensors.outerDims(" + tensor.code() + ", " + level + ")";
    return collect(c, dims, level, store -> forEach(c, count, index -> store
        .accept(c.apply(function, listOf(c.item(tensor, index, level)), false))));
  }

  private static Operand map(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 3);
    int from = 1;
    int to = 1;
    if (ast.argSize() == 3) {
      IExpr levels = ast.arg3();
      if (levels.isList1()) {
        from = to = levels.first().toIntDefault();
      } else if (levels.isList2()) {
        from = levels.first().toIntDefault();
        to = levels.second().toIntDefault();
      } else {
        to = levels.toIntDefault();
      }
    }
    if (from < 1 || to < from) {
      throw notCompilable(ast);
    }
    Operand result = source(c, ast.arg2(), ast.arg1());
    for (int level = Math.min(to, result.rank()); level >= from; level--) {
      result = c.atom(map(c, ast.arg1(), result, level));
    }
    return result;
  }

  private static Operand mapAll(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 2);
    Operand result = source(c, ast.arg2(), ast.arg1());
    for (int level = result.rank(); level >= 1; level--) {
      result = c.atom(map(c, ast.arg1(), result, level));
    }
    return c.apply(ast.arg1(), listOf(result), false);
  }

  private static Operand mapAt(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 3, 3);
    Operand tensor = source(c, ast.arg2(), ast.arg1());
    IExpr position = ast.arg3().isList1() ? ast.arg3().first() : ast.arg3();
    Operand index = c.atom(c.integer(position));
    Operand item = c.item(tensor, tensor.code() + ".index(" + index.code() + ")", 1);
    Operand value = c.requireNumeric(c.apply(ast.arg1(), listOf(item), false));
    if (value.rank() != item.rank()) {
      throw notCompilable(ast);
    }
    ElementType element = c.widest(listOf(tensor, value));
    Operand list = c.convert(tensor, element);
    return Operand.of(list.type(),
        TypedCompiler.cast(list.type(), "Tensors.replacePart(" + list.code() + ", "
            + TypedCompiler.asTensor(c.convert(value, element)) + ", " + index.code() + ")"));
  }

  private static Operand mapIndexed(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 2);
    Operand tensor = source(c, ast.arg2(), ast.arg1());
    return collect(c, lengthAsDims(tensor), 1, store -> forEach(c, length(tensor), index -> {
      Operand position = Operand.of(CompiledType.tensor(ElementType.INTEGER, 1),
          "IntegerTensor.of(" + index + " + 1L)");
      store.accept(
          c.apply(ast.arg1(), listOf(c.item(tensor, index, 1), position), false));
    }));
  }

  private static Operand mapThread(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 2);
    if (!ast.arg2().isList() || ast.arg2().argSize() == 0) {
      throw notCompilable(ast);
    }
    List<Operand> lists = new ArrayList<>();
    for (Operand value : c.values((IAST) ast.arg2())) {
      if (!value.type().isTensor()) {
        throw notCompilable(ast);
      }
      lists.add(TypedCompiler.hasSideEffects(ast.arg1()) ? c.snapshot(value) : c.atom(value));
    }
    Operand first = lists.get(0);
    for (int i = 1; i < lists.size(); i++) {
      c.emit("Tensors.equalLength(" + length(first) + ", " + length(lists.get(i)) + ");");
    }
    return collect(c, lengthAsDims(first), 1, store -> forEach(c, length(first), index -> {
      List<Operand> items = new ArrayList<>();
      for (Operand list : lists) {
        items.add(c.item(list, index, 1));
      }
      store.accept(c.apply(ast.arg1(), items, false));
    }));
  }

  private static Operand scan(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 2);
    Operand tensor = source(c, ast.arg2(), ast.arg1());
    forEach(c, length(tensor),
        index -> c.apply(ast.arg1(), listOf(c.item(tensor, index, 1)), true));
    return Operand.VOID;
  }

  // --- apply ---

  private static Operand apply(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 3);
    if (ast.argSize() == 3) {
      if (!ast.arg3().isList1() || !ast.arg3().first().isOne()) {
        throw notCompilable(ast);
      }
      return applyRows(c, ast);
    }
    if (ast.arg2().isList()) {
      return c.apply(ast.arg1(), c.values((IAST) ast.arg2()), discard);
    }
    return applyTo(c, ast.arg1(), source(c, ast.arg2(), ast.arg1()));
  }

  private static Operand applyRows(TypedCompiler c, IAST ast) {
    Operand tensor = source(c, ast.arg2(), ast.arg1());
    if (tensor.rank() < 2) {
      throw notCompilable(ast);
    }
    return collect(c, lengthAsDims(tensor), 1, store -> forEach(c, length(tensor),
        index -> store.accept(applyTo(c, ast.arg1(), c.atom(c.item(tensor, index, 1))))));
  }

  /** Apply a function to the items of a list, whose number isn't known. */
  private static Operand applyTo(TypedCompiler c, IExpr function, Operand tensor) {
    if (function == S.List) {
      return tensor;
    }
    if (function == S.Plus) {
      return ListFunctions.total(tensor, 1);
    }
    if (function == S.Max || function == S.Min) {
      return ScalarFunctions.extremum(c, listOf(tensor), function == S.Max ? "max" : "min");
    }
    if (function == S.Times) {
      ISymbol item = F.Dummy(c.name("item$"));
      ISymbol list = F.Dummy(c.name("list$"));
      c.bind(list, tensor);
      return accumulate(c, F.Product(item, F.list(item, list)), false);
    }
    int count = function.isFunction() ? parameterCount((IAST) function) : 0;
    if (count == 0) {
      throw notCompilable(function);
    }
    List<Operand> items = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      items.add(c.item(tensor, tensor.code() + ".index(" + i + "L)", 1));
    }
    return c.apply(function, items, false);
  }

  private static int parameterCount(IAST function) {
    if (function.argSize() == 2) {
      return function.arg1().makeList().argSize();
    }
    return function.argSize() == 1 ? slotCount(function.arg1()) : 0;
  }

  /** The largest slot number, 0 if all arguments are used. */
  private static int slotCount(IExpr body) {
    if (!body.isFree(x -> x.isAST(S.SlotSequence), true)) {
      return 0;
    }
    return maxSlot(body);
  }

  private static int maxSlot(IExpr expr) {
    if (!expr.isAST() || expr.isAST(S.Function, 2)) {
      return 0;
    }
    if (expr.isAST(S.Slot, 2)) {
      return Math.max(expr.first().toIntDefault(), 0);
    }
    IAST ast = (IAST) expr;
    int max = maxSlot(ast.head());
    for (int i = 1; i < ast.size(); i++) {
      max = Math.max(max, maxSlot(ast.get(i)));
    }
    return max;
  }

  // --- repeated application ---

  /**
   * Apply a step to a value repeatedly.
   *
   * @param list whether the result is the list of all values
   * @param count the number of steps, which is <code>null</code> if it isn't known
   * @param steps writes the loop; <code>store</code> has to be called after every step
   */
  private static Operand iterate(TypedCompiler c, Operand start, boolean list, String count,
      BiConsumer<Variable, Runnable> steps) {
    Variable value = c.declareVariable("x", start);
    if (!list) {
      steps.accept(value, () -> {
      });
      return new Operand(value.type, value.name, true);
    }
    return collect(c, count == null ? null : "new int[] {" + count + " + 1}", 1, store -> {
      store.accept(c.read(value));
      steps.accept(value, () -> store.accept(c.read(value)));
    });
  }

  private static Operand fold(TypedCompiler c, IAST ast, boolean list) {
    requireArguments(ast, 2, 3);
    boolean hasStart = ast.argSize() == 3;
    Operand start = hasStart ? c.value(ast.arg2()) : null;
    if (hasStart && TypedCompiler.hasSideEffects(ast)) {
      start = c.snapshot(start);
    }
    Operand tensor = source(c, ast.last(), ast.arg1());
    String count = length(tensor);
    if (!hasStart) {
      start = c.item(tensor, tensor.code() + ".index(1L)", 1);
      count = "(" + count + " - 1)";
    }
    String steps = count;
    return iterate(c, start, list, count, (value, store) -> forEach(c, steps, index -> {
      Operand item = c.item(tensor, hasStart ? index : index + " + 1", 1);
      c.assign(value, c.apply(ast.arg1(), listOf(c.read(value), item), false));
      store.run();
    }));
  }

  private static Operand nest(TypedCompiler c, IAST ast, boolean list) {
    requireArguments(ast, 3, 3);
    List<Operand> values = c.values(ast, 2);
    if (!values.get(1).type().isInteger()) {
      throw notCompilable(ast);
    }
    String count = c.name("n");
    c.emit("int " + count + " = CompiledMath.count(" + values.get(1).code() + ");");
    return iterate(c, values.get(0), list, count, (value, store) -> forEach(c, count, index -> {
      c.assign(value, c.apply(ast.arg1(), listOf(c.read(value)), false));
      store.run();
    }));
  }

  private static Operand condition(TypedCompiler c, IExpr test, List<Operand> values) {
    Operand result = c.apply(test, values, false);
    if (!result.type().isBoolean()) {
      throw notCompilable(test);
    }
    return result;
  }

  private static void loop(TypedCompiler c, Runnable body) {
    Block block = c.capture(() -> {
      c.emitTick();
      body.run();
      return Operand.VOID;
    });
    c.emit("while (true) {");
    c.emitBlock(block.text());
    c.emit("}");
  }

  private static void breakIf(TypedCompiler c, String condition) {
    c.emit("if (" + condition + ") {");
    c.emit("break;");
    c.emit("}");
  }

  /** <code>NestWhile(f, x, test, 1, max)</code> */
  private static Operand nestWhile(TypedCompiler c, IAST ast, boolean list) {
    requireArguments(ast, 3, 5);
    if (ast.argSize() >= 4 && !ast.get(4).isOne()) {
      throw notCompilable(ast);
    }
    Operand start = c.value(ast.arg2());
    boolean limited = ast.argSize() == 5 && !ast.get(5).isInfinity();
    String max = limited ? limit(c, ast.get(5)) : null;
    return iterate(c, start, list, null, (value, store) -> loop(c, () -> {
      if (limited) {
        breakIf(c, max + "-- <= 0");
      }
      breakIf(c, "!" + condition(c, ast.arg3(), listOf(c.read(value))).code());
      c.assign(value, c.apply(ast.arg1(), listOf(c.read(value)), false));
      store.run();
    }));
  }

  /** The Java variable which counts the remaining steps. */
  private static String limit(TypedCompiler c, IExpr max) {
    String name = c.name("max");
    c.emit("long " + name + " = " + c.integer(max).code() + ";");
    return name;
  }

  /** <code>FixedPoint(f, x, max, SameTest -> test)</code> */
  private static Operand fixedPoint(TypedCompiler c, IAST ast, boolean list) {
    requireArguments(ast, 2, 4);
    IExpr test = null;
    IExpr maximum = null;
    for (int i = 3; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isRuleAST() && arg.first() == S.SameTest) {
        test = arg.second() == S.Automatic ? null : arg.second();
      } else if (i == 3) {
        maximum = arg.isInfinity() ? null : arg;
      } else {
        throw notCompilable(ast);
      }
    }
    IExpr sameTest = test;
    Operand start = c.value(ast.arg2());
    String max = maximum == null ? null : limit(c, maximum);
    return iterate(c, start, list, null, (value, store) -> loop(c, () -> {
      if (max != null) {
        breakIf(c, max + "-- <= 0");
      }
      Operand previous = c.snapshot(c.read(value));
      c.assign(value, c.apply(ast.arg1(), listOf(c.read(value)), false));
      store.run();
      Operand current = c.read(value);
      Operand same = sameTest == null ? ScalarFunctions.same(c, previous, current, true)
          : condition(c, sameTest, listOf(previous, current));
      breakIf(c, same.code());
    }));
  }

  private static Operand composeList(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 2);
    if (!ast.arg1().isList()) {
      throw notCompilable(ast);
    }
    IAST functions = (IAST) ast.arg1();
    List<Operand> values = new ArrayList<>();
    values.add(c.snapshot(c.value(ast.arg2())));
    for (int i = 1; i < functions.size(); i++) {
      values.add(c.snapshot(c.apply(functions.get(i), listOf(values.get(i - 1)), false)));
    }
    return c.list(values);
  }

  /** <code>Outer(f, a, b, ...)</code> for all elements of the lists. */
  private static Operand outer(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 3, Integer.MAX_VALUE);
    List<Operand> lists = new ArrayList<>();
    String dims = null;
    int rank = 0;
    for (Operand value : c.values(ast, 2)) {
      if (!value.type().isTensor()) {
        throw notCompilable(ast);
      }
      Operand list =
          TypedCompiler.hasSideEffects(ast.arg1()) ? c.snapshot(value) : c.atom(value);
      lists.add(list);
      rank += list.rank();
      dims = dims == null ? list.code() + ".dims"
          : "Tensors.joinDims(" + dims + ", " + list.code() + ".dims)";
    }
    return collect(c, dims, rank,
        store -> outer(c, lists, new ArrayList<>(), ast.arg1(), store));
  }

  private static void outer(TypedCompiler c, List<Operand> lists, List<Operand> elements,
      IExpr function, Consumer<Operand> store) {
    if (elements.size() == lists.size()) {
      store.accept(c.apply(function, elements, false));
      return;
    }
    Operand list = lists.get(elements.size());
    forEach(c, list.code() + ".data.length", index -> {
      List<Operand> next = new ArrayList<>(elements);
      next.add(c.item(list, index, list.rank()));
      outer(c, lists, next, function, store);
    });
  }

  // --- selection ---

  private static Operand select(TypedCompiler c, IAST ast, boolean discard) {
    requireArguments(ast, 2, 3);
    Operand tensor = source(c, ast.arg1(), ast.arg2());
    String max = ast.argSize() == 3 ? limit(c, ast.arg3()) : null;
    return collect(c, null, 1, store -> forEach(c, length(tensor), index -> {
      if (max != null) {
        breakIf(c, max + " <= 0");
      }
      Operand item = c.atom(c.item(tensor, index, 1));
      c.emit("if (" + condition(c, ast.arg2(), listOf(item)).code() + ") {");
      if (max != null) {
        c.emit(max + "--;");
      }
      store.accept(item);
      c.emit("}");
    }));
  }

  /** Write a loop over the items of a list which match a pattern. */
  private static void forEachMatch(TypedCompiler c, Operand tensor, IExpr pattern, boolean matches,
      BiConsumer<String, Operand> body) {
    forEach(c, length(tensor), index -> {
      Operand item = c.atom(c.item(tensor, index, 1));
      c.openScope();
      Operand condition = Patterns.matches(c, item, pattern);
      c.emit("if (" + (matches ? condition : Patterns.not(condition)).code() + ") {");
      body.accept(index, item);
      c.emit("}");
      c.closeScope();
    });
  }

  /** The number of items of a list which match a pattern. */
  static Operand count(TypedCompiler c, IAST ast) {
    return count(c, source(c, ast.arg1(), ast.arg2()), ast.arg2());
  }

  static Operand count(TypedCompiler c, Operand tensor, IExpr pattern) {
    String count = c.name("count");
    c.emit("long " + count + " = 0L;");
    forEachMatch(c, tensor, pattern, true, (index, item) -> c.emit(count + "++;"));
    return Operand.integer(count);
  }

  static Operand position(TypedCompiler c, IAST ast) {
    Operand tensor = source(c, ast.arg1(), ast.arg2());
    if (tensor.rank() != 1) {
      throw notCompilable(ast);
    }
    return collect(c, null, 1,
        store -> forEachMatch(c, tensor, ast.arg2(), true,
            (index, item) -> store.accept(Operand.of(CompiledType.tensor(ElementType.INTEGER, 1),
                "IntegerTensor.of(" + index + " + 1L)"))));
  }

  /** <code>Cases</code>, also with a rule for the result, and <code>DeleteCases</code>. */
  static Operand cases(TypedCompiler c, IAST ast, boolean keep) {
    Operand tensor = source(c, ast.arg1(), ast.arg2());
    IExpr pattern = ast.arg2();
    IExpr result = null;
    if (pattern.isRuleAST()) {
      if (!keep) {
        throw notCompilable(ast);
      }
      result = pattern.second();
      pattern = pattern.first();
    }
    IExpr itemPattern = pattern;
    IExpr value = result;
    return collect(c, null, 1, store -> forEachMatch(c, tensor, itemPattern, keep,
        (index, item) -> store.accept(value == null ? item : c.value(value))));
  }
}
