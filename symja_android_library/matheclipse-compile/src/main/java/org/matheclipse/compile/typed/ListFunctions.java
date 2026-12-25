package org.matheclipse.compile.typed;

import static org.matheclipse.compile.typed.TypedCompiler.listOf;
import static org.matheclipse.compile.typed.TypedCompiler.notCompilable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import org.matheclipse.compile.typed.TypedCompiler.Variable;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;

/** Functions of lists, which call {@link org.matheclipse.compile.runtime.Tensors}. */
final class ListFunctions {

  private ListFunctions() {}

  static void register() {
    registerParts();
    registerStructure();
    registerOrder();
    registerMembership();
    registerTotals();
    registerLinearAlgebra();
    registerBags();
  }

  private static void requireArguments(IAST ast, int min, int max) {
    if (ast.argSize() < min || ast.argSize() > max) {
      throw notCompilable(ast);
    }
  }

  /** A call of a method of <code>Tensors</code> which returns a tensor. */
  private static Operand call(CompiledType type, String method, String... arguments) {
    return Operand.of(type,
        TypedCompiler.cast(type, "Tensors." + method + "(" + String.join(", ", arguments) + ")"));
  }

  /** A call which returns a tensor whose rank may be 0. */
  private static Operand reduced(CompiledType type, String method, String... arguments) {
    if (type.rank() > 0) {
      return call(type, method, arguments);
    }
    return Operand.of(type,
        "Tensors." + method + "(" + String.join(", ", arguments) + ").data[0]");
  }

