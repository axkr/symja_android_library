package org.matheclipse.core.visit;

import java.util.IdentityHashMap;
import java.util.Map;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.OptionsPattern;
import org.matheclipse.core.expression.PatternNested;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPattern;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IPatternSequence;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Replace all occurrences of expressions where the given <code>function.apply()</code> method
 * returns a non <code>F.NIL</code> value. The visitors <code>visit()</code> methods return <code>
 * F.NIL</code> if no substitution occurred.
 */
public class ModuleReplaceAll extends VisitorExpr {
  final Map<ISymbol, ? extends IExpr> fModuleVariables;
  final int fOffset;
  final EvalEngine fEngine;
  private final String moduleCounter;
  /**
   * Whether the parameters of a nested <code>Function</code> are always renamed, or, like the
   * locals of <code>Module</code> and <code>With</code>, only when they collide with a symbol mapped
   * to {@link F#NIL}.
   */
  private final boolean renameFunctionParameters;

  /**
   * Whether the variables of a nested scoping construct are renamed by appending <code>$</code>
   * when a substituted variable reaches inside it, as <code>Module</code> and <code>With</code> do:
   * the parameters of a <code>Function</code> and the pattern variables of a rule or an assignment
   * <code>lhs = rhs</code>, <code>lhs := rhs</code>, <code>lhs -&gt; rhs</code>,
   * <code>lhs :&gt; rhs</code>. <code>With({a = 1}, Hold(f(t_) := t + a))</code> is
   * <code>Hold(f(t$_) := t$ + 1)</code>.
   */
  private final boolean renameReachedScopes;

  /**
   * The renamed variables <code>name$</code> of the nested scopes, shared by all visitors of one
   * <code>Module</code> or <code>With</code> evaluation: two rules in its body which bind the same
   * name get the same <code>name$</code>.
   */
  private final Map<String, IExpr> reachedScopeNames;

  /**
   * Which substitutable symbols occur in a subtree of the body, shared by all visitors of one
   * <code>Module</code> or <code>With</code> evaluation; <code>null</code> outside
   * {@link #scopingConstruct(Map, EvalEngine, String)}.
   */
  private final ScopeIndex scopeIndex;

  /**
   * The symbols which collide with a free symbol of a substituted value: the keys the outermost
   * visitor maps to {@link F#NIL}. A nested scoping construct which binds one of them again renames
   * its own variable too, although the outer renaming does not reach inside it:
   * <code>g(v_) := Module({e = 1}, Function(e, v + e)); g(e + 1)</code> must not let the
   * parameter <code>e</code> capture the <code>e</code> of the argument.
   */
  private final java.util.Set<ISymbol> colliders;

  public ModuleReplaceAll(Map<ISymbol, ? extends IExpr> moduleVariables, EvalEngine engine,
      String moduleCounter) {
    this(moduleVariables, engine, moduleCounter, 0);
  }

  /**
   * The visitor which substitutes the variables of a <code>Module</code> or <code>With</code> in
   * its body, renaming the variables of the nested scoping constructs which the substitution
   * reaches into.
   *
   * @param moduleVariables the local variables and their substitutes
   * @param engine the evaluation engine
   * @param moduleCounter the suffix for renamed locals of a nested <code>Module</code> or
   *        <code>With</code> which collide with a substituted variable
   */
  public static ModuleReplaceAll scopingConstruct(Map<ISymbol, ? extends IExpr> moduleVariables,
      EvalEngine engine, String moduleCounter) {
    return scopingConstruct(moduleVariables, engine, moduleCounter, true);
  }

  /**
   * @param useScopeIndex <code>false</code> to answer the scope checks by walking the subtrees,
   *        which gives the same result
   */
  static ModuleReplaceAll scopingConstruct(Map<ISymbol, ? extends IExpr> moduleVariables,
      EvalEngine engine, String moduleCounter, boolean useScopeIndex) {
    return new ModuleReplaceAll(moduleVariables, engine, moduleCounter, 0, true, true,
        new java.util.HashMap<String, IExpr>(), useScopeIndex ? new ScopeIndex() : null,
        nilKeys(moduleVariables));
  }

