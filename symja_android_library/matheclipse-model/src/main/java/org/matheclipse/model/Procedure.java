package org.matheclipse.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.model.ModelicaParser.Names;
import org.matheclipse.model.SystemModel.Statement;
import org.matheclipse.model.SystemModel.StatementBranch;
import org.matheclipse.model.SystemModel.StatementKind;

/**
 * Executes the statements of a function or an algorithm section with expressions as values. The result
 * is the expression of each variable after the last statement.
 *
 * <p>
 * If a condition isn't known, both branches are executed, and a variable gets the value
 * <code>If(condition, a, b)</code>. If only one of them ends with <code>return</code> or
 * <code>break</code>, the next statements belong to the other one, and the values are joined at the end
 * of the procedure or the loop. The number of the steps of a loop has to be known.
 */
final class Procedure {

  /** The most steps of a <code>while</code> loop. */
  private static final int MAX_STEPS = 100_000;

  /** The largest size of the expression of a value. */
  private static final int MAX_SIZE = 50_000;

  /** The parts of the longer expressions which are evaluated, before numbers are used instead. */
  private static final int MAX_WORK = 80_000;

  /** How much longer the evaluation of an equation takes, whose sides are expanded. */
  private static final int EXPANSION = 20;

  /** The parts of an expression which doesn't count as a longer one. */
  private static final int SMALL_SIZE = 200;

  /** The largest number of the steps of a loop which depend on a condition that isn't known. */
  private static final int MAX_OPEN_STEPS = 100;

  /** A procedure whose results can't be written as expressions, but computed for numbers. */
  static final class NotSymbolicException extends ArgumentTypeException {
    private static final long serialVersionUID = 1L;

    NotSymbolicException(String message) {
      super(message);
    }
  }

  /** The function which ends a simulation with a message. The other ones only show something. */
  static final String ERROR = "Modelica.Utilities.Streams.error";

  /** An assertion which is never true, and which isn't only a warning. */
  private static final Pattern FAILURE =
      Pattern.compile("(?!.*AssertionLevel\\.warning)\\s*false\\s*(,.*)?", Pattern.DOTALL);

  private enum End {
    NORMAL, BREAK, RETURN,
    /** The simulation ends with a message here, so nothing uses the values. */
    ERROR
  }

  /** The function or model, for messages. */
  private final String name;
  /** The names around the declaration or statement which is evaluated. */
  private Names outer;
  private final IExpr time;
  /** Writes the comparisons of truth values in an expression, see {@link FlatModel}. */
  private final UnaryOperator<IExpr> truthValues;
  private final EvalEngine engine;

  /** Calls a function which is the value of a variable. */
  @FunctionalInterface
  interface FunctionValues {
    List<IExpr> call(IExpr function, List<IExpr> arguments, Map<String, IExpr> named);
  }

  private final FunctionValues functionValues;

  /** Whether all variables are numbers, so that no expression gets longer with each statement. */
  private boolean isNumeric = false;

  /** The parts of the longer expressions which were evaluated. */
  private int work = 0;

  private Map<String, IExpr> values = new HashMap<>();
  private final Map<String, String> types = new HashMap<>();

  /** The sizes of the arrays, with the number -1 for a size which isn't known. */
  private final Map<String, int[]> sizes = new HashMap<>();

  /** The names of the elements of the records. */
  private final Map<String, List<String>> members = new HashMap<>();

  /** The elements without a value, and the start value which counts instead or <code>null</code>. */
  private final Map<IExpr, IExpr> open = new HashMap<>();

  /** The open elements which got a value, but not in all branches. */
  private final Map<IExpr, Partial> partial = new HashMap<>();

  /** A value which an element only has if a condition is true. */
  private record Partial(IExpr value, IExpr condition) {
  }

  /** The conditions of the branches around the current statement or expression. */
  private final List<IExpr> conditions = new ArrayList<>();

  /** The open elements which keep their last value in a branch that doesn't change them. */
  private final Set<IExpr> kept = new HashSet<>();

  /**
   * The values of the variables where a <code>return</code> or <code>break</code> ended the statements
   * under a condition.
   */
  private record Exit(End end, IExpr condition, Map<String, IExpr> values) {
  }

  /** The conditional ends of the statements which are executed, the last one at the end. */
  private List<Exit> exits = new ArrayList<>();

