package org.matheclipse.core.interfaces;

import java.io.IOException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.convert.Object2Expr;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ConditionException;
import org.matheclipse.core.expression.ConditionalOwnValues;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.UniformFlags;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.generic.Comparators;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.IPatternMap.PatternMap;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.RulesData;

/**
 * Interface for <b>Symbols</b>, the atomic identifiers in the Symja system.
 * <p>
 * An {@code ISymbol} represents a unique named entity (like {@code x}, {@code Sin}, or
 * {@code MyFunction}). Symbols are the "atoms" of names in the language; they are unique within
 * their {@link Context}. Unlike strings, symbols carry rich metadata and state, making them the
 * backbone of symbolic computation.
 * </p>
 *
 * <h3>1. Roles of a Symbol</h3> A single symbol can simultaneously serve multiple purposes:
 * <ul>
 * <li><b>Identifier:</b> A unique name (e.g., "Global`x") used to refer to entities.</li>
 * <li><b>Variable:</b> It can store a value (known as <i>OwnValues</i>). For example, if
 * {@code x = 5}, the symbol {@code x} holds the expression {@code 5}.</li>
 * <li><b>Function Head:</b> It can store transformation rules (known as <i>DownValues</i>). For
 * example, {@code f[x_] := x^2} attaches a rule to the symbol {@code f}.</li>
 * <li><b>Attribute Holder:</b> It maintains flags that dictate evaluation behavior, such as
 * {@link S#Constant}, {@link S#Flat}, {@link S#Orderless}, or {@link S#Protected}.</li>
 * </ul>
 *
 * <h3>2. Storage Categories</h3>
 * <p>
 * Symja distinguishes between values assigned to the symbol itself and rules defined for the symbol
 * as a function:
 * </p>
 * <ul>
 * <li><b>{@link #assignedValue()}:</b> The "value" of the variable (e.g., from {@code x = 1}).</li>
 * <li><b>{@link #setRulesData(RulesData)}:</b> A container for pattern-matching rules defined for
 * this symbol (DownValues, UpValues, SubValues).</li>
 * </ul>
 *
 * <h3>3. System vs. User Symbols</h3>
 * <p>
 * While {@code ISymbol} is the general interface, the system distinguishes between:
 * </p>
 * <ul>
 * <li><b>User Symbols:</b> Created dynamically in the {@code Global`} context. They typically use
 * {@link RulesData} to evaluate.</li>
 * <li><b>Built-In Symbols ({@link IBuiltInSymbol}):</b> System-defined symbols (like {@code Sin},
 * {@code Plus}) that map directly to Java implementations for performance.</li>
 * </ul>
 *
 * <h3>4. Usage Examples</h3>
 *
 * <h4>Creating and Using Variables</h4>
 * 
 * <pre>
 * // Get or create a symbol "x" in the current context
 * ISymbol x = F.Dummy("x");
 *
 * // Assign a value (x = 42)
 * x.assignValue(F.ZZ(42), false);
 *
 * // Retrieve it
 * IExpr val = x.assignedValue(); // Returns 42
 * </pre>
 *
 * <h4>Defining User Functions</h4>
 * 
 * <pre>
 * // Define f[x_] := x^2
 * ISymbol f = F.Dummy("f");
 * ISymbol xVar = F.Dummy("x");
 *
 * // Create the rule: f[x_] :> x^2
 * IAST lhs = F.unary(f, F.$p(xVar));
 * IExpr rhs = F.Sqr(xVar);
 *
 * // This internally updates f.setRulesData(...), if evaluated
 * F.SetDelayed(lhs, rhs);
 * </pre>
 *
 * <h4>Setting Attributes</h4>
 * 
 * <pre>
 * ISymbol plus = S.Plus;
 * // Check if Plus is Orderless (commutative)
 * boolean isCommutative = plus.hasOrderlessAttribute();
 * </pre>
 *
 * @see org.matheclipse.core.interfaces.IBuiltInSymbol
 * @see org.matheclipse.core.expression.Context
 * @see org.matheclipse.core.patternmatching.RulesData
 */
public interface ISymbol extends IExpr {

  /**
   * ISymbol attribute to indicate that a symbols evaluation should be printed to Console with
   * System.out.println();
   */
  // public final static int CONSOLE_OUTPUT = 0x1000;

  /** ISymbol attribute to indicate that a symbol has a constant value */
  public static final int CONSTANT = 0x0002;

  /**
   * ISymbol attribute for an associative function transformation. The evaluation of the function
   * will flatten the arguments list
   */
  public static final int FLAT = 0x0008;

  /** ISymbol attribute for a function, where the first argument should not be evaluated */
  public static final int HOLDFIRST = 0x0020;

  /** ISymbol attribute for a function, where only the first argument should be evaluated */
  public static final int HOLDREST = 0x0040;

  /** ISymbol attribute for a function, where no argument should be evaluated */
  public static final int HOLDALL = HOLDFIRST | HOLDREST;

  /** ISymbol attribute for a function, where no argument should be evaluated */
  public static final int HOLDCOMPLETE = HOLDALL | 0x0080;

  /**
   * ISymbol attribute for a function, where no <code>Sequence()</code> argument should be flattend
   * out
   */
  public static final int SEQUENCEHOLD = 0x00040000;

  /** ISymbol attribute for a function, where no argument should be evaluated */
  public static final int HOLDALLCOMPLETE = HOLDCOMPLETE | SEQUENCEHOLD | 0x0100;

  /** ISymbol attribute for a function with lists as arguments */
  public static final int LISTABLE = 0x0200;

  /**
   * ISymbol attribute for a function, where the first argument should not be evaluated numerically
   */
  public static final int NHOLDFIRST = 0x2000;

  /**
   * ISymbol attribute for a function, where the rest of the arguments should not be evaluated
   * numerically.
   */
  public static final int NHOLDREST = 0x4000;

  /** ISymbol attribute for a function, which should not be evaluated numerically */
  public static final int NHOLDALL = NHOLDFIRST | NHOLDREST;

  /** ISymbol attribute which means that no attribute is set. */
  public static final int NOATTRIBUTE = 0x0000;

  /**
   * ISymbol attribute for a function which represents a non-scalar quantity, so that it and
   * <code>f(arg1, arg2, ...)</code> are not combined with list arguments in arithmetic and other
   * functions which work with lists.
   *
   * @see <a href="https://reference.wolfram.com/language/ref/NonThreadable.html">NonThreadable</a>
   */
  public static final int NONTHREADABLE = 0x00080000;

  /** ISymbol attribute for a numeric function */
  public static final int NUMERICFUNCTION = 0x0400;

