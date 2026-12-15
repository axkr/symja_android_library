package org.matheclipse.io.convert.matlab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.NotSerializableException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import org.hipparchus.complex.Complex;
import org.hipparchus.complex.ComplexField;
import org.hipparchus.complex.FieldComplex;
import org.hipparchus.fraction.Fraction;
import org.hipparchus.fraction.FractionField;
import org.hipparchus.linear.AnyMatrix;
import org.hipparchus.linear.Array2DRowFieldMatrix;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.OpenMapRealMatrix;
import org.hipparchus.util.Binary64;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import us.hebi.matlab.mat.format.Mat5;
import us.hebi.matlab.mat.types.Sink;
import us.hebi.matlab.mat.types.Sinks;

/** Writes matrices with {@link AnyMatrixWrapper} and reads them back with {@link Mat5Symja}. */
public class AnyMatrixWrapperTest {

  private static String roundTrip(AnyMatrix matrix) throws IOException {
    // the MAT writer needs a seekable sink
    ByteBuffer buffer = ByteBuffer.allocate(4096);
    try (Sink sink = Sinks.wrap(buffer)) {
      Mat5.newMatFile().addArray("m", new AnyMatrixWrapper(matrix)).writeTo(sink);
    }
    byte[] bytes = Arrays.copyOf(buffer.array(), buffer.position());
    // the imported ASTRealMatrix prints one row per line
    return Mat5Symja.importMAT(new ByteArrayInputStream(bytes), "roundTrip").toString()
        .replaceAll("\\s", "");
  }

  /** A matrix with more columns than rows. */
  @Test
  public void testRealMatrixWide() throws IOException {
    ASTRealMatrix matrix =
        new ASTRealMatrix(new double[][] {{1.0, 2.0, 3.0}, {4.0, 5.0, 6.0}}, false);
    assertEquals("{{1.0,2.0,3.0},{4.0,5.0,6.0}}", roundTrip(matrix));
  }

  /** A matrix with more rows than columns. */
  @Test
  public void testRealMatrixTall() throws IOException {
    ASTRealMatrix matrix =
        new ASTRealMatrix(new double[][] {{-1.5, 0.25}, {7.0, 8.0}, {9.0, -10.0}}, false);
    assertEquals("{{-1.5,0.25},{7.0,8.0},{9.0,-10.0}}", roundTrip(matrix));
  }

  /** A list of lists with exact entries is written as doubles. */
  @Test
  public void testListMatrix() throws IOException {
    assertEquals("{{1.0,0.5},{2.0,-3.0},{4.0,6.0}}", roundTrip(
        F.List(F.List(F.C1, F.C1D2), F.List(F.C2, F.CN3), F.List(F.C4, F.ZZ(6)))));
  }

  /** A Hipparchus real matrix that is not an ASTRealMatrix. */
  @Test
  public void testHipparchusRealMatrix() throws IOException {
    Array2DRowRealMatrix matrix =
        new Array2DRowRealMatrix(new double[][] {{1.0, 2.0, 3.0}, {4.0, 5.0, 6.0}});
    assertEquals("{{1.0,2.0,3.0},{4.0,5.0,6.0}}", roundTrip(matrix));
  }

  /** A sparse Hipparchus matrix is written with its zeros. */
  @Test
  public void testSparseRealMatrix() throws IOException {
    OpenMapRealMatrix matrix = new OpenMapRealMatrix(2, 3);
    matrix.setEntry(0, 2, 2.5);
    matrix.setEntry(1, 0, -1.0);
    assertEquals("{{0.0,0.0,2.5},{-1.0,0.0,0.0}}", roundTrip(matrix));
  }

  /** A matrix of Hipparchus complex numbers is written as a complex array. */
  @Test
  public void testComplexFieldMatrix() throws IOException {
    Array2DRowFieldMatrix<Complex> matrix = new Array2DRowFieldMatrix<>(ComplexField.getInstance(),
        new Complex[][] {{new Complex(1.0, 2.0), new Complex(3.0)},
            {new Complex(0.0, -0.5), new Complex(4.0, -1.5)}, {Complex.ZERO, Complex.I}});
    assertEquals("{{1.0+I*2.0,3.0},{I*(-0.5),4.0+I*(-1.5)},{0.0,I*1.0}}", roundTrip(matrix));
  }

  /** A field matrix of exact fractions is written as doubles. */
  @Test
  public void testFractionFieldMatrix() throws IOException {
    Array2DRowFieldMatrix<Fraction> matrix = new Array2DRowFieldMatrix<>(
        FractionField.getInstance(), new Fraction[][] {{new Fraction(1, 2), new Fraction(-3, 4)}});
    assertEquals("{{0.5,-0.75}}", roundTrip(matrix));
  }

