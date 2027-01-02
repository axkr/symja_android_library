package org.matheclipse.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.model.SystemModel.Algorithm;
import org.matheclipse.model.SystemModel.Block;
import org.matheclipse.model.SystemModel.BlockKind;
import org.matheclipse.model.SystemModel.Branch;
import org.matheclipse.model.SystemModel.Connection;
import org.matheclipse.model.SystemModel.Declaration;
import org.matheclipse.model.SystemModel.Equation;
import org.matheclipse.model.SystemModel.Event;
import org.matheclipse.model.SystemModel.Extension;
import org.matheclipse.model.SystemModel.Part;
import org.matheclipse.model.SystemModel.Statement;
import org.matheclipse.model.SystemModel.StatementBranch;
import org.matheclipse.model.SystemModel.StatementKind;
import org.matheclipse.model.SystemModel.Variation;

/**
 * Reads Modelica source code.
 *
 * <p>
 * {@link #parseModels(String)} reads classes with declarations, equations, algorithms, connections
 * and other classes. An <code>if</code> equation is read as equations between <code>if</code>
 * expressions if that is possible, and an imported name as the full name. Of a class with other
 * elements only the name, the kind and the classes inside of it are read.
 *
 * <p>
 * {@link #parseExpression} is the inverse of {@link ModelicaExpressionWriter}. The value of an array
 * is a list, so that the operators for arrays are applied when the expression is read. A branch of an
 * <code>if</code> expression whose condition is known isn't evaluated: it may contain an element
 * <code>x[0]</code>, which doesn't exist.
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

  /** The package with the mathematical functions. */
  static final String MATH = "Modelica.Math.";

  /** The predefined functions which complex arguments may have. */
  private static final Set<String> COMPLEX_FUNCTIONS = Set.of("size", "ndims", "fill", "sum",
      "product", "transpose", "scalar", "vector", "diagonal", "noEvent", "smooth", "homotopy",
      "delay", "cat");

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

    /** The value of a loop variable or a variable of a function, <code>null</code> otherwise. */
    default IExpr local(String name) {
      return null;
    }

    /**
     * The names of the elements of a local record, whose value is the list of their values.
     *
     * @param path the name; an array of records has <code>[]</code> at the end
     * @return <code>null</code> if it isn't a record
     */
    default List<String> members(String path) {
      return null;
    }

    /**
     * The size of an array of variables, parameters or components, <code>null</code> otherwise.
     *
     * @param name the full name; the subscripts in it are numbers
     */
    default int[] dimensions(String name) {
      return null;
    }

    /**
     * The value of an expression which has to be known before the simulation, such as a subscript.
     *
     * @throws ArgumentTypeException if it isn't known
     */
    default IExpr known(IExpr expr) {
      return expr;
    }

    /** <code>True</code> or <code>False</code> if a condition should be decided now, or the condition. */
    default IExpr decided(IExpr condition) {
      return condition;
    }

    /** The value of a subscript, or the expression for one which changes during the simulation. */
    default IExpr subscript(IExpr expr) {
      try {
        return known(expr);
      } catch (ArgumentTypeException changing) {
        return expr;
      }
    }

    /** The number of connections of a connector. */
    default int cardinality(String connector) {
      throw new ArgumentTypeException("cardinality is only possible in a simulation");
    }

    /** Whether a condition is true at any time, <code>null</code> if that isn't known. */
    default Boolean decide(IExpr condition) {
      return null;
    }

    /**
     * The value of a function which isn't a predefined one.
     *
     * @param named the arguments with a name
     * @return the list of all results, <code>null</code> if there is no such function
     */
    default List<IExpr> call(String name, List<IExpr> arguments, Map<String, IExpr> named) {
      return null;
    }

    /**
     * Count the branches around the current expression whose condition isn't known.
     *
     * @param change <code>1</code> at the start of such a branch, <code>-1</code> at its end
     */
    default void branch(int change) {}

    /** Whether the current expression or statement is perhaps never reached. */
    default boolean isInBranch() {
      return false;
    }

    /**
     * Whether the reference frame or angle of a connector is a root of the graph of the connections.
     *
     * @param isRooted whether it is only nearer to the root than the other end of its branch
     */
    default boolean isRoot(String record, boolean isRooted) {
      throw new ArgumentTypeException("Connections.isRoot is only possible in a simulation");
    }

    /** The name of the model which is simulated with the one of the current component. */
    default String instanceName() {
      throw new ArgumentTypeException("getInstanceName is only possible in a simulation");
    }

    /** The full name of a function, or the name itself. */
    default String functionName(String function) {
      return function;
    }

    /** Whether a loaded function has this name. */
    default boolean isFunction(String function) {
      return false;
    }

    /**
     * The value of a function which is the argument of another one.
     *
     * @param arguments the arguments which it already has
     */
    default IExpr functionValue(String function, Map<String, IExpr> arguments) {
      throw new ArgumentTypeException("not a loaded function: " + function);
    }

    /**
     * The value of a <code>stream</code> variable of a connector outside of the component.
     *
     * @param isActual whether it is the value of what flows, in both directions
     */
    default IExpr stream(String name, boolean isActual) {
      throw new ArgumentTypeException("inStream is only possible in a simulation");
    }

    /** The value of <code>initial()</code>, which is only true at the start. */
    default IExpr initial() {
      throw new ArgumentTypeException("initial() is only possible in a simulation");
    }

    /** The condition which is true at the times <code>start + i*interval</code>. */
    default IExpr sample(IExpr start, IExpr interval, IExpr time) {
      if (!start.isFree(time) || ClockOperators.isClock(interval, x -> false)) {
        // the value of a variable when a clock ticks
        return ClockOperators.sampled(start, interval);
      }
      return F.Equal(F.Mod(start.equals(interval) ? time : F.Subtract(time, start), interval),
          F.C0);
    }
  }

  private final Names names;

  /** The values of the variables in <code>{expr for i in 1:n}</code>. */
  private Map<String, IExpr> iterators = Map.of();

  /** Not zero while a part of the source code is read whose value isn't needed. */
  private int skipped = 0;

  /** The size of the array in whose subscript <code>end</code> is read, or a negative number. */
  private int lastSubscript = -1;

  /** The results of the function call which ends at {@link #resultsEnd}. */
  private List<IExpr> results = null;
  private int resultsStart = -1;
  private int resultsEnd = -1;

  /** The expression of the variable <code>time</code>. */
  private final IExpr time;

  /**
   * Whether only the syntax is checked: a model may use functions without a Symja form, only its
   * equations can't be given as expressions then.
   */
  private boolean isSyntaxOnly = false;

  /**
   * The position of the definition of a class in the source code.
   *
   * @param first the start of the element, which may be the word <code>replaceable</code>
   * @param start the start of the class
   * @param end the end of the class, after which <code>constrainedby</code> may follow
   * @param constraint the end of the type after <code>constrainedby</code>, <code>end</code> without
   *        one
   * @param last the end of the element
   * @param body the start of the elements of the class, <code>-1</code> for a short definition
   */
  record ClassPosition(int first, int start, int end, int constraint, int last, int body) {
  }

  /** The positions of the class definitions in the source code by their full names. */
  private final Map<String, ClassPosition> classPositions = new HashMap<>();

  /** The positions where the elements of the classes start by the full names of the classes. */
  private final Map<String, Integer> bodies = new HashMap<>();

  /** The full names of the operators which records declare. */
  private final Set<String> operators = new HashSet<>();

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
    // the value of a modifier may start with this word
    parser.accept("each");
    IExpr result = parser.expression();
    if (parser.peek().kind() != Kind.END) {
      throw parser.unexpected();
    }
    return result;
  }

  /** Read the values of an expression, which are several ones if it is only a function call. */
  static List<IExpr> parseResults(String source, IExpr time, Names names) {
    ModelicaParser parser = new ModelicaParser(source, time, names);
    IExpr result = parser.expression();
    if (parser.peek().kind() != Kind.END) {
      throw parser.unexpected();
    }
    return parser.resultsEnd == parser.position && parser.resultsStart == 0 ? parser.results
        : List.of(result);
  }

  /**
   * Read a name with subscripts.
   *
   * @return the full name as a string with numbers as subscripts, or a list of the names of the
   *         elements of an array
   */
  static IExpr parseReference(String source, IExpr time, Names names) {
    ModelicaParser parser = new ModelicaParser(source, time, names);
    IExpr result = parser.elementNames();
    if (parser.peek().kind() != Kind.END) {
      throw parser.unexpected();
    }
    return result;
  }

  /**
   * The variables on the left-hand side of <code>(a, , b) = f(x)</code>, where one which isn't needed
   * is the empty string.
   *
   * @return <code>null</code> for another expression
   */
  static List<String> parseTargets(String source) {
    if (!source.startsWith("(")) {
      return null;
    }
    ModelicaParser parser = ofSyntax(source);
    parser.expect("(");
    List<String> targets = new ArrayList<>();
    do {
      int first = parser.position;
      if (!parser.peek().is(",") && !parser.peek().is(")")) {
        parser.expression();
      }
      targets.add(parser.text(first));
    } while (parser.accept(","));
    parser.expect(")");
    return targets.size() > 1 && parser.peek().kind() == Kind.END ? targets : null;
  }

  /**
   * The first variable in the header <code>i in 1:n, j in 1:m</code> of a loop.
   *
   * @param values the list of its values
   * @param rest the rest of the header, or the empty string
   */
  record Iterator(String name, IAST values, String rest) {
  }

  static Iterator parseIterator(String header, IExpr time, Names names) {
    ModelicaParser parser = new ModelicaParser(header, time, names);
    String name = parser.identifier();
    parser.expect("in");
    IExpr values = parser.expression();
    if (!values.isList()) {
      throw new ArgumentTypeException("not the values of a loop variable: " + header);
    }
    return new Iterator(name, (IAST) values,
        parser.accept(",") ? header.substring(parser.peek().start()) : "");
  }

  /** A variable which gets a value, or an element or a part of an array. */
  record Target(String name, List<IExpr> subscripts) {
  }

  static Target parseTarget(String source, IExpr time, Names names) {
    ModelicaParser parser = new ModelicaParser(source, time, names);
    String name = parser.identifier();
    IExpr value = names.local(name);
    parser.isValueRead = true;
    Target target =
        new Target(name, value == null ? List.of() : parser.localSubscripts(name, value));
    if (parser.peek().kind() != Kind.END) {
      throw parser.unexpected();
    }
    return target;
  }

  /** The number of the dimensions of an array with this text between the brackets. */
  static int countDimensions(String size) {
    ModelicaParser parser = ofSyntax(size);
    int count = 0;
    do {
      count++;
      if (!parser.accept(":")) {
        parser.expression();
      }
    } while (parser.accept(","));
    return count;
  }

  /** Whether an expression is only a name, which may have subscripts. */
  static boolean isReference(String source) {
    try {
      ModelicaParser parser = ofSyntax(source);
      parser.componentReference();
      return parser.peek().kind() == Kind.END;
    } catch (ArgumentTypeException otherExpression) {
      return false;
    }
  }

  /** The names of the variables, without subscripts, whose derivative occurs in an expression. */
  static List<String> derivatives(String expression) {
    List<Token> tokens = scan(expression);
    List<String> names = new ArrayList<>();
    for (int i = 0; i + 2 < tokens.size(); i++) {
      if (tokens.get(i).is("der") && tokens.get(i + 1).is("(")) {
        StringBuilder name = new StringBuilder();
        int open = 0;
        for (int k = i + 2; !(open == 0 && tokens.get(k).is(")"))
            && tokens.get(k).kind() != Kind.END; k++) {
          Token token = tokens.get(k);
          open += token.is("[") ? 1 : 0;
          if (open == 0) {
            name.append(token.text());
          }
          open -= token.is("]") ? 1 : 0;
        }
        names.add(name.toString());
      }
    }
    return names;
  }

  /** The texts of the arguments of a function. */
  static List<String> arguments(String source) {
    return source.isBlank() ? List.of() : loops(source).stream().map(String::strip).toList();
  }

  /** The number of the elements in <code>{a, b, c}</code>, or -1 for another expression. */
  static int elementCount(String source) {
    String text = source.strip();
    boolean isSingleList = text.startsWith("{") && text.endsWith("}")
        && loops(text.substring(1)).size() == loops(text.substring(1, text.length() - 1)).size();
    List<String> elements = isSingleList ? arguments(text.substring(1, text.length() - 1)) : null;
    return elements == null || elements.stream().anyMatch(e -> iteratorNames(e).size() > 0) ? -1
        : elements.size();
  }

  /** Read the first argument of a list of arguments. */
  static IExpr parseFirst(String source, IExpr time, Names names) {
    return new ModelicaParser(source, time, names).expression();
  }

  /**
   * The sizes of an array in its declaration.
   *
   * @param size the text between the brackets
   * @return the number <code>-1</code> stands for a colon
   */
  static int[] parseSize(String size, IExpr time, Names names) {
    ModelicaParser parser = new ModelicaParser(size, time, names);
    List<Integer> sizes = new ArrayList<>();
    do {
      sizes.add(parser.accept(":") ? -1 : parser.extent());
    } while (parser.accept(","));
    if (parser.peek().kind() != Kind.END) {
      throw parser.unexpected();
    }
    return sizes.stream().mapToInt(Integer::intValue).toArray();
  }

  /**
   * Read the classes in the source code of a <code>.mo</code> file.
   *
   * @return an empty list if there is no class in the source code, or something else
   */
  static List<SystemModel> parseModels(String source) {
    try {
      return readModels(source);
    } catch (ArgumentTypeException notModelica) {
      return List.of();
    }
  }

  /**
   * Read the classes in the source code of a <code>.mo</code> file.
   *
   * @throws ArgumentTypeException if there is something else in the source code
   */
  static List<SystemModel> readModels(String source) {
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
  }

  private static ModelicaParser ofSyntax(String source) {
    ModelicaParser parser =
        new ModelicaParser(source, S.None, (name, order) -> F.stringx(name));
    parser.isSyntaxOnly = true;
    return parser;
  }

  /** The definitions of all classes inside of the class in a source code, by their full names. */
  static Map<String, ClassPosition> classPositions(String source) {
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

  /** The names in an expression, the parts of <code>a.b</code> each on its own. */
  static Set<String> names(String source) {
    return scan(source).stream().filter(t -> t.kind() == Kind.NAME).map(Token::text)
        .collect(Collectors.toSet());
  }

  /**
   * Change the names of variables, parameters, constants and functions in an expression. The name of
   * an argument in <code>f(x, k = 2)</code> and the variables of <code>{expr for i in 1:n}</code> are
   * other names, and so is the variable of a loop in <code>i in 1:n</code>.
   *
   * @param names gives the new name for a name such as <code>x</code> or <code>c.x</code>
   * @param functions gives the new name for the name of a function
   */
  static String mapNames(String expression, UnaryOperator<String> names,
      UnaryOperator<String> functions) {
    List<Token> tokens = scan(expression);
    Map<Integer, Set<String>> iterators = iterators(tokens);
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
      boolean isArgument = tokens.get(i + 1).is("=")
          && i > 0 && (tokens.get(i - 1).is("(") || tokens.get(i - 1).is(","));
      if (!isPart && !isArgument && !tokens.get(i + 1).is("in")
          && !iterators.getOrDefault(i, Set.of()).contains(token.text())) {
        UnaryOperator<String> change = tokens.get(last + 1).is("(") ? functions : names;
        StringBuilder name = new StringBuilder();
        for (int k = i; k <= last; k++) {
          name.append(tokens.get(k).text());
        }
        buf.append(expression, copied, token.start()).append(change.apply(name.toString()));
        copied = tokens.get(last).end();
      }
      i = last;
    }
    return buf.append(expression, copied, expression.length()).toString();
  }

  /** The names of all variables of the loops <code>expr for i in 1:n</code> in an expression. */
  static Set<String> iteratorNames(String expression) {
    Set<String> names = new HashSet<>();
    iterators(scan(expression)).values().forEach(names::addAll);
    return names;
  }

  /**
   * The names of the variables of <code>expr for i in 1:n</code> which are known at a token, by its
   * position. They belong to <code>expr</code> and to their declaration, but not to the ranges.
   */
  private static Map<Integer, Set<String>> iterators(List<Token> tokens) {
    Map<Integer, Set<String>> iterators = new HashMap<>();
    for (int i = 0; i < tokens.size(); i++) {
      if (!tokens.get(i).is("for")) {
        continue;
      }
      Set<String> names = new HashSet<>();
      int open = 0;
      for (int k = i + 1; k + 1 < tokens.size() && open >= 0; k++) {
        open += bracket(tokens.get(k));
        boolean isFirst = tokens.get(k - 1).is("for") || tokens.get(k - 1).is(",");
        if (open == 0 && isFirst && tokens.get(k + 1).is("in")) {
          names.add(tokens.get(k).text());
          iterators.computeIfAbsent(k, x -> new HashSet<>()).add(tokens.get(k).text());
        }
      }
      open = 0;
      for (int k = i - 1; k >= 0; k--) {
        open += bracket(tokens.get(k));
        if (open > 0 || open == 0 && tokens.get(k).is(",")) {
          break;
        }
        iterators.computeIfAbsent(k, x -> new HashSet<>()).addAll(names);
      }
    }
    return iterators;
  }

  /** <code>1</code> for an opening bracket, <code>-1</code> for a closing one, otherwise zero. */
  private static int bracket(Token token) {
    return token.is("(") || token.is("[") || token.is("{") ? 1
        : token.is(")") || token.is("]") || token.is("}") ? -1 : 0;
  }

  /** Whether a function belongs to the language. */
  static boolean isPredefined(String function) {
    return ModelicaNames.isReserved(function) || ModelicaArrays.FUNCTIONS.contains(function);
  }

  /**
   * Split the header <code>i in 1:n, j in 1:m</code> of a loop into the texts <code>i in 1:n</code>
   * and <code>j in 1:m</code>.
   */
  static List<String> loops(String header) {
    List<String> loops = new ArrayList<>();
    int open = 0;
    int start = 0;
    for (Token token : scan(header)) {
      open += bracket(token);
      if (token.kind() == Kind.END || open == 0 && token.is(",")) {
        loops.add(header.substring(start, token.start()));
        start = token.end();
      }
    }
    return loops;
  }

  /** The name of the variable in <code>i in 1:n</code>. */
  static String loopVariable(String loop) {
    return scan(loop).get(0).text();
  }

  private static SystemModel withSource(SystemModel model, String source) {
    return model.isParsed() ? new SystemModel.Parts(model).build(source)
        : SystemModel.unparsed(model.name(), model.specialization(), model.classes(),
            model.variation(), source, false);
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

  /**
   * A letter for the names which are made for the elements of a model, so that they differ from all
   * the names in source code. It belongs to the private use area of Unicode.
   */
  static final char INTERNAL_LETTER = '\uE000';

  private static boolean isLetter(char c) {
    return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == INTERNAL_LETTER;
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
    return classDefinition(within, position, false, false);
  }

  /** @param element the position of the first token of the element, where the class may start later */
  private SystemModel classDefinition(String within, int element, boolean isRedeclared,
      boolean isReplaceable) {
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
    // only the standard library itself has this name
    String simpleName = within.isEmpty() && depth == 0 && kind.equals("package")
        && accept("Modelica") ? "Modelica" : identifier();
    SystemModel.Parts parts =
        new SystemModel.Parts(within.isEmpty() ? simpleName : within + "." + simpleName);
    if (depth >= MAX_DEPTH) {
      throw new ArgumentTypeException("this Modelica code is nested too deeply");
    }
    boolean isOperatorRecord = isOperator && kind.equals("record");
    if (kind.equals("operator") || isOperator && !isOperatorRecord) {
      operators.add(parts.name);
    }
    if (isExtended) {
      parts.extendsModels.add(new Extension(SystemModel.INHERITED + simpleName, modifiers()));
    }
    boolean isRead = !isOperator || isOperatorRecord;
    int outerDepth = depth++;
    parts.specialization = kind;
    if (operators.contains(parts.name)) {
      skipClass(simpleName);
      isRead = false;
    } else if (accept("=")) {
      isRead &= shortDefinition(parts);
    } else {
      isRead &= model(parts, simpleName);
      // the operators of the complex numbers are the only ones which are known
      isRead &= parts.name.equals(ModelicaComplex.NAME)
          || parts.classes.stream().noneMatch(c -> operators.contains(c.name()));
    }
    depth = outerDepth;
    parts.prefixes.addAll(prefixes);
    String text = sourceOf(within, first);
    int end = tokens.get(position - 1).end();
    parts.variation = new Variation(isRedeclared, isReplaceable, constraint());
    int constraint = tokens.get(position - 1).end();
    if (parts.variation.constraint() != null) {
      text = text.stripTrailing() + ";\n";
      comment();
    }
    expect(";");
    int last = tokens.get(position - 1).end();
    classPositions.put(parts.name, new ClassPosition(tokens.get(element).start(),
        tokens.get(first).start(), parts.variation.constraint() == null ? last : end,
        parts.variation.constraint() == null ? last : constraint, last,
        bodies.getOrDefault(parts.name, -1)));
    return isRead ? parts.build(text)
        : SystemModel.unparsed(parts.name, kind, parts.classes, parts.variation, text, false);
  }

  /** Read the type and its modifiers after <code>constrainedby</code>, <code>null</code> without one. */
  private String constraint() {
    if (!accept("constrainedby")) {
      return null;
    }
    int first = position;
    typeName();
    modifiers();
    return text(first);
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
    buf.append(source, copied, tokens.get(position - 1).end());
    return buf.append(peek().is(";") ? ";\n" : "\n").toString();
  }

  /** Go to the semicolon at the end of a class. */
  private void skipClass(String simpleName) {
    if (peek().is("=")) {
      while (!peek().is(";") && !peek().is("constrainedby")) {
        if (next().kind() == Kind.END) {
          isTruncated = true;
          throw unexpected();
        }
      }
      return;
    }
    position = endOf(simpleName);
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
   * The class <code>A = B(x = 1)</code>, which is one that extends <code>B</code>, or an enumeration.
   *
   * @return whether it could be read
   */
  private boolean shortDefinition(SystemModel.Parts model) {
    int first = position - 1;
    int outerDepth = depth;
    try {
      if (accept(SystemModel.ENUMERATION)) {
        model.extendsModels.add(new Extension(SystemModel.ENUMERATION, Map.of()));
        literals(model);
      } else {
        String prefix = peek().is("input") || peek().is("output") ? next().text() : "";
        String base = typeName();
        String size = size();
        model.extendsModels
            .add(new Extension(prefix, base, size.isEmpty() ? null : size, modifiers()));
      }
      if (peek().kind() == Kind.STRING) {
        model.description = unquote(next().text());
      }
      comment();
      if (!peek().is(";") && !peek().is("constrainedby")) {
        throw unexpected();
      }
      return true;
    } catch (ArgumentTypeException unsupported) {
      depth = outerDepth;
      position = first;
      skipClass("");
      return false;
    }
  }

  /** Read the names of an enumeration, which are constants with the numbers from one on. */
  private void literals(SystemModel.Parts model) {
    expect("(");
    do {
      String name = identifier();
      comment();
      model.parameters.add(new Declaration("constant", "Integer", name, Map.of(),
          Integer.toString(model.parameters.size() + 1)));
    } while (accept(","));
    expect(")");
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
    bodies.put(model.name, tokens.get(position - 1).end());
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
    return isRead;
  }

  private boolean isEnd(String simpleName) {
    return peek().is("end") && tokens.get(position + 1).text().equals(simpleName);
  }

  /** The parts of a class. */
  private enum Section {
    PUBLIC, PROTECTED, EQUATION, INITIAL_EQUATION, ALGORITHM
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
    boolean isInitial = accept("initial");
    if (accept("algorithm")) {
      model.algorithms.add(new Algorithm(isInitial, new ArrayList<>()));
      return Section.ALGORITHM;
    }
    if (isInitial) {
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
    } else if (section == Section.ALGORITHM) {
      model.algorithms.get(model.algorithms.size() - 1).statements().add(statement());
    } else if (accept("extends")) {
      String base = typeName();
      model.extendsModels.add(new Extension(base, modifiers()));
      comment();
      expect(";");
    } else if (accept("import")) {
      importNames(model, simpleName);
    } else {
      int first = position;
      boolean isRedeclared = accept("redeclare");
      boolean isFinal = !isClass() && accept("final");
      String scoping = peek().is("inner") || peek().is("outer") ? next().text() : "";
      if (scoping.equals("inner") && accept("outer")) {
        scoping = SystemModel.INNER_OUTER;
      }
      boolean isReplaceable = accept("replaceable");
      if (isClass() && scoping.isEmpty()) {
        model.classes.add(classDefinition(model.name, first, isRedeclared, isReplaceable));
      } else {
        declaration(model, section == Section.PROTECTED, isRedeclared, isFinal, scoping,
            isReplaceable);
      }
    }
    return section;
  }

  /** Go to the token after an element which can't be read. */
  private void skipElement(SystemModel.Parts model, String simpleName) {
    int first = position;
    boolean isRedeclared = false;
    boolean isReplaceable = false;
    while (List.of("replaceable", "redeclare", "inner", "outer", "final").contains(peek().text())) {
      String word = next().text();
      isRedeclared |= word.equals("redeclare");
      isReplaceable |= word.equals("replaceable");
    }
    if (position > first && isClass()) {
      try {
        model.classes.add(classDefinition(model.name, first, isRedeclared, isReplaceable));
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
  private void importNames(SystemModel.Parts model, String simpleName) {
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
      if (peek().is(".*")) {
        model.imports.add(text(first) + next().text());
        comment();
        expect(";");
        return;
      }
      if (imported.isEmpty()) {
        imported.put(tokens.get(position - 1).text(), text(first));
      }
    }
    comment();
    expect(";");
    imported.forEach((alias, name) -> model.imports.add(alias + " = " + name));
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
    Map<String, List<int[]>> hidden = hiddenNames(imported.keySet(), end);
    List<Token> changed = new ArrayList<>(tokens.subList(0, position));
    for (int i = position; i < tokens.size(); i++) {
      Token token = tokens.get(i);
      Token previous = tokens.get(Math.max(0, i - 1));
      String fullName = i < end && token.kind() == Kind.NAME && !previous.is(".")
          && !previous.is("end") && !previous.is("import") ? imported.get(token.text()) : null;
      int k = i;
      if (fullName == null || tokens.get(i + 1).is("=")
          && (previous.is("(") || previous.is(","))
          || hidden.getOrDefault(token.text(), List.of()).stream()
              .anyMatch(range -> range[0] <= k && k < range[1])) {
        changed.add(token);
        continue;
      }
      String[] names = fullName.split("\\.");
      for (int n = 0; n < names.length; n++) {
        if (n > 0) {
          changed.add(new Token(Kind.SYMBOL, ".", token.start(), token.end()));
        }
        changed.add(new Token(Kind.NAME, names[n], token.start(), token.end()));
      }
    }
    tokens = changed;
  }

  /**
   * The parts of the source code in which an imported name means something else: the classes with an
   * element of their own which has this name.
   *
   * @param end the end of the class which imports the names
   * @return the first token of each class and the one after it
   * @throws ArgumentTypeException if the class itself has such an element
   */
  private Map<String, List<int[]>> hiddenNames(Set<String> imported, int end) {
    Map<String, List<int[]>> hidden = new HashMap<>();
    for (int i = position; i < Math.min(end, tokens.size()); i++) {
      Token token = tokens.get(i);
      Token previous = tokens.get(Math.max(0, i - 1));
      boolean isElement = token.kind() == Kind.NAME && imported.contains(token.text())
          && (CLASSES.contains(previous.text()) || previous.is("]") || previous.kind() == Kind.NAME
              && !ModelicaNames.isKeyword(previous.text()) && !isClassName(i - 1));
      if (isElement) {
        int[] range = classAround(CLASSES.contains(previous.text()) ? i - 1 : i);
        if (range == null) {
          throw new ArgumentTypeException("this name is imported: " + token.text());
        }
        hidden.computeIfAbsent(token.text(), x -> new ArrayList<>()).add(range);
      }
    }
    return hidden;
  }

  /** The class around a token which starts at the current one or later, or <code>null</code>. */
  private int[] classAround(int i) {
    for (int k = i - 1; k >= position; k--) {
      if (CLASSES.contains(tokens.get(k).text()) && tokens.get(k + 1).kind() == Kind.NAME
          && (k == 0 || !tokens.get(k - 1).is("end")) && !tokens.get(k + 2).is("=")) {
        String name = tokens.get(tokens.get(k + 1).is("extends") ? k + 2 : k + 1).text();
        for (int last = k; last + 1 < tokens.size(); last++) {
          if (tokens.get(last).is("end") && tokens.get(last + 1).text().equals(name)) {
            if (last > i) {
              return new int[] {k, last + 2};
            }
            break;
          }
        }
      }
    }
    return null;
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
    // the name is looked up from the outermost level
    accept(".");
    int first = position;
    do {
      if (!accept("Modelica")) {
        identifier();
      }
    } while (accept("."));
    return text(first);
  }

  private void declaration(SystemModel.Parts model, boolean isProtected, boolean isRedeclared,
      boolean isFinal, String scoping, boolean isReplaceable) {
    if (peek().is("inner") || peek().is("outer")) {
      throw unexpected();
    }
    String prefix = prefix();
    String type = typeName();
    // Real[3] x[2] is the array x[2, 3]
    String typeSize = size();
    do {
      String name = identifier();
      String size = size();
      if (!size.isEmpty() || !typeSize.isEmpty()) {
        name += "[" + size + (size.isEmpty() || typeSize.isEmpty() ? "" : ", ") + typeSize + "]";
      }
      Map<String, String> modifiers = modifiers();
      boolean isInFunction = model.specialization.equals("function");
      String value = accept("=") || isInFunction && accept(":=") ? expressionText() : null;
      String condition = accept("if") ? expressionText() : null;
      comment();
      Declaration declaration = new Declaration(isProtected, isFinal, scoping, prefix, type, name,
          modifiers, value, condition,
          isRedeclared || isReplaceable
              ? new Variation(isRedeclared, isReplaceable, laterConstraint()) : Variation.NONE);
      if (SystemModel.isOrdered(model.specialization)) {
        model.variables.add(declaration);
      } else if (prefix.equals("parameter") || prefix.equals("constant")) {
        model.parameters.add(declaration);
      } else if (SystemModel.isVariableType(type)) {
        model.variables.add(declaration);
      } else {
        model.components.add(declaration);
      }
    } while (accept(","));
    constraint();
    comment();
    expect(";");
  }

  /** The {@link #constraint()} at the end of the declaration, of which another name may follow. */
  private String laterConstraint() {
    int first = position;
    int open = 0;
    while (open > 0 || !peek().is(";") && !peek().is("constrainedby")) {
      if (peek().kind() == Kind.END) {
        throw unexpected();
      }
      open += bracket(next());
    }
    String constraint = constraint();
    position = first;
    return constraint;
  }

  private String prefix() {
    return List.of("parameter", "constant", "discrete", "input", "output", "flow", "stream")
        .contains(peek().text()) ? next().text() : "";
  }

  /**
   * The new declaration of an element or class in a modifier.
   *
   * @param kind the kind of a class, whose base has the type, prefix, size and modifiers of the
   *        declaration; the empty string for an element
   * @param declaration its variation says whether the new class or element is replaceable, too
   */
  record Redeclaration(String kind, Declaration declaration) {
    String toModelica() {
      String text = declaration.toModelica();
      if (kind.isEmpty()) {
        return text.substring(0, text.length() - 1);
      }
      return (declaration.variation().isReplaceable() ? "replaceable " : "") + kind + " "
          + declaration.baseName() + " = "
          + (declaration.prefix().isEmpty() ? "" : declaration.prefix() + " ") + declaration.type()
          + (declaration.size() == null ? "" : "[" + declaration.size() + "]")
          + (declaration.modifiers().isEmpty() ? ""
              : SystemModel.argumentList(declaration.modifiers()))
          + declaration.variation().suffix();
    }
  }

  static Redeclaration parseRedeclaration(String source) {
    ModelicaParser parser = ofSyntax(source);
    Redeclaration result = parser.redeclaration(parser.accept("replaceable"));
    if (parser.peek().kind() != Kind.END) {
      throw parser.unexpected();
    }
    return result;
  }

  /** Read what follows after <code>redeclare replaceable</code> in a modifier. */
  private Redeclaration redeclaration(boolean isReplaceable) {
    if (isClass()) {
      while (CLASS_PREFIXES.contains(peek().text())) {
        next();
      }
      String kind = next().text();
      String name = identifier();
      expect("=");
      String prefix = prefix();
      String type = typeName();
      String size = size();
      return redeclaration(kind, prefix, type, size.isEmpty() ? name : name + "[" + size + "]",
          modifiers(), null, isReplaceable);
    }
    String prefix = prefix();
    String type = typeName();
    String typeSize = size();
    String name = identifier();
    String size = Stream.of(size(), typeSize).filter(s -> !s.isEmpty())
        .collect(Collectors.joining(", "));
    Map<String, String> modifiers = modifiers();
    return redeclaration("", prefix, type, size.isEmpty() ? name : name + "[" + size + "]",
        modifiers, accept("=") ? expressionText() : null, isReplaceable);
  }

  /** Read the end of a redeclaration, which may have a constraint. */
  private Redeclaration redeclaration(String kind, String prefix, String type, String name,
      Map<String, String> modifiers, String value, boolean isReplaceable) {
    comment();
    String constraint = constraint();
    comment();
    return new Redeclaration(kind, new Declaration(false, false, "", prefix, type, name, modifiers,
        value, null, new Variation(false, isReplaceable, constraint)));
  }

  /** The type and the modifiers in the text of a constraint. */
  static Extension parseConstraint(String source) {
    ModelicaParser parser = ofSyntax(source);
    return new Extension(parser.typeName(), parser.modifiers());
  }

  /** The text of the size of an array without the brackets, or the empty string. */
  private String size() {
    int first = position + 1;
    subscripts();
    if (position < first) {
      return "";
    }
    int last = position--;
    String size = text(first);
    position = last;
    return size;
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
        boolean isEach = false;
        boolean isRedeclared = false;
        boolean isReplaceable = false;
        while (List.of("final", "each", "redeclare", "replaceable").contains(peek().text())) {
          String word = next().text();
          isEach |= word.equals("each");
          isReplaceable |= word.equals("replaceable");
          isRedeclared |= word.equals("redeclare") || isReplaceable;
        }
        if (isRedeclared) {
          Redeclaration element = redeclaration(isReplaceable);
          modifiers.put(scope + SystemModel.REDECLARE + element.declaration().baseName(),
              element.toModelica());
          continue;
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
        Map<String, String> parts = new LinkedHashMap<>();
        modifiers(parts, attributeName + ".");
        if (!hasParts || peek().is("=")) {
          expect("=");
          parts.put(attributeName, expressionText());
        }
        for (Map.Entry<String, String> part : parts.entrySet()) {
          String value = part.getValue();
          modifiers.put(part.getKey(),
              isEach && !value.startsWith(Declaration.EACH) ? Declaration.EACH + value : value);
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

  /** The equations of a class, a loop or a branch while they are read. */
  private record Body(List<Equation> equations, List<Connection> connections,
      List<Block> blocks, List<Event> events) {
    Body() {
      this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    Part part(String header) {
      return new Part(header, equations, connections, blocks, events);
    }
  }

  private void equation(SystemModel.Parts model, boolean initial) {
    equation(new Body(initial ? model.initialEquations : model.equations, model.connections,
        model.blocks, model.events), initial);
  }

  private void equation(Body body, boolean initial) {
    if (!initial && accept("connect")) {
      expect("(");
      String from = componentReference();
      expect(",");
      body.connections().add(new Connection(from, componentReference()));
      expect(")");
    } else if (!initial && accept("when")) {
      event(body);
    } else {
      block(body, initial);
    }
  }

  /** Read an equation which may also be in a <code>when</code> equation. */
  private void block(Body body, boolean initial) {
    if (accept("for")) {
      String header = header("loop");
      Body loop = body(initial);
      expect("end");
      expect("for");
      body.blocks().add(new Block(BlockKind.FOR, initial, List.of(loop.part(header))));
    } else if (accept("if")) {
      choice(body, initial);
    } else if (accept("assert")) {
      body.blocks()
          .add(new Block(BlockKind.ASSERT, initial, List.of(new Part(argumentsText()))));
    } else if (isCall()) {
      body.blocks()
          .add(new Block(BlockKind.CALL, initial, List.of(new Part(expressionText()))));
    } else {
      body.equations().add(simpleEquation());
    }
  }

  /** Whether the next equation or statement is the call of a function whose value isn't used. */
  private boolean isCall() {
    int i = position;
    while (tokens.get(i).kind() == Kind.NAME && tokens.get(i + 1).is(".")) {
      i += 2;
    }
    if (tokens.get(i).kind() != Kind.NAME || !tokens.get(i + 1).is("(")
        || ModelicaNames.isReserved(tokens.get(i).text()) && i == position) {
      return false;
    }
    int open = 0;
    do {
      open += bracket(tokens.get(++i));
    } while (open > 0 && tokens.get(i).kind() != Kind.END);
    Token next = tokens.get(Math.min(i + 1, tokens.size() - 1));
    return next.is(";") || next.is("annotation") || next.kind() == Kind.STRING;
  }

  /** Read the equations up to the end of a loop or a branch. */
  private Body body(boolean initial) {
    enter();
    Body body = new Body();
    while (!peek().is("elseif") && !peek().is("else") && !peek().is("end")) {
      equation(body, initial);
      comment();
      expect(";");
    }
    depth--;
    return body;
  }

  /** The ranges of a loop up to a keyword. */
  private String header(String end) {
    int first = position;
    do {
      identifier();
      expect("in");
      expression();
    } while (accept(","));
    String header = text(first);
    expect(end);
    return header;
  }

  private String argumentsText() {
    expect("(");
    int first = position;
    do {
      if (peek().kind() == Kind.NAME && tokens.get(position + 1).is("=")) {
        position += 2;
      }
      expression();
    } while (accept(","));
    String text = text(first);
    expect(")");
    return text;
  }

  /** Read an <code>if</code> equation. */
  private void choice(Body body, boolean initial) {
    List<String> conditions = new ArrayList<>();
    List<Body> branches = new ArrayList<>();
    boolean isLast = false;
    while (!accept("end")) {
      if (!isLast) {
        conditions.add(expressionText());
        expect("then");
      }
      branches.add(body(initial));
      if (!isLast && !accept("elseif")) {
        isLast = accept("else");
      }
    }
    expect("if");
    List<Part> parts = new ArrayList<>();
    for (int i = 0; i < branches.size(); i++) {
      parts.add(branches.get(i).part(i < conditions.size() ? conditions.get(i) : null));
    }
    Block block = new Block(BlockKind.IF, initial, parts);
    if (isJoinable(block) && hasSameTargets(block)) {
      body.equations().addAll(joined(block));
    } else {
      body.blocks().add(block);
    }
  }

  /**
   * Whether an <code>if</code> equation has an <code>else</code> and the same number of equations in
   * each of its branches, and nothing else.
   */
  static boolean isJoinable(Block block) {
    List<Part> parts = block.parts();
    int count = parts.get(0).equations().size();
    return block.kind() == BlockKind.IF && parts.get(parts.size() - 1).header() == null
        && parts.stream().allMatch(branch -> branch.blocks().isEmpty()
            && branch.connections().isEmpty() && branch.events().isEmpty()
            && branch.equations().size() == count);
  }

  /** Whether the branches have the same left-hand sides, each of which has a single value. */
  private static boolean hasSameTargets(Block block) {
    List<String> first = targets(block.parts().get(0));
    return first.stream().allMatch(lhs -> parseTargets(lhs) == null)
        && block.parts().stream().allMatch(part -> targets(part).equals(first));
  }

  private static List<String> targets(Part part) {
    return part.equations().stream().map(Equation::lhs).sorted().toList();
  }

  /**
   * The equations of an <code>if</code> equation as equations which hold at any time. The equations
   * of the branches with the same left-hand side belong together; the other ones, which have to be
   * equations between numbers, are written as
   * <code>0 = if c then lhs1 - rhs1 else lhs2 - rhs2</code>.
   *
   * @param block a {@link #isJoinable joinable} one
   */
  static List<Equation> joined(Block block) {
    List<String> conditions =
        block.parts().stream().map(Part::header).filter(header -> header != null).toList();
    List<Equation> result = new ArrayList<>();
    List<List<Equation>> rest = new ArrayList<>();
    block.parts().forEach(part -> rest.add(new ArrayList<>(part.equations())));
    for (Equation equation : block.parts().get(0).equations()) {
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
    int first = position;
    if (!isList()) {
      expression();
    }
    String lhs = text(first);
    expect("=");
    return new Equation(lhs, expressionText());
  }

  /** Read <code>(a, , b)</code> before an equals sign. */
  private boolean isList() {
    int first = position;
    int commas = 0;
    if (accept("(")) {
      while (accept(",")) {
        commas++;
      }
      while (!peek().is(")") && peek().kind() != Kind.END) {
        expression();
        while (accept(",")) {
          commas++;
        }
      }
      if (commas > 0 && accept(")") && peek().is("=")) {
        return true;
      }
    }
    position = first;
    return false;
  }

  private void event(Body model) {
    List<Branch> branches = new ArrayList<>();
    do {
      String condition = expressionText();
      expect("then");
      Body body = new Body();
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
          terminate = expressionText();
          expect(")");
        } else {
          block(body, false);
        }
        comment();
        expect(";");
      }
      branches.add(new Branch(condition, body.equations(), reinits, terminate, body.blocks()));
    } while (accept("elsewhen"));
    expect("end");
    expect("when");
    model.events().add(new Event(branches));
  }

  /** Read a statement of an algorithm with the semicolon after it. */
  private Statement statement() {
    enter();
    List<String> targets = new ArrayList<>();
    String value = null;
    List<StatementBranch> branches = new ArrayList<>();
    StatementKind kind;
    if (accept("if")) {
      kind = StatementKind.IF;
      branches(branches, "then", "elseif", "if");
    } else if (accept("when")) {
      kind = StatementKind.WHEN;
      branches(branches, "then", "elsewhen", "when");
    } else if (accept("while")) {
      kind = StatementKind.WHILE;
      branches(branches, "loop", "", "while");
    } else if (accept("for")) {
      kind = StatementKind.FOR;
      String header = header("loop");
      branches.add(new StatementBranch(header, statements()));
      expect("end");
      expect("for");
    } else if (accept("return")) {
      kind = StatementKind.RETURN;
    } else if (accept("break")) {
      kind = StatementKind.BREAK;
    } else if (accept("assert")) {
      kind = StatementKind.ASSERT;
      value = argumentsText();
    } else if (isCall()) {
      kind = StatementKind.CALL;
      value = expressionText();
    } else {
      kind = StatementKind.ASSIGN;
      if (accept("(")) {
        do {
          targets.add(peek().is(",") || peek().is(")") ? "" : componentReference());
        } while (accept(","));
        expect(")");
      } else {
        targets.add(componentReference());
      }
      expect(":=");
      value = expressionText();
    }
    comment();
    expect(";");
    depth--;
    return new Statement(kind, targets, value, branches);
  }

  private void branches(List<StatementBranch> branches, String start, String next, String end) {
    do {
      String condition = expressionText();
      expect(start);
      branches.add(new StatementBranch(condition, statements()));
    } while (!next.isEmpty() && accept(next));
    if (end.equals("if") && accept("else")) {
      branches.add(new StatementBranch(null, statements()));
    }
    expect("end");
    expect(end);
  }

  private List<Statement> statements() {
    List<Statement> statements = new ArrayList<>();
    while (!List.of("elseif", "else", "elsewhen", "end").contains(peek().text())) {
      statements.add(statement());
    }
    return statements;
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
      int outer = lastSubscript;
      lastSubscript = 0;
      do {
        if (!accept(":")) {
          expression();
        }
      } while (accept(","));
      expect("]");
      lastSubscript = outer;
    }
  }

  // ---------------------------------------------------------------------------- expressions

  private String expressionText() {
    int first = position;
    expression();
    return text(first);
  }

  private void enter() {
    if (++depth > MAX_DEPTH) {
      throw new ArgumentTypeException("this Modelica code is nested too deeply");
    }
  }

  /** Whether only the syntax is checked at the moment. */
  private boolean isSkipping() {
    return isSyntaxOnly || skipped > 0;
  }

  /** Read an expression, or a range of numbers <code>1:n</code>. */
  private IExpr expression() {
    enter();
    IExpr result = peek().is("if") ? conditional() : or();
    if (accept(":")) {
      IExpr second = or();
      result = accept(":") ? range(result, second, or()) : range(result, F.C1, second);
    }
    depth--;
    return result;
  }

  private IExpr range(IExpr from, IExpr step, IExpr to) {
    return isSkipping() ? S.None
        : ModelicaArrays.range(names.known(from), names.known(step), names.known(to));
  }

  private IExpr conditional() {
    int first = position;
    int outerDepth = depth;
    int outerSkipped = skipped;
    Map<String, IExpr> outerIterators = iterators;
    List<IExpr> open = new ArrayList<>();
    try {
      return conditional(false, open);
    } catch (ArgumentTypeException notReadable) {
      // a branch may only make sense for some values of the parameters in its condition
      if (open.stream().noneMatch(condition -> decideKnown(condition) != null)) {
        throw notReadable;
      }
      position = first;
      depth = outerDepth;
      skipped = outerSkipped;
      iterators = outerIterators;
      return conditional(true, open);
    }
  }

  /**
   * @param isKnown whether to use the values of the parameters in the conditions
   * @param open gets the conditions which aren't decided
   */
  private IExpr conditional(boolean isKnown, List<IExpr> open) {
    expect("if");
    IASTAppendable cases = F.ListAlloc();
    IExpr otherwise = null;
    do {
      IExpr condition = expression();
      Boolean isTrue = isSkipping() ? null : decide(condition);
      if (isTrue == null && !isSkipping()) {
        isTrue = isKnown ? decideKnown(condition) : null;
        open.add(condition);
      }
      expect("then");
      boolean isNeeded = otherwise == null && isTrue != Boolean.FALSE;
      skipped += isNeeded ? 0 : 1;
      IExpr value = branch(isTrue == null || !cases.isEmpty());
      skipped -= isNeeded ? 0 : 1;
      if (isNeeded && isTrue == Boolean.TRUE) {
        otherwise = value;
      } else if (isNeeded) {
        cases.append(F.List(value, condition));
      }
    } while (accept("elseif"));
    expect("else");
    boolean isNeeded = otherwise == null;
    skipped += isNeeded ? 0 : 1;
    IExpr value = branch(!cases.isEmpty());
    skipped -= isNeeded ? 0 : 1;
    return isSkipping() ? S.None : ModelicaArrays.choice(cases, isNeeded ? value : otherwise);
  }

  /** Read the value of a branch, whose condition may be unknown. */
  private IExpr branch(boolean isOpen) {
    names.branch(isOpen ? 1 : 0);
    try {
      return expression();
    } finally {
      names.branch(isOpen ? -1 : 0);
    }
  }

  private Boolean decide(IExpr condition) {
    return condition.isTrue() ? Boolean.TRUE
        : condition.isFalse() ? Boolean.FALSE : names.decide(condition);
  }

  /** Decide a condition by the values of its parameters, <code>null</code> if it may change. */
  private Boolean decideKnown(IExpr condition) {
    try {
      IExpr value = names.known(condition);
      return value.isTrue() ? Boolean.TRUE : value.isFalse() ? Boolean.FALSE : null;
    } catch (ArgumentTypeException mayChange) {
      return null;
    }
  }

  private IExpr or() {
    return junction(S.Or, "or", true);
  }

  private IExpr and() {
    return junction(S.And, "and", false);
  }

  /**
   * Read the operands of <code>or</code> or <code>and</code>. What follows an operand which decides
   * the value isn't evaluated, as in <code>i > 1 and x[i - 1] > 0</code>.
   */
  private IExpr junction(IExpr head, String operator, boolean decisive) {
    // flat, so that a long expression isn't a deep one
    IASTAppendable result = F.ast(head);
    boolean isDecided = false;
    do {
      skipped += isDecided ? 1 : 0;
      IExpr operand = decisive ? and() : not();
      skipped -= isDecided ? 1 : 0;
      if (!isDecided) {
        result.append(operand);
        isDecided = !isSkipping() && peek().is(operator)
            && Boolean.valueOf(decisive).equals(decide(operand));
      }
    } while (accept(operator));
    return result.isAST1() ? result.arg1() : result;
  }

  private IExpr not() {
    return accept("not") ? ModelicaArrays.map(relation(), F::Not) : relation();
  }

  private IExpr relation() {
    IExpr lhs = sum();
    IExpr relation = peek().kind() == Kind.SYMBOL ? RELATIONS.get(peek().text()) : null;
    if (relation == null) {
      return lhs;
    }
    next();
    IExpr rhs = sum();
    if (ModelicaComplex.isComplex(lhs) || ModelicaComplex.isComplex(rhs)) {
      if (!relation.equals(S.Equal) && !relation.equals(S.Unequal)) {
        throw new ArgumentTypeException("complex numbers have no order");
      }
      return ModelicaComplex.compare(lhs, rhs, relation.equals(S.Equal));
    }
    return F.binaryAST2(relation, lhs, rhs);
  }

  private IExpr sum() {
    boolean negative = accept("-");
    if (!negative) {
      accept("+");
    }
    List<IExpr> terms = new ArrayList<>();
    List<String> operators = new ArrayList<>();
    terms.add(term(negative));
    while (peek().is("+") || peek().is("-") || peek().is(".+") || peek().is(".-")) {
      String operator = next().text();
      operators.add(operator);
      terms.add(term(operator.endsWith("-")));
    }
    if (terms.size() == 1) {
      return terms.get(0);
    }
    if (terms.stream().noneMatch(x -> x.isList() || ModelicaComplex.isComplex(x))) {
      IASTAppendable result = F.PlusAlloc(terms.size());
      terms.forEach(result::append);
      return result;
    }
    IExpr sum = terms.get(0);
    for (int i = 1; i < terms.size(); i++) {
      // a scalar is only added to an array by .+
      sum = operators.get(i - 1).startsWith(".")
          ? ModelicaArrays.map(sum, terms.get(i), ModelicaComplex::plus)
          : ModelicaArrays.plus(sum, terms.get(i));
    }
    return sum;
  }

  private IExpr term(boolean isNegated) {
    IExpr term = term();
    return isNegated ? ModelicaArrays.map(term, ModelicaComplex::negate) : term;
  }

  private IExpr term() {
    IExpr result = factor();
    IASTAppendable product = null;
    while (peek().is("*") || peek().is("/") || peek().is(".*") || peek().is("./")) {
      String operator = next().text();
      IExpr factor = factor();
      if (operator.endsWith("/")) {
        if (factor.isList() && !operator.startsWith(".")) {
          throw new ArgumentTypeException("only ./ divides by an array");
        }
        factor = ModelicaArrays.map(factor, ModelicaComplex::inverse);
      }
      if (result.isList() || factor.isList()) {
        result = operator.startsWith(".")
            ? ModelicaArrays.map(result, factor, ModelicaComplex::times)
            : ModelicaArrays.multiply(result, factor);
        product = null;
      } else if (ModelicaComplex.isComplex(result) || ModelicaComplex.isComplex(factor)) {
        result = ModelicaComplex.times(result, factor);
        product = null;
      } else if (product == null) {
        product = F.TimesAlloc(4);
        product.append(result);
        product.append(factor);
        result = product;
      } else {
        product.append(factor);
      }
    }
    return result;
  }

  private IExpr factor() {
    IExpr base = operand();
    if (accept(".^")) {
      return ModelicaArrays.map(base, operand(), ModelicaComplex::power);
    }
    if (!accept("^")) {
      return base;
    }
    IExpr exponent = operand();
    return base.isList() ? ModelicaArrays.power(base, integer(exponent))
        : ModelicaComplex.power(base, exponent);
  }

  private int integer(IExpr expr) {
    if (isSkipping()) {
      return 0;
    }
    int value = names.known(expr).toIntDefault();
    if (F.isNotPresent(value)) {
      throw new ArgumentTypeException("not a number which is known before the simulation: " + expr);
    }
    return value;
  }

  /** The size of an array, which may be an enumeration with an element for each of its names. */
  private int extent() {
    IExpr size = expression();
    return size.isList() ? size.argSize() : integer(size);
  }

  /** The sizes of the arrays aren't known while only the syntax is checked. */
  private IExpr operand() {
    IExpr value = primary();
    return isSkipping() && value.isList() ? S.None : value;
  }

  private IExpr primary() {
    if (peek().is(".") && tokens.get(position + 1).kind() == Kind.NAME) {
      // the name is looked up from the outermost level
      next();
    }
    Token token = peek();
    if (lastSubscript >= 0 && accept("end")) {
      return F.ZZ(lastSubscript);
    }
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
      if (isSyntaxOnly && peek().is(",")) {
        // the left-hand side of (a, b) = f(x)
        while (accept(",")) {
          if (!peek().is(",") && !peek().is(")")) {
            expression();
          }
        }
      }
      expect(")");
      return result;
    }
    if (accept("{")) {
      IExpr result = isReduction() ? reduction() : elements();
      expect("}");
      return result;
    }
    if (accept("[")) {
      IASTAppendable rows = F.ListAlloc();
      do {
        rows.append(elements());
      } while (accept(";"));
      expect("]");
      return isSkipping() ? S.None : ModelicaArrays.matrix(rows);
    }
    throw unexpected();
  }

  /** Whether the current bracket contains <code>expr for i in range</code>. */
  private boolean isReduction() {
    int open = 0;
    for (int i = position; i < tokens.size() - 1; i++) {
      Token token = tokens.get(i);
      if (token.is("(") || token.is("[") || token.is("{")) {
        open++;
      } else if (token.is(")") || token.is("]") || token.is("}")) {
        if (open-- == 0) {
          return false;
        }
      } else if (open == 0 && (token.is(",") || token.is(";"))) {
        return false;
      } else if (open == 0 && token.is("for")) {
        return true;
      }
    }
    return false;
  }

  /** The list of the values of <code>expr for i in 1:n, j in 1:m</code>, the last one outside. */
  private IExpr reduction() {
    int body = position;
    skipped++;
    expression();
    skipped--;
    expect("for");
    List<String> variables = new ArrayList<>();
    List<IExpr> ranges = new ArrayList<>();
    do {
      variables.add(identifier());
      expect("in");
      ranges.add(expression());
    } while (accept(","));
    if (isSkipping()) {
      return S.None;
    }
    int end = position;
    Map<String, IExpr> outer = iterators;
    iterators = new HashMap<>(outer);
    IExpr result = reduction(body, variables, ranges, variables.size() - 1);
    iterators = outer;
    position = end;
    return result;
  }

  private IExpr reduction(int body, List<String> variables, List<IExpr> ranges, int index) {
    if (index < 0) {
      EvalEngine.get().checkTimeLimit();
      position = body;
      return expression();
    }
    if (!ranges.get(index).isList()) {
      throw new ArgumentTypeException("not the values of " + variables.get(index));
    }
    IASTAppendable list = F.ListAlloc();
    for (IExpr value : (IAST) ranges.get(index)) {
      iterators.put(variables.get(index), value);
      list.append(reduction(body, variables, ranges, index - 1));
    }
    return list;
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
    for (String operator : List.of("der", "pre", "edge", "change")) {
      if (peek().is(operator) && tokens.get(position + 1).is("(")) {
        position += 2;
        if (operator.equals("der") && !isReferenceUpTo(")")) {
          IExpr expr = expression();
          expect(")");
          return isSkipping() ? S.None
              : ModelicaArrays.map(expr, value -> ModelicaComplex.mapParts(value,
                  x -> EvalEngine.get().evaluate(F.D(x, time))));
        }
        IExpr value = reference(operator.equals("der") ? 1 : operator.equals("pre") ? Names.PRE : 0,
            operator);
        expect(")");
        return value;
      }
    }
    if (peek().is("cardinality") && tokens.get(position + 1).is("(")) {
      position += 2;
      String connector = isSkipping() ? componentReference() : elementNames().toString();
      expect(")");
      return isSkipping() ? S.None : F.ZZ(names.cardinality(connector));
    }
    if ((peek().is("inStream") || peek().is("actualStream")) && tokens.get(position + 1).is("(")) {
      boolean isActual = next().is("actualStream");
      next();
      IExpr elements = S.None;
      if (isSkipping()) {
        componentReference();
      } else {
        elements = elementNames();
      }
      expect(")");
      return isSkipping() ? S.None
          : ModelicaArrays.map(elements, name -> names.stream(name.toString(), isActual));
    }
    if (peek().is("function")) {
      return functionValue();
    }
    if (peek().is("Connections") && tokens.get(position + 1).is(".")
        && (tokens.get(position + 2).is("isRoot") || tokens.get(position + 2).is("rooted"))
        && tokens.get(position + 3).is("(")) {
      position += 2;
      String function = next().text();
      next();
      String record = isSkipping() ? componentReference() : elementNames().toString();
      expect(")");
      return isSkipping() ? S.None
          : F.booleSymbol(names.isRoot(record, function.equals("rooted")));
    }
    if (peek().is("getInstanceName") && tokens.get(position + 1).is("(")) {
      position += 2;
      expect(")");
      return isSkipping() ? S.None : F.stringx(names.instanceName());
    }
    if (accept("initial")) {
      expect("(");
      expect(")");
      return isSkipping() ? S.None : names.initial();
    }
    int first = position;
    int last = position;
    while (tokens.get(last + 1).is(".") && tokens.get(last + 2).kind() == Kind.NAME) {
      last += 2;
    }
    if (tokens.get(last + 1).is("(")) {
      do {
        identifierOrFunction();
      } while (accept("."));
      String name = text(first);
      expect("(");
      return function(name, first);
    }
    if (peek().is("Modelica")) {
      position = last + 1;
      String name = text(first);
      if (isSkipping()) {
        subscripts();
        return S.None;
      }
      IExpr value = constant(name);
      if (value == null) {
        value = names.apply(name, 0);
      }
      return peek().is("[") ? part(name, value) : value;
    }
    return reference(0, "");
  }

  /** Read <code>function f(a = x)</code>, a function which already has some of its arguments. */
  private IExpr functionValue() {
    next();
    int first = position;
    do {
      identifierOrFunction();
    } while (accept("."));
    String name = text(first);
    Map<String, IExpr> arguments = new LinkedHashMap<>();
    expect("(");
    if (!peek().is(")")) {
      do {
        String key = next().text();
        expect("=");
        arguments.put(key, expression());
      } while (accept(","));
    }
    expect(")");
    return isSkipping() ? S.None : names.functionValue(name, arguments);
  }

  /** The exact value of a constant of the standard library, or <code>null</code>. */
  static IExpr constant(String fullName) {
    return switch (fullName) {
      case "Modelica.Constants.pi" -> S.Pi;
      case "Modelica.Constants.e" -> S.E;
      case "Modelica.Constants.inf" -> F.CInfinity;
      default -> null;
    };
  }

  /** Whether the tokens up to the next one with this text are only a name with subscripts. */
  private boolean isReferenceUpTo(String end) {
    int open = 0;
    for (int i = position; !(open == 0 && tokens.get(i).is(end)); i++) {
      Token token = tokens.get(i);
      if (token.kind() == Kind.END
          || open == 0 && token.kind() != Kind.NAME && !token.is(".") && !token.is("[")) {
        return false;
      }
      open += bracket(token);
    }
    return true;
  }

  /**
   * Read the name of a variable, parameter or constant.
   *
   * @param operator the function <code>edge</code> or <code>change</code> of the variable, or another
   *        name
   */
  private IExpr reference(int order, String operator) {
    if (isSkipping()) {
      componentReference();
      return S.None;
    }
    // the derivative and the value before an event belong to the variable of the model
    IExpr local = order == 0 && operator.isEmpty() ? local(peek().text()) : null;
    if (local != null) {
      return part(identifier(), local);
    }
    boolean outer = isValueRead;
    isValueRead = true;
    IExpr elements = elementNames();
    isValueRead = outer;
    return ModelicaArrays.selected(ModelicaArrays.map(elements, name -> {
      IExpr value = names.apply(name.toString(), order);
      if (operator.equals("edge")) {
        return F.And(value, F.Not(names.apply(name.toString(), Names.PRE)));
      }
      if (!operator.equals("change")) {
        return value;
      }
      IExpr before = names.apply(name.toString(), Names.PRE);
      return ModelicaComplex.isComplex(value) ? ModelicaComplex.compare(value, before, false)
          : F.Unequal(value, before);
    }));
  }

  /** The part of a value which the next subscripts mean. */
  private IExpr part(String name, IExpr value) {
    boolean outer = isValueRead;
    isValueRead = true;
    List<IExpr> subscripts = localSubscripts(name, value);
    isValueRead = outer;
    return ModelicaArrays.selected(ModelicaArrays.part(value, subscripts));
  }

  private IExpr local(String name) {
    IExpr value = iterators.get(name);
    return value != null ? value : names.local(name);
  }

  /** The full names of the elements which a name with subscripts means, see {@link #parseReference}. */
  private IExpr elementNames() {
    IExpr elements = F.CEmptyString;
    do {
      String scope = elements == F.CEmptyString ? "" : ".";
      String name = identifier();
      elements = ModelicaArrays.map(elements, e -> F.stringx(e + scope + name));
      String first = ModelicaArrays.first(elements);
      int[] dimensions = first == null ? null : names.dimensions(first);
      if (dimensions == null && !peek().is("[")) {
        continue;
      }
      List<IExpr> subscripts = subscripts(dimensions);
      elements = ModelicaArrays.map(elements, e -> ModelicaArrays.elementNames(e, subscripts, dimensions));
    } while (accept("."));
    return elements;
  }

  /** The positions of a part of a local array or record; an element of a record has a name. */
  private List<IExpr> localSubscripts(String name, IExpr value) {
    List<IExpr> positions = new ArrayList<>();
    String path = name;
    IExpr part = value;
    while (peek().is("[") || peek().is(".")) {
      if (peek().is("[")) {
        List<IExpr> subscripts = writtenSubscripts(ModelicaArrays.dimensions(part));
        positions.addAll(subscripts);
        for (int i = 0; i < subscripts.size() && part.isList(); i++) {
          part = part.argSize() == 0 ? S.None : part.first();
        }
        path += "[]";
        continue;
      }
      List<String> members = names.members(path);
      if (members == null && part.isList() && names.members(path + "[]") != null) {
        // the elements of all records in an array
        positions.add(ModelicaArrays.numbers(part.argSize()));
        part = part.argSize() == 0 ? S.None : part.first();
        path += "[]";
        members = names.members(path);
      }
      Token dot = next();
      String member = identifier();
      int k = members == null ? -1 : members.indexOf(member);
      if (k < 0) {
        throw new ArgumentTypeException(
            "there is no element " + member + " in " + path + " at position " + dot.start());
      }
      positions.add(F.ZZ(k + 1));
      if (part.isList() || ModelicaComplex.isComplex(part)) {
        if (part.argSize() != members.size()) {
          throw new ArgumentTypeException("the value " + part + " of " + path
              + " doesn't have the elements " + members);
        }
        part = ((IAST) part).get(k + 1);
      } else {
        part = S.None;
      }
      path += "." + member;
    }
    return positions;
  }

  /**
   * Read the subscripts of an array. One which is left out stands for all elements.
   *
   * @param dimensions the size of the array, <code>null</code> if it isn't known
   * @return numbers, or lists of them
   */
  private List<IExpr> subscripts(int[] dimensions) {
    List<IExpr> subscripts = writtenSubscripts(dimensions);
    for (int i = subscripts.size(); dimensions != null && i < dimensions.length; i++) {
      subscripts.add(ModelicaArrays.numbers(dimensions[i]));
    }
    return subscripts;
  }

  /**
   * Whether the elements of an array are read or get values, so that a subscript may change during the
   * simulation.
   */
  private boolean isValueRead;

  /** The subscripts in the source code, which may be fewer than the array has. */
  private List<IExpr> writtenSubscripts(int[] dimensions) {
    List<IExpr> subscripts = new ArrayList<>();
    if (accept("[")) {
      do {
        int i = subscripts.size();
        if (dimensions != null && i >= dimensions.length) {
          throw new ArgumentTypeException("too many subscripts of an array");
        }
        if (accept(":")) {
          if (dimensions == null) {
            throw unexpected();
          }
          subscripts.add(ModelicaArrays.numbers(dimensions[i]));
          continue;
        }
        int outer = lastSubscript;
        lastSubscript = dimensions == null ? -1 : dimensions[i];
        boolean isChangeable = isValueRead && dimensions != null;
        IExpr index = expression();
        IExpr subscript = isChangeable ? names.subscript(index) : names.known(index);
        lastSubscript = outer;
        if (isChangeable && ModelicaArrays.isUnknown(subscript)) {
          subscripts.add(subscript);
          continue;
        }
        for (IExpr number : subscript.makeList()) {
          int k = number.toIntDefault();
          if (F.isNotPresent(k)) {
            throw new ArgumentTypeException("not the number of an element: " + number);
          }
          if (dimensions != null && (k < 1 || k > dimensions[i])) {
            throw new ModelicaArrays.NoElementException(
                "an array with " + dimensions[i] + " elements has no element " + k);
          }
        }
        subscripts.add(subscript);
      } while (accept(","));
      expect("]");
    }
    return subscripts;
  }

  /** The names of predefined functions are reserved for variables, but not here. */
  private void identifierOrFunction() {
    if (peek().kind() != Kind.NAME || ModelicaNames.isKeyword(peek().text())) {
      throw unexpected();
    }
    next();
  }

  /**
   * Read the arguments of a function and apply it.
   *
   * @param first the position of the name
   */
  private IExpr function(String name, int first) {
    List<IExpr> arguments = new ArrayList<>();
    Map<String, IExpr> named = new LinkedHashMap<>();
    boolean isSize = !isSkipping() && (name.equals("size") || name.equals("ndims"));
    int[] dimensions = isSize ? declaredDimensions() : null;
    if (!peek().is(")")) {
      do {
        if (isReduction()) {
          arguments.add(reduction());
        } else if (peek().kind() == Kind.NAME && tokens.get(position + 1).is("=")) {
          String key = next().text();
          next();
          named.put(key, expression());
        } else {
          arguments.add(expression());
        }
      } while (accept(","));
    }
    expect(")");
    if (isSkipping()) {
      return S.None;
    }
    // a function of the model may have the name of an operator for clocks
    IExpr clocked = ClockOperators.isName(name) && names.isFunction(name) ? null
        : ClockOperators.of(name, arguments, named);
    if (clocked != null) {
      return clocked;
    }
    if (dimensions != null && named.isEmpty()) {
      return ModelicaArrays.size(name, dimensions, arguments, this::integer);
    }
    if (named.isEmpty()) {
      String fullName = name.indexOf('.') < 0 ? name : names.functionName(name);
      String simpleName = fullName.startsWith(MATH) ? fullName.substring(MATH.length()) : name;
      // a package may declare a function with the same name for complex numbers
      boolean isComplex = !COMPLEX_FUNCTIONS.contains(simpleName)
          && arguments.stream().anyMatch(ModelicaArrays::hasComplexElements);
      IExpr value = isComplex ? null : predefined(simpleName, arguments);
      if (value != null) {
        return value;
      }
    } else if (name.equals("homotopy") && named.containsKey("actual")) {
      return named.get("actual");
    }
    List<IExpr> values = names.call(name, arguments, named);
    if (values == null) {
      throw new ArgumentTypeException("no Symja form of the Modelica function: " + name);
    }
    results = values;
    resultsStart = first;
    resultsEnd = position;
    return values.get(0);
  }

  /**
   * The size of the array whose name is the next argument, <code>null</code> for another argument. The
   * value of an array without elements doesn't show the other sizes.
   */
  private int[] declaredDimensions() {
    int last = position;
    while (tokens.get(last + 1).is(".") && tokens.get(last + 2).kind() == Kind.NAME) {
      last += 2;
    }
    boolean isName = peek().kind() == Kind.NAME && !iterators.containsKey(peek().text())
        && (tokens.get(last + 1).is(",") || tokens.get(last + 1).is(")"));
    if (!isName) {
      return null;
    }
    int first = position;
    position = last + 1;
    String name = text(first);
    position = first;
    return names.dimensions(name);
  }

  /** The value of a predefined function, or <code>null</code>. */
  private IExpr predefined(String name, List<IExpr> arguments) {
    if (ModelicaArrays.FUNCTIONS.contains(name)) {
      IExpr value = ModelicaArrays.function(name, arguments, this::integer);
      if (value != null) {
        return value;
      }
    }
    int count = arguments.size();
    if (name.equals("cat") && count > 1) {
      return ModelicaArrays.joined(integer(arguments.get(0)), arguments.subList(1, count));
    }
    if (count == 0 && name.equals("terminal")) {
      // nothing happens after the last time
      return S.False;
    }
    IExpr x = count == 0 ? F.NIL : arguments.get(0);
    if (count == 1) {
      IExpr function = switch (name) {
        case "exp", "sqrt" -> S.None;
        // the value is the same, only the events are different
        // the number of a literal of an enumeration
        case "noEvent", "Integer" -> S.Identity;
        case "integer" -> S.Floor;
        default -> FUNCTIONS.get(name);
      };
      return function == null ? null : function.equals(S.Identity) ? x : ModelicaArrays.map(x, a -> {
        return switch (name) {
          case "exp" -> F.Exp(a);
          case "sqrt" -> F.Sqrt(a);
          default -> F.unaryAST1(function, a);
        };
      });
    }
    if (count == 2) {
      IExpr y = arguments.get(1);
      return switch (name) {
        // the angle of the zero vector is 0
        case "atan2" -> F.If(F.And(F.Equal(x, F.C0), F.Equal(y, F.C0)), F.C0, F.ArcTan(y, x));
        case "max" -> F.binaryAST2(ModelicaArrays.greatest(List.of(x, y)), x, y);
        case "min" -> F.binaryAST2(ModelicaArrays.least(List.of(x, y)), x, y);
        case "mod" -> F.Mod(x, y);
        // rounded towards zero
        case "div" -> F.IntegerPart(F.Divide(x, y));
        case "rem" -> F.Subtract(x, F.Times(y, F.IntegerPart(F.Divide(x, y))));
        case "smooth" -> y;
        case "homotopy" -> x;
        case "sample" -> names.sample(x, y, time);
        case "delay" -> ModelicaArrays.map(x, value -> ModelicaComplex.mapParts(value,
            a -> F.binaryAST2(FlatModel.DELAY, a, y)));
        default -> null;
      };
    }
    if (count == 3 && name.equals("delay")) {
      // the last argument is the longest time
      return predefined(name, arguments.subList(0, 2));
    }
    if (count == 3 && name.equals("semiLinear")) {
      return ModelicaArrays.map(arguments.get(1), arguments.get(2),
          (a, b) -> F.If(F.GreaterEqual(x, F.C0), F.Times(a, x), F.Times(b, x)));
    }
    return null;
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
