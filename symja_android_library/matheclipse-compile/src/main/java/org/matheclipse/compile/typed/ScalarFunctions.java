package org.matheclipse.compile.typed;

import static org.matheclipse.compile.typed.TypedCompiler.listOf;
import static org.matheclipse.compile.typed.TypedCompiler.notCompilable;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.hipparchus.complex.Complex;
import org.matheclipse.compile.typed.TypedCompiler.Handler;
import org.matheclipse.core.expression.CMath;
import org.matheclipse.core.expression.DMath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.form.output.JavaComplexFormFactory;
import org.matheclipse.core.form.output.JavaDoubleFormFactory;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.statistics.IDiscreteDistribution;
import org.matheclipse.core.interfaces.statistics.IDistribution;

/**
 * Functions of numbers and truth values. The functions of numbers are applied to the elements of a
 * list.
 */
final class ScalarFunctions {

  private ScalarFunctions() {}

  /** Computes a function of numbers. */
  @FunctionalInterface
  private interface NumberFunction {
    Operand apply(TypedCompiler c, List<Operand> numbers);
  }

  static void register() {
    registerArithmetic();
    registerElementary();
    registerRounding();
    registerIntegerFunctions();
    registerComparison();
    registerLogic();
    registerRandom();
  }

  /** Register a function which is applied to the elements of lists. */
  private static void listable(IBuiltInSymbol symbol, int min, int max, NumberFunction function) {
    TypedCompiler.register(symbol, listable(min, max, function));
  }

  private static Handler listable(int min, int max, NumberFunction function) {
    return (c, ast, discard) -> {
      if (ast.argSize() < min || ast.argSize() > max) {
        throw notCompilable(ast);
      }
      List<Operand> values = c.values(ast);
      values.forEach(c::requireNumeric);
      return c.elementwise(values, numbers -> function.apply(c, numbers));
    };
  }

  /** Replace every <code>$</code> by the source of the value. */
  private static String call(String template, Operand value) {
    return template.replace("$", value.code());
  }

  private static Operand real(TypedCompiler c, Operand number) {
    if (number.element() == ElementType.COMPLEX) {
      throw notCompilable("a real number is needed");
    }
    return c.convert(number, CompiledType.REAL);
  }

  /**
   * The template for one value; the value is stored in a variable if the template repeats it.
   */
  private static String repeated(TypedCompiler c, String template, Operand value) {
    return call(template, c.atom(value));
  }

  /**
   * Register a function of real or complex numbers.
   *
   * @param complexTemplate <code>null</code> if there is no code for complex numbers
   */
  private static void elementary(IBuiltInSymbol symbol, String realTemplate,
      String complexTemplate) {
    listable(symbol, 1, 1, elementary(realTemplate, complexTemplate));
  }

  private static NumberFunction elementary(String realTemplate, String complexTemplate) {
    return (c, x) -> {
      if (x.get(0).element() == ElementType.COMPLEX) {
        if (complexTemplate == null) {
          throw notCompilable(realTemplate);
        }
        return Operand.complex(call(complexTemplate, x.get(0)));
      }
      return Operand.real(call(realTemplate, real(c, x.get(0))));
    };
  }

  // --- arithmetic ---

  private static void registerArithmetic() {
    TypedCompiler.register(S.Plus, (c, ast, discard) -> {
      if (ast.argSize() == 0) {
        throw notCompilable(ast);
      }
      return plus(c, c.values(ast));
    });
    TypedCompiler.register(S.Times, ScalarFunctions::times);
    TypedCompiler.register(S.Power, ScalarFunctions::power);
    TypedCompiler.register(S.Subtract, (c, ast, discard) -> {
      if (ast.argSize() != 2) {
        throw notCompilable(ast);
      }
      return c.compile(F.Plus(ast.arg1(), F.Times(F.CN1, ast.arg2())), false);
    });
    TypedCompiler.register(S.Divide, (c, ast, discard) -> {
      if (ast.argSize() != 2) {
        throw notCompilable(ast);
      }
      return c.compile(F.Times(ast.arg1(), F.Power(ast.arg2(), F.CN1)), false);
    });
    TypedCompiler.register(S.Sqrt, (c, ast, discard) -> {
      if (ast.argSize() != 1) {
        throw notCompilable(ast);
      }
      return c.elementwise(numbers(c, ast), x -> sqrt(c, x.get(0)));
    });
    elementary(S.Exp, "Math.exp($)", "$.exp()");
    listable(S.Minus, 1, 1, (c, x) -> negate(c, x.get(0)));
    registerExtremum(S.Max, "max");
    registerExtremum(S.Min, "min");
    TypedCompiler.register("Internal`Square", listable(1, 1, (c, x) -> square(c, x.get(0))));
    TypedCompiler.register("Internal`ReciprocalSqrt", listable(1, 1,
        elementary("CompiledMath.reciprocalSqrt($)", "$.sqrt().reciprocal()")));
    TypedCompiler.register("Internal`Expm1", listable(1, 1, elementary("Math.expm1($)", null)));
    TypedCompiler.register("Internal`Log1p",
        listable(1, 1, elementary("CompiledMath.log1p($)", null)));
    TypedCompiler.register("Compile`Mod1", listable(1, 1, (c, x) -> x.get(0).type().isInteger()
        ? Operand.integer("0L")
        : Operand.real("CompiledMath.mod(" + real(c, x.get(0)).code() + ", 1.0)")));
  }

  private static List<Operand> numbers(TypedCompiler c, IAST ast) {
    List<Operand> values = c.values(ast);
    values.forEach(c::requireNumeric);
    return values;
  }

  static Operand plus(TypedCompiler c, List<Operand> values) {
    return fold(c, values, "Math.addExact(", " + ", "add");
  }

  static Operand product(TypedCompiler c, List<Operand> values) {
    return fold(c, values, "Math.multiplyExact(", " * ", "multiply");
  }

