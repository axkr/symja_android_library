package org.matheclipse.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.util.MachineFunction;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.visit.VisitorReplaceAll;
import org.matheclipse.model.ModelicaParser.Redeclaration;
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
 * All variables, parameters and equations of a model and of its components, as expressions.
 *
 * <p>
 * The variable <code>x</code> of the component <code>c</code> has the name <code>"c.x"</code> and
 * a symbol of its own, so that equal names in different components don't collide. The value of a
 * Boolean variable is <code>0</code> or <code>1</code>; where the model uses it as a truth value
 * it is written <code>b(t) > 1/2</code>.
 *
 * <p>
 * Each element of an array is a variable or parameter of its own with a name like <code>"x[2]"</code>,
 * and each element of an array of components is a component <code>"c[2]"</code>. Loops are written out,
 * and the calls of functions are replaced by the expressions of their results. The sizes of the arrays,
 * the ranges of the loops and the conditions of components need the values of parameters; such a
 * {@link Parameter#known parameter} can't get another value afterwards.
 */
final class FlatModel {

  /** The deepest nesting of components. */
  private static final int MAX_DEPTH = 50;

  /** The number of <code>StateSelect.default</code>. */
  static final int DEFAULT_SELECT = 3;

  /** The most variables of a model. */
  private static final int MAX_VARIABLES = 20_000;

  /** The deepest nesting of function calls. */
  private static final int MAX_CALLS = 50;

  /** The head of the value of an expression before an event. */
  static final ISymbol PRE = F.Dummy("pre");

  /** The head of <code>x(t)</code> for the start value of <code>x</code>. */
  static final ISymbol START = F.Dummy("start");

  /** The head of the condition that the value <code>n(t)</code> of an integer jumps. */
  static final ISymbol CHANGE = F.Dummy("change");

  /** The head of a value which each element of an array has. */
  private static final ISymbol EACH = F.Dummy("each");

  /** The condition of an event which happens at the start. */
  static final ISymbol INITIAL = F.Dummy("initial");

  /**
   * The head of the condition of an event which sets a variable as an equation of it says. The opposite
   * event has the opposite condition, so nothing happens where a comparison is just an equality.
   */
  static final ISymbol LATCH = F.Dummy("latch");

  /**
   * The head <code>guarded(event, condition)</code> of the condition of an event which only changes
   * something if the second argument is true at its time.
   */
  static final ISymbol GUARDED = F.Dummy("guarded");

  /** The head of a value of a modifier which isn't read yet, with its number. */
  private static final ISymbol DEFERRED = F.Dummy("deferred");

  /** The head of the value of a modifier which replaces an element or a class, with its number. */
  private static final ISymbol REDECLARE = F.Dummy("redeclare");

  /** The predefined enumerations, and the ones which tables use when the library isn't loaded. */
  private static final Map<String, List<String>> ENUMERATIONS =
      Map.of("StateSelect", List.of("never", "avoid", "default", "prefer", "always"),
          "AssertionLevel", List.of("warning", "error"), "Modelica.Blocks.Types.Smoothness",
          List.of("LinearSegments", "ContinuousDerivative", "ConstantSegments"),
          "Modelica.Blocks.Types.Extrapolation",
          List.of("HoldLastPoint", "LastTwoPoints", "Periodic", "NoExtrapolation"));

  /** The head of the condition <code>sample(start, interval)</code>. */
  static final ISymbol SAMPLE = F.Dummy("sample");

  /** The head of the value <code>delay(expression, time)</code> of an expression some time ago. */
  static final ISymbol DELAY = F.Dummy("delay");

  /** The head of a function which is the value of an argument, with its number and its arguments. */
  private static final ISymbol FUNCTION = F.Dummy("function");

  /** A variable, or an element of an array of variables. */
  static final class Variable {
    /** The name, which only changes for a part of an inner element with an outer one. */
    String name;
    final ISymbol symbol;
    final String type;
    /** Whether the value may come from outside of the whole model. */
    boolean isInput;
    final boolean isOutput;
    /** Whether the values of connected variables add up to zero. */
    boolean isFlow = false;
    /** Whether the value belongs to what flows out of the component through its connector. */
    boolean isStream = false;
    /** Whether the limits of a flow variable say that nothing flows out of its component. */
    BooleanSupplier isOnlyIn = () -> false;
    /** Whether they say that nothing flows into it. */
    BooleanSupplier isOnlyOut = () -> false;
    /** Whether the variable has its initial value at any time. */
    boolean isHeld = false;
    /** Whether the variable isn't one of the source code. */
    boolean isHidden = false;
    /** The start value, <code>null</code> without one. */
    IExpr start;
    /** Whether the start value holds, or is only a guess. */
    boolean isFixed;
    /** How much the variable should be a state, from 1 for never to 5 for always. */
    int stateSelect = DEFAULT_SELECT;

    Variable(String name, String type, boolean isInput, boolean isOutput) {
      this.name = name;
      this.symbol = newSymbol(name.replaceAll("\\W", "_"));
      this.type = type;
      this.isInput = isInput;
      this.isOutput = isOutput;
    }

    /** Whether the values are integers, which the values 0 and 1 of a truth value are, too. */
    boolean isInteger() {
      return isBoolean() || isInteger(type);
    }

    private static boolean isInteger(String type) {
      return type.startsWith("Integer")
          || type.startsWith("Modelica.Blocks.Interfaces.Integer");
    }

    /** Whether the variable is a clock, which has no value. */
    boolean isClock() {
      return type.equals("Clock");
    }

    boolean isBoolean() {
      return isBoolean(type);
    }

    private static boolean isBoolean(String type) {
      return type.startsWith("Boolean")
          || type.startsWith("Modelica.Blocks.Interfaces.Boolean");
    }

    /** The domain of the values of a type: Booleans, Integers or Reals. */
    static ISymbol domain(String type) {
      return isBoolean(type) ? S.Booleans : isInteger(type) ? S.Integers : S.Reals;
    }
  }

  /**
   * A new symbol, which is shown with this name. A name alone gives the same symbol again, also for
   * the elements <code>x[1]</code> and <code>x[2]</code>.
   */
  static ISymbol newSymbol(String name) {
    return F.Dummy(EvalEngine.uniqueOrderedName(name + "$"));
  }

  /** A parameter or constant. */
  static final class Parameter {
    /** The name, which only changes for a part of an inner element with an outer one. */
    String name;
    final ISymbol symbol;
    final String type;
    final boolean isConstant;
    /** The value, which may depend on other parameters, or <code>null</code>. */
    IExpr value;
    /** Reads the value, which may use names that are declared later. */
    private Supplier<IExpr> definition;
    /**
     * The value if the equations were made for it, because the size of an array, a loop or the
     * condition of a component depends on it; otherwise <code>null</code>.
     */
    IExpr known = null;
    private boolean isRead = false;

    Parameter(String name, String type, boolean isConstant, IExpr value,
        Supplier<IExpr> definition) {
      this.name = name;
      this.type = type;
      this.symbol = newSymbol(name.replaceAll("\\W", "_"));
      this.isConstant = isConstant;
      this.value = value;
      this.definition = definition;
    }

    IExpr value() {
      if (value == null && definition != null) {
        Supplier<IExpr> reader = definition;
        definition = null;
        try {
          value = reader.get();
        } catch (ArgumentTypeException notReadable) {
          // the next one who needs the value gets the same message
          definition = reader;
          throw notReadable;
        }
      }
      return value;
    }
  }

  /** The equation <code>lhs == rhs</code>, or the new value <code>rhs</code> of a variable. */
  record Relation(IExpr lhs, IExpr rhs) {
  }

  /**
   * One branch of a <code>when</code> equation.
   *
   * @param isLatch whether the event comes from an equation outside of <code>when</code>: it uses the
   *        values which the <code>when</code> equations set at the same time
   */
  record Reaction(IExpr condition, List<Relation> assignments, List<Relation> reinits,
      boolean isTerminated, boolean isLatch) {
    Reaction(IExpr condition, List<Relation> assignments, List<Relation> reinits,
        boolean isTerminated) {
      this(condition, assignments, reinits, isTerminated, false);
    }
  }

  final String name;
  /** Shown in messages; the names of the other symbols are different ones. */
  final ISymbol time = F.Dummy("t");
  final Map<String, Variable> variables = new LinkedHashMap<>();
  /** The values <code>x(t)</code> which mean <code>pre(x)</code> in all equations and events. */
  final Set<IExpr> onlyBefore = new HashSet<>();
  final Map<String, Parameter> parameters = new LinkedHashMap<>();
  final List<Relation> equations = new ArrayList<>();
  final List<Relation> initialEquations = new ArrayList<>();
  /** The branches of each <code>when</code> equation; only the first one which triggers runs. */
  final List<List<Reaction>> reactions = new ArrayList<>();
  final Map<String, String> experiment;

  private final SystemModelRegistry registry;
  private final EvalEngine engine;

  /** The values of parameters which count in place of the ones in the model. */
  private final Map<IExpr, IExpr> given;

  /** The symbols or names of the parameters which stay symbols, as far as possible. */
  private final List<IExpr> varied;

  /** The values of the constants of packages; one which is just read has the value null. */
  private final Map<String, IExpr> constants = new HashMap<>();

  /** The sizes of the arrays of variables, parameters and components. */
  private final Map<String, int[]> arrays = new HashMap<>();

  /** The arrays of parameters whose elements aren't declared yet. */
  private final Map<String, Runnable> openArrays = new HashMap<>();

  /** The names of all components and arrays, also of the ones whose condition is false. */
  private final Set<String> components = new HashSet<>();

  /** The components whose condition is false. */
  private final Set<String> removed = new HashSet<>();

  /** The names of the elements of each record. */
  private final Map<String, List<String>> records = new HashMap<>();

  /** The names of the records which are complex numbers. */
  private final Set<String> complexNumbers = new HashSet<>();

  /** The full names of the <code>inner</code> elements of the models around the current one. */
  private Map<String, String> inner = new HashMap<>();

  /** The full names of the elements which the <code>outer</code> ones stand for. */
  private final Map<String, String> aliases = new LinkedHashMap<>();

  /** The steps which add the connections. */
  private final List<Runnable> connecting = new ArrayList<>();
  /** The steps which add the equations, and need the number of the connections. */
  private final List<Runnable> equating = new ArrayList<>();
  /** The number of connections by the full names of the connectors. */
  private final Map<String, Integer> cardinalities = new HashMap<>();
  private boolean isConnected = false;

  /** The values of modifiers which may use elements that are declared later. */
  private final List<Supplier<IExpr>> deferred = new ArrayList<>();

  /**
   * The value of <code>initial()</code> in the current equation: {@link #INITIAL} in the ones which
   * hold at the start and later.
   */
  private IExpr initial = S.False;

  /** The declarations which modifiers give, and the names which are known there. */
  private final List<Replacement> replacements = new ArrayList<>();

  private final Map<IExpr, Variable> byValue = new HashMap<>();
  private final Map<IExpr, Parameter> bySymbol = new HashMap<>();
  private int calls = 0;
  /** Whether a component uses another class for a name than the one which is declared. */
  private boolean hasReplacedClasses = false;

  /** The number of the branches around the current expression whose condition isn't known. */
  private int branches = 0;

  /** The inputs of components which a connection or equation determines. */
  private final Set<String> determined = new HashSet<>();

  /** The other inputs of components which occur in an equation of the model around them. */
  private final Set<String> mentioned = new LinkedHashSet<>();

  /** The names of the variables in the expressions which are read. */
  private final Set<String> references = new LinkedHashSet<>();

  /** The next variable in a set of connected ones, for the variables which aren't its last. */
  private final Map<String, String> connected = new HashMap<>();

  /** The names of the variables of each connector, without the name of the connector. */
  private final Map<String, List<String>> connectors = new LinkedHashMap<>();

  /** What a connector was made of, for an element of an expandable connector which is like it. */
  private record Socket(Type type, Map<String, IExpr> values, int depth) {
  }

  /** The source code of the values of modifiers, by their numbers. */
  private final Map<Integer, String> deferredTexts = new HashMap<>();

  /** The functions of {@link #numericCall}. */
  private final Map<List<Object>, ISymbol> numericFunctions = new HashMap<>();

  /** The overdetermined records of the connectors, with their classes. */
  private final Map<String, Type> overdetermined = new HashMap<>();
  private final ConnectionGraph graph = new ConnectionGraph();

  private final Map<String, Socket> sockets = new HashMap<>();

  /** The full names of the expandable connectors. */
  private final Set<String> buses = new LinkedHashSet<>();

  /** Whether the elements of an expandable connector are declared. */
  private boolean isInBus = false;

  /** The sizes of the arrays which connections add to expandable connectors. */
  private final Map<String, int[]> grown = new LinkedHashMap<>();

  /** The arrays of connectors in expandable connectors whose size the connections give. */
  private final Map<String, Socket> openConnectors = new HashMap<>();

  /** Two connected expandable connectors. */
  private record Join(String first, String second, boolean isFirstInside, boolean isSecondInside,
      String prefix) {
  }

  private final List<Join> joins = new ArrayList<>();

  /** The connections of two elements which no expandable connector declares. */
  private List<Runnable> open = new ArrayList<>();

  /**
   * The next element in a set of connected flow variables. A variable is another element inside of
   * the component with this connector, where its name has {@link #INSIDE} at the end, than outside.
   */
  private final Map<String, String> flows = new LinkedHashMap<>();

  private static final String INSIDE = "|";

  /** The attributes of a variable which have no meaning for a simulation. */
  private static final Set<String> ATTRIBUTES =
      Set.of("unit", "displayUnit", "min", "max", "nominal", "quantity", "stateSelect");

  FlatModel(SystemModel model, SystemModelRegistry registry, EvalEngine engine) {
    this(model, registry, Map.of(), engine);
  }

  /**
   * @param given the values of parameters by symbols or Modelica names. Only the ones on which the
   *        equations depend are used here.
   */
  FlatModel(SystemModel model, SystemModelRegistry registry, Map<IExpr, IExpr> given,
      EvalEngine engine) {
    this(model, registry, given, List.of(), engine);
  }

  /**
   * @param varied the symbols or names of the parameters which should stay symbols in the equations
   */
  FlatModel(SystemModel model, SystemModelRegistry registry, Map<IExpr, IExpr> given,
      List<IExpr> varied, EvalEngine engine) {
    this.name = model.name();
    this.experiment = model.experiment();
    this.registry = registry;
    this.given = given;
    this.varied = varied;
    this.engine = engine;
    Type type = new Type(model, Map.of(), null, null);
    add(type, "", new HashMap<>(), 0, new Instance(""));
    // an element which a connection adds to an expandable connector has steps of its own
    for (int i = 0; i < connecting.size(); i++) {
      connecting.get(i).run();
    }
    expand();
    connectRecords(new Scope("", model, Map.of(), new Instance(""), type));
    isConnected = true;
    addStreams();
    equating.forEach(Runnable::run);
    // reading a value may find another array of a constant
    List.copyOf(openArrays.keySet()).forEach(this::dimensionsOf);
    parameters.values().forEach(Parameter::value);
    removeUnusedElements();
    balanceFlows();
    determined.forEach(input -> variables.get(input).isInput = false);
    determineInputs();
    if (hasClocks()) {
      new ClockedPartitions(this, clocks, engine).replace();
    }
    sampleVariables();
    discreteEquations();
    nameInnerElements();
  }

  /** The clocks of the equations in <code>when</code> clauses with a clock. */
  private final Map<Relation, IExpr> clocks = new IdentityHashMap<>();

  private boolean hasClocks() {
    return !clocks.isEmpty() || variables.values().stream().anyMatch(Variable::isClock)
        || equations.stream().anyMatch(
            e -> ClockOperators.contains(e.lhs()) || ClockOperators.contains(e.rhs()));
  }

  /** The variable with the value <code>x(t)</code>, or <code>null</code>. */
  Variable variableOf(IExpr value) {
    return byValue.get(value);
  }

  /** Add a variable which isn't one of the source code. */
  Variable addHidden(String id, String type) {
    String fullName = id;
    for (int i = 1; variables.containsKey(fullName); i++) {
      fullName = id + i;
    }
    Variable variable = new Variable(fullName, type, false, false);
    variable.isHidden = true;
    variables.put(fullName, variable);
    byValue.put(valueOf(variable), variable);
    return variable;
  }

  void remove(Variable variable) {
    variables.values().remove(variable);
    byValue.remove(valueOf(variable));
  }

  /** Whether an expression stands for a clock. */
  boolean isClock(IExpr expr) {
    return ClockOperators.isClock(expr,
        x -> byValue.containsKey(x) && byValue.get(x).isClock());
  }

  /** Give the inner elements which are declared together with outer ones the name of these. */
  private void nameInnerElements() {
    for (String fullName : List.copyOf(aliases.keySet())) {
      String innerName = fullName + INNER;
      if (variables.keySet().stream().noneMatch(name -> isPartOf(name, innerName))
          && parameters.keySet().stream().noneMatch(name -> isPartOf(name, innerName))) {
        continue;
      }
      aliases.remove(fullName);
      UnaryOperator<String> rename = name -> isPartOf(name, innerName)
          ? fullName + name.substring(innerName.length())
          : name;
      variables.values().forEach(variable -> variable.name = rename.apply(variable.name));
      parameters.values().forEach(parameter -> parameter.name = rename.apply(parameter.name));
      for (Map<String, ?> elements : List.of(variables, parameters, arrays, records)) {
        renameKeys(elements, rename);
      }
    }
  }

  private static <T> void renameKeys(Map<String, T> elements, UnaryOperator<String> rename) {
    Map<String, T> old = new LinkedHashMap<>(elements);
    elements.clear();
    old.forEach((name, element) -> elements.put(rename.apply(name), element));
  }

  /**
   * Use the condition <code>sample(...)</code>, <code>edge(b)</code> or <code>change(n)</code> in
   * place of a Boolean variable that has it as its value.
   * The variable is only true at single times. An Integer variable may depend on <code>edge</code>
   * and <code>change</code>, too.
   */
  private void sampleVariables() {
    boolean hasInstants = false;
    for (int i = 0; i < equations.size(); i++) {
      Relation equation = equations.get(i);
      Variable variable = byValue.get(equation.lhs());
      boolean isInstant = hasInstant(equation.rhs());
      boolean isSample = !isInstant && !equation.rhs().isFree(SAMPLE)
          && equation.rhs().isAST(S.Boole, 2) && variable != null && variable.isBoolean();
      if (!isSample && (!isInstant || variable == null || !variable.isInteger())
          || !equation.rhs().isFree(variable.symbol)) {
        continue;
      }
      equations.set(i, new Relation(equation.lhs(),
          isInstant ? engine.evaluate(withoutPre(equation.rhs())) : F.C0));
      IExpr isTrue = F.Greater(equation.lhs(), F.C1D2);
      IExpr condition = equation.rhs().isAST(S.Boole, 2) ? equation.rhs().first()
          : F.Greater(equation.rhs(), F.C1D2);
      UnaryOperator<IExpr> definition =
          x -> F.subst(F.subst(x, isTrue, condition), equation.lhs(), equation.rhs());
      Relation own = equations.get(i);
      equations.replaceAll(e -> e == own ? e
          // a connection may give another variable this value from the left
          : e.lhs().equals(equation.lhs())
              ? byValue.containsKey(e.rhs()) ? new Relation(e.rhs(), equation.rhs()) : e
              : new Relation(definition.apply(e.lhs()), definition.apply(e.rhs())));
      reactions.replaceAll(
          branches -> branches.stream().map(r -> Simulation.map(r, definition)).toList());
      hasInstants |= isInstant;
      // another variable may have got this value
      i = -1;
    }
    if (hasInstants) {
      reactions.replaceAll(branches -> branches.stream().map(r -> r.condition().isAST(LATCH) ? r
          : new Reaction(triggers(r.condition()), r.assignments(), r.reinits(), r.isTerminated(),
              r.isLatch())).toList());
    }
  }

  /**
   * Use the equations of Integer and Boolean variables which contain values before an event. Between
   * two events, and when nothing changes any more after an event, <code>pre(x)</code> is
   * <code>x</code>. So <code>b = c or pre(b) and d</code> sets <code>b</code> whenever the right side,
   * with the current value of <code>b</code>, gets another value.
   */
  private void discreteEquations() {
    lastValues();
    Map<Relation, Variable> loops = loops();
    findOnlyBefore(loops);
    for (Relation equation : List.copyOf(equations)) {
      Variable latched = loops.get(equation);
      if (latched == null && equation.lhs().isFree(PRE) && equation.rhs().isFree(PRE)) {
        continue;
      }
      for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
        if (latched == null && hasInstant(side)) {
          throw unsupported("edge and change are only possible in the events of " + name
              + ", not in its other equations: " + side);
        }
      }
      equations.remove(equation);
      if (latched != null) {
        latch(latched, equation.lhs().equals(valueOf(latched)) ? equation.rhs() : equation.lhs());
        continue;
      }
      IExpr lhs = withoutPre(equation.lhs());
      IExpr rhs = withoutPre(equation.rhs());
      boolean isSwapped = !byValue.containsKey(lhs);
      Variable variable = byValue.get(isSwapped ? rhs : lhs);
      IExpr value = isSwapped ? lhs : rhs;
      if (variable == null || value.isFree(variable.symbol)) {
        equations.add(new Relation(lhs, rhs));
      } else if (variable.isInteger()) {
        latch(variable, isSwapped ? equation.lhs() : equation.rhs());
      } else {
        throw unsupported("an equation of " + name + " keeps the last value of "
            + variable.name + ", which isn't an Integer or Boolean");
      }
    }
  }

  /**
   * The equations of the Integer and Boolean variables <code>x</code> whose value <code>pre(x)</code>
   * they depend on through other equations, with the variable each one determines. Without
   * <code>pre</code> such a loop would have to hold at one time.
   */
  private Map<Relation, Variable> loops() {
    // connected variables are equal
    Map<IExpr, IExpr> same = new HashMap<>();
    UnaryOperator<IExpr> root = x -> {
      IExpr result = x;
      while (same.containsKey(result)) {
        result = same.get(result);
      }
      return result;
    };
    Map<Relation, Variable> determined = new LinkedHashMap<>();
    // the equations with a variable alone on one side
    Map<IExpr, Set<Relation>> alone = new HashMap<>();
    for (Relation equation : equations) {
      Variable lhs = byValue.get(equation.lhs());
      Variable rhs = byValue.get(equation.rhs());
      for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
        alone.computeIfAbsent(side, x -> new HashSet<>()).add(equation);
      }
      if (lhs != null && rhs != null) {
        IExpr a = root.apply(equation.lhs());
        IExpr b = root.apply(equation.rhs());
        if (!a.equals(b)) {
          same.put(a, b);
        }
      } else if (lhs != null && lhs.isInteger() || lhs == null && rhs != null && rhs.isInteger()) {
        determined.put(equation, lhs != null ? lhs : rhs);
      }
    }
    reactions.forEach(branches -> branches.forEach(branch -> branch.assignments().forEach(
        a -> alone.computeIfAbsent(a.lhs(), x -> new HashSet<>()).add(a))));
    // 2*y = k determines y if no other equation does
    determined.entrySet().removeIf(entry -> {
      Relation equation = entry.getKey();
      IExpr value = valueOf(entry.getValue());
      IExpr other = equation.lhs().equals(value) ? equation.rhs() : equation.lhs();
      return alone.get(value).size() > 1 && (!other.isFree(S.Derivative, true)
          || used(other).stream().anyMatch(x -> !x.equals(value) && !byValue.get(x).isInput
              && alone.getOrDefault(x, Set.of()).stream().allMatch(e -> e == equation)));
    });
    Map<IExpr, Set<IExpr>> needs = new HashMap<>();
    Set<IExpr> last = new HashSet<>();
    determined.forEach((equation, variable) -> {
      IExpr value = valueOf(variable);
      IExpr other = equation.lhs().equals(value) ? equation.rhs() : equation.lhs();
      Set<IExpr> used = needs.computeIfAbsent(root.apply(value), x -> new HashSet<>());
      used(withoutPre(other)).forEach(x -> used.add(root.apply(x)));
      F.subst(other, x -> {
        if (x.isAST(PRE, 2)) {
          used(x.first()).forEach(y -> last.add(root.apply(y)));
        }
        return x.isAST(DELAY) ? x : F.NIL;
      });
    });
    determined.entrySet().removeIf(entry -> {
      IExpr start = root.apply(valueOf(entry.getValue()));
      Set<IExpr> reached = new HashSet<>();
      Deque<IExpr> open = new ArrayDeque<>(needs.get(start));
      while (!open.isEmpty()) {
        IExpr next = open.pop();
        if (reached.add(next)) {
          open.addAll(needs.getOrDefault(next, Set.of()));
        }
      }
      return !last.contains(start) || !reached.contains(start);
    });
    return determined;
  }

  /**
   * The variables <code>x(t)</code> in an expression, without the ones in <code>pre(...)</code> and
   * <code>delay(...)</code>, which mean an earlier value.
   */
  private Set<IExpr> used(IExpr expr) {
    Set<IExpr> used = new LinkedHashSet<>();
    F.subst(expr, x -> {
      if (byValue.containsKey(x)) {
        used.add(x);
      }
      // the inside of these isn't looked at
      return x.isAST(PRE, 2) || x.isAST(DELAY) ? x : F.NIL;
    });
    return used;
  }

  /** Find the variables of loops and of <code>when</code> which are only used as <code>pre(x)</code>. */
  private void findOnlyBefore(Map<Relation, Variable> loops) {
    loops.values().forEach(variable -> onlyBefore.add(valueOf(variable)));
    reactions.forEach(branches -> branches
        .forEach(branch -> branch.assignments().forEach(a -> onlyBefore.add(a.lhs()))));
    for (Relation equation : equations) {
      Variable variable = loops.get(equation);
      for (IExpr side : List.of(equation.lhs(), equation.rhs())) {
        if (variable == null || !side.equals(valueOf(variable))) {
          onlyBefore.removeAll(used(side));
        }
      }
    }
    reactions.forEach(branches -> branches.forEach(reaction -> {
      onlyBefore.removeAll(used(reaction.condition()));
      Stream.concat(reaction.assignments().stream(), reaction.reinits().stream())
          .forEach(a -> onlyBefore.removeAll(used(a.rhs())));
    }));
  }

  /** Use <code>pre(y)</code> in the other equations in place of <code>x = pre(y)</code>. */
  private void lastValues() {
    for (int i = 0; i < equations.size(); i++) {
      Relation equation = equations.get(i);
      if (byValue.containsKey(equation.lhs()) && equation.rhs().isAST(PRE, 2)
          && !equation.rhs().first().equals(equation.lhs())) {
        equations.replaceAll(e -> e == equation ? e
            : new Relation(F.subst(e.lhs(), equation.lhs(), equation.rhs()),
                F.subst(e.rhs(), equation.lhs(), equation.rhs())));
      }
    }
  }

  static IExpr withoutPre(IExpr expr) {
    return F.subst(expr, x -> x.isAST(PRE, 2) ? withoutPre(x.first()) : F.NIL);
  }

  /** The events which set a variable to the value of an expression that contains it. */
  private void latch(Variable variable, IExpr valueWithPre) {
    IExpr value = withoutPre(valueWithPre);
    IExpr current = valueOf(variable);
    // the variable itself is always its last value
    initialEquations.add(new Relation(F.unaryAST1(START, current),
        F.subst(valueWithPre, x -> x.isAST(PRE, 2) ? x
            : x.equals(current) ? F.unaryAST1(PRE, current) : F.NIL)));
    if (hasInstant(valueWithPre)) {
      if (!addChangesOfInputs(variable, valueWithPre, null)) {
        throw unsupported("edge and change are only possible in the events of " + name
            + ", not in the equation of " + variable.name);
      }
      return;
    }
    if (!variable.isBoolean()) {
      addEvents(variable, value, null, name);
      return;
    }
    IExpr condition = valueWithPre.isAST(S.Boole, 2) ? valueWithPre.first()
        : F.Greater(valueWithPre, F.C1D2);
    IExpr isTrue = lastOf(variable);
    reactions.add(List.of(new Reaction(F.unaryAST1(LATCH, F.And(condition, F.Not(isTrue))),
        List.of(new Relation(current, F.C1)), List.of(), false, true)));
    reactions.add(List.of(new Reaction(F.unaryAST1(LATCH, F.And(F.Not(condition), isTrue)),
        List.of(new Relation(current, F.C0)), List.of(), false, true)));
  }

  /**
   * An equation like <code>2*c.u = x</code> determines the input <code>u</code> of a component,
   * while <code>y = 2*c.u</code> only uses its value. The number of the equations tells them apart.
   */
  private void determineInputs() {
    Set<IExpr> discrete = new HashSet<>();
    reactions.forEach(branches -> branches
        .forEach(branch -> branch.assignments().forEach(a -> discrete.add(a.lhs()))));
    long unknowns = variables.values().stream()
        .filter(v -> !v.isInput && !v.isHeld && !discrete.contains(valueOf(v))).count();
    long excess = equations.size() - unknowns;
    Set<String> candidates = new LinkedHashSet<>(solvedInside);
    candidates.addAll(mentioned);
    for (String input : candidates) {
      if (excess > 0 && variables.get(input).isInput) {
        variables.get(input).isInput = false;
        excess--;
      }
    }
    // the value may also follow from other variables of the component, like p from d = p/T
    List<Variable> others = excess <= 0 ? List.of()
        : variables.values().stream()
            .filter(v -> v.isInput && v.name.indexOf('.') >= 0 && equations.stream()
                .anyMatch(e -> !e.lhs().isFree(valueOf(v)) || !e.rhs().isFree(valueOf(v))))
            .toList();
    if (others.size() <= excess) {
      others.forEach(input -> input.isInput = false);
    }
  }

  static ArgumentTypeException unsupported(String reason) {
    return new ArgumentTypeException(reason);
  }

  /** The value <code>x(t)</code> of a variable. */
  IExpr valueOf(Variable variable) {
    return F.unaryAST1(variable.symbol, time);
  }

  // --------------------------------------------------------------------------------- models

  /** A model or one which it extends, while the elements of a component are added. */
  private final class Layer {
    final SystemModel model;
    final Scope scope;
    /** The values which the enclosing models set, by the names in this model, until they are used. */
    final Map<String, IExpr> modifiers;
    /** The names whose values the <code>extends</code> clause sets. */
    final Set<String> changed;
    /** The model which extends this one, or <code>null</code>. */
    final Layer derived;
    final int depth;
    /** The full names of the parameters which aren't records. */
    final List<String> parameters = new ArrayList<>();
    final List<Declaration> records = new ArrayList<>();
    final List<Declaration> variables = new ArrayList<>();
    final Map<String, IExpr> bindings = new HashMap<>();

    Layer(SystemModel model, Scope scope, Map<String, IExpr> modifiers, Set<String> changed,
        Layer derived, int depth) {
      this.model = model;
      this.scope = scope;
      this.modifiers = modifiers;
      this.changed = changed;
      this.derived = derived;
      this.depth = depth;
    }
  }

  /** The new declaration of an element or class. */
  private record Replacement(Redeclaration element, ModelNames scope) {
  }

  /** The classes and elements of a component, which all the models it extends share. */
  private static final class Instance {
    /** The prefix which the elements of a record get, or the empty string. */
    final String prefix;
    /** The replaced classes by their names. */
    final Map<String, Type> types = new HashMap<>();
    /** The full names of the class of the component and the ones which it extends. */
    final Set<String> classes = new HashSet<>();
    final Map<String, Declaration> elements = new HashMap<>();
    /** The names of the models which are extended. */
    final Set<String> bases = new HashSet<>();

    Instance(String prefix) {
      this.prefix = prefix;
    }
  }

  /** A class with what the place where it was found says about the names in it. */
  private static final class Type {
    final SystemModel model;
    /** The values which the modifiers in its definition set. */
    final Map<String, IExpr> values;
    /** The package through which it was reached, if this one changes something inherited. */
    final Type around;
    /** The component in which the name was looked up, or <code>null</code>. */
    final Scope outer;
    /** The values of the constants with these modifiers. */
    final Map<String, IExpr> constants = new HashMap<>();
    /** The classes in it. */
    final Map<String, Type> members = new HashMap<>();
    private List<Object> key;

    Type(SystemModel model, Map<String, IExpr> values, Type around, Scope outer) {
      this.model = model;
      this.values = values;
      this.around = around;
      this.outer = outer;
    }

    /** Equal lists stand for classes in which all names mean the same. */
    List<Object> key() {
      if (key == null) {
        key = Arrays.asList(model, values, around == null ? null : around.key(), outer);
      }
      return key;
    }

    /** The same class with other values or in another version. */
    Type with(SystemModel newModel, Map<String, IExpr> newValues) {
      return new Type(newModel, newValues, around, outer);
    }

    SystemModel model() {
      return model;
    }

    Map<String, IExpr> values() {
      return values;
    }
  }

  /** The names in the components and in the models which they extend, by the component. */
  private final Map<String, List<Scope>> scopes = new HashMap<>();

  /** A component, and the model in which it is declared. */
  private record LayerPart(Layer layer, Declaration component) {
  }

  /**
   * Add the elements of a model, and the ones of the models which it extends. The variables need the
   * parameters, also the ones in records, and the components need the <code>inner</code> elements, so
   * all of one kind are added before the next ones.
   *
   * @param prefix the name of the component with a dot at the end, or the empty string
   * @param modifiers the values which the enclosing models set, by the names in this model; the
   *        ones which are used are removed
   */
  private void add(Type model, String prefix, Map<String, IExpr> modifiers, int depth,
      Instance instance) {
    List<Layer> layers = new ArrayList<>();
    addLayers(layers, model, prefix, modifiers, Set.of(), null, depth, instance);
    records(layers);
    Set<String> parted = layers.stream().flatMap(layer -> layer.model.components().stream())
        .map(Declaration::baseName).collect(Collectors.toSet());
    layers.forEach(layer -> declareVariables(layer, x -> !dependsOn(x, parted)));
    List<LayerPart> parts = new ArrayList<>();
    layers.forEach(layer -> layer.model.components()
        .forEach(component -> parts.add(new LayerPart(layer, component))));
    // an outer component is one around this model, and the others may use the inner ones; the
    // condition of a component may contain the parameters of other ones
    List<String> order = List.of("outer", "inner", "");
    parts.sort(Comparator
        .comparing((LayerPart part) -> order.indexOf(part.component().scoping()))
        .thenComparing(part -> dependsOn(part.component(), parted)));
    while (!parts.isEmpty()) {
      addPart(parts.get(0), parts);
    }
    layers.forEach(layer -> declareVariables(layer, x -> dependsOn(x, parted)));
    List<Runnable> starts = new ArrayList<>();
    for (Layer layer : layers) {
      for (Declaration variable : layer.variables) {
        String id = variable.baseName();
        IExpr binding = layer.modifiers.remove(id);
        if (binding != null && variable.isFinal()) {
          throw unsupported("the value of " + prefix + variable.name() + " can't be changed");
        }
        if (binding != null) {
          layer.bindings.put(id, binding);
        }
        IExpr start = layer.modifiers.remove(id + ".start");
        IExpr fixed = layer.modifiers.remove(id + ".fixed");
        IExpr select = layer.modifiers.get(id + ".stateSelect");
        IExpr min = layer.modifiers.get(id + ".min");
        IExpr max = layer.modifiers.get(id + ".max");
        if (variable.isFlow()) {
          // the equations of all components use them
          postpone(connecting, () -> directions(variable, layer.scope, min, max));
        }
        starts.add(() -> {
          start(variable, layer.scope, unwrapped(start), unwrapped(fixed));
          stateSelect(variable, layer.scope, select);
        });
      }
    }
    layers.forEach(FlatModel::checkModifiers);
    postpone(connecting, () -> layers.forEach(this::addConnections));
    postpone(equating, () -> {
      starts.forEach(Runnable::run);
      layers.forEach(this::addEquations);
    });
  }

  /** Declare the variables of a model for which a condition is true, if they exist. */
  private void declareVariables(Layer layer, Predicate<Declaration> isChosen) {
    for (Declaration variable : layer.model.variables()) {
      if (isChosen.test(variable) && exists(variable, layer.scope, layer.modifiers)) {
        layer.variables.add(variable);
        declare(variable, layer.modifiers.get(variable.baseName()), layer.scope);
      }
    }
  }

  /** Whether the condition of an element contains the name of a component. */
  private static boolean dependsOn(Declaration element, Set<String> components) {
    return element.condition() != null && usesNames(element.condition(), components);
  }

  /** Do something with the current <code>inner</code> elements when all elements are known. */
  private void postpone(List<Runnable> steps, Runnable step) {
    Map<String, String> known = inner;
    steps.add(() -> {
      inner = known;
      step.run();
    });
  }

  /**
   * Add the parameters of a model and of the models which it extends, except for the records.
   *
   * @param layers gets these models, the ones which are extended first
   */
  private void addLayers(List<Layer> layers, Type type, String prefix,
      Map<String, IExpr> modifiers, Set<String> changed, Layer derived, int depth,
      Instance instance) {
    SystemModel original = type.model();
    engine.checkTimeLimit();
    if (depth > MAX_DEPTH) {
      throw unsupported("the components of " + name + " are nested too deeply");
    }
    if (!instance.prefix.isEmpty()) {
      original = withPrefix(original, instance.prefix);
    }
    if (hasInnerOuter(original)) {
      original = withInnerElements(original, modifiers);
    }
    if (!original.isParsed()) {
      throw unsupported("the source code of " + original.name()
          + " has elements which can't be simulated");
    }
    // the variables whose type is a loaded one belong to the other variables
    instance.classes.add(original.name());
    Scope outer = new Scope(prefix, original, Map.of(), instance, type);
    if (derived == null) {
      // the modifiers of the inherited elements may use the outer ones
      registry.withBases(original)
          .forEach(base -> base.components().stream()
              .filter(c -> c.scoping().equals("outer") && inner.containsKey(c.baseName()))
              .forEach(c -> aliases.putIfAbsent(prefix + c.baseName(), inner.get(c.baseName()))));
    }
    replaceClasses(outer, modifiers);
    List<Declaration> redeclared = new ArrayList<>();
    SystemModel model = withoutKnown(registry.withVariables(withReplacedTypes(
        replaceElements(original, outer, modifiers, redeclared), outer, modifiers)), modifiers,
        instance);
    Map<String, InitialValues> initialValues = new HashMap<>();
    model = withOpenParameters(withInitialValues(model, modifiers, initialValues), modifiers);
    Scope scope = new Scope(prefix, model, Map.of(), instance, type);
    if (!prefix.isEmpty()) {
      scopes.computeIfAbsent(prefix.substring(0, prefix.length() - 1), x -> new ArrayList<>())
          .add(scope);
    }
    Layer layer = new Layer(model, scope, modifiers, changed, derived, depth);
    // the modifiers of the inherited elements may use the parameters
    for (Declaration parameter : model.parameters()) {
      if (isRecord(parameter, model)) {
        layer.records.add(parameter);
      } else if (exists(parameter, scope, modifiers)) {
        InitialValues values = initialValues.get(parameter.baseName());
        declareParameter(parameter, scope, modifiers,
            values == null ? null : () -> values.get(parameter.baseName(), scope));
        layer.parameters.add(prefix + parameter.baseName());
      }
    }
    for (Extension extension : model.extendsModels()) {
      Type base = scope.type(extension.model());
      if (base == null) {
        throw unsupported("the model " + extension.model() + " isn't loaded");
      }
      if (!instance.bases.add(base.model().name())) {
        // the elements of a model which is extended twice are the same ones
        continue;
      }
      Map<String, IExpr> values = new HashMap<>(base.values());
      values.putAll(deferredValues(extension.modifiers(), scope));
      for (Declaration element : redeclared) {
        if (declares(base.model(), element.baseName())) {
          values.put(SystemModel.REDECLARE + element.baseName(),
              replacement(new Redeclaration("", element), scope));
        }
      }
      Set<String> own = Set.copyOf(values.keySet());
      override(values, modifiers);
      addLayers(layers, base, prefix, values, own, layer, depth + 1, instance);
    }
    layers.add(layer);
  }

  /**
   * The end of the name of the inner element which is declared together with an outer one. It isn't
   * possible in a name of the source code.
   */
  private static final String INNER = ModelicaParser.INTERNAL_LETTER + "inner";

  private static boolean hasInnerOuter(SystemModel model) {
    return Stream.of(model.parameters(), model.variables(), model.components())
        .flatMap(List::stream).anyMatch(d -> d.scoping().equals(SystemModel.INNER_OUTER));
  }

  /**
   * The model with two elements for one that is an inner and an outer element. The name means the
   * outer one, so the inner one, to which the modifiers belong, gets another name.
   */
  private static SystemModel withInnerElements(SystemModel model, Map<String, IExpr> modifiers) {
    SystemModel.Parts parts = new SystemModel.Parts(model);
    for (List<Declaration> elements : List.of(parts.parameters, parts.variables,
        parts.components)) {
      for (int i = 0; i < elements.size(); i++) {
        Declaration element = elements.get(i);
        if (!element.scoping().equals(SystemModel.INNER_OUTER)) {
          continue;
        }
        String id = element.baseName();
        String size = element.name().substring(id.length());
        elements.set(i, element.withScoping("outer", element.name(), false));
        elements.add(++i, element.withScoping("inner", id + INNER + size, true));
        for (String key : List.copyOf(modifiers.keySet())) {
          if (isPartOf(key, id)) {
            modifiers.put(id + INNER + key.substring(id.length()), modifiers.remove(key));
          }
        }
      }
    }
    return parts.build();
  }

  /** The functions whose value isn't known before the simulation. */
  private static final Set<String> CHANGING =
      Set.of("der", "pre", "initial", "terminal", "sample", "delay", "edge", "change");

  /**
   * The model without the initial equations which give the values of parameters, whose attribute
   * <code>fixed</code> is false, if these values only depend on other parameters.
   *
   * @param values gets the equations by the names of the parameters
   */
  private SystemModel withInitialValues(SystemModel model, Map<String, IExpr> modifiers,
      Map<String, InitialValues> values) {
    Set<String> open = new HashSet<>();
    model.parameters().stream()
        .filter(p -> isFalse(p.modifiers().get("fixed")) && p.value() == null
            && modifiers.keySet().stream().noneMatch(key -> isPartOf(key, p.baseName())))
        .forEach(p -> open.add(p.baseName()));
    if (open.isEmpty()) {
      return model;
    }
    Set<String> changing = new HashSet<>(open);
    // the other parameters which stay unknowns
    addOpenModifiers(changing, modifiers.keySet());
    registry.withBases(model).forEach(base -> {
      Stream.of(base.variables(), base.components()).flatMap(List::stream)
          .forEach(element -> changing.add(element.baseName()));
      base.parameters().stream().filter(p -> isFalse(p.modifiers().get("fixed")))
          .forEach(p -> changing.add(p.baseName()));
      base.extendsModels()
          .forEach(extension -> addOpenModifiers(changing, extension.modifiers().keySet()));
    });
    SystemModel.Parts parts = new SystemModel.Parts(model);
    for (int size = -1; size != open.size() && !open.isEmpty();) {
      size = open.size();
      parts.initialEquations.removeIf(equation -> isInitialValue(
          List.of(new Part(null, List.of(equation), List.of(), List.of(), List.of())), open,
          changing, values));
      parts.blocks.removeIf(block -> block.isInitial() && block.kind() == BlockKind.IF
          && isInitialValue(block.parts(), open, changing, values));
    }
    parts.algorithms.removeIf(algorithm -> algorithm.isInitial()
        && isInitialValue(algorithm, model, open, changing, values));
    if (values.isEmpty()) {
      return model;
    }
    parts.parameters.replaceAll(
        p -> values.containsKey(p.baseName()) ? p.withoutModifier("fixed") : p);
    return parts.build();
  }

  /** Add the names of the elements whose attribute <code>fixed</code> a modifier changes. */
  private static void addOpenModifiers(Set<String> names, Set<String> modifiers) {
    modifiers.stream().filter(key -> key.endsWith(".fixed"))
        .forEach(key -> names.add(key.substring(0, key.indexOf('.'))));
  }

  /** Whether the value of an attribute is <code>false</code> for all elements of an array. */
  private static boolean isFalse(String attribute) {
    return attribute != null && (attribute.equals("false")
        || attribute.equals(Declaration.EACH + "false"));
  }

  /**
   * Whether the equations in the branches only give the values of open parameters, which are removed
   * from the open ones then.
   */
  private boolean isInitialValue(List<Part> branches, Set<String> open,
      Set<String> changing, Map<String, InitialValues> values) {
    Set<String> targets = new HashSet<>();
    for (Part branch : branches) {
      if (!branch.blocks().isEmpty() || !branch.connections().isEmpty()
          || !branch.events().isEmpty()
          || branch.header() != null && usesNames(branch.header(), changing)) {
        return false;
      }
      Set<String> own = new HashSet<>();
      for (Equation equation : branch.equations()) {
        for (String target : targets(equation)) {
          if (!target.isEmpty() && (!open.contains(target) || !own.add(target))) {
            return false;
          }
        }
        if (usesNames(equation.rhs(), changing)) {
          return false;
        }
      }
      targets.addAll(own);
    }
    if (targets.isEmpty()) {
      return false;
    }
    InitialValues equations = new InitialValues(branches);
    targets.forEach(target -> values.put(target, equations));
    open.removeAll(targets);
    changing.removeAll(targets);
    return true;
  }

  /** Whether an algorithm only gives the values of open parameters, like {@link #isInitialValue}. */
  private boolean isInitialValue(Algorithm algorithm, SystemModel model, Set<String> open,
      Set<String> changing, Map<String, InitialValues> values) {
    Set<String> targets = Procedure.targets(algorithm.statements());
    Set<String> others = new HashSet<>(changing);
    others.removeAll(targets);
    List<Declaration> parameters =
        model.parameters().stream().filter(p -> targets.contains(p.baseName())).toList();
    if (targets.isEmpty() || !open.containsAll(targets)
        || parameters.stream().anyMatch(p -> p.size() != null)
        || usesNames(algorithm.statements(), others)) {
      return false;
    }
    InitialValues statements = new InitialValues(List.of()) {
      @Override
      void read(Scope scope) {
        Procedure procedure = new Procedure("an initial algorithm of " + model.name(), scope,
            time, FlatModel.this::comparedAsTruthValues, FlatModel.this::callValue, engine);
        parameters.forEach(p -> {
          // it is the value until a statement sets another one
          String start = p.modifiers().get("start");
          procedure.declare(p.baseName(), p.type(), null, procedure.openValue(p.baseName(),
              start == null ? defaultValue(p.type()) : expression(start, scope)));
        });
        procedure.execute(algorithm.statements());
        targets.forEach(target -> values.put(target,
            F.subst(procedure.result(target), time, START_TIME)));
      }
    };
    targets.forEach(target -> values.put(target, statements));
    open.removeAll(targets);
    changing.removeAll(targets);
    return true;
  }

  /** The value of an element whose declaration doesn't give one. */
  private static IExpr defaultValue(String type) {
    return switch (type) {
      case "Boolean" -> S.False;
      case "String" -> F.stringx("");
      default -> F.C0;
    };
  }

  /** Whether one of the names is in statements, or a function whose value may change. */
  private static boolean usesNames(List<Statement> statements, Set<String> names) {
    return statements.stream()
        .anyMatch(statement -> statement.kind() == StatementKind.WHEN
            || statement.kind() == StatementKind.CALL
            || statement.value() != null && usesNames(statement.value(), names)
            || statement.branches().stream()
                .anyMatch(branch -> usesNames(branch.statements(), names)
                    || branch.header() != null && !branch.header().isEmpty()
                        && usesNames(statement.kind() == StatementKind.FOR
                            ? branch.header().substring(branch.header().indexOf(" in ") + 4)
                            : branch.header(), names)));
  }

  /** The variables on the left side of an equation, with an empty string for one that is left out. */
  private static List<String> targets(Equation equation) {
    List<String> targets = ModelicaParser.parseTargets(equation.lhs());
    return targets == null ? List.of(equation.lhs()) : targets;
  }

  /** Initial equations or statements which give the values of parameters. */
  private class InitialValues {
    final List<Part> branches;
    /** The values by the names of the parameters, <code>null</code> before they are needed. */
    Map<String, IExpr> values = null;

    InitialValues(List<Part> branches) {
      this.branches = branches;
    }

    /** @return <code>null</code> if the branch which is used doesn't give this value */
    IExpr get(String parameter, Scope scope) {
      if (values == null) {
        values = new HashMap<>();
        read(scope);
      }
      return values.get(parameter);
    }

    void read(Scope scope) {
      for (Part branch : branches) {
        if (branch.header() == null
            || scope.known(expression(branch.header(), scope)).isTrue()) {
          branch.equations().forEach(equation -> read(equation, scope));
          break;
        }
      }
    }

    private void read(Equation equation, Scope scope) {
      List<String> targets = targets(equation);
      List<IExpr> results = ModelicaParser.parseResults(equation.rhs(), time, scope);
      if (results.size() < targets.size()) {
        throw unsupported("there aren't " + targets.size() + " values in " + equation.rhs());
      }
      for (int i = 0; i < targets.size(); i++) {
        values.put(targets.get(i), F.subst(results.get(i), time, START_TIME));
      }
    }
  }

  /** The time at the start of a simulation in the values of parameters. */
  static final ISymbol START_TIME = F.Dummy("startTime");

  /** Whether one of the names is in an expression, or a function whose value may change. */
  private static boolean usesNames(String expression, Set<String> names) {
    boolean[] isUsed = new boolean[1];
    ModelicaParser.mapNames(expression, name -> {
      int dot = name.indexOf('.');
      isUsed[0] |= names.contains(dot < 0 ? name : name.substring(0, dot));
      return name;
    }, function -> {
      isUsed[0] |= CHANGING.contains(function);
      return function;
    });
    return isUsed[0];
  }

  /**
   * The model with the parameters whose attribute <code>fixed</code> is false among the variables: the
   * initial equations determine them.
   */
  private SystemModel withOpenParameters(SystemModel model, Map<String, IExpr> modifiers) {
    SystemModel.Parts parts = new SystemModel.Parts(model);
    boolean isChanged = parts.parameters.removeIf(parameter -> {
      IExpr fixed = modifiers.get(parameter.baseName() + ".fixed");
      IExpr isFixed = fixed == null ? null : knownIfDeclared(fixed);
      boolean isOpen = fixed == null ? isFalse(parameter.modifiers().get("fixed"))
          : isFixed != null && isFixed.isFalse();
      if (isOpen || isFixed != null && isFixed.isTrue()) {
        modifiers.remove(parameter.baseName() + ".fixed");
      }
      if (isOpen) {
        parts.variables.add(parameter);
      }
      return isOpen;
    });
    return isChanged ? parts.build() : model;
  }

  /** The model without the elements which another base of the same component has declared, too. */
  private static SystemModel withoutKnown(SystemModel model, Map<String, IExpr> modifiers,
      Instance instance) {
    SystemModel.Parts parts = new SystemModel.Parts(model);
    boolean isChanged = false;
    for (List<Declaration> elements : List.of(parts.parameters, parts.variables,
        parts.components)) {
      isChanged |= elements.removeIf(element -> {
        String id = element.baseName();
        Declaration known = instance.elements.putIfAbsent(id, element);
        boolean isSame = known != null && known.type().equals(element.type())
            && known.name().equals(element.name()) && known.prefix().equals(element.prefix());
        if (isSame) {
          modifiers.keySet().removeIf(key -> key.equals(id) || key.startsWith(id + "."));
        }
        return isSame;
      });
    }
    return isChanged ? parts.build() : model;
  }

  /** Whether a model has an element, which it may have inherited. */
  private boolean declares(SystemModel model, String id) {
    return registry.withBases(model).stream()
        .flatMap(
            base -> Stream.of(base.parameters(), base.variables(), base.components()))
        .flatMap(List::stream).anyMatch(d -> d.baseName().equals(id));
  }

  private IExpr replacement(Redeclaration element, ModelNames scope) {
    replacements.add(new Replacement(element, scope));
    return F.unaryAST1(REDECLARE, F.ZZ(replacements.size() - 1));
  }

  private Replacement replacement(IExpr value) {
    return replacements.get(value.first().toIntDefault());
  }

  /** Use the classes which the modifiers give in the place of the ones of a model. */
  private void replaceClasses(Scope scope, Map<String, IExpr> modifiers) {
    SystemModel model = scope.model;
    Map<String, Type> types = scope.instance.types;
    for (String key : List.copyOf(modifiers.keySet())) {
      if (!key.startsWith(SystemModel.REDECLARE)) {
        continue;
      }
      Replacement replacement = replacement(modifiers.get(key));
      String id = key.substring(SystemModel.REDECLARE.length());
      SystemModel old = replacement.element().kind().isEmpty() ? null : registry.member(model, id);
      if (old != null) {
        modifiers.remove(key);
        types.putIfAbsent(id, newType(replacement, old, scope));
        hasReplacedClasses = true;
      }
    }
    // a class which this model redeclares may be replaced again
    for (SystemModel type : model.classes()) {
      if (type.variation().isRedeclared()) {
        String id = type.name().substring(model.name().length() + 1);
        types.putIfAbsent(id, new Type(type, Map.of(), scope.self.around, scope));
        hasReplacedClasses = true;
      }
    }
  }

  /**
   * The class which a modifier gives in the place of another one.
   *
   * @param scope the names which are known where the old class is declared
   */
  private Type newType(Replacement replacement, SystemModel old, ModelNames scope) {
    checkReplaceable(old.variation(), old.name());
    Declaration element = replacement.element().declaration();
    boolean isPredefined = registry.isPredefined(element.type(), replacement.scope().model);
    Type type = isPredefined ? null : replacement.scope().type(element.type());
    if (type == null && !isPredefined) {
      throw unsupported("the model " + element.type() + " isn't loaded");
    }
    if (isPredefined || element.size() != null || !element.prefix().isEmpty()) {
      type = alias(replacement, type);
    }
    Map<String, IExpr> values = new HashMap<>(type.values());
    if (old.variation().constraint() != null) {
      values.putAll(deferredValues(
          ModelicaParser.parseConstraint(old.variation().constraint()).modifiers(), scope));
    }
    values.putAll(deferredValues(element.modifiers(), replacement.scope()));
    return type.with(type.model(), values);
  }

  /**
   * The class which <code>redeclare type A = Real[3]</code> gives in the place of another one.
   *
   * @param type the class after the equals sign, <code>null</code> for a predefined type
   */
  private Type alias(Replacement replacement, Type type) {
    Declaration element = replacement.element().declaration();
    ModelNames scope = replacement.scope();
    if (type != null && !SystemModelRegistry.isAlias(type.model())) {
      throw unsupported("the class " + element.baseName() + " can't be replaced by "
          + (element.size() != null ? "an array of " : element.prefix() + " ") + element.type());
    }
    String size = element.size() == null ? "" : "[" + sizeText(element.size(), scope) + "]";
    Map<String, IExpr> attributes = new HashMap<>();
    Declaration variable = withPredefinedType(new Declaration(false, false, element.prefix(),
        element.type(), "x" + size, Map.of(), null), type, attributes);
    SystemModel.Parts parts =
        new SystemModel.Parts(scope.model.name() + "." + element.baseName());
    parts.specialization = replacement.element().kind();
    parts.extendsModels.add(
        new Extension(variable.prefix(), variable.type(), variable.size(), Map.of()));
    Map<String, IExpr> values = new HashMap<>();
    attributes.forEach((key, x) -> values.put(key.substring(2), x));
    return new Type(parts.build(), values, scope.self.around, scope.innermost());
  }

  /** The size of an array as numbers, with <code>:</code> for the ones which aren't given. */
  private String sizeText(String size, ModelNames scope) {
    return Arrays.stream(ModelicaParser.parseSize(size, time, scope))
        .mapToObj(n -> n < 0 ? ":" : Integer.toString(n)).collect(Collectors.joining(", "));
  }

  /**
   * The model with the types of its variables which another model or package replaced.
   *
   * @param modifiers gets the attributes of these types
   */
  private SystemModel withReplacedTypes(SystemModel model, ModelNames scope,
      Map<String, IExpr> modifiers) {
    SystemModel.Parts parts = new SystemModel.Parts(model);
    boolean isChanged = false;
    for (List<Declaration> elements : List.of(parts.parameters, parts.variables,
        parts.components)) {
      for (int i = 0; i < elements.size(); i++) {
        Declaration element = elements.get(i);
        Declaration replaced = withReplacedType(element, scope, modifiers);
        if (replaced != element) {
          elements.set(i, replaced);
          isChanged = true;
        }
      }
    }
    return isChanged ? parts.build() : model;
  }

  /**
   * The element with the predefined type if its type is a class which was replaced; otherwise the
   * <code>element</code> itself.
   *
   * @param modifiers gets the attributes of the type
   */
  private Declaration withReplacedType(Declaration element, ModelNames scope,
      Map<String, IExpr> modifiers) {
    if (registry.isPredefined(element.type(), scope.model)
        || TableSignal.isTable(element.type())) {
      return element;
    }
    SystemModel declared = registry.find(element.type(), scope.model);
    Type type = declared == null ? null : scope.type(element.type());
    if (type == null || type.model() == declared && type.values().isEmpty()) {
      return element;
    }
    if (!SystemModelRegistry.isAlias(type.model())) {
      if (!SystemModelRegistry.isAlias(declared)) {
        return element;
      }
      type.values().forEach((key, x) -> addAttribute(element, key, x, modifiers));
      return element.withType(element.prefix(), type.model().name(), element.name(),
          element.modifiers());
    }
    return withPredefinedType(element, type, modifiers);
  }

  /**
   * An element whose type is a class like <code>type A = Real[3](start = 1)</code>, with the
   * predefined type, the prefix and the size.
   *
   * @param declared the class, <code>null</code> if the element already has a predefined type
   * @param modifiers gets the attributes of the class
   */
  private Declaration withPredefinedType(Declaration element, Type declared,
      Map<String, IExpr> modifiers) {
    Type type = declared;
    String prefix = element.prefix();
    String size = element.size();
    String typeName = element.type();
    for (int depth = 0; !SystemModel.isVariableType(typeName); depth++) {
      if (type == null || depth > MAX_DEPTH || !SystemModelRegistry.isAlias(type.model())) {
        throw unsupported(
            "the type of " + element.baseName() + " can't be simulated: " + typeName);
      }
      SystemModel alias = type.model();
      ModelNames names = new ModelNames(alias, type);
      Extension base = alias.extendsModels().get(0);
      type.values().forEach((key, x) -> addAttribute(element, key, x, modifiers));
      deferredValues(base.modifiers(), names)
          .forEach((key, x) -> addAttribute(element, key, x, modifiers));
      prefix = prefix.isEmpty() ? base.prefix() : prefix;
      if (base.size() != null) {
        size = (size == null ? "" : size + ", ") + sizeText(base.size(), names);
      }
      typeName = alias.isEnumeration() ? "Integer" : base.model();
      type = registry.isPredefined(typeName, alias) ? null : names.type(typeName);
      if (type != null && SystemModel.isVariableType(typeName)) {
        typeName = "." + type.model().name();
      }
    }
    return element.withType(prefix, typeName,
        size == null ? element.name() : element.baseName() + "[" + size + "]",
        element.modifiers());
  }

  /** Add an attribute of the type of an element, whose own modifiers win. */
  private static void addAttribute(Declaration element, String attribute, IExpr value,
      Map<String, IExpr> modifiers) {
    if (!element.modifiers().containsKey(attribute)) {
      modifiers.putIfAbsent(element.baseName() + "." + attribute, value);
    }
  }

  private static void checkReplaceable(Variation variation, String fullName) {
    if (!variation.isReplaceable()) {
      throw unsupported(fullName + " isn't replaceable");
    }
  }

  /**
   * A model with the declarations which the modifiers give in the place of its own ones.
   *
   * @param redeclared gets the elements which replace inherited ones; they aren't in the result
   */
  private SystemModel replaceElements(SystemModel model, Scope scope,
      Map<String, IExpr> modifiers, List<Declaration> redeclared) {
    SystemModel.Parts parts = new SystemModel.Parts(model);
    boolean isChanged = false;
    for (List<Declaration> elements : List.of(parts.parameters, parts.variables,
        parts.components)) {
      for (int i = elements.size() - 1; i >= 0; i--) {
        Declaration element = elements.get(i);
        IExpr value = modifiers.remove(SystemModel.REDECLARE + element.baseName());
        if (value != null) {
          checkReplaceable(element.variation(), scope.prefix + element.baseName());
          element = replaced(element, replacement(value), scope, modifiers);
          elements.set(i, element);
          isChanged = true;
        }
        if (element.variation().isRedeclared()) {
          redeclared.add(0, elements.remove(i));
          isChanged = true;
        }
      }
    }
    return isChanged ? parts.build() : model;
  }

  /** The new declaration of an element. The values of its modifiers are added to the other ones. */
  private Declaration replaced(Declaration old, Replacement replacement, Scope scope,
      Map<String, IExpr> modifiers) {
    Declaration element = replacement.element().declaration();
    String id = old.baseName();
    ModelNames outer = replacement.scope();
    String typeName = element.type();
    if (!registry.isPredefined(typeName, outer.model) && !TableSignal.isTable(typeName)) {
      Type type = outer.type(typeName);
      if (type == null) {
        throw unsupported("the component " + scope.prefix + id + " is a " + typeName
            + ", which isn't a loaded model");
      }
      typeName = type.model().name();
      type.values().forEach((key, x) -> modifiers.putIfAbsent(id + "." + key, x));
    }
    deferredValues(element.modifiers(), outer)
        .forEach((key, x) -> modifiers.putIfAbsent(id + "." + key, x));
    if (element.value() != null) {
      modifiers.putIfAbsent(id, defer(() -> expression(element.value(), outer)));
    }
    String size = old.size();
    if (element.size() != null) {
      size = sizeText(element.size(), outer);
    }
    String constraint = old.variation().constraint();
    return old.withType(element.prefix().isEmpty() ? old.prefix() : element.prefix(), typeName,
        size == null ? id : id + "[" + size + "]", constraint == null ? old.modifiers()
            : ModelicaParser.parseConstraint(constraint).modifiers());
  }

  /** Add the records of parameters, and bring the parameters into the order of the models. */
  private void records(List<Layer> layers) {
    for (Layer layer : layers) {
      layer.records.forEach(
          parameter -> addPart(new LayerPart(layer, parameter), new ArrayList<>()));
    }
    for (Layer layer : layers) {
      for (String parameter : layer.parameters) {
        int[] dimensions;
        try {
          dimensions = dimensionsOf(parameter);
        } catch (ArgumentTypeException declaredLater) {
          continue;
        }
        for (String element : names(parameter, dimensions)) {
          parameters.put(element, parameters.remove(element));
        }
      }
      for (Declaration record : layer.records) {
        String fullName = layer.scope.prefix + record.baseName();
        List.copyOf(parameters.keySet()).stream().filter(id -> isPartOf(id, fullName))
            .forEach(id -> parameters.put(id, parameters.remove(id)));
      }
    }
  }

  /**
   * Add a component after the other ones which its condition names.
   *
   * @param open the components which aren't added yet
   */
  private void addPart(LayerPart part, List<LayerPart> open) {
    open.remove(part);
    Declaration component = part.component();
    Layer layer = part.layer();
    if (component.condition() != null) {
      for (LayerPart other : List.copyOf(open)) {
        if (open.contains(other)
            && dependsOn(component, Set.of(other.component().baseName()))) {
          addPart(other, open);
        }
      }
    }
    if (exists(component, layer.scope, layer.modifiers)) {
      component(component, layer.model, layer.scope, layer.modifiers, layer.depth);
    }
  }

  /** Check that a model which is extended has the elements whose values are set. */
  private static void checkModifiers(Layer layer) {
    if (layer.derived != null) {
      // what this model used isn't left for the ones which extend it
      layer.derived.modifiers.keySet().retainAll(layer.modifiers.keySet());
      for (String key : layer.changed) {
        if (layer.modifiers.containsKey(key) && !isAttribute(key)) {
          throw unsupported("the model " + layer.model.name() + " has no parameter " + key);
        }
      }
    }
  }

  /**
   * Whether only the connections of a block are read. Its equations follow when all connections are
   * known, on which their conditions may depend.
   */
  private boolean isReadingConnections = false;

  private void addConnections(Layer layer) {
    layer.model.connections().forEach(connection -> connect(connection, layer.scope));
    isReadingConnections = true;
    try {
      for (Block block : layer.model.blocks()) {
        if (isConnecting(block)) {
          block(block, layer.scope);
        }
      }
    } finally {
      isReadingConnections = false;
    }
  }

  /** The start of the names of functions like <code>Connections.root</code>. */
  private static final String CONNECTIONS = "Connections.";

  /** The function which an overdetermined record of a connector has. */
  private static final String EQUALITY_CONSTRAINT = "equalityConstraint";

  /** Whether a block belongs to the connections, which are read before the equations. */
  private static boolean isConnecting(Block block) {
    return block.kind() == SystemModel.BlockKind.CALL
        && block.parts().get(0).header().startsWith(CONNECTIONS)
        || block.parts().stream().anyMatch(part -> !part.connections().isEmpty()
            || part.blocks().stream().anyMatch(FlatModel::isConnecting));
  }

  /** Read <code>Connections.branch(a.r, b.r)</code> or one of the functions for roots. */
  private void addToGraph(String call, Scope scope) {
    String function = call.substring(CONNECTIONS.length(), call.indexOf('(')).trim();
    List<String> arguments =
        ModelicaParser.arguments(call.substring(call.indexOf('(') + 1, call.lastIndexOf(')')));
    List<String> names = new ArrayList<>();
    int records = function.equals("branch") ? 2 : 1;
    for (int i = 0; i < Math.min(records, arguments.size()); i++) {
      IExpr name = ModelicaParser.parseReference(arguments.get(i), time, scope);
      if (removed.stream()
          .anyMatch(component -> isPartOf(canonical(scope.prefix + name), component))) {
        return;
      }
      names.add(canonical(scope.prefix + name));
    }
    boolean hasPriority = function.equals("potentialRoot") && arguments.size() == 2;
    if (names.size() < records || arguments.size() > records && !hasPriority) {
      throw unsupported("not the arguments of " + call);
    }
    switch (function) {
      case "branch" -> graph.branch(names.get(0), names.get(1));
      case "root" -> graph.root(names.get(0));
      case "potentialRoot" -> graph.potentialRoot(names.get(0), !hasPriority ? null
          : scope.known(expression(arguments.get(1).replaceFirst("^priority\\s*=", ""), scope))
              .toIntDefault());
      default -> throw unsupported("not a function for overdetermined connectors: " + call);
    }
  }

  /**
   * Add the equations of the connected overdetermined records. A connection which would close a loop
   * only has the ones which the record gives by its function <code>equalityConstraint</code>.
   */
  private void connectRecords(Scope scope) {
    graph.build().forEach((ends, isInTree) -> {
      String first = ends.get(0);
      String second = ends.get(1);
      if (isInTree) {
        for (String variable : List.copyOf(variables.keySet())) {
          if (variable.startsWith(first + ".")) {
            connectSignals(variable, second + variable.substring(first.length()), "");
          }
        }
        return;
      }
      Type type = overdetermined.get(first);
      Type function = member(type, EQUALITY_CONSTRAINT);
      List<IExpr> values = List.of(scope.apply(first, 0), scope.apply(second, 0));
      for (IExpr rest : ModelicaArrays.flat(call(function, values, Map.of()).get(0))) {
        equations.add(new Relation(F.C0, rest));
      }
    });
  }

  private void block(Block block, Scope scope) {
    references.clear();
    initial = block.isInitial() ? S.True : INITIAL;
    block(block, scope, block.isInitial() ? initialEquations : equations);
    if (!block.isInitial()) {
      mention(scope);
    }
    initial = INITIAL;
  }

  private void addEquations(Layer layer) {
    SystemModel model = layer.model;
    Scope scope = layer.scope;
    initial = INITIAL;
    for (Declaration variable : layer.variables) {
      IExpr binding = unwrapped(layer.bindings.get(variable.baseName()));
      if (binding != null) {
        IExpr value = scope.valueOf(variable.baseName());
        for (Variable element : elements(scope.prefix + variable.baseName())) {
          element.isInput = false;
        }
        equate(value, value.isList() ? ModelicaArrays.map(value, binding, (x, y) -> y) : binding,
            null, equations, scope.prefix + variable.name());
      } else if (variable.value() != null) {
        equation(new Equation(variable.baseName(), variable.value()), scope);
      }
    }
    model.equations().forEach(equation -> equation(equation, scope));
    initial = S.True;
    for (Equation equation : model.initialEquations()) {
      equation(equation, scope, initialEquations);
    }
    for (Block block : model.blocks()) {
      block(block, scope);
    }
    model.events().forEach(event -> event(event, scope));
    for (Algorithm algorithm : model.algorithms()) {
      initial = algorithm.isInitial() ? S.True : INITIAL;
      algorithm(algorithm, scope);
    }
    initial = S.False;
  }

  private void event(Event event, Scope scope) {
    IExpr outer = initial;
    initial = INITIAL;
    Branch first = event.branches().get(0);
    IExpr clock = expression(first.condition(), scope);
    if (isClock(clock)) {
      if (event.branches().size() > 1 || !first.reinits().isEmpty()
          || first.terminate() != null) {
        throw unsupported("a when equation of " + scope.model.name()
            + " with a clock can only have equations, and no other branch");
      }
      int count = equations.size();
      first.assignments().forEach(equation -> equation(equation, scope));
      first.blocks().forEach(block -> block(block, scope));
      equations.subList(count, equations.size()).forEach(e -> clocks.put(e, clock));
      initial = outer;
      return;
    }
    List<Reaction> branches = new ArrayList<>();
    for (Branch branch : event.branches()) {
      List<Relation> assignments = relations(branch.assignments(), scope);
      branch.blocks().forEach(block -> block(block, scope, assignments));
      branches.add(new Reaction(triggers(expression(branch.condition(), scope)), assignments,
          relations(branch.reinits(), scope), branch.terminate() != null));
    }
    reactions.add(branches);
    initial = outer;
  }

  // --------------------------------------------------------------------------------- elements

  private boolean isRecord(Declaration element, SystemModel model) {
    if (SystemModel.isVariableType(element.type())
        || registry.variable(element, model) != null) {
      return false;
    }
    SystemModel type = registry.find(element.type(), model);
    return type != null && isRecord(type);
  }

  private boolean isRecord(SystemModel type) {
    return type.isRecord() || isComplex(type);
  }

  /** The elements of a complex number. */
  private static final List<String> PARTS = List.of("re", "im");

  /** Whether a class is the one of the complex numbers, or <code>A = input Complex</code>. */
  private boolean isComplex(SystemModel type) {
    return registry.withBases(type).stream()
        .anyMatch(base -> base.name().equals(ModelicaComplex.NAME) && base.isRecord()
            && Stream.of(base.parameters(), base.variables()).flatMap(List::stream)
                .map(Declaration::name).toList().equals(PARTS));
  }

  /** The value of a record for the ones of its elements. */
  private IExpr recordValue(SystemModel type, IAST elements) {
    return isComplex(type) ? ModelicaComplex.of(elements.arg1(), elements.arg2()) : elements;
  }

  /**
   * Whether an element is a new one of this component. It isn't if its condition is false, or if it is
   * an <code>outer</code> one.
   */
  private boolean exists(Declaration element, Scope scope, Map<String, IExpr> modifiers) {
    String id = element.baseName();
    String fullName = scope.prefix + id;
    if (element.scoping().equals("outer")) {
      String target = inner.get(id);
      if (target == null) {
        throw unsupported("the element " + fullName + " is an outer one, but no model around it has "
            + "an inner element with this name");
      }
      aliases.put(fullName, target);
      return false;
    }
    if (element.scoping().equals("inner")) {
      inner.put(id.endsWith(INNER) ? id.substring(0, id.length() - INNER.length()) : id, fullName);
    }
    if (element.condition() == null) {
      return true;
    }
    IExpr condition = scope.known(expression(element.condition(), scope));
    if (!condition.isTrue() && !condition.isFalse()) {
      throw unsupported("not a condition of " + fullName + ": " + element.condition());
    }
    if (condition.isFalse()) {
      removed.add(fullName);
      components.add(fullName);
      modifiers.keySet().removeIf(key -> key.equals(id) || key.startsWith(id + "."));
    }
    return condition.isTrue();
  }

  /** The value of a modifier, or the one which it gives to each element of an array. */
  private IExpr unwrapped(IExpr modifier) {
    IExpr value = resolved(modifier);
    return value != null && value.isAST(EACH, 2) ? value.first() : value;
  }

  /**
   * The size of an array whose declaration leaves it open, which is the one of its value. Some names
   * in the value may not be known yet.
   */
  private void sizeOfValue(int[] dimensions, IExpr modifier, String text, Scope scope) {
    String source = modifier == null ? text
        : modifier.isAST(DEFERRED, 2) ? deferredTexts.get(modifier.first().toIntDefault()) : null;
    if (dimensions.length == 1 && dimensions[0] < 0 && source != null) {
      dimensions[0] = ModelicaParser.elementCount(source);
    }
    if (Arrays.stream(dimensions).allMatch(dimension -> dimension >= 0)) {
      return;
    }
    IExpr value = ifKnown(modifier != null ? modifier
        : text != null ? defer(() -> expression(text, scope)) : null);
    int[] actual = value == null ? new int[0] : ModelicaArrays.dimensions(value);
    for (int i = 0; i < Math.min(dimensions.length, actual.length); i++) {
      if (dimensions[i] < 0) {
        dimensions[i] = actual[i];
      }
    }
  }

  private IExpr defer(Supplier<IExpr> value, String text) {
    IExpr modifier = defer(value);
    deferredTexts.put(deferred.size() - 1, text);
    return modifier;
  }

  private IExpr defer(Supplier<IExpr> value) {
    deferred.add(value);
    return F.unaryAST1(DEFERRED, F.ZZ(deferred.size() - 1));
  }

  /** The value of a modifier, for which all elements of the models around it are declared now. */
  private IExpr resolved(IExpr value) {
    return value != null && value.isAST(DEFERRED, 2)
        ? resolved(deferred.get(value.first().toIntDefault()).get())
        : value;
  }

  /** @param initial gives the value from the initial equations, or <code>null</code> */
  private void declareParameter(Declaration parameter, Scope scope,
      Map<String, IExpr> modifiers, Supplier<IExpr> initial) {
    String id = parameter.baseName();
    String fullName = scope.prefix + id;
    IExpr value = modifiers.remove(id);
    IExpr start = modifiers.remove(id + ".start");
    if (value != null && parameter.isFinal()) {
      throw unsupported("the value of " + fullName + " can't be changed");
    }
    // without a value the start value is the one of a parameter
    IExpr modifier = parameter.value() == null && value == null ? start : value;
    String text = parameter.value() != null ? parameter.value()
        : parameter.modifiers().get("start");
    Supplier<IExpr> declared = modifier != null ? () -> unwrapped(modifier)
        : text != null ? () -> expression(text, scope)
        : initial == null ? null
        : () -> defaultValue(parameter.type());
    Supplier<IExpr> definition = declared == null ? null : () -> outsideOfBranches(() -> {
      IExpr first = initial == null ? null : initial.get();
      return first == null ? declared.get() : first;
    });
    if (parameter.size() == null) {
      add(new Parameter(fullName, parameter.type(), parameter.isConstant(), null, definition));
      return;
    }
    if (parameters.containsKey(fullName) || !components.add(fullName)) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    openArrays.put(fullName, () -> {
      IExpr changed = parameter.isConstant() ? null : givenArray(fullName);
      IExpr values = changed != null ? changed : definition == null ? null : definition.get();
      int[] dimensions = ModelicaParser.parseSize(parameter.size(), time, scope);
      int[] given = values == null ? null : ModelicaArrays.dimensions(values);
      for (int i = 0; i < dimensions.length; i++) {
        if (dimensions[i] < 0) {
          if (given == null || i >= given.length) {
            throw unsupported("the size of the array " + fullName + " isn't known");
          }
          dimensions[i] = given[i];
        }
      }
      if (given != null && !ModelicaArrays.hasDimensions(values, dimensions, 0)) {
        throw unsupported("not the values of " + fullName + ": " + values);
      }
      arrays.put(fullName, dimensions);
      List<IExpr> elements = given == null ? null : ModelicaArrays.flat(values);
      int i = 0;
      for (String element : names(fullName, dimensions)) {
        add(new Parameter(element, parameter.type(), parameter.isConstant(),
            elements == null ? values : elements.get(i++), null));
      }
    });
  }

  /** The value which is given for a whole array of parameters, or <code>null</code>. */
  private IExpr givenArray(String fullName) {
    for (Map.Entry<IExpr, IExpr> entry : given.entrySet()) {
      if (entry.getValue().isList()
          && Simulation.nameOf(entry.getKey(), Set.of(fullName), engine) != null) {
        return entry.getValue();
      }
    }
    return null;
  }

  /**
   * The values of the elements of an array, or the one of a single variable or parameter.
   *
   * @param names the names of all variables or of all parameters
   * @return <code>null</code> if there is no variable or parameter with this name
   */
  Map<String, IExpr> elements(IExpr key, IExpr value, Set<String> names) {
    String single = Simulation.nameOf(key, names, engine);
    if (single != null) {
      return Map.of(single, value);
    }
    String array = Simulation.nameOf(key, arrays.keySet(), engine);
    List<String> elements = array == null ? List.of() : names(array, arrays.get(array));
    if (array == null || !names.containsAll(elements)) {
      return null;
    }
    if (!ModelicaArrays.hasDimensions(value, arrays.get(array), 0)) {
      throw unsupported("not the values of " + array + ": " + value);
    }
    Map<String, IExpr> values = new LinkedHashMap<>();
    Iterator<IExpr> rest = ModelicaArrays.flat(value).iterator();
    elements.forEach(element -> values.put(element, rest.next()));
    return values;
  }

  private void add(Parameter parameter) {
    if (parameters.containsKey(parameter.name) || arrays.containsKey(parameter.name)) {
      throw unsupported("the name is declared twice: " + parameter.name);
    }
    parameters.put(parameter.name, parameter);
    bySymbol.put(parameter.symbol, parameter);
    checkSize();
  }

  private void checkSize() {
    if (variables.size() + parameters.size() > MAX_VARIABLES) {
      throw unsupported("the model has too many variables: " + name);
    }
  }

  /** The names of the elements of an array, or the one of a single variable. */
  private static List<String> names(String fullName, int[] dimensions) {
    return ModelicaArrays.flat(elementNames(fullName, dimensions)).stream().map(IExpr::toString)
        .toList();
  }

  /** The array of the names of the elements, or the name of a single variable. */
  private static IExpr elementNames(String id, int[] dimensions) {
    if (dimensions == null) {
      return F.stringx(id);
    }
    List<IExpr> subscripts = new ArrayList<>();
    for (int dimension : dimensions) {
      subscripts.add(ModelicaArrays.numbers(dimension));
    }
    return ModelicaArrays.elementNames(F.stringx(id), subscripts, dimensions);
  }

  /** The name of the element which an <code>outer</code> one stands for, or the name itself. */
  private String canonical(String fullName) {
    for (Map.Entry<String, String> alias : aliases.entrySet()) {
      if (isPartOf(fullName, alias.getKey())) {
        return alias.getValue() + fullName.substring(alias.getKey().length());
      }
    }
    return fullName;
  }

  /** Whether a full name is the one of a component or of something in it. */
  private static boolean isPartOf(String fullName, String component) {
    return fullName.startsWith(component) && (fullName.length() == component.length()
        || fullName.charAt(component.length()) == '.'
        || fullName.charAt(component.length()) == '[');
  }

  private int[] dimensionsOf(String fullName) {
    String array = canonical(fullName);
    Runnable declaration = openArrays.remove(array);
    if (declaration != null) {
      try {
        declaration.run();
      } catch (ArgumentTypeException declaredLater) {
        // its value may be known when it is needed again
        openArrays.put(array, declaration);
        throw declaredLater;
      }
    }
    return arrays.get(array);
  }

  /** Read the limits of a flow variable or of the elements of an array of them. */
  private void directions(Declaration variable, Scope scope, IExpr min, IExpr max) {
    BooleanSupplier isOnlyIn = limit(variable, scope, "min", min, x -> x >= 0.0);
    BooleanSupplier isOnlyOut = limit(variable, scope, "max", max, x -> x <= 0.0);
    elements(scope.prefix + variable.baseName()).forEach(element -> {
      element.isOnlyIn = isOnlyIn;
      element.isOnlyOut = isOnlyOut;
    });
  }

  /**
   * Whether the number of an attribute is known and fulfills a condition. The attribute is read when
   * the answer is used for the first time.
   */
  private BooleanSupplier limit(Declaration variable, Scope scope, String attribute, IExpr given,
      DoublePredicate condition) {
    String text = variable.modifiers().get(attribute);
    if (given == null && text == null) {
      return () -> false;
    }
    Boolean[] known = new Boolean[1];
    return () -> {
      if (known[0] == null) {
        known[0] = holds(() -> given == null ? expression(text, scope) : unwrapped(given),
            condition);
      }
      return known[0];
    };
  }

  /**
   * Whether an expression, which is only a hint, has a number which fulfills a condition. Only then
   * the equations depend on the parameters in it.
   */
  private boolean holds(Supplier<IExpr> hint, DoublePredicate condition) {
    List<Parameter> open =
        parameters.values().stream().filter(parameter -> parameter.known == null).toList();
    boolean isUsed = false;
    try {
      IExpr expr = hint.get();
      isUsed = !isVaried(expr, new HashSet<>())
          && condition.test(engine.evalN(knownValue(expr)).evalfNaN());
    } catch (ArgumentTypeException unknown) {
      // the flow may have both directions
    } finally {
      if (!isUsed) {
        open.forEach(parameter -> parameter.known = null);
      }
    }
    return isUsed;
  }

  /** Read how much a variable or the elements of an array should be states. */
  private void stateSelect(Declaration variable, Scope scope, IExpr given) {
    String text = variable.modifiers().get("stateSelect");
    if (given == null && text == null) {
      return;
    }
    try {
      int select = knownValue(given == null ? expression(text, scope) : unwrapped(given))
          .toIntDefault();
      if (select >= 1 && select <= 5) {
        elements(scope.prefix + variable.baseName()).forEach(v -> v.stateSelect = select);
      }
    } catch (ArgumentTypeException unknown) {
      // it is only a hint
    }
  }

  /** The start values of a variable or of the elements of an array. */
  private void start(Declaration variable, Scope scope, IExpr newStart, IExpr newFixed) {
    String id = variable.baseName();
    IExpr start = newStart;
    IExpr fixed = newFixed;
    if (start == null && variable.modifiers().containsKey("start")) {
      start = expression(variable.modifiers().get("start"), scope);
    }
    if (start == null) {
      return;
    }
    if (fixed == null && variable.modifiers().containsKey("fixed")) {
      fixed = expression(variable.modifiers().get("fixed"), scope);
    }
    List<Variable> elements = elements(scope.prefix + id);
    int[] dimensions = arrays.get(scope.prefix + id);
    if (start.isList()
        && (dimensions == null || !ModelicaArrays.hasDimensions(start, dimensions, 0))) {
      throw unsupported("not the start values of " + scope.prefix + id + ": " + start);
    }
    List<IExpr> starts = ModelicaArrays.flat(start);
    List<IExpr> flags = fixed == null ? List.of(S.False) : ModelicaArrays.flat(fixed);
    for (int i = 0; i < elements.size(); i++) {
      elements.get(i).start = starts.get(start.isList() ? i : 0);
      IExpr flag = flags.get(flags.size() == elements.size() ? i : 0);
      elements.get(i).isFixed =
          flag.isTrue() || !flag.isFalse() && scope.known(flag).isTrue();
    }
  }

  /** The values of modifiers; an attribute like the unit may have one without a Symja form. */
  private Map<String, IExpr> values(Map<String, String> modifiers, ModelNames scope) {
    Map<String, IExpr> values = new HashMap<>();
    modifiers.forEach((key, value) -> {
      if (key.contains(SystemModel.REDECLARE)) {
        values.put(key, replacement(ModelicaParser.parseRedeclaration(value), scope));
        return;
      }
      try {
        IExpr expr = expression(value, scope);
        values.put(key, value.startsWith(Declaration.EACH) ? F.unaryAST1(EACH, expr) : expr);
      } catch (ArgumentTypeException noValue) {
        if (!isAttribute(key)) {
          throw noValue;
        }
      }
    });
    return values;
  }

  /**
   * The values of modifiers which may use elements that are declared later, such as the inherited ones
   * in <code>extends A(b(k = k))</code>.
   */
  private Map<String, IExpr> deferredValues(Map<String, String> modifiers, ModelNames scope) {
    Map<String, IExpr> values = new HashMap<>();
    modifiers.forEach((key, value) -> {
      if (key.contains(SystemModel.REDECLARE)) {
        values.putAll(values(Map.of(key, value), scope));
      } else {
        values.put(key, defer(() -> {
          IExpr expr = expression(value, scope);
          return value.startsWith(Declaration.EACH) ? F.unaryAST1(EACH, expr) : expr;
        }, value));
      }
    });
    return values;
  }

  /**
   * Change the values of an inner model by the ones of an outer model, which win. The value of a
   * whole record also replaces the inner values of its elements.
   */
  private static void override(Map<String, IExpr> values, Map<String, IExpr> outer) {
    values.keySet().removeIf(key -> {
      for (int dot = key.indexOf('.'); dot > 0 && isValue(key); dot = key.indexOf('.', dot + 1)) {
        if (outer.containsKey(key.substring(0, dot))) {
          return true;
        }
      }
      return false;
    });
    values.putAll(outer);
  }

  /** Whether a modifier sets a value, not an attribute or a type. */
  private static boolean isValue(String modifier) {
    return !isAttribute(modifier) && !modifier.contains(SystemModel.REDECLARE);
  }

  static boolean isAttribute(String modifier) {
    int dot = modifier.lastIndexOf('.');
    return dot > 0 && ATTRIBUTES.contains(modifier.substring(dot + 1));
  }

  /** The predefined enumerations, and the ones of the models. */
  private IExpr enumeration(String reference, ModelNames scope) {
    List<String> literals = ENUMERATIONS.get(reference);
    if (literals == null && ENUMERATIONS.containsKey(SystemModel.enclosing(reference))) {
      int literal = ENUMERATIONS.get(SystemModel.enclosing(reference))
          .indexOf(reference.substring(reference.lastIndexOf('.') + 1));
      return literal < 0 ? null : F.ZZ(literal + 1);
    }
    if (literals == null) {
      Type type = scope.type(reference);
      List<Declaration> constants = type == null ? null : registry.literals(type.model());
      return constants == null ? null : ModelicaArrays.numbers(constants.size());
    }
    return ModelicaArrays.numbers(literals.size());
  }

  /** The elements of an array of variables, or the variable itself. */
  private List<Variable> elements(String fullName) {
    return names(fullName, arrays.get(fullName)).stream().map(variables::get).toList();
  }

  /** @param binding the value which the component gives, or <code>null</code> */
  private void declare(Declaration variable, IExpr binding, Scope scope) {
    String fullName = scope.prefix + variable.baseName();
    if (variable.type().equals("String")) {
      throw unsupported("not a numeric variable: " + fullName);
    }
    // a model can't leave the value of its own protected input open
    boolean isInput = variable.isInput() && !variable.isProtected();
    if (variable.size() == null) {
      declare(fullName, variable.type(), isInput, variable.isOutput());
    } else {
      int[] dimensions = ModelicaParser.parseSize(variable.size(), time, scope);
      sizeOfValue(dimensions, binding, variable.value(), scope);
      if (isInBus && Arrays.stream(dimensions).anyMatch(dimension -> dimension < 0)) {
        // the connections give the size
        return;
      }
      declareArray(fullName, dimensions, variable.type(), isInput, variable.isOutput());
    }
    if (isInBus && variable.isFlow()) {
      throw unsupported("a flow variable can't be an element of an expandable connector: "
          + fullName);
    }
    elements(fullName).forEach(element -> {
      element.isFlow = variable.isFlow();
      element.isStream = variable.isStream();
      element.isHeld = variable.prefix().equals("parameter");
    });
  }

  private void declareArray(String fullName, int[] dimensions, String type, boolean isInput,
      boolean isOutput) {
    for (int dimension : dimensions) {
      checkKnown(dimension, fullName);
    }
    if (!components.add(fullName) || variables.containsKey(fullName)
        || parameters.containsKey(fullName)) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    arrays.put(fullName, dimensions);
    for (String element : names(fullName, dimensions)) {
      declare(element, type, isInput, isOutput);
    }
  }

  private void declare(String fullName, String type, boolean isInput, boolean isOutput) {
    Variable variable = new Variable(fullName, type, isInput, isOutput);
    if (parameters.containsKey(fullName) || arrays.containsKey(fullName)
        || variables.put(fullName, variable) != null) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    byValue.put(valueOf(variable), variable);
    checkSize();
  }

  /** The packages of the library with the models which only draw something for an animation. */
  private static final List<String> DRAWINGS =
      List.of("Modelica.Mechanics.MultiBody.Visualizers.Advanced.",
          "Modelica.Mechanics.MultiBody.Visualizers.Internal.", "ModelicaServices.Animation.");

  /** Whether a model has no influence on the rest of the model. */
  private static boolean isDrawing(SystemModel type) {
    return DRAWINGS.stream().anyMatch(type.name()::startsWith);
  }

  private void component(Declaration component, SystemModel model, Scope scope,
      Map<String, IExpr> modifiers, int depth) {
    String id = component.baseName();
    String fullName = scope.prefix + id;
    if (!components.add(fullName)) {
      throw unsupported("the name is declared twice: " + fullName);
    }
    Type typeWithValues = scope.type(component.type());
    String table = typeWithValues == null ? component.type() : typeWithValues.model().name();
    if (TableSignal.isTable(table)) {
      if (component.size() != null) {
        throw unsupported("an array of tables can't be simulated: " + fullName);
      }
      Map<String, IExpr> settings = deferredValues(component.modifiers(), scope);
      for (String key : List.copyOf(modifiers.keySet())) {
        if (key.startsWith(id + ".")) {
          settings.put(key.substring(id.length() + 1), modifiers.remove(key));
        }
      }
      table(fullName, table, settings);
      return;
    }
    if (typeWithValues == null) {
      throw unsupported("the component " + fullName + " is a " + component.type()
          + ", which isn't a loaded model");
    }
    SystemModel type = typeWithValues.model();
    if (isDrawing(type)) {
      modifiers.keySet().removeIf(key -> key.equals(id) || key.startsWith(id + "."));
      return;
    }
    boolean isConnector = type.specialization().equals("connector");
    boolean isElement = type.isModel() && !type.isPartial() || isConnector || isRecord(type);
    if (!isElement) {
      throw unsupported("the component " + fullName + " is a "
          + (type.isPartial() ? "partial " : "") + type.specialization()
          + ", only models and blocks can be simulated");
    }
    Map<String, IExpr> values = new HashMap<>(typeWithValues.values());
    values.putAll(deferredValues(component.modifiers(), scope));
    Map<String, IExpr> outer = new HashMap<>();
    for (String key : List.copyOf(modifiers.keySet())) {
      if (key.startsWith(id + ".")) {
        outer.put(key.substring(id.length() + 1), modifiers.remove(key));
      }
    }
    IExpr value = modifiers.remove(id);
    if (value != null) {
      values.keySet().removeIf(FlatModel::isValue);
    }
    override(values, outer);
    if (value == null && component.value() != null) {
      value = defer(() -> expression(component.value(), scope));
    }
    if (value != null && !isRecord(type)) {
      throw unsupported("the component " + fullName + " can't have a value");
    }
    String prefix = component.prefix();
    if (isRecord(type) && prefix.isEmpty()) {
      // connector A = input Complex
      prefix = registry.withBases(type).stream().flatMap(base -> base.extendsModels().stream())
          .map(Extension::prefix).filter(p -> !p.isEmpty()).findFirst().orElse("");
    }
    if (component.size() == null) {
      instance(typeWithValues.with(type, Map.of()), fullName, prefix, values, value, depth);
      return;
    }
    values.replaceAll((key, x) -> isAttribute(key) ? x : ifKnown(x));
    value = ifKnown(value);
    int[] dimensions = componentSize(component, fullName, values, value, scope);
    if (dimensions == null) {
      components.remove(fullName);
      openConnectors.put(fullName,
          new Socket(typeWithValues.with(type, Map.of()), Map.copyOf(values), depth));
      return;
    }
    arrays.put(fullName, dimensions);
    for (String element : names(fullName, dimensions)) {
      List<IExpr> subscripts = new ArrayList<>();
      for (String subscript : element.substring(fullName.length() + 1, element.length() - 1)
          .split(",")) {
        subscripts.add(F.ZZ(Integer.parseInt(subscript)));
      }
      Map<String, IExpr> own = new HashMap<>();
      values.forEach((key, v) -> own.put(key, elementOf(v, subscripts)));
      instance(typeWithValues.with(type, Map.of()), element, prefix, own,
          value == null ? null : elementOf(value, subscripts), depth);
    }
  }

  /** A record whose elements are inputs, outputs or flows like the record itself. */
  private static SystemModel withPrefix(SystemModel record, String prefix) {
    if (List.of("parameter", "constant").contains(prefix)) {
      return withParameters(record, prefix);
    }
    SystemModel.Parts parts = new SystemModel.Parts(record);
    for (List<Declaration> elements : List.of(parts.variables, parts.components)) {
      elements.replaceAll(element -> element.prefix().isEmpty()
          ? element.withType(prefix, element.type(), element.name(), element.modifiers())
          : element);
    }
    return parts.build();
  }

  /** The value of a modifier, which stays deferred if it uses an element that is declared later. */
  private IExpr ifKnown(IExpr value) {
    try {
      return resolved(value);
    } catch (ArgumentTypeException declaredLater) {
      return value;
    }
  }

  /** The value of a modifier with the values of the parameters in it which are declared already. */
  private IExpr knownIfDeclared(IExpr value) {
    try {
      return knownValue(unwrapped(value));
    } catch (ArgumentTypeException declaredLater) {
      return value;
    }
  }

  /**
   * The size of an array of components, which its values have to have, too.
   *
   * @return <code>null</code> if the connections of an expandable connector give the size
   */
  private int[] componentSize(Declaration component, String fullName, Map<String, IExpr> values,
      IExpr value, Scope scope) {
    Map<String, IExpr> lists = new LinkedHashMap<>();
    if (value != null) {
      lists.put(fullName, value);
    }
    values.forEach((key, x) -> lists.put(fullName + "." + key, x));
    lists.values().removeIf(x -> !x.isList());
    int[] dimensions = ModelicaParser.parseSize(component.size(), time, scope);
    for (int i = 0; i < dimensions.length; i++) {
      for (IExpr list : lists.values()) {
        int[] actual = ModelicaArrays.dimensions(list);
        if (dimensions[i] < 0 && i < actual.length) {
          dimensions[i] = actual[i];
        }
      }
      if (isInBus && dimensions[i] < 0) {
        return null;
      }
      checkKnown(dimensions[i], fullName);
    }
    lists.forEach((id, list) -> {
      if (!ModelicaArrays.isArray(list, dimensions, 0)) {
        throw unsupported("not the values of " + id + " for an array of "
            + ModelicaArrays.sizeText(dimensions) + " components: " + list);
      }
    });
    return dimensions;
  }

  private static void checkKnown(int dimension, String fullName) {
    if (dimension < 0) {
      throw unsupported("the size of the array " + fullName + " isn't known");
    }
  }

  /** The value of a modifier for an element of an array of components. */
  private IExpr elementOf(IExpr value, List<IExpr> subscripts) {
    return value.isAST(DEFERRED, 2) ? defer(() -> elementOf(resolved(value), subscripts))
        : value.isAST(EACH, 2) ? value.first()
        : value.isList() ? ModelicaArrays.part(value, subscripts) : value;
  }

  /** A record whose elements are parameters. */
  private static SystemModel withParameters(SystemModel record, String prefix) {
    SystemModel.Parts parts = new SystemModel.Parts(record);
    parts.parameters.replaceAll(p -> p.asParameter(prefix));
    record.variables().forEach(v -> parts.parameters.add(v.asParameter(prefix)));
    parts.variables.clear();
    // an element whose type is another record, or a variable with a loaded type
    record.components().forEach(c -> parts.parameters.add(c.asParameter(prefix)));
    parts.components.clear();
    return parts.build();
  }

  /**
   * Add a component.
   *
   * @param kind the prefix of its declaration, such as <code>parameter</code> or <code>flow</code>
   * @param value the value of a record, <code>null</code> without one
   */
  private void instance(Type found, String fullName, String kind, Map<String, IExpr> values,
      IExpr value, int depth) {
    SystemModel type = found.model();
    if (registry.member(type, EQUALITY_CONSTRAINT) != null) {
      graph.addNode(fullName);
      overdetermined.put(fullName, found);
    }
    if (isRecord(type)) {
      List<String> names = List.copyOf(members(found).keySet());
      records.put(fullName, names);
      boolean isComplex = isComplex(type);
      if (isComplex) {
        complexNumbers.add(fullName);
      }
      if (value != null) {
        Supplier<IAST> list = () -> {
          IExpr elements = unwrapped(value);
          if (isComplex) {
            return ModelicaComplex.complex(elements);
          }
          if (!elements.isList() || elements.argSize() != names.size()) {
            throw unsupported("not a value of the record " + fullName + ": " + elements);
          }
          return (IAST) elements;
        };
        Map<String, Member> members = members(found);
        for (int i = 1; i <= names.size(); i++) {
          int k = i;
          if (!members.get(names.get(i - 1)).declaration().isConstant()) {
            values.putIfAbsent(names.get(i - 1), defer(() -> list.get().get(k)));
          }
        }
      }
    }
    boolean isConnector = type.specialization().equals("connector");
    boolean isBus = isConnector
        && registry.withBases(type).stream().anyMatch(base -> base.prefixes().contains("expandable"));
    if (isConnector) {
      sockets.put(fullName, new Socket(found, Map.copyOf(values), depth));
    }
    if (isBus) {
      buses.add(fullName);
    }
    String prefix = fullName + ".";
    Set<String> others = isConnector ? Set.copyOf(variables.keySet()) : Set.of();
    Map<String, String> outer = inner;
    boolean isOuterBus = isInBus;
    inner = new HashMap<>(outer);
    isInBus = isBus;
    add(found, prefix, values, depth + 1, new Instance(isRecord(type) ? kind : ""));
    isInBus = isOuterBus;
    inner = outer;
    if (isConnector) {
      List<String> names = variables.keySet().stream().filter(name -> !others.contains(name))
          .map(name -> name.substring(prefix.length())).toList();
      connectors.put(fullName, names);
      names.stream().map(name -> prefix + name).filter(name -> variables.get(name).isFlow)
          .forEach(name -> flows.put(name, name));
    }
    values.keySet().removeIf(FlatModel::isAttribute);
    if (!values.isEmpty()) {
      String key = values.keySet().iterator().next();
      throw unsupported("the model " + type.name() + " has no "
          + (key.startsWith(SystemModel.REDECLARE)
              ? "element or class " + key.substring(SystemModel.REDECLARE.length())
              : "parameter " + key));
    }
  }

  private void table(String id, String type, Map<String, IExpr> settings) {
    Map<String, IExpr> values = new HashMap<>();
    settings.forEach((key, value) -> values.put(key, knownValue(unwrapped(value))));
    TableSignal table = new TableSignal(id, type, values, engine);
    boolean isVector = type.equals(TableSignal.VECTOR_TABLE);
    int[] size = {table.signals()};
    if (isVector) {
      declareArray(id + ".u", size, "Real", true, false);
    } else if (table.hasInput()) {
      declare(id + ".u", "Real", true, false);
    }
    declareArray(id + ".y", size, "Real", false, true);
    List<Variable> outputs = elements(id + ".y");
    for (int i = 0; i < outputs.size(); i++) {
      IExpr argument = isVector ? valueOf(variables.get(id + ".u[" + (i + 1) + "]"))
          : table.hasInput() ? valueOf(variables.get(id + ".u")) : time;
      equations.add(new Relation(valueOf(outputs.get(i)), table.signal(i, argument)));
    }
  }

  // ------------------------------------------------------------------------------ equations

  private void equation(Equation equation, Scope scope) {
    references.clear();
    equation(equation, scope, equations);
    mention(scope);
  }

  /** Remember the inputs of components in the expressions which were read. */
  private void mention(Scope scope) {
    for (String reference : references) {
      if (variables.get(reference).isInput && isInComponent(reference, scope.prefix)) {
        mentioned.add(reference);
      }
    }
  }

  private void equation(Equation equation, Scope scope, List<Relation> list) {
    List<String> targets = ModelicaParser.parseTargets(equation.lhs());
    if (targets != null) {
      List<IExpr> results = ModelicaParser.parseResults(equation.rhs(), time, scope);
      if (results.size() < targets.size()) {
        throw unsupported("there aren't " + targets.size() + " values in " + equation.rhs());
      }
      for (int i = 0; i < targets.size(); i++) {
        if (!targets.get(i).isEmpty()) {
          equate(expression(targets.get(i), scope), comparedAsTruthValues(results.get(i)),
              constantElements(targets.get(i), scope), list, targets.get(i));
        }
      }
      return;
    }
    int first = list.size();
    IExpr lhs = expression(equation.lhs(), scope);
    IExpr rhs = expression(equation.rhs(), scope);
    IExpr ofLhs = constantElements(equation.lhs(), scope);
    IExpr ofRhs = constantElements(equation.rhs(), scope);
    // like for a single parameter, a constant complex number determines the other side
    boolean isDetermined = (ofLhs == null || ofRhs == null)
        && ModelicaArrays.flat(lhs).stream().allMatch(ModelicaComplex::isComplex);
    equate(lhs, rhs, isDetermined ? null : bothConstant(ofLhs, ofRhs), list,
        equation.lhs() + " and " + equation.rhs());
    determine(list, first, scope);
  }

  /** The equations from this position on may determine the inputs of components. */
  private void determine(List<Relation> list, int first, Scope scope) {
    if (list == equations) {
      for (Relation relation : list.subList(first, list.size())) {
        determine(relation.lhs(), scope.prefix);
        determine(relation.rhs(), scope.prefix);
      }
    }
  }

  /**
   * The elements of a record which are parameters or constants. An equation between two records says
   * nothing about them.
   *
   * @return a list with a truth value for each element, <code>null</code> if the expression isn't
   *         the name of a record
   */
  private IExpr constantElements(String expression, Scope scope) {
    if (records.isEmpty() || !ModelicaParser.isReference(expression)) {
      return null;
    }
    IExpr names = ModelicaParser.parseReference(expression, time, scope);
    String first = ModelicaArrays.first(names);
    // the equation of a single parameter determines the other side
    return first == null || !records.containsKey(canonical(scope.prefix + first)) ? null
        : ModelicaArrays.map(names, id -> isConstant(canonical(scope.prefix + id)));
  }

  /**
   * The elements which are constant on both sides of an equation. A variable element of one record
   * may be the parameter of the other one.
   *
   * @param a the {@link #constantElements} of one side, <code>null</code> if they aren't known
   */
  private static IExpr bothConstant(IExpr a, IExpr b) {
    if (a == null || b == null) {
      return a == null ? b : a;
    }
    if (!a.isList() || !b.isList()) {
      return F.booleSymbol(a.isTrue() && b.isTrue());
    }
    int size = Math.min(a.argSize(), b.argSize());
    IASTAppendable flags = F.ListAlloc(size);
    for (int i = 1; i <= size; i++) {
      flags.append(bothConstant(((IAST) a).get(i), ((IAST) b).get(i)));
    }
    return flags;
  }

  private IExpr isConstant(String fullName) {
    List<String> names = records.get(fullName);
    if (names == null) {
      return F.booleSymbol(parameters.containsKey(fullName));
    }
    IASTAppendable flags = F.ListAlloc(names.size());
    for (String name : names) {
      String id = fullName + "." + name;
      flags.append(ModelicaArrays.map(elementNames(id, dimensionsOf(id)),
          element -> isConstant(element.toString())));
    }
    return flags;
  }

  /**
   * Add the equation of two expressions, or the ones of the elements of two arrays.
   *
   * @param constants the {@link #constantElements}, or <code>null</code>
   */
  private void equate(IExpr lhs, IExpr rhs, IExpr constants, List<Relation> list,
      String names) {
    if (constants != null && constants.isTrue()) {
      checkEqual(lhs, rhs, names);
      return;
    }
    if (ModelicaComplex.isComplex(lhs) != ModelicaComplex.isComplex(rhs)) {
      equate(ModelicaComplex.complex(lhs), ModelicaComplex.complex(rhs), constants, list, names);
      return;
    }
    boolean isComplex = ModelicaComplex.isComplex(lhs);
    if (!isComplex && !lhs.isList() && !rhs.isList()) {
      list.add(relation(lhs, rhs));
      return;
    }
    if (!isComplex
        && (!lhs.isList() || !rhs.isList() || lhs.argSize() != rhs.argSize())) {
      throw unsupported("not arrays of the same size: " + names);
    }
    for (int i = 1; i < lhs.size(); i++) {
      equate(((IAST) lhs).get(i), ((IAST) rhs).get(i),
          constants == null || i >= constants.size() ? null : ((IAST) constants).get(i), list,
          names);
    }
  }

  /** Check that two constants are equal. The value of a parameter may still be changed. */
  private void checkEqual(IExpr lhs, IExpr rhs, String names) {
    boolean isConstant = Stream.of(lhs, rhs).allMatch(side -> side.isFree(
        x -> bySymbol.containsKey(x) ? !bySymbol.get(x).isConstant : byValue.containsKey(x),
        false));
    if (isConstant && Boolean.FALSE.equals(
        isTrue(F.Equal(knownValue(lhs), knownValue(rhs))))) {
      throw unsupported("different constants in " + names + ": " + knownValue(lhs) + " and "
          + knownValue(rhs));
    }
  }

  private void block(Block block, Scope scope, List<Relation> list) {
    switch (block.kind()) {
      case ASSERT -> {
        List<String> before = List.copyOf(references);
        check(block.parts().get(0).header(), time, scope);
        // an assertion doesn't determine an input
        references.clear();
        references.addAll(before);
      }
      case CALL -> {
        // a function without a result doesn't change the variables
        if (isReadingConnections && block.parts().get(0).header().startsWith(CONNECTIONS)) {
          addToGraph(block.parts().get(0).header(), scope);
        }
      }
      case FOR -> repeat(block.parts().get(0).header(), block.parts().get(0), scope, list);
      case IF -> choose(block, scope, list);
    }
  }

  /**
   * Add the equations of the first branch whose condition is true. If a condition may change, or a
   * branch only has other equations for the same variables, the equations of all branches are joined.
   */
  private void choose(Block block, Scope scope, List<Relation> list) {
    if (!ModelicaParser.isJoinable(block)) {
      choose(block, false, scope, list);
      return;
    }
    int first = list.size();
    try {
      choose(block, true, scope, list);
    } catch (ArgumentTypeException notReadable) {
      // a branch may only make sense for some values of the parameters in its condition
      boolean isFixed = false;
      for (Part branch : block.parts()) {
        isFixed |= branch.header() != null && !mayChange(expression(branch.header(), scope));
      }
      if (!isFixed) {
        throw notReadable;
      }
      list.subList(first, list.size()).clear();
      choose(block, false, scope, list);
    }
  }

  private boolean mayChange(IExpr condition) {
    return !condition.isFree(byValue::containsKey, false) || !condition.isFree(time);
  }

  /** @param isJoinable whether a condition which only depends on parameters may stay open */
  private void choose(Block block, boolean isJoinable, Scope scope, List<Relation> list) {
    List<IExpr> conditions = new ArrayList<>();
    List<List<Relation>> branches = new ArrayList<>();
    String open = null;
    boolean isComplete = false;
    for (Part branch : block.parts()) {
      IExpr condition = branch.header() == null ? S.True : expression(branch.header(), scope);
      if (!mayChange(condition) && !isJoinable) {
        condition = scope.known(condition);
        if (!condition.isTrue() && !condition.isFalse()) {
          throw unsupported("not a condition: " + branch.header());
        }
      }
      Boolean value = condition.isTrue() ? Boolean.TRUE
          : condition.isFalse() ? Boolean.FALSE : scope.decide(condition);
      if (Boolean.FALSE.equals(value)) {
        continue;
      }
      boolean isLast = value != null;
      if (isLast && conditions.isEmpty()) {
        part(branch, scope, list);
        return;
      }
      List<Relation> relations = new ArrayList<>();
      scope.branch(1);
      try {
        part(branch, scope, relations);
      } finally {
        scope.branch(-1);
      }
      branches.add(relations);
      if (isLast) {
        isComplete = true;
        break;
      }
      conditions.add(condition);
      open = open == null ? branch.header() : open;
    }
    if (conditions.isEmpty()) {
      return;
    }
    if (!isComplete) {
      branches.add(List.of());
    }
    if (branches.stream().anyMatch(b -> b.size() != branches.get(0).size())) {
      throw unsupported("the branches of an if equation of " + scope.model.name()
          + " have different numbers of equations, so its condition can't change: " + open);
    }
    int first = list.size();
    list.addAll(joined(conditions, branches));
    determine(list, first, scope);
  }

  /**
   * The equations of the branches as equations which hold at any time. The ones with the same left
   * side belong together; of the other ones the differences of both sides are zero.
   */
  private static List<Relation> joined(List<IExpr> conditions, List<List<Relation>> branches) {
    List<Relation> result = new ArrayList<>();
    List<List<Relation>> rest = new ArrayList<>();
    branches.forEach(branch -> rest.add(new ArrayList<>(branch)));
    for (Relation relation : branches.get(0)) {
      List<Relation> same = rest.stream()
          .map(branch -> branch.stream().filter(r -> r.lhs().equals(relation.lhs())).findFirst()
              .orElse(null))
          .toList();
      if (same.stream().allMatch(Objects::nonNull)) {
        for (int i = 0; i < same.size(); i++) {
          rest.get(i).remove(same.get(i));
        }
        result.add(new Relation(relation.lhs(),
            choice(conditions, same.stream().map(Relation::rhs).toList())));
      }
    }
    for (int i = 0; i < rest.get(0).size(); i++) {
      int k = i;
      result.add(new Relation(F.C0, choice(conditions, rest.stream()
          .map(branch -> (IExpr) F.Subtract(branch.get(k).lhs(), branch.get(k).rhs())).toList())));
    }
    return result;
  }

  private static IExpr choice(List<IExpr> conditions, List<IExpr> values) {
    IASTAppendable cases = F.ListAlloc(conditions.size());
    for (int i = 0; i < conditions.size(); i++) {
      cases.append(F.List(values.get(i), conditions.get(i)));
    }
    return ModelicaArrays.choice(cases, values.get(values.size() - 1));
  }

  /** Add the equations of a loop for each value of the variables in its header. */
  private void repeat(String header, Part loop, Scope scope, List<Relation> list) {
    if (header.isEmpty()) {
      part(loop, scope, list);
      return;
    }
    ModelicaParser.Iterator iterator = ModelicaParser.parseIterator(header, time, scope);
    for (IExpr value : iterator.values()) {
      engine.checkTimeLimit();
      Map<String, IExpr> locals = new HashMap<>(scope.locals);
      locals.put(iterator.name(), value);
      repeat(iterator.rest(), loop, new Scope(scope.prefix, scope.model, locals, scope.instance, scope.self), list);
    }
  }

  private void part(Part part, Scope scope, List<Relation> list) {
    if (isReadingConnections) {
      if (!part.connections().isEmpty() && list != equations) {
        throw unsupported("a connection of " + scope.model.name()
            + " is in a branch whose condition can change");
      }
      part.connections().forEach(connection -> connect(connection, scope));
      part.blocks().stream().filter(FlatModel::isConnecting)
          .forEach(block -> block(block, scope, list));
      return;
    }
    part.equations().forEach(equation -> equation(equation, scope, list));
    part.blocks().forEach(block -> block(block, scope, list));
    if (!part.events().isEmpty() && list != equations) {
      throw unsupported("an event of " + scope.model.name()
          + " is in a branch whose condition can change");
    }
    part.events().forEach(event -> event(event, scope));
  }

  /** Check the condition of <code>assert(condition, message)</code> if it is known. */
  static void check(String arguments, IExpr time, ModelicaParser.Names names) {
    if (names.isInBranch()) {
      // the condition of the branch may never be true
      return;
    }
    IExpr condition = ModelicaParser.parseFirst(arguments, time, names);
    if (condition.isFalse() || Boolean.FALSE.equals(names.decide(condition))) {
      throw unsupported("this assertion is violated: " + arguments);
    }
  }

  private static boolean isInComponent(String fullName, String prefix) {
    return fullName.indexOf('.', prefix.length()) >= 0;
  }

  /** A model determines an input of its component if an equation or a connection sets it. */
  private void determine(IExpr side, String prefix) {
    Variable variable = byValue.get(side);
    if (variable != null && variable.isInput && isInComponent(variable.name, prefix)) {
      determined.add(variable.name);
    } else if (variable != null && variable.isInput && !prefix.isEmpty()) {
      solvedInside.add(variable.name);
    }
  }

  /** The inputs of components for which an equation of the component itself has the value. */
  private final Set<String> solvedInside = new LinkedHashSet<>();

  private boolean isSignal(String fullName) {
    return variables.containsKey(fullName);
  }

  private void connect(Connection connection, Scope scope) {
    connect(ModelicaParser.parseReference(connection.from(), time, scope),
        ModelicaParser.parseReference(connection.to(), time, scope), connection, scope.prefix);
  }

  /** Connect two connectors, or the elements of two arrays of connectors. */
  private void connect(IExpr from, IExpr to, Connection connection, String prefix) {
    for (IExpr side : List.of(from, to)) {
      String fullName = side.isList() ? "" : canonical(prefix + side);
      if (removed.stream().anyMatch(component -> isPartOf(fullName, component))) {
        // the connection of a component which doesn't exist
        return;
      }
    }
    addDeclaredElements(from, prefix);
    addDeclaredElements(to, prefix);
    boolean isFirstNew = isUndeclared(from, prefix);
    boolean isSecondNew = isUndeclared(to, prefix);
    if (isFirstNew && isSecondNew) {
      open.add(() -> connect(from, to, connection, prefix));
      return;
    }
    if (isFirstNew) {
      addElement(canonical(prefix + from), to, prefix);
      connect(added(from, to), to, connection, prefix);
      return;
    }
    if (isSecondNew) {
      addElement(canonical(prefix + to), from, prefix);
      connect(from, added(to, from), connection, prefix);
      return;
    }
    if (from.isList() != to.isList() || from.isList() && from.argSize() != to.argSize()) {
      throw unsupported("the connected signals have different sizes: " + prefix
          + connection.from() + " and " + prefix + connection.to());
    }
    if (!from.isList()) {
      connect(from.toString(), to.toString(), prefix);
      return;
    }
    for (int i = 1; i < from.size(); i++) {
      connect(((IAST) from).get(i), ((IAST) to).get(i), connection, prefix);
    }
  }

  private void connect(String from, String to, String prefix) {
    cardinalities.merge(canonical(prefix + from), 1, Integer::sum);
    cardinalities.merge(canonical(prefix + to), 1, Integer::sum);
    boolean isFirstInside = isInside(from, prefix);
    boolean isSecondInside = isInside(to, prefix);
    join(new Join(canonical(prefix + from), canonical(prefix + to), isFirstInside,
        isSecondInside, prefix));
  }

  private void join(Join join) {
    String first = join.first;
    String second = join.second;
    String prefix = join.prefix;
    if (buses.contains(first) || buses.contains(second)) {
      if (!buses.contains(first) || !buses.contains(second)) {
        throw unsupported("only one of the connectors is an expandable one: " + first + " and "
            + second);
      }
      if (first.equals(second)) {
        return;
      }
      if (isPartOf(first, second) || isPartOf(second, first)) {
        // each of them would get the elements of the other one for ever
        throw unsupported("an expandable connector is connected to an element of its own: " + first
            + " and " + second);
      }
      joins.add(join);
      return;
    }
    List<String> names = connectors.get(first);
    List<String> others = connectors.get(second);
    if (names == null && others == null) {
      connectSignals(first, second, prefix);
      return;
    }
    if (names == null || others == null || !Set.copyOf(names).equals(Set.copyOf(others))) {
      throw unsupported(
          "the connectors have different variables: " + first + " and " + second);
    }
    for (String name : names) {
      String a = first + "." + name;
      String b = second + "." + name;
      String record = graph.recordOf(a);
      String other = graph.recordOf(b);
      if (record != null && other != null) {
        graph.connect(record, other);
        continue;
      }
      if (variables.get(a).isStream && variables.get(b).isStream) {
        continue;
      }
      if (variables.get(a).isFlow != variables.get(b).isFlow) {
        throw unsupported("only one of the connected variables is a flow: " + a + " and " + b);
      }
      if (variables.get(a).isFlow) {
        String x = lastFlow(a + (join.isFirstInside ? INSIDE : ""));
        String y = lastFlow(b + (join.isSecondInside ? INSIDE : ""));
        if (!x.equals(y)) {
          flows.put(x, y);
        }
      } else {
        connectSignals(a, b, prefix);
      }
    }
  }

  /** Whether a name means an element which an expandable connector doesn't declare. */
  private boolean isUndeclared(IExpr element, String prefix) {
    if (buses.isEmpty() || !element.isString()) {
      return false;
    }
    String fullName = canonical(prefix + element);
    int dot = fullName.lastIndexOf('.');
    return dot > 0 && buses.contains(fullName.substring(0, dot)) && !exists(fullName);
  }

  private boolean exists(String fullName) {
    return variables.containsKey(fullName) || connectors.containsKey(fullName)
        || arrays.containsKey(fullName) || parameters.containsKey(fullName);
  }

  /** The names of an element of an expandable connector which is like the other side. */
  private static IExpr added(IExpr element, IExpr other) {
    if (!other.isList()) {
      return element;
    }
    int[] dimensions = ModelicaArrays.dimensions(other);
    return ModelicaArrays.elementNames(element,
        Arrays.stream(dimensions).<IExpr>mapToObj(ModelicaArrays::numbers).toList(), dimensions);
  }

  /**
   * Add an element to an expandable connector.
   *
   * @param other the name of the variable or connector to which it is connected, or an array of them
   */
  private void addElement(String fullName, IExpr other, String prefix) {
    if (other.isList()) {
      int[] dimensions = ModelicaArrays.dimensions(other);
      String first = ModelicaArrays.first(other);
      if (first == null) {
        throw unsupported("the size of the array " + fullName + " isn't known");
      }
      components.add(fullName);
      arrays.put(fullName, dimensions);
      for (String element : names(fullName, dimensions)) {
        addElement(element, canonical(prefix + first));
      }
      return;
    }
    if (fullName.endsWith("]")) {
      grow(fullName);
    }
    addElement(fullName, canonical(prefix + other));
  }

  private void addElement(String fullName, String like) {
    engine.checkTimeLimit();
    Variable variable = variables.get(like);
    if (variable != null) {
      if (variable.isFlow) {
        throw unsupported("a flow variable can't be an element of an expandable connector: "
            + fullName);
      }
      components.add(fullName);
      declare(fullName, variable.type, false, false);
      return;
    }
    Socket socket = sockets.get(like);
    if (socket == null) {
      throw unsupported("not a connector: " + like);
    }
    addElement(fullName, socket);
  }

  private void addElement(String fullName, Socket socket) {
    components.add(fullName);
    // an element of an element is deeper than the connector which it is like
    int depth = (int) fullName.chars().filter(c -> c == '.').count();
    instance(socket.type, fullName, "", new HashMap<>(socket.values), null,
        Math.max(depth, socket.depth));
  }

  /**
   * Add the elements <code>b.s[2]</code> in a name like <code>b.s[2].x</code>, where the expandable
   * connector <code>b</code> declares an array of connectors <code>s[:]</code>.
   */
  private void addDeclaredElements(IExpr name, String prefix) {
    if (openConnectors.isEmpty()) {
      return;
    }
    if (name.isList()) {
      ((IAST) name).forEach(element -> addDeclaredElements(element, prefix));
      return;
    }
    String fullName = canonical(prefix + name);
    for (int end = fullName.indexOf(']'); end >= 0; end = fullName.indexOf(']', end + 1)) {
      String element = fullName.substring(0, end + 1);
      Socket socket = openConnectors.get(element.substring(0, element.lastIndexOf('[')));
      if (socket != null && !connectors.containsKey(element)) {
        grow(element);
        addElement(element, socket);
      }
    }
  }

  /** An array in an expandable connector has at least the elements which are connected. */
  private void grow(String element) {
    int bracket = element.lastIndexOf('[');
    int[] subscripts = Arrays.stream(element.substring(bracket + 1, element.length() - 1)
        .split(",")).mapToInt(Integer::parseInt).toArray();
    String array = element.substring(0, bracket);
    int[] size = grown.merge(array, subscripts, (a, b) -> {
      if (a.length != b.length) {
        throw unsupported("different numbers of subscripts of " + array);
      }
      int[] result = new int[a.length];
      Arrays.setAll(result, i -> Math.max(a[i], b[i]));
      return result;
    });
    if (Arrays.stream(size).anyMatch(n -> n < 1)) {
      throw unsupported("not an element of an array: " + element);
    }
  }

  /**
   * Give connected expandable connectors the elements of each other, and connect the elements with
   * the same name.
   */
  private void expand() {
    if (buses.isEmpty()) {
      return;
    }
    boolean isChanged = true;
    while (isChanged) {
      List<Runnable> waiting = open;
      open = new ArrayList<>();
      waiting.forEach(Runnable::run);
      isChanged = open.size() < waiting.size();
      for (int i = 0; i < joins.size(); i++) {
        isChanged |= share(joins.get(i));
      }
    }
    if (!open.isEmpty()) {
      throw unsupported("a connection of " + name
          + " has two elements of expandable connectors which nothing declares");
    }
    grown.forEach((array, size) -> {
      components.add(array);
      arrays.putIfAbsent(array, size);
    });
  }

  /** The names of the elements of an expandable connector, with the subscripts of arrays. */
  private Set<String> elementsOf(String bus) {
    Set<String> result = new LinkedHashSet<>();
    for (Set<String> names : List.of(variables.keySet(), connectors.keySet())) {
      for (String fullName : names) {
        if (fullName.startsWith(bus + ".") && fullName.indexOf('.', bus.length() + 1) < 0) {
          result.add(fullName.substring(bus.length() + 1));
        }
      }
    }
    return result;
  }

  /** The elements of connected expandable connectors which are connected already. */
  private final Set<String> shared = new HashSet<>();

  /**
   * Connect the elements of two expandable connectors.
   *
   * @return whether there was another one
   */
  private boolean share(Join join) {
    engine.checkTimeLimit();
    Set<String> elements = elementsOf(join.first);
    elements.addAll(elementsOf(join.second));
    boolean isChanged = false;
    for (String element : elements) {
      String a = join.first + "." + element;
      String b = join.second + "." + element;
      if (!shared.add(a + " " + b)) {
        continue;
      }
      isChanged = true;
      for (String[] sides : new String[][] {{a, b}, {b, a}}) {
        if (!variables.containsKey(sides[0]) && !connectors.containsKey(sides[0])) {
          if (parameters.containsKey(sides[0])) {
            throw unsupported("not a connector: " + sides[0]);
          }
          addElement(sides[0], F.stringx(sides[1]), "");
        }
      }
      join(new Join(a, b, join.isFirstInside, join.isSecondInside, join.prefix));
    }
    return isChanged;
  }

  /**
   * An element of an expandable connector which is only declared doesn't exist. It is neither used in
   * an equation nor connected to a variable of a component.
   */
  private void removeUnusedElements() {
    if (buses.isEmpty()) {
      return;
    }
    Set<String> elements = new LinkedHashSet<>();
    for (String fullName : variables.keySet()) {
      for (int dot = fullName.indexOf('.'); dot >= 0; dot = fullName.indexOf('.', dot + 1)) {
        if (buses.contains(fullName.substring(0, dot))) {
          elements.add(fullName);
          break;
        }
      }
    }
    Set<String> present = new HashSet<>();
    variables.keySet().stream().filter(fullName -> !elements.contains(fullName))
        .forEach(fullName -> present.add(last(fullName)));
    Set<IExpr> values = new HashSet<>();
    for (Relation equation : equations) {
      Variable lhs = byValue.get(equation.lhs());
      Variable rhs = byValue.get(equation.rhs());
      if (lhs == null || rhs == null || !last(lhs.name).equals(last(rhs.name))) {
        addVariables(equation.lhs(), values);
        addVariables(equation.rhs(), values);
      }
    }
    reactions.forEach(branches -> branches.forEach(reaction -> {
      Simulation.map(reaction, x -> {
        addVariables(x, values);
        return x;
      });
      // an event also uses the variables which it sets
      Stream.concat(reaction.assignments().stream(), reaction.reinits().stream())
          .forEach(relation -> addVariables(relation.lhs(), values));
    }));
    values.forEach(value -> present.add(last(byValue.get(value).name)));
    elements.removeIf(fullName -> present.contains(last(fullName)) || variables.get(fullName).isFlow);
    equations.removeIf(equation -> {
      Variable lhs = byValue.get(equation.lhs());
      return lhs != null && elements.contains(lhs.name) && byValue.containsKey(equation.rhs());
    });
    elements.forEach(fullName -> byValue.remove(valueOf(variables.remove(fullName))));
    determined.removeAll(elements);
    mentioned.removeAll(elements);
  }

  private void addVariables(IExpr expr, Set<IExpr> values) {
    expr.has(x -> {
      IExpr value = x.isAST1() && x.head().isAST1() && x.head().head().isAST(S.Derivative, 2)
          ? F.unaryAST1(x.head().first(), x.first())
          : x;
      if (byValue.containsKey(value)) {
        values.add(value);
      }
      return false;
    }, true);
  }

  /**
   * Whether a connector in a <code>connect</code> equation is one of the model itself, which is seen
   * from the inside, and not one of its components.
   */
  private boolean isInside(String connector, String prefix) {
    for (Map.Entry<String, String> alias : aliases.entrySet()) {
      if (isPartOf(prefix + connector, alias.getKey())) {
        // the connection belongs to the model with the inner element
        String target = alias.getValue();
        String scope = target.substring(0, target.lastIndexOf('.') + 1);
        return isInside(canonical(prefix + connector).substring(scope.length()), scope);
      }
    }
    String[] parts = connector.split("\\.");
    boolean isOwn = connectors.containsKey(prefix + parts[0]) || isSignal(prefix + parts[0])
        || parts.length == 1;
    boolean isComponent = !isOwn && (parts.length == 2
        || connectors.containsKey(prefix + parts[0] + "." + parts[1]));
    if (!isOwn && !isComponent) {
      throw unsupported(SystemModelFactory.INNER_CONNECTOR + prefix + connector);
    }
    if (!isSignal(prefix + connector) && !connectors.containsKey(prefix + connector)) {
      throw unsupported("not a connector: " + prefix + connector);
    }
    return isOwn;
  }

  private String lastFlow(String fullName) {
    String variable = fullName;
    while (!flows.computeIfAbsent(variable, v -> v).equals(variable)) {
      variable = flows.get(variable);
    }
    return variable;
  }

  /**
   * The sum of the connected flow variables is zero. Flows into a component are positive; seen from
   * the inside of the component, what flows into it through its connector comes from there. A
   * connector which isn't connected has no flow.
   */
  private void balanceFlows() {
    Map<String, IASTAppendable> sums = new LinkedHashMap<>();
    for (String flow : List.copyOf(flows.keySet())) {
      boolean isInside = flow.endsWith(INSIDE);
      IExpr value = valueOf(variables.get(isInside ? flow.substring(0, flow.length() - 1) : flow));
      sums.computeIfAbsent(lastFlow(flow), f -> F.PlusAlloc(4))
          .append(isInside ? F.Negate(value) : value);
    }
    sums.values().forEach(sum -> equations.add(new Relation(F.C0, sum.oneIdentity0())));
  }

  /** The connected flow variables by the last one of them, see {@link #flows}. */
  private Map<String, List<String>> flowSets = Map.of();

  /** The flow variable of the connector with a <code>stream</code> variable. */
  private String flowOf(String stream) {
    for (String connector = SystemModel.enclosing(stream); !connector.isEmpty(); connector =
        SystemModel.enclosing(connector)) {
      String prefix = connector + ".";
      List<String> names = connectors.getOrDefault(connector, List.of()).stream()
          .map(name -> prefix + name).filter(name -> variables.get(name).isFlow).toList();
      if (names.size() == 1) {
        return names.get(0);
      }
    }
    throw unsupported("the connector with the stream variable " + stream
        + " doesn't have exactly one flow variable");
  }

  /** The least flow with which the values of streams are mixed, for the time when nothing flows. */
  private static final double SMALLEST_FLOW = 1.0e-7;

  /**
   * The value of a <code>stream</code> variable for a flow out of the place where connectors meet:
   * the mean value of what flows into it through the other connectors.
   *
   * @param isInside whether the connector belongs to the model with the <code>connect</code>
   *        equations, and not to a component of it
   */
  private IExpr mixed(String stream, boolean isInside) {
    engine.checkTimeLimit();
    String own = flowOf(stream);
    String flow = own + (isInside ? INSIDE : "");
    String end = stream.substring(SystemModel.enclosing(own).length());
    List<IExpr> values = new ArrayList<>();
    List<IExpr> weights = new ArrayList<>();
    List<String> others = flowSets.getOrDefault(lastFlow(flow), List.of()).stream()
        .filter(other -> !other.equals(flow)).toList();
    for (String other : others) {
      boolean isOtherInside = other.endsWith(INSIDE);
      String variable = isOtherInside ? other.substring(0, other.length() - 1) : other;
      if (others.size() > 1 && (isOtherInside ? variables.get(variable).isOnlyOut
          : variables.get(variable).isOnlyIn).getAsBoolean()) {
        // nothing comes from there, such as from a sensor of the pressure
        continue;
      }
      String otherStream = SystemModel.enclosing(variable) + end;
      IExpr value = valueOf(variables.get(variable));
      values.add(isOtherInside ? mixed(otherStream, false)
          : valueOf(variables.get(otherStream)));
      weights.add(F.Max(isOtherInside ? value : F.Negate(value), F.num(SMALLEST_FLOW)));
    }
    if (values.isEmpty()) {
      return isInside && !others.isEmpty() ? F.C0 : valueOf(variables.get(stream));
    }
    if (values.stream().distinct().count() == 1) {
      return values.get(0);
    }
    IASTAppendable sum = F.PlusAlloc(values.size());
    IASTAppendable weight = F.PlusAlloc(values.size());
    for (int i = 0; i < values.size(); i++) {
      sum.append(F.Times(weights.get(i), values.get(i)));
      weight.append(weights.get(i));
    }
    return F.Divide(sum, weight);
  }

  /**
   * Add the equations of the <code>stream</code> variables in the connectors of a component which are
   * connected inside of it: what flows out there is what the components inside give.
   */
  private void addStreams() {
    if (variables.values().stream().noneMatch(variable -> variable.isStream)) {
      return;
    }
    flowSets = new HashMap<>();
    for (String flow : List.copyOf(flows.keySet())) {
      flowSets.computeIfAbsent(lastFlow(flow), x -> new ArrayList<>()).add(flow);
    }
    for (Variable variable : List.copyOf(variables.values())) {
      if (variable.isStream) {
        String flow = flowOf(variable.name) + INSIDE;
        if (flows.containsKey(flow)
            && flowSets.getOrDefault(lastFlow(flow), List.of()).size() > 1) {
          equations.add(new Relation(valueOf(variable), mixed(variable.name, true)));
        }
      }
    }
  }

  private void connectSignals(String from, String to, String prefix) {
    IExpr source = valueOf(variables.get(from));
    IExpr target = valueOf(variables.get(to));
    determine(source, prefix);
    determine(target, prefix);
    String a = last(from);
    String b = last(to);
    if (!a.equals(b)) {
      // a connection of two variables which are already connected says nothing new
      connected.put(a, b);
      equations.add(new Relation(target, source));
    }
  }

  /** The last variable of the set of connected ones. */
  private String last(String fullName) {
    String variable = fullName;
    while (connected.containsKey(variable)) {
      variable = connected.get(variable);
    }
    return variable;
  }

  private List<Relation> relations(List<Equation> changes, Scope scope) {
    List<Relation> list = new ArrayList<>();
    for (Equation change : changes) {
      equation(change, scope, list);
    }
    return list;
  }

  /**
   * The condition of an event, in which <code>edge(b)</code> and <code>change(x)</code> are the
   * conditions which become true at the same time. Each one triggers on its own.
   */
  IExpr triggers(IExpr condition) {
    IASTAppendable triggers = F.ListAlloc();
    for (IExpr trigger : condition.makeList()) {
      IExpr part = trigger;
      if (!trigger.isFree(INITIAL)) {
        // nothing changes at the start
        IExpr atStart = engine.evaluate(withoutPre(F.subst(trigger, INITIAL, S.True)));
        if (!atStart.isFalse()) {
          triggers.append(atStart.isTrue() ? INITIAL : F.And(INITIAL, atStart));
        }
        part = engine.evaluate(F.subst(trigger, INITIAL, S.False));
      }
      if (part.isAnd()) {
        // a part which only depends on parameters doesn't trigger
        part = engine.evaluate(((IAST) part).map(this::decided));
      }
      if (part.isFalse()) {
        continue;
      }
      if (part.isAST(GUARDED, 3)) {
        // the second argument may have got a value
        IExpr guard = engine.evaluate(valuesBefore(part.second()));
        if (!guard.isFalse()) {
          triggers.append(guard.isTrue() ? part.first()
              : F.binaryAST2(GUARDED, part.first(), guard));
        }
        continue;
      }
      List<IExpr> instants = new ArrayList<>();
      List<IExpr> others = new ArrayList<>();
      addInstants(instants, others, part);
      if (others.isEmpty()) {
        instants.forEach(triggers::append);
      } else if (part.isFree(x -> instant(x) != null, false)) {
        triggers.append(part);
      } else if (!instants.isEmpty() && others.stream().allMatch(this::isDiscrete)) {
        // while another part is true, the whole condition can't become true
        IExpr other = F.ast(others.toArray(new IExpr[others.size()]), S.Or).oneIdentity0();
        triggers.append(other);
        IExpr guard = F.Not(F.unaryAST1(PRE, other));
        instants.forEach(x -> triggers.append(x.isAST(GUARDED, 3)
            ? F.binaryAST2(GUARDED, x.first(), F.And(x.second(), guard))
            : F.binaryAST2(GUARDED, x, guard)));
      } else {
        throw unsupported("the condition of an event of " + name
            + " contains edge or change as a part of another condition");
      }
    }
    return triggers.argSize() == 1 ? triggers.arg1() : triggers;
  }

  /**
   * The value of a condition which only depends on parameters, or the condition. The parameters of a
   * parametric simulation have no value here.
   */
  IExpr decided(IExpr condition) {
    if (condition.isTrue() || condition.isFalse()
        || !isClosed(replace(condition, x -> bySymbol.containsKey(x) ? F.C0 : F.NIL))) {
      return condition;
    }
    try {
      IExpr value = isVaried(condition, new HashSet<>()) ? condition : knownValue(condition);
      return value.isTrue() || value.isFalse() ? value : condition;
    } catch (ArgumentTypeException mayChange) {
      return condition;
    }
  }

  /** Whether an expression depends on a parameter which should stay a symbol. */
  private boolean isVaried(IExpr expr, Set<Parameter> seen) {
    return !varied.isEmpty() && !expr.isFree(x -> {
      Parameter parameter = bySymbol.get(x);
      if (parameter == null || !seen.add(parameter)) {
        return false;
      }
      return varied.stream()
          .anyMatch(key -> Simulation.nameOf(key, Set.of(parameter.name), engine) != null)
          || parameter.value() != null && isVaried(parameter.value(), seen);
    }, false);
  }

  /**
   * The value before an event, without the instants <code>edge(b)</code> and <code>change(x)</code>
   * in it: these are false before it.
   */
  private IExpr valuesBefore(IExpr condition) {
    return F.subst(condition, x -> {
      if (!x.isAST(PRE, 2) || !hasInstant(x.first())) {
        return F.NIL;
      }
      IExpr value = engine.evaluate(withoutPre(x.first()));
      return value.isTrue() || value.isFalse() ? value : F.unaryAST1(PRE, value);
    });
  }

  /** Whether a condition only depends on Integer and Boolean variables and on values before. */
  private boolean isDiscrete(IExpr condition) {
    return !hasInstant(condition) && F.subst(condition,
        x -> byValue.containsKey(x)
            && (byValue.get(x).isInteger() || byValue.get(x).isBoolean()) ? F.C0 : F.NIL)
        .isFree(time);
  }

  /** Split a condition into the ones which are true at an instant, and the others. */
  private void addInstants(List<IExpr> instants, List<IExpr> others, IExpr condition) {
    if (condition.isOr()) {
      ((IAST) condition).forEach(x -> addInstants(instants, others, x));
      return;
    }
    if (condition.isAnd()) {
      // edge(b) is a product itself
      IExpr product = engine.evaluate(((IAST) condition).map(this::decided));
      if (product.isFalse()) {
        return;
      }
      if (!product.isAnd()) {
        addInstants(instants, others, product);
        return;
      }
      condition = product;
      IAST and = (IAST) condition;
      int or = and.indexOf(x -> x.isOr() && hasInstant(x));
      if (or > 0) {
        for (IExpr choice : (IAST) and.get(or)) {
          IASTAppendable part = F.ast(S.And, and.argSize() + 2);
          for (int i = 1; i < and.size(); i++) {
            IExpr x = i == or ? choice : and.get(i);
            if (x.isAnd()) {
              part.appendArgs((IAST) x);
            } else {
              part.append(x);
            }
          }
          addInstants(instants, others, part);
        }
        return;
      }
    }
    IExpr instant = condition.isAST(SAMPLE) ? condition : instant(condition);
    if (instant == null) {
      others.add(condition);
    } else {
      instants.add(instant);
    }
  }

  /**
   * The condition which becomes true at the instant when <code>b and not pre(b)</code>, <code>not b
   * and pre(b)</code> or <code>n <> pre(n)</code> holds. With a further condition it is
   * {@link #GUARDED} by it.
   *
   * @return <code>null</code> for another expression
   */
  private IExpr instant(IExpr expr) {
    if (expr.isAnd()) {
      IAST and = (IAST) expr;
      for (int i = 1; i <= and.argSize(); i++) {
        IExpr changed = and.get(i).isAST(S.Unequal, 3) ? instant(and.get(i)) : null;
        if (changed != null) {
          return F.binaryAST2(GUARDED, changed, and.splice(i).oneIdentity1());
        }
      }
      for (IExpr x : and) {
        // the value before the event is the opposite one
        IExpr before = x.isNot() ? x.first() : x;
        if (before.isAST(PRE, 2)) {
          IExpr now = x.isNot() ? before.first() : engine.evaluate(F.Not(before.first()));
          Predicate<IExpr> isNow =
              y -> y.equals(now) || !x.isNot() && engine.evaluate(y).equals(now);
          if (and.exists(isNow)) {
            IAST others = and.removeIf(y -> y == x || isNow.test(y));
            return others.isEmpty() ? now
                : F.binaryAST2(GUARDED, now, others.oneIdentity1());
          }
        }
      }
      return null;
    }
    if (expr.isAST(S.Unequal, 3)) {
      for (int i = 1; i <= 2; i++) {
        IExpr value = ((IAST) expr).get(3 - i);
        if (((IAST) expr).get(i).equals(F.unaryAST1(PRE, value)) && byValue.containsKey(value)) {
          if (!byValue.get(value).isInteger()) {
            throw unsupported("an event of " + name + " with change of a real variable: "
                + byValue.get(value).name);
          }
          return F.unaryAST1(CHANGE, value);
        }
      }
    }
    return null;
  }

  /** An equation between two truth values is one between their numbers. */
  private Relation relation(IExpr lhs, IExpr rhs) {
    return isTruthValue(lhs) || isTruthValue(rhs) ? new Relation(number(lhs), number(rhs))
        : new Relation(lhs, rhs);
  }

  // ---------------------------------------------------------------------------- algorithms

  /**
   * Add the equations of the variables which an algorithm determines. A <code>when</code> statement
   * is an event.
   */
  private void algorithm(Algorithm algorithm, Scope scope) {
    List<Statement> whens = algorithm.statements().stream().filter(Procedure::isWhen).toList();
    List<Statement> others =
        algorithm.statements().stream().filter(s -> !Procedure.isWhen(s)).toList();
    Set<String> targets = Procedure.targets(others);
    int[] counts = {equations.size(), initialEquations.size(), reactions.size()};
    try {
      statements(others, targets, scope, algorithm.isInitial());
      if (reactions.size() == counts[2] && equations.subList(counts[0], equations.size()).stream()
          .anyMatch(equation -> hasInstant(equation.rhs()))) {
        throw unsupported("edge and change are only possible in the events of " + name
            + ", not in an algorithm of " + scope.model.name());
      }
    } catch (ArgumentTypeException noEquations) {
      equations.subList(counts[0], equations.size()).clear();
      initialEquations.subList(counts[1], initialEquations.size()).clear();
      reactions.subList(counts[2], reactions.size()).clear();
      if (algorithm.isInitial() || !addAlgorithmEvent(others, targets, scope)) {
        throw noEquations;
      }
    }
    initial = INITIAL;
    for (Statement when : whens) {
      List<Reaction> branches = new ArrayList<>();
      for (StatementBranch branch : when.branches()) {
        Set<String> assigned = Procedure.targets(branch.statements());
        assigned.stream().filter(targets::contains).findFirst().ifPresent(target -> {
          throw unsupported("an event and another statement of an algorithm determine "
              + scope.prefix + target);
        });
        Procedure event = procedure(assigned, scope, true, false);
        List<IExpr> before =
            assigned.stream().flatMap(t -> ModelicaArrays.flat(event.value(t)).stream()).toList();
        event.execute(branch.statements());
        List<Relation> assignments = new ArrayList<>();
        int i = 0;
        for (String target : assigned) {
          List<IExpr> values = ModelicaArrays.flat(event.value(target));
          List<Variable> elements = elements(canonical(scope.prefix + target));
          for (int k = 0; k < values.size(); k++) {
            if (!values.get(k).equals(before.get(i++))) {
              assignments.add(relation(valueOf(elements.get(k)), values.get(k)));
            }
          }
        }
        branches.add(new Reaction(triggers(expression(branch.header(), scope)), assignments, List.of(),
            false));
      }
      reactions.add(branches);
    }
  }

  /** Add the equations of the variables which statements outside of <code>when</code> determine. */
  private void statements(List<Statement> statements, Set<String> targets, Scope scope,
      boolean isInitial) {
    Procedure procedure = procedure(targets, scope, false, isInitial);
    procedure.execute(statements);
    for (String target : targets) {
      List<IExpr> values = ModelicaArrays.flat(procedure.value(target));
      List<Variable> elements = elements(canonical(scope.prefix + target));
      for (int i = 0; i < values.size(); i++) {
        Variable variable = elements.get(i);
        IExpr value = values.get(i);
        if (procedure.isOpen(value)) {
          continue;
        }
        if (variable.isInteger() && !value.isFree(x -> isLast(variable, x, procedure), false)) {
          keepLastValue(variable, value, procedure, isInitial, scope);
        } else {
          (isInitial ? initialEquations : equations)
              .add(relation(valueOf(variable), value));
        }
      }
    }
  }

  /** Whether <code>edge</code> or <code>change</code> is in an expression. */
  private boolean hasInstant(IExpr expr) {
    return !expr.isFree(x -> x.isAST() && instant(x) != null, false);
  }

  /**
   * Add the event of an algorithm which only depends on Integer and Boolean variables: its statements
   * are executed for the numbers whenever one of these variables changes.
   *
   * @return <code>false</code> if the algorithm uses or determines other variables
   */
  private boolean addAlgorithmEvent(List<Statement> statements, Set<String> targets,
      Scope scope) {
    Set<String> ids = new HashSet<>();
    if (!namesIn(statements, ids) || ids.contains("time")) {
      return false;
    }
    Set<Variable> assigned = targets.stream()
        .flatMap(target -> elements(canonical(scope.prefix + target)).stream())
        .collect(Collectors.toCollection(LinkedHashSet::new));
    List<String> paths = ids.stream().map(id -> canonical(scope.prefix + id)).toList();
    Predicate<String> isUsed = key -> paths.stream().anyMatch(path -> isPartOf(key, path));
    List<Variable> used = variables.values().stream()
        .filter(v -> isUsed.test(v.name) && !assigned.contains(v)).toList();
    if (used.isEmpty() || assigned.contains(null)
        || !Stream.concat(used.stream(), assigned.stream()).allMatch(Variable::isInteger)) {
      return false;
    }
    List<Parameter> constants = parameters.entrySet().stream()
        .filter(p -> isUsed.test(p.getKey()) && p.getValue().known == null)
        .map(Map.Entry::getValue).toList();
    AlgorithmFunction function = new AlgorithmFunction(statements, targets, List.copyOf(assigned),
        used, constants, scope);
    ISymbol head = F.localFunction(
        scope.model.name().substring(scope.model.name().lastIndexOf('.') + 1), function);
    IASTAppendable triggers = F.ListAlloc();
    used.forEach(v -> triggers.append(F.unaryAST1(CHANGE, valueOf(v))));
    List<Relation> assignments = new ArrayList<>();
    int index = 0;
    for (Variable variable : assigned) {
      IExpr value = valueOf(variable);
      initialEquations.add(new Relation(F.unaryAST1(START, value),
          function.call(head, index, true)));
      assignments.add(new Relation(value, function.call(head, index++, false)));
    }
    reactions.add(List.of(new Reaction(triggers.argSize() == 1 ? triggers.arg1() : triggers,
        assignments, List.of(), false, true)));
    for (Variable variable : used) {
      references.add(variable.name);
    }
    mention(scope);
    return true;
  }

  /**
   * Collect the first parts of the names in statements.
   *
   * @return <code>false</code> for a statement whose names aren't the ones of variables
   */
  private static boolean namesIn(List<Statement> statements, Set<String> ids) {
    for (Statement statement : statements) {
      if (Procedure.isWhen(statement)) {
        return false;
      }
      Stream.concat(statement.targets().stream(), Stream.ofNullable(statement.value()))
          .forEach(text -> ids.addAll(ModelicaParser.names(text)));
      for (StatementBranch branch : statement.branches()) {
        if (branch.header() != null) {
          ids.addAll(ModelicaParser.names(branch.header()));
        }
        if (!namesIn(branch.statements(), ids)) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * The values which the statements of an algorithm give to its variables, as a function of the
   * numbers of all the variables. The arguments are the number of the result, whether the simulation
   * starts, the values before the event of the variables which the algorithm determines, the
   * values of the other ones now and before the event, and the ones of the parameters.
   */
  private final class AlgorithmFunction extends AbstractCoreFunctionEvaluator {
    private final List<Statement> statements;
    private final Set<String> targets;
    private final List<Variable> assigned;
    private final List<Variable> used;
    private final List<Parameter> constants;
    private final Scope scope;
    private final AtomicReference<Results> last =
        new AtomicReference<>(new Results(F.NIL, List.of()));

    /** The arguments of a call and its results. */
    private record Results(IAST arguments, List<IExpr> values) {
    }

    AlgorithmFunction(List<Statement> statements, Set<String> targets, List<Variable> assigned,
        List<Variable> used, List<Parameter> constants, Scope scope) {
      this.statements = statements;
      this.targets = targets;
      this.assigned = assigned;
      this.used = used;
      this.constants = constants;
      this.scope = scope;
    }

    IExpr call(ISymbol head, int index, boolean isInitial) {
      IASTAppendable call = F.ast(head);
      call.append(index);
      call.append(isInitial ? F.C1 : F.C0);
      assigned.forEach(v -> call.append(F.unaryAST1(PRE, valueOf(v))));
      used.forEach(v -> {
        call.append(valueOf(v));
        call.append(F.unaryAST1(PRE, valueOf(v)));
      });
      constants.forEach(parameter -> call.append(parameter.symbol));
      return call;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine evalEngine) {
      IASTAppendable numbers = F.ListAlloc(ast.argSize());
      int first = ast.argSize() - constants.size();
      for (int i = 1; i < ast.size(); i++) {
        IExpr value = zeroOrOne(evalEngine.evaluate(ast.get(i)));
        if (i <= first && value.isReal()) {
          value = F.ZZ(Math.round(value.evalfNaN()));
        }
        if (!value.isReal() && !(i > first && areNumbers(value))) {
          return F.NIL;
        }
        numbers.append(value);
      }
      IAST arguments = numbers.rest();
      synchronized (this) {
        if (!arguments.equals(last.get().arguments)) {
          last.set(new Results(arguments, results(arguments)));
        }
        return last.get().values.get(numbers.arg1().toIntDefault());
      }
    }

    private List<IExpr> results(IAST arguments) {
      Map<Variable, IExpr> now = new HashMap<>();
      Map<Variable, IExpr> before = new HashMap<>();
      int i = 2;
      for (Variable variable : assigned) {
        before.put(variable, arguments.get(i++));
      }
      for (Variable variable : used) {
        now.put(variable, arguments.get(i++));
        before.put(variable, arguments.get(i++));
      }
      IASTAppendable rules = F.ListAlloc();
      for (Parameter parameter : constants) {
        rules.append(F.Rule(parameter.symbol, arguments.get(i++)));
      }
      Scope numbers = new Scope(scope.prefix, scope.model, scope.locals, scope.instance,
          scope.self) {
        @Override
        public IExpr apply(String reference, int order) {
          Variable variable = variables.get(canonical(scope.prefix + reference));
          IExpr value = variable == null ? null
              : (order == PRE || !now.containsKey(variable) ? before : now).get(variable);
          return value == null ? F.subst(super.apply(reference, order), rules)
              : variable.isBoolean() ? F.booleSymbol(!value.isZero()) : value;
        }
      };
      IExpr outer = initial;
      initial = arguments.arg1().isOne() ? S.True : S.False;
      try {
        // the statements are repeated until pre(x) = x
        for (int round = 0; round < MAX_ROUNDS; round++) {
          engine.checkTimeLimit();
          List<IExpr> results = run(numbers);
          initial = S.False;
          boolean isSettled = true;
          for (int k = 0; k < results.size(); k++) {
            isSettled &= results.get(k).equals(before.put(assigned.get(k), results.get(k)));
          }
          for (Variable variable : used) {
            isSettled &= now.get(variable).equals(before.put(variable, now.get(variable)));
          }
          if (isSettled) {
            return results;
          }
        }
      } finally {
        initial = outer;
      }
      throw unsupported("the variables of an algorithm of " + scope.model.name()
          + " don't settle after an event");
    }

    private List<IExpr> run(Scope numbers) {
      Procedure procedure = new Procedure("an algorithm of " + scope.model.name(), numbers, time,
          FlatModel.this::comparedAsTruthValues, FlatModel.this::callValue, engine);
      for (String target : targets) {
        procedure.declare(target, "Integer", arrays.get(canonical(scope.prefix + target)),
            numbers.valueOf(target));
      }
      procedure.execute(statements);
      List<IExpr> results = new ArrayList<>();
      for (String target : targets) {
        for (IExpr element : ModelicaArrays.flat(procedure.result(target))) {
          IExpr value = zeroOrOne(element);
          if (!value.isInteger()) {
            throw unsupported("the value of " + scope.prefix + target + " isn't a number: " + value);
          }
          results.add(value);
        }
      }
      return results;
    }
  }

  /** The most times which the statements of an algorithm are executed at one event. */
  private static final int MAX_ROUNDS = 100;

  /**
   * Add the events of an Integer or Boolean variable which an algorithm sets only in some branches. In
   * the other ones it keeps its last value, or its start value at the start. A fixed start value
   * is the last one before the start, too: a branch which is active then sets the variable.
   *
   * @param value a tree of <code>If</code> expressions
   */
  private void keepLastValue(Variable variable, IExpr value, Procedure procedure,
      boolean isInitial, Scope scope) {
    if (isInitial) {
      initialEquations.add(relation(valueOf(variable), replace(value,
          x -> isLast(variable, x, procedure) ? startOf(variable) : F.NIL)));
    } else {
      IExpr start = F.unaryAST1(START, valueOf(variable));
      IExpr last = variable.isBoolean() ? F.Greater(start, F.C1D2) : start;
      initialEquations.add(new Relation(start, number(
          replace(value, x -> isLast(variable, x, procedure) ? last : F.NIL))));
      addEvents(variable, value, procedure, scope.model.name());
    }
  }

  private static IExpr startOf(Variable variable) {
    return variable.start != null ? variable.start : variable.isBoolean() ? S.False : F.C0;
  }

  /** The last value of a variable between two events, which is a truth value for a Boolean one. */
  private IExpr lastOf(Variable variable) {
    IExpr value = valueOf(variable);
    return variable.isBoolean() ? F.Greater(value, F.C1D2) : value;
  }

  /** Whether an expression stands for the last value of a variable. */
  private boolean isLast(Variable variable, IExpr expr, Procedure procedure) {
    return procedure != null && procedure.isOpen(expr) || expr.equals(lastOf(variable));
  }

  /**
   * Add the events of a variable which may keep its last value.
   *
   * @param procedure the statements which set the variable, <code>null</code> for an equation
   */
  private void addEvents(Variable variable, IExpr value, Procedure procedure, String modelName) {
    int count = reactions.size();
    try {
      addChanges(variable, value, List.of(), procedure, modelName);
    } catch (ArgumentTypeException otherValues) {
      reactions.subList(count, reactions.size()).clear();
      // the event of an algorithm sets all its variables
      if (procedure != null || !addChangesOfInputs(variable, value, procedure)) {
        throw otherValues;
      }
    }
  }

  /**
   * Add an event of a variable which happens when one of the Integer and Boolean variables in its
   * value changes, and at the times of the samples in it.
   *
   * @return <code>false</code> if the value also depends on other variables or on the time
   */
  private boolean addChangesOfInputs(Variable variable, IExpr value, Procedure procedure) {
    IExpr newValue = replace(value, x -> isLast(variable, x, procedure)
        ? F.unaryAST1(PRE, lastOf(variable))
        : F.NIL);
    Set<IExpr> inputs = new LinkedHashSet<>();
    IExpr others = replace(newValue, x -> {
      if (!byValue.containsKey(x)) {
        return F.NIL;
      }
      inputs.add(x);
      return F.C0;
    });
    inputs.remove(valueOf(variable));
    if (inputs.isEmpty() || !others.isFree(time)
        || !inputs.stream().allMatch(x -> byValue.get(x).isInteger())) {
      return false;
    }
    IASTAppendable triggers = F.ListAlloc();
    inputs.forEach(x -> triggers.append(F.unaryAST1(CHANGE, x)));
    // the value may also change at the times of a sample
    Simulation.samples(newValue).forEach(triggers::append);
    reactions.add(List.of(new Reaction(triggers.argSize() == 1 ? triggers.arg1() : triggers,
        List.of(relation(valueOf(variable), newValue)), List.of(), false)));
    return true;
  }

  /** @param procedure the statements which set the variable, <code>null</code> for an equation */
  private void addChanges(Variable variable, IExpr value, List<IExpr> conditions,
      Procedure procedure, String modelName) {
    if (isLast(variable, value, procedure)) {
      return;
    }
    if (value.isAST(S.Piecewise, 3) && value.first().isList()) {
      // an if expression in a statement
      IExpr choices = value.second();
      IAST cases = (IAST) value.first();
      for (int i = cases.argSize(); i > 0; i--) {
        choices = F.If(cases.get(i).second(), cases.get(i).first(), choices);
      }
      addChanges(variable, choices, conditions, procedure, modelName);
      return;
    }
    if (value.isAST(S.If, 4)) {
      IAST choice = (IAST) value;
      List<IExpr> first = new ArrayList<>(conditions);
      first.add(choice.arg1());
      addChanges(variable, choice.arg2(), first, procedure, modelName);
      List<IExpr> second = new ArrayList<>(conditions);
      second.add(F.Not(choice.arg1()));
      addChanges(variable, choice.arg3(), second, procedure, modelName);
      return;
    }
    if (!value.isFree(byValue::containsKey, false) || !value.isFree(time)) {
      throw unsupported((procedure == null ? "an equation of " : "an algorithm of ") + modelName
          + " may keep the last value of "
          + variable.name + ", so its other values have to be constant: " + value);
    }
    IASTAppendable condition = F.ast(S.And, conditions.size() + 1);
    conditions.forEach(condition::append);
    if (procedure == null) {
      condition.append(F.Unequal(valueOf(variable), value));
    }
    IExpr triggers = triggers(condition.oneIdentity0());
    boolean isInstant = triggers.isList() || !triggers.isFree(x -> x.isAST(CHANGE), false)
        || !triggers.isFree(SAMPLE) || !triggers.isFree(GUARDED);
    reactions.add(List.of(new Reaction(isInstant ? triggers : F.unaryAST1(LATCH, triggers),
        List.of(relation(valueOf(variable), value)), List.of(), false)));
  }

  /**
   * A procedure for statements which change variables of the model.
   *
   * @param isEvent whether the variables have the values before the event at the start; otherwise
   *        they have their start values, or their last ones if they only change in events
   * @param isInitial whether the statements belong to the start of the simulation
   */
  private Procedure procedure(Set<String> targets, Scope scope, boolean isEvent,
      boolean isInitial) {
    Procedure procedure =
        new Procedure("an algorithm of " + scope.model.name(), scope, time,
            this::comparedAsTruthValues, this::callValue, engine);
    for (String target : targets) {
      String fullName = canonical(scope.prefix + target);
      if (target.indexOf('.') >= 0
          || !variables.containsKey(fullName) && !arrays.containsKey(fullName)
          || elements(fullName).stream().anyMatch(Objects::isNull)) {
        throw unsupported("not a variable which an algorithm can change: " + fullName);
      }
      Iterator<Variable> elements = elements(fullName).iterator();
      IExpr value = ModelicaArrays.map(scope.valueOf(target), x -> {
        Variable variable = elements.next();
        if (isEvent) {
          return scope.apply(variable.name.substring(scope.prefix.length()),
              ModelicaParser.Names.PRE);
        }
        // between two events the last value is the current one
        return variable.isInteger()
            ? procedure.keptValue(variable.name,
                isInitial ? startOf(variable) : lastOf(variable))
            : procedure.openValue(variable.name, startOf(variable));
      });
      // an array may have no elements
      boolean isInteger = elements(fullName).stream().anyMatch(Variable::isInteger);
      procedure.declare(target, isInteger ? "Integer" : "Real", arrays.get(fullName), value);
    }
    return procedure;
  }

  /**
   * The declaration of an element.
   *
   * @param scope the names which are known where it is declared
   * @param valueScope the names which are known where it gets its value: this may be an
   *        <code>extends</code> clause
   */
  private record Member(Declaration declaration, ModelNames scope, ModelNames valueScope) {
  }

  /** The statements of a function, and the names which are known around them. */
  private record Body(List<Statement> statements, ModelNames scope) {
  }

  /** The elements of a function or record by their names, the inherited ones first. */
  private Map<String, Member> members(Type function) {
    Map<String, Member> members = new LinkedHashMap<>();
    addMembers(members, function, 0);
    return members;
  }

  private void addMembers(Map<String, Member> members, Type type, int depth) {
    SystemModel function = type.model();
    if (!function.isParsed()) {
      throw unsupported("the source code of " + function.name()
          + " has elements which can't be simulated");
    }
    if (depth > MAX_DEPTH) {
      throw unsupported("the model " + function.name() + " extends itself");
    }
    ModelNames scope = new ModelNames(function, type);
    for (Extension extension : function.extendsModels()) {
      Type base = scope.type(extension.model());
      if (base == null) {
        throw unsupported("the model " + extension.model() + " isn't loaded");
      }
      addMembers(members, base, depth + 1);
      extension.modifiers().forEach((key, value) -> {
        Member member = members.get(key);
        if (member != null) {
          members.put(key,
              new Member(member.declaration().withValue(value), member.scope(), scope));
        }
      });
    }
    // the ones of a record whose elements are parameters
    function.parameters().forEach(d -> members.put(d.baseName(), new Member(d, scope, scope)));
    registry.elements(withReplacedTypes(function, scope, new HashMap<>()))
        .forEach(d -> members.put(d.baseName(), new Member(d, scope, scope)));
  }

  /** The algorithm of a function or of one which it extends, <code>null</code> without one. */
  private Body body(Type type, int depth) {
    SystemModel function = type.model();
    ModelNames scope = new ModelNames(function, type);
    if (!function.algorithms().isEmpty()) {
      return new Body(
          function.algorithms().stream().flatMap(a -> a.statements().stream()).toList(),
          scope);
    }
    for (Extension extension : function.extendsModels()) {
      Type base = depth > MAX_DEPTH ? null : scope.type(extension.model());
      Body body = base == null ? null : body(base, depth + 1);
      if (body != null) {
        return body;
      }
    }
    return null;
  }

  /**
   * The values of the outputs of a function, or the value of a record which is made by its name.
   *
   * @return <code>null</code> if there is no such function
   */
  private List<IExpr> call(String functionName, List<IExpr> arguments, Map<String, IExpr> named,
      ModelNames scope) {
    Type type = scope.type(functionName);
    SystemModel function = type == null ? null : type.model();
    String externalName = function == null ? functionName : function.name();
    if (ExternalFunctions.isExternal(externalName)) {
      return ExternalFunctions.call(externalName, arguments, named, this::knownValue, engine);
    }
    if (function == null || !function.isFunction() && !isRecord(function)) {
      return null;
    }
    if (isComplex(function)) {
      return List.of(complexNumber(function, arguments, named));
    }
    return nestedCall(type, arguments, named);
  }

  private List<IExpr> nestedCall(Type type, List<IExpr> arguments, Map<String, IExpr> named) {
    if (calls >= MAX_CALLS) {
      throw unsupported(
          "the calls of the function " + type.model().name() + " are nested too deeply");
    }
    engine.checkTimeLimit();
    calls++;
    try {
      return symbolicOrNumericCall(type, arguments, named);
    } finally {
      calls--;
    }
  }

  /** A function which is an argument of another one. */
  private record FunctionValue(SystemModel model, Type around, Scope outer, List<String> names) {
  }

  /** The functions which are arguments, with their numbers in {@link #FUNCTION}. */
  private final Map<FunctionValue, Integer> functionValues = new LinkedHashMap<>();
  private final List<Type> functionTypes = new ArrayList<>();

  /** The value of a function, which already has some of its arguments. */
  private IExpr functionValue(Type type, Map<String, IExpr> arguments) {
    FunctionValue function = new FunctionValue(type.model(), type.around, type.outer,
        List.copyOf(arguments.keySet()));
    int index = functionValues.computeIfAbsent(function, x -> {
      functionTypes.add(type);
      return functionTypes.size() - 1;
    });
    IASTAppendable value = F.ast(FUNCTION, arguments.size() + 1);
    value.append(F.ZZ(index));
    function.names().forEach(id -> value.append(arguments.get(id)));
    return value;
  }

  /** Call a function which is the value of an argument with the rest of its arguments. */
  private List<IExpr> callValue(IExpr value, List<IExpr> arguments, Map<String, IExpr> named) {
    if (!value.isAST(FUNCTION)) {
      throw unsupported("not a function: " + value);
    }
    int index = value.first().toIntDefault();
    Type type = functionTypes.get(index);
    List<String> names = List.copyOf(functionValues.keySet()).get(index).names();
    Map<String, IExpr> all = new LinkedHashMap<>(named);
    for (int i = 0; i < names.size(); i++) {
      all.put(names.get(i), ((IAST) value).get(i + 2));
    }
    List<String> open = members(type).values().stream().map(Member::declaration)
        .filter(d -> d.prefix().equals("input")).map(Declaration::baseName)
        .filter(id -> !all.containsKey(id)).toList();
    if (arguments.size() > open.size()) {
      throw unsupported("the function " + type.model().name() + " has too many arguments");
    }
    for (int i = 0; i < arguments.size(); i++) {
      all.put(open.get(i), arguments.get(i));
    }
    return nestedCall(type, List.of(), all);
  }

  /** The results of a call with some variables. */
  private record KnownCall(List<IExpr> variables, List<IExpr> results) {
  }

  /** The calls of functions by their arguments with a placeholder for each variable. */
  private final Map<List<Object>, KnownCall> knownCalls = new HashMap<>();

  /** The place of a variable in {@link #knownCalls}, with its number and its type. */
  private static final ISymbol PLACE = F.Dummy("place");

  /**
   * Call a function. The segments of a pipe call the same functions with other variables, which only
   * have to be exchanged in the results.
   */
  private List<IExpr> symbolicOrNumericCall(Type type, List<IExpr> arguments,
      Map<String, IExpr> named) {
    if (Stream.concat(arguments.stream(), named.values().stream()).allMatch(FlatModel::areNumbers)) {
      List<IExpr> values = translatedCall(type, arguments, named);
      return values == null ? call(type, arguments, named) : values;
    }
    Map<IExpr, IExpr> places = new LinkedHashMap<>();
    UnaryOperator<IExpr> withPlaces = expr -> replace(expr, x -> {
      Variable variable = variableOf(x);
      return variable == null ? F.NIL
          : places.computeIfAbsent(x,
              y -> F.binaryAST2(PLACE, F.ZZ(places.size()), F.stringx(variable.type)));
    });
    List<Object> key = new ArrayList<>(type.key());
    arguments.forEach(value -> key.add(withPlaces.apply(value)));
    named.forEach((id, value) -> key.addAll(List.of(id, withPlaces.apply(value))));
    List<IExpr> variables = List.copyOf(places.keySet());
    KnownCall known = knownCalls.get(key);
    if (known == null) {
      List<IExpr> results = newCall(type, arguments, named);
      if (results != null) {
        knownCalls.put(key, new KnownCall(variables, List.copyOf(results)));
      }
      return results;
    }
    if (known.variables.equals(variables)) {
      return known.results;
    }
    Map<IExpr, IExpr> others = new HashMap<>();
    for (int i = 0; i < variables.size(); i++) {
      others.put(known.variables.get(i), variables.get(i));
    }
    return known.results.stream().map(result -> ModelicaArrays.map(
        replace(result, x -> others.getOrDefault(x, F.NIL)),
        x -> ModelicaComplex.mapParts(x, engine::evaluate))).toList();
  }

  /** The functions which can't be translated. */
  private final Set<List<Object>> untranslated = new HashSet<>();

  /**
   * The results of a function for numbers, <code>null</code> if they have to be calculated in the
   * other way, which also gives the messages.
   */
  private List<IExpr> translatedCall(Type type, List<IExpr> arguments, Map<String, IExpr> named) {
    if (!type.model().isFunction() || untranslated.contains(type.key())) {
      return null;
    }
    try {
      List<IExpr> values = numericProcedure.translated(source(type)).call(arguments, named);
      return values != null && values.stream().allMatch(FlatModel::areNumbers) ? values : null;
    } catch (NumericProcedure.NotCompiledException other) {
      untranslated.add(type.key());
      return null;
    } catch (NumericProcedure.NoValueException | ArgumentTypeException message) {
      return null;
    }
  }

  private List<IExpr> newCall(Type type, List<IExpr> arguments, Map<String, IExpr> named) {
    List<Object> form = new ArrayList<>(type.key());
    arguments.forEach(value -> form.add(formOf(value)));
    named.forEach((id, value) -> form.addAll(List.of(id, formOf(value))));
    Procedure.NotSymbolicException reason = notSymbolic.get(form);
    if (reason == null) {
      try {
        return call(type, arguments, named);
      } catch (Procedure.NotSymbolicException noExpression) {
        notSymbolic.put(form, noExpression);
        reason = noExpression;
      }
    }
    return numericCall(type, arguments, named, reason);
  }

  /** Why a function has no expression for arguments of this form, see {@link #formOf}. */
  private final Map<List<Object>, Procedure.NotSymbolicException> notSymbolic = new HashMap<>();

  /** The value of an argument with the same symbol in the place of each expression. */
  private static IExpr formOf(IExpr value) {
    return value.isList() ? ((IAST) value).map(FlatModel::formOf, 1)
        : areNumbers(value) ? value : S.None;
  }

  /**
   * The outputs of a function as expressions <code>f(arguments)</code>, which get a value as soon as
   * the arguments are numbers.
   *
   * @param reason why the outputs can't be written in terms of the arguments
   */
  private List<IExpr> numericCall(Type type, List<IExpr> arguments, Map<String, IExpr> named,
      Procedure.NotSymbolicException reason) {
    List<Declaration> outputs = members(type).values().stream().map(Member::declaration)
        .filter(d -> d.prefix().equals("output")).toList();
    IASTAppendable values = F.ListAlloc();
    values.appendAll(arguments);
    List<String> names = List.copyOf(named.keySet());
    names.forEach(id -> values.append(named.get(id)));
    if (areNumbers(values)) {
      throw reason;
    }
    boolean areScalars = outputs.stream()
        .allMatch(d -> d.size() == null && SystemModel.isVariableType(d.type()));
    // the sizes of arrays don't depend on the numbers
    List<IExpr> forms = areScalars ? null
        : exampleOutputs(type, arguments, named, outputs.size(), reason);
    String name = type.model().name();
    ISymbol function = numericFunctions.computeIfAbsent(List.of(type.key(), arguments.size(), names),
        key -> F.localFunction(name.substring(name.lastIndexOf('.') + 1),
            new NumericFunction(type, arguments.size(), names)));
    List<IExpr> results = new ArrayList<>();
    int[] element = new int[1];
    for (int i = 0; i < outputs.size(); i++) {
      results.add(ModelicaArrays.map(areScalars ? F.C0 : forms.get(i), x -> {
        IASTAppendable call = F.ast(function, values.size() + 1);
        call.append(element[0]++);
        call.appendArgs(values);
        return call;
      }));
    }
    return results;
  }

  /** The outputs of a function for some numbers in place of the variables. */
  private List<IExpr> exampleOutputs(Type type, List<IExpr> arguments, Map<String, IExpr> named,
      int size, Procedure.NotSymbolicException reason) {
    double[] last = {0.5};
    Map<IExpr, IExpr> numbers = new HashMap<>();
    UnaryOperator<IExpr> example = expr -> {
      IExpr value = replace(expr, x -> {
        Parameter parameter = bySymbol.get(x);
        if (parameter != null) {
          IExpr known = parameter.value() == null ? F.NIL : exampleValue(parameter);
          return known.isPresent() ? known : F.C1;
        }
        if (x.equals(time)) {
          return F.C0;
        }
        // another numeric function may not allow the example numbers as its arguments
        return variableOf(x) == null && !(x.isAST() && numericFunctions.containsValue(x.head()))
            ? F.NIL
            : numbers.computeIfAbsent(x, y -> F.num(last[0] += 0.125));
      });
      return asNumbers(engine.evaluate(value), engine);
    };
    Map<String, IExpr> namedNumbers = new HashMap<>();
    named.forEach((id, value) -> namedNumbers.put(id, example.apply(value)));
    List<IExpr> numericArguments = arguments.stream().map(example).toList();
    List<IExpr> outputs = call(type, numericArguments, namedNumbers, true);
    if (outputs != null) {
      return outputs;
    }
    outputs = call(type, numericArguments, namedNumbers, false);
    if (outputs.size() != size
        || !outputs.stream().allMatch(value -> areNumbers(engine.evaluate(value)))) {
      throw reason;
    }
    return outputs;
  }

  /** The value of a parameter, or {@link F#NIL} if it isn't known before the simulation. */
  @AllowNIL
  IExpr exampleValue(Parameter parameter) {
    IExpr known = parameter.known;
    try {
      return knownValue(parameter);
    } catch (ArgumentTypeException unknown) {
      return F.NIL;
    } finally {
      // the equations don't depend on the value
      parameter.known = known;
    }
  }

  /** The value with machine numbers in the place of exact ones like the root of two. */
  private static IExpr asNumbers(IExpr value, EvalEngine engine) {
    if (value.isAST(FUNCTION)) {
      return ((IAST) value).map(x -> asNumbers(x, engine), 1);
    }
    return ModelicaArrays.map(value,
        x -> x.isRealResult() && !x.isReal() ? engine.evalN(x) : x);
  }

  private static boolean areNumbers(IExpr value) {
    return value.isList() || value.isAST(FUNCTION)
        ? ((IAST) value).forAll(FlatModel::areNumbers)
        : value.isReal() || value.isTrue() || value.isFalse() || value.isString();
  }

  /** The arguments of a function and the numbers in its outputs. */
  private record Outputs(IAST arguments, List<IExpr> values) {
  }

  /** The functions which calculate the slopes of the numeric functions. */
  private final Map<IExpr, ISymbol> slopes = new HashMap<>();

  private boolean isNumericCall(IExpr expr) {
    return expr.isAST()
        && (numericFunctions.containsValue(expr.head()) || slopes.containsValue(expr.head()));
  }

  /**
   * The derivative of an expression with respect to the time. The slopes of the functions which are
   * only evaluated for numbers are quotients of differences.
   */
  IExpr rate(IExpr expr) {
    if (numericFunctions.isEmpty()) {
      return engine.evaluate(F.D(expr, time));
    }
    Map<IExpr, IExpr> calls = new HashMap<>();
    Map<IExpr, IExpr> symbols = new HashMap<>();
    IExpr open = replace(expr, x -> {
      if (!isNumericCall(x) || x.isFree(time)) {
        return F.NIL;
      }
      return symbols.computeIfAbsent(x, call -> {
        IExpr value = F.unaryAST1(F.Dummy("call" + calls.size()), time);
        calls.put(value, call);
        return value;
      });
    });
    IExpr result = engine.evaluate(F.D(open, time));
    if (calls.isEmpty()) {
      return result;
    }
    return replace(result, x -> {
      if (x.isAST1() && x.head().isAST1() && x.head().head().isAST(S.Derivative, 2)) {
        IExpr call = calls.get(F.unaryAST1(x.head().first(), time));
        return call == null ? F.NIL : slope((IAST) call);
      }
      return calls.containsKey(x) ? calls.get(x) : F.NIL;
    });
  }

  /** The numbers in an argument, also the ones which a function as a value already has. */
  private static List<IExpr> numbersOf(IExpr argument) {
    List<IExpr> numbers = new ArrayList<>();
    mapNumbers(argument, number -> {
      numbers.add(number);
      return number;
    });
    return numbers;
  }

  /** Change the numbers in an argument in the order of {@link #numbersOf}. */
  private static IExpr mapNumbers(IExpr argument, UnaryOperator<IExpr> f) {
    return ModelicaArrays.map(argument,
        x -> x.isAST(FUNCTION) ? ((IAST) x).map(value -> mapNumbers(value, f), 2) : f.apply(x));
  }

  /** The chain rule for a call of a numeric function. */
  private IExpr slope(IAST call) {
    ISymbol function = slopes.computeIfAbsent(call.head(),
        f -> F.localFunction(f + "slope", new SlopeFunction(f)));
    IASTAppendable sum = F.PlusAlloc(4);
    int position = 0;
    for (int i = 1; i < call.size(); i++) {
      for (IExpr element : numbersOf(call.get(i))) {
        IExpr rate = element.isFree(time) ? F.C0 : rate(element);
        if (!rate.isZero()) {
          IASTAppendable slope = F.ast(function, call.size() + 1);
          slope.append(F.ZZ(position));
          slope.appendArgs(call);
          sum.append(F.Times(slope, rate));
        }
        position++;
      }
    }
    return engine.evaluate(sum);
  }

  /**
   * The slope of a numeric function. The first argument is the position of the number which changes
   * among all numbers in the other arguments, which are the ones of the function.
   */
  private static final class SlopeFunction extends AbstractCoreFunctionEvaluator
      implements MachineFunction {
    /** The cube root of the smallest difference to one gives the best step of a central difference. */
    private static final double STEP = Math.cbrt(Math.ulp(1.0));

    private final IExpr function;

    SlopeFunction(IExpr function) {
      this.function = function;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine evalEngine) {
      int position = ast.arg1().toIntDefault();
      IASTAppendable numbers = F.ast(function, ast.argSize());
      for (int i = 2; i < ast.size(); i++) {
        IExpr value = asNumbers(evalEngine.evaluate(ast.get(i)), evalEngine);
        if (!areNumbers(value)) {
          return F.NIL;
        }
        numbers.append(value);
      }
      double[] number = new double[1];
      changed(numbers, position, x -> {
        number[0] = x.evalf();
        return x;
      });
      double slope = slope(number[0], x -> value(numbers, position, x, evalEngine));
      return Double.isFinite(slope) ? F.num(slope) : F.NIL;
    }

    /** The first argument is the number which changes, the other ones are for the function. */
    @Override
    public double machineValue(double[] arguments) {
      return Double.NaN;
    }

    @Override
    public Call machineCall(IAST ast) {
      if (!(function instanceof IBuiltInSymbol symbol
          && symbol.getEvaluator() instanceof NumericFunction numeric)) {
        return null;
      }
      ISymbol place = F.Dummy("x");
      IExpr[] number = new IExpr[1];
      Call call = numeric.machineCall((IAST) changed(ast.rest().setAtCopy(0, function),
          ast.arg1().toIntDefault(), x -> {
            number[0] = x;
            return place;
          }));
      int index = call == null ? -1 : call.numbers().indexOf(place);
      if (index < 0) {
        return null;
      }
      List<IExpr> numbers = new ArrayList<>(call.numbers());
      numbers.set(index, number[0]);
      return new Call(numbers, values -> {
        double[] changed = values.clone();
        return slope(values[index], x -> {
          changed[index] = x;
          return call.function().machineValue(changed);
        });
      });
    }

    /** The slope of a function which returns <code>NaN</code> where it has no value. */
    private static double slope(double x, DoubleUnaryOperator f) {
      double size = Math.abs(x);
      double step = size == 0.0 ? STEP : STEP * size;
      Difference difference = difference(f, x, step);
      while (step < STEP && difference.isRounded()) {
        // the number is so small that the function can't show such a small change
        step = Math.min(STEP, step * (difference.change() == 0.0 ? 100.0 : 10.0));
        difference = difference(f, x, step);
      }
      return difference.change() / difference.width();
    }

    /**
     * The change of a function between two numbers.
     *
     * @param width the difference of the numbers
     * @param value the largest value of the function
     */
    private record Difference(double change, double width, double value) {
      /** Whether the rounding of the values may be seen in the slope. */
      boolean isRounded() {
        return Math.abs(change) < 1.0e-10 * value;
      }
    }

    private static Difference difference(DoubleUnaryOperator f, double x, double step) {
      double upper = x + step;
      double above = f.applyAsDouble(upper);
      double lower = x - step;
      double below = f.applyAsDouble(lower);
      if (Double.isNaN(above) || Double.isNaN(below)) {
        // the function ends at this point
        double middle = f.applyAsDouble(x);
        if (Double.isNaN(above)) {
          above = middle;
          upper = x;
        } else {
          below = middle;
          lower = x;
        }
      }
      return new Difference(above - below, upper - lower,
          Math.max(Math.abs(above), Math.abs(below)));
    }

    /** The value for another number, <code>NaN</code> if there is none. */
    private static double value(IAST call, int position, double x, EvalEngine engine) {
      try {
        IExpr value = engine.evaluate(changed(call, position, number -> F.num(x)));
        return value.isReal() ? value.evalf() : Double.NaN;
      } catch (ArgumentTypeException outside) {
        return Double.NaN;
      }
    }

    /** Change the number at a position. */
    private static IExpr changed(IAST call, int position, UnaryOperator<IExpr> f) {
      int[] index = {position};
      IASTAppendable result = F.ast(call.head(), call.size());
      for (IExpr argument : call) {
        result.append(mapNumbers(argument, x -> index[0]-- == 0 ? f.apply(x) : x));
      }
      return result;
    }
  }

  /** The functions as they are read for the translation. */
  private final Map<List<Object>, NumericProcedure.Source> sources = new ConcurrentHashMap<>();

  private final NumericProcedure numericProcedure =
      new NumericProcedure(new NumericProcedure.Loader() {
        @Override
        public NumericProcedure.Source source(String name, ModelicaParser.Names scope) {
          Type type = ((ModelNames) scope).type(name);
          return type == null || !type.model().isFunction() && !isRecord(type.model())
              || isComplex(type.model()) || ExternalFunctions.isExternal(type.model().name()) ? null
                  : FlatModel.this.source(type);
        }

        @Override
        public boolean isComplexNumber(String name, ModelicaParser.Names scope) {
          SystemModel type = registry.find(name, ((ModelNames) scope).model);
          return type != null && isComplex(type);
        }

        @Override
        public Map.Entry<NumericProcedure.Source, List<String>> function(IExpr value) {
          if (!value.isAST(FUNCTION)) {
            return null;
          }
          int index = value.first().toIntDefault();
          return Map.entry(FlatModel.this.source(functionTypes.get(index)),
              List.copyOf(functionValues.keySet()).get(index).names());
        }
      }, EvalEngine.get());

  private NumericProcedure.Source source(Type type) {
    NumericProcedure.Source source = sources.get(type.key());
    if (source == null) {
      List<NumericProcedure.Element> elements = new ArrayList<>();
      members(type).forEach((id, member) -> elements.add(new NumericProcedure.Element(
          member.declaration(), member.scope(), member.valueScope(),
          type.model().isRecord() ? null : resolved(type.values().get(id)))));
      Body body = type.model().isRecord() ? null : body(type, 0);
      source = new NumericProcedure.Source(type.key(), elements,
          type.model().isRecord() ? null : body == null ? List.of() : body.statements(),
          body == null ? new ModelNames(type.model(), type) : body.scope());
      sources.put(type.key(), source);
    }
    return source;
  }

  /**
   * The numbers in the outputs of a function of the model, which are computed for numbers. The first
   * argument is the position of the number.
   */
  private final class NumericFunction extends AbstractCoreFunctionEvaluator
      implements MachineFunction {
    private final Type type;
    /** The number of the arguments without a name. */
    private final int count;
    private final List<String> names;
    private final AtomicReference<Outputs> last = new AtomicReference<>();
    private final AtomicReference<NumericProcedure.Translated> translated =
        new AtomicReference<>();
    /** How often the values couldn't be calculated with machine numbers. */
    private final AtomicInteger failures = new AtomicInteger();
    private static final int MAX_FAILURES = 20;

    NumericFunction(Type type, int count, List<String> names) {
      this.type = type;
      this.count = count;
      this.names = names;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine evalEngine) {
      int element = ast.arg1().toIntDefault();
      IASTAppendable numbers = F.ListAlloc(ast.argSize());
      for (int i = 2; i < ast.size(); i++) {
        IExpr value = asNumbers(evalEngine.evaluate(ast.get(i)), evalEngine);
        if (!areNumbers(value)) {
          return F.NIL;
        }
        numbers.append(value);
      }
      Outputs outputs = last.get();
      if (outputs == null || !outputs.arguments().equals(numbers)) {
        List<IExpr> arguments = new ArrayList<>();
        Map<String, IExpr> named = new HashMap<>();
        for (int i = 1; i < numbers.size(); i++) {
          if (i <= count) {
            arguments.add(numbers.get(i));
          } else {
            named.put(names.get(i - count - 1), numbers.get(i));
          }
        }
        List<IExpr> values;
        try {
          values = numericValues(arguments, named);
        } catch (NumericProcedure.NoValueException noValue) {
          return F.NIL;
        }
        if (values == null) {
          values = call(type, arguments, named).stream().map(evalEngine::evaluate).toList();
        }
        outputs = new Outputs(numbers,
            values.stream().flatMap(value -> ModelicaArrays.flat(value).stream()).toList());
        last.set(outputs);
      }
      if (element < 0 || element >= outputs.values().size()) {
        return F.NIL;
      }
      IExpr value = outputs.values().get(element);
      return value.isIndeterminate() ? F.NIL : value;
    }

    /** The arguments of a call with some of its numbers left open. */
    private record Form(NumericProcedure.NumberFunction function, List<IExpr> numbers) {
    }

    /** The forms of the calls in the equations; equal ones share their last values. */
    private final Map<IAST, Form> forms = new ConcurrentHashMap<>();

    private final LastValues points = new LastValues();

    @Override
    public double machineValue(double[] arguments) {
      return Double.NaN;
    }

    @Override
    public Call machineCall(IAST ast) {
      int element = ast.arg1().toIntDefault();
      if (element < 0) {
        return null;
      }
      Form form = forms.computeIfAbsent(ast.rest(), this::form);
      return form.function == null ? null
          : new Call(form.numbers, x -> number(form.function, x, element));
    }

    /** @param arguments the arguments of the function with any head */
    private Form form(IAST arguments) {
      List<IExpr> numbers = new ArrayList<>();
      List<IExpr> all = arguments.stream().toList();
      Map<String, IExpr> named = new HashMap<>();
      for (int i = 0; i < names.size(); i++) {
        named.put(names.get(i), all.get(count + i));
      }
      return new Form(translated().ofNumbers(all.subList(0, count), named, numbers), numbers);
    }

    private double number(NumericProcedure.NumberFunction function, double[] numbers,
        int element) {
      double[] known = points.get(function, numbers);
      if (known != null) {
        return element < known.length ? known[element] : Double.NaN;
      }
      if (failures.get() > MAX_FAILURES) {
        return Double.NaN;
      }
      double[] values;
      try {
        values = function.values(numbers);
      } catch (NumericProcedure.NotCompiledException other) {
        failures.incrementAndGet();
        return Double.NaN;
      } catch (NumericProcedure.NoValueException | ArgumentTypeException outside) {
        // the evaluation of the call gives the message
        return Double.NaN;
      }
      points.put(function, numbers, values);
      return element < values.length ? values[element] : Double.NaN;
    }

    private NumericProcedure.Translated translated() {
      NumericProcedure.Translated procedure = translated.get();
      if (procedure == null) {
        procedure = numericProcedure.translated(source(type));
        translated.set(procedure);
      }
      return procedure;
    }

    /** The values of the function, <code>null</code> if it can't be translated. */
    private List<IExpr> numericValues(List<IExpr> arguments, Map<String, IExpr> named) {
      if (failures.get() > MAX_FAILURES) {
        return null;
      }
      try {
        return translated().call(arguments, named);
      } catch (NumericProcedure.NotCompiledException other) {
        failures.incrementAndGet();
        return null;
      }
    }
  }

  /** The value of <code>Complex(re, im)</code>, where the last argument may be left out. */
  private static IExpr complexNumber(SystemModel type, List<IExpr> arguments,
      Map<String, IExpr> named) {
    List<IExpr> parts = new ArrayList<>();
    for (String part : PARTS) {
      int i = parts.size();
      parts.add(i < arguments.size() ? arguments.get(i) : named.getOrDefault(part, F.C0));
    }
    if (arguments.size() > 2 || arguments.size() + named.size() == 0
        || arguments.isEmpty() && !named.containsKey("re")
        || !PARTS.containsAll(named.keySet())) {
      throw unsupported("not the parts of a " + type.name());
    }
    return ModelicaArrays.map(parts.get(0), parts.get(1), (re, im) -> {
      if (ModelicaComplex.isComplex(re) || ModelicaComplex.isComplex(im)) {
        throw unsupported("a part of a complex number has to be a real one: " + re + ", " + im);
      }
      return ModelicaComplex.of(re, im);
    });
  }

  private List<IExpr> call(Type type, List<IExpr> arguments, Map<String, IExpr> named) {
    return call(type, arguments, named, false);
  }

  /**
   * @param isForm whether only the form of the outputs is needed: arrays and records with any
   *        elements. It is <code>null</code> if it depends on the algorithm
   */
  private List<IExpr> call(Type type, List<IExpr> arguments, Map<String, IExpr> named,
      boolean isForm) {
    SystemModel function = type.model();
    Map<String, Member> members = members(type);
    List<Member> inputs = members.values().stream()
        .filter(m -> function.isRecord() || m.declaration().prefix().equals("input")).toList();
    if (arguments.size() > inputs.size()) {
      throw unsupported("the function " + function.name() + " has only " + inputs.size()
          + " arguments");
    }
    Map<String, IExpr> values = new HashMap<>(named);
    boolean areAllNumbers = Stream.concat(arguments.stream(), named.values().stream())
        .allMatch(FlatModel::areNumbers);
    for (int i = 0; i < arguments.size(); i++) {
      if (values.put(inputs.get(i).declaration().baseName(), arguments.get(i)) != null) {
        throw unsupported("an argument of " + function.name() + " is given twice: "
            + inputs.get(i).declaration().baseName());
      }
    }
    for (Member input : inputs) {
      String id = input.declaration().baseName();
      IExpr value = values.get(id);
      if (isVectorized(input, value)) {
        return isForm ? null : elementwise(type, inputs, values, value.argSize());
      }
    }
    Procedure procedure = new Procedure("the function " + function.name(),
        new ModelNames(function, type), time, this::comparedAsTruthValues, this::callValue,
        engine);
    List<String> open = new ArrayList<>(members.keySet());
    for (Member input : inputs) {
      Declaration declaration = input.declaration();
      String id = declaration.baseName();
      open.remove(id);
      IExpr value = values.remove(id);
      if (value == null) {
        // function f = g(x = 1)
        value = resolved(type.values().get(id));
      }
      if (value == null) {
        if (declaration.value() == null) {
          throw unsupported("the argument " + id + " of " + function.name() + " has no value");
        }
        procedure.setOuter(input.valueScope());
        value = procedure.evaluate(stripped(declaration.value()));
      }
      procedure.setOuter(input.scope());
      int[] dimensions = null;
      if (declaration.size() != null) {
        int[] actual = ModelicaArrays.dimensions(value);
        // the size may contain the one of another dimension of the same array
        procedure.declare(id, declaration.type(), actual, value);
        dimensions = ModelicaParser.parseSize(declaration.size(), time, procedure.names());
        for (int i = 0; i < dimensions.length; i++) {
          if (dimensions[i] < 0 && actual != null && i < actual.length) {
            dimensions[i] = actual[i];
          }
        }
        if (!isArray(value, dimensions, declaration)) {
          throw unsupported("not an array with the size of the argument " + id + " of "
              + function.name() + ": " + value);
        }
      }
      if (isComplex(declaration, input.scope())) {
        value = ModelicaArrays.map(value, ModelicaComplex::complex);
      }
      addMembers(procedure, id, declaration, input.scope(), 0);
      procedure.declare(id, declaration.type(), dimensions, value);
    }
    if (!values.isEmpty()) {
      throw unsupported("the function " + function.name() + " has no argument "
          + values.keySet().iterator().next());
    }
    if (function.isRecord()) {
      IASTAppendable record = F.ListAlloc();
      members.keySet().forEach(id -> record.append(procedure.result(id)));
      return List.of(recordValue(function, record));
    }
    List<Member> locals = open.stream().map(members::get).toList();
    List<String> outputs = locals.stream().map(Member::declaration)
        .filter(d -> d.prefix().equals("output")).map(Declaration::baseName).toList();
    for (Member local : locals) {
      String id = local.declaration().baseName();
      declareLocal(local, procedure);
      if (isForm && outputs.contains(id) && procedure.hasOpenSize(id)) {
        return null;
      }
    }
    if (isForm) {
      return outputs.stream().map(procedure::value).toList();
    }
    Body body = body(type, 0);
    if (body == null) {
      throw unsupported("the function " + function.name() + " has no algorithm");
    }
    procedure.setOuter(body.scope());
    if (areAllNumbers) {
      procedure.setNumeric();
    }
    procedure.execute(body.statements());
    List<IExpr> results = outputs.stream().map(procedure::result).toList();
    if (results.isEmpty()) {
      throw unsupported("the function " + function.name() + " has no output");
    }
    return results;
  }

  private boolean isComplex(Declaration variable, ModelNames scope) {
    if (SystemModel.isVariableType(variable.type())) {
      return false;
    }
    SystemModel type = registry.find(variable.type(), scope.model);
    return type != null && isComplex(type);
  }

  private static boolean isArray(IExpr value, int[] dimensions, Declaration variable) {
    return SystemModel.isVariableType(variable.type())
        ? ModelicaArrays.hasDimensions(value, dimensions, 0)
        : ModelicaArrays.isArray(value, dimensions, 0);
  }

  static String stripped(String value) {
    return value.startsWith(Declaration.EACH) ? value.substring(Declaration.EACH.length()) : value;
  }

  /** Declare an output or a protected variable of a function. */
  private void declareLocal(Member local, Procedure procedure) {
    Declaration variable = local.declaration();
    String id = variable.baseName();
    addMembers(procedure, id, variable, local.scope(), 0);
    procedure.setOuter(local.valueScope());
    IExpr value = variable.value() == null ? null : procedure.evaluate(variable.value());
    Map<String, IExpr> elements = new HashMap<>();
    if (value == null && !SystemModel.isVariableType(variable.type())) {
      // the record R r(a = 1)
      variable.modifiers().forEach((key, text) -> {
        if (!isAttribute(key)) {
          elements.put(key, procedure.evaluate(stripped(text)));
        }
      });
    }
    procedure.setOuter(local.scope());
    int[] dimensions = null;
    if (variable.size() != null) {
      dimensions = ModelicaParser.parseSize(variable.size(), time, procedure.names());
      int[] actual = value == null ? null : ModelicaArrays.dimensions(value);
      for (int i = 0; i < dimensions.length; i++) {
        if (dimensions[i] < 0) {
          if (actual == null) {
            // the first value gives the size
            procedure.declare(id, variable.type(), dimensions, procedure.openValue(id, null));
            return;
          }
          if (i >= actual.length) {
            throw unsupported("the size of the array " + id + " isn't known");
          }
          dimensions[i] = actual[i];
        }
      }
      if (value == null) {
        value = ModelicaArrays.map(ModelicaArrays.fill(F.C0, dimensions),
            x -> openValue(local, procedure, 0));
      } else if (!isArray(value, dimensions, variable)) {
        throw unsupported("not the values of " + id + ": " + value);
      }
    }
    if (value != null && isComplex(variable, local.scope())) {
      value = ModelicaArrays.map(value, ModelicaComplex::complex);
    }
    procedure.declare(id, variable.type(), dimensions,
        value == null ? openValue(local, procedure, 0) : value);
    int[] size = dimensions;
    elements.forEach((key, element) -> procedure.assign(id + "." + key,
        size != null && variable.modifiers().get(key).startsWith(Declaration.EACH)
            ? ModelicaArrays.fill(element, size)
            : element));
  }

  /** The value of a single variable before the first statement, a list for a record. */
  private IExpr openValue(Member local, Procedure procedure, int depth) {
    Declaration variable = local.declaration();
    if (SystemModel.isVariableType(variable.type())) {
      // a function may give a record of which some elements are never used
      return procedure.openValue(variable.baseName(),
          depth == 0 ? null : defaultValue(variable.type()));
    }
    Type record = local.scope().type(variable.type());
    if (record == null || !isRecord(record.model()) || depth > MAX_DEPTH) {
      throw unsupported("a variable of a function can't be a " + variable.type() + ": "
          + variable.baseName());
    }
    IASTAppendable value = F.ListAlloc();
    for (Member member : members(record).values()) {
      Declaration declaration = member.declaration();
      if (declaration.value() != null) {
        value.append(knownValue(ModelicaParser.parseExpression(stripped(declaration.value()), time,
            member.valueScope())));
      } else if (declaration.size() == null) {
        value.append(openValue(member, procedure, depth + 1));
      } else {
        value.append(ModelicaArrays.map(
            ModelicaArrays.fill(F.C0,
                ModelicaParser.parseSize(declaration.size(), time, member.scope())),
            x -> openValue(member, procedure, depth + 1)));
      }
    }
    return recordValue(record.model(), value);
  }

  /** Tell a procedure the names of the elements of a record. */
  private void addMembers(Procedure procedure, String path, Declaration variable,
      ModelNames scope, int depth) {
    Type record =
        SystemModel.isVariableType(variable.type()) ? null : scope.type(variable.type());
    if (record != null && isRecord(record.model()) && depth <= MAX_DEPTH) {
      Map<String, Member> members = members(record);
      String array = path + (variable.size() == null ? "" : "[]");
      procedure.setMembers(array, List.copyOf(members.keySet()));
      members.forEach((id, member) -> addMembers(procedure, array + "." + id,
          member.declaration(), member.scope(), depth + 1));
    }
  }

  /** Whether the argument is an array although the function needs a single value or record. */
  private boolean isVectorized(Member input, IExpr value) {
    Declaration declaration = input.declaration();
    if (value == null || !value.isList() || declaration.size() != null) {
      return false;
    }
    if (SystemModel.isVariableType(declaration.type())
        || isComplex(declaration, input.scope())) {
      return true;
    }
    Type record = input.scope().type(declaration.type());
    return record != null && isRecord(record.model()) && !isValueOf(record, value, 0)
        && ((IAST) value).forAll(element -> isValueOf(record, element, 0));
  }

  /** Whether a value has the form of a record, and not the one of an array of records. */
  private boolean isValueOf(Type record, IExpr value, int depth) {
    if (isComplex(record.model())) {
      return !value.isList();
    }
    Map<String, Member> members = members(record);
    if (!value.isList() || value.argSize() != members.size() || depth > MAX_DEPTH) {
      return false;
    }
    int i = 1;
    for (Member member : members.values()) {
      Declaration declaration = member.declaration();
      IExpr element = ((IAST) value).get(i++);
      if (declaration.size() != null) {
        if (!element.isList()) {
          return false;
        }
        continue;
      }
      Type type = SystemModel.isVariableType(declaration.type()) ? null
          : member.scope().type(declaration.type());
      if (type != null && isRecord(type.model()) ? !isValueOf(type, element, depth + 1)
          : element.isList()) {
        return false;
      }
    }
    return true;
  }

  /** Apply a function of single values to each element of its arguments. */
  private List<IExpr> elementwise(Type type, List<Member> inputs,
      Map<String, IExpr> arguments, int size) {
    SystemModel function = type.model();
    IASTAppendable result = F.ListAlloc(size);
    for (int i = 1; i <= size; i++) {
      Map<String, IExpr> values = new HashMap<>(arguments);
      for (Member input : inputs) {
        String id = input.declaration().baseName();
        IExpr value = arguments.get(id);
        if (isVectorized(input, value)) {
          if (value.argSize() != size) {
            throw unsupported("the arguments of " + function.name() + " have different sizes");
          }
          values.put(id, ((IAST) value).get(i));
        }
      }
      List<IExpr> results = symbolicOrNumericCall(type, List.of(), values);
      if (results.size() > 1) {
        throw unsupported("the function " + function.name() + " needs single values");
      }
      result.append(results.get(0));
    }
    return List.of(result);
  }

  // ---------------------------------------------------------------------------- expressions

  /** The names in a class which is no part of the model: constants and functions. */
  private class ModelNames implements ModelicaParser.Names {
    final SystemModel model;
    /** How the class was reached. */
    final Type self;

    ModelNames(SystemModel model, Type self) {
      this.model = model;
      this.self = self;
    }

    @Override
    public IExpr apply(String reference, int order) {
      IExpr constant = order > 0 ? null : constant(reference, this);
      if (constant == null && isInComponent()) {
        return innermost().apply(reference, order);
      }
      if (constant == null) {
        throw unsupported(model.name() + " needs the value of " + reference
            + ", which isn't a constant");
      }
      return constant;
    }

    @Override
    public IExpr local(String id) {
      ConstantPlace place = ENUMERATIONS.containsKey(id) ? null : placeOf(id, this);
      IExpr constant = place == null || isBeingRead(place) ? null : constant(id, this);
      return constant != null && constant.isList() ? constant : null;
    }

    @Override
    public int[] dimensions(String id) {
      return isInComponent() ? innermost().dimensions(id) : null;
    }

    @Override
    public List<String> members(String path) {
      Type record = recordOf(path, this);
      return record == null ? null : List.copyOf(FlatModel.this.members(record).keySet());
    }

    @Override
    public IExpr known(IExpr expr) {
      return knownValue(expr);
    }

    @Override
    public IExpr decided(IExpr condition) {
      return FlatModel.this.decided(condition);
    }

    @Override
    public Boolean decide(IExpr condition) {
      if (!isClosed(condition)) {
        return null;
      }
      return isTrue(condition);
    }

    @Override
    public void branch(int change) {
      branches += change;
    }

    @Override
    public boolean isInBranch() {
      return branches > 0;
    }

    @Override
    public List<IExpr> call(String function, List<IExpr> arguments, Map<String, IExpr> named) {
      return FlatModel.this.call(function, arguments, named, this);
    }

    @Override
    public IExpr functionValue(String function, Map<String, IExpr> arguments) {
      Type type = type(function);
      if (type == null || !type.model().isFunction()) {
        throw unsupported("not a loaded function: " + function);
      }
      return FlatModel.this.functionValue(type, arguments);
    }

    /** The class which a name means, or <code>null</code>. */
    Type type(String reference) {
      if (reference.startsWith(SystemModel.INHERITED)) {
        SystemModel base = registry.find(reference, model);
        SystemModel owner = registry.get(SystemModel.enclosing(model.name()));
        return base == null ? null
            : new Type(base, Map.of(), self.around != null ? self.around
                : new Type(owner, Map.of(), null, innermost()), innermost());
      }
      int dot = reference.lastIndexOf('.');
      SystemModelRegistry.Found place = registry.found(reference, model);
      SystemModel found = place == null ? null : place.model();
      Type type;
      if (dot < 0) {
        type = replaced(reference);
        if (type != null || found == null) {
          return type;
        }
        Type around = around(SystemModel.enclosing(found.name()));
        type = around == null ? null : member(around, reference);
      } else {
        Type outer = type(reference.substring(0, dot));
        type = outer == null || !isChanged(outer) ? null
            : member(outer, reference.substring(dot + 1));
        if (type == null && replaced(reference.substring(0, reference.indexOf('.'))) != null) {
          return null;
        }
      }
      if (type == null && place != null && !place.path().equals(reference)
          && !place.path().equals(found.name())) {
        // an inherited class; the package which inherits it may change its constants
        return type(place.path());
      }
      return type != null || found == null ? type
          : new Type(found, Map.of(), null, innermost());
    }

    /** Whether the class is declared in the model of a component, whose elements it may use. */
    private boolean isInComponent() {
      Scope component = innermost();
      return component != null && component != this
          && component.instance.classes.contains(SystemModel.enclosing(model.name()));
    }

    /** The innermost component around the class. */
    Scope innermost() {
      return self.outer;
    }

    /**
     * The package through which this class was reached, if it is or extends a class.
     *
     * @return <code>null</code> if there is none
     */
    Type around(String fullName) {
      // a function may contain other ones; the names in a base mean the ones of the package around it
      boolean isOwn = self.around != null && !(this instanceof Scope)
          && registry.withBases(self.around.model()).stream()
              .noneMatch(base -> base.name().equals(self.model().name()));
      for (Type type = isOwn ? self : self.around; type != null; type = type.around) {
        if (registry.withBases(type.model()).stream()
            .anyMatch(base -> base.name().equals(fullName))) {
          return type;
        }
      }
      return null;
    }

    /**
     * The class which a component gives in the place of the one with this name, which is declared
     * in this class or in one around it; otherwise <code>null</code>.
     */
    private Type replaced(String id) {
      if (!hasReplacedClasses) {
        return null;
      }
      Scope component = innermost();
      for (String name = model.name(); !name.isEmpty(); name = SystemModel.enclosing(name)) {
        Scope next = component;
        while (next != null && !next.instance.classes.contains(name)) {
          next = next.self.outer;
        }
        component = next != null ? next : component;
        SystemModel type = name.equals(model.name()) ? model : registry.get(name);
        if (type != null && registry.member(type, id) != null) {
          return next == null ? null : next.instance.types.get(id);
        }
      }
      return null;
    }

    @Override
    public IExpr initial() {
      return initial;
    }

    @Override
    public String functionName(String function) {
      Type type = function.startsWith("Modelica.") ? null : type(function);
      return type == null ? function : type.model().name();
    }

    @Override
    public boolean isFunction(String function) {
      Type type = type(function);
      return type != null && type.model().isFunction();
    }

    @Override
    public IExpr sample(IExpr start, IExpr interval, IExpr t) {
      return isClock(interval) ? ClockOperators.sampled(start, interval)
          : F.binaryAST2(SAMPLE, start, interval);
    }
  }

  /** The names in the model or one of its components. */
  private class Scope extends ModelNames {
    /** The name of the component with a dot at the end, or the empty string. */
    private final String prefix;
    /** The values of the variables of the loops. */
    private final Map<String, IExpr> locals;
    private final Instance instance;

    Scope(String prefix, SystemModel model, Map<String, IExpr> locals, Instance instance,
        Type self) {
      super(model, self);
      this.prefix = prefix;
      this.locals = locals;
      this.instance = instance;
    }

    @Override
    Scope innermost() {
      return this;
    }

    /** A class, which may be declared in a component: <code>world.gravityAcceleration</code>. */
    @Override
    Type type(String reference) {
      int dot = reference.lastIndexOf('.');
      if (dot > 0) {
        for (Scope component : scopes
            .getOrDefault(canonical(prefix + reference.substring(0, dot)), List.of())) {
          String id = reference.substring(dot + 1);
          if (registry.member(component.model, id) != null) {
            return component.type(id);
          }
        }
      }
      return super.type(reference);
    }

    @Override
    public int cardinality(String connector) {
      if (!isConnected) {
        throw unsupported("the number of connections of " + connector + " isn't known");
      }
      return cardinalities.getOrDefault(canonical(prefix + connector), 0);
    }

    @Override
    public boolean isRoot(String record, boolean isRooted) {
      if (!isConnected) {
        throw unsupported("the connections of " + record + " aren't known");
      }
      String fullName = canonical(prefix + record);
      return isRooted ? graph.isRooted(fullName) : graph.isRoot(fullName);
    }

    @Override
    public IExpr stream(String variable, boolean isActual) {
      if (!isConnected) {
        throw unsupported("the connections of " + variable + " aren't known");
      }
      String fullName = canonical(prefix + variable);
      if (!variables.containsKey(fullName) || !variables.get(fullName).isStream) {
        throw unsupported("not a stream variable: " + fullName);
      }
      IExpr value = mixed(fullName, false);
      references.add(fullName);
      return isActual ? F.If(F.Greater(FlatModel.this.valueOf(variables.get(flowOf(fullName))), F.C0),
          value, FlatModel.this.valueOf(variables.get(fullName))) : value;
    }

    @Override
    public String instanceName() {
      // without the package of the model
      String root = name.substring(name.lastIndexOf('.') + 1);
      return prefix.isEmpty() ? root : root + "." + prefix.substring(0, prefix.length() - 1);
    }

    @Override
    public IExpr local(String id) {
      IExpr value = locals.get(id);
      if (value != null) {
        return value;
      }
      String fullName = canonical(prefix + id);
      return variables.containsKey(fullName) || parameters.containsKey(fullName)
          || components.contains(fullName) ? null : super.local(id);
    }

    @Override
    public int[] dimensions(String id) {
      return locals.containsKey(id) ? null : dimensionsOf(prefix + id);
    }

    /** The value of an element, which is a list for an array. */
    IExpr valueOf(String id) {
      return ModelicaParser.parseExpression(id, time, this);
    }

    @Override
    public IExpr apply(String reference, int order) {
      String fullName = canonical(prefix + reference);
      Variable variable = variables.get(fullName);
      if (variable == null) {
        Parameter parameter = parameters.get(fullName);
        if (parameter != null && order <= 0) {
          return parameter.known != null ? parameter.known : parameter.symbol;
        }
        List<String> names = records.get(fullName);
        if (names != null && parameter == null) {
          IASTAppendable record = F.ListAlloc(names.size());
          for (String name : names) {
            // an element may be an array
            String id = reference + "." + name;
            record.append(ModelicaArrays.map(elementNames(id, dimensions(id)),
                element -> apply(element.toString(), order)));
          }
          if (complexNumbers.contains(fullName)) {
            return ModelicaComplex.of(record.arg1(), record.arg2());
          }
          return record;
        }
        IExpr constant = parameter == null && order <= 0 ? constant(reference, this) : null;
        if (constant == null) {
          throw unsupported("the model " + name + " has no variable " + fullName);
        }
        return constant;
      }
      references.add(fullName);
      if (order > 0) {
        return F.unaryAST1(F.unaryAST1(F.Derivative(F.C1), variable.symbol), time);
      }
      IExpr value = FlatModel.this.valueOf(variable);
      if (variable.isBoolean()) {
        value = F.Greater(value, F.C1D2);
      }
      return order == PRE ? F.unaryAST1(FlatModel.PRE, value) : value;
    }
  }

  /**
   * Replace the parts of an expression. An exception of the function isn't caught, unlike in
   * {@link F#subst(IExpr, java.util.function.Function)}.
   */
  static IExpr replace(IExpr expr, UnaryOperator<IExpr> function) {
    return expr.accept(new VisitorReplaceAll(function)).orElse(expr);
  }

  /** The value of a condition, <code>null</code> if it isn't known. */
  private Boolean isTrue(IExpr condition) {
    IExpr value = engine.evaluate(condition);
    return value.isTrue() ? Boolean.TRUE : value.isFalse() ? Boolean.FALSE : null;
  }

  /** Read a value which doesn't belong to the branches around the current expression. */
  private IExpr outsideOfBranches(Supplier<IExpr> reader) {
    int outer = branches;
    branches = 0;
    try {
      return reader.get();
    } finally {
      branches = outer;
    }
  }

  /** Whether an expression contains no variable or parameter. */
  private static boolean isClosed(IExpr expr) {
    return expr.isFree(x -> x.isSymbol() && !x.isBuiltInSymbol(), true);
  }

  /** The value of an expression with the values of the parameters in it. */
  IExpr knownValue(IExpr expr) {
    if (expr.isInteger() || expr.isTrue() || expr.isFalse()) {
      return expr;
    }
    IExpr value = engine.evaluate(replace(expr, x -> {
      if (x.isAST(S.If, 4)) {
        // the other branch may need the value which is searched
        IExpr condition = replace(x.first(), y -> bySymbol.containsKey(y) ? knownValue(y) : F.NIL);
        IExpr choice = engine.evaluate(condition);
        if (choice.isTrue() || choice.isFalse()) {
          return knownValue(((IAST) x).get(choice.isTrue() ? 2 : 3));
        }
      }
      Parameter parameter = bySymbol.get(x);
      return parameter == null ? F.NIL : knownValue(parameter);
    }));
    if (!isClosed(value)) {
      throw unsupported("not a value which is known before the simulation: " + expr);
    }
    return value;
  }

  private IExpr knownValue(Parameter parameter) {
    if (parameter.known == null) {
      IExpr value = parameter.value();
      for (Map.Entry<IExpr, IExpr> entry : given.entrySet()) {
        if (Simulation.nameOf(entry.getKey(), Set.of(parameter.name), engine) != null) {
          value = entry.getValue();
        }
      }
      if (value == null) {
        throw unsupported("the parameter " + parameter.name + " has no value");
      }
      if (parameter.isRead) {
        throw unsupported("the parameter " + parameter.name + " depends on itself");
      }
      parameter.isRead = true;
      try {
        parameter.known = knownValue(value);
      } finally {
        parameter.isRead = false;
      }
    }
    return parameter.known;
  }

  /**
   * The value of a constant which one of the packages around a model declares.
   *
   * @param reference the name, which may have numbers as subscripts at the end
   * @return <code>null</code> if there is no such constant
   */
  private IExpr constant(String reference, ModelNames scope) {
    if (reference.endsWith("]")) {
      int bracket = reference.lastIndexOf('[');
      IExpr array = constant(reference.substring(0, bracket), scope);
      List<IExpr> subscripts = new ArrayList<>();
      for (String subscript : reference.substring(bracket + 1, reference.length() - 1)
          .split(",")) {
        subscripts.add(F.ZZ(Integer.parseInt(subscript)));
      }
      return array == null ? null : ModelicaArrays.part(array, subscripts);
    }
    String id = reference.substring(reference.lastIndexOf('.') + 1);
    ConstantPlace place = placeOf(reference, scope);
    if (place == null) {
      IExpr literal = enumeration(reference, scope);
      Type function = literal == null ? scope.type(reference) : null;
      return function != null && function.model().isFunction() ? functionValue(function, Map.of())
          : literal != null ? literal : partOfConstant(reference, scope);
    }
    Type type = place.type();
    IExpr exact = ModelicaParser.constant(place.constant().name());
    if (exact != null) {
      return exact;
    }
    Map<String, IExpr> known = knownConstants(type);
    String fullName = type.model().name() + "." + id;
    if (known.containsKey(fullName)) {
      IExpr value = known.get(fullName);
      if (value == null) {
        throw unsupported("the constant " + fullName + " depends on itself");
      }
      return value;
    }
    known.put(fullName, null);
    try {
      IExpr value = outsideOfBranches(() -> constantOf(type, type.model(), id));
      known.put(fullName, value);
      return value;
    } finally {
      // without a value the next reader gets the same message, and not the one about itself
      known.remove(fullName, null);
    }
  }

  /**
   * The value of a constant in a package.
   *
   * @param type the package with its modifiers
   * @param model the package or one which it extends
   */
  private IExpr constantOf(Type type, SystemModel model, String id) {
    if (type.values().containsKey(id)) {
      return unwrapped(type.values().get(id));
    }
    ModelNames names = names(type, model);
    for (List<Declaration> list : List.of(model.parameters(), model.variables())) {
      for (Declaration element : list) {
        if (element.baseName().equals(id) && element.prefix().equals("constant")) {
          return element.value() != null ? expression(element.value(), names)
              : recordConstant(element, names);
        }
      }
    }
    for (Extension extension : model.extendsModels()) {
      SystemModel base = registry.find(extension.model(), model);
      if (base != null && registry.constantOf(base, id) != null) {
        String value = extension.modifiers().get(id);
        return value != null ? expression(value, names) : constantOf(type, base, id);
      }
    }
    throw unsupported("the constant " + type.model().name() + "." + id + " has no value");
  }

  /** The value of the constant record <code>R r(a = 1)</code>, whose elements have modifiers. */
  private IExpr recordConstant(Declaration element, ModelNames names) {
    Type record =
        SystemModel.isVariableType(element.type()) ? null : names.type(element.type());
    if (record == null || !isRecord(record.model())) {
      throw unsupported("the constant " + names.model.name() + "." + element.baseName()
          + " has no value");
    }
    Map<String, IExpr> values = values(element.modifiers(), names);
    if (element.size() == null) {
      values.replaceAll((key, value) -> unwrapped(value));
      return recordValue(record, values);
    }
    int[] dimensions = ModelicaParser.parseSize(element.size(), time, names);
    for (IExpr value : values.values()) {
      int[] actual = value.isList() ? ModelicaArrays.dimensions(value) : new int[0];
      for (int i = 0; i < Math.min(actual.length, dimensions.length); i++) {
        dimensions[i] = dimensions[i] < 0 ? actual[i] : dimensions[i];
      }
    }
    checkKnown(Arrays.stream(dimensions).min().orElse(0), element.baseName());
    if (dimensions.length != 1) {
      throw unsupported("the constant " + element.baseName() + " has too many dimensions");
    }
    IASTAppendable result = F.ListAlloc(dimensions[0]);
    for (int i = 1; i <= dimensions[0]; i++) {
      List<IExpr> subscripts = List.of(F.ZZ(i));
      Map<String, IExpr> own = new HashMap<>();
      values.forEach((key, value) -> own.put(key, unwrapped(elementOf(value, subscripts))));
      result.append(recordValue(record, own));
    }
    return result;
  }

  /**
   * The value of a record whose other elements have their default values.
   *
   * @param modifiers the values of elements like <code>a</code>, and of the parts <code>a.b</code> of
   *        elements which are records themselves
   */
  private IExpr recordValue(Type record, Map<String, IExpr> modifiers) {
    Map<String, IExpr> values = new HashMap<>();
    Map<String, Map<String, IExpr>> parts = new HashMap<>();
    modifiers.forEach((key, value) -> {
      int dot = key.indexOf('.');
      if (dot < 0) {
        values.put(key, value);
      } else if (!isAttribute(key)) {
        parts.computeIfAbsent(key.substring(0, dot), x -> new HashMap<>())
            .put(key.substring(dot + 1), value);
      }
    });
    parts.forEach((id, own) -> {
      Member member = members(record).get(id);
      Type type = member == null || SystemModel.isVariableType(member.declaration().type()) ? null
          : member.scope().type(member.declaration().type());
      if (type == null || !isRecord(type.model())) {
        throw unsupported("the record " + record.model().name() + " has no element " + id
            + " with parts");
      }
      Map<String, IExpr> all = new HashMap<>();
      values(member.declaration().modifiers(), member.scope())
          .forEach((key, value) -> all.put(key, unwrapped(value)));
      all.putAll(own);
      values.putIfAbsent(id, recordValue(type, all));
    });
    return call(record, List.of(), values).get(0);
  }

  /** The declaration of a constant, and how its package was reached. */
  private record ConstantPlace(SystemModelRegistry.Constant constant, Type type) {
  }

  /** The constant which a name without a subscript at the end means, or <code>null</code>. */
  private ConstantPlace placeOf(String reference, ModelNames scope) {
    SystemModelRegistry.Constant constant;
    Type type;
    if (reference.indexOf('.') < 0) {
      constant = registry.constant(reference, scope.model);
      String owner = constant == null ? "" : SystemModel.enclosing(constant.name());
      type = constant == null ? null : scope.around(owner);
      if (type == null && constant != null) {
        type = new Type(registry.get(owner), Map.of(), null, null);
      }
    } else {
      type = scope.type(SystemModel.enclosing(reference));
      constant = type == null ? null
          : registry.constantOf(type.model(), reference.substring(reference.lastIndexOf('.') + 1));
    }
    return constant == null ? null : new ConstantPlace(constant, type);
  }

  /** The values of the constants of a package, <code>null</code> for one which is being read. */
  private Map<String, IExpr> knownConstants(Type type) {
    return type.values().isEmpty() && type.around == null ? constants : type.constants;
  }

  /** Whether the value of a constant is needed while it is read. */
  private boolean isBeingRead(ConstantPlace place) {
    Map<String, IExpr> known = knownConstants(place.type());
    String fullName = place.type().model().name() + "."
        + place.constant().declaration().baseName();
    return known.containsKey(fullName) && known.get(fullName) == null;
  }

  /** The type of a constant which is a record, or <code>null</code>. */
  private Type recordOf(String reference, ModelNames scope) {
    String name =
        reference.endsWith("]") ? reference.substring(0, reference.lastIndexOf('[')) : reference;
    ConstantPlace place = placeOf(name, scope);
    Declaration declaration = null;
    ModelNames names = null;
    if (place != null) {
      declaration = place.constant().declaration();
      names = names(place.type(), place.constant().model());
    } else if (name.indexOf('.') > 0) {
      Type record = recordOf(SystemModel.enclosing(name), scope);
      Member member =
          record == null ? null : members(record).get(name.substring(name.lastIndexOf('.') + 1));
      if (member != null) {
        declaration = member.declaration();
        names = member.scope();
      }
    }
    Type type = declaration == null || SystemModel.isVariableType(declaration.type())
        || (declaration.size() != null) != reference.endsWith("]") ? null
            : names.type(declaration.type());
    return type != null && isRecord(type.model()) ? type : null;
  }

  /** The value of an element of a constant record, <code>null</code> if there is none. */
  private IExpr partOfConstant(String reference, ModelNames scope) {
    int dot = reference.lastIndexOf('.');
    Type record = dot < 0 ? null : recordOf(reference.substring(0, dot), scope);
    if (record == null) {
      return null;
    }
    int k = List.copyOf(members(record).keySet()).indexOf(reference.substring(dot + 1));
    if (k < 0) {
      return null;
    }
    String name = reference.substring(0, dot);
    ConstantPlace place = placeOf(name, scope);
    if (place != null && place.constant().declaration().size() == null && isBeingRead(place)) {
      String own = place.constant().declaration().modifiers().get(reference.substring(dot + 1));
      if (own != null) {
        // the record R r(a = 1, b = 2*r.a)
        return expression(own, names(place.type(), place.constant().model()));
      }
    }
    IExpr value = constant(name, scope);
    return value == null ? null : ((IAST) value).get(k + 1);
  }

  /** The attributes which the definition of a package gives an inherited type with this name. */
  private Map<String, IExpr> memberValues(Type type, SystemModel model, String id) {
    Map<String, IExpr> values = new HashMap<>();
    if (model.classes().stream().anyMatch(c -> c.name().equals(model.name() + "." + id))) {
      return values;
    }
    for (Extension extension : model.extendsModels()) {
      SystemModel base = registry.find(extension.model(), model);
      if (base != null && registry.member(base, id) != null) {
        values.putAll(memberValues(type, base, id));
        Map<String, String> modifiers = new LinkedHashMap<>(extension.modifiers());
        modifiers.keySet().removeIf(key -> !key.startsWith(id + "."));
        putMemberValues(values, deferredValues(modifiers, names(type, model)), id);
      }
    }
    return values;
  }

  private static void putMemberValues(Map<String, IExpr> values, Map<String, IExpr> modifiers,
      String id) {
    modifiers.forEach((key, value) -> {
      if (key.startsWith(id + ".")) {
        values.put(key.substring(id.length() + 1), value);
      }
    });
  }

  /** Whether the names in a package mean something else than in the classes it extends. */
  private boolean isChanged(Type type) {
    return !type.values().isEmpty() || type.around != null
        || registry.withBases(type.model()).stream()
            .anyMatch(base -> base != type.model() && !base.parameters().isEmpty()
                || base.classes().stream().anyMatch(c -> c.variation().isRedeclared())
                || base.extendsModels().stream().anyMatch(e -> !e.modifiers().isEmpty()));
  }

  /** The names in a package or in one which it extends. */
  private ModelNames names(Type type, SystemModel model) {
    return new ModelNames(model, new Type(model, Map.of(), type, type.outer));
  }

  /**
   * The class which an <code>extends</code> clause of a package gives in the place of an inherited one,
   * or <code>null</code>.
   */
  private Replacement replacement(Type type, SystemModel model, String id) {
    if (model.classes().stream().anyMatch(c -> c.name().equals(model.name() + "." + id))) {
      return null;
    }
    for (Extension extension : model.extendsModels()) {
      SystemModel base = registry.find(extension.model(), model);
      if (base != null && registry.member(base, id) != null) {
        String element = extension.modifiers().get(SystemModel.REDECLARE + id);
        return element == null ? replacement(type, base, id)
            : new Replacement(ModelicaParser.parseRedeclaration(element), names(type, model));
      }
    }
    return null;
  }

  /** The class with this name in a package, or <code>null</code>. */
  private Type member(Type type, String id) {
    SystemModel model = registry.member(type.model(), id);
    if (model == null) {
      return null;
    }
    Type known = type.members.get(id);
    if (known == null) {
      IExpr value = type.values().get(SystemModel.REDECLARE + id);
      Replacement replacement = value != null ? replacement(value)
          : replacement(type, type.model(), id);
      known = replacement != null ? newType(replacement, model, names(type, type.model()))
          : new Type(model, Map.of(), type, type.outer);
      if (SystemModelRegistry.isAlias(known.model())) {
        // package M = N(Temperature(start = 300))
        Map<String, IExpr> values = new HashMap<>(known.values());
        values.putAll(memberValues(type, type.model(), id));
        putMemberValues(values, type.values(), id);
        known = known.with(known.model(), values);
      }
      type.members.put(id, known);
    }
    return known;
  }

  private IExpr expression(String text, ModelNames scope) {
    return comparedAsTruthValues(ModelicaParser.parseExpression(stripped(text), time, scope));
  }

  /**
   * Write <code>b1 == b2</code> and <code>b1 <> b2</code> for truth values with <code>And, Or</code>
   * and <code>Not</code>. The difference of their numbers would be zero in whole intervals, where
   * an event has no single time.
   */
  private IExpr comparedAsTruthValues(IExpr expr) {
    return F.subst(expr, x -> {
      if (!x.isAST(S.Equal, 3) && !x.isAST(S.Unequal, 3)) {
        return F.NIL;
      }
      IExpr a = comparedAsTruthValues(x.first());
      IExpr b = comparedAsTruthValues(x.second());
      if (!isTruthValue(a) || !isTruthValue(b)) {
        return isTruthValue(a) || isTruthValue(b) ? F.binaryAST2(x.head(), number(a), number(b))
            : F.binaryAST2(x.head(), a, b);
      }
      return x.isAST(S.Equal) ? F.Or(F.And(a, b), F.And(F.Not(a), F.Not(b)))
          : F.Or(F.And(a, F.Not(b)), F.And(F.Not(a), b));
    });
  }

  /** Whether an expression stands for a truth value. */
  static boolean isTruthValue(IExpr expr) {
    return expr.isTrue() || expr.isFalse() || expr == INITIAL || expr.isAnd() || expr.isOr() || expr.isNot()
        || expr.isAST(S.Greater) || expr.isAST(S.GreaterEqual) || expr.isAST(S.Less)
        || expr.isAST(S.LessEqual) || expr.isAST(S.Equal) || expr.isAST(S.Unequal)
        || expr.isAST(S.Inequality) || expr.isAST(SAMPLE)
        || (expr.isAST(PRE, 2) || expr.isAST(DELAY, 3)) && isTruthValue(expr.first())
        || ClockOperators.isTruthValue(expr)
        || expr.isAST(S.If, 4) && isTruthValue(expr.second())
        || expr.isAST(S.Piecewise) && expr.first().isListOfLists()
            && isTruthValue(expr.first().first().first());
  }

  /** The number <code>0</code> or <code>1</code> for a truth value given by the user. */
  static IExpr zeroOrOne(IExpr expr) {
    return expr.isTrue() ? F.C1 : expr.isFalse() ? F.C0 : isTruthValue(expr) ? F.Boole(expr) : expr;
  }

  /**
   * The number <code>0</code> or <code>1</code> for a truth value in the model, where
   * <code>b(t) > 1/2</code> stands for the Boolean variable <code>b</code>.
   */
  IExpr number(IExpr expr) {
    if (expr.isAST(S.Greater, 3) && expr.second().equals(F.C1D2)
        && byValue.containsKey(expr.first()) && byValue.get(expr.first()).isBoolean()) {
      return expr.first();
    }
    if (expr.isAST(PRE, 2)) {
      return F.unaryAST1(PRE, number(expr.first()));
    }
    if (expr.isAST(DELAY, 3)) {
      return F.binaryAST2(DELAY, number(expr.first()), expr.second());
    }
    if (ClockOperators.isValue(expr)) {
      return ((IAST) expr).setAtCopy(1, number(expr.first()));
    }
    return zeroOrOne(expr);
  }
}
