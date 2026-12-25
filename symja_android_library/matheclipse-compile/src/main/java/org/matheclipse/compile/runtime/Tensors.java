package org.matheclipse.compile.runtime;

import java.util.Arrays;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.DecompositionSolver;
import org.hipparchus.linear.LUDecomposition;
import org.hipparchus.linear.RealMatrix;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The functions of lists which compiled code calls.
 *
 * <p>
 * A function whose arguments don't fit - matrices of different sizes, a singular matrix - throws an
 * {@link ArithmeticException}, which the caller of the compiled code answers by evaluating the
 * uncompiled expression; an index without a part throws an {@link IndexOutOfBoundsException}.
 */
public final class Tensors {

  private Tensors() {}

  // --- conversion ---

  static IExpr nestedList(Tensor t) {
    return nestedList(t, 0, 0, t.size());
  }

  private static IExpr nestedList(Tensor t, int level, int offset, int size) {
    if (level == t.dims.length) {
      return t.toExpr(offset);
    }
    int length = t.dims[level];
    IASTAppendable list = F.ListAlloc(length);
    int itemSize = length == 0 ? 0 : size / length;
    for (int i = 0; i < length; i++) {
      list.append(nestedList(t, level + 1, offset + i * itemSize, itemSize));
    }
    return list;
  }

  /** The dimensions of a list of this rank, or <code>null</code> if it isn't one. */
  private static int[] dimensions(IExpr expr, int rank) {
    int[] dims = new int[rank];
    for (int i = 0; i < rank; i++) {
      if (!expr.isList()) {
        return null;
      }
      dims[i] = expr.argSize();
      if (dims[i] == 0) {
        // the other dimensions are not known; they are zero
        return dims;
      }
      expr = expr.first();
    }
    return expr.isList() ? null : dims;
  }

  @FunctionalInterface
  private interface ElementReader {
    void read(IExpr element, int offset);
  }

  private static int read(IExpr expr, int[] dims, int level, int offset, ElementReader reader) {
    if (level == dims.length) {
      reader.read(expr, offset);
      return offset + 1;
    }
    if (!expr.isList() || expr.argSize() != dims[level]) {
      throw new ArgumentTypeException("not a rectangular list");
    }
    IAST list = (IAST) expr;
    for (int i = 1; i < list.size(); i++) {
      offset = read(list.get(i), dims, level + 1, offset, reader);
    }
    return offset;
  }

  private static int[] readDimensions(IExpr expr, int rank) {
    int[] dims = dimensions(expr, rank);
    if (dims == null) {
      throw new ArgumentTypeException("not a list of rank " + rank);
    }
    return dims;
  }

  /** @throws ArgumentTypeException if it is not a list of real numbers of this rank */
  public static RealTensor realTensor(IExpr expr, int rank, EvalEngine engine) {
    if (rank == 1 && expr.isList()) {
      double[] vector = expr.toDoubleVector();
      if (vector != null) {
        return new RealTensor(new int[] {vector.length}, vector.clone());
      }
    }
    RealTensor result = new RealTensor(readDimensions(expr, rank));
    read(expr, result.dims, 0, 0, (x, i) -> result.data[i] = engine.evalDouble(x));
    return result;
  }

  /** @throws ArgumentTypeException if it is not a list of integers of this rank */
  public static IntegerTensor integerTensor(IExpr expr, int rank, EvalEngine engine) {
    IntegerTensor result = new IntegerTensor(readDimensions(expr, rank));
    read(expr, result.dims, 0, 0,
        (x, i) -> result.data[i] = CompiledMath.integerArgument(x, engine));
    return result;
  }

  /** @throws ArgumentTypeException if it is not a list of numbers of this rank */
  public static ComplexTensor complexTensor(IExpr expr, int rank, EvalEngine engine) {
    ComplexTensor result = new ComplexTensor(readDimensions(expr, rank));
    read(expr, result.dims, 0, 0, (x, i) -> result.data[i] = engine.evalComplex(x));
    return result;
  }

  /** The list an expression evaluated to, see {@link CompiledMath#realValue}. */
  public static RealTensor realValue(IExpr expr, int rank, EvalEngine engine) {
    try {
      return realTensor(expr, rank, engine).finite();
    } catch (ArgumentTypeException atex) {
      throw new ArithmeticException("not a list of real numbers");
    }
  }

  /** The list an expression evaluated to, see {@link CompiledMath#integerValue}. */
  public static IntegerTensor integerValue(IExpr expr, int rank, EvalEngine engine) {
    try {
      return integerTensor(expr, rank, engine);
    } catch (ArgumentTypeException atex) {
      throw new ArithmeticException("not a list of integers");
    }
  }

