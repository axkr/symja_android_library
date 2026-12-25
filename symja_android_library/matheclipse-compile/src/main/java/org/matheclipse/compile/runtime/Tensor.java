package org.matheclipse.compile.runtime;

import java.util.Arrays;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.interfaces.IExpr;

/**
 * A rectangular array of machine numbers, which is what a compiled function uses for a list. The
 * elements are stored in one primitive array in row-major order, so that the functions which only
 * move elements - <code>Take</code>, <code>Join</code>, <code>Transpose</code>, ... - are written
 * once for every element type and every rank.
 *
 * <p>
 * An <i>item</i> of a tensor is what <code>Part</code> with one index gives: a number for a vector,
 * a row for a matrix. A tensor of rank 0 holds a single number; it is used to pass a number to the
 * functions which take an item.
 *
 * <p>
 * Instances are mutable. The generated code copies a tensor when it is assigned to a variable, and
 * no function of this package changes an argument unless its name says so (<code>set...</code>).
 */
public abstract class Tensor {

  /** The length in every dimension. Never modified after construction. */
  public final int[] dims;

  protected Tensor(int[] dims) {
    this.dims = dims;
  }

  /**
   * The number of elements of a tensor with these dimensions.
   *
   * @throws ASTElementLimitExceeded if there are more elements than a list may have
   */
  public static int size(int... dims) {
    long size = 1L;
    for (int dim : dims) {
      if (dim < 0) {
        throw new ArithmeticException("negative dimension");
      }
      size *= dim;
      if (size > Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(size);
      }
    }
    return (int) size;
  }

  /** The Java array which holds the elements. */
  abstract Object array();

  /** The number of elements. */
  public abstract int size();

  /** A new tensor of the same element type, filled with zeros. */
  abstract Tensor create(int... newDims);

  /** The element at an offset as an expression. */
  abstract IExpr toExpr(int offset);

  /** This tensor as an expression which doesn't share its elements. */
  public abstract IExpr toExpr();

  /** Compare the element at <code>offset</code> with an element of a tensor of the same type. */
  abstract int compareElement(int offset, Tensor that, int thatOffset);

  /** Whether the elements are equal as numbers. */
  abstract boolean sameElement(int offset, Tensor that, int thatOffset);

  public final int rank() {
    return dims.length;
  }

  /** The number of items. */
  public final int length() {
    return dims[0];
  }

  /** The number of elements of an item. */
  final int itemSize() {
    int size = 1;
    for (int i = 1; i < dims.length; i++) {
      size *= dims[i];
    }
    return size;
  }

  /** The dimensions of an item. */
  final int[] itemDims() {
    return Arrays.copyOfRange(dims, 1, dims.length);
  }

  /** The dimensions of a tensor with <code>length</code> items like the ones of this tensor. */
  final int[] withLength(int length) {
    int[] result = dims.clone();
    result[0] = length;
    return result;
  }

  /** Copy <code>length</code> elements of <code>source</code> into this tensor. */
  final void copyFrom(Tensor source, int sourceOffset, int offset, int length) {
    System.arraycopy(source.array(), sourceOffset, array(), offset, length);
  }

  public final Tensor copyTensor() {
    return withDims(dims);
  }

  /** A copy of the elements with other dimensions of the same size. */
  final Tensor withDims(int... newDims) {
    Tensor result = create(newDims);
    result.copyFrom(this, 0, 0, size());
    return result;
  }

  /**
   * The zero-based position for an index, which counts from the end if it is negative.
   *
   * @throws IndexOutOfBoundsException if there is no such part
   */
  static int position(long index, int length) {
    long position = index > 0 ? index - 1 : length + index;
    if (index == 0 || position < 0 || position >= length) {
      throw new IndexOutOfBoundsException(
          "Part " + index + " does not exist in a list of length " + length);
    }
    return (int) position;
  }

  /** The offset of the element <code>[[i]]</code> of a vector. */
  public final int index(long i) {
    return position(i, dims[0]);
  }

  /** The offset of the element <code>[[i, j]]</code> of a matrix. */
  public final int index(long i, long j) {
    return position(i, dims[0]) * dims[1] + position(j, dims[1]);
  }

  /** The offset of the element <code>[[i, j, k]]</code>. */
  public final int index(long i, long j, long k) {
    return index(i, j) * dims[2] + position(k, dims[2]);
  }

  /** The offset of the element with one index for every dimension. */
  public final int index(long[] indices) {
    int offset = 0;
    for (int d = 0; d < indices.length; d++) {
      offset = offset * dims[d] + position(indices[d], dims[d]);
    }
    return offset;
  }

  /** The item at a zero-based position. */
  public final Tensor item(int position) {
    int itemSize = itemSize();
    Tensor result = create(itemDims());
    result.copyFrom(this, position * itemSize, 0, itemSize);
    return result;
  }

  /** The part at a zero-based position, if the first <code>level</code> dimensions are one. */
  public final Tensor item(int position, int level) {
    int[] itemDims = Arrays.copyOfRange(dims, level, dims.length);
    int itemSize = 1;
    for (int dim : itemDims) {
      itemSize *= dim;
    }
    Tensor result = create(itemDims);
    result.copyFrom(this, position * itemSize, 0, itemSize);
    return result;
  }

  /** The number of parts at a level. */
  public final int count(int level) {
    int count = 1;
    for (int i = 0; i < level; i++) {
      count *= dims[i];
    }
    return count;
  }

  /** The items at the given zero-based positions. */
  final Tensor items(int[] positions, int count) {
    int itemSize = itemSize();
    Tensor result = create(withLength(count));
    for (int i = 0; i < count; i++) {
      result.copyFrom(this, positions[i] * itemSize, i * itemSize, itemSize);
    }
    return result;
  }

  /** Compare two items element by element. */
  final int compareItem(int position, int thatPosition) {
    int itemSize = itemSize();
    for (int i = 0; i < itemSize; i++) {
      int c = compareElement(position * itemSize + i, this, thatPosition * itemSize + i);
      if (c != 0) {
        return c;
      }
    }
    return 0;
  }

  /** Whether an item is the same as an item of a tensor of the same type. */
  final boolean sameItem(int position, Tensor that, int thatPosition) {
    int itemSize = itemSize();
    if (itemSize != that.itemSize()) {
      return false;
    }
    for (int i = 0; i < itemSize; i++) {
      if (!sameElement(position * itemSize + i, that, thatPosition * itemSize + i)) {
        return false;
      }
    }
    return true;
  }

  /** Whether an item is the same as the tensor <code>value</code>. */
  final boolean isItem(int position, Tensor value) {
    if (!Arrays.equals(itemDims(), value.dims)) {
      return false;
    }
    int itemSize = itemSize();
    for (int i = 0; i < itemSize; i++) {
      if (!sameElement(position * itemSize + i, value, i)) {
        return false;
      }
    }
    return true;
  }

  @Override
  public String toString() {
    return toExpr().toString();
  }
}
