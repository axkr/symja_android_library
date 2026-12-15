package org.matheclipse.io.convert.matlab;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.RealMatrix;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.io.Extension;
import us.hebi.matlab.mat.format.Mat5;
import us.hebi.matlab.mat.format.Mat5File;
import us.hebi.matlab.mat.types.AbstractMatrixBase;
import us.hebi.matlab.mat.types.Array;
import us.hebi.matlab.mat.types.MatFile;
import us.hebi.matlab.mat.types.MatlabType;
import us.hebi.matlab.mat.types.Matrix;
import us.hebi.matlab.mat.types.Source;
import us.hebi.matlab.mat.types.Sources;

/**
 * Matlab file format conversion to Symja
 */
public class Mat5Symja {

  /**
   * A real two-dimensional double or sparse array as a packed matrix.
   *
   * @param input a real array with at least one row and one column
   */
  private static ASTRealMatrix toASTRealMatrix(Matrix input, final int rows, final int cols) {
    RealMatrix realMatrix = new Array2DRowRealMatrix(rows, cols);
    for (int col = 0; col < cols; col++) {
      for (int row = 0; row < rows; row++) {
        realMatrix.setEntry(row, col, input.getDouble(row, col));
      }
    }
    return new ASTRealMatrix(realMatrix, false);
  }

  /**
   * The array as nested lists, or as a packed matrix for a real two-dimensional double or sparse
   * array that is not empty.
   *
   * @return <code>F.NIL</code> for a sparse array that is not two-dimensional
   */
  @AllowNIL
  public static IAST getTensor(AbstractMatrixBase baseMatrix) {
    int[] dimensions = baseMatrix.getDimensions();
    MatlabType type = baseMatrix.getType();
    if (dimensions.length == 2 && !baseMatrix.isComplex() && !baseMatrix.isLogical()
        && (type == MatlabType.Double || type == MatlabType.Sparse)) {
      final int rows = dimensions[0];
      final int cols = dimensions[1];
      if (rows > 0 && cols > 0) {
        return toASTRealMatrix(baseMatrix, rows, cols);
      }
    }
    if (type == MatlabType.Sparse && dimensions.length != 2) {
      return F.NIL;
    }
    int[] indices = new int[dimensions.length];
    final int size = dimensions[0];
    IASTAppendable result = F.ListAlloc(size);
    for (int i = 0; i < size; i++) {
      indices[0] = i;
      getTensorRecursive(baseMatrix, dimensions, indices, 1, result);
    }
    return result;
  }

  private static void getTensorRecursive(AbstractMatrixBase baseMatrix, int[] dimensions,
      int[] indices, int indexCounter, IASTAppendable result) {
    int newCounter = indexCounter + 1;
    if (indexCounter == dimensions.length) {
      IExpr element = getElement(baseMatrix, indices);
      if (element.isPresent()) {
        result.append(element);
      }
      return;
    }
    final int size = dimensions[indexCounter];
    IASTAppendable subRow = F.ListAlloc(size);
    for (int i = 0; i < size; i++) {
      indices[indexCounter] = i;
      getTensorRecursive(baseMatrix, dimensions, indices, newCounter, subRow);
    }
    result.append(subRow);
  }

  /**
   * The element of <code>baseMatrix</code> at <code>indices</code>: a boolean for a logical array,
   * an exact integer for the integer classes and a machine number for double and single. The
   * elements of a complex array are complex numbers, also those whose imaginary part is zero.
   *
   * @return <code>F.NIL</code> for an unsupported MATLAB class
   */
  @AllowNIL
  private static IExpr getElement(AbstractMatrixBase baseMatrix, int[] indices) {
    if (baseMatrix.isLogical()) {
      // MATLAB stores a logical array as uint8 (or sparse) with the logical flag set
      return baseMatrix.getBoolean(indices) ? S.True : S.False;
    }
    final boolean complex = baseMatrix.isComplex();
    MatlabType type = baseMatrix.getType();
    switch (type) {
      case Double:
      case Sparse:
        return complex
            ? F.complexNum(baseMatrix.getDouble(indices), baseMatrix.getImaginaryDouble(indices))
            : F.num(baseMatrix.getDouble(indices));
      case Single:
        return complex
            ? F.complexNum(baseMatrix.getFloat(indices), baseMatrix.getImaginaryFloat(indices))
            : F.num(baseMatrix.getFloat(indices));
      case Int8:
      case UInt8:
      case Int16:
      case UInt16:
      case Int32:
      case UInt32:
      case Int64:
      case UInt64:
        final boolean unsigned64 = type == MatlabType.UInt64;
        IInteger re = toInteger(baseMatrix.getLong(indices), unsigned64);
        if (complex) {
          IInteger im = toInteger(baseMatrix.getImaginaryLong(indices), unsigned64);
          // an exact complex number with imaginary part 0 is the integer itself
          return im.isZero() ? re : F.CC(re, im);
        }
        return re;
      default:
        return F.NIL;
    }
  }