  /** The list an expression evaluated to, see {@link CompiledMath#complexValue}. */
  public static ComplexTensor complexValue(IExpr expr, int rank, EvalEngine engine) {
    try {
      return complexTensor(expr, rank, engine).finite();
    } catch (ArgumentTypeException atex) {
      throw new ArithmeticException("not a list of numbers");
    }
  }

  // --- elementwise functions ---

  /**
   * How many elements of the tensor with the dimensions <code>dims</code> one element of a tensor
   * with the leading dimensions <code>prefix</code> stands for.
   *
   * @throws ArithmeticException if the lists have different lengths
   */
  public static int stride(int[] dims, int[] prefix) {
    int stride = 1;
    for (int i = 0; i < dims.length; i++) {
      if (i >= prefix.length) {
        stride *= dims[i];
      } else if (dims[i] != prefix[i]) {
        throw new ArithmeticException("lists of unequal length");
      }
    }
    return stride;
  }

  /** @throws ArithmeticException if the lists have different lengths */
  public static int equalLength(int length, int thatLength) {
    if (length != thatLength) {
      throw new ArithmeticException("lists of unequal length");
    }
    return length;
  }

  /** @throws ArithmeticException if the list has fewer items */
  public static void requireLength(Tensor t, int length) {
    if (t.length() != length) {
      throw new ArithmeticException("a list of " + length + " items is needed");
    }
  }

  /** @throws ArithmeticException if the list is empty */
  public static int requireItems(int length) {
    if (length == 0) {
      throw new ArithmeticException("empty list");
    }
    return length;
  }

  /** The dimensions of a table; its outer dimensions followed by the inner ones. */
  public static int[] joinDims(int[] outer, int[] inner) {
    int[] result = Arrays.copyOf(outer, outer.length + inner.length);
    System.arraycopy(inner, 0, result, outer.length, inner.length);
    return result;
  }

  /** The first <code>level</code> dimensions. */
  public static int[] outerDims(Tensor t, int level) {
    return Arrays.copyOf(t.dims, level);
  }

  /** The dimensions of an array as <code>ConstantArray</code> and others get them. */
  public static int[] dims(long... lengths) {
    int[] result = new int[lengths.length];
    for (int i = 0; i < result.length; i++) {
      if (lengths[i] < 0) {
        throw new ArithmeticException("negative dimension");
      }
      result[i] = Math.toIntExact(lengths[i]);
    }
    return result;
  }

  /** The numbers of a large constant list, which are written as text separated by commas. */
  public static double[] parseReals(String... parts) {
    return Arrays.stream(String.join("", parts).split(",")).mapToDouble(Double::parseDouble)
        .toArray();
  }

  /** The integers of a large constant list, which are written as text separated by commas. */
  public static long[] parseIntegers(String... parts) {
    return Arrays.stream(String.join("", parts).split(",")).mapToLong(Long::parseLong).toArray();
  }

  // --- parts ---

  /** <code>t[[specs]]</code>; dimensions without a spec are taken whole. */
  public static Tensor part(Tensor t, PartSpec... specs) {
    int[] offsets = offsets(t, specs);
    int trailing = trailingSize(t, specs.length);
    Tensor result = t.create(partDims(t, specs));
    for (int i = 0; i < offsets.length; i++) {
      result.copyFrom(t, offsets[i] * trailing, i * trailing, trailing);
    }
    return result;
  }

  /** <code>t[[specs]] = value</code>, where <code>value</code> has the rank 0 or the one of the part. */
  public static void setPart(Tensor t, Tensor value, PartSpec... specs) {
    int[] offsets = offsets(t, specs);
    int trailing = trailingSize(t, specs.length);
    if (value.rank() == 0) {
      for (int offset : offsets) {
        for (int j = 0; j < trailing; j++) {
          t.copyFrom(value, 0, offset * trailing + j, 1);
        }
      }
      return;
    }
    if (!Arrays.equals(partDims(t, specs), value.dims)) {
      throw new ArithmeticException("the value and the part have different dimensions");
    }
    // the elements are read after the first ones were written
    Tensor source = value == t ? t.copyTensor() : value;
    for (int i = 0; i < offsets.length; i++) {
      t.copyFrom(source, i * trailing, offsets[i] * trailing, trailing);
    }
  }

  private static int trailingSize(Tensor t, int level) {
    int size = 1;
    for (int i = level; i < t.dims.length; i++) {
      size *= t.dims[i];
    }
    return size;
  }

  private static int[] partDims(Tensor t, PartSpec[] specs) {
    int[] dims = new int[t.dims.length];
    int rank = 0;
    for (int i = 0; i < t.dims.length; i++) {
      if (i >= specs.length) {
        dims[rank++] = t.dims[i];
      } else if (!specs[i].isIndex()) {
        dims[rank++] = specs[i].positions(t.dims[i]).length;
      }
    }
    return Arrays.copyOf(dims, rank);
  }