  /** ISymbol attribute for a symbol which is removed as soon as it is no longer referenced */
  public static final int TEMPORARY = 0x00100000;

  /** ISymbol attribute for a function transformation: f(x) ==> x */
  public static final int ONEIDENTITY = 0x0001;

  /**
   * ISymbol attribute for a commutative function transformation. The evaluation of the function
   * will sort the arguments.
   */
  public static final int ORDERLESS = 0x0004;

  /** ISymbol attribute combination (ISymbol.FLAT and ISymbol.ORDERLESS) */
  public static final int FLATORDERLESS = FLAT | ORDERLESS;

  /** ISymbol attribute for a symbol where no rule definition should be possible */
  public static final int PROTECTED = 0x8000;


  /** ISymbol attribute for a symbol where the definition shouldn't be displayed */
  public static final int READPROTECTED = 0x10000;

  /**
   * ISymbol attribute for a locked symbol. If a symbol is once locked, you cannot reset the lock.
   */
  public static final int LOCKED = PROTECTED | 0x20000;

  /**
   * The attributes which {@code EvalEngine#evalAttributes} actually dispatches on.
   * <p>
   * Derived rather than written out, so that adding an attribute cannot leave it stale - which is
   * what happened to its hand-written predecessor when {@link #NONTHREADABLE} was added. Every
   * operand is a constant variable, so this still folds to a literal at compile time.
   * <p>
   * The exclusions are deliberate: {@link #PROTECTED}, {@link #READPROTECTED}, {@link #TEMPORARY}
   * and {@link #LOCKED} are never read while evaluating, and {@link #NONTHREADABLE} is consulted on
   * an <i>argument's</i> head rather than on the head being dispatched. {@link #SEQUENCEHOLD} is
   * excluded so that a {@code SequenceHold}-only symbol such as {@link S#Rule} keeps the
   * {@code evalNoAttributes} fast path; that method applies the {@code SequenceHold} guard itself.
   */
  public static final int EVAL_ENGINE_ATTRIBUTES =
      ~(PROTECTED | READPROTECTED | LOCKED | NONTHREADABLE | SEQUENCEHOLD | TEMPORARY);

  public static final int ALL_ATTRIBUTES = FLATORDERLESS | NHOLDALL | HOLDALLCOMPLETE | LISTABLE
      | NUMERICFUNCTION | CONSTANT | ONEIDENTITY | PROTECTED | READPROTECTED | LOCKED
      | NONTHREADABLE | TEMPORARY;

  //
  // Flags definition starts here
  //

  /** ISymbol flag to indicate that the symbols value is used by a method */
  public static final int DIRTY_FLAG_ASSIGNED_VALUE = 0x00000001;

  /** ISymbol flag to indicate that the symbols value is defined by SetDelayed */
  public static final int SETDELAYED_FLAG_ASSIGNED_VALUE = 0x10000002;


  public static final int SYMBOL_DEFINITION_PRESENT = 0x00000001;

  public static final int TRIAL_EVALUATION = 0x00000002;

  public static final int OWN_VALUES_PRESENT = 0x00000004;

  /**
   * Get the attributes of this <code>symbol</code> as symbolic constants in a list.
   *
   * @param symbol the symbol to get the attributes for
   */
  static IAST attributesList(ISymbol symbol) {
    return attributesList(symbol.getAttributes());
  }

  /**
   * Get the given attribute bits as symbolic constants in a list.
   *
   * @param attributes the raw attribute word, as returned by {@link #getAttributes()}
   * @return the attributes as a canonically sorted list of symbols
   */
  static IAST attributesList(int attributes) {
    return Attribute.toList(attributes);
  }

  private static void collectSymbolsRecursive(IAST symbolsList, Set<ISymbol> symbolSet,
      Predicate<ISymbol> predicate) {
    for (int i = 1; i < symbolsList.size(); i++) {
      ISymbol symbol = (ISymbol) symbolsList.get(i);
      if (predicate.test(symbol)) {
        final IAST rules = symbol.definition();
        for (int j = 1; j < rules.size(); j++) {
          IExpr rule = rules.get(j);
          collectSymbolsRecursive(rule, symbolSet, predicate);
        }
      }
    }
  }

  private static void collectSymbolsRecursive(IExpr expr, Set<ISymbol> symbolSet,
      Predicate<ISymbol> predicate) {
    if (expr.isAST()) {
      IAST list = (IAST) expr;
      IExpr head = expr.head();
      if (head.isSymbol()) {
        final ISymbol symbol = (ISymbol) head;
        if (predicate.test(symbol)) {
          if (!symbolSet.contains(symbol)) {
            symbolSet.add(symbol);
          }
        }
      } else {
        collectSymbolsRecursive(head, symbolSet, predicate);
      }
      for (int i = 1; i < list.size(); i++) {
        IExpr arg = list.getRule(i);
        collectSymbolsRecursive(arg, symbolSet, predicate);
      }
    } else {
      if (expr.isSymbol()) {
        final ISymbol symbol = (ISymbol) expr;
        if (predicate.test(symbol)) {
          if (!symbolSet.contains(symbol)) {
            symbolSet.add(symbol);
          }
        }
      }
    }
  }

  public static IExpr evalAssignedValue(IExpr rightHandSide, EvalEngine engine) {
    return evalAssignedValue(rightHandSide, true, engine);
  }

  /**
   * The value of a symbol with the assigned value <code>rightHandSide</code>. A
   * <code>Condition</code> makes a definition <code>x := v /; test</code> conditional; a value
   * assigned with <code>x = v /; test</code> is the condition itself, as
   * <code>Module({z = t /; t &lt;= 0}, z)</code> gives <code>t /; t &lt;= 0</code>.
   *
   * @param setDelayed whether the value was assigned with <code>SetDelayed</code>
   */
  public static IExpr evalAssignedValue(IExpr rightHandSide, boolean setDelayed,
      EvalEngine engine) {
    if (ConditionalOwnValues.isConditionalOwnValues(rightHandSide)) {
      return ConditionalOwnValues.evaluate((IAST) rightHandSide, engine);
    }
    // like a bare condition, a sequence of statements ending in one is conditional only in a
    // delayed definition; an immediate value is the evaluated sequence
    final boolean conditional = rightHandSide.isAST(S.CompoundExpression)
        ? setDelayed && rightHandSide.isBlockModuleOrWithCondition()
        : (setDelayed && rightHandSide.isCondition())
            || rightHandSide.isBlockModuleOrWithCondition();
    if (conditional) {
      boolean evalRHSMode = engine.isEvalRHSMode();
      try {
        engine.setEvalRHSMode(true);
        return engine.evaluate(rightHandSide);
      } catch (ConditionException cex) {
        return F.NIL;
      } finally {
        engine.setEvalRHSMode(evalRHSMode);
      }
    }
    if (mayContainReturn(rightHandSide)) {
      // `x := (…; Return[v]; …)` is a definition, and a definition is where a Return stops: it
      // gives its value for the whole definition. So a right-hand side which contains one is
      // evaluated here, at the definition's own boundary.
      try {
        return engine.evaluate(rightHandSide);
      } catch (org.matheclipse.core.eval.exception.ReturnException rex) {
        return rex.getValue();
      }
    }
    return rightHandSide;
  }