  private final Names names = new Names() {
    @Override
    public IExpr apply(String reference, int order) {
      return outer.apply(reference, order);
    }

    @Override
    public IExpr local(String variable) {
      IExpr value = values.get(variable);
      return value == null ? outer.local(variable) : value;
    }

    @Override
    public List<String> members(String path) {
      List<String> known = members.get(path);
      return known != null || values.containsKey(path.split("\\W", 2)[0]) ? known
          : outer.members(path);
    }

    @Override
    public int[] dimensions(String array) {
      if (!values.containsKey(array)) {
        return outer.dimensions(array);
      }
      int[] declared = sizes.get(array);
      int[] actual = hasOpenSize(array) ? ModelicaArrays.dimensions(values.get(array)) : null;
      if (actual == null) {
        return declared;
      }
      // an array without rows doesn't show the number of its columns
      return actual.length >= declared.length ? actual
          : IntStream.range(0, declared.length)
              .map(k -> k < actual.length ? actual[k] : declared[k]).toArray();
    }

    @Override
    public void branch(int change) {
      outer.branch(change);
    }

    @Override
    public boolean isInBranch() {
      // after a conditional return the other statements are perhaps never reached
      return outer.isInBranch() || !exits.isEmpty();
    }

    @Override
    public IExpr known(IExpr expr) {
      return outer.known(expr);
    }

    @Override
    public IExpr decided(IExpr condition) {
      return outer.decided(condition);
    }

    @Override
    public Boolean decide(IExpr condition) {
      return outer.decide(condition);
    }

    @Override
    public List<IExpr> call(String function, List<IExpr> arguments, Map<String, IExpr> named) {
      IExpr value = values.get(function);
      return value == null ? outer.call(function, arguments, named)
          : functionValues.call(value, arguments, named);
    }

    @Override
    public IExpr functionValue(String function, Map<String, IExpr> arguments) {
      return outer.functionValue(function, arguments);
    }

    @Override
    public IExpr stream(String variable, boolean isActual) {
      return outer.stream(variable, isActual);
    }

    @Override
    public IExpr initial() {
      return outer.initial();
    }

    @Override
    public int cardinality(String connector) {
      return outer.cardinality(connector);
    }

    @Override
    public boolean isRoot(String record, boolean isRooted) {
      return outer.isRoot(record, isRooted);
    }

    @Override
    public String instanceName() {
      return outer.instanceName();
    }

    @Override
    public String functionName(String function) {
      return outer.functionName(function);
    }

    @Override
    public boolean isFunction(String function) {
      return outer.isFunction(function);
    }

    @Override
    public IExpr sample(IExpr start, IExpr interval, IExpr t) {
      return outer.sample(start, interval, t);
    }
  };

  /** @param outer the names which aren't variables of the procedure */
  Procedure(String name, Names outer, IExpr time, UnaryOperator<IExpr> truthValues,
      FunctionValues functionValues, EvalEngine engine) {
    this.functionValues = functionValues;
    this.name = name;
    this.outer = outer;
    this.time = time;
    this.truthValues = truthValues;
    this.engine = engine;
  }

  Names names() {
    return names;
  }

  void setNumeric() {
    isNumeric = true;
  }

  /** Use the names around another class: the one which declares an element, or the algorithm. */
  void setOuter(Names names) {
    outer = names;
  }

  /**
   * Add a variable.
   *
   * @param size the size of an array, <code>null</code> for a single value
   */
  void declare(String variable, String type, int[] size, IExpr value) {
    sizes.put(variable, size);
    types.put(variable, type);
    values.put(variable, converted(value, type));
  }

  /**
   * Set the names of the elements of a record.
   *
   * @param path the name; an array of records has <code>[]</code> at the end
   */
  void setMembers(String path, List<String> names) {
    members.put(path, names);
  }

  /**
   * An element which has no value yet.
   *
   * @param start the value which it has if it is used before it gets one, or <code>null</code>
   */
  IExpr openValue(String variable, IExpr start) {
    ISymbol symbol = FlatModel.newSymbol(variable.replaceAll("\\W", "_"));
    open.put(symbol, start);
    return symbol;
  }

