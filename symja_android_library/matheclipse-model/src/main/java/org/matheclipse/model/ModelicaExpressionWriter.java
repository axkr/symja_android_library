package org.matheclipse.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IReal;

/**
 * Writes a Symja expression as a Modelica expression.
 *
 * <p>
 * Parentheses follow the Modelica grammar, which is stricter than Symja's: a sign is only allowed
 * at the start of a sum (<code>a*(-b)</code>), powers and relations don't associate
 * (<code>(a^b)^c</code>), and an <code>if</code> expression inside of an operator is always in
 * parentheses.
 *
 * <p>
 * An expression without a Modelica counterpart throws an {@link ArgumentTypeException}, so that a
 * model is never written with a function the Modelica compiler doesn't know.
 */
final class ModelicaExpressionWriter {

  /** Precedences of the Modelica grammar, from loose to tight. */
  static final int EXPRESSION = 0;
  static final int OR = 1;
  private static final int AND = 2;
  private static final int NOT = 3;
  private static final int RELATION = 4;
  private static final int SUM = 5;
  private static final int TERM = 6;
  private static final int FACTOR = 7;
  private static final int PRIMARY = 8;

  /** Functions of one argument which have the same meaning in Modelica. */
  static final Map<IExpr, String> FUNCTIONS = Map.ofEntries( //
      Map.entry(S.Abs, "abs"), //
      Map.entry(S.ArcCos, "acos"), //
      Map.entry(S.ArcSin, "asin"), //
      Map.entry(S.ArcTan, "atan"), //
      Map.entry(S.Ceiling, "ceil"), //
      Map.entry(S.Cos, "cos"), //
      Map.entry(S.Cosh, "cosh"), //
      Map.entry(S.Exp, "exp"), //
      Map.entry(S.Floor, "floor"), //
      Map.entry(S.Log, "log"), //
      Map.entry(S.Log10, "log10"), //
      Map.entry(S.Sign, "sign"), //
      Map.entry(S.Sin, "sin"), //
      Map.entry(S.Sinh, "sinh"), //
      Map.entry(S.Sqrt, "sqrt"), //
      Map.entry(S.Tan, "tan"), //
      Map.entry(S.Tanh, "tanh"));

  static final Map<IExpr, String> RELATIONS = Map.of( //
      S.Equal, "==", S.Unequal, "<>", S.Less, "<", S.LessEqual, "<=", S.Greater, ">",
      S.GreaterEqual, ">=");

  /**
   * A piece of Modelica text and the precedence of its outermost operator; <code>negated</code> if
   * it is a minus sign followed by a single term.
   */
  private record Text(String text, int precedence, boolean negated) {
    Text(String text, int precedence) {
      this(text, precedence, false);
    }

    static Text negate(String term) {
      return new Text("-" + term, SUM, true);
    }

    String in(int minPrecedence) {
      return precedence < minPrecedence ? "(" + text + ")" : text;
    }
  }

  private final IExpr timeVariable;

  /** The argument of the dependent variables: the time variable, or the start time. */
  private final IExpr instant;

  /**
   * The text of the <code>n</code>-th derivative of a variable, <code>null</code> if the
   * expression isn't a variable of the model.
   */
  private final BiFunction<IExpr, Integer, String> variables;

  /**
   * @param timeVariable the independent variable, written as <code>time</code>
   * @param instant the argument which the dependent variables have in the expressions
   * @param variables maps a variable or parameter and the order of its derivative to its text
   */
  ModelicaExpressionWriter(IExpr timeVariable, IExpr instant,
      BiFunction<IExpr, Integer, String> variables) {
    this.timeVariable = timeVariable;
    this.instant = instant;
    this.variables = variables;
  }

  String write(IExpr expr) {
    return write(expr, EXPRESSION);
  }

  /** The value of a parameter, which may be a string, or an array of values. */
  String writeValue(IExpr value) {
    if (value.isList() && value.argSize() > 0) {
      List<String> elements = new ArrayList<>();
      ((IAST) value).forEach(x -> elements.add(writeValue(x)));
      return "{" + String.join(", ", elements) + "}";
    }
    return value.isString() ? SystemModel.quote(value.toString()) : write(value);
  }

  /** Write <code>expr</code>, in parentheses if its precedence is below the given one. */
  String write(IExpr expr, int minPrecedence) {
    return convert(expr).in(minPrecedence);
  }

