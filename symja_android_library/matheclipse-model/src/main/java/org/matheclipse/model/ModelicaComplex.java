package org.matheclipse.model;

import java.util.function.BinaryOperator;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The values of the operator record <code>Complex</code> of the Modelica language, as a pair of real
 * expressions. The operators are applied at once, so that an equation between two of them becomes the
 * ones of the real and the imaginary parts. Each of the operators here also accepts real values.
 */
final class ModelicaComplex {

  /** The name of the record. */
  static final String NAME = "Complex";

  private static final ISymbol COMPLEX = F.Dummy("complex");

  private ModelicaComplex() {}

  static boolean isComplex(IExpr value) {
    return value.isAST(COMPLEX, 3);
  }

  static IAST of(IExpr re, IExpr im) {
    return F.binaryAST2(COMPLEX, re, im);
  }

  /** The value as a complex one. */
  static IAST complex(IExpr value) {
    if (value.isList()) {
      throw new ArgumentTypeException("not a complex number: " + value);
    }
    return isComplex(value) ? (IAST) value : of(value, F.C0);
  }

  /** Apply a function to a real value, or to both parts of a complex one. */
  static IExpr mapParts(IExpr value, UnaryOperator<IExpr> f) {
    return isComplex(value) ? of(f.apply(value.first()), f.apply(value.second())) : f.apply(value);
  }

  /** Combine two real values, or the parts of two values one of which is complex. */
  static IExpr mapParts(IExpr a, IExpr b, BinaryOperator<IExpr> f) {
    if (!isComplex(a) && !isComplex(b)) {
      return f.apply(a, b);
    }
    IAST x = complex(a);
    IAST y = complex(b);
    return of(f.apply(x.arg1(), y.arg1()), f.apply(x.arg2(), y.arg2()));
  }

  static IExpr negate(IExpr x) {
    return mapParts(x, F::Negate);
  }

  static IExpr plus(IExpr a, IExpr b) {
    return mapParts(a, b, F::Plus);
  }

  static IExpr times(IExpr a, IExpr b) {
    if (!isComplex(b)) {
      return mapParts(a, x -> F.Times(x, b));
    }
    if (!isComplex(a)) {
      return mapParts(b, y -> F.Times(a, y));
    }
    IAST x = (IAST) a;
    IAST y = (IAST) b;
    return of(F.Subtract(F.Times(x.arg1(), y.arg1()), F.Times(x.arg2(), y.arg2())),
        F.Plus(F.Times(x.arg1(), y.arg2()), F.Times(x.arg2(), y.arg1())));
  }

  static IExpr inverse(IExpr x) {
    if (!isComplex(x)) {
      return F.Power(x, F.CN1);
    }
    IExpr factor = F.Power(squaredNorm((IAST) x), F.CN1);
    return of(F.Times(x.first(), factor), F.Times(F.CN1, x.second(), factor));
  }

  private static IExpr squaredNorm(IAST x) {
    return F.Plus(F.Sqr(x.arg1()), F.Sqr(x.arg2()));
  }

  static IExpr power(IExpr base, IExpr exponent) {
    if (!isComplex(base) && !isComplex(exponent)) {
      return F.Power(base, exponent);
    }
    int n = exponent.toIntDefault();
    if (n >= -MAX_FACTORS && n <= MAX_FACTORS) {
      IExpr result = F.C1;
      for (int i = 0; i < Math.abs(n); i++) {
        result = i == 0 ? base : times(result, base);
      }
      return complex(n < 0 ? inverse(result) : result);
    }
    IAST x = complex(base);
    IAST y = complex(exponent);
    IExpr logarithm = F.Times(F.C1D2, F.Log(squaredNorm(x)));
    IExpr angle = F.ArcTan(x.arg1(), x.arg2());
    IExpr re = F.Subtract(F.Times(logarithm, y.arg1()), F.Times(angle, y.arg2()));
    IExpr im = F.Plus(F.Times(logarithm, y.arg2()), F.Times(angle, y.arg1()));
    return of(F.Times(F.Exp(re), F.Cos(im)), F.Times(F.Exp(re), F.Sin(im)));
  }

  /** The largest exponent for which a power is written as a product. */
  private static final int MAX_FACTORS = 4;

  /** Compare two values, of which at least one is complex. */
  static IExpr compare(IExpr a, IExpr b, boolean isEqual) {
    IAST x = complex(a);
    IAST y = complex(b);
    return isEqual ? F.And(F.Equal(x.arg1(), y.arg1()), F.Equal(x.arg2(), y.arg2()))
        : F.Or(F.Unequal(x.arg1(), y.arg1()), F.Unequal(x.arg2(), y.arg2()));
  }
}
