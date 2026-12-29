package org.matheclipse.model;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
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
 * <code>If(condition, a, b)</code>. The number of the steps of a loop has to be known.
 */
final class Procedure {

  /** The most steps of a <code>while</code> loop. */
  private static final int MAX_STEPS = 100_000;

  /** The largest size of the expression of a value. */
  private static final int MAX_SIZE = 50_000;

  /** The function which ends a simulation with a message. The other ones only show something. */
  private static final String ERROR = "Modelica.Utilities.Streams.error";

  private enum End {
    NORMAL, BREAK, RETURN
  }

  /** The function or model, for messages. */
  private final String name;
  /** The names around the declaration or statement which is evaluated. */
  private Names outer;
  private final IExpr time;
  /** Writes the comparisons of truth values in an expression, see {@link FlatModel}. */
  private final UnaryOperator<IExpr> truthValues;
  private final EvalEngine engine;

  private Map<String, IExpr> values = new HashMap<>();
  private final Map<String, String> types = new HashMap<>();

  /** The sizes of the arrays, with the number -1 for a size which isn't known. */
  private final Map<String, int[]> sizes = new HashMap<>();

  /** The names of the elements of the records. */
  private final Map<String, List<String>> members = new HashMap<>();

  /** The elements without a value, and the start value which counts instead or <code>null</code>. */
  private final Map<IExpr, IExpr> open = new HashMap<>();