  /**
   * The order of the derivative if <code>expr</code> is <code>x(arg)</code> (order 0) or
   * <code>Derivative(n)[x][arg]</code>, and <code>-1</code> otherwise.
   */
  static int derivativeOrder(IExpr expr) {
    if (!expr.isAST1()) {
      return -1;
    }
    IExpr head = expr.head();
    if (ModelicaNames.isName(head)) {
      return 0;
    }
    if (head.isAST1() && head.head().isAST(S.Derivative, 2)
        && ModelicaNames.isName(head.first())) {
      int n = head.head().first().toIntDefault();
      return n >= 0 ? n : -1;
    }
    return -1;
  }

  /** The variable <code>x</code> of <code>x(arg)</code> or <code>Derivative(n)[x][arg]</code>. */
  static IExpr variableOf(IExpr reference) {
    IExpr head = reference.head();
    return ModelicaNames.isName(head) ? head : head.first();
  }

  private Text convert(IExpr expr) {
    if (expr.equals(timeVariable)) {
      return primary("time");
    }
    if (ModelicaNames.isName(expr)) {
      String name = variables.apply(expr, 0);
      if (name != null) {
        return primary(name);
      }
      throw unsupported(expr);
    }
    int order = derivativeOrder(expr);
    if (order >= 0) {
      String name =
          expr.first().equals(instant) ? variables.apply(variableOf(expr), order) : null;
      if (name != null) {
        return primary(name);
      }
      throw unsupported(expr);
    }
    if (expr.isReal()) {
      return number((IReal) expr);
    }
    if (expr.isTrue()) {
      return primary("true");
    }
    if (expr.isFalse()) {
      return primary("false");
    }
    if (expr.isPi()) {
      return primary("Modelica.Constants.pi");
    }
    if (expr.isInfinity()) {
      return primary("Modelica.Constants.inf");
    }
    if (expr.isNegativeInfinity()) {
      return Text.negate("Modelica.Constants.inf");
    }
    if (expr.isE()) {
      return primary("exp(1)");
    }
    if (expr.isBuiltInSymbol() && expr.isConstantAttribute()) {
      double value = expr.evalfNaN();
      if (Double.isFinite(value)) {
        return number(F.num(value));
      }
    }
    if (expr.isAST() && expr.head().isBuiltInSymbol()) {
      return function((IAST) expr);
    }
    throw unsupported(expr);
  }

  private Text function(IAST ast) {
    if (ast.isPlus() && ast.argSize() > 0) {
      return sum(ast);
    }
    if ((ast.isTimes() && ast.argSize() > 0) || ast.isPower()) {
      return product(ast);
    }
    IExpr head = ast.head();
    if (RELATIONS.containsKey(head) && ast.argSize() >= 2) {
      List<String> parts = new ArrayList<>();
      for (int i = 1; i < ast.argSize(); i++) {
        // the values are all different if each pair of them is
        int last = head.equals(S.Unequal) ? ast.argSize() : i + 1;
        for (int j = i + 1; j <= last; j++) {
          parts.add(relation(ast.get(i), head, ast.get(j)));
        }
      }
      return conjunction(parts);
    }
    if (ast.isAST(S.Inequality) && ast.argSize() >= 3 && ast.argSize() % 2 == 1) {
      List<String> parts = new ArrayList<>();
      for (int i = 1; i < ast.argSize(); i += 2) {
        if (!RELATIONS.containsKey(ast.get(i + 1))) {
          throw unsupported(ast);
        }
        parts.add(relation(ast.get(i), ast.get(i + 1), ast.get(i + 2)));
      }
      return conjunction(parts);
    }
    if (ast.isAST(S.And) && ast.argSize() >= 1) {
      return new Text(join(ast, " and ", NOT), AND);
    }
    if (ast.isAST(S.Or) && ast.argSize() >= 1) {
      return new Text(join(ast, " or ", AND), OR);
    }
    if (ast.isAST(S.Not, 2)) {
      return new Text("not " + write(ast.arg1(), RELATION), NOT);
    }
    if (ast.isAST(S.If, 4)) {
      return new Text("if " + write(ast.arg1(), OR) + " then " + write(ast.arg2(), OR) + " else "
          + write(ast.arg3(), OR), EXPRESSION);
    }
    if (ast.isAST(S.Piecewise) && ast.isPiecewise() != null) {
      return piecewise(ast);
    }
    if ((ast.isAST(S.Max) || ast.isAST(S.Min)) && ast.argSize() >= 1) {
      // max and min of Modelica have two arguments
      String name = ast.isAST(S.Max) ? "max(" : "min(";
      String text = write(ast.last());
      for (int i = ast.argSize() - 1; i >= 1; i--) {
        text = name + write(ast.get(i)) + ", " + text + ")";
      }
      return primary(text);
    }
    if (ast.isAST1()) {
      String name = FUNCTIONS.get(head);
      if (name != null) {
        return primary(name + "(" + write(ast.arg1()) + ")");
      }
      IExpr rewritten = rewrite(ast, ast.arg1());
      if (rewritten.isPresent()) {
        return convert(rewritten);
      }
    }
    if (ast.isAST2()) {
      String x = write(ast.arg1());
      String y = write(ast.arg2());
      if (head.equals(S.ArcTan)) {
        // ArcTan(x, y) is the angle of the point (x, y), whose y coordinate comes first in atan2
        return primary("atan2(" + y + ", " + x + ")");
      }
      if (head.equals(S.Mod)) {
        return primary("mod(" + x + ", " + y + ")");
      }
      if (head.equals(S.Quotient)) {
        return primary("floor(" + write(F.Divide(ast.arg1(), ast.arg2())) + ")");
      }
    }
    throw unsupported(ast);
  }

