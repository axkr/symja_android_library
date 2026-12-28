package org.matheclipse.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModel.Branch;
import org.matheclipse.model.SystemModel.Connection;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModel.Event;

/**
 * Reads Modelica source code.
 *
 * <p>
 * {@link #parseModels(String)} reads classes with declarations, equations, <code>when</code>
 * equations, connections and other classes. An <code>if</code> equation is read as equations between
 * <code>if</code> expressions, and an imported name as the full name. Of a class with other elements -
 * algorithms, loops - only the name, the kind and the classes inside of it are read.
 * {@link #parseExpression} is the inverse of {@link ModelicaExpressionWriter}.
 */
final class ModelicaParser {

  private enum Kind {
    NAME, NUMBER, STRING, SYMBOL, END
  }

  /** A token and its position in the source code. */
  private record Token(Kind kind, String text, int start, int end) {
    boolean is(String symbol) {
      return text.equals(symbol) && (kind == Kind.SYMBOL || kind == Kind.NAME);
    }
  }

  /** The nesting of expressions and brackets which is read, so that the stack isn't exhausted. */
  private static final int MAX_DEPTH = 256;

  private static final List<String> CLASSES = List.of("model", "block", "class", "package",
      "function", "record", "connector", "type", "operator");

  private static final List<String> CLASS_PREFIXES =
      List.of("final", "encapsulated", "partial", "expandable", "pure", "impure");

  private static final List<String> PREDEFINED_TYPES =
      List.of("Real", "Integer", "Boolean", "String");

  private static final Map<String, IExpr> FUNCTIONS = inverse(ModelicaExpressionWriter.FUNCTIONS);
  private static final Map<String, IExpr> RELATIONS = inverse(ModelicaExpressionWriter.RELATIONS);

  private static Map<String, IExpr> inverse(Map<IExpr, String> map) {
    Map<String, IExpr> result = new HashMap<>();
    map.forEach((key, value) -> result.put(value, key));
    return result;
  }

  private final String source;

  /** The tokens; several ones have the same position if they stand for one imported name. */
  private List<Token> tokens;
  private int position = 0;
  private int depth = 0;

  /** The expressions for the names in the source code. */
  @FunctionalInterface
  interface Names {
    /** The order of <code>pre(name)</code>, the value before an event. */
    int PRE = -1;

    /**
     * The expression for a variable, parameter or constant.
     *
     * @param order <code>1</code> for the derivative <code>der(name)</code>, {@link #PRE} for
     *        <code>pre(name)</code>, and <code>0</code> for the value
     */
    IExpr apply(String name, int order);

    /** The condition which is true at the times <code>start + i*interval</code>. */
    default IExpr sample(IExpr start, IExpr interval, IExpr time) {
      return F.Equal(F.Mod(start.equals(interval) ? time : F.Subtract(time, start), interval),
          F.C0);
    }
  }

  private final Names names;

  /** The expression of the variable <code>time</code>. */
  private final IExpr time;

  /**
   * Whether only the syntax is checked: a model may use functions without a Symja form, only its
   * equations can't be given as expressions then.
   */
  private boolean isSyntaxOnly = false;

  /** The start and the end of the class definitions in the source code by their full names. */
  private final Map<String, int[]> classPositions = new HashMap<>();

  /** Whether the end of the source code was found inside of a class. */
  private boolean isTruncated = false;

  private ModelicaParser(String source, IExpr time, Names names) {
    this.source = source;
    this.tokens = scan(source);
    this.time = time;
    this.names = names;
  }

  /**
   * Read an expression.
   *
   * @param time the expression of the variable <code>time</code>
   * @param names the expressions of the names
   * @throws ArgumentTypeException if the source code is no expression with a Symja form
   */
  static IExpr parseExpression(String source, IExpr time,
      Names names) {
    ModelicaParser parser = new ModelicaParser(source, time, names);
    IExpr result = parser.expression();
    if (parser.peek().kind() != Kind.END) {
      throw parser.unexpected();
    }
    return result;
  }

  /**
   * Read the classes in the source code of a <code>.mo</code> file.
   *
   * @return an empty list if there is no class in the source code, or something else
   */
  static List<SystemModel> parseModels(String source) {
    try {
      ModelicaParser parser = ofSyntax(source);
      String within = parser.within();
      parser.importUnits(within);
      List<SystemModel> models = new ArrayList<>();
      while (parser.peek().kind() != Kind.END) {
        int start = models.isEmpty() ? 0 : parser.peek().start();
        SystemModel model = parser.classDefinition(within);
        boolean isOnly = start == 0 && parser.peek().kind() == Kind.END;
        // the source code of a single class keeps its comments
        models.add(isOnly ? withSource(model, source) : model);
      }
      return models;
    } catch (ArgumentTypeException notModelica) {
      return List.of();
    }
  }