  public ModuleReplaceAll(Map<ISymbol, ? extends IExpr> moduleVariables, EvalEngine engine,
      String moduleCounter, int offset) {
    this(moduleVariables, engine, moduleCounter, offset, true);
  }

  /**
   * @param renameFunctionParameters <code>false</code> to rename the parameters of a nested
   *        <code>Function</code> only when they collide with a symbol mapped to {@link F#NIL}
   */
  public ModuleReplaceAll(Map<ISymbol, ? extends IExpr> moduleVariables, EvalEngine engine,
      String moduleCounter, int offset, boolean renameFunctionParameters) {
    this(moduleVariables, engine, moduleCounter, offset, renameFunctionParameters, false, null,
        null, nilKeys(moduleVariables));
  }

  private ModuleReplaceAll(Map<ISymbol, ? extends IExpr> moduleVariables, EvalEngine engine,
      String moduleCounter, int offset, boolean renameFunctionParameters,
      boolean renameReachedScopes, Map<String, IExpr> reachedScopeNames, ScopeIndex scopeIndex,
      java.util.Set<ISymbol> colliders) {
    this.fModuleVariables = moduleVariables;
    this.fOffset = offset;
    this.fEngine = engine;
    this.moduleCounter = moduleCounter;
    this.renameFunctionParameters = renameFunctionParameters;
    this.renameReachedScopes = renameReachedScopes;
    this.reachedScopeNames = reachedScopeNames;
    this.scopeIndex = scopeIndex;
    this.colliders = colliders;
  }

  /** The keys of <code>variables</code> which are mapped to {@link F#NIL}. */
  private static java.util.Set<ISymbol> nilKeys(Map<ISymbol, ? extends IExpr> variables) {
    java.util.Set<ISymbol> keys = null;
    for (Map.Entry<ISymbol, ? extends IExpr> entry : variables.entrySet()) {
      if (entry.getValue() != null && entry.getValue().isNIL()) {
        if (keys == null) {
          keys = java.util.Collections.newSetFromMap(new IdentityHashMap<ISymbol, Boolean>());
        }
        keys.add(entry.getKey());
      }
    }
    return keys == null ? java.util.Collections.<ISymbol>emptySet() : keys;
  }

  private IExpr apply(final ISymbol arg) {
    IExpr temp = fModuleVariables.get(arg);
    return temp != null ? temp : F.NIL;
  }

  @Override
  public IExpr visit(ISymbol element) {
    return apply(element);
  }

  /**
   * A local variable written as the head a pattern must have - <code>a_s</code>, <code>_s</code>,
   * <code>b__s</code> - is as much an occurrence of the variable as a bare <code>s</code>.
   * <code>With[{s = f}, g[a_s] := ...]</code> is how a definition is made for each of several heads
   * at once (WLJS's <code>BoxesWorkarounds.wl</code> does it for the legend heads), and leaving the
   * head test alone defined a rule for the head <code>s</code>, which no expression has.
   *
   * @return the substituted head test, or <code>null</code> when it does not change
   */
  private IExpr substitutedHeadTest(IExpr headTest) {
    if (headTest != null && headTest.isSymbol()) {
      IExpr value = apply((ISymbol) headTest);
      if (value.isPresent()) {
        return value;
      }
    } else if (headTest != null && headTest.isAST()) {
      // an expression as head test, as in _Head(e)
      IExpr value = headTest.accept(this);
      if (value.isPresent()) {
        return value;
      }
    }
    return null;
  }

  /** The pattern name after substitution: the same symbol when it is not a local variable. */
  private ISymbol substitutedName(ISymbol symbol) {
    if (symbol != null) {
      IExpr expr = apply(symbol);
      if (expr.isPresent() && expr.isSymbol()) {
        return (ISymbol) expr;
      }
    }
    return symbol;
  }

  @Override
  public IExpr visit(IPattern element) {
    ISymbol symbol = element.getSymbol();
    ISymbol newSymbol = substitutedName(symbol);
    IExpr newHeadTest = substitutedHeadTest(element.getHeadTest());
    if (newSymbol == symbol && newHeadTest == null) {
      return F.NIL;
    }
    IExpr headTest = newHeadTest != null ? newHeadTest : element.getHeadTest();
    if (symbol == null) {
      return F.$b(headTest, element.isPatternDefault());
    }
    return F.$p(newSymbol, headTest, element.isPatternDefault());
  }

