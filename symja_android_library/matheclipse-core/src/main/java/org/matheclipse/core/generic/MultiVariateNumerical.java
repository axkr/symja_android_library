package org.matheclipse.core.generic;

import java.util.ArrayList;
import org.hipparchus.analysis.MultivariateFunction;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.AssignedSymbols;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

public class MultiVariateNumerical implements MultivariateFunction {
  final IExpr fFunction;
  final IAST fVariableList;
  final ArrayList<ISymbol> fDummyVariables;

  /** The function compiled to JVM bytecode, where this is possible and switched on. */
  private final CompiledRealFunction fCompiled;

  public MultiVariateNumerical(final IExpr function, final IAST variablesList) {
    variablesList.exists(x -> {
      if (!x.isVariable() || x.isBuiltInSymbol()) {
        // Cannot assign to raw object `1`.
        throw new ArgumentTypeException(Errors.getMessage("setraw", F.list(x), EvalEngine.get()));
      }
      return false;
    });

    fVariableList = variablesList;
    ArrayList<ISymbol> dummyVariables = new ArrayList<ISymbol>(fVariableList.argSize());
    for (int i = 1; i < fVariableList.size(); i++) {
      IExpr variable = variablesList.get(i);
      dummyVariables.add(F.Dummy("$" + variable.toString()));
    }
    fDummyVariables = dummyVariables;
    final IExpr sampled = AssignedSymbols.replaceIn(function, variablesList);
    fCompiled = new CompiledRealFunction(F.list(sampled), variablesList,
        CompiledRealFunction.WARM_UP, EvalEngine.get());
    fFunction = F.subst(sampled, x -> {
      int indexOf = variablesList.indexOf(x);
      if (indexOf > 0) {
        return fDummyVariables.get(indexOf - 1);
      }
      return F.NIL;
    });
  }

  @Override
  public double value(double[] point) {
    final double[] result = new double[1];
    if (fCompiled.values(point, result)) {
      return result[0];
    }
    try {
      for (int i = 0; i < fDummyVariables.size(); i++) {
        fDummyVariables.get(i).assignValue(F.num(point[i]));
      }
      return fFunction.evalfNaN();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Double.NaN;
    }
  }

  /**
   * The value at <code>point</code> as a complex machine number, for a function with complex
   * values.
   *
   * @return {@link Complex#NaN} if the value isn't numeric
   */
  public Complex complexValue(double[] point) {
    try {
      for (int i = 0; i < fDummyVariables.size(); i++) {
        fDummyVariables.get(i).assignValue(F.num(point[i]));
      }
      return fFunction.evalfc();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Complex.NaN;
    }
  }

}
