package org.matheclipse.core.expression;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import org.apfloat.Apfloat;
import org.matheclipse.external.apfloat.ApfloatRounding;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.PatternMatching;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.expression.data.NumericArrayExpr;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.Characters;
import org.matheclipse.parser.client.Scanner;

/**
 * The script's wire format for <code>Compress</code> and <code>Uncompress</code>.
 *
 * <p>
 * A compressed expression is written <code>"1:" + Base64(zlib("!boR" + tokens))</code>, where each
 * token is one tag byte and its payload, little endian throughout:
 *
 * <table>
 * <tr>
 * <td><code>i</code></td>
 * <td>machine integer, 4 bytes</td>
 * </tr>
 * <tr>
 * <td><code>I</code></td>
 * <td>big integer: length, then its decimal digits</td>
 * </tr>
 * <tr>
 * <td><code>r</code></td>
 * <td>machine real, 8 bytes</td>
 * </tr>
 * <tr>
 * <td><code>R</code></td>
 * <td>arbitrary-precision real, written out as text</td>
 * </tr>
 * <tr>
 * <td><code>s</code></td>
 * <td>symbol: length, then its full name</td>
 * </tr>
 * <tr>
 * <td><code>S</code></td>
 * <td>string: length, then its characters</td>
 * </tr>
 * <tr>
 * <td><code>f</code></td>
 * <td>an expression: how many arguments, the head, then the arguments</td>
 * </tr>
 * <tr>
 * <td><code>e</code></td>
 * <td>packed reals: rank, dimensions, then the numbers</td>
 * </tr>
 * <tr>
 * <td><code>n</code></td>
 * <td>packed 32-bit integers: rank, dimensions, then the numbers</td>
 * </tr>
 * <tr>
 * <td><code>h</code></td>
 * <td>packed 16-bit integers: rank, dimensions, then the numbers</td>
 * </tr>
 * <tr>
 * <td><code>l</code></td>
 * <td>packed 32-bit reals: rank, dimensions, then the numbers</td>
 * </tr>
 * <tr>
 * <td><code>b</code></td>
 * <td>packed bytes: rank, dimensions, then the bytes</td>
 * </tr>
 * </table>
 *
 * <p>
 * The text of a string or a symbol name is written in printable ASCII: a backslash doubled, control
 * and Latin-1 characters as octal <code>\ooo</code>, anything else as <code>\:XXXX</code> or
 * <code>\|XXXXXX</code>. A reader decodes every escape of a string literal, once, so it also takes
 * <code>\"</code>, <code>\n</code> or <code>\[Name]</code> from other writers.
 *
 * <p>
 * This is what a notebook front end reads: the WLJS Notebook keeps compressed strings in its cells
 * and unpacks them in the browser, so a string Symja writes has to be one WMA would have written.
 */
public class WMACompress {

  /** What every compressed string begins with once it is unzipped. */
  private static final byte[] MAGIC = {'!', 'b', 'o', 'R'};

  /** The text of a number with more digits than a machine number, and nothing else. */
  private static final Pattern REAL_NUMBER = Pattern.compile("[-+]?[0-9]*\\.?[0-9]*"
      + "([eE][-+]?[0-9]+)?(`{1,2}[-+]?[0-9]*\\.?[0-9]*)?(\\*\\^[-+]?[0-9]+)?");

  /** The prefix in front of the Base64 text; the number is the format's version. */
  private static final String PREFIX = "1:";

  /**
   * Write an expression the way <code>Compress</code> does.
   *
   * @return the compressed string, or <code>null</code> if the expression holds something this
   *         format has no token for
   */
  public static String compress(IExpr expr) {
    ByteArrayOutputStream tokens = new ByteArrayOutputStream();
    tokens.write(MAGIC, 0, MAGIC.length);
    if (!write(expr, tokens)) {
      return null;
    }
    return PREFIX + Base64.getEncoder().encodeToString(deflate(tokens.toByteArray()));
  }