  @Override
  public IExpr visit(IPatternSequence element) {
    ISymbol symbol = element.getSymbol();
    ISymbol newSymbol = substitutedName(symbol);
    if (element instanceof OptionsPattern) {
      // OptionsPattern is a sequence pattern, but rebuilding it as a plain sequence loses
      // its restriction to option rules and can make forwarding definitions recurse forever.
      IExpr defaults = ((OptionsPattern) element).getDefaultOptions();
      IExpr replacedDefaults = defaults.isPresent() ? defaults.accept(this) : F.NIL;
      if (newSymbol == symbol && replacedDefaults.isNIL()) {
        return F.NIL;
      }
      IExpr newDefaults = replacedDefaults.orElse(defaults);
      return newDefaults.isPresent() ? F.$OptionsPattern(newSymbol, newDefaults)
          : F.$OptionsPattern(newSymbol);
    }
    IExpr newHeadTest = substitutedHeadTest(element.getHeadTest());
    if (newSymbol == symbol && newHeadTest == null) {
      return F.NIL;
    }
    IExpr headTest = newHeadTest != null ? newHeadTest : element.getHeadTest();
    IPatternSequence result =
        F.$ps(newSymbol, headTest, element.isDefault(), element.isNullSequence());
    return element.isLongest() ? result.withLongest(true) : result;
  }

  @Override
  public IExpr visit(IASTMutable ast) {
    if (ast.isSameHeadSizeGE(S.Function, 2)) {
      return visitNestedScope(ast, true);
    } else if (ast.isWith()) {
      return visitNestedScope(ast, false).orElse(ast);
    } else if (ast.isModule()) {
      return visitNestedScope(ast, false).orElse(ast);
    } else if (renameReachedScopes && ast.size() == 3 && (ast.isAST(S.Set)
        || ast.isAST(S.SetDelayed) || ast.isAST(S.Rule) || ast.isAST(S.RuleDelayed))) {
      return visitRuleScope(ast);
    }
    return visitAST(ast, this, fOffset);
  }

  /**
   * A rule or an assignment binds the pattern variables of its left-hand side. They are renamed to
   * <code>name$</code> if a substituted variable occurs in the rule; a substitution of the head of
   * the left-hand side only - <code>Module({h}, h(y_) = z)</code> - does not rename them. A pattern
   * variable which is a substituted variable itself, or whose name ends with <code>$</code>
   * already, is left as it is.
   */
  private IAST visitRuleScope(IAST ast) {
    java.util.Set<ISymbol> patternSymbols =
        java.util.Collections.newSetFromMap(new IdentityHashMap<ISymbol, Boolean>());
    collectPatternSymbols(ast.arg1(), patternSymbols);
    // a pattern variable of a rule or an assignment shadows a substituted variable: in
    // With({a = 3}, a_ :> a) and Module({a = 3}, a_ -> a) the a on the right-hand side is the
    // pattern variable, and the rule stays as it is written
    IdentityHashMap<ISymbol, IExpr> unshadowed = null;
    for (ISymbol symbol : patternSymbols) {
      IExpr value = fModuleVariables.get(symbol);
      if (value != null && value.isPresent()) {
        if (unshadowed == null) {
          unshadowed = new IdentityHashMap<>(fModuleVariables);
        }
        unshadowed.remove(symbol);
      }
    }
    if (unshadowed != null) {
      if (unshadowed.isEmpty()) {
        return F.NIL;
      }
      return new ModuleReplaceAll(unshadowed, fEngine, moduleCounter, 0,
          renameFunctionParameters, true, reachedScopeNames, scopeIndex, colliders).visitRuleScope(ast);
    }
    // a free symbol of a substituted value - With({a = x}, f(x_) := x + a) - is renamed, the
    // value would be captured by the pattern otherwise
    patternSymbols.removeIf(symbol -> {
      IExpr value = fModuleVariables.get(symbol);
      return (value != null && value.isPresent()) || isRenamed(symbol);
    });
    if (patternSymbols.isEmpty() || !(isReachedBySubstitution(ast.arg2(), patternSymbols)
        || isLHSReachedBySubstitution(ast.arg1(), patternSymbols))) {
      return visitAST(ast, this, fOffset);
    }
    IdentityHashMap<ISymbol, IExpr> variables = new IdentityHashMap<>(fModuleVariables);
    for (ISymbol symbol : patternSymbols) {
      variables.put(symbol, reachedScopeName(symbol));
    }
    // a rule or an assignment inside the left-hand side is a pattern there, not a scope of its own:
    // the names it holds are bound by this rule, as in Hold(Set(a_, b_)) :> f(l, a)
    ModuleReplaceAll patternRenaming = new ModuleReplaceAll(variables, fEngine, moduleCounter, 0,
        renameFunctionParameters, false, reachedScopeNames, scopeIndex, colliders);
    ModuleReplaceAll bodyRenaming = new ModuleReplaceAll(variables, fEngine, moduleCounter, 0,
        renameFunctionParameters, true, reachedScopeNames, scopeIndex, colliders);
    IASTMutable result = null;
    for (int i = fOffset; i < ast.size(); i++) {
      IExpr temp = ast.get(i).accept(i == 1 ? patternRenaming : bodyRenaming);
      if (temp.isPresent()) {
        if (result == null) {
          result = ast.setAtCopy(i, temp);
        } else {
          result.set(i, temp);
        }
      }
    }
    return result == null ? F.NIL : result;
  }