  /**
   * Could this right-hand side contain a <code>Return</code>?
   *
   * <p>
   * Asked on every read of an assigned value, so it looks at the head first: only the procedural
   * constructs can hold one, and a value which is a number, a list or a sum - which is nearly
   * every assigned value there is - is answered without looking inside it.
   */
  private static boolean mayContainReturn(IExpr rightHandSide) {
    if (!rightHandSide.isAST()) {
      return false;
    }
    IExpr head = rightHandSide.head();
    if (head == S.CompoundExpression || head == S.Module || head == S.Block || head == S.With
        || head == S.If || head == S.While || head == S.Until || head == S.For
        || head == S.Return) {
      return !rightHandSide.isFree(S.Return, true);
    }
    return false;
  }

  static IAST fullDefinitionList(IAST symbolsList) {
    Set<ISymbol> symbolSet = new HashSet<ISymbol>();
    for (int i = 1; i < symbolsList.size(); i++) {
      symbolSet.add((ISymbol) symbolsList.get(i));
    }
    ISymbol.collectSymbolsRecursive(symbolsList, symbolSet,
        x -> x.isSymbol() && !(x.hasProtectedAttribute()));
    if (symbolSet.size() > 0) {
      IASTAppendable fullDefinition = F.ListAlloc();
      Iterator<ISymbol> iterator = symbolSet.iterator();
      while (iterator.hasNext()) {
        ISymbol symbol = iterator.next();

        IAST attributesList = ISymbol.attributesList(symbol);
        if (attributesList.size() > 1) {
          fullDefinition.append(F.Set(F.Attributes(symbol), attributesList));
        }
        IAST subRules = symbol.definition();
        fullDefinition.appendArgs(subRules);
      }
      return fullDefinition;
    }
    return F.NIL;
  }

  static String fullDefinitionListToString(IAST list) {
    return fullDefinitionListToString(list, true);
  }

  /**
   * @param list the symbols
   * @param formalSymbolsAsPlainLetters print a formal symbol as its plain letter <code>k</code>,
   *        which reads best in a listing of built-in rules, or as <code>\[FormalK]</code>, which
   *        reads back as the formal symbol
   * @return the definitions of the symbols in input form
   */
  static String fullDefinitionListToString(IAST list, boolean formalSymbolsAsPlainLetters) {
    IAST fullDefinition = fullDefinitionList(list);
    OutputFormFactory off = OutputFormFactory.get(EvalEngine.get().isRelaxedSyntax());
    off.setInputForm(true);
    off.setFormalSymbolsAsPlainLetters(formalSymbolsAsPlainLetters);
    off.setIgnoreNewLine(true);
    StringBuilder buf = new StringBuilder();
    for (int i = 1; i < fullDefinition.size(); i++) {
      if (!off.convert(buf, fullDefinition.getRule(i))) {
        return "ERROR-IN-OUTPUTFORM";
      }
      if (i < fullDefinition.argSize()) {
        buf.append("\n\n");
        off.setColumnCounter(0);
      }
    }
    return buf.toString();
  }

  /**
   * Does the attributes flag set contains the {@link ISymbol#FLAT} bit set?
   *
   * @return <code>true</code> if this attribute set contains the {@link ISymbol#FLAT} attribute.
   */
  public static boolean hasFlatAttribute(int attributes) {
    return (attributes & FLAT) == FLAT;
  }

  /**
   * Does the attributes flag set contains the {@link ISymbol#HOLDALLCOMPLETE} bit set?
   *
   * @param attributes the attributes to check for {@link ISymbol#HOLDALLCOMPLETE}
   */
  public static boolean hasHoldAllCompleteAttribute(int attributes) {
    return (attributes & HOLDALLCOMPLETE) == HOLDALLCOMPLETE;
  }

  /**
   * Does the attributes flag set contains the {@link ISymbol#LISTABLE} bit set?
   *
   * @param attributes the attributes to check for {@link ISymbol#LISTABLE}
   */
  public static boolean hasListableAttribute(int attributes) {
    return (attributes & LISTABLE) == LISTABLE;
  }

  /**
   * Does this symbols attribute set contains the {@link ISymbol#ORDERLESS} attribute?
   *
   * @return <code>true</code> if this symbols attribute set contains the <code>Orderless</code>
   *         attribute.
   */
  public static boolean hasOrderlessAttribute(int attributes) {
    return (attributes & ORDERLESS) == ORDERLESS;
  }

  /**
   * Does the attributes flag set contains the {@link ISymbol#FLAT} and {@link ISymbol#ORDERLESS}
   * bits set?
   *
   * @return <code>true</code> if this attribute set contains the {@link ISymbol#FLAT} and
   *         {@link ISymbol#ORDERLESS} attribute.
   */
  public static boolean hasOrderlessFlatAttribute(int attributes) {
    return (attributes & FLATORDERLESS) == FLATORDERLESS;
  }

  static IAST symbolDefinition(ISymbol symbol) {

    if (symbol == S.In) {
      IAST list = EvalEngine.get().getEvalHistory().definitionIn();
      IASTAppendable result = F.ListAlloc(list.isNIL() ? 1 : list.size());
      result.appendArgs(list);
      return result;
    } else if (symbol == S.Out) {
      IAST list = EvalEngine.get().getEvalHistory().definitionOut();
      IASTAppendable result = F.ListAlloc(list.isNIL() ? 1 : list.size());
      result.appendArgs(list);
      return result;
    }

    List<IAST> rules = null;
    RulesData rulesData = symbol.getRulesData();
    if (rulesData != null) {
      rules = rulesData.definition(symbol);
    }
    IASTAppendable result = F.ListAlloc(rules == null ? 1 : rules.size() + 1);
    result = F.ListAlloc(rules == null ? 1 : rules.size() + 1);

    if (symbol.hasAssignedSymbolValue()) {
      IExpr assignedValue = symbol.assignedValue();
      if (symbol.isEvalFlagOn(SETDELAYED_FLAG_ASSIGNED_VALUE)
          || ConditionalOwnValues.isConditionalOwnValues(assignedValue)) {
        for (IExpr definition : ConditionalOwnValues.definitions(assignedValue)) {
          result.append(F.SetDelayed(symbol, definition));
        }
      } else {
        result.append(F.Set(symbol, assignedValue));
      }
    }
    if (rules != null) {
      result.appendAll(rules);
    }
    return result;
  }