  private static ModelicaParser ofSyntax(String source) {
    ModelicaParser parser =
        new ModelicaParser(source, S.None, (name, order) -> F.stringx(name));
    parser.isSyntaxOnly = true;
    return parser;
  }

  /**
   * The start and the end of the definitions of all classes inside of the class in a source code, by
   * their full names.
   */
  static Map<String, int[]> classPositions(String source) {
    ModelicaParser parser = ofSyntax(source);
    parser.classDefinition(parser.within());
    return parser.classPositions;
  }

  /** The source code without the clause <code>within Package;</code>. */
  static String withoutWithin(String source) {
    List<Token> tokens = scan(source);
    String text = source.startsWith("\uFEFF") ? source.substring(1) : source;
    int offset = source.length() - text.length();
    if (!tokens.get(0).is("within")) {
      return text;
    }
    int i = 1;
    while (!tokens.get(i).is(";")) {
      i++;
    }
    return text.substring(0, tokens.get(0).start() - offset)
        + text.substring(tokens.get(i).end() - offset).stripLeading();
  }

  /** Whether a name occurs in a source code. */
  static boolean contains(String source, String name) {
    return scan(source).stream().anyMatch(t -> t.kind() == Kind.NAME && t.text().equals(name));
  }

  /**
   * Change the names of variables, parameters and constants in an expression, but not the ones of
   * functions.
   *
   * @param names gives the new name for a name such as <code>x</code> or <code>c.x</code>
   */
  static String mapNames(String expression, UnaryOperator<String> names) {
    List<Token> tokens = scan(expression);
    StringBuilder buf = new StringBuilder();
    int copied = 0;
    for (int i = 0; i < tokens.size(); i++) {
      Token token = tokens.get(i);
      if (token.kind() != Kind.NAME || ModelicaNames.isKeyword(token.text())) {
        continue;
      }
      int last = i;
      while (tokens.get(last + 1).is(".") && tokens.get(last + 2).kind() == Kind.NAME) {
        last += 2;
      }
      boolean isPart = i > 0 && tokens.get(i - 1).is(".");
      if (!isPart && !tokens.get(last + 1).is("(")) {
        StringBuilder name = new StringBuilder();
        for (int k = i; k <= last; k++) {
          name.append(tokens.get(k).text());
        }
        buf.append(expression, copied, token.start()).append(names.apply(name.toString()));
        copied = tokens.get(last).end();
      }
      i = last;
    }
    return buf.append(expression, copied, expression.length()).toString();
  }

  private static SystemModel withSource(SystemModel model, String source) {
    return model.isParsed() ? new SystemModel.Parts(model).build(source)
        : SystemModel.unparsed(model.name(), model.specialization(), model.classes(), source);
  }

  // --------------------------------------------------------------------------------- tokens