  /**
   * Whether a substituted variable occurs in the left-hand side <code>lhs</code> of a rule apart
   * from its head: in the arguments, as <code>f(x_, a)</code>, or in a condition, as
   * <code>f(x_) /; x &gt; a</code>.
   */
  private boolean isLHSReachedBySubstitution(IExpr lhs,
      java.util.Set<? extends IExpr> locals) {
    if (lhs.isCondition()) {
      return isLHSReachedBySubstitution(lhs.first(), locals)
          || isReachedBySubstitution(lhs.second(), locals);
    }
    if (lhs.isAST()) {
      return ((IAST) lhs).exists(arg -> isReachedBySubstitution(arg, locals));
    }
    return false;
  }

  /** Whether the name of <code>symbol</code> ends with <code>$</code>, as a renamed variable's. */
  private static boolean isRenamed(ISymbol symbol) {
    return symbol.getSymbolName().endsWith("$");
  }

  /**
   * The renamed variable <code>name$</code> of a nested scope, the same one for the same name. It
   * is the symbol <code>name$</code> of the current context, the one an input <code>name$</code>
   * reads as; a variable of the dummy context is renamed to a dummy symbol.
   */
  private IExpr reachedScopeName(ISymbol symbol) {
    final String name = symbol.getSymbolName() + "$";
    final boolean dummy = symbol.getContext() == org.matheclipse.core.expression.Context.DUMMY;
    java.util.function.Function<String, IExpr> create =
        dummy ? F::Dummy : n -> F.symbol(n, fEngine);
    if (reachedScopeNames == null) {
      return create.apply(name);
    }
    return reachedScopeNames.computeIfAbsent(name, create);
  }

  /** Collect the names of the patterns <code>x_, x__, x : p, ...</code> in <code>expr</code>. */
  private static void collectPatternSymbols(IExpr expr, java.util.Set<ISymbol> symbols) {
    if (expr instanceof IPattern) {
      ISymbol symbol = ((IPattern) expr).getSymbol();
      if (symbol != null) {
        symbols.add(symbol);
      }
      if (expr instanceof PatternNested) {
        collectPatternSymbols(((PatternNested) expr).getPatternExpr(), symbols);
      }
    } else if (expr instanceof IPatternSequence) {
      ISymbol symbol = ((IPatternSequence) expr).getSymbol();
      if (symbol != null) {
        symbols.add(symbol);
      }
    } else if (expr.isAST()) {
      IAST ast = (IAST) expr;
      for (int i = 0; i < ast.size(); i++) {
        collectPatternSymbols(ast.get(i), symbols);
      }
    }
  }

