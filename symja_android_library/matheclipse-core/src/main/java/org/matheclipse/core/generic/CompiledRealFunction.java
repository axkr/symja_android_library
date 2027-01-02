package org.matheclipse.core.generic;

import org.matheclipse.core.basic.Config;
import org.matheclipse.core.compile.ICompiledFunction;
import org.matheclipse.core.compile.IExprCompiler;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The compiled fast path of a numerical algorithm which samples one or more expressions at many
 * points. The expressions are real functions of the same real variables; several of them, like a
 * model and its derivatives, are compiled to one function.
 *
 * <p>
 * The interpreted evaluation stays the authority, and every caller needs it: {@link #values}
 * returns <code>false</code>
 * <ul>
 * <li>if {@link Config#COMPILE_NUMERIC_FUNCTIONS} is off or no {@link IExprCompiler} is installed,
 * the normal case without the <code>matheclipse-compile</code> module,</li>
 * <li>for the first samples: compiling takes as long as some hundred interpreted samples, so a
 * short run is never compiled,</li>
 * <li>if the expressions can't be compiled, or are so large that it wouldn't pay,</li>
 * <li>for a point at which the compiled code doesn't give finite real values. That may be a gap of
 * the function or one of the compiler, which can't be told apart here, so the caller evaluates the
 * functions at this point. After many such points in a row the compiled code is dropped.</li>
 * </ul>
 */
public final class CompiledRealFunction {

  /** The number of samples after which compiling a function pays off. */
  public static final int WARM_UP = 500;

  /** The number of consecutive points without a value after which the compiled code is dropped. */
  private static final int MAX_MISSES = 100;

  /**
   * The size of the largest functions which are compiled. The time to compile grows faster than the
   * size, and the JVM doesn't take a method of much more than twice this size.
   */
  private static final long MAX_LEAF_COUNT = 10_000;

  private final IAST fFunctions;

  private final IAST fVariables;

  private final EvalEngine fEngine;

  /** The samples which are left before the functions are compiled. */
  private int fWarmUp;

  /** The functions may have a compiled form, or have one already. */
  private boolean fUsable;

  private ICompiledFunction fCompiled;

  /** The consecutive points without a value so far. */
  private int fMisses = 0;

  /**
   * @param functions the list of the sampled expressions
   * @param variables the list of their variables
   * @param warmUp the number of samples before the functions are compiled; <code>0</code> compiles
   *        them for the first one
   * @param engine the evaluation engine
   */
  public CompiledRealFunction(IAST functions, IAST variables, int warmUp, EvalEngine engine) {
    fFunctions = functions;
    fVariables = variables;
    fWarmUp = warmUp;
    fEngine = engine;
    fUsable = Config.COMPILE_NUMERIC_FUNCTIONS && IExprCompiler.isAvailable()
        && variables.forAll((IExpr x) -> x.isVariable());
  }

  /**
   * The values of the functions at a point.
   *
   * @param point the values of the variables
   * @param result gets the value of each function
   * @return <code>false</code> if the caller has to evaluate the functions at this point; the
   *         content of <code>result</code> is undefined then
   */
  public boolean values(double[] point, double[] result) {
    if (!fUsable) {
      return false;
    }
    if (fWarmUp > 0) {
      fWarmUp--;
      return false;
    }
    ICompiledFunction compiled = fCompiled;
    if (compiled == null) {
      compiled = compile();
      if (compiled == null) {
        fUsable = false;
        return false;
      }
      fCompiled = compiled;
    }
    try {
      if (compiled.evalDouble(point, result, fEngine) && isFinite(result)) {
        fMisses = 0;
        return true;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    } catch (LinkageError | StackOverflowError e) {
      fUsable = false;
      return false;
    }
    if (++fMisses >= MAX_MISSES) {
      fUsable = false;
    }
    return false;
  }

  private static boolean isFinite(double[] values) {
    for (double value : values) {
      if (!Double.isFinite(value)) {
        return false;
      }
    }
    return true;
  }

  /** @return <code>null</code> if the functions can't be compiled */
  private ICompiledFunction compile() {
    final boolean quietMode = fEngine.isQuietMode();
    try {
      if (fFunctions.leafCount() > MAX_LEAF_COUNT) {
        return null;
      }
      final VariablesSet variables = new VariablesSet(fVariables);
      for (IExpr function : fFunctions) {
        if (!function.isNumericFunction(variables)) {
          // nothing to gain, and the compiler would only report a message
          return null;
        }
      }
      fEngine.setQuietMode(true);
      return IExprCompiler.get().compileReal(fFunctions, fVariables, fEngine);
    } catch (LinkageError | StackOverflowError e) {
      // a class of the compiler is missing in a shrunk application, or the functions are nested too
      // deep for the compiler
      return null;
    } finally {
      fEngine.setQuietMode(quietMode);
    }
  }
}