  /** Combine numbers and lists from left to right. */
  private static Operand fold(TypedCompiler c, List<Operand> values, String exact, String operator,
      String complexMethod) {
    ElementType element = c.widest(values);
    if (values.size() == 1) {
      return values.get(0);
    }
    return c.elementwise(values, numbers -> {
      String code = null;
      for (Operand number : numbers) {
        String next = c.convert(number, element).code();
        if (code == null) {
          code = next;
        } else if (element == ElementType.COMPLEX) {
          code = code + "." + complexMethod + "(" + next + ")";
        } else if (element == ElementType.INTEGER && c.isOverflowChecked()) {
          code = exact + code + ", " + next + ")";
        } else {
          code = "(" + code + operator + next + ")";
        }
      }
      return Operand.of(CompiledType.scalar(element), code);
    });
  }

  private static Operand negate(TypedCompiler c, Operand x) {
    switch (x.element()) {
      case INTEGER:
        return Operand.integer(
            c.isOverflowChecked() ? "Math.negateExact(" + x.code() + ")" : "(-" + x.code() + ")");
      case REAL:
        return Operand.real("(-" + x.code() + ")");
      default:
        return Operand.complex(x.code() + ".negate()");
    }
  }

  private static Operand divide(TypedCompiler c, Operand x, Operand y) {
    if (x.element() == ElementType.COMPLEX || y.element() == ElementType.COMPLEX) {
      return Operand.complex("CompiledMath.divide(" + c.convert(x, CompiledType.COMPLEX).code()
          + ", " + c.convert(y, CompiledType.COMPLEX).code() + ")");
    }
    String divisor = c.convert(y, CompiledType.REAL).code();
    if (divisor.matches("[0-9.]+") && Double.parseDouble(divisor) != 0.0) {
      return Operand.real("(" + c.convert(x, CompiledType.REAL).code() + " / " + divisor + ")");
    }
    return Operand.real(
        "CompiledMath.divide(" + c.convert(x, CompiledType.REAL).code() + ", " + divisor + ")");
  }

  /** The divisor if the expression is <code>Power(divisor, -n)</code>. */
  private static IExpr divisor(IExpr factor) {
    if (factor.isAST(S.Power, 3) && factor.second().isInteger() && factor.second().isNegative()) {
      IExpr exponent = ((INumber) factor.second()).negate();
      return exponent.isOne() ? factor.first() : F.Power(F.N(factor.first()), exponent);
    }
    return null;
  }

  /** An integer as a real number: a quotient is real, and a divisor may be larger than 2^63. */
  private static Operand inexact(TypedCompiler c, Operand x) {
    return x.element() == ElementType.INTEGER ? c.convert(x, ElementType.REAL) : x;
  }

