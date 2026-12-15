package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * The discrete wavelet transforms and the operations on their result, the object
 * <code>DiscreteWaveletData({wind -> coefficients, ...}, wave, transform, dimensions)</code>.
 *
 * <p>
 * A wavelet index <code>wind</code> is the list of the digits of the path from the data to a node of
 * the transform tree: <code>0</code> is the low pass child and <code>1</code> the high pass child.
 * For matrices the digit is <code>2*rowDigit + columnDigit</code>. The data has rank 1 or 2.
 * Numeric data is transformed numerically, and symbolic data with the machine numbers of the
 * filters. With <code>WorkingPrecision -> Infinity</code> exact and symbolic data is transformed
 * exactly if the filters of the wavelet have a closed form.
 */
public final class WaveletTransforms {

  /** The largest number of coefficients of a transform. */
  private static final long MAX_COEFFICIENTS = 1_000_000L;

  /** The largest estimated size of an exact transform. */
  private static final long MAX_EXACT_SIZE = 200_000L;

  private enum Kind {
    DWT(S.DiscreteWaveletTransform, "DiscreteWaveletTransform"), //
    SWT(S.StationaryWaveletTransform, "StationaryWaveletTransform"), //
    DWPT(S.DiscreteWaveletPacketTransform, "DiscreteWaveletPacketTransform"), //
    SWPT(S.StationaryWaveletPacketTransform, "StationaryWaveletPacketTransform"), //
    LWT(S.LiftingWaveletTransform, "LiftingWaveletTransform");

    final ISymbol symbol;

    /** the name in the data object */
    final String name;

    Kind(ISymbol symbol, String name) {
      this.name = name;
      this.symbol = symbol;
    }

    boolean isPacket() {
      return this == DWPT || this == SWPT;
    }

    boolean isStationary() {
      return this == SWT || this == SWPT;
    }

    static Kind of(String transformName) {
      for (Kind kind : values()) {
        if (kind.name.equals(transformName)) {
          return kind;
        }
      }
      return null;
    }
  }

  /** How the data is extended beyond its ends. */
  private static final class Padding {
    static final Padding PERIODIC = new Padding("Periodic", null);

    final String name;
    /** the value of a constant padding */
    final IExpr constant;

    Padding(String name, IExpr constant) {
      this.name = name;
      this.constant = constant;
    }

    static Padding of(IExpr value) {
      if (value.isString()) {
        String name = value.toString();
        switch (name) {
          case "Periodic":
            return PERIODIC;
          case "Reflected":
          case "Reversed":
          case "Fixed":
            return new Padding(name, null);
          default:
            return null;
        }
      }
      return value.isReal() ? new Padding("Constant", value) : null;
    }

    boolean isPeriodic() {
      return name.equals("Periodic");
    }

    IExpr toExpr() {
      return constant != null ? constant : F.stringx(name);
    }

    /** The index of the element at position <code>i</code>, or <code>-1</code> for the constant. */
    int index(long i, int n) {
      if (i >= 0 && i < n) {
        return (int) i;
      }
      switch (name) {
        case "Periodic":
          return (int) Math.floorMod(i, (long) n);
        case "Reflected": {
          // abc -> ...cb|abc|ba...
          if (n == 1) {
            return 0;
          }
          long period = 2L * n - 2;
          long m = Math.floorMod(i, period);
          return (int) (m < n ? m : period - m);
        }
        case "Reversed": {
          // abc -> ...cba|abc|cba...
          long period = 2L * n;
          long m = Math.floorMod(i, period);
          return (int) (m < n ? m : period - 1 - m);
        }
        case "Fixed":
          return i < 0 ? 0 : n - 1;
        default:
          return -1;
      }
    }
  }

  /** The evaluated value; a constant is also expanded, so that the roots cancel. */
  private static IExpr canonical(IExpr value, EvalEngine engine) {
    IExpr result = engine.evaluate(value);
    return result.isNumericFunction() ? engine.evaluate(F.Expand(result)) : result;
  }

  /** A vector or a matrix of machine numbers or of expressions. */
  private static final class Tensor {
    final int[] dims;
    final double[] number;
    final IExpr[] exact;
    /** whether expressions are combined with the machine numbers of the filters */
    boolean machineFilters;

    Tensor(int[] dims, boolean isExact) {
      this.dims = dims;
      this.number = isExact ? null : new double[size(dims)];
      this.exact = isExact ? new IExpr[size(dims)] : null;
      if (isExact) {
        Arrays.fill(exact, F.C0);
      }
    }

    static int size(int[] dims) {
      return dims.length == 1 ? dims[0] : dims[0] * dims[1];
    }

    boolean isExact() {
      return exact != null;
    }

    IExpr entry(int i) {
      return exact != null ? exact[i] : F.num(number[i]);
    }

    IExpr toExpr() {
      if (dims.length == 1) {
        return F.mapRange(0, dims[0], i -> entry(i));
      }
      return F.mapRange(0, dims[0], r -> F.mapRange(0, dims[1], c -> entry(r * dims[1] + c)));
    }

    /** <code>this + other</code>, where <code>this</code> may be changed. */
    Tensor plus(Tensor other, EvalEngine engine) {
      for (int i = 0; i < size(dims); i++) {
        if (exact != null) {
          exact[i] = canonical(F.Plus(exact[i], other.exact[i]), engine);
        } else {
          number[i] += other.number[i];
        }
      }
      return this;
    }

    /** The part of the tensor with the first <code>newDims</code> elements in each direction. */
    Tensor crop(int[] newDims) {
      if (Arrays.equals(dims, newDims)) {
        return this;
      }
      Tensor result = new Tensor(newDims, isExact());
      result.machineFilters = machineFilters;
      int columns = newDims.length == 1 ? newDims[0] : newDims[1];
      int oldColumns = dims.length == 1 ? dims[0] : dims[1];
      for (int i = 0; i < size(newDims); i++) {
        int source = i / columns * oldColumns + i % columns;
        if (exact != null) {
          result.exact[i] = exact[source];
        } else {
          result.number[i] = number[source];
        }
      }
      return result;
    }
  }

  /** A linear map of vectors, given by its terms <code>coefficient * input element</code>. */
  private static final class LinearMap {
    private final int length;
    private final WaveletFilterBank.Filter filter;
    private final boolean sqrt2;
    private final int[] targets;
    /** the index of the input element of each term, <code>-1</code> for the padding constant */
    private final int[] sources;
    private final int[] taps;
    private int size;

    LinearMap(int length, int capacity, WaveletFilterBank.Filter filter, boolean sqrt2) {
      this.length = length;
      this.filter = filter;
      this.sqrt2 = sqrt2;
      this.targets = new int[capacity];
      this.sources = new int[capacity];
      this.taps = new int[capacity];
    }

    /** Add <code>filter[tap] * input[source]</code> to the output element <code>target</code>. */
    void add(int target, int source, int tap) {
      targets[size] = target;
      sources[size] = source;
      taps[size] = tap;
      size++;
    }

    /** Apply the map to all vectors of <code>x</code> in the direction <code>axis</code>. */
    Tensor apply(Tensor x, int axis, IExpr constant, EvalEngine engine) {
      int[] dims = x.dims.clone();
      dims[axis] = length;
      Tensor result = new Tensor(dims, x.isExact());
      result.machineFilters = x.machineFilters;
      boolean matrix = x.dims.length == 2;
      int lines = matrix ? x.dims[1 - axis] : 1;
      int inStride = matrix && axis == 0 ? x.dims[1] : 1;
      int outStride = matrix && axis == 0 ? dims[1] : 1;
      for (int line = 0; line < lines; line++) {
        engine.checkTimeLimit();
        int inStart = !matrix ? 0 : axis == 0 ? line : line * x.dims[1];
        int outStart = !matrix ? 0 : axis == 0 ? line : line * dims[1];
        if (x.isExact()) {
          applyExact(x, inStart, inStride, result, outStart, outStride, constant, engine);
        } else {
          double padding = constant == null ? 0.0 : constant.evalf();
          for (int i = 0; i < size; i++) {
            double value = sources[i] < 0 ? padding : x.number[inStart + sources[i] * inStride];
            result.number[outStart + targets[i] * outStride] += filter.value[taps[i]] * value;
          }
          if (sqrt2) {
            for (int i = 0; i < length; i++) {
              result.number[outStart + i * outStride] *= Math.sqrt(2.0);
            }
          }
        }
      }
      return result;
    }