  public static String toString(final Context context, final String symbolName, EvalEngine engine) {
    if (context == Context.SYSTEM) {
      String str = AST2Expr.PREDEFINED_SYMBOLS_MAP.get(symbolName);
      if (str != null) {
        return str;
      }
    } else if (context == Context.DUMMY) {
      return symbolName;
    } else if (context == Context.RUBI) {
      return context.completeContextName() + symbolName;
    }
    // the short name when its context is on the context path or the current one
    if (engine != null && engine.getContextPath().isShortName(context)) {
      return symbolName;
    }
    return context.completeContextName() + symbolName;
  }

  /**
   * Add the attributes to the existing attributes bit-set.
   *
   * @param attributes
   */
  public void addAttributes(final int attributes);

  /**
   * Get the <code>OwnValues</code> value which is assigned to the symbol or <code>null</code>, if
   * no value is assigned.
   *
   * @return <code>null</code>, if no value is assigned.
   */
  public IExpr assignedValue();

  /**
   * Set the <code>OwnValues</code> value of this variable. The value is assigned with the '='
   * operator.
   *
   * @param value the assigned 'right-hand-side' expression
   */
  default void assignValue(IExpr value) {
    assignValue(value, false);
  }

  /**
   * Set the <code>OwnValues</code> value of this variable
   *
   * @param value the assigned 'right-hand-side' expression
   * @param setDelayed if <code>true</code>, the value is assigned with the ':=' SetDelayed operator
   *        otherwise with the '=' operator.
   */
  public void assignValue(IExpr value, boolean setDelayed);

  /**
   * Clear the associated rules (<code>OwnValues</code>, <code>DownValues</code> and <code>UpValues
   * </code>) for this symbol but don't clear the attribute flags.
   *
   * @param engine the evaluation engine
   */
  public void clear(EvalEngine engine);

  /**
   * Clear all associated rules (<code>OwnValues</code>, <code>DownValues</code> and <code>UpValues
   * </code>) and attribute flags for this symbol.
   *
   * @param engine the evaluation engine
   */
  public void clearAll(EvalEngine engine);

  /**
   * Remove the attribute flags from the existing attributes bit-set.
   *
   * @param attributes
   */
  public void clearAttributes(final int attributes);

  /**
   * Remove the evaluation flags from the existing flags bit-set.
   *
   * @param flags
   */
  public void clearEvalFlags(final int flags);

  /**
   * Add an evaluation flag of the <b>symbol</b> flag namespace ({@link #DIRTY_FLAG_ASSIGNED_VALUE},
   * {@link #SYMBOL_DEFINITION_PRESENT}, ...) to the existing ones.
   * <p>
   * These flags are unrelated to the {@link EvalFlags} of an {@link IAST} and to the symbol
   * <i>attributes</i> ({@link #FLAT}, {@link #NONTHREADABLE}, ...); all three live in different
   * fields and must never be mixed.
   *
   * @param flags the symbol evaluation flags to add
   * @return <code>this</code>
   */
  public ISymbol addEvalFlags(int flags);

  /**
   * Are the given symbol evaluation flags disabled for this symbol?
   *
   * @param flags the symbol evaluation flags to test against
   * @return <code>true</code> if none of the flags is set
   */
  public boolean isEvalFlagOff(int flags);

  /**
   * Are the given symbol evaluation flags enabled for this symbol?
   *
   * @param flags the symbol evaluation flags to test against
   * @return <code>true</code> if all of the flags are set
   */
  public boolean isEvalFlagOn(int flags);

  /**
   * Clear the <code>OwnValues</code> value which is assigned to this symbol.
   * 
   */
  default void clearValue() {
    clearValue(null);
  }

  /**
   * Clear the <code>OwnValues</code> value which is assigned to this symbol.
   * 
   * @param resetValue resetTo this value especially in a Java <code>finally</code> block.
   */
  public void clearValue(IExpr resetValue);

  /**
   * Check if ths symbol contains a "DownRule" or "UpRule"
   *
   * @return <code>true</code> if this symbol contains a "DownRule" or "UpRule"
   */
  public boolean containsRules();

  /**
   * Create internal rules data structure with precalculated sizes
   *
   * <ul>
   * <li>index 0 - number of equal rules in <code>RULES</code>
   * </ul>
   *
   * @param sizes
   */
  public RulesData createRulesData(int[] sizes);

  /**
   * Enter a scope which gives this symbol a local value and local rules, like <code>Block</code>
   * or the variable of an iterator. Pair with {@link #endLocalScope(int)}.
   *
   * @return the marks of the reads in conditions outside the scope
   */
  default int beginLocalScope() {
    return 0;
  }

  /**
   * Leave the scope of {@link #beginLocalScope()}, after the outer value and rules are restored.
   *
   * @param outerMarks what {@link #beginLocalScope()} returned
   */
  default void endLocalScope(int outerMarks) {}

  /**
   * Return a list of the rules associated to this symbol
   */
  public IAST definition();

  /**
   * Return the rules associated to this symbol in <code>String</code> representation
   *
   * @return the <code>String</code> representation of the symbol definition
   * @throws IOException
   */
  public String definitionToString() throws IOException;

  @Override
  default IExpr eval(EvalEngine engine) {
    return evaluate(engine).orElse(this);
  }

  /**
   * Evaluate the given expression for the &quot;down value&quot; rules associated with this symbol
   *
   * @param engine
   * @param expression
   * @return <code>F.NIL</code> if no evaluation was possible
   */
  public IExpr evalDownRule(EvalEngine engine, IExpr expression);

  public IExpr evalMessage(String messageName);

  /**
   * Evaluate the given expression for the &quot;up value&quot; rules (i.e. defined with UpSet and
   * UpsetDelayed) associated with this symbol.
   *
   * @param expression
   * @param engine
   * @return <code>F.NIL</code> if no evaluation was possible
   */
  public IExpr evalUpRules(IExpr expression, EvalEngine engine);

  default IAST f(IExpr arg1) {
    return F.unaryAST1(this, arg1);
  }

  default IAST f(IExpr arg1, IExpr arg2) {
    return F.binaryAST2(this, arg1, arg2);
  }

  default IAST f(IExpr arg1, IExpr arg2, IExpr arg3) {
    return F.ternaryAST3(this, arg1, arg2, arg3);
  }

  public IAST fullDefinition();

  public String fullDefinitionToString();