  /**
   * An exact integer from the <code>long</code> MFL returns. MFL already returns the unsigned value
   * for uint8, uint16 and uint32; a uint64 value above <code>Long.MAX_VALUE</code> arrives as a
   * negative <code>long</code>.
   */
  private static IInteger toInteger(long value, boolean unsigned64) {
    if (unsigned64 && value < 0L) {
      return F.ZZ(new BigInteger(Long.toUnsignedString(value)));
    }
    return F.ZZ(value);
  }

  /**
   * The numeric and logical arrays of a MAT 5 file, see {@link #importMAT(InputStream, String,
   * String)} with the default element.
   *
   * @param inputStream the whole file; it is read to its end
   * @param inputName the name of the input, put in front of the message of a thrown
   *        {@link IOException}
   * @return the array if the file holds one, a list of the arrays if it holds several, or
   *         <code>F.NIL</code> if it holds none of a supported class
   * @throws IOException if the stream cannot be read or the file is not a valid MAT 5 file
   */
  @AllowNIL
  public static IExpr importMAT(InputStream inputStream, String inputName) throws IOException {
    return importMAT(inputStream, inputName, "");
  }

  /**
   * The numeric and logical arrays of a MAT 5 file, in file order. Variables of other classes,
   * such as character arrays, structs and cells, are skipped.
   *
   * <ul>
   * <li><code>""</code>: the array if the file holds one, otherwise the list of all arrays. So the
   * result of a file with one three-dimensional array and of a file with several matrices can have
   * the same structure; <code>"Data"</code> and <code>"LabeledData"</code> tell them apart.
   * <li><code>"Data"</code>: the list of all arrays, also for one array
   * <li><code>"LabeledData"</code>: a list of rules <code>"name" -&gt; array</code>
   * <li><code>"Labels"</code>: the list of the variable names
   * </ul>
   *
   * @param inputStream the whole file; it is read to its end
   * @param inputName the name of the input, put in front of the message of a thrown
   *        {@link IOException}
   * @param element one of the elements above
   * @return <code>F.NIL</code> for an unknown element, or for the default element if the file
   *         holds no array of a supported class
   * @throws IOException if the stream cannot be read or the file is not a valid MAT 5 file
   */
  @AllowNIL
  public static IExpr importMAT(InputStream inputStream, String inputName, String element)
      throws IOException {
    if (!element.isEmpty() && !Extension.MAT_ELEMENTS.contains(element)) {
      return F.NIL;
    }
    // available() is only an estimate and one read() may return fewer bytes: read to the end
    final byte[] bytes = inputStream.readAllBytes();
    IASTAppendable labels = F.ListAlloc();
    IASTAppendable data = F.ListAlloc();
    try (Source source = Sources.wrap(ByteBuffer.wrap(bytes))) {
      Mat5File mat = Mat5.newReader(source)//
          .setReducedHeader(false)//
          .readMat();
      for (MatFile.Entry entry : mat.getEntries()) {
        Array value = entry.getValue();
        if (value instanceof AbstractMatrixBase) {
          IExpr tensor = getTensor((AbstractMatrixBase) value);
          if (tensor.isPresent()) {
            labels.append(F.stringx(entry.getName()));
            data.append(tensor);
          }
        }
      }
    } catch (IOException ioe) {
      throw new IOException(inputName + ": " + ioe.getMessage(), ioe);
    }
    switch (element) {
      case "Data":
        return data;
      case "Labels":
        return labels;
      case "LabeledData":
        IASTAppendable rules = F.ListAlloc(data.argSize());
        for (int i = 1; i < data.size(); i++) {
          rules.append(F.Rule(labels.get(i), data.get(i)));
        }
        return rules;
      default:
        if (data.argSize() == 0) {
          return F.NIL;
        }
        return data.argSize() == 1 ? data.arg1() : data;
    }
  }
}