    private void applyExact(Tensor x, int inStart, int inStride, Tensor result, int outStart,
        int outStride, IExpr constant, EvalEngine engine) {
      IASTAppendable[] sums = new IASTAppendable[length];
      for (int i = 0; i < length; i++) {
        sums[i] = F.PlusAlloc(filter.length() + 1);
      }
      boolean machine = x.machineFilters;
      double factor = sqrt2 ? Math.sqrt(2.0) : 1.0;
      for (int i = 0; i < size; i++) {
        IExpr coefficient =
            machine ? F.num(filter.value[taps[i]] * factor) : filter.exact[taps[i]];
        if (!coefficient.isZero()) {
          IExpr value = sources[i] < 0 ? constant : x.exact[inStart + sources[i] * inStride];
          sums[targets[i]].append(F.Times(coefficient, value));
        }
      }
      for (int i = 0; i < length; i++) {
        IExpr sum = sums[i].oneIdentity0();
        result.exact[outStart + i * outStride] =
            canonical(sqrt2 && !machine ? F.Times(F.Sqrt(F.C2), sum) : sum, engine);
      }
    }
  }

  /** The filters, the kind and the padding of a transform. */
  private static final class Scheme {
    final Kind kind;
    final Padding padding;
    /** the shifts of the indices of the two filters of a stationary transform */
    final int[] shift;
    /**
     * whether the two filters of a level use one window, as for the biorthogonal wavelets, which
     * starts at the position <code>offset</code>
     */
    final boolean commonWindow;
    final int offset;
    final WaveletFilterBank.Filter[] analysis;
    final WaveletFilterBank.Filter[] synthesis;
    final EvalEngine engine;

    Scheme(WaveletFilterBank bank, Kind kind, Padding padding, EvalEngine engine) {
      this.kind = kind;
      this.padding = padding;
      this.engine = engine;
      // a stationary transform of a biorthogonal wavelet takes the data apart with the dual filter
      boolean swap = kind.isStationary() && bank.isBiorthogonal();
      WaveletFilterBank.Filter analysisLow = swap ? bank.synthesis : bank.analysis;
      WaveletFilterBank.Filter synthesisLow = swap ? bank.analysis : bank.synthesis;
      WaveletFilterBank.Filter analysisHigh = synthesisLow.mirror();
      WaveletFilterBank.Filter synthesisHigh = analysisLow.mirror();
      if (kind == Kind.LWT) {
        // the lifting transform has details of the opposite sign
        analysisHigh = analysisHigh.negate();
        synthesisHigh = synthesisHigh.negate();
      }
      this.commonWindow = bank.isBiorthogonal() && kind != Kind.LWT;
      int longest = Math.max(analysisLow.length(), synthesisLow.length());
      this.offset = -((longest - 1) / 2);
      if (commonWindow && bank.analysis.start + bank.analysis.end() != 0) {
        // filters of odd orders have high pass filters of the opposite sign
        analysisHigh = analysisHigh.negate();
        synthesisHigh = synthesisHigh.negate();
      }
      this.analysis = new WaveletFilterBank.Filter[] {analysisLow, analysisHigh};
      this.synthesis = new WaveletFilterBank.Filter[] {synthesisLow, synthesisHigh};
      // in a stationary transform both analysis filters end at the last index of the longer one
      int last = Math.max(analysisLow.length(), analysisHigh.length()) - 1;
      this.shift = !kind.isStationary() ? new int[2]
          : commonWindow ? new int[] {-offset, -offset}
              : new int[] {last - analysisLow.end(), last - analysisHigh.end()};
    }

    /** Whether the coefficients of a level also cover the boundary. */
    private boolean isPadded() {
      return !kind.isStationary() && kind != Kind.LWT;
    }

    /**
     * The first shift of a padded level: the first one at which the analysis or the synthesis
     * filter reaches the data.
     */
    private int firstShift(int high) {
      return -Math.floorDiv(Math.max(analysis[high].end(), synthesis[high].end()), 2);
    }

    /** The position of the first coefficient of a padded level for the index 0 of its filter. */
    private int position(int high) {
      return commonWindow ? offset : 2 * firstShift(high);
    }

    /** The number of shifts of a padded level. */
    private int paddedLength(int n, int high) {
      if (commonWindow) {
        // as many shifts for both channels; some lengths need one more to be rebuilt
        int length = (n + Math.max(analysis[0].length(), synthesis[0].length()) - 1) / 2;
        for (WaveletFilterBank.Filter f : synthesis) {
          length = Math.max(length, Math.floorDiv(n - 1 - offset - f.start, 2) + 1);
        }
        return length;
      }
      WaveletFilterBank.Filter f = analysis[high];
      int last = Math.max(-Math.floorDiv(f.end(), 2) + (n + f.length() - 1) / 2 - 1,
          Math.floorDiv(n - 1 - synthesis[high].start, 2));
      return last - firstShift(high) + 1;
    }

    /** The number of coefficients of a child of a vector of length <code>n</code>. */
    int childLength(int n, int high) {
      if (kind.isStationary()) {
        return n;
      }
      return isPadded() ? paddedLength(n, high) : n / 2;
    }

    LinearMap analysisMap(int n, int high, int level) {
      WaveletFilterBank.Filter f = analysis[high];
      int length = childLength(n, high);
      LinearMap map = new LinearMap(length, length * f.length(), f, !kind.isStationary());
      for (int t = 0; t < length; t++) {
        for (int tap = 0; tap < f.length(); tap++) {
          long i = f.start + tap;
          if (kind.isStationary()) {
            i += shift[high];
            map.add(t, (int) Math.floorMod(t - (1L << level) * i, (long) n), tap);
          } else if (isPadded()) {
            map.add(t, padding.index(position(high) + 2L * t + i, n), tap);
          } else {
            // the lifting transform is periodic, its data has an even length
            map.add(t, (int) Math.floorMod(2L * t + i, (long) n), tap);
          }
        }
      }
      return map;
    }

    /** The map from the <code>m</code> coefficients of a child to its parent of length n. */
    LinearMap synthesisMap(int m, int n, int high, int level) {
      WaveletFilterBank.Filter f = synthesis[high];
      LinearMap map = new LinearMap(n, m * f.length(), f, !kind.isStationary());
      for (int t = 0; t < m; t++) {
        for (int tap = 0; tap < f.length(); tap++) {
          long i = f.start + tap;
          if (kind.isStationary()) {
            // here t runs over the elements of the parent
            i += shift[high];
            map.add(t, (int) Math.floorMod(t + (1L << level) * i, (long) n), tap);
          } else if (isPadded()) {
            long j = position(high) + 2L * t + i;
            if (j >= 0 && j < n) {
              map.add((int) j, t, tap);
            }
          } else {
            map.add((int) Math.floorMod(2L * t + i, (long) n), t, tap);
          }
        }
      }
      return map;
    }

    /** The children of a node at depth <code>level</code>, indexed by their digit. */
    Tensor[] children(Tensor node, int level) {
      if (node.dims.length == 1) {
        return new Tensor[] {analyse(node, 0, 0, level), analyse(node, 0, 1, level)};
      }
      Tensor[] result = new Tensor[4];
      for (int column = 0; column < 2; column++) {
        Tensor half = analyse(node, 1, column, level);
        for (int row = 0; row < 2; row++) {
          result[2 * row + column] = analyse(half, 0, row, level);
        }
      }
      return result;
    }

    private Tensor analyse(Tensor x, int axis, int high, int level) {
      return analysisMap(x.dims[axis], high, level).apply(x, axis, padding.constant, engine);
    }

