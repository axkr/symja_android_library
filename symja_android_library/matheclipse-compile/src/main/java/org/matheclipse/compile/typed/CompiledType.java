package org.matheclipse.compile.typed;

/**
 * The type of a compiled expression.
 *
 * @param kind what the expression is
 * @param element the type of a value or of the elements of an array or bag
 * @param rank the number of dimensions of an array, 0 for a single value; for a bag, the rank of
 *        its items
 */
record CompiledType(Kind kind, ElementType element, int rank) {

  enum Kind {
    /** A truth value, a number or an array of numbers. */
    VALUE,
    /** No value: a loop, or an assignment whose value isn't used. */
    VOID,
    /** The code after the expression isn't reached: <code>Break()</code>, <code>Throw(x)</code>. */
    NEVER,
    /** <code>{}</code>, whose element type and rank the first element which is appended decides. */
    EMPTY,
    /** The value of <code>Internal`Bag</code>; the first item decides the element type. */
    BAG
  }

  static final CompiledType VOID = new CompiledType(Kind.VOID, null, 0);
  static final CompiledType NEVER = new CompiledType(Kind.NEVER, null, 0);
  static final CompiledType EMPTY = new CompiledType(Kind.EMPTY, ElementType.INTEGER, 1);
  static final CompiledType BOOLEAN = scalar(ElementType.BOOLEAN);
  static final CompiledType INTEGER = scalar(ElementType.INTEGER);
  static final CompiledType REAL = scalar(ElementType.REAL);
  static final CompiledType COMPLEX = scalar(ElementType.COMPLEX);

  static final CompiledType BAG = new CompiledType(Kind.BAG, null, 0);

  static CompiledType scalar(ElementType element) {
    return new CompiledType(Kind.VALUE, element, 0);
  }

  static CompiledType tensor(ElementType element, int rank) {
    return new CompiledType(Kind.VALUE, element, rank);
  }

  boolean isValue() {
    return kind == Kind.VALUE;
  }

  /** A single number. */
  boolean isNumber() {
    return kind == Kind.VALUE && rank == 0 && element.isNumber();
  }

  boolean isBoolean() {
    return kind == Kind.VALUE && rank == 0 && element == ElementType.BOOLEAN;
  }

  boolean isInteger() {
    return kind == Kind.VALUE && rank == 0 && element == ElementType.INTEGER;
  }

  /** An array of numbers. */
  boolean isTensor() {
    return kind == Kind.VALUE && rank > 0;
  }

  CompiledType withRank(int newRank) {
    return new CompiledType(kind, element, newRank);
  }

  CompiledType withElement(ElementType newElement) {
    return new CompiledType(kind, newElement, rank);
  }

  /** The Java type of a variable of this type. */
  String javaType() {
    if (kind == Kind.BAG) {
      return "Bag";
    }
    return rank == 0 ? element.javaType : element.tensorClass;
  }

  /** The Java source of the value a variable of this type is declared with. */
  String initialValue() {
    return kind == Kind.BAG || rank > 0 ? "null" : element.zero;
  }

  /**
   * The narrowest type a variable needs which holds values of both types, or <code>null</code> if
   * there is none.
   */
  static CompiledType unify(CompiledType a, CompiledType b) {
    if (a == null || a.kind == Kind.NEVER) {
      return b;
    }
    if (b == null || b.kind == Kind.NEVER || a.equals(b)) {
      return a;
    }
    if (a.kind == Kind.EMPTY && b.isTensor()) {
      return b;
    }
    if (b.kind == Kind.EMPTY && a.isTensor()) {
      return a;
    }
    if (a.kind == Kind.BAG && b.kind == Kind.BAG && (a.element == null || b.element == null)) {
      return a.element == null ? b : a;
    }
    if (a.kind != b.kind || a.rank != b.rank || a.element == null || b.element == null) {
      return null;
    }
    ElementType element = ElementType.widen(a.element, b.element);
    return element == null ? null : new CompiledType(a.kind, element, a.rank);
  }
}