  /**
   * Read a string written by <code>Compress</code>.
   *
   * @return the expression, or <code>null</code> if the string is not in this format
   */
  public static IExpr uncompress(String compressed, EvalEngine engine) {
    String text = strip(compressed);
    if (!text.startsWith(PREFIX)) {
      return null;
    }
    byte[] data;
    try {
      data = inflate(Base64.getDecoder().decode(text.substring(PREFIX.length())));
    } catch (IllegalArgumentException | DataFormatException e) {
      return null;
    }
    if (data == null || data.length < MAGIC.length) {
      return null;
    }
    for (int i = 0; i < MAGIC.length; i++) {
      if (data[i] != MAGIC[i]) {
        return null;
      }
    }
    Reader reader = new Reader(data, MAGIC.length, engine);
    IExpr result = reader.read();
    return result;
  }

  /**
   * A compressed string copied out of a notebook carries the quotes, backslashes and line breaks of
   * however it was quoted there.
   */
  private static String strip(String compressed) {
    StringBuilder buf = new StringBuilder(compressed.length());
    for (int i = 0; i < compressed.length(); i++) {
      char c = compressed.charAt(i);
      if (c != '\\' && c != '\n' && c != '\r' && c != '"' && c != ' ') {
        buf.append(c);
      }
    }
    return buf.toString();
  }

  // --- writing ---------------------------------------------------------------------------------

  private static boolean write(IExpr expr, ByteArrayOutputStream out) {
    if (expr.isDataset()) {
      return writeAST(((IASTDataset) expr).dataForm(), out);
    }
    if (expr instanceof IStringX) {
      out.write('S');
      writeText(expr.toString(), out);
      return true;
    }
    if (expr instanceof ISymbol) {
      out.write('s');
      writeText(fullName((ISymbol) expr), out);
      return true;
    }
    if (expr instanceof IInteger) {
      BigInteger value = ((IInteger) expr).toBigNumerator();
      if (value.bitLength() < 32) {
        out.write('i');
        writeInt(value.intValue(), out);
      } else {
        out.write('I');
        writeText(value.toString(), out);
      }
      return true;
    }
    if (expr instanceof INum) {
      INum number = (INum) expr;
      if (number instanceof Num) {
        out.write('r');
        writeLong(Double.doubleToLongBits(number.doubleValue()), out);
        return true;
      }
      // a number carrying more digits than a machine real is written out as text: its digits, a
      // backtick and how many of them are precise.
      out.write('R');
      // the last digit rounded with the digits stored beyond the precision, as it is printed
      Apfloat value = ApfloatRounding.roundToPrecision(number.apfloatValue());
      writeText(value.toString(true) + "`" + value.precision(), out);
      return true;
    }
    if (expr instanceof IFraction) {
      IFraction fraction = (IFraction) expr;
      return writeAST(F.binaryAST2(S.Rational, fraction.numerator(), fraction.denominator()), out);
    }
    if (expr instanceof IComplex) {
      IComplex complex = (IComplex) expr;
      return writeAST(F.binaryAST2(S.Complex, complex.re(), complex.im()), out);
    }
    if (expr instanceof IComplexNum) {
      IComplexNum complex = (IComplexNum) expr;
      return writeAST(F.binaryAST2(S.Complex, complex.re(), complex.im()), out);
    }
    if (expr instanceof ByteArrayExpr) {
      // a packed array of bytes would be read back as a list of integers
      return writeAST(((ByteArrayExpr) expr).fullForm(), out);
    }
    if (expr instanceof NumericArrayExpr) {
      return writeAST(((NumericArrayExpr) expr).fullForm(), out);
    }
    if (expr instanceof SparseArrayExpr) {
      return writeAST(((SparseArrayExpr) expr).toCSRAST(), out);
    }
    if (expr instanceof IPatternObject) {
      // a pattern is an atom here and an expression in the format: `_` travels as Blank[] and
      // `x_` as Pattern[x, Blank[]]
      IAST fullForm = ((IPatternObject) expr).toFullFormAST();
      return fullForm != null && writeAST(fullForm, out);
    }
    if (expr instanceof IAST) {
      return writeAST((IAST) expr, out);
    }
    return false;
  }