    private Tensor synthesise(Tensor x, int axis, int n, int high, int level) {
      return synthesisMap(x.dims[axis], n, high, level).apply(x, axis, null, engine);
    }

    /** The parent with the dimensions <code>dims</code> of the children, missing ones are zero. */
    @AllowNIL
    Tensor parent(Tensor[] children, int[] dims, int level) {
      Tensor result = null;
      if (dims.length == 1) {
        for (int high = 0; high < 2; high++) {
          if (children[high] != null) {
            result = add(result, synthesise(children[high], 0, dims[0], high, level));
          }
        }
        return result;
      }
      for (int column = 0; column < 2; column++) {
        Tensor half = null;
        for (int row = 0; row < 2; row++) {
          Tensor child = children[2 * row + column];
          if (child != null) {
            half = add(half, synthesise(child, 0, dims[0], row, level));
          }
        }
        if (half != null) {
          result = add(result, synthesise(half, 1, dims[1], column, level));
        }
      }
      return result;
    }

    private Tensor add(Tensor sum, Tensor term) {
      return sum == null ? term : sum.plus(term, engine);
    }
  }

  /** The content of a <code>DiscreteWaveletData</code> object. */
  private static final class Data {
    Map<List<Integer>, IExpr> rules = new LinkedHashMap<>();
    IExpr wave;
    Kind kind;
    Padding padding = Padding.PERIODIC;
    /** a basis which differs from the default one, or <code>null</code> */
    List<List<Integer>> basis;
    IExpr thresholdValues;
    int[] dims;
    /** the dimensions of the extended data of a lifting transform, computed when needed */
    private int[] extended;

    Data copy() {
      Data result = new Data();
      result.rules = new LinkedHashMap<>(rules);
      result.wave = wave;
      result.kind = kind;
      result.padding = padding;
      result.basis = basis;
      result.thresholdValues = thresholdValues;
      result.dims = dims;
      return result;
    }

    int refinement() {
      return rules.keySet().stream().mapToInt(List::size).max().orElse(0);
    }

    int rank() {
      return dims.length;
    }

    /** The wavelet indices of a complete and not redundant set of coefficients. */
    List<List<Integer>> basis() {
      if (basis != null) {
        return basis;
      }
      List<List<Integer>> result = basisIndex(kind, refinement(), rank());
      result.removeIf(wind -> !rules.containsKey(wind));
      return result;
    }

    IExpr toExpr() {
      IASTAppendable list = F.ListAlloc(rules.size());
      rules.forEach((wind, value) -> list.append(F.Rule(windExpr(wind), value)));
      IASTAppendable transform = F.ListAlloc(4);
      transform.append(F.stringx(kind.name));
      if (!padding.isPeriodic()) {
        transform.append(F.Rule(F.stringx("Padding"), padding.toExpr()));
      }
      if (basis != null) {
        transform.append(F.Rule(F.stringx("BasisIndex"), windList(basis)));
      }
      if (thresholdValues != null) {
        transform.append(F.Rule(F.stringx("ThresholdValues"), thresholdValues));
      }
      return F.function(S.DiscreteWaveletData, list, wave,
          transform.argSize() == 1 ? transform.arg1() : transform, dimsExpr(dims));
    }

    /**
     * @return <code>null</code> if <code>expr</code> is no valid <code>DiscreteWaveletData</code>
     */
    static Data of(IExpr expr) {
      if (!expr.isAST(S.DiscreteWaveletData, 5)) {
        return null;
      }
      IAST ast = (IAST) expr;
      Data data = new Data();
      data.wave = ast.arg2();
      if (!ast.arg1().isList() || !ast.arg4().isList()) {
        return null;
      }
      for (IExpr rule : (IAST) ast.arg1()) {
        List<Integer> wind = rule.isRuleAST() ? wind(rule.first()) : null;
        if (wind == null || wind.isEmpty()) {
          return null;
        }
        data.rules.put(wind, rule.second());
      }
      IAST dimensions = (IAST) ast.arg4();
      if (dimensions.argSize() < 1 || dimensions.argSize() > 2) {
        return null;
      }
      data.dims = new int[dimensions.argSize()];
      for (int i = 0; i < data.dims.length; i++) {
        data.dims[i] = dimensions.get(i + 1).toIntDefault();
        if (data.dims[i] < 1 || data.dims[i] > MAX_COEFFICIENTS) {
          return null;
        }
      }
      if ((long) data.dims[0] * (data.dims.length == 2 ? data.dims[1] : 1) > MAX_COEFFICIENTS
          || data.rules.isEmpty() || data.refinement() > 30) {
        return null;
      }
      return data.readTransform(ast.arg3()) ? data : null;
    }

    private boolean readTransform(IExpr transform) {
      IExpr name = transform.isList() && transform.argSize() > 0 ? transform.first() : transform;
      kind = name.isString() ? Kind.of(name.toString()) : null;
      if (kind == null) {
        return false;
      }
      if (transform.isList()) {
        IAST list = (IAST) transform;
        for (int i = 2; i < list.size(); i++) {
          IExpr rule = list.get(i);
          if (!rule.isRuleAST() || !rule.first().isString()) {
            return false;
          }
          switch (rule.first().toString()) {
            case "Padding":
              padding = Padding.of(rule.second());
              if (padding == null) {
                return false;
              }
              break;
            case "BasisIndex":
              basis = winds(rule.second());
              if (basis == null) {
                return false;
              }
              break;
            case "ThresholdValues":
              thresholdValues = rule.second();
              break;
            default:
              return false;
          }
        }
      }
      return true;
    }

    /**
     * Twice the dimensions of the coefficients of the first level, which a partial inverse keeps;
     * without these the next multiple of <code>2^refinement</code>.
     */
    private int[] extendedDims() {
      if (extended == null) {
        IExpr first = rules.get(List.of(0));
        int[][] size = new int[1][];
        if (first != null && entries(first, size) != null && size[0].length == dims.length) {
          extended = size[0].clone();
          for (int axis = 0; axis < dims.length; axis++) {
            extended[axis] *= 2;
            if (extended[axis] < dims[axis]) {
              extended = null;
              break;
            }
          }
        }
        if (extended == null) {
          long block = 1L << refinement();
          extended = new int[dims.length];
          for (int axis = 0; axis < dims.length; axis++) {
            extended[axis] = (int) ((dims[axis] + block - 1) / block * block);
          }
        }
      }
      return extended;
    }

    /** The dimensions of the coefficients of the node <code>wind</code>. */
    int[] nodeDims(Scheme scheme, List<Integer> wind) {
      int[] result = dims.clone();
      if (kind.isStationary()) {
        return result;
      }
      if (kind == Kind.LWT) {
        int[] size = extendedDims();
        for (int axis = 0; axis < result.length; axis++) {
          result[axis] = size[axis] >> wind.size();
        }
        return result;
      }
      for (int digit : wind) {
        for (int axis = 0; axis < result.length; axis++) {
          int high = result.length == 1 ? digit & 1 : axis == 0 ? digit >> 1 & 1 : digit & 1;
          result[axis] = scheme.childLength(result[axis], high);
        }
      }
      return result;
    }

    /**
     * The coefficients of the node <code>wind</code>, from the given ones or else from its children.
     *
     * @return <code>null</code> if there is nothing below the node
     * @throws IllegalArgumentException if coefficients have the wrong dimensions
     */
    @AllowNIL
    Tensor reconstruct(Scheme scheme, List<Integer> wind, Map<List<Integer>, Tensor> given,
        Set<List<Integer>> inner) {
      Tensor known = given.get(wind);
      if (known != null) {
        if (!Arrays.equals(known.dims, nodeDims(scheme, wind))) {
          throw new IllegalArgumentException("coefficient dimensions");
        }
        return known;
      }
      if (!inner.contains(wind)) {
        return null;
      }
      Tensor[] children = new Tensor[1 << rank()];
      for (int digit = 0; digit < children.length; digit++) {
        List<Integer> child = new ArrayList<>(wind);
        child.add(digit);
        children[digit] = reconstruct(scheme, child, given, inner);
      }
      return scheme.parent(children, nodeDims(scheme, wind), wind.size());
    }
  }

