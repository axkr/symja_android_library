package org.matheclipse.compile.runtime;

import java.util.Arrays;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/** A {@link Tensor} of machine-size real numbers. */
public final class RealTensor extends Tensor {

  public final double[] data;

  public RealTensor(int... dims) {
    super(dims);
    this.data = new double[size(dims)];
  }

  public RealTensor(int[] dims, double[] data) {
    super(dims);
    this.data = data;
  }

  /** A vector of the given elements. */
  public static RealTensor of(double... data) {
    return new RealTensor(new int[] {data.length}, data);
  }

  /** The tensor of rank 0 with this element. */
  public static RealTensor scalar(double value) {
    return new RealTensor(new int[0], new double[] {value});
  }

  public RealTensor copy() {
    return new RealTensor(dims, data.clone());
  }

  public ComplexTensor toComplex() {
    ComplexTensor result = new ComplexTensor(dims);
    for (int i = 0; i < data.length; i++) {
      result.data[i] = CompiledMath.complex(data[i]);
    }
    return result;
  }

  /**
   * This tensor, if all of its elements are numbers.
   *
   * @throws ArithmeticException if an element is infinite or not a number
   */
  public RealTensor finite() {
    for (double value : data) {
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
  RealTensor create(int... newDims) {
    return new RealTensor(newDims);
  }

  @Override
  IExpr toExpr(int offset) {
    return F.num(data[offset]);
  }

  @Override
  public IExpr toExpr() {
    if (dims.length == 1 && data.length > 0) {
      return new ASTRealVector(data, true);
    }
    if (dims.length == 2 && data.length > 0) {
      IASTAppendable rows = F.ListAlloc(dims[0]);
      for (int i = 0; i < dims[0]; i++) {
        rows.append(
            new ASTRealVector(Arrays.copyOfRange(data, i * dims[1], (i + 1) * dims[1]), false));
      }
      return rows;
    }
    return Tensors.nestedList(this);
  }

  @Override
  int compareElement(int offset, Tensor that, int thatOffset) {
    double x = data[offset];
    double y = ((RealTensor) that).data[thatOffset];
    if (x == y) {
      // two overflows have no order
      CompiledMath.finite(x);
      return 0;
    }
    return x < y ? -1 : x > y ? 1 : (int) CompiledMath.finite(x - y);
  }

  @Override
  boolean sameElement(int offset, Tensor that, int thatOffset) {
    return CompiledMath.same(data[offset], ((RealTensor) that).data[thatOffset]);
  }
}