  /**
   * Get the value which is assigned to the symbol or <code>null</code>, if no value is assigned.
   *
   * @return <code>null</code>, if no value is assigned.
   * @deprecated use {@link #assignedValue()} instead
   */
  @Deprecated
  default IExpr get() {
    return assignedValue();
  }

  /**
   * Get the Attributes of this symbol (i.e. {@link ISymbol#LISTABLE} LISTABLE,
   * {@link ISymbol#FLAT}, {@link ISymbol#ORDERLESS},...)
   *
   * @see IBuiltInSymbol#FLAT
   */
  public int getAttributes();

  /**
   * Does this symbol carry the given attribute?
   * <p>
   * For a composite attribute like {@link Attribute#HOLDALL} every one of its bits has to be set,
   * so a symbol with only {@code HoldFirst} does <b>not</b> have {@code HoldAll}.
   *
   * @param attribute the attribute to test for
   * @return <code>true</code> if the attribute is set
   */
  default boolean hasAttribute(Attribute attribute) {
    return attribute.isSetIn(getAttributes());
  }

  /**
   * Add the given attribute to this symbol's existing attributes.
   *
   * @param attribute the attribute to add
   */
  default void addAttributes(Attribute attribute) {
    addAttributes(attribute.mask());
  }

  /**
   * Remove the given attribute from this symbol's existing attributes.
   *
   * @param attribute the attribute to remove
   */
  default void clearAttributes(Attribute attribute) {
    clearAttributes(attribute.mask());
  }

  /**
   * Replace this symbol's attributes with exactly the given ones.
   * <p>
   * This is the form the {@code setUp(ISymbol)} declaration of a built-in function uses. Note that
   * it <b>replaces</b> - use {@link #addAttributes(Attribute)} to add one to what is already set.
   *
   * @param attributes the complete set of attributes for this symbol
   */
  default void setAttributes(Attribute... attributes) {
    int mask = NOATTRIBUTE;
    for (int i = 0; i < attributes.length; i++) {
      mask |= attributes[i].mask();
    }
    setAttributes(mask);
  }

  /**
   * Get the context this symbol is assigned to.
   *
   * @return the context of this symbol
   */
  public Context getContext();

  /**
   * Get the full symbol name string with the context prefix included.
   *
   * @return the full symbol name string with the context prefix included.
   */
  default String getContextSymbolName() {
    return getContext().getContextName() + getSymbolName();
  }

  /**
   * Get the <i>general default value</i> for this symbol (i.e. <code>1</code> is the default value
   * for <code>Times</code>, <code>0</code> is the default value for <code>Plus</code>). The general
   * default value is used in pattern-matching for expressions like <code>a_. * b_. + c_</code>
   *
   * @return the default value or <code>F.NIL</code> if undefined.
   */
  public IExpr getDefaultValue();

  /**
   * Get the <i>default value</i> at the arguments position for this symbol (i.e. <code>1</code> is
   * the default value for <code>Power</code> at <code>position</code> <code>2</code>). The default
   * value is used in pattern-matching for expressions like <code>a ^ b_.</code>
   *
   * @param position the position for the default value
   * @return the default value or <code>F.NIL</code> if undefined.
   */
  public IExpr getDefaultValue(int position);

  /**
   * Get the pattern matching rules associated with a symbol. <code>RulesData</code> contains <code>
   * DownValues</code> and <code>UpValues</code> rules for pattern matching. <b>Note:</b> <code>
   * OwnValues</code> are directly stored in a symbol.
   *
   * @return <code>null</code> if no rules are defined
   */
  public RulesData getRulesData();

  /**
   * Get the pure symbol name string without the context prefix.
   *
   * @return the pure symbol name string without the context prefix.
   */
  public String getSymbolName();

  /**
   * Is a (local or global) value assigned for this symbol?
   *
   * @return <code>true</code> if this symbol has an assigned value.
   */
  public boolean hasAssignedSymbolValue();

  /**
   * The epoch at which the own value of this symbol last changed without invalidating every fixed
   * point of the evaluation loop, or <code>0</code>.
   *
   * @see org.matheclipse.core.eval.EvalEngine#incValueEpoch(org.matheclipse.core.eval.EvalEngine.DefinitionEpochs)
   */
  default long getValueEpoch() {
    return 0L;
  }

  /**
   * The function <code>f</code> which is called as <code>f(symbol, value)</code> whenever this
   * symbol gets a new value and as <code>f(symbol)</code> whenever its value is cleared.
   *
   * @return the function or <code>null</code> if none is set
   * @see #setValueFunction(IExpr)
   */
  default IExpr getValueFunction() {
    return null;
  }

  /**
   * Set the function which is called whenever the value of this symbol changes, see
   * {@link #getValueFunction()}.
   *
   * @param function the function or <code>null</code> to remove it
   * @return <code>false</code> if this kind of symbol cannot report its value changes
   */
  default boolean setValueFunction(IExpr function) {
    return false;
  }

  /**
   * Does this symbols attribute set contains the <code>Flat</code> attribute?
   *
   * @return <code>true</code> if this symbols attribute set contains the <code>Flat</code>
   *         attribute.
   */
  boolean hasFlatAttribute();

  /**
   * Does this symbols attribute set contains the {@link ISymbol#HOLDALLCOMPLETE} attribute?
   *
   */
  boolean hasHoldAllCompleteAttribute();

  /**
   * Does this symbols attribute set contains the <code>{@link #LISTABLE}</code> attribute?
   *
   * @return <code>true</code> if this symbols attribute set contains
   *         <code>{@link #LISTABLE}</code> attribute.
   */
  boolean hasListableAttribute();

  /**
   * Does this symbol have the <code>{@link #NUMERICFUNCTION}</code> attribute set?
   * 
   */
  default boolean hasNumericFunctionAttribute() {
    return ((getAttributes() & NUMERICFUNCTION) == NUMERICFUNCTION);
  }

  /**
   * Does this symbols attribute set contains the <code>{@link #ONEIDENTITY}</code> attribute?
   *
   * @return <code>true</code> if this symbols attribute set contains the
   *         <code>{@link #ONEIDENTITY}</code> attribute.
   */
  boolean hasOneIdentityAttribute();

  /**
   * Does this symbols attribute set contains the <code>{@link #ORDERLESS}</code> attribute?
   *
   * @return <code>true</code> if this symbols attribute set contains the
   *         <code>{@link #ORDERLESS}</code> attribute.
   */
  boolean hasOrderlessAttribute();

  /**
   * Does this symbols attribute set contains the <code>{@link #FLAT}</code> and
   * <code>{@link #ORDERLESS}</code> attribute?
   *
   * @return <code>true</code> if this symbols attribute set contains the
   *         <code>{@link #FLAT}</code> and the <code>{@link #ORDERLESS}</code> attribute.
   */
  boolean hasOrderlessFlatAttribute();

