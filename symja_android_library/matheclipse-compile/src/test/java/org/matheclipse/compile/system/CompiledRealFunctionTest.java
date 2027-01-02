package org.matheclipse.compile.system;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.BinaryNumerical;
import org.matheclipse.core.generic.CompiledRealFunction;
import org.matheclipse.core.generic.MultiVariateNumerical;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/** The compiled fast path of the numerical algorithms in <code>matheclipse-core</code>. */
public class CompiledRealFunctionTest extends AbstractTestCase {

  private final ISymbol x = F.Dummy("x");
  private final ISymbol y = F.Dummy("y");

  private boolean savedFlag;

  @BeforeEach
  public void switchOn() {
    savedFlag = Config.COMPILE_NUMERIC_FUNCTIONS;
    Config.COMPILE_NUMERIC_FUNCTIONS = true;
  }

  @AfterEach
  public void restore() {
    Config.COMPILE_NUMERIC_FUNCTIONS = savedFlag;
  }

  private CompiledRealFunction compiled(int warmUp, IExpr... functions) {
    return new CompiledRealFunction(F.ast(functions, S.List), F.list(x, y), warmUp,
        EvalEngine.get());
  }

  @Test
  public void testSeveralFunctionsOfSeveralVariables() {
    CompiledRealFunction function =
        compiled(0, F.Times(x, F.Sin(y)), F.Sin(y), F.Times(x, F.Cos(y)), F.C2);
    double[] result = new double[4];
    for (double b = -2.0; b < 2.0; b += 0.25) {
      assertTrue(function.values(new double[] {1.5, b}, result));
      assertArrayEquals(
          new double[] {1.5 * Math.sin(b), Math.sin(b), 1.5 * Math.cos(b), 2.0}, result, 1E-14);
    }
  }

  @Test
  public void testFirstSamplesAreInterpreted() {
    CompiledRealFunction function = compiled(3, F.Plus(x, y));
    double[] result = new double[1];
    for (int i = 0; i < 3; i++) {
      assertFalse(function.values(new double[] {1.0, i}, result));
    }
    assertTrue(function.values(new double[] {1.0, 4.0}, result));
    assertEquals(5.0, result[0]);
  }

  @Test
  public void testSwitchedOff() {
    Config.COMPILE_NUMERIC_FUNCTIONS = false;
    assertFalse(compiled(0, F.Plus(x, y)).values(new double[] {1.0, 2.0}, new double[1]));
  }

  /** A function with an unknown head isn't compiled. */
  @Test
  public void testNotNumeric() {
    IAST unknown = F.unaryAST1(F.Dummy("f"), x);
    assertFalse(compiled(0, unknown).values(new double[] {1.0, 2.0}, new double[1]));
  }

  /** A point without a finite real value is left to the caller. */
  @Test
  public void testNoRealValue() {
    CompiledRealFunction function = compiled(0, F.Log(x), y);
    double[] result = new double[2];
    assertTrue(function.values(new double[] {1.0, 2.0}, result));
    assertFalse(function.values(new double[] {-1.0, 2.0}, result));
    assertFalse(function.values(new double[] {0.0, 2.0}, result));
    assertTrue(function.values(new double[] {1.0, 3.0}, result));
    assertArrayEquals(new double[] {0.0, 3.0}, result);
  }

  @Test
  public void testManyPointsWithoutARealValue() {
    CompiledRealFunction function = compiled(0, F.Sqrt(x));
    double[] result = new double[1];
    assertTrue(function.values(new double[] {4.0, 0.0}, result));
    for (int i = 1; i <= 100; i++) {
      assertFalse(function.values(new double[] {-i, 0.0}, result));
    }
    assertFalse(function.values(new double[] {4.0, 0.0}, result));
  }

  /** A native image can't load the generated class. */
  @Test
  public void testNativeImageFallsBack() {
    String property = "org.graalvm.nativeimage.imagecode";
    System.setProperty(property, "runtime");
    try {
      assertFalse(compiled(0, F.Plus(x, y)).values(new double[] {1.0, 2.0}, new double[1]));
      MultiVariateNumerical several = new MultiVariateNumerical(F.Times(x, y), F.list(x, y));
      for (int i = 0; i < 2 * CompiledRealFunction.WARM_UP; i++) {
        assertEquals(0.5 * i, several.value(new double[] {i, 0.5}));
      }
    } finally {
      System.clearProperty(property);
    }
  }

  @Test
  public void testSampledFunctionsKeepTheirValues() {
    IExpr body = F.Plus(F.Exp(F.Negate(F.Sqr(x))), F.Times(y, F.Sqrt(F.Plus(F.C1, F.Sqr(x)))));
    MultiVariateNumerical several = new MultiVariateNumerical(body, F.list(x, y));
    BinaryNumerical two = new BinaryNumerical(body, x, y, EvalEngine.get());
    UnaryNumerical one = new UnaryNumerical(F.subst(body, y, F.num(0.5)), x, Double.NaN);
    for (int i = 0; i < 2 * CompiledRealFunction.WARM_UP; i++) {
      double a = i * 0.003;
      double expected = Math.exp(-a * a) + 0.5 * Math.sqrt(1 + a * a);
      assertEquals(expected, several.value(new double[] {a, 0.5}), 1E-13);
      assertEquals(expected, two.value(a, 0.5), 1E-13);
      assertEquals(expected, one.value(a), 1E-13);
    }
  }

