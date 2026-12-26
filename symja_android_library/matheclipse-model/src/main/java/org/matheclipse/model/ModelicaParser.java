package org.matheclipse.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * {@link #parseModel(String)} reads a class with declarations, equations, <code>when</code>
 * equations and connections, which is what {@link SystemModel#toModelica()} writes. Of source code
 * with other elements - nested classes, algorithms, loops - only the name and the kind are read.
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

  private static final Map<String, IExpr> FUNCTIONS = inverse(ModelicaExpressionWriter.FUNCTIONS);
  private static final Map<String, IExpr> RELATIONS = inverse(ModelicaExpressionWriter.RELATIONS);

  private static Map<String, IExpr> inverse(Map<IExpr, String> map) {
    Map<String, IExpr> result = new HashMap<>();
    map.forEach((key, value) -> result.put(value, key));
    return result;
  }

  private final String source;
  private final List<Token> tokens;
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
   * Read the model in the source code of a <code>.mo</code> file.
   *
   * @return <code>null</code> if there is no class in the source code
   */
  static SystemModel parseModel(String source) {
    ModelicaParser parser;
    try {
      parser = new ModelicaParser(source, S.None, (name, order) -> F.stringx(name));
    } catch (ArgumentTypeException notModelica) {
      return null;
    }
    parser.isSyntaxOnly = true;
    String[] header = parser.header();
    if (header == null) {
      return null;
    }
    int body = parser.position;
    try {
      return parser.model(header[0], header[1]);
    } catch (ArgumentTypeException unsupported) {
      // it is a class if it is closed by its own name
      String simpleName = header[1].substring(header[1].lastIndexOf('.') + 1);
      for (int i = body; i + 2 < parser.tokens.size(); i++) {
        if (parser.tokens.get(i).is("end") && parser.tokens.get(i + 1).is(simpleName)
            && parser.tokens.get(i + 2).is(";")) {
          return SystemModel.unparsed(header[1], header[0], source);
        }
      }
      return null;
    }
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
    if (token.kind() != Kind.NAME || ModelicaNames.isReserved(token.text())) {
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

  /** The kind and the full name of the class, <code>null</code> if there is no class. */
  private String[] header() {
    String within = "";
    if (accept("within")) {
      int first = position;
      while (!peek().is(";") && peek().kind() != Kind.END) {
        next();
      }
      within = text(first);
      if (!accept(";")) {
        return null;
      }
    }
    while (List.of("final", "encapsulated", "partial", "expandable", "pure", "impure")
        .contains(peek().text())) {
      next();
    }
    String kind = next().text();
    if (!CLASSES.contains(kind) || peek().kind() != Kind.NAME
        || ModelicaNames.isReserved(peek().text())) {
      return null;
    }
    String name = next().text();
    return new String[] {kind, within.isEmpty() ? name : within + "." + name};
  }

  private SystemModel model(String kind, String name) {
    if (!List.of("model", "block", "class").contains(kind) || isPrefixed()) {
      throw unexpected();
    }
    SystemModel.Parts model = new SystemModel.Parts(name);
    model.specialization = kind;
    if (peek().kind() == Kind.STRING) {
      model.description = unquote(next().text());
    }
    while (!isStartOfSection()) {
      if (accept("extends")) {
        String base = qualifiedName();
        model.extendsModels.add(new SystemModel.Extension(base, modifiers()));
        expect(";");
      } else if (peek().is("annotation")) {
        annotation(model);
        expect(";");
      } else {
        declaration(model);
      }
    }
    while (!accept("end")) {
      boolean initial = accept("initial");
      expect("equation");
      while (!isStartOfSection()) {
        if (peek().is("annotation")) {
          annotation(model);
        } else {
          equation(model, initial);
          comment();
        }
        expect(";");
      }
    }
    expect(name.substring(name.lastIndexOf('.') + 1));
    expect(";");
    if (peek().kind() != Kind.END) {
      throw unexpected();
    }
    return model.build(source);
  }

  /** A partial or encapsulated class would be written without this prefix after a change. */
  private boolean isPrefixed() {
    return tokens.stream().limit(position).anyMatch(t -> t.is("partial") || t.is("encapsulated"));
  }

  private boolean isStartOfSection() {
    Token token = peek();
    return token.is("end") || token.is("equation") || token.is("initial")
        || token.kind() == Kind.END;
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

  private void declaration(SystemModel.Parts model) {
    String prefix = "";
    if (List.of("parameter", "constant", "discrete", "input", "output")
        .contains(peek().text())) {
      prefix = next().text();
    }
    String type = List.of("Real", "Integer", "Boolean", "String").contains(peek().text())
        ? next().text()
        : qualifiedName();
    do {
      int first = position;
      identifier();
      subscripts();
      String name = text(first);
      Map<String, String> modifiers = modifiers();
      String value = accept("=") ? expressionText() : null;
      comment();
      Declaration declaration = new Declaration(prefix, type, name, modifiers, value);
      if (prefix.equals("parameter") || prefix.equals("constant")) {
        model.parameters.add(declaration);
      } else if (value != null) {
        // the declaration equation of a variable
        throw unexpected();
      } else if (SystemModel.isVariableType(type)) {
        model.variables.add(declaration);
      } else {
        model.components.add(declaration);
      }
    } while (accept(","));
    expect(";");
  }

  /** The modifiers <code>(name = value, ...)</code>, if there are any. */
  private Map<String, String> modifiers() {
    Map<String, String> modifiers = new LinkedHashMap<>();
    if (accept("(")) {
      do {
        int attribute = position;
        do {
          // the attributes min and max have the names of functions
          if (!accept("min") && !accept("max")) {
            identifier();
          }
        } while (accept("."));
        String attributeName = text(attribute);
        expect("=");
        modifiers.put(attributeName, expressionText());
      } while (accept(","));
      expect(")");
    }
    return modifiers;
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
      (initial ? model.initialEquations : model.equations).add(simpleEquation());
    }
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