  /**
   * An element which has no value yet, and which keeps its last value if a statement isn't reached. The
   * symbol stands for this value in the branches of an <code>If</code>.
   *
   * @param last the last value, for the statements which use it
   */
  IExpr keptValue(String variable, IExpr last) {
    IExpr symbol = openValue(variable, last);
    kept.add(symbol);
    return symbol;
  }

  /** Whether a variable is an array whose size isn't known yet. */
  boolean hasOpenSize(String variable) {
    int[] size = sizes.get(variable);
    return size != null && Arrays.stream(size).anyMatch(n -> n < 0);
  }

  boolean isOpen(IExpr value) {
    return open.containsKey(value);
  }

  /** The value of a variable after the last statement. */
  IExpr value(String variable) {
    return values.get(variable);
  }

  /** The value of an output, which must have got one. */
  IExpr result(String variable) {
    return closed(values.get(variable), true);
  }

  /** The variables which get values from statements, without subscripts. */
  static Set<String> targets(List<Statement> statements) {
    Set<String> targets = new LinkedHashSet<>();
    for (Statement statement : statements) {
      statement.targets().stream().filter(target -> !target.isEmpty())
          .forEach(target -> targets.add(target.split("\\[", 2)[0]));
      statement.branches().forEach(branch -> targets.addAll(targets(branch.statements())));
    }
    return targets;
  }

  void execute(List<Statement> statements) {
    if (run(statements) == End.ERROR && !exits.isEmpty()) {
      // the procedure only has results if it returned before
      values = exits.get(exits.size() - 1).values;
    }
    leave(End.RETURN, 0);
  }

  /**
   * Join the values at the conditional ends of a loop or procedure with the current ones.
   *
   * @param first the number of the ends which are older than the loop
   */
  private void leave(End end, int first) {
    for (int i = exits.size() - 1; i >= first; i--) {
      Exit exit = exits.get(i);
      if (exit.end == end) {
        exits.remove(i);
        values = joined(exit.condition, exit.values, values);
        // the statements of the later ends weren't reached
        for (int k = i; k < exits.size(); k++) {
          Exit later = exits.get(k);
          exits.set(k,
              new Exit(later.end, F.And(F.Not(exit.condition), later.condition), later.values));
        }
      }
    }
  }

  IExpr evaluate(String text) {
    return evaluated(ModelicaParser.parseExpression(text, time, names));
  }

  private IExpr evaluated(IExpr expr) {
    if (!isNumeric) {
      int size = size(expr, 0);
      work += size > SMALL_SIZE ? size + EXPANSION * sizeOfEquations(expr) : 0;
      if (size > MAX_SIZE || work > MAX_WORK) {
        // evaluating it may take too long
        throw notSymbolic("its expressions get too long");
      }
    }
    IExpr value = closed(truthValues.apply(expr), false);
    return ModelicaArrays.map(value, x -> ModelicaComplex.mapParts(x, engine::evaluate));
  }

  /** @param isResult whether a value from only some of the branches isn't enough */
  private IExpr closed(IExpr value, boolean isResult) {
    return open.isEmpty() ? value : FlatModel.replace(value, x -> {
      if (!open.containsKey(x)) {
        return isResult || partial.isEmpty() ? F.NIL : closedBranches(x);
      }
      IExpr start = open.get(x);
      if (start != null) {
        return start;
      }
      Partial known = isResult ? null : partial.get(x);
      if (known == null) {
        throw unsupported(NO_VALUE);
      }
      if (!isImplied(known.condition)) {
        // the numbers show whether the statement was reached which sets it
        throw notSymbolic(NO_VALUE);
      }
      return known.value;
    });
  }

  private static final String NO_VALUE = "a variable is used before it has a value";

