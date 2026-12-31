package org.matheclipse.core.io;

import java.util.Locale;
import java.util.Map.Entry;
import java.util.StringTokenizer;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.trie.Trie;

/**
 * The Matrix Market exchange format <code>"MTX"</code> of <code>Import</code>,
 * <code>ImportString</code>, <code>Export</code> and <code>ExportString</code>.
 *
 * <p>
 * The first line is <code>%%MatrixMarket matrix FORMAT FIELD SYMMETRY</code>, followed by comment
 * lines with a leading <code>%</code>, the dimensions and the entries:
 * <ul>
 * <li><code>coordinate</code>: a line <code>row column value</code> for each nonzero entry, read as
 * a <code>SparseArray</code>,
 * <li><code>array</code>: all values column by column, read as a matrix.
 * </ul>
 * The field is <code>integer, real, complex</code> or <code>pattern</code> (positions only, their
 * value is <code>1</code>), the symmetry <code>general, symmetric, skew-symmetric</code> or
 * <code>hermitian</code>, where only the lower triangle is given.
 *
 * <p>
 * See <a href="https://math.nist.gov/MatrixMarket/formats.html">Matrix Market - Exchange Formats</a>
 */
public final class MatrixMarketFormat {

  private static final String BANNER = "%%matrixmarket";

  private MatrixMarketFormat() {}

  /** The text isn't in the format. */
  private static final class FormatException extends Exception {
    private static final long serialVersionUID = 1L;

    FormatException(String message) {
      super(message);
    }
  }

  /**
   * Import a matrix.
   *
   * @param head the function which is evaluated, the head of the message
   * @return a <code>SparseArray</code> or a list of rows; {@link S#$Failed} if the text isn't in the
   *         format
   */
  public static IExpr importString(String text, ISymbol head, EvalEngine engine) {
    try {
      return parse(text, engine);
    } catch (FormatException | NumberFormatException ex) {
      // Cannot import data as `1` format.
      Errors.printMessage(head, "fmterr", F.list(F.stringx("MTX")), engine);
      return S.$Failed;
    }
  }

  private static IExpr parse(String text, EvalEngine engine) throws FormatException {
    final int bannerEnd = lineEnd(text, 0);
    final StringTokenizer banner =
        new StringTokenizer(text.substring(0, bannerEnd).toLowerCase(Locale.US));
    if (banner.countTokens() != 5 || !banner.nextToken().equals(BANNER)
        || !banner.nextToken().equals("matrix")) {
      throw new FormatException("banner");
    }
    final String format = banner.nextToken();
    final String field = banner.nextToken();
    final String symmetry = banner.nextToken();
    final boolean coordinate = format.equals("coordinate");
    final boolean pattern = field.equals("pattern");
    final boolean general = symmetry.equals("general");
    if (!coordinate && !format.equals("array") || pattern && !coordinate
        || !pattern && !field.equals("integer") && !field.equals("real") && !field.equals("double")
            && !field.equals("complex")
        || !general && !symmetry.equals("symmetric") && !symmetry.equals("skew-symmetric")
            && !symmetry.equals("hermitian")) {
      throw new FormatException("banner");
    }
    // comments stand between the banner and the dimensions
    int start = Math.min(bannerEnd + 1, text.length());
    while (start < text.length()) {
      final int end = lineEnd(text, start);
      final String line = text.substring(start, end).trim();
      if (!line.isEmpty() && line.charAt(0) != '%') {
        break;
      }
      start = Math.min(end + 1, text.length());
    }
    final StringTokenizer tokens = new StringTokenizer(text.substring(start));
    final int rows = nextInt(tokens);
    final int columns = nextInt(tokens);
    if (rows < 0 || columns < 0 || !general && rows != columns) {
      throw new FormatException("dimensions");
    }
    if (rows == 0 || columns == 0) {
      // a sparse array has at least one row and column
      if (coordinate && nextInt(tokens) != 0 || tokens.hasMoreTokens()) {
        throw new FormatException("too many entries");
      }
      return F.mapRange(0, rows, i -> F.CEmptyList);
    }
    final IExpr result =
        coordinate ? readEntries(tokens, rows, columns, nextInt(tokens), field, symmetry, engine)
            : readColumns(tokens, rows, columns, field, symmetry, engine);
    if (tokens.hasMoreTokens()) {
      throw new FormatException("too many entries");
    }
    return result;
  }

  private static int lineEnd(String text, int start) {
    final int end = text.indexOf('\n', start);
    return end < 0 ? text.length() : end;
  }

  private static String next(StringTokenizer tokens) throws FormatException {
    if (!tokens.hasMoreTokens()) {
      throw new FormatException("missing entry");
    }
    return tokens.nextToken();
  }

  private static int nextInt(StringTokenizer tokens) throws FormatException {
    return Integer.parseInt(next(tokens));
  }

  private static IExpr nextValue(StringTokenizer tokens, String field) throws FormatException {
    switch (field) {
      case "pattern":
        return F.C1;
      case "integer":
        return F.ZZ(new java.math.BigInteger(next(tokens)));
      case "complex":
        final double re = Double.parseDouble(next(tokens));
        return F.complexNum(re, Double.parseDouble(next(tokens)));
      default:
        return F.num(Double.parseDouble(next(tokens)));
    }
  }

  /** The entry <code>(j, i)</code> of a matrix with the entry <code>value</code> at (i, j). */
  private static IExpr mirrored(IExpr value, String symmetry) {
    switch (symmetry) {
      case "skew-symmetric":
        return value.negate();
      case "hermitian":
        return ((INumber) value).conjugate();
      default:
        return value;
    }
  }

