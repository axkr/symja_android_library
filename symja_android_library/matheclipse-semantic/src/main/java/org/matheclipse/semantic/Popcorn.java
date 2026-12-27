package org.matheclipse.semantic;

import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import org.matheclipse.semantic.OpenMathObject.Application;
import org.matheclipse.semantic.OpenMathObject.Binding;
import org.matheclipse.semantic.OpenMathObject.Int;
import org.matheclipse.semantic.OpenMathObject.Real;
import org.matheclipse.semantic.OpenMathObject.Str;
import org.matheclipse.semantic.OpenMathObject.Symbol;
import org.matheclipse.semantic.OpenMathObject.Variable;

/**
 * The linear text form of OpenMath objects known as Popcorn, for example
 * <code>arith1.power(transc1.sin($x), 2)</code> or
 * <code>fns1.lambda[$x -> arith1.plus($x, 1)]</code>.
 *
 * <p>
 * The formulas of the ontology are written in it. A symbol of the dictionary <code>symja</code> is
 * <code>symja.Name</code>, and a symbol of any other place is its address in angle brackets.
 */
final class Popcorn {

  private final String text;

  private int pos = 0;

  private int depth = 0;

  private Popcorn(String text) {
    this.text = text;
  }

  static OpenMathObject read(String text) throws IOException {
    Popcorn parser = new Popcorn(text);
    OpenMathObject object = parser.object();
    parser.skipBlanks();
    if (parser.pos < text.length()) {
      throw parser.error("end of the text");
    }
    return object;
  }

  private OpenMathObject object() throws IOException {
    checkDepth(++depth);
    OpenMathObject object = atom();
    // in f(x)(y)(z) every further part puts the object before it one level deeper
    int level = depth;
    while (true) {
      if (accept('(')) {
        checkDepth(++level);
        object = new Application(object, List.copyOf(arguments()));
      } else if (accept('[')) {
        checkDepth(++level);
        List<String> variables = new ArrayList<>();
        do {
          expect('$');
          variables.add(name());
        } while (accept(','));
        expect('-');
        expect('>');
        OpenMathObject body = object();
        expect(']');
        object = new Binding(object, variables, body);
      } else {
        depth--;
        return object;
      }
    }
  }

  private static void checkDepth(int depth) throws IOException {
    if (depth > OpenMathXml.maxDepth()) {
      throw new IOException("the object is nested too deeply");
    }
  }

  private List<OpenMathObject> arguments() throws IOException {
    List<OpenMathObject> arguments = new ArrayList<>();
    if (accept(')')) {
      return arguments;
    }
    do {
      arguments.add(object());
    } while (accept(','));
    expect(')');
    return arguments;
  }

  private OpenMathObject atom() throws IOException {
    skipBlanks();
    char c = pos < text.length() ? text.charAt(pos) : ' ';
    if (c == '$') {
      pos++;
      return new Variable(name());
    }
    if (c == '"') {
      return new Str(string());
    }
    if (c == '<') {
      int end = text.indexOf('>', pos);
      Symbol symbol = end < 0 ? null : Symbol.ofAddress(text.substring(pos + 1, end));
      if (symbol == null) {
        throw error("the address of a symbol");
      }
      pos = end + 1;
      return symbol;
    }
    if (c == '-' || (c >= '0' && c <= '9')) {
      return number();
    }
    String cd = name();
    expect('.');
    return Symbol.of(cd, name());
  }

  private OpenMathObject number() throws IOException {
    int start = pos;
    if (text.charAt(pos) == '-') {
      pos++;
    }
    boolean isReal = false;
    for (; pos < text.length(); pos++) {
      char c = text.charAt(pos);
      if (c == '.' || c == 'e' || c == 'E') {
        isReal = true;
      } else if (!(c >= '0' && c <= '9')
          && !(c == '-' && Character.toLowerCase(text.charAt(pos - 1)) == 'e')) {
        break;
      }
    }
    String number = text.substring(start, pos);
    try {
      return isReal ? new Real(Double.parseDouble(number)) : new Int(new BigInteger(number));
    } catch (NumberFormatException ex) {
      pos = start;
      throw error("a number");
    }
  }

  private String string() throws IOException {
    StringBuilder string = new StringBuilder();
    for (pos++; pos < text.length(); pos++) {
      char c = text.charAt(pos);
      if (c == '"') {
        pos++;
        return string.toString();
      }
      if (c == '\\' && pos + 1 < text.length()) {
        c = text.charAt(++pos);
      }
      string.append(c);
    }
    throw error("\"");
  }

  private String name() throws IOException {
    int start = pos;
    while (pos < text.length() && isNamePart(text.charAt(pos), pos == start)) {
      pos++;
    }
    if (pos == start) {
      throw error("a name");
    }
    return text.substring(start, pos);
  }

  /** A hyphen isn't a part of a name before <code>&gt;</code>, as in <code>$x-&gt;1</code>. */
  private boolean isNamePart(char c, boolean first) {
    return Character.isLetter(c) || c == '_'
        || !first && (Character.isDigit(c) || c == '-' && !text.startsWith("->", pos));
  }

  private void skipBlanks() {
    while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
      pos++;
    }
  }

  private boolean accept(char c) {
    skipBlanks();
    if (pos < text.length() && text.charAt(pos) == c) {
      pos++;
      return true;
    }
    return false;
  }

  private void expect(char c) throws IOException {
    if (!accept(c)) {
      throw error(String.valueOf(c));
    }
  }

  private IOException error(String expected) {
    return new IOException("expected " + expected + " at position " + (pos + 1));
  }

  // --------------------------------------------------------------------------------- writing

  static String write(OpenMathObject object) {
    StringBuilder out = new StringBuilder();
    write(object, out);
    return out.toString();
  }

  private static void write(OpenMathObject object, StringBuilder out) {
    switch (object) {
      case Int i -> out.append(i.value());
      case Real r -> {
        if (!Double.isFinite(r.value())) {
          throw new SemanticException("omform", String.valueOf(r.value()));
        }
        out.append(r.value());
      }
      case Str s -> out.append('"').append(s.value().replace("\\", "\\\\").replace("\"", "\\\""))
          .append('"');
      case Variable v -> out.append('$').append(name(v.name()));
      case Symbol s -> {
        if (s.equals(Symbol.of(s.cd(), s.name()))) {
          out.append(name(s.cd())).append('.').append(name(s.name()));
        } else {
          out.append('<').append(s.address()).append('>');
        }
      }
      case Application a -> {
        write(a.head(), out);
        out.append('(');
        for (int i = 0; i < a.args().size(); i++) {
          out.append(i > 0 ? ", " : "");
          write(a.args().get(i), out);
        }
        out.append(')');
      }
      case Binding b -> {
        write(b.binder(), out);
        out.append('[');
        for (int i = 0; i < b.variables().size(); i++) {
          out.append(i > 0 ? ", $" : "$").append(name(b.variables().get(i)));
        }
        out.append(" -> ");
        write(b.body(), out);
        out.append(']');
      }
    }
  }

  private static String name(String name) {
    if (!name.matches("[\\p{L}_][\\p{L}\\p{Nd}_-]*")) {
      throw new SemanticException("omform", name);
    }
    return name;
  }
}
