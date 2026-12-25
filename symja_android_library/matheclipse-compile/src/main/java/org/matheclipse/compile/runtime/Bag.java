package org.matheclipse.compile.runtime;

import java.util.Arrays;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.interfaces.IExpr;

/**
 * A growing list of items with the same dimensions. The generated code collects in a bag what it
 * can't count beforehand - the steps of <code>NestWhileList</code>, the elements
 * <code>Select</code> keeps - and what has to be checked for being rectangular; and it is the value
 * of <code>Internal`Bag</code>.
 */
public final class Bag {

  /** The elements; only the first {@link #size} of them are in use. */
  private Tensor elements;

  /** The dimensions of an item, or <code>null</code> before the first one was added. */
  private int[] itemDims = null;

  /** The number of items. */
  private int count = 0;

  /** The number of elements of all items. */
  private int size = 0;

  /** @param type an empty tensor of the type of the elements */
  public Bag(Tensor type) {
    this.elements = type.create(8);
  }

  public int count() {
    return count;
  }

  private int reserve(int[] dims, int length) {
    if (itemDims == null) {
      itemDims = dims;
    } else if (!Arrays.equals(itemDims, dims)) {
      throw new ArithmeticException("nonrectangular list");
    }
    int offset = size;
    int required = Tensor.size(offset + length);
    if (required > elements.size()) {
      Tensor larger = elements.create(Math.max(required, 2 * elements.size()));
      larger.copyFrom(elements, 0, 0, offset);
      elements = larger;
    }
    size = required;
    count++;
    return offset;
  }

  private static final int[] SCALAR = new int[0];

  public void add(long value) {
    int offset = reserve(SCALAR, 1);
    ((IntegerTensor) elements).data[offset] = value;
  }

  public void add(double value) {
    int offset = reserve(SCALAR, 1);
    ((RealTensor) elements).data[offset] = value;
  }

  public void add(Complex value) {
    int offset = reserve(SCALAR, 1);
    ((ComplexTensor) elements).data[offset] = value;
  }

  public void add(Tensor value) {
    int offset = reserve(value.dims, value.size());
    elements.copyFrom(value, 0, offset, value.size());
  }

  /** Add every item of <code>values</code>. */
  public void addAll(Tensor values) {
    for (int i = 0; i < values.length(); i++) {
      add(values.item(i));
    }
  }

  /** The items as a tensor whose items have the rank <code>itemRank</code>. */
  public Tensor toTensor(int itemRank) {
    return toTensor(new int[] {count}, itemRank);
  }

  /**
   * The items as a tensor.
   *
   * @param outerDims the dimensions in front of the ones of an item
   * @param itemRank the rank of an item, which is not known here if there is none
   */
  public Tensor toTensor(int[] outerDims, int itemRank) {
    int[] inner = itemDims == null ? new int[itemRank] : itemDims;
    int[] dims = Arrays.copyOf(outerDims, outerDims.length + inner.length);
    System.arraycopy(inner, 0, dims, outerDims.length, inner.length);
    Tensor result = elements.create(dims);
    result.copyFrom(elements, 0, 0, size);
    return result;
  }

  public IExpr toExpr() {
    return toTensor(itemDims == null ? 0 : itemDims.length).toExpr();
  }
}