  private static List<Token> scan(String s) {
    List<Token> tokens = new ArrayList<>();
    int n = s.length();
    int i = s.startsWith("\uFEFF") ? 1 : 0;
    while (i < n) {
      char c = s.charAt(i);
      int start = i;
      if (Character.isWhitespace(c)) {
        i++;
      } else if (s.startsWith("//", i)) {
        int end = s.indexOf('\n', i);
        i = end < 0 ? n : end;
      } else if (s.startsWith("/*", i)) {
        int end = s.indexOf("*/", i + 2);
        if (end < 0) {
          throw new ArgumentTypeException("a Modelica comment isn't closed");
        }
        i = end + 2;
      } else if (c == '"' || c == '\'') {
        i++;
        while (i < n && s.charAt(i) != c) {
          i += s.charAt(i) == '\\' ? 2 : 1;
        }
        if (i >= n) {
          throw new ArgumentTypeException("a Modelica string isn't closed");
        }
        i++;
        tokens.add(
            new Token(c == '"' ? Kind.STRING : Kind.NAME, s.substring(start, i), start, i));
      } else if (isLetter(c)) {
        while (i < n && (isLetter(s.charAt(i)) || isDigit(s.charAt(i)))) {
          i++;
        }
        tokens.add(new Token(Kind.NAME, s.substring(start, i), start, i));
      } else if (isDigit(c) || c == '.' && i + 1 < n && isDigit(s.charAt(i + 1))) {
        i = digits(s, i);
        if (i < n && s.charAt(i) == '.') {
          i = digits(s, i + 1);
        }
        if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
          int exponent = i + 1;
          if (exponent < n && (s.charAt(exponent) == '+' || s.charAt(exponent) == '-')) {
            exponent++;
          }
          if (exponent < n && isDigit(s.charAt(exponent))) {
            i = digits(s, exponent);
          }
        }
        tokens.add(new Token(Kind.NUMBER, s.substring(start, i), start, i));
      } else {
        i++;
        if (i < n && List.of("<=", ">=", "==", "<>", ":=", ".+", ".-", ".*", "./", ".^")
            .contains(s.substring(start, i + 1))) {
          i++;
        }
        tokens.add(new Token(Kind.SYMBOL, s.substring(start, i), start, i));
      }
    }
    tokens.add(new Token(Kind.END, "", n, n));
    return tokens;
  }

  private static int digits(String s, int i) {
    while (i < s.length() && isDigit(s.charAt(i))) {
      i++;
    }
    return i;
  }

  private static boolean isDigit(char c) {
    return c >= '0' && c <= '9';
  }

  private static boolean isLetter(char c) {
    return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_';
  }

  private Token peek() {
    return tokens.get(position);
  }

  private Token next() {
    Token token = tokens.get(position);
    if (token.kind() != Kind.END) {
      position++;
    }
    return token;
  }

  private boolean accept(String symbol) {
    if (peek().is(symbol)) {
      position++;
      return true;
    }
    return false;
  }

  private void expect(String symbol) {
    if (!accept(symbol)) {
      throw unexpected();
    }
  }

  private ArgumentTypeException unexpected() {
    Token token = peek();
    return new ArgumentTypeException("can't read this Modelica code: "
        + (token.kind() == Kind.END ? "unexpected end" : token.text()));
  }

  private String identifier() {
    Token token = peek();
    if (token.kind() != Kind.NAME || ModelicaNames.isKeywordOrType(token.text())) {
      throw unexpected();
    }
    return next().text();
  }

  /**
   * The source code of the tokens from <code>first</code> up to the current one. The parts of a name
   * and its subscripts, <code>a . y [ 1 ]</code>, are written without spaces, so that a name always
   * has the same text.
   */
  private String text(int first) {
    StringBuilder buf = new StringBuilder();
    for (int i = first; i < position; i++) {
      if (i > first && tokens.get(i - 1).end() < tokens.get(i).start()
          && !isInName(tokens.get(i - 1), tokens.get(i))) {
        buf.append(' ');
      }
      buf.append(tokens.get(i).text());
    }
    return buf.toString();
  }

  /** Whether two tokens are parts of one name with subscripts. */
  private static boolean isInName(Token previous, Token token) {
    return previous.is(".") || token.is(".") || previous.is("[") || token.is("]")
        || token.is("[") && previous.kind() == Kind.NAME
            && !ModelicaNames.isKeyword(previous.text());
  }

  // --------------------------------------------------------------------------------- models

  /** The package of the classes in a file, or the empty string. */
  private String within() {
    if (!accept("within")) {
      return "";
    }
    int first = position;
    while (!peek().is(";") && peek().kind() != Kind.END) {
      next();
    }
    String within = text(first);
    expect(";");
    return within;
  }

  private boolean isClass() {
    int i = position;
    while (CLASS_PREFIXES.contains(tokens.get(i).text())) {
      i++;
    }
    return tokens.get(i).kind() == Kind.NAME && CLASSES.contains(tokens.get(i).text());
  }

  /**
   * Read a class up to the semicolon after it.
   *
   * @param within the full name of the class or package around it
   * @throws ArgumentTypeException if it isn't a class which is closed by its own name
   */
  private SystemModel classDefinition(String within) {
    int first = position;
    List<String> prefixes = new ArrayList<>();
    while (CLASS_PREFIXES.contains(peek().text())) {
      prefixes.add(next().text());
    }
    String kind = next().text();
    if (!CLASSES.contains(kind)) {
      throw unexpected();
    }
    boolean isOperator = kind.equals("operator") && CLASSES.contains(peek().text());
    if (isOperator) {
      kind = next().text();
    }
    boolean isExtended = accept("extends");
    String simpleName = identifier();
    SystemModel.Parts parts =
        new SystemModel.Parts(within.isEmpty() ? simpleName : within + "." + simpleName);
    if (depth >= MAX_DEPTH) {
      throw new ArgumentTypeException("this Modelica code is nested too deeply");
    }
    boolean isRead = !isOperator && !isExtended
        && (prefixes.isEmpty() || prefixes.equals(List.of("partial")));
    int outerDepth = depth++;
    if (List.of("function", "operator", "record").contains(kind)) {
      skipClass(simpleName);
      isRead = false;
    } else if (accept("=")) {
      isRead &= shortDefinition(parts);
    } else {
      isRead &= model(parts, simpleName);
    }
    depth = outerDepth;
    parts.specialization = kind;
    parts.isPartial = !prefixes.isEmpty();
    String text = sourceOf(within, first);
    classPositions.put(parts.name,
        new int[] {tokens.get(first).start(), tokens.get(position - 1).end()});
    return isRead ? parts.build(text)
        : SystemModel.unparsed(parts.name, kind, parts.classes, text);
  }

  /**
   * The source code of the class which starts at a token. The names which a class around it imports
   * are written as full names, because the class is a model of its own.
   */
  private String sourceOf(String within, int first) {
    StringBuilder buf = new StringBuilder(within.isEmpty() ? "" : "within " + within + ";\n");
    int copied = tokens.get(first).start();
    if (depth > 0) {
      for (int i = first; i < position; i++) {
        Token token = tokens.get(i);
        boolean isInFullName = token.start() == tokens.get(i + 1).start()
            || i > first && token.start() == tokens.get(i - 1).start();
        if (!isInFullName && source.startsWith(token.text(), token.start())
            && token.end() - token.start() == token.text().length()) {
          continue;
        }
        if (token.start() >= copied) {
          buf.append(source, copied, token.start());
          copied = token.end();
        }
        buf.append(token.text());
      }
    }
    return buf.append(source, copied, tokens.get(position - 1).end()).append('\n').toString();
  }

  /** Go to the token after the end of a class. */
  private void skipClass(String simpleName) {
    if (peek().is("=")) {
      while (!accept(";")) {
        if (next().kind() == Kind.END) {
          isTruncated = true;
          throw unexpected();
        }
      }
      return;
    }
    position = endOf(simpleName);
    expect(";");
  }

  /** The position after <code>end simpleName</code>. */
  private int endOf(String simpleName) {
    for (int i = position; i + 1 < tokens.size(); i++) {
      if (tokens.get(i).is("end") && tokens.get(i + 1).text().equals(simpleName)) {
        return i + 2;
      }
    }
    throw new ArgumentTypeException("this Modelica class isn't closed: " + simpleName);
  }

  /**
   * The class <code>A = B(x = 1)</code>, which is one that extends <code>B</code>.
   *
   * @return whether it could be read
   */
  private boolean shortDefinition(SystemModel.Parts model) {
    int first = position - 1;
    int outerDepth = depth;
    try {
      String base = typeName();
      model.extendsModels.add(new SystemModel.Extension(base, modifiers()));
      if (peek().kind() == Kind.STRING) {
        model.description = unquote(next().text());
      }
      comment();
      expect(";");
      return true;
    } catch (ArgumentTypeException unsupported) {
      depth = outerDepth;
      position = first;
      skipClass("");
      return false;
    }
  }

  /**
   * Read the elements of a class.
   *
   * @return whether all of them could be read; the classes inside of it are always read
   */
  private boolean model(SystemModel.Parts model, String simpleName) {
    if (peek().kind() == Kind.STRING) {
      model.description = unquote(next().text());
    }
    boolean isRead = true;
    Section section = Section.PUBLIC;
    while (!isEnd(simpleName)) {
      int first = position;
      int outerDepth = depth;
      try {
        section = element(model, section, simpleName);
      } catch (ArgumentTypeException unsupported) {
        if (isTruncated || peek().kind() == Kind.END) {
          isTruncated = true;
          throw unsupported;
        }
        isRead = false;
        depth = outerDepth;
        position = first;
        skipElement(model, simpleName);
      }
    }
    position += 2;
    expect(";");
    return isRead;
  }

  private boolean isEnd(String simpleName) {
    return peek().is("end") && tokens.get(position + 1).text().equals(simpleName);
  }

  /** The parts of a class. */
  private enum Section {
    PUBLIC, PROTECTED, EQUATION, INITIAL_EQUATION
  }

  /**
   * Read an element of a class, or the start of a section.
   *
   * @return the section of the next element
   */
  private Section element(SystemModel.Parts model, Section section, String simpleName) {
    if (accept("public")) {
      return Section.PUBLIC;
    }
    if (accept("protected")) {
      return Section.PROTECTED;
    }
    if (accept("equation")) {
      return Section.EQUATION;
    }
    if (accept("initial")) {
      expect("equation");
      return Section.INITIAL_EQUATION;
    }
    if (peek().is("annotation")) {
      annotation(model);
      expect(";");
    } else if (section == Section.EQUATION || section == Section.INITIAL_EQUATION) {
      equation(model, section == Section.INITIAL_EQUATION);
      comment();
      expect(";");
    } else if (accept("extends")) {
      String base = typeName();
      model.extendsModels.add(new SystemModel.Extension(base, modifiers()));
      comment();
      expect(";");
    } else if (accept("import")) {
      importNames(simpleName);
    } else if (isClass()) {
      model.classes.add(classDefinition(model.name));
    } else {
      declaration(model, section == Section.PROTECTED);
    }
    return section;
  }

  /** Go to the token after an element which can't be read. */
  private void skipElement(SystemModel.Parts model, String simpleName) {
    int first = position;
    while (List.of("replaceable", "redeclare", "inner", "outer", "final").contains(peek().text())) {
      next();
    }
    if (position > first && isClass()) {
      try {
        model.classes.add(classDefinition(model.name));
        return;
      } catch (ArgumentTypeException noClass) {
        if (isTruncated) {
          throw noClass;
        }
      }
    }
    position = first;
    while (!isEnd(simpleName) && !accept(";")) {
      if (next().kind() == Kind.END) {
        isTruncated = true;
        throw unexpected();
      }
    }
  }

  /**
   * Read the names which are imported, and write the full ones in their place in the rest of the
   * class.
   */
  private void importNames(String simpleName) {
    Map<String, String> imported = new LinkedHashMap<>();
    int first = position;
    if (tokens.get(position + 1).is("=")) {
      String alias = identifier();
      next();
      imported.put(alias, qualifiedName());
    } else {
      do {
        if (peek().is("{")) {
          String scope = text(first);
          do {
            next();
            String name = identifier();
            imported.put(name, scope + name);
          } while (peek().is(","));
          expect("}");
          break;
        }
        if (!accept("Modelica")) {
          identifier();
        }
      } while (accept("."));
      if (imported.isEmpty()) {
        imported.put(tokens.get(position - 1).text(), text(first));
      }
    }
    comment();
    expect(";");
    replaceNames(imported, endOf(simpleName));
  }

  /**
   * The files of the standard library use the units by a short name which is imported in the packages
   * around them, and these are other files.
   */
  private void importUnits(String within) {
    if (within.equals("Modelica") || within.startsWith("Modelica.")) {
      try {
        replaceNames(Map.of("SI", "Modelica.Units.SI"), tokens.size());
      } catch (ArgumentTypeException otherElement) {
        // the name stands for something else in this file
        return;
      }
    }
  }

  /** Write the full names of the imported ones from the current token up to another one. */
  private void replaceNames(Map<String, String> imported, int end) {
    List<Token> changed = new ArrayList<>(tokens.subList(0, position));
    for (int i = position; i < tokens.size(); i++) {
      Token token = tokens.get(i);
      Token previous = tokens.get(Math.max(0, i - 1));
      String fullName = i < end && token.kind() == Kind.NAME && !previous.is(".")
          && !previous.is("end") && !previous.is("import") ? imported.get(token.text()) : null;
      if (fullName == null || tokens.get(i + 1).is("=")
          && (previous.is("(") || previous.is(","))) {
        changed.add(token);
        continue;
      }
      boolean isElement = CLASSES.contains(previous.text()) || previous.kind() == Kind.NAME
          && !ModelicaNames.isKeyword(previous.text()) && !isClassName(i - 1);
      if (isElement) {
        // another element has this name
        throw new ArgumentTypeException("this name is imported: " + token.text());
      }
      String[] names = fullName.split("\\.");
      for (int k = 0; k < names.length; k++) {
        if (k > 0) {
          changed.add(new Token(Kind.SYMBOL, ".", token.start(), token.end()));
        }
        changed.add(new Token(Kind.NAME, names[k], token.start(), token.end()));
      }
    }
    tokens = changed;
  }

  /** Whether a token is the name in the first line of a class, after which its elements start. */
  private boolean isClassName(int i) {
    return i > 0 && (CLASSES.contains(tokens.get(i - 1).text())
        || i > 1 && tokens.get(i - 1).is("extends") && CLASSES.contains(tokens.get(i - 2).text()));
  }

  private String typeName() {
    return PREDEFINED_TYPES.contains(peek().text()) ? next().text() : qualifiedName();
  }

  private String qualifiedName() {
    int first = position;
    do {
      if (!accept("Modelica")) {
        identifier();
      }
    } while (accept("."));
    return text(first);
  }

  private void declaration(SystemModel.Parts model, boolean isProtected) {
    boolean isFinal = accept("final");
    String prefix = "";
    if (List.of("parameter", "constant", "discrete", "input", "output", "flow")
        .contains(peek().text())) {
      prefix = next().text();
    }
    String type = typeName();
    do {
      int first = position;
      identifier();
      subscripts();
      String name = text(first);
      Map<String, String> modifiers = modifiers();
      String value = accept("=") ? expressionText() : null;
      comment();
      Declaration declaration =
          new Declaration(isProtected, isFinal, prefix, type, name, modifiers, value);
      if (prefix.equals("parameter") || prefix.equals("constant")) {
        model.parameters.add(declaration);
      } else if (value != null && (declaration.isInput() || name.endsWith("]"))) {
        // the value of an input or an array
        throw unexpected();
      } else if (SystemModel.isVariableType(type)) {
        model.variables.add(declaration);
      } else {
        model.components.add(declaration);
      }
    } while (accept(","));
    expect(";");
  }

  /**
   * The modifiers <code>(name = value, ...)</code>, if there are any. The modifiers of a part,
   * <code>x(start = 1)</code>, have the name <code>x.start</code>.
   */
  private Map<String, String> modifiers() {
    Map<String, String> modifiers = new LinkedHashMap<>();
    modifiers(modifiers, "");
    return modifiers;
  }

  private void modifiers(Map<String, String> modifiers, String scope) {
    if (accept("(") && !accept(")")) {
      do {
        while (peek().is("final") || peek().is("each")) {
          next();
        }
        int attribute = position;
        do {
          // the attributes min and max have the names of functions
          if (!accept("min") && !accept("max")) {
            identifier();
          }
        } while (accept("."));
        String attributeName = scope + text(attribute);
        boolean hasParts = peek().is("(");
        modifiers(modifiers, attributeName + ".");
        if (!hasParts || peek().is("=")) {
          expect("=");
          modifiers.put(attributeName, expressionText());
        }
        if (peek().kind() == Kind.STRING) {
          next();
        }
      } while (accept(","));
      expect(")");
    }
  }

  /** Skip a description string and an annotation, which have no meaning for the equations. */
  private void comment() {
    if (peek().kind() == Kind.STRING) {
      next();
    }
    if (accept("annotation")) {
      expect("(");
      skipArguments();
    }
  }

  /** Skip everything up to the bracket which closes the current one. */
  private void skipArguments() {
    for (int open = 1; open > 0;) {
      Token token = next();
      if (token.kind() == Kind.END) {
        throw unexpected();
      }
      if (token.is("(")) {
        open++;
      } else if (token.is(")")) {
        open--;
      }
    }
  }

  /**
   * Read the <code>experiment</code> settings of the annotation of a class, and the distributions
   * of the lifetime.
   */
  private void annotation(SystemModel.Parts model) {
    expect("annotation");
    expect("(");
    int first = position;
    skipArguments();
    int end = position;
    position = first;
    boolean hasExperiment = false;
    while (position < end - 1) {
      Token token = next();
      if (token.is("experiment") && !hasExperiment && accept("(")) {
        hasExperiment = true;
        experiment(model);
      } else if (token.is("__Symja") && accept("(")) {
        reliability(model);
      }
    }
    position = end;
  }

  private void experiment(SystemModel.Parts model) {
    while (!accept(")")) {
      Token key = next();
      if (accept("=") && ModelicaNames.isReserved(key.text())) {
        throw unexpected();
      }
      int value = position;
      accept("-");
      boolean isNumber = next().kind() == Kind.NUMBER;
      if (isNumber && SystemModelBuilder.SETTINGS.containsValue(key.text())) {
        model.experiment.put(key.text(), text(value));
      }
      endOfArgument();
    }
  }

  private void reliability(SystemModel.Parts model) {
    while (!accept(")")) {
      String key = next().text();
      if (key.equals("componentReliability")) {
        expect("(");
        while (!accept(")")) {
          lifetime(model, next().text());
        }
        endOfArgument();
      } else if (key.equals("reliability")) {
        lifetime(model, Reliability.MODEL);
      } else {
        throw unexpected();
      }
    }
  }

  private void lifetime(SystemModel.Parts model, String name) {
    expect("=");
    if (peek().kind() != Kind.STRING) {
      throw unexpected();
    }
    model.reliability.put(name, unquote(next().text()));
    endOfArgument();
  }

  private void endOfArgument() {
    if (!accept(",") && !peek().is(")")) {
      throw unexpected();
    }
  }

  private void equation(SystemModel.Parts model, boolean initial) {
    if (!initial && accept("when")) {
      event(model);
    } else if (!initial && accept("connect")) {
      expect("(");
      String from = componentReference();
      expect(",");
      model.connections.add(new Connection(from, componentReference()));
      expect(")");
    } else {
      equations(initial ? model.initialEquations : model.equations);
    }
  }

  /** Read an equation, or the ones in an <code>if</code> equation. */
  private void equations(List<Equation> equations) {
    if (!accept("if")) {
      equations.add(simpleEquation());
      return;
    }
    if (++depth > MAX_DEPTH) {
      throw new ArgumentTypeException("this Modelica code is nested too deeply");
    }
    List<String> conditions = new ArrayList<>();
    List<List<Equation>> branches = new ArrayList<>();
    boolean isLast = false;
    while (!accept("end")) {
      if (!isLast) {
        conditions.add(expressionText());
        expect("then");
      }
      List<Equation> branch = new ArrayList<>();
      while (!peek().is("elseif") && !peek().is("else") && !peek().is("end")) {
        equations(branch);
        comment();
        expect(";");
      }
      branches.add(branch);
      if (!isLast && !accept("elseif")) {
        isLast = accept("else");
      }
    }
    expect("if");
    depth--;
    if (!isLast) {
      branches.add(List.of());
    }
    equations.addAll(joined(conditions, branches));
  }

  /**
   * The equations of an <code>if</code> equation as equations which hold at any time. The equations
   * of the branches with the same left-hand side belong together; the other ones are written as
   * <code>0 = if c then lhs1 - rhs1 else lhs2 - rhs2</code>.
   */
  private static List<Equation> joined(List<String> conditions, List<List<Equation>> branches) {
    int count = branches.get(0).size();
    if (branches.stream().anyMatch(branch -> branch.size() != count)) {
      throw new ArgumentTypeException("the branches have different numbers of equations");
    }
    List<Equation> result = new ArrayList<>();
    List<List<Equation>> rest = new ArrayList<>();
    branches.forEach(branch -> rest.add(new ArrayList<>(branch)));
    for (Equation equation : branches.get(0)) {
      List<Equation> same = new ArrayList<>();
      for (List<Equation> branch : rest) {
        branch.stream().filter(e -> e.lhs().equals(equation.lhs())).findFirst()
            .ifPresent(same::add);
      }
      if (same.size() == rest.size()) {
        for (int i = 0; i < same.size(); i++) {
          rest.get(i).remove(same.get(i));
        }
        result.add(new Equation(equation.lhs(),
            conditional(conditions, same.stream().map(Equation::rhs).toList())));
      }
    }
    for (int i = 0; i < rest.get(0).size(); i++) {
      List<String> residuals = new ArrayList<>();
      for (List<Equation> branch : rest) {
        residuals.add(branch.get(i).lhs() + " - (" + branch.get(i).rhs() + ")");
      }
      result.add(new Equation("0", conditional(conditions, residuals)));
    }
    return result;
  }

  private static String conditional(List<String> conditions, List<String> values) {
    StringBuilder buf = new StringBuilder();
    for (int i = 0; i < conditions.size(); i++) {
      buf.append(i == 0 ? "if " : " elseif ").append(conditions.get(i)).append(" then ")
          .append(values.get(i));
    }
    return buf.append(" else ").append(values.get(values.size() - 1)).toString();
  }

  private Equation simpleEquation() {
    if (peek().is("if") || peek().is("for") || peek().is("when")) {
      throw unexpected();
    }
    String lhs = expressionText();
    expect("=");
    return new Equation(lhs, expressionText());
  }

  private void event(SystemModel.Parts model) {
    List<Branch> branches = new ArrayList<>();
    do {
      String condition = expressionText();
      expect("then");
      List<Equation> assignments = new ArrayList<>();
      List<Equation> reinits = new ArrayList<>();
      String terminate = null;
      while (!peek().is("elsewhen") && !peek().is("end")) {
        if (accept("reinit")) {
          expect("(");
          String target = componentReference();
          expect(",");
          reinits.add(new Equation(target, expressionText()));
          expect(")");
        } else if (accept("terminate")) {
          expect("(");
          if (peek().kind() != Kind.STRING) {
            throw unexpected();
          }
          terminate = next().text();
          expect(")");
        } else {
          assignments.add(simpleEquation());
        }
        comment();
        expect(";");
      }
      branches.add(new Branch(condition, assignments, reinits, terminate));
    } while (accept("elsewhen"));
    expect("end");
    expect("when");
    model.events.add(new Event(branches));
  }

  private String componentReference() {
    int first = position;
    do {
      identifier();
      subscripts();
    } while (accept("."));
    return text(first);
  }

  private void subscripts() {
    if (accept("[")) {
      do {
        if (next().kind() != Kind.NUMBER) {
          throw unexpected();
        }
      } while (accept(","));
      expect("]");
    }
  }

  // ---------------------------------------------------------------------------- expressions

  private String expressionText() {
    int first = position;
    expression();
    return text(first);
  }

  private IExpr expression() {
    if (++depth > MAX_DEPTH) {
      throw new ArgumentTypeException("this Modelica code is nested too deeply");
    }
    IExpr result = peek().is("if") ? conditional() : or();
    depth--;
    return result;
  }

  private IExpr conditional() {
    expect("if");
    IASTAppendable cases = F.ListAlloc();
    do {
      IExpr condition = expression();
      expect("then");
      cases.append(F.List(expression(), condition));
    } while (accept("elseif"));
    expect("else");
    IExpr otherwise = expression();
    return cases.argSize() == 1
        ? F.If(cases.arg1().second(), cases.arg1().first(), otherwise)
        : F.Piecewise(cases, otherwise);
  }

  private IExpr or() {
    // flat, so that a long expression isn't a deep one
    IASTAppendable result = F.ast(S.Or);
    do {
      result.append(and());
    } while (accept("or"));
    return result.isAST1() ? result.arg1() : result;
  }

  private IExpr and() {
    IASTAppendable result = F.ast(S.And);
    do {
      result.append(not());
    } while (accept("and"));
    return result.isAST1() ? result.arg1() : result;
  }

  private IExpr not() {
    return accept("not") ? F.Not(relation()) : relation();
  }

  private IExpr relation() {
    IExpr lhs = sum();
    IExpr relation = peek().kind() == Kind.SYMBOL ? RELATIONS.get(peek().text()) : null;
    if (relation == null) {
      return lhs;
    }
    next();
    return F.binaryAST2(relation, lhs, sum());
  }

  private IExpr sum() {
    boolean negative = accept("-");
    if (!negative) {
      accept("+");
    }
    IExpr term = term();
    IASTAppendable result = F.PlusAlloc(4);
    result.append(negative ? F.Negate(term) : term);
    while (peek().is("+") || peek().is("-")) {
      boolean subtract = next().is("-");
      term = term();
      result.append(subtract ? F.Negate(term) : term);
    }
    return result.isAST1() ? result.arg1() : result;
  }

  private IExpr term() {
    IASTAppendable result = F.TimesAlloc(4);
    result.append(factor());
    while (peek().is("*") || peek().is("/")) {
      boolean divide = next().is("/");
      IExpr factor = factor();
      result.append(divide ? F.Power(factor, F.CN1) : factor);
    }
    return result.isAST1() ? result.arg1() : result;
  }

  private IExpr factor() {
    IExpr base = primary();
    return accept("^") ? F.Power(base, primary()) : base;
  }

  private IExpr primary() {
    Token token = peek();
    switch (token.kind()) {
      case NUMBER:
        next();
        return token.text().chars().allMatch(c -> c >= '0' && c <= '9')
            ? F.ZZ(new java.math.BigInteger(token.text()))
            : F.num(Double.parseDouble(token.text()));
      case STRING:
        next();
        return F.stringx(unquote(token.text()));
      case NAME:
        return name();
      default:
    }
    if (accept("(")) {
      IExpr result = expression();
      expect(")");
      return result;
    }
    if (accept("{")) {
      IExpr result = elements();
      expect("}");
      return result;
    }
    if (accept("[")) {
      IASTAppendable rows = F.ListAlloc();
      do {
        rows.append(elements());
      } while (accept(";"));
      expect("]");
      return rows;
    }
    throw unexpected();
  }

  private IExpr elements() {
    IASTAppendable list = F.ListAlloc();
    do {
      list.append(expression());
    } while (accept(","));
    return list;
  }

  private IExpr name() {
    if (accept("true")) {
      return S.True;
    }
    if (accept("false")) {
      return S.False;
    }
    if (accept("time")) {
      return time;
    }
    if (accept("der")) {
      expect("(");
      String variable = componentReference();
      expect(")");
      return names.apply(variable, 1);
    }
    if (accept("pre")) {
      expect("(");
      String variable = componentReference();
      expect(")");
      return names.apply(variable, Names.PRE);
    }
    if (isSyntaxOnly && accept("initial")) {
      expect("(");
      expect(")");
      return S.None;
    }
    int first = position;
    if (accept("Modelica")) {
      while (accept(".")) {
        identifierOrFunction();
      }
    } else if (tokens.get(position + 1).is("(")) {
      identifierOrFunction();
    } else {
      componentReference();
    }
    String name = text(first);
    if (accept("(")) {
      return function(name);
    }
    return switch (name) {
      case "Modelica.Constants.pi" -> S.Pi;
      case "Modelica.Constants.e" -> S.E;
      case "Modelica.Constants.inf" -> F.CInfinity;
      default -> names.apply(name, 0);
    };
  }

  /** The names of predefined functions are reserved for variables, but not here. */
  private void identifierOrFunction() {
    if (peek().kind() != Kind.NAME || ModelicaNames.isKeyword(peek().text())) {
      throw unexpected();
    }
    next();
  }

  private IExpr function(String name) {
    IASTAppendable arguments = F.ListAlloc();
    if (!accept(")")) {
      do {
        boolean isNamed =
            peek().kind() == Kind.NAME && tokens.get(position + 1).is("=") && isSyntaxOnly;
        if (isNamed) {
          position += 2;
        }
        arguments.append(expression());
      } while (accept(","));
      expect(")");
    }
    if (isSyntaxOnly) {
      return S.None;
    }
    if (name.startsWith("Modelica.Math.")) {
      name = name.substring("Modelica.Math.".length());
    }
    int count = arguments.argSize();
    if (count == 1) {
      IExpr x = arguments.arg1();
      if (name.equals("exp")) {
        return F.Exp(x);
      }
      if (name.equals("sqrt")) {
        return F.Sqrt(x);
      }
      if (name.equals("noEvent")) {
        // the value is the same, only the events are different
        return x;
      }
      if (FUNCTIONS.containsKey(name)) {
        return F.unaryAST1(FUNCTIONS.get(name), x);
      }
    } else if (count == 2) {
      IExpr x = arguments.arg1();
      IExpr y = arguments.arg2();
      switch (name) {
        case "atan2":
          return F.ArcTan(y, x);
        case "max":
          return F.Max(x, y);
        case "min":
          return F.Min(x, y);
        case "mod":
          return F.Mod(x, y);
        case "sample":
          return names.sample(x, y, time);
        default:
      }
    }
    throw new ArgumentTypeException("no Symja form of the Modelica function: " + name);
  }

  private static String unquote(String literal) {
    StringBuilder buf = new StringBuilder();
    for (int i = 1; i < literal.length() - 1; i++) {
      char c = literal.charAt(i);
      if (c == '\\' && i + 1 < literal.length() - 1) {
        c = literal.charAt(++i);
        c = c == 'n' ? '\n' : c == 't' ? '\t' : c == 'r' ? '\r' : c;
      }
      buf.append(c);
    }
    return buf.toString();
  }
}
