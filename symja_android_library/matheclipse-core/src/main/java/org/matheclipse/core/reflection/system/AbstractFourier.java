package org.matheclipse.core.reflection.system;

import org.hipparchus.complex.Complex;
import org.hipparchus.transform.DftNormalization;
import org.hipparchus.transform.FastFourierTransformer;
import org.hipparchus.transform.TransformType;
import org.hipparchus.util.FastMath;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.fft.FFT;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * Numeric discrete Fourier transform shared by <code>Fourier</code> and
 * <code>InverseFourier</code>.
 *
 * <p>
 * With <code>FourierParameters -> {a, b}</code> and the direction <code>d</code> (see
 * {@link #direction()}) a list <code>u</code> of length <code>n</code> is transformed into
 *
 * <pre>
 * v[s] = n^(-(1 - d*a)/2) * Sum(u[r] * Exp(2*Pi*I*d*b*(r-1)*(s-1)/n), {r, 1, n})
 * </pre>
 *
 * A rectangular array is transformed along every dimension, with the factor of all dimensions
 * applied once. <code>f(list, {p1, p2, ...})</code> of a one-dimensional list returns only the
 * given positions, computed with <code>d = 1</code> in the exponent for both functions.
 */
public abstract class AbstractFourier extends AbstractFunctionOptionEvaluator {

  /**
   * The sign of the exponent: <code>1</code> for <code>Fourier</code>, <code>-1</code> for
   * <code>InverseFourier</code>.
   */
  protected abstract int direction();

  @Override
  @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
      justification = "a scale of exactly 1.0 skips the multiplication")
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    IExpr arg1 = ast.arg1();
    if (argSize == 1 || ast.argSize() == 1) {
      final IExpr precise = ArbitraryFourier.transform(arg1, options[0], direction(), engine);
      if (precise.isPresent()) {
        return precise;
      }
    }
    // Force numeric evaluation of the input list
    IExpr listExpr = engine.evalN(arg1);
    if (listExpr.isSparseArray()) {
      // the transform of a sparse array is dense: work on its ordinary list form
      listExpr = listExpr.normal(false);
    }
    if (!listExpr.isList()) {
      return F.NIL;
    }

    try {
      // FourierParameters, default {0, 1}
      double paramA = 0.0;
      double paramB = 1.0;
      final IExpr fourierParameters = options[0];
      if (fourierParameters.isList2()) {
        IAST params = (IAST) fourierParameters;
        paramA = params.arg1().evalfNaN();
        paramB = params.arg2().evalfNaN();
        if (Double.isNaN(paramA) || Double.isNaN(paramB)) {
          return F.NIL;
        }
        if (params.arg2().isInteger() && Math.abs(paramB) >= 0x1p53) {
          // a machine number would round the integer: exp(2 Pi I b r s/n) and the chirp
          // exp(Pi I b k^2/n) are periodic in b with period 2 n, so b modulo 2 times the product
          // of the dimensions is exact for every dimension
          long period = periodOfFactor(listExpr);
          if (period > 0) {
            paramB = ((IInteger) params.arg2()).mod(F.ZZ(period)).toLong();
          }
        }
      }

      // f(list, {p1, p2, ...}): selected positions only
      if (ast.argSize() >= 2 && ast.arg2().isList()) {
        IAST positions = (IAST) ast.arg2();
        return computeSparse(listExpr, positions, paramA, paramB, originalAST);
      }

      if (listExpr.isEmptyList() || !S.ArrayQ.ofQ(engine, listExpr, F.$b(), S.NumericQ)) {
        // Argument `1` is not a non-empty list or rectangular array of numeric quantities.
        return Errors.printMessage(ast.topHead(), "fftl", F.list(arg1), engine);
      }
      if (((IAST) listExpr).exists(x -> x.isList())) {
        // a rectangular array of numbers, transformed along every dimension without a factor, and
        // the factor of all the dimensions applied once: rounding then leaves 5. as 5.
        // a = direction() makes the factor of each one-dimensional step 1
        IExpr transformed = computeRecursive(listExpr, direction(), paramB);
        double scale =
            1.0 / Math.pow(countElements(listExpr), (1.0 - direction() * paramA) / 2.0);
        return realOrComplex(
            scale == 1.0 ? transformed : engine.evaluate(F.Times(F.num(scale), transformed)));
      }
      return realOrComplex(computeRecursive(listExpr, paramA, paramB));

    } catch (RuntimeException rex) {
      // Likely numeric errors or interrupt
      return F.NIL;
    }
  }

  /**
   * Computes specific positions of the DFT. A one-dimensional list uses the direct summation for
   * the requested indices; a multidimensional array is transformed completely and the positions
   * are extracted.
   */
  private IExpr computeSparse(IExpr listExpr, IAST positions, double a, double b,
      IAST originalAST) {
    IAST list = (IAST) listExpr;
    if (list.size() > 1 && list.arg1().isList()) {
      IExpr fullResult = computeRecursive(listExpr, a, b);
      return F.Extract(fullResult, positions);
    }

    int n = list.argSize();
    Complex[] input = Convert.list2Complex(list);
    if (input == null) {
      return F.NIL;
    }

    IASTAppendable result = F.ListAlloc(positions.argSize());
    double scale = 1.0 / Math.pow(n, (1.0 - direction() * a) / 2.0);
    // selected positions use the exponent Exp(2*Pi*I*b*r*s/n) for both functions; only the factor
    // follows the direction
    double basePhase = 2.0 * Math.PI * b / n;

    for (IExpr p : positions) {
      int pInt = p.toIntDefault();
      if (F.isNotPresent(pInt)) {
        return F.NIL;
      }
      if (Math.abs(pInt) > list.argSize()) {
        // Position specification `1` in `2` is not applicable.
        return Errors.printMessage(originalAST.topHead(), "psl1",
            F.List(positions, originalAST));
      }

      // 0-based index s; a negative position counts from the end, -1 is the last element
      int s = pInt < 0 ? n + pInt : pInt - 1;
      if (s < 0) {
        s += n;
      }
      double[] term = dftTerm(input, basePhase * s, scale);
      result.append(F.complexNum(term[0], term[1]));
    }
    return result;
  }

  /**
   * The imaginary parts which are rounding errors: at most this many units of the last place of the
   * largest number per element of the transform.
   */
  private static final double ROUNDING_ULPS = 8.0;

  /**
   * A transform whose imaginary parts are all rounding errors in the scale of its numbers is real,
   * as the inverse transform of a conjugate symmetric list. Otherwise every number of it is
   * complex, also one whose imaginary part is zero.
   *
   * @param transform a list or an array of machine numbers, or {@link F#NIL}
   */
  private static IExpr realOrComplex(IExpr transform) {
    if (!transform.isList()) {
      return transform;
    }
    // the largest absolute value, the largest imaginary part and the number of elements
    final double[] bounds = new double[3];
    if (!bounds(transform, bounds)) {
      return transform;
    }
    final boolean real = bounds[1] <= ROUNDING_ULPS * bounds[2] * Math.ulp(1.0) * bounds[0];
    return transform.replaceAll(x -> {
      if (!x.isNumber()) {
        return F.NIL;
      }
      if (real) {
        final double re = ((INumber) x).reDoubleValue();
        if (re == 0.0) {
          // also a negative zero
          return F.CD0;
        }
        return x.isReal() ? F.NIL : F.num(re);
      }
      return x.isReal() ? F.complexNum(((INumber) x).reDoubleValue(), 0.0) : F.NIL;
    }).orElse(transform);
  }

  /**
   * Collect the largest absolute value, the largest absolute imaginary part and the number of the
   * machine numbers of a list or an array.
   *
   * @return <code>false</code> if an element is no machine number
   */
  private static boolean bounds(IExpr expr, double[] bounds) {
    if (expr.isList()) {
      for (IExpr element : (IAST) expr) {
        if (!bounds(element, bounds)) {
          return false;
        }
      }
      return true;
    }
    if (!(expr instanceof INum) && !(expr instanceof IComplexNum)) {
      return false;
    }
    final INumber number = (INumber) expr;
    final double im = Math.abs(number.imDoubleValue());
    bounds[0] = Math.max(bounds[0], Math.hypot(number.reDoubleValue(), im));
    bounds[1] = Math.max(bounds[1], im);
    bounds[2]++;
    return true;
  }

  /**
   * <code>scale * Sum(input[r] * Exp(I * phase * r), {r, 0, n-1})</code>
   *
   * @return the real and the imaginary part
   */
  private static double[] dftTerm(Complex[] input, double phase, double scale) {
    double sumRe = 0.0;
    double sumIm = 0.0;
    for (int r = 0; r < input.length; r++) {
      double theta = phase * r;
      double wRe = Math.cos(theta);
      double wIm = Math.sin(theta);
      double uRe = input[r].getReal();
      double uIm = input[r].getImaginary();
      sumRe += (uRe * wRe - uIm * wIm);
      sumIm += (uRe * wIm + uIm * wRe);
    }
    return new double[] {scale * sumRe, scale * sumIm};
  }

  /** The number of elements of a rectangular array. */
  private static long countElements(IExpr expr) {
    if (!expr.isList()) {
      return 1L;
    }
    long count = 0L;
    for (IExpr part : (IAST) expr) {
      count += countElements(part);
    }
    return count;
  }

  /**
   * Multidimensional transform: a list of numbers is transformed directly; otherwise all inner
   * dimensions are transformed recursively and then the outer dimension.
   */
  private IExpr computeRecursive(IExpr expr, double a, double b) {
    if (!expr.isList()) {
      return expr;
    }
    IAST list = (IAST) expr;

    // Base Case: 1D List of Numbers
    if (list.size() > 1 && list.arg1().isNumber()) {
      return compute1D(list, a, b);
    }

    // N-Dimensional Case
    if (list.size() > 1) {
      // transform the inner dimensions of each sub-tensor
      IASTAppendable subTransformed = F.ListAlloc(list.argSize());
      for (IExpr row : list) {
        subTransformed.append(computeRecursive(row, a, b));
      }
      return transformOuterDimension(subTransformed, a, b);
    }

    if (list.isEmpty()) {
      return F.CEmptyList;
    }
    return compute1D(list, a, b);
  }

  /**
   * Transforms the outermost dimension of a multidimensional tensor.
   * <p>
   * It uses Transpose to peel off dimensions until it reaches a 1D list, applies the transform, and
   * then reverses the transposes.
   */
  private IExpr transformOuterDimension(IAST list, double a, double b) {
    // If the elements are numbers, we are at the bottom -> Apply 1D Transform
    if (list.size() > 1 && list.arg1().isNumber()) {
      return compute1D(list, a, b);
    }

    // swap the outer dimension with the second one: list is [N1, N2, ...], transposed [N2, N1, ...]
    IExpr transposedExpr = F.eval(F.Transpose(list));
    if (!transposedExpr.isList()) {
      // Fallback for ragged arrays or errors
      return list;
    }
    IAST transposed = (IAST) transposedExpr;

    IASTAppendable result = F.ListAlloc(transposed.argSize());
    // each element of the new outer dimension (originally Dim 2) is a tensor whose outer dimension
    // is the original Dim 1
    for (IExpr row : transposed) {
      if (row.isList()) {
        result.append(transformOuterDimension((IAST) row, a, b));
      } else {
        result.append(row);
      }
    }

    // Transpose back to restore original dimension order
    return F.eval(F.Transpose(result));
  }

  /**
   * Twice the product of the lengths of the dimensions of a rectangular array: a period of the
   * transforms along all of its dimensions in the frequency factor <code>b</code>.
   *
   * @return <code>-1</code> if the product doesn't fit into a long
   */
  private static long periodOfFactor(IExpr array) {
    long period = 2L;
    IExpr level = array;
    try {
      while (level.isList() && level.argSize() > 0) {
        period = Math.multiplyExact(period, level.argSize());
        level = level.first();
      }
    } catch (ArithmeticException ae) {
      return -1L;
    }
    return period;
  }

  private IExpr compute1D(IAST list, double a, double b) {
    int n = list.argSize();
    Complex[] input = Convert.list2Complex(list);
    if (input == null) {
      return F.NIL;
    }

    Complex[] output;
    double targetScale = 1.0 / Math.pow(n, (1.0 - direction() * a) / 2.0);
    double sign = direction() * b;

    if (isPowerOfTwo(n) && (sign == 1.0 || sign == -1.0)) {
      FastFourierTransformer fft = new FastFourierTransformer(DftNormalization.STANDARD);
      // Hipparchus FORWARD is exp(-i...) with scale 1, INVERSE is exp(+i...) with scale 1/n
      TransformType type = sign == 1.0 ? TransformType.INVERSE : TransformType.FORWARD;
      double hipparchusScale = type == TransformType.INVERSE ? 1.0 / n : 1.0;
      output = fft.transform(input, type);
      double correction = targetScale / hipparchusScale;
      if (Math.abs(correction - 1.0) > 1e-15) {
        for (int i = 0; i < n; i++) {
          output[i] = output[i].multiply(correction);
        }
      }
    } else if (n < DIRECT_DFT_LIMIT) {
      // a short list: the direct sum
      output = new Complex[n];
      if (sign == Math.rint(sign)) {
        directSum(input, output, Math.floorMod((long) sign, (long) n), targetScale);
      } else {
        double constant = sign * 2.0 * Math.PI / n;
        for (int s = 0; s < n; s++) {
          double[] term = dftTerm(input, constant * s, targetScale);
          output[s] = new Complex(term[0], term[1]);
        }
      }
    } else {
      // any other length or frequency factor b: Bluestein's chirp transform in O(n log n)
      double[] re = new double[n];
      double[] im = new double[n];
      for (int r = 0; r < n; r++) {
        re[r] = input[r].getReal();
        im[r] = input[r].getImaginary();
      }
      FFT.unscaled(re, im, sign);
      output = new Complex[n];
      for (int s = 0; s < n; s++) {
        output[s] = new Complex(targetScale * re[s], targetScale * im[s]);
      }
    }
    if (sign == Math.rint(sign) && isReal(input)) {
      // the transform of real numbers is conjugate symmetric, also in its last digits
      for (int s = 0; 2 * s <= n; s++) {
        final int mirrored = s == 0 ? 0 : n - s;
        output[mirrored] = s == mirrored ? new Complex(output[s].getReal(), 0.0)
            : output[s].conjugate();
      }
    }
    return Convert.toVector(output);
  }

  private static boolean isReal(Complex[] input) {
    for (Complex z : input) {
      if (z.getImaginary() != 0.0) {
        return false;
      }
    }
    return true;
  }

  /**
   * <code>output[s] = scale*Sum(input[r]*Exp(2*Pi*I*b*r*s/n), {r, 0, n-1})</code> with the roots of
   * unity of reduced angles.
   *
   * @param b the frequency factor modulo <code>n</code>
   */
  private static void directSum(Complex[] input, Complex[] output, long b, double scale) {
    final int n = input.length;
    final double[] cos = new double[n];
    final double[] sin = new double[n];
    for (int k = 0; k < n; k++) {
      final int j = Math.min(k, n - k);
      final SinCos value = rootOfUnity(j, n);
      cos[k] = value.cos();
      sin[k] = k == j ? value.sin() : -value.sin();
    }
    for (int s = 0; s < n; s++) {
      double re = 0.0;
      double im = 0.0;
      for (int r = 0; r < n; r++) {
        final int k = (int) (b * r % n * s % n);
        final double uRe = input[r].getReal();
        final double uIm = input[r].getImaginary();
        re += uRe * cos[k] - uIm * sin[k];
        im += uRe * sin[k] + uIm * cos[k];
      }
      output[s] = new Complex(scale * re, scale * im);
    }
  }

  /** The angle <code>2*Pi*j/n</code> for <code>0&lt;=2*j&lt;=n</code>, folded to an eighth. */
  private static SinCos rootOfUnity(int j, int n) {
    if (4 * j > n) {
      // the reflection at Pi/2
      final double angle = Math.PI * (n - 2.0 * j) / n;
      return folded(angle, 8 * j < 3 * n ? Math.PI * (4.0 * j - n) / (2.0 * n) : Double.NaN, true);
    }
    final double angle = 2.0 * Math.PI * j / n;
    return folded(angle, 8 * j > n ? Math.PI * (n - 4.0 * j) / (2.0 * n) : Double.NaN, false);
  }

  /**
   * @param complement the difference of the angle to <code>Pi/2</code>, if it is smaller than the
   *        angle
   */
  private static SinCos folded(double angle, double complement, boolean reflected) {
    final double cos;
    final double sin;
    if (Double.isNaN(complement)) {
      cos = FastMath.cos(angle);
      sin = FastMath.sin(angle);
    } else {
      cos = FastMath.sin(complement);
      sin = FastMath.cos(complement);
    }
    return new SinCos(reflected ? -cos : cos, sin);
  }

  private record SinCos(double cos, double sin) {
  }

  /**
   * Lists shorter than this are transformed by the direct sum, longer ones which aren't a power of
   * two by {@link FFT#unscaled(double[], double[], double)}.
   */
  private static final int DIRECT_DFT_LIMIT = 32;

  private static boolean isPowerOfTwo(int n) {
    return n > 0 && (n & (n - 1)) == 0;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, //
        new IBuiltInSymbol[] {S.FourierParameters}, //
        new IExpr[] {F.List(F.C0, F.C1)});
  }
}
