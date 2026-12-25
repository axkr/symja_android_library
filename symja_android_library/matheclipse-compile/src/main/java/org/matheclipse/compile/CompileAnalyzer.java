package org.matheclipse.compile;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Phase 1 Compiler: Static Analysis and Type Inference. Traverses an expression tree to infer
 * variable types, validate control flow boundaries (Break, Continue, Return), and build a lexical
 * scope hierarchy.
 */
public class CompileAnalyzer {

  public enum VarType {
    UNKNOWN, BOOLEAN, INTEGER, REAL, COMPLEX, SYMBOLIC;

    /**
     * Finds the most general type when combining two branches or operations.
     */
    public static VarType widen(VarType a, VarType b) {
      if (a == SYMBOLIC || b == SYMBOLIC)
        return SYMBOLIC;
      if (a == COMPLEX || b == COMPLEX)
        return COMPLEX;
      if (a == REAL || b == REAL)
        return REAL;
      if (a == INTEGER || b == INTEGER)
        return INTEGER;
      if (a == BOOLEAN || b == BOOLEAN)
        return BOOLEAN;
      return UNKNOWN;
    }
  }

  /**
   * Represents a lexical environment mapping symbols to their inferred types.
   */
  public static class Scope {
    public final Scope parent;
    public final Map<ISymbol, VarType> variables = new HashMap<>();

    public Scope(Scope parent) {
      this.parent = parent;
    }

    public void put(ISymbol sym, VarType type) {
      Scope curr = this;
      while (curr != null) {
        if (curr.variables.containsKey(sym)) {
          VarType existing = curr.variables.get(sym);
          curr.variables.put(sym, VarType.widen(existing, type));
          return;
        }
        curr = curr.parent;
      }
      variables.put(sym, type);
    }

    public VarType get(ISymbol sym) {
      Scope curr = this;
      while (curr != null) {
        if (curr.variables.containsKey(sym)) {
          return curr.variables.get(sym);
        }
        curr = curr.parent;
      }
      return VarType.UNKNOWN;
    }

    /** Whether <code>sym</code> is declared in this scope or one of its ancestors. */
    public boolean contains(ISymbol sym) {
      Scope curr = this;
      while (curr != null) {
        if (curr.variables.containsKey(sym)) {
          return true;
        }
        curr = curr.parent;
      }
      return false;
    }
  }

  private Scope currentScope = new Scope(null);
  private int loopDepth = 0;

  /**
   * Map specific AST node instances in memory to their resolved types.
   */
  private final Map<IExpr, VarType> nodeTypes = new IdentityHashMap<>();

  /**
   * The type of the numbers in each lifted constant table, keyed by the symbol which stands for it.
   *
   * <p>
   * Without this a read of such a table is just <code>Part</code> of an unknown symbol, which
   * infers as symbolic and takes everything computed from it with it - so a lookup into a table of
   * integers would not be recognized as producing an integer.
   */
  private final Map<ISymbol, VarType> constantArrays = new HashMap<>();

  /** Record that <code>symbol</code> stands for a lifted table of numbers of type <code>type</code>. */
  public void declareConstantArray(ISymbol symbol, VarType type) {
    constantArrays.put(symbol, type);
  }

  public CompileAnalyzer() {}

  public Map<IExpr, VarType> getNodeTypes() {
    return nodeTypes;
  }

  /**
   * Seed the root scope with a variable's known type (e.g. a compiled function's declared argument
   * type) so that downstream type inference can propagate it.
   *
   * @param sym the variable symbol
   * @param type the known {@link VarType} of the variable
   */
  public void declareVariable(ISymbol sym, VarType type) {
    currentScope.put(sym, type);
  }

