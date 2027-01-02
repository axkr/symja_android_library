package org.matheclipse.core.generic;

import java.util.function.BinaryOperator;
import java.util.function.Function;
import org.hipparchus.analysis.BivariateFunction;
import org.matheclipse.core.eval.AssignedSymbols;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Binary numerical function for functions like Plot3D
 *
 * @see org.matheclipse.core.builtin.graphics3d.Plot3D
 */
public final class BinaryNumerical implements BinaryOperator<IExpr>, BivariateFunction {
  final IExpr fun;

  final ISymbol variable1;

  final ISymbol variable2;

  final EvalEngine fEngine;

  /** The function compiled to JVM bytecode, where this is possible and switched on. */
  private final CompiledRealFunction fCompiled;

  public BinaryNumerical(final IExpr fn, final ISymbol v1, final ISymbol v2,
      final EvalEngine engine) {
    if (!v1.isVariable() || v1.isBuiltInSymbol()) {
      // Cannot assign to raw object `1`.
      throw new ArgumentTypeException(Errors.getMessage("setraw", F.list(v1), EvalEngine.get()));
    }
    if (!v2.isVariable() || v2.isBuiltInSymbol()) {
      // Cannot assign to raw object `1`.
      throw new ArgumentTypeException(Errors.getMessage("setraw", F.list(v2), EvalEngine.get()));
    }
    variable1 = v1;
    variable2 = v2;
    fun = AssignedSymbols.replaceIn(fn, F.list(v1, v2));
    fEngine = engine;
    fCompiled = new CompiledRealFunction(F.list(fun), F.list(v1, v2),
        CompiledRealFunction.WARM_UP, engine);
  }

  @Override
  public IExpr apply(final IExpr firstArg, final IExpr secondArg) {
    return fEngine.evalNumericFunction(
        F.subst(fun, new ISymbol[] {variable1, variable2}, new IExpr[] {firstArg, secondArg}));
  }

  @Override
  public double value(final double x, final double y) {
    final double[] result = new double[1];
    if (fCompiled.values(new double[] {x, y}, result)) {
      return result[0];
    }
    final INum xValue = F.num(x);
    final INum yValue = F.num(y);
    // substitution is more thread safe than direct value assigning to global variables
    final Function<IExpr, IExpr> function = arg -> {
      if (arg.equals(variable1)) {
        return xValue;
      }
      if (arg.equals(variable2)) {
        return yValue;
      }
      return F.NIL;
    };
    return fun.evalfNaN(function);
  }

  public ComplexNum value(final ComplexNum z1, final ComplexNum z2) {
    final Object temp = apply(z1, z2);
    if (temp instanceof ComplexNum) {
      return (ComplexNum) temp;
    }
    if (temp instanceof Num) {
      return ComplexNum.valueOf(((Num) temp).getRealPart());
    }
    throw new ArithmeticException("Numerical complex value expected");
  }
}
