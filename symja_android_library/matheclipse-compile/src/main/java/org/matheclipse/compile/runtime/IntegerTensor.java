package org.matheclipse.compile.runtime;

import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/** A {@link Tensor} of machine-size integers. */
public final class IntegerTensor extends Tensor {

  public final long[] data;

  public IntegerTensor(int... dims) {
    super(dims);
    this.data = new long[size(dims)];
  }

  public IntegerTensor(int[] dims, long[] data) {
    super(dims);
    this.data = data;
  }

  /** A vector of the given elements. */
  public static IntegerTensor of(long... data) {
    return new IntegerTensor(new int[] {data.length}, data);
  }

  /** The tensor of rank 0 with this element. */
  public static IntegerTensor scalar(long value) {
    return new IntegerTensor(new int[0], new long[] {value});
  }

  public IntegerTensor copy() {
    return new IntegerTensor(dims, data.clone());
  }

  public RealTensor toReal() {
    RealTensor result = new RealTensor(dims);
    for (int i = 0; i < data.length; i++) {
      result.data[i] = data[i];
    }
    return result;
  }

  public ComplexTensor toComplex() {
    return toReal().toComplex();
  }

  @Override
  Object array() {
    return data;
  }

  @Override
  public int size() {
    return data.length;
  }

  @Override
  IntegerTensor create(int... newDims) {
    return new IntegerTensor(newDims);
  }

  @Override
  IExpr toExpr(int offset) {
    return F.ZZ(data[offset]);
  }

  @Override
  public IExpr toExpr() {
    return Tensors.nestedList(this);
  }

  @Override
  int compareElement(int offset, Tensor that, int thatOffset) {
    return Long.compare(data[offset], ((IntegerTensor) that).data[thatOffset]);
  }

  @Override
  boolean sameElement(int offset, Tensor that, int thatOffset) {
    return data[offset] == ((IntegerTensor) that).data[thatOffset];
  }
}