  /**
   * Entry point for analyzing an expression.
   * 
   * @param expr the expression to analyze
   * @return the inferred VarType of the expression
   */
  public VarType analyze(IExpr expr) {
    VarType type = VarType.UNKNOWN;

    if (expr.isInteger()) {
      type = VarType.INTEGER;
    } else if (expr.isReal()) {
      type = VarType.REAL;
    } else if (expr.isComplex() || expr.isComplexNumeric()) {
      type = VarType.COMPLEX;
    } else if (expr.isSymbol()) {
      if (expr == S.True || expr == S.False) {
        type = VarType.BOOLEAN;
      } else if (expr == S.I) {
        // the imaginary unit: a constant, not a compiled variable
        type = VarType.COMPLEX;
      } else if (expr == S.Pi || expr == S.E || expr == S.EulerGamma || expr == S.Degree
          || expr == S.GoldenRatio || expr == S.Catalan) {
        type = VarType.REAL;
      } else {
        ISymbol sym = (ISymbol) expr;
        // a symbol which was never declared (an argument, a Module/Block/With local, a loop
        // variable) is free in the compiled function: it reads back whatever the caller's
        // environment binds it to, which the numeric emitters cannot express - so it has to be
        // symbolic, not merely "unknown" (which widen() treats as compatible with anything).
        type = currentScope.contains(sym) ? currentScope.get(sym) : VarType.SYMBOLIC;
      }
    } else if (expr.isAST()) {
      type = analyzeAST((IAST) expr);
    }

    nodeTypes.put(expr, type);
    return type;
  }

