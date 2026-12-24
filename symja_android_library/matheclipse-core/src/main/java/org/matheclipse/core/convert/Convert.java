package org.matheclipse.core.convert;

import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.io.StringReader;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVFormat.Builder;
import org.apache.commons.csv.CSVRecord;
import org.hipparchus.analysis.polynomials.PolynomialFunction;
import org.hipparchus.FieldElement;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.Array2DRowFieldMatrix;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayFieldVector;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.FieldVector;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.Parser;
import org.matheclipse.parser.client.ast.ASTNode;

/** Conversions between an IExpr object and misc other object class types */
public class Convert {

  /**
   * Converts an {@link ApcomplexField} {@link FieldMatrix} to the list expression representation.
   *
   * @param matrix
   * @return {@code F.NIL} if no conversion was possible
   */
  public static IASTAppendable apcomplexMatrix2List(final FieldMatrix<ApcomplexField> matrix) {
    return apcomplexMatrix2List(matrix, true);
  }


  /**
   * Converts an {@link ApcomplexField} {@link FieldMatrix} to the list expression representation.
   *
   * @param matrix
   * @param matrixFormat if {@code true} the IS_MATRIX flag is set on the result
   * @return {@code F.NIL} if no conversion was possible
   */
  // CPD-OFF Apcomplex and Apfloat matrix type specialisations
  public static IASTAppendable apcomplexMatrix2List(final FieldMatrix<ApcomplexField> matrix,
      boolean matrixFormat) {
    if (matrix == null) {
      return F.NIL;
    }
    final int rowSize = matrix.getRowDimension();
    final int colSize = matrix.getColumnDimension();

    final IASTAppendable out = F.mapRange(0, rowSize, i -> F.mapRange(0, colSize, j -> {
      return matrix.getEntry(i, j).getApcomplexNum();
      // CPD-ON
    }));
    if (matrixFormat) {
      // because the rows can contain sub lists the IAST.IS_MATRIX flag cannot be set directly.
      // isMatrix() must be used!
      out.isMatrix(true);
    }
    return out;
  }

  /**
   * Converts an array of {@link ApcomplexField} values to an {@link IAST} list.
   *
   * @param vector the array of values
   * @return {@code F.NIL} if {@code vector} is {@code null}
   */
  public static IASTAppendable apcomplexValues2List(final ApcomplexField[] vector) {
    return apcomplexValues2List(vector, true);
  }