  /** All nodes above the given ones. */
  private static Set<List<Integer>> inner(Set<List<Integer>> winds) {
    Set<List<Integer>> result = new LinkedHashSet<>();
    for (List<Integer> wind : winds) {
      for (int length = 0; length < wind.size(); length++) {
        result.add(new ArrayList<>(wind.subList(0, length)));
      }
    }
    return result;
  }

  private static List<List<Integer>> basisIndex(Kind kind, int refinement, int rank) {
    int digits = 1 << rank;
    List<List<Integer>> result = new ArrayList<>();
    if (kind.isPacket()) {
      result.add(new ArrayList<>());
      for (int level = 0; level < refinement
          && result.size() <= MAX_COEFFICIENTS / digits; level++) {
        List<List<Integer>> next = new ArrayList<>(result.size() * digits);
        for (List<Integer> prefix : result) {
          for (int digit = 0; digit < digits; digit++) {
            next.add(append(prefix, digit));
          }
        }
        result = next;
      }
      return result;
    }
    List<Integer> prefix = new ArrayList<>();
    for (int level = 1; level <= refinement; level++) {
      for (int digit = 1; digit < digits; digit++) {
        result.add(append(prefix, digit));
      }
      if (level == refinement) {
        result.add(append(prefix, 0));
      }
      prefix = append(prefix, 0);
    }
    return result;
  }

  private static List<Integer> append(List<Integer> wind, int digit) {
    List<Integer> result = new ArrayList<>(wind);
    result.add(digit);
    return result;
  }

  private static IAST windExpr(List<Integer> wind) {
    return F.mapRange(0, wind.size(), i -> F.ZZ(wind.get(i).intValue()));
  }

  private static IAST windList(List<List<Integer>> winds) {
    return F.mapRange(0, winds.size(), i -> windExpr(winds.get(i)));
  }

  private static IAST dimsExpr(int[] dims) {
    return F.mapRange(0, dims.length, i -> F.ZZ(dims[i]));
  }

  /** The digits of a wavelet index, or <code>null</code>. */
  private static List<Integer> wind(IExpr expr) {
    if (!expr.isList()) {
      return null;
    }
    List<Integer> result = new ArrayList<>(expr.argSize());
    for (IExpr digit : (IAST) expr) {
      int value = digit.isInteger() ? digit.toIntDefault() : -1;
      if (value < 0 || value > 3) {
        return null;
      }
      result.add(value);
    }
    return result;
  }

  private static List<List<Integer>> winds(IExpr expr) {
    if (!expr.isList()) {
      return null;
    }
    List<List<Integer>> result = new ArrayList<>(expr.argSize());
    for (IExpr each : (IAST) expr) {
      List<Integer> wind = wind(each);
      if (wind == null) {
        return null;
      }
      result.add(wind);
    }
    return result;
  }

  /**
   * The wavelet indices of a specification: <code>All</code>, <code>Automatic</code> (the basis),
   * one index, a list of indices or a pattern.
   *
   * @return <code>null</code> if the specification matches nothing
   */
  private static List<List<Integer>> select(Data data, IExpr spec, EvalEngine engine) {
    if (spec == S.All) {
      return new ArrayList<>(data.rules.keySet());
    }
    if (spec == S.Automatic) {
      return data.basis();
    }
    List<Integer> single = wind(spec);
    if (single != null) {
      List<List<Integer>> result = new ArrayList<>(1);
      if (!single.isEmpty()) {
        result.add(single);
      }
      return result;
    }
    List<List<Integer>> several = winds(spec);
    if (several != null) {
      return several;
    }
    IPatternMatcher matcher = engine.evalPatternMatcher(spec);
    List<List<Integer>> matched = new ArrayList<>();
    for (List<Integer> wind : data.rules.keySet()) {
      if (matcher.test(windExpr(wind), engine)) {
        matched.add(wind);
      }
    }
    return matched.isEmpty() ? null : matched;
  }

  /**
   * The entries of a rectangular array of rank 1 or 2.
   *
   * @return <code>null</code> if <code>expr</code> is no such array
   */
  private static IExpr[] entries(IExpr expr, int[][] dims) {
    if (!expr.isList() || expr.argSize() == 0) {
      return null;
    }
    IAST list = (IAST) expr;
    if (list.arg1().isList()) {
      int rows = list.argSize();
      int columns = list.arg1().argSize();
      if (columns == 0 || (long) rows * columns > MAX_COEFFICIENTS) {
        return null;
      }
      IExpr[] result = new IExpr[rows * columns];
      for (int r = 0; r < rows; r++) {
        IExpr row = list.get(r + 1);
        if (!row.isList() || row.argSize() != columns) {
          return null;
        }
        for (int c = 0; c < columns; c++) {
          IExpr value = row.getAt(c + 1);
          if (value.isList()) {
            return null;
          }
          result[r * columns + c] = value;
        }
      }
      dims[0] = new int[] {rows, columns};
      return result;
    }
    if (list.argSize() > MAX_COEFFICIENTS) {
      return null;
    }
    IExpr[] result = new IExpr[list.argSize()];
    for (int i = 0; i < result.length; i++) {
      result[i] = list.get(i + 1);
      if (result[i].isList()) {
        return null;
      }
    }
    dims[0] = new int[] {result.length};
    return result;
  }

  /** The machine number of a real numeric value, or <code>NaN</code>. */
  private static double machineValue(IExpr value, EvalEngine engine) {
    if (value.isReal()) {
      return value.evalf();
    }
    if (value.isNumericFunction()) {
      IExpr numeric = engine.evalN(value);
      if (numeric.isReal()) {
        return numeric.evalf();
      }
    }
    return Double.NaN;
  }

  /** The tensor of machine numbers, or <code>null</code> if an entry has no real value. */
  private static Tensor numericTensor(IExpr[] entries, int[] dims, EvalEngine engine) {
    Tensor result = new Tensor(dims, false);
    for (int i = 0; i < entries.length; i++) {
      result.number[i] = machineValue(entries[i], engine);
      if (!Double.isFinite(result.number[i])) {
        return null;
      }
    }
    return result;
  }

  private static Tensor exactTensor(IExpr[] entries, int[] dims) {
    Tensor result = new Tensor(dims, true);
    System.arraycopy(entries, 0, result.exact, 0, entries.length);
    return result;
  }

  /** Whether the expression contains an approximate number. */
  private static boolean hasInexactNumber(IExpr expr) {
    return expr.has(IExpr::isInexactNumber, false);
  }

  /**
   * The tensors of the coefficients of some nodes. They are expressions if all coefficients are
   * exact and the filters have a closed form, or if a coefficient is symbolic; otherwise they are
   * machine numbers.
   *
   * @return <code>null</code> if a node has no array of numbers as its coefficients
   */
  private static Map<List<Integer>, Tensor> tensors(Data data, List<List<Integer>> winds,
      boolean exactFilters, EvalEngine engine) {
    Map<List<Integer>, IExpr[]> values = new LinkedHashMap<>();
    Map<List<Integer>, int[]> sizes = new LinkedHashMap<>();
    boolean exact = exactFilters;
    for (List<Integer> wind : winds) {
      IExpr coefficients = data.rules.get(wind);
      if (coefficients == null) {
        continue;
      }
      int[][] dims = new int[1][];
      IExpr[] entries = entries(coefficients, dims);
      if (entries == null || dims[0].length != data.rank()) {
        return null;
      }
      for (IExpr entry : entries) {
        exact = exact && !hasInexactNumber(entry);
      }
      values.put(wind, entries);
      sizes.put(wind, dims[0]);
    }
    Map<List<Integer>, Tensor> result = new LinkedHashMap<>();
    if (!exact) {
      for (Map.Entry<List<Integer>, IExpr[]> value : values.entrySet()) {
        Tensor tensor = numericTensor(value.getValue(), sizes.get(value.getKey()), engine);
        if (tensor == null) {
          break;
        }
        result.put(value.getKey(), tensor);
      }
      if (result.size() == values.size()) {
        return result;
      }
    }
    for (Map.Entry<List<Integer>, IExpr[]> value : values.entrySet()) {
      Tensor tensor = exactTensor(value.getValue(), sizes.get(value.getKey()));
      tensor.machineFilters = !exact;
      result.put(value.getKey(), tensor);
    }
    return result;
  }