  /**
   * An expression with conditions, where a part may use the elements which only have a value under its
   * condition.
   */
  @AllowNIL
  private IExpr closedBranches(IExpr expr) {
    boolean isJunction = expr.isAnd() || expr.isOr();
    if (!isJunction && !expr.isAST(S.If, 4)
        && !(expr.isAST(S.Piecewise, 3) && expr.first().isListOfLists())
        || expr.isFree(partial::containsKey, false)) {
      return F.NIL;
    }
    IAST parts = (IAST) expr;
    int outside = conditions.size();
    try {
      if (isJunction) {
        // the second operand is only needed if the first one doesn't decide the value
        return parts.map(part -> {
          IExpr operand = closed(part, false);
          conditions.add(expr.isAnd() ? operand : F.Not(operand));
          return operand;
        }, 1);
      }
      if (parts.isAST(S.If)) {
        IExpr condition = closed(parts.arg1(), false);
        conditions.add(condition);
        IExpr first = closed(parts.arg2(), false);
        conditions.set(outside, F.Not(condition));
        return F.If(condition, first, closed(parts.arg3(), false));
      }
      IAST cases = ((IAST) parts.arg1()).map(branch -> {
        IExpr condition = closed(branch.second(), false);
        conditions.add(condition);
        IExpr value = closed(branch.first(), false);
        conditions.set(conditions.size() - 1, F.Not(condition));
        return F.List(value, condition);
      }, 1);
      return F.Piecewise(cases, closed(parts.arg2(), false));
    } finally {
      conditions.subList(outside, conditions.size()).clear();
    }
  }

  /** Whether a condition is true wherever the current statement is reached. */
  private boolean isImplied(IExpr condition) {
    Map<IExpr, IExpr> facts = new HashMap<>();
    conditions.forEach(x -> addFacts(facts, x));
    exits.forEach(exit -> addFacts(facts, F.Not(exit.condition)));
    return engine.evaluate(
        FlatModel.replace(condition, x -> facts.getOrDefault(x, F.NIL))).isTrue();
  }

  /** Add the values of the parts of a condition which is true. */
  private void addFacts(Map<IExpr, IExpr> facts, IExpr condition) {
    if (condition.isTrue()) {
      return;
    }
    facts.put(condition, S.True);
    if (condition.isNot()) {
      facts.put(condition.first(), S.False);
    }
    IExpr value = engine.evaluate(condition);
    if (value.isAnd()) {
      ((IAST) value).forEach(part -> addFacts(facts, part));
    } else if (!value.isTrue()) {
      facts.put(value, S.True);
      facts.put(engine.evaluate(F.Not(value)), S.False);
      if (value.isAST(S.Equal, 3) && value.second().isNumber() && !value.first().isNumber()) {
        facts.put(value.first(), value.second());
      }
    }
  }

  private RuntimeException unsupported(String reason) {
    return FlatModel.unsupported(name + " can't be used: " + reason);
  }

  private NotSymbolicException notSymbolic(String reason) {
    return new NotSymbolicException(name + " can't be used: " + reason);
  }

  private End run(List<Statement> statements) {
    try {
      return runAll(statements);
    } catch (ModelicaArrays.NoElementException notReached) {
      if (!names.isInBranch()) {
        throw notReached;
      }
      // these statements are perhaps never executed with this subscript
      throw notSymbolic(notReached.getMessage());
    }
  }

  private End runAll(List<Statement> statements) {
    for (Statement statement : statements) {
      engine.checkTimeLimit();
      End end = switch (statement.kind()) {
        case RETURN -> End.RETURN;
        case BREAK -> End.BREAK;
        case ASSIGN -> assign(statement);
        case IF -> choose(statement.branches());
        case FOR -> {
          StatementBranch loop = statement.branches().get(0);
          int first = exits.size();
          yield afterLoop(repeat(loop.header(), loop.statements()), first);
        }
        case WHILE -> {
          int first = exits.size();
          yield afterLoop(repeatWhile(statement.branches().get(0)), first);
        }
        case ASSERT -> {
          FlatModel.check(statement.value(), time, names);
          yield FAILURE.matcher(statement.value()).matches() ? End.ERROR : End.NORMAL;
        }
        case CALL -> {
          if (!statement.value().startsWith(ERROR)) {
            yield End.NORMAL;
          }
          if (!names.isInBranch()) {
            throw unsupported("it ends with an error: "
                + statement.value().substring(ERROR.length()));
          }
          yield End.ERROR;
        }
        case WHEN -> throw unsupported("a when statement is only possible outside of other ones");
      };
      if (end != End.NORMAL) {
        return end;
      }
    }
    return End.NORMAL;
  }