  /**
   * Does this symbol have the {@link ISymbol#PROTECTED} attribute set?
   * 
   * 
   */
  default boolean hasProtectedAttribute() {
    return ((getAttributes() & PROTECTED) == PROTECTED);
  }

  /**
   * Test if the value of this symbol may not be assigned, changed or cleared. Its rules and
   * attributes are guarded by {@link #hasProtectedAttribute()}.
   */
  default boolean hasProtectedValue() {
    return hasProtectedAttribute();
  }

  /** {@inheritDoc} */
  @Override
  default boolean isBooleanFormula() {
    if (isConstantAttribute() && !(isTrue() || isFalse())) {
      return false;
    }
    return true;
  }

  /**
   * Does this symbol have the {@link ISymbol#CONSTANT} attribute set?
   */
  @Override
  default boolean isConstantAttribute() {
    return (getAttributes() & CONSTANT) == CONSTANT;
  }

  /**
   * Gives <code>true</code> if this symbol is in the <code>context</code>.
   *
   */
  default boolean isContext(final Context context) {
    return context == getContext();
  }

  /**
   * Returns <code>true</code> if this is of type {@link IBuiltInSymbol} and the symbol name starts
   * with a '$'; <code>false</code> otherwise.
   */
  default boolean isDollarSymbol() {
    return false;
  }

  /**
   * Returns <code>true</code> if this symbol belongs to the <code>System`</code> or
   * <code>Rubi`</code> context and the current engine is not in package mode, so its definitions
   * may not be changed.
   */
  public boolean isLocked();

  /**
   * Returns <code>true</code> if this symbol belongs to the <code>System`</code> or
   * <code>Rubi`</code> context and <code>packageMode</code> is <code>false</code>, so its
   * definitions may not be changed.
   */
  public boolean isLocked(boolean packageMode);


  @Override
  default boolean isNumericFunction(boolean allowList) {
    return isConstantAttribute();
  }

  /**
   * Does this symbol has the {@link ISymbol#NUMERICFUNCTION} attribute set?
   * 
   * @deprecated use {@link #hasNumericFunctionAttribute()} instead
   */
  @Deprecated
  default boolean isNumericFunctionAttribute() {
    return hasNumericFunctionAttribute();
  }

  /**
   * Does this symbol has the {@link ISymbol#ONEIDENTITY} attribute set?
   * 
   * @deprecated use {@link #hasOneIdentityAttribute()} instead
   */
  @Deprecated
  default boolean isOneIdentityAttribute() {
    return hasOneIdentityAttribute();
  }

  /**
   * Does this symbol has the {@link ISymbol#PROTECTED} attribute set?
   * 
   * @deprecated use {@link #hasProtectedAttribute()} instead
   */
  @Deprecated
  default boolean isProtected() {
    return hasProtectedAttribute();
  }

  /**
   * Tests if this symbols name equals the given string. The names are compared without the context
   * string.
   *
   * @param symbolName the symbol name to compare
   * @return <code>true</code> if the symbol name equals the given string, <code>false</code>
   *         otherwise
   */
  @Override
  public boolean isString(String symbolName);

  /**
   * Returns <code>true</code>, if this symbol is in the set of defined
   * {@link org.matheclipse.core.expression.ID}s.
   *
   * @param ids the symbol ordinal number
   * @see org.matheclipse.core.expression.ID
   */
  default boolean isSymbolID(int... ids) {
    return false;
  }

  /**
   * Returns <code>true</code>, if this symbol has the given name. The comparison of the symbols
   * name with the given name is done according to the <code>Config.PARSER_USE_LOWERCASE_SYMBOLS
   * </code> setting.
   *
   * @param name the symbol name
   */
  public boolean isSymbolName(String name);

  @Override
  public default IExpr[] linear(IExpr variable) {
    if (this.equals(variable)) {
      return new IExpr[] {F.C0, F.C1};
    }
    return new IExpr[] {this, F.C0};
  }

  @Override
  public default IExpr[] linearPower(IExpr variable) {
    if (this.equals(variable)) {
      return new IExpr[] {F.C0, F.C1, F.C1};
    }
    return new IExpr[] {this, F.C0, F.C1};
  }

  /**
   * If this symbol has attribute <code>ISymbol.CONSTANT</code> and the symbol's evaluator is of
   * instance <code>INumericConstant</code>, then apply the constants double value to the given
   * function and return the result, otherwise return <code>F.NIL</code>.
   *
   * @param function applys the function to a <code>double</code> value, resulting in an object of
   *        type {@code IExpr}.
   * @return the resulting expression from the function or <code>F.NIL</code>.
   */
  default IExpr mapConstantDouble(DoubleFunction<IExpr> function) {
    return F.NIL;
  }

  /**
   * Evaluate this symbol for the arguments as function <code>symbol(arg1, arg2, .... ,argN)</code>,
   * The <code>args</code> are converted from Java boolean to {@link S#True} or {@link S#False}
   * values.
   *
   * @param args
   */
  default IExpr of(boolean... args) {
    IExpr[] array = new IExpr[args.length];
    for (int i = 0; i < array.length; i++) {
      array[i] = args[i] ? S.True : S.False;
    }
    return of(array);
  }

  /**
   * Evaluate this symbol for the arguments as function <code>symbol(arg1, arg2, .... ,argN)</code>.
   *
   * @param engine the current evaluation engine
   * @param args the arguments for which this function symbol should be evaluated
   * @return the evaluated expression; if no evaluation was possible return the created input
   *         expression.
   */
  default IExpr of(EvalEngine engine, IExpr... args) {
    return engine.evaluate(F.ast(args, this));
  }

  /**
   * Evaluate this symbol for the arguments converted to {@link IExpr} function
   * <code>symbol(expr1, expr2, .... ,exprN)</code>.
   * 
   * @param engine the current evaluation engine
   * @param args the arguments for which this function symbol should be evaluated
   * @return the evaluated expression; if no evaluation was possible return the created input
   *         expression
   */
  default IExpr of(EvalEngine engine, Object... args) {
    IExpr[] convertedArgs = Object2Expr.convertArray(args, false, false);
    return engine.evaluate(F.ast(convertedArgs, this));
  }

  /**
   * Evaluate this symbol for the arguments as function <code>symbol(arg1, arg2, .... ,argN)</code>.
   *
   * @param args the arguments for which this function symbol should be evaluated
   * @return the evaluated expression; if no evaluation was possible return the created input
   *         expression.
   */
  default IExpr of(IExpr... args) {
    return of(EvalEngine.get(), args);
  }

