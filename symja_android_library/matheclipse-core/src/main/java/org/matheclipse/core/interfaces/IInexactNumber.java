package org.matheclipse.core.interfaces;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.numerics.functions.LegendreFunctions;

/**
 * The IInexactNumber interface represents an inexact number in the system. It extends the INumber
 * interface, inheriting all of its methods. In addition to the methods inherited from INumber,
 * IInexactNumber also defines methods for arithmetic operations and trigonometric functions that
 * are specific to inexact numbers.
 */
public interface IInexactNumber extends INumber {

  @Override
  public IInexactNumber acos();

  @Override
  public IInexactNumber asin();

  @Override
  public IInexactNumber atan();

  @Override
  public IInexactNumber barnesG();

  @Override
  public IInexactNumber cos();

  @Override
  public IInexactNumber cosh();

  @Override
  public IInexactNumber dawsonF();

  @Override
  default IInexactNumber eval(EvalEngine engine) {
    return this;
  }

  @Override
  public IInexactNumber exp();

  @Override
  default @AllowNIL IExpr legendreP(IExpr z) {
    return LegendreFunctions.legendreP(this, F.C0, 1, z);
  }

  @Override
  default @AllowNIL IExpr legendreP(IExpr m, IExpr z) {
    return LegendreFunctions.legendreP(this, m, 1, z);
  }

  @Override
  default @AllowNIL IExpr legendreQ(IExpr z) {
    return LegendreFunctions.legendreQ(this, F.C0, 1, z);
  }

  @Override
  default @AllowNIL IExpr legendreQ(IExpr m, IExpr z) {
    return LegendreFunctions.legendreQ(this, m, 1, z);
  }

  @Override
  public IInexactNumber log();

  @Override
  public IInexactNumber logBarnesG();

  public IInexactNumber plus(final IInexactNumber that);

  @Override
  public IInexactNumber reciprocal();

  @Override
  public IInexactNumber sin();

  @Override
  public IInexactNumber sinh();

  @Override
  public IInexactNumber tan();

  @Override
  public IInexactNumber tanh();

  public IInexactNumber times(final IInexactNumber that);

  @Override
  public IInexactNumber times(INumber that);
}
