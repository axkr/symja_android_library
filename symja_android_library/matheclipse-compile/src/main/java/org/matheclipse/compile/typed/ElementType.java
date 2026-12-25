package org.matheclipse.compile.typed;

/** The type of a number in compiled code, ordered from the narrowest to the widest one. */
enum ElementType {
  BOOLEAN("boolean", null, "false"), //
  INTEGER("long", "IntegerTensor", "0L"), //
  REAL("double", "RealTensor", "0.0"), //
  COMPLEX("Complex", "ComplexTensor", "Complex.ZERO");

  /** The Java type of a value. */
  final String javaType;

  /** The Java class of an array, or <code>null</code> if there is none. */
  final String tensorClass;

  /** The Java source of the value a variable is initialized with. */
  final String zero;

  ElementType(String javaType, String tensorClass, String zero) {
    this.javaType = javaType;
    this.tensorClass = tensorClass;
    this.zero = zero;
  }

  boolean isNumber() {
    return this != BOOLEAN;
  }

  /** The narrowest type which holds the values of both, <code>null</code> if there is none. */
  static ElementType widen(ElementType a, ElementType b) {
    if (a == b) {
      return a;
    }
    if (a == BOOLEAN || b == BOOLEAN) {
      return null;
    }
    return a.compareTo(b) > 0 ? a : b;
  }
}
