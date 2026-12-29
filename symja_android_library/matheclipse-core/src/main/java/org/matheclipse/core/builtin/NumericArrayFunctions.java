package org.matheclipse.core.builtin;

import java.math.BigDecimal;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.expression.data.NumericArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumericArray;

public class NumericArrayFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.NumericArray.setEvaluator(new NumericArray());
      S.NumericArrayQ.setEvaluator(new NumericArrayQ());
      S.NumericArrayType.setEvaluator(new NumericArrayType());
      S.TotalLayer.setEvaluator(new TotalLayer());
    }
  }

  /**
   * <code>TotalLayer()[{a1, a2, ...}]</code> - the layer which adds numeric arrays of the same
   * dimensions: the machine-precision sum <code>a1 + a2 + ...</code>. Inputs with different
   * dimensions print <code>TotalLayer::incseqlen</code> and give <code>$Failed</code>.
   */
  private static class TotalLayer extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.head().isAST(S.TotalLayer, 1) || !ast.isAST1() || !ast.arg1().isList()
          || ast.arg1().argSize() == 0) {
        return F.NIL;
      }
      IAST inputs = (IAST) ast.arg1();
      for (int i = 1; i < inputs.size(); i++) {
        if (!engine.evalTrue(F.ternaryAST3(S.ArrayQ, inputs.get(i), F.$b(), S.NumericQ))) {
          return F.NIL;
        }
      }
      IExpr firstDimensions = engine.evaluate(F.Dimensions(inputs.arg1()));
      for (int i = 2; i < inputs.size(); i++) {
        if (!engine.evaluate(F.Dimensions(inputs.get(i))).equals(firstDimensions)) {
          // Length of sequence provided to port "`1`" is inconsistent with length of sequence
          // provided to port "`2`".
          Errors.printMessage(S.TotalLayer, "incseqlen",
              F.list(F.stringx("Input" + i), F.stringx("Input1")), engine);
          return S.$Failed;
        }
      }
      return engine.evaluate(F.N(F.Total(inputs)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the application to the input arrays is checked in evaluate()
      return ast.head().isAST() ? null : ARGS_0_INFINITY;
    }

    @Override
    public int status() {
      // there are no neural nets, only the sum of numeric arrays
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static class NumericArray extends AbstractEvaluator {

    /** Infer compact integer storage, or retain machine precision for real and complex data. */
    private static NumericArrayExpr automaticArray(IAST list) {
      int kind = automaticKind(list);
      if (kind < 0) {
        return null;
      }
      if ((kind & 3) != 0) {
        if (!losslessMachineNumbers(list)) {
          return null;
        }
        return NumericArrayExpr.newListByType(list,
            (kind & 6) != 0 ? NumericArrayExpr.ComplexReal64 : NumericArrayExpr.Real64, S.All);
      }
      if (kind != 0) {
        return null;
      }
      byte[] types = {NumericArrayExpr.UnsignedInteger8, NumericArrayExpr.Integer8,
          NumericArrayExpr.UnsignedInteger16, NumericArrayExpr.Integer16,
          NumericArrayExpr.UnsignedInteger32, NumericArrayExpr.Integer32,
          NumericArrayExpr.UnsignedInteger64, NumericArrayExpr.Integer64};
      for (byte type : types) {
        NumericArrayExpr result = NumericArrayExpr.newListByType(list, type, S.All);
        if (result != null) {
          return result;
        }
      }
      return null;
    }

    /** Bit flags: machine real, machine complex, exact complex, exact noninteger. */
    private static int automaticKind(IExpr expr) {
      if (expr.isList()) {
        int kind = 0;
        for (IExpr item : (IAST) expr) {
          int next = automaticKind(item);
          if (next < 0) {
            return -1;
          }
          kind |= next;
        }
        return kind;
      }
      if (expr.isMachineNumber()) {
        return expr.isReal() ? 1 : 2;
      }
      return expr.isInteger() ? 0 : expr.isRational() ? 8 : expr.isComplex() ? 4 : -1;
    }

    /** Automatic conversion must not silently round exact numbers or arbitrary precision data. */
    private static boolean losslessMachineNumbers(IExpr expr) {
      if (expr.isList()) {
        return ((IAST) expr).forAll(NumericArray::losslessMachineNumbers);
      }
      if (expr.isMachineNumber()) {
        return !expr.isNonFiniteDoubleNumber();
      }
      if (expr instanceof IComplex) {
        IComplex complex = (IComplex) expr;
        return losslessMachineNumbers(complex.re()) && losslessMachineNumbers(complex.im());
      }
      if (expr instanceof IRational) {
        IRational rational = (IRational) expr;
        double value = expr.evalf();
        return Double.isFinite(value) && new BigDecimal(value)
            .multiply(new BigDecimal(rational.toBigDenominator()))
            .compareTo(new BigDecimal(rational.toBigNumerator())) == 0;
      }
      return false;
    }

    /** The bits of an integer type like <code>"UnsignedInteger8"</code>. */
    private static int integerBits(String type) {
      return Integer.parseInt(type.substring(type.indexOf("Integer") + "Integer".length()));
    }

    /**
     * An element or a nested list clipped to the range of the type.
     *
     * @param type a real or an integer type
     * @param round integer types: round to the nearest integer instead of cutting off the fraction
     * @return {@link F#NIL} if there is an element which is no real number
     */
    private static @AllowNIL IExpr clip(IExpr element, String type, boolean round, EvalEngine engine) {
      if (element.isList()) {
        IAST list = (IAST) element;
        IASTAppendable result = F.ListAlloc(list.argSize());
        for (IExpr arg : list) {
          IExpr clipped = clip(arg, type, round, engine);
          if (clipped.isNIL()) {
            return F.NIL;
          }
          result.append(clipped);
        }
        return result;
      }
      if (!element.isReal()) {
        return F.NIL;
      }
      if (type.startsWith("Real")) {
        double max = type.equals("Real32") ? Float.MAX_VALUE : Double.MAX_VALUE;
        return F.num(Math.max(-max, Math.min(max, element.evalf())));
      }
      boolean unsigned = type.startsWith("Unsigned");
      int bits = integerBits(type);
      IInteger min = unsigned ? F.C0 : F.C2.powerRational(bits - 1).negate();
      IInteger max = F.C2.powerRational(unsigned ? bits : bits - 1).subtract(F.C1);
      IExpr number = engine.evaluate(round ? F.Round(element) : F.IntegerPart(element));
      if (!number.isInteger()) {
        return F.NIL;
      }
      IInteger integer = (IInteger) number;
      return integer.isLT(min) ? min : (integer.isGT(max) ? max : integer);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.isAST1() ? S.Automatic : ast.arg2();
      if (arg2 == S.Automatic && !ast.isAST3()) {
        if (arg1.isNumericArray()) {
          return arg1;
        }
        IExpr list = arg1.isList() ? arg1 : arg1.normal(false);
        if (list.isList()) {
          if (list.isEmptyList()) {
            return list;
          }
          NumericArrayExpr result = automaticArray((IAST) list);
          if (result != null) {
            return result;
          }
          return Errors.printMessage(ast.topHead(), "nconvss",
              F.list(arg1, S.Automatic, S.Check), engine);
        }
        return F.NIL;
      }
      if (ast.isAST3()) {
        boolean clipAndRound = ast.arg3().isString("ClipAndRound");
        if (!arg2.isString() || !(clipAndRound || ast.arg3().isString("ClipAndCoerce"))
            || !arg1.isList() || !(arg2.toString().startsWith("Real")
                || arg2.toString().contains("Integer"))) {
          return ast.arg3().isString("Check") ? ast.removeFromEnd(3) : F.NIL;
        }
        IExpr clipped = clip(arg1, arg2.toString(), clipAndRound, engine);
        return clipped.isNIL() ? F.NIL : F.binaryAST2(S.NumericArray, clipped, arg2);
      }
      if (arg2.isString()) {
        byte type = NumericArrayExpr.toType(arg2.toString());
        if (arg1 instanceof ByteArrayExpr) {
          ByteArrayExpr barr = (ByteArrayExpr) arg1;
          byte[] unsignedByteArr = barr.toData();
          if (unsignedByteArr.length == 0) {
            return F.CEmptyList;
          }
          if (type == NumericArrayExpr.UnsignedInteger8) {
            int[] dimension = new int[] {unsignedByteArr.length};
            return new NumericArrayExpr(unsignedByteArr, dimension, type);
          }
        }

        if (!arg1.isList()) {
          // for sparse arrays, byte arrays...
          arg1 = arg1.normal(false);
        }
        if (arg1.isList()) {
          if (arg1.isEmptyList()) {
            return F.CEmptyList;
          }
          NumericArrayExpr result = NumericArrayExpr.newListByType((IAST) arg1, type, S.All);
          if (result != null) {
            return result;
          }
          // The argument `1` cannot be converted to a NumericArray of type `2` using method `3`
          return Errors.printMessage(ast.topHead(), "nconvss", F.list(arg1, arg2, S.Check), engine);
        }
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  private static class NumericArrayQ extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.booleSymbol(ast.arg1().isNumericArray());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class NumericArrayType extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isNumericArray()) {
        INumericArray numericArray = (INumericArray) arg1;
        return F.$str(numericArray.getStringType());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private NumericArrayFunctions() {}
}
