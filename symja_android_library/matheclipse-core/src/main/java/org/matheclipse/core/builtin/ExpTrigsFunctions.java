package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import static org.matheclipse.core.expression.F.ArcCot;
import static org.matheclipse.core.expression.F.ArcCoth;
import static org.matheclipse.core.expression.F.ArcCsc;
import static org.matheclipse.core.expression.F.ArcCsch;
import static org.matheclipse.core.expression.F.ArcSin;
import static org.matheclipse.core.expression.F.ArcSinh;
import static org.matheclipse.core.expression.F.ArcTan;
import static org.matheclipse.core.expression.F.ArcTanh;
import static org.matheclipse.core.expression.F.CD1;
import static org.matheclipse.core.expression.F.CI;
import static org.matheclipse.core.expression.F.CNI;
import static org.matheclipse.core.expression.F.Cos;
import static org.matheclipse.core.expression.F.Cosh;
import static org.matheclipse.core.expression.F.Cot;
import static org.matheclipse.core.expression.F.Coth;
import static org.matheclipse.core.expression.F.Csc;
import static org.matheclipse.core.expression.F.Csch;
import static org.matheclipse.core.expression.F.Negate;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Sec;
import static org.matheclipse.core.expression.F.Sech;
import static org.matheclipse.core.expression.F.Sin;
import static org.matheclipse.core.expression.F.Sinc;
import static org.matheclipse.core.expression.F.Sinh;
import static org.matheclipse.core.expression.F.Tan;
import static org.matheclipse.core.expression.F.Tanh;
import static org.matheclipse.core.expression.F.Times;
import static org.matheclipse.core.expression.F.num;
import static org.matheclipse.core.expression.S.Pi;
import java.util.function.DoubleUnaryOperator;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatArithmeticException;
import org.apfloat.ApfloatMath;
import org.apfloat.Apint;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.matheclipse.external.apfloat.ApcomplexTrigMath;
import org.matheclipse.external.apfloat.ApfloatFunctions;
import org.matheclipse.external.apfloat.ApfloatTrigMath;
import org.hipparchus.complex.Complex;
import org.hipparchus.util.FastMath;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.PrecisionLoss;
import org.matheclipse.core.eval.SignificanceArithmetic;
import org.matheclipse.core.eval.MachineUnderflow;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractArg1;
import org.matheclipse.core.eval.interfaces.AbstractArg12;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractTrigArg1;
import org.matheclipse.core.eval.interfaces.IFunctionExpand;
import org.matheclipse.core.eval.interfaces.INumeric;
import org.matheclipse.core.eval.interfaces.IReciprocalTrigonometricFunction;
import org.matheclipse.core.eval.interfaces.IRewrite;
import org.matheclipse.core.eval.interfaces.ITrigonometricFunction;
import org.matheclipse.core.eval.util.AbstractAssumptions;
import org.matheclipse.core.expression.AbstractIntegerSym;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.CMath;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.IntervalSym;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatSignificance;