  /** The open elements which keep their last value in a branch that doesn't change them. */
  private final Set<IExpr> kept = new HashSet<>();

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
      return members.get(path);
    }

    @Override
    public int[] dimensions(String array) {
      return values.containsKey(array) ? sizes.get(array) : outer.dimensions(array);
    }

    @Override
    public void branch(int change) {
      outer.branch(change);
    }

    @Override
    public boolean isInBranch() {
      return outer.isInBranch();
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
      return outer.call(function, arguments, named);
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
    public IExpr sample(IExpr start, IExpr interval, IExpr t) {
      return outer.sample(start, interval, t);
    }
  };

  /** @param outer the names which aren't variables of the procedure */
  Procedure(String name, Names outer, IExpr time, UnaryOperator<IExpr> truthValues,
      EvalEngine engine) {
    this.name = name;
    this.outer = outer;
    this.time = time;
    this.truthValues = truthValues;
    this.engine = engine;
  }

  Names names() {
    return names;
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

  boolean isOpen(IExpr value) {
    return open.containsKey(value);
  }

  /** The value of a variable after the last statement. */
  IExpr value(String variable) {
    return values.get(variable);
  }

  /** The value of an output, which must have got one. */
  IExpr result(String variable) {
    return closed(values.get(variable));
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
    run(statements);
  }

  IExpr evaluate(String text) {
    return evaluated(ModelicaParser.parseExpression(text, time, names));
  }

  private IExpr evaluated(IExpr expr) {
    IExpr value = closed(truthValues.apply(expr));
    return ModelicaArrays.map(value, engine::evaluate);
  }

  private IExpr closed(IExpr value) {
    return open.isEmpty() ? value : FlatModel.replace(value, x -> {
      if (!open.containsKey(x)) {
        return F.NIL;
      }
      if (open.get(x) == null) {
        throw unsupported("a variable is used before it has a value");
      }
      return open.get(x);
    });
  }

  private RuntimeException unsupported(String reason) {
    return FlatModel.unsupported(name + " can't be used: " + reason);
  }

  private End run(List<Statement> statements) {
    for (Statement statement : statements) {
      engine.checkTimeLimit();
      End end = switch (statement.kind()) {
        case RETURN -> End.RETURN;
        case BREAK -> End.BREAK;
        case ASSIGN -> assign(statement);
        case IF -> choose(statement.branches());
        case FOR -> {
          StatementBranch loop = statement.branches().get(0);
          End last = repeat(loop.header(), loop.statements());
          yield last == End.BREAK ? End.NORMAL : last;
        }
        case WHILE -> repeatWhile(statement.branches().get(0));
        case ASSERT -> {
          FlatModel.check(statement.value(), time, names);
          yield End.NORMAL;
        }
        case CALL -> {
          if (statement.value().startsWith(ERROR) && !names.isInBranch()) {
            throw unsupported("it ends with an error: "
                + statement.value().substring(ERROR.length()));
          }
          yield End.NORMAL;
        }
        case WHEN -> throw unsupported("a when statement is only possible outside of other ones");
      };
      if (end != End.NORMAL) {
        return end;
      }
    }
    return End.NORMAL;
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

  private void assign(String target, IExpr value) {
    ModelicaParser.Target variable = ModelicaParser.parseTarget(target, time, names);
    IExpr old = values.get(variable.name());
    if (old == null || !types.containsKey(variable.name())) {
      throw unsupported("not a variable: " + target);
    }
    checkSize(target, value);
    values.put(variable.name(), ModelicaArrays.withPart(old, variable.subscripts(),
        converted(value, types.get(variable.name()))));
  }

  private void checkSize(String variable, IExpr value) {
    if (size(value, 0) > MAX_SIZE) {
      throw unsupported("the expression of " + variable + " gets too long");
    }
  }

  /** The number of the parts of an expression, or a number above the largest one which is allowed. */
  private static int size(IExpr expr, int start) {
    int size = start + 1;
    if (expr.isAST()) {
      for (IExpr part : (IAST) expr) {
        if (size > MAX_SIZE) {
          return size;
        }
        size = size(part, size);
      }
    }
    return size;
  }

  /**
   * A real number is calculated with machine precision, since an exact number may get longer with
   * each step of a loop.
   */
  private static IExpr converted(IExpr value, String type) {
    if (type.equals("Integer") || type.equals("Boolean") || type.equals("String")) {
      return value;
    }
    return ModelicaArrays.map(value, x -> {
      double number = x.isInteger() || !x.isNumericFunction(true) ? Double.NaN : x.evalfNaN();
      return Double.isFinite(number) ? F.num(number) : x;
    });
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
    try {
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
      return known.isTrue() ? run(branch.statements()) : choose(others);
    }
  }

  /** Execute a branch and the other ones, and join the values of the variables after them. */
  private End join(IExpr condition, StatementBranch branch, List<StatementBranch> others) {
    Map<String, IExpr> before = values;
    Map<String, IExpr> first;
    outer.branch(1);
    try {
      values = new HashMap<>(before);
      End end = run(branch.statements());
      first = values;
      values = new HashMap<>(before);
      if (end != End.NORMAL || choose(others) != End.NORMAL) {
        throw unsupported("a return or break depends on " + branch.header());
      }
    } finally {
      outer.branch(-1);
    }
    Set<String> variables = new HashSet<>(before.keySet());
    for (String variable : variables) {
      values.put(variable, ModelicaArrays.map(first.get(variable), values.get(variable), (a, b) -> {
        if (a.equals(b)) {
          return a;
        }
        IExpr x = kept.contains(a) ? a : open.getOrDefault(a, a);
        IExpr y = kept.contains(b) ? b : open.getOrDefault(b, b);
        if (x == null || y == null) {
          // without a value in one of the branches there is none afterwards
          return x == null ? a : b;
        }
        IExpr merged = F.If(condition, x, y);
        checkSize(variable, merged);
        return merged;
      }));
    }
    return End.NORMAL;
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
    for (int step = 0; step < MAX_STEPS; step++) {
      engine.checkTimeLimit();
      IExpr condition = evaluate(loop.header());
      if (condition.isFalse()) {
        return End.NORMAL;
      }
      if (!condition.isTrue()) {
        throw unsupported("the number of the steps of a loop isn't known before the simulation");
      }
      End end = run(loop.statements());
      if (end != End.NORMAL) {
        return end == End.BREAK ? End.NORMAL : end;
      }
    }
    throw unsupported("a loop has more than " + MAX_STEPS + " steps");
  }

  static boolean isWhen(Statement statement) {
    return statement.kind() == StatementKind.WHEN;
  }
}
