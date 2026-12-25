package org.matheclipse.compile.runtime;

import java.util.Arrays;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/** A {@link Tensor} of machine-size complex numbers. */
public final class ComplexTensor extends Tensor {

  public final Complex[] data;

  public ComplexTensor(int... dims) {
    super(dims);
    this.data = new Complex[size(dims)];
    Arrays.fill(data, Complex.ZERO);
  }

  public ComplexTensor(int[] dims, Complex[] data) {
    super(dims);
    this.data = data;
  }

  /** A vector of the given elements. */
  public static ComplexTensor of(Complex... data) {
    return new ComplexTensor(new int[] {data.length}, data);
  }

  /** The tensor of rank 0 with this element. */
  public static ComplexTensor scalar(Complex value) {
    return new ComplexTensor(new int[0], new Complex[] {value});
  }

  public ComplexTensor copy() {
    return new ComplexTensor(dims, data.clone());
  }

  /**
   * This tensor, if all of its elements are numbers.
   *
   * @throws ArithmeticException if an element is infinite or not a number
   */
  public ComplexTensor finite() {
    for (Complex value : data) {
      CompiledMath.finite(value);
    }
    return this;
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
  ComplexTensor create(int... newDims) {
    return new ComplexTensor(newDims);
  }

  @Override
  IExpr toExpr(int offset) {
    return F.complexNum(data[offset]);
  }

  @Override
  public IExpr toExpr() {
    return Tensors.nestedList(this);
  }

  @Override
  int compareElement(int offset, Tensor that, int thatOffset) {
    Complex x = data[offset];
    Complex y = ((ComplexTensor) that).data[thatOffset];
    int c = Double.compare(x.getReal(), y.getReal());
    if (c == 0) {
      c = Double.compare(Math.abs(x.getImaginary()), Math.abs(y.getImaginary()));
    }
    return c == 0 ? Double.compare(x.getImaginary(), y.getImaginary()) : c;
  }

  @Override
  boolean sameElement(int offset, Tensor that, int thatOffset) {
    return CompiledMath.same(data[offset], ((ComplexTensor) that).data[thatOffset]);
  }
}