  /**
   * Evaluate this symbol for the arguments as function <code>
   * symbol(F.ZZ(arg1), F.ZZ(arg2), .... ,F.ZZ(argN))</code> by converting the args to
   * {@link IInteger} objects.
   *
   * @param args
   * @return the evaluated expression; if no evaluation was possible return the created input
   *         expression.
   */
  default IExpr of(int... args) {
    IExpr[] array = new IExpr[args.length];
    for (int i = 0; i < array.length; i++) {
      array[i] = F.ZZ(args[i]);
    }
    return of(array);
  }

  /**
   * Evaluate this symbol for the arguments as function <code>symbol(arg1, arg2, .... ,argN)</code>,
   * The <code>args</code> are converted from Java <code>String</code> to <code>IStringX</code>
   * values.
   *
   * @param args the string arguments of the function
   */
  default IExpr of(String... args) {
    IExpr[] array = new IExpr[args.length];
    for (int i = 0; i < array.length; i++) {
      array[i] = F.stringx(args[i]);
    }
    return of(array);
  }

  /**
   * Evaluate this symbol for the arguments as function <code>
   * symbol(arg, part1, part2, .... , partN)</code>.
   *
   * @param engine the current evaluation engine
   * @param arg the main argument
   * @param parts the arguments for which this function symbol should be evaluated
   * @return the evaluated expression; if no evaluation was possible return the created input
   *         expression.
   * @deprecated use {@link #of(EvalEngine, IExpr...)}
   */
  @Deprecated
  default IExpr of1(EvalEngine engine, IExpr arg, IExpr... parts) {
    IASTAppendable ast = F.ast(this, 1 + parts.length);
    ast.append(arg);
    ast.appendAll(parts, 0, parts.length);
    return engine.evaluate(ast);
  }

  /**
   * Evaluate this symbol for the arguments as function <code>symbol(arg1, arg2, .... ,argN)</code>,
   * The <code>args</code> are converted from Java double to {@link INum} values.
   *
   * @param args the double arguments of the function
   */
  default double ofN(double... args) throws ArgumentTypeException {
    IExpr[] array = new IExpr[args.length];
    for (int i = 0; i < array.length; i++) {
      array[i] = F.num(args[i]);
    }
    return of(array).evalfNaN();
  }

  /**
   * This method returns <code>F.NIL</code> if no evaluation was possible. Evaluate this symbol for
   * the arguments as function <code>symbol(arg1, arg2, .... ,argN)</code>.
   *
   * @param engine the current evaluation engine
   * @param args the arguments for which this function symbol should be evaluated
   * @return <code>F.NIL</code> if no evaluation was possible, which includes a result that still
   *         has this symbol as its head
   */
  default IExpr ofNIL(EvalEngine engine, IExpr... args) {
    IAST ast = F.function(this, args);
    IExpr temp = engine.evaluateNIL(ast);
    if (temp.isPresent() && temp.head() == this) {
      return F.NIL;
    }
    return temp;
  }

  /**
   * Evaluate this symbol for the arguments as function <code>symbol(arg1, arg2, .... ,argN)</code>
   * to a boolean value. If the result isn't a boolean value return <code>false</code>.
   *
   * @param engine the current evaluation engine
   * @param args the arguments for which this function symbol should be evaluated
   * @return if the result isn't a boolean value return <code>false</code>.
   */
  default boolean ofQ(EvalEngine engine, IExpr... args) {
    IAST ast = F.function(this, args);
    return engine.evalTrue(ast);
  }

  /**
   * Evaluate this symbol for the arguments as function <code>symbol(arg1, arg2, .... ,argN)</code>
   * to a boolean value. If the result isn't a boolean value return <code>false</code>.
   *
   * @param args the arguments for which this function symbol should be evaluated
   * @return if the result isn't a boolean value return <code>false</code>.
   */
  default boolean ofQ(IExpr... args) {
    return ofQ(EvalEngine.get(), args);
  }

  /**
   * Return the ordinal number ({@link org.matheclipse.core.expression.ID}) of this built-in symbol
   * in the enumeration of built-in symbols. If this is no built-in symbol return
   * {@link org.matheclipse.core.expression.ID#UNKNOWN} (value <code>-1</code>)
   *
   */
  default int ordinal() {
    return ID.UNKNOWN;
  }

  /**
   * Associate a new &quot;down value&quot; rule with default priority to this symbol.
   *
   * @param setSymbol which of the symbols <code>Set, SetDelayed, UpSet, UpSetDelayed</code> was
   *        used for defining this rule
   * @param equalRule <code>true</code> if the leftHandSide could be matched with equality
   * @param leftHandSide
   * @param rightHandSide
   * @param packageMode <code>true</code> if we are on &quot;package mode&quot;
   * @return <code>null</code> if no pattern matcher was generated
   * @see PatternMap#DEFAULT_RULE_PRIORITY
   */
  default IPatternMatcher putDownRule(final int setSymbol, boolean equalRule, IAST leftHandSide,
      IExpr rightHandSide, boolean packageMode) {
    return putDownRule(setSymbol, equalRule, leftHandSide, rightHandSide,
        IPatternMap.DEFAULT_RULE_PRIORITY, packageMode);
  }

  /**
   * Associate a new rule with the given priority to this symbol.<br>
   * Rules with lower numbers have higher priorities.
   *
   * @param setSymbol which of the symbols <code>Set, SetDelayed, UpSet, UpSetDelayed</code> was
   *        used for defining this rule
   * @param equalRule <code>true</code> if the leftHandSide could be matched with equality
   * @param leftHandSide
   * @param rightHandSide
   * @param priority the priority of the rule
   * @param packageMode <code>true</code> if we are on &quot;package mode&quot;
   * @return <code>null</code> if no pattern matcher was generated
   * @see PatternMap#DEFAULT_RULE_PRIORITY
   */
  public IPatternMatcher putDownRule(final int setSymbol, boolean equalRule, IAST leftHandSide,
      IExpr rightHandSide, int priority, boolean packageMode);

  /**
   * Associate a new &quot;down value&quot; rule with default priority to this symbol.
   *
   * @param setSymbol which of the symbols <code>Set, SetDelayed, UpSet, UpSetDelayed</code> was
   *        used for defining this rule
   * @param equalRule <code>true</code> if the leftHandSide could be matched with equality
   * @param leftHandSide
   * @param rightHandSide
   * @param packageMode <code>true</code> if we are on &quot;package mode&quot;
   * @return <code>null</code> if no pattern matcher was generated
   * @see PatternMap#DEFAULT_RULE_PRIORITY
   */
  default IPatternMatcher putDownRule(final int setSymbol, boolean equalRule,
      IPatternObject leftHandSide, IExpr rightHandSide, boolean packageMode) {
    return putDownRule(setSymbol, equalRule, leftHandSide, rightHandSide,
        IPatternMap.DEFAULT_RULE_PRIORITY, packageMode);
  }