  private static boolean hasExactFilters(WaveletFilterBank bank) {
    return bank.analysis.exact != null && bank.synthesis.exact != null;
  }

  /** The wavelet itself for <code>LiftingFilterData(wave)</code>. */
  private static IExpr unwrap(IExpr wave) {
    return wave.isAST(S.LiftingFilterData, 2) ? wave.first() : wave;
  }

  /** <code>floor(log2(n) + 1/2)</code>, at least <code>1</code>. */
  private static int defaultDepth(int n) {
    return Math.max(1, (int) Math.floor(Math.log(n) / Math.log(2.0) + 0.5));
  }

  private static int defaultRefinement(Kind kind, int[] dims) {
    if (kind == Kind.LWT) {
      int result = 4;
      for (int n : dims) {
        result = Math.min(result, Math.max(1, Integer.numberOfTrailingZeros(n + (n & 1))));
      }
      return result;
    }
    int result = defaultDepth(Arrays.stream(dims).min().getAsInt());
    return kind.isPacket() ? Math.min(result, 4) : result;
  }

  /** Whether the transform tree has a reasonable size. */
  private static boolean isFeasible(Kind kind, int[] dims, int refinement, int filterLength,
      boolean exact) {
    if (refinement > 30) {
      return false;
    }
    double[] length = new double[dims.length];
    double block = Math.pow(2.0, refinement);
    for (int i = 0; i < dims.length; i++) {
      length[i] = kind == Kind.LWT ? Math.ceil(dims[i] / block) * block : dims[i];
    }
    int digits = 1 << dims.length;
    double total = 0.0;
    double size = 0.0;
    double nodes = digits;
    for (int level = 1; level <= refinement; level++) {
      double node = 1.0;
      for (int i = 0; i < length.length; i++) {
        if (!kind.isStationary()) {
          length[i] = Math.ceil((length[i] + filterLength) / 2.0);
        }
        node *= length[i];
      }
      total += nodes * node;
      // an exact coefficient is a nested sum of the coefficients of the levels above
      size += nodes * node * Math.min(Math.pow(filterLength, level), Tensor.size(dims) + 1.0);
      if (kind.isPacket()) {
        nodes *= digits;
      }
    }
    return total <= MAX_COEFFICIENTS * 4.0 && (!exact || size <= MAX_EXACT_SIZE);
  }

  /** The five forward transforms. */
  private abstract static class AbstractTransform extends AbstractFunctionEvaluator {

    abstract Kind kind();

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      Kind kind = kind();
      List<IExpr> arguments = new ArrayList<>(3);
      Padding padding = Padding.PERIODIC;
      boolean exactRequested = false;
      for (int i = 1; i < ast.size(); i++) {
        IExpr argument = ast.get(i);
        if (i == 1 || !argument.isRuleAST()) {
          arguments.add(argument);
        } else if (argument.first() == S.Padding && !kind.isStationary()) {
          padding = Padding.of(argument.second());
          if (padding == null) {
            return Errors.printMessage(kind.symbol, "invpad", F.list(argument.second()), engine);
          }
        } else if (argument.first() == S.WorkingPrecision) {
          exactRequested = argument.second().isInfinity();
        } else if (argument.first() != S.Method) {
          return F.NIL;
        }
      }
      if (arguments.size() > 3) {
        return F.NIL;
      }
      int[][] dimensions = new int[1][];
      IExpr[] entries = entries(arguments.get(0), dimensions);
      int[] dims = dimensions[0];
      if (entries == null || Arrays.stream(dims).min().getAsInt() < 2) {
        return Errors.printMessage(kind.symbol, "wlist", F.list(arguments.get(0)), engine);
      }
      IExpr wave = arguments.size() > 1 && arguments.get(1) != S.Automatic
          ? unwrap(arguments.get(1))
          : F.headAST0(S.HaarWavelet);
      WaveletFilterBank bank = WaveletFilterBank.of(wave);
      if (bank == null) {
        return Errors.printMessage(kind.symbol, "invw", F.list(wave), engine);
      }
      int filterLength = Math.max(bank.analysis.length(), bank.synthesis.length());
      int shortest = Arrays.stream(dims).min().getAsInt();
      // the discrete packet and the lifting transforms also take shorter data
      if (shortest < filterLength
          && (kind == Kind.DWT || kind == Kind.SWT || kind == Kind.SWPT)) {
        return Errors.printMessage(kind.symbol, "datl", F.list(wave), engine);
      }
      int maximum = defaultDepth(shortest);
      IExpr level = arguments.size() > 2 ? arguments.get(2) : S.Automatic;
      int refinement = level == S.Automatic ? defaultRefinement(kind, dims)
          : level == S.Full ? maximum : level.isInteger() ? level.toIntDefault() : -1;
      if (refinement < 1) {
        return Errors.printMessage(kind.symbol, "refine", F.list(level), engine);
      }
      if (refinement > maximum) {
        return Errors.printMessage(kind.symbol, "maxl", F.list(level, F.ZZ(maximum)), engine);
      }

      Tensor data = null;
      boolean exactData = exactRequested
          && Arrays.stream(entries).noneMatch(WaveletTransforms::hasInexactNumber);
      if (!exactData) {
        data = numericTensor(entries, dims, engine);
      } else if (!hasExactFilters(bank)) {
        return Errors.printMessage(kind.symbol, "exwave", F.list(wave), engine);
      }
      if (data == null) {
        // exact or symbolic entries
        data = exactTensor(entries, dims);
        data.machineFilters = !exactData;
      }
      if (!isFeasible(kind, dims, refinement, filterLength, data.isExact())) {
        return Errors.printMessage(kind.symbol, "invr", F.list(level), engine);
      }

      Data result = new Data();
      result.wave = wave;
      result.kind = kind;
      result.padding = padding;
      result.dims = dims;
      forward(result, data, new Scheme(bank, kind, padding, engine), refinement);
      return result.toExpr();
    }

