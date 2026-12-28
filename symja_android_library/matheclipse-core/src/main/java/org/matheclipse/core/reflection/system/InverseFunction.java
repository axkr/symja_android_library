package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Collections;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.RulesData;

/**
 *
 *
 * <pre>
 * InverseFunction(head)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * returns the inverse function for the symbol <code>head</code>.
 *
 * </blockquote>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; InverseFunction(Sin)
 * ArcSin
 * </pre>
 */
public class InverseFunction extends AbstractFunctionEvaluator {

  public InverseFunction() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isFunction()) {
      IExpr xFunction = arg1.first();
      ISymbol dummy = F.Dummy();
      if (xFunction.isAST()) {
        IAST[] arr = InverseFunction.eliminateSlotInverseFunction(xFunction, dummy, engine);
        if (arr != null) {
          final IExpr inverse = principalBranch(arr[1].second(), xFunction, engine);
          return F.Function(F.subst(inverse, dummy, F.Slot1));
        }
      }
    } else if (arg1.isBuiltInSymbol()) {
      if (ast.isAST1()) {
        if (arg1 == S.Exp) {
          return S.Log;
        }
        if (arg1 == S.Sqrt) {
          return F.Function(F.Sqr(F.Slot1));
        }
        IExpr temp = getUnaryInverseFunction((ISymbol) arg1);
        if (temp != null) {
          return temp;
        }
      } else if (ast.isAST3()) {
        int argSize = ast.arg3().toMachineInt();
        if (argSize == 1) {
          int argPosition = ast.arg2().toMachineInt();
          if (argPosition == 1) {
            IExpr temp = getUnaryInverseFunction((ISymbol) arg1);
            if (temp != null) {
              return temp;
            }
          }
        } else if (argSize == 2) {
          int argPosition = ast.arg2().toMachineInt();
          if (argPosition == 1 || argPosition == 2) {
            IExpr temp = getBinaryInverseFunction((ISymbol) arg1, argPosition, argSize);
            if (temp != null) {
              return temp;
            }
          }
        }
      }
    } else if (arg1.isSymbol() && ast.isAST1()) {
      IExpr function = oneRuleFunction((ISymbol) arg1);
      if (function.isPresent()) {
        IExpr inverse = engine.evaluate(F.InverseFunction(function));
        if (inverse.isFunction()) {
          return inverse;
        }
      }
    } else if (arg1.isAST(S.TransformationFunction, 2)) {
      if (ast.isAST1()) {
        // the inverse transformation is defined by the inverse of the transformation matrix
        return F.TransformationFunction(F.Inverse(arg1.first()));
      }
    } else if (arg1.isASTSizeGE(S.Composition, 2) || arg1.isASTSizeGE(S.RightComposition, 2)) {
      IAST composition = (IAST) arg1;
      if (composition.forAll(x -> x.isSymbol())) {
        IASTAppendable result = F.ast(composition.head(), composition.size());
        for (int i = composition.argSize(); i >= 1; i--) {
          result.append(F.InverseFunction(composition.get(i)));
        }
        return result;
      }
    }
    return F.NIL;
  }

  /**
   * The pure function of a symbol which is defined by exactly one rule <code>f(x_) := rhs</code>
   * with a single blank pattern: <code>g(x_) := 3*x+1</code> gives <code>3*#1+1 &amp;</code>.
   *
   * @return {@link F#NIL} if the symbol has no such definition
   */
  private static IExpr oneRuleFunction(ISymbol symbol) {
    if (symbol.isBuiltInSymbol() || symbol.hasAssignedSymbolValue()) {
      return F.NIL;
    }
    RulesData rulesData = symbol.getRulesData();
    if (rulesData == null) {
      return F.NIL;
    }
    IAST downValues = rulesData.downValues();
    if (!downValues.isList1() || !downValues.arg1().isRuleDelayed()) {
      return F.NIL;
    }
    IExpr lhs = downValues.arg1().first();
    if (lhs.isAST(S.HoldPattern, 2)) {
      lhs = lhs.first();
    }
    if (!lhs.isAST(symbol, 2) || !lhs.first().isPattern()) {
      return F.NIL;
    }
    IPatternObject pattern = (IPatternObject) lhs.first();
    ISymbol variable = pattern.getSymbol();
    if (variable == null || pattern.getHeadTest() != null || lhs.first().isPatternDefault()) {
      return F.NIL;
    }
    IExpr rhs = downValues.arg1().second();
    if (rhs.isCondition() || !rhs.isFree(x -> x.isSlot() || x.isSlotSequence(), true)) {
      return F.NIL;
    }
    return F.Function(F.subst(rhs, variable, F.Slot1));
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_3;
  }

  /**
   * Get the inverse function symbol if possible.
   *
   * @param headSymbol the symbol which represents a function name (i.e. <code>Cos, Sin, ArcSin,...
   *     </code>)
   * @return <code>null</code> if there is no inverse function defined.
   */
  public static IExpr getUnaryInverseFunction(ISymbol headSymbol) {
    return F.getUnaryInverseFunction(headSymbol);
  }

  public static IExpr getBinaryInverseFunction(ISymbol headSymbol, int argPosition, int argSize) {
    int id = headSymbol.ordinal();
    if (id > 0) {
      switch (id) {
        case ID.ArcTan:
          if (argPosition == 1 && argSize == 2) {
            // I*(1+Cos(2*#)+I*Sin(2*#))*#2)/(-1+Cos(2*#)+I*Sin(2*#)
            IExpr arg = F.Times(F.C2, F.Slot1);
            IExpr numer =
                F.Times(F.CI, F.Plus(F.C1, F.Cos(arg), F.Times(F.CI, F.Sin(arg)), F.Slot2));
            IExpr denom = F.Plus(F.CN1, F.Cos(arg), F.Times(F.CI, F.Sin(arg)));
            return F.Function(F.Times(numer, F.Power(denom, F.CN1)));
          } else if (argPosition == 2 && argSize == 2) {
            // -((I*(-1 +Cos(2*#2)+I*Sin(2*#2))*#)/(1+Cos(2*#2)+I*Sin(2*#2)))
            IExpr arg = F.Times(F.C2, F.Slot2);
            IExpr numer =
                F.Times(F.CNI, F.Plus(F.CN1, F.Cos(arg), F.Times(F.CI, F.Sin(arg))), F.Slot1);
            IExpr denom = F.Plus(F.C1, F.Cos(arg), F.Times(F.CI, F.Sin(arg)));
            return F.Function(F.Times(numer, F.Power(denom, F.CN1)));
          }
          break;
        case ID.InverseJacobiCD:
          if (argPosition == 1 && argSize == 2) {
            return S.JacobiCD;
          }
          break;
        case ID.JacobiCD:
          if (argPosition == 1 && argSize == 2) {
            return S.InverseJacobiCD;
          }
          break;
        case ID.InverseJacobiCN:
          if (argPosition == 1 && argSize == 2) {
            return S.JacobiCN;
          }
          break;
        case ID.JacobiCN:
          if (argPosition == 1 && argSize == 2) {
            return S.InverseJacobiCN;
          }
          break;
        case ID.InverseJacobiDN:
          if (argPosition == 1 && argSize == 2) {
            return S.JacobiDN;
          }
          break;
        case ID.JacobiDN:
          if (argPosition == 1 && argSize == 2) {
            return S.InverseJacobiDN;
          }
          break;

        case ID.InverseJacobiSD:
          if (argPosition == 1 && argSize == 2) {
            return S.JacobiSD;
          }
          break;
        case ID.JacobiSD:
          if (argPosition == 1 && argSize == 2) {
            return S.InverseJacobiSD;
          }
          break;
        case ID.InverseJacobiSN:
          if (argPosition == 1 && argSize == 2) {
            return S.JacobiSN;
          }
          break;
        case ID.JacobiSN:
          if (argPosition == 1 && argSize == 2) {
            return S.InverseJacobiSN;
          }
          break;
        case ID.InverseJacobiSC:
          if (argPosition == 1 && argSize == 2) {
            return S.JacobiSC;
          }
          break;
        case ID.JacobiSC:
          if (argPosition == 1 && argSize == 2) {
            return S.InverseJacobiSC;
          }
          break;
        case ID.Power:
          if (argSize == 2) {
            if (argPosition == 1) {
              // #1^(1/#2)&
              return F.Function(F.Power(F.Slot1, F.Power(F.Slot2, F.CN1)));
            }
            if (argPosition == 2) {
              return S.Log;
            }
          }
          break;
      }
    }
    return null;
  }

  /**
   * Get a new constructed inverse function AST from the given <code>ast</code>, with empty
   * arguments (i.e. <code>inverseAST.size()==1)</code>.
   *
   * @param ast the AST which represents a function (i.e. <code>Cos(x), Sin(x), ArcSin(x),...</code>
   *        )
   * @param realAbs return inverse for <code>RealBas()</code> function
   * @return <code>null</code> if there is no inverse function defined.
   */
  public static IASTAppendable getUnaryInverseFunction(IAST ast, boolean realAbs) {
    IExpr expr = ast.head();
    if (expr.isSymbol()) {
      IExpr inverseSymbol = F.getUnaryInverseFunction(expr);
      if (inverseSymbol != null) {
        return F.ast(inverseSymbol);
      }
      if (realAbs) {
        if (ast.isAST(S.RealAbs, 2)) {
          return F.ast(F.Function(F.Times(F.CN1, F.Slot1)));
        }
      }
    }
    return F.NIL;
  }

  /**
   * The member with the constant <code>0</code> of a family of inverse values: <code>Log(y)</code>
   * for <code>ConditionalExpression(2*I*Pi*C(1)+Log(y), C(1)∈Integers)</code>. An inverse
   * function has one value.
   */
  private static IExpr principalBranch(IExpr inverse, IExpr function, EvalEngine engine) {
    if (!inverse.isAST(S.ConditionalExpression, 3) || !function.isFree(S.C, true)) {
      return inverse;
    }
    final IExpr condition = inverse.second();
    if (!condition.isAST(S.Element, 3) || !condition.first().isAST(S.C, 2)
        || condition.second() != S.Integers) {
      return inverse;
    }
    return engine.evaluate(F.subst(inverse.first(), condition.first(), F.C0));
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.NHOLDALL);
  }

  /**
   * @param xFunction the function which should be inverted
   * @param dummy a temporary variable
   * @return <code>null</code> if we can't eliminate an equation from the list for the given <code>
   *     variable</code> or the eliminated list of equations in index <code>[0]</code> and the last
   *         rule which is used for variable elimination in index <code>[1]</code>.
   */
  public static IAST[] eliminateSlotInverseFunction(IExpr xFunction, ISymbol dummy,
      EvalEngine engine) {
    final IAST equalAST = F.Equal(xFunction, dummy);
    Eliminate.VariableCounterVisitor exprAnalyzer;
    ArrayList<Eliminate.VariableCounterVisitor> analyzerList =
        new ArrayList<Eliminate.VariableCounterVisitor>();
    exprAnalyzer = new Eliminate.VariableCounterVisitor(equalAST, F.Slot1);
    equalAST.accept(exprAnalyzer);
    analyzerList.add(exprAnalyzer);
    Collections.sort(analyzerList);

    IAST[] slotEliminated =
        Eliminate.eliminateOneVariable(analyzerList, F.Slot1, false, engine);
    if (slotEliminated != null && slotEliminated[1].isList()) {
      // List results are not allowed in S.InverseFunction
      return null;
    }
    return slotEliminated;
  }
}