  /**
   * Express a function of one argument which Modelica doesn't have by functions it has,
   * {@link F#NIL} if there is no such form.
   */
  private static @AllowNIL IExpr rewrite(IAST ast, IExpr x) {
    IExpr head = ast.head();
    if (head.equals(S.Cot)) {
      return F.Power(F.Tan(x), F.CN1);
    }
    if (head.equals(S.Sec)) {
      return F.Power(F.Cos(x), F.CN1);
    }
    if (head.equals(S.Csc)) {
      return F.Power(F.Sin(x), F.CN1);
    }
    if (head.equals(S.Coth)) {
      return F.Power(F.Tanh(x), F.CN1);
    }
    if (head.equals(S.Sech)) {
      return F.Power(F.Cosh(x), F.CN1);
    }
    if (head.equals(S.Csch)) {
      return F.Power(F.Sinh(x), F.CN1);
    }
    if (head.equals(S.ArcTanh)) {
      // Log((1+x)/(1-x))/2
      return F.Times(F.C1D2,
          F.Log(F.Times(F.Plus(F.C1, x), F.Power(F.Plus(F.C1, F.Negate(x)), F.CN1))));
    }
    if (head.equals(S.UnitStep)) {
      return F.If(F.GreaterEqual(x, F.C0), F.C1, F.C0);
    }
    if (head.equals(S.HeavisideTheta)) {
      return F.If(F.Greater(x, F.C0), F.C1, F.C0);
    }
    if (head.equals(S.Boole)) {
      return F.If(x, F.C1, F.C0);
    }
    return F.NIL;
  }

  private Text piecewise(IAST piecewise) {
    IAST cases = (IAST) piecewise.arg1();
    StringBuilder buf = new StringBuilder();
    for (IExpr valueAndCondition : cases) {
      buf.append(buf.length() == 0 ? "if " : " elseif ");
      buf.append(write(valueAndCondition.second(), OR));
      buf.append(" then ");
      buf.append(write(valueAndCondition.first(), OR));
    }
    IExpr otherwise = piecewise.argSize() >= 2 ? piecewise.arg2() : F.C0;
    buf.append(" else ").append(write(otherwise, OR));
    return new Text(buf.toString(), EXPRESSION);
  }

  private String relation(IExpr lhs, IExpr operator, IExpr rhs) {
    return write(lhs, SUM) + " " + RELATIONS.get(operator) + " " + write(rhs, SUM);
  }

  private static Text conjunction(List<String> relations) {
    return new Text(String.join(" and ", relations), relations.size() == 1 ? RELATION : AND);
  }

  private String join(IAST ast, String operator, int minPrecedence) {
    List<String> parts = new ArrayList<>();
    for (IExpr arg : ast) {
      parts.add(write(arg, minPrecedence));
    }
    return String.join(operator, parts);
  }

