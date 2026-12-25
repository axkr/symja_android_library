/*
 * Copyright 2005-2008 Axel Kramer (axelclk@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.matheclipse.parser.client;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.matheclipse.parser.client.operator.Operator;

public abstract class Scanner {

  /** The error for a comment which the input doesn't close. */
  public static final String OPEN_COMMENT =
      "Comment doesn't end with '*)' (open multiline comment)";

  /** The error for a string which the input doesn't close. */
  public static final String OPEN_STRING = "string - end of string not reached.";


  /** Token type: End-of_File */
  protected static final int TT_EOF = 0;

  /** Token type: opening bracket for associations */
  protected static final int TT_ASSOCIATION_OPEN = 10;

  /** Token type: closing bracket for associations */
  protected static final int TT_ASSOCIATION_CLOSE = 11;

  /** Token type: opening bracket for function arguments */
  protected static final int TT_ARGUMENTS_OPEN = 12;

  /** Token type: closing bracket for function arguments */
  protected static final int TT_ARGUMENTS_CLOSE = 13;

  /** Token type: opening bracket '(' for sub-formulas with higher precedence */
  protected static final int TT_PRECEDENCE_OPEN = 14;

  /** Token type: closing bracket ')' for sub-formulas with higher precedence */
  protected static final int TT_PRECEDENCE_CLOSE = 15;

  /** Token type: opening curly braces '{' for starting lists */
  protected static final int TT_LIST_OPEN = 16;

  /** Token type: closing curly braces '}' for ending lists */
  protected static final int TT_LIST_CLOSE = 17;

  /** Token type: opening brackets for starting the &quot;index part&quot; of an expression */
  protected static final int TT_PARTOPEN = 18;

  /** Token type: closing brackets for ending the &quot;index part&quot; of an expression */
  protected static final int TT_PARTCLOSE = 19;

  /** Token type: operator ';;' */
  /** <code>\u230A</code> - the opening bracket of <code>Floor</code>, as in <code>⌊x⌋</code> */
  protected static final int TT_FLOOR_OPEN = 20;

  /** <code>\u230B</code> - the closing bracket of <code>Floor</code> */
  protected static final int TT_FLOOR_CLOSE = 21;

  /** <code>\u2308</code> - the opening bracket of <code>Ceiling</code>, as in <code>⌈x⌉</code> */
  protected static final int TT_CEILING_OPEN = 22;

  /** <code>\u2309</code> - the closing bracket of <code>Ceiling</code> */
  protected static final int TT_CEILING_CLOSE = 23;

  /**
   * <code>\u2329</code> or <code>\u3008</code> - the opening bracket of <code>AngleBracket</code>,
   * as in <code>\u2329a, b\u232A</code>
   */
  protected static final int TT_ANGLE_OPEN = 24;

  /** <code>\u232A</code> or <code>\u3009</code> - the closing bracket of <code>AngleBracket</code> */
  protected static final int TT_ANGLE_CLOSE = 25;

  /** <code>\[LeftBracketingBar]</code> - the opening bar of <code>BracketingBar</code> */
  protected static final int TT_BRACKETING_BAR_OPEN = 26;

  /** <code>\[RightBracketingBar]</code> */
  protected static final int TT_BRACKETING_BAR_CLOSE = 27;

  /** <code>\[LeftDoubleBracketingBar]</code> - the opening bar of <code>DoubleBracketingBar</code> */
  protected static final int TT_DOUBLE_BRACKETING_BAR_OPEN = 28;

  /** <code>\[RightDoubleBracketingBar]</code> */
  protected static final int TT_DOUBLE_BRACKETING_BAR_CLOSE = 29;

  /**
   * The head of the expression a pair of matching brackets encloses, for the opening tokens
   * {@link #TT_ANGLE_OPEN}, {@link #TT_BRACKETING_BAR_OPEN} and
   * {@link #TT_DOUBLE_BRACKETING_BAR_OPEN}; the closing token is the next one.
   */
  protected static String matchfixHead(int openToken) {
    return openToken == TT_ANGLE_OPEN ? "AngleBracket"
        : openToken == TT_BRACKETING_BAR_OPEN ? "BracketingBar" : "DoubleBracketingBar";
  }

  /** The closing character of a pair of matching brackets, for the error message. */
  protected static String matchfixClose(int openToken) {
    return openToken == TT_ANGLE_OPEN ? "\u232A"
        : openToken == TT_BRACKETING_BAR_OPEN ? "\uF604" : "\uF606";
  }

  protected static final int TT_SPAN = 30;

  /** Token type: operator found in input string */
  protected static final int TT_OPERATOR = 31;

  /** ',' operator */
  protected static final int TT_COMMA = 134;

  /** '%' operator */
  protected static final int TT_PERCENT = 135;

  /** Token type: string surrounded by &quot;....&quot; */
  protected static final int TT_STRING = 136;

  /** Token type: identifier name */
  protected static final int TT_IDENTIFIER = 137;

  /** Token type: digit 0,1,2,3,4,5,6,7,8,9 */
  protected static final int TT_DIGIT = 138;

  /** Token type: slot # */
  protected static final int TT_SLOT = 140;

  /** Token type: slot sequence ## */
  protected static final int TT_SLOTSEQUENCE = 141;

  /** Token type: pattern '_' */
  protected static final int TT_BLANK = 142;

  /** Token type: pattern '__' */
  protected static final int TT_BLANK_BLANK = 143;

  /** Token type: pattern '___' */
  protected static final int TT_BLANK_BLANK_BLANK = 144;

  /** Token type: pattern '_.' */
  protected static final int TT_BLANK_OPTIONAL = 145;

  /** Token type: pattern '_:' */
  protected static final int TT_BLANK_COLON = 146;

  /** Token type: pattern ''' (single apostrophe) for writing derivatives */
  protected static final int TT_DERIVATIVE = 147;

  /**
   * New line token for character '\n'. This token will only be scanned, if {@link #fScriptMode} is
   * <code>true</code> and the recursion depth {@link #fRecursionDepth} of the already parsed AST
   * nodes has depth <code>0</code>. Otherwise the newline is scanned like a whitespace character.
   *
   * <p>
   * The depth is the recursion depth of the parser rather than a count of open brackets, which is
   * what makes a newline continue the expression in both of the cases where it has to: inside
   * <code>(</code>, <code>[</code>, <code>{</code>, <code>[[</code> or <code>&lt;|</code>, and
   * part-way through an operator, as in a line ending in <code>+</code> or <code>:=</code>.
   */
  protected static final int TT_NEWLINE = 150;

  /**
   * Token type: a box escape <code>\( ... \)</code> or <code>\!\( ... \)</code>, the way a
   * notebook writes a formula or an image into plain text. The whole escape is one token:
   * {@link #fBoxText} is the text between the delimiters and {@link #fBoxInterpret} tells whether
   * it began with <code>\!</code>, which asks for the expression the boxes stand for instead of
   * the boxes themselves.
   */
  protected static final int TT_BOX_ESCAPE = 151;

  /**
   * The characters WMA keeps in a string for the box escapes <code>\!</code>, <code>\(</code>,
   * <code>\*</code>, <code>\)</code> and <code>\`</code>. In input they are read like the
   * escapes they stand for, so that a string which holds a box escape can be parsed again.
   */
  public static final char BOX_BANG = '\uF7C1';
  public static final char BOX_OPEN = '\uF7C9';
  public static final char BOX_SEPARATOR = '\uF7C8';
  public static final char BOX_CLOSE = '\uF7C0';
  public static final char BOX_FORM = '\uF7CD';

  // ----------------optimized identifier management------------------
  private static final String string_a = "a", string_b = "b", string_c = "c", string_d = "d",
      string_e = "e", string_f = "f", string_g = "g", string_h = "h", string_i = "i",
      string_j = "j", string_k = "k", string_l = "l", string_m = "m", string_n = "n",
      string_o = "o", string_p = "p", string_q = "q", string_r = "r", string_s = "s",
      string_t = "t", string_u = "u", string_v = "v", string_w = "w", string_x = "x",
      string_y = "y", string_z = "z";
  private static final String string_A = "A", string_B = "B", string_C = "C", string_D = "D",
      string_E = "E", string_F = "F", string_G = "G", string_H = "H", string_I = "I",
      string_J = "J", string_K = "K", string_L = "L", string_M = "M", string_N = "N",
      string_O = "O", string_P = "P", string_Q = "Q", string_R = "R", string_S = "S",
      string_T = "T", string_U = "U", string_V = "V", string_W = "W", string_X = "X",
      string_Y = "Y", string_Z = "Z";
  private static final String var_a = "$a", var_b = "$b", var_c = "$c", var_d = "$d", var_e = "$e",
      var_f = "$f", var_g = "$g", var_h = "$h", var_i = "$i", var_j = "$j", var_k = "$k",
      var_l = "$l", var_m = "$m", var_n = "$n", var_o = "$o", var_p = "$p", var_q = "$q",
      var_r = "$r", var_s = "$s", var_t = "$t", var_u = "$u", var_v = "$v", var_w = "$w",
      var_x = "$x", var_y = "$y", var_z = "$z";

  /**
   * Simple bracket balancer for pairs of &quot;( )&quot;, &quot;[ ]&quot;, &quot;{ }&quot;
   * brackets.
   *
   * <p>
   * Doesn't work for comments or strings at the moment.
   *
   * @param sourceCode the source which should be checked for balanced brackets
   * @return the resulting String which can close the "open brackets" or <code>null</code> if the
   *         brackets are unbalanced.
   */
  public static String balanceCode(CharSequence sourceCode) {
    Deque<Character> openBracketStack = new ArrayDeque<Character>();

    for (int j = 0; j < sourceCode.length(); j++) {
      char ch = sourceCode.charAt(j);
      switch (ch) {
        case '{':
        case '(':
        case '[':
          openBracketStack.push(ch);
          break;
        case '}':
          if (openBracketStack.isEmpty()) {
            return null;
          }
          ch = openBracketStack.pop();
          if (!(ch == '{')) {
            return null;
          }
          break;
        case ')':
          if (openBracketStack.isEmpty()) {
            return null;
          }
          ch = openBracketStack.pop();
          if (!(ch == '(')) {
            return null;
          }
          break;
        case ']':
          if (openBracketStack.isEmpty()) {
            return null;
          }
          ch = openBracketStack.pop();
          if (!(ch == '[')) {
            return null;
          }
          break;
        default:
          // do nothing
      }
    }
    if (!openBracketStack.isEmpty()) {
      StringBuilder builder = new StringBuilder();
      char ch = 0;
      while (!openBracketStack.isEmpty()) {
        ch = openBracketStack.pop();
        switch (ch) {
          case '{':
            builder.append('}');
            break;
          case '(':
            builder.append(')');
            break;
          case '[':
            builder.append(']');
            break;
          default:
        }
      }
      return builder.toString();
    }
    return "";
  }

  /**
   * Call method <code>balanceCode()</code>, and if missing closing &quot;( )&quot;, &quot;[
   * ]&quot;, &quot;{ }&quot; brackets are found, append them to the end of <code>sourceCode</code>.
   *
   * @param sourceCode the (unbalanced) source code string
   * @return
   */
  public static String appendMissingBrackets(String sourceCode) {
    String balanceCode = balanceCode(sourceCode);
    if (balanceCode != null && balanceCode.length() > 0) {
      return sourceCode + balanceCode;
    }
    return sourceCode;
  }

  /**
   *
   *
   * <ul>
   * <li><code>0</code> - means all bracket levels are balanced
   * <li><code>-1</code> - means a closing bracket is missing
   * <li><code>1</code> - means the brackets are not balanced brackets
   * </ul>
   *
   * @param sourceCode
   * @return
   */
  public static int isBalancedCode(CharSequence sourceCode) {
    Deque<Character> openBracketStack = new ArrayDeque<Character>();

    int length = sourceCode.length();
    for (int j = 0; j < length; j++) {
      char ch = sourceCode.charAt(j);
      switch (ch) {
        case '{':
        case '(':
        case '[':
          openBracketStack.push(ch);
          break;
        case '<':
          if (j < length - 1 && sourceCode.charAt(j + 1) == '|') {
            openBracketStack.push(ch);
          }
          break;
        case '}':
          if (openBracketStack.isEmpty()) {
            return 1;
          }
          ch = openBracketStack.pop();
          if (ch != '{') {
            return 1;
          }
          break;
        case ')':
          if (openBracketStack.isEmpty()) {
            return 1;
          }
          ch = openBracketStack.pop();
          if (ch != '(') {
            return 1;
          }
          break;
        case ']':
          if (openBracketStack.isEmpty()) {
            return 1;
          }
          ch = openBracketStack.pop();
          if (ch != '[') {
            return 1;
          }
          break;
        case '|':
          if (j < length - 1 && sourceCode.charAt(j + 1) == '>') {
            if (openBracketStack.isEmpty()) {
              return 1;
            }
            ch = openBracketStack.pop();
            if (ch != '<') {
              return 1;
            }
          }
          break;
        default:
          // do nothing
      }
    }
    if (!openBracketStack.isEmpty()) {
      return -1;
    }
    return 0;
  }

  /** Current parser input string */
  protected char[] fInputString;

  /** Recursion depth for brackets. */
  protected int fRecursionDepth;

  /** Current input character */
  protected char fCurrentChar;

  /** The position of the current character in the input string */
  protected int fCurrentPosition;

  /** Current input token */
  protected int fToken;

  /** The last determined operator string */
  protected String fOperatorString;

  /** The position in the input where {@link #fOperatorString} starts. */
  protected int fOperatorStartPosition;

  /** The text between the delimiters of the box escape which was scanned last. */
  protected String fBoxText;

  /** Whether the box escape which was scanned last began with <code>\!</code>. */
  protected boolean fBoxInterpret;

  /** protected List<Operator> fOperList; */
  protected List<Operator> fOperList;

  /**
   * A resizable view onto {@link #fInputString}, so that scanning an operator token can probe the
   * operator table without building a String for every prefix it tries.
   *
   * <p>
   * Operator tokens are scanned longest-match-wins: for <code>^:=</code> the scanner asks the table
   * about <code>^</code>, then <code>^:</code>, then <code>^:=</code>. Materializing each of those
   * copied the same characters over and over, so a k-character operator cost k allocations and
   * O(k^2) copying. The table is keyed by a trie whose sequencer only ever calls
   * <code>charAt</code> and <code>length</code>, so a plain view is enough to look one up.
   *
   * <p>
   * The instance is reused across probes and across tokens, so it must not be handed to anything
   * that keeps it. Only {@link #fOperatorString} - built once, from the winning prefix - escapes.
   */
  protected final class InputWindow implements CharSequence {
    private int offset;
    private int count;

    /**
     * Point the window at <code>count</code> characters of the input starting at
     * <code>offset</code>. Public because {@link Scanner} subclasses live in other packages.
     */
    public void set(int offset, int count) {
      this.offset = offset;
      this.count = count;
    }

    @Override
    public int length() {
      return count;
    }

    @Override
    public char charAt(int index) {
      return fInputString[offset + index];
    }

    @Override
    public CharSequence subSequence(int start, int end) {
      return new String(fInputString, offset + start, end - start);
    }

    @Override
    public String toString() {
      return new String(fInputString, offset, count);
    }
  }

  /** Reusable probe window for {@link #getOperator()}. */
  protected final InputWindow fOperatorWindow = new InputWindow();

  /** Row counter for reporting the row where a syntax error occurred. */
  protected int fRowCounter;

  /**
   * Read the input as a script: several expressions, separated by newlines, rather than one
   * expression.
   *
   * <p>
   * This is a property of the syntax and has nothing to do with <code>BeginPackage</code> - or with
   * {@link org.matheclipse.core.eval.EvalEngine}'s own package mode, which is about what a
   * definition is allowed to overwrite while a package loads. The two flags are independent.
   */
  protected boolean fScriptMode = false;

  /** Current rows start position for reporting syntax errors */
  protected int fCurrentColumnStartPosition;

  /**
   * If <code>true</code> the <code>*</code> operator must be written for a <code>Times()</code>
   * expression. I.e. you cannot write <code>2(b+c)</code> anymore, but have to write <code>2*(b+c)
   * </code> to get <code>Times(2, Plus(b, c))</code>.
   *
   * <p>
   * You also enable
   * <a href="https://en.wikipedia.org/wiki/Scientific_notation#E-notation">scientific
   * E-notation</a>. I.e. <code>1E-2</code> is converted to a double value <code>0.01</code> for
   * floating point numbers and not parsed as <code>Plus(-2, E)</code> anymore.
   *
   * <p>
   * You also enable integer literal input with a prefix, similar to
   * <a href="https://docs.oracle.com/javase/tutorial/java/nutsandbolts/datatypes.html">Java integer
   * literals</a>
   *
   * <ul>
   * <li><code>0b</code> or <code>0B</code> for binary numbers
   * <li><code>0x</code> or <code>0X</code> for hexadecimal numbers
   * <li><code>0o</code> or <code>0O</code> for octal numbers
   * </ul>
   */
  protected final boolean fExplicitTimes;

  /** Initialize Scanner without a math-expression */
  protected Scanner(boolean scriptMode, boolean explicitTimes) {
    fScriptMode = scriptMode;
    fExplicitTimes = explicitTimes;
    initializeNullScanner();
  }

  /**
   * Get the character at the current position in the parsed input string.
   *
   * @return the character at the current position in the parsed input string.
   */
  protected final char charAtPosition() {
    return fInputString[fCurrentPosition];
  }

  /**
   * Return <code>'\0'</code> space character if the scanner is at the end of the input string;
   * otherwise return the character at the current position.
   * 
   * @return the character at the current position in the parsed input string or the
   *         <code>'\0'</code> space character if the scanner is at the end of the input string.
   */
  protected final char checkedCharAtPosition() {
    return fInputString.length > fCurrentPosition ? fInputString[fCurrentPosition] : '\0';
  }

  /**
   * Test if the character following a just scanned <code>#</code> or <code>##</code> can start the
   * slot's number or name. A slot argument must follow the <code>#</code> directly:
   * <code># x</code> is the product <code>#1*x</code> and not the named slot <code>#x</code>.
   *
   * @return <code>false</code> at the end of the input or if white space follows
   */
  protected final boolean isSlotArgumentAdjacent() {
    if (fInputString.length > fCurrentPosition) {
      char ch = fInputString[fCurrentPosition];
      return !Character.isWhitespace(ch);
    }
    return false;
  }

  /**
   * Create a string with first character 1 appending exponent times 0.
   *
   * @param nonNegativeExponent the number of <code>0</code> which should be appended; the number
   *        must be a non-negative integer.
   * @return
   */
  protected static StringBuilder createPowersOf10(int nonNegativeExponent) {
    StringBuilder buf = new StringBuilder(nonNegativeExponent + 1);
    buf.append("1");
    for (int i = 0; i < nonNegativeExponent; i++) {
      buf.append('0');
    }
    return buf;
  }

  /**
   * Verify the length of the input string and get the next character from the input string. If the
   * current position is greater than the input length, set current character to SPACE and token to
   * TT_EOF.
   */
  protected void getChar() {
    if (isValidPosition()) {
      getNextChar();
      return;
    }
    fCurrentPosition = fInputString.length + 1;
    fCurrentChar = ' ';
    fToken = TT_EOF;
  }

  /**
   * The name after <code>&lt;&lt;</code>, read as a name rather than as an expression.
   *
   * <p>
   * <code>&lt;&lt;CoffeeLiqueur`CUSockets`</code> loads a context and
   * <code>&lt;&lt;dir/file.wl</code> a file; neither is an expression - the backticks would be read
   * as contexts of nothing and the slashes as division. Reads everything up to the first space as
   * the name; balanced brackets belong to it, so <code>&lt;&lt;f[x]</code> reads the file
   * <code>f[x]</code>.
   *
   * @return the name, or <code>null</code> when what follows is not one (a quoted string, which is
   *         read as the expression it is)
   */
  protected String scanFileName() {
    int position = fCurrentPosition;
    while (position < fInputString.length
        && (fInputString[position] == ' ' || fInputString[position] == '\t')) {
      position++;
    }
    if (position >= fInputString.length || fInputString[position] == '"') {
      return null;
    }
    int start = position;
    int brackets = 0;
    while (position < fInputString.length) {
      char ch = fInputString[position];
      if (ch == '[') {
        brackets++;
      } else if (ch == ']') {
        if (brackets == 0) {
          break;
        }
        brackets--;
      } else if (!isFileNameCharacter(ch)) {
        break;
      }
      position++;
    }
    if (brackets != 0) {
      // an unclosed bracket: not a name
      return null;
    }
    if (position == start) {
      return null;
    }
    String name = new String(fInputString, start, position - start);
    fCurrentPosition = position;
    fCurrentChar = ' ';
    return name;
  }

  /**
   * The name after <code>&gt;&gt;</code> or <code>&gt;&gt;&gt;</code>, read like the name after
   * <code>&lt;&lt;</code> when the expression ends after it: <code>x &gt;&gt; f[1]</code> writes the
   * file <code>f[1]</code>, while in <code>x &gt;&gt; y + 1</code> the name is followed by more of
   * the expression, which is then the second argument of <code>Put</code>.
   *
   * @return the name, or <code>null</code> (and nothing is read) when the expression goes on
   */
  protected String scanPutFileName() {
    final int position = fCurrentPosition;
    final char ch = fCurrentChar;
    String name = scanFileName();
    if (name == null) {
      return null;
    }
    int next = fCurrentPosition;
    while (next < fInputString.length
        && (fInputString[next] == ' ' || fInputString[next] == '\t')) {
      next++;
    }
    if (next >= fInputString.length) {
      return name;
    }
    switch (fInputString[next]) {
      case ';':
      case ',':
      case ')':
      case ']':
      case '}':
      case '\n':
      case '\r':
        return name;
      default:
        fCurrentPosition = position;
        fCurrentChar = ch;
        return null;
    }
  }

  /**
   * Is this character part of a file name written without quotes?
   *
   * <p>
   * Allows letters and digits and the punctuation a path is made of; anything else ends the name,
   * so <code>&lt;&lt;a+b</code> is <code>Get["a"] + b</code> while <code>&lt;&lt;dir/file.wl</code>
   * is one name. A name with other characters in it is written in quotes.
   */
  private static boolean isFileNameCharacter(char ch) {
    if (Character.isLetterOrDigit(ch)) {
      return true;
    }
    switch (ch) {
      case '`':
      case '/':
      case '.':
      case '\\':
      case '!':
      case '-':
      case '_':
      case ':':
      case '$':
      case '*':
      case '~':
      case '?':
        return true;
      default:
        return false;
    }
  }

  /** Parse a multiline comment <code>(* ... *)</code> */
  private void getComment() {
    int startPosition = fCurrentPosition;
    int startRow = fRowCounter;
    int startColumn = fCurrentColumnStartPosition;
    int level = 0;
    fCurrentPosition++;
    try {
      while (true) {
        char charAtPosition = charAtPosition();
        if (charAtPosition == '*' && fInputString[fCurrentPosition + 1] == ')') {
          fCurrentPosition++;
          fCurrentPosition++;
          if (level == 0) {
            break;
          }
          level--;
          continue;
        } else if (charAtPosition == '(' && fInputString[fCurrentPosition + 1] == '*') {
          fCurrentPosition++;
          fCurrentPosition++;
          level++;
          continue;
        } else if (charAtPosition == '\n') {
          fCurrentPosition++;
          fRowCounter++;
          fCurrentColumnStartPosition = fCurrentPosition;
          continue;
        }
        fCurrentPosition++;
      }
    } catch (IndexOutOfBoundsException ioobe) {
      // the error is reported on the line where the comment starts
      fCurrentPosition = startPosition;
      fRowCounter = startRow;
      fCurrentColumnStartPosition = startColumn;
      throwSyntaxError(OPEN_COMMENT);
    }
  }

  /**
   * Get the error line which should be thrown in a <code>SyntaxError</code> exception.
   *
   * @return
   */
  private String getErrorLine() {
    if (fInputString.length < fCurrentPosition) {
      fCurrentPosition--;
    }
    // read until end-of-line after the current fError
    int eol = fCurrentPosition;
    while (fInputString.length > eol) {
      fCurrentChar = fInputString[eol++];
      if (fCurrentChar == '\n') {
        eol--;
        break;
      }
    }
    return new String(fInputString, fCurrentColumnStartPosition, eol - fCurrentColumnStartPosition);
  }

  /**
   * The identifier most recently read by {@link #scanIdentifier()}, and the context it was
   * qualified with (the empty string when it was unqualified).
   *
   * <p>
   * Returned through fields rather than as a <code>String[2]</code>, because an identifier is
   * scanned once per symbol occurrence and the array was pure garbage - the two strings are read
   * out and dropped immediately by every caller.
   */
  protected String fIdentifier;

  protected String fIdentifierContext;

  /**
   * Parse an identifier string (function, constant or variable name) and the corresponding context
   * if possible, into {@link #fIdentifier} and {@link #fIdentifierContext}.
   */
  protected void scanIdentifier() {
    int startPosition = fCurrentPosition - 1;

    getChar();
    if (fCurrentChar == '$') {
      getChar();
    }
    // `x is a context of its own - the leading backtick stands for $Context
    int contextIndex = fInputString[startPosition] == '`' ? startPosition : -1;
    while (Characters.isSymjaIdentifierPart(fCurrentChar)) {
      if (fCurrentChar == '`') {
        contextIndex = fCurrentPosition - 1;
      }
      getChar();
    }
    String context = "";
    if (contextIndex >= 0) {
      context = new String(fInputString, startPosition, contextIndex - startPosition + 1);
      startPosition = contextIndex + 1;
    }
    int endPosition = fCurrentPosition--;
    final int length = (--endPosition) - startPosition;
    if (length <= 0) {
      // a context with nothing after it, as in `Foo\`` - it used to become a symbol with an empty
      // name in that context, which then silently matched nothing
      throwSyntaxError("Symbol name expected after the context \"" + context + "\"");
    }
    fIdentifierContext = context;
    if (length == 1) {
      String name = optimizedCurrentTokenSource1(startPosition);
      if (name == null) {
        name = Characters.CharacterNamesMap.get(String.valueOf(fInputString[startPosition]));
        if (name != null) {
          fIdentifier = name;
          return;
        }
        fIdentifier = new String(fInputString, startPosition, 1);
        return;
      }
      fIdentifier = name;
      return;
    }
    if (length == 2 && fInputString[startPosition] == '$') {
      fIdentifier = optimizedCurrentTokenSource2(startPosition);
      return;
    }
    fIdentifier = new String(fInputString, startPosition, endPosition - startPosition);
  }

  /**
   * Parse a Java <code>int</code> value.
   *
   * @return
   * @throws SyntaxError if the number couldn't be parsed as Java <code>int</code> value.
   */
  protected int getJavaInt() throws SyntaxError {
    final String number = getIntegerString();
    int intValue = 0;
    try {
      intValue = Integer.parseInt(number, 10);
    } catch (final NumberFormatException e) {
      throwSyntaxError("Number format error (not an int type): " + number, number.length());
    }
    getNextToken();
    return intValue;
  }

  /**
   * Parse a Java <code>int</code> value.
   *
   * @return
   * @throws SyntaxError if the number couldn't be parsed as Java <code>int</code> value.
   */
  protected long getJavaLong() throws SyntaxError {
    final String number = getIntegerString();
    long longValue = 0;
    try {
      longValue = Long.parseLong(number, 10);
    } catch (final NumberFormatException e) {
      throwSyntaxError("Number format error (not an int type): " + number, number.length());
    }
    getNextToken();
    return longValue;
  }

  protected String getJavaDoubleString() throws SyntaxError {
    String number = getJavaDoubleStringWithoutToken();
    getNextToken();
    return number;
  }

  /**
   * Read the digits of a number without going on to read the token after it.
   *
   * <p>
   * {@link #getJavaDoubleString()} finishes with {@link #getNextToken()}, which is right for a
   * caller that wants to carry on parsing but wrong for one that must first look at the characters
   * that follow - a number's precision suffix may be followed by <code>*^</code> and the exponent
   * belongs to the same number. On return {@link #fCurrentPosition} is the index of the first
   * character after the digits.
   *
   * @return the digits read
   */
  protected String getJavaDoubleStringWithoutToken() throws SyntaxError {
    int startPosition = fCurrentPosition - 1;
    getChar();
    boolean decimalPoint = false;
    while (Character.isDigit(fCurrentChar) || fCurrentChar == '.') {
      if (fCurrentChar == '.') {
        if (decimalPoint) {
          break;
        }
        decimalPoint = true;
      }
      getChar();
    }
    int endPosition = fCurrentPosition--;

    String number = new String(fInputString, startPosition, (--endPosition) - startPosition);
    return number;
    // double doubleValue = 0;
    // try {
    // doubleValue = Double.parseDouble(number);
    // } catch (final NumberFormatException e) {
    // throwSyntaxError("Number format error (not a double type): " + number, number.length());
    //// }
    // getNextToken();
    // return doubleValue;
  }

  /**
   * Read the exponent <code>*^e</code> which may follow the precision or the accuracy of a number,
   * as in <code>1.5`20*^3</code> or <code>1.5``20*^-400</code>.
   *
   * @param numberStr the digits of the number
   * @return <code>numberStr</code> with the exponent <code>E...</code> appended, or
   *         <code>numberStr</code> if no exponent follows; nothing has been read then
   */
  protected String withExponent(String numberStr) {
    if (isValidPosition() && fInputString[fCurrentPosition] == '*'
        && fCurrentPosition + 1 < fInputString.length
        && fInputString[fCurrentPosition + 1] == '^') {
      int beforeExponent = fCurrentPosition;
      fCurrentPosition += 2;
      int exponentStart = fCurrentPosition;
      if (isValidPosition()
          && (fInputString[fCurrentPosition] == '+' || fInputString[fCurrentPosition] == '-')) {
        fCurrentPosition++;
      }
      int digits = 0;
      while (isValidPosition() && Character.isDigit(fInputString[fCurrentPosition])) {
        fCurrentPosition++;
        digits++;
      }
      if (digits > 0) {
        return numberStr + "E"
            + new String(fInputString, exponentStart, fCurrentPosition - exponentStart);
      }
      // a '*' that begins something else, e.g. 1.5`20*x - leave it to the parser
      fCurrentPosition = beforeExponent;
    }
    return numberStr;
  }

  /**
   * Whether the digits of a number without a decimal point, perhaps with a sign, are all zeros. A
   * zero written without a decimal point keeps no precision mark: <code>0`20</code> is the exact
   * integer <code>0</code>, where <code>0.`20</code> is a real zero.
   *
   * @param numberStr the digits of the number
   */
  protected static boolean isIntegerZero(String numberStr) {
    int start = numberStr.startsWith("-") ? 1 : 0;
    if (start == numberStr.length()) {
      return false;
    }
    for (int i = start; i < numberStr.length(); i++) {
      if (numberStr.charAt(i) != '0') {
        return false;
      }
    }
    return true;
  }

  /**
   * Parse a Java <code>string</code> from the digits <code>0,1,2,3,4,5,6,7,8,9</code>.
   *
   * @return
   */
  protected String getIntegerString() {
    int startPosition = fCurrentPosition - 1;
    getChar();
    while (Character.isDigit(fCurrentChar)) {
      getChar();
    }
    int endPosition = fCurrentPosition--;
    return new String(fInputString, startPosition, (--endPosition) - startPosition);
  }

  /** @return <code>true</code> if a '\' (backslash) + new-line are detected */
  private boolean getNextChar() {
    fCurrentChar = fInputString[fCurrentPosition++];
    if (fCurrentChar == '\\') {
      // search next non-whitespace character
      if (isValidPosition()) {
        char ch = fInputString[fCurrentPosition++];
        if (ch == '\n') { // linux line break
          fRowCounter++;
          fCurrentColumnStartPosition = fCurrentPosition;
          if (isValidPosition()) {
            fCurrentChar = fInputString[fCurrentPosition++];
            return true;
          }
        } else if (ch == '\r') { // windows line break
          if (isValidPosition()) {
            ch = fInputString[fCurrentPosition++];
            if (ch == '\n') {
              fRowCounter++;
              fCurrentColumnStartPosition = fCurrentPosition;
              if (isValidPosition()) {
                fCurrentChar = fInputString[fCurrentPosition++];
                return true;
              }
            }
          }
        }
      }
    }
    return false;
  }

  /**
   * Report a named character <code>\[Name]</code> whose name is unknown. The name is the text up
   * to the <code>]</code>, or up to the end of the line or of a string if there is none.
   *
   * @param nameStart the position after <code>\[</code>
   */
  private void throwUnknownLongname(int nameStart) throws SyntaxError {
    int end = nameStart;
    while (end < fInputString.length && fInputString[end] != ']' && fInputString[end] != '\n'
        && fInputString[end] != '"') {
      end++;
    }
    throwSyntaxError(
        "Unknown unicode longname " + new String(fInputString, nameStart, end - nameStart) + ".");
  }

  /**
   * The length of a box delimiter at <code>position</code>: <code>2</code> for a backslash followed
   * by <code>ascii</code>, <code>1</code> for the character WMA keeps for it in a string, and
   * <code>0</code> if there is none.
   */
  private int boxDelimiter(int position, char ascii, char stored) {
    if (position >= fInputString.length) {
      return 0;
    }
    if (fInputString[position] == stored) {
      return 1;
    }
    return fInputString[position] == '\\' && position + 1 < fInputString.length
        && fInputString[position + 1] == ascii ? 2 : 0;
  }

  /**
   * Read a box escape <code>\( ... \)</code> or <code>\!\( ... \)</code> which starts at
   * <code>start</code>, up to the <code>\)</code> which closes it. Escapes nest, and a
   * <code>\)</code> inside of a string doesn't close one.
   *
   * @return <code>false</code> if no box escape starts there; nothing is consumed then
   */
  private boolean scanBoxEscape(int start) throws SyntaxError {
    final char[] input = fInputString;
    int position = start;
    final int bang = boxDelimiter(position, '!', BOX_BANG);
    position += bang;
    final int open = boxDelimiter(position, '(', BOX_OPEN);
    if (open == 0) {
      return false;
    }
    final int contentStart = position + open;
    position = contentStart;
    int depth = 1;
    while (position < input.length) {
      final char ch = input[position];
      if (ch == '"') {
        position++;
        while (position < input.length && input[position] != '"') {
          position += input[position] == '\\' ? 2 : 1;
        }
        position++;
        continue;
      }
      int length = boxDelimiter(position, '(', BOX_OPEN);
      if (length > 0) {
        depth++;
        position += length;
        continue;
      }
      length = boxDelimiter(position, ')', BOX_CLOSE);
      if (length > 0) {
        if (--depth == 0) {
          fBoxText = new String(input, contentStart, position - contentStart);
          fBoxInterpret = bang > 0;
          position += length;
          for (int i = start; i < position; i++) {
            if (input[i] == '\n') {
              fRowCounter++;
              fCurrentColumnStartPosition = i + 1;
            }
          }
          fCurrentPosition = position;
          return true;
        }
        position += length;
        continue;
      }
      position += ch == '\\' ? 2 : 1;
    }
    fCurrentPosition = Math.min(contentStart, input.length);
    throwSyntaxError("box escape - '\\)' expected.");
    return false;
  }

  /**
   * Get the next token from the input string
   *
   * @throws SyntaxError
   */
  protected void getNextToken() throws SyntaxError {

    while (isValidPosition()) {
      final int tokenStart = fCurrentPosition;
      getNextChar();
      fToken = TT_EOF;
      if (fCurrentChar == '') {
        // \[IndentingNewLine] between tokens is a line break
        fCurrentChar = '\n';
      }

      if ((fCurrentChar != '\t') //
          && (fCurrentChar != '\r') //
          && (fCurrentChar != ' ')//
          && (fCurrentChar != '\u000B') // vertical tab
          && (fCurrentChar != '\f') //
          && (fCurrentChar != '\uF360') // \[InvisibleSpace]
          && (fCurrentChar < 128 || !Character.isSpaceChar(fCurrentChar)) // \[LineSeparator], ...
      ) {
        if ((fCurrentChar == '\\' || fCurrentChar == BOX_BANG || fCurrentChar == BOX_OPEN)
            && scanBoxEscape(tokenStart)) {
          fToken = TT_BOX_ESCAPE;
          return;
        }
        if (fCurrentChar == '\\' && tokenStart + 1 < fInputString.length
            && fInputString[tokenStart + 1] == '[') {
          // the known names were replaced by their characters before scanning
          throwUnknownLongname(tokenStart + 2);
        }
        if (fCurrentChar == '\n') {
          fRowCounter++;
          fCurrentColumnStartPosition = fCurrentPosition;
          if (fScriptMode && fRecursionDepth == 0) {
            fToken = TT_NEWLINE;
            return;
          }
          continue; // while loop
        }

        if (Characters.isSymjaIdentifierStart(fCurrentChar)) {
          // the Character.isUnicodeIdentifierStart method doesn't
          // work in Google Web Toolkit:
          // || (Character.isUnicodeIdentifierStart(fCurrentChar))) {
          fToken = TT_IDENTIFIER;
          return;
        }
        if (fCurrentChar == '`' && isValidPosition()
            && (Characters.isSymjaIdentifierStart(charAtPosition()) || charAtPosition() == '$')) {
          // A leading backtick names a context relative to $Context: `x inside a package is that
          // package's own x, and `Private`x is what every package writes after Begin["`Private`"].
          // The backtick is deliberately not an identifier *start* character: that would let the
          // scanner take the tick of a precision mark such as 1`30 for the start of a symbol.
          fToken = TT_IDENTIFIER;
          return;
        }
        if (fCurrentChar < 128 ? (fCurrentChar >= '0' && fCurrentChar <= '9')
            : Character.isDigit(fCurrentChar)) {
          fToken = TT_DIGIT;
          return;
        }
        if (fCurrentChar == '.') {
          if (isValidPosition()) {
            if (Character.isDigit(charAtPosition())) {
              fToken = TT_DIGIT;
              return;
            }
          }
        }
        if (fCurrentChar == '(') {
          if (checkedCharAtPosition() == '*') {
            getComment();
            continue;
          }
        }

        switch (fCurrentChar) {
          case '(':
            fToken = TT_PRECEDENCE_OPEN;
            skipWhitespace();
            break;
          case ')':
            fToken = TT_PRECEDENCE_CLOSE;

            break;
          case '{':
            fToken = TT_LIST_OPEN;
            skipWhitespace();
            break;
          case '}':
            fToken = TT_LIST_CLOSE;

            break;
          case '[':
            fToken = TT_ARGUMENTS_OPEN;
            skipWhitespace();
            if (checkedCharAtPosition() == '[') {
              fCurrentPosition++;
              fToken = TT_PARTOPEN;
              break;
            }
            break;
          case ']':
            fToken = TT_ARGUMENTS_CLOSE;
            break;
          case '\u301A': // LeftDoubleBracket
            fToken = TT_PARTOPEN;
            break;
          case '\u301B': // RightDoubleBracket
            fToken = TT_PARTCLOSE;
            break;
          case '.':
            if (isValidPosition()) {
              if (Character.isDigit(charAtPosition())) {
                fToken = TT_DIGIT;
                skipWhitespace();
                break;
              }
            }
            if (isOperatorCharacters()) {
              fOperList = getOperator();
              fToken = TT_OPERATOR;
              return;
            }

            break;
          case '<':
            if (checkedCharAtPosition() == '|') {
              fCurrentPosition++;
              fToken = TT_ASSOCIATION_OPEN;
              skipWhitespace();
            } else if (isOperatorCharacters()) {
              fOperList = getOperator();
              fToken = TT_OPERATOR;
              return;
            }

            break;
          case ':':
            if (isOperatorCharacters()) {
              fOperList = getOperator();
              fToken = TT_OPERATOR;
              return;
            }
            break;
          case ';':
            if (checkedCharAtPosition() == ';') {
              fCurrentPosition++;
              fToken = TT_SPAN;
            } else if (isOperatorCharacters()) {
              fOperList = getOperator();
              fToken = TT_OPERATOR;
              return;
            }
            break;
          case '|':
            if (checkedCharAtPosition() == '>') {
              fCurrentPosition++;
              fToken = TT_ASSOCIATION_CLOSE;
            } else if (isOperatorCharacters()) {
              fOperList = getOperator();
              fToken = TT_OPERATOR;
              return;
            }
            break;
          case ',':
          case '\uF765': // \[InvisibleComma]
            fToken = TT_COMMA;
            break;
          case '_':
            fToken = TT_BLANK;
            if (isValidPosition()) {
              if (charAtPosition() == '_') {
                fCurrentPosition++;
                if (checkedCharAtPosition() == '_') {
                  fCurrentPosition++;
                  fToken = TT_BLANK_BLANK_BLANK;
                  break;
                }
                fToken = TT_BLANK_BLANK;
              } else if (charAtPosition() == '.') {
                fCurrentPosition++;
                fToken = TT_BLANK_OPTIONAL;
              } else if (charAtPosition() == ':') {
                fCurrentPosition++;
                if (isOperatorCharacters(charAtPosition())) {
                  fCurrentPosition--;
                  // } else if (checkedCharAtPosition() == '>') {
                  // fCurrentPosition--;
                } else {
                  fToken = TT_BLANK_COLON;
                }
              }
              break;
            }

            break;
          case '"':
            fToken = TT_STRING;

            break;
          case '\'':
            fToken = TT_DERIVATIVE;
            break;
          case '%':
            fToken = TT_PERCENT;

            break;
          case '#':
            fToken = TT_SLOT;
            if (checkedCharAtPosition() == '#') {
              fCurrentPosition++;
              fToken = TT_SLOTSEQUENCE;
            }
            break;
          default:
            if (fCurrentChar >= '\u2308' && fCurrentChar <= '\u230B') {
              // ⌈x⌉ and ⌊x⌋ enclose one expression, like parentheses
              fToken = fCurrentChar == '\u2308' ? TT_CEILING_OPEN
                  : fCurrentChar == '\u2309' ? TT_CEILING_CLOSE
                      : fCurrentChar == '\u230A' ? TT_FLOOR_OPEN : TT_FLOOR_CLOSE;
              return;
            }
            if (fCurrentChar == '\u2329' || fCurrentChar == '\u3008') {
              fToken = TT_ANGLE_OPEN;
              return;
            }
            if (fCurrentChar == '\u232A' || fCurrentChar == '\u3009') {
              fToken = TT_ANGLE_CLOSE;
              return;
            }
            if (fCurrentChar >= '\uF603' && fCurrentChar <= '\uF606') {
              // \[LeftBracketingBar], \[RightBracketingBar] and the double bars
              fToken = TT_BRACKETING_BAR_OPEN + (fCurrentChar - '\uF603');
              return;
            }
            if (isOperatorCharacters()) {
              fOperList = getOperator();
              fToken = TT_OPERATOR;
              return;
            }
            if (Characters.CharacterNamesMap.containsKey(String.valueOf(fCurrentChar))) {
              fToken = TT_IDENTIFIER;
              return;
            }
            if (isValidPosition()) {
              int codePoint = Character.codePointAt(fInputString, fCurrentPosition - 1);
              String str = Characters.unicodePoint(codePoint);
              if (str != null) {
                throwSyntaxError("unexpected (named unicode) character: '\\[" + str + "]'");
                // fCurrentPosition++;
                // fToken = TT_IDENTIFIER;
                // return;
              }
            }
            String str = Characters.unicodeName(fCurrentChar);
            if (str != null) {
              throwSyntaxError("unexpected (named unicode) character: '\\[" + str + "]'");
            }
            throwSyntaxError("unexpected character: '" + fCurrentChar + "'");
        }

        if (fToken == TT_EOF) {
          throwSyntaxError("token not found");
        }

        return;
      }
    }

    fCurrentPosition = fInputString.length + 1;
    fCurrentChar = ' ';
    fToken = TT_EOF;
  }

  /**
   * The literal most recently read by {@link #scanNumber()}: its digits, its base, and the integer
   * exponent that followed a <code>*^</code> (<code>"1"</code> when there was none).
   *
   * <p>
   * Returned through fields rather than as an <code>Object[3]</code>, which boxed the base and
   * allocated an array per numeric literal.
   */
  protected String fNumberString;

  protected int fNumberFormat;

  protected String fNumberExponent;

  /**
   * Read a numeric literal into {@link #fNumberString}, {@link #fNumberFormat} and
   * {@link #fNumberExponent}. The number format value can be
   *
   * <ul>
   * <li>-1 for floating point numbers
   * <li>2 for a binary coded integer number
   * <li>8 for an octal coded integer number
   * <li>10 for a decimal coded integer number
   * <li>16 for a hexadecimal coded integer number
   * </ul>
   *
   */
  protected void scanNumber() {
    // null: no exponent n*^e follows the digits
    fNumberExponent = null;
    int numFormat = 10;
    int startPosition = fCurrentPosition - 1;
    final char firstCh = fCurrentChar;
    boolean isFloatPointNumber = firstCh == '.' ? true : false;
    getChar();
    if (fExplicitTimes) {
      if (firstCh == '0') {
        switch (fCurrentChar) {
          case 'b': // binary format
            numFormat = 2;
            startPosition = fCurrentPosition;
            getChar();
            break;
          case 'B': // binary format
            numFormat = 2;
            startPosition = fCurrentPosition;
            getChar();
            break;
          case 'o': // octal format
            numFormat = 8;
            startPosition = fCurrentPosition;
            getChar();
            break;
          case 'O': // octal format
            numFormat = 8;
            startPosition = fCurrentPosition;
            getChar();
            break;
          case 'x': // hexadecimal format
            numFormat = 16;
            startPosition = fCurrentPosition;
            getChar();
            break;
          case 'X': // hexadecimal format
            numFormat = 16;
            startPosition = fCurrentPosition;
            getChar();
            break;
          default:
        }
      }
    }

    boolean backslash = false;
    if (numFormat == 10) {
      while (Character.isDigit(fCurrentChar) || (fCurrentChar == '.')) {
        if (fCurrentChar == '.') {
          if (isFloatPointNumber) {
            break;
          }
          if (fCurrentPosition < fInputString.length && fInputString[fCurrentPosition] == '.') {
            // 0.. and 0... are Repeated[0] and RepeatedNull[0], not the real number 0. followed
            // by a dot
            break;
          }
          isFloatPointNumber = true;
        }

        if (isValidPosition()) {
          if (getNextChar()) {
            backslash = true;
            if (Character.isDigit(fCurrentChar) || (fCurrentChar == '.')) {
              continue;
            }
            throwSyntaxError("error in number - unknown character after back-slash.");
          }
          continue;
        }
        fCurrentPosition = fInputString.length + 1;
        fCurrentChar = ' ';
        fToken = TT_EOF;
      }
      if (isFloatPointNumber) {
        numFormat = -1;
      }
      if (numFormat == 10 && fCurrentChar == '^' && isValidPosition()) {
        char nextChar = fInputString[fCurrentPosition];
        if (nextChar == '^') {
          try {
            String numberStr =
                new String(fInputString, startPosition, fCurrentPosition - startPosition - 1);
            if (backslash) {
              numberStr = sanitizeBackslash(numberStr);
            }
            numFormat = Integer.parseInt(numberStr);
            if (numFormat <= 0 || numFormat > 36) {
              throwSyntaxError("Base " + numFormat
                  + "^^... is invalid. Only bases between 1 and 36 are allowed");
            }
            fCurrentPosition++;
            startPosition = fCurrentPosition;
            boolean evaled = false;
            boolean point = false;
            getChar();
            while (Character.isDigit(fCurrentChar) || (fCurrentChar >= 'a' && fCurrentChar <= 'z')
                || (fCurrentChar >= 'A' && fCurrentChar <= 'Z')
                || (fCurrentChar == '.' && !point && isBaseDigitFollowing(numFormat))) {
              // 16^^1.8 has a fractional part: one point between the digits
              point |= fCurrentChar == '.';
              evaled = true;
              getChar();
            }
            if (evaled && numFormat > 0 && numFormat <= 36) {
              // the digits end before the current character
              final int numberEnd = fCurrentPosition - 1;
              fNumberString = new String(fInputString, startPosition, numberEnd - startPosition);
              fNumberFormat = numFormat;
              // b^^digits*^e is the number times b^e, with a decimal exponent e
              fNumberExponent = scanBaseExponent();
              fCurrentPosition--;
              return;
            }
          } catch (RuntimeException rex) {
            //
          }
          throwSyntaxError(
              "Base " + numFormat + "^^... is invalid. Only bases between 1 and 36 are allowed");
        }
      }
      if (fCurrentChar == 'E' || fCurrentChar == 'e') {
        if (fExplicitTimes) {
          numFormat = -1;
          getChar();
          if ((fCurrentChar == '+') || (fCurrentChar == '-')) {
            getChar();
          }
          while (Character.isDigit(fCurrentChar)) {
            getChar();
          }
        }
      } else {
        if (numFormat < 0 || numFormat == 10) {
          if (fCurrentChar == '*') {
            // numFormat = -1;
            int lastPosition = fCurrentPosition;
            getChar();
            if (fCurrentChar == '^') {
              getChar();
              if ((fCurrentChar == '+') || (fCurrentChar == '-')) {
                getChar();
              }
              if (Character.isDigit(fCurrentChar)) {
                do {
                  getChar();
                } while (Character.isDigit(fCurrentChar));
              } else {
                fCurrentPosition = lastPosition;
              }
            } else {
              fCurrentPosition = lastPosition;
            }
          }
        }
      }
    } else if (numFormat == 16) {
      while (Character.isDigit(fCurrentChar) || ((fCurrentChar >= 'a') && (fCurrentChar <= 'f'))
          || ((fCurrentChar >= 'A') && (fCurrentChar <= 'F'))) {
        getChar();
      }
    } else if (numFormat == 2) {
      while (fCurrentChar == '0' || fCurrentChar == '1') {
        getChar();
      }
    } else if (numFormat == 8) {
      while ((fCurrentChar >= '0') && (fCurrentChar <= '7')) {
        getChar();
      }
    }

    int endPosition = fCurrentPosition--;
    String numberStr = new String(fInputString, startPosition, (--endPosition) - startPosition);
    if (backslash) {
      numberStr = sanitizeBackslash(numberStr);
    }
    if (numFormat == 10) {
      int indx = numberStr.indexOf("*^");
      if (indx > 0) {
        fNumberString = numberStr.substring(0, indx);
        fNumberFormat = numFormat;
        fNumberExponent = numberStr.substring(indx + 2);
        return;
      }
    }
    fNumberString = numberStr;
    fNumberFormat = numFormat;
  }

  /**
   * The value of base <code>b</code> digits with a fraction point, like <code>1.8</code> of
   * <code>16^^1.8</code>, as the integer of all digits over <code>b^k</code> for <code>k</code>
   * digits behind the point.
   *
   * @param digits the digits with one point, optionally behind a minus sign
   * @param base the base between 2 and 36
   * @return <code>{numerator, denominator}</code>
   */
  public static java.math.BigInteger[] baseFraction(String digits, int base) {
    int point = digits.indexOf('.');
    String all = digits.substring(0, point) + digits.substring(point + 1);
    if (all.isEmpty() || all.equals("-")) {
      all += "0";
    }
    java.math.BigInteger numerator = new java.math.BigInteger(all, base);
    java.math.BigInteger denominator =
        java.math.BigInteger.valueOf(base).pow(digits.length() - point - 1);
    return new java.math.BigInteger[] {numerator, denominator};
  }

  /** The largest exponent of <code>b^^digits*^e</code>. */
  private static final int MAX_BASE_EXPONENT = 100000;

  /**
   * The value <code>{numerator, denominator}</code> of <code>b^^digits*^e</code>: the value of the
   * digits times <code>b^e</code>.
   *
   * @param fraction the value of the digits, see {@link #baseFraction(String, int)}
   * @param base the base between 2 and 36
   * @param exponent the decimal exponent <code>e</code>, or <code>null</code>
   * @throws NumberFormatException for an exponent beyond {@link #MAX_BASE_EXPONENT}
   */
  public static java.math.BigInteger[] timesBasePower(java.math.BigInteger[] fraction, int base,
      String exponent) {
    if (exponent == null) {
      return fraction;
    }
    int e = Integer.parseInt(exponent);
    if (Math.abs(e) > MAX_BASE_EXPONENT) {
      throw new NumberFormatException("exponent " + exponent + " too large");
    }
    java.math.BigInteger power = java.math.BigInteger.valueOf(base).pow(Math.abs(e));
    return e >= 0 ? new java.math.BigInteger[] {fraction[0].multiply(power), fraction[1]}
        : new java.math.BigInteger[] {fraction[0], fraction[1].multiply(power)};
  }

  /**
   * The precision of a number of base <code>b</code> digits: the decimal digits of the integer of
   * all its digits, <code>Log10(n)</code>, so that the leading digit counts with its value.
   *
   * @param numerator the integer of all digits, see {@link #baseFraction(String, int)}
   */
  public static double baseDigitsPrecision(java.math.BigInteger numerator) {
    java.math.BigInteger n = numerator.abs();
    if (n.signum() == 0) {
      return 0.0;
    }
    int shift = Math.max(0, n.bitLength() - 60);
    // log10(n) = log10(n / 2^shift) + shift*log10(2), exact enough for any size
    return Math.log10(n.shiftRight(shift).doubleValue()) + shift * Math.log10(2.0);
  }

  /**
   * Whether the character after the current one is a digit of the base, so that a point before
   * it is a fraction point: in <code>16^^ff.x</code> it is the operator <code>Dot</code>.
   */
  private boolean isBaseDigitFollowing(int base) {
    if (!isValidPosition()) {
      return false;
    }
    return Character.digit(fInputString[fCurrentPosition], base) >= 0;
  }

  /**
   * The decimal exponent <code>e</code> of <code>b^^digits*^e</code> if the current character
   * starts one, read up to the character after it; otherwise <code>null</code>, and the position
   * is unchanged.
   */
  private String scanBaseExponent() {
    if (fCurrentChar != '*' || !isValidPosition() || fInputString[fCurrentPosition] != '^') {
      return null;
    }
    final int starPosition = fCurrentPosition;
    getChar(); // ^
    getChar();
    final int exponentStart = fCurrentPosition - 1;
    if (fCurrentChar == '+' || fCurrentChar == '-') {
      getChar();
    }
    if (!Character.isDigit(fCurrentChar)) {
      // no exponent: the '*' is the Times operator
      fCurrentPosition = starPosition;
      fCurrentChar = '*';
      return null;
    }
    while (Character.isDigit(fCurrentChar)) {
      getChar();
    }
    int exponentEnd = Math.min(fCurrentPosition - 1, fInputString.length);
    return new String(fInputString, exponentStart, exponentEnd - exponentStart);
  }

  private String sanitizeBackslash(String numberStr) {
    StringBuilder buf = new StringBuilder(numberStr.length() - 2);
    for (int i = 0; i < numberStr.length(); i++) {
      char ch = numberStr.charAt(i);
      if (ch == '\\' || ch == '\r' || ch == '\n') {
        continue;
      }
      buf.append(ch);
    }
    numberStr = buf.toString();
    return numberStr;
  }

  /**
   * Get a list of operators for the operator string determined with TT_OPERATOR token detection.
   *
   * @return
   */
  protected abstract List<Operator> getOperator();

  /**
   * Create a StringBuilder from the current parsed <code>&quot;...&quot;</code> string expression.
   *
   * @return
   * @throws SyntaxError
   */
  protected StringBuilder getStringBuilder() throws SyntaxError {
    final StringBuilder ident = new StringBuilder();
    // the nesting depth of the box escapes \( ... \) in the string
    int boxDepth = 0;

    if (isValidPosition()) {
      fCurrentChar = fInputString[fCurrentPosition++];
    } else {
      throwSyntaxError(OPEN_STRING);
    }
    if (fToken == TT_EOF) {
      throwSyntaxError("string -" + ident.toString() + "- contains no character.");
    }
    if (fCurrentChar == '\n') {
      // A string may begin with a newline. Multi-line text sources
      // are written that way - a usage message, or the HTML a template builds - and the newline is
      // part of the string, so it is counted here and appended by the loop below like any other
      // character.
      fRowCounter++;
      fCurrentColumnStartPosition = fCurrentPosition;
    }

    while (fCurrentChar != '"' && isValidPosition()) {

      if ((fCurrentChar == '\\')) {
        if (isValidPosition()) {
          fCurrentChar = fInputString[fCurrentPosition++];

          switch (fCurrentChar) {
            case '\\':
              ident.append(fCurrentChar);
              break;
            case 'n':
              ident.append('\n');
              break;
            case 'r':
              ident.append('\r');
              break;
            case 't':
              ident.append('\t');
              break;
            case 'b':
              ident.append('\b');
              break;
            case 'f':
              ident.append('\f');
              break;
            case '^':
            case '_':
            case '&':
            case '%':
            case '@':
            case '/':
            case '+':
              if (boxDepth > 0) {
                // an operator of the linear box syntax \(x\^2\) stays in the string as it is
                // written, for the box reader
                ident.append('\\');
                ident.append(fCurrentChar);
              }
              break;
            case ' ':
              if (boxDepth > 0) {
                // in a box escape \(my\ height\) the escaped space is a space of the text, which
                // the box reader keeps apart from the spaces between the tokens
                ident.append('\\');
              }
              // "a\ b" is "a b", as in WMA: the backslash only marks the space
              ident.append(' ');
              break;
            case '\"':
              ident.append('\"');
              break;
            case '!':
              // the box escapes stay in the string, as the characters WMA keeps for them
              ident.append(BOX_BANG);
              break;
            case '(':
              ident.append(BOX_OPEN);
              boxDepth++;
              break;
            case ')':
              ident.append(BOX_CLOSE);
              boxDepth--;
              break;
            case '*':
              ident.append(BOX_SEPARATOR);
              break;
            case '`':
              ident.append(BOX_FORM);
              break;
            case '[':
              // the known names were replaced by their characters before scanning
              throwUnknownLongname(fCurrentPosition);
              break;
            case '\n':
              fRowCounter++;
              fCurrentColumnStartPosition = fCurrentPosition;
              // a backslash at the end of the line means the scanner should continue on the next
              // line; the line break is not part of the string
              break;
            case '\r':
              if (isValidPosition() && fInputString[fCurrentPosition] == '\n') {
                // a backslash at the end of the line means the scanner should continue on the next
                // line
                fCurrentPosition++;
                fRowCounter++;
                fCurrentColumnStartPosition = fCurrentPosition;
                break;
              }
              throwSyntaxError("string - unknown character after back-slash.");
            default:
              // throwSyntaxError("string - unknown character after back-slash.");
          }
        } else {
          throwSyntaxError("string - unknown character after back-slash.");
        }

        if (isValidPosition()) {
          fCurrentChar = fInputString[fCurrentPosition++];
        } else {
          throwSyntaxError(OPEN_STRING);
        }
      } else {
        if (fToken == TT_EOF) {
          throwSyntaxError("string -" + ident.toString() + "- not closed.");
        }

        ident.append(fCurrentChar);
        if (fCurrentChar == '\n') {
          fRowCounter++;
          fCurrentColumnStartPosition = fCurrentPosition;
        }
        if (isValidPosition()) {
          fCurrentChar = fInputString[fCurrentPosition++];
        } else {
          throwSyntaxError(OPEN_STRING);
        }
      }
    }
    if (fCurrentChar != '"') {
      // the input ended on the last character of the string, before its closing quote
      throwSyntaxError(OPEN_STRING);
    }

    return ident;
  }

  protected void initialize(final String s) throws SyntaxError {
    initializeNullScanner();
    fInputString = Characters.substituteCharacters(s).toCharArray();
    getNextToken();
  }

  private void initializeNullScanner() {
    fInputString = null;
    fToken = TT_EOF;
    fCurrentPosition = 0;
    fRowCounter = 0;
    fCurrentColumnStartPosition = 0;
    fRecursionDepth = 0;
  }

  protected abstract boolean isOperatorCharacters();

  protected abstract boolean isOperatorCharacters(char ch);

  /**
   * Test if <code>ident</code> is a symbol name such as <code>x</code>, <code>$x1</code> or
   * <code>Global`x</code>: every part, separated by <code>`</code>, starts with a letter or
   * <code>$</code>, so neither <code>a``b</code> nor a context name such as <code>Global`</code>
   * is one.
   */
  public static boolean isIdentifier(String ident) {
    boolean partStart = true;
    for (int i = 0; i < ident.length(); i++) {
      final char ch = ident.charAt(i);
      if (ch == '`') {
        if (partStart) {
          return false;
        }
        partStart = true;
      } else if (partStart) {
        if (!(Character.isJavaIdentifierStart(ch) && (ch != '_')) && (ch != '$')) {
          return false;
        }
        partStart = false;
      } else if (!(Character.isJavaIdentifierPart(ch) && (ch != '_')) && (ch != '$')) {
        return false;
      }
    }
    // false for "" and a name which ends with `
    return !partStart;
  }

  /**
   * The six comparison operators which chain into an <code>Inequality(...)</code> rather than
   * nesting. Public so that an operator can precompute the answer for its own token instead of the
   * parser re-deriving it from the token string inside the chaining loop.
   */
  public static final boolean isComparatorOperator(String operatorString) {
    return operatorString.equals("==") || operatorString.equals("!=") || operatorString.equals(">")
        || operatorString.equals(">=") || operatorString.equals("<") || operatorString.equals("<=");
  }

  /**
   * Test if the current position in the parsed input string is less than the input strings length.
   *
   * @return <code>true</code> if the current position in the parsed input string is less than the
   *         input strings length.
   */
  protected boolean isValidPosition() {
    return fInputString.length > fCurrentPosition;
  }

  /**
   * Determines if the current character is white space according to <code>Character#isWhitespace()
   * </code> method.
   *
   * @return
   */
  protected boolean isWhitespace() {
    if (isValidPosition()) {
      return Character.isWhitespace(charAtPosition());
    }
    return false;
  }

  protected void skipWhitespace() {
    if (isValidPosition()) {
      char ch = charAtPosition();
      if (!Character.isWhitespace(ch)) {
        return;
      }
      fCurrentPosition++;
      if (ch == '\n') {
        fRowCounter++;
        fCurrentColumnStartPosition = fCurrentPosition;
      }
    }
  }

  /**
   * Return constant strings for variables of length 1.
   *
   * @param startPosition
   * @return <code>null</code> if no predefined constant string can be found
   */
  private final String optimizedCurrentTokenSource1(final int startPosition) {
    // return always the same String build only once
    switch (fInputString[startPosition]) {
      case 'a':
        return string_a;
      case 'b':
        return string_b;
      case 'c':
        return string_c;
      case 'd':
        return string_d;
      case 'e':
        return string_e;
      case 'f':
        return string_f;
      case 'g':
        return string_g;
      case 'h':
        return string_h;
      case 'i':
        return string_i;
      case 'j':
        return string_j;
      case 'k':
        return string_k;
      case 'l':
        return string_l;
      case 'm':
        return string_m;
      case 'n':
        return string_n;
      case 'o':
        return string_o;
      case 'p':
        return string_p;
      case 'q':
        return string_q;
      case 'r':
        return string_r;
      case 's':
        return string_s;
      case 't':
        return string_t;
      case 'u':
        return string_u;
      case 'v':
        return string_v;
      case 'w':
        return string_w;
      case 'x':
        return string_x;
      case 'y':
        return string_y;
      case 'z':
        return string_z;

      case 'A':
        return string_A;
      case 'B':
        return string_B;
      case 'C':
        return string_C;
      case 'D':
        return string_D;
      case 'E':
        return string_E;
      case 'F':
        return string_F;
      case 'G':
        return string_G;
      case 'H':
        return string_H;
      case 'I':
        return string_I;
      case 'J':
        return string_J;
      case 'K':
        return string_K;
      case 'L':
        return string_L;
      case 'M':
        return string_M;
      case 'N':
        return string_N;
      case 'O':
        return string_O;
      case 'P':
        return string_P;
      case 'Q':
        return string_Q;
      case 'R':
        return string_R;
      case 'S':
        return string_S;
      case 'T':
        return string_T;
      case 'U':
        return string_U;
      case 'V':
        return string_V;
      case 'W':
        return string_W;
      case 'X':
        return string_X;
      case 'Y':
        return string_Y;
      case 'Z':
        return string_Z;
      default:
        return null;
    }
  }

  /**
   * Return constant strings for variables of length 2 starting with a '$' character.
   *
   * @param startPosition
   * @return
   */
  private final String optimizedCurrentTokenSource2(final int startPosition) {
    // return always the same String build only once
    switch (fInputString[startPosition + 1]) {
      case 'a':
        return var_a;
      case 'b':
        return var_b;
      case 'c':
        return var_c;
      case 'd':
        return var_d;
      case 'e':
        return var_e;
      case 'f':
        return var_f;
      case 'g':
        return var_g;
      case 'h':
        return var_h;
      case 'i':
        return var_i;
      case 'j':
        return var_j;
      case 'k':
        return var_k;
      case 'l':
        return var_l;
      case 'm':
        return var_m;
      case 'n':
        return var_n;
      case 'o':
        return var_o;
      case 'p':
        return var_p;
      case 'q':
        return var_q;
      case 'r':
        return var_r;
      case 's':
        return var_s;
      case 't':
        return var_t;
      case 'u':
        return var_u;
      case 'v':
        return var_v;
      case 'w':
        return var_w;
      case 'x':
        return var_x;
      case 'y':
        return var_y;
      case 'z':
        return var_z;
      default:
        return new String(fInputString, startPosition, 2);
    }
  }

  public void throwSyntaxError(final String error) throws SyntaxError {
    throw new SyntaxError(fCurrentPosition - 1, fRowCounter,
        fCurrentPosition - fCurrentColumnStartPosition, getErrorLine(), error, 1);
  }

  protected void throwSyntaxError(final String error, final int errorLength) throws SyntaxError {
    throw new SyntaxError(fCurrentPosition - errorLength, fRowCounter,
        fCurrentPosition - fCurrentColumnStartPosition, getErrorLine(), error, errorLength);
  }

  /** Shows the current line for debugging purposes. */
  @Override
  public String toString() {
    if (fInputString == null || fCurrentPosition < 0) {
      return "<undefined scanner>";
    }
    // read until end-of-line
    try {
      int eol = fCurrentPosition;
      while (fInputString.length > eol) {
        char ch = fInputString[eol++];
        if (ch == '\n') {
          eol--;
          break;
        }
      }
      String line =
          new String(fInputString, fCurrentColumnStartPosition, eol - fCurrentColumnStartPosition);
      final StringBuilder buf = new StringBuilder(line.length() + 256);
      buf.append(line);
      buf.append("\n");
      int indx = fCurrentPosition - fCurrentColumnStartPosition;
      for (int i = 0; i < indx; i++) {
        buf.append(' ');
      }
      buf.append("^(");
      buf.append(tokenToString(fToken));
      buf.append("-");
      buf.append(fToken);
      buf.append(")\n");
      return buf.toString();
    } catch (IndexOutOfBoundsException ioob) {
      // thrown by new String(...)
    }
    return "<end-of-line>";
  }

  /** Get the current token string for debugging purposes. */
  private static String tokenToString(int token) {
    switch (token) {
      case TT_EOF:
        return "TT_EOF";
      case TT_ASSOCIATION_OPEN:
        return "TT_ASSOCIATION_OPEN";
      case TT_ASSOCIATION_CLOSE:
        return "TT_ASSOCIATION_CLOSE";
      case TT_ARGUMENTS_OPEN:
        return "TT_ARGUMENTS_OPEN";
      case TT_ARGUMENTS_CLOSE:
        return "TT_ARGUMENTS_CLOSE";
      case TT_PRECEDENCE_OPEN:
        return "TT_PRECEDENCE_OPEN";
      case TT_PRECEDENCE_CLOSE:
        return "TT_PRECEDENCE_CLOSE";
      case TT_LIST_OPEN:
        return "TT_LIST_OPEN";
      case TT_LIST_CLOSE:
        return "TT_LIST_CLOSE";
      case TT_PARTOPEN:
        return "TT_PARTOPEN";
      case TT_PARTCLOSE:
        return "TT_PARTCLOSE";
      case TT_SPAN:
        return "TT_SPAN";
      case TT_OPERATOR:
        return "TT_OPERATOR";
      case TT_COMMA:
        return "TT_COMMA";
      case TT_PERCENT:
        return "TT_PERCENT";
      case TT_STRING:
        return "TT_STRING";
      case TT_IDENTIFIER:
        return "TT_IDENTIFIER";
      case TT_DIGIT:
        return "TT_DIGIT";
      case TT_SLOT:
        return "TT_SLOT";
      case TT_SLOTSEQUENCE:
        return "TT_SLOTSEQUENCE";
      case TT_BLANK:
        return "TT_BLANK";
      case TT_BLANK_BLANK:
        return "TT_BLANK_BLANK";
      case TT_BLANK_BLANK_BLANK:
        return "TT_BLANK_BLANK_BLANK";
      case TT_BLANK_OPTIONAL:
        return "TT_BLANK_OPTIONAL";
      case TT_BLANK_COLON:
        return "TT_BLANK_COLON";
      case TT_DERIVATIVE:
        return "TT_DERIVATIVE";
      case TT_NEWLINE:
        return "TT_NEWLINE";
      default:
        return "token undefined";
    }
  }
}