  /**
   * The element type of the numeric tensor a compiled function's result <code>expr</code> is, or
   * {@link VarType#SYMBOLIC} if it is not one. Call after {@link #analyze(IExpr)}.
   *
   * <p>
   * A compiled list result is a packed tensor, so its elements are unified to the widest numeric
   * type among them - <code>{n, x}</code> with an integer <code>n</code> and a real <code>x</code>
   * is all real - and <code>Clip</code> of a real is real. This is deliberately not folded into the
   * type {@link #analyze(IExpr)} records for <code>List</code> nodes: those types also decide which
   * assignments get a numeric field, and a variable holding a list must not get one.
   */
  public VarType tensorResultType(IExpr expr) {
    if (expr.isAST(S.CompoundExpression) && expr.argSize() > 0) {
      return tensorResultType(((IAST) expr).last());
    }
    if ((expr.isAST(S.Module, 3) || expr.isAST(S.Block, 3) || expr.isAST(S.With, 3))) {
      return tensorResultType(expr.second());
    }
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (list.argSize() == 0) {
        return VarType.SYMBOLIC;
      }
      VarType merged = VarType.UNKNOWN;
      for (int i = 1; i < list.size(); i++) {
        VarType element = tensorResultType(list.get(i));
        if (!isNumber(element)) {
          return VarType.SYMBOLIC;
        }
        merged = VarType.widen(merged, element);
      }
      return merged;
    }
    if (expr.isAST(S.Clip) && expr.argSize() >= 1 && expr.argSize() <= 2) {
      VarType merged = tensorResultType(expr.first());
      if (expr.argSize() == 2) {
        merged = VarType.widen(merged, tensorResultType(expr.second()));
      }
      return isNumber(merged) ? merged : VarType.SYMBOLIC;
    }
    if (expr.isInteger()) {
      return VarType.INTEGER;
    }
    VarType type = nodeTypes.get(expr);
    return isNumber(type) ? type : VarType.SYMBOLIC;
  }

  private static boolean isNumber(VarType type) {
    return type == VarType.INTEGER || type == VarType.REAL || type == VarType.COMPLEX;
  }

  private VarType analyzeAST(IAST ast) {
    IExpr head = ast.head();
    if (head.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.Set:
        case ID.SetDelayed:
          return analyzeSet(ast);
        case ID.Module:
        case ID.Block:
        case ID.With:
          return analyzeScope(ast);
        case ID.While:
        case ID.Do:
        case ID.For:
          return analyzeLoop(ast);
        case ID.If:
          return analyzeIf(ast);
        case ID.Which:
          return analyzeWhich(ast);
        case ID.Switch:
          return analyzeSwitch(ast);
        case ID.CompoundExpression:
          return analyzeCompoundExpression(ast);
        case ID.Plus:
        case ID.Times:
        case ID.Power:
        case ID.Subtract:
        case ID.Divide:
          return analyzeMath(ast);
        case ID.Mod:
        case ID.Quotient:
          return analyzeIntegerPreservingBinary(ast);
        case ID.Less:
        case ID.LessEqual:
        case ID.Greater:
        case ID.GreaterEqual:
        case ID.Equal:
        case ID.Unequal:
        case ID.And:
        case ID.Or:
        case ID.Not:
        case ID.Xor:
          return analyzeComparison(ast);
        case ID.Break:
        case ID.Continue:
        case ID.Return:
          return analyzeControlFlow(ast);
        case ID.Part:
          VarType partType = analyzePart(ast);
          if (partType != VarType.UNKNOWN) {
            return partType;
          }
          break;
        default:
          break;
      }
    }

    for (int i = 1; i <= ast.argSize(); i++) {
      analyze(ast.get(i));
    }
    return VarType.SYMBOLIC;
  }

  /**
   * The type of a read of a lifted constant table, or {@link VarType#UNKNOWN} if this is a
   * <code>Part</code> of something else.
   *
   * <p>
   * Both <code>t[[i, j]]</code> and <code>t[[i]][[j]]</code> reach here; the indices are analyzed
   * either way, so that a variable used only as an index is still typed.
   */
  private VarType analyzePart(IAST ast) {
    IExpr base = ast;
    while (base.isAST(S.Part) && ((IAST) base).argSize() >= 2) {
      IAST part = (IAST) base;
      for (int i = 2; i <= part.argSize(); i++) {
        analyze(part.get(i));
      }
      base = part.arg1();
    }
    if (!base.isSymbol()) {
      return VarType.UNKNOWN;
    }
    VarType type = constantArrays.get(base);
    return type == null ? VarType.UNKNOWN : type;
  }

  private VarType analyzeSet(IAST ast) {
    if (ast.argSize() != 2) {
      return VarType.UNKNOWN;
    }
    VarType rhsType = analyze(ast.arg2());
    if (ast.arg1().isSymbol()) {
      currentScope.put((ISymbol) ast.arg1(), rhsType);
    }
    return rhsType;
  }

  private VarType analyzeScope(IAST ast) {
    if (ast.argSize() < 2) {
      return VarType.UNKNOWN;
    }

    currentScope = new Scope(currentScope);
    try {
      IExpr vars = ast.arg1();
      if (vars.isList()) {
        IAST list = (IAST) vars;
        for (int i = 1; i <= list.argSize(); i++) {
          IExpr v = list.get(i);
          if (v.isSymbol()) {
            currentScope.variables.put((ISymbol) v, VarType.UNKNOWN);
          } else if (v.isAST(S.Set, 3) && v.first().isSymbol()) {
            VarType initType = analyze(v.second());
            currentScope.variables.put((ISymbol) v.first(), initType);
          }
        }
      }
      return analyze(ast.arg2());
    } finally {
      currentScope = currentScope.parent;
    }
  }

  private VarType analyzeLoop(IAST ast) {
    loopDepth++;
    try {
      IExpr head = ast.head();
      // CompileRewrites flattens a multi-iterator Do into nested single-iterator ones before the
      // analyzer ever sees it, so a native Do always has exactly one iterator here; anything else
      // (a bare `Do(body, {n})` repetition count, or - defensively - a Do this analyzer is asked
      // to type outside that pipeline) falls back to the generic handling below, where the loop
      // variable, if any, is never declared and so reads as symbolic rather than a wrong type.
      if (head == S.Do && ast.argSize() == 2 && ast.arg2().isList()
          && ((IAST) ast.arg2()).argSize() >= 2 && ((IAST) ast.arg2()).arg1().isSymbol()) {
        IAST iter = (IAST) ast.arg2();
        ISymbol loopVar = (ISymbol) iter.arg1();
        // the bounds are evaluated once in the *enclosing* scope, exactly like Mathematica's own
        // iterator semantics - and, unlike the body, never see the loop variable itself - so they
        // are analyzed before it is declared and its scope is pushed
        VarType boundsType = VarType.UNKNOWN;
        for (int k = 2; k <= iter.argSize(); k++) {
          boundsType = VarType.widen(boundsType, analyze(iter.get(k)));
        }
        currentScope = new Scope(currentScope);
        try {
          // the native Do loop generates a `long` loop variable only when every bound is
          // provably integer, and a `double` one otherwise - REAL is the safe default a
          // symbolic or real-valued bound falls back to
          currentScope.variables.put(loopVar,
              boundsType == VarType.INTEGER ? VarType.INTEGER : VarType.REAL);
          analyze(ast.arg1());
        } finally {
          currentScope = currentScope.parent;
        }
      } else {
        currentScope = new Scope(currentScope);
        try {
          for (int i = 1; i <= ast.argSize(); i++) {
            analyze(ast.get(i));
          }
        } finally {
          currentScope = currentScope.parent;
        }
      }
      return VarType.SYMBOLIC;
    } finally {
      loopDepth--;
    }
  }

  /** The type of <code>Switch(expr, pattern1, value1, pattern2, value2, ...)</code>. */
  private VarType analyzeSwitch(IAST ast) {
    VarType mergedType = VarType.UNKNOWN;
    for (int i = 1; i <= ast.argSize(); i++) {
      VarType branchType = analyze(ast.get(i));
      if (i > 1 && (i & 1) == 1) {
        mergedType = VarType.widen(mergedType, branchType);
      }
    }
    return mergedType;
  }

  private VarType analyzeIf(IAST ast) {
    analyze(ast.arg1());
    VarType merged = analyze(ast.arg2()); // True branch
    if (ast.argSize() >= 3) {
      merged = VarType.widen(merged, analyze(ast.arg3())); // False branch
    }
    return merged;
  }

  private VarType analyzeWhich(IAST ast) {
    VarType merged = VarType.UNKNOWN;
    for (int i = 1; i <= ast.argSize(); i += 2) {
      analyze(ast.get(i));
      if (i + 1 <= ast.argSize()) {
        merged = VarType.widen(merged, analyze(ast.get(i + 1))); // Merge Value
      }
    }
    return merged;
  }

  private VarType analyzeCompoundExpression(IAST ast) {
    if (ast.argSize() == 0) {
      return VarType.UNKNOWN;
    }
    for (int i = 1; i < ast.argSize(); i++) {
      analyze(ast.get(i));
    }
    return analyze(ast.last());
  }

  private VarType analyzeMath(IAST ast) {
    VarType mergedType = VarType.UNKNOWN;
    for (int i = 1; i <= ast.argSize(); i++) {
      mergedType = VarType.widen(mergedType, analyze(ast.get(i)));
    }
    IExpr head = ast.head();
    if (head == S.Divide) {
      // real Compile's own Divide has no exact-integer result - it always computes a machine
      // real, even when the arguments divide evenly - so an Integer/Boolean/Unknown combination
      // is downgraded to Real; Complex and Symbolic still take over as usual
      return downgradeToReal(mergedType);
    }
    if (head == S.Power && ast.argSize() == 2 && mergedType == VarType.INTEGER
        && !isNonNegativeIntegerLiteral(ast.arg2())) {
      // an Integer base to a non-literal or negative exponent might not have an exact integer
      // value (a negative power is a fraction; the sign of a non-literal exponent is unknown) -
      // downgrade the same way Divide does. A literal non-negative integer exponent is exact and
      // keeps the Integer type; the code generator unrolls it into a multiplication chain.
      return VarType.REAL;
    }
    return mergedType;
  }

  /**
   * <code>Mod</code>/<code>Quotient</code>: exactly an integer of two integer arguments (the
   * code generator's <code>IntegerFormWriter</code> emits <code>Math.floorMod</code>/
   * <code>Math.floorDiv</code>, which match Mathematica's sign convention exactly), a machine
   * real of anything else numeric - the same "downgrade what is not provably exact" rule
   * {@link #analyzeMath}'s <code>Divide</code> case uses.
   */
  private VarType analyzeIntegerPreservingBinary(IAST ast) {
    VarType merged = VarType.UNKNOWN;
    for (int i = 1; i <= ast.argSize(); i++) {
      merged = VarType.widen(merged, analyze(ast.get(i)));
    }
    return merged == VarType.INTEGER ? VarType.INTEGER : downgradeToReal(merged);
  }

  /** <code>type</code>, unless it is one a Divide could never actually produce. */
  private static VarType downgradeToReal(VarType type) {
    switch (type) {
      case COMPLEX:
      case SYMBOLIC:
      case REAL:
        return type;
      default:
        return VarType.REAL;
    }
  }

  private static boolean isNonNegativeIntegerLiteral(IExpr expr) {
    return expr.isInteger() && !expr.isNegative();
  }

  private VarType analyzeComparison(IAST ast) {
    for (int i = 1; i <= ast.argSize(); i++) {
      analyze(ast.get(i));
    }
    return VarType.BOOLEAN;
  }

  private VarType analyzeControlFlow(IAST ast) {
    IExpr head = ast.head();
    if ((head == S.Break || head == S.Continue) && loopDepth == 0) {
      nodeTypes.put(ast, VarType.UNKNOWN);
      return VarType.UNKNOWN;
    }

    if (ast.argSize() == 1) {
      analyze(ast.arg1());
    }
    return VarType.SYMBOLIC;
  }
}
