package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.Apint;
import org.apfloat.Aprational;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.PrecisionLoss;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.BigIntegerLimitExceeded;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.interfaces.IFunctionExpand;
import org.matheclipse.core.eval.interfaces.INumeric;
import org.matheclipse.core.eval.util.AbstractAssumptions;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.ComplexSym;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.external.apfloat.ApfloatAccuracy;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.IntervalSym;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.StringX;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numbertheory.GaussianInteger;
import org.matheclipse.core.numerics.utils.RealDigitsResult;

public class IntegerFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.BitAnd.setEvaluator(new BitAnd());
      S.BitClear.setEvaluator(new BitClear());
      S.BitFlip.setEvaluator(new BitFlip());
      S.BitGet.setEvaluator(new BitGet());
      S.BitLength.setEvaluator(new BitLength());
      S.BitNot.setEvaluator(new BitNot());
      S.BitOr.setEvaluator(new BitOr());
      S.BitSet.setEvaluator(new BitSet());
      S.BitShiftLeft.setEvaluator(new BitShift(true));
      S.BitShiftRight.setEvaluator(new BitShift(false));
      S.BitXor.setEvaluator(new BitXor());
      S.Ceiling.setEvaluator(new Ceiling());
      S.DigitCount.setEvaluator(new DigitCount());
      S.Floor.setEvaluator(new Floor());
      S.FractionalPart.setEvaluator(new FractionalPart());
      S.FromDigits.setEvaluator(new FromDigits());
      S.IntegerDigits.setEvaluator(new IntegerDigits());
      S.IntegerExponent.setEvaluator(new IntegerExponent());
      S.IntegerLength.setEvaluator(new IntegerLength());
      S.IntegerPart.setEvaluator(new IntegerPart());
      S.Mod.setEvaluator(new Mod());
      S.NumberDigit.setEvaluator(new NumberDigit());
      S.PowerMod.setEvaluator(new PowerMod());
      S.Quotient.setEvaluator(new Quotient());
      S.QuotientRemainder.setEvaluator(new QuotientRemainder());
      S.RealDigits.setEvaluator(new RealDigits());
      S.Round.setEvaluator(new Round());
    }
  }

  // private static IAST integerDigits(IInteger n, IInteger base, int padLeftZeros) {
  // IASTAppendable list = F.ListAlloc(16);
  // if (n.isZero()) {
  // list.append(F.C0);
  // } else {
  // if (base.equals(F.C2)) {
  // BitSet bs = integerToBitSet(n);
  // int last = 0;
  // for (int i = bs.nextSetBit(0); i >= 0; i = bs.nextSetBit(i + 1)) {
  // if (i > 0) {
  // for (int j = last; j < i; j++) {
  // list.append(F.C0);
  // }
  // }
  // last = i + 1;
  // list.append(F.C1);
  // }
  // } else {
  // while (n.isPositive()) {
  // IInteger mod = n.mod(base);
  // list.append(mod);
  // n = n.subtract(mod).div(base);
  // }
  // }
  // }
  //
  // if (padLeftZeros < list.argSize() && padLeftZeros > 0) {
  // IASTAppendable result = F.ListAlloc(list.argSize());
  // result = list.reverse(result);
  // return result.copyFrom(list.size() - padLeftZeros);
  // } else {
  // int padSizeZeros = padLeftZeros - list.argSize();
  // if (padSizeZeros < 0) {
  // padSizeZeros = 0;
  // }
  // IASTAppendable result = F.ListAlloc(list.argSize() + padSizeZeros);
  // for (int i = 0; i < padSizeZeros; i++) {
  // result.append(F.C0);
  // }
  // return list.reverse(result);
  // }
  // }

  public static java.util.BitSet integerToBitSet(int n) {
    BigInteger bn = BigInteger.valueOf(n);
    java.util.BitSet bs = fromByteArray(bn.toByteArray());
    return bs;
  }

  public static java.util.BitSet integerToBitSet(IInteger n) {
    BigInteger bn = n.toBigNumerator();
    java.util.BitSet bs = fromByteArray(bn.toByteArray());
    return bs;
  }

  /**
   * Convert a {@link BigInteger#toByteArray()} byte array to a {@link BitSet}.
   * 
   * @param bytes a {@link BigInteger#toByteArray()} byte array
   * @return
   */
  private static java.util.BitSet fromByteArray(byte[] bytes) {
    java.util.BitSet bits = new java.util.BitSet();
    for (int i = 0; i < bytes.length * 8; i++) {
      if ((bytes[bytes.length - i / 8 - 1] & (1 << (i % 8))) > 0) {
        bits.set(i);
      }
    }
    return bits;
  }

  /**
   *
   *
   * <pre>
   * BitLength(x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the number of bits needed to represent the integer <code>x</code>. The sign of <code>x
   * </code> is ignored.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; BitLength(1023)
   * 10
   *
   * &gt;&gt; BitLength(100)
   * 7
   *
   * &gt;&gt; BitLength(-5)
   * 3
   *
   * &gt;&gt; BitLength(0)
   * 0
   * </pre>
   */
  private static class BitLength extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isInteger()) {
        IInteger iArg1 = (IInteger) ast.arg1();
        BigInteger big = iArg1.toBigNumerator();
        return F.ZZ(big.bitLength());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static class BitNot extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isInteger()) {
        IInteger iArg1 = (IInteger) arg1;
        BigInteger big = iArg1.toBigNumerator();
        return F.ZZ(big.not());
      }
      if (arg1.isAST(S.BitNot, 2)) {
        return arg1.first();
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   * Simplify <code>BitAnd</code> or <code>BitOr</code> with symbolic arguments: equal arguments
   * collapse into one, the integers combine into one, the absorbing integer (<code>0</code> for
   * <code>BitAnd</code>, <code>-1</code> for <code>BitOr</code>) is the result and the neutral one
   * (<code>-1</code>, <code>0</code>) is dropped.
   *
   * @param ast the <code>BitAnd(...)</code> or <code>BitOr(...)</code> call with more than one
   *        argument, sorted because of the <code>Orderless</code> attribute
   * @param and <code>true</code> for <code>BitAnd</code>
   * @return {@link F#NIL} if nothing changes
   */
  private static @AllowNIL IExpr bitAndOr(final IAST ast, boolean and) {
    final BigInteger absorbing = and ? BigInteger.ZERO : IInteger.BI_MINUS_ONE;
    final BigInteger neutral = and ? IInteger.BI_MINUS_ONE : BigInteger.ZERO;
    BigInteger constant = null;
    int integers = 0;
    final IASTAppendable rest = F.ast(ast.head(), ast.argSize());
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      if (arg.isInteger()) {
        final BigInteger value = ((IInteger) arg).toBigNumerator();
        if (value.equals(absorbing)) {
          return F.ZZ(absorbing);
        }
        constant = constant == null ? value : and ? constant.and(value) : constant.or(value);
        integers++;
      } else if (!arg.equals(ast.get(i - 1))) {
        // the arguments are sorted, so equal ones are neighbours
        rest.append(arg);
      }
    }
    if (constant != null) {
      if (constant.equals(absorbing)) {
        return F.ZZ(absorbing);
      }
      if (!constant.equals(neutral)) {
        rest.append(F.ZZ(constant));
      }
    }
    final boolean unchanged = integers <= 1 && rest.argSize() == ast.argSize()
        && (constant == null || !constant.equals(neutral));
    if (unchanged) {
      return F.NIL;
    }
    if (rest.argSize() == 0) {
      return F.ZZ(neutral);
    }
    return rest.argSize() == 1 ? rest.arg1() : rest;
  }

  /**
   * Simplify <code>BitXor</code> with symbolic arguments: equal arguments cancel in pairs, an odd
   * number of <code>-1</code> arguments becomes a <code>BitNot</code> of the others, the other
   * integers combine into one, which is dropped if it is <code>0</code> and also becomes a
   * <code>BitNot</code> if it is <code>-1</code>.
   *
   * @param ast the <code>BitXor(...)</code> call with more than one argument, sorted because of
   *        the <code>Orderless</code> attribute
   * @return {@link F#NIL} if nothing changes
   */
  private static @AllowNIL IExpr bitXor(final IAST ast) {
    boolean not = false;
    BigInteger constant = null;
    int integers = 0;
    boolean cancelled = false;
    final IASTAppendable rest = F.ast(S.BitXor, ast.argSize());
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      if (i + 1 < ast.size() && arg.equals(ast.get(i + 1))) {
        // the arguments are sorted, so equal ones are neighbours: a pair cancels
        i++;
        cancelled = true;
        continue;
      }
      if (arg.isMinusOne()) {
        not = !not;
      } else if (arg.isInteger()) {
        final BigInteger value = ((IInteger) arg).toBigNumerator();
        constant = constant == null ? value : constant.xor(value);
        integers++;
      } else {
        rest.append(arg);
      }
    }
    if (constant != null) {
      if (constant.equals(IInteger.BI_MINUS_ONE)) {
        not = !not;
      } else if (constant.signum() != 0) {
        rest.append(F.ZZ(constant));
      }
    }
    if (!cancelled && !not && integers <= 1 && (constant == null || constant.signum() != 0)) {
      return F.NIL;
    }
    final IExpr base = rest.argSize() == 0 ? F.C0 : rest.argSize() == 1 ? rest.arg1() : rest;
    return not ? F.unaryAST1(S.BitNot, base) : base;
  }

  private static class BitAnd extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() == 0) {
        return F.CN1;
      }
      if (ast.isAST1()) {
        // an n-ary operation applied to one thing is that thing. OneIdentity does not do this on
        // its own, it speaks about pattern matching rather than evaluation.
        return ast.arg1();
      }
      return bitAndOr(ast, true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.LISTABLE, Attribute.ONEIDENTITY,
          Attribute.ORDERLESS);
    }
  }

  private static class BitOr extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() == 0) {
        return F.C0;
      }
      if (ast.isAST1()) {
        // the identity of an n-ary operation applied to one thing is that thing. OneIdentity alone
        // does not do this - it speaks about pattern matching rather than evaluation - so the rule
        // belongs here, and without it BitOr(e) stayed unevaluated for anything but an integer.
        return ast.arg1();
      }
      return bitAndOr(ast, false);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.LISTABLE, Attribute.ONEIDENTITY,
          Attribute.ORDERLESS);
    }
  }

  private static class BitXor extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() == 0) {
        return F.C0;
      }
      if (ast.isAST1()) {
        // an n-ary operation applied to one thing is that thing. OneIdentity does not do this on
        // its own, it speaks about pattern matching rather than evaluation.
        return ast.arg1();
      }
      return bitXor(ast);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.LISTABLE, Attribute.ONEIDENTITY,
          Attribute.ORDERLESS);
    }
  }

  /**
   * Base class of the bit functions <code>f(n, k)</code> for an integer <code>n</code> and a
   * machine integer bit index <code>k</code>.
   */
  private abstract static class AbstractBitIndexFunction extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isInteger()) {
        int k = ast.arg2().toMachineInt();
        if (F.isPresent(k)) {
          return evalBit((IInteger) ast.arg1(), k, engine);
        }
      }
      return F.NIL;
    }

    /**
     * Evaluate the bit function for the integer <code>value</code> and the bit index
     * <code>k</code>.
     *
     * @return {@link F#NIL} if the function stays unevaluated
     */
    abstract IExpr evalBit(IInteger value, int k, EvalEngine engine);

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static class BitSet extends AbstractBitIndexFunction {

    @Override
    @AllowNIL IExpr evalBit(IInteger value, int power2_K, EvalEngine engine) {
      if (power2_K >= 0) {
        if ((Config.MAX_BIT_LENGTH) <= power2_K) {
          BigIntegerLimitExceeded.throwIt(power2_K);
        }
        try {
          BigInteger big = value.toBigNumerator();
          return F.ZZ(big.setBit(power2_K));
        } catch (ArithmeticException ae) {
          // BigInteger#setBit() may throw ArithmeticException
          return Errors.printMessage(S.BitSet, ae, engine);
        }
      }
      return F.NIL;
    }
  }

  /**
   * <code>BitShiftLeft(n, k)</code> is <code>n*2^k</code> and <code>BitShiftRight(n, k)</code> is
   * <code>IntegerPart(n/2^k)</code> for an integer <code>n</code> and <code>n/2^k</code> for any
   * other real number. A negative <code>k</code> shifts the other way, the shift count of the one
   * argument form is <code>1</code> and a complex number is shifted part by part.
   */
  private static class BitShift extends AbstractFunctionEvaluator {
    /** <code>true</code> for <code>BitShiftLeft</code>. */
    private final boolean left;

    BitShift(boolean left) {
      this.left = left;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr n = ast.arg1();
      long k = 1;
      if (ast.isAST2()) {
        final IExpr arg2 = ast.arg2();
        if (!arg2.isNumber()) {
          return F.NIL;
        }
        if (!arg2.isInteger() || ((IInteger) arg2).bitLength() > 63) {
          // Machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "intm", ast, 2, engine);
        }
        // -Long.MIN_VALUE does not exist; a shift by Long.MAX_VALUE has the same result
        k = Math.max(((IInteger) arg2).toLong(), -Long.MAX_VALUE);
      }
      if (!left) {
        k = -k;
      }
      // k is now the exponent of the factor 2^k
      if (n.isNumber()) {
        if (n.isComplex() || n.isComplexNumeric()) {
          final INumber number = (INumber) n;
          final IExpr re = shift(number.re(), k, engine);
          final IExpr im = shift(number.im(), k, engine);
          if (re.isNumber() && im.isNumber()) {
            return engine.evaluate(F.Plus(re, F.Times(F.CI, im)));
          }
          return F.NIL;
        }
        return shift(n, k, engine);
      }
      if (n.isInfinity() || n.isNegativeInfinity() || n.isDirectedInfinity()
          || n.isIndeterminate()) {
        return n;
      }
      return F.NIL;
    }

    /** The real number <code>n</code> times <code>2^k</code>, truncated for an integer. */
    private static IExpr shift(IExpr n, long k, EvalEngine engine) {
      if (n.isZero()) {
        return n;
      }
      if (n.isInteger()) {
        final BigInteger value = ((IInteger) n).toBigNumerator();
        if (k <= 0) {
          // IntegerPart(n/2^-k): the magnitude is shifted, so a negative n truncates towards 0
          final BigInteger abs = value.abs();
          if (-k >= abs.bitLength()) {
            return F.C0;
          }
          final BigInteger magnitude = abs.shiftRight((int) -k);
          return F.ZZ(value.signum() < 0 ? magnitude.negate() : magnitude);
        }
        if (k > Config.MAX_BIT_LENGTH - value.bitLength()) {
          return overflow(engine);
        }
        return F.ZZ(value.shiftLeft((int) k));
      }
      if (Math.abs(k) > Config.MAX_BIT_LENGTH) {
        if (k > 0) {
          return overflow(engine);
        }
        if (n.isInexactNumber()) {
          // the zero of the same kind, a machine 0.0 or an arbitrary precision 0
          return n.zero();
        }
        // Underflow occurred in computation.
        Errors.printMessage(S.General, "unfl", F.CEmptyList, engine);
        return F.Underflow();
      }
      return engine.evaluate(F.Times(n, F.Power(F.C2, F.ZZ(k))));
    }

    private static IExpr overflow(EvalEngine engine) {
      // Overflow occurred in computation.
      Errors.printMessage(S.General, "ovfl", F.CEmptyList, engine);
      return F.Overflow();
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

  private static class BitClear extends AbstractBitIndexFunction {

    @Override
    @AllowNIL IExpr evalBit(IInteger value, int power2_K, EvalEngine engine) {
      if (power2_K >= 0) {
        try {
          return F.ZZ(value.toBigNumerator().clearBit(power2_K));
        } catch (ArithmeticException ae) {
          // BigInteger#clearBit() may throw ArithmeticException
          return Errors.printMessage(S.BitClear, ae, engine);
        }
      }
      return F.NIL;
    }
  }

  private static class BitFlip extends AbstractBitIndexFunction {

    @Override
    IExpr evalBit(IInteger value, int power2_K, EvalEngine engine) {
      BigInteger big = value.toBigNumerator();
      final int bit;
      if (power2_K >= 0) {
        bit = power2_K;
      } else {
        bit = big.bitLength() + power2_K;
        if (bit < 0) {
          return value;
        }
      }
      try {
        return F.ZZ(big.flipBit(bit));
      } catch (ArithmeticException ae) {
        // BigInteger#flipBit() may throw ArithmeticException
        return Errors.printMessage(S.BitFlip, ae, engine);
      }
    }
  }

  private static class BitGet extends AbstractBitIndexFunction {

    @Override
    @AllowNIL IExpr evalBit(IInteger value, int power2_K, EvalEngine engine) {
      if (power2_K >= 0) {
        return value.isBitSet(power2_K) ? F.C1 : F.C0;
      }
      return F.NIL;
    }
  }

  /**
   *
   *
   * <pre>
   * Ceiling(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the first integer greater than or equal <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Ceiling(expr, a)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the first multiple of <code>a</code> greater than or equal to <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Ceiling(1/3)
   * 1
   *
   * &gt;&gt; Ceiling(-1/3)
   * 0
   *
   * &gt;&gt; Ceiling(1.2)
   * 2
   *
   * &gt;&gt; Ceiling(3/2)
   * 2
   * </pre>
   *
   * <p>
   * For complex <code>expr</code>, take the ceiling of real and imaginary parts.<br>
   *
   * <pre>
   * &gt;&gt; Ceiling(1.3 + 0.7*I)
   * 2+I
   *
   * &gt;&gt; Ceiling(10.4, -1)
   * 10
   *
   * &gt;&gt; Ceiling(-10.4, -1)
   * -11
   * </pre>
   */
  private static final class Ceiling extends AbstractFunctionEvaluator implements INumeric {

    private static final class CeilingPlusFunction implements Function<IExpr, IExpr> {
      @Override
      public @AllowNIL IExpr apply(IExpr expr) {
        if (expr.isInteger()) {
          return expr;
        }
        return F.NIL;
      }
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.ceil(stack[top]);
    }

    /**
     * Returns the smallest (closest to negative infinity) <code>IReal</code> value that is not less
     * than <code>this</code> and is equal to a mathematical integer.
     *
     * <p>
     * See <a href="http://en.wikipedia.org/wiki/Floor_and_ceiling_functions">Wikipedia - Floor and
     * ceiling functions</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        if (ast.isAST2()) {
          // Ceiling(0.6, 0.2) is 3*0.2, because 0.6/0.2 is 2.9999999999999996
          return multipleOf(S.Ceiling, ast, engine);
        }
        IExpr arg1 = engine.evaluateNIL(ast.arg1());
        if (arg1.isPresent()) {
          return evalCeiling(arg1, engine).orElseGet(() -> F.Ceiling(arg1));
        }
        return evalCeiling(ast.arg1(), engine);
      } catch (ArithmeticException ae) {
        // IReal#floor() or #ceil() may throw ArithmeticException
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    public @AllowNIL IExpr evalCeiling(IExpr arg1, EvalEngine engine) {
      if (arg1.isNumber()) {
        return ((INumber) arg1).ceilFraction();
      }
      INumber number = roundingValue(arg1, engine);
      IExpr exact = exactInteger(S.Ceiling, S.Ceiling, arg1, number, engine);
      if (exact != null) {
        return exact;
      }
      if (number != null) {
        IExpr ceiling = number.ceilFraction();
        if (ceiling.equals(number.floorFraction())
            && CompareUtil.numericSign(engine.evaluate(F.Subtract(arg1, ceiling)), engine) == 1) {
          // the value was rounded to this integer, but lies above it: Ceiling(1+Pi^(-1000))
          return ceiling.inc();
        }
        return ceiling;
      }

      if (arg1.isIntegerResult()) {
        return arg1;
      }
      if (arg1.isDirectedInfinity() && arg1.argSize() == 1) {
        return arg1;
      }
      if (arg1.isComplexInfinity()) {
        return arg1;
      }

      if (arg1.isPlus()) {
        IASTAppendable[] splittedPlus = ((IAST) arg1).filterNIL(new CeilingPlusFunction());
        if (splittedPlus[0].size() > 1) {
          if (splittedPlus[1].size() > 1) {
            splittedPlus[0].append(F.Ceiling(splittedPlus[1].oneIdentity0()));
          }
          return splittedPlus[0];
        }
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return F.Negate(F.Floor(negExpr));
      }
      if (arg1.isInterval()) {
        return IntervalSym.mapSymbol(S.Ceiling, (IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.mapIntegerFunctionToInterval(S.Ceiling, (IAST) arg1, engine);
      }
      if (arg1.isQuantity()) {
        return org.matheclipse.core.units.QuantityOps.mapMagnitude((IAST) arg1, S.Ceiling, engine);
      }

      IAssumptions assumptions = engine.getAssumptions();
      if (assumptions != null) {
        IAST interval = assumptions.intervalData(arg1);
        if (interval.isPresent()) {
          IInteger ceiling = IntervalDataSym.mapIntegerFunction(S.Ceiling, interval, engine);
          return ceiling != null ? ceiling : F.NIL;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION, Attribute.HOLDREST);
      super.setUp(newSymbol);
    }
  }

  private static class DigitCount extends AbstractFunctionEvaluator {

    /** The largest base for which the list of all digit counts is built. */
    private static final int MAX_DIGIT_COUNT_BASE = 1 << 24;

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        return arg1.mapThread(ast, 1);
      }
      IExpr base = F.C10;
      int radix = 10;
      if (ast.size() >= 3) {
        base = ast.arg2();
        radix = base.toIntDefault();
        if (radix < 2) {
          if (base.isNumber() || base.isList()) {
            // Requested base `1` in `2` should be between 2 and `3`.
            return Errors.printMessage(S.DigitCount, "base",
                F.list(base, ast, F.ZZ(Integer.MAX_VALUE)), engine);
          }
          return F.NIL;
        }
      }
      if (ast.argSize() >= 3 && ast.arg3().isList()) {
        return ast.arg3().mapThread(ast, 3);
      }
      IAST digits;
      if (arg1.isInteger()) {
        // DigitCount(n, b, d, len) counts in the last len digits, padded with zeros on the left
        IExpr result = ast.argSize() == 4 ? S.IntegerDigits.of(engine, arg1, base, ast.arg4())
            : S.IntegerDigits.of(engine, arg1, base);
        if (!result.isList()) {
          return F.NIL;
        }
        digits = (IAST) result;
      } else if (arg1.isReal() && !arg1.isRational()) {
        // DigitCount(x, b, d, len) counts in the first len digits
        IExpr result = ast.argSize() == 4 ? S.RealDigits.of(engine, arg1, base, ast.arg4())
            : S.RealDigits.of(engine, arg1, base);
        if (!result.isList() || !result.first().isList()) {
          return F.NIL;
        }
        digits = (IAST) result.first();
      } else {
        if (arg1.isNumber()) {
          // Integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.DigitCount, "int", ast, 1, engine);
        }
        return F.NIL;
      }

      if (ast.argSize() >= 3) {
        int d = ast.arg3().toIntDefault();
        if (d < 0 || d >= radix) {
          return F.NIL;
        }
        int count = 0;
        for (int i = 1; i < digits.size(); i++) {
          if (digits.get(i).toIntDefault() == d) {
            count++;
          }
        }
        return F.ZZ(count);
      }
      if (Config.MAX_AST_SIZE < radix || radix > MAX_DIGIT_COUNT_BASE) {
        ASTElementLimitExceeded.throwIt(radix);
      }
      int[] counts = new int[radix];
      for (int i = 1; i < digits.size(); i++) {
        int k = digits.get(i).toIntDefault();
        if (k < 0 || k >= radix) {
          return F.NIL;
        }
        counts[k]++;
      }
      // the counts of the digits 1, 2, ..., radix-1, 0
      IASTAppendable result = F.ListAlloc(radix);
      for (int k = 1; k < radix; k++) {
        result.append(counts[k]);
      }
      result.append(counts[0]);
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }
  }

  /**
   *
   *
   * <pre>
   * IntegerDigits(n, base)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list of integer digits for <code>n</code> under <code>base</code>.
   *
   * </blockquote>
   *
   * <pre>
   * IntegerDigits(n, base, padLeft)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * pads the result list on the left with maximum <code>padLeft</code> zeros.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; IntegerDigits(123)
   * {1,2,3}
   *
   * &gt;&gt; IntegerDigits(-123)
   * {1,2,3}
   *
   * &gt;&gt; IntegerDigits(123, 2)
   * {1,1,1,1,0,1,1}
   *
   * &gt;&gt; IntegerDigits(123, 2, 10)
   * {0,0,0,1,1,1,1,0,1,1}
   *
   * &gt;&gt; IntegerDigits({123,456,789}, 2, 10)
   * {{0,0,0,1,1,1,1,0,1,1},{0,1,1,1,0,0,1,0,0,0},{1,1,0,0,0,1,0,1,0,1}}
   * </pre>
   */
  private static class IntegerDigits extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      int base = 10;
      // the base, if it is greater than 36
      java.math.BigInteger radix = null;
      int padLeftZeros = 0;
      if (ast.argSize() >= 2 && ast.arg2().isAST(S.MixedRadix, 2)) {
        return mixedRadixDigits(ast, engine);
      }
      if (ast.argSize() >= 2) {
        if (ast.arg2().isInteger() && ((IInteger) ast.arg2()).isGT(F.ZZ(36))) {
          radix = ((IInteger) ast.arg2()).toBigNumerator();
        } else {
          base = ast.arg2().toMachineInt();
        }
        if (base < 2) {
          // Base `1` is not an integer greater than `2`.
          return Errors.printMessage(S.IntegerDigits, "ibase", F.List(ast.arg2(), F.C1), engine);
        }
        if (radix != null && !ast.arg1().isInteger()) {
          // `1` currently not supported in `2`.
          return Errors.printMessage(S.IntegerDigits, "unsupported",
              F.List("Base greater than 36", "IntegerDigits"), engine);
        }
      }
      if (ast.isAST3()) {
        padLeftZeros = ast.arg3().toMachineInt();
        if (padLeftZeros < 0) {
          return F.NIL;
        }
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isInteger()) {
        IInteger n = ((IInteger) arg1).abs();

        IASTAppendable digitsList = null;
        if (radix != null) {
          // apfloat carries a radix only up to 36, and an integer needs no apfloat: dividing it
          // by the base until nothing is left answers its digits. A base above 36 is how a short
          // identifier is written out of a long number.
          digitsList = bigIntegerDigits(n, radix);
        } else {
          Apfloat apfloat = new Apint(n.toBigNumerator());
          RealDigitsResult rd = RealDigitsResult.create(apfloat, base);
          if (rd != null) {
            digitsList = rd.getDigitsList();
          }
        }
        if (digitsList != null) {

          if (padLeftZeros < digitsList.argSize() && padLeftZeros > 0) {
            return digitsList.subList(digitsList.size() - padLeftZeros);
          } else {
            int padSizeZeros = padLeftZeros - digitsList.argSize();
            if (padSizeZeros < 0) {
              padSizeZeros = 0;
            }
            for (int i = 0; i < padSizeZeros; i++) {
              digitsList.append(1, F.C0);
            }
            return digitsList;
          }
        }
      }
      return F.NIL;
    }

    /**
     * <code>IntegerDigits(n, MixedRadix({b1, ..., bk}), len)</code> - the digits
     * <code>{d0, d1, ..., dk}</code> of <code>Abs(n) = (((d0*b1 + d1)*b2 + d2)...)*bk + dk</code>
     * without leading zeros, padded on the left to <code>len</code> if it is given.
     */
    private static @AllowNIL IExpr mixedRadixDigits(IAST ast, EvalEngine engine) {
      IExpr radixList = ast.arg2().first();
      if (!ast.arg1().isInteger() || !radixList.isList()) {
        return F.NIL;
      }
      IAST radices = (IAST) radixList;
      java.math.BigInteger[] bases = new java.math.BigInteger[radices.argSize()];
      for (int i = 1; i < radices.size(); i++) {
        IExpr radix = radices.get(i);
        // the digit of a radix 1 is always 0
        if (!radix.isInteger() || !radix.isPositive()) {
          // The mixed radix specification `1` must contain a list of positive machine integers.
          return Errors.printMessage(S.IntegerDigits, "imxrds", F.List(ast.arg2()), engine);
        }
        bases[i - 1] = ((IInteger) radix).toBigNumerator();
      }
      int length = -1;
      if (ast.isAST3()) {
        length = ast.arg3().toIntDefault();
        if (length < 0) {
          return F.NIL;
        }
      }
      java.math.BigInteger value = ((IInteger) ast.arg1()).toBigNumerator().abs();
      java.util.ArrayList<java.math.BigInteger> digits = new java.util.ArrayList<>();
      // least significant digit first
      for (int i = bases.length - 1; i >= 0; i--) {
        java.math.BigInteger[] qr = value.divideAndRemainder(bases[i]);
        digits.add(qr[1]);
        value = qr[0];
      }
      digits.add(value);
      int size = digits.size();
      while (size > 1 && digits.get(size - 1).signum() == 0) {
        size--;
      }
      if (length >= 0) {
        while (digits.size() < length) {
          digits.add(java.math.BigInteger.ZERO);
        }
        size = length;
      }
      IASTAppendable result = F.ListAlloc(size);
      for (int i = size - 1; i >= 0; i--) {
        result.append(F.ZZ(digits.get(i)));
      }
      return result;
    }

    /** The digits of a non-negative integer in any base, most significant first. */
    private static IASTAppendable bigIntegerDigits(IInteger n, java.math.BigInteger radix) {
      java.math.BigInteger value = n.toBigNumerator();
      java.util.ArrayList<java.math.BigInteger> digits = new java.util.ArrayList<>();
      if (value.signum() == 0) {
        digits.add(java.math.BigInteger.ZERO);
      }
      while (value.signum() > 0) {
        java.math.BigInteger[] divideAndRemainder = value.divideAndRemainder(radix);
        digits.add(divideAndRemainder[1]);
        value = divideAndRemainder[0];
      }
      IASTAppendable result = F.ListAlloc(digits.size());
      for (int i = digits.size() - 1; i >= 0; i--) {
        result.append(F.ZZ(digits.get(i)));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   *
   *
   * <pre>
   * IntegerExponent(n, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the highest exponent of <code>b</code> that divides <code>n</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; IntegerExponent(16, 2)
   * 4
   * &gt;&gt; IntegerExponent(-510000)
   * 4
   * &gt;&gt; IntegerExponent(10, b)
   * IntegerExponent(10, b)
   * </pre>
   */
  private static class IntegerExponent extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IInteger base = F.C10;
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        if (arg2.isInteger() && ((IInteger) arg2).compareInt(1) > 0) {
          base = (IInteger) arg2;
        } else if (arg2.isNumber()) {
          // Base `1` is not an integer greater than `2`.
          return Errors.printMessage(ast.topHead(), "ibase", F.list(arg2, F.C1), engine);
        } else {
          return F.NIL;
        }
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isInteger()) {
        return ((IInteger) arg1).exponent(base);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   *
   *
   * <pre>
   * Floor(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the smallest integer less than or equal <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Floor(expr, a)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the smallest multiple of <code>a</code> less than or equal to <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Floor(1/3)
   * 0
   *
   * &gt;&gt; Floor(-1/3)
   * -1
   *
   * &gt;&gt; Floor(10.4)
   * 10
   *
   * &gt;&gt; Floor(10/3)
   * 3
   *
   * &gt;&gt; Floor(10)
   * 10
   *
   * &gt;&gt; Floor(21, 2)
   * 20
   *
   * &gt;&gt; Floor(2.6, 0.5)
   * 2.5
   *
   * &gt;&gt; Floor(-10.4)
   * -11
   * </pre>
   *
   * <p>
   * For complex <code>expr</code>, take the floor of real an imaginary parts.<br>
   *
   * <pre>
   * &gt;&gt; Floor(1.5 + 2.7*I)
   * 1+I*2
   * </pre>
   *
   * <p>
   * For negative <code>a</code>, the smallest multiple of <code>a</code> greater than or equal to
   * <code>expr</code> is returned.<br>
   *
   * <pre>
   * &gt;&gt; Floor(10.4, -1)
   * 11
   *
   * &gt;&gt; Floor(-10.4, -1)
   * -10
   * </pre>
   */
  private static final class Floor extends AbstractFunctionEvaluator implements INumeric {

    private static final class FloorPlusFunction implements Function<IExpr, IExpr> {
      @Override
      public @AllowNIL IExpr apply(IExpr expr) {
        if (expr.isInteger()) {
          return expr;
        }
        return F.NIL;
      }
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.floor(stack[top]);
    }

    /**
     * Returns the largest (closest to positive infinity) <code>IReal</code> value that is not
     * greater than <code>this</code> and is equal to a mathematical integer.
     *
     * <p>
     * See <a href="http://en.wikipedia.org/wiki/Floor_and_ceiling_functions">Wikipedia - Floor and
     * ceiling functions</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        if (ast.isAST2()) {
          // Floor(0.7, 0.1) is 6*0.1, because 0.7/0.1 is 6.999999999999999
          return multipleOf(S.Floor, ast, engine);
        }
        // IExpr arg1 = engine.evaluateNIL(ast.arg1());
        // if (arg1.isPresent()) {
        // return evalFloor(arg1).orElseGet(() -> F.Floor(arg1));
        // }
        return evalFloor(ast.arg1(), engine);
      } catch (ArithmeticException ae) {
        // IReal#floor() may throw ArithmeticException
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    public static @AllowNIL IExpr evalFloor(IExpr arg1, EvalEngine engine) {
      if (arg1.isNumber()) {
        return ((INumber) arg1).floorFraction();
      }
      INumber number = roundingValue(arg1, engine);
      IExpr exact = exactInteger(S.Floor, S.Floor, arg1, number, engine);
      if (exact != null) {
        return exact;
      }
      if (number != null) {
        IExpr floor = number.floorFraction();
        if (floor.equals(number.ceilFraction())
            && CompareUtil.numericSign(engine.evaluate(F.Subtract(arg1, floor)), engine) == -1) {
          // the value was rounded to this integer, but lies below it: Floor(1-Pi^(-1000))
          return floor.dec();
        }
        return floor;
      }
      if (arg1.isIntegerResult()) {
        return arg1;
      }
      if (arg1.isDirectedInfinity() && arg1.argSize() == 1) {
        return arg1;
      }
      if (arg1.isComplexInfinity()) {
        return arg1;
      }
      if (arg1.isPlus()) {
        IASTAppendable[] splittedPlus = ((IAST) arg1).filterNIL(new FloorPlusFunction());
        if (splittedPlus[0].size() > 1) {
          if (splittedPlus[1].size() > 1) {
            splittedPlus[0].append(F.Floor(splittedPlus[1].oneIdentity0()));
          }
          return splittedPlus[0];
        }
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return F.Negate(F.Ceiling(negExpr));
      }
      if (arg1.isInterval()) {
        return IntervalSym.mapSymbol(S.Floor, (IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        return IntervalDataSym.mapIntegerFunctionToInterval(S.Floor, (IAST) arg1, engine);
      }
      if (arg1.isQuantity()) {
        return org.matheclipse.core.units.QuantityOps.mapMagnitude((IAST) arg1, S.Floor, engine);
      }
      IAssumptions assumptions = engine.getAssumptions();
      if (assumptions != null) {
        IAST interval = assumptions.intervalData(arg1);
        if (interval.isPresent()) {
          IInteger floor = IntervalDataSym.mapIntegerFunction(S.Floor, interval, engine);
          return floor != null ? floor : F.NIL;
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION, Attribute.HOLDREST);
      super.setUp(newSymbol);
    }
  }

  /**
   *
   *
   * <pre>
   * FractionalPart(number)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the fractional part of a <code>number</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FractionalPart(1.5)
   * 0.5
   * </pre>
   */
  private static class FractionalPart extends AbstractFunctionEvaluator {

    /**
     * Determine <code>FractionalPart(expr)</code> from an assumed value of
     * <code>Mod(expr, 1)</code>.
     *
     * <p>
     * <code>Mod(x, 1)</code> measures from the next integer below <code>x</code> and is therefore
     * never negative, while <code>FractionalPart(x)</code> truncates towards <code>0</code>:
     * <code>Mod(-2.6, 1) == 0.4</code> but <code>FractionalPart(-2.6) == -0.6</code>. The two
     * differ by <code>1</code> for a negative <code>x</code> with a non vanishing fractional part,
     * so the sign of <code>expr</code> decides which of them applies.
     *
     * @param expr
     * @param engine
     * @return {@link F#NIL} if no assumption determines the value
     */
    private static @AllowNIL IExpr fractionalPartFromAssumptions(IExpr expr, EvalEngine engine) {
      IAssumptions assumptions = engine.getAssumptions();
      if (assumptions == null) {
        return F.NIL;
      }
      IAST interval = assumptions.intervalData(F.Mod(expr, F.C1));
      if (interval.isNIL()) {
        return F.NIL;
      }
      IExpr value = IntervalDataSym.toSinglePoint(interval);
      if (!value.isReal() || value.isZero()) {
        return F.NIL;
      }
      if (expr.isNonNegativeResult()) {
        return value;
      }
      if (expr.isNegativeResult()) {
        return engine.evaluate(F.Subtract(value, F.C1));
      }
      return F.NIL;
    }

    /**
     * The fractional parts of the numbers in the parts of <code>Interval({a,b},...)</code>. They
     * grow from <code>0</code> to <code>1</code> between two nonnegative integers and from
     * <code>-1</code> to <code>0</code> between two negative ones.
     *
     * @return {@link F#NIL} if an end is no real number
     */
    private static @AllowNIL IExpr fractionalPartOfInterval(IAST interval, EvalEngine engine) {
      final IASTAppendable result = F.ast(S.Interval, interval.argSize() + 1);
      for (IExpr part : interval) {
        if (!part.isList2()) {
          return F.NIL;
        }
        final IExpr low = part.first();
        final IExpr high = part.second();
        if (!low.isRealResult() && !low.isNegativeInfinity()
            || !high.isRealResult() && !high.isInfinity()) {
          return F.NIL;
        }
        if (engine.evalTrue(F.Less(low, F.C0))) {
          final IExpr end = engine.evalTrue(F.Less(high, F.C0)) ? F.Negate(high) : F.C0;
          appendFractionalParts(result, end, F.Negate(low), true, engine);
        }
        if (engine.evalTrue(F.GreaterEqual(high, F.C0))) {
          final IExpr start = engine.evalTrue(F.Greater(low, F.C0)) ? low : F.C0;
          appendFractionalParts(result, start, high, false, engine);
        }
      }
      return result.argSize() > 0 ? result : F.NIL;
    }

    /** The fractional parts of <code>low&lt;=x&lt;=high</code> with <code>low&gt;=0</code>. */
    private static void appendFractionalParts(IASTAppendable result, IExpr low, IExpr high,
        boolean negate, EvalEngine engine) {
      final IExpr crossed = high.isInfinity() || engine.evaluate(high).isInfinity() ? F.C2
          : engine.evaluate(F.Subtract(F.Floor(high), F.Floor(low)));
      if (crossed.isZero()) {
        appendPart(result, F.FractionalPart(low), F.FractionalPart(high), negate);
      } else if (crossed.isOne()) {
        appendPart(result, F.C0, F.FractionalPart(high), negate);
        appendPart(result, F.FractionalPart(low), F.C1, negate);
      } else {
        appendPart(result, F.C0, F.C1, negate);
      }
    }

    private static void appendPart(IASTAppendable result, IExpr low, IExpr high, boolean negate) {
      result.append(negate ? F.list(F.Negate(high), F.Negate(low)) : F.list(low, high));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isNumber()) {
        // Note: fractional part for a complex number returns a new complex number with the
        // fractional parts of
        // the real and imaginary part.
        return ((INumber) arg1).fractionalPart();
      }
      if (arg1.isInfinity() || arg1.isComplexInfinity()) {
        return F.Interval(F.list(F.C0, F.C1));
      }
      if (arg1.isNegativeInfinity()) {
        return F.Interval(F.list(F.CN1, F.C0));
      }
      if (arg1.isDirectedInfinity(F.CI)) {
        return F.Times(F.CI, F.Interval(F.list(F.C0, F.C1)));
      }
      if (arg1.isDirectedInfinity(F.CNI)) {
        return F.Times(F.CNI, F.Interval(F.list(F.C0, F.C1)));
      }
      if (arg1.isIntegerResult()) {
        return F.C0;
      }
      IExpr assumedPart = fractionalPartFromAssumptions(arg1, engine);
      if (assumedPart.isPresent()) {
        return assumedPart;
      }
      if (arg1.isInterval()) {
        return fractionalPartOfInterval((IAST) arg1, engine);
      }
      if (arg1.isQuantity()) {
        IAST quantity = (IAST) arg1;
        IExpr fractionalPart = S.FractionalPart.of(engine, quantity.arg1());
        return F.Quantity(fractionalPart, quantity.arg2());
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return F.Negate(F.FractionalPart(negExpr));
      }
      // if (arg1.isPlus() && arg1.first().isInteger()) {
      // }
      try {
        INumber rounding = roundingValue(arg1, engine);
        IExpr exact = exactInteger(S.IntegerPart, S.FractionalPart, arg1, rounding, engine);
        if (exact != null) {
          // the integer part of the value, which decides it beyond the rounding of a machine value
          if (exact.isNIL()) {
            return F.NIL;
          }
          return exact.isZero() ? arg1 : F.Subtract(arg1, exact);
        }
        IReal realNumber =
            rounding != null && rounding.isReal() ? (IReal) rounding : arg1.evalReal();
        if (realNumber != null) {
          if (realNumber.isRangeExclExcl(F.CN1, F.C1)) {
            // arg1 is in the interval ]-1, 1[
            return arg1;
          }
          IInteger intValue = realNumber.integerPart();
          return F.Subtract(arg1, intValue);
        } else {
          Complex complexNumber = arg1.evalfc();
          if (complexNumber != null) {
            double re = complexNumber.getReal();
            double im = complexNumber.getImaginary();
            if (re > -1.0 && re < 1.0 && im > -1.0 && im < 1.0) {
              // arg1 is in the interval ]-1, 1[
              return arg1;
            }
            INumber intValue = F.complexNum(complexNumber).integerPart();
            return F.Subtract(arg1, intValue);
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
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

  private static class FromDigits extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IAST dense = SparseArrayExpr.withDenseArguments(ast);
      if (dense.isPresent()) {
        return dense;
      }
      IExpr base = F.C10;
      if (ast.size() >= 3) {
        base = ast.arg2();
      }
      IExpr arg1 = ast.arg1();
      if (base.isAST(S.MixedRadix, 2)) {
        return fromMixedRadix(arg1, base.first(), engine);
      }
      if (arg1.isString()) {
        String str = arg1.toString();
        if (base.isString("Roman")) {
          return S.FromRomanNumeral.of(engine, arg1);
        }
        if (base.isString()) {
          return F.NIL;
        }
        IASTAppendable digitsList = F.ListAlloc(str.length());
        for (int i = 0; i < str.length(); i++) {
          int digit = Character.digit(str.charAt(i), 36);
          if (digit < 0) {
            return F.NIL;
          }
          digitsList.append(digit);
        }
        return fromDigits(digitsList, base, engine);
      }
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        if (list.isList2() && list.arg1().isList()) {
          // {digits, exponent}
          return fromMantissa((IAST) list.arg1(), list.arg2(), base, engine);
        }
        return fromDigits(list, base, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /**
     * <code>FromDigits({d0, d1, ..., dm}, MixedRadix({b1, ..., bk}))</code> - the digits are aligned
     * on the right with the radices, the last digit counts units.
     */
    private static @AllowNIL IExpr fromMixedRadix(IExpr digitList, IExpr radixList,
        EvalEngine engine) {
      if (!digitList.isList() || !radixList.isList()) {
        return F.NIL;
      }
      IAST digits = (IAST) digitList;
      IAST radices = (IAST) radixList;
      if (digits.argSize() > radices.argSize() + 1) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(digits.argSize());
      IExpr weight = F.C1;
      int r = radices.argSize();
      for (int i = digits.argSize(); i >= 1; i--) {
        sum.append(F.Times(digits.get(i), weight));
        if (r >= 1) {
          weight = F.Times(weight, radices.get(r--));
        }
      }
      return engine.evaluate(sum.oneIdentity0());
    }

    /**
     * The value of <code>0.d1 d2 ... dk (r1 ... rj)</code> times <code>base^exponent</code>, where
     * the optional trailing sublist <code>{r1, ..., rj}</code> repeats forever.
     */
    private static IExpr fromMantissa(IAST digits, IExpr exponent, IExpr base,
        EvalEngine engine) {
      IAST recurring = F.CEmptyList;
      int k = digits.argSize();
      if (k > 0 && digits.last().isList()) {
        recurring = (IAST) digits.last();
        k--;
      }
      IASTAppendable leading = F.ListAlloc(k);
      for (int i = 1; i <= k; i++) {
        // only the last sublist recurs, any other one is a digit
        leading.append(digits.get(i));
      }
      IExpr value = F.Times(fromDigits(leading, base, engine), F.Power(base, F.ZZ(-k)));
      if (recurring.argSize() > 0) {
        int j = recurring.argSize();
        // r1 ... rj / (base^k * (base^j - 1))
        value = F.Plus(value, F.Times(fromDigits(recurring, base, engine), F.Power(base, F.ZZ(-k)),
            F.Power(F.Plus(F.Power(base, F.ZZ(j)), F.CN1), F.CN1)));
      }
      return engine.evaluate(F.Times(value, F.Power(base, exponent)));
    }

    /** Horner's rule <code>(...((d1*base + d2)*base + d3)...)</code>. */
    private static IExpr fromDigits(IAST list, IExpr base, EvalEngine engine) {
      int n = list.argSize();
      if (n == 0) {
        return F.C0;
      }
      if (base.isInteger() && list.forAll(x -> x.isInteger())) {
        BigInteger b = ((IInteger) base).toBigNumerator();
        BigInteger[] d = new BigInteger[n];
        for (int i = 0; i < n; i++) {
          d[i] = ((IInteger) list.get(i + 1)).toBigNumerator();
        }
        return F.ZZ(horner(d, 0, n, b));
      }
      if (!base.isNumber()) {
        // a symbolic base gives the polynomial d1*base^(n-1) + ... + dn
        IASTAppendable sum = F.PlusAlloc(n);
        for (int i = 1; i <= n; i++) {
          sum.append(F.Times(list.get(i), F.Power(base, F.ZZ(n - i))));
        }
        return engine.evaluate(sum);
      }
      IExpr result = list.arg1();
      for (int i = 2; i <= n; i++) {
        result = engine.evaluate(F.Plus(F.Times(base, result), list.get(i)));
      }
      return engine.evaluate(result);
    }

    /** Horner's rule for <code>d[from..to)</code>, split in halves for long digit lists. */
    private static BigInteger horner(BigInteger[] d, int from, int to, BigInteger base) {
      if (to - from <= 64) {
        BigInteger result = BigInteger.ZERO;
        for (int i = from; i < to; i++) {
          result = result.multiply(base).add(d[i]);
        }
        return result;
      }
      int mid = (from + to) >>> 1;
      BigInteger high = horner(d, from, mid, base);
      BigInteger low = horner(d, mid, to, base);
      return high.multiply(base.pow(to - mid)).add(low);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * IntegerLength(x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the number of digits in the base-10 representation of <code>x</code>.
   *
   * </blockquote>
   *
   * <pre>
   * IntegerLength(x, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the number of base-<code>b</code> digits in <code>x</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; IntegerLength(123456)
   * 6
   *
   * &gt;&gt; IntegerLength(10^10000)
   * 10001
   *
   * &gt;&gt; IntegerLength(-10^1000)
   * 1001
   * </pre>
   *
   * <p>
   * <code>IntegerLength</code> with base <code>2</code>:
   *
   * <pre>
   * &gt;&gt; IntegerLength(8, 2)
   * 4
   * </pre>
   *
   * <p>
   * Check that <code>IntegerLength</code> is correct for the first 100 powers of 10:
   *
   * <pre>
   * &gt;&gt; IntegerLength /@ (10 ^ Range(100)) == Range(2, 101)
   * True
   * </pre>
   *
   * <p>
   * The base must be greater than <code>1</code>:
   *
   * <pre>
   * &gt;&gt; IntegerLength(3, -2)
   * IntegerLength(3, -2)
   * </pre>
   *
   * <p>
   * '0' is a special case:
   *
   * <pre>
   * &gt;&gt; IntegerLength(0)
   * 0
   *
   * &gt;&gt; IntegerLength /@ (10 ^ Range(100) - 1) == Range(1, 100)
   * True
   * </pre>
   */
  private static class IntegerLength extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isInteger()) {
        IInteger radix = F.C10;
        if (ast.isAST2()) {
          if (ast.arg2().isInteger()) {
            radix = ((IInteger) ast.arg2());
          } else {
            return F.NIL;
          }
        }
        if (radix.isLT(F.C2)) {
          // Base `1` is not an integer greater than `2`.
          return Errors.printMessage(S.IntegerLength, "ibase", F.List(radix, F.C1));
        }
        IInteger iArg1 = (IInteger) ast.arg1();
        if (iArg1.isZero()) {
          // Zero has no digits
          return F.C0;
        }
        long l = iArg1.integerLength(radix);

        return F.ZZ(l);
      }
      return F.NIL;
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

  /**
   *
   *
   * <pre>
   * IntegerPart(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * for real <code>expr</code> return the integer part of <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; IntegerPart(2.4)
   * 2
   *
   * &gt;&gt; IntegerPart(-9/4)
   * -2
   * </pre>
   */
  private static class IntegerPart extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IExpr arg1 = ast.arg1();
        if (arg1.isNumber()) {
          // Note: fractional part for a complex number returns a new complex number with the
          // fractional parts
          // of
          // the real and imaginary part.
          return ((INumber) arg1).integerPart();
        }
        // arg1 = engine.evaluateNIL(arg1);
        // if (arg1.isNIL()) {
        // arg1 = ast.arg1();
        // }
        if (arg1.isIntegerResult()) {
          return arg1;
        }
        if (arg1.isInfinity() || arg1.isNegativeInfinity() || arg1.isComplexInfinity()
            || arg1.isDirectedInfinity(F.CI) || arg1.isDirectedInfinity(F.CNI)
            || arg1.isAST(S.IntegerPart, 2)) {
          return arg1;
        }
        IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
        if (negExpr.isPresent()) {
          return F.Negate(F.IntegerPart(negExpr));
        }
        if (arg1.isInterval()) {
          return IntervalSym.mapSymbol(S.IntegerPart, (IAST) arg1);
        }
        if (arg1.isIntervalData()) {
          return IntervalDataSym.mapIntegerFunctionToInterval(S.IntegerPart, (IAST) arg1, engine);
        }
        if (arg1.isQuantity()) {
          IAST quantity = (IAST) arg1;
          IExpr integerPart = S.IntegerPart.of(engine, quantity.arg1());
          return F.Quantity(integerPart, quantity.arg2());
        }

        if (!arg1.isNumericFunction()) {
          // a symbolic argument like `x` stays unevaluated
          return F.NIL;
        }
        final INumber rounding = roundingValue(arg1, engine);
        final IExpr exact = exactInteger(S.IntegerPart, S.IntegerPart, arg1, rounding, engine);
        if (exact != null) {
          return exact;
        }
        final IReal realNumber =
            rounding != null && rounding.isReal() ? (IReal) rounding : arg1.evalReal();
        if (realNumber != null) {
          return realNumber.integerPart();
        } else {
          Complex complexNumber = arg1.evalfc();
          if (complexNumber != null) {
            return F.complexNum(complexNumber).integerPart();
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // IReal#floor() or #ceil() may throw ArithmeticException
        Errors.printMessage(S.IntegerPart, rex, engine);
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

  /**
   *
   *
   * <pre>
   * Mod(x, m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>x</code> modulo <code>m</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Mod(14, 6)
   * 2
   * &gt;&gt; Mod(-3, 4)
   * 1
   * &gt;&gt; Mod(-3, -4)
   * -3
   * </pre>
   *
   * <p>
   * The argument 0 should be nonzero
   *
   * <pre>
   * &gt;&gt; Mod(5, 0)
   * Mod(5, 0)
   * </pre>
   */
  private static class Mod extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr m = ast.arg1();
        IExpr n = ast.arg2();
        if (m.isAST(S.Factorial, 2) && n.isProbablePrimeResult()) {
          IExpr f = m.first();
          if (f.subtract(n).isOne()) {
            // Mod[(n-1)!, n]
            return f;
          }
        } else if (m.isAST(S.Gamma, 2) && n.isProbablePrimeResult()) {
          IExpr f = m.first();
          if (f.equals(n)) {
            // Mod[(n-1)!, n]
            return f;
          }
        }
        // m-n*Floor(m/n)
        return F.Plus(m, F.Times(F.CN1, n, F.Floor(F.Times(m, F.Power(n, F.CN1)))));
      }
      if (ast.isAST3()) {
        IExpr m = ast.arg1();
        IExpr n = ast.arg2();
        IExpr d = ast.arg3();
        // m-n*Floor((-d+m)/n)
        return F.Plus(m,
            F.Times(F.CN1, n, F.Floor(F.Times(F.Plus(F.Negate(d), m), F.Power(n, F.CN1)))));
      }
      return F.NIL;
    }

    /**
     * See: <a href="http://en.wikipedia.org/wiki/Modular_arithmetic">Wikipedia - Modular
     * arithmetic</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr m = ast.arg1();
      IExpr n = ast.arg2();
      if (n.isZero()) {
        // Indeterminate expression `1` encountered.
        Errors.printMessage(ast.topHead(), "indet", F.list(ast), engine);
        return S.Indeterminate;
      }
      if (!ast.isFreeOfPatterns()) {
        // two equal patterns stand for different numbers: Mod(_, _) isn't 0
        return F.NIL;
      }
      if (ast.isAST2()) {
        return mod(m, n, engine);
      }
      return mod(m, n, ast.arg3(), engine);
    }

    private static IExpr mod(IExpr m, IExpr n, EvalEngine engine) {
      if ((n.isInfinity() || n.isNegativeInfinity()) && !m.isDirectedInfinity()
          && !m.isIndeterminate()) {
        return m;
      }
      if (m.isInteger() && n.isInteger()) {
        final IInteger i0 = (IInteger) m;
        final IInteger i1 = (IInteger) n;
        if (i1.isNegative()) {
          return i0.negate().mod(i1.negate()).negate();
        }
        return i0.mod(i1);
      }

      if ((m instanceof Num && (n instanceof Num || n.isRational()))
          || (n instanceof Num && m.isRational())) {
        // the exact remainder of the two doubles, with the sign of n: Mod(1., 0.1) is
        // 0.09999999999999995, because 0.1 is a little more than 1/10
        final double dividend = m.evalf();
        final double divisor = n.evalf();
        if (Double.isFinite(dividend) && Double.isFinite(divisor)) {
          double remainder = dividend % divisor;
          if (remainder != 0.0 && (remainder < 0.0) != (divisor < 0.0)) {
            // a sign correction which rounds to the modulus gives 0: Mod(-1.0*10^-20, 9) == 0.0
            remainder = (remainder + divisor) % divisor;
          }
          // no negative zero
          return F.num(remainder == 0.0 ? 0.0 : remainder);
        }
      }
      if (m.isReal() && n.isReal()) {
        return F.Subtract(m, F.Times(n, F.Floor(((IReal) m).divideBy((IReal) n))));
      }

      IExpr div = S.Divide.of(engine, m, n);
      if (div.isIndeterminate()) {
        return S.Indeterminate;
      }
      if (div.isNumber() && !div.isReal()) {
        return modComplex(m, n, div, engine);
      }
      if (div.isNumericFunction(true) //
          || div.isDirectedInfinity() || div.isComplexInfinity()) {
        return F.Subtract(m, F.Times(n, F.Floor(div)));
      }

      IExpr value = AbstractAssumptions.assumeFunctionValue(F.Mod(m, n));
      if (value.isPresent()) {
        return value;
      }
      if (!m.isNumber() && m.isIntegerResult()) {
        if (n.isOne()) {
          return F.C0;
        }
        if (m.isTimes() && !n.isNumber() && n.isIntegerResult()
            && ((IAST) m).exists(x -> x.equals(n))) {
          // an integer multiple of the modulus
          return F.C0;
        }
        if (n.isNumEqualInteger(F.C2) && m.isPower() && m.exponent().isInteger()
            && m.exponent().isPositive() && m.base().isIntegerResult()) {
          // a power has the parity of its base
          return F.Mod(m.base(), F.C2);
        }
      }
      return modFromAssumptions(m, n, engine);
    }

    /**
     * Determine <code>Mod(m, n)</code> from an assumption which forces a linear expression in
     * <code>m</code> to be an integer.
     *
     * <p>
     * If <code>k == (m + r)/n</code> is assumed to be an integer, then <code>m == k*n - r</code>
     * and therefore <code>Mod(m, n) == Mod(-r, n)</code>, e.g. the assumption
     * <code>Element((a+3)/4, Integers)</code> gives <code>Mod(a, 4) == Mod(-3, 4) == 1</code>.
     *
     * @param m
     * @param n
     * @param engine
     * @return {@link F#NIL} if no assumption determines the value
     */
    private static @AllowNIL IExpr modFromAssumptions(IExpr m, IExpr n, EvalEngine engine) {
      IAssumptions assumptions = engine.getAssumptions();
      if (assumptions == null || !n.isNumber()) {
        // a numeric modulus keeps the Mod(-r, n) below from recursing back into this method
        return F.NIL;
      }
      IAST integerElements = assumptions.domainElements(S.Integers);
      for (int i = 1; i < integerElements.size(); i++) {
        // n*k - m has to be the constant r
        IExpr r = engine.evaluate(F.Subtract(F.Times(n, integerElements.get(i)), m));
        if (r.isNumber() && !r.isZero()) {
          return engine.evaluate(F.Mod(r.negate(), n));
        }
        if (r.isZero()) {
          return F.C0;
        }
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr mod(IExpr m, IExpr n, IExpr d, EvalEngine engine) {
      if (m.isDirectedInfinity()) {
        return S.Indeterminate;
      }
      if (m.isNumber() && n.isNumber() && d.isNumber()) {
        // m-n*Floor((-d+m)/n)
        if (m.isInteger() && n.isInteger() && d.isInteger()) {
          IExpr subExpr = ((IReal) m.subtract(d).divide(n)).floorFraction();
          return m.plus(F.CN1.times(n).times(subExpr));
        }
        if (m.isComplex() || n.isComplex() || d.isComplex() || m.isComplexNumeric()
            || n.isComplexNumeric() || d.isComplexNumeric()) {
          return modComplex(m, n, engine.evaluate(F.Divide(F.Subtract(m, d), n)), engine);
        }
        if (m.isMachineNumber() && m.isReal() && (n.isMachineNumber() || n.isRational())
            && (d.isMachineNumber() || d.isRational()) && n.isReal() && d.isReal()) {
          // the exact remainder of m first, then the shift into [d, d+n) on small numbers: m-d
          // loses the low digits of a large m, Mod(1.*^17, 3., 1.) is 1.
          final double dividend = m.evalf();
          final double divisor = n.evalf();
          final double offset = d.evalf();
          if (divisor != 0.0 && Double.isFinite(dividend) && Double.isFinite(divisor)
              && Double.isFinite(offset)) {
            double shifted = (dividend % divisor) - offset;
            double result = offset + (shifted - divisor * Math.floor(shifted / divisor));
            if (divisor > 0 ? result >= offset + divisor : result <= offset + divisor) {
              result -= divisor;
            }
            return F.num(result);
          }
        }
        if (m.isReal() && n.isReal() && d.isReal()) {
          // rational or inexact numbers: m-n*Floor((m-d)/n)
          return F.Subtract(m, F.Times(n, F.Floor(F.Divide(F.Subtract(m, d), n))));
        }
      }
      return F.NIL;
    }

    /**
     * The Gaussian remainder <code>m - n*Round(quotient)</code>, where <code>quotient</code> is
     * <code>m/n</code> (or <code>(m-d)/n</code> for the 3-argument form) and <code>Round</code> is
     * taken on the real and imaginary parts separately.
     *
     * <p>
     * Complex arguments need {@link S#Round}, not {@link S#Floor}: there is no ordering on the
     * Gaussian integers to floor towards, and rounding each part is what selects the representative
     * of least norm. Flooring gave <code>Mod(7+3*I, 2) == 1+I</code>, contradicting Symja's own
     * <code>Quotient(7+3*I, 2) == 4+2*I</code>.
     *
     * @see <a href="https://mathematica.stackexchange.com/a/114373/21734">Mod for Gaussian
     *      integers</a>
     */
    private static IExpr modComplex(IExpr m, IExpr n, IExpr quotient, EvalEngine engine) {
      IExpr re = S.Round.of(engine, quotient.re());
      IExpr im = S.Round.of(engine, quotient.im());
      // The whole rounded quotient is multiplied by n. Scaling only the real part and then adding a
      // bare I*im broke Mod(m, n, 0) == Mod(m, n).
      return F.Subtract(m, F.Times(n, F.Plus(re, F.Times(F.CI, im))));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }

  private static class NumberDigit extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        return list.mapThread(ast.setAtCopy(1, F.Slot1), 1);
      }
      if (ast.arg2().isList()) {
        IAST list = (IAST) ast.arg2();
        return list.mapThread(ast.setAtCopy(2, F.Slot1), 2);
      }
      long n = ast.arg2().toLongDefault();
      if (F.isPresent(n)) {
        IExpr x = ast.arg1();
        int base = 10;
        if (ast.isAST3()) {
          base = ast.arg3().toMachineInt();
          if (base < 2) {
            // Base `1` is not an integer greater than `2`.
            return Errors.printMessage(S.NumberDigit, "ibase", F.List(ast.arg3(), F.C1), engine);
          }
        }
        IExpr realDigits = realDigits(x, base, 1L, n);
        if (realDigits.isList2() && realDigits.first().isList()) {
          IAST resultList = (IAST) realDigits.first();
          return resultList.get(1);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

  }

  /**
   *
   *
   * <pre>
   * PowerMod(x, y, m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes <code>x^y</code> modulo <code>m</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PowerMod(2, 10000000, 3)
   * 1
   * &gt;&gt; PowerMod(3, -2, 10)
   * 9
   * </pre>
   *
   * <p>
   * 0 is not invertible modulo 2.
   *
   * <pre>
   * &gt;&gt; PowerMod(0, -1, 2)
   * PowerMod(0, -1, 2)
   * </pre>
   *
   * <p>
   * The argument 0 should be nonzero.
   *
   * <pre>
   * &gt;&gt; PowerMod(5, 2, 0)
   *  PowerMod(5, 2, 0)
   * </pre>
   */
  private static class PowerMod extends AbstractFunctionEvaluator {

    /** Moduli up to this many bits are searched residue by residue for the smallest root. */
    private static final int SMALLEST_ROOT_MODULUS_BITS = 24;

    /**
     * The smallest <code>x</code> in <code>[0, m)</code> with <code>x^n == a (mod m)</code>.
     *
     * @param a the residue, in <code>[0, m)</code>
     * @param n the positive degree of the root
     * @param m the modulus, below <code>2^SMALLEST_ROOT_MODULUS_BITS</code>
     * @return the root, or {@link F#NIL} if there is none
     */
    private static @AllowNIL IExpr smallestRoot(long a, BigInteger n, long m, EvalEngine engine) {
      if (m == 1L) {
        return F.C0;
      }
      for (long x = 0; x < m; x++) {
        long power = 1L;
        long b = x;
        BigInteger e = n;
        while (e.signum() > 0) {
          if (e.testBit(0)) {
            power = (power * b) % m;
          }
          b = (b * b) % m;
          e = e.shiftRight(1);
        }
        if (power == a) {
          return F.ZZ(x);
        }
        if ((x & 0xFFFFL) == 0L) {
          engine.checkTimeLimit();
        }
      }
      return F.NIL;
    }

    /** Prime factors below this bound are searched residue by residue for their roots. */
    private static final int SMALL_PRIME_BOUND = 1 << 16;

    /** Most roots kept modulo a prime power, and most combinations of them. */
    private static final int MAX_ROOTS = 1 << 16;

    /**
     * The smallest <code>x</code> in <code>[0, m)</code> with <code>x^n == a (mod m)</code>: the
     * roots modulo each prime power <code>p^e</code> of <code>m</code> are lifted from the roots
     * modulo <code>p</code>, and combined by the Chinese remainder theorem.
     *
     * @param a the residue
     * @param n the positive degree of the root
     * @param m the modulus
     * @return the root, <code>-1</code> if there is none, or <code>null</code> if <code>m</code>
     *         has a prime factor of at least {@link #SMALL_PRIME_BOUND} or there are too many roots
     */
    private static BigInteger smallestRootByPrimePowers(BigInteger a, BigInteger n, BigInteger m,
        EvalEngine engine) {
      final BigInteger residue = a.mod(m);
      if (residue.signum() == 0) {
        return BigInteger.ZERO;
      }
      BigInteger rest = m;
      List<BigInteger> moduli = new ArrayList<>();
      List<List<BigInteger>> rootSets = new ArrayList<>();
      for (int p = 2; p < SMALL_PRIME_BOUND && rest.compareTo(BigInteger.ONE) > 0; p =
          p == 2 ? 3 : p + 2) {
        final BigInteger prime = BigInteger.valueOf(p);
        if (rest.mod(prime).signum() != 0) {
          continue;
        }
        int e = 0;
        while (rest.mod(prime).signum() == 0) {
          rest = rest.divide(prime);
          e++;
        }
        List<BigInteger> roots = primePowerRoots(residue, n, p, e, engine);
        if (roots == null) {
          return null;
        }
        if (roots.isEmpty()) {
          return BigInteger.ONE.negate();
        }
        moduli.add(prime.pow(e));
        rootSets.add(roots);
      }
      if (!rest.equals(BigInteger.ONE)) {
        return null;
      }
      List<BigInteger> combined = new ArrayList<>();
      combined.add(BigInteger.ZERO);
      BigInteger modulus = BigInteger.ONE;
      for (int i = 0; i < moduli.size(); i++) {
        final BigInteger q = moduli.get(i);
        final List<BigInteger> roots = rootSets.get(i);
        if ((long) combined.size() * roots.size() > MAX_ROOTS) {
          return null;
        }
        // x == r (mod modulus) and x == s (mod q): x = r + modulus*((s-r)/modulus mod q)
        final BigInteger inverse = modulus.modInverse(q);
        List<BigInteger> next = new ArrayList<>(combined.size() * roots.size());
        for (BigInteger r : combined) {
          for (BigInteger root : roots) {
            next.add(r.add(modulus.multiply(root.subtract(r).multiply(inverse).mod(q))));
          }
        }
        combined = next;
        modulus = modulus.multiply(q);
      }
      return Collections.min(combined);
    }

    /**
     * All roots of <code>x^n == a (mod p^e)</code>: the residues modulo <code>p</code> are tried,
     * and each root modulo <code>p^j</code> is lifted to the roots <code>r + t*p^j</code> modulo
     * <code>p^(j+1)</code>.
     *
     * @return the roots, or <code>null</code> if there are more than {@link #MAX_ROOTS}
     */
    private static List<BigInteger> primePowerRoots(BigInteger a, BigInteger n, int p, int e,
        EvalEngine engine) {
      final BigInteger prime = BigInteger.valueOf(p);
      BigInteger power = prime;
      BigInteger target = a.mod(power);
      List<BigInteger> roots = new ArrayList<>();
      for (int x = 0; x < p; x++) {
        BigInteger candidate = BigInteger.valueOf(x);
        if (candidate.modPow(n, power).equals(target)) {
          roots.add(candidate);
        }
        if ((x & 0xFFF) == 0) {
          engine.checkTimeLimit();
        }
      }
      final BigInteger nModP = n.mod(prime);
      for (int j = 1; j < e && !roots.isEmpty(); j++) {
        final BigInteger next = power.multiply(prime);
        List<BigInteger> lifted = new ArrayList<>();
        for (BigInteger root : roots) {
          engine.checkTimeLimit();
          // for j >= 1: (r + t*p^j)^n == r^n + n*r^(n-1)*t*p^j (mod p^(j+1)), so t solves
          // c + d*t == 0 (mod p) with c = (r^n - a)/p^j and d = n*r^(n-1)
          final BigInteger c = root.modPow(n, next).subtract(a).mod(next).divide(power);
          final BigInteger d = nModP.multiply(root.modPow(n.subtract(BigInteger.ONE), prime))
              .mod(prime);
          if (d.signum() != 0) {
            final BigInteger t = c.negate().multiply(d.modInverse(prime)).mod(prime);
            lifted.add(root.add(power.multiply(t)));
          } else if (c.signum() == 0) {
            if (lifted.size() + p > MAX_ROOTS) {
              return null;
            }
            for (int t = 0; t < p; t++) {
              lifted.add(root.add(power.multiply(BigInteger.valueOf(t))));
            }
          }
          if (lifted.size() > MAX_ROOTS) {
            return null;
          }
        }
        roots = lifted;
        power = next;
      }
      return roots;
    }

    // Helper: Modulo operation using GaussianInteger.quotientRemainder
    private static org.matheclipse.core.numbertheory.GaussianInteger mod(
        org.matheclipse.core.numbertheory.GaussianInteger a,
        org.matheclipse.core.numbertheory.GaussianInteger m) {
      IInteger[] qr = org.matheclipse.core.numbertheory.GaussianInteger
          .quotientRemainder(new IInteger[] {a.re(), a.im()}, new IInteger[] {m.re(), m.im()});
      return new org.matheclipse.core.numbertheory.GaussianInteger(qr[2], qr[3]);
    }

    // Helper: Modular Exponentiation for Gaussian Integers
    private static org.matheclipse.core.numbertheory.GaussianInteger modPow(
        org.matheclipse.core.numbertheory.GaussianInteger base, BigInteger exp,
        org.matheclipse.core.numbertheory.GaussianInteger m) {
      org.matheclipse.core.numbertheory.GaussianInteger result =
          new org.matheclipse.core.numbertheory.GaussianInteger(F.C1, F.C0);
      org.matheclipse.core.numbertheory.GaussianInteger currentBase = mod(base, m);
      BigInteger e = exp;

      while (e.compareTo(BigInteger.ZERO) > 0) {
        if (e.testBit(0)) {
          result = mod(result.multiply(currentBase), m);
        }
        currentBase = mod(currentBase.multiply(currentBase), m);
        e = e.shiftRight(1);
      }
      return result;
    }

    // Helper: Norm squared calculation
    private static BigInteger norm(org.matheclipse.core.numbertheory.GaussianInteger a) {
      BigInteger re = a.re().toBigNumerator();
      BigInteger im = a.im().toBigNumerator();
      return re.multiply(re).add(im.multiply(im));
    }

    // Conversion: IExpr to GaussianInteger
    private static GaussianInteger fromIExpr(IExpr expr) {
      if (expr.isInteger()) {
        return new GaussianInteger((IInteger) expr, F.C0);
      }
      return expr.gaussianInteger().orElse(null);
    }

    // Conversion: GaussianInteger to IExpr
    private static IExpr toIExpr(org.matheclipse.core.numbertheory.GaussianInteger g) {
      if (g.im().isZero()) {
        return g.re();
      }
      return F.CC(g.re(), g.im());
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      // 1. FAST PATH: Standard integers over Z (preserves SymPy/native fast integer algorithms)
      if (ast.arg1().isInteger() && ast.arg3().isInteger()) {
        final IInteger arg1 = (IInteger) ast.arg1();
        final IInteger arg3 = (IInteger) ast.arg3();
        final IExpr arg2 = ast.arg2();

        try {
          if (arg3.isZero()) {
            return Errors.printMessage(ast.topHead(), "divz", F.List(arg3, ast), engine);
          }
          if (arg3.isNegative()) {
            // no residue system for a negative modulus: only the empty product has a residue
            if (arg2.isZero()) {
              return F.C1.negate().mod(arg3.negate()).negate();
            }
            if (arg2.isFraction()) {
              // The equation `1` has no integer solutions.
              IExpr eqn = F.Equal(F.Power(S.x, ((IFraction) arg2).denominator()),
                  F.Mod(arg1, arg3));
              return Errors.printMessage(ast.topHead(), "root2", F.List(eqn), engine);
            }
            return F.NIL;
          }

          if (arg2.isInteger()) {
            IInteger iArg2 = (IInteger) arg2;
            if (arg1.isZero() && iArg2.isNegativeResult()) {
              return Errors.printMessage(ast.topHead(), "ninv", F.List(arg1, arg3), engine);
            }
            if (iArg2.isMinusOne()) {
              IExpr result =
                  org.matheclipse.core.sympy.ntheory.ResidueNTheory.modInverse(arg1, arg3);
              return result.isPresent() ? result
                  : Errors.printMessage(ast.topHead(), "ninv", F.List(arg1.mod(arg3), arg3),
                      engine);
            }
            return arg1.modPow(iArg2, arg3);
          }

          if (arg2.isFraction()) {
            IFraction fArg2 = (IFraction) arg2;
            BigInteger u = fArg2.toBigNumerator();
            BigInteger v = fArg2.toBigDenominator();
            BigInteger mVal = arg3.toBigNumerator().abs();

            if (arg1.isZero() && u.signum() < 0) {
              return Errors.printMessage(ast.topHead(), "ninv", F.List(arg1, arg3), engine);
            }

            IInteger n = F.ZZ(v);
            BigInteger aPowU = arg1.toBigNumerator().modPow(u, mVal);
            IInteger base = F.ZZ(aPowU);

            IExpr result;
            boolean noRoot;
            if (mVal.bitLength() <= SMALLEST_ROOT_MODULUS_BITS) {
              // every residue is tried: the smallest root, or none
              result = smallestRoot(aPowU.longValue(), v, mVal.longValue(), engine);
              noRoot = result.isNIL();
            } else {
              BigInteger byPrimePowers = smallestRootByPrimePowers(aPowU, v, mVal, engine);
              if (byPrimePowers != null) {
                result = byPrimePowers.signum() < 0 ? F.NIL : F.ZZ(byPrimePowers);
                noRoot = result.isNIL();
              } else {
                if (n.equals(F.C2)) {
                  result = org.matheclipse.core.sympy.ntheory.ResidueNTheory.sqrtMod(base, arg3);
                } else {
                  result =
                      org.matheclipse.core.sympy.ntheory.ResidueNTheory.nthRootMod(base, n, arg3);
                }
                if (result.isPresent() && !(result.isInteger() && ((IInteger) result)
                    .toBigNumerator().modPow(v, mVal).equals(aPowU.mod(mVal)))) {
                  // not a root of the equation
                  return F.NIL;
                }
                // Euler's criterion decides for a prime modulus whether there is a root
                noRoot = result.isNIL() && mVal.isProbablePrime(32) && aPowU.signum() != 0
                    && !aPowU.modPow(
                        mVal.subtract(BigInteger.ONE).divide(v.gcd(mVal.subtract(BigInteger.ONE))),
                        mVal).equals(BigInteger.ONE);
              }
            }

            if (result.isPresent()) {
              return result;
            }
            if (!noRoot) {
              return F.NIL;
            }
            // If no integer solution exists: "The equation `1` has no integer solutions."
            IExpr eqn = F.Equal(F.Power(S.x, n), F.Mod(ast.arg1(), ast.arg3()));
            return Errors.printMessage(ast.topHead(), "root2", F.List(eqn), engine);
          }
        } catch (ArithmeticException ae) {
          if (ae.getMessage() != null && ae.getMessage().toLowerCase().contains("not invertible")) {
            // the message names the residue of the base
            return Errors.printMessage(ast.topHead(), "ninv", F.List(arg1.mod(arg3), arg3),
                engine);
          }
          return Errors.printMessage(S.PowerMod, ae, engine);
        }
        return F.NIL;
      }

      // Gaussian Integers over Z[i]
      GaussianInteger arg1 = fromIExpr(ast.arg1());
      GaussianInteger arg3 = fromIExpr(ast.arg3());
      final IExpr arg2 = ast.arg2();

      if (arg1 != null && arg3 != null) {
        try {
          if (norm(arg3).equals(BigInteger.ZERO)) {
            return Errors.printMessage(ast.topHead(), "pmod", F.List(ast.arg3(), ast), engine);
          }

          // Integer Exponents & Inverses
          if (arg2.isInteger()) {
            BigInteger exp = ((IInteger) arg2).toBigNumerator();

            if (exp.compareTo(BigInteger.ZERO) < 0) {
              BigInteger norm = norm(arg3);

              // Brute force inverse: a * x = 1 mod m
              org.matheclipse.core.numbertheory.GaussianInteger target =
                  new org.matheclipse.core.numbertheory.GaussianInteger(F.C1, F.C0);
              long bound = (long) Math.sqrt(norm.doubleValue()) + 1;
              for (long r = -bound; r <= bound; r++) {
                for (long i = -bound; i <= bound; i++) {
                  org.matheclipse.core.numbertheory.GaussianInteger x =
                      new org.matheclipse.core.numbertheory.GaussianInteger(F.ZZ(r), F.ZZ(i));
                  if (mod(arg1.multiply(x), arg3).equals(target)) {
                    if (exp.equals(BigInteger.ONE.negate())) {
                      return toIExpr(x);
                    }
                    return toIExpr(modPow(x, exp.negate(), arg3));
                  }
                }
              }
              // If loop finishes without finding an inverse, correctly return `ninv`
              return Errors.printMessage(ast.topHead(), "ninv", F.List(ast.arg1(), ast.arg3()),
                  engine);
            }

            return toIExpr(modPow(arg1, exp, arg3));
          }

          // Fractional Exponents (Roots modulo m)
          if (arg2.isFraction()) {
            IFraction fArg2 = (IFraction) arg2;
            BigInteger u = fArg2.toBigNumerator();
            BigInteger v = fArg2.toBigDenominator();

            if (u.signum() < 0) {
              return Errors.printMessage(ast.topHead(), "ninv", F.List(ast.arg1(), ast.arg3()),
                  engine);
            }

            IExpr eqn = F.Equal(F.Power(S.x, F.ZZ(v)), F.Mod(ast.arg1(), ast.arg3()));
            return Errors.printMessage(ast.topHead(), "root2", F.List(eqn), engine);
          }
        } catch (IllegalArgumentException | ArithmeticException ae) {
          // Catch and translate standard Gaussian integer operation exceptions directly
          if (ae.getMessage() != null && ae.getMessage().toLowerCase().contains("not invertible")) {
            return Errors.printMessage(ast.topHead(), "ninv", F.List(ast.arg1(), ast.arg3()),
                engine);
          }
          return Errors.printMessage(ast.topHead(), "pmod", F.List(ast), engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      super.setUp(newSymbol);
    }
  }

  /**
   *
   *
   * <pre>
   * Quotient(m, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the integer quotient of <code>m</code> and <code>n</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Quotient(23, 7)
   * 3
   * </pre>
   *
   * <p>
   * Infinite expression Quotient(13, 0) encountered.
   *
   * <pre>
   * &gt;&gt; Quotient(13, 0)
   * ComplexInfinity
   *
   * &gt;&gt; Quotient(-17, 7)
   * -3
   *
   * &gt;&gt; Quotient(-17, -4)
   * 4
   *
   * &gt;&gt; Quotient(19, -4)
   * -5
   * </pre>
   */
  private static class Quotient extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr m = ast.arg1();
        IExpr n = ast.arg2();
        // Floor(m/n)
        return F.Floor(F.Divide(m, n));
      }
      if (ast.isAST3()) {
        IExpr m = ast.arg1();
        IExpr n = ast.arg2();
        IExpr d = ast.arg3();
        // Floor((-d+m)/n)
        return F.Floor(F.Times(F.Plus(F.Negate(d), m), F.Power(n, F.CN1)));
      }
      return F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr m = ast.arg1();
      IExpr n = ast.arg2();
      if (n.isZero() || isZeroValue(n, engine)) {
        // Infinite expression `1` encountered.
        Errors.printMessage(S.Quotient, "infy", F.List(ast), engine);
        return F.CComplexInfinity;
      }
      if (ast.isAST2()) {
        if ((m.isInfinity() || m.isNegativeInfinity()) && n.isNumericFunction(true)
            && n.isRealResult()) {
          return engine.evaluate(F.Times(m, F.Sign(n)));
        }
        if ((n.isInfinity() || n.isNegativeInfinity()) && m.isNumericFunction(true)
            && m.isRealResult()) {
          return F.C0;
        }
        return quotient(m, n);
      }
      return quotient(m, n, ast.arg3(), engine);
    }

    /**
     * Quotient function for 2 arguments.
     * 
     * @param z
     * @param n
     * @return
     */
    private static @AllowNIL IExpr quotient(IExpr z, IExpr n) {
      if (z.isInteger() && n.isInteger()) {
        return ((IInteger) z).quotient((IInteger) n);
      }
      if (z.isReal() && n.isReal()) {
        return ((IReal) z).divideBy((IReal) n).floorFraction();
      }
      if (z.isComplex() || n.isComplex()) {
        IComplex c1 = null;
        if (z.isComplex()) {
          c1 = (IComplex) z;
        } else if (z.isRational()) {
          c1 = F.CC((IRational) z);
        }
        if (c1 != null) {
          IComplex c2 = null;
          if (n.isComplex()) {
            c2 = (ComplexSym) n;
          } else if (n.isRational()) {
            c2 = F.CC((IRational) n);
          }
          if (c2 != null) {
            IComplex[] result = c1.quotientRemainder(c2);
            if (result != null) {
              return result[0];
            }
          }
        }
      }

      if (z.isNumericFunction(true) && n.isNumericFunction(true)) {
        try {
          double zDouble = z.evalfNaN();
          double nDouble = n.evalfNaN();
          if (Double.isNaN(zDouble) || Double.isNaN(nDouble)) {
            return complexQuotient(z, n);
          }
          // the quotient of the machine values of 7*Sqrt(2) and Sqrt(2) is less than 7
          final IExpr floor = EvalEngine.get().evalQuiet(F.Floor(F.Divide(z, n)));
          if (floor.isInteger()) {
            return floor;
          }
          if (z.isFree(IExpr::isInexactNumber, true) && n.isFree(IExpr::isInexactNumber, true)) {
            return exactFloor(z, n, zDouble / nDouble, EvalEngine.get());
          }
          return F.num(zDouble / nDouble).floorFraction();
        } catch (ValidateException ve) {
          return Errors.printMessage(S.Quotient, ve);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.Quotient, rex);
        }
      }
      return F.NIL;
    }

    /** Whether <code>x</code> is an exact expression, but no number, whose value is zero. */
    static boolean isZeroValue(IExpr x, EvalEngine engine) {
      return !x.isNumber() && x.isNumericFunction(true) && x.isFree(IExpr::isInexactNumber, true)
          && CompareUtil.numericSignOrExactZero(x, engine) == 0;
    }

    /**
     * The floor of the exact quotient <code>z/n</code>, which is so close to an integer that its
     * digits don't decide it: <code>0</code> for <code>Tanh(400)/1</code>.
     *
     * @param value the machine value of the quotient
     * @return {@link F#NIL} if the side of the integer can't be decided
     */
    private static @AllowNIL IExpr exactFloor(IExpr z, IExpr n, double value, EvalEngine engine) {
      final double nearest = Math.rint(value);
      if (!(Math.abs(nearest) < 1L << 53)) {
        return CompareUtil.printSignUncertain(F.Floor(F.Divide(z, n)), engine);
      }
      final IInteger k = F.ZZ((long) nearest);
      final IExpr difference = engine.evaluate(F.Subtract(F.Divide(z, n), k));
      final int sign = CompareUtil.numericSignOrExactZero(difference, engine);
      if (sign == -1) {
        return k.dec();
      }
      return sign == 0 || sign == 1 ? k : CompareUtil.printSignUncertain(difference, engine);
    }

    /**
     * The quotient of two numeric values of which at least one is not real. Two explicit numbers
     * give the quotient with rounded real and imaginary part, which is the nearest Gaussian
     * integer. A value like <code>Sqrt(2)</code> among them gives the floor of both parts, as
     * <code>Floor(z/n)</code> does.
     */
    static IExpr complexQuotient(IExpr z, IExpr n) {
      final Complex zComplex = z.evalfc();
      final Complex nComplex = n.evalfc();
      if (z.isNumber() && n.isNumber()) {
        return F.complexNum(ComplexNum.quotientRemainder(zComplex, nComplex)[0]).floorFraction();
      }
      return F.complexNum(zComplex.divide(nComplex)).floorFraction();
    }

    private static @AllowNIL IExpr quotient(IExpr m, IExpr n, IExpr d, EvalEngine engine) {
      if (m.isNumber() && n.isNumber() && d.isNumber()) {
        if (m.isComplex() || n.isComplex() || d.isComplex() || m.isComplexNumeric()
            || n.isComplexNumeric() || d.isComplexNumeric()) {
          // https://mathematica.stackexchange.com/a/114373/21734
          IExpr subExpr = engine.evaluate(F.Divide(F.Subtract(m, d), n));
          IExpr re = engine.evaluateNonNumeric(F.Round(subExpr.re()));
          IExpr im = engine.evaluateNonNumeric(F.Round(subExpr.im()));
          return F.Plus(re, F.Times(F.CI, im));
        }
        // Floor((-d+m)/n)
        return F.Floor(F.Times(F.Plus(F.Negate(d), m), F.Power(n, F.CN1)));
      }
      if (m.isRealResult() && n.isRealResult() && d.isRealResult() && m.isNumericFunction(true)
          && n.isNumericFunction(true) && d.isNumericFunction(true)) {
        return quotient(engine.evaluate(F.Subtract(m, d)), n);
      }
      if (m.isNumericFunction(true) && n.isNumericFunction(true) && d.isNumericFunction(true)) {
        return quotient(engine.evaluate(F.Subtract(m, d)), n);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }

  }

  /**
   *
   *
   * <pre>
   * QuotientRemainder(m, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes a list of the quotient and remainder from division of <code>m</code> and <code>n
   * </code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; QuotientRemainder(23, 7)
   * {3,2}
   * </pre>
   *
   * <p>
   * Infinite expression QuotientRemainder(13, 0) encountered.
   *
   * <pre>
   * &gt;&gt; QuotientRemainder(13, 0)
   * QuotientRemainder(13, 0)
   *
   * &gt;&gt; QuotientRemainder(-17, 7)
   * {-3,4}
   *
   * &gt;&gt; QuotientRemainder(-17, -4)
   * {4,-1}
   *
   * &gt;&gt; QuotientRemainder(19, -4)
   * {-5,-1}
   * </pre>
   */
  private static class QuotientRemainder extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {

      try {
        IExpr arg1 = ast.arg1().eval(engine);
        IExpr arg2 = ast.arg2().eval(engine);
        if (arg2.isZero() || Quotient.isZeroValue(arg2, engine)) {
          if (arg1.isNumericFunction(true)) {
            // The argument `1` in `2` should be nonzero.
            return Errors.printMessage(S.QuotientRemainder, "divz",
                F.List(arg2, F.binaryAST2(S.QuotientRemainder, arg1, arg2)), engine);
          }
          return F.NIL;
        }
        if (arg1.isInteger() && arg2.isInteger()) {
          final IInteger i0 = (IInteger) arg1;
          final IInteger i1 = (IInteger) arg2;
          IASTMutable list = F.ListAlloc(S.Null, S.Null);

          list.set(1, i0.quotient(i1));
          if (i1.isNegative()) {
            list.set(2, i0.negate().mod(i1.negate()).negate());
            return list;
          }
          list.set(2, i0.mod(i1));
          return list;
        } else if (arg1.isComplex() || arg2.isComplex()) {
          if (arg1.isComplex() || arg2.isComplex()) {
            IComplex c1 = null;
            if (arg1.isComplex()) {
              c1 = (IComplex) arg1;
            } else if (arg1.isRational()) {
              c1 = F.CC((IRational) arg1);
            }
            if (c1 != null) {
              IComplex c2 = null;
              if (arg2.isComplex()) {
                c2 = (ComplexSym) arg2;
              } else if (arg2.isRational()) {
                c2 = F.CC((IRational) arg2);
              }
              if (c2 != null) {
                IComplex[] result = c1.quotientRemainder(c2);
                if (result != null) {
                  return F.list(result[0], result[1]);
                }
              }
            }
          }
        }

        if (arg1.isNumericFunction(true) && arg2.isNumericFunction(true)) {
          try {
            double zDouble = arg1.evalfNaN();
            double nDouble = arg2.evalfNaN();
            if (Double.isNaN(zDouble) || Double.isNaN(nDouble)) {
              if (arg1.isNumber() && arg2.isNumber()) {
                Complex[] qr = ComplexNum.quotientRemainder(arg1.evalfc(), arg2.evalfc());
                return F.list(F.complexNum(qr[0]).floorFraction(), F.complexNum(qr[1]));
              }
              IExpr quotient = Quotient.complexQuotient(arg1, arg2);
              IExpr remainder = S.Plus.of(engine, arg1, F.Negate(F.Times(quotient, arg2)));
              return F.list(quotient, remainder);
            }
            IExpr quotient = Quotient.quotient(arg1, arg2);
            if (quotient.isPresent()) {
              IExpr remainder = S.Plus.of(engine, arg1, F.Negate(F.Times(quotient, arg2)));
              return F.list(quotient, remainder);
            }
          } catch (ValidateException ve) {
            return Errors.printMessage(ast.topHead(), ve, engine);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.QuotientRemainder, rex, engine);

          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Errors.printMessage(S.QuotientRemainder, rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   * <code>Floor(x, a)</code> or <code>Ceiling(x, a)</code>: the multiple <code>n*a</code> of the
   * step <code>a</code>, if the integer function of the quotient <code>x/a</code> evaluates to an
   * expression free of the integer function. Otherwise the call stays unevaluated (with an
   * evaluated step), so that <code>Floor(x, Pi)</code> is not rewritten to
   * <code>Pi*Floor(x/Pi)</code>.
   *
   * @param integerFunction {@link S#Floor} or {@link S#Ceiling}
   * @param ast the call with two arguments
   * @param engine the evaluation engine
   * @return the multiple of the step or {@link F#NIL}
   */
  private static @AllowNIL IExpr multipleOf(ISymbol integerFunction, IAST ast, EvalEngine engine) {
    final IExpr x = ast.arg1();
    final IExpr a = engine.evaluateNonNumeric(ast.arg2());
    final IExpr quotient = multipleQuotient(x, a);
    final IExpr n = engine.evaluateNonNumeric(F.unaryAST1(integerFunction, quotient));
    // an integer function in the result which the quotient doesn't already contain is left over
    // from the call: Floor(y + 1/2) stays, Floor(Floor(y) + 1/2) is Floor(y)
    if (n.has(e -> (e.isAST(S.Floor) || e.isAST(S.Ceiling))
        && !quotient.has(sub -> sub.equals(e), true), true)) {
      if (a.equals(ast.arg2())) {
        return F.NIL;
      }
      return F.binaryAST2(integerFunction, x, a);
    }
    return F.Times(n, a);
  }

  /**
   * The quotient <code>x/a</code> which <code>Floor(x,a)</code>, <code>Ceiling(x,a)</code> and
   * <code>Round(x,a)</code> round and multiply with <code>a</code>. For two real numbers of which
   * at least one is a machine number it is one machine division of their machine values, and not
   * <code>x*(1/a)</code>; if a machine value or the quotient is beyond the double range, the
   * division is done with arbitrary precision numbers of machine precision.
   *
   * @return the quotient, or the unevaluated <code>x/a</code> for every other pair of operands
   */
  private static IExpr multipleQuotient(IExpr x, IExpr a) {
    if ((isMachine(x) || isMachine(a)) && x.isReal() && a.isReal() && !F.isExactZero(a)) {
      final double dx = ((IReal) x).doubleValue();
      final double da = ((IReal) a).doubleValue();
      final double quotient = dx / da;
      if (Double.isFinite(dx) && Double.isFinite(da) && da != 0.0 && Double.isFinite(quotient)) {
        return F.num(quotient);
      }
      if (!Double.isNaN(dx) && !Double.isNaN(da) && x.isFinite() && a.isFinite()) {
        final long precision = ParserConfig.MACHINE_PRECISION;
        return F.num(((IReal) x).apfloatValue().precision(precision)
            .divide(((IReal) a).apfloatValue().precision(precision)));
      }
    }
    return F.Divide(x, a);
  }

  /**
   * A machine number, or an arbitrary precision number of machine precision, which is a machine
   * result beyond the double range.
   */
  private static boolean isMachine(IExpr x) {
    return x instanceof Num || (x instanceof ApfloatNum
        && ((ApfloatNum) x).precision() == ParserConfig.MACHINE_PRECISION);
  }

  public static void initialize() {
    Initializer.init();
  }

  private IntegerFunctions() {}

  private static class RealDigits extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      try {
        int base = 10;
        long length = Long.MIN_VALUE;
        long startDigit = Long.MIN_VALUE;
        if (ast.isAST3() && !ast.arg2().isInteger() && ast.arg2().isNumericFunction()
            && arg1.isNumericFunction() && !arg1.isInexactNumber()
            && engine.evaluate(F.Greater(ast.arg2(), F.C1)).isTrue()) {
          return realDigitsOfRealBase(arg1, ast.arg2(), ast.arg3().toLongDefault(), engine);
        }
        if (ast.argSize() >= 2) {
          base = ast.arg2().toMachineInt();
          if (base < 2) {
            // Base `1` is not an integer greater than `2`.
            return Errors.printMessage(S.RealDigits, "ibase", F.List(ast.arg2(), F.C1), engine);
          }
          if (ast.argSize() >= 3) {
            length = ast.arg3().toLongDefault();
            if (F.isNotPresent(length)) {
              return F.NIL;
            }
            if (ast.argSize() == 4) {
              startDigit = ast.arg4().toLongDefault();
              if (F.isNotPresent(startDigit)) {
                return F.NIL;
              }
            }
          }
        }

        if (length < 0 && F.isPresent(length)) {
          // Non-negative machine-sized integer expected at position `2` in `1`
          return Errors.printPositionMessage(ast.topHead(), "intnm", ast.arg3(), 3, engine);
        }
        IExpr realDigits = realDigits(arg1, base, length, startDigit);
        if (realDigits.isPresent()) {
          return realDigits;
        }
      } catch (NumberFormatException | ArgumentTypeException atex) {
        return Errors.printMessage(S.RealDigits, atex, engine);
      }

      final INumber value = arg1.isNumericFunction(true) ? arg1.evalNumber() : null;
      if (arg1.isNumber() || (value != null && !value.isReal())) {
        // The value `1` is not a real number.
        return Errors.printMessage(S.RealDigits, "realx", F.list(arg1), engine);
      }
      return F.NIL;
    }



    /**
     * The first <code>length</code> digits of the greedy expansion of <code>x</code> in the real
     * base <code>base &gt; 1</code>: each digit is the largest one which leaves the rest
     * non-negative.
     */
    private static @AllowNIL IExpr realDigitsOfRealBase(IExpr x, IExpr base, long length,
        EvalEngine engine) {
      if (length < 1L || length > MAX_REAL_BASE_DIGITS) {
        return F.NIL;
      }
      double logBase = Math.max(1.0, Math.log10(engine.evalDouble(base)));
      double size = Math.abs(engine.evalDouble(F.Log(F.C10, F.Plus(F.C1, F.Abs(x)))));
      long precision = (long) (length * logBase + size) + 60L;
      IExpr numericBase = engine.evaluate(F.N(base, F.ZZ(precision)));
      IExpr numericValue = engine.evaluate(F.N(F.Abs(x), F.ZZ(precision)));
      if (!(numericBase instanceof ApfloatNum) || !(numericValue instanceof ApfloatNum)) {
        return F.NIL;
      }
      org.apfloat.FixedPrecisionApfloatHelper h =
          new org.apfloat.FixedPrecisionApfloatHelper(precision);
      Apfloat b = ((ApfloatNum) numericBase).apfloatValue();
      Apfloat rest = ((ApfloatNum) numericValue).apfloatValue();
      if (rest.signum() == 0) {
        return F.list(F.constantArray(F.C0, (int) length), F.C0);
      }
      // numbers below this size are rounding noise of a whole place
      Apfloat tiny = h.pow(new Apfloat(10L, precision), -(length + 40L));
      long exponent = h.floor(h.divide(h.log(rest), h.log(b))).longValue() + 1L;
      // the logarithm can be one off at an exact power
      Apfloat place = h.pow(b, exponent - 1L);
      if (h.divide(rest, h.multiply(place, b)).add(tiny).compareTo(Apfloat.ONE) >= 0) {
        exponent++;
        place = h.multiply(place, b);
      } else if (h.divide(rest, place).add(tiny).compareTo(Apfloat.ONE) < 0) {
        exponent--;
        place = h.divide(place, b);
      }
      IASTAppendable digits = F.ListAlloc((int) length);
      for (long k = 0L; k < length; k++) {
        engine.checkTimeLimit();
        Apfloat digit = h.floor(h.add(h.divide(rest, place), tiny));
        rest = h.subtract(rest, h.multiply(digit, place));
        if (rest.signum() < 0) {
          rest = Apfloat.ZERO;
        }
        digits.append(F.ZZ(digit.longValue()));
        place = h.divide(place, b);
      }
      return F.list(digits, F.ZZ(exponent));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /** The largest number of digits in a base which is no integer. */
  private static final long MAX_REAL_BASE_DIGITS = 100000L;

  /**
   *
   *
   * <pre>
   * Round(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * round a given <code>expr</code> to nearest integer.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Round(-3.6)
   * -4
   * </pre>
   */
  private static class Round extends AbstractCoreFunctionEvaluator implements INumeric {

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.round(stack[top]);
    }

    /**
     * Round a given value to nearest integer.
     *
     * <p>
     * See <a href="http://en.wikipedia.org/wiki/Floor_and_ceiling_functions">Wikipedia - Floor and
     * ceiling functions</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IASTMutable res = F.NIL;
      try {
        IExpr expr = ast.arg1();
        IExpr temp = engine.evaluateNIL(expr);
        if (temp.isPresent()) {
          expr = temp;
          res = ast.setAtCopy(1, temp);
        }
        if (expr.isList()) {
          return expr.mapThread(ast.setAtCopy(1, F.Slot1), 1);
        }
        if (expr instanceof SparseArrayExpr) {
          return ((SparseArrayExpr) expr).mapThreadSparse(ast, 1);
        }
        if (ast.isAST2()) {
          // Round(expr, k)
          IExpr k = ast.arg2();
          temp = engine.evaluateNIL(k);
          if (temp.isPresent()) {
            if (temp.isNumericFunction() && (expr.isInfinity() || expr.isNegativeInfinity()
                || (expr.isDirectedInfinity() && expr.argSize() == 1)
                || expr.isComplexInfinity())) {
              return expr;
            }
            k = temp;
            if (res.isNIL()) {
              res = ast.setAtCopy(2, temp);
            } else {
              res.set(2, temp);
            }
          } else {
            if (k.isNumericFunction()) {
              if (expr.isInfinity() || expr.isNegativeInfinity()
                  || (expr.isDirectedInfinity() && expr.argSize() == 1)
                  || expr.isComplexInfinity()) {
                return expr;
              }
            } else {
              return F.NIL;
            }
          }

          temp = round(engine, expr, k);
          if (temp.isPresent()) {
            return temp;
          }
        } else {
          // Round(expr)
          if (expr.isIntegerResult()) {
            return expr;
          }
          INumber number = roundingValue(expr, engine);
          IExpr exact = exactInteger(S.Round, S.Round, expr, number, engine);
          if (exact != null) {
            return exact.isPresent() ? exact : res;
          }
          if (number != null) {
            return number.roundExpr();
          }
          if (expr.isInfinity() || expr.isNegativeInfinity() || expr.isDirectedInfinity()
              || expr.isComplexInfinity()) {
            return expr;
          }
          if (expr.isQuantity()) {
            return org.matheclipse.core.units.QuantityOps.mapMagnitude((IAST) expr, S.Round,
                engine);
          }
          IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(expr);
          if (negExpr.isPresent()) {
            return F.Negate(F.Round(negExpr));
          }
          if (expr.isInterval()) {
            return IntervalSym.mapSymbol(S.Round, (IAST) expr);
          }
          if (expr.isIntervalData()) {
            return IntervalDataSym.mapIntegerFunctionToInterval(S.Round, (IAST) expr, engine);
          }
        }
      } catch (ArithmeticException ae) {
        // IReal#round() may throw ArithmeticException
      }
      return res;
    }

    private @AllowNIL IExpr round(EvalEngine engine, IExpr expr, IExpr k) {
      // Round(0.35, 0.1) is 3*0.1 and Round(0.35, 1/10) is 3/10, because 0.35/0.1 is
      // 3.4999999999999996
      IExpr n = engine.evaluate(multipleQuotient(expr, k));
      if (n.isPresent()) {
        if (n.isRealResult() || n.isComplex() || n.isComplexNumeric()
            || n.isNumericFunction(true)) {
          // an exact complex quotient like 2*Pi+2*E*I is rounded in both parts
          n = S.Round.ofNIL(engine, n);
          if (n.isPresent()) {
            return F.Times(n, k);
          }
          // Internal precision limit `1` reached while evaluating `2`.
          return Errors.printMessage(S.Round, "meprec", F.List(F.CEmptyString, k), engine);
        }
        if (n.isComplexInfinity() || n.isIndeterminate()) {
          return S.Indeterminate;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  /**
   * The value of <code>expr</code> with <code>digits</code> digits. Unlike
   * <code>N(expr, digits)</code> this leaves the precision of the evaluation it is part of as it
   * is: inside <code>NProbability</code> the result stays a machine number.
   */
  private static IExpr evalWithDigits(IExpr expr, long digits, EvalEngine engine) {
    final boolean oldNumericMode = engine.isNumericMode();
    final long oldPrecision = engine.getNumericPrecision();
    final int oldSignificantFigures = engine.getSignificantFigures();
    try {
      engine.setNumericMode(true, digits, (int) digits);
      return engine.evalWithoutNumericReset(expr);
    } finally {
      engine.setNumericMode(oldNumericMode, oldPrecision, oldSignificantFigures);
    }
  }

  /** The digits after the radix point with which a value is evaluated to round it. */
  private static final long ROUNDING_DIGITS = 30L;

  /** The digits after the radix point which have to be right to round a value. */
  private static final long ROUNDING_ACCURACY = 10L;

  /**
   * The numeric value from which <code>Floor</code>, <code>Ceiling</code>, <code>Round</code> and
   * <code>IntegerPart</code> read the integer. An exact expression is evaluated with the digits of
   * its integer part and {@link #ROUNDING_DIGITS} more. If its sums cancel too many of them, it is
   * evaluated with the digits of the exact numbers in it, and then with as many digits more as were
   * lost, up to {@link EvalEngine#maxExtraPrecision()};
   * the result says then how many of its digits are right, see {@link #isUncertain(INumber)}.
   *
   * @return <code>null</code> if the expression has no numeric value
   */
  private static INumber roundingValue(IExpr expr, EvalEngine engine) {
    if (expr.isNumber()) {
      return (INumber) expr;
    }
    final INumber number = expr.evalNumber();
    if (number == null || !expr.isFree(x -> x.isInexactNumber(), false)) {
      return number;
    }
    // from 2^52 on the machine numbers are further apart than 1/2, and below a machine value
    // can be off by much more than 1 where terms cancel: 10^20*(Pi-80143857/25510582) is
    // 57908.70..., its machine value 44408.0
    final long scale = integerDigits(number);
    if (scale < 0L || (!number.isReal() && scale < ParserConfig.MACHINE_PRECISION)) {
      return number;
    }
    final long inAll = PrecisionLoss.lostInAll(engine);
    final long tracked = PrecisionLoss.start(engine);
    try {
      PrecisionLoss.restoreLostInAll(engine, 0L);
      final IExpr precise = evalWithDigits(expr, scale + ROUNDING_DIGITS, engine);
      if (precise.isNumber()
          && PrecisionLoss.lostInAll(engine) <= ROUNDING_DIGITS - ROUNDING_ACCURACY
          && integerDigits((INumber) precise) <= scale + 1L) {
        return (INumber) precise;
      }
      // the exact numbers in the expression have more digits than the value: their digits aren't
      // extra precision. A factor of the cancelling sum needs its digits as well
      final long size = PrecisionLoss.digitsOfNumbers(expr);
      long digits = scale + size + ROUNDING_DIGITS;
      for (int i = 0; i < 2 && size > 0L && digits <= Config.MAX_EXTRA_PRECISION_LIMIT; i++) {
        PrecisionLoss.restoreLostInAll(engine, 0L);
        final IExpr wide = evalWithDigits(expr, digits, engine);
        final long lost = PrecisionLoss.lostInAll(engine);
        if (!wide.isNumber() || lost >= digits) {
          break;
        }
        final long needed = lost + integerDigits((INumber) wide) + ROUNDING_ACCURACY;
        if (digits >= needed) {
          return (INumber) wide;
        }
        digits = needed + ROUNDING_DIGITS;
      }
      final IExpr adaptive = adaptiveValue(expr, engine);
      if (adaptive.isNumber()) {
        return (INumber) adaptive;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    } finally {
      PrecisionLoss.stop(engine, tracked);
      PrecisionLoss.restoreLostInAll(engine, inAll);
    }
    // digits which aren't checked don't decide an integer
    return number instanceof ApfloatNum && Math.abs(number.reDoubleValue()) < 4.503599627370496E15
        ? F.num(number.reDoubleValue())
        : number;
  }

  /**
   * The value of an exact expression with {@link #ROUNDING_DIGITS} right digits after its radix
   * point, or as many as the extra precision allows.
   */
  private static IExpr adaptiveValue(IExpr expr, EvalEngine engine) {
    final IExpr value = engine.evalExactN(expr, ROUNDING_DIGITS);
    if (!value.isNumber() || value.isZero() || (value instanceof ApfloatNum
        && ((ApfloatNum) value).precision10() < ROUNDING_DIGITS - 1)) {
      return value;
    }
    // more digits, if those of the integer part leave too few of them
    final long scale = integerDigits((INumber) value);
    return scale > ROUNDING_DIGITS - 2 * ROUNDING_ACCURACY
        ? engine.evalExactN(expr, scale + ROUNDING_DIGITS)
        : value;
  }

  /**
   * The number of digits before the radix point of the larger part of a number, at least
   * <code>0</code>, or <code>-1</code> if the number isn't finite.
   */
  private static long integerDigits(INumber number) {
    if (number instanceof ApfloatNum || number instanceof ApcomplexNum) {
      final Apcomplex z = number.apcomplexValue();
      return Math.max(0L, Math.max(z.real().isZero() ? 0L : z.real().scale(),
          z.imag().isZero() ? 0L : z.imag().scale()));
    }
    final double magnitude =
        Math.max(Math.abs(number.reDoubleValue()), Math.abs(number.imDoubleValue()));
    return Double.isFinite(magnitude) ? (long) Math.log10(Math.max(magnitude, 1.0)) : -1L;
  }

  /**
   * Whether a value of {@link #roundingValue(IExpr, EvalEngine)} has no right digit after its radix
   * point, because its sums cancel more digits than the extra precision has.
   */
  private static boolean isUncertain(INumber number) {
    if (!(number instanceof ApfloatNum)) {
      return false;
    }
    final ApfloatNum real = (ApfloatNum) number;
    final double accuracy = real.isZero() ? real.zeroAccuracy10()
        : real.precision10() - ApfloatAccuracy.log10AbsOfLeadingDigits(real.apfloatValue());
    return accuracy < 1.0;
  }

  /**
   * The integer which <code>Floor</code>, <code>Ceiling</code>, <code>Round</code> or
   * <code>IntegerPart</code> gives for an exact numeric expression which is no number. The machine
   * value of such an expression may lie on the other side of the integer - for <code>Round</code>
   * the half integer - next to it than the exact value does: <code>7.999999999999998</code> for an
   * expression which is <code>8</code>. So the side is the sign of the difference to that boundary,
   * which is evaluated with more digits until it is certain. A difference which cannot be told from
   * zero leaves the function unevaluated with the message <code>meprec</code>.
   *
   * @param kind {@link S#Floor}, {@link S#Ceiling}, {@link S#Round} or {@link S#IntegerPart}
   * @param messageHead the function which prints the message and is written in it
   * @param expr the evaluated argument
   * @param number its value from {@link #roundingValue(IExpr, EvalEngine)}
   * @return the integer, {@link F#NIL} if the side could not be told, or <code>null</code> if the
   *         value is decided otherwise
   */
  private static @AllowNIL IExpr exactInteger(ISymbol kind, ISymbol messageHead, IExpr expr, INumber number,
      EvalEngine engine) {
    if (number == null || !number.isReal() || expr.isNumber()
        || !expr.isFree(x -> x.isInexactNumber(), false)) {
      return null;
    }
    if (isUncertain(number)) {
      return printRoundingLimit(messageHead, expr, engine);
    }
    final IReal real = (IReal) number;
    final double value = number.reDoubleValue();
    if (!Double.isFinite(value) || Math.abs(value) >= 4.503599627370496E15) {
      // roundingValue() has evaluated the value with the digits of its integer part
      return exactLargeInteger(kind, messageHead, expr, real, engine);
    }
    if (real instanceof ApfloatNum && boundaryDistance(kind, real) > BOUNDARY_DISTANCE) {
      // the digits which roundingValue() has found to be right decide the integer
      return null;
    }
    final IInteger floor = real.floorFraction();
    final IExpr boundary;
    if (kind == S.Round) {
      boundary = floor.add(F.C1D2);
    } else {
      IInteger nearest = real.roundExpr();
      if (kind == S.IntegerPart && nearest.isZero()) {
        // both sides of 0 have the integer part 0
        return F.C0;
      }
      boundary = nearest;
    }
    final int sign = CompareUtil.numericSign(expr, boundary, engine);
    if (sign == CompareUtil.NOT_COMPARABLE) {
      return null;
    }
    if (sign == CompareUtil.UNCERTAIN) {
      return printRoundingLimit(messageHead, expr, engine);
    }
    return roundedTo(kind, boundary, sign);
  }

  /** A value which is further away from a boundary is on the side which its digits tell. */
  private static final double BOUNDARY_DISTANCE = 1.0E-9;

  /**
   * The distance of a value from the next integer, or for <code>Round</code> from the next half
   * integer. It is read from the digits after the radix point, which a subtraction with the
   * precision of the engine would lose.
   */
  private static double boundaryDistance(ISymbol kind, IReal real) {
    final double fraction = Math.abs(ApfloatMath.frac(real.apfloatValue()).doubleValue());
    return kind == S.Round ? Math.abs(fraction - 0.5) : Math.min(fraction, 1.0 - fraction);
  }

  private static @AllowNIL IExpr printRoundingLimit(ISymbol messageHead, IExpr expr,
      EvalEngine engine) {
    // Internal precision limit `1` reached while evaluating `2`.
    return Errors.printMessage(messageHead, "meprec",
        F.List(EvalEngine.maxExtraPrecisionText(), F.unaryAST1(messageHead, expr)), engine);
  }

  /**
   * {@link #exactInteger(ISymbol, ISymbol, IExpr, INumber, EvalEngine)} for a value from
   * <code>2^52</code> on, whose first digits after the radix point are known. The side of the
   * boundary has to be decided only if they don't tell the value from it.
   *
   * @return <code>null</code> if the digits decide the integer
   */
  private static @AllowNIL IExpr exactLargeInteger(ISymbol kind, ISymbol messageHead, IExpr expr,
      IReal real, EvalEngine engine) {
    final IRational boundary =
        kind == S.Round ? real.floorFraction().add(F.C1D2) : real.roundExpr();
    if (boundaryDistance(kind, real) > BOUNDARY_DISTANCE) {
      return null;
    }
    final IExpr difference = engine.evaluate(F.Subtract(expr, boundary));
    final IExpr value = difference.isNumber() ? difference
        : engine.evalExactN(difference, ROUNDING_DIGITS);
    if (!value.isReal()) {
      return null;
    }
    int sign = ((IReal) value).complexSign();
    if (sign == 0) {
      sign = CompareUtil.numericSignOrExactZero(difference, engine);
      if (sign == CompareUtil.UNCERTAIN) {
        return printRoundingLimit(messageHead, expr, engine);
      }
      if (sign == CompareUtil.NOT_COMPARABLE) {
        return null;
      }
    }
    return roundedTo(kind, boundary, sign);
  }

  /**
   * The integer for a value on the side <code>sign</code> of a boundary, an integer or for
   * <code>Round</code> a half integer.
   *
   * @return <code>null</code> for a value which is the half integer
   */
  private static IExpr roundedTo(ISymbol kind, IExpr boundary, int sign) {
    if (kind == S.Round) {
      final IInteger floor = ((IRational) boundary).floor();
      // on the half integer itself the value would be a fraction and no expression
      return sign > 0 ? floor.inc() : sign < 0 ? floor : null;
    }
    final IInteger n = (IInteger) boundary;
    final boolean down = kind == S.Floor || (kind == S.IntegerPart && n.isPositive());
    if (down) {
      return sign < 0 ? n.dec() : n;
    }
    return sign > 0 ? n.inc() : n;
  }

  /**
   * The digits beyond the last one asked for with which an exact value is evaluated to read its
   * digits; a value which is closer to a boundary between two digit strings is that boundary.
   */
  private static final long GUARD_DIGITS = 11;

  /** The fewest digits a value is evaluated with to read digits of it. */
  private static final long MIN_REAL_DIGITS = 20;

  /**
   * The digits of a non-negative rational number in any base, or of a real number in a base greater
   * than <code>36</code>, which has no digit characters. An approximate number has as many
   * significant digits in the base as its precision allows.
   *
   * @return <code>null</code> for a number which has no finite value
   */
  private static RealDigitsResult realDigitsExact(IReal realNumber, int radix, long length,
      long startDigit) {
    BigInteger num;
    BigInteger den;
    long available = Long.MAX_VALUE;
    if (realNumber.isRational()) {
      num = ((IRational) realNumber).toBigNumerator();
      den = ((IRational) realNumber).toBigDenominator();
    } else if (realNumber instanceof Num) {
      double d = realNumber.doubleValue();
      if (!Double.isFinite(d)) {
        return null;
      }
      java.math.BigDecimal exact = new java.math.BigDecimal(d);
      num = exact.unscaledValue().abs();
      den = BigInteger.ONE;
      if (exact.scale() > 0) {
        den = BigInteger.TEN.pow(exact.scale());
      } else {
        num = num.multiply(BigInteger.TEN.pow(-exact.scale()));
      }
      available = Math.round(53.0 * Math.log(2.0) / Math.log(radix));
    } else {
      Apfloat a = ApfloatMath.abs(realNumber.apfloatValue());
      BigInteger r = BigInteger.valueOf(a.radix());
      if (a.isZero()) {
        num = BigInteger.ZERO;
        den = BigInteger.ONE;
      } else {
        long exponent = a.scale() - a.size();
        num = ApfloatMath.scale(a, -exponent).truncate().toBigInteger();
        den = BigInteger.ONE;
        if (exponent >= 0) {
          num = num.multiply(RealDigitsResult.power(r, exponent));
        } else {
          den = RealDigitsResult.power(r, -exponent);
        }
      }
      if (a.precision() != Apfloat.INFINITE) {
        available = (long) Math.floor(a.precision() * Math.log(a.radix()) / Math.log(radix));
      }
    }
    return RealDigitsResult.create(num, den, radix, length, startDigit, available);
  }

  /** The zeros in front of a terminating fraction are given by the exponent alone. */
  private static IAST withoutLeadingZeros(IAST digits) {
    int first = 1;
    while (first < digits.argSize() && digits.get(first).isZero()) {
      first++;
    }
    return first == 1 ? digits : digits.subList(first);
  }

  public static @AllowNIL IExpr realDigits(IExpr arg1, int radix, long length, long startDigit) {
    INumber number = null;
    if (arg1.isReal()) {
      number = (IReal) arg1;
    } else if (F.isPresent(length)) {
      return truncatedDigits(arg1, radix, length, startDigit);
    } else {
      final EvalEngine engine = EvalEngine.get();
      if (arg1.isNumericFunction(true) && engine.evaluate(F.N(arg1, MIN_REAL_DIGITS)).isZero()) {
        // The value `1` did not evaluate to a sufficiently precise finite number.
        return Errors.printMessage(S.RealDigits, "fnumx", F.list(arg1), engine);
      }
      number = arg1.evalNumber();
    }
    if (number != null && number.isReal()) {
      return digitsOfReal((IReal) number, radix, length, startDigit, true);
    }
    return F.NIL;
  }

  /**
   * The digits of the real value of the expression <code>x</code>, cut off and not rounded. A value
   * within the error of its last digits from a boundary between two digit strings is that boundary:
   * <code>(Sqrt(2)+Sqrt(3))^2-2*Sqrt(6)</code> has the digits of <code>5</code>.
   *
   * @return {@link F#NIL} if <code>x</code> has no real value, or a message was printed because it
   *         cannot be told from <code>0</code>
   */
  private static @AllowNIL IExpr truncatedDigits(IExpr x, int radix, long length, long startDigit) {
    // decimal digits for one place: 0.30103 for a binary one
    final double digitsPerPlace = Math.log10(radix);
    long needed = (long) Math
        .ceil((length + (F.isPresent(startDigit) ? Math.abs(startDigit) : 0)) * digitsPerPlace);
    // digits beyond the last one asked for: N rounds its last digit, and a run of 9s or 0s which
    // ends within them decides the digits asked for
    long digits = Math.max(needed + GUARD_DIGITS, 16);
    // near the precision limit at least 10 guard digits
    digits = Math.min(digits, Math.max(Config.MAX_PRECISION_APFLOAT, needed + 10));
    final EvalEngine engine = EvalEngine.get();
    IExpr value = engine.evaluate(F.N(x, digits));
    if (value.isReal() && F.isPresent(startDigit)) {
      // a position far below the leading digit is that many digits away from it
      final long reach = ((IReal) value).apfloatValue().scale()
          + (long) Math.ceil((length - startDigit) * digitsPerPlace);
      if (reach + GUARD_DIGITS > digits && digits < Config.MAX_PRECISION_APFLOAT) {
        digits = Math.min(reach + GUARD_DIGITS, Config.MAX_PRECISION_APFLOAT);
        value = engine.evaluate(F.N(x, digits));
      }
    }
    if (!value.isReal()) {
      return F.NIL;
    }
    if (value.isZero()) {
      // The value `1` did not evaluate to a sufficiently precise finite number.
      return Errors.printMessage(S.RealDigits, "fnumx", F.list(x), engine);
    }
    final Apfloat center = ((IReal) value).apfloatValue().precision(digits + 5);
    final Apfloat high = center.add(ApfloatMath.scale(center, 2 - digits));
    return digitsOfReal(F.num(high), radix, length, startDigit, false);
  }

  /**
   * The digits of the real number <code>number</code>.
   *
   * @param roundLast take the digits of an arbitrary precision number from its value rounded to
   *        binary digits; else from its stored decimal digits
   * @return {@link F#NIL} if the digits cannot be determined
   */
  private static @AllowNIL IExpr digitsOfReal(IReal number, int radix, long length, long startDigit,
      boolean roundLast) {
    IReal realNumber = number;
    if (realNumber.isNegative()) {
      realNumber = realNumber.abs();
    }

    if (realNumber.isInteger() && realNumber.isZero() && F.isPresent(length)
        && F.isNotPresent(startDigit)) {
      return F.list(F.constantArray(F.C0, (int) length), F.C0);
    }
    Apfloat apfloat;
    if (realNumber.isFraction() && F.isNotPresent(length) && F.isNotPresent(startDigit)) {
      Apint numer = new Apint(((IFraction) realNumber).toBigNumerator());
      Apint denom = new Apint(((IFraction) realNumber).toBigDenominator());
      Aprational aprational = new Aprational(numer, denom);
      RealDigitsResult rd = RealDigitsResult.create(aprational, radix);
      return F.list(withoutLeadingZeros(rd.getDigitsList()), F.ZZ(rd.getNumberOfLeftDigits()));
    } else if (radix > 36 || realNumber.isRational()) {
      // the digits of an exact number are computed exactly: 3/4+2^(-2000) starts with 7,5,0
      RealDigitsResult rd = realDigitsExact(realNumber, radix, length, startDigit);
      if (rd == null) {
        return F.NIL;
      }
      return F.list(rd.getDigitsList(), F.ZZ(rd.getNumberOfLeftDigits()));
    } else if (realNumber instanceof Num && realNumber.isZero() && F.isNotPresent(startDigit)) {
      // a machine zero has no known digits; its exponent is the one of 2^-1075 in the given base
      IExpr exponent = F.ZZ((long) Math.ceil(-1075.0 * Math.log(2.0) / Math.log(radix)));
      if (F.isNotPresent(length)) {
        return F.list(F.list(F.C0), exponent);
      }
      return F.list(F.constantArray(S.Indeterminate, (int) length), exponent);
    } else if (realNumber instanceof Num && Double.isFinite(realNumber.doubleValue())) {
      // a machine number has 53 binary digits, which are 16 decimal digits; more digits asked for
      // are Indeterminate
      java.math.BigDecimal exact = new java.math.BigDecimal(realNumber.doubleValue());
      if (radix == 10) {
        if (F.isNotPresent(length)) {
          length = 16;
        }
        apfloat = new Apfloat(exact.round(new java.math.MathContext(16)), 16);
      } else {
        apfloat = new Apfloat(exact, 60);
        if (F.isNotPresent(length)) {
          // all places the 53 binary digits reach into, the last one rounded
          length = (long) Math.ceil(53.0 * Math.log(2.0) / Math.log(radix) - 1.0e-9);
          RealDigitsResult truncated = RealDigitsResult.create(apfloat, radix, length, startDigit);
          if (truncated != null) {
            Apfloat half = ApfloatMath.pow(new Apfloat(radix, 60),
                truncated.getNumberOfLeftDigits() - length).divide(new Apfloat(2, 60));
            apfloat = apfloat.add(half);
          }
        }
      }
    } else {
      apfloat = realNumber.apfloatValue();
      if (roundLast && radix == 10) {
        // the digits of the binary value, cut off at the precision
        apfloat = org.matheclipse.external.apfloat.ApfloatRounding.binaryDigits(apfloat);
      }
    }

    RealDigitsResult rd = RealDigitsResult.create(apfloat, radix, length, startDigit);
    if (rd != null) {
      return F.list(rd.getDigitsList(), F.ZZ(rd.getNumberOfLeftDigits()));
    }
    return F.NIL;
  }
}