  /**
   * Test if a variable which is substituted by this visitor - other than the bound
   * <code>locals</code> - occurs in <code>expr</code>.
   */
  private boolean isReachedBySubstitution(IExpr expr, java.util.Set<? extends IExpr> locals) {
    if (scopeIndex != null) {
      IExpr.COMPARE_TERNARY reached = scopeIndex.isReached(expr, locals, fModuleVariables);
      if (reached != IExpr.COMPARE_TERNARY.UNDECIDABLE) {
        return reached == IExpr.COMPARE_TERNARY.TRUE;
      }
    }
    return !expr.isFree(x -> isSubstitutedSymbol(x, locals), true);
  }

  /**
   * <code>x</code> is a substituted symbol, or a pattern object whose name or head test, as in
   * <code>_Head(e)</code>, contains one.
   */
  private boolean isSubstitutedSymbol(IExpr x, java.util.Set<? extends IExpr> locals) {
    if (x instanceof IPatternObject) {
      IPatternObject pattern = (IPatternObject) x;
      ISymbol name = pattern.getSymbol();
      IExpr headTest = pattern.getHeadTest();
      return (name != null && isSubstitutedSymbol(name, locals)) || (headTest != null
          && !headTest.isFree(y -> isSubstitutedSymbol(y, locals), true));
    }
    if (x.isSymbol() && !locals.contains(x)) {
      IExpr value = fModuleVariables.get(x);
      return value != null && value.isPresent();
    }
    return false;
  }

  /**
   * Handle nested Module(), With() or Function()
   *
   * @param ast
   * @param isFunction <code>ast</code> has the form <code>Function(a1, a2)</code>
   * @return
   */
  private IAST visitNestedScope(IAST ast, boolean isFunction) {
    IAST localVariablesList = F.NIL;
    if (isFunction) {
      if (ast.isAST2()) {
        // extract formal parameters of Function(x,body). Null is not one of them: it says the
        // function binds nothing at all
        if (ast.arg1() == S.Null) {
          localVariablesList = F.NIL;
        } else if (ast.arg1().isSymbol()) {
          localVariablesList = F.list(ast.arg1());
        } else if (ast.arg1().isList()) {
          localVariablesList = (IAST) ast.arg1();
        }
      }
    } else {
      if (ast.arg1().isSymbol()) {
        localVariablesList = F.list(ast.arg1());
      } else if (ast.arg1().isList()) {
        localVariablesList = (IAST) ast.arg1();
      }
    }
    ModuleReplaceAll visitor = this;
    if (localVariablesList.isPresent()) {
      IdentityHashMap<ISymbol, IExpr> variables;
      if (isFunction && renameReachedScopes) {
        variables = renamedFunctionParameters(ast, localVariablesList);
      } else {
        variables = renamedVariables(localVariablesList, isFunction);
      }
      if (variables != null) {
        visitor = new ModuleReplaceAll(variables, fEngine, moduleCounter, 0,
            renameFunctionParameters, renameReachedScopes, reachedScopeNames, scopeIndex, colliders);
      }
    }
    return visitAST(ast, visitor, fOffset);
  }

  /**
   * The parameters of <code>Function(params, body)</code> are renamed to <code>name$</code> if a
   * substituted variable occurs in the body - <code>With({a = 1}, Hold(Function(x, a*x)))</code> is
   * <code>Hold(Function(x$, 1*x$))</code> - or if they collide with a free symbol of a substituted
   * value. A parameter which is a substituted variable itself shadows it:
   * <code>Module({x = 1}, Function(x, x + 1))</code> keeps the function as it is written.
   *
   * @return <code>null</code> if no parameter is renamed or shadows a substituted variable
   */
  private IdentityHashMap<ISymbol, IExpr> renamedFunctionParameters(IAST function,
      IAST parameters) {
    java.util.Set<ISymbol> parameterSymbols =
        java.util.Collections.newSetFromMap(new IdentityHashMap<ISymbol, Boolean>());
    IdentityHashMap<ISymbol, IExpr> variables = null;
    for (int i = 1; i < parameters.size(); i++) {
      if (parameters.get(i).isSymbol()) {
        ISymbol symbol = (ISymbol) parameters.get(i);
        IExpr value = fModuleVariables.get(symbol);
        if (value != null && value.isPresent()) {
          if (variables == null) {
            variables = new IdentityHashMap<>(fModuleVariables);
          }
          variables.remove(symbol);
        }
        if (!isRenamed(symbol)) {
          parameterSymbols.add(symbol);
        }
      }
    }
    boolean reached = isReachedBySubstitution(function.arg2(), parameterSymbols);
    for (ISymbol symbol : parameterSymbols) {
      IExpr value = fModuleVariables.get(symbol);
      if (reached || (value != null && value.isNIL())) {
        if (variables == null) {
          variables = new IdentityHashMap<>(fModuleVariables);
        }
        variables.put(symbol, reachedScopeName(symbol));
      }
    }
    return variables;
  }