  /**
   * A real function may have complex values inside. The compiled code calculates with real numbers,
   * so it has the same value as the evaluation, or none.
   */
  @Test
  public void testComplexIntermediateValues() {
    for (String f : new String[] {"Im(Sqrt(x))", "Im(Log(x))", "Im(x^(1/3))", "Im(ArcSin(x-2))",
        "Im(ArcCosh(x))", "x+Im(Sqrt(x))", "Exp(-Abs(Im(Sqrt(x))))", "Im(x)", "Arg(Sqrt(x))",
        "Arg(Log(x))", "Arg(x)", "Re(Sqrt(x))", "Re(Log(x))", "Abs(Sqrt(x))", "Abs(Log(x))",
        "Sign(Abs(Log(x)))", "Floor(Abs(Log(x)))", "Ceiling(Abs(Log(x)))", "Round(Abs(Log(x)))",
        "IntegerPart(Abs(Log(x)))", "FractionalPart(Abs(Log(x)))", "UnitStep(Abs(Log(x))-1/2)",
        "Unitize(Abs(Log(x)))", "Boole(Abs(Sqrt(x))>1/2)", "If(Abs(Log(x))>1, 1, 2)",
        "Piecewise({{1, Abs(Sqrt(x))>1/2}}, 2)", "Which(Abs(Log(x))<1, 1, True, 2)",
        "Boole(Abs(Log(x))>1&&x<1)", "Boole(Abs(Log(x))>9||x<9)", "Max(Abs(Sqrt(x)), 0.1)",
        "Min(Abs(Log(x)), 100)", "Clip(Abs(Log(x)), {0, 2})", "Ramp(Abs(Log(x)))",
        "Mod(Abs(Log(x)), 2)", "Quotient(Abs(Log(x)), 2)", "Re(Conjugate(Sqrt(x))*Sqrt(x))",
        "ArcTan(x, Abs(Sqrt(x)))", "Norm({x, Abs(Sqrt(x))})", "Sum(Abs(Sqrt(x-k)), {k,1,2})"}) {
      IExpr function = evaluator.eval(f);
      ISymbol variable = F.symbol("x", EvalEngine.get());
      CompiledRealFunction compiled =
          new CompiledRealFunction(F.list(function), F.list(variable), 0, EvalEngine.get());
      double[] result = new double[1];
      for (double point : new double[] {-2.3, -0.7, 0.3, 1.6, 4.2}) {
        if (compiled.values(new double[] {point}, result)) {
          IExpr value = EvalEngine.get().evalN(F.subst(function, variable, F.num(point)));
          assertEquals(value.evalf(), result[0], 1E-12, f + " at " + point);
        }
      }
    }
  }

  /** The integral of a function which is complex on a part of the range, with both parts sampled. */
  @Test
  public void testNIntegrateComplexValues() {
    check("Chop(NIntegrate(1/(3+Sqrt(x^2-2)), {x,-2,2})-(1.126072148294476-0.2999151782913443*I),"
        + " 10^-9)", "0");
    check("Chop(NIntegrate(Sqrt(1+2/x)/(3+x), {x,-2,2})-(1.2621759883083885+1.3277932893555754*I),"
        + " 10^-8)", "0");
  }

  /** Too deep for the recursion of the compiler: the caller evaluates the function. */
  @Test
  public void testDeeplyNestedFunction() {
    for (int depth : new int[] {2000, 4000, 50000}) {
      IExpr nested = x;
      for (int i = 0; i < depth; i++) {
        nested = F.Sin(nested);
      }
      assertFalse(compiled(0, nested).values(new double[] {0.3, 0.0}, new double[1]),
          "depth " + depth);
    }
  }

  /** Compiling a very large function takes seconds, and the JVM doesn't take the result. */
  @Test
  public void testLargeFunction() {
    assertEquals(0.0, sumOfSines(500)[0], 1E-9);
    assertEquals(0, sumOfSines(4000).length);
  }

  /** The difference to the exact value; empty if the sum wasn't compiled. */
  private double[] sumOfSines(int terms) {
    IASTAppendable sum = F.PlusAlloc(terms);
    double expected = 0.0;
    for (int k = 1; k <= terms; k++) {
      sum.append(F.Times(F.QQ(1, k), F.Sin(F.Times(F.ZZ(k), x))));
      expected += Math.sin(k * 0.3) / k;
    }
    double[] result = new double[1];
    return compiled(0, sum).values(new double[] {0.3, 0.0}, result)
        ? new double[] {result[0] - expected}
        : new double[0];
  }

  /** A fit finds the same parameters with and without the compiled model. */
  @Test
  public void testFindFit() {
    String input = "FindFit(Table({t, 3*Sin(2*t+0.5)+Cos(40*t)/50}, {t, 0, 8, 0.01}), "
        + "a*Sin(w*t+f), {{a,2},{w,1.9},{f,0.3}}, t)[[All,2]]";
    IExpr compiledFit = evaluator.eval(input);
    Config.COMPILE_NUMERIC_FUNCTIONS = false;
    IExpr interpretedFit = evaluator.eval(input);
    assertArrayEquals(interpretedFit.toDoubleVector(), compiledFit.toDoubleVector(), 1E-8);
    assertArrayEquals(new double[] {3.0, 2.0, 0.5}, compiledFit.toDoubleVector(), 1E-2);
  }
}