  /**
   * Converts an array of {@link ApcomplexField} values to an {@link IAST} list.
   *
   * @param vector the array of values
   * @param vectorFormat if {@code true} the IS_VECTOR flag is set on the result
   * @return {@code F.NIL} if {@code vector} is {@code null}
   */
  public static IASTAppendable apcomplexValues2List(final ApcomplexField[] vector,
      boolean vectorFormat) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.length;
    final IASTAppendable out = F.mapRange(0, rowSize, i -> {
      return vector[i].getApcomplexNum();
    });
    if (vectorFormat) {
      out.addFlag(Flag.IS_VECTOR);
    }
    return out;
  }

  /**
   * Converts an {@link ApcomplexField} {@link FieldVector} to an {@link IAST} list.
   *
   * @param vector
   * @return {@code F.NIL} if no conversion was possible
   */
  public static IASTAppendable apcomplexVector2List(final FieldVector<ApcomplexField> vector) {
    return apcomplexVector2List(vector, true);
  }

  /**
   * Converts an {@link ApcomplexField} {@link FieldVector} to an {@link IAST} list.
   *
   * @param vector
   * @param vectorFormat if {@code true} the IS_VECTOR flag is set on the result
   * @return {@code F.NIL} if no conversion was possible
   */
  public static IASTAppendable apcomplexVector2List(final FieldVector<ApcomplexField> vector,
      boolean vectorFormat) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.getDimension();
    final IASTAppendable out = F.mapRange(0, rowSize, i -> {
      return vector.getEntry(i).getApcomplexNum();
    });
    if (vectorFormat) {
      out.addFlag(Flag.IS_VECTOR);
    }
    return out;
  }

  /**
   * Converts a complex FieldMatrix to the list expression representation.
   *
   * @param matrix
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable apfloatMatrix2List(final FieldMatrix<ApfloatField> matrix) {
    return apfloatMatrix2List(matrix, true);
  }

  // CPD-OFF Apcomplex and Apfloat matrix type specialisations
  public static IASTAppendable apfloatMatrix2List(final FieldMatrix<ApfloatField> matrix,
      boolean matrixFormat) {
    if (matrix == null) {
      return F.NIL;
    }
    final int rowSize = matrix.getRowDimension();
    final int colSize = matrix.getColumnDimension();

    final IASTAppendable out = F.mapRange(0, rowSize, i -> F.mapRange(0, colSize, j -> {
      return matrix.getEntry(i, j).getApfloatNum();
      // CPD-ON
    }));
    if (matrixFormat) {
      // because the rows can contain sub lists the IAST.IS_MATRIX flag cannot be set directly.
      // isMatrix() must be used!
      out.isMatrix(true);
    }
    return out;
  }

  /**
   * Convert an array of {@link Complex} values to an {@link IAST} list.
   * 
   */
  public static IASTAppendable apfloatValues2List(final ApfloatField[] vector) {
    return apfloatValues2List(vector, true);
  }

  /**
   * Convert an array of {@link Complex} values to an {@link IAST} list.
   * 
   * @param vectorFormat set flag for isVector() method
   */
  public static IASTAppendable apfloatValues2List(final ApfloatField[] vector,
      boolean vectorFormat) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.length;
    final IASTAppendable out = F.mapRange(0, rowSize, i -> {
      return vector[i].getApfloatNum();
    });
    if (vectorFormat) {
      out.addFlag(Flag.IS_VECTOR);
    }
    return out;
  }

  /**
   * Convert a {@link FieldVector} to an {@link IAST} list.
   *
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable apfloatVector2List(final FieldVector<ApfloatField> vector) {
    return apfloatVector2List(vector, true);
  }

  /**
   * Convert a {@link FieldVector} to an {@link IAST} list.
   *
   * @param vectorFormat set flag for isVector() method
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable apfloatVector2List(final FieldVector<ApfloatField> vector,
      boolean vectorFormat) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.getDimension();
    final IASTAppendable out = F.mapRange(0, rowSize, i -> {
      ApfloatField cmp = vector.getEntry(i);
      return F.num(cmp.getApfloat());

    });
    if (vectorFormat) {
      out.addFlag(Flag.IS_VECTOR);
    }
    return out;
  }

  public static IASTAppendable assoc2List(final IAssociation vector) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.isAssociationVector();
    if (rowSize < 0) {
      return F.NIL;
    }
    return F.mapRange(1, rowSize + 1, i -> vector.get(i));
  }

  public static FieldMatrix<IExpr> augmentedFieldMatrix(final FieldMatrix<IExpr> listMatrix,
      final FieldVector<IExpr> listVector) throws ClassCastException, IndexOutOfBoundsException {
    if (listMatrix == null || listVector == null) {
      return null;
    }
    int matrixRows = listMatrix.getRowDimension();
    int matrixColumns = listMatrix.getColumnDimension();
    int vectorDimension = listVector.getDimension();
    if (matrixRows != vectorDimension) {
      return null;
    }

    if (matrixColumns == 0) {
      // special case 0-Matrix
      IExpr[][] array = new IExpr[0][0];
      return new Array2DRowFieldMatrix<IExpr>(array, false);
    }

    final IExpr[][] elements = new IExpr[matrixRows][matrixColumns + 1];
    for (int i = 0; i < matrixRows; i++) {
      for (int j = 0; j < matrixColumns; j++) {
        elements[i][j] = listMatrix.getEntry(i, j);
      }
      elements[i][matrixColumns] = listVector.getEntry(i);
    }
    return new Array2DRowFieldMatrix<IExpr>(elements, false);
  }

  public static int[] checkNonEmptyRectangularMatrix(ISymbol symbol, IExpr arg1) {
    int[] dim = arg1.isMatrix();
    if (dim == null || dim[1] == 0) {
      if (arg1.isListOrAssociation() || arg1.isSparseArray()) {
        if (arg1.isAST()) {
          ((IAST) arg1).resetFlags();
        }
        // Argument `1` at position `2` is not a non-empty rectangular matrix.
        Errors.printMessage(symbol, "matrix", F.list(arg1, F.C1));
      }
      return null;
    }
    return dim;
  }

  public static int[] checkNonEmptySquareMatrix(ISymbol symbol, IExpr arg1) {
    int[] dim = arg1.isMatrix();
    if (dim == null || dim[0] != dim[1] || dim[1] == 0) {
      if (arg1.isListOrAssociation() || arg1.isSparseArray()) {
        if (arg1.isAST()) {
          ((IAST) arg1).resetFlags();
        }
        // Argument `1` at position `2` is not a non-empty square matrix.
        Errors.printMessage(symbol, "matsq", F.list(arg1, F.C1));
        return null;
      }
    }
    return dim;
  }

  /**
   * Converts a complex FieldMatrix to the list expression representation.
   *
   * @param matrix
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable complexMatrix2List(final FieldMatrix<Complex> matrix) {
    return complexMatrix2List(matrix, true);
  }


  public static IASTAppendable complexMatrix2List(final FieldMatrix<Complex> matrix,
      boolean matrixFormat) {
    if (matrix == null) {
      return F.NIL;
    }
    final int rowSize = matrix.getRowDimension();
    final int colSize = matrix.getColumnDimension();

    final IASTAppendable out = F.mapRange(0, rowSize, i -> F.mapRange(0, colSize, j -> {
      Complex entry = matrix.getEntry(i, j);
      if (entry.isReal()) {
        return F.num(entry.getRealPart());
      }
      return F.complexNum(entry);
    }));
    if (matrixFormat) {
      // because the rows can contain sub lists the IAST.IS_MATRIX flag cannot be set directly.
      // isMatrix() must be used!
      out.isMatrix(true);
    }
    return out;
  }

  /**
   * Convert an array of {@link Complex} values to an {@link IAST} list.
   * 
   */
  public static IASTAppendable complexValues2List(final Complex[] vector) {
    return complexValues2List(vector, true);
  }

  /**
   * Convert an array of {@link Complex} values to an {@link IAST} list.
   * 
   * @param vectorFormat set flag for isVector() method
   */
  public static IASTAppendable complexValues2List(final Complex[] vector, boolean vectorFormat) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.length;
    final IASTAppendable out = F.mapRange(0, rowSize, i -> {
      Complex cmp = vector[i];
      if (cmp.isReal()) {
        return F.num(cmp.getReal());
      }
      return F.complexNum(cmp);
    });
    if (vectorFormat) {
      out.addFlag(Flag.IS_VECTOR);
    }
    return out;
  }

  /**
   * Convert a {@link FieldVector} to an {@link IAST} list.
   *
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable complexVector2List(final FieldVector<Complex> vector) {
    return complexVector2List(vector, true);
  }

  /**
   * Convert a {@link FieldVector} to an {@link IAST} list.
   *
   * @param vectorFormat set flag for isVector() method
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable complexVector2List(final FieldVector<Complex> vector,
      boolean vectorFormat) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.getDimension();
    final IASTAppendable out = F.mapRange(0, rowSize, i -> {
      Complex cmp = vector.getEntry(i);
      if (cmp.isReal()) {
        return F.num(cmp.getReal());
      }
      return F.complexNum(cmp);
    });
    if (vectorFormat) {
      out.addFlag(Flag.IS_VECTOR);
    }
    return out;
  }

  public static IAST fromCSV(Reader reader) throws IOException {
    EvalEngine engine = EvalEngine.get();
    AST2Expr ast2Expr = new AST2Expr(engine.isRelaxedSyntax(), engine);
    final Parser parser = new Parser(engine.isRelaxedSyntax(), true);

    CSVFormat csvFormat = Builder.create()//
        .setDelimiter(',') //
        .setQuote('"') //
        .get();
    // CSVFormat.RFC4180.withDelimiter(',');
    return csvRecords2List(csvFormat.parse(reader), parser, ast2Expr);
  }

  /**
   * Read a text in the format <code>"Table"</code> as a list of rows. The cells are separated by tabs,
   * as <code>Export</code> writes them, or by commas if more lines separate cells by commas than by
   * tabs. A separator inside the brackets or the string of a cell, like the comma of
   * <code>f(a,b)</code>, doesn't separate cells. Blank lines are skipped.
   *
   * @param reader the text
   * @return the list of rows
   */
  public static IAST fromTable(Reader reader) throws IOException {
    StringWriter buffer = new StringWriter();
    reader.transferTo(buffer);
    String text = buffer.toString();
    int tabLines = 0;
    int commaLines = 0;
    for (String line : text.split("\\R")) {
      if (hasSeparatorOutside(line, '\t')) {
        tabLines++;
      }
      if (hasSeparatorOutside(line, ',')) {
        commaLines++;
      }
    }
    final char delimiter = tabLines > 0 && tabLines >= commaLines ? '\t' : ',';
    CSVFormat format = CSVFormat.RFC4180.builder().setDelimiter(delimiter) //
        .setIgnoreEmptyLines(true) //
        .get();
    EvalEngine engine = EvalEngine.get();
    final Parser parser = new Parser(engine.isRelaxedSyntax(), true);
    final AST2Expr ast2Expr = new AST2Expr(engine.isRelaxedSyntax(), engine);
    IASTAppendable rowList = F.ListAlloc(256);
    for (CSVRecord record : format.parse(new StringReader(text))) {
      IASTAppendable columnList = F.ListAlloc(record.size());
      StringBuilder cell = null;
      for (String field : record) {
        if (cell == null) {
          cell = new StringBuilder(field);
        } else {
          // the field continues a cell whose brackets are still open
          cell.append(delimiter).append(field);
        }
        if (bracketDepth(cell) <= 0) {
          columnList.append(ast2Expr.convert(parser.parse(cell.toString())));
          cell = null;
        }
      }
      if (cell != null) {
        columnList.append(ast2Expr.convert(parser.parse(cell.toString())));
      }
      rowList.append(columnList);
    }
    return rowList;
  }

  /** Test if <code>line</code> has the separator outside of brackets and strings. */
  private static boolean hasSeparatorOutside(String line, char separator) {
    int depth = 0;
    boolean inString = false;
    for (int i = 0; i < line.length(); i++) {
      char ch = line.charAt(i);
      if (ch == '"') {
        inString = !inString;
      } else if (!inString) {
        if (ch == '(' || ch == '[' || ch == '{') {
          depth++;
        } else if (ch == ')' || ch == ']' || ch == '}') {
          depth--;
        } else if (ch == separator && depth <= 0) {
          return true;
        }
      }
    }
    return false;
  }

  /** The number of brackets which are open at the end of <code>text</code>, outside of strings. */
  private static int bracketDepth(CharSequence text) {
    int depth = 0;
    boolean inString = false;
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if (ch == '"') {
        inString = !inString;
      } else if (!inString) {
        if (ch == '(' || ch == '[' || ch == '{') {
          depth++;
        } else if (ch == ')' || ch == ']' || ch == '}') {
          depth--;
        }
      }
    }
    return depth;
  }

  /**
   * Convert CSV records into a list of rows. Every field is parsed as an expression.
   *
   * @param records the CSV records
   * @param parser the parser for the fields
   * @param ast2Expr the converter from the parsed fields to expressions
   * @return the list of rows
   */
  public static IASTAppendable csvRecords2List(Iterable<CSVRecord> records, Parser parser,
      AST2Expr ast2Expr) {
    IASTAppendable rowList = F.ListAlloc(256);
    for (CSVRecord record : records) {
      IASTAppendable columnList = F.ListAlloc(record.size());
      for (String string : record) {
        final ASTNode node = parser.parse(string);
        IExpr temp = ast2Expr.convert(node);
        columnList.append(temp);
      }
      rowList.append(columnList);
    }
    return rowList;
  }

  public static IAST fromCSV(String fileName) throws IOException {
    FileReader reader = new FileReader(fileName);
    return fromCSV(reader);
  }

  /**
   * Append a String composed of the elements of the {@code vector} joined together with the
   * specified {@code delimiter}.
   *
   * @param vector the vector which should be appended
   * @param builder join the elements as strings
   * @param delimiter the delimiter that separates each element
   */
  public static void joinToString(double[] vector, StringBuilder builder, CharSequence delimiter) {
    final int size = vector.length;
    for (int i = 0; i < size; i++) {
      builder.append(Double.toString(vector[i]));
      if (i < size - 1) {
        builder.append(delimiter);
      }
    }
  }

  /**
   * Returns a {@code FieldMatrix<T>} if possible.
   *
   * @param newArray creates the array of the elements for the given numbers of rows and columns
   * @param element converts an element of the matrix
   * @return {@code null} if the conversion isn't possible.
   */
  private static <T extends FieldElement<T>> FieldMatrix<T> list2FieldMatrix(IExpr expr,
      BiFunction<Integer, Integer, T[][]> newArray, Function<IExpr, T> element)
      throws ClassCastException, IndexOutOfBoundsException {
    if (expr == null) {
      return null;
    }
    int[] dim = expr.isMatrix();
    if (dim == null || dim[0] == 0 || dim[1] == 0) {
      return null;
    }
    if (expr.isSparseArray()) {
      expr = ((ISparseArray) expr).normal(false);
    }
    if (expr.isList()) {
      try {
        IAST list = (IAST) expr;
        final int rowSize = expr.argSize();
        final int colSize = ((IAST) list.arg1()).argSize();
        final T[][] elements = newArray.apply(rowSize, colSize);
        for (int i = 1; i < rowSize + 1; i++) {
          IAST currInRow = (IAST) list.get(i);
          if (currInRow.isVector() < 0 || colSize != currInRow.argSize()) {
            return null;
          }
          for (int j = 1; j < colSize + 1; j++) {
            elements[i - 1][j - 1] = element.apply(currInRow.get(j));
          }
        }
        return new Array2DRowFieldMatrix<T>(elements, false);
      } catch (ValidateException vex) {
        // pass
      }
    }
    return null;
  }

  /**
   * Returns a {@code FieldVector<T>} if possible.
   *
   * @param newArray creates the array of the elements for the given length
   * @param element converts an element of the vector
   * @return {@code null} if the conversion isn't possible.
   */
  private static <T extends FieldElement<T>> FieldVector<T> list2FieldVector(IExpr expr,
      IntFunction<T[]> newArray, Function<IExpr, T> element) throws ClassCastException {
    if (expr == null) {
      return null;
    }
    int dim = expr.isVector();
    if (dim <= 0) {
      return null;
    }
    if (expr.isSparseArray()) {
      expr = ((ISparseArray) expr).normal(false);
    }
    if (expr.isList()) {
      try {
        final int rowSize = expr.argSize();
        IAST list = (IAST) expr;
        final T[] elements = newArray.apply(rowSize);
        for (int i = 0; i < rowSize; i++) {
          elements[i] = element.apply(list.get(i + 1));
        }
        return new ArrayFieldVector<T>(elements, false);
      } catch (ValidateException vex) {
        // pass
      }
    }
    return null;
  }

  /**
   * Returns a {@code FieldMatrix<ApcomplexField>} if possible.
   *
   * @param expr
   * @return {@code null} if the conversion isn't possible.
   * @throws ClassCastException
   * @throws IndexOutOfBoundsException
   */
  public static FieldMatrix<ApcomplexField> list2ApcomplexMatrix(IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    EvalEngine engine = EvalEngine.get();
    return list2FieldMatrix(expr, (rows, columns) -> new ApcomplexField[rows][columns],
        x -> engine.evalApcomplex(x));
  }

  /**
   * Returns a {@code FieldVector<ApcomplexField>} if possible.
   *
   * @param expr
   * @return {@code null} if the conversion isn't possible.
   * @throws ClassCastException
   */
  public static FieldVector<ApcomplexField> list2ApcomplexVector(IExpr expr)
      throws ClassCastException {
    EvalEngine engine = EvalEngine.get();
    return list2FieldVector(expr, ApcomplexField[]::new, x -> engine.evalApcomplex(x));
  }



  /**
   * Returns a <code>FieldMatrix<ApfloatField></code> if possible.
   *
   * @param expr
   * @return <code>null</code> if the conversion isn't possible.
   * @throws ClassCastException
   * @throws IndexOutOfBoundsException
   */
  public static FieldMatrix<ApfloatField> list2ApfloatMatrix(IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    EvalEngine engine = EvalEngine.get();
    return list2FieldMatrix(expr, (rows, columns) -> new ApfloatField[rows][columns],
        x -> engine.evalApfloat(x));
  }

  public static FieldVector<ApfloatField> list2ApfloatVector(IExpr expr) throws ClassCastException {
    EvalEngine engine = EvalEngine.get();
    return list2FieldVector(expr, ApfloatField[]::new, x -> engine.evalApfloat(x));
  }

  /**
   * The elements of a matrix, or <code>null</code> if <code>expr</code> is not a non-empty matrix.
   *
   * @param ifNumericReturnNull return <code>null</code> if all elements are numeric and one of them
   *        is inexact, unless the engine is in arbitrary precision mode
   */
  static IExpr[][] list2Array(final IExpr expr, boolean ifNumericReturnNull)
      throws ClassCastException, IndexOutOfBoundsException {
    if (expr == null) {
      return null;
    }
    int[] dim = expr.isMatrix(false);
    if (dim == null || dim[0] == 0 || dim[1] == 0) {
      return null;
    }
    if (expr.isList()) {
      IAST list = (IAST) expr;
      IAST currInRow = (IAST) list.arg1();
      if (currInRow.isAST0()) {
        // special case 0-Matrix
        IExpr[][] array = new IExpr[0][0];
        return array;
      }
      final int rowSize = expr.argSize();
      final int colSize = currInRow.argSize();
      if (ifNumericReturnNull) {
        boolean hasInexactNumber = false;
        boolean isNoNumericFunction = true;
        for (int i = 1; i < rowSize + 1; i++) {
          currInRow = (IAST) list.get(i);
          if (currInRow.isVector() < 0 || colSize != currInRow.argSize()) {
            return null;
          }
          for (int j = 1; j < colSize + 1; j++) {
            final IExpr arg = currInRow.get(j);
            if (arg.isInexactNumber()) {
              hasInexactNumber = true;
            }
            if (!arg.isNumericFunction()) {
              isNoNumericFunction = false;
              break;
            }
          }
          if (!isNoNumericFunction) {
            break;
          }
        }
        if (hasInexactNumber && isNoNumericFunction) {
          if (!EvalEngine.get().isArbitraryMode()) {
            // if all elements are numeric stop conversion
            return null;
          }
        }
      }
      final IExpr[][] elements = new IExpr[rowSize][colSize];
      for (int i = 1; i < rowSize + 1; i++) {
        currInRow = (IAST) list.get(i);
        if (currInRow.isVector() < 0 || colSize != currInRow.argSize()) {
          return null;
        }
        for (int j = 1; j < colSize + 1; j++) {
          elements[i - 1][j - 1] = currInRow.get(j);
        }
      }
      return elements;
    }
    return null;
  }

  private static BigInteger[][] list2BigIntegerArray(final IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    final IExpr[][] array = list2Array(expr, false);
    if (array == null) {
      return null;
    }
    final BigInteger[][] elements = new BigInteger[array.length][];
    for (int i = 0; i < array.length; i++) {
      final IExpr[] row = array[i];
      elements[i] = new BigInteger[row.length];
      for (int j = 0; j < row.length; j++) {
        if (!(row[j] instanceof IInteger)) {
          return null;
        }
        elements[i][j] = ((IInteger) row[j]).toBigNumerator();
      }
    }
    return elements;
  }

  public static BigInteger[][] list2BigIntegerMatrix(final IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    if (expr == null) {
      return null;
    }
    int[] dim = expr.isMatrix(false);
    if (dim == null || dim[0] == 0 || dim[1] == 0) {
      return null;
    }
    if (expr.isList()) {
      BigInteger[][] elements = list2BigIntegerArray(expr);
      if (elements != null) {
        return elements;
      }
    }
    return null;
  }

  public static Complex[] list2Complex(final IAST vector) throws ClassCastException {
    if (vector == null) {
      return null;
    }
    final Object header = vector.head();
    if (header != S.List) {
      return null;
    }

    final int size = vector.argSize();

    final Complex[] elements = new Complex[size];
    EvalEngine engine = EvalEngine.get();
    for (int i = 0; i < size; i++) {
      IExpr element = vector.get(i + 1);
      elements[i] = engine.evalComplex(element);
    }
    return elements;
  }

  /**
   * Returns a <code>FieldMatrix<Complex></code> if possible.
   *
   * @param expr
   * @return <code>null</code> if the conversion isn't possible.
   * @throws ClassCastException
   * @throws IndexOutOfBoundsException
   */
  public static FieldMatrix<Complex> list2ComplexMatrix(IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    return list2FieldMatrix(expr, (rows, columns) -> new Complex[rows][columns], IExpr::evalfc);
  }

  public static FieldVector<Complex> list2ComplexVector(IExpr expr) throws ClassCastException {
    return list2FieldVector(expr, Complex[]::new, IExpr::evalfc);
  }

  public static List<FieldVector<IExpr>> list2ListOfVectors(final IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    return list2ListOfVectors(expr, false);
  }

  public static List<FieldVector<IExpr>> list2ListOfVectors(final IExpr expr,
      boolean ifNumericReturnNull) throws ClassCastException, IndexOutOfBoundsException {
    if (expr == null) {
      return null;
    }
    int[] dim = expr.isMatrix(false);
    if (dim == null || dim[0] == 0 || dim[1] == 0) {
      return null;
    }
    // if (expr.isSparseArray()) {
    // ISparseArray array = (ISparseArray) expr;
    // return array.toFieldMatrix(false);
    // }
    if (expr.isList()) {
      IExpr[][] elements = list2Array(expr, ifNumericReturnNull);
      if (elements != null) {
        int length = elements.length;
        List<FieldVector<IExpr>> listOfVectors = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
          listOfVectors.add(new ArrayFieldVector<>(elements[i], false));
        }
        return listOfVectors;
      }
    }
    return null;
  }

  public static FieldMatrix<IExpr> list2Matrix(final double[][] expr)
      throws ClassCastException, IndexOutOfBoundsException {
    if (expr == null || expr.length == 0) {
      return null;
    }
    int[] dim = new int[] {expr.length, expr[0].length};
    if (dim[0] == 0 || dim[1] == 0) {
      return null;
    }
    final IExpr[][] elements = new IExpr[dim[0]][dim[1]];
    for (int i = 0; i < dim[0]; i++) {
      for (int j = 0; j < dim[1]; j++) {
        elements[i][j] = F.num(expr[i][j]);
      }
    }

    return new Array2DRowFieldMatrix<IExpr>(elements);
  }

  /**
   * Return the augmented FieldMatrix <code>listMatrix | listVector</code>
   *
   * @param listMatrix
   * @param listVector
   * @throws ClassCastException
   * @throws IndexOutOfBoundsException
   */
  public static FieldMatrix<IExpr> list2Matrix(final IAST listMatrix, final IAST listVector)
      throws ClassCastException, IndexOutOfBoundsException {
    if (listMatrix == null || listVector == null) {
      return null;
    }
    if (!listMatrix.isList() || !listVector.isList()) {
      return null;
    }
    if (listMatrix.size() != listVector.size()) {
      return null;
    }

    IAST currInRow = (IAST) listMatrix.arg1();
    if (currInRow.isAST0()) {
      // special case 0-Matrix
      IExpr[][] array = new IExpr[0][0];
      return new Array2DRowFieldMatrix<IExpr>(array, false);
    }
    final int rowSize = listMatrix.argSize();
    final int colSize = currInRow.argSize();

    final IExpr[][] elements = new IExpr[rowSize][colSize + 1];
    for (int i = 1; i < rowSize + 1; i++) {
      currInRow = (IAST) listMatrix.get(i);
      if (currInRow.head() != S.List || colSize != currInRow.argSize()) {
        return null;
      }
      for (int j = 1; j < colSize + 1; j++) {
        elements[i - 1][j - 1] = currInRow.get(j);
      }
      elements[i - 1][colSize] = listVector.get(i);
    }
    return new Array2DRowFieldMatrix<IExpr>(elements, false);
  }

  /**
   * Returns a <code>FieldMatrix<IExpr></code> if possible.
   *
   * @param expr
   * @return <code>null</code> if the conversion isn't possible.
   * @throws ClassCastException
   * @throws IndexOutOfBoundsException
   */
  public static FieldMatrix<IExpr> list2Matrix(final IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    return list2Matrix(expr, false);
  }

  /**
   * Returns a <code>FieldMatrix<IExpr></code> if possible.
   *
   * @param expr
   * @param ifNumericReturnNull if all elements are numeric stop conversion by returning null
   * @return <code>null</code> if the conversion isn't possible.
   * @throws ClassCastException
   * @throws IndexOutOfBoundsException
   */
  public static FieldMatrix<IExpr> list2Matrix(final IExpr expr, boolean ifNumericReturnNull)
      throws ClassCastException, IndexOutOfBoundsException {
    if (expr == null) {
      return null;
    }
    int[] dim = expr.isMatrix(false);
    if (dim == null || dim[0] == 0 || dim[1] == 0) {
      return null;
    }
    if (expr.isSparseArray()) {
      return ((ISparseArray) expr).toFieldMatrix(false);
    }
    if (expr.isList()) {
      IExpr[][] elements = list2Array(expr, ifNumericReturnNull);
      if (elements != null) {
        return new Array2DRowFieldMatrix<IExpr>(elements, false);
      }
    }
    return null;
  }

  private static IRational[][] list2RationalArray(final IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    final IExpr[][] array = list2Array(expr, false);
    if (array == null) {
      return null;
    }
    final IRational[][] elements = new IRational[array.length][];
    for (int i = 0; i < array.length; i++) {
      final IExpr[] row = array[i];
      elements[i] = new IRational[row.length];
      for (int j = 0; j < row.length; j++) {
        if (!(row[j] instanceof IRational)) {
          return null;
        }
        elements[i][j] = (IRational) row[j];
      }
    }
    return elements;
  }

  public static IRational[][] list2RationalMatrix(final IExpr expr)
      throws ClassCastException, IndexOutOfBoundsException {
    if (expr == null) {
      return null;
    }
    int[] dim = expr.isMatrix(false);
    if (dim == null || dim[0] == 0 || dim[1] == 0) {
      return null;
    }
    if (expr.isList()) {
      IRational[][] elements = list2RationalArray(expr);
      if (elements != null) {
        return elements;
      }
    }
    return null;
  }

  /**
   * Returns a RealMatrix if possible.
   *
   * @param listMatrix
   * @return a RealMatrix or <code>null</code> if the given list is no matrix.
   * @throws ClassCastException
   * @throws IndexOutOfBoundsException
   * @deprecated use {@link IExpr#toRealMatrix()}
   */
  @Deprecated
  public static RealMatrix list2RealMatrix(final IAST listMatrix)
      throws ClassCastException, IndexOutOfBoundsException {
    if (listMatrix == null) {
      return null;
    }
    if (listMatrix instanceof ASTRealMatrix) {
      return ((ASTRealMatrix) listMatrix).getRealMatrix();
    }
    final Object header = listMatrix.head();
    if (header != S.List) {
      return null;
    }

    IAST currInRow = (IAST) listMatrix.arg1();
    if (currInRow.isAST0()) {
      // special case 0-Matrix
      double[][] array = new double[0][0];
      return new Array2DRowRealMatrix(array, false);
    }

    final double[][] elements = listMatrix.toDoubleMatrix(true);
    if (elements == null) {
      return null;
    }
    return new Array2DRowRealMatrix(elements, false);
  }

  /**
   * Returns a RealVector if possible.
   *
   * @param listVector
   * @return a RealVector or <code>null</code> if the given list is no matrix.
   * @throws ClassCastException
   * @throws IndexOutOfBoundsException
   * @deprecated use {@link IExpr#toRealVector()}
   */
  @Deprecated
  public static RealVector list2RealVector(final IAST listVector)
      throws ClassCastException, IndexOutOfBoundsException {
    if (listVector instanceof ASTRealVector) {
      return ((ASTRealVector) listVector).getRealVector();
    }
    final Object header = listVector.head();
    if (header != S.List) {
      return null;
    }

    final double[] elements = listVector.toDoubleVector();
    if (elements == null) {
      return null;
    }
    return new ArrayRealVector(elements, false);
  }

  public static FieldVector<IExpr> list2Vector(final double[] expr) throws ClassCastException {
    if (expr == null) {
      return null;
    }
    int dim = expr.length;
    if (dim <= 0) {
      return null;
    }
    final IExpr[] elements = new IExpr[dim];
    for (int i = 0; i < dim; i++) {
      elements[i] = F.num(expr[i]);
    }
    return new ArrayFieldVector<IExpr>(elements, false);

  }

  /**
   * Returns a FieldVector if possible.
   *
   * @param expr
   * @return <code>null</code> if the conversion isn't possible.
   * @throws ClassCastException
   */
  public static FieldVector<IExpr> list2Vector(final IExpr expr) throws ClassCastException {
    if (expr == null) {
      return null;
    }
    int dim = expr.isVector();
    if (dim <= 0) {
      return null;
    }
    if (expr.isSparseArray()) {
      ISparseArray array = (ISparseArray) expr;
      return array.toFieldVector(false);
    }
    if (expr.isList()) {
      final int rowSize = expr.argSize();
      IAST list = (IAST) expr;
      final IExpr[] elements = new IExpr[rowSize];
      for (int i = 0; i < rowSize; i++) {
        elements[i] = list.get(i + 1);
      }
      return new ArrayFieldVector<IExpr>(elements, false);
    }
    return null;
  }

  /**
   * Converts a FieldMatrix to the list expression representation.
   *
   * @param listOfVectors
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable listOfVectors2ListOfLists(
      final List<FieldVector<IExpr>> listOfVectors) {
    if (listOfVectors == null) {
      return F.NIL;
    }
    final int rowSize = listOfVectors.size();
    if (rowSize <= 0) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(rowSize);
    for (int i = 0; i < rowSize; i++) {
      FieldVector<IExpr> fieldVector = listOfVectors.get(i);
      int colSize = fieldVector.getDimension();
      IASTAppendable currOutRow = F.ListAlloc(colSize);
      result.append(currOutRow);
      for (int j = 0; j < colSize; j++) {
        currOutRow.append(fieldVector.getEntry(j));
      }
    }
    return result;
  }

  /**
   * Converts a FieldMatrix to the sparse array or list expression representation.
   *
   * @param matrix
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IExpr matrix2Expr(final FieldMatrix<IExpr> matrix) {
    if (matrix instanceof SparseArrayExpr.SparseExprMatrix) {
      return ((SparseArrayExpr.SparseExprMatrix) matrix).getSparseArray();
    }
    return matrix2List(matrix);
  }

  /**
   * Converts a FieldMatrix to the list expression representation.
   *
   * @param matrix
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable matrix2List(final FieldMatrix<IExpr> matrix) {
    return matrix2List(matrix, true);
  }

  /**
   * Converts a FieldMatrix to the list expression representation.
   *
   * @param matrix
   * @param matrixFormat if <code>true</code> use matrix formatting in printing
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable matrix2List(final FieldMatrix<IExpr> matrix, boolean matrixFormat) {
    if (matrix == null) {
      return F.NIL;
    }
    final int rowSize = matrix.getRowDimension();
    final int colSize = matrix.getColumnDimension();

    final IASTAppendable result =
        F.mapRange(0, rowSize, i -> F.mapRange(0, colSize, j -> matrix.getEntry(i, j)));
    if (matrixFormat) {
      // because the rows can contain sub lists the IAST.IS_MATRIX flag cannot be set directly.
      // isMatrix() must be used!
      result.isMatrix(true);
    }
    return result;
  }

  /**
   * Converts a FieldMatrix to the list expression representation.
   *
   * @param matrix
   * @return <code>F.NIL</code> if no conversion was possible
   */
  /**
   * Largest matrix dimension for which {@link #simplifyMatrixEntries(IExpr, EvalEngine)} does any
   * work. {@link S#Simplify} searches over rewrites of an expression, so it is only affordable for
   * the small results of the functions that ask for it.
   */
  private static final int SIMPLIFY_MAX_DIMENSION = 5;

  /**
   * Largest entry, in leaves, that {@link #simplifyMatrixEntries(IExpr, EvalEngine)} will hand to
   * {@link S#Simplify}. This is a runaway guard, not a policy: the largest entry any current caller
   * produces is the 187-leaf general symbolic <code>MatrixLog({{a,b},{c,d}})</code>, so nothing
   * reaches this bound today.
   */
  private static final int SIMPLIFY_MAX_LEAFCOUNT = 1000;

  /**
   * Apply {@link S#Simplify} to every <code>Plus</code>, <code>Times</code> or <code>Power</code>
   * entry of a small symbolic matrix.
   *
   * <p>
   * This is <b>not</b> a general post-processing step, and must not be called from a conversion
   * routine. It exists for the few functions which assemble their result entry by entry from the
   * raw field operations of an elimination or an eigen decomposition, and therefore hand back
   * correct but badly shaped entries: an unrationalized denominator such as
   * <code>-24/(-33-9*Sqrt(33))</code>, an uncancelled numeric factor, or a pair of complex
   * logarithms that is really <code>-Pi/4</code>. The real fix is to normalize where those entries
   * are built; until then those functions call this explicitly, so that the cost and the changed
   * output are visible at the call site instead of happening silently to every matrix.
   *
   * @param matrix a list of lists; anything else is returned unchanged
   * @param engine the evaluation engine
   * @return the matrix with simplified entries, or <code>matrix</code> itself if nothing changed,
   *         the engine is in numeric mode, or the matrix is too large
   */
  public static IExpr simplifyMatrixEntries(IExpr matrix, EvalEngine engine) {
    if (engine.isNumericMode() || !matrix.isListOfLists()) {
      return matrix;
    }
    final IAST list = (IAST) matrix;
    final int rows = list.argSize();
    if (rows == 0 || rows >= SIMPLIFY_MAX_DIMENSION) {
      return matrix;
    }
    IASTMutable result = F.NIL;
    for (int i = 1; i <= rows; i++) {
      final IAST row = (IAST) list.get(i);
      if (row.argSize() >= SIMPLIFY_MAX_DIMENSION) {
        return matrix;
      }
      IASTMutable simplifiedRow = F.NIL;
      for (int j = 1; j < row.size(); j++) {
        final IExpr value = row.get(j);
        if (value.isPlusTimesPower() && value.leafCount() <= SIMPLIFY_MAX_LEAFCOUNT) {
          final IExpr simplified = engine.evalQuiet(F.Simplify(value));
          if (!simplified.equals(value)) {
            if (simplifiedRow.isNIL()) {
              simplifiedRow = row.copy();
            }
            simplifiedRow.set(j, simplified);
          }
        }
      }
      if (simplifiedRow.isPresent()) {
        if (result.isNIL()) {
          result = list.copy();
        }
        result.set(i, simplifiedRow);
      }
    }
    if (result.isNIL()) {
      return matrix;
    }
    // `copy()` does not carry the eval flags over, and without IS_MATRIX the printer stops putting
    // one row per line. Because the rows can contain sub lists the flag cannot be set directly.
    result.isMatrix(true);
    return result;
  }

  public static IASTAppendable matrix2List(final RealMatrix matrix) {
    return matrix2List(matrix, true);
  }

  /**
   * Converts a FieldMatrix to the list expression representation.
   *
   * @param matrix
   * @param matrixFormat if <code>true</code> use matrix formatting in printing
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable matrix2List(final RealMatrix matrix, boolean matrixFormat) {
    if (matrix == null) {
      return F.NIL;
    }
    final int rowSize = matrix.getRowDimension();
    final int colSize = matrix.getColumnDimension();

    final IASTAppendable result =
        F.mapRange(0, rowSize, i -> F.mapRange(0, colSize, j -> F.num(matrix.getEntry(i, j))));
    if (matrixFormat) {
      // because the rows can contain sub lists the IAST.IS_MATRIX flag cannot be set directly.
      // isMatrix() must be used!
      result.isMatrix(true);
    }
    return result;
  }

  /**
   * Converts an array of coefficients into the (polynomial) expression representation.
   *
   * @param coefficients the coefficients of the polynomial function
   * @param variable the name of the polynomial functions variable
   */
  public static IExpr polynomialFunction2Expr(double[] coefficients, IExpr variable) {
    if (coefficients[0] == 0.0) {
      if (coefficients.length == 1) {
        return F.C0;
      }
    }
    return F.mapRange(S.Plus, 0, coefficients.length, i -> {
      if (i == 0) {
        return F.num(coefficients[0]);
      } else if (coefficients[i] != 0) {
        return F.Times(F.num(coefficients[i]), F.Power(variable, F.ZZ(i)));
      }
      return F.NIL;
    });
  }

  /**
   * Converts a PolynomialFunction to the (polynomial) expression representation.
   *
   * @param pf the polynomial function
   * @param sym the name of the polynomial functions variable
   */
  public static IExpr polynomialFunction2Expr(final PolynomialFunction pf, ISymbol sym) {
    double[] coefficients = pf.getCoefficients();

    return polynomialFunction2Expr(coefficients, sym);
  }

  /**
   * Converts a RealMatrix to the list expression representation.
   *
   * @param matrix
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTMutable realMatrix2List(final RealMatrix matrix) {
    if (matrix == null) {
      return F.NIL;
    }
    return new ASTRealMatrix(matrix, false);
  }

  /**
   * Converts a RealVector to the list expression representation.
   *
   * @param vector
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTMutable realVectors2List(final RealVector vector) {
    if (vector == null) {
      return F.NIL;
    }
    return new ASTRealVector(vector, false);
  }

  /**
   * Convert rules of the form <code>x-&gt;y</code> or <code>{a-&gt;b, c-&gt;d}</code> into <code>
   * java.util.Map</code>.
   *
   * @param astRules rules of the form <code>x-&gt;y</code> or <code>{a-&gt;b, c-&gt;d}</code>
   * @return <code>F.NIL</code> if no substitution of a (sub-)expression was possible.
   */
  public static Map<IExpr, IExpr> rules2Map(IAST astRules) {
    final Map<IExpr, IExpr> map = new HashMap<IExpr, IExpr>();
    IAST rule;
    if (astRules.isListOfLists()) {
      // {{a->b,...},{...}....}
      // what to do in this case?
    } else if (astRules.isList()) {
      // {a->b, c->d, ...}
      if (astRules.size() > 1) {
        // assuming multiple rules in a list
        for (final IExpr expr : astRules) {
          if (expr.isRuleAST()) {
            rule = (IAST) expr;
            map.put(rule.arg1(), rule.arg2());
          }
        }
      }
    } else if (astRules.isRuleAST()) {
      // a->b
      rule = astRules;
      map.put(rule.arg1(), rule.arg2());
    }
    return map;
  }

  /**
   * Convert the <code>RGBColor(r,g,b)</code> or <code>GrayLevel(g)</code> to a
   * <code>org.matheclipse.core.convert.RGBColor</code>
   *
   * @param rgbColorAST
   * @return <code>null</code> if the conversion is not possible
   */
  public static RGBColor toAWTColor(IExpr rgbColorAST) {
    return toAWTColorDefault(rgbColorAST, null);
  }

  public static RGBColor toAWTColorDefault(IAST rgbColor) {
    return toAWTColorDefault(rgbColor, RGBColor.BLACK);
  }

  public static RGBColor toAWTColorDefault(IExpr rgbColorAST, RGBColor defaultColor) {
    if (rgbColorAST.isAST(S.RGBColor, 4, 5)) {
      IAST rgbColor = (IAST) rgbColorAST;
      double red = rgbColor.arg1().evalfNaN();
      double green = rgbColor.arg2().evalfNaN();
      double blue = rgbColor.arg3().evalfNaN();
      if (!Double.isNaN(red) && !Double.isNaN(green) && !Double.isNaN(blue)) {
        return new RGBColor((float) red, (float) green, (float) blue);
      }
    } else if (rgbColorAST.isAST(S.GrayLevel, 2, 3)) {
      // a grey level like the values of Black, Gray and White
      double level = rgbColorAST.first().evalfNaN();
      if (!Double.isNaN(level)) {
        return new RGBColor((float) level, (float) level, (float) level);
      }
    }
    return defaultColor;
  }

  /**
   * Whether a machine number, or every entry of a vector or matrix of machine numbers, is finite.
   * A double fast path whose result isn't finite overflowed in an intermediate step; the
   * arithmetic of the expressions carries such a value over to arbitrary precision instead.
   *
   * @param result the result of a double computation, wrapped as a number, vector or matrix
   * @return <code>false</code> if a value is infinite or not a number
   */
  public static boolean isFiniteResult(final IExpr result) {
    if (result instanceof INum) {
      return Double.isFinite(((INum) result).doubleValue());
    }
    if (result instanceof IComplexNum) {
      IComplexNum c = (IComplexNum) result;
      return Double.isFinite(c.reDoubleValue()) && Double.isFinite(c.imDoubleValue());
    }
    if (result.isRealVector()) {
      double[] vector = result.toDoubleVector();
      if (vector != null) {
        for (double d : vector) {
          if (!Double.isFinite(d)) {
            return false;
          }
        }
      }
      return true;
    }
    if (result.isRealMatrix()) {
      double[][] matrix = result.toDoubleMatrix();
      if (matrix != null) {
        for (double[] row : matrix) {
          for (double d : row) {
            if (!Double.isFinite(d)) {
              return false;
            }
          }
        }
      }
    }
    return true;
  }

  /**
   * Convert a matrix of double values to a transposed matrix of double values.
   *
   * @param dd
   * @return the transposed matrix of double values
   */
  public static double[][] toDoubleTransposed(final double[][] dd) {
    int columnLength = dd[0].length;
    int rowLength = dd.length;
    // allocate transposed dimensions
    double[][] result = new double[columnLength][rowLength];
    for (int i = 0; i < columnLength; i++) {
      for (int j = 0; j < rowLength; j++) {
        result[i][j] = dd[j][i];
      }
    }
    return result;
  }

  /**
   * Convert a matrix of double values to a transposed Symja matrix of <code>List[List[...], ...]
   * </code>.
   *
   * @param dd
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IAST toExprTransposed(final double[][] dd) {
    try {
      int columnLength = dd[0].length;
      int rowLength = dd.length;
      final IASTAppendable list =
          F.mapRange(0, columnLength, i -> F.mapRange(0, rowLength, j -> F.num(dd[j][i])));

      // because the rows can contain sub lists the IAST.IS_MATRIX flag cannot be set directly.
      // isMatrix() must be
      // used!
      list.isMatrix(true);
      return list;
    } catch (final Exception ex) {
    }
    return F.NIL;
  }

  public static String toHex(RGBColor c) {
    return "#" + Integer.toHexString(c.getRGB()).substring(2);
  }

  public static IInteger[] toIntegerArray(IExpr expr) {
    if (expr.isList()) {
      IAST listOfIntegers = (IAST) expr;
      IInteger[] result = new IInteger[listOfIntegers.argSize()];

      for (int i = 1; i < listOfIntegers.size(); i++) {
        if (listOfIntegers.get(i) instanceof IInteger) {
          result[i - 1] = (IInteger) listOfIntegers.get(i);
        } else {
          return null;
        }
      }
      return result;
    }
    return null;
  }

  public static List<Integer> toIntegerList(IExpr expr) {
    if (expr.isList()) {
      IAST listOfIntegers = (IAST) expr;
      List<Integer> result = new ArrayList<Integer>(listOfIntegers.argSize());

      for (int i = 1; i < listOfIntegers.size(); i++) {
        if (listOfIntegers.get(i) instanceof IInteger) {
          result.add(((IInteger) listOfIntegers.get(i)).toInt());
        } else {
          return null;
        }
      }
      return result;
    } else {
      List<Integer> result = new ArrayList<Integer>(1);
      if (expr instanceof IInteger) {
        result.add(((IInteger) expr).toInt());
        return result;
      }
    }
    return null;
  }

  /**
   * Convert/copy the <code>expr</code> into a list of type T.
   *
   * @param expr the <code>expr</code> which has to be a T or list of T
   * @return a list of T or <code>null</code> otherwise
   */
  public static <T> List<T> toList(IExpr expr, Function<IExpr, T> function) {
    if (expr.isList()) {
      List<T> result = new ArrayList<T>(expr.argSize());
      IAST list = (IAST) expr;
      for (int i = 1; i < list.size(); i++) {
        result.add(function.apply(list.get(i)));
      }
      return result;
    }
    List<T> result = new ArrayList<T>(1);
    T element = function.apply(expr);
    result.add(element);
    return result;
  }

  public static IInteger[][] toRationalArray(IExpr expr) {
    if (expr.isList()) {
      IAST listOfRationals = (IAST) expr;
      IInteger[] numerator = new IInteger[listOfRationals.argSize()];
      IInteger[] denominator = new IInteger[listOfRationals.argSize()];

      boolean isFraction = false;
      for (int i = 1; i < listOfRationals.size(); i++) {
        if (listOfRationals.get(i) instanceof IInteger) {
          numerator[i - 1] = (IInteger) listOfRationals.get(i);
          denominator[i - 1] = F.C1;
        } else if (listOfRationals.get(i) instanceof IFraction) {
          IFraction fraction = (IFraction) listOfRationals.get(i);
          numerator[i - 1] = fraction.numerator();
          denominator[i - 1] = fraction.denominator();
          isFraction = true;
        } else {
          return null;
        }
      }
      return isFraction ? //
          new IInteger[][] {numerator, denominator} : //
          new IInteger[][] {numerator, null};
    }
    return null;
  }

  /**
   * Convert/copy the <code>expr</code> into a list of IStringX.
   *
   * @param expr the <code>expr</code> which has to be a IStringX or list of IStringX
   * @return a list of String or <code>null</code> otherwise
   */
  public static List<String> toStringList(IExpr expr) {
    if (expr.isList()) {
      List<String> result = new ArrayList<String>(expr.argSize());
      IAST listOfStrings = (IAST) expr;
      for (int i = 1; i < listOfStrings.size(); i++) {
        if (listOfStrings.get(i) instanceof IStringX) {
          result.add(listOfStrings.get(i).toString());
          continue;
        }
        return null;
      }
      return result;
    } else {
      List<String> result = new ArrayList<String>(1);
      if (expr instanceof IStringX) {
        result.add(expr.toString());
        return result;
      }
    }
    return null;
  }

  /**
   * @param vector
   * @return <code>F.NIL</code> if conversion is not possible
   */
  public static IAST toVector(Complex[] vector) {
    if (vector == null) {
      return F.NIL;
    }
    return F.mapRange(0, vector.length, i -> F.complexNum(vector[i]));
  }

  public static IAST toVector(double[] vector) {
    if (vector == null) {
      return F.NIL;
    }
    return F.mapRange(0, vector.length, i -> F.num(vector[i]));
  }

  /**
   * Converts a FieldVector to the sparse array or list expression representation.
   *
   * @param vector
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IExpr vector2Expr(final FieldVector<IExpr> vector) {
    if (vector == null) {
      return F.NIL;
    }
    if (vector instanceof SparseArrayExpr.SparseExprVector) {
      return ((SparseArrayExpr.SparseExprVector) vector).getSparseArray();
    }
    return vector2List(vector);
  }

  /**
   * Convert a FieldVector to a IAST list.
   *
   * @param vector
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IAST vector2List(final FieldVector<IExpr> vector) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.getDimension();
    final IASTAppendable out = F.mapRange(0, rowSize, i -> vector.getEntry(i));
    out.addFlag(Flag.IS_VECTOR);
    return out;
  }

  /**
   * Convert a RealVector to a IAST list.
   *
   * @param vector
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable vector2List(final RealVector vector) {
    return vector2List(vector, true);
  }

  /**
   * Convert a RealVector to a IAST list.
   *
   * @param vector
   * @param vectorFormat set flag for isVector() method
   * @return <code>F.NIL</code> if no conversion was possible
   */
  public static IASTAppendable vector2List(final RealVector vector, boolean vectorFormat) {
    if (vector == null) {
      return F.NIL;
    }
    final int rowSize = vector.getDimension();
    final IASTAppendable out = F.mapRange(0, rowSize, i -> F.num(vector.getEntry(i)));
    if (vectorFormat) {
      out.addFlag(Flag.IS_VECTOR);
    }
    return out;
  }

  private Convert() {}

}
