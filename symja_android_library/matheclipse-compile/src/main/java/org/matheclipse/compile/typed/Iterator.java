package org.matheclipse.compile.typed;

import static org.matheclipse.compile.typed.TypedCompiler.notCompilable;

import java.util.function.Consumer;
import org.matheclipse.compile.typed.TypedCompiler.Block;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The iterator of a loop: <code>{n}, {i, max}, {i, min, max}, {i, min, max, step}</code> or
 * <code>{i, list}</code>.
 *
 * @param symbol the iterator variable, or <code>null</code>
 * @param count the Java variable which holds the number of steps
 * @param min the first value; <code>null</code> for a list
 * @param step the difference between two values
 * @param list the values, or <code>null</code>
 */
record Iterator(ISymbol symbol, String count, Operand min, Operand step, Operand list) {

  /** Compile an iterator; the code which counts the steps is written at once. */
  static Iterator of(TypedCompiler c, IExpr spec) {
    if (!spec.isList()) {
      return new Iterator(null, count(c, c.number(spec)), null, null, null);
    }
    int size = spec.argSize();
    IAST ast = (IAST) spec;
    if (size == 1) {
      return new Iterator(null, count(c, c.number(ast.arg1())), null, null, null);
    }
    if (size < 2 || size > 4 || !ast.arg1().isSymbol()) {
      throw notCompilable(spec);
    }
    ISymbol symbol = (ISymbol) ast.arg1();
    if (size == 2) {
      Operand max = c.value(ast.arg2());
      if (!max.type().isNumber()) {
        // the body may change the list
        Operand list = c.snapshot(c.tensor(max, ast.arg2()));
        return new Iterator(symbol, countVariable(c, list.code() + ".length()"), null, null,
            list.shared());
      }
      return new Iterator(symbol, count(c, max), TypedCompiler.integer(1), TypedCompiler.integer(1),
          null);
    }
    Operand min = c.temporaryUnlessLiteral(c.number(ast.arg2()));
    Operand max = c.temporaryUnlessLiteral(c.number(ast.arg3()));
    Operand step = size == 3 ? TypedCompiler.integer(1)
        : c.temporaryUnlessLiteral(c.number(ast.arg4()));
    ElementType element = c.widest(TypedCompiler.listOf(min, step));
    ElementType countElement = ElementType.widen(element, max.element());
    if (countElement == ElementType.COMPLEX) {
      throw notCompilable(spec);
    }
    String count = countVariable(c, "CompiledMath.count(" + c.convert(min, countElement).code()
        + ", " + c.convert(max, countElement).code() + ", " + c.convert(step, countElement).code()
        + ")");
    return new Iterator(symbol, count, c.convert(min, element), c.convert(step, element), null);
  }

  private static String count(TypedCompiler c, Operand max) {
    if (max.element() == ElementType.COMPLEX) {
      throw notCompilable("a complex number of steps");
    }
    return countVariable(c, max.type().isInteger() ? "CompiledMath.count(" + max.code() + ")"
        : "CompiledMath.count(1.0, " + max.code() + ", 1.0)");
  }

  private static String countVariable(TypedCompiler c, String code) {
    String name = c.name("n");
    c.emit("int " + name + " = " + code + ";");
    return name;
  }

  /** The value for a zero-based step. */
  private Operand value(TypedCompiler c, String index) {
    if (list != null) {
      return c.item(list, index, 1);
    }
    boolean unitStep = step.code().equals("1L");
    if (min.type().isInteger()) {
      if (unitStep) {
        return Operand.integer("(" + (min.code().equals("0L") ? "(long) " + index
            : min.code() + " + " + index) + ")");
      }
      return Operand.integer("(" + min.code() + " + " + index + " * " + step.code() + ")");
    }
    return Operand.real("(" + min.code() + " + " + index + " * " + step.code() + ")");
  }

  /** Declare the iterator variable for a zero-based step. */
  void declare(TypedCompiler c, String index) {
    if (symbol != null) {
      c.declare(symbol, value(c, index));
    }
  }

  /**
   * Write the loop.
   *
   * @param label the label of the loop, or <code>null</code>
   * @param body writes the body of the loop; it gets the name of the zero-based index
   */
  void loop(TypedCompiler c, String label, Consumer<String> body) {
    String index = c.name("k");
    Block block = c.capture(() -> {
      c.emitTick();
      c.openScope();
      declare(c, index);
      body.accept(index);
      c.closeScope();
      return Operand.VOID;
    });
    c.emit((label == null ? "" : label + ": ") + "for (int " + index + " = 0; " + index + " < "
        + count + "; " + index + "++) {");
    c.emitBlock(block.text());
    c.emit("}");
  }
}
