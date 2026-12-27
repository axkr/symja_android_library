package org.matheclipse.core.expression;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.expression.data.NumericArrayExpr;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.expression.data.TimeObjectExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IGraphExpr;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IPattern;
import org.matheclipse.core.interfaces.IPatternSequence;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Static utility class for <b>Wolfram Language (WL) Compatibility</b> and data conversion.
 * <p>
 * See: <a href="https://reference.wolfram.com/language/tutorial/WXFFormatDescription.html">WXF
 * Format Description</a>
 * </p>
 * <p>
 * The {@code WL} class acts as a bridge between low-level Java types (byte arrays, streams,
 * primitives) and high-level Symja expressions ({@link IExpr}, {@link IAST}). It provides a suite
 * of static helper methods commonly used for input/output operations, binary data handling (WXF,
 * ByteArray), and general type coercion.
 * </p>
 *
 * <h3>1. Key Utilities</h3>
 * <ul>
 * <li><b>Byte Array Conversion:</b> Methods like {@link #toByteArray(IAST)} and
 * {@link #toList(byte[])} facilitate converting between Java {@code byte[]} and Symja lists of
 * integers.</li>
 * <li><b>IO Helpers:</b> Utilities for reading input streams into strings or byte arrays, ensuring
 * consistent character encoding (UTF-8) and buffer management.</li>
 * <li><b>Serialization Support:</b> Helper methods for handling "VarInt" encoding and other binary
 * formats often used in WXF (Wolfram Exchange Format) serialization.</li>
 * </ul>
 *
 * <h3>2. Usage Examples</h3>
 *
 * <h4>Converting Data</h4>
 * 
 * <pre>
 * // Convert a Java byte array to a Symja List: {10, 20, 255}
 * byte[] data = new byte[] {10, 20, (byte) 255};
 * IAST list = WL.toList(data);
 *
 * // Convert back
 * byte[] original = WL.toByteArray(list);
 * </pre>
 *
 * @see org.matheclipse.core.expression.F
 * @see org.matheclipse.core.expression.S
 */
public class WL {
  /** The list of all array value type tokens. */
  static class ARRAY_TYPES_ELEM_SIZE {
    static final byte Integer8 = 1;
    static final byte Integer16 = 2;
    static final byte Integer32 = 4;
    static final byte Integer64 = 8;
    static final byte UnsignedInteger8 = 1;
    static final byte UnsignedInteger16 = 2;
    static final byte UnsignedInteger32 = 4;
    static final byte UnsignedInteger64 = 8;
    static final byte Real32 = 4;
    static final byte Real64 = 8;
    static final byte ComplexReal32 = 8;
    static final byte ComplexReal64 = 16;
  }

  private static class ReadInternalObject extends ReadObject {
    public ReadInternalObject(byte[] array) {
      super(array);
    }

    public ReadInternalObject(byte[] array, int position) {
      super(array, position);
    }

    @Override
    protected IExpr internalRead(byte exprType) {
      if (exprType == WXF_CONSTANTS.InternalExprID) {
        return S.exprID((short) parseVarintValue());
      }
      return super.internalRead(exprType);
    }
  }

  private static class ReadObject {
    /**
     * The deepest nesting read. Each level costs stack frames, so a deeper input is refused. A thread
     * with a small stack can run out before this depth; {@link #read()} refuses that input too.
     */
    private static final int MAX_DEPTH = 2048;

    /**
     * Input nested no deeper than this can't fill a stack by itself: if the stack overflows while
     * reading it, the caller had already used the stack up.
     */
    private static final int SHALLOW_DEPTH = 64;

    byte[] array;
    int position;
    int depth;
    /** The largest {@link #depth} reached so far. */
    int deepest;

    public ReadObject(byte[] array) {
      this(array, 2);
    }

    public ReadObject(byte[] array, int position) {
      this.array = array;
      this.position = position;
    }

    /**
     * @param exprType
     * @return
     */
    protected IExpr internalRead(byte exprType) throws AbortException {
      byte value;
      int length;
      switch (exprType) {
        case WXF_CONSTANTS.Integer8:
          value = array[position++];
          return F.ZZ(value);
        case WXF_CONSTANTS.Integer16:
          ByteBuffer b16 = ByteBuffer.wrap(array, position, 2);
          b16.order(ByteOrder.LITTLE_ENDIAN);
          short v = b16.getShort();
          position += 2;
          return F.ZZ(v);
        case WXF_CONSTANTS.Integer32:
          ByteBuffer b32 = ByteBuffer.wrap(array, position, 4);
          b32.order(ByteOrder.LITTLE_ENDIAN);
          int iValue = b32.getInt();
          position += 4;
          return F.ZZ(iValue);
        case WXF_CONSTANTS.Integer64:
          ByteBuffer b64 = ByteBuffer.wrap(array, position, 8);
          b64.order(ByteOrder.LITTLE_ENDIAN);
          long lValue = b64.getLong();
          position += 8;
          return F.ZZ(lValue);
        case WXF_CONSTANTS.BigInteger:
          length = parseLength();
          StringBuilder bigIntegerString = new StringBuilder();
          for (int i = 0; i < length; i++) {
            char ch = (char) array[position++];
            bigIntegerString.append(ch);
          }
          return F.ZZ(new BigInteger(bigIntegerString.toString()));
        case WXF_CONSTANTS.BigReal:
          length = parseLength(); // (int) array[position++];
          StringBuilder brStr = new StringBuilder();
          for (int i = 0; i < length; i++) {
            brStr.append((char) array[position++]);
          }
          IExpr bigReal = ApfloatNum.fromBigRealString(brStr.toString());
          if (bigReal.isPresent()) {
            return bigReal;
          }
          break;
        case WXF_CONSTANTS.Real64:
          double real64 = parseDouble();
          return F.num(real64);
        case WXF_CONSTANTS.PackedArray:
          return readPackedArray();
        case WXF_CONSTANTS.RawArray:
          return readNumericArray();
        case WXF_CONSTANTS.Symbol:
          return readSymbol();
        case WXF_CONSTANTS.Function:
          length = parseLength(); // (int) array[position++];
          IASTAppendable ast = F.ast(F.NIL, length);
          ast.set(0, readExpr());
          for (int i = 0; i < length; i++) {
            ast.append(readExpr());
          }
          IExpr head = ast.head();
          if (head == S.Complex || head == S.Rational || head == S.Pattern || head == S.Optional) {
            // head == F.Blank ||
            // head == F.BlankSequence ||
            // head == F.BlankNullSequence) {
            IFunctionEvaluator evaluator = ((IBuiltInSymbol) head).getEvaluator();
            IExpr temp = evaluator.evaluate(ast, EvalEngine.get());
            if (temp.isPresent()) {
              return temp;
            }
          }
          return ast;
        case WXF_CONSTANTS.Association:
          length = parseLength();
          ASTAssociation assoc = new ASTAssociation();
          for (int i = 0; i < length; i++) {
            value = array[position++];
            IExpr ruleHead = S.Rule;
            if (value == WXF_CONSTANTS.RuleDelayed) {
              ruleHead = S.RuleDelayed;
            }
            IExpr arg1 = readExpr();
            IExpr arg2 = readExpr();
            assoc.appendRule(F.binaryAST2(ruleHead, arg1, arg2));
          }
          return assoc;
        case WXF_CONSTANTS.String:
          // the length counts bytes of UTF-8, not characters
          length = parseLength();
          String str = new String(array, position, length, StandardCharsets.UTF_8);
          position += length;
          return F.stringx(str);
        case WXF_CONSTANTS.BinaryString:
          length = parseLength();
          byte[] bArray = new byte[length];
          System.arraycopy(array, position, bArray, 0, length);
          position += length;
          return ByteArrayExpr.newInstance(bArray);
      }
      throw AbortException.ABORTED;
    }

    private double parseDouble() {
      return Double.longBitsToDouble(parseInteger64());
    }

    private float parseFloat() {
      return Float.intBitsToFloat(parseInteger32());
    }

    private short parseInteger16() {
      int bits = 0;
      position += 2;
      int pos2 = position - 1;
      bits = ((array[pos2--] & 0xFF) << 8) | (array[pos2--] & 0xFF);
      return (short) (bits);
    }

    private int parseInteger32() {
      int bits = 0;
      position += 4;
      // CPD-OFF unrolled little-endian byte decoding
      int pos2 = position - 1;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF));
      return bits;
    }

    private long parseInteger64() {
    // CPD-ON
      long bits = 0;
      position += 8;
      // CPD-OFF unrolled little-endian byte decoding
      int pos2 = position - 1;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF)) << 8;
      bits = (bits | (array[pos2--] & 0xFF));
      return bits;
    }

    private int parseInteger8() {
    // CPD-ON
      byte b = array[position++];
      return b;
    }

    /**
     * A length or a count: of bytes, of arguments or of a dimension. Every counted item takes at
     * least one byte of the input, so a value larger than the bytes left is corrupt - refusing it
     * keeps a few bytes from allocating gigabytes.
     */
    protected int parseLength() {
      int length = parseVarintValue();
      if (length < 0 || length > array.length - position) {
        throw AbortException.ABORTED;
      }
      return length;
    }

    /** A varint that is not a length, such as a symbol id. */
    protected int parseVarintValue() {
      int[] result = WXFVarint.parseVarint(array, position);
      position = result[1];
      return result[0];
    }

    /**
     * The dimensions of a packed or numeric array whose elements take <code>elementBytes</code> each,
     * refused if the elements need more bytes than are left.
     */
    private int[] parseDimensions(int elementBytes) {
      int rank = parseLength();
      int[] dimensions = new int[rank];
      long size = 1;
      for (int i = 0; i < rank; i++) {
        dimensions[i] = parseLength();
        size *= dimensions[i];
        if (size * elementBytes > array.length - position) {
          throw AbortException.ABORTED;
        }
      }
      return dimensions;
    }

    /** The bytes one element of a numeric array of type <code>arrayType</code> takes. */
    private static int numericElementBytes(byte arrayType) {
      switch (arrayType) {
        case NumericArrayExpr.Integer8:
        case NumericArrayExpr.UnsignedInteger8:
          return 1;
        case NumericArrayExpr.Integer16:
        case NumericArrayExpr.UnsignedInteger16:
          return 2;
        case NumericArrayExpr.Integer32:
        case NumericArrayExpr.UnsignedInteger32:
        case NumericArrayExpr.Real32:
          return 4;
        case NumericArrayExpr.Integer64:
        case NumericArrayExpr.UnsignedInteger64:
        case NumericArrayExpr.Real64:
        case NumericArrayExpr.ComplexReal32:
          return 8;
        case NumericArrayExpr.ComplexReal64:
          return 16;
        default:
          throw AbortException.ABORTED;
      }
    }

    /**
     * Read an object from the input stream.
     *
     * @return {@link F#NIL} if the byte array is <code>null</code> or not valid.
     * @throws StackOverflowError if the caller left too little stack to read the input
     */
    public IExpr read() {
      try {
        return readExpr();
      } catch (RuntimeException rex) {
        // truncated or corrupt input: an index past the end, a malformed number, an abort
        Errors.rethrowsInterruptException(rex);
      } catch (StackOverflowError soe) {
        if (deepest <= SHALLOW_DEPTH) {
          // not the input's fault: the evaluation reports it as an exceeded recursion limit
          throw soe;
        }
        // nested deeper than this thread's stack holds
      }
      return F.NIL;
    }

    /** Read one nested expression; a corrupt input throws. */
    protected IExpr readExpr() {
      if (++depth > MAX_DEPTH) {
        throw AbortException.ABORTED;
      }
      deepest = Math.max(deepest, depth);
      try {
        return internalRead(array[position++]);
      } finally {
        depth--;
      }
    }

    private IExpr readNumericArray() throws AbortException {
      byte arrayType = array[position++];
      int[] dimensions = parseDimensions(numericElementBytes(arrayType));
      int size = 1;
      for (int dimension : dimensions) {
        size *= dimension;
      }

      switch (arrayType) {
        case NumericArrayExpr.Integer8:
        case NumericArrayExpr.UnsignedInteger8: {
          byte[] byteArr = new byte[size];
          System.arraycopy(array, position, byteArr, 0, size);
          position += size;
          return NumericArrayExpr.newInstance(byteArr, dimensions, arrayType);
        }
        case NumericArrayExpr.Integer16:
        case NumericArrayExpr.UnsignedInteger16: {
          short[] shortArr = new short[size];
          for (int i = 0; i < size; i++) {
            shortArr[i] = parseInteger16();
          }
          return NumericArrayExpr.newInstance(shortArr, dimensions, arrayType);
        }
        case NumericArrayExpr.Integer32:
        case NumericArrayExpr.UnsignedInteger32: {
          int[] intArr = new int[size];
          for (int i = 0; i < size; i++) {
            intArr[i] = parseInteger32();
          }
          return NumericArrayExpr.newInstance(intArr, dimensions, arrayType);
        }
        case NumericArrayExpr.Integer64:
        case NumericArrayExpr.UnsignedInteger64: {
          long[] longArr = new long[size];
          for (int i = 0; i < size; i++) {
            longArr[i] = parseInteger64();
          }
          return NumericArrayExpr.newInstance(longArr, dimensions, arrayType);
        }
        case NumericArrayExpr.Real32: {
          float[] floatArr = new float[size];
          for (int i = 0; i < size; i++) {
            floatArr[i] = parseFloat();
          }
          return NumericArrayExpr.newInstance(floatArr, dimensions, arrayType);
        }
        case NumericArrayExpr.Real64: {
          double[] doubleArr = new double[size];
          for (int i = 0; i < size; i++) {
            doubleArr[i] = parseDouble();
          }
          return NumericArrayExpr.newInstance(doubleArr, dimensions, arrayType);
        }
        case NumericArrayExpr.ComplexReal32: {
          int doubledSize = size * 2;
          float[] floatArr = new float[doubledSize];
          int i = 0;
          while (i < doubledSize) {
            floatArr[i++] = parseFloat();
            floatArr[i++] = parseFloat();
          }
          return NumericArrayExpr.newInstance(floatArr, dimensions, arrayType);
        }
        case NumericArrayExpr.ComplexReal64: {
          int doubledSize = size * 2;
          double[] doubleArr = new double[doubledSize];
          int i = 0;
          while (i < doubledSize) {
            doubleArr[i++] = parseDouble();
            doubleArr[i++] = parseDouble();
          }
          return NumericArrayExpr.newInstance(doubleArr, dimensions, arrayType);
        }
      }
      throw AbortException.ABORTED;
    }

    /**
     * A packed array: its value type, rank, dimensions and the elements in row-major order, rebuilt
     * as nested lists. A packed array holds signed integers of 8 to 64 bits, reals of 32 or 64 bits
     * or complex numbers of two such reals; an unsigned type is refused. A vector or matrix of
     * 64-bit reals becomes an {@link ASTRealVector} or {@link ASTRealMatrix}.
     */
    private IExpr readPackedArray() throws AbortException {
      byte arrayType = array[position++];
      switch (arrayType) {
        case NumericArrayExpr.Integer8:
        case NumericArrayExpr.Integer16:
        case NumericArrayExpr.Integer32:
        case NumericArrayExpr.Integer64:
        case NumericArrayExpr.Real32:
        case NumericArrayExpr.Real64:
        case NumericArrayExpr.ComplexReal32:
        case NumericArrayExpr.ComplexReal64:
          break;
        default:
          throw AbortException.ABORTED;
      }
      int[] dimensions = parseDimensions(numericElementBytes(arrayType));
      int rank = dimensions.length;
      if (rank == 0) {
        // a packed array is a list
        throw AbortException.ABORTED;
      }
      if (arrayType == NumericArrayExpr.Real64) {
        if (rank == 1) {
          double[] vector = new double[dimensions[0]];
          for (int i = 0; i < vector.length; i++) {
            vector[i] = parseDouble();
          }
          return new ASTRealVector(vector, false);
        }
        if (rank == 2) {
          double[][] matrix = new double[dimensions[0]][dimensions[1]];
          for (int i = 0; i < dimensions[0]; i++) {
            for (int j = 0; j < dimensions[1]; j++) {
              matrix[i][j] = parseDouble();
            }
          }
          return new ASTRealMatrix(matrix, false);
        }
      }
      return readPackedLevel(arrayType, dimensions, 0);
    }

    /** The elements of one level of a packed array, read in row-major order. */
    private IAST readPackedLevel(byte arrayType, int[] dimensions, int level) {
      int length = dimensions[level];
      IASTAppendable list = F.ListAlloc(length);
      if (level + 1 < dimensions.length) {
        for (int i = 0; i < length; i++) {
          list.append(readPackedLevel(arrayType, dimensions, level + 1));
        }
      } else {
        for (int i = 0; i < length; i++) {
          list.append(readPackedElement(arrayType));
        }
      }
      return list;
    }

    private IExpr readPackedElement(byte arrayType) {
      switch (arrayType) {
        case NumericArrayExpr.Integer8:
          return F.ZZ(parseInteger8());
        case NumericArrayExpr.Integer16:
          return F.ZZ(parseInteger16());
        case NumericArrayExpr.Integer32:
          return F.ZZ(parseInteger32());
        case NumericArrayExpr.Integer64:
          return F.ZZ(parseInteger64());
        case NumericArrayExpr.Real32:
          return F.num(parseFloat());
        case NumericArrayExpr.Real64:
          return F.num(parseDouble());
        case NumericArrayExpr.ComplexReal32: {
          double re = parseFloat();
          return F.complexNum(re, parseFloat());
        }
        case NumericArrayExpr.ComplexReal64: {
          double re = parseDouble();
          return F.complexNum(re, parseDouble());
        }
        default:
          throw AbortException.ABORTED;
      }
    }

    private IExpr readSymbol() {
      // a name is UTF-8 and its length counts bytes: \[Theta] takes two
      int length = parseLength();
      String lcSymbolName = new String(array, position, length, StandardCharsets.UTF_8);
      position += length;
      int contextStart = 0;
      int contextEnd = lcSymbolName.lastIndexOf('`') + 1;
      String contextName = "";
      if (contextEnd > contextStart) {
        contextName = lcSymbolName.substring(0, contextEnd);
        lcSymbolName = lcSymbolName.substring(contextEnd);
      }
      EvalEngine engine = EvalEngine.get();
      if (engine.isRelaxedSyntax()) {
        if (lcSymbolName.length() > 1) {
          // use the lower case string here to use it as associated class
          // name in package org.matheclipse.core.reflection.system
          lcSymbolName = lcSymbolName.toLowerCase(Locale.ENGLISH);
        }
      }
      if (contextEnd == contextStart || contextName.equals(Context.SYSTEM_CONTEXT_NAME)) {
        // use System Context
        ISymbol sym = Context.SYSTEM.get(lcSymbolName);
        if (sym != null) {
          return sym;
        }
      } else if (contextName.equals(Context.RUBI_STR)) {
        // use Rubi Context
        return F.$rubi(lcSymbolName);
        // ISymbol sym = Context.SYSTEM.get(lcSymbolName);
        // if (sym != null) {
        // return sym;
        // }
      }
      ContextPath contextPath = engine.getContextPath();
      Context context = contextPath.getContext(contextName);
      return ContextPath.getSymbol(lcSymbolName, context, engine.isRelaxedSyntax());
    }
  }

  private static class WriteInternalObject extends WriteObject {

    public WriteInternalObject() {
      super();
    }

    @Override
    public void write(IExpr arg1) throws IOException {
      Short exprID = S.GLOBAL_IDS_MAP.get(arg1);
      if (exprID != null) {
        stream.write(WXF_CONSTANTS.InternalExprID);
        stream.write(WXFVarint.varintBytes(exprID));
        return;
      }
      super.write(arg1);
    }
  }

  private static class WriteObject implements Closeable {
    ByteArrayOutputStream stream;

    public WriteObject() {
      this(new ByteArrayOutputStream());
    }

    public WriteObject(ByteArrayOutputStream stream) {
      this.stream = stream;
      stream.write('8');
      stream.write(':');
    }

    @Override
    public void close() throws IOException {
      stream.close();
    }

    public byte[] toByteArray() {
      return stream.toByteArray();
    }

    public void write(IExpr arg1) throws IOException {
      // argument dispatching
      final int hier = arg1.hierarchy();
      switch (hier) {
        case IExpr.ASTID:
        case IExpr.INTERVALID:
        case IExpr.INTERVALSETID:
          writeAST(arg1);
          return;
        case IExpr.BLANKID:
          writeBlank(arg1);
          return;
        case IExpr.SYMBOLID:
          writeSymbol(arg1);
          return;
        case IExpr.COMPLEXID:
          writeAST2(S.Complex, ((IComplex) arg1).re(), ((IComplex) arg1).im());
          return;
        case IExpr.INTEGERID:
          writeInteger(arg1);
          return;
        case IExpr.FRACTIONID:
          writeAST2(S.Rational, ((IRational) arg1).numerator(), ((IRational) arg1).denominator());
          return;
        case IExpr.DOUBLEID:
          writeReal((INum) arg1, false);
          return;
        case IExpr.DOUBLECOMPLEXID:
          writeComplexNum((IComplexNum) arg1);
          return;
        case IExpr.GRAPHEXPRID:
          writeAST(((IGraphExpr) arg1).fullForm());
          return;
        case IExpr.BYTEARRAYID:
          writeBinaryString((ByteArrayExpr) arg1);
          return;

        case IExpr.NUMERICARRAYID:
          writeNumericArray((NumericArrayExpr) arg1);
          return;
        case IExpr.PATTERNID:
          writePattern(arg1);
          return;
        case IExpr.PATTERNNESTEDID:
          writePattern(arg1);
          return;
        case IExpr.PATTERNSEQUENCEID:
          writePattern(arg1);
          return;
        case IExpr.SERIESID:
          writeSeriesData(arg1);
          return;
        case IExpr.SPARSEARRAYID:
          writeSparseArray((SparseArrayExpr) arg1);
          return;
        case IExpr.DATASETID:
          writeAST(((IASTDataset) arg1).dataForm());
          return;
        case IExpr.DATEOBJECTEXPRID:
          writeAST(((DateObjectExpr) arg1).fullForm());
          return;
        case IExpr.TIMEOBJECTEXPRID:
          writeAST(((TimeObjectExpr) arg1).fullForm());
          return;

        case IExpr.STRINGID:
          writeString(arg1);
          return;

        default:
          throw new IllegalArgumentException("WL.class hierarchy ID " + hier + " not implemented.");
      }
    }

    private void writeAST(IExpr arg1) throws IOException {
      IAST ast = (IAST) arg1;
      if (ast instanceof ASTRealVector) {
        RealVector vector = ((ASTRealVector) ast).getRealVector();
        stream.write(WXF_CONSTANTS.PackedArray);
        stream.write(NumericArrayExpr.Real64);
        WXFVarint.writePackedReal64(vector, stream::write);
        return;
      } else if (ast instanceof ASTRealMatrix) {
        RealMatrix matrix = ((ASTRealMatrix) ast).getRealMatrix();
        stream.write(WXF_CONSTANTS.PackedArray);
        stream.write(NumericArrayExpr.Real64);
        WXFVarint.writePackedReal64(matrix, stream::write);
        return;
      } else if (ast instanceof ASTAssociation) {
        // <|a->b, c:>d,...|>
        stream.write(WXF_CONSTANTS.Association);
        stream.write(WXFVarint.varintBytes(ast.argSize()));
        for (int i = 1; i < ast.size(); i++) {
          IAST rule = (IAST) ast.getRule(i);
          if (rule.isRuleDelayed()) {
            stream.write(WXF_CONSTANTS.RuleDelayed);
          } else {
            stream.write(WXF_CONSTANTS.Rule);
          }
          write(rule.arg1());
          write(rule.arg2());
        }
        return;
      }
      stream.write(WXF_CONSTANTS.Function);
      stream.write(WXFVarint.varintBytes(ast.argSize()));
      for (int i = 0; i < ast.size(); i++) {
        write(ast.get(i));
      }
    }

    private void writeAST0(IExpr head) throws IOException {
      stream.write(WXF_CONSTANTS.Function);
      stream.write(0);
      write(head);
    }

    private void writeAST1(IExpr head, IExpr arg1) throws IOException {
      stream.write(WXF_CONSTANTS.Function);
      stream.write(1);
      write(head);
      write(arg1);
    }

    private void writeAST2(IExpr head, IExpr arg1, IExpr arg2) throws IOException {
      stream.write(WXF_CONSTANTS.Function);
      stream.write(2);
      write(head);
      write(arg1);
      write(arg2);
    }

    private void writeBinaryString(ByteArrayExpr arg1) throws IOException {
      byte[] bArray = arg1.toData();
      int size = bArray.length;
      stream.write(WXF_CONSTANTS.BinaryString);
      stream.write(WXFVarint.varintBytes(size));
      stream.write(bArray, 0, size);
    }

    private void writeBlank(IExpr arg1) throws IOException {
      IPattern blank = (IPattern) arg1;
      IExpr blankCondition = blank.getHeadTest();
      // IExpr blankDef = blank.getOptionalValue();
      // if (blankDef != null) {
      // blank = F.$b();
      // writeAST2(F.Optional, blank, blankDef);
      // } else
      if (blank.isPatternDefault()) {
        blank = F.$b();
        writeAST1(S.Optional, blank);
      } else if (blankCondition != null) {
        writeAST1(S.Blank, blankCondition);
      } else {
        writeAST0(S.Blank);
      }
    }

    private void writeComplexNum(IComplexNum z) throws IOException {
      final IReal re = z.re();
      final IReal im = z.im();
      if (!(re instanceof INum) || !(im instanceof INum)) {
        writeAST2(S.Complex, re, im);
        return;
      }
      // both parts in the same form: a part in the range of a double keeps the digits it has
      final boolean bigReal = isBigReal(re) || isBigReal(im);
      stream.write(WXF_CONSTANTS.Function);
      stream.write(2);
      write(S.Complex);
      writeReal((INum) re, bigReal);
      writeReal((INum) im, bigReal);
    }

    private static boolean isBigReal(IExpr x) {
      return x instanceof ApfloatNum && ((ApfloatNum) x).bigRealString(false) != null;
    }

    /**
     * Write a machine number in 8 bytes, and the digits of an arbitrary-precision number.
     *
     * @param bigReal write the digits also if a <code>double</code> can hold the number
     */
    private void writeReal(INum x, boolean bigReal) throws IOException {
      final String digits =
          x instanceof ApfloatNum ? ((ApfloatNum) x).bigRealString(bigReal) : null;
      if (digits == null) {
        stream.write(WXF_CONSTANTS.Real64);
        writeDouble(x.doubleValue());
        return;
      }
      final byte[] bytes = digits.getBytes(StandardCharsets.US_ASCII);
      stream.write(WXF_CONSTANTS.BigReal);
      stream.write(WXFVarint.varintBytes(bytes.length));
      stream.write(bytes, 0, bytes.length);
    }

    private void writeDouble(double d) {
      WXFVarint.writeDoubleLE(d, stream::write);
    }

    private void writeFloat(float f) {
      int bits = Float.floatToIntBits(f);
      stream.write((byte) (bits & 0x000000ff));
      stream.write((byte) ((bits >> 8) & 0x000000ff));
      stream.write((byte) ((bits >> 16) & 0x000000ff));
      stream.write((byte) ((bits >> 24) & 0x000000ff));
    }


    private void writeInteger(IExpr arg1) throws IOException {
      IInteger s = (IInteger) arg1;
      if (s instanceof IntegerSym) {
        int bits = ((IntegerSym) s).intValue();
        if (Byte.MIN_VALUE <= bits && bits <= Byte.MAX_VALUE) {
          stream.write(WXF_CONSTANTS.Integer8);
          stream.write((byte) bits);
        } else if (Short.MIN_VALUE <= bits && bits <= Short.MAX_VALUE) {
          stream.write(WXF_CONSTANTS.Integer16);
          writeInteger16((short) bits);
        } else {
          stream.write(WXF_CONSTANTS.Integer32);
          writeInteger32(bits);
        }
      } else if (s instanceof BigIntegerSym) {
        try {
          long bits = ((BigIntegerSym) s).toLong();
          stream.write(WXF_CONSTANTS.Integer64);
          writeInteger64(bits);
        } catch (ArithmeticException ae) {
          String big = ((BigIntegerSym) s).toBigNumerator().toString();
          stream.write(WXF_CONSTANTS.BigInteger);
          stream.write(WXFVarint.varintBytes(big.length()));
          for (int i = 0; i < big.length(); i++) {
            stream.write(big.charAt(i));
          }
        }
      }
    }

    private void writeInteger16(short bits) {
      stream.write((byte) (bits & 0xFF));
      stream.write((byte) ((bits >> 8) & 0xFF));
    }

    private void writeInteger32(int bits) {

      stream.write((byte) (bits & 0xFF));
      stream.write((byte) ((bits >> 8) & 0xFF));
      stream.write((byte) ((bits >> 16) & 0xFF));
      stream.write((byte) ((bits >> 24) & 0xFF));
    }

    private void writeInteger64(long bits) {

      stream.write((byte) (bits & 0xFF));
      stream.write((byte) ((bits >> 8) & 0x00000000000000ff));
      stream.write((byte) ((bits >> 16) & 0x00000000000000ff));
      stream.write((byte) ((bits >> 24) & 0x00000000000000ff));
      stream.write((byte) ((bits >> 32) & 0x00000000000000ff));
      stream.write((byte) ((bits >> 40) & 0x00000000000000ff));
      stream.write((byte) ((bits >> 48) & 0x00000000000000ff));
      stream.write((byte) ((bits >> 56) & 0x00000000000000ff));
    }

    private void writeInteger8(byte bits) {
      stream.write(bits);
    }

    private void writeNumericArray(NumericArrayExpr numericArray) throws IOException {
      byte arrayType = numericArray.getType();
      byte[] buf = new byte[] {WXF_CONSTANTS.RawArray, arrayType};
      stream.write(buf);
      writeNumericArrayData(arrayType, numericArray);
    }

    private void writeNumericArrayData(byte arrayType, NumericArrayExpr numericArray)
        throws IOException {
      int[] dimensions = numericArray.getDimension();
      int rank = dimensions.length;
      stream.write(WXFVarint.varintBytes(rank));
      int size = 1;
      for (int i = 0; i < rank; i++) {
        stream.write(WXFVarint.varintBytes(dimensions[i]));
        size *= dimensions[i];
      }

      switch (arrayType) {
        case NumericArrayExpr.Integer8:
        case NumericArrayExpr.UnsignedInteger8: {
          byte[] byteArr = (byte[]) numericArray.toData();
          stream.write(byteArr, 0, size);
          return;
        }
        case NumericArrayExpr.Integer16:
        case NumericArrayExpr.UnsignedInteger16: {
          short[] shortArr = (short[]) numericArray.toData();
          for (int i = 0; i < shortArr.length; i++) {
            writeInteger16(shortArr[i]);
          }
          return;
        }
        case NumericArrayExpr.Integer32:
        case NumericArrayExpr.UnsignedInteger32: {
          int[] intArr = (int[]) numericArray.toData();
          for (int i = 0; i < intArr.length; i++) {
            writeInteger32(intArr[i]);
          }
          return;
        }
        case NumericArrayExpr.Integer64:
        case NumericArrayExpr.UnsignedInteger64: {
          long[] longArr = (long[]) numericArray.toData();
          for (int i = 0; i < longArr.length; i++) {
            writeInteger64(longArr[i]);
          }
          return;
        }
        case NumericArrayExpr.Real32: {
          float[] floatArr = (float[]) numericArray.toData();
          for (int i = 0; i < floatArr.length; i++) {
            writeFloat(floatArr[i]);
          }
          return;
        }
        case NumericArrayExpr.Real64: {
          double[] doubleArr = (double[]) numericArray.toData();
          for (int i = 0; i < doubleArr.length; i++) {
            writeDouble(doubleArr[i]);
          }
          return;
        }
        case NumericArrayExpr.ComplexReal32: {
          float[] floatArr = (float[]) numericArray.toData();
          int doubledSize = floatArr.length;
          int i = 0;
          while (i < doubledSize) {
            writeFloat(floatArr[i++]);
          }
          return;
        }
        case NumericArrayExpr.ComplexReal64: {
          double[] doubleArr = (double[]) numericArray.toData();
          int doubledSize = doubleArr.length;
          int i = 0;
          while (i < doubledSize) {
            writeDouble(doubleArr[i++]);
          }
          return;
        }
        default:
          throw new UnsupportedEncodingException();
      }
    }

    private void writePackedArray(IAST list) throws IOException {
      NumericArrayExpr numericArray =
          NumericArrayExpr.newListByType(list, NumericArrayExpr.UNDEFINED, S.Integers);
      if (numericArray != null) {
        stream.write(WXF_CONSTANTS.PackedArray);
        byte arrayType = numericArray.getType();
        stream.write(arrayType);
        writeNumericArrayData(arrayType, numericArray);
      } else {
        write(list);
      }
    }

    private void writePattern(IExpr arg1) throws IOException {
      if (arg1 instanceof IPatternSequence) {
        IPatternSequence pat = (IPatternSequence) arg1;
        IExpr condition = pat.getHeadTest();
        ISymbol symbol = pat.getSymbol();
        if (symbol == null) {
          if (pat.isNullSequence()) {
            if (condition != null) {
              writeAST1(S.BlankNullSequence, condition);
            } else {
              writeAST0(S.BlankNullSequence);
            }
          } else {
            if (condition != null) {
              writeAST1(S.BlankSequence, condition);
            } else {
              writeAST0(S.BlankSequence);
            }
          }
        } else {
          if (pat.isNullSequence()) {
            if (condition != null) {
              writeAST2(S.Pattern, pat.getSymbol(), F.BlankNullSequence(condition));
            } else {
              writeAST2(S.Pattern, pat.getSymbol(), F.headAST0(S.BlankNullSequence));
            }
          } else {
            if (condition != null) {
              writeAST2(S.Pattern, pat.getSymbol(), F.BlankSequence(condition));
            } else {
              writeAST2(S.Pattern, pat.getSymbol(), F.headAST0(S.BlankSequence));
            }
          }
        }
      } else {
        IPattern pat = (IPattern) arg1;
        IExpr condition = pat.getHeadTest();
        // IExpr def = pat.getOptionalValue();
        // if (def != null) {
        // pat = F.$p(pat.getSymbol());
        // writeAST2(F.Optional, pat, def);
        // } else
        if (pat.isPatternDefault()) {
          pat = F.$p(pat.getSymbol());
          writeAST1(S.Optional, pat);
        } else if (condition != null) {
          writeAST2(S.Pattern, pat.getSymbol(), F.Blank(condition));
        } else {
          writeAST2(S.Pattern, pat.getSymbol(), F.headAST0(S.Blank));
        }
      }
    }

    private void writeSeriesData(IExpr arg1) throws IOException {
      ASTSeriesData ast = (ASTSeriesData) arg1;
      stream.write(WXF_CONSTANTS.Function);
      stream.write(WXFVarint.varintBytes(ast.argSize()));
      for (int i = 0; i < ast.size(); i++) {
        write(ast.get(i));
      }
    }

    private void writeSparseArray(SparseArrayExpr sparseArray) throws IOException {
      IAST fullForm = sparseArray.fullForm();

      if (fullForm.size() == 5) {
        stream.write(WXF_CONSTANTS.Function);
        stream.write(WXFVarint.varintBytes(fullForm.argSize()));
        write(fullForm.head());
        write(fullForm.arg1());
        writePackedArray((IAST) fullForm.arg2());
        // sparse array default value:
        write(fullForm.arg3());
        // sparse array structure:
        IAST list = (IAST) fullForm.arg4();
        stream.write(WXF_CONSTANTS.Function);
        stream.write(WXFVarint.varintBytes(list.argSize()));
        write(S.List);
        write(list.arg1());

        IAST list2 = (IAST) list.arg2();
        stream.write(WXF_CONSTANTS.Function);
        stream.write(WXFVarint.varintBytes(list2.argSize()));
        write(S.List);
        writePackedArray((IAST) list2.arg1());
        writePackedArray((IAST) list2.arg2());

        writePackedArray((IAST) list.arg3());
      } else {
        write(fullForm);
      }
    }

    private void writeString(IExpr arg1) throws IOException {
      IStringX s = (IStringX) arg1;
      // UTF-8, with the length in bytes: one byte per char cut every character above U+00FF down
      // to its low byte, and \[Theta] crossed a kernel link as U+FFB8
      byte[] str = s.toString().getBytes(StandardCharsets.UTF_8);
      stream.write(WXF_CONSTANTS.String);
      stream.write(WXFVarint.varintBytes(str.length));
      stream.write(str);
    }

    private void writeSymbol(IExpr arg1) throws IOException {
      ISymbol s = (ISymbol) arg1;
      Context context = s.getContext();
      final String str;
      if (s instanceof FormalSymbol) {
        // \[FormalK] and not k, which would read back as Global`k
        str = ((FormalSymbol) s).wolframSymbolName();
      } else if (context == Context.SYSTEM) {
        str = s.toString();
      } else {
        // completeContextName(), not getContextName(): a context begun with a relative name knows
        // itself as `Internal` and only its parent chain says which `Internal` it is. Writing the
        // short name puts every package's private context under one name on the wire.
        str = context.completeContextName() + s.getSymbolName();
      }
      byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
      stream.write(WXF_CONSTANTS.Symbol);
      stream.write(WXFVarint.varintBytes(bytes.length));
      stream.write(bytes);
    }
  }

  /** The WXF tokens, shared with {@link KryoUtil}. */
  static class WXF_CONSTANTS {
    static final byte Function = 'f';
    static final byte Symbol = 's';
    static final byte String = 'S';
    static final byte BinaryString = 'B';
    static final byte Integer8 = 'C';
    static final byte Integer16 = 'j';
    static final byte Integer32 = 'i';
    static final byte Integer64 = 'L';
    static final byte Real64 = 'r';
    static final byte BigInteger = 'I';
    static final byte BigReal = 'R';
    static final byte PackedArray = (byte) 0xC1;
    static final byte RawArray = (byte) 0xC2;
    static final byte Association = 'A';
    static final byte Rule = '-';
    static final byte RuleDelayed = ':';

    /**
     * Internal proprietary format token for serializing predefined &quot;constant&quot; Symja
     * expressions like built-in symbols, pattern objects, constant numbers, ...
     *
     * <p>
     * Use only with methods {@link WL#serializeInternal(IExpr)} or
     * {@link WL#deserializeInternal(byte[])}
     */
    static final byte InternalExprID = (byte) 0xD1;
  }

  /**
   * <code>true</code> if the bytes start with the header of WXF (<code>8:</code>) or of compressed
   * WXF (<code>8C:</code>).
   */
  public static boolean isWXF(byte[] bArray) {
    return isCompressedWXF(bArray)
        || (bArray != null && bArray.length > 2 && bArray[0] == '8' && bArray[1] == ':');
  }

  /** <code>true</code> if the bytes start with the compressed WXF header <code>8C:</code>. */
  private static boolean isCompressedWXF(byte[] bArray) {
    return bArray != null && bArray.length > 3 && bArray[0] == '8' && bArray[1] == 'C'
        && bArray[2] == ':';
  }

  /**
   * Deserialize the byte array to an {@link IExpr} expression.
   *
   * <p>
   * Compressed WXF - the header <code>8C:</code> followed by the zlib-compressed body of the
   * expression - is inflated first.
   *
   * @param bArray
   * @return {@link F#NIL} if the byte array is <code>null</code>, has no WXF header or is not valid.
   */
  public static IExpr deserialize(byte[] bArray) {
    return deserialize(bArray, true);
  }

  /**
   * Deserialize the byte array to an {@link IExpr} expression.
   *
   * @param bArray
   * @param allowCompressed if <code>false</code> compressed WXF is refused, for a reader that must
   *        not inflate what a peer sends
   * @return {@link F#NIL} if the byte array is <code>null</code>, has no WXF header or is not valid.
   */
  public static IExpr deserialize(byte[] bArray, boolean allowCompressed) {
    if (!isWXF(bArray)) {
      return F.NIL;
    }
    if (isCompressedWXF(bArray)) {
      if (!allowCompressed) {
        return F.NIL;
      }
      byte[] body;
      try {
        body = WMACompress.inflate(java.util.Arrays.copyOfRange(bArray, 3, bArray.length));
      } catch (java.util.zip.DataFormatException dfe) {
        return F.NIL;
      }
      if (body == null || body.length == 0) {
        return F.NIL;
      }
      return new ReadObject(body, 0).read();
    }
    ReadObject ro = new ReadObject(bArray);
    return ro.read();
  }

  /**
   * Deserialize the byte array to an {@link IExpr} expression from internal version dependent
   * format. The format will change on every change in the built-in symbols table.
   *
   * <p>
   * <b>Warning:</b>: Don't use for &quot;outside communication&quot;.
   *
   * @param bArray
   * @return {@link F#NIL} if the byte array is <code>null</code> or not valid.
   */
  public static IExpr deserializeInternal(byte[] bArray) {
    if (bArray == null || bArray.length < 3) {
      return F.NIL;
    }
    ReadInternalObject ro = new ReadInternalObject(bArray);
    return ro.read();
  }

  /**
   * Finds a resource with a given name and if present, deserializes the binary encoded WXF resource
   * to an {@link IExpr} expression.
   *
   * @param resourceName the name of an {@link InputStream}
   * @param internal if <code>true</code> deserialize from internal format
   * @return {@link F#NIL} if the resource cannot be found or the derialization failed.
   */
  public static IExpr deserializeResource(String resourceName, boolean internal) {
    try (InputStream resourceAsStream = Config.class.getResourceAsStream(resourceName)) {
      if (resourceAsStream == null) {
        return F.NIL;
      } else {
        byte[] byteArray = resourceAsStream.readAllBytes();
        return deserializeInternal(byteArray);
      }
    } catch (IOException ex) {
      // `1`.
      throw new ArgumentTypeException("error", F.List("IOException in WL#deserializeResource()."));
    }
  }

  /**
   * Parse a readable binary buffer for a positive varint encoded integer.
   *
   * @return
   */
  public static int[] parseVarint(byte[] array, int position) {
    return WXFVarint.parseVarint(array, position);
  }

  /**
   * Serialize the {@link IExpr} into a byte array in WXF format
   *
   * @param expr
   * @return <code>null</code> if the expression couldn't be serialized
   */
  public static byte[] serialize(IExpr expr) {
    if (expr.isPresent()) {
      try (WriteObject wo = new WriteObject()) {
        wo.write(expr);
        return wo.toByteArray();
      } catch (IOException e) {
        // `1`.
        throw new ArgumentTypeException("error", F.List("IOException in WL#serialize()."));
      }
    }
    return null;
  }

  /**
   * Serialize the {@link IExpr} into a byte array in compressed WXF format: the header
   * <code>8C:</code> followed by the zlib-compressed body of {@link #serialize(IExpr)}.
   *
   * @param expr
   * @return <code>null</code> if the expression couldn't be serialized
   */
  public static byte[] serializeCompressed(IExpr expr) {
    byte[] wxf = serialize(expr);
    if (wxf == null) {
      return null;
    }
    byte[] body = WMACompress.deflate(java.util.Arrays.copyOfRange(wxf, 2, wxf.length));
    byte[] result = new byte[body.length + 3];
    result[0] = '8';
    result[1] = 'C';
    result[2] = ':';
    System.arraycopy(body, 0, result, 3, body.length);
    return result;
  }

  /**
   * Serialize the {@link IExpr} into a byte array in internal version dependent format. The format
   * will change on every change in the built-in symbols table.
   *
   * <p>
   * <b>Warning:</b>: Don't use for &quot;outside communication&quot;.
   *
   * @param expr
   * @return <code>null</code> if the expression couldn't be serialized
   */
  public static byte[] serializeInternal(IExpr expr) {
    if (expr.isPresent()) {
      try (WriteInternalObject wo = new WriteInternalObject()) {
        wo.write(expr);
        return wo.toByteArray();
      } catch (IOException e) {
        // `1`.
        throw new ArgumentTypeException("error", F.List("IOException in WL#serializeInternal()."));
      }
    }
    return null;
  }

  /**
   * Convert <code>List(<byte values>)</code> to Java byte array.
   *
   * @param list
   * @return <code>null</code> if the list is nota a list of bytes
   */
  public static byte[] toByteArray(IAST list) {
    byte[] result = new byte[list.argSize()];
    for (int i = 1; i < list.size(); i++) {
      if (list.get(i).isInteger()) {
        final int val = list.get(i).toIntDefault();
        if (val >= 0 && val < 256) {
          result[i - 1] = (byte) val;
          continue;
        }
      }
      return null;
    }
    return result;
  }

  /**
   * Convert Java byte array to <code>List(<byte values>)</code>.
   *
   * @param bArray
   * @return
   */
  public static IASTMutable toList(byte[] bArray) {
    return ByteArrayExpr.toList(bArray);
  }

  /** Serialize <code>length</code> into varint bytes and return them as a byte array. */
  public static byte[] varintBytes(int length) {
    return WXFVarint.varintBytes(length);
  }
}