  private static IExpr readEntries(StringTokenizer tokens, int rows, int columns, int count,
      String field, String symmetry, EvalEngine engine) throws FormatException {
    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    for (int k = 0; k < count; k++) {
      if ((k & 0xFFF) == 0) {
        engine.checkTimeLimit();
      }
      final int i = nextInt(tokens);
      final int j = nextInt(tokens);
      if (i < 1 || i > rows || j < 1 || j > columns) {
        throw new FormatException("position");
      }
      final IExpr value = nextValue(tokens, field);
      add(trie, i, j, value);
      if (i != j && !symmetry.equals("general")) {
        add(trie, j, i, mirrored(value, symmetry));
      }
    }
    if (count < 0) {
      throw new FormatException("count");
    }
    return new SparseArrayExpr(trie, new int[] {rows, columns}, zero(field), false);
  }

  /** The <code>0</code> of the numbers of the field. */
  private static IExpr zero(String field) {
    return field.equals("complex") ? F.complexNum(0.0, 0.0)
        : field.equals("real") || field.equals("double") ? F.CD0 : F.C0;
  }

  /** The first entry at a position counts. */
  private static void add(Trie<int[], IExpr> trie, int i, int j, IExpr value) {
    final int[] position = {i, j};
    if (trie.get(position) == null) {
      trie.put(position, value);
    }
  }

  private static IExpr readColumns(StringTokenizer tokens, int rows, int columns, String field,
      String symmetry, EvalEngine engine) throws FormatException {
    final boolean general = symmetry.equals("general");
    final boolean skew = symmetry.equals("skew-symmetric");
    final long size =
        general ? (long) rows * columns : (long) rows * (skew ? rows - 1L : rows + 1L) / 2L;
    if (size > tokens.countTokens()) {
      throw new FormatException("missing entry");
    }
    final IExpr[][] matrix = new IExpr[rows][columns];
    for (int j = 0; j < columns; j++) {
      engine.checkTimeLimit();
      if (skew) {
        matrix[j][j] = zero(field);
      }
      for (int i = general ? 0 : skew ? j + 1 : j; i < rows; i++) {
        matrix[i][j] = nextValue(tokens, field);
        if (i != j && !general) {
          matrix[j][i] = mirrored(matrix[i][j], symmetry);
        }
      }
    }
    return F.mapRange(0, rows, i -> F.mapRange(0, columns, j -> matrix[i][j]));
  }

  /**
   * The text of a matrix of numbers: the entries of a <code>SparseArray</code> with the default
   * value <code>0</code> in the <code>coordinate</code> format, those of a list of rows in the
   * <code>array</code> format.
   *
   * @return <code>null</code> if the expression isn't a matrix of numbers
   */
  public static String exportString(IExpr expr, EvalEngine engine) {
    final int[] dimension = expr.isMatrix(false);
    if (dimension == null || dimension[0] < 1 || dimension[1] < 1) {
      return null;
    }
    final StringBuilder entries = new StringBuilder();
    // 0 for integers, 1 for real and 2 for complex numbers
    int field = 0;
    if (expr.isSparseArray() && ((SparseArrayExpr) expr).getDefaultValue().isZero()) {
      final Trie<int[], IExpr> trie = ((SparseArrayExpr) expr).toData();
      for (IExpr value : trie.values()) {
        field = Math.max(field, fieldOf(value, engine));
      }
      if (field > 2) {
        return null;
      }
      for (Entry<int[], IExpr> entry : trie.entrySet()) {
        final int[] position = entry.getKey();
        entries.append(position[0]).append(' ').append(position[1]).append(' ');
        appendValue(entries, entry.getValue(), field, engine);
      }
      return banner("coordinate", field) + dimension[0] + ' ' + dimension[1] + ' ' + trie.size()
          + '\n' + entries;
    }
    final IExpr rows = expr.normal(false);
    if (!rows.isList()) {
      return null;
    }
    for (IExpr row : (IAST) rows) {
      for (IExpr value : (IAST) row) {
        field = Math.max(field, fieldOf(value, engine));
      }
    }
    if (field > 2) {
      return null;
    }
    for (int j = 1; j <= dimension[1]; j++) {
      engine.checkTimeLimit();
      for (int i = 1; i <= dimension[0]; i++) {
        appendValue(entries, ((IAST) ((IAST) rows).get(i)).get(j), field, engine);
      }
    }
    return banner("array", field) + dimension[0] + ' ' + dimension[1] + '\n' + entries;
  }

  private static String banner(String format, int field) {
    return "%%MatrixMarket matrix " + format
        + (field == 0 ? " integer" : field == 1 ? " real" : " complex") + " general\n";
  }

  private static int fieldOf(IExpr value, EvalEngine engine) {
    if (value.isInteger()) {
      return 0;
    }
    final IExpr number = value.isNumber() ? value : engine.evalN(value);
    return number.isReal() ? 1 : number.isNumber() ? 2 : 3;
  }

  private static void appendValue(StringBuilder text, IExpr value, int field, EvalEngine engine) {
    if (field == 0) {
      text.append(value);
    } else {
      final IExpr number = value.isNumber() ? value : engine.evalN(value);
      if (field == 1) {
        text.append(number.evalf());
      } else {
        text.append(((INumber) number).reDoubleValue()).append(' ')
            .append(((INumber) number).imDoubleValue());
      }
    }
    text.append('\n');
  }
}
