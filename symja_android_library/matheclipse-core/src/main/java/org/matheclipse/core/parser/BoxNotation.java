package org.matheclipse.core.parser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.Characters;
import org.matheclipse.parser.client.Scanner;
import org.matheclipse.parser.client.SyntaxError;

/**
 * The box escapes of the input syntax: <code>\( ... \)</code> writes boxes and
 * <code>\!\( ... \)</code> the expression which the boxes are the typeset form of. A notebook
 * copies a formula or an image as such an escape into plain text, for example
 *
 * <pre>
 * \!\(\*SuperscriptBox[\(x\), \(2\)]\)
 * \!\(\*GraphicsBox[TagBox[RasterBox[CompressedData["..."], ...], BoxForm`ImageTag["Byte"]]]\)
 * \!\(\*Graphics3DBox[TagBox[Raster3DBox[CompressedData["..."], ...], BoxForm`ImageTag["Byte"]]]\)
 * </pre>
 *
 * <p>
 * The text between the delimiters is read in two steps:
 * <ol>
 * <li>{@link #boxes(String, SourceParser)} reads the linear syntax - <code>\^</code>,
 * <code>\_</code>, <code>\/</code>, <code>\@</code>, <code>\+</code>, <code>\&amp;</code>,
 * <code>\%</code>, <code>\`</code>, nested <code>\( ... \)</code> and <code>\*</code> followed by a
 * box expression in ordinary syntax - into a tree of boxes whose leaves are strings.
 * <li>{@link #toExpression(IExpr, SourceParser)} writes the tree as the source it is the typeset
 * form of and parses that: <code>FractionBox[a, b]</code> is <code>(a)/(b)</code>, a
 * <code>RowBox</code> is its strings one after the other. Whatever in the tree is an expression
 * already - the second argument of an <code>InterpretationBox</code>, the image of a
 * <code>GraphicsBox</code> - goes into the source as a placeholder symbol and replaces it after
 * the source is parsed.
 * </ol>
 *
 * <p>
 * Boxes which have no reading here leave the escape unread; the parser then keeps its text in a
 * <code>HoldComplete</code>.
 */
public final class BoxNotation {

  /** Parses source in Mathematica syntax. The parser which meets a box escape supplies it. */
  @FunctionalInterface
  public interface SourceParser {
    IExpr parse(String source) throws SyntaxError;
  }

  /** A box, or a text, which has no reading. */
  private static final class Unreadable extends RuntimeException {
    private static final long serialVersionUID = 1L;

    Unreadable() {
      super(null, null, false, false);
    }
  }

  /** The name of the symbol a value has in the source until the source is parsed. */
  private static final String SLOT = "$BoxSlot";

  /** The operators of the linear syntax, the characters which follow a backslash. */
  private static final String OPERATORS = "^_+&%@/`";

  /** Characters which are an atom of their own in the linear syntax. */
  private static final String PUNCTUATION = "()+-*/=,";

  /** The functions which are written as a mark above their argument. */
  private static final Map<String, String> OVER_ACCENTS = Map.of("_", "OverBar", "\u21C0",
      "OverVector", "^", "OverHat", ".", "OverDot", "~", "OverTilde");

  /** What a character of a box string is in source: an operator, a space, or nothing. */
  private static final Map<Character, String> CODE = new HashMap<Character, String>();

  private static final char SUM = named("Sum");
  private static final char PRODUCT = named("Product");
  private static final char INTEGRAL = named("Integral");
  private static final char DIFFERENTIAL_D = named("DifferentialD");
  private static final char PARTIAL_D = named("PartialD");
  private static final char DEL = named("Del");
  private static final char LIMIT = named("Limit");
  private static final char FOR_ALL = named("ForAll");
  private static final char EXISTS = named("Exists");
  private static final char PRIME = named("Prime");
  private static final char LEFT_BAR = named("LeftBracketingBar");
  private static final char RIGHT_BAR = named("RightBracketingBar");

  static {
    code("Rule", "->");
    code("RuleDelayed", ":>");
    code("Equal", "==");
    code("Prime", "'");
    code("NotEqual", "!=");
    code("LessEqual", "<=");
    code("GreaterEqual", ">=");
    code("And", "&&");
    code("Or", "||");
    code("InvisibleTimes", "*");
    code("IndentingNewLine", "\n");
    for (String name : new String[] {"NoBreak", "InvisibleSpace", "InvisibleComma", "ImplicitPlus",
        "AutoSpace", "NonBreakingSpace", "InvisiblePrefixScriptBase",
        "InvisiblePostfixScriptBase", "Null", "SpanFromLeft", "SpanFromAbove", "SpanFromBoth"}) {
      code(name, "");
    }
    for (String name : new String[] {"ThinSpace", "VeryThinSpace", "MediumSpace", "ThickSpace",
        "NegativeThinSpace", "NegativeVeryThinSpace", "NegativeMediumSpace",
        "NegativeThickSpace"}) {
      code(name, " ");
    }
  }

  private static char named(String name) {
    String character = Characters.NamedCharactersMap.get(name);
    return character == null || character.length() != 1 ? '\0' : character.charAt(0);
  }

  private static void code(String name, String source) {
    char character = named(name);
    if (character != '\0') {
      CODE.put(character, source);
    }
  }

  private final SourceParser parser;

  /** The values which the source has placeholder symbols for. */
  private final List<IExpr> slots = new ArrayList<IExpr>();

  /** How deep the escape which is read is nested in other ones. */
  private int depth;

  /** Escapes nested deeper than this have no reading; the text is input of a user. */
  private static final int MAX_DEPTH = 64;

  /** The names <code>TraditionalForm</code> writes in lower case: <code>sin</code> is Sin. */
  private static final Map<String, String> TRADITIONAL_NAMES = new ConcurrentHashMap<>();

  /** The names which <code>sin^-1</code> is written with: <code>sin</code> is ArcSin. */
  private static final Map<String, String> INVERSE_NAMES = new ConcurrentHashMap<>();

  /** Let the boxes of <code>TraditionalForm</code> read the call <code>written(x)</code>. */
  public static void addTraditionalName(String written, String name) {
    TRADITIONAL_NAMES.put(written, name);
  }

  /** Let the boxes of <code>TraditionalForm</code> read the call <code>written^-1(x)</code>. */
  public static void addInverseName(String written, String name) {
    INVERSE_NAMES.put(written, name);
  }

  /** Whether the boxes are read as <code>TraditionalForm</code>, where f(x) is a call. */
  private boolean traditional = false;

  private BoxNotation(SourceParser parser) {
    this.parser = parser;
  }

  /**
   * The boxes of <code>\( text \)</code>.
   *
   * @return <code>null</code> if the text has no reading
   */
  public static IExpr boxes(String text, SourceParser parser) {
    if (text.trim().isEmpty()) {
      // \(\) is the empty box
      return F.stringx("");
    }
    try {
      return new BoxNotation(parser).notation(text);
    } catch (Unreadable | SyntaxError e) {
      return null;
    }
  }

  /**
   * The expression of <code>\!\( text \)</code>.
   *
   * @return <code>null</code> if the text has no reading
   */
  public static IExpr interpret(String text, SourceParser parser) {
    try {
      if (isPlainSource(text)) {
        // \!\(2 + 2\) is the expression itself
        return parser.parse(text);
      }
      BoxNotation notation = new BoxNotation(parser);
      IExpr boxes = notation.notation(text);
      return boxes == null ? null : notation.expression(boxes);
    } catch (Unreadable | SyntaxError e) {
      return null;
    }
  }

  /**
   * The expression which <code>boxes</code> are the typeset form of.
   *
   * @return <code>null</code> if the boxes have no reading
   */
  public static IExpr toExpression(IExpr boxes, SourceParser parser) {
    return toExpression(boxes, false, parser);
  }

  /**
   * The expression which <code>boxes</code> are the typeset form of.
   *
   * @param traditional whether the boxes are written in <code>TraditionalForm</code>
   * @return <code>null</code> if the boxes have no reading
   */
  public static IExpr toExpression(IExpr boxes, boolean traditional, SourceParser parser) {
    try {
      BoxNotation notation = new BoxNotation(parser);
      notation.traditional = traditional;
      return notation.expression(boxes);
    } catch (Unreadable | SyntaxError e) {
      return null;
    }
  }

  /**
   * The text of an input in <code>TraditionalForm</code> as input source: a name directly followed
   * by an opening parenthesis is a call, <code>sin(x)</code> is <code>Sin[x]</code>, while
   * <code>a (b+c)</code> with a space stays a product. So are <code>f'(x)</code> and
   * <code>f(x)(y)</code>. Comments are kept as they are.
   */
  public static String traditionalSource(String text) {
    StringBuilder buf = new StringBuilder(text.length());
    // the closing bracket of every open parenthesis
    StringBuilder closing = new StringBuilder();
    int i = 0;
    while (i < text.length()) {
      char ch = text.charAt(i);
      if (ch == '"') {
        int end = stringEnd(text, i);
        buf.append(text, i, end);
        i = end;
        continue;
      }
      if (Character.isLetter(ch) || ch == '$') {
        int end = i + 1;
        while (end < text.length() && (Character.isLetterOrDigit(text.charAt(end))
            || text.charAt(end) == '$' || text.charAt(end) == '`')) {
          end++;
        }
        String name = text.substring(i, end);
        int open = callParenthesis(text, end);
        if (open >= 0) {
          buf.append(TRADITIONAL_NAMES.getOrDefault(name, name)).append(text, end, open)
              .append('[');
          closing.append(']');
          i = open + 1;
        } else {
          buf.append(codeText(name));
          i = end;
        }
        continue;
      }
      if (text.startsWith("(*", i)) {
        int end = commentEnd(text, i);
        buf.append(text, i, end);
        i = end;
        continue;
      }
      if (ch == '(') {
        closing.append(')');
        buf.append(ch);
      } else if (ch == ')' && closing.length() > 0) {
        char bracket = closing.charAt(closing.length() - 1);
        buf.append(bracket);
        closing.setLength(closing.length() - 1);
        int open = bracket == ']' ? callParenthesis(text, i + 1) : -1;
        if (open >= 0) {
          // the value of a call is called: f(x)(y)
          buf.append(text, i + 1, open).append('[');
          closing.append(']');
          i = open;
        }
      } else {
        buf.append(codeText(String.valueOf(ch)));
      }
      i++;
    }
    return buf.toString();
  }

  /**
   * The index of the parenthesis which calls the function ending in front of <code>from</code>:
   * only the marks of a derivative and comments may stand between them.
   *
   * @return <code>-1</code> if the function isn't called
   */
  private static int callParenthesis(String text, int from) {
    int i = from;
    while (i < text.length()) {
      if (text.startsWith("(*", i)) {
        i = commentEnd(text, i);
      } else if (text.charAt(i) == '\'') {
        i++;
      } else {
        return text.charAt(i) == '(' ? i : -1;
      }
    }
    return -1;
  }

  /** The index behind the comment which starts at <code>start</code>; comments may be nested. */
  private static int commentEnd(String text, int start) {
    int level = 0;
    int i = start;
    while (i < text.length()) {
      if (text.startsWith("(*", i)) {
        level++;
        i += 2;
      } else if (text.startsWith("*)", i)) {
        i += 2;
        if (--level == 0) {
          return i;
        }
      } else {
        i++;
      }
    }
    return i;
  }