public class ExpTrigsFunctions {
  /**
   * Beyond this argument <code>Sinh</code> and <code>Cosh</code> have more digits before the radix
   * point than the exponent of an arbitrary precision number of machine precision can count: the
   * result is <code>Overflow()</code>, as it is for <code>Exp</code>.
   */
  private static final double HYPERBOLIC_OVERFLOW = 4.0e9;

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.AnglePath.setEvaluator(new AnglePath());
      S.AngleVector.setEvaluator(new AngleVector());
      S.ArcCos.setEvaluator(new ArcCos());
      S.ArcCosh.setEvaluator(new ArcCosh());
      S.ArcCot.setEvaluator(new ArcCot());
      S.ArcCoth.setEvaluator(new ArcCoth());
      S.ArcCsc.setEvaluator(new ArcCsc());
      S.ArcCsch.setEvaluator(new ArcCsch());
      S.ArcSec.setEvaluator(new ArcSec());
      S.ArcSech.setEvaluator(new ArcSech());
      S.ArcSin.setEvaluator(new ArcSin());
      S.ArcSinh.setEvaluator(new ArcSinh());
      S.ArcTan.setEvaluator(new ArcTan());
      S.ArcTanh.setEvaluator(new ArcTanh());
      S.Cos.setEvaluator(new Cos());
      S.Cosh.setEvaluator(new Cosh());
      S.Cot.setEvaluator(new Cot());
      S.Coth.setEvaluator(new Coth());
      S.Csc.setEvaluator(new Csc());
      S.Csch.setEvaluator(new Csch());
      S.Exp.setEvaluator(new Exp());
      S.Gudermannian.setEvaluator(new Gudermannian());
      S.Haversine.setEvaluator(new Haversine());
      S.InverseGudermannian.setEvaluator(new InverseGudermannian());
      S.InverseHaversine.setEvaluator(new InverseHaversine());
      S.LambertW.setEvaluator(new LambertW());
      S.Log.setEvaluator(new Log());
      S.LogisticSigmoid.setEvaluator(new LogisticSigmoid());
      S.Log10.setEvaluator(new Log10());
      S.Log2.setEvaluator(new Log2());
      S.Sec.setEvaluator(new Sec());
      S.Sech.setEvaluator(new Sech());
      S.Sin.setEvaluator(new Sin());
      S.Sinc.setEvaluator(new Sinc());
      S.Sinh.setEvaluator(new Sinh());
      S.Tan.setEvaluator(new Tan());
      S.Tanh.setEvaluator(new Tanh());

    }
  }

  /**
   * The shift of <code>head(plus)</code> for <code>head</code> one of
   * <code>Cos, Sin, Sec, Csc</code> by the integer multiples of <code>Pi/2</code> in the sum
   * <code>plus</code>, whose coefficients add up to <code>k</code>.
   * <ul>
   * <li>if the parity of <code>k</code> is unknown the function stays unevaluated, even if some of
   * the multiples could be removed: <code>Refine(Cos(x+n*Pi+m*Pi/2),
   * Element(n,Integers)&amp;&amp;Element(m,Integers))</code> stays unevaluated;</li>
   * <li>several multiples are removed at once as <code>I^k</code>:
   * <code>Refine(Cos(x+n*Pi+m*Pi), ...)</code> gives <code>I^(2*m+2*n)*Cos(x)</code> and
   * <code>Refine(Cos(x+n*Pi+m*Pi/2), Element(n,Integers)&amp;&amp;Element((m-1)/2,Integers))</code>
   * gives <code>-I^(-1+m+2*n)*Sin(x)</code>.</li>
   * </ul>
   *
   * @param plus a <code>Plus(...)</code> expression
   * @param head <code>Cos, Sin, Sec</code> or <code>Csc</code>
   * @return {@link F#NIL} if the function stays unevaluated, <code>null</code> if a single multiple
   *         is removed by the caller as <code>(-1)^k</code>, otherwise the shifted function
   */
  private static @AllowNIL IExpr piHalfShift(IAST plus, ISymbol head, EvalEngine engine) {
    IASTAppendable k = F.PlusAlloc(plus.argSize());
    IASTAppendable rest = F.PlusAlloc(plus.argSize());
    // the parity of k is the sum of the parities of its terms
    boolean odd = false;
    boolean unknownParity = false;
    for (int i = 1; i < plus.size(); i++) {
      IExpr term = plus.get(i);
      if (!term.isFree(S.Pi, false)) {
        IExpr c = engine.evaluate(F.Times(F.C2, term, F.Power(S.Pi, F.CN1)));
        if (c.isFree(S.Pi, true)) {
          if (org.matheclipse.core.sympy.assumptions.Refine.isEven(c, engine)) {
            k.append(c);
            continue;
          }
          if (org.matheclipse.core.sympy.assumptions.Refine.isOdd(c, engine)) {
            k.append(c);
            odd = !odd;
            continue;
          }
          if (c.isIntegerResult()) {
            k.append(c);
            unknownParity = true;
            continue;
          }
        }
      }
      rest.append(term);
    }
    if (unknownParity) {
      return F.NIL;
    }
    IExpr sum = engine.evaluate(k.oneIdentity0());
    boolean even = !odd;
    if (k.argSize() < 2) {
      return null;
    }
    IExpr x = rest.oneIdentity0();
    if (even) {
      // f(x + k*Pi/2) == (-1)^(k/2)*f(x) == I^k*f(x)
      return F.Times(F.Power(F.CI, sum), F.unaryAST1(head, x));
    }
    if (head == S.Cos) {
      // Cos(x + k*Pi/2) == -I^(k-1)*Sin(x) for odd k
      return F.Times(F.CN1, F.Power(F.CI, F.Plus(F.CN1, sum)), F.Sin(x));
    }
    if (head == S.Sin) {
      // Sin(x + k*Pi/2) == I^(k-1)*Cos(x) for odd k
      return F.Times(F.Power(F.CI, F.Plus(F.CN1, sum)), F.Cos(x));
    }
    return null;
  }

  private static final class AnglePath extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr arg1 = ast.arg1();
        if (arg1.isList()) {
          IAST list = (IAST) arg1;
          if (!arg1.isListOfLists()) {
            IASTMutable list2 = list.copyAppendable();
            for (int i = 1; i < list.size(); i++) {
              list2.set(i, F.list(F.C1, list.get(i)));
            }
            return anglePath(F.C0, F.C0, F.C0, list2, engine);
          } else if (list.forAll(e -> e.isList2())) {
            return anglePath(F.C0, F.C0, F.C0, list, engine);
          }
        }
      } else if (ast.isAST2()) {
        IExpr arg1 = ast.first();
        IExpr arg2 = ast.arg2();
        if (!arg1.isList() && !arg1.isAssociation() && arg2.isList()) {
          // the start angle t0 at the origin {0, 0}
          arg1 = F.list(F.list(F.C0, F.C0), arg1);
        }
        if (arg1.isList2()) {
          // {{x, y}, t0} or the start point {x, y} with the angle 0
          final boolean withAngle = arg1.first().isList2();
          if (withAngle || !(arg1.first().isList() || arg1.second().isList())) {
            IAST list2 = withAngle ? (IAST) arg1.first() : (IAST) arg1;

            IExpr x = list2.arg1();
            IExpr y = list2.arg2();
            IExpr t0 = withAngle ? arg1.second() : F.C0;
            if (arg2.isList()) {
              IAST list = (IAST) arg2;
              if (!list.isListOfLists()) {
                IASTMutable vector = list.copyAppendable();
                for (int i = 1; i < list.size(); i++) {
                  vector.set(i, F.list(F.C1, list.get(i)));
                }
                return anglePath(x, y, t0, vector, engine);
              } else if (list.forAll(e -> e.isList2())) {
                return anglePath(x, y, t0, list, engine);
              }
            }
          }
        }

      }
      return F.NIL;

    }

    /**
     * <code>AnglePath({{x, y},t0}, {{r1,t1}, {r2, t2}, {r3, t3}, ..., {rn, tn}})</code>
     * <p>
     * Returns:
     * <code>{{x, y}, {x + r1*Cos(t0 + t1), y + r1*Sin(t0 + t1)}, {x + r1*Cos(t0 + t1) + r2*Cos(t0 + t1 + t2), y + r1*Sin(t0 + t1) + r2*Sin(t0 + t1 + t2)},...}</code>
     * 
     * <p>
     * The angle and the point are accumulated step by step, each from the one before, so that a
     * long path takes time linear in its length; the sums of all earlier steps are not built again
     * for every point.
     *
     * @param x
     * @param y
     * @param t0
     * @param list
     * @return
     */
    private static IExpr anglePath(IExpr x, IExpr y, IExpr t0, IAST list, EvalEngine engine) {
      if (list.argSize() >= MACHINE_PATH_LENGTH) {
        IExpr machinePath = machineAnglePath(x, y, t0, list, engine);
        if (machinePath.isPresent()) {
          return machinePath;
        }
      }
      IASTAppendable resultList = F.ListAlloc(list.size());
      resultList.append(F.List(x, y));
      IExpr angle = t0;
      IExpr px = x;
      IExpr py = y;
      for (int i = 1; i < list.size(); i++) {
        engine.checkTimeLimit();
        IExpr r = list.get(i).first();
        angle = engine.evaluate(F.Plus(angle, list.get(i).second()));
        px = engine.evaluate(F.Plus(px, F.Times(r, F.Cos(angle))));
        py = engine.evaluate(F.Plus(py, F.Times(r, F.Sin(angle))));
        resultList.append(F.List(px, py));
      }
      return resultList;
    }

    /** The number of steps from which a path of numeric steps is computed in machine numbers. */
    private static final int MACHINE_PATH_LENGTH = 100;

    /**
     * A path of at least {@link #MACHINE_PATH_LENGTH} steps whose start, angle, lengths and turns
     * are all real numeric values, computed in machine numbers even from exact or
     * arbitrary-precision values.
     *
     * @return {@link F#NIL} if a value isn't a real machine-size number
     */
    private static @AllowNIL IExpr machineAnglePath(IExpr x, IExpr y, IExpr t0, IAST list,
        EvalEngine engine) {
      final int n = list.argSize();
      final double[] values = new double[2 * n + 3];
      values[0] = machineValue(x, engine);
      values[1] = machineValue(y, engine);
      values[2] = machineValue(t0, engine);
      for (int i = 1; i <= n; i++) {
        values[2 * i + 1] = machineValue(list.get(i).first(), engine);
        values[2 * i + 2] = machineValue(list.get(i).second(), engine);
      }
      for (double value : values) {
        if (!Double.isFinite(value)) {
          return F.NIL;
        }
      }
      IASTAppendable resultList = F.ListAlloc(n + 1);
      double px = values[0];
      double py = values[1];
      double angle = values[2];
      resultList.append(F.List(F.num(px), F.num(py)));
      for (int i = 1; i <= n; i++) {
        final double r = values[2 * i + 1];
        angle += values[2 * i + 2];
        px += r * Math.cos(angle);
        py += r * Math.sin(angle);
        resultList.append(F.List(F.num(px), F.num(py)));
      }
      return resultList;
    }

    /**
     * The machine number of a real numeric value, <code>NaN</code> if it has none.
     */
    private static double machineValue(IExpr value, EvalEngine engine) {
      if (!value.isNumericFunction(true)) {
        return Double.NaN;
      }
      IExpr number = engine.evalN(value);
      return number.isReal() ? number.evalf() : Double.NaN;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      // don't set NUMERICFUNCTION
    }
  }

  private static final class AngleVector extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.first();
      IExpr phi;
      if (ast.isAST2()) {
        IExpr arg2 = ast.second();

        if (arg1.isList2()) {
          IExpr x = arg1.first();
          IExpr y = arg1.second();
          if (arg2.isList2()) {
            // AngleVector({x_, y_}, {r_, phi_}) := {x + r * Cos(phi), y + r * Sin(phi)}
            IExpr r = arg2.first();
            phi = arg2.second();
            return F.list(F.Plus(x, F.Times(r, F.Cos(phi))), F.Plus(y, F.Times(r, F.Sin(phi))));
          } else {
            phi = arg2;
          }
          // AngleVector({x_, y_}, phi_) := {x + Cos(phi), y + Sin(phi)}
          return F.list(F.Plus(x, F.Cos(phi)), F.Plus(y, F.Sin(phi)));
        }
        return F.NIL;
      }

      if (arg1.isList2()) {
        // AngleVector({r_, phi_}) := {r * Cos(phi), r * Sin(phi)}
        IExpr r = ((IAST) arg1).arg1();
        phi = ((IAST) arg1).arg2();
        return F.list(F.Times(r, F.Cos(phi)), F.Times(r, F.Sin(phi)));
      } else {
        phi = arg1;
      }
      // AngleVector(phi_) := {Cos(phi), Sin(phi)}
      return F.list(F.Cos(phi), F.Sin(phi));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      // don't set NUMERICFUNCTION
    }
  }

  /**
   * The value of <code>ArcSin(x)/Pi</code> for the four numbers
   * <code>x = (&#177;1 &#177; Sqrt(5))/4</code>, also multiplied out, like
   * <code>1/4+Sqrt(5)/4 == Sin(3/10*Pi)</code>.
   *
   * @return <code>null</code> for any other argument
   */
  private static IFraction arcSinOfFifthRoots(IExpr x) {
    if (x.isTimes() && x.argSize() == 2 && x.second().isPlus2()
        && (x.first().equals(F.C1D4) || x.first().equals(F.CN1D4))) {
      // 1/4*(1+Sqrt(5))
      final IExpr one = x.second().first();
      final IExpr root = x.second().second();
      final boolean negativeRoot = root.isTimes() && root.argSize() == 2 && root.first().isMinusOne();
      final IExpr sqrt = negativeRoot ? root.second() : root;
      if ((!one.isOne() && !one.isMinusOne()) || !sqrt.isSqrt() || !sqrt.base().equals(F.C5)) {
        return null;
      }
      final int sign = x.first().isNegative() != negativeRoot ? -1 : 1;
      return F.QQ(sign * (one.isMinusOne() == negativeRoot ? 3 : 1), 10);
    }
    if (!x.isPlus2() || !x.first().isFraction() || !x.second().isTimes()) {
      return null;
    }
    final IAST product = (IAST) x.second();
    if (product.argSize() != 2 || !product.arg1().isFraction() || !product.arg2().isSqrt()
        || !product.arg2().base().equals(F.C5)) {
      return null;
    }
    final IExpr r = x.first();
    final IExpr s = product.arg1();
    if ((!r.equals(F.C1D4) && !r.equals(F.CN1D4)) || (!s.equals(F.C1D4) && !s.equals(F.CN1D4))) {
      return null;
    }
    return F.QQ(s.isNegative() ? (r.equals(s) ? -3 : -1) : (r.equals(s) ? 3 : 1), 10);
  }

  /**
   * Arccosine
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_trigonometric functions" >
   * Inverse_trigonometric functions</a>
   */
  // CPD-OFF closed-form tables per function
  private static final class ArcCos extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.greaterEqual(F.CN1).isTrue() && x.lessEqual(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public double applyAsDouble(double operand) {
      return Math.acos(operand);
      // CPD-ON
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return F.complexNum(ApcomplexMath.acos(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      if (arg1.compareTo(Apfloat.ONE) == 1 || arg1.compareTo(new Apint(-1)) == -1) {
        return F.complexNum(ApcomplexMath.acos(new Apcomplex(arg1)));
      }
      return F.num(
          ApfloatFunctions.inverseCircular(arg1, true, EvalEngine.getApfloat(arg1.precision())));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      // a zero imaginary part takes the side of the cut of the real number there
      return F.complexNum(arg1).acos();
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      return F.num(arg1).acos();
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.acos(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      IFraction turns = arcSinOfFifthRoots(arg1);
      if (turns != null) {
        return F.Times(F.Subtract(F.C1D2, turns), S.Pi);
      }
      // don't check negative argument here - doesn't work with Rubi/MMA pattern matching
      // IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1, false);
      // if (negExpr.isPresent()) {
      // return Subtract( Pi , F.ArcCos(negExpr));
      // }

      if (arg1.isCos() && arg1.first().isPositive()) {
        // ArcCos(Cos(z))
        return arcCosCos(arg1);
      }
      if (arg1.isCos()) {
        // ArcCos(Cos(z)) == z /; 0 <= z <= Pi, with the interval taken from the assumptions
        final IExpr z = arg1.first();
        if (!z.isNumericFunction(true) && z.isRealResult()
            && AbstractAssumptions.assumeGreaterEqual(z, F.C0)
            && AbstractAssumptions.assumeLessEqual(z, S.Pi)) {
          return z;
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.arccos((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.arccos((IAST) arg1);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      // CPD-OFF closed-form tables per function
      return ast.argSize() == 1 ? ast.arg1().acos() : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ Pi/2 + I*Log(I*arg1 + Sqrt(1 - arg1^2)) $]
      F.Plus(F.CPiHalf,
          F.Times(F.CI, F.Log(F.Plus(F.Times(F.CI, arg1), F.Sqrt(F.Subtract(F.C1, F.Sqr(arg1))))))); // $$;
          // CPD-ON
    }
  }

  /**
   * <code>Log(z + Sqrt(z - 1)*Sqrt(z + 1))</code>, the principal branch of <code>ArcCosh(z)</code>.
   * <code>Sqrt(z^2 - 1)</code> would pick the wrong branch for <code>Re(z) < 0</code>.
   */
  /**
   * <code>ArcSinh(z) == Log(z + Sqrt(z^2 + 1))</code>, the principal value. The function is odd,
   * and is evaluated in the right half plane and on the upper imaginary axis, where the two terms
   * of the sum don't cancel and no signed zero decides the side of the cuts.
   */
  private static Complex arcSinh(Complex z) {
    double re = z.getReal();
    double im = z.getImaginary();
    boolean negate = re < 0.0 || (re == 0.0 && im < 0.0);
    if (negate) {
      re = -re;
      im = -im;
    }
    if (re == 0.0 && im <= 1.0) {
      // ArcSinh(I*y) == I*ArcSin(y) between the branch points: the logarithm below has modulus 1,
      // but would leave a rounding error in its real part
      Complex result = new Complex(0.0, Math.asin(im));
      return negate ? result.negate() : result;
    }
    // z^2 + 1
    Complex square = new Complex(re * re - im * im + 1.0, re == 0.0 || im == 0.0 ? 0.0 : 2.0 * re * im);
    Complex result = new Complex(re == 0.0 ? 0.0 : re, im == 0.0 ? 0.0 : im).add(square.sqrt()).log();
    return negate ? result.negate() : result;
  }

  private static Complex arcCosh(Complex z) {
    return z.add(z.subtract(Complex.ONE).sqrt().multiply(z.add(Complex.ONE).sqrt())).log();
  }

  /**
   * <code>ArcCosh(x)</code> for real <code>x</code>, split at the branch points so that no signed
   * zero of a complex intermediate decides the side of the cut.
   */
  private static IExpr arcCoshReal(double x) {
    if (x >= 1.0) {
      return F.num(FastMath.acosh(x));
    }
    if (x >= -1.0) {
      return F.complexNum(0.0, Math.acos(x));
    }
    return F.complexNum(FastMath.acosh(-x), Math.PI);
  }

  private static IExpr arcCoshReal(Apfloat x) {
    Apfloat one = new Apfloat(1, x.precision());
    if (x.compareTo(one) >= 0) {
      return F.num(ApfloatMath.acosh(x));
    }
    if (x.compareTo(one.negate()) >= 0) {
      return F.complexNum(Apfloat.ZERO, ApfloatMath.acos(x));
    }
    return F.complexNum(ApfloatMath.acosh(x.negate()), ApfloatMath.pi(x.precision()));
  }

  /**
   * Inverse hyperbolic cosine
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_hyperbolic_function">Inverse hyperbolic
   * functions</a>
   */
  private static final class ArcCosh extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.greaterEqual(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public double applyAsDouble(double operand) {
      return FastMath.acosh(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return F.complexNum(ApfloatFunctions.arcCosh(arg1));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      if (arg1.getImaginary() == 0.0) {
        // the value of the real number: on the segment (-1,1) the complex formula leaves rounding
        // noise in the real part
        return e1DblArg(arg1.getReal());
      }
      return F.complexNum(arcCosh(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return arcCoshReal(arg1);
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      return arcCoshReal(arg1);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return FastMath.acosh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInterval()) {
        return IntervalSym.arccosh((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.arccosh((IAST) arg1);
      }
      // CPD-OFF closed-form tables per function
      if (arg1.isCosh() && arg1.first().isNonNegativeResult()) {
        // Cosh is one-to-one on the non-negative numbers
        return arg1.first();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ Log(arg1 + Sqrt(-1 + arg1)*Sqrt(1 + arg1)) $]
      F.Log(F.Plus(arg1, F.Times(F.Sqrt(F.Plus(F.CN1, arg1)), F.Sqrt(F.Plus(F.C1, arg1))))); // $$;
      // CPD-ON
    }
  }

  /**
   * Arccotangent
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_trigonometric functions" >
   * Inverse_trigonometric functions</a>
   */
  private static final class ArcCot extends AbstractTrigArg1
      implements IRewrite, DoubleUnaryOperator {

    @Override
    public double applyAsDouble(double operand) {
      if (operand == 0.0) {
        // Pi / 2
        return Math.PI / 2.0;
      }
      return Math.atan(1 / operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).acot();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).acot();
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      final double y = arg1.getImaginary();
      if (arg1.getReal() == 0.0 && y != 0.0 && Math.abs(y) != 1.0) {
        // ArcCot(I*y): -I*ArcCoth(y) off the branch cut, -I*ArcTanh(y) -+ Pi/2 on it; without
        // the rounding errors of the logarithms below
        if (Math.abs(y) > 1.0) {
          // ArcCoth(y) == Log1p(2/(y-1))/2 for y > 1, without the rounding error of 1/y
          final double arcCoth = 0.5 * FastMath.log1p(2.0 / (Math.abs(y) - 1.0));
          return F.complexNum(0.0, y > 0.0 ? -arcCoth : arcCoth);
        }
        return F.complexNum(y > 0.0 ? -Math.PI / 2.0 : Math.PI / 2.0, -FastMath.atanh(y));
      }
      // I/arg1
      Complex c = Complex.I.divide(arg1);

      // (I/2) (Log(1 - I/arg1) - Log(1 + I/arg1))
      Complex result = Complex.I.divide(new Complex(2.0))
          .multiply(Complex.ONE.subtract(c).log().subtract(Complex.ONE.add(c).log()));
      return F.complexNum(result);
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (arg1 == 0.0) {
        // Pi / 2
        return F.num(Math.PI / 2.0);
      }
      return F.num(Math.atan(1 / arg1));
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Plus(Negate(ArcCot(negExpr)));
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      if (imPart.isPresent()) {
        return F.Times(F.CNI, F.ArcCoth(imPart));
      }
      if (arg1.isAST(S.Cot, 2)) {
        // ArcCot(Cot(z)) == ArcTan(Tan(z))
        IExpr temp = arcTanArcCotOfTrig(arg1);
        if (temp.isPresent()) {
          return temp;
        }
      }

      if (arg1.isInterval()) {
        return IntervalSym.arccot((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.arccot((IAST) arg1);
      }
      return F.NIL;
    // CPD-OFF closed-form tables per function
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ (1/2)*I*Log(1 - I/arg1) - (1/2)*I*Log(1 + I/arg1) $]
      F.Plus(F.Times(F.C1D2, F.CI, F.Log(F.Plus(F.C1, F.Times(F.CNI, F.Power(arg1, F.CN1))))),
      // CPD-ON
          F.Times(F.CN1D2, F.CI, F.Log(F.Plus(F.C1, F.Times(F.CI, F.Power(arg1, F.CN1)))))); // $$;
    }
  }

  /**
   * Arccotangent hyperbolic
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_hyperbolic_function">Inverse hyperbolic
   * functions</a>
   */
  private static final class ArcCoth extends AbstractTrigArg1
      implements IRewrite, DoubleUnaryOperator {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.lessEqual(F.CN1).isTrue() || x.greaterEqual(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public double applyAsDouble(double operand) {
      if (operand == 0.0 || Math.abs(operand) == 1.0) {
        return Double.NaN;
      }
      double c = 1.0 / operand;
      if (Math.abs(operand) > 1.0) {
        // ArcTanh(1/x) is rounded once, the difference of two logarithms twice
        return FastMath.atanh(c);
      }
      return (Math.log(1.0 + c) - Math.log(1.0 - c)) / 2.0;
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).acoth();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).acoth();
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      if (arg1.getImaginary() == 0.0 && Math.abs(arg1.getReal()) == 1.0) {
        // like the real machine number: a rounding of a value on either side of the pole
        return S.Indeterminate;
      }
      // 1/arg1
      Complex c = arg1.reciprocal();

      // (1/2) (Log(1 + 1/arg1) - Log(1 - 1/arg1))
      Complex result = new Complex(0.5)
          .multiply(Complex.ONE.add(c).log().subtract(Complex.ONE.subtract(c).log()));
      return F.complexNum(result);
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (arg1 == 0.0) {
        // I*Pi / 2
        return F.complexNum(new Complex(0.0, Math.PI).divide(new Complex(2.0)));
      }
      if (Math.abs(arg1) == 1.0) {
        // the machine number may be the rounding of a value on either side of the pole
        return S.Indeterminate;
      }
      double c = 1.0 / arg1;
      double val = Math.abs(arg1) > 1.0 ? FastMath.atanh(c)
          : (Math.log(1.0 + c) - Math.log(1.0 - c)) / 2.0;
      if (Double.isNaN(val)) {
        return e1ComplexArg(new Complex(arg1));
      }
      return F.num(val);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInterval()) {
        return IntervalSym.ofReciprocal(S.ArcTanh, (IAST) arg1, engine);
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(ArcCoth(negExpr));
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      if (imPart.isPresent()) {
        return F.Times(F.CNI, F.ArcCot(imPart));
      }
      // CPD-OFF closed-form tables per function
      if (arg1.isAST(S.Coth, 2) && arg1.first().isRealResult()) {
        return arg1.first();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ (-(1/2))*Log(1 - 1/arg1) + (1/2)*Log(1 + 1/arg1) $]
      F.Plus(F.Times(F.CN1D2, F.Log(F.Subtract(F.C1, F.Power(arg1, F.CN1)))),
      // CPD-ON
          F.Times(F.C1D2, F.Log(F.Plus(F.C1, F.Power(arg1, F.CN1))))); // $$;
    }
  }

  /**
   * Inverse cosecant
   *
   * <p>
   * See <a href="https://en.wikipedia.org/wiki/Inverse_trigonometric_functions">Inverse
   * trigonometric functions</a>
   */
  // CPD-OFF closed-form tables per function
  private static final class ArcCsc extends AbstractTrigArg1 implements IRewrite {
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.lessEqual(F.CN1).isTrue() || x.greaterEqual(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      if (arg1.getImaginary() == 0.0) {
        // the side of the cut of ArcCsc(0.5); see ArcSin
        return e1DblArg(arg1.getReal());
      }
      return F.complexNum(Complex.ONE.divide(arg1).asin());
      // CPD-ON
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (arg1 == 0.0) {
        return F.CComplexInfinity;
      }
      if (arg1 > -1.0 && arg1 < 1.0) {
        // the same branch as ArcSin(1/arg1)
        return F.num(1 / arg1).asin();
      }
      return F.num(Math.asin(1 / arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).acsc();
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).acsc();
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInterval()) {
        return IntervalSym.ofReciprocal(S.ArcSin, (IAST) arg1, engine);
      }
      IExpr imPart = AbstractFunctionEvaluator.getComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CNI, F.ArcCsch(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(ArcCsc(negExpr));
      }
      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Times(F.CNI, F.ArcCsch(imPart));
      // }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ (-I)*Log(Sqrt(1 - 1/arg1^2) + I/arg1) $]
      F.Times(F.CNI, F.Log(F.Plus(F.Sqrt(F.Subtract(F.C1, F.Power(arg1, F.CN2))),
          F.Times(F.CI, F.Power(arg1, F.CN1))))); // $$;
    }
  }

  /**
   * Inverse hyperbolic cosecant
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_hyperbolic_function">Inverse hyperbolic
   * functions</a>
   */
  private static final class ArcCsch extends AbstractTrigArg1 implements IRewrite {
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.isNegativeResult() || x.isPositiveResult();
      }
      return false;
    }

    @Override
    public IExpr e1DblArg(final double d) {
      if (d == 0.0) {
        return F.CComplexInfinity;
      }
      // ArcSinh(1/d), odd
      double a = Math.abs(d);
      double value;
      if (a < 1.0) {
        // Log((1+Sqrt(1+d^2))/d), with the logarithm of a small d apart: 1/d may overflow
        value = Math.log1p(Math.sqrt(1 + a * a)) - Math.log(a);
      } else {
        // ArcSinh(y) = Log1p(y+y^2/(1+Sqrt(1+y^2))) for the small y = 1/d
        double y = 1.0 / a;
        value = Math.log1p(y + y * y / (1.0 + Math.sqrt(1.0 + y * y)));
      }
      return F.num(d < 0 ? -value : value);
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      if (arg1.equals(Complex.ZERO)) {
        return F.CComplexInfinity;
      }
      return F.complexNum(arcSinh(Complex.ONE.divide(arg1)));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).acsch();
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      if (arg1.real().signum() == 0 && ApfloatMath.abs(arg1.imag()).compareTo(Apfloat.ONE) >= 0) {
        // ArcCsch(I*y) == -I*ArcSin(1/y) for |y| >= 1, without a rounding error in the real part
        return F.complexNum(
            new Apcomplex(Apfloat.ZERO, ApfloatMath.asin(Apfloat.ONE.divide(arg1.imag())).negate()));
      }
      return ApcomplexNum.valueOf(arg1).acsch();
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInterval()) {
        return IntervalSym.ofReciprocal(S.ArcSinh, (IAST) arg1, engine);
      }
      IExpr imPart = AbstractFunctionEvaluator.getComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CNI, F.ArcCsc(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(ArcCsch(negExpr));
      }
      // CPD-OFF closed-form tables per function
      if (arg1.isAST(S.Csch, 2) && arg1.first().isRealResult()) {
        return arg1.first();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ Log(Sqrt(1 + 1/arg1^2) + 1/arg1) $]
      F.Log(F.Plus(F.Sqrt(F.Plus(F.C1, F.Power(arg1, F.CN2))), F.Power(arg1, F.CN1))); // $$;
      // CPD-ON
    }
  }

  /**
   * Inverse hyperbolic secant
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_hyperbolic_function">Inverse hyperbolic
   * functions</a>
   */
  private static final class ArcSech extends AbstractTrigArg1 implements IRewrite {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.isNonNegative() && x.less(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public IExpr e1DblArg(final double d) {
      if (d == 0.0) {
        return S.Indeterminate;
      }
      return arcCoshReal(1.0 / d);
    }

    /**
     * <code>ArcCosh(1/z)</code>, the principal branch.
     */
    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      if (arg1.getImaginary() == 0.0 && arg1.getReal() != 0.0) {
        // a real argument: no rounding noise in the real part of the result
        IExpr result = arcCoshReal(1.0 / arg1.getReal());
        return result.isReal() ? F.complexNum(((IReal) result).evalf(), 0.0) : result;
      }
      return F.complexNum(arcCosh(Complex.ONE.divide(arg1)));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).asech();
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).asech();
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      // CPD-OFF closed-form tables per function
      if (arg1.isAST(S.Sech, 2) && arg1.first().isNonNegativeResult()) {
        // ArcSech(Sech(x)) == x /; x >= 0
        return arg1.first();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ Log(Sqrt(-1 + 1/arg1)*Sqrt(1 + 1/arg1) + 1/arg1) $]
      F.Log(F.Plus(F.Times(F.Sqrt(F.Plus(F.CN1, F.Power(arg1, F.CN1))),
      // CPD-ON
          F.Sqrt(F.Plus(F.C1, F.Power(arg1, F.CN1)))), F.Power(arg1, F.CN1))); // $$;
    }
  }

  // CPD-OFF closed-form tables per function
  private static final class ArcSec extends AbstractTrigArg1 implements IRewrite {
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.lessEqual(F.CN1).isTrue() || x.greaterEqual(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      if (arg1.getImaginary() == 0.0) {
        // the side of the cut of ArcSec(0.5); see ArcCos
        return e1DblArg(arg1.getReal());
      }
      if (arg1.getReal() == 0.0) {
        // ArcSec(I*y) == Pi/2 + I*ArcSinh(1/y), without the rounding errors of ArcCos(1/z)
        return F.complexNum(Math.PI / 2.0, FastMath.asinh(1.0 / arg1.getImaginary()));
      }
      return F.complexNum(Complex.ONE.divide(arg1).acos());
      // CPD-ON
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (arg1 == 0.0) {
        return F.CComplexInfinity;
      }
      if (arg1 > -1.0 && arg1 < 1.0) {
        // the same branch as ArcCos(1/arg1)
        return F.num(1 / arg1).acos();
      }
      return F.num(Math.acos(1 / arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).asec();
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).asec();
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInterval()) {
        return IntervalSym.ofReciprocal(S.ArcCos, (IAST) arg1, engine);
      }
      // CPD-OFF closed-form tables per function
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ Pi/2 + I*Log(Sqrt(1 - 1/arg1^2) + I/arg1) $]
      F.Plus(F.CPiHalf, F.Times(F.CI, F.Log(F.Plus(F.Sqrt(F.Subtract(F.C1, F.Power(arg1, F.CN2))),
          F.Times(F.CI, F.Power(arg1, F.CN1)))))); // $$;
          // CPD-ON
    }
  }

  /**
   * Arcsine
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_trigonometric functions" >
   * Inverse_trigonometric functions</a>
   */
  // CPD-OFF closed-form tables per function
  private static final class ArcSin extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.greaterEqual(F.CN1).isTrue() && x.lessEqual(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public double applyAsDouble(double operand) {
    // CPD-ON
      return Math.asin(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return F.complexNum(ApcomplexMath.asin(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      if (arg1.compareTo(Apfloat.ONE) == 1 || arg1.compareTo(new Apint(-1)) == -1) {
        return F.complexNum(ApcomplexMath.asin(new Apcomplex(arg1)));
      }
      return F.num(
          ApfloatFunctions.inverseCircular(arg1, false, EvalEngine.getApfloat(arg1.precision())));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      // Complex(2.0, 0.0) has the value of ArcSin(2.0), which the derivative 1/Sqrt(1-z^2)
      // continues, see ComplexNum.asin()
      return F.complexNum(arg1).asin();
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      // https://github.com/Hipparchus-Math/hipparchus/issues/128
      if (arg1 > 1.0) {
        return F.complexNum(Complex.valueOf(arg1, -0.0).asin());
      } else if (arg1 < -1.0) {
        return F.complexNum(Complex.valueOf(arg1, 0.0).asin());
      }
      return F.num(Math.asin(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.asin(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      IFraction turns = arcSinOfFifthRoots(arg1);
      if (turns != null) {
        return F.Times(turns, S.Pi);
      }
      IExpr imPart = AbstractFunctionEvaluator.getComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CI, F.ArcSinh(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(ArcSin(negExpr));
      }
      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Times(F.CI, F.ArcSinh(imPart));
      // }
      if (arg1.isSin() && arg1.first().isPositive()) {
        // ArcSin(Sin(z))
        return arcSinSin(arg1);
      }
      if (arg1.isSin()) {
        // ArcSin(Sin(z)) == z /; -Pi/2 <= z <= Pi/2, with the interval taken from the assumptions
        final IExpr z = arg1.first();
        if (!z.isNumericFunction(true) && z.isRealResult()
            && AbstractAssumptions.assumeGreaterEqual(z, F.CNPiHalf)
            && AbstractAssumptions.assumeLessEqual(z, F.CPiHalf)) {
          return z;
        }
      }

      if (arg1.isInterval()) {
        return IntervalSym.arcsin((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.arcsin((IAST) arg1);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      return ast.argSize() == 1 ? ast.arg1().asin() : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ -I*Log(I*arg1+Sqrt(1-arg1^2)) $]
      F.Times(F.CNI, F.Log(F.Plus(F.Times(F.CI, arg1), F.Sqrt(F.Subtract(F.C1, F.Sqr(arg1)))))); // $$;
    }
  }

  /**
   * Arcsin hyperbolic
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_hyperbolic_function">Inverse hyperbolic
   * functions</a>
   */
  private static final class ArcSinh extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {

    /**
     * The inverse hyperbolic sine of a <code>double</code> as
     * <code>Log1p(|x|+x^2/(1+Sqrt(1+x^2)))</code>, which is off by at most one unit in the last
     * place, where <code>FastMath.asinh()</code> is off by two for some arguments and by one for
     * <code>0.3</code>.
     */
    private static double asinh(double x) {
      final double ax = Math.abs(x);
      if (!(ax <= 1.0e8)) {
        // 1/(4*x^2) is below the last digit of Log(2*x); NaN and infinities pass through
        return Double.isFinite(x) ? Math.copySign(Math.log(ax) + Math.log(2.0), x)
            : FastMath.asinh(x);
      }
      return Math.copySign(Math.log1p(ax + ax * ax / (1.0 + Math.sqrt(1.0 + ax * ax))), x);
    }

    @Override
    public double applyAsDouble(double operand) {
      return asinh(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      if (arg1.real().signum() == 0 && ApfloatMath.abs(arg1.imag()).compareTo(Apfloat.ONE) <= 0) {
        // ArcSinh(I*y) == I*ArcSin(y) between the branch points, without a rounding error in the
        // real part
        return F.complexNum(new Apcomplex(Apfloat.ZERO, ApfloatMath.asin(arg1.imag())));
      }
      return F.complexNum(ApcomplexMath.asinh(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return F.num(ApfloatMath.asinh(arg1));
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      double val = asinh(arg1);
      return F.num(val);
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arcSinh(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return asinh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInterval()) {
        return IntervalSym.arcsinh((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.arcsinh((IAST) arg1);
      }
      IExpr imPart = AbstractFunctionEvaluator.getComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CI, F.ArcSin(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(ArcSinh(negExpr));
      }
      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Times(F.CI, F.ArcSin(imPart));
      // }
      // CPD-OFF closed-form tables per function
      if (arg1.isSinh() && arg1.first().isRealResult()) {
        // Sinh is one-to-one on the real numbers
        return arg1.first();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ Log(arg1 + Sqrt(1 + arg1^2)) $]
      // CPD-ON
      F.Log(F.Plus(arg1, F.Sqrt(F.Plus(F.C1, F.Sqr(arg1))))); // $$;
    }

  }

  /**
   * Arctangent
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_trigonometric functions" >
   * Inverse_trigonometric functions</a>
   */
  private static final class ArcTan extends AbstractArg12 implements INumeric, IRewrite {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 1) {
        return ast.arg1().isRealResult();
      } else if (ast.argSize() == 2) {
        IExpr plus = F.Plus(F.Sqr(ast.arg1()), F.Sqr(ast.arg2())).eval();
        return plus.isPositiveResult();
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr e1ObjArg(final IExpr arg1) {
      IExpr imPart = AbstractFunctionEvaluator.getComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CI, F.ArcTanh(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(ArcTan(negExpr));
      }
      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Times(F.CI, F.ArcTanh(imPart));
      // }
      if (arg1.isTan()) {
        // ArcTan(Tan(z))
        IExpr temp = arcTanArcCotOfTrig(arg1);
        if (temp.isPresent()) {
          return temp;
        }
      }

      if (arg1.isAST(S.Cot, 2) && arg1.first().isNumericFunction()
          && arg1.first().isRealResult()) {
        // ArcTan(Cot(z)) == Pi/2-z shifted into (-Pi/2, Pi/2)
        EvalEngine engine = EvalEngine.get();
        IExpr y = F.Subtract(F.CPiHalf, arg1.first());
        IExpr k = engine.evaluate(F.Round(F.Divide(y, S.Pi)));
        if (k.isInteger()) {
          return F.Subtract(y, F.Times(k, S.Pi));
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.arctan((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.arctan((IAST) arg1);
      }
      return F.NIL;
    }

    /**
     * Is <code>c</code> an exact real constant, not a number literal, which is zero: its numeric
     * value cannot be told from zero and its exact form is proven zero, see
     * {@link CompareUtil#numericSignOrExactZero(IExpr, EvalEngine)}.
     */
    private static boolean isProvenZeroConstant(IExpr c, EvalEngine engine) {
      if (c.isNumber() || !c.isNumericFunction(true) || !c.isFree(IExpr::isInexactNumber, false)) {
        return false;
      }
      return CompareUtil.numericSignOrExactZero(c, engine) == 0;
    }

    @Override
    public @AllowNIL IExpr e2ObjArg(IExpr x, IExpr y) {
      // an exact constant like 5+2*Sqrt(6)-(Sqrt(2)+Sqrt(3))^2 which is proven zero puts the point
      // on an axis; its numeric sign is noise. A tiny constant which isn't proven zero, like
      // Tanh(100)-1, keeps its sign.
      EvalEngine eng = EvalEngine.get();
      boolean xZero = isProvenZeroConstant(x, eng);
      boolean yZero = isProvenZeroConstant(y, eng);
      if (xZero || yZero) {
        return F.ArcTan(xZero ? F.C0 : x, yZero ? F.C0 : y);
      }
      // the two-argument form is the angle of the point (x,y), so only an *exact* zero puts the
      // point on an axis. F.isExactZero() is used instead of IExpr#isZero(), whose tolerance for
      // inexact numbers would collapse a tiny but perfectly ordinary point like
      // (3.0*10^-20, 4.0*10^-20) onto the origin and answer Indeterminate.
      if (F.isExactZero(x) && y.isRealResult()) {
        if (F.isExactZero(y)) {
          return S.Indeterminate;
        }
        if (y.isPositiveResult()) {
          return F.CPiHalf;
        }
        if (y.isNegativeResult()) {
          return F.CNPiHalf;
        }
        return F.NIL;
      }
      if (F.isExactZero(y) && x.isNumericFunction(true) && !F.isExactZero(x)) {
        return F.Times(F.Subtract(F.C1, x.unitStep()), S.Pi);
      }
      IExpr yUnitStep = y.unitStep();
      if (x.isNumericFunction(true) && yUnitStep.isInteger()) {
        if (x.re().isNegative()) {
          return F.Plus(F.ArcTan(F.Divide(y, x)),
              F.Times(F.Subtract(F.Times(F.C2, yUnitStep), F.C1), S.Pi));
        }
        IExpr argX = x.complexArg();
        // -Pi/2 < Arg(x) <= Pi/2
        if (argX.isPresent()
            && EvalEngine.get().evalTrue(F.And(F.Less(F.CNPiHalf, argX), F.LessEqual(argX, F.CPiHalf)))) {
          return F.ArcTan(F.Divide(y, x));
        }
      }
      if (x.isInfinite() && y.isNumericFunction(true) && y.isRealResult()) {
        // the direction of a point at an infinite abscissa is known for a finite real ordinate
        if (x.isInfinity()) {
          return F.C0;
        }
        if (x.isNegativeInfinity()) {
          return F.Times(F.Subtract(F.Times(F.C2, F.UnitStep(y)), F.C1), S.Pi);
        }
      }
      EvalEngine engine = EvalEngine.get();
      if (engine.isNumericMode()) {
        if (engine.isArbitraryMode()) {
          x = engine.evalN(x);
          y = engine.evalN(y);

          if (x.isReal() && y.isReal()) {
            // long precision = engine.getNumericPrecision();
            Apfloat xa = ((IReal) x).apfloatValue();
            Apfloat ya = ((IReal) y).apfloatValue();
            return F.num(engine.apfloatHelper().atan2(ya, xa));
          }
          if (x.isNumber() && y.isNumber()) {
            // long precision = engine.getNumericPrecision();
            x = ((INumber) x).apcomplexNumValue();
            y = ((INumber) y).apcomplexNumValue();
            return y.atan2(x);
          }
          return F.NIL;
        }
        double xd = x.evalfNaN();
        double yd = y.evalfNaN();
        if (Double.isNaN(xd) || Double.isNaN(yd)) {
          Complex xc = x.evalfc();
          Complex yc = y.evalfc();
          // the first argument of atan2 is y and the second is x.
          return F.complexNum(yc.atan2(xc));
        } else {
          // the first argument of atan2 is y and the second is x.
          return F.num(Math.atan2(yd, xd));
        }
      }
      return F.NIL;
    }

    @Override
    public IExpr e1DblArg(INum arg1) {
      return F.num(Math.atan(arg1.getRealPart()));
    }

    @Override
    public IExpr e1DblComArg(final IComplexNum val) {
      if (val instanceof ApcomplexNum) {
        return F.complexNum(ApcomplexMath.atan(((ApcomplexNum) val).apcomplexValue()));
      }
      ComplexNum z = (ComplexNum) val;
      if (z.isNaN()) {
        return S.Indeterminate;
      }

      // I/2*(Log(1-I*z)-Log(1+I*z)): the two logarithms, and not the logarithm of a quotient, are
      // the principal value on the cuts along the imaginary axis
      Complex c = z.complexValue();
      double re = c.getReal();
      double im = c.getImaginary();
      if (re != 0.0) {
        // off the cuts ArcTan(z) == -I*ArcTanh(I*z), which keeps its digits for a small z and
        // next to the branch points +-I
        Complex atanh = CMath.atanh(new Complex(-im, re));
        return F.complexNum(new Complex(atanh.getImaginary(), -atanh.getReal()));
      }
      // 1-I*z = (1+im) - I*re and 1+I*z = (1-im) + I*re, with a zero that has no sign
      Complex difference = new Complex(1.0 + im, re == 0.0 ? 0.0 : -re).log()
          .subtract(new Complex(1.0 - im, re == 0.0 ? 0.0 : re).log());
      return F.complexNum(new Complex(-0.5 * difference.getImaginary(), 0.5 * difference.getReal()));
    }

    @Override
    public IExpr e2DblArg(final INum x, final INum y) {
      // the first argument of atan2 is y and the second is x.
      return F.num(Math.atan2(y.getRealPart(), x.getRealPart()));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return F.num(ApfloatMath.atan(arg1));
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return F.complexNum(ApcomplexMath.atan(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1 && size != 2) {
        throw new UnsupportedOperationException();
      }
      if (size == 2) {
        // the first argument of atan2 is y and the second is x.
        return Math.atan2(stack[top], stack[top - 1]);
      }

      return Math.atan(stack[top]);
    // CPD-OFF closed-form tables per function
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ (1/2)*I*Log(1 - I*arg1) - (1/2)*I*Log(1 + I*arg1) $]
      F.Plus(F.Times(F.C1D2, F.CI, F.Log(F.Plus(F.C1, F.Times(F.CNI, arg1)))),
      // CPD-ON
          F.Times(F.CN1D2, F.CI, F.Log(F.Plus(F.C1, F.Times(F.CI, arg1))))); // $$;
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, IExpr arg2, EvalEngine engine) {
      return
      // [$ (-I)*Log((arg1 + I*arg2)/Sqrt(arg1^2 + arg2^2)) $]
      F.Times(F.CNI, F.Log(F.Times(F.Plus(arg1, F.Times(F.CI, arg2)),
          F.Power(F.Plus(F.Sqr(arg1), F.Sqr(arg2)), F.CN1D2)))); // $$;
    }
  }

  /**
   * Inverse hyperbolic tangent
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Inverse_hyperbolic_function">Inverse hyperbolic
   * functions</a>
   */
  // CPD-OFF closed-form tables per function
  private static final class ArcTanh extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.greaterEqual(F.CN1).isTrue() && x.lessEqual(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public double applyAsDouble(double operand) {
    // CPD-ON
      return atanh(operand);
    }

    /**
     * The inverse hyperbolic tangent of a <code>double</code> as
     * <code>1/2*Log1p(2*x/(1-x))</code>, with the identity <code>2*x/(1-x) == 2*x + 2*x^2/(1-x)</code>
     * below <code>1/2</code> where the quotient would lose bits. Rounded correctly far more often
     * than <code>FastMath.atanh()</code>, which is off in the last digit for <code>0.4</code>.
     */
    private static double atanh(double x) {
      final double ax = Math.abs(x);
      if (ax == 1.0) {
        // Indeterminate: the machine number may be the rounding of either side of the pole
        return Double.NaN;
      }
      if (!(ax < 1.0)) {
        return FastMath.atanh(x);
      }
      final double t = ax + ax;
      final double r =
          ax < 0.5 ? 0.5 * Math.log1p(t + t * ax / (1.0 - ax)) : 0.5 * Math.log1p(t / (1.0 - ax));
      return Math.copySign(r, x);
    }

    @Override
    public IExpr e1ComplexArg(final Complex z) {
      return F.complexNum(CMath.atanh(z));
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return F.complexNum(ApcomplexMath.atanh(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      try {
        return F.num(ApfloatMath.atanh(arg1));
      } catch (ArithmeticException ae) {
        // Logarithm of negative number; result would be complex
        return F.complexNum(ApcomplexMath.atanh(arg1));
      }
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (Math.abs(arg1) == 1.0) {
        // the machine number may be the rounding of a value on either side of the pole
        return S.Indeterminate;
      }
      double val = atanh(arg1);
      if (Double.isNaN(val)) {
        return e1ComplexArg(new Complex(arg1));
      }
      return F.num(val);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return atanh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isInterval()) {
        return IntervalSym.arctanh((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.arctanh((IAST) arg1);
      }
      IExpr imPart = AbstractFunctionEvaluator.getComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CI, F.ArcTan(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(ArcTanh(negExpr));
      }
      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Times(F.CI, F.ArcTan(imPart));
      // }
      // CPD-OFF closed-form tables per function
      if (arg1.isTanh() && arg1.first().isRealResult()) {
        return arg1.first();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteLog(IExpr arg1, EvalEngine engine) {
      return
      // [$ (-(1/2))*Log(1 - arg1) + (1/2)*Log(1 + arg1) $]
      // CPD-ON
      F.Plus(F.Times(F.CN1D2, F.Log(F.Subtract(F.C1, arg1))),
          F.Times(F.C1D2, F.Log(F.Plus(F.C1, arg1)))); // $$;
    }
  }

  /**
   * Cosine function
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Trigonometric_functions">Trigonometric functions</a>
   * and <a href="http://en.wikipedia.org/wiki/Exact_trigonometric_constants"> Wikipedia - Exact
   * trigonometric constants</a>
   */
  private static final class Cos extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator, ITrigonometricFunction {

    @Override
    public IExpr period(IAST self, IExpr general_period, ISymbol symbol) {
      return _period(self, F.C2Pi, symbol);
    }

    @Override
    public double applyAsDouble(double operand) {
      return Math.cos(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      PrecisionLoss.periodic(arg1.real());
      return F.complexNum(ApcomplexMath.cos(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      PrecisionLoss.periodic(arg1);
      return F.num(ApfloatMath.cos(arg1));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.cos());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      PrecisionLoss.periodicMachine(arg1);
      return F.num(Math.cos(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      // CPD-OFF closed-form tables per function
      return Math.cos(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {

      if (arg1.isPlus()) {
        IExpr k = AbstractFunctionEvaluator.peelOffPlusRational((IAST) arg1, engine);
        if (k != null) {
          // arg1 == x + k*Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0) || F.C2.isLE(t)) {
              // Cos(arg1-2*Pi*Floor(1/2*t))
              return F.Cos(F.Plus(arg1, F.Times(F.CN2, S.Pi, F.Floor(F.Times(F.C1D2, t)))));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              IExpr temp = engine.evaluate(arg1.subtract(t.times(S.Pi)));
              IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(temp);
              if (negExpr.isPresent()) {
                // Sin(1/2*Pi - arg1)
                return F.Sin(F.Subtract(F.Times(F.C1D2, S.Pi), arg1));
                // CPD-ON
              }
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // -Sin(arg1-1/2*Pi)
              return F.Negate(F.Sin(F.Plus(arg1, F.Times(F.CN1D2, S.Pi))));
            } else if (t.isLT(F.C3D2)) { // t < 3/2
              // -Cos(arg1-Pi)
              return F.Negate(F.Cos(F.Subtract(arg1, S.Pi)));
            } else {
              // Sin(arg1-3/2*Pi)
              return F.Sin(F.Plus(arg1, F.Times(F.CN3D2, S.Pi)));
            }
          } else if (k.isIntegerResult()) {
            IExpr shifted = piHalfShift((IAST) arg1, S.Cos, engine);
            if (shifted != null) {
              return shifted;
            }
            // (-1)^k * Cos( arg1 - k*Pi )
            return F.Times(F.Power(-1, k), F.Cos(F.Subtract(arg1, F.Times(k, S.Pi))));
          }
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.cos((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.cos((IAST) arg1);
      }
      IExpr imPart = AbstractFunctionEvaluator.getTrigComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Cosh(imPart);
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        // https://functions.wolfram.com/ElementaryFunctions/Cos/04/02/01/
        // CPD-OFF closed-form tables per function
        return Cos(negExpr);
      }

      if (arg1.isTimes()) {
        IAST timesAST = (IAST) arg1;
        if (timesAST.size() == 3 && timesAST.arg1().isRational() && timesAST.arg2().isPi()) {
          // t should be positive here!
          IRational t = (IRational) timesAST.arg1();
          if (t.isLT(F.C1D2)) { // t < 1/2
            return F.NIL;
          } else if (t.isLT(F.C1)) { // t < 1
            // -Cos((1-t)*Pi)
            return F.Negate(F.Cos(F.Times(F.Subtract(F.C1, t), S.Pi)));
            // CPD-ON
          } else if (t.isLT(F.C3D2)) { // t < 3/2
            // -Cos((t-1)*Pi)
            return F.Negate(F.Cos(F.Times(F.Subtract(t, F.C1), S.Pi)));
          } else if (t.isLT(F.C2)) { // t < 2
            // Cos((2-t)*Pi)
            return F.Cos(F.Times(F.Subtract(F.C2, t), S.Pi));
          }
          // Cos((t-2*Quotient(IntegerPart(t),2))*Pi)
          // CPD-OFF closed-form tables per function
          return F.Cos(F.Times(S.Pi, F.Plus(t, ExpTrigsFunctions.integerPartFolded2(t))));
        }

        IExpr t = AbstractFunctionEvaluator.peelOfTimes(timesAST, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t, engine);
        }
      }

      // imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Cosh(imPart);
      // }

      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t, EvalEngine engine) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational realPart = c.re();
        if (realPart.isInteger()) {
          IAST cosResult = F.Cos(F.Times(F.CC(F.C0, c.im()), S.Pi));
          // CPD-ON
          if (realPart.isEven()) {
            // https://functions.wolfram.com/ElementaryFunctions/Cos/04/02/03/0002/
            // Cos(I*imaginaryPart*Pi)
            return cosResult;
          } else if (realPart.isOdd()) {
            // https://functions.wolfram.com/ElementaryFunctions/Cos/04/02/03/0003/
            // (-1)^m*Cos(I*imaginaryPart*Pi)
            return F.Times(F.CN1, cosResult);
          }
        }
      } else if (t.im().isZero()) {
        // 1/2 * t
        IExpr temp = F.distributePlusOnTimes(F.C1D2, t);
        if (temp.isIntegerResult()) {
          return F.C1;
        }
        // 1/2 * t - 1/2
        temp = engine.evaluate(F.Subtract(temp, F.C1D2));
        if (temp.isIntegerResult()) {
          return F.CN1;
        }

        if (t.isIntegerResult()) {
          return F.Power(-1, t);
        }

        // t - 1/2, expanded: t == 1/2*(1+2*k) gives k
        temp = engine.evaluate(F.Expand(F.Subtract(t, F.C1D2)));
        if (temp.isIntegerResult()) {
          return F.C0;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      return ast.argSize() == 1 ? ast.arg1().cos() : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      // if (arg1.isTrigFunction() || arg1.isHyperbolicFunction()) {
      // arg1 = arg1.rewrite(ID.Exp);
      // }
      return
      // [$ Exp(arg1*I)/ 2 + Exp(-arg1*I)/ 2 $]
      F.Plus(F.Times(F.C1D2, F.Exp(F.Times(arg1, F.CI))),
          F.Times(F.C1D2, F.Exp(F.Times(F.CN1, arg1, F.CI)))); // $$;
    }
  }

  /**
   * Hyperbolic cotangent
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Hyperbolic_function">Hyperbolic function</a>
   */
  private static final class Coth extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.isNegativeResult() || x.isPositiveResult();
      }
      return false;
    }

    @Override
    public double applyAsDouble(double operand) {
      return Math.cosh(operand) / Math.sinh(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).coth();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).coth();
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      if (arg1.isZero()) {
        return F.CComplexInfinity;
      }
      return F.complexNum(arg1.cosh().divide(arg1.sinh()));
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (arg1 == 0.0) {
        return F.CComplexInfinity;
      }
      // not Cosh/Sinh, which both leave the range of a double beyond 710
      return F.num(1.0 / Math.tanh(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.cosh(stack[top]) / Math.sinh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(Coth(negExpr));
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      if (imPart.isPresent()) {
        // CPD-OFF closed-form tables per function
        return F.Times(F.CNI, F.Cot(imPart));
      }
      if (F.isExactZero(arg1)) {
        return F.CComplexInfinity;
      }

      if (arg1.isPlus()) {
        IAST list = AbstractFunctionEvaluator.peelOffPlusI((IAST) arg1, engine);
        if (list.isPresent()) {
          IExpr k = list.arg1();
          // arg1 == x - k/I * Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) {
              // Coth(arg1-I*Pi*IntegerPart(t) + I*Pi )
              return F
                  .Coth(F.Plus(arg1, F.Times(F.CNI, S.Pi, t.integerPart()), F.Times(F.CI, S.Pi)));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // Tanh(arg1-1/2*I*Pi)
              return F.Tanh(F.Plus(arg1, F.Times(F.CN1D2, F.CI, S.Pi)));
              // CPD-ON
            }
            // Coth( arg1 - I*Pi*IntegerPart(t) )
            return F.Coth(F.Plus(arg1, F.Times(F.CNI, S.Pi, t.integerPart())));
          } else if (k.isIntegerResult()) {
            // Coth( arg1 - list.arg2() )
            // CPD-OFF closed-form tables per function
            return F.Coth(F.Subtract(arg1, list.arg2()));
          }
        }
      } else if (arg1.isTimes()) {
        IExpr t = AbstractFunctionEvaluator.peelOfTimes((IAST) arg1, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t, engine);
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.coth((IAST) arg1);
        // CPD-ON
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.coth((IAST) arg1);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t, EvalEngine engine) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational imaginaryPart = c.im();
        if (imaginaryPart.isInteger()) {
          // https://functions.wolfram.com/ElementaryFunctions/Coth/04/02/03/0002/
          // Coth(realPart*Pi)
          return F.Coth(F.Times(c.re(), S.Pi));
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg, EvalEngine engine) {
      IAST negexp = F.Exp(F.Times(F.CN1, arg));
      IAST posexp = F.Exp(arg);
      return
      // [$ (posexp + negexp)/(posexp - negexp) $]
      F.Times(F.Plus(posexp, negexp), F.Power(F.Plus(F.Negate(negexp), posexp), F.CN1)); // $$;
    }
  }

  /**
   * Cosecant function
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Trigonometric_functions">Trigonometric functions</a>
   */
  private static final class Csc extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator, IReciprocalTrigonometricFunction {
    @Override
    public boolean evalIsReal(IAST ast) {
      return isRealOffPiMultiples(ast);
    }

    @Override
    public IExpr period(IAST self, IExpr general_period, ISymbol symbol) {
      return _period(self, F.C2Pi, symbol);
    }

    @Override
    public double applyAsDouble(double operand) {
      return 1.0D / Math.sin(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).csc();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).csc();
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.sin().reciprocal());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      PrecisionLoss.periodicMachine(arg1);
      return F.num(1.0D / Math.sin(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      // CPD-OFF closed-form tables per function
      return 1.0D / Math.sin(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {

      if (arg1.isPlus()) {
        IExpr k = AbstractFunctionEvaluator.peelOffPlusRational((IAST) arg1, engine);
        if (k != null) {
          // arg1 == x + k*Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) {
              // Csc(arg1 - 2*Pi*IntegerPart(1/2*t) + 2*Pi)
              return F
                  .Csc(F.Plus(arg1, F.Times(F.CN2Pi, F.IntegerPart(F.Times(F.C1D2, t))), F.C2Pi));
                  // CPD-ON
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // Sec(arg1-1/2*Pi)
              return F.Sec(F.Plus(arg1, F.Times(F.CN1D2, S.Pi)));
            } else if (t.isLT(F.C2)) { // t < 2
              // -Csc(arg1-Pi)
              return F.Negate(F.Csc(F.Plus(arg1, F.CNPi)));
            }
            // Csc(arg1 - 2*Pi*IntegerPart(1/2*t) )
            return F.Csc(F.Plus(arg1, F.Times(F.CN2Pi, F.IntegerPart(F.Times(F.C1D2, t)))));
          } else if (k.isIntegerResult()) {
            IExpr shifted = piHalfShift((IAST) arg1, S.Csc, engine);
            if (shifted != null) {
              return shifted;
            }
            // (-1)^k * Csc( arg1 - k*Pi )
            return F.Times(F.Power(-1, k), F.Csc(F.Subtract(arg1, F.Times(k, S.Pi))));
          }
        }
      }

      IExpr imPart = AbstractFunctionEvaluator.getTrigComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CNI, F.Csch(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        // CPD-OFF closed-form tables per function
        return Negate(Csc(negExpr));
      }

      if (arg1.isTimes()) {
        IAST timesAST = (IAST) arg1;
        if (timesAST.size() == 3 && timesAST.arg1().isRational() && timesAST.arg2().isPi()) {
          // t should be positive here!
          IRational t = (IRational) timesAST.arg1();
          if (t.isLT(F.C1D2)) { // t < 1/2
            return F.NIL;
          } else if (t.isLT(F.C1)) { // t < 1
            // Csc((1-t)*Pi)
            return F.Csc(F.Times(F.Subtract(F.C1, t), S.Pi));
            // CPD-ON
          } else if (t.isLT(F.C2)) { // t < 2
            // -Csc((2-t)*Pi)
            return F.Negate(F.Csc(F.Times(F.Subtract(F.C2, t), S.Pi)));
          }
          // Csc((t-2*Quotient(IntegerPart(t),2))*Pi)
          return F.Csc(F.Times(S.Pi, F.Plus(t, ExpTrigsFunctions.integerPartFolded2(t))));
        }

        IExpr t = AbstractFunctionEvaluator.peelOfTimes(timesAST, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(engine, t);
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.csc((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.csc((IAST) arg1);
      }
      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Times(F.CNI, F.Csch(imPart));
      // }

      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(EvalEngine engine, IExpr t) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational realPart = c.re();
        if (realPart.isInteger()) {
          IAST cscResult = F.Csc(F.Times(F.CC(F.C0, c.im()), S.Pi));
          if (realPart.isEven()) {
            // https://functions.wolfram.com/ElementaryFunctions/Csc/04/02/03/0002/
            // Csc(I*imaginaryPart*Pi)
            return cscResult;
          } else if (realPart.isOdd()) {
            // https://functions.wolfram.com/ElementaryFunctions/Csc/04/02/03/0003/
            // (-1)^m*Csc(I*imaginaryPart*Pi)
            return F.Times(F.CN1, cscResult);
          }
        }
      } else if (t.im().isZero()) {
        if (t.isIntegerResult()) {
          return F.CComplexInfinity;
        // CPD-OFF closed-form tables per function
        }

        // 1/2 * t
        IExpr temp1 = F.distributePlusOnTimes(F.C1D2, t);
        // 1/2 * t - 1/4
        IExpr temp2 = engine.evaluate(F.Plus(temp1, F.CN1D4));
        if (temp2.isIntegerResult()) {
          return F.C1;
        }
        // 1/2 * t + 1/4
        temp2 = engine.evaluate(F.Plus(temp1, F.C1D4));
        if (temp2.isIntegerResult()) {
          return F.CN1;
        }
        // t - 1/2
        temp2 = engine.evaluate(F.Plus(t, F.CN1D2));
        // CPD-ON
        if (temp2.isIntegerResult()) {
          // I^(-1+2*t); distribute the 2 over a Plus, so that the half integer part of t
          // cancels against the -1 instead of being carried along unevaluated
          return F.Power(F.CI, F.Plus(F.CN1, F.distributePlusOnTimes(F.C2, t)));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        if (ast.arg1() instanceof ApcomplexNum) {
          // a huge imaginary part: the reciprocal of an overflowing sine
          return ((ApcomplexNum) ast.arg1()).csc();
        }
        IExpr z = ast.arg1().sin();
        if (z.isOverflow()) {
          // the reciprocal of a value beyond the range is below the machine range
          return F.CD0;
        }
        if (F.isExactZero(z)) {
          return F.CComplexInfinity;
        }
        return z.reciprocal();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      return
      // [$ -((2*I)/(E^((-I)*arg1) - E^(I*arg1))) $]
      F.Times(F.CN1, F.C2, F.CI,
          F.Power(F.Subtract(F.Exp(F.Times(F.CNI, arg1)), F.Exp(F.Times(F.CI, arg1))), F.CN1)); // $$;
    }
  }

  /**
   * Hyperbolic cosine
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Hyperbolic_function">Hyperbolic function</a>
   */
  private static final class Cosh extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {

    @Override
    public double applyAsDouble(double operand) {
      return Math.cosh(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      PrecisionLoss.periodic(arg1.imag());
      return F.complexNum(ApcomplexMath.cosh(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return F.num(ApfloatMath.cosh(arg1));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.cosh());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (Math.abs(arg1) > HYPERBOLIC_OVERFLOW) {
        Errors.printMessage(S.Cosh, "ovfl", F.List());
        return F.Overflow();
      }
      return F.num(Math.cosh(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.cosh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        // CPD-OFF closed-form tables per function
        return Cosh(negExpr);
      }
      if (arg1.isZero()) {
        return F.C1;
      }
      if (arg1.isPlus()) {
        IAST list = AbstractFunctionEvaluator.peelOffPlusI((IAST) arg1, engine);
        if (list.isPresent()) {
          IExpr k = list.arg1();
          // arg1 == x - k/I * Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) {
              // Cosh(arg1-2*I*Pi*IntegerPart(1/2*t) + 2*I*Pi)
              return F
                  .Cosh(F.Plus(arg1, F.Times(F.CN2, F.CI, S.Pi, F.IntegerPart(F.Times(F.C1D2, t))),
                      F.Times(F.C2, F.CI, S.Pi)));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // I * Sinh(arg1-1/2*I*Pi)
              return F.Times(F.CI, F.Sinh(F.Plus(arg1, F.Times(F.CN1D2, F.CI, S.Pi))));
            } else if (t.isLT(F.C2)) { // t < 2
              // -Cosh(arg1 - I*Pi)
              return F.Negate(F.Cosh(F.Subtract(arg1, F.Times(F.CI, S.Pi))));
              // CPD-ON
            }
            // Cosh(arg1-2*I*Pi*IntegerPart(1/2*t) )
            return F
                .Cosh(F.Plus(arg1, F.Times(F.CN2, F.CI, S.Pi, F.IntegerPart(F.Times(F.C1D2, t)))));
          } else if (k.isIntegerResult()) {
            // (-1)^k * Cosh( arg1 - list.arg2() )
            return F.Times(F.Power(-1, k), F.Cosh(F.Subtract(arg1, list.arg2())));
          }
        }
      } else if (arg1.isTimes()) {
        IExpr t = AbstractFunctionEvaluator.peelOfTimes((IAST) arg1, Pi);
        if (t.isPresent()) {
          IExpr temp = peelOfTimesPi(t);
          if (temp.isPresent()) {
            return temp;
          }
        }
      }

      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      if (imPart.isPresent()) {
        return F.Cos(imPart);
      }
      if (arg1.isInterval()) {
        return IntervalSym.cosh((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.cosh((IAST) arg1);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational imaginaryPart = c.im();
        if (imaginaryPart.isInteger()) {
          IAST coshResult = F.Cosh(F.Times(c.re(), S.Pi));
          if (imaginaryPart.isEven()) {
            // https://functions.wolfram.com/ElementaryFunctions/Cosh/04/02/03/0002/
            return coshResult;
          } else if (imaginaryPart.isOdd()) {
            // https://functions.wolfram.com/ElementaryFunctions/Cosh/04/02/03/0003/
            // CPD-OFF closed-form tables per function
            return F.Times(F.CN1, coshResult);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        if (ast.arg1() instanceof Num) {
          // Overflow() beyond the exponent of an arbitrary precision number, for either sign
          return e1DblArg(((Num) ast.arg1()).doubleValue());
        }
        return ((IInexactNumber) ast.arg1()).cosh();
        // CPD-ON
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      return
      // [$ 1/(E^arg1*2) + E^arg1/2 $]
      F.Plus(F.Power(F.Times(F.Exp(arg1), F.C2), F.CN1), F.Times(F.C1D2, F.Exp(arg1))); // $$;
    }
  }

  /**
   * Cotangent function
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Trigonometric_functions">Trigonometric functions</a>
   */
  private static final class Cot extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator, ITrigonometricFunction {

    @Override
    public boolean evalIsReal(IAST ast) {
      return isRealOffPiMultiples(ast);
    }

    @Override
    public IExpr period(IAST self, IExpr general_period, ISymbol symbol) {
      return _period(self, S.Pi, symbol);
    }

    @Override
    public double applyAsDouble(double operand) {
      return 1.0D / Math.tan(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).cot();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).cot();
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      Complex denominator = arg1.sin();
      if (denominator.equals(Complex.ZERO)) {
        return F.CComplexInfinity;
      }
      return F.complexNum(arg1.cos().divide(denominator));
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      PrecisionLoss.periodicMachine(arg1);
      double denom = Math.sin(arg1);
      if (F.isZero(denom)) {
        return F.CComplexInfinity;
      }
      return F.num(Math.cos(arg1) / denom);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      // CPD-OFF closed-form tables per function
      return 1.0D / Math.tan(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {

      if (arg1.isPlus()) {
        IExpr k = AbstractFunctionEvaluator.peelOffPlusRational((IAST) arg1, engine);
        if (k != null) {
          // arg1 == x + k*Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) { // t < 0
              // Cot(arg1 + Pi - Pi*IntegerPart(t))
              return F.Cot(F.Plus(arg1, S.Pi, F.Times(F.CN1, S.Pi, t.integerPart())));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
            // CPD-ON
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // -Tan(arg1-1/2*Pi)
              return F.Negate(F.Tan(F.Plus(arg1, F.Times(F.CN1D2, S.Pi))));
            } else {
              // Cot(arg1 - Pi*IntegerPart(t))
              return F.Cot(F.Plus(arg1, F.Times(F.CN1, S.Pi, t.integerPart())));
            }
          } else if (k.isIntegerResult()) {
            // Cot( arg1 - k*Pi )
            return F.Cot(F.Subtract(arg1, F.Times(k, S.Pi)));
          }
        }
      }

      IExpr imPart = AbstractFunctionEvaluator.getTrigComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return Times(CNI, Coth(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        // CPD-OFF closed-form tables per function
        return Negate(Cot(negExpr));
      }

      if (arg1.isTimes()) {
        IAST timesAST = (IAST) arg1;
        if (timesAST.size() == 3 && timesAST.arg1().isRational() && timesAST.arg2().isPi()) {
          // t should be positive here!
          IRational t = (IRational) timesAST.arg1();
          if (t.isLT(F.C1D2)) { // t < 1/2
            return F.NIL;
          } else if (t.isLT(F.C1)) { // t < 1
            // -Cot((1-t)*Pi)
            return F.Negate(F.Cot(F.Times(F.Subtract(F.C1, t), S.Pi)));
            // CPD-ON
          } else if (t.isLT(F.C2)) { // t < 2
            // Cot((t-1)*Pi)
            return F.Cot(F.Times(F.Subtract(t, F.C1), S.Pi));
          }
          // Cot((t-2*Quotient(IntegerPart(t),2))*Pi)
          return F.Cot(F.Times(S.Pi, F.Plus(t, ExpTrigsFunctions.integerPartFolded2(t))));
        }
        IExpr t = AbstractFunctionEvaluator.peelOfTimes(timesAST, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t, engine);
        }
      }

      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return Times(CNI, Coth(imPart));
      // }

      if (arg1.isInterval()) {
        return IntervalSym.cot((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.cot((IAST) arg1);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t, EvalEngine engine) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational realPart = c.re();
        if (realPart.isInteger()) {
          // https://functions.wolfram.com/ElementaryFunctions/Cot/04/02/03/0002/
          // Cot(I*imaginaryPart*Pi)
          return F.Cot(F.Times(F.CC(F.C0, c.im()), S.Pi));
        }
      } else if (t.im().isZero()) {
        if (t.isIntegerResult()) {
          return F.CComplexInfinity;
        }
        // t - 1/2
        IExpr temp = engine.evaluate(F.Plus(t, F.CN1D2));
        if (temp.isIntegerResult()) {
          return F.C0;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      return
      // [$ -((I*(E^((-I)*arg1) + E^(I*arg1)))/(E^((-I)*arg1) - E^(I*arg1))) $]
      F.Times(F.CN1, F.CI, F.Plus(F.Exp(F.Times(F.CNI, arg1)), F.Exp(F.Times(F.CI, arg1))),
          F.Power(F.Subtract(F.Exp(F.Times(F.CNI, arg1)), F.Exp(F.Times(F.CI, arg1))), F.CN1)); // $$;
    }
  }

  /**
   * Hyperbolic Cosecant function
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Hyperbolic_function">Hyperbolic functions</a>
   */
  private static final class Csch extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.isNegativeResult() || x.isPositiveResult();
      }
      return false;
    }

    @Override
    public double applyAsDouble(double operand) {
      return 1.0D / Math.sinh(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).csch();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      if (arg1.signum() == 0) {
        // the pole at 0
        return F.CComplexInfinity;
      }
      return ApfloatNum.valueOf(arg1).csch();
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      if (arg1.isZero()) {
        return F.CComplexInfinity;
      }
      return F.complexNum(arg1.sinh().reciprocal());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (arg1 == 0.0) {
        return F.CComplexInfinity;
      }
      return F.num(1.0D / Math.sinh(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return 1.0D / Math.sinh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(IExpr arg1, EvalEngine engine) {
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(Csch(negExpr));
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      if (imPart.isPresent()) {
        // CPD-OFF closed-form tables per function
        return F.Times(F.CNI, F.Csc(imPart));
      }
      if (F.isExactZero(arg1)) {
        return F.CComplexInfinity;
      }
      if (arg1.isPlus()) {
        IAST list = AbstractFunctionEvaluator.peelOffPlusI((IAST) arg1, engine);
        if (list.isPresent()) {
          IExpr k = list.arg1();
          // arg1 == x - k/I * Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) {
              // Csch(arg1-2*I*Pi*IntegerPart(1/2*t) + 2*I*Pi)
              return F
                  .Csch(F.Plus(arg1, F.Times(F.CN2, F.CI, S.Pi, F.IntegerPart(F.Times(F.C1D2, t))),
                      F.Times(F.C2, F.CI, S.Pi)));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // -I * Sech(arg1-1/2*I*Pi)
              return F.Times(F.CNI, F.Sech(F.Plus(arg1, F.Times(F.CN1D2, F.CI, S.Pi))));
            } else if (t.isLT(F.C2)) { // t < 2
              // -Csch(arg1 - I*Pi)
              return F.Negate(F.Csch(F.Subtract(arg1, F.Times(F.CI, S.Pi))));
              // CPD-ON
            }
            // Csch(arg1-2*I*Pi*IntegerPart(1/2*t) )
            return F
                .Csch(F.Plus(arg1, F.Times(F.CN2, F.CI, S.Pi, F.IntegerPart(F.Times(F.C1D2, t)))));
          } else if (k.isIntegerResult()) {
            // (-1)^k * Csch( arg1 - list.arg2() )
            // CPD-OFF closed-form tables per function
            return F.Times(F.Power(-1, k), F.Csch(F.Subtract(arg1, list.arg2())));
          }
        }
      } else if (arg1.isTimes()) {
        IExpr t = AbstractFunctionEvaluator.peelOfTimes((IAST) arg1, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t);
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.csch((IAST) arg1);
        // CPD-ON
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.csch((IAST) arg1);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational imaginaryPart = c.im();
        if (imaginaryPart.isInteger()) {
          IAST cschResult = F.Csch(F.Times(c.re(), S.Pi));
          if (imaginaryPart.isEven()) {
            // https://functions.wolfram.com/ElementaryFunctions/Csch/04/02/03/0002/
            return cschResult;
          } else if (imaginaryPart.isOdd()) {
            // https://functions.wolfram.com/ElementaryFunctions/Csch/04/02/03/0003/
            return F.Times(F.CN1, cschResult);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      return
      // [$ 2/(-E^(-arg1) + E^arg1) $]
      F.Times(F.C2, F.Power(F.Plus(F.Negate(F.Exp(F.Negate(arg1))), F.Exp(arg1)), F.CN1)); // $$;
    }
  }

  private static final class Exp extends AbstractArg1 implements INumeric {

    @Override
    public IExpr e1ObjArg(final IExpr o) {
      return Power(S.E, o);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.exp(stack[top]);
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        try {
          IInexactNumber z = (IInexactNumber) ast.arg1();
          if (z instanceof ApcomplexNum) {
            final IExpr unknownPhase =
                ((ApcomplexNum) z).unknownPhaseResult(ApfloatSignificance.Function.EXP);
            if (unknownPhase.isPresent()) {
              return unknownPhase;
            }
          }
          IExpr result = z.exp();
          if (result.isInfinite()) {
            return F.Overflow();
          }
          if (isExactZeroOfInexact(result) && !z.isZero()) {
            // below the range of the exponent of an arbitrary precision number
            // Underflow occurred in computation.
            Errors.printMessage(S.General, "unfl", F.List(), engine);
            return F.Underflow();
          }
          if (z instanceof Num && result instanceof Num
              && Double.isFinite(((Num) z).doubleValue())) {
            // an underflow to a subnormal number or to 0.0 is reported as Exp(z)
            engine.machineUnderflow().check(((Num) result).doubleValue(), ast);
          } else if (z instanceof ComplexNum && result.isNumber()
              && Double.isFinite(z.reDoubleValue()) && Double.isFinite(z.imDoubleValue())) {
            final double re = ((INumber) result).reDoubleValue();
            final double im = ((INumber) result).imDoubleValue();
            if (MachineUnderflow.isBelowNormal(re) && MachineUnderflow.isBelowNormal(im)) {
              engine.machineUnderflow().report(ast, re == 0.0 && im == 0.0);
            }
          }
          return result;
        // CPD-OFF closed-form tables per function
        } catch (ValidateException ve) {
          return Errors.printMessage(ast.topHead(), ve, engine);
        } catch (org.apfloat.OverflowException oe) {
          // beyond the range of the exponent of an arbitrary precision number; unevaluated Exp
          // would become E^z and come back here
          // Overflow occurred in computation.
          Errors.printMessage(S.General, "ovfl", F.List(), engine);
          return F.Overflow();
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(ast.topHead(), rex, engine);
        }
      }
      return F.NIL;
    }

    /**
     * An arbitrary precision zero without precision: the library's result for an exponential
     * below the range of its exponent.
     */
    private static boolean isExactZeroOfInexact(IExpr result) {
      if (result instanceof ApfloatNum) {
        final Apfloat value = ((ApfloatNum) result).apfloatValue();
        return value.signum() == 0 && value.precision() == Apfloat.INFINITE;
      }
      if (result instanceof ApcomplexNum) {
        final Apcomplex value = ((ApcomplexNum) result).apcomplexValue();
        // zero parts of a given accuracy have lost their phase
        return value.real().signum() == 0 && value.imag().signum() == 0
            && value.precision() == Apfloat.INFINITE
            && !(((ApcomplexNum) result).isSignificanceTracked()
                && Double.isFinite(((ApcomplexNum) result).accuracy10()));
      }
      return false;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class Gudermannian extends AbstractFunctionEvaluator {
  // CPD-ON
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.isRealResult();
      }
      return false;
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      // Gudermannian(Around(x, delta))
      return AroundFunctions.mapUnaryAround(ast, engine);
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {

      if (ast.argSize() == 1) {
        try {
          IInexactNumber z = (IInexactNumber) ast.arg1();
          if (z.isNumber()) {
            // see https://github.com/paulmasson/math/issues/24

            // Re(z)>0 || (Re(z)==0&&Im(z)>=0)
            if (z.complexSign() >= 0) {
              // (1/2)*(Pi - 4*ArcCot(E^z))
              return engine.evaluate(
                  F.Times(F.C1D2, F.Subtract(S.Pi, F.Times(F.C4, F.ArcCot(F.Power(S.E, z))))));
            }

            // 2*ArcTan( Tanh( z/2 )
            return z.times(F.C1D2).tanh().atan().times(F.C2);
          }
        // CPD-OFF closed-form tables per function
        } catch (ValidateException ve) {
          return Errors.printMessage(ast.topHead(), ve, engine);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(ast.topHead(), rex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      // CPD-ON
      super.setUp(newSymbol);
    }
  }

  private static final class Haversine extends AbstractFunctionEvaluator {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.isRealResult();
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr z = ast.arg1();
      if (z.isNumericFunction()) {
        IExpr cos = S.Cos.ofNIL(engine, z);
        if (cos.isPresent()) {
          // 1/2 * (1-Cos(x))
          return F.C1D2.times(F.C1.subtract(cos));
        }
      }
      if (!z.isInexactNumber()) {
        // an even function
        IExpr negZ = AbstractFunctionEvaluator.getNormalizedNegativeExpression(z);
        if (negZ.isPresent()) {
          return ast.setAtCopy(1, negZ);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        // Sin(x/2)^2, which has the digits that 1/2*(1-Cos(x)) cancels for a small x
        IExpr sin = ast.arg1().multiply(F.C1D2).sin();
        return sin.multiply(sin);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class InverseGudermannian extends AbstractFunctionEvaluator {

    @Override
    public boolean evalIsReal(IAST ast) {
      // TODO
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {

      if (ast.argSize() == 1) {
        try {
          IInexactNumber z = (IInexactNumber) ast.arg1();
          // Log(Tan(Pi/4 + z/2)); this branch is continuous through the real poles of Sec(z),
          // e.g. a real z in (Pi/2, 3*Pi/2) gets the imaginary part +Pi
          return engine.evaluate(
              F.Log(F.Tan(F.Plus(F.Times(F.C1D4, F.Pi), F.Times(F.C1D2, z)))));

        // CPD-OFF closed-form tables per function
        } catch (ValidateException ve) {
          return Errors.printMessage(ast.topHead(), ve, engine);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(ast.topHead(), rex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class InverseHaversine extends AbstractFunctionEvaluator {
  // CPD-ON
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() >= 1) {
        IExpr x = ast.arg1();
        return x.isNonNegativeResult() || x.lessEqual(F.C1).isTrue();
      }
      return false;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr z = ast.arg1();
      if (z.isNumericFunction()) {
        IExpr arcSin = S.ArcSin.ofNIL(engine, F.Sqrt(z));
        if (arcSin.isPresent()) {
          // 2*ArcSin(Sqrt(z))
          return F.C2.times(arcSin);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      // 2*ArcSin(Sqrt(z))
      return ast.argSize() == 1 ? ast.arg1().sqrt().asin().multiply(2) : F.NIL;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class LambertW extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // LambertW(z) and LambertW(k, z) for the branch k
      return ast.isAST1() ? F.ProductLog(ast.arg1()) : F.ProductLog(ast.arg1(), ast.arg2());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /** See <a href="http://en.wikipedia.org/wiki/Logarithm">Wikipedia - Logarithm</a> */
  private static final class Log extends AbstractArg12 implements INumeric, IRewrite {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 1) {
        IExpr a1 = ast.arg1();
        if (a1.isNonNegativeResult()) {
          return true;
        }
      } else if (ast.argSize() == 2) {
        IExpr a1 = ast.arg1();
        IExpr a2 = ast.arg2();
        if (a2.isPositiveResult() || a1.equals(a2)) {
          return true;
        }
        if (a1.isNonNegativeResult()) {
          if (a1.greater(F.C1).isTrue()) {
            return true;
          }
          if (a1.less(F.C1).isTrue()) {
            return true;
          }
        }
      }
      return false;
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      return super.evaluate(ast, engine);
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return F.num(PrecisionLoss.logarithm(ApfloatMath.log(arg1)));
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return F.complexNum(PrecisionLoss.logarithm(ApcomplexMath.log(arg1)));
    }

    @Override
    public IExpr e1DblArg(final INum arg1) {
      return Num.valueOf(PrecisionLoss.machineLogarithm(Math.log(arg1.getRealPart())));
    }

    @Override
    public @AllowNIL IExpr e1FraArg(final IFraction f) {
      if (f.isPositive() && f.isLT(F.C1)) {
        return F.Negate(F.Log(f.inverse()));
      }
      return F.NIL;
    }

    /** <code>Log(y*I) == Log(Abs(y)) + Sign(y)*I*Pi/2</code> for a rational <code>y</code>. */
    @Override
    public @AllowNIL IExpr e1ComArg(final IComplex c) {
      if (c.re().isZero()) {
        final IExpr y = c.im();
        return F.Plus(F.Log(y.abs()),
            F.Times(y.isNegative() ? F.CC(0L, 1L, -1L, 2L) : F.CC(0L, 1L, 1L, 2L), S.Pi));
      }
      return e1ObjArg(c);
    }

    /**
     * Use swapped args in call to {@link FixedPrecisionApfloatHelper#log(Apfloat, Apfloat)}
     */
    @Override
    public IExpr e2ApfloatArg(final ApfloatNum base, final ApfloatNum z) {
      FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
      return F.complexNum(h.log(z.apfloatValue(), base.apfloatValue()));
    }

    /**
     * Use swapped args in call to {@link FixedPrecisionApfloatHelper#log(Apcomplex, Apcomplex)}
     */
    @Override
    public IExpr e2ApcomplexArg(final ApcomplexNum base, final ApcomplexNum z) {
      FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
      return F.complexNum(h.log(z.apcomplexValue(), base.apcomplexValue()));
    }

    @Override
    public IExpr e1DblComArg(final IComplexNum arg1) {
      return log(arg1);
    }

    @Override
    public IExpr e2DblArg(final INum arg1, final INum arg2) {
      return Num.valueOf(Math.log(arg2.getRealPart()) / Math.log(arg1.getRealPart()));
    }

    @Override
    public IExpr e2IntArg(final IInteger arg1, final IInteger arg2) {
      return AbstractIntegerSym.baseBLog(arg1, arg2);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.log(stack[top]);
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber num = (IInexactNumber) ast.arg1();
        if (F.isExactZero(num)) {
          return F.Indeterminate;
        }
        // log() of a negative number gives Log(-num)+I*Pi at the precision of num
        return num.log();
      }
      if (ast.argSize() == 2) {
        IInexactNumber base = (IInexactNumber) ast.arg1();
        IInexactNumber num = (IInexactNumber) ast.arg2();
        // a base which is or covers 1, an inexact zero: without the division by Log(base)
        final IExpr special = SignificanceArithmetic.logSpecialPoint(base, num);
        if (special.isPresent()) {
          return special;
        }
        if (F.isExactZero(num)) {
          return F.Indeterminate;
        }
        return num.log(base);
      }
      return F.NIL;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public @AllowNIL IExpr e1ObjArg(IExpr arg1) {
      if (arg1.isPower()) {
        IExpr base = arg1.base();
        IExpr exponent = arg1.exponent();
        if (exponent.isFraction()) {
          IFraction frac = (IFraction) exponent;
          if (frac.numerator().isOne()) {
            IInteger denominator = frac.denominator();
            if (!denominator.isMinusOne() && !denominator.isZero()) {
              // Log(base^(1 / denominator)) /; denominator <> -1 && denominator <> 0
              return F.Divide(F.Log(base), denominator);
            }
          }
        }
        // arg2*Log(arg1)
        IExpr temp = F.eval(Times(exponent, F.Log(base)));
        IExpr imTemp = F.eval(F.Im(temp));
        if (imTemp.isReal()) {
          if (((IReal) imTemp).isGT(F.num(-1 * Math.PI)) && ((IReal) imTemp).isLT(F.num(Math.PI))) {
            // Log(arg1 ^ arg2) == arg2*Log(arg1) ||| -Pi <
            // Im(arg2*Log(arg1)) < Pi
            return temp;
          }
        }
        if (AbstractAssumptions.assumePositive(base) && exponent.isRealResult()) {
          // Log(arg1 ^ arg2) == arg2*Log(arg1) ||| arg1 > 0 && arg2 is real
          return temp;
        }
        if (!exponent.isNumericFunction(true)
            && AbstractAssumptions.assumeAbsLessThanOne(exponent)) {
          // Log(arg1 ^ arg2) == arg2*Log(arg1) ||| -1 < arg2 < 1
          return temp;
        }
      } else if (arg1.isTimes()) {
        EvalEngine engine = EvalEngine.get();
        IAST timesAST = (IAST) arg1;
        // Log(a*z) == Log(a) + Log(z) /; a > 0
        for (int i = 1; i < timesAST.size(); i++) {
          IExpr a = timesAST.get(i);
          if (a.isRealResult() && a.isPositive()) {// engine.evalTrue(F.Greater(a, F.C0))) {
            IExpr temp = engine.evaluate(F.Log(a));
            if (temp.isFree(S.Log, true)) {
              return F.Plus(temp, F.Log(timesAST.removeAtCopy(i)));
            }
          }
        }
      }
      if (!arg1.isPlus() && arg1.isNegativeResult()) {
        // a negative sum like E^25-(1+E^75)^(1/3) stays as it is
        return F.Plus(F.Log(F.Negate(arg1)), F.Times(CI, S.Pi));
      }
      if (arg1.isInterval()) {
        return IntervalSym.log((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.log((IAST) arg1);
      }
      if (arg1.isOverflow()) {
        return F.Overflow();
      }
      if (arg1.isUnderflow()) {
        return F.Underflow();
      }
      if (arg1.isNumericFunction()) {
        // Re(arg1)^2 + Im(arg1)^2
        EvalEngine engine = EvalEngine.get();
        IExpr re = arg1.re();
        IExpr im = arg1.im();
        IExpr temp = engine.evaluate(F.Plus(F.Sqr(re), F.Sqr(im)));
        if (temp.isOne()) {
          // Log(x + I*y) == (1/2)*Log(x^2 + y^2) + I*Arg(x + I y) with Log(1) == 0
          // ==> I*Arg(x + I y)
          return F.Times(F.CI, F.Arg(arg1));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr e2ObjArg(IExpr o0, IExpr o1) {
      if (F.isExactZero(o0)) {
        if (F.isExactZero(o1)) {
          return S.Indeterminate;
        }
        return F.C0;
      }
      return F.NIL;
    }

  }

  /**
   * Logistic function
   *
   * <p>
   * See <a href="https://en.wikipedia.org/wiki/Logistic_function">Wikipedia: Logistic function</a>
   */
  private static final class LogisticSigmoid extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (z.isInfinity()) {
        return F.C1;
      }
      if (z.isNegativeInfinity()) {
        return F.C0;
      }
      if (z.isNumericFunction(true) || z.isInterval()) {
        if (z.isZero()) {
          return F.C1D2;
        }
        if (z.equals(F.Times(F.CI, S.Pi))) {
          return F.NIL;
        }
        IExpr exp = engine.evaluate(F.Power(S.E, F.Times(F.CN1, z)));
        if (exp.isNumber() || exp.isInterval() || engine.isDoubleMode()
            || engine.isArbitraryMode()) {
          // 1 / (1 + Exp(-z))
          return F.Power.of(engine, F.Plus(F.C1, exp), F.CN1);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        return z.logisticSigmoid();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static final class Log10 extends AbstractArg1 implements INumeric {

    @Override
    public IExpr e1ObjArg(final IExpr o) {
      return F.Log(F.C10, o);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.log10(stack[top]);
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static final class Log2 extends AbstractArg1 implements INumeric {

    @Override
    public IExpr e1ObjArg(final IExpr o) {
      return F.Log(F.C2, o);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.log(stack[top] / 2.0d);
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  /**
   * Secant function
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Trigonometric_functions">Trigonometric functions</a>
   */
  private static final class Sec extends AbstractTrigArg1
      // CPD-OFF closed-form tables per function
      implements INumeric, IRewrite, DoubleUnaryOperator, IReciprocalTrigonometricFunction {
    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 1) {
        IExpr x = ast.arg1();
        if (x.isRealResult()) {
          IExpr result = F.Plus(F.C1D2, F.Times(x, F.Power(S.Pi, F.CN1))).eval();
          if (result.isNumber() && !result.isInteger()) {
          // CPD-ON
            return true;
          }
        }
      }
      return false;
    }

    @Override
    public IExpr period(IAST self, IExpr general_period, ISymbol symbol) {
      return _period(self, F.C2Pi, symbol);
    }

    @Override
    public double applyAsDouble(double operand) {
      return 1.0D / Math.cos(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).sec();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).sec();
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.cos().reciprocal());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      PrecisionLoss.periodicMachine(arg1);
      return F.num(1.0D / Math.cos(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      // CPD-OFF closed-form tables per function
      return 1.0D / Math.cos(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isPlus()) {
        IExpr k = AbstractFunctionEvaluator.peelOffPlusRational((IAST) arg1, engine);
        if (k != null) {
          // arg1 == x + k*Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) {
              // Sec(arg1 - 2*Pi*IntegerPart(1/2*t) + 2*Pi)
              return F
                  .Sec(F.Plus(arg1, F.Times(F.CN2Pi, F.IntegerPart(F.Times(F.C1D2, t))), F.C2Pi));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
            // CPD-ON
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // -Csc(arg1-1/2*Pi)
              return F.Negate(F.Csc(F.Plus(arg1, F.Times(F.CN1D2, S.Pi))));
            } else if (t.isLT(F.C2)) { // t < 2
              // -Sec(arg1-Pi)
              return F.Negate(F.Sec(F.Plus(arg1, F.CNPi)));
            }
            // Sec(arg1 - 2*Pi*IntegerPart(1/2*t) )
            return F.Sec(F.Plus(arg1, F.Times(F.CN2Pi, F.IntegerPart(F.Times(F.C1D2, t)))));
          } else if (k.isIntegerResult()) {
            IExpr shifted = piHalfShift((IAST) arg1, S.Sec, engine);
            if (shifted != null) {
              return shifted;
            }
            // (-1)^k * Sec( arg1 - k*Pi )
            return F.Times(F.Power(-1, k), F.Sec(F.Subtract(arg1, F.Times(k, S.Pi))));
          }
        }
      }

      IExpr imPart = AbstractFunctionEvaluator.getTrigComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Sech(imPart);
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        // CPD-OFF closed-form tables per function
        return Sec(negExpr);
      }

      if (arg1.isTimes()) {
        IAST timesAST = (IAST) arg1;
        if (timesAST.size() == 3 && timesAST.arg1().isRational() && timesAST.arg2().isPi()) {
          // t should be positive here!
          IRational t = (IRational) timesAST.arg1();
          if (t.isLT(F.C1D2)) { // t < 1/2
            return F.NIL;
          } else if (t.isLT(F.C1)) { // t < 1
            // -Sec((1-t)*Pi)
            return F.Negate(F.Sec(F.Times(F.Subtract(F.C1, t), S.Pi)));
            // CPD-ON
          } else if (t.isLT(F.C2)) { // t < 2
            // Sec((2-t)*Pi)
            return F.Sec(F.Times(F.Subtract(F.C2, t), S.Pi));
          }
          // Sec((t-2*Quotient(IntegerPart(t),2))*Pi)
          return F.Sec(F.Times(S.Pi, F.Plus(t, ExpTrigsFunctions.integerPartFolded2(t))));
        }

        IExpr t = AbstractFunctionEvaluator.peelOfTimes(timesAST, Pi);
        if (t.isPresent() && t.im().isZero()) {
          return peelOfTimesPi(t, engine);
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.sec((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.sec((IAST) arg1);
      }
      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Sech(imPart);
      // }

      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t, EvalEngine engine) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational realPart = c.re();
        if (realPart.isInteger()) {
          IAST secResult = F.Sec(F.Times(F.CC(F.C0, c.im()), S.Pi));
          if (realPart.isEven()) {
            // https://functions.wolfram.com/ElementaryFunctions/Sec/04/02/03/0002/
            // Sec(I*imaginaryPart*Pi)
            return secResult;
          } else if (realPart.isOdd()) {
            // https://functions.wolfram.com/ElementaryFunctions/Sec/04/02/03/0003/
            // (-1)^m*Sec(I*imaginaryPart*Pi)
            return F.Times(F.CN1, secResult);
          }
        }
      } else if (t.im().isZero()) {
        // 1/2 * t
        IExpr temp1 = F.distributePlusOnTimes(F.C1D2, t);
        if (temp1.isIntegerResult()) {
          return F.C1;
        }
        // 1/2 * t - 1/2
        IExpr temp2 = engine.evaluate(F.Plus(temp1, F.CN1D2));
        if (temp2.isIntegerResult()) {
          return F.CN1;
        }
        if (t.isIntegerResult()) {
          return F.Power(-1, t);
        }

        // t - 1/2
        temp2 = engine.evaluate(F.Plus(t, F.CN1D2));
        if (temp2.isIntegerResult()) {
          return F.CComplexInfinity;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IExpr z = ast.arg1();
        if (z.equals(F.CPiHalf)) {
          return F.CComplexInfinity;
        }
        if (z instanceof ApcomplexNum) {
          // a huge imaginary part: the reciprocal of an overflowing cosine
          return ((ApcomplexNum) z).sec();
        }
        try {
          final IExpr cos = z.cos();
          if (cos.isOverflow()) {
            // the reciprocal of a value beyond the range is below the machine range
            return F.CD0;
          }
          return cos.reciprocal();
        } catch (ArithmeticException ae) {
          // the cosine vanishes at the precision of the argument: a pole
          return F.CComplexInfinity;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      return
      // [$ 2/(E^((-I)*arg1) + E^(I*arg1)) $]
      F.Times(F.C2,
          F.Power(F.Plus(F.Exp(F.Times(F.CNI, arg1)), F.Exp(F.Times(F.CI, arg1))), F.CN1)); // $$;
    }
  }

  /**
   * Hyperbolic Secant function
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Hyperbolic_function">Hyperbolic functions</a>
   */
  private static final class Sech extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {

    @Override
    public double applyAsDouble(double operand) {
      return 1.0D / Math.cosh(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return ApcomplexNum.valueOf(arg1).sech();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return ApfloatNum.valueOf(arg1).sech();
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.cosh().reciprocal());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      return F.num(1.0D / Math.cosh(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return 1.0D / Math.cosh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(IExpr arg1, EvalEngine engine) {
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Sech(negExpr);
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      if (imPart.isPresent()) {
        // CPD-OFF closed-form tables per function
        return F.Sec(imPart);
      }
      if (arg1.isZero()) {
        return F.C1;
      }
      if (arg1.isPlus()) {
        IAST list = AbstractFunctionEvaluator.peelOffPlusI((IAST) arg1, engine);
        if (list.isPresent()) {
          IExpr k = list.arg1();
          // arg1 == x - k/I * Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) {
              // Sech(arg1-2*I*Pi*IntegerPart(1/2*t) + 2*I*Pi)
              return F
                  .Sech(F.Plus(arg1, F.Times(F.CN2, F.CI, S.Pi, F.IntegerPart(F.Times(F.C1D2, t))),
                      F.Times(F.C2, F.CI, S.Pi)));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // -I * Csch(arg1-1/2*I*Pi)
              return F.Times(F.CNI, F.Csch(F.Plus(arg1, F.Times(F.CN1D2, F.CI, S.Pi))));
            } else if (t.isLT(F.C2)) { // t < 2
              // -Sech(arg1 - I*Pi)
              return F.Negate(F.Sech(F.Subtract(arg1, F.Times(F.CI, S.Pi))));
              // CPD-ON
            }
            // Sech(arg1-2*I*Pi*IntegerPart(1/2*t) )
            return F
                .Sech(F.Plus(arg1, F.Times(F.CN2, F.CI, S.Pi, F.IntegerPart(F.Times(F.C1D2, t)))));
          } else if (k.isIntegerResult()) {
            // (-1)^k * Sech( arg1 - list.arg2() )
            // CPD-OFF closed-form tables per function
            return F.Times(F.Power(-1, k), F.Sech(F.Subtract(arg1, list.arg2())));
          }
        }
      } else if (arg1.isTimes()) {
        IExpr t = AbstractFunctionEvaluator.peelOfTimes((IAST) arg1, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t);
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.sech((IAST) arg1);
        // CPD-ON
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.sech((IAST) arg1);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational imaginaryPart = c.im();
        if (imaginaryPart.isInteger()) {
          IAST sechResult = F.Sech(F.Times(c.re(), S.Pi));
          if (imaginaryPart.isEven()) {
            // https://functions.wolfram.com/ElementaryFunctions/Sech/04/02/03/0002/
            return sechResult;
          } else if (imaginaryPart.isOdd()) {
            // https://functions.wolfram.com/ElementaryFunctions/Sech/04/02/03/0003/
            return F.Times(F.CN1, sechResult);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      return
      // [$ 2/(E^(-arg1) + E^arg1) $]
      F.Times(F.C2, F.Power(F.Plus(F.Exp(F.Negate(arg1)), F.Exp(arg1)), F.CN1)); // $$;
    }
  }

  /**
   * Sine function.
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Trigonometric_functions">Trigonometric functions</a>
   */
  private static final class Sin extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator, ITrigonometricFunction {

    @Override
    public IExpr period(IAST self, IExpr general_period, ISymbol symbol) {
      return _period(self, F.C2Pi, symbol);
    }

    @Override
    public double applyAsDouble(double operand) {
      return Math.sin(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      PrecisionLoss.periodic(arg1.real());
      return F.complexNum(ApcomplexMath.sin(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      PrecisionLoss.periodic(arg1);
      return F.num(ApfloatMath.sin(arg1));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.sin());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      PrecisionLoss.periodicMachine(arg1);
      return num(Math.sin(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      // CPD-OFF closed-form tables per function
      return Math.sin(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {

      if (arg1.isPlus()) {
        IExpr k = AbstractFunctionEvaluator.peelOffPlusRational((IAST) arg1, engine);
        if (k != null) {
          // arg1 == x + k*Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0) || F.C2.isLE(t)) {
              // Sin(arg1-2*Pi*Floor(1/2*t))
              return F.Sin(F.Plus(arg1, F.Times(F.CN2, S.Pi, F.Floor(F.Times(F.C1D2, t)))));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              // (arg1-t*Pi)
              IExpr temp = engine.evaluate(arg1.subtract(t.times(S.Pi)));
              IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(temp);
              if (negExpr.isPresent()) {
                // Cos(1/2*Pi - arg1)
                // CPD-ON
                return F.Cos(F.Subtract(F.Times(F.C1D2, S.Pi), arg1));
              }

            } else if (t.isLT(F.C1)) { // t < 1
              // Cos(arg1-1/2*Pi)
              return F.Cos(F.Plus(arg1, F.Times(F.CN1D2, S.Pi)));
            } else if (t.isLT(F.C3D2)) { // t < 3/2
              // -Sin(arg1-Pi)
              return F.Negate(F.Sin(F.Subtract(arg1, S.Pi)));
            } else { // t < 2
              // -Cos(arg1-3/2*Pi)
              return F.Negate(F.Cos(F.Plus(arg1, F.Times(F.CN3D2, S.Pi))));
            }
          } else if (k.isIntegerResult()) {
            IExpr shifted = piHalfShift((IAST) arg1, S.Sin, engine);
            if (shifted != null) {
              return shifted;
            }
            // (-1)^k * Sin( arg1 - k*Pi )
            return F.Times(F.Power(-1, k), F.Sin(F.Subtract(arg1, F.Times(k, S.Pi))));
          }
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.sin((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.sin((IAST) arg1);
      }
      IExpr imPart = AbstractFunctionEvaluator.getTrigComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CI, F.Sinh(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        // CPD-OFF closed-form tables per function
        return Negate(Sin(negExpr));
      }

      if (arg1.isTimes()) {
        IAST timesAST = (IAST) arg1;
        if (timesAST.size() == 3 && timesAST.arg1().isRational() && timesAST.arg2().isPi()) {
          // t should be positive here!
          IRational t = (IRational) timesAST.arg1();
          if (t.isLT(F.C1D2)) { // t < 1/2
            return F.NIL;
          } else if (t.isLT(F.C1)) { // t < 1
            // Sin((1-t)*Pi)
            return F.Sin(F.Times(F.Subtract(F.C1, t), S.Pi));
            // CPD-ON
          } else if (t.isLT(F.C3D2)) { // t < 3/2
            // -Sin((t-1)*Pi)
            return F.Negate(F.Sin(F.Times(F.Subtract(t, F.C1), S.Pi)));
          } else if (t.isLT(F.C2)) { // t < 2
            // -Sin((2-t)*Pi)
            return F.Negate(F.Sin(F.Times(F.Subtract(F.C2, t), S.Pi)));
          }
          // Sin((t-2*Quotient(IntegerPart(t),2))*Pi)
          // CPD-OFF closed-form tables per function
          return F.Sin(F.Times(S.Pi, F.Plus(t, ExpTrigsFunctions.integerPartFolded2(t))));
        }

        IExpr t = AbstractFunctionEvaluator.peelOfTimes(timesAST, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t, engine);
        }
      }

      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Times(F.CI, F.Sinh(imPart));
      // }

      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t, EvalEngine engine) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational realPart = c.re();
        if (realPart.isInteger()) {
          IAST sinResult = F.Sin(F.Times(F.CC(F.C0, c.im()), S.Pi));
          // CPD-ON
          if (realPart.isEven()) {
            // https://functions.wolfram.com/ElementaryFunctions/Sin/04/02/03/0002/
            // Sin(I*imaginaryPart*Pi)
            return sinResult;
          } else if (realPart.isOdd()) {
            // https://functions.wolfram.com/ElementaryFunctions/Sin/04/02/03/0003/
            // (-1)^m*Sin(I*imaginaryPart*Pi)
            return F.Times(F.CN1, sinResult);
          }
        }
      } else if (t.im().isZero()) {
        if (t.isIntegerResult()) {
          return F.C0;
        // CPD-OFF closed-form tables per function
        }

        // 1/2 * t
        IExpr temp1 = F.distributePlusOnTimes(F.C1D2, t);
        // 1/2 * t - 1/4
        IExpr temp2 = engine.evaluate(F.Plus(temp1, F.CN1D4));
        if (temp2.isIntegerResult()) {
          return F.C1;
        }
        // 1/2 * t + 1/4
        temp2 = engine.evaluate(F.Plus(temp1, F.C1D4));
        if (temp2.isIntegerResult()) {
          return F.CN1;
        }
        // t - 1/2, expanded: t == 1/2*(1+2*k) gives k
        temp2 = engine.evaluate(F.Expand(F.Plus(t, F.CN1D2)));
        // CPD-ON
        if (temp2.isIntegerResult()) {
          // Sin((m+1/2)*Pi) == (-1)^m
          return F.Power(F.CN1, temp2);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        return ((IInexactNumber) ast.arg1()).sin();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      // if (arg1.isTrigFunction() || arg1.isHyperbolicFunction()) {
      // arg1 = arg1.rewrite(ID.Exp);
      // }
      return
      // [$ Exp(arg1*I) / (2*I) - Exp(-arg1*I) / (2*I) $]
      F.Plus(F.Times(F.CN1, F.Power(F.Times(F.C2, F.CI), F.CN1), F.Exp(F.Times(F.CN1, arg1, F.CI))),
          F.Times(F.Power(F.Times(F.C2, F.CI), F.CN1), F.Exp(F.Times(arg1, F.CI)))); // $$;
    }
  }

  /**
   * Sinc function.
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Sinc_function">Sinc function</a>
   */
  private static class Sinc extends AbstractTrigArg1
      implements INumeric, IFunctionExpand, DoubleUnaryOperator {

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr z = ast.arg1();
        if (!z.isZero()) {
          // Sinc(z_) := Sin(z) / z /; z!=0
          return F.Times(F.Sin(z), F.Power(z, F.CN1));
        }
      }
      return F.NIL;
    }

    @Override
    public double applyAsDouble(double operand) {
      if (F.isZero(operand)) {
        return 1.0;
      }
      return new org.hipparchus.analysis.function.Sinc(false).value(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      if (arg1.equals(Apcomplex.ZERO)) {
        return F.num(Apcomplex.ONE);
      }
      PrecisionLoss.periodic(arg1.real());
      return F.complexNum(ApcomplexMath.sin(arg1).divide(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      if (arg1.equals(Apcomplex.ZERO)) {
        return F.num(Apcomplex.ONE);
      }
      PrecisionLoss.periodic(arg1);
      return F.num(ApfloatMath.sin(arg1).divide(arg1));
    }

    @Override
    public IExpr e1ComplexArg(Complex arg1) {
      if (arg1.equals(Complex.ZERO)) {
        return F.complexNum(Complex.ONE);
      }
      return F.complexNum(arg1.sin().divide(arg1));
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (F.isZero(arg1)) {
        return CD1;
      }
      return num(new org.hipparchus.analysis.function.Sinc(false).value(arg1));
      // return num(Math.sin(arg1) / arg1);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      double a1 = stack[top];
      if (a1 == 0.0) {
        return 1.0;
      }
      return new org.hipparchus.analysis.function.Sinc(false).value(a1);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isZero()) {
        // a machine zero gives a machine one
        return arg1.isMachineNumber() ? F.CD1 : F.C1;
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Sinc(negExpr);
      }
      if (arg1.isComplex() || (arg1.isTimes() && arg1.first().isComplex())) {
        // an exact complex argument stays symbolic: Sinc(I), Sinc(1+I), Sinc(2*I*Pi)
        return F.NIL;
      }
      IExpr sin = S.Sin.ofNIL(engine, arg1);
      if (sin.isPresent() && !sin.isSin()) {
        return sin.divide(arg1);
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber z = (IInexactNumber) ast.arg1();
        if (z.isZero()) {
          return z.isMachineNumber() ? F.CD1 : F.C1;
        }
        return z.sinc();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

  }

  // public static BinaryFunctorImpl<IExpr> integerLogFunction() {
  // return new BinaryFunctorImpl<IExpr>() {
  // /**
  // * Evaluate if Log(arg2)/Log(arg1) has an integer number result
  // */
  // @Override
  // public IExpr apply(IExpr arg1, IExpr arg2) {
  // if (arg1.isInteger() && arg2.isInteger()) {
  // return baseBLog((IInteger) arg2, (IInteger) arg1);
  // }
  // return F.NIL;
  // }
  // };
  // }

  /**
   * Hyperbolic sine
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Hyperbolic_function">Hyperbolic function</a>
   */
  private static final class Sinh extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {

    @Override
    public double applyAsDouble(double operand) {
      return Math.sinh(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      PrecisionLoss.periodic(arg1.imag());
      // the digits which exp(z)-exp(-z) cancels for a small z are calculated in addition
      return F.complexNum(ApcomplexTrigMath.sinh(arg1, arg1.precision()));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return F.num(ApfloatTrigMath.sinh(arg1, arg1.precision()));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.sinh());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      if (Math.abs(arg1) > HYPERBOLIC_OVERFLOW) {
        Errors.printMessage(S.Sinh, "ovfl", F.List());
        return F.Overflow();
      }
      return F.num(Math.sinh(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.sinh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(Sinh(negExpr));
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      if (imPart.isPresent()) {
        // CPD-OFF closed-form tables per function
        return F.Times(F.CI, F.Sin(imPart));
      }
      if (arg1.isZero()) {
        return F.C0;
      }
      if (arg1.isPlus()) {
        IAST list = AbstractFunctionEvaluator.peelOffPlusI((IAST) arg1, engine);
        if (list.isPresent()) {
          IExpr k = list.arg1();
          // arg1 == x - k/I * Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) {
              // Sinh(arg1-2*I*Pi*IntegerPart(1/2*t) + 2*I*Pi)
              return F
                  .Sinh(F.Plus(arg1, F.Times(F.CN2, F.CI, S.Pi, F.IntegerPart(F.Times(F.C1D2, t))),
                      F.Times(F.C2, F.CI, S.Pi)));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // I * Cosh(arg1-1/2*I*Pi)
              return F.Times(F.CI, F.Cosh(F.Plus(arg1, F.Times(F.CN1D2, F.CI, S.Pi))));
            } else if (t.isLT(F.C2)) { // t < 2
              // -Sinh(arg1 - I*Pi)
              return F.Negate(F.Sinh(F.Subtract(arg1, F.Times(F.CI, S.Pi))));
              // CPD-ON
            }
            // Sinh(arg1-2*I*Pi*IntegerPart(1/2*t) )
            return F
                .Sinh(F.Plus(arg1, F.Times(F.CN2, F.CI, S.Pi, F.IntegerPart(F.Times(F.C1D2, t)))));
          } else if (k.isIntegerResult()) {
            // (-1)^k * Sinh( arg1 - list.arg2() )
            // CPD-OFF closed-form tables per function
            return F.Times(F.Power(-1, k), F.Sinh(F.Subtract(arg1, list.arg2())));
          }
        }
      } else if (arg1.isTimes()) {
        IExpr t = AbstractFunctionEvaluator.peelOfTimes((IAST) arg1, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t);
        }
      }

      if (arg1.isInterval()) {
      // CPD-ON
        return IntervalSym.sinh((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.sinh((IAST) arg1);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational imaginaryPart = c.im();
        if (imaginaryPart.isInteger()) {
          IAST sinhResult = F.Sinh(F.Times(c.re(), S.Pi));
          if (imaginaryPart.isEven()) {
            // https://functions.wolfram.com/ElementaryFunctions/Sinh/04/02/03/0002/
            return sinhResult;
          } else if (imaginaryPart.isOdd()) {
            // https://functions.wolfram.com/ElementaryFunctions/Sinh/04/02/03/0003/
            // CPD-OFF closed-form tables per function
            return F.Times(F.CN1, sinhResult);
          }
        }
      }
      return F.NIL;
    }

    // private static IExpr evalInterval(final IExpr arg1) {
    // IExpr l = arg1.lower();
    // IExpr u = arg1.upper();
    // if (l.isReal() || l.isNegativeInfinity()) {
    // l = F.Sinh.of(l);
    // if (l.isReal() || l.isNegativeInfinity()) {
    // if (u.isReal() || u.isInfinity()) {
    // u = F.Sinh.of(u);
    // CPD-ON
    // if (u.isReal() || u.isInfinity()) {
    // return F.Interval(F.List(l, u));
    // }
    // }
    // }
    // }
    // return F.NIL;
    // }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        if (ast.arg1() instanceof Num) {
          // Overflow() beyond the exponent of an arbitrary precision number, for either sign
          return e1DblArg(((Num) ast.arg1()).doubleValue());
        }
        // CPD-OFF closed-form tables per function
        return ((IInexactNumber) ast.arg1()).sinh();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      return
      // [$ -(1/(E^arg1*2)) + E^arg1/2 $]
      F.Plus(F.Negate(F.Power(F.Times(F.Exp(arg1), F.C2), F.CN1)), F.Times(F.C1D2, F.Exp(arg1))); // $$;
      // CPD-ON
    }
  }

  /**
   * Tan
   * 
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Trigonometric_functions">Trigonometric functions</a>
   */
  private static final class Tan extends AbstractTrigArg1
      // CPD-OFF closed-form tables per function
      implements INumeric, IRewrite, DoubleUnaryOperator, ITrigonometricFunction {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 1) {
        IExpr x = ast.arg1();
        if (x.isRealResult()) {
          IExpr result = F.Plus(F.C1D2, F.Times(x, F.Power(S.Pi, F.CN1))).eval();
          // CPD-ON
          if (result.isReal() && !result.isInteger()) {
            return true;
          }
        }
      }
      return false;
    }

    @Override
    public IExpr period(IAST self, IExpr general_period, ISymbol symbol) {
      return _period(self, S.Pi, symbol);
    }

    @Override
    public double applyAsDouble(double operand) {
      return Math.tan(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      // next to a pole the usual quotient cancels to 0
      return ApcomplexNum.valueOf(arg1).tan();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      PrecisionLoss.periodic(arg1);
      return F.num(ApfloatMath.tan(arg1));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.tan());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      PrecisionLoss.periodicMachine(arg1);
      return F.num(Math.tan(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      // CPD-OFF closed-form tables per function
      return Math.tan(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {

      if (arg1.isPlus()) {
        IExpr k = AbstractFunctionEvaluator.peelOffPlusRational((IAST) arg1, engine);
        if (k != null) {
          // arg1 == x + k*Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) { // t < 0
              // Tan(arg1 + Pi - Pi*IntegerPart(t))
              return F.Tan(F.Plus(arg1, S.Pi, F.Times(F.CNPi, t.integerPart())));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
            // CPD-ON
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // -Cot(arg1-1/2*Pi)
              return F.Negate(F.Cot(F.Plus(arg1, F.Times(F.CN1D2, S.Pi))));
            }
            // Tan(arg1 - Pi*IntegerPart(t))
            return F.Tan(F.Plus(arg1, F.Times(F.CNPi, t.integerPart())));
          } else if (k.isIntegerResult()) {
            // Tan( arg1 - k*Pi )
            return F.Tan(F.Subtract(arg1, F.Times(k, S.Pi)));
          }
        }
      }

      IExpr imPart = AbstractFunctionEvaluator.getTrigComplexExpr(arg1, F.CNI);
      if (imPart.isPresent()) {
        return F.Times(F.CI, F.Tanh(imPart));
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        // CPD-OFF closed-form tables per function
        return Negate(Tan(negExpr));
      }

      if (arg1.isTimes()) {
        IAST timesAST = (IAST) arg1;
        if (timesAST.size() == 3 && timesAST.arg1().isRational() && timesAST.arg2().isPi()) {
          // t should be positive here!
          IRational t = (IRational) timesAST.arg1();
          if (t.isLT(F.C1D2)) { // t < 1/2
            return F.NIL;
          } else if (t.equals(F.C1D2)) { // t == 1/2
          // CPD-ON
            return F.CComplexInfinity;
          } else if (t.isLT(F.C1)) { // t < 1
            // -Tan((1-t)*Pi)
            return F.Negate(F.Tan(F.Times(F.Subtract(F.C1, t), S.Pi)));
          } else if (t.isLT(F.C2)) { // t < 2
            // Tan((t-1)*Pi)
            return F.Tan(F.Times(F.Subtract(t, F.C1), S.Pi));
          }
          // Tan((t-2*Quotient(IntegerPart(t),2))*Pi)
          return F.Tan(F.Times(S.Pi, F.Plus(t, ExpTrigsFunctions.integerPartFolded2(t))));
        }
        IExpr t = AbstractFunctionEvaluator.peelOfTimes(timesAST, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t, engine);
        }
      }

      if (arg1.isInterval()) {
        return IntervalSym.tan((IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.tan((IAST) arg1);
      }

      // IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      // if (imPart.isPresent()) {
      // return F.Times(F.CI, F.Tanh(imPart));
      // }

      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t, EvalEngine engine) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational realPart = c.re();
        if (realPart.isInteger()) {
          // https://functions.wolfram.com/ElementaryFunctions/Tan/04/02/03/0002/
          // Tan(I*imaginaryPart*Pi)
          return F.Tan(F.Times(F.CC(F.C0, c.im()), S.Pi));
        }
      } else if (t.im().isZero()) {
        if (t.isIntegerResult()) {
          return F.C0;
        }
        // t - 1/2
        IExpr temp = engine.evaluate(F.Plus(t, F.CN1D2));
        if (temp.isIntegerResult()) {
          return F.CComplexInfinity;
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        try {
          return ((IInexactNumber) ast.arg1()).tan();
        } catch (ApfloatArithmeticException ae) {
          // the cosine vanishes at the precision of the argument: a pole
          return F.CComplexInfinity;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      // if (arg1.isTrigFunction() || arg1.isHyperbolicFunction()) {
      // arg1 = arg1.rewrite(ID.Exp);
      // }
      return
      // [$ (I*(E^((-I)*arg1) - E^(I*arg1)))/(E^((-I)*arg1) + E^(I*arg1)) $]
      F.Times(F.CI, F.Subtract(F.Exp(F.Times(F.CNI, arg1)), F.Exp(F.Times(F.CI, arg1))),
          F.Power(F.Plus(F.Exp(F.Times(F.CNI, arg1)), F.Exp(F.Times(F.CI, arg1))), F.CN1)); // $$;
    }
  }

  /**
   * Hyperbolic tangent
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Hyperbolic_function">Hyperbolic function</a>
   */
  private static final class Tanh extends AbstractTrigArg1
      implements INumeric, IRewrite, DoubleUnaryOperator {

    @Override
    public double applyAsDouble(double operand) {
      return Math.tanh(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      // next to a pole the usual quotient cancels to 0
      return ApcomplexNum.valueOf(arg1).tanh();
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      // the digits which the numerator exp(2x)-1 cancels for a small x are calculated in addition
      return F.num(ApfloatTrigMath.tanh(arg1, arg1.precision()));
    }

    @Override
    public IExpr e1ComplexArg(final Complex arg1) {
      return F.complexNum(arg1.tanh());
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      return F.num(Math.tanh(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.tanh(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return Negate(Tanh(negExpr));
      }
      IExpr imPart = AbstractFunctionEvaluator.getPureImaginaryPart(arg1);
      if (imPart.isPresent()) {
        // CPD-OFF closed-form tables per function
        return F.Times(F.CI, F.Tan(imPart));
      }
      if (arg1.isZero()) {
        return F.C0;
      }

      if (arg1.isPlus()) {
        IAST list = AbstractFunctionEvaluator.peelOffPlusI((IAST) arg1, engine);
        if (list.isPresent()) {
          IExpr k = list.arg1();
          // arg1 == x - k/I * Pi
          if (k.isRational()) {
            IRational t = (IRational) k;
            if (t.isLT(F.C0)) {
              // Tanh(arg1-I*Pi*IntegerPart(t) + I*Pi )
              // CPD-ON
              return F
                  // CPD-OFF closed-form tables per function
                  .Tanh(F.Plus(arg1, F.Times(F.CNI, S.Pi, t.integerPart()), F.Times(F.CI, S.Pi)));
            } else if (t.isLT(F.C1D2)) { // t < 1/2
              return F.NIL;
            } else if (t.isLT(F.C1)) { // t < 1
              // Coth(arg1-1/2*I*Pi)
              return F.Coth(F.Plus(arg1, F.Times(F.CN1D2, F.CI, S.Pi)));
              // CPD-ON
            }
            // Tanh( arg1 - I*Pi*IntegerPart(t) )
            return F.Tanh(F.Plus(arg1, F.Times(F.CNI, S.Pi, t.integerPart())));
          } else if (k.isIntegerResult()) {
            // Tanh( arg1 - list.arg2() )
            // CPD-OFF closed-form tables per function
            return F.Tanh(F.Subtract(arg1, list.arg2()));
          }
        }
      } else if (arg1.isTimes()) {
        IExpr t = AbstractFunctionEvaluator.peelOfTimes((IAST) arg1, Pi);
        if (t.isPresent()) {
          return peelOfTimesPi(t, engine);
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.tanh((IAST) arg1);
        // CPD-ON
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.tanh((IAST) arg1);
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr peelOfTimesPi(IExpr t, EvalEngine engine) {
      if (t.isComplex()) {
        IComplex c = (IComplex) t;
        IRational imaginaryPart = c.im();
        if (imaginaryPart.isInteger()) {
          // https://functions.wolfram.com/ElementaryFunctions/Tanh/04/02/03/0002/
          return F.Tanh(F.Times(c.re(), S.Pi));
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        // CPD-OFF closed-form tables per function
        return ((IInexactNumber) ast.arg1()).tanh();
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

    @Override
    public IExpr rewriteExp(IExpr arg1, EvalEngine engine) {
      return
      // [$ -(1/(E^arg1*(E^(-arg1) + E^arg1))) + E^arg1/(E^(-arg1) + E^arg1) $]
      F.Plus(
      // CPD-ON
          F.Negate(
              F.Power(F.Times(F.Exp(arg1), F.Plus(F.Exp(F.Negate(arg1)), F.Exp(arg1))), F.CN1)),
          F.Times(F.Exp(arg1), F.Power(F.Plus(F.Exp(F.Negate(arg1)), F.Exp(arg1)), F.CN1))); // $$;
    }
  }

  /**
   * <code>ArcTan(Tan(z))</code> or <code>ArcCot(Cot(z))</code>: the branch from a numeric
   * <code>Re(z)</code>, or <code>z</code> if the assumptions give <code>-Pi/2 &lt; Re(z) &lt;
   * Pi/2</code>; for <code>ArcCot</code> also <code>Re(z) == Pi/2</code> with <code>Im(z) &gt;=
   * 0</code>.
   *
   * @param arg1 <code>Tan(z)</code> or <code>Cot(z)</code>
   * @return {@link F#NIL} if neither decides
   */
  private static @AllowNIL IExpr arcTanArcCotOfTrig(final IExpr arg1) {
    if (arg1.first().isPositive()) {
      IExpr temp = arcTanArcCotInverse(arg1);
      if (temp.isPresent()) {
        return temp;
      }
    }
    final IExpr z = arg1.first();
    final IExpr zRe = S.Re.of(z);
    if (AbstractAssumptions.assumeGreaterThan(zRe, F.CNPiHalf)) {
      if (AbstractAssumptions.assumeLessThan(zRe, F.CPiHalf)) {
        return z;
      }
      // ArcCot(Cot(z)) == z also on the upper half of the line Re(z) == Pi/2: ArcCot(0) == Pi/2
      if (arg1.isAST(S.Cot, 2) && AbstractAssumptions.assumeLessEqual(zRe, F.CPiHalf)
          && AbstractAssumptions.assumeNonNegative(S.Im.of(z))) {
        return z;
      }
    }
    return F.NIL;
  }

  /**
   * Try simplifying <code>ArcTan(Tan(z))</code> or <code>ArcCot(Cot(z))</code>
   *
   * @param arg1 is assumed to be <code>Tan(z)</code> or <code>Cot(z)</code>
   * @return
   */
  // CPD-OFF closed-form tables per function
  private static @AllowNIL IExpr arcTanArcCotInverse(final IExpr arg1) {
    IExpr z = arg1.first();
    IExpr zRe = z.re();
    IExpr k = S.Quotient.of(F.Subtract(zRe, F.CPiHalf), S.Pi).inc();
    if (k.isInteger()) {
      // -Pi/2 + k*Pi
      IExpr min = S.Times.of(F.Plus(F.CN1D2, k), Pi);
      // Pi/2 + k*Pi
      IExpr max = S.Times.of(F.Plus(F.C1D2, k), Pi);
      // z - k*Pi
      IAST result = F.Subtract(z, F.Times(k, S.Pi));
      // CPD-ON
      // (-(Pi/2) + k*Pi < Re(z) < Pi/2 + k*Pi
      if (S.Less.ofQ(min, zRe) && max.greater(zRe).isTrue()) { // S.Greater.ofQ(max, zRe)) {
        // z - k*Pi
        return result;
      }

      IExpr zIm = z.im();
      // (Re(z) == -(Pi/2) + k*Pi && Im(z) < 0)
      if (zIm.isNegativeResult() && S.Equal.ofQ(zRe, min)) {
        // z - k*Pi
        return result;
      }

      if (arg1.isTan()) { // Tan(z)
        // (Re(z) == Pi/2 + k*Pi && Im(z) > 0)
        if (zIm.isPositiveResult() && S.Equal.ofQ(zRe, max)) {
          // z - k*Pi
          return result;
        }
      } else { // Cot(z)
        // (Re(z) == Pi/2 + k*Pi && Im(z) >= 0)
        if (zIm.isNonNegativeResult() && S.Equal.ofQ(zRe, max)) {
          // z - k*Pi
          return result;
        }
      }
    }
    return F.NIL;
  }

  private static IComplexNum log(final IComplexNum val) {
    if (val instanceof ApcomplexNum) {
      return ApcomplexNum.valueOf(ApcomplexMath.log(((ApcomplexNum) val).apcomplexValue()));
    }
    ComplexNum z = (ComplexNum) val;
    if (z.isNaN()) {
      return ComplexNum.NaN;
    }
    return ComplexNum.valueOf(Math.log(z.dabs()), Math.atan2(z.imDoubleValue(), z.reDoubleValue()));
  }

  /**
   * Whether the argument of <code>Csc(x)</code> or <code>Cot(x)</code> is real and not
   * <code>Pi</code> or an integer multiple <code>n*Pi</code>, where both functions have poles.
   */
  private static boolean isRealOffPiMultiples(IAST ast) {
    if (ast.argSize() >= 1) {
      IExpr x = ast.arg1();
      if (x.isRealResult()) {
        if (x == S.Pi) {
          return false;
        }
        if (x.isTimes()) {
          IAST timesAST = (IAST) x;
          IExpr t = AbstractFunctionEvaluator.peelOfTimes(timesAST, Pi);
          if (t.isInteger()) {
            return false;
          }
        }
        return true;
      }
    }
    return false;
  }

  /**
   * Try simplifying <code>ArcSin(Sin(z))</code>
   *
   * @param arg1 is assumed to be <code>Sin(z)</code>
   * @return
   */
  // CPD-OFF closed-form tables per function
  private static @AllowNIL IExpr arcSinSin(final IExpr arg1) {
    IExpr z = arg1.first();
    IExpr zRe = z.re();
    IExpr k = S.Quotient.of(F.Subtract(zRe, F.CPiHalf), S.Pi).inc();
    if (k.isInteger()) {
      // -Pi/2 + k*Pi
      IExpr min = S.Times.of(F.Plus(F.CN1D2, k), Pi);
      // Pi/2 + k*Pi
      IExpr max = S.Times.of(F.Plus(F.C1D2, k), Pi);
      // (-1)^k * (z - Pi*k)
      IAST result = F.Times(F.Power(-1, k), F.Subtract(z, F.Times(k, S.Pi)));
      // CPD-ON
      // (-(Pi/2) + k*Pi < Re(z) < Pi/2 + k*Pi
      // CPD-OFF closed-form tables per function
      if (S.Less.ofQ(min, zRe) && max.greater(zRe).isTrue()) {// S.Greater.ofQ(max, zRe)) {
        // (-1)^k * (z - Pi*k)
        return result;
      }

      IExpr zIm = z.im();
      // (Re(z) == -(Pi/2) + k*Pi && Im(z) < 0)
      if (zIm.isNonNegativeResult() && S.Equal.ofQ(zRe, min)) {
        // (-1)^k * (z - Pi*k)
        return result;
      }

      // (Re(z) == Pi/2 + k*Pi && Im(z) > 0)
      if ((zIm.isNegativeResult() || zIm.isZero()) && S.Equal.ofQ(zRe, max)) {
        // (-1)^k * (z - Pi*k)
        return result;
      }
    }
    return F.NIL;
  }
  // CPD-ON

  /**
   * Try simplifying <code>ArcCos(Cos(z))</code>
   *
   * @param arg1 is assumed to be <code>Tan(z)</code> or <code>Cot(z)</code>
   * @return
   */
  private static @AllowNIL IExpr arcCosCos(final IExpr arg1) {
    IExpr z = arg1.first();
    IExpr zRe = z.re();
    IExpr k = S.Quotient.of(F.Subtract(zRe, S.Pi), S.Pi).inc();
    if (k.isInteger()) {
      // k*Pi
      IExpr min = S.Times.of(k, Pi);
      // (k+1)*Pi
      IExpr max = S.Times.of(k.inc(), Pi);
      // (-1)^k * (z - Pi*k - Pi/2) + Pi/2
      IAST result = F.Plus(F.Times(F.Power(-1, k), F.Plus(z, F.Times(F.CN1, k, S.Pi), F.CNPiHalf)),
          F.CPiHalf);

      // (k*Pi < Re(z) < (k + 1)*Pi
      // CPD-OFF closed-form tables per function
      if (S.Less.ofQ(min, zRe) && max.greater(zRe).isTrue()) { // S.Greater.ofQ(max, zRe)) {
        return result;
      }

      IExpr zIm = z.im();
      // (Re(z) == k*Pi && Im(z) >= 0)
      if (zIm.isNonNegativeResult() && S.Equal.ofQ(zRe, min)) {
        return result;
      }

      // (Re(z) == (k + 1)*Pi && Im(z) <= 0)
      if ((zIm.isNegativeResult() || zIm.isZero()) && S.Equal.ofQ(zRe, max)) {
        return result;
      }
    }
    return F.NIL;
  }

  public static void initialize() {
    Initializer.init();
    // CPD-ON
  }

  private ExpTrigsFunctions() {}

  /**
   * <code>-2 * IntegerPart( IntegerPart(r) / 2 )</code>
   *
   * @param r a rational number
   * @return
   */
  private static IRational integerPartFolded2(IRational r) {
    return r.integerPart().multiply(F.C1D2).integerPart().multiply(F.CN2);
  }
}