  /** A list of lists with a complex entry is written as a complex array. */
  @Test
  public void testComplexListMatrix() throws IOException {
    assertEquals("{{1.0+I*2.0,3.0},{-0.5,I*1.0}}", roundTrip(
        F.List(F.List(F.CC(1, 1, 2, 1), F.C3), F.List(F.CN1D2, F.CI))));
  }

  /** An entry without a numeric value cannot be written. */
  @Test
  public void testSymbolicEntry() {
    assertThrows(NotSerializableException.class,
        () -> new AnyMatrixWrapper(F.List(F.List(F.C1, F.x))));
  }

  /** A list that is not a matrix cannot be written. */
  @Test
  public void testRaggedList() {
    assertThrows(NotSerializableException.class,
        () -> new AnyMatrixWrapper(F.List(F.List(F.C1, F.C2), F.List(F.C3))));
  }

  /** An unknown matrix class cannot be written. */
  @Test
  public void testUnsupportedType() {
    AnyMatrix unknown = new AnyMatrix() {
      @Override
      public boolean isSquare() {
        return true;
      }

      @Override
      public int getRowDimension() {
        return 1;
      }

      @Override
      public int getColumnDimension() {
        return 1;
      }
    };
    assertThrows(NotSerializableException.class, () -> new AnyMatrixWrapper(unknown));
  }

  /** Wrappers are equal if their matrices are. */
  @Test
  public void testEquals() throws IOException {
    AnyMatrixWrapper a = new AnyMatrixWrapper(F.List(F.List(F.C1, F.C2)));
    AnyMatrixWrapper b = new AnyMatrixWrapper(F.List(F.List(F.C1, F.C2)));
    AnyMatrixWrapper c = new AnyMatrixWrapper(F.List(F.List(F.C1, F.C3)));
    assertEquals(a, b);
    assertEquals(a.hashCode(), b.hashCode());
    assertNotEquals(a, c);
  }

  /** Infinity, -Infinity, Indeterminate and a machine NaN are real values of a real array. */
  @Test
  public void testNonFiniteEntries() throws IOException {
    AnyMatrix matrix = F.List(F.List(F.C1, F.CInfinity, F.CNInfinity),
        F.List(S.Indeterminate, F.num(Double.NaN), F.C2));
    assertFalse(new AnyMatrixWrapper(matrix).isComplex());
    assertEquals("{{1.0,Infinity,-Infinity},{NaN,NaN,2.0}}", roundTrip(matrix));
  }

  /** Infinity next to a complex entry keeps the array complex. */
  @Test
  public void testInfinityInComplexMatrix() throws IOException {
    AnyMatrix matrix = F.List(F.List(F.CInfinity, F.CI));
    assertTrue(new AnyMatrixWrapper(matrix).isComplex());
  }

  /** A matrix of Hipparchus field complex numbers keeps its imaginary parts. */
  @Test
  public void testFieldComplexMatrix() throws IOException {
    FieldComplex<Binary64> a = new FieldComplex<>(new Binary64(1.0), new Binary64(2.0));
    FieldComplex<Binary64> b = new FieldComplex<>(new Binary64(-3.0), new Binary64(0.0));
    @SuppressWarnings("unchecked")
    FieldComplex<Binary64>[][] data = new FieldComplex[][] {{a, b}};
    assertEquals("{{1.0+I*2.0,-3.0}}", roundTrip(MatrixUtils.createFieldMatrix(data)));
  }

  /** The empty list is the 0x0 matrix, a list of empty lists has no columns. */
  @Test
  public void testEmptyList() throws IOException {
    assertEquals("{}", roundTrip(F.List()));
    assertEquals("{{},{}}", roundTrip(F.List(F.List(), F.List())));
  }

  /** The wrapper compares the data it writes, taken when it was created. */
  @Test
  public void testEqualsUsesWrittenData() throws IOException {
    Array2DRowRealMatrix matrix = new Array2DRowRealMatrix(new double[][] {{1.0, 2.0}});
    AnyMatrixWrapper before = new AnyMatrixWrapper(matrix);
    matrix.setEntry(0, 1, 5.0);
    AnyMatrixWrapper after = new AnyMatrixWrapper(matrix);
    assertNotEquals(before, after);
    assertEquals(after, new AnyMatrixWrapper(F.List(F.List(F.C1, F.C5))));
  }
}
