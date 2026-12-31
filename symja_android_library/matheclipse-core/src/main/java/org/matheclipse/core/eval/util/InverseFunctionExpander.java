package org.matheclipse.core.eval.util;

import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ExprAnalyzer;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Expand the dummy {@link ExprAnalyzer#$InverseFunction} placeholder into the complete (periodic)
 * inverse function representation using {@link S#ConditionalExpression} and integer constants
 * <code>C[n]</code>.
 *
 * <p>
 * This is a neutral, low-level utility so that both
 * {@link org.matheclipse.core.reflection.system.Solve} and
 * {@link org.matheclipse.core.reflection.system.Reduce} can reuse the same periodic inversion
 * without creating a dependency on the <code>Solve</code> evaluator.
 */
public class InverseFunctionExpander {

  /**
   * Build the {@link ExprAnalyzer#$InverseFunction} placeholder for the given periodic function
   * <code>head</code> and its <code>arg</code> and expand it into the complete (periodic) inverse
   * representation.
   *
   * @param head a periodic/invertible function head like {@link S#Sin}, {@link S#Cos},
   *        {@link S#Tan}, ...
   * @param arg the right-hand side value the function should be equal to
   * @return a {@link S#ConditionalExpression} or a {@link S#List} of
   *         {@link S#ConditionalExpression} branches, or {@link F#NIL} if <code>head</code> is not
   *         supported
   */
  public static IExpr expandPeriodicInverse(IBuiltInSymbol head, IExpr arg) {
    return substitute$InverseFunction(F.binaryAST2(ExprAnalyzer.$InverseFunction, head, arg));
  }

  /**
   * Whether the function head with this id is a periodic trigonometric or hyperbolic function, so
   * that the equation <code>head(variable) == value</code> has infinitely many solutions, which
   * {@link #expandPeriodicInverse(IBuiltInSymbol, IExpr)} writes as periodic branches.
   *
   * @param headID the {@link ID} of the function head
   * @return <code>true</code> for {@link S#Sin}, {@link S#Cos}, {@link S#Tan}, {@link S#Cot},
   *         {@link S#Sec}, {@link S#Csc} and their hyperbolic counterparts
   */
  public static boolean isPeriodicFunction(int headID) {
    switch (headID) {
      case ID.Cos:
      case ID.Cosh:
      case ID.Cot:
      case ID.Coth:
      case ID.Csc:
      case ID.Csch:
      case ID.Sec:
      case ID.Sech:
      case ID.Sin:
      case ID.Sinh:
      case ID.Tan:
      case ID.Tanh:
        return true;
      default:
        return false;
    }
  }

  /**
   * Whether the periodic function with this id is even: <code>f(-x) == f(x)</code>. The other
   * periodic functions are odd.
   *
   * @param headID an {@link ID} with {@link #isPeriodicFunction(int)}
   */
  public static boolean isEvenPeriodicFunction(int headID) {
    return headID == ID.Cos || headID == ID.Cosh || headID == ID.Sec || headID == ID.Sech;
  }

  /**
   * Whether <code>value</code> is a value a variable can take. Inverting a function for a value it
   * never takes gives a value which is not finite, so that the equation has no solution at all:
   * <code>Coth(x) == -1</code> gives <code>x == ArcCoth(-1) == -Infinity</code>,
   * <code>Sech(x) == 0</code> gives <code>x == ArcSech(0) == Infinity</code> and
   * <code>E^x == 0</code> gives <code>x == Log(0) == -Infinity</code>. An infinite bound of a sum,
   * a product, an integral or a limit doesn't make its value infinite.
   *
   * @param value the value of an inverse function
   */
  public static boolean isFiniteValue(IExpr value) {
    if (value.isDirectedInfinity() || value.isIndeterminate() || value == S.Undefined) {
      return false;
    }
    if (!value.isAST()) {
      return true;
    }
    final IAST ast = (IAST) value;
    if (ast.argSize() > 1 && ast.isFunctionID(ID.Sum, ID.Product, ID.Integrate, ID.Limit)) {
      return isFiniteValue(ast.arg1());
    }
    return isFiniteValue(ast.head()) && ast.forAll(InverseFunctionExpander::isFiniteValue);
  }

  /**
   * Whether the number <code>w=u+I*v</code> is a value of the principal branch
   * <code>ProductLog(z)</code>: <code>w&gt;=-1</code> for a real number, and
   * <code>-Pi&lt;v&lt;Pi, u&gt;-v*Cot(v)</code> otherwise. The branch cut <code>z&lt;-1/E</code>
   * takes the values of the upper boundary.
   */
  public static boolean isProductLogValue(IExpr w) {
    if (w.isRealResult()) {
      return EvalEngine.get().evalTrue(F.GreaterEqual(w, F.CN1));
    }
    final Complex value = w.evalfc();
    final double v = value.getImaginary();
    if (Math.abs(v) >= Math.PI) {
      return false;
    }
    final double distance = value.getReal() + v / Math.tan(v);
    return distance > 1.0e-12 || (distance >= -1.0e-12 && v > 0.0);
  }

  /**
   * Substitute the dummy {@link ExprAnalyzer#$InverseFunction} in the <code>expr</code> with the
   * inverse function associated with the <code>symbol</code>.
   *
   * @param expr
   * @return
   */
  public static IExpr substitute$InverseFunction(IExpr expr) {
    if (expr.isAST2() && expr.head() == ExprAnalyzer.$InverseFunction) {
      EvalEngine engine = EvalEngine.get();
      IAST c_n = F.C(engine.incConstantCounter());
      try {
        IAST c1Integers = F.Element(c_n, S.Integers);
        IBuiltInSymbol symbol = (IBuiltInSymbol) expr.first();
        IExpr arg = expr.second();
        int headID = symbol.ordinal();
        switch (headID) {
          case ID.ArcCos:
            return F.ConditionalExpression(//
                F.Cos(arg), //
                F.Or(F.And(F.Equal(F.Re(arg), F.C0), F.GreaterEqual(F.Im(arg), F.C0)),
                    F.Less(F.C0, F.Re(arg), F.Pi),
                    F.And(F.Equal(F.Re(arg), F.Pi), F.LessEqual(F.Im(arg), F.C0))));
          case ID.ArcCot:
            return F.ConditionalExpression(//
                F.Cot(arg), //
                F.Or(F.And(F.Equal(F.Re(arg), F.CNPiHalf), F.Less(F.Im(arg), F.C0)),
                    F.And(F.Less(F.CNPiHalf, F.Re(arg), F.CPiHalf), F.Unequal(arg, F.C0)),
                    F.And(F.Equal(F.Re(arg), F.CPiHalf), F.GreaterEqual(F.Im(arg), F.C0))));
          case ID.ArcSin:
            return F.ConditionalExpression(//
                F.Sin(arg), //
                F.Or(F.And(F.Equal(F.Re(arg), F.CNPiHalf), F.GreaterEqual(F.Im(arg), F.C0)),
                    F.Less(F.CNPiHalf, F.Re(arg), F.CPiHalf),
                    F.And(F.Equal(F.Re(arg), F.CPiHalf), F.LessEqual(F.Im(arg), F.C0))));
          case ID.ArcTan:
            return F.ConditionalExpression(//
                F.Tan(arg), //
                F.Or(F.And(F.Equal(F.Re(arg), F.CNPiHalf), F.Less(F.Im(arg), F.C0)),
                    F.Less(F.CNPiHalf, F.Re(arg), F.CPiHalf),
                    F.And(F.Equal(F.Re(arg), F.CPiHalf), F.Greater(F.Im(arg), F.C0))));
          case ID.ProductLog:
            return arg.isNumericFunction(true) //
                ? F.ConditionalExpression(F.Times(arg, F.Exp(arg)),
                    F.booleSymbol(isProductLogValue(arg)))
                : F.NIL;
          case ID.Cos:
            return F.List(//
                F.ConditionalExpression(//
                    F.Plus(F.Negate(F.ArcCos(arg)), F.Times(2, S.Pi, c_n)), //
                    c1Integers), //
                F.ConditionalExpression(//
                    F.Plus(F.ArcCos(arg), F.Times(2, S.Pi, c_n)), //
                    c1Integers));
          case ID.Cosh:
            return F.List(//
                F.ConditionalExpression(//
                    F.Plus(F.Negate(F.ArcCosh(arg)), F.Times(2, F.CI, S.Pi, c_n)), //
                    c1Integers), //
                F.ConditionalExpression(//
                    F.Plus(F.ArcCosh(arg), F.Times(2, F.CI, S.Pi, c_n)), //
                    c1Integers));
          case ID.Cot:
            return F.ConditionalExpression(//
                F.Plus(F.ArcCot(arg), F.Times(S.Pi, c_n)), //
                c1Integers);
          case ID.Coth:
            return F.ConditionalExpression(//
                F.Plus(F.ArcCoth(arg), F.Times(F.CI, S.Pi, c_n)), //
                c1Integers);
          case ID.Csc:
            if (arg.isZero()) {
              // Csc never takes the value 0; the solution is dropped as not finite
              return F.CComplexInfinity;
            }
            return F.List(//
                F.ConditionalExpression(//
                    F.Plus(S.Pi, F.Negate(F.ArcSin(F.Power(arg, F.CN1))), F.Times(2, S.Pi, c_n)), //
                    c1Integers), //
                F.ConditionalExpression(//
                    F.Plus(F.ArcSin(F.Power(arg, F.CN1)), F.Times(2, S.Pi, c_n)), //
                    c1Integers));
          case ID.Csch:
            if (arg.isZero()) {
              // Csch never takes the value 0; the solution is dropped as not finite
              return F.CComplexInfinity;
            }
            return F.List(//
                F.ConditionalExpression(//
                    F.Plus(F.Times(F.CI, S.Pi), F.Negate(F.ArcSinh(F.Power(arg, F.CN1))),
                        F.Times(2, F.CI, S.Pi, c_n)), //
                    c1Integers), //
                F.ConditionalExpression(//
                    F.Plus(F.ArcSinh(F.Power(arg, F.CN1)), F.Times(2, F.CI, S.Pi, c_n)), //
                    c1Integers));
          case ID.Log:
            IExpr imArg = F.Im(arg);
            return F.ConditionalExpression(//
                F.Power(S.E, arg), //
                F.And(F.Less(F.CNPi, imArg), F.LessEqual(imArg, S.Pi)));
          case ID.Sec:
            if (arg.isZero()) {
              // Sec never takes the value 0; the solution is dropped as not finite
              return F.CComplexInfinity;
            }
            return F.List(//
                F.ConditionalExpression(//
                    F.Plus(F.Negate(F.ArcCos(F.Power(arg, F.CN1))), F.Times(2, S.Pi, c_n)), //
                    c1Integers), //
                F.ConditionalExpression(//
                    F.Plus(F.ArcCos(F.Power(arg, F.CN1)), F.Times(2, S.Pi, c_n)), //
                    c1Integers));
          case ID.Sech:
            if (arg.isZero()) {
              // Sech never takes the value 0; the solution is dropped as not finite
              return F.CComplexInfinity;
            }
            return F.List(//
                F.ConditionalExpression(//
                    F.Plus(F.Negate(F.ArcCosh(F.Power(arg, F.CN1))), F.Times(2, F.CI, S.Pi, c_n)), //
                    c1Integers), //
                F.ConditionalExpression(//
                    F.Plus(F.ArcCosh(F.Power(arg, F.CN1)), F.Times(2, F.CI, S.Pi, c_n)), //
                    c1Integers));
          case ID.Sin:
            return F.List(//
                F.ConditionalExpression(//
                    F.Plus(S.Pi, F.Negate(F.ArcSin(arg)), F.Times(2, S.Pi, c_n)), //
                    c1Integers), //
                F.ConditionalExpression(//
                    F.Plus(F.ArcSin(arg), F.Times(2, S.Pi, c_n)), //
                    c1Integers));
          case ID.Sinh:
            return F.List(//
                F.ConditionalExpression(//
                    F.Plus(F.Times(F.CI, S.Pi), F.Negate(F.ArcSinh(arg)),
                        F.Times(2, F.CI, S.Pi, c_n)), //
                    c1Integers), //
                F.ConditionalExpression(//
                    F.Plus(F.ArcSinh(arg), F.Times(2, F.CI, S.Pi, c_n)), //
                    c1Integers));
          case ID.Tan:
            return F.ConditionalExpression(//
                F.Plus(F.ArcTan(arg), F.Times(S.Pi, c_n)), //
                c1Integers);
          case ID.Tanh:
            return F.ConditionalExpression(//
                F.Plus(F.ArcTanh(arg), F.Times(F.CI, S.Pi, c_n)), //
                c1Integers);
        }
      } finally {
        engine.decConstantCounter();
      }
    }
    return F.NIL;
  }
}