  /**
   * Traverse the children of <code>ast</code> starting at <code>startIndex</code>, applying
   * <code>visitor</code> to each child. Returns a modified copy of <code>ast</code> if any child
   * was substituted, or {@link F#NIL} if no substitution occurred.
   *
   * @param ast the AST whose children are visited
   * @param visitor the visitor to apply to each child
   * @param startIndex the index to start traversal from (typically {@link #fOffset})
   * @return a modified copy of <code>ast</code>, or <code>F.NIL</code> if unchanged
   */
  private static IAST visitAST(IAST ast, ModuleReplaceAll visitor, int startIndex) {
    // the numbers and strings of an evaluated list have nothing to rename, only its head can
    final int size =
        ast.hasFlag(Flag.ARGS_ARE_NUMBERS_OR_STRINGS) ? Math.min(1, ast.size()) : ast.size();
    int i = startIndex;
    while (i < size) {
      IExpr temp = ast.get(i).accept(visitor);
      if (temp.isPresent()) {
        // something was substituted — copy the AST and continue
        // get(i) returns an association's value. Even if that value is a Rule, it must
        // not replace the whole entry and overwrite the original key.
        IASTMutable result = ast.copy();
        result.setValue(i++, temp);
        while (i < size) {
          temp = ast.get(i).accept(visitor);
          if (temp.isPresent()) {
            result.setValue(i, temp);
          }
          i++;
        }
        return result;
      }
      i++;
    }
    return F.NIL;
  }

  private IdentityHashMap<ISymbol, IExpr> renamedVariables(IAST localVariablesList,
      boolean isFunction) {
    IdentityHashMap<ISymbol, IExpr> variables = null;
    final String varAppend = moduleCounter;
    int size = localVariablesList.size();
    for (int i = 1; i < size; i++) {
      IExpr temp = localVariablesList.get(i);
      if (temp.isSymbol()) {
        ISymbol symbol = (ISymbol) temp;
        variables = putSingleVariable(symbol, variables, varAppend, isFunction);
      } else {
        if (temp.isAST(S.Set, 3) || temp.isAST(S.SetDelayed, 3)) {
          // lhs = rhs or lhs := rhs
          final IAST setFun = (IAST) temp;
          if (setFun.arg1().isSymbol()) {
            ISymbol symbol = (ISymbol) setFun.arg1();
            variables = putSingleVariable(symbol, variables, varAppend, isFunction);
          }
        }
      }
    }
    return variables;
  }

  private IdentityHashMap<ISymbol, IExpr> putSingleVariable(ISymbol symbol,
      IdentityHashMap<ISymbol, IExpr> variables, final String varAppend, boolean isFunction) {
    IExpr temp = fModuleVariables.get(symbol);
    if (isFunction && renameFunctionParameters) {
      if (variables == null) {
        variables = new IdentityHashMap<>(fModuleVariables);
      }
      variables.put(symbol, F.Dummy(symbol.toString() + varAppend));
    } else if (temp != null) {
      if (variables == null) {
        variables = new IdentityHashMap<>(fModuleVariables);
      }
      variables.remove(symbol);
      // the outer renaming of a colliding symbol stops here, so the variable bound again is
      // renamed as well
      if (temp.isNIL() || colliders.contains(symbol)) {
        variables.put(symbol, F.Dummy(symbol.toString() + varAppend));
      }
    }
    return variables;
  }