  private static Operand times(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() == 0) {
      throw notCompilable(ast);
    }
    boolean negative = ast.argSize() > 1 && ast.arg1().isInteger()
        && ast.arg1().isMinusOne();
    IASTAppendable factors = F.ListAlloc(ast.argSize());
    boolean[] isDivisor = new boolean[ast.argSize()];
    for (int i = negative ? 2 : 1; i < ast.size(); i++) {
      IExpr divisor = divisor(ast.get(i));
      isDivisor[factors.argSize()] = divisor != null;
      factors.append(divisor == null ? ast.get(i) : divisor);
    }
    List<Operand> numerators = new ArrayList<>();
    List<Operand> denominators = new ArrayList<>();
    List<Operand> values = numbers(c, factors);
    for (int i = 0; i < values.size(); i++) {
      if (isDivisor[i]) {
        denominators.add(inexact(c, values.get(i)));
      } else {
        numerators.add(values.get(i));
      }
    }
    Operand result;
    if (denominators.isEmpty()) {
      result = product(c, numerators);
    } else {
      Operand numerator =
          numerators.isEmpty() ? TypedCompiler.integer(1) : product(c, numerators);
      Operand denominator = product(c, denominators);
      result = c.elementwise(listOf(numerator, denominator),
          x -> divide(c, x.get(0), x.get(1)));
    }
    return negative ? c.elementwise(listOf(result), x -> negate(c, x.get(0))) : result;
  }

  private static Operand square(TypedCompiler c, Operand x) {
    Operand atom = c.atom(x);
    return product(c, listOf(atom, atom));
  }

  private static Operand sqrt(TypedCompiler c, Operand x) {
    return x.element() == ElementType.COMPLEX ? Operand.complex(x.code() + ".sqrt()")
        : Operand.real("CompiledMath.sqrt(" + real(c, x).code() + ")");
  }

  private static Operand power(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() != 2) {
      throw notCompilable(ast);
    }
    IExpr exponent = ast.arg2();
    if (ast.arg1() == S.E) {
      Operand x = c.requireNumeric(c.value(exponent));
      return c.elementwise(listOf(x),
          v -> elementary("Math.exp($)", "$.exp()").apply(c, v));
    }
    if (exponent.isNumber()) {
      Operand base = c.requireNumeric(c.value(ast.arg1()));
      return c.elementwise(listOf(base), v -> power(c, v.get(0), (INumber) exponent));
    }
    return c.elementwise(numbers(c, ast), v -> power(c, v.get(0), v.get(1)));
  }

  private static Operand power(TypedCompiler c, Operand base, INumber exponent) {
    if (exponent.isInteger()) {
      if (exponent.isNegative()) {
        INumber positive = (INumber) exponent.negate();
        return divide(c, TypedCompiler.integer(1),
            positive.isOne() ? base : power(c, inexact(c, base), positive));
      }
      if (exponent.isOne()) {
        return base;
      }
      if (exponent.equals(F.C2)) {
        return square(c, base);
      }
    } else if (exponent.equals(F.C1D2)) {
      return sqrt(c, base);
    } else if (exponent.equals(F.CN1D2)) {
      return elementary("CompiledMath.reciprocalSqrt($)", "$.sqrt().reciprocal()").apply(c,
          listOf(base));
    }
    return power(c, base, c.value(exponent));
  }

  private static Operand power(TypedCompiler c, Operand base, Operand exponent) {
    if (base.type().isInteger() && exponent.type().isInteger()) {
      return Operand.integer((c.isOverflowChecked() ? "CompiledMath.power("
          : "CompiledMath.powerUnchecked(") + base.code() + ", " + exponent.code() + ")");
    }
    if (base.element() == ElementType.COMPLEX || exponent.element() == ElementType.COMPLEX) {
      Operand e = exponent.type().isInteger() ? exponent
          : c.convert(exponent, CompiledType.COMPLEX);
      return Operand.complex("CompiledMath.power(" + c.convert(base, CompiledType.COMPLEX).code()
          + ", " + e.code() + ")");
    }
    return Operand.real("CompiledMath.power(" + c.convert(base, CompiledType.REAL).code() + ", "
        + exponent.code() + ")");
  }

  /** <code>Max</code> and <code>Min</code> of numbers and of all elements of lists. */
  private static void registerExtremum(IBuiltInSymbol symbol, String method) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      if (ast.argSize() == 0) {
        throw notCompilable(ast);
      }
      return extremum(c, c.values(ast), method);
    });
  }

  static Operand extremum(TypedCompiler c, List<Operand> values, String method) {
    ElementType element = c.widest(values);
    if (element == ElementType.COMPLEX) {
      throw notCompilable(method);
    }
    String code = null;
    for (Operand value : values) {
      Operand number = value.rank() == 0 ? value
          : Operand.of(CompiledType.scalar(value.element()),
              "Tensors." + method + "(" + value.code() + ")");
      String next = c.convert(number, element).code();
      code = code == null ? next : "Math." + method + "(" + code + ", " + next + ")";
    }
    return Operand.of(CompiledType.scalar(element), code);
  }

  // --- elementary functions ---

  private static void registerElementary() {
    elementary(S.Sin, "Math.sin($)", "$.sin()");
    elementary(S.Cos, "Math.cos($)", "$.cos()");
    elementary(S.Tan, "Math.tan($)", "$.tan()");
    elementary(S.Cot, "CompiledMath.cot($)", "CMath.cot($)");
    elementary(S.Sec, "CompiledMath.sec($)", "CMath.sec($)");
    elementary(S.Csc, "CompiledMath.csc($)", "CMath.csc($)");
    elementary(S.Sinh, "Math.sinh($)", "$.sinh()");
    elementary(S.Cosh, "Math.cosh($)", "$.cosh()");
    elementary(S.Tanh, "Math.tanh($)", "$.tanh()");
    elementary(S.Coth, "CompiledMath.coth($)", "CMath.coth($)");
    elementary(S.Sech, "CompiledMath.sech($)", "CMath.sech($)");
    elementary(S.Csch, "CompiledMath.csch($)", "CMath.csch($)");
    elementary(S.ArcSin, "CompiledMath.arcSin($)", "$.asin()");
    elementary(S.ArcCos, "CompiledMath.arcCos($)", "$.acos()");
    listable(S.ArcTan, 1, 2, (c, x) -> {
      if (x.size() == 1) {
        return elementary("Math.atan($)", "$.atan()").apply(c, x);
      }
      return Operand.real("CompiledMath.arcTan(" + real(c, x.get(0)).code() + ", "
          + real(c, x.get(1)).code() + ")");
    });
    elementary(S.ArcCot, "CompiledMath.arcCot($)", "CompiledMath.arcCot($)");
    elementary(S.ArcSec, "CompiledMath.arcSec($)", "CMath.asec($)");
    elementary(S.ArcCsc, "CompiledMath.arcCsc($)", "CMath.acsc($)");
    elementary(S.ArcSinh, "FastMath.asinh($)", "CMath.asinh($)");
    elementary(S.ArcCosh, "CompiledMath.arcCosh($)", "CMath.acosh($)");
    elementary(S.ArcTanh, "CompiledMath.arcTanh($)", "CMath.atanh($)");
    elementary(S.ArcCoth, "CompiledMath.arcCoth($)", "CMath.acoth($)");
    elementary(S.ArcSech, "CompiledMath.arcSech($)", "CMath.asech($)");
    elementary(S.ArcCsch, "CompiledMath.arcCsch($)", "CMath.acsch($)");
    listable(S.Log, 1, 2, (c, x) -> {
      Operand log =
          elementary("CompiledMath.log($)", "CompiledMath.log($)").apply(c, x.subList(x.size() - 1,
              x.size()));
      if (x.size() == 1) {
        return log;
      }
      return divide(c, log, elementary("CompiledMath.log($)", "CompiledMath.log($)").apply(c,
          x.subList(0, 1)));
    });
    elementary(S.Log2, "CompiledMath.log2($)", null);
    elementary(S.Log10, "CompiledMath.log10($)", null);
    elementary(S.Sinc, "CompiledMath.sinc($)", "CompiledMath.sinc($)");
    elementary(S.Haversine, "CompiledMath.haversine($)", null);
    elementary(S.InverseHaversine, "CompiledMath.inverseHaversine($)", null);
    elementary(S.Gudermannian, "CompiledMath.gudermannian($)", null);
    elementary(S.InverseGudermannian, "CompiledMath.inverseGudermannian($)", null);
    elementary(S.LogisticSigmoid, "CompiledMath.logisticSigmoid($)", "CMath.logisticSigmoid($)");
    elementary(S.CubeRoot, "Math.cbrt($)", null);
    listable(S.SquareWave, 1, 1,
        (c, x) -> Operand.integer(call("CompiledMath.squareWave($)", real(c, x.get(0)))));

    listable(S.Abs, 1, 1, (c, x) -> abs(c, x.get(0)));
    listable(S.RealAbs, 1, 1, (c, x) -> x.get(0).type().isInteger()
        ? Operand.integer(call("Math.absExact($)", x.get(0)))
        : Operand.real(call("Math.abs($)", real(c, x.get(0)))));
    listable(S.Re, 1, 1, (c, x) -> x.get(0).element() == ElementType.COMPLEX
        ? Operand.real(call("$.getReal()", x.get(0)))
        : x.get(0));
    listable(S.Im, 1, 1, (c, x) -> x.get(0).element() == ElementType.COMPLEX
        ? Operand.real(call("$.getImaginary()", x.get(0)))
        : Operand.integer(x.get(0).type().isInteger() ? "0L"
            : call("CompiledMath.imaginaryPart($)", x.get(0))));
    listable(S.Arg, 1, 1, (c, x) -> x.get(0).element() == ElementType.COMPLEX
        ? Operand.real(call("$.getArgument()", x.get(0)))
        : Operand.real("(" + finite(x.get(0)) + " < 0 ? Math.PI : 0.0)"));
    listable(S.Conjugate, 1, 1, (c, x) -> x.get(0).element() == ElementType.COMPLEX
        ? Operand.complex(call("$.conjugate()", x.get(0)))
        : x.get(0));
    listable(S.ReIm, 1, 1, (c, x) -> {
      throw notCompilable(S.ReIm);
    });

    // N(x) and N(x, MachinePrecision)
    TypedCompiler.register(S.N, (c, ast, discard) -> {
      if (ast.argSize() == 0 || ast.argSize() > 2
          || (ast.argSize() == 2 && ast.arg2() != S.MachinePrecision)) {
        throw notCompilable(ast);
      }
      Operand x = c.requireNumeric(c.value(ast.arg1()));
      return x.element() == ElementType.INTEGER ? c.convert(x, ElementType.REAL) : x;
    });
    TypedCompiler.register(S.Identity, (c, ast, discard) -> {
      if (ast.argSize() != 1) {
        throw notCompilable(ast);
      }
      return c.compile(ast.arg1(), discard);
    });
  }

  static Operand abs(TypedCompiler c, Operand x) {
    switch (x.element()) {
      case INTEGER:
        return Operand
            .integer(call(c.isOverflowChecked() ? "Math.absExact($)" : "Math.abs($)", x));
      case REAL:
        return Operand.real(call("Math.abs($)", x));
      default:
        return Operand.real(call("$.norm()", x));
    }
  }

  // --- rounding, sign and step functions ---

  private static void registerRounding() {
    registerRounding(S.Floor, "floor", 2);
    registerRounding(S.Ceiling, "ceiling", 2);
    registerRounding(S.Round, "round", 2);
    registerRounding(S.IntegerPart, "integerPart", 1);
    listable(S.FractionalPart, 1, 1, (c, x) -> x.get(0).type().isInteger() ? Operand.integer("0L")
        : Operand.real(call("CompiledMath.fractionalPart($)", real(c, x.get(0)))));
    listable(S.Mod, 2, 3, (c, x) -> {
      List<String> codes = new ArrayList<>();
      boolean integer = c.widest(x) == ElementType.INTEGER;
      for (Operand number : x) {
        codes.add(integer ? number.code() : real(c, number).code());
      }
      String arguments = "(" + String.join(", ", codes) + ")";
      if (integer) {
        return Operand.integer((x.size() == 2 ? "Math.floorMod" : "CompiledMath.mod") + arguments);
      }
      return Operand.real("CompiledMath.mod" + arguments);
    });
    listable(S.Quotient, 2, 3, (c, x) -> {
      Operand dividend = x.size() == 2 ? x.get(0) : plus(c, listOf(x.get(0), negate(c, x.get(2))));
      if (dividend.type().isInteger() && x.get(1).type().isInteger()) {
        return Operand.integer("Math.floorDiv(" + dividend.code() + ", " + x.get(1).code() + ")");
      }
      return Operand.integer("CompiledMath.quotient(" + real(c, dividend).code() + ", "
          + real(c, x.get(1)).code() + ")");
    });

    listable(S.Sign, 1, 1, (c, x) -> {
      switch (x.get(0).element()) {
        case INTEGER:
          return Operand.integer(call("((long) Long.signum($))", x.get(0)));
        case REAL:
          return Operand.integer(call("CompiledMath.sign($)", x.get(0)));
        default:
          return Operand.complex(call("CompiledMath.sign($)", x.get(0)));
      }
    });
    listable(S.RealSign, 1, 1, (c, x) -> Operand.integer(x.get(0).type().isInteger()
        ? call("((long) Long.signum($))", x.get(0))
        : call("CompiledMath.sign($)", real(c, x.get(0)))));
    listable(S.UnitStep, 1, Integer.MAX_VALUE, (c, x) -> {
      List<String> conditions = new ArrayList<>();
      for (Operand number : x) {
        requireOrdered(number);
        conditions.add(finite(number) + " >= 0");
      }
      return Operand.integer("(" + String.join(" && ", conditions) + " ? 1L : 0L)");
    });
    listable(S.Ramp, 1, 1, (c, x) -> {
      requireOrdered(x.get(0));
      String zero = x.get(0).element().zero;
      return Operand.of(x.get(0).type(), "Math.max(" + zero + ", " + x.get(0).code() + ")");
    });
    listable(S.Unitize, 1, 1, (c, x) -> Operand.integer(x.get(0).element() == ElementType.COMPLEX
        ? call("(CompiledMath.finite($).isZero() ? 0L : 1L)", x.get(0))
        : "(" + finite(x.get(0)) + " == 0 ? 0L : 1L)"));
    listable(S.Chop, 1, 2, (c, x) -> {
      if (x.get(0).type().isInteger()) {
        return x.get(0);
      }
      String delta = x.size() == 1 ? "1.0E-10" : real(c, x.get(1)).code();
      return Operand.of(x.get(0).type(),
          "CompiledMath.chop(" + x.get(0).code() + ", " + delta + ")");
    });
    TypedCompiler.register(S.Clip, (c, ast, discard) -> {
      if (ast.argSize() < 1 || ast.argSize() > 2 || (ast.argSize() == 2 && !ast.arg2().isList2())) {
        throw notCompilable(ast);
      }
      IAST limits = ast.argSize() == 1 ? F.list(F.CN1, F.C1) : (IAST) ast.arg2();
      List<Operand> values = numbers(c, F.list(ast.arg1(), limits.arg1(), limits.arg2()));
      return c.elementwise(values, x -> {
        ElementType element = c.widest(x);
        if (element == ElementType.COMPLEX) {
          throw notCompilable(ast);
        }
        return Operand.of(CompiledType.scalar(element),
            "CompiledMath.clip(" + c.convert(x.get(0), element).code() + ", "
                + c.convert(x.get(1), element).code() + ", " + c.convert(x.get(2), element).code()
                + ")");
      });
    });
  }

  private static void requireOrdered(Operand number) {
    if (number.element() == ElementType.COMPLEX) {
      throw notCompilable("a real number is needed");
    }
  }

  private static void registerRounding(IBuiltInSymbol symbol, String method, int maxArguments) {
    listable(symbol, 1, maxArguments, (c, x) -> {
      if (x.size() == 1) {
        return x.get(0).type().isInteger() ? x.get(0)
            : Operand.integer("CompiledMath." + method + "(" + real(c, x.get(0)).code() + ")");
      }
      if (c.widest(x) == ElementType.INTEGER) {
        return Operand.integer("CompiledMath." + method + "(" + x.get(0).code() + ", "
            + x.get(1).code() + ")");
      }
      return Operand.real("CompiledMath." + method + "(" + real(c, x.get(0)).code() + ", "
          + real(c, x.get(1)).code() + ")");
    });
  }

  // --- integers ---

  private static Operand integers(String template, List<Operand> x) {
    for (Operand number : x) {
      if (!number.type().isInteger()) {
        throw notCompilable(template);
      }
    }
    String code = template;
    for (int i = 0; i < x.size(); i++) {
      code = code.replace("$" + (i + 1), x.get(i).code());
    }
    return Operand.integer(code);
  }

  private static void registerBitFunction(IBuiltInSymbol symbol, String operator) {
    listable(symbol, 1, Integer.MAX_VALUE, (c, x) -> {
      List<String> codes = new ArrayList<>();
      for (Operand number : x) {
        codes.add(integers("$1", listOf(number)).code());
      }
      return Operand.integer("(" + String.join(operator, codes) + ")");
    });
  }

  private static void registerIntegerFunctions() {
    registerBitFunction(S.BitAnd, " & ");
    registerBitFunction(S.BitOr, " | ");
    registerBitFunction(S.BitXor, " ^ ");
    listable(S.BitNot, 1, 1, (c, x) -> integers("(~$1)", x));
    listable(S.BitShiftLeft, 1, 2, (c, x) -> integers(
        x.size() == 1 ? "CompiledMath.shiftLeft($1, 1L)" : "CompiledMath.shiftLeft($1, $2)", x));
    listable(S.BitShiftRight, 1, 2, (c, x) -> integers(
        x.size() == 1 ? "CompiledMath.shiftRight($1, 1L)" : "CompiledMath.shiftRight($1, $2)", x));
    listable(S.Fibonacci, 1, 2, (c, x) -> {
      if (x.size() == 2) {
        return special(c, S.Fibonacci, x);
      }
      return integers("CompiledMath.fibonacci($1)", x);
    });
    listable(S.LucasL, 1, 1, (c, x) -> integers("CompiledMath.lucasL($1)", x));
    listable(S.KroneckerDelta, 1, Integer.MAX_VALUE, (c, x) -> {
      if (c.widest(x) != ElementType.INTEGER) {
        throw notCompilable(S.KroneckerDelta);
      }
      List<String> codes = new ArrayList<>();
      Operand first = x.size() == 1 ? TypedCompiler.integer(0) : c.atom(x.get(0));
      for (Operand number : x.size() == 1 ? x : x.subList(1, x.size())) {
        codes.add(first.code() + " == " + number.code());
      }
      return Operand.integer("(" + String.join(" && ", codes) + " ? 1L : 0L)");
    });
    // the evaluator computes these; the type of the value is known
    for (IBuiltInSymbol symbol : new IBuiltInSymbol[] {S.GCD, S.LCM, S.Binomial, S.Factorial,
        S.Factorial2, S.Multinomial, S.Prime, S.PrimePi, S.EulerPhi, S.MoebiusMu, S.PowerMod,
        S.NextPrime, S.JacobiSymbol, S.BitLength, S.IntegerLength, S.PartitionsP, S.StirlingS1,
        S.StirlingS2}) {
      registerExternal(symbol, ElementType.INTEGER);
    }
    for (IBuiltInSymbol symbol : new IBuiltInSymbol[] {S.PrimeQ, S.CoprimeQ, S.SquareFreeQ,
        S.Divisible}) {
      registerExternal(symbol, ElementType.BOOLEAN);
    }
  }

  /** Register a function of integers which the evaluator computes. */
  private static void registerExternal(IBuiltInSymbol symbol, ElementType element) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      List<Operand> values = numbers(c, ast);
      if (values.isEmpty()) {
        throw notCompilable(ast);
      }
      if (c.widest(values) != ElementType.INTEGER) {
        Handler handler = numericFunction(symbol);
        if (handler == null) {
          throw notCompilable(ast);
        }
        return c.elementwise(values, x -> special(c, symbol, x));
      }
      int rank = 0;
      for (Operand value : values) {
        rank = Math.max(rank, value.rank());
      }
      if (rank > 0 && element == ElementType.BOOLEAN) {
        throw notCompilable(ast);
      }
      return c.external(symbol, values, CompiledType.tensor(element, rank));
    });
  }

  // --- special functions ---

  /** The names of the methods, followed by the number of their arguments. */
  private static final Set<String> REAL_METHODS = methods(DMath.class, double.class);
  private static final Set<String> COMPLEX_METHODS = methods(CMath.class, Complex.class);

  private static Set<String> methods(Class<?> declaring, Class<?> type) {
    Set<String> result = new HashSet<>();
    for (Method method : declaring.getMethods()) {
      if (Modifier.isStatic(method.getModifiers()) && method.getReturnType() == type
          && Arrays.stream(method.getParameterTypes()).allMatch(x -> x == type)) {
        result.add(declaring.getSimpleName() + "." + method.getName() + "/"
            + method.getParameterCount());
      }
    }
    return result;
  }

  private static Operand special(TypedCompiler c, IBuiltInSymbol symbol, List<Operand> x) {
    boolean complex = c.widest(x) == ElementType.COMPLEX;
    String method = complex ? JavaComplexFormFactory.get().functionHead(symbol)
        : JavaDoubleFormFactory.get().functionHead(symbol);
    if (method == null
        || !(complex ? COMPLEX_METHODS : REAL_METHODS).contains(method + "/" + x.size())) {
      throw notCompilable(symbol);
    }
    CompiledType type = complex ? CompiledType.COMPLEX : CompiledType.REAL;
    List<String> codes = new ArrayList<>();
    for (Operand number : x) {
      codes.add(c.convert(number, type).code());
    }
    return Operand.of(type, "CompiledMath.finite(" + method + "(" + String.join(", ", codes) + "))");
  }

  /** The handler of a function with a Java method for machine numbers, or <code>null</code>. */
  static Handler numericFunction(IBuiltInSymbol symbol) {
    String method = JavaDoubleFormFactory.get().functionHead(symbol);
    if (method == null || !method.startsWith("DMath.")) {
      return null;
    }
    return listable(1, 9, (c, x) -> special(c, symbol, x));
  }

  // --- comparison ---

  /** The source of a real number which is tested for an overflow before it is compared. */
  private static String finite(String code) {
    return "CompiledMath.finite(" + code + ")";
  }

  private static String finite(Operand number) {
    return number.type().isInteger() ? number.code() : finite(number.code());
  }

  /** The value of a comparison of two numbers or lists. */
  private static String compare(TypedCompiler c, IExpr operator, Operand x, Operand y) {
    boolean tolerant = c.isCompareWithTolerance();
    if (operator == S.Equal || operator == S.Unequal) {
      String equal = equal(c, x, y, tolerant);
      return operator == S.Equal ? equal : "!" + equal;
    }
    if (x.rank() > 0 || y.rank() > 0) {
      throw notCompilable(operator);
    }
    ElementType element = c.widest(listOf(x, y));
    if (element == ElementType.COMPLEX) {
      throw notCompilable(operator);
    }
    String a = c.convert(x, element).code();
    String b = c.convert(y, element).code();
    if (operator == S.Greater || operator == S.GreaterEqual) {
      String swap = a;
      a = b;
      b = swap;
    }
    boolean strict = operator == S.Less || operator == S.Greater;
    if (!strict && operator != S.LessEqual && operator != S.GreaterEqual) {
      throw notCompilable(operator);
    }
    if (element == ElementType.INTEGER) {
      return "(" + a + (strict ? " < " : " <= ") + b + ")";
    }
    if (!tolerant) {
      return "(" + finite(a) + (strict ? " < " : " <= ") + finite(b) + ")";
    }
    return "CompiledMath." + (strict ? "less" : "lessEqual") + "(" + a + ", " + b + ")";
  }

  private static String equal(TypedCompiler c, Operand x, Operand y, boolean tolerant) {
    if (x.type().isBoolean() && y.type().isBoolean()) {
      return "(" + x.code() + " == " + y.code() + ")";
    }
    ElementType element = c.widest(listOf(x, y));
    if (x.rank() != y.rank()) {
      throw notCompilable(S.Equal);
    }
    String a = c.convert(x, element).code();
    String b = c.convert(y, element).code();
    if (element == ElementType.INTEGER) {
      return x.rank() == 0 ? "(" + a + " == " + b + ")" : "Tensors.same(" + a + ", " + b + ")";
    }
    if (x.rank() == 0 && element == ElementType.REAL && !tolerant) {
      return "(" + finite(a) + " == " + finite(b) + ")";
    }
    return (x.rank() == 0 ? "CompiledMath" : "Tensors") + ".equal(" + a + ", " + b + ")";
  }

  /**
   * Whether two values are the same.
   *
   * @param mixed whether an integer can be the same as a real number
   */
  static Operand same(TypedCompiler c, Operand x, Operand y, boolean mixed) {
    if (x.type().isBoolean() || y.type().isBoolean()) {
      return Operand.bool(
          x.type().equals(y.type()) ? "(" + x.code() + " == " + y.code() + ")" : "false");
    }
    ElementType element = c.widest(listOf(x, y));
    if (x.rank() != y.rank() || (!mixed && x.element() != y.element())) {
      return Operand.bool("false");
    }
    String arguments =
        "(" + c.convert(x, element).code() + ", " + c.convert(y, element).code() + ")";
    if (x.rank() > 0) {
      return Operand.bool("Tensors.same" + arguments);
    }
    return Operand.bool(element == ElementType.INTEGER ? "(" + x.code() + " == " + y.code() + ")"
        : "CompiledMath.same" + arguments);
  }

  private static Operand all(List<String> conditions) {
    return Operand.bool(conditions.isEmpty() ? "true"
        : conditions.size() == 1 && conditions.get(0).startsWith("(") ? conditions.get(0)
            : "(" + String.join(" && ", conditions) + ")");
  }

  private static List<Operand> atoms(TypedCompiler c, List<Operand> values) {
    if (values.size() <= 2) {
      return values;
    }
    List<Operand> result = new ArrayList<>();
    for (Operand value : values) {
      result.add(c.atom(value));
    }
    return result;
  }

  private static void registerComparison() {
    for (IBuiltInSymbol symbol : new IBuiltInSymbol[] {S.Equal, S.Less, S.LessEqual, S.Greater,
        S.GreaterEqual}) {
      TypedCompiler.register(symbol, (c, ast, discard) -> {
        List<Operand> x = atoms(c, c.values(ast));
        List<String> conditions = new ArrayList<>();
        for (int i = 1; i < x.size(); i++) {
          conditions.add(compare(c, symbol, x.get(i - 1), x.get(i)));
        }
        return all(conditions);
      });
    }
    for (IBuiltInSymbol symbol : new IBuiltInSymbol[] {S.Unequal, S.SameQ, S.UnsameQ}) {
      TypedCompiler.register(symbol, (c, ast, discard) -> {
        List<Operand> x = atoms(c, c.values(ast));
        List<String> conditions = new ArrayList<>();
        for (int i = 0; i < x.size(); i++) {
          for (int j = i + 1; j < (symbol == S.SameQ ? Math.min(i + 2, x.size()) : x.size()); j++) {
            conditions.add(symbol == S.Unequal ? compare(c, symbol, x.get(i), x.get(j))
                : (symbol == S.UnsameQ ? "!" : "") + same(c, x.get(i), x.get(j), false).code());
          }
        }
        return all(conditions);
      });
    }
    // Inequality(a, Less, b, LessEqual, c)
    TypedCompiler.register(S.Inequality, (c, ast, discard) -> {
      if ((ast.argSize() & 1) == 0) {
        throw notCompilable(ast);
      }
      IASTAppendable operands = F.ListAlloc(ast.size() / 2);
      for (int i = 1; i < ast.size(); i += 2) {
        operands.append(ast.get(i));
      }
      List<Operand> x = atoms(c, c.values(operands));
      List<String> conditions = new ArrayList<>();
      for (int i = 1; i < x.size(); i++) {
        conditions.add(compare(c, ast.get(2 * i), x.get(i - 1), x.get(i)));
      }
      return all(conditions);
    });
    registerSignTest(S.Positive, "($ > 0)");
    registerSignTest(S.Negative, "($ < 0)");
    registerSignTest(S.NonNegative, "($ >= 0)");
    registerSignTest(S.NonPositive, "($ <= 0)");
    registerTypeTest(S.IntegerQ, x -> x.type().isInteger());
    registerTypeTest(S.NumberQ, x -> x.type().isNumber());
    registerTypeTest(S.NumericQ, x -> x.type().isNumber());
    registerTypeTest(S.ListQ, x -> x.rank() > 0);
    registerTypeTest(S.VectorQ, x -> x.rank() == 1);
    registerTypeTest(S.MatrixQ, x -> x.rank() == 2);
    registerTypeTest(S.ArrayQ, x -> x.rank() > 0);
    TypedCompiler.register(S.EvenQ, (c, ast, discard) -> parity(c, ast, "($ % 2 == 0)"));
    TypedCompiler.register(S.OddQ, (c, ast, discard) -> parity(c, ast, "($ % 2 != 0)"));
  }

  private static Operand parity(TypedCompiler c, IAST ast, String template) {
    if (ast.argSize() != 1) {
      throw notCompilable(ast);
    }
    Operand x = c.number(ast.arg1());
    return Operand.bool(x.type().isInteger() ? call(template, x) : "false");
  }

  private static void registerSignTest(IBuiltInSymbol symbol, String template) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      if (ast.argSize() != 1) {
        throw notCompilable(ast);
      }
      Operand x = c.number(ast.arg1());
      requireOrdered(x);
      return Operand.bool(template.replace("$", finite(x)));
    });
  }

  /** Register a function whose value the type of its argument decides. */
  private static void registerTypeTest(IBuiltInSymbol symbol, Function<Operand, Boolean> test) {
    TypedCompiler.register(symbol, (c, ast, discard) -> {
      if (ast.argSize() != 1 && !(ast.argSize() == 2 && symbol != S.IntegerQ
          && (ast.arg2() == S.NumberQ || ast.arg2() == S.NumericQ))) {
        throw notCompilable(ast);
      }
      Operand x = c.value(ast.arg1());
      if (x.type().kind() == CompiledType.Kind.BAG) {
        throw notCompilable(ast);
      }
      return Operand.bool(test.apply(x).toString());
    });
  }

  // --- logic ---

  private static void registerLogic() {
    TypedCompiler.register(S.True, (c, ast, discard) -> {
      throw notCompilable(ast);
    });
    TypedCompiler.register(S.And, (c, ast, discard) -> junction(c, ast, true));
    TypedCompiler.register(S.Or, (c, ast, discard) -> junction(c, ast, false));
    TypedCompiler.register(S.Nand,
        (c, ast, discard) -> Patterns.not(junction(c, ast, true)));
    TypedCompiler.register(S.Nor, (c, ast, discard) -> Patterns.not(junction(c, ast, false)));
    TypedCompiler.register(S.Not, (c, ast, discard) -> {
      if (ast.argSize() != 1) {
        throw notCompilable(ast);
      }
      return Patterns.not(c.bool(ast.arg1()));
    });
    TypedCompiler.register(S.Implies, (c, ast, discard) -> {
      if (ast.argSize() != 2) {
        throw notCompilable(ast);
      }
      return junction(c, F.Or(F.Not(ast.arg1()), ast.arg2()), false);
    });
    TypedCompiler.register(S.Xor, (c, ast, discard) -> {
      List<String> codes = new ArrayList<>();
      for (Operand value : c.values(ast)) {
        if (!value.type().isBoolean()) {
          throw notCompilable(ast);
        }
        codes.add(value.code());
      }
      return Operand.bool(codes.isEmpty() ? "false" : "(" + String.join(" ^ ", codes) + ")");
    });
    TypedCompiler.register(S.TrueQ, (c, ast, discard) -> {
      if (ast.argSize() != 1) {
        throw notCompilable(ast);
      }
      Operand x = c.value(ast.arg1());
      return x.type().isBoolean() ? x : Operand.bool("false");
    });
    TypedCompiler.register(S.Boole, (c, ast, discard) -> {
      if (ast.argSize() != 1) {
        throw notCompilable(ast);
      }
      return Operand.integer("(" + c.bool(ast.arg1()).code() + " ? 1L : 0L)");
    });
  }

  /** <code>And</code> or <code>Or</code>; an operand is evaluated only if the result needs it. */
  private static Operand junction(TypedCompiler c, IAST ast, boolean and) {
    if (ast.argSize() == 0) {
      return Operand.bool(Boolean.toString(and));
    }
    Operand result = c.bool(ast.arg1());
    for (int i = 2; i < ast.size(); i++) {
      IExpr next = ast.get(i);
      Operand decided = Operand.bool(Boolean.toString(!and));
      result = c.conditional(result, () -> and ? c.bool(next) : decided,
          () -> and ? decided : c.bool(next), false);
    }
    return result;
  }

  // --- random numbers ---

  private static void registerRandom() {
    TypedCompiler.register(S.RandomReal, (c, ast, discard) -> random(c, ast, ElementType.REAL));
    TypedCompiler.register(S.RandomInteger,
        (c, ast, discard) -> random(c, ast, ElementType.INTEGER));
    TypedCompiler.register(S.RandomComplex, (c, ast, discard) -> {
      List<Operand> values = c.values(ast);
      int rank = values.size() < 2 ? 0 : arrayRank(ast, values.get(1));
      return c.external(S.RandomComplex, values, CompiledType.tensor(ElementType.COMPLEX, rank));
    });
    TypedCompiler.register(S.RandomChoice, (c, ast, discard) -> randomItems(c, ast, true));
    TypedCompiler.register(S.RandomSample, (c, ast, discard) -> randomItems(c, ast, false));
    TypedCompiler.register(S.RandomVariate, ScalarFunctions::randomVariate);
    TypedCompiler.register(S.SeedRandom, (c, ast, discard) -> {
      if (ast.argSize() == 1) {
        Operand seed = c.integer(ast.arg1());
        c.emit("F.eval(F.function(S.SeedRandom, " + TypedCompiler.toExpression(seed) + "));");
      } else if (ast.argSize() == 0) {
        c.emit("F.eval(F.function(S.SeedRandom));");
      } else {
        throw notCompilable(ast);
      }
      return Operand.VOID;
    });
    // Random(), Random(type) and Random(type, range)
    TypedCompiler.register(S.Random, (c, ast, discard) -> {
      if (ast.argSize() == 0) {
        return random(c, F.RandomReal(), ElementType.REAL);
      }
      IBuiltInSymbol head = ast.arg1() == S.Integer ? S.RandomInteger
          : ast.arg1() == S.Real ? S.RandomReal : null;
      if (head == null || ast.argSize() > 2) {
        throw notCompilable(ast);
      }
      return c.compile(ast.argSize() == 1 ? F.headAST0(head) : F.unaryAST1(head, ast.arg2()),
          false);
    });
  }

  /** The rank of an array of random numbers, whose dimensions are a number or a list. */
  private static int arrayRank(IAST ast, Operand dimensions) {
    if (dimensions.type().isInteger()) {
      return 1;
    }
    IExpr list = ast.arg2();
    if (list.isList() && dimensions.type().equals(CompiledType.tensor(ElementType.INTEGER, 1))) {
      return list.argSize();
    }
    throw notCompilable(ast);
  }

  private static Operand random(TypedCompiler c, IAST ast, ElementType element) {
    if (ast.argSize() > 2) {
      throw notCompilable(ast);
    }
    Operand min = TypedCompiler.integer(0);
    Operand max = TypedCompiler.integer(1);
    if (ast.argSize() >= 1) {
      IExpr range = ast.arg1();
      if (range.isList2()) {
        min = c.number(range.first());
        max = c.number(range.second());
      } else {
        max = c.number(range);
      }
    }
    CompiledType type = CompiledType.scalar(element);
    String arguments = c.convert(min, type).code() + ", " + c.convert(max, type).code() + ", ";
    String method = element == ElementType.REAL ? "randomReal(" : "randomInteger(";
    if (ast.argSize() < 2) {
      return c.temporary(Operand.of(type, "CompiledMath." + method + arguments + "engine)"));
    }
    List<String> dims = ListFunctions.dimensions(c, ast.arg2());
    return c.temporary(Operand.of(type.withRank(dims.size()), "Tensors." + method + arguments
        + "Tensors.dims(" + String.join(", ", dims) + "), engine)"));
  }

  private static Operand randomItems(TypedCompiler c, IAST ast, boolean choice) {
    if (ast.argSize() < 1 || ast.argSize() > 2 || ast.arg1().isRuleAST()) {
      throw notCompilable(ast);
    }
    List<Operand> values = c.values(ast);
    CompiledType list = values.get(0).type();
    if (!list.isTensor()) {
      throw notCompilable(ast);
    }
    int rank = list.rank();
    if (values.size() == 1) {
      rank = choice ? rank - 1 : rank;
    } else if (choice) {
      rank += arrayRank(ast, values.get(1)) - 1;
    } else if (!values.get(1).type().isInteger()) {
      throw notCompilable(ast);
    }
    return c.external((IBuiltInSymbol) ast.head(), values, list.withRank(rank));
  }

  private static Operand randomVariate(TypedCompiler c, IAST ast, boolean discard) {
    if (ast.argSize() < 1 || ast.argSize() > 2 || !ast.arg1().isAST()
        || !ast.arg1().head().isBuiltInSymbol()) {
      throw notCompilable(ast);
    }
    IEvaluator distribution = ((IBuiltInSymbol) ast.arg1().head()).getEvaluator();
    if (!(distribution instanceof IDistribution)) {
      throw notCompilable(ast);
    }
    List<Operand> values = c.values((IAST) ast.arg1());
    for (Operand value : values) {
      if (!value.type().isNumber()) {
        // the value may be a vector
        throw notCompilable(ast);
      }
    }
    int rank = ast.argSize() == 1 ? 0 : arrayRank(ast, c.value(ast.arg2()));
    ElementType element = distribution instanceof IDiscreteDistribution ? ElementType.INTEGER
        : ElementType.REAL;
    return c.external(ast, CompiledType.tensor(element, rank));
  }
}