  /**
   * @param last how the last step of a loop ended
   * @param first the number of the conditional ends before the loop
   */
  private End afterLoop(End last, int first) {
    List<Exit> breaks =
        exits.subList(first, exits.size()).stream().filter(e -> e.end == End.BREAK).toList();
    if ((last == End.RETURN || last == End.ERROR) && !breaks.isEmpty()) {
      // the loop ends the procedure unless one of the conditions was true
      if (last == End.RETURN) {
        exits.add(new Exit(End.RETURN, S.True, values));
      }
      values = breaks.get(breaks.size() - 1).values;
      leave(End.BREAK, first);
      return End.NORMAL;
    }
    leave(End.BREAK, first);
    return last == End.BREAK ? End.NORMAL : last;
  }

  private End assign(Statement statement) {
    List<String> targets = statement.targets();
    if (targets.size() == 1) {
      assign(targets.get(0), evaluate(statement.value()));
      return End.NORMAL;
    }
    List<IExpr> results = ModelicaParser.parseResults(statement.value(), time, names);
    if (results.size() < targets.size()) {
      throw unsupported("there aren't " + targets.size() + " values in " + statement.value());
    }
    for (int i = 0; i < targets.size(); i++) {
      if (!targets.get(i).isEmpty()) {
        assign(targets.get(i), evaluated(results.get(i)));
      }
    }
    return End.NORMAL;
  }

  void assign(String target, IExpr value) {
    ModelicaParser.Target variable = ModelicaParser.parseTarget(target, time, names);
    IExpr old = values.get(variable.name());
    if (old == null || !types.containsKey(variable.name())) {
      throw unsupported("not a variable: " + target);
    }
    checkSize(target, value);
    if (variable.subscripts().isEmpty() && hasOpenSize(variable.name())) {
      values.put(variable.name(), converted(value, types.get(variable.name())));
      return;
    }
    values.put(variable.name(), ModelicaArrays.withPart(old, variable.subscripts(),
        converted(value, types.get(variable.name())),
        (condition, x, y) -> ModelicaComplex.mapParts(x, y,
            (a, b) -> joined(target, condition, a, b))));
  }

  private void checkSize(String variable, IExpr value) {
    if (!isNumeric && (size(value, 0) > MAX_SIZE || !isExpandable(value))) {
      throw notSymbolic("the expression of " + variable + " gets too long");
    }
  }

  private static int size(IExpr expr, int start) {
    return size(expr, start, MAX_SIZE);
  }

  /** The number of the parts of an expression, or a number above the largest one which is allowed. */
  static int size(IExpr expr, int start, int largest) {
    int size = start + 1;
    if (expr.isAST()) {
      for (IExpr part : (IAST) expr) {
        if (size > largest) {
          return size;
        }
        size = size(part, size, largest);
      }
    }
    return size;
  }

  /** The most terms of an expression in an equation, whose sides are expanded. */
  private static final double MAX_TERMS = 100_000.0;

  /** Whether an expression and its parts can be expanded without too many terms. */
  static boolean isExpandable(IExpr expr) {
    return !expr.has(x -> (x.isTimes() || x.isPower()) && terms(x) > MAX_TERMS, true);
  }

  /** A bound for the number of the terms of an expanded expression. */
  static double terms(IExpr expr) {
    Set<IExpr> factors = new HashSet<>();
    collectFactors(expr, factors);
    return expanded(expr, factors.size()).terms;
  }

  /** The parts of an expression which its expansion doesn't change. */
  private static void collectFactors(IExpr expr, Set<IExpr> factors) {
    if (expr.isPlus() || expr.isTimes()) {
      ((IAST) expr).forEach(part -> collectFactors(part, factors));
    } else if (isPolynomialPower(expr)) {
      collectFactors(expr.base(), factors);
    } else if (!expr.isNumber()) {
      factors.add(expr);
    }
  }

  private static boolean isPolynomialPower(IExpr expr) {
    return expr.isPower() && expr.exponent().toIntDefault() > 0;
  }

  /** The number of the terms of a polynomial and its degree. */
  private record Expanded(double terms, double degree) {

    /** There aren't more terms than products of the factors up to this degree. */
    static Expanded of(double terms, double degree, int factors) {
      double products = 1.0;
      for (int i = 1; i <= factors && products < terms; i++) {
        products *= (degree + i) / i;
      }
      return new Expanded(Math.min(terms, products), degree);
    }
  }

