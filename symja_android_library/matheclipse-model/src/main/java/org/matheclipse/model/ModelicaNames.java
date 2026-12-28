package org.matheclipse.model;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The Modelica identifiers of the variables and parameters of one model.
 *
 * <p>
 * A variable is a symbol such as <code>x</code> or a subscripted symbol such as
 * <code>Subscript(x, 1)</code>. Two different variables never share an identifier, and no
 * identifier is a Modelica keyword or the name of a built-in Modelica function.
 */
final class ModelicaNames {

  private static final Set<String> KEYWORDS = Set.of("algorithm", "and", "annotation", "block",
      "break", "class", "connect", "connector", "constant", "constrainedby", "der", "discrete",
      "each", "else", "elseif", "elsewhen", "encapsulated", "end", "enumeration", "equation",
      "expandable", "extends", "external", "false", "final", "flow", "for", "function", "if",
      "import", "impure", "in", "initial", "inner", "input", "loop", "model", "not", "operator",
      "or", "outer", "output", "package", "parameter", "partial", "protected", "public", "pure",
      "record", "redeclare", "replaceable", "return", "stream", "then", "true", "type", "when",
      "while", "within", "time");

  /** The other names a variable can't have: predefined types and functions, and a package. */
  private static final Set<String> PREDEFINED = Set.of("Real", "Integer", "Boolean", "String", "Modelica", //
      "abs", "acos", "asin", "assert", "atan", "atan2", "ceil", "change", "cos", "cosh", "delay",
      "div", "edge", "exp", "floor", "homotopy", "integer", "log", "log10", "max", "min", "mod",
      "noEvent", "pre", "product", "reinit", "rem", "sample", "semiLinear", "sign", "sin", "sinh",
      "smooth", "sqrt", "sum", "tan", "tanh", "terminal", "terminate");

  private static final Set<String> TYPES =
      Set.of("Real", "Integer", "Boolean", "String", "Modelica");

  private final Map<IExpr, String> names = new HashMap<>();

  private final Set<String> used = new HashSet<>();

  static boolean isKeyword(String identifier) {
    return KEYWORDS.contains(identifier);
  }

  /** Whether no element can have this name. The one of a function like <code>sum</code> is allowed. */
  static boolean isKeywordOrType(String identifier) {
    return isKeyword(identifier) || TYPES.contains(identifier);
  }

  static boolean isReserved(String identifier) {
    return KEYWORDS.contains(identifier) || PREDEFINED.contains(identifier);
  }

  /** Whether <code>expr</code> can be the name of a variable or parameter. */
  static boolean isName(IExpr expr) {
    if (expr.isSymbol()) {
      return !expr.isBuiltInSymbol();
    }
    return expr.isAST(S.Subscript) && expr.argSize() >= 2 && isName(expr.first())
        && ((IAST) expr).forAll(x -> x.isInteger() || isName(x));
  }

  /** The identifier of a variable, which is chosen when the variable is seen first. */
  String of(IExpr variable) {
    String name = names.get(variable);
    if (name == null) {
      name = unique(identifier(variable));
      names.put(variable, name);
    }
    return name;
  }

  /** An identifier which no other variable has, <code>name</code> itself if possible. */
  String unique(String name) {
    String candidate = isReserved(name) ? name + "_" : name;
    for (int i = 2; !used.add(candidate); i++) {
      candidate = name + "_" + i;
    }
    return candidate;
  }

  /** The identifier of a variable, unless it is a reserved name or used for another variable. */
  static String identifier(IExpr variable) {
    return toIdentifier(plainName(variable));
  }

  private static String plainName(IExpr variable) {
    if (variable.isSymbol()) {
      return ((ISymbol) variable).getSymbolName();
    }
    if (variable.isAST(S.Subscript)) {
      StringBuilder buf = new StringBuilder();
      for (IExpr part : (IAST) variable) {
        if (buf.length() > 0) {
          buf.append('_');
        }
        buf.append(part.isInteger() ? part.toString().replace('-', 'm') : plainName(part));
      }
      return buf.toString();
    }
    throw new ArgumentTypeException("not a variable of a system model: " + variable);
  }

  /**
   * Spell a symbol name with the characters of a Modelica identifier: Greek letters are written
   * out, any other character outside of <code>[A-Za-z0-9_]</code> becomes an underscore.
   */
  static String toIdentifier(String symbolName) {
    StringBuilder buf = new StringBuilder();
    symbolName.codePoints().forEach(c -> {
      if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_') {
        buf.appendCodePoint(c);
      } else {
        buf.append(greekLetter(c));
      }
    });
    if (buf.length() == 0 || Character.isDigit(buf.charAt(0))) {
      buf.insert(0, '_');
    }
    return buf.toString();
  }

  private static String greekLetter(int codePoint) {
    String unicodeName = Character.getName(codePoint);
    if (unicodeName != null) {
      for (String prefix : new String[] {"GREEK SMALL LETTER ", "GREEK CAPITAL LETTER "}) {
        if (unicodeName.startsWith(prefix)) {
          String letter = unicodeName.substring(prefix.length());
          // the Unicode name of lambda is LAMDA
          letter = letter.equals("LAMDA") ? "LAMBDA" : letter.replace(' ', '_');
          String lower = letter.toLowerCase(java.util.Locale.ROOT);
          return prefix.contains("SMALL") ? lower
              : letter.charAt(0) + lower.substring(1);
        }
      }
    }
    return "_";
  }
}
