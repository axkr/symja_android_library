package org.matheclipse.compile.typed;

import static org.matheclipse.compile.typed.TypedCompiler.notCompilable;

import java.util.function.Supplier;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;

/** Patterns which can be decided for a number or an array whose type is known. */
final class Patterns {

  private Patterns() {}

  /**
   * Compile the test whether a value matches a pattern. A pattern variable is bound in the
   * innermost scope.
   *
   * @param value a value whose source can be repeated
   */
  static Operand matches(TypedCompiler c, Operand value, IExpr pattern) {
    if (pattern.isBlank() || pattern.isPattern()) {
      IPatternObject blank = (IPatternObject) pattern;
      if (blank.getSymbol() != null) {
        c.bind(blank.getSymbol(), value);
      }
      return Operand.bool(Boolean.toString(hasHead(value, blank.getHeadTest(), pattern)));
    }
    if (pattern instanceof IPatternObject) {
      throw notCompilable(pattern);
    }
    if (pattern.isAST(S.PatternTest, 3)) {
      Operand matches = matches(c, value, pattern.first());
      return and(c, matches, () -> {
        Operand test = c.apply(pattern.second(), TypedCompiler.listOf(value), false);
        if (!test.type().isBoolean()) {
          throw notCompilable(pattern);
        }
        return test;
      });
    }
    if (pattern.isAST(S.Condition, 3)) {
      return and(c, matches(c, value, pattern.first()), () -> c.bool(pattern.second()));
    }
    if (pattern.isAST(S.Except, 2)) {
      return not(matches(c, value, pattern.first()));
    }
    if (pattern.isAST(S.Alternatives)) {
      IAST alternatives = (IAST) pattern;
      Operand result = Operand.bool("false");
      for (int i = 1; i < alternatives.size(); i++) {
        if (!alternatives.get(i).isFree(x -> x.isPattern(), true)) {
          throw notCompilable(pattern);
        }
        Operand next = matches(c, value, alternatives.get(i));
        result = result.code().equals("false") ? next : next.code().equals("false") ? result
            : Operand.bool("(" + result.code() + " || " + next.code() + ")");
      }
      return result;
    }
    Operand other = c.atom(c.value(pattern));
    if (value.type().isBoolean() && other.type().isBoolean()) {
      return Operand.bool("(" + value.code() + " == " + other.code() + ")");
    }
    if (value.rank() != other.rank() || !value.type().isValue() || !other.type().isValue()
        || value.type().isBoolean() || other.type().isBoolean() || !canBeSame(value, other)) {
      return Operand.bool("false");
    }
    return ScalarFunctions.same(c, value, other, true);
  }

  /** An integer isn't the same as a real number, so that <code>2</code> doesn't match 2.0. */
  static boolean canBeSame(Operand x, Operand y) {
    return (x.element() == ElementType.INTEGER) == (y.element() == ElementType.INTEGER);
  }

  static Operand not(Operand condition) {
    return switch (condition.code()) {
      case "true" -> Operand.bool("false");
      case "false" -> Operand.bool("true");
      default -> Operand.bool("(!" + condition.code() + ")");
    };
  }

  private static Operand and(TypedCompiler c, Operand first,
      Supplier<Operand> second) {
    if (first.code().equals("false")) {
      return first;
    }
    if (first.code().equals("true")) {
      return second.get();
    }
    return c.conditional(first, second, () -> Operand.bool("false"), false);
  }

  private static boolean hasHead(Operand value, IExpr head, IExpr pattern) {
    if (head == null) {
      return true;
    }
    if (value.rank() > 0) {
      return head == S.List;
    }
    switch (value.element()) {
      case INTEGER:
        return head == S.Integer;
      case REAL:
        return head == S.Real;
      case COMPLEX:
        return head == S.Complex;
      default:
        return false;
    }
  }
}
