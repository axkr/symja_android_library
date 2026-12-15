package org.matheclipse.io.convert.matlab;

import java.io.IOException;
import java.io.NotSerializableException;
import java.util.Arrays;
import org.hipparchus.CalculusFieldElement;
import org.hipparchus.complex.Complex;
import org.hipparchus.complex.FieldComplex;
import org.hipparchus.linear.AnyMatrix;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.RealMatrix;
import org.matheclipse.core.eval.exception.SymjaMathException;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;
import us.hebi.matlab.mat.format.Mat5Type;
import us.hebi.matlab.mat.types.MatlabType;
import us.hebi.matlab.mat.types.Sink;

/**
 * Writes a numeric matrix as a MATLAB double array. Accepted are {@link ASTRealMatrix}, any
 * Hipparchus {@link RealMatrix}, a {@link FieldMatrix} whose entries are {@link Complex},
 * {@link IExpr}, {@link Number} or {@link CalculusFieldElement} values, and a Symja list of lists.
 * Entries with a nonzero imaginary part make the whole array complex.
 */
class AnyMatrixWrapper extends AbstractMatrixWrapper<AnyMatrix> {

  /** Real parts in column-major order. */
  private final double[] real;

  /** Imaginary parts in column-major order, or <code>null</code> if every entry is real. */
  private final double[] imaginary;

  /**
   * @param matrix the matrix to write
   * @throws NotSerializableException if the matrix type is not supported or an entry has no
   *         machine-sized numeric value
   */
  AnyMatrixWrapper(AnyMatrix matrix) throws NotSerializableException {
    this(matrix, dimensionsOf(matrix));
  }

  private AnyMatrixWrapper(AnyMatrix matrix, int[] dimensions) throws NotSerializableException {
    super(matrix, dimensions[0], dimensions[1]);
    final int rows = dimensions[0];
    final int columns = dimensions[1];
    if (rows < 0 || columns < 0) {
      throw new NotSerializableException("not a matrix");
    }
    int size = rows * columns;
    real = new double[size];
    double[] im = new double[size];
    boolean complex = false;
    try {
      for (int col = 0; col < columns; col++) {
        for (int row = 0; row < rows; row++) {
          Complex entry = getEntry(matrix, row, col);
          int index = col * rows + row;
          real[index] = entry.getReal();
          im[index] = entry.getImaginary();
          if (im[index] != 0.0) {
            complex = true;
          }
        }
      }
    } catch (SymjaMathException sme) {
      throw new NotSerializableException(sme.getMessage());
    }
    imaginary = complex ? im : null;
  }

  /**
   * The row and column dimension of <code>matrix</code>; an empty list is the 0x0 matrix.
   * Negative values if <code>matrix</code> is a list that is not a matrix.
   */
  private static int[] dimensionsOf(AnyMatrix matrix) {
    if (matrix instanceof IAST && ((IAST) matrix).isEmptyList()) {
      return new int[] {0, 0};
    }
    return new int[] {matrix.getRowDimension(), matrix.getColumnDimension()};
  }

  private static Complex getEntry(AnyMatrix matrix, int row, int col)
      throws NotSerializableException {
    if (matrix instanceof ASTRealMatrix) {
      return new Complex(((ASTRealMatrix) matrix).getRealMatrix().getEntry(row, col));
    }
    if (matrix instanceof RealMatrix) {
      return new Complex(((RealMatrix) matrix).getEntry(row, col));
    }
    if (matrix instanceof FieldMatrix) {
      return toComplex(((FieldMatrix<?>) matrix).getEntry(row, col));
    }
    if (matrix instanceof IAST) {
      return toComplex(((IAST) matrix).getPart(row + 1, col + 1));
    }
    throw new NotSerializableException(matrix.getClass().getName());
  }

  private static Complex toComplex(Object entry) throws NotSerializableException {
    if (entry instanceof Complex) {
      return (Complex) entry;
    }
    if (entry instanceof IExpr) {
      return toComplex((IExpr) entry);
    }
    if (entry instanceof FieldComplex) {
      FieldComplex<?> fieldComplex = (FieldComplex<?>) entry;
      return new Complex(fieldComplex.getRealPart().getReal(),
          fieldComplex.getImaginaryPart().getReal());
    }
    if (entry instanceof Number) {
      return new Complex(((Number) entry).doubleValue());
    }
    if (entry instanceof CalculusFieldElement) {
      return new Complex(((CalculusFieldElement<?>) entry).getReal());
    }
    throw new NotSerializableException(String.valueOf(entry));
  }

  /**
   * The machine complex value of <code>expr</code>. <code>Infinity</code> and
   * <code>-Infinity</code> are the real infinities, <code>Indeterminate</code> and a machine
   * <code>NaN</code> the real <code>NaN</code>.
   */
  private static Complex toComplex(IExpr expr) throws NotSerializableException {
    if (expr.isIndeterminate()) {
      return new Complex(Double.NaN, 0.0);
    }
    if (expr.isReal()) {
      // also a machine NaN, which is a real number
      return new Complex(((IReal) expr).doubleValue(), 0.0);
    }
    Complex value = expr.evalfcNaN();
    if (!value.isNaN()) {
      return value;
    }
    // the complex conversion has no infinities, the real one maps +-Infinity to +-Inf
    double d = expr.evalfNaN();
    if (Double.isInfinite(d)) {
      return new Complex(d, 0.0);
    }
    throw new NotSerializableException(expr.toString());
  }

  /** Equal if the written dimensions and values are equal. */
  @Override
  protected boolean subEqualsGuaranteedSameClass(Object otherGuaranteedSameClass) {
    AnyMatrixWrapper other = (AnyMatrixWrapper) otherGuaranteedSameClass;
    return Arrays.equals(getDimensions(), other.getDimensions())
        && Arrays.equals(real, other.real) && Arrays.equals(imaginary, other.imaginary);
  }

  @Override
  protected int subHashCode() {
    return 31 * Arrays.hashCode(real) + Arrays.hashCode(imaginary);
  }

  @Override
  protected int getMat5DataSize() {
    int size = Mat5Type.Double.computeSerializedSize(real.length);
    return imaginary == null ? size : 2 * size;
  }

  @Override
  public MatlabType getType() {
    return MatlabType.Double;
  }

  @Override
  public boolean isComplex() {
    return imaginary != null;
  }

  @Override
  protected void writeMat5Data(Sink sink) throws IOException {
    writeDoubles(real, sink);
    if (imaginary != null) {
      writeDoubles(imaginary, sink);
    }
  }

  private static void writeDoubles(double[] values, Sink sink) throws IOException {
    Mat5Type.Double.writeTag(values.length, sink);
    for (double value : values) {
      sink.writeDouble(value);
    }
    Mat5Type.Double.writePadding(values.length, sink);
  }
}