  /**
   * What an escape which has no reading is kept as: its text, as a string would hold it, in
   * <code>HoldComplete</code>.
   */
  public static IExpr unread(String text, boolean interpret) {
    StringBuilder buf = new StringBuilder(text.length() + 3);
    if (interpret) {
      buf.append(Scanner.BOX_BANG);
    }
    buf.append(Scanner.BOX_OPEN);
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if (ch == '\\' && i + 1 < text.length()) {
        char stored = stored(text.charAt(i + 1));
        if (stored != '\0') {
          buf.append(stored);
          i++;
          continue;
        }
      }
      buf.append(ch);
    }
    return F.HoldComplete(F.stringx(buf.append(Scanner.BOX_CLOSE).toString()));
  }

  /** The character a string keeps for the box escape <code>\ch</code>, or <code>0</code>. */
  private static char stored(char ch) {
    switch (ch) {
      case '!':
        return Scanner.BOX_BANG;
      case '(':
        return Scanner.BOX_OPEN;
      case ')':
        return Scanner.BOX_CLOSE;
      case '*':
        return Scanner.BOX_SEPARATOR;
      case '`':
        return Scanner.BOX_FORM;
      default:
        return '\0';
    }
  }

  /**
   * The text of a string as it is written in input: the characters which a string keeps for the
   * box escapes <code>\!</code>, <code>\(</code>, <code>\*</code>, <code>\)</code> and
   * <code>\`</code> are written as these escapes again.
   */
  public static String writeEscapes(String text) {
    StringBuilder buf = null;
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      char ascii = ch == Scanner.BOX_BANG ? '!'
          : ch == Scanner.BOX_OPEN ? '('
              : ch == Scanner.BOX_CLOSE ? ')'
                  : ch == Scanner.BOX_SEPARATOR ? '*' : ch == Scanner.BOX_FORM ? '`' : '\0';
      if (ascii != '\0' && buf == null) {
        buf = new StringBuilder(text.length() + 16).append(text, 0, i);
      }
      if (buf != null) {
        if (ascii != '\0') {
          buf.append('\\').append(ascii);
        } else {
          buf.append(ch);
        }
      }
    }
    return buf == null ? text : buf.toString();
  }

  /**
   * The text of a string as a quoted string literal in ASCII characters: <code>"</code>,
   * <code>\</code>, newline, tab and the other control characters are escaped, a character beyond
   * ASCII is written as named character <code>\[Name]</code>, as <code>\:xxxx</code> or as
   * <code>\|xxxxxx</code>. A string with box escapes keeps its backslashes, see
   * {@link #writeEscapes(String)}.
   */
  public static String writeStringLiteral(String text) {
    StringBuilder buf = new StringBuilder(text.length() + 2);
    buf.append('"');
    String boxText = writeEscapes(text);
    if (!boxText.equals(text)) {
      buf.append(Characters.toASCIIEscapes(boxText));
      return buf.append('"').toString();
    }
    for (int i = 0; i < text.length();) {
      final int codePoint = text.codePointAt(i);
      i += Character.charCount(codePoint);
      switch (codePoint) {
        case '"':
          buf.append("\\\"");
          break;
        case '\\':
          buf.append("\\\\");
          break;
        case '\n':
          buf.append("\\n");
          break;
        case '\t':
          buf.append("\\t");
          break;
        case '\r':
          buf.append("\\r");
          break;
        case '\b':
          buf.append("\\b");
          break;
        case '\f':
          buf.append("\\f");
          break;
        default:
          if (codePoint < 0x20 || codePoint == 0x7F) {
            // \000 in octal, \[RawEscape] for the escape character
            Characters.appendControlEscape(buf, (char) codePoint);
          } else if (codePoint >= 0x80) {
            Characters.appendASCIIEscape(buf, codePoint);
          } else {
            buf.append((char) codePoint);
          }
      }
    }
    return buf.append('"').toString();
  }

  /**
   * The text of boxes as a string holds it: boxes which are strings, or rows of strings, are their
   * text <code>a+b</code>; any other boxes are the box escape
   * <code>\!\(\*SuperscriptBox["x", "2"]\)</code>, with the boxes written in full form except for
   * a list, which is written <code>{...}</code>. The escape is kept with the characters a string
   * stores for it, so that the string reads back as the expression.
   */
  public static String toBoxString(IExpr boxes) {
    StringBuilder text = new StringBuilder();
    if (appendPlainText(boxes, text)) {
      return text.toString();
    }
    StringBuilder buf = new StringBuilder();
    buf.append(Scanner.BOX_BANG).append(Scanner.BOX_OPEN).append(Scanner.BOX_SEPARATOR);
    appendBoxSource(boxes, buf);
    return buf.append(Scanner.BOX_CLOSE).toString();
  }

  /** Append the text of a string or a row of strings; <code>false</code> for any other box. */
  private static boolean appendPlainText(IExpr boxes, StringBuilder text) {
    if (boxes.isString()) {
      text.append(boxes.toString());
      return true;
    }
    if (boxes.isAST(S.RowBox, 2) && boxes.first().isList()) {
      IAST row = (IAST) boxes.first();
      for (int i = 1; i < row.size(); i++) {
        if (!appendPlainText(row.get(i), text)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /** Append the source of the boxes, as the text of a box escape writes it. */
  private static void appendBoxSource(IExpr boxes, StringBuilder buf) {
    if (boxes.isList()) {
      appendArguments((IAST) boxes, '{', '}', buf);
    } else if (boxes.isAST()) {
      appendBoxSource(boxes.head(), buf);
      appendArguments((IAST) boxes, '[', ']', buf);
    } else {
      buf.append(boxes.fullFormString());
    }
  }

  private static void appendArguments(IAST ast, char open, char close, StringBuilder buf) {
    buf.append(open);
    for (int i = 1; i < ast.size(); i++) {
      if (i > 1) {
        buf.append(", ");
      }
      appendBoxSource(ast.get(i), buf);
    }
    buf.append(close);
  }

  /** Whether <code>expr</code> is built from a box - and isn't an expression to evaluate. */
  public static boolean isBox(IExpr expr) {
    String head = headName(expr);
    return head != null && head.endsWith("box");
  }

  private static boolean isPlainSource(String text) {
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if (ch == '\\' || ch == Scanner.BOX_OPEN || ch == Scanner.BOX_CLOSE
          || ch == Scanner.BOX_SEPARATOR || ch == Scanner.BOX_FORM || ch == Scanner.BOX_BANG) {
        return false;
      }
    }
    return true;
  }

  // ------------------------------------------------------------------ linear syntax

  /** One piece of the linear syntax: an operator, or a box. */
  private static final class Token {
    /** the character of the operator, or <code>0</code> */
    final char operator;
    final IExpr box;
    /** a box which was written as <code>\( ... \)</code> or <code>\* ...</code> */
    final boolean nested;

    Token(char operator, IExpr box, boolean nested) {
      this.operator = operator;
      this.box = box;
      this.nested = nested;
    }

    boolean isAtom(String text) {
      return operator == 0 && !nested && box.isString() && box.toString().equals(text);
    }
  }

  /** A box and the index of the token behind it. */
  private static final class Parsed {
    final IExpr box;
    final int end;

    Parsed(IExpr box, int end) {
      this.box = box;
      this.end = end;
    }
  }

  private static int delimiter(String s, int position, char ascii, char stored) {
    if (position >= s.length()) {
      return 0;
    }
    if (s.charAt(position) == stored) {
      return 1;
    }
    return s.charAt(position) == '\\' && position + 1 < s.length()
        && s.charAt(position + 1) == ascii ? 2 : 0;
  }

  /** The index behind the string literal which starts at <code>position</code>. */
  private static int stringEnd(String s, int position) {
    int i = position + 1;
    while (i < s.length() && s.charAt(i) != '"') {
      i += s.charAt(i) == '\\' ? 2 : 1;
    }
    return Math.min(i + 1, s.length());
  }

  /** The index of the <code>\)</code> which closes the escape whose text starts at <code>i</code>. */
  private static int closing(String s, int i) {
    int depth = 1;
    while (i < s.length()) {
      if (s.charAt(i) == '"') {
        i = stringEnd(s, i);
        continue;
      }
      int length = delimiter(s, i, '(', Scanner.BOX_OPEN);
      if (length > 0) {
        depth++;
        i += length;
        continue;
      }
      length = delimiter(s, i, ')', Scanner.BOX_CLOSE);
      if (length > 0) {
        if (--depth == 0) {
          return i;
        }
        i += length;
        continue;
      }
      i += s.charAt(i) == '\\' ? 2 : 1;
    }
    throw new Unreadable();
  }

  /**
   * The index behind the box expression which follows a <code>\*</code>: a string, or a name and
   * the brackets behind it.
   */
  private static int expressionEnd(String s, int i) {
    while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
      i++;
    }
    if (i < s.length() && s.charAt(i) == '"') {
      return stringEnd(s, i);
    }
    while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '$'
        || s.charAt(i) == '`')) {
      i++;
    }
    int bracket = i;
    while (bracket < s.length() && Character.isWhitespace(s.charAt(bracket))) {
      bracket++;
    }
    if (bracket >= s.length() || s.charAt(bracket) != '[') {
      return i;
    }
    int depth = 0;
    i = bracket;
    while (i < s.length()) {
      char ch = s.charAt(i);
      if (ch == '"') {
        i = stringEnd(s, i);
        continue;
      }
      if (ch == '\\') {
        i += 2;
        continue;
      }
      if (ch == '[') {
        depth++;
      } else if (ch == ']' && --depth == 0) {
        return i + 1;
      }
      i++;
    }
    throw new Unreadable();
  }

  private static boolean startsEscape(String s, int i) {
    char ch = s.charAt(i);
    if (ch == Scanner.BOX_OPEN || ch == Scanner.BOX_CLOSE || ch == Scanner.BOX_SEPARATOR
        || ch == Scanner.BOX_FORM) {
      return true;
    }
    return ch == '\\' && i + 1 < s.length()
        && (OPERATORS.indexOf(s.charAt(i + 1)) >= 0 || "()*".indexOf(s.charAt(i + 1)) >= 0);
  }

  private List<Token> tokenize(String s) {
    List<Token> tokens = new ArrayList<Token>();
    int i = 0;
    while (i < s.length()) {
      char ch = s.charAt(i);
      if (Character.isWhitespace(ch)) {
        i++;
        continue;
      }
      int length = delimiter(s, i, '(', Scanner.BOX_OPEN);
      if (length > 0) {
        int end = closing(s, i + length);
        IExpr nested = notation(s.substring(i + length, end));
        if (nested == null) {
          throw new Unreadable();
        }
        tokens.add(new Token('\0', nested, true));
        i = end + delimiter(s, end, ')', Scanner.BOX_CLOSE);
        continue;
      }
      length = delimiter(s, i, '*', Scanner.BOX_SEPARATOR);
      if (length > 0) {
        int end = expressionEnd(s, i + length);
        tokens.add(new Token('\0', parser.parse(s.substring(i + length, end)), true));
        i = end;
        continue;
      }
      if (ch == Scanner.BOX_FORM) {
        tokens.add(new Token('`', null, false));
        i++;
        continue;
      }
      if (ch == '\\' && i + 1 < s.length() && OPERATORS.indexOf(s.charAt(i + 1)) >= 0) {
        tokens.add(new Token(s.charAt(i + 1), null, false));
        i += 2;
        continue;
      }
      if (ch == '\\' && i + 1 < s.length() && s.charAt(i + 1) == ' ') {
        // an escaped space is a space of the text, \(my\ height\) is RowBox({"my", " ", "height"})
        tokens.add(new Token('\0', F.stringx(" "), false));
        i += 2;
        continue;
      }
      if (delimiter(s, i, ')', Scanner.BOX_CLOSE) > 0) {
        throw new Unreadable();
      }
      if (ch == '"') {
        int end = stringEnd(s, i);
        tokens.add(new Token('\0', F.stringx(s.substring(i, end)), false));
        i = end;
        continue;
      }
      if (PUNCTUATION.indexOf(ch) >= 0) {
        tokens.add(new Token('\0', F.stringx(String.valueOf(ch)), false));
        i++;
        continue;
      }
      int start = i;
      while (i < s.length()) {
        ch = s.charAt(i);
        if (Character.isWhitespace(ch) || PUNCTUATION.indexOf(ch) >= 0 || ch == '"'
            || startsEscape(s, i) || (ch == '\\' && i + 1 < s.length() && s.charAt(i + 1) == ' ')) {
          break;
        }
        i++;
      }
      tokens.add(new Token('\0', F.stringx(s.substring(start, i)), false));
    }
    return tokens;
  }

  /**
   * The boxes of the text between <code>\(</code> and <code>\)</code>.
   *
   * @return <code>null</code> if the text is empty
   */
  private IExpr notation(String text) {
    String inner = text.trim();
    if (inner.isEmpty()) {
      return null;
    }
    if (++depth > MAX_DEPTH) {
      throw new Unreadable();
    }
    try {
      List<Token> tokens = tokenize(inner);
      if (tokens.isEmpty()) {
        return null;
      }
      Parsed chain = chain(tokens, 0);
      if (chain != null && chain.end == tokens.size()) {
        return chain.box;
      }
      return row(tokens, 0, tokens.size());
    } finally {
      depth--;
    }
  }

  /** The row of the tokens <code>from ... to</code>; a <code>( ... )</code> is a row of its own. */
  private IExpr row(List<Token> tokens, int from, int to) {
    IASTAppendable parts = F.ListAlloc(to - from);
    int i = from;
    while (i < to) {
      if (tokens.get(i).isAtom("(")) {
        int close = closingParenthesis(tokens, i, to);
        parts.append(group(tokens, i, close));
        i = close + 1;
        continue;
      }
      Parsed chained = chain(tokens.subList(0, to), i);
      if (chained != null && chained.end > i + 1) {
        parts.append(chained.box);
        i = chained.end;
        continue;
      }
      parts.append(unit(tokens.get(i)));
      i++;
    }
    if (parts.argSize() == 0) {
      throw new Unreadable();
    }
    return parts.argSize() == 1 ? parts.arg1() : F.unaryAST1(S.RowBox, parts);
  }

  private static int closingParenthesis(List<Token> tokens, int open, int to) {
    int depth = 1;
    for (int j = open + 1; j < to; j++) {
      if (tokens.get(j).isAtom("(")) {
        depth++;
      } else if (tokens.get(j).isAtom(")") && --depth == 0) {
        return j;
      }
    }
    throw new Unreadable();
  }

  /** <code>RowBox[{"(", inner, ")"}]</code> of the tokens between two parentheses. */
  private IExpr group(List<Token> tokens, int open, int close) {
    return F.unaryAST1(S.RowBox,
        F.List(F.stringx("("), row(tokens, open + 1, close), F.stringx(")")));
  }

  private static IExpr unit(Token token) {
    if (token.operator != 0) {
      throw new Unreadable();
    }
    return token.box;
  }

  private Parsed unitOrGroup(List<Token> tokens, int start) {
    if (start >= tokens.size()) {
      throw new Unreadable();
    }
    if (tokens.get(start).isAtom("(")) {
      int close = closingParenthesis(tokens, start, tokens.size());
      return new Parsed(group(tokens, start, close), close + 1);
    }
    return new Parsed(unit(tokens.get(start)), start + 1);
  }

  /**
   * A box and the operators which follow it.
   *
   * @return <code>null</code> if no box starts at <code>start</code>
   */
  private Parsed chain(List<Token> tokens, int start) {
    if (start >= tokens.size()) {
      return null;
    }
    Token first = tokens.get(start);
    if (first.operator == '@') {
      Parsed argument = chain(tokens, start + 1);
      return argument == null ? null
          : new Parsed(F.unaryAST1(S.SqrtBox, argument.box), argument.end);
    }
    if (first.operator != 0) {
      return null;
    }
    IExpr lhs = first.box;
    int index = start + 1;
    while (index < tokens.size()) {
      char operator = tokens.get(index).operator;
      if (operator == '^' || operator == '_') {
        // right associative: the whole chain is the script
        Parsed rhs = chain(tokens, index + 1);
        if (rhs == null) {
          return null;
        }
        return new Parsed(
            F.binaryAST2(operator == '^' ? S.SuperscriptBox : S.SubscriptBox, lhs, rhs.box),
            rhs.end);
      } else if (operator == '/') {
        Parsed rhs = unitOrGroup(tokens, index + 1);
        lhs = F.binaryAST2(S.FractionBox, lhs, rhs.box);
        index = rhs.end;
      } else if (operator == '`') {
        // form \` body
        IExpr body = row(tokens, index + 1, tokens.size());
        IExpr form = lhs.isString() ? parser.parse(lhs.toString()) : lhs;
        return new Parsed(F.binaryAST2(S.FormBox, body, form), tokens.size());
      } else if (operator == '+' || operator == '&') {
        if (index + 1 >= tokens.size()) {
          return null;
        }
        IExpr rhs = unit(tokens.get(index + 1));
        int end = index + 2;
        if (end < tokens.size() && tokens.get(end).operator == '%') {
          if (end + 1 >= tokens.size()) {
            return null;
          }
          IExpr third = unit(tokens.get(end + 1));
          end += 2;
          lhs = operator == '+' ? F.ternaryAST3(S.UnderoverscriptBox, lhs, rhs, third)
              : F.ternaryAST3(S.UnderoverscriptBox, lhs, third, rhs);
        } else {
          lhs = F.binaryAST2(operator == '+' ? S.UnderscriptBox : S.OverscriptBox, lhs, rhs);
        }
        index = end;
      } else {
        break;
      }
    }
    return new Parsed(lhs, index);
  }

  // ------------------------------------------------------------------ boxes to source

  /** The name of the head in lower case, <code>null</code> if the head is no symbol. */
  private static String headName(IExpr expr) {
    if (expr.isAST() && expr.head().isSymbol()) {
      return ((ISymbol) expr.head()).getSymbolName().toLowerCase(Locale.US);
    }
    return null;
  }

  private static boolean isHead(IExpr expr, String lowerCaseName) {
    return lowerCaseName.equals(headName(expr));
  }

  /**
   * Whether <code>expr</code> is the symbol of this name. The name decides, not the identity: a
   * parser which doesn't share the case of its symbols with the engine reads another symbol.
   */
  private static boolean isSymbol(IExpr expr, String name) {
    return expr.isSymbol() && ((ISymbol) expr).getSymbolName().equalsIgnoreCase(name);
  }

  /**
   * The options of the grid a grid box was made from, each preceded by a comma:
   * <code>GridBoxFrame -&gt; {"Columns" -&gt; {{True}}, "Rows" -&gt; {{True}}}</code> is
   * <code>Frame -&gt; All</code>, an option which isn't one of the grid box itself is the grid's
   * option.
   *
   * @param generated whether an option is one the writer of the grid box added by itself, which
   *        the grid wasn't given
   */
  private String gridOptions(IExpr gridBox, Predicate<IExpr> generated) {
    if (!gridBox.isAST()) {
      return "";
    }
    StringBuilder buf = new StringBuilder();
    for (IExpr option : (IAST) gridBox) {
      if (!option.isRuleAST()) {
        continue;
      }
      if (isSymbol(option.first(), "GridBoxFrame")) {
        if (option.second().has(x -> x.isTrue() || isSymbol(x, "True"), false)) {
          buf.append(", Frame -> All");
        }
      } else if (isSymbol(option.first(), "GridBoxItemStyle")) {
        final IExpr style = itemStyle(option.second());
        if (style != null) {
          buf.append(", ItemStyle -> ").append(slot(style));
        }
      } else if (!generated.test(option)) {
        buf.append(", ").append(slot(option));
      }
    }
    return buf.toString();
  }

  /**
   * The <code>ItemStyle</code> of the grid for the styles of its columns and rows: one style of
   * all cells, or the list of the styles of the rows. <code>null</code> if there is none.
   */
  private static IExpr itemStyle(IExpr spec) {
    final IExpr columns = columnAxisValue(spec, "Columns");
    if (columns != null && !isSymbol(columns, "Automatic")) {
      return columns;
    }
    final IExpr rows = columnAxisValue(spec, "Rows");
    if (rows != null) {
      return isSymbol(rows, "Automatic") ? null : rows;
    }
    if (spec.isList()) {
      for (IExpr rule : (IAST) spec) {
        if (rule.isRuleAST() && rule.first().isString("Rows") && rule.second().isList()) {
          return rule.second();
        }
      }
    }
    return null;
  }

  /** The options a <code>Grid</code> writes into its grid box by itself. */
  private static boolean isGeneratedGridOption(IExpr option) {
    return isSymbol(option.first(), "AutoDelete") || isSymbol(option.first(), "GridBoxItemSize");
  }

  /**
   * The options a <code>Column</code> writes into its grid box by itself; its alignment and
   * spacings are read separately.
   */
  private static boolean isGeneratedColumnOption(IExpr option) {
    IExpr name = option.first();
    return isSymbol(name, "GridBoxAlignment") || isSymbol(name, "GridBoxSpacings")
        || isSymbol(name, "GridBoxItemSize")
        || (isSymbol(name, "DefaultBaseStyle") && option.second().isString("Column"));
  }

  /** The value of the option <code>name</code> of a grid box, or <code>null</code>. */
  private static IExpr gridBoxOption(IAST gridBox, String name) {
    for (IExpr option : gridBox) {
      if (option.isRuleAST() && isSymbol(option.first(), name)) {
        return option.second();
      }
    }
    return null;
  }

  /** The arguments without the options, which say how a box is drawn. */
  private static List<IExpr> positional(IAST box) {
    List<IExpr> arguments = new ArrayList<IExpr>(box.argSize());
    for (int i = 1; i < box.size(); i++) {
      if (!box.get(i).isRuleAST()) {
        arguments.add(box.get(i));
      }
    }
    return arguments;
  }

  private IExpr expression(IExpr boxes) {
    if (isHead(boxes, "formbox")) {
      List<IExpr> arguments = positional((IAST) boxes);
      if (arguments.size() == 2) {
        if (isSymbol(arguments.get(1), "StandardForm")
            || isSymbol(arguments.get(1), "TraditionalForm")) {
          traditional = isSymbol(arguments.get(1), "TraditionalForm");
          return expression(arguments.get(0));
        }
        throw new Unreadable();
      }
    }
    String source = source(boxes);
    if (source.trim().isEmpty()) {
      throw new Unreadable();
    }
    IExpr expr = parser.parse(source);
    if (slots.isEmpty()) {
      return expr;
    }
    return expr.replaceAll(x -> {
      if (x.isSymbol()) {
        String name = ((ISymbol) x).getSymbolName();
        if (name.regionMatches(true, 0, SLOT, 0, SLOT.length())) {
          try {
            int index = Integer.parseInt(name.substring(SLOT.length()));
            if (index >= 0 && index < slots.size()) {
              return slots.get(index);
            }
          } catch (NumberFormatException nfe) {
            // a symbol of the user
          }
        }
      }
      return F.NIL;
    }).orElse(expr);
  }

  /** The symbol which stands for <code>value</code> in the source. */
  private String slot(IExpr value) {
    slots.add(value);
    return SLOT + (slots.size() - 1);
  }

  private boolean parses(String source) {
    try {
      parser.parse(source);
      return true;
    } catch (SyntaxError e) {
      return false;
    }
  }

  private static String quoted(String text) {
    return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }

  /** The source of a string of a box: its characters, the typeset ones as operators. */
  private static String codeText(String text) {
    if (text.startsWith("\"")) {
      // a string literal, whose characters are its content
      return text;
    }
    StringBuilder buf = null;
    for (int i = 0; i < text.length(); i++) {
      String code = CODE.get(text.charAt(i));
      if (code != null && buf == null) {
        buf = new StringBuilder(text.length() + 8).append(text, 0, i);
      }
      if (buf != null) {
        if (code != null) {
          buf.append(code);
        } else {
          buf.append(text.charAt(i));
        }
      }
    }
    return buf == null ? text : buf.toString();
  }

  /**
   * The source of a script set above or below a base: an expression, or a mark such as a hat or a
   * bar as a string. A row with commas is one script per piece.
   */
  private String scriptSource(IExpr box) {
    List<IExpr> pieces = commaPieces(box);
    if (pieces != null) {
      StringBuilder buf = new StringBuilder();
      for (int i = 0; i < pieces.size(); i++) {
        buf.append(i == 0 ? "" : ", ").append(scriptSource(pieces.get(i)));
      }
      return buf.toString();
    }
    String source = source(box);
    return isMark(source) ? quoted(source) : source;
  }

  /**
   * The pieces between the <code>","</code> items of a row, or <code>null</code> if the box is no
   * row with a comma.
   */
  private static List<IExpr> commaPieces(IExpr box) {
    if (!box.isAST(S.RowBox, 2) || !box.first().isList()) {
      return null;
    }
    IAST items = (IAST) box.first();
    List<IExpr> pieces = new ArrayList<>();
    IASTAppendable piece = F.ListAlloc();
    for (int i = 1; i < items.size(); i++) {
      IExpr item = items.get(i);
      if (item.isString(",")) {
        pieces.add(piece.argSize() == 1 ? piece.arg1() : F.RowBox(piece));
        piece = F.ListAlloc();
      } else {
        piece.append(item);
      }
    }
    if (pieces.isEmpty()) {
      return null;
    }
    pieces.add(piece.argSize() == 1 ? piece.arg1() : F.RowBox(piece));
    return pieces;
  }

  /**
   * Whether the source of a script is a mark rather than an expression: empty, one character which
   * is no letter or digit, text which doesn't parse, or a pattern such as <code>_</code> or
   * <code>__</code>.
   */
  private boolean isMark(String source) {
    String text = source.trim();
    if (text.isEmpty()) {
      return true;
    }
    if (text.length() == 1) {
      char ch = text.charAt(0);
      if (!Character.isLetterOrDigit(ch) || Character.getType(ch) == Character.MODIFIER_LETTER) {
        return true;
      }
    }
    try {
      return !parser.parse(source).isFreeOfPatterns();
    } catch (SyntaxError e) {
      return true;
    }
  }

  /** Whether the source draws nothing: the base of a prefix script is such a text. */
  private static boolean drawsNothing(String source) {
    return source.trim().isEmpty();
  }

  /** The source which <code>box</code> is the typeset form of. */
  private String source(IExpr box) {
    if (box.isString()) {
      return codeText(box.toString());
    }
    String head = headName(box);
    if (head == null) {
      return slot(box);
    }
    IAST ast = (IAST) box;
    if (head.equals("rowbox")) {
      if (ast.argSize() >= 1 && ast.arg1().isList()) {
        return rowSource(((IAST) ast.arg1()).copyTo());
      }
      throw new Unreadable();
    }
    if (head.equals("graphicsbox")) {
      return slot(graphics(ast));
    }
    if (head.equals("graphics3dbox")) {
      // the box of a 3D image, or of a 3D graphics of primitives
      List<IExpr> image = imageArguments(ast, "raster3dbox");
      if (image == null) {
        if (hasUnknownBox(ast)) {
          // a box without a primitive, such as GraphicsComplex3DBox, would stay a box inside the
          // graphics
          throw new Unreadable();
        }
        return slot(vector(ast));
      }
      StringBuilder buf = new StringBuilder("Image3D[");
      for (int i = 0; i < image.size(); i++) {
        buf.append(i == 0 ? "" : ", ").append(slot(image.get(i)));
      }
      return buf.append(']').toString();
    }
    if (head.equals("templatebox")) {
      return templateSource(ast);
    }
    List<IExpr> args = positional(ast);
    final int size = args.size();
    switch (head) {
      case "fractionbox":
        if (size == 2) {
          String derivative = derivativeQuotient(args.get(0), args.get(1));
          if (derivative != null) {
            return derivative;
          }
          // in parentheses as a whole: the box is one operand of the operator beside it
          return "((" + source(args.get(0)) + ")/(" + source(args.get(1)) + "))";
        }
        break;
      case "superscriptbox":
        if (size == 2) {
          return superscriptSource(args.get(0), args.get(1));
        }
        break;
      case "subscriptbox":
        if (size == 2) {
          return subscriptSource(args.get(0), args.get(1));
        }
        break;
      case "subsuperscriptbox":
        if (size == 3) {
          return "((Subscript[" + source(args.get(0)) + ", " + source(args.get(1)) + "])^("
              + source(args.get(2)) + "))";
        }
        break;
      case "overscriptbox":
        if (size == 2) {
          if (args.get(1).isString()) {
            String accent = OVER_ACCENTS.get(args.get(1).toString().trim());
            String base = accent == null ? "" : source(args.get(0));
            if (!drawsNothing(base)) {
              return accent + "[" + base + "]";
            }
          }
          return "Overscript[" + source(args.get(0)) + ", " + scriptSource(args.get(1)) + "]";
        }
        break;
      case "underscriptbox":
        if (size == 2) {
          if (isText(args.get(1), "_")) {
            String base = source(args.get(0));
            if (!drawsNothing(base)) {
              return "UnderBar[" + base + "]";
            }
          }
          return "Underscript[" + source(args.get(0)) + ", " + scriptSource(args.get(1)) + "]";
        }
        break;
      case "underoverscriptbox":
        if (size == 3) {
          return "Underoverscript[" + source(args.get(0)) + ", " + scriptSource(args.get(1))
              + ", " + scriptSource(args.get(2)) + "]";
        }
        break;
      case "sqrtbox":
        if (size == 1) {
          return "Sqrt[" + source(args.get(0)) + "]";
        }
        break;
      case "radicalbox":
        if (size == 2) {
          // the principal root, with the option SurdForm -> True the real-valued one
          String radicand = source(args.get(0));
          String index = source(args.get(1));
          return isSurd(ast) ? "Surd[" + radicand + ", " + index + "]"
              : "((" + radicand + ")^(1/(" + index + ")))";
        }
        break;
      case "tagbox":
        if (size >= 2 && args.get(1).isAST() && isSymbol(args.get(1).head(), "Function")) {
          // a function tag rebuilds the wrapper: TagBox[box, NumberForm[#1, {4, 2}]&]
          return slot(args.get(1)) + "[" + source(args.get(0)) + "]";
        }
        if (size >= 2 && org.matheclipse.core.form.NumberFormatter.formKind(args.get(1)) != null) {
          // a number form name as the tag: TagBox[InterpretationBox[...], NumberForm]
          return slot(args.get(1)) + "[" + source(args.get(0)) + "]";
        }
        if (size >= 2 && (isSymbol(args.get(1), "Column") || args.get(1).isString("Column"))) {
          return columnSource(args.get(0));
        }
        if (size >= 2 && (isSymbol(args.get(1), "Grid") || args.get(1).isString("Grid"))) {
          // TagBox[GridBox[rows, ...], "Grid"]; a frame around every cell is Frame -> All
          return "Grid[" + source(args.get(0))
              + gridOptions(args.get(0), BoxNotation::isGeneratedGridOption) + "]";
        }
        if (size >= 1) {
          return source(args.get(0));
        }
        break;
      case "formbox":
        if (size >= 1) {
          final boolean outer = traditional;
          if (size >= 2) {
            traditional = isSymbol(args.get(1), "TraditionalForm");
          }
          try {
            return source(args.get(0));
          } finally {
            traditional = outer;
          }
        }
        break;
      case "stylebox":
      case "framebox":
      case "adjustmentbox":
        if (size >= 1) {
          return source(args.get(0));
        }
        break;
      case "interpretationbox":
        if (size >= 2) {
          IExpr value = args.get(1);
          if (value.isAST1() && (isSymbol(value.head(), "InputForm")
              || isSymbol(value.head(), "OutputForm") || isSymbol(value.head(), "StandardForm")
              || isSymbol(value.head(), "TraditionalForm"))) {
            value = value.first();
          }
          return slot(value);
        }
        break;
      case "gridbox":
        if (size >= 1 && args.get(0).isList()) {
          return gridSource((IAST) args.get(0));
        }
        break;
      default:
        if (!head.endsWith("box")) {
          // an expression in the place of a box stands for itself
          return slot(box);
        }
        break;
    }
    throw new Unreadable();
  }

  /** Whether a radical has the option <code>SurdForm -> True</code>. */
  private static boolean isSurd(IAST radicalBox) {
    for (int i = 1; i < radicalBox.size(); i++) {
      IExpr option = radicalBox.get(i);
      if (option.isRuleAST() && (isSymbol(option.first(), "SurdForm")
          || option.first().isString("SurdForm"))) {
        return isSymbol(option.second(), "True");
      }
    }
    return false;
  }

  /**
   * The number of arguments of the templates which have the name of the function they are the
   * notation of, with its arguments as items.
   */
  private static final Map<String, Integer> FUNCTION_TEMPLATES =
      Map.of("Mod", 2, "Transpose", 1, "ConjugateTranspose", 1, "Conjugate", 1, "Abs", 1,
          "Binomial", 2, "Hypergeometric0F1", 2, "Hypergeometric1F1", 3, "Hypergeometric2F1", 4);

  /** The number of primes if the script is prime marks only, else <code>0</code>. */
  private static int primeMarks(IExpr script) {
    if (!script.isString()) {
      return 0;
    }
    String text = script.toString().trim();
    for (int i = 0; i < text.length(); i++) {
      if (text.charAt(i) != PRIME && text.charAt(i) != '\'') {
        return 0;
      }
    }
    return text.length();
  }

  /**
   * The orders of <code>TagBox[(n1, n2, ...), Derivative]</code>, the script of a derivative
   * which isn't written with primes.
   *
   * @return <code>null</code> for any other script
   */
  private String derivativeOrders(IExpr script) {
    if (!isHead(script, "tagbox")) {
      return null;
    }
    List<IExpr> args = positional((IAST) script);
    if (args.size() != 2 || !isSymbol(args.get(1), "Derivative")) {
      return null;
    }
    String rendered = source(args.get(0)).trim();
    if (rendered.length() < 3 || rendered.charAt(0) != '('
        || rendered.charAt(rendered.length() - 1) != ')') {
      return null;
    }
    String orders = rendered.substring(1, rendered.length() - 1).trim();
    return orders.isEmpty() ? null : orders;
  }

  /** The functions a single mark as superscript stands for. */
  private static final Map<String, String> SUPER_MARKS =
      Map.of("*", "SuperStar", "+", "SuperPlus", "-", "SuperMinus", "\u2020", "SuperDagger");

  /** The functions a single mark as subscript stands for. */
  private static final Map<String, String> SUB_MARKS =
      Map.of("*", "SubStar", "+", "SubPlus", "-", "SubMinus");

  private String superscriptSource(IExpr baseBox, IExpr scriptBox) {
    int primes = primeMarks(scriptBox);
    if (primes > 0) {
      StringBuilder buf = new StringBuilder("(").append(source(baseBox));
      for (int i = 0; i < primes; i++) {
        buf.append('\'');
      }
      return buf.append(')').toString();
    }
    String base = source(baseBox);
    String orders = derivativeOrders(scriptBox);
    if (orders != null) {
      return "Derivative[" + orders + "][" + base + "]";
    }
    String script = source(scriptBox);
    if (drawsNothing(script)) {
      script = "Null";
    }
    if (drawsNothing(base)) {
      // a prefix script has an empty base
      return "Superscript[\"\", " + script + "]";
    }
    String mark = SUPER_MARKS.get(script.trim());
    if (mark != null) {
      return mark + "[" + base + "]";
    }
    if (!parses(script)) {
      // a script which is no expression - the charge 2+ of an ion - is kept as it is drawn
      return "Superscript[" + base + ", " + quoted(script) + "]";
    }
    return "((" + base + ")^(" + script + "))";
  }

  private String subscriptSource(IExpr baseBox, IExpr scriptBox) {
    String base = source(baseBox);
    String script = source(scriptBox);
    if (drawsNothing(script)) {
      // an empty script box
      script = "Null";
    }
    String part = script.trim();
    if (part.length() >= 2 && ((part.charAt(0) == '〚' && part.endsWith("〛"))
        || (part.charAt(0) == '⟦' && part.endsWith("⟧")))) {
      // a part specification written as a subscript
      return "Part[" + base + ", " + part.substring(1, part.length() - 1).trim() + "]";
    }
    String mark = SUB_MARKS.get(part);
    if (mark != null && !drawsNothing(base)) {
      return mark + "[" + base + "]";
    }
    if (!parses(script)) {
      script = quoted(script);
    }
    return drawsNothing(base) ? "Subscript[\"\", " + script + "]"
        : "Subscript[" + base + ", " + script + "]";
  }

  /** Read the cells of a tagged single-column grid without flattening list-valued cells. */
  private String columnSource(IExpr grid) {
    if (!isHead(grid, "gridbox") || grid.argSize() < 1 || !grid.first().isList()) {
      throw new Unreadable();
    }
    StringBuilder buf = new StringBuilder("Column[{");
    IAST rows = (IAST) grid.first();
    for (int i = 1; i < rows.size(); i++) {
      IExpr row = rows.get(i);
      if (!row.isList1()) {
        throw new Unreadable();
      }
      if (i > 1) {
        buf.append(", ");
      }
      buf.append(source(row.first()));
    }
    buf.append('}');
    IExpr alignment = columnAxisValue(gridBoxOption((IAST) grid, "GridBoxAlignment"), "Columns");
    if (alignment != null && !isSymbol(alignment, "Left")) {
      buf.append(", Alignment -> ").append(slot(alignment));
    }
    IExpr spacing = columnAxisValue(gridBoxOption((IAST) grid, "GridBoxSpacings"), "Rows");
    if (spacing != null && !isSymbol(spacing, "Automatic")) {
      buf.append(", Spacings -> ").append(slot(spacing));
    }
    buf.append(gridOptions(grid, BoxNotation::isGeneratedColumnOption));
    return buf.append(']').toString();
  }

  /** The repeated value in an axis specification such as "Rows" -> {{value}}. */
  private static IExpr columnAxisValue(IExpr spec, String axis) {
    if (spec != null && spec.isList()) {
      for (IExpr rule : (IAST) spec) {
        if (rule.isRuleAST() && rule.first().isString(axis) && rule.second().isList1()
            && rule.second().first().isList1()) {
          return rule.second().first().first();
        }
      }
    }
    return null;
  }

  private String gridSource(IAST rows) {
    StringBuilder buf = new StringBuilder("{");
    for (int i = 1; i < rows.size(); i++) {
      if (i > 1) {
        buf.append(", ");
      }
      IExpr row = rows.get(i);
      if (!row.isList()) {
        buf.append(source(row));
        continue;
      }
      buf.append('{');
      for (int j = 1; j < ((IAST) row).size(); j++) {
        if (j > 1) {
          buf.append(", ");
        }
        buf.append(source(((IAST) row).get(j)));
      }
      buf.append('}');
    }
    return buf.append('}').toString();
  }

  /** The domains a <code>TemplateBox[{}, name]</code> stands for. */
  private static final java.util.Set<String> DOMAINS = java.util.Set.of("Algebraics", "Booleans",
      "Complexes", "Integers", "Primes", "Rationals", "Reals");

  /**
   * A <code>TemplateBox[{slots...}, tag]</code>: the quantity, the row and the spacer templates
   * are written as what they are the box of, any other template as the function with the name of
   * the template.
   */
  private String templateSource(IAST box) {
    List<IExpr> args = positional(box);
    if (args.size() < 2 || !args.get(0).isList()) {
      throw new Unreadable();
    }
    List<IExpr> parts = ((IAST) args.get(0)).copyTo();
    IExpr tagExpr = args.get(args.size() - 1);
    String tag = tagExpr.toString();
    if (parts.isEmpty() && DOMAINS.contains(tag)) {
      // the domain is drawn as a double-struck letter
      return tag;
    }
    if ((tag.equals("Quantity") || tag.equals("QuantityPrefix") || tag.equals("QuantityTF"))
        && parts.size() >= 4) {
      String number = source(parts.get(0));
      IExpr unit = parts.get(3);
      if (!unit.isString()) {
        // a compound unit is a box of its own
        return "Quantity[" + number + ", " + source(unit) + "]";
      }
      String name = unit.toString();
      while (name.length() >= 2 && name.startsWith("\"") && name.endsWith("\"")) {
        name = name.substring(1, name.length() - 1);
      }
      return "Quantity[" + number + ", " + quoted(name.replace("\\\"", "")) + "]";
    }
    if (tag.equals("RowDefault") || tag.equals("RowWithSeparator")
        || tag.equals("RowWithSeparators")) {
      int first = 0;
      String separator = null;
      if (tag.equals("RowWithSeparators") && parts.size() >= 2) {
        // the separator is there twice: as it is drawn and as it was written
        separator = source(parts.get(1));
        first = 2;
      } else if (tag.equals("RowWithSeparator") && parts.size() >= 1) {
        separator = source(parts.get(0));
        first = 1;
      }
      StringBuilder buf = new StringBuilder("Row[{");
      for (int i = first; i < parts.size(); i++) {
        if (i > first) {
          buf.append(", ");
        }
        buf.append(source(parts.get(i)));
      }
      buf.append('}');
      if (separator != null) {
        buf.append(", ").append(separator);
      }
      return buf.append(']').toString();
    }
    if (tag.equals("Spacer1") && parts.size() == 1) {
      return "Spacer[" + source(parts.get(0)) + "]";
    }
    if (tag.equals("Spacer2") && parts.size() == 2) {
      return "Spacer[{" + source(parts.get(0)) + ", " + source(parts.get(1)) + "}]";
    }
    if (FUNCTION_TEMPLATES.getOrDefault(tag, -1) == parts.size()) {
      // m mod n, m^T, |x|, ...
      StringBuilder buf = new StringBuilder(tag).append('[');
      for (int i = 0; i < parts.size(); i++) {
        buf.append(i == 0 ? "" : ", ").append(source(parts.get(i)));
      }
      return buf.append(']').toString();
    }
    if (parts.isEmpty()) {
      throw new Unreadable();
    }
    String interpretation = interpretationOf(box, parts);
    if (interpretation != null) {
      return interpretation;
    }
    if (tag.equals("Limit2Arg") && parts.size() == 3) {
      return "Limit[" + source(parts.get(0)) + ", " + source(parts.get(1)) + " -> "
          + source(parts.get(2)) + "]";
    }
    if (tag.equals("LimitWithSuperscript") && parts.size() >= 4) {
      return "Limit[" + source(parts.get(0)) + ", " + source(parts.get(1)) + " -> "
          + source(parts.get(2)) + ", Direction -> " + source(parts.get(3)) + "]";
    }
    List<IExpr> arguments = parts;
    String name = tag;
    if (tag.endsWith("Seq") && parts.size() == 1) {
      // the arguments are one row with commas
      name = tag.substring(0, tag.length() - 3);
      List<IExpr> pieces = commaPieces(parts.get(0));
      arguments = pieces == null ? parts : pieces;
    }
    name = templateFunction(name, arguments.size());
    if (name == null && tag.matches("[A-Za-z][A-Za-z0-9]*")) {
      name = tag;
      arguments = parts;
    }
    if (name != null) {
      StringBuilder buf = new StringBuilder(name).append('[');
      for (int i = 0; i < arguments.size(); i++) {
        buf.append(i == 0 ? "" : ", ").append(source(arguments.get(i)));
      }
      return buf.append(']').toString();
    }
    return source(parts.get(0));
  }

  /** The functions without the attribute <code>NumericFunction</code> which templates are named after. */
  private static final java.util.Set<String> TEMPLATE_FUNCTIONS = java.util.Set.of("C", "Curl",
      "Det", "DiracDelta", "Div", "Grad", "HeavisideTheta", "Inverse", "Laplacian", "Norm");

  /**
   * The function whose notation a template is: its name is that of the function, which may be
   * followed by the number of arguments as in <code>Gamma2</code>.
   *
   * @return <code>null</code> for another template
   */
  private static String templateFunction(String tag, int size) {
    if (tag.equals("CTraditional")) {
      return "C";
    }
    if (isTemplateFunction(tag)) {
      return tag;
    }
    String count = Integer.toString(size);
    if (tag.endsWith(count)) {
      String name = tag.substring(0, tag.length() - count.length());
      return isTemplateFunction(name) ? name : null;
    }
    return null;
  }

  private static boolean isTemplateFunction(String name) {
    if (TEMPLATE_FUNCTIONS.contains(name)) {
      return true;
    }
    // in the relaxed syntax the names are stored in lower case
    ISymbol symbol = Context.SYSTEM.get(name);
    if (symbol == null) {
      symbol = Context.SYSTEM.get(name.toLowerCase(Locale.ENGLISH));
    }
    return symbol instanceof IBuiltInSymbol && symbol.hasNumericFunctionAttribute();
  }

  /**
   * The source of a template with the option <code>InterpretationFunction -> (boxes&)</code>, whose
   * slots are the parts of the template.
   *
   * @return <code>null</code> without this option
   */
  private String interpretationOf(IAST box, List<IExpr> parts) {
    for (int i = 1; i < box.size(); i++) {
      IExpr option = box.get(i);
      if (option.isRuleAST() && (isSymbol(option.first(), "InterpretationFunction")
          || option.first().isString("InterpretationFunction")) && option.second().isAST1()
          && isSymbol(option.second().head(), "Function")) {
        IExpr body = option.second().first();
        IExpr boxes = body.replaceAll(x -> {
          int n = x.isAST1() && isSymbol(x.head(), "Slot") ? x.first().toIntDefault() : 0;
          return n > 0 && n <= parts.size() ? parts.get(n - 1) : F.NIL;
        }).orElse(body);
        return boxes.isFree(x -> isSymbol(x, "Slot") || isSymbol(x, "SlotSequence"), true)
            ? source(boxes)
            : null;
      }
    }
    return null;
  }

  // ------------------------------------------------------------------ derivatives

  /** The parts of a row, or the box as its only part. */
  private static List<IExpr> rowParts(IExpr box) {
    if (isHead(box, "rowbox") && ((IAST) box).argSize() >= 1 && box.first().isList()) {
      return ((IAST) box.first()).copyTo();
    }
    List<IExpr> parts = new ArrayList<IExpr>();
    parts.add(box);
    return parts;
  }

  /** The row without the parts which are only space. */
  private static List<IExpr> visibleParts(IExpr box) {
    List<IExpr> parts = rowParts(box);
    parts.removeIf(part -> part.isString() && codeText(part.toString()).trim().isEmpty());
    return parts;
  }

  /**
   * <code>D[f, x, {y, 2}]</code> for the fraction <code>&part;^3 f / &part;x &part;y^2</code>, and
   * <code>Dt</code> for the same fraction with the differential sign.
   *
   * @return <code>null</code> for another fraction
   */
  private String derivativeQuotient(IExpr above, IExpr below) {
    List<IExpr> numerator = visibleParts(above);
    return numerator.size() < 2 ? null
        : derivativeQuotient(numerator, below, numerator.subList(1, numerator.size()));
  }

  /**
   * As {@link #derivativeQuotient(IExpr, IExpr)} for the operator <code>&part;/&part;x</code> in
   * front of the <code>derivand</code>.
   */
  private String derivativeQuotient(List<IExpr> numerator, IExpr below, List<IExpr> derivand) {
    IExpr sign = numerator.get(0);
    String order = null;
    if (isHead(sign, "superscriptbox") && positional((IAST) sign).size() == 2) {
      order = source(sign.second()).trim();
      sign = sign.first();
    }
    final char d = isCharacter(sign, PARTIAL_D) ? PARTIAL_D
        : isCharacter(sign, DIFFERENTIAL_D) || isCharacter(sign, 'ⅆ') ? DIFFERENTIAL_D : '\0';
    if (d == '\0') {
      return null;
    }
    List<IExpr> denominator = visibleParts(below);
    if (!denominator.isEmpty() && isCharacter(denominator.get(0), sign.toString().charAt(0))) {
      // one variable, in a row which isn't nested
      denominator = new ArrayList<IExpr>();
      denominator.add(below);
    }
    StringBuilder variables = new StringBuilder();
    int total = 0;
    for (IExpr differential : denominator) {
      List<IExpr> pair = visibleParts(differential);
      if (pair.size() != 2 || !isCharacter(pair.get(0), sign.toString().charAt(0))) {
        return null;
      }
      IExpr variable = pair.get(1);
      variables.append(", ");
      if (isHead(variable, "superscriptbox") && positional((IAST) variable).size() == 2) {
        String n = source(variable.second()).trim();
        variables.append('{').append(source(variable.first())).append(", ").append(n).append('}');
        total = n.chars().allMatch(Character::isDigit) && n.length() < 5 && total >= 0
            ? total + Integer.parseInt(n)
            : -1;
      } else {
        String name = source(variable).trim();
        // the derivatives for each variable of a list
        variables.append(name.startsWith("{") ? "{" + name + "}" : name);
        total = total < 0 ? total : total + 1;
      }
    }
    // a single sign above several differentials is no contradiction
    if (total >= 0 && order != null && !Integer.toString(total).equals(order)) {
      // the orders don't belong together
      return null;
    }
    String body = rowSource(derivand);
    return (d == PARTIAL_D ? "D[" : "Dt[") + body + variables + "]";
  }

  /**
   * The gradient, divergence, curl or Laplacian of the rest of a row which begins with
   * <code>&nabla;</code> and the variables as its subscript.
   *
   * @return <code>null</code> if the row has another beginning
   */
  private String delOperator(List<IExpr> parts) {
    IExpr sign = parts.get(0);
    final boolean squared = isHead(sign, "subsuperscriptbox");
    if (!squared && !isHead(sign, "subscriptbox")) {
      return null;
    }
    List<IExpr> args = positional((IAST) sign);
    if (args.size() != (squared ? 3 : 2) || !isCharacter(args.get(0), DEL)
        || squared && !isText(args.get(2), "2")) {
      return null;
    }
    String name = squared ? "Laplacian" : "Grad";
    int start = 1;
    if (!squared && parts.size() > 2) {
      IExpr operator = parts.get(1);
      if (isCharacter(operator, '\u22C5') || isCharacter(operator, '\u00B7')) {
        name = "Div";
        start = 2;
      } else if (isCharacter(operator, '\u00D7') || isCharacter(operator, named("Cross"))) {
        name = "Curl";
        start = 2;
      }
    }
    return name + "[" + rowSource(parts.subList(start, parts.size())) + ", "
        + source(args.get(1)) + "]";
  }

  /**
   * The limit, the quantified statement or the total derivative of the rest of a row which begins
   * with the sign of it.
   *
   * @return <code>null</code> if the row has another beginning
   */
  private String prefixOperator(List<IExpr> parts) {
    IExpr sign = parts.get(0);
    if (!sign.isAST()) {
      return null;
    }
    List<IExpr> args = positional((IAST) sign);
    if (args.size() != 2) {
      return null;
    }
    List<IExpr> body = parts.subList(1, parts.size());
    if (isHead(sign, "fractionbox")) {
      List<IExpr> above = visibleParts(args.get(0));
      return above.size() == 1 && !body.isEmpty() ? derivativeQuotient(above, args.get(1), body)
          : null;
    }
    if (isHead(sign, "tagbox") && isSymbol(args.get(1), "Dt")
        && (isCharacter(args.get(0), DIFFERENTIAL_D) || isCharacter(args.get(0), 'ⅆ'))) {
      return "Dt[" + rowSource(body) + "]";
    }
    if (isHead(sign, "subscriptbox")) {
      String name = isCharacter(args.get(0), FOR_ALL) ? "ForAll"
          : isCharacter(args.get(0), EXISTS) ? "Exists" : null;
      return name == null ? null
          : name + "[" + source(args.get(1)) + ", " + rowSource(body) + "]";
    }
    if (isHead(sign, "underscriptbox") && isCharacter(args.get(0), LIMIT)) {
      IExpr rule = args.get(1);
      String direction = "";
      if (isHead(rule, "tagbox")) {
        rule = rule.first();
      }
      List<IExpr> sides = visibleParts(rule);
      if (sides.size() != 3) {
        return null;
      }
      IExpr point = sides.get(2);
      if (isHead(point, "superscriptbox")
          && (isText(point.second(), "+") || isText(point.second(), "-"))) {
        direction = isText(point.second(), "+") ? ", Direction -> \"FromAbove\""
            : ", Direction -> \"FromBelow\"";
        point = point.first();
      }
      return "Limit[" + rowSource(body) + ", " + source(sides.get(0)) + " -> " + source(point)
          + direction + "]";
    }
    return null;
  }

  /**
   * The integral transform of <code>&#8497;_t[f](w)</code>, with the superscript <code>-1</code>
   * its inverse.
   *
   * @return <code>null</code> if the parts are something else
   */
  private String transform(IExpr operator, IExpr argument) {
    List<IExpr> call = visibleParts(operator);
    List<IExpr> variable = visibleParts(argument);
    if (call.size() != 4 || variable.size() != 3 || !isText(call.get(1), "[")
        || !isText(call.get(3), "]") || !isText(variable.get(0), "(")
        || !isText(variable.get(2), ")")) {
      return null;
    }
    IExpr sign = call.get(0);
    final boolean inverse = isHead(sign, "subsuperscriptbox");
    if (!inverse && !isHead(sign, "subscriptbox")) {
      return null;
    }
    List<IExpr> args = positional((IAST) sign);
    if (args.size() != (inverse ? 3 : 2) || inverse && !isInverseMark(args.get(2))) {
      return null;
    }
    String name = isCharacter(args.get(0), '\u2131') ? "FourierTransform"
        : isCharacter(args.get(0), '\u2112') ? "LaplaceTransform" : null;
    return name == null ? null
        : (inverse ? "Inverse" : "") + name + "[" + source(call.get(2)) + ", "
            + source(args.get(1)) + ", " + source(variable.get(1)) + "]";
  }

  /**
   * The integral of a row which begins with several integral signs and ends with a differential for
   * each of them, the one of the first sign last.
   *
   * @return <code>null</code> if the row has another form
   */
  private String multipleIntegral(List<IExpr> parts) {
    List<String[]> signs = new ArrayList<String[]>();
    List<IExpr> rest = parts;
    while (rest.size() == 1 && isHead(rest.get(0), "rowbox") || rest.size() >= 2) {
      if (rest.size() == 1) {
        List<IExpr> inner = rowParts(rest.get(0));
        if (inner.equals(rest)) {
          return null;
        }
        rest = inner;
        continue;
      }
      String[] limits = integralLimits(rest.get(0));
      if (limits == null) {
        break;
      }
      signs.add(limits);
      rest = rest.subList(1, rest.size());
    }
    if (signs.size() < 2) {
      return null;
    }
    StringBuilder iterators = new StringBuilder();
    for (String[] limits : signs) {
      String variable = rest.size() < 2 ? null : differentialVariable(rest.get(rest.size() - 1));
      if (variable == null) {
        return null;
      }
      iterators.append(", ").append(limits.length == 0 ? variable
          : "{" + variable + ", " + limits[0] + ", " + limits[1] + "}");
      rest = rest.subList(0, rest.size() - 1);
    }
    return "Integrate[" + rowSource(rest) + iterators + "]";
  }

  /** The variable of a row <code>&#8518;x</code>, or <code>null</code>. */
  private String differentialVariable(IExpr part) {
    if (!isHead(part, "rowbox")) {
      return null;
    }
    List<IExpr> differential = visibleParts(part);
    return differential.size() == 2 && (isCharacter(differential.get(0), DIFFERENTIAL_D)
        || isCharacter(differential.get(0), 'ⅆ')) ? source(differential.get(1)).trim() : null;
  }

  // ------------------------------------------------------------------ rows

  private static boolean isCharacter(IExpr part, char ch) {
    if (!part.isString() || ch == '\0') {
      return false;
    }
    String text = part.toString().trim();
    return text.length() == 1 && text.charAt(0) == ch;
  }

  private static boolean isText(IExpr part, String text) {
    return part.isString() && part.toString().equals(text);
  }

  /** Whether the character may be a part of an operator of several characters. */
  private static boolean isOperatorCharacter(char ch) {
    return "+-*/=<>!&|.:;@~?^".indexOf(ch) >= 0;
  }

  /**
   * The operators of several characters which contain one of the characters the linear syntax reads
   * as a piece of its own, see {@link #PUNCTUATION}.
   */
  private static final String[] SPLIT_OPERATORS = {"===", "=!=", "==", "!=", "<=", ">=", ":=",
      "^:=", "^=", "=.", "+=", "-=", "*=", "/=", "//=", "++", "--", "**", "->", "|->", "<->", "/;",
      "/:", "/.", "//.", "/@", "//@", "//", "/*", "@*"};

  private static boolean isOperatorText(String text) {
    return !text.isEmpty() && text.chars().allMatch(ch -> isOperatorCharacter((char) ch));
  }

  /** Whether the pieces of one row up to here are an operator, or the beginning of one. */
  private static boolean startsSplitOperator(String text) {
    for (String operator : SPLIT_OPERATORS) {
      if (operator.startsWith(text)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Append a piece of source behind another one. Two pieces which would run together into one
   * name are a product.
   */
  private static void juxtapose(StringBuilder result, String piece) {
    if (piece.length() > 0 && result.length() > 0) {
      char last = result.charAt(result.length() - 1);
      char first = piece.charAt(0);
      if (isOperatorCharacter(first) && (isOperatorCharacter(last)
          || (first == '.' && Character.isDigit(last)))) {
        // two operators beside each other are no longer one: u! = b is not u != b
        result.append(' ');
      }
    }
    boolean pieceStartsWithLetter = piece.length() > 0 && Character.isLetter(piece.charAt(0));
    boolean runHasLetter = false;
    for (int i = result.length() - 1; i >= 0; i--) {
      char ch = result.charAt(i);
      if (!Character.isLetterOrDigit(ch) && ch != '_' && ch != '$') {
        break;
      }
      runHasLetter |= Character.isLetter(ch) || ch == '$';
    }
    if (pieceStartsWithLetter) {
      if (result.length() > 0 && result.charAt(result.length() - 1) == '#') {
        result.append(' ');
      } else if (runHasLetter) {
        result.append('*');
      }
    } else if (runHasLetter && piece.length() > 0 && Character.isDigit(piece.charAt(0))) {
      // a number behind a name is a factor of its own: "mod", "7" is not the name mod7
      result.append('*');
    }
    result.append(piece);
  }

  /** <code>{head, iterator}</code> of the box of a sum or a product, which stands before its body. */
  private String[] bigOperator(IExpr part) {
    boolean under = isHead(part, "underscriptbox");
    if (!under && !isHead(part, "underoverscriptbox")) {
      return null;
    }
    List<IExpr> args = positional((IAST) part);
    if (args.size() != (under ? 2 : 3)) {
      return null;
    }
    String head = isCharacter(args.get(0), SUM) ? "Sum"
        : isCharacter(args.get(0), PRODUCT) ? "Product" : null;
    if (head == null) {
      return null;
    }
    String lower = source(args.get(1)).trim();
    if (under) {
      return new String[] {head, lower};
    }
    String upper = source(args.get(2)).trim();
    int equals = assignmentIndex(lower);
    if (equals < 0) {
      return new String[] {head, "{" + lower + ", " + upper + "}"};
    }
    return new String[] {head, "{" + lower.substring(0, equals).trim() + ", "
        + lower.substring(equals + 1).trim() + ", " + upper + "}"};
  }

  /** The index of the <code>=</code> of <code>n = 1</code>, which is no part of an operator. */
  private static int assignmentIndex(String s) {
    int depth = 0;
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      if (ch == '[' || ch == '{' || ch == '(') {
        depth++;
      } else if (ch == ']' || ch == '}' || ch == ')') {
        depth--;
      } else if (ch == '=' && depth == 0) {
        char previous = i > 0 ? s.charAt(i - 1) : ' ';
        char next = i + 1 < s.length() ? s.charAt(i + 1) : ' ';
        if ("=<>!:/+-".indexOf(previous) >= 0 || next == '=') {
          continue;
        }
        return i;
      }
    }
    return -1;
  }

  /** Whether the source has an assignment outside of every bracket. */
  private static boolean hasTopLevelAssignment(String s) {
    int depth = 0;
    boolean inString = false;
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      if (inString) {
        if (ch == '\\') {
          i++;
        } else if (ch == '"') {
          inString = false;
        }
        continue;
      }
      if (ch == '"') {
        inString = true;
      } else if (ch == '[' || ch == '{' || ch == '(') {
        depth++;
      } else if (ch == ']' || ch == '}' || ch == ')') {
        depth--;
      } else if (ch == '=' && depth == 0) {
        if (i + 1 < s.length() && (s.charAt(i + 1) == '=' || s.charAt(i + 1) == '!')) {
          // == === =!=
          while (i + 1 < s.length() && (s.charAt(i + 1) == '=' || s.charAt(i + 1) == '!')) {
            i++;
          }
          continue;
        }
        if (i > 0 && "<>!".indexOf(s.charAt(i - 1)) >= 0) {
          continue;
        }
        return true;
      }
    }
    return false;
  }

  private static boolean hasTopLevelComma(String s) {
    int depth = 0;
    boolean inString = false;
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      if (inString) {
        if (ch == '\\') {
          i++;
        } else if (ch == '"') {
          inString = false;
        }
      } else if (ch == '"') {
        inString = true;
      } else if (ch == '[' || ch == '{' || ch == '(') {
        depth++;
      } else if (ch == ']' || ch == '}' || ch == ')') {
        depth--;
      } else if (ch == ',' && depth == 0) {
        return true;
      }
    }
    return false;
  }

  /** Whether a value stands before the part <code>i</code>, which it would be multiplied with. */
  private static boolean hasPredecessor(List<IExpr> parts, int i) {
    for (int j = i - 1; j >= 0; j--) {
      IExpr part = parts.get(j);
      if (part.isString()) {
        String text = part.toString();
        if (text.equals("\n") || text.equals(",") || text.equals(";") || text.equals("{")
            || text.equals("(") || text.equals("[")) {
          return false;
        }
        if (codeText(text).trim().isEmpty()) {
          continue;
        }
      }
      return true;
    }
    return false;
  }

  /** <code>{lower, upper}</code>, an empty array for an integral without limits, or <code>null</code>. */
  private String[] integralLimits(IExpr part) {
    if (isCharacter(part, INTEGRAL)) {
      return new String[0];
    }
    if (isHead(part, "subsuperscriptbox")) {
      List<IExpr> args = positional((IAST) part);
      if (args.size() == 3 && isCharacter(args.get(0), INTEGRAL)) {
        return new String[] {source(args.get(1)).trim(), source(args.get(2)).trim()};
      }
    }
    return null;
  }

  /** <code>{integrand, variable}</code> of the boxes behind an integral sign, or <code>null</code>. */
  private String[] integralBody(List<IExpr> parts) {
    if (parts.size() == 1 && isHead(parts.get(0), "rowbox")
        && ((IAST) parts.get(0)).argSize() >= 1 && parts.get(0).first().isList()) {
      return integralBody(((IAST) parts.get(0).first()).copyTo());
    }
    if (parts.size() < 2) {
      return null;
    }
    // the last part is the row of the differential and its variable
    String variable = differentialVariable(parts.get(parts.size() - 1));
    if (variable == null) {
      return null;
    }
    String integrand = rowSource(parts.subList(0, parts.size() - 1));
    return integrand.trim().isEmpty() ? null : new String[] {integrand, variable};
  }

  /** The arguments of <code>f ( x , y )</code>, or <code>null</code> if the row has no comma. */
  private List<String> callArguments(IExpr part) {
    if (!isHead(part, "rowbox") || ((IAST) part).argSize() < 1 || !part.first().isList()) {
      return null;
    }
    List<IExpr> elements = ((IAST) part.first()).copyTo();
    boolean comma = false;
    for (IExpr element : elements) {
      comma |= isText(element, ",");
    }
    if (!comma) {
      return null;
    }
    List<String> arguments = new ArrayList<String>();
    StringBuilder current = new StringBuilder();
    for (IExpr element : elements) {
      if (isText(element, ",")) {
        arguments.add(current.toString());
        current.setLength(0);
      } else {
        current.append(source(element));
      }
    }
    arguments.add(current.toString());
    return arguments;
  }

  /** Whether the script is <code>-1</code>, the mark of an inverse function. */
  private static boolean isInverseMark(IExpr script) {
    return script.isAST(S.RowBox, 2) && script.first().isList2()
        && isText(script.first().first(), "-") && isText(script.first().second(), "1")
        || isText(script, "-1");
  }

  /**
   * Whether the superscript box is an inverse function with a name of its own, like
   * <code>sin^-1</code>; <code>log^-1(x)</code> is a power.
   */
  private static boolean isInverseFunction(IExpr superscript) {
    return isInverseMark(superscript.second()) && superscript.first().isString()
        && INVERSE_NAMES.containsKey(superscript.first().toString().trim());
  }

  /**
   * The source of the function which a part in front of parentheses calls in
   * <code>TraditionalForm</code>: a name, a name with an exponent such as <code>sin^2</code> or
   * <code>sin^-1</code>, or a derivative.
   *
   * @return <code>null</code> if the part is no function
   */
  private String calledFunction(IExpr part) {
    if (part.isString()) {
      String text = part.toString().trim();
      if (text.isEmpty() || !text.chars().allMatch(Character::isLetterOrDigit)
          || !Character.isLetter(text.charAt(0)) || CODE.containsKey(text.charAt(0))) {
        return null;
      }
      return TRADITIONAL_NAMES.getOrDefault(text, text);
    }
    if (isHead(part, "rowbox") && part.first().isList() && part.first().argSize() == 4
        && isText(((IAST) part.first()).arg2(), "(")
        && calledFunction(((IAST) part.first()).arg1()) != null) {
      // f(x)(y)
      return source(part);
    }
    if (isHead(part, "superscriptbox") && ((IAST) part).argSize() >= 2) {
      IExpr base = part.first();
      if (primeMarks(part.second()) > 0 || derivativeOrders(part.second()) != null) {
        return source(part);
      }
      String written = base.isString() ? base.toString().trim() : "";
      return isInverseFunction(part) ? INVERSE_NAMES.get(written) : TRADITIONAL_NAMES.get(written);
    }
    return null;
  }

  /** The source of a row: its parts one after the other. */
  private String rowSource(List<IExpr> parts) {
    StringBuilder result = new StringBuilder();
    // the operator characters at the end of the result which are pieces of this row
    String operatorRun = "";
    int i = 0;
    while (i < parts.size()) {
      IExpr part = parts.get(i);
      final String previousRun = operatorRun;
      operatorRun = "";
      if (i + 1 < parts.size()) {
        // a sum or a product stands before its body, which is the rest of the row
        String[] operator = bigOperator(part);
        if (operator != null) {
          String body = rowSource(parts.subList(i + 1, parts.size()));
          juxtapose(result, operator[0] + "[" + body + ", " + operator[1] + "]");
          break;
        }
        List<IExpr> rest = parts.subList(i, parts.size());
        String prefixed = delOperator(rest);
        if (prefixed == null) {
          prefixed = prefixOperator(rest);
        }
        if (prefixed == null && integralLimits(part) != null) {
          prefixed = multipleIntegral(rest);
        }
        if (prefixed != null) {
          juxtapose(result, prefixed);
          break;
        }
        String transform = transform(part, parts.get(i + 1));
        if (transform != null) {
          juxtapose(result, transform);
          i += 2;
          continue;
        }
        // so does the integral sign; the differential which ends the body names the variable
        String[] limits = integralLimits(part);
        if (limits != null) {
          String[] body = integralBody(parts.subList(i + 1, parts.size()));
          if (body != null) {
            String iterator = limits.length == 0 ? body[1]
                : "{" + body[1] + ", " + limits[0] + ", " + limits[1] + "}";
            juxtapose(result, "Integrate[" + body[0] + ", " + iterator + "]");
            break;
          }
        }
        // and the partial derivative operator
        if (isHead(part, "subscriptbox")) {
          List<IExpr> args = positional((IAST) part);
          if (args.size() == 2 && isCharacter(args.get(0), PARTIAL_D)) {
            String body = rowSource(parts.subList(i + 1, parts.size()));
            result.append("(D[").append(body).append(", ").append(source(args.get(1)))
                .append("])");
            break;
          }
        }
      }
      if (i + 2 < parts.size() && isCharacter(part, LEFT_BAR)
          && isCharacter(parts.get(i + 2), RIGHT_BAR)) {
        juxtapose(result, "Abs[" + source(parts.get(i + 1)) + "]");
        i += 3;
        continue;
      }
      if (i + 3 < parts.size() && isText(parts.get(i + 1), "(")
          && isText(parts.get(i + 3), ")")) {
        if (traditional && isHead(part, "subsuperscriptbox") && isText(part.first(), "log")) {
          // the exponent of a logarithm with a base
          List<IExpr> args = positional((IAST) part);
          juxtapose(result, "((Log[" + source(args.get(1)) + ", " + source(parts.get(i + 2))
              + "])^(" + source(args.get(2)) + "))");
          i += 4;
          continue;
        }
        if (traditional && isHead(part, "subscriptbox") && isText(part.first(), "log")
            && positional((IAST) part).size() == 2) {
          juxtapose(result,
              "Log[" + source(part.second()) + ", " + source(parts.get(i + 2)) + "]");
          i += 4;
          continue;
        }
        String name = traditional ? calledFunction(part) : null;
        if (name != null) {
          // sin(x), sin^2(x), sin^-1(x) and f(x)
          List<String> arguments = callArguments(parts.get(i + 2));
          String call = name + "["
              + (arguments == null ? source(parts.get(i + 2)) : String.join(", ", arguments)) + "]";
          IExpr exponent = isHead(part, "superscriptbox") && !isInverseFunction(part)
              && primeMarks(part.second()) == 0 && derivativeOrders(part.second()) == null
                  ? part.second() : null;
          juxtapose(result, exponent == null ? call : "((" + call + ")^(" + source(exponent) + "))");
          i += 4;
          continue;
        }
        // f(x, y) written the way a textbook writes it
        List<String> arguments = callArguments(parts.get(i + 2));
        if (arguments != null) {
          result.append(source(part)).append('[').append(String.join(", ", arguments))
              .append(']');
          i += 4;
          continue;
        }
      }
      String piece = source(part);
      if (i > 0 && isHead(part, "rowbox") && part.first().isList2()
          && (isText(part.first().first(), "++") || isText(part.first().first(), "--"))) {
        // the operator stands in front of its operand, not behind what is before the row
        piece = "(" + piece + ")";
      }
      if (isHead(part, "rowbox") && hasPredecessor(parts, i) && hasTopLevelAssignment(piece)
          && !hasTopLevelComma(piece)) {
        // a row of its own is a group: its assignment must not take what stands before it
        int semicolons = 0;
        while (semicolons < piece.length()
            && piece.charAt(piece.length() - 1 - semicolons) == ';') {
          semicolons++;
        }
        piece = (semicolons & 1) != 0 ? "(" + piece.substring(0, piece.length() - 1) + ");"
            : "(" + piece + ")";
      }
      if (part.isString() && isOperatorText(piece)) {
        operatorRun = previousRun + piece;
        if (!previousRun.isEmpty() && startsSplitOperator(operatorRun)) {
          // a := b is written with the pieces ":" and "="
          result.append(piece);
          i++;
          continue;
        }
        if (piece.equals(".") && i > 0 && i + 1 == parts.size() && parts.get(i - 1).isString()
            && result.length() > 0 && Character.isDigit(result.charAt(result.length() - 1))) {
          // the number 1.
          result.append(piece);
          i++;
          continue;
        }
        operatorRun = piece;
      }
      juxtapose(result, piece);
      i++;
    }
    return result.toString();
  }

  // ------------------------------------------------------------------ graphics

  /** <code>Uncompress["..."]</code> for <code>CompressedData["..."]</code>, the data else. */
  private static IExpr data(IExpr data) {
    if (isHead(data, "compresseddata") && data.isAST1() && data.first().isString()) {
      String text = data.first().toString();
      StringBuilder buf = new StringBuilder(text.length());
      for (int i = 0; i < text.length(); i++) {
        // the notebook breaks the lines of the text
        if (!Character.isWhitespace(text.charAt(i))) {
          buf.append(text.charAt(i));
        }
      }
      return F.unaryAST1(S.Uncompress, F.stringx(buf.toString()));
    }
    return data;
  }

  /** The image or the graphics a <code>GraphicsBox</code> is the box of. */
  private static IExpr graphics(IAST box) {
    IExpr image = image(box);
    return image != null ? image : vector(box);
  }

  /**
   * The arguments <code>data, type, options...</code> of the image which
   * <code>GraphicsBox[TagBox[RasterBox[data, rectangle, range, ...], BoxForm`ImageTag[type, options...], ...], ...]</code>
   * is the box of - or, with a <code>Raster3DBox</code> in a <code>Graphics3DBox</code>, of the
   * 3D image.
   *
   * @param rasterHead <code>"rasterbox"</code> or <code>"raster3dbox"</code>
   * @return <code>null</code> if the box isn't the box of an image
   */
  private static List<IExpr> imageArguments(IAST box, String rasterHead) {
    if (box.argSize() < 1 || !isHead(box.arg1(), "tagbox")) {
      return null;
    }
    IAST tagBox = (IAST) box.arg1();
    if (tagBox.argSize() < 2 || !isHead(tagBox.arg1(), rasterHead)) {
      return null;
    }
    IAST imageTag = null;
    for (int i = 2; i < tagBox.size(); i++) {
      if (isHead(tagBox.get(i), "imagetag")) {
        imageTag = (IAST) tagBox.get(i);
        break;
      }
    }
    IAST raster = (IAST) tagBox.arg1();
    if (imageTag == null || raster.argSize() < 1) {
      return null;
    }
    List<IExpr> arguments = new ArrayList<IExpr>(imageTag.argSize() + 1);
    arguments.add(data(raster.arg1()));
    for (int i = 1; i < imageTag.size(); i++) {
      IExpr argument = imageTag.get(i);
      if (i == 1 || argument.isRuleAST()) {
        arguments.add(argument);
      }
    }
    return arguments;
  }

  /**
   * The image a <code>GraphicsBox</code> is the box of: <code>Image[data, type, options...]</code>.
   *
   * @return <code>null</code> if the box isn't the box of an image
   */
  private static IExpr image(IAST box) {
    List<IExpr> arguments = imageArguments(box, "rasterbox");
    if (arguments == null) {
      return null;
    }
    IASTAppendable image = F.ast(S.Image, arguments.size());
    for (IExpr argument : arguments) {
      image.append(argument);
    }
    // the rectangle {{0, h}, {w, 0}} of an image says that its rows run from the top; one which
    // isn't turned over has them from the bottom
    IAST raster = (IAST) ((IAST) box.arg1()).arg1();
    if (raster.argSize() >= 2 && raster.arg2().isList2() && raster.arg2().first().isList2()
        && raster.arg2().second().isList2()) {
      double y0 = raster.arg2().first().second().evalfNaN();
      double y1 = raster.arg2().second().second().evalfNaN();
      if (y0 < y1) {
        return F.binaryAST2(S.ImageReflect, image, F.Rule(S.Top, S.Bottom));
      }
    }
    return image;
  }

  /** The primitive which a box of a graphics is the box of. */
  private static ISymbol primitive(String head) {
    switch (head) {
      case "graphicsbox":
        return S.Graphics;
      case "graphics3dbox":
        return S.Graphics3D;
      case "spherebox":
        return S.Sphere;
      case "cuboidbox":
        return S.Cuboid;
      case "cylinderbox":
        return S.Cylinder;
      case "conebox":
        return S.Cone;
      case "tubebox":
        return S.Tube;
      case "point3dbox":
        return S.Point;
      case "line3dbox":
        return S.Line;
      case "polygon3dbox":
        return S.Polygon;
      case "arrow3dbox":
        return S.Arrow;
      case "pointbox":
        return S.Point;
      case "linebox":
        return S.Line;
      case "diskbox":
        return S.Disk;
      case "rectanglebox":
        return S.Rectangle;
      case "polygonbox":
        return S.Polygon;
      case "circlebox":
        return S.Circle;
      case "arrowbox":
        return S.Arrow;
      case "insetbox":
        return S.Inset;
      case "beziercurvebox":
        return S.BezierCurve;
      case "rasterbox":
        return S.Raster;
      default:
        return null;
    }
  }

  /** Whether a part of the box is a box which {@link #vector(IExpr)} doesn't turn into a primitive. */
  private static boolean hasUnknownBox(IExpr box) {
    if (!box.isAST()) {
      return false;
    }
    IAST ast = (IAST) box;
    String head = headName(ast);
    if (head != null && head.endsWith("box") && primitive(head) == null
        && !head.equals("tagbox") && !head.equals("stylebox") && !head.equals("filledcurvebox")
        && !head.equals("joinedcurvebox")) {
      return true;
    }
    for (int i = 1; i < ast.size(); i++) {
      if (hasUnknownBox(ast.get(i))) {
        return true;
      }
    }
    return false;
  }

  /** The graphics of a <code>GraphicsBox</code> of primitives. */
  private static IExpr vector(IExpr box) {
    if (!box.isAST()) {
      return box;
    }
    IAST ast = (IAST) box;
    String head = headName(ast);
    if (head != null) {
      if (head.equals("compresseddata")) {
        return data(ast);
      }
      if (head.equals("tagbox") && ast.argSize() >= 1) {
        return vector(ast.arg1());
      }
      if (head.equals("stylebox") && ast.argSize() >= 1) {
        // the directives stand before what they style
        IASTAppendable list = F.ListAlloc(ast.argSize());
        for (int i = 2; i < ast.size(); i++) {
          if (!ast.get(i).isRuleAST()) {
            list.append(vector(ast.get(i)));
          }
        }
        list.append(vector(ast.arg1()));
        return list;
      }
      if (head.equals("filledcurvebox") && ast.argSize() >= 2) {
        return F.unaryAST1(S.Polygon, vector(ast.arg2()));
      }
      if (head.equals("joinedcurvebox") && ast.argSize() >= 2) {
        return F.unaryAST1(S.JoinedCurve, F.List(F.unaryAST1(S.Line, vector(ast.arg2()))));
      }
      ISymbol primitive = primitive(head);
      if (primitive != null) {
        IASTAppendable result = F.ast(primitive, ast.argSize());
        for (int i = 1; i < ast.size(); i++) {
          result.append(vector(ast.get(i)));
        }
        return result;
      }
    }
    IASTAppendable result = F.ast(ast.head(), ast.argSize());
    for (int i = 1; i < ast.size(); i++) {
      result.append(vector(ast.get(i)));
    }
    return result;
  }
}