  /** Register a function of one list. */
  private static void unary(IBuiltInSymbol symbol, BiFunction<TypedCompiler, Operand, Operand> f) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      requireArguments(ast, 1, 1);
      return f.apply(c, c.tensor(ast.arg1()));
    });
  }

  /** The dimensions of a new array: a number or a list. */
  static List<String> dimensions(TypedCompiler c, IExpr spec) {
    List<String> result = new ArrayList<>();
    if (!spec.isList()) {
      result.add(c.integer(spec).code());
      return result;
    }
    for (Operand value : c.values((IAST) spec)) {
      if (!value.type().isInteger()) {
        throw notCompilable(spec);
      }
      result.add(value.code());
    }
    if (result.isEmpty()) {
      throw notCompilable(spec);
    }
    return result;
  }

  // --- parts ---

  private static Operand part(TypedCompiler c, IAST ast) {
    if (ast.argSize() == 0) {
      throw notCompilable(ast);
    }
    Operand tensor = c.tensor(ast.arg1());
    return ast.argSize() == 1 ? tensor : PartSpecification.of(c, ast, tensor.rank()).read(c, tensor);
  }

  /** The source of the <code>PartSpec</code> of <code>Take</code> or <code>Drop</code>. */
  private static String range(TypedCompiler c, IExpr spec, boolean take) {
    if (spec == S.All && take) {
      return "PartSpec.ALL";
    }
    if (!spec.isList()) {
      return (take ? "PartSpec.take(" : "PartSpec.drop(") + c.integer(spec).code() + ")";
    }
    IAST list = (IAST) spec;
    if (list.argSize() < 1 || list.argSize() > 3) {
      throw notCompilable(spec);
    }
    String from = c.atom(c.integer(list.arg1())).code();
    String to = list.argSize() == 1 ? from : c.integer(list.arg2()).code();
    String step = list.argSize() == 3 ? c.integer(list.arg3()).code() : "1L";
    return (take ? "PartSpec.span(" : "PartSpec.drop(") + from + ", " + to + ", " + step + ")";
  }

  private static void registerRange(IBuiltInSymbol symbol, boolean take) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      requireArguments(ast, 2, Integer.MAX_VALUE);
      Operand tensor = c.tensor(ast.arg1());
      if (ast.argSize() - 1 > tensor.rank()) {
        throw notCompilable(ast);
      }
      String[] arguments = new String[ast.argSize()];
      arguments[0] = tensor.code();
      for (int i = 2; i < ast.size(); i++) {
        arguments[i - 1] = range(c, ast.get(i), take);
      }
      return call(tensor.type(), "part", arguments);
    });
  }

  private static void registerParts() {
    TypedCompiler.register(S.List, (c, ast, discard) -> c.list(ast));
    TypedCompiler.register(S.Part, (c, ast, discard) -> part(c, ast));
    TypedCompiler.register("Compile`GetElement", (c, ast, discard) -> part(c, ast));
    TypedCompiler.register(S.Indexed, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      IAST indices = ast.arg2().makeList();
      IASTAppendable part = F.ast(S.Part, indices.argSize() + 1);
      part.append(ast.arg1());
      part.appendArgs(indices);
      return part(c, part);
    });
    unary(S.First, (c, t) -> c.item(t, t.code() + ".index(1L)", 1));
    unary(S.Last, (c, t) -> c.item(t, t.code() + ".index(-1L)", 1));
    unary(S.Rest, (c, t) -> call(t.type(), "part", t.code(), "PartSpec.drop(1L)"));
    unary(S.Most, (c, t) -> call(t.type(), "part", t.code(), "PartSpec.drop(-1L)"));
    registerRange(S.Take, true);
    registerRange(S.Drop, false);
  }

  // --- structure ---

  private static Operand length(Operand tensor) {
    return Operand.integer("((long) " + tensor.code() + ".length())");
  }

  /** Two values as lists and items with the wider of their element types. */
  private static List<Operand> sameElement(TypedCompiler c, Operand... operands) {
    ElementType element = c.widest(listOf(operands));
    List<Operand> result = new ArrayList<>();
    for (Operand operand : operands) {
      result.add(c.convert(operand, element));
    }
    return result;
  }

  /** <code>Append</code>, <code>Prepend</code>, <code>Insert</code>, ...: a list and an item. */
  private static Operand withItem(TypedCompiler c, String method, Operand list, Operand item,
      String... more) {
    c.requireNumeric(item);
    CompiledType itemType = item.type();
    if (list.type().kind() == CompiledType.Kind.EMPTY) {
      list = c.convert(list, itemType.withRank(itemType.rank() + 1));
    }
    if (list.rank() != item.rank() + 1 || !list.type().isTensor()) {
      throw notCompilable(method);
    }
    List<Operand> converted = sameElement(c, list, item);
    String[] arguments = new String[2 + more.length];
    arguments[0] = converted.get(0).code();
    arguments[1] = TypedCompiler.asTensor(converted.get(1));
    System.arraycopy(more, 0, arguments, 2, more.length);
    return call(converted.get(0).type(), method, arguments);
  }

  /** Some lists with the same type. */
  private static List<Operand> lists(TypedCompiler c, IAST ast) {
    List<Operand> values = c.values(ast);
    if (values.isEmpty()) {
      throw notCompilable(ast);
    }
    CompiledType type = c.unify(values);
    if (type.kind() == CompiledType.Kind.EMPTY) {
      type = CompiledType.tensor(ElementType.INTEGER, 1);
    }
    if (!type.isTensor()) {
      throw notCompilable(ast);
    }
    List<Operand> result = new ArrayList<>();
    for (Operand value : values) {
      result.add(c.convert(value, type));
    }
    return result;
  }

  private static String[] codes(List<Operand> operands) {
    return operands.stream().map(Operand::code).toArray(String[]::new);
  }

  /** A function of any number of lists of the same type. */
  private static void registerLists(IBuiltInSymbol symbol, String method) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      List<Operand> lists = lists(c, ast);
      return call(lists.get(0).type(), method, codes(lists));
    });
  }

  private static void registerStructure() {
    TypedCompiler.register(S.Length, (c, ast, discard) -> {
      requireArguments(ast, 1, 1);
      Operand value = c.value(ast.arg1());
      return value.type().isNumber() ? Operand.integer("0L") : length(c.tensor(value, ast.arg1()));
    });
    TypedCompiler.register(S.Dimensions, (c, ast, discard) -> {
      requireArguments(ast, 1, 1);
      Operand value = c.value(ast.arg1());
      return value.type().isNumber() ? c.list(F.CEmptyList)
          : call(CompiledType.tensor(ElementType.INTEGER, 1), "dimensions",
              c.tensor(value, ast.arg1()).code());
    });
    registerRank(S.ArrayDepth, 0);
    registerRank(S.TensorRank, 0);
    registerRank(S.Depth, 1);
    TypedCompiler.register(S.Range, (c, ast, discard) -> {
      requireArguments(ast, 1, 3);
      List<Operand> values = c.values(ast);
      Operand one = TypedCompiler.integer(1);
      Operand min = ast.argSize() == 1 ? one : values.get(0);
      Operand max = ast.argSize() == 1 ? values.get(0) : values.get(1);
      Operand step = ast.argSize() == 3 ? values.get(2) : one;
      if (min.rank() + max.rank() + step.rank() > 0) {
        throw notCompilable(ast);
      }
      ElementType element = c.widest(listOf(min, step));
      if (c.widest(listOf(min, max, step)) == ElementType.COMPLEX) {
        throw notCompilable(ast);
      }
      if (element == ElementType.INTEGER && max.element() == ElementType.REAL) {
        max = Operand.integer("CompiledMath.floor(" + max.code() + ")");
      }
      return call(CompiledType.tensor(element, 1), "range", c.convert(min, element).code(),
          c.convert(max, element).code(), c.convert(step, element).code());
    });
    TypedCompiler.register(S.ConstantArray, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      Operand value = c.requireNumeric(c.value(ast.arg1()));
      List<String> dims = dimensions(c, ast.arg2());
      return call(value.type().withRank(value.rank() + dims.size()), "constantArray",
          TypedCompiler.asTensor(value), "Tensors.dims(" + String.join(", ", dims) + ")");
    });
    TypedCompiler.register(S.IdentityMatrix, (c, ast, discard) -> {
      requireArguments(ast, 1, 1);
      return call(CompiledType.tensor(ElementType.INTEGER, 2), "identityMatrix",
          c.integer(ast.arg1()).code());
    });
    unary(S.DiagonalMatrix, (c, t) -> {
      requireRank(t, 1);
      return call(t.type().withRank(2), "diagonalMatrix", t.code());
    });
    unary(S.Diagonal, (c, t) -> {
      requireRank(t, 2);
      return call(t.type().withRank(1), "diagonal", t.code());
    });
    registerLists(S.Join, "join");
    TypedCompiler.register(S.Append, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      List<Operand> values = c.values(ast);
      return withItem(c, "append", values.get(0), values.get(1));
    });
    TypedCompiler.register(S.Prepend, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      List<Operand> values = c.values(ast);
      return withItem(c, "prepend", values.get(0), values.get(1));
    });
    TypedCompiler.register(S.Insert, (c, ast, discard) -> {
      requireArguments(ast, 3, 3);
      List<Operand> values = c.values(ast);
      if (!values.get(2).type().isInteger()) {
        throw notCompilable(ast);
      }
      return withItem(c, "insert", values.get(0), values.get(1), values.get(2).code());
    });
    TypedCompiler.register(S.Delete, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      Operand list = c.tensor(ast.arg1());
      IExpr position = ast.arg2().isList1() ? ast.arg2().first() : ast.arg2();
      return call(list.type(), "delete", list.code(), c.integer(position).code());
    });
    TypedCompiler.register(S.ReplacePart, (c, ast, discard) -> {
      requireArguments(ast, 2, 3);
      boolean rule = ast.argSize() == 2;
      if (rule && !ast.arg2().isRuleAST()) {
        throw notCompilable(ast);
      }
      IExpr position = rule ? ast.arg2().first() : ast.arg3();
      IExpr item = rule ? ast.arg2().second() : ast.arg2();
      if (position.isList1()) {
        position = position.first();
      }
      List<Operand> values = c.values(F.list(ast.arg1(), item, position));
      if (!values.get(2).type().isInteger()) {
        throw notCompilable(ast);
      }
      return withItem(c, "replacePart", values.get(0), values.get(1), values.get(2).code());
    });
    unary(S.Reverse, (c, t) -> call(t.type(), "reverse", t.code()));
    registerRotate(S.RotateLeft, "");
    registerRotate(S.RotateRight, "-");
    TypedCompiler.register(S.Flatten, (c, ast, discard) -> {
      requireArguments(ast, 1, 2);
      Operand t = c.tensor(ast.arg1());
      int levels = ast.argSize() == 1 ? t.rank() - 1 : ast.arg2().toIntDefault();
      if (levels < 0) {
        throw notCompilable(ast);
      }
      levels = Math.min(levels, t.rank() - 1);
      return call(t.type().withRank(t.rank() - levels), "flatten", t.code(),
          Integer.toString(levels));
    });
    TypedCompiler.register(S.Partition, (c, ast, discard) -> {
      requireArguments(ast, 2, 3);
      Operand t = c.tensor(ast.arg1());
      Operand n = c.atom(c.integer(ast.arg2()));
      Operand d = ast.argSize() == 3 ? c.integer(ast.arg3()) : n;
      return call(t.type().withRank(t.rank() + 1), "partition", t.code(), n.code(), d.code());
    });
    unary(S.Transpose, (c, t) -> transpose(t));
    unary(S.ConjugateTranspose, (c, t) -> {
      Operand result = transpose(t);
      return t.element() != ElementType.COMPLEX ? result
          : c.elementwise(listOf(c.atom(result)),
              x -> Operand.complex(x.get(0).code() + ".conjugate()"));
    });
    registerPad(S.PadLeft, "padLeft");
    registerPad(S.PadRight, "padRight");
    TypedCompiler.register(S.IntegerDigits, (c, ast, discard) -> {
      requireArguments(ast, 1, 3);
      String[] arguments = new String[Math.max(ast.argSize(), 2)];
      arguments[1] = "10L";
      List<Operand> values = c.values(ast);
      for (int i = 0; i < values.size(); i++) {
        if (!values.get(i).type().isInteger()) {
          throw notCompilable(ast);
        }
        arguments[i] = values.get(i).code();
      }
      return call(CompiledType.tensor(ElementType.INTEGER, 1), "integerDigits", arguments);
    });
    TypedCompiler.register(S.FromDigits, (c, ast, discard) -> {
      requireArguments(ast, 1, 2);
      Operand digits = c.tensor(ast.arg1());
      if (!digits.type().equals(CompiledType.tensor(ElementType.INTEGER, 1))) {
        throw notCompilable(ast);
      }
      String base = ast.argSize() == 2 ? c.integer(ast.arg2()).code() : "10L";
      return Operand.integer("Tensors.fromDigits(" + digits.code() + ", " + base + ")");
    });
  }

  private static void requireRank(Operand tensor, int rank) {
    if (tensor.rank() != rank) {
      throw notCompilable("a list of rank " + rank + " is needed");
    }
  }

  private static Operand transpose(Operand t) {
    if (t.rank() < 2) {
      throw notCompilable(S.Transpose);
    }
    return call(t.type(), "transpose", t.code());
  }

  /** The rank is known without looking at the value. */
  private static void registerRank(IBuiltInSymbol symbol, int offset) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      requireArguments(ast, 1, 1);
      Operand value = c.requireNumeric(c.value(ast.arg1()));
      return TypedCompiler.integer(value.rank() + offset);
    });
  }

  private static void registerRotate(IBuiltInSymbol symbol, String sign) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      requireArguments(ast, 1, 2);
      Operand t = c.tensor(ast.arg1());
      String n = ast.argSize() == 2 ? c.integer(ast.arg2()).code() : "1L";
      return call(t.type(), "rotateLeft", t.code(), sign + n);
    });
  }

  private static void registerPad(IBuiltInSymbol symbol, String method) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      requireArguments(ast, 2, 3);
      Operand t = c.tensor(ast.arg1());
      requireRank(t, 1);
      String n = c.integer(ast.arg2()).code();
      Operand padding = ast.argSize() == 3 ? c.number(ast.arg3()) : TypedCompiler.integer(0);
      List<Operand> converted = sameElement(c, t, padding);
      return call(converted.get(0).type(), method, converted.get(0).code(), n,
          TypedCompiler.asTensor(converted.get(1)));
    });
  }

  // --- order ---

  private static void requireOrdered(Operand t) {
    if (t.element() == ElementType.COMPLEX) {
      throw notCompilable("a list of real numbers is needed");
    }
  }

  private static void registerSet(IBuiltInSymbol symbol, String method) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      List<Operand> lists = lists(c, ast);
      requireOrdered(lists.get(0));
      return call(lists.get(0).type(), method, codes(lists));
    });
  }

  private static void registerOrder() {
    TypedCompiler.register(S.Sort, (c, ast, discard) -> {
      requireArguments(ast, 1, 2);
      Operand t = c.tensor(ast.arg1());
      requireOrdered(t);
      Operand sorted = call(t.type(), "sort", t.code());
      if (ast.argSize() == 1 || (ast.arg2() == S.Less && t.rank() == 1)) {
        return sorted;
      }
      if (ast.arg2() == S.Greater && t.rank() == 1) {
        return call(t.type(), "reverse", sorted.code());
      }
      throw notCompilable(ast);
    });
    unary(S.Ordering, (c, t) -> {
      requireOrdered(t);
      return call(CompiledType.tensor(ElementType.INTEGER, 1), "ordering", t.code());
    });
    unary(S.OrderedQ, (c, t) -> {
      requireOrdered(t);
      return Operand.bool("Tensors.orderedQ(" + t.code() + ")");
    });
    unary(S.Signature, (c, t) -> {
      requireOrdered(t);
      return Operand.integer("Tensors.signature(" + t.code() + ")");
    });
    registerSet(S.Union, "union");
    registerSet(S.Intersection, "intersection");
    registerSet(S.Complement, "complement");
    unary(S.DeleteDuplicates, (c, t) -> {
      requireOrdered(t);
      return call(t.type(), "deleteDuplicates", t.code());
    });
    unary(S.Tally, (c, t) -> {
      if (!t.type().equals(CompiledType.tensor(ElementType.INTEGER, 1))) {
        // a list of real numbers and their integer counts isn't an array of one type
        throw notCompilable(S.Tally);
      }
      return call(CompiledType.tensor(ElementType.INTEGER, 2), "tally", t.code());
    });
    TypedCompiler.register(S.Permutations, (c, ast, discard) -> {
      requireArguments(ast, 1, 1);
      Operand t = c.tensor(ast.arg1());
      return c.external(S.Permutations, listOf(t), t.type().withRank(t.rank() + 1));
    });
  }

  // --- membership ---

  /** Whether the argument is an expression whose value is looked for. */
  private static boolean isPatternFree(IExpr pattern) {
    return !(pattern instanceof IPatternObject || pattern.isAlternatives()
        || pattern.isAST(S.Except) || pattern.isAST(S.PatternTest) || pattern.isAST(S.Condition));
  }

  /**
   * A list and a value with the same element type.
   *
   * @param isItem whether the value has to have the rank of an item of the list, not of a deeper
   *        part
   * @return <code>null</code> if the value can't be in the list
   */
  private static List<Operand> listAndItem(TypedCompiler c, IAST ast, boolean isItem) {
    List<Operand> values = c.values(ast);
    Operand list = c.tensor(values.get(0), ast.arg1());
    Operand item = c.requireNumeric(values.get(1));
    if (isItem ? item.rank() != list.rank() - 1 : item.rank() >= list.rank()) {
      return null;
    }
    return Patterns.canBeSame(list, item) ? sameElement(c, list, item) : null;
  }

  private static void registerMembership() {
    TypedCompiler.register(S.MemberQ, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      if (!isPatternFree(ast.arg2())) {
        return Operand.bool("(" + FunctionalFunctions.count(c, ast).code() + " > 0)");
      }
      List<Operand> x = listAndItem(c, ast, true);
      return x == null ? Operand.bool("false")
          : Operand.bool("Tensors.memberQ(" + x.get(0).code() + ", "
              + TypedCompiler.asTensor(x.get(1)) + ")");
    });
    TypedCompiler.register(S.FreeQ, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      if (!isPatternFree(ast.arg2())) {
        Operand list = FunctionalFunctions.source(c, ast.arg1(), ast.arg2());
        requireRank(list, 1);
        return Operand
            .bool("(" + FunctionalFunctions.count(c, list, ast.arg2()).code() + " == 0)");
      }
      List<Operand> x = listAndItem(c, ast, false);
      return x == null ? Operand.bool("true")
          : Operand.bool("(Tensors.position(" + x.get(0).code() + ", "
              + TypedCompiler.asTensor(x.get(1)) + ").length() == 0)");
    });
    TypedCompiler.register(S.Count, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      if (!isPatternFree(ast.arg2())) {
        return FunctionalFunctions.count(c, ast);
      }
      List<Operand> x = listAndItem(c, ast, true);
      return x == null ? Operand.integer("0L")
          : Operand.integer("Tensors.count(" + x.get(0).code() + ", "
              + TypedCompiler.asTensor(x.get(1)) + ")");
    });
    TypedCompiler.register(S.Position, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      if (!isPatternFree(ast.arg2())) {
        return FunctionalFunctions.position(c, ast);
      }
      List<Operand> x = listAndItem(c, ast, false);
      if (x == null) {
        throw notCompilable(ast);
      }
      return call(CompiledType.tensor(ElementType.INTEGER, 2), "position", x.get(0).code(),
          TypedCompiler.asTensor(x.get(1)));
    });
    registerCases(S.Cases, true);
    registerCases(S.DeleteCases, false);
  }

  private static void registerCases(IBuiltInSymbol symbol, boolean keep) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      if (!isPatternFree(ast.arg2()) || ast.arg2().isRuleAST()) {
        return FunctionalFunctions.cases(c, ast, keep);
      }
      Operand list = c.tensor(ast.arg1());
      Operand item = c.requireNumeric(c.value(ast.arg2()));
      if (!Patterns.canBeSame(list, item) || item.element().compareTo(list.element()) > 0
          || item.rank() != list.rank() - 1) {
        throw notCompilable(ast);
      }
      return call(list.type(), "cases", list.code(),
          TypedCompiler.asTensor(c.convert(item, list.element())), Boolean.toString(keep));
    });
  }

  // --- totals and statistics ---

  static Operand total(Operand t, int levels) {
    return reduced(t.type().withRank(t.rank() - levels), "total", t.code(),
        Integer.toString(levels));
  }

  private static void registerTotals() {
    TypedCompiler.register(S.Total, (c, ast, discard) -> {
      requireArguments(ast, 1, 2);
      Operand t = c.tensor(ast.arg1());
      int levels = ast.argSize() == 1 ? 1
          : ast.arg2().isInfinity() ? t.rank() : ast.arg2().toIntDefault();
      if (levels < 1) {
        throw notCompilable(ast);
      }
      return total(t, Math.min(levels, t.rank()));
    });
    unary(S.Accumulate, (c, t) -> call(t.type(), "accumulate", t.code()));
    unary(S.Differences, (c, t) -> call(t.type(), "differences", t.code()));
    unary(S.Ratios, (c, t) -> {
      requireOrdered(t);
      Operand real = c.convert(t, ElementType.REAL);
      return call(real.type(), "ratios", real.code());
    });
    registerStatistics(S.Mean, "mean", true);
    registerStatistics(S.Median, "median", false);
    registerStatistics(S.Variance, "variance", false);
    registerStatistics(S.StandardDeviation, "standardDeviation", false);
  }

  private static void registerStatistics(IBuiltInSymbol symbol, String method, boolean complex) {
    unary(symbol, (c, t) -> {
      if (t.element() == ElementType.COMPLEX && complex) {
        return reduced(t.type().withRank(t.rank() - 1), method, t.code());
      }
      requireOrdered(t);
      Operand real = c.convert(t, ElementType.REAL);
      return reduced(real.type().withRank(t.rank() - 1), method, real.code());
    });
  }

  // --- linear algebra ---

  private static Operand realMatrix(TypedCompiler c, Operand t) {
    requireRank(t, 2);
    requireOrdered(t);
    return c.convert(t, ElementType.REAL);
  }

  private static void registerLinearAlgebra() {
    TypedCompiler.register(S.Dot, (c, ast, discard) -> {
      requireArguments(ast, 2, Integer.MAX_VALUE);
      List<Operand> values = c.values(ast);
      Operand result = values.get(0);
      for (int i = 1; i < values.size(); i++) {
        List<Operand> x = sameElement(c, result, values.get(i));
        if (x.get(0).rank() == 0 || x.get(1).rank() == 0) {
          throw notCompilable(ast);
        }
        result = reduced(x.get(0).type().withRank(x.get(0).rank() + x.get(1).rank() - 2), "dot",
            x.get(0).code(), x.get(1).code());
      }
      return result;
    });
    TypedCompiler.register(S.Cross, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      List<Operand> x = sameElement(c, c.values(ast).toArray(new Operand[2]));
      requireRank(x.get(0), 1);
      requireRank(x.get(1), 1);
      requireOrdered(x.get(0));
      return call(x.get(0).type(), "cross", codes(x));
    });
    TypedCompiler.register(S.Norm, (c, ast, discard) -> {
      requireArguments(ast, 1, 1);
      Operand x = c.requireNumeric(c.value(ast.arg1()));
      if (x.rank() == 0) {
        return ScalarFunctions.abs(c, x);
      }
      if (x.rank() > 1) {
        return c.external(S.Norm, listOf(x), CompiledType.REAL);
      }
      return Operand.real("Tensors.norm("
          + (x.element() == ElementType.INTEGER ? c.convert(x, ElementType.REAL) : x).code()
          + ")");
    });
    unary(S.Tr, (c, t) -> {
      if (t.rank() == 1) {
        return total(t, 1);
      }
      requireRank(t, 2);
      return total(call(t.type().withRank(1), "diagonal", t.code()), 1);
    });
    unary(S.Det, (c, t) -> Operand.real("Tensors.det(" + realMatrix(c, t).code() + ")"));
    unary(S.Inverse, (c, t) -> {
      Operand matrix = realMatrix(c, t);
      return call(matrix.type(), "inverse", matrix.code());
    });
    TypedCompiler.register(S.LinearSolve, (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      List<Operand> values = c.values(ast);
      Operand matrix = realMatrix(c, values.get(0));
      Operand rhs = values.get(1);
      if (!rhs.type().isTensor() || rhs.rank() > 2) {
        throw notCompilable(ast);
      }
      requireOrdered(rhs);
      rhs = c.convert(rhs, ElementType.REAL);
      return call(rhs.type(), "linearSolve", matrix.code(), rhs.code());
    });
  }

  // --- bags ---

  private static void registerBags() {
    TypedCompiler.register("Internal`Bag", (c, ast, discard) -> {
      requireArguments(ast, 0, 1);
      if (ast.argSize() == 0 || ast.arg1().isEmptyList()) {
        return Operand.of(CompiledType.BAG, "null");
      }
      Operand list = c.tensor(ast.arg1());
      CompiledType type = new CompiledType(CompiledType.Kind.BAG, list.element(), list.rank() - 1);
      Operand bag = c.temporary(c.convert(Operand.of(CompiledType.BAG, "null"), type));
      c.emit(bag.code() + ".addAll(" + list.code() + ");");
      return bag;
    });
    TypedCompiler.register("Internal`StuffBag", (c, ast, discard) -> {
      requireArguments(ast, 2, 3);
      Variable variable = c.variable(ast.arg1());
      Operand value = c.requireNumeric(c.value(ast.arg2()));
      boolean items = ast.argSize() == 3;
      if (items && (!ast.arg3().isOne() || value.rank() == 0)) {
        throw notCompilable(ast);
      }
      c.widen(variable, new CompiledType(CompiledType.Kind.BAG, value.element(),
          items ? value.rank() - 1 : value.rank()));
      c.emit(variable.name + (items ? ".addAll(" : ".add(")
          + c.convert(value, variable.type.element()).code() + ");");
      return discard ? Operand.VOID : c.read(variable);
    });
    TypedCompiler.register("Internal`BagLength", (c, ast, discard) -> {
      requireArguments(ast, 1, 1);
      Operand bag = bag(c, ast);
      // nothing is added to a bag without a type
      return Operand
          .integer(bag.element() == null ? "0L" : "((long) " + bag.code() + ".count())");
    });
    TypedCompiler.register("Internal`BagPart", (c, ast, discard) -> {
      requireArguments(ast, 2, 2);
      Operand bag = bag(c, ast);
      ElementType element = bag.element() == null ? ElementType.INTEGER : bag.element();
      CompiledType type = CompiledType.tensor(element, bag.rank() + 1);
      Operand items = Operand.of(type, bag.element() == null ? "new IntegerTensor(0)"
          : TypedCompiler.cast(type, bag.code() + ".toTensor(" + bag.rank() + ")"));
      if (ast.arg2() == S.All) {
        return items;
      }
      Operand list = c.temporary(items);
      return PartSpecification.of(c, ast, type.rank()).read(c, list);
    });
  }

  private static Operand bag(TypedCompiler c, IAST ast) {
    Operand bag = c.value(ast.arg1());
    if (bag.type().kind() != CompiledType.Kind.BAG) {
      throw notCompilable(ast);
    }
    return bag;
  }
}