  /** The offsets of the parts, counted in tensors of the dimensions without a spec. */
  private static int[] offsets(Tensor t, PartSpec[] specs) {
    int[] offsets = {0};
    for (int d = 0; d < specs.length; d++) {
      int[] positions = specs[d].positions(t.dims[d]);
      int[] next = new int[offsets.length * positions.length];
      int k = 0;
      for (int offset : offsets) {
        for (int position : positions) {
          next[k++] = offset * t.dims[d] + position;
        }
      }
      offsets = next;
    }
    return offsets;
  }

  // --- structure ---

  public static IntegerTensor dimensions(Tensor t) {
    IntegerTensor result = new IntegerTensor(t.dims.length);
    for (int i = 0; i < t.dims.length; i++) {
      result.data[i] = t.dims[i];
    }
    return result;
  }

  /**
   * The list of tensors with the same dimensions.
   *
   * @throws ArithmeticException if the dimensions differ
   */
  public static Tensor stack(Tensor... items) {
    Bag result = new Bag(items[0].create(0));
    for (Tensor item : items) {
      result.add(item);
    }
    return result.toTensor(items[0].rank());
  }

  public static Tensor join(Tensor... tensors) {
    int length = 0;
    Tensor first = tensors[0];
    for (Tensor t : tensors) {
      if (!Arrays.equals(t.itemDims(), first.itemDims()) && t.length() > 0 && first.length() > 0) {
        throw new ArithmeticException("nonrectangular list");
      }
      if (first.length() == 0) {
        first = t;
      }
      length += t.length();
    }
    Tensor result = first.create(first.withLength(length));
    int offset = 0;
    for (Tensor t : tensors) {
      result.copyFrom(t, 0, offset, t.size());
      offset += t.size();
    }
    return result;
  }

  /** <code>item</code> as a list of length 1. */
  private static Tensor list(Tensor item) {
    int[] dims = new int[item.dims.length + 1];
    dims[0] = 1;
    System.arraycopy(item.dims, 0, dims, 1, item.dims.length);
    return item.withDims(dims);
  }

  public static Tensor append(Tensor t, Tensor item) {
    return join(t, list(item));
  }

  public static Tensor prepend(Tensor t, Tensor item) {
    return join(list(item), t);
  }

  public static Tensor insert(Tensor t, Tensor item, long n) {
    // the new item is item n of the result
    int position = Tensor.position(n, t.length() + 1);
    return join(part(t, PartSpec.take(position)), list(item), part(t, PartSpec.drop(position)));
  }

  public static Tensor delete(Tensor t, long n) {
    return part(t, PartSpec.drop(n, n, 1));
  }

  public static Tensor replacePart(Tensor t, Tensor item, long n) {
    Tensor result = t.copyTensor();
    if (n != 0 && Math.abs(n) <= t.length()) {
      setPart(result, item, PartSpec.index(n));
    }
    return result;
  }

  public static Tensor reverse(Tensor t) {
    int length = t.length();
    int[] positions = new int[length];
    for (int i = 0; i < length; i++) {
      positions[i] = length - 1 - i;
    }
    return t.items(positions, length);
  }

  public static Tensor rotateLeft(Tensor t, long n) {
    int length = t.length();
    if (length == 0) {
      return t.copyTensor();
    }
    int[] positions = new int[length];
    int shift = (int) Math.floorMod(n, (long) length);
    for (int i = 0; i < length; i++) {
      positions[i] = (i + shift) % length;
    }
    return t.items(positions, length);
  }

  /** Join the first <code>levels + 1</code> dimensions. */
  public static Tensor flatten(Tensor t, int levels) {
    int joined = Math.min(levels, t.dims.length - 1);
    int[] dims = Arrays.copyOfRange(t.dims, joined, t.dims.length);
    for (int i = 0; i < joined; i++) {
      dims[0] *= t.dims[i];
    }
    return t.withDims(dims);
  }

  public static Tensor partition(Tensor t, long n, long d) {
    if (n <= 0 || d <= 0) {
      throw new ArithmeticException("positive block length and offset needed");
    }
    int length = t.length();
    int count = length < n ? 0 : (int) ((length - n) / d) + 1;
    int block = count == 0 ? 0 : (int) n;
    int[] dims = new int[t.dims.length + 1];
    System.arraycopy(t.dims, 0, dims, 1, t.dims.length);
    dims[0] = count;
    dims[1] = block;
    Tensor result = t.create(dims);
    int itemSize = t.itemSize();
    for (int i = 0; i < count; i++) {
      result.copyFrom(t, (int) (i * d) * itemSize, i * block * itemSize, block * itemSize);
    }
    return result;
  }

