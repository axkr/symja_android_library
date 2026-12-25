package org.matheclipse.compile.typed;

import java.util.regex.Pattern;

/**
 * The result of compiling an expression: a Java expression which only reads local variables, so
 * that it can be written wherever the value is needed.
 *
 * @param type the type of the value
 * @param code the Java source; a compound expression is enclosed in parentheses
 * @param fresh whether nothing else refers to an array, so that a variable can take it without a
 *        copy
 */
record Operand(CompiledType type, String code, boolean fresh) {

  static final Operand VOID = new Operand(CompiledType.VOID, "", true);
  static final Operand NEVER = new Operand(CompiledType.NEVER, "", true);

  private static final Pattern SIMPLE = Pattern.compile("\\w+|\\(?-?[0-9.]+(E-?[0-9]+)?L?\\)?");

  static Operand of(CompiledType type, String code) {
    return new Operand(type, code, true);
  }

  static Operand bool(String code) {
    return new Operand(CompiledType.BOOLEAN, code, true);
  }

  static Operand integer(String code) {
    return new Operand(CompiledType.INTEGER, code, true);
  }

  static Operand real(String code) {
    return new Operand(CompiledType.REAL, code, true);
  }

  static Operand complex(String code) {
    return new Operand(CompiledType.COMPLEX, code, true);
  }

  /** The same value which something else refers to, too. */
  Operand shared() {
    return fresh ? new Operand(type, code, false) : this;
  }

  /** Whether the source is a variable or a number, which can be repeated. */
  boolean isSimple() {
    return SIMPLE.matcher(code).matches();
  }

  ElementType element() {
    return type.element();
  }

  int rank() {
    return type.rank();
  }
}