  private static Expanded expanded(IExpr expr, int factors) {
    if (expr.isPlus() || expr.isTimes()) {
      double terms = expr.isPlus() ? 0.0 : 1.0;
      double degree = 0.0;
      for (IExpr part : (IAST) expr) {
        Expanded next = expanded(part, factors);
        terms = expr.isPlus() ? terms + next.terms : terms * next.terms;
        degree = expr.isPlus() ? Math.max(degree, next.degree) : degree + next.degree;
      }
      return Expanded.of(terms, degree, factors);
    }
    if (isPolynomialPower(expr)) {
      Expanded base = expanded(expr.base(), factors);
      int exponent = expr.exponent().toIntDefault();
      return Expanded.of(Math.pow(base.terms, exponent), base.degree * exponent, factors);
    }
    return new Expanded(1.0, expr.isNumber() ? 0.0 : 1.0);
  }

  /**
   * The number of the parts of the longer equations in an expression, or a number above the allowed
   * one if expanding their sides gives too many terms.
   */
  private static int sizeOfEquations(IExpr expr) {
    if (!expr.isAST()) {
      return 0;
    }
    if (expr.isAST(S.Equal) || expr.isAST(S.Unequal)) {
      int size = size(expr, 0);
      return size <= SMALL_SIZE ? 0 : isExpandable(expr) ? size : MAX_WORK;
    }
    int sum = 0;
    for (IExpr part : (IAST) expr) {
      sum += sizeOfEquations(part);
    }
    return sum;
  }

  /**
   * A real number is calculated with machine precision, since an exact number may get longer with
   * each step of a loop.
   */
  private static IExpr converted(IExpr value, String type) {
    if (type.equals("Integer") || type.equals("Boolean") || type.equals("String")) {
      return value;
    }
    return ModelicaArrays.map(value, v -> ModelicaComplex.mapParts(v, x -> {
      double number = x.isInteger() || !x.isNumericFunction(true) ? Double.NaN : x.evalfNaN();
      return Double.isFinite(number) ? F.num(number) : x;
    }));
  }

  /** Execute the first branch whose condition is true. */
  private End choose(List<StatementBranch> branches) {
    if (branches.isEmpty()) {
      return End.NORMAL;
    }
    StatementBranch branch = branches.get(0);
    if (branch.header() == null) {
      return run(branch.statements());
    }
    List<StatementBranch> others = branches.subList(1, branches.size());
    // the results of all the branches would soon be too large
    IExpr condition = outer.decided(evaluate(branch.header()));
    if (condition.isTrue()) {
      return run(branch.statements());
    }
    if (condition.isFalse()) {
      return choose(others);
    }
    Map<String, IExpr> before = values;
    List<Exit> outerExits = exits;
    try {
      exits = new ArrayList<>(outerExits);
      return join(condition, branch, others);
    } catch (ArgumentTypeException notReadable) {
      // a branch may only make sense for some values of the parameters in its condition
      IExpr known;
      try {
        known = outer.known(condition);
      } catch (ArgumentTypeException mayChange) {
        throw notReadable;
      }
      if (!known.isTrue() && !known.isFalse()) {
        throw notReadable;
      }
      values = before;
      exits = outerExits;
      return known.isTrue() ? run(branch.statements()) : choose(others);
    }
  }

  /** Execute a branch and the other ones, and join the values of the variables after them. */
  private End join(IExpr condition, StatementBranch branch, List<StatementBranch> others) {
    Map<String, IExpr> before = values;
    IExpr otherwise = F.Not(condition);
    Map<String, IExpr> first;
    End end;
    End otherEnd;
    int outside = conditions.size();
    outer.branch(1);
    try {
      int start = exits.size();
      values = new HashMap<>(before);
      conditions.add(condition);
      end = run(branch.statements());
      first = values;
      int middle = exits.size();
      values = new HashMap<>(before);
      conditions.set(outside, otherwise);
      otherEnd = choose(others);
      for (int i = start; i < exits.size(); i++) {
        Exit exit = exits.get(i);
        exits.set(i, new Exit(exit.end,
            F.And(i < middle ? condition : otherwise, exit.condition), exit.values));
      }
    } finally {
      outer.branch(-1);
      conditions.subList(outside, conditions.size()).clear();
    }
    first.keySet().retainAll(before.keySet());
    values.keySet().retainAll(before.keySet());
    if (end == End.ERROR) {
      return otherEnd;
    }
    if (otherEnd == End.ERROR) {
      values = first;
      return end;
    }
    if (end == otherEnd) {
      values = joined(condition, first, values);
      return end;
    }
    if (end != End.NORMAL) {
      exits.add(new Exit(end, condition, first));
      return otherEnd;
    }
    exits.add(new Exit(otherEnd, otherwise, values));
    values = first;
    return end;
  }