  /**
   * Answers {@link #isReachedBySubstitution(IExpr, java.util.Set)} without walking a subtree again
   * for every rule or <code>Function</code> nested in it.
   *
   * <p>
   * The nodes of a checked subtree are numbered in the order
   * {@link IExpr#isFree(java.util.function.Predicate, boolean)} visits them, heads included, so that
   * each subtree below it is an interval of numbers. Each symbol keeps the sorted numbers of its
   * occurrences, and a symbol occurs in a subtree if one of them lies in the subtree's interval. A
   * subtree is numbered when it is checked for the first time and is not inside a numbered one, so
   * the numbering costs no more than the walks it replaces, and the checks of <code>d</code> nested
   * rules no longer walk their subtree <code>d</code> times.
   */
  private static final class ScopeIndex {

    /** The sorted numbers of the occurrences of one symbol. */
    private static final class Positions {
      int[] numbers = new int[4];
      int size;

      void add(int number) {
        if (size == numbers.length) {
          numbers = java.util.Arrays.copyOf(numbers, size * 2);
        }
        numbers[size++] = number;
      }

      /** Is one of the numbers in <code>[from, to)</code>? */
      boolean containsIn(int from, int to) {
        int index = java.util.Arrays.binarySearch(numbers, 0, size, from);
        if (index < 0) {
          index = -index - 1;
        }
        return index < size && numbers[index] < to;
      }
    }

    /** <code>{first, last + 1}</code> of the numbers of the nodes of a subtree */
    private final IdentityHashMap<IAST, int[]> intervals = new IdentityHashMap<IAST, int[]>();

    /** The occurrences of the symbols which are not built-in symbols. */
    private final IdentityHashMap<ISymbol, Positions> occurrences =
        new IdentityHashMap<ISymbol, Positions>();

    private int counter;

    /**
     * Does a symbol other than the <code>locals</code> which has a value in <code>variables</code>
     * occur in <code>expr</code>, heads included?
     *
     * @return {@link IExpr.COMPARE_TERNARY#UNDECIDABLE} if walking the subtree is cheaper
     */
    IExpr.COMPARE_TERNARY isReached(IExpr expr, java.util.Set<? extends IExpr> locals,
        Map<ISymbol, ? extends IExpr> variables) {
      if (!expr.isAST()) {
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
      int[] interval = intervals.get(expr);
      if (interval == null) {
        number(expr);
        interval = intervals.get(expr);
      }
      if (interval[1] - interval[0] <= variables.size()) {
        // fewer nodes than variables to look up
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
      for (Map.Entry<ISymbol, ? extends IExpr> entry : variables.entrySet()) {
        IExpr value = entry.getValue();
        ISymbol symbol = entry.getKey();
        if (value != null && value.isPresent() && !locals.contains(symbol)) {
          if (symbol.isBuiltInSymbol()) {
            // not numbered
            return IExpr.COMPARE_TERNARY.UNDECIDABLE;
          }
          Positions positions = occurrences.get(symbol);
          if (positions != null && positions.containsIn(interval[0], interval[1])) {
            return IExpr.COMPARE_TERNARY.TRUE;
          }
        }
      }
      return IExpr.COMPARE_TERNARY.FALSE;
    }

    private void number(IExpr expr) {
      int first = counter++;
      if (expr.isSymbol()) {
        if (!expr.isBuiltInSymbol()) {
          occurrences.computeIfAbsent((ISymbol) expr, s -> new Positions()).add(first);
        }
      } else if (expr instanceof IPatternObject) {
        // the name and the head test of a pattern object, as in x_Head(e)
        IPatternObject pattern = (IPatternObject) expr;
        if (pattern.getSymbol() != null) {
          number(pattern.getSymbol());
        }
        if (pattern.getHeadTest() != null) {
          number(pattern.getHeadTest());
        }
      } else if (expr.isAST()) {
        IAST ast = (IAST) expr;
        // get(i) as in AbstractAST.has(): the values of an association
        for (int i = 0; i < ast.size(); i++) {
          number(ast.get(i));
        }
        // a subtree which occurs twice, or which was numbered before, has the same symbols in
        // both places
        intervals.putIfAbsent(ast, new int[] {first, counter});
      }
    }
  }
}