  /** Exchange the first two dimensions. */
  public static Tensor transpose(Tensor t) {
    int rows = t.dims[0];
    int columns = t.dims[1];
    int[] dims = t.dims.clone();
    dims[0] = columns;
    dims[1] = rows;
    Tensor result = t.create(dims);
    int size = trailingSize(t, 2);
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < columns; j++) {
        result.copyFrom(t, (i * columns + j) * size, (j * rows + i) * size, size);
      }
    }
    return result;
  }

  /**
   * A list of <code>n</code> elements, filled on the left with <code>padding</code>, or on the
   * right if <code>n</code> is negative.
   */
  public static Tensor padLeft(Tensor t, long n, Tensor padding) {
    if (n < 0) {
      return padRight(t, Math.negateExact(n), padding);
    }
    int length = t.length();
    if (n <= length) {
      return part(t, PartSpec.take(-n));
    }
    return join(constantArray(padding, dims(n - length)), t);
  }

  /**
   * A list of <code>n</code> elements, filled on the right with <code>padding</code>, or on the
   * left if <code>n</code> is negative.
   */
  public static Tensor padRight(Tensor t, long n, Tensor padding) {
    if (n < 0) {
      return padLeft(t, Math.negateExact(n), padding);
    }
    int length = t.length();
    if (n <= length) {
      return part(t, PartSpec.take(n));
    }
    return join(t, constantArray(padding, dims(n - length)));
  }

  /** An array of copies of <code>value</code>. */
  public static Tensor constantArray(Tensor value, int[] outerDims) {
    Tensor result = value.create(joinDims(outerDims, value.dims));
    int size = value.size();
    for (int offset = 0; offset < result.size(); offset += size) {
      result.copyFrom(value, 0, offset, size);
    }
    return result;
  }

  public static IntegerTensor identityMatrix(long n) {
    int length = dims(n)[0];
    IntegerTensor result = new IntegerTensor(length, length);
    for (int i = 0; i < length; i++) {
      result.data[i * length + i] = 1L;
    }
    return result;
  }

  public static Tensor diagonalMatrix(Tensor t) {
    int length = t.length();
    Tensor result = t.create(length, length);
    for (int i = 0; i < length; i++) {
      result.copyFrom(t, i, i * length + i, 1);
    }
    return result;
  }

  // --- order and membership ---

  private static int[] sortedPositions(Tensor t) {
    Integer[] positions = new Integer[t.length()];
    for (int i = 0; i < positions.length; i++) {
      positions[i] = i;
    }
    Arrays.sort(positions, t::compareItem);
    int[] result = new int[positions.length];
    for (int i = 0; i < result.length; i++) {
      result[i] = positions[i];
    }
    return result;
  }

  public static Tensor sort(Tensor t) {
    if (t.dims.length == 1) {
      Tensor result = t.copyTensor();
      if (result instanceof IntegerTensor) {
        Arrays.sort(((IntegerTensor) result).data);
        return result;
      }
      if (result instanceof RealTensor) {
        Arrays.sort(((RealTensor) result).data);
        return result;
      }
    }
    return t.items(sortedPositions(t), t.length());
  }

  public static IntegerTensor ordering(Tensor t) {
    int[] positions = sortedPositions(t);
    IntegerTensor result = new IntegerTensor(positions.length);
    for (int i = 0; i < positions.length; i++) {
      result.data[i] = positions[i] + 1L;
    }
    return result;
  }

  public static boolean orderedQ(Tensor t) {
    for (int i = 1; i < t.length(); i++) {
      if (t.compareItem(i - 1, i) > 0) {
        return false;
      }
    }
    return true;
  }

  /** The items of a sorted list without repetitions. */
  private static Tensor distinctSorted(Tensor t) {
    int[] positions = new int[t.length()];
    int count = 0;
    for (int i = 0; i < positions.length; i++) {
      if (count == 0 || !t.sameItem(i, t, positions[count - 1])) {
        positions[count++] = i;
      }
    }
    return t.items(positions, count);
  }

  public static Tensor union(Tensor... tensors) {
    return distinctSorted(sort(join(tensors)));
  }

  public static Tensor intersection(Tensor... tensors) {
    return filterSorted(tensors, true);
  }

  public static Tensor complement(Tensor... tensors) {
    return filterSorted(tensors, false);
  }

  /** The distinct items of the first list which are in all (or none) of the other ones. */
  private static Tensor filterSorted(Tensor[] tensors, boolean contained) {
    Tensor first = union(tensors[0]);
    for (int k = 1; k < tensors.length; k++) {
      Tensor other = sort(tensors[k]);
      int[] positions = new int[first.length()];
      int count = 0;
      int j = 0;
      for (int i = 0; i < positions.length; i++) {
        while (j < other.length() && compareItems(other, j, first, i) < 0
            && !first.sameItem(i, other, j)) {
          j++;
        }
        boolean found = j < other.length() && first.sameItem(i, other, j);
        if (found == contained) {
          positions[count++] = i;
        }
      }
      first = first.items(positions, count);
    }
    return first;
  }

  private static int compareItems(Tensor t, int position, Tensor that, int thatPosition) {
    int size = t.itemSize();
    int thatSize = that.itemSize();
    if (size != thatSize) {
      throw new ArithmeticException("items of different dimensions");
    }
    for (int i = 0; i < size; i++) {
      int c = t.compareElement(position * size + i, that, thatPosition * size + i);
      if (c != 0) {
        return c;
      }
    }
    return 0;
  }

  /** For every item, the position of the first one which is the same. */
  private static int[] firstPositions(Tensor t) {
    int length = t.length();
    int[] sorted = sortedPositions(t);
    int[] result = new int[length];
    for (int i = 0; i < length; i++) {
      // the sort is stable, so the first of a run is the first one of the list
      result[sorted[i]] =
          i > 0 && t.sameItem(sorted[i], t, sorted[i - 1]) ? result[sorted[i - 1]] : sorted[i];
    }
    return result;
  }

  public static Tensor deleteDuplicates(Tensor t) {
    int[] first = firstPositions(t);
    int[] positions = new int[first.length];
    int count = 0;
    for (int i = 0; i < first.length; i++) {
      if (first[i] == i) {
        positions[count++] = i;
      }
    }
    return t.items(positions, count);
  }

  /** The distinct elements of a vector of integers with their counts. */
  public static IntegerTensor tally(IntegerTensor t) {
    int[] first = firstPositions(t);
    long[] counts = new long[first.length];
    int distinct = 0;
    for (int i = 0; i < first.length; i++) {
      if (counts[first[i]]++ == 0) {
        distinct++;
      }
    }
    IntegerTensor result = new IntegerTensor(distinct, 2);
    int k = 0;
    for (int i = 0; i < first.length; i++) {
      if (first[i] == i) {
        result.data[k++] = t.data[i];
        result.data[k++] = counts[i];
      }
    }
    return result;
  }

  public static long count(Tensor t, Tensor value) {
    long count = 0;
    for (int i = 0; i < t.length(); i++) {
      if (t.isItem(i, value)) {
        count++;
      }
    }
    return count;
  }

  public static boolean memberQ(Tensor t, Tensor value) {
    for (int i = 0; i < t.length(); i++) {
      if (t.isItem(i, value)) {
        return true;
      }
    }
    return false;
  }

  /** The items which are the same as <code>value</code>, or the ones which are not. */
  public static Tensor cases(Tensor t, Tensor value, boolean same) {
    int[] positions = new int[t.length()];
    int count = 0;
    for (int i = 0; i < positions.length; i++) {
      if (t.isItem(i, value) == same) {
        positions[count++] = i;
      }
    }
    return t.items(positions, count);
  }

  /** The positions of a value in a tensor, at the level where it can be. */
  public static IntegerTensor position(Tensor t, Tensor value) {
    int level = t.rank() - value.rank();
    int[] outer = Arrays.copyOf(t.dims, level);
    int valueSize = value.size();
    boolean sameDims = Arrays.equals(Arrays.copyOfRange(t.dims, level, t.dims.length), value.dims);
    Bag result = new Bag(new IntegerTensor(0));
    int count = t.count(level);
    for (int i = 0; sameDims && i < count; i++) {
      boolean same = true;
      for (int j = 0; same && j < valueSize; j++) {
        same = t.sameElement(i * valueSize + j, value, j);
      }
      if (same) {
        long[] indices = new long[level];
        int k = i;
        for (int d = level - 1; d >= 0; d--) {
          indices[d] = k % outer[d] + 1L;
          k /= outer[d];
        }
        result.add(IntegerTensor.of(indices));
      }
    }
    return (IntegerTensor) result.toTensor(1);
  }

  public static boolean same(Tensor x, Tensor y) {
    if (!Arrays.equals(x.dims, y.dims)) {
      return false;
    }
    for (int i = 0; i < x.size(); i++) {
      if (!x.sameElement(i, y, i)) {
        return false;
      }
    }
    return true;
  }

  public static boolean equal(RealTensor x, RealTensor y) {
    if (!Arrays.equals(x.dims, y.dims)) {
      return false;
    }
    for (int i = 0; i < x.data.length; i++) {
      if (!CompiledMath.equal(x.data[i], y.data[i])) {
        return false;
      }
    }
    return true;
  }

  public static boolean equal(ComplexTensor x, ComplexTensor y) {
    if (!Arrays.equals(x.dims, y.dims)) {
      return false;
    }
    for (int i = 0; i < x.data.length; i++) {
      if (!CompiledMath.equal(x.data[i], y.data[i])) {
        return false;
      }
    }
    return true;
  }

  // --- totals ---

  /**
   * The sum over the first <code>levels</code> dimensions. The real sums are compensated for
   * rounding errors, as <code>Total</code> is.
   */
  public static RealTensor total(RealTensor t, int levels) {
    RealTensor result = new RealTensor(Arrays.copyOfRange(t.dims, levels, t.dims.length));
    int size = result.data.length;
    for (int j = 0; j < size; j++) {
      double sum = 0.0;
      double compensation = 0.0;
      for (int i = j; i < t.data.length; i += size) {
        double x = t.data[i];
        double next = sum + x;
        compensation += Math.abs(sum) >= Math.abs(x) ? (sum - next) + x : (x - next) + sum;
        sum = next;
      }
      double total = sum + compensation;
      // the compensation of an infinite sum is not a number
      result.data[j] = Double.isNaN(total) ? sum : total;
    }
    return result;
  }

  public static IntegerTensor total(IntegerTensor t, int levels) {
    IntegerTensor result = new IntegerTensor(Arrays.copyOfRange(t.dims, levels, t.dims.length));
    int size = result.data.length;
    for (int i = 0; i < t.data.length; i++) {
      result.data[i % size] = Math.addExact(result.data[i % size], t.data[i]);
    }
    return result;
  }

  public static ComplexTensor total(ComplexTensor t, int levels) {
    ComplexTensor result = new ComplexTensor(Arrays.copyOfRange(t.dims, levels, t.dims.length));
    int size = result.data.length;
    for (int i = 0; i < t.data.length; i++) {
      result.data[i % size] = result.data[i % size].add(t.data[i]);
    }
    return result;
  }

  public static RealTensor accumulate(RealTensor t) {
    RealTensor result = t.copy();
    for (int i = t.itemSize(); i < result.data.length; i++) {
      result.data[i] += result.data[i - t.itemSize()];
    }
    return result;
  }

  public static IntegerTensor accumulate(IntegerTensor t) {
    IntegerTensor result = t.copy();
    for (int i = t.itemSize(); i < result.data.length; i++) {
      result.data[i] = Math.addExact(result.data[i], result.data[i - t.itemSize()]);
    }
    return result;
  }

  public static ComplexTensor accumulate(ComplexTensor t) {
    ComplexTensor result = t.copy();
    for (int i = t.itemSize(); i < result.data.length; i++) {
      result.data[i] = result.data[i].add(result.data[i - t.itemSize()]);
    }
    return result;
  }

  public static RealTensor differences(RealTensor t) {
    RealTensor result = new RealTensor(t.withLength(Math.max(t.length() - 1, 0)));
    int size = t.itemSize();
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = t.data[i + size] - t.data[i];
    }
    return result;
  }

  public static IntegerTensor differences(IntegerTensor t) {
    IntegerTensor result = new IntegerTensor(t.withLength(Math.max(t.length() - 1, 0)));
    int size = t.itemSize();
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = Math.subtractExact(t.data[i + size], t.data[i]);
    }
    return result;
  }

  public static ComplexTensor differences(ComplexTensor t) {
    ComplexTensor result = new ComplexTensor(t.withLength(Math.max(t.length() - 1, 0)));
    int size = t.itemSize();
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = t.data[i + size].subtract(t.data[i]);
    }
    return result;
  }

  public static RealTensor ratios(RealTensor t) {
    RealTensor result = new RealTensor(t.withLength(Math.max(t.length() - 1, 0)));
    int size = t.itemSize();
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = CompiledMath.divide(t.data[i + size], t.data[i]);
    }
    return result;
  }

  public static double max(RealTensor t) {
    requireItems(t.data.length);
    double result = t.data[0];
    for (double x : t.data) {
      result = Math.max(result, x);
    }
    return result;
  }

  public static long max(IntegerTensor t) {
    requireItems(t.data.length);
    long result = t.data[0];
    for (long x : t.data) {
      result = Math.max(result, x);
    }
    return result;
  }

  public static double min(RealTensor t) {
    requireItems(t.data.length);
    double result = t.data[0];
    for (double x : t.data) {
      result = Math.min(result, x);
    }
    return result;
  }

  public static long min(IntegerTensor t) {
    requireItems(t.data.length);
    long result = t.data[0];
    for (long x : t.data) {
      result = Math.min(result, x);
    }
    return result;
  }

  // --- statistics of a vector or of the columns of a matrix ---

  public static RealTensor mean(RealTensor t) {
    int length = requireItems(t.length());
    RealTensor result = total(t, 1);
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] /= length;
    }
    return result;
  }

  public static ComplexTensor mean(ComplexTensor t) {
    int length = requireItems(t.length());
    ComplexTensor result = total(t, 1);
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = result.data[i].divide(length);
    }
    return result;
  }

  public static RealTensor variance(RealTensor t) {
    int length = t.length();
    if (length < 2) {
      throw new ArithmeticException("at least two items are needed");
    }
    RealTensor mean = mean(t);
    RealTensor squares = new RealTensor(t.dims);
    int size = mean.data.length;
    for (int i = 0; i < t.data.length; i++) {
      double difference = t.data[i] - mean.data[i % size];
      squares.data[i] = difference * difference;
    }
    RealTensor result = total(squares, 1);
    for (int i = 0; i < size; i++) {
      result.data[i] /= length - 1;
    }
    return result;
  }

  public static RealTensor standardDeviation(RealTensor t) {
    RealTensor result = variance(t);
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = Math.sqrt(result.data[i]);
    }
    return result;
  }

  public static RealTensor median(RealTensor t) {
    int length = requireItems(t.length());
    int size = t.itemSize();
    RealTensor result = new RealTensor(t.itemDims());
    double[] column = new double[length];
    for (int j = 0; j < size; j++) {
      for (int i = 0; i < length; i++) {
        column[i] = t.data[i * size + j];
      }
      Arrays.sort(column);
      result.data[j] = (length & 1) != 0 ? column[length / 2]
          : 0.5 * (column[length / 2 - 1] + column[length / 2]);
    }
    return result;
  }

  // --- linear algebra ---

  /** Euclidean norm of a vector, scaled so that the squares neither overflow nor underflow. */
  public static double norm(RealTensor t) {
    double scale = t.data.length == 0 ? 0.0 : Math.max(max(t), -min(t));
    if (scale == 0.0 || Double.isInfinite(scale)) {
      return scale;
    }
    double sum = 0.0;
    if (scale > 1.0e-140 && scale < 1.0e140) {
      for (double x : t.data) {
        sum += x * x;
      }
      return Math.sqrt(sum);
    }
    for (double x : t.data) {
      sum += (x / scale) * (x / scale);
    }
    return scale * Math.sqrt(sum);
  }

  public static double norm(ComplexTensor t) {
    RealTensor absolute = new RealTensor(t.dims);
    for (int i = 0; i < t.data.length; i++) {
      absolute.data[i] = t.data[i].norm();
    }
    return norm(absolute);
  }

  private static int[] dotDims(Tensor x, Tensor y) {
    int inner = x.dims[x.dims.length - 1];
    if (inner != y.dims[0]) {
      throw new ArithmeticException("incompatible shapes");
    }
    return joinDims(Arrays.copyOf(x.dims, x.dims.length - 1), y.itemDims());
  }

  public static RealTensor dot(RealTensor x, RealTensor y) {
    RealTensor result = new RealTensor(dotDims(x, y));
    int inner = y.dims[0];
    int columns = y.itemSize();
    int rows = inner == 0 ? 0 : x.data.length / inner;
    for (int i = 0; i < rows; i++) {
      for (int k = 0; k < inner; k++) {
        double factor = x.data[i * inner + k];
        for (int j = 0; j < columns; j++) {
          result.data[i * columns + j] += factor * y.data[k * columns + j];
        }
      }
    }
    return result;
  }

  public static IntegerTensor dot(IntegerTensor x, IntegerTensor y) {
    IntegerTensor result = new IntegerTensor(dotDims(x, y));
    int inner = y.dims[0];
    int columns = y.itemSize();
    int rows = inner == 0 ? 0 : x.data.length / inner;
    for (int i = 0; i < rows; i++) {
      for (int k = 0; k < inner; k++) {
        long factor = x.data[i * inner + k];
        for (int j = 0; j < columns; j++) {
          result.data[i * columns + j] = Math.addExact(result.data[i * columns + j],
              Math.multiplyExact(factor, y.data[k * columns + j]));
        }
      }
    }
    return result;
  }

  public static ComplexTensor dot(ComplexTensor x, ComplexTensor y) {
    ComplexTensor result = new ComplexTensor(dotDims(x, y));
    int inner = y.dims[0];
    int columns = y.itemSize();
    int rows = inner == 0 ? 0 : x.data.length / inner;
    for (int i = 0; i < rows; i++) {
      for (int k = 0; k < inner; k++) {
        Complex factor = x.data[i * inner + k];
        for (int j = 0; j < columns; j++) {
          result.data[i * columns + j] =
              result.data[i * columns + j].add(factor.multiply(y.data[k * columns + j]));
        }
      }
    }
    return result;
  }

  public static RealTensor cross(RealTensor x, RealTensor y) {
    requireLength(x, 3);
    requireLength(y, 3);
    double[] a = x.data;
    double[] b = y.data;
    return RealTensor.of(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]);
  }

  public static IntegerTensor cross(IntegerTensor x, IntegerTensor y) {
    requireLength(x, 3);
    requireLength(y, 3);
    return IntegerTensor.of(minor(x, y, 1, 2), minor(x, y, 2, 0), minor(x, y, 0, 1));
  }

  private static long minor(IntegerTensor x, IntegerTensor y, int i, int j) {
    return Math.subtractExact(Math.multiplyExact(x.data[i], y.data[j]),
        Math.multiplyExact(x.data[j], y.data[i]));
  }

  /** The main diagonal. */
  public static Tensor diagonal(Tensor t) {
    int length = Math.min(t.dims[0], t.dims[1]);
    Tensor result = t.create(length);
    for (int i = 0; i < length; i++) {
      result.copyFrom(t, i * t.dims[1] + i, i, 1);
    }
    return result;
  }

  private static LUDecomposition decompose(RealTensor t) {
    int n = t.dims[0];
    if (n != t.dims[1] || n == 0) {
      throw new ArithmeticException("a square matrix is needed");
    }
    return new LUDecomposition(toMatrix(t));
  }

  private static RealMatrix toMatrix(RealTensor t) {
    int columns = t.itemSize();
    double[][] rows = new double[t.length()][];
    for (int i = 0; i < rows.length; i++) {
      rows[i] = Arrays.copyOfRange(t.data, i * columns, (i + 1) * columns);
    }
    return new Array2DRowRealMatrix(rows, false);
  }

  public static double det(RealTensor t) {
    return CompiledMath.finite(decompose(t).getDeterminant());
  }

  /** @throws ArithmeticException if the matrix is singular */
  public static RealTensor linearSolve(RealTensor t, RealTensor b) {
    DecompositionSolver solver = decompose(t).getSolver();
    equalLength(t.length(), b.length());
    if (!solver.isNonSingular()) {
      throw new ArithmeticException("singular matrix");
    }
    RealMatrix solution = solver.solve(toMatrix(b));
    int columns = b.itemSize();
    RealTensor result = new RealTensor(b.dims);
    for (int i = 0; i < b.length(); i++) {
      System.arraycopy(solution.getRow(i), 0, result.data, i * columns, columns);
    }
    return result.finite();
  }

  public static RealTensor inverse(RealTensor t) {
    return linearSolve(t, identityMatrix(t.length()).toReal());
  }

  // --- ranges and digits ---

  public static IntegerTensor range(long min, long max, long step) {
    IntegerTensor result = new IntegerTensor(CompiledMath.count(min, max, step));
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = min + i * step;
    }
    return result;
  }

  public static RealTensor range(double min, double max, double step) {
    int count = CompiledMath.count(min, max, step);
    if (count > Config.MAX_AST_SIZE) {
      ASTElementLimitExceeded.throwIt(count);
    }
    RealTensor result = new RealTensor(count);
    for (int i = 0; i < count; i++) {
      result.data[i] = min + i * step;
    }
    if (count > 0 && (step > 0.0 ? result.data[count - 1] > max : result.data[count - 1] < max)) {
      // the last step went beyond the end by a rounding error
      result.data[count - 1] = max;
    }
    return result;
  }

  private static void requireBase(long base) {
    if (base < 2) {
      throw new ArithmeticException("a base greater than 1 is needed");
    }
  }

  public static IntegerTensor integerDigits(long n, long base) {
    requireBase(base);
    int length = 1;
    // the digits of a negative number are the ones of its absolute value
    long absolute = Math.absExact(n);
    for (long k = absolute / base; k != 0; k /= base) {
      length++;
    }
    return integerDigits(absolute, base, length);
  }

  /** The last <code>length</code> digits. */
  public static IntegerTensor integerDigits(long n, long base, long length) {
    requireBase(base);
    IntegerTensor result = new IntegerTensor(dims(length));
    long k = Math.absExact(n);
    for (int i = result.data.length - 1; i >= 0; i--) {
      result.data[i] = k % base;
      k /= base;
    }
    return result;
  }

  public static long fromDigits(IntegerTensor digits, long base) {
    long result = 0;
    for (long digit : digits.data) {
      result = Math.addExact(Math.multiplyExact(result, base), digit);
    }
    return result;
  }

  /** The sign of the permutation which sorts a vector, 0 if two elements are the same. */
  public static long signature(Tensor t) {
    int[] positions = sortedPositions(t);
    for (int i = 1; i < positions.length; i++) {
      if (t.sameItem(positions[i - 1], t, positions[i])) {
        return 0L;
      }
    }
    long sign = 1L;
    boolean[] visited = new boolean[positions.length];
    for (int i = 0; i < positions.length; i++) {
      for (int j = positions[i]; !visited[i] && j != i; j = positions[j]) {
        visited[j] = true;
        sign = -sign;
      }
    }
    return sign;
  }

  // --- random numbers ---

  public static RealTensor randomReal(double min, double max, int[] dims, EvalEngine engine) {
    RealTensor result = new RealTensor(dims);
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = CompiledMath.randomReal(min, max, engine);
    }
    return result;
  }

  public static IntegerTensor randomInteger(long min, long max, int[] dims, EvalEngine engine) {
    IntegerTensor result = new IntegerTensor(dims);
    for (int i = 0; i < result.data.length; i++) {
      result.data[i] = CompiledMath.randomInteger(min, max, engine);
    }
    return result;
  }
}