  /**
   * Associate a new rule with the given priority to this symbol.<br>
   * Rules with lower numbers have higher priorities.
   *
   * @param setSymbol which of the symbols <code>Set, SetDelayed, UpSet, UpSetDelayed</code> was
   *        used for defining this rule
   * @param equalRule <code>true</code> if the leftHandSide could be matched with equality
   * @param leftHandSide
   * @param rightHandSide
   * @param priority the priority of the rule
   * @param packageMode <code>true</code> if we are on &quot;package mode&quot;
   * @return <code>null</code> if no pattern matcher was generated
   * @see PatternMap#DEFAULT_RULE_PRIORITY
   */
  public IPatternMatcher putDownRule(final int setSymbol, boolean equalRule,
      IPatternObject leftHandSide, IExpr rightHandSide, int priority, boolean packageMode);

  public void putMessage(final int setSymbol, String messageName, IStringX message);

  /**
   * Remove the text of the message <code>symbol::messageName</code>.
   *
   * @return <code>false</code> if this symbol has no such message
   */
  default boolean removeMessage(String messageName) {
    return false;
  }

  /**
   * Associate a new &quot;up value&quot; rule with default priority to this symbol.
   *
   * @param setSymbol which of the symbols <code>Set, SetDelayed, UpSet, UpSetDelayed</code> was
   *        used for defining this rule
   * @param equalRule <code>true</code> if the leftHandSide could be matched with equality
   * @param leftHandSide
   * @param rightHandSide
   * @return <code>null</code> if no pattern matcher was generated
   * @see PatternMap#DEFAULT_RULE_PRIORITY
   */
  public IPatternMatcher putUpRule(final int setSymbol, boolean equalRule, IAST leftHandSide,
      IExpr rightHandSide);

  /**
   * Associate a new &quot;up value&quot; rule with the given priority to this symbol.<br>
   * Rules with lower numbers have higher priorities.
   *
   * @param setSymbol which of the symbols <code>Set, SetDelayed, UpSet, UpSetDelayed</code> was
   *        used for defining this rule
   * @param equalRule <code>true</code> if the leftHandSide could be matched with equality
   * @param leftHandSide
   * @param rightHandSide
   * @param priority the priority of the rule
   * @return <code>null</code> if no pattern matcher was generated
   * @see PatternMap#DEFAULT_RULE_PRIORITY
   */
  public IPatternMatcher putUpRule(final int setSymbol, final boolean equalRule,
      final IAST leftHandSide, final IExpr rightHandSide, final int priority);

  /**
   * Deserialize the rules associated to this object
   *
   * @param stream
   * @throws java.io.IOException
   */
  public void readRules(java.io.ObjectInputStream stream)
      throws IOException, ClassNotFoundException;

  /**
   * Apply the function to the currently assigned value of the symbol and reassign the result value
   * to the symbol. Used for functions like <code>
   * AppendTo, AssociateTo, Decrement, Increment, PrependTo,...</code>
   *
   * @param function the function which should be applied
   * @param functionSymbol if this method throws an exception the symbol will be displayed in the
   *        exceptions message
   * @param engine the evaluation engine
   * @return an array with the currently assigned value of the symbol and the new calculated value
   *         of the symbol or <code>null</code> if the reassignment isn't possible.
   */
  public IExpr[] reassignSymbolValue(Function<IExpr, IExpr> function, ISymbol functionSymbol,
      EvalEngine engine);

  /**
   * Apply the <code>ast</code> to the currently assigned value of the symbol and reassign the
   * result value to the symbol. Used for functions like AppendTo, Decrement, Increment,...
   *
   * @param ast the <code>ast</code> which should be evaluated by replacing the first argument with
   *        the current value of the symbol
   * @param functionSymbol if this method throws an exception the symbol will be displayed in the
   *        exceptions message
   * @param engine the evaluation engine
   * @return an array with the currently assigned value of the symbol and the new calculated value
   *         of the symbol or <code>null</code> if the reassignment isn't possible.
   */
  public IExpr[] reassignSymbolValue(IASTMutable ast, ISymbol functionSymbol, EvalEngine engine);

  /**
   * Remove the rules associate with this symbol, which equals the given <code>leftHandSide</code>
   * expression.
   *
   * @param setSymbol
   * @param equalRule
   * @param leftHandSide
   * @param packageMode
   * @return <code>true</code> if a rule could be removed, <code>false</code> otherwise
   */
  public boolean removeRule(final int setSymbol, final boolean equalRule, final IExpr leftHandSide,
      boolean packageMode);

  @Override
  default IExpr replaceAll(ISymbol x, IExpr y) {
    return this == x ? y : F.NIL;
  }

  @Override
  default IExpr replaceAll(ISymbol[] x, IExpr[] y) {
    for (int s = 0; s < x.length; s++) {
      if (this == x[s]) {
        return y[s];
      }
    }
    return F.NIL;
  }

  /**
   * Set the Attributes of this symbol (i.e. LISTABLE, FLAT, ORDERLESS,...)
   *
   * @param attributes the Attributes of this symbol
   */
  public void setAttributes(int attributes);

  /**
   * Set the <i>general default value</i> for this symbol (i.e. <code>1</code> is the default value
   * for <code>Times</code>, <code>0</code> is the default value for <code>Plus</code>). The general
   * default value is used in pattern-matching for expressions like <code>a_. * b_. + c_</code>
   *
   * @param expr the general default value
   * @see IBuiltInSymbol#getDefaultValue()
   */
  public void setDefaultValue(IExpr expr);

  /**
   * Set the <i>default value</i> at the arguments position for this symbol (i.e. <code>1</code> is
   * the default value for <code>Power</code> at <code>position</code> <code>2</code>). The default
   * value is used in pattern-matching for expressions like <code>a ^ b_.</code>
   *
   * @param position the position for the default value
   * @param expr the default value for the given position
   * @see IBuiltInSymbol#getDefaultValue(int)
   */
  public void setDefaultValue(int position, IExpr expr);

  public void setRulesData(RulesData rd);

  @Override
  default int uniformFlags() {
    return UniformFlags.SYMBOL | UniformFlags.ATOM;
  }

  /**
   * Serialize the rule definitions associated to this symbol
   *
   * @param stream
   * @throws java.io.IOException
   * @return <code>false</code> if the symbol contains no rule definition.
   */
  public boolean writeRules(java.io.ObjectOutputStream stream) throws java.io.IOException;
}
