package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.compile.IExprCompiler;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.generic.CompiledRealFunction;
import org.matheclipse.core.generic.MultiVariateNumerical;
import org.matheclipse.core.generic.UnaryCompiled;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>matheclipse-core</code> has no Java compiler: <code>Compile</code>,
 * <code>CompiledFunction</code> and <code>CompilePrint</code> live in
 * <code>matheclipse-compile</code>, and no {@link IExprCompiler} is installed on a core-only
 * classpath - the situation on Android, and in every module which does not depend on
 * <code>matheclipse-compile</code>.
 *
 * <p>
 * Everything still has to work; only slower. This pins that down, because the failure mode is
 * silent otherwise.
 */
@Isolated("changes settings of the JVM")
public class CompileUnavailableTest extends ExprEvaluatorTestCase {

  @Test
  public void testNoCompilerIsInstalled() {
    assertNull(IExprCompiler.get(), "no IExprCompiler may be installed on a core-only classpath");
  }

  @Test
  public void testCompileStaysUnevaluated() {
    check("Compile({{x, _Real}}, x^2)", //
        "Compile({{x,_Real}},x^2)");
  }

  @Test
  public void testCompilePrintStaysUnevaluated() {
    check("CompilePrint({{x, _Real}}, x^2)", //
        "CompilePrint({{x,_Real}},x^2)");
  }

  /**
   * {@link UnaryCompiled} used to dereference the compiled function without a null check, so it
   * threw a {@link NullPointerException} whenever compilation failed. It now falls back to
   * interpreted evaluation.
   */
  @Test
  public void testUnaryCompiledFallsBackToInterpretation() {
    ISymbol x = F.Dummy("x");
    UnaryCompiled function = new UnaryCompiled(F.Plus(F.Sqr(x), F.C1), x);
    assertEquals(10.0, function.value(3.0), 1E-12);
    assertEquals(F.num(10.0), function.apply(F.num(3.0)));
  }

  /**
   * {@link UnaryNumerical} may ask for a compiled fast path, but must sample the interpreted way
   * when there is no compiler to give it one - even with the flag switched on.
   */
  @Test
  public void testUnaryNumericalFallsBackToInterpretation() {
    boolean savedFlag = Config.COMPILE_NUMERIC_FUNCTIONS;
    try {
      Config.COMPILE_NUMERIC_FUNCTIONS = true;
      ISymbol x = F.Dummy("x");
      UnaryNumerical function = new UnaryNumerical(F.Plus(F.Sqr(x), F.C1), x, Double.NaN);
      assertEquals(10.0, function.value(3.0), 1E-12);
    } finally {
      Config.COMPILE_NUMERIC_FUNCTIONS = savedFlag;
    }
  }

  /** The same for several variables, and for the model of a fit with its derivatives. */
  @Test
  public void testSeveralVariablesFallBackToInterpretation() {
    boolean savedFlag = Config.COMPILE_NUMERIC_FUNCTIONS;
    try {
      Config.COMPILE_NUMERIC_FUNCTIONS = true;
      ISymbol x = F.Dummy("x");
      ISymbol y = F.Dummy("y");
      MultiVariateNumerical function =
          new MultiVariateNumerical(F.Plus(F.Sqr(x), F.Times(F.C3, y)), F.list(x, y));
      assertEquals(15.0, function.value(new double[] {3.0, 2.0}), 1E-12);
      assertFalse(new CompiledRealFunction(F.list(F.Sqr(x)), F.list(x), 0, EvalEngine.get())
          .values(new double[] {3.0}, new double[1]));
      check("FindFit(Table({t, 2*E^(-t/2)}, {t, 0, 6, 0.25}), a*E^(-k*t), {a, k}, t)", //
          "{a->2.0,k->0.5}");
    } finally {
      Config.COMPILE_NUMERIC_FUNCTIONS = savedFlag;
    }
  }

  /** A class of the compiler is missing, as in an application which was shrunk. */
  @Test
  public void testIncompleteCompilerFallsBackToInterpretation() {
    boolean savedFlag = Config.COMPILE_NUMERIC_FUNCTIONS;
    try {
      Config.COMPILE_NUMERIC_FUNCTIONS = true;
      IExprCompiler.install((functions, variables, engine) -> {
        throw new NoClassDefFoundError("com/example/Missing");
      });
      ISymbol x = F.Dummy("x");
      UnaryNumerical function = new UnaryNumerical(F.Plus(F.Sqr(x), F.C1), x, Double.NaN);
      for (int i = 0; i < CompiledRealFunction.WARM_UP + 10; i++) {
        assertEquals(10.0, function.value(3.0), 1E-12);
      }
    } finally {
      IExprCompiler.install(null);
      Config.COMPILE_NUMERIC_FUNCTIONS = savedFlag;
    }
  }
}
