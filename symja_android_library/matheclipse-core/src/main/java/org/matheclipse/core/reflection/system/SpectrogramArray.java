package org.matheclipse.core.reflection.system;

import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <p>
 * Implement the SpectrogramArray function.
 * </p>
 * 
 * <pre>
 * SpectrogramArray(list)
 * SpectrogramArray(list, n)
 * SpectrogramArray(list, n, d)
 * SpectrogramArray(list, n, d, wfun)
 * SpectrogramArray(list, n, d, wfun, m)
 * </pre>
 * <p>
 * Returns the discrete Fourier transform (DFT) of partitions of list.
 * </p>
 */
public class SpectrogramArray extends AbstractFunctionEvaluator {

  public SpectrogramArray() {}

  @Override
  public IExpr evaluate(final IAST ast, final EvalEngine engine) {
    // SpectrogramArray[list, n, d, wfun, m]
    // Arg 1: list
    // Arg 2: n (partition length), default: twice the largest power of two up to Sqrt(Length(list))
    // Arg 3: d (offset), default: Round(n/3)
    // Arg 4: wfun (window function), default: DirichletWindow (effectively 1)
    // Arg 5: m (padding length), default: n

    // Force input to numeric precision (N)
    IExpr listExpr = engine.evalN(ast.arg1());
    if (!listExpr.isList()) {
      return F.NIL;
    }
    IAST list = (IAST) listExpr;

    int listLength = list.argSize();
    int n = intArg(ast, 2);
    int d = intArg(ast, 3);
    if (n <= 0) {
      // the default partitions of ShortTimeFourier and Spectrogram
      n = SpectralFunctions.defaultPartitionLength(listLength);
    } else if (n > listLength) {
      // The partition size `1` should be smaller than or equal to the length of the input data.
      return Errors.printMessage(S.SpectrogramArray, "wlength2", F.list(F.ZZ(n)), engine);
    }
    if (d <= 0) {
      // the partitions start at every third of their length
      d = (int) Math.max(1, Math.round(n / 3.0));
    }
    IExpr wfun = ast.argSize() >= 4 ? ast.arg4() : F.DirichletWindow;
    int m = intArg(ast, 5);
    if (m <= 0) {
      m = n;
    }

    // 6. Generate Partitions
    // We use Partition[list, n, d, {1, 1}, paddingValue]
    // Alignment {1, 1} ensures we start at index 1 and allow overhangs at the end.

    // Determine Padding Value:
    // Observations show SpectrogramArray repeats the last element for padding
    // instead of using 0.
    IExpr paddingValue = F.C0;
    if (list.size() > 1) {
      paddingValue = list.last();
    }

    IAST partitions = F.Partition(list, F.ZZ(n), F.ZZ(d), F.List(F.C1, F.C1), paddingValue);
    IExpr evalPartitions = engine.evaluate(partitions);

    if (!evalPartitions.isList()) {
      return F.NIL;
    }
    IAST partitionList = (IAST) evalPartitions;

    IExpr windowWeights = windowWeights(wfun, n, engine);

    // Process partitions: Apply Window -> Pad -> Fourier
    IASTAppendable result = F.ListAlloc(partitionList.argSize());
    for (IExpr part : partitionList) {
      result.append(windowedFourier(part, windowWeights, n, m));
    }

    // Evaluate the final list of Fourier transforms
    return engine.evaluate(result);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_5;
  }

  /**
   * The machine integer at position {@code position} of {@code ast}, or a number {@code <= 0} if
   * there is none, so that the caller uses its default.
   */
  static int intArg(IAST ast, int position) {
    if (ast.argSize() >= position) {
      IExpr arg = ast.get(position);
      if (arg.isInteger()) {
        return arg.toIntDefault();
      }
    }
    return -1;
  }

  /**
   * The numeric weights of the window function {@code wfun} for partitions of length {@code n}:
   * {@code wfun} itself if it is a list, otherwise {@code wfun} sampled from {@code -1/2} to
   * {@code 1/2}. {@code F.NIL} for the rectangular window.
   */
  static IExpr windowWeights(IExpr wfun, int n, EvalEngine engine) {
    if (wfun == S.DirichletWindow || wfun.equals(F.C1)) {
      return F.NIL;
    }
    if (wfun.isList()) {
      return engine.evalN(wfun);
    }
    IExpr range = F.Subdivide(F.CN1D2, F.C1D2, F.ZZ(n - 1));
    return engine.evaluate(F.N(F.Map(wfun, range)));
  }

  /**
   * The unevaluated Fourier transform of one partition: the partition is multiplied by the
   * {@code windowWeights} (unless they are {@code F.NIL}), padded with zeros to the FFT length
   * {@code m} if {@code m > n}, and transformed with {@code FourierParameters -> {1, -1}}, the
   * signal processing convention.
   *
   * <p>
   * The padding is for the FFT length, not the one which filled the last partition.
   */
  static IAST windowedFourier(IExpr partition, IExpr windowWeights, int n, int m) {
    return windowedFourier(partition, windowWeights, n, m, F.CN1);
  }

  /**
   * The unevaluated Fourier transform of one partition like
   * {@link #windowedFourier(IExpr, IExpr, int, int)}, with the Fourier parameters
   * <code>{1, b}</code>.
   */
  static IAST windowedFourier(IExpr partition, IExpr windowWeights, int n, int m, IExpr b) {
    IExpr currentPartition = partition;
    if (windowWeights.isPresent()) {
      currentPartition = F.Times(currentPartition, windowWeights);
    }
    if (m > n) {
      currentPartition = F.PadRight(currentPartition, F.ZZ(m), F.C0);
    }
    return F.Fourier(currentPartition, F.Rule(S.FourierParameters, F.List(F.C1, b)));
  }
}