  private static boolean writeAST(IAST ast, ByteArrayOutputStream out) {
    out.write('f');
    writeInt(ast.argSize(), out);
    if (!write(ast.head(), out)) {
      return false;
    }
    // an association answers get(i) with the value at that position, not with the rule that put it
    // there, so writing its parts the way an ordinary expression is written would send
    // <|"k" -> v|> as Association[v] and lose every key
    if (ast instanceof IAssociation) {
      IAssociation association = (IAssociation) ast;
      for (int i = 1; i < ast.size(); i++) {
        if (!write(association.getRule(i), out)) {
          return false;
        }
      }
      return true;
    }
    for (int i = 1; i < ast.size(); i++) {
      if (!write(ast.get(i), out)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The name a symbol is written under: its context and its name. <code>System`</code> and
   * <code>Global`</code> are the two a reader puts back by itself.
   */
  private static String fullName(ISymbol symbol) {
    if (symbol instanceof FormalSymbol) {
      // \[FormalK] and not k, which would read back as Global`k
      return ((FormalSymbol) symbol).wolframSymbolName();
    }
    Context context = symbol.getContext();
    if (context == Context.SYSTEM || context.isGlobal()) {
      return symbol.getSymbolName();
    }
    return context.completeContextName() + symbol.getSymbolName();
  }

  private static void writeText(String text, ByteArrayOutputStream out) {
    byte[] bytes = escape(text).getBytes(StandardCharsets.UTF_8);
    writeInt(bytes.length, out);
    out.write(bytes, 0, bytes.length);
  }

  /**
   * The text of a token in printable ASCII, every other character escaped, see
   * {@link #appendEscape(StringBuilder, int)}. {@link Reader#unescape(String)} reads it back.
   */
  private static String escape(String text) {
    StringBuilder buf = null;
    for (int i = 0; i < text.length();) {
      int codePoint = text.codePointAt(i);
      boolean escaped = isEscaped(codePoint);
      if (escaped && buf == null) {
        buf = new StringBuilder(text.length() + 16).append(text, 0, i);
      }
      if (buf != null) {
        if (escaped) {
          appendEscape(buf, codePoint);
        } else {
          buf.append((char) codePoint);
        }
      }
      i += Character.charCount(codePoint);
    }
    return buf == null ? text : buf.toString();
  }

  /** Every character but printable ASCII and the backslash stands as is. */
  private static boolean isEscaped(int codePoint) {
    return codePoint == '\\' || codePoint < 0x20 || codePoint >= 0x7F;
  }

  private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();

  /**
   * Append the escape sequence of a code point: a backslash doubled, a control character and a
   * character of Latin-1 beyond ASCII as three octal digits <code>\ooo</code> (a newline is
   * <code>\012</code>, <code>é</code> is <code>\351</code>), any other character as
   * <code>\:XXXX</code> or <code>\|XXXXXX</code> in upper case hex digits. A quote stands as is,
   * and a named character is written by its code, not its name.
   */
  private static void appendEscape(StringBuilder buf, int codePoint) {
    buf.append('\\');
    if (codePoint == '\\') {
      buf.append('\\');
    } else if (codePoint <= 0xFF) {
      buf.append((char) ('0' + (codePoint >> 6))) //
          .append((char) ('0' + ((codePoint >> 3) & 7))) //
          .append((char) ('0' + (codePoint & 7)));
    } else {
      int digits;
      if (codePoint <= 0xFFFF) {
        buf.append(':');
        digits = 4;
      } else {
        buf.append('|');
        digits = 6;
      }
      for (int shift = 4 * (digits - 1); shift >= 0; shift -= 4) {
        buf.append(HEX_DIGITS[(codePoint >> shift) & 0xF]);
      }
    }
  }

  private static void writeInt(int value, ByteArrayOutputStream out) {
    out.write(value & 0xFF);
    out.write((value >>> 8) & 0xFF);
    out.write((value >>> 16) & 0xFF);
    out.write((value >>> 24) & 0xFF);
  }

  private static void writeLong(long value, ByteArrayOutputStream out) {
    for (int i = 0; i < 8; i++) {
      out.write((int) ((value >>> (8 * i)) & 0xFF));
    }
  }

  /**
   * zlib-compress <code>data</code>: the format of Developer`RawCompress and of the WMA wire
   * format.
   */
  public static byte[] deflate(byte[] data) {
    Deflater deflater = new Deflater();
    try {
      deflater.setInput(data);
      deflater.finish();
      ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
      byte[] buffer = new byte[8192];
      while (!deflater.finished()) {
        out.write(buffer, 0, deflater.deflate(buffer));
      }
      return out.toByteArray();
    } finally {
      deflater.end();
    }
  }

  /**
   * The most bytes a stream may inflate to. A compressed string is input of a user, and a short one
   * can stand for an arbitrary amount of zeros.
   */
  private static final int MAX_INFLATED_BYTES = 1 << 27;

  /**
   * Undo {@link #deflate(byte[])}.
   *
   * @return <code>null</code> when <code>data</code> ends before the stream does
   * @throws DataFormatException if the stream isn't one, or inflates to more than
   *         {@link #MAX_INFLATED_BYTES}
   */
  public static byte[] inflate(byte[] data) throws DataFormatException {
    Inflater inflater = new Inflater();
    try {
      inflater.setInput(data);
      ByteArrayOutputStream out = new ByteArrayOutputStream(data.length * 4);
      byte[] buffer = new byte[8192];
      while (!inflater.finished()) {
        int read = inflater.inflate(buffer);
        if (read == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
          return null;
        }
        if (out.size() + read > MAX_INFLATED_BYTES) {
          throw new DataFormatException("inflated data too large");
        }
        out.write(buffer, 0, read);
      }
      return out.toByteArray();
    } finally {
      inflater.end();
    }
  }

  // --- reading ---------------------------------------------------------------------------------

  /** One pass over the token stream. A malformed stream stops it, and the read answers null. */
  private static final class Reader {

    private final byte[] data;
    private int position;
    private final EvalEngine engine;
    private boolean failed = false;

    private Reader(byte[] data, int position, EvalEngine engine) {
      this.data = data;
      this.position = position;
      this.engine = engine;
    }

    private IExpr read() {
      IExpr result = readExpr();
      return failed ? null : result;
    }

    private @AllowNIL IExpr fail() {
      failed = true;
      return F.NIL;
    }

    private @AllowNIL IExpr readExpr() {
      if (failed || position >= data.length) {
        return fail();
      }
      byte tag = data[position++];
      switch (tag) {
        case 'i':
          return F.ZZ(readInt());
        case 'I': {
          String digits = readText();
          try {
            return digits == null ? fail() : F.ZZ(new BigInteger(digits));
          } catch (NumberFormatException nfe) {
            return fail();
          }
        }
        case 'r':
          return F.num(Double.longBitsToDouble(readLong()));
        case 'R': {
          String text = readText();
          if (text == null || !REAL_NUMBER.matcher(text).matches()) {
            return fail();
          }
          IExpr number = engine.evaluate(F.ToExpression(F.stringx(text)));
          return number.isNumber() ? number : fail();
        }
        case 'S': {
          String text = readText();
          return text == null ? fail() : F.stringx(unescape(text));
        }
        case 's': {
          String name = readText();
          return name == null ? fail() : symbol(unescape(name));
        }
        case 'f': {
          int argSize = readInt();
          if (failed || argSize < 0 || argSize > data.length) {
            return fail();
          }
          IExpr head = readExpr();
          if (failed) {
            return F.NIL;
          }
          boolean rawArray = head.isSymbol()
              && ((ISymbol) head).getSymbolName().equalsIgnoreCase("RawArray");
          boolean numericArray = head.equals(S.NumericArray);
          int arrayTag = 0;
          IASTAppendable ast = F.ast(head, argSize);
          for (int i = 0; i < argSize; i++) {
            if (argSize == 2 && ((numericArray && i == 0) || (rawArray && i == 1))
                && position < data.length) {
              arrayTag = data[position];
            }
            IExpr argument = readExpr();
            if (failed) {
              return F.NIL;
            }
            ast.append(argument);
          }
          if (argSize == 2 && (numericArray || rawArray)) {
            int valueIndex = rawArray ? 2 : 1;
            IExpr type = ast.get(rawArray ? 1 : 2);
            if (type.isString()) {
              long adjustment = 0;
              if (arrayTag == 'b' && type.toString().equals("Integer8")) {
                adjustment = -256L;
              } else if (arrayTag == 'h' && type.toString().equals("UnsignedInteger16")) {
                adjustment = 65536L;
              } else if (arrayTag == 'n' && type.toString().equals("UnsignedInteger32")) {
                adjustment = 4294967296L;
              }
              if (adjustment != 0) {
                ast.set(valueIndex, adjustPackedIntegers(ast.get(valueIndex), adjustment));
              }
            }
          }
          if (argSize == 2 && rawArray && ast.arg1().isString()) {
            // RawArray[type, data] is what a NumericArray was called before it had that name, and
            // what the pixels of an image in a notebook still are written as
            return F.binaryAST2(S.NumericArray, ast.arg2(), ast.arg1());
          }
          if (isPatternConstruct(ast)) {
            return create(ast);
          }
          return ast.head().isBuiltInSymbol() ? atom(ast) : ast;
        }
        case 'e':
          return readArray(ARRAY_REAL);
        case 'l':
          return readArray(ARRAY_FLOAT);
        case 'h':
          return readArray(ARRAY_SHORT);
        case 'n':
          return readArray(ARRAY_INTEGER);
        case 'b':
          return readArray(ARRAY_BYTE);
        default:
          return fail();
      }
    }

    private static final int ARRAY_REAL = 0;
    private static final int ARRAY_INTEGER = 1;
    private static final int ARRAY_BYTE = 2;
    private static final int ARRAY_SHORT = 3;
    private static final int ARRAY_FLOAT = 4;

    /** The enclosing NumericArray type determines the signedness of its packed storage. */
    private IExpr adjustPackedIntegers(IExpr expr, long adjustment) {
      if (expr.isList()) {
        IAST list = (IAST) expr;
        IASTAppendable result = F.ListAlloc(list.argSize());
        for (int i = 1; i < list.size(); i++) {
          result.append(adjustPackedIntegers(list.get(i), adjustment));
        }
        return result;
      }
      long value = ((IInteger) expr).toBigNumerator().longValue();
      if ((adjustment > 0 && value < 0) || (adjustment < 0 && value >= 128)) {
        return F.ZZ(value + adjustment);
      }
      return expr;
    }

    /**
     * A packed array: its dimensions, then its elements in row-major order, rebuilt as nested
     * lists. The token determines the element width; bytes after the array may belong to another
     * expression.
     */
    private @AllowNIL IExpr readArray(int kind) {
      int rank = readInt();
      if (failed || rank < 0 || rank > 64) {
        return fail();
      }
      int[] dimensions = new int[rank];
      long count = 1;
      for (int i = 0; i < rank; i++) {
        dimensions[i] = readInt();
        if (failed || dimensions[i] < 0) {
          return fail();
        }
        count *= dimensions[i];
        if (count > Integer.MAX_VALUE) {
          return fail();
        }
      }
      int elements = (int) count;
      int width;
      switch (kind) {
        case ARRAY_REAL:
          width = 8;
          break;
        case ARRAY_BYTE:
          width = 1;
          break;
        case ARRAY_SHORT:
          width = 2;
          break;
        default:
          width = 4;
          break;
      }
      if ((long) elements * width > data.length - position) {
        // the dimensions ask for more elements than the stream has bytes for
        return fail();
      }
      IExpr[] values = new IExpr[elements];
      for (int i = 0; i < elements; i++) {
        if (position + width > data.length) {
          return fail();
        }
        if (kind == ARRAY_REAL) {
          values[i] = F.num(Double.longBitsToDouble(readLong()));
        } else if (kind == ARRAY_FLOAT) {
          values[i] = F.num(Float.intBitsToFloat(readInt()));
        } else if (kind == ARRAY_BYTE) {
          values[i] = F.ZZ(data[position++] & 0xFF);
        } else {
          long raw = 0;
          for (int b = 0; b < width; b++) {
            raw |= ((long) (data[position++] & 0xFF)) << (8 * b);
          }
          int shift = 64 - width * 8;
          values[i] = F.ZZ(shift == 0 ? raw : (raw << shift) >> shift);
        }
      }
      return nest(dimensions, 0, values, new int[] {0});
    }

    /** Fold a flat run of elements into lists of the given dimensions. */
    private @AllowNIL IExpr nest(int[] dimensions, int level, IExpr[] values, int[] next) {
      if (level == dimensions.length) {
        return next[0] < values.length ? values[next[0]++] : fail();
      }
      IASTAppendable list = F.ListAlloc(dimensions[level]);
      for (int i = 0; i < dimensions[level]; i++) {
        list.append(nest(dimensions, level + 1, values, next));
      }
      return list;
    }

    /**
     * Is this one of the constructs a pattern is built from?
     *
     * <p>
     * A pattern travels as the expression it is written as - <code>Blank[]</code> for
     * <code>_</code> - and has to become a pattern again when it is read, which is what evaluating
     * <code>Blank[]</code> does.
     */
    private static boolean isPatternConstruct(IAST ast) {
      switch (ast.headID()) {
        case org.matheclipse.core.expression.ID.Blank:
        case org.matheclipse.core.expression.ID.BlankSequence:
        case org.matheclipse.core.expression.ID.BlankNullSequence:
        case org.matheclipse.core.expression.ID.Pattern:
        case org.matheclipse.core.expression.ID.Optional:
        case org.matheclipse.core.expression.ID.OptionsPattern:
        case org.matheclipse.core.expression.ID.Repeated:
        case org.matheclipse.core.expression.ID.RepeatedNull:
        case org.matheclipse.core.expression.ID.PatternTest:
        case org.matheclipse.core.expression.ID.PatternSequence:
          return true;
        default:
          return false;
      }
    }

    /**
     * A number, association or sparse array, which is written as the expression
     * <code>Rational[1, 2]</code>, <code>Association[...]</code>, ... that creates it. It is an atom
     * again also when the head of <code>Uncompress</code> holds the expression.
     *
     * @return the expression itself, if it creates no atom
     */
    private IExpr atom(IAST ast) {
      if (ast.isAST(S.Rational, 3) && ast.arg1().isInteger() && ast.arg2().isInteger()
          && !ast.arg2().isZero()) {
        return F.QQ((IInteger) ast.arg1(), (IInteger) ast.arg2());
      }
      if (ast.isAST(S.Complex, 3) && ast.arg1().isReal() && ast.arg2().isReal()) {
        return engine.evaluate(ast);
      }
      if (ast.isAST(S.Association) && ast.forAll(x -> x.isRuleAST())) {
        return F.assoc(ast.setAtCopy(0, S.List));
      }
      if (ast.isAST(S.SparseArray, 5)) {
        IExpr array = create(ast);
        return array.isSparseArray() ? array : ast;
      }
      return ast;
    }

    /** Whether nothing but its arguments can be evaluated in a part of a pattern. */
    private static boolean isPatternData(IAST ast) {
      return ast.isList() || ast.isAlternatives() || isPatternConstruct(ast);
    }

    /** Whether <code>n</code>, <code>{n}</code> or <code>{min, max}</code> are numbers. */
    private static boolean isRepeatedLimit(IExpr limit) {
      return limit.isList() ? ((IAST) limit).forAll(x -> x.isInteger() || x.isInfinity())
          : limit.isInteger() || limit.isInfinity();
    }

    /**
     * Create the object an expression stands for, without evaluating its arguments: they are data
     * of the string, and only the caller of <code>Uncompress</code> decides whether they are
     * evaluated.
     *
     * @return the expression itself, if it creates no object
     */
    private IExpr create(IAST ast) {
      final IFunctionEvaluator evaluator = ((IBuiltInSymbol) ast.head()).getEvaluator();
      if (evaluator == null) {
        return ast;
      }
      final boolean quietMode = engine.isQuietMode();
      try {
        engine.setQuietMode(true);
        if ((ast.isAST(S.Repeated) || ast.isAST(S.RepeatedNull)) && !ast.isEmpty()) {
          // the evaluator of Repeated evaluates its arguments itself, and so does the matcher of the
          // pattern object
          return ast.arg1().isFree(x -> x.isAST() && !isPatternData((IAST) x), false)
              && (ast.isAST1() || isRepeatedLimit(ast.arg2()))
                  ? PatternMatching.Repeated.ofArguments(ast, engine).orElse(ast)
                  : ast;
        }
        if (ast.isAST(S.Optional, 2) && !(ast.arg1() instanceof IPatternObject)) {
          // this evaluator would evaluate the argument, too
          return ast;
        }
        return evaluator.evaluate(ast, engine).orElse(ast);
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        // the arguments don't fit to the head
        return ast;
      } finally {
        engine.setQuietMode(quietMode);
      }
    }

    /** A name written with its context, or without one when it is System` or Global`. */
    private IExpr symbol(String name) {
      int backtick = name.lastIndexOf('`');
      if (backtick < 0) {
        return F.symbol(name, engine);
      }
      String context = name.substring(0, backtick + 1);
      String shortName = name.substring(backtick + 1);
      if (context.equals("System`") || context.equals("Global`")) {
        return F.symbol(shortName, engine);
      }
      return F.symbol(shortName, context, null, engine);
    }

    private int readInt() {
      if (position + 4 > data.length) {
        failed = true;
        return 0;
      }
      int value = (data[position] & 0xFF) | ((data[position + 1] & 0xFF) << 8)
          | ((data[position + 2] & 0xFF) << 16) | ((data[position + 3] & 0xFF) << 24);
      position += 4;
      return value;
    }

    private long readLong() {
      if (position + 8 > data.length) {
        failed = true;
        return 0L;
      }
      long value = 0L;
      for (int i = 0; i < 8; i++) {
        value |= ((long) (data[position + i] & 0xFF)) << (8 * i);
      }
      position += 8;
      return value;
    }

    private String readText() {
      int length = readInt();
      if (failed || length < 0 || position + length > data.length) {
        failed = true;
        return null;
      }
      String text = new String(data, position, length, StandardCharsets.UTF_8);
      position += length;
      return text;
    }

    /**
     * The characters of a token, which is written as the inside of a string literal: every escape
     * sequence of a string literal stands for its character - <code>\\</code>, <code>\"</code>,
     * <code>\n</code>, <code>\t</code>, <code>\r</code>, <code>\b</code>, <code>\f</code>, the
     * codes <code>\:XXXX</code>, <code>\|XXXXXX</code>, <code>\.XX</code> and <code>\ooo</code>,
     * the named characters <code>\[Name]</code> and the box escapes. The text is read once, from
     * left to right, so the character an escape stands for is never taken as the start of another
     * one. A backslash which starts no escape stays as it is.
     */
    private static String unescape(String text) {
      int i = text.indexOf('\\');
      if (i < 0) {
        return text;
      }
      final int length = text.length();
      StringBuilder buf = new StringBuilder(length).append(text, 0, i);
      while (i < length) {
        char c = text.charAt(i);
        if (c != '\\' || i + 1 >= length) {
          buf.append(c);
          i++;
          continue;
        }
        char next = text.charAt(i + 1);
        int end = i + 2;
        String replacement = null;
        switch (next) {
          case '\\':
          case '"':
            replacement = String.valueOf(next);
            break;
          case 'n':
            replacement = "\n";
            break;
          case 't':
            replacement = "\t";
            break;
          case 'r':
            replacement = "\r";
            break;
          case 'b':
            replacement = "\b";
            break;
          case 'f':
            replacement = "\f";
            break;
          case '!':
            replacement = String.valueOf(Scanner.BOX_BANG);
            break;
          case '(':
            replacement = String.valueOf(Scanner.BOX_OPEN);
            break;
          case ')':
            replacement = String.valueOf(Scanner.BOX_CLOSE);
            break;
          case '*':
            replacement = String.valueOf(Scanner.BOX_SEPARATOR);
            break;
          case '`':
            replacement = String.valueOf(Scanner.BOX_FORM);
            break;
          case ':':
            end = i + 6;
            replacement = codePoint(text, i + 2, end, 16);
            break;
          case '|':
            end = i + 8;
            replacement = codePoint(text, i + 2, end, 16);
            break;
          case '.':
            end = i + 4;
            replacement = codePoint(text, i + 2, end, 16);
            break;
          case '[': {
            int close = text.indexOf(']', i + 2);
            if (close > i + 2) {
              replacement = Characters.NamedCharactersMap.get(text.substring(i + 2, close));
              end = close + 1;
            }
            break;
          }
          default:
            if (next >= '0' && next <= '7') {
              end = i + 4;
              replacement = codePoint(text, i + 1, end, 8);
            }
            break;
        }
        if (replacement == null) {
          // a backslash which starts no escape is a character of its own
          buf.append(c);
          i++;
        } else {
          buf.append(replacement);
          i = end;
        }
      }
      return buf.toString();
    }

    /**
     * The character whose code is written in <code>text[start, end)</code> in the given radix, or
     * <code>null</code> if that is no code.
     */
    private static String codePoint(String text, int start, int end, int radix) {
      if (end > text.length()) {
        return null;
      }
      int codePoint = 0;
      for (int i = start; i < end; i++) {
        int digit = Character.digit(text.charAt(i), radix);
        if (digit < 0) {
          return null;
        }
        codePoint = codePoint * radix + digit;
      }
      return Character.isValidCodePoint(codePoint) ? new String(Character.toChars(codePoint))
          : null;
    }
  }

  private WMACompress() {}
}