  private Text sum(IAST plus) {
    if (plus.argSize() == 1) {
      return convert(plus.arg1());
    }
    StringBuilder buf = new StringBuilder();
    for (IExpr term : plus) {
      Text text = convert(term);
      boolean negative = text.negated();
      String unsigned = negative ? text.text().substring(1) : text.in(TERM);
      if (buf.length() == 0) {
        buf.append(negative ? "-" : "");
      } else {
        buf.append(negative ? " - " : " + ");
      }
      buf.append(unsigned);
    }
    return new Text(buf.toString(), SUM);
  }

  /** A <code>Times</code> or <code>Power</code> expression, written as one fraction. */
  private Text product(IAST ast) {
    List<String> numerator = new ArrayList<>();
    List<String> denominator = new ArrayList<>();
    boolean negative = collectFactors(ast, false, numerator, denominator);
    if (!negative && numerator.size() == 1 && denominator.isEmpty() && ast.isPower()) {
      return power(ast.base(), ast.exponent());
    }
    String text = numerator.isEmpty() ? "1" : String.join("*", numerator);
    if (!denominator.isEmpty()) {
      String divisor = String.join("*", denominator);
      text += "/" + (denominator.size() == 1 ? divisor : "(" + divisor + ")");
    }
    return negative ? Text.negate(text) : new Text(text, TERM);
  }

  /**
   * Distribute the factors of <code>expr</code> on the numerator and the denominator.
   *
   * @return <code>true</code> if the product of the collected factors has to be negated
   */
  private boolean collectFactors(IExpr expr, boolean negative, List<String> numerator,
      List<String> denominator) {
    if (expr.isTimes()) {
      for (IExpr factor : (IAST) expr) {
        negative = collectFactors(factor, negative, numerator, denominator);
      }
      return negative;
    }
    if (expr.isReal()) {
      IReal value = (IReal) expr;
      if (value.isNegative()) {
        negative = !negative;
        value = value.negate();
      }
      if (value instanceof IFraction && !value.isInteger()) {
        IFraction fraction = (IFraction) value;
        if (!fraction.numerator().isOne()) {
          numerator.add(number(fraction.numerator()).in(FACTOR));
        }
        denominator.add(number(fraction.denominator()).in(FACTOR));
      } else if (!(value.isInteger() && value.isOne())) {
        numerator.add(number(value).in(FACTOR));
      }
      return negative;
    }
    if (expr.isPower()) {
      IExpr base = expr.base();
      IExpr exponent = expr.exponent();
      if (!base.isE() && exponent.isReal() && exponent.isNegative()) {
        IExpr positive = ((IReal) exponent).negate();
        denominator.add(positive.isOne() ? write(base, FACTOR)
            : power(base, positive).in(FACTOR));
      } else {
        numerator.add(power(base, exponent).in(FACTOR));
      }
      return negative;
    }
    numerator.add(write(expr, FACTOR));
    return negative;
  }

  private Text power(IExpr base, IExpr exponent) {
    if (base.isE()) {
      return primary("exp(" + write(exponent) + ")");
    }
    if (exponent.equals(F.C1D2)) {
      return primary("sqrt(" + write(base) + ")");
    }
    return new Text(write(base, PRIMARY) + "^" + write(exponent, PRIMARY), FACTOR);
  }

  private static Text number(IReal value) {
    if (value.isNegative()) {
      return Text.negate(number(value.negate()).in(TERM));
    }
    if (value instanceof IInteger) {
      IInteger integer = (IInteger) value;
      // an Integer of Modelica has 32 bits, a larger number has to be a Real
      boolean isInt = integer.toIntDefault(-1) >= 0;
      return primary(isInt ? integer.toString() : integer.toBigNumerator() + ".0");
    }
    if (value instanceof IFraction) {
      IFraction fraction = (IFraction) value;
      return new Text(number(fraction.numerator()).in(FACTOR) + "/"
          + number(fraction.denominator()).in(FACTOR), TERM);
    }
    double number = value.doubleValue();
    if (!Double.isFinite(number)) {
      throw unsupported(value);
    }
    return primary(Double.toString(number));
  }

  private static Text primary(String text) {
    return new Text(text, PRIMARY);
  }

  private static ArgumentTypeException unsupported(IExpr expr) {
    return new ArgumentTypeException("no Modelica form of: " + expr);
  }
}