    private static void forward(Data result, Tensor data, Scheme scheme, int refinement) {
      Kind kind = result.kind;
      if (kind == Kind.LWT) {
        // extend to a multiple of 2^refinement
        long block = 1L << refinement;
        for (int axis = 0; axis < data.dims.length; axis++) {
          int n = data.dims[axis];
          int target = (int) ((n + block - 1) / block * block);
          LinearMap map = new LinearMap(target, target, new WaveletFilterBank.Filter(0,
              new double[] {1.0}, new IExpr[] {F.C1}), false);
          for (int i = 0; i < target; i++) {
            map.add(i, result.padding.index(i, n), 0);
          }
          data = map.apply(data, axis, result.padding.constant, scheme.engine);
        }
      }
      Map<List<Integer>, Tensor> frontier = new LinkedHashMap<>();
      frontier.put(new ArrayList<>(), data);
      for (int level = 0; level < refinement; level++) {
        Map<List<Integer>, Tensor> next = new LinkedHashMap<>();
        for (Map.Entry<List<Integer>, Tensor> node : frontier.entrySet()) {
          if (kind.isPacket() || node.getKey().stream().allMatch(digit -> digit == 0)) {
            Tensor[] children = scheme.children(node.getValue(), level);
            for (int digit = 0; digit < children.length; digit++) {
              List<Integer> wind = append(node.getKey(), digit);
              next.put(wind, children[digit]);
              result.rules.put(wind, children[digit].toExpr());
            }
          }
        }
        frontier = next;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** <code>DiscreteWaveletTransform(data, wave, r)</code> */
  public static final class DiscreteWaveletTransform extends AbstractTransform {
    @Override
    Kind kind() {
      return Kind.DWT;
    }
  }

  /** <code>StationaryWaveletTransform(data, wave, r)</code>, without down sampling. */
  public static final class StationaryWaveletTransform extends AbstractTransform {
    @Override
    Kind kind() {
      return Kind.SWT;
    }
  }

  /** <code>DiscreteWaveletPacketTransform(data, wave, r)</code>, the full tree. */
  public static final class DiscreteWaveletPacketTransform extends AbstractTransform {
    @Override
    Kind kind() {
      return Kind.DWPT;
    }
  }

  /** <code>StationaryWaveletPacketTransform(data, wave, r)</code> */
  public static final class StationaryWaveletPacketTransform extends AbstractTransform {
    @Override
    Kind kind() {
      return Kind.SWPT;
    }
  }

  /** <code>LiftingWaveletTransform(data, wave, r)</code> */
  public static final class LiftingWaveletTransform extends AbstractTransform {
    @Override
    Kind kind() {
      return Kind.LWT;
    }
  }

  /**
   * The data rebuilt from some coefficients, the others being zero.
   *
   * @return {@link F#NIL} if the coefficients do not fit together
   */
  @AllowNIL
  private static IExpr inverse(Data data, WaveletFilterBank bank, List<List<Integer>> winds,
      EvalEngine engine) {
    Map<List<Integer>, Tensor> given = tensors(data, winds, hasExactFilters(bank), engine);
    if (given == null) {
      return F.NIL;
    }
    Scheme scheme = new Scheme(bank, data.kind, data.padding, engine);
    Tensor result;
    try {
      result = data.reconstruct(scheme, new ArrayList<>(), given, inner(given.keySet()));
    } catch (IllegalArgumentException iae) {
      return F.NIL;
    }
    if (result == null) {
      boolean exact = given.values().stream().anyMatch(Tensor::isExact);
      return new Tensor(data.dims, exact).toExpr();
    }
    return result.crop(data.dims).toExpr();
  }

  /**
   * <code>InverseWaveletTransform(dwd)</code>,
   * <code>InverseWaveletTransform(dwd, wave, wind)</code>. An integer <code>r</code> below the
   * refinement of <code>dwd</code> undoes only the deepest <code>r</code> levels.
   */
  public static final class InverseWaveletTransform extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      ISymbol head = S.InverseWaveletTransform;
      Data data = Data.of(ast.arg1());
      if (data == null) {
        return Errors.printMessage(head, "invdwd", F.list(ast.arg1()), engine);
      }
      IExpr wave = ast.argSize() > 1 && ast.arg2() != S.Automatic ? unwrap(ast.arg2()) : data.wave;
      WaveletFilterBank bank = WaveletFilterBank.of(wave);
      if (bank == null) {
        return Errors.printMessage(head, "invw", F.list(wave), engine);
      }
      IExpr spec = ast.argSize() > 2 ? ast.arg3() : S.Automatic;
      List<List<Integer>> winds;
      if (spec.isInteger()) {
        int levels = spec.toIntDefault();
        int refinement = data.refinement();
        if (levels >= 1 && levels < refinement) {
          return partial(data, bank, refinement - levels, engine);
        }
        winds = levels == refinement ? data.basis() : null;
      } else {
        winds = select(data, spec, engine);
      }
      if (winds == null) {
        return Errors.printMessage(head, "invwind", F.list(spec), engine);
      }
      IExpr result = inverse(data, bank, winds, engine);
      return result.isPresent() ? result
          : Errors.printMessage(head, "invdwd", F.list(ast.arg1()), engine);
    }

    /** Undo the levels below <code>keep</code>. */
    @AllowNIL
    private static IExpr partial(Data data, WaveletFilterBank bank, int keep, EvalEngine engine) {
      List<List<Integer>> deeper = new ArrayList<>(data.basis());
      deeper.removeIf(wind -> wind.size() <= keep);
      Map<List<Integer>, Tensor> given = tensors(data, deeper, hasExactFilters(bank), engine);
      if (given == null) {
        return F.NIL;
      }
      Scheme scheme = new Scheme(bank, data.kind, data.padding, engine);
      Set<List<Integer>> inner = inner(given.keySet());
      Data result = data.copy();
      result.basis = null;
      result.rules.keySet().removeIf(wind -> wind.size() > keep);
      try {
        for (List<Integer> wind : inner) {
          if (wind.size() == keep) {
            result.rules.put(wind,
                data.reconstruct(scheme, wind, given, inner).toExpr());
          }
        }
      } catch (IllegalArgumentException iae) {
        return F.NIL;
      }
      List<Map.Entry<List<Integer>, IExpr>> sorted = new ArrayList<>(result.rules.entrySet());
      sorted.sort(Comparator.<Map.Entry<List<Integer>, IExpr>>comparingInt(e -> e.getKey().size())
          .thenComparing(e -> e.getKey().toString()));
      Map<List<Integer>, IExpr> rules = new LinkedHashMap<>();
      sorted.forEach(e -> rules.put(e.getKey(), e.getValue()));
      result.rules = rules;
      return result.toExpr();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>DiscreteWaveletData(...)(wind)</code>, <code>(wind, form)</code> with the forms
   * <code>"Rules"</code>, <code>"Values"</code> and <code>"Inverse"</code>, and the properties
   * <code>DiscreteWaveletData(...)("property")</code>.
   */
  public static final class DiscreteWaveletData extends AbstractEvaluator {

    private static final String[] PROPERTIES = {"BasisIndex", "DataDimensions", "Dimensions",
        "EnergyFraction", "Padding", "Properties", "Refinement", "ThresholdValues", "Transform",
        "Wavelet", "WaveletIndex"};

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.head().isAST(S.DiscreteWaveletData, 5) || ast.argSize() < 1 || ast.argSize() > 2) {
        return F.NIL;
      }
      Data data = Data.of(ast.head());
      if (data == null) {
        return F.NIL;
      }
      IExpr spec = ast.arg1();
      if (spec.isString()) {
        return property(data, spec, engine);
      }
      String form = ast.isAST2() && ast.arg2().isString() ? ast.arg2().toString() : "Rules";
      List<List<Integer>> winds = select(data, spec, engine);
      if (winds == null) {
        return Errors.printMessage(S.DiscreteWaveletData, "invwind", F.list(spec), engine);
      }
      IASTAppendable result = F.ListAlloc(winds.size());
      for (List<Integer> wind : winds) {
        IExpr value = data.rules.get(wind);
        if (value == null) {
          continue;
        }
        if (form.equals("Inverse")) {
          WaveletFilterBank bank = WaveletFilterBank.of(data.wave);
          if (bank == null) {
            return F.NIL;
          }
          value = inverse(data, bank, List.of(wind), engine);
          if (value.isNIL()) {
            return F.NIL;
          }
        }
        result.append(form.equals("Values") ? value : F.Rule(windExpr(wind), value));
      }
      return result;
    }

    private static IExpr property(Data data, IExpr property, EvalEngine engine) {
      switch (property.toString()) {
        case "Properties":
          return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
        case "BasisIndex":
          return windList(data.basis());
        case "WaveletIndex":
          return windList(new ArrayList<>(data.rules.keySet()));
        case "Refinement":
          return F.ZZ(data.refinement());
        case "Wavelet":
          return data.wave;
        case "Transform":
          return F.stringx(data.kind.name);
        case "Padding":
          return data.padding.toExpr();
        case "DataDimensions":
          return dimsExpr(data.dims);
        case "ThresholdValues":
          return data.thresholdValues == null ? F.CEmptyList : data.thresholdValues;
        case "Dimensions": {
          IASTAppendable result = F.ListAlloc(data.rules.size());
          data.rules.forEach((wind, value) -> result.append(F.Rule(windExpr(wind),
              engine.evaluate(F.Dimensions(value)))));
          return result;
        }
        case "EnergyFraction":
          return energyFraction(data, engine);
        default:
          return F.Missing(S.NotAvailable, property);
      }
    }

    /** The parts of the squared norm of the coefficients of the basis. */
    @AllowNIL
    private static IExpr energyFraction(Data data, EvalEngine engine) {
      Map<List<Integer>, Tensor> tensors = tensors(data, data.basis(), false, engine);
      if (tensors == null || tensors.values().stream().anyMatch(Tensor::isExact)) {
        return F.NIL;
      }
      Map<List<Integer>, Double> energy = new LinkedHashMap<>();
      tensors.forEach((wind, tensor) -> energy.put(wind,
          Arrays.stream(tensor.number).map(x -> x * x).sum()));
      double total = energy.values().stream().mapToDouble(Double::doubleValue).sum();
      if (!(total > 0.0)) {
        return F.CEmptyList;
      }
      IASTAppendable result = F.ListAlloc(energy.size());
      energy.forEach(
          (wind, value) -> result.append(F.Rule(windExpr(wind), F.num(value / total))));
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** <code>LiftingFilterData(wave)("PrimalLowpass")</code> */
  public static final class LiftingFilterData extends AbstractEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.head().isAST(S.LiftingFilterData, 2) || !ast.isAST1() || !ast.arg1().isString()
          || ast.arg1().isString("LiftingFilter")) {
        return F.NIL;
      }
      return F.binaryAST2(S.WaveletFilterCoefficients, ast.head().first(), ast.arg1());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static double median(double[] values) {
    double[] sorted = values.clone();
    Arrays.sort(sorted);
    int n = sorted.length;
    if (n == 0) {
      return 0.0;
    }
    return (n & 1) != 0 ? sorted[n / 2] : 0.5 * (sorted[n / 2 - 1] + sorted[n / 2]);
  }

  /** The noise level: the median deviation divided by the 3/4 quantile of the normal one. */
  private static double noiseLevel(double[] values) {
    double median = median(values);
    double[] deviation = new double[values.length];
    for (int i = 0; i < values.length; i++) {
      deviation[i] = Math.abs(values[i] - median);
    }
    return median(deviation) / 0.6744897501960817;
  }

  /** The threshold which minimizes Stein's unbiased estimate of the risk. */
  private static double sureThreshold(double[] values) {
    int n = values.length;
    if (n == 0) {
      return 0.0;
    }
    double[] squares = new double[n];
    for (int i = 0; i < n; i++) {
      squares[i] = values[i] * values[i];
    }
    Arrays.sort(squares);
    double best = Double.POSITIVE_INFINITY;
    int index = 0;
    double sum = 0.0;
    for (int i = 0; i < n; i++) {
      sum += squares[i];
      double risk = n - 2.0 * (i + 1) + sum + (n - 1 - i) * squares[i];
      if (risk < best) {
        best = risk;
        index = i;
      }
    }
    return Math.sqrt(squares[index]);
  }

  /**
   * <code>WaveletThreshold(dwd, specification, wind)</code> - change the coefficients which are
   * small compared to a threshold.
   */
  public static final class WaveletThreshold extends AbstractFunctionEvaluator {

    private static final Set<String> METHODS = Set.of("Hard", "Soft", "Firm", "PiecewiseGarrote",
        "SmoothGarrote", "Hyperbola", "LargestCoefficients");

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      ISymbol head = S.WaveletThreshold;
      Data data = Data.of(ast.arg1());
      if (data == null) {
        return Errors.printMessage(head, "invdwd", F.list(ast.arg1()), engine);
      }
      IExpr specification = ast.argSize() > 1 ? ast.arg2() : F.stringx("Universal");
      String method = null;
      IExpr delta = F.stringx("Universal");
      double[] parameters = new double[] {Double.NaN, Double.NaN};
      if (specification.isString()) {
        String name = specification.toString();
        if (name.equals("Universal") || name.equals("UniversalLevel") || name.equals("SURE")) {
          method = "Hard";
          delta = specification;
        } else if (name.equals("VisuShrink") || name.equals("VisuShrinkLevel")) {
          method = "Soft";
          delta = F.stringx(name.equals("VisuShrink") ? "Universal" : "UniversalLevel");
        } else if (name.equals("SUREShrink")) {
          method = "Soft";
          delta = F.stringx("SURE");
        } else if (METHODS.contains(name) && !name.equals("LargestCoefficients")) {
          method = name;
        }
      } else if (specification.isList() && specification.argSize() > 0
          && specification.first().isString()) {
        IAST list = (IAST) specification;
        method = METHODS.contains(list.arg1().toString()) ? list.arg1().toString() : null;
        if (list.argSize() > 1) {
          delta = list.arg2();
        }
        for (int i = 3; i < list.size() && i - 3 < parameters.length; i++) {
          parameters[i - 3] = machineValue(list.get(i), engine);
        }
      }
      if (method == null) {
        return Errors.printMessage(head, "invtspec", F.list(specification), engine);
      }

      IExpr spec = ast.argSize() > 2 ? ast.arg3() : null;
      List<List<Integer>> winds;
      if (spec == null || spec == S.Automatic) {
        winds = new ArrayList<>(data.basis());
        winds.removeIf(wind -> wind.stream().allMatch(digit -> digit == 0));
      } else {
        winds = select(data, spec, engine);
        if (winds == null) {
          return Errors.printMessage(head, "invwind", F.list(spec), engine);
        }
      }
      List<List<Integer>> finestWinds = new ArrayList<>(data.rules.keySet());
      finestWinds.removeIf(wind -> wind.size() != 1 || wind.get(0) == 0);
      Map<List<Integer>, Tensor> selected = tensors(data, winds, false, engine);
      Map<List<Integer>, Tensor> finestTensors = tensors(data, finestWinds, false, engine);
      if (selected == null || finestTensors == null
          || selected.values().stream().anyMatch(Tensor::isExact)
          || finestTensors.values().stream().anyMatch(Tensor::isExact)) {
        return Errors.printMessage(head, "invdwd", F.list(ast.arg1()), engine);
      }
      double[] finest = finestTensors.values().stream()
          .flatMapToDouble(t -> Arrays.stream(t.number)).toArray();
      double logFactor = Math.sqrt(2.0 * Math.log(Tensor.size(data.dims)));

      double largest = Double.NaN;
      if (method.equals("LargestCoefficients")) {
        int k = specification.argSize() > 1 && delta.isInteger() ? delta.toIntDefault() : -1;
        if (k < 0) {
          return Errors.printMessage(head, "invtspec", F.list(specification), engine);
        }
        double[] all = selected.values().stream().flatMapToDouble(t -> Arrays.stream(t.number))
            .map(Math::abs).sorted().toArray();
        // the threshold is the largest of the coefficients which are removed
        largest = k >= all.length ? 0.0 : all[all.length - k - 1];
      }

      Data result = data.copy();
      IASTAppendable thresholds = F.ListAlloc(selected.size());
      for (Map.Entry<List<Integer>, Tensor> node : selected.entrySet()) {
        double[] values = node.getValue().number;
        double threshold;
        if (!Double.isNaN(largest)) {
          threshold = largest;
        } else if (delta.isString("Universal") || delta == S.Automatic) {
          threshold = noiseLevel(finest) * logFactor;
        } else if (delta.isString("UniversalLevel")) {
          threshold = noiseLevel(values) * logFactor;
        } else if (delta.isString("SURE")) {
          threshold = sureThreshold(finest);
        } else {
          threshold = machineValue(delta, engine);
          if (Double.isNaN(threshold)) {
            return Errors.printMessage(head, "invtspec", F.list(specification), engine);
          }
        }
        Tensor changed = new Tensor(node.getValue().dims, false);
        for (int i = 0; i < values.length; i++) {
          changed.number[i] = threshold(method, values[i], threshold, parameters);
        }
        result.rules.put(node.getKey(), changed.toExpr());
        IExpr used = F.num(threshold);
        if (method.equals("Firm")) {
          double[] bounds = firmBounds(threshold, parameters);
          used = F.list(F.num(bounds[0]), F.num(bounds[1]));
        }
        thresholds.append(F.Rule(windExpr(node.getKey()), used));
      }
      result.thresholdValues = thresholds;
      return result.toExpr();
    }

    /**
     * The two thresholds <code>{delta-delta*p*r, delta-delta*p*r+delta*r}</code> of the firm rule
     * <code>{"Firm", delta, r, p}</code>. The width <code>r</code> and the position <code>p</code>
     * are <code>0</code> by default.
     */
    private static double[] firmBounds(double delta, double[] parameters) {
      double r = Double.isNaN(parameters[0]) ? 0.0 : parameters[0];
      double p = Double.isNaN(parameters[1]) ? 0.0 : parameters[1];
      double low = delta - delta * p * r;
      return new double[] {low, low + delta * r};
    }

    private static double threshold(String method, double x, double delta, double[] parameters) {
      double a = Math.abs(x);
      switch (method) {
        case "Hard":
          return a <= delta ? 0.0 : x;
        case "Soft":
          return a <= delta ? 0.0 : Math.signum(x) * (a - delta);
        case "Firm": {
          double[] bounds = firmBounds(delta, parameters);
          double low = bounds[0];
          double high = bounds[1];
          if (a <= low) {
            return 0.0;
          }
          return a <= high ? Math.signum(x) * high * (a - low) / (high - low) : x;
        }
        case "PiecewiseGarrote":
          return a <= delta ? 0.0 : x - delta * delta / x;
        case "SmoothGarrote": {
          double n = Double.isNaN(parameters[0]) ? 1.0 : parameters[0];
          double power = Math.pow(x * x, n);
          double denominator = power + Math.pow(delta, 2.0 * n);
          return denominator == 0.0 ? 0.0 : x * power / denominator;
        }
        case "Hyperbola":
          return a <= delta ? 0.0 : Math.signum(x) * Math.sqrt(x * x - delta * delta);
        default:
          // the coefficients above the threshold are kept
          return a > delta ? x : 0.0;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>WaveletMapIndexed(f, dwd, wind)</code> - replace coefficients <code>c</code> at the
   * wavelet index <code>w</code> by <code>f(c, w)</code>.
   */
  public static final class WaveletMapIndexed extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      ContinuousWavelets.Data continuous = ContinuousWavelets.Data.of(ast.arg2());
      if (continuous != null) {
        return mapContinuous(ast, continuous, engine);
      }
      Data data = Data.of(ast.arg2());
      if (data == null) {
        return Errors.printMessage(S.WaveletMapIndexed, "invdwd", F.list(ast.arg2()), engine);
      }
      IExpr spec = ast.argSize() > 2 ? ast.arg3() : S.All;
      List<List<Integer>> winds = select(data, spec, engine);
      if (winds == null) {
        return Errors.printMessage(S.WaveletMapIndexed, "invwind", F.list(spec), engine);
      }
      Data result = data.copy();
      for (List<Integer> wind : winds) {
        IExpr value = data.rules.get(wind);
        if (value != null) {
          IExpr mapped = engine.evaluate(F.binaryAST2(ast.arg1(), value, windExpr(wind)));
          int[][] oldDims = new int[1][];
          int[][] newDims = new int[1][];
          if (entries(value, oldDims) == null || entries(mapped, newDims) == null
              || !Arrays.equals(oldDims[0], newDims[0])) {
            return Errors.printMessage(S.WaveletMapIndexed, "sfun", F.list(ast.arg1()), engine);
          }
          result.rules.put(wind, mapped);
        }
      }
      return result.toExpr();
    }

    /** The function applied to the coefficients of continuous wavelet data. */
    @AllowNIL
    private static IExpr mapContinuous(IAST ast, ContinuousWavelets.Data data,
        EvalEngine engine) {
      IExpr spec = ast.argSize() > 2 ? ast.arg3() : S.All;
      List<List<Integer>> selected = data.select(spec, engine);
      if (selected == null) {
        return Errors.printMessage(S.WaveletMapIndexed, "invov", F.list(spec), engine);
      }
      ContinuousWavelets.Data result = data.copy();
      for (List<Integer> ov : selected) {
        IExpr value = data.rules.get(ov);
        if (value != null) {
          IExpr mapped = engine.evaluate(F.binaryAST2(ast.arg1(), value,
              F.list(F.ZZ(ov.get(0).intValue()), F.ZZ(ov.get(1).intValue()))));
          if (!mapped.isList() || mapped.argSize() != value.argSize()) {
            return Errors.printMessage(S.WaveletMapIndexed, "sfun", F.list(ast.arg1()), engine);
          }
          result.rules.put(ov, mapped);
        }
      }
      return result.toExpr();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>WaveletBestBasis(dwd, cost)</code> - the basis of a wavelet packet transform with the
   * smallest total cost.
   */
  public static final class WaveletBestBasis extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      ISymbol head = S.WaveletBestBasis;
      Data data = Data.of(ast.arg1());
      if (data == null) {
        return Errors.printMessage(head, "invdwd", F.list(ast.arg1()), engine);
      }
      if (!data.kind.isPacket()) {
        return Errors.printMessage(head, "invtrans", F.CEmptyList, engine);
      }
      IExpr specification = ast.argSize() > 1 ? ast.arg2() : F.stringx("ShannonEntropy");
      Map<List<Integer>, Double> costs = new LinkedHashMap<>();
      for (Map.Entry<List<Integer>, IExpr> node : data.rules.entrySet()) {
        engine.checkTimeLimit();
        double cost = cost(specification, node.getValue(), engine);
        if (Double.isNaN(cost)) {
          return Errors.printMessage(head, "invcspec", F.list(specification), engine);
        }
        costs.put(node.getKey(), cost);
      }
      Data result = data.copy();
      List<List<Integer>> basis = new ArrayList<>();
      for (int digit = 0; digit < 1 << data.rank(); digit++) {
        best(List.of(digit), data.refinement(), data.rank(), costs, basis);
      }
      // by depth, then by the digits
      basis.sort(Comparator.<List<Integer>>comparingInt(List::size)
          .thenComparing(Comparator.comparing(List::toString)));
      result.basis = basis;
      return result.toExpr();
    }

    /** Append the best basis below <code>wind</code> to <code>basis</code> and return its cost. */
    private static double best(List<Integer> wind, int refinement, int rank,
        Map<List<Integer>, Double> costs, List<List<Integer>> basis) {
      Double own = costs.get(wind);
      if (wind.size() < refinement) {
        List<List<Integer>> below = new ArrayList<>();
        double total = 0.0;
        for (int digit = 0; digit < 1 << rank && !Double.isNaN(total); digit++) {
          total += best(append(wind, digit), refinement, rank, costs, below);
        }
        if (!Double.isNaN(total) && (own == null || total < own)) {
          basis.addAll(below);
          return total;
        }
      }
      if (own == null) {
        return Double.NaN;
      }
      basis.add(wind);
      return own;
    }

    private static double cost(IExpr specification, IExpr coefficients, EvalEngine engine) {
      boolean named = specification.isString("ShannonEntropy")
          || specification.isString("LogEnergy")
          || (specification.isList2() && specification.first().isString());
      if (!named) {
        return machineValue(engine.evaluate(F.unaryAST1(specification, coefficients)), engine);
      }
      int[][] dims = new int[1][];
      IExpr[] entries = entries(coefficients, dims);
      Tensor tensor = entries == null ? null : numericTensor(entries, dims[0], engine);
      if (tensor == null) {
        return Double.NaN;
      }
      double[] values = tensor.number;
      if (specification.isString("ShannonEntropy")) {
        return -Arrays.stream(values).map(x -> x * x).map(s -> s > 0.0 ? s * Math.log(s) : 0.0)
            .sum();
      }
      if (specification.isString("LogEnergy")) {
        return Arrays.stream(values).map(x -> x * x).map(s -> s > 0.0 ? Math.log(s) : 0.0).sum();
      }
      double p = machineValue(specification.second(), engine);
      if (specification.first().isString("Norm") && !Double.isNaN(p)) {
        double sum = Arrays.stream(values).map(x -> Math.pow(Math.abs(x), p)).sum();
        return p < 2.0 ? sum : -sum;
      }
      if (specification.first().isString("Threshold") && !Double.isNaN(p)) {
        return Arrays.stream(values).filter(x -> Math.abs(x) > p).count();
      }
      return Double.NaN;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private WaveletTransforms() {}
}