  /** The values of the variables where the ones of two branches are joined. */
  private Map<String, IExpr> joined(IExpr condition, Map<String, IExpr> first,
      Map<String, IExpr> second) {
    Map<String, IExpr> result = new HashMap<>(second);
    first.forEach((variable, value) -> {
      if (second.containsKey(variable)) {
        result.put(variable, ModelicaArrays.map(value, second.get(variable),
            (a, b) -> ModelicaComplex.mapParts(a, b, (x, y) -> joined(variable, condition, x, y))));
      }
    });
    return result;
  }

  private IExpr joined(String variable, IExpr condition, IExpr a, IExpr b) {
    if (a.equals(b)) {
      return a;
    }
    IExpr x = kept.contains(a) ? a : open.getOrDefault(a, a);
    IExpr y = kept.contains(b) ? b : open.getOrDefault(b, b);
    if (x == null || y == null) {
      // the variable may only be used under the same condition afterwards
      Partial first = x == null ? partial.get(a) : new Partial(x, S.True);
      Partial second = y == null ? partial.get(b) : new Partial(y, S.True);
      if (first == null && second == null) {
        return a;
      }
      IExpr symbol = openValue(variable, null);
      IExpr isFirst = first == null ? S.False : F.And(condition, first.condition);
      IExpr isSecond = second == null ? S.False : F.And(F.Not(condition), second.condition);
      partial.put(symbol, first == null ? new Partial(second.value, isSecond)
          : second == null ? new Partial(first.value, isFirst)
              : new Partial(first.value.equals(second.value) ? first.value
                  : F.If(condition, first.value, second.value), F.Or(isFirst, isSecond)));
      return symbol;
    }
    IExpr merged = F.If(condition, x, y);
    checkSize(variable, merged);
    return merged;
  }

  private End repeat(String header, List<Statement> statements) {
    if (header.isEmpty()) {
      return run(statements);
    }
    ModelicaParser.Iterator iterator = ModelicaParser.parseIterator(header, time, names);
    IExpr hidden = values.get(iterator.name());
    String type = types.remove(iterator.name());
    int[] size = sizes.remove(iterator.name());
    End end = End.NORMAL;
    for (IExpr value : iterator.values()) {
      values.put(iterator.name(), value);
      end = repeat(iterator.rest(), statements);
      if (end != End.NORMAL) {
        break;
      }
    }
    values.remove(iterator.name());
    if (hidden != null) {
      values.put(iterator.name(), hidden);
    }
    if (type != null) {
      types.put(iterator.name(), type);
      sizes.put(iterator.name(), size);
    }
    return end;
  }

  private End repeatWhile(StatementBranch loop) {
    int open = 0;
    for (int step = 0; step < MAX_STEPS; step++) {
      engine.checkTimeLimit();
      IExpr condition = evaluate(loop.header());
      if (!condition.isTrue() && !condition.isFalse()) {
        condition = knownCondition(condition);
      }
      if (condition.isFalse()) {
        return End.NORMAL;
      }
      if (!condition.isTrue()) {
        if (++open > MAX_OPEN_STEPS) {
          throw notSymbolic("the number of the steps of a loop isn't known before the simulation");
        }
        // the loop ends here if the condition is false, and the next statements are its next step
        exits.add(new Exit(End.BREAK, F.Not(condition), new HashMap<>(values)));
      }
      End end = run(loop.statements());
      if (end != End.NORMAL) {
        return end == End.BREAK ? End.NORMAL : end;
      }
    }
    throw unsupported("a loop has more than " + MAX_STEPS + " steps");
  }

  /** The value of a condition for the values of the parameters in it, or the condition. */
  private IExpr knownCondition(IExpr condition) {
    try {
      return outer.known(condition);
    } catch (ArgumentTypeException mayChange) {
      return condition;
    }
  }

  static boolean isWhen(Statement statement) {
    return statement.kind() == StatementKind.WHEN;
  }
}
